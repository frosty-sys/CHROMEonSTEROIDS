package com.frostysys.chrome.ext

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.model.ChromeExtension
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Persistent headless WebView host for enabled WebExtension background pages,
 * MV2 background scripts, and MV3 service workers (including ES modules).
 *
 * Also acts as the central message router connecting:
 *  - Extension background context
 *  - Active popup / options sheets
 *  - Active browser tab content scripts
 */
object ExtensionBackgroundHost {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val bgWebViews = ConcurrentHashMap<String, WebView>()
    private val popupWebViews = ConcurrentHashMap<String, MutableList<WeakReference<WebView>>>()
    @Volatile
    private var activeTabWebViewRef: WeakReference<WebView>? = null
    @Volatile
    private var activeTabUrl: String = ""
    @Volatile
    private var activeTabTitle: String = ""

    private val proxyClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun registerActiveTab(webView: WebView?, url: String, title: String) {
        activeTabWebViewRef = webView?.let { WeakReference(it) }
        activeTabUrl = url
        activeTabTitle = title
    }

    fun registerPopupWebView(extId: String, webView: WebView) {
        val list = popupWebViews.getOrPut(extId) { mutableListOf() }
        synchronized(list) {
            list.removeAll { it.get() == null || it.get() === webView }
            list.add(WeakReference(webView))
        }
    }

    fun unregisterPopupWebView(extId: String, webView: WebView) {
        val list = popupWebViews[extId] ?: return
        synchronized(list) {
            list.removeAll { it.get() == null || it.get() === webView }
        }
    }

    fun ensureAllRunning(ctx: Context) {
        if (!ChromePrefs.isExtensionsEnabled(ctx)) return
        val appCtx = ctx.applicationContext
        ExtensionStore.list(appCtx)
            .filter { it.enabled && hasBackground(it) }
            .forEach { ensureRunning(appCtx, it) }
    }

    private fun hasBackground(ext: ChromeExtension): Boolean =
        ext.backgroundPage.isNotBlank() || ext.backgroundScript.isNotBlank() || ext.backgroundScripts.isNotEmpty()

