package com.frostysys.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.annotation.FontRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.frostysys.R
import java.util.concurrent.ConcurrentHashMap

data class AppFontOption(
    val id: String,
    val displayName: String,
    @FontRes val fontResId: Int?
)

/**
 * Persistent global typography manager supporting System Default, RNA Default, + 50 bundled aesthetic Google Fonts.
 * Defaults to System Default on Android TV devices and RNA Default on phones/tablets.
 * Switching fonts updates Compose state live across both Android TV and Mobile screens.
 */
object AppFontManager {
    private const val PREFS_NAME = "rna_app_font_prefs"
    private const val KEY_SELECTED_FONT_ID = "selected_font_id"
    const val SYSTEM_DEFAULT_FONT_ID = "system_default"
    const val RNA_DEFAULT_FONT_ID = "default"
    const val DEFAULT_FONT_ID = RNA_DEFAULT_FONT_ID

    val allFonts: List<AppFontOption> = listOf(
        AppFontOption(SYSTEM_DEFAULT_FONT_ID, "System Default", null),
        AppFontOption(RNA_DEFAULT_FONT_ID, "RNA Default", null),

        // Modern Geometric & Clean Sans (16)
        AppFontOption("inter", "Inter", R.font.inter),
        AppFontOption("outfit", "Outfit", R.font.outfit),
        AppFontOption("poppins", "Poppins", R.font.poppins),
        AppFontOption("montserrat", "Montserrat", R.font.montserrat),
        AppFontOption("dm_sans", "DM Sans", R.font.dm_sans),
        AppFontOption("manrope", "Manrope", R.font.manrope),
        AppFontOption("sora", "Sora", R.font.sora),
        AppFontOption("urbanist", "Urbanist", R.font.urbanist),
        AppFontOption("syne", "Syne", R.font.syne),
        AppFontOption("rubik", "Rubik", R.font.rubik),
        AppFontOption("raleway", "Raleway", R.font.raleway),
        AppFontOption("quicksand", "Quicksand", R.font.quicksand),
        AppFontOption("nunito", "Nunito", R.font.nunito),
        AppFontOption("lexend", "Lexend", R.font.lexend),
        AppFontOption("figtree", "Figtree", R.font.figtree),
        AppFontOption("onest", "Onest", R.font.onest),

        // Humanist & Neo-Grotesk Sans (10)
        AppFontOption("work_sans", "Work Sans", R.font.work_sans),
        AppFontOption("barlow", "Barlow", R.font.barlow),
        AppFontOption("karla", "Karla", R.font.karla),
        AppFontOption("archivo", "Archivo", R.font.archivo),
        AppFontOption("bricolage_grotesque", "Bricolage Grotesque", R.font.bricolage_grotesque),
        AppFontOption("be_vietnam_pro", "Be Vietnam Pro", R.font.be_vietnam_pro),
        AppFontOption("albert_sans", "Albert Sans", R.font.albert_sans),
        AppFontOption("jost", "Jost", R.font.jost),
        AppFontOption("josefin_sans", "Josefin Sans", R.font.josefin_sans),
        AppFontOption("exo_2", "Exo 2", R.font.exo_2),

        // Editorial & Luxury Serif (10)
        AppFontOption("playfair_display", "Playfair Display", R.font.playfair_display),
        AppFontOption("lora", "Lora", R.font.lora),
        AppFontOption("merriweather", "Merriweather", R.font.merriweather),
        AppFontOption("cormorant_garamond", "Cormorant Garamond", R.font.cormorant_garamond),
        AppFontOption("dm_serif_display", "DM Serif Display", R.font.dm_serif_display),
        AppFontOption("fraunces", "Fraunces", R.font.fraunces),
        AppFontOption("instrument_serif", "Instrument Serif", R.font.instrument_serif),
        AppFontOption("libre_baskerville", "Libre Baskerville", R.font.libre_baskerville),
        AppFontOption("bodoni_moda", "Bodoni Moda", R.font.bodoni_moda),
        AppFontOption("newsreader", "Newsreader", R.font.newsreader),

        // Display, Futuristic & Character (9)
        AppFontOption("bebas_neue", "Bebas Neue", R.font.bebas_neue),
        AppFontOption("oswald", "Oswald", R.font.oswald),
        AppFontOption("orbitron", "Orbitron", R.font.orbitron),
        AppFontOption("audiowide", "Audiowide", R.font.audiowide),
        AppFontOption("cinzel", "Cinzel", R.font.cinzel),
        AppFontOption("abril_fatface", "Abril Fatface", R.font.abril_fatface),
        AppFontOption("righteous", "Righteous", R.font.righteous),
        AppFontOption("fredoka", "Fredoka", R.font.fredoka),
        AppFontOption("comfortaa", "Comfortaa", R.font.comfortaa),

        // Handcrafted & Monospace Aesthetic (5)
        AppFontOption("caveat", "Caveat", R.font.caveat),
        AppFontOption("pacifico", "Pacifico", R.font.pacifico),
        AppFontOption("space_mono", "Space Mono", R.font.space_mono),
        AppFontOption("ibm_plex_mono", "IBM Plex Mono", R.font.ibm_plex_mono),
        AppFontOption("fira_code", "Fira Code", R.font.fira_code)
    )

