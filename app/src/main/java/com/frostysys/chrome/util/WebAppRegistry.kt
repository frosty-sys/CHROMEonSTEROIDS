package com.frostysys.chrome.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.widget.Toast
import com.frostysys.chrome.ui.WebAppActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class InstalledWebApp(
    val id: String,
    val name: String,
    val startUrl: String,
    val origin: String,
    val display: String = "standalone",
    val themeColor: String = "",
    val iconPath: String = "",
    val installedAt: Long = System.currentTimeMillis()
)

data class WebAppMetadata(
    val name: String,
    val startUrl: String,
    val origin: String,
    val display: String,
    val themeColor: String,
    val iconBitmap: Bitmap?
)

/**
 * Persistent registry of user-installed Web Apps + PWA manifest/icon fetcher +
 * broadcast receiver invoked by Android's native Pin Shortcut confirmation.
 */
object WebAppRegistry {
    private const val PREFS_NAME = "cos_webapp_registry"
    private const val KEY_APPS = "installed_apps_json"

    const val ACTION_WEBAPP_PINNED = "com.frostysys.chromeonsteroids.ACTION_WEBAPP_PINNED"
    const val EXTRA_APP_ID = "extra_app_id"
    const val EXTRA_APP_NAME = "extra_app_name"
    const val EXTRA_START_URL = "extra_start_url"
    const val EXTRA_ORIGIN = "extra_origin"
    const val EXTRA_DISPLAY = "extra_display"
    const val EXTRA_THEME_COLOR = "extra_theme_color"
    const val EXTRA_ICON_PATH = "extra_icon_path"

    fun computeOrigin(url: String): String = runCatching {
        val u = Uri.parse(url)
        val scheme = u.scheme?.lowercase(Locale.US) ?: "https"
        val host = u.host.orEmpty()
        val port = u.port
        if (port > 0 && !((scheme == "https" && port == 443) || (scheme == "http" && port == 80))) {
            "$scheme://$host:$port"
        } else {
            "$scheme://$host"
        }
    }.getOrDefault(url)

    fun shortcutIdFor(origin: String, startUrl: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$origin|$startUrl".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "webapp_${hex.take(24)}"
    }

