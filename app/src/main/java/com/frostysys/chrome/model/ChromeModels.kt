package com.frostysys.chrome.model

import android.graphics.Color
import com.frostysys.R
import java.util.UUID

enum class TabGroupColor(val id: String, val label: String, val colorRes: Int) {
    GREY("grey", "Grey", R.color.tab_group_grey),
    BLUE("blue", "Blue", R.color.tab_group_blue),
    RED("red", "Red", R.color.tab_group_red),
    YELLOW("yellow", "Yellow", R.color.tab_group_yellow),
    GREEN("green", "Green", R.color.tab_group_green),
    PINK("pink", "Pink", R.color.tab_group_pink),
    PURPLE("purple", "Purple", R.color.tab_group_purple),
    CYAN("cyan", "Cyan", R.color.tab_group_cyan),
    ORANGE("orange", "Orange", R.color.tab_group_orange);

    companion object {
        fun fromId(id: String?): TabGroupColor =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GREY
    }
}

enum class SearchEngine(
    val id: String,
    val displayName: String,
    val domain: String,
    val searchUrlTemplate: String,
    val badgeColor: Int
) {
    GOOGLE(
        id = "google",
        displayName = "Google",
        domain = "google.com",
        searchUrlTemplate = "https://www.google.com/search?q=%s",
        badgeColor = Color.parseColor("#4285F4")
    ),
    BRAVE(
        id = "brave",
        displayName = "Brave",
        domain = "search.brave.com",
        searchUrlTemplate = "https://search.brave.com/search?q=%s",
        badgeColor = Color.parseColor("#FB542B")
    ),
    BING(
        id = "bing",
        displayName = "Microsoft Bing",
        domain = "bing.com",
        searchUrlTemplate = "https://www.bing.com/search?q=%s",
        badgeColor = Color.parseColor("#008373")
    ),
    YAHOO(
        id = "yahoo",
        displayName = "Yahoo!",
        domain = "search.yahoo.com",
        searchUrlTemplate = "https://search.yahoo.com/search?p=%s",
        badgeColor = Color.parseColor("#6001D2")
    ),
    DUCKDUCKGO(
        id = "duckduckgo",
        displayName = "DuckDuckGo",
        domain = "duckduckgo.com",
        searchUrlTemplate = "https://duckduckgo.com/?q=%s",
        badgeColor = Color.parseColor("#DE5833")
    );

    companion object {
        fun fromId(id: String?): SearchEngine =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GOOGLE
    }
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    var url: String = NEW_TAB_URL,
    var title: String = "New tab",
    val isIncognito: Boolean = false,
    var groupId: String? = null,
    var desktopMode: Boolean = false,
    var lastActiveAtMs: Long = System.currentTimeMillis()
) {
    val isNewTab: Boolean
        get() = url.isBlank() || url == NEW_TAB_URL || url == INCOGNITO_URL

    companion object {
        const val NEW_TAB_URL = "chrome://newtab"
        const val INCOGNITO_URL = "chrome://incognito"
    }
}

data class TabGroup(
    val id: String = UUID.randomUUID().toString(),
    var title: String = "",
    var colorId: String = TabGroupColor.BLUE.id,
    var updatedAtMs: Long = System.currentTimeMillis(),
    val isIncognito: Boolean = false
)

data class BookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val folder: String = "Mobile bookmarks",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class HistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val visitedAtMs: Long = System.currentTimeMillis()
)

data class ClosedTabItem(
    val title: String,
    val url: String,
    val closedAtMs: Long = System.currentTimeMillis()
)

data class DownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val url: String,
    val filePath: String,
    val sizeBytes: Long = 0L,
    val status: String = STATUS_COMPLETED,
    val createdAtMs: Long = System.currentTimeMillis(),
    val downloadManagerId: Long = -1L,
    val mimeType: String = "",
    val downloadedBytes: Long = 0L,
    val partPath: String = "",
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val etag: String = "",
    val lastModified: String = "",
    val supportsRange: Boolean = true,
    val errorMessage: String = "",
    val updatedAtMs: Long = createdAtMs,
    val publicUri: String = ""
) {
    val isActive: Boolean get() = status == STATUS_DOWNLOADING
    val isResumable: Boolean
        get() = status == STATUS_PAUSED || status == STATUS_OFFLINE || status == STATUS_LINK_EXPIRED || status == STATUS_FAILED

    companion object {
        const val STATUS_DOWNLOADING = "Downloading"
        const val STATUS_PAUSED = "Paused"
        const val STATUS_OFFLINE = "Offline"
        const val STATUS_LINK_EXPIRED = "Link expired"
        const val STATUS_FAILED = "Failed"
        const val STATUS_COMPLETED = "Completed"
        const val STATUS_CANCELLED = "Cancelled"
    }
}

data class ShortcutItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String
)

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val modelBadge: String = "",
    val attachedTabTitle: String = "",
    val isError: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AiChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val messages: List<AiChatMessage>,
    val updatedAtMs: Long = System.currentTimeMillis()
)

