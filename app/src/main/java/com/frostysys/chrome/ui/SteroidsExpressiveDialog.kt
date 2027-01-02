package com.frostysys.chrome.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.Space
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.frostysys.R
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton

/**
 * Reusable M3 Expressive BottomSheet cloning `dialog_updater_sheet.xml` 1:1.
 * Guarantees pinned header + scrollable body + pinned footer buttons and
 * single-fire dismiss/cancel callbacks so JS/Auth/GeckoResult prompts never leak or hang.
 */
object SteroidsExpressiveDialog {

    enum class Tone { ACCENT, SUCCESS, ERROR }

    fun findActivity(context: Context): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    private fun isContextUsable(context: Context): Boolean {
        val act = findActivity(context) ?: return true
        return !act.isFinishing && !act.isDestroyed
    }

    private fun attachBehavior(context: Context, sheet: BottomSheetDialog) {
        val maxH = (context.resources.displayMetrics.heightPixels * 0.86f).toInt()
        sheet.setOnShowListener {
            val bs = sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet) ?: return@setOnShowListener
            val beh = BottomSheetBehavior.from(bs)
            beh.state = BottomSheetBehavior.STATE_EXPANDED
            beh.skipCollapsed = true
            beh.maxHeight = maxH
        }
    }

    fun show(
        context: Context,
        title: String,
        message: String? = null,
        badge: String = "NOTICE",
        iconRes: Int = R.drawable.ic_info,
        iconBitmap: Bitmap? = null,
        tone: Tone = Tone.ACCENT,
        metaPrimary: String? = null,
        metaSecondary: String? = null,
        customView: View? = null,
        items: List<Pair<String, String?>>? = null,
        onItemClick: ((Int) -> Unit)? = null,
        radioItems: List<String>? = null,
        selectedRadioIndex: Int = -1,
        onRadioSelected: ((Int) -> Unit)? = null,
        primaryLabel: String? = "OK",
        primaryDestructive: Boolean = false,
        onPrimary: (() -> Unit)? = null,
        secondaryLabel: String? = null,
        onSecondary: (() -> Unit)? = null,
        tertiaryLabel: String? = null,
        onTertiary: (() -> Unit)? = null,
        cancelable: Boolean = true,
        autoDismissOnPrimary: Boolean = true,
        autoDismissOnItem: Boolean = true,
        onCancelOrDismiss: (() -> Unit)? = null
    ): BottomSheetDialog? {
        if (!isContextUsable(context)) {
            onCancelOrDismiss?.invoke()
            return null
        }

        val sheet = BottomSheetDialog(context, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_expressive_sheet, null)
        sheet.setContentView(view)
        sheet.setCancelable(cancelable)
        sheet.setCanceledOnTouchOutside(cancelable)
        attachBehavior(context, sheet)

        var resolved = false
        fun finishOnce(action: (() -> Unit)? = null) {
            if (!resolved) {
                resolved = true
                action?.invoke()
            }
        }

        // Icon + Badge
        val iconContainer = view.findViewById<FrameLayout>(R.id.expIconContainer)
        val iconView = view.findViewById<ImageView>(R.id.expIcon)
        val badgeView = view.findViewById<TextView>(R.id.expBadge)

        val bgColor = ContextCompat.getColor(
            context,
            when (tone) {
                Tone.SUCCESS -> R.color.chrome_green_bg
                Tone.ERROR -> R.color.chrome_surface_variant
                Tone.ACCENT -> R.color.chrome_accent_container
            }
        )
        val fgColor = ContextCompat.getColor(
            context,
            when (tone) {
                Tone.SUCCESS -> R.color.chrome_green
                Tone.ERROR -> R.color.chrome_red
                Tone.ACCENT -> R.color.chrome_on_accent_container
            }
        )
        iconContainer.backgroundTintList = ColorStateList.valueOf(bgColor)
        if (iconBitmap != null && !iconBitmap.isRecycled) {
            iconView.layoutParams = FrameLayout.LayoutParams(
                UiAnimUtil.dp(context, 36),
                UiAnimUtil.dp(context, 36),
                Gravity.CENTER
            )
            iconView.imageTintList = null
            iconView.setImageBitmap(iconBitmap)
            iconView.clipToOutline = true
        } else {
            iconView.setImageResource(iconRes)
            iconView.imageTintList = ColorStateList.valueOf(fgColor)
        }
        badgeView.text = badge.uppercase()
        badgeView.backgroundTintList = ColorStateList.valueOf(bgColor)
        badgeView.setTextColor(fgColor)

        // Title & Message
        view.findViewById<TextView>(R.id.expTitle).text = title
        val tvMsg = view.findViewById<TextView>(R.id.expMessage)
        if (!message.isNullOrBlank()) {
            tvMsg.visibility = View.VISIBLE
            tvMsg.text = message
        } else {
            tvMsg.visibility = View.GONE
        }

        // Meta pill card
        val metaCard = view.findViewById<LinearLayout>(R.id.expMetaCard)
        if (!metaPrimary.isNullOrBlank()) {
            metaCard.visibility = View.VISIBLE
            view.findViewById<TextView>(R.id.expMetaPrimary).text = metaPrimary
            val tvSec = view.findViewById<TextView>(R.id.expMetaSecondary)
            if (!metaSecondary.isNullOrBlank()) {
                tvSec.visibility = View.VISIBLE
                tvSec.text = metaSecondary
            } else {
                tvSec.visibility = View.GONE
            }
        } else {
            metaCard.visibility = View.GONE
        }

        // Selectable items / radio rows
        val listContainer = view.findViewById<LinearLayout>(R.id.expListContainer)
        if (!items.isNullOrEmpty()) {
            listContainer.visibility = View.VISIBLE
            items.forEachIndexed { idx, (label, sub) ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.bg_chrome_card_24)
                    backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.chrome_surface_pill))
                    val hp = UiAnimUtil.dp(context, 16)
                    val vp = UiAnimUtil.dp(context, 13)
                    setPadding(hp, vp, hp, vp)
                    isClickable = true
                    isFocusable = true
                    minimumHeight = UiAnimUtil.dp(context, 48)
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiAnimUtil.dp(context, 8) }
                    addView(TextView(context).apply {
                        text = label
                        textSize = 14.5f
                        paint.isFakeBoldText = true
                        setTextColor(ContextCompat.getColor(context, R.color.chrome_text_primary))
                    })
                    if (!sub.isNullOrBlank()) {
                        addView(TextView(context).apply {
                            text = sub
                            textSize = 12f
                            setTextColor(ContextCompat.getColor(context, R.color.chrome_text_secondary))
                            setPadding(0, UiAnimUtil.dp(context, 2), 0, 0)
                        })
                    }
                    setOnClickListener {
                        if (autoDismissOnItem) {
                            resolved = true
                            sheet.dismiss()
                            onItemClick?.invoke(idx)
                        } else {
                            onItemClick?.invoke(idx)
                        }
                    }
                }
                listContainer.addView(row)
            }
        } else if (!radioItems.isNullOrEmpty()) {
            listContainer.visibility = View.VISIBLE
            val rbs = mutableListOf<RadioButton>()
            radioItems.forEachIndexed { idx, label ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_chrome_card_24)
                    backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.chrome_surface_pill))
                    val hp = UiAnimUtil.dp(context, 14)
                    val vp = UiAnimUtil.dp(context, 8)
                    setPadding(hp, vp, hp, vp)
                    minimumHeight = UiAnimUtil.dp(context, 48)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiAnimUtil.dp(context, 8) }
                }
                val rb = RadioButton(context).apply {
                    isChecked = idx == selectedRadioIndex
                    isClickable = false
                    isFocusable = false
                    buttonTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.chrome_accent))
                }
                rbs.add(rb)
                val tv = TextView(context).apply {
                    text = label
                    textSize = 14.5f
                    setTextColor(ContextCompat.getColor(context, R.color.chrome_text_primary))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = UiAnimUtil.dp(context, 10)
                    }
                }
                row.addView(rb)
                row.addView(tv)
                row.setOnClickListener {
                    rbs.forEachIndexed { i, b -> b.isChecked = i == idx }
                    resolved = true
                    sheet.dismiss()
                    onRadioSelected?.invoke(idx)
                }
                listContainer.addView(row)
            }
        }

        // Custom content slot
        val customContainer = view.findViewById<FrameLayout>(R.id.expCustomContainer)
        if (customView != null) {
            (customView.parent as? ViewGroup)?.removeView(customView)
            customContainer.visibility = View.VISIBLE
            customContainer.addView(
                customView,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }

        // Footer buttons
        val btnPrimary = view.findViewById<MaterialButton>(R.id.expBtnPrimary)
        if (!primaryLabel.isNullOrBlank()) {
            btnPrimary.visibility = View.VISIBLE
            btnPrimary.text = primaryLabel
            if (primaryDestructive) {
                btnPrimary.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.chrome_red))
                btnPrimary.setTextColor(Color.WHITE)
            }
            btnPrimary.setOnClickListener {
                if (autoDismissOnPrimary) {
                    finishOnce {
                        sheet.dismiss()
                        onPrimary?.invoke()
                    }
                } else {
                    onPrimary?.invoke()
                }
            }
        } else {
            btnPrimary.visibility = View.GONE
        }

        val secRow = view.findViewById<LinearLayout>(R.id.expSecondaryRow)
        val btnSec = view.findViewById<MaterialButton>(R.id.expBtnSecondary)
        val gap = view.findViewById<Space>(R.id.expSecondaryGap)
        val btnTer = view.findViewById<MaterialButton>(R.id.expBtnTertiary)

        if (secondaryLabel.isNullOrBlank() && tertiaryLabel.isNullOrBlank()) {
            secRow.visibility = View.GONE
        } else {
            secRow.visibility = View.VISIBLE
            if (!secondaryLabel.isNullOrBlank()) {
                btnSec.visibility = View.VISIBLE
                btnSec.text = secondaryLabel
                btnSec.setOnClickListener {
                    finishOnce {
                        sheet.dismiss()
                        onSecondary?.invoke()
                    }
                }
            } else {
                btnSec.visibility = View.GONE
            }
            if (!tertiaryLabel.isNullOrBlank()) {
                gap.visibility = if (btnSec.visibility == View.VISIBLE) View.VISIBLE else View.GONE
                btnTer.visibility = View.VISIBLE
                btnTer.text = tertiaryLabel
                btnTer.setOnClickListener {
                    finishOnce {
                        sheet.dismiss()
                        onTertiary?.invoke()
                    }
                }
            } else {
                gap.visibility = View.GONE
                btnTer.visibility = View.GONE
            }
        }

        sheet.setOnCancelListener { finishOnce(onCancelOrDismiss) }
        sheet.setOnDismissListener { finishOnce(onCancelOrDismiss) }

        runCatching { sheet.show() }.onFailure { finishOnce(onCancelOrDismiss) }
        return sheet
    }

    fun makePillInput(
        context: Context,
        hint: String,
        initialValue: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        singleLine: Boolean = true
    ): EditText = EditText(context).apply {
        this.hint = hint
        this.inputType = inputType
        this.isSingleLine = singleLine
        setText(initialValue)
        setSelection(initialValue.length)
        textSize = 14.5f
        setTextColor(ContextCompat.getColor(context, R.color.chrome_text_primary))
        setHintTextColor(ContextCompat.getColor(context, R.color.chrome_text_hint))
        setBackgroundResource(R.drawable.bg_chrome_card_24)
        backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.chrome_surface_pill))
        val hp = UiAnimUtil.dp(context, 16)
        val vp = UiAnimUtil.dp(context, 13)
        setPadding(hp, vp, hp, vp)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiAnimUtil.dp(context, 10) }
    }

    fun showConfirm(
        context: Context,
        title: String,
        message: String,
        badge: String = "CONFIRM",
        iconRes: Int = R.drawable.ic_info,
        tone: Tone = Tone.ACCENT,
        metaPrimary: String? = null,
        metaSecondary: String? = null,
        positiveLabel: String = "Confirm",
        negativeLabel: String = "Cancel",
        destructive: Boolean = false,
        onResult: (Boolean) -> Unit
    ): BottomSheetDialog? {
        var replied = false
        fun reply(ok: Boolean) {
            if (!replied) {
                replied = true
                onResult(ok)
            }
        }
        return show(
            context = context,
            title = title,
            message = message,
            badge = badge,
            iconRes = iconRes,
            tone = if (destructive) Tone.ERROR else tone,
            metaPrimary = metaPrimary,
            metaSecondary = metaSecondary,
            primaryLabel = positiveLabel,
            primaryDestructive = destructive,
            onPrimary = { reply(true) },
            secondaryLabel = negativeLabel,
            onSecondary = { reply(false) },
            onCancelOrDismiss = { reply(false) }
        )
    }

    fun showInput(
        context: Context,
        title: String,
        message: String? = null,
        badge: String = "INPUT",
        iconRes: Int = R.drawable.ic_edit,
        hint: String = "",
        initialValue: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        positiveLabel: String = "OK",
        negativeLabel: String = "Cancel",
        onResult: (String?) -> Unit
    ): BottomSheetDialog? {
        var replied = false
        fun reply(v: String?) {
            if (!replied) {
                replied = true
                onResult(v)
            }
        }
        val input = makePillInput(context, hint, initialValue, inputType)
        return show(
            context = context,
            title = title,
            message = message,
            badge = badge,
            iconRes = iconRes,
            customView = input,
            primaryLabel = positiveLabel,
            onPrimary = { reply(input.text?.toString().orEmpty()) },
            secondaryLabel = negativeLabel,
            onSecondary = { reply(null) },
            onCancelOrDismiss = { reply(null) }
        )
    }

    fun showItems(
        context: Context,
        title: String,
        message: String? = null,
        badge: String = "OPTIONS",
        iconRes: Int = R.drawable.ic_info,
        items: List<Pair<String, String?>>,
        cancelLabel: String = "Close",
        onPick: (Int) -> Unit
    ): BottomSheetDialog? = show(
        context = context,
        title = title,
        message = message,
        badge = badge,
        iconRes = iconRes,
        items = items,
        onItemClick = onPick,
        primaryLabel = null,
        secondaryLabel = cancelLabel
    )

    fun showSingleChoice(
        context: Context,
        title: String,
        message: String? = null,
        badge: String = "SELECT",
        iconRes: Int = R.drawable.ic_info,
        options: List<String>,
        selectedIndex: Int = -1,
        cancelLabel: String = "Cancel",
        onSelect: (Int) -> Unit
    ): BottomSheetDialog? = show(
        context = context,
        title = title,
        message = message,
        badge = badge,
        iconRes = iconRes,
        radioItems = options,
        selectedRadioIndex = selectedIndex,
        onRadioSelected = onSelect,
        primaryLabel = null,
        secondaryLabel = cancelLabel
    )

    fun showMultiChoice(
        context: Context,
        title: String,
        message: String? = null,
        badge: String = "SELECT",
        iconRes: Int = R.drawable.ic_info,
        options: List<String>,
        initialChecked: BooleanArray,
        positiveLabel: String = "Apply",
        negativeLabel: String = "Cancel",
        onResult: (BooleanArray?) -> Unit
    ): BottomSheetDialog? {
        val state = initialChecked.copyOf()
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        options.forEachIndexed { idx, label ->
            val cb = CheckBox(context).apply {
                text = label
                isChecked = state.getOrElse(idx) { false }
                textSize = 14.5f
                setTextColor(ContextCompat.getColor(context, R.color.chrome_text_primary))
                buttonTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.chrome_accent))
                minimumHeight = UiAnimUtil.dp(context, 48)
                setOnCheckedChangeListener { _, checked -> if (idx < state.size) state[idx] = checked }
            }
            container.addView(cb)
        }
        return show(
            context = context,
            title = title,
            message = message,
            badge = badge,
            iconRes = iconRes,
            customView = container,
            primaryLabel = positiveLabel,
            onPrimary = { onResult(state) },
            secondaryLabel = negativeLabel,
            onSecondary = { onResult(null) },
            onCancelOrDismiss = { onResult(null) }
        )
    }
}
