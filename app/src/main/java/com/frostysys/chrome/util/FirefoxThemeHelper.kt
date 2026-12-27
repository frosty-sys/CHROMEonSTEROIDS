package com.frostysys.chrome.util

import android.content.Context
import android.graphics.Color
import android.util.Log
import com.frostysys.chrome.data.ChromePrefs
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.ZipFile

data class FirefoxThemePalette(
    val extensionId: String,
    val name: String,
    val frameColor: Int? = null,
    val toolbarColor: Int? = null,
    val toolbarTextColor: Int? = null,
    val tabBackgroundTextColor: Int? = null,
    val toolbarFieldColor: Int? = null,
    val toolbarFieldTextColor: Int? = null,
    val iconsColor: Int? = null,
    val ntpBackgroundColor: Int? = null,
    val ntpTextColor: Int? = null,
    val popupColor: Int? = null,
    val popupTextColor: Int? = null,
    val accentColor: Int? = null
) {
    fun hasAnyColor(): Boolean =
        frameColor != null || toolbarColor != null || toolbarFieldColor != null ||
            ntpBackgroundColor != null || iconsColor != null || toolbarTextColor != null

    fun toJson(): JSONObject = JSONObject().apply {
        put("extensionId", extensionId)
        put("name", name)
        frameColor?.let { put("frameColor", it) }
        toolbarColor?.let { put("toolbarColor", it) }
        toolbarTextColor?.let { put("toolbarTextColor", it) }
        tabBackgroundTextColor?.let { put("tabBackgroundTextColor", it) }
        toolbarFieldColor?.let { put("toolbarFieldColor", it) }
        toolbarFieldTextColor?.let { put("toolbarFieldTextColor", it) }
        iconsColor?.let { put("iconsColor", it) }
        ntpBackgroundColor?.let { put("ntpBackgroundColor", it) }
        ntpTextColor?.let { put("ntpTextColor", it) }
        popupColor?.let { put("popupColor", it) }
        popupTextColor?.let { put("popupTextColor", it) }
        accentColor?.let { put("accentColor", it) }
    }

    companion object {
        fun fromJson(json: JSONObject): FirefoxThemePalette? {
            val id = json.optString("extensionId", "").trim()
            if (id.isEmpty()) return null
            fun optColor(k: String): Int? = if (json.has(k) && !json.isNull(k)) json.optInt(k) else null
            val p = FirefoxThemePalette(
                extensionId = id,
                name = json.optString("name", id),
                frameColor = optColor("frameColor"),
                toolbarColor = optColor("toolbarColor"),
                toolbarTextColor = optColor("toolbarTextColor"),
                tabBackgroundTextColor = optColor("tabBackgroundTextColor"),
                toolbarFieldColor = optColor("toolbarFieldColor"),
                toolbarFieldTextColor = optColor("toolbarFieldTextColor"),
                iconsColor = optColor("iconsColor"),
                ntpBackgroundColor = optColor("ntpBackgroundColor"),
                ntpTextColor = optColor("ntpTextColor"),
                popupColor = optColor("popupColor"),
                popupTextColor = optColor("popupTextColor"),
                accentColor = optColor("accentColor")
            )
            return if (p.hasAnyColor()) p else null
        }
    }
}

object FirefoxThemeHelper {
    private const val TAG = "FirefoxThemeHelper"

    fun getActivePalette(ctx: Context): FirefoxThemePalette? {
        val raw = ChromePrefs.getActiveFirefoxThemeJson(ctx) ?: return null
        return try {
            FirefoxThemePalette.fromJson(JSONObject(raw))
        } catch (_: Throwable) {
            null
        }
    }

    fun clearActiveTheme(ctx: Context, extensionId: String? = null) {
        if (extensionId == null) {
            ChromePrefs.setActiveFirefoxThemeJson(ctx, null)
            return
        }
        val current = getActivePalette(ctx)
        if (current?.extensionId == extensionId) {
            ChromePrefs.setActiveFirefoxThemeJson(ctx, null)
        }
    }

