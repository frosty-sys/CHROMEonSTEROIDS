package com.frostysys.ui.tv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.util.concurrent.Executors

/**
 * Pure Android View lazy icon/banner loader for Ultra Lite Mode.
 * - Zero Compose, zero fade/alpha animations.
 * - Bounded LruCache sized strictly for low-RAM TVs (max 12 MB).
 * - Decodes off-thread with inSampleSize downsampling and optional RGB_565 bitmaps.
 * - Tag-checks ImageViews so recycled RecyclerView ViewHolders never flash stale art.
 */
object UltraIconLoader {
    private val maxCacheBytes: Int = minOf(
        (Runtime.getRuntime().maxMemory() / 20L).toInt().coerceAtLeast(3 * 1024 * 1024),
        8 * 1024 * 1024
    )

    private val cache = object : LruCache<String, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val executor = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "ultra-icon-loader").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
        }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    fun clear() {
        cache.evictAll()
    }

    fun loadInto(
        context: Context,
        imageView: ImageView,
        packageName: String,
        targetWidthPx: Int,
        targetHeightPx: Int,
        preferBanner: Boolean = true
    ) {
        val lowMem = TvPerformanceMode.isUltraLowMemBitmaps
        val cacheKey = "$packageName|${if (preferBanner) "b" else "i"}|${targetWidthPx}x${targetHeightPx}|${if (lowMem) 565 else 888}"
        imageView.tag = cacheKey

        val cached = cache.get(cacheKey)
        if (cached != null && !cached.isRecycled) {
            imageView.setImageBitmap(cached)
            return
        }

        // Clear immediately without placeholder allocation or alpha transition
        imageView.setImageDrawable(null)
        val appCtx = context.applicationContext

        executor.execute {
            val bmp = runCatching {
                decodeFromDiskOrPm(appCtx, packageName, targetWidthPx, targetHeightPx, preferBanner, lowMem)
            }.getOrNull() ?: return@execute

            cache.put(cacheKey, bmp)
            mainHandler.post {
                if (imageView.isAttachedToWindow && imageView.tag == cacheKey && !bmp.isRecycled) {
                    imageView.setImageBitmap(bmp)
                }
            }
        }
    }

    private fun decodeFromDiskOrPm(
        context: Context,
        packageName: String,
        reqW: Int,
        reqH: Int,
        preferBanner: Boolean,
        lowMem: Boolean
    ): Bitmap? {
        val safeW = reqW.coerceAtLeast(32)
        val safeH = reqH.coerceAtLeast(32)
        val config = if (lowMem) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888

        // 1. Try existing disk cache created by RNA launcher
        val safeName = packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dir = File(context.filesDir, "fav_icons_cache")
        val candidates = if (preferBanner) {
            listOf(File(dir, "${safeName}_banner.png"), File(dir, "$safeName.png"))
        } else {
            listOf(File(dir, "$safeName.png"))
        }
        for (file in candidates) {
            if (file.exists() && file.length() > 64L) {
                val decoded = decodeSampledFile(file.absolutePath, safeW, safeH, config)
                if (decoded != null) return decoded
            }
        }

        // 2. Fallback to PackageManager banner / icon, rendered directly to downsampled bounds
        val pm = context.packageManager
        val drawable: Drawable? = if (preferBanner) {
            runCatching { pm.getApplicationBanner(packageName) }.getOrNull()
                ?: runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
        } else {
            runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
        }
        if (drawable == null) return null

        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            val src = drawable.bitmap
            val scale = minOf(safeW.toFloat() / src.width.coerceAtLeast(1), safeH.toFloat() / src.height.coerceAtLeast(1), 1f)
            val dstW = (src.width * scale).toInt().coerceAtLeast(1)
            val dstH = (src.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (dstW < src.width || dstH < src.height) {
                Bitmap.createScaledBitmap(src, dstW, dstH, true)
            } else {
                val cfg = if (lowMem && !src.hasAlpha()) Bitmap.Config.RGB_565 else (src.config ?: Bitmap.Config.ARGB_8888)
                src.copy(cfg, false) ?: return null
            }
            return if (lowMem && scaled.config != Bitmap.Config.RGB_565 && !scaled.hasAlpha()) {
                scaled.copy(Bitmap.Config.RGB_565, false) ?: scaled
            } else {
                scaled
            }
        }

        val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: safeW
        val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: safeH
        val ratio = minOf(safeW.toFloat() / intrinsicW, safeH.toFloat() / intrinsicH, 1f)
        val outW = (intrinsicW * ratio).toInt().coerceAtLeast(1)
        val outH = (intrinsicH * ratio).toInt().coerceAtLeast(1)
        val outBmp = Bitmap.createBitmap(outW, outH, if (lowMem && !isTransparent(drawable)) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        drawable.setBounds(0, 0, outW, outH)
        drawable.draw(canvas)
        return outBmp
    }

    private fun isTransparent(d: Drawable): Boolean =
        d.opacity != android.graphics.PixelFormat.OPAQUE

    private fun decodeSampledFile(
        path: String,
        reqW: Int,
        reqH: Int,
        config: Bitmap.Config
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
            inPreferredConfig = config
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun calculateInSampleSize(rawW: Int, rawH: Int, reqW: Int, reqH: Int): Int {
        var inSample = 1
        if (rawH > reqH || rawW > reqW) {
            val halfH = rawH / 2
            val halfW = rawW / 2
            while ((halfH / inSample) >= reqH && (halfW / inSample) >= reqW) {
                inSample *= 2
            }
        }
        return inSample
    }
}
