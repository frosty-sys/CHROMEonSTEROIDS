package com.frostysys.ui.tv

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.text.method.LinkMovementMethod
import android.text.util.Linkify
import android.widget.ScrollView
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.AnimationUtils
import android.view.inputmethod.EditorInfo
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.MainActivity
import com.frostysys.R
import com.frostysys.RnaAdbToolsActivity
import com.frostysys.RnaAiActivity
import com.frostysys.RnaApplication
import com.frostysys.RnaFileExplorerActivity
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.WebContainerActivity
import com.frostysys.data.TvAppCustomEntity
import com.frostysys.data.model.RnaApp
import com.frostysys.ui.MainViewModel
import com.frostysys.util.RealWatchNextProgram
import com.frostysys.util.TvWatchNextHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.frostysys.BuildConfig
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 100% Pure Native Android View Ultra Lite Launcher.
 * Completely bypasses Jetpack Compose (no ComposeView, no Recomposer, no MaterialTheme).
 *
 * Design principles for old / low-RAM Android TVs:
 * - Zero animations, transitions, ripples, shadows, blurs, or alpha fades by default.
 * - Optional custom XML animations toggle inside Ultra Lite Control Panel (OFF by default).
 * - Flat solid-color backgrounds with single-level view hierarchies for minimal overdraw.
 * - RecyclerView with setHasFixedSize(true), itemAnimator = null, and recycled ViewHolders.
 * - Lazy, downsampled RGB_565-capable icon loading via [UltraIconLoader].
 */
class UltraLiteLauncherActivity : Activity() {

    private val bgColor = Color.parseColor("#0A0E17")
    private val surfaceColor = Color.parseColor("#131823")
    private val accentColor = Color.parseColor("#BAC3FF")
    private val textPrimary = Color.parseColor("#F2F4FC")
    private val textMuted = Color.parseColor("#9AA3B5")

    private lateinit var prefs: SharedPreferences
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var rootView: LinearLayout
    private lateinit var contentHost: FrameLayout
    private lateinit var tabHome: TextView
    private lateinit var tabApps: TextView
    private lateinit var tabBrowser: TextView
    private lateinit var btnSearch: TextView
    private lateinit var btnControls: TextView
    private lateinit var clockText: TextView

    // Active tab: 0 = Home, 1 = Apps, 2 = Browser
    private var activeTab = 0

    // Cached view containers so switching tabs is instant with zero relayout churn
    private var homeContainer: LinearLayout? = null
    private var appsRecycler: RecyclerView? = null
    private var browserContainer: LinearLayout? = null
    private var ultraWebView: WebView? = null
    private var browserUrlInput: EditText? = null
    private var browserAdBlockBtn: TextView? = null

    private var favoritesAdapter: UltraAppAdapter? = null
    private var recentsAdapter: UltraAppAdapter? = null
    private var allAppsAdapter: UltraAppAdapter? = null
    private var continueAdapter: UltraProgramAdapter? = null
    private var smartAdapter: UltraAppAdapter? = null