    fun extractAndSaveThemeFromXpi(
        ctx: Context,
        xpiFile: File,
        fallbackId: String? = null,
        fallbackName: String? = null
    ): FirefoxThemePalette? {
        return try {
            if (!xpiFile.exists() || !xpiFile.isFile) return null
            ZipFile(xpiFile).use { zip ->
                val entry = zip.getEntry("manifest.json") ?: return null
                val manifestText = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
                val manifest = JSONObject(manifestText)
                extractAndSaveThemeFromManifest(ctx, manifest, fallbackId, fallbackName)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed extracting theme from XPI ${xpiFile.name}: ${t.message}")
            null
        }
    }

    fun extractAndSaveThemeFromManifest(
        ctx: Context,
        manifest: JSONObject,
        fallbackId: String? = null,
        fallbackName: String? = null
    ): FirefoxThemePalette? {
        val themeObj = manifest.optJSONObject("theme") ?: return null
        val colors = themeObj.optJSONObject("colors") ?: return null
        val extId = manifest.optJSONObject("browser_specific_settings")
            ?.optJSONObject("gecko")
            ?.optString("id", "")
            ?.takeIf { it.isNotBlank() }
            ?: manifest.optJSONObject("applications")
                ?.optJSONObject("gecko")
                ?.optString("id", "")
                ?.takeIf { it.isNotBlank() }
            ?: fallbackId
            ?: return null
        val name = manifest.optString("name", fallbackName ?: extId)
            .takeIf { it.isNotBlank() && !it.startsWith("__MSG_") }
            ?: fallbackName
            ?: extId

        val palette = parseColorsObject(extId, name, colors) ?: return null
        ChromePrefs.setActiveFirefoxThemeJson(ctx, palette.toJson().toString())
        return palette
    }

    fun extractThemeFromAmoListing(
        ctx: Context,
        addonId: String,
        fallbackName: String? = null
    ): FirefoxThemePalette? {
        return try {
            val encodedId = java.net.URLEncoder.encode(addonId, "UTF-8")
            val url = URL("https://addons.mozilla.org/api/v5/addons/addon/$encodedId/")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            val obj = JSONObject(body)
            val type = obj.optString("type", "")
            if (type.isNotEmpty() && !type.equals("statictheme", ignoreCase = true) && !type.equals("theme", ignoreCase = true)) {
                return null
            }
            val nameObj = obj.optJSONObject("name")
            val name = nameObj?.optString("en-US", "")?.takeIf { it.isNotBlank() }
                ?: nameObj?.keys()?.let { if (it.hasNext()) nameObj.optString(it.next()) else null }
                ?: fallbackName
                ?: addonId

            val xpiUrl = obj.optJSONObject("current_version")
                ?.optJSONObject("file")
                ?.optString("url", "")
                ?.takeIf { it.startsWith("https://") }
                ?: return null

            val tmp = File.createTempFile("cos_theme_", ".xpi")
            return try {
                val xpiConn = (URL(xpiUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 12000
                    instanceFollowRedirects = true
                }
                if (xpiConn.responseCode !in 200..299) {
                    xpiConn.disconnect()
                    return null
                }
                xpiConn.inputStream.use { input ->
                    tmp.outputStream().use { out -> input.copyTo(out) }
                }
                xpiConn.disconnect()
                extractAndSaveThemeFromXpi(ctx, tmp, addonId, name)
            } finally {
                tmp.delete()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "AMO theme fallback failed for $addonId: ${t.message}")
            null
        }
    }

    private fun parseColorsObject(extId: String, name: String, colors: JSONObject): FirefoxThemePalette? {
        fun col(vararg keys: String): Int? {
            for (k in keys) {
                if (!colors.has(k) || colors.isNull(k)) continue
                val parsed = parseCssColor(colors.opt(k))
                if (parsed != null) return parsed
            }
            return null
        }

        val frame = col("frame", "frame_inactive", "accentcolor")
        val toolbar = col("toolbar", "frame")
        val toolbarText = col("toolbar_text", "bookmark_text", "textcolor", "tab_background_text")
        val tabBgText = col("tab_background_text", "toolbar_text", "textcolor")
        val field = col("toolbar_field", "toolbar_field_focus")
        val fieldText = col("toolbar_field_text", "toolbar_field_text_focus", "toolbar_text")
        val icons = col("icons", "icons_attention", "toolbar_text")
        val ntpBg = col("ntp_background", "frame", "toolbar")
        val ntpText = col("ntp_text", "toolbar_text", "tab_background_text")
        val popup = col("popup", "toolbar", "frame")
        val popupText = col("popup_text", "toolbar_text")
        val accent = col("tab_line", "icons_attention", "toolbar_field_border_focus", "button_background_active")

        val palette = FirefoxThemePalette(
            extensionId = extId,
            name = name,
            frameColor = frame,
            toolbarColor = toolbar,
            toolbarTextColor = toolbarText,
            tabBackgroundTextColor = tabBgText,
            toolbarFieldColor = field,
            toolbarFieldTextColor = fieldText,
            iconsColor = icons,
            ntpBackgroundColor = ntpBg,
            ntpTextColor = ntpText,
            popupColor = popup,
            popupTextColor = popupText,
            accentColor = accent
        )
        return if (palette.hasAnyColor()) palette else null
    }

    fun isColorDark(color: Int): Boolean {
        val r = Color.red(color) / 255.0
        val g = Color.green(color) / 255.0
        val b = Color.blue(color) / 255.0
        val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return lum < 0.52
    }

    fun contrastTextFor(bgColor: Int): Int =
        if (isColorDark(bgColor)) Color.parseColor("#F1F3F4") else Color.parseColor("#202124")

    fun parseCssColor(raw: Any?): Int? {
        if (raw == null) return null
        if (raw is org.json.JSONArray) {
            if (raw.length() < 3) return null
            val r = raw.optInt(0, 0).coerceIn(0, 255)
            val g = raw.optInt(1, 0).coerceIn(0, 255)
            val b = raw.optInt(2, 0).coerceIn(0, 255)
            val a = if (raw.length() >= 4) {
                val av = raw.optDouble(3, 1.0)
                if (av <= 1.0) (av * 255.0).toInt().coerceIn(0, 255) else av.toInt().coerceIn(0, 255)
            } else 255
            return Color.argb(a, r, g, b)
        }
        val s = raw.toString().trim().lowercase(Locale.US)
        if (s.isEmpty() || s == "transparent" || s == "none") return null
        return try {
            when {
                s.startsWith("#") -> {
                    val hex = s.removePrefix("#")
                    when (hex.length) {
                        3 -> {
                            val r = hex[0].toString().repeat(2)
                            val g = hex[1].toString().repeat(2)
                            val b = hex[2].toString().repeat(2)
                            Color.parseColor("#$r$g$b")
                        }
                        4 -> {
                            val r = hex[0].toString().repeat(2)
                            val g = hex[1].toString().repeat(2)
                            val b = hex[2].toString().repeat(2)
                            val a = hex[3].toString().repeat(2)
                            Color.parseColor("#$a$r$g$b")
                        }
                        6 -> Color.parseColor("#$hex")
                        8 -> {
                            // CSS #RRGGBBAA -> Android #AARRGGBB
                            val rr = hex.substring(0, 2)
                            val gg = hex.substring(2, 4)
                            val bb = hex.substring(4, 6)
                            val aa = hex.substring(6, 8)
                            Color.parseColor("#$aa$rr$gg$bb")
                        }
                        else -> null
                    }
                }
                s.startsWith("rgb(") || s.startsWith("rgba(") -> {
                    val inside = s.substringAfter("(").substringBefore(")")
                    val parts = inside.split(",", "/").map { it.trim() }.filter { it.isNotEmpty() }
                    if (parts.size < 3) return null
                    val r = parseChannel(parts[0])
                    val g = parseChannel(parts[1])
                    val b = parseChannel(parts[2])
                    val a = if (parts.size >= 4) {
                        val rawA = parts[3].removeSuffix("%").toDoubleOrNull() ?: 1.0
                        if (parts[3].endsWith("%")) (rawA / 100.0 * 255.0).toInt().coerceIn(0, 255)
                        else if (rawA <= 1.0) (rawA * 255.0).toInt().coerceIn(0, 255)
                        else rawA.toInt().coerceIn(0, 255)
                    } else 255
                    Color.argb(a, r, g, b)
                }
                s.startsWith("hsl(") || s.startsWith("hsla(") -> {
                    val inside = s.substringAfter("(").substringBefore(")")
                    val parts = inside.split(",", "/").map { it.trim() }.filter { it.isNotEmpty() }
                    if (parts.size < 3) return null
                    val h = ((parts[0].removeSuffix("deg").toFloatOrNull() ?: 0f) % 360f + 360f) % 360f
                    val sat = (parts[1].removeSuffix("%").toFloatOrNull() ?: 0f) / 100f
                    val light = (parts[2].removeSuffix("%").toFloatOrNull() ?: 0f) / 100f
                    val alpha = if (parts.size >= 4) {
                        val av = parts[3].toDoubleOrNull() ?: 1.0
                        if (av <= 1.0) (av * 255.0).toInt().coerceIn(0, 255) else av.toInt().coerceIn(0, 255)
                    } else 255
                    val c = (1f - kotlin.math.abs(2f * light - 1f)) * sat
                    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
                    val m = light - c / 2f
                    val (r1, g1, b1) = when {
                        h < 60f -> Triple(c, x, 0f)
                        h < 120f -> Triple(x, c, 0f)
                        h < 180f -> Triple(0f, c, x)
                        h < 240f -> Triple(0f, x, c)
                        h < 300f -> Triple(x, 0f, c)
                        else -> Triple(c, 0f, x)
                    }
                    Color.argb(
                        alpha,
                        ((r1 + m) * 255f).toInt().coerceIn(0, 255),
                        ((g1 + m) * 255f).toInt().coerceIn(0, 255),
                        ((b1 + m) * 255f).toInt().coerceIn(0, 255)
                    )
                }
                else -> Color.parseColor(s)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseChannel(token: String): Int {
        return if (token.endsWith("%")) {
            ((token.removeSuffix("%").toDoubleOrNull() ?: 0.0) / 100.0 * 255.0).toInt().coerceIn(0, 255)
        } else {
            (token.toDoubleOrNull() ?: 0.0).toInt().coerceIn(0, 255)
        }
    }
}
