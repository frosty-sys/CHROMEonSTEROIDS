package com.frostysys.ui.tv.ultralite

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.wifi.WifiManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.ColorRes
import com.frostysys.R
import com.frostysys.RnaAdbToolsActivity
import com.frostysys.RnaAiActivity
import com.frostysys.RnaFileExplorerActivity
import com.frostysys.ui.MainViewModel
import com.frostysys.ui.theme.AppFontManager
import com.frostysys.ui.tv.AMBIENT_IDLE_MINUTE_OPTIONS
import com.frostysys.ui.tv.KEY_CONTROL_AMBIENT_IDLE_MINUTES
import com.frostysys.ui.tv.KEY_CONTROL_APP_ICON_SHAPE
import com.frostysys.ui.tv.KEY_CONTROL_LIVE_WALLPAPER_RES
import com.frostysys.ui.tv.KEY_YOUTUBE_SEARCH_BAR_ENABLED
import com.frostysys.ui.tv.LIVE_WALLPAPER_RESOLUTIONS
import com.frostysys.ui.tv.RnaUpdateManager
import com.frostysys.ui.tv.TvAppIconShape
import com.frostysys.ui.tv.TvBrowserAdBlocker
import com.frostysys.ui.tv.TvPerformanceMode
import com.frostysys.ui.tv.TvResourceOptimizer
import com.frostysys.ui.tv.TvSmartRecommendationsEngine
import com.frostysys.ui.tv.UltraIconLoader
import com.frostysys.util.TvWatchNextHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * 1:1 visual parity two-pane Control Panel (94% x 90%, #141620, 276dp #222534 sidebar)
 * with all 5 colored tabs, live 19-shape preview grid, font picker, Night Warmth slider,
 * LAN IP display, and 22 quick-function cards including About.
 */
class UltraControlPanelDialog(
    private val activity: Activity,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope,
    private val onHomeChanged: () -> Unit,
    private val onShapeChanged: () -> Unit,
    private val onBackdropChanged: () -> Unit,
    private val onFontChanged: () -> Unit,
    private val onSwitchToCompose: () -> Unit,
    private val onOpenWallpapers: () -> Unit,
    private val onOpenDevices: () -> Unit,
    private val onOpenUpdates: () -> Unit,
    private val onOpenInputs: () -> Unit,
    private val onOpenSearch: () -> Unit,
    private val onOpenProfiles: () -> Unit,
    private val onOpenAmbient: () -> Unit,
    private val onOpenSleepTimer: () -> Unit,
    private val onOpenBrowser: () -> Unit,
    private val onOpenAppsTab: () -> Unit,
    private val onOpenAddApps: () -> Unit,
    private val onOpenAbout: () -> Unit,
    private val onOpenScreenTimeInfo: () -> Unit
) {
    private enum class Tab(val label: String, @ColorRes val accentColorRes: Int) {
        HOME("Home & Layout", R.color.ultra_primary),
        SHAPES("Icon Shapes", R.color.ultra_tertiary),
        WALLPAPER("Wallpapers", R.color.ultra_emerald),
        SYSTEM("System & AI", R.color.ultra_cyan),
        FUNCTIONS("Functions", R.color.ultra_amber)
    }

    private var activeTab = Tab.HOME
    private lateinit var dialog: Dialog
    private lateinit var contentContainer: LinearLayout
    private lateinit var contentTitle: TextView
    private val tabButtons = mutableMapOf<Tab, TextView>()

    fun show() {
        val dlg = Dialog(activity, R.style.UltraDialogTheme)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog = dlg

        val dm = activity.resources.displayMetrics
        val panelW = (dm.widthPixels * 0.94f).toInt()
        val panelH = (dm.heightPixels * 0.90f).toInt()

        val backdrop = FrameLayout(activity).apply {
            setBackgroundColor(activity.ultraColor(R.color.ultra_scrim_modal))
            setOnClickListener { dlg.dismiss() }
        }

        val shell = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.ultra_control_panel_bg)
            isClickable = true
        }

        // Left Sidebar (276dp, #222534)
        val sidebar = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(activity.ultraColor(R.color.ultra_sidebar_bg))
            setPadding(activity.dpPx(18), activity.dpPx(22), activity.dpPx(18), activity.dpPx(18))
            layoutParams = LinearLayout.LayoutParams(activity.dpPx(276), ViewGroup.LayoutParams.MATCH_PARENT)
        }
        sidebar.addView(TextView(activity).apply {
            text = "Control Center"
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 20f
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            setPadding(activity.dpPx(8), 0, 0, activity.dpPx(18))
        })

        tabButtons.clear()
        Tab.entries.forEach { tab ->
            val btn = TextView(activity).apply {
                text = tab.label
                textSize = 14f
                isFocusable = true
                isClickable = true
                gravity = Gravity.CENTER_VERTICAL
                tag = "font_display"
                typeface = UltraFontApplier.displayTypeface(context, bold = true)
                setBackgroundResource(R.drawable.ultra_pill_selector)
                setPadding(activity.dpPx(18), activity.dpPx(12), activity.dpPx(18), activity.dpPx(12))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    activity.dpPx(46)
                ).apply { bottomMargin = activity.dpPx(8) }
                setOnFocusChangeListener { v, f ->
                    val sel = activeTab == tab
                    (v as TextView).setTextColor(
                        when {
                            f -> v.ultraColor(R.color.ultra_on_focus_white)
                            sel -> v.ultraColor(tab.accentColorRes)
                            else -> v.ultraColor(R.color.ultra_on_surface_variant)
                        }
                    )
                    UltraMotionEngine.animateFocusScale(v, f, 1.03f)
                }
                setOnClickListener {
                    activeTab = tab
                    updateSidebarState()
                    renderActiveTab()
                }
            }
            tabButtons[tab] = btn
            sidebar.addView(btn)
        }

        sidebar.addView(View(activity), LinearLayout.LayoutParams(1, 0, 1f))
        val closeBtn = makeActionPill(activity, "Close") { dlg.dismiss() }
        sidebar.addView(closeBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, activity.dpPx(42)))

        // Right Content Pane
        val rightPane = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dpPx(28), activity.dpPx(24), activity.dpPx(28), activity.dpPx(20))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        contentTitle = TextView(activity).apply {
            textSize = 22f
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            setPadding(0, 0, 0, activity.dpPx(14))
        }
        rightPane.addView(contentTitle)

        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        contentContainer = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(contentContainer)
        rightPane.addView(scroll)

        shell.addView(sidebar)
        shell.addView(rightPane)
        backdrop.addView(shell, FrameLayout.LayoutParams(panelW, panelH, Gravity.CENTER))
        dlg.setContentView(backdrop)
        dlg.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        dlg.setOnShowListener { UltraMotionEngine.animateModalPopIn(shell) }

        updateSidebarState()
        renderActiveTab()
        dlg.show()
        tabButtons[Tab.HOME]?.post { tabButtons[Tab.HOME]?.requestFocus() }
    }

    private fun updateSidebarState() {
        tabButtons.forEach { (tab, btn) ->
            val sel = tab == activeTab
            btn.isSelected = sel
            if (!btn.isFocused) {
                btn.setTextColor(if (sel) activity.ultraColor(tab.accentColorRes) else activity.ultraColor(R.color.ultra_on_surface_variant))
            }
        }
    }

    private fun renderActiveTab() {
        contentTitle.text = activeTab.label
        contentTitle.setTextColor(activity.ultraColor(activeTab.accentColorRes))
        contentContainer.removeAllViews()
        when (activeTab) {
            Tab.HOME -> renderHomeTab()
            Tab.SHAPES -> renderShapesTab()
            Tab.WALLPAPER -> renderWallpaperTab()
            Tab.SYSTEM -> renderSystemTab()
            Tab.FUNCTIONS -> renderFunctionsTab()
        }
        UltraFontApplier.applyRecursively(contentContainer)
    }

    private fun renderHomeTab() {
        addToggleRow("Ultra Lite Mode (XML)", true) {
            TvPerformanceMode.setUltraMode(activity, false)
            dialog.dismiss()
            onSwitchToCompose()
        }
        addToggleRow("Ultra Animations", TvPerformanceMode.isUltraXmlAnimationsEnabled) {
            TvPerformanceMode.setUltraXmlAnimationsEnabled(activity, !TvPerformanceMode.isUltraXmlAnimationsEnabled)
            renderActiveTab()
        }
        addToggleRow("Solid Backdrop", TvPerformanceMode.isUltraSolidBackdrop) {
            TvPerformanceMode.setUltraSolidBackdrop(activity, !TvPerformanceMode.isUltraSolidBackdrop)
            onBackdropChanged()
            renderActiveTab()
        }
        addToggleRow("Low-RAM Bitmaps (RGB_565)", TvPerformanceMode.isUltraLowMemBitmaps) {
            TvPerformanceMode.setUltraLowMemBitmaps(activity, !TvPerformanceMode.isUltraLowMemBitmaps)
            UltraIconLoader.clear()
            onHomeChanged()
            renderActiveTab()
        }
        val singleRow = prefs.getBoolean(MainViewModel.KEY_SINGLE_ROW_HOME_APPS, true)
        addChoiceRow("Home Dock Layout", if (singleRow) "1 Row" else "2 Rows") {
            prefs.edit().putBoolean(MainViewModel.KEY_SINGLE_ROW_HOME_APPS, !singleRow).apply()
            onHomeChanged()
            renderActiveTab()
        }
        val widgetsOn = UltraLauncherPrefs.readShowWidgetsStrip(prefs)
        addToggleRow("Widgets Strip", widgetsOn) {
            prefs.edit().putBoolean(UltraLauncherPrefs.KEY_SHOW_WIDGETS_STRIP, !widgetsOn).apply()
            onHomeChanged()
            renderActiveTab()
        }
        val labelsOn = UltraLauncherPrefs.readShowAppLabels(prefs)
        addToggleRow("Dock App Labels", labelsOn) {
            prefs.edit().putBoolean(UltraLauncherPrefs.KEY_SHOW_APP_LABELS, !labelsOn).apply()
            onHomeChanged()
            renderActiveTab()
        }
        val cwOn = TvWatchNextHelper.isContinueWatchingEnabled(activity)
        addToggleRow("Continue Watching", cwOn) {
            TvWatchNextHelper.setContinueWatchingEnabled(activity, !cwOn)
            onHomeChanged()
            renderActiveTab()
        }
        val recentOn = prefs.getBoolean(MainViewModel.KEY_SHOW_RECENT_APPS_ROW, false)
        addToggleRow("Recent Apps Row", recentOn) {
            prefs.edit().putBoolean(MainViewModel.KEY_SHOW_RECENT_APPS_ROW, !recentOn).apply()
            onHomeChanged()
            renderActiveTab()
        }
        val ytOn = prefs.getBoolean(KEY_YOUTUBE_SEARCH_BAR_ENABLED, false)
        addToggleRow("YouTube Search Bar", ytOn) {
            prefs.edit().putBoolean(KEY_YOUTUBE_SEARCH_BAR_ENABLED, !ytOn).apply()
            onHomeChanged()
            renderActiveTab()
        }
        val smartOn = TvSmartRecommendationsEngine.isEnabled(activity)
        addToggleRow("Smart Time Picks", smartOn) {
            TvSmartRecommendationsEngine.setEnabled(activity, !smartOn)
            onHomeChanged()
            renderActiveTab()
        }
    }

    private fun renderShapesTab() {
        val current = TvAppIconShape.fromId(prefs.getString(KEY_CONTROL_APP_ICON_SHAPE, TvAppIconShape.CIRCLE.id))
        val grid = GridLayout(activity).apply {
            columnCount = 4
            useDefaultMargins = false
        }
        TvAppIconShape.entries.forEach { shape ->
            val selected = shape == current
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                setBackgroundResource(R.drawable.ultra_card_selector)
                setPadding(activity.dpPx(12), activity.dpPx(14), activity.dpPx(12), activity.dpPx(12))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(activity.dpPx(5), activity.dpPx(5), activity.dpPx(5), activity.dpPx(5))
                }
                setOnFocusChangeListener { v, f -> UltraMotionEngine.animateFocusScale(v, f, 1.05f) }
                setOnClickListener {
                    prefs.edit().putString(KEY_CONTROL_APP_ICON_SHAPE, shape.id).apply()
                    onShapeChanged()
                    renderActiveTab()
                }
            }
            val preview = UltraShapedAppIconView(activity).apply {
                setShape(shape)
                setTileFillColor(
                    if (selected) activity.ultraColor(R.color.ultra_primary_container)
                    else activity.ultraColor(R.color.ultra_surface_container_high)
                )
                setFocusVisual(focused = selected, moveMode = false)
                layoutParams = LinearLayout.LayoutParams(
                    activity.dpPx(if (shape.isWideBanner) 84 else 50),
                    activity.dpPx(if (shape.isWideBanner) 48 else 50)
                )
            }
            val label = TextView(activity).apply {
                text = shape.displayName
                setTextColor(
                    if (selected) activity.ultraColor(R.color.ultra_tertiary)
                    else activity.ultraColor(R.color.ultra_on_surface)
                )
                textSize = 11.5f
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(0, activity.dpPx(8), 0, 0)
            }
            card.addView(preview)
            card.addView(label)
            grid.addView(card)
        }
        contentContainer.addView(grid)
    }

    private fun renderWallpaperTab() {
        addChoiceRow("Wallpaper Gallery", "Open") {
            dialog.dismiss()
            onOpenWallpapers()
        }
        addChoiceRow("Ambient Screensaver", "Preview") {
            dialog.dismiss()
            onOpenAmbient()
        }
        val curIdle = prefs.getInt(KEY_CONTROL_AMBIENT_IDLE_MINUTES, 0)
        addChoiceRow("Ambient Idle Timeout", if (curIdle == 0) "Off" else "$curIdle min") {
            val idx = AMBIENT_IDLE_MINUTE_OPTIONS.indexOf(curIdle)
            val next = AMBIENT_IDLE_MINUTE_OPTIONS[(idx + 1) % AMBIENT_IDLE_MINUTE_OPTIONS.size]
            prefs.edit().putInt(KEY_CONTROL_AMBIENT_IDLE_MINUTES, next).apply()
            renderActiveTab()
        }
        val warmth = UltraLauncherPrefs.readNightWarmthPercent(prefs)
        addChoiceRow("Night Warmth Filter", if (warmth == 0) "Off" else "$warmth%") {
            val next = when {
                warmth < 15 -> 15
                warmth < 30 -> 30
                warmth < 45 -> 45
                warmth < 60 -> 60
                else -> 0
            }
            UltraLauncherPrefs.writeNightWarmthPercent(prefs, next)
            onBackdropChanged()
            renderActiveTab()
        }
        val curRes = prefs.getString(KEY_CONTROL_LIVE_WALLPAPER_RES, "720p") ?: "720p"
        addChoiceRow("Live Wallpaper Quality", curRes) {
            val idx = LIVE_WALLPAPER_RESOLUTIONS.indexOf(curRes)
            val next = LIVE_WALLPAPER_RESOLUTIONS[(idx + 1) % LIVE_WALLPAPER_RESOLUTIONS.size]
            prefs.edit().putString(KEY_CONTROL_LIVE_WALLPAPER_RES, next).apply()
            renderActiveTab()
        }
    }

    private fun renderSystemTab() {
        val currentFont = AppFontManager.selectedOption
        addChoiceRow("App Font", currentFont.displayName) {
            showFontPicker()
        }
        val adOn = TvBrowserAdBlocker.isGlobalEnabled(activity)
        addToggleRow("Browser Ad Blocker", adOn) {
            TvBrowserAdBlocker.setGlobalEnabled(activity, !adOn)
            renderActiveTab()
        }
        val cookieOn = TvBrowserAdBlocker.isCookieAutoDismissEnabled(activity)
        addToggleRow("Cookie Auto-Dismiss", cookieOn) {
            TvBrowserAdBlocker.setCookieAutoDismissEnabled(activity, !cookieOn)
            renderActiveTab()
        }
        val updOn = RnaUpdateManager.isUpdateRemindersEnabled(activity)
        addToggleRow("Update Reminders", updOn) {
            RnaUpdateManager.setUpdateRemindersEnabled(activity, !updOn)
            renderActiveTab()
        }
        addChoiceRow("Sleep Timer", "Set") {
            dialog.dismiss()
            onOpenSleepTimer()
        }
        addChoiceRow("Clean RAM & Icon Cache", "Run") {
            UltraIconLoader.clear()
            scope.launch {
                val r = runCatching { TvResourceOptimizer.killUnusedAppsViaAdb(activity) }.getOrNull()
                val msg = if (r != null) "${r.availableRamMb} MB free" else "Cache cleared"
                Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
            }
        }
        addInfoRow("Local TV IP", findLocalIpv4() ?: "Offline")
        addChoiceRow("Android TV Settings", "Open") {
            dialog.dismiss()
            runCatching { activity.startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    private fun renderFunctionsTab() {
        val funcs: List<Pair<String, () -> Unit>> = listOf(
            "RNA AI" to { dialog.dismiss(); runCatching { activity.startActivity(Intent(activity, RnaAiActivity::class.java)) } },
            "File Explorer" to { dialog.dismiss(); runCatching { activity.startActivity(Intent(activity, RnaFileExplorerActivity::class.java)) } },
            "ADB Tools" to { dialog.dismiss(); runCatching { activity.startActivity(Intent(activity, RnaAdbToolsActivity::class.java)) } },
            "Wallpapers" to { dialog.dismiss(); onOpenWallpapers() },
            "HDMI Inputs" to { dialog.dismiss(); onOpenInputs() },
            "Devices & Remote" to { dialog.dismiss(); onOpenDevices() },
            "Updates" to { dialog.dismiss(); onOpenUpdates() },
            "Quick Search" to { dialog.dismiss(); onOpenSearch() },
            "Ambient Mode" to { dialog.dismiss(); onOpenAmbient() },
            "Screen Time" to { dialog.dismiss(); onOpenScreenTimeInfo() },
            "Sleep Timer" to { dialog.dismiss(); onOpenSleepTimer() },
            "Profiles" to { dialog.dismiss(); onOpenProfiles() },
            "Add to Home" to { dialog.dismiss(); onOpenAddApps() },
            "All Apps" to { dialog.dismiss(); onOpenAppsTab() },
            "Browser" to { dialog.dismiss(); onOpenBrowser() },
            "Clean RAM" to {
                UltraIconLoader.clear()
                Toast.makeText(activity, "Cache cleared", Toast.LENGTH_SHORT).show()
            },
            "Display Settings" to {
                dialog.dismiss()
                runCatching { activity.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
            },
            "Sound Settings" to {
                dialog.dismiss()
                runCatching { activity.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
            },
            "Network Settings" to {
                dialog.dismiss()
                runCatching { activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
            },
            "App Info" to {
                dialog.dismiss()
                runCatching { activity.startActivity(Intent(Settings.ACTION_APPLICATION_SETTINGS)) }
            },
            "Android Settings" to {
                dialog.dismiss()
                runCatching { activity.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            },
            "About RNA. TV" to {
                dialog.dismiss()
                onOpenAbout()
            }
        )

        val grid = GridLayout(activity).apply { columnCount = 3 }
        funcs.forEach { (label, action) ->
            val card = TextView(activity).apply {
                text = label
                setTextColor(activity.ultraColor(R.color.ultra_on_surface))
                textSize = 13f
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                tag = "font_display"
                typeface = UltraFontApplier.displayTypeface(context, bold = true)
                setBackgroundResource(R.drawable.ultra_card_selector)
                setPadding(activity.dpPx(12), activity.dpPx(18), activity.dpPx(12), activity.dpPx(18))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(activity.dpPx(5), activity.dpPx(5), activity.dpPx(5), activity.dpPx(5))
                }
                setOnFocusChangeListener { v, f -> UltraMotionEngine.animateFocusScale(v, f, 1.05f) }
                setOnClickListener { action() }
            }
            grid.addView(card)
        }
        contentContainer.addView(grid)
    }

    private fun showFontPicker() {
        val dlg = Dialog(activity, R.style.UltraDialogTheme)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val backdrop = FrameLayout(activity).apply {
            setBackgroundColor(activity.ultraColor(R.color.ultra_scrim_modal))
            setOnClickListener { dlg.dismiss() }
        }
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.ultra_dialog_bg)
            setPadding(activity.dpPx(22), activity.dpPx(20), activity.dpPx(22), activity.dpPx(18))
        }
        panel.addView(TextView(activity).apply {
            text = "Choose Font"
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 18f
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            setPadding(0, 0, 0, activity.dpPx(12))
        })
        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        AppFontManager.allFonts.forEach { opt ->
            val sel = opt.id == AppFontManager.selectedFontId
            val row = TextView(activity).apply {
                text = if (sel) "✓  ${opt.displayName}" else opt.displayName
                setTextColor(if (sel) activity.ultraColor(R.color.ultra_cyan) else activity.ultraColor(R.color.ultra_on_surface))
                textSize = 14f
                isFocusable = true
                isClickable = true
                setBackgroundResource(R.drawable.ultra_card_selector)
                setPadding(activity.dpPx(16), activity.dpPx(12), activity.dpPx(16), activity.dpPx(12))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = activity.dpPx(6) }
                setOnClickListener {
                    AppFontManager.selectFont(activity, opt.id)
                    UltraFontApplier.clearCache()
                    onFontChanged()
                    dlg.dismiss()
                    renderActiveTab()
                }
            }
            list.addView(row)
        }
        scroll.addView(list)
        panel.addView(scroll)
        backdrop.addView(panel, FrameLayout.LayoutParams(activity.dpPx(440), activity.dpPx(520), Gravity.CENTER))
        dlg.setContentView(backdrop)
        dlg.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        dlg.show()
    }

    private fun addToggleRow(label: String, enabled: Boolean, onClick: () -> Unit) {
        addChoiceRow(
            label,
            if (enabled) "ON" else "OFF",
            if (enabled) R.color.ultra_emerald else R.color.ultra_outline,
            onClick
        )
    }

    private fun addChoiceRow(
        label: String,
        value: String,
        @ColorRes valueColorRes: Int = R.color.ultra_primary,
        onClick: () -> Unit
    ) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isClickable = true
            setBackgroundResource(R.drawable.ultra_card_selector)
            setPadding(activity.dpPx(18), activity.dpPx(14), activity.dpPx(18), activity.dpPx(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(8) }
            setOnFocusChangeListener { v, f -> UltraMotionEngine.animateFocusScale(v, f, 1.02f) }
            setOnClickListener { onClick() }
        }
        row.addView(TextView(activity).apply {
            text = label
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(activity).apply {
            text = value
            setTextColor(activity.ultraColor(valueColorRes))
            textSize = 13f
            tag = "font_mono"
        })
        contentContainer.addView(row)
    }

    private fun addInfoRow(label: String, value: String) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.ultra_card_selector)
            setPadding(activity.dpPx(18), activity.dpPx(14), activity.dpPx(18), activity.dpPx(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(8) }
        }
        row.addView(TextView(activity).apply {
            text = label
            setTextColor(activity.ultraColor(R.color.ultra_outline))
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(activity).apply {
            text = value
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 13f
            tag = "font_mono"
        })
        contentContainer.addView(row)
    }

    private fun makeActionPill(ctx: Context, label: String, onClick: () -> Unit): TextView = TextView(ctx).apply {
        text = label
        setTextColor(ctx.ultraColor(R.color.ultra_on_surface))
        textSize = 13f
        isFocusable = true
        isClickable = true
        gravity = Gravity.CENTER
        setBackgroundResource(R.drawable.ultra_pill_selector)
        setOnFocusChangeListener { v, f ->
            (v as TextView).setTextColor(
                if (f) v.ultraColor(R.color.ultra_on_focus_white) else v.ultraColor(R.color.ultra_on_surface)
            )
            UltraMotionEngine.animateFocusScale(v, f, 1.04f)
        }
        setOnClickListener { onClick() }
    }

    private fun findLocalIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList()
            ?.flatMap { it.inetAddresses.toList() }
            ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
            ?.hostAddress
    }.getOrNull()
}
