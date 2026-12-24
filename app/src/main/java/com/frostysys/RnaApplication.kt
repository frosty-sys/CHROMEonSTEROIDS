package com.frostysys

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.frostysys.data.RnaDatabase
import com.frostysys.data.RnaRepository
import com.frostysys.ui.tv.RnaAutonomousAgentController
import com.frostysys.ui.tv.RnaBackgroundUpdateManager
import com.frostysys.ui.tv.RnaControllerNetworkBridge
import com.frostysys.ui.tv.TvCustomDisplayPrefs
import com.frostysys.ui.tv.TvPerformanceMode
import com.frostysys.ui.tv.TvProfilePersistenceStore
import com.frostysys.ui.tv.TvSlideshowManager
import com.frostysys.ui.tv.liveWallpaperStaticFrameCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.lang.ref.WeakReference

class RnaApplication : Application(), ImageLoaderFactory {

    lateinit var database: RnaDatabase
        private set

    lateinit var repository: RnaRepository
        private set

    override fun onCreate() {
        super.onCreate()
        TvPerformanceMode.syncFromPrefs(this)
        TvCustomDisplayPrefs.init(this)
        TvSlideshowManager.init(this)
        TvProfilePersistenceStore.ensureProfilesSyncedOnBootOrUpdate(this)
        RnaBackgroundUpdateManager.init(this)
        database = RnaDatabase.getDatabase(this)
        repository = RnaRepository(this, database.rnaAppDao())

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                RnaAutonomousAgentController.activeActivityRef = WeakReference(activity)
            }

            override fun onActivityStarted(activity: Activity) {
                RnaBackgroundUpdateManager.onActivityStarted()
            }

            override fun onActivityResumed(activity: Activity) {
                RnaAutonomousAgentController.activeActivityRef = WeakReference(activity)
                RnaControllerNetworkBridge.activeForegroundActivityRef = WeakReference(activity)
            }

            override fun onActivityPaused(activity: Activity) {
                if (RnaControllerNetworkBridge.activeForegroundActivityRef?.get() === activity) {
                    RnaControllerNetworkBridge.activeForegroundActivityRef = null
                }
            }

            override fun onActivityStopped(activity: Activity) {
                RnaBackgroundUpdateManager.onActivityStopped()
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

            override fun onActivityDestroyed(activity: Activity) {
                if (RnaControllerNetworkBridge.activeForegroundActivityRef?.get() === activity) {
                    RnaControllerNetworkBridge.activeForegroundActivityRef = null
                }
            }
        })

        // Seed initial apps asynchronously
        CoroutineScope(Dispatchers.IO).launch {
            repository.initializeIfNeeded()
        }
    }

    override fun newImageLoader(): ImageLoader {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRamDevice = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val memClassMb = runCatching { am?.memoryClass ?: 256 }.getOrDefault(256)
        val lowRam = TvPerformanceMode.isUltraMode || TvPerformanceMode.isEnabled || isLowRamDevice || memClassMb <= 192
        val memFraction = when {
            TvPerformanceMode.isUltraMode || isLowRamDevice -> 0.06
            lowRam -> 0.10
            else -> 0.14
        }
        val diskBytes = if (lowRam) 24L * 1024L * 1024L else 48L * 1024L * 1024L
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(memFraction)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "rna_coil_cache"))
                    .maxSizeBytes(diskBytes)
                    .build()
            }
            // Cap parallel JPEG/PNG decodes to prevent native-heap OOM spikes on 1-2 GB TV boxes
            .bitmapFactoryMaxParallelism(if (lowRam) 1 else 2)
            .bitmapConfig(if (lowRam) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
            .allowRgb565(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_MODERATE || level == TRIM_MEMORY_RUNNING_LOW || level == TRIM_MEMORY_RUNNING_CRITICAL) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
            runCatching { liveWallpaperStaticFrameCache.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        runCatching { liveWallpaperStaticFrameCache.clear() }
    }
}
