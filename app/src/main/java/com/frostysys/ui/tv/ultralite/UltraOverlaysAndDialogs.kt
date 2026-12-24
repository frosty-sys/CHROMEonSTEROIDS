package com.frostysys.ui.tv.ultralite

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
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
import com.frostysys.ui.tv.KEY_ACTIVE_LIVE_WALLPAPER_URI
import com.frostysys.ui.tv.KEY_WALLPAPER_MODE_TYPE
import com.frostysys.ui.tv.RnaWallpaperRepository
import com.frostysys.ui.tv.TvInputSourceManager
import com.frostysys.ui.tv.TvInputSourceOption
import com.frostysys.ui.tv.ensureBundledLiveWallpapersExtracted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Kotlin + Android Views companion dialogs & full-screen overlays for Ultra-Lite Mode
 * (ZERO Jetpack Compose): Wallpaper Gallery, customizable HDMI Input Selector, Quick Search,
 * Sleep Timer, Ambient Screensaver Overlay, Screen Time Summary, and 1:1 parity About RNA. TV.
 */
object UltraOverlaysAndDialogs {

    private const val RNA_WEBSITE_URL = "https://frosty-sys.github.io/rnatv/"
    private const val RNA_HELP_URL = "https://frosty-sys.github.io/rnatv/help/"
    private const val RNA_GITHUB_URL = "https://github.com/frosty-sys/rnatv"
    private const val RNA_RELEASES_URL = "https://github.com/frosty-sys/rnatv/releases"
    private const val RNA_ISSUES_URL = "https://github.com/frosty-sys/rnatv/issues/new/choose"
    private const val RNA_SECURITY_URL = "https://github.com/frosty-sys/rnatv/blob/main/SECURITY.md"

