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
import java.util.Locale

/**
 * Verifies downloaded update & plugin APKs staged in app-private storage (`filesDir/updates/`):
 * - Enforces atomic `.tmp -> .apk` staging inside `context.filesDir/updates/`.
 * - Checks expected package name (`com.frostysys.rnatv` or `com.frostysys.rnaplugin`).
 * - Enforces anti-downgrade against the target package's OWN installed versionCode (never cross-comparing).
 * - Verifies signing certificate SHA-256 against the installed target package, or installed RNA TV
 *   when installing RNA Plugin for the first time (API 23–36).
 * - Verifies against `SHA256SUMS.txt` using basename normalization over strict HTTPS with manual
 *   redirect host validation.
 * - Deletes the staged APK immediately on corrupt/package/cert/downgrade/SHA-256 mismatch failures,
 *   while keeping the staged APK on disk only when the SHA-256 checksum could not be fetched
 *   (after package name, versionCode, and signing certificate have already passed) so the UI can
 *   prompt Cancel vs. optional Advanced Install Anyway.
 */
object RnaApkVerifier {

    const val RNA_TV_PACKAGE = "com.frostysys.rnatv"
    const val RNA_PLUGIN_PACKAGE = "com.frostysys.rnaplugin"
    const val WEBSITE_CHECKSUMS_URL = "https://frosty-sys.github.io/rnatv/update/SHA256SUMS.txt"

    private const val MAX_CHECKSUMS_BYTES = 256 * 1024

    val TRUSTED_RELEASE_HOSTS: Set<String> = setOf(
        "frosty-sys.github.io",
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "raw.githubusercontent.com"
    )

    data class VerificationResult(
        val ok: Boolean,
        val reason: String = "",
        val versionCode: Long = -1L,
        val packageName: String = "",
        val sha256Hex: String = "",
        val checksumFailed: Boolean = false,
        val certFailed: Boolean = false,
        val checksumMismatch: Boolean = false,
        val checksumUnavailable: Boolean = false,
        val expectedSha256: String = "",
        val actualSha256: String = ""
    )

    fun isTrustedReleaseUrl(rawUrl: String): Boolean {
        if (!RnaNetworkPolicy.isStrictHttpsUrl(rawUrl)) return false
        val host = runCatching { URL(rawUrl.trim()).host?.lowercase(Locale.US) }.getOrNull() ?: return false
        return host in TRUSTED_RELEASE_HOSTS
    }

    fun extractAssetBasename(rawPathOrName: String): String {
        val cleaned = rawPathOrName
            .trim()
            .substringBefore('?')
            .substringBefore('#')
            .removePrefix("*")
            .trim()
        val afterSlash = cleaned.substringAfterLast('/').substringAfterLast('\\')
        return afterSlash.removePrefix("./").trim()
    }

    /**
     * Pure-JVM parser for `SHA256SUMS.txt` that matches by normalized basename so entries like
     * `./RNA-Plugin-v0.03-github.apk`, `apks/RNA-v4.1.8-github.apk`, or `*RNA-v4.1.8-github.apk`
     * all resolve reliably.
     */
    fun parseSha256Sums(text: String, assetFileName: String): String? {
        val targetBase = extractAssetBasename(assetFileName)
        if (targetBase.isBlank()) return null
        val hexRegex = Regex("^[0-9a-f]{64}$")
        for (rawLine in text.replace("\r\n", "\n").replace("\r", "\n").lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            if (parts.size != 2) continue
            val hash = parts[0].trim().lowercase(Locale.US)
            if (!hexRegex.matches(hash)) continue
            val entryBase = extractAssetBasename(parts[1])
            if (entryBase.equals(targetBase, ignoreCase = true)) {
                return hash
            }
        }
        return null
    }

