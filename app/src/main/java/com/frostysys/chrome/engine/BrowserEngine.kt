package com.frostysys.chrome.engine

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import com.frostysys.BuildConfig
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.util.FirefoxThemePalette
import org.json.JSONObject

/**
 * Metadata for a natively installed GeckoView WebExtension or theme.
 */
data class NativeGeckoExtension(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val enabled: Boolean,
    val isTheme: Boolean,
    val hasPopup: Boolean,
    val hasOptions: Boolean,
    val amoListingUrl: String,
    val icon: Bitmap? = null,
    val permissions: List<String> = emptyList()
)

data class GeckoSecuritySummary(
    val isSecure: Boolean,
    val host: String,
    val issuer: String,
    val subject: String,
    val securityMode: String
)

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
    fun onSecurityChanged(info: GeckoSecuritySummary) {}
    fun onFullScreenChanged(fullScreen: Boolean) {}
    fun onSessionCrashed(url: String, autoReloaded: Boolean) {}
    fun onExternalDownload(
        url: String,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long
    ) {}
    fun onNewTabRequested(url: String) {}
    fun onRequestAndroidPermissions(permissions: List<String>, callback: (Boolean) -> Unit) {
        callback(false)
    }
    fun onPromptSitePermission(origin: String, permissionKey: String, callback: (Boolean) -> Unit) {
        callback(false)
    }
    fun onFileChooserRequested(
        mimeTypes: List<String>,
        allowMultiple: Boolean,
        callback: (Array<android.net.Uri>?) -> Unit
    ) {
        callback(null)
    }
}

/**
 * Thin wrapper around a single GeckoView tab session.
 * Lives in `src/main` with zero GeckoView class references so the `webview`
 * flavor compiles cleanly without the GeckoView dependency.
 */
interface GeckoTabController {
    val view: View
    var currentUrl: String
    var currentTitle: String
    val canGoBack: Boolean
    val canGoForward: Boolean
    val securitySummary: GeckoSecuritySummary?
    val isFullScreen: Boolean

    fun loadUrl(url: String)
    fun reload()
    fun stopLoading()
    fun goBack()
    fun goForward()
    fun setActive(active: Boolean)
    fun setDesktopMode(enabled: Boolean)
    fun setJavascriptEnabled(enabled: Boolean)
    fun setTrackingProtection(enabled: Boolean)
    fun printPage()
    fun exitFullScreenIfActive(): Boolean
    fun attachToPersistentView()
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
    fun createPersistentView(context: Context): View
    fun createTab(
        context: Context,
        incognito: Boolean,
        desktopMode: Boolean,
        jsEnabled: Boolean,
        trackingProtection: Boolean,
        callbacks: GeckoTabCallbacks
    ): GeckoTabController
    fun attachTabToView(persistentView: View, tab: GeckoTabController)
    fun detachSessionFromView(persistentView: View)

    fun installExtension(
        context: Context,
        uri: String,
        onResult: (ok: Boolean, message: String) -> Unit
    )

    fun listExtensions(
        context: Context,
        onResult: (List<NativeGeckoExtension>) -> Unit
    )

    fun setExtensionEnabled(
        context: Context,
        extId: String,
        enabled: Boolean,
        onResult: (ok: Boolean, message: String) -> Unit
    )

    fun uninstallExtension(
        context: Context,
        extId: String,
        onResult: (ok: Boolean, message: String) -> Unit
    )

    fun openExtensionPopup(
        activity: Activity,
        extId: String,
        onResult: (ok: Boolean, message: String) -> Unit
    )

    fun openExtensionOptions(
        activity: Activity,
        extId: String,
        onResult: (ok: Boolean, message: String) -> Unit
    )

    fun sendAgentCommand(
        context: Context,
        payload: JSONObject,
        onResult: (ok: Boolean, result: String, label: String) -> Unit
    )

    fun pushFeatureConfig(context: Context, config: JSONObject)

    fun registerDynamicContentScript(context: Context, spec: JSONObject)

    fun notifyAmoInstallResult(ok: Boolean, message: String)

    fun setHostHandlers(
        onAmoInstallRequest: ((xpiOrDirectUrl: String, pageUrl: String, title: String) -> Unit)?,
        onOpenNewTab: ((url: String) -> Unit)?
    )

    fun setAutomationRecordListener(listener: ((selector: String, label: String, isInput: Boolean) -> Unit)?)

    fun setCurrentActivity(activity: Activity?)

    fun setThemeChangedListener(listener: ((FirefoxThemePalette?) -> Unit)?)

    fun shutdown()
}

