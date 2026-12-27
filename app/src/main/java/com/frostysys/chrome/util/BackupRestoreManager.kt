package com.frostysys.chrome.util

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import com.frostysys.BuildConfig
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.BookmarkItem
import com.frostysys.chrome.model.HistoryItem
import com.frostysys.chrome.model.ShortcutItem
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupOptions(
    val includeBookmarks: Boolean = true,
    val includeSiteDataAndCookies: Boolean = true,
    val includeHistory: Boolean = true,
    val includeFavorites: Boolean = true,
    val includePerSiteConfigs: Boolean = true,
    val includeGeneralSettings: Boolean = true
)

data class BackupInspection(
    val formatVersion: Int,
    val sourceVersion: String,
    val sourceEdition: String,
    val exportedAt: String,
    val bookmarksCount: Int,
    val cookiesHostsCount: Int,
    val historyCount: Int,
    val favoritesCount: Int,
    val hasPerSiteConfigs: Boolean,
    val forcedWebViewHostsCount: Int,
    val hasGeneralSettings: Boolean,
    val rawJson: JSONObject
)

data class BackupImportSummary(
    val bookmarksImported: Int = 0,
    val cookieHostsImported: Int = 0,
    val historyImported: Int = 0,
    val favoritesImported: Int = 0,
    val perSiteConfigsImported: Int = 0,
    val generalSettingsImported: Int = 0,
    val preservedForcedWebViewInWebViewEdition: Int = 0
)

/**
 * Cross-edition `.data` Backup & Restore manager.
 * Works identically between GeckoView+WebView (`com.frostysys.chromeonsteroids`)
 * and WebView-only (`com.frostysys.chromeonsteroids2`).
 */
object BackupRestoreManager {
    private const val FORMAT_ID = "chrome_on_steroids_backup"
    private const val FORMAT_VERSION = 1

