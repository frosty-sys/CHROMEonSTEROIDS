package com.frostysys.ui.tv

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.SystemClock
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

const val RNA_SCREEN_TIME_PACKAGE_NAME = "com.frostysys.rnatv.screentime"
const val KEY_SHOW_SCREEN_TIME_AS_APP = "show_screen_time_as_app"
const val KEY_CUSTOM_DISPLAY_DPI = "custom_display_dpi"
const val KEY_CUSTOM_DISPLAY_WIDTH = "custom_display_width"
const val KEY_CUSTOM_DISPLAY_HEIGHT = "custom_display_height"

object TvCustomDisplayPrefs {
    const val MIN_DPI = 160
    const val MAX_DPI = 320

    private val _customDpi = MutableStateFlow(0) // 0 = system default
    val customDpi: StateFlow<Int> = _customDpi.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getInt(KEY_CUSTOM_DISPLAY_DPI, 0)
        _customDpi.value = if (saved in MIN_DPI..MAX_DPI) saved else 0
    }

    fun setCustomDpi(context: Context, dpi: Int) {
        val normalized = if (dpi == 0) 0 else dpi.coerceIn(MIN_DPI, MAX_DPI)
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_CUSTOM_DISPLAY_DPI, normalized).apply()
        _customDpi.value = normalized
    }

    fun getSavedResolution(context: Context): Pair<Int, Int> {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val w = prefs.getInt(KEY_CUSTOM_DISPLAY_WIDTH, 1920).coerceIn(640, 3840)
        val h = prefs.getInt(KEY_CUSTOM_DISPLAY_HEIGHT, 1080).coerceIn(360, 2160)
        return Pair(w, h)
    }

    fun saveResolution(context: Context, width: Int, height: Int) {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_CUSTOM_DISPLAY_WIDTH, width.coerceIn(640, 3840))
            .putInt(KEY_CUSTOM_DISPLAY_HEIGHT, height.coerceIn(360, 2160))
            .apply()
    }
}

data class TvAppUsageRecord(
    val packageName: String,
    val label: String,
    val foregroundMs: Long,
    val launchCount: Int
)

data class TvUsageSummary(
    val totalMs: Long,
    val totalLaunches: Int,
    val mostUsedLabel: String,
    val records: List<TvAppUsageRecord>
)

enum class TvDayTimeBucket(val id: String, val label: String) {
    MORNING("MORNING", "Morning"),
    AFTERNOON("AFTERNOON", "Afternoon"),
    EVENING("EVENING", "Evening"),
    NIGHT("NIGHT", "Night");

    companion object {
        fun current(cal: Calendar = Calendar.getInstance()): TvDayTimeBucket {
            return when (cal.get(Calendar.HOUR_OF_DAY)) {
                in 5..11 -> MORNING
                in 12..16 -> AFTERNOON
                in 17..21 -> EVENING
                else -> NIGHT
            }
        }
    }
}

object TvScreenTimeEngine {
    private const val PREFS_LEDGER = "rna_tv_screen_time_ledger_v2"
    private const val KEY_DAILY_PREFIX = "daily_v2_"
    private const val KEY_TOD_PREFIX = "tod_v2_"
    private const val KEY_USM_HIGHWATER_PREFIX = "usm_hw_v2_"
    private const val MAX_STORED_DAYS = 14

    private val ledgerLock = Any()

    @Volatile
    private var activePackageName: String = ""
    @Volatile
    private var activeLastFlushedElapsedMs: Long = 0L
    @Volatile
    private var lastLaunchCountedPkg: String = ""
    @Volatile
    private var lastLaunchCountedElapsedMs: Long = 0L
    @Volatile
    private var lastPrunedDateKey: String = ""

    private fun dateKeyForOffset(daysAgo: Int): String {
        val cal = Calendar.getInstance().apply {
            if (daysAgo != 0) add(Calendar.DAY_OF_YEAR, -daysAgo)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(cal.timeInMillis))
    }

    private fun isIgnoredPackage(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return true
        val lower = pkg.lowercase(Locale.US)
        return lower == "android" ||
            lower == "com.android.systemui" ||
            lower == "com.android.providers.settings" ||
            RnaHomeInterceptorService.isStockTvLauncherPackage(lower)
    }

