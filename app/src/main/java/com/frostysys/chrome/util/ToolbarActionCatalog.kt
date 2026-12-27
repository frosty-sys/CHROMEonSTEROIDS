package com.frostysys.chrome.util

import com.frostysys.R

data class ToolbarAction(
    val id: String,
    val label: String,
    val iconRes: Int,
    val subtitle: String = ""
)

/**
 * Full catalog of actions available for all customizable top-bar and bottom-bar slots,
 * covering every item from the three-dot overflow menu plus Home, Live Voice Mode, Tab Switcher, and Hidden/None.
 */
object ToolbarActionCatalog {
    const val HELP_DOCS_URL = "https://frosty-sys.github.io/CHROMEonSTEROIDS/help/index.html"

    const val NONE = "none"
    const val HOME = "home"
    const val TABS = "tabs"
    const val SHARE = "share"
    const val BACK = "back"
    const val FORWARD = "forward"
    const val BOOKMARK = "bookmark"
    const val DOWNLOADS_QUICK = "downloads"
    const val RELOAD = "reload"
    const val FULLSCREEN = "fullscreen"
    const val NEW_TAB = "new_tab"
    const val NEW_INCOGNITO_TAB = "new_incognito_tab"
    const val ADD_TO_GROUP = "add_to_group"
    const val NEW_WINDOW = "new_window"
    const val HISTORY = "history"
    const val DELETE_DATA = "delete_data"
    const val BOOKMARKS_LIST = "bookmarks_list"
    const val RECENT_TABS = "recent_tabs"
    const val INSTALL_SHORTCUT = "install_shortcut"
    const val FIND_IN_PAGE = "find_in_page"
    const val TRANSLATE = "translate"
    const val VIEW_SOURCE = "view_source"
    const val DESKTOP_SITE = "desktop_site"
    const val ASK_STEROIDS = "ask_steroids"
    const val LIVE_VOICE = "live_voice"
    const val TRIGGERS = "triggers"
    const val EXTENSIONS = "extensions"
    const val VOICE_SEARCH = "voice_search"
    const val SETTINGS = "settings"
    const val CUSTOMISE_NTP = "customise_ntp"
    const val HELP = "help"

    val ALL: List<ToolbarAction> = listOf(
        ToolbarAction(NONE, "Hidden (None)", R.drawable.ic_close, "Hide this button from the toolbar"),
        ToolbarAction(DOWNLOADS_QUICK, "Downloads", R.drawable.ic_download_done, "Open Downloads manager"),
        ToolbarAction(LIVE_VOICE, "Live Voice Mode", R.drawable.ic_mic, "Toggle Comet Live Voice Agent on/off"),
        ToolbarAction(ASK_STEROIDS, "Ask Steroids", R.drawable.ic_steroids, "Open Steroids AI sheet"),
        ToolbarAction(HOME, "Home", R.drawable.ic_home, "Go to New Tab / homepage"),
        ToolbarAction(TABS, "Tab switcher", R.drawable.ic_tab_groups, "Show open tab count badge"),
        ToolbarAction(SHARE, "Share", R.drawable.ic_share, "Share the current page"),
        ToolbarAction(BACK, "Back", R.drawable.ic_arrow_back, "Go back one page"),
        ToolbarAction(FORWARD, "Forward", R.drawable.ic_arrow_forward, "Go forward one page"),
        ToolbarAction(RELOAD, "Reload", R.drawable.ic_refresh, "Refresh current page"),
        ToolbarAction(BOOKMARK, "Bookmark page", R.drawable.ic_star, "Save or remove current bookmark"),
        ToolbarAction(FULLSCREEN, "Fullscreen", R.drawable.ic_fullscreen, "Toggle immersive fullscreen"),
        ToolbarAction(NEW_TAB, "New tab", R.drawable.ic_plus_box, "Open a fresh tab"),
        ToolbarAction(NEW_INCOGNITO_TAB, "New Incognito tab", R.drawable.ic_incognito, "Open a private tab"),
        ToolbarAction(ADD_TO_GROUP, "Add tab to group", R.drawable.ic_tab_groups, "Assign current tab to a group"),
        ToolbarAction(NEW_WINDOW, "New window", R.drawable.ic_new_window, "Multi-window hint"),
        ToolbarAction(HISTORY, "History", R.drawable.ic_history, "Open browsing history"),
        ToolbarAction(DELETE_DATA, "Delete browsing data", R.drawable.ic_delete, "Clear history, cookies & cache"),
        ToolbarAction(BOOKMARKS_LIST, "Bookmarks", R.drawable.ic_star_filled, "Open saved bookmarks"),
        ToolbarAction(RECENT_TABS, "Recent tabs", R.drawable.ic_recent_tabs, "Reopen closed tabs"),
        ToolbarAction(INSTALL_SHORTCUT, "Install & create shortcut", R.drawable.ic_install_app, "Install as Web App or shortcut"),
        ToolbarAction(FIND_IN_PAGE, "Find in page", R.drawable.ic_find_in_page, "Search text on this page"),
        ToolbarAction(TRANSLATE, "Translate", R.drawable.ic_translate, "Translate current page"),
        ToolbarAction(VIEW_SOURCE, "View source", R.drawable.ic_code, "Inspect HTML source code"),
        ToolbarAction(DESKTOP_SITE, "Desktop site", R.drawable.ic_desktop, "Toggle desktop user-agent"),
        ToolbarAction(VOICE_SEARCH, "Voice search", R.drawable.ic_mic, "Search with your voice"),
        ToolbarAction(TRIGGERS, "Triggers", R.drawable.ic_code, "Site automations & AI API bridge"),
        ToolbarAction(EXTENSIONS, "Extensions", R.drawable.ic_extension, "Desktop Chrome extensions & Web Store"),
        ToolbarAction(SETTINGS, "Settings", R.drawable.ic_settings, "Open browser settings"),
        ToolbarAction(CUSTOMISE_NTP, "Customise new tab page", R.drawable.ic_edit, "Open NTP customise sheet"),
        ToolbarAction(HELP, "Help and feedback", R.drawable.ic_help, "Open online Help Center")
    )

    fun find(id: String?): ToolbarAction =
        ALL.firstOrNull { it.id == id } ?: ALL.first()
}
