package com.frostysys.ui.tv

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.Coil
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.Locale

data class TvRamCleanupReport(
    val adbConnected: Boolean,
    val killedPackageCount: Int,
    val stockLauncherKilled: Boolean,
    val freedEstimatedMb: Int,
    val availableRamMb: Int,
    val error: String = ""
)

object TvResourceOptimizer {

    const val KEY_AUTO_KILL_BG_APPS = "rna_auto_kill_background_apps"
    const val KEY_STARTUP_BLOCKLIST_JSON = "rna_startup_app_blocklist_v1"
    const val KEY_STARTUP_BLOCK_ENABLED = "rna_startup_app_block_enabled_v1"
    const val KEY_SCHEDULED_RAM_TRIM_MINS = "rna_scheduled_ram_trim_minutes_v1"

    private val sweepMutex = Mutex()
    @Volatile
    private var lastAutoSweepMs: Long = 0L
    @Volatile
    private var lastScheduledTrimMs: Long = 0L

    fun isAutoKillBackgroundEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        return prefs.getBoolean(KEY_AUTO_KILL_BG_APPS, false)
    }

    fun setAutoKillBackgroundEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit().putBoolean(KEY_AUTO_KILL_BG_APPS, enabled).apply()
    }

    fun isStartupBlockerEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_STARTUP_BLOCK_ENABLED, true)
    }

    fun setStartupBlockerEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_STARTUP_BLOCK_ENABLED, enabled).apply()
    }

    fun getStartupBlocklist(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_STARTUP_BLOCKLIST_JSON, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            val out = linkedSetOf<String>()
            for (i in 0 until arr.length()) {
                arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { out.add(it) }
            }
            out
        }.getOrDefault(emptySet())
    }

    fun setStartupBlocklist(context: Context, packages: Set<String>) {
        val arr = JSONArray()
        packages.forEach { if (it.isNotBlank()) arr.put(it.trim()) }
        context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_STARTUP_BLOCKLIST_JSON, arr.toString()).apply()
    }

    fun getScheduledRamTrimMinutes(context: Context): Int {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_SCHEDULED_RAM_TRIM_MINS, 0).coerceIn(0, 240)
    }

    fun setScheduledRamTrimMinutes(context: Context, minutes: Int) {
        context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_SCHEDULED_RAM_TRIM_MINS, minutes.coerceIn(0, 240)).apply()
    }

    /**
     * Stops all apps in the user's Startup Blocker / Bloatware Blocklist (boot & performance mode).
     */
    suspend fun runStartupAppBlocker(
        context: Context,
        activeForegroundPackage: String? = null
    ): Int = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        if (!isStartupBlockerEnabled(appCtx)) return@withContext 0
        val blocklist = getStartupBlocklist(appCtx)
        if (blocklist.isEmpty()) return@withContext 0
        val validPkgRegex = Regex("^[a-zA-Z0-9._]+$")
        val protected = buildProtectedPackageSet(appCtx)
        if (!activeForegroundPackage.isNullOrBlank()) protected.add(activeForegroundPackage)
        val targets = blocklist.filter { validPkgRegex.matches(it) && it !in protected }
        if (targets.isEmpty()) return@withContext 0

        if (RnaAdbEngine.isConnected) {
            val script = buildString {
                append("for p in ")
                append(targets.joinToString(" "))
                append("; do am force-stop \"\$p\" 2>/dev/null; done")
            }
            RnaAdbEngine.executeShell(script, timeoutMs = 10_000L)
        } else {
            val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            targets.forEach { pkg ->
                @Suppress("DEPRECATION")
                runCatching { am?.killBackgroundProcesses(pkg) }
            }
        }
        targets.size
    }

    /**
     * Runs scheduled periodic RAM trim & cache reclamation if the configured interval has elapsed.
     */
    suspend fun runScheduledRamTrimIfDue(
        context: Context,
        activeForegroundPackage: String? = null
    ): TvRamCleanupReport? {
        val appCtx = context.applicationContext
        val intervalMins = getScheduledRamTrimMinutes(appCtx)
        if (intervalMins <= 0) return null
        val now = System.currentTimeMillis()
        val intervalMs = intervalMins * 60_000L
        if (now - lastScheduledTrimMs < intervalMs) return null
        lastScheduledTrimMs = now

        withContext(Dispatchers.Main) {
            runCatching { Coil.imageLoader(appCtx).memoryCache?.clear() }
            if (TvAppRamCache.bannerBitmaps.size > 18) {
                TvAppRamCache.bannerBitmaps.clear()
            }
        }
        runStartupAppBlocker(appCtx, activeForegroundPackage)
        if (RnaAdbEngine.isConnected) {
            return killUnusedAppsViaAdb(
                context = appCtx,
                activeForegroundPackage = activeForegroundPackage,
                trimCaches = true,
                tryAutoConnect = false
            )
        }
        return null
    }

    /**
     * Debounced real-ADB sweep invoked when returning to RNA. TV or switching apps.
     * Does nothing if ADB is not connected (never fakes RAM cleaning).
     */
    suspend fun runAutoSweepIfEligible(
        context: Context,
        activeForegroundPackage: String? = null
    ): TvRamCleanupReport? {
        if (!isAutoKillBackgroundEnabled(context)) return null
        if (!RnaAdbEngine.isConnected) return null
        val now = System.currentTimeMillis()
        if (now - lastAutoSweepMs < 4_500L) return null
        lastAutoSweepMs = now
        return killUnusedAppsViaAdb(
            context = context,
            activeForegroundPackage = activeForegroundPackage,
            trimCaches = false,
            tryAutoConnect = false
        )
    }

    /**
     * Force-stops all non-open user apps and the stock Android TV launcher via real ADB.
     */
    suspend fun killUnusedAppsViaAdb(
        context: Context,
        activeForegroundPackage: String? = null,
        trimCaches: Boolean = true,
        tryAutoConnect: Boolean = true
    ): TvRamCleanupReport = withContext(Dispatchers.IO) {
        sweepMutex.withLock {
            val appCtx = context.applicationContext
            val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

            if (!RnaAdbEngine.isConnected && tryAutoConnect) {
                val debugState = RnaAdbEngine.inspectDeviceDebugState(appCtx)
                if (debugState.wirelessDebuggingEnabled || debugState.usbDebuggingEnabled) {
                    RnaAdbEngine.autoConnectLocalTv(appCtx)
                }
            }

            if (!RnaAdbEngine.isConnected) {
                val curAvail = readAvailableRamMb(am)
                return@withLock TvRamCleanupReport(
                    adbConnected = false,
                    killedPackageCount = 0,
                    stockLauncherKilled = false,
                    freedEstimatedMb = 0,
                    availableRamMb = curAvail,
                    error = "Connect ADB Tools first"
                )
            }

            val beforeMb = readAvailableRamMb(am)
            val protectedPackages = buildProtectedPackageSet(appCtx)
            val activePkg = activeForegroundPackage?.trim().orEmpty()
            if (activePkg.isNotBlank()) {
                protectedPackages.add(activePkg)
            }

            val prefs = appCtx.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
            val shouldKillStockLauncher = prefs.getBoolean(RnaHomeInterceptorService.KEY_INTERCEPT_HOME, true) ||
                RnaAdbEngine.isForceReplaceLauncherEnabled(appCtx)

            val stockLaunchers = if (shouldKillStockLauncher) {
                RnaAdbEngine.detectInstalledStockLauncherPackages(appCtx)
                    .filter { it != activePkg && it != appCtx.packageName }
            } else {
                emptyList()
            }

            val targets = linkedSetOf<String>()
            targets.addAll(stockLaunchers)
            if (isStartupBlockerEnabled(appCtx)) {
                targets.addAll(getStartupBlocklist(appCtx).filter { it !in protectedPackages })
            }

            // Collect installed third-party & non-persistent updated apps (never killing protected OS/IME/a11y/active app)
            runCatching {
                val pm = appCtx.packageManager
                val installed = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                installed.forEach { info ->
                    val pkg = info.packageName
                    if (pkg.isBlank() || pkg in protectedPackages) return@forEach
                    val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val isPersistent = (info.flags and ApplicationInfo.FLAG_PERSISTENT) != 0
                    if (!isSystem && !isPersistent) {
                        targets.add(pkg)
                    }
                }
            }

            val validPkgRegex = Regex("^[a-zA-Z0-9._]+$")
            val safeTargets = targets.filter { validPkgRegex.matches(it) }

            val script = buildString {
                append("am kill-all 2>/dev/null; ")
                if (safeTargets.isNotEmpty()) {
                    append("for p in ")
                    append(safeTargets.joinToString(" "))
                    append("; do am force-stop \"\$p\" 2>/dev/null; done; ")
                }
                if (trimCaches) {
                    append("pm trim-caches 999999999999 2>/dev/null; ")
                }
                append("echo ADB_RAM_CLEANED")
            }

            val res = RnaAdbEngine.executeShell(script, timeoutMs = 15_000L)

            if (trimCaches) {
                runCatching { Coil.imageLoader(appCtx).memoryCache?.clear() }
                if (TvPerformanceMode.isUltraMode && TvAppRamCache.bannerBitmaps.size > 24) {
                    TvAppRamCache.bannerBitmaps.clear()
                }
            }

            val afterMb = readAvailableRamMb(am)
            val freedMb = (afterMb - beforeMb).coerceAtLeast(0)

            TvRamCleanupReport(
                adbConnected = res.success || RnaAdbEngine.isConnected,
                killedPackageCount = safeTargets.size,
                stockLauncherKilled = stockLaunchers.isNotEmpty() && res.success,
                freedEstimatedMb = freedMb,
                availableRamMb = afterMb,
                error = if (res.success) "" else res.error.ifBlank { "ADB cleanup failed" }
            )
        }
    }

    private fun readAvailableRamMb(am: ActivityManager?): Int {
        if (am == null) return 0
        val info = ActivityManager.MemoryInfo()
        runCatching { am.getMemoryInfo(info) }
        return (info.availMem / (1024L * 1024L)).toInt().coerceAtLeast(0)
    }

    private fun buildProtectedPackageSet(context: Context): HashSet<String> {
        val set = hashSetOf(
            context.packageName,
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.tv.settings",
            "com.android.providers.settings",
            "com.android.providers.media",
            "com.android.providers.media.module",
            "com.android.bluetooth",
            "com.android.networkstack",
            "com.android.inputmethod.latin",
            "com.google.android.inputmethod.latin",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.google.android.webview",
            "com.android.webview",
            "com.android.vending",
            "com.google.android.tts",
            "com.google.android.katniss"
        )
        runCatching {
            val ime = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD
            )?.substringBefore('/')
            if (!ime.isNullOrBlank()) set.add(ime)
        }
        runCatching {
            val enabledA11y = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            enabledA11y.split(':').forEach { entry ->
                val pkg = entry.substringBefore('/').trim()
                if (pkg.isNotBlank()) set.add(pkg)
            }
        }
        return set
    }
}

