package com.frostysys.ui.tv.ultralite

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.frostysys.BuildConfig
import com.frostysys.R
import com.frostysys.RnaAdbToolsActivity
import com.frostysys.RnaAiActivity
import com.frostysys.RnaFileExplorerActivity
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.WebContainerActivity
import com.frostysys.ui.MainViewModel
import com.frostysys.ui.theme.AppFontManager
import com.frostysys.ui.tv.AMBIENT_IDLE_MINUTE_OPTIONS
import com.frostysys.ui.tv.KEY_ADB_APP_ENABLED
import com.frostysys.ui.tv.KEY_BROWSER_AS_STANDALONE_APP
import com.frostysys.ui.tv.KEY_CONTROL_AMBIENT_IDLE_MINUTES
import com.frostysys.ui.tv.KEY_CONTROL_APP_ICON_SHAPE
import com.frostysys.ui.tv.KEY_CONTROL_LIVE_WALLPAPER_RES
import com.frostysys.ui.tv.KEY_HELP_APP_ENABLED
import com.frostysys.ui.tv.KEY_LIVE_WALLPAPER_PREVIEW_ENABLED
import com.frostysys.ui.tv.KEY_OPEN_RNA_AT_BOOT
import com.frostysys.ui.tv.KEY_RNAAI_ENABLED_IN_CONTROL_PANEL
import com.frostysys.ui.tv.KEY_SHOW_NOW_PLAYING_WIDGET
import com.frostysys.ui.tv.KEY_SHOW_SCREEN_TIME_AS_APP
import com.frostysys.ui.tv.KEY_SPLASH_SCREEN_ENABLED
import com.frostysys.ui.tv.KEY_YOUTUBE_SEARCH_BAR_ENABLED
import com.frostysys.ui.tv.LIVE_WALLPAPER_RESOLUTIONS
import com.frostysys.ui.tv.RnaAdbEngine
import com.frostysys.ui.tv.RnaKeyLinksRegistry
import com.frostysys.ui.tv.RnaUpdateManager
import com.frostysys.ui.tv.RnaWallpaperRepository
import com.frostysys.ui.tv.TvAppIconShape
import com.frostysys.ui.tv.TvBrowserAdBlocker
import com.frostysys.ui.tv.TvBrowserTabsManager
import com.frostysys.ui.tv.TvInputSourceManager
import com.frostysys.ui.tv.TvPerformanceMode
import com.frostysys.ui.tv.TvResourceOptimizer
import com.frostysys.ui.tv.TvSmartRecommendationsEngine
import com.frostysys.ui.tv.UltraIconLoader
import com.frostysys.util.TvWatchNextHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.util.Locale

