package com.frostysys.chrome.ext

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.model.ChromeExtension
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Locale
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
 *
 * Security hardening:
 *  - Enforces strict extension-ID scoping on every bridge method (ignores forged extId args)
 *  - Validates all script/CSS paths through `ExtensionStore.resolveSafeExtensionFile`
 *  - Blocks private/loopback/link-local targets in nativeFetch proxy (SSRF protection)
 *  - Uses `JSONObject.quote` + `JSON.parse` for every JS data interpolation
 *  - Caps active headless background hosts at 8 (LRU eviction) and trims on low memory
 */
object ExtensionBackgroundHost {

    private const val MAX_BG_HOSTS = 8
    private const val MAX_FETCH_BYTES = 8 * 1024 * 1024

    private val mainHandler = Handler(Looper.getMainLooper())
    private val bgLock = Any()
    private val bgWebViews = object : LinkedHashMap<String, WebView>(16, 0.75f, true) {}
    private val popupWebViews = ConcurrentHashMap<String, MutableList<WeakReference<WebView>>>()

    @Volatile
    private var activeTabWebViewRef: WeakReference<WebView>? = null
    @Volatile
    private var activeTabUrl: String = ""
    @Volatile
    private var activeTabTitle: String = ""
    @Volatile
    var tabsProvider: (() -> String)? = null

