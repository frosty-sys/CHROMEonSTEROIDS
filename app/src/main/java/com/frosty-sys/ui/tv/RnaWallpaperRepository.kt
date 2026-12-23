package com.frostysys.ui.tv

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

data class RnaWallpaperEntry(
    val fileName: String,
    val uri: String,
    val isBundled: Boolean,
    val isLocalDownloaded: Boolean,
    val isOmitted: Boolean,
    val isCustom: Boolean = false
)

data class RnaRemoteGalleryItem(
    val fileName: String,
    val remoteUrl: String,
    val isInstalled: Boolean,
    val isBundled: Boolean,
    val isOmitted: Boolean,
    val localFileUri: String? = null
)

/**
 * Single source of truth for RNA. TV's slim-APK wallpaper system.
 *
 * - Exactly 5 wallpapers ship bundled in assets/wallpapers/.
 * - Remaining wallpapers live on GitHub Pages and are listed in wp_list.txt.
 * - Downloads are written atomically to context.filesDir/wallpapers/ (never cacheDir)
 *   so they survive APK updates and low-storage cache evictions.
 * - Uses an app-scoped CoroutineScope so syncs started from the Setup Wizard finish
 *   even after the wizard closes.
 */
object RnaWallpaperRepository {
    private const val TAG = "RnaWallpaperRepo"
    private const val PREFS_NAME = "rna_wallpaper_prefs"
    private const val KEY_AUTO_LOAD = "auto_load_wallpapers"
    private const val KEY_OMITTED = "omitted_wallpapers"
    private const val KEY_HIDDEN_CUSTOM_URIS = "hidden_custom_wallpaper_uris"
    private const val WALLPAPERS_DIR_NAME = "wallpapers"
    private const val LEGACY_DOWNLOADED_DIR_NAME = "downloaded_wallpapers"
    private const val CUSTOM_PREFIX = "custom_"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val MAX_WALLPAPER_BYTES = 18L * 1024L * 1024L

    val BUNDLED_WALLPAPER_FILES: List<String> = listOf(
        "wp_03.jpg",
        "wp_43.jpg",
        "wp_27.jpg",
        "wp_14.jpg",
        "wp_24.jpg"
    )

    val BUNDLED_WALLPAPER_URIS: List<String> =
        BUNDLED_WALLPAPER_FILES.map { "file:///android_asset/wallpapers/$it" }

    const val DEFAULT_WALLPAPER_URI: String = "file:///android_asset/wallpapers/wp_03.jpg"
    const val REMOTE_WALLPAPER_BASE_URL: String = "https://frosty-sys.github.io/rnatv/wallpapers/"
    const val REMOTE_LIST_URL: String = "https://frosty-sys.github.io/rnatv/wallpapers/wp_list.txt"

