package com.frostysys.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.SslErrorHandler
import android.webkit.WebSettings
import com.frostysys.runtime.RnaAssetServer
import java.util.Locale

/**
 * Centralized WebView navigation, settings, SSL, and Intent redirection security policy
 * shared across all 7 WebViews in RNA. TV.
 */
object RnaWebSecurityPolicy {

    private const val URI_GRANT_FLAGS_MASK =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION

    /**
     * Pure-JVM check for whether a URL is safe to navigate inside a WebView.
     * Allows `http://` and `https://` (including private LAN dashboards like 192.168.x.x).
     * Blocks `file://`, `content://`, `data:`, `javascript:`, and `about:srcdoc`.
     * Blocks `appassets.rnatv.local` unless [allowVirtualOrigin] is true (verified .rna/Wasm bundle).
     */
    fun isAllowedWebNavigation(url: String, allowVirtualOrigin: Boolean = false): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("file:") ||
            lower.startsWith("content:") ||
            lower.startsWith("data:") ||
            lower.startsWith("javascript:") ||
            lower.startsWith("vbscript:") ||
            lower.startsWith("blob:")
        ) {
            return false
        }
        if (RnaAssetServer.isVirtualOriginUrl(trimmed)) {
            return allowVirtualOrigin
        }
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    /**
     * Applies baseline hardened WebSettings to any WebView while preserving JS/DOM storage
     * for modern sites, private LAN dashboards, and `.rna`/Wasm web apps.
     */
    fun applyHardenedWebSettings(
        settings: WebSettings,
        javaScriptEnabled: Boolean = true,
        domStorageEnabled: Boolean = true,
        databaseEnabled: Boolean? = null,
        loadWithOverviewMode: Boolean? = null,
        useWideViewPort: Boolean? = null,
        mediaPlaybackRequiresUserGesture: Boolean? = null,
        cacheMode: Int? = null,
        supportZoom: Boolean? = null,
        builtInZoomControls: Boolean? = null,
        displayZoomControls: Boolean? = null,
        supportMultipleWindows: Boolean? = false,
        javaScriptCanOpenWindowsAutomatically: Boolean? = null,
        textZoom: Int? = null,
        userAgentString: String? = null
    ) {
        settings.javaScriptEnabled = javaScriptEnabled
        settings.domStorageEnabled = domStorageEnabled
        databaseEnabled?.let { settings.databaseEnabled = it }
        loadWithOverviewMode?.let { settings.loadWithOverviewMode = it }
        useWideViewPort?.let { settings.useWideViewPort = it }
        mediaPlaybackRequiresUserGesture?.let { settings.mediaPlaybackRequiresUserGesture = it }
        cacheMode?.let { settings.cacheMode = it }
        supportZoom?.let { settings.setSupportZoom(it) }
        builtInZoomControls?.let { settings.builtInZoomControls = it }
        displayZoomControls?.let { settings.displayZoomControls = it }
        supportMultipleWindows?.let { settings.setSupportMultipleWindows(it) }
        javaScriptCanOpenWindowsAutomatically?.let { settings.javaScriptCanOpenWindowsAutomatically = it }
        textZoom?.let { settings.textZoom = it }
        userAgentString?.let { settings.userAgentString = it }
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    }

    /**
     * Centralized WebView setup shared across all 7 WebViews in RNA. TV.
     */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    fun configureWebView(
        webView: android.webkit.WebView,
        acceptCookies: Boolean = false,
        acceptThirdPartyCookies: Boolean = false,
        hardwareLayer: Boolean = false,
        importantRendererPriority: Boolean = false,
        javaScriptEnabled: Boolean = true,
        domStorageEnabled: Boolean = true,
        databaseEnabled: Boolean? = null,
        loadWithOverviewMode: Boolean? = null,
        useWideViewPort: Boolean? = null,
        mediaPlaybackRequiresUserGesture: Boolean? = null,
        cacheMode: Int? = null,
        supportZoom: Boolean? = null,
        builtInZoomControls: Boolean? = null,
        displayZoomControls: Boolean? = null,
        supportMultipleWindows: Boolean? = false,
        javaScriptCanOpenWindowsAutomatically: Boolean? = null,
        textZoom: Int? = null,
        userAgentString: String? = null
    ) {
        if (hardwareLayer) {
            webView.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
        }
        if (importantRendererPriority && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            webView.setRendererPriorityPolicy(android.webkit.WebView.RENDERER_PRIORITY_IMPORTANT, true)
        }
        if (acceptCookies) {
            android.webkit.CookieManager.getInstance().setAcceptCookie(true)
        }
        if (acceptThirdPartyCookies) {
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        }
        applyHardenedWebSettings(
            settings = webView.settings,
            javaScriptEnabled = javaScriptEnabled,
            domStorageEnabled = domStorageEnabled,
            databaseEnabled = databaseEnabled,
            loadWithOverviewMode = loadWithOverviewMode,
            useWideViewPort = useWideViewPort,
            mediaPlaybackRequiresUserGesture = mediaPlaybackRequiresUserGesture,
            cacheMode = cacheMode,
            supportZoom = supportZoom,
            builtInZoomControls = builtInZoomControls,
            displayZoomControls = displayZoomControls,
            supportMultipleWindows = supportMultipleWindows,
            javaScriptCanOpenWindowsAutomatically = javaScriptCanOpenWindowsAutomatically,
            textZoom = textZoom,
            userAgentString = userAgentString
        )
    }

    /**
     * Always fails closed on TLS/SSL certificate errors.
     */
    fun handleSslError(handler: SslErrorHandler?) {
        handler?.cancel()
    }

    /**
     * Strips dangerous fields and URI grant flags from a parsed external Intent in place.
     * Pure-helper split for easy unit testing without Android PackageManager resolution.
     */
    fun sanitizeExternalIntent(intent: Intent, selfPackageName: String): Intent? {
        intent.component = null
        intent.selector = null
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.flags = (intent.flags and URI_GRANT_FLAGS_MASK.inv()) or Intent.FLAG_ACTIVITY_NEW_TASK
        val targetPkg = intent.`package`
        if (!targetPkg.isNullOrBlank() && targetPkg.equals(selfPackageName, ignoreCase = false)) {
            return null
        }
        val scheme = intent.data?.scheme?.lowercase(Locale.US)
        if (scheme == "file" || scheme == "content" || scheme == "javascript" || scheme == "data") {
            return null
        }
        return intent
    }

    /**
     * Safely parses an `intent://` or `android-app://` URI and ensures it can ONLY resolve
     * to an exported external browsable activity (NEVER back into RNA. TV itself).
     */
    fun parseSafeExternalIntent(context: Context, rawUri: String): Intent? {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val parsed = Intent.parseUri(trimmed, Intent.URI_INTENT_SCHEME)
            val sanitized = sanitizeExternalIntent(parsed, context.packageName) ?: return null
            val pm = context.packageManager
            val resolved = sanitized.resolveActivity(pm) ?: return null
            if (resolved.packageName.equals(context.packageName, ignoreCase = false)) {
                return null
            }
            val actInfo = runCatching { pm.getActivityInfo(resolved, 0) }.getOrNull()
            if (actInfo == null || !actInfo.exported) {
                return null
            }
            sanitized
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Extracts a safe `http://`/`https://` `browser_fallback_url` from an `intent://` URI,
     * rejecting virtual-origin or non-web schemes.
     */
    fun extractSafeBrowserFallbackUrl(rawIntentUri: String): String? {
        return try {
            val parsed = Intent.parseUri(rawIntentUri.trim(), Intent.URI_INTENT_SCHEME)
            val fallback = parsed.getStringExtra("browser_fallback_url")?.trim() ?: return null
            val fbUri = Uri.parse(fallback)
            val fbScheme = fbUri.scheme?.lowercase(Locale.US)
            if ((fbScheme == "http" || fbScheme == "https") && !RnaAssetServer.isVirtualOriginUrl(fallback)) {
                fallback
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}
