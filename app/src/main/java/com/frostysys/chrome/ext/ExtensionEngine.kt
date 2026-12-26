package com.frostysys.chrome.ext

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.model.ChromeExtension
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale

/**
 * Runtime engine for executing Chrome, Edge, Opera, and Firefox WebExtensions inside Android WebView:
 *  - Byte-0 HTML injection of chrome.* / browser.* API shim & responsive viewport before ANY extension script runs
 *  - Firefox vs Chromium identity spoofing based on extension source
 *  - Synthetic background HTML harness for MV2 scripts & MV3 service workers (including ES modules)
 *  - Match-pattern evaluation (<all_urls>, scheme/host/path globs) & SPA re-injection
 *  - Built-in YouTube AdBlock & SponsorBlock runtime helpers when matching extensions are installed
 *  - Store helper scripts for Chrome Web Store, Firefox Add-ons, Edge Add-ons, and Opera Add-ons
 */
object ExtensionEngine {
    const val EXT_ORIGIN_SCHEME = "https"
    const val EXT_ORIGIN_HOST_PREFIX = "cos-ext-"
    const val EXT_ORIGIN_HOST_SUFFIX = ".local"

    fun baseOriginFor(extId: String): String =
        "$EXT_ORIGIN_SCHEME://$EXT_ORIGIN_HOST_PREFIX$extId$EXT_ORIGIN_HOST_SUFFIX"

