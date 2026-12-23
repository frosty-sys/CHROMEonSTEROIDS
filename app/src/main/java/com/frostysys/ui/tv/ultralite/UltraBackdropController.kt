package com.frostysys.ui.tv.ultralite

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.ImageView
import com.frostysys.R
import com.frostysys.ui.tv.KEY_ACTIVE_LIVE_WALLPAPER_URI
import com.frostysys.ui.tv.KEY_WALLPAPER_MODE_TYPE
import com.frostysys.ui.tv.RnaWallpaperRepository
import com.frostysys.ui.tv.TvPerformanceMode
import com.frostysys.ui.tv.TvSlideshowManager
import com.frostysys.ui.tv.ensureBundledLiveWallpapersExtracted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pure Android View backdrop controller supporting:
 * - Solid #0C0E14 backdrop when `isUltraSolidBackdrop` is enabled
 * - Dual-ImageView crossfaded static wallpapers & slideshows (RGB_565 low-RAM decoding)
 * - Live MP4 video wallpaper playback via TextureView + MediaPlayer
 * - Night Warmth amber overlay tint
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

    private val handler = Handler(Looper.getMainLooper())
    private var showingA = true
    private var lastLoadedUri: String? = null
    private var mediaPlayer: MediaPlayer? = null
    private var videoSurface: Surface? = null
    private var currentVideoPath: String? = null

    private var slideshowUris: List<String> = emptyList()
    private var slideshowIdx = 0
    private var slideshowIntervalMs = 15_000L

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
                videoSurface = Surface(surface)
                currentVideoPath?.let { startMediaPlayer(it) }
            }
            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}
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
            stopVideo()
            layerA.visibility = View.GONE
            layerB.visibility = View.GONE
            scrimView.visibility = View.GONE
            lastLoadedUri = null
            return
        }

        scrimView.visibility = View.VISIBLE
        val mode = prefs.getString(KEY_WALLPAPER_MODE_TYPE, "STATIC") ?: "STATIC"
        if (mode.equals("LIVE", ignoreCase = true)) {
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
        val selected = prefs.getString(UltraLauncherPrefs.KEY_WALLPAPER_URI, null)
            ?.takeIf { it.isNotBlank() }
            ?: RnaWallpaperRepository.DEFAULT_WALLPAPER_URI
        loadStaticUri(selected, isSlideshow = false)
    }

    fun applyNightWarmth() {
        val level = prefs.getInt(UltraLauncherPrefs.KEY_NIGHT_WARMTH, 0).coerceIn(0, 60)
        if (level <= 0) {
            nightOverlay.visibility = View.GONE
            nightOverlay.alpha = 0f
        } else {
            nightOverlay.visibility = View.VISIBLE
            nightOverlay.alpha = (level / 100f) * 0.42f
        }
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
                setOnPreparedListener { mp -> mp.start() }
                prepareAsync()
            }
        }
    }

    private fun stopVideo() {
        currentVideoPath = null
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

        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                decodeWallpaperBitmap(uriStr, targetW, targetH, lowRam)
            } ?: return@launch

            val incoming = if (showingA) layerB else layerA
            val outgoing = if (showingA) layerA else layerB
            showingA = !showingA
            incoming.setImageBitmap(bmp)
            UltraMotionEngine.crossfadeBackdrop(incoming, outgoing, isSlideshow = isSlideshow)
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
        handler.removeCallbacksAndMessages(null)
        stopVideo()
        videoSurface?.release()
        videoSurface = null
    }
}
