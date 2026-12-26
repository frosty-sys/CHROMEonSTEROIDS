package com.frostysys.chrome.ext

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.frostysys.chrome.model.ChromeExtension
import com.frostysys.chrome.model.ExtensionContentScript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Safe persistent store, CRX2/CRX3 unpacker, manifest parser, and Chrome Web Store downloader.
 * Zero external executable (.dex/.so) loading; strictly extracts web extension assets (JS/CSS/HTML/JSON/images)
 * into app-private filesDir/extensions/<id>/ with Zip-Slip path traversal protection.
 */
object ExtensionStore {
    private const val PREFS = "cos_extensions_store"
    private const val KEY_LIST = "installed_extensions_v1"
    private const val STORAGE_PREFIX = "ext_storage_"
    private const val MAX_EXTRACTED_BYTES = 120L * 1024L * 1024L
    private const val MAX_DOWNLOAD_BYTES = 60L * 1024L * 1024L

    const val CWS_HOME_URL = "https://chromewebstore.google.com/"
    private val EXT_ID_REGEX = Regex("^[a-p]{32}$")
    private val CWS_DETAIL_REGEX = Regex("chrome(?:webstore\\.google\\.com|\\.google\\.com/webstore)/detail/(?:[^/]+/)?([a-p]{32})", RegexOption.IGNORE_CASE)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun extensionsRoot(ctx: Context): File = File(ctx.filesDir, "extensions").apply { mkdirs() }

    fun extensionDir(ctx: Context, id: String): File = File(extensionsRoot(ctx), sanitizeId(id))

    private fun sanitizeId(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9_-]"), "").take(48).ifBlank { "ext_${UUID.randomUUID().toString().take(8)}" }