    private val fontsById: Map<String, AppFontOption> = allFonts.associateBy { it.id }
    private val familyCache = ConcurrentHashMap<String, FontFamily>()

    @Volatile
    private var initialized = false

    var selectedFontId: String by mutableStateOf(RNA_DEFAULT_FONT_ID)
        private set

    private fun isAndroidTvDevice(context: Context): Boolean {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        if (uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return true
        val pm = context.packageManager
        val hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val hasTouch = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        return hasLeanback && !hasTouch
    }

    fun defaultFontIdForDevice(context: Context): String {
        return if (isAndroidTvDevice(context)) SYSTEM_DEFAULT_FONT_ID else RNA_DEFAULT_FONT_ID
    }

    fun init(context: Context) {
        if (initialized) return
        val deviceDefault = defaultFontIdForDevice(context)
        val saved = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED_FONT_ID, null)
            ?.takeIf { fontsById.containsKey(it) }
            ?: deviceDefault
        selectedFontId = saved
        initialized = true
    }

    fun selectFont(context: Context, fontId: String) {
        val validId = if (fontsById.containsKey(fontId)) fontId else defaultFontIdForDevice(context)
        selectedFontId = validId
        initialized = true
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_FONT_ID, validId)
            .apply()
    }

    val selectedOption: AppFontOption
        get() = fontsById[selectedFontId] ?: allFonts.first()

    private val systemDefaultRegularFamily: FontFamily by lazy {
        FontFamily(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL))
    }

    private val systemDefaultMonoFamily: FontFamily by lazy {
        FontFamily(android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.NORMAL))
    }

    fun getPreviewFontFamily(option: AppFontOption): FontFamily {
        if (option.id == SYSTEM_DEFAULT_FONT_ID) return systemDefaultRegularFamily
        val resId = option.fontResId ?: return DefaultDisplayFontFamily
        return familyCache.getOrPut(option.id) {
            buildFullWeightFontFamily(resId)
        }
    }

    val activeDisplayFontFamily: FontFamily
        get() {
            val opt = selectedOption
            if (opt.id == SYSTEM_DEFAULT_FONT_ID) return systemDefaultRegularFamily
            val resId = opt.fontResId ?: return DefaultDisplayFontFamily
            return familyCache.getOrPut(opt.id) { buildFullWeightFontFamily(resId) }
        }

    val activeBodyFontFamily: FontFamily
        get() {
            val opt = selectedOption
            if (opt.id == SYSTEM_DEFAULT_FONT_ID) return systemDefaultRegularFamily
            val resId = opt.fontResId ?: return DefaultBodyFontFamily
            return familyCache.getOrPut(opt.id) { buildFullWeightFontFamily(resId) }
        }

    val activeMonoFontFamily: FontFamily
        get() {
            val opt = selectedOption
            if (opt.id == SYSTEM_DEFAULT_FONT_ID) return systemDefaultMonoFamily
            val resId = opt.fontResId ?: return DefaultMonoFontFamily
            return familyCache.getOrPut(opt.id) { buildFullWeightFontFamily(resId) }
        }

    private fun buildFullWeightFontFamily(@FontRes resId: Int): FontFamily = FontFamily(
        Font(resId, FontWeight.Light),
        Font(resId, FontWeight.Normal),
        Font(resId, FontWeight.Medium),
        Font(resId, FontWeight.SemiBold),
        Font(resId, FontWeight.Bold),
        Font(resId, FontWeight.ExtraBold),
        Font(resId, FontWeight.Black)
    )
}
