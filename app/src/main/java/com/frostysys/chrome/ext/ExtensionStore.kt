package com.frostysys.chrome.ext

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.frostysys.chrome.model.ChromeExtension
import com.frostysys.chrome.model.ExtensionContentScript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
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
 * Multi-store WebExtension installer, CRX2/CRX3 & Firefox XPI/ZIP unpacker, and manifest parser.
 * Supports:
 *  - Chrome Web Store (.crx)
 *  - Firefox Add-ons / AMO (.xpi)
 *  - Microsoft Edge Add-ons (.crx)
 *  - Opera Add-ons (.crx / .zip)
 *  - Direct .crx / .xpi / .zip URLs and local SAF packages
 *
 * Strictly extracts JS/CSS/HTML/JSON/image assets into app-private filesDir/extensions/<id>/
 * with Zip-Slip path traversal protection. Never loads external executable .dex/.so code.
 */
object ExtensionStore {
    private const val PREFS = "cos_extensions_store"
    private const val KEY_LIST = "installed_extensions_v1"
    private const val STORAGE_PREFIX = "ext_storage_"
    private const val MAX_EXTRACTED_BYTES = 120L * 1024L * 1024L
    private const val MAX_DOWNLOAD_BYTES = 60L * 1024L * 1024L
    private const val MAX_ARCHIVE_ENTRIES = 4000

    const val CWS_HOME_URL = "https://chromewebstore.google.com/"
    const val AMO_HOME_URL = "https://addons.mozilla.org/en-US/firefox/extensions/"
    const val EDGE_HOME_URL = "https://microsoftedge.microsoft.com/addons/Microsoft-Edge-Extensions-Home"
    const val OPERA_HOME_URL = "https://addons.opera.com/en/extensions/"

