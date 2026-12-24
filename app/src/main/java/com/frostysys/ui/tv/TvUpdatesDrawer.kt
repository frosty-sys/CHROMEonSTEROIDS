package com.frostysys.ui.tv

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.text.Html
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.frostysys.BuildConfig
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

internal const val RNA_WEBSITE_BASE_URL = "https://frosty-sys.github.io/rnatv"
internal const val RNA_APPS_BASE_URL = "$RNA_WEBSITE_BASE_URL/apps"
internal const val RNA_APPS_LIST_URL = "$RNA_APPS_BASE_URL/apps.txt"
internal const val RNA_APPS_JSON_URL = "$RNA_APPS_BASE_URL/apps.json"
internal const val RNA_UPDATE_DESC_URL = "$RNA_WEBSITE_BASE_URL/description.txt"
internal val RNA_UPDATE_APK_URL: String
    get() = "https://github.com/${RnaUpdateManager.GITHUB_REPO}/releases/download/v${BuildConfig.VERSION_NAME}/RNA-v${BuildConfig.VERSION_NAME}-github.apk"
private const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

data class StoreRemoteAppItem(
    val index: Int,
    val folderId: String = "",
    val name: String,
    val logoUrl: String,
    val descriptionUrl: String,
    val fallbackDescriptionUrl: String,
    val apkUrl: String,
    val fallbackApkUrl: String? = null,
    val initialDescription: String = "",
    val isHardcodedPlugin: Boolean = false,
    val statusBadge: String = "",
    val targetFileName: String = "",
    val expectedSha256: String = "",
    val checksumsUrl: String = ""
)

sealed interface ApkDownloadStatus {
    data object Idle : ApkDownloadStatus
    data class Downloading(
        val downloadedMb: Float,
        val remainingMb: Float,
        val totalMb: Float,
        val progressFraction: Float
    ) : ApkDownloadStatus
    data class Completed(
        val apkFile: File,
        val downloadedMb: Float
    ) : ApkDownloadStatus
    data class ChecksumFailed(
        val apkFile: File,
        val expectedSha: String,
        val actualSha: String,
        val reason: String,
        val downloadedMb: Float = 0f
    ) : ApkDownloadStatus
    data class Error(val message: String) : ApkDownloadStatus
}

private enum class UpdatesDrawerScreen {
    RNA_UPDATER,
    MORE_APPS_LIST,
    MORE_APP_DETAIL
}

/**
 * Checks whether the device currently has an active internet connection.
 */
internal fun hasActiveInternetConnection(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Exception) {
        false
    }
}

/**
 * Opens an HTTP/HTTPS connection following redirects with a standard browser User-Agent.
 */
internal fun openResilientConnection(
    urlString: String,
    connectTimeoutMs: Int = 10000,
    readTimeoutMs: Int = 15000
): HttpURLConnection {
    var currentUrl = urlString.trim()
    for (redirects in 0 until 8) {
        val parsed = URL(currentUrl)
        val host = parsed.host?.lowercase(Locale.US).orEmpty()
        val requiresHttps = host.endsWith("github.com") ||
            host.endsWith("githubusercontent.com") ||
            host.endsWith("github.io")
        if (requiresHttps && !parsed.protocol.equals("https", ignoreCase = true)) {
            throw SecurityException("Blocked non-HTTPS redirect to $currentUrl")
        }
        val conn = (parsed.openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("User-Agent", BROWSER_USER_AGENT)
            setRequestProperty("Accept", "*/*")
        }
        val code = conn.responseCode
        if (code in 300..399) {
            val location = conn.getHeaderField("Location")
            conn.disconnect()
            if (location.isNullOrBlank()) {
                throw IllegalStateException("Redirect (HTTP $code) missing Location header")
            }
            val nextUrl = URL(parsed, location).toString()
            if (requiresHttps && !nextUrl.startsWith("https://", ignoreCase = true)) {
                throw SecurityException("Blocked downgrade redirect to $nextUrl")
            }
            currentUrl = nextUrl
            continue
        }
        return conn
    }
    throw IllegalStateException("Too many redirects while downloading")
}

/**
 * Fetches raw text from a plain-text or HTML endpoint and cleans out wrapper tags.
 */
internal suspend fun fetchRemoteRawText(url: String, fallbackUrl: String? = null): String? =
    withContext(Dispatchers.IO) {
        val candidates = listOfNotNull(url, fallbackUrl).distinct()
        for (candidate in candidates) {
            try {
                val conn = openResilientConnection(candidate, connectTimeoutMs = 8000, readTimeoutMs = 10000)
                val code = conn.responseCode
                val raw = if (code == HttpURLConnection.HTTP_OK) {
                    conn.inputStream.bufferedReader().use { it.readText() }.trim()
                } else null
                conn.disconnect()

                if (code == HttpURLConnection.HTTP_OK && raw != null && isValidServerTextPayload(raw)) {
                    return@withContext cleanRawDescriptionText(raw)
                }
            } catch (_: Exception) {
            }
        }
        null
    }

private fun isValidServerTextPayload(raw: String): Boolean {
    if (raw.isBlank()) return false
    val lower = raw.lowercase(Locale.US)
    if (lower.contains("404 not found") ||
        lower.contains("<title>404") ||
        lower.contains("error 404") ||
        lower.contains("page not found")
    ) {
        return false
    }
    return true
}

private fun cleanRawDescriptionText(raw: String): String {
    val trimmed = raw.trim()
    val hasRealHtmlTags = Regex("<(?:html|body|p|br|div|span|h[1-6]|ul|ol|li|b|i|strong|em|a)\\b[^>]*>", RegexOption.IGNORE_CASE)
        .containsMatchIn(trimmed)
    return if (hasRealHtmlTags) {
        val parsed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Html.fromHtml(trimmed, Html.FROM_HTML_MODE_COMPACT).toString()
        } else {
            @Suppress("DEPRECATION")
            Html.fromHtml(trimmed).toString()
        }
        parsed.trim().ifBlank { trimmed }
    } else {
        trimmed
    }
}

/**
 * Checks whether an image/logo URL exists on the server.
 */
private fun checkRemoteAssetExists(url: String): Boolean {
    if (url.isBlank()) return false
    return try {
        val conn = openResilientConnection(url, connectTimeoutMs = 4500, readTimeoutMs = 4500)
        val code = conn.responseCode
        val contentType = conn.contentType?.lowercase(Locale.US).orEmpty()
        conn.disconnect()
        code == HttpURLConnection.HTTP_OK && !contentType.contains("text/html")
    } catch (_: Exception) {
        false
    }
}

/**
 * Strictly verifies whether a real APK file exists on the remote server by checking HTTP 200,
 * rejecting HTML/text 404 pages, and verifying the 4-byte ZIP/APK magic header (PK\x03\x04).
 */
internal fun checkRemoteApkExists(url: String, fallbackUrl: String? = null): Boolean {
    val candidates = listOfNotNull(url.takeIf { it.isNotBlank() }, fallbackUrl?.takeIf { it.isNotBlank() }).distinct()
    for (candidate in candidates) {
        try {
            val conn = openResilientConnection(candidate, connectTimeoutMs = 8000, readTimeoutMs = 10000)
            val code = conn.responseCode
            val contentType = conn.contentType?.lowercase(Locale.US).orEmpty()
            if (code == HttpURLConnection.HTTP_OK && !contentType.contains("text/html")) {
                val magic = ByteArray(4)
                val readBytes = conn.inputStream.use { stream ->
                    var offset = 0
                    while (offset < 4) {
                        val r = stream.read(magic, offset, 4 - offset)
                        if (r <= 0) break
                        offset += r
                    }
                    offset
                }
                conn.disconnect()
                if (readBytes == 4 &&
                    magic[0] == 0x50.toByte() &&
                    magic[1] == 0x4B.toByte() &&
                    magic[2] == 0x03.toByte() &&
                    magic[3] == 0x04.toByte()
                ) {
                    return true
                }
            } else {
                conn.disconnect()
            }
        } catch (_: Exception) {
        }
    }
    return false
}

/**
 * Resolves the target file in the device's Downloads folder (`Environment.DIRECTORY_DOWNLOADS`),
 * falling back to app-specific external Downloads if direct write is restricted by OS policy.
 */
internal fun resolveDeviceDownloadsFile(context: Context, fileName: String): File {
    return try {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!publicDownloads.exists()) {
            publicDownloads.mkdirs()
        }
        val candidate = File(publicDownloads, fileName)
        // Test if writable or creatable
        if (publicDownloads.canWrite() || (!candidate.exists() && runCatching { candidate.createNewFile(); candidate.delete() }.getOrDefault(false))) {
            candidate
        } else {
            val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "Downloads").apply { mkdirs() }
            if (!fallbackDir.exists()) fallbackDir.mkdirs()
            File(fallbackDir, fileName)
        }
    } catch (_: Exception) {
        val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "Downloads").apply { mkdirs() }
        if (!fallbackDir.exists()) fallbackDir.mkdirs()
        File(fallbackDir, fileName)
    }
}

/**
 * Opens the Android system settings screen to allow installing unknown apps for RNA,
 * and/or launches the system package installer for the downloaded APK file.
 */
internal fun openFDroidForAppUpdate(context: Context) {
    val packageName = context.packageName
    val fdroidWebUrl = "https://f-droid.org/packages/$packageName/"
    val candidateIntents = buildList {
        add(
            Intent(Intent.ACTION_VIEW, Uri.parse(fdroidWebUrl)).apply {
                setPackage("org.fdroid.fdroid")
            }
        )
        add(
            Intent(Intent.ACTION_VIEW, Uri.parse(fdroidWebUrl)).apply {
                setPackage("org.fdroid.basic")
            }
        )
        add(Intent(Intent.ACTION_VIEW, Uri.parse("fdroid.app://details?id=$packageName")))
        context.packageManager.getLaunchIntentForPackage("org.fdroid.fdroid")?.let { add(it) }
        context.packageManager.getLaunchIntentForPackage("org.fdroid.basic")?.let { add(it) }
        add(Intent(Intent.ACTION_VIEW, Uri.parse(fdroidWebUrl)))
    }
    for (intent in candidateIntents) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return
        } catch (_: Exception) {
        }
    }
    Toast.makeText(
        context,
        "Open F-Droid on your TV to check for RNA. TV updates.",
        Toast.LENGTH_LONG
    ).show()
}

