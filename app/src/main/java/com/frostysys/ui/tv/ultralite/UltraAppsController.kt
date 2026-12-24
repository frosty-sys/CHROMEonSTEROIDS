package com.frostysys.ui.tv.ultralite

import android.content.Context
import android.content.SharedPreferences
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.ui.tv.KEY_CONTROL_APP_ICON_SHAPE
import com.frostysys.ui.tv.TvAppIconShape

/**
 * Pure Android View Apps Grid tab supporting all 19 [TvAppIconShape] masks,
 * dynamic span width for square vs 16:9 wide banners, filter chips, and
 * virtual utility entries (RNA AI, File Explorer, Screen Time, ADB Tools, Help).
 */
class UltraAppsController(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val onLaunchApp: (UltraAppItem) -> Unit,
    private val onAppLongClick: (UltraAppItem, View) -> Unit
) {
    private enum class Filter(val label: String) {
        ALL("All"),
        FAVORITES("Favorites"),
        RNA_WEB("Web Apps"),
        TOOLS("RNA Tools")
    }

    private var activeFilter = Filter.ALL
    private var allItems: List<UltraAppItem> = emptyList()
    private var rootLayout: LinearLayout? = null
    private var gridRv: RecyclerView? = null
    private var filterChips = mutableMapOf<Filter, TextView>()
    private var adapter: UltraAppAdapter? = null

    fun getFirstFocusable(): View? = gridRv

    private fun virtualTools(): List<UltraAppItem> = listOf(
        UltraAppItem("v:ai", "virtual.rna.ai", "RNA AI", false, virtualAction = UltraVirtualAction.RNA_AI),
        UltraAppItem("v:fx", "virtual.rna.files", "File Explorer", false, virtualAction = UltraVirtualAction.FILE_EXPLORER),
        UltraAppItem("v:st", "virtual.rna.screentime", "Screen Time", false, virtualAction = UltraVirtualAction.SCREEN_TIME),
        UltraAppItem("v:adb", "virtual.rna.adb", "ADB Tools", false, virtualAction = UltraVirtualAction.ADB_TOOLS),
        UltraAppItem("v:help", "virtual.rna.help", "Help Docs", false, virtualAction = UltraVirtualAction.HELP_DOCS)
    )

    fun buildView(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(context.dpPx(28), context.dpPx(8), context.dpPx(28), context.dpPx(20))
        }
        val filterRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, context.dpPx(12))
        }
        filterChips.clear()
        Filter.entries.forEach { f ->
            val chip = TextView(context).apply {
                text = f.label
                textSize = 12.5f
                isFocusable = true
                isClickable = true
                isSelected = (f == activeFilter)
                gravity = Gravity.CENTER
                tag = "font_display"
                typeface = UltraFontApplier.displayTypeface(context, bold = true)
                setBackgroundResource(R.drawable.ultra_pill_selector)
                setTextColor(if (f == activeFilter) context.ultraColor(R.color.ultra_primary) else context.ultraColor(R.color.ultra_on_surface))
                setPadding(context.dpPx(16), context.dpPx(8), context.dpPx(16), context.dpPx(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    context.dpPx(38)
                ).apply { marginEnd = context.dpPx(8) }
                setOnFocusChangeListener { v, hasFocus ->
                    applyUltraCapsuleFocusStyle(v, hasFocus, activeFilter == f)
                }
                setOnClickListener {
                    activeFilter = f
                    updateChipStates()
                    applyFilter()
                }
            }
            filterChips[f] = chip
            filterRow.addView(chip)
        }
        root.addView(filterRow)

        val shape = currentShape()
        val rv = RecyclerView(context).apply {
            setHasFixedSize(true)
            itemAnimator = null
            clipChildren = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setItemViewCacheSize(18)
            layoutManager = GridLayoutManager(context, computeSpan(shape))
            adapter = UltraAppAdapter(
                items = mutableListOf(),
                iconShape = shape,
                isDockMode = false,
                showLabels = true,
                onClick = onLaunchApp,
                onLongClick = onAppLongClick
            ).also { this@UltraAppsController.adapter = it }
        }
        gridRv = rv
        root.addView(rv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        rootLayout = root
        applyFilter()
        return root
    }

    fun updateData(items: List<UltraAppItem>) {
        allItems = items
        refreshShapeAndData()
    }

    fun refreshShapeAndData() {
        val shape = currentShape()
        (gridRv?.layoutManager as? GridLayoutManager)?.spanCount = computeSpan(shape)
        applyFilter()
    }

    private fun currentShape(): TvAppIconShape =
        TvAppIconShape.fromId(prefs.getString(KEY_CONTROL_APP_ICON_SHAPE, TvAppIconShape.CIRCLE.id))

    private fun computeSpan(shape: TvAppIconShape): Int {
        val widthDp = context.resources.displayMetrics.widthPixels / context.resources.displayMetrics.density
        val usableDp = (widthDp - 56f).coerceAtLeast(360f)
        val cellDp = if (shape.isWideBanner) 182f else 118f
        return (usableDp / cellDp).toInt().coerceIn(3, 9)
    }

    private fun updateChipStates() {
        filterChips.forEach { (f, chip) ->
            val sel = f == activeFilter
            chip.isSelected = sel
            if (!chip.isFocused) {
                chip.setTextColor(if (sel) context.ultraColor(R.color.ultra_primary) else context.ultraColor(R.color.ultra_on_surface))
            }
        }
    }

    private fun applyFilter() {
        val filtered = when (activeFilter) {
            Filter.ALL -> virtualTools() + allItems.filterNot { it.isHidden }
            Filter.FAVORITES -> allItems.filter { it.isFavorite && !it.isHidden }
            Filter.RNA_WEB -> allItems.filter { it.isRnaApp && !it.isHidden }
            Filter.TOOLS -> virtualTools()
        }
        adapter?.submit(filtered, currentShape(), true)
    }
}
