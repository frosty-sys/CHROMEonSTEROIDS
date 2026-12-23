package com.frostysys.ui.tv.ultralite

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.frostysys.R
import com.frostysys.ui.theme.AppFontManager
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure Android View typography applier synchronized with [AppFontManager].
 * Zero Jetpack Compose imports.
 */
object UltraFontApplier {
    private val cache = ConcurrentHashMap<String, Typeface>()

    fun clearCache() = cache.clear()

    fun displayTypeface(context: Context, bold: Boolean = true): Typeface =
        resolve(context, isDisplay = true, isMono = false, bold = bold)

    fun bodyTypeface(context: Context, bold: Boolean = false): Typeface =
        resolve(context, isDisplay = false, isMono = false, bold = bold)

    fun monoTypeface(context: Context, bold: Boolean = false): Typeface =
        resolve(context, isDisplay = false, isMono = true, bold = bold)

    private fun resolve(
        context: Context,
        isDisplay: Boolean,
        isMono: Boolean,
        bold: Boolean
    ): Typeface {
        AppFontManager.init(context)
        val opt = AppFontManager.selectedOption
        val key = "${opt.id}|$isDisplay|$isMono|$bold"
        cache[key]?.let { return it }

        val base = when {
            opt.id == AppFontManager.SYSTEM_DEFAULT_FONT_ID -> {
                if (isMono) Typeface.MONOSPACE else Typeface.DEFAULT
            }
            opt.fontResId != null -> {
                runCatching { ResourcesCompat.getFont(context, opt.fontResId) }.getOrNull()
                    ?: if (isMono) Typeface.MONOSPACE else Typeface.DEFAULT
            }
            isMono -> {
                runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
                    ?: Typeface.MONOSPACE
            }
            isDisplay -> {
                runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk) }.getOrNull()
                    ?: Typeface.DEFAULT
            }
            else -> {
                runCatching { ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) }.getOrNull()
                    ?: Typeface.DEFAULT
            }
        }
        val styled = if (bold) Typeface.create(base, Typeface.BOLD) else Typeface.create(base, Typeface.NORMAL)
        cache[key] = styled
        return styled
    }

    fun applyRecursively(root: View?) {
        root ?: return
        when (root) {
            is TextView -> {
                val tag = root.tag as? String
                val isBold = (root.typeface?.isBold == true) || tag == "font_display" || tag == "font_bold"
                root.typeface = when (tag) {
                    "font_mono" -> monoTypeface(root.context, isBold)
                    "font_display" -> displayTypeface(root.context, true)
                    else -> bodyTypeface(root.context, isBold)
                }
            }
            is ViewGroup -> {
                for (i in 0 until root.childCount) {
                    applyRecursively(root.getChildAt(i))
                }
            }
        }
    }
}
