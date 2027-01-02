package com.frostysys.chrome.engine

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.frostysys.BuildConfig
import com.frostysys.R
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.ui.SteroidsExpressiveDialog
import com.frostysys.chrome.ui.UiAnimUtil
import com.frostysys.chrome.util.AdBlocker
import com.frostysys.chrome.util.FirefoxThemeHelper
import com.frostysys.chrome.util.FirefoxThemePalette
import com.frostysys.chrome.util.HardenedWebViewFactory
import com.frostysys.chrome.util.SitePermissionCatalog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import org.mozilla.geckoview.WebResponse
import java.io.File
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Real Mozilla GeckoView implementation, compiled exclusively in the `gecko` flavor
 * and only instantiated on Android 8.0+ (API 26+) via `BrowserEngineManager`.
 *
 * Includes:
 * - Native Firefox WebExtension & theme installation, listing, enable/disable, uninstall, popups, options
 * - Built-in `cos_agent` WebExtension bridging the AI agent + `addons.mozilla.org` rebranding & install flow
 */
class GeckoEngineImpl : GeckoEngineBridge {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val extensionsById = ConcurrentHashMap<String, WebExtension>()
    private val browserActionsById = ConcurrentHashMap<String, WebExtension.Action>()
    private val pendingAgentCallbacks = ConcurrentHashMap<String, (Boolean, String, String) -> Unit>()

    @Volatile
    private var agentPort: WebExtension.Port? = null

    @Volatile
    private var agentExtReady = false

    @Volatile
    private var hostActivityRef: WeakReference<Activity>? = null

    @Volatile
    private var amoInstallHandler: ((String, String, String) -> Unit)? = null

    @Volatile
    private var openNewTabHandler: ((String) -> Unit)? = null

    @Volatile
    private var themeChangedListener: ((FirefoxThemePalette?) -> Unit)? = null

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var automationRecordListener: ((String, String, Boolean) -> Unit)? = null

    @Volatile
    private var lastFeatureConfig: JSONObject? = null

    @Volatile
    private var delegatesConfigured = false

    companion object {
        private const val BUILTIN_AGENT_ID = "cos-agent@frostysys.local"
        private const val BUILTIN_AGENT_URI = "resource://android/assets/extensions/cos_agent/"
        private const val AGENT_PORT_NAME = "cosAgent"

        @Volatile
        private var runtimeInstance: GeckoRuntime? = null

        fun getOrCreateRuntime(context: Context): GeckoRuntime {
            runtimeInstance?.let { return it }
            synchronized(this) {
                runtimeInstance?.let { return it }
                val appCtx = context.applicationContext
                val settings = GeckoRuntimeSettings.Builder()
                    .javaScriptEnabled(true)
                    .automaticFontSizeAdjustment(true)
                    .extensionsWebAPIEnabled(true)
                    .extensionsProcessEnabled(true)
                    .preferredColorScheme(resolvePreferredColorScheme(appCtx))
                    .remoteDebuggingEnabled(false)
                    .consoleOutput(false)
                    .aboutConfigEnabled(false)
                    .build()
                val runtime = GeckoRuntime.create(appCtx, settings)
                runtimeInstance = runtime
                return runtime
            }
        }

        private fun resolvePreferredColorScheme(context: Context): Int = when (ChromePrefs.getThemeMode(context)) {
            ChromePrefs.THEME_DARK -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
            ChromePrefs.THEME_LIGHT -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            else -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
        }
    }

    private fun ensureRuntimeReady(context: Context): GeckoRuntime {
        appContextRef = context.applicationContext
        val runtime = getOrCreateRuntime(context)
        runCatching {
            runtime.settings.preferredColorScheme = resolvePreferredColorScheme(context)
        }
        if (!delegatesConfigured) {
            synchronized(this) {
                if (!delegatesConfigured) {
                    delegatesConfigured = true
                    configureWebExtensions(runtime)
                }
            }
        }
        return runtime
    }

    private fun configureWebExtensions(runtime: GeckoRuntime) {
        val controller = runtime.webExtensionController

        controller.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                val act = hostActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
                val name = extension.metaData.name ?: extension.id
                val allPerms = (permissions.toList() + origins.toList()).distinct()
                val isTheme = isThemeExtension(extension)
                if (act == null || (isTheme && allPerms.isEmpty())) {
                    return GeckoResult.fromValue(
                        WebExtension.PermissionPromptResponse(true, true, false)
                    )
                }
                val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                mainHandler.post {
                    val permText = if (allPerms.isEmpty()) {
                        "No special permissions required."
                    } else {
                        allPerms.take(10).joinToString("\n") { "• $it" }
                    }
                    SteroidsExpressiveDialog.showConfirm(
                        context = act,
                        title = if (isTheme) "Apply $name?" else "Add $name?",
                        message = "Install natively in GeckoView.",
                        badge = if (isTheme) "THEME" else "EXTENSION",
                        iconRes = R.drawable.ic_add,
                        metaPrimary = if (allPerms.isEmpty()) "No special permissions required" else "${allPerms.size} permission(s) requested",
                        metaSecondary = permText,
                        positiveLabel = if (isTheme) "Apply" else "Add",
                        negativeLabel = "Cancel"
                    ) { ok ->
                        result.complete(WebExtension.PermissionPromptResponse(ok, ok, false))
                    }
                }
                return result
            }

