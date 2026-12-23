package com.frostysys

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.MediaScannerConnection
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.PixelCopy
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.frostysys.ui.tv.RnaAdbEngine
import com.frostysys.ui.tv.RnaControllerNetworkBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.coroutines.resume

data class RnaScreenRecordingState(
    val isRecording: Boolean = false,
    val elapsedSeconds: Int = 0,
    val showTimerBadge: Boolean = true,
    val usingAdb: Boolean = false
)

/**
 * Coordinates reliable system-wide Android TV screen recording and screenshots WITHOUT requiring ADB.
 * - Uses Android's official `MediaProjection` (Cast / Screen Capture permission) foreground service,
 *   writing to a private cache MP4 first and copying cleanly to `Downloads` (avoiding MediaStore PFD
 *   corruption and ADB shell SIGHUP cutoffs).
 * - Also supports single-frame `MediaProjection` screenshots + AccessibilityService `takeScreenshot`
 *   + Activity `PixelCopy` so screenshots work reliably from both TV and Phone Tools without ADB.
 */
object RnaScreenRecorderManager {

    private const val PREFS_NAME = "rna_screen_recorder_prefs"
    private const val KEY_SHOW_TIMER_BADGE = "show_timer_badge"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(RnaScreenRecordingState())
    val state: StateFlow<RnaScreenRecordingState> = _state.asStateFlow()

    val isRecordingNow: Boolean
        get() = _state.value.isRecording

    @Volatile private var pendingShowTimerBadge: Boolean = true
    @Volatile private var pendingForBridge: Boolean = false
    @Volatile private var pendingStartDeferred: CompletableDeferred<Boolean>? = null
    @Volatile private var pendingStopFileDeferred: CompletableDeferred<File?>? = null
    @Volatile private var pendingScreenshotDeferred: CompletableDeferred<ByteArray?>? = null
    @Volatile private var lastCompletedRecordingFile: File? = null
    private var timerJob: Job? = null

