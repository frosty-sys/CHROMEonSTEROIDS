package com.frostysys.chrome.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.frostysys.BuildConfig
import com.frostysys.R
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class AppEdition(val id: String, val displayName: String, val badgeLabel: String) {
    GECKO_FULL("gecko", "GeckoView + WebView", "GECKO + WEBVIEW"),
    WEBVIEW_ONLY("webview", "WebView-only", "WEBVIEW ONLY")
}

data class UpdateEditionAsset(
    val edition: AppEdition,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String,
    val abi: String = ""
)

data class ChromeUpdateInfo(
    val version: String,
    val tagName: String,
    val versionCode: Int,
    val title: String,
    val summary: String,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String,
    val sha256SumsUrl: String,
    val releaseUrl: String,
    val publishedAt: String,
    val source: String,
    val isUpdateAvailable: Boolean,
    val fullAsset: UpdateEditionAsset? = null,
    val webviewAsset: UpdateEditionAsset? = null,
    val abiAssets: Map<String, UpdateEditionAsset> = emptyMap()
) {
    fun bestFullAssetForDevice(): UpdateEditionAsset? {
        if (abiAssets.isEmpty()) return fullAsset
        return ChromeUpdater.detectBestAbiAsset(abiAssets) ?: fullAsset
    }

    fun assetFor(edition: AppEdition): UpdateEditionAsset? = when (edition) {
        AppEdition.GECKO_FULL -> bestFullAssetForDevice()
        AppEdition.WEBVIEW_ONLY -> webviewAsset
    }

    fun forEdition(edition: AppEdition): ChromeUpdateInfo? {
        val asset = assetFor(edition) ?: return null
        return copy(
            apkName = asset.apkName,
            apkUrl = asset.apkUrl,
            apkSize = asset.apkSize,
            sha256 = asset.sha256
        )
    }
}

/**
 * Dual-edition in-app updater & APK installer for Chrome on Steroids.
 * - Matches the installed edition automatically:
 *     - GeckoView + WebView updates to `ChromeOnSteroids-v<ver>-github.apk`
 *     - WebView-only updates to `ChromeOnSteroids-v<ver>-github-webview.apk`
 * - Allows switching editions in-app ("Get full app" / "Get WebView-only version").
 * - Enforces HTTPS pinned release hosts, exact SHA-256 verification for both APKs,
 *   and signing-certificate matching before launching the package installer.
 * - Uses modern Material 3 Expressive bottom sheets for all updater popups.
 */
object ChromeUpdater {
    private val USER_AGENT = "ChromeOnSteroids/${BuildConfig.VERSION_NAME}"
    const val REPO = "frosty-sys/CHROMEonSTEROIDS"
    const val UPDATE_FEED_URL = "https://frosty-sys.github.io/CHROMEonSTEROIDS/update.json"
    const val GITHUB_LATEST_API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/$REPO/releases"

