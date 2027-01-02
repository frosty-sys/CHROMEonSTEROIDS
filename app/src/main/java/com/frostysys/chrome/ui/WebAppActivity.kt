package com.frostysys.chrome.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.frostysys.R
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.engine.BrowserEngineManager
import com.frostysys.chrome.engine.GeckoTabCallbacks
import com.frostysys.chrome.engine.GeckoTabController
import com.frostysys.chrome.util.AdBlocker
import com.frostysys.chrome.util.FaviconLoader
import com.frostysys.chrome.util.HardenedWebViewFactory
import com.frostysys.chrome.util.ScrollGuard
import com.frostysys.chrome.util.SecureDnsResolver
import com.frostysys.chrome.util.VideoDownloadHelper
import com.frostysys.chrome.util.WebViewDialogHelper
import kotlinx.coroutines.launch

/**
 * Standalone chromeless Web App window launched from "Install as Web App" shortcuts.
 * Respects the user's selected browser engine (GeckoView vs Android WebView).
 * Uses unique `Intent.data` URIs so every Web App receives its own Android Recents card.
 */
class WebAppActivity : AppCompatActivity() {

    companion object {
        const val ACTION_OPEN_WEBAPP = "com.frostysys.chrome.ACTION_OPEN_WEBAPP"
        const val EXTRA_URL = "extra_webapp_url"
        const val EXTRA_TITLE = "extra_webapp_title"
        const val CHANNEL_ID = "cos_webapp_controls"
        const val NOTIF_ID = 9031
    }

