package com.frostysys.chrome.ai

import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.model.BrowserTab
import com.frostysys.chrome.ui.MainActivity
import org.json.JSONObject
import java.util.Locale

data class AgentDirective(
    val action: String,
    val value: String,
    val reply: String
)

/**
 * Shared agentic command parser & executor used by BOTH SteroidsSheetDialog (text chat)
 * and VoiceAgentDialog (voice agent). Executes browser actions silently with zero raw JSON leaks.
 */
object BrowserAgentHelper {

    fun tryLocalCommand(raw: String): AgentDirective? {
        val trimmed = raw.trim()
        val q = trimmed.lowercase(Locale.US).removeSuffix(".").removeSuffix("!")
        return when {
            q.startsWith("open ") && !q.startsWith("open a ") && q.length > 5 -> {
                val target = q.removePrefix("open ").trim()
                when (target) {
                    "incognito", "incognito tab", "private tab" ->
                        AgentDirective("new_incognito_tab", "", "Opened a new Incognito tab.")
                    "new tab", "tab" ->
                        AgentDirective("new_tab", "", "Opened a new tab.")
                    "history" ->
                        AgentDirective("open_history", "", "Opened browsing history.")
                    "bookmarks" ->
                        AgentDirective("open_bookmarks", "", "Opened bookmarks.")
                    "downloads" ->
                        AgentDirective("open_downloads", "", "Opened downloads.")
                    "settings" ->
                        AgentDirective("open_settings", "", "Opened settings.")
                    else -> {
                        val url = resolveWebsiteUrl(target)
                        val label = target.replaceFirstChar { it.uppercase() }
                        AgentDirective("open_url", url, "Opening $label.")
                    }
                }
            }
            q.startsWith("go to ") && q.length > 6 -> {
                val target = q.removePrefix("go to ").trim()
                val url = resolveWebsiteUrl(target)
                AgentDirective("open_url", url, "Going to ${target.replaceFirstChar { it.uppercase() }}.")
            }
            q.startsWith("search for ") -> {
                val term = trimmed.substringAfter("for ", "").trim()
                AgentDirective("search", term, "Searching for $term.")
            }
            q.startsWith("search ") && q.length > 7 -> {
                val term = trimmed.substringAfter(" ", "").trim()
                AgentDirective("search", term, "Searching for $term.")
            }
            q in listOf("go back", "back", "previous page") ->
                AgentDirective("go_back", "", "Going back.")
            q in listOf("go forward", "forward", "next page") ->
                AgentDirective("go_forward", "", "Going forward.")
            q in listOf("reload", "refresh", "reload page", "refresh page") ->
                AgentDirective("reload", "", "Refreshing page.")
            q in listOf("new incognito tab", "open incognito", "go incognito", "incognito") ->
                AgentDirective("new_incognito_tab", "", "Opened an Incognito tab.")
            q in listOf("new tab", "open new tab") ->
                AgentDirective("new_tab", "", "Opened a new tab.")
            q in listOf("close tab", "close this tab") ->
                AgentDirective("close_tab", "", "Closed the current tab.")
            q.contains("scroll down") ->
                AgentDirective("scroll_down", "", "Scrolling down.")
            q.contains("scroll up") ->
                AgentDirective("scroll_up", "", "Scrolling up.")
            q in listOf("fullscreen", "enter fullscreen", "toggle fullscreen") ->
                AgentDirective("fullscreen", "", "Toggled fullscreen mode.")
            q in listOf("view source", "show source", "page source") ->
                AgentDirective("view_source", "", "Opening page source.")
            else -> null
        }
    }

    private fun resolveWebsiteUrl(rawTarget: String): String {
        val target = rawTarget.trim().lowercase(Locale.US).removeSuffix(".")
        return when {
            target.contains("youtube") -> "https://m.youtube.com"
            target.contains("google") -> "https://www.google.com"
            target.contains("github") -> "https://github.com"
            target.contains("wikipedia") -> "https://en.m.wikipedia.org"
            target.contains("reddit") -> "https://www.reddit.com"
            target.contains("twitter") || target == "x" -> "https://x.com"
            target.contains("instagram") -> "https://www.instagram.com"
            target.contains("chatgpt") -> "https://chatgpt.com"
            target.startsWith("http://") || target.startsWith("https://") -> target
            target.contains(".") && !target.contains(" ") -> "https://$target"
            else -> "https://${target.replace(" ", "")}.com"
        }
    }

    fun buildAgentSystemPrompt(host: MainActivity, activeTab: BrowserTab?, extraContext: String = ""): String =
        buildString {
            append("You are Steroids on Chrome, an agentic browser assistant built into Chrome on Steroids. ")
            append("When the user wants to browse, open a site, search, navigate, open/close tabs, scroll, view source, toggle fullscreen, or open browser screens, ")
            append("respond ONLY with a single raw JSON object (no markdown fences, no extra text): ")
            append("{\"action\":\"open_url|search|go_back|go_forward|reload|new_tab|new_incognito_tab|close_tab|scroll_down|scroll_up|fullscreen|view_source|open_history|open_bookmarks|open_downloads|open_settings|reply\",\"value\":\"url or query or empty\",\"speak\":\"Short friendly plain-text reply\"}\n")
            append("If the user is just asking a general question or asking to summarize/explain, use action=\"reply\" with a helpful plain-text answer in \"speak\" (no raw ** markdown).\n")
            append("Active tab URL: ${activeTab?.url.orEmpty()}\n")
            append("Active tab title: ${activeTab?.title.orEmpty()}\n")
            append("Default search engine: ${ChromePrefs.getSearchEngine(host).displayName}")
            if (extraContext.isNotBlank()) {
                append("\n\nAttached page excerpt:\n$extraContext")
            }
        }

    fun parseDirective(raw: String): AgentDirective {
        val cleaned = raw.trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            runCatching {
                val obj = JSONObject(cleaned.substring(start, end + 1))
                val action = obj.optString("action", "reply").ifBlank { "reply" }
                val value = obj.optString("value", "")
                val speak = obj.optString("speak", obj.optString("reply", "Done.")).trim()
                return AgentDirective(action, value, speak.ifBlank { "Done." })
            }
        }
        return AgentDirective("reply", "", cleaned.ifBlank { "Done." })
    }
}
