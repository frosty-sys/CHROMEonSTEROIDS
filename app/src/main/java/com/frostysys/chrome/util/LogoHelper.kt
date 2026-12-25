package com.frostysys.chrome.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.ImageView
import com.frostysys.R
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.model.SearchEngine
import java.io.File
import java.io.FileOutputStream

data class LogoPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val drawableRes: Int
)

object LogoHelper {
    const val LOGO_SERUM_WHITE = "serum_white"
    const val LOGO_SERUM_DARK = "serum_dark"
    const val LOGO_TURBINE_WHITE = "turbine_white"
    const val LOGO_TURBINE_DARK = "turbine_dark"
    const val LOGO_CUSTOM = "custom"

    val PRESETS = listOf(
        LogoPreset(LOGO_SERUM_WHITE, "Turbo Serum (White)", "Default syringe emblem on crisp white", R.drawable.logo_serum_white),
        LogoPreset(LOGO_SERUM_DARK, "Turbo Serum (Dark)", "Glowing serum emblem on dark obsidian", R.drawable.logo_serum_dark),
        LogoPreset(LOGO_TURBINE_WHITE, "Clean Turbine (White)", "Minimal browser wheel on white", R.drawable.logo_turbine_white),
        LogoPreset(LOGO_TURBINE_DARK, "Clean Turbine (Dark)", "Minimal browser wheel on dark obsidian", R.drawable.logo_turbine_dark)
    )

    fun getCustomLogoFile(ctx: Context): File = File(ctx.filesDir, "custom_app_logo.png")

    fun saveCustomLogoFromUri(ctx: Context, uri: Uri): Boolean {
        return runCatching {
            val resolver = ctx.contentResolver
            val raw = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return false
            val maxSide = 512
            val scaled = if (raw.width > maxSide || raw.height > maxSide) {
                val ratio = minOf(maxSide.toFloat() / raw.width, maxSide.toFloat() / raw.height)
                val nw = (raw.width * ratio).toInt().coerceAtLeast(1)
                val nh = (raw.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(raw, nw, nh, true)
            } else raw
            val out = getCustomLogoFile(ctx)
            FileOutputStream(out).use { fos ->
                scaled.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            if (scaled !== raw) raw.recycle()
            ChromePrefs.setSelectedLogoStyle(ctx, LOGO_CUSTOM)
            ChromePrefs.setCustomLogoPath(ctx, out.absolutePath)
            true
        }.getOrDefault(false)
    }

    fun applySelectedLogo(ctx: Context, imageView: ImageView) {
        val style = ChromePrefs.getSelectedLogoStyle(ctx)
        if (style == LOGO_CUSTOM) {
            val path = ChromePrefs.getCustomLogoPath(ctx)
            val file = if (path.isNotBlank()) File(path) else getCustomLogoFile(ctx)
            if (file.exists()) {
                val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                if (bmp != null) {
                    imageView.setImageBitmap(bmp)
                    return
                }
            }
        }
        val preset = PRESETS.firstOrNull { it.id == style } ?: PRESETS.first()
        imageView.setImageResource(preset.drawableRes)
    }

    fun selectedLogoLabel(ctx: Context): String {
        val style = ChromePrefs.getSelectedLogoStyle(ctx)
        if (style == LOGO_CUSTOM && getCustomLogoFile(ctx).exists()) return "Custom image"
        return PRESETS.firstOrNull { it.id == style }?.title ?: PRESETS.first().title
    }

    fun getSearchEngineIconRes(engine: SearchEngine): Int = when (engine) {
        SearchEngine.GOOGLE -> R.drawable.ic_engine_google
        SearchEngine.BING -> R.drawable.ic_engine_bing
        SearchEngine.DUCKDUCKGO -> R.drawable.ic_engine_duckduckgo
        SearchEngine.BRAVE -> R.drawable.ic_engine_brave
        SearchEngine.YAHOO -> R.drawable.ic_engine_yahoo
    }
}