    fun matchesExtensionOrigin(url: String?, extId: String): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith(baseOriginFor(extId), ignoreCase = true)
    }

    /**
     * Intercept requests targeting an extension's local virtual origin and stream safely from disk.
     * For HTML documents, injects the responsive viewport meta tag, clean base styling, and the
     * full chrome.* / browser.* API shim at byte-0 BEFORE any extension <script> runs!
     */
    fun interceptExtensionResource(
        ctx: Context,
        extId: String,
        uri: Uri,
        extObj: ChromeExtension? = null,
        activeUrl: String = ""
    ): WebResourceResponse? {
        val extDir = ExtensionStore.extensionDir(ctx, extId)
        val rawPath = uri.path.orEmpty().trimStart('/').ifBlank { return null }
        val ext = extObj ?: ExtensionStore.get(ctx, extId)

        // Synthetic background harness HTML for MV2 background.scripts & MV3 service_worker
        if (rawPath == "__cos_background__.html" && ext != null) {
            val shim = buildChromeApiShimJs(ctx, ext, activeUrl, contextKind = "background")
            val scriptTags = buildString {
                for (bgRel in ext.backgroundScripts) {
                    val safe = "/" + bgRel.trimStart('/')
                    if (ext.backgroundIsModule) {
                        append("<script type=\"module\" src=\"$safe\"></script>\n")
                    } else {
                        append("<script src=\"$safe\"></script>\n")
                    }
                }
            }
            val html = """
                <!DOCTYPE html><html><head><meta charset="utf-8">
                <script>$shim</script>
                </head><body>
                $scriptTags
                </body></html>
            """.trimIndent()
            return WebResourceResponse(
                "text/html",
                "utf-8",
                200,
                "OK",
                mapOf("Access-Control-Allow-Origin" to "*", "Cache-Control" to "no-cache"),
                ByteArrayInputStream(html.toByteArray(Charsets.UTF_8))
            )
        }

        val target = File(extDir, rawPath)
        val canonicalRoot = extDir.canonicalPath + File.separator
        if (!target.canonicalPath.startsWith(canonicalRoot) || !target.isFile) {
            return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), "".byteInputStream())
        }
        val extName = target.extension.lowercase(Locale.US)
        val headers = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Cache-Control" to "no-cache"
        )

        // Byte-0 HTML injection prevents blank popups/options caused by async evaluateJavascript timing!
        if ((extName == "html" || extName == "htm") && ext != null) {
            val originalHtml = runCatching { target.readText(Charsets.UTF_8) }.getOrNull()
            if (originalHtml != null) {
                val contextKind = if (rawPath == ext.backgroundPage.trimStart('/')) "background" else "popup"
                val shim = buildChromeApiShimJs(ctx, ext, activeUrl, contextKind = contextKind)
                val injectedHead = """
                    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=3.0, user-scalable=yes">
                    <style id="cos-ext-viewport-fix">
                      html, body { max-width: 100vw !important; min-width: 0 !important; box-sizing: border-box !important; overflow-x: auto; -webkit-text-size-adjust: 100%; }
                      *, *::before, *::after { box-sizing: border-box; }
                      img, svg, canvas, video { max-width: 100%; height: auto; }
                    </style>
                    <script>$shim</script>
                """.trimIndent()
                val headMatch = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(originalHtml)
                val htmlMatch = Regex("<html[^>]*>", RegexOption.IGNORE_CASE).find(originalHtml)
                val patchedHtml = when {
                    headMatch != null ->
                        originalHtml.replaceRange(headMatch.range, "${headMatch.value}\n$injectedHead\n")
                    htmlMatch != null ->
                        originalHtml.replaceRange(htmlMatch.range, "${htmlMatch.value}<head>$injectedHead</head>")
                    else -> "<!DOCTYPE html><html><head>$injectedHead</head><body>$originalHtml</body></html>"
                }
                return WebResourceResponse(
                    "text/html",
                    "utf-8",
                    200,
                    "OK",
                    headers,
                    ByteArrayInputStream(patchedHtml.toByteArray(Charsets.UTF_8))
                )
            }
        }

        val mime = when (extName) {
            "html", "htm" -> "text/html"
            "js", "mjs", "cjs" -> "application/javascript"
            "css" -> "text/css"
            "json" -> "application/json"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "ico" -> "image/x-icon"
            "wasm" -> "application/wasm"
            "woff2" -> "font/woff2"
            "woff" -> "font/woff"
            "ttf" -> "font/ttf"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extName) ?: "application/octet-stream"
        }
        return WebResourceResponse(mime, "utf-8", 200, "OK", headers, FileInputStream(target))
    }

    /** Evaluate Chrome/Firefox extension URL match pattern (`<all_urls>`, host wildcards, path globs). */
    fun matchesPattern(url: String, pattern: String): Boolean {
        val p = pattern.trim()
        if (p == "<all_urls>") {
            return url.startsWith("http://", true) || url.startsWith("https://", true) || url.startsWith("file://", true)
        }
        val m = Regex("^(\\*|https?|file)://([^/]*)(/.*)$", RegexOption.IGNORE_CASE).find(p) ?: return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        val path = (uri.encodedPath ?: "/") + (uri.encodedQuery?.let { "?$it" } ?: "")

        val pScheme = m.groupValues[1].lowercase(Locale.US)
        val pHost = m.groupValues[2].lowercase(Locale.US)
        val pPath = m.groupValues[3]

        val schemeOk = if (pScheme == "*") (scheme == "http" || scheme == "https") else scheme == pScheme
        if (!schemeOk) return false

        val hostOk = when {
            pHost == "*" -> true
            pHost.startsWith("*.") -> {
                val base = pHost.removePrefix("*.")
                host == base || host.endsWith(".$base")
            }
            else -> host == pHost
        }
        if (!hostOk) return false

        val pathRegex = Regex("^" + pPath.split("*").joinToString(".*") { Regex.escape(it) } + "$")
        return pathRegex.matches(path) || (pPath == "/*" && path.isEmpty())
    }

    /** Inject matching enabled extensions' CSS & JS content scripts into the active WebView. */
    fun injectContentScripts(ctx: Context, webView: WebView?, url: String, runAtPhase: String) {
        if (webView == null || !ChromePrefs.isExtensionsEnabled(ctx)) return
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return
        val enabled = ExtensionStore.list(ctx).filter { it.enabled }
        if (enabled.isEmpty()) return

        // Ensure persistent background hosts are running for messaging
        ExtensionBackgroundHost.ensureAllRunning(ctx)

        for (ext in enabled) {
            val matching = ext.contentScripts.filter { cs ->
                val phaseMatches = when (runAtPhase) {
                    "document_start" -> cs.runAt == "document_start"
                    else -> cs.runAt != "document_start"
                }
                phaseMatches &&
                    cs.matches.any { matchesPattern(url, it) } &&
                    cs.excludeMatches.none { matchesPattern(url, it) }
            }
            if (matching.isEmpty()) continue

            val extDir = ExtensionStore.extensionDir(ctx, ext.id)
            val shim = buildChromeApiShimJs(ctx, ext, url, contextKind = "content")
            webView.evaluateJavascript(shim, null)

            for (cs in matching) {
                for (cssRel in cs.cssFiles) {
                    val cssFile = File(extDir, cssRel)
                    if (!cssFile.isFile) continue
                    val cssText = runCatching { cssFile.readText(Charsets.UTF_8) }.getOrNull() ?: continue
                    val cssQuoted = JSONObject.quote(cssText)
                    val idQuoted = JSONObject.quote("cos-ext-css-${ext.id}-${cssRel.hashCode()}")
                    webView.evaluateJavascript(
                        "(function(){try{var id=$idQuoted;if(document.getElementById(id))return;var s=document.createElement('style');s.id=id;s.textContent=$cssQuoted;(document.head||document.documentElement).appendChild(s);}catch(e){}})();",
                        null
                    )
                }
                for (jsRel in cs.jsFiles) {
                    val jsFile = File(extDir, jsRel)
                    if (!jsFile.isFile) continue
                    val jsText = runCatching { jsFile.readText(Charsets.UTF_8) }.getOrNull() ?: continue
                    val guardKey = JSONObject.quote("__cosRan_${ext.id}_${jsRel.hashCode()}_${url.substringBefore('#')}")
                    val wrapped = "(function(){try{if(window[$guardKey])return;window[$guardKey]=true;\n$jsText\n}catch(err){console.warn('[COS Ext ${ext.id}]',err);}})();"
                    webView.evaluateJavascript(wrapped, null)
                }
            }
        }

        // Enhanced YouTube AdBlock & SponsorBlock runtime helpers when matching extensions are installed
        if (url.contains("youtube.com", ignoreCase = true) && runAtPhase != "document_start") {
            if (ExtensionStore.hasAdblockExtension(ctx)) injectYouTubeAdBlockBoost(webView)
            if (ExtensionStore.hasSponsorBlockExtension(ctx)) injectYouTubeSponsorBlockBoost(webView)
        }
    }

    /** Boosts installed adblockers (uBlock Origin, AdGuard, AdBlock) on YouTube mobile & desktop players. */
    private fun injectYouTubeAdBlockBoost(webView: WebView) {
        val js = """
            (function(){
              if (window.__cosYtAdBlockActive) return;
              window.__cosYtAdBlockActive = true;
              var style = document.createElement('style');
              style.id = 'cos-yt-adblock-style';
              style.textContent = `
                ytd-banner-promo-renderer, ytd-ad-slot-renderer, ytd-in-feed-ad-layout-renderer,
                ytd-display-ad-renderer, ytd-companion-slot-renderer, ytd-promoted-sparkles-web-renderer,
                ytm-promoted-sparkles-web-renderer, ytm-promoted-video-renderer, ytm-companion-ad-renderer,
                #masthead-ad, #player-ads, .ytp-ad-overlay-container, .ytp-ad-message-container,
                ad-slot-renderer, .ad-showing .video-ads { display: none !important; visibility: hidden !important; }
              `;
              (document.head || document.documentElement).appendChild(style);
              function skipAds() {
                try {
                  var player = document.querySelector('#movie_player, .html5-video-player');
                  var video = document.querySelector('video');
                  var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                  if (isAd && video) {
                    video.muted = true;
                    if (isFinite(video.duration) && video.duration > 0) {
                      video.currentTime = video.duration;
                    }
                    video.playbackRate = 16;
                  }
                  var skipBtns = document.querySelectorAll('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, [class*="skip-button"]');
                  skipBtns.forEach(function(btn){ try { btn.click(); } catch(e){} });
                } catch(e){}
              }
              setInterval(skipAds, 650);
              skipAds();
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    /** Boosts SponsorBlock on YouTube using the native CORS-bypassing fetch proxy. */
    private fun injectYouTubeSponsorBlockBoost(webView: WebView) {
        val js = """
            (function(){
              if (window.__cosYtSponsorBlockActive) return;
              window.__cosYtSponsorBlockActive = true;
              var lastVid = '';
              var segments = [];
              function getVideoId() {
                try {
                  var u = new URL(location.href);
                  var v = u.searchParams.get('v');
                  if (v) return v;
                  var m = location.pathname.match(/\/shorts\/([a-zA-Z0-9_-]{11})/);
                  return m ? m[1] : '';
                } catch(e){ return ''; }
              }
              function loadSegments(vid) {
                if (!vid || vid === lastVid) return;
                lastVid = vid;
                segments = [];
                var api = 'https://sponsor.ajay.app/api/skipSegments?videoID=' + encodeURIComponent(vid) + '&categories=' + encodeURIComponent('["sponsor","selfpromo","interaction","intro","outro"]');
                try {
                  if (window.CosExtBridge && CosExtBridge.nativeFetch) {
                    var res = JSON.parse(CosExtBridge.nativeFetch(api, 'GET', '', 'application/json'));
                    if (res && res.ok && res.body) segments = JSON.parse(res.body) || [];
                  } else {
                    fetch(api).then(r => r.ok ? r.json() : []).then(d => { segments = d || []; }).catch(()=>{});
                  }
                } catch(e){}
              }
              function showSkipToast(label) {
                var old = document.getElementById('cos-sb-toast');
                if (old) old.remove();
                var d = document.createElement('div');
                d.id = 'cos-sb-toast';
                d.textContent = 'Skipped ' + label + ' (SponsorBlock)';
                d.style.cssText = 'position:fixed;bottom:78px;left:50%;transform:translateX(-50%);background:rgba(15,23,42,.92);color:#38bdf8;padding:8px 14px;border-radius:20px;font:600 12px sans-serif;z-index:2147483647;box-shadow:0 4px 16px rgba(0,0,0,.4);pointer-events:none;';
                document.body.appendChild(d);
                setTimeout(function(){ d.remove(); }, 2200);
              }
              setInterval(function(){
                var vid = getVideoId();
                if (vid && vid !== lastVid) loadSegments(vid);
                var v = document.querySelector('video');
                if (!v || !segments.length || v.paused) return;
                var t = v.currentTime;
                for (var i = 0; i < segments.length; i++) {
                  var seg = segments[i];
                  if (!seg.segment || seg.segment.length < 2) continue;
                  var s = seg.segment[0], e = seg.segment[1];
                  if (t >= s && t < e - 0.5) {
                    v.currentTime = e;
                    showSkipToast(seg.category || 'segment');
                    break;
                  }
                }
              }, 450);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    /** Backwards-compatible alias for Chrome Web Store + Firefox/Edge/Opera store helpers. */
    fun injectChromeWebStoreHelper(webView: WebView?, url: String) = injectStoreHelper(webView, url)

    fun injectStoreHelper(webView: WebView?, url: String) {
        if (webView == null) return
        val low = url.lowercase(Locale.US)
        when {
            low.contains("chromewebstore.google.com") || low.contains("chrome.google.com/webstore") ->
                injectCwsPatcher(webView)
            low.contains("addons.mozilla.org") ->
                injectAmoPatcher(webView)
            low.contains("microsoftedge.microsoft.com/addons") ->
                injectEdgePatcher(webView)
            low.contains("addons.opera.com") ->
                injectOperaPatcher(webView)
        }
    }

    private fun injectCwsPatcher(webView: WebView) {
        val js = """
            (function(){
              try {
                function extractId(href) {
                  var m = String(href || '').match(/\/detail\/(?:[^\/?#]+\/)?([a-p]{32})/i);
                  return m ? m[1].toLowerCase() : null;
                }
                function triggerInstall(id, btn) {
                  if (!id) return;
                  if (btn) { btn.textContent = 'Installing…'; btn.disabled = true; }
                  if (window.CosExtBridge && CosExtBridge.installFromStore) {
                    CosExtBridge.installFromStore(id);
                  } else if (window.CosExtBridge && CosExtBridge.installFromStoreUrl) {
                    CosExtBridge.installFromStoreUrl(location.href);
                  }
                }
                function patchCwsUi() {
                  var id = extractId(location.href);
                  if (!id) return;
                  var alerts = document.querySelectorAll('[role="alert"], [aria-live], div, section');
                  for (var i = 0; i < alerts.length; i++) {
                    var el = alerts[i];
                    if (el.children.length > 6) continue;
                    var txt = (el.innerText || '').toLowerCase();
                    if ((txt.indexOf('item currently unavailable') !== -1 || txt.indexOf('switch to chrome to install') !== -1 || txt.indexOf('browser is not supported') !== -1) && el.offsetHeight > 0 && el.offsetHeight < 140) {
                      el.style.display = 'none';
                    }
                  }
                  var btns = document.querySelectorAll('button, [role="button"]');
                  for (var j = 0; j < btns.length; j++) {
                    var b = btns[j];
                    var label = ((b.innerText || b.getAttribute('aria-label') || '') + '').trim().toLowerCase();
                    if (label.indexOf('add to chrome') !== -1 || label === 'add to steroids') {
                      b.disabled = false;
                      b.removeAttribute('disabled');
                      b.setAttribute('aria-disabled', 'false');
                      b.style.pointerEvents = 'auto';
                      b.style.opacity = '1';
                      b.style.cursor = 'pointer';
                      b.style.background = '#0b57d0';
                      b.style.color = '#ffffff';
                      if (label.indexOf('add to chrome') !== -1 && !b.getAttribute('data-cos-patched')) {
                        b.setAttribute('data-cos-patched', '1');
                        var spans = b.querySelectorAll('span');
                        if (spans.length > 0) {
                          for (var k = 0; k < spans.length; k++) {
                            if ((spans[k].textContent || '').toLowerCase().indexOf('add to chrome') !== -1) {
                              spans[k].textContent = 'Add to Steroids';
                            }
                          }
                        } else {
                          b.textContent = 'Add to Steroids';
                        }
                      }
                    }
                  }
                }
                if (!window.__cosCwsHelperInstalled) {
                  window.__cosCwsHelperInstalled = true;
                  document.addEventListener('click', function(ev){
                    var id = extractId(location.href);
                    if (!id) return;
                    var el = ev.target && ev.target.closest ? ev.target.closest('button,[role="button"]') : null;
                    if (!el) return;
                    var label = ((el.innerText || el.getAttribute('aria-label') || '') + '').trim().toLowerCase();
                    if (label.indexOf('add to chrome') !== -1 || label.indexOf('add to steroids') !== -1 || label === 'install') {
                      ev.preventDefault();
                      ev.stopPropagation();
                      triggerInstall(id, el);
                    }
                  }, true);
                  var origPush = history.pushState;
                  history.pushState = function(){ var r = origPush.apply(this, arguments); setTimeout(patchCwsUi, 200); return r; };
                  var origRep = history.replaceState;
                  history.replaceState = function(){ var r = origRep.apply(this, arguments); setTimeout(patchCwsUi, 200); return r; };
                  window.addEventListener('popstate', function(){ setTimeout(patchCwsUi, 200); });
                  setInterval(patchCwsUi, 1400);
                }
                patchCwsUi();
              } catch(e){}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun injectAmoPatcher(webView: WebView) {
        val js = """
            (function(){
              try {
                function isAddonDetail() {
                  return /\/(?:firefox|android)\/addon\/[^\/?#]+/i.test(location.href);
                }
                function triggerAmoInstall(targetUrl, btn) {
                  if (btn) { btn.textContent = 'Installing…'; btn.disabled = true; }
                  if (window.CosExtBridge && CosExtBridge.installFromStoreUrl) {
                    CosExtBridge.installFromStoreUrl(targetUrl || location.href);
                  }
                }
                function patchAmoUi() {
                  if (!isAddonDetail()) return;
                  var notices = document.querySelectorAll('.Notice, .GetFirefoxButton, [class*="Notice-warning"], [class*="GetFirefox"]');
                  for (var i = 0; i < notices.length; i++) {
                    var t = (notices[i].innerText || '').toLowerCase();
                    if (t.indexOf('only with firefox') !== -1 || t.indexOf('need firefox') !== -1 || t.indexOf('download firefox') !== -1) {
                      notices[i].style.display = 'none';
                    }
                  }
                  var buttons = document.querySelectorAll('a.AMInstallButton-button, button.AMInstallButton-button, a.InstallButtonWrapper-download-link, a[href*=".xpi"]');
                  for (var j = 0; j < buttons.length; j++) {
                    var b = buttons[j];
                    b.classList.remove('AMInstallButton-button--disabled', 'disabled');
                    b.removeAttribute('disabled');
                    b.style.pointerEvents = 'auto';
                    b.style.opacity = '1';
                    var txt = (b.innerText || '').toLowerCase();
                    if (!b.getAttribute('data-cos-patched') && (txt.indexOf('add to firefox') !== -1 || txt.indexOf('only with firefox') !== -1 || txt.indexOf('download file') !== -1)) {
                      b.setAttribute('data-cos-patched', '1');
                      b.textContent = 'Add to Steroids';
                    }
                  }
                }
                if (!window.__cosAmoHelperInstalled) {
                  window.__cosAmoHelperInstalled = true;
                  document.addEventListener('click', function(ev){
                    var el = ev.target && ev.target.closest ? ev.target.closest('a,button,[role="button"]') : null;
                    if (!el) return;
                    var href = el.getAttribute && (el.getAttribute('href') || '');
                    var label = ((el.innerText || el.getAttribute('aria-label') || '') + '').trim().toLowerCase();
                    var isXpi = href && href.toLowerCase().indexOf('.xpi') !== -1;
                    if (isXpi || (isAddonDetail() && (label.indexOf('add to firefox') !== -1 || label.indexOf('add to steroids') !== -1 || label.indexOf('download anyway') !== -1))) {
                      ev.preventDefault();
                      ev.stopPropagation();
                      triggerAmoInstall(isXpi ? el.href : location.href, el);
                    }
                  }, true);
                  setInterval(patchAmoUi, 1400);
                }
                patchAmoUi();
              } catch(e){}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun injectEdgePatcher(webView: WebView) {
        val js = """
            (function(){
              try {
                if (window.__cosEdgeHelperInstalled) return;
                window.__cosEdgeHelperInstalled = true;
                document.addEventListener('click', function(ev){
                  if (!/\/addons\/detail\//i.test(location.href)) return;
                  var el = ev.target && ev.target.closest ? ev.target.closest('button,[role="button"]') : null;
                  if (!el) return;
                  var label = ((el.innerText || el.getAttribute('aria-label') || '') + '').trim().toLowerCase();
                  if (label === 'get' || label === 'add extension' || label === 'add to steroids') {
                    ev.preventDefault();
                    ev.stopPropagation();
                    if (window.CosExtBridge && CosExtBridge.installFromStoreUrl) {
                      CosExtBridge.installFromStoreUrl(location.href);
                    }
                  }
                }, true);
              } catch(e){}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun injectOperaPatcher(webView: WebView) {
        val js = """
            (function(){
              try {
                function patchOperaUi() {
                  if (!/\/extensions\/details\//i.test(location.href)) return;
                  var btns = document.querySelectorAll('a.btn-install, button.btn-install, a[href*="/extensions/download/"], a[data-install-url], button');
                  for (var i = 0; i < btns.length; i++) {
                    var b = btns[i];
                    var label = ((b.innerText || b.getAttribute('aria-label') || '') + '').trim().toLowerCase();
                    if (label.indexOf('add to opera') !== -1 || label.indexOf('install') !== -1) {
                      b.disabled = false;
                      b.removeAttribute('disabled');
                      b.style.pointerEvents = 'auto';
                      b.style.opacity = '1';
                      if (!b.getAttribute('data-cos-patched') && label.indexOf('add to opera') !== -1) {
                        b.setAttribute('data-cos-patched', '1');
                        b.textContent = 'Add to Steroids';
                      }
                    }
                  }
                }
                if (!window.__cosOperaHelperInstalled) {
                  window.__cosOperaHelperInstalled = true;
                  document.addEventListener('click', function(ev){
                    if (!/\/extensions\/details\//i.test(location.href)) return;
                    var el = ev.target && ev.target.closest ? ev.target.closest('a,button,[role="button"]') : null;
                    if (!el) return;
                    var href = (el.getAttribute && (el.getAttribute('href') || '')) || '';
                    var label = ((el.innerText || el.getAttribute('aria-label') || '') + '').trim().toLowerCase();
                    if (href.indexOf('/extensions/download/') !== -1 || label.indexOf('add to opera') !== -1 || label.indexOf('add to steroids') !== -1) {
                      ev.preventDefault();
                      ev.stopPropagation();
                      if (window.CosExtBridge && CosExtBridge.installFromStoreUrl) {
                        CosExtBridge.installFromStoreUrl(href.indexOf('/extensions/download/') !== -1 ? el.href : location.href);
                      }
                    }
                  }, true);
                  setInterval(patchOperaUi, 1400);
                }
                patchOperaUi();
              } catch(e){}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    /**
     * Builds the JavaScript `window.chrome` / `window.browser` shim exposing MV2/MV3
     * and Firefox WebExtension APIs, adapting browser identity based on extension source.
     */
    fun buildChromeApiShimJs(
        ctx: Context,
        ext: ChromeExtension,
        activeUrl: String,
        contextKind: String = "content"
    ): String {
        val localData = ExtensionStore.getStorageJson(ctx, ext.id, "local").toString()
        val syncData = ExtensionStore.getStorageJson(ctx, ext.id, "sync").toString()
        val sessionData = ExtensionStore.getStorageJson(ctx, ext.id, "session").toString()
        val isFirefox = ext.source.equals("amo", ignoreCase = true)
        val extIdQ = JSONObject.quote(ext.id)
        val extNameQ = JSONObject.quote(ext.name)
        val extVerQ = JSONObject.quote(ext.version)
        val baseQ = JSONObject.quote(baseOriginFor(ext.id) + "/")
        val urlQ = JSONObject.quote(activeUrl)
        val ctxQ = JSONObject.quote(contextKind)
        val permsQ = JSONArray(ext.permissions).toString()
        val hostsQ = JSONArray(ext.hostPermissions).toString()
        val safeKey = ext.id.replace(Regex("[^a-zA-Z0-9]"), "_")
        val browserName = if (isFirefox) "Firefox" else "Chrome"
        val browserVendor = if (isFirefox) "Mozilla" else "Google"

        return """
            (function(){
              if (window.__cosExtShimLoaded_$safeKey) return;
              window.__cosExtShimLoaded_$safeKey = true;
              const EXT_ID = $extIdQ;
              const BASE_URL = $baseQ;
              const CTX_KIND = $ctxQ;
              const IS_FIREFOX = $isFirefox;
              const MANIFEST = {
                name: $extNameQ,
                version: $extVerQ,
                manifest_version: ${ext.manifestVersion},
                permissions: $permsQ,
                host_permissions: $hostsQ
              };
              const memStorage = {
                local: $localData,
                sync: $syncData,
                session: $sessionData,
                managed: {}
              };
              const msgListeners = [];
              const storageListeners = [];
              const connectListeners = [];

              function makeEvent(list) {
                const arr = list || [];
                return {
                  addListener: (fn) => { if (typeof fn === 'function' && !arr.includes(fn)) arr.push(fn); },
                  removeListener: (fn) => { const i = arr.indexOf(fn); if (i >= 0) arr.splice(i, 1); },
                  hasListener: (fn) => arr.includes(fn),
                  hasListeners: () => arr.length > 0
                };
              }

              function makeStorageArea(area) {
                return {
                  get: function(keys, cb) {
                    const store = memStorage[area] || {};
                    let out = {};
                    if (keys == null) { out = Object.assign({}, store); }
                    else if (typeof keys === 'string') { if (keys in store) out[keys] = store[keys]; }
                    else if (Array.isArray(keys)) { keys.forEach(k => { if (k in store) out[k] = store[k]; }); }
                    else if (typeof keys === 'object') {
                      Object.keys(keys).forEach(k => { out[k] = (k in store) ? store[k] : keys[k]; });
                    }
                    if (typeof cb === 'function') setTimeout(() => cb(out), 0);
                    return Promise.resolve(out);
                  },
                  set: function(items, cb) {
                    const store = memStorage[area] = memStorage[area] || {};
                    const changes = {};
                    Object.keys(items || {}).forEach(k => {
                      changes[k] = { oldValue: store[k], newValue: items[k] };
                      store[k] = items[k];
                    });
                    if (area !== 'managed') {
                      try {
                        if (window.CosExtBridge && CosExtBridge.storageSet) {
                          CosExtBridge.storageSet(EXT_ID, area, JSON.stringify(items || {}));
                        }
                      } catch(e){}
                    }
                    storageListeners.forEach(fn => { try { fn(changes, area); } catch(e){} });
                    if (typeof cb === 'function') setTimeout(() => cb(), 0);
                    return Promise.resolve();
                  },
                  remove: function(keys, cb) {
                    const arr = Array.isArray(keys) ? keys : [keys];
                    const store = memStorage[area] || {};
                    arr.forEach(k => delete store[k]);
                    if (area !== 'managed') {
                      try {
                        if (window.CosExtBridge && CosExtBridge.storageRemove) {
                          CosExtBridge.storageRemove(EXT_ID, area, JSON.stringify(arr));
                        }
                      } catch(e){}
                    }
                    if (typeof cb === 'function') setTimeout(() => cb(), 0);
                    return Promise.resolve();
                  },
                  clear: function(cb) {
                    memStorage[area] = {};
                    if (area !== 'managed') {
                      try {
                        if (window.CosExtBridge && CosExtBridge.storageClear) {
                          CosExtBridge.storageClear(EXT_ID, area);
                        }
                      } catch(e){}
                    }
                    if (typeof cb === 'function') setTimeout(() => cb(), 0);
                    return Promise.resolve();
                  },
                  getBytesInUse: (keys, cb) => {
                    const len = JSON.stringify(memStorage[area] || {}).length;
                    if (typeof cb === 'function') cb(len);
                    return Promise.resolve(len);
                  }
                };
              }

              // Smart CORS-bypassing fetch wrapper inside popup/background extension contexts
              if (CTX_KIND !== 'content' && window.CosExtBridge && CosExtBridge.nativeFetch && !window.__cosFetchPatched) {
                window.__cosFetchPatched = true;
                const origFetch = window.fetch.bind(window);
                window.fetch = function(input, init) {
                  try {
                    const url = typeof input === 'string' ? input : (input && input.url) || '';
                    if (/^https?:\/\//i.test(url) && !url.startsWith(BASE_URL)) {
                      const method = (init && init.method) || 'GET';
                      const body = (init && typeof init.body === 'string') ? init.body : '';
                      const raw = CosExtBridge.nativeFetch(url, method, body, 'application/json');
                      const parsed = JSON.parse(raw || '{}');
                      return Promise.resolve(new Response(parsed.body || '', {
                        status: parsed.status || 200,
                        headers: { 'Content-Type': parsed.contentType || 'application/json' }
                      }));
                    }
                  } catch(e){}
                  return origFetch(input, init);
                };
              }

              const c = window.chrome = window.chrome || {};
              c.runtime = Object.assign(c.runtime || {}, {
                id: EXT_ID,
                lastError: null,
                getManifest: () => MANIFEST,
                getURL: (p) => BASE_URL + String(p || '').replace(/^\/+/, ''),
                getBrowserInfo: (cb) => {
                  const info = { name: '$browserName', vendor: '$browserVendor', version: '134.0', buildID: '20261226' };
                  if (typeof cb === 'function') cb(info);
                  return Promise.resolve(info);
                },
                getPlatformInfo: (cb) => {
                  const info = { os: 'android', arch: 'arm64', nacl_arch: 'arm' };
                  if (typeof cb === 'function') cb(info);
                  return Promise.resolve(info);
                },
                getContexts: (filter, cb) => {
                  if (typeof cb === 'function') cb([]);
                  return Promise.resolve([]);
                },
                setUninstallURL: () => Promise.resolve(),
                connect: (connectInfo) => {
                  const port = {
                    name: (connectInfo && connectInfo.name) || '',
                    postMessage: (m) => {
                      try {
                        if (window.CosExtBridge && CosExtBridge.routeRuntimeMessage) {
                          CosExtBridge.routeRuntimeMessage(EXT_ID, JSON.stringify(m || {}), CTX_KIND);
                        }
                      } catch(e){}
                    },
                    disconnect: () => {},
                    onMessage: makeEvent([]),
                    onDisconnect: makeEvent([])
                  };
                  return port;
                },
                onConnect: makeEvent(connectListeners),
                onMessage: makeEvent(msgListeners),
                onInstalled: makeEvent([]),
                onStartup: makeEvent([]),
                onSuspend: makeEvent([]),
                onUpdateAvailable: makeEvent([]),
                openOptionsPage: () => {
                  try { if (window.CosExtBridge && CosExtBridge.openOptions) CosExtBridge.openOptions(EXT_ID); } catch(e){}
                  return Promise.resolve();
                },
                sendMessage: function(extOrMsg, msgOrCb, maybeCb) {
                  const hasExtId = typeof extOrMsg === 'string' && maybeCb !== undefined;
                  const msg = hasExtId ? msgOrCb : extOrMsg;
                  const cb = hasExtId ? maybeCb : (typeof msgOrCb === 'function' ? msgOrCb : null);
                  let resp = null;
                  const sender = { id: EXT_ID, url: location.href, tab: { id: 1, url: $urlQ } };
                  msgListeners.forEach(fn => {
                    try { fn(msg, sender, (r) => { resp = r; }); } catch(e){}
                  });
                  try {
                    if (window.CosExtBridge && CosExtBridge.routeRuntimeMessage) {
                      CosExtBridge.routeRuntimeMessage(EXT_ID, JSON.stringify(msg || {}), CTX_KIND);
                    } else if (window.CosExtBridge && CosExtBridge.sendMessageToActiveTab) {
                      CosExtBridge.sendMessageToActiveTab(EXT_ID, JSON.stringify(msg || {}));
                    }
                  } catch(e){}
                  if (typeof cb === 'function') setTimeout(() => cb(resp), 0);
                  return Promise.resolve(resp);
                }
              });

              c.extension = Object.assign(c.extension || {}, {
                getURL: c.runtime.getURL,
                getBackgroundPage: () => null,
                inIncognitoContext: false,
                isAllowedIncognitoAccess: (cb) => { if (cb) cb(true); return Promise.resolve(true); },
                isAllowedFileSchemeAccess: (cb) => { if (cb) cb(false); return Promise.resolve(false); }
              });

              c.storage = {
                local: makeStorageArea('local'),
                sync: makeStorageArea('sync'),
                session: makeStorageArea('session'),
                managed: makeStorageArea('managed'),
                onChanged: makeEvent(storageListeners)
              };

              c.tabs = Object.assign(c.tabs || {}, {
                query: function(queryInfo, cb) {
                  let tabs = [{ id: 1, index: 0, windowId: 1, active: true, highlighted: true, currentWindow: true, url: $urlQ, title: document.title || '', status: 'complete' }];
                  try {
                    if (window.CosExtBridge && CosExtBridge.queryTabsJson) {
                      const raw = CosExtBridge.queryTabsJson();
                      if (raw) tabs = JSON.parse(raw);
                    }
                  } catch(e){}
                  if (typeof cb === 'function') setTimeout(() => cb(tabs), 0);
                  return Promise.resolve(tabs);
                },
                get: function(tabId, cb) {
                  return c.tabs.query({}, (tabs) => {
                    const found = tabs.find(t => t.id === tabId) || tabs[0] || { id: 1, url: $urlQ, active: true };
                    if (typeof cb === 'function') cb(found);
                  });
                },
                getCurrent: function(cb) {
                  return c.tabs.query({ active: true }, (tabs) => {
                    const t = tabs[0] || { id: 1, url: $urlQ, active: true };
                    if (typeof cb === 'function') cb(t);
                  });
                },
                create: function(props, cb) {
                  const u = (props && props.url) || 'chrome://newtab';
                  try { if (window.CosExtBridge && CosExtBridge.openNewTab) CosExtBridge.openNewTab(u); } catch(e){}
                  const t = { id: Date.now(), url: u, active: true };
                  if (typeof cb === 'function') cb(t);
                  return Promise.resolve(t);
                },
                update: function(tabId, props, cb) {
                  const u = props && props.url;
                  if (u && window.CosExtBridge && CosExtBridge.navigateActiveTab) CosExtBridge.navigateActiveTab(u);
                  if (typeof cb === 'function') cb({ id: tabId || 1, url: u || $urlQ });
                  return Promise.resolve({ id: tabId || 1, url: u || $urlQ });
                },
                remove: (tabIds, cb) => { if (cb) cb(); return Promise.resolve(); },
                reload: (tabId, props, cb) => {
                  try { if (window.CosExtBridge && CosExtBridge.reloadActiveTab) CosExtBridge.reloadActiveTab(); } catch(e){}
                  if (cb) cb();
                  return Promise.resolve();
                },
                sendMessage: (tabId, msg, cb) => {
                  try {
                    if (window.CosExtBridge && CosExtBridge.sendMessageToActiveTab) {
                      CosExtBridge.sendMessageToActiveTab(EXT_ID, JSON.stringify(msg || {}));
                    }
                  } catch(e){}
                  if (typeof cb === 'function') setTimeout(() => cb(null), 0);
                  return Promise.resolve(null);
                },
                executeScript: (tabId, details, cb) => {
                  const code = details && details.code ? details.code : '';
                  const file = details && details.file ? details.file : '';
                  try {
                    if (window.CosExtBridge && CosExtBridge.executeScriptOnActiveTab) {
                      CosExtBridge.executeScriptOnActiveTab(EXT_ID, code, file);
                    }
                  } catch(e){}
                  if (cb) cb([null]);
                  return Promise.resolve([null]);
                },
                insertCSS: (tabId, details, cb) => {
                  const code = details && details.code ? details.code : '';
                  const file = details && details.file ? details.file : '';
                  try {
                    if (window.CosExtBridge && CosExtBridge.insertCssOnActiveTab) {
                      CosExtBridge.insertCssOnActiveTab(EXT_ID, code, file);
                    }
                  } catch(e){}
                  if (cb) cb();
                  return Promise.resolve();
                },
                onCreated: makeEvent([]),
                onUpdated: makeEvent([]),
                onActivated: makeEvent([]),
                onRemoved: makeEvent([]),
                onHighlighted: makeEvent([]),
                onReplaced: makeEvent([])
              });

              c.scripting = Object.assign(c.scripting || {}, {
                executeScript: (injection, cb) => {
                  const files = (injection && injection.files) || [];
                  const func = injection && typeof injection.func === 'function' ? '(' + injection.func.toString() + ').apply(null, ' + JSON.stringify(injection.args || []) + ');' : '';
                  try {
                    if (window.CosExtBridge && CosExtBridge.executeScriptOnActiveTab) {
                      if (func) CosExtBridge.executeScriptOnActiveTab(EXT_ID, func, '');
                      files.forEach(f => CosExtBridge.executeScriptOnActiveTab(EXT_ID, '', f));
                    }
                  } catch(e){}
                  if (cb) cb([{ result: null }]);
                  return Promise.resolve([{ result: null }]);
                },
                insertCSS: (injection, cb) => {
                  const css = (injection && injection.css) || '';
                  const files = (injection && injection.files) || [];
                  try {
                    if (window.CosExtBridge && CosExtBridge.insertCssOnActiveTab) {
                      if (css) CosExtBridge.insertCssOnActiveTab(EXT_ID, css, '');
                      files.forEach(f => CosExtBridge.insertCssOnActiveTab(EXT_ID, '', f));
                    }
                  } catch(e){}
                  if (cb) cb();
                  return Promise.resolve();
                },
                removeCSS: () => Promise.resolve(),
                registerContentScripts: () => Promise.resolve(),
                unregisterContentScripts: () => Promise.resolve(),
                getRegisteredContentScripts: () => Promise.resolve([])
              });

              c.declarativeNetRequest = c.declarativeNetRequest || {
                getDynamicRules: (cb) => { if (cb) cb([]); return Promise.resolve([]); },
                getSessionRules: (cb) => { if (cb) cb([]); return Promise.resolve([]); },
                getEnabledRulesets: (cb) => { if (cb) cb([]); return Promise.resolve([]); },
                updateDynamicRules: () => Promise.resolve(),
                updateSessionRules: () => Promise.resolve(),
                updateEnabledRulesets: () => Promise.resolve(),
                isRegexSupported: () => Promise.resolve({ isSupported: true }),
                onRuleMatchedDebug: makeEvent([])
              };

              c.offscreen = c.offscreen || {
                createDocument: () => Promise.resolve(),
                closeDocument: () => Promise.resolve(),
                hasDocument: () => Promise.resolve(false)
              };

              c.sidePanel = c.sidePanel || {
                setOptions: () => Promise.resolve(),
                open: () => Promise.resolve()
              };

              const actionApi = Object.assign(c.action || {}, {
                setBadgeText: () => Promise.resolve(),
                setBadgeBackgroundColor: () => Promise.resolve(),
                setTitle: () => Promise.resolve(),
                setIcon: () => Promise.resolve(),
                setPopup: () => Promise.resolve(),
                getPopup: () => Promise.resolve(''),
                enable: () => Promise.resolve(),
                disable: () => Promise.resolve(),
                onClicked: makeEvent([])
              });
              c.action = c.browserAction = c.pageAction = actionApi;

              c.windows = c.windows || {
                WINDOW_ID_CURRENT: 1,
                getCurrent: (opts, cb) => { const w = { id: 1, focused: true, type: 'normal' }; if (typeof opts === 'function') opts(w); else if (cb) cb(w); return Promise.resolve(w); },
                getLastFocused: (opts, cb) => { const w = { id: 1, focused: true, type: 'normal' }; if (typeof opts === 'function') opts(w); else if (cb) cb(w); return Promise.resolve(w); },
                getAll: (opts, cb) => { const ws = [{ id: 1, focused: true, type: 'normal' }]; if (typeof opts === 'function') opts(ws); else if (cb) cb(ws); return Promise.resolve(ws); },
                create: (opts, cb) => { const u = opts && opts.url; if (u && window.CosExtBridge && CosExtBridge.openNewTab) CosExtBridge.openNewTab(Array.isArray(u) ? u[0] : u); const w = { id: 1 }; if (cb) cb(w); return Promise.resolve(w); },
                update: (id, info, cb) => { if (cb) cb({ id }); return Promise.resolve({ id }); },
                remove: (id, cb) => { if (cb) cb(); return Promise.resolve(); },
                onFocusChanged: makeEvent([]),
                onRemoved: makeEvent([])
              };

              c.contextMenus = c.menus = c.contextMenus || {
                create: () => 'cos-menu',
                update: () => Promise.resolve(),
                remove: () => Promise.resolve(),
                removeAll: () => Promise.resolve(),
                onClicked: makeEvent([])
              };

              c.webRequest = c.webRequest || {
                onBeforeRequest: makeEvent([]),
                onBeforeSendHeaders: makeEvent([]),
                onHeadersReceived: makeEvent([]),
                onCompleted: makeEvent([]),
                onErrorOccurred: makeEvent([])
              };

              c.webNavigation = c.webNavigation || {
                onBeforeNavigate: makeEvent([]),
                onCommitted: makeEvent([]),
                onCompleted: makeEvent([]),
                onDOMContentLoaded: makeEvent([]),
                onHistoryStateUpdated: makeEvent([])
              };

              c.cookies = c.cookies || {
                get: (details, cb) => { if (cb) cb(null); return Promise.resolve(null); },
                getAll: (details, cb) => { if (cb) cb([]); return Promise.resolve([]); },
                set: (details, cb) => { if (cb) cb(null); return Promise.resolve(null); },
                remove: (details, cb) => { if (cb) cb(null); return Promise.resolve(null); },
                onChanged: makeEvent([])
              };

              c.i18n = {
                getMessage: (k) => k || '',
                getUILanguage: () => navigator.language || 'en-US',
                getAcceptLanguages: (cb) => { const l = [navigator.language || 'en-US']; if (cb) cb(l); return Promise.resolve(l); }
              };
              c.permissions = {
                contains: (_, cb) => { if (cb) cb(true); return Promise.resolve(true); },
                request: (_, cb) => { if (cb) cb(true); return Promise.resolve(true); },
                remove: (_, cb) => { if (cb) cb(true); return Promise.resolve(true); },
                getAll: (cb) => { const r = { permissions: MANIFEST.permissions, origins: ['<all_urls>'] }; if (cb) cb(r); return Promise.resolve(r); },
                onAdded: makeEvent([]),
                onRemoved: makeEvent([])
              };
              c.alarms = { create: () => {}, clear: () => Promise.resolve(true), getAll: (cb) => cb ? cb([]) : Promise.resolve([]), onAlarm: makeEvent([]) };
              c.notifications = { create: () => Promise.resolve('n'), clear: () => Promise.resolve(true), onClicked: makeEvent([]) };
              c.commands = { getAll: (cb) => { if (cb) cb([]); return Promise.resolve([]); }, onCommand: makeEvent([]) };
              if (IS_FIREFOX) {
                c.sidebarAction = { open: () => Promise.resolve(), close: () => Promise.resolve(), setPanel: () => Promise.resolve() };
                c.theme = { getCurrent: () => Promise.resolve({}), onUpdated: makeEvent([]) };
              }

              window.__cosDispatchExtMessage = function(msg, src) {
                msgListeners.forEach(fn => {
                  try { fn(msg, { id: EXT_ID, url: src || location.href, tab: { id: 1, url: $urlQ } }, () => {}); } catch(e){}
                });
              };
              window.__cosDispatchStorageChanged = function(area, changes) {
                if (memStorage[area] && changes) {
                  Object.keys(changes).forEach(k => { memStorage[area][k] = changes[k].newValue; });
                }
                storageListeners.forEach(fn => { try { fn(changes || {}, area || 'local'); } catch(e){} });
              };
              window.browser = window.browser || c;
            })();
        """.trimIndent()
    }
}
