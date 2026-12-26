package com.frostysys.chrome.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.frostysys.R
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.DownloadItem
import com.frostysys.chrome.ui.DownloadsActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Persistent, resumable HTTP download engine for Chrome on Steroids.
 *
 * - Default output folder: `Download/Chrome on Steroids`
 * - Uses persistent `.part` files so downloaded bytes are preserved across pauses,
 *   dropped internet connections, offline/expired links, and app restarts.
 * - Supports HTTP `Range: bytes=<offset>-` resume — including automatic resume when the user
 *   clicks a different link/mirror for the same filename.
 */
object DownloadEngine {

    const val DOWNLOAD_SUBFOLDER = "Chrome on Steroids"
    private const val CHANNEL_ID = "cos_downloads"
    private const val BUFFER_SIZE = 32 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pauseFlags = ConcurrentHashMap<String, Boolean>()
    private val cancelFlags = ConcurrentHashMap<String, Boolean>()

    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes.asStateFlow()

    @Volatile
    private var initialized = false

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun notifyChanged() {
        _changes.value = _changes.value + 1
    }

    fun needsLegacyWritePermission(): Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P

    fun hasWritePermission(ctx: Context): Boolean {
        if (!needsLegacyWritePermission()) return true
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_")
            .trim('.', ' ')
        return cleaned.ifBlank { "download_${System.currentTimeMillis()}" }
    }

    fun normalizeFileKey(fileName: String): String =
        sanitizeFileName(fileName).lowercase(Locale.US).replace(Regex("\\s+"), " ")

    fun publicFolderDisplay(): String = "Downloads/$DOWNLOAD_SUBFOLDER"

    private fun partDir(ctx: Context): File {
        val base = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: ctx.filesDir
        return File(File(base, DOWNLOAD_SUBFOLDER), ".parts").apply { if (!exists()) mkdirs() }
    }

    private fun partFileFor(ctx: Context, id: String): File = File(partDir(ctx), "$id.part")

    private fun publicDownloadsDir(): File {
        val root = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(root, DOWNLOAD_SUBFOLDER).apply { if (!exists()) mkdirs() }
    }

