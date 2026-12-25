package com.frostysys.chrome.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import com.frostysys.BuildConfig
import com.frostysys.chrome.ui.UiAnimUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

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
    val isUpdateAvailable: Boolean
)

/**
 * In-app updater & APK installer for Chrome on Steroids.
 * - Checks GitHub Pages update.json first, falling back to GitHub Releases API.
 * - Downloads ChromeOnSteroids-v<ver>-github.apk over HTTPS with live progress.
 * - Verifies SHA-256 against update.json or SHA256SUMS.txt before invoking Package Installer.
 * - Handles Android 6.0+ FileProvider URIs and Android 8.0+ unknown-source permission cleanly.
 */
object ChromeUpdater {
    private val USER_AGENT = "ChromeOnSteroids/${BuildConfig.VERSION_NAME}"
    const val REPO = "frosty-sys/CHROMEonSTEROIDS"
    const val UPDATE_FEED_URL = "https://frosty-sys.github.io/CHROMEonSTEROIDS/update.json"
    const val GITHUB_LATEST_API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/$REPO/releases"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun checkForUpdates(): Result<ChromeUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val fromFeed = runCatching { fetchFromUpdateFeed() }.getOrNull()
            if (fromFeed != null) return@runCatching fromFeed
            fetchFromGitHubApi()
        }
    }

    private fun isValidCosApkName(name: String): Boolean {
        val lower = name.trim().lowercase(Locale.ROOT)
        return lower.endsWith(".apk") &&
            lower.contains("chromeonsteroids") &&
            !lower.contains("fdroid") &&
            !lower.contains("f-droid")
    }

    private fun fetchFromUpdateFeed(): ChromeUpdateInfo {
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
            val apkName = json.optString("apk_name").ifBlank { "ChromeOnSteroids-v$ver-github.apk" }
            if (!isValidCosApkName(apkName)) {
                error("Ignoring non-Chrome on Steroids update feed entry ($apkName).")
            }
            val apkUrl = json.optString("apk_url").ifBlank {
                "https://github.com/$REPO/releases/download/$tag/$apkName"
            }
            if (!apkUrl.lowercase(Locale.ROOT).contains("chromeonsteroids")) {
                error("Ignoring non-Chrome on Steroids APK URL.")
            }
            val shaUrl = json.optString("sha256sums_url").ifBlank {
                "https://github.com/$REPO/releases/download/$tag/SHA256SUMS.txt"
            }
            var sha = json.optString("sha256").trim().lowercase(Locale.ROOT)
            if (sha.isBlank()) {
                sha = runCatching { fetchExpectedSha256(shaUrl, apkName) }.getOrDefault("")
            }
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
                apkName = apkName,
                apkUrl = ensureHttps(apkUrl),
                apkSize = json.optLong("apk_size", 0L),
                sha256 = sha,
                sha256SumsUrl = ensureHttps(shaUrl),
                releaseUrl = ensureHttps(releaseUrl),
                publishedAt = json.optString("published_at"),
                source = "GitHub Pages update.json",
                isUpdateAvailable = isNewer(ver, verCode)
            )
        }
    }

    private fun parseReleaseObject(json: JSONObject): ChromeUpdateInfo? {
        if (json.optBoolean("draft", false)) return null
        val tag = json.optString("tag_name").trim()
        if (tag.isBlank()) return null
        val ver = tag.removePrefix("v").removePrefix("V")
        val assets = json.optJSONArray("assets") ?: return null

        var bestName = ""
        var bestUrl = ""
        var bestSize = 0L
        var bestScore = -1
        var sumsUrl = "https://github.com/$REPO/releases/download/$tag/SHA256SUMS.txt"

        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name").trim()
            val url = a.optString("browser_download_url").trim()
            val lower = name.lowercase(Locale.ROOT)
            if (lower == "sha256sums.txt" && url.startsWith("https://")) {
                sumsUrl = url
            }
            if (url.isBlank() || !isValidCosApkName(name)) continue
            val score = when {
                lower.startsWith("chromeonsteroids-v") && lower.contains("github") -> 5
                lower.contains("chromeonsteroids") && lower.contains("github") -> 4
                lower.contains("chromeonsteroids") -> 3
                else -> -1
            }
            if (score > bestScore) {
                bestScore = score
                bestName = name
                bestUrl = url
                bestSize = a.optLong("size", 0L)
            }
        }

        if (bestName.isBlank() || bestUrl.isBlank()) return null

        val sha = runCatching { fetchExpectedSha256(sumsUrl, bestName) }.getOrDefault("")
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
            apkName = bestName,
            apkUrl = ensureHttps(bestUrl),
            apkSize = bestSize,
            sha256 = sha,
            sha256SumsUrl = ensureHttps(sumsUrl),
            releaseUrl = ensureHttps(json.optString("html_url").ifBlank { "$RELEASES_PAGE_URL/tag/$tag" }),
            publishedAt = json.optString("published_at"),
            source = "GitHub Releases API",
            isUpdateAvailable = isNewer(ver, 0)
        )
    }

    private fun fetchFromGitHubApi(): ChromeUpdateInfo {
        val latestReq = Request.Builder()
            .url(GITHUB_LATEST_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(latestReq).execute().use { resp ->
            if (resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                if (body.isNotBlank()) {
                    parseReleaseObject(JSONObject(body))?.let { return it }
                }
            }
        }

        // Latest release may be a legacy non-Chrome on Steroids release; scan recent releases.
        val listReq = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases?per_page=15")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(listReq).execute().use { resp ->
            if (!resp.isSuccessful) error("GitHub Releases API returned HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val arr = org.json.JSONArray(body)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseReleaseObject(obj)?.let { return it }
            }
        }

        // No Chrome on Steroids APK published on GitHub yet; report up to date safely.
        return ChromeUpdateInfo(
            version = BuildConfig.VERSION_NAME,
            tagName = "v${BuildConfig.VERSION_NAME}",
            versionCode = BuildConfig.VERSION_CODE,
            title = "Chrome on Steroids v${BuildConfig.VERSION_NAME}",
            summary = "No newer Chrome on Steroids APK is published on GitHub Releases yet. Legacy releases are ignored for your safety.",
            apkName = "ChromeOnSteroids-v${BuildConfig.VERSION_NAME}-github.apk",
            apkUrl = "$RELEASES_PAGE_URL",
            apkSize = 0L,
            sha256 = "",
            sha256SumsUrl = "",
            releaseUrl = RELEASES_PAGE_URL,
            publishedAt = "",
            source = "Local version (no matching release yet)",
            isUpdateAvailable = false
        )
    }

    private fun fetchExpectedSha256(sumsUrl: String, apkName: String): String {
        if (!sumsUrl.startsWith("https://")) return ""
        val req = Request.Builder().url(sumsUrl).header("User-Agent", USER_AGENT).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return ""
            val txt = resp.body?.string().orEmpty()
            val target = apkName.lowercase(Locale.ROOT)
            for (rawLine in txt.lineSequence()) {
                val parts = rawLine.trim().split(Regex("\\s+"))
                if (parts.size < 2) continue
                val digest = parts[0].lowercase(Locale.ROOT)
                if (!digest.matches(Regex("^[0-9a-f]{64}$"))) continue
                val fname = parts.last().trimStart('*').substringAfterLast('/').substringAfterLast('\\').lowercase(Locale.ROOT)
                if (fname == target) return digest
            }
            return ""
        }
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
            require(info.apkUrl.startsWith("https://")) { "Refusing insecure non-HTTPS APK URL." }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Keep cache tidy by removing older APKs
            dir.listFiles()?.forEach { old -> if (old.isFile && old.name != info.apkName) old.delete() }
            val outFile = File(dir, info.apkName.ifBlank { "ChromeOnSteroids-update.apk" })
            val tmpFile = File(dir, "${outFile.name}.part")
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
                if (info.sha256.isNotBlank() && !actualSha.equals(info.sha256, ignoreCase = true)) {
                    tmpFile.delete()
                    error("SHA-256 checksum mismatch!\nExpected: ${info.sha256.take(16)}…\nActual: ${actualSha.take(16)}…")
                }
                val archivePkg = context.packageManager
                    .getPackageArchiveInfo(tmpFile.absolutePath, 0)
                    ?.packageName
                if (!archivePkg.isNullOrBlank() && archivePkg != context.packageName) {
                    tmpFile.delete()
                    error("Downloaded APK belongs to a different app ($archivePkg) and was blocked.")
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
        val archivePkg = activity.packageManager
            .getPackageArchiveInfo(apkFile.absolutePath, 0)
            ?.packageName
        if (!archivePkg.isNullOrBlank() && archivePkg != activity.packageName) {
            apkFile.delete()
            Toast.makeText(activity, "Blocked APK for a different app ($archivePkg).", Toast.LENGTH_LONG).show()
            return false
        }
        if (!canInstallApks(activity)) {
            AlertDialog.Builder(activity)
                .setTitle("Allow APK installs")
                .setMessage("Android requires permission to install updates downloaded by Chrome on Steroids. Enable \"Install unknown apps\" and tap Install again.")
                .setPositiveButton("Open Settings") { _, _ -> openInstallPermissionSettings(activity) }
                .setNegativeButton("Cancel", null)
                .show()
            return false
        }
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

    fun startUpdateDownloadDialog(
        activity: Activity,
        scope: CoroutineScope,
        info: ChromeUpdateInfo
    ) {
        val pad = UiAnimUtil.dp(activity, 20)
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, UiAnimUtil.dp(activity, 12), pad, UiAnimUtil.dp(activity, 8))
        }
        val tvStatus = TextView(activity).apply {
            text = "Preparing download…"
            textSize = 14f
        }
        val progressBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            max = 100
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiAnimUtil.dp(activity, 12)
                bottomMargin = UiAnimUtil.dp(activity, 6)
            }
        }
        val tvDetail = TextView(activity).apply {
            text = info.apkName
            textSize = 12f
        }
        container.addView(tvStatus)
        container.addView(progressBar)
        container.addView(tvDetail)

        var job: Job? = null
        val dialog = AlertDialog.Builder(activity)
            .setTitle("Updating to v${info.version}")
            .setView(container)
            .setCancelable(false)
            .setNegativeButton("Cancel") { _, _ -> job?.cancel() }
            .create()

        dialog.show()

        job = scope.launch {
            val result = downloadAndVerifyApk(activity, info) { done, total, status ->
                activity.runOnUiThread {
                    tvStatus.text = status
                    if (total > 0L) {
                        progressBar.isIndeterminate = false
                        val pct = ((done * 100L) / total).toInt().coerceIn(0, 100)
                        progressBar.progress = pct
                        tvDetail.text = String.format(
                            Locale.US,
                            "%d%% • %.2f MB / %.2f MB",
                            pct,
                            done / 1_048_576.0,
                            total / 1_048_576.0
                        )
                    } else {
                        progressBar.isIndeterminate = true
                        tvDetail.text = String.format(Locale.US, "%.2f MB downloaded", done / 1_048_576.0)
                    }
                }
            }
            if (dialog.isShowing) dialog.dismiss()
            result.onSuccess { apkFile ->
                val checkNote = if (info.sha256.isNotBlank()) "\n\nSHA-256 verified successfully." else "\n\n(No published checksum found for this build.)"
                AlertDialog.Builder(activity)
                    .setTitle("Update ready to install")
                    .setMessage("Downloaded ${info.apkName} (${String.format(Locale.US, "%.2f MB", apkFile.length() / 1_048_576.0)}).$checkNote")
                    .setPositiveButton("Install Now") { _, _ -> launchInstaller(activity, apkFile) }
                    .setNegativeButton("Later", null)
                    .show()
            }.onFailure { err ->
                if (err is CancellationException) return@onFailure
                AlertDialog.Builder(activity)
                    .setTitle("Update failed")
                    .setMessage(err.message ?: "Could not download the update APK.")
                    .setPositiveButton("Open GitHub") { _, _ ->
                        runCatching {
                            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl)))
                        }
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }
        }
    }
}
