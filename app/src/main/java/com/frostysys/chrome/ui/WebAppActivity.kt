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
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import com.frostysys.chrome.util.AdBlocker
import com.frostysys.chrome.util.FaviconLoader
import com.frostysys.chrome.util.VideoDownloadHelper
import kotlinx.coroutines.launch

/**
 * Standalone chromeless WebView window launched from "Install as Web App" or
 * "Separate WebView window" shortcuts.
 * Posts a compact top notification with "Open in Chrome on Steroids" and "Copy URL"
 * so users can seamlessly move to the full browser without reloading or losing state.
 */
class WebAppActivity : AppCompatActivity() {

    companion object {
        const val ACTION_OPEN_WEBAPP = "com.frostysys.chrome.ACTION_OPEN_WEBAPP"
        const val EXTRA_URL = "extra_webapp_url"
        const val EXTRA_TITLE = "extra_webapp_title"
        const val CHANNEL_ID = "cos_webapp_controls"
        const val NOTIF_ID = 9031
    }

    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var progressBar: ProgressBar
    private var currentUrl: String = ""
    private var currentTitle: String = ""
    @Volatile private var innerCanScrollUp = false
    private var pendingFileCallback: android.webkit.ValueCallback<Array<Uri>>? = null
    private var customFullscreenView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val cb = pendingFileCallback ?: return@registerForActivityResult
        pendingFileCallback = null
        if (res.resultCode != RESULT_OK || res.data == null) {
            cb.onReceiveValue(null)
            return@registerForActivityResult
        }
        val data = res.data
        val uris = when {
            data?.clipData != null -> {
                val clip = data.clipData
                if (clip != null) (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }.toTypedArray() else null
            }
            data?.data != null -> data.data?.let { arrayOf(it) }
            else -> null
        }
        cb.onReceiveValue(uris)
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

        webView = findViewById(R.id.webAppWebView)
        swipeRefresh = findViewById(R.id.webAppSwipeRefresh)
        progressBar = findViewById(R.id.webAppProgress)

