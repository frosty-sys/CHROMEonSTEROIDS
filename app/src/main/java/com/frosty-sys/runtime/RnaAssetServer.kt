package com.frostysys.runtime

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * Serves packaged `.rna`/`.wasm` bundles and bundled APK assets over a virtual HTTPS origin
 * (`https://appassets.rnatv.local/`) using [WebViewAssetLoader].
 *
 * - Explicit `application/wasm` MIME type handling for WebAssembly modules.
 * - Single-threaded Wasm only (no COOP/COEP headers or SharedArrayBuffer requirements).
 * - Strict canonicalPath traversal guards on both serving and `.rna` zip extraction.
 */
object RnaAssetServer {
    const val VIRTUAL_HOST = "appassets.rnatv.local"
    const val VIRTUAL_ORIGIN = "https://$VIRTUAL_HOST"
    const val ASSETS_PREFIX = "/assets/"
    const val BUNDLES_PREFIX = "/bundles/"
    const val WASM_DEMO_ENTRY_URL = "$VIRTUAL_ORIGIN${ASSETS_PREFIX}rna_apps/wasm_demo/index.html"

    private const val MAX_BUNDLE_FILES = 512
    private const val MAX_SINGLE_FILE_BYTES = 25L * 1024L * 1024L // 25 MB
    private const val MAX_TOTAL_BUNDLE_BYTES = 60L * 1024L * 1024L // 60 MB

    private val MIME_TYPES = mapOf(
        "wasm" to "application/wasm",
        "html" to "text/html",
        "htm" to "text/html",
        "js" to "application/javascript",
        "mjs" to "application/javascript",
        "css" to "text/css",
        "json" to "application/json",
        "svg" to "image/svg+xml",
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "ico" to "image/x-icon",
        "woff" to "font/woff",
        "woff2" to "font/woff2",
        "ttf" to "font/ttf",
        "mp3" to "audio/mpeg",
        "ogg" to "audio/ogg",
        "wav" to "audio/wav",
        "txt" to "text/plain"
    )

    private val ALLOWED_BUNDLE_EXTENSIONS = setOf(
        "html", "htm", "js", "mjs", "cjs", "css", "wasm", "json", "svg",
        "png", "jpg", "jpeg", "webp", "gif", "ico", "woff", "woff2", "ttf", "otf",
        "mp3", "ogg", "wav", "mp4", "webm", "txt", "map"
    )

    private val BLOCKED_BUNDLE_EXTENSIONS = setOf(
        "pk8", "x509", "key", "pem", "jks", "keystore", "p12", "pfx",
        "xml", "db", "sqlite", "sqlite3", "apk", "data", "dex", "so"
    )

    fun bundlesRootDir(context: Context): File =
        File(context.filesDir, "rna_bundles").apply { if (!exists()) mkdirs() }

    fun resolveMimeType(path: String): String {
        val ext = path.substringBefore('?').substringBefore('#')
            .substringAfterLast('.', "")
            .lowercase(Locale.US)
        return MIME_TYPES[ext] ?: "application/octet-stream"
    }

    fun isTextMime(mime: String): Boolean =
        mime.startsWith("text/") ||
            mime == "application/javascript" ||
            mime == "application/json" ||
            mime == "image/svg+xml"