    fun deriveChecksumsUrl(releaseDownloadUrl: String): String? {
        if (!RnaNetworkPolicy.isStrictHttpsUrl(releaseDownloadUrl)) return null
        val clean = releaseDownloadUrl.substringBefore('?').substringBefore('#')
        val host = runCatching { URL(clean).host?.lowercase(Locale.US) }.getOrNull() ?: return null
        // CDN redirect targets (objects/release-assets.githubusercontent.com) do NOT host SHA256SUMS.txt
        if (host != "github.com" && host != "frosty-sys.github.io" && host != "raw.githubusercontent.com") {
            return null
        }
        val slash = clean.lastIndexOf('/')
        if (slash <= 8) return null
        val candidate = clean.substring(0, slash + 1) + "SHA256SUMS.txt"
        return candidate.takeIf { isTrustedReleaseUrl(it) }
    }

    fun stagingDir(context: Context): File =
        File(context.filesDir, "updates").apply { if (!exists()) mkdirs() }

    fun stagedApkFile(context: Context, fileName: String): File {
        val safe = extractAssetBasename(fileName)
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

    private fun fetchTrustedText(startUrl: String, timeoutMs: Int = 7000): String? {
        var current = startUrl
        for (hop in 0 until 6) {
            if (!isTrustedReleaseUrl(current)) return null
            val conn = (URL(current).openConnection() as? HttpURLConnection) ?: return null
            conn.apply {
                instanceFollowRedirects = false
                connectTimeout = timeoutMs
                readTimeout = timeoutMs + 2000
                requestMethod = "GET"
                setRequestProperty("Accept", "text/plain, */*")
                setRequestProperty("User-Agent", "RNA-TV-Launcher/${com.frostysys.BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: return null
                    val next = URL(URL(current), loc).toString()
                    if (!isTrustedReleaseUrl(next)) return null
                    current = next
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) return null
                val out = java.io.ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buf = ByteArray(4096)
                    var total = 0
                    var r: Int
                    while (input.read(buf).also { r = it } != -1) {
                        total += r
                        if (total > MAX_CHECKSUMS_BYTES) return null
                        out.write(buf, 0, r)
                    }
                }
                return out.toString(Charsets.UTF_8.name())
            } catch (_: Exception) {
                return null
            } finally {
                runCatching { conn.disconnect() }
            }
        }
        return null
    }

    /**
     * Fetches expected SHA-256 for [assetFileName] from `SHA256SUMS.txt` on the original release URL
     * (NEVER the post-redirect CDN URL), falling back to optional [fallbackSumsUrls] (e.g. GitHub Pages mirror).
     */
    fun fetchExpectedSha256ForAsset(
        originalReleaseUrl: String,
        assetFileName: String,
        fallbackSumsUrls: List<String> = listOf(WEBSITE_CHECKSUMS_URL),
        candidateAssetNames: List<String> = emptyList()
    ): String? {
        val candidates = buildList {
            deriveChecksumsUrl(originalReleaseUrl)?.let { add(it) }
            fallbackSumsUrls.forEach { if (it.isNotBlank() && isTrustedReleaseUrl(it)) add(it) }
        }.distinct()

        val nameCandidates = buildList {
            if (assetFileName.isNotBlank()) add(assetFileName)
            extractAssetBasename(originalReleaseUrl).takeIf { it.isNotBlank() }?.let { add(it) }
            candidateAssetNames.forEach { if (it.isNotBlank()) add(it) }
        }.distinctBy { extractAssetBasename(it).lowercase(Locale.US) }

        for (sumsUrl in candidates) {
            val text = fetchTrustedText(sumsUrl) ?: continue
            for (name in nameCandidates) {
                val matched = parseSha256Sums(text, name)
                if (!matched.isNullOrBlank()) return matched
            }
        }
        return null
    }

