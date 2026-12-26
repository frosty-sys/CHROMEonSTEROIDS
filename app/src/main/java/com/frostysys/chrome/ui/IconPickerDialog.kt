package com.frostysys.chrome.ui

import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.chrome.util.IconCatalog
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.util.Locale

/**
 * Modern dark searchable BottomSheet picker browsing all 1,380+ bundled SVG vector icons
 * with instant multi-token search (e.g. "download", "accessibility", "shield") and category chips.
 */
object IconPickerDialog {

    fun show(
        ctx: Context,
        selectedIconId: String,
        onPicked: (IconCatalog.IconEntry) -> Unit
    ) {
        val dialog = BottomSheetDialog(ctx, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_steroids_sheet)
            val hp = UiAnimUtil.dp(ctx, 16)
            setPadding(hp, UiAnimUtil.dp(ctx, 12), hp, UiAnimUtil.dp(ctx, 16))
        }

        // Grab handle
        root.addView(View(ctx).apply {
            setBackgroundResource(R.drawable.bg_pill_white)
            alpha = 0.32f
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(ctx, 38), UiAnimUtil.dp(ctx, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = UiAnimUtil.dp(ctx, 12)
            }
        })

        // Title + count
        val total = IconCatalog.all(ctx).size
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiAnimUtil.dp(ctx, 10))
        }
        header.addView(TextView(ctx).apply {
            text = "Choose Floating Icon"
            textSize = 18f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val tvCount = TextView(ctx).apply {
            text = "$total icons"
            textSize = 12f
            setTextColor(Color.parseColor("#38BDF8"))
        }
        header.addView(tvCount)
        root.addView(header)

        // Search box
        val etSearch = EditText(ctx).apply {
            hint = "Search 1,300+ icons (download, accessibility, shield…)"
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.WHITE)
            textSize = 14f
            setSingleLine(true)
            setBackgroundResource(R.drawable.bg_cosmic_card)
            val p = UiAnimUtil.dp(ctx, 12)
            setPadding(p, UiAnimUtil.dp(ctx, 10), p, UiAnimUtil.dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiAnimUtil.dp(ctx, 10)
            }
        }
        root.addView(etSearch)

        // Category chips
        var activeCat = "all"
        val chipRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val chipScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiAnimUtil.dp(ctx, 10)
            }
            addView(chipRow)
        }
        root.addView(chipScroll)

        // 5-column icon grid
        val gridHeight = (ctx.resources.displayMetrics.heightPixels * 0.50f).toInt()
        val adapter = IconGridAdapter(ctx, selectedIconId) { picked ->
            dialog.dismiss()
            onPicked(picked)
        }
        val rv = RecyclerView(ctx).apply {
            layoutManager = GridLayoutManager(ctx, 5)
            this.adapter = adapter
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                gridHeight
            )
        }
        root.addView(rv)

        val chipViews = mutableMapOf<String, TextView>()
        fun updateFilter() {
            val res = IconCatalog.search(ctx, etSearch.text?.toString().orEmpty(), activeCat)
            adapter.submit(res)
            tvCount.text = "${res.size} icons"
            chipViews.forEach { (cat, tv) ->
                val sel = cat == activeCat
                tv.setBackgroundResource(if (sel) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
                tv.setTextColor(if (sel) Color.parseColor("#22D3EE") else Color.parseColor("#CBD5E1"))
            }
        }

        IconCatalog.categories(ctx).forEach { cat ->
            val tv = TextView(ctx).apply {
                text = cat.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
                textSize = 12f
                paint.isFakeBoldText = true
                setPadding(UiAnimUtil.dp(ctx, 12), UiAnimUtil.dp(ctx, 7), UiAnimUtil.dp(ctx, 12), UiAnimUtil.dp(ctx, 7))
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = UiAnimUtil.dp(ctx, 6)
                }
                setOnClickListener {
                    activeCat = cat
                    updateFilter()
                }
            }
            chipViews[cat] = tv
            chipRow.addView(tv)
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updateFilter() }
            override fun afterTextChanged(s: Editable?) {}
        })

        updateFilter()
        dialog.setContentView(root)
        UiAnimUtil.configureExpandableBottomSheet(dialog)
        dialog.show()
    }

    private class IconGridAdapter(
        private val ctx: Context,
        private val selectedId: String,
        private val onClick: (IconCatalog.IconEntry) -> Unit
    ) : RecyclerView.Adapter<IconGridAdapter.VH>() {

        private var items: List<IconCatalog.IconEntry> = emptyList()

        fun submit(next: List<IconCatalog.IconEntry>) {
            items = next
            notifyDataSetChanged()
        }

        class VH(val cell: LinearLayout, val iv: ImageView, val tv: TextView) : RecyclerView.ViewHolder(cell)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val p = UiAnimUtil.dp(ctx, 6)
                setPadding(p, UiAnimUtil.dp(ctx, 8), p, UiAnimUtil.dp(ctx, 8))
                isClickable = true
                isFocusable = true
                minimumHeight = UiAnimUtil.dp(ctx, 64)
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT
                ).apply {
                    val m = UiAnimUtil.dp(ctx, 3)
                    setMargins(m, m, m, m)
                }
            }
            val iv = ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(ctx, 26), UiAnimUtil.dp(ctx, 26))
            }
            val tv = TextView(ctx).apply {
                textSize = 9.5f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(0, UiAnimUtil.dp(ctx, 3), 0, 0)
            }
            cell.addView(iv)
            cell.addView(tv)
            return VH(cell, iv, tv)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val isSel = item.id == selectedId
            holder.cell.setBackgroundResource(if (isSel) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
            val tint = if (isSel) Color.parseColor("#22D3EE") else Color.WHITE
            holder.iv.setImageBitmap(IconCatalog.renderBitmap(ctx, item.id, UiAnimUtil.dp(ctx, 28), tint))
            holder.iv.contentDescription = item.name
            holder.tv.text = item.name
            holder.cell.setOnClickListener { onClick(item) }
        }
    }
}
