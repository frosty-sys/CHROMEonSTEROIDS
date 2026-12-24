package com.frostysys.ui.tv.ultralite

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Environment
import android.os.StatFs
import androidx.annotation.ColorRes
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.ui.MainViewModel
import com.frostysys.ui.tv.KEY_CONTROL_APP_ICON_SHAPE
import com.frostysys.ui.tv.KEY_YOUTUBE_SEARCH_BAR_ENABLED
import com.frostysys.ui.tv.TvAppIconShape
import com.frostysys.ui.tv.TvSmartRecommendationsEngine
import com.frostysys.util.RealWatchNextProgram
import com.frostysys.util.TvWatchNextHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Android View Home Tab matching GoogleTvLauncherScreen.kt bottom-anchored spatial hierarchy:
 * 1. Continue Watching Shelf
 * 2. Home Widgets Strip (Clock/Date, RAM, Storage)
 * 3. YouTube Search Bar (with IME bottom-padding shift 22dp -> 256dp)
 * 4. Recent Apps Row
 * 5. Smart Time-of-Day Picks
 * 6. Translucent Favorites Dock (1-Row / 2-Row + trailing + Add / Create / Manager actions + Live Move Mode)
 */
class UltraHomeController(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val sharedPool: RecyclerView.RecycledViewPool,
    private val onLaunchApp: (UltraAppItem) -> Unit,
    private val onAppLongClick: (UltraAppItem, View) -> Unit,
    private val onOpenYoutubeSearch: (String) -> Unit,
    private val onLaunchWatchNext: (RealWatchNextProgram) -> Unit,
    private val onOpenAddApps: () -> Unit,
    private val onOpenAllApps: () -> Unit,
    private val onOpenControlPanel: () -> Unit,
    private val onSaveFavoritesOrder: (List<UltraAppItem>) -> Unit
) {
    private var rootScroll: ScrollView? = null
    private var bottomContent: LinearLayout? = null
    private var moveModeBanner: TextView? = null
    private var favoritesRv: RecyclerView? = null

    var favoritesAdapter: UltraAppAdapter? = null
        private set
    private var recentsAdapter: UltraAppAdapter? = null
    private var smartAdapter: UltraAppAdapter? = null
    private var continueAdapter: ContinueAdapter? = null

    private var favoriteItems: List<UltraAppItem> = emptyList()
    private var recentItems: List<UltraAppItem> = emptyList()
    private var smartItems: List<UltraAppItem> = emptyList()
    private var continueItems: List<RealWatchNextProgram> = emptyList()

    fun getCurrentShape(): TvAppIconShape =
        TvAppIconShape.fromId(prefs.getString(KEY_CONTROL_APP_ICON_SHAPE, TvAppIconShape.CIRCLE.id))

    fun getFirstFocusable(): View? = favoritesRv

    fun buildView(): View {
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            clipChildren = false
            clipToPadding = false
        }
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            clipChildren = false
            clipToPadding = false
            setPadding(
                context.dpPx(28),
                context.dpPx(12),
                context.dpPx(28),
                context.dpPx(22)
            )
        }
        rootScroll = scroll
        bottomContent = inner
        scroll.addView(
            inner,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        populateSections()
        return scroll
    }

    fun rebuild() {
        populateSections()
    }

    fun updateData(
        favorites: List<UltraAppItem>,
        recents: List<UltraAppItem>,
        smart: List<UltraAppItem>,
        continueWatching: List<RealWatchNextProgram>
    ) {
        favoriteItems = favorites
        recentItems = recents
        smartItems = smart
        continueItems = continueWatching
        val shape = getCurrentShape()
        val showLabels = UltraLauncherPrefs.readShowAppLabels(prefs)
        favoritesAdapter?.submit(favorites, shape, showLabels)
        recentsAdapter?.submit(recents, shape, true)
        smartAdapter?.submit(smart, shape, true)
        continueAdapter?.submit(continueWatching)
    }

    fun enterMoveMode(packageName: String) {
        favoritesAdapter?.enterMoveMode(packageName)
    }

    fun exitMoveModeIfActive(): Boolean {
        val active = favoritesAdapter?.moveModePackage != null
        if (active) favoritesAdapter?.exitMoveMode(commit = true)
        return active
    }

    private fun populateSections() {
        val inner = bottomContent ?: return
        inner.removeAllViews()
        val shape = getCurrentShape()
        val showLabels = UltraLauncherPrefs.readShowAppLabels(prefs)

        // Move mode banner
        val banner = TextView(context).apply {
            text = "Move Mode — Use ◄ / ► to reorder, OK to save, BACK to cancel"
            setTextColor(context.ultraColor(R.color.ultra_on_focus_white))
            textSize = 12f
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            setBackgroundResource(R.drawable.ultra_pill_selector)
            background.setTint(context.ultraColor(R.color.ultra_amber))
            setPadding(context.dpPx(16), context.dpPx(8), context.dpPx(16), context.dpPx(8))
            visibility = if (favoritesAdapter?.moveModePackage != null) View.VISIBLE else View.GONE
        }
        moveModeBanner = banner
        inner.addView(banner, wrapLP(bottom = 10))

        // 1. Continue Watching Shelf
        if (TvWatchNextHelper.isContinueWatchingEnabled(context) && continueItems.isNotEmpty()) {
            inner.addView(sectionLabel("Continue Watching"))
            val cwRv = horizontalRv().apply {
                continueAdapter = ContinueAdapter(continueItems, onLaunchWatchNext)
                adapter = continueAdapter
            }
            inner.addView(cwRv, matchHeightLP(96, bottom = 10))
        }

        // 2. Home Widgets Strip
        if (UltraLauncherPrefs.readShowWidgetsStrip(prefs)) {
            inner.addView(buildWidgetsStrip(), wrapLP(bottom = 12))
        }

        // 3. YouTube Search Bar (with animated IME bottom-padding shift)
        if (prefs.getBoolean(KEY_YOUTUBE_SEARCH_BAR_ENABLED, false)) {
            inner.addView(buildYoutubeSearchBar(), matchWidthLP(bottom = 12))
        }

        // 4. Recent Apps Row
        if (prefs.getBoolean(MainViewModel.KEY_SHOW_RECENT_APPS_ROW, false) && recentItems.isNotEmpty()) {
            inner.addView(sectionLabel("Recent"))
            val rv = horizontalRv().apply {
                recentsAdapter = UltraAppAdapter(
                    items = recentItems.toMutableList(),
                    iconShape = shape,
                    isDockMode = true,
                    showLabels = true,
                    onClick = onLaunchApp,
                    onLongClick = onAppLongClick
                )
                adapter = recentsAdapter
            }
            inner.addView(rv, matchHeightLP(if (shape.isWideBanner) 118 else 108, bottom = 10))
        }

        // 5. Smart Time-of-Day Picks
        if (TvSmartRecommendationsEngine.isEnabled(context) && smartItems.isNotEmpty()) {
            inner.addView(sectionLabel("Smart Picks"))
            val rv = horizontalRv().apply {
                smartAdapter = UltraAppAdapter(
                    items = smartItems.toMutableList(),
                    iconShape = shape,
                    isDockMode = true,
                    showLabels = true,
                    onClick = onLaunchApp,
                    onLongClick = onAppLongClick
                )
                adapter = smartAdapter
            }
            inner.addView(rv, matchHeightLP(if (shape.isWideBanner) 118 else 108, bottom = 10))
        }

        // 6. Translucent Favorites Dock Shelf
        val singleRow = prefs.getBoolean(MainViewModel.KEY_SINGLE_ROW_HOME_APPS, true)
        val dockShell = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.ultra_dock_bg)
            clipChildren = false
            clipToPadding = false
            setPadding(context.dpPx(16), context.dpPx(12), context.dpPx(16), context.dpPx(12))
        }

        val favRv = RecyclerView(context).apply {
            setHasFixedSize(true)
            itemAnimator = null
            clipChildren = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setRecycledViewPool(sharedPool)
            layoutManager = if (singleRow) {
                LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            } else {
                GridLayoutManager(context, 2, GridLayoutManager.HORIZONTAL, false)
            }
            favoritesAdapter = UltraAppAdapter(
                items = favoriteItems.toMutableList(),
                iconShape = shape,
                isDockMode = true,
                showLabels = showLabels,
                onClick = onLaunchApp,
                onLongClick = onAppLongClick,
                onMoveCommitted = onSaveFavoritesOrder,
                onMoveModeChanged = { pkg ->
                    moveModeBanner?.visibility = if (pkg != null) View.VISIBLE else View.GONE
                }
            )
            adapter = favoritesAdapter
        }
        favoritesRv = favRv
        val tileRowH = if (shape.isWideBanner) 112 else 104
        val dockH = if (singleRow) tileRowH else (tileRowH * 2 + 8)
        dockShell.addView(favRv, LinearLayout.LayoutParams(0, context.dpPx(dockH), 1f))

        // Trailing Dock Action Buttons (+ Add, All Apps, Controls)
        val actionsCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(context.dpPx(10), 0, 0, 0)
        }
        actionsCol.addView(makeDockCircleBtn(R.drawable.ic_ultra_add, "Add apps") { onOpenAddApps() })
        actionsCol.addView(
            makeDockCircleBtn(R.drawable.ic_ultra_apps, "All apps") { onOpenAllApps() },
            LinearLayout.LayoutParams(context.dpPx(42), context.dpPx(42)).apply { topMargin = context.dpPx(6) }
        )
        actionsCol.addView(
            makeDockCircleBtn(R.drawable.ic_ultra_tune, "Controls") { onOpenControlPanel() },
            LinearLayout.LayoutParams(context.dpPx(42), context.dpPx(42)).apply { topMargin = context.dpPx(6) }
        )
        dockShell.addView(actionsCol)
        inner.addView(dockShell, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        UltraFontApplier.applyRecursively(inner)
    }

    private fun buildWidgetsStrip(): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dateText = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date())
        row.addView(makeWidgetChip(dateText, R.color.ultra_primary))

        val ramText = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val freeMb = mi.availMem / (1024 * 1024)
            "RAM ${freeMb} MB"
        }.getOrDefault("RAM")
        row.addView(makeWidgetChip(ramText, R.color.ultra_emerald))

        val storageText = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = (stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0))
            String.format(Locale.US, "%.1f GB Free", freeGb)
        }.getOrDefault("Storage")
        row.addView(makeWidgetChip(storageText, R.color.ultra_amber))
        return row
    }

    private fun makeWidgetChip(label: String, @ColorRes accentColorRes: Int): TextView = TextView(context).apply {
        text = label
        setTextColor(context.ultraColor(accentColorRes))
        textSize = 11.5f
        tag = "font_mono"
        includeFontPadding = false
        setBackgroundResource(R.drawable.ultra_glass_pill_selector)
        setPadding(context.dpPx(12), context.dpPx(6), context.dpPx(12), context.dpPx(6))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = context.dpPx(8) }
    }

    private fun buildYoutubeSearchBar(): View {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.ultra_capsule_bg)
            setPadding(context.dpPx(14), context.dpPx(6), context.dpPx(8), context.dpPx(6))
        }
        val dot = View(context).apply {
            setBackgroundResource(R.drawable.ultra_pill_selector)
            background.setTint(context.ultraColor(R.color.ultra_youtube_red))
        }
        bar.addView(dot, LinearLayout.LayoutParams(context.dpPx(10), context.dpPx(10)).apply { marginEnd = context.dpPx(10) })

        val input = EditText(context).apply {
            hint = "Search YouTube"
            setHintTextColor(context.ultraColor(R.color.ultra_outline))
            setTextColor(context.ultraColor(R.color.ultra_on_surface))
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            textSize = 13.5f
            setOnFocusChangeListener { _, hasFocus ->
                val targetPad = context.dpPx(if (hasFocus) 256 else 22)
                bottomContent?.let { UltraMotionEngine.animateBottomPadding(it, targetPad) }
            }
            setOnEditorActionListener { tv, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_GO) {
                    val q = tv.text?.toString()?.trim().orEmpty()
                    if (q.isNotEmpty()) onOpenYoutubeSearch(q)
                    true
                } else false
            }
        }
        bar.addView(input, LinearLayout.LayoutParams(0, context.dpPx(38), 1f))

        val goBtn = TextView(context).apply {
            text = "Search"
            setTextColor(context.ultraColor(R.color.ultra_on_surface))
            textSize = 12f
            isFocusable = true
            isClickable = true
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.ultra_capsule_btn_selector)
            setPadding(context.dpPx(14), context.dpPx(6), context.dpPx(14), context.dpPx(6))
            setOnFocusChangeListener { v, f -> applyUltraCapsuleFocusStyle(v, f) }
            setOnClickListener {
                val q = input.text?.toString()?.trim().orEmpty()
                if (q.isNotEmpty()) onOpenYoutubeSearch(q)
            }
        }
        bar.addView(goBtn)
        return bar
    }

    private fun makeDockCircleBtn(iconRes: Int, desc: String, onClick: () -> Unit): ImageView =
        ImageView(context).apply {
            setImageResource(iconRes)
            contentDescription = desc
            isFocusable = true
            isClickable = true
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(context.dpPx(10), context.dpPx(10), context.dpPx(10), context.dpPx(10))
            setBackgroundResource(R.drawable.ultra_glass_pill_selector)
            setColorFilter(context.ultraColor(R.color.ultra_on_surface))
            layoutParams = LinearLayout.LayoutParams(context.dpPx(42), context.dpPx(42))
            setOnFocusChangeListener { v, hasFocus -> applyUltraCapsuleFocusStyle(v, hasFocus) }
            setOnClickListener { onClick() }
        }

    private fun horizontalRv(): RecyclerView = RecyclerView(context).apply {
        setHasFixedSize(true)
        itemAnimator = null
        clipChildren = false
        clipToPadding = false
        overScrollMode = View.OVER_SCROLL_NEVER
        setRecycledViewPool(sharedPool)
        layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
    }

    private fun sectionLabel(title: String): TextView = TextView(context).apply {
        text = title
        setTextColor(context.ultraColor(R.color.ultra_on_surface_variant))
        textSize = 12.5f
        tag = "font_display"
        typeface = UltraFontApplier.displayTypeface(context, bold = true)
        includeFontPadding = false
        setPadding(context.dpPx(4), context.dpPx(4), 0, context.dpPx(6))
    }

    private fun wrapLP(bottom: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = context.dpPx(bottom) }

    private fun matchWidthLP(bottom: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = context.dpPx(bottom) }

    private fun matchHeightLP(heightDp: Int, bottom: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, context.dpPx(heightDp)
    ).apply { bottomMargin = context.dpPx(bottom) }

    private class ContinueAdapter(
        private var items: List<RealWatchNextProgram>,
        private val onClick: (RealWatchNextProgram) -> Unit
    ) : RecyclerView.Adapter<ContinueAdapter.VH>() {
        fun submit(next: List<RealWatchNextProgram>) {
            items = next
            notifyDataSetChanged()
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val card = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isClickable = true
                setBackgroundResource(R.drawable.ultra_card_selector)
                setPadding(context.dpPx(14), context.dpPx(10), context.dpPx(14), context.dpPx(10))
                layoutParams = RecyclerView.LayoutParams(context.dpPx(230), context.dpPx(80)).apply {
                    marginEnd = context.dpPx(10)
                }
            }
            return VH(card)
        }
        override fun onBindViewHolder(holder: VH, position: Int) {
            val p = items[position]
            holder.bound = p
            holder.title.text = p.title
            holder.sub.text = p.progressLabel.ifBlank { p.sourceApp }
        }
        override fun getItemCount(): Int = items.size
        inner class VH(val root: LinearLayout) : RecyclerView.ViewHolder(root) {
            val title = TextView(root.context).apply {
                setTextColor(root.ultraColor(R.color.ultra_on_surface))
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                typeface = UltraFontApplier.displayTypeface(context, bold = true)
            }
            val sub = TextView(root.context).apply {
                setTextColor(root.ultraColor(R.color.ultra_outline))
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            var bound: RealWatchNextProgram? = null
            init {
                root.addView(title)
                root.addView(sub, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = root.dpPx(4)
                })
                root.setOnFocusChangeListener { v, f -> UltraMotionEngine.animateFocusScale(v, f, 1.06f) }
                root.setOnClickListener { bound?.let(onClick) }
            }
        }
    }
}
