package com.frostysys.chrome.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.frostysys.chrome.model.SearchEngine

object ChromePrefs {
    private const val PREFS_NAME = "chrome_on_steroids_prefs"

    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"

    const val ADDRESS_BAR_TOP = "top"
    const val ADDRESS_BAR_BOTTOM = "bottom"

    const val SHORTCUT_AUTO = "auto"
    const val SHORTCUT_SHARE = "share"
    const val SHORTCUT_VOICE = "voice"
    const val SHORTCUT_TRANSLATE = "translate"
    const val SHORTCUT_BOOKMARK = "bookmark"
    const val SHORTCUT_LISTEN = "listen"

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Basics
    fun getSearchEngine(ctx: Context): SearchEngine =
        SearchEngine.fromId(p(ctx).getString("search_engine", SearchEngine.GOOGLE.id))
    fun setSearchEngine(ctx: Context, engine: SearchEngine) =
        p(ctx).edit().putString("search_engine", engine.id).apply()

    fun getBrowserEngine(ctx: Context): String {
        val stored = p(ctx).getString("browser_engine", null)
        return when (stored) {
            "gecko", "webview" -> stored
            else -> "gecko" // Defaults to GeckoView whenever available on device/build
        }
    }
    fun setBrowserEngine(ctx: Context, engineId: String) =
        p(ctx).edit().putString("browser_engine", if (engineId == "webview") "webview" else "gecko").apply()

