package com.frostysys.chrome.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.frostysys.R
import com.frostysys.chrome.ext.ExtensionEngine
import com.frostysys.chrome.ext.ExtensionStore
import com.frostysys.chrome.model.ChromeExtension
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Interactive BottomSheetDialog that renders a Chrome Extension's popup or options HTML page
 * with full chrome.* API access bridged live to the active browser tab.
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

    @SuppressLint("SetJavaScriptEnabled")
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

        val sheet = BottomSheetDialog(ctx, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#181A1F"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // Header bar
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiAnimUtil.dp(this, 16), UiAnimUtil.dp(this, 10), UiAnimUtil.dp(this, 8), UiAnimUtil.dp(this, 10))
            setBackgroundColor(Color.parseColor("#22252C"))
        }
        val iconView = ImageView(ctx).apply {
            val bmp = ExtensionStore.loadIconBitmap(ctx, ext)
            if (bmp != null) setImageBitmap(bmp) else setImageResource(R.drawable.ic_extension)
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 24), UiAnimUtil.dp(this, 24)).apply {
                marginEnd = UiAnimUtil.dp(ctx, 10)
            }
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(ctx).apply {
            text = if (titleSuffix.isBlank()) ext.name else "${ext.name} — $titleSuffix"
            textSize = 15f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            maxLines = 1
        })
        titleCol.addView(TextView(ctx).apply {
            text = "v${ext.version} · MV${ext.manifestVersion}"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
        })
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
        header.addView(btnClose)
        root.addView(header)

        val wvHeight = (ctx.resources.displayMetrics.heightPixels * 0.68f).toInt().coerceAtLeast(UiAnimUtil.dp(root, 360))
        val wv = WebView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wvHeight)
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = false

            addJavascriptInterface(object {
                @JavascriptInterface
                fun storageSet(extId: String, area: String, itemsJson: String) {
                    runCatching { ExtensionStore.setStorageKeys(ctx, extId, area, JSONObject(itemsJson)) }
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
                                put("active", true)
                                put("highlighted", true)
                                put("currentWindow", true)
                                put("url", u)
                                put("title", t)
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
                    post {
                        val activeWv = host?.activeTabWebView() ?: return@post
                        val safe = msgJson.ifBlank { "{}" }
                        activeWv.evaluateJavascript(
                            "if(window.__cosDispatchExtMessage){try{window.__cosDispatchExtMessage($safe);}catch(e){}}",
                            null
                        )
                    }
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
                                ExtensionEngine.buildChromeApiShimJs(ctx, ext, host.activeTabUrl()),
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
                        return ExtensionEngine.interceptExtensionResource(ctx, ext.id, uri)
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    view?.evaluateJavascript(ExtensionEngine.buildChromeApiShimJs(ctx, ext, host?.activeTabUrl().orEmpty()), null)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    view?.evaluateJavascript(ExtensionEngine.buildChromeApiShimJs(ctx, ext, host?.activeTabUrl().orEmpty()), null)
                }
            }
        }

        root.addView(wv)
        sheet.setContentView(root)
        sheet.setOnDismissListener {
            runCatching { wv.destroy() }
        }
        UiAnimUtil.configureExpandableBottomSheet(sheet, null)
        sheet.show()

        val startUrl = "${ExtensionEngine.baseOriginFor(ext.id)}/${pageRelPath.trimStart('/')}"
        wv.loadUrl(startUrl)
    }
}