    fun suggestedFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val ed = if (BuildConfig.HAS_GECKOVIEW) "gecko" else "webview"
        return "ChromeOnSteroids-$ed-$stamp.data"
    }

    fun collectKnownSiteOrigins(ctx: Context): Set<String> {
        val hosts = mutableSetOf<String>()
        hosts.addAll(ChromePrefs.getKnownSiteHosts(ctx))
        runCatching {
            ChromeStore.loadBookmarks(ctx).forEach {
                val h = ChromePrefs.normalizeHost(it.url)
                if (h.contains(".")) hosts.add(h)
            }
        }
        runCatching {
            ChromeStore.loadHistory(ctx).forEach {
                val h = ChromePrefs.normalizeHost(it.url)
                if (h.contains(".")) hosts.add(h)
            }
        }
        runCatching {
            ChromeStore.loadShortcuts(ctx).forEach {
                val h = ChromePrefs.normalizeHost(it.url)
                if (h.contains(".")) hosts.add(h)
            }
        }
        return hosts
    }

    fun exportToUri(ctx: Context, uri: Uri, options: BackupOptions): Result<Int> = runCatching {
        val root = JSONObject().apply {
            put("format", FORMAT_ID)
            put("format_version", FORMAT_VERSION)
            put("app_version", BuildConfig.VERSION_NAME)
            put("app_version_code", BuildConfig.VERSION_CODE)
            put("package_name", ctx.packageName)
            put("source_edition", if (BuildConfig.HAS_GECKOVIEW) "gecko" else "webview")
            put("exported_at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date()))
        }

        var totalItems = 0

        if (options.includeBookmarks) {
            val arr = JSONArray()
            ChromeStore.loadBookmarks(ctx).forEach { b ->
                arr.put(JSONObject().apply {
                    put("id", b.id)
                    put("title", b.title)
                    put("url", b.url)
                    put("folder", b.folder)
                    put("createdAtMs", b.createdAtMs)
                })
                totalItems++
            }
            root.put("bookmarks", arr)
        }

        if (options.includeHistory) {
            val arr = JSONArray()
            ChromeStore.loadHistory(ctx).forEach { h ->
                arr.put(JSONObject().apply {
                    put("id", h.id)
                    put("title", h.title)
                    put("url", h.url)
                    put("visitedAtMs", h.visitedAtMs)
                })
                totalItems++
            }
            root.put("history", arr)
        }

        if (options.includeFavorites) {
            val arr = JSONArray()
            ChromeStore.loadShortcuts(ctx).forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("url", s.url)
                })
                totalItems++
            }
            root.put("favorites", arr)
        }

        if (options.includeSiteDataAndCookies) {
            val cookiesObj = JSONObject()
            val cm = runCatching { CookieManager.getInstance() }.getOrNull()
            val origins = collectKnownSiteOrigins(ctx)
            origins.forEach { host ->
                val url = "https://$host"
                val cookie = runCatching { cm?.getCookie(url) }.getOrNull()
                if (!cookie.isNullOrBlank()) {
                    cookiesObj.put(host, cookie)
                    totalItems++
                }
            }
            val siteDataObj = JSONObject().apply {
                put("known_hosts", JSONArray(origins.sorted()))
                put("cookies", cookiesObj)
            }
            root.put("site_data", siteDataObj)
        }

        if (options.includePerSiteConfigs) {
            val perSite = ChromePrefs.exportPerSiteConfigsJson(ctx)
            root.put("per_site_configs", perSite)
            totalItems += (perSite.optJSONArray("force_webview_hosts")?.length() ?: 0)
            totalItems += (perSite.optJSONObject("site_perms")?.length() ?: 0)
        }

        if (options.includeGeneralSettings) {
            root.put("general_settings", ChromePrefs.exportGeneralSettingsJson(ctx))
            totalItems++
        }

        val stream = ctx.contentResolver.openOutputStream(uri)
            ?: error("Could not open destination .data file for writing.")
        stream.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            out.flush()
        }
        totalItems
    }

    fun inspectBackup(ctx: Context, uri: Uri): Result<BackupInspection> = runCatching {
        val stream = ctx.contentResolver.openInputStream(uri)
            ?: error("Could not open selected .data file.")
        val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val json = JSONObject(raw)
        val format = json.optString("format", "")
        if (format != FORMAT_ID) {
            error("This file is not a valid Chrome on Steroids .data backup.")
        }
        val perSite = json.optJSONObject("per_site_configs")
        val cookies = json.optJSONObject("site_data")?.optJSONObject("cookies")
        BackupInspection(
            formatVersion = json.optInt("format_version", 1),
            sourceVersion = json.optString("app_version", "unknown"),
            sourceEdition = json.optString("source_edition", "unknown"),
            exportedAt = json.optString("exported_at", ""),
            bookmarksCount = json.optJSONArray("bookmarks")?.length() ?: 0,
            cookiesHostsCount = cookies?.length() ?: 0,
            historyCount = json.optJSONArray("history")?.length() ?: 0,
            favoritesCount = json.optJSONArray("favorites")?.length() ?: 0,
            hasPerSiteConfigs = perSite != null,
            forcedWebViewHostsCount = perSite?.optJSONArray("force_webview_hosts")?.length() ?: 0,
            hasGeneralSettings = json.optJSONObject("general_settings") != null,
            rawJson = json
        )
    }

    fun importFromJson(ctx: Context, root: JSONObject, options: BackupOptions): BackupImportSummary {
        var bookmarksImported = 0
        var cookieHostsImported = 0
        var historyImported = 0
        var favoritesImported = 0
        var perSiteImported = 0
        var settingsImported = 0
        var preservedForcedWv = 0

        if (options.includeBookmarks) {
            root.optJSONArray("bookmarks")?.let { arr ->
                val existing = ChromeStore.loadBookmarks(ctx)
                val seenUrls = existing.map { it.url.lowercase(Locale.US) }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url", "").trim()
                    if (url.isEmpty() || !seenUrls.add(url.lowercase(Locale.US))) continue
                    existing.add(
                        BookmarkItem(
                            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            title = o.optString("title", url),
                            url = url,
                            folder = o.optString("folder", "Mobile bookmarks"),
                            createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                        )
                    )
                    bookmarksImported++
                }
                ChromeStore.saveBookmarks(ctx, existing)
            }
        }

        if (options.includeHistory) {
            root.optJSONArray("history")?.let { arr ->
                val existing = ChromeStore.loadHistory(ctx)
                val seen = existing.map { "${it.url}|${it.visitedAtMs}" }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url", "").trim()
                    val ts = o.optLong("visitedAtMs", 0L)
                    if (url.isEmpty() || !seen.add("$url|$ts")) continue
                    existing.add(
                        HistoryItem(
                            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            title = o.optString("title", url),
                            url = url,
                            visitedAtMs = ts
                        )
                    )
                    historyImported++
                }
                existing.sortByDescending { it.visitedAtMs }
                ChromeStore.saveHistory(ctx, existing.take(500))
            }
        }

        if (options.includeFavorites) {
            root.optJSONArray("favorites")?.let { arr ->
                val existing = ChromeStore.loadShortcuts(ctx)
                val seenUrls = existing.map { it.url.lowercase(Locale.US) }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url", "").trim()
                    if (url.isEmpty() || !seenUrls.add(url.lowercase(Locale.US))) continue
                    existing.add(
                        ShortcutItem(
                            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            title = o.optString("title", url),
                            url = url
                        )
                    )
                    favoritesImported++
                }
                ChromeStore.saveShortcuts(ctx, existing)
            }
        }

        if (options.includeSiteDataAndCookies) {
            root.optJSONObject("site_data")?.let { sd ->
                sd.optJSONArray("known_hosts")?.let { hosts ->
                    for (i in 0 until hosts.length()) {
                        val h = hosts.optString(i)
                        if (h.isNotBlank()) ChromePrefs.recordKnownSiteHost(ctx, h)
                    }
                }
                sd.optJSONObject("cookies")?.let { cookies ->
                    val cm = runCatching { CookieManager.getInstance() }.getOrNull()
                    if (cm != null) {
                        cookies.keys().forEach { host ->
                            val rawCookieStr = cookies.optString(host, "")
                            if (rawCookieStr.isNotBlank()) {
                                val targetUrl = "https://$host"
                                rawCookieStr.split(";").forEach { part ->
                                    val c = part.trim()
                                    if (c.isNotEmpty()) {
                                        runCatching { cm.setCookie(targetUrl, c) }
                                    }
                                }
                                cookieHostsImported++
                            }
                        }
                        runCatching { cm.flush() }
                    }
                }
            }
        }

        if (options.includePerSiteConfigs) {
            root.optJSONObject("per_site_configs")?.let { psc ->
                perSiteImported = ChromePrefs.importPerSiteConfigsJson(ctx, psc)
                if (!BuildConfig.HAS_GECKOVIEW) {
                    preservedForcedWv = psc.optJSONArray("force_webview_hosts")?.length() ?: 0
                }
            }
        }

        if (options.includeGeneralSettings) {
            root.optJSONObject("general_settings")?.let { gs ->
                settingsImported = ChromePrefs.importGeneralSettingsJson(ctx, gs)
            }
        }

        return BackupImportSummary(
            bookmarksImported = bookmarksImported,
            cookieHostsImported = cookieHostsImported,
            historyImported = historyImported,
            favoritesImported = favoritesImported,
            perSiteConfigsImported = perSiteImported,
            generalSettingsImported = settingsImported,
            preservedForcedWebViewInWebViewEdition = preservedForcedWv
        )
    }
}