internal fun openAllowInstallUnknownAppsSettings(context: Context) {
    if (BuildConfig.IS_FDROID) return
    val intents = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            add(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }
        add(Intent(Settings.ACTION_SECURITY_SETTINGS))
        add(Intent(Settings.ACTION_SETTINGS))
    }
    for (intent in intents) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return
        } catch (_: Exception) {
        }
    }
    Toast.makeText(context, "Open Settings > Security > Install Unknown Apps", Toast.LENGTH_LONG).show()
}

internal fun promptInstallApkFile(context: Context, apkFile: File): Boolean {
    if (BuildConfig.IS_FDROID) return false
    if (!apkFile.exists()) {
        Toast.makeText(context, "APK file no longer exists", Toast.LENGTH_SHORT).show()
        return false
    }
    // Check if permission to install packages is already granted on Android O+
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val canInstall = runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        if (!canInstall) {
            Toast.makeText(
                context,
                "Allow 'Install unknown apps' for RNA. TV, then tap Install APK Now.",
                Toast.LENGTH_LONG
            ).show()
            openAllowInstallUnknownAppsSettings(context)
            return false
        }
    }
    return try {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val launchFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            if (context !is android.app.Activity) Intent.FLAG_ACTIVITY_NEW_TASK else 0

        // Build ordered candidate intents that explicitly target the system Package Installer
        // so RNA's own FileExplorerActivity never intercepts the APK intent and bounces back.
        val pm = context.packageManager
        val systemInstallerPackages = listOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.miui.packageinstaller"
        )
        val candidates = mutableListOf<Intent>()
        @Suppress("DEPRECATION")
        val baseInstallIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            data = contentUri
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            putExtra(Intent.EXTRA_RETURN_RESULT, false)
            addFlags(launchFlags)
        }
        val baseViewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(launchFlags)
        }
        val resolvedViewHandlers = runCatching {
            pm.queryIntentActivities(baseViewIntent, 0)
        }.getOrDefault(emptyList())
        val externalInstallerInfo = resolvedViewHandlers.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName.orEmpty()
            pkg.isNotBlank() && pkg != context.packageName &&
                (pkg in systemInstallerPackages || pkg.contains("packageinstaller", ignoreCase = true))
        } ?: resolvedViewHandlers.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName.orEmpty()
            pkg.isNotBlank() && pkg != context.packageName
        }

        if (externalInstallerInfo != null) {
            val targetPkg = externalInstallerInfo.activityInfo.packageName
            val targetCls = externalInstallerInfo.activityInfo.name
            runCatching { context.grantUriPermission(targetPkg, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            candidates.add(Intent(baseViewIntent).apply { setClassName(targetPkg, targetCls) })
        }
        for (pkg in systemInstallerPackages) {
            runCatching { context.grantUriPermission(pkg, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            candidates.add(Intent(baseInstallIntent).apply { `package` = pkg })
        }
        candidates.add(baseInstallIntent)
        candidates.add(baseViewIntent)

        for (intent in candidates) {
            try {
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
            }
        }
        throw IllegalStateException("No system package installer available")
    } catch (e: Exception) {
        Toast.makeText(
            context,
            "Could not open installer: ${e.message ?: "check install permission"}",
            Toast.LENGTH_LONG
        ).show()
        false
    }
}

/**
 * Shared resilient APK downloader used by both Mobile Updates and TV Updates.
 * Strictly no-ops on F-Droid builds.
 */
internal suspend fun downloadRnaApkUpdate(
    context: Context,
    primaryUrl: String = RNA_UPDATE_APK_URL,
    fallbackUrl: String? = null,
    targetFileName: String = "rna.apk",
    expectedSha256Hint: String = "",
    checksumsUrlHint: String = "",
    missingMessage: String = "No app file found on server",
    onStatusChange: (ApkDownloadStatus) -> Unit
) {
    if (BuildConfig.IS_FDROID) return
    suspend fun emitStatus(status: ApkDownloadStatus) = withContext(Dispatchers.Main) {
        onStatusChange(status)
    }
    if (!hasActiveInternetConnection(context)) {
        emitStatus(ApkDownloadStatus.Error("No internet connection"))
        return
    }

    emitStatus(
        ApkDownloadStatus.Downloading(
            downloadedMb = 0f,
            remainingMb = 0f,
            totalMb = 0f,
            progressFraction = 0.02f
        )
    )

    withContext(Dispatchers.IO) {
        val urlsToTry = listOfNotNull(
            primaryUrl.takeIf { it.isNotBlank() },
            fallbackUrl?.takeIf { it.isNotBlank() }
        ).distinct()
        var lastError = missingMessage

        for (candidateUrl in urlsToTry) {
            if (!isActive) return@withContext
            try {
                val conn = openResilientConnection(candidateUrl, connectTimeoutMs = 12000, readTimeoutMs = 25000)
                val responseCode = conn.responseCode
                val contentType = conn.contentType?.lowercase(Locale.US).orEmpty()

                if (responseCode != HttpURLConnection.HTTP_OK || contentType.contains("text/html")) {
                    conn.disconnect()
                    lastError = if (responseCode != HttpURLConnection.HTTP_OK) {
                        "Download failed (HTTP $responseCode)"
                    } else {
                        "Server returned an HTML page instead of an APK"
                    }
                    continue
                }

                val totalBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    conn.contentLengthLong
                } else {
                    conn.contentLength.toLong()
                }
                val destFile = com.frostysys.util.RnaApkVerifier.stagedApkFile(context, targetFileName)
                val tmpFile = File(destFile.parentFile, "${destFile.name}.tmp")
                if (tmpFile.exists()) runCatching { tmpFile.delete() }

                var downloadedBytes = 0L
                val buffer = ByteArray(32 * 1024)
                var verifiedMagicHeader = false
                var lastEmitMs = 0L
                conn.inputStream.use { input ->
                    val magic = ByteArray(4)
                    var mOff = 0
                    while (mOff < 4) {
                        val r = input.read(magic, mOff, 4 - mOff)
                        if (r <= 0) break
                        mOff += r
                    }
                    if (mOff == 4 &&
                        magic[0] == 0x50.toByte() &&
                        magic[1] == 0x4B.toByte() &&
                        magic[2] == 0x03.toByte() &&
                        magic[3] == 0x04.toByte()
                    ) {
                        verifiedMagicHeader = true
                        FileOutputStream(tmpFile).use { output ->
                            output.write(magic, 0, 4)
                            downloadedBytes += 4
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1 && isActive) {
                                output.write(buffer, 0, read)
                                downloadedBytes += read

                                val now = android.os.SystemClock.elapsedRealtime()
                                if (now - lastEmitMs >= 100L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                                    lastEmitMs = now
                                    val dlMb = downloadedBytes.toFloat() / (1024f * 1024f)
                                    val totMb = if (totalBytes > 0L) {
                                        totalBytes.toFloat() / (1024f * 1024f)
                                    } else {
                                        (dlMb + 2.5f)
                                    }
                                    val remMb = (totMb - dlMb).coerceAtLeast(0f)
                                    val frac = if (totalBytes > 0L) {
                                        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0.02f, 0.99f)
                                    } else {
                                        (dlMb / totMb).coerceIn(0.08f, 0.92f)
                                    }
                                    emitStatus(
                                        ApkDownloadStatus.Downloading(
                                            downloadedMb = dlMb,
                                            remainingMb = remMb,
                                            totalMb = totMb,
                                            progressFraction = frac
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                }
                conn.disconnect()

                if (!isActive) {
                    runCatching { if (tmpFile.exists()) tmpFile.delete() }
                    return@withContext
                }

                if (!verifiedMagicHeader) {
                    runCatching { if (tmpFile.exists()) tmpFile.delete() }
                    lastError = "Downloaded file is not a valid APK."
                    continue
                }
                if (destFile.exists()) runCatching { destFile.delete() }
                if (!tmpFile.renameTo(destFile)) {
                    tmpFile.copyTo(destFile, overwrite = true)
                    runCatching { tmpFile.delete() }
                }
                val derivedNames = com.frostysys.util.RnaApkVerifier.deriveCanonicalReleaseAssetNames(
                    context = context,
                    apkFile = destFile,
                    expectedPackageName = context.packageName
                )
                val assetName = targetFileName.takeIf { it.isNotBlank() && !it.equals("rna.apk", ignoreCase = true) }
                    ?: derivedNames.firstOrNull()
                    ?: com.frostysys.util.RnaApkVerifier.extractAssetBasename(primaryUrl)
                        .ifBlank { com.frostysys.util.RnaApkVerifier.extractAssetBasename(candidateUrl) }
                        .ifBlank { destFile.name }
                val sha256Disabled = RnaUpdateManager.isSha256CheckDisabled(context)
                val fallbackSums = buildList {
                    if (checksumsUrlHint.isNotBlank()) add(checksumsUrlHint)
                    com.frostysys.util.RnaApkVerifier.deriveChecksumsUrl(candidateUrl)?.let { add(it) }
                    add(com.frostysys.util.RnaApkVerifier.WEBSITE_CHECKSUMS_URL)
                }.distinct()
                val expectedSha = if (sha256Disabled) "" else expectedSha256Hint.ifBlank {
                    com.frostysys.util.RnaApkVerifier.fetchExpectedSha256ForAsset(
                        originalReleaseUrl = primaryUrl,
                        assetFileName = assetName,
                        fallbackSumsUrls = fallbackSums,
                        candidateAssetNames = derivedNames
                    ).orEmpty()
                }
                val verify = com.frostysys.util.RnaApkVerifier.verifyUpdateApk(
                    context = context,
                    apkFile = destFile,
                    expectedPackageName = context.packageName,
                    requireUpgradeVersion = true,
                    expectedSha256Hex = expectedSha.takeIf { it.isNotBlank() },
                    requireChecksum = !sha256Disabled
                )
                val finalMb = (downloadedBytes.toFloat() / (1024f * 1024f)).coerceAtLeast(0.01f)
                if (!verify.ok && verify.checksumFailed && verify.checksumUnavailable) {
                    emitStatus(
                        ApkDownloadStatus.ChecksumFailed(
                            apkFile = destFile,
                            expectedSha = verify.expectedSha256,
                            actualSha = verify.actualSha256,
                            reason = verify.reason.ifBlank { "SHA-256 checksum unavailable" },
                            downloadedMb = finalMb
                        )
                    )
                    return@withContext
                }
                if (!verify.ok) {
                    val reason = verify.reason.ifBlank { "Update verification failed" }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
                    }
                    emitStatus(ApkDownloadStatus.Error(reason))
                    return@withContext
                }

                emitStatus(
                    ApkDownloadStatus.Completed(
                        apkFile = destFile,
                        downloadedMb = finalMb
                    )
                )

                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        "Verified ${destFile.name} (${String.format(Locale.US, "%.1f", finalMb)} MB)",
                        Toast.LENGTH_LONG
                    ).show()
                    promptInstallApkFile(context, destFile)
                }
                return@withContext
            } catch (e: Exception) {
                lastError = "Download failed: ${e.message ?: e.javaClass.simpleName}"
            }
        }

        if (isActive) {
            emitStatus(ApkDownloadStatus.Error(lastError))
        }
    }
}

/**
 * Left-Side Android TV Style Sliding Drawer for RNA Updates & "More Apps" Storefront.
 */
@Composable
fun TvUpdatesSideDrawer(
    visible: Boolean,
    autoStartDownload: Boolean = false,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentScreen by remember { mutableStateOf(UpdatesDrawerScreen.RNA_UPDATER) }

    // ── RNA Updater State ──
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var hasCheckedUpdate by remember { mutableStateOf(false) }
    var parsedUpdateInfo by remember { mutableStateOf(RnaUpdateManager.cachedUpdateInfo) }
    var updateDescription by remember { mutableStateOf(RnaUpdateManager.cachedUpdateInfo?.fullChangelog.orEmpty()) }
    var updateCheckError by remember { mutableStateOf<String?>(null) }
    val rnaDownloadStatus by RnaBackgroundUpdateManager.tvStatus.collectAsState()
    val pluginDownloadStatus by RnaBackgroundUpdateManager.pluginStatus.collectAsState()

    // ── More Apps (1..20) State ──
    var isLoadingMoreApps by remember { mutableStateOf(false) }
    var isOfflineMoreApps by remember { mutableStateOf(false) }
    var availableStoreApps by remember { mutableStateOf<List<StoreRemoteAppItem>>(emptyList()) }
    var hasLoadedMoreAppsOnce by remember { mutableStateOf(false) }

    // ── Selected Store App Detail State ──
    var selectedStoreApp by remember { mutableStateOf<StoreRemoteAppItem?>(null) }
    var selectedAppDescription by remember { mutableStateOf("") }
    var isLoadingAppDescription by remember { mutableStateOf(false) }
    var storeAppDownloadStatus by remember { mutableStateOf<ApkDownloadStatus>(ApkDownloadStatus.Idle) }
    var storeAppDownloadJob by remember { mutableStateOf<Job?>(null) }

    val checkUpdatesBtnFocus = remember { FocusRequester() }

    LaunchedEffect(visible) {
        if (visible) {
            delay(80L)
            checkUpdatesBtnFocus.safeRequestFocus()
            if (!BuildConfig.IS_FDROID && updateDescription.isBlank()) {
                scope.launch {
                    val info = RnaUpdateManager.fetchLatestUpdateInfo(context)
                    if (info != null) {
                        parsedUpdateInfo = info
                        if (info.fullChangelog.isNotBlank()) {
                            updateDescription = info.fullChangelog
                        }
                    }
                }
            }
        }
    }

    BackHandler(enabled = visible) {
        when (currentScreen) {
            UpdatesDrawerScreen.MORE_APP_DETAIL -> {
                storeAppDownloadJob?.cancel()
                currentScreen = UpdatesDrawerScreen.MORE_APPS_LIST
            }
            UpdatesDrawerScreen.MORE_APPS_LIST -> {
                currentScreen = UpdatesDrawerScreen.RNA_UPDATER
            }
            UpdatesDrawerScreen.RNA_UPDATER -> {
                onDismiss()
            }
        }
    }

    fun startApkDownload(
        primaryUrl: String,
        fallbackUrl: String? = null,
        targetFileName: String,
        missingMessage: String = "No app file found in server",
        isSelfUpdate: Boolean = true,
        expectedPackageName: String? = null,
        expectedSha256Hint: String = "",
        checksumsUrlHint: String = "",
        onStatusChange: (ApkDownloadStatus) -> Unit
    ): Job {
        if (BuildConfig.IS_FDROID) {
            return scope.launch {}
        }
        return scope.launch {
            suspend fun emitStatus(status: ApkDownloadStatus) = withContext(Dispatchers.Main) {
                onStatusChange(status)
            }
            if (!hasActiveInternetConnection(context)) {
                emitStatus(ApkDownloadStatus.Error("No internet connection."))
                return@launch
            }

            emitStatus(
                ApkDownloadStatus.Downloading(
                    downloadedMb = 0f,
                    remainingMb = 0f,
                    totalMb = 0f,
                    progressFraction = 0.02f
                )
            )

            withContext(Dispatchers.IO) {
                val urlsToTry = listOfNotNull(
                    primaryUrl.takeIf { it.isNotBlank() },
                    fallbackUrl?.takeIf { it.isNotBlank() }
                ).distinct()
                var lastError = missingMessage

                for (candidateUrl in urlsToTry) {
                    if (!isActive) return@withContext
                    try {
                        val conn = openResilientConnection(candidateUrl, connectTimeoutMs = 12000, readTimeoutMs = 25000)
                        val responseCode = conn.responseCode
                        val contentType = conn.contentType?.lowercase(Locale.US).orEmpty()

                        if (responseCode != HttpURLConnection.HTTP_OK || contentType.contains("text/html")) {
                            conn.disconnect()
                            lastError = if (responseCode != HttpURLConnection.HTTP_OK) {
                                "Download failed (HTTP $responseCode)"
                            } else {
                                "Server returned HTML instead of an APK"
                            }
                            continue
                        }

                        val totalBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                            conn.contentLengthLong
                        } else {
                            conn.contentLength.toLong()
                        }
                        val destFile = com.frostysys.util.RnaApkVerifier.stagedApkFile(context, targetFileName)
                        val tmpFile = File(destFile.parentFile, "${destFile.name}.tmp")
                        if (tmpFile.exists()) runCatching { tmpFile.delete() }

                        var downloadedBytes = 0L
                        val buffer = ByteArray(32 * 1024)
                        var verifiedMagicHeader = false
                        var lastEmitMs = 0L
                        conn.inputStream.use { input ->
                            // Read first 4 bytes to guarantee it is a real APK/ZIP (PK\x03\x04) before writing
                            val magic = ByteArray(4)
                            var mOff = 0
                            while (mOff < 4) {
                                val r = input.read(magic, mOff, 4 - mOff)
                                if (r <= 0) break
                                mOff += r
                            }
                            if (mOff == 4 &&
                                magic[0] == 0x50.toByte() &&
                                magic[1] == 0x4B.toByte() &&
                                magic[2] == 0x03.toByte() &&
                                magic[3] == 0x04.toByte()
                            ) {
                                verifiedMagicHeader = true
                                FileOutputStream(tmpFile).use { output ->
                                    output.write(magic, 0, 4)
                                    downloadedBytes += 4
                                    var read: Int
                                    while (input.read(buffer).also { read = it } != -1 && isActive) {
                                        output.write(buffer, 0, read)
                                        downloadedBytes += read

                                        val now = android.os.SystemClock.elapsedRealtime()
                                        if (now - lastEmitMs >= 100L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                                            lastEmitMs = now
                                            val dlMb = downloadedBytes.toFloat() / (1024f * 1024f)
                                            val totMb = if (totalBytes > 0L) {
                                                totalBytes.toFloat() / (1024f * 1024f)
                                            } else {
                                                (dlMb + 2.5f)
                                            }
                                            val remMb = (totMb - dlMb).coerceAtLeast(0f)
                                            val frac = if (totalBytes > 0L) {
                                                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0.02f, 0.99f)
                                            } else {
                                                (dlMb / totMb).coerceIn(0.08f, 0.92f)
                                            }

                                            emitStatus(
                                                ApkDownloadStatus.Downloading(
                                                    downloadedMb = dlMb,
                                                    remainingMb = remMb,
                                                    totalMb = totMb,
                                                    progressFraction = frac
                                                )
                                            )
                                        }
                                    }
                                    output.flush()
                                }
                            }
                        }
                        conn.disconnect()

                        if (!isActive) {
                            runCatching { if (tmpFile.exists()) tmpFile.delete() }
                            return@withContext
                        }

                        if (!verifiedMagicHeader) {
                            runCatching { if (tmpFile.exists()) tmpFile.delete() }
                            lastError = "Downloaded file is not a valid APK."
                            continue
                        }
                        if (destFile.exists()) runCatching { destFile.delete() }
                        if (!tmpFile.renameTo(destFile)) {
                            tmpFile.copyTo(destFile, overwrite = true)
                            runCatching { tmpFile.delete() }
                        }
                        val resolvedPkg = expectedPackageName ?: context.packageName
                        val derivedNames = if (isSelfUpdate || !expectedPackageName.isNullOrBlank()) {
                            com.frostysys.util.RnaApkVerifier.deriveCanonicalReleaseAssetNames(context, destFile, resolvedPkg)
                        } else {
                            emptyList()
                        }
                        val assetName = targetFileName.takeIf {
                            it.isNotBlank() && !it.equals("rna.apk", ignoreCase = true) && !it.equals("plugin.apk", ignoreCase = true)
                        } ?: derivedNames.firstOrNull()
                            ?: com.frostysys.util.RnaApkVerifier.extractAssetBasename(primaryUrl)
                                .ifBlank { com.frostysys.util.RnaApkVerifier.extractAssetBasename(candidateUrl) }
                                .ifBlank { destFile.name }
                        val sha256Disabled = RnaUpdateManager.isSha256CheckDisabled(context)
                        val mustVerifyChecksum = !sha256Disabled && (isSelfUpdate || expectedPackageName == RnaUpdateManager.RNA_PLUGIN_PACKAGE)
                        val fallbackSums = buildList {
                            if (checksumsUrlHint.isNotBlank()) add(checksumsUrlHint)
                            com.frostysys.util.RnaApkVerifier.deriveChecksumsUrl(candidateUrl)?.let { add(it) }
                            if (mustVerifyChecksum) {
                                add(com.frostysys.util.RnaApkVerifier.WEBSITE_CHECKSUMS_URL)
                            }
                        }.distinct()
                        val expectedSha = if (sha256Disabled) "" else expectedSha256Hint.ifBlank {
                            com.frostysys.util.RnaApkVerifier.fetchExpectedSha256ForAsset(
                                originalReleaseUrl = primaryUrl,
                                assetFileName = assetName,
                                fallbackSumsUrls = fallbackSums,
                                candidateAssetNames = derivedNames
                            ).orEmpty()
                        }
                        val verify = if (isSelfUpdate || !expectedPackageName.isNullOrBlank()) {
                            com.frostysys.util.RnaApkVerifier.verifyUpdateApk(
                                context = context,
                                apkFile = destFile,
                                expectedPackageName = resolvedPkg,
                                requireUpgradeVersion = isSelfUpdate,
                                expectedSha256Hex = expectedSha.takeIf { it.isNotBlank() },
                                requireChecksum = mustVerifyChecksum
                            )
                        } else {
                            com.frostysys.util.RnaApkVerifier.verifyDownloadedStoreApk(
                                context = context,
                                apkFile = destFile,
                                expectedSha256Hex = expectedSha.takeIf { it.isNotBlank() }
                            )
                        }
                        val finalMb = (downloadedBytes.toFloat() / (1024f * 1024f)).coerceAtLeast(0.01f)
                        if (!verify.ok && verify.checksumFailed && verify.checksumUnavailable) {
                            emitStatus(
                                ApkDownloadStatus.ChecksumFailed(
                                    apkFile = destFile,
                                    expectedSha = verify.expectedSha256,
                                    actualSha = verify.actualSha256,
                                    reason = verify.reason.ifBlank { "SHA-256 checksum unavailable" },
                                    downloadedMb = finalMb
                                )
                            )
                            return@withContext
                        }
                        if (!verify.ok) {
                            val reason = verify.reason.ifBlank { "Update verification failed" }
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
                            }
                            emitStatus(ApkDownloadStatus.Error(reason))
                            return@withContext
                        }

                        emitStatus(
                            ApkDownloadStatus.Completed(
                                apkFile = destFile,
                                downloadedMb = finalMb
                            )
                        )

                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                context,
                                "Verified ${destFile.name} (${String.format(Locale.US, "%.1f", finalMb)} MB)",
                                Toast.LENGTH_LONG
                            ).show()
                            promptInstallApkFile(context, destFile)
                        }
                        return@withContext
                    } catch (e: Exception) {
                        lastError = "Download failed: ${e.message ?: e.javaClass.simpleName}"
                    }
                }

                if (isActive) {
                    emitStatus(ApkDownloadStatus.Error(lastError))
                }
            }
        }
    }

    fun checkAndDownloadRnaUpdate() {
        if (BuildConfig.IS_FDROID) return
        if (isCheckingUpdate || rnaDownloadStatus is ApkDownloadStatus.Downloading) return
        isCheckingUpdate = true
        updateCheckError = null
        scope.launch {
            if (!hasActiveInternetConnection(context)) {
                isCheckingUpdate = false
                updateCheckError = "No internet connection"
                return@launch
            }

            // Fetch latest RNA. TV release from GitHub Pages update.json / GitHub Releases API.
            // More Apps uses GitHub Pages apps/apps.txt so only listed folders are loaded.
            val latestInfo = RnaUpdateManager.fetchLatestUpdateInfo(context, forceRefresh = true)
            if (latestInfo != null) {
                parsedUpdateInfo = latestInfo
                if (latestInfo.fullChangelog.isNotBlank()) {
                    updateDescription = latestInfo.fullChangelog
                }
            }
            hasCheckedUpdate = true
            isCheckingUpdate = false

            val safeInfoUrl = latestInfo?.apkDownloadUrl
                ?.takeIf { it.isNotBlank() && !RnaUpdateManager.isPluginAsset(latestInfo.apkAssetName, it) }
            val primaryApkUrl = safeInfoUrl ?: RNA_UPDATE_APK_URL
            val fallbackApkUrl = if (primaryApkUrl != RNA_UPDATE_APK_URL) RNA_UPDATE_APK_URL else null
            val targetApkName = latestInfo?.apkAssetName
                ?.takeIf { it.isNotBlank() && !RnaUpdateManager.isPluginAsset(it) }
                ?: "RNA-v${latestInfo?.remoteVersionNormalized?.ifBlank { BuildConfig.VERSION_NAME } ?: BuildConfig.VERSION_NAME}-github.apk"

            RnaBackgroundUpdateManager.startTvUpdateDownload(
                context = context,
                primaryUrl = primaryApkUrl,
                fallbackUrl = fallbackApkUrl,
                targetFileName = targetApkName,
                versionLabel = latestInfo?.remoteVersionRaw.orEmpty(),
                expectedSha256Hint = latestInfo?.expectedSha256.orEmpty(),
                checksumsUrlHint = latestInfo?.checksumsUrl.orEmpty()
            )
        }
    }

    LaunchedEffect(visible, autoStartDownload) {
        if (visible && autoStartDownload && !BuildConfig.IS_FDROID) {
            delay(180L)
            if (rnaDownloadStatus !is ApkDownloadStatus.Downloading) {
                checkAndDownloadRnaUpdate()
            }
        }
    }

    fun buildHardcodedPluginItem(
        status: RnaPluginUpdateInfo? = null,
        overrideName: String? = null,
        overrideDescription: String? = null
    ): StoreRemoteAppItem {
        val installed = status?.installedVersion ?: RnaUpdateManager.getInstalledPluginVersion(context)
        val badge = when {
            status?.updateAvailable == true -> "Update Available"
            installed != null -> "Installed v$installed"
            else -> "Not Installed"
        }
        return StoreRemoteAppItem(
            index = 0,
            folderId = "plugin",
            name = overrideName?.takeIf { it.isNotBlank() } ?: "RNA Plugin",
            logoUrl = "",
            descriptionUrl = "$RNA_APPS_BASE_URL/plugin/description.txt",
            fallbackDescriptionUrl = "",
            apkUrl = status?.apkDownloadUrl.orEmpty(),
            fallbackApkUrl = "$RNA_APPS_BASE_URL/plugin/plugin.apk",
            initialDescription = overrideDescription?.takeIf { it.isNotBlank() } ?: RnaUpdateManager.RNA_PLUGIN_DESCRIPTION,
            isHardcodedPlugin = true,
            statusBadge = badge,
            targetFileName = status?.apkAssetName?.ifBlank { "RNA-Plugin-v0.04-github.apk" } ?: "RNA-Plugin-v0.04-github.apk",
            expectedSha256 = status?.expectedSha256.orEmpty(),
            checksumsUrl = status?.checksumsUrl.orEmpty()
        )
    }

    fun loadMoreAppsCatalog() {
        if (isLoadingMoreApps) return
        isLoadingMoreApps = true
        isOfflineMoreApps = false
        scope.launch {
            val initialPluginItem = buildHardcodedPluginItem()
            if (!hasActiveInternetConnection(context)) {
                isOfflineMoreApps = false
                isLoadingMoreApps = false
                hasLoadedMoreAppsOnce = true
                availableStoreApps = listOf(initialPluginItem)
                return@launch
            }

            val pluginStatus = RnaUpdateManager.fetchPluginStoreStatus(context)

            val discovered = withContext(Dispatchers.IO) {
                // Fast indexed discovery: read apps/apps.txt (comma-separated folder names)
                val appsTxtRaw = fetchRemoteRawText(RNA_APPS_LIST_URL)
                val folderIds = appsTxtRaw.orEmpty()
                    .split(',', '\n')
                    .map { it.trim().trim('/') }
                    .filter { it.isNotBlank() && !it.contains("..") && !it.contains('/') && !it.contains('\\') }
                    .distinctBy { it.lowercase(Locale.US) }

                // Optional auto-generated apps/apps.json hint for exact APK & logo filenames
                val indexHints = mutableMapOf<String, org.json.JSONObject>()
                val appsJsonRaw = fetchRemoteRawText(RNA_APPS_JSON_URL)
                if (!appsJsonRaw.isNullOrBlank()) {
                    runCatching {
                        val arr = org.json.JSONObject(appsJsonRaw).optJSONArray("apps")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                val id = obj.optString("id").trim()
                                if (id.isNotBlank()) indexHints[id.lowercase(Locale.US)] = obj
                            }
                        }
                    }
                }

                val effectiveFolders = if (folderIds.isNotEmpty()) {
                    folderIds
                } else {
                    listOf("plugin")
                }

                coroutineScope {
                    effectiveFolders.mapIndexed { idx, folder ->
                        async {
                            val key = folder.lowercase(Locale.US)
                            val hint = indexHints[key]
                            val folderBase = "$RNA_APPS_BASE_URL/$folder"
                            val nameUrl = "$folderBase/name.txt"
                            val descUrl = "$folderBase/description.txt"
                            val fetchedName = fetchRemoteRawText(nameUrl)
                                ?: hint?.optString("name")?.takeIf { it.isNotBlank() }
                            val fetchedDesc = fetchRemoteRawText(descUrl)
                                ?: hint?.optString("description")?.takeIf { it.isNotBlank() }

                            if (key == "plugin") {
                                return@async buildHardcodedPluginItem(
                                    status = pluginStatus,
                                    overrideName = fetchedName?.lines()?.firstOrNull()?.trim()?.take(48),
                                    overrideDescription = fetchedDesc
                                ).copy(index = idx)
                            }

                            val hintApkUrl = hint?.optString("apk_url")?.trim().orEmpty()
                            val hintApkName = hint?.optString("apk_name")?.trim().orEmpty()
                            val hintLogo = hint?.optString("logo")?.trim().orEmpty()
                            val primaryApkUrl = hintApkUrl.ifBlank { "$folderBase/$folder.apk" }
                            val fallbackApkUrl = if (hintApkUrl.isBlank()) "$folderBase/app.apk" else "$folderBase/$folder.apk"
                            val targetFile = hintApkName.ifBlank { "$folder.apk" }
                            val logoUrl = if (hintLogo.isNotBlank()) "$folderBase/$hintLogo" else "$folderBase/logo.png"

                            StoreRemoteAppItem(
                                index = idx,
                                folderId = folder,
                                name = fetchedName?.lines()?.firstOrNull()?.trim()?.take(48)
                                    ?: folder.replace('-', ' ').replace('_', ' ').replaceFirstChar { it.uppercase() },
                                logoUrl = logoUrl,
                                descriptionUrl = descUrl,
                                fallbackDescriptionUrl = "",
                                apkUrl = primaryApkUrl,
                                fallbackApkUrl = fallbackApkUrl,
                                initialDescription = fetchedDesc.orEmpty(),
                                targetFileName = targetFile
                            )
                        }
                    }.awaitAll()
                }
            }

            // Guarantee RNA Plugin is always available even if removed from apps.txt
            val hasPlugin = discovered.any { it.isHardcodedPlugin }
            availableStoreApps = if (hasPlugin) {
                discovered
            } else {
                listOf(buildHardcodedPluginItem(pluginStatus)) + discovered
            }
            isLoadingMoreApps = false
            hasLoadedMoreAppsOnce = true
        }
    }

    fun selectStoreApp(item: StoreRemoteAppItem) {
        selectedStoreApp = item
        selectedAppDescription = item.initialDescription
        storeAppDownloadStatus = ApkDownloadStatus.Idle
        currentScreen = UpdatesDrawerScreen.MORE_APP_DETAIL
        if (item.isHardcodedPlugin) {
            isLoadingAppDescription = true
            scope.launch {
                val status = RnaUpdateManager.fetchPluginStoreStatus(context)
                selectedStoreApp = buildHardcodedPluginItem(status)
                selectedAppDescription = RnaUpdateManager.RNA_PLUGIN_DESCRIPTION
                isLoadingAppDescription = false
            }
            return
        }
        isLoadingAppDescription = true
        scope.launch {
            val desc = fetchRemoteRawText(
                url = item.descriptionUrl,
                fallbackUrl = item.fallbackDescriptionUrl
            )
            val apkExists = withContext(Dispatchers.IO) {
                checkRemoteApkExists(item.apkUrl, item.fallbackApkUrl)
            }
            when {
                desc == null && !apkExists -> {
                    selectedAppDescription = "No app file and no description found in server"
                    storeAppDownloadStatus = ApkDownloadStatus.Error("No app file and no description found in server")
                }
                desc == null && apkExists -> {
                    selectedAppDescription = "No description found in server"
                }
                desc != null && !apkExists -> {
                    selectedAppDescription = desc
                    storeAppDownloadStatus = ApkDownloadStatus.Error("No app file found in server")
                }
                else -> {
                    selectedAppDescription = desc!!
                }
            }
            isLoadingAppDescription = false
        }
    }

    Dialog(
        onDismissRequest = {
            when (currentScreen) {
                UpdatesDrawerScreen.MORE_APP_DETAIL -> {
                    storeAppDownloadJob?.cancel()
                    currentScreen = UpdatesDrawerScreen.MORE_APPS_LIST
                }
                UpdatesDrawerScreen.MORE_APPS_LIST -> {
                    currentScreen = UpdatesDrawerScreen.RNA_UPDATER
                }
                UpdatesDrawerScreen.RNA_UPDATER -> {
                    onDismiss()
                }
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x9906080E))
                .onPreviewKeyEvent { keyEvent ->
                    val code = keyEvent.nativeKeyEvent.keyCode
                    // Trap horizontal D-Pad escape so focus never leaks into Favorites/Home behind the drawer
                    if (code == android.view.KeyEvent.KEYCODE_DPAD_LEFT || code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
                        true
                    } else {
                        false
                    }
                }
                .clickable { onDismiss() }
                .testTag("tv_updates_drawer_scrim")
        ) {
            // Left-side Android TV settings-style panel
            Surface(
                shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                color = Color(0xFA121521),
                border = BorderStroke(1.5.dp, Color(0x33FFFFFF)),
                shadowElevation = 28.dp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(460.dp)
                    .fillMaxHeight()
                    .clickable(enabled = false) {}
                    .testTag("tv_updates_left_drawer")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 22.dp)
                ) {
                        // Top Drawer Navigation Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (currentScreen != UpdatesDrawerScreen.RNA_UPDATER) {
                                    IconButton(
                                        onClick = {
                                            when (currentScreen) {
                                                UpdatesDrawerScreen.MORE_APP_DETAIL -> {
                                                    currentScreen = UpdatesDrawerScreen.MORE_APPS_LIST
                                                }
                                                UpdatesDrawerScreen.MORE_APPS_LIST -> {
                                                    currentScreen = UpdatesDrawerScreen.RNA_UPDATER
                                                }
                                                else -> {}
                                            }
                                        },
                                        modifier = Modifier.testTag("tv_updates_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = CyanPrimary
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = CyanPrimary.copy(alpha = 0.18f),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.SystemUpdateAlt,
                                                contentDescription = null,
                                                tint = CyanPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }

                                Column {
                                    Text(
                                        text = when (currentScreen) {
                                            UpdatesDrawerScreen.RNA_UPDATER -> "System Updates"
                                            UpdatesDrawerScreen.MORE_APPS_LIST -> "More Apps"
                                            UpdatesDrawerScreen.MORE_APP_DETAIL -> selectedStoreApp?.name ?: "App Details"
                                        },
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("tv_updates_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Updates Panel",
                                    tint = Color(0xFFE4E1E9)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = Color(0x26FFFFFF))
                        Spacer(modifier = Modifier.height(16.dp))

                        // Animated Screen Content Inside Left Drawer
                        PerfAnimatedContent(
                            targetState = currentScreen,
                            transitionSpec = {
                                fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            label = "UpdatesDrawerScreenSwitch"
                        ) { screen ->
                            when (screen) {
                                UpdatesDrawerScreen.RNA_UPDATER -> {
                                    RnaMainUpdaterContent(
                                        context = context,
                                        checkUpdatesBtnFocus = checkUpdatesBtnFocus,
                                        isCheckingUpdate = isCheckingUpdate,
                                        hasCheckedUpdate = hasCheckedUpdate,
                                        updateDescription = updateDescription,
                                        remoteInfo = parsedUpdateInfo,
                                        updateCheckError = updateCheckError,
                                        downloadStatus = rnaDownloadStatus,
                                        onCheckForUpdates = { checkAndDownloadRnaUpdate() },
                                        onCancelDownload = {
                                            RnaBackgroundUpdateManager.cancelTvDownload()
                                            Toast.makeText(context, "Download cancelled", Toast.LENGTH_SHORT).show()
                                        },
                                        onDeleteDownloadedApk = { file ->
                                            RnaBackgroundUpdateManager.clearTargetState(context, RnaBackgroundUpdateManager.TARGET_TV, file)
                                            Toast.makeText(context, "Cancelled and deleted ${file.name}", Toast.LENGTH_SHORT).show()
                                        },
                                        onOpenMoreApps = {
                                            currentScreen = UpdatesDrawerScreen.MORE_APPS_LIST
                                            if (!hasLoadedMoreAppsOnce) {
                                                loadMoreAppsCatalog()
                                            }
                                        }
                                    )
                                }

                                UpdatesDrawerScreen.MORE_APPS_LIST -> {
                                    MoreAppsListView(
                                        isLoading = isLoadingMoreApps,
                                        isOffline = isOfflineMoreApps,
                                        apps = availableStoreApps,
                                        onRefresh = { loadMoreAppsCatalog() },
                                        onSelectApp = { selectStoreApp(it) }
                                    )
                                }

                                UpdatesDrawerScreen.MORE_APP_DETAIL -> {
                                    val app = selectedStoreApp
                                    if (app != null) {
                                        MoreAppDetailView(
                                            context = context,
                                            app = app,
                                            description = selectedAppDescription,
                                            isLoadingDescription = isLoadingAppDescription,
                                            downloadStatus = if (app.isHardcodedPlugin) pluginDownloadStatus else storeAppDownloadStatus,
                                            onDownloadClick = {
                                                if (app.isHardcodedPlugin) {
                                                    if (pluginDownloadStatus is ApkDownloadStatus.Downloading) {
                                                        RnaBackgroundUpdateManager.cancelPluginDownload()
                                                        Toast.makeText(context, "Download cancelled", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        RnaBackgroundUpdateManager.startPluginUpdateDownload(
                                                            context = context,
                                                            preferredUrl = app.apkUrl,
                                                            preferredAssetName = app.targetFileName,
                                                            expectedSha256Hint = app.expectedSha256,
                                                            checksumsUrlHint = app.checksumsUrl
                                                        )
                                                    }
                                                    return@MoreAppDetailView
                                                }
                                                if (storeAppDownloadStatus is ApkDownloadStatus.Downloading) {
                                                    storeAppDownloadJob?.cancel()
                                                    storeAppDownloadJob = null
                                                    storeAppDownloadStatus = ApkDownloadStatus.Idle
                                                    Toast.makeText(context, "Download cancelled", Toast.LENGTH_SHORT).show()
                                                    return@MoreAppDetailView
                                                }
                                                storeAppDownloadJob?.cancel()
                                                val missingMsg = if (selectedAppDescription.startsWith("No ")) {
                                                    "No app file and no description found in server"
                                                } else {
                                                    "No app file found in server"
                                                }
                                                storeAppDownloadJob = startApkDownload(
                                                    primaryUrl = app.apkUrl,
                                                    fallbackUrl = app.fallbackApkUrl,
                                                    targetFileName = app.targetFileName.ifBlank { "${app.folderId.ifBlank { "app${app.index}" }}.apk" },
                                                    missingMessage = missingMsg,
                                                    isSelfUpdate = false,
                                                    onStatusChange = { storeAppDownloadStatus = it }
                                                )
                                            },
                                            onDeleteDownloadedApk = { file ->
                                                if (app.isHardcodedPlugin) {
                                                    RnaBackgroundUpdateManager.clearTargetState(context, RnaBackgroundUpdateManager.TARGET_PLUGIN, file)
                                                    Toast.makeText(context, "Cancelled and deleted ${file.name}", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    val deleted = runCatching { file.delete() }.getOrDefault(false)
                                                    if (deleted || !file.exists()) {
                                                        storeAppDownloadStatus = ApkDownloadStatus.Idle
                                                        Toast.makeText(context, "Deleted ${file.name}", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RnaMainUpdaterContent(
    context: Context,
    checkUpdatesBtnFocus: FocusRequester,
    isCheckingUpdate: Boolean,
    hasCheckedUpdate: Boolean,
    updateDescription: String,
    remoteInfo: RnaParsedUpdateInfo? = null,
    updateCheckError: String?,
    downloadStatus: ApkDownloadStatus,
    onCheckForUpdates: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteDownloadedApk: (File) -> Unit,
    onOpenMoreApps: () -> Unit
) {
    val scrollState = rememberScrollState()
    val scrollScope = rememberCoroutineScope()
    var showFullChangelogDialog by remember { mutableStateOf(false) }
    var sha256Disabled by remember { mutableStateOf(RnaUpdateManager.isSha256CheckDisabled(context)) }
    var showDisableShaDialog by remember { mutableStateOf(false) }
    var allUpdateNotifs by remember { mutableStateOf(RnaUpdateManager.isUpdateRemindersEnabled(context)) }
    var pluginUpdateNotifs by remember { mutableStateOf(RnaUpdateManager.isPluginUpdateRemindersEnabled(context)) }
    val parsedInfo = remember(remoteInfo, updateDescription) {
        when {
            remoteInfo != null && (updateDescription.isBlank() || remoteInfo.fullChangelog == updateDescription) -> remoteInfo
            updateDescription.isNotBlank() -> RnaUpdateManager.parseDescription(
                updateDescription,
                sourceLabel = remoteInfo?.sourceLabel ?: "GitHub Pages"
            )
            else -> remoteInfo
        }
    }

    if (showDisableShaDialog) {
        AlertDialog(
            onDismissRequest = { showDisableShaDialog = false },
            containerColor = Color(0xFF141826),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFCBD5E1),
            title = { Text("Disable SHA-256 check?", fontWeight = FontWeight.Bold) },
            text = { Text("Not recommended. Turning off SHA-256 skips integrity verification for downloaded APKs.") },
            confirmButton = {
                Button(
                    onClick = {
                        sha256Disabled = true
                        RnaUpdateManager.setSha256CheckDisabled(context, true)
                        showDisableShaDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B), contentColor = Color(0xFF10131C)),
                    modifier = Modifier.testTag("tv_confirm_disable_sha256_btn")
                ) {
                    Text("Turn Off Anyway", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDisableShaDialog = false },
                    modifier = Modifier.testTag("tv_cancel_disable_sha256_btn")
                ) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    if (showFullChangelogDialog && updateDescription.isNotBlank()) {
        RnaFullChangelogDialog(
            isTv = true,
            isDarkTheme = true,
            versionLabel = parsedInfo?.remoteVersionRaw?.ifBlank { "Latest Release" } ?: "Latest Release",
            fullChangelog = updateDescription,
            onDismiss = { showFullChangelogDialog = false }
        )
    }

    val appIconBitmap = remember(context) {
        runCatching {
            context.packageManager.getApplicationIcon(context.packageName)
                .toBitmap(144, 144)
                .asImageBitmap()
        }.getOrNull()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                            scrollScope.launch {
                                scrollState.animateScrollTo((scrollState.value + 140).coerceAtMost(scrollState.maxValue))
                            }
                            false
                        }
                        android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                            scrollScope.launch {
                                scrollState.animateScrollTo((scrollState.value - 140).coerceAtLeast(0))
                            }
                            false
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. RNA Identity Card (Logo + Name + Version)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF1A1E2E),
            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF252A40),
                    border = BorderStroke(1.5.dp, CyanPrimary),
                    modifier = Modifier.size(64.dp)
                ) {
                    if (appIconBitmap != null) {
                        Image(
                            bitmap = appIconBitmap,
                            contentDescription = "RNA Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "RNA.",
                                color = CyanPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "RNA. TV",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (BuildConfig.IS_FDROID) {
                            "Version ${BuildConfig.VERSION_NAME} • F-Droid Edition"
                        } else {
                            "Next-Gen Hybrid Android TV Container"
                        },
                        color = CyanPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (BuildConfig.IS_FDROID) {
                            "Updates managed by F-Droid"
                        } else {
                            "Update source: ${parsedInfo?.sourceLabel ?: "GitHub Pages"}"
                        },
                        color = Color(0xFF9092A4),
                        fontSize = 11.sp
                    )
                }
            }
        }

        if (BuildConfig.IS_FDROID) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF191D2C),
                border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tv_fdroid_updates_info_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "UPDATES ARE MANAGED BY F-DROID",
                            color = EmeraldSuccess,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                    }
                    Text(
                        text = "This F-Droid edition disables in-app APK downloads and self-updates. Use the F-Droid client on your device to check for and install the latest RNA. TV updates.",
                        color = Color(0xFFE4E6F0),
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }

            var openFdroidFocused by remember { mutableStateOf(false) }
            val openFdroidScale by animateFloatPerf(
                targetValue = if (openFdroidFocused && !TvPerformanceMode.animationsDisabled) 1.03f else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "OpenFdroidScale"
            )
            Button(
                onClick = { openFDroidForAppUpdate(context) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (openFdroidFocused) Color.White else CyanPrimary,
                    contentColor = Color(0xFF10131C)
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .scale(openFdroidScale)
                    .focusRequester(checkUpdatesBtnFocus)
                    .onFocusChanged { openFdroidFocused = it.isFocused }
                    .testTag("tv_open_fdroid_updates_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Open F-Droid to Update",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }
            return@Column
        }

        // 2. Check for Updates / Cancel Download Button (stays focusable during download so TV D-Pad scrolling NEVER freezes!)
        var checkFocused by remember { mutableStateOf(false) }
        val checkScale by animateFloatPerf(
            targetValue = if (checkFocused && !TvPerformanceMode.animationsDisabled) 1.03f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "CheckUpdatesScale"
        )
        val isDownloadingNow = downloadStatus is ApkDownloadStatus.Downloading
        Button(
            onClick = {
                if (isDownloadingNow) {
                    onCancelDownload()
                } else if (!isCheckingUpdate) {
                    onCheckForUpdates()
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = when {
                    checkFocused -> Color.White
                    isDownloadingNow -> Color(0xFF283044)
                    else -> CyanPrimary
                },
                contentColor = if (checkFocused || !isDownloadingNow) Color(0xFF10131C) else Color.White
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .scale(checkScale)
                .focusRequester(checkUpdatesBtnFocus)
                .onFocusChanged { checkFocused = it.isFocused }
                .testTag("tv_check_updates_button")
        ) {
            if (isCheckingUpdate || isDownloadingNow) {
                CircularProgressIndicator(
                    color = if (checkFocused) Color(0xFF10131C) else CyanPrimary,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isDownloadingNow) "Downloading... (OK to Cancel)" else "Connecting...",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (downloadStatus is ApkDownloadStatus.Completed) "Download rna.apk Again" else "Download Update (rna.apk)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }
        }

        if (updateCheckError != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF2D1C24),
                border = BorderStroke(1.dp, Color(0xFFFF8A80)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = updateCheckError,
                    color = Color(0xFFFF8A80),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        // 3. Pulled Description Card (Shows version badge + First Sentence + "More" popup for full changelog)
        if (hasCheckedUpdate || updateDescription.isNotBlank()) {
            val summaryText = parsedInfo?.firstSentence?.ifBlank { updateDescription } ?: updateDescription
            val hasMoreText = updateDescription.length > summaryText.length + 4
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF191D2C),
                border = BorderStroke(
                    1.dp,
                    if (parsedInfo?.isNewerThanInstalled == true) EmeraldSuccess.copy(alpha = 0.55f) else Color(0x2EFFFFFF)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tv_update_description_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (parsedInfo?.isNewerThanInstalled == true) {
                                "NEW UPDATE • ${parsedInfo.remoteVersionRaw}"
                            } else {
                                "WHAT'S NEW IN THIS UPDATE"
                            },
                            color = if (parsedInfo?.isNewerThanInstalled == true) EmeraldSuccess else CyanPrimary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                        if (parsedInfo != null && parsedInfo.remoteVersionNormalized.isNotBlank() && !parsedInfo.isNewerThanInstalled) {
                            Text(
                                text = "Up to date",
                                color = Color(0xFF94A3B8),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    RnaMarkdownInlineText(
                        markdown = summaryText,
                        color = Color(0xFFE4E6F0),
                        boldColor = Color.White,
                        accentColor = CyanPrimary,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp
                    )
                    if (hasMoreText || updateDescription.isNotBlank()) {
                        var moreFocused by remember { mutableStateOf(false) }
                        OutlinedButton(
                            onClick = { showFullChangelogDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (moreFocused) Color.White else CyanPrimary.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (moreFocused) CyanPrimary else Color(0xFF121827),
                                contentColor = if (moreFocused) Color(0xFF0A101C) else CyanPrimary
                            ),
                            modifier = Modifier
                                .onFocusChanged { moreFocused = it.isFocused }
                                .testTag("tv_update_more_changelog_btn")
                        ) {
                            Text(
                                text = "See all",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }
            }
        }

        // 4. Material 3 Expressive APK Download Progress & Install / Delete Controls
        ExpressiveApkDownloadCard(
            context = context,
            title = "RNA. Update Package (rna.apk)",
            downloadStatus = downloadStatus,
            onRetry = onCheckForUpdates,
            onDeleteFile = onDeleteDownloadedApk
        )

        // 5. "More Apps" Button right under the APK & Description
        var moreAppsFocused by remember { mutableStateOf(false) }
        val moreAppsScale by animateFloatPerf(
            targetValue = if (moreAppsFocused && !TvPerformanceMode.animationsDisabled) 1.03f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "MoreAppsBtnScale"
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (moreAppsFocused) Color.White else Color(0xFF21263A),
            border = BorderStroke(
                width = if (moreAppsFocused) 2.dp else 1.5.dp,
                color = if (moreAppsFocused) CyanPrimary else VioletSecondary.copy(alpha = 0.7f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .scale(moreAppsScale)
                .onFocusChanged { moreAppsFocused = it.isFocused }
                .clickable { onOpenMoreApps() }
                .focusable()
                .testTag("tv_more_apps_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (moreAppsFocused) Color(0xFF141724) else VioletSecondary.copy(alpha = 0.2f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Apps,
                                contentDescription = null,
                                tint = if (moreAppsFocused) CyanPrimary else VioletSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "More Apps",
                            color = if (moreAppsFocused) Color(0xFF11131A) else Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Browse & download companion TV apps",
                            color = if (moreAppsFocused) Color(0xFF424658) else Color(0xFFA2A4B8),
                            fontSize = 11.5.sp
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (moreAppsFocused) Color(0xFF11131A) else Color.White
                )
            }
        }

        // 6. Disable SHA-256 Checksum Check (right under More Apps) + Notification Toggles
        var shaFocused by remember { mutableStateOf(false) }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (shaFocused) Color(0xFF282E44) else Color(0xFF181C2B),
            border = BorderStroke(
                width = if (shaFocused) 1.5.dp else 1.dp,
                color = if (shaFocused) Color.White else if (sha256Disabled) Color(0x80F59E0B) else Color(0x24FFFFFF)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { shaFocused = it.isFocused }
                .clickable {
                    if (!sha256Disabled) {
                        showDisableShaDialog = true
                    } else {
                        sha256Disabled = false
                        RnaUpdateManager.setSha256CheckDisabled(context, false)
                    }
                }
                .focusable()
                .testTag("tv_disable_sha256_toggle")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = if (sha256Disabled) Color(0xFFF59E0B) else CyanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Disable SHA-256 check",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Switch(
                    checked = sha256Disabled,
                    onCheckedChange = { wantOff ->
                        if (wantOff) {
                            showDisableShaDialog = true
                        } else {
                            sha256Disabled = false
                            RnaUpdateManager.setSha256CheckDisabled(context, false)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF10131C),
                        checkedTrackColor = Color(0xFFF59E0B)
                    )
                )
            }
        }

        var allNotifFocused by remember { mutableStateOf(false) }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (allNotifFocused) Color(0xFF282E44) else Color(0xFF181C2B),
            border = BorderStroke(if (allNotifFocused) 1.5.dp else 1.dp, if (allNotifFocused) Color.White else Color(0x24FFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { allNotifFocused = it.isFocused }
                .clickable {
                    val next = !allUpdateNotifs
                    allUpdateNotifs = next
                    RnaUpdateManager.setUpdateRemindersEnabled(context, next)
                }
                .focusable()
                .testTag("tv_all_update_notifs_toggle")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdateAlt,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Update notifications",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Switch(
                    checked = allUpdateNotifs,
                    onCheckedChange = { next ->
                        allUpdateNotifs = next
                        RnaUpdateManager.setUpdateRemindersEnabled(context, next)
                    }
                )
            }
        }

        var pluginNotifFocused by remember { mutableStateOf(false) }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (pluginNotifFocused) Color(0xFF282E44) else Color(0xFF181C2B),
            border = BorderStroke(if (pluginNotifFocused) 1.5.dp else 1.dp, if (pluginNotifFocused) Color.White else Color(0x24FFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { pluginNotifFocused = it.isFocused }
                .clickable {
                    val next = !pluginUpdateNotifs
                    pluginUpdateNotifs = next
                    RnaUpdateManager.setPluginUpdateRemindersEnabled(context, next)
                }
                .focusable()
                .testTag("tv_plugin_update_notifs_toggle")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = null,
                        tint = VioletSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Companion app notifications",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Switch(
                    checked = pluginUpdateNotifs,
                    enabled = allUpdateNotifs,
                    onCheckedChange = { next ->
                        pluginUpdateNotifs = next
                        RnaUpdateManager.setPluginUpdateRemindersEnabled(context, next)
                    }
                )
            }
        }
    }
}

/**
 * Material 3 Expressive Style Download & Installation Card:
 * Shows animated expressive wave progress, MBs downloaded, MBs left,
 * permission prompt to open Settings, Install button, and Delete APK file option.
 */
@Composable
private fun ExpressiveApkDownloadCard(
    context: Context,
    title: String,
    downloadStatus: ApkDownloadStatus,
    onRetry: () -> Unit,
    onDeleteFile: (File) -> Unit
) {
    val wavePhase: Float
    val pulseScale: Float
    if (TvPerformanceMode.animationsDisabled) {
        wavePhase = 0f
        pulseScale = 1f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "ExpressiveWave")
        val wp by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "WavePhase"
        )
        val ps by infiniteTransition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "PulseScale"
        )
        wavePhase = wp
        pulseScale = ps
    }

    when (downloadStatus) {
        is ApkDownloadStatus.Idle -> {}

        is ApkDownloadStatus.Downloading -> {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF1B2135),
                border = BorderStroke(1.5.dp, CyanPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tv_expressive_download_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Expressive pulsing badge
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CyanPrimary.copy(alpha = 0.22f),
                            modifier = Modifier
                                .size(42.dp)
                                .scale(pulseScale)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Updating • Saving to Downloads",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = title,
                                color = Color(0xFFAAB0C6),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = CyanPrimary
                        ) {
                            Text(
                                text = "${(downloadStatus.progressFraction * 100).toInt()}%",
                                color = Color(0xFF10131C),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Material 3 Expressive Wavy Progress Canvas
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                    ) {
                        val w = size.width
                        val h = size.height
                        val centerY = h / 2f
                        val progX = (w * downloadStatus.progressFraction.coerceIn(0.04f, 1f))

                        // Unfilled track
                        drawRoundRect(
                            color = Color(0xFF2B324B),
                            topLeft = Offset(0f, centerY - 4.dp.toPx()),
                            size = Size(w, 8.dp.toPx()),
                            cornerRadius = CornerRadius(12f, 12f)
                        )

                        // Expressive sinusoidal wave path for active progress
                        val wavePath = Path()
                        val amplitude = 4.5.dp.toPx()
                        val wavelength = 36.dp.toPx().coerceAtLeast(16f)
                        var x = 0f
                        wavePath.moveTo(0f, centerY)
                        while (x <= progX) {
                            val y = centerY + amplitude * sin((x / wavelength) * (2f * PI.toFloat()) + wavePhase)
                            wavePath.lineTo(x, y)
                            x += 4f
                        }
                        drawPath(
                            path = wavePath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(CyanPrimary, VioletSecondary, EmeraldSuccess)
                            ),
                            style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // MBs Downloaded & MBs Left Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.2f MB downloaded", downloadStatus.downloadedMb),
                            color = CyanPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = String.format(Locale.US, "%.2f MB left", downloadStatus.remainingMb),
                            color = EmeraldSuccess,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        is ApkDownloadStatus.Completed -> {
            val installBtnFocusRequester = remember { FocusRequester() }
            var installFocused by remember { mutableStateOf(false) }
            var allowSettingsFocused by remember { mutableStateOf(false) }
            var deleteApkFocused by remember { mutableStateOf(false) }

            LaunchedEffect(downloadStatus.apkFile.absolutePath) {
                try {
                    installBtnFocusRequester.requestFocus()
                } catch (_: Exception) {
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF172724),
                border = BorderStroke(1.5.dp, EmeraldSuccess),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tv_apk_download_completed_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Downloaded to Downloads (${String.format(Locale.US, "%.2f MB", downloadStatus.downloadedMb)})",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp
                            )
                            Text(
                                text = "Allow permission to install files from Settings, then install:",
                                color = Color(0xFFB5C7C1),
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    Button(
                        onClick = { promptInstallApkFile(context, downloadStatus.apkFile) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (installFocused) Color.White else EmeraldSuccess,
                            contentColor = Color(0xFF0B2218)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(installBtnFocusRequester)
                            .onFocusChanged { installFocused = it.isFocused }
                            .focusable()
                            .testTag("tv_install_downloaded_apk_btn")
                    ) {
                        Icon(imageVector = Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Install APK Now", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { openAllowInstallUnknownAppsSettings(context) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(if (allowSettingsFocused) 2.dp else 1.dp, if (allowSettingsFocused) Color.White else CyanPrimary),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (allowSettingsFocused) CyanPrimary.copy(alpha = 0.25f) else Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { allowSettingsFocused = it.isFocused }
                                .focusable()
                                .testTag("tv_allow_install_permission_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Allow in Settings", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { onDeleteFile(downloadStatus.apkFile) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(if (deleteApkFocused) 2.dp else 1.dp, if (deleteApkFocused) Color.White else Color(0xFFFF8A80)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (deleteApkFocused) Color(0xFFFF8A80).copy(alpha = 0.25f) else Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { deleteApkFocused = it.isFocused }
                                .focusable()
                                .testTag("tv_delete_downloaded_apk_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = Color(0xFFFF8A80),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete APK File", color = Color(0xFFFF8A80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        is ApkDownloadStatus.ChecksumFailed -> {
            val cancelFocus = remember { FocusRequester() }
            var cancelFocused by remember { mutableStateOf(false) }
            var advancedExpanded by remember { mutableStateOf(false) }
            var advancedFocused by remember { mutableStateOf(false) }
            var installAnywayFocused by remember { mutableStateOf(false) }

            LaunchedEffect(downloadStatus.apkFile.absolutePath) {
                runCatching { cancelFocus.requestFocus() }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF141620),
                border = BorderStroke(1.2.dp, Color(0xFFF59E0B).copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tv_apk_checksum_failed_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF59E0B))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SHA-256 checksum unavailable",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                            val detail = when {
                                downloadStatus.reason.isNotBlank() -> downloadStatus.reason
                                else -> downloadStatus.apkFile.name
                            }
                            Text(
                                text = detail,
                                color = Color(0xFF9E9FAF),
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onDeleteFile(downloadStatus.apkFile) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (cancelFocused) Color.White else Color(0x28FFFFFF)),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (cancelFocused) Color.White else Color(0xFF1C2030),
                                contentColor = if (cancelFocused) Color(0xFF10131C) else Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .focusRequester(cancelFocus)
                                .onFocusChanged { cancelFocused = it.isFocused }
                                .focusable()
                                .testTag("tv_checksum_cancel_btn")
                        ) {
                            Text("Cancel", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { advancedExpanded = !advancedExpanded },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (advancedFocused) Color.White else Color(0x28FFFFFF)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (advancedFocused) Color.White else Color.Transparent,
                                contentColor = if (advancedFocused) Color(0xFF10131C) else Color(0xFF9E9FAF)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .onFocusChanged { advancedFocused = it.isFocused }
                                .focusable()
                                .testTag("tv_checksum_advanced_btn")
                        ) {
                            Text(
                                text = if (advancedExpanded) "Hide Advanced" else "Advanced",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    if (advancedExpanded) {
                        Button(
                            onClick = {
                                if (promptInstallApkFile(context, downloadStatus.apkFile)) {
                                    RnaBackgroundUpdateManager.clearTargetState(
                                        context,
                                        if (downloadStatus.apkFile.name.contains("Plugin", ignoreCase = true)) {
                                            RnaBackgroundUpdateManager.TARGET_PLUGIN
                                        } else {
                                            RnaBackgroundUpdateManager.TARGET_TV
                                        }
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (installAnywayFocused) Color.White else Color(0x28FFFFFF)),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (installAnywayFocused) Color.White else Color(0xFF1A1C28),
                                contentColor = if (installAnywayFocused) Color(0xFF10131C) else Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .onFocusChanged { installAnywayFocused = it.isFocused }
                                .focusable()
                                .testTag("tv_checksum_install_anyway_btn")
                        ) {
                            Text("Install Anyway", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        is ApkDownloadStatus.Error -> {
            var retryFocused by remember { mutableStateOf(false) }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF2B1B22),
                border = BorderStroke(1.dp, Color(0xFFFF8A80)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = downloadStatus.message,
                        color = Color(0xFFFF8A80),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedButton(
                        onClick = onRetry,
                        border = BorderStroke(if (retryFocused) 2.dp else 1.dp, if (retryFocused) CyanPrimary else Color.White),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (retryFocused) Color.White.copy(alpha = 0.16f) else Color.Transparent
                        ),
                        modifier = Modifier
                            .onFocusChanged { retryFocused = it.isFocused }
                            .focusable()
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry Download", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreAppsListView(
    isLoading: Boolean,
    isOffline: Boolean,
    apps: List<StoreRemoteAppItem>,
    onRefresh: () -> Unit,
    onSelectApp: (StoreRemoteAppItem) -> Unit
) {
    val context = LocalContext.current
    val firstAppFocusRequester = remember { FocusRequester() }
    val emptyActionFocusRequester = remember { FocusRequester() }
    val loadingFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isLoading, isOffline, apps.size) {
        try {
            when {
                isLoading -> loadingFocusRequester.requestFocus()
                isOffline || apps.isEmpty() -> emptyActionFocusRequester.requestFocus()
                apps.isNotEmpty() -> firstAppFocusRequester.requestFocus()
            }
        } catch (_: Exception) {
        }
    }

    when {
        isLoading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(loadingFocusRequester)
                    .focusable(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        color = CyanPrimary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "Checking available apps on server...",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        isOffline -> {
            var retryFocused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = null,
                        tint = Color(0xFFFF8A80),
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "No internet connection",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Please check your TV Wi-Fi or Ethernet connection and try again.",
                        color = Color(0xFF9E9FAF),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onRefresh,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (retryFocused) Color.White else CyanPrimary,
                            contentColor = Color(0xFF10131C)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .focusRequester(emptyActionFocusRequester)
                            .onFocusChanged { retryFocused = it.isFocused }
                            .focusable()
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        apps.isEmpty() -> {
            var refreshFocused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier.size(46.dp)
                    )
                    Text(
                        text = "No apps available",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "There are currently no additional apps published on the update server.",
                        color = Color(0xFF9E9FAF),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(if (refreshFocused) 2.dp else 1.dp, if (refreshFocused) CyanPrimary else Color.White),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (refreshFocused) CyanPrimary.copy(alpha = 0.22f) else Color.Transparent
                        ),
                        modifier = Modifier
                            .focusRequester(emptyActionFocusRequester)
                            .onFocusChanged { refreshFocused = it.isFocused }
                            .focusable()
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refresh", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        else -> {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("tv_more_apps_list"),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(apps, key = { _, it -> it.index }) { idx, appItem ->
                    var itemFocused by remember { mutableStateOf(false) }
                    val scale by animateFloatPerf(
                        targetValue = if (itemFocused && !TvPerformanceMode.animationsDisabled) 1.03f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "MoreAppRowScale"
                    )

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (itemFocused) Color.White else Color(0xFF1B1F30),
                        border = BorderStroke(
                            width = if (itemFocused) 2.5.dp else 1.dp,
                            color = if (itemFocused) CyanPrimary else Color(0x28FFFFFF)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .scale(scale)
                            .then(
                                if (idx == 0) Modifier.focusRequester(firstAppFocusRequester) else Modifier
                            )
                            .onFocusChanged { itemFocused = it.isFocused }
                            .clickable { onSelectApp(appItem) }
                            .focusable()
                            .testTag("tv_more_app_item_${appItem.index}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF262B40),
                                border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                                modifier = Modifier.size(50.dp)
                            ) {
                                if (appItem.isHardcodedPlugin) {
                                    Box(
                                        modifier = Modifier.fillMaxSize().background(Color(0xFF0F291A)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Security,
                                            contentDescription = appItem.name,
                                            tint = EmeraldSuccess,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                } else {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(appItem.logoUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = appItem.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = appItem.name,
                                    color = if (itemFocused) Color(0xFF11131A) else Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (appItem.statusBadge.isNotBlank()) {
                                    Text(
                                        text = appItem.statusBadge,
                                        color = if (itemFocused) Color(0xFF15803D) else if (appItem.statusBadge == "Update Available") AmberAccent else EmeraldSuccess,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = if (itemFocused) Color(0xFF11131A) else CyanPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreAppDetailView(
    context: Context,
    app: StoreRemoteAppItem,
    description: String,
    isLoadingDescription: Boolean,
    downloadStatus: ApkDownloadStatus,
    onDownloadClick: () -> Unit,
    onDeleteDownloadedApk: (File) -> Unit
) {
    val downloadBtnFocusRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()

    LaunchedEffect(app.index) {
        try {
            downloadBtnFocusRequester.requestFocus()
        } catch (_: Exception) {
        }
    }
    LaunchedEffect(downloadStatus::class) {
        if (downloadStatus !is ApkDownloadStatus.Idle) {
            delay(80L)
            runCatching { scrollState.animateScrollTo(scrollState.maxValue) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // App Logo + Name Header Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF1B1F30),
            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF262B40),
                    border = BorderStroke(1.5.dp, CyanPrimary),
                    modifier = Modifier.size(68.dp)
                ) {
                    if (app.isHardcodedPlugin) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(Color(0xFF0F291A)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = app.name,
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    } else {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(app.logoUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = app.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.name,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (app.statusBadge.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = app.statusBadge,
                            color = if (app.statusBadge == "Update Available") AmberAccent else EmeraldSuccess,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Description Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF181C2B),
            border = BorderStroke(1.dp, Color(0x28FFFFFF)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "DESCRIPTION",
                    color = CyanPrimary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (isLoadingDescription) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CyanPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Loading description...",
                            color = Color(0xFFB5B8C8),
                            fontSize = 12.5.sp
                        )
                    }
                } else {
                    Text(
                        text = description.ifBlank { "No description provided." },
                        color = Color(0xFFE4E6F0),
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }

        // Download App Button (stays focusable during download so TV D-pad focus never drops to Close!)
        var dlFocused by remember { mutableStateOf(false) }
        val isDownloadingNow = downloadStatus is ApkDownloadStatus.Downloading
        val dlScale by animateFloatPerf(
            targetValue = if (dlFocused && !TvPerformanceMode.animationsDisabled) 1.03f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "MoreAppDlBtnScale"
        )
        Button(
            onClick = onDownloadClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = when {
                    dlFocused -> Color.White
                    isDownloadingNow -> Color(0xFF283044)
                    else -> CyanPrimary
                },
                contentColor = if (dlFocused || !isDownloadingNow) Color(0xFF10131C) else Color.White
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .scale(dlScale)
                .focusRequester(downloadBtnFocusRequester)
                .onFocusChanged { dlFocused = it.isFocused }
                .focusable()
                .testTag("tv_more_app_download_btn")
        ) {
            if (isDownloadingNow) {
                CircularProgressIndicator(
                    color = if (dlFocused) Color(0xFF10131C) else CyanPrimary,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Downloading... (OK to Cancel)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (downloadStatus is ApkDownloadStatus.Completed) "Download APK Again" else "Download ${app.name}",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }
        }

        // Expressive Progress, Install Prompt & Delete File Button
        ExpressiveApkDownloadCard(
            context = context,
            title = if (app.isHardcodedPlugin) app.targetFileName.ifBlank { "RNA-Plugin-v0.04-github.apk" } else "${app.name} (${app.targetFileName.ifBlank { "${app.folderId.ifBlank { "app${app.index}" }}.apk" }})",
            downloadStatus = downloadStatus,
            onRetry = onDownloadClick,
            onDeleteFile = onDeleteDownloadedApk
        )
    }
}
