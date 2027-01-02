package com.frostysys.chrome.ai

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.model.AiModelBinding
import com.frostysys.chrome.model.TriggerStep
import com.frostysys.chrome.model.WebAiApiConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import java.lang.ref.WeakReference

/**
 * Shared DOM automation engine for:
 *  - Replaying `.str` Trigger step sequences on any live WebView
 *  - Generating robust CSS selectors during interactive Click & Show recording
 *  - Running `.stra` Web AI API bridge completions (either in a hidden background WebView
 *    or visibly inside the active MainActivity tab when "Seen" mode is enabled!)
 */
object WebAutomationEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val completionMutex = Mutex()
    private var activeBrowserRef: WeakReference<ActiveBrowserHost>? = null
    private val bgWebViews = mutableMapOf<String, WebView>()
    private val loadedUrls = mutableMapOf<String, String>()

    interface ActiveBrowserHost {
        fun getVisibleWebViewForBridge(): WebView?
        fun loadUrlInVisibleTab(url: String)
    }

    fun registerActiveBrowserHost(host: ActiveBrowserHost?) {
        activeBrowserRef = if (host == null) null else WeakReference(host)
    }

    /** Builds the JS snippet that installs a click recorder returning CSS selector + label via CosPageBridge. */
    fun buildRecorderScript(): String = """
        (function(){
          if (window.__cosRecorderInstalled) { window.__cosRecorderActive = true; return 'already'; }
          window.__cosRecorderInstalled = true;
          window.__cosRecorderActive = true;
          function cssEscapeSafe(s){
            try { return CSS.escape(s); } catch(e) { return String(s).replace(/([^a-zA-Z0-9_-])/g, '\\$1'); }
          }
          function buildSelector(el){
            if (!el || el.nodeType !== 1) return '';
            if (el.id) return '#' + cssEscapeSafe(el.id);
            var testId = el.getAttribute('data-testid') || el.getAttribute('data-test-id') || el.getAttribute('aria-label');
            if (testId && testId.length < 72 && !testId.includes('"')) {
              var attrName = el.getAttribute('data-testid') ? 'data-testid' : (el.getAttribute('data-test-id') ? 'data-test-id' : 'aria-label');
              var cand = el.tagName.toLowerCase() + '[' + attrName + '="' + testId + '"]';
              try { if (document.querySelectorAll(cand).length === 1) return cand; } catch(e){}
            }
            var parts = [];
            var cur = el;
            for (var depth = 0; depth < 6 && cur && cur.nodeType === 1 && cur !== document.body; depth++) {
              var tag = cur.tagName.toLowerCase();
              if (cur.id) { parts.unshift('#' + cssEscapeSafe(cur.id)); break; }
              var sib = cur, idx = 1;
              while ((sib = sib.previousElementSibling) != null) {
                if (sib.tagName === cur.tagName) idx++;
              }
              var sameCount = 0;
              if (cur.parentElement) {
                for (var k = 0; k < cur.parentElement.children.length; k++) {
                  if (cur.parentElement.children[k].tagName === cur.tagName) sameCount++;
                }
              }
              parts.unshift(sameCount > 1 ? (tag + ':nth-of-type(' + idx + ')') : tag);
              cur = cur.parentElement;
            }
            return parts.join(' > ');
          }
          function getLabel(el){
            var t = (el.getAttribute('aria-label') || el.innerText || el.value || el.getAttribute('placeholder') || el.getAttribute('title') || el.tagName || '').replace(/\s+/g,' ').trim();
            return t.slice(0, 60);
          }
          function flashHighlight(el){
            try {
              var prevOutline = el.style.outline;
              var prevOffset = el.style.outlineOffset;
              el.style.outline = '3px solid #22D3EE';
              el.style.outlineOffset = '2px';
              setTimeout(function(){ el.style.outline = prevOutline; el.style.outlineOffset = prevOffset; }, 900);
            } catch(e){}
          }
          document.addEventListener('click', function(ev){
            if (!window.__cosRecorderActive) return;
            var el = ev.target;
            var clickable = el && el.closest ? (el.closest('button,a,input,textarea,[contenteditable="true"],[role="button"],[role="menuitem"],[role="option"],[role="tab"],select') || el) : el;
            if (!clickable) return;
            flashHighlight(clickable);
            var sel = buildSelector(clickable);
            var lbl = getLabel(clickable);
            var tag = (clickable.tagName || '').toLowerCase();
            var isInput = (tag === 'input' || tag === 'textarea' || clickable.isContentEditable === true);
            if (window.CosPageBridge && window.CosPageBridge.onElementRecorded) {
              window.CosPageBridge.onElementRecorded(sel, lbl, isInput);
            }
          }, true);
          return 'ok';
        })();
    """.trimIndent()

    fun disableRecorder(webView: WebView?) {
        runCatching { webView?.evaluateJavascript("window.__cosRecorderActive = false;", null) }
    }

    /** Executes a single click on a CSS selector inside a WebView. */
    suspend fun clickSelector(wv: WebView, selector: String): Boolean {
        if (selector.isBlank()) return false
        val qSel = JSONObject.quote(selector)
        val js = """
            (function(sel){
              try {
                var el = document.querySelector(sel);
                if (!el) return 'not_found';
                el.scrollIntoView({behavior:'auto', block:'center'});
                try { el.focus(); } catch(e){}
                el.dispatchEvent(new MouseEvent('pointerdown', {bubbles:true, cancelable:true}));
                el.dispatchEvent(new MouseEvent('mousedown', {bubbles:true, cancelable:true}));
                el.dispatchEvent(new MouseEvent('mouseup', {bubbles:true, cancelable:true}));
                el.click();
                return 'ok';
              } catch(e) { return 'err:' + e.message; }
            })($qSel);
        """.trimIndent()
        return evalJs(wv, js).contains("ok")
    }

    /**
     * Types text into either standard `<input>`, `<textarea>`, or React/ProseMirror `contenteditable` boxes.
     */
    suspend fun typeIntoSelector(wv: WebView, selector: String, text: String): Boolean {
        if (selector.isBlank()) return false
        val qSel = JSONObject.quote(selector)
        val qText = JSONObject.quote(text)
        val js = """
            (function(sel, val){
              try {
                var el = document.querySelector(sel);
                if (!el) return 'not_found';
                el.scrollIntoView({behavior:'auto', block:'center'});
                el.focus();
                var tag = (el.tagName || '').toLowerCase();
                if (tag === 'textarea') {
                  var taSetter = Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, 'value');
                  if (taSetter && taSetter.set) taSetter.set.call(el, val); else el.value = val;
                  el.dispatchEvent(new Event('input', {bubbles:true}));
                  el.dispatchEvent(new Event('change', {bubbles:true}));
                  return 'ok';
                } else if (tag === 'input') {
                  var inSetter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                  if (inSetter && inSetter.set) inSetter.set.call(el, val); else el.value = val;
                  el.dispatchEvent(new Event('input', {bubbles:true}));
                  el.dispatchEvent(new Event('change', {bubbles:true}));
                  return 'ok';
                } else if (el.isContentEditable) {
                  try { document.execCommand('selectAll', false, null); } catch(e){}
                  var okExec = false;
                  try { okExec = document.execCommand('insertText', false, val); } catch(e){}
                  if (!okExec || (el.innerText || '').trim().length === 0) {
                    el.innerText = val;
                    el.dispatchEvent(new InputEvent('input', {bubbles:true, inputType:'insertText', data:val}));
                  }
                  return 'ok';
                }
                el.value = val;
                el.dispatchEvent(new Event('input', {bubbles:true}));
                return 'ok';
              } catch(e) { return 'err:' + e.message; }
            })($qSel, $qText);
        """.trimIndent()
        return evalJs(wv, js).contains("ok")
    }

    /** Replays a sequence of recorded TriggerSteps on a visible or background WebView. */
    suspend fun replaySteps(wv: WebView, steps: List<TriggerStep>): Int {
        var executed = 0
        for (step in steps) {
            when (step.type) {
                "wait" -> delay(step.delayMs.coerceIn(100L, 6000L))
                "type" -> {
                    if (typeIntoSelector(wv, step.selector, step.value)) executed++
                    delay(step.delayMs.coerceIn(150L, 3000L))
                }
                else -> {
                    if (clickSelector(wv, step.selector)) executed++
                    delay(step.delayMs.coerceIn(200L, 4000L))
                }
            }
        }
        return executed
    }

    /** Checks if a CSS selector is currently present and visible on screen. */
    private suspend fun isVisible(wv: WebView, selector: String): Boolean {
        if (selector.isBlank()) return false
        val qSel = JSONObject.quote(selector)
        val js = """
            (function(sel){
              try {
                var el = document.querySelector(sel);
                if (!el) return '0';
                var st = window.getComputedStyle(el);
                if (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity) === 0) return '0';
                var r = el.getBoundingClientRect();
                return (r.width > 2 && r.height > 2) ? '1' : '0';
              } catch(e) { return '0'; }
            })($qSel);
        """.trimIndent()
        return evalJs(wv, js) == "1"
    }

    private suspend fun countSelector(wv: WebView, selector: String): Int {
        if (selector.isBlank()) return 0
        val qSel = JSONObject.quote(selector)
        return evalJs(wv, "(function(s){try{return String(document.querySelectorAll(s).length);}catch(e){return '0';}})($qSel);").toIntOrNull() ?: 0
    }

    private suspend fun clickLastMatching(wv: WebView, selector: String): Boolean {
        if (selector.isBlank()) return false
        val qSel = JSONObject.quote(selector)
        val js = """
            (function(sel){
              try {
                var list = document.querySelectorAll(sel);
                if (!list || list.length === 0) return '0';
                var el = list[list.length - 1];
                el.scrollIntoView({behavior:'auto', block:'center'});
                el.click();
                return '1';
              } catch(e) { return '0'; }
            })($qSel);
        """.trimIndent()
        return evalJs(wv, js) == "1"
    }

    private suspend fun extractLastPageText(wv: WebView): String {
        val js = "(function(){try{var t=(document.body&&document.body.innerText)||'';return t.trim();}catch(e){return '';}})();"
        return evalJs(wv, js)
    }

    /**
     * Installs a JS-level clipboard interceptor inside the WebView BEFORE clicking Send/Copy.
     * Because Android WebView often blocks navigator.clipboard.writeText and execCommand('copy')
     * from synthetic clicks (or unfocused background WebViews), capturing the text directly in JS
     * bypasses OS clipboard restrictions and returns exact raw Markdown/code reliably.
     */
    private suspend fun installClipboardHook(wv: WebView) {
        val js = """
            (function(){
              window.__cosCapturedCopy = '';
              window.__cosCapturedCopyAt = 0;
              function record(txt) {
                if (typeof txt === 'string' && txt.trim().length > 0) {
                  window.__cosCapturedCopy = txt;
                  window.__cosCapturedCopyAt = Date.now();
                  try {
                    if (window.CosAiBridge && typeof CosAiBridge.onCapturedCopy === 'function') {
                      CosAiBridge.onCapturedCopy(txt);
                    }
                  } catch(e){}
                }
              }
              if (window.__cosClipboardHookInstalled) return 'already';
              window.__cosClipboardHookInstalled = true;
              try {
                if (navigator.clipboard) {
                  var origWriteText = navigator.clipboard.writeText ? navigator.clipboard.writeText.bind(navigator.clipboard) : null;
                  var wrappedWriteText = function(text) {
                    record(String(text || ''));
                    if (origWriteText) {
                      try { return origWriteText(text).catch(function(){ return Promise.resolve(); }); }
                      catch(e){ return Promise.resolve(); }
                    }
                    return Promise.resolve();
                  };
                  try { navigator.clipboard.writeText = wrappedWriteText; } catch(e) {
                    try { Object.defineProperty(navigator.clipboard, 'writeText', { value: wrappedWriteText, configurable: true }); } catch(e2){}
                  }
                  if (navigator.clipboard.write) {
                    var origWrite = navigator.clipboard.write.bind(navigator.clipboard);
                    var wrappedWrite = function(items) {
                      try {
                        if (items && items.length && items[0].getType) {
                          items[0].getType('text/plain').then(function(blob){ return blob.text(); }).then(record).catch(function(){});
                        }
                      } catch(e){}
                      try { return origWrite(items).catch(function(){ return Promise.resolve(); }); }
                      catch(e){ return Promise.resolve(); }
                    };
                    try { navigator.clipboard.write = wrappedWrite; } catch(e){}
                  }
                }
              } catch(e){}
              try {
                var origExec = document.execCommand ? document.execCommand.bind(document) : null;
                document.execCommand = function(cmd, showUi, val) {
                  if (String(cmd || '').toLowerCase() === 'copy') {
                    try {
                      var sel = window.getSelection && window.getSelection().toString();
                      if (sel && sel.trim().length > 0) record(sel);
                      var ae = document.activeElement;
                      if (ae && (ae.tagName === 'TEXTAREA' || ae.tagName === 'INPUT') && ae.value) record(ae.value);
                    } catch(e){}
                  }
                  try { return origExec ? origExec(cmd, showUi, val) : true; } catch(e){ return true; }
                };
              } catch(e){}
              document.addEventListener('copy', function(ev){
                try {
                  var dt = ev.clipboardData && ev.clipboardData.getData && ev.clipboardData.getData('text/plain');
                  if (dt && dt.trim().length > 0) record(dt);
                  else {
                    var sel = window.getSelection && window.getSelection().toString();
                    if (sel && sel.trim().length > 0) record(sel);
                  }
                } catch(e){}
              }, true);
              return 'installed';
            })();
        """.trimIndent()
        evalJs(wv, js)
    }

    private suspend fun readCapturedCopy(wv: WebView): String =
        evalJs(wv, "(function(){try{return window.__cosCapturedCopy||'';}catch(e){return '';}})();")

    /**
     * Extracts the latest assistant response directly from semantic chat DOM containers,
     * preserving fenced code blocks (`<pre><code>`) even if clipboard copy is blocked.
     */
    private suspend fun extractStructuredAssistantReply(wv: WebView): String {
        val js = """
            (function(){
              try {
                var selectors = [
                  '[data-message-author-role="assistant"]',
                  'message-content',
                  '.model-response-text',
                  '[data-testid*="assistant"]',
                  '[data-testid*="message-content"]',
                  '.markdown',
                  '.prose',
                  'article'
                ];
                var best = null;
                for (var s = 0; s < selectors.length; s++) {
                  var list = document.querySelectorAll(selectors[s]);
                  if (list && list.length > 0) {
                    var candidate = list[list.length - 1];
                    var txt = (candidate.innerText || '').trim();
                    if (txt.length > 2) { best = candidate; break; }
                  }
                }
                if (!best) return '';
                var clone = best.cloneNode(true);
                // Strip noisy UI buttons/toolbars inside message container
                var junk = clone.querySelectorAll('button, [role="toolbar"], svg, .sr-only, nav');
                for (var j = 0; j < junk.length; j++) junk[j].remove();
                // Convert <pre> blocks to fenced markdown
                var pres = clone.querySelectorAll('pre');
                for (var p = 0; p < pres.length; p++) {
                  var codeEl = pres[p].querySelector('code');
                  var cls = (codeEl && codeEl.className) || '';
                  var lm = cls.match(/language-([a-zA-Z0-9_+-]+)/);
                  var lang = lm ? lm[1] : '';
                  var codeTxt = (codeEl ? codeEl.textContent : pres[p].textContent) || '';
                  pres[p].textContent = '\n```' + lang + '\n' + codeTxt.replace(/\n+$/,'') + '\n```\n';
                }
                return (clone.innerText || clone.textContent || '').replace(/\n{3,}/g, '\n\n').trim();
              } catch(e) { return ''; }
            })();
        """.trimIndent()
        return evalJs(wv, js)
    }

    private suspend fun countAssistantContainers(wv: WebView): Int {
        val js = """
            (function(){
              var selectors = ['[data-message-author-role="assistant"]','message-content','.model-response-text','.markdown','.prose','article'];
              for (var i = 0; i < selectors.length; i++) {
                var n = document.querySelectorAll(selectors[i]).length;
                if (n > 0) return String(n);
              }
              return '0';
            })();
        """.trimIndent()
        return evalJs(wv, js).toIntOrNull() ?: 0
    }

    private suspend fun evalJs(wv: WebView, script: String): String = withContext(Dispatchers.Main) {
        val def = CompletableDeferred<String>()
        runCatching {
            wv.evaluateJavascript(script) { raw ->
                val decoded = runCatching {
                    if (raw == null || raw == "null") ""
                    else JSONTokener(raw).nextValue()?.toString().orEmpty()
                }.getOrDefault("")
                if (!def.isCompleted) def.complete(decoded)
            }
        }.onFailure {
            if (!def.isCompleted) def.complete("")
        }
        withTimeoutOrNull(5_000L) { def.await() }.orEmpty()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun obtainBridgeWebView(ctx: Context, config: WebAiApiConfig, useVisible: Boolean): Pair<WebView, Boolean> = withContext(Dispatchers.Main) {
        val host = activeBrowserRef?.get()
        if (useVisible && host != null) {
            val existing = host.getVisibleWebViewForBridge()
            if (existing != null) {
                val curUrl = existing.url.orEmpty()
                val targetHost = runCatching { android.net.Uri.parse(config.siteUrl).host.orEmpty() }.getOrDefault("")
                val onRightSite = targetHost.isNotBlank() && curUrl.contains(targetHost, ignoreCase = true)
                if (!onRightSite) {
                    host.loadUrlInVisibleTab(config.siteUrl)
                    delay(2_600L)
                }
                return@withContext (existing to true)
            }
        }
        val appCtx = ctx.applicationContext
        val wv = bgWebViews.getOrPut(config.id) {
            WebView(appCtx).apply {
                com.frostysys.chrome.util.HardenedWebViewFactory.configure(
                    webView = this,
                    ctx = appCtx,
                    isIncognito = false,
                    allowJs = true,
                    allowDomStorage = true,
                    allowThirdPartyCookies = ChromePrefs.isThirdPartyCookiesEnabled(appCtx),
                    stripWvMarker = true
                )
                settings.loadsImagesAutomatically = true
                CookieManager.getInstance().setAcceptCookie(true)
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun onReceivedSslError(
                        view: WebView?,
                        handler: android.webkit.SslErrorHandler?,
                        error: android.net.http.SslError?
                    ) {
                        handler?.cancel()
                    }
                }
            }
        }
        val last = loadedUrls[config.id].orEmpty()
        if (last.isBlank() || wv.url.isNullOrBlank()) {
            val loadDone = CompletableDeferred<Unit>()
            wv.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!loadDone.isCompleted) loadDone.complete(Unit)
                }
            }
            wv.loadUrl(config.siteUrl)
            loadedUrls[config.id] = config.siteUrl
            withTimeoutOrNull(18_000L) { loadDone.await() }
            delay(1_200L)
        }
        wv to false
    }

    /**
     * Runs an OpenAI-compatible chat completion directly through a saved `.stra` Web AI API config!
     */
    suspend fun runWebAiCompletion(
        ctx: Context,
        config: WebAiApiConfig,
        requestedModel: String?,
        prompt: String,
        timeoutMs: Long = 90_000L
    ): Result<String> = completionMutex.withLock {
        runCatching {
            require(config.siteUrl.startsWith("http")) { "Invalid AI website URL in ${config.name}" }
            require(config.inputSelector.isNotBlank() && config.sendSelector.isNotBlank()) {
                "${config.name} is missing recorded input/send selectors."
            }
            val useVisible = ChromePrefs.isLocalAiShowBrowser(ctx) || !config.runInBackground
            val (wv, _) = obtainBridgeWebView(ctx, config, useVisible)

            // 1. Optional new chat/tab sequence
            if (config.openNewChatEachRequest && config.newChatSteps.isNotEmpty()) {
                replaySteps(wv, config.newChatSteps)
                delay(900L)
            }

            // 2. Switch model via recorded dropdown -> option if requested
            val binding: AiModelBinding? = if (!requestedModel.isNullOrBlank()) {
                config.models.firstOrNull { it.apiName.equals(requestedModel, true) }
            } else null
            if (binding != null && binding.dropdownSelector.isNotBlank() && binding.optionSelector.isNotBlank()) {
                clickSelector(wv, binding.dropdownSelector)
                delay(450L)
                clickSelector(wv, binding.optionSelector)
                delay(450L)
            }

            // Always install our JS clipboard interceptor BEFORE interacting with the page
            installClipboardHook(wv)

            val beforeText = extractLastPageText(wv)
            val beforeAssistantText = extractStructuredAssistantReply(wv)
            val beforeAssistantCount = countAssistantContainers(wv)
            val beforeCopyCount = if (config.copySelector.isNotBlank()) countSelector(wv, config.copySelector) else 0

            // 3. Type prompt into recorded text box
            val typed = typeIntoSelector(wv, config.inputSelector, prompt)
            if (!typed) {
                throw IllegalStateException("Could not find recorded prompt input on ${config.name}.")
            }
            delay(350L)

            // 4. Click Send button
            val sent = clickSelector(wv, config.sendSelector)
            if (!sent) {
                throw IllegalStateException("Could not find recorded Send button on ${config.name}.")
            }

            // 5. Wait for generation start & finish (Stop disappears / Copy appears / DOM stabilizes)
            val startAt = System.currentTimeMillis()
            var sawStop = false
            var lastSnapshot = beforeText
            var lastAssistantSnapshot = beforeAssistantText
            var stableTicks = 0
            delay(1_200L)

            while (System.currentTimeMillis() - startAt < timeoutMs) {
                val stopVisible = config.stopSelector.isNotBlank() && isVisible(wv, config.stopSelector)
                if (stopVisible) sawStop = true

                val curCopyCount = if (config.copySelector.isNotBlank()) countSelector(wv, config.copySelector) else 0
                val curText = extractLastPageText(wv)
                val curAssistant = extractStructuredAssistantReply(wv)
                val changedFromBefore = curText != beforeText && curText.length > beforeText.length + 2
                val assistantChanged = curAssistant.isNotBlank() && curAssistant != beforeAssistantText

                if ((changedFromBefore || assistantChanged) && curText == lastSnapshot && curAssistant == lastAssistantSnapshot) {
                    stableTicks++
                } else {
                    stableTicks = 0
                    lastSnapshot = curText
                    lastAssistantSnapshot = curAssistant
                }

                val finishedByStop = sawStop && !stopVisible && (changedFromBefore || assistantChanged) && stableTicks >= 2
                val finishedByCopy = config.copySelector.isNotBlank() && curCopyCount > beforeCopyCount && !stopVisible && stableTicks >= 2
                val finishedByStable = !stopVisible && (changedFromBefore || assistantChanged) && stableTicks >= 4

                if (finishedByStop || finishedByCopy || finishedByStable) {
                    break
                }
                delay(650L)
            }

            // 6. 3-Layer Extraction with progressive retry backoff (1s -> 2s -> 3s -> 4s -> 5s -> 5s...):
            //    (a) JS clipboard interceptor (works even when Android WebView blocks OS clipboard!)
            //    (b) Native Android ClipboardManager
            //    (c) Clean structured DOM assistant reply (after copy retries fail or when no copy button exists)
            if (config.copySelector.isNotBlank()) {
                val cm = withContext(Dispatchers.Main) {
                    ctx.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                }
                val copyDeadline = maxOf(startAt + timeoutMs, System.currentTimeMillis() + 180_000L)
                var attempt = 0
                while (System.currentTimeMillis() < copyDeadline) {
                    attempt++
                    installClipboardHook(wv)
                    val sentinel = "__COS_CLIP_${System.currentTimeMillis()}_${attempt}__"
                    withContext(Dispatchers.Main) {
                        runCatching { cm.setPrimaryClip(ClipData.newPlainText("cos_sentinel", sentinel)) }
                    }
                    val clickedCopy = clickLastMatching(wv, config.copySelector)
                    if (clickedCopy) {
                        delay(550L)
                        // Layer 1: JS clipboard hook (exact raw markdown, zero OS restrictions)
                        val hooked = readCapturedCopy(wv).trim()
                        if (hooked.isNotBlank() && hooked != sentinel) {
                            return@runCatching hooked
                        }
                        // Layer 2: Native Android clipboard
                        val txt = withContext(Dispatchers.Main) {
                            runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty() }.getOrDefault("")
                        }.trim()
                        if (txt.isNotBlank() && txt != sentinel) {
                            return@runCatching txt
                        }
                    }
                    // Layer 3: After 3 failed copy attempts, accept a clean, stabilized structured DOM reply
                    if (attempt >= 3) {
                        val stopVisible = config.stopSelector.isNotBlank() && isVisible(wv, config.stopSelector)
                        if (!stopVisible) {
                            val structured = extractStructuredAssistantReply(wv).trim()
                            val curCount = countAssistantContainers(wv)
                            if (structured.isNotBlank() && (structured != beforeAssistantText || curCount > beforeAssistantCount)) {
                                return@runCatching structured
                            }
                        }
                    }
                    val waitSec = minOf(attempt, 5)
                    delay(waitSec * 1_000L)
                }
            }

            // Fallback when no copySelector is set or copy timed out: prefer structured Markdown DOM reply
            val structuredFinal = extractStructuredAssistantReply(wv).trim()
            if (structuredFinal.isNotBlank() && structuredFinal != beforeAssistantText) {
                return@runCatching structuredFinal
            }
            val finalText = extractLastPageText(wv)
            val reply = extractAssistantDelta(beforeText, finalText, prompt)
            if (reply.isBlank()) throw IllegalStateException("Timed out waiting for response from ${config.name}.")
            reply
        }
    }

    private fun extractAssistantDelta(before: String, after: String, prompt: String): String {
        if (after.isBlank()) return ""
        val afterPrompt = if (prompt.isNotBlank()) {
            val idx = after.lastIndexOf(prompt.take(36))
            if (idx >= 0) after.substring(idx + prompt.take(36).length).trim() else after
        } else after
        val cleaned = if (before.isNotBlank() && afterPrompt.startsWith(before.take(40))) {
            afterPrompt.removePrefix(before).trim()
        } else afterPrompt
        return cleaned.trim()
    }

    fun releaseBackgroundWebViews() {
        mainHandler.post {
            bgWebViews.values.forEach { runCatching { it.destroy() } }
            bgWebViews.clear()
            loadedUrls.clear()
        }
    }
}