            override fun onUpdatePrompt(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>
            ): GeckoResult<AllowOrDeny> {
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onOptionalPrompt(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>
            ): GeckoResult<AllowOrDeny> {
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
        }

        controller.setAddonManagerDelegate(object : WebExtensionController.AddonManagerDelegate {
            override fun onInstalled(extension: WebExtension) {
                if (extension.isBuiltIn || extension.id == BUILTIN_AGENT_ID) return
                registerExtensionDelegates(extension)
                if (isThemeExtension(extension) && extension.metaData.enabled) {
                    appContextRef?.let { ctx -> applyThemeAsync(ctx, extension, null) }
                }
            }

            override fun onReady(extension: WebExtension) {
                if (extension.isBuiltIn || extension.id == BUILTIN_AGENT_ID) return
                registerExtensionDelegates(extension)
                if (isThemeExtension(extension) && extension.metaData.enabled) {
                    appContextRef?.let { ctx ->
                        if (FirefoxThemeHelper.getActivePalette(ctx)?.extensionId != extension.id) {
                            applyThemeAsync(ctx, extension, null)
                        }
                    }
                }
            }

            override fun onUninstalled(extension: WebExtension) {
                extensionsById.remove(extension.id)
                browserActionsById.remove(extension.id)
                appContextRef?.let { ctx ->
                    val current = FirefoxThemeHelper.getActivePalette(ctx)
                    if (current?.extensionId == extension.id) {
                        FirefoxThemeHelper.clearActiveTheme(ctx, extension.id)
                        mainHandler.post { themeChangedListener?.invoke(null) }
                    }
                }
            }
        })

        // Register built-in Chrome on Steroids agent + AMO rebranding extension
        ensureBuiltInAgent(runtime)

        // Attach delegates to any previously installed user extensions on startup
        controller.list().accept(
            { list ->
                list?.forEach { ext ->
                    if (!ext.isBuiltIn && ext.id != BUILTIN_AGENT_ID) {
                        registerExtensionDelegates(ext)
                    }
                }
            },
            { _ -> }
        )
    }

    @Volatile
    private var ensuringAgentExt = false

    private fun ensureBuiltInAgent(runtime: GeckoRuntime) {
        if (agentExtReady && agentPort != null) return
        if (ensuringAgentExt) return
        ensuringAgentExt = true
        val controller = runtime.webExtensionController
        controller.ensureBuiltIn(BUILTIN_AGENT_URI, BUILTIN_AGENT_ID).accept(
            { ext ->
                ensuringAgentExt = false
                if (ext != null) {
                    agentExtReady = true
                    ext.setMessageDelegate(agentMessageDelegate, AGENT_PORT_NAME)
                }
            },
            { _ ->
                // Best-effort retry via installBuiltIn if ensureBuiltIn failed
                controller.installBuiltIn(BUILTIN_AGENT_URI).accept(
                    { ext ->
                        ensuringAgentExt = false
                        if (ext != null) {
                            agentExtReady = true
                            ext.setMessageDelegate(agentMessageDelegate, AGENT_PORT_NAME)
                        }
                    },
                    { _ ->
                        ensuringAgentExt = false
                        agentExtReady = false
                    }
                )
            }
        )
    }

