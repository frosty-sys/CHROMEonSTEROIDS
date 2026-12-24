package com.frostysys.ui.tv.ultralite

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.ui.tv.TvAppIconShape
import com.frostysys.ui.tv.UltraIconLoader

/**
 * Shaped RecyclerView adapter supporting all 19 [TvAppIconShape] masks,
 * wide 16:9 Android TV banners for [TvAppIconShape.RECTANGLE],
 * spring focus animations, and Live Move Mode reordering with pulsing glow.
 */
class UltraAppAdapter(
    private var items: MutableList<UltraAppItem> = mutableListOf(),
    private var iconShape: TvAppIconShape = TvAppIconShape.CIRCLE,
    private val isDockMode: Boolean = false,
    private var showLabels: Boolean = true,
    private val onClick: (UltraAppItem) -> Unit,
    private val onLongClick: (UltraAppItem, View) -> Unit,
    private val onMoveCommitted: ((List<UltraAppItem>) -> Unit)? = null,
    private val onMoveModeChanged: ((String?) -> Unit)? = null
) : RecyclerView.Adapter<UltraAppAdapter.VH>() {

    var moveModePackage: String? = null
        private set

    fun enterMoveMode(packageName: String) {
        moveModePackage = packageName
        onMoveModeChanged?.invoke(packageName)
        notifyDataSetChanged()
    }

    fun exitMoveMode(commit: Boolean) {
        val was = moveModePackage != null
        moveModePackage = null
        onMoveModeChanged?.invoke(null)
        if (was && commit) {
            onMoveCommitted?.invoke(items.toList())
        }
        notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun submit(newItems: List<UltraAppItem>, newShape: TvAppIconShape = iconShape, showAppLabels: Boolean = showLabels) {
        iconShape = newShape
        showLabels = showAppLabels
        items = newItems.toMutableList()
        notifyDataSetChanged()
    }

    fun getItemAt(pos: Int): UltraAppItem? = items.getOrNull(pos)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.ultra_item_shaped_app, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.boundItem = item
        val ctx = holder.itemView.context

        val isBanner = iconShape.isWideBanner
        val wDp = when {
            isBanner && isDockMode -> 136
            isBanner -> 164
            isDockMode -> 64
            else -> 82
        }
        val hDp = when {
            isBanner && isDockMode -> 76
            isBanner -> 92
            isDockMode -> 64
            else -> 82
        }

        val lp = holder.shapeFrame.layoutParams
        val wPx = ctx.dpPx(wDp)
        val hPx = ctx.dpPx(hDp)
        if (lp.width != wPx || lp.height != hPx) {
            lp.width = wPx
            lp.height = hPx
            holder.shapeFrame.layoutParams = lp
        }

        holder.shapeFrame.setShape(iconShape)
        holder.shapeFrame.setTileFillColor(resolveAccentForShape(ctx, item.packageName))

        holder.titleView.text = item.title
        val titleLp = holder.titleView.layoutParams
        val labelW = ctx.dpPx(if (isBanner) wDp else (wDp + 22))
        if (titleLp.width != labelW) {
            titleLp.width = labelW
            holder.titleView.layoutParams = titleLp
        }
        holder.titleView.visibility = if (showLabels || !isDockMode) View.VISIBLE else View.GONE
        holder.titleView.typeface = UltraFontApplier.displayTypeface(ctx, bold = false)

        val isMoving = moveModePackage != null && moveModePackage == item.packageName
        holder.moveBadge.visibility = if (isMoving) View.VISIBLE else View.GONE
        holder.shapeFrame.setFocusVisual(focused = holder.itemView.isFocused, moveMode = isMoving)
        if (isMoving) {
            UltraMotionEngine.startMoveModePulse(holder.shapeFrame)
        } else {
            UltraMotionEngine.stopMoveModePulse(holder.shapeFrame)
        }

        if (item.virtualAction != UltraVirtualAction.NONE) {
            holder.iconImg.setImageDrawable(null)
            holder.iconImg.visibility = View.GONE
            holder.fallbackLetter.visibility = View.VISIBLE
            holder.fallbackLetter.text = when (item.virtualAction) {
                UltraVirtualAction.RNA_AI -> "AI"
                UltraVirtualAction.FILE_EXPLORER -> "FX"
                UltraVirtualAction.SCREEN_TIME -> "ST"
                UltraVirtualAction.ADB_TOOLS -> "DB"
                UltraVirtualAction.HELP_DOCS -> "?"
                else -> item.title.take(1).uppercase()
            }
            holder.fallbackLetter.setTextColor(ctx.ultraColor(R.color.ultra_on_surface))
        } else {
            holder.iconImg.visibility = View.VISIBLE
            holder.fallbackLetter.visibility = View.GONE
            UltraIconLoader.loadInto(
                context = ctx,
                imageView = holder.iconImg,
                packageName = item.packageName,
                targetWidthPx = wPx,
                targetHeightPx = hPx,
                preferBanner = isBanner
            )
        }
    }

    override fun getItemCount(): Int = items.size

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val shapeFrame: UltraShapedAppIconView = view.findViewById(R.id.ultra_app_shape_frame)
        val iconImg: ImageView = view.findViewById(R.id.ultra_app_icon_img)
        val fallbackLetter: TextView = view.findViewById(R.id.ultra_app_fallback_letter)
        val moveBadge: TextView = view.findViewById(R.id.ultra_app_move_badge)
        val titleView: TextView = view.findViewById(R.id.ultra_app_title)
        var boundItem: UltraAppItem? = null

        init {
            view.setOnFocusChangeListener { v, hasFocus ->
                val item = boundItem
                val isMoving = moveModePackage != null && item?.packageName == moveModePackage
                shapeFrame.setFocusVisual(focused = hasFocus, moveMode = isMoving)
                if (!isMoving) {
                    UltraMotionEngine.animateFocusScale(
                        view = v,
                        focused = hasFocus,
                        targetScale = if (isDockMode) 1.12f else 1.09f
                    )
                }
                titleView.setTextColor(
                    if (hasFocus) Color.WHITE else titleView.ultraColor(R.color.ultra_label_muted)
                )
            }

            view.setOnClickListener { v ->
                val item = boundItem ?: return@setOnClickListener
                if (moveModePackage != null) {
                    exitMoveMode(commit = true)
                    return@setOnClickListener
                }
                onClick(item)
            }

            view.setOnLongClickListener { v ->
                val item = boundItem ?: return@setOnLongClickListener false
                if (moveModePackage != null) {
                    exitMoveMode(commit = true)
                    return@setOnLongClickListener true
                }
                onLongClick(item, v)
                true
            }

            view.setOnKeyListener { v, keyCode, event ->
                if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                val pos = bindingAdapterPosition
                val item = boundItem ?: return@setOnKeyListener false
                if (moveModePackage != null && item.packageName == moveModePackage && pos != RecyclerView.NO_POSITION) {
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (pos > 0) {
                                val moved = items.removeAt(pos)
                                items.add(pos - 1, moved)
                                notifyItemMoved(pos, pos - 1)
                                v.post { v.requestFocus() }
                                onMoveCommitted?.invoke(items.toList())
                            }
                            return@setOnKeyListener true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (pos < items.lastIndex) {
                                val moved = items.removeAt(pos)
                                items.add(pos + 1, moved)
                                notifyItemMoved(pos, pos + 1)
                                v.post { v.requestFocus() }
                                onMoveCommitted?.invoke(items.toList())
                            }
                            return@setOnKeyListener true
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                            exitMoveMode(commit = true)
                            return@setOnKeyListener true
                        }
                        KeyEvent.KEYCODE_BACK -> {
                            exitMoveMode(commit = false)
                            return@setOnKeyListener true
                        }
                    }
                }
                false
            }
        }
    }
}