        currentUrl = intent?.getStringExtra(EXTRA_URL)
            ?.takeIf { it.isNotBlank() }
            ?: intent?.dataString
            ?: "https://www.google.com"
        currentTitle = intent?.getStringExtra(EXTRA_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: FaviconLoader.displayHost(currentUrl)

        swipeRefresh.setColorSchemeColors(ContextCompat.getColor(this, R.color.chrome_accent))
        swipeRefresh.setDistanceToTriggerSync(UiAnimUtil.dp(this, 170))
        swipeRefresh.setSlingshotDistance(UiAnimUtil.dp(this, 110))
        swipeRefresh.isEnabled = ChromePrefs.isPullToRefreshEnabled(this)
        swipeRefresh.setOnChildScrollUpCallback { _, _ ->
            if (!ChromePrefs.isPullToRefreshEnabled(this)) return@setOnChildScrollUpCallback true
            webView.scrollY > 0 || webView.canScrollVertically(-1) || innerCanScrollUp
        }
        swipeRefresh.setOnRefreshListener {
            if (!ChromePrefs.isPullToRefreshEnabled(this)) {
                swipeRefresh.isRefreshing = false
                return@setOnRefreshListener
            }
            webView.reload()
        }

        com.frostysys.chrome.util.HardenedWebViewFactory.configure(
            webView = webView,
            ctx = this@WebAppActivity,
            isIncognito = false,
            allowJs = ChromePrefs.isJsEnabled(this@WebAppActivity),
            allowDomStorage = true,
            allowThirdPartyCookies = ChromePrefs.isThirdPartyCookiesEnabled(this@WebAppActivity)
        )

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val u = request?.url?.toString().orEmpty()
                val isMain = request?.isForMainFrame == true
                if (!isMain && ChromePrefs.isAdBlockEnabled(this@WebAppActivity) && AdBlocker.isAdOrTracker(u, false)) {
                    return AdBlocker.emptyResponseForUrl(u)
                }
                if (!isMain) {
                    val host = request?.url?.host.orEmpty()
                    if (host.isNotBlank() && com.frostysys.chrome.util.SecureDnsResolver.checkCachedAndWarmAsync(this@WebAppActivity, host)) {
                        return AdBlocker.emptyResponseForUrl(u)
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: android.webkit.WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    AdBlocker.stripYouTubeDot(request.url?.toString().orEmpty())?.let { clean ->
                        view?.post { view.loadUrl(clean) }
                    }
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: android.webkit.SslErrorHandler?,
                error: android.net.http.SslError?
            ) {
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
                if (!url.isNullOrBlank()) {
                    handleLiveUrl(view, url)
                }
            }

            override fun onReceivedHttpAuthRequest(
                view: WebView?,
                handler: android.webkit.HttpAuthHandler?,
                host: String?,
                realm: String?
            ) {
                com.frostysys.chrome.util.WebViewDialogHelper.showHttpAuth(
                    this@WebAppActivity, host.orEmpty(), realm.orEmpty()
                ) { user, pass ->
                    if (user != null && pass != null) handler?.proceed(user, pass) else handler?.cancel()
                }
            }

            override fun onSafeBrowsingHit(
                view: WebView?,
                request: WebResourceRequest?,
                threatType: Int,
                callback: android.webkit.SafeBrowsingResponse?
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    callback?.backToSafety(true)
                } else {
                    super.onSafeBrowsingHit(view, request, threatType, callback)
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase().orEmpty()
                if (scheme == "http" || scheme == "https") {
                    if (ChromePrefs.isAdBlockEnabled(this@WebAppActivity)) {
                        val ytDot = AdBlocker.maybeInjectYouTubeDot(uri.toString())
                        if (ytDot != null) {
                            view?.loadUrl(ytDot)
                            return true
                        }
                    }
                    return false
                }
                return com.frostysys.chrome.util.HardenedWebViewFactory.handleExternalScheme(this@WebAppActivity, uri)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                innerCanScrollUp = false
                if (!url.isNullOrBlank()) {
                    currentUrl = url
                    progressBar.visibility = View.VISIBLE
                    com.frostysys.chrome.util.ScrollGuard.inject(view)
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
                    com.frostysys.chrome.util.ScrollGuard.inject(view)
                    VideoDownloadHelper.injectPageObservers(view)
                    postWebAppNotification()
                }
            }
        }

        webView.addJavascriptInterface(object {
            @android.webkit.JavascriptInterface
            fun onUrlChanged(newUrl: String?) {
                if (!newUrl.isNullOrBlank()) {
                    runOnUiThread { handleLiveUrl(webView, newUrl) }
                }
            }

            @android.webkit.JavascriptInterface
            fun onVideoLongPressed(srcUrl: String?, pageUrl: String?, title: String?) {
                runOnUiThread {
                    val normPage = VideoDownloadHelper.normalizeYouTubeDotIfPresent(pageUrl.orEmpty().ifBlank { currentUrl })
                    val target = if (VideoDownloadHelper.isDirectVideoUrl(srcUrl.orEmpty()) && !VideoDownloadHelper.isPlatformVideoUrl(normPage)) {
                        srcUrl.orEmpty()
                    } else normPage
                    downloadWebAppVideo(target, title.orEmpty().ifBlank { currentTitle }, VideoDownloadHelper.isDirectVideoUrl(srcUrl.orEmpty()) && !VideoDownloadHelper.isPlatformVideoUrl(normPage))
                }
            }
        }, "CosPageBridge")
        webView.addJavascriptInterface(object {
            @android.webkit.JavascriptInterface
            fun setCanScrollUp(canScroll: Boolean) {
                innerCanScrollUp = canScroll
            }
        }, "CosScrollBridge")

        webView.webChromeClient = object : WebChromeClient() {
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
                com.frostysys.chrome.util.WebViewDialogHelper.showAlert(
                    this@WebAppActivity, FaviconLoader.displayHost(url.orEmpty()), message.orEmpty()
                ) { result?.confirm() }
                return true
            }

            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: android.webkit.JsResult?): Boolean {
                com.frostysys.chrome.util.WebViewDialogHelper.showConfirm(
                    this@WebAppActivity, FaviconLoader.displayHost(url.orEmpty()), message.orEmpty()
                ) { ok -> if (ok) result?.confirm() else result?.cancel() }
                return true
            }

