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
import java.io.File
import java.io.FileInputStream
import java.util.Locale

/**
 * Runtime engine for executing Chrome & Firefox WebExtensions inside Android WebView:
 *  - URL match-pattern evaluation (<all_urls>, scheme/host/path globs)
 *  - chrome.* and browser.* (Promise-based Firefox) JS API shim
 *  - Content script CSS & JS injection respecting run_at and avoiding duplicates
 *  - Local synthetic origin loader for extension popups & options pages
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

    /** Intercept requests targeting an extension's local virtual origin and stream safely from disk. */
    fun interceptExtensionResource(ctx: Context, extId: String, uri: Uri): WebResourceResponse? {
        val extDir = ExtensionStore.extensionDir(ctx, extId)
        val relPath = uri.path.orEmpty().trimStart('/').ifBlank { return null }
        val target = File(extDir, relPath)
        val canonicalRoot = extDir.canonicalPath + File.separator
        if (!target.canonicalPath.startsWith(canonicalRoot) || !target.isFile) {
            return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), "".byteInputStream())
        }
        val extName = target.extension.lowercase(Locale.US)
        val mime = when (extName) {
            "html", "htm" -> "text/html"
            "js", "mjs" -> "application/javascript"
            "css" -> "text/css"
            "json" -> "application/json"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "woff2" -> "font/woff2"
            "woff" -> "font/woff"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extName) ?: "application/octet-stream"
        }
        val headers = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Cache-Control" to "no-cache"
        )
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

    /** Inject matching enabled extensions' CSS and JS content scripts into the active WebView. */
    fun injectContentScripts(ctx: Context, webView: WebView?, url: String, runAtPhase: String) {
        if (webView == null || !ChromePrefs.isExtensionsEnabled(ctx)) return
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return
        val enabled = ExtensionStore.list(ctx).filter { it.enabled }
        if (enabled.isEmpty()) return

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
            // Always provide chrome.* / browser.* API shim before extension scripts run
            val shim = buildChromeApiShimJs(ctx, ext, url)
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
    }

    /** Backwards-compatible alias for Chrome Web Store + Firefox/Edge/Opera store helpers. */
    fun injectChromeWebStoreHelper(webView: WebView?, url: String) = injectStoreHelper(webView, url)

    /**
     * Enhances Chrome Web Store, Firefox Add-ons, Edge Add-ons, and Opera Add-ons pages:
     *  - Hides misleading "Item currently unavailable" / "Only with Firefox" unsupported banners
     *  - Re-enables disabled "Add to Chrome" / "Add to Firefox" buttons as "Add to Steroids"
     *  - Routes taps directly into CosExtBridge for 1-tap CRX/XPI install
     * (The crisp native Android floating bar is rendered above the toolbar by MainActivity.)
     */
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
                  // Hide Google's misleading "Item currently unavailable. Please check the troubleshooting guide." banner
                  var alerts = document.querySelectorAll('[role="alert"], [aria-live], div, section');
                  for (var i = 0; i < alerts.length; i++) {
                    var el = alerts[i];
                    if (el.children.length > 6) continue;
                    var txt = (el.innerText || '').toLowerCase();
                    if ((txt.indexOf('item currently unavailable') !== -1 || txt.indexOf('switch to chrome to install') !== -1 || txt.indexOf('browser is not supported') !== -1) && el.offsetHeight > 0 && el.offsetHeight < 140) {
                      el.style.display = 'none';
                    }
                  }
                  // Re-enable disabled "Add to Chrome" buttons and relabel as "Add to Steroids"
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
                if (window.__cosOperaHelperInstalled) return;
                window.__cosOperaHelperInstalled = true;
                document.addEventListener('click', function(ev){
                  if (!/\/extensions\/details\//i.test(location.href)) return;
                  var el = ev.target && ev.target.closest ? ev.target.closest('a,button,[role="button"]') : null;
                  if (!el) return;
                  var label = ((el.innerText || el.getAttribute('aria-label') || '') + '').trim().toLowerCase();
                  if (label.indexOf('add to opera') !== -1 || label.indexOf('add to steroids') !== -1) {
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

    /**
     * Builds the JavaScript `window.chrome` / `window.browser` shim exposing common MV2/MV3
     * and Firefox WebExtension APIs to both content scripts and extension popup/options pages.
     */
    fun buildChromeApiShimJs(ctx: Context, ext: ChromeExtension, activeUrl: String): String {
        val localData = ExtensionStore.getStorageJson(ctx, ext.id, "local").toString()
        val syncData = ExtensionStore.getStorageJson(ctx, ext.id, "sync").toString()
        val sessionData = ExtensionStore.getStorageJson(ctx, ext.id, "session").toString()
        val extIdQ = JSONObject.quote(ext.id)
        val extNameQ = JSONObject.quote(ext.name)
        val extVerQ = JSONObject.quote(ext.version)
        val baseQ = JSONObject.quote(baseOriginFor(ext.id) + "/")
        val urlQ = JSONObject.quote(activeUrl)
        val permsQ = JSONArray(ext.permissions).toString()
        val safeKey = ext.id.replace(Regex("[^a-zA-Z0-9]"), "_")

        return """
            (function(){
              if (window.__cosExtShimLoaded_$safeKey) return;
              window.__cosExtShimLoaded_$safeKey = true;
              const EXT_ID = $extIdQ;
              const BASE_URL = $baseQ;
              const MANIFEST = { name: $extNameQ, version: $extVerQ, manifest_version: ${ext.manifestVersion}, permissions: $permsQ };
              const memStorage = {
                local: $localData,
                sync: $syncData,
                session: $sessionData,
                managed: {}
              };
              const msgListeners = [];
              const storageListeners = [];

              function makeEvent(list) {
                const arr = list || [];
                return {
                  addListener: (fn) => { if (typeof fn === 'function') arr.push(fn); },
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
                    if (typeof cb === 'function') cb(out);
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
                    if (typeof cb === 'function') cb();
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
                    if (typeof cb === 'function') cb();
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
                    if (typeof cb === 'function') cb();
                    return Promise.resolve();
                  }
                };
              }

              const c = window.chrome = window.chrome || {};
              c.runtime = Object.assign(c.runtime || {}, {
                id: EXT_ID,
                lastError: null,
                getManifest: () => MANIFEST,
                getURL: (p) => BASE_URL + String(p || '').replace(/^\/+/, ''),
                getBrowserInfo: (cb) => {
                  const info = { name: 'Firefox', vendor: 'Chrome on Steroids', version: '134.0', buildID: '20261226' };
                  if (typeof cb === 'function') cb(info);
                  return Promise.resolve(info);
                },
                getPlatformInfo: (cb) => {
                  const info = { os: 'android', arch: 'arm64' };
                  if (typeof cb === 'function') cb(info);
                  return Promise.resolve(info);
                },
                setUninstallURL: () => Promise.resolve(),
                connect: (connectInfo) => ({
                  name: (connectInfo && connectInfo.name) || '',
                  postMessage: () => {},
                  disconnect: () => {},
                  onMessage: makeEvent([]),
                  onDisconnect: makeEvent([])
                }),
                onConnect: makeEvent([]),
                onMessage: makeEvent(msgListeners),
                onInstalled: makeEvent([]),
                onStartup: makeEvent([]),
                openOptionsPage: () => {
                  try { if (window.CosExtBridge && CosExtBridge.openOptions) CosExtBridge.openOptions(EXT_ID); } catch(e){}
                  return Promise.resolve();
                },
                sendMessage: function(extOrMsg, msgOrCb, maybeCb) {
                  const hasExtId = typeof extOrMsg === 'string' && maybeCb !== undefined;
                  const msg = hasExtId ? msgOrCb : extOrMsg;
                  const cb = hasExtId ? maybeCb : (typeof msgOrCb === 'function' ? msgOrCb : null);
                  let resp = null;
                  msgListeners.forEach(fn => {
                    try { fn(msg, { id: EXT_ID, url: location.href }, (r) => { resp = r; }); } catch(e){}
                  });
                  try {
                    if (window.CosExtBridge && CosExtBridge.sendMessageToActiveTab) {
                      CosExtBridge.sendMessageToActiveTab(EXT_ID, JSON.stringify(msg || {}));
                    }
                  } catch(e){}
                  if (typeof cb === 'function') cb(resp);
                  return Promise.resolve(resp);
                }
              });

              c.extension = Object.assign(c.extension || {}, {
                getURL: c.runtime.getURL,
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
                  let tabs = [{ id: 1, index: 0, active: true, highlighted: true, currentWindow: true, url: $urlQ, title: document.title || '' }];
                  try {
                    if (window.CosExtBridge && CosExtBridge.queryTabsJson) {
                      const raw = CosExtBridge.queryTabsJson();
                      if (raw) tabs = JSON.parse(raw);
                    }
                  } catch(e){}
                  if (typeof cb === 'function') cb(tabs);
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
                remove: function(tabIds, cb) {
                  if (typeof cb === 'function') cb();
                  return Promise.resolve();
                },
                reload: function(tabId, props, cb) {
                  try { if (window.CosExtBridge && CosExtBridge.reloadActiveTab) CosExtBridge.reloadActiveTab(); } catch(e){}
                  if (typeof cb === 'function') cb();
                  return Promise.resolve();
                },
                sendMessage: function(tabId, msg, cb) {
                  try {
                    if (window.CosExtBridge && CosExtBridge.sendMessageToActiveTab) {
                      CosExtBridge.sendMessageToActiveTab(EXT_ID, JSON.stringify(msg || {}));
                    }
                  } catch(e){}
                  if (typeof cb === 'function') cb(null);
                  return Promise.resolve(null);
                },
                executeScript: function(tabId, details, cb) {
                  const code = details && details.code ? details.code : '';
                  const file = details && details.file ? details.file : '';
                  try {
                    if (window.CosExtBridge && CosExtBridge.executeScriptOnActiveTab) {
                      CosExtBridge.executeScriptOnActiveTab(EXT_ID, code, file);
                    }
                  } catch(e){}
                  if (typeof cb === 'function') cb([null]);
                  return Promise.resolve([null]);
                },
                insertCSS: function(tabId, details, cb) {
                  const code = details && details.code ? details.code : '';
                  const file = details && details.file ? details.file : '';
                  try {
                    if (window.CosExtBridge && CosExtBridge.insertCssOnActiveTab) {
                      CosExtBridge.insertCssOnActiveTab(EXT_ID, code, file);
                    }
                  } catch(e){}
                  if (typeof cb === 'function') cb();
                  return Promise.resolve();
                },
                onCreated: makeEvent([]),
                onUpdated: makeEvent([]),
                onActivated: makeEvent([]),
                onRemoved: makeEvent([])
              });

              c.scripting = Object.assign(c.scripting || {}, {
                executeScript: function(injection, cb) {
                  const files = (injection && injection.files) || [];
                  const func = injection && typeof injection.func === 'function' ? '(' + injection.func.toString() + ').apply(null, ' + JSON.stringify(injection.args || []) + ');' : '';
                  try {
                    if (window.CosExtBridge && CosExtBridge.executeScriptOnActiveTab) {
                      if (func) CosExtBridge.executeScriptOnActiveTab(EXT_ID, func, '');
                      files.forEach(f => CosExtBridge.executeScriptOnActiveTab(EXT_ID, '', f));
                    }
                  } catch(e){}
                  if (typeof cb === 'function') cb([{ result: null }]);
                  return Promise.resolve([{ result: null }]);
                },
                insertCSS: function(injection, cb) {
                  const css = (injection && injection.css) || '';
                  const files = (injection && injection.files) || [];
                  try {
                    if (window.CosExtBridge && CosExtBridge.insertCssOnActiveTab) {
                      if (css) CosExtBridge.insertCssOnActiveTab(EXT_ID, css, '');
                      files.forEach(f => CosExtBridge.insertCssOnActiveTab(EXT_ID, '', f));
                    }
                  } catch(e){}
                  if (typeof cb === 'function') cb();
                  return Promise.resolve();
                },
                removeCSS: () => Promise.resolve(),
                registerContentScripts: () => Promise.resolve()
              });

              const actionApi = Object.assign(c.action || {}, {
                setBadgeText: () => Promise.resolve(),
                setBadgeBackgroundColor: () => Promise.resolve(),
                setTitle: () => Promise.resolve(),
                setIcon: () => Promise.resolve(),
                enable: () => Promise.resolve(),
                disable: () => Promise.resolve(),
                onClicked: makeEvent([])
              });
              c.action = c.browserAction = c.pageAction = actionApi;

              c.windows = c.windows || {
                getCurrent: (opts, cb) => { const w = { id: 1, focused: true, type: 'normal' }; if (typeof opts === 'function') opts(w); else if (cb) cb(w); return Promise.resolve(w); },
                getLastFocused: (opts, cb) => { const w = { id: 1, focused: true, type: 'normal' }; if (typeof opts === 'function') opts(w); else if (cb) cb(w); return Promise.resolve(w); },
                getAll: (opts, cb) => { const ws = [{ id: 1, focused: true, type: 'normal' }]; if (typeof opts === 'function') opts(ws); else if (cb) cb(ws); return Promise.resolve(ws); },
                create: (opts, cb) => { const u = opts && opts.url; if (u && window.CosExtBridge && CosExtBridge.openNewTab) CosExtBridge.openNewTab(Array.isArray(u) ? u[0] : u); const w = { id: 1 }; if (cb) cb(w); return Promise.resolve(w); },
                update: (id, info, cb) => { if (cb) cb({ id }); return Promise.resolve({ id }); },
                remove: (id, cb) => { if (cb) cb(); return Promise.resolve(); }
              };

              c.contextMenus = c.contextMenus || {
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

              c.cookies = c.cookies || {
                get: (details, cb) => { if (cb) cb(null); return Promise.resolve(null); },
                getAll: (details, cb) => { if (cb) cb([]); return Promise.resolve([]); },
                set: (details, cb) => { if (cb) cb(null); return Promise.resolve(null); },
                remove: (details, cb) => { if (cb) cb(null); return Promise.resolve(null); },
                onChanged: makeEvent([])
              };

              c.i18n = {
                getMessage: (k) => k || '',
                getUILanguage: () => navigator.language || 'en-US'
              };
              c.permissions = {
                contains: (_, cb) => { if (cb) cb(true); return Promise.resolve(true); },
                request: (_, cb) => { if (cb) cb(true); return Promise.resolve(true); },
                getAll: (cb) => { const r = { permissions: MANIFEST.permissions, origins: ['<all_urls>'] }; if (cb) cb(r); return Promise.resolve(r); }
              };
              c.alarms = { create: () => {}, clear: () => {}, getAll: (cb) => cb ? cb([]) : Promise.resolve([]), onAlarm: makeEvent([]) };
              c.notifications = { create: () => {}, clear: () => {}, onClicked: makeEvent([]) };
              window.__cosDispatchExtMessage = function(msg) {
                msgListeners.forEach(fn => { try { fn(msg, { id: EXT_ID, url: location.href }, () => {}); } catch(e){} });
              };
              window.browser = window.browser || c;
            })();
        """.trimIndent()
    }
}
