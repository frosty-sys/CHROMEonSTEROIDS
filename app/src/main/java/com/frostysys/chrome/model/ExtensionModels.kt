package com.frostysys.chrome.model

data class ExtensionContentScript(
    val matches: List<String> = emptyList(),
    val excludeMatches: List<String> = emptyList(),
    val jsFiles: List<String> = emptyList(),
    val cssFiles: List<String> = emptyList(),
    val runAt: String = "document_idle",
    val allFrames: Boolean = false
)

data class ChromeExtension(
    val id: String,
    val name: String,
    val version: String,
    val description: String = "",
    val manifestVersion: Int = 3,
    val enabled: Boolean = true,
    val pinned: Boolean = false,
    val source: String = "cws", // "cws" | "local"
    val storeUrl: String = "",
    val iconPath: String = "",
    val popupPath: String = "",
    val optionsPath: String = "",
    val backgroundScript: String = "",
    val backgroundIsModule: Boolean = false,
    val permissions: List<String> = emptyList(),
    val hostPermissions: List<String> = emptyList(),
    val contentScripts: List<ExtensionContentScript> = emptyList(),
    val installedAtMs: Long = System.currentTimeMillis()
)
