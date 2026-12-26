package com.frostysys.chrome.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.frostysys.chrome.ui.BookmarksActivity
import com.frostysys.chrome.ui.DeleteDataActivity
import com.frostysys.chrome.ui.DocumentViewerActivity
import com.frostysys.chrome.ui.DownloadsActivity
import com.frostysys.chrome.ui.ExtensionsActivity
import com.frostysys.chrome.ui.HistoryActivity
import com.frostysys.chrome.ui.MainActivity
import com.frostysys.chrome.ui.RecentTabsActivity
import com.frostysys.chrome.ui.SettingsActivity
import com.frostysys.chrome.ui.SetupWizardActivity
import com.frostysys.chrome.ui.TriggersActivity
import com.frostysys.chrome.ui.ViewSourceActivity
import com.frostysys.chrome.ui.WebAppActivity

/**
 * Central registry of exported Activity Intent actions, extras, and `steroids://` deep-link URIs
 * so external launchers, Tasker/MacroDroid, home-screen shortcuts, and ADB commands can jump
 * directly to any Chrome on Steroids screen.
 */
object AppIntents {
    const val SCHEME = "steroids"

    const val ACTION_OPEN_INCOGNITO = "com.frostysys.chromeonsteroids.action.OPEN_INCOGNITO"
    const val ACTION_OPEN_DINO = "com.frostysys.chromeonsteroids.action.OPEN_DINO"
    const val ACTION_OPEN_AI = "com.frostysys.chromeonsteroids.action.OPEN_AI"
    const val ACTION_OPEN_VOICE_AGENT = "com.frostysys.chromeonsteroids.action.OPEN_VOICE_AGENT"
    const val ACTION_OPEN_TABS = "com.frostysys.chromeonsteroids.action.OPEN_TABS"
    const val ACTION_DOWNLOAD_URL = "com.frostysys.chromeonsteroids.action.DOWNLOAD_URL"

    const val ACTION_OPEN_SETTINGS = "com.frostysys.chromeonsteroids.action.OPEN_SETTINGS"
    const val ACTION_OPEN_BOOKMARKS = "com.frostysys.chromeonsteroids.action.OPEN_BOOKMARKS"
    const val ACTION_OPEN_HISTORY = "com.frostysys.chromeonsteroids.action.OPEN_HISTORY"
    const val ACTION_OPEN_DOWNLOADS = "com.frostysys.chromeonsteroids.action.OPEN_DOWNLOADS"
    const val ACTION_OPEN_RECENT_TABS = "com.frostysys.chromeonsteroids.action.OPEN_RECENT_TABS"
    const val ACTION_OPEN_DELETE_DATA = "com.frostysys.chromeonsteroids.action.OPEN_DELETE_DATA"
    const val ACTION_OPEN_EXTENSIONS = "com.frostysys.chromeonsteroids.action.OPEN_EXTENSIONS"
    const val ACTION_OPEN_TRIGGERS = "com.frostysys.chromeonsteroids.action.OPEN_TRIGGERS"
    const val ACTION_VIEW_SOURCE = "com.frostysys.chromeonsteroids.action.VIEW_SOURCE"
    const val ACTION_OPEN_SETUP = "com.frostysys.chromeonsteroids.action.OPEN_SETUP"
    const val ACTION_OPEN_DOCUMENT = "com.frostysys.chromeonsteroids.action.OPEN_DOCUMENT"
    const val ACTION_OPEN_WEBAPP = "com.frostysys.chromeonsteroids.action.OPEN_WEBAPP"

    const val EXTRA_URL = "extra_url"
    const val EXTRA_FILE_NAME = "extra_file_name"
    const val EXTRA_PROMPT = "extra_prompt"

    fun parseSettingsScreenFromUri(uri: Uri?): String? {
        if (uri == null || !uri.scheme.equals(SCHEME, ignoreCase = true)) return null
        if (!uri.host.equals("settings", ignoreCase = true)) return null
        val path = uri.pathSegments.firstOrNull()?.lowercase()?.trim().orEmpty()
        return when (path) {
            "", "root" -> SettingsActivity.SCREEN_ROOT
            "search", "search_engine" -> SettingsActivity.SCREEN_SEARCH_ENGINE
            "privacy" -> SettingsActivity.SCREEN_PRIVACY
            "safety", "safety_check" -> SettingsActivity.SCREEN_SAFETY_CHECK
            "autofill" -> SettingsActivity.SCREEN_AUTOFILL
            "tabs" -> SettingsActivity.SCREEN_TABS
            "appearance" -> SettingsActivity.SCREEN_APPEARANCE
            "address_bar", "address-bar" -> SettingsActivity.SCREEN_ADDRESS_BAR
            "address_shortcut", "shortcut" -> SettingsActivity.SCREEN_ADDRESS_SHORTCUT
            "steroids", "ai" -> SettingsActivity.SCREEN_STEROIDS
            "steroids_permissions", "ai_permissions" -> SettingsActivity.SCREEN_STEROIDS_PERMISSIONS
            "steroids_providers", "ai_providers" -> SettingsActivity.SCREEN_STEROIDS_PROVIDERS
            "accessibility", "zoom" -> SettingsActivity.SCREEN_ACCESSIBILITY
            "site_settings", "sites" -> SettingsActivity.SCREEN_SITE_SETTINGS
            "languages" -> SettingsActivity.SCREEN_LANGUAGES
            "downloads" -> SettingsActivity.SCREEN_DOWNLOADS
            "updates" -> SettingsActivity.SCREEN_UPDATES
            "logo", "logo_picker" -> SettingsActivity.SCREEN_LOGO
            "about" -> SettingsActivity.SCREEN_ABOUT
            else -> SettingsActivity.SCREEN_ROOT
        }
    }

    fun routeDeepLinkToActivity(context: Context, uri: Uri): Intent? {
        if (!uri.scheme.equals(SCHEME, ignoreCase = true)) return null
        return when (uri.host?.lowercase()) {
            "settings" -> Intent(context, SettingsActivity::class.java).apply {
                putExtra(SettingsActivity.EXTRA_SCREEN, parseSettingsScreenFromUri(uri) ?: SettingsActivity.SCREEN_ROOT)
            }
            "bookmarks" -> Intent(context, BookmarksActivity::class.java)
            "history" -> Intent(context, HistoryActivity::class.java)
            "downloads" -> Intent(context, DownloadsActivity::class.java)
            "recent-tabs", "recent_tabs", "recenttabs" -> Intent(context, RecentTabsActivity::class.java)
            "delete-data", "delete_data", "deletedata" -> Intent(context, DeleteDataActivity::class.java)
            "extensions" -> Intent(context, ExtensionsActivity::class.java)
            "triggers" -> Intent(context, TriggersActivity::class.java)
            "view-source", "view_source" -> Intent(context, ViewSourceActivity::class.java).apply {
                uri.getQueryParameter("url")?.let { putExtra(ViewSourceActivity.EXTRA_URL, it) }
            }
            "setup" -> Intent(context, SetupWizardActivity::class.java)
            "document", "pdf", "docx" -> Intent(context, DocumentViewerActivity::class.java).apply {
                uri.getQueryParameter("url")?.let { data = Uri.parse(it) }
            }
            "webapp" -> Intent(context, WebAppActivity::class.java).apply {
                uri.getQueryParameter("url")?.let { putExtra(EXTRA_URL, it) }
            }
            else -> null
        }
    }

    fun openMainAction(context: Context, action: String): Intent =
        Intent(context, MainActivity::class.java).apply { this.action = action }
}