    fun list(ctx: Context): List<InstalledWebApp> {
        val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_APPS, "[]").orEmpty()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val startUrl = o.optString("startUrl")
                if (id.isBlank() || startUrl.isBlank()) continue
                add(
                    InstalledWebApp(
                        id = id,
                        name = o.optString("name", FaviconLoader.displayHost(startUrl)),
                        startUrl = startUrl,
                        origin = o.optString("origin", computeOrigin(startUrl)),
                        display = o.optString("display", "standalone"),
                        themeColor = o.optString("themeColor", ""),
                        iconPath = o.optString("iconPath", ""),
                        installedAt = o.optLong("installedAt", 0L)
                    )
                )
            }
        }
    }

    fun save(ctx: Context, app: InstalledWebApp) {
        val existing = list(ctx).filterNot { it.id == app.id }.toMutableList()
        existing.add(0, app)
        val arr = JSONArray()
        existing.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("startUrl", a.startUrl)
                    .put("origin", a.origin)
                    .put("display", a.display)
                    .put("themeColor", a.themeColor)
                    .put("iconPath", a.iconPath)
                    .put("installedAt", a.installedAt)
            )
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APPS, arr.toString())
            .apply()
    }

    fun remove(ctx: Context, id: String) {
        val target = list(ctx).firstOrNull { it.id == id }
        if (target?.iconPath?.isNotBlank() == true) {
            runCatching { File(target.iconPath).delete() }
        }
        val remaining = list(ctx).filterNot { it.id == id }
        val arr = JSONArray()
        remaining.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("startUrl", a.startUrl)
                    .put("origin", a.origin)
                    .put("display", a.display)
                    .put("themeColor", a.themeColor)
                    .put("iconPath", a.iconPath)
                    .put("installedAt", a.installedAt)
            )
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APPS, arr.toString())
            .apply()
    }

    fun saveIconToDisk(ctx: Context, appId: String, bitmap: Bitmap): String {
        return runCatching {
            val dir = File(ctx.filesDir, "webapp_icons").apply { mkdirs() }
            val safeId = appId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(dir, "$safeId.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
            file.absolutePath
        }.getOrDefault("")
    }

    fun loadIcon(ctx: Context, app: InstalledWebApp): Bitmap? {
        if (app.iconPath.isBlank()) return null
        return runCatching {
            val f = File(app.iconPath)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        }.getOrNull()
    }

    fun buildLaunchIntent(ctx: Context, startUrl: String, title: String): Intent {
        return Intent(ctx, WebAppActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(startUrl)
            putExtra(WebAppActivity.EXTRA_URL, startUrl)
            putExtra(WebAppActivity.EXTRA_TITLE, title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        }
    }

    /** Creates an adaptive-icon-safe bitmap (centered icon inside 192×192 canvas with background). */
    fun createAdaptiveBitmap(source: Bitmap, bgHex: String? = null): Bitmap {
        val size = 192
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bgColor = runCatching {
            if (!bgHex.isNullOrBlank()) Color.parseColor(bgHex.trim()) else Color.WHITE
        }.getOrDefault(Color.WHITE)
        canvas.drawColor(bgColor)
        val pad = (size * 0.18f).toInt()
        val dst = RectF(pad.toFloat(), pad.toFloat(), (size - pad).toFloat(), (size - pad).toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, Rect(0, 0, source.width, source.height), dst, paint)
        return out
    }

    suspend fun fetchMetadata(pageUrl: String, fallbackTitle: String): WebAppMetadata = withContext(Dispatchers.IO) {
        val cleanUrl = pageUrl.trim()
        val origin = computeOrigin(cleanUrl)
        var bestName = fallbackTitle.trim().ifBlank { FaviconLoader.displayHost(cleanUrl) }
        var startUrl = cleanUrl
        var display = "standalone"
        var themeColor = ""
        val iconCandidates = mutableListOf<Pair<Int, String>>()

        val html = fetchText(cleanUrl, maxBytes = 250_000)
        if (!html.isNullOrBlank()) {
            // <title> fallback
            if (fallbackTitle.isBlank()) {
                Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(html)?.groupValues?.getOrNull(1)?.trim()
                    ?.takeIf { it.isNotBlank() }?.let { bestName = it.take(40) }
            }
            // <link rel="manifest" href="...">
            val manifestHref = extractLinkHref(html, "manifest")
            if (!manifestHref.isNullOrBlank()) {
                val manifestUrl = resolveUrl(cleanUrl, manifestHref)
                val manifestText = fetchText(manifestUrl, maxBytes = 120_000)
                if (!manifestText.isNullOrBlank()) {
                    runCatching {
                        val m = JSONObject(manifestText)
                        val shortName = m.optString("short_name").trim()
                        val fullName = m.optString("name").trim()
                        if (shortName.isNotBlank()) bestName = shortName
                        else if (fullName.isNotBlank()) bestName = fullName
                        m.optString("start_url").trim().takeIf { it.isNotBlank() }?.let {
                            val resolvedStart = resolveUrl(manifestUrl, it)
                            if (computeOrigin(resolvedStart) == origin) startUrl = resolvedStart
                        }
                        m.optString("display").trim().takeIf { it.isNotBlank() }?.let { display = it }
                        m.optString("theme_color").trim().takeIf { it.isNotBlank() }?.let { themeColor = it }
                        val icons = m.optJSONArray("icons")
                        if (icons != null) {
                            for (i in 0 until icons.length()) {
                                val ico = icons.optJSONObject(i) ?: continue
                                val src = ico.optString("src").trim()
                                if (src.isBlank() || src.endsWith(".svg", true)) continue
                                val sizesStr = ico.optString("sizes", "0x0")
                                val sz = sizesStr.split(" ").mapNotNull {
                                    it.substringBefore('x').substringBefore('X').toIntOrNull()
                                }.maxOrNull() ?: 64
                                iconCandidates.add(sz to resolveUrl(manifestUrl, src))
                            }
                        }
                    }
                }
            }
            // <link rel="apple-touch-icon" ...> / <link rel="icon" ...>
            Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html).forEach { match ->
                val tag = match.value
                val rel = Regex("rel\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1).orEmpty().lowercase(Locale.US)
                if (rel.contains("apple-touch-icon") || rel == "icon" || rel.contains("shortcut icon")) {
                    val href = Regex("href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1).orEmpty()
                    if (href.isNotBlank() && !href.endsWith(".svg", true) && !href.startsWith("data:", true)) {
                        val sizes = Regex("sizes\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1).orEmpty()
                        val sz = sizes.substringBefore('x').substringBefore('X').toIntOrNull()
                            ?: if (rel.contains("apple-touch-icon")) 180 else 64
                        iconCandidates.add(sz to resolveUrl(cleanUrl, href))
                    }
                }
            }
        }

        val host = runCatching { Uri.parse(cleanUrl).host.orEmpty() }.getOrDefault("")
        if (host.isNotBlank()) {
            iconCandidates.add(128 to "https://www.google.com/s2/favicons?sz=128&domain=${Uri.encode(host)}")
            iconCandidates.add(32 to "$origin/favicon.ico")
        }

        var bitmap: Bitmap? = null
        for ((_, url) in iconCandidates.sortedByDescending { it.first }) {
            val bmp = fetchBitmap(url)
            if (bmp != null && bmp.width >= 16 && bmp.height >= 16) {
                bitmap = bmp
                break
            }
        }

        WebAppMetadata(
            name = bestName.take(40),
            startUrl = startUrl,
            origin = origin,
            display = display,
            themeColor = themeColor,
            iconBitmap = bitmap
        )
    }

    private fun extractLinkHref(html: String, relMatch: String): String? {
        Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html).forEach { match ->
            val tag = match.value
            val rel = Regex("rel\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1).orEmpty()
            if (rel.equals(relMatch, ignoreCase = true)) {
                val href = Regex("href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1)
                if (!href.isNullOrBlank()) return href
            }
        }
        return null
    }

    private fun resolveUrl(baseUrl: String, relative: String): String = runCatching {
        URI(baseUrl).resolve(relative).toString()
    }.getOrDefault(relative)

    private fun fetchText(url: String, maxBytes: Int): String? = runCatching {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return null
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 6000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/134.0.0.0 Mobile Safari/537.36")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { input ->
                val buf = ByteArray(4096)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (total < maxBytes) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    out.write(buf, 0, n)
                }
                String(out.toByteArray(), Charsets.UTF_8)
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun fetchBitmap(url: String): Bitmap? = runCatching {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return null
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 5000
            instanceFollowRedirects = true
        }
        try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { BitmapFactory.decodeStream(it) }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

class WebAppPinnedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != WebAppRegistry.ACTION_WEBAPP_PINNED) return
        val id = intent.getStringExtra(WebAppRegistry.EXTRA_APP_ID).orEmpty()
        val startUrl = intent.getStringExtra(WebAppRegistry.EXTRA_START_URL).orEmpty()
        if (id.isBlank() || startUrl.isBlank()) return
        val app = InstalledWebApp(
            id = id,
            name = intent.getStringExtra(WebAppRegistry.EXTRA_APP_NAME).orEmpty().ifBlank { FaviconLoader.displayHost(startUrl) },
            startUrl = startUrl,
            origin = intent.getStringExtra(WebAppRegistry.EXTRA_ORIGIN).orEmpty().ifBlank { WebAppRegistry.computeOrigin(startUrl) },
            display = intent.getStringExtra(WebAppRegistry.EXTRA_DISPLAY).orEmpty().ifBlank { "standalone" },
            themeColor = intent.getStringExtra(WebAppRegistry.EXTRA_THEME_COLOR).orEmpty(),
            iconPath = intent.getStringExtra(WebAppRegistry.EXTRA_ICON_PATH).orEmpty(),
            installedAt = System.currentTimeMillis()
        )
        WebAppRegistry.save(context, app)
        Toast.makeText(context, "${app.name} added to Home screen", Toast.LENGTH_SHORT).show()
    }
}