    fun isVirtualOriginUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith("$VIRTUAL_ORIGIN/", ignoreCase = true) ||
            url.equals(VIRTUAL_ORIGIN, ignoreCase = true)
    }

    /**
     * Converts a `file://` bundle path stored in legacy Room rows into a safe virtual HTTPS URL
     * under `https://appassets.rnatv.local/bundles/...` strictly inside `filesDir/rna_bundles/`.
     */
    fun toVirtualBundleUrlIfLocal(context: Context, rawEntry: String): String? {
        val trimmed = rawEntry.trim()
        if (isVirtualOriginUrl(trimmed)) return trimmed
        val path = when {
            trimmed.startsWith("file:///android_asset/", ignoreCase = true) -> {
                val rel = trimmed.removePrefix("file:///android_asset/").trimStart('/')
                if (rel.contains("..") || rel.contains("\\")) return null
                return "$VIRTUAL_ORIGIN$ASSETS_PREFIX$rel"
            }
            trimmed.startsWith("file://", ignoreCase = true) -> Uri.parse(trimmed).path ?: return null
            else -> return null
        }
        val file = File(path)
        val canonicalBundles = bundlesRootDir(context).canonicalPath.let {
            if (it.endsWith(File.separator)) it else it + File.separator
        }
        val canonicalTarget = runCatching { file.canonicalPath }.getOrNull() ?: return null
        if (!canonicalTarget.startsWith(canonicalBundles)) return null
        val rel = canonicalTarget.removePrefix(canonicalBundles).replace(File.separatorChar, '/')
        return "$VIRTUAL_ORIGIN$BUNDLES_PREFIX$rel"
    }

    /**
     * Extracts the bundle directory segment from a virtual bundle entry URL (for scoping).
     */
    fun extractBundleFolderFromUrl(url: String?): String? {
        if (url.isNullOrBlank() || !isVirtualOriginUrl(url)) return null
        val path = runCatching { Uri.parse(url).path.orEmpty() }.getOrDefault("")
        if (!path.startsWith(BUNDLES_PREFIX, ignoreCase = true)) return null
        var rel = path.substring(BUNDLES_PREFIX.length).trimStart('/')
        if (rel.startsWith("rna_bundles/", ignoreCase = true)) {
            rel = rel.removePrefix("rna_bundles/").trimStart('/')
        }
        val firstSegment = rel.substringBefore('/').trim()
        if (firstSegment.isEmpty() || firstSegment == "." || firstSegment == ".." || firstSegment.contains('\\')) {
            return null
        }
        return firstSegment.takeIf { it.matches(Regex("[a-zA-Z0-9._-]+")) }
    }

    /**
     * Builds a [WebViewAssetLoader] serving both APK `/assets/...` (with explicit
     * `application/wasm` MIME type) and extracted app bundles strictly scoped under
     * `filesDir/rna_bundles/<activeBundleFolder>/`.
     */
    fun createAssetLoader(context: Context, activeBundleFolder: String? = null): WebViewAssetLoader {
        val appContext = context.applicationContext
        val safeBundleFolder = activeBundleFolder
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "." && it != ".." && it.matches(Regex("[a-zA-Z0-9._-]+")) }
        return WebViewAssetLoader.Builder()
            .setDomain(VIRTUAL_HOST)
            .setHttpAllowed(false)
            .addPathHandler(ASSETS_PREFIX) { rawPath ->
                serveApkAsset(appContext, rawPath)
            }
            .addPathHandler(BUNDLES_PREFIX) { rawPath ->
                serveInternalFile(appContext, rawPath, safeBundleFolder)
            }
            .build()
    }

    private fun serveApkAsset(context: Context, rawPath: String): WebResourceResponse? {
        val normalized = normalizeRelativePath(rawPath) ?: return notFoundResponse()
        val ext = normalized.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isEmpty() || ext in BLOCKED_BUNDLE_EXTENSIONS || ext !in ALLOWED_BUNDLE_EXTENSIONS) {
            return forbiddenResponse()
        }
        return try {
            val stream = context.assets.open(normalized)
            val mime = resolveMimeType(normalized)
            buildResponse(mime, stream)
        } catch (_: Exception) {
            notFoundResponse()
        }
    }

    private fun serveInternalFile(
        context: Context,
        rawPath: String,
        activeBundleFolder: String?
    ): WebResourceResponse? {
        var normalized = normalizeRelativePath(rawPath) ?: return forbiddenResponse()
        // Backwards compatibility for legacy stored URLs containing `/bundles/rna_bundles/<id>/...`
        if (normalized.startsWith("rna_bundles/", ignoreCase = true)) {
            normalized = normalized.removePrefix("rna_bundles/").trimStart('/')
        }
        val ext = normalized.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isEmpty() || ext in BLOCKED_BUNDLE_EXTENSIONS || ext !in ALLOWED_BUNDLE_EXTENSIONS) {
            return forbiddenResponse()
        }
        return try {
            val bundlesRoot = bundlesRootDir(context).canonicalFile
            val root = if (activeBundleFolder != null) {
                File(bundlesRoot, activeBundleFolder).canonicalFile
            } else {
                bundlesRoot
            }
            val bundlesPrefix = bundlesRoot.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
            if (activeBundleFolder != null && !root.path.startsWith(bundlesPrefix)) {
                return forbiddenResponse()
            }
            val rootPrefix = root.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
            // Strip matching bundle folder prefix when URL is `/bundles/<bundleId>/index.html`
            val effectiveRel = if (activeBundleFolder != null && normalized.startsWith("$activeBundleFolder/")) {
                normalized.removePrefix("$activeBundleFolder/")
            } else {
                normalized
            }
            if (effectiveRel.isEmpty()) return forbiddenResponse()
            val candidate = File(root, effectiveRel).canonicalFile
            if (!candidate.path.startsWith(rootPrefix) || !candidate.isFile || !candidate.canRead()) {
                return forbiddenResponse()
            }
            val mime = resolveMimeType(candidate.name)
            buildResponse(mime, BufferedInputStream(FileInputStream(candidate)))
        } catch (_: Exception) {
            notFoundResponse()
        }
    }

    private fun normalizeRelativePath(rawPath: String): String? {
        val clean = rawPath.substringBefore('?').substringBefore('#')
            .replace('\\', '/')
            .trimStart('/')
        if (clean.isEmpty()) return null
        val parts = clean.split('/')
        if (parts.any { it == ".." || it.contains('\u0000') }) return null
        return parts.filter { it.isNotEmpty() && it != "." }.joinToString("/")
            .takeIf { it.isNotEmpty() }
    }

    private fun buildResponse(mime: String, stream: java.io.InputStream): WebResourceResponse {
        val headers = mapOf(
            "X-Content-Type-Options" to "nosniff",
            "Cache-Control" to "no-store",
            "Content-Type" to if (isTextMime(mime)) "$mime; charset=UTF-8" else mime
        )
        return WebResourceResponse(
            mime,
            if (isTextMime(mime)) "UTF-8" else null,
            200,
            "OK",
            headers,
            stream
        )
    }

    private fun notFoundResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "UTF-8",
        404,
        "Not Found",
        mapOf("X-Content-Type-Options" to "nosniff"),
        ByteArrayInputStream("Asset not found".toByteArray(Charsets.UTF_8))
    )

    private fun forbiddenResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "UTF-8",
        403,
        "Forbidden",
        mapOf("X-Content-Type-Options" to "nosniff"),
        ByteArrayInputStream("Access denied".toByteArray(Charsets.UTF_8))
    )

    /**
     * Safely resolves a zip entry destination inside [targetDir], preventing Zip Slip traversal.
     */
    fun safeResolveZipTarget(targetDir: File, entryName: String): File? {
        val normalized = entryName.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty() || normalized.contains('\u0000')) return null
        val segments = normalized.split('/')
        if (segments.any { it == ".." }) return null
        val rootCanonical = targetDir.canonicalFile.path.let {
            if (it.endsWith(File.separator)) it else it + File.separator
        }
        val destFile = File(targetDir, normalized).canonicalFile
        if (!destFile.path.startsWith(rootCanonical)) return null
        return destFile
    }

    data class ImportedBundleResult(
        val manifest: RnaAppManifest,
        val entryVirtualUrl: String,
        val bundleDir: File
    )

    /**
     * Extracts a user-selected `.rna` (zip) bundle safely on [Dispatchers.IO] with Zip Slip guards,
     * extension filtering, and size limits.
     */
    suspend fun extractRnaBundle(context: Context, uri: Uri): Result<ImportedBundleResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bundleId = "bundle_${System.currentTimeMillis()}"
                val targetDir = File(bundlesRootDir(context), bundleId).apply { mkdirs() }
                var manifestJson: String? = null
                var fileCount = 0
                var totalBytes = 0L
                val buffer = ByteArray(8192)

                try {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Cannot open selected .rna bundle.")
                    ZipInputStream(BufferedInputStream(input)).use { zis ->
                        var entry: ZipEntry? = zis.nextEntry
                        while (entry != null) {
                            val rawName = entry.name
                            if (!entry.isDirectory) {
                                fileCount++
                                if (fileCount > MAX_BUNDLE_FILES) {
                                    throw SecurityException("Bundle exceeds maximum file limit ($MAX_BUNDLE_FILES).")
                                }
                                if (rawName.equals("manifest.json", ignoreCase = true) ||
                                    rawName.endsWith("/manifest.json", ignoreCase = true) && rawName.count { it == '/' } == 1
                                ) {
                                    val bytes = readBounded(zis, 256 * 1024L, buffer)
                                    totalBytes += bytes.size
                                    manifestJson = String(bytes, Charsets.UTF_8)
                                } else {
                                    val relName = rawName.removePrefix("web/").removePrefix("./")
                                    val ext = relName.substringAfterLast('.', "").lowercase(Locale.US)
                                    if (ext in ALLOWED_BUNDLE_EXTENSIONS) {
                                        val dest = safeResolveZipTarget(targetDir, relName)
                                            ?: throw SecurityException("Blocked unsafe path in bundle: $rawName")
                                        dest.parentFile?.mkdirs()
                                        var written = 0L
                                        FileOutputStream(dest).use { out ->
                                            var read = zis.read(buffer)
                                            while (read != -1) {
                                                written += read
                                                totalBytes += read
                                                if (written > MAX_SINGLE_FILE_BYTES || totalBytes > MAX_TOTAL_BUNDLE_BYTES) {
                                                    throw SecurityException("Bundle exceeds maximum allowed size.")
                                                }
                                                out.write(buffer, 0, read)
                                                read = zis.read(buffer)
                                            }
                                        }
                                    }
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }

                    val parsedManifest = manifestJson?.let { RnaAppManifest.parseJson(it) }
                    val indexFile = locateEntryFile(targetDir, parsedManifest?.entry)
                        ?: throw IllegalStateException("No valid index.html entry found in .rna bundle.")

                    val bundlesPrefix = bundlesRootDir(context).canonicalFile.path.let {
                        if (it.endsWith(File.separator)) it else it + File.separator
                    }
                    val relEntryPath = indexFile.canonicalFile.path
                        .removePrefix(bundlesPrefix)
                        .replace(File.separatorChar, '/')
                    val virtualUrl = "$VIRTUAL_ORIGIN$BUNDLES_PREFIX$relEntryPath"

                    val finalManifest = (parsedManifest ?: RnaAppManifest(
                        id = RnaAppManifest.sanitizeId(bundleId),
                        name = indexFile.parentFile?.name?.take(32) ?: "Imported RNA App",
                        version = "1.0.0",
                        type = RnaAppManifest.TYPE_WASM_BUNDLE,
                        entry = virtualUrl,
                        userAgentMode = RnaAppManifest.UA_TV,
                        defaultNavMode = RnaAppManifest.NAV_DPAD,
                        enableAdBlock = false
                    )).copy(
                        type = RnaAppManifest.TYPE_WASM_BUNDLE,
                        entry = virtualUrl
                    )

                    ImportedBundleResult(
                        manifest = finalManifest,
                        entryVirtualUrl = virtualUrl,
                        bundleDir = targetDir
                    )
                } catch (err: Throwable) {
                    runCatching { targetDir.deleteRecursively() }
                    throw err
                }
            }
        }

    private fun readBounded(input: ZipInputStream, maxBytes: Long, buffer: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var total = 0L
        var read = input.read(buffer)
        while (read != -1) {
            total += read
            if (total > maxBytes) {
                throw SecurityException("Manifest file exceeds maximum allowed size.")
            }
            out.write(buffer, 0, read)
            read = input.read(buffer)
        }
        return out.toByteArray()
    }

    private fun locateEntryFile(bundleDir: File, manifestEntry: String?): File? {
        if (!manifestEntry.isNullOrBlank() &&
            !manifestEntry.contains("://") &&
            !manifestEntry.contains("..")
        ) {
            val candidate = safeResolveZipTarget(bundleDir, manifestEntry)
            if (candidate != null && candidate.isFile) return candidate
        }
        val direct = File(bundleDir, "index.html")
        if (direct.isFile) return direct
        return bundleDir.walkTopDown()
            .maxDepth(3)
            .firstOrNull { it.isFile && it.name.equals("index.html", ignoreCase = true) }
    }
}