    fun ensureInitialized(ctx: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = ctx.applicationContext
            createNotificationChannel(appCtx)
            val list = ChromeStore.loadDownloads(appCtx)
            var dirty = false
            val updated = list.map { item ->
                if (item.status == DownloadItem.STATUS_DOWNLOADING && !activeJobs.containsKey(item.id)) {
                    dirty = true
                    val pf = if (item.partPath.isNotBlank()) File(item.partPath) else partFileFor(appCtx, item.id)
                    val diskLen = if (pf.exists()) pf.length() else item.downloadedBytes
                    item.copy(
                        status = DownloadItem.STATUS_PAUSED,
                        downloadedBytes = diskLen,
                        partPath = pf.absolutePath,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        errorMessage = if (diskLen > 0L) "Paused — tap Continue to resume" else "Paused",
                        updatedAtMs = System.currentTimeMillis()
                    )
                } else {
                    item
                }
            }
            if (dirty) {
                ChromeStore.saveDownloads(appCtx, updated)
                notifyChanged()
            }
            initialized = true
        }
    }

    /**
     * Checks whether there is an existing incomplete download with the same normalized filename
     * or URL so we can resume right from where it left off (even from a new mirror link).
     */
    fun findResumableMatch(ctx: Context, url: String, fileName: String): DownloadItem? {
        ensureInitialized(ctx)
        val normName = normalizeFileKey(fileName)
        val normUrl = url.trim()
        val list = ChromeStore.loadDownloads(ctx)
        return list.firstOrNull { item ->
            val canResumeState = item.status == DownloadItem.STATUS_PAUSED ||
                item.status == DownloadItem.STATUS_OFFLINE ||
                item.status == DownloadItem.STATUS_LINK_EXPIRED ||
                item.status == DownloadItem.STATUS_FAILED ||
                item.status == DownloadItem.STATUS_DOWNLOADING
            if (!canResumeState) return@firstOrNull false
            val pf = if (item.partPath.isNotBlank()) File(item.partPath) else partFileFor(ctx, item.id)
            val hasBytes = (pf.exists() && pf.length() > 0L) || item.downloadedBytes > 0L
            if (!hasBytes) return@firstOrNull false
            item.url.trim().equals(normUrl, ignoreCase = true) ||
                normalizeFileKey(item.fileName) == normName
        }
    }

    data class StartResult(
        val item: DownloadItem,
        val resumedFromExisting: Boolean,
        val resumedFromDifferentLink: Boolean
    )

    fun startOrResume(
        ctx: Context,
        url: String,
        fileName: String,
        mimeType: String,
        expectedSize: Long = 0L,
        userAgent: String? = null,
        cookies: String? = null,
        referer: String? = null
    ): StartResult {
        val appCtx = ctx.applicationContext
        ensureInitialized(appCtx)
        val safeName = sanitizeFileName(fileName)
        val existing = findResumableMatch(appCtx, url, safeName)

        if (existing != null) {
            val differentLink = !existing.url.trim().equals(url.trim(), ignoreCase = true)
            val pf = if (existing.partPath.isNotBlank()) File(existing.partPath) else partFileFor(appCtx, existing.id)
            val offset = if (pf.exists()) pf.length() else existing.downloadedBytes
            val updated = existing.copy(
                url = url,
                mimeType = mimeType.ifBlank { existing.mimeType },
                sizeBytes = if (existing.sizeBytes > 0L) existing.sizeBytes else expectedSize.coerceAtLeast(0L),
                downloadedBytes = offset,
                partPath = pf.absolutePath,
                status = DownloadItem.STATUS_DOWNLOADING,
                errorMessage = if (differentLink) "Resuming from new link…" else "",
                updatedAtMs = System.currentTimeMillis()
            )
            ChromeStore.upsertDownload(appCtx, updated)
            notifyChanged()
            launchWorker(appCtx, updated, userAgent, cookies, referer)
            return StartResult(updated, resumedFromExisting = true, resumedFromDifferentLink = differentLink)
        }

        val itemId = java.util.UUID.randomUUID().toString()
        val pf = partFileFor(appCtx, itemId)
        val item = DownloadItem(
            id = itemId,
            fileName = safeName,
            url = url,
            filePath = "",
            partPath = pf.absolutePath,
            sizeBytes = expectedSize.coerceAtLeast(0L),
            downloadedBytes = 0L,
            status = DownloadItem.STATUS_DOWNLOADING,
            mimeType = mimeType,
            createdAtMs = System.currentTimeMillis(),
            updatedAtMs = System.currentTimeMillis()
        )
        ChromeStore.addDownload(appCtx, item)
        notifyChanged()
        launchWorker(appCtx, item, userAgent, cookies, referer)
        return StartResult(item, resumedFromExisting = false, resumedFromDifferentLink = false)
    }

    fun resumeById(ctx: Context, id: String, overrideUrl: String? = null): DownloadItem? {
        val appCtx = ctx.applicationContext
        ensureInitialized(appCtx)
        val cur = ChromeStore.loadDownloads(appCtx).firstOrNull { it.id == id } ?: return null
        val targetUrl = overrideUrl?.trim()?.takeIf { it.isNotBlank() } ?: cur.url
        val pf = if (cur.partPath.isNotBlank()) File(cur.partPath) else partFileFor(appCtx, cur.id)
        val offset = if (pf.exists()) pf.length() else 0L
        val updated = cur.copy(
            url = targetUrl,
            partPath = pf.absolutePath,
            downloadedBytes = offset,
            status = DownloadItem.STATUS_DOWNLOADING,
            speedBytesPerSec = 0L,
            etaSeconds = -1L,
            errorMessage = if (overrideUrl != null) "Resuming from new link…" else "",
            updatedAtMs = System.currentTimeMillis()
        )
        ChromeStore.upsertDownload(appCtx, updated)
        notifyChanged()
        launchWorker(appCtx, updated, null, null, null)
        return updated
    }

    fun pause(ctx: Context, id: String) {
        val appCtx = ctx.applicationContext
        pauseFlags[id] = true
        activeJobs.remove(id)?.cancel()
        val list = ChromeStore.loadDownloads(appCtx)
        val cur = list.firstOrNull { it.id == id } ?: return
        val pf = if (cur.partPath.isNotBlank()) File(cur.partPath) else partFileFor(appCtx, cur.id)
        val diskLen = if (pf.exists()) pf.length() else cur.downloadedBytes
        ChromeStore.upsertDownload(
            appCtx,
            cur.copy(
                status = DownloadItem.STATUS_PAUSED,
                downloadedBytes = diskLen,
                partPath = pf.absolutePath,
                speedBytesPerSec = 0L,
                etaSeconds = -1L,
                errorMessage = "Paused — tap Continue to resume",
                updatedAtMs = System.currentTimeMillis()
            )
        )
        updateNotification(appCtx, cur.copy(status = DownloadItem.STATUS_PAUSED, downloadedBytes = diskLen), done = false)
        notifyChanged()
    }

    fun cancel(ctx: Context, id: String, removeFromList: Boolean = false) {
        val appCtx = ctx.applicationContext
        cancelFlags[id] = true
        activeJobs.remove(id)?.cancel()
        val list = ChromeStore.loadDownloads(appCtx)
        val cur = list.firstOrNull { it.id == id }
        if (cur != null) {
            val pf = if (cur.partPath.isNotBlank()) File(cur.partPath) else partFileFor(appCtx, cur.id)
            runCatching { if (pf.exists()) pf.delete() }
            if (removeFromList) {
                list.removeAll { it.id == id }
                ChromeStore.saveDownloads(appCtx, list)
            } else {
                ChromeStore.upsertDownload(
                    appCtx,
                    cur.copy(
                        status = DownloadItem.STATUS_CANCELLED,
                        downloadedBytes = 0L,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        errorMessage = "Cancelled",
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
            cancelNotification(appCtx, id)
            notifyChanged()
        }
    }

    fun deleteItem(ctx: Context, id: String, deleteFile: Boolean) {
        val appCtx = ctx.applicationContext
        cancelFlags[id] = true
        activeJobs.remove(id)?.cancel()
        val list = ChromeStore.loadDownloads(appCtx)
        val cur = list.firstOrNull { it.id == id }
        if (cur != null) {
            if (cur.partPath.isNotBlank()) {
                runCatching { File(cur.partPath).delete() }
            }
            if (deleteFile) {
                if (cur.publicUri.isNotBlank()) {
                    runCatching { appCtx.contentResolver.delete(Uri.parse(cur.publicUri), null, null) }
                }
                if (cur.filePath.isNotBlank() && !cur.filePath.startsWith("content://")) {
                    runCatching { File(cur.filePath).delete() }
                } else if (cur.filePath.startsWith("content://")) {
                    runCatching { appCtx.contentResolver.delete(Uri.parse(cur.filePath), null, null) }
                }
            }
            list.removeAll { it.id == id }
            ChromeStore.saveDownloads(appCtx, list)
            cancelNotification(appCtx, id)
            notifyChanged()
        }
    }

    fun renameItem(ctx: Context, id: String, newRawName: String): Boolean {
        val appCtx = ctx.applicationContext
        val cleanName = sanitizeFileName(newRawName)
        val cur = ChromeStore.loadDownloads(appCtx).firstOrNull { it.id == id } ?: return false
        var newPath = cur.filePath
        var newPublicUri = cur.publicUri

        if (cur.status == DownloadItem.STATUS_COMPLETED) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (cur.publicUri.startsWith("content://") || cur.filePath.startsWith("content://"))) {
                val uri = Uri.parse(cur.publicUri.ifBlank { cur.filePath })
                val ok = runCatching {
                    val cv = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, cleanName) }
                    appCtx.contentResolver.update(uri, cv, null, null) > 0
                }.getOrDefault(false)
                if (!ok) return false
                newPublicUri = uri.toString()
            } else if (cur.filePath.isNotBlank()) {
                val f = File(cur.filePath)
                if (f.exists()) {
                    val target = File(f.parentFile, cleanName)
                    if (!f.renameTo(target)) return false
                    newPath = target.absolutePath
                }
            }
        }
        ChromeStore.upsertDownload(
            appCtx,
            cur.copy(
                fileName = cleanName,
                filePath = newPath,
                publicUri = newPublicUri,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        notifyChanged()
        return true
    }

    fun saveDirectBytesToDownloads(
        ctx: Context,
        fileName: String,
        mimeType: String,
        sourceUrl: String,
        bytes: ByteArray
    ): DownloadItem {
        val appCtx = ctx.applicationContext
        val safeName = sanitizeFileName(fileName)
        val tmp = File(partDir(appCtx), "tmp_${System.currentTimeMillis()}_$safeName")
        FileOutputStream(tmp).use { it.write(bytes) }
        val (savedPath, publicUri) = moveCompletedFileToPublicDownloads(appCtx, tmp, safeName, mimeType)
        runCatching { tmp.delete() }
        val item = DownloadItem(
            fileName = safeName,
            url = sourceUrl,
            filePath = savedPath,
            publicUri = publicUri,
            sizeBytes = bytes.size.toLong(),
            downloadedBytes = bytes.size.toLong(),
            status = DownloadItem.STATUS_COMPLETED,
            mimeType = mimeType,
            createdAtMs = System.currentTimeMillis(),
            updatedAtMs = System.currentTimeMillis()
        )
        ChromeStore.addDownload(appCtx, item)
        notifyChanged()
        return item
    }

    private fun launchWorker(
        appCtx: Context,
        initialItem: DownloadItem,
        userAgent: String?,
        cookies: String?,
        referer: String?
    ) {
        pauseFlags.remove(initialItem.id)
        cancelFlags.remove(initialItem.id)
        activeJobs.remove(initialItem.id)?.cancel()

        val job = scope.launch {
            var current = initialItem
            val pf = if (current.partPath.isNotBlank()) File(current.partPath) else partFileFor(appCtx, current.id)
            pf.parentFile?.mkdirs()

            try {
                var offset = if (pf.exists()) pf.length() else 0L
                val reqBuilder = Request.Builder()
                    .url(current.url)
                    .header("User-Agent", userAgent?.takeIf { it.isNotBlank() } ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
                if (!cookies.isNullOrBlank()) reqBuilder.header("Cookie", cookies)
                if (!referer.isNullOrBlank() && referer.startsWith("http")) reqBuilder.header("Referer", referer)
                if (offset > 0L) {
                    reqBuilder.header("Range", "bytes=$offset-")
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val code = resp.code
                    if (code == 416) {
                        val cr = resp.header("Content-Range").orEmpty()
                        val totalFromCr = cr.substringAfter('/', "").trim().toLongOrNull() ?: 0L
                        if (totalFromCr > 0L && offset >= totalFromCr) {
                            finishDownload(appCtx, current, pf, totalFromCr)
                            return@use
                        }
                        // Server range mismatch; restart cleanly
                        offset = 0L
                        pf.delete()
                        throw IOException("Range mismatch — tap Continue to restart cleanly")
                    }

                    if (code in listOf(401, 403, 404, 410, 451)) {
                        val msg = "Link is offline or expired ($code). Tap the download link for the same file again to continue from ${formatSize(offset)}."
                        saveState(
                            appCtx,
                            current.copy(
                                status = DownloadItem.STATUS_LINK_EXPIRED,
                                downloadedBytes = offset,
                                partPath = pf.absolutePath,
                                speedBytesPerSec = 0L,
                                etaSeconds = -1L,
                                errorMessage = msg,
                                updatedAtMs = System.currentTimeMillis()
                            )
                        )
                        updateNotification(appCtx, current.copy(status = DownloadItem.STATUS_LINK_EXPIRED, downloadedBytes = offset, errorMessage = msg), done = false)
                        return@use
                    }

                    if (!resp.isSuccessful) {
                        val msg = "Server returned HTTP $code. Tap Continue to retry from ${formatSize(offset)}."
                        saveState(
                            appCtx,
                            current.copy(
                                status = if (code >= 500) DownloadItem.STATUS_OFFLINE else DownloadItem.STATUS_FAILED,
                                downloadedBytes = offset,
                                partPath = pf.absolutePath,
                                speedBytesPerSec = 0L,
                                etaSeconds = -1L,
                                errorMessage = msg,
                                updatedAtMs = System.currentTimeMillis()
                            )
                        )
                        return@use
                    }

                    val body = resp.body ?: throw IOException("Empty response body")
                    val isPartial = code == 206
                    val acceptRanges = resp.header("Accept-Ranges").orEmpty().equals("bytes", ignoreCase = true) || isPartial
                    val etag = resp.header("ETag").orEmpty().ifBlank { current.etag }
                    val lastMod = resp.header("Last-Modified").orEmpty().ifBlank { current.lastModified }
                    val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()
                        ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                        ?: current.mimeType

                    var totalBytes = current.sizeBytes
                    if (isPartial) {
                        val cr = resp.header("Content-Range").orEmpty()
                        val parsedTotal = cr.substringAfter('/', "").trim().toLongOrNull() ?: -1L
                        if (parsedTotal > 0L) {
                            totalBytes = parsedTotal
                        } else if (body.contentLength() > 0L) {
                            totalBytes = offset + body.contentLength()
                        }
                    } else {
                        // Server returned 200 OK instead of 206
                        if (offset > 0L) {
                            // Restart fresh so file isn't corrupted
                            offset = 0L
                            if (pf.exists()) pf.delete()
                        }
                        if (body.contentLength() > 0L) {
                            totalBytes = body.contentLength()
                        }
                    }

                    current = current.copy(
                        sizeBytes = totalBytes,
                        downloadedBytes = offset,
                        mimeType = mime,
                        etag = etag,
                        lastModified = lastMod,
                        supportsRange = acceptRanges,
                        errorMessage = "",
                        status = DownloadItem.STATUS_DOWNLOADING,
                        partPath = pf.absolutePath,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    saveState(appCtx, current)
                    updateNotification(appCtx, current, done = false)

                    val buf = ByteArray(BUFFER_SIZE)
                    var lastUiMs = 0L
                    var sampleStartMs = System.currentTimeMillis()
                    var sampleBytes = 0L
                    var smoothedSpeed = 0.0

                    body.byteStream().use { input ->
                        FileOutputStream(pf, isPartial && offset > 0L).use { output ->
                            var downloaded = offset
                            while (isActive) {
                                if (pauseFlags[current.id] == true || cancelFlags[current.id] == true) {
                                    output.flush()
                                    return@use
                                }
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                sampleBytes += read

                                val now = System.currentTimeMillis()
                                val dtMs = now - sampleStartMs
                                if (dtMs >= 350L) {
                                    val instantBps = (sampleBytes * 1000.0) / dtMs
                                    smoothedSpeed = if (smoothedSpeed <= 0.0) instantBps else (smoothedSpeed * 0.65 + instantBps * 0.35)
                                    sampleStartMs = now
                                    sampleBytes = 0L
                                }

                                if (now - lastUiMs >= 350L) {
                                    output.flush()
                                    lastUiMs = now
                                    val speed = smoothedSpeed.toLong().coerceAtLeast(0L)
                                    val eta = if (totalBytes > downloaded && speed > 0L) {
                                        ((totalBytes - downloaded) / speed).coerceAtLeast(1L)
                                    } else -1L
                                    current = current.copy(
                                        downloadedBytes = downloaded,
                                        sizeBytes = if (totalBytes > 0L) totalBytes else current.sizeBytes,
                                        speedBytesPerSec = speed,
                                        etaSeconds = eta,
                                        updatedAtMs = now
                                    )
                                    saveState(appCtx, current)
                                    updateNotification(appCtx, current, done = false)
                                }
                            }
                            output.flush()
                            val finalBytes = if (pf.exists()) pf.length() else downloaded
                            if (pauseFlags[current.id] == true || cancelFlags[current.id] == true) {
                                return@use
                            }
                            finishDownload(appCtx, current, pf, if (totalBytes > 0L) totalBytes else finalBytes)
                        }
                    }
                }
            } catch (_: CancellationException) {
                // Pause/cancel already persisted state
            } catch (e: Exception) {
                if (pauseFlags[current.id] == true || cancelFlags[current.id] == true) return@launch
                val diskLen = if (pf.exists()) pf.length() else current.downloadedBytes
                val isNetDrop = e is UnknownHostException || e is ConnectException ||
                    e is SocketTimeoutException || e is SSLException
                val nextStatus = if (isNetDrop) DownloadItem.STATUS_OFFLINE else DownloadItem.STATUS_FAILED
                val msg = if (isNetDrop) {
                    "No internet connection — saved ${formatSize(diskLen)}. Tap Continue when back online."
                } else {
                    (e.message ?: "Download interrupted").take(140) +
                        " — saved ${formatSize(diskLen)}. Tap Continue to resume."
                }
                val updated = current.copy(
                    status = nextStatus,
                    downloadedBytes = diskLen,
                    partPath = pf.absolutePath,
                    speedBytesPerSec = 0L,
                    etaSeconds = -1L,
                    errorMessage = msg,
                    updatedAtMs = System.currentTimeMillis()
                )
                saveState(appCtx, updated)
                updateNotification(appCtx, updated, done = false)
            } finally {
                activeJobs.remove(current.id)
                pauseFlags.remove(current.id)
                cancelFlags.remove(current.id)
            }
        }
        activeJobs[initialItem.id] = job
    }

    private fun finishDownload(appCtx: Context, current: DownloadItem, pf: File, finalSize: Long) {
        val (savedPath, publicUri) = moveCompletedFileToPublicDownloads(
            appCtx,
            pf,
            current.fileName,
            current.mimeType.ifBlank { "application/octet-stream" }
        )
        runCatching { pf.delete() }
        val completed = current.copy(
            filePath = savedPath,
            publicUri = publicUri,
            partPath = "",
            sizeBytes = finalSize,
            downloadedBytes = finalSize,
            status = DownloadItem.STATUS_COMPLETED,
            speedBytesPerSec = 0L,
            etaSeconds = -1L,
            errorMessage = "",
            updatedAtMs = System.currentTimeMillis()
        )
        saveState(appCtx, completed)
        updateNotification(appCtx, completed, done = true)
    }

    private fun moveCompletedFileToPublicDownloads(
        ctx: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String
    ): Pair<String, String> {
        val safeName = sanitizeFileName(fileName)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relPath = "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_SUBFOLDER"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Could not create file in $relPath")
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, BUFFER_SIZE)
                    }
                } ?: throw IOException("Could not open output stream for $safeName")
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                ctx.contentResolver.update(uri, done, null, null)
                val uriStr = uri.toString()
                Pair(uriStr, uriStr)
            } catch (e: Exception) {
                runCatching { ctx.contentResolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val dir = publicDownloadsDir()
            var target = File(dir, safeName)
            if (target.exists()) {
                val base = safeName.substringBeforeLast('.', safeName)
                val ext = safeName.substringAfterLast('.', "")
                var idx = 1
                while (target.exists()) {
                    val candidate = if (ext.isNotEmpty()) "$base ($idx).$ext" else "$base ($idx)"
                    target = File(dir, candidate)
                    idx++
                }
            }
            if (!sourceFile.renameTo(target)) {
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(target).use { out -> input.copyTo(out, BUFFER_SIZE) }
                }
            }
            MediaScannerConnection.scanFile(ctx, arrayOf(target.absolutePath), arrayOf(mimeType), null)
            Pair(target.absolutePath, "")
        }
    }

    private fun saveState(ctx: Context, item: DownloadItem) {
        ChromeStore.upsertDownload(ctx, item)
        notifyChanged()
    }

    private fun createNotificationChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Chrome on Steroids download progress"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun updateNotification(ctx: Context, item: DownloadItem, done: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = Intent(ctx, DownloadsActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getActivity(ctx, item.id.hashCode(), intent, flags)
        val b = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(if (done) R.drawable.ic_download_done else R.drawable.ic_download)
            .setContentTitle(item.fileName)
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setOngoing(item.status == DownloadItem.STATUS_DOWNLOADING)

        if (done) {
            b.setContentText("Saved to ${publicFolderDisplay()} • ${formatSize(item.sizeBytes)}")
            b.setAutoCancel(true)
        } else if (item.status == DownloadItem.STATUS_DOWNLOADING) {
            val text = buildActiveSubtitle(item)
            b.setContentText(text)
            if (item.sizeBytes > 0L) {
                val pct = ((item.downloadedBytes * 100L) / item.sizeBytes).toInt().coerceIn(0, 100)
                b.setProgress(100, pct, false)
            } else {
                b.setProgress(100, 0, true)
            }
        } else {
            b.setContentText(item.errorMessage.ifBlank { item.status })
            b.setAutoCancel(true)
        }
        runCatching { nm.notify(item.id.hashCode(), b.build()) }
    }

    private fun cancelNotification(ctx: Context, id: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.cancel(id.hashCode()) }
    }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0L -> "0 B"
        bytes >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format(Locale.US, "%.2f MB", bytes / 1_048_576.0)
        bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    fun formatEta(seconds: Long): String = when {
        seconds < 0L -> ""
        seconds < 60L -> "$seconds secs left"
        seconds < 3600L -> {
            val m = seconds / 60L
            val s = seconds % 60L
            if (s > 0L) "${m}m ${s}s left" else "$m mins left"
        }
        else -> {
            val h = seconds / 3600L
            val m = (seconds % 3600L) / 60L
            "${h}h ${m}m left"
        }
    }

    fun buildActiveSubtitle(item: DownloadItem): String {
        val dl = formatSize(item.downloadedBytes)
        val parts = mutableListOf<String>()
        if (item.sizeBytes > 0L) {
            val total = formatSize(item.sizeBytes)
            val left = (item.sizeBytes - item.downloadedBytes).coerceAtLeast(0L)
            parts.add("$dl/$total")
            if (left > 0L) parts.add("${formatSize(left)} left")
        } else {
            parts.add(dl)
        }
        if (item.status == DownloadItem.STATUS_DOWNLOADING) {
            val eta = formatEta(item.etaSeconds)
            if (eta.isNotBlank()) {
                parts.add(eta)
            } else if (item.speedBytesPerSec > 0L) {
                parts.add("${formatSize(item.speedBytesPerSec)}/s")
            }
        } else {
            parts.add(item.status)
        }
        return parts.joinToString(" • ")
    }
}