    /**
     * Derives canonical release APK names (e.g. `RNA-v4.2.4-github.apk` or `RNA-Plugin-v0.04-github.apk`)
     * directly from a downloaded APK's PackageInfo so mirror downloads named `rna.apk` / `plugin.apk`
     * still match `SHA256SUMS.txt`.
     */
    fun deriveCanonicalReleaseAssetNames(
        context: Context,
        apkFile: File,
        expectedPackageName: String
    ): List<String> {
        val info = getArchiveInfoCompat(context.packageManager, apkFile.absolutePath) ?: return emptyList()
        val rawVer = info.versionName?.trim().orEmpty()
        val ver = rawVer.removePrefix("v").removePrefix("V").trim()
        if (ver.isBlank()) return emptyList()
        return if (expectedPackageName == RNA_PLUGIN_PACKAGE) {
            listOf(
                "RNA-Plugin-v$ver-github.apk",
                "RNA-Plugin-$ver-github.apk",
                "RNA-Plugin-v$ver.apk"
            )
        } else {
            listOf(
                "RNA-v$ver-github.apk",
                "RNA-$ver-github.apk",
                "RNA-v$ver.apk",
                "RNA-v$ver-fdroid.apk"
            )
        }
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
    fun getVersionCodeCompat(info: PackageInfo): Long {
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
        return runCatching { pm.getPackageArchiveInfo(apkPath, flags) }.getOrNull()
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

    /**
     * Pure-JVM decision helper for anti-downgrade check so unit tests can prove RNA Plugin installs
     * never compare against RNA TV's versionCode (e.g., 418).
     */
    fun isVersionAllowed(
        archiveVersionCode: Long,
        installedTargetVersionCode: Long,
        strictlyNewerRequired: Boolean
    ): Boolean {
        if (installedTargetVersionCode <= 0L) return true
        return if (strictlyNewerRequired) {
            archiveVersionCode > installedTargetVersionCode
        } else {
            archiveVersionCode >= installedTargetVersionCode
        }
    }

    fun verifyUpdateApk(
        context: Context,
        apkFile: File,
        expectedPackageName: String,
        requireUpgradeVersion: Boolean,
        expectedSha256Hex: String? = null,
        requireChecksum: Boolean = true
    ): VerificationResult {
        if (!apkFile.exists() || apkFile.length() < 10_000L) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "Downloaded APK is missing or incomplete (${apkFile.length()} bytes).")
        }

        val pm = context.packageManager
        val archiveInfo = getArchiveInfoCompat(pm, apkFile.absolutePath)
        if (archiveInfo == null) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "Downloaded APK could not be parsed (corrupt or incomplete file).")
        }

        // 1. Package name check (always against expected target package, never cross-checked!)
        val archivePkg = archiveInfo.packageName.orEmpty()
        if (!archivePkg.equals(expectedPackageName, ignoreCase = false)) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "APK package mismatch: expected $expectedPackageName, got $archivePkg.")
        }

        val archiveVersionCode = getVersionCodeCompat(archiveInfo)
        val archiveCerts = extractCertSha256Set(archiveInfo)
        val actualSha = runCatching { computeFileSha256Hex(apkFile) }.getOrDefault("").lowercase(Locale.US)
        val cleanExpected = expectedSha256Hex?.trim()?.lowercase(Locale.US).orEmpty()

        if (archiveCerts.isEmpty()) {
            runCatching { apkFile.delete() }
            return VerificationResult(
                ok = false,
                reason = "APK has no valid signing certificate.",
                versionCode = archiveVersionCode,
                packageName = archivePkg,
                sha256Hex = actualSha,
                expectedSha256 = cleanExpected,
                actualSha256 = actualSha
            )
        }

        // 2. Anti-downgrade & signing cert check strictly against target package's OWN installed versionCode
        val installedTargetInfo = getInstalledInfoCompat(pm, expectedPackageName)
        if (installedTargetInfo != null) {
            val installedVersionCode = getVersionCodeCompat(installedTargetInfo)
            if (!isVersionAllowed(archiveVersionCode, installedVersionCode, requireUpgradeVersion)) {
                runCatching { apkFile.delete() }
                val op = if (requireUpgradeVersion) "<=" else "<"
                return VerificationResult(
                    false,
                    "Blocked downgrade/same-version APK for $expectedPackageName ($archiveVersionCode $op $installedVersionCode)."
                )
            }
            val installedCerts = extractCertSha256Set(installedTargetInfo)
            if (installedCerts.isNotEmpty() && archiveCerts.intersect(installedCerts).isEmpty()) {
                runCatching { apkFile.delete() }
                return VerificationResult(
                    ok = false,
                    reason = "APK signing certificate does not match the installed app.",
                    versionCode = archiveVersionCode,
                    packageName = archivePkg,
                    sha256Hex = actualSha,
                    expectedSha256 = cleanExpected,
                    actualSha256 = actualSha
                )
            }
        } else if (expectedPackageName == RNA_PLUGIN_PACKAGE) {
            // First-time RNA Plugin install: check against RNA TV's own signing certificate
            val hostInfo = getInstalledInfoCompat(pm, context.packageName)
            val hostCerts = hostInfo?.let { extractCertSha256Set(it) }.orEmpty()
            if (hostCerts.isNotEmpty() && archiveCerts.intersect(hostCerts).isEmpty()) {
                runCatching { apkFile.delete() }
                return VerificationResult(
                    ok = false,
                    reason = "RNA Plugin signing certificate does not match this RNA. TV build.",
                    versionCode = archiveVersionCode,
                    packageName = archivePkg,
                    sha256Hex = actualSha,
                    expectedSha256 = cleanExpected,
                    actualSha256 = actualSha
                )
            }
        }

        // 3. SHA256SUMS.txt verification:
        //    - Hash mismatch (actual != expected): delete immediately, NO override.
        //    - Hash unavailable (missing/unreachable): keep staged APK for optional Advanced override.
        if (cleanExpected.isBlank()) {
            if (requireChecksum) {
                return VerificationResult(
                    ok = false,
                    reason = "SHA-256 checksum unavailable in SHA256SUMS.txt",
                    versionCode = archiveVersionCode,
                    packageName = archivePkg,
                    sha256Hex = actualSha,
                    checksumFailed = true,
                    checksumUnavailable = true,
                    expectedSha256 = "",
                    actualSha256 = actualSha
                )
            }
        } else if (actualSha.isBlank() || !RnaKeystoreCrypto.constantTimeEquals(actualSha, cleanExpected)) {
            runCatching { apkFile.delete() }
            return VerificationResult(
                ok = false,
                reason = "SHA-256 checksum mismatch — file deleted.",
                versionCode = archiveVersionCode,
                packageName = archivePkg,
                sha256Hex = actualSha,
                checksumFailed = false,
                checksumMismatch = true,
                expectedSha256 = cleanExpected,
                actualSha256 = actualSha
            )
        }

        return VerificationResult(
            ok = true,
            versionCode = archiveVersionCode,
            packageName = archivePkg,
            sha256Hex = actualSha,
            expectedSha256 = cleanExpected,
            actualSha256 = actualSha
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
        val archiveInfo = getArchiveInfoCompat(context.packageManager, apkFile.absolutePath)
        if (archiveInfo == null) {
            runCatching { apkFile.delete() }
            return VerificationResult(false, "Downloaded APK could not be parsed.")
        }
        val archiveCerts = extractCertSha256Set(archiveInfo)
        val actualSha = runCatching { computeFileSha256Hex(apkFile) }.getOrDefault("").lowercase(Locale.US)
        val cleanExpected = expectedSha256Hex?.trim()?.lowercase(Locale.US).orEmpty()
        if (archiveCerts.isEmpty()) {
            runCatching { apkFile.delete() }
            return VerificationResult(
                ok = false,
                reason = "APK has no valid signing certificate.",
                versionCode = getVersionCodeCompat(archiveInfo),
                packageName = archiveInfo.packageName.orEmpty(),
                sha256Hex = actualSha,
                expectedSha256 = cleanExpected,
                actualSha256 = actualSha
            )
        }
        if (cleanExpected.isNotBlank()) {
            if (actualSha.isBlank() || !RnaKeystoreCrypto.constantTimeEquals(actualSha, cleanExpected)) {
                runCatching { apkFile.delete() }
                return VerificationResult(
                    ok = false,
                    reason = "SHA-256 checksum mismatch — file deleted.",
                    versionCode = getVersionCodeCompat(archiveInfo),
                    packageName = archiveInfo.packageName.orEmpty(),
                    sha256Hex = actualSha,
                    checksumFailed = false,
                    checksumMismatch = true,
                    expectedSha256 = cleanExpected,
                    actualSha256 = actualSha
                )
            }
        }
        return VerificationResult(
            ok = true,
            versionCode = getVersionCodeCompat(archiveInfo),
            packageName = archiveInfo.packageName.orEmpty(),
            sha256Hex = actualSha,
            expectedSha256 = cleanExpected,
            actualSha256 = actualSha
        )
    }
}