            override fun onJsPrompt(
                view: WebView?, url: String?, message: String?, defaultValue: String?, result: android.webkit.JsPromptResult?
            ): Boolean {
                com.frostysys.chrome.util.WebViewDialogHelper.showPrompt(
                    this@WebAppActivity, FaviconLoader.displayHost(url.orEmpty()), message.orEmpty(), defaultValue.orEmpty()
                ) { value -> if (value != null) result?.confirm(value) else result?.cancel() }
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
                if (view == null) { callback?.onCustomViewHidden(); return }
                if (customFullscreenView != null) { callback?.onCustomViewHidden(); return }
                customFullscreenView = view
                customViewCallback = callback
                (window.decorView as? android.widget.FrameLayout)?.addView(
                    view,
                    android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }

            override fun onHideCustomView() {
                val v = customFullscreenView ?: return
                (window.decorView as? android.widget.FrameLayout)?.removeView(v)
                customFullscreenView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customFullscreenView != null) {
                    webView.webChromeClient?.onHideCustomView()
                    return
                }
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })

        val initialUrl = if (ChromePrefs.isAdBlockEnabled(this)) {
            AdBlocker.maybeInjectYouTubeDot(currentUrl) ?: currentUrl
        } else currentUrl
        webView.loadUrl(initialUrl)

        requestNotificationPermissionAndPost()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val url = intent.getStringExtra(EXTRA_URL) ?: intent.dataString ?: return
        if (url != currentUrl) {
            currentUrl = url
            val target = if (ChromePrefs.isAdBlockEnabled(this)) {
                AdBlocker.maybeInjectYouTubeDot(url) ?: url
            } else url
            webView.loadUrl(target)
        }
    }

    override fun onResume() {
        super.onResume()
        val ptrEnabled = ChromePrefs.isPullToRefreshEnabled(this)
        swipeRefresh.isEnabled = ptrEnabled
        if (!ptrEnabled) swipeRefresh.isRefreshing = false
        postWebAppNotification()
    }

    override fun onDestroy() {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIF_ID)
        }
        webView.destroy()
        super.onDestroy()
    }

    private fun handleLiveUrl(view: WebView?, newUrl: String) {
        val clean = newUrl.trim()
        if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) return
        if (clean != currentUrl) {
            currentUrl = clean
            postWebAppNotification()
            if (ChromePrefs.isAdBlockEnabled(this)) {
                AdBlocker.maybeInjectYouTubeDot(clean)?.let { ytDot ->
                    view?.loadUrl(ytDot)
                }
            }
        }
    }

    private fun downloadWebAppVideo(targetUrl: String, title: String, isDirect: Boolean) {
        fun queue(url: String, fileName: String, mime: String) {
            runCatching {
                val res = com.frostysys.chrome.download.DownloadEngine.startOrResume(
                    ctx = this,
                    url = url,
                    fileName = fileName,
                    mimeType = mime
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
        if (isDirect) {
            queue(targetUrl, safeName, "video/mp4")
        } else {
            Toast.makeText(this, "Resolving video stream…", Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                val res = VideoDownloadHelper.resolveWithCobalt(targetUrl, title, false)
                if (res.ok && res.downloadUrl.isNotBlank()) {
                    queue(res.downloadUrl, res.suggestedFileName, res.mimeType)
                } else {
                    Toast.makeText(this@WebAppActivity, res.errorMessage.ifBlank { "Unable to fetch video stream" }, Toast.LENGTH_LONG).show()
                }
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
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Web App Window Controls",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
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
        val openPending = PendingIntent.getActivity(this, 101, openInBrowserIntent, flags)

        val copyIntent = Intent(this, WebAppActionReceiver::class.java).apply {
            action = WebAppActionReceiver.ACTION_COPY_URL
            putExtra(WebAppActionReceiver.EXTRA_URL, currentUrl)
        }
        val copyPending = PendingIntent.getBroadcast(this, 102, copyIntent, flags)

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

        runCatching { nm.notify(NOTIF_ID, notif) }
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