    @SuppressLint("SetJavaScriptEnabled")
    fun ensureRunning(ctx: Context, ext: ChromeExtension) {
        if (!ext.enabled || !hasBackground(ext) || !ChromePrefs.isExtensionsEnabled(ctx)) return
        if (bgWebViews.containsKey(ext.id)) return
        val appCtx = ctx.applicationContext
        mainHandler.post {
            if (bgWebViews.containsKey(ext.id)) return@post
            runCatching {
                val wv = WebView(appCtx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.allowFileAccess = false
                    addJavascriptInterface(createBridge(appCtx, ext, isBackground = true), "CosExtBridge")
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                            val uri = request?.url ?: return null
                            if (ExtensionEngine.matchesExtensionOrigin(uri.toString(), ext.id)) {
                                return ExtensionEngine.interceptExtensionResource(appCtx, ext.id, uri, ext, activeTabUrl)
                            }
                            return super.shouldInterceptRequest(view, request)
                        }
                    }
                }
                bgWebViews[ext.id] = wv
                val targetPage = when {
                    ext.backgroundPage.isNotBlank() -> ext.backgroundPage.trimStart('/')
                    else -> "__cos_background__.html"
                }
                wv.loadUrl("${ExtensionEngine.baseOriginFor(ext.id)}/$targetPage")
            }
        }
    }

    fun restartExtension(ctx: Context, ext: ChromeExtension) {
        stopExtension(ext.id)
        if (ext.enabled) ensureRunning(ctx, ext)
    }

    fun stopExtension(extId: String) {
        mainHandler.post {
            bgWebViews.remove(extId)?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.destroy()
                }
            }
        }
    }

    fun stopAll() {
        val ids = bgWebViews.keys.toList()
        ids.forEach { stopExtension(it) }
    }

    /** Route a message from popup/content/background to all sibling contexts for this extension. */
    fun routeMessage(extId: String, msgJson: String, source: String) {
        val safeJson = msgJson.ifBlank { "null" }
        val js = "if(window.__cosDispatchExtMessage){try{window.__cosDispatchExtMessage($safeJson,${JSONObject.quote(source)});}catch(e){}}"
        mainHandler.post {
            if (source != "background") {
                bgWebViews[extId]?.evaluateJavascript(js, null)
            }
            if (source != "content") {
                activeTabWebViewRef?.get()?.evaluateJavascript(js, null)
            }
            if (source != "popup") {
                popupWebViews[extId]?.let { list ->
                    synchronized(list) {
                        list.removeAll { it.get() == null }
                        list.forEach { it.get()?.evaluateJavascript(js, null) }
                    }
                }
            }
        }
    }

    /** Notify all extension contexts when storage changes. */
    fun notifyStorageChanged(extId: String, area: String, changesJson: String) {
        val js = "if(window.__cosDispatchStorageChanged){try{window.__cosDispatchStorageChanged(${JSONObject.quote(area)},$changesJson);}catch(e){}}"
        mainHandler.post {
            bgWebViews[extId]?.evaluateJavascript(js, null)
            activeTabWebViewRef?.get()?.evaluateJavascript(js, null)
            popupWebViews[extId]?.let { list ->
                synchronized(list) {
                    list.removeAll { it.get() == null }
                    list.forEach { it.get()?.evaluateJavascript(js, null) }
                }
            }
        }
    }

    /** CORS-bypassing native HTTP fetch helper for extension host_permissions & SponsorBlock API. */
    fun performNativeFetch(url: String, method: String = "GET", body: String = "", contentType: String = "application/json"): String {
        return runCatching {
            val cleanUrl = url.trim()
            if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
                return JSONObject().put("ok", false).put("status", 0).put("body", "Unsupported URL scheme").toString()
            }
            val upper = method.uppercase().ifBlank { "GET" }
            val reqBuilder = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/134.0.0.0 Safari/537.36")
            if (upper == "POST" || upper == "PUT" || upper == "PATCH") {
                reqBuilder.method(upper, body.toRequestBody(contentType.toMediaTypeOrNull()))
            } else {
                reqBuilder.method(upper, null)
            }
            proxyClient.newCall(reqBuilder.build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                JSONObject()
                    .put("ok", resp.isSuccessful)
                    .put("status", resp.code)
                    .put("contentType", resp.header("Content-Type").orEmpty())
                    .put("body", text)
                    .toString()
            }
        }.getOrElse { err ->
            JSONObject()
                .put("ok", false)
                .put("status", 0)
                .put("body", err.message.orEmpty())
                .toString()
        }
    }

    private fun createBridge(appCtx: Context, ext: ChromeExtension, isBackground: Boolean) = object {
        @JavascriptInterface
        fun storageSet(extId: String, area: String, itemsJson: String) {
            runCatching {
                val obj = JSONObject(itemsJson)
                ExtensionStore.setStorageKeys(appCtx, extId, area, obj)
                val changes = JSONObject()
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    changes.put(k, JSONObject().put("newValue", obj.opt(k)))
                }
                notifyStorageChanged(extId, area, changes.toString())
            }
        }

        @JavascriptInterface
        fun storageRemove(extId: String, area: String, keysJson: String) {
            runCatching {
                val arr = JSONArray(keysJson)
                val keys = (0 until arr.length()).map { arr.optString(it) }
                ExtensionStore.removeStorageKeys(appCtx, extId, area, keys)
            }
        }

        @JavascriptInterface
        fun storageClear(extId: String, area: String) {
            ExtensionStore.clearStorage(appCtx, extId, area)
        }

        @JavascriptInterface
        fun queryTabsJson(): String = JSONArray().put(
            JSONObject().apply {
                put("id", 1)
                put("index", 0)
                put("windowId", 1)
                put("active", true)
                put("highlighted", true)
                put("currentWindow", true)
                put("url", activeTabUrl)
                put("title", activeTabTitle)
                put("status", "complete")
            }
        ).toString()

        @JavascriptInterface
        fun sendMessageToActiveTab(extId: String, msgJson: String) {
            routeMessage(extId, msgJson, if (isBackground) "background" else "popup")
        }

        @JavascriptInterface
        fun routeRuntimeMessage(extId: String, msgJson: String, source: String) {
            routeMessage(extId, msgJson, source)
        }

        @JavascriptInterface
        fun nativeFetch(url: String, method: String, body: String, contentType: String): String {
            return performNativeFetch(url, method, body, contentType)
        }

        @JavascriptInterface
        fun executeScriptOnActiveTab(extId: String, code: String, fileRel: String) {
            mainHandler.post {
                val wv = activeTabWebViewRef?.get() ?: return@post
                val script = if (code.isNotBlank()) code else {
                    val f = java.io.File(ExtensionStore.extensionDir(appCtx, extId), fileRel.trimStart('/'))
                    if (f.isFile) runCatching { f.readText(Charsets.UTF_8) }.getOrDefault("") else ""
                }
                if (script.isNotBlank()) {
                    wv.evaluateJavascript("(function(){try{\n$script\n}catch(e){console.warn('[COS Ext $extId]',e);}})();", null)
                }
            }
        }

        @JavascriptInterface
        fun insertCssOnActiveTab(extId: String, cssCode: String, fileRel: String) {
            mainHandler.post {
                val wv = activeTabWebViewRef?.get() ?: return@post
                val css = if (cssCode.isNotBlank()) cssCode else {
                    val f = java.io.File(ExtensionStore.extensionDir(appCtx, extId), fileRel.trimStart('/'))
                    if (f.isFile) runCatching { f.readText(Charsets.UTF_8) }.getOrDefault("") else ""
                }
                if (css.isNotBlank()) {
                    val q = JSONObject.quote(css)
                    wv.evaluateJavascript(
                        "(function(){var s=document.createElement('style');s.textContent=$q;(document.head||document.documentElement).appendChild(s);})();",
                        null
                    )
                }
            }
        }
    }
}