    private lateinit var engineHost: FrameLayout
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var progressBar: ProgressBar
    private var webView: WebView? = null
    private var geckoTab: GeckoTabController? = null
    private var currentUrl: String = ""
    private var currentTitle: String = ""
    @Volatile private var innerCanScrollUp = false
    private var pendingFileCallback: android.webkit.ValueCallback<Array<Uri>>? = null
    private var pendingGeckoFileCallback: ((Array<Uri>?) -> Unit)? = null
    private var customFullscreenView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var notifId: Int = NOTIF_ID

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        val uris: Array<Uri>? = if (res.resultCode == RESULT_OK && data != null) {
            when {
                data.clipData != null -> {
                    val clip = data.clipData
                    if (clip != null) (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }.toTypedArray() else null
                }
                data.data != null -> data.data?.let { arrayOf(it) }
                else -> null
            }
        } else null
        pendingFileCallback?.let { cb ->
            pendingFileCallback = null
            cb.onReceiveValue(uris)
        }
        pendingGeckoFileCallback?.let { cb ->
            pendingGeckoFileCallback = null
            cb(uris)
        }
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) postWebAppNotification()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_webapp)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.webAppRoot))

        engineHost = findViewById(R.id.webAppEngineHost)
        swipeRefresh = findViewById(R.id.webAppSwipeRefresh)
        progressBar = findViewById(R.id.webAppProgress)

        currentUrl = intent?.getStringExtra(EXTRA_URL)
            ?.takeIf { it.isNotBlank() }
            ?: intent?.dataString?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?: "https://www.google.com"
        currentTitle = intent?.getStringExtra(EXTRA_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: FaviconLoader.displayHost(currentUrl)
        notifId = NOTIF_ID + (currentUrl.hashCode() and 0x0FFF)

        swipeRefresh.setColorSchemeColors(ContextCompat.getColor(this, R.color.chrome_accent))
        swipeRefresh.setDistanceToTriggerSync(UiAnimUtil.dp(this, 170))
        swipeRefresh.setSlingshotDistance(UiAnimUtil.dp(this, 110))
        swipeRefresh.isEnabled = ChromePrefs.isPullToRefreshEnabled(this)
        swipeRefresh.setOnChildScrollUpCallback { _, _ ->
            if (!ChromePrefs.isPullToRefreshEnabled(this)) return@setOnChildScrollUpCallback true
            val wv = webView
            if (wv != null) wv.scrollY > 0 || wv.canScrollVertically(-1) || innerCanScrollUp
            else innerCanScrollUp
        }
        swipeRefresh.setOnRefreshListener {
            if (!ChromePrefs.isPullToRefreshEnabled(this)) {
                swipeRefresh.isRefreshing = false
                return@setOnRefreshListener
            }
            geckoTab?.reload() ?: webView?.reload()
        }

        val initialUrl = if (ChromePrefs.isAdBlockEnabled(this)) {
            AdBlocker.maybeInjectYouTubeDot(currentUrl) ?: currentUrl
        } else currentUrl

        val wantGecko = BrowserEngineManager.isUsingGecko(this)
        if (wantGecko) {
            BrowserEngineManager.setCurrentActivity(this)
            val created = BrowserEngineManager.createGeckoTab(
                context = this,
                incognito = false,
                desktopMode = ChromePrefs.isDesktopSiteDefault(this),
                jsEnabled = ChromePrefs.isJsEnabled(this),
                trackingProtection = ChromePrefs.isAdBlockEnabled(this),
                callbacks = object : GeckoTabCallbacks {
                    override fun onLocationChanged(url: String) {
                        if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                            currentUrl = url
                            postWebAppNotification()
                        }
                    }

                    override fun onTitleChanged(title: String) {
                        if (title.isNotBlank()) {
                            currentTitle = title
                            postWebAppNotification()
                        }
                    }

                    override fun onProgressChanged(progress: Int) {
                        progressBar.progress = progress
                        progressBar.visibility = if (progress in 1..99) View.VISIBLE else View.GONE
                    }

                    override fun onPageStart(url: String) {
                        innerCanScrollUp = false
                        if (url.isNotBlank()) {
                            currentUrl = url
                            progressBar.visibility = View.VISIBLE
                            postWebAppNotification()
                        }
                    }

                    override fun onPageStop(success: Boolean) {
                        swipeRefresh.isRefreshing = false
                        progressBar.visibility = View.GONE
                        postWebAppNotification()
                    }

                    override fun onExternalDownload(url: String, contentDisposition: String?, mimeType: String?, contentLength: Long) {
                        val safeName = VideoDownloadHelper.sanitizeFileName(currentTitle, "bin")
                        runCatching {
                            com.frostysys.chrome.download.DownloadEngine.startOrResume(
                                ctx = this@WebAppActivity,
                                url = url,
                                fileName = safeName,
                                mimeType = mimeType.orEmpty().ifBlank { "application/octet-stream" }
                            )
                            Toast.makeText(this@WebAppActivity, "Downloading to Downloads/Chrome on Steroids", Toast.LENGTH_SHORT).show()
                        }
                    }

                    override fun onNewTabRequested(url: String) {
                        geckoTab?.loadUrl(url)
                    }

                    override fun onFileChooserRequested(
                        mimeTypes: List<String>,
                        allowMultiple: Boolean,
                        callback: (Array<Uri>?) -> Unit
                    ) {
                        pendingGeckoFileCallback?.invoke(null)
                        pendingGeckoFileCallback = callback
                        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = mimeTypes.firstOrNull().takeIf { !it.isNullOrBlank() } ?: "*/*"
                            if (allowMultiple) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        }
                        runCatching {
                            fileChooserLauncher.launch(Intent.createChooser(intent, "Choose file"))
                        }.onFailure {
                            pendingGeckoFileCallback = null
                            callback(null)
                        }
                    }
                }
            )
            if (created != null) {
                geckoTab = created
                engineHost.addView(
                    created.view,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )
                created.setActive(true)
                created.loadUrl(initialUrl)
            } else {
                setupWebViewEngine(initialUrl)
            }
        } else {
            setupWebViewEngine(initialUrl)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customFullscreenView != null) {
                    webView?.webChromeClient?.onHideCustomView()
                    return
                }
                val gt = geckoTab
                if (gt != null) {
                    if (gt.exitFullScreenIfActive()) return
                    if (gt.canGoBack) gt.goBack() else finish()
                    return
                }
                val wv = webView
                if (wv != null && wv.canGoBack()) wv.goBack() else finish()
            }
        })

        requestNotificationPermissionAndPost()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebViewEngine(initialUrl: String) {
        val wv = WebView(this)
        webView = wv
        engineHost.addView(
            wv,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        HardenedWebViewFactory.configure(
            webView = wv,
            ctx = this,
            isIncognito = false,
            allowJs = ChromePrefs.isJsEnabled(this),
            allowDomStorage = true,
            allowThirdPartyCookies = ChromePrefs.isThirdPartyCookiesEnabled(this)
        )
        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val u = request?.url?.toString().orEmpty()
                val isMain = request?.isForMainFrame == true
                if (!isMain && ChromePrefs.isAdBlockEnabled(this@WebAppActivity) && AdBlocker.isAdOrTracker(u, false)) {
                    return AdBlocker.emptyResponseForUrl(u)
                }
                if (!isMain) {
                    val host = request?.url?.host.orEmpty()
                    if (host.isNotBlank() && SecureDnsResolver.checkCachedAndWarmAsync(this@WebAppActivity, host)) {
                        return AdBlocker.emptyResponseForUrl(u)
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: android.webkit.WebResourceError?) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    AdBlocker.stripYouTubeDot(request.url?.toString().orEmpty())?.let { clean ->
                        view?.post { view.loadUrl(clean) }
                    }
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: android.webkit.SslErrorHandler?, error: android.net.http.SslError?) {
                val fallback = AdBlocker.stripYouTubeDot(error?.url.orEmpty())
                if (fallback != null) {
                    handler?.cancel()
                    view?.post { view.loadUrl(fallback) }
                } else {
                    super.onReceivedSslError(view, handler, error)
                }
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (!url.isNullOrBlank()) handleLiveUrl(view, url)
            }

            override fun onReceivedHttpAuthRequest(view: WebView?, handler: android.webkit.HttpAuthHandler?, host: String?, realm: String?) {
                WebViewDialogHelper.showHttpAuth(this@WebAppActivity, host.orEmpty(), realm.orEmpty()) { user, pass ->
                    if (user != null && pass != null) handler?.proceed(user, pass) else handler?.cancel()
                }
            }

            override fun onSafeBrowsingHit(view: WebView?, request: WebResourceRequest?, threatType: Int, callback: android.webkit.SafeBrowsingResponse?) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) callback?.backToSafety(true)
                else super.onSafeBrowsingHit(view, request, threatType, callback)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase().orEmpty()
                if (scheme == "http" || scheme == "https") {
                    if (ChromePrefs.isAdBlockEnabled(this@WebAppActivity)) {
                        AdBlocker.maybeInjectYouTubeDot(uri.toString())?.let { ytDot ->
                            view?.loadUrl(ytDot)
                            return true
                        }
                    }
                    return false
                }
                return HardenedWebViewFactory.handleExternalScheme(this@WebAppActivity, uri)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                innerCanScrollUp = false
                if (!url.isNullOrBlank()) {
                    currentUrl = url
                    progressBar.visibility = View.VISIBLE
                    ScrollGuard.inject(view)
                    postWebAppNotification()
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                swipeRefresh.isRefreshing = false
                progressBar.visibility = View.GONE
                if (!url.isNullOrBlank()) {
                    currentUrl = url
                    currentTitle = view?.title?.takeIf { it.isNotBlank() } ?: FaviconLoader.displayHost(url)
                    if (ChromePrefs.isAdBlockEnabled(this@WebAppActivity)) {
                        AdBlocker.injectCosmeticAndCookieDismiss(view)
                    }
                    ScrollGuard.inject(view)
                    VideoDownloadHelper.injectPageObservers(view)
                    postWebAppNotification()
                }
            }
        }

        wv.addJavascriptInterface(object {
            @android.webkit.JavascriptInterface
            fun onUrlChanged(newUrl: String?) {
                if (!newUrl.isNullOrBlank()) runOnUiThread { handleLiveUrl(wv, newUrl) }
            }

            @android.webkit.JavascriptInterface
            fun onVideoLongPressed(srcUrl: String?, pageUrl: String?, title: String?) {
                runOnUiThread {
                    val normPage = VideoDownloadHelper.normalizeYouTubeDotIfPresent(pageUrl.orEmpty().ifBlank { currentUrl })
                    val direct = VideoDownloadHelper.isDirectVideoUrl(srcUrl.orEmpty()) && !VideoDownloadHelper.isPlatformVideoUrl(normPage)
                    val target = if (direct) srcUrl.orEmpty() else normPage
                    downloadWebAppVideo(target, title.orEmpty().ifBlank { currentTitle }, direct)
                }
            }
        }, "CosPageBridge")
        wv.addJavascriptInterface(object {
            @android.webkit.JavascriptInterface
            fun setCanScrollUp(canScroll: Boolean) {
                innerCanScrollUp = canScroll
            }
        }, "CosScrollBridge")

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    currentTitle = title
                    postWebAppNotification()
                }
            }

            override fun onJsAlert(view: WebView?, url: String?, message: String?, result: android.webkit.JsResult?): Boolean {
                WebViewDialogHelper.showAlert(this@WebAppActivity, FaviconLoader.displayHost(url.orEmpty()), message.orEmpty()) {
                    result?.confirm()
                }
                return true
            }

            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: android.webkit.JsResult?): Boolean {
                WebViewDialogHelper.showConfirm(this@WebAppActivity, FaviconLoader.displayHost(url.orEmpty()), message.orEmpty()) { ok ->
                    if (ok) result?.confirm() else result?.cancel()
                }
                return true
            }

            override fun onJsPrompt(view: WebView?, url: String?, message: String?, defaultValue: String?, result: android.webkit.JsPromptResult?): Boolean {
                WebViewDialogHelper.showPrompt(this@WebAppActivity, FaviconLoader.displayHost(url.orEmpty()), message.orEmpty(), defaultValue.orEmpty()) { value ->
                    if (value != null) result?.confirm(value) else result?.cancel()
                }
                return true
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: android.webkit.ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                val cb = filePathCallback ?: return false
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = cb
                val allowMultiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    if (allowMultiple) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                return runCatching {
                    fileChooserLauncher.launch(Intent.createChooser(intent, "Choose file"))
                    true
                }.getOrElse {
                    pendingFileCallback = null
                    false
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null || customFullscreenView != null) { callback?.onCustomViewHidden(); return }
                customFullscreenView = view
                customViewCallback = callback
                (window.decorView as? FrameLayout)?.addView(
                    view,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )
            }

            override fun onHideCustomView() {
                val v = customFullscreenView ?: return
                (window.decorView as? FrameLayout)?.removeView(v)
                customFullscreenView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }
        }
        wv.loadUrl(initialUrl)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val url = intent.getStringExtra(EXTRA_URL) ?: intent.dataString ?: return
        if (url != currentUrl) {
            currentUrl = url
            val target = if (ChromePrefs.isAdBlockEnabled(this)) {
                AdBlocker.maybeInjectYouTubeDot(url) ?: url
            } else url
            geckoTab?.loadUrl(target) ?: webView?.loadUrl(target)
        }
    }

    override fun onResume() {
        super.onResume()
        geckoTab?.let {
            BrowserEngineManager.setCurrentActivity(this)
            it.setActive(true)
        }
        webView?.onResume()
        val ptrEnabled = ChromePrefs.isPullToRefreshEnabled(this)
        swipeRefresh.isEnabled = ptrEnabled
        if (!ptrEnabled) swipeRefresh.isRefreshing = false
        postWebAppNotification()
    }

    override fun onPause() {
        geckoTab?.setActive(false)
        webView?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(notifId)
        }
        geckoTab?.destroy()
        geckoTab = null
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    private fun handleLiveUrl(view: WebView?, newUrl: String) {
        val clean = newUrl.trim()
        if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) return
        if (clean != currentUrl) {
            currentUrl = clean
            postWebAppNotification()
            if (ChromePrefs.isAdBlockEnabled(this)) {
                AdBlocker.maybeInjectYouTubeDot(clean)?.let { ytDot -> view?.loadUrl(ytDot) }
            }
        }
    }

    private fun downloadWebAppVideo(targetUrl: String, title: String, isDirect: Boolean) {
        fun queue(url: String, fileName: String, mime: String) {
            runCatching {
                val res = com.frostysys.chrome.download.DownloadEngine.startOrResume(
                    ctx = this, url = url, fileName = fileName, mimeType = mime
                )
                val msg = when {
                    res.resumedFromDifferentLink -> "Resuming $fileName from new link…"
                    res.resumedFromExisting -> "Resuming $fileName…"
                    else -> "Downloading $fileName to Downloads/Chrome on Steroids"
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this, "Download failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
        val safeName = VideoDownloadHelper.sanitizeFileName(title, "mp4")
        if (isDirect) queue(targetUrl, safeName, "video/mp4")
        else {
            Toast.makeText(this, "Resolving video stream…", Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                val res = VideoDownloadHelper.resolveWithCobalt(targetUrl, title, false)
                if (res.ok && res.downloadUrl.isNotBlank()) queue(res.downloadUrl, res.suggestedFileName, res.mimeType)
                else Toast.makeText(this@WebAppActivity, res.errorMessage.ifBlank { "Unable to fetch video stream" }, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun requestNotificationPermissionAndPost() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        postWebAppNotification()
    }

    private fun postWebAppNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Web App Window Controls", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Quickly switch web app windows to Chrome on Steroids or copy the URL."
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

        val openInBrowserIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(currentUrl)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val openPending = PendingIntent.getActivity(this, notifId, openInBrowserIntent, flags)

        val copyIntent = Intent(this, WebAppActionReceiver::class.java).apply {
            action = WebAppActionReceiver.ACTION_COPY_URL
            putExtra(WebAppActionReceiver.EXTRA_URL, currentUrl)
        }
        val copyPending = PendingIntent.getBroadcast(this, notifId + 1, copyIntent, flags)

        val host = FaviconLoader.displayHost(currentUrl)
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_globe)
            .setContentTitle(currentTitle.ifBlank { host })
            .setContentText(host)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_new_window, "Open in Chrome on Steroids", openPending)
            .addAction(R.drawable.ic_share, "Copy URL", copyPending)
            .build()

        runCatching { nm.notify(notifId, notif) }
    }
}

class WebAppActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_COPY_URL = "com.frostysys.chrome.ACTION_WEBAPP_COPY_URL"
        const val EXTRA_URL = "extra_copy_url"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_COPY_URL) {
            val url = intent.getStringExtra(EXTRA_URL).orEmpty()
            if (url.isNotBlank()) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("URL", url))
                Toast.makeText(context, "URL copied", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
