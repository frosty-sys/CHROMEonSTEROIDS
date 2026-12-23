package com.frostysys.ui.tv.ultralite

import android.content.Context
import android.graphics.Color
import android.graphics.PorterDuff
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.frostysys.R
import com.frostysys.data.model.RnaApp
import com.frostysys.ui.tv.TvAppIconShape

enum class UltraVirtualAction {
    NONE,
    RNA_AI,
    FILE_EXPLORER,
    SCREEN_TIME,
    ADB_TOOLS,
    HELP_DOCS
}

data class UltraAppItem(
    val key: String,
    val packageName: String,
    val title: String,
    val isRnaApp: Boolean,
    val rnaApp: RnaApp? = null,
    val isFavorite: Boolean = false,
    val favoriteOrder: Int = 100,
    val allAppsOrder: Int = 100,
    val lastUsedMs: Long = 0L,
    val isHidden: Boolean = false,
    val virtualAction: UltraVirtualAction = UltraVirtualAction.NONE
)

fun Context.dpPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
fun View.dpPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

fun applyUltraCapsuleFocusStyle(view: View, hasFocus: Boolean, isSelected: Boolean = false) {
    val fg = when {
        hasFocus -> Color.parseColor("#12131A")
        isSelected -> Color.parseColor("#BAC3FF")
        else -> Color.parseColor("#E3E1EC")
    }
    when (view) {
        is ImageView -> view.setColorFilter(fg, PorterDuff.Mode.SRC_IN)
        is TextView -> view.setTextColor(fg)
        is android.view.ViewGroup -> {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i)
                if (child is ImageView) child.setColorFilter(fg, PorterDuff.Mode.SRC_IN)
                if (child is TextView) child.setTextColor(fg)
            }
        }
    }
    UltraMotionEngine.animateFocusScale(
        view = view,
        focused = hasFocus,
        targetScale = 1.06f,
        stiffness = 460f,
        damping = 0.78f
    )
}

fun resolveAccentForShape(pkg: String): Int {
    val palette = intArrayOf(
        Color.parseColor("#303F9F"),
        Color.parseColor("#5D3C56"),
        Color.parseColor("#1D4E55"),
        Color.parseColor("#2B4C3B"),
        Color.parseColor("#5C4422"),
        Color.parseColor("#2D3548")
    )
    val idx = (pkg.hashCode() and 0x7FFFFFFF) % palette.size
    return palette[idx]
}

object UltraLauncherPrefs {
    const val KEY_WALLPAPER_URI = "tv_wallpaper_uri"
    const val KEY_NIGHT_WARMTH = "ultra_night_warmth_level"
    const val KEY_SLEEP_TIMER_END_MS = "ultra_sleep_timer_end_ms"
    const val KEY_SHOW_WIDGETS_STRIP = "ultra_show_widgets_strip"
    const val KEY_SHOW_APP_LABELS = "ultra_show_app_labels"
    const val KEY_HIDDEN_PACKAGES = "ultra_hidden_packages"
}