@Composable
fun TvStartupBlockerAndRamTrimDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var blocklist by remember { mutableStateOf(TvResourceOptimizer.getStartupBlocklist(context)) }
    var trimMinutes by remember { mutableIntStateOf(TvResourceOptimizer.getScheduledRamTrimMinutes(context)) }
    var installedApps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    val firstFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            val leanbackIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            (pm.queryIntentActivities(mainIntent, 0) + pm.queryIntentActivities(leanbackIntent, 0))
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName || pkg.startsWith("com.android.settings")) return@mapNotNull null
                    pkg to info.loadLabel(pm).toString()
                }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase(Locale.US) }
        }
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
                .background(Brush.radialGradient(listOf(Color(0xFF151C32), Color(0xFF070A12))))
                .testTag("tv_startup_blocker_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF5121728)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .fillMaxHeight(0.84f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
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
                            Icon(Icons.Default.Block, null, tint = CoralAccent, modifier = Modifier.size(24.dp))
                            Text(
                                text = "Startup Blocker & Auto-RAM Trim",
                                color = Color.White,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvDpadDialogButton(
                                text = "Run Now",
                                icon = Icons.Default.Memory,
                                containerColor = EmeraldSuccess,
                                contentColor = Color(0xFF071A12),
                                onClick = {
                                    scope.launch {
                                        val stopped = TvResourceOptimizer.runStartupAppBlocker(context)
                                        val report = if (RnaAdbEngine.isConnected) {
                                            TvResourceOptimizer.killUnusedAppsViaAdb(context, trimCaches = true, tryAutoConnect = false)
                                        } else null
                                        val msg = if (report != null && report.adbConnected) {
                                            "Stopped ${report.killedPackageCount} apps (${report.availableRamMb} MB free)"
                                        } else {
                                            "Stopped $stopped blocklisted apps"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                            TvDpadDialogButton(
                                text = "Done",
                                icon = Icons.Default.Check,
                                containerColor = CyanPrimary,
                                contentColor = Color(0xFF0E121D),
                                onClick = onDismiss,
                                testTag = "startup_blocker_done_btn"
                            )
                        }
                    }

                    // Scheduled Auto-RAM Trim Interval Row
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF1A2136),
                        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Auto-RAM Trim Schedule",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0 to "Off", 15 to "15m", 30 to "30m", 60 to "1h").forEachIndexed { idx, (mins, lbl) ->
                                    val selected = trimMinutes == mins
                                    var focused by remember { mutableStateOf(false) }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = when {
                                            focused -> Color.White
                                            selected -> CyanPrimary.copy(alpha = 0.28f)
                                            else -> Color(0xFF252E47)
                                        },
                                        border = BorderStroke(if (focused) 2.dp else 1.dp, if (selected || focused) CyanPrimary else Color(0x28FFFFFF)),
                                        modifier = (if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier)
                                            .onFocusChanged { focused = it.isFocused }
                                            .clickable {
                                                trimMinutes = mins
                                                TvResourceOptimizer.setScheduledRamTrimMinutes(context, mins)
                                            }
                                            .focusable()
                                    ) {
                                        Text(
                                            text = lbl,
                                            color = if (focused) Color(0xFF0E121D) else Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Blocked at Boot & Performance Mode (${blocklist.size})",
                        color = Color(0xFFB5BDD8),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )

                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(installedApps, key = { _, item -> item.first }) { idx, (pkg, label) ->
                            val isBlocked = pkg in blocklist
                            var rowFocused by remember { mutableStateOf(false) }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (rowFocused) Color(0xFF242E4C) else Color(0xFF181F33),
                                border = BorderStroke(
                                    width = if (rowFocused) 2.dp else 1.dp,
                                    color = if (rowFocused) CyanPrimary else if (isBlocked) CoralAccent.copy(alpha = 0.5f) else Color(0x20FFFFFF)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged {
                                        rowFocused = it.isFocused
                                        if (it.isFocused) {
                                            scope.launch { runCatching { listState.animateScrollToItem(idx) } }
                                        }
                                    }
                                    .clickable {
                                        val next = blocklist.toMutableSet()
                                        if (!next.add(pkg)) next.remove(pkg)
                                        blocklist = next
                                        TvResourceOptimizer.setStartupBlocklist(context, next)
                                    }
                                    .focusable()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        color = Color.White,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Checkbox(
                                        checked = isBlocked,
                                        onCheckedChange = null,
                                        colors = CheckboxDefaults.colors(checkedColor = CoralAccent, checkmarkColor = Color.White)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
