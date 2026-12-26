package com.frostysys.chrome.ext

import android.content.Context
import android.net.Uri
import com.frostysys.chrome.data.ChromePrefs
import org.json.JSONArray
import java.io.File
import java.util.Locale

/**
 * Lightweight MV3 declarativeNetRequest (DNR) rule engine.
 * Parses static JSON rulesets shipped inside enabled extensions (e.g., uBlock Origin Lite,
 * AdGuard MV3, Privacy Badger) and evaluates block/allow rules in shouldInterceptRequest().
 */
object ExtensionRuleEngine {

    private data class DnrRule(
        val isAllow: Boolean,
        val urlFilter: String,
        val requestDomains: Set<String>,
        val excludedDomains: Set<String>
    )

    @Volatile
    private var loaded = false
    @Volatile
    private var cachedRules: List<DnrRule> = emptyList()
    @Volatile
    private var cachedDomains: Set<String> = emptySet()

    fun invalidate() {
        loaded = false
    }

    private fun ensureLoaded(ctx: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val rules = mutableListOf<DnrRule>()
            val blockedDomains = mutableSetOf<String>()
            val enabled = ExtensionStore.list(ctx).filter { it.enabled }
            for (ext in enabled) {
                val extDir = ExtensionStore.extensionDir(ctx, ext.id)
                for (rel in ext.dnrRulePaths.take(6)) {
                    val file = File(extDir, rel)
                    if (!file.isFile || file.length() > 8L * 1024L * 1024L) continue
                    runCatching {
                        val arr = JSONArray(file.readText(Charsets.UTF_8))
                        val limit = minOf(arr.length(), 4000)
                        for (i in 0 until limit) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val actionType = obj.optJSONObject("action")?.optString("type").orEmpty().lowercase(Locale.US)
                            if (actionType != "block" && actionType != "allow") continue
                            val cond = obj.optJSONObject("condition") ?: continue
                            val urlFilter = cond.optString("urlFilter").trim().lowercase(Locale.US)
                            val reqDomains = mutableSetOf<String>()
                            cond.optJSONArray("requestDomains")?.let { da ->
                                for (j in 0 until da.length()) {
                                    da.optString(j).trim().lowercase(Locale.US).takeIf { it.isNotBlank() }?.let { reqDomains.add(it) }
                                }
                            }
                            val excDomains = mutableSetOf<String>()
                            cond.optJSONArray("excludedRequestDomains")?.let { da ->
                                for (j in 0 until da.length()) {
                                    da.optString(j).trim().lowercase(Locale.US).takeIf { it.isNotBlank() }?.let { excDomains.add(it) }
                                }
                            }
                            if (actionType == "block" && urlFilter.isBlank() && reqDomains.isNotEmpty() && excDomains.isEmpty()) {
                                blockedDomains.addAll(reqDomains)
                            } else if (urlFilter.isNotBlank() || reqDomains.isNotEmpty()) {
                                rules.add(DnrRule(actionType == "allow", urlFilter, reqDomains, excDomains))
                            }
                        }
                    }
                }
            }
            cachedRules = rules
            cachedDomains = blockedDomains
            loaded = true
        }
    }

    fun shouldBlockRequest(ctx: Context, url: String, isMainFrame: Boolean): Boolean {
        if (isMainFrame || url.isBlank() || !ChromePrefs.isExtensionsEnabled(ctx)) return false
        ensureLoaded(ctx)
        if (cachedDomains.isEmpty() && cachedRules.isEmpty()) return false
        val low = url.lowercase(Locale.US)
        val host = runCatching { Uri.parse(low).host.orEmpty() }.getOrDefault("")
        if (host.isBlank()) return false

        // Fast O(1) domain-level suffix checks
        if (cachedDomains.isNotEmpty()) {
            var part = host
            while (part.isNotEmpty()) {
                if (part in cachedDomains) return true
                val dot = part.indexOf('.')
                part = if (dot >= 0) part.substring(dot + 1) else ""
            }
        }

        // Pattern & domain rules (first allow wins, else block)
        var shouldBlock = false
        for (rule in cachedRules) {
            if (rule.excludedDomains.any { host == it || host.endsWith(".$it") }) continue
            val domainMatch = rule.requestDomains.isEmpty() || rule.requestDomains.any { host == it || host.endsWith(".$it") }
            if (!domainMatch) continue
            val filterMatch = if (rule.urlFilter.isBlank()) {
                true
            } else {
                val cleaned = rule.urlFilter
                    .removePrefix("||")
                    .removePrefix("|")
                    .replace("^", "")
                    .replace("*", "")
                cleaned.isNotBlank() && low.contains(cleaned)
            }
            if (filterMatch) {
                if (rule.isAllow) return false
                shouldBlock = true
            }
        }
        return shouldBlock
    }
}
