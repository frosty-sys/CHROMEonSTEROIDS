package com.frostysys.ui.tv.ultralite

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.frostysys.BuildConfig
import com.frostysys.R
import com.frostysys.ui.tv.KEY_ACTIVE_LIVE_WALLPAPER_URI
import com.frostysys.ui.tv.KEY_WALLPAPER_MODE_TYPE
import com.frostysys.ui.tv.RnaWallpaperRepository
import com.frostysys.ui.tv.TvInputSourceManager
import com.frostysys.ui.tv.ensureBundledLiveWallpapersExtracted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Companion dialogs & full-screen overlays for Ultra-Lite Mode:
 * Wallpaper Gallery, HDMI Input Selector, Quick Search, Sleep Timer,
 * Ambient Screensaver Overlay, Screen Time Summary, and About RNA. TV.
 */
object UltraOverlaysAndDialogs {

    private fun modal(activity: Activity, widthDp: Int, heightDp: Int = 0): Pair<Dialog, LinearLayout> {
        val dlg = Dialog(activity, R.style.UltraDialogTheme)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val backdrop = FrameLayout(activity).apply {
            setBackgroundColor(activity.ultraColor(R.color.ultra_scrim_modal))
            setOnClickListener { dlg.dismiss() }
        }
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.ultra_dialog_bg)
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

        val staticHeader = sectionText(activity, "Static Wallpapers")
        list.addView(staticHeader)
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
        val options = runCatching {
            TvInputSourceManager.getAvailableSourceOptions(activity, includePreviousOption = false)
        }.getOrDefault(emptyList())

        val (dlg, panel) = modal(activity, 420)
        panel.addView(titleText(activity, "Inputs"))
        if (options.isEmpty()) {
            panel.addView(makeRow(activity, "No external inputs detected") { dlg.dismiss() })
        } else {
            options.forEach { opt ->
                panel.addView(makeRow(activity, opt.label) {
                    dlg.dismiss()
                    TvInputSourceManager.launchTvHardwareInput(activity, opt.id)
                })
            }
        }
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

    fun showAboutDialog(activity: Activity) {
        val (dlg, panel) = modal(activity, 520)
        val flavor = if (BuildConfig.IS_FDROID) "F-Droid" else "GitHub"
        panel.addView(titleText(activity, "RNA. TV"))

        val info = TextView(activity).apply {
            text = "Version ${BuildConfig.VERSION_NAME} ($flavor) • Ultra-Lite XML Engine\n" +
                "Created by FrostySYS (frosty-sys)\n\n" +
                "Open-source Android TV launcher built with Kotlin, Android Views, " +
                "and Material 3 Expressive design tokens.\n\n" +
                "Licenses: Apache 2.0, MIT (OkHttp, Retrofit, Moshi, Coil, SMBJ)"
            setTextColor(activity.ultraColor(R.color.ultra_on_surface_variant))
            textSize = 13.5f
            setLineSpacing(0f, 1.3f)
            setPadding(activity.dpPx(4), 0, activity.dpPx(4), activity.dpPx(16))
        }
        panel.addView(info)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val ghBtn = makePill(activity, "GitHub") {
            runCatching {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/frosty-sys/rnatv")))
            }
        }
        (ghBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = activity.dpPx(8)
        val closeBtn = makePill(activity, "Close") { dlg.dismiss() }
        btnRow.addView(ghBtn)
        btnRow.addView(closeBtn)
        panel.addView(btnRow)

        UltraFontApplier.applyRecursively(panel)
        dlg.show()
        closeBtn.post { closeBtn.requestFocus() }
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
        setOnFocusChangeListener { v, f -> UltraMotionEngine.animateFocusScale(v, f, 1.03f) }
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
            UltraMotionEngine.animateFocusScale(v, f, 1.05f)
        }
        setOnClickListener { onClick() }
    }
}
