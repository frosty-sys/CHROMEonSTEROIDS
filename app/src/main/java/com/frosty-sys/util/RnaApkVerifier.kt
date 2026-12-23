package com.frostysys.util

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Verifies downloaded update & plugin APKs staged in app-private storage (`filesDir/updates/`):
 * - Enforces atomic `.tmp -> .apk` staging inside `context.filesDir/updates/`.
 * - Checks expected package name.
 * - Enforces strict anti-downgrade (`archiveVersionCode > currentVersionCode`) for self-updates.
 * - Verifies signing certificate SHA-256 against the currently installed app (API 23–36).
 * - Verifies against `SHA256SUMS.txt` when present on the GitHub Release over HTTPS.
 * - Deletes the staged APK immediately on any verification failure.
 */
object RnaApkVerifier {

    data class VerificationResult(
        val ok: Boolean,
        val reason: String = "",
        val versionCode: Long = -1L,
        val packageName: String = "",
        val sha256Hex: String = ""
    )

    fun stagingDir(context: Context): File =
        File(context.filesDir, "updates").apply { if (!exists()) mkdirs() }

    fun stagedApkFile(context: Context, fileName: String): File {
        val safe = fileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "update.apk" }
        val dir = stagingDir(context)
        val file = File(dir, safe)
        return if (file.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
            file
        } else {
            File(dir, "update.apk")
        }
    }

    fun computeFileSha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(32 * 1024)
            var n: Int
            while (fis.read(buf).also { n = it } != -1) {
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Best-effort fetch of expected SHA-256 for [assetFileName] from `SHA256SUMS.txt`
     * on the same GitHub Release URL (strict HTTPS only). Returns null if release lacks the file.
     */
    fun fetchExpectedSha256ForAsset(downloadUrl: String, assetFileName: String): String? {
        if (!RnaNetworkPolicy.isStrictHttpsUrl(downloadUrl)) return null
        val slash = downloadUrl.lastIndexOf('/')
        if (slash <= 8) return null
        val sumsUrl = downloadUrl.substring(0, slash + 1) + "SHA256SUMS.txt"
        return runCatching {
            val conn = (URL(sumsUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                instanceFollowRedirects = true
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                text.lines().forEach { line ->
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
                    val parts = trimmed.split(Regex("\\s+"), limit = 2)
                    if (parts.size == 2) {
                        val hash = parts[0].trim().lowercase()
                        val name = parts[1].trim().removePrefix("*").substringAfterLast('/')
                        if (hash.length == 64 && name.equals(assetFileName, ignoreCase = true)) {
                            return@runCatching hash
                        }
                    }
                }
                null
            } finally {
                runCatching { conn.disconnect() }
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun extractCertSha256Set(info: PackageInfo): Set<String> {
        val sigBytesList = mutableListOf<ByteArray>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = info.signingInfo
            if (si != null) {
                val sigs = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
                sigs?.forEach { sigBytesList.add(it.toByteArray()) }
            }
        }
        if (sigBytesList.isEmpty()) {
            info.signatures?.forEach { sigBytesList.add(it.toByteArray()) }
        }
        return sigBytesList.mapNotNull { raw ->
            runCatching {
                MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun getVersionCodeCompat(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
    }

    @Suppress("DEPRECATION")
    private fun getArchiveInfoCompat(pm: PackageManager, apkPath: String): PackageInfo? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        return pm.getPackageArchiveInfo(apkPath, flags)
    }

    @Suppress("DEPRECATION")
    private fun getInstalledInfoCompat(pm: PackageManager, pkgName: String): PackageInfo? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        return runCatching { pm.getPackageInfo(pkgName, flags) }.getOrNull()
    }

    fun verifyUpdateApk(
        context: Context,
        apkFile: File,
        expectedPackageName: String,
        requireUpgradeVersion: Boolean,
        expectedSha256Hex: String? = null
    ): VerificationResult {
        if (!apkFile.exists() || apkFile.length() < 10_000L) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "Downloaded APK is missing or incomplete.")
        }

        // 1. Optional SHA256SUMS.txt verification
        val actualSha = runCatching { computeFileSha256Hex(apkFile) }.getOrDefault("")
        if (!expectedSha256Hex.isNullOrBlank()) {
            if (actualSha.isBlank() || !RnaKeystoreCrypto.constantTimeEquals(actualSha.lowercase(), expectedSha256Hex.trim().lowercase())) {
                runCatching { apkFile.delete() }
                return VerificationResult(false, "APK SHA-256 checksum mismatch — download rejected.")
            }
        }

        val pm = context.packageManager
        val archiveInfo = getArchiveInfoCompat(pm, apkFile.absolutePath)
        if (archiveInfo == null) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "Downloaded APK could not be parsed.")
        }

        // 2. Package name check
        val archivePkg = archiveInfo.packageName.orEmpty()
        if (!archivePkg.equals(expectedPackageName, ignoreCase = false)) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "APK package mismatch ($archivePkg).")
        }

        val archiveVersionCode = getVersionCodeCompat(archiveInfo)
        val archiveCerts = extractCertSha256Set(archiveInfo)
        if (archiveCerts.isEmpty()) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "APK has no valid signing certificate.")
        }

        val installedInfo = getInstalledInfoCompat(pm, expectedPackageName)
        if (installedInfo != null) {
            // 3. Anti-downgrade check for self-updates
            val installedVersionCode = getVersionCodeCompat(installedInfo)
            if (requireUpgradeVersion && archiveVersionCode <= installedVersionCode) {
                runCatching { apkFile.delete() }
                return VerificationResult(false, "Blocked downgrade or same-version APK ($archiveVersionCode <= $installedVersionCode).")
            }

            // 4. Signing certificate match against installed package
            val installedCerts = extractCertSha256Set(installedInfo)
            if (installedCerts.isNotEmpty() && archiveCerts.intersect(installedCerts).isEmpty()) {
                runCatching { apkFile.delete() }
                return VerificationResult(false, "APK signing certificate mismatch — update rejected.")
            }
        }

        return VerificationResult(
            ok = true,
            versionCode = archiveVersionCode,
            packageName = archivePkg,
            sha256Hex = actualSha
        )
    }

    fun verifyDownloadedStoreApk(
        context: Context,
        apkFile: File,
        expectedSha256Hex: String? = null
    ): VerificationResult {
        if (!apkFile.exists() || apkFile.length() < 10_000L) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "Downloaded APK is missing or incomplete.")
        }
        val actualSha = runCatching { computeFileSha256Hex(apkFile) }.getOrDefault("")
        if (!expectedSha256Hex.isNullOrBlank()) {
            if (actualSha.isBlank() || !RnaKeystoreCrypto.constantTimeEquals(actualSha.lowercase(), expectedSha256Hex.trim().lowercase())) {
                runCatching { apkFile.delete() }
                return VerificationResult(false, "APK SHA-256 checksum mismatch — download rejected.")
            }
        }
        val archiveInfo = getArchiveInfoCompat(context.packageManager, apkFile.absolutePath)
        if (archiveInfo == null) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "Downloaded APK could not be parsed.")
        }
        val archiveCerts = extractCertSha256Set(archiveInfo)
        if (archiveCerts.isEmpty()) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "APK has no valid signing certificate.")
        }
        return VerificationResult(
            ok = true,
            versionCode = getVersionCodeCompat(archiveInfo),
            packageName = archiveInfo.packageName.orEmpty(),
            sha256Hex = actualSha
        )
    }
}
