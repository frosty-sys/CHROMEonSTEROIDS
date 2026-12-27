package com.frostysys.chrome.engine

import android.content.Context
import android.os.Build
import android.view.View
import com.frostysys.BuildConfig
import com.frostysys.chrome.data.ChromePrefs

/**
 * Callbacks emitted by a GeckoView tab session back to MainActivity.
 */
interface GeckoTabCallbacks {
    fun onLocationChanged(url: String) {}
    fun onTitleChanged(title: String) {}
    fun onProgressChanged(progress: Int) {}
    fun onPageStart(url: String) {}
    fun onPageStop(success: Boolean) {}
    fun onCanGoBackChanged(canGoBack: Boolean) {}
    fun onCanGoForwardChanged(canGoForward: Boolean) {}
    fun onExternalDownload(
        url: String,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long
    ) {}
    fun onNewTabRequested(url: String) {}
}

/**
 * Thin wrapper around a single GeckoView tab (`GeckoView` + `GeckoSession`).
 * Lives in `src/main` with zero GeckoView class references so the `webview`
 * flavor compiles cleanly without the GeckoView dependency.
 */
interface GeckoTabController {
    val view: View
    var currentUrl: String
    var currentTitle: String
    val canGoBack: Boolean
    val canGoForward: Boolean

    fun loadUrl(url: String)
    fun reload()
    fun stopLoading()
    fun goBack()
    fun goForward()
    fun setDesktopMode(enabled: Boolean)
    fun setJavascriptEnabled(enabled: Boolean)
    fun setTrackingProtection(enabled: Boolean)
    fun findAll(query: String, onResult: ((current: Int, total: Int) -> Unit)? = null)
    fun findNext(forward: Boolean, onResult: ((current: Int, total: Int) -> Unit)? = null)
    fun clearFind()
    fun destroy()
}

/**
 * Reflective bridge implemented by `GeckoEngineImpl` in the `gecko` source set only.
 */
interface GeckoEngineBridge {
    fun versionLabel(): String
    fun createTab(
        context: Context,
        incognito: Boolean,
        desktopMode: Boolean,
        jsEnabled: Boolean,
        trackingProtection: Boolean,
        callbacks: GeckoTabCallbacks
    ): GeckoTabController

    fun installExtension(
        context: Context,
        uri: String,
        onResult: (ok: Boolean, message: String) -> Unit
    )

    fun shutdown()
}

/**
 * Coordinates engine availability and selection across both flavors and Android versions:
 * - `webview` flavor: Android WebView only (zero GeckoView dependency).
 * - `gecko` flavor on Android 6.0–7.x (API 23–25): automatic Android WebView fallback
 *   (GeckoView 144+ requires Android 8.0 / API 26; class loading is never attempted).
 * - `gecko` flavor on Android 8.0+ (API 26+): defaults to GeckoView, user can toggle
 *   back to Android WebView anytime in Settings.
 */
object BrowserEngineManager {
    const val ENGINE_GECKO = "gecko"
    const val ENGINE_WEBVIEW = "webview"

    private const val GECKO_IMPL_CLASS = "com.frostysys.chrome.engine.GeckoEngineImpl"
    private const val MIN_GECKO_API = Build.VERSION_CODES.O // API 26 (Android 8.0)

    @Volatile
    private var cachedBridge: GeckoEngineBridge? = null

    @Volatile
    private var loadAttempted: Boolean = false

    @Volatile
    private var lastLoadError: String? = null

    fun hasGeckoFlavor(): Boolean = BuildConfig.HAS_GECKOVIEW

    fun isDeviceSdkSupportedForGecko(): Boolean = Build.VERSION.SDK_INT >= MIN_GECKO_API

    fun isGeckoAvailableOnDevice(): Boolean {
        if (!hasGeckoFlavor() || !isDeviceSdkSupportedForGecko()) return false
        return getBridge() != null
    }

    fun getBridge(): GeckoEngineBridge? {
        if (!hasGeckoFlavor() || !isDeviceSdkSupportedForGecko()) return null
        cachedBridge?.let { return it }
        synchronized(this) {
            cachedBridge?.let { return it }
            if (loadAttempted) return null
            loadAttempted = true
            return runCatching {
                val clazz = Class.forName(GECKO_IMPL_CLASS)
                val instance = clazz.getDeclaredConstructor().newInstance() as GeckoEngineBridge
                cachedBridge = instance
                instance
            }.onFailure { err ->
                lastLoadError = err.message ?: err.javaClass.simpleName
            }.getOrNull()
        }
    }

    /**
     * Returns true when GeckoView is both available on this device/build AND selected by the user.
     */
    fun isUsingGecko(context: Context): Boolean {
        if (!isGeckoAvailableOnDevice()) return false
        return ChromePrefs.getBrowserEngine(context) == ENGINE_GECKO
    }

    fun activeEngineId(context: Context): String =
        if (isUsingGecko(context)) ENGINE_GECKO else ENGINE_WEBVIEW

    fun activeEngineLabel(context: Context): String {
        return if (isUsingGecko(context)) {
            val ver = getBridge()?.versionLabel()?.takeIf { it.isNotBlank() } ?: BuildConfig.GECKOVIEW_VERSION
            val major = ver.substringBefore('.')
            if (major.isNotBlank()) "GeckoView $major" else "GeckoView"
        } else {
            "Android WebView"
        }
    }

    fun unavailableReason(): String? = when {
        !hasGeckoFlavor() -> "This WebView-only build does not include GeckoView."
        !isDeviceSdkSupportedForGecko() -> "Android 6–7 uses Android WebView (latest GeckoView requires Android 8.0+)."
        cachedBridge == null && loadAttempted -> "GeckoView could not initialize (${lastLoadError ?: "runtime error"})."
        else -> null
    }

    fun createGeckoTab(
        context: Context,
        incognito: Boolean,
        desktopMode: Boolean,
        jsEnabled: Boolean,
        trackingProtection: Boolean,
        callbacks: GeckoTabCallbacks
    ): GeckoTabController? {
        val bridge = getBridge() ?: return null
        return runCatching {
            bridge.createTab(context, incognito, desktopMode, jsEnabled, trackingProtection, callbacks)
        }.onFailure { err ->
            lastLoadError = err.message ?: err.javaClass.simpleName
        }.getOrNull()
    }

    fun installGeckoExtension(
        context: Context,
        uri: String,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        val bridge = getBridge()
        if (bridge == null) {
            onResult(false, unavailableReason() ?: "GeckoView is unavailable.")
            return
        }
        runCatching {
            bridge.installExtension(context, uri, onResult)
        }.onFailure { err ->
            onResult(false, err.message ?: "Failed to install extension")
        }
    }

    fun shutdown() {
        runCatching { cachedBridge?.shutdown() }
    }
}