    private var allApps: List<UltraAppItem> = emptyList()
    private var favoriteApps: List<UltraAppItem> = emptyList()
    private var recentApps: List<UltraAppItem> = emptyList()
    private var continuePrograms: List<RealWatchNextProgram> = emptyList()
    private var smartApps: List<UltraAppItem> = emptyList()
    private var customMap: Map<String, TvAppCustomEntity> = emptyMap()
    private var recentTimestamps: Map<String, Long> = emptyMap()
    private val sharedRowPool = RecyclerView.RecycledViewPool().apply {
        setMaxRecycledViews(0, 18)
    }
    private var tileWidthPx = 0
    private var tileHeightPx = 0
    private var iconTargetW = 0
    private var iconTargetH = 0
    private var updateCheckRunning = false
    private var updateDialog: AlertDialog? = null
    private var fullChangelogDialog: AlertDialog? = null
    private var updateNetCallbackRegistered = false
    private var updateConnectivityManager: ConnectivityManager? = null
    private val updateNetCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            mainHandler.post { scheduleUltraUpdateCheck() }
        }
    }

    private val clockFormat = SimpleDateFormat("h:mm", Locale.getDefault())
    private val clockTickRunnable = object : Runnable {
        override fun run() {
            clockText.text = clockFormat.format(Date())
            val msToNextMin = 60_000L - (System.currentTimeMillis() % 60_000L)
            mainHandler.postDelayed(this, msToNextMin.coerceAtLeast(1_000L))
        }
    }

    private data class UltraAppItem(
        val key: String,
        val packageName: String,
        val title: String,
        val isRnaApp: Boolean,
        val rnaApp: RnaApp? = null,
        val isFavorite: Boolean = false,
        val favoriteOrder: Int = 100,
        val allAppsOrder: Int = 100,
        val lastUsedMs: Long = 0L
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvPerformanceMode.syncFromPrefs(this)
        prefs = getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        if (!TvPerformanceMode.isUltraXmlAnimationsEnabled) {
            window.setWindowAnimations(0)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setBackgroundDrawable(ColorDrawable(bgColor))

        val dm = resources.displayMetrics
        tileWidthPx = (160 * dm.density).toInt()
        tileHeightPx = (112 * dm.density).toInt()
        iconTargetW = (136 * dm.density).toInt()
        iconTargetH = (68 * dm.density).toInt()

        setContentView(R.layout.activity_ultra_lite)
        bindTopBar()
        loadRecentTimestamps()
        handleIncomingIntent(intent)
        switchTab(activeTab, initial = true)
        loadAppsAsync()
        registerUltraUpdateNetworkCallback()
        scheduleUltraUpdateCheck()
    }

    override fun onResume() {
        super.onResume()
        TvPerformanceMode.syncFromPrefs(this)
        // If user turned Ultra Mode OFF elsewhere, return to standard Compose launcher cleanly
        if (!TvPerformanceMode.isUltraMode) {
            routeBackToComposeLauncher()
            return
        }
        mainHandler.removeCallbacks(clockTickRunnable)
        clockTickRunnable.run()
        ultraWebView?.onResume()
        if (TvWatchNextHelper.isContinueWatchingEnabled(this)) {
            loadContinueWatchingAsync()
        }
        scheduleUltraUpdateCheck()
    }

    override fun onPause() {
        mainHandler.removeCallbacks(clockTickRunnable)
        ultraWebView?.onPause()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        UltraIconLoader.clear()
        sharedRowPool.clear()
    }

    override fun onDestroy() {
        unregisterUltraUpdateNetworkCallback()
        runCatching { fullChangelogDialog?.dismiss() }
        runCatching { updateDialog?.dismiss() }
        fullChangelogDialog = null
        updateDialog = null
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
        destroyBrowserWebView()
        sharedRowPool.clear()
        super.onDestroy()
    }

    private fun registerUltraUpdateNetworkCallback() {
        if (BuildConfig.IS_FDROID || updateNetCallbackRegistered) return
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            updateConnectivityManager = cm
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, updateNetCallback)
            updateNetCallbackRegistered = true
        }
    }

    private fun unregisterUltraUpdateNetworkCallback() {
        if (!updateNetCallbackRegistered) return
        runCatching { updateConnectivityManager?.unregisterNetworkCallback(updateNetCallback) }
        updateNetCallbackRegistered = false
        updateConnectivityManager = null
    }

    private fun scheduleUltraUpdateCheck() {
        if (BuildConfig.IS_FDROID || updateCheckRunning) return
        if (!RnaUpdateManager.isUpdateRemindersEnabled(this)) return
        if (updateDialog?.isShowing == true || fullChangelogDialog?.isShowing == true) return
        updateCheckRunning = true
        scope.launch {
            try {
                val backoff = longArrayOf(1_500L, 5_000L, 12_000L, 25_000L)
                for (waitMs in backoff) {
                    delay(waitMs)
                    if (isFinishing || isDestroyed) break
                    if (!RnaUpdateManager.isUpdateRemindersEnabled(this@UltraLiteLauncherActivity)) break
                    val latest = RnaUpdateManager.fetchLatestUpdateInfo(this@UltraLiteLauncherActivity)
                    if (latest != null) {
                        if (updateDialog?.isShowing != true &&
                            fullChangelogDialog?.isShowing != true &&
                            RnaUpdateManager.shouldShowUpdateReminder(this@UltraLiteLauncherActivity, latest)
                        ) {
                            showUltraUpdateReminderDialog(latest)
                        } else if (updateDialog?.isShowing != true && fullChangelogDialog?.isShowing != true) {
                            val pluginUpdate = RnaUpdateManager.checkPluginUpdateIfInstalled(this@UltraLiteLauncherActivity)
                            if (pluginUpdate != null && !isFinishing && !isDestroyed) {
                                AlertDialog.Builder(this@UltraLiteLauncherActivity, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                                    .setTitle("RNA Plugin Update Available")
                                    .setMessage("Installed v${pluginUpdate.installedVersion} → Latest v${pluginUpdate.remoteVersion}")
                                    .setPositiveButton("Update Plugin") { _, _ ->
                                        scope.launch {
                                            RnaUpdateManager.downloadAndInstallPluginApk(
                                                context = this@UltraLiteLauncherActivity,
                                                preferredUrl = pluginUpdate.apkDownloadUrl,
                                                preferredAssetName = pluginUpdate.apkAssetName,
                                                expectedSha256Hint = pluginUpdate.expectedSha256,
                                                checksumsUrlHint = pluginUpdate.checksumsUrl,
                                                onStatus = { msg ->
                                                    Toast.makeText(this@UltraLiteLauncherActivity, msg, Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        }
                                    }
                                    .setNegativeButton("Later", null)
                                    .show()
                            }
                        }
                        break
                    }
                }
            } finally {
                updateCheckRunning = false
            }
        }
    }

    private fun showUltraUpdateReminderDialog(info: RnaParsedUpdateInfo) {
        if (isFinishing || isDestroyed) return
        val summary = RnaUpdateManager.toPlainSummaryText(info.firstSentence)
            .ifBlank { "A new version of RNA. TV is available." }
        val builder = AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("New Update Available (v${info.remoteVersionNormalized})")
            .setMessage(summary)
            .setPositiveButton("Update Now") { _, _ ->
                val url = info.apkDownloadUrl.ifBlank { info.releasePageUrl }
                if (url.isNotBlank()) {
                    openSafeExternalUrl(this, url)
                } else {
                    openSafeExternalUrl(this, RnaUpdateManager.GITHUB_RELEASES_PAGE_URL)
                }
            }
            .setNeutralButton("See all") { _, _ ->
                showUltraFullChangelogDialog(info)
            }
            .setNegativeButton("Remind Me Later") { _, _ ->
                val days = RnaUpdateManager.recordRemindMeLater(this, info.remoteVersionNormalized)
                Toast.makeText(
                    this,
                    "Reminder snoozed for $days ${if (days == 1) "day" else "days"}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        updateDialog = builder.create().also { dlg ->
            dlg.setOnDismissListener { if (updateDialog === dlg) updateDialog = null }
            dlg.show()
        }
    }

    private fun showUltraFullChangelogDialog(info: RnaParsedUpdateInfo) {
        if (isFinishing || isDestroyed) return
        val rawBody = stripRnaMarkdownComments(info.fullChangelog.ifBlank { info.firstSentence })
        val tv = TextView(this).apply {
            text = rawBody
            setTextColor(textPrimary)
            textSize = 14f
            setLineSpacing(0f, 1.25f)
            setPadding(dp(18), dp(12), dp(18), dp(12))
            autoLinkMask = Linkify.WEB_URLS
            linksClickable = true
            movementMethod = LinkMovementMethod.getInstance()
            setLinkTextColor(accentColor)
        }
        val links = extractSafeMarkdownLinks(rawBody, maxCount = 6)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(tv)
            links.forEach { (label, url) ->
                val btn = TextView(this@UltraLiteLauncherActivity).apply {
                    text = "↗ $label"
                    setTextColor(accentColor)
                    textSize = 13.5f
                    isFocusable = true
                    isClickable = true
                    setBackgroundResource(R.drawable.bg_ultra_tile_selector)
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    setOnClickListener { openSafeExternalUrl(this@UltraLiteLauncherActivity, url) }
                }
                addView(
                    btn,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        setMargins(dp(16), dp(4), dp(16), dp(4))
                    }
                )
            }
        }
        val scroll = ScrollView(this).apply { addView(container) }
        fullChangelogDialog = AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Full Changelog (${info.remoteVersionRaw.ifBlank { "v${info.remoteVersionNormalized}" }})")
            .setView(scroll)
            .setPositiveButton("Close", null)
            .create()
            .also { dlg ->
                dlg.setOnDismissListener { if (fullChangelogDialog === dlg) fullChangelogDialog = null }
                dlg.show()
            }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val url = intent.getStringExtra(MainActivity.EXTRA_OPEN_TV_BROWSER_URL)
            ?: intent.data?.toString()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        if (!url.isNullOrBlank()) {
            switchTab(2)
            openBrowserUrl(url)
            return
        }
        if (intent.getBooleanExtra(MainActivity.EXTRA_RESET_TO_HOME_TAB, false)) {
            switchTab(0)
        }
    }

    private fun bindTopBar() {
        rootView = findViewById(R.id.ultra_root)
        contentHost = findViewById(R.id.ultra_content_host)
        tabHome = findViewById(R.id.ultra_tab_home)
        tabApps = findViewById(R.id.ultra_tab_apps)
        tabBrowser = findViewById(R.id.ultra_tab_browser)
        btnSearch = findViewById(R.id.ultra_btn_search)
        btnControls = findViewById(R.id.ultra_btn_controls)
        clockText = findViewById(R.id.ultra_clock)

        rootView.setBackgroundColor(bgColor)

        val topButtons = listOf(tabHome, tabApps, tabBrowser, btnSearch, btnControls)
        topButtons.forEach { btn ->
            btn.stateListAnimator = null
            btn.elevation = 0f
            btn.setOnFocusChangeListener { v, hasFocus ->
                (v as? TextView)?.setTextColor(if (hasFocus) bgColor else textPrimary)
                applyFocusAnim(v, hasFocus)
            }
        }

        tabHome.setOnClickListener { switchTab(0) }
        tabApps.setOnClickListener { switchTab(1) }
        tabBrowser.setOnClickListener { switchTab(2) }
        btnSearch.setOnClickListener { showQuickSearchDialog() }
        btnControls.setOnClickListener { showUltraControlPanel() }
    }

    private fun switchTab(tab: Int, initial: Boolean = false) {
        activeTab = tab
        tabHome.isSelected = (tab == 0)
        tabApps.isSelected = (tab == 1)
        tabBrowser.isSelected = (tab == 2)

        val view: View = when (tab) {
            0 -> ensureHomeView()
            1 -> ensureAppsView()
            else -> ensureBrowserView()
        }
        contentHost.removeAllViews()
        (view.parent as? ViewGroup)?.removeView(view)
        contentHost.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        if (!initial && TvPerformanceMode.isUltraXmlAnimationsEnabled) {
            view.startAnimation(AnimationUtils.loadAnimation(this, R.anim.ultra_tab_enter))
        }
        if (initial) {
            tabHome.requestFocus()
        }
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // HOME TAB (Flat single-level rows + fixed-size recycled RecyclerViews)
    // ─────────────────────────────────────────────────────────────────────────────

    private fun ensureHomeView(): View {
        homeContainer?.let { return it }
        return rebuildHomeView(attachIfActive = false)
    }

    private fun rebuildHomeView(attachIfActive: Boolean = true): View {
        val scroll = android.widget.ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        scroll.addView(col)

        // 1. Optional YouTube Search Bar
        if (prefs.getBoolean(KEY_YOUTUBE_SEARCH_BAR_ENABLED, false)) {
            col.addView(buildYoutubeSearchRow())
        }

        // 2. Optional Continue Watching shelf (OFF by default)
        if (TvWatchNextHelper.isContinueWatchingEnabled(this)) {
            col.addView(buildSectionLabel("Continue Watching"))
            val cwList = createHorizontalRecycler().apply {
                if (continueAdapter == null) {
                    continueAdapter = UltraProgramAdapter(
                        items = continuePrograms,
                        onClick = { prog ->
                            TvWatchNextHelper.launchWatchNextProgram(
                                context = this@UltraLiteLauncherActivity,
                                program = prog,
                                onLaunchAstroDodge = { switchTab(2); openBrowserUrl("https://www.youtube.com/tv") },
                                onLaunchDirectUrl = { url, _ -> switchTab(2); openBrowserUrl(url) }
                            )
                        }
                    )
                }
                adapter = continueAdapter
            }
            col.addView(cwList, matchWrap(dp(92)))
            loadContinueWatchingAsync()
        }

        // 3. Compact HDMI Input Switcher row
        val hdmiOptions = runCatching {
            TvInputSourceManager.getAvailableSourceOptions(this, includePreviousOption = false)
        }.getOrDefault(emptyList())
        if (hdmiOptions.isNotEmpty()) {
            col.addView(buildSectionLabel("Inputs"))
            val hdmiRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dp(8))
            }
            hdmiOptions.take(5).forEach { opt ->
                val pill = makeFlatPill(opt.label) {
                    TvInputSourceManager.launchTvHardwareInput(this, opt.id)
                }
                (pill.layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dp(8)
                hdmiRow.addView(pill)
            }
            col.addView(hdmiRow)
        }

        // 4. Optional Recent Apps row (OFF by default)
        if (prefs.getBoolean(MainViewModel.KEY_SHOW_RECENT_APPS_ROW, false)) {
            col.addView(buildSectionLabel("Recent"))
            val recentRv = createHorizontalRecycler().apply {
                if (recentsAdapter == null) {
                    recentsAdapter = UltraAppAdapter(
                        items = recentApps,
                        compact = true,
                        onClick = { launchApp(it) },
                        onLongClick = { showAppContextDialog(it) }
                    )
                }
                adapter = recentsAdapter
            }
            col.addView(recentRv, matchWrap(dp(118)))
        }

        // 5. Favorites (1-Row horizontal RecyclerView or 2-Row GridLayoutManager)
        col.addView(buildSectionLabel("Favorites"))
        val singleRow = prefs.getBoolean(MainViewModel.KEY_SINGLE_ROW_HOME_APPS, true)
        val favRv = RecyclerView(this).apply {
            setHasFixedSize(true)
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            setItemViewCacheSize(6)
            setRecycledViewPool(sharedRowPool)
            layoutManager = if (singleRow) {
                LinearLayoutManager(this@UltraLiteLauncherActivity, LinearLayoutManager.HORIZONTAL, false)
            } else {
                GridLayoutManager(this@UltraLiteLauncherActivity, 2, GridLayoutManager.HORIZONTAL, false)
            }
            if (favoritesAdapter == null) {
                favoritesAdapter = UltraAppAdapter(
                    items = favoriteApps,
                    compact = false,
                    onClick = { launchApp(it) },
                    onLongClick = { showAppContextDialog(it) }
                )
            }
            adapter = favoritesAdapter
        }
        col.addView(favRv, matchWrap(dp(if (singleRow) 128 else 248)))

        // 6. Optional Smart Time-of-Day Picks
        if (TvSmartRecommendationsEngine.isEnabled(this)) {
            col.addView(buildSectionLabel("Smart Picks"))
            val smartRv = createHorizontalRecycler().apply {
                if (smartAdapter == null) {
                    smartAdapter = UltraAppAdapter(
                        items = smartApps,
                        compact = false,
                        onClick = { launchApp(it) },
                        onLongClick = { showAppContextDialog(it) }
                    )
                }
                adapter = smartAdapter
            }
            col.addView(smartRv, matchWrap(dp(128)))
        }

        // Wrap container reference as LinearLayout for clean swap
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                scroll,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        homeContainer = wrapper
        if (attachIfActive && activeTab == 0) {
            contentHost.removeAllViews()
            (wrapper.parent as? ViewGroup)?.removeView(wrapper)
            contentHost.addView(
                wrapper,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        return wrapper
    }

    private fun buildYoutubeSearchRow(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(10))
        }
        val input = EditText(this).apply {
            hint = "Search YouTube..."
            setHintTextColor(textMuted)
            setTextColor(textPrimary)
            setBackgroundResource(R.drawable.bg_ultra_row_selector)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(12), dp(8), dp(12), dp(8))
            textSize = 14f
        }
        val goBtn = makeFlatPill("Go") {
            val q = input.text?.toString()?.trim().orEmpty()
            if (q.isNotEmpty()) openYoutubeSearch(q)
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_GO) {
                val q = input.text?.toString()?.trim().orEmpty()
                if (q.isNotEmpty()) openYoutubeSearch(q)
                true
            } else false
        }
        row.addView(input, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) })
        row.addView(goBtn)
        return row
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // ALL APPS TAB (Fixed-size Grid RecyclerView with recycled ViewHolders)
    // ─────────────────────────────────────────────────────────────────────────────

    private fun ensureAppsView(): View {
        appsRecycler?.let { return it }
        val cols = (resources.displayMetrics.widthPixels / (tileWidthPx + dp(12))).coerceIn(4, 7)
        val rv = RecyclerView(this).apply {
            setHasFixedSize(true)
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            setItemViewCacheSize(14)
            layoutManager = GridLayoutManager(this@UltraLiteLauncherActivity, cols)
            allAppsAdapter = UltraAppAdapter(
                items = allApps,
                compact = false,
                onClick = { launchApp(it) },
                onLongClick = { showAppContextDialog(it) }
            )
            adapter = allAppsAdapter
        }
        appsRecycler = rv
        return rv
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // BROWSER TAB (Pure WebView + TvBrowserAdBlocker, zero Compose)
    // ─────────────────────────────────────────────────────────────────────────────

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureBrowserView(): View {
        browserContainer?.let { return it }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        val urlInput = EditText(this).apply {
            hint = "Enter URL or search..."
            setHintTextColor(textMuted)
            setTextColor(textPrimary)
            setBackgroundResource(R.drawable.bg_ultra_row_selector)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            textSize = 13f
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        browserUrlInput = urlInput

        val backBtn = makeFlatPill("<") { ultraWebView?.takeIf { it.canGoBack() }?.goBack() }
        val reloadBtn = makeFlatPill("R") { ultraWebView?.reload() }
        val adBtn = makeFlatPill(if (TvBrowserAdBlocker.isGlobalEnabled(this)) "Ad:ON" else "Ad:OFF") {
            val next = !TvBrowserAdBlocker.isGlobalEnabled(this)
            TvBrowserAdBlocker.setGlobalEnabled(this, next)
            browserAdBlockBtn?.text = if (next) "Ad:ON" else "Ad:OFF"
            ultraWebView?.reload()
        }
        browserAdBlockBtn = adBtn
        val goBtn = makeFlatPill("Go") {
            openBrowserUrl(urlInput.text?.toString().orEmpty())
        }

        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH) {
                openBrowserUrl(urlInput.text?.toString().orEmpty())
                true
            } else false
        }

        bar.addView(backBtn)
        bar.addView(reloadBtn)
        bar.addView(urlInput, LinearLayout.LayoutParams(0, dp(40), 1f).apply {
            marginStart = dp(6)
            marginEnd = dp(6)
        })
        bar.addView(goBtn)
        bar.addView(adBtn)
        col.addView(bar)

        val wv = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            com.frostysys.util.RnaWebSecurityPolicy.configureWebView(
                webView = this,
                loadWithOverviewMode = true,
                useWideViewPort = true,
                cacheMode = WebSettings.LOAD_DEFAULT
            )
            webViewClient = object : WebViewClient() {
                override fun onReceivedSslError(
                    view: WebView?,
                    handler: android.webkit.SslErrorHandler?,
                    error: android.net.http.SslError?
                ) {
                    com.frostysys.util.RnaWebSecurityPolicy.handleSslError(handler)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val target = request?.url?.toString().orEmpty()
                    return !com.frostysys.util.RnaWebSecurityPolicy.isAllowedWebNavigation(
                        url = target,
                        allowVirtualOrigin = false
                    )
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (reqUrl.isNotEmpty() &&
                        TvBrowserAdBlocker.isActiveForSite(this@UltraLiteLauncherActivity, view?.url ?: reqUrl) &&
                        TvBrowserAdBlocker.isAdOrTrackerUrl(reqUrl)
                    ) {
                        return TvBrowserAdBlocker.emptyBlockedResponse()
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (!url.isNullOrBlank()) {
                        browserUrlInput?.setText(url)
                    }
                    TvBrowserAdBlocker.injectCookieAndNagAutoDismissIfEnabled(
                        this@UltraLiteLauncherActivity,
                        view,
                        url
                    )
                }
            }
            loadUrl("https://duckduckgo.com")
        }
        ultraWebView = wv
        col.addView(wv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        browserContainer = col
        return col
    }

    private fun openBrowserUrl(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val target = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${URLEncoder.encode(trimmed, "UTF-8")}"
        }
        ensureBrowserView()
        ultraWebView?.loadUrl(target)
        browserUrlInput?.setText(target)
    }

    private fun destroyBrowserWebView() {
        ultraWebView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            runCatching { wv.stopLoading() }
            runCatching { wv.clearHistory() }
            runCatching { wv.destroy() }
        }
        ultraWebView = null
        browserContainer = null
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // CONTROL PANEL DIALOG (Pure Android Views + Opt-In XML Animations Toggle!)
    // ─────────────────────────────────────────────────────────────────────────────

    private data class ControlRowItem(
        val title: String,
        val badge: String,
        val onClick: () -> Unit
    )

    private fun showUltraControlPanel() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val dm = resources.displayMetrics
        val w = (dm.widthPixels * 0.62f).toInt().coerceAtMost(dp(560))
        val h = (dm.heightPixels * 0.84f).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(surfaceColor)
            setPadding(dp(18), dp(16), dp(18), dp(14))
        }
        val header = TextView(this).apply {
            text = "Ultra Lite Controls"
            setTextColor(textPrimary)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(10))
        }
        root.addView(header)

        val rv = RecyclerView(this).apply {
            setHasFixedSize(true)
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutManager = LinearLayoutManager(this@UltraLiteLauncherActivity)
        }
        root.addView(rv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        lateinit var refreshRows: () -> Unit
        val rowsAdapter = UltraControlAdapter { item ->
            item.onClick()
            refreshRows()
        }
        rv.adapter = rowsAdapter

        var showUltraSettings = true
        refreshRows = {
            val items = mutableListOf<ControlRowItem>()
            items.add(ControlRowItem("Ultra Lite Mode (Native Views)", "ON") {
                TvPerformanceMode.setUltraMode(this, false)
                dialog.dismiss()
                routeBackToComposeLauncher()
            })
            items.add(ControlRowItem("Ultra Settings", if (showUltraSettings) "HIDE" else "SHOW") {
                showUltraSettings = !showUltraSettings
            })
            if (showUltraSettings) {
                items.add(
                    ControlRowItem(
                        "Full Animations (Custom XML)",
                        if (TvPerformanceMode.isUltraXmlAnimationsEnabled) "ON" else "OFF"
                    ) {
                        val next = !TvPerformanceMode.isUltraXmlAnimationsEnabled
                        TvPerformanceMode.setUltraXmlAnimationsEnabled(this, next)
                        Toast.makeText(
                            this,
                            if (next) "Custom XML animations enabled" else "All animations disabled",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
                items.add(
                    ControlRowItem(
                        "Pure Solid Backdrop",
                        if (TvPerformanceMode.isUltraSolidBackdrop) "ON" else "OFF"
                    ) {
                        TvPerformanceMode.setUltraSolidBackdrop(this, !TvPerformanceMode.isUltraSolidBackdrop)
                    }
                )
                items.add(
                    ControlRowItem(
                        "Low-RAM Bitmaps (RGB_565)",
                        if (TvPerformanceMode.isUltraLowMemBitmaps) "ON" else "OFF"
                    ) {
                        TvPerformanceMode.setUltraLowMemBitmaps(this, !TvPerformanceMode.isUltraLowMemBitmaps)
                        UltraIconLoader.clear()
                        favoritesAdapter?.notifyDataSetChanged()
                        allAppsAdapter?.notifyDataSetChanged()
                    }
                )
                items.add(
                    ControlRowItem(
                        "Ultra Lite File Manager",
                        if (TvPerformanceMode.useUltraLiteFileManager) "ON" else "OFF"
                    ) {
                        val next = !TvPerformanceMode.useUltraLiteFileManager
                        TvPerformanceMode.setUltraUseLiteFileManager(this, next)
                    }
                )
                items.add(
                    ControlRowItem(
                        "Ultra Lite AI App",
                        if (TvPerformanceMode.useUltraLiteAiApp) "ON" else "OFF"
                    ) {
                        val next = !TvPerformanceMode.useUltraLiteAiApp
                        TvPerformanceMode.setUltraUseLiteAiApp(this, next)
                    }
                )
            }

            val cwOn = TvWatchNextHelper.isContinueWatchingEnabled(this)
            items.add(ControlRowItem("Continue Watching Shelf", if (cwOn) "ON" else "OFF") {
                TvWatchNextHelper.setContinueWatchingEnabled(this, !cwOn)
                rebuildHomeView()
            })
            val recentOn = prefs.getBoolean(MainViewModel.KEY_SHOW_RECENT_APPS_ROW, false)
            items.add(ControlRowItem("Recent Apps Row", if (recentOn) "ON" else "OFF") {
                prefs.edit().putBoolean(MainViewModel.KEY_SHOW_RECENT_APPS_ROW, !recentOn).apply()
                rebuildHomeView()
            })
            val singleRow = prefs.getBoolean(MainViewModel.KEY_SINGLE_ROW_HOME_APPS, true)
            items.add(ControlRowItem("Home Apps Layout", if (singleRow) "1 ROW" else "2 ROWS") {
                prefs.edit().putBoolean(MainViewModel.KEY_SINGLE_ROW_HOME_APPS, !singleRow).apply()
                rebuildHomeView()
            })
            val ytBar = prefs.getBoolean(KEY_YOUTUBE_SEARCH_BAR_ENABLED, false)
            items.add(ControlRowItem("YouTube Search Bar", if (ytBar) "ON" else "OFF") {
                prefs.edit().putBoolean(KEY_YOUTUBE_SEARCH_BAR_ENABLED, !ytBar).apply()
                rebuildHomeView()
            })
            val smartOn = TvSmartRecommendationsEngine.isEnabled(this)
            items.add(ControlRowItem("Smart Time-of-Day Picks", if (smartOn) "ON" else "OFF") {
                TvSmartRecommendationsEngine.setEnabled(this, !smartOn)
                rebuildHomeView()
            })
            val adOn = TvBrowserAdBlocker.isGlobalEnabled(this)
            items.add(ControlRowItem("Browser Ad & Tracker Blocker", if (adOn) "ON" else "OFF") {
                TvBrowserAdBlocker.setGlobalEnabled(this, !adOn)
                browserAdBlockBtn?.text = if (!adOn) "Ad:ON" else "Ad:OFF"
            })
            val cookieOn = TvBrowserAdBlocker.isCookieAutoDismissEnabled(this)
            items.add(ControlRowItem("Cookie Popup Auto-Dismiss", if (cookieOn) "ON" else "OFF") {
                TvBrowserAdBlocker.setCookieAutoDismissEnabled(this, !cookieOn)
            })
            items.add(ControlRowItem("Clean RAM & Background Apps", "RUN") {
                UltraIconLoader.clear()
                Toast.makeText(this, "Cleaning background RAM...", Toast.LENGTH_SHORT).show()
                scope.launch {
                    val report = runCatching {
                        TvResourceOptimizer.killUnusedAppsViaAdb(this@UltraLiteLauncherActivity)
                    }.getOrNull()
                    if (!isFinishing && !isDestroyed) {
                        val msg = if (report != null) {
                            "Killed ${report.killedPackageCount} apps • ${report.availableRamMb} MB free"
                        } else {
                            "Icon cache cleared"
                        }
                        Toast.makeText(this@UltraLiteLauncherActivity, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            })
            items.add(ControlRowItem("Open RNA. AI", "OPEN") {
                dialog.dismiss()
                runCatching { startActivity(Intent(this, RnaAiActivity::class.java)) }
            })
            items.add(ControlRowItem("Open File Explorer", "OPEN") {
                dialog.dismiss()
                runCatching { startActivity(Intent(this, RnaFileExplorerActivity::class.java)) }
            })
            items.add(ControlRowItem("Open ADB Tools", "OPEN") {
                dialog.dismiss()
                runCatching { startActivity(Intent(this, RnaAdbToolsActivity::class.java)) }
            })
            items.add(ControlRowItem("Android TV Settings", "OPEN") {
                dialog.dismiss()
                runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            })
            items.add(ControlRowItem("Close Controls", "BACK") {
                dialog.dismiss()
            })
            rowsAdapter.submit(items)
        }
        refreshRows()

        dialog.setContentView(root)
        dialog.window?.apply {
            setLayout(w, h)
            setBackgroundDrawable(ColorDrawable(surfaceColor))
            if (!TvPerformanceMode.isUltraXmlAnimationsEnabled) {
                setWindowAnimations(0)
            }
        }
        if (!isFinishing && !isDestroyed) runCatching { dialog.show() }
        if (TvPerformanceMode.isUltraXmlAnimationsEnabled) {
            root.startAnimation(AnimationUtils.loadAnimation(this, R.anim.ultra_dialog_enter))
        }
    }

    private fun showQuickSearchDialog() {
        val input = EditText(this).apply {
            hint = "Search apps or web..."
            setHintTextColor(textMuted)
            setTextColor(textPrimary)
            isSingleLine = true
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle("Search")
            .setView(input)
            .setPositiveButton("Web") { _, _ ->
                val q = input.text?.toString()?.trim().orEmpty()
                if (q.isNotEmpty()) {
                    switchTab(2)
                    openBrowserUrl(q)
                }
            }
            .setNeutralButton("YouTube") { _, _ ->
                val q = input.text?.toString()?.trim().orEmpty()
                if (q.isNotEmpty()) openYoutubeSearch(q)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAppContextDialog(item: UltraAppItem) {
        val favLabel = if (item.isFavorite) "Remove from Favorites" else "Add to Favorites"
        val options = arrayOf("Open", favLabel, "App Info")
        AlertDialog.Builder(this)
            .setTitle(item.title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> launchApp(item)
                    1 -> toggleFavorite(item)
                    2 -> {
                        if (!item.isRnaApp) {
                            runCatching {
                                startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.parse("package:${item.packageName}")
                                    }
                                )
                            }
                        }
                    }
                }
            }
            .show()
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // DATA LOADING & ACTIONS
    // ─────────────────────────────────────────────────────────────────────────────

    private fun loadAppsAsync() {
        scope.launch {
            val (newCustomMap, loaded) = withContext(Dispatchers.IO) {
                val repo = (application as? RnaApplication)?.repository
                val rnaApps = repo?.let { runCatching { it.allApps.first() }.getOrDefault(emptyList()) }.orEmpty()
                val customs = repo?.let { runCatching { it.allTvCustomizations.first() }.getOrDefault(emptyList()) }.orEmpty()
                val localCustomMap = customs.associateBy { it.packageName }

                val pm = packageManager
                val seenPkgs = HashSet<String>()
                val items = mutableListOf<UltraAppItem>()

                // Installed RNA Web Apps
                rnaApps.filter { it.isInstalled && it.isTvEnabled }.forEach { app ->
                    val c = localCustomMap[app.packageName]
                    items.add(
                        UltraAppItem(
                            key = "rna:${app.id}",
                            packageName = app.packageName,
                            title = c?.customTitle?.takeIf { it.isNotBlank() } ?: app.title,
                            isRnaApp = true,
                            rnaApp = app,
                            isFavorite = c?.isFavorite ?: app.isTvFavorite,
                            favoriteOrder = c?.favoriteOrder ?: app.favoriteOrder,
                            allAppsOrder = c?.allAppsOrder ?: app.allAppsOrder,
                            lastUsedMs = recentTimestamps[app.packageName] ?: app.lastLaunchedAt
                        )
                    )
                    seenPkgs.add(app.packageName)
                }

                // Native TV (LEANBACK) + standard LAUNCHER apps
                val resolveInfos = buildList {
                    val tvIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                    addAll(pm.queryIntentActivities(tvIntent, 0))
                    val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    addAll(pm.queryIntentActivities(mainIntent, 0))
                }
                for (ri in resolveInfos) {
                    val pkg = ri.activityInfo?.packageName ?: continue
                    if (pkg == packageName || !seenPkgs.add(pkg)) continue
                    val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                    val c = localCustomMap[pkg]
                    items.add(
                        UltraAppItem(
                            key = "pkg:$pkg",
                            packageName = pkg,
                            title = c?.customTitle?.takeIf { it.isNotBlank() } ?: label,
                            isRnaApp = false,
                            isFavorite = c?.isFavorite ?: false,
                            favoriteOrder = c?.favoriteOrder ?: 100,
                            allAppsOrder = c?.allAppsOrder ?: 100,
                            lastUsedMs = recentTimestamps[pkg] ?: 0L
                        )
                    )
                }
                localCustomMap to items.sortedWith(compareBy({ it.allAppsOrder }, { it.title.lowercase(Locale.getDefault()) }))
            }

            customMap = newCustomMap
            allApps = loaded
            favoriteApps = loaded.filter { it.isFavorite }.sortedBy { it.favoriteOrder }
                .ifEmpty { loaded.take(8) }
            recentApps = loaded.filter { it.lastUsedMs > 0L }.sortedByDescending { it.lastUsedMs }.take(10)
                .ifEmpty { loaded.take(6) }

            // Compute Smart Time-of-Day picks when enabled
            if (TvSmartRecommendationsEngine.isEnabled(this@UltraLiteLauncherActivity)) {
                val topPkgs = TvScreenTimeEngine.getTopPackagesForTimeOfDay(
                    this@UltraLiteLauncherActivity,
                    TvDayTimeBucket.current(),
                    limit = 5
                )
                smartApps = topPkgs.mapNotNull { p -> loaded.firstOrNull { it.packageName.equals(p, true) } }
                    .ifEmpty { favoriteApps.take(5) }
            }

            favoritesAdapter?.submit(favoriteApps)
            recentsAdapter?.submit(recentApps)
            allAppsAdapter?.submit(allApps)
            smartAdapter?.submit(smartApps)
        }
    }

    private fun loadContinueWatchingAsync() {
        scope.launch {
            val programs = TvWatchNextHelper.loadRealPlayNextPrograms(this@UltraLiteLauncherActivity)
            continuePrograms = programs
            continueAdapter?.submit(programs)
        }
    }

    private fun toggleFavorite(item: UltraAppItem) {
        scope.launch {
            val repo = (application as RnaApplication).repository
            val existing = customMap[item.packageName]
            val updated = (existing ?: TvAppCustomEntity(packageName = item.packageName)).copy(
                isFavorite = !item.isFavorite
            )
            repo.upsertTvCustomization(updated)
            loadAppsAsync()
        }
    }

    private fun launchApp(item: UltraAppItem) {
        recordAppLaunched(item.packageName)
        if (item.isRnaApp && item.rnaApp != null) {
            val intent = Intent(this, WebContainerActivity::class.java).apply {
                WebContainerActivity.markInternalIntent(this)
                putExtra(WebContainerActivity.EXTRA_APP_ID, item.rnaApp.id)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
            }
            runCatching { startActivity(intent) }
            return
        }
        val pm = packageManager
        val launchIntent = pm.getLeanbackLaunchIntentForPackage(item.packageName)
            ?: pm.getLaunchIntentForPackage(item.packageName)
        if (launchIntent != null) {
            RnaUpdateManager.applyPluginLaunchExtrasIfNeeded(launchIntent, item.packageName)
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(launchIntent) }
        } else {
            Toast.makeText(this, "Cannot launch ${item.title}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openYoutubeSearch(query: String) {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val ytUrl = "https://www.youtube.com/results?search_query=$encoded"
        switchTab(2)
        openBrowserUrl(ytUrl)
    }

    private fun routeBackToComposeLauncher() {
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_FORCE_COMPOSE_LAUNCHER, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun loadRecentTimestamps() {
        val raw = prefs.getString(MainViewModel.KEY_RECENT_APPS_TIMESTAMPS_JSON, null) ?: return
        runCatching {
            val obj = JSONObject(raw)
            val map = HashMap<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optLong(k, 0L)
                if (v > 0L) map[k] = v
            }
            recentTimestamps = map
        }
    }

    private fun recordAppLaunched(pkg: String) {
        val now = System.currentTimeMillis()
        val updated = HashMap(recentTimestamps)
        updated[pkg] = now
        recentTimestamps = updated
        val json = JSONObject()
        updated.forEach { (k, v) -> json.put(k, v) }
        prefs.edit().putString(MainViewModel.KEY_RECENT_APPS_TIMESTAMPS_JSON, json.toString()).apply()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            showUltraControlPanel()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (activeTab == 2 && ultraWebView?.canGoBack() == true) {
                ultraWebView?.goBack()
                return true
            }
            if (activeTab != 0) {
                switchTab(0)
                return true
            }
            // Stay inside home launcher on Back press
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // HELPERS & RECYCLED ADAPTERS (Zero Compose, Zero Overdraw, Optional XML Anims)
    // ─────────────────────────────────────────────────────────────────────────────

    private fun createHorizontalRecycler(): RecyclerView = RecyclerView(this).apply {
        setHasFixedSize(true)
        itemAnimator = null
        overScrollMode = View.OVER_SCROLL_NEVER
        setItemViewCacheSize(6)
        setRecycledViewPool(sharedRowPool)
        layoutManager = LinearLayoutManager(this@UltraLiteLauncherActivity, LinearLayoutManager.HORIZONTAL, false)
    }

    private fun buildSectionLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(accentColor)
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        includeFontPadding = false
        setPadding(dp(2), dp(8), 0, dp(6))
    }

    private fun makeFlatPill(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(textPrimary)
        textSize = 12.5f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        elevation = 0f
        stateListAnimator = null
        setBackgroundResource(R.drawable.bg_ultra_pill_selector)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            dp(38)
        )
        setOnFocusChangeListener { v, hasFocus ->
            (v as? TextView)?.setTextColor(if (hasFocus) bgColor else textPrimary)
            applyFocusAnim(v, hasFocus)
        }
        setOnClickListener { onClick() }
    }

    private fun applyFocusAnim(view: View, hasFocus: Boolean) {
        if (!TvPerformanceMode.isUltraXmlAnimationsEnabled) {
            view.clearAnimation()
            return
        }
        val animRes = if (hasFocus) R.anim.ultra_focus_in else R.anim.ultra_focus_out
        view.startAnimation(AnimationUtils.loadAnimation(this, animRes))
    }

    private fun matchWrap(heightPx: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // App Tile RecyclerView Adapter
    private inner class UltraAppAdapter(
        private var items: List<UltraAppItem>,
        private val compact: Boolean,
        private val onClick: (UltraAppItem) -> Unit,
        private val onLongClick: (UltraAppItem) -> Unit
    ) : RecyclerView.Adapter<UltraAppAdapter.VH>() {

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val icon: ImageView = view.findViewById(R.id.ultra_tile_icon)
            val label: TextView = view.findViewById(R.id.ultra_tile_label)
            var boundItem: UltraAppItem? = null

            init {
                view.stateListAnimator = null
                view.elevation = 0f
                if (compact) {
                    view.layoutParams = RecyclerView.LayoutParams(dp(128), dp(104)).apply {
                        marginEnd = dp(8)
                    }
                    icon.layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
                }
                view.setOnFocusChangeListener { v, hasFocus -> applyFocusAnim(v, hasFocus) }
                view.setOnClickListener { boundItem?.let(onClick) }
                view.setOnLongClickListener {
                    boundItem?.let(onLongClick)
                    true
                }
            }
        }

        @SuppressLint("NotifyDataSetChanged")
        fun submit(newItems: List<UltraAppItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_ultra_app_tile, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.boundItem = item
            holder.label.text = item.title
            UltraIconLoader.loadInto(
                context = holder.icon.context,
                imageView = holder.icon,
                packageName = item.packageName,
                targetWidthPx = if (compact) dp(56) else iconTargetW,
                targetHeightPx = if (compact) dp(56) else iconTargetH,
                preferBanner = !compact
            )
        }

        override fun getItemCount(): Int = items.size
    }

    // Continue Watching RecyclerView Adapter
    private inner class UltraProgramAdapter(
        private var items: List<RealWatchNextProgram>,
        private val onClick: (RealWatchNextProgram) -> Unit
    ) : RecyclerView.Adapter<UltraProgramAdapter.VH>() {

        inner class VH(val root: LinearLayout) : RecyclerView.ViewHolder(root) {
            val title: TextView = TextView(root.context).apply {
                setTextColor(textPrimary)
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
            }
            val sub: TextView = TextView(root.context).apply {
                setTextColor(textMuted)
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
            }
            var bound: RealWatchNextProgram? = null

            init {
                root.orientation = LinearLayout.VERTICAL
                root.gravity = Gravity.CENTER_VERTICAL
                root.isFocusable = true
                root.isClickable = true
                root.elevation = 0f
                root.stateListAnimator = null
                root.setBackgroundResource(R.drawable.bg_ultra_tile_selector)
                root.setPadding(dp(12), dp(8), dp(12), dp(8))
                root.layoutParams = RecyclerView.LayoutParams(dp(210), dp(76)).apply {
                    marginEnd = dp(10)
                }
                root.addView(title)
                root.addView(sub, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(4)
                })
                root.setOnFocusChangeListener { v, hasFocus -> applyFocusAnim(v, hasFocus) }
                root.setOnClickListener { bound?.let(onClick) }
            }
        }

        @SuppressLint("NotifyDataSetChanged")
        fun submit(newItems: List<RealWatchNextProgram>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LinearLayout(parent.context))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val prog = items[position]
            holder.bound = prog
            holder.title.text = prog.title
            holder.sub.text = prog.progressLabel.ifBlank { prog.sourceApp }
        }

        override fun getItemCount(): Int = items.size
    }

    // Control Panel RecyclerView Adapter
    private inner class UltraControlAdapter(
        private val onClick: (ControlRowItem) -> Unit
    ) : RecyclerView.Adapter<UltraControlAdapter.VH>() {

        private var items: List<ControlRowItem> = emptyList()

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val title: TextView = view.findViewById(R.id.ultra_ctrl_title)
            val badge: TextView = view.findViewById(R.id.ultra_ctrl_badge)
            var bound: ControlRowItem? = null

            init {
                view.stateListAnimator = null
                view.elevation = 0f
                view.setOnFocusChangeListener { v, hasFocus -> applyFocusAnim(v, hasFocus) }
                view.setOnClickListener { bound?.let(onClick) }
            }
        }

        @SuppressLint("NotifyDataSetChanged")
        fun submit(newItems: List<ControlRowItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_ultra_control_row, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.bound = item
            holder.title.text = item.title
            holder.badge.text = item.badge
        }

        override fun getItemCount(): Int = items.size
    }
}