    fun getDefaultShowTimerBadge(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_TIMER_BADGE, true)
    }

    fun setDefaultShowTimerBadge(context: Context, show: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_TIMER_BADGE, show)
            .apply()
    }

    /**
     * Starts screen recording via Android MediaProjection (Cast permission). Does NOT require ADB.
     */
    fun startRecording(context: Context, showTimerBadge: Boolean, forBridge: Boolean = false) {
        if (_state.value.isRecording) return
        val appCtx = context.applicationContext
        setDefaultShowTimerBadge(appCtx, showTimerBadge)
        pendingShowTimerBadge = showTimerBadge
        pendingForBridge = forBridge
        lastCompletedRecordingFile = null
        launchMediaProjectionPrompt(appCtx, mode = RnaScreenRecordPermissionActivity.MODE_RECORD)
    }

    /**
     * Starts screen recording for the Phone Bridge and waits (up to 25s) for the user to approve
     * the cast/screen capture dialog on TV and recording to actually begin.
     */
    suspend fun startRecordingAndAwaitStart(
        context: Context,
        showTimerBadge: Boolean = true
    ): Boolean {
        if (_state.value.isRecording) return true
        val deferred = CompletableDeferred<Boolean>()
        pendingStartDeferred = deferred
        startRecording(context, showTimerBadge = showTimerBadge, forBridge = true)
        return withTimeoutOrNull(25_000L) { deferred.await() } ?: false
    }

    /**
     * Stops the active screen recording and awaits the finalized MP4 file (for Phone Bridge transfer).
     */
    suspend fun stopRecordingAndAwaitFile(context: Context): File? {
        if (!_state.value.isRecording) {
            return lastCompletedRecordingFile?.takeIf { it.exists() && it.length() > 0L }
        }
        val deferred = CompletableDeferred<File?>()
        pendingStopFileDeferred = deferred
        stopRecording(context)
        return withTimeoutOrNull(20_000L) { deferred.await() }
    }

    private fun launchMediaProjectionPrompt(context: Context, mode: String) {
        mainHandler.post {
            val intent = Intent(context, RnaScreenRecordPermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(RnaScreenRecordPermissionActivity.EXTRA_SHOW_TIMER_BADGE, pendingShowTimerBadge)
                putExtra(RnaScreenRecordPermissionActivity.EXTRA_FOR_BRIDGE, pendingForBridge)
                putExtra(RnaScreenRecordPermissionActivity.EXTRA_CAPTURE_MODE, mode)
            }
            runCatching { context.startActivity(intent) }.onFailure {
                pendingStartDeferred?.complete(false)
                pendingStartDeferred = null
                pendingScreenshotDeferred?.complete(null)
                pendingScreenshotDeferred = null
                showToast(context, "Unable to open screen capture permission")
            }
        }
    }

    fun stopRecording(context: Context) {
        if (!_state.value.isRecording) return
        val appCtx = context.applicationContext
        val stopIntent = Intent(appCtx, RnaScreenRecordService::class.java).apply {
            action = RnaScreenRecordService.ACTION_STOP
        }
        runCatching { appCtx.startService(stopIntent) }
    }

    /**
     * Universal screenshot capture that does NOT require ADB:
     * 1. AccessibilityService.takeScreenshot (Android 11+, captures any app or TV home screen cleanly)
     * 2. Active RNA Activity PixelCopy / Window draw (instant, works on Android 6-16 when RNA is foreground)
     * 3. ADB screencap (only if ADB happens to be connected and above unavailable)
     * 4. MediaProjection single-frame capture (asks cast permission on TV and captures any screen)
     */
    suspend fun captureUniversalScreenshotPng(
        context: Context,
        allowProjectionFallback: Boolean = true
    ): ByteArray? {
        val appCtx = context.applicationContext

        // 1. AccessibilityService takeScreenshot on Android 11+ (requires canTakeScreenshot="true")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val a11yPng = runCatching {
                RnaHomeInterceptorService.instance?.captureScreenshotPngBytes()
            }.getOrNull()
            if (a11yPng != null && a11yPng.size > 24) {
                return a11yPng
            }
        }

        // 2. Active foreground RNA Activity capture via PixelCopy / View draw
        val activeAct = RnaControllerNetworkBridge.activeForegroundActivityRef?.get()
            ?: MainActivity.activeInstance
        if (activeAct != null && !activeAct.isFinishing && !activeAct.isDestroyed) {
            val actPng = captureActivityWindowPng(activeAct)
            if (actPng != null && actPng.size > 24) {
                return actPng
            }
        }

        // 3. Optional ADB fallback if already connected
        if (RnaAdbEngine.isConnected) {
            val adbPng = runCatching { RnaAdbEngine.captureScreenshotPng() }.getOrNull()
            if (adbPng != null && adbPng.size > 24) {
                return adbPng
            }
        }

        // 4. MediaProjection single-frame screenshot (prompts cast permission on TV)
        if (allowProjectionFallback) {
            val deferred = CompletableDeferred<ByteArray?>()
            pendingScreenshotDeferred = deferred
            launchMediaProjectionPrompt(appCtx, mode = RnaScreenRecordPermissionActivity.MODE_SCREENSHOT)
            return withTimeoutOrNull(20_000L) { deferred.await() }
        }
        return null
    }

    private suspend fun captureActivityWindowPng(activity: Activity): ByteArray? =
        suspendCancellableCoroutine { cont ->
            mainHandler.post {
                try {
                    val decor = activity.window?.decorView?.rootView
                    if (decor == null || decor.width <= 0 || decor.height <= 0) {
                        if (cont.isActive) cont.resume(null)
                        return@post
                    }
                    val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        PixelCopy.request(
                            activity.window,
                            bitmap,
                            { result ->
                                if (result == PixelCopy.SUCCESS) {
                                    scope.launch(Dispatchers.Default) {
                                        val bytes = compressBitmapToPng(bitmap)
                                        runCatching { bitmap.recycle() }
                                        if (cont.isActive) cont.resume(bytes)
                                    }
                                } else {
                                    runCatching {
                                        val c = Canvas(bitmap)
                                        decor.draw(c)
                                    }
                                    scope.launch(Dispatchers.Default) {
                                        val bytes = compressBitmapToPng(bitmap)
                                        runCatching { bitmap.recycle() }
                                        if (cont.isActive) cont.resume(bytes)
                                    }
                                }
                            },
                            mainHandler
                        )
                    } else {
                        val c = Canvas(bitmap)
                        decor.draw(c)
                        scope.launch(Dispatchers.Default) {
                            val bytes = compressBitmapToPng(bitmap)
                            runCatching { bitmap.recycle() }
                            if (cont.isActive) cont.resume(bytes)
                        }
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

    private fun compressBitmapToPng(bitmap: Bitmap): ByteArray? = runCatching {
        val bos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, bos)
        bos.toByteArray()
    }.getOrNull()

    internal fun onProjectionPermissionCancelled() {
        pendingStartDeferred?.complete(false)
        pendingStartDeferred = null
        pendingScreenshotDeferred?.complete(null)
        pendingScreenshotDeferred = null
    }

    internal fun onScreenshotCaptured(pngBytes: ByteArray?) {
        pendingScreenshotDeferred?.complete(pngBytes)
        pendingScreenshotDeferred = null
    }

    internal fun markRecordingStarted(showTimerBadge: Boolean, usingAdb: Boolean) {
        timerJob?.cancel()
        _state.value = RnaScreenRecordingState(
            isRecording = true,
            elapsedSeconds = 0,
            showTimerBadge = showTimerBadge,
            usingAdb = usingAdb
        )
        pendingStartDeferred?.complete(true)
        pendingStartDeferred = null
        timerJob = scope.launch {
            while (_state.value.isRecording) {
                delay(1000L)
                if (_state.value.isRecording) {
                    _state.value = _state.value.copy(elapsedSeconds = _state.value.elapsedSeconds + 1)
                }
            }
        }
    }

    internal fun markRecordingStopped(completedFile: File? = null) {
        timerJob?.cancel()
        timerJob = null
        lastCompletedRecordingFile = completedFile
        _state.value = RnaScreenRecordingState(
            isRecording = false,
            elapsedSeconds = 0,
            showTimerBadge = _state.value.showTimerBadge,
            usingAdb = false
        )
        pendingStopFileDeferred?.complete(completedFile)
        pendingStopFileDeferred = null
    }

    internal fun showToast(context: Context, message: String) {
        mainHandler.post {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()
        }
    }

    suspend fun savePngBytesToDownloads(context: Context, pngBytes: ByteArray): String? = withContext(Dispatchers.IO) {
        val fileName = "RNA_Screenshot_${System.currentTimeMillis()}.png"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "image/png")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(pngBytes)
                    out.flush()
                } ?: return@withContext null
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                fileName
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { it.write(pngBytes) }
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("image/png"), null)
                fileName
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveMp4FileToDownloads(context: Context, sourceMp4: File): String? = withContext(Dispatchers.IO) {
        val fileName = "RNA_Rec_${System.currentTimeMillis()}.mp4"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "video/mp4")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceMp4).use { fis -> fis.copyTo(out, 32 * 1024) }
                    out.flush()
                } ?: return@withContext null
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                fileName
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                FileInputStream(sourceMp4).use { fis ->
                    FileOutputStream(outFile).use { fos -> fis.copyTo(fos, 32 * 1024) }
                }
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("video/mp4"), null)
                fileName
            }
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Transparent Activity that requests Android's MediaProjection (Cast / Screen Capture) permission
 * and hands the token straight to [RnaScreenRecordService].
 */
class RnaScreenRecordPermissionActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SHOW_TIMER_BADGE = "extra_show_timer_badge"
        const val EXTRA_FOR_BRIDGE = "extra_for_bridge"
        const val EXTRA_CAPTURE_MODE = "extra_capture_mode"
        const val MODE_RECORD = "RECORD"
        const val MODE_SCREENSHOT = "SCREENSHOT"
    }

    private var showTimerBadge: Boolean = true
    private var forBridge: Boolean = false
    private var captureMode: String = MODE_RECORD

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val svcIntent = Intent(this, RnaScreenRecordService::class.java).apply {
                action = if (captureMode == MODE_SCREENSHOT) {
                    RnaScreenRecordService.ACTION_SCREENSHOT
                } else {
                    RnaScreenRecordService.ACTION_START
                }
                putExtra(RnaScreenRecordService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(RnaScreenRecordService.EXTRA_RESULT_DATA, data)
                putExtra(RnaScreenRecordService.EXTRA_SHOW_TIMER_BADGE, showTimerBadge)
                putExtra(RnaScreenRecordService.EXTRA_FOR_BRIDGE, forBridge)
            }
            ContextCompat.startForegroundService(this, svcIntent)
        } else {
            RnaScreenRecorderManager.onProjectionPermissionCancelled()
            RnaScreenRecorderManager.showToast(this, "Screen capture cancelled")
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showTimerBadge = intent.getBooleanExtra(EXTRA_SHOW_TIMER_BADGE, true)
        forBridge = intent.getBooleanExtra(EXTRA_FOR_BRIDGE, false)
        captureMode = intent.getStringExtra(EXTRA_CAPTURE_MODE) ?: MODE_RECORD
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mgr == null) {
            RnaScreenRecorderManager.onProjectionPermissionCancelled()
            RnaScreenRecorderManager.showToast(this, "Screen capture is unavailable on this device")
            finish()
            return
        }
        runCatching {
            captureLauncher.launch(mgr.createScreenCaptureIntent())
        }.onFailure {
            RnaScreenRecorderManager.onProjectionPermissionCancelled()
            RnaScreenRecorderManager.showToast(this, "Screen capture prompt unavailable")
            finish()
        }
    }
}