    private fun roundRect(
        activity: Activity,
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

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun modal(activity: Activity, widthDp: Int, heightDp: Int = 0): Pair<Dialog, LinearLayout> {
        val dlg = Dialog(activity, R.style.UltraDialogTheme)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val backdrop = FrameLayout(activity).apply {
            setBackgroundColor(activity.ultraColor(R.color.ultra_scrim_modal))
            setOnClickListener { dlg.dismiss() }
        }
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = roundRect(activity, activity.ultraColor(R.color.ultra_dialog_surface), 28f, Color.argb(56, 255, 255, 255), 1.5f)
            setPadding(activity.dpPx(24), activity.dpPx(22), activity.dpPx(24), activity.dpPx(20))
            isClickable = true
        }
        backdrop.addView(
            panel,
            FrameLayout.LayoutParams(
                activity.dpPx(widthDp),
                if (heightDp > 0) activity.dpPx(heightDp) else ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        dlg.setContentView(backdrop)
        dlg.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        dlg.setOnShowListener { UltraMotionEngine.animateModalPopIn(panel) }
        return dlg to panel
    }

    fun showWallpaperGallery(
        activity: Activity,
        prefs: SharedPreferences,
        scope: CoroutineScope,
        onApplied: () -> Unit
    ) {
        val (dlg, panel) = modal(activity, 640, 500)
        panel.addView(titleText(activity, "Wallpapers"))

        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        val activeUri = UltraLauncherPrefs.readWallpaperUri(prefs, RnaWallpaperRepository.DEFAULT_WALLPAPER_URI)
        val mode = prefs.getString(KEY_WALLPAPER_MODE_TYPE, "STATIC") ?: "STATIC"

        list.addView(sectionText(activity, "Static Wallpapers"))
        val entries = RnaWallpaperRepository.wallpapers.value
        val grid = GridLayout(activity).apply { columnCount = 2 }
        var firstFocus: View? = null
        entries.forEach { wp ->
            val selected = mode == "STATIC" && wp.uri == activeUri
            val row = makeRow(activity, if (selected) "✓  ${wp.fileName}" else wp.fileName) {
                prefs.edit().putString(KEY_WALLPAPER_MODE_TYPE, "STATIC").apply()
                UltraLauncherPrefs.writeWallpaperUri(prefs, wp.uri)
                onApplied()
                dlg.dismiss()
            }.apply {
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(activity.dpPx(4), activity.dpPx(4), activity.dpPx(4), activity.dpPx(4))
                }
            }
            if (firstFocus == null) firstFocus = row
            grid.addView(row)
        }
        list.addView(grid)

        list.addView(sectionText(activity, "Live Video Wallpapers"))
        val liveHolder = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        list.addView(liveHolder)
        scope.launch {
            val files = runCatching { ensureBundledLiveWallpapersExtracted(activity) }.getOrDefault(emptyList())
            files.forEach { f ->
                val uri = Uri.fromFile(f).toString()
                val row = makeRow(activity, f.nameWithoutExtension.replace('_', ' ')) {
                    prefs.edit()
                        .putString(KEY_WALLPAPER_MODE_TYPE, "LIVE")
                        .putString(KEY_ACTIVE_LIVE_WALLPAPER_URI, uri)
                        .apply()
                    onApplied()
                    dlg.dismiss()
                }
                liveHolder.addView(row)
            }
        }

        scroll.addView(list)
        panel.addView(scroll)
        UltraFontApplier.applyRecursively(panel)
        dlg.show()
        firstFocus?.post { firstFocus?.requestFocus() }
    }

    fun showInputSelector(activity: Activity) {
        val (dlg, panel) = modal(activity, 520, 500)
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(12) }
        }
        header.addView(ImageView(activity).apply {
            setImageResource(R.drawable.ic_ultra_hdmi)
            setColorFilter(activity.ultraColor(R.color.ultra_primary), PorterDuff.Mode.SRC_IN)
            layoutParams = LinearLayout.LayoutParams(activity.dpPx(22), activity.dpPx(22)).apply { marginEnd = activity.dpPx(10) }
        })
        header.addView(TextView(activity).apply {
            text = "TV Inputs"
            setTextColor(Color.WHITE)
            textSize = 20f
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (TvInputSourceManager.isHdmiCecEnabled(activity)) {
            header.addView(TextView(activity).apply {
                text = "CEC ON"
                setTextColor(activity.ultraColor(R.color.ultra_emerald))
                textSize = 11f
                background = roundRect(
                    activity,
                    withAlpha(activity.ultraColor(R.color.ultra_emerald), 50),
                    999f,
                    withAlpha(activity.ultraColor(R.color.ultra_emerald), 140),
                    1f
                )
                setPadding(activity.dpPx(10), activity.dpPx(5), activity.dpPx(10), activity.dpPx(5))
            })
        }
        panel.addView(header)

        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        panel.addView(scroll)

        fun populate() {
            list.removeAllViews()
            val showRawIds = TvInputSourceManager.isShowRawInputIdsEnabled(activity)
            val options = runCatching {
                TvInputSourceManager.getAvailableSourceOptions(activity, includePreviousOption = false, includeHidden = false)
            }.getOrDefault(emptyList())

            if (options.isEmpty()) {
                list.addView(makeRow(activity, "No visible inputs") { dlg.dismiss() })
            } else {
                options.forEach { opt ->
                    val rowWrap = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = activity.dpPx(8) }
                    }
                    val mainCard = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        isFocusable = true
                        isClickable = true
                        background = roundRect(activity, activity.ultraColor(R.color.ultra_card_surface), 16f, Color.argb(38, 255, 255, 255), 1f)
                        setPadding(activity.dpPx(16), activity.dpPx(12), activity.dpPx(16), activity.dpPx(12))
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = activity.dpPx(8) }
                    }
                    val lbl = TextView(activity).apply {
                        text = opt.label
                        setTextColor(Color.WHITE)
                        textSize = 14.5f
                        typeface = UltraFontApplier.bodyTypeface(activity, bold = true)
                    }
                    mainCard.addView(lbl)
                    val rawTv = if (showRawIds && !opt.label.equals(opt.id, ignoreCase = true)) {
                        TextView(activity).apply {
                            text = opt.id
                            setTextColor(activity.ultraColor(R.color.ultra_text_secondary))
                            textSize = 11f
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        }.also { mainCard.addView(it) }
                    } else null

                    mainCard.setOnFocusChangeListener { v, f ->
                        v.background = roundRect(
                            activity,
                            if (f) activity.ultraColor(R.color.ultra_white) else activity.ultraColor(R.color.ultra_card_surface),
                            16f,
                            if (f) activity.ultraColor(R.color.ultra_primary) else Color.argb(38, 255, 255, 255),
                            if (f) 2f else 1f
                        )
                        lbl.setTextColor(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else Color.WHITE)
                        rawTv?.setTextColor(if (f) activity.ultraColor(R.color.ultra_text_secondary) else activity.ultraColor(R.color.ultra_text_secondary))
                    }
                    mainCard.setOnClickListener {
                        dlg.dismiss()
                        TvInputSourceManager.launchTvHardwareInput(activity, opt.id)
                    }

                    val editBtn = TextView(activity).apply {
                        text = "Edit"
                        textSize = 12f
                        setTextColor(activity.ultraColor(R.color.ultra_on_surface))
                        gravity = Gravity.CENTER
                        isFocusable = true
                        isClickable = true
                        background = roundRect(activity, activity.ultraColor(R.color.ultra_card_surface), 14f, Color.argb(38, 255, 255, 255), 1f)
                        layoutParams = LinearLayout.LayoutParams(activity.dpPx(58), activity.dpPx(48))
                        setOnFocusChangeListener { v, f ->
                            v.background = roundRect(
                                activity,
                                if (f) Color.WHITE else activity.ultraColor(R.color.ultra_card_surface),
                                14f,
                                if (f) activity.ultraColor(R.color.ultra_primary) else Color.argb(38, 255, 255, 255),
                                if (f) 2f else 1f
                            )
                            (v as TextView).setTextColor(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else activity.ultraColor(R.color.ultra_on_surface))
                        }
                        setOnClickListener {
                            showCustomizeInputDialog(activity, opt) { populate() }
                        }
                    }

                    rowWrap.addView(mainCard)
                    rowWrap.addView(editBtn)
                    list.addView(rowWrap)
                }
            }
            UltraFontApplier.applyRecursively(list)
        }

        populate()

        val footer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = activity.dpPx(12) }
        }
        footer.addView(makePill(activity, "Close") { dlg.dismiss() })
        panel.addView(footer)

        UltraFontApplier.applyRecursively(panel)
        dlg.show()
    }

    private fun showCustomizeInputDialog(
        activity: Activity,
        option: TvInputSourceOption,
        onUpdated: () -> Unit
    ) {
        val (dlg, panel) = modal(activity, 460)
        val existingMeta = TvInputSourceManager.getCustomInputMeta(activity, option.id)
        panel.addView(titleText(activity, "Customize ${option.label}"))

        val input = EditText(activity).apply {
            setText(existingMeta?.customName ?: option.label)
            hint = "Port Name"
            setHintTextColor(activity.ultraColor(R.color.ultra_outline))
            setTextColor(Color.WHITE)
            textSize = 14f
            isSingleLine = true
            background = roundRect(activity, activity.ultraColor(R.color.ultra_tile_off), 14f, Color.argb(40, 255, 255, 255), 1f)
            setPadding(activity.dpPx(14), activity.dpPx(12), activity.dpPx(14), activity.dpPx(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(16) }
        }
        panel.addView(input)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val resetBtn = makePill(activity, "Reset") {
            TvInputSourceManager.setCustomInputAlias(activity, option.id, "", "hdmi")
            onUpdated()
            dlg.dismiss()
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = activity.dpPx(8)
        }
        val hideBtn = TextView(activity).apply {
            text = "Hide"
            setTextColor(activity.ultraColor(R.color.ultra_status_error))
            textSize = 13f
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            background = roundRect(activity, activity.ultraColor(R.color.ultra_card_subtle), 999f, Color.argb(140, 239, 68, 68), 1f)
            setPadding(activity.dpPx(16), activity.dpPx(10), activity.dpPx(16), activity.dpPx(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, activity.dpPx(40))
            setOnClickListener {
                TvInputSourceManager.setInputHidden(activity, option.id, true)
                onUpdated()
                dlg.dismiss()
            }
        }
        val spacer = View(activity).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }
        val cancelBtn = makePill(activity, "Cancel") { dlg.dismiss() }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = activity.dpPx(8)
        }
        val saveBtn = TextView(activity).apply {
            text = "Save"
            setTextColor(activity.ultraColor(R.color.ultra_on_focus_white))
            textSize = 13f
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            background = roundRect(activity, activity.ultraColor(R.color.ultra_primary), 999f)
            setPadding(activity.dpPx(18), activity.dpPx(10), activity.dpPx(18), activity.dpPx(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, activity.dpPx(40))
            setOnClickListener {
                TvInputSourceManager.setCustomInputAlias(
                    activity,
                    option.id,
                    input.text?.toString()?.trim().orEmpty(),
                    existingMeta?.iconKey ?: option.iconKey
                )
                onUpdated()
                dlg.dismiss()
            }
        }
        btnRow.addView(resetBtn)
        btnRow.addView(hideBtn)
        btnRow.addView(spacer)
        btnRow.addView(cancelBtn)
        btnRow.addView(saveBtn)
        panel.addView(btnRow)

        UltraFontApplier.applyRecursively(panel)
        dlg.show()
    }

    fun showSearchDialog(
        activity: Activity,
        allApps: List<UltraAppItem>,
        onLaunchApp: (UltraAppItem) -> Unit,
        onSearchWeb: (String) -> Unit,
        onSearchYouTube: (String) -> Unit
    ) {
        val (dlg, panel) = modal(activity, 520)
        panel.addView(titleText(activity, "Search"))

        val input = EditText(activity).apply {
            hint = "Search apps, web, or YouTube"
            setHintTextColor(activity.ultraColor(R.color.ultra_outline))
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 14f
            isSingleLine = true
            setBackgroundResource(R.drawable.ultra_card_selector)
            setPadding(activity.dpPx(14), activity.dpPx(12), activity.dpPx(14), activity.dpPx(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(12) }
        }
        panel.addView(input)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val appBtn = makePill(activity, "Find App") {
            val q = input.text?.toString()?.trim().orEmpty().lowercase()
            val match = allApps.firstOrNull { it.title.lowercase().contains(q) }
            if (match != null) {
                dlg.dismiss()
                onLaunchApp(match)
            } else {
                Toast.makeText(activity, "No matching app", Toast.LENGTH_SHORT).show()
            }
        }
        val ytBtn = makePill(activity, "YouTube") {
            val q = input.text?.toString()?.trim().orEmpty()
            if (q.isNotEmpty()) { dlg.dismiss(); onSearchYouTube(q) }
        }
        val webBtn = makePill(activity, "Web") {
            val q = input.text?.toString()?.trim().orEmpty()
            if (q.isNotEmpty()) { dlg.dismiss(); onSearchWeb(q) }
        }
        (appBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = activity.dpPx(8)
        (ytBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = activity.dpPx(8)
        btnRow.addView(appBtn)
        btnRow.addView(ytBtn)
        btnRow.addView(webBtn)
        panel.addView(btnRow)

        UltraFontApplier.applyRecursively(panel)
        dlg.show()
        input.post { input.requestFocus() }
    }

    fun showSleepTimerDialog(
        activity: Activity,
        prefs: SharedPreferences,
        onTimerUpdated: () -> Unit
    ) {
        val (dlg, panel) = modal(activity, 380)
        panel.addView(titleText(activity, "Sleep Timer"))
        listOf(
            "Off" to 0,
            "15 min" to 15,
            "30 min" to 30,
            "60 min" to 60,
            "90 min" to 90,
            "120 min" to 120
        ).forEach { (label, mins) ->
            panel.addView(makeRow(activity, label) {
                val endMs = if (mins <= 0) 0L else System.currentTimeMillis() + mins * 60_000L
                UltraLauncherPrefs.writeSleepTimerEndMs(prefs, endMs)
                onTimerUpdated()
                dlg.dismiss()
            })
        }
        UltraFontApplier.applyRecursively(panel)
        dlg.show()
    }

    fun showAmbientOverlay(activity: Activity, overlayHost: FrameLayout, onExit: () -> Unit) {
        overlayHost.removeAllViews()
        overlayHost.visibility = View.VISIBLE

        val container = FrameLayout(activity).apply {
            setBackgroundColor(activity.ultraColor(R.color.ultra_ambient_bg))
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener {
                overlayHost.removeAllViews()
                overlayHost.visibility = View.GONE
                onExit()
            }
            setOnKeyListener { _, _, event ->
                if (event.action == KeyEvent.ACTION_DOWN) {
                    overlayHost.removeAllViews()
                    overlayHost.visibility = View.GONE
                    onExit()
                    true
                } else false
            }
        }
        val clockBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        clockBox.addView(TextView(activity).apply {
            text = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())
            setTextColor(activity.ultraColor(R.color.ultra_focus_white))
            textSize = 92f
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
        })
        clockBox.addView(TextView(activity).apply {
            text = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
            setTextColor(activity.ultraColor(R.color.ultra_outline))
            textSize = 20f
            tag = "font_display"
        })
        container.addView(
            clockBox,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        overlayHost.addView(container, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        UltraFontApplier.applyRecursively(container)
        UltraMotionEngine.animateModalPopIn(clockBox)
        container.post { container.requestFocus() }
    }

    fun showScreenTimeSummary(activity: Activity, allApps: List<UltraAppItem>) {
        val (dlg, panel) = modal(activity, 460)
        panel.addView(titleText(activity, "Recent Activity"))
        val top = allApps.filter { it.lastUsedMs > 0L }.sortedByDescending { it.lastUsedMs }.take(6)
        if (top.isEmpty()) {
            panel.addView(makeRow(activity, "No launches recorded yet") { dlg.dismiss() })
        } else {
            val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
            top.forEach { app ->
                panel.addView(makeRow(activity, "${app.title}  •  ${fmt.format(Date(app.lastUsedMs))}") { dlg.dismiss() })
            }
        }
        UltraFontApplier.applyRecursively(panel)
        dlg.show()
    }

    /**
     * Full-screen pure Kotlin + Android Views About screen matching `RnaTvAboutScreen.kt` 1:1.
     */
    fun showAboutDialog(activity: Activity) {
        val dlg = Dialog(activity, R.style.UltraDialogTheme)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val flavorLabel = if (BuildConfig.IS_FDROID) "F-Droid" else "GitHub"

        val root = FrameLayout(activity).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    activity.ultraColor(R.color.ultra_about_bg_top),
                    activity.ultraColor(R.color.ultra_about_bg_mid),
                    activity.ultraColor(R.color.ultra_about_bg_top)
                )
            )
        }

        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dpPx(42), activity.dpPx(28), activity.dpPx(42), activity.dpPx(28))
        }

        // Header: Circular Back Button + Logo + Title + Version Subtitle
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(18) }
        }
        val backBtn = FrameLayout(activity).apply {
            isFocusable = true
            isClickable = true
            val sz = activity.dpPx(48)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = activity.dpPx(14) }
            background = roundRect(activity, activity.ultraColor(R.color.ultra_card_surface), 999f, Color.argb(46, 255, 255, 255), 1f)
            val ic = ImageView(activity).apply {
                setImageResource(R.drawable.ic_ultra_back)
                setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
                val icSz = activity.dpPx(22)
                layoutParams = FrameLayout.LayoutParams(icSz, icSz, Gravity.CENTER)
            }
            addView(ic)
            setOnFocusChangeListener { v, f ->
                v.background = roundRect(activity, if (f) Color.WHITE else activity.ultraColor(R.color.ultra_card_surface), 999f, if (f) Color.WHITE else Color.argb(46, 255, 255, 255), if (f) 2f else 1f)
                ic.setColorFilter(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else Color.WHITE, PorterDuff.Mode.SRC_IN)
                UltraMotionEngine.animateFocusScale(v, f, 1.04f)
            }
            setOnClickListener { dlg.dismiss() }
        }
        header.addView(backBtn)
        header.addView(ImageView(activity).apply {
            setImageResource(R.drawable.ic_launcher_foreground_img)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val sz = activity.dpPx(54)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = activity.dpPx(14) }
        })
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(activity).apply {
            text = "RNA. TV"
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 28f
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
        })
        titleCol.addView(TextView(activity).apply {
            text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • $flavorLabel • frosty-sys"
            setTextColor(activity.ultraColor(R.color.ultra_primary))
            textSize = 13f
        })
        header.addView(titleCol)
        col.addView(header)

        // 3×2 Link Cards Grid
        val linkGrid = GridLayout(activity).apply {
            columnCount = 3
            useDefaultMargins = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(14) }
        }
        val links = listOf(
            AboutLinkSpec("Website", "frosty-sys.github.io/rnatv", R.drawable.ic_ultra_browser, R.color.ultra_primary, RNA_WEBSITE_URL),
            AboutLinkSpec("GitHub Repository", "github.com/frosty-sys/rnatv", R.drawable.ic_ultra_devices, R.color.ultra_tertiary, RNA_GITHUB_URL),
            AboutLinkSpec("Releases & APKs", "SHA-256 verified downloads", R.drawable.ic_ultra_wallpaper, R.color.ultra_emerald, RNA_RELEASES_URL),
            AboutLinkSpec("Help Center", "Full guides & documentation", R.drawable.ic_ultra_search, R.color.ultra_primary, RNA_HELP_URL),
            AboutLinkSpec("Report an Issue", "GitHub Bug & Feature Tracker", R.drawable.ic_ultra_settings, R.color.ultra_amber, RNA_ISSUES_URL),
            AboutLinkSpec("Security Policy", "Disclosure & hardening notes", R.drawable.ic_ultra_tune, R.color.ultra_coral, RNA_SECURITY_URL)
        )
        links.forEach { link ->
            val accent = activity.ultraColor(link.accentColorRes)
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isClickable = true
                background = roundRect(activity, activity.ultraColor(R.color.ultra_about_link_bg), 16f, withAlpha(accent, 90), 1f)
                setPadding(activity.dpPx(14), 0, activity.dpPx(14), 0)
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = activity.dpPx(68)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(activity.dpPx(5), activity.dpPx(5), activity.dpPx(5), activity.dpPx(5))
                }
            }
            val ic = ImageView(activity).apply {
                setImageResource(link.iconRes)
                setColorFilter(accent, PorterDuff.Mode.SRC_IN)
                layoutParams = LinearLayout.LayoutParams(activity.dpPx(22), activity.dpPx(22)).apply { marginEnd = activity.dpPx(12) }
            }
            val txtCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val t = TextView(activity).apply {
                text = link.title
                setTextColor(Color.WHITE)
                textSize = 13.5f
                maxLines = 1
                typeface = UltraFontApplier.bodyTypeface(activity, bold = true)
            }
            val d = TextView(activity).apply {
                text = link.detail
                setTextColor(activity.ultraColor(R.color.ultra_text_secondary))
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            txtCol.addView(t); txtCol.addView(d)
            card.addView(ic); card.addView(txtCol)
            card.setOnFocusChangeListener { v, f ->
                v.background = roundRect(activity, if (f) Color.WHITE else activity.ultraColor(R.color.ultra_about_link_bg), 16f, if (f) Color.WHITE else withAlpha(accent, 90), if (f) 2f else 1f)
                ic.setColorFilter(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else accent, PorterDuff.Mode.SRC_IN)
                t.setTextColor(if (f) activity.ultraColor(R.color.ultra_on_focus_white) else Color.WHITE)
                d.setTextColor(if (f) activity.ultraColor(R.color.ultra_switch_track_off) else activity.ultraColor(R.color.ultra_text_secondary))
                UltraMotionEngine.animateFocusScale(v, f, 1.02f)
            }
            card.setOnClickListener { openAboutUrl(activity, link.url) }
            linkGrid.addView(card)
        }
        col.addView(linkGrid)

        // 4 Info Sections (matching RnaTvAboutScreen.kt)
        col.addView(
            makeAboutInfoSection(
                activity,
                "Project & Creator",
                "• Application: RNA. TV (com.frostysys.rnatv)\n" +
                    "• Version: ${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE}, $flavorLabel)\n" +
                    "• Creator & Maintainer: frosty-sys (FrostySYS)\n" +
                    "• Source Repository: https://github.com/frosty-sys/rnatv\n" +
                    "• Official Website: https://frosty-sys.github.io/rnatv/\n" +
                    "• Companion Failsafe: RNA Plugin (com.frostysys.rnaplugin) — pure Java, zero external dependencies\n" +
                    "• Target Platform: Android 6.0+ (API 23–36), Android TV / Google TV / Fire TV / Phones & Tablets"
            )
        )
        col.addView(
            makeAboutInfoSection(
                activity,
                "Architecture & Privacy",
                "• Dual Launcher Engine: Standard Jetpack Compose Material 3 Expressive UI + optional native View Ultra Lite Mode\n" +
                    "• Built-in Suite: 6-Tab Adblock/PiP Browser, RNA. AI & Free Router, Autonomous Agent, File Explorer (SMB/FTP/LAN), Triggers & Macros, Key Remapper, Wireless ADB, Web Companion (:49215), Xbox/PPSSPP Gamepad Bridge, Screen Recorder, Parental Controls, Screen Time, Slideshow, Ambient Mode, and RNA TV Keyboard IME\n" +
                    "• Security Hardening: Direct Android Keystore AES-256-GCM encryption (StrongBox → TEE fallback), cloud backup disabled (allowBackup=false), 6-character rotating pairing codes with on-TV approval, 256-bit bearer tokens, strict HTTPS + SHA-256/signing-cert update verification, fail-closed WebView SSL, and password-field privacy in IME & Accessibility\n" +
                    "• Zero Tracking: No analytics, no ads, no third-party telemetry, no hidden cloud sync"
            )
        )
        col.addView(
            makeAboutInfoSection(
                activity,
                "Open-Source Libraries & Credits",
                "• Jetpack Compose, Material 3, AndroidX Core / Lifecycle / Activity / WebKit / Room / RecyclerView — Apache License 2.0\n" +
                    "• Kotlin Coroutines & Standard Library — Apache License 2.0\n" +
                    "• OkHttp, Retrofit & Logging Interceptor (Square) — Apache License 2.0\n" +
                    "• Moshi JSON (Square) — Apache License 2.0\n" +
                    "• Coil Image Loading — Apache License 2.0\n" +
                    "• SMBJ (hierynomus) — Apache License 2.0\n" +
                    "• Special thanks to the open-source Android TV community and contributors"
            )
        )
        col.addView(
            makeAboutInfoSection(
                activity,
                "License — GNU General Public License v3.0 (GPL-3.0)",
                "Copyright (C) frosty-sys (FrostySYS) & RNA. TV Contributors.\n\n" +
                    "This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.\n\n" +
                    "This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.\n\n" +
                    "Complete corresponding source code archives and SHA-256 checksums (SHA256SUMS.txt) are published alongside every release at github.com/frosty-sys/rnatv/releases."
            )
        )

        scroll.addView(col)
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        dlg.setContentView(root)
        dlg.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        UltraFontApplier.applyRecursively(root)
        dlg.show()
        backBtn.post { backBtn.requestFocus() }
    }

    private data class AboutLinkSpec(
        val title: String,
        val detail: String,
        @DrawableRes val iconRes: Int,
        @ColorRes val accentColorRes: Int,
        val url: String
    )

    private fun makeAboutInfoSection(activity: Activity, title: String, body: String): View {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = true
            background = roundRect(activity, activity.ultraColor(R.color.ultra_about_info_bg), 18f, Color.argb(32, 255, 255, 255), 1f)
            setPadding(activity.dpPx(20), activity.dpPx(16), activity.dpPx(20), activity.dpPx(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(14) }
            setOnFocusChangeListener { v, f ->
                v.background = roundRect(
                    activity,
                    if (f) activity.ultraColor(R.color.ultra_surface_container_high) else activity.ultraColor(R.color.ultra_about_info_bg),
                    18f,
                    if (f) activity.ultraColor(R.color.ultra_primary) else Color.argb(32, 255, 255, 255),
                    if (f) 2f else 1f
                )
            }
        }
        card.addView(TextView(activity).apply {
            text = title
            setTextColor(activity.ultraColor(R.color.ultra_primary))
            textSize = 14f
            typeface = UltraFontApplier.bodyTypeface(activity, bold = true)
            setPadding(0, 0, 0, activity.dpPx(8))
        })
        card.addView(TextView(activity).apply {
            text = body
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 12.5f
            setLineSpacing(0f, 1.32f)
        })
        return card
    }

    private fun openAboutUrl(activity: Activity, url: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Throwable) {
            Toast.makeText(activity, url, Toast.LENGTH_LONG).show()
        }
    }

    private fun titleText(activity: Activity, t: String) = TextView(activity).apply {
        text = t
        setTextColor(activity.ultraColor(R.color.ultra_on_surface))
        textSize = 20f
        tag = "font_display"
        typeface = UltraFontApplier.displayTypeface(context, bold = true)
        setPadding(activity.dpPx(4), 0, 0, activity.dpPx(12))
    }

    private fun sectionText(activity: Activity, t: String) = TextView(activity).apply {
        text = t
        setTextColor(activity.ultraColor(R.color.ultra_primary))
        textSize = 12.5f
        tag = "font_display"
        typeface = UltraFontApplier.displayTypeface(context, bold = true)
        setPadding(activity.dpPx(4), activity.dpPx(10), 0, activity.dpPx(6))
    }

    private fun makeRow(activity: Activity, label: String, onClick: () -> Unit) = TextView(activity).apply {
        text = label
        setTextColor(activity.ultraColor(R.color.ultra_on_surface))
        textSize = 13.5f
        isFocusable = true
        isClickable = true
        setBackgroundResource(R.drawable.ultra_card_selector)
        setPadding(activity.dpPx(16), activity.dpPx(12), activity.dpPx(16), activity.dpPx(12))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = activity.dpPx(8) }
        setOnFocusChangeListener { v, f -> UltraMotionEngine.animateFocusScale(v, f, 1.02f) }
        setOnClickListener { onClick() }
    }

    private fun makePill(activity: Activity, label: String, onClick: () -> Unit) = TextView(activity).apply {
        text = label
        setTextColor(activity.ultraColor(R.color.ultra_on_surface))
        textSize = 13f
        isFocusable = true
        isClickable = true
        gravity = Gravity.CENTER
        setBackgroundResource(R.drawable.ultra_pill_selector)
        setPadding(activity.dpPx(18), activity.dpPx(10), activity.dpPx(18), activity.dpPx(10))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, activity.dpPx(40))
        setOnFocusChangeListener { v, f ->
            (v as TextView).setTextColor(
                if (f) v.ultraColor(R.color.ultra_on_focus_white) else v.ultraColor(R.color.ultra_on_surface)
            )
            UltraMotionEngine.animateFocusScale(v, f, 1.04f)
        }
        setOnClickListener { onClick() }
    }
}
