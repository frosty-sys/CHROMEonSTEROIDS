package com.frostysys.ui.tv.ultralite

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.ImageView
import com.frostysys.R
import com.frostysys.ui.tv.KEY_ACTIVE_LIVE_WALLPAPER_URI
import com.frostysys.ui.tv.KEY_CONTROL_LIVE_WALLPAPER_RES
import com.frostysys.ui.tv.KEY_WALLPAPER_MODE_TYPE
import com.frostysys.ui.tv.RnaWallpaperRepository
import com.frostysys.ui.tv.TvPerformanceMode
import com.frostysys.ui.tv.TvSlideshowManager
import com.frostysys.ui.tv.ensureBundledLiveWallpapersExtracted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pure Android View backdrop controller supporting:
 * - Solid backdrop when `isUltraSolidBackdrop` is enabled
 * - Dual-ImageView crossfaded static wallpapers & slideshows with LRU cache & safe recycling
 * - Live MP4 video wallpaper playback via TextureView + center-crop Matrix + quality cap
 * - Night Warmth amber & dim overlays aligned 1:1 with GoogleTvLauncherScreen.kt
 */
class UltraBackdropController(
    private val context: Context,
    private val root: View,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope
) {
    private val layerA: ImageView = root.findViewById(R.id.ultra_wp_layer_a)
    private val layerB: ImageView = root.findViewById(R.id.ultra_wp_layer_b)
    private val videoView: TextureView = root.findViewById(R.id.ultra_wp_video)
    private val scrimView: View = root.findViewById(R.id.ultra_wp_scrim)
    private val nightOverlay: View = root.findViewById(R.id.ultra_night_warmth_overlay)
    private val nightDimOverlay: View = root.findViewById(R.id.ultra_night_warmth_dim)

    private val overlaysOnTop: List<View> = listOf(scrimView, nightOverlay, nightDimOverlay)

    private val handler = Handler(Looper.getMainLooper())
    private var showingA = true
    private var lastLoadedUri: String? = null
    private var lastLayerAUri: String? = null
    private var lastLayerBUri: String? = null
    private var activeDecodeJob: Job? = null

    private var mediaPlayer: MediaPlayer? = null
    private var videoSurface: Surface? = null
    private var currentVideoPath: String? = null
    private var lastVideoWidth: Int = 0
    private var lastVideoHeight: Int = 0
    private var currentLiveRes: String = "720p"

    private var slideshowUris: List<String> = emptyList()
    private var slideshowIdx = 0
    private var slideshowIntervalMs = 15_000L

    private val bitmapCache: LruCache<String, Bitmap> = run {
        val maxMemKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        val cacheKb = (maxMemKb / 16).coerceIn(2_048, 12_288)
        object : LruCache<String, Bitmap>(cacheKb) {
            override fun sizeOf(key: String, value: Bitmap): Int =
                (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    private val slideshowRunnable = object : Runnable {
        override fun run() {
            if (slideshowUris.size > 1 && !TvPerformanceMode.isUltraSolidBackdrop) {
                slideshowIdx = (slideshowIdx + 1) % slideshowUris.size
                loadStaticUri(slideshowUris[slideshowIdx], isSlideshow = true)
                handler.postDelayed(this, slideshowIntervalMs)
            }
        }
    }

    init {
        videoView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                applyBufferResolution(surface, width, height)
                videoSurface = Surface(surface)
                currentVideoPath?.let { startMediaPlayer(it) }
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                applyBufferResolution(surface, width, height)
                if (lastVideoWidth > 0 && lastVideoHeight > 0) {
                    applyCenterCropTransform(lastVideoWidth, lastVideoHeight)
                }
            }

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                releaseMediaPlayer()
                videoSurface?.release()
                videoSurface = null
                return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
        }
    }

    fun refresh() {
        applyNightWarmth()
        handler.removeCallbacks(slideshowRunnable)

        if (TvPerformanceMode.isUltraSolidBackdrop) {
            activeDecodeJob?.cancel()
            stopVideo()
            layerA.visibility = View.GONE
            layerB.visibility = View.GONE
            layerA.setImageDrawable(null)
            layerB.setImageDrawable(null)
            scrimView.visibility = View.GONE
            lastLoadedUri = null
            lastLayerAUri = null
            lastLayerBUri = null
            return
        }

        scrimView.visibility = View.VISIBLE
        val mode = prefs.getString(KEY_WALLPAPER_MODE_TYPE, "STATIC") ?: "STATIC"
        if (mode.equals("LIVE", ignoreCase = true)) {
            val nextRes = prefs.getString(KEY_CONTROL_LIVE_WALLPAPER_RES, "720p") ?: "720p"
            currentLiveRes = nextRes
            videoView.surfaceTexture?.let { st ->
                if (videoView.width > 0 && videoView.height > 0) {
                    applyBufferResolution(st, videoView.width, videoView.height)
                }
            }
            val liveUri = prefs.getString(KEY_ACTIVE_LIVE_WALLPAPER_URI, null).orEmpty()
            if (liveUri.isNotBlank()) {
                startLiveWallpaper(liveUri)
                return
            }
        }

        stopVideo()
        val cfg = TvSlideshowManager.loadConfig(context)
        if (cfg.useAsHomeWallpaper) {
            val uris = TvSlideshowManager.resolveActivePhotoUris(cfg)
            if (uris.isNotEmpty()) {
                slideshowUris = if (cfg.shuffle) uris.shuffled() else uris
                slideshowIntervalMs = (cfg.intervalSeconds.coerceIn(5, 300) * 1000L)
                slideshowIdx = slideshowIdx.coerceIn(0, slideshowUris.lastIndex)
                loadStaticUri(slideshowUris[slideshowIdx], isSlideshow = false)
                if (slideshowUris.size > 1) {
                    handler.postDelayed(slideshowRunnable, slideshowIntervalMs)
                }
                return
            }
        }

        slideshowUris = emptyList()
        val selected = UltraLauncherPrefs.readWallpaperUri(prefs, RnaWallpaperRepository.DEFAULT_WALLPAPER_URI)
        loadStaticUri(selected, isSlideshow = false)
    }

    fun applyNightWarmth() {
        val intensity = UltraLauncherPrefs.readNightWarmthIntensity(prefs)
        if (intensity <= 0.01f) {
            nightOverlay.visibility = View.GONE
            nightOverlay.alpha = 0f
            nightDimOverlay.visibility = View.GONE
            nightDimOverlay.alpha = 0f
        } else {
            nightOverlay.visibility = View.VISIBLE
            nightOverlay.alpha = (intensity * 0.42f).coerceIn(0f, 0.45f)
            nightDimOverlay.visibility = View.VISIBLE
            nightDimOverlay.alpha = (intensity * 0.45f).coerceIn(0f, 0.50f)
            nightOverlay.bringToFront()
            nightDimOverlay.bringToFront()
        }
    }

    private fun resolveTargetVideoHeight(resId: String): Int = when (resId.lowercase()) {
        "360p" -> 360
        "480p" -> 480
        "1080p" -> 1080
        else -> 720
    }

    private fun applyBufferResolution(surfaceTexture: SurfaceTexture, viewW: Int, viewH: Int) {
        if (viewW <= 0 || viewH <= 0) return
        val maxH = resolveTargetVideoHeight(currentLiveRes)
        if (viewH <= maxH) {
            runCatching { surfaceTexture.setDefaultBufferSize(viewW, viewH) }
            return
        }
        val aspect = viewW.toFloat() / viewH.toFloat()
        val targetH = maxH
        val targetW = (targetH * aspect).toInt().coerceAtLeast(16)
        runCatching { surfaceTexture.setDefaultBufferSize(targetW, targetH) }
    }

    private fun applyCenterCropTransform(videoW: Int, videoH: Int) {
        val viewW = videoView.width.toFloat()
        val viewH = videoView.height.toFloat()
        if (viewW <= 0f || viewH <= 0f || videoW <= 0 || videoH <= 0) return

        val viewRatio = viewW / viewH
        val videoRatio = videoW.toFloat() / videoH.toFloat()
        val scaleX: Float
        val scaleY: Float
        if (videoRatio > viewRatio) {
            scaleX = videoRatio / viewRatio
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewRatio / videoRatio
        }
        val matrix = Matrix().apply {
            setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
        }
        videoView.setTransform(matrix)
    }

    private fun startLiveWallpaper(uriOrAsset: String) {
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                if (uriOrAsset.startsWith("asset:///live_wallpapers/")) {
                    val fileName = uriOrAsset.removePrefix("asset:///live_wallpapers/")
                    ensureBundledLiveWallpapersExtracted(context)
                        .firstOrNull { it.name == fileName }?.absolutePath
                } else if (uriOrAsset.startsWith("file://")) {
                    Uri.parse(uriOrAsset).path?.takeIf { File(it).exists() }
                } else {
                    uriOrAsset.takeIf { File(it).exists() }
                }
            }
            if (path.isNullOrBlank()) {
                stopVideo()
                loadStaticUri(RnaWallpaperRepository.DEFAULT_WALLPAPER_URI, isSlideshow = false)
                return@launch
            }
            currentVideoPath = path
            videoView.visibility = View.VISIBLE
            overlaysOnTop.forEach { it.bringToFront() }
            if (videoSurface != null) startMediaPlayer(path)
        }
    }

    private fun startMediaPlayer(path: String) {
        releaseMediaPlayer()
        val surface = videoSurface ?: return
        runCatching {
            mediaPlayer = MediaPlayer().apply {
                setSurface(surface)
                setDataSource(path)
                isLooping = true
                setVolume(0f, 0f)
                setOnVideoSizeChangedListener { _, w, h ->
                    if (w > 0 && h > 0) {
                        lastVideoWidth = w
                        lastVideoHeight = h
                        handler.post { applyCenterCropTransform(w, h) }
                    }
                }
                setOnPreparedListener { mp ->
                    if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                        lastVideoWidth = mp.videoWidth
                        lastVideoHeight = mp.videoHeight
                        applyCenterCropTransform(mp.videoWidth, mp.videoHeight)
                    }
                    mp.start()
                }
                prepareAsync()
            }
        }
    }

    private fun stopVideo() {
        currentVideoPath = null
        lastVideoWidth = 0
        lastVideoHeight = 0
        releaseMediaPlayer()
        videoView.visibility = View.GONE
    }

    private fun releaseMediaPlayer() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.reset()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    private fun loadStaticUri(uriStr: String, isSlideshow: Boolean) {
        if (!isSlideshow && uriStr == lastLoadedUri && (layerA.drawable != null || layerB.drawable != null)) {
            return
        }
        lastLoadedUri = uriStr
        val targetW = context.resources.displayMetrics.widthPixels.coerceIn(640, 1920)
        val targetH = context.resources.displayMetrics.heightPixels.coerceIn(360, 1080)
        val lowRam = TvPerformanceMode.isUltraLowMemBitmaps
        val cacheKey = "$uriStr@${targetW}x$targetH@${if (lowRam) "565" else "8888"}"

        activeDecodeJob?.cancel()
        activeDecodeJob = scope.launch {
            val cached = bitmapCache.get(cacheKey)?.takeUnless { it.isRecycled }
            val bmp = cached ?: withContext(Dispatchers.IO) {
                decodeWallpaperBitmap(uriStr, targetW, targetH, lowRam)
            }?.also { decoded ->
                if (!decoded.isRecycled) bitmapCache.put(cacheKey, decoded)
            } ?: return@launch

            val incomingIsB = showingA
            val incoming = if (incomingIsB) layerB else layerA
            val outgoing = if (incomingIsB) layerA else layerB
            val outgoingOldUri = if (incomingIsB) lastLayerAUri else lastLayerBUri
            if (incomingIsB) lastLayerBUri = cacheKey else lastLayerAUri = cacheKey
            showingA = !showingA

            incoming.setImageBitmap(bmp)
            UltraMotionEngine.crossfadeBackdrop(
                incoming = incoming,
                outgoing = outgoing,
                isSlideshow = isSlideshow,
                overlaysToKeepOnTop = overlaysOnTop,
                onEnd = {
                    // Release reference on the outgoing ImageView so uncached bitmaps can be GC'd promptly.
                    if (outgoingOldUri != cacheKey) {
                        outgoing.setImageDrawable(null)
                        if (incomingIsB) lastLayerAUri = null else lastLayerBUri = null
                    }
                }
            )
        }
    }

    private fun decodeWallpaperBitmap(uriStr: String, reqW: Int, reqH: Int, lowRam: Boolean): Bitmap? {
        val cfg = if (lowRam) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(uriStr)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while ((bounds.outWidth / (sample * 2)) >= reqW && (bounds.outHeight / (sample * 2)) >= reqH) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = cfg
            }
            openStream(uriStr)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    private fun openStream(uriStr: String) = when {
        uriStr.startsWith("file:///android_asset/") -> {
            val assetPath = uriStr.removePrefix("file:///android_asset/")
            context.assets.open(assetPath)
        }
        uriStr.startsWith("file://") -> {
            val path = Uri.parse(uriStr).path.orEmpty()
            File(path).takeIf { it.exists() }?.inputStream()
        }
        uriStr.startsWith("content://") -> {
            context.contentResolver.openInputStream(Uri.parse(uriStr))
        }
        else -> {
            val f = File(uriStr)
            if (f.exists()) f.inputStream() else null
        }
    }

    fun onPause() {
        handler.removeCallbacks(slideshowRunnable)
        runCatching { mediaPlayer?.pause() }
    }

    fun onResume() {
        runCatching { if (currentVideoPath != null) mediaPlayer?.start() }
        if (slideshowUris.size > 1 && !TvPerformanceMode.isUltraSolidBackdrop) {
            handler.removeCallbacks(slideshowRunnable)
            handler.postDelayed(slideshowRunnable, slideshowIntervalMs)
        }
    }

    fun onDestroy() {
        activeDecodeJob?.cancel()
        handler.removeCallbacksAndMessages(null)
        stopVideo()
        layerA.setImageDrawable(null)
        layerB.setImageDrawable(null)
        bitmapCache.evictAll()
        videoSurface?.release()
        videoSurface = null
    }
}