    private val agentMessageDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            agentPort = port
            // Immediately push active ChromePrefs feature config to cos_agent on connect
            appContextRef?.let { ctx ->
                val cfg = lastFeatureConfig ?: JSONObject()
                    .put("adBlock", ChromePrefs.isAdBlockEnabled(ctx))
                    .put("youtubeAdBlock", ChromePrefs.isAdBlockEnabled(ctx))
                    .put("sponsorBlock", ChromePrefs.isAdBlockEnabled(ctx))
                    .put("darkMode", ChromePrefs.isDarkWebsitesEnabled(ctx))
                runCatching { port.postMessage(JSONObject().put("cmd", "update_feature_config").put("config", cfg)) }
            }
            port.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, port: WebExtension.Port) {
                    val json = when (message) {
                        is JSONObject -> message
                        is String -> runCatching { JSONObject(message) }.getOrNull()
                        else -> runCatching { JSONObject(message.toString()) }.getOrNull()
                    } ?: return

                    when (json.optString("type")) {
                        "response" -> {
                            val reqId = json.optString("reqId")
                            val cb = pendingAgentCallbacks.remove(reqId) ?: return
                            val ok = json.optBoolean("ok", false)
                            val result = json.optString("result", "")
                            val label = json.optString("label", "")
                            mainHandler.post { cb(ok, result, label) }
                        }
                        "amo_install" -> {
                            val directUrl = json.optString("url", "")
                            val pageUrl = json.optString("pageUrl", "")
                            val title = json.optString("title", "")
                            mainHandler.post {
                                amoInstallHandler?.invoke(directUrl, pageUrl, title)
                            }
                        }
                        "automation_recorded" -> {
                            val selector = json.optString("selector", "")
                            val label = json.optString("label", "")
                            val isInput = json.optBoolean("isInput", false)
                            if (selector.isNotBlank()) {
                                mainHandler.post {
                                    automationRecordListener?.invoke(selector, label, isInput)
                                }
                            }
                        }
                    }
                }

                override fun onDisconnect(port: WebExtension.Port) {
                    if (agentPort === port) {
                        agentPort = null
                    }
                }
            })
        }
    }

    private fun registerExtensionDelegates(ext: WebExtension) {
        extensionsById[ext.id] = ext
        ext.setActionDelegate(object : WebExtension.ActionDelegate {
            override fun onBrowserAction(
                extension: WebExtension,
                session: GeckoSession?,
                action: WebExtension.Action
            ) {
                browserActionsById[extension.id] = action
            }

            override fun onPageAction(
                extension: WebExtension,
                session: GeckoSession?,
                action: WebExtension.Action
            ) {
                if (!browserActionsById.containsKey(extension.id)) {
                    browserActionsById[extension.id] = action
                }
            }

            override fun onTogglePopup(
                extension: WebExtension,
                action: WebExtension.Action
            ): GeckoResult<GeckoSession>? = showPopupSessionDialog(extension, action)

            override fun onOpenPopup(
                extension: WebExtension,
                action: WebExtension.Action
            ): GeckoResult<GeckoSession>? = showPopupSessionDialog(extension, action)
        })

        ext.tabDelegate = object : WebExtension.TabDelegate {
            override fun onNewTab(
                source: WebExtension,
                createDetails: WebExtension.CreateTabDetails
            ): GeckoResult<GeckoSession>? {
                val url = createDetails.url.orEmpty()
                if (url.isNotBlank()) {
                    mainHandler.post { openNewTabHandler?.invoke(url) }
                }
                return null
            }

            override fun onOpenOptionsPage(source: WebExtension) {
                val optUrl = source.metaData.optionsPageUrl.orEmpty()
                if (optUrl.isNotBlank()) {
                    mainHandler.post { openNewTabHandler?.invoke(optUrl) }
                }
            }
        }
    }

    private fun showPopupSessionDialog(
        extension: WebExtension,
        action: WebExtension.Action
    ): GeckoResult<GeckoSession>? {
        val act = hostActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed } ?: return null
        val runtime = runtimeInstance ?: return null
        val popupResult = GeckoResult<GeckoSession>()
        mainHandler.post {
            val popupSession = GeckoSession()
            popupSession.open(runtime)

            val sheet = BottomSheetDialog(act, R.style.Theme_ChromeOnSteroids_BottomSheet)
            val root = LinearLayout(act).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_steroids_sheet)
                val hp = UiAnimUtil.dp(act, 14)
                setPadding(hp, UiAnimUtil.dp(act, 8), hp, UiAnimUtil.dp(act, 14))
            }

            // Dedicated drag handle area so only dragging the handle dismisses the sheet
            val handleArea = FrameLayout(act).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    UiAnimUtil.dp(act, 24)
                )
            }
            handleArea.addView(View(act).apply {
                setBackgroundResource(R.drawable.bg_pill_white)
                alpha = 0.35f
                layoutParams = FrameLayout.LayoutParams(
                    UiAnimUtil.dp(act, 40),
                    UiAnimUtil.dp(act, 4)
                ).apply {
                    gravity = Gravity.CENTER
                }
            })
            var handleDownY = 0f
            handleArea.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        handleDownY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (event.rawY - handleDownY > UiAnimUtil.dp(act, 64)) {
                            sheet.dismiss()
                        }
                        true
                    }
                    else -> true
                }
            }
            root.addView(handleArea)

            val headerRow = LinearLayout(act).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = UiAnimUtil.dp(act, 6)
                }
            }
            headerRow.addView(TextView(act).apply {
                text = action.title?.takeIf { it.isNotBlank() } ?: (extension.metaData.name ?: extension.id)
                textSize = 16f
                paint.isFakeBoldText = true
                setTextColor(Color.WHITE)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = UiAnimUtil.dp(act, 4)
                }
            })
            headerRow.addView(ImageButton(act).apply {
                setImageResource(R.drawable.ic_close)
                setColorFilter(Color.WHITE)
                background = null
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                contentDescription = "Close extension popup"
                val pad = UiAnimUtil.dp(act, 12)
                setPadding(pad, pad, pad, pad)
                layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(act, 48), UiAnimUtil.dp(act, 48))
                setOnClickListener { sheet.dismiss() }
            })
            root.addView(headerRow)

            val popupHeight = (act.resources.displayMetrics.heightPixels * 0.72f)
                .toInt()
                .coerceIn(UiAnimUtil.dp(act, 380), UiAnimUtil.dp(act, 620))

            val frame = FrameLayout(act).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    popupHeight
                )
            }
            val geckoView = GeckoView(act).apply {
                isNestedScrollingEnabled = false
                setOnTouchListener { v, _ ->
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    false
                }
                setSession(popupSession)
            }
            frame.addView(
                geckoView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            root.addView(frame)

            sheet.setContentView(root)
            sheet.behavior.isDraggable = false
            sheet.behavior.isHideable = true
            sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
            sheet.behavior.skipCollapsed = true
            sheet.setOnDismissListener {
                runCatching { geckoView.releaseSession() }
                runCatching { popupSession.close() }
            }
            popupSession.contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onCloseRequest(session: GeckoSession) {
                    mainHandler.post { if (sheet.isShowing) sheet.dismiss() }
                }
            }
            sheet.show()
            popupResult.complete(popupSession)
        }
        return popupResult
    }

    private fun isThemeExtension(ext: WebExtension): Boolean {
        val md = ext.metaData
        val url = md.amoListingUrl.orEmpty().lowercase()
        val hasAction = browserActionsById.containsKey(ext.id)
        val noPerms = md.requiredPermissions.isEmpty() && md.requiredOrigins.isEmpty()
        return url.contains("theme") || (noPerms && !hasAction && md.optionsPageUrl.isNullOrBlank())
    }

    override fun versionLabel(): String = BuildConfig.GECKOVIEW_VERSION

    override fun createPersistentView(context: Context): View {
        ensureRuntimeReady(context)
        return GeckoView(context)
    }

    override fun createTab(
        context: Context,
        incognito: Boolean,
        desktopMode: Boolean,
        jsEnabled: Boolean,
        trackingProtection: Boolean,
        callbacks: GeckoTabCallbacks
    ): GeckoTabController {
        val runtime = ensureRuntimeReady(context)
        return GeckoTabControllerImpl(
            context = context,
            runtime = runtime,
            incognito = incognito,
            desktopMode = desktopMode,
            jsEnabled = jsEnabled,
            trackingProtection = trackingProtection,
            callbacks = callbacks,
            mainHandler = mainHandler,
            activityProvider = { hostActivityRef?.get() }
        )
    }

    override fun attachTabToView(persistentView: View, tab: GeckoTabController) {
        val gv = persistentView as? GeckoView ?: return
        val impl = tab as? GeckoTabControllerImpl ?: return
        impl.bindTo(gv)
    }

    override fun detachSessionFromView(persistentView: View) {
        val gv = persistentView as? GeckoView ?: return
        runCatching {
            val prev = gv.releaseSession()
            prev?.setActive(false)
        }
    }

    override fun installExtension(
        context: Context,
        uri: String,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        val runtime = runCatching { ensureRuntimeReady(context) }.getOrElse { err ->
            mainHandler.post { onResult(false, err.message ?: "GeckoRuntime init failed") }
            return
        }
        runtime.webExtensionController.install(uri).accept(
            { ext ->
                if (ext != null) {
                    registerExtensionDelegates(ext)
                    runtime.webExtensionController.enable(ext, WebExtensionController.EnableSource.USER)
                    if (isThemeExtension(ext)) {
                        applyThemeAsync(context.applicationContext, ext, uri)
                    }
                }
                mainHandler.post {
                    val name = ext?.metaData?.name ?: "Add-on"
                    onResult(true, "Installed $name natively in GeckoView")
                }
            },
            { err ->
                val msg = when (err) {
                    is WebExtension.InstallException -> formatInstallError(err)
                    else -> err?.message ?: "Extension install rejected by GeckoView"
                }
                mainHandler.post { onResult(false, msg) }
            }
        )
    }

    private fun formatInstallError(err: WebExtension.InstallException): String = when (err.code) {
        WebExtension.InstallException.ErrorCodes.ERROR_USER_CANCELED -> "Installation cancelled."
        WebExtension.InstallException.ErrorCodes.ERROR_NETWORK_FAILURE -> "Network error while downloading add-on."
        WebExtension.InstallException.ErrorCodes.ERROR_CORRUPT_FILE -> "Add-on package is corrupted."
        WebExtension.InstallException.ErrorCodes.ERROR_SIGNEDSTATE_REQUIRED -> "Mozilla-signed .xpi required for GeckoView."
        WebExtension.InstallException.ErrorCodes.ERROR_INCOMPATIBLE -> "This add-on is incompatible with this GeckoView version."
        WebExtension.InstallException.ErrorCodes.ERROR_BLOCKLISTED -> "This add-on is blocklisted by Mozilla."
        else -> err.message ?: "Install failed (code ${err.code})"
    }

    override fun listExtensions(
        context: Context,
        onResult: (List<NativeGeckoExtension>) -> Unit
    ) {
        val runtime = runCatching { ensureRuntimeReady(context) }.getOrElse {
            mainHandler.post { onResult(emptyList()) }
            return
        }
        runtime.webExtensionController.list().accept(
            { list ->
                val userExts = list.orEmpty().filter { !it.isBuiltIn && it.id != BUILTIN_AGENT_ID }
                if (userExts.isEmpty()) {
                    mainHandler.post { onResult(emptyList()) }
                    return@accept
                }
                userExts.forEach { registerExtensionDelegates(it) }
                val remaining = AtomicInteger(userExts.size)
                val out = ConcurrentHashMap<String, NativeGeckoExtension>()
                val finishOne = {
                    if (remaining.decrementAndGet() == 0) {
                        val sorted = userExts.mapNotNull { out[it.id] }
                        mainHandler.post { onResult(sorted) }
                    }
                }
                userExts.forEach { ext ->
                    val md = ext.metaData
                    val buildItem: (Bitmap?) -> NativeGeckoExtension = { bmp ->
                        NativeGeckoExtension(
                            id = ext.id,
                            name = md.name?.takeIf { it.isNotBlank() } ?: ext.id,
                            version = md.version?.takeIf { it.isNotBlank() } ?: "1.0",
                            description = md.description.orEmpty(),
                            enabled = md.enabled,
                            isTheme = isThemeExtension(ext),
                            hasPopup = browserActionsById.containsKey(ext.id),
                            hasOptions = !md.optionsPageUrl.isNullOrBlank(),
                            amoListingUrl = md.amoListingUrl.orEmpty(),
                            icon = bmp,
                            permissions = (md.requiredPermissions.toList() + md.requiredOrigins.toList()).distinct()
                        )
                    }
                    val iconImg = md.icon
                    if (iconImg != null) {
                        iconImg.getBitmap(96).accept(
                            { bmp ->
                                out[ext.id] = buildItem(bmp)
                                finishOne()
                            },
                            { _ ->
                                out[ext.id] = buildItem(null)
                                finishOne()
                            }
                        )
                    } else {
                        out[ext.id] = buildItem(null)
                        finishOne()
                    }
                }
            },
            { _ -> mainHandler.post { onResult(emptyList()) } }
        )
    }

    override fun setExtensionEnabled(
        context: Context,
        extId: String,
        enabled: Boolean,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        val runtime = runCatching { ensureRuntimeReady(context) }.getOrElse { err ->
            mainHandler.post { onResult(false, err.message ?: "GeckoRuntime unavailable") }
            return
        }
        val controller = runtime.webExtensionController
        val runAction: (WebExtension) -> Unit = { ext ->
            val res = if (enabled) {
                controller.enable(ext, WebExtensionController.EnableSource.USER)
            } else {
                controller.disable(ext, WebExtensionController.EnableSource.USER)
            }
            res.accept(
                { updated ->
                    if (updated != null) {
                        registerExtensionDelegates(updated)
                        if (isThemeExtension(updated)) {
                            if (enabled) {
                                applyThemeAsync(context.applicationContext, updated, null)
                            } else {
                                FirefoxThemeHelper.clearActiveTheme(context.applicationContext, updated.id)
                                mainHandler.post { themeChangedListener?.invoke(null) }
                            }
                        }
                    } else if (!enabled) {
                        val current = FirefoxThemeHelper.getActivePalette(context.applicationContext)
                        if (current?.extensionId == extId) {
                            FirefoxThemeHelper.clearActiveTheme(context.applicationContext, extId)
                            mainHandler.post { themeChangedListener?.invoke(null) }
                        }
                    }
                    mainHandler.post { onResult(true, if (enabled) "Enabled" else "Disabled") }
                },
                { err ->
                    mainHandler.post { onResult(false, err?.message ?: "Failed to update state") }
                }
            )
        }
        val cached = extensionsById[extId]
        if (cached != null) {
            runAction(cached)
        } else {
            controller.list().accept(
                { list ->
                    val found = list?.firstOrNull { it.id == extId }
                    if (found != null) runAction(found)
                    else mainHandler.post { onResult(false, "Extension not found") }
                },
                { err -> mainHandler.post { onResult(false, err?.message ?: "Lookup failed") } }
            )
        }
    }

    override fun uninstallExtension(
        context: Context,
        extId: String,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        val runtime = runCatching { ensureRuntimeReady(context) }.getOrElse { err ->
            mainHandler.post { onResult(false, err.message ?: "GeckoRuntime unavailable") }
            return
        }
        val controller = runtime.webExtensionController
        val runUninstall: (WebExtension) -> Unit = { ext ->
            controller.uninstall(ext).accept(
                {
                    extensionsById.remove(extId)
                    browserActionsById.remove(extId)
                    val current = FirefoxThemeHelper.getActivePalette(context.applicationContext)
                    if (current?.extensionId == extId) {
                        FirefoxThemeHelper.clearActiveTheme(context.applicationContext, extId)
                        mainHandler.post { themeChangedListener?.invoke(null) }
                    }
                    mainHandler.post { onResult(true, "Removed") }
                },
                { err ->
                    mainHandler.post { onResult(false, err?.message ?: "Uninstall failed") }
                }
            )
        }
        val cached = extensionsById[extId]
        if (cached != null) {
            runUninstall(cached)
        } else {
            controller.list().accept(
                { list ->
                    val found = list?.firstOrNull { it.id == extId }
                    if (found != null) runUninstall(found)
                    else mainHandler.post { onResult(false, "Extension not found") }
                },
                { err -> mainHandler.post { onResult(false, err?.message ?: "Lookup failed") } }
            )
        }
    }

    override fun openExtensionPopup(
        activity: Activity,
        extId: String,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        setCurrentActivity(activity)
        val action = browserActionsById[extId]
        if (action != null) {
            mainHandler.post {
                runCatching {
                    action.click()
                    onResult(true, "Opened popup")
                }.onFailure { err ->
                    onResult(false, err.message ?: "Could not open popup")
                }
            }
            return
        }
        val ext = extensionsById[extId]
        val optUrl = ext?.metaData?.optionsPageUrl.orEmpty()
        if (optUrl.isNotBlank()) {
            mainHandler.post {
                openNewTabHandler?.invoke(optUrl)
                onResult(true, "Opened options page")
            }
        } else {
            mainHandler.post {
                onResult(false, "This add-on runs automatically without a popup.")
            }
        }
    }

    override fun openExtensionOptions(
        activity: Activity,
        extId: String,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        setCurrentActivity(activity)
        val optUrl = extensionsById[extId]?.metaData?.optionsPageUrl.orEmpty()
        if (optUrl.isNotBlank()) {
            mainHandler.post {
                openNewTabHandler?.invoke(optUrl)
                onResult(true, "Opened options page")
            }
        } else {
            mainHandler.post { onResult(false, "No options page available.") }
        }
    }

    override fun sendAgentCommand(
        context: Context,
        payload: JSONObject,
        onResult: (ok: Boolean, result: String, label: String) -> Unit
    ) {
        val runtime = runCatching { ensureRuntimeReady(context) }.getOrNull()
        if (runtime != null && agentPort == null) {
            ensureBuiltInAgent(runtime)
        }
        sendAgentCommandWithRetry(runtime, payload, attemptsLeft = 8, onResult = onResult)
    }

    private fun sendAgentCommandWithRetry(
        runtime: GeckoRuntime?,
        payload: JSONObject,
        attemptsLeft: Int,
        onResult: (ok: Boolean, result: String, label: String) -> Unit
    ) {
        val port = agentPort
        if (port == null) {
            if (attemptsLeft <= 0) {
                mainHandler.post { onResult(false, "", "") }
                return
            }
            if (runtime != null && !agentExtReady) {
                ensureBuiltInAgent(runtime)
            }
            mainHandler.postDelayed({
                sendAgentCommandWithRetry(runtime, payload, attemptsLeft - 1, onResult)
            }, 200L)
            return
        }
        val reqId = UUID.randomUUID().toString()
        payload.put("reqId", reqId)
        pendingAgentCallbacks[reqId] = onResult
        // Timeout safety so AI agent loops never hang if a page has no content script (e.g. about:blank)
        mainHandler.postDelayed({
            val timedOut = pendingAgentCallbacks.remove(reqId) ?: return@postDelayed
            timedOut(false, "", "")
        }, 4_000L)
        runCatching {
            port.postMessage(payload)
        }.onFailure {
            pendingAgentCallbacks.remove(reqId)
            if (agentPort === port) {
                agentPort = null
            }
            if (attemptsLeft > 0) {
                if (runtime != null) ensureBuiltInAgent(runtime)
                mainHandler.postDelayed({
                    sendAgentCommandWithRetry(runtime, payload, attemptsLeft - 1, onResult)
                }, 200L)
            } else {
                mainHandler.post { onResult(false, "", "") }
            }
        }
    }

    override fun pushFeatureConfig(context: Context, config: JSONObject) {
        lastFeatureConfig = config
        val payload = JSONObject().put("cmd", "update_feature_config").put("config", config)
        sendAgentCommand(context, payload) { _, _, _ -> }
    }

    override fun registerDynamicContentScript(context: Context, spec: JSONObject) {
        val payload = JSONObject().put("cmd", "register_dynamic_content_script").put("spec", spec)
        sendAgentCommand(context, payload) { _, _, _ -> }
    }

    override fun setAutomationRecordListener(listener: ((selector: String, label: String, isInput: Boolean) -> Unit)?) {
        automationRecordListener = listener
    }

    override fun notifyAmoInstallResult(ok: Boolean, message: String) {
        val port = agentPort ?: return
        val msg = JSONObject().apply {
            put("cmd", "amo_install_result")
            put("ok", ok)
            put("message", message)
        }
        runCatching { port.postMessage(msg) }
    }

    override fun setHostHandlers(
        onAmoInstallRequest: ((xpiOrDirectUrl: String, pageUrl: String, title: String) -> Unit)?,
        onOpenNewTab: ((url: String) -> Unit)?
    ) {
        amoInstallHandler = onAmoInstallRequest
        openNewTabHandler = onOpenNewTab
    }

    override fun setCurrentActivity(activity: Activity?) {
        hostActivityRef = if (activity != null) WeakReference(activity) else null
    }

    override fun setThemeChangedListener(listener: ((FirefoxThemePalette?) -> Unit)?) {
        themeChangedListener = listener
    }

    private fun applyThemeAsync(context: Context, ext: WebExtension, sourceUri: String?) {
        val extId = ext.id
        val extName = ext.metaData.name?.takeIf { it.isNotBlank() } ?: extId
        val amoUrl = ext.metaData.amoListingUrl.orEmpty()
        Thread {
            var palette: FirefoxThemePalette? = null
            if (!sourceUri.isNullOrBlank()) {
                val tmp = File.createTempFile("cos_xpi_", ".xpi", context.cacheDir)
                try {
                    val downloaded = when {
                        sourceUri.startsWith("https://") || sourceUri.startsWith("http://") -> {
                            val conn = (URL(sourceUri).openConnection() as HttpURLConnection).apply {
                                connectTimeout = 10000
                                readTimeout = 12000
                                instanceFollowRedirects = true
                            }
                            if (conn.responseCode in 200..299) {
                                conn.inputStream.use { input ->
                                    tmp.outputStream().use { out -> input.copyTo(out) }
                                }
                                conn.disconnect()
                                true
                            } else {
                                conn.disconnect()
                                false
                            }
                        }
                        sourceUri.startsWith("file://") -> {
                            val f = File(android.net.Uri.parse(sourceUri).path.orEmpty())
                            if (f.exists()) {
                                f.copyTo(tmp, overwrite = true)
                                true
                            } else false
                        }
                        sourceUri.startsWith("content://") -> {
                            context.contentResolver.openInputStream(android.net.Uri.parse(sourceUri))?.use { input ->
                                tmp.outputStream().use { out -> input.copyTo(out) }
                                true
                            } ?: false
                        }
                        else -> false
                    }
                    if (downloaded) {
                        palette = FirefoxThemeHelper.extractAndSaveThemeFromXpi(context, tmp, extId, extName)
                    }
                } catch (_: Throwable) {
                } finally {
                    tmp.delete()
                }
            }
            if (palette == null) {
                palette = FirefoxThemeHelper.extractThemeFromAmoListing(context, extId, extName)
            }
            if (palette == null && amoUrl.contains("/addon/")) {
                val slug = amoUrl.substringAfter("/addon/").substringBefore("/").substringBefore("?").trim()
                if (slug.isNotEmpty() && slug != extId) {
                    palette = FirefoxThemeHelper.extractThemeFromAmoListing(context, slug, extName)
                }
            }
            if (palette != null) {
                val finalPalette = palette
                mainHandler.post { themeChangedListener?.invoke(finalPalette) }
            }
        }.start()
    }

    override fun shutdown() {
        pendingAgentCallbacks.clear()
        agentPort = null
        delegatesConfigured = false
        runCatching {
            runtimeInstance?.shutdown()
            runtimeInstance = null
        }
    }
}

