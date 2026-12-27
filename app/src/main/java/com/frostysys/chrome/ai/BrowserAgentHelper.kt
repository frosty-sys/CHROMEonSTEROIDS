package com.frostysys.chrome.ai

import android.content.Context
import android.webkit.WebView
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.engine.BrowserEngineManager
import com.frostysys.chrome.model.BrowserTab
import com.frostysys.chrome.ui.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale

data class AgentDirective(
    val action: String,
    val value: String,
    val reply: String,
    val extra: String = "",
    val done: Boolean = false
)

/**
 * Shared agentic command parser, DOM clickable-element extractor, and executor used by BOTH
 * SteroidsSheetDialog (text chat) and VoiceAgentDialog (voice agent).
 *
 * When invoked on an active webpage, extracts indexed clickable controls (buttons, links, tabs,
 * inputs) and injects them into the AI prompt so the agent can press exact buttons on live sites!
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

    /**
     * Collects all visible clickable buttons, links, tabs, and inputs on the active WebView
     * and stamps each with `data-cos-agent-id="<index>"` so `clickElementByIdOrText` can press
     * the exact DOM element reliably!
     */
    fun extractInteractiveElements(webView: WebView?, cb: (String) -> Unit) {
        if (webView == null) {
            cb("")
            return
        }
        val js = """
            (function(){
              try {
                var nodes = document.querySelectorAll('a,button,[role="button"],[role="tab"],[role="menuitem"],input[type="submit"],input[type="button"],input[type="search"],input[type="text"],textarea,[onclick]');
                var out = [];
                var idx = 1;
                for (var i = 0; i < nodes.length && idx <= 60; i++) {
                  var el = nodes[i];
                  var r = el.getBoundingClientRect();
                  if (r.width < 8 || r.height < 8) continue;
                  var st = window.getComputedStyle(el);
                  if (st.visibility === 'hidden' || st.display === 'none' || parseFloat(st.opacity) === 0) continue;
                  var tag = el.tagName.toLowerCase();
                  var label = (el.getAttribute('aria-label') || el.innerText || el.value || el.getAttribute('placeholder') || el.getAttribute('title') || '').replace(/\s+/g, ' ').trim();
                  if (!label && tag === 'input') label = el.getAttribute('name') || el.getAttribute('type') || 'input';
                  if (!label) continue;
                  label = label.slice(0, 64);
                  el.setAttribute('data-cos-agent-id', String(idx));
                  var typeHint = (tag === 'input' || tag === 'textarea') ? '[input]' : '[' + tag + ']';
                  out.push(idx + ': ' + typeHint + ' "' + label + '"');
                  idx++;
                }
                return out.join('\n');
              } catch(e) { return ''; }
            })();
        """.trimIndent()
        runCatching {
            webView.evaluateJavascript(js) { raw ->
                val text = runCatching {
                    if (raw == null || raw == "null") ""
                    else JSONTokener(raw).nextValue()?.toString().orEmpty()
                }.getOrDefault("")
                cb(text)
            }
        }.onFailure { cb("") }
    }

    /** Clicks an element stamped by `extractInteractiveElements` using either its numeric id or fuzzy label text. */
    fun clickElement(webView: WebView?, idOrText: String, onResult: ((Boolean, String) -> Unit)? = null) {
        if (webView == null || idOrText.isBlank()) {
            onResult?.invoke(false, "")
            return
        }
        val escaped = JSONObject.quote(idOrText.trim())
        val js = """
            (function(target){
              try {
                var el = null;
                if (/^\d+$/.test(target)) {
                  el = document.querySelector('[data-cos-agent-id="' + target + '"]');
                }
                if (!el) {
                  var q = target.toLowerCase();
                  var nodes = document.querySelectorAll('[data-cos-agent-id],a,button,[role="button"],[role="tab"],input[type="submit"],input[type="button"]');
                  for (var i = 0; i < nodes.length; i++) {
                    var n = nodes[i];
                    var txt = (n.getAttribute('aria-label') || n.innerText || n.value || n.getAttribute('title') || '').replace(/\s+/g,' ').trim().toLowerCase();
                    if (txt && (txt === q || txt.indexOf(q) >= 0)) { el = n; break; }
                  }
                }
                if (!el) return JSON.stringify({ok:false, label:''});
                el.scrollIntoView({behavior:'smooth', block:'center'});
                try { el.focus(); } catch(e){}
                el.dispatchEvent(new MouseEvent('mousedown', {bubbles:true, cancelable:true}));
                el.dispatchEvent(new MouseEvent('mouseup', {bubbles:true, cancelable:true}));
                el.click();
                var lbl = (el.getAttribute('aria-label') || el.innerText || el.value || '').replace(/\s+/g,' ').trim().slice(0,50);
                return JSON.stringify({ok:true, label:lbl});
              } catch(e) { return JSON.stringify({ok:false, label:''}); }
            })($escaped);
        """.trimIndent()
        runCatching {
            webView.evaluateJavascript(js) { raw ->
                val parsed = runCatching {
                    val str = JSONTokener(raw ?: "{}").nextValue()?.toString().orEmpty()
                    JSONObject(str)
                }.getOrNull()
                onResult?.invoke(parsed?.optBoolean("ok") == true, parsed?.optString("label").orEmpty())
            }
        }.onFailure { onResult?.invoke(false, "") }
    }

    /** Types text into a webpage input (by numeric id or label/placeholder) and submits the form if requested. */
    fun typeIntoElement(webView: WebView?, idOrTarget: String, textToType: String, submit: Boolean = true) {
        if (webView == null || textToType.isBlank()) return
        val jsTarget = JSONObject.quote(idOrTarget.trim())
        val jsText = JSONObject.quote(textToType)
        val js = """
            (function(target, val, doSubmit){
              try {
                var el = null;
                if (/^\d+$/.test(target)) el = document.querySelector('[data-cos-agent-id="' + target + '"]');
                if (!el) {
                  var inputs = document.querySelectorAll('input[type="search"],input[type="text"],input:not([type]),textarea');
                  var q = target.toLowerCase();
                  for (var i = 0; i < inputs.length; i++) {
                    var n = inputs[i];
                    var hint = ((n.getAttribute('placeholder') || '') + ' ' + (n.getAttribute('aria-label') || '') + ' ' + (n.getAttribute('name') || '')).toLowerCase();
                    if (!q || hint.indexOf(q) >= 0) { el = n; break; }
                  }
                  if (!el && inputs.length > 0) el = inputs[0];
                }
                if (!el) return 'not_found';
                el.scrollIntoView({behavior:'smooth', block:'center'});
                el.focus();
                var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                if (setter && setter.set && el.tagName.toLowerCase() === 'input') setter.set.call(el, val);
                else el.value = val;
                el.dispatchEvent(new Event('input', {bubbles:true}));
                el.dispatchEvent(new Event('change', {bubbles:true}));
                if (doSubmit) {
                  if (el.form && el.form.submit) el.form.submit();
                  else el.dispatchEvent(new KeyboardEvent('keydown', {key:'Enter', code:'Enter', keyCode:13, which:13, bubbles:true}));
                }
                return 'ok';
              } catch(e) { return 'err'; }
            })($jsTarget, $jsText, $submit);
        """.trimIndent()
        runCatching { webView.evaluateJavascript(js, null) }
    }

    fun extractPageTextGecko(context: Context, cb: (String) -> Unit) {
        val payload = JSONObject().put("cmd", "extract_page_text")
        BrowserEngineManager.sendGeckoAgentCommand(context, payload) { ok, result, _ ->
            cb(if (ok) result else "")
        }
    }

    fun extractInteractiveElementsGecko(context: Context, cb: (String) -> Unit) {
        val payload = JSONObject().put("cmd", "extract_elements")
        BrowserEngineManager.sendGeckoAgentCommand(context, payload) { ok, result, _ ->
            cb(if (ok) result else "")
        }
    }

    fun clickElementGecko(
        context: Context,
        idOrText: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        if (idOrText.isBlank()) {
            onResult?.invoke(false, "")
            return
        }
        val payload = JSONObject()
            .put("cmd", "click_element")
            .put("target", idOrText.trim())
        BrowserEngineManager.sendGeckoAgentCommand(context, payload) { ok, _, label ->
            onResult?.invoke(ok, label)
        }
    }

    fun typeIntoElementGecko(
        context: Context,
        idOrTarget: String,
        textToType: String,
        submit: Boolean = true
    ) {
        if (textToType.isBlank()) return
        val payload = JSONObject()
            .put("cmd", "type_text")
            .put("target", idOrTarget.trim())
            .put("text", textToType)
            .put("submit", submit)
        BrowserEngineManager.sendGeckoAgentCommand(context, payload) { _, _, _ -> }
    }

    fun scrollGecko(context: Context, down: Boolean) {
        val payload = JSONObject().put("cmd", if (down) "scroll_down" else "scroll_up")
        BrowserEngineManager.sendGeckoAgentCommand(context, payload) { _, _, _ -> }
    }

    fun buildAgentSystemPrompt(
        host: MainActivity,
        activeTab: BrowserTab?,
        extraContext: String = "",
        interactiveElements: String = "",
        agentMemory: List<String> = emptyList(),
        stepNumber: Int = 1
    ): String =
        buildString {
            append("You are Steroids on Chrome, an autonomous multi-step browser agent built into Chrome on Steroids. ")
            append("You can chain multiple browser actions (clicking buttons, typing, scrolling, navigating) until the user's goal is completely done.\n")
            append("Respond ONLY with a single raw JSON object (no markdown fences, no extra text):\n")
            append("{\"action\":\"click_element|type_text|open_url|search|go_back|go_forward|reload|new_tab|new_incognito_tab|close_tab|scroll_down|scroll_up|fullscreen|view_source|open_history|open_bookmarks|open_downloads|open_settings|finish|stop_agent|reply\",\"value\":\"element id/label OR url OR query\",\"text\":\"text to type when action=type_text\",\"done\":true|false,\"speak\":\"Short friendly plain-text update or final reply\"}\n")
            append("Rules:\n")
            append("- Set \"done\": false if more steps are needed after this action (e.g., you opened a site and still need to click or search on it).\n")
            append("- Set \"done\": true and use action=\"finish\" (or \"reply\") ONLY when the entire request is complete, or if you need to answer a question without clicking anything.\n")
            append("- NEVER repeat the exact same action that already succeeded in Previous Actions below.\n")
            append("- To click a button/link/tab on the current page, use action=\"click_element\" with \"value\" set to the numeric id from Interactive Elements.\n")
            append("- To type into a search/input box on the current page, use action=\"type_text\", \"value\"=element id (or empty), \"text\"=what to type.\n")
            append("Current step: $stepNumber\n")
            append("Active tab URL: ${activeTab?.url.orEmpty()}\n")
            append("Active tab title: ${activeTab?.title.orEmpty()}\n")
            append("Default search engine: ${ChromePrefs.getSearchEngine(host).displayName}")
            if (agentMemory.isNotEmpty()) {
                append("\n\nPrevious Actions / Memory:\n")
                agentMemory.takeLast(12).forEach { append("- $it\n") }
            }
            if (interactiveElements.isNotBlank()) {
                append("\n\nInteractive Elements on current page:\n$interactiveElements")
            }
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
                val action = obj.optString("action", "reply").ifBlank { "reply" }.lowercase(Locale.US)
                val value = obj.optString("value", "")
                val extra = obj.optString("text", "")
                val speak = obj.optString("speak", obj.optString("reply", "Done.")).trim()
                val isTerminalAction = action in listOf("reply", "finish", "stop_agent", "done")
                val done = if (obj.has("done")) obj.optBoolean("done", isTerminalAction) else isTerminalAction
                return AgentDirective(action, value, speak.ifBlank { "Done." }, extra, done = done || isTerminalAction)
            }
        }
        return AgentDirective("reply", "", cleaned.ifBlank { "Done." }, done = true)
    }

    fun isTerminalAction(action: String): Boolean =
        action.lowercase(Locale.US) in listOf("reply", "finish", "stop_agent", "done")
}