    private val SAFE_FILENAME_REGEX =
        Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,80}\\.(jpg|jpeg|png|webp)$", RegexOption.IGNORE_CASE)

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val perFileMutex = Mutex()
    private val activePickerScreens = AtomicInteger(0)

    fun notifyPickerVisibilityChanged(visible: Boolean) {
        if (visible) {
            activePickerScreens.incrementAndGet()
        } else {
            activePickerScreens.updateAndGet { cur -> (cur - 1).coerceAtLeast(0) }
        }
    }

    private val _wallpapers = MutableStateFlow<List<RnaWallpaperEntry>>(
        BUNDLED_WALLPAPER_FILES.map { name ->
            RnaWallpaperEntry(
                fileName = name,
                uri = "file:///android_asset/wallpapers/$name",
                isBundled = true,
                isLocalDownloaded = false,
                isOmitted = false
            )
        }
    )
    val wallpapers: StateFlow<List<RnaWallpaperEntry>> = _wallpapers.asStateFlow()

    private val _autoLoadEnabled = MutableStateFlow(true)
    val autoLoadEnabled: StateFlow<Boolean> = _autoLoadEnabled.asStateFlow()

    private val _omittedFileNames = MutableStateFlow<Set<String>>(emptySet())
    val omittedFileNames: StateFlow<Set<String>> = _omittedFileNames.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncStatusText = MutableStateFlow<String?>(null)
    val syncStatusText: StateFlow<String?> = _syncStatusText.asStateFlow()

    private val _downloadingFileNames = MutableStateFlow<Set<String>>(emptySet())
    val downloadingFileNames: StateFlow<Set<String>> = _downloadingFileNames.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun wallpapersDir(context: Context): File =
        File(context.applicationContext.filesDir, WALLPAPERS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private fun legacyDownloadedDir(context: Context): File =
        File(context.applicationContext.filesDir, LEGACY_DOWNLOADED_DIR_NAME)

    fun isAutoLoadEnabled(context: Context): Boolean {
        val enabled = prefs(context).getBoolean(KEY_AUTO_LOAD, true)
        _autoLoadEnabled.value = enabled
        return enabled
    }

    fun setAutoLoadEnabled(context: Context, enabled: Boolean, triggerSyncImmediately: Boolean = true) {
        val appCtx = context.applicationContext
        prefs(appCtx).edit().putBoolean(KEY_AUTO_LOAD, enabled).apply()
        _autoLoadEnabled.value = enabled
        if (enabled && triggerSyncImmediately) {
            startAutoLoadSyncIfEnabled(appCtx, forceCheck = true)
        } else if (!enabled) {
            _syncStatusText.value = null
        }
    }

    fun getOmittedSet(context: Context): Set<String> {
        val stored = prefs(context).getStringSet(KEY_OMITTED, emptySet()).orEmpty()
            .filter { validateWallpaperFileName(it) != null }
            .toSet()
        _omittedFileNames.value = stored
        return stored
    }

    /**
     * Strictly validates a wallpaper filename from wp_list.txt or user input to block
     * path traversal (`..`, `/`, `\`), query strings, and non-image extensions.
     */
    fun validateWallpaperFileName(raw: String): String? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.contains("..") || cleaned.contains('/') || cleaned.contains('\\')) return null
        if (cleaned.contains('?') || cleaned.contains('#') || cleaned.contains('\u0000')) return null
        if (!SAFE_FILENAME_REGEX.matches(cleaned)) return null
        return cleaned
    }

    private fun resolveSafeChild(dir: File, fileName: String): File? {
        val safe = validateWallpaperFileName(fileName) ?: return null
        val dirCanonical = runCatching { dir.canonicalFile }.getOrElse { return null }
        val targetCanonical = runCatching { File(dirCanonical, safe).canonicalFile }.getOrElse { return null }
        if (targetCanonical.parentFile != dirCanonical) return null
        return targetCanonical
    }

    fun remoteUrlFor(fileName: String): String? {
        val safe = validateWallpaperFileName(fileName) ?: return null
        return "$REMOTE_WALLPAPER_BASE_URL$safe"
    }

    fun localFileFor(context: Context, fileName: String): File? {
        val safe = validateWallpaperFileName(fileName) ?: return null
        val primary = resolveSafeChild(wallpapersDir(context), safe)
        if (primary != null && primary.isFile && primary.length() > 0L) return primary
        val legacyDir = legacyDownloadedDir(context)
        if (legacyDir.isDirectory) {
            val legacy = resolveSafeChild(legacyDir, safe)
            if (legacy != null && legacy.isFile && legacy.length() > 0L) return legacy
        }
        return null
    }

    fun resolveValidActiveWallpaperUri(context: Context, candidateUri: String?): String {
        val trimmed = candidateUri?.trim().orEmpty()
        if (trimmed.isEmpty()) return DEFAULT_WALLPAPER_URI
        if (trimmed.startsWith("file:///android_asset/wallpapers/")) {
            val name = trimmed.substringAfterLast('/')
            if (BUNDLED_WALLPAPER_FILES.contains(name)) return trimmed
            val downloaded = localFileFor(context, name)
            return if (downloaded != null) Uri.fromFile(downloaded).toString() else DEFAULT_WALLPAPER_URI
        }
        return trimmed
    }

    fun refreshLocalStateAsync(context: Context) {
        val appCtx = context.applicationContext
        appScope.launch {
            refreshLocalState(appCtx)
        }
    }

    private fun collectLegacyExternalCustomWallpaperFiles(context: Context): List<Pair<String, String>> {
        val launcherPrefs = context.getSharedPreferences(
            com.frostysys.RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val hiddenUris = prefs(context).getStringSet(KEY_HIDDEN_CUSTOM_URIS, emptySet()).orEmpty()
        val candidates = linkedSetOf<String>()
        launcherPrefs.getString("wallpaper_uri", null)?.let { candidates.add(it) }
        launcherPrefs.getString("selected_tv_wallpaper", null)?.let { candidates.add(it) }
        runCatching {
            loadTvProfiles(launcherPrefs).forEach { profile ->
                if (profile.wallpaperUri.isNotBlank()) candidates.add(profile.wallpaperUri)
            }
        }
        val wpDirCanonical = runCatching { wallpapersDir(context).canonicalFile }.getOrNull()
        val legacyDirCanonical = runCatching { legacyDownloadedDir(context).canonicalFile }.getOrNull()
        val result = mutableListOf<Pair<String, String>>()
        for (raw in candidates) {
            val uriStr = raw.trim()
            if (uriStr.isEmpty() || uriStr in hiddenUris) continue
            if (uriStr.startsWith("file:///android_asset/") || uriStr.startsWith("asset:///")) continue
            if (!uriStr.startsWith("file://") && !uriStr.startsWith("/")) continue
            val lower = uriStr.lowercase()
            val isImage = lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".png") || lower.endsWith(".webp")
            if (!isImage) continue
            val path = if (uriStr.startsWith("file://")) Uri.parse(uriStr).path.orEmpty() else uriStr
            if (path.isBlank()) continue
            val file = runCatching { File(path).canonicalFile }.getOrNull() ?: continue
            if (!file.isFile || file.length() <= 0L) continue
            if (file.parentFile == wpDirCanonical || file.parentFile == legacyDirCanonical) continue
            result.add(file.name to Uri.fromFile(file).toString())
        }
        return result
    }

    fun refreshLocalState(context: Context) {
        val appCtx = context.applicationContext
        val autoOn = prefs(appCtx).getBoolean(KEY_AUTO_LOAD, true)
        val omitted = getOmittedSet(appCtx)
        if (_autoLoadEnabled.value != autoOn) {
            _autoLoadEnabled.value = autoOn
        }

        val entries = mutableListOf<RnaWallpaperEntry>()
        val seen = mutableSetOf<String>()
        val seenUris = mutableSetOf<String>()

        BUNDLED_WALLPAPER_FILES.forEach { fileName ->
            seen.add(fileName)
            if (!omitted.contains(fileName)) {
                val uri = "file:///android_asset/wallpapers/$fileName"
                seenUris.add(uri)
                entries.add(
                    RnaWallpaperEntry(
                        fileName = fileName,
                        uri = uri,
                        isBundled = true,
                        isLocalDownloaded = false,
                        isOmitted = false,
                        isCustom = false
                    )
                )
            }
        }

        val dirsToScan = listOf(wallpapersDir(appCtx), legacyDownloadedDir(appCtx))
        val downloadedFiles = mutableListOf<Pair<String, File>>()
        for (dir in dirsToScan) {
            if (!dir.isDirectory) continue
            val files = dir.listFiles()?.filter { file ->
                file.isFile &&
                    !file.name.endsWith(".tmp") &&
                    file.length() > 0L &&
                    validateWallpaperFileName(file.name) != null
            }.orEmpty()
            for (f in files) {
                if (seen.add(f.name)) {
                    downloadedFiles.add(f.name to f)
                }
            }
        }

        downloadedFiles.sortWith(compareBy({ !it.first.startsWith(CUSTOM_PREFIX) }, { it.first.lowercase() }))
        for ((name, file) in downloadedFiles) {
            val isCustom = name.startsWith(CUSTOM_PREFIX)
            if (isCustom || !omitted.contains(name)) {
                val uri = Uri.fromFile(file).toString()
                if (seenUris.add(uri)) {
                    entries.add(
                        RnaWallpaperEntry(
                            fileName = name,
                            uri = uri,
                            isBundled = false,
                            isLocalDownloaded = !isCustom,
                            isOmitted = false,
                            isCustom = isCustom
                        )
                    )
                }
            }
        }

        // Include any legacy custom wallpapers picked from file manager before v4.1.1
        for ((name, uri) in collectLegacyExternalCustomWallpaperFiles(appCtx)) {
            if (seenUris.add(uri)) {
                entries.add(
                    RnaWallpaperEntry(
                        fileName = name,
                        uri = uri,
                        isBundled = false,
                        isLocalDownloaded = false,
                        isOmitted = false,
                        isCustom = true
                    )
                )
            }
        }

        if (_wallpapers.value != entries) {
            _wallpapers.value = entries
        }
    }

    /**
     * Copies a custom static wallpaper picked from the file manager atomically into
     * filesDir/wallpapers/custom_<sha256>.<ext> (deduplicated by content hash) so it
     * appears in both the Wallpapers grid and Profile "In-App Photos" picker.
     */
    suspend fun registerCustomWallpaper(context: Context, sourceUriString: String): String =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val trimmed = sourceUriString.trim()
            if (trimmed.isEmpty()) return@withContext trimmed
            if (trimmed.startsWith("file:///android_asset/") || trimmed.startsWith("asset:///")) {
                return@withContext trimmed
            }
            val parsedUri = runCatching {
                if (trimmed.startsWith("/")) Uri.fromFile(File(trimmed)) else Uri.parse(trimmed)
            }.getOrNull() ?: return@withContext trimmed

            // Skip re-copying if already inside our internal wallpapers directory
            if (parsedUri.scheme == "file") {
                val path = parsedUri.path.orEmpty()
                val existing = runCatching { File(path).canonicalFile }.getOrNull()
                val wpDir = runCatching { wallpapersDir(appCtx).canonicalFile }.getOrNull()
                if (existing != null && wpDir != null && existing.parentFile == wpDir && existing.isFile) {
                    refreshLocalState(appCtx)
                    return@withContext Uri.fromFile(existing).toString()
                }
            }

            val ext = run {
                val rawExt = trimmed.substringBefore('?').substringAfterLast('.', "").lowercase()
                when (rawExt) {
                    "jpg", "jpeg", "png", "webp" -> if (rawExt == "jpeg") "jpg" else rawExt
                    else -> "jpg"
                }
            }
            val tmpFile = File(wallpapersDir(appCtx), "${CUSTOM_PREFIX}pending_${System.currentTimeMillis()}.tmp")
            try {
                val inputStream = when (parsedUri.scheme?.lowercase()) {
                    "content" -> appCtx.contentResolver.openInputStream(parsedUri)
                    "file" -> parsedUri.path?.let { File(it) }?.takeIf { it.isFile }?.inputStream()
                    else -> File(trimmed).takeIf { it.isFile }?.inputStream()
                } ?: return@withContext trimmed

                val digest = MessageDigest.getInstance("SHA-256")
                val header = ByteArray(12)
                var headerRead = 0
                var totalBytes = 0L
                inputStream.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            if (headerRead < header.size) {
                                val take = minOf(read, header.size - headerRead)
                                System.arraycopy(buffer, 0, header, headerRead, take)
                                headerRead += take
                            }
                            totalBytes += read
                            if (totalBytes > MAX_WALLPAPER_BYTES) {
                                throw IllegalStateException("Custom wallpaper exceeds 18MB limit")
                            }
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
                if (totalBytes < 256L || !looksLikeImageHeader(header, headerRead)) {
                    runCatching { tmpFile.delete() }
                    return@withContext trimmed
                }
                val hashPrefix = digest.digest().take(5).joinToString("") { "%02x".format(it) }
                val fileName = "${CUSTOM_PREFIX}${hashPrefix}.$ext"
                val target = resolveSafeChild(wallpapersDir(appCtx), fileName) ?: run {
                    runCatching { tmpFile.delete() }
                    return@withContext trimmed
                }
                if (target.isFile && target.length() > 0L) {
                    runCatching { tmpFile.delete() }
                } else if (!tmpFile.renameTo(target)) {
                    tmpFile.copyTo(target, overwrite = true)
                    runCatching { tmpFile.delete() }
                }
                removeOmittedFlag(appCtx, fileName)
                val finalUri = Uri.fromFile(target).toString()
                // Unhide if the user previously removed this custom image
                val hidden = prefs(appCtx).getStringSet(KEY_HIDDEN_CUSTOM_URIS, emptySet()).orEmpty()
                if (hidden.contains(finalUri) || hidden.contains(trimmed)) {
                    val nextHidden = hidden.toMutableSet().apply {
                        remove(finalUri)
                        remove(trimmed)
                    }
                    prefs(appCtx).edit().putStringSet(KEY_HIDDEN_CUSTOM_URIS, nextHidden).apply()
                }
                refreshLocalState(appCtx)
                finalUri
            } catch (e: Exception) {
                Log.w(TAG, "Failed to register custom wallpaper: ${e.message}")
                runCatching { tmpFile.delete() }
                trimmed
            }
        }

    fun startAutoLoadSyncIfEnabled(context: Context, forceCheck: Boolean = false) {
        val appCtx = context.applicationContext
        if (!forceCheck && _isSyncing.value) return

        appScope.launch {
            refreshLocalState(appCtx)
            if (!isAutoLoadEnabled(appCtx)) return@launch
            syncMutex.withLock {
                if (!prefs(appCtx).getBoolean(KEY_AUTO_LOAD, true)) return@withLock
                _isSyncing.value = true
                _syncStatusText.value = "Checking wallpapers…"
                try {
                    val remoteNames = fetchRemoteListInternal()
                    if (remoteNames.isEmpty()) {
                        _syncStatusText.value = null
                        return@withLock
                    }
                    val omitted = getOmittedSet(appCtx)
                    val missing = remoteNames.filter { name ->
                        !BUNDLED_WALLPAPER_FILES.contains(name) &&
                            !omitted.contains(name) &&
                            localFileFor(appCtx, name) == null
                    }
                    if (missing.isEmpty()) {
                        _syncStatusText.value = null
                        return@withLock
                    }
                    var downloadedCount = 0
                    var pendingRefresh = 0
                    for ((idx, name) in missing.withIndex()) {
                        if (!prefs(appCtx).getBoolean(KEY_AUTO_LOAD, true)) break
                        if (getOmittedSet(appCtx).contains(name)) continue
                        _syncStatusText.value = "Downloading ${downloadedCount + 1}/${missing.size}…"
                        val ok = downloadFileAtomicInternal(appCtx, name)
                        if (ok) {
                            downloadedCount++
                            pendingRefresh++
                            // Batch grid refreshes when picker is open to prevent TV lag/recomposition storms
                            val pickerOpen = activePickerScreens.get() > 0
                            if (!pickerOpen || pendingRefresh >= 3 || idx == missing.lastIndex) {
                                pendingRefresh = 0
                                refreshLocalState(appCtx)
                            }
                        }
                        // Give TV CPU, flash eMMC, and image decoder breathing room between downloads
                        delay(if (activePickerScreens.get() > 0) 650L else 280L)
                    }
                    if (pendingRefresh > 0) {
                        refreshLocalState(appCtx)
                    }
                    _syncStatusText.value = null
                } catch (e: Exception) {
                    Log.w(TAG, "Auto-load wallpaper sync failed: ${e.message}")
                    _syncStatusText.value = null
                } finally {
                    _isSyncing.value = false
                }
            }
        }
    }

    suspend fun fetchRemoteGalleryItems(context: Context): Result<List<RnaRemoteGalleryItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                refreshLocalState(appCtx)
                val omitted = getOmittedSet(appCtx)
                val remoteNames = fetchRemoteListInternal()
                val allNames = (remoteNames + BUNDLED_WALLPAPER_FILES).distinct()
                    .filter { validateWallpaperFileName(it) != null }
                allNames.map { name ->
                    val isBundled = BUNDLED_WALLPAPER_FILES.contains(name)
                    val localFile = if (isBundled) null else localFileFor(appCtx, name)
                    val isInstalled = isBundled || localFile != null
                    val url = if (isBundled) {
                        "file:///android_asset/wallpapers/$name"
                    } else {
                        remoteUrlFor(name).orEmpty()
                    }
                    RnaRemoteGalleryItem(
                        fileName = name,
                        remoteUrl = url,
                        isInstalled = isInstalled && !omitted.contains(name),
                        isBundled = isBundled,
                        isOmitted = omitted.contains(name),
                        localFileUri = localFile?.let { Uri.fromFile(it).toString() }
                    )
                }
            }
        }

    suspend fun downloadSingleWallpaper(context: Context, fileName: String): Boolean =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val safe = validateWallpaperFileName(fileName) ?: return@withContext false
            if (BUNDLED_WALLPAPER_FILES.contains(safe)) {
                removeOmittedFlag(appCtx, safe)
                refreshLocalState(appCtx)
                return@withContext true
            }
            val ok = downloadFileAtomicInternal(appCtx, safe)
            if (ok) {
                removeOmittedFlag(appCtx, safe)
                refreshLocalState(appCtx)
            }
            ok
        }

    fun deleteAndOmitWallpaper(context: Context, fileName: String, rawUri: String? = null) {
        val appCtx = context.applicationContext
        val safe = validateWallpaperFileName(fileName)
        val isCustomEntry = safe?.startsWith(CUSTOM_PREFIX) == true ||
            (!rawUri.isNullOrBlank() &&
                !rawUri.startsWith("file:///android_asset/") &&
                !rawUri.contains("/$WALLPAPERS_DIR_NAME/"))

        if (isCustomEntry) {
            if (!rawUri.isNullOrBlank()) {
                val hidden = prefs(appCtx).getStringSet(KEY_HIDDEN_CUSTOM_URIS, emptySet()).orEmpty().toMutableSet()
                hidden.add(rawUri)
                prefs(appCtx).edit().putStringSet(KEY_HIDDEN_CUSTOM_URIS, hidden).apply()
            }
            if (safe != null && safe.startsWith(CUSTOM_PREFIX)) {
                appScope.launch {
                    val customFile = resolveSafeChild(wallpapersDir(appCtx), safe)
                    if (customFile != null && customFile.exists() && !customFile.delete()) {
                        Log.w(TAG, "Failed to delete custom wallpaper: ${customFile.name}")
                    }
                    refreshLocalState(appCtx)
                }
            } else {
                refreshLocalStateAsync(appCtx)
            }
            return
        }

        if (safe == null) return
        val updatedOmitted = getOmittedSet(appCtx).toMutableSet().apply { add(safe) }
        prefs(appCtx).edit().putStringSet(KEY_OMITTED, updatedOmitted).apply()
        _omittedFileNames.value = updatedOmitted

        if (!BUNDLED_WALLPAPER_FILES.contains(safe)) {
            appScope.launch {
                val primary = resolveSafeChild(wallpapersDir(appCtx), safe)
                if (primary != null && primary.exists() && !primary.delete()) {
                    Log.w(TAG, "Failed to delete wallpaper file: ${primary.name}")
                }
                val legacyDir = legacyDownloadedDir(appCtx)
                if (legacyDir.isDirectory) {
                    val legacy = resolveSafeChild(legacyDir, safe)
                    if (legacy != null && legacy.exists() && !legacy.delete()) {
                        Log.w(TAG, "Failed to delete legacy wallpaper file: ${legacy.name}")
                    }
                }
                refreshLocalState(appCtx)
            }
        } else {
            refreshLocalStateAsync(appCtx)
        }
    }

    suspend fun restoreOmittedWallpaper(context: Context, fileName: String): Boolean =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val safe = validateWallpaperFileName(fileName) ?: return@withContext false
            removeOmittedFlag(appCtx, safe)
            if (BUNDLED_WALLPAPER_FILES.contains(safe) || localFileFor(appCtx, safe) != null) {
                refreshLocalState(appCtx)
                return@withContext true
            }
            val ok = downloadFileAtomicInternal(appCtx, safe)
            refreshLocalState(appCtx)
            ok
        }

    private fun removeOmittedFlag(context: Context, safeFileName: String) {
        val updated = getOmittedSet(context).toMutableSet().apply { remove(safeFileName) }
        prefs(context).edit().putStringSet(KEY_OMITTED, updated).apply()
        _omittedFileNames.value = updated
    }

    private fun fetchRemoteListInternal(): List<String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(REMOTE_LIST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                Log.w(TAG, "wp_list.txt HTTP $code")
                return emptyList()
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(1024)
                var total = 0
                while (total < 64 * 1024) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                    total += read
                }
                sb.toString()
            }
            body.split(',', '\n', '\r')
                .mapNotNull { validateWallpaperFileName(it) }
                .distinct()
        } catch (e: Exception) {
            Log.w(TAG, "Error fetching wp_list.txt: ${e.message}")
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun downloadFileAtomicInternal(context: Context, fileName: String): Boolean {
        val safe = validateWallpaperFileName(fileName) ?: return false
        val target = resolveSafeChild(wallpapersDir(context), safe) ?: return false
        val tmp = File(wallpapersDir(context), "$safe.tmp")
        val urlStr = remoteUrlFor(safe) ?: return false

        _downloadingFileNames.value = _downloadingFileNames.value + safe
        return perFileMutex.withLock {
            var conn: HttpURLConnection? = null
            try {
                if (target.isFile && target.length() > 0L) return@withLock true
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    Log.w(TAG, "Wallpaper $safe returned HTTP $code")
                    return@withLock false
                }
                val contentLength = conn.contentLengthLong
                if (contentLength > MAX_WALLPAPER_BYTES) {
                    Log.w(TAG, "Wallpaper $safe exceeds max size: $contentLength")
                    return@withLock false
                }
                var bytesWritten = 0L
                val header = ByteArray(12)
                var headerRead = 0
                conn.inputStream.use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            if (headerRead < header.size) {
                                val take = minOf(read, header.size - headerRead)
                                System.arraycopy(buffer, 0, header, headerRead, take)
                                headerRead += take
                            }
                            bytesWritten += read
                            if (bytesWritten > MAX_WALLPAPER_BYTES) {
                                throw IllegalStateException("Download exceeded size limit")
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
                if (bytesWritten < 256L || !looksLikeImageHeader(header, headerRead)) {
                    Log.w(TAG, "Wallpaper $safe failed image header validation ($bytesWritten bytes)")
                    if (tmp.exists() && !tmp.delete()) {
                        Log.w(TAG, "Failed to clean invalid tmp file ${tmp.name}")
                    }
                    return@withLock false
                }
                if (target.exists() && !target.delete()) {
                    Log.w(TAG, "Could not replace existing file ${target.name}")
                }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    if (!tmp.delete()) {
                        Log.w(TAG, "Failed to delete tmp file after copy fallback ${tmp.name}")
                    }
                }
                true
            } catch (e: Exception) {
                Log.w(TAG, "Failed downloading wallpaper $safe: ${e.message}")
                if (tmp.exists() && !tmp.delete()) {
                    Log.w(TAG, "Failed to clean tmp file on error ${tmp.name}")
                }
                false
            } finally {
                conn?.disconnect()
                _downloadingFileNames.value = _downloadingFileNames.value - safe
            }
        }
    }

    private fun looksLikeImageHeader(header: ByteArray, length: Int): Boolean {
        if (length < 4) return false
        val isJpeg = (header[0].toInt() and 0xFF) == 0xFF &&
            (header[1].toInt() and 0xFF) == 0xD8 &&
            (header[2].toInt() and 0xFF) == 0xFF
        val isPng = (header[0].toInt() and 0xFF) == 0x89 &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte()
        val isWebp = length >= 12 &&
            header[0] == 'R'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() &&
            header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() &&
            header[11] == 'P'.code.toByte()
        return isJpeg || isPng || isWebp
    }
}