private class GeckoTabControllerImpl(
    private val context: Context,
    private val runtime: GeckoRuntime,
    incognito: Boolean,
    desktopMode: Boolean,
    jsEnabled: Boolean,
    trackingProtection: Boolean,
    private val callbacks: GeckoTabCallbacks,
    private val mainHandler: Handler,
    private val activityProvider: () -> Activity?
) : GeckoTabController {

    private var boundViewRef: WeakReference<GeckoView>? = null
    private val fallbackDummyView: View by lazy { View(context) }
    private val sessionSettings = GeckoSessionSettings.Builder()
        .usePrivateMode(incognito)
        .useTrackingProtection(trackingProtection)
        .userAgentMode(
            if (desktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        )
        .allowJavascript(jsEnabled)
        .build()

    private val session = GeckoSession(sessionSettings)
    private var lastFindQuery: String = ""
    private var lastKnownUrl: String = ""
    private var crashTimestamps = mutableListOf<Long>()

    override var currentUrl: String = ""
    override var currentTitle: String = ""
    override var canGoBack: Boolean = false
        private set
    override var canGoForward: Boolean = false
        private set
    override var securitySummary: GeckoSecuritySummary? = null
        private set
    override var isFullScreen: Boolean = false
        private set

    override val view: View
        get() = boundViewRef?.get() ?: fallbackDummyView

    fun bindTo(geckoView: GeckoView) {
        boundViewRef = WeakReference(geckoView)
        val doAttach = {
            if (!session.isOpen) {
                runCatching { session.open(runtime) }
            }
            val current = geckoView.session
            if (current !== session) {
                runCatching {
                    val prev = geckoView.releaseSession()
                    prev?.setActive(false)
                }
                runCatching { geckoView.setSession(session) }
            }
            runCatching { session.setActive(true) }
            runCatching { runtime.webExtensionController.setTabActive(session, true) }
        }
        if (geckoView.isAttachedToWindow) {
            doAttach()
        } else {
            geckoView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.removeOnAttachStateChangeListener(this)
                    if (boundViewRef?.get() === geckoView) doAttach()
                }
                override fun onViewDetachedFromWindow(v: View) {}
            })
        }
    }

    private fun handleSessionCrashOrKill() {
        val now = System.currentTimeMillis()
        crashTimestamps.removeAll { now - it > 10_000L }
        val shouldAutoReload = crashTimestamps.size < 2
        if (shouldAutoReload) {
            crashTimestamps.add(now)
            runCatching {
                if (!session.isOpen) session.open(runtime)
                boundViewRef?.get()?.let { gv ->
                    if (gv.isAttachedToWindow) {
                        runCatching { gv.releaseSession() }
                        gv.setSession(session)
                    }
                }
                session.setActive(true)
                runtime.webExtensionController.setTabActive(session, true)
                val target = lastKnownUrl.ifBlank { currentUrl }
                if (target.isNotBlank() && !target.startsWith("about:blank")) {
                    session.loadUri(target)
                }
            }
        }
        val target = lastKnownUrl.ifBlank { currentUrl }
        mainHandler.post { callbacks.onSessionCrashed(target, shouldAutoReload) }
    }

    init {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val safeUrl = url.orEmpty()
                if (safeUrl.isNotBlank()) {
                    currentUrl = safeUrl
                    if (!safeUrl.startsWith("about:blank")) lastKnownUrl = safeUrl
                    mainHandler.post { callbacks.onLocationChanged(safeUrl) }
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                this@GeckoTabControllerImpl.canGoBack = canGoBack
                mainHandler.post { callbacks.onCanGoBackChanged(canGoBack) }
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                this@GeckoTabControllerImpl.canGoForward = canGoForward
                mainHandler.post { callbacks.onCanGoForwardChanged(canGoForward) }
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession>? {
                if (uri.isNotBlank()) {
                    mainHandler.post { callbacks.onNewTabRequested(uri) }
                }
                return null
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val uriStr = request.uri.trim()
                if (uriStr.isBlank()) return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                val parsed = runCatching { android.net.Uri.parse(uriStr) }.getOrNull()
                val scheme = parsed?.scheme?.lowercase().orEmpty()
                val isInternal = scheme == "about" || scheme == "blob" || scheme == "data" || scheme == "resource" || scheme == "moz-extension"
                if (!isInternal && scheme != "http" && scheme != "https") {
                    val act = activityProvider() ?: (context as? Activity)
                    if (act != null && parsed != null) {
                        mainHandler.post { HardenedWebViewFactory.handleExternalScheme(act, parsed) }
                    }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                // Main-frame AdBlock / malware domain check
                if (scheme == "http" || scheme == "https") {
                    if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_CURRENT &&
                        ChromePrefs.isAdBlockEnabled(context) &&
                        AdBlocker.isAdOrTracker(uriStr, isMainFrame = true)
                    ) {
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    // Enforce HTTPS-First upgrade on main-frame HTTP navigations (excluding localhost/LAN)
                    if (scheme == "http" && ChromePrefs.isHttpsFirstEnabled(context) && !request.isRedirect) {
                        val upgraded = HardenedWebViewFactory.maybeUpgradeToHttps(uriStr, true)
                        if (upgraded != uriStr) {
                            mainHandler.post { session.loadUri(upgraded) }
                            return GeckoResult.fromValue(AllowOrDeny.DENY)
                        }
                    }
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onProgressChange(session: GeckoSession, progress: Int) {
                mainHandler.post { callbacks.onProgressChanged(progress) }
            }

            override fun onPageStart(session: GeckoSession, url: String) {
                if (url.isNotBlank()) {
                    currentUrl = url
                    if (!url.startsWith("about:blank")) lastKnownUrl = url
                }
                mainHandler.post { callbacks.onPageStart(url) }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                mainHandler.post { callbacks.onPageStop(success) }
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                val cert = securityInfo.certificate
                val summary = GeckoSecuritySummary(
                    isSecure = securityInfo.isSecure,
                    host = securityInfo.host.orEmpty(),
                    issuer = cert?.issuerX500Principal?.name.orEmpty(),
                    subject = cert?.subjectX500Principal?.name.orEmpty(),
                    securityMode = when (securityInfo.securityMode) {
                        GeckoSession.ProgressDelegate.SecurityInformation.SECURITY_MODE_IDENTIFIED -> "Verified HTTPS"
                        GeckoSession.ProgressDelegate.SecurityInformation.SECURITY_MODE_VERIFIED -> "EV Verified HTTPS"
                        else -> if (securityInfo.isSecure) "Secure (HTTPS)" else "Not secure (HTTP)"
                    }
                )
                securitySummary = summary
                mainHandler.post { callbacks.onSecurityChanged(summary) }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                val safeTitle = title.orEmpty()
                if (safeTitle.isNotBlank()) {
                    currentTitle = safeTitle
                    mainHandler.post { callbacks.onTitleChanged(safeTitle) }
                }
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                isFullScreen = fullScreen
                mainHandler.post { callbacks.onFullScreenChanged(fullScreen) }
            }

            override fun onCrash(session: GeckoSession) {
                handleSessionCrashOrKill()
            }

            override fun onKill(session: GeckoSession) {
                handleSessionCrashOrKill()
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val uri = response.uri
                if (uri.isBlank()) return
                val disp = response.headers["Content-Disposition"]
                    ?: response.headers["content-disposition"]
                val mime = response.headers["Content-Type"]
                    ?: response.headers["content-type"]
                val len = (response.headers["Content-Length"]
                    ?: response.headers["content-length"])?.toLongOrNull() ?: 0L
                mainHandler.post {
                    callbacks.onExternalDownload(uri, disp, mime, len)
                }
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                val list = permissions?.toList().orEmpty()
                if (list.isEmpty()) {
                    callback.grant()
                    return
                }
                mainHandler.post {
                    callbacks.onRequestAndroidPermissions(list) { granted ->
                        if (granted) callback.grant() else callback.reject()
                    }
                }
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                val origin = perm.uri.ifBlank { currentUrl }
                val key = when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "location"
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "notifications"
                    GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> "on_device_site_data"
                    GeckoSession.PermissionDelegate.PERMISSION_XR -> "vr"
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE -> "media_autoplay"
                    GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> "protected_content"
                    else -> null
                } ?: return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)

                if (key == "protected_content") {
                    val allowed = ChromePrefs.isContentSettingEnabled(context, key, true)
                    return GeckoResult.fromValue(
                        if (allowed) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                        else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                    )
                }

                val explicit = ChromePrefs.getSitePermission(context, origin, key)
                if (explicit != null) {
                    return GeckoResult.fromValue(
                        if (explicit) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                        else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                    )
                }

                val globalMode = ChromePrefs.getGlobalSitePermissionMode(context, key)
                if (globalMode == SitePermissionCatalog.MODE_ALLOW) {
                    return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                }
                if (globalMode == SitePermissionCatalog.MODE_BLOCK) {
                    return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                }

                val result = GeckoResult<Int>()
                mainHandler.post {
                    callbacks.onPromptSitePermission(origin, key) { granted ->
                        result.complete(
                            if (granted) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                            else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                        )
                    }
                }
                return result
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val origin = uri.ifBlank { currentUrl }
                val wantsVideo = !video.isNullOrEmpty()
                val wantsAudio = !audio.isNullOrEmpty()

                val decide = { allowVideo: Boolean, allowAudio: Boolean ->
                    val chosenVideo = if (allowVideo) video?.firstOrNull() else null
                    val chosenAudio = if (allowAudio) audio?.firstOrNull() else null
                    if (chosenVideo == null && chosenAudio == null) {
                        callback.reject()
                    } else {
                        callback.grant(chosenVideo, chosenAudio)
                    }
                }

                val videoAllowed = if (!wantsVideo) false else {
                    ChromePrefs.getSitePermission(context, origin, "camera")
                        ?: when (ChromePrefs.getGlobalSitePermissionMode(context, "camera")) {
                            SitePermissionCatalog.MODE_ALLOW -> true
                            SitePermissionCatalog.MODE_BLOCK -> false
                            else -> null
                        }
                }
                val audioAllowed = if (!wantsAudio) false else {
                    ChromePrefs.getSitePermission(context, origin, "microphone")
                        ?: when (ChromePrefs.getGlobalSitePermissionMode(context, "microphone")) {
                            SitePermissionCatalog.MODE_ALLOW -> true
                            SitePermissionCatalog.MODE_BLOCK -> false
                            else -> null
                        }
                }

                if ((!wantsVideo || videoAllowed != null) && (!wantsAudio || audioAllowed != null)) {
                    val vOk = wantsVideo && videoAllowed == true
                    val aOk = wantsAudio && audioAllowed == true
                    val neededAndroid = buildList {
                        if (vOk) addAll(SitePermissionCatalog.androidPermissionsFor("camera"))
                        if (aOk) addAll(SitePermissionCatalog.androidPermissionsFor("microphone"))
                    }.distinct()
                    if (neededAndroid.isEmpty()) {
                        decide(vOk, aOk)
                    } else {
                        mainHandler.post {
                            callbacks.onRequestAndroidPermissions(neededAndroid) { granted ->
                                if (granted) decide(vOk, aOk) else callback.reject()
                            }
                        }
                    }
                    return
                }

                val promptKey = if (wantsVideo && videoAllowed == null) "camera" else "microphone"
                mainHandler.post {
                    callbacks.onPromptSitePermission(origin, promptKey) { granted ->
                        if (!granted) {
                            callback.reject()
                            return@onPromptSitePermission
                        }
                        val vOk = wantsVideo && (videoAllowed != false)
                        val aOk = wantsAudio && (audioAllowed != false)
                        val neededAndroid = buildList {
                            if (vOk) addAll(SitePermissionCatalog.androidPermissionsFor("camera"))
                            if (aOk) addAll(SitePermissionCatalog.androidPermissionsFor("microphone"))
                        }.distinct()
                        if (neededAndroid.isEmpty()) {
                            decide(vOk, aOk)
                        } else {
                            callbacks.onRequestAndroidPermissions(neededAndroid) { ok ->
                                if (ok) decide(vOk, aOk) else callback.reject()
                            }
                        }
                    }
                }
            }
        }

        // Defer setSession() until persistent GeckoView is attached to a Window (fixes black screen!)
        if (!session.isOpen) {
            session.open(runtime)
        }
        session.promptDelegate = object : GeckoSession.PromptDelegate {
            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AlertPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                mainHandler.post {
                    com.frostysys.chrome.util.WebViewDialogHelper.showAlert(
                        context,
                        prompt.title.orEmpty(),
                        prompt.message.orEmpty()
                    ) {
                        result.complete(prompt.dismiss())
                    }
                }
                return result
            }

            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ButtonPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                mainHandler.post {
                    com.frostysys.chrome.util.WebViewDialogHelper.showConfirm(
                        context,
                        prompt.title.orEmpty(),
                        prompt.message.orEmpty()
                    ) { ok ->
                        val type = if (ok) {
                            GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE
                        } else {
                            GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE
                        }
                        result.complete(prompt.confirm(type))
                    }
                }
                return result
            }

            override fun onTextPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.TextPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                mainHandler.post {
                    com.frostysys.chrome.util.WebViewDialogHelper.showPrompt(
                        context,
                        prompt.title.orEmpty(),
                        prompt.message.orEmpty(),
                        prompt.defaultValue.orEmpty()
                    ) { text ->
                        result.complete(if (text != null) prompt.confirm(text) else prompt.dismiss())
                    }
                }
                return result
            }

            override fun onAuthPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AuthPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                mainHandler.post {
                    com.frostysys.chrome.util.WebViewDialogHelper.showHttpAuth(
                        context,
                        prompt.authOptions.uri.orEmpty().ifBlank { currentUrl },
                        prompt.message.orEmpty()
                    ) { user, pass ->
                        if (user != null && pass != null) {
                            result.complete(prompt.confirm(user, pass))
                        } else {
                            result.complete(prompt.dismiss())
                        }
                    }
                }
                return result
            }

            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                val mimeTypes = prompt.mimeTypes?.toList().orEmpty().filter { it.isNotBlank() }
                val allowMultiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
                mainHandler.post {
                    callbacks.onFileChooserRequested(mimeTypes, allowMultiple) { uris ->
                        if (uris.isNullOrEmpty()) {
                            result.complete(prompt.dismiss())
                        } else {
                            try {
                                val resp = if (allowMultiple && uris.size > 1) {
                                    prompt.confirm(context, uris)
                                } else {
                                    prompt.confirm(context, uris.first())
                                }
                                result.complete(resp)
                            } catch (_: Throwable) {
                                result.complete(prompt.dismiss())
                            }
                        }
                    }
                }
                return result
            }
        }

        runtime.webExtensionController.setTabActive(session, true)
    }

    override fun loadUrl(url: String) {
        currentUrl = url
        if (!url.startsWith("about:blank")) lastKnownUrl = url
        if (!session.isOpen) runCatching { session.open(runtime) }
        session.loadUri(url)
    }

    override fun reload() {
        if (!session.isOpen) runCatching { session.open(runtime) }
        session.reload()
    }

    override fun stopLoading() {
        session.stop()
    }

    override fun goBack() {
        if (canGoBack) session.goBack()
    }

    override fun goForward() {
        if (canGoForward) session.goForward()
    }

    override fun setActive(active: Boolean) {
        runCatching { session.setActive(active) }
        runCatching { runtime.webExtensionController.setTabActive(session, active) }
    }

    override fun setDesktopMode(enabled: Boolean) {
        session.settings.userAgentMode = if (enabled) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
    }

    override fun setJavascriptEnabled(enabled: Boolean) {
        session.settings.allowJavascript = enabled
    }

    override fun setTrackingProtection(enabled: Boolean) {
        session.settings.useTrackingProtection = enabled
    }

    override fun printPage() {
        runCatching { session.printPageContent() }
    }

    override fun exitFullScreenIfActive(): Boolean {
        if (!isFullScreen) return false
        isFullScreen = false
        runCatching { session.exitFullScreen() }
        return true
    }

    override fun attachToPersistentView() {
        boundViewRef?.get()?.let { bindTo(it) }
    }

    override fun findAll(query: String, onResult: ((current: Int, total: Int) -> Unit)?) {
        lastFindQuery = query
        if (query.isBlank()) {
            clearFind()
            onResult?.invoke(0, 0)
            return
        }
        session.finder.find(query, GeckoSession.FINDER_FIND_FORWARD).accept { res ->
            if (res != null && onResult != null) {
                mainHandler.post { onResult(res.current, res.total) }
            }
        }
    }

    override fun findNext(forward: Boolean, onResult: ((current: Int, total: Int) -> Unit)?) {
        val flags = if (forward) GeckoSession.FINDER_FIND_FORWARD else GeckoSession.FINDER_FIND_BACKWARDS
        session.finder.find(lastFindQuery.ifBlank { null }, flags).accept { res ->
            if (res != null && onResult != null) {
                mainHandler.post { onResult(res.current, res.total) }
            }
        }
    }

    override fun clearFind() {
        lastFindQuery = ""
        session.finder.clear()
    }

    override fun destroy() {
        runCatching { session.setActive(false) }
        runCatching { runtime.webExtensionController.setTabActive(session, false) }
        boundViewRef?.get()?.let { gv ->
            if (gv.session === session) {
                runCatching { gv.releaseSession() }
            }
        }
        boundViewRef = null
        runCatching { session.close() }
    }
}