    private val ALLOWED_RELEASE_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )
    private val KNOWN_EDITION_PACKAGES = setOf(
        "com.frostysys.chromeonsteroids",
        "com.frostysys.chromeonsteroids2"
    )
    private val SUPPORTED_SPLIT_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
    private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")

    fun detectBestAbiAsset(abiAssets: Map<String, UpdateEditionAsset>): UpdateEditionAsset? {
        if (abiAssets.isEmpty()) return null
        val deviceAbis = Build.SUPPORTED_ABIS ?: emptyArray()
        for (rawAbi in deviceAbis) {
            val normalized = rawAbi.trim().lowercase(Locale.ROOT)
            abiAssets[normalized]?.let { return it }
        }
        return null
    }

    private fun extractAbiFromApkName(lowerName: String): String? {
        if (lowerName.contains("webview")) return null
        for (abi in SUPPORTED_SPLIT_ABIS) {
            if (lowerName.contains("-$abi.apk") || lowerName.contains("_$abi.apk")) return abi
        }
        return null
    }

    private val client = OkHttpClient.Builder()
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun currentEdition(): AppEdition =
        if (BuildConfig.HAS_GECKOVIEW) AppEdition.GECKO_FULL else AppEdition.WEBVIEW_ONLY

    fun alternateEdition(): AppEdition =
        if (BuildConfig.HAS_GECKOVIEW) AppEdition.WEBVIEW_ONLY else AppEdition.GECKO_FULL

    private fun isAllowedReleaseUrl(url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        return host in ALLOWED_RELEASE_HOSTS
    }

    @Suppress("DEPRECATION")
    private fun getPackageSigningDigests(pm: PackageManager, pkgInfo: android.content.pm.PackageInfo?): Set<String> {
        if (pkgInfo == null) return emptySet()
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.let { info ->
                if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
            }
        } else {
            pkgInfo.signatures
        } ?: return emptySet()
        return sigs.mapNotNull { sig ->
            runCatching {
                MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                    .joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun verifyArchiveMatchesAppSignature(context: Context, apkFile: File): Boolean {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val installedInfo = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull() ?: return false
        val archiveInfo = runCatching { pm.getPackageArchiveInfo(apkFile.absolutePath, flags) }.getOrNull() ?: return false
        val archivePkg = archiveInfo.packageName.orEmpty()
        if (archivePkg != context.packageName && archivePkg !in KNOWN_EDITION_PACKAGES) return false
        val installedDigests = getPackageSigningDigests(pm, installedInfo)
        val archiveDigests = getPackageSigningDigests(pm, archiveInfo)
        return installedDigests.isNotEmpty() && archiveDigests.isNotEmpty() && installedDigests.intersect(archiveDigests).isNotEmpty()
    }

    suspend fun checkForUpdates(edition: AppEdition = currentEdition()): Result<ChromeUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val fromFeed = runCatching { fetchFromUpdateFeed(edition) }.getOrNull()
            if (fromFeed != null) return@runCatching fromFeed
            fetchFromGitHubApi(edition)
        }
    }

    private fun isValidCosApkName(name: String): Boolean {
        val lower = name.trim().lowercase(Locale.ROOT)
        return lower.endsWith(".apk") &&
            lower.contains("chromeonsteroids") &&
            !lower.contains("fdroid") &&
            !lower.contains("f-droid")
    }

    private fun fetchSha256Map(sumsUrl: String): Map<String, String> {
        if (!sumsUrl.startsWith("https://")) return emptyMap()
        val req = Request.Builder().url(sumsUrl).header("User-Agent", USER_AGENT).build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyMap()
                val txt = resp.body?.string().orEmpty()
                val map = mutableMapOf<String, String>()
                for (rawLine in txt.lineSequence()) {
                    val parts = rawLine.trim().split(Regex("\\s+"))
                    if (parts.size < 2) continue
                    val digest = parts[0].lowercase(Locale.ROOT)
                    if (!digest.matches(SHA256_REGEX)) continue
                    val fname = parts.last()
                        .trimStart('*')
                        .substringAfterLast('/')
                        .substringAfterLast('\\')
                        .lowercase(Locale.ROOT)
                    if (fname.isNotBlank()) map[fname] = digest
                }
                map
            }
        }.getOrDefault(emptyMap())
    }

    private fun fetchFromUpdateFeed(targetEdition: AppEdition): ChromeUpdateInfo {
        val req = Request.Builder()
            .url(UPDATE_FEED_URL)
            .header("User-Agent", USER_AGENT)
            .header("Cache-Control", "no-cache")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Update feed returned HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) error("Empty update.json response")
            val json = JSONObject(body)
            val tag = json.optString("tag_name").ifBlank { "v${json.optString("version")}" }.trim()
            val ver = json.optString("version").ifBlank { tag.removePrefix("v").removePrefix("V") }.trim()
            val verCode = json.optInt("version_code", 0)
            val shaUrl = ensureHttps(
                json.optString("sha256sums_url").ifBlank {
                    "https://github.com/$REPO/releases/download/$tag/SHA256SUMS.txt"
                }
            )
            var sumsCache: Map<String, String>? = null
            fun resolveSha(name: String, inlineSha: String): String {
                val clean = inlineSha.trim().lowercase(Locale.ROOT)
                if (clean.matches(SHA256_REGEX)) return clean
                if (sumsCache == null) sumsCache = fetchSha256Map(shaUrl)
                return sumsCache?.get(name.lowercase(Locale.ROOT)).orEmpty()
            }

            val fullName = json.optString("apk_name").ifBlank { "ChromeOnSteroids-v$ver-github.apk" }
            if (!isValidCosApkName(fullName)) {
                error("Ignoring non-Chrome on Steroids update feed entry ($fullName).")
            }
            val fullUrl = ensureHttps(
                json.optString("apk_url").ifBlank {
                    "https://github.com/$REPO/releases/download/$tag/$fullName"
                }
            )
            if (!isAllowedReleaseUrl(fullUrl) || !fullUrl.lowercase(Locale.ROOT).contains("chromeonsteroids")) {
                error("Ignoring untrusted APK download URL.")
            }
            val fullAsset = UpdateEditionAsset(
                edition = AppEdition.GECKO_FULL,
                apkName = fullName,
                apkUrl = fullUrl,
                apkSize = json.optLong("apk_size", 0L),
                sha256 = resolveSha(fullName, json.optString("sha256"))
            )

            val wvName = json.optString("webview_apk_name").ifBlank { "ChromeOnSteroids-v$ver-github-webview.apk" }
            val wvUrl = ensureHttps(
                json.optString("webview_apk_url").ifBlank {
                    "https://github.com/$REPO/releases/download/$tag/$wvName"
                }
            )
            val webviewAsset = if (isValidCosApkName(wvName) && isAllowedReleaseUrl(wvUrl)) {
                UpdateEditionAsset(
                    edition = AppEdition.WEBVIEW_ONLY,
                    apkName = wvName,
                    apkUrl = wvUrl,
                    apkSize = json.optLong("webview_apk_size", 0L),
                    sha256 = resolveSha(wvName, json.optString("webview_sha256"))
                )
            } else {
                null
            }

            val abiAssets = mutableMapOf<String, UpdateEditionAsset>()
            json.optJSONObject("abi_apks")?.let { abiObj ->
                abiObj.keys().forEach { abiKey ->
                    val entry = abiObj.optJSONObject(abiKey) ?: return@forEach
                    val normAbi = abiKey.trim().lowercase(Locale.ROOT)
                    val aName = entry.optString("apk_name").trim()
                    val aUrl = ensureHttps(entry.optString("apk_url").trim())
                    if (aName.isNotBlank() && isValidCosApkName(aName) && isAllowedReleaseUrl(aUrl)) {
                        abiAssets[normAbi] = UpdateEditionAsset(
                            edition = AppEdition.GECKO_FULL,
                            apkName = aName,
                            apkUrl = aUrl,
                            apkSize = entry.optLong("apk_size", 0L),
                            sha256 = resolveSha(aName, entry.optString("sha256")),
                            abi = normAbi
                        )
                    }
                }
            }

            val bestFull = detectBestAbiAsset(abiAssets) ?: fullAsset
            val selected = if (targetEdition == AppEdition.WEBVIEW_ONLY && webviewAsset != null) webviewAsset else bestFull
            val releaseUrl = json.optString("html_url").ifBlank { "$RELEASES_PAGE_URL/tag/$tag" }
            val summary = json.optString("first_sentence")
                .ifBlank { json.optString("summary") }
                .ifBlank { json.optString("body").take(360) }
                .trim()

            return ChromeUpdateInfo(
                version = ver,
                tagName = tag,
                versionCode = verCode,
                title = json.optString("name").ifBlank { "Chrome on Steroids $tag" },
                summary = summary.ifBlank { "Latest release of Chrome on Steroids." },
                apkName = selected.apkName,
                apkUrl = selected.apkUrl,
                apkSize = selected.apkSize,
                sha256 = selected.sha256,
                sha256SumsUrl = shaUrl,
                releaseUrl = ensureHttps(releaseUrl),
                publishedAt = json.optString("published_at"),
                source = "GitHub Pages update.json",
                isUpdateAvailable = isNewer(ver, verCode),
                fullAsset = fullAsset,
                webviewAsset = webviewAsset,
                abiAssets = abiAssets
            )
        }
    }

    private fun parseReleaseObject(json: JSONObject, targetEdition: AppEdition): ChromeUpdateInfo? {
        if (json.optBoolean("draft", false)) return null
        val tag = json.optString("tag_name").trim()
        if (tag.isBlank()) return null
        val ver = tag.removePrefix("v").removePrefix("V")
        val assets = json.optJSONArray("assets") ?: return null

        var fullName = ""
        var fullUrl = ""
        var fullSize = 0L
        var fullScore = -1
        var wvName = ""
        var wvUrl = ""
        var wvSize = 0L
        var wvScore = -1
        var sumsUrl = "https://github.com/$REPO/releases/download/$tag/SHA256SUMS.txt"

        val abiRawMap = mutableMapOf<String, Triple<String, String, Long>>()
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name").trim()
            val url = a.optString("browser_download_url").trim()
            val lower = name.lowercase(Locale.ROOT)
            if (lower == "sha256sums.txt" && url.startsWith("https://")) {
                sumsUrl = url
            }
            if (url.isBlank() || !isValidCosApkName(name) || !isAllowedReleaseUrl(ensureHttps(url))) continue
            if (lower.contains("webview")) {
                val score = if (lower.startsWith("chromeonsteroids-v") && lower.contains("github")) 5 else 3
                if (score > wvScore) {
                    wvScore = score
                    wvName = name
                    wvUrl = ensureHttps(url)
                    wvSize = a.optLong("size", 0L)
                }
            } else {
                val abi = extractAbiFromApkName(lower)
                if (abi != null) {
                    abiRawMap[abi] = Triple(name, ensureHttps(url), a.optLong("size", 0L))
                } else {
                    val score = when {
                        lower.startsWith("chromeonsteroids-v") && lower.contains("github") -> 5
                        lower.contains("chromeonsteroids") && lower.contains("github") -> 4
                        lower.contains("chromeonsteroids") -> 3
                        else -> -1
                    }
                    if (score > fullScore) {
                        fullScore = score
                        fullName = name
                        fullUrl = ensureHttps(url)
                        fullSize = a.optLong("size", 0L)
                    }
                }
            }
        }

        if (fullName.isBlank() && wvName.isBlank() && abiRawMap.isEmpty()) return null

        val shaMap = fetchSha256Map(sumsUrl)
        val fullAsset = if (fullName.isNotBlank()) {
            UpdateEditionAsset(AppEdition.GECKO_FULL, fullName, fullUrl, fullSize, shaMap[fullName.lowercase(Locale.ROOT)].orEmpty())
        } else null
        val abiAssets = abiRawMap.mapValues { (abi, triple) ->
            UpdateEditionAsset(AppEdition.GECKO_FULL, triple.first, triple.second, triple.third, shaMap[triple.first.lowercase(Locale.ROOT)].orEmpty(), abi = abi)
        }
        val webviewAsset = if (wvName.isNotBlank()) {
            UpdateEditionAsset(AppEdition.WEBVIEW_ONLY, wvName, wvUrl, wvSize, shaMap[wvName.lowercase(Locale.ROOT)].orEmpty())
        } else null

        val bestFull = detectBestAbiAsset(abiAssets) ?: fullAsset ?: abiAssets.values.firstOrNull()
        val selected = when (targetEdition) {
            AppEdition.WEBVIEW_ONLY -> webviewAsset ?: bestFull
            AppEdition.GECKO_FULL -> bestFull ?: webviewAsset
        } ?: return null

        val rawNotes = json.optString("body").replace("\r\n", "\n").trim()
        val cleanSummary = rawNotes
            .lineSequence()
            .map { it.trim().trimStart('#', '>', '-', '*').trim() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("<!--") }
            .orEmpty()
            .take(360)

        return ChromeUpdateInfo(
            version = ver,
            tagName = tag,
            versionCode = 0,
            title = json.optString("name").ifBlank { "Chrome on Steroids $tag" },
            summary = cleanSummary.ifBlank { "New GitHub release available." },
            apkName = selected.apkName,
            apkUrl = selected.apkUrl,
            apkSize = selected.apkSize,
            sha256 = selected.sha256,
            sha256SumsUrl = ensureHttps(sumsUrl),
            releaseUrl = ensureHttps(json.optString("html_url").ifBlank { "$RELEASES_PAGE_URL/tag/$tag" }),
            publishedAt = json.optString("published_at"),
            source = "GitHub Releases API",
            isUpdateAvailable = isNewer(ver, 0),
            fullAsset = fullAsset,
            webviewAsset = webviewAsset,
            abiAssets = abiAssets
        )
    }

    private fun fetchFromGitHubApi(targetEdition: AppEdition): ChromeUpdateInfo {
        val latestReq = Request.Builder()
            .url(GITHUB_LATEST_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(latestReq).execute().use { resp ->
            if (resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                if (body.isNotBlank()) {
                    parseReleaseObject(JSONObject(body), targetEdition)?.let { return it }
                }
            }
        }

        val listReq = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases?per_page=15")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(listReq).execute().use { resp ->
            if (!resp.isSuccessful) error("GitHub Releases API returned HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseReleaseObject(obj, targetEdition)?.let { return it }
            }
        }

        val defaultApk = if (targetEdition == AppEdition.WEBVIEW_ONLY) {
            "ChromeOnSteroids-v${BuildConfig.VERSION_NAME}-github-webview.apk"
        } else {
            "ChromeOnSteroids-v${BuildConfig.VERSION_NAME}-github.apk"
        }
        return ChromeUpdateInfo(
            version = BuildConfig.VERSION_NAME,
            tagName = "v${BuildConfig.VERSION_NAME}",
            versionCode = BuildConfig.VERSION_CODE,
            title = "Chrome on Steroids v${BuildConfig.VERSION_NAME}",
            summary = "No newer Chrome on Steroids APK is published on GitHub Releases yet.",
            apkName = defaultApk,
            apkUrl = RELEASES_PAGE_URL,
            apkSize = 0L,
            sha256 = "",
            sha256SumsUrl = "",
            releaseUrl = RELEASES_PAGE_URL,
            publishedAt = "",
            source = "Local version (no matching release yet)",
            isUpdateAvailable = false
        )
    }

    fun isNewer(remoteVersion: String, remoteCode: Int): Boolean {
        if (remoteCode > BuildConfig.VERSION_CODE) return true
        val remoteParts = parseVersionParts(remoteVersion)
        val localParts = parseVersionParts(BuildConfig.VERSION_NAME)
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> =
        raw.trim().removePrefix("v").removePrefix("V")
            .split(".", "-", "_")
            .mapNotNull { it.toIntOrNull() }

    private fun ensureHttps(url: String): String =
        if (url.startsWith("http://")) "https://${url.removePrefix("http://")}" else url

    suspend fun downloadAndVerifyApk(
        context: Context,
        info: ChromeUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long, statusText: String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(isAllowedReleaseUrl(info.apkUrl)) { "Refusing untrusted or non-HTTPS APK download host." }
            val expectedSha = if (info.sha256.lowercase(Locale.ROOT).matches(SHA256_REGEX)) {
                info.sha256.lowercase(Locale.ROOT)
            } else {
                onProgress(0L, info.apkSize, "Fetching SHA-256 checksums…")
                fetchSha256Map(info.sha256SumsUrl)[info.apkName.lowercase(Locale.ROOT)].orEmpty()
            }
            require(expectedSha.matches(SHA256_REGEX)) {
                "Update verification failed: missing or invalid SHA-256 checksum for ${info.apkName}."
            }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { old -> if (old.isFile && old.name != info.apkName) old.delete() }
            val safeName = info.apkName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "ChromeOnSteroids-update.apk" }
            val outFile = File(dir, safeName)
            val tmpFile = File(dir, "$safeName.part")
            if (tmpFile.exists()) tmpFile.delete()

            onProgress(0L, info.apkSize, "Connecting to GitHub Releases…")
            val req = Request.Builder()
                .url(info.apkUrl)
                .header("User-Agent", USER_AGENT)
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed with HTTP ${resp.code}")
                val body = resp.body ?: error("Empty APK download response")
                val total = if (body.contentLength() > 0L) body.contentLength() else info.apkSize
                val md = MessageDigest.getInstance("SHA-256")
                var copied = 0L
                val buf = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            md.update(buf, 0, read)
                            copied += read
                            onProgress(copied, total, "Downloading ${info.apkName}…")
                        }
                        output.flush()
                    }
                }
                if (copied <= 0L) {
                    tmpFile.delete()
                    error("Downloaded APK was empty.")
                }

                val actualSha = md.digest().joinToString("") { "%02x".format(it) }
                onProgress(copied, total, "Verifying SHA-256 checksum…")
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    tmpFile.delete()
                    error("SHA-256 checksum mismatch!\nExpected: ${expectedSha.take(16)}…\nActual: ${actualSha.take(16)}…")
                }
                onProgress(copied, total, "Verifying app signing certificate…")
                if (!verifyArchiveMatchesAppSignature(context, tmpFile)) {
                    tmpFile.delete()
                    error("Downloaded APK signature or package ID does not match the installed app and was blocked.")
                }
                if (outFile.exists()) outFile.delete()
                check(tmpFile.renameTo(outFile)) { "Could not finalize downloaded APK file." }
            }
            outFile
        }
    }

    fun canInstallApks(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activity.packageName}")
                )
                activity.startActivity(intent)
            }.onFailure {
                Toast.makeText(activity, "Allow installing unknown apps for Chrome on Steroids in Settings.", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun launchInstaller(activity: Activity, apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            Toast.makeText(activity, "Downloaded APK file is missing.", Toast.LENGTH_SHORT).show()
            return false
        }
        if (!verifyArchiveMatchesAppSignature(activity, apkFile)) {
            apkFile.delete()
            Toast.makeText(activity, "Blocked APK with mismatched package or signing certificate.", Toast.LENGTH_LONG).show()
            return false
        }
        if (!canInstallApks(activity)) {
            showExpressiveSheet(
                activity = activity,
                iconRes = R.drawable.ic_lock,
                accentBg = false,
                badge = "PERMISSION REQUIRED",
                title = "Allow APK installs",
                message = "Android needs permission for Chrome on Steroids to install downloaded updates. Enable \"Install unknown apps\", then tap Install again.",
                metaPrimary = "Same signing certificate verified",
                metaSecondary = "SHA-256 integrity check passed before install.",
                primaryLabel = "Open Settings",
                onPrimary = { openInstallPermissionSettings(activity) },
                secondaryLabel = "Not now"
            )
            return false
        }
        runCatching { android.webkit.CookieManager.getInstance().flush() }
        return runCatching {
            val uri: Uri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(intent)
            true
        }.getOrElse { exc ->
            val msg = if (exc is ActivityNotFoundException) "No package installer found on device."
            else "Could not launch installer: ${exc.message}"
            Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
            false
        }
    }

    // ── M3 Expressive Updater Bottom Sheets ───────────────────────────────────────────────────

    private fun newSheet(activity: Activity, cancelable: Boolean = true): Pair<BottomSheetDialog, View> {
        val sheet = BottomSheetDialog(activity, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_updater_sheet, null)
        sheet.setContentView(view)
        sheet.setCancelable(cancelable)
        sheet.setCanceledOnTouchOutside(cancelable)
        val maxH = (activity.resources.displayMetrics.heightPixels * 0.86f).toInt()
        sheet.setOnShowListener {
            val bottomSheet = sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let { bs ->
                val lp = bs.layoutParams
                if (lp != null && bs.height > maxH) {
                    lp.height = maxH
                    bs.layoutParams = lp
                }
                bs.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    if (v.height > maxH) {
                        v.layoutParams = v.layoutParams.apply { height = maxH }
                    }
                }
                val beh = com.google.android.material.bottomsheet.BottomSheetBehavior.from(bs)
                beh.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
                beh.skipCollapsed = true
                beh.maxHeight = maxH
            }
        }
        return sheet to view
    }

    private fun styleIconAndBadge(
        activity: Activity,
        view: View,
        iconRes: Int,
        badge: String,
        useGreen: Boolean = false,
        useError: Boolean = false
    ) {
        val iconContainer = view.findViewById<FrameLayout>(R.id.updaterIconContainer)
        val icon = view.findViewById<ImageView>(R.id.updaterIcon)
        val badgeView = view.findViewById<TextView>(R.id.updaterBadge)

        val bgColor = ContextCompat.getColor(
            activity,
            when {
                useGreen -> R.color.chrome_green_bg
                useError -> R.color.chrome_surface_variant
                else -> R.color.chrome_accent_container
            }
        )
        val fgColor = ContextCompat.getColor(
            activity,
            when {
                useGreen -> R.color.chrome_green
                useError -> R.color.chrome_red
                else -> R.color.chrome_on_accent_container
            }
        )
        iconContainer.backgroundTintList = ColorStateList.valueOf(bgColor)
        icon.setImageResource(iconRes)
        icon.imageTintList = ColorStateList.valueOf(fgColor)
        badgeView.text = badge
        badgeView.backgroundTintList = ColorStateList.valueOf(bgColor)
        badgeView.setTextColor(fgColor)
    }

    private fun showExpressiveSheet(
        activity: Activity,
        iconRes: Int,
        accentBg: Boolean = true,
        useGreen: Boolean = false,
        useError: Boolean = false,
        badge: String,
        title: String,
        message: String,
        metaPrimary: String? = null,
        metaSecondary: String? = null,
        primaryLabel: String,
        onPrimary: () -> Unit,
        secondaryLabel: String? = "Close",
        onSecondary: (() -> Unit)? = null,
        tertiaryLabel: String? = null,
        onTertiary: (() -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val (sheet, view) = newSheet(activity, cancelable = true)
        styleIconAndBadge(activity, view, iconRes, badge, useGreen = useGreen, useError = useError)

        view.findViewById<TextView>(R.id.updaterTitle).text = title
        view.findViewById<TextView>(R.id.updaterMessage).text = message

        val metaCard = view.findViewById<LinearLayout>(R.id.updaterMetaCard)
        if (!metaPrimary.isNullOrBlank()) {
            metaCard.visibility = View.VISIBLE
            view.findViewById<TextView>(R.id.updaterMetaPrimary).text = metaPrimary
            val tvSec = view.findViewById<TextView>(R.id.updaterMetaSecondary)
            if (!metaSecondary.isNullOrBlank()) {
                tvSec.visibility = View.VISIBLE
                tvSec.text = metaSecondary
            } else {
                tvSec.visibility = View.GONE
            }
        } else {
            metaCard.visibility = View.GONE
        }

        val btnPrimary = view.findViewById<MaterialButton>(R.id.updaterBtnPrimary)
        btnPrimary.text = primaryLabel
        btnPrimary.setOnClickListener {
            sheet.dismiss()
            onPrimary()
        }

        val secRow = view.findViewById<LinearLayout>(R.id.updaterSecondaryRow)
        val btnSec = view.findViewById<MaterialButton>(R.id.updaterBtnSecondary)
        val gap = view.findViewById<Space>(R.id.updaterSecondaryGap)
        val btnTer = view.findViewById<MaterialButton>(R.id.updaterBtnTertiary)

        if (secondaryLabel.isNullOrBlank() && tertiaryLabel.isNullOrBlank()) {
            secRow.visibility = View.GONE
        } else {
            secRow.visibility = View.VISIBLE
            if (!secondaryLabel.isNullOrBlank()) {
                btnSec.visibility = View.VISIBLE
                btnSec.text = secondaryLabel
                btnSec.setOnClickListener {
                    sheet.dismiss()
                    onSecondary?.invoke()
                }
            } else {
                btnSec.visibility = View.GONE
            }
            if (!tertiaryLabel.isNullOrBlank()) {
                gap.visibility = if (btnSec.visibility == View.VISIBLE) View.VISIBLE else View.GONE
                btnTer.visibility = View.VISIBLE
                btnTer.text = tertiaryLabel
                btnTer.setOnClickListener {
                    sheet.dismiss()
                    onTertiary?.invoke()
                }
            } else {
                gap.visibility = View.GONE
                btnTer.visibility = View.GONE
            }
        }
        runCatching { sheet.show() }
    }

    fun showUpdateAvailableDialog(
        activity: Activity,
        scope: CoroutineScope,
        info: ChromeUpdateInfo,
        onLater: (() -> Unit)? = null
    ) {
        val edition = currentEdition()
        val sizeStr = if (info.apkSize > 0L) {
            String.format(Locale.US, "%.1f MB", info.apkSize / 1_048_576.0)
        } else {
            "Size checked on download"
        }
        val shaNote = if (info.sha256.matches(SHA256_REGEX)) {
            "SHA-256 checksum ready (${info.sha256.take(12)}…)"
        } else {
            "SHA-256 fetched & verified before install"
        }
        val altEdition = alternateEdition()
        val altLabel = if (altEdition == AppEdition.WEBVIEW_ONLY) "Get WebView" else "Get Full App"
        val altInfo = info.forEdition(altEdition)

        showExpressiveSheet(
            activity = activity,
            iconRes = R.drawable.ic_download_done,
            badge = "NEW • v${info.version}",
            title = "Update available",
            message = info.summary.ifBlank { "Chrome on Steroids v${info.version} is ready to download." },
            metaPrimary = "${edition.displayName} • $sizeStr",
            metaSecondary = "${info.apkName}\n$shaNote",
            primaryLabel = "Update to v${info.version}",
            onPrimary = { startUpdateDownloadDialog(activity, scope, info) },
            secondaryLabel = "Later",
            onSecondary = onLater,
            tertiaryLabel = if (altInfo != null) altLabel else "Releases",
            onTertiary = {
                if (altInfo != null) {
                    startUpdateDownloadDialog(activity, scope, altInfo, editionOverride = altEdition)
                } else {
                    runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl))) }
                }
            }
        )
    }

    fun startUpdateDownloadDialog(
        activity: Activity,
        scope: CoroutineScope,
        info: ChromeUpdateInfo,
        editionOverride: AppEdition? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val targetEdition = editionOverride ?: currentEdition()
        val (sheet, view) = newSheet(activity, cancelable = false)
        styleIconAndBadge(activity, view, R.drawable.ic_download, targetEdition.badgeLabel)

        view.findViewById<TextView>(R.id.updaterTitle).text = "Downloading v${info.version}"
        view.findViewById<TextView>(R.id.updaterMessage).text =
            "Fetching the signed ${targetEdition.displayName} APK and verifying SHA-256 + certificate integrity."
        view.findViewById<LinearLayout>(R.id.updaterMetaCard).visibility = View.GONE

        val progressCard = view.findViewById<LinearLayout>(R.id.updaterProgressCard)
        val tvStatus = view.findViewById<TextView>(R.id.updaterProgressStatus)
        val tvPct = view.findViewById<TextView>(R.id.updaterProgressPct)
        val progressBar = view.findViewById<LinearProgressIndicator>(R.id.updaterProgressBar)
        val tvDetail = view.findViewById<TextView>(R.id.updaterProgressDetail)
        progressCard.visibility = View.VISIBLE
        tvStatus.text = "Preparing download…"
        tvPct.text = "…"
        tvDetail.text = info.apkName
        progressBar.isIndeterminate = true

        val btnPrimary = view.findViewById<MaterialButton>(R.id.updaterBtnPrimary)
        btnPrimary.text = "Verifying & downloading…"
        btnPrimary.isEnabled = false
        btnPrimary.alpha = 0.7f

        var job: Job? = null
        val btnSecondary = view.findViewById<MaterialButton>(R.id.updaterBtnSecondary)
        btnSecondary.text = "Cancel"
        btnSecondary.setOnClickListener {
            job?.cancel()
            sheet.dismiss()
        }

        runCatching { sheet.show() }

        job = scope.launch {
            val result = downloadAndVerifyApk(activity, info) { done, total, status ->
                activity.runOnUiThread {
                    tvStatus.text = status
                    if (total > 0L) {
                        val pct = ((done * 100L) / total).toInt().coerceIn(0, 100)
                        if (progressBar.isIndeterminate) progressBar.isIndeterminate = false
                        progressBar.setProgressCompat(pct, true)
                        tvPct.text = "$pct%"
                        tvDetail.text = String.format(
                            Locale.US,
                            "%s • %.2f MB / %.2f MB",
                            info.apkName,
                            done / 1_048_576.0,
                            total / 1_048_576.0
                        )
                    } else {
                        if (!progressBar.isIndeterminate) progressBar.isIndeterminate = true
                        tvPct.text = "…"
                        tvDetail.text = String.format(Locale.US, "%s • %.2f MB downloaded", info.apkName, done / 1_048_576.0)
                    }
                }
            }
            if (sheet.isShowing) runCatching { sheet.dismiss() }
            if (activity.isFinishing || activity.isDestroyed) return@launch

            result.onSuccess { apkFile ->
                showExpressiveSheet(
                    activity = activity,
                    iconRes = R.drawable.ic_check_circle,
                    useGreen = true,
                    badge = "SHA-256 VERIFIED",
                    title = "Ready to install",
                    message = "The ${targetEdition.displayName} package passed both SHA-256 checksum and signing certificate verification.",
                    metaPrimary = "${info.apkName} • ${String.format(Locale.US, "%.2f MB", apkFile.length() / 1_048_576.0)}",
                    metaSecondary = if (info.sha256.isNotBlank()) "SHA-256: ${info.sha256.take(20)}…" else "Checksum matched SHA256SUMS.txt",
                    primaryLabel = "Install now",
                    onPrimary = { launchInstaller(activity, apkFile) },
                    secondaryLabel = "Later"
                )
            }.onFailure { err ->
                if (err is CancellationException) return@onFailure
                showExpressiveSheet(
                    activity = activity,
                    iconRes = R.drawable.ic_info,
                    useError = true,
                    badge = "UPDATE FAILED",
                    title = "Couldn't complete update",
                    message = err.message ?: "Could not download or verify the update APK.",
                    metaPrimary = info.apkName,
                    metaSecondary = "Check your connection or download directly from GitHub Releases.",
                    primaryLabel = "Try again",
                    onPrimary = { startUpdateDownloadDialog(activity, scope, info, editionOverride = targetEdition) },
                    secondaryLabel = "Open GitHub",
                    onSecondary = {
                        runCatching {
                            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl)))
                        }
                    },
                    tertiaryLabel = "Close"
                )
            }
        }
    }
}
