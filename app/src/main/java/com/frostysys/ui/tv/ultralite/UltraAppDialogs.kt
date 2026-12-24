package com.frostysys.ui.tv.ultralite

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.frostysys.R
import com.frostysys.data.TvAppCustomEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Android View modal dialogs for App Management:
 * - Long-Press Context Menu with `ignoredFirstOk` key-up guard (all 7 actions)
 * - App Details Dialog
 * - Customize App Title / Visibility Dialog
 * - Add Apps to Home Favorites Dialog
 */
object UltraAppDialogs {

    private fun createStyledModal(
        activity: Activity,
        widthDp: Int,
        heightDp: Int = ViewGroup.LayoutParams.WRAP_CONTENT
    ): Pair<Dialog, LinearLayout> {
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
        val lp = FrameLayout.LayoutParams(
            activity.dpPx(widthDp),
            if (heightDp > 0) activity.dpPx(heightDp) else ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        backdrop.addView(panel, lp)
        dlg.setContentView(backdrop)
        dlg.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        dlg.setOnShowListener { UltraMotionEngine.animateModalPopIn(panel) }
        return dlg to panel
    }

    fun showContextMenu(
        activity: Activity,
        item: UltraAppItem,
        onOpen: () -> Unit,
        onToggleFavorite: () -> Unit,
        onMove: () -> Unit,
        onCustomize: () -> Unit,
        onDetails: () -> Unit,
        onToggleHidden: () -> Unit
    ) {
        val (dlg, panel) = createStyledModal(activity, 360)
        // Guard against immediate OK key-up from the long-press that opened this dialog
        var ignoreFirstOkUp = true
        dlg.setOnKeyListener { _, keyCode, event ->
            if ((keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) &&
                event.action == KeyEvent.ACTION_UP && ignoreFirstOkUp
            ) {
                ignoreFirstOkUp = false
                return@setOnKeyListener true
            }
            if (event.action == KeyEvent.ACTION_DOWN) {
                ignoreFirstOkUp = false
            }
            false
        }

        val header = TextView(activity).apply {
            text = item.title
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 18f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            setPadding(activity.dpPx(4), 0, 0, activity.dpPx(12))
        }
        panel.addView(header)

        val actions = listOf(
            "Open" to { dlg.dismiss(); onOpen() },
            (if (item.isFavorite) "Remove from Home" else "Add to Home") to { dlg.dismiss(); onToggleFavorite() },
            "Move / Reorder" to { dlg.dismiss(); onMove() },
            "Customize" to { dlg.dismiss(); onCustomize() },
            "App Details" to { dlg.dismiss(); onDetails() },
            (if (item.isHidden) "Unhide App" else "Hide App") to { dlg.dismiss(); onToggleHidden() },
            "Android App Info" to {
                dlg.dismiss()
                if (!item.isRnaApp && item.virtualAction == UltraVirtualAction.NONE) {
                    runCatching {
                        activity.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${item.packageName}")
                            }
                        )
                    }
                } else {
                    Toast.makeText(activity, "Built-in RNA item", Toast.LENGTH_SHORT).show()
                }
            }
        )

