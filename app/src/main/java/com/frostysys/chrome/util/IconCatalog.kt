package com.frostysys.chrome.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.graphics.PathParser
import org.json.JSONArray
import java.util.Locale

/**
 * Lazy-loaded catalog of 1,380+ searchable 24x24 SVG vector icons stored in
 * `assets/icons/icons_catalog.json`, rendered crisply via AndroidX `PathParser`
 * with zero third-party libraries.
 */
object IconCatalog {

    data class IconEntry(
        val id: String,
        val name: String,
        val category: String,
        val tags: String,
        val pathData: String
    )

    @Volatile
    private var cachedIcons: List<IconEntry>? = null

    private val bitmapCache = object : LruCache<String, Bitmap>(240) {}

    fun all(ctx: Context): List<IconEntry> {
        cachedIcons?.let { return it }
        synchronized(this) {
            cachedIcons?.let { return it }
            val loaded = runCatching {
                val json = ctx.assets.open("icons/icons_catalog.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val arr = JSONArray(json)
                ArrayList<IconEntry>(arr.length()).apply {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            IconEntry(
                                id = o.optString("i"),
                                name = o.optString("n"),
                                category = o.optString("c"),
                                tags = o.optString("t"),
                                pathData = o.optString("p")
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
            cachedIcons = loaded
            return loaded
        }
    }

    fun categories(ctx: Context): List<String> =
        listOf("all") + all(ctx).map { it.category }.distinct().sorted()

    fun findById(ctx: Context, id: String?): IconEntry? {
        if (id.isNullOrBlank()) return all(ctx).firstOrNull { it.id == "bolt" } ?: all(ctx).firstOrNull()
        return all(ctx).firstOrNull { it.id == id }
            ?: all(ctx).firstOrNull { it.id == "bolt" }
            ?: all(ctx).firstOrNull()
    }

    fun search(ctx: Context, query: String, category: String = "all"): List<IconEntry> {
        val q = query.trim().lowercase(Locale.US)
        val tokens = if (q.isBlank()) emptyList() else q.split(Regex("\\s+")).filter { it.isNotBlank() }
        val cat = category.lowercase(Locale.US)
        return all(ctx).filter { entry ->
            val catOk = cat == "all" || entry.category.equals(cat, ignoreCase = true)
            if (!catOk) return@filter false
            if (tokens.isEmpty()) true
            else {
                val hay = "${entry.id} ${entry.name} ${entry.category} ${entry.tags}".lowercase(Locale.US)
                tokens.all { hay.contains(it) }
            }
        }
    }

    fun renderBitmap(ctx: Context, iconId: String?, sizePx: Int, color: Int): Bitmap {
        val safeSize = sizePx.coerceIn(24, 192)
        val key = "${iconId.orEmpty()}:$safeSize:$color"
        bitmapCache.get(key)?.let { return it }

        val bmp = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val entry = findById(ctx, iconId)
        if (entry != null) {
            val scale = safeSize / 24f
            canvas.save()
            canvas.scale(scale, scale)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.9f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                this.color = color
            }
            runCatching {
                val path = PathParser.createPathFromPathData(entry.pathData)
                canvas.drawPath(path, paint)
            }.onFailure {
                paint.color = Color.WHITE
                canvas.drawCircle(12f, 12f, 6f, paint)
            }
            canvas.restore()
        }
        bitmapCache.put(key, bmp)
        return bmp
    }

    fun renderDrawable(ctx: Context, iconId: String?, sizeDp: Int = 24, color: Int = Color.WHITE): Drawable {
        val px = (sizeDp * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(24)
        return BitmapDrawable(ctx.resources, renderBitmap(ctx, iconId, px, color))
    }
}