/**
 * Coordinates engine availability and selection across both flavors and Android versions:
 * - `webview` flavor: Android WebView only (zero GeckoView dependency).
 * - `gecko` flavor on Android 6.0–7.x (API 23–25): automatic Android WebView fallback
 *   (GeckoView 150 requires Android 8.0 / API 26; class loading is never attempted).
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

    @Volatile
    private var pendingAmoHandler: ((String, String, String) -> Unit)? = null

    @Volatile
    private var pendingNewTabHandler: ((String) -> Unit)? = null

    @Volatile
    private var pendingThemeListener: ((FirefoxThemePalette?) -> Unit)? = null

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
                instance.setHostHandlers(pendingAmoHandler, pendingNewTabHandler)
                instance.setThemeChangedListener(pendingThemeListener)
                instance
            }.onFailure { err ->
                lastLoadError = err.message ?: err.javaClass.simpleName
            }.getOrNull()
        }
    }

    fun setHostHandlers(
        onAmoInstallRequest: ((xpiOrDirectUrl: String, pageUrl: String, title: String) -> Unit)?,
        onOpenNewTab: ((url: String) -> Unit)?
    ) {
        pendingAmoHandler = onAmoInstallRequest
        pendingNewTabHandler = onOpenNewTab
        cachedBridge?.setHostHandlers(onAmoInstallRequest, onOpenNewTab)
    }

    fun setThemeChangedListener(listener: ((FirefoxThemePalette?) -> Unit)?) {
        pendingThemeListener = listener
        cachedBridge?.setThemeChangedListener(listener)
    }

    fun setCurrentActivity(activity: Activity?) {
        cachedBridge?.setCurrentActivity(activity)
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

    fun listGeckoExtensions(
        context: Context,
        onResult: (List<NativeGeckoExtension>) -> Unit
    ) {
        val bridge = getBridge()
        if (bridge == null) {
            onResult(emptyList())
            return
        }
        runCatching {
            bridge.listExtensions(context, onResult)
        }.onFailure {
            onResult(emptyList())
        }
    }

    fun setGeckoExtensionEnabled(
        context: Context,
        extId: String,
        enabled: Boolean,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        val bridge = getBridge()
        if (bridge == null) {
            onResult(false, unavailableReason() ?: "GeckoView is unavailable.")
            return
        }
        runCatching {
            bridge.setExtensionEnabled(context, extId, enabled, onResult)
        }.onFailure { err ->
            onResult(false, err.message ?: "Failed to update extension")
        }
    }

    fun uninstallGeckoExtension(
        context: Context,
        extId: String,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        val bridge = getBridge()
        if (bridge == null) {
            onResult(false, unavailableReason() ?: "GeckoView is unavailable.")
            return
        }
        runCatching {
            bridge.uninstallExtension(context, extId, onResult)
        }.onFailure { err ->
            onResult(false, err.message ?: "Failed to remove extension")
        }
    }

    fun openGeckoExtensionPopup(
        activity: Activity,
        extId: String,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        val bridge = getBridge()
        if (bridge == null) {
            onResult(false, unavailableReason() ?: "GeckoView is unavailable.")
            return
        }
        runCatching {
            bridge.openExtensionPopup(activity, extId, onResult)
        }.onFailure { err ->
            onResult(false, err.message ?: "Failed to open extension popup")
        }
    }

    fun openGeckoExtensionOptions(
        activity: Activity,
        extId: String,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        val bridge = getBridge()
        if (bridge == null) {
            onResult(false, unavailableReason() ?: "GeckoView is unavailable.")
            return
        }
        runCatching {
            bridge.openExtensionOptions(activity, extId, onResult)
        }.onFailure { err ->
            onResult(false, err.message ?: "Failed to open extension options")
        }
    }

    fun sendGeckoAgentCommand(
        context: Context,
        payload: JSONObject,
        onResult: (ok: Boolean, result: String, label: String) -> Unit
    ) {
        val bridge = getBridge()
        if (bridge == null) {
            onResult(false, "", "")
            return
        }
        runCatching {
            bridge.sendAgentCommand(context, payload, onResult)
        }.onFailure {
            onResult(false, "", "")
        }
    }

    fun createPersistentGeckoView(context: Context): View? {
        val bridge = getBridge() ?: return null
        return runCatching { bridge.createPersistentView(context) }.getOrNull()
    }

    fun attachTabToPersistentView(persistentView: View, tab: GeckoTabController) {
        runCatching { cachedBridge?.attachTabToView(persistentView, tab) }
    }

    fun detachSessionFromPersistentView(persistentView: View) {
        runCatching { cachedBridge?.detachSessionFromView(persistentView) }
    }

    fun pushFeatureConfig(context: Context) {
        val cfg = JSONObject()
            .put("adBlock", ChromePrefs.isAdBlockEnabled(context))
            .put("youtubeAdBlock", ChromePrefs.isAdBlockEnabled(context))
            .put("sponsorBlock", ChromePrefs.isAdBlockEnabled(context))
            .put("darkMode", ChromePrefs.isDarkWebsitesEnabled(context))
        runCatching { getBridge()?.pushFeatureConfig(context, cfg) }
    }

    fun registerDynamicContentScript(context: Context, spec: JSONObject) {
        runCatching { getBridge()?.registerDynamicContentScript(context, spec) }
    }

    fun setAutomationRecordListener(listener: ((selector: String, label: String, isInput: Boolean) -> Unit)?) {
        runCatching { cachedBridge?.setAutomationRecordListener(listener) }
    }

    fun notifyAmoInstallResult(ok: Boolean, message: String) {
        runCatching { cachedBridge?.notifyAmoInstallResult(ok, message) }
    }

    fun shutdown() {
        runCatching { cachedBridge?.shutdown() }
    }
}