/**
 * Pure Kotlin + Android Views Control Panel (ZERO Jetpack Compose) matching the full
 * Compose Control Panel (`TvPowerHubDialog` in `GoogleTvLauncherScreen.kt`) 1:1.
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
    private enum class Tab(
        val title: String,
        @DrawableRes val iconRes: Int,
        @ColorRes val accentColorRes: Int
    ) {
        HOME("Home & Layout", R.drawable.ic_ultra_home, R.color.ultra_primary),
        SHAPES("Icon Shapes", R.drawable.ic_ultra_apps, R.color.ultra_tertiary),
        WALLPAPER("Wallpapers & Ambient", R.drawable.ic_ultra_wallpaper, R.color.ultra_emerald),
        SYSTEM("System & AI", R.drawable.ic_ultra_ai, R.color.ultra_amber),
        FUNCTIONS("Functions", R.drawable.ic_ultra_tune, R.color.ultra_coral)
    }

    private data class TabButtonRef(
        val container: LinearLayout,
        val iconBg: FrameLayout,
        val icon: ImageView,
        val label: TextView
    )

    private var activeTab = Tab.HOME
    private var showUltraSettings = false
    private var isTestingNetwork = false
    private var speedSummaryText: String? = null
    private var localIpCache: String = "Detecting..."

    private lateinit var dialog: Dialog
    private lateinit var contentContainer: LinearLayout
    private lateinit var contentTitle: TextView
    private lateinit var headerIconBg: FrameLayout
    private lateinit var headerIcon: ImageView
    private val tabRefs = mutableMapOf<Tab, TabButtonRef>()

    fun show() {
        val dlg = Dialog(activity, R.style.UltraDialogTheme)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog = dlg

        val dm = activity.resources.displayMetrics
        val panelW = (dm.widthPixels * 0.92f).toInt()
        val panelH = (dm.heightPixels * 0.88f).toInt()

        val backdrop = FrameLayout(activity).apply {
            setBackgroundColor(activity.ultraColor(R.color.ultra_scrim_modal))
            setOnClickListener { dlg.dismiss() }
        }

        val shell = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundRect(
                fillColor = activity.ultraColor(R.color.ultra_control_panel_bg),
                radiusDp = 28f,
                strokeColor = Color.argb(46, 255, 255, 255),
                strokeDp = 1f
            )
            clipToOutline = true
            isClickable = true
        }

        // Left Navigation Rail (252dp, ultra_sidebar_bg / #1A1C28)
        val sidebar = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(activity.ultraColor(R.color.ultra_sidebar_bg))
            setPadding(activity.dpPx(16), activity.dpPx(20), activity.dpPx(16), activity.dpPx(20))
            layoutParams = LinearLayout.LayoutParams(activity.dpPx(252), ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // Sidebar Header: Tune Icon Badge + "Control Panel" + Circular Close Button
        val sideHeader = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(16) }
        }
        val titleGroup = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tuneBadge = makeCircleIcon(
            sizeDp = 38,
            bgColor = withAlpha(activity.ultraColor(R.color.ultra_primary), 46),
            iconRes = R.drawable.ic_ultra_tune,
            iconTint = activity.ultraColor(R.color.ultra_primary),
            iconSizeDp = 20
        )
        titleGroup.addView(tuneBadge)
        titleGroup.addView(TextView(activity).apply {
            text = "Control Panel"
            setTextColor(Color.WHITE)
            textSize = 18f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            setPadding(activity.dpPx(10), 0, activity.dpPx(6), 0)
        })
        sideHeader.addView(titleGroup)

        val closeBtn = FrameLayout(activity).apply {
            isFocusable = true
            isClickable = true
            val sizePx = activity.dpPx(34)
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            background = roundRect(
                fillColor = activity.ultraColor(R.color.ultra_card_surface),
                radiusDp = 999f,
                strokeColor = Color.argb(56, 255, 255, 255),
                strokeDp = 1f
            )
            val closeTxt = TextView(activity).apply {
                text = "✕"
                textSize = 13f
                setTextColor(activity.ultraColor(R.color.ultra_on_surface))
                gravity = Gravity.CENTER
            }
            addView(closeTxt, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            setOnFocusChangeListener { v, focused ->
                v.background = roundRect(
                    fillColor = if (focused) Color.WHITE else activity.ultraColor(R.color.ultra_card_surface),
                    radiusDp = 999f,
                    strokeColor = if (focused) Color.WHITE else Color.argb(56, 255, 255, 255),
                    strokeDp = if (focused) 2f else 1f
                )
                closeTxt.setTextColor(if (focused) activity.ultraColor(R.color.ultra_on_focus_white) else activity.ultraColor(R.color.ultra_on_surface))
            }
            setOnClickListener { dlg.dismiss() }
        }
        sideHeader.addView(closeBtn)
        sidebar.addView(sideHeader)

        // Hairline Divider
        sidebar.addView(dividerView(horizontal = true, alpha = 34, bottomMarginDp = 16))

        // 5 Tonal Pill Navigation Tabs with circular icon badges
        tabRefs.clear()
        Tab.entries.forEach { tab ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isClickable = true
                setPadding(activity.dpPx(12), 0, activity.dpPx(12), 0)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    activity.dpPx(48)
                ).apply { bottomMargin = activity.dpPx(8) }
            }
            val iconBg = FrameLayout(activity).apply {
                val sz = activity.dpPx(30)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = activity.dpPx(11) }
            }
            val icon = ImageView(activity).apply {
                setImageResource(tab.iconRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
                val ic = activity.dpPx(16)
                layoutParams = FrameLayout.LayoutParams(ic, ic, Gravity.CENTER)
            }
            iconBg.addView(icon)
            val label = TextView(activity).apply {
                text = tab.title
                textSize = 14f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(iconBg)
            row.addView(label)

            val ref = TabButtonRef(row, iconBg, icon, label)
            tabRefs[tab] = ref

            row.setOnFocusChangeListener { v, focused ->
                applyTabButtonStyle(tab, ref, selected = activeTab == tab, focused = focused)
                UltraMotionEngine.animateFocusScale(v, focused, 1.02f)
            }
            row.setOnClickListener {
                activeTab = tab
                updateSidebarState()
                renderActiveTab()
            }
            sidebar.addView(row)
        }

        // Push version stamp to bottom
        sidebar.addView(View(activity), LinearLayout.LayoutParams(1, 0, 1f))
        sidebar.addView(TextView(activity).apply {
            text = "RNA. TV  v${BuildConfig.VERSION_NAME}"
            setTextColor(activity.ultraColor(R.color.ultra_text_secondary))
            textSize = 11f
            tag = "font_mono"
            setPadding(activity.dpPx(8), activity.dpPx(8), activity.dpPx(8), 0)
        })

        // Vertical Hairline Divider
        val vDivider = dividerView(horizontal = false, alpha = 34)

        // Right Content Pane
        val rightPane = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dpPx(28), activity.dpPx(22), activity.dpPx(28), activity.dpPx(20))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }

        // Section Header with circular icon badge + bold title
        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(14) }
        }
        headerIconBg = FrameLayout(activity).apply {
            val sz = activity.dpPx(38)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = activity.dpPx(12) }
        }
        headerIcon = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            val ic = activity.dpPx(20)
            layoutParams = FrameLayout.LayoutParams(ic, ic, Gravity.CENTER)
        }
        headerIconBg.addView(headerIcon)
        contentTitle = TextView(activity).apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
        }
        headerRow.addView(headerIconBg)
        headerRow.addView(contentTitle)
        rightPane.addView(headerRow)
        rightPane.addView(dividerView(horizontal = true, alpha = 32, bottomMarginDp = 16))

        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        contentContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, activity.dpPx(12))
        }
        scroll.addView(contentContainer)
        rightPane.addView(scroll)

        shell.addView(sidebar)
        shell.addView(vDivider)
        shell.addView(rightPane)
        backdrop.addView(shell, FrameLayout.LayoutParams(panelW, panelH, Gravity.CENTER))
        dlg.setContentView(backdrop)
        dlg.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        dlg.setOnShowListener { UltraMotionEngine.animateModalPopIn(shell) }

        scope.launch {
            val ip = withContext(Dispatchers.IO) { findLocalIpv4() ?: "Offline" }
            localIpCache = ip
            if (activeTab == Tab.SYSTEM && dlg.isShowing) {
                renderActiveTab()
            }
        }

        updateSidebarState()
        renderActiveTab()
        dlg.show()
        tabRefs[Tab.HOME]?.container?.post { tabRefs[Tab.HOME]?.container?.requestFocus() }
    }

    private fun updateSidebarState() {
        tabRefs.forEach { (tab, ref) ->
            applyTabButtonStyle(tab, ref, selected = tab == activeTab, focused = ref.container.isFocused)
        }
    }

    private fun applyTabButtonStyle(tab: Tab, ref: TabButtonRef, selected: Boolean, focused: Boolean) {
        val accent = activity.ultraColor(tab.accentColorRes)
        ref.container.background = when {
            focused -> roundRect(Color.WHITE, 16f, Color.WHITE, 2f)
            selected -> roundRect(withAlpha(accent, 41), 16f, withAlpha(accent, 115), 1f)
            else -> roundRect(Color.TRANSPARENT, 16f, Color.TRANSPARENT, 0f)
        }
        ref.iconBg.background = roundRect(
            fillColor = when {
                focused -> Color.argb(26, 18, 19, 26)
                selected -> withAlpha(accent, 56)
                else -> activity.ultraColor(R.color.ultra_card_surface)
            },
            radiusDp = 999f
        )
        ref.icon.setColorFilter(
            when {
                focused -> activity.ultraColor(R.color.ultra_on_focus_white)
                selected -> accent
                else -> activity.ultraColor(R.color.ultra_text_secondary)
            },
            PorterDuff.Mode.SRC_IN
        )
        ref.label.setTextColor(
            when {
                focused -> activity.ultraColor(R.color.ultra_on_focus_white)
                selected -> Color.WHITE
                else -> activity.ultraColor(R.color.ultra_text_secondary)
            }
        )
        ref.label.typeface = UltraFontApplier.bodyTypeface(activity, bold = selected || focused)
    }

    private fun renderActiveTab() {
        val accent = activity.ultraColor(activeTab.accentColorRes)
        headerIconBg.background = roundRect(withAlpha(accent, 46), 999f, withAlpha(accent, 102), 1f)
        headerIcon.setImageResource(activeTab.iconRes)
        headerIcon.setColorFilter(accent, PorterDuff.Mode.SRC_IN)
        contentTitle.text = activeTab.title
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

    // ──────────────────────────────────────────────────────────────────────────────────────────────
    // TAB 0: HOME & LAYOUT (1:1 parity with ControlPanelTab.HOME_LAYOUT)
    // ──────────────────────────────────────────────────────────────────────────────────────────────
    private fun renderHomeTab() {
        val currentFont = AppFontManager.selectedOption
        addNavRow(
            title = "Font",
            value = currentFont.displayName,
            iconRes = R.drawable.ic_ultra_tune,
            accentColorRes = R.color.ultra_primary
        ) { showFontPicker() }

        val singleRow = prefs.getBoolean(MainViewModel.KEY_SINGLE_ROW_HOME_APPS, true)
        val recentOn = prefs.getBoolean(MainViewModel.KEY_SHOW_RECENT_APPS_ROW, false)
        addTogglePair(
            makeToggleSpec("Single Row Apps", R.drawable.ic_ultra_apps, R.color.ultra_primary, singleRow) {
                prefs.edit().putBoolean(MainViewModel.KEY_SINGLE_ROW_HOME_APPS, !singleRow).apply()
                onHomeChanged(); renderActiveTab()
            },
            makeToggleSpec("Recent Apps Row", R.drawable.ic_ultra_home, R.color.ultra_tertiary, recentOn) {
                prefs.edit().putBoolean(MainViewModel.KEY_SHOW_RECENT_APPS_ROW, !recentOn).apply()
                onHomeChanged(); renderActiveTab()
            }
        )

        val askProfile = prefs.getBoolean("ask_who_is_watching_on_boot", false)
        val splashOn = prefs.getBoolean(KEY_SPLASH_SCREEN_ENABLED, true)
        addTogglePair(
            makeToggleSpec("Ask Profile on Boot", R.drawable.ic_ultra_devices, R.color.ultra_primary, askProfile) {
                prefs.edit().putBoolean("ask_who_is_watching_on_boot", !askProfile).apply()
                renderActiveTab()
            },
            makeToggleSpec("Startup Splash", R.drawable.ic_ultra_wallpaper, R.color.ultra_amber, splashOn) {
                prefs.edit().putBoolean(KEY_SPLASH_SCREEN_ENABLED, !splashOn).apply()
                renderActiveTab()
            }
        )

        val ytOn = prefs.getBoolean(KEY_YOUTUBE_SEARCH_BAR_ENABLED, false)
        val openAtBoot = prefs.getBoolean(KEY_OPEN_RNA_AT_BOOT, false)
        addTogglePair(
            makeToggleSpec("YouTube Search Bar", R.drawable.ic_ultra_search, R.color.ultra_youtube_red, ytOn) {
                prefs.edit().putBoolean(KEY_YOUTUBE_SEARCH_BAR_ENABLED, !ytOn).apply()
                onHomeChanged(); renderActiveTab()
            },
            makeToggleSpec("Open at Boot", R.drawable.ic_ultra_home, R.color.ultra_amber, openAtBoot) {
                prefs.edit().putBoolean(KEY_OPEN_RNA_AT_BOOT, !openAtBoot).apply()
                renderActiveTab()
            }
        )

        val widgetsOn = UltraLauncherPrefs.readShowWidgetsStrip(prefs)
        val nowPlayingOn = prefs.getBoolean(KEY_SHOW_NOW_PLAYING_WIDGET, false)
        addTogglePair(
            makeToggleSpec("Home Widgets", R.drawable.ic_ultra_apps, R.color.ultra_primary, widgetsOn) {
                prefs.edit().putBoolean(UltraLauncherPrefs.KEY_SHOW_WIDGETS_STRIP, !widgetsOn).apply()
                onHomeChanged(); renderActiveTab()
            },
            makeToggleSpec("Now Playing", R.drawable.ic_ultra_ai, R.color.ultra_tertiary, nowPlayingOn) {
                prefs.edit().putBoolean(KEY_SHOW_NOW_PLAYING_WIDGET, !nowPlayingOn).apply()
                onHomeChanged(); renderActiveTab()
            }
        )

        val cwOn = TvWatchNextHelper.isContinueWatchingEnabled(activity)
        val smartOn = TvSmartRecommendationsEngine.isEnabled(activity)
        addTogglePair(
            makeToggleSpec("Continue Watching", R.drawable.ic_ultra_hdmi, R.color.ultra_primary, cwOn) {
                TvWatchNextHelper.setContinueWatchingEnabled(activity, !cwOn)
                onHomeChanged(); renderActiveTab()
            },
            makeToggleSpec("Smart Time Picks", R.drawable.ic_ultra_ai, R.color.ultra_tertiary, smartOn) {
                TvSmartRecommendationsEngine.setEnabled(activity, !smartOn)
                onHomeChanged(); renderActiveTab()
            }
        )

        val screenTimeApp = prefs.getBoolean(KEY_SHOW_SCREEN_TIME_AS_APP, false)
        val labelsOn = UltraLauncherPrefs.readShowAppLabels(prefs)
        addTogglePair(
            makeToggleSpec("Screen Time App", R.drawable.ic_ultra_tune, R.color.ultra_emerald, screenTimeApp) {
                prefs.edit().putBoolean(KEY_SHOW_SCREEN_TIME_AS_APP, !screenTimeApp).apply()
                onHomeChanged(); renderActiveTab()
            },
            makeToggleSpec("Dock App Labels", R.drawable.ic_ultra_apps, R.color.ultra_primary, labelsOn) {
                prefs.edit().putBoolean(UltraLauncherPrefs.KEY_SHOW_APP_LABELS, !labelsOn).apply()
                onHomeChanged(); renderActiveTab()
            }
        )

        val defaultLauncher = prefs.getBoolean(RnaHomeInterceptorService.KEY_INTERCEPT_HOME, true)
        addToggleTileFull(
            makeToggleSpec("Set RNA. TV as Default Launcher", R.drawable.ic_ultra_home, R.color.ultra_primary, defaultLauncher) {
                prefs.edit().putBoolean(RnaHomeInterceptorService.KEY_INTERCEPT_HOME, !defaultLauncher).apply()
                renderActiveTab()
            }
        )
    }

    // ──────────────────────────────────────────────────────────────────────────────────────────────
    // TAB 1: ICON SHAPES (1:1 parity 4-column studio + active shape preview bar)
    // ──────────────────────────────────────────────────────────────────────────────────────────────
    private fun renderShapesTab() {
        val current = TvAppIconShape.fromId(prefs.getString(KEY_CONTROL_APP_ICON_SHAPE, TvAppIconShape.CIRCLE.id))

        // Active Shape Bar
        val activeBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundRect(activity.ultraColor(R.color.ultra_tile_off), 16f, Color.argb(18, 255, 255, 255), 1f)
            setPadding(activity.dpPx(18), activity.dpPx(12), activity.dpPx(18), activity.dpPx(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(14) }
        }
        val previewBox = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(activity.dpPx(58), activity.dpPx(40)).apply { marginEnd = activity.dpPx(14) }
        }
        previewBox.addView(UltraShapedAppIconView(activity).apply {
            setShape(current)
            setTileFillColor(withAlpha(activity.ultraColor(R.color.ultra_tertiary), 56))
            setFocusVisual(focused = true, moveMode = false)
            layoutParams = FrameLayout.LayoutParams(
                activity.dpPx(if (current.isWideBanner) 56 else 38),
                activity.dpPx(if (current.isWideBanner) 34 else 38),
                Gravity.CENTER
            )
        })
        activeBar.addView(previewBox)
        activeBar.addView(TextView(activity).apply {
            text = current.label
            setTextColor(Color.WHITE)
            textSize = 16f
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        activeBar.addView(TextView(activity).apply {
            text = "${TvAppIconShape.entries.size} Shapes"
            setTextColor(activity.ultraColor(R.color.ultra_tertiary))
            textSize = 11f
            tag = "font_mono"
            background = roundRect(withAlpha(activity.ultraColor(R.color.ultra_tertiary), 41), 999f)
            setPadding(activity.dpPx(12), activity.dpPx(5), activity.dpPx(12), activity.dpPx(5))
        })
        contentContainer.addView(activeBar)

        // 4-Column Minimal Visual Shape Grid
        val grid = GridLayout(activity).apply {
            columnCount = 4
            useDefaultMargins = false
        }
        val violet = activity.ultraColor(R.color.ultra_tertiary)
        TvAppIconShape.entries.forEach { shape ->
            val isSel = shape == current
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                background = roundRect(
                    fillColor = if (isSel) withAlpha(violet, 41) else activity.ultraColor(R.color.ultra_tile_off),
                    radiusDp = 16f,
                    strokeColor = if (isSel) withAlpha(violet, 178) else Color.argb(18, 255, 255, 255),
                    strokeDp = 1f
                )
                setPadding(activity.dpPx(10), activity.dpPx(10), activity.dpPx(10), activity.dpPx(10))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = activity.dpPx(102)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(activity.dpPx(5), activity.dpPx(5), activity.dpPx(5), activity.dpPx(5))
                }
            }
            val preview = UltraShapedAppIconView(activity).apply {
                setShape(shape)
                setTileFillColor(if (isSel) withAlpha(violet, 77) else activity.ultraColor(R.color.ultra_card_surface))
                setFocusVisual(focused = isSel, moveMode = false)
                layoutParams = LinearLayout.LayoutParams(
                    activity.dpPx(if (shape.isWideBanner) 62 else 40),
                    activity.dpPx(if (shape.isWideBanner) 34 else 40)
                )
            }
            if (isSel) {
                preview.addView(TextView(activity).apply {
                    text = "✓"
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    gravity = Gravity.CENTER
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            val label = TextView(activity).apply {
                text = shape.label
                setTextColor(Color.WHITE)
                textSize = 12f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, activity.dpPx(8), 0, 0)
            }
            card.addView(preview)
            card.addView(label)

            card.setOnFocusChangeListener { v, focused ->
                v.background = roundRect(
                    fillColor = when {
                        focused -> Color.WHITE
                        isSel -> withAlpha(violet, 41)
                        else -> activity.ultraColor(R.color.ultra_tile_off)
                    },
                    radiusDp = 16f,
                    strokeColor = when {
                        focused -> Color.WHITE
                        isSel -> withAlpha(violet, 178)
                        else -> Color.argb(18, 255, 255, 255)
                    },
                    strokeDp = if (focused) 2f else 1f
                )
                preview.setTileFillColor(
                    when {
                        focused -> activity.ultraColor(R.color.ultra_on_focus_white)
                        isSel -> withAlpha(violet, 77)
                        else -> activity.ultraColor(R.color.ultra_card_surface)
                    }
                )
                label.setTextColor(if (focused) activity.ultraColor(R.color.ultra_on_focus_white) else Color.WHITE)
                UltraMotionEngine.animateFocusScale(v, focused, 1.03f)
            }
            card.setOnClickListener {
                prefs.edit().putString(KEY_CONTROL_APP_ICON_SHAPE, shape.id).apply()
                onShapeChanged()
                renderActiveTab()
            }
            grid.addView(card)
        }
        contentContainer.addView(grid)
    }

    // ──────────────────────────────────────────────────────────────────────────────────────────────
    // TAB 2: WALLPAPERS & AMBIENT (Auto-load Wallpapers moved here!)
    // ──────────────────────────────────────────────────────────────────────────────────────────────
    private fun renderWallpaperTab() {
        val autoLoadOn = RnaWallpaperRepository.isAutoLoadEnabled(activity)
        val livePreviewOn = prefs.getBoolean(KEY_LIVE_WALLPAPER_PREVIEW_ENABLED, false)
        addToggleTileFull(
            makeToggleSpec("Auto-load Wallpapers", R.drawable.ic_ultra_wallpaper, R.color.ultra_primary, autoLoadOn) {
                RnaWallpaperRepository.setAutoLoadEnabled(activity, !autoLoadOn, triggerSyncImmediately = true)
                renderActiveTab()
            }
        )
        addToggleTileFull(
            makeToggleSpec("Live Wallpaper Previews in Picker", R.drawable.ic_ultra_hdmi, R.color.ultra_emerald, livePreviewOn) {
                prefs.edit().putBoolean(KEY_LIVE_WALLPAPER_PREVIEW_ENABLED, !livePreviewOn).apply()
                renderActiveTab()
            }
        )

        val curRes = prefs.getString(KEY_CONTROL_LIVE_WALLPAPER_RES, "720p") ?: "720p"
        addChipSelectorCard(
            title = "Live Wallpaper Resolution",
            valueLabel = curRes,
            iconRes = R.drawable.ic_ultra_hdmi,
            accentColorRes = R.color.ultra_emerald,
            options = LIVE_WALLPAPER_RESOLUTIONS.map { it to it },
            selectedKey = curRes
        ) { nextRes ->
            prefs.edit().putString(KEY_CONTROL_LIVE_WALLPAPER_RES, nextRes).apply()
            onBackdropChanged()
            renderActiveTab()
        }

        val curIdle = prefs.getInt(KEY_CONTROL_AMBIENT_IDLE_MINUTES, 0)
        addChipSelectorCard(
            title = "Auto Ambient Mode Timer",
            valueLabel = if (curIdle <= 0) "Off" else "${curIdle} min",
            iconRes = R.drawable.ic_ultra_wallpaper,
            accentColorRes = R.color.ultra_primary,
            options = AMBIENT_IDLE_MINUTE_OPTIONS.map { it.toString() to (if (it == 0) "Off" else "${it}m") },
            selectedKey = curIdle.toString()
        ) { minsStr ->
            prefs.edit().putInt(KEY_CONTROL_AMBIENT_IDLE_MINUTES, minsStr.toIntOrNull() ?: 0).apply()
            renderActiveTab()
        }

        val warmth = UltraLauncherPrefs.readNightWarmthPercent(prefs)
        val warmthKey = when {
            warmth < 12 -> "0"
            warmth < 35 -> "25"
            warmth < 55 -> "45"
            else -> "65"
        }
        addChipSelectorCard(
            title = "Night Eye-Care Filter",
            valueLabel = "$warmth%",
            iconRes = R.drawable.ic_ultra_settings,
            accentColorRes = R.color.ultra_amber,
            options = listOf("0" to "Off", "25" to "25%", "45" to "45%", "65" to "65%"),
            selectedKey = warmthKey
        ) { pct ->
            UltraLauncherPrefs.writeNightWarmthPercent(prefs, pct.toIntOrNull() ?: 0)
            onBackdropChanged()
            renderActiveTab()
        }

        addActionPair(
            FunctionCardSpec("Wallpapers Gallery", R.drawable.ic_ultra_wallpaper, R.color.ultra_emerald) {
                dialog.dismiss(); onOpenWallpapers()
            },
            FunctionCardSpec("Launch Ambient Mode", R.drawable.ic_ultra_home, R.color.ultra_tertiary) {
                dialog.dismiss(); onOpenAmbient()
            }
        )
    }

    // ──────────────────────────────────────────────────────────────────────────────────────────────
    // TAB 3: SYSTEM & AI (1:1 parity with ControlPanelTab.AI_SYSTEM + HDMI ID/Unhide)
    // ──────────────────────────────────────────────────────────────────────────────────────────────
    private fun renderSystemTab() {
        addSectionLabel("SYSTEM")

        addTogglePair(
            makeToggleSpec("Performance Mode", R.drawable.ic_ultra_tune, R.color.ultra_primary, TvPerformanceMode.isEnabled) {
                TvPerformanceMode.setPerformanceMode(activity, !TvPerformanceMode.isEnabled)
                renderActiveTab()
            },
            makeToggleSpec("Ultra Performance", R.drawable.ic_ultra_apps, R.color.ultra_emerald, true) {
                TvPerformanceMode.setUltraMode(activity, false)
                dialog.dismiss()
                onSwitchToCompose()
            }
        )

        // Expandable Ultra Settings Card
        val ultraBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = roundRect(activity.ultraColor(R.color.ultra_tile_off), 16f, Color.argb(18, 255, 255, 255), 1f)
            setPadding(activity.dpPx(12), activity.dpPx(12), activity.dpPx(12), activity.dpPx(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(10) }
        }
        val emerald = activity.ultraColor(R.color.ultra_emerald)
        val ultraHdr = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isClickable = true
            background = roundRect(activity.ultraColor(R.color.ultra_card_surface), 12f)
            setPadding(activity.dpPx(14), activity.dpPx(11), activity.dpPx(14), activity.dpPx(11))
            val ic = ImageView(activity).apply {
                setImageResource(R.drawable.ic_ultra_tune)
                setColorFilter(emerald, PorterDuff.Mode.SRC_IN)
                layoutParams = LinearLayout.LayoutParams(activity.dpPx(18), activity.dpPx(18)).apply { marginEnd = activity.dpPx(10) }
            }
            val title = TextView(activity).apply {
                text = "Ultra Settings"
                setTextColor(Color.WHITE)
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val action = TextView(activity).apply {
                text = if (showUltraSettings) "Hide" else "Configure"
                setTextColor(emerald)
                textSize = 12f
                typeface = UltraFontApplier.bodyTypeface(activity, bold = true)
            }
            addView(ic); addView(title); addView(action)
            setOnFocusChangeListener { v, f ->
                v.background = roundRect(if (f) Color.WHITE else activity.ultraColor(R.color.ultra_card_surface), 12f)
                ic.setColorFilter(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else emerald, PorterDuff.Mode.SRC_IN)
                title.setTextColor(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else Color.WHITE)
                action.setTextColor(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else emerald)
            }
            setOnClickListener {
                showUltraSettings = !showUltraSettings
                renderActiveTab()
            }
        }
        ultraBox.addView(ultraHdr)
        if (showUltraSettings) {
            val spacer = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, activity.dpPx(8))
            ultraBox.addView(View(activity), spacer)
            ultraBox.addView(buildToggleTileView(makeToggleSpec("Ultra Optimized Animations", R.drawable.ic_ultra_ai, R.color.ultra_emerald, TvPerformanceMode.isUltraXmlAnimationsEnabled) {
                TvPerformanceMode.setUltraXmlAnimationsEnabled(activity, !TvPerformanceMode.isUltraXmlAnimationsEnabled)
                renderActiveTab()
            }, bottomMarginDp = 8))
            ultraBox.addView(buildToggleTileView(makeToggleSpec("Pure Solid Backdrop", R.drawable.ic_ultra_wallpaper, R.color.ultra_primary, TvPerformanceMode.isUltraSolidBackdrop) {
                TvPerformanceMode.setUltraSolidBackdrop(activity, !TvPerformanceMode.isUltraSolidBackdrop)
                onBackdropChanged()
                renderActiveTab()
            }, bottomMarginDp = 8))
            ultraBox.addView(buildToggleTileView(makeToggleSpec("Low-RAM Bitmaps", R.drawable.ic_ultra_settings, R.color.ultra_amber, TvPerformanceMode.isUltraLowMemBitmaps) {
                TvPerformanceMode.setUltraLowMemBitmaps(activity, !TvPerformanceMode.isUltraLowMemBitmaps)
                UltraIconLoader.clear()
                onHomeChanged()
                renderActiveTab()
            }, bottomMarginDp = 8))
            ultraBox.addView(buildToggleTileView(makeToggleSpec("Ultra Lite File Manager", R.drawable.ic_ultra_apps, R.color.ultra_primary, TvPerformanceMode.useUltraLiteFileManager) {
                TvPerformanceMode.setUltraUseLiteFileManager(activity, !TvPerformanceMode.useUltraLiteFileManager)
                renderActiveTab()
            }, bottomMarginDp = 8))
            ultraBox.addView(buildToggleTileView(makeToggleSpec("Ultra Lite AI App", R.drawable.ic_ultra_ai, R.color.ultra_emerald, TvPerformanceMode.useUltraLiteAiApp) {
                TvPerformanceMode.setUltraUseLiteAiApp(activity, !TvPerformanceMode.useUltraLiteAiApp)
                renderActiveTab()
            }, bottomMarginDp = 0))
        }
        contentContainer.addView(ultraBox)

        val browserFast = prefs.getBoolean(WebContainerActivity.KEY_BROWSER_FAST_PERFORMANCE_MODE, true)
        val browserStandalone = prefs.getBoolean(KEY_BROWSER_AS_STANDALONE_APP, false)
        addTogglePair(
            makeToggleSpec("Browser Fast Mode", R.drawable.ic_ultra_browser, R.color.ultra_primary, browserFast) {
                prefs.edit().putBoolean(WebContainerActivity.KEY_BROWSER_FAST_PERFORMANCE_MODE, !browserFast).apply()
                renderActiveTab()
            },
            makeToggleSpec("Standalone Browser", R.drawable.ic_ultra_browser, R.color.ultra_primary, browserStandalone) {
                prefs.edit().putBoolean(KEY_BROWSER_AS_STANDALONE_APP, !browserStandalone).apply()
                renderActiveTab()
            }
        )

        val disableBrowserMem = TvBrowserTabsManager.isSafeRamAutoKillDisabled(activity)
        val adOn = TvBrowserAdBlocker.isGlobalEnabled(activity)
        addTogglePair(
            makeToggleSpec("Disable Browser Mem Limits", R.drawable.ic_ultra_browser, R.color.ultra_amber, disableBrowserMem) {
                TvBrowserTabsManager.setSafeRamAutoKillDisabled(activity, !disableBrowserMem)
                renderActiveTab()
            },
            makeToggleSpec("Browser Ad Blocker", R.drawable.ic_ultra_settings, R.color.ultra_emerald, adOn) {
                TvBrowserAdBlocker.setGlobalEnabled(activity, !adOn)
                renderActiveTab()
            }
        )

        val autoKill = TvResourceOptimizer.isAutoKillBackgroundEnabled(activity)
        val updOn = RnaUpdateManager.isUpdateRemindersEnabled(activity)
        addTogglePair(
            makeToggleSpec("Auto-Kill Closed Apps", R.drawable.ic_ultra_settings, R.color.ultra_emerald, autoKill) {
                val next = !autoKill
                TvResourceOptimizer.setAutoKillBackgroundEnabled(activity, next)
                if (next && !RnaAdbEngine.isConnected) {
                    Toast.makeText(activity, "Connect ADB Tools first", Toast.LENGTH_SHORT).show()
                }
                renderActiveTab()
            },
            makeToggleSpec("Update Reminders", R.drawable.ic_ultra_devices, R.color.ultra_amber, updOn) {
                RnaUpdateManager.setUpdateRemindersEnabled(activity, !updOn)
                renderActiveTab()
            }
        )

        val adbApp = prefs.getBoolean(KEY_ADB_APP_ENABLED, true)
        val helpApp = prefs.getBoolean(KEY_HELP_APP_ENABLED, true)
        addTogglePair(
            makeToggleSpec("ADB Tools in Apps", R.drawable.ic_ultra_settings, R.color.ultra_emerald, adbApp) {
                prefs.edit().putBoolean(KEY_ADB_APP_ENABLED, !adbApp).apply()
                renderActiveTab()
            },
            makeToggleSpec("Help App in Apps", R.drawable.ic_ultra_search, R.color.ultra_emerald, helpApp) {
                prefs.edit().putBoolean(KEY_HELP_APP_ENABLED, !helpApp).apply()
                renderActiveTab()
            }
        )

        val showRawHdmi = TvInputSourceManager.isShowRawInputIdsEnabled(activity)
        val hiddenHdmiCount = TvInputSourceManager.getHiddenInputIds(activity).size
        val hdmiRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(10) }
        }
        hdmiRow.addView(
            buildToggleTileView(
                makeToggleSpec("Show Raw HDMI IDs", R.drawable.ic_ultra_hdmi, R.color.ultra_primary, showRawHdmi) {
                    TvInputSourceManager.setShowRawInputIdsEnabled(activity, !showRawHdmi)
                    renderActiveTab()
                },
                bottomMarginDp = 0
            ).apply {
                layoutParams = LinearLayout.LayoutParams(0, activity.dpPx(64), 1f).apply { marginEnd = activity.dpPx(10) }
            }
        )
        hdmiRow.addView(
            buildActionRowCard(
                title = "Restore Hidden HDMI",
                badge = if (hiddenHdmiCount > 0) "$hiddenHdmiCount" else "",
                iconRes = R.drawable.ic_ultra_hdmi,
                accentColorRes = R.color.ultra_primary,
                enabled = hiddenHdmiCount > 0
            ) {
                TvInputSourceManager.clearAllHiddenInputs(activity)
                Toast.makeText(activity, "Hidden HDMI inputs restored", Toast.LENGTH_SHORT).show()
                renderActiveTab()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, activity.dpPx(64), 1f)
            }
        )
        contentContainer.addView(hdmiRow)

        val cookieOn = TvBrowserAdBlocker.isCookieAutoDismissEnabled(activity)
        val imeBridgeOn = RnaKeyLinksRegistry.isControllerOverKeyboardImeEnabled(activity)
        addTogglePair(
            makeToggleSpec("Cookie Auto-Dismiss", R.drawable.ic_ultra_browser, R.color.ultra_primary, cookieOn) {
                TvBrowserAdBlocker.setCookieAutoDismissEnabled(activity, !cookieOn)
                renderActiveTab()
            },
            makeToggleSpec("Keyboard IME Bridge", R.drawable.ic_ultra_devices, R.color.ultra_primary, imeBridgeOn) {
                RnaKeyLinksRegistry.setControllerOverKeyboardImeEnabled(activity, !imeBridgeOn)
                renderActiveTab()
            }
        )

        // Network Speed Test Row
        val netCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundRect(activity.ultraColor(R.color.ultra_tile_off), 16f, Color.argb(18, 255, 255, 255), 1f)
            setPadding(activity.dpPx(18), activity.dpPx(14), activity.dpPx(18), activity.dpPx(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(14) }
        }
        val netCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        netCol.addView(TextView(activity).apply {
            text = when {
                isTestingNetwork -> "Testing connection..."
                speedSummaryText != null -> speedSummaryText
                else -> "Network Speed"
            }
            setTextColor(Color.WHITE)
            textSize = 14.5f
        })
        netCol.addView(TextView(activity).apply {
            text = "IP: $localIpCache"
            setTextColor(activity.ultraColor(R.color.ultra_text_secondary))
            textSize = 11.5f
            tag = "font_mono"
        })
        netCard.addView(netCol)
        val primary = activity.ultraColor(R.color.ultra_primary)
        val testBtn = TextView(activity).apply {
            text = if (isTestingNetwork) "Testing..." else "Speed Test"
            setTextColor(primary)
            textSize = 12.5f
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            background = roundRect(withAlpha(primary, 41), 12f, withAlpha(primary, 128), 1f)
            setPadding(activity.dpPx(16), activity.dpPx(10), activity.dpPx(16), activity.dpPx(10))
            setOnFocusChangeListener { v, f ->
                v.background = roundRect(if (f) Color.WHITE else withAlpha(primary, 41), 12f, if (f) Color.WHITE else withAlpha(primary, 128), 1f)
                (v as TextView).setTextColor(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else primary)
            }
            setOnClickListener { runRealSpeedTest() }
        }
        netCard.addView(testBtn)
        contentContainer.addView(netCard)

        // AI Section
        addSectionLabel("AI")
        val rnaAiOn = prefs.getBoolean(KEY_RNAAI_ENABLED_IN_CONTROL_PANEL, true)
        val aiTtsOn = prefs.getBoolean("ai_tts_enabled", true)
        addTogglePair(
            makeToggleSpec("RNA. AI App", R.drawable.ic_ultra_ai, R.color.ultra_primary, rnaAiOn) {
                prefs.edit().putBoolean(KEY_RNAAI_ENABLED_IN_CONTROL_PANEL, !rnaAiOn).apply()
                renderActiveTab()
            },
            makeToggleSpec("AI Voice Readout", R.drawable.ic_ultra_ai, R.color.ultra_tertiary, aiTtsOn) {
                prefs.edit().putBoolean("ai_tts_enabled", !aiTtsOn).apply()
                renderActiveTab()
            }
        )
        val replaceAst = prefs.getBoolean(RnaHomeInterceptorService.KEY_REPLACE_GOOGLE_ASSISTANT, false)
        addToggleTileFull(
            makeToggleSpec("Use RNA AI instead of Google Assistant", R.drawable.ic_ultra_ai, R.color.ultra_amber, replaceAst) {
                prefs.edit().putBoolean(RnaHomeInterceptorService.KEY_REPLACE_GOOGLE_ASSISTANT, !replaceAst).apply()
                renderActiveTab()
            }
        )
    }

    // ──────────────────────────────────────────────────────────────────────────────────────────────
    // TAB 4: FUNCTIONS (Exact 3-column grid matching ControlPanelTab.FUNCTIONS)
    // ──────────────────────────────────────────────────────────────────────────────────────────────
    private data class FunctionCardSpec(
        val title: String,
        @DrawableRes val iconRes: Int,
        @ColorRes val accentColorRes: Int,
        val onClick: () -> Unit
    )

    private fun renderFunctionsTab() {
        val cards = listOf(
            FunctionCardSpec("ADB Tools", R.drawable.ic_ultra_settings, R.color.ultra_emerald) {
                dialog.dismiss(); runCatching { activity.startActivity(Intent(activity, RnaAdbToolsActivity::class.java)) }
            },
            FunctionCardSpec("File Explorer", R.drawable.ic_ultra_apps, R.color.ultra_primary) {
                dialog.dismiss(); runCatching { activity.startActivity(Intent(activity, RnaFileExplorerActivity::class.java)) }
            },
            FunctionCardSpec("Screen Time", R.drawable.ic_ultra_tune, R.color.ultra_tertiary) {
                dialog.dismiss(); onOpenScreenTimeInfo()
            },
            FunctionCardSpec("Clean RAM", R.drawable.ic_ultra_settings, R.color.ultra_amber) {
                UltraIconLoader.clear()
                scope.launch {
                    val r = runCatching { TvResourceOptimizer.killUnusedAppsViaAdb(activity) }.getOrNull()
                    val msg = if (r != null && r.adbConnected) "${r.availableRamMb} MB free" else "Cache cleared"
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                }
            },
            FunctionCardSpec("Updates & Apps", R.drawable.ic_ultra_devices, R.color.ultra_emerald) {
                dialog.dismiss(); onOpenUpdates()
            },
            FunctionCardSpec("HDMI Inputs", R.drawable.ic_ultra_hdmi, R.color.ultra_primary) {
                dialog.dismiss(); onOpenInputs()
            },
            FunctionCardSpec("Wallpapers", R.drawable.ic_ultra_wallpaper, R.color.ultra_primary) {
                dialog.dismiss(); onOpenWallpapers()
            },
            FunctionCardSpec("Ambient Mode", R.drawable.ic_ultra_home, R.color.ultra_tertiary) {
                dialog.dismiss(); onOpenAmbient()
            },
            FunctionCardSpec("Devices & Remote", R.drawable.ic_ultra_devices, R.color.ultra_emerald) {
                dialog.dismiss(); onOpenDevices()
            },
            FunctionCardSpec("RNA Voice AI", R.drawable.ic_ultra_ai, R.color.ultra_amber) {
                dialog.dismiss(); runCatching { activity.startActivity(Intent(activity, RnaAiActivity::class.java)) }
            },
            FunctionCardSpec("Quick Search", R.drawable.ic_ultra_search, R.color.ultra_primary) {
                dialog.dismiss(); onOpenSearch()
            },
            FunctionCardSpec("Sleep Timer", R.drawable.ic_ultra_settings, R.color.ultra_tertiary) {
                dialog.dismiss(); onOpenSleepTimer()
            },
            FunctionCardSpec("Profiles", R.drawable.ic_ultra_devices, R.color.ultra_emerald) {
                dialog.dismiss(); onOpenProfiles()
            },
            FunctionCardSpec("Add to Home", R.drawable.ic_ultra_add, R.color.ultra_primary) {
                dialog.dismiss(); onOpenAddApps()
            },
            FunctionCardSpec("All Apps", R.drawable.ic_ultra_apps, R.color.ultra_tertiary) {
                dialog.dismiss(); onOpenAppsTab()
            },
            FunctionCardSpec("Browser", R.drawable.ic_ultra_browser, R.color.ultra_primary) {
                dialog.dismiss(); onOpenBrowser()
            },
            FunctionCardSpec("Display Settings", R.drawable.ic_ultra_wallpaper, R.color.ultra_amber) {
                dialog.dismiss(); runCatching { activity.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
            },
            FunctionCardSpec("Sound Settings", R.drawable.ic_ultra_ai, R.color.ultra_emerald) {
                dialog.dismiss(); runCatching { activity.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
            },
            FunctionCardSpec("Network Settings", R.drawable.ic_ultra_devices, R.color.ultra_primary) {
                dialog.dismiss(); runCatching { activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
            },
            FunctionCardSpec("Android Settings", R.drawable.ic_ultra_settings, R.color.ultra_outline) {
                dialog.dismiss(); runCatching { activity.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            },
            FunctionCardSpec("About", R.drawable.ic_ultra_home, R.color.ultra_primary) {
                dialog.dismiss(); onOpenAbout()
            }
        )

        val grid = GridLayout(activity).apply {
            columnCount = 3
            useDefaultMargins = false
        }
        cards.forEach { spec ->
            val accent = activity.ultraColor(spec.accentColorRes)
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isClickable = true
                background = roundRect(activity.ultraColor(R.color.ultra_tile_off), 16f, Color.argb(18, 255, 255, 255), 1f)
                setPadding(activity.dpPx(14), activity.dpPx(12), activity.dpPx(14), activity.dpPx(12))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = activity.dpPx(64)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(activity.dpPx(5), activity.dpPx(5), activity.dpPx(5), activity.dpPx(5))
                }
            }
            val iconBg = FrameLayout(activity).apply {
                val sz = activity.dpPx(34)
                background = roundRect(withAlpha(accent, 41), 10f)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = activity.dpPx(12) }
            }
            val icon = ImageView(activity).apply {
                setImageResource(spec.iconRes)
                setColorFilter(accent, PorterDuff.Mode.SRC_IN)
                scaleType = ImageView.ScaleType.FIT_CENTER
                val ic = activity.dpPx(18)
                layoutParams = FrameLayout.LayoutParams(ic, ic, Gravity.CENTER)
            }
            iconBg.addView(icon)
            val title = TextView(activity).apply {
                text = spec.title
                setTextColor(Color.WHITE)
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            card.addView(iconBg)
            card.addView(title)

            card.setOnFocusChangeListener { v, focused ->
                v.background = roundRect(
                    fillColor = if (focused) Color.WHITE else activity.ultraColor(R.color.ultra_tile_off),
                    radiusDp = 16f,
                    strokeColor = if (focused) Color.WHITE else Color.argb(18, 255, 255, 255),
                    strokeDp = if (focused) 2f else 1f
                )
                iconBg.background = roundRect(
                    fillColor = if (focused) Color.argb(26, 8, 11, 19) else withAlpha(accent, 41),
                    radiusDp = 10f
                )
                icon.setColorFilter(if (focused) activity.ultraColor(R.color.ultra_on_focus_white) else accent, PorterDuff.Mode.SRC_IN)
                title.setTextColor(if (focused) activity.ultraColor(R.color.ultra_on_focus_white) else Color.WHITE)
                UltraMotionEngine.animateFocusScale(v, focused, 1.03f)
            }
            card.setOnClickListener { spec.onClick() }
            grid.addView(card)
        }
        contentContainer.addView(grid)
    }

    // ──────────────────────────────────────────────────────────────────────────────────────────────
    // REUSABLE 1:1 PARITY UI BUILDERS (Icons + Toggle Switches, Chip Cards, Font Picker)
    // ──────────────────────────────────────────────────────────────────────────────────────────────
    private data class ToggleSpec(
        val title: String,
        @DrawableRes val iconRes: Int,
        @ColorRes val accentColorRes: Int,
        val checked: Boolean,
        val onToggle: () -> Unit
    )

    private fun makeToggleSpec(
        title: String,
        @DrawableRes iconRes: Int,
        @ColorRes accentColorRes: Int,
        checked: Boolean,
        onToggle: () -> Unit
    ) = ToggleSpec(title, iconRes, accentColorRes, checked, onToggle)

    private fun addTogglePair(left: ToggleSpec, right: ToggleSpec) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(10) }
        }
        val lv = buildToggleTileView(left, bottomMarginDp = 0).apply {
            layoutParams = LinearLayout.LayoutParams(0, activity.dpPx(64), 1f).apply { marginEnd = activity.dpPx(10) }
        }
        val rv = buildToggleTileView(right, bottomMarginDp = 0).apply {
            layoutParams = LinearLayout.LayoutParams(0, activity.dpPx(64), 1f)
        }
        row.addView(lv); row.addView(rv)
        contentContainer.addView(row)
    }

    private fun addToggleTileFull(spec: ToggleSpec) {
        contentContainer.addView(buildToggleTileView(spec, bottomMarginDp = 10))
    }

    private fun buildToggleTileView(spec: ToggleSpec, bottomMarginDp: Int): View {
        val accent = activity.ultraColor(spec.accentColorRes)
        val tile = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isClickable = true
            background = roundRect(
                fillColor = activity.ultraColor(R.color.ultra_card_surface),
                radiusDp = 18f,
                strokeColor = if (spec.checked) withAlpha(accent, 90) else Color.argb(40, 255, 255, 255),
                strokeDp = 1f
            )
            setPadding(activity.dpPx(16), 0, activity.dpPx(16), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                activity.dpPx(64)
            ).apply { bottomMargin = activity.dpPx(bottomMarginDp) }
        }

        val iconBg = FrameLayout(activity).apply {
            val sz = activity.dpPx(34)
            background = roundRect(
                if (spec.checked) withAlpha(accent, 52) else activity.ultraColor(R.color.ultra_surface_container_high),
                999f
            )
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = activity.dpPx(12) }
        }
        val icon = ImageView(activity).apply {
            setImageResource(spec.iconRes)
            setColorFilter(if (spec.checked) accent else activity.ultraColor(R.color.ultra_text_secondary), PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val ic = activity.dpPx(18)
            layoutParams = FrameLayout.LayoutParams(ic, ic, Gravity.CENTER)
        }
        iconBg.addView(icon)

        val title = TextView(activity).apply {
            text = spec.title
            setTextColor(Color.WHITE)
            textSize = 13.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = activity.dpPx(10) }
        }

        // Crisp pill toggle switch matching Compose ExpressiveToggleTile
        val switchTrack = FrameLayout(activity).apply {
            val w = activity.dpPx(44)
            val h = activity.dpPx(24)
            background = roundRect(
                fillColor = if (spec.checked) accent else activity.ultraColor(R.color.ultra_switch_track_off),
                radiusDp = 999f
            )
            layoutParams = LinearLayout.LayoutParams(w, h)
        }
        val switchThumb = View(activity).apply {
            val sz = activity.dpPx(18)
            background = roundRect(
                fillColor = if (spec.checked) activity.ultraColor(R.color.ultra_on_focus_white) else activity.ultraColor(R.color.ultra_text_secondary),
                radiusDp = 999f
            )
            layoutParams = FrameLayout.LayoutParams(
                sz,
                sz,
                (if (spec.checked) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            ).apply {
                marginStart = activity.dpPx(3)
                marginEnd = activity.dpPx(3)
            }
        }
        switchTrack.addView(switchThumb)

        tile.addView(iconBg)
        tile.addView(title)
        tile.addView(switchTrack)

        tile.setOnFocusChangeListener { v, focused ->
            v.background = roundRect(
                fillColor = if (focused) Color.WHITE else activity.ultraColor(R.color.ultra_card_surface),
                radiusDp = 18f,
                strokeColor = when {
                    focused -> Color.WHITE
                    spec.checked -> withAlpha(accent, 90)
                    else -> Color.argb(40, 255, 255, 255)
                },
                strokeDp = if (focused) 2f else 1f
            )
            iconBg.background = roundRect(
                when {
                    focused -> Color.argb(24, 8, 11, 19)
                    spec.checked -> withAlpha(accent, 52)
                    else -> activity.ultraColor(R.color.ultra_surface_container_high)
                },
                999f
            )
            icon.setColorFilter(
                when {
                    focused -> activity.ultraColor(R.color.ultra_on_focus_white)
                    spec.checked -> accent
                    else -> activity.ultraColor(R.color.ultra_text_secondary)
                },
                PorterDuff.Mode.SRC_IN
            )
            title.setTextColor(if (focused) activity.ultraColor(R.color.ultra_on_focus_white) else Color.WHITE)
            switchTrack.background = roundRect(
                fillColor = when {
                    spec.checked && focused -> activity.ultraColor(R.color.ultra_on_focus_white)
                    spec.checked -> accent
                    focused -> activity.ultraColor(R.color.ultra_on_surface)
                    else -> activity.ultraColor(R.color.ultra_switch_track_off)
                },
                radiusDp = 999f
            )
            switchThumb.background = roundRect(
                fillColor = when {
                    spec.checked && focused -> Color.WHITE
                    spec.checked -> activity.ultraColor(R.color.ultra_on_focus_white)
                    focused -> activity.ultraColor(R.color.ultra_switch_track_off)
                    else -> activity.ultraColor(R.color.ultra_text_secondary)
                },
                radiusDp = 999f
            )
            UltraMotionEngine.animateFocusScale(v, focused, 1.015f)
        }
        tile.setOnClickListener { spec.onToggle() }
        return tile
    }

    private fun addNavRow(
        title: String,
        value: String,
        @DrawableRes iconRes: Int,
        @ColorRes accentColorRes: Int,
        onClick: () -> Unit
    ) {
        val accent = activity.ultraColor(accentColorRes)
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isClickable = true
            background = roundRect(activity.ultraColor(R.color.ultra_tile_off), 16f, Color.argb(18, 255, 255, 255), 1f)
            setPadding(activity.dpPx(18), 0, activity.dpPx(18), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                activity.dpPx(62)
            ).apply { bottomMargin = activity.dpPx(10) }
        }
        val icon = ImageView(activity).apply {
            setImageResource(iconRes)
            setColorFilter(accent, PorterDuff.Mode.SRC_IN)
            layoutParams = LinearLayout.LayoutParams(activity.dpPx(20), activity.dpPx(20)).apply { marginEnd = activity.dpPx(14) }
        }
        val label = TextView(activity).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 14.5f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueTv = TextView(activity).apply {
            text = "$value  ›"
            setTextColor(accent)
            textSize = 14f
        }
        row.addView(icon); row.addView(label); row.addView(valueTv)
        row.setOnFocusChangeListener { v, f ->
            v.background = roundRect(if (f) Color.WHITE else activity.ultraColor(R.color.ultra_tile_off), 16f, if (f) Color.WHITE else Color.argb(18, 255, 255, 255), if (f) 2f else 1f)
            icon.setColorFilter(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else accent, PorterDuff.Mode.SRC_IN)
            label.setTextColor(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else Color.WHITE)
            valueTv.setTextColor(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else accent)
            UltraMotionEngine.animateFocusScale(v, f, 1.015f)
        }
        row.setOnClickListener { onClick() }
        contentContainer.addView(row)
    }

    private fun buildActionRowCard(
        title: String,
        badge: String,
        @DrawableRes iconRes: Int,
        @ColorRes accentColorRes: Int,
        enabled: Boolean = true,
        onClick: () -> Unit
    ): View {
        val accent = activity.ultraColor(accentColorRes)
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isClickable = enabled
            isEnabled = enabled
            background = roundRect(activity.ultraColor(R.color.ultra_tile_off), 16f, Color.argb(18, 255, 255, 255), 1f)
            setPadding(activity.dpPx(16), 0, activity.dpPx(16), 0)
        }
        val icon = ImageView(activity).apply {
            setImageResource(iconRes)
            setColorFilter(if (enabled) accent else activity.ultraColor(R.color.ultra_text_secondary), PorterDuff.Mode.SRC_IN)
            layoutParams = LinearLayout.LayoutParams(activity.dpPx(20), activity.dpPx(20)).apply { marginEnd = activity.dpPx(12) }
        }
        val label = TextView(activity).apply {
            text = title
            setTextColor(if (enabled) Color.WHITE else activity.ultraColor(R.color.ultra_text_secondary))
            textSize = 13.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(icon); row.addView(label)
        if (badge.isNotBlank()) {
            row.addView(TextView(activity).apply {
                text = badge
                setTextColor(accent)
                textSize = 12f
                tag = "font_mono"
            })
        }
        row.setOnFocusChangeListener { v, f ->
            v.background = roundRect(if (f) Color.WHITE else activity.ultraColor(R.color.ultra_tile_off), 16f, if (f) Color.WHITE else Color.argb(18, 255, 255, 255), if (f) 2f else 1f)
            icon.setColorFilter(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else if (enabled) accent else activity.ultraColor(R.color.ultra_text_secondary), PorterDuff.Mode.SRC_IN)
            label.setTextColor(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else if (enabled) Color.WHITE else activity.ultraColor(R.color.ultra_text_secondary))
        }
        row.setOnClickListener { if (enabled) onClick() }
        return row
    }

    private fun addActionPair(
        left: FunctionCardSpec,
        right: FunctionCardSpec
    ) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = activity.dpPx(4); bottomMargin = activity.dpPx(10) }
        }
        row.addView(buildActionRowCard(left.title, "", left.iconRes, left.accentColorRes, true, left.onClick).apply {
            layoutParams = LinearLayout.LayoutParams(0, activity.dpPx(56), 1f).apply { marginEnd = activity.dpPx(10) }
        })
        row.addView(buildActionRowCard(right.title, "", right.iconRes, right.accentColorRes, true, right.onClick).apply {
            layoutParams = LinearLayout.LayoutParams(0, activity.dpPx(56), 1f)
        })
        contentContainer.addView(row)
    }

    private fun addChipSelectorCard(
        title: String,
        valueLabel: String,
        @DrawableRes iconRes: Int,
        @ColorRes accentColorRes: Int,
        options: List<Pair<String, String>>,
        selectedKey: String,
        onSelect: (String) -> Unit
    ) {
        val accent = activity.ultraColor(accentColorRes)
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = roundRect(activity.ultraColor(R.color.ultra_tile_off), 16f, Color.argb(18, 255, 255, 255), 1f)
            setPadding(activity.dpPx(16), activity.dpPx(14), activity.dpPx(16), activity.dpPx(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(10) }
        }
        val hdr = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(10) }
        }
        hdr.addView(ImageView(activity).apply {
            setImageResource(iconRes)
            setColorFilter(accent, PorterDuff.Mode.SRC_IN)
            layoutParams = LinearLayout.LayoutParams(activity.dpPx(18), activity.dpPx(18)).apply { marginEnd = activity.dpPx(10) }
        })
        hdr.addView(TextView(activity).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        hdr.addView(TextView(activity).apply {
            text = valueLabel
            setTextColor(accent)
            textSize = 12f
            tag = "font_mono"
        })
        card.addView(hdr)

        val chipRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        options.forEachIndexed { idx, (key, label) ->
            val sel = key == selectedKey
            val chip = TextView(activity).apply {
                text = label
                textSize = 12f
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                setTextColor(if (sel) accent else activity.ultraColor(R.color.ultra_on_surface))
                background = roundRect(
                    fillColor = if (sel) withAlpha(accent, 46) else activity.ultraColor(R.color.ultra_card_surface),
                    radiusDp = 12f,
                    strokeColor = if (sel) withAlpha(accent, 165) else Color.argb(15, 255, 255, 255),
                    strokeDp = 1f
                )
                layoutParams = LinearLayout.LayoutParams(0, activity.dpPx(40), 1f).apply {
                    if (idx < options.lastIndex) marginEnd = activity.dpPx(8)
                }
                setOnFocusChangeListener { v, f ->
                    v.background = roundRect(
                        fillColor = if (f) Color.WHITE else if (sel) withAlpha(accent, 46) else activity.ultraColor(R.color.ultra_card_surface),
                        radiusDp = 12f,
                        strokeColor = if (f) Color.WHITE else if (sel) withAlpha(accent, 165) else Color.argb(15, 255, 255, 255),
                        strokeDp = if (f) 2f else 1f
                    )
                    (v as TextView).setTextColor(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else if (sel) accent else activity.ultraColor(R.color.ultra_on_surface))
                }
                setOnClickListener { onSelect(key) }
            }
            chipRow.addView(chip)
        }
        card.addView(chipRow)
        contentContainer.addView(card)
    }

    private fun addSectionLabel(text: String) {
        contentContainer.addView(TextView(activity).apply {
            this.text = text
            setTextColor(activity.ultraColor(R.color.ultra_text_secondary))
            textSize = 11f
            letterSpacing = 0.08f
            tag = "font_mono"
            setPadding(activity.dpPx(2), activity.dpPx(4), 0, activity.dpPx(8))
        })
    }

    private fun runRealSpeedTest() {
        if (isTestingNetwork) return
        isTestingNetwork = true
        renderActiveTab()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val pingStart = System.nanoTime()
                    val pingConn = (URL("https://www.google.com/generate_204").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4000
                        readTimeout = 4000
                    }
                    pingConn.responseCode
                    pingConn.disconnect()
                    val pingMs = ((System.nanoTime() - pingStart) / 1_000_000L).coerceAtLeast(1L)

                    val dlStart = System.nanoTime()
                    val dlConn = (URL("https://images.unsplash.com/photo-1534447677768-be436bb09401?w=2400&q=90").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 6000
                        readTimeout = 6000
                        useCaches = false
                    }
                    var totalBytes = 0L
                    dlConn.inputStream.use { inp ->
                        val buf = ByteArray(16 * 1024)
                        var read: Int
                        while (inp.read(buf).also { read = it } != -1) totalBytes += read
                    }
                    dlConn.disconnect()
                    val elapsedSec = ((System.nanoTime() - dlStart) / 1_000_000_000.0).coerceAtLeast(0.05)
                    val mbps = (totalBytes * 8.0 / elapsedSec) / 1_000_000.0
                    String.format(Locale.US, "%.1f Mbps  •  %d ms", mbps, pingMs)
                } catch (_: Exception) {
                    "Test failed"
                }
            }
            speedSummaryText = result
            isTestingNetwork = false
            if (activeTab == Tab.SYSTEM && dialog.isShowing) {
                renderActiveTab()
            }
        }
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
            background = roundRect(activity.ultraColor(R.color.ultra_control_panel_bg), 24f, Color.argb(40, 255, 255, 255), 1f)
            setPadding(activity.dpPx(22), activity.dpPx(20), activity.dpPx(22), activity.dpPx(18))
            isClickable = true
        }
        panel.addView(TextView(activity).apply {
            text = "Choose Font"
            setTextColor(Color.WHITE)
            textSize = 18f
            tag = "font_display"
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
                setTextColor(if (sel) activity.ultraColor(R.color.ultra_primary) else Color.WHITE)
                textSize = 14f
                isFocusable = true
                isClickable = true
                background = makeRowFocusDrawable()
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

    private fun makeCircleIcon(
        sizeDp: Int,
        bgColor: Int,
        @DrawableRes iconRes: Int,
        iconTint: Int,
        iconSizeDp: Int
    ): FrameLayout = FrameLayout(activity).apply {
        val sz = activity.dpPx(sizeDp)
        background = roundRect(bgColor, 999f)
        layoutParams = LinearLayout.LayoutParams(sz, sz)
        addView(ImageView(activity).apply {
            setImageResource(iconRes)
            setColorFilter(iconTint, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val ic = activity.dpPx(iconSizeDp)
            layoutParams = FrameLayout.LayoutParams(ic, ic, Gravity.CENTER)
        })
    }

    private fun dividerView(horizontal: Boolean, alpha: Int, bottomMarginDp: Int = 0): View = View(activity).apply {
        setBackgroundColor(Color.argb(alpha, 255, 255, 255))
        layoutParams = if (horizontal) {
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                bottomMargin = activity.dpPx(bottomMarginDp)
            }
        } else {
            LinearLayout.LayoutParams(1, ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }

    private fun roundRect(
        fillColor: Int,
        radiusDp: Float,
        strokeColor: Int = Color.TRANSPARENT,
        strokeDp: Float = 0f
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(fillColor)
        cornerRadius = radiusDp * activity.resources.displayMetrics.density
        if (strokeDp > 0f && strokeColor != Color.TRANSPARENT) {
            setStroke((strokeDp * activity.resources.displayMetrics.density).toInt().coerceAtLeast(1), strokeColor)
        }
    }

    private fun makeRowFocusDrawable(): StateListDrawable = StateListDrawable().apply {
        addState(
            intArrayOf(android.R.attr.state_focused),
            roundRect(activity.ultraColor(R.color.ultra_surface_container_high), 14f, Color.WHITE, 1.5f)
        )
        addState(
            intArrayOf(),
            roundRect(activity.ultraColor(R.color.ultra_tile_off), 14f, Color.argb(18, 255, 255, 255), 1f)
        )
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun findLocalIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList()
            ?.flatMap { it.inetAddresses.toList() }
            ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
            ?.hostAddress
    }.getOrNull()
}
