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
 * Runtime engine for executing Chrome Extensions inside WebViews:
 *  - URL match-pattern evaluation (&lt;all_urls&gt;, scheme/host/path globs)
 *  - chrome.* JS API shim (runtime, storage, tabs, scripting, action, i18n, permissions)
 *  - Content script CSS & JS injection respecting run_at
 *  - Local synthetic origin loader for extension popups & options pages
 *  - Native Chrome Web Store page banner injector ("Add to Chrome on Steroids")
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

    /** Evaluate Chrome extension URL match pattern (`<all_urls>`, host wildcards, path globs). */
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
            // Always provide chrome.* API shim before extension scripts run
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
                    val wrapped = "(function(){try{\n$jsText\n}catch(err){console.warn('[COS Ext ${ext.id}]',err);}})();"
                    webView.evaluateJavascript(wrapped, null)
                }
            }
        }
    }

    /**
     * Injects a SPA-aware Chrome Web Store helper:
     *  - Shows the floating "Add to Steroids" install bar on any extension detail page (including pushState nav)
     *  - Intercepts taps on the native "Add to Chrome" button so users can install straight from the store UI
     */
    fun injectChromeWebStoreHelper(webView: WebView?, url: String) {
        if (webView == null) return
        val low = url.lowercase(Locale.US)
        if (!low.contains("chromewebstore.google.com") && !low.contains("chrome.google.com/webstore")) return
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
                  }
                }
                function syncBar() {
                  var id = extractId(location.href);
                  var existing = document.getElementById('cos-cws-bar');
                  if (!id) {
                    if (existing) existing.remove();
                    return;
                  }
                  if (existing && existing.getAttribute('data-ext-id') === id) return;
                  if (existing) existing.remove();
                  var bar = document.createElement('div');
                  bar.id = 'cos-cws-bar';
                  bar.setAttribute('data-ext-id', id);
                  bar.style.cssText = 'position:fixed;left:12px;right:12px;bottom:14px;z-index:2147483647;background:#1e293b;color:#fff;border:1px solid #38bdf8;border-radius:16px;padding:12px 14px;display:flex;align-items:center;justify-content:space-between;gap:12px;box-shadow:0 10px 28px rgba(0,0,0,0.45);font-family:Roboto,sans-serif;';
                  bar.innerHTML = '<div style="min-width:0"><div style="font-size:13px;font-weight:700;color:#e0f2fe">Add to Chrome on Steroids</div><div style="font-size:11px;color:#94a3b8;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">ID: ' + id + '</div></div>';
                  var btn = document.createElement('button');
                  btn.textContent = 'Add extension';
                  btn.style.cssText = 'background:#38bdf8;color:#082f49;border:none;border-radius:999px;padding:9px 15px;font-size:12px;font-weight:700;flex-shrink:0;cursor:pointer;';
                  btn.onclick = function(ev){ ev.stopPropagation(); triggerInstall(id, btn); };
                  bar.appendChild(btn);
                  (document.body || document.documentElement).appendChild(bar);
                }
                if (!window.__cosCwsHelperInstalled) {
                  window.__cosCwsHelperInstalled = true;
                  // Hook native "Add to Chrome" button directly on Chrome Web Store detail pages
                  document.addEventListener('click', function(ev){
                    var id = extractId(location.href);
                    if (!id) return;
                    var el = ev.target && ev.target.closest ? ev.target.closest('button,[role="button"]') : null;
                    if (!el || el.closest('#cos-cws-bar')) return;
                    var label = ((el.innerText || el.getAttribute('aria-label') || '') + '').trim().toLowerCase();
                    if (label.indexOf('add to chrome') !== -1 || label === 'install') {
                      ev.preventDefault();
                      ev.stopPropagation();
                      var barBtn = document.querySelector('#cos-cws-bar button');
                      triggerInstall(id, barBtn);
                    }
                  }, true);
                  var origPush = history.pushState;
                  history.pushState = function(){ var r = origPush.apply(this, arguments); setTimeout(syncBar, 120); return r; };
                  var origRep = history.replaceState;
                  history.replaceState = function(){ var r = origRep.apply(this, arguments); setTimeout(syncBar, 120); return r; };
                  window.addEventListener('popstate', function(){ setTimeout(syncBar, 120); });
                  setInterval(syncBar, 1500);
                }
                syncBar();
              } catch(e){}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    /**
     * Builds the JavaScript `window.chrome` / `window.browser` shim exposing common MV2/MV3 APIs
     * to both content scripts and extension popup/options pages.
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

        return """
            (function(){
              if (window.__cosExtShimLoaded_${ext.id.replace(Regex("[^a-zA-Z0-9]"), "_")}) return;
              window.__cosExtShimLoaded_${ext.id.replace(Regex("[^a-zA-Z0-9]"), "_")} = true;
              const EXT_ID = $extIdQ;
              const BASE_URL = $baseQ;
              const MANIFEST = { name: $extNameQ, version: $extVerQ, manifest_version: ${ext.manifestVersion}, permissions: $permsQ };
              const memStorage = {
                local: $localData,
                sync: $syncData,
                session: $sessionData
              };
              const msgListeners = [];
              const storageListeners = [];

              function makeEvent(list) {
                return {
                  addListener: (fn) => { if (typeof fn === 'function') list.push(fn); },
                  removeListener: (fn) => { const i = list.indexOf(fn); if (i >= 0) list.splice(i, 1); },
                  hasListener: (fn) => list.includes(fn)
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
                    try {
                      if (window.CosExtBridge && CosExtBridge.storageSet) {
                        CosExtBridge.storageSet(EXT_ID, area, JSON.stringify(items || {}));
                      }
                    } catch(e){}
                    storageListeners.forEach(fn => { try { fn(changes, area); } catch(e){} });
                    if (typeof cb === 'function') cb();
                    return Promise.resolve();
                  },
                  remove: function(keys, cb) {
                    const arr = Array.isArray(keys) ? keys : [keys];
                    const store = memStorage[area] || {};
                    arr.forEach(k => delete store[k]);
                    try {
                      if (window.CosExtBridge && CosExtBridge.storageRemove) {
                        CosExtBridge.storageRemove(EXT_ID, area, JSON.stringify(arr));
                      }
                    } catch(e){}
                    if (typeof cb === 'function') cb();
                    return Promise.resolve();
                  },
                  clear: function(cb) {
                    memStorage[area] = {};
                    try {
                      if (window.CosExtBridge && CosExtBridge.storageClear) {
                        CosExtBridge.storageClear(EXT_ID, area);
                      }
                    } catch(e){}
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
                onMessage: makeEvent(msgListeners),
                onInstalled: makeEvent([]),
                onStartup: makeEvent([]),
                openOptionsPage: () => {
                  try { if (window.CosExtBridge && CosExtBridge.openOptions) CosExtBridge.openOptions(EXT_ID); } catch(e){}
                  return Promise.resolve();
                },
                sendMessage: function(msg, cb) {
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

              c.storage = {
                local: makeStorageArea('local'),
                sync: makeStorageArea('sync'),
                session: makeStorageArea('session'),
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
                }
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
                }
              });

              c.action = c.browserAction = Object.assign(c.action || {}, {
                setBadgeText: () => Promise.resolve(),
                setBadgeBackgroundColor: () => Promise.resolve(),
                setTitle: () => Promise.resolve(),
                setIcon: () => Promise.resolve(),
                onClicked: makeEvent([])
              });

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
