package com.frostysys.runtime

import android.content.Context
import android.webkit.WebView

/**
 * Isolated WebView D-Pad injection & focus bridge shared by both
 * compiled `.rna` apps (`WebContainerActivity`) and the embedded Browser (`TvBrowserTab`).
 *
 * Uses `evaluateJavascript` exclusively instead of `loadUrl("javascript:...")` so large scripts
 * are never truncated or blocked by CSP/URI encoding on modern Android WebView builds.
 */
object RnaWebViewDpadHelper {

    private const val PREFS_NAME = "rna_webview_dpad_prefs"
    private const val KEY_DPAD_ENGINE_MODE = "dpad_engine_mode" // AUTO | NATIVE | SPATIAL

    fun getDpadEngineMode(context: Context): String {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DPAD_ENGINE_MODE, RnaSpatialNavScript.ENGINE_AUTO)
            ?.uppercase()
            ?: RnaSpatialNavScript.ENGINE_AUTO
        return when (raw) {
            RnaSpatialNavScript.ENGINE_NATIVE,
            RnaSpatialNavScript.ENGINE_SPATIAL,
            RnaSpatialNavScript.ENGINE_AUTO -> raw
            else -> RnaSpatialNavScript.ENGINE_AUTO
        }
    }

    fun setDpadEngineMode(context: Context, mode: String, webView: WebView? = null) {
        val normalized = when (mode.uppercase()) {
            RnaSpatialNavScript.ENGINE_NATIVE,
            RnaSpatialNavScript.ENGINE_SPATIAL,
            RnaSpatialNavScript.ENGINE_AUTO -> mode.uppercase()
            else -> RnaSpatialNavScript.ENGINE_AUTO
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DPAD_ENGINE_MODE, normalized)
            .apply()
        webView?.evaluateJavascript(RnaSpatialNavScript.setEngineModeJs(normalized), null)
    }

    fun injectSpatialNav(context: Context, webView: WebView?) {
        if (webView == null) return
        val mode = getDpadEngineMode(context)
        webView.evaluateJavascript(RnaSpatialNavScript.setEngineModeJs(mode), null)
        webView.evaluateJavascript(RnaSpatialNavScript.INJECT_SPATIAL_NAV_JS, null)
    }

    fun moveDirection(
        webView: WebView?,
        direction: String,
        onOutcome: ((String) -> Unit)? = null
    ) {
        if (webView == null) {
            onOutcome?.invoke("EDGE_TOP")
            return
        }
        webView.evaluateJavascript(RnaSpatialNavScript.moveDirJs(direction)) { raw ->
            val cleaned = raw?.trim()?.trim('"').orEmpty()
            onOutcome?.invoke(cleaned)
        }
    }

    fun activateFocused(
        webView: WebView?,
        onOutcome: ((String) -> Unit)? = null
    ) {
        if (webView == null) {
            onOutcome?.invoke("NONE")
            return
        }
        webView.evaluateJavascript(RnaSpatialNavScript.ACTIVATE_FOCUSED_JS) { raw ->
            val cleaned = raw?.trim()?.trim('"').orEmpty()
            onOutcome?.invoke(cleaned)
        }
    }

    fun clearFocus(webView: WebView?) {
        webView?.evaluateJavascript(RnaSpatialNavScript.CLEAR_FOCUS_JS, null)
    }

    fun destroy(webView: WebView?) {
        webView?.evaluateJavascript(RnaSpatialNavScript.DESTROY_JS, null)
    }
}