        var firstBtn: View? = null
        actions.forEach { (label, action) ->
            val row = makeModalRow(activity, label) { action() }
            if (firstBtn == null) firstBtn = row
            panel.addView(row)
        }
        UltraFontApplier.applyRecursively(panel)
        dlg.show()
        firstBtn?.post { firstBtn?.requestFocus() }
    }

    fun showDetailsDialog(activity: Activity, item: UltraAppItem) {
        val (dlg, panel) = createStyledModal(activity, 460)
        panel.addView(modalTitle(activity, item.title))

        val pm = activity.packageManager
        val pkgInfo = if (!item.isRnaApp && item.virtualAction == UltraVirtualAction.NONE) {
            runCatching { pm.getPackageInfo(item.packageName, 0) }.getOrNull()
        } else null
        val versionStr = pkgInfo?.versionName ?: if (item.isRnaApp) "Web App" else "Built-in"
        val lastUsedStr = if (item.lastUsedMs > 0L) {
            SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault()).format(Date(item.lastUsedMs))
        } else "Never"

        val infoRows = listOf(
            "Package" to item.packageName,
            "Version" to versionStr,
            "Pinned" to if (item.isFavorite) "Yes" else "No",
            "Last Opened" to lastUsedStr
        )
        infoRows.forEach { (k, v) ->
            val line = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(activity.dpPx(4), activity.dpPx(6), activity.dpPx(4), activity.dpPx(6))
            }
            line.addView(TextView(activity).apply {
                text = k
                setTextColor(activity.ultraColor(R.color.ultra_outline))
                textSize = 13f
                layoutParams = LinearLayout.LayoutParams(activity.dpPx(120), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            line.addView(TextView(activity).apply {
                text = v
                setTextColor(activity.ultraColor(R.color.ultra_on_surface))
                textSize = 13f
                tag = "font_mono"
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            panel.addView(line)
        }

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, activity.dpPx(16), 0, 0)
        }
        if (!item.isRnaApp && item.virtualAction == UltraVirtualAction.NONE) {
            val uninstallBtn = makeModalPill(activity, "Uninstall", danger = true) {
                dlg.dismiss()
                runCatching {
                    activity.startActivity(
                        Intent(Intent.ACTION_DELETE, Uri.parse("package:${item.packageName}"))
                    )
                }
            }
            (uninstallBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = activity.dpPx(10)
            btnRow.addView(uninstallBtn)
        }
        val closeBtn = makeModalPill(activity, "Close") { dlg.dismiss() }
        btnRow.addView(closeBtn)
        panel.addView(btnRow)

        UltraFontApplier.applyRecursively(panel)
        dlg.show()
        closeBtn.post { closeBtn.requestFocus() }
    }

    fun showCustomizeDialog(
        activity: Activity,
        item: UltraAppItem,
        existing: TvAppCustomEntity?,
        onSave: (TvAppCustomEntity, Boolean) -> Unit
    ) {
        val (dlg, panel) = createStyledModal(activity, 460)
        panel.addView(modalTitle(activity, "Customize App"))

        val nameInput = EditText(activity).apply {
            setText(existing?.customTitle ?: item.title)
            hint = item.title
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
        panel.addView(nameInput)

        var fav = existing?.isFavorite ?: item.isFavorite
        var hidden = item.isHidden

        lateinit var favRow: TextView
        lateinit var hideRow: TextView
        favRow = makeModalRow(activity, "Favorite on Home: ${if (fav) "ON" else "OFF"}") {
            fav = !fav
            favRow.text = "Favorite on Home: ${if (fav) "ON" else "OFF"}"
        }
        hideRow = makeModalRow(activity, "Hidden: ${if (hidden) "ON" else "OFF"}") {
            hidden = !hidden
            hideRow.text = "Hidden: ${if (hidden) "ON" else "OFF"}"
        }
        panel.addView(favRow)
        panel.addView(hideRow)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, activity.dpPx(16), 0, 0)
        }
        val cancelBtn = makeModalPill(activity, "Cancel") { dlg.dismiss() }
        (cancelBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = activity.dpPx(10)
        val saveBtn = makeModalPill(activity, "Save") {
            val newTitle = nameInput.text?.toString()?.trim()?.takeIf { it.isNotBlank() && it != item.title }
            val updated = (existing ?: TvAppCustomEntity(packageName = item.packageName)).copy(
                customTitle = newTitle,
                isFavorite = fav
            )
            onSave(updated, hidden)
            dlg.dismiss()
        }
        btnRow.addView(cancelBtn)
        btnRow.addView(saveBtn)
        panel.addView(btnRow)

        UltraFontApplier.applyRecursively(panel)
        dlg.show()
        saveBtn.post { saveBtn.requestFocus() }
    }

    fun showAddAppsToHomeDialog(
        activity: Activity,
        allApps: List<UltraAppItem>,
        onToggleFavorite: (UltraAppItem) -> Unit
    ) {
        val (dlg, panel) = createStyledModal(activity, 560, 480)
        panel.addView(modalTitle(activity, "Add Apps to Home"))

        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            isVerticalScrollBarEnabled = false
        }
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val localState = allApps.associate { it.packageName to it.isFavorite }.toMutableMap()

        var firstRow: View? = null
        allApps.filter { it.virtualAction == UltraVirtualAction.NONE }.forEach { item ->
            var pinned = localState[item.packageName] == true
            lateinit var row: TextView
            row = makeModalRow(activity, "${if (pinned) "✓  " else "+  "}${item.title}") {
                pinned = !pinned
                localState[item.packageName] = pinned
                row.text = "${if (pinned) "✓  " else "+  "}${item.title}"
                onToggleFavorite(item)
            }
            if (firstRow == null) firstRow = row
            list.addView(row)
        }
        scroll.addView(list)
        panel.addView(scroll)

        val closeBtn = makeModalPill(activity, "Done") { dlg.dismiss() }
        panel.addView(
            closeBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, activity.dpPx(42)).apply {
                gravity = Gravity.END
                topMargin = activity.dpPx(12)
            }
        )
        UltraFontApplier.applyRecursively(panel)
        dlg.show()
        firstRow?.post { firstRow?.requestFocus() }
    }

    private fun modalTitle(ctx: Context, title: String) = TextView(ctx).apply {
        text = title
        setTextColor(ctx.ultraColor(R.color.ultra_on_surface))
        textSize = 19f
        tag = "font_display"
        typeface = UltraFontApplier.displayTypeface(ctx, bold = true)
        setPadding(ctx.dpPx(4), 0, 0, activityPadding(ctx))
    }

    private fun activityPadding(ctx: Context) = ctx.dpPx(12)

    private fun makeModalRow(ctx: Context, label: String, onClick: () -> Unit): TextView = TextView(ctx).apply {
        text = label
        setTextColor(ctx.ultraColor(R.color.ultra_on_surface))
        textSize = 14f
        isFocusable = true
        isClickable = true
        gravity = Gravity.CENTER_VERTICAL
        tag = "font_display"
        typeface = UltraFontApplier.displayTypeface(ctx, bold = false)
        setBackgroundResource(R.drawable.ultra_card_selector)
        setPadding(ctx.dpPx(16), activityPadding(ctx), ctx.dpPx(16), activityPadding(ctx))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = ctx.dpPx(8) }
        setOnFocusChangeListener { v, f ->
            UltraMotionEngine.animateFocusScale(v, f, 1.03f)
        }
        setOnClickListener { onClick() }
    }

    private fun makeModalPill(ctx: Context, label: String, danger: Boolean = false, onClick: () -> Unit): TextView =
        TextView(ctx).apply {
            text = label
            val defaultColor = if (danger) ctx.ultraColor(R.color.ultra_coral) else ctx.ultraColor(R.color.ultra_on_surface)
            setTextColor(defaultColor)
            textSize = 13f
            isFocusable = true
            isClickable = true
            gravity = Gravity.CENTER
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(ctx, bold = true)
            setBackgroundResource(R.drawable.ultra_pill_selector)
            setPadding(ctx.dpPx(20), ctx.dpPx(10), ctx.dpPx(20), ctx.dpPx(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ctx.dpPx(42)
            )
            setOnFocusChangeListener { v, f ->
                (v as TextView).setTextColor(if (f) v.ultraColor(R.color.ultra_on_focus_white) else defaultColor)
                UltraMotionEngine.animateFocusScale(v, f, 1.06f)
            }
            setOnClickListener { onClick() }
        }
}
