package com.frostysys.ui.tv.ultralite

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.http.SslError
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.frostysys.R
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.ui.tv.TvBrowserAdBlocker
import com.frostysys.ui.tv.TvBrowserHistoryStore
import com.frostysys.ui.tv.TvProfilePersistenceStore
import com.frostysys.util.RnaWebSecurityPolicy
import java.net.URLEncoder

/**
 * Lazy pure-Android-View Browser tab reusing centralized [RnaWebSecurityPolicy.configureWebView],
 * [RnaWebSecurityPolicy.parseSafeExternalIntent], [TvBrowserAdBlocker], and [TvBrowserHistoryStore]
 * with a Private Mode toggle guarding history recording.
 */
class UltraBrowserController(
    private val context: Context
) {
    private var container: LinearLayout? = null
    private var webView: WebView? = null
    private var urlInput: EditText? = null
    private var adBtn: TextView? = null
    private var privateBtn: TextView? = null
    private var isPrivateMode: Boolean = false

    fun isCreated(): Boolean = container != null

    fun canGoBack(): Boolean = webView?.canGoBack() == true
    fun goBack() { webView?.goBack() }
    fun onResume() { webView?.onResume() }
    fun onPause() { webView?.onPause() }

    @SuppressLint("SetJavaScriptEnabled")
    fun ensureView(): View {
        container?.let { return it }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(context.ultraColor(R.color.ultra_surface_dim))
            setPadding(context.dpPx(24), context.dpPx(6), context.dpPx(24), context.dpPx(12))
        }

        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.ultra_capsule_bg)
            setPadding(context.dpPx(8), context.dpPx(6), context.dpPx(8), context.dpPx(6))
        }

        val backBtn = makeIconBtn(R.drawable.ic_ultra_back, "Back") {
            webView?.takeIf { it.canGoBack() }?.goBack()
        }
        val reloadBtn = makeTextBtn("↻") { webView?.reload() }
        val homeBtn = makeIconBtn(R.drawable.ic_ultra_home, "Home") {
            openUrl("https://duckduckgo.com")
        }

        val input = EditText(context).apply {
            hint = "Enter URL or search..."
            setHintTextColor(context.ultraColor(R.color.ultra_outline))
            setTextColor(context.ultraColor(R.color.ultra_on_surface))
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            textSize = 13f
            setPadding(context.dpPx(12), context.dpPx(4), context.dpPx(12), context.dpPx(4))
            setOnEditorActionListener { tv, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH) {
                    openUrl(tv.text?.toString().orEmpty())
                    true
                } else false
            }
        }
        urlInput = input

        val goBtn = makeTextBtn("Go") { openUrl(input.text?.toString().orEmpty()) }
        val shield = makeTextBtn(if (TvBrowserAdBlocker.isGlobalEnabled(context)) "Ad: ON" else "Ad: OFF") {
            val next = !TvBrowserAdBlocker.isGlobalEnabled(context)
            TvBrowserAdBlocker.setGlobalEnabled(context, next)
            adBtn?.text = if (next) "Ad: ON" else "Ad: OFF"
            webView?.reload()
        }
        adBtn = shield

        val privToggle = makeTextBtn(if (isPrivateMode) "Priv: ON" else "Priv: OFF") {
            isPrivateMode = !isPrivateMode
            privateBtn?.text = if (isPrivateMode) "Priv: ON" else "Priv: OFF"
            privateBtn?.isSelected = isPrivateMode
            if (privateBtn?.isFocused != true) {
                privateBtn?.setTextColor(
                    if (isPrivateMode) context.ultraColor(R.color.ultra_primary)
                    else context.ultraColor(R.color.ultra_on_surface)
                )
            }
            TvBrowserHistoryStore.applyPrivateModeToWebView(webView, isPrivateMode)
        }
        privateBtn = privToggle

        bar.addView(backBtn)
        bar.addView(reloadBtn)
        bar.addView(homeBtn)
        bar.addView(input, LinearLayout.LayoutParams(0, context.dpPx(38), 1f))
        bar.addView(goBtn)
        bar.addView(shield)
        bar.addView(privToggle)
        col.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dpPx(10)
        })

        // Quick shortcuts strip
        val quickRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, context.dpPx(8))
        }
        listOf(
            "YouTube" to "https://www.youtube.com/tv",
            "DuckDuckGo" to "https://duckduckgo.com",
            "Wikipedia" to "https://www.wikipedia.org",
            "GitHub" to "https://github.com/frosty-sys/rnatv"
        ).forEach { (label, url) ->
            val chip = makeTextBtn(label) { openUrl(url) }
            (chip.layoutParams as LinearLayout.LayoutParams).marginEnd = context.dpPx(8)
            quickRow.addView(chip)
        }
        col.addView(quickRow)

        val wv = WebView(context).apply {
            setBackgroundColor(Color.BLACK)
            RnaWebSecurityPolicy.configureWebView(
                webView = this,
                loadWithOverviewMode = true,
                useWideViewPort = true,
                cacheMode = if (isPrivateMode) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            )
            webViewClient = object : WebViewClient() {
                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                    RnaWebSecurityPolicy.handleSslError(handler)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val target = request?.url?.toString().orEmpty()
                    if (RnaWebSecurityPolicy.isAllowedWebNavigation(
                            url = target,
                            allowVirtualOrigin = false
                        )
                    ) {
                        return false
                    }
                    // Safe external app handoff for intent:// and verified external schemes
                    val safeIntent = RnaWebSecurityPolicy.parseSafeExternalIntent(context, target)
                    if (safeIntent != null) {
                        runCatching { context.startActivity(safeIntent) }
                        return true
                    }
                    if (target.startsWith("intent://", ignoreCase = true)) {
                        val fallbackUrl = RnaWebSecurityPolicy.extractSafeBrowserFallbackUrl(target)
                        if (!fallbackUrl.isNullOrBlank()) {
                            view?.loadUrl(fallbackUrl)
                        }
                    }
                    return true
                }

                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (reqUrl.isNotEmpty() &&
                        TvBrowserAdBlocker.isActiveForSite(context, view?.url ?: reqUrl) &&
                        TvBrowserAdBlocker.isAdOrTrackerUrl(reqUrl)
                    ) {
                        return TvBrowserAdBlocker.emptyBlockedResponse()
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (!url.isNullOrBlank()) {
                        urlInput?.setText(url)
                        if (!isPrivateMode) {
                            runCatching {
                                val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
                                val pid = TvProfilePersistenceStore.readActiveProfileIdWithFallback(prefs)
                                TvBrowserHistoryStore.recordVisit(context, pid, url, view?.title ?: url)
                            }
                        }
                    }
                    TvBrowserAdBlocker.injectCookieAndNagAutoDismissIfEnabled(context, view, url)
                }
            }
            loadUrl("https://duckduckgo.com")
        }
        webView = wv
        col.addView(wv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        container = col
        UltraFontApplier.applyRecursively(col)
        return col
    }

    fun openUrl(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val target = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${URLEncoder.encode(trimmed, "UTF-8")}"
        }
        ensureView()
        webView?.loadUrl(target)
        urlInput?.setText(target)
    }

    fun destroy() {
        if (isPrivateMode) {
            TvBrowserHistoryStore.applyPrivateModeToWebView(webView, isPrivate = true)
        }
        webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            runCatching { wv.stopLoading() }
            runCatching { wv.clearHistory() }
            runCatching { wv.destroy() }
        }
        webView = null
        container = null
    }

    private fun makeIconBtn(resId: Int, desc: String, onClick: () -> Unit): ImageView =
        ImageView(context).apply {
            setImageResource(resId)
            contentDescription = desc
            isFocusable = true
            isClickable = true
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setColorFilter(context.ultraColor(R.color.ultra_on_surface))
            setBackgroundResource(R.drawable.ultra_capsule_btn_selector)
            setPadding(context.dpPx(8), context.dpPx(8), context.dpPx(8), context.dpPx(8))
            layoutParams = LinearLayout.LayoutParams(context.dpPx(38), context.dpPx(36)).apply {
                marginEnd = context.dpPx(4)
            }
            setOnFocusChangeListener { v, f -> applyUltraCapsuleFocusStyle(v, f) }
            setOnClickListener { onClick() }
        }

    private fun makeTextBtn(label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(context.ultraColor(R.color.ultra_on_surface))
            textSize = 12f
            isFocusable = true
            isClickable = true
            gravity = Gravity.CENTER
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            setBackgroundResource(R.drawable.ultra_capsule_btn_selector)
            setPadding(context.dpPx(12), context.dpPx(6), context.dpPx(12), context.dpPx(6))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, context.dpPx(36)).apply {
                marginStart = context.dpPx(4)
            }
            setOnFocusChangeListener { v, f ->
                applyUltraCapsuleFocusStyle(v, f, isSelected = isSelected)
            }
            setOnClickListener { onClick() }
        }
}
