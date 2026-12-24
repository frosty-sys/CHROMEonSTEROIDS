package com.frostysys.ui.tv

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.BuildConfig
import com.frostysys.MainActivity
import com.frostysys.R
import com.frostysys.RnaAdbToolsActivity
import com.frostysys.RnaAiActivity
import com.frostysys.RnaApplication
import com.frostysys.RnaFileExplorerActivity
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.WebContainerActivity
import com.frostysys.data.TvAppCustomEntity
import com.frostysys.ui.MainViewModel
import com.frostysys.ui.theme.AppFontManager
import com.frostysys.ui.tv.ultralite.UltraAppDialogs
import com.frostysys.ui.tv.ultralite.UltraAppItem
import com.frostysys.ui.tv.ultralite.UltraAppsController
import com.frostysys.ui.tv.ultralite.UltraBackdropController
import com.frostysys.ui.tv.ultralite.UltraBrowserController
import com.frostysys.ui.tv.ultralite.UltraControlPanelDialog
import com.frostysys.ui.tv.ultralite.UltraFontApplier
import com.frostysys.ui.tv.ultralite.UltraHomeController
import com.frostysys.ui.tv.ultralite.UltraLauncherPrefs
import com.frostysys.ui.tv.ultralite.UltraMotionEngine
import com.frostysys.ui.tv.ultralite.UltraOverlaysAndDialogs
import com.frostysys.ui.tv.ultralite.UltraSideDrawers
import com.frostysys.ui.tv.ultralite.UltraVirtualAction
import com.frostysys.ui.tv.ultralite.applyUltraCapsuleFocusStyle
import com.frostysys.ui.tv.ultralite.ultraColor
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
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 100% Pure Kotlin + Android XML Ultra-Lite TV Launcher with 1:1 visual, functional,
 * and motion parity against GoogleTvLauncherScreen.kt — ZERO Jetpack Compose imports.
 *
 * Explicit Reuse Boundary: Launches existing [RnaAiActivity] and [RnaFileExplorerActivity]
 * directly via Intent.
 */
class UltraLiteLauncherActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var rootFrame: FrameLayout
    private lateinit var contentHost: FrameLayout
    private lateinit var overlayHost: FrameLayout
    private var activeOverlayDismiss: (() -> Unit)? = null

    // Top bar widgets
    private lateinit var btnProfile: LinearLayout
    private lateinit var profileAvatarText: TextView
    private lateinit var profileNameText: TextView
    private lateinit var btnSearch: ImageView
    private lateinit var btnAi: ImageView
    private lateinit var tabHome: LinearLayout
    private lateinit var tabApps: LinearLayout
    private lateinit var tabBrowser: LinearLayout
    private lateinit var btnDevices: ImageView
    private lateinit var btnControls: ImageView
    private lateinit var btnInputs: ImageView
    private lateinit var btnWallpapers: ImageView
    private lateinit var btnSettings: ImageView
    private lateinit var sleepTimerPill: TextView
    private lateinit var clockText: TextView

    // Modular pure-View controllers
    private lateinit var backdropController: UltraBackdropController
    private lateinit var homeController: UltraHomeController
    private lateinit var appsController: UltraAppsController
    private lateinit var browserController: UltraBrowserController

    private val sharedRowPool = RecyclerView.RecycledViewPool().apply {
        setMaxRecycledViews(0, 20)
    }

    private var activeTab = 0 // 0=Home, 1=Apps, 2=Browser
    private var homeView: View? = null
    private var appsView: View? = null
    private var lastFocusedBeforeOverlay: View? = null

    private var allApps: List<UltraAppItem> = emptyList()
    private var favoriteApps: List<UltraAppItem> = emptyList()
    private var recentApps: List<UltraAppItem> = emptyList()
    private var smartApps: List<UltraAppItem> = emptyList()
    private var continuePrograms: List<RealWatchNextProgram> = emptyList()
    private var customMap: Map<String, TvAppCustomEntity> = emptyMap()
    private var recentTimestamps: Map<String, Long> = emptyMap()

    private var lastUserInteractionMs = System.currentTimeMillis()
    private var ambientShowing = false
    private var updateCheckRunning = false
    private var updateDialog: AlertDialog? = null
    private var updateNetCallbackRegistered = false
    private var updateConnectivityManager: ConnectivityManager? = null
    private val updateNetCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            mainHandler.post { scheduleUpdateCheck() }
        }
    }

    private val clockFormat = SimpleDateFormat("h:mm", Locale.getDefault())
    private val tickRunnable = object : Runnable {
        override fun run() {
            clockText.text = clockFormat.format(Date())
            updateSleepTimerPill()
            checkAmbientIdle()
            mainHandler.postDelayed(this, 10_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvPerformanceMode.syncFromPrefs(this)
        AppFontManager.init(this)
        prefs = getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        if (!TvPerformanceMode.isUltraXmlAnimationsEnabled && !TvPerformanceMode.isUltraAnimationsEnabled) {
            window.setWindowAnimations(0)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setBackgroundDrawable(ColorDrawable(ultraColor(R.color.ultra_surface_dim)))

        setContentView(R.layout.activity_ultra_lite)
        bindViews()
        initControllers()
        UltraFontApplier.applyRecursively(rootFrame)

        updateProfileHeader()
        loadRecentTimestamps()
        handleIncomingIntent(intent)
        switchTab(activeTab, initial = true)
        backdropController.refresh()
        loadAppsAsync()
        registerUpdateNetworkCallback()
        scheduleUpdateCheck()
    }

    override fun onResume() {
        super.onResume()
        TvPerformanceMode.syncFromPrefs(this)
        if (!TvPerformanceMode.isUltraMode) {
            routeBackToComposeLauncher()
            return
        }
        lastUserInteractionMs = System.currentTimeMillis()
        updateProfileHeader()
        backdropController.onResume()
        backdropController.refresh()
        if (browserController.isCreated()) browserController.onResume()
        mainHandler.removeCallbacks(tickRunnable)
        tickRunnable.run()
        if (TvWatchNextHelper.isContinueWatchingEnabled(this)) {
            loadContinueWatchingAsync()
        }
        scheduleUpdateCheck()
        checkPendingBackgroundUpdate()
    }

    override fun onPause() {
        mainHandler.removeCallbacks(tickRunnable)
        backdropController.onPause()
        if (browserController.isCreated()) browserController.onPause()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastUserInteractionMs = System.currentTimeMillis()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        UltraIconLoader.clear()
        sharedRowPool.clear()
    }

    override fun onDestroy() {
        unregisterUpdateNetworkCallback()
        runCatching { updateDialog?.dismiss() }
        updateDialog = null
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
        backdropController.onDestroy()
        browserController.destroy()
        sharedRowPool.clear()
        super.onDestroy()
    }

    private fun bindViews() {
        rootFrame = findViewById(R.id.ultra_root)
        contentHost = findViewById(R.id.ultra_content_host)
        overlayHost = findViewById(R.id.ultra_overlay_host)

        btnProfile = findViewById(R.id.ultra_btn_profile)
        profileAvatarText = findViewById(R.id.ultra_profile_avatar_text)
        profileNameText = findViewById(R.id.ultra_profile_name)
        btnSearch = findViewById(R.id.ultra_btn_search)
        btnAi = findViewById(R.id.ultra_btn_ai)
        tabHome = findViewById(R.id.ultra_tab_home)
        tabApps = findViewById(R.id.ultra_tab_apps)
        tabBrowser = findViewById(R.id.ultra_tab_browser)
        btnDevices = findViewById(R.id.ultra_btn_devices)
        btnControls = findViewById(R.id.ultra_btn_controls)
        btnInputs = findViewById(R.id.ultra_btn_inputs)
        btnWallpapers = findViewById(R.id.ultra_btn_wallpapers)
        btnSettings = findViewById(R.id.ultra_btn_settings)
        sleepTimerPill = findViewById(R.id.ultra_sleep_timer_pill)
        clockText = findViewById(R.id.ultra_clock)

        val focusTargets = listOf(
            btnProfile, btnSearch, btnAi, tabHome, tabApps, tabBrowser,
            btnDevices, btnControls, btnInputs, btnWallpapers, btnSettings,
            sleepTimerPill, clockText
        )
        focusTargets.forEach { v ->
            v.setOnFocusChangeListener { target, hasFocus ->
                val isSelectedTab = (target === tabHome && activeTab == 0) ||
                    (target === tabApps && activeTab == 1) ||
                    (target === tabBrowser && activeTab == 2)
                applyUltraCapsuleFocusStyle(target, hasFocus, isSelectedTab)
            }
            // topBarSafeDownRedirect: keep D-pad DOWN from leaving user stranded
            v.setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    val dest = when (activeTab) {
                        0 -> homeController.getFirstFocusable()
                        1 -> appsController.getFirstFocusable()
                        else -> null
                    }
                    if (dest != null) {
                        dest.requestFocus()
                        return@setOnKeyListener true
                    }
                }
                false
            }
        }

        btnProfile.setOnClickListener { showProfileQuickDialog() }
        btnSearch.setOnClickListener { showSearchDialog() }
        btnAi.setOnClickListener { runCatching { startActivity(Intent(this, RnaAiActivity::class.java)) } }
        tabHome.setOnClickListener { switchTab(0) }
        tabApps.setOnClickListener { switchTab(1) }
        tabBrowser.setOnClickListener { switchTab(2) }
        btnDevices.setOnClickListener { showDevicesDrawer() }
        btnControls.setOnClickListener { showControlPanel() }
        btnInputs.setOnClickListener { UltraOverlaysAndDialogs.showInputSelector(this) }
        btnWallpapers.setOnClickListener { showWallpaperGallery() }
        btnSettings.setOnClickListener { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
        sleepTimerPill.setOnClickListener { showSleepTimerDialog() }
        clockText.setOnClickListener { showUpdatesDrawer() }
    }

    private fun initControllers() {
        backdropController = UltraBackdropController(this, rootFrame, prefs, scope)

        homeController = UltraHomeController(
            context = this,
            prefs = prefs,
            sharedPool = sharedRowPool,
            onLaunchApp = { launchApp(it) },
            onAppLongClick = { item, _ -> showAppContextMenu(item) },
            onOpenYoutubeSearch = { q -> openYoutubeSearch(q) },
            onLaunchWatchNext = { prog ->
                TvWatchNextHelper.launchWatchNextProgram(
                    context = this,
                    program = prog,
                    onLaunchAstroDodge = { switchTab(2); browserController.openUrl("https://www.youtube.com/tv") },
                    onLaunchDirectUrl = { url, _ -> switchTab(2); browserController.openUrl(url) }
                )
            },
            onOpenAddApps = { showAddAppsDialog() },
            onOpenAllApps = { switchTab(1) },
            onOpenControlPanel = { showControlPanel() },
            onSaveFavoritesOrder = { ordered -> persistFavoritesOrder(ordered) }
        )

        appsController = UltraAppsController(
            context = this,
            prefs = prefs,
            onLaunchApp = { launchApp(it) },
            onAppLongClick = { item, _ -> showAppContextMenu(item) }
        )

        browserController = UltraBrowserController(this)
    }

    private fun switchTab(tab: Int, initial: Boolean = false) {
        val dir = if (tab >= activeTab) 1 else -1
        activeTab = tab

        tabHome.isSelected = (tab == 0)
        tabApps.isSelected = (tab == 1)
        tabBrowser.isSelected = (tab == 2)
        listOf(tabHome to 0, tabApps to 1, tabBrowser to 2).forEach { (v, idx) ->
            if (!v.isFocused) applyUltraCapsuleFocusStyle(v, false, activeTab == idx)
        }

        val view: View = when (tab) {
            0 -> homeView ?: homeController.buildView().also { homeView = it }
            1 -> appsView ?: appsController.buildView().also { appsView = it }
            else -> browserController.ensureView()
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
        if (!initial) {
            UltraMotionEngine.animateTabEnter(view, dir)
        } else {
            tabHome.post { tabHome.requestFocus() }
        }
    }

    private fun showControlPanel() {
        UltraControlPanelDialog(
            activity = this,
            prefs = prefs,
            scope = scope,
            onHomeChanged = {
                homeController.rebuild()
                homeController.updateData(favoriteApps, recentApps, smartApps, continuePrograms)
            },
            onShapeChanged = {
                homeController.rebuild()
                homeController.updateData(favoriteApps, recentApps, smartApps, continuePrograms)
                appsController.refreshShapeAndData()
            },
            onBackdropChanged = { backdropController.refresh() },
            onFontChanged = {
                UltraFontApplier.applyRecursively(rootFrame)
                homeController.rebuild()
                appsController.refreshShapeAndData()
            },
            onSwitchToCompose = { routeBackToComposeLauncher() },
            onOpenWallpapers = { showWallpaperGallery() },
            onOpenDevices = { showDevicesDrawer() },
            onOpenUpdates = { showUpdatesDrawer() },
            onOpenInputs = { UltraOverlaysAndDialogs.showInputSelector(this) },
            onOpenSearch = { showSearchDialog() },
            onOpenProfiles = { showProfileQuickDialog() },
            onOpenAmbient = { showAmbientOverlay() },
            onOpenSleepTimer = { showSleepTimerDialog() },
            onOpenBrowser = { switchTab(2) },
            onOpenAppsTab = { switchTab(1) },
            onOpenAddApps = { showAddAppsDialog() },
            onOpenAbout = { UltraOverlaysAndDialogs.showAboutDialog(this) },
            onOpenScreenTimeInfo = { UltraOverlaysAndDialogs.showScreenTimeSummary(this, allApps) }
        ).show()
    }

    private fun showDevicesDrawer() {
        lastFocusedBeforeOverlay = currentFocus
        val dismiss: () -> Unit = {
            overlayHost.removeAllViews()
            overlayHost.visibility = View.GONE
            activeOverlayDismiss = null
            lastFocusedBeforeOverlay?.post { lastFocusedBeforeOverlay?.requestFocus() }
        }
        activeOverlayDismiss = dismiss
        UltraSideDrawers.showDevicesDrawer(this, overlayHost, scope) {
            activeOverlayDismiss = null
            lastFocusedBeforeOverlay?.post { lastFocusedBeforeOverlay?.requestFocus() }
        }
    }

    private fun showUpdatesDrawer() {
        lastFocusedBeforeOverlay = currentFocus
        val dismiss: () -> Unit = {
            overlayHost.removeAllViews()
            overlayHost.visibility = View.GONE
            activeOverlayDismiss = null
            lastFocusedBeforeOverlay?.post { lastFocusedBeforeOverlay?.requestFocus() }
        }
        activeOverlayDismiss = dismiss
        UltraSideDrawers.showUpdatesDrawer(this, overlayHost, scope) {
            activeOverlayDismiss = null
            lastFocusedBeforeOverlay?.post { lastFocusedBeforeOverlay?.requestFocus() }
        }
    }

    private fun showAmbientOverlay() {
        if (ambientShowing) return
        ambientShowing = true
        lastFocusedBeforeOverlay = currentFocus
        val dismiss: () -> Unit = {
            overlayHost.removeAllViews()
            overlayHost.visibility = View.GONE
            activeOverlayDismiss = null
            ambientShowing = false
            lastUserInteractionMs = System.currentTimeMillis()
            lastFocusedBeforeOverlay?.post { lastFocusedBeforeOverlay?.requestFocus() }
        }
        activeOverlayDismiss = dismiss
        UltraOverlaysAndDialogs.showAmbientOverlay(this, overlayHost) {
            activeOverlayDismiss = null
            ambientShowing = false
            lastUserInteractionMs = System.currentTimeMillis()
            lastFocusedBeforeOverlay?.post { lastFocusedBeforeOverlay?.requestFocus() }
        }
    }

    private fun showWallpaperGallery() {
        UltraOverlaysAndDialogs.showWallpaperGallery(this, prefs, scope) {
            backdropController.refresh()
        }
    }

    private fun showSearchDialog() {
        UltraOverlaysAndDialogs.showSearchDialog(
            activity = this,
            allApps = allApps,
            onLaunchApp = { launchApp(it) },
            onSearchWeb = { q -> switchTab(2); browserController.openUrl(q) },
            onSearchYouTube = { q -> openYoutubeSearch(q) }
        )
    }

    private fun showSleepTimerDialog() {
        UltraOverlaysAndDialogs.showSleepTimerDialog(this, prefs) {
            updateSleepTimerPill()
        }
    }

    private fun showAddAppsDialog() {
        UltraAppDialogs.showAddAppsToHomeDialog(this, allApps) { item ->
            toggleFavorite(item)
        }
    }

    private fun showProfileQuickDialog() {
        val currentId = TvProfilePersistenceStore.readActiveProfileIdWithFallback(prefs)
        val label = currentId.replaceFirstChar { it.uppercase() }
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Active Profile")
            .setMessage(label)
            .setPositiveButton("Done", null)
            .show()
    }

    private fun showAppContextMenu(item: UltraAppItem) {
        UltraAppDialogs.showContextMenu(
            activity = this,
            item = item,
            onOpen = { launchApp(item) },
            onToggleFavorite = { toggleFavorite(item) },
            onMove = {
                switchTab(0)
                homeController.enterMoveMode(item.packageName)
            },
            onCustomize = {
                UltraAppDialogs.showCustomizeDialog(this, item, customMap[item.packageName]) { updated, hidden ->
                    setHiddenPackage(item.packageName, hidden)
                    scope.launch {
                        (application as RnaApplication).repository.upsertTvCustomization(updated)
                        loadAppsAsync()
                    }
                }
            },
            onDetails = { UltraAppDialogs.showDetailsDialog(this, item) },
            onToggleHidden = {
                setHiddenPackage(item.packageName, !item.isHidden)
                loadAppsAsync()
            }
        )
    }

    private fun updateProfileHeader() {
        val id = TvProfilePersistenceStore.readActiveProfileIdWithFallback(prefs)
        val display = if (id.equals("default", true)) "Home" else id.replaceFirstChar { it.uppercase() }
        profileNameText.text = display
        profileAvatarText.text = display.take(1).uppercase()
    }

    private fun updateSleepTimerPill() {
        val endMs = UltraLauncherPrefs.readSleepTimerEndMs(prefs)
        if (endMs <= 0L) {
            sleepTimerPill.visibility = View.GONE
            return
        }
        val remMs = endMs - System.currentTimeMillis()
        if (remMs <= 0L) {
            UltraLauncherPrefs.writeSleepTimerEndMs(prefs, 0L)
            sleepTimerPill.visibility = View.GONE
            showAmbientOverlay()
            return
        }
        val remMin = ((remMs + 59_999L) / 60_000L).toInt()
        sleepTimerPill.text = "${remMin}m"
        sleepTimerPill.visibility = View.VISIBLE
    }

    private fun checkAmbientIdle() {
        if (ambientShowing) return
        val idleMins = prefs.getInt(KEY_CONTROL_AMBIENT_IDLE_MINUTES, 0)
        if (idleMins <= 0) return
        val elapsed = System.currentTimeMillis() - lastUserInteractionMs
        if (elapsed >= idleMins * 60_000L) {
            showAmbientOverlay()
        }
    }

    private fun getHiddenPackages(): Set<String> =
        UltraLauncherPrefs.readHiddenPackages(prefs)

    private fun setHiddenPackage(pkg: String, hidden: Boolean) {
        val next = getHiddenPackages().toMutableSet()
        if (hidden) next.add(pkg) else next.remove(pkg)
        UltraLauncherPrefs.writeHiddenPackages(prefs, next)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val url = intent.getStringExtra(MainActivity.EXTRA_OPEN_TV_BROWSER_URL)
            ?: intent.data?.toString()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        if (!url.isNullOrBlank()) {
            switchTab(2)
            browserController.openUrl(url)
            return
        }
        if (intent.getBooleanExtra(MainActivity.EXTRA_RESET_TO_HOME_TAB, false)) {
            switchTab(0)
        }
    }

    private fun loadAppsAsync() {
        scope.launch {
            val hidden = getHiddenPackages()
            val (newCustomMap, loaded) = withContext(Dispatchers.IO) {
                val repo = (application as? RnaApplication)?.repository
                val rnaApps = repo?.let { runCatching { it.allApps.first() }.getOrDefault(emptyList()) }.orEmpty()
                val customs = repo?.let { runCatching { it.allTvCustomizations.first() }.getOrDefault(emptyList()) }.orEmpty()
                val localCustomMap = customs.associateBy { it.packageName }

                val pm = packageManager
                val seenPkgs = HashSet<String>()
                val items = mutableListOf<UltraAppItem>()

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
                            lastUsedMs = recentTimestamps[app.packageName] ?: app.lastLaunchedAt,
                            isHidden = hidden.contains(app.packageName)
                        )
                    )
                    seenPkgs.add(app.packageName)
                }

                val resolveInfos = buildList {
                    addAll(pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0))
                    addAll(pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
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
                            lastUsedMs = recentTimestamps[pkg] ?: 0L,
                            isHidden = hidden.contains(pkg)
                        )
                    )
                }
                localCustomMap to items.sortedWith(compareBy({ it.allAppsOrder }, { it.title.lowercase(Locale.getDefault()) }))
            }

            customMap = newCustomMap
            allApps = loaded
            val visible = loaded.filterNot { it.isHidden }
            favoriteApps = visible.filter { it.isFavorite }.sortedBy { it.favoriteOrder }
                .ifEmpty { visible.take(8) }
            recentApps = visible.filter { it.lastUsedMs > 0L }.sortedByDescending { it.lastUsedMs }.take(10)

            if (TvSmartRecommendationsEngine.isEnabled(this@UltraLiteLauncherActivity)) {
                val topPkgs = TvScreenTimeEngine.getTopPackagesForTimeOfDay(
                    this@UltraLiteLauncherActivity,
                    TvDayTimeBucket.current(),
                    limit = 5
                )
                smartApps = topPkgs.mapNotNull { p -> visible.firstOrNull { it.packageName.equals(p, true) } }
                    .ifEmpty { favoriteApps.take(5) }
            } else {
                smartApps = emptyList()
            }

            homeController.updateData(favoriteApps, recentApps, smartApps, continuePrograms)
            appsController.updateData(loaded)
        }
    }

    private fun loadContinueWatchingAsync() {
        scope.launch {
            continuePrograms = TvWatchNextHelper.loadRealPlayNextPrograms(this@UltraLiteLauncherActivity)
            homeController.updateData(favoriteApps, recentApps, smartApps, continuePrograms)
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

    private fun persistFavoritesOrder(ordered: List<UltraAppItem>) {
        scope.launch {
            val repo = (application as RnaApplication).repository
            ordered.forEachIndexed { idx, item ->
                if (item.virtualAction != UltraVirtualAction.NONE) return@forEachIndexed
                val existing = customMap[item.packageName]
                val updated = (existing ?: TvAppCustomEntity(packageName = item.packageName)).copy(
                    isFavorite = true,
                    favoriteOrder = idx
                )
                repo.upsertTvCustomization(updated)
            }
            loadAppsAsync()
        }
    }

    private fun launchApp(item: UltraAppItem) {
        when (item.virtualAction) {
            UltraVirtualAction.RNA_AI -> {
                runCatching { startActivity(Intent(this, RnaAiActivity::class.java)) }
                return
            }
            UltraVirtualAction.FILE_EXPLORER -> {
                runCatching { startActivity(Intent(this, RnaFileExplorerActivity::class.java)) }
                return
            }
            UltraVirtualAction.SCREEN_TIME -> {
                UltraOverlaysAndDialogs.showScreenTimeSummary(this, allApps)
                return
            }
            UltraVirtualAction.ADB_TOOLS -> {
                runCatching { startActivity(Intent(this, RnaAdbToolsActivity::class.java)) }
                return
            }
            UltraVirtualAction.HELP_DOCS -> {
                switchTab(2)
                browserController.openUrl("https://frosty-sys.github.io/rnatv/help/")
                return
            }
            UltraVirtualAction.NONE -> Unit
        }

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
        val launchIntent = packageManager.getLeanbackLaunchIntentForPackage(item.packageName)
            ?: packageManager.getLaunchIntentForPackage(item.packageName)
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
        switchTab(2)
        browserController.openUrl("https://www.youtube.com/results?search_query=$encoded")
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

    private fun registerUpdateNetworkCallback() {
        if (BuildConfig.IS_FDROID || updateNetCallbackRegistered) return
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            updateConnectivityManager = cm
            val req = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
            cm.registerNetworkCallback(req, updateNetCallback)
            updateNetCallbackRegistered = true
        }
    }

    private fun unregisterUpdateNetworkCallback() {
        if (!updateNetCallbackRegistered) return
        runCatching { updateConnectivityManager?.unregisterNetworkCallback(updateNetCallback) }
        updateNetCallbackRegistered = false
        updateConnectivityManager = null
    }

    private fun checkPendingBackgroundUpdate() {
        if (BuildConfig.IS_FDROID || isFinishing || isDestroyed) return
        if (updateDialog?.isShowing == true) return
        RnaBackgroundUpdateManager.reloadPendingFromPrefs(this)
        val pending = RnaBackgroundUpdateManager.pendingUpdate.value ?: return
        val isFail = pending.isChecksumFailed
        val title = if (isFail) {
            "SHA-256 checksum unavailable"
        } else {
            "${pending.displayTarget}${if (pending.version.isNotBlank()) " v${pending.version}" else ""} ready"
        }
        val message = if (isFail) {
            when {
                pending.expectedSha.isNotBlank() && pending.actualSha.isNotBlank() ->
                    "Expected: ${pending.expectedSha.take(12)}…\nGot: ${pending.actualSha.take(12)}…"
                pending.reason.isNotBlank() -> pending.reason
                else -> pending.apkFile.name
            }
        } else {
            pending.apkFile.name
        }
        updateDialog = AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle(title)
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton(if (isFail) "Install Anyway" else "Install") { _, _ ->
                RnaBackgroundUpdateManager.installPendingUpdate(this)
            }
            .setNegativeButton("Cancel") { _, _ ->
                RnaBackgroundUpdateManager.cancelPendingUpdate(this, deleteFile = true)
            }
            .show()
    }

    private fun scheduleUpdateCheck() {
        if (BuildConfig.IS_FDROID || updateCheckRunning) return
        if (!RnaUpdateManager.isUpdateRemindersEnabled(this)) return
        if (updateDialog?.isShowing == true) return
        updateCheckRunning = true
        scope.launch {
            try {
                delay(2_000L)
                if (isFinishing || isDestroyed) return@launch
                val latest = RnaUpdateManager.fetchLatestUpdateInfo(this@UltraLiteLauncherActivity)
                if (latest != null && RnaUpdateManager.shouldShowUpdateReminder(this@UltraLiteLauncherActivity, latest)) {
                    val summary = RnaUpdateManager.toPlainSummaryText(latest.firstSentence)
                    updateDialog = AlertDialog.Builder(this@UltraLiteLauncherActivity, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                        .setTitle("Update Available (v${latest.remoteVersionNormalized})")
                        .setMessage(summary)
                        .setPositiveButton("Update") { _, _ ->
                            val url = latest.apkDownloadUrl.ifBlank { latest.releasePageUrl }
                                .ifBlank { RnaUpdateManager.GITHUB_RELEASES_PAGE_URL }
                            openSafeExternalUrl(this@UltraLiteLauncherActivity, url)
                        }
                        .setNegativeButton("Later") { _, _ ->
                            RnaUpdateManager.recordRemindMeLater(this@UltraLiteLauncherActivity, latest.remoteVersionNormalized)
                        }
                        .show()
                }
            } finally {
                updateCheckRunning = false
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            showControlPanel()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (overlayHost.visibility == View.VISIBLE) {
                val dismiss = activeOverlayDismiss
                if (dismiss != null) {
                    activeOverlayDismiss = null
                    dismiss.invoke()
                } else {
                    overlayHost.removeAllViews()
                    overlayHost.visibility = View.GONE
                    ambientShowing = false
                    lastFocusedBeforeOverlay?.post { lastFocusedBeforeOverlay?.requestFocus() }
                }
                return true
            }
            if (homeController.exitMoveModeIfActive()) {
                return true
            }
            if (activeTab == 2 && browserController.canGoBack()) {
                browserController.goBack()
                return true
            }
            if (activeTab != 0) {
                switchTab(0)
                return true
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