    private val ssrfSafeDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val host = hostname.trim().lowercase(Locale.US)
            if (host.isBlank() || host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
                throw UnknownHostException("Blocked internal host: $host")
            }
            val addrs = Dns.SYSTEM.lookup(hostname)
            if (addrs.isEmpty() || addrs.any { isBlockedAddress(it) }) {
                throw UnknownHostException("Blocked private or reserved address for $host")
            }
            return addrs
        }
    }

    private val proxyClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .dns(ssrfSafeDns)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(false)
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

    fun queryTabsSnapshotJson(): String {
        tabsProvider?.invoke()?.takeIf { it.isNotBlank() }?.let { return it }
        return JSONArray().put(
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
    }

    fun ensureAllRunning(ctx: Context) {
        if (!ChromePrefs.isExtensionsEnabled(ctx)) return
        val appCtx = ctx.applicationContext
        ExtensionStore.list(appCtx)
            .filter { it.enabled && hasBackground(it) }
            .take(MAX_BG_HOSTS)
            .forEach { ensureRunning(appCtx, it) }
    }

    private fun hasBackground(ext: ChromeExtension): Boolean =
        ext.backgroundPage.isNotBlank() || ext.backgroundScript.isNotBlank() || ext.backgroundScripts.isNotEmpty()

    @SuppressLint("SetJavaScriptEnabled")
    fun ensureRunning(ctx: Context, ext: ChromeExtension) {
        if (!ext.enabled || !hasBackground(ext) || !ChromePrefs.isExtensionsEnabled(ctx)) return
        synchronized(bgLock) {
            if (bgWebViews.containsKey(ext.id)) {
                bgWebViews[ext.id] // touch LRU
                return
            }
        }
        val appCtx = ctx.applicationContext
        mainHandler.post {
            val evicted = mutableListOf<WebView>()
            synchronized(bgLock) {
                if (bgWebViews.containsKey(ext.id)) return@post
                while (bgWebViews.size >= MAX_BG_HOSTS) {
                    val it = bgWebViews.entries.iterator()
                    if (!it.hasNext()) break
                    val oldest = it.next()
                    it.remove()
                    evicted.add(oldest.value)
                }
            }
            evicted.forEach { wv -> runCatching { wv.stopLoading(); wv.destroy() } }

            runCatching {
                val wv = WebView(appCtx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    @Suppress("DEPRECATION")
                    settings.allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    settings.allowUniversalAccessFromFileURLs = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    val bgWvRef = WeakReference(this)
                    addJavascriptInterface(createBridge(appCtx, ext, isBackground = true, hostWebViewRef = bgWvRef), "CosExtBridge")
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val u = request?.url?.toString().orEmpty()
                            // Strictly confine background WebView to this extension's own virtual origin
                            return !ExtensionEngine.matchesExtensionOrigin(u, ext.id)
                        }

                        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                            val uri = request?.url ?: return null
                            if (ExtensionEngine.matchesExtensionOrigin(uri.toString(), ext.id)) {
                                return ExtensionEngine.interceptExtensionResource(appCtx, ext.id, uri, ext, activeTabUrl)
                            }
                            return super.shouldInterceptRequest(view, request)
                        }
                    }
                }
                synchronized(bgLock) {
                    bgWebViews[ext.id] = wv
                }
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
            val wv = synchronized(bgLock) { bgWebViews.remove(extId) }
            wv?.let {
                runCatching {
                    it.stopLoading()
                    it.destroy()
                }
            }
        }
    }

    fun stopAll() {
        val ids = synchronized(bgLock) { bgWebViews.keys.toList() }
        ids.forEach { stopExtension(it) }
    }

    /** Trim idle background hosts under memory pressure (keeps up to 2 most recent). */
    fun trimMemory(keepCount: Int = 2) {
        mainHandler.post {
            val toDestroy = mutableListOf<WebView>()
            synchronized(bgLock) {
                while (bgWebViews.size > keepCount) {
                    val it = bgWebViews.entries.iterator()
                    if (!it.hasNext()) break
                    val entry = it.next()
                    it.remove()
                    toDestroy.add(entry.value)
                }
            }
            toDestroy.forEach { wv -> runCatching { wv.stopLoading(); wv.destroy() } }
        }
    }

    private fun getBgWebView(extId: String): WebView? = synchronized(bgLock) { bgWebViews[extId] }

    private fun safeJsCall(fnExpr: String, vararg argJsonStrings: String): String {
        val args = argJsonStrings.joinToString(",") { "JSON.parse(${JSONObject.quote(it)})" }
        return "try{if($fnExpr){$fnExpr($args);}}catch(e){}"
    }

    /** Route a message from popup/content/background to sibling contexts for this extension with optional reqId. */
    fun routeMessage(extId: String, msgJson: String, source: String, reqId: String = "") {
        val payload = msgJson.ifBlank { "null" }
        val extQ = JSONObject.quote(extId)
        val srcQ = JSONObject.quote(source)
        val reqQ = JSONObject.quote(reqId)
        val payloadQ = JSONObject.quote(payload)
        val js = "try{if(window.__cosDispatchExtMessage){window.__cosDispatchExtMessage($extQ,JSON.parse($payloadQ),$srcQ,$reqQ);}}catch(e){}"
        mainHandler.post {
            if (source != "background") {
                getBgWebView(extId)?.evaluateJavascript(js, null)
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

    /** Route an async `sendResponse(reply)` back to the sender awaiting `reqId`. */
    fun routeMessageReply(extId: String, reqId: String, replyJson: String) {
        if (reqId.isBlank()) return
        val extQ = JSONObject.quote(extId)
        val reqQ = JSONObject.quote(reqId)
        val replyQ = JSONObject.quote(replyJson.ifBlank { "null" })
        val js = "try{if(window.__cosResolveExtReply){window.__cosResolveExtReply($extQ,$reqQ,JSON.parse($replyQ));}}catch(e){}"
        mainHandler.post {
            getBgWebView(extId)?.evaluateJavascript(js, null)
            activeTabWebViewRef?.get()?.evaluateJavascript(js, null)
            popupWebViews[extId]?.let { list ->
                synchronized(list) {
                    list.removeAll { it.get() == null }
                    list.forEach { it.get()?.evaluateJavascript(js, null) }
                }
            }
        }
    }

    /** Dispatch lifecycle events (`onInstalled`, `onStartup`) to an extension's background context. */
    fun dispatchLifecycleEvent(extId: String, eventName: String, detailJson: String = "{}") {
        val extQ = JSONObject.quote(extId)
        val evQ = JSONObject.quote(eventName)
        val detailQ = JSONObject.quote(detailJson.ifBlank { "{}" })
        val js = "try{if(window.__cosDispatchLifecycle){window.__cosDispatchLifecycle($extQ,$evQ,JSON.parse($detailQ));}}catch(e){}"
        mainHandler.post {
            getBgWebView(extId)?.evaluateJavascript(js, null)
        }
    }

    /** Notify active extension background hosts of tab navigation updates. */
    fun notifyTabEvent(eventName: String, tabId: Int, url: String, title: String) {
        val info = JSONObject()
            .put("id", tabId)
            .put("url", url)
            .put("title", title)
            .put("active", true)
            .put("status", "complete")
            .toString()
        val evQ = JSONObject.quote(eventName)
        val infoQ = JSONObject.quote(info)
        mainHandler.post {
            val entries = synchronized(bgLock) { bgWebViews.entries.toList() }
            for ((extId, wv) in entries) {
                val extQ = JSONObject.quote(extId)
                val js = "try{if(window.__cosDispatchTabEvent){window.__cosDispatchTabEvent($extQ,$evQ,JSON.parse($infoQ));}}catch(e){}"
                wv.evaluateJavascript(js, null)
            }
        }
    }

    /** Notify all extension contexts when storage changes. */
    fun notifyStorageChanged(extId: String, area: String, changesJson: String) {
        val extQ = JSONObject.quote(extId)
        val areaQ = JSONObject.quote(area)
        val changesQ = JSONObject.quote(changesJson.ifBlank { "{}" })
        val js = "try{if(window.__cosDispatchStorageChanged){window.__cosDispatchStorageChanged($extQ,$areaQ,JSON.parse($changesQ));}}catch(e){}"
        mainHandler.post {
            getBgWebView(extId)?.evaluateJavascript(js, null)
            activeTabWebViewRef?.get()?.evaluateJavascript(js, null)
            popupWebViews[extId]?.let { list ->
                synchronized(list) {
                    list.removeAll { it.get() == null }
                    list.forEach { it.get()?.evaluateJavascript(js, null) }
                }
            }
        }
    }

    private fun isBlockedAddress(addr: InetAddress): Boolean {
        if (addr.isLoopbackAddress ||
            addr.isAnyLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isLinkLocalAddress ||
            addr.isMulticastAddress
        ) return true
        val bytes = addr.address
        if (addr is Inet4Address && bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            // CGNAT 100.64.0.0/10, 0.0.0.0/8, benchmarking 198.18.0.0/15, reserved 240.0.0.0/4
            if (b0 == 100 && b1 in 64..127) return true
            if (b0 == 0) return true
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return true
            if (b0 >= 240) return true
        }
        if (addr is Inet6Address && bytes.size == 16) {
            // Unique local fc00::/7
            val first = bytes[0].toInt() and 0xFF
            if ((first and 0xFE) == 0xFC) return true
            // IPv4-mapped IPv6 ::ffff:a.b.c.d
            val isV4Mapped = (0..9).all { bytes[it].toInt() == 0 } &&
                (bytes[10].toInt() and 0xFF) == 0xFF &&
                (bytes[11].toInt() and 0xFF) == 0xFF
            if (isV4Mapped) {
                val mappedV4 = InetAddress.getByAddress(bytes.copyOfRange(12, 16))
                return isBlockedAddress(mappedV4)
            }
        }
        return false
    }

    private fun isBlockedSsrfHost(urlStr: String): Boolean {
        val uri = runCatching { Uri.parse(urlStr) }.getOrNull() ?: return true
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "https" && scheme != "http") return true
        val host = uri.host?.trim()?.lowercase(Locale.US).orEmpty()
        if (host.isBlank() || host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return true
        return runCatching {
            val addrs = InetAddress.getAllByName(host)
            addrs.isEmpty() || addrs.any { isBlockedAddress(it) }
        }.getOrDefault(true) // Fail closed on DNS failure
    }

    /** CORS-bypassing native HTTP fetch helper strictly for privileged extension background/popup contexts. */
    fun performNativeFetch(url: String, method: String = "GET", body: String = "", contentType: String = "application/json"): String =
        performNativeFetchWithHeaders(url, method, "{}", body, contentType)

    /** Enhanced native fetch preserving custom request headers and returning response headers/status/body. */
    fun performNativeFetchWithHeaders(
        url: String,
        method: String = "GET",
        headersJson: String = "{}",
        body: String = "",
        contentType: String = "application/json"
    ): String {
        return runCatching {
            var currentUrl = url.trim()
            var redirectCount = 0
            val upper = method.uppercase(Locale.US).ifBlank { "GET" }

            while (redirectCount <= 5) {
                if (!currentUrl.startsWith("http://", true) && !currentUrl.startsWith("https://", true)) {
                    return JSONObject().put("ok", false).put("status", 0).put("body", "Unsupported URL scheme").toString()
                }
                if (isBlockedSsrfHost(currentUrl)) {
                    return JSONObject().put("ok", false).put("status", 403).put("body", "Blocked private or loopback destination").toString()
                }

                val reqBuilder = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/134.0.0.0 Safari/537.36")

                var effectiveContentType = contentType
                runCatching {
                    val hObj = JSONObject(headersJson.ifBlank { "{}" })
                    val keys = hObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = hObj.optString(k)
                        if (k.equals("host", true) || k.equals("content-length", true)) continue
                        if (k.equals("content-type", true) && v.isNotBlank()) effectiveContentType = v
                        reqBuilder.header(k, v)
                    }
                }

                if (upper == "POST" || upper == "PUT" || upper == "PATCH") {
                    reqBuilder.method(upper, body.toRequestBody(effectiveContentType.toMediaTypeOrNull()))
                } else {
                    reqBuilder.method(upper, null)
                }

                proxyClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code in listOf(301, 302, 303, 307, 308)) {
                        val loc = resp.header("Location")
                        if (!loc.isNullOrBlank()) {
                            currentUrl = Uri.parse(currentUrl).buildUpon().let {
                                runCatching { java.net.URI(currentUrl).resolve(loc).toString() }.getOrDefault(loc)
                            }
                            redirectCount++
                            return@use
                        }
                    }
                    val respBytes = resp.body?.byteStream()?.use { stream ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val n = stream.read(buf)
                            if (n <= 0) break
                            total += n
                            if (total > MAX_FETCH_BYTES) break
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    } ?: ByteArray(0)
                    val respHeaders = JSONObject()
                    for (name in resp.headers.names()) {
                        respHeaders.put(name, resp.header(name).orEmpty())
                    }
                    return JSONObject()
                        .put("ok", resp.isSuccessful)
                        .put("status", resp.code)
                        .put("statusText", resp.message)
                        .put("contentType", resp.header("Content-Type").orEmpty())
                        .put("headers", respHeaders)
                        .put("url", currentUrl)
                        .put("body", String(respBytes, Charsets.UTF_8))
                        .toString()
                }
            }
            JSONObject().put("ok", false).put("status", 310).put("body", "Too many redirects").toString()
        }.getOrElse { err ->
            JSONObject()
                .put("ok", false)
                .put("status", 0)
                .put("body", err.message.orEmpty())
                .toString()
        }
    }

    private fun isCallerOriginTrusted(extId: String, hostWebViewRef: WeakReference<WebView>?): Boolean {
        if (hostWebViewRef == null) return true
        val wv = hostWebViewRef.get() ?: return false
        var current = ""
        if (Looper.myLooper() == Looper.getMainLooper()) {
            current = wv.url.orEmpty()
        } else {
            val latch = java.util.concurrent.CountDownLatch(1)
            mainHandler.post {
                current = wv.url.orEmpty()
                latch.countDown()
            }
            latch.await(500, TimeUnit.MILLISECONDS)
        }
        return current.isNotBlank() && ExtensionEngine.matchesExtensionOrigin(current, extId)
    }

    private fun createBridge(
        appCtx: Context,
        ext: ChromeExtension,
        isBackground: Boolean,
        hostWebViewRef: WeakReference<WebView>? = null
    ) = object {
        // Every method enforces `ext.id` and validates the calling WebView's active origin.
        @JavascriptInterface
        fun storageSet(@Suppress("UNUSED_PARAMETER") extId: String, area: String, itemsJson: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            runCatching {
                val obj = JSONObject(itemsJson)
                ExtensionStore.setStorageKeys(appCtx, ext.id, area, obj)
                val changes = JSONObject()
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    changes.put(k, JSONObject().put("newValue", obj.opt(k)))
                }
                notifyStorageChanged(ext.id, area, changes.toString())
            }
        }

        @JavascriptInterface
        fun storageRemove(@Suppress("UNUSED_PARAMETER") extId: String, area: String, keysJson: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            runCatching {
                val arr = JSONArray(keysJson)
                val keys = (0 until arr.length()).map { arr.optString(it) }
                ExtensionStore.removeStorageKeys(appCtx, ext.id, area, keys)
            }
        }

        @JavascriptInterface
        fun storageClear(@Suppress("UNUSED_PARAMETER") extId: String, area: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            ExtensionStore.clearStorage(appCtx, ext.id, area)
        }

        @JavascriptInterface
        fun queryTabsJson(): String {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return "[]"
            return queryTabsSnapshotJson()
        }

        @JavascriptInterface
        fun sendMessageToActiveTab(@Suppress("UNUSED_PARAMETER") extId: String, msgJson: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            routeMessage(ext.id, msgJson, if (isBackground) "background" else "popup", "")
        }

        @JavascriptInterface
        fun sendMessageToActiveTabWithReply(@Suppress("UNUSED_PARAMETER") extId: String, msgJson: String, reqId: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            routeMessage(ext.id, msgJson, if (isBackground) "background" else "popup", reqId)
        }

        @JavascriptInterface
        fun routeRuntimeMessage(@Suppress("UNUSED_PARAMETER") extId: String, msgJson: String, source: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            routeMessage(ext.id, msgJson, source, "")
        }

        @JavascriptInterface
        fun routeRuntimeMessageWithId(@Suppress("UNUSED_PARAMETER") extId: String, msgJson: String, source: String, reqId: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            routeMessage(ext.id, msgJson, source, reqId)
        }

        @JavascriptInterface
        fun replyRuntimeMessage(@Suppress("UNUSED_PARAMETER") extId: String, reqId: String, replyJson: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            routeMessageReply(ext.id, reqId, replyJson)
        }

        @JavascriptInterface
        fun nativeFetch(url: String, method: String, body: String, contentType: String): String {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) {
                return JSONObject().put("ok", false).put("status", 403).put("body", "Untrusted caller origin").toString()
            }
            return performNativeFetch(url, method, body, contentType)
        }

        @JavascriptInterface
        fun nativeFetchWithHeaders(url: String, method: String, headersJson: String, body: String, contentType: String): String {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) {
                return JSONObject().put("ok", false).put("status", 403).put("body", "Untrusted caller origin").toString()
            }
            return performNativeFetchWithHeaders(url, method, headersJson, body, contentType)
        }

        @JavascriptInterface
        fun getDynamicRulesJson(): String {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return "[]"
            return ExtensionRuleEngine.getDynamicRulesJson(ext.id)
        }

        @JavascriptInterface
        fun updateDynamicRules(removeIdsJson: String, addRulesJson: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            ExtensionRuleEngine.updateDynamicRules(ext.id, removeIdsJson, addRulesJson)
        }

        @JavascriptInterface
        fun executeScriptOnActiveTab(@Suppress("UNUSED_PARAMETER") extId: String, code: String, fileRel: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            mainHandler.post {
                val wv = activeTabWebViewRef?.get() ?: return@post
                val script = if (code.isNotBlank()) code else {
                    val f = ExtensionStore.resolveSafeExtensionFile(appCtx, ext.id, fileRel) ?: return@post
                    if (f.isFile) runCatching { f.readText(Charsets.UTF_8) }.getOrDefault("") else ""
                }
                if (script.isNotBlank()) {
                    val safeTag = JSONObject.quote("[COS Ext ${ext.id}]")
                    wv.evaluateJavascript("(function(){try{\n$script\n}catch(e){console.warn($safeTag,e);}})();", null)
                }
            }
        }

        @JavascriptInterface
        fun insertCssOnActiveTab(@Suppress("UNUSED_PARAMETER") extId: String, cssCode: String, fileRel: String) {
            if (!isCallerOriginTrusted(ext.id, hostWebViewRef)) return
            mainHandler.post {
                val wv = activeTabWebViewRef?.get() ?: return@post
                val css = if (cssCode.isNotBlank()) cssCode else {
                    val f = ExtensionStore.resolveSafeExtensionFile(appCtx, ext.id, fileRel) ?: return@post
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
