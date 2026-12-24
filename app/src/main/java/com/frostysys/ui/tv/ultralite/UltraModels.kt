package com.frostysys.ui.tv.ultralite

import android.content.Context
import android.content.SharedPreferences
import android.graphics.PorterDuff
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.frostysys.R
import com.frostysys.data.model.RnaApp
import com.frostysys.ui.tv.KEY_HOME_WIDGETS_ENABLED
import kotlin.math.roundToInt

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
fun Context.ultraColor(@ColorRes id: Int): Int = ContextCompat.getColor(this, id)
fun View.ultraColor(@ColorRes id: Int): Int = ContextCompat.getColor(context, id)

fun applyUltraCapsuleFocusStyle(view: View, hasFocus: Boolean, isSelected: Boolean = false) {
    val fg = when {
        hasFocus -> view.ultraColor(R.color.ultra_on_focus_white)
        isSelected -> view.ultraColor(R.color.ultra_primary)
        else -> view.ultraColor(R.color.ultra_on_surface)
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

fun resolveAccentForShape(context: Context, pkg: String): Int {
    val palette = intArrayOf(
        context.ultraColor(R.color.ultra_tile_accent_1),
        context.ultraColor(R.color.ultra_tile_accent_2),
        context.ultraColor(R.color.ultra_tile_accent_3),
        context.ultraColor(R.color.ultra_tile_accent_4),
        context.ultraColor(R.color.ultra_tile_accent_5),
        context.ultraColor(R.color.ultra_tile_accent_6)
    )
    val idx = (pkg.hashCode() and 0x7FFFFFFF) % palette.size
    return palette[idx]
}

/**
 * Canonical SharedPreferences keys aligned with the full Jetpack Compose launcher
 * (GoogleTvLauncherScreen.kt & TvHomeWidgets.kt), plus safe legacy fallback migration helpers.
 */
object UltraLauncherPrefs {
    // Canonical Compose keys
    const val KEY_WALLPAPER_URI = "wallpaper_uri"
    const val KEY_SELECTED_TV_WALLPAPER = "selected_tv_wallpaper"
    const val KEY_NIGHT_WARMTH_INTENSITY = "night_warmth_intensity" // Float 0f..1f
    const val KEY_SLEEP_TIMER_END_MS = "sleep_timer_end_ms"
    const val KEY_SHOW_WIDGETS_STRIP = KEY_HOME_WIDGETS_ENABLED // "home_widgets_strip_enabled"
    const val KEY_SHOW_APP_LABELS = "show_app_labels"
    const val KEY_HIDDEN_PACKAGES = "hidden_packages"

    // Legacy Ultra-Lite keys migrated transparently on read
    private const val LEGACY_KEY_WALLPAPER_URI = "tv_wallpaper_uri"
    private const val LEGACY_KEY_NIGHT_WARMTH_INT = "ultra_night_warmth_level"
    private const val LEGACY_KEY_SLEEP_TIMER_END_MS = "ultra_sleep_timer_end_ms"
    private const val LEGACY_KEY_SHOW_WIDGETS_STRIP = "ultra_show_widgets_strip"
    private const val LEGACY_KEY_SHOW_APP_LABELS = "ultra_show_app_labels"
    private const val LEGACY_KEY_HIDDEN_PACKAGES = "ultra_hidden_packages"

    fun readWallpaperUri(prefs: SharedPreferences, defaultUri: String): String {
        val primary = prefs.getString(KEY_WALLPAPER_URI, null)?.takeIf { it.isNotBlank() }
        if (primary != null) return primary
        val mirror = prefs.getString(KEY_SELECTED_TV_WALLPAPER, null)?.takeIf { it.isNotBlank() }
        if (mirror != null) return mirror
        val legacy = prefs.getString(LEGACY_KEY_WALLPAPER_URI, null)?.takeIf { it.isNotBlank() }
        if (legacy != null) {
            prefs.edit()
                .putString(KEY_WALLPAPER_URI, legacy)
                .putString(KEY_SELECTED_TV_WALLPAPER, legacy)
                .apply()
            return legacy
        }
        return defaultUri
    }

    fun writeWallpaperUri(prefs: SharedPreferences, uri: String) {
        prefs.edit()
            .putString(KEY_WALLPAPER_URI, uri)
            .putString(KEY_SELECTED_TV_WALLPAPER, uri)
            .apply()
    }

    fun readNightWarmthIntensity(prefs: SharedPreferences): Float {
        if (prefs.contains(KEY_NIGHT_WARMTH_INTENSITY)) {
            return runCatching {
                prefs.getFloat(KEY_NIGHT_WARMTH_INTENSITY, 0f)
            }.getOrElse {
                // Guard if a previous build ever wrote an Int
                runCatching { prefs.getInt(KEY_NIGHT_WARMTH_INTENSITY, 0) / 100f }.getOrDefault(0f)
            }.coerceIn(0f, 1f)
        }
        if (prefs.contains(LEGACY_KEY_NIGHT_WARMTH_INT)) {
            val migrated = (prefs.getInt(LEGACY_KEY_NIGHT_WARMTH_INT, 0).coerceIn(0, 100)) / 100f
            prefs.edit().putFloat(KEY_NIGHT_WARMTH_INTENSITY, migrated).apply()
            return migrated
        }
        return 0f
    }

    fun readNightWarmthPercent(prefs: SharedPreferences): Int =
        (readNightWarmthIntensity(prefs) * 100f).roundToInt().coerceIn(0, 100)

    fun writeNightWarmthPercent(prefs: SharedPreferences, percent: Int) {
        val intensity = (percent.coerceIn(0, 100) / 100f).coerceIn(0f, 1f)
        prefs.edit().putFloat(KEY_NIGHT_WARMTH_INTENSITY, intensity).apply()
    }

    fun readSleepTimerEndMs(prefs: SharedPreferences): Long {
        if (prefs.contains(KEY_SLEEP_TIMER_END_MS)) {
            return prefs.getLong(KEY_SLEEP_TIMER_END_MS, 0L)
        }
        if (prefs.contains(LEGACY_KEY_SLEEP_TIMER_END_MS)) {
            val legacy = prefs.getLong(LEGACY_KEY_SLEEP_TIMER_END_MS, 0L)
            prefs.edit().putLong(KEY_SLEEP_TIMER_END_MS, legacy).apply()
            return legacy
        }
        return 0L
    }

    fun writeSleepTimerEndMs(prefs: SharedPreferences, endMs: Long) {
        prefs.edit().putLong(KEY_SLEEP_TIMER_END_MS, endMs).apply()
    }

    fun readShowWidgetsStrip(prefs: SharedPreferences): Boolean {
        if (prefs.contains(KEY_SHOW_WIDGETS_STRIP)) {
            return prefs.getBoolean(KEY_SHOW_WIDGETS_STRIP, false)
        }
        if (prefs.contains(LEGACY_KEY_SHOW_WIDGETS_STRIP)) {
            val legacy = prefs.getBoolean(LEGACY_KEY_SHOW_WIDGETS_STRIP, false)
            prefs.edit().putBoolean(KEY_SHOW_WIDGETS_STRIP, legacy).apply()
            return legacy
        }
        return false
    }

    fun readShowAppLabels(prefs: SharedPreferences): Boolean {
        if (prefs.contains(KEY_SHOW_APP_LABELS)) {
            return prefs.getBoolean(KEY_SHOW_APP_LABELS, true)
        }
        if (prefs.contains(LEGACY_KEY_SHOW_APP_LABELS)) {
            val legacy = prefs.getBoolean(LEGACY_KEY_SHOW_APP_LABELS, true)
            prefs.edit().putBoolean(KEY_SHOW_APP_LABELS, legacy).apply()
            return legacy
        }
        return true
    }

    fun readHiddenPackages(prefs: SharedPreferences): Set<String> {
        if (prefs.contains(KEY_HIDDEN_PACKAGES)) {
            return prefs.getStringSet(KEY_HIDDEN_PACKAGES, emptySet()).orEmpty()
        }
        if (prefs.contains(LEGACY_KEY_HIDDEN_PACKAGES)) {
            val legacy = prefs.getStringSet(LEGACY_KEY_HIDDEN_PACKAGES, emptySet()).orEmpty()
            prefs.edit().putStringSet(KEY_HIDDEN_PACKAGES, legacy.toSet()).apply()
            return legacy
        }
        return emptySet()
    }

    fun writeHiddenPackages(prefs: SharedPreferences, packages: Set<String>) {
        prefs.edit().putStringSet(KEY_HIDDEN_PACKAGES, packages.toSet()).apply()
    }
}
