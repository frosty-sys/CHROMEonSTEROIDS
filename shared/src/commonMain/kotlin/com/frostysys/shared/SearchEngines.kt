package com.frostysys.shared

/**
 * Shared search engine definitions, Google Lens/Images lookup URLs, and keyboard shortcuts.
 */
data class SharedSearchEngine(
    val id: String,
    val displayName: String,
    val domain: String,
    val searchUrlTemplate: String
) {
    fun buildQueryUrl(query: String): String {
        val encoded = query.trim()
            .replace("%", "%25")
            .replace(" ", "+")
            .replace("&", "%26")
            .replace("#", "%23")
            .replace("?", "%3F")
            .replace("+", "%2B")
        return searchUrlTemplate.replace("{query}", encoded)
    }
}

object SearchEngines {
    val GOOGLE = SharedSearchEngine("google", "Google", "google.com", "https://www.google.com/search?q={query}")
    val BRAVE = SharedSearchEngine("brave", "Brave", "search.brave.com", "https://search.brave.com/search?q={query}")
    val BING = SharedSearchEngine("bing", "Bing", "bing.com", "https://www.bing.com/search?q={query}")
    val DUCKDUCKGO = SharedSearchEngine("ddg", "DuckDuckGo", "duckduckgo.com", "https://duckduckgo.com/?q={query}")

    val all: List<SharedSearchEngine> = listOf(GOOGLE, BRAVE, BING, DUCKDUCKGO)

    fun byId(id: String?): SharedSearchEngine =
        all.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GOOGLE

    fun buildGoogleLensUrl(targetUrl: String): String {
        val trimmed = targetUrl.trim()
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            val enc = trimmed
                .replace("%", "%25")
                .replace("&", "%26")
                .replace("?", "%3F")
                .replace("#", "%23")
                .replace(" ", "%20")
                .replace(":", "%3A")
                .replace("/", "%2F")
            "https://lens.google.com/uploadbyurl?url=$enc"
        } else {
            "https://images.google.com/"
        }
    }

    fun resolveInputToUrl(raw: String, engineId: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return "chrome://newtab"
        if (s.startsWith("chrome://", true) || s.startsWith("steroids://", true)) return s
        if (s.startsWith("http://", true) || s.startsWith("https://", true) || s.startsWith("file://", true)) return s
        val looksLikeDomain = !s.contains(' ') && s.contains('.') && !s.endsWith('.')
        return if (looksLikeDomain) "https://$s" else byId(engineId).buildQueryUrl(s)
    }
}

data class KeyboardShortcutInfo(
    val id: String,
    val label: String,
    val keys: String
)

object BrowserShortcuts {
    val all = listOf(
        KeyboardShortcutInfo("new_tab", "New tab", "Ctrl+T"),
        KeyboardShortcutInfo("close_tab", "Close tab", "Ctrl+W"),
        KeyboardShortcutInfo("reopen_tab", "Reopen closed tab", "Ctrl+Shift+T"),
        KeyboardShortcutInfo("focus_omnibox", "Focus address bar", "Ctrl+L"),
        KeyboardShortcutInfo("find", "Find in page", "Ctrl+F"),
        KeyboardShortcutInfo("print", "Print", "Ctrl+P"),
        KeyboardShortcutInfo("reload", "Reload", "Ctrl+R"),
        KeyboardShortcutInfo("save_as", "Save page as…", "Ctrl+S"),
        KeyboardShortcutInfo("view_source", "View page source", "Ctrl+U"),
        KeyboardShortcutInfo("search_tabs", "Search tabs", "Ctrl+Shift+A"),
        KeyboardShortcutInfo("inspect", "Inspect (DevTools)", "F12 / Ctrl+Shift+I"),
        KeyboardShortcutInfo("zoom_in", "Zoom in", "Ctrl++"),
        KeyboardShortcutInfo("zoom_out", "Zoom out", "Ctrl+-"),
        KeyboardShortcutInfo("zoom_reset", "Reset zoom", "Ctrl+0")
    )
}