/**
 * Foreground MediaProjection service recording the Android TV screen cleanly into a private MP4 file
 * before exporting to Downloads (and optionally streaming to a paired phone), plus single-frame screenshot support.
 */
class RnaScreenRecordService : Service() {

    companion object {
        const val ACTION_START = "com.frostysys.action.START_SCREEN_RECORD"
        const val ACTION_STOP = "com.frostysys.action.STOP_SCREEN_RECORD"
        const val ACTION_SCREENSHOT = "com.frostysys.action.CAPTURE_SCREENSHOT"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_SHOW_TIMER_BADGE = "extra_show_timer_badge"
        const val EXTRA_FOR_BRIDGE = "extra_for_bridge"
        private const val CHANNEL_ID = "rna_screen_record_channel"
        private const val NOTIF_ID = 49291
    }

    private val svcScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var tempRecordFile: File? = null
    private var activeForBridge: Boolean = false
    private var activeFileName: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val showTimer = intent.getBooleanExtra(EXTRA_SHOW_TIMER_BADGE, true)
                val forBridge = intent.getBooleanExtra(EXTRA_FOR_BRIDGE, false)
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    RnaScreenRecorderManager.onProjectionPermissionCancelled()
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat("Recording screen...")
                startProjectionRecording(resultCode, resultData, showTimer, forBridge)
            }
            ACTION_SCREENSHOT -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    RnaScreenRecorderManager.onScreenshotCaptured(null)
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat("Capturing screenshot...")
                captureSingleFrameViaProjection(resultCode, resultData)
            }
            ACTION_STOP -> {
                stopAndFinalizeRecording(notifyUser = true)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Screen Capture", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("RNA. TV Screen Capture")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun captureSingleFrameViaProjection(resultCode: Int, data: Intent) {
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, data) ?: run {
                RnaScreenRecorderManager.onScreenshotCaptured(null)
                stopSelf()
                return
            }
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            val width = dm.widthPixels.coerceIn(320, 1920)
            val height = dm.heightPixels.coerceIn(240, 1080)
            val dpi = dm.densityDpi.coerceAtLeast(160)

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            val handler = Handler(Looper.getMainLooper())
            var captured = false

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    if (!captured) {
                        captured = true
                        RnaScreenRecorderManager.onScreenshotCaptured(null)
                        stopSelf()
                    }
                }
            }, handler)

            val vDisplay = projection.createVirtualDisplay(
                "RNA_TV_Screenshot",
                width,
                height,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )

            reader.setOnImageAvailableListener({ imgReader ->
                if (captured) return@setOnImageAvailableListener
                val image = runCatching { imgReader.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                captured = true
                svcScope.launch {
                    val pngBytes = runCatching {
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * width
                        val rawBmp = Bitmap.createBitmap(
                            width + rowPadding / pixelStride,
                            height,
                            Bitmap.Config.ARGB_8888
                        )
                        rawBmp.copyPixelsFromBuffer(buffer)
                        val cropped = Bitmap.createBitmap(rawBmp, 0, 0, width, height)
                        rawBmp.recycle()
                        val bos = ByteArrayOutputStream()
                        cropped.compress(Bitmap.CompressFormat.PNG, 95, bos)
                        cropped.recycle()
                        bos.toByteArray()
                    }.getOrNull()
                    runCatching { image.close() }
                    runCatching { vDisplay?.release() }
                    runCatching { reader.close() }
                    runCatching { projection.stop() }
                    RnaScreenRecorderManager.onScreenshotCaptured(pngBytes)
                    stopSelf()
                }
            }, handler)

            // Safety timeout if no frame arrives
            handler.postDelayed({
                if (!captured) {
                    captured = true
                    runCatching { vDisplay?.release() }
                    runCatching { reader.close() }
                    runCatching { projection.stop() }
                    RnaScreenRecorderManager.onScreenshotCaptured(null)
                    stopSelf()
                }
            }, 4_000L)
        } catch (_: Exception) {
            RnaScreenRecorderManager.onScreenshotCaptured(null)
            stopSelf()
        }
    }

    private fun startProjectionRecording(
        resultCode: Int,
        data: Intent,
        showTimerBadge: Boolean,
        forBridge: Boolean
    ) {
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, data) ?: run {
                RnaScreenRecorderManager.onProjectionPermissionCancelled()
                RnaScreenRecorderManager.showToast(this, "Could not start screen recording")
                stopSelf()
                return
            }
            mediaProjection = projection
            activeForBridge = forBridge

            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            val rawW = dm.widthPixels.coerceAtLeast(640)
            val rawH = dm.heightPixels.coerceAtLeast(360)
            // Keep dimensions aligned to 16px and <= 1280x720 for universal TV hardware H.264 encoder stability
            val scale = minOf(1f, 1280f / maxOf(rawW, rawH).toFloat())
            val videoW = (((rawW * scale).toInt() / 16) * 16).coerceAtLeast(640)
            val videoH = (((rawH * scale).toInt() / 16) * 16).coerceAtLeast(360)
            val dpi = dm.densityDpi.coerceAtLeast(160)

            val fileName = "RNA_Rec_${System.currentTimeMillis()}.mp4"
            activeFileName = fileName
            val recDir = File(cacheDir, "screen_recordings").apply { mkdirs() }
            val outFile = File(recDir, fileName)
            tempRecordFile = outFile

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoEncodingBitRate(4_000_000)
            recorder.setVideoFrameRate(30)
            recorder.setVideoSize(videoW, videoH)
            recorder.setOutputFile(outFile.absolutePath)
            recorder.prepare()
            mediaRecorder = recorder

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    if (mediaRecorder != null) {
                        stopAndFinalizeRecording(notifyUser = false)
                    }
                }
            }, Handler(Looper.getMainLooper()))

            virtualDisplay = projection.createVirtualDisplay(
                "RNA_TV_ScreenRecord",
                videoW,
                videoH,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                null
            )

            recorder.start()
            RnaScreenRecorderManager.markRecordingStarted(showTimerBadge = showTimerBadge, usingAdb = false)
        } catch (e: Exception) {
            RnaScreenRecorderManager.onProjectionPermissionCancelled()
            stopAndFinalizeRecording(notifyUser = false)
            RnaScreenRecorderManager.showToast(this, "Recording failed: ${e.message ?: "encoder error"}")
        }
    }

    private fun stopAndFinalizeRecording(notifyUser: Boolean) {
        val wasRecording = mediaRecorder != null
        val recordedFile = tempRecordFile
        val forBridge = activeForBridge
        val fileName = activeFileName

        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        tempRecordFile = null
        activeForBridge = false

        if (!wasRecording) {
            RnaScreenRecorderManager.markRecordingStopped(null)
            stopSelf()
            return
        }

        svcScope.launch {
            val validFile = recordedFile?.takeIf { it.exists() && it.length() > 1024L }
            if (validFile != null && !forBridge) {
                val savedName = RnaScreenRecorderManager.saveMp4FileToDownloads(applicationContext, validFile)
                runCatching { validFile.delete() }
                RnaScreenRecorderManager.markRecordingStopped(null)
                if (notifyUser) {
                    RnaScreenRecorderManager.showToast(
                        applicationContext,
                        if (savedName != null) "Screen recording saved to Downloads/$savedName"
                        else "Failed to save recording to Downloads"
                    )
                }
            } else if (validFile != null && forBridge) {
                // Keep temp MP4 intact so Phone Bridge can stream it directly; also save local copy to Downloads
                RnaScreenRecorderManager.saveMp4FileToDownloads(applicationContext, validFile)
                RnaScreenRecorderManager.markRecordingStopped(validFile)
            } else {
                runCatching { recordedFile?.delete() }
                RnaScreenRecorderManager.markRecordingStopped(null)
                if (notifyUser) {
                    RnaScreenRecorderManager.showToast(applicationContext, "Recording was too short to save ($fileName)")
                }
            }
            stopSelf()
        }
    }

    override fun onDestroy() {
        if (mediaRecorder != null) {
            stopAndFinalizeRecording(notifyUser = false)
        }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        svcScope.cancel()
        super.onDestroy()
    }
}