    /**
     * Records a foreground app transition from boot, accessibility service, or launcher resume.
     * Flushes the previous package's exact foreground duration before switching.
     */
    fun recordForegroundPackage(context: Context, packageName: String) {
        if (isIgnoredPackage(packageName)) return
        val nowElapsed = SystemClock.elapsedRealtime()
        synchronized(ledgerLock) {
            flushActiveSessionLocked(context.applicationContext, nowElapsed)
            val cleanPkg = packageName.trim()
            if (cleanPkg != activePackageName) {
                if (cleanPkg != lastLaunchCountedPkg || (nowElapsed - lastLaunchCountedElapsedMs) > 1_200L) {
                    incrementLaunchCountLocked(context.applicationContext, dateKeyForOffset(0), cleanPkg)
                    lastLaunchCountedPkg = cleanPkg
                    lastLaunchCountedElapsedMs = nowElapsed
                }
                activePackageName = cleanPkg
            }
            activeLastFlushedElapsedMs = nowElapsed
        }
    }

    /**
     * Flushes ongoing foreground session duration safely into today's persistent ledger.
     */
    fun flushActiveSession(context: Context) {
        val nowElapsed = SystemClock.elapsedRealtime()
        synchronized(ledgerLock) {
            flushActiveSessionLocked(context.applicationContext, nowElapsed)
        }
    }

    /**
     * Must be invoked on ACTION_SCREEN_OFF / ACTION_SHUTDOWN so screen-off time is never counted
     * and active session seconds are committed to disk prior to reboot/power-off.
     */
    fun onScreenOffOrShutdown(context: Context) {
        val nowElapsed = SystemClock.elapsedRealtime()
        synchronized(ledgerLock) {
            flushActiveSessionLocked(context.applicationContext, nowElapsed)
            activePackageName = ""
            activeLastFlushedElapsedMs = 0L
        }
    }

    private fun flushActiveSessionLocked(context: Context, nowElapsed: Long) {
        val pkg = activePackageName
        val lastFlushed = activeLastFlushedElapsedMs
        if (pkg.isBlank() || lastFlushed <= 0L) {
            activeLastFlushedElapsedMs = nowElapsed
            return
        }
        val rawDelta = nowElapsed - lastFlushed
        if (rawDelta >= 1_000L) {
            // Clamp per-flush jump to 2 minutes to prevent deep-sleep clock skew from inflating screen time
            val boundedDelta = rawDelta.coerceAtMost(120_000L)
            val todayKey = dateKeyForOffset(0)
            addDurationToDayLocked(context, todayKey, pkg, boundedDelta)
            addTimeOfDayBucketLocked(context, todayKey, TvDayTimeBucket.current(), pkg, boundedDelta)
        }
        activeLastFlushedElapsedMs = nowElapsed
    }

