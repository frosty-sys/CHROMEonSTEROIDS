package com.frostysys

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.lifecycleScope
import com.frostysys.data.model.RnaApp
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MyApplicationTheme
import com.frostysys.ui.theme.VioletSecondary
import com.frostysys.ui.tv.RnaCursorDesign
import com.frostysys.ui.tv.RnaScrollWheelDesign
import com.frostysys.ui.tv.RnaWebInputOverlay
import com.frostysys.ui.tv.TvPerformanceMode
import com.frostysys.ui.tv.advanceInputModeOnHoldOk
import com.frostysys.ui.tv.stepBackInputModeOnBack
import com.frostysys.ui.wizard.buildFaviconUrlForWebsite
import com.frostysys.ui.wizard.resolveWebsiteLogoToPersistentDataUri
import com.frostysys.util.configureAppCheck
import com.frostysys.runtime.RnaAppManifest
import com.frostysys.runtime.RnaAppProfilesStore
import com.frostysys.runtime.RnaAssetServer
import com.frostysys.runtime.RnaCapabilityBridge
import com.frostysys.runtime.RnaPerAppProfile
import com.frostysys.runtime.RnaRuntimeInputController
import com.frostysys.runtime.RnaRuntimeModeHudPill
import com.frostysys.runtime.RnaRuntimeQuickMenuOverlay
import com.frostysys.runtime.RnaSpatialNavScript
import com.frostysys.runtime.RnaWebViewDpadHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class WebContainerActivity : ComponentActivity() {

    companion object {
        const val EXTRA_APP_ID = "extra_rna_app_id"
        const val EXTRA_SLOT_INDEX = "extra_slot_index"
        const val EXTRA_DIRECT_URL = "extra_direct_url"
        const val EXTRA_DIRECT_TITLE = "extra_direct_title"
        const val EXTRA_BROWSER_MODE = "extra_browser_mode"
        const val EXTRA_USER_AGENT_MODE = "extra_user_agent_mode"
        const val EXTRA_DEFAULT_NAV_MODE = "extra_default_nav_mode"
        const val EXTRA_ENABLE_ADBLOCK = "extra_enable_adblock"
        const val EXTRA_MANIFEST_JSON = "extra_manifest_json"
        private const val EXTRA_INTERNAL_LAUNCH_NONCE = "extra_internal_launch_nonce"

        // Process-ephemeral nonce authenticating internal launches that pass arbitrary URLs/manifests/flags
        private val INTERNAL_LAUNCH_NONCE: String = java.util.UUID.randomUUID().toString()

        fun markInternalIntent(intent: Intent): Intent {
            return intent.putExtra(EXTRA_INTERNAL_LAUNCH_NONCE, INTERNAL_LAUNCH_NONCE)
        }

        private fun isTrustedInternalIntent(intent: Intent?): Boolean {
            val supplied = intent?.getStringExtra(EXTRA_INTERNAL_LAUNCH_NONCE) ?: return false
            return com.frostysys.util.RnaKeystoreCrypto.constantTimeEquals(supplied, INTERNAL_LAUNCH_NONCE)
        }

        const val MODE_DPAD = 0
        const val MODE_MOUSE = 1
        const val MODE_SCROLL = 2
        const val MODE_PASSTHROUGH = 3

        const val PREFS_WEB_CONTROLS = "rna_web_controls_prefs"
        const val KEY_CURSOR_DESIGN = "cursor_design"
        const val KEY_SCROLL_DESIGN = "scroll_design"
        const val KEY_BROWSER_DEFAULT_MODE = "browser_default_mode" // "DPAD" or "MOUSE"
        const val KEY_BROWSER_MOUSE_SPEED = "browser_mouse_speed"
        const val KEY_BROWSER_FAST_PERFORMANCE_MODE = "browser_fast_performance_mode"

        const val JS_FAST_BROWSER_OPTIMIZER = """
            javascript:(function() {
                try {
                    if (!document.getElementById('__rna_fast_browser_css__')) {
                        var st = document.createElement('style');
                        st.id = '__rna_fast_browser_css__';
                        st.innerHTML = '*, *::before, *::after { animation: none !important; animation-duration: 0s !important; transition: none !important; transition-duration: 0s !important; scroll-behavior: auto !important; } section, article, main, footer, aside { content-visibility: auto; contain-intrinsic-size: auto 320px; }';
                        (document.head || document.documentElement).appendChild(st);
                    }
                    var imgs = document.querySelectorAll('img');
                    for (var i = 0; i < imgs.length; i++) {
                        if (!imgs[i].getAttribute('loading')) imgs[i].setAttribute('loading', 'lazy');
                        if (!imgs[i].getAttribute('decoding')) imgs[i].setAttribute('decoding', 'async');
                    }
                    var iframes = document.querySelectorAll('iframe');
                    for (var j = 0; j < iframes.length; j++) {
                        if (!iframes[j].getAttribute('loading')) iframes[j].setAttribute('loading', 'lazy');
                    }
                    var media = document.querySelectorAll('video, audio');
                    for (var k = 0; k < media.length; k++) {
                        if (media[k].paused && !media[k].getAttribute('autoplay')) {
                            media[k].setAttribute('preload', 'metadata');
                        }
                    }
                    if (!window.__rnaRafThrottled) {
                        window.__rnaRafThrottled = true;
                        var origRaf = window.requestAnimationFrame;
                        var lastFrameTime = 0;
                        window.requestAnimationFrame = function(cb) {
                            var now = performance.now();
                            var minInterval = document.hidden ? 1000 : 42;
                            var wait = Math.max(0, minInterval - (now - lastFrameTime));
                            if (wait <= 2 && origRaf) {
                                lastFrameTime = now;
                                return origRaf(cb);
                            }
                            return window.setTimeout(function() {
                                lastFrameTime = performance.now();
                                cb(lastFrameTime);
                            }, wait);
                        };
                        var origSetInterval = window.setInterval;
                        window.setInterval = function(fn, delay) {
                            var clamped = (typeof delay === 'number' && delay < 50) ? 50 : delay;
                            return origSetInterval.apply(this, [fn, clamped].concat(Array.prototype.slice.call(arguments, 2)));
                        };
                    }
                } catch(e) {}
            })()
        """

        const val CSS_FORCE_DARK = """
            javascript:(function() {
                var el = document.getElementById('__rna_dark_style__');
                if (!el) {
                    var style = document.createElement('style');
                    style.id = '__rna_dark_style__';
                    style.innerHTML = 'html { filter: invert(90%) hue-rotate(180deg) !important; background: #101218 !important; } img, video, canvas, iframe, svg { filter: invert(100%) hue-rotate(180deg) !important; }';
                    document.head.appendChild(style);
                }
            })()
        """

        const val CSS_REMOVE_DARK = """
            javascript:(function() {
                var el = document.getElementById('__rna_dark_style__');
                if (el) el.remove();
            })()
        """

        // Injected Spatial D-Pad Navigation & Focus Highlighter (delegates to RnaSpatialNavScript)
        const val JS_INIT_SPATIAL_NAV = "javascript:${RnaSpatialNavScript.INJECT_SPATIAL_NAV_JS}"
    }

    private var webView: WebView? = null
    private var currentApp by mutableStateOf<RnaApp?>(null)
    private var isBrowserMode by mutableStateOf(false)
    private var currentUrlState by mutableStateOf("")
    private var currentTitleState by mutableStateOf("")
    private var topBarHeightPx by mutableIntStateOf(0)

    private var defaultBaseMode by mutableIntStateOf(MODE_DPAD)
    private var inputMode by mutableIntStateOf(MODE_DPAD)
    private var runtimeMouseSpeed by mutableFloatStateOf(1.2f)
    private var cursorDesign by mutableStateOf(RnaCursorDesign.CLASSIC_ARROW)
    private var scrollWheelDesign by mutableStateOf(RnaScrollWheelDesign.GLASS_PILL_WHEEL)

    private var cursorX by mutableFloatStateOf(400f)
    private var cursorY by mutableFloatStateOf(360f)
    private var isForcedDark by mutableStateOf(false)
    private var isCursorPressed by mutableStateOf(false)
    private var pageLoadProgress by mutableIntStateOf(0)
    private var modeBannerVisible by mutableStateOf(true)
    private var bannerAutoHideJob: Job? = null

    private var activeDirectionKey by mutableIntStateOf(0)
    private var movementJob: Job? = null

    private var okKeyDownTime: Long = 0L
    private var isLongPressTriggered = false
    private var isOkKeyDown = false
    private var holdOkJob: Job? = null
    private var outOfMemoryMessage by mutableStateOf<String?>(null)
    private var appLoadError by mutableStateOf<String?>(null)
    private var webViewReloadEpoch by mutableIntStateOf(0)
    private var customFullscreenView by mutableStateOf<View?>(null)
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var capturedSiteFavicon: Bitmap? = null
    private var isConvertingDirectSite by mutableStateOf(false)
    private var activeManifest by mutableStateOf<RnaAppManifest?>(null)
    private var activeUserAgentMode by mutableStateOf(RnaAppManifest.UA_TV)
    private var showRuntimeQuickMenu by mutableStateOf(false)
    private var activeBundleFolder: String? = null
    private var assetLoader: androidx.webkit.WebViewAssetLoader? = null
    private var activeProfileKey: String = "default"
    private var activeAppProfile: RnaPerAppProfile? = null
    private val runtimeInputController by lazy {
        RnaRuntimeInputController(
            context = this,
            scope = lifecycleScope,
            webViewProvider = { webView },
            topBarHeightProvider = { topBarHeightPx },
            isBrowserModeProvider = { isBrowserMode },
            mouseSpeedProvider = { runtimeMouseSpeed },
            screenSizeProvider = {
                resources.displayMetrics.widthPixels.toFloat() to resources.displayMetrics.heightPixels.toFloat()
            },
            getInputMode = { inputMode },
            setInputMode = { inputMode = it },
            getCursorPos = { cursorX to cursorY },
            setCursorPos = { x, y -> cursorX = x; cursorY = y },
            setCursorPressed = { isCursorPressed = it },
            setActiveDirection = { activeDirectionKey = it },
            getActiveDirection = { activeDirectionKey },
            onModeBannerRequested = { triggerModeToast() },
            onToggleQuickMenu = { showRuntimeQuickMenu = !showRuntimeQuickMenu },
            onExitRequested = { finish() },
            decorViewDispatch = { ev -> window.decorView.dispatchTouchEvent(ev) },
            customKeyMappingsProvider = { activeAppProfile?.remoteKeyMappings.orEmpty() }
        )
    }

    private fun killWebContainerForLowMemory(reason: String) {
        if (com.frostysys.ui.tv.TvBrowserTabsManager.isSafeRamAutoKillDisabled(this)) return
        if (outOfMemoryMessage != null) return
        outOfMemoryMessage = reason
        val wv = webView
        webView = null
        com.frostysys.ui.tv.RnaControllerNetworkBridge.activeWebViewRef = null
        runCatching {
            wv?.stopLoading()
            wv?.loadUrl("about:blank")
            wv?.clearHistory()
            wv?.clearCache(true)
            (wv?.parent as? ViewGroup)?.removeView(wv)
            wv?.removeAllViews()
            wv?.destroy()
        }
        runCatching { Runtime.getRuntime().gc() }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (com.frostysys.ui.tv.TvBrowserTabsManager.isSafeRamAutoKillDisabled(this)) return
        if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        ) {
            runOnUiThread {
                killWebContainerForLowMemory("Device ran out of memory — webpage closed safely to keep RNA. TV running.")
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        if (com.frostysys.ui.tv.TvBrowserTabsManager.isSafeRamAutoKillDisabled(this)) return
        runOnUiThread {
            killWebContainerForLowMemory("Device ran out of memory — webpage closed safely to keep RNA. TV running.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvPerformanceMode.syncFromPrefs(this)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val dm = resources.displayMetrics
        cursorX = dm.widthPixels / 2f
        cursorY = dm.heightPixels / 2f

        val controlPrefs = getSharedPreferences(PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
        cursorDesign = RnaCursorDesign.fromId(controlPrefs.getString(KEY_CURSOR_DESIGN, null))
        scrollWheelDesign = RnaScrollWheelDesign.fromId(controlPrefs.getString(KEY_SCROLL_DESIGN, null))

        loadIntentTarget(intent)

        setContent {
            MyApplicationTheme {
                ContainerScreen()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        loadIntentTarget(intent)
    }

    private fun loadIntentTarget(targetIntent: Intent) {
        val controlPrefs = getSharedPreferences(PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
        val savedBrowserDefault = controlPrefs.getString(KEY_BROWSER_DEFAULT_MODE, "DPAD") ?: "DPAD"

        val trustedInternal = isTrustedInternalIntent(targetIntent)
        val directUrl = if (trustedInternal) targetIntent.getStringExtra(EXTRA_DIRECT_URL) else null
        val directTitle = if (trustedInternal) {
            targetIntent.getStringExtra(EXTRA_DIRECT_TITLE) ?: "RNA. TV Browser"
        } else {
            "RNA. TV Browser"
        }
        val browserModeExtra = if (trustedInternal) {
            targetIntent.getBooleanExtra(EXTRA_BROWSER_MODE, directUrl != null)
        } else {
            false
        }
        val manifestJsonExtra = if (trustedInternal) targetIntent.getStringExtra(EXTRA_MANIFEST_JSON) else null
        val uaModeExtra = if (trustedInternal) targetIntent.getStringExtra(EXTRA_USER_AGENT_MODE) else null
        val navModeExtra = if (trustedInternal) targetIntent.getStringExtra(EXTRA_DEFAULT_NAV_MODE) else null
        val adBlockExtra = if (trustedInternal && targetIntent.hasExtra(EXTRA_ENABLE_ADBLOCK)) {
            targetIntent.getBooleanExtra(EXTRA_ENABLE_ADBLOCK, true)
        } else {
            null
        }
        isBrowserMode = browserModeExtra
        appLoadError = null
        showRuntimeQuickMenu = false

        val appIdExtra = targetIntent.getStringExtra(EXTRA_APP_ID)
        val componentName = targetIntent.component?.className ?: ""

        val slotNumber = if (componentName.contains("Slot")) {
            val match = Regex("Slot(\\d+)Alias").find(componentName)
            match?.groupValues?.get(1)?.toIntOrNull()
        } else {
            targetIntent.getIntExtra(EXTRA_SLOT_INDEX, -1).takeIf { it > 0 }
        }

        val repo = (application as RnaApplication).repository
        lifecycleScope.launch {
            val parsedExtraManifest = manifestJsonExtra?.let { RnaAppManifest.parseJson(it) }
            val app = when {
                parsedExtraManifest != null -> {
                    val safeEntry = if (parsedExtraManifest.isWasmBundle) {
                        RnaAssetServer.toVirtualBundleUrlIfLocal(this@WebContainerActivity, parsedExtraManifest.entry)
                            ?: parsedExtraManifest.entry
                    } else {
                        parsedExtraManifest.entry
                    }
                    RnaApp(
                        id = parsedExtraManifest.id,
                        packageName = "com.rna.sandbox.${parsedExtraManifest.id}",
                        title = parsedExtraManifest.name,
                        version = parsedExtraManifest.version,
                        sourceType = if (parsedExtraManifest.isWasmBundle) "BUNDLE" else "URL",
                        sourceUriOrContent = safeEntry,
                        isTvEnabled = true,
                        defaultInputMode = parsedExtraManifest.defaultNavMode.uppercase(),
                        mouseSpeed = controlPrefs.getFloat(KEY_BROWSER_MOUSE_SPEED, 1.2f),
                        forceDarkMode = false,
                        showLoadingBar = true,
                        loadingBarColor = "#38BDF8",
                        permissions = parsedExtraManifest.permissions.toList()
                    )
                }
                directUrl != null -> {
                    RnaApp(
                        id = "direct_${RnaAppManifest.sanitizeId(directTitle)}",
                        packageName = "com.rna.browser",
                        title = directTitle,
                        sourceType = if (RnaAssetServer.isVirtualOriginUrl(directUrl)) "BUNDLE" else "URL",
                        sourceUriOrContent = directUrl,
                        isTvEnabled = true,
                        defaultInputMode = navModeExtra?.uppercase() ?: savedBrowserDefault,
                        mouseSpeed = controlPrefs.getFloat(KEY_BROWSER_MOUSE_SPEED, 1.2f),
                        forceDarkMode = false,
                        showLoadingBar = true,
                        loadingBarColor = "#38BDF8",
                        permissions = listOf(
                            RnaAppManifest.PERM_STORAGE,
                            RnaAppManifest.PERM_TOAST,
                            RnaAppManifest.PERM_NAV,
                            RnaAppManifest.PERM_EXIT,
                            RnaAppManifest.PERM_INTERNET
                        )
                    )
                }
                appIdExtra != null -> repo.getAppById(appIdExtra)
                slotNumber != null -> repo.getAppBySlot(slotNumber)
                else -> null
            }

            if (app != null) {
                val baseManifest = parsedExtraManifest ?: RnaAppManifest.fromRnaApp(app)
                val resolvedEntry = if (baseManifest.isWasmBundle) {
                    RnaAssetServer.toVirtualBundleUrlIfLocal(this@WebContainerActivity, baseManifest.entry)
                        ?: baseManifest.entry
                } else {
                    baseManifest.entry
                }
                val profileKey = RnaAppProfilesStore.resolveProfileKey(app.id.takeUnless { it.startsWith("direct_") }, resolvedEntry)
                val savedProfile = RnaAppProfilesStore.getProfile(this@WebContainerActivity, profileKey)
                activeProfileKey = profileKey
                activeAppProfile = savedProfile
                val finalManifest = baseManifest.copy(
                    entry = resolvedEntry,
                    userAgentMode = RnaAppManifest.normalizeUserAgentMode(uaModeExtra ?: savedProfile?.userAgentMode ?: baseManifest.userAgentMode),
                    defaultNavMode = RnaAppManifest.normalizeNavMode(navModeExtra ?: savedProfile?.navMode ?: baseManifest.defaultNavMode),
                    enableAdBlock = adBlockExtra ?: savedProfile?.enableAdBlock ?: baseManifest.enableAdBlock
                )
                activeManifest = finalManifest
                activeUserAgentMode = finalManifest.userAgentMode
                val bundleFolder = RnaAssetServer.extractBundleFolderFromUrl(finalManifest.entry)
                activeBundleFolder = bundleFolder
                assetLoader = if (finalManifest.isWasmBundle || RnaAssetServer.isVirtualOriginUrl(finalManifest.entry)) {
                    RnaAssetServer.createAssetLoader(applicationContext, bundleFolder)
                } else {
                    null
                }
                savedProfile?.zoomPercent?.let { zp -> webView?.settings?.textZoom = zp }

                val previousId = currentApp?.id
                currentApp = app.copy(sourceUriOrContent = resolvedEntry)
                currentUrlState = resolvedEntry
                currentTitleState = app.title
                isForcedDark = app.forceDarkMode
                runtimeMouseSpeed = app.mouseSpeed.coerceIn(0.5f, 3.0f)
                val base = finalManifest.toInputModeInt()
                defaultBaseMode = if (base == MODE_PASSTHROUGH) MODE_DPAD else base
                inputMode = base
                if (parsedExtraManifest == null && !app.id.startsWith("direct_")) {
                    repo.markAppLaunched(app.id)
                }
                if (previousId != null && previousId != app.id) {
                    webView?.let { loadAppContent(it, app.copy(sourceUriOrContent = resolvedEntry)) }
                }
                triggerModeToast()
            } else {
                appLoadError = "Could not find this RNA. web app in storage. It may have been uninstalled."
            }
        }
    }

    private fun convertCurrentDirectWebsiteToApp() {
        if (isConvertingDirectSite) return
        val liveUrl = webView?.url?.takeIf { it.isNotBlank() && !it.startsWith("about:") }
            ?: currentUrlState.takeIf { it.isNotBlank() }
            ?: return
        val normalizedUrl = if (liveUrl.startsWith("http://", true) || liveUrl.startsWith("https://", true)) {
            liveUrl
        } else {
            "https://$liveUrl"
        }
        val title = (webView?.title?.takeIf { it.isNotBlank() } ?: currentTitleState)
            .take(30)
            .ifBlank { "Web App" }
        isConvertingDirectSite = true
        Toast.makeText(this, "Converting '$title' to RNA. App...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val persistentIcon = resolveWebsiteLogoToPersistentDataUri(
                context = this@WebContainerActivity,
                candidateUri = buildFaviconUrlForWebsite(normalizedUrl),
                websiteUrl = normalizedUrl,
                fallbackTitle = title,
                capturedWebViewFavicon = capturedSiteFavicon
            )
            val appId = UUID.randomUUID().toString()
            val slug = title.lowercase().replace("[^a-z0-9]".toRegex(), "").take(24).ifBlank { "webapp" }
            val newApp = RnaApp(
                id = appId,
                packageName = "com.rna.$slug.${appId.take(4)}",
                title = title,
                version = "1.0.0",
                sourceType = "URL",
                sourceUriOrContent = normalizedUrl,
                iconBase64 = persistentIcon,
                bannerBase64 = persistentIcon,
                isTvEnabled = true,
                isTvFavorite = true,
                defaultInputMode = if (defaultBaseMode == MODE_MOUSE) "MOUSE" else "DPAD",
                mouseSpeed = runtimeMouseSpeed,
                forceDarkMode = isForcedDark,
                showLoadingBar = true,
                loadingBarColor = "#BAC3FF"
            )
            val repo = (application as RnaApplication).repository
            repo.installApp(newApp, useSlotAlias = true, pinShortcut = true)
            isConvertingDirectSite = false
            Toast.makeText(
                this@WebContainerActivity,
                "Installed '$title' to RNA. TV Home & Apps!",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onDestroy() {
        runtimeInputController.cancelAllJobs()
        movementJob?.cancel()
        holdOkJob?.cancel()
        bannerAutoHideJob?.cancel()
        com.frostysys.ui.tv.RnaControllerNetworkBridge.activeWebViewRef = null
        // Strictly destroy WebView and release all DOM/JS/Wasm memory when container closes
        webView?.let { wv ->
            runCatching {
                RnaWebViewDpadHelper.destroy(wv)
                wv.removeJavascriptInterface(RnaCapabilityBridge.JS_OBJECT_NAME)
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.clearHistory()
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.removeAllViews()
                wv.destroy()
            }
        }
        webView = null
        super.onDestroy()
    }

    private fun triggerModeToast() {
        modeBannerVisible = true
        bannerAutoHideJob?.cancel()
        bannerAutoHideJob = lifecycleScope.launch {
            delay(2500L)
            modeBannerVisible = false
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Composable
    private fun ContainerScreen() {
        val app = currentApp
        var showAddressDialog by remember { mutableStateOf(false) }
        var showControlsCustomizeDialog by remember { mutableStateOf(false) }

        // Apply Dark Mode CSS only when isForcedDark actually changes (never on every recomposition)
        LaunchedEffect(isForcedDark) {
            val wv = webView ?: return@LaunchedEffect
            if (isForcedDark) {
                wv.loadUrl(CSS_FORCE_DARK)
            } else {
                wv.loadUrl(CSS_REMOVE_DARK)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E1017))
        ) {
            if (appLoadError != null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF161B2A),
                        border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.6f)),
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Web App Unavailable",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp
                            )
                            Text(
                                text = appLoadError.orEmpty(),
                                color = Color(0xFFA0AFC6),
                                fontSize = 13.5.sp
                            )
                            Button(
                                onClick = { finish() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = Color(0xFF0A0E17)
                                ),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Return Home", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else if (app == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = CyanPrimary)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Initializing RNA. Container...",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // 1. Browser Top Bar (Visible when launched in Browser Mode)
                    if (isBrowserMode) {
                        RnaBrowserTopBar(
                            currentTitle = currentTitleState.ifBlank { app.title },
                            currentUrl = currentUrlState.ifBlank { app.sourceUriOrContent },
                            inputMode = inputMode,
                            mouseSpeed = runtimeMouseSpeed,
                            isForcedDark = isForcedDark,
                            isConvertingToApp = isConvertingDirectSite,
                            onHomeClick = { finish() },
                            onBackClick = {
                                if (webView?.canGoBack() == true) webView?.goBack() else finish()
                            },
                            onForwardClick = {
                                if (webView?.canGoForward() == true) webView?.goForward()
                            },
                            onReloadClick = { webView?.reload() },
                            onEditAddressClick = { showAddressDialog = true },
                            onConvertToAppClick = { convertCurrentDirectWebsiteToApp() },
                            onCycleInputMode = {
                                val next = advanceInputModeOnHoldOk(inputMode, defaultBaseMode)
                                if (next != MODE_DPAD) {
                                    RnaWebViewDpadHelper.clearFocus(webView)
                                } else {
                                    webView?.requestFocus()
                                }
                                inputMode = next
                                triggerModeToast()
                            },
                            onOpenControlsSettings = { showControlsCustomizeDialog = true },
                            onToggleDark = { isForcedDark = !isForcedDark },
                            modifier = Modifier.onGloballyPositioned { coords ->
                                topBarHeightPx = coords.size.height
                            }
                        )
                    }

                    // 2. WebView Container
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (outOfMemoryMessage != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF0A0D16)),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(26.dp),
                                    color = Color(0xFF141929),
                                    border = BorderStroke(2.dp, Color(0xFFF59E0B)),
                                    modifier = Modifier.padding(28.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Device Ran Out of Memory",
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 21.sp
                                        )
                                        Text(
                                            text = outOfMemoryMessage.orEmpty(),
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 14.sp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Button(
                                                onClick = {
                                                    outOfMemoryMessage = null
                                                    webViewReloadEpoch += 1
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = CyanPrimary,
                                                    contentColor = Color(0xFF090D16)
                                                ),
                                                shape = RoundedCornerShape(14.dp)
                                            ) {
                                                Text("Reload Page", fontWeight = FontWeight.Black)
                                            }
                                            OutlinedButton(
                                                onClick = { finish() },
                                                shape = RoundedCornerShape(14.dp)
                                            ) {
                                                Text("Return Home", color = Color.White, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            androidx.compose.runtime.key(webViewReloadEpoch) {
                                AndroidView(
                                    modifier = Modifier.fillMaxSize(),
                                    factory = { ctx ->
                                        WebView(ctx).apply {
                                            webView = this
                                            com.frostysys.ui.tv.RnaControllerNetworkBridge.activeWebViewRef = java.lang.ref.WeakReference(this)
                                            val fastBrowserOn = ctx.getSharedPreferences(PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
                                                .getBoolean(KEY_BROWSER_FAST_PERFORMANCE_MODE, true)
                                            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                                            }
                                            isFocusable = true
                                            isFocusableInTouchMode = true
                                            CookieManager.getInstance().setAcceptCookie(true)
                                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                            settings.apply {
                                                javaScriptEnabled = true
                                                domStorageEnabled = true
                                                databaseEnabled = true
                                                loadWithOverviewMode = true
                                                useWideViewPort = true
                                                allowFileAccess = false
                                                allowContentAccess = false
                                                @Suppress("DEPRECATION")
                                                allowFileAccessFromFileURLs = false
                                                @Suppress("DEPRECATION")
                                                allowUniversalAccessFromFileURLs = false
                                                mediaPlaybackRequiresUserGesture = if (activeManifest?.isWasmBundle == true) false else fastBrowserOn
                                                cacheMode = WebSettings.LOAD_DEFAULT
                                                setSupportZoom(true)
                                                builtInZoomControls = true
                                                displayZoomControls = false
                                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                                setSupportMultipleWindows(false)
                                                userAgentString = RnaAppManifest.resolveUserAgent(
                                                    activeUserAgentMode,
                                                    settings.userAgentString
                                                )
                                            }

                                            activeManifest?.takeIf {
                                                it.isWasmBundle || RnaAssetServer.isVirtualOriginUrl(it.entry)
                                            }?.let { manifest ->
                                                val bridge = RnaCapabilityBridge(
                                                    context = ctx,
                                                    manifest = manifest,
                                                    currentOriginProvider = { currentUrlState },
                                                    navModeProvider = {
                                                        when (inputMode) {
                                                            MODE_MOUSE -> RnaAppManifest.NAV_CURSOR
                                                            MODE_PASSTHROUGH -> RnaAppManifest.NAV_PASSTHROUGH
                                                            else -> RnaAppManifest.NAV_DPAD
                                                        }
                                                    },
                                                    onRequestNavMode = { req ->
                                                        val modeInt = when (req) {
                                                            RnaAppManifest.NAV_CURSOR -> MODE_MOUSE
                                                            RnaAppManifest.NAV_PASSTHROUGH -> MODE_PASSTHROUGH
                                                            else -> MODE_DPAD
                                                        }
                                                        runtimeInputController.applyInputMode(modeInt)
                                                        true
                                                    },
                                                    onExitRequested = { finish() }
                                                )
                                                val useSecurePort = androidx.webkit.WebViewFeature.isFeatureSupported(
                                                    androidx.webkit.WebViewFeature.WEB_MESSAGE_LISTENER
                                                ) && androidx.webkit.WebViewFeature.isFeatureSupported(
                                                    androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT
                                                )
                                                if (useSecurePort) {
                                                    val allowedOrigins = setOf(RnaAssetServer.VIRTUAL_ORIGIN)
                                                    androidx.webkit.WebViewCompat.addWebMessageListener(
                                                        this,
                                                        RnaCapabilityBridge.PORT_NAME,
                                                        allowedOrigins
                                                    ) { _, message, sourceOrigin, isMainFrame, _ ->
                                                        bridge.handleWebMessage(
                                                            rawJson = message.data,
                                                            isMainFrame = isMainFrame,
                                                            sourceOrigin = sourceOrigin.toString()
                                                        )
                                                    }
                                                    androidx.webkit.WebViewCompat.addDocumentStartJavaScript(
                                                        this,
                                                        bridge.buildDocumentStartShimJs(),
                                                        allowedOrigins
                                                    )
                                                } else {
                                                    // Legacy WebView fallback (older Android TV ROMs without WebMessageListener)
                                                    addJavascriptInterface(bridge, RnaCapabilityBridge.JS_OBJECT_NAME)
                                                }
                                            }

                                            webViewClient = object : WebViewClient() {
                                                override fun onReceivedSslError(
                                                    view: WebView?,
                                                    handler: android.webkit.SslErrorHandler?,
                                                    error: android.net.http.SslError?
                                                ) {
                                                    handler?.cancel()
                                                }

                                                override fun shouldInterceptRequest(
                                                    view: WebView?,
                                                    request: WebResourceRequest?
                                                ): android.webkit.WebResourceResponse? {
                                                    val reqUri = request?.url
                                                        ?: return super.shouldInterceptRequest(view, request)
                                                    val reqUrl = reqUri.toString()
                                                    if (RnaAssetServer.isVirtualOriginUrl(reqUrl)) {
                                                        val isSandboxed = activeManifest?.let {
                                                            it.isWasmBundle || RnaAssetServer.isVirtualOriginUrl(it.entry)
                                                        } == true
                                                        val loader = assetLoader
                                                        return if (isSandboxed && loader != null) {
                                                            loader.shouldInterceptRequest(reqUri)
                                                        } else {
                                                            android.webkit.WebResourceResponse(
                                                                "text/plain",
                                                                "UTF-8",
                                                                403,
                                                                "Forbidden",
                                                                emptyMap(),
                                                                java.io.ByteArrayInputStream(ByteArray(0))
                                                            )
                                                        }
                                                    }
                                                    val adBlockAllowed = activeManifest?.enableAdBlock ?: true
                                                    if (adBlockAllowed &&
                                                        com.frostysys.ui.tv.TvBrowserAdBlocker.isActiveForSite(ctx, currentUrlState) &&
                                                        com.frostysys.ui.tv.TvBrowserAdBlocker.isAdOrTrackerUrl(reqUrl)
                                                    ) {
                                                        return com.frostysys.ui.tv.TvBrowserAdBlocker.emptyBlockedResponse()
                                                    }
                                                    return super.shouldInterceptRequest(view, request)
                                                }

                                                override fun onRenderProcessGone(
                                                    view: WebView?,
                                                    detail: RenderProcessGoneDetail?
                                                ): Boolean {
                                                    runOnUiThread {
                                                        killWebContainerForLowMemory("Device ran out of memory — webpage closed safely to keep RNA. TV running.")
                                                    }
                                                    return true
                                                }

                                                override fun onPageFinished(view: WebView?, url: String?) {
                                                    super.onPageFinished(view, url)
                                                    if (!url.isNullOrBlank()) {
                                                        currentUrlState = url
                                                    }
                                                    if (!view?.title.isNullOrBlank()) {
                                                        currentTitleState = view?.title ?: currentTitleState
                                                    }
                                                    RnaWebViewDpadHelper.injectSpatialNav(ctx, view)
                                                    if (fastBrowserOn && activeManifest?.isWasmBundle != true) {
                                                        view?.loadUrl(JS_FAST_BROWSER_OPTIMIZER)
                                                    }
                                                    view?.evaluateJavascript(com.frostysys.ui.tv.RnaControllerNetworkBridge.buildXboxGamepadSpoofJs(), null)
                                                    if (activeManifest?.isWasmBundle != true) {
                                                        com.frostysys.ui.tv.TvBrowserAdBlocker.injectCookieAndNagAutoDismissIfEnabled(ctx, view, url ?: currentUrlState)
                                                    }
                                                    if (isForcedDark) {
                                                        view?.loadUrl(CSS_FORCE_DARK)
                                                    }
                                                }

                                                override fun shouldOverrideUrlLoading(
                                                    view: WebView?,
                                                    request: WebResourceRequest?
                                                ): Boolean {
                                                    val target = request?.url?.toString() ?: return false
                                                    val lower = target.lowercase()
                                                    if (RnaAssetServer.isVirtualOriginUrl(target) ||
                                                        lower.startsWith("http://") ||
                                                        lower.startsWith("https://")
                                                    ) {
                                                        currentUrlState = target
                                                        return false
                                                    }
                                                    if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("file:")) {
                                                        return true
                                                    }
                                                    // Handle intent:// fallback URLs cleanly with strict http/https non-virtual validation
                                                    if (lower.startsWith("intent://")) {
                                                        runCatching {
                                                            val parsed = Intent.parseUri(target, Intent.URI_INTENT_SCHEME)
                                                            val fallback = parsed.getStringExtra("browser_fallback_url")?.trim()
                                                            if (!fallback.isNullOrBlank()) {
                                                                val fbUri = Uri.parse(fallback)
                                                                val fbScheme = fbUri.scheme?.lowercase()
                                                                if ((fbScheme == "http" || fbScheme == "https") &&
                                                                    !RnaAssetServer.isVirtualOriginUrl(fallback)
                                                                ) {
                                                                    currentUrlState = fallback
                                                                    view?.loadUrl(fallback)
                                                                }
                                                                return true
                                                            }
                                                        }
                                                        return true
                                                    }
                                                    if (lower.startsWith("mailto:") || lower.startsWith("tel:") || lower.startsWith("market://")) {
                                                        runCatching {
                                                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                                                        }
                                                        return true
                                                    }
                                                    return true
                                                }
                                            }

                                            webChromeClient = object : WebChromeClient() {
                                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                    super.onProgressChanged(view, newProgress)
                                                    pageLoadProgress = newProgress
                                                }

                                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                                    super.onReceivedTitle(view, title)
                                                    if (!title.isNullOrBlank()) {
                                                        currentTitleState = title
                                                    }
                                                }

                                                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                                                    super.onReceivedIcon(view, icon)
                                                    if (icon != null && !icon.isRecycled && icon.width >= 16 && icon.height >= 16) {
                                                        capturedSiteFavicon = icon.copy(Bitmap.Config.ARGB_8888, false)
                                                    }
                                                }

                                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                                    if (customFullscreenView != null) {
                                                        callback?.onCustomViewHidden()
                                                        return
                                                    }
                                                    customFullscreenView = view
                                                    customViewCallback = callback
                                                }

                                                override fun onHideCustomView() {
                                                    customFullscreenView = null
                                                    runCatching { customViewCallback?.onCustomViewHidden() }
                                                    customViewCallback = null
                                                }

                                                override fun onPermissionRequest(request: PermissionRequest?) {
                                                    request?.grant(request.resources)
                                                }

                                                override fun onGeolocationPermissionsShowPrompt(
                                                    origin: String?,
                                                    callback: GeolocationPermissions.Callback?
                                                ) {
                                                    callback?.invoke(origin, true, false)
                                                }
                                            }

                                            loadAppContent(this, app)
                                        }
                                    }
                                )
                            }
                        }

                        // Fullscreen HTML5 Video Container Overlay
                        customFullscreenView?.let { fsView ->
                            AndroidView(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black),
                                factory = { ctx ->
                                    FrameLayout(ctx).apply {
                                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                                        addView(
                                            fsView,
                                            FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                        )
                                    }
                                }
                            )
                        }

                        // Top Loading Progress Bar
                        if (app.showLoadingBar && pageLoadProgress in 1..99) {
                            val barColor = parseHexColor(app.loadingBarColor, CyanPrimary)
                            LinearProgressIndicator(
                                progress = { pageLoadProgress / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (!isBrowserMode) Modifier.statusBarsPadding() else Modifier)
                                    .height(3.dp)
                                    .align(Alignment.TopCenter)
                                    .testTag("container_top_loading_bar"),
                                color = barColor,
                                trackColor = Color.Transparent
                            )
                        }
                    }
                }

                // 3. Unified Cursor / Scroll Overlay + Minimal Auto-Hiding Runtime Mode HUD Pill
                RnaWebInputOverlay(
                    inputMode = inputMode,
                    defaultBaseMode = defaultBaseMode,
                    cursorX = cursorX,
                    cursorY = cursorY,
                    isCursorPressed = isCursorPressed,
                    cursorDesign = cursorDesign,
                    scrollWheelDesign = scrollWheelDesign,
                    mouseSpeed = runtimeMouseSpeed,
                    modeBannerVisible = false,
                    activeScrollDirection = activeDirectionKey,
                    onScrollStepClick = { dx, dy ->
                        webView?.scrollBy(dx, dy)
                        webView?.evaluateJavascript("window.scrollBy({left: $dx, top: $dy, behavior: 'auto'});", null)
                    }
                )

                RnaRuntimeModeHudPill(
                    inputMode = inputMode,
                    visible = modeBannerVisible && !showRuntimeQuickMenu,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (isBrowserMode) 64.dp else 20.dp)
                )

                if (showRuntimeQuickMenu) {
                    var currentDpadEngine by remember { mutableStateOf(RnaWebViewDpadHelper.getDpadEngineMode(this@WebContainerActivity)) }
                    RnaRuntimeQuickMenuOverlay(
                        appName = currentTitleState.ifBlank { app.title },
                        inputMode = inputMode,
                        userAgentMode = activeUserAgentMode,
                        remoteKeyMappings = activeAppProfile?.remoteKeyMappings.orEmpty(),
                        onSetRemoteKeyMapping = { keyCode, action ->
                            RnaAppProfilesStore.setKeyMapping(this@WebContainerActivity, activeProfileKey, keyCode, action)
                            activeAppProfile = RnaAppProfilesStore.getProfile(this@WebContainerActivity, activeProfileKey)
                        },
                        onSelectInputMode = { nextMode ->
                            runtimeInputController.applyInputMode(nextMode)
                            val modeSlug = when (nextMode) {
                                MODE_MOUSE -> "cursor"
                                MODE_SCROLL -> "scroll"
                                MODE_PASSTHROUGH -> "passthrough"
                                else -> "dpad"
                            }
                            val updated = (activeAppProfile ?: RnaPerAppProfile(
                                key = activeProfileKey,
                                userAgentMode = activeUserAgentMode,
                                enableAdBlock = activeManifest?.enableAdBlock ?: true
                            )).copy(navMode = modeSlug)
                            activeAppProfile = updated
                            RnaAppProfilesStore.saveProfile(this@WebContainerActivity, updated)
                        },
                        dpadEngineMode = currentDpadEngine,
                        onSelectDpadEngineMode = { mode ->
                            currentDpadEngine = mode
                            RnaWebViewDpadHelper.setDpadEngineMode(this@WebContainerActivity, mode, webView)
                            webView?.requestFocus()
                        },
                        onToggleUserAgent = {
                            val nextUa = if (activeUserAgentMode == RnaAppManifest.UA_DESKTOP) {
                                RnaAppManifest.UA_TV
                            } else {
                                RnaAppManifest.UA_DESKTOP
                            }
                            activeUserAgentMode = nextUa
                            val updated = (activeAppProfile ?: RnaPerAppProfile(
                                key = activeProfileKey,
                                enableAdBlock = activeManifest?.enableAdBlock ?: true
                            )).copy(userAgentMode = nextUa)
                            activeAppProfile = updated
                            RnaAppProfilesStore.saveProfile(this@WebContainerActivity, updated)
                            webView?.let { wv ->
                                wv.settings.userAgentString = RnaAppManifest.resolveUserAgent(nextUa, WebSettings.getDefaultUserAgent(this@WebContainerActivity))
                                wv.reload()
                            }
                        },
                        onReload = { webView?.reload() },
                        onExitApp = { finish() },
                        onDismiss = {
                            showRuntimeQuickMenu = false
                            webView?.requestFocus()
                        }
                    )
                }

                // 4. Compact Bottom-Right Controls & Dark Mode Floating Pills (when not in Browser Mode)
                if (!isBrowserMode) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xAA141824),
                            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .size(36.dp)
                                .clickable { showControlsCustomizeDialog = true }
                                .testTag("container_controls_settings_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Customize D-Pad, Mouse & Scroll",
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (isForcedDark) VioletSecondary.copy(alpha = 0.85f) else Color(0x88141824),
                            modifier = Modifier
                                .size(36.dp)
                                .clickable { isForcedDark = !isForcedDark }
                                .testTag("container_dark_toggle")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isForcedDark) Icons.Default.DarkMode else Icons.Default.LightMode,
                                    contentDescription = "Force Dark Mode",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 5. Controls & Designs Customization Dialog (Default Mode, Speed, Cursor & Scroll Wheel Designs)
                if (showControlsCustomizeDialog) {
                    val prefs = remember { getSharedPreferences(PREFS_WEB_CONTROLS, Context.MODE_PRIVATE) }
                    Dialog(onDismissRequest = { showControlsCustomizeDialog = false }) {
                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E202B)),
                            border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "D-Pad, Mouse & Scroll Wheel Settings",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp
                                )

                                Text(
                                    text = "Default Input Mode (Hold OK to cycle • Back to step down):",
                                    color = Color(0xFFB5B6C6),
                                    fontSize = 11.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            defaultBaseMode = MODE_DPAD
                                            inputMode = MODE_DPAD
                                            prefs.edit().putString(KEY_BROWSER_DEFAULT_MODE, "DPAD").apply()
                                            triggerModeToast()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (defaultBaseMode == MODE_DPAD) CyanPrimary else Color(0xFF282A37),
                                            contentColor = if (defaultBaseMode == MODE_DPAD) Color(0xFF12131A) else Color.White
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("D-Pad Default", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }

                                    Button(
                                        onClick = {
                                            defaultBaseMode = MODE_MOUSE
                                            inputMode = MODE_MOUSE
                                            prefs.edit().putString(KEY_BROWSER_DEFAULT_MODE, "MOUSE").apply()
                                            triggerModeToast()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (defaultBaseMode == MODE_MOUSE) CyanPrimary else Color(0xFF282A37),
                                            contentColor = if (defaultBaseMode == MODE_MOUSE) Color(0xFF12131A) else Color.White
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Mouse Default", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }

                                Text("Mouse Cursor Design:", color = Color(0xFFB5B6C6), fontSize = 11.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    RnaCursorDesign.entries.forEach { design ->
                                        val selected = cursorDesign == design
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) CyanPrimary.copy(alpha = 0.22f) else Color(0xFF282A37),
                                            border = BorderStroke(1.dp, if (selected) CyanPrimary else Color.Transparent),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    cursorDesign = design
                                                    prefs.edit().putString(KEY_CURSOR_DESIGN, design.id).apply()
                                                }
                                        ) {
                                            Text(
                                                text = design.label.substringBefore(" "),
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                            )
                                        }
                                    }
                                }

                                Text("Scroll Wheel Design:", color = Color(0xFFB5B6C6), fontSize = 11.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    RnaScrollWheelDesign.entries.forEach { design ->
                                        val selected = scrollWheelDesign == design
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) VioletSecondary.copy(alpha = 0.22f) else Color(0xFF282A37),
                                            border = BorderStroke(1.dp, if (selected) VioletSecondary else Color.Transparent),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    scrollWheelDesign = design
                                                    prefs.edit().putString(KEY_SCROLL_DESIGN, design.id).apply()
                                                }
                                        ) {
                                            Text(
                                                text = design.label.substringBefore(" "),
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Button(
                                        onClick = { showControlsCustomizeDialog = false },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CyanPrimary,
                                            contentColor = Color(0xFF12131A)
                                        )
                                    ) {
                                        Text("Done", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Browser URL / Search Input Dialog
                if (showAddressDialog) {
                    var inputUrl by remember { mutableStateOf(currentUrlState) }
                    Dialog(onDismissRequest = { showAddressDialog = false }) {
                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E202B)),
                            border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Navigate or Search Web",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp
                                )
                                OutlinedTextField(
                                    value = inputUrl,
                                    onValueChange = { inputUrl = it },
                                    label = { Text("Enter URL or Search Query") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CyanPrimary,
                                        unfocusedBorderColor = Color(0xFF454653),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutlinedButton(onClick = { showAddressDialog = false }) {
                                        Text("Cancel", color = Color(0xFFC6C5D0))
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = {
                                            val trimmed = inputUrl.trim()
                                            if (trimmed.isNotEmpty()) {
                                                val target = when {
                                                    trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                                                    trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
                                                    else -> "https://www.google.com/search?q=${Uri.encode(trimmed)}"
                                                }
                                                currentUrlState = target
                                                webView?.loadUrl(target)
                                            }
                                            showAddressDialog = false
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CyanPrimary,
                                            contentColor = Color(0xFF172778)
                                        )
                                    ) {
                                        Text("Go", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun RnaBrowserTopBar(
        currentTitle: String,
        currentUrl: String,
        inputMode: Int,
        mouseSpeed: Float,
        isForcedDark: Boolean,
        isConvertingToApp: Boolean = false,
        onHomeClick: () -> Unit,
        onBackClick: () -> Unit,
        onForwardClick: () -> Unit,
        onReloadClick: () -> Unit,
        onEditAddressClick: () -> Unit,
        onConvertToAppClick: () -> Unit,
        onCycleInputMode: () -> Unit,
        onOpenControlsSettings: () -> Unit,
        onToggleDark: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        Surface(
            color = Color(0xFF161822),
            border = BorderStroke(1.dp, Color(0x22FFFFFF)),
            modifier = modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .testTag("rna_browser_top_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBackClick, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color(0xFFE3E1EC),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onForwardClick, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Forward",
                        tint = Color(0xFFE3E1EC),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onReloadClick, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reload",
                        tint = Color(0xFFE3E1EC),
                        modifier = Modifier.size(18.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF222534),
                    border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onEditAddressClick() }
                        .testTag("browser_address_bar")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentTitle,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentUrl,
                                color = Color(0xFF90909E),
                                fontSize = 9.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Convert current website to standalone RNA. App
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = EmeraldSuccess.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, EmeraldSuccess),
                    modifier = Modifier
                        .clickable(enabled = !isConvertingToApp) { onConvertToAppClick() }
                        .testTag("browser_convert_to_app_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.InstallMobile,
                            contentDescription = "Convert to App",
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isConvertingToApp) "Saving..." else "Convert to App",
                            color = EmeraldSuccess,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }

                // Mouse / D-Pad / Scroll Mode Switcher Pill
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (inputMode == MODE_MOUSE) Color(0xFF303F9F) else Color(0xFF282A37),
                    border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .clickable { onCycleInputMode() }
                        .testTag("browser_mouse_mode_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = when (inputMode) {
                                MODE_MOUSE -> Icons.Default.Mouse
                                MODE_SCROLL -> Icons.Default.SwapVert
                                else -> Icons.Default.Tv
                            },
                            contentDescription = "Switch Input Mode",
                            tint = CyanPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = when (inputMode) {
                                MODE_MOUSE -> "Mouse"
                                MODE_SCROLL -> "Scroll"
                                else -> "D-Pad"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }

                // Controls Settings & Speed Button
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF282A37),
                    modifier = Modifier
                        .clickable { onOpenControlsSettings() }
                        .testTag("browser_mouse_speed_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = "Controls & Speed",
                            tint = CyanPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${String.format("%.1f", mouseSpeed)}x",
                            color = Color(0xFFE3E1EC),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }

                IconButton(
                    onClick = onToggleDark,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("container_dark_toggle")
                ) {
                    Icon(
                        imageVector = if (isForcedDark) Icons.Default.DarkMode else Icons.Default.LightMode,
                        contentDescription = "Dark Mode",
                        tint = if (isForcedDark) VioletSecondary else Color(0xFFE3E1EC),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    private fun parseHexColor(hex: String, fallback: Color): Color {
        return try {
            Color(android.graphics.Color.parseColor(hex))
        } catch (e: Exception) {
            fallback
        }
    }

    private fun loadAppContent(wv: WebView, app: RnaApp) {
        when (app.sourceType.uppercase()) {
            "URL" -> {
                val trimmed = app.sourceUriOrContent.trim()
                val lower = trimmed.lowercase()
                if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("file:")) {
                    appLoadError = "Blocked unsafe app URL scheme."
                    return
                }
                val url = if (lower.startsWith("http://") || lower.startsWith("https://")) {
                    trimmed
                } else {
                    "https://$trimmed"
                }
                wv.loadUrl(url)
            }
            "CODE", "HTML" -> {
                wv.loadDataWithBaseURL(RnaAssetServer.VIRTUAL_ORIGIN + "/", app.sourceUriOrContent, "text/html", "UTF-8", null)
            }
            "BUNDLE" -> {
                val safeUrl = RnaAssetServer.toVirtualBundleUrlIfLocal(this, app.sourceUriOrContent)
                    ?: app.sourceUriOrContent
                if (RnaAssetServer.isVirtualOriginUrl(safeUrl) || safeUrl.startsWith("https://", ignoreCase = true)) {
                    wv.loadUrl(safeUrl)
                } else {
                    appLoadError = "Invalid bundle entry URL."
                }
            }
        }
    }

    // ── Native D-Pad / Virtual Cursor / Scroll / Passthrough Input Router ─────

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (outOfMemoryMessage != null || appLoadError != null || currentApp == null) {
            return super.onKeyDown(keyCode, event)
        }
        if (runtimeInputController.handleKeyDown(keyCode, event, showRuntimeQuickMenu)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (outOfMemoryMessage != null || appLoadError != null || currentApp == null) {
            return super.onKeyUp(keyCode, event)
        }
        if (runtimeInputController.handleKeyUp(keyCode, showRuntimeQuickMenu)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (customFullscreenView != null) {
            customFullscreenView = null
            runCatching { customViewCallback?.onCustomViewHidden() }
            customViewCallback = null
            return
        }
        if (showRuntimeQuickMenu) {
            showRuntimeQuickMenu = false
            return
        }
        runtimeInputController.handleShortBack()
    }
}
