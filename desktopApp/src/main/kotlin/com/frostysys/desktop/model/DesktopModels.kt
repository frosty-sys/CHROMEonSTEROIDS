package com.frostysys.desktop.model

import java.util.UUID

/**
 * Represents a single browser tab on Windows Desktop.
 * Supports lazy hibernation/discarding when Memory Saver is active.
 */
data class DesktopTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "chrome://newtab",
    val title: String = "New Tab",
    val isLoading: Boolean = false,
    val progress: Float = 0f,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isIncognito: Boolean = false,
    val isHibernated: Boolean = false,
    val lastActiveEpochMs: Long = System.currentTimeMillis(),
    val zoomPercent: Int = 100,
    val selectedText: String = "",
    val pageTextSnippet: String = ""
) {
    val isNewTab: Boolean get() = url == "chrome://newtab" || url.isBlank()
    val isSettingsTab: Boolean get() = url.startsWith("chrome://settings", ignoreCase = true)
    val isExtensionsTab: Boolean get() = url.startsWith("chrome://extensions", ignoreCase = true)
    val isDownloadsTab: Boolean get() = url.startsWith("chrome://downloads", ignoreCase = true)
    val isHistoryTab: Boolean get() = url.startsWith("chrome://history", ignoreCase = true)
}

data class ClosedTabRecord(
    val url: String,
    val title: String,
    val closedAtEpochMs: Long = System.currentTimeMillis()
)

data class DesktopExtension(
    val id: String,
    val name: String,
    val version: String,
    val description: String = "",
    val path: String = "",
    val enabled: Boolean = true,
    val isPinned: Boolean = false,
    val popupSummary: String = "Runs in active tab",
    val contextActions: List<String> = emptyList()
)

enum class ContextTargetKind { PAGE, LINK, IMAGE, VIDEO, SELECTION }

data class ContextMenuRequest(
    val kind: ContextTargetKind = ContextTargetKind.PAGE,
    val screenX: Float = 0f,
    val screenY: Float = 0f,
    val sourceUri: String = "",
    val linkUri: String = "",
    val selectedText: String = ""
)

data class DesktopShortcutItem(
    val title: String,
    val url: String,
    val badge: String
)

data class BrowserWindowState(
    val windowId: String = UUID.randomUUID().toString(),
    val tabs: List<DesktopTab>,
    val activeTabId: String,
    val isAppMode: Boolean = false,
    val appTitle: String = ""
)
