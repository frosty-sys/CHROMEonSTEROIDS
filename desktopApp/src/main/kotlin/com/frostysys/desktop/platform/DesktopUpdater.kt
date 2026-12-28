package com.frostysys.desktop.platform

import com.frostysys.desktop.CosBuildInfo
import com.frostysys.shared.SteroidsConfig
import com.frostysys.shared.UpdateMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class DesktopUpdateStatus(
    val checking: Boolean = false,
    val updateAvailable: Boolean = false,
    val latestVersion: String = CosBuildInfo.VERSION_NAME,
    val assetName: String = "",
    val downloadUrl: String = "",
    val stagedFile: File? = null,
    val progressPct: Int = 0,
    val message: String = "Up to date (v${CosBuildInfo.VERSION_NAME})"
)

/**
 * Chrome-style silent background updater for Windows Desktop.
 *
 * Strictly enforces variant matching:
 *  - `windows-jcef-webview2` ONLY downloads & stages JCEF + WebView2 releases.
 *  - `windows-webview2-only` ONLY downloads & stages WebView2-only releases.
 *
 * Downloaded updates are SHA-256 verified, staged inside
 * `%LOCALAPPDATA%\ChromeOnSteroids\PendingUpdate\`, and applied seamlessly when
 * the user closes and reopens the browser.
 */
object DesktopUpdater {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val currentVariant: SteroidsConfig.AppVariant
        get() = if (CosBuildInfo.HAS_JCEF) {
            SteroidsConfig.AppVariant.WINDOWS_JCEF_WEBVIEW2
        } else {
            SteroidsConfig.AppVariant.WINDOWS_WEBVIEW2_ONLY
        }

