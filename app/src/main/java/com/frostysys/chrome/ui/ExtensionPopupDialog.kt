package com.frostysys.chrome.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import com.frostysys.R
import com.frostysys.chrome.ext.ExtensionBackgroundHost
import com.frostysys.chrome.ext.ExtensionEngine
import com.frostysys.chrome.ext.ExtensionStore
import com.frostysys.chrome.model.ChromeExtension
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Interactive BottomSheetDialog rendering Chrome, Edge, Opera, and Firefox extension popups/options:
 *  - Byte-0 chrome.* / browser.* API shim injection (prevents blank screens / stuck splashes)
 *  - Responsive viewport & textZoom=100 (prevents over-zoomed/tiny UIs) with Fit/Desktop toggle
 *  - Strict scroll guard: dragging down inside the WebView scrolls content instead of closing the sheet!
 *  - Live bidirectional message routing through ExtensionBackgroundHost
 */
object ExtensionPopupDialog {

    interface HostBridge {
        fun activeTabUrl(): String
        fun activeTabTitle(): String
        fun activeTabWebView(): WebView?
        fun openNewTab(url: String)
        fun navigateActiveTab(url: String)
        fun reloadActiveTab()
        fun allTabsJson(): String
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun show(
        ctx: Context,
        ext: ChromeExtension,
        pageRelPath: String,
        titleSuffix: String = "",
        host: HostBridge? = null
    ) {
        val targetFile = File(ExtensionStore.extensionDir(ctx, ext.id), pageRelPath)
        if (!targetFile.isFile) {
            android.widget.Toast.makeText(ctx, "Extension page not found: $pageRelPath", android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        // Ensure background script/service worker is running before opening popup
        ExtensionBackgroundHost.ensureRunning(ctx, ext)

        val sheet = BottomSheetDialog(ctx, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#181A1F"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // Subtle drag handle bar (only header drags/dismisses sheet cleanly!)
        val handleWrap = FrameLayout(ctx).apply {
            setBackgroundColor(Color.parseColor("#22252C"))
            setPadding(0, UiAnimUtil.dp(this, 8), 0, UiAnimUtil.dp(this, 2))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        handleWrap.addView(View(ctx).apply {
            setBackgroundResource(R.drawable.bg_pill_white)
            alpha = 0.28f
            layoutParams = FrameLayout.LayoutParams(UiAnimUtil.dp(this, 36), UiAnimUtil.dp(this, 4), Gravity.CENTER)
        })
        root.addView(handleWrap)

        // Header bar
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiAnimUtil.dp(this, 14), UiAnimUtil.dp(this, 4), UiAnimUtil.dp(this, 4), UiAnimUtil.dp(this, 8))
            setBackgroundColor(Color.parseColor("#22252C"))
        }
        val iconView = ImageView(ctx).apply {
            val bmp = ExtensionStore.loadIconBitmap(ctx, ext)
            if (bmp != null) setImageBitmap(bmp) else setImageResource(R.drawable.ic_extension)
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 26), UiAnimUtil.dp(this, 26)).apply {
                marginEnd = UiAnimUtil.dp(ctx, 10)
            }
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(ctx).apply {
            text = if (titleSuffix.isBlank()) ext.name else "${ext.name} — $titleSuffix"
            textSize = 14.5f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        val identity = if (ext.source.equals("amo", true)) "Firefox" else "Chrome"
        titleCol.addView(TextView(ctx).apply {
            text = "v${ext.version} · MV${ext.manifestVersion} · $identity"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
        })

        var fitMode = false
        lateinit var wv: WebView

        val btnReload = ImageButton(ctx).apply {
            setImageResource(R.drawable.ic_refresh)
            setColorFilter(Color.parseColor("#CBD5E1"))
            background = null
            contentDescription = "Reload extension page"
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 44), UiAnimUtil.dp(this, 48))
            setOnClickListener { wv.reload() }
        }
        val btnFit = TextView(ctx).apply {
            text = "Fit"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            minWidth = UiAnimUtil.dp(this, 40)
            minHeight = UiAnimUtil.dp(this, 48)
            setPadding(UiAnimUtil.dp(this, 6), 0, UiAnimUtil.dp(this, 6), 0)
            isClickable = true
            isFocusable = true
            contentDescription = "Toggle fit-to-width zoom"
            setOnClickListener {
                fitMode = !fitMode
                wv.settings.useWideViewPort = fitMode
                wv.settings.loadWithOverviewMode = fitMode
                wv.settings.textZoom = if (fitMode) 90 else 100
                text = if (fitMode) "1:1" else "Fit"
                setTextColor(if (fitMode) Color.parseColor("#38BDF8") else Color.parseColor("#94A3B8"))
                wv.reload()
            }
        }
        val btnClose = ImageButton(ctx).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(Color.WHITE)
            background = null
            contentDescription = "Close extension popup"
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 48), UiAnimUtil.dp(this, 48))
            setOnClickListener { sheet.dismiss() }
        }

        header.addView(iconView)
        header.addView(titleCol)
        header.addView(btnFit)
        header.addView(btnReload)
        header.addView(btnClose)
        root.addView(header)

        root.addView(View(ctx).apply {
            setBackgroundColor(Color.parseColor("#334155"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiAnimUtil.dp(this, 1))
        })

        val wvHeight = (ctx.resources.displayMetrics.heightPixels * 0.76f).toInt().coerceAtLeast(UiAnimUtil.dp(root, 400))
        wv = WebView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wvHeight)
            setBackgroundColor(Color.parseColor("#181A1F"))
            isVerticalScrollBarEnabled = true
            isHorizontalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            ViewCompat.setNestedScrollingEnabled(this, false)

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = false
            settings.loadWithOverviewMode = false
            settings.useWideViewPort = false
            settings.textZoom = 100
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false

            addJavascriptInterface(object {
                @JavascriptInterface
                fun storageSet(extId: String, area: String, itemsJson: String) {
                    runCatching {
                        val obj = JSONObject(itemsJson)
                        ExtensionStore.setStorageKeys(ctx, extId, area, obj)
                        val changes = JSONObject()
                        val it = obj.keys()
                        while (it.hasNext()) {
                            val k = it.next()
                            changes.put(k, JSONObject().put("newValue", obj.opt(k)))
                        }
                        ExtensionBackgroundHost.notifyStorageChanged(extId, area, changes.toString())
                    }
                }

                @JavascriptInterface
                fun storageRemove(extId: String, area: String, keysJson: String) {
                    runCatching {
                        val arr = JSONArray(keysJson)
                        val keys = (0 until arr.length()).map { arr.optString(it) }
                        ExtensionStore.removeStorageKeys(ctx, extId, area, keys)
                    }
                }

                @JavascriptInterface
                fun storageClear(extId: String, area: String) {
                    ExtensionStore.clearStorage(ctx, extId, area)
                }

                @JavascriptInterface
                fun queryTabsJson(): String {
                    return host?.allTabsJson() ?: run {
                        val u = host?.activeTabUrl().orEmpty()
                        val t = host?.activeTabTitle().orEmpty()
                        JSONArray().put(
                            JSONObject().apply {
                                put("id", 1)
                                put("index", 0)
                                put("windowId", 1)
                                put("active", true)
                                put("highlighted", true)
                                put("currentWindow", true)
                                put("url", u)
                                put("title", t)
                                put("status", "complete")
                            }
                        ).toString()
                    }
                }

                @JavascriptInterface
                fun openNewTab(url: String) {
                    post {
                        sheet.dismiss()
                        host?.openNewTab(url)
                    }
                }

                @JavascriptInterface
                fun navigateActiveTab(url: String) {
                    post { host?.navigateActiveTab(url) }
                }

                @JavascriptInterface
                fun reloadActiveTab() {
                    post { host?.reloadActiveTab() }
                }

                @JavascriptInterface
                fun sendMessageToActiveTab(extId: String, msgJson: String) {
                    ExtensionBackgroundHost.routeMessage(extId, msgJson, "popup")
                }

                @JavascriptInterface
                fun routeRuntimeMessage(extId: String, msgJson: String, source: String) {
                    ExtensionBackgroundHost.routeMessage(extId, msgJson, source)
                }

                @JavascriptInterface
                fun nativeFetch(url: String, method: String, body: String, contentType: String): String {
                    return ExtensionBackgroundHost.performNativeFetch(url, method, body, contentType)
                }

                @JavascriptInterface
                fun executeScriptOnActiveTab(extId: String, code: String, fileRel: String) {
                    post {
                        val activeWv = host?.activeTabWebView() ?: return@post
                        val script = when {
                            code.isNotBlank() -> code
                            fileRel.isNotBlank() -> {
                                val f = File(ExtensionStore.extensionDir(ctx, extId), fileRel.trimStart('/'))
                                if (f.isFile) runCatching { f.readText(Charsets.UTF_8) }.getOrDefault("") else ""
                            }
                            else -> ""
                        }
                        if (script.isNotBlank()) {
                            activeWv.evaluateJavascript(
                                ExtensionEngine.buildChromeApiShimJs(ctx, ext, host.activeTabUrl(), "content"),
                                null
                            )
                            activeWv.evaluateJavascript("(function(){try{\n$script\n}catch(e){console.warn(e);}})();", null)
                        }
                    }
                }

                @JavascriptInterface
                fun insertCssOnActiveTab(extId: String, cssCode: String, fileRel: String) {
                    post {
                        val activeWv = host?.activeTabWebView() ?: return@post
                        val css = when {
                            cssCode.isNotBlank() -> cssCode
                            fileRel.isNotBlank() -> {
                                val f = File(ExtensionStore.extensionDir(ctx, extId), fileRel.trimStart('/'))
                                if (f.isFile) runCatching { f.readText(Charsets.UTF_8) }.getOrDefault("") else ""
                            }
                            else -> ""
                        }
                        if (css.isNotBlank()) {
                            val q = JSONObject.quote(css)
                            activeWv.evaluateJavascript(
                                "(function(){var s=document.createElement('style');s.textContent=$q;(document.head||document.documentElement).appendChild(s);})();",
                                null
                            )
                        }
                    }
                }

                @JavascriptInterface
                fun openOptions(extId: String) {
                    post {
                        if (ext.optionsPath.isNotBlank()) {
                            sheet.dismiss()
                            show(ctx, ext, ext.optionsPath, "Options", host)
                        }
                    }
                }
            }, "CosExtBridge")

            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    if (ExtensionEngine.matchesExtensionOrigin(uri.toString(), ext.id)) {
                        return ExtensionEngine.interceptExtensionResource(ctx, ext.id, uri, ext, host?.activeTabUrl().orEmpty())
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    // Ensure shim exists if navigated to a secondary page & normalize oversized desktop popups
                    view?.evaluateJavascript(
                        "(function(){try{if(document.body){var w=document.body.scrollWidth||0;if(w>window.innerWidth*1.15){document.documentElement.style.zoom=(window.innerWidth/w).toFixed(2);}}}catch(e){}})();",
                        null
                    )
                }
            }
        }

        // CRITICAL: Never let scrolling inside the extension WebView drag/dismiss the BottomSheet!
        // Only the top handle/header drags the sheet down.
        var sheetBehavior: BottomSheetBehavior<FrameLayout>? = null
        wv.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    sheetBehavior?.isDraggable = false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    sheetBehavior?.isDraggable = true
                }
            }
            false
        }

        root.addView(wv)
        sheet.setContentView(root)
        sheet.setOnShowListener {
            sheet.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)?.let { bs ->
                sheetBehavior = BottomSheetBehavior.from(bs).apply {
                    state = BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed = true
                    isHideable = true
                    isDraggable = true
                }
            }
        }
        ExtensionBackgroundHost.registerPopupWebView(ext.id, wv)
        sheet.setOnDismissListener {
            ExtensionBackgroundHost.unregisterPopupWebView(ext.id, wv)
            runCatching { wv.destroy() }
        }
        sheet.show()

        val startUrl = "${ExtensionEngine.baseOriginFor(ext.id)}/${pageRelPath.trimStart('/')}"
        wv.loadUrl(startUrl)
    }
}