    /** Extract a 32-char Chrome Web Store ID from a store URL or raw ID. */
    fun extractExtensionId(input: String): String? {
        val trimmed = input.trim()
        if (EXT_ID_REGEX.matches(trimmed.lowercase(Locale.US))) return trimmed.lowercase(Locale.US)
        CWS_DETAIL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it.lowercase(Locale.US) }
        val rawMatch = Regex("([a-p]{32})", RegexOption.IGNORE_CASE).find(trimmed)
        if (rawMatch != null && trimmed.contains("chrome", ignoreCase = true) && trimmed.contains("store", ignoreCase = true)) {
            return rawMatch.groupValues[1].lowercase(Locale.US)
        }
        return null
    }

    fun isChromeWebStoreDetailUrl(url: String): Boolean =
        CWS_DETAIL_REGEX.containsMatchIn(url)

    fun buildCrxDownloadUrl(extId: String, prod: String = "chromiumcrx"): String =
        "https://clients2.google.com/service/update2/crx?response=redirect&os=win&arch=x64&os_arch=x86_64&nacl_arch=x86-64&prod=$prod&prodchannel=&prodversion=131.0.6778.204&lang=en-US&acceptformat=crx2,crx3&x=id%3D${extId}%26installsource%3Dondemand%26uc"

    fun list(ctx: Context): List<ChromeExtension> {
        val raw = prefs(ctx).getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(fromJson(arr.getJSONObject(i)))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun get(ctx: Context, id: String): ChromeExtension? = list(ctx).firstOrNull { it.id == id }

    fun saveAll(ctx: Context, items: List<ChromeExtension>) {
        val arr = JSONArray()
        items.forEach { arr.put(toJson(it)) }
        prefs(ctx).edit().putString(KEY_LIST, arr.toString()).apply()
    }

    fun upsert(ctx: Context, ext: ChromeExtension) {
        val current = list(ctx).toMutableList()
        val idx = current.indexOfFirst { it.id == ext.id }
        if (idx >= 0) current[idx] = ext else current.add(0, ext)
        saveAll(ctx, current)
    }

    fun setEnabled(ctx: Context, id: String, enabled: Boolean) {
        val updated = list(ctx).map { if (it.id == id) it.copy(enabled = enabled) else it }
        saveAll(ctx, updated)
    }

    fun setPinned(ctx: Context, id: String, pinned: Boolean) {
        val updated = list(ctx).map { if (it.id == id) it.copy(pinned = pinned) else it }
        saveAll(ctx, updated)
    }

    fun remove(ctx: Context, id: String) {
        saveAll(ctx, list(ctx).filterNot { it.id == id })
        runCatching { extensionDir(ctx, id).deleteRecursively() }
        val ed = prefs(ctx).edit()
        listOf("local", "sync", "session").forEach { area -> ed.remove("${STORAGE_PREFIX}${area}_$id") }
        ed.apply()
    }

    // ── chrome.storage persistence ──────────────────────────────────────────────────────────
    fun getStorageJson(ctx: Context, extId: String, area: String): JSONObject {
        val key = "${STORAGE_PREFIX}${area}_${sanitizeId(extId)}"
        val raw = prefs(ctx).getString(key, null) ?: return JSONObject()
        return runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
    }

    fun setStorageKeys(ctx: Context, extId: String, area: String, items: JSONObject) {
        val obj = getStorageJson(ctx, extId, area)
        val keys = items.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            obj.put(k, items.opt(k))
        }
        prefs(ctx).edit().putString("${STORAGE_PREFIX}${area}_${sanitizeId(extId)}", obj.toString()).apply()
    }

    fun removeStorageKeys(ctx: Context, extId: String, area: String, keys: List<String>) {
        val obj = getStorageJson(ctx, extId, area)
        keys.forEach { obj.remove(it) }
        prefs(ctx).edit().putString("${STORAGE_PREFIX}${area}_${sanitizeId(extId)}", obj.toString()).apply()
    }

    fun clearStorage(ctx: Context, extId: String, area: String) {
        prefs(ctx).edit().remove("${STORAGE_PREFIX}${area}_${sanitizeId(extId)}").apply()
    }

    fun loadIconBitmap(ctx: Context, ext: ChromeExtension): Bitmap? {
        if (ext.iconPath.isBlank()) return null
        val file = File(extensionDir(ctx, ext.id), ext.iconPath)
        if (!file.isFile) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    // ── Install from Chrome Web Store ───────────────────────────────────────────────────────
    suspend fun installFromChromeWebStore(
        ctx: Context,
        urlOrId: String,
        onStatus: ((String) -> Unit)? = null
    ): Result<ChromeExtension> = withContext(Dispatchers.IO) {
        runCatching {
            val extId = extractExtensionId(urlOrId)
                ?: throw IllegalArgumentException("Could not find a valid 32-letter Chrome Web Store extension ID.")
            onStatus?.invoke("Downloading extension package from Chrome Web Store…")
            val candidateUrls = listOf(
                buildCrxDownloadUrl(extId, "chromiumcrx"),
                buildCrxDownloadUrl(extId, "chromecrx")
            )
            var downloaded: ByteArray? = null
            var lastErr = "Chrome Web Store did not return a CRX package."
            for (crxUrl in candidateUrls) {
                val req = Request.Builder()
                    .url(crxUrl)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.204 Safari/537.36")
                    .header("Accept", "*/*")
                    .build()
                runCatching {
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.code == 204) {
                            throw IllegalStateException("Chrome Web Store returned 204 (no update package for this ID).")
                        }
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("Chrome Web Store returned HTTP ${resp.code}.")
                        }
                        val body = resp.body ?: throw IllegalStateException("Empty download response from Chrome Web Store.")
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        body.byteStream().use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                total += n
                                if (total > MAX_DOWNLOAD_BYTES) {
                                    throw IllegalStateException("Extension exceeds 60 MB limit.")
                                }
                                out.write(buf, 0, n)
                            }
                        }
                        val arr = out.toByteArray()
                        if (arr.size < 16) {
                            throw IllegalStateException("Downloaded package is too small or blocked by Chrome Web Store.")
                        }
                        arr
                    }
                }.onSuccess { downloaded = it }.onFailure { lastErr = it.message ?: lastErr }
                if (downloaded != null) break
            }
            val bytes = downloaded ?: throw IllegalStateException(lastErr)
            onStatus?.invoke("Unpacking extension manifest & scripts…")
            val storeUrl = "https://chromewebstore.google.com/detail/$extId"
            installFromBytes(ctx, bytes, forcedId = extId, source = "cws", storeUrl = storeUrl)
        }
    }

    // ── Install local .crx or .zip via SAF Uri ──────────────────────────────────────────────
    suspend fun installFromUri(ctx: Context, uri: Uri): Result<ChromeExtension> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_DOWNLOAD_BYTES) throw IllegalStateException("Extension package exceeds 60 MB limit.")
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            } ?: throw IllegalStateException("Unable to read selected file.")
            installFromBytes(ctx, bytes, forcedId = null, source = "local", storeUrl = "")
        }
    }

    /** Strips CRX2/CRX3 header if present, safely unpacks ZIP, and parses manifest.json. */
    private fun installFromBytes(
        ctx: Context,
        rawBytes: ByteArray,
        forcedId: String?,
        source: String,
        storeUrl: String
    ): ChromeExtension {
        val zipBytes = stripCrxHeader(rawBytes)
        val extId = sanitizeId(forcedId ?: "local_${UUID.randomUUID().toString().replace("-", "").take(12)}")
        val targetDir = extensionDir(ctx, extId)
        val tempDir = File(extensionsRoot(ctx), ".tmp_$extId").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        try {
            val canonicalTemp = tempDir.canonicalPath + File.separator
            var extractedTotal = 0L
            var entryCount = 0
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    val rawName = entry.name.replace('\\', '/').trimStart('/')
                    if (rawName.isBlank() || rawName.contains("..")) {
                        zis.closeEntry()
                        continue
                    }
                    val dest = File(tempDir, rawName)
                    if (!dest.canonicalPath.startsWith(canonicalTemp) && dest.canonicalPath != tempDir.canonicalPath) {
                        throw SecurityException("Blocked unsafe path in extension archive: $rawName")
                    }
                    if (entry.isDirectory) {
                        dest.mkdirs()
                    } else {
                        dest.parentFile?.mkdirs()
                        FileOutputStream(dest).use { fos ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val n = zis.read(buf)
                                if (n <= 0) break
                                extractedTotal += n
                                if (extractedTotal > MAX_EXTRACTED_BYTES) {
                                    throw IllegalStateException("Unpacked extension exceeds 120 MB limit.")
                                }
                                fos.write(buf, 0, n)
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
            if (entryCount == 0) {
                throw IllegalStateException("Package is not a valid CRX or ZIP extension archive.")
            }

            // Support zips wrapped in a single top-level directory
            val manifestFile = File(tempDir, "manifest.json").takeIf { it.isFile }
                ?: tempDir.listFiles()?.firstOrNull { it.isDirectory && File(it, "manifest.json").isFile }?.let { sub ->
                    val nestedRoot = sub
                    val promoted = File(extensionsRoot(ctx), ".prom_$extId")
                    if (promoted.exists()) promoted.deleteRecursively()
                    nestedRoot.renameTo(promoted)
                    tempDir.deleteRecursively()
                    promoted.renameTo(tempDir)
                    File(tempDir, "manifest.json")
                }
                ?: throw IllegalStateException("No manifest.json found inside extension package.")

            val manifestText = manifestFile.readText(Charsets.UTF_8)
            val parsed = parseManifest(tempDir, extId, manifestText, source, storeUrl)

            if (targetDir.exists()) targetDir.deleteRecursively()
            if (!tempDir.renameTo(targetDir)) {
                tempDir.copyRecursively(targetDir, overwrite = true)
                tempDir.deleteRecursively()
            }
            upsert(ctx, parsed)
            return parsed
        } catch (t: Throwable) {
            tempDir.deleteRecursively()
            throw t
        }
    }

    private fun stripCrxHeader(bytes: ByteArray): ByteArray {
        // Already a ZIP ("PK\x03\x04")
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
            return bytes
        }
        // CRX magic "Cr24"
        if (bytes.size >= 16 &&
            bytes[0] == 'C'.code.toByte() &&
            bytes[1] == 'r'.code.toByte() &&
            bytes[2] == '2'.code.toByte() &&
            bytes[3] == '4'.code.toByte()
        ) {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val version = bb.getInt(4)
            val zipStart = when (version) {
                2 -> {
                    val pubLen = bb.getInt(8)
                    val sigLen = bb.getInt(12)
                    16 + pubLen + sigLen
                }
                3 -> {
                    val headerLen = bb.getInt(8)
                    12 + headerLen
                }
                else -> throw IllegalStateException("Unsupported CRX version: $version")
            }
            if (zipStart <= 0 || zipStart >= bytes.size) {
                throw IllegalStateException("Corrupted CRX header.")
            }
            return bytes.copyOfRange(zipStart, bytes.size)
        }
        // Fallback: search for PK\x03\x04 signature in headerless payloads
        for (i in 0 until minOf(bytes.size - 4, 4096)) {
            if (bytes[i] == 0x50.toByte() && bytes[i + 1] == 0x4B.toByte() && bytes[i + 2] == 0x03.toByte() && bytes[i + 3] == 0x04.toByte()) {
                return bytes.copyOfRange(i, bytes.size)
            }
        }
        throw IllegalStateException("Invalid CRX/ZIP file format.")
    }

    private fun resolveLocalized(extDir: File, raw: String, defaultLocale: String): String {
        val m = Regex("^__MSG_([^_].*?)__$").find(raw.trim()) ?: return raw
        val key = m.groupValues[1]
        val candidates = listOfNotNull(defaultLocale.takeIf { it.isNotBlank() }, "en", "en_US", "en_GB") +
            (File(extDir, "_locales").list()?.toList() ?: emptyList())
        for (loc in candidates.distinct()) {
            val msgFile = File(extDir, "_locales/$loc/messages.json")
            if (!msgFile.isFile) continue
            runCatching {
                val json = JSONObject(msgFile.readText(Charsets.UTF_8))
                val entry = json.optJSONObject(key)
                    ?: json.keys().asSequence().firstOrNull { it.equals(key, true) }?.let { json.optJSONObject(it) }
                val msg = entry?.optString("message").orEmpty()
                if (msg.isNotBlank()) return msg
            }
        }
        return raw
    }

    private fun parseManifest(
        extDir: File,
        extId: String,
        manifestText: String,
        source: String,
        storeUrl: String
    ): ChromeExtension {
        val json = JSONObject(manifestText)
        val defaultLocale = json.optString("default_locale")
        val mv = json.optInt("manifest_version", 3)
        val name = resolveLocalized(extDir, json.optString("name").ifBlank { extId }, defaultLocale)
        val version = json.optString("version").ifBlank { "1.0" }
        val desc = resolveLocalized(extDir, json.optString("description"), defaultLocale)

        // Pick highest resolution PNG/WebP/JPG icon
        var iconPath = ""
        json.optJSONObject("icons")?.let { icons ->
            val best = icons.keys().asSequence()
                .mapNotNull { k -> k.toIntOrNull()?.let { sz -> sz to icons.optString(k) } }
                .filter { (_, p) -> p.isNotBlank() && !p.endsWith(".svg", true) }
                .maxByOrNull { (sz, _) -> sz }
            iconPath = best?.second?.trimStart('/').orEmpty()
        }

        // Action / browser_action / page_action popup
        val actionObj = json.optJSONObject("action")
            ?: json.optJSONObject("browser_action")
            ?: json.optJSONObject("page_action")
        val popupPath = actionObj?.optString("default_popup")?.trimStart('/').orEmpty()
        if (iconPath.isBlank()) {
            val actIcon = actionObj?.opt("default_icon")
            if (actIcon is String) iconPath = actIcon.trimStart('/')
            else if (actIcon is JSONObject) {
                iconPath = actIcon.keys().asSequence()
                    .mapNotNull { k -> k.toIntOrNull()?.let { sz -> sz to actIcon.optString(k) } }
                    .maxByOrNull { (sz, _) -> sz }?.second?.trimStart('/').orEmpty()
            }
        }

        // Options page (MV2 & MV3)
        val optionsPath = json.optString("options_page").ifBlank {
            json.optJSONObject("options_ui")?.optString("page").orEmpty()
        }.trimStart('/')

        // Background script / service worker
        var bgScript = ""
        var bgModule = false
        json.optJSONObject("background")?.let { bg ->
            val sw = bg.optString("service_worker")
            if (sw.isNotBlank()) {
                bgScript = sw.trimStart('/')
                bgModule = bg.optString("type").equals("module", true)
            } else {
                val scripts = bg.optJSONArray("scripts")
                if (scripts != null && scripts.length() > 0) {
                    bgScript = scripts.optString(0).trimStart('/')
                }
            }
        }

        val perms = jsonArrayToList(json.optJSONArray("permissions"))
        val hostPerms = jsonArrayToList(json.optJSONArray("host_permissions"))

        val contentScripts = mutableListOf<ExtensionContentScript>()
        json.optJSONArray("content_scripts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val cs = arr.optJSONObject(i) ?: continue
                contentScripts.add(
                    ExtensionContentScript(
                        matches = jsonArrayToList(cs.optJSONArray("matches")),
                        excludeMatches = jsonArrayToList(cs.optJSONArray("exclude_matches")),
                        jsFiles = jsonArrayToList(cs.optJSONArray("js")).map { it.trimStart('/') },
                        cssFiles = jsonArrayToList(cs.optJSONArray("css")).map { it.trimStart('/') },
                        runAt = cs.optString("run_at").ifBlank { "document_idle" },
                        allFrames = cs.optBoolean("all_frames", false)
                    )
                )
            }
        }

        return ChromeExtension(
            id = extId,
            name = name,
            version = version,
            description = desc,
            manifestVersion = mv,
            enabled = true,
            pinned = false,
            source = source,
            storeUrl = storeUrl,
            iconPath = iconPath,
            popupPath = popupPath,
            optionsPath = optionsPath,
            backgroundScript = bgScript,
            backgroundIsModule = bgModule,
            permissions = perms,
            hostPermissions = hostPerms,
            contentScripts = contentScripts
        )
    }

    private fun jsonArrayToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }

    private fun toJson(e: ChromeExtension): JSONObject = JSONObject().apply {
        put("id", e.id)
        put("name", e.name)
        put("version", e.version)
        put("description", e.description)
        put("manifestVersion", e.manifestVersion)
        put("enabled", e.enabled)
        put("pinned", e.pinned)
        put("source", e.source)
        put("storeUrl", e.storeUrl)
        put("iconPath", e.iconPath)
        put("popupPath", e.popupPath)
        put("optionsPath", e.optionsPath)
        put("backgroundScript", e.backgroundScript)
        put("backgroundIsModule", e.backgroundIsModule)
        put("permissions", JSONArray(e.permissions))
        put("hostPermissions", JSONArray(e.hostPermissions))
        put("installedAtMs", e.installedAtMs)
        val csArr = JSONArray()
        e.contentScripts.forEach { cs ->
            csArr.put(JSONObject().apply {
                put("matches", JSONArray(cs.matches))
                put("excludeMatches", JSONArray(cs.excludeMatches))
                put("jsFiles", JSONArray(cs.jsFiles))
                put("cssFiles", JSONArray(cs.cssFiles))
                put("runAt", cs.runAt)
                put("allFrames", cs.allFrames)
            })
        }
        put("contentScripts", csArr)
    }

    private fun fromJson(o: JSONObject): ChromeExtension {
        val csList = mutableListOf<ExtensionContentScript>()
        o.optJSONArray("contentScripts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val cs = arr.optJSONObject(i) ?: continue
                csList.add(
                    ExtensionContentScript(
                        matches = jsonArrayToList(cs.optJSONArray("matches")),
                        excludeMatches = jsonArrayToList(cs.optJSONArray("excludeMatches")),
                        jsFiles = jsonArrayToList(cs.optJSONArray("jsFiles")),
                        cssFiles = jsonArrayToList(cs.optJSONArray("cssFiles")),
                        runAt = cs.optString("runAt").ifBlank { "document_idle" },
                        allFrames = cs.optBoolean("allFrames", false)
                    )
                )
            }
        }
        return ChromeExtension(
            id = o.optString("id"),
            name = o.optString("name"),
            version = o.optString("version"),
            description = o.optString("description"),
            manifestVersion = o.optInt("manifestVersion", 3),
            enabled = o.optBoolean("enabled", true),
            pinned = o.optBoolean("pinned", false),
            source = o.optString("source", "local"),
            storeUrl = o.optString("storeUrl"),
            iconPath = o.optString("iconPath"),
            popupPath = o.optString("popupPath"),
            optionsPath = o.optString("optionsPath"),
            backgroundScript = o.optString("backgroundScript"),
            backgroundIsModule = o.optBoolean("backgroundIsModule", false),
            permissions = jsonArrayToList(o.optJSONArray("permissions")),
            hostPermissions = jsonArrayToList(o.optJSONArray("hostPermissions")),
            contentScripts = csList,
            installedAtMs = o.optLong("installedAtMs", System.currentTimeMillis())
        )
    }
}