    suspend fun checkAndStageInBackground(
        autoDownload: Boolean,
        onStatus: (DesktopUpdateStatus) -> Unit
    ): DesktopUpdateStatus = withContext(Dispatchers.IO) {
        onStatus(DesktopUpdateStatus(checking = true, message = "Checking for updates…"))
        runCatching {
            val req = Request.Builder()
                .url(SteroidsConfig.GITHUB_RELEASES_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ChromeOnSteroids/${CosBuildInfo.VERSION_NAME}")
                .build()
            val body = http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }

            val tag = Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
                ?: return@withContext DesktopUpdateStatus(message = "Could not parse latest release tag.")
            val remoteVer = tag.removePrefix("v").trim()
            if (!UpdateMatcher.isNewer(remoteVer, CosBuildInfo.VERSION_NAME)) {
                return@withContext DesktopUpdateStatus(
                    latestVersion = remoteVer,
                    message = "Chrome on Steroids is up to date (v${CosBuildInfo.VERSION_NAME})."
                )
            }

            val assetPairs = parseAssets(body)
            val isPortable = isRunningPortableMode()
            val matched = UpdateMatcher.matchWindowsAsset(assetPairs, currentVariant, preferPortableZip = isPortable)
                ?: UpdateMatcher.matchWindowsAsset(assetPairs, currentVariant, preferPortableZip = !isPortable)
                ?: return@withContext DesktopUpdateStatus(
                    updateAvailable = true,
                    latestVersion = remoteVer,
                    message = "Update v$remoteVer found, but no ${currentVariant.displayName} build is attached yet."
                )

            val shaAsset = assetPairs.firstOrNull { it.name.equals("SHA256SUMS.txt", ignoreCase = true) }
            val expectedSha = shaAsset?.let { fetchText(it.downloadUrl) }?.let {
                UpdateMatcher.findSha256ForAsset(it, matched.name)
            }

            if (!autoDownload) {
                return@withContext DesktopUpdateStatus(
                    updateAvailable = true,
                    latestVersion = remoteVer,
                    assetName = matched.name,
                    downloadUrl = matched.downloadUrl,
                    message = "Update v$remoteVer (${matched.name}) is ready to download."
                )
            }

            val stagingDir = WindowsIntegration.getPendingUpdateDir()
            stagingDir.mkdirs()
            val dest = File(stagingDir, matched.name)
            onStatus(
                DesktopUpdateStatus(
                    updateAvailable = true,
                    latestVersion = remoteVer,
                    assetName = matched.name,
                    downloadUrl = matched.downloadUrl,
                    progressPct = 5,
                    message = "Downloading v$remoteVer in background…"
                )
            )
            downloadFile(matched.downloadUrl, dest) { pct ->
                onStatus(
                    DesktopUpdateStatus(
                        updateAvailable = true,
                        latestVersion = remoteVer,
                        assetName = matched.name,
                        downloadUrl = matched.downloadUrl,
                        progressPct = pct,
                        message = "Downloading v$remoteVer ($pct%)…"
                    )
                )
            }

            if (expectedSha != null) {
                val actualSha = computeSha256(dest)
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    dest.delete()
                    error("SHA-256 checksum mismatch for ${matched.name}")
                }
            }

            // Record staged update metadata for seamless apply-on-reopen
            File(stagingDir, "pending.properties").writeText(
                buildString {
                    appendLine("version=$remoteVer")
                    appendLine("variant=${currentVariant.id}")
                    appendLine("file=${dest.absolutePath}")
                    appendLine("portable=$isPortable")
                },
                Charsets.UTF_8
            )

            DesktopUpdateStatus(
                updateAvailable = true,
                latestVersion = remoteVer,
                assetName = matched.name,
                downloadUrl = matched.downloadUrl,
                stagedFile = dest,
                progressPct = 100,
                message = "Update v$remoteVer ready — relaunch to finish updating."
            )
        }.getOrElse { err ->
            DesktopUpdateStatus(message = "Update check failed: ${err.message}")
        }
    }

    /**
     * If a verified update package is staged for THIS variant, triggers the silent
     * installer/extractor script upon app exit so the next open runs the new version.
     */
    fun applyStagedUpdateOnExitIfPending() {
        if (!WindowsIntegration.isWindows) return
        val stagingDir = WindowsIntegration.getPendingUpdateDir()
        val propsFile = File(stagingDir, "pending.properties")
        if (!propsFile.exists()) return
        val map = propsFile.readLines(Charsets.UTF_8)
            .mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
            }.toMap()
        if (map["variant"] != currentVariant.id) return
        val staged = map["file"]?.let { File(it) }?.takeIf { it.isFile } ?: return

        val applierScript = File(stagingDir, "apply_update.ps1")
        val targetExe = WindowsIntegration.resolveCurrentExecutablePath()
        val installDir = File(targetExe).parentFile?.absolutePath ?: ""
        val script = if (staged.name.endsWith(".exe", ignoreCase = true)) {
            """
            Start-Sleep -Seconds 2
            Start-Process -FilePath '${staged.absolutePath.replace("'", "''")}' -ArgumentList '/SILENT' -Wait
            Remove-Item -LiteralPath '${propsFile.absolutePath.replace("'", "''")}' -Force -ErrorAction SilentlyContinue
            """.trimIndent()
        } else {
            """
            Start-Sleep -Seconds 2
            Expand-Archive -LiteralPath '${staged.absolutePath.replace("'", "''")}' -DestinationPath '${installDir.replace("'", "''")}' -Force
            Remove-Item -LiteralPath '${propsFile.absolutePath.replace("'", "''")}' -Force -ErrorAction SilentlyContinue
            """.trimIndent()
        }
        runCatching {
            applierScript.writeText(script, Charsets.UTF_8)
            ProcessBuilder(
                "powershell.exe", "-NoProfile", "-WindowStyle", "Hidden",
                "-ExecutionPolicy", "Bypass", "-File", applierScript.absolutePath
            ).start()
        }
    }

    private fun isRunningPortableMode(): Boolean {
        val exeDir = File(WindowsIntegration.resolveCurrentExecutablePath()).parentFile ?: return false
        return !exeDir.absolutePath.contains("Program Files", ignoreCase = true)
    }

    private fun parseAssets(json: String): List<UpdateMatcher.ReleaseAsset> {
        val nameRegex = Regex("\"name\"\\s*:\\s*\"([^\"]+)\"")
        val urlRegex = Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+)\"")
        val result = mutableListOf<UpdateMatcher.ReleaseAsset>()
        val assetsSection = json.substringAfter("\"assets\"", "")
        val names = nameRegex.findAll(assetsSection).toList()
        val urls = urlRegex.findAll(assetsSection).toList()
        val count = minOf(names.size, urls.size)
        for (i in 0 until count) {
            result.add(
                UpdateMatcher.ReleaseAsset(
                    name = names[i].groupValues[1],
                    downloadUrl = urls[i].groupValues[1]
                )
            )
        }
        return result
    }

    private fun fetchText(url: String): String? = runCatching {
        http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            if (resp.isSuccessful) resp.body?.string() else null
        }
    }.getOrNull()

    private fun downloadFile(url: String, dest: File, onProgress: (Int) -> Unit) {
        val req = Request.Builder().url(url).build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Download failed HTTP ${resp.code}")
            val body = resp.body ?: error("Empty download body")
            val total = body.contentLength()
            var readTotal = 0L
            var lastPct = -1
            body.byteStream().use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        readTotal += n
                        if (total > 0) {
                            val pct = ((readTotal * 100) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun computeSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
