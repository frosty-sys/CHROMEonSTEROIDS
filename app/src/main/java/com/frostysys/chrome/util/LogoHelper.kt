package com.frostysys.chrome.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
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
    const val LOGO_SERUM = "serum"
    const val LOGO_CHROME = "chrome"
    const val LOGO_CUSTOM = "custom"

    const val APP_NAME_FULL = "chrome_on_steroids"
    const val APP_NAME_SHORT = "chrome"

    // Trimmed to 2 crisp transparent vector presets (zero black/white background boxes in-app!)
    val PRESETS = listOf(
        LogoPreset(
            LOGO_SERUM,
            "Chrome on Steroids (Serum)",
            "Plain transparent Chrome wheel + Turbo Serum syringe",
            R.drawable.logo_chrome_steroids_vector
        ),
        LogoPreset(
            LOGO_CHROME,
            "Classic Chrome",
            "Plain transparent authentic Chrome icon",
            R.drawable.logo_classic_chrome_vector
        )
    )

    fun normalizeStyleId(raw: String?): String = when (raw) {
        LOGO_CHROME, "turbine_white", "turbine_dark" -> LOGO_CHROME
        LOGO_CUSTOM -> LOGO_CUSTOM
        else -> LOGO_SERUM
    }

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
        val style = normalizeStyleId(ChromePrefs.getSelectedLogoStyle(ctx))
        imageView.background = null
        imageView.imageTintList = null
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
        val style = normalizeStyleId(ChromePrefs.getSelectedLogoStyle(ctx))
        if (style == LOGO_CUSTOM && getCustomLogoFile(ctx).exists()) return "Custom image"
        return PRESETS.firstOrNull { it.id == style }?.title ?: PRESETS.first().title
    }

    fun getSelectedLogoRes(ctx: Context): Int = when (normalizeStyleId(ChromePrefs.getSelectedLogoStyle(ctx))) {
        LOGO_CHROME -> R.drawable.logo_classic_chrome_vector
        else -> R.drawable.logo_chrome_steroids_vector
    }

    fun applyLauncherIdentity(ctx: Context, appNameMode: String, logoStyle: String) {
        val pm = ctx.packageManager
        // Package name is applicationId (com.frostysys.chromeonsteroids), while Gradle expands
        // relative manifest activity-alias names (".Launcher*") against namespace (com.frostysys).
        val appPkg = ctx.packageName
        val manifestNs = "com.frostysys"
        val normStyle = normalizeStyleId(logoStyle)
        val useShort = appNameMode == APP_NAME_SHORT
        val useChromeIcon = normStyle == LOGO_CHROME

        val targetAlias = when {
            !useShort && !useChromeIcon -> "$manifestNs.LauncherSerumFull"
            useShort && !useChromeIcon -> "$manifestNs.LauncherSerumShort"
            !useShort && useChromeIcon -> "$manifestNs.LauncherChromeFull"
            else -> "$manifestNs.LauncherChromeShort"
        }

        val allAliases = listOf(
            "$manifestNs.LauncherSerumFull",
            "$manifestNs.LauncherSerumShort",
            "$manifestNs.LauncherChromeFull",
            "$manifestNs.LauncherChromeShort"
        )
        // Enable the target alias FIRST so the launcher never sees zero launcher activities
        runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(appPkg, targetAlias),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        allAliases.filter { it != targetAlias }.forEach { className ->
            runCatching {
                pm.setComponentEnabledSetting(
                    ComponentName(appPkg, className),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }

    fun getSearchEngineIconRes(engine: SearchEngine): Int = when (engine) {
        SearchEngine.GOOGLE -> R.drawable.ic_engine_google
        SearchEngine.BING -> R.drawable.ic_engine_bing
        SearchEngine.DUCKDUCKGO -> R.drawable.ic_engine_duckduckgo
        SearchEngine.BRAVE -> R.drawable.ic_engine_brave
        SearchEngine.YAHOO -> R.drawable.ic_engine_yahoo
    }
}