    private fun loadDayMapLocked(context: Context, dateKey: String): MutableMap<String, Pair<Long, Int>> {
        val prefs = context.getSharedPreferences(PREFS_LEDGER, Context.MODE_PRIVATE)
        val raw = prefs.getString("$KEY_DAILY_PREFIX$dateKey", null) ?: return linkedMapOf()
        val out = linkedMapOf<String, Pair<Long, Int>>()
        runCatching {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                val rec = obj.optJSONObject(pkg) ?: continue
                val ms = rec.optLong("ms", 0L).coerceAtLeast(0L)
                val launches = rec.optInt("launches", 0).coerceAtLeast(0)
                if (pkg.isNotBlank() && (ms > 0L || launches > 0)) {
                    out[pkg] = ms to launches
                }
            }
        }
        return out
    }

    private fun saveDayMapLocked(context: Context, dateKey: String, map: Map<String, Pair<Long, Int>>) {
        val obj = JSONObject()
        map.forEach { (pkg, pair) ->
            obj.put(
                pkg,
                JSONObject().apply {
                    put("ms", pair.first.coerceAtLeast(0L))
                    put("launches", pair.second.coerceAtLeast(0))
                }
            )
        }
        val prefs = context.getSharedPreferences(PREFS_LEDGER, Context.MODE_PRIVATE)
        val editor = prefs.edit().putString("$KEY_DAILY_PREFIX$dateKey", obj.toString())
        if (lastPrunedDateKey != dateKey) {
            lastPrunedDateKey = dateKey
            val validKeys = (0 until MAX_STORED_DAYS).map { "$KEY_DAILY_PREFIX${dateKeyForOffset(it)}" }.toSet()
            val validTod = (0 until MAX_STORED_DAYS).map { "$KEY_TOD_PREFIX${dateKeyForOffset(it)}" }.toSet()
            val validHw = (0 until 3).map { "$KEY_USM_HIGHWATER_PREFIX${dateKeyForOffset(it)}" }.toSet()
            prefs.all.keys.forEach { k ->
                if ((k.startsWith(KEY_DAILY_PREFIX) && k !in validKeys) ||
                    (k.startsWith(KEY_TOD_PREFIX) && k !in validTod) ||
                    (k.startsWith(KEY_USM_HIGHWATER_PREFIX) && k !in validHw)
                ) {
                    editor.remove(k)
                }
            }
        }
        editor.commit()
    }

    private fun addDurationToDayLocked(context: Context, dateKey: String, pkg: String, deltaMs: Long) {
        if (deltaMs <= 0L) return
        val map = loadDayMapLocked(context, dateKey)
        val cur = map[pkg] ?: (0L to 0)
        map[pkg] = (cur.first + deltaMs) to cur.second
        saveDayMapLocked(context, dateKey, map)
    }

    private fun incrementLaunchCountLocked(context: Context, dateKey: String, pkg: String) {
        val map = loadDayMapLocked(context, dateKey)
        val cur = map[pkg] ?: (0L to 0)
        map[pkg] = cur.first to (cur.second + 1)
        saveDayMapLocked(context, dateKey, map)
    }

    private fun addTimeOfDayBucketLocked(
        context: Context,
        dateKey: String,
        bucket: TvDayTimeBucket,
        pkg: String,
        deltaMs: Long
    ) {
        if (deltaMs <= 0L) return
        val prefs = context.getSharedPreferences(PREFS_LEDGER, Context.MODE_PRIVATE)
        val key = "$KEY_TOD_PREFIX$dateKey"
        val root = runCatching { JSONObject(prefs.getString(key, "{}") ?: "{}") }.getOrDefault(JSONObject())
        val bucketObj = root.optJSONObject(bucket.id) ?: JSONObject()
        val prev = bucketObj.optLong(pkg, 0L).coerceAtLeast(0L)
        bucketObj.put(pkg, prev + deltaMs)
        root.put(bucket.id, bucketObj)
        prefs.edit().putString(key, root.toString()).apply()
    }

    /**
     * Returns most-used package names for a specific time-of-day bucket across recent days.
     */
    fun getTopPackagesForTimeOfDay(
        context: Context,
        bucket: TvDayTimeBucket = TvDayTimeBucket.current(),
        limit: Int = 5
    ): List<String> {
        val prefs = context.getSharedPreferences(PREFS_LEDGER, Context.MODE_PRIVATE)
        val totals = linkedMapOf<String, Long>()
        synchronized(ledgerLock) {
            for (dayOffset in 0 until 7) {
                val raw = prefs.getString("$KEY_TOD_PREFIX${dateKeyForOffset(dayOffset)}", null) ?: continue
                runCatching {
                    val root = JSONObject(raw)
                    val bObj = root.optJSONObject(bucket.id) ?: return@runCatching
                    val keys = bObj.keys()
                    while (keys.hasNext()) {
                        val pkg = keys.next()
                        if (pkg != context.packageName && !isIgnoredPackage(pkg)) {
                            totals[pkg] = (totals[pkg] ?: 0L) + bObj.optLong(pkg, 0L).coerceAtLeast(0L)
                        }
                    }
                }
            }
        }
        return totals.entries
            .filter { it.value >= 30_000L }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    /**
     * Reconciles Android's UsageStatsManager for today without double counting or losing progress on reboot.
     * Note: If USM returns a smaller number after reboot than what we persisted locally before reboot,
     * only the incremental delta since the reboot is added (never resets persisted data to 0!).
     */
    private fun reconcileTodayWithUsageStatsLocked(context: Context) {
        if (!KeyRemapperBridge.hasUsageStatsPermission(context)) return
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = cal.timeInMillis
        val endMs = System.currentTimeMillis()
        val todayKey = dateKeyForOffset(0)

        val usmTimes = linkedMapOf<String, Long>()
        runCatching {
            // queryAndAggregateUsageStats returns a single deduplicated entry per packageName
            val agg = usm.queryAndAggregateUsageStats(startMs, endMs)
            agg?.forEach { (pkg, st) ->
                if (!isIgnoredPackage(pkg) && st.totalTimeInForeground > 0L) {
                    usmTimes[pkg] = st.totalTimeInForeground
                }
            }
        }
        if (usmTimes.isEmpty()) return

        val prefs = context.getSharedPreferences(PREFS_LEDGER, Context.MODE_PRIVATE)
        val hwKey = "$KEY_USM_HIGHWATER_PREFIX$todayKey"
        val hwObj = runCatching { JSONObject(prefs.getString(hwKey, "{}") ?: "{}") }.getOrDefault(JSONObject())
        val ledger = loadDayMapLocked(context, todayKey)

        // Seed launch counts cleanly from UsageEvents only when ledger has 0 launches for a package
        val usmLaunches = linkedMapOf<String, Int>()
        runCatching {
            val events = usm.queryEvents(startMs, endMs)
            val ev = UsageEvents.Event()
            var lastPkg = ""
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                @Suppress("DEPRECATION")
                val isResume = ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                if (isResume) {
                    val pkg = ev.packageName ?: continue
                    if (!isIgnoredPackage(pkg) && pkg != lastPkg) {
                        usmLaunches[pkg] = (usmLaunches[pkg] ?: 0) + 1
                        lastPkg = pkg
                    }
                }
            }
        }

        var changed = false
        usmTimes.forEach { (pkg, usmMs) ->
            val cur = ledger[pkg] ?: (0L to 0)
            val prevHw = hwObj.optLong(pkg, 0L)
            val newMs = when {
                cur.first == 0L -> usmMs
                usmMs > prevHw -> cur.first + (usmMs - prevHw)
                // If USM reset to a smaller value after reboot, keep cur.first intact and only add USM time beyond reboot
                usmMs < prevHw -> cur.first.coerceAtLeast(usmMs)
                else -> cur.first
            }
            val usmL = usmLaunches[pkg] ?: 0
            val newLaunches = maxOf(cur.second, usmL)
            if (newMs != cur.first || newLaunches != cur.second) {
                ledger[pkg] = newMs to newLaunches
                changed = true
            }
            hwObj.put(pkg, usmMs)
        }
        prefs.edit().putString(hwKey, hwObj.toString()).apply()
        if (changed) {
            saveDayMapLocked(context, todayKey, ledger)
        }
    }

    fun getTodayUsageMinutes(context: Context, packageName: String): Int {
        if (packageName.isBlank()) return 0
        synchronized(ledgerLock) {
            flushActiveSessionLocked(context.applicationContext, SystemClock.elapsedRealtime())
            reconcileTodayWithUsageStatsLocked(context.applicationContext)
            val todayMap = loadDayMapLocked(context.applicationContext, dateKeyForOffset(0))
            val ms = todayMap[packageName]?.first ?: 0L
            return (ms / 60_000L).toInt()
        }
    }

    suspend fun queryUsageSummary(context: Context, days: Int): TvUsageSummary = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val pm = appCtx.packageManager
        val mergedByPkg = linkedMapOf<String, Pair<Long, Int>>()

        synchronized(ledgerLock) {
            flushActiveSessionLocked(appCtx, SystemClock.elapsedRealtime())
            reconcileTodayWithUsageStatsLocked(appCtx)

            val dayCount = days.coerceIn(1, MAX_STORED_DAYS)
            for (offset in 0 until dayCount) {
                val dayMap = loadDayMapLocked(appCtx, dateKeyForOffset(offset))
                dayMap.forEach { (pkg, pair) ->
                    if (!isIgnoredPackage(pkg)) {
                        val prev = mergedByPkg[pkg] ?: (0L to 0)
                        mergedByPkg[pkg] = (prev.first + pair.first) to (prev.second + pair.second)
                    }
                }
            }
        }

        val records = mergedByPkg.entries.mapNotNull { (pkg, pair) ->
            val fg = pair.first
            val launches = pair.second
            if (fg < 1_000L && launches == 0) return@mapNotNull null
            val label = runCatching {
                val ai = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString()
            }.getOrDefault(pkg.substringAfterLast('.'))
            TvAppUsageRecord(
                packageName = pkg,
                label = label,
                foregroundMs = fg,
                launchCount = launches
            )
        }.sortedByDescending { it.foregroundMs }

        val totalMs = records.sumOf { it.foregroundMs }
        val totalLaunches = records.sumOf { it.launchCount }
        val mostUsed = records.firstOrNull()?.label ?: "—"

        TvUsageSummary(
            totalMs = totalMs,
            totalLaunches = totalLaunches,
            mostUsedLabel = mostUsed,
            records = records
        )
    }

    fun formatDuration(ms: Long): String {
        val totalMin = (ms / 60_000L).toInt()
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return when {
            hrs > 0 -> "${hrs}h ${mins}m"
            totalMin > 0 -> "${totalMin}m"
            ms >= 1_000L -> "${(ms / 1_000L)}s"
            else -> "0m"
        }
    }

    fun formatMinutes(mins: Int): String {
        if (mins <= 0) return "Off"
        val h = mins / 60
        val m = mins % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvScreenTimeDashboardDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedDays by remember { mutableIntStateOf(1) } // 1 = Today, 7 = 7 Days
    var hasPermission by remember { mutableStateOf(KeyRemapperBridge.hasUsageStatsPermission(context)) }
    var summary by remember { mutableStateOf(TvUsageSummary(0L, 0, "—", emptyList())) }
    var parentalConfig by remember { mutableStateOf(TvParentalControlsEngine.loadConfig(context)) }
    var limitTargetApp by remember { mutableStateOf<TvAppUsageRecord?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val todayFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(selectedDays, refreshTick) {
        hasPermission = KeyRemapperBridge.hasUsageStatsPermission(context)
        parentalConfig = TvParentalControlsEngine.loadConfig(context)
        summary = TvScreenTimeEngine.queryUsageSummary(context, selectedDays)
    }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { todayFocus.requestFocus() }
    }

    BackHandler {
        if (limitTargetApp != null) {
            limitTargetApp = null
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Color(0xFF151C32), Color(0xFF070A12))))
                .testTag("tv_screen_time_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF5121728)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .fillMaxHeight(0.86f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(26.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BarChart,
                                contentDescription = "Screen Time",
                                tint = CyanPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "Screen Time",
                                color = Color.White,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!hasPermission) {
                                TvDpadDialogButton(
                                    text = "Usage Access",
                                    icon = Icons.Default.AccessTime,
                                    containerColor = AmberAccent.copy(alpha = 0.22f),
                                    contentColor = AmberAccent,
                                    onClick = {
                                        KeyRemapperBridge.requestUsageStatsPermission(context)
                                        scope.launch {
                                            delay(1500L)
                                            refreshTick++
                                        }
                                    },
                                    testTag = "screentime_grant_btn"
                                )
                            }
                            TvDpadDialogButton(
                                text = "Today",
                                icon = Icons.Default.AccessTime,
                                containerColor = if (selectedDays == 1) CyanPrimary else Color(0xFF232B42),
                                contentColor = if (selectedDays == 1) Color(0xFF0E121D) else Color.White,
                                onClick = { selectedDays = 1 },
                                modifier = Modifier.focusRequester(todayFocus),
                                testTag = "screentime_today_btn"
                            )
                            TvDpadDialogButton(
                                text = "7 Days",
                                icon = Icons.Default.BarChart,
                                containerColor = if (selectedDays == 7) CyanPrimary else Color(0xFF232B42),
                                contentColor = if (selectedDays == 7) Color(0xFF0E121D) else Color.White,
                                onClick = { selectedDays = 7 },
                                testTag = "screentime_week_btn"
                            )
                            TvDpadDialogButton(
                                text = "Refresh",
                                icon = Icons.Default.Refresh,
                                containerColor = Color(0xFF232B42),
                                contentColor = CyanPrimary,
                                onClick = { refreshTick++ }
                            )
                            TvDpadDialogButton(
                                text = "Close",
                                icon = Icons.Default.Close,
                                containerColor = Color(0xFF252B3F),
                                contentColor = Color.White,
                                onClick = onDismiss,
                                testTag = "screentime_close_btn"
                            )
                        }
                    }

                    if (!hasPermission && summary.records.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    text = "Usage Access Required",
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                TvDpadDialogButton(
                                    text = "Grant Usage Access",
                                    icon = Icons.Default.AccessTime,
                                    containerColor = CyanPrimary,
                                    contentColor = Color(0xFF0E121D),
                                    onClick = {
                                        KeyRemapperBridge.requestUsageStatsPermission(context)
                                        scope.launch {
                                            delay(1500L)
                                            refreshTick++
                                        }
                                    },
                                    testTag = "screentime_grant_btn"
                                )
                            }
                        }
                    } else {
                        // KPI Row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ScreenTimeKpiCard(
                                label = if (selectedDays == 1) "Today" else "Past 7 Days",
                                value = TvScreenTimeEngine.formatDuration(summary.totalMs),
                                accent = CyanPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            ScreenTimeKpiCard(
                                label = "Most Used",
                                value = summary.mostUsedLabel,
                                accent = EmeraldSuccess,
                                modifier = Modifier.weight(1f)
                            )
                            ScreenTimeKpiCard(
                                label = "App Opens",
                                value = summary.totalLaunches.toString(),
                                accent = VioletSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (summary.records.isEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                Text("No app usage recorded yet", color = Color(0xFF8C95B5), fontSize = 15.sp)
                            }
                        } else {
                            val maxMs = summary.records.maxOfOrNull { it.foregroundMs }?.coerceAtLeast(1L) ?: 1L
                            LazyColumn(
                                state = listState,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("screentime_apps_list")
                            ) {
                                itemsIndexed(summary.records, key = { _, it -> it.packageName }) { idx, rec ->
                                    val frac = (rec.foregroundMs.toFloat() / maxMs.toFloat()).coerceIn(0.03f, 1f)
                                    val limitMins = parentalConfig.appDailyLimitMinutes[rec.packageName] ?: 0
                                    var rowFocused by remember { mutableStateOf(false) }

                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (rowFocused) Color(0xFF25304F) else Color(0xFF1A2136),
                                        border = BorderStroke(
                                            width = if (rowFocused) 2.dp else 1.dp,
                                            color = if (rowFocused) CyanPrimary else Color(0x22FFFFFF)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { st ->
                                                rowFocused = st.isFocused
                                                if (st.isFocused) {
                                                    scope.launch {
                                                        runCatching { listState.animateScrollToItem(idx) }
                                                    }
                                                }
                                            }
                                            .onPreviewKeyEvent { ev ->
                                                val code = ev.nativeKeyEvent.keyCode
                                                val isOkKey = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                                                    code == KeyEvent.KEYCODE_ENTER ||
                                                    code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                                                    code == KeyEvent.KEYCODE_MENU
                                                if (isOkKey && ev.nativeKeyEvent.action == KeyEvent.ACTION_UP) {
                                                    limitTargetApp = rec
                                                    true
                                                } else if (isOkKey && ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && ev.nativeKeyEvent.isLongPress) {
                                                    limitTargetApp = rec
                                                    true
                                                } else {
                                                    false
                                                }
                                            }
                                            .combinedClickable(
                                                onClick = { limitTargetApp = rec },
                                                onLongClick = { limitTargetApp = rec }
                                            )
                                            .focusable()
                                            .testTag("screentime_app_row_${rec.packageName}")
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = rec.label,
                                                    color = Color.White,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    if (limitMins > 0) {
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = AmberAccent.copy(alpha = 0.2f),
                                                            border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.6f))
                                                        ) {
                                                            Text(
                                                                text = "Limit ${TvScreenTimeEngine.formatMinutes(limitMins)}",
                                                                color = AmberAccent,
                                                                fontSize = 11.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                            )
                                                        }
                                                    } else if (rowFocused) {
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = CyanPrimary.copy(alpha = 0.18f)
                                                        ) {
                                                            Text(
                                                                text = "OK: Set Limit",
                                                                color = CyanPrimary,
                                                                fontSize = 11.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = "${TvScreenTimeEngine.formatDuration(rec.foregroundMs)} • ${rec.launchCount} opens",
                                                        color = CyanPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                            LinearProgressIndicator(
                                                progress = { frac },
                                                color = if (limitMins > 0 && (rec.foregroundMs / 60_000L) >= limitMins) CoralAccent else CyanPrimary,
                                                trackColor = Color(0xFF28324F),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Daily Screen Time Limit Picker Dialog
            val targetApp = limitTargetApp
            if (targetApp != null) {
                ScreenTimeAppLimitDialog(
                    app = targetApp,
                    currentLimitMinutes = parentalConfig.appDailyLimitMinutes[targetApp.packageName] ?: 0,
                    onSaveLimit = { newMins ->
                        TvParentalControlsEngine.setAppDailyLimitMinutes(context, targetApp.packageName, newMins)
                        parentalConfig = TvParentalControlsEngine.loadConfig(context)
                        limitTargetApp = null
                        val label = if (newMins <= 0) "Cleared limit for ${targetApp.label}" else "Limit set: ${targetApp.label} (${TvScreenTimeEngine.formatMinutes(newMins)}/day)"
                        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
                    },
                    onDismiss = { limitTargetApp = null }
                )
            }
        }
    }
}

@Composable
private fun ScreenTimeAppLimitDialog(
    app: TvAppUsageRecord,
    currentLimitMinutes: Int,
    onSaveLimit: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var draftMinutes by remember(app.packageName) { mutableIntStateOf(currentLimitMinutes) }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(app.packageName) {
        delay(60L)
        runCatching { firstFocus.requestFocus() }
    }

    BackHandler { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xC8050811))
                .testTag("screentime_limit_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF151B2E)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.6f)),
                modifier = Modifier.width(480.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(24.dp))
                        Text(
                            text = "${app.label} Daily Limit",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Daily Allowance",
                            color = Color(0xFFB5BDD8),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = TvScreenTimeEngine.formatMinutes(draftMinutes),
                            color = if (draftMinutes > 0) AmberAccent else EmeraldSuccess,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(0, 15, 30, 60, 120).forEachIndexed { idx, preset ->
                            DisplayChipBtn(
                                label = if (preset == 0) "Off" else TvScreenTimeEngine.formatMinutes(preset),
                                selected = draftMinutes == preset,
                                modifier = if (idx == 0) Modifier.focusRequester(firstFocus).weight(1f) else Modifier.weight(1f)
                            ) {
                                draftMinutes = preset
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DisplayChipBtn("-15m", Modifier.weight(1f)) {
                            draftMinutes = (draftMinutes - 15).coerceAtLeast(0)
                        }
                        DisplayChipBtn("+15m", Modifier.weight(1f)) {
                            draftMinutes = (draftMinutes + 15).coerceAtMost(480)
                        }
                        DisplayChipBtn("90m", Modifier.weight(1f), selected = draftMinutes == 90) {
                            draftMinutes = 90
                        }
                        DisplayChipBtn("3h", Modifier.weight(1f), selected = draftMinutes == 180) {
                            draftMinutes = 180
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TvDpadDialogButton(
                            text = "Cancel",
                            icon = Icons.Default.Close,
                            containerColor = Color(0xFF252D46),
                            contentColor = Color.White,
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        )
                        TvDpadDialogButton(
                            text = "Save",
                            icon = Icons.Default.Check,
                            containerColor = CyanPrimary,
                            contentColor = Color(0xFF0E121D),
                            onClick = { onSaveLimit(draftMinutes) },
                            modifier = Modifier.weight(1f),
                            testTag = "screentime_save_limit_btn"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenTimeKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF1A2136),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Text(label, color = Color(0xFF9EA6C4), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = value,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Custom Display Resolution & DPI (160 to 320) dialog.
 */
@Composable
fun TvCustomDisplayDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedRes = remember { TvCustomDisplayPrefs.getSavedResolution(context) }
    val currentDpi = remember {
        val saved = TvCustomDisplayPrefs.customDpi.value
        if (saved in TvCustomDisplayPrefs.MIN_DPI..TvCustomDisplayPrefs.MAX_DPI) saved
        else context.resources.displayMetrics.densityDpi.coerceIn(TvCustomDisplayPrefs.MIN_DPI, TvCustomDisplayPrefs.MAX_DPI)
    }

    var widthPx by remember { mutableIntStateOf(savedRes.first) }
    var heightPx by remember { mutableIntStateOf(savedRes.second) }
    var dpiVal by remember { mutableIntStateOf(currentDpi) }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { firstFocus.requestFocus() }
    }

    BackHandler { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Color(0xFF151C32), Color(0xFF070A12))))
                .testTag("tv_custom_display_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF5121728)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .fillMaxHeight(0.80f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(26.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DisplaySettings,
                                contentDescription = "Resolution & DPI",
                                tint = CyanPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "Resolution & DPI",
                                color = Color.White,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        TvDpadDialogButton(
                            text = "Close",
                            icon = Icons.Default.Close,
                            containerColor = Color(0xFF252B3F),
                            contentColor = Color.White,
                            onClick = onDismiss,
                            testTag = "display_close_btn"
                        )
                    }

                    // DPI Section (160 - 320, any integer)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF1A2136),
                        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Display DPI (160–320)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "$dpiVal DPI",
                                    color = CyanPrimary,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                DisplayChipBtn("-10", Modifier.focusRequester(firstFocus)) {
                                    dpiVal = (dpiVal - 10).coerceIn(TvCustomDisplayPrefs.MIN_DPI, TvCustomDisplayPrefs.MAX_DPI)
                                }
                                DisplayChipBtn("-1") {
                                    dpiVal = (dpiVal - 1).coerceIn(TvCustomDisplayPrefs.MIN_DPI, TvCustomDisplayPrefs.MAX_DPI)
                                }
                                DisplayChipBtn("+1") {
                                    dpiVal = (dpiVal + 1).coerceIn(TvCustomDisplayPrefs.MIN_DPI, TvCustomDisplayPrefs.MAX_DPI)
                                }
                                DisplayChipBtn("+10") {
                                    dpiVal = (dpiVal + 10).coerceIn(TvCustomDisplayPrefs.MIN_DPI, TvCustomDisplayPrefs.MAX_DPI)
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                listOf(160, 200, 240, 280, 320).forEach { preset ->
                                    DisplayChipBtn(
                                        label = "$preset",
                                        selected = dpiVal == preset
                                    ) { dpiVal = preset }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TvDpadDialogButton(
                                    text = "Apply DPI",
                                    icon = Icons.Default.Check,
                                    containerColor = CyanPrimary,
                                    contentColor = Color(0xFF0E121D),
                                    onClick = {
                                        TvCustomDisplayPrefs.setCustomDpi(context, dpiVal)
                                        if (RnaAdbEngine.isConnected) {
                                            scope.launch(Dispatchers.IO) {
                                                RnaAdbEngine.executeShell("wm density $dpiVal")
                                            }
                                        }
                                        Toast.makeText(context, "DPI set to $dpiVal", Toast.LENGTH_SHORT).show()
                                    },
                                    testTag = "display_apply_dpi_btn"
                                )
                                TvDpadDialogButton(
                                    text = "Reset DPI",
                                    icon = Icons.Default.RestartAlt,
                                    containerColor = Color(0xFF252D46),
                                    contentColor = Color.White,
                                    onClick = {
                                        TvCustomDisplayPrefs.setCustomDpi(context, 0)
                                        if (RnaAdbEngine.isConnected) {
                                            scope.launch(Dispatchers.IO) {
                                                RnaAdbEngine.executeShell("wm density reset")
                                            }
                                        }
                                        Toast.makeText(context, "DPI reset", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }

                    // Resolution Section (Presets + Custom WxH)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF1A2136),
                        border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.AspectRatio, null, tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
                                    Text("Resolution", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = "${widthPx} × ${heightPx}",
                                    color = EmeraldSuccess,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    Pair(1280, 720),
                                    Pair(1600, 900),
                                    Pair(1920, 1080),
                                    Pair(2560, 1440),
                                    Pair(3840, 2160)
                                ).forEach { (w, h) ->
                                    DisplayChipBtn(
                                        label = "${w}×${h}",
                                        selected = widthPx == w && heightPx == h
                                    ) {
                                        widthPx = w
                                        heightPx = h
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("W:", color = Color(0xFF9EA6C4), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                DisplayChipBtn("-80") { widthPx = (widthPx - 80).coerceIn(640, 3840) }
                                DisplayChipBtn("+80") { widthPx = (widthPx + 80).coerceIn(640, 3840) }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("H:", color = Color(0xFF9EA6C4), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                DisplayChipBtn("-45") { heightPx = (heightPx - 45).coerceIn(360, 2160) }
                                DisplayChipBtn("+45") { heightPx = (heightPx + 45).coerceIn(360, 2160) }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TvDpadDialogButton(
                                    text = "Apply Resolution",
                                    icon = Icons.Default.Check,
                                    containerColor = EmeraldSuccess,
                                    contentColor = Color(0xFF071A12),
                                    onClick = {
                                        TvCustomDisplayPrefs.saveResolution(context, widthPx, heightPx)
                                        if (RnaAdbEngine.isConnected) {
                                            scope.launch(Dispatchers.IO) {
                                                RnaAdbEngine.executeShell("wm size ${widthPx}x${heightPx}")
                                            }
                                            Toast.makeText(context, "Resolution set to ${widthPx}×${heightPx}", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Connect ADB to apply system resolution", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    testTag = "display_apply_res_btn"
                                )
                                TvDpadDialogButton(
                                    text = "Reset Resolution",
                                    icon = Icons.Default.RestartAlt,
                                    containerColor = Color(0xFF252D46),
                                    contentColor = Color.White,
                                    onClick = {
                                        if (RnaAdbEngine.isConnected) {
                                            scope.launch(Dispatchers.IO) {
                                                RnaAdbEngine.executeShell("wm size reset")
                                            }
                                            Toast.makeText(context, "Resolution reset", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Connect ADB to reset resolution", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisplayChipBtn(
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            focused -> Color.White
            selected -> CyanPrimary.copy(alpha = 0.25f)
            else -> Color(0xFF252E47)
        },
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) CyanPrimary else if (selected) CyanPrimary else Color(0x28FFFFFF)
        ),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .focusable()
    ) {
        Text(
            text = label,
            color = when {
                focused -> Color(0xFF0E121D)
                selected -> CyanPrimary
                else -> Color.White
            },
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        )
    }
}
