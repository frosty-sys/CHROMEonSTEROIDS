package com.frostysys.chrome.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.util.LruCache
import android.widget.ImageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object FaviconLoader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = object : LruCache<String, Bitmap>(128) {}

    private val palette = intArrayOf(
        Color.parseColor("#4285F4"),
        Color.parseColor("#EA4335"),
        Color.parseColor("#34A853"),
        Color.parseColor("#FBBC04"),
        Color.parseColor("#9C27B0"),
        Color.parseColor("#00897B"),
        Color.parseColor("#3949AB"),
        Color.parseColor("#E65100")
    )

    fun extractHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return runCatching { Uri.parse(url).host.orEmpty().removePrefix("www.") }.getOrDefault("")
    }

    fun load(imageView: ImageView, url: String?, fallbackLabel: String? = null) {
        val host = extractHost(url)
        if (host.isBlank()) {
            imageView.setImageBitmap(createLetterIcon(fallbackLabel ?: "C", "chrome"))
            return
        }
        imageView.tag = host
        cache.get(host)?.let {
            imageView.setImageBitmap(it)
            return
        }
        imageView.setImageBitmap(createLetterIcon(host, host))
        scope.launch {
            val bmp = fetchFavicon(host)
            if (bmp != null) {
                cache.put(host, bmp)
                withContext(Dispatchers.Main) {
                    if (imageView.tag == host) {
                        imageView.setImageBitmap(bmp)
                    }
                }
            }
        }
    }

    private fun fetchFavicon(host: String): Bitmap? {
        return runCatching {
            val iconUrl = "https://www.google.com/s2/favicons?sz=128&domain=${Uri.encode(host)}"
            val conn = (URL(iconUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4_000
                readTimeout = 4_000
                instanceFollowRedirects = true
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { BitmapFactory.decodeStream(it) }
            } else null
        }.getOrNull()
    }

    fun createLetterIcon(label: String, seed: String): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val colorIdx = Math.abs(seed.hashCode()) % palette.size
        paint.color = palette[colorIdx]
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        val ch = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "W"
        paint.color = if (palette[colorIdx] == Color.parseColor("#FBBC04")) Color.parseColor("#202124") else Color.WHITE
        paint.textSize = 44f
        paint.isFakeBoldText = true
        paint.textAlign = Paint.Align.CENTER
        val bounds = Rect()
        paint.getTextBounds(ch, 0, ch.length, bounds)
        canvas.drawText(ch, size / 2f, size / 2f + bounds.height() / 2f, paint)
        return bmp
    }

    fun displayHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val host = extractHost(url)
        return if (host.isNotBlank()) host else url.take(40)
    }

    fun isSecureUrl(url: String?): Boolean =
        url?.lowercase(Locale.US)?.startsWith("https://") == true
}