    private const val DESKTOP_CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    private const val DESKTOP_OPERA_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 OPR/116.0.0.0"
    private const val DESKTOP_FIREFOX_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:134.0) Gecko/20100101 Firefox/134.0"

    private val EXT_ID_REGEX = Regex("^[a-p]{32}$")
    private val CWS_DETAIL_REGEX = Regex(
        "chrome(?:webstore\\.google\\.com|\\.google\\.com/webstore)/detail/(?:[^/?#]+/)?([a-p]{32})",
        RegexOption.IGNORE_CASE
    )
    private val AMO_DETAIL_REGEX = Regex(
        "addons\\.mozilla\\.org/(?:[a-z]{2}(?:-[a-z]{2})?/)?(?:firefox|android)/addon/([^/?#]+)",
        RegexOption.IGNORE_CASE
    )
    private val EDGE_DETAIL_REGEX = Regex(
        "microsoftedge\\.microsoft\\.com/addons/detail/(?:[^/?#]+/)?([a-z]{32})",
        RegexOption.IGNORE_CASE
    )
    private val OPERA_DETAIL_REGEX = Regex(
        "addons\\.opera\\.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?extensions/details/([^/?#]+)",
        RegexOption.IGNORE_CASE
    )

    data class StorePageInfo(
        val source: String, // "cws" | "amo" | "edge" | "opera"
        val idOrSlug: String,
        val storeLabel: String,
        val canonicalUrl: String
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun extensionsRoot(ctx: Context): File = File(ctx.filesDir, "extensions").apply { mkdirs() }

    fun extensionDir(ctx: Context, id: String): File = File(extensionsRoot(ctx), sanitizeId(id))

    /**
     * Resolves a relative path inside an extension directory with strict canonical containment.
     * Rejects null bytes, backslashes, parent traversal (`..`), absolute paths, and symlinks
     * escaping the extension root.
     */
    fun resolveSafeExtensionFile(ctx: Context, extId: String, relPath: String): File? {
        if (relPath.isBlank() || relPath.contains('\u0000')) return null
        val cleaned = relPath.replace('\\', '/').trimStart('/')
        if (cleaned.isBlank() || cleaned.contains("..") || cleaned.startsWith("/")) return null
        val root = extensionDir(ctx, extId)
        val rootCanonical = runCatching { root.canonicalPath + File.separator }.getOrNull() ?: return null
        val candidate = File(root, cleaned)
        val candidateCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        if (!candidateCanonical.startsWith(rootCanonical)) return null
        return candidate
    }

    private fun warPatternMatches(patternRaw: String, relPathRaw: String): Boolean {
        val pattern = patternRaw.replace('\\', '/').trimStart('/').lowercase(Locale.US)
        val relPath = relPathRaw.replace('\\', '/').trimStart('/').lowercase(Locale.US)
        if (pattern.isBlank() || relPath.isBlank()) return false
        if (pattern == relPath) return true
        val regex = Regex("^" + pattern.split("*").joinToString(".*") { Regex.escape(it) } + "$")
        return regex.matches(relPath)
    }

    /**
     * Enforces manifest.json `web_accessible_resources` (both MV2 string arrays and MV3 object arrays)
     * before serving extension assets to untrusted web origins.
     */
    fun isWebAccessibleResource(ctx: Context, extId: String, relPath: String): Boolean {
        val cleaned = relPath.replace('\\', '/').trimStart('/')
        if (cleaned.isBlank() || cleaned.contains("..") || cleaned.contains('\u0000')) return false
        val manifestFile = resolveSafeExtensionFile(ctx, extId, "manifest.json") ?: return false
        if (!manifestFile.isFile) return false
        return runCatching {
            val manifest = JSONObject(manifestFile.readText(Charsets.UTF_8))
            val war = manifest.optJSONArray("web_accessible_resources") ?: return@runCatching false
            for (i in 0 until war.length()) {
                val entry = war.opt(i)
                when (entry) {
                    is String -> if (warPatternMatches(entry, cleaned)) return@runCatching true
                    is JSONObject -> {
                        val resArr = entry.optJSONArray("resources") ?: continue
                        for (j in 0 until resArr.length()) {
                            if (warPatternMatches(resArr.optString(j), cleaned)) return@runCatching true
                        }
                    }
                }
            }
            false
        }.getOrDefault(false)
    }

    /** Loads `_locales/<lang>/messages.json` for runtime `chrome.i18n.getMessage()` substitution. */
    fun loadMessagesJson(ctx: Context, extId: String): JSONObject {
        val extDir = extensionDir(ctx, extId)
        val manifestDefault = runCatching {
            val mf = resolveSafeExtensionFile(ctx, extId, "manifest.json")
            if (mf != null && mf.isFile) JSONObject(mf.readText(Charsets.UTF_8)).optString("default_locale") else ""
        }.getOrDefault("")
        val deviceLang = Locale.getDefault().let { "${it.language}_${it.country}" }
        val deviceShort = Locale.getDefault().language
        val candidates = listOfNotNull(
            deviceLang.takeIf { it.isNotBlank() && it != "_" },
            deviceShort.takeIf { it.isNotBlank() },
            manifestDefault.takeIf { it.isNotBlank() },
            "en",
            "en_US",
            "en_GB"
        ) + (File(extDir, "_locales").list()?.toList() ?: emptyList())
        for (loc in candidates.distinct()) {
            val msgFile = resolveSafeExtensionFile(ctx, extId, "_locales/$loc/messages.json") ?: continue
            if (!msgFile.isFile || msgFile.length() > 2L * 1024L * 1024L) continue
            val parsed = runCatching { JSONObject(msgFile.readText(Charsets.UTF_8)) }.getOrNull()
            if (parsed != null) return parsed
        }
        return JSONObject()
    }

    private fun sanitizeId(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9_-]"), "_").replace(Regex("_+"), "_").trim('_').take(48)
            .ifBlank { "ext_${UUID.randomUUID().toString().take(8)}" }

    fun sourceLabel(source: String): String = when (source.lowercase(Locale.US)) {
        "cws" -> "Chrome Web Store"
        "amo" -> "Firefox Add-ons"
        "edge" -> "Edge Add-ons"
        "opera" -> "Opera Add-ons"
        "direct" -> "Direct package"
        else -> "Local package"
    }

    fun isUpdatableSource(source: String): Boolean =
        source.lowercase(Locale.US) in setOf("cws", "amo", "edge", "opera")

    fun isStoreHost(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val low = url.lowercase(Locale.US)
        return low.contains("chromewebstore.google.com") ||
            low.contains("chrome.google.com/webstore") ||
            low.contains("addons.mozilla.org") ||
            low.contains("microsoftedge.microsoft.com/addons") ||
            low.contains("addons.opera.com")
    }

    /** Detects supported extension detail pages across Chrome, Firefox, Edge, and Opera stores. */
    fun detectStorePage(url: String?): StorePageInfo? {
        if (url.isNullOrBlank()) return null
        CWS_DETAIL_REGEX.find(url)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)?.let { id ->
            return StorePageInfo("cws", id, "Chrome Web Store", "https://chromewebstore.google.com/detail/$id")
        }
        AMO_DETAIL_REGEX.find(url)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { slug ->
            return StorePageInfo("amo", slug, "Firefox Add-ons", "https://addons.mozilla.org/en-US/firefox/addon/$slug/")
        }
        EDGE_DETAIL_REGEX.find(url)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)?.let { id ->
            return StorePageInfo("edge", id, "Edge Add-ons", "https://microsoftedge.microsoft.com/addons/detail/$id")
        }
        OPERA_DETAIL_REGEX.find(url)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { slug ->
            return StorePageInfo("opera", slug, "Opera Add-ons", "https://addons.opera.com/en/extensions/details/$slug/")
        }
        return null
    }

    /** True for direct downloadable .crx / .xpi package URLs across the web. */
    fun isDirectExtensionDownloadUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val low = url.lowercase(Locale.US)
        val path = low.substringBefore('?').substringBefore('#')
        return path.endsWith(".crx") ||
            path.endsWith(".xpi") ||
            low.contains("clients2.google.com/service/update2/crx") ||
            low.contains("addons.mozilla.org/firefox/downloads/") ||
            low.contains("edge.microsoft.com/extensionwebstorebase/v1/crx") ||
            low.contains("addons.opera.com/extensions/download/")
    }

    /** Extract a 32-char Chrome Web Store ID from a store URL or raw ID. */
    fun extractExtensionId(input: String): String? {
        val trimmed = input.trim()
        if (EXT_ID_REGEX.matches(trimmed.lowercase(Locale.US))) return trimmed.lowercase(Locale.US)
        CWS_DETAIL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it.lowercase(Locale.US) }
        val rawMatch = Regex("([a-p]{32})", RegexOption.IGNORE_CASE).find(trimmed)
        if (rawMatch != null && (
                trimmed.contains("chrome", ignoreCase = true) ||
                    trimmed.contains("clients2.google.com", ignoreCase = true) ||
                    trimmed.contains("id%3D", ignoreCase = true) ||
                    trimmed.contains("id=", ignoreCase = true)
                )
        ) {
            return rawMatch.groupValues[1].lowercase(Locale.US)
        }
        return null
    }

    fun extractFirefoxSlug(input: String): String? {
        val trimmed = input.trim()
        AMO_DETAIL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return it }
        if (trimmed.startsWith("amo:", ignoreCase = true)) {
            return trimmed.substringAfter(":").trim().takeIf { it.isNotBlank() }
        }
        return null
    }

    /**
     * Resolves a Firefox Add-ons (AMO) extension or theme URL/slug to its direct signed `.xpi` download URL
     * using the AMO v5 API (with `latest.xpi` fallback) for native GeckoView installation.
     */
    suspend fun resolveAmoXpiUrl(urlOrSlug: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = urlOrSlug.trim()
            if (trimmed.startsWith("http", ignoreCase = true) &&
                trimmed.substringBefore('?').substringBefore('#').endsWith(".xpi", ignoreCase = true)
            ) {
                return@runCatching trimmed
            }
            val slug = extractFirefoxSlug(trimmed)
                ?: trimmed.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/').trim()
            if (slug.isBlank()) {
                throw IllegalArgumentException("Could not find a valid Firefox Add-ons slug or URL.")
            }
            val encodedSlug = Uri.encode(slug)
            val apiUrl = runCatching {
                val apiReq = Request.Builder()
                    .url("https://addons.mozilla.org/api/v5/addons/addon/$encodedSlug/")
                    .header("User-Agent", DESKTOP_FIREFOX_UA)
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(apiReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@runCatching null
                    val json = JSONObject(body)
                    val cv = json.optJSONObject("current_version")
                    cv?.optJSONObject("file")?.optString("url")?.takeIf { it.startsWith("http") }
                        ?: cv?.optJSONArray("files")?.let { files ->
                            (0 until files.length())
                                .mapNotNull { i -> files.optJSONObject(i)?.optString("url")?.takeIf { it.startsWith("http") } }
                                .firstOrNull()
                        }
                }
            }.getOrNull()
            apiUrl ?: "https://addons.mozilla.org/firefox/downloads/latest/$encodedSlug/latest.xpi"
        }
    }

    fun isChromeWebStoreDetailUrl(url: String): Boolean = CWS_DETAIL_REGEX.containsMatchIn(url)

    fun buildCrxDownloadUrl(
        extId: String,
        prod: String = "chromiumcrx",
        os: String = "win",
        arch: String = "x64",
        prodVersion: String = "134.0.6998.89"
    ): String =
        "https://clients2.google.com/service/update2/crx?response=redirect&os=$os&arch=$arch&os_arch=x86_64&nacl_arch=x86-64&prod=$prod&prodchannel=&prodversion=$prodVersion&lang=en-US&acceptformat=crx2,crx3&x=id%3D${extId}%26installsource%3Dondemand%26uc"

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
        val safeId = sanitizeId(id)
        saveAll(ctx, list(ctx).filterNot { it.id == id || sanitizeId(it.id) == safeId })
        runCatching { extensionDir(ctx, id).deleteRecursively() }
        val ed = prefs(ctx).edit()
        listOf("local", "sync", "session").forEach { area ->
            ed.remove("${STORAGE_PREFIX}${area}_$safeId")
            ed.remove("${STORAGE_PREFIX}${area}_$id")
        }
        ed.apply()
    }

    fun hasAdblockExtension(ctx: Context): Boolean {
        return list(ctx).any { ext ->
            ext.enabled && (
                ext.name.contains("ublock", true) ||
                    ext.name.contains("adguard", true) ||
                    ext.name.contains("adblock", true) ||
                    ext.name.contains("ad block", true) ||
                    ext.name.contains("ghostery", true) ||
                    ext.id.contains("ublock", true) ||
                    ext.id.contains("adguard", true) ||
                    ext.dnrRulePaths.isNotEmpty()
                )
        }
    }

    fun hasSponsorBlockExtension(ctx: Context): Boolean {
        return list(ctx).any { ext ->
            ext.enabled && (
                ext.name.contains("sponsorblock", true) ||
                    ext.name.contains("sponsor block", true) ||
                    ext.id.contains("sponsorblock", true)
                )
        }
    }

    /** Check whether a store page's extension is already installed. */
    fun findInstalledForStore(ctx: Context, info: StorePageInfo): ChromeExtension? {
        val expectedId = when (info.source) {
            "amo" -> sanitizeId("amo_${info.idOrSlug}")
            "edge" -> sanitizeId("edge_${info.idOrSlug}")
            "opera" -> sanitizeId("opera_${info.idOrSlug}")
            else -> sanitizeId(info.idOrSlug)
        }
        return list(ctx).firstOrNull {
            it.id.equals(expectedId, true) ||
                (info.canonicalUrl.isNotBlank() && it.storeUrl.equals(info.canonicalUrl, true)) ||
                (info.source == "cws" && it.id.equals(info.idOrSlug, true))
        }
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
        val file = resolveSafeExtensionFile(ctx, ext.id, ext.iconPath) ?: return null
        if (!file.isFile) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    // ── Smart multi-store installer ─────────────────────────────────────────────────────────
    suspend fun installFromAnyStore(
        ctx: Context,
        input: String,
        onStatus: ((String) -> Unit)? = null
    ): Result<ChromeExtension> = withContext(Dispatchers.IO) {
        val trimmed = input.trim()
        val page = detectStorePage(trimmed)
        when {
            page?.source == "amo" -> installFromFirefoxAddons(ctx, page.idOrSlug, onStatus)
            page?.source == "edge" -> installFromEdgeAddons(ctx, page.idOrSlug, onStatus)
            page?.source == "opera" -> installFromOperaAddons(ctx, page.idOrSlug, onStatus)
            page?.source == "cws" -> installFromChromeWebStore(ctx, page.idOrSlug, onStatus)
            trimmed.startsWith("amo:", ignoreCase = true) -> installFromFirefoxAddons(ctx, trimmed, onStatus)
            isDirectExtensionDownloadUrl(trimmed) -> installFromDirectUrl(ctx, trimmed, onStatus)
            extractExtensionId(trimmed) != null -> installFromChromeWebStore(ctx, trimmed, onStatus)
            else -> Result.failure(
                IllegalArgumentException("Paste a Chrome Web Store, Firefox Add-ons, Edge Add-ons, or Opera Add-ons URL, or a direct .crx/.xpi link.")
            )
        }
    }

    suspend fun updateExtension(
        ctx: Context,
        ext: ChromeExtension,
        onStatus: ((String) -> Unit)? = null
    ): Result<ChromeExtension> = when (ext.source.lowercase(Locale.US)) {
        "amo" -> installFromFirefoxAddons(ctx, ext.storeUrl.ifBlank { ext.id.removePrefix("amo_") }, onStatus)
        "edge" -> installFromEdgeAddons(ctx, ext.storeUrl.ifBlank { ext.id.removePrefix("edge_") }, onStatus)
        "opera" -> installFromOperaAddons(ctx, ext.storeUrl.ifBlank { ext.id.removePrefix("opera_") }, onStatus)
        else -> installFromChromeWebStore(ctx, ext.storeUrl.ifBlank { ext.id }, onStatus)
    }

    // ── Install from Chrome Web Store (.crx) ────────────────────────────────────────────────
    suspend fun installFromChromeWebStore(
        ctx: Context,
        urlOrId: String,
        onStatus: ((String) -> Unit)? = null
    ): Result<ChromeExtension> = withContext(Dispatchers.IO) {
        runCatching {
            val extId = extractExtensionId(urlOrId)
                ?: throw IllegalArgumentException("Could not find a valid 32-letter Chrome Web Store extension ID.")
            onStatus?.invoke("Downloading CRX package from Chrome Web Store…")
            val candidateUrls = listOf(
                buildCrxDownloadUrl(extId, "chromiumcrx", "win", "x64", "134.0.6998.89"),
                buildCrxDownloadUrl(extId, "chromecrx", "win", "x64", "134.0.6998.89"),
                buildCrxDownloadUrl(extId, "chromiumcrx", "linux", "x64", "131.0.6778.204"),
                buildCrxDownloadUrl(extId, "chromecrx", "win", "x64", "131.0.6778.204")
            )
            val bytes = downloadFirstValidPackage(candidateUrls, DESKTOP_CHROME_UA, "Chrome Web Store")
            onStatus?.invoke("Unpacking extension manifest & scripts…")
            val storeUrl = "https://chromewebstore.google.com/detail/$extId"
            installFromBytes(ctx, bytes, forcedId = extId, source = "cws", storeUrl = storeUrl)
        }
    }

    // ── Install from Firefox Add-ons / AMO (.xpi) ───────────────────────────────────────────
    suspend fun installFromFirefoxAddons(
        ctx: Context,
        urlOrSlug: String,
        onStatus: ((String) -> Unit)? = null
    ): Result<ChromeExtension> = withContext(Dispatchers.IO) {
        runCatching {
            val slug = extractFirefoxSlug(urlOrSlug) ?: urlOrSlug.trim().trim('/')
            if (slug.isBlank()) {
                throw IllegalArgumentException("Could not find a valid Firefox Add-ons slug or URL.")
            }
            val encodedSlug = Uri.encode(slug)
            onStatus?.invoke("Looking up Firefox Add-on ($slug)…")

            val candidateXpiUrls = mutableListOf<String>()
            var apiName: String? = null
            var apiSummary: String? = null
            // Query AMO public REST API v5 first to get exact signed current_version XPI URL
            runCatching {
                val apiReq = Request.Builder()
                    .url("https://addons.mozilla.org/api/v5/addons/addon/$encodedSlug/")
                    .header("User-Agent", DESKTOP_FIREFOX_UA)
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(apiReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            val json = JSONObject(body)
                            apiName = json.optJSONObject("name")?.let { n ->
                                n.optString("en-US").ifBlank {
                                    n.keys().asSequence().firstOrNull()?.let { k -> n.optString(k) }.orEmpty()
                                }
                            }?.takeIf { it.isNotBlank() }
                            apiSummary = json.optJSONObject("summary")?.let { s ->
                                s.optString("en-US").ifBlank {
                                    s.keys().asSequence().firstOrNull()?.let { k -> s.optString(k) }.orEmpty()
                                }
                            }?.takeIf { it.isNotBlank() }
                            val cv = json.optJSONObject("current_version")
                            cv?.optJSONObject("file")?.optString("url")?.takeIf { it.startsWith("http") }?.let {
                                candidateXpiUrls.add(it)
                            }
                            cv?.optJSONArray("files")?.let { files ->
                                for (i in 0 until files.length()) {
                                    files.optJSONObject(i)?.optString("url")?.takeIf { it.startsWith("http") }?.let {
                                        if (it !in candidateXpiUrls) candidateXpiUrls.add(it)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // Reliable Mozilla latest.xpi redirect fallback
            candidateXpiUrls.add("https://addons.mozilla.org/firefox/downloads/latest/$encodedSlug/latest.xpi")

            onStatus?.invoke("Downloading Firefox .xpi package…")
            val bytes = downloadFirstValidPackage(candidateXpiUrls, DESKTOP_FIREFOX_UA, "Firefox Add-ons")
            onStatus?.invoke("Unpacking XPI manifest & scripts…")
            val canonicalUrl = "https://addons.mozilla.org/en-US/firefox/addon/$slug/"
            val installed = installFromBytes(
                ctx = ctx,
                rawBytes = bytes,
                forcedId = "amo_$slug",
                source = "amo",
                storeUrl = canonicalUrl
            )
            // Backfill localized name/description from AMO metadata if manifest used unresolved __MSG_*__
            val finalExt = installed.copy(
                name = if (installed.name.startsWith("__MSG_") && !apiName.isNullOrBlank()) apiName else installed.name,
                description = if ((installed.description.isBlank() || installed.description.startsWith("__MSG_")) && !apiSummary.isNullOrBlank()) {
                    apiSummary
                } else installed.description
            )
            if (finalExt != installed) upsert(ctx, finalExt)
            finalExt
        }
    }

    // ── Install from Microsoft Edge Add-ons (.crx) ──────────────────────────────────────────
    suspend fun installFromEdgeAddons(
        ctx: Context,
        urlOrId: String,
        onStatus: ((String) -> Unit)? = null
    ): Result<ChromeExtension> = withContext(Dispatchers.IO) {
        runCatching {
            val extId = EDGE_DETAIL_REGEX.find(urlOrId.trim())?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
                ?: urlOrId.trim().lowercase(Locale.US).takeIf { Regex("^[a-z]{32}$").matches(it) }
                ?: throw IllegalArgumentException("Could not find a valid 32-letter Microsoft Edge extension ID.")
            onStatus?.invoke("Downloading CRX from Microsoft Edge Add-ons…")
            val crxUrl = "https://edge.microsoft.com/extensionwebstorebase/v1/crx?response=redirect&x=id%3D${extId}%26installsource%3Dondemand%26uc"
            val bytes = downloadFirstValidPackage(listOf(crxUrl), DESKTOP_CHROME_UA, "Edge Add-ons")
            onStatus?.invoke("Unpacking Edge extension…")
            installFromBytes(
                ctx = ctx,
                rawBytes = bytes,
                forcedId = "edge_$extId",
                source = "edge",
                storeUrl = "https://microsoftedge.microsoft.com/addons/detail/$extId"
            )
        }
    }

    // ── Install from Opera Add-ons (.crx / .nex / .zip) ─────────────────────────────────────
    suspend fun installFromOperaAddons(
        ctx: Context,
        urlOrSlug: String,
        onStatus: ((String) -> Unit)? = null
    ): Result<ChromeExtension> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = urlOrSlug.trim()
            val slug = OPERA_DETAIL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.trim()?.trim('/')
                ?: trimmed.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/').trim()
            if (slug.isBlank()) throw IllegalArgumentException("Could not find a valid Opera Add-ons slug.")
            val encodedSlug = Uri.encode(slug)
            val detailUrl = if (OPERA_DETAIL_REGEX.containsMatchIn(trimmed)) {
                trimmed.substringBefore('#')
            } else {
                "https://addons.opera.com/en/extensions/details/$encodedSlug/"
            }
            onStatus?.invoke("Looking up Opera Add-on ($slug)…")
            val candidateUrls = mutableListOf(
                "https://addons.opera.com/extensions/download/$encodedSlug/",
                "https://addons.opera.com/extensions/download/$encodedSlug/?format=crx",
                "https://addons.opera.com/en/extensions/download/$encodedSlug/"
            )
            // Scrape details page HTML for direct signed CDN / download link fallback
            runCatching {
                val pageReq = Request.Builder()
                    .url(detailUrl)
                    .header("User-Agent", DESKTOP_OPERA_UA)
                    .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                httpClient.newCall(pageReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val html = resp.body?.string().orEmpty()
                        val dlMatches = Regex(
                            """(?:href|data-url|data-install-url)=["']([^"']*(?:/extensions/download/[^"']+|\.(?:crx|nex|zip)(?:\?[^"']*)?))["']""",
                            RegexOption.IGNORE_CASE
                        ).findAll(html)
                        for (m in dlMatches) {
                            val raw = m.groupValues[1].replace("&amp;", "&").trim()
                            val abs = when {
                                raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw
                                raw.startsWith("//") -> "https:$raw"
                                raw.startsWith("/") -> "https://addons.opera.com$raw"
                                else -> "https://addons.opera.com/en/extensions/details/$encodedSlug/$raw"
                            }
                            if (abs !in candidateUrls) candidateUrls.add(0, abs)
                        }
                    }
                }
            }
            onStatus?.invoke("Downloading package from Opera Add-ons…")
            val bytes = downloadFirstValidPackage(
                urls = candidateUrls,
                userAgent = DESKTOP_OPERA_UA,
                storeName = "Opera Add-ons",
                referer = detailUrl
            )
            onStatus?.invoke("Unpacking Opera extension…")
            installFromBytes(
                ctx = ctx,
                rawBytes = bytes,
                forcedId = "opera_$slug",
                source = "opera",
                storeUrl = "https://addons.opera.com/en/extensions/details/$slug/"
            )
        }
    }

    // ── Install from any direct .crx / .xpi / .zip URL ──────────────────────────────────────
    suspend fun installFromDirectUrl(
        ctx: Context,
        url: String,
        onStatus: ((String) -> Unit)? = null
    ): Result<ChromeExtension> = withContext(Dispatchers.IO) {
        runCatching {
            val low = url.lowercase(Locale.US)
            if (low.contains("clients2.google.com/service/update2/crx")) {
                extractExtensionId(url)?.let { id ->
                    return@runCatching installFromChromeWebStore(ctx, id, onStatus).getOrThrow()
                }
            }
            val ua = if (low.contains("mozilla") || low.endsWith(".xpi")) DESKTOP_FIREFOX_UA else DESKTOP_CHROME_UA
            val source = if (low.contains("mozilla") || low.endsWith(".xpi")) "amo" else "direct"
            onStatus?.invoke("Downloading extension package…")
            val bytes = downloadFirstValidPackage(listOf(url), ua, "Extension server")
            onStatus?.invoke("Unpacking extension manifest & scripts…")
            installFromBytes(ctx, bytes, forcedId = null, source = source, storeUrl = url)
        }
    }

    private fun downloadFirstValidPackage(
        urls: List<String>,
        userAgent: String,
        storeName: String,
        referer: String = ""
    ): ByteArray {
        var lastErr = "$storeName did not return a valid extension package."
        for (url in urls) {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/x-chrome-extension,application/x-xpinstall,application/zip,application/octet-stream,*/*")
                .header("Accept-Language", "en-US,en;q=0.9")
            if (referer.isNotBlank()) reqBuilder.header("Referer", referer)
            val req = reqBuilder.build()
            val attempt = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 204) {
                        throw IllegalStateException("$storeName returned 204 (no package available for this ID).")
                    }
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("$storeName returned HTTP ${resp.code}.")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty download response from $storeName.")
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
                        throw IllegalStateException("Downloaded package is too small or blocked by $storeName.")
                    }
                    // Sanity check: must be CRX ("Cr24") or ZIP/XPI ("PK\x03\x04")
                    val isZip = arr[0] == 0x50.toByte() && arr[1] == 0x4B.toByte()
                    val isCrx = arr[0] == 'C'.code.toByte() && arr[1] == 'r'.code.toByte() && arr[2] == '2'.code.toByte() && arr[3] == '4'.code.toByte()
                    if (!isZip && !isCrx) {
                        throw IllegalStateException("$storeName returned an unexpected file (not CRX/XPI/ZIP).")
                    }
                    arr
                }
            }
            attempt.onSuccess { return it }
            attempt.onFailure { lastErr = it.message ?: lastErr }
        }
        throw IllegalStateException(lastErr)
    }

    // ── Install local .crx / .xpi / .zip via SAF Uri ────────────────────────────────────────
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

    /** Strips CRX2/CRX3 header if present (XPI & ZIP pass straight through), unpacks safely, parses manifest.json. */
    private fun installFromBytes(
        ctx: Context,
        rawBytes: ByteArray,
        forcedId: String?,
        source: String,
        storeUrl: String
    ): ChromeExtension {
        val zipBytes = stripCrxHeader(rawBytes)
        val tempId = sanitizeId(forcedId ?: "tmp_${UUID.randomUUID().toString().replace("-", "").take(12)}")
        val tempDir = File(extensionsRoot(ctx), ".tmp_$tempId").apply {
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
                    if (entryCount > MAX_ARCHIVE_ENTRIES) {
                        throw IllegalStateException("Extension archive exceeds maximum entry limit ($MAX_ARCHIVE_ENTRIES files).")
                    }
                    val rawName = entry.name.replace('\\', '/').trimStart('/')
                    if (rawName.isBlank() || rawName.contains("..") || rawName.contains('\u0000')) {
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
                throw IllegalStateException("Package is not a valid CRX, XPI, or ZIP extension archive.")
            }

            // Support zips wrapped in a single top-level directory
            val manifestFile = File(tempDir, "manifest.json").takeIf { it.isFile }
                ?: tempDir.listFiles()?.firstOrNull { it.isDirectory && File(it, "manifest.json").isFile }?.let { sub ->
                    val promoted = File(extensionsRoot(ctx), ".prom_$tempId")
                    if (promoted.exists()) promoted.deleteRecursively()
                    sub.renameTo(promoted)
                    tempDir.deleteRecursively()
                    promoted.renameTo(tempDir)
                    File(tempDir, "manifest.json")
                }
                ?: throw IllegalStateException("No manifest.json found inside extension package.")

            val manifestText = manifestFile.readText(Charsets.UTF_8)
            val manifestJson = JSONObject(manifestText)
            val geckoId = manifestJson.optJSONObject("browser_specific_settings")
                ?.optJSONObject("gecko")?.optString("id").orEmpty()
                .ifBlank {
                    manifestJson.optJSONObject("applications")
                        ?.optJSONObject("gecko")?.optString("id").orEmpty()
                }
            val finalId = sanitizeId(
                forcedId
                    ?: geckoId.takeIf { it.isNotBlank() }?.let { "amo_$it" }
                    ?: "local_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            )
            val effectiveSource = if (source == "local" && geckoId.isNotBlank()) "amo" else source
            val parsed = parseManifest(tempDir, finalId, manifestJson, effectiveSource, storeUrl)

            val targetDir = extensionDir(ctx, finalId)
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
        // Already a ZIP / XPI ("PK\x03\x04")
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
            val zipStartLong: Long = when (version) {
                2 -> {
                    val pubLen = bb.getInt(8).toLong() and 0xFFFFFFFFL
                    val sigLen = bb.getInt(12).toLong() and 0xFFFFFFFFL
                    if (pubLen > MAX_DOWNLOAD_BYTES || sigLen > MAX_DOWNLOAD_BYTES) {
                        throw IllegalStateException("Corrupted CRX2 header lengths.")
                    }
                    16L + pubLen + sigLen
                }
                3 -> {
                    val headerLen = bb.getInt(8).toLong() and 0xFFFFFFFFL
                    if (headerLen > MAX_DOWNLOAD_BYTES) {
                        throw IllegalStateException("Corrupted CRX3 header length.")
                    }
                    12L + headerLen
                }
                else -> throw IllegalStateException("Unsupported CRX version: $version")
            }
            if (zipStartLong <= 0L || zipStartLong >= bytes.size.toLong()) {
                throw IllegalStateException("Corrupted CRX header.")
            }
            return bytes.copyOfRange(zipStartLong.toInt(), bytes.size)
        }
        // Fallback: search for PK\x03\x04 signature in headerless payloads
        for (i in 0 until minOf(bytes.size - 4, 4096)) {
            if (bytes[i] == 0x50.toByte() && bytes[i + 1] == 0x4B.toByte() && bytes[i + 2] == 0x03.toByte() && bytes[i + 3] == 0x04.toByte()) {
                return bytes.copyOfRange(i, bytes.size)
            }
        }
        throw IllegalStateException("Invalid CRX/XPI/ZIP file format.")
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
        json: JSONObject,
        source: String,
        storeUrl: String
    ): ChromeExtension {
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

        // Action / browser_action / page_action popup (MV2 & MV3 & Firefox)
        val actionObj = json.optJSONObject("action")
            ?: json.optJSONObject("browser_action")
            ?: json.optJSONObject("page_action")
        val popupPath = actionObj?.optString("default_popup")?.trimStart('/').orEmpty()
        if (iconPath.isBlank()) {
            val actIcon = actionObj?.opt("default_icon")
            if (actIcon is String && !actIcon.endsWith(".svg", true)) {
                iconPath = actIcon.trimStart('/')
            } else if (actIcon is JSONObject) {
                iconPath = actIcon.keys().asSequence()
                    .mapNotNull { k -> k.toIntOrNull()?.let { sz -> sz to actIcon.optString(k) } }
                    .filter { (_, p) -> p.isNotBlank() && !p.endsWith(".svg", true) }
                    .maxByOrNull { (sz, _) -> sz }?.second?.trimStart('/').orEmpty()
            }
        }

        // Options page (MV2 & MV3 & Firefox)
        val optionsPath = json.optString("options_page").ifBlank {
            json.optJSONObject("options_ui")?.optString("page").orEmpty()
        }.trimStart('/')

        // Background script(s) / page / service worker (MV2, MV3, Firefox)
        var bgScript = ""
        val bgScripts = mutableListOf<String>()
        var bgPage = ""
        var bgModule = false
        json.optJSONObject("background")?.let { bg ->
            val page = bg.optString("page")
            if (page.isNotBlank()) {
                bgPage = page.trimStart('/')
            }
            val sw = bg.optString("service_worker")
            if (sw.isNotBlank()) {
                val cleaned = sw.trimStart('/')
                bgScript = cleaned
                bgScripts.add(cleaned)
                bgModule = bg.optString("type").equals("module", true)
            } else {
                val scripts = bg.optJSONArray("scripts")
                if (scripts != null) {
                    for (i in 0 until scripts.length()) {
                        scripts.optString(i).trim().trimStart('/').takeIf { it.isNotBlank() }?.let { bgScripts.add(it) }
                    }
                    bgScript = bgScripts.firstOrNull().orEmpty()
                }
            }
        }

        // MV3 declarative_net_request static rulesets (uBlock Origin Lite, AdGuard MV3, etc.)
        val dnrRulePaths = mutableListOf<String>()
        json.optJSONObject("declarative_net_request")?.optJSONArray("rule_resources")?.let { rr ->
            for (i in 0 until rr.length()) {
                val entry = rr.optJSONObject(i) ?: continue
                if (entry.optBoolean("enabled", true)) {
                    entry.optString("path").trimStart('/').takeIf { it.isNotBlank() }?.let { dnrRulePaths.add(it) }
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
                        allFrames = cs.optBoolean("all_frames", false),
                        world = cs.optString("world").ifBlank { "ISOLATED" }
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
            backgroundScripts = bgScripts,
            backgroundPage = bgPage,
            backgroundIsModule = bgModule,
            dnrRulePaths = dnrRulePaths,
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
        put("backgroundScripts", JSONArray(e.backgroundScripts))
        put("backgroundPage", e.backgroundPage)
        put("backgroundIsModule", e.backgroundIsModule)
        put("dnrRulePaths", JSONArray(e.dnrRulePaths))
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
                put("world", cs.world)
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
                        allFrames = cs.optBoolean("allFrames", false),
                        world = cs.optString("world").ifBlank { "ISOLATED" }
                    )
                )
            }
        }
        val bgSingle = o.optString("backgroundScript")
        val bgList = jsonArrayToList(o.optJSONArray("backgroundScripts")).ifEmpty {
            if (bgSingle.isNotBlank()) listOf(bgSingle) else emptyList()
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
            backgroundScript = bgSingle.ifBlank { bgList.firstOrNull().orEmpty() },
            backgroundScripts = bgList,
            backgroundPage = o.optString("backgroundPage"),
            backgroundIsModule = o.optBoolean("backgroundIsModule", false),
            dnrRulePaths = jsonArrayToList(o.optJSONArray("dnrRulePaths")),
            permissions = jsonArrayToList(o.optJSONArray("permissions")),
            hostPermissions = jsonArrayToList(o.optJSONArray("hostPermissions")),
            contentScripts = csList,
            installedAtMs = o.optLong("installedAtMs", System.currentTimeMillis())
        )
    }

    /**
     * Auto-injects `browser_specific_settings.gecko.id` into an unpacked Chrome extension's
     * `manifest.json` when missing so GeckoView can identify/load unpacked packages cleanly.
     */
    fun ensureGeckoIdInManifest(ctx: Context, extId: String): String? {
        val manifestFile = resolveSafeExtensionFile(ctx, extId, "manifest.json") ?: return null
        if (!manifestFile.isFile) return null
        return runCatching {
            val manifest = JSONObject(manifestFile.readText(Charsets.UTF_8))
            val bss = manifest.optJSONObject("browser_specific_settings") ?: JSONObject().also {
                manifest.put("browser_specific_settings", it)
            }
            val gecko = bss.optJSONObject("gecko") ?: JSONObject().also {
                bss.put("gecko", it)
            }
            val existing = gecko.optString("id").trim()
            if (existing.isNotBlank()) return@runCatching existing
            val syntheticId = "${sanitizeId(extId).take(32)}@chromeonsteroids.local"
            gecko.put("id", syntheticId)
            manifestFile.writeText(manifest.toString(2), Charsets.UTF_8)
            syntheticId
        }.getOrNull()
    }

    /**
     * Registers inline JS/CSS content scripts from a Chrome MV2/MV3 extension into the
     * GeckoView `cos_agent` WebExtension bridge so incompatible Chrome extensions still run
     * their page scripts/styles natively in GeckoView.
     */
    fun registerFallbackContentScriptsForGecko(ctx: Context, ext: com.frostysys.chrome.model.ChromeExtension): Int {
        var count = 0
        ext.contentScripts.forEach { cs ->
            val matchesArr = JSONArray(cs.matches)
            val jsText = cs.jsFiles.mapNotNull { rel ->
                resolveSafeExtensionFile(ctx, ext.id, rel)?.takeIf { it.isFile && it.length() < 512_000L }
                    ?.let { f -> runCatching { f.readText(Charsets.UTF_8) }.getOrNull() }
            }.joinToString("\n;\n")
            val cssText = cs.cssFiles.mapNotNull { rel ->
                resolveSafeExtensionFile(ctx, ext.id, rel)?.takeIf { it.isFile && it.length() < 256_000L }
                    ?.let { f -> runCatching { f.readText(Charsets.UTF_8) }.getOrNull() }
            }.joinToString("\n")
            if (jsText.isNotBlank() || cssText.isNotBlank()) {
                val spec = JSONObject()
                    .put("id", "${ext.id}_$count")
                    .put("matches", matchesArr)
                    .put("js", jsText)
                    .put("css", cssText)
                com.frostysys.chrome.engine.BrowserEngineManager.registerDynamicContentScript(ctx, spec)
                count++
            }
        }
        return count
    }
}
