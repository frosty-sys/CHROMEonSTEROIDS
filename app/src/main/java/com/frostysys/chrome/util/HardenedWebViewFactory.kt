package com.frostysys.chrome.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.frostysys.chrome.data.ChromePrefs
import java.net.URLEncoder
import java.util.Locale

/**
 * Shared WebView security hardening, external scheme confirmation, exact asset matching,
 * and omnibox bang-shortcut utilities.
 */
object HardenedWebViewFactory {

    private val SAFE_EXTERNAL_SCHEMES = setOf("mailto", "tel", "geo", "market")
    private val BLOCKED_WEB_SCHEMES = setOf("file", "content", "javascript", "data", "vbscript", "steroids", "intent")
    private const val DINO_EXACT_PATH = "file:///android_asset/dino/dino.html"

    /** Apply baseline hardened settings consistently across every WebView surface. */
    fun configure(
        webView: WebView,
        ctx: Context,
        isIncognito: Boolean = false,
        allowJs: Boolean = ChromePrefs.isJsEnabled(ctx),
        allowDomStorage: Boolean = !isIncognito,
        allowThirdPartyCookies: Boolean = !isIncognito && ChromePrefs.isThirdPartyCookiesEnabled(ctx),
        stripWvMarker: Boolean = false
    ) {
        webView.settings.apply {
            javaScriptEnabled = allowJs
            domStorageEnabled = allowDomStorage
            databaseEnabled = !isIncognito && allowDomStorage
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
            if (isIncognito) {
                cacheMode = WebSettings.LOAD_NO_CACHE
                @Suppress("DEPRECATION")
                saveFormData = false
            }
            if (stripWvMarker) {
                userAgentString = userAgentString.replace("; wv", "")
            }
        }
        runCatching {
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, allowThirdPartyCookies)
        }
    }

    /** Strict Dino asset matcher that forbids path traversal and mismatched paths. */
    fun isExactDinoAssetUrl(rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        val base = rawUrl.substringBefore('?').substringBefore('#')
        if (base != DINO_EXACT_PATH) return false
        val decoded = runCatching { Uri.decode(rawUrl) }.getOrDefault(rawUrl)
        return !decoded.contains("..") && !decoded.contains("\\")
    }

    /**
     * Allowlist-checked external Intent launcher with explicit user confirmation.
     * Returns true if the URL was handled or blocked (so WebView should NOT load it).
     */
    fun handleExternalScheme(activity: Activity, uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme.isBlank() || scheme in BLOCKED_WEB_SCHEMES) {
            return true
        }
        if (scheme !in SAFE_EXTERNAL_SCHEMES) {
            return true
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
            }
        }
        val pm = activity.packageManager
        val resolveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        if (resolveInfo == null) {
            Toast.makeText(activity, "No app available to open $scheme link", Toast.LENGTH_SHORT).show()
            return true
        }
        val appLabel = runCatching { resolveInfo.loadLabel(pm).toString() }.getOrDefault("external app")
        val targetPreview = uri.toString().take(180)
        com.frostysys.chrome.ui.SteroidsExpressiveDialog.showConfirm(
            context = activity,
            title = "Open in $appLabel?",
            message = "This website wants to leave Chrome on Steroids and open an external app.",
            badge = "EXTERNAL APP",
            iconRes = com.frostysys.R.drawable.ic_new_window,
            metaPrimary = appLabel,
            metaSecondary = targetPreview,
            positiveLabel = "Open",
            negativeLabel = "Stay here"
        ) { ok ->
            if (ok) {
                runCatching { activity.startActivity(intent) }
                    .onFailure { Toast.makeText(activity, "Could not launch $appLabel", Toast.LENGTH_SHORT).show() }
            }
        }
        return true
    }

    /** Upgrade http:// URLs to https:// when HTTPS-Only mode is enabled (excluding localhost/loopback). */
    fun maybeUpgradeToHttps(url: String, httpsOnly: Boolean): String {
        if (!httpsOnly || !url.startsWith("http://", ignoreCase = true)) return url
        val host = runCatching { Uri.parse(url).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local")) return url
        return "https://" + url.substring("http://".length)
    }

    /** Resolve bang-style omnibox shortcuts (e.g. `!w kotlin`, `!gh repo`, `!yt lo-fi`). */
    fun resolveBangShortcut(raw: String): String? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("!") || trimmed.length < 3) return null
        val spaceIdx = trimmed.indexOf(' ')
        if (spaceIdx <= 1) return null
        val bang = trimmed.substring(1, spaceIdx).lowercase(Locale.US)
        val q = trimmed.substring(spaceIdx + 1).trim()
        if (q.isEmpty()) return null
        val enc = URLEncoder.encode(q, "UTF-8")
        return when (bang) {
            "g" -> "https://www.google.com/search?q=$enc"
            "ddg" -> "https://duckduckgo.com/?q=$enc"
            "b", "brave" -> "https://search.brave.com/search?q=$enc"
            "w", "wiki" -> "https://en.wikipedia.org/w/index.php?search=$enc"
            "gh" -> "https://github.com/search?q=$enc"
            "yt" -> "https://www.youtube.com/results?search_query=$enc"
            "r", "reddit" -> "https://www.reddit.com/search/?q=$enc"
            "so" -> "https://stackoverflow.com/search?q=$enc"
            "mdn" -> "https://developer.mozilla.org/en-US/search?q=$enc"
            else -> null
        }
    }
}
