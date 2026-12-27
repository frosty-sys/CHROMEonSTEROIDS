package com.frostysys.chrome.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import com.frostysys.BuildConfig
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse

/**
 * Real Mozilla GeckoView implementation, compiled exclusively in the `gecko` flavor
 * and only instantiated on Android 8.0+ (API 26+) via `BrowserEngineManager`.
 */
class GeckoEngineImpl : GeckoEngineBridge {

    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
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
                    .remoteDebuggingEnabled(false)
                    .consoleOutput(false)
                    .aboutConfigEnabled(false)
                    .build()
                val runtime = GeckoRuntime.create(appCtx, settings)
                runtimeInstance = runtime
                return runtime
            }
        }
    }

    override fun versionLabel(): String = BuildConfig.GECKOVIEW_VERSION

    override fun createTab(
        context: Context,
        incognito: Boolean,
        desktopMode: Boolean,
        jsEnabled: Boolean,
        trackingProtection: Boolean,
        callbacks: GeckoTabCallbacks
    ): GeckoTabController {
        val runtime = getOrCreateRuntime(context)
        return GeckoTabControllerImpl(
            context = context,
            runtime = runtime,
            incognito = incognito,
            desktopMode = desktopMode,
            jsEnabled = jsEnabled,
            trackingProtection = trackingProtection,
            callbacks = callbacks,
            mainHandler = mainHandler
        )
    }

    override fun installExtension(
        context: Context,
        uri: String,
        onResult: (ok: Boolean, message: String) -> Unit
    ) {
        val runtime = runCatching { getOrCreateRuntime(context) }.getOrElse { err ->
            mainHandler.post { onResult(false, err.message ?: "GeckoRuntime init failed") }
            return
        }
        runtime.webExtensionController.install(uri).accept(
            { ext ->
                mainHandler.post {
                    val name = ext?.metaData?.name ?: "WebExtension"
                    onResult(true, "Installed $name in GeckoView")
                }
            },
            { err ->
                mainHandler.post {
                    onResult(false, err?.message ?: "Extension install rejected by GeckoView")
                }
            }
        )
    }

    override fun shutdown() {
        runCatching {
            runtimeInstance?.shutdown()
            runtimeInstance = null
        }
    }
}

private class GeckoTabControllerImpl(
    context: Context,
    runtime: GeckoRuntime,
    incognito: Boolean,
    desktopMode: Boolean,
    jsEnabled: Boolean,
    trackingProtection: Boolean,
    private val callbacks: GeckoTabCallbacks,
    private val mainHandler: Handler
) : GeckoTabController {

    private val geckoView = GeckoView(context)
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

    override var currentUrl: String = ""
    override var currentTitle: String = ""
    override var canGoBack: Boolean = false
        private set
    override var canGoForward: Boolean = false
        private set

    override val view: View
        get() = geckoView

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
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onProgressChange(session: GeckoSession, progress: Int) {
                mainHandler.post { callbacks.onProgressChanged(progress) }
            }

            override fun onPageStart(session: GeckoSession, url: String) {
                if (url.isNotBlank()) currentUrl = url
                mainHandler.post { callbacks.onPageStart(url) }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                mainHandler.post { callbacks.onPageStop(success) }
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

        session.open(runtime)
        geckoView.setSession(session)
    }

    override fun loadUrl(url: String) {
        currentUrl = url
        session.loadUri(url)
    }

    override fun reload() {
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
        runCatching { geckoView.releaseSession() }
        runCatching { session.close() }
    }
}