    // Appearance
    fun getThemeMode(ctx: Context): String = p(ctx).getString("theme_mode", THEME_DARK) ?: THEME_DARK
    fun setThemeMode(ctx: Context, mode: String) {
        p(ctx).edit().putString("theme_mode", mode).apply()
        applyThemeMode(ctx)
    }
    fun applyThemeMode(ctx: Context) {
        val delegateMode = when (getThemeMode(ctx)) {
            THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(delegateMode)
    }

    fun getAddressBarPosition(ctx: Context): String = p(ctx).getString("address_bar_pos", ADDRESS_BAR_TOP) ?: ADDRESS_BAR_TOP
    fun setAddressBarPosition(ctx: Context, pos: String) = p(ctx).edit().putString("address_bar_pos", pos).apply()

    fun isAddressBarShortcutEnabled(ctx: Context): Boolean = p(ctx).getBoolean("address_shortcut_enabled", true)
    fun setAddressBarShortcutEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("address_shortcut_enabled", enabled).apply()

    fun getAddressBarShortcut(ctx: Context): String = p(ctx).getString("address_shortcut", SHORTCUT_AUTO) ?: SHORTCUT_AUTO
    fun setAddressBarShortcut(ctx: Context, shortcut: String) = p(ctx).edit().putString("address_shortcut", shortcut).apply()

    fun isBottomToolbarEnabled(ctx: Context): Boolean = p(ctx).getBoolean("bottom_toolbar_enabled", true)
    fun setBottomToolbarEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("bottom_toolbar_enabled", enabled).apply()

    fun isShowSteroidsInToolbar(ctx: Context): Boolean = p(ctx).getBoolean("show_steroids_toolbar", true)
    fun setShowSteroidsInToolbar(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("show_steroids_toolbar", enabled).apply()

    fun isHomepageEnabled(ctx: Context): Boolean = p(ctx).getBoolean("homepage_enabled", true)
    fun setHomepageEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("homepage_enabled", enabled).apply()

    fun getHomepageUrl(ctx: Context): String = p(ctx).getString("homepage_url", "chrome://newtab") ?: "chrome://newtab"
    fun setHomepageUrl(ctx: Context, url: String) = p(ctx).edit().putString("homepage_url", url.trim().ifBlank { "chrome://newtab" }).apply()

    // Top Bar & Bottom Bar Custom Slots (top-left defaults to Home; bottom slot 1 defaults to Downloads)
    fun getTopBarHomeSlot(ctx: Context): String =
        p(ctx).getString("top_bar_home_slot", "home") ?: "home"
    fun setTopBarHomeSlot(ctx: Context, actionId: String) {
        p(ctx).edit().putString("top_bar_home_slot", actionId).apply()
    }

    fun isShowTopBarTabsButton(ctx: Context): Boolean = p(ctx).getBoolean("top_bar_tabs_visible", false)
    fun setShowTopBarTabsButton(ctx: Context, visible: Boolean) {
        val ed = p(ctx).edit().putBoolean("top_bar_tabs_visible", visible)
        if (visible && getTopBarTabsSlot(ctx) == "none") {
            ed.putString("top_bar_tabs_slot", "tabs")
        }
        ed.apply()
    }

    fun getTopBarTabsSlot(ctx: Context): String {
        val fallback = if (p(ctx).getBoolean("top_bar_tabs_visible", false)) "tabs" else "none"
        return p(ctx).getString("top_bar_tabs_slot", fallback) ?: fallback
    }
    fun setTopBarTabsSlot(ctx: Context, actionId: String) {
        p(ctx).edit()
            .putString("top_bar_tabs_slot", actionId)
            .putBoolean("top_bar_tabs_visible", actionId == "tabs")
            .apply()
    }

    fun getTopBarShareSlot(ctx: Context): String {
        // Migrate legacy address_bar_shortcut seamlessly if custom slot wasn't explicitly set yet
        if (p(ctx).contains("top_bar_share_slot")) {
            return p(ctx).getString("top_bar_share_slot", "share") ?: "share"
        }
        return when (getAddressBarShortcut(ctx)) {
            SHORTCUT_VOICE -> "voice_search"
            SHORTCUT_TRANSLATE -> "translate"
            SHORTCUT_BOOKMARK -> "bookmark"
            else -> "share"
        }
    }
    fun setTopBarShareSlot(ctx: Context, actionId: String) {
        p(ctx).edit().putString("top_bar_share_slot", actionId).apply()
    }

    fun getBottomBarSlot1(ctx: Context): String =
        p(ctx).getString("bottom_bar_slot_1", "downloads") ?: "downloads"
    fun setBottomBarSlot1(ctx: Context, actionId: String) {
        p(ctx).edit().putString("bottom_bar_slot_1", actionId).apply()
    }

    fun getBottomBarSlot2(ctx: Context): String =
        p(ctx).getString("bottom_bar_slot_2", "ask_steroids") ?: "ask_steroids"
    fun setBottomBarSlot2(ctx: Context, actionId: String) {
        p(ctx).edit().putString("bottom_bar_slot_2", actionId).apply()
    }

    fun getBottomBarSlot3(ctx: Context): String =
        p(ctx).getString("bottom_bar_slot_3", "new_tab") ?: "new_tab"
    fun setBottomBarSlot3(ctx: Context, actionId: String) {
        p(ctx).edit().putString("bottom_bar_slot_3", actionId).apply()
    }

    fun getBottomBarSlot4(ctx: Context): String =
        p(ctx).getString("bottom_bar_slot_4", "tabs") ?: "tabs"
    fun setBottomBarSlot4(ctx: Context, actionId: String) {
        p(ctx).edit().putString("bottom_bar_slot_4", actionId).apply()
    }

    // NTP Customisation
    fun isShowShortcuts(ctx: Context): Boolean = p(ctx).getBoolean("ntp_shortcuts", true)
    fun setShowShortcuts(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("ntp_shortcuts", enabled).apply()

    fun isShowSearchEngineLogo(ctx: Context): Boolean = p(ctx).getBoolean("ntp_show_search_logo", true)
    fun setShowSearchEngineLogo(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("ntp_show_search_logo", enabled).apply()

    // First-time Setup Wizard
    fun isSetupCompleted(ctx: Context): Boolean = p(ctx).getBoolean("setup_completed_v2", false)
    fun setSetupCompleted(ctx: Context, completed: Boolean) = p(ctx).edit().putBoolean("setup_completed_v2", completed).apply()

    // Global AI toggle ("Do you want AI slop?")
    fun isAiEnabled(ctx: Context): Boolean = p(ctx).getBoolean("ai_features_enabled", true)
    fun setAiEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("ai_features_enabled", enabled).apply()

    // Voice Agent Trigger (Volume button long-press / double-press)
    fun isVolumeTriggerEnabled(ctx: Context): Boolean = p(ctx).getBoolean("voice_volume_trigger", true)
    fun setVolumeTriggerEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("voice_volume_trigger", enabled).apply()

    // Logo Picker & App Name
    fun getSelectedLogoStyle(ctx: Context): String = p(ctx).getString("selected_logo_style", "serum") ?: "serum"
    fun setSelectedLogoStyle(ctx: Context, style: String) = p(ctx).edit().putString("selected_logo_style", style).apply()

    fun getAppNameMode(ctx: Context): String = p(ctx).getString("app_name_mode", "chrome_on_steroids") ?: "chrome_on_steroids"
    fun setAppNameMode(ctx: Context, mode: String) = p(ctx).edit().putString("app_name_mode", mode).apply()

    fun getCustomLogoPath(ctx: Context): String = p(ctx).getString("custom_logo_path", "") ?: ""
    fun setCustomLogoPath(ctx: Context, path: String) = p(ctx).edit().putString("custom_logo_path", path).apply()

    // Per-Origin Website Permissions ("camera", "mic", "location"): returns null if not decided yet
    fun getSitePermission(ctx: Context, origin: String, permission: String): Boolean? {
        val key = "site_perm_${normalizeOrigin(origin)}_$permission"
        return if (p(ctx).contains(key)) p(ctx).getBoolean(key, false) else null
    }

    fun setSitePermission(ctx: Context, origin: String, permission: String, allowed: Boolean) {
        val key = "site_perm_${normalizeOrigin(origin)}_$permission"
        p(ctx).edit().putBoolean(key, allowed).apply()
    }

    fun clearSitePermissions(ctx: Context, origin: String) {
        val prefix = "site_perm_${normalizeOrigin(origin)}_"
        val ed = p(ctx).edit()
        p(ctx).all.keys.filter { it.startsWith(prefix) }.forEach { ed.remove(it) }
        ed.apply()
    }

    private fun normalizeOrigin(raw: String): String {
        val host = runCatching { android.net.Uri.parse(raw).host }.getOrNull()
        return (host ?: raw).lowercase().replace(Regex("[^a-z0-9._-]"), "_")
    }

    // Privacy & Security
    fun isThirdPartyCookiesEnabled(ctx: Context): Boolean = p(ctx).getBoolean("third_party_cookies", true)
    fun setThirdPartyCookiesEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("third_party_cookies", enabled).apply()

    fun isDoNotTrackEnabled(ctx: Context): Boolean = p(ctx).getBoolean("do_not_track", true)
    fun setDoNotTrackEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("do_not_track", enabled).apply()

    fun isPreloadPagesEnabled(ctx: Context): Boolean = p(ctx).getBoolean("preload_pages", true)
    fun setPreloadPagesEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("preload_pages", enabled).apply()

    fun isLockIncognitoEnabled(ctx: Context): Boolean = p(ctx).getBoolean("lock_incognito", false)
    fun setLockIncognitoEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("lock_incognito", enabled).apply()

    fun getSafeBrowsingMode(ctx: Context): String = p(ctx).getString("safe_browsing", "Enhanced protection") ?: "Enhanced protection"
    fun setSafeBrowsingMode(ctx: Context, mode: String) = p(ctx).edit().putString("safe_browsing", mode).apply()

    fun isPasswordBreachWarningEnabled(ctx: Context): Boolean = p(ctx).getBoolean("pw_breach_warn", true)
    fun setPasswordBreachWarningEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("pw_breach_warn", enabled).apply()

    fun isHttpsFirstEnabled(ctx: Context): Boolean = p(ctx).getBoolean("https_first", true)
    fun setHttpsFirstEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("https_first", enabled).apply()

    fun getSecureDnsMode(ctx: Context): String = p(ctx).getString("secure_dns", "Automatic") ?: "Automatic"
    fun setSecureDnsMode(ctx: Context, mode: String) = p(ctx).edit().putString("secure_dns", mode).apply()

    fun getCustomDnsUrl(ctx: Context): String = p(ctx).getString("custom_dns_url", "") ?: ""
    fun setCustomDnsUrl(ctx: Context, url: String) = p(ctx).edit().putString("custom_dns_url", url.trim()).apply()

    fun isAdBlockEnabled(ctx: Context): Boolean = p(ctx).getBoolean("ad_block_enabled", true)
    fun setAdBlockEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("ad_block_enabled", enabled).apply()

    fun isJsEnabled(ctx: Context): Boolean = p(ctx).getBoolean("js_enabled", true)
    fun setJsEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("js_enabled", enabled).apply()

    fun isBlockPopupsEnabled(ctx: Context): Boolean = p(ctx).getBoolean("block_popups", true)
    fun setBlockPopupsEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("block_popups", enabled).apply()

    fun isDesktopSiteDefault(ctx: Context): Boolean = p(ctx).getBoolean("desktop_default", false)
    fun setDesktopSiteDefault(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("desktop_default", enabled).apply()

    fun isDarkWebsitesEnabled(ctx: Context): Boolean = p(ctx).getBoolean("dark_websites", true)
    fun setDarkWebsitesEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("dark_websites", enabled).apply()

    fun isSavePasswordsEnabled(ctx: Context): Boolean = p(ctx).getBoolean("save_passwords", true)
    fun setSavePasswordsEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("save_passwords", enabled).apply()

    // Tabs and Tab Groups
    fun getInactiveTabDays(ctx: Context): Int = p(ctx).getInt("inactive_tab_days", 21)
    fun setInactiveTabDays(ctx: Context, days: Int) = p(ctx).edit().putInt("inactive_tab_days", days).apply()

    fun isAutoOpenTabGroups(ctx: Context): Boolean = p(ctx).getBoolean("auto_open_tab_groups", false)
    fun setAutoOpenTabGroups(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("auto_open_tab_groups", enabled).apply()

    // Accessibility
    fun getDefaultZoomPercent(ctx: Context): Int = p(ctx).getInt("default_zoom_pct", 100)
    fun setDefaultZoomPercent(ctx: Context, pct: Int) = p(ctx).edit().putInt("default_zoom_pct", pct.coerceIn(50, 200)).apply()

    fun isShowZoomInMenu(ctx: Context): Boolean = p(ctx).getBoolean("show_zoom_in_menu", false)
    fun setShowZoomInMenu(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("show_zoom_in_menu", enabled).apply()

    fun isForceEnableZoom(ctx: Context): Boolean = p(ctx).getBoolean("force_enable_zoom", false)
    fun setForceEnableZoom(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("force_enable_zoom", enabled).apply()

    fun isSimplifiedViewEnabled(ctx: Context): Boolean = p(ctx).getBoolean("simplified_view", false)
    fun setSimplifiedViewEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("simplified_view", enabled).apply()

    // Steroids in Chrome Permissions
    fun isSteroidsLocationEnabled(ctx: Context): Boolean = p(ctx).getBoolean("steroids_location", false)
    fun setSteroidsLocationEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("steroids_location", enabled).apply()

    fun isSteroidsMicEnabled(ctx: Context): Boolean = p(ctx).getBoolean("steroids_mic", true)
    fun setSteroidsMicEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("steroids_mic", enabled).apply()

    fun isSteroidsShareTabDefault(ctx: Context): Boolean = p(ctx).getBoolean("steroids_share_tab", true)
    fun setSteroidsShareTabDefault(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("steroids_share_tab", enabled).apply()

    fun isSaveVoiceHistoryEnabled(ctx: Context): Boolean = p(ctx).getBoolean("save_voice_history", true)
    fun setSaveVoiceHistoryEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("save_voice_history", enabled).apply()

    fun isAutoListenAfterSpeakEnabled(ctx: Context): Boolean = p(ctx).getBoolean("voice_auto_listen_after_speak", true)
    fun setAutoListenAfterSpeakEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("voice_auto_listen_after_speak", enabled).apply()

    fun isHideVoiceCardWhenSpeaking(ctx: Context): Boolean = p(ctx).getBoolean("voice_hide_user_speech_while_speaking", false)
    fun setHideVoiceCardWhenSpeaking(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("voice_hide_user_speech_while_speaking", enabled).apply()

    fun isHideVoiceTextEntirely(ctx: Context): Boolean = p(ctx).getBoolean("voice_hide_text_entirely", false)
    fun setHideVoiceTextEntirely(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("voice_hide_text_entirely", enabled).apply()

    // Localhost OpenAI-compatible Server (.stra Web AI Bridge)
    fun isLocalAiServerEnabled(ctx: Context): Boolean = p(ctx).getBoolean("local_ai_server_enabled", false)
    fun setLocalAiServerEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("local_ai_server_enabled", enabled).apply()

    fun getLocalAiServerHost(ctx: Context): String = p(ctx).getString("local_ai_server_host", "127.0.0.1")?.trim().orEmpty().ifBlank { "127.0.0.1" }
    fun setLocalAiServerHost(ctx: Context, host: String) = p(ctx).edit().putString("local_ai_server_host", host.trim().ifBlank { "127.0.0.1" }).apply()

    fun getLocalAiServerPort(ctx: Context): Int = p(ctx).getInt("local_ai_server_port", 11435).coerceIn(1024, 65535)
    fun setLocalAiServerPort(ctx: Context, port: Int) = p(ctx).edit().putInt("local_ai_server_port", port.coerceIn(1024, 65535)).apply()

    fun getLocalAiServerKey(ctx: Context): String =
        com.frostysys.chrome.util.KeystoreCrypto.getDecryptedOrMigrate(ctx, p(ctx), "local_ai_server_key")

    fun setLocalAiServerKey(ctx: Context, key: String) {
        val ed = p(ctx).edit()
        com.frostysys.chrome.util.KeystoreCrypto.putEncrypted(ctx, ed, "local_ai_server_key", key)
        ed.apply()
    }

    fun getOrCreateLocalAiServerKey(ctx: Context): String {
        val existing = getLocalAiServerKey(ctx)
        if (existing.isNotBlank()) return existing
        val bytes = ByteArray(32)
        java.security.SecureRandom().nextBytes(bytes)
        val generated = bytes.joinToString("") { "%02x".format(it) }
        setLocalAiServerKey(ctx, generated)
        return generated
    }

    fun isLocalAiShowBrowser(ctx: Context): Boolean = p(ctx).getBoolean("local_ai_show_browser", false)
    fun setLocalAiShowBrowser(ctx: Context, show: Boolean) = p(ctx).edit().putBoolean("local_ai_show_browser", show).apply()

    // Languages & Downloads
    fun isOfferTranslate(ctx: Context): Boolean = p(ctx).getBoolean("offer_translate", true)
    fun setOfferTranslate(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("offer_translate", enabled).apply()

    fun isAskDownloadLocation(ctx: Context): Boolean = p(ctx).getBoolean("ask_download_location", false)
    fun setAskDownloadLocation(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("ask_download_location", enabled).apply()

    fun getPreferredLanguages(ctx: Context): List<String> {
        val raw = p(ctx).getString("preferred_languages", null)
        return if (raw.isNullOrBlank()) listOf("English (United States)", "English (United Kingdom)", "English")
        else raw.split("||").filter { it.isNotBlank() }
    }
    fun setPreferredLanguages(ctx: Context, list: List<String>) {
        p(ctx).edit().putString("preferred_languages", list.joinToString("||")).apply()
    }

    // Chrome Dino Game High Score
    fun getDinoHighScore(ctx: Context): Int = p(ctx).getInt("dino_high_score", 0)
    fun setDinoHighScore(ctx: Context, score: Int) {
        if (score > getDinoHighScore(ctx)) {
            p(ctx).edit().putInt("dino_high_score", score).apply()
        }
    }

    // Extensions runtime toggle
    fun isExtensionsEnabled(ctx: Context): Boolean = p(ctx).getBoolean("extensions_enabled", true)
    fun setExtensionsEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("extensions_enabled", enabled).apply()

    // Pull down at top of page to reload
    fun isPullToRefreshEnabled(ctx: Context): Boolean = p(ctx).getBoolean("pull_to_refresh_enabled", true)
    fun setPullToRefreshEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("pull_to_refresh_enabled", enabled).apply()

    // In-app Updater
    fun isAutoCheckUpdatesEnabled(ctx: Context): Boolean = p(ctx).getBoolean("auto_check_updates_on_launch", true)
    fun setAutoCheckUpdatesEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean("auto_check_updates_on_launch", enabled).apply()

    fun getDismissedUpdateTag(ctx: Context): String = p(ctx).getString("dismissed_update_tag", "") ?: ""
    fun setDismissedUpdateTag(ctx: Context, tag: String) = p(ctx).edit().putString("dismissed_update_tag", tag.trim()).apply()

    // ── v0.15: Default Browser Card, Per-Site Engine, Permissions, Themes & Backup ─────────

    fun isDefaultBrowserCardDismissed(ctx: Context): Boolean =
        p(ctx).getBoolean("default_browser_card_dismissed", false)
    fun setDefaultBrowserCardDismissed(ctx: Context, dismissed: Boolean) =
        p(ctx).edit().putBoolean("default_browser_card_dismissed", dismissed).apply()

    fun normalizeHost(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val host = runCatching {
            val uri = android.net.Uri.parse(if (trimmed.contains("://")) trimmed else "https://$trimmed")
            uri.host
        }.getOrNull() ?: trimmed.substringBefore("/").substringBefore("?").substringBefore("#")
        return host.lowercase().removePrefix("www.").trim().trimEnd('.')
    }

    // Per-site "Use Android WebView for this site" override
    fun getForcedWebViewHosts(ctx: Context): Set<String> =
        p(ctx).getStringSet("force_webview_hosts", emptySet())?.toSet() ?: emptySet()

    fun isSiteForcedWebView(ctx: Context, urlOrHost: String): Boolean {
        val h = normalizeHost(urlOrHost)
        if (h.isEmpty()) return false
        return getForcedWebViewHosts(ctx).contains(h)
    }

    fun setSiteForcedWebView(ctx: Context, urlOrHost: String, forceWebView: Boolean) {
        val h = normalizeHost(urlOrHost)
        if (h.isEmpty()) return
        val next = getForcedWebViewHosts(ctx).toMutableSet()
        if (forceWebView) next.add(h) else next.remove(h)
        p(ctx).edit().putStringSet("force_webview_hosts", next).apply()
        recordKnownSiteHost(ctx, h)
    }

    // Recorded site hosts for All Sites view
    fun recordKnownSiteHost(ctx: Context, urlOrHost: String) {
        val h = normalizeHost(urlOrHost)
        if (h.isEmpty() || !h.contains(".") || h.startsWith("localhost") || h.contains("local")) return
        val current = p(ctx).getStringSet("known_site_hosts", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (current.add(h)) {
            if (current.size > 500) {
                val trimmed = current.toList().takeLast(450).toSet()
                p(ctx).edit().putStringSet("known_site_hosts", trimmed).apply()
            } else {
                p(ctx).edit().putStringSet("known_site_hosts", current).apply()
            }
        }
    }

    fun getKnownSiteHosts(ctx: Context): Set<String> {
        val out = mutableSetOf<String>()
        out.addAll(p(ctx).getStringSet("known_site_hosts", emptySet()) ?: emptySet())
        out.addAll(getForcedWebViewHosts(ctx))
        p(ctx).all.keys.forEach { key ->
            when {
                key.startsWith("site_perm_") -> {
                    val rest = key.removePrefix("site_perm_")
                    val idx = rest.lastIndexOf('_')
                    if (idx > 0) out.add(rest.substring(0, idx).replace('_', '.'))
                }
                key.startsWith("site_zoom_") -> {
                    val h = key.removePrefix("site_zoom_").replace('_', '.')
                    if (h.isNotBlank()) out.add(h)
                }
            }
        }
        return out.filter { it.isNotBlank() && it.contains(".") }.toSet()
    }

    fun getAllSitePermissionOverridesForHost(ctx: Context, urlOrHost: String): Map<String, Boolean> {
        val prefix = "site_perm_${normalizeOrigin(urlOrHost)}_"
        val map = mutableMapOf<String, Boolean>()
        p(ctx).all.forEach { (k, v) ->
            if (k.startsWith(prefix) && v is Boolean) {
                map[k.removePrefix(prefix)] = v
            }
        }
        return map
    }

    fun getGlobalSitePermissionMode(ctx: Context, key: String): String {
        val fallback = com.frostysys.chrome.util.SitePermissionCatalog.byKey(key)?.defaultMode
            ?: com.frostysys.chrome.util.SitePermissionCatalog.MODE_ASK
        return p(ctx).getString("global_site_perm_$key", fallback) ?: fallback
    }

    fun setGlobalSitePermissionMode(ctx: Context, key: String, mode: String) {
        val normalized = when (mode.lowercase()) {
            com.frostysys.chrome.util.SitePermissionCatalog.MODE_ALLOW -> com.frostysys.chrome.util.SitePermissionCatalog.MODE_ALLOW
            com.frostysys.chrome.util.SitePermissionCatalog.MODE_BLOCK -> com.frostysys.chrome.util.SitePermissionCatalog.MODE_BLOCK
            else -> com.frostysys.chrome.util.SitePermissionCatalog.MODE_ASK
        }
        p(ctx).edit().putString("global_site_perm_$key", normalized).apply()
    }

    fun isContentSettingEnabled(ctx: Context, key: String, fallback: Boolean = true): Boolean = when (key) {
        "cookies" -> isThirdPartyCookiesEnabled(ctx)
        "javascript" -> isJsEnabled(ctx)
        "popups" -> !isBlockPopupsEnabled(ctx)
        "desktop_site" -> isDesktopSiteDefault(ctx)
        "images" -> p(ctx).getBoolean("content_images", true)
        "sound" -> p(ctx).getBoolean("content_sound", true)
        "intrusive_ads" -> !isAdBlockEnabled(ctx)
        "protected_content" -> p(ctx).getBoolean("content_protected_content", true)
        "third_party_signin" -> p(ctx).getBoolean("content_third_party_signin", true)
        "auto_verify" -> p(ctx).getBoolean("content_auto_verify", true)
        "on_device_site_data" -> p(ctx).getBoolean("content_on_device_site_data", true)
        "background_sync" -> p(ctx).getBoolean("content_background_sync", true)
        "automatic_downloads", "auto_download_default" -> p(ctx).getBoolean("content_automatic_downloads", true)
        "js_optimizer" -> p(ctx).getBoolean("content_js_optimizer", true)
        else -> p(ctx).getBoolean("content_$key", fallback)
    }

    fun setContentSettingEnabled(ctx: Context, key: String, enabled: Boolean) {
        when (key) {
            "cookies" -> setThirdPartyCookiesEnabled(ctx, enabled)
            "javascript" -> setJsEnabled(ctx, enabled)
            "popups" -> setBlockPopupsEnabled(ctx, !enabled)
            "desktop_site" -> setDesktopSiteDefault(ctx, enabled)
            "intrusive_ads" -> setAdBlockEnabled(ctx, !enabled)
            "automatic_downloads", "auto_download_default" ->
                p(ctx).edit().putBoolean("content_automatic_downloads", enabled).apply()
            else -> p(ctx).edit().putBoolean("content_$key", enabled).apply()
        }
    }

    fun isAutoRemovePermissionsEnabled(ctx: Context): Boolean =
        p(ctx).getBoolean("auto_remove_permissions", true)
    fun setAutoRemovePermissionsEnabled(ctx: Context, enabled: Boolean) =
        p(ctx).edit().putBoolean("auto_remove_permissions", enabled).apply()

    // Per-site zoom overrides
    fun getSiteZoomPercent(ctx: Context, urlOrHost: String): Int? {
        val key = "site_zoom_${normalizeOrigin(urlOrHost)}"
        return if (p(ctx).contains(key)) p(ctx).getInt(key, 100) else null
    }

    fun setSiteZoomPercent(ctx: Context, urlOrHost: String, pct: Int?) {
        val key = "site_zoom_${normalizeOrigin(urlOrHost)}"
        val ed = p(ctx).edit()
        if (pct == null) ed.remove(key) else ed.putInt(key, pct.coerceIn(50, 200))
        ed.apply()
    }

    fun getAllSiteZooms(ctx: Context): Map<String, Int> {
        val out = mutableMapOf<String, Int>()
        p(ctx).all.forEach { (k, v) ->
            if (k.startsWith("site_zoom_") && v is Int) {
                out[k.removePrefix("site_zoom_").replace('_', '.')] = v
            }
        }
        return out
    }

    fun clearAllPerSiteDataForHost(ctx: Context, urlOrHost: String) {
        val norm = normalizeHost(urlOrHost)
        val normOrig = normalizeOrigin(urlOrHost)
        val ed = p(ctx).edit()
        val permPrefix = "site_perm_${normOrig}_"
        p(ctx).all.keys.filter { it.startsWith(permPrefix) }.forEach { ed.remove(it) }
        ed.remove("site_zoom_$normOrig")
        if (norm.isNotEmpty()) {
            val forced = getForcedWebViewHosts(ctx).toMutableSet()
            if (forced.remove(norm)) ed.putStringSet("force_webview_hosts", forced)
            val known = p(ctx).getStringSet("known_site_hosts", emptySet())?.toMutableSet()
            if (known != null && known.remove(norm)) ed.putStringSet("known_site_hosts", known)
        }
        ed.apply()
    }

    // Active Firefox Theme JSON
    fun getActiveFirefoxThemeJson(ctx: Context): String? =
        p(ctx).getString("active_firefox_theme_json", null)?.takeIf { it.isNotBlank() }

    fun setActiveFirefoxThemeJson(ctx: Context, json: String?) {
        val ed = p(ctx).edit()
        if (json.isNullOrBlank()) ed.remove("active_firefox_theme_json")
        else ed.putString("active_firefox_theme_json", json)
        ed.apply()
    }

    // Backup/Restore JSON helpers
    fun exportPerSiteConfigsJson(ctx: Context): org.json.JSONObject {
        val obj = org.json.JSONObject()
        obj.put("force_webview_hosts", org.json.JSONArray(getForcedWebViewHosts(ctx).sorted()))
        obj.put("known_site_hosts", org.json.JSONArray(getKnownSiteHosts(ctx).sorted()))
        val sitePerms = org.json.JSONObject()
        val globalPerms = org.json.JSONObject()
        val siteZooms = org.json.JSONObject()
        val contentSettings = org.json.JSONObject()
        p(ctx).all.forEach { (k, v) ->
            when {
                k.startsWith("site_perm_") && v is Boolean -> sitePerms.put(k, v)
                k.startsWith("global_site_perm_") && v is String -> globalPerms.put(k, v)
                k.startsWith("site_zoom_") && v is Int -> siteZooms.put(k, v)
                k.startsWith("content_") && v is Boolean -> contentSettings.put(k, v)
            }
        }
        obj.put("site_perms", sitePerms)
        obj.put("global_perms", globalPerms)
        obj.put("site_zooms", siteZooms)
        obj.put("content_settings", contentSettings)
        obj.put("auto_remove_permissions", isAutoRemovePermissionsEnabled(ctx))
        return obj
    }

    fun importPerSiteConfigsJson(ctx: Context, obj: org.json.JSONObject): Int {
        val ed = p(ctx).edit()
        var count = 0
        obj.optJSONArray("force_webview_hosts")?.let { arr ->
            val set = getForcedWebViewHosts(ctx).toMutableSet()
            for (i in 0 until arr.length()) {
                val h = normalizeHost(arr.optString(i))
                if (h.isNotEmpty()) {
                    set.add(h)
                    count++
                }
            }
            ed.putStringSet("force_webview_hosts", set)
        }
        obj.optJSONArray("known_site_hosts")?.let { arr ->
            val set = p(ctx).getStringSet("known_site_hosts", emptySet())?.toMutableSet() ?: mutableSetOf()
            for (i in 0 until arr.length()) {
                val h = normalizeHost(arr.optString(i))
                if (h.isNotEmpty()) set.add(h)
            }
            ed.putStringSet("known_site_hosts", set)
        }
        obj.optJSONObject("site_perms")?.let { sp ->
            sp.keys().forEach { k ->
                if (k.startsWith("site_perm_")) {
                    ed.putBoolean(k, sp.optBoolean(k))
                    count++
                }
            }
        }
        obj.optJSONObject("global_perms")?.let { gp ->
            gp.keys().forEach { k ->
                if (k.startsWith("global_site_perm_")) {
                    ed.putString(k, gp.optString(k))
                    count++
                }
            }
        }
        obj.optJSONObject("site_zooms")?.let { sz ->
            sz.keys().forEach { k ->
                if (k.startsWith("site_zoom_")) {
                    ed.putInt(k, sz.optInt(k, 100).coerceIn(50, 200))
                    count++
                }
            }
        }
        obj.optJSONObject("content_settings")?.let { cs ->
            cs.keys().forEach { k ->
                if (k.startsWith("content_")) {
                    ed.putBoolean(k, cs.optBoolean(k))
                    count++
                }
            }
        }
        if (obj.has("auto_remove_permissions")) {
            ed.putBoolean("auto_remove_permissions", obj.optBoolean("auto_remove_permissions", true))
        }
        ed.apply()
        return count
    }

    // v0.18 Shared local-first settings (synced with Kotlin Multiplatform desktop model)
    const val STARTUP_NTP = "ntp"
    const val STARTUP_CONTINUE = "continue"
    const val STARTUP_SPECIFIC = "specific"

    fun getStartupMode(ctx: Context): String =
        p(ctx).getString("startup_mode", STARTUP_CONTINUE) ?: STARTUP_CONTINUE
    fun setStartupMode(ctx: Context, mode: String) =
        p(ctx).edit().putString("startup_mode", mode).apply()

    fun getStartupUrls(ctx: Context): List<String> =
        p(ctx).getString("startup_urls", "")
            .orEmpty()
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    fun setStartupUrls(ctx: Context, urls: List<String>) =
        p(ctx).edit().putString("startup_urls", urls.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")).apply()

    fun isMemorySaverEnabled(ctx: Context): Boolean =
        p(ctx).getBoolean("memory_saver_enabled", false)
    fun setMemorySaverEnabled(ctx: Context, enabled: Boolean) =
        p(ctx).edit().putBoolean("memory_saver_enabled", enabled).apply()

    fun isBackgroundAutoUpdateEnabled(ctx: Context): Boolean =
        p(ctx).getBoolean("background_auto_update_enabled", true)
    fun setBackgroundAutoUpdateEnabled(ctx: Context, enabled: Boolean) =
        p(ctx).edit().putBoolean("background_auto_update_enabled", enabled).apply()

    fun getPinnedExtensionIds(ctx: Context): Set<String> =
        p(ctx).getStringSet("pinned_extension_ids", emptySet())?.toSet().orEmpty()
    fun isExtensionPinned(ctx: Context, extId: String): Boolean =
        getPinnedExtensionIds(ctx).contains(extId)
    fun setExtensionPinned(ctx: Context, extId: String, pinned: Boolean) {
        val next = getPinnedExtensionIds(ctx).toMutableSet()
        if (pinned) next.add(extId) else next.remove(extId)
        p(ctx).edit().putStringSet("pinned_extension_ids", next).apply()
    }

    fun exportGeneralSettingsJson(ctx: Context): org.json.JSONObject {
        val keys = listOf(
            "search_engine", "browser_engine", "theme_mode", "address_bar_pos",
            "address_shortcut_enabled", "address_shortcut", "bottom_toolbar_enabled",
            "show_steroids_toolbar", "homepage_enabled", "homepage_url",
            "top_bar_home_slot", "top_bar_tabs_visible", "top_bar_tabs_slot", "top_bar_share_slot",
            "bottom_bar_slot_1", "bottom_bar_slot_2", "bottom_bar_slot_3", "bottom_bar_slot_4",
            "ntp_shortcuts", "ntp_show_search_logo", "ai_features_enabled", "voice_volume_trigger",
            "third_party_cookies", "do_not_track", "preload_pages", "lock_incognito",
            "safe_browsing", "pw_breach_warn", "https_first", "secure_dns", "custom_dns_url",
            "ad_block_enabled", "js_enabled", "block_popups", "desktop_default", "dark_websites",
            "save_passwords", "inactive_tab_days", "auto_open_tab_groups", "default_zoom_pct",
            "show_zoom_in_menu", "force_enable_zoom", "simplified_view",
            "offer_translate", "ask_download_location", "preferred_languages",
            "extensions_enabled", "pull_to_refresh_enabled", "auto_check_updates_on_launch",
            "voice_auto_listen_after_speak", "voice_hide_user_speech_while_speaking", "voice_hide_text_entirely",
            "startup_mode", "startup_urls", "memory_saver_enabled", "background_auto_update_enabled"
        )
        val all = p(ctx).all
        val out = org.json.JSONObject()
        keys.forEach { k ->
            val v = all[k] ?: return@forEach
            when (v) {
                is Boolean, is Int, is Long, is Double, is Float, is String -> out.put(k, v)
            }
        }
        return out
    }

    fun importGeneralSettingsJson(ctx: Context, obj: org.json.JSONObject): Int {
        val ed = p(ctx).edit()
        var count = 0
        obj.keys().forEach { k ->
            val v = obj.opt(k)
            when (v) {
                is Boolean -> { ed.putBoolean(k, v); count++ }
                is Int -> { ed.putInt(k, v); count++ }
                is Long -> { ed.putLong(k, v); count++ }
                is Double -> { ed.putInt(k, v.toInt()); count++ }
                is String -> { ed.putString(k, v); count++ }
            }
        }
        ed.apply()
        return count
    }
}
