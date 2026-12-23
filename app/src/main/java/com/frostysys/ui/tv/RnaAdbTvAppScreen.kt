package com.frostysys.ui.tv

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import com.frostysys.R
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.BodyFontFamily
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MonoFontFamily
import com.frostysys.ui.theme.VioletSecondary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val AdbCanvasBg = Color(0xFF070A12)
private val AdbSidebarBg = Color(0xFF0D1322)
private val AdbCardBg = Color(0xFF121A2C)
private val AdbCardBorder = Color(0x26FFFFFF)

private data class TvAdbInstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val sourceApkPath: String,
    val isSystem: Boolean,
    val isEnabled: Boolean,
    val iconBitmap: ImageBitmap?
)

private data class ShellLogEntry(
    val id: Long,
    val command: String,
    val output: String,
    val isAiGenerated: Boolean = false,
    val isError: Boolean = false
)

/**
 * Full-Screen Built-In RNA ADB App for Android TV.
 * - Optional (not in Favorites by default; lives in All Apps).
 * - Automatic Developer Options + USB / Wireless Debugging onboarding & local ADB connection.
 * - Left Rail Tabs: Apps (Disable/Uninstall/Edit APK) | Shell (ADB/Bash + Dedicated ADB AI) |
 *   ADB Settings (Default Home, Animations, DPI, Screenshot, Power) |
 *   Advanced (ADB Remote Input, ADB Keyboard Mode, Mobile RNA Bridge, RSA Keys).
 */
@Composable
internal fun RnaAdbTvAppScreen(
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val adbState by RnaAdbEngine.connectionState.collectAsState()
    var debugState by remember { mutableStateOf(RnaAdbEngine.inspectDeviceDebugState(context)) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Apps, 1: Shell, 2: ADB Settings, 3: Advanced
    var showConnectGuide by remember { mutableStateOf(!RnaAdbEngine.isConnected) }
    var manualPortText by remember { mutableStateOf(RnaAdbEngine.getLastPort(context).toString()) }
    var autoConnectAttempted by remember { mutableStateOf(false) }

    val navConnectFocusRequester = remember { FocusRequester() }
    val navAppsFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        RnaAdbEngine.syncPreferences(context)
        debugState = RnaAdbEngine.inspectDeviceDebugState(context)
        if (!autoConnectAttempted && !RnaAdbEngine.isConnected &&
            (debugState.wirelessDebuggingEnabled || debugState.usbDebuggingEnabled)
        ) {
            autoConnectAttempted = true
            val res = RnaAdbEngine.autoConnectLocalTv(context)
            if (res.success) {
                showConnectGuide = false
            }
        }
    }

    // Guarantee D-Pad focus lands cleanly inside ADB Tools on open AND right after auto-connect!
    LaunchedEffect(showConnectGuide) {
        delay(90L)
        runCatching {
            if (showConnectGuide) {
                navConnectFocusRequester.requestFocus()
            } else {
                navAppsFocusRequester.requestFocus()
            }
        }
    }

    // Keep debug flags live when user returns from System Developer Options
    LaunchedEffect(showConnectGuide) {
        while (showConnectGuide) {
            debugState = RnaAdbEngine.inspectDeviceDebugState(context)
            if (RnaAdbEngine.isConnected) {
                showConnectGuide = false
                break
            }
            delay(1_200L)
        }
    }

    BackHandler {
        if (showConnectGuide && RnaAdbEngine.isConnected) {
            showConnectGuide = false
        } else {
            onClose()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(AdbCanvasBg)
    ) {
        // Left Navigation Rail
        Column(
            modifier = Modifier
                .width(248.dp)
                .fillMaxHeight()
                .background(AdbSidebarBg)
                .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // App Brand Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_rna_adb_tools_logo),
                    contentDescription = "ADB Tools",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Column {
                    Text(
                        text = "ADB Tools",
                        color = Color.White,
                        fontFamily = DisplayFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when (adbState.status) {
                                        AdbConnectionStatus.CONNECTED -> EmeraldSuccess
                                        AdbConnectionStatus.AWAITING_AUTHORIZATION,
                                        AdbConnectionStatus.DISCOVERING -> AmberAccent
                                        else -> Color(0xFF64748B)
                                    }
                                )
                        )
                        Text(
                            text = when (adbState.status) {
                                AdbConnectionStatus.CONNECTED -> "Connected :${adbState.port}"
                                AdbConnectionStatus.AWAITING_AUTHORIZATION -> "Approve Prompt"
                                AdbConnectionStatus.DISCOVERING -> "Scanning..."
                                else -> "Disconnected"
                            },
                            color = Color(0xFF94A3B8),
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Connection Guide / Status Pill
            AdbNavRailButton(
                label = if (adbState.status == AdbConnectionStatus.CONNECTED) "Connection Ready" else "Connect ADB",
                icon = if (adbState.status == AdbConnectionStatus.CONNECTED) Icons.Default.Wifi else Icons.Default.Link,
                selected = showConnectGuide,
                accent = if (adbState.status == AdbConnectionStatus.CONNECTED) EmeraldSuccess else AmberAccent,
                testTag = "adb_nav_connect_btn",
                modifier = Modifier.focusRequester(navConnectFocusRequester)
            ) {
                showConnectGuide = !showConnectGuide
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // Primary Tabs (Apps -> Shell -> ADB Settings -> Advanced)
            AdbNavRailButton(
                label = "Apps",
                icon = Icons.Default.Apps,
                selected = !showConnectGuide && selectedTab == 0,
                accent = CyanPrimary,
                testTag = "adb_nav_apps_tab",
                modifier = Modifier.focusRequester(navAppsFocusRequester)
            ) {
                showConnectGuide = false
                selectedTab = 0
            }

            AdbNavRailButton(
                label = "Shell & AI",
                icon = Icons.Default.Terminal,
                selected = !showConnectGuide && selectedTab == 1,
                accent = VioletSecondary,
                testTag = "adb_nav_shell_tab"
            ) {
                showConnectGuide = false
                selectedTab = 1
            }

            AdbNavRailButton(
                label = "ADB Settings",
                icon = Icons.Default.Tune,
                selected = !showConnectGuide && selectedTab == 2,
                accent = EmeraldSuccess,
                testTag = "adb_nav_settings_tab"
            ) {
                showConnectGuide = false
                selectedTab = 2
            }

            AdbNavRailButton(
                label = "Advanced",
                icon = Icons.Default.AdminPanelSettings,
                selected = !showConnectGuide && selectedTab == 3,
                accent = AmberAccent,
                testTag = "adb_nav_advanced_tab"
            ) {
                showConnectGuide = false
                selectedTab = 3
            }

            Spacer(modifier = Modifier.weight(1f))

            AdbNavRailButton(
                label = "Back to Launcher",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                selected = false,
                accent = Color(0xFF94A3B8),
                testTag = "adb_nav_exit_btn"
            ) {
                onClose()
            }
        }

        // Main Right Content Pane
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(26.dp)
        ) {
            if (showConnectGuide) {
                AdbSetupAndConnectPane(
                    adbState = adbState,
                    debugState = debugState,
                    manualPortText = manualPortText,
                    onManualPortChange = { manualPortText = it.filter { ch -> ch.isDigit() }.take(5) },
                    onRefreshState = { debugState = RnaAdbEngine.inspectDeviceDebugState(context) },
                    onAutoConnect = {
                        scope.launch {
                            val res = RnaAdbEngine.autoConnectLocalTv(context)
                            if (res.success) {
                                Toast.makeText(context, "Wireless ADB Connected!", Toast.LENGTH_SHORT).show()
                                showConnectGuide = false
                            } else {
                                Toast.makeText(context, res.error, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onManualConnect = {
                        val port = manualPortText.toIntOrNull() ?: 5555
                        scope.launch {
                            val res = RnaAdbEngine.connect(context, "127.0.0.1", port, isLocalTv = true)
                            if (res.success) {
                                Toast.makeText(context, "Connected on port $port!", Toast.LENGTH_SHORT).show()
                                showConnectGuide = false
                            } else {
                                Toast.makeText(context, res.error, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onDisconnect = { RnaAdbEngine.disconnect() },
                    onSkipToTools = { showConnectGuide = false }
                )
            } else {
                when (selectedTab) {
                    0 -> AdbTvAppsTab(
                        adbConnected = adbState.status == AdbConnectionStatus.CONNECTED,
                        onOpenConnectGuide = { showConnectGuide = true }
                    )
                    1 -> AdbTvShellTab(
                        adbConnected = adbState.status == AdbConnectionStatus.CONNECTED,
                        onOpenConnectGuide = { showConnectGuide = true }
                    )
                    2 -> AdbTvNormalSettingsTab(
                        adbConnected = adbState.status == AdbConnectionStatus.CONNECTED,
                        onOpenConnectGuide = { showConnectGuide = true }
                    )
                    else -> AdbTvAdvancedTab(
                        adbState = adbState,
                        onOpenConnectGuide = { showConnectGuide = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdbSetupAndConnectPane(
    adbState: AdbConnectionSnapshot,
    debugState: AdbDeviceDebugState,
    manualPortText: String,
    onManualPortChange: (String) -> Unit,
    onRefreshState: () -> Unit,
    onAutoConnect: () -> Unit,
    onManualConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSkipToTools: () -> Unit
) {
    val context = LocalContext.current
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { firstFocus.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Connect Wireless Debugging",
                    color = Color.White,
                    fontFamily = DisplayFontFamily,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (debugState.supportsWirelessDebugging) {
                        "Android ${Build.VERSION.RELEASE} (API ${debugState.apiLevel}) • Wireless & USB Debugging supported"
                    } else {
                        "Android ${Build.VERSION.RELEASE} (API ${debugState.apiLevel}) • Legacy USB / Network Debugging (Port 5555)"
                    },
                    color = Color(0xFF94A3B8),
                    fontSize = 13.sp
                )
                if (!debugState.supportsWirelessDebugging) {
                    Text(
                        text = "⚠ Port 5555 is unencrypted on LAN — disable when finished.",
                        color = AmberAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            AdbActionChip(
                label = "Continue to Tools",
                icon = Icons.Default.ArrowForward,
                accent = CyanPrimary,
                testTag = "adb_skip_to_tools_btn",
                onClick = onSkipToTools
            )
        }

        // Live Status Banner
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = when (adbState.status) {
                AdbConnectionStatus.CONNECTED -> Color(0xFF064E3B).copy(alpha = 0.4f)
                AdbConnectionStatus.AWAITING_AUTHORIZATION -> Color(0xFF78350F).copy(alpha = 0.45f)
                AdbConnectionStatus.ERROR -> Color(0xFF7F1D1D).copy(alpha = 0.35f)
                else -> AdbCardBg
            },
            border = BorderStroke(
                1.dp,
                when (adbState.status) {
                    AdbConnectionStatus.CONNECTED -> EmeraldSuccess
                    AdbConnectionStatus.AWAITING_AUTHORIZATION -> AmberAccent
                    AdbConnectionStatus.ERROR -> Color(0xFFF87171)
                    else -> AdbCardBorder
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (adbState.status == AdbConnectionStatus.DISCOVERING || adbState.status == AdbConnectionStatus.AWAITING_AUTHORIZATION) {
                    CircularProgressIndicator(
                        color = AmberAccent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (adbState.status == AdbConnectionStatus.CONNECTED) Icons.Default.CheckCircle else Icons.Default.Usb,
                        contentDescription = null,
                        tint = if (adbState.status == AdbConnectionStatus.CONNECTED) EmeraldSuccess else CyanPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (adbState.status) {
                            AdbConnectionStatus.CONNECTED -> "ADB Connected (${adbState.host}:${adbState.port})"
                            AdbConnectionStatus.AWAITING_AUTHORIZATION -> "Authorize on TV Prompt Now"
                            AdbConnectionStatus.DISCOVERING -> "Scanning Local TV Debugging Port..."
                            else -> "ADB Ready to Connect"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = adbState.statusMessage,
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.5.sp
                    )
                }
                if (adbState.status == AdbConnectionStatus.CONNECTED) {
                    AdbActionChip(
                        label = "Disconnect",
                        icon = Icons.Default.LinkOff,
                        accent = Color(0xFFF87171),
                        testTag = "adb_disconnect_btn",
                        onClick = onDisconnect
                    )
                } else {
                    AdbActionChip(
                        label = "Connect Now",
                        icon = Icons.Default.Bolt,
                        accent = EmeraldSuccess,
                        testTag = "adb_connect_now_btn",
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = onAutoConnect
                    )
                }
            }
        }

        // Step 1: Developer Options
        AdbSetupStepCard(
            stepNumber = "1",
            title = "Turn on Developer Options",
            completed = debugState.developerOptionsEnabled,
            description = "Open About TV → Android TV OS Build and click OK 7 times until \"You are now a developer\" appears.",
            actionLabel = "Open About TV",
            actionIcon = Icons.Default.Info,
            testTag = "adb_step1_about_btn",
            onAction = {
                RnaAdbEngine.openAboutDeviceSettings(context)
                onRefreshState()
            }
        )

        // Step 2: USB & Wireless Debugging (API-aware!)
        AdbSetupStepCard(
            stepNumber = "2",
            title = if (debugState.supportsWirelessDebugging) {
                "Enable USB Debugging & Wireless Debugging"
            } else {
                "Enable USB Debugging (Network ADB on Android 6–10)"
            },
            completed = if (debugState.supportsWirelessDebugging) {
                debugState.usbDebuggingEnabled && debugState.wirelessDebuggingEnabled
            } else {
                debugState.usbDebuggingEnabled
            },
            description = if (debugState.supportsWirelessDebugging) {
                "Open Developer Options, turn ON USB Debugging AND Wireless Debugging. Then return here and tap Connect Now."
            } else {
                "Older Android TV detected (no Wireless Debugging menu). Turn ON USB Debugging (and Network Debugging / ADB over Wi-Fi if listed, or run `adb tcpip 5555` once)."
            },
            actionLabel = "Open Developer Options",
            actionIcon = Icons.Default.DeveloperMode,
            testTag = "adb_step2_dev_opts_btn",
            onAction = {
                RnaAdbEngine.openDeveloperOptions(context)
                onRefreshState()
            }
        )

        // Step 3: Approve TV Debugging Prompt + Optional Manual Port
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = AdbCardBg,
            border = BorderStroke(1.dp, AdbCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(CyanPrimary.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("3", color = CyanPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Approve the TV Authorization Notification",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "When you press Connect Now, Android TV shows \"Allow USB/Wireless debugging?\". Check \"Always allow\" and tap OK.",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = manualPortText,
                        onValueChange = onManualPortChange,
                        label = { Text("Custom Port (optional)") },
                        singleLine = true,
                        modifier = Modifier.width(210.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanPrimary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedLabelColor = CyanPrimary,
                            unfocusedLabelColor = Color(0xFF94A3B8)
                        )
                    )
                    AdbActionChip(
                        label = "Connect 127.0.0.1:${manualPortText.ifBlank { "5555" }}",
                        icon = Icons.Default.Lan,
                        accent = CyanPrimary,
                        testTag = "adb_manual_port_connect_btn",
                        onClick = onManualConnect
                    )
                }
            }
        }
    }
}

@Composable
private fun AdbSetupStepCard(
    stepNumber: String,
    title: String,
    completed: Boolean,
    description: String,
    actionLabel: String,
    actionIcon: ImageVector,
    testTag: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = AdbCardBg,
        border = BorderStroke(1.dp, if (completed) EmeraldSuccess.copy(alpha = 0.55f) else AdbCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (completed) EmeraldSuccess.copy(alpha = 0.22f) else CyanPrimary.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                if (completed) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
                } else {
                    Text(stepNumber, color = CyanPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(description, color = Color(0xFF94A3B8), fontSize = 12.sp, lineHeight = 16.sp)
            }
            AdbActionChip(
                label = actionLabel,
                icon = actionIcon,
                accent = if (completed) EmeraldSuccess else CyanPrimary,
                testTag = testTag,
                onClick = onAction
            )
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// TAB 1: APPS (DISABLE, ENABLE, UNINSTALL, FORCE STOP, EXTRACT & EDIT APK)
// ══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AdbTvAppsTab(
    adbConnected: Boolean,
    onOpenConnectGuide: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<TvAdbInstalledApp>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var filterMode by remember { mutableIntStateOf(0) } // 0: User, 1: System, 2: Disabled, 3: All
    var searchQuery by remember { mutableStateOf("") }
    var refreshKey by remember { mutableIntStateOf(0) }

    var selectedAppForActions by remember { mutableStateOf<TvAdbInstalledApp?>(null) }
    var apkEditorTarget by remember { mutableStateOf<ApkEditTarget?>(null) }

    LaunchedEffect(refreshKey) {
        isLoading = true
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val installed = pm.getInstalledPackages(PackageManager.MATCH_DISABLED_COMPONENTS)
            installed.mapNotNull { pkg ->
                val ai = pkg.applicationInfo ?: return@mapNotNull null
                val label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(pkg.packageName)
                val isSys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkg.longVersionCode
                else @Suppress("DEPRECATION") pkg.versionCode.toLong()
                val icon = runCatching { ai.loadIcon(pm).toBitmap(64, 64).asImageBitmap() }.getOrNull()
                TvAdbInstalledApp(
                    packageName = pkg.packageName,
                    label = label,
                    versionName = pkg.versionName.orEmpty(),
                    versionCode = vCode,
                    sourceApkPath = ai.sourceDir.orEmpty(),
                    isSystem = isSys,
                    isEnabled = ai.enabled,
                    iconBitmap = icon
                )
            }.sortedBy { it.label.lowercase() }
        }
        isLoading = false
    }

    val filteredApps = remember(apps, filterMode, searchQuery) {
        val q = searchQuery.trim().lowercase()
        apps.filter { app ->
            val matchesFilter = when (filterMode) {
                0 -> !app.isSystem && app.isEnabled
                1 -> app.isSystem && app.isEnabled
                2 -> !app.isEnabled
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Apps Manager & APK Editor",
                    color = Color.White,
                    fontFamily = DisplayFontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Click any app to disable, uninstall, or edit its Name, Logo, Package & Version into a new APK.",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.5.sp
                )
            }
            if (!adbConnected) {
                AdbActionChip(
                    label = "Connect ADB",
                    icon = Icons.Default.Link,
                    accent = AmberAccent,
                    testTag = "adb_apps_connect_banner_btn",
                    onClick = onOpenConnectGuide
                )
            }
        }

        // Filter Pills + Search Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                0 to "User (${apps.count { !it.isSystem && it.isEnabled }})",
                1 to "System (${apps.count { it.isSystem && it.isEnabled }})",
                2 to "Disabled (${apps.count { !it.isEnabled }})",
                3 to "All (${apps.size})"
            ).forEach { (id, lbl) ->
                AdbFilterPill(
                    label = lbl,
                    selected = filterMode == id,
                    testTag = "adb_apps_filter_$id",
                    onClick = { filterMode = id }
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter apps...", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier
                    .width(210.dp)
                    .height(50.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CyanPrimary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    val src = remember { MutableInteractionSource() }
                    val focused by src.collectIsFocusedAsState()
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (focused) Color(0xFF1A2842) else AdbCardBg,
                        border = BorderStroke(
                            if (focused) 2.dp else 1.dp,
                            if (focused) CyanPrimary else AdbCardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(interactionSource = src, indication = null) {
                                selectedAppForActions = app
                            }
                            .focusable(interactionSource = src)
                            .testTag("adb_app_row_${app.packageName}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (app.iconBitmap != null) {
                                Image(
                                    bitmap = app.iconBitmap,
                                    contentDescription = app.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Android,
                                    contentDescription = null,
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(44.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = app.label,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (app.isSystem) {
                                        AdbMiniBadge("SYSTEM", AmberAccent)
                                    }
                                    if (!app.isEnabled) {
                                        AdbMiniBadge("DISABLED", Color(0xFFF87171))
                                    }
                                }
                                Text(
                                    text = "${app.packageName} • v${app.versionName.ifBlank { "1.0" }} (${app.versionCode})",
                                    color = Color(0xFF94A3B8),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Manage app",
                                tint = if (focused) Color.White else Color(0xFF64748B)
                            )
                        }
                    }
                }
            }
        }
    }

    // App Action Dialog (Disable/Enable, Uninstall, Edit APK, Extract APK, Force Stop, Clear Cache)
    selectedAppForActions?.let { app ->
        val firstBtn = remember { FocusRequester() }
        LaunchedEffect(app.packageName) {
            delay(40L)
            runCatching { firstBtn.requestFocus() }
        }
        Dialog(onDismissRequest = { selectedAppForActions = null }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF0E1525),
                border = BorderStroke(1.5.dp, Color(0x4438BDF8)),
                modifier = Modifier.width(460.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (app.iconBitmap != null) {
                            Image(
                                bitmap = app.iconBitmap,
                                contentDescription = app.label,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            Text(app.packageName, color = Color(0xFF94A3B8), fontFamily = MonoFontFamily, fontSize = 11.sp)
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Edit APK (Works with or without ADB!)
                    Box(modifier = Modifier.focusRequester(firstBtn)) {
                        AdbDialogActionRow(
                            label = "Edit APK (Name, Logo, Package, Version)",
                            icon = Icons.Default.Edit,
                            accent = CyanPrimary,
                            testTag = "adb_app_action_edit_apk"
                        ) {
                            selectedAppForActions = null
                            apkEditorTarget = ApkEditTarget(
                                packageName = app.packageName,
                                appName = app.label,
                                versionName = app.versionName,
                                versionCode = app.versionCode,
                                sourceApkPath = app.sourceApkPath,
                                iconBitmap = app.iconBitmap
                            )
                        }
                    }

                    // Disable / Enable via ADB
                    AdbDialogActionRow(
                        label = if (app.isEnabled) "Disable App (ADB Freeze)" else "Enable App (ADB Unfreeze)",
                        icon = if (app.isEnabled) Icons.Default.Block else Icons.Default.CheckCircle,
                        accent = if (app.isEnabled) AmberAccent else EmeraldSuccess,
                        testTag = "adb_app_action_toggle_disable"
                    ) {
                        if (!adbConnected) {
                            Toast.makeText(context, "Connect Wireless ADB first to disable/enable apps.", Toast.LENGTH_SHORT).show()
                        } else {
                            selectedAppForActions = null
                            scope.launch {
                                val res = if (app.isEnabled) {
                                    RnaAdbEngine.disablePackage(app.packageName)
                                } else {
                                    RnaAdbEngine.enablePackage(app.packageName)
                                }
                                Toast.makeText(
                                    context,
                                    if (res.success) "${if (app.isEnabled) "Disabled" else "Enabled"} ${app.label}" else res.error,
                                    Toast.LENGTH_LONG
                                ).show()
                                refreshKey++
                            }
                        }
                    }

                    // Uninstall via ADB
                    AdbDialogActionRow(
                        label = if (app.isSystem) "Uninstall System App for User 0 (ADB)" else "Uninstall App (ADB)",
                        icon = Icons.Default.DeleteForever,
                        accent = Color(0xFFF87171),
                        testTag = "adb_app_action_uninstall"
                    ) {
                        if (!adbConnected) {
                            Toast.makeText(context, "Connect Wireless ADB first to uninstall via ADB.", Toast.LENGTH_SHORT).show()
                        } else {
                            selectedAppForActions = null
                            scope.launch {
                                val res = RnaAdbEngine.uninstallPackage(app.packageName, app.isSystem)
                                Toast.makeText(
                                    context,
                                    if (res.success) "Uninstalled ${app.label}" else res.error,
                                    Toast.LENGTH_LONG
                                ).show()
                                refreshKey++
                            }
                        }
                    }

                    // Force Stop via ADB
                    AdbDialogActionRow(
                        label = "Force Stop Process (ADB)",
                        icon = Icons.Default.StopCircle,
                        accent = Color(0xFF94A3B8),
                        testTag = "adb_app_action_force_stop"
                    ) {
                        if (!adbConnected) {
                            Toast.makeText(context, "Connect ADB first.", Toast.LENGTH_SHORT).show()
                        } else {
                            selectedAppForActions = null
                            scope.launch {
                                RnaAdbEngine.forceStopPackage(app.packageName)
                                Toast.makeText(context, "Force stopped ${app.label}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }

                    // Extract APK to Downloads
                    AdbDialogActionRow(
                        label = "Extract Raw APK to Downloads",
                        icon = Icons.Default.Download,
                        accent = VioletSecondary,
                        testTag = "adb_app_action_extract_apk"
                    ) {
                        selectedAppForActions = null
                        scope.launch(Dispatchers.IO) {
                            runCatching {
                                val srcFile = File(app.sourceApkPath)
                                val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                                    ?: File(context.filesDir, "extracted_apks").apply { mkdirs() }
                                dlDir.mkdirs()
                                val safe = app.label.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
                                val out = File(dlDir, "${safe}_v${app.versionName}.apk")
                                srcFile.copyTo(out, overwrite = true)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "Extracted to Downloads/${out.name}", Toast.LENGTH_LONG).show()
                                }
                            }.onFailure { err ->
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "Extract failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }

                    AdbDialogActionRow(
                        label = "Close",
                        icon = Icons.Default.Close,
                        accent = Color(0xFF475569),
                        testTag = "adb_app_action_close"
                    ) { selectedAppForActions = null }
                }
            }
        }
    }

    // Shared APK Editor Dialog
    apkEditorTarget?.let { target ->
        RnaApkEditorDialog(
            target = target,
            onDismiss = { apkEditorTarget = null }
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// TAB 2: ADB SHELL & BASH TERMINAL + DEDICATED COMPACT ADB AI ASSISTANT
// ══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AdbTvShellTab(
    adbConnected: Boolean,
    onOpenConnectGuide: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var commandText by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var logs by remember {
        mutableStateOf(
            listOf(
                ShellLogEntry(
                    id = 1L,
                    command = "ADB Shell Ready",
                    output = "Run any ADB shell or bash command, or switch to AI Agent to chat and automate scripts."
                )
            )
        )
    }

    var shellSubMode by remember { mutableIntStateOf(0) } // 0: AI Agent Chat, 1: Raw Shell
    var agentMessages by remember {
        mutableStateOf(
            RnaAdbAgentChatStore.loadMessages(context).ifEmpty {
                listOf(
                    AdbAgentMessage(
                        role = AdbAgentRole.ASSISTANT,
                        text = "Describe what you want to do on your TV. I can run commands, write and modify scripts, inspect outputs, and remember your setup automatically."
                    )
                )
            }
        )
    }
    var agentInput by remember { mutableStateOf("") }
    var isAgentWorking by remember { mutableStateOf(false) }
    var agentStatusText by remember { mutableStateOf("") }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var pendingAiShellCmd by remember { mutableStateOf<Pair<String, CompletableDeferred<Boolean>>?>(null) }

    val memoryRevision by RnaAdbAiMemoryStore.revision.collectAsState()
    val savedMemories = remember(memoryRevision) { RnaAdbAiMemoryStore.getMemories(context) }
    val autoMemoryEnabled = remember(memoryRevision) { RnaAdbAiMemoryStore.isAutoMemoryEnabled(context) }

    val agentListState = rememberLazyListState()
    val shellListState = rememberLazyListState()

    LaunchedEffect(agentMessages.size) {
        if (agentMessages.isNotEmpty()) {
            runCatching { agentListState.animateScrollToItem(agentMessages.lastIndex) }
        }
    }

    suspend fun runShellRaw(cmd: String): AdbCommandResult {
        return if (adbConnected) {
            RnaAdbEngine.executeShell(cmd)
        } else {
            AdbCommandResult(false, "", "Connect Wireless ADB before running shell commands.")
        }
    }

    fun executeCommand(rawCmd: String, fromAi: Boolean = false) {
        val clean = rawCmd.trim()
        if (clean.isEmpty()) return
        isRunning = true
        scope.launch {
            val res = runShellRaw(clean)
            logs = listOf(
                ShellLogEntry(
                    id = System.nanoTime(),
                    command = clean,
                    output = if (res.success) res.output.ifBlank { "(OK)" } else res.error.ifBlank { res.output },
                    isAiGenerated = fromAi,
                    isError = !res.success
                )
            ) + logs.take(40)
            isRunning = false
        }
    }

    fun sendAgentMessage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty() || isAgentWorking) return
        agentInput = ""
        isAgentWorking = true
        agentStatusText = "Thinking..."
        scope.launch {
            RnaAdbAiAssistant.runAgentTurn(
                context = context,
                existingHistory = agentMessages,
                userPrompt = clean,
                shellExecutor = { cmd ->
                    if (!adbConnected) {
                        AdbCommandResult(false, "", "Connect Wireless ADB before running shell commands.")
                    } else {
                        val decision = CompletableDeferred<Boolean>()
                        pendingAiShellCmd = cmd to decision
                        val approved = decision.await()
                        if (approved) {
                            runShellRaw(cmd)
                        } else {
                            AdbCommandResult(false, "", "Command cancelled on TV.")
                        }
                    }
                },
                onMessageAppended = { appended ->
                    val updated = agentMessages + appended
                    agentMessages = updated
                    RnaAdbAgentChatStore.saveMessages(context, updated)
                },
                onStatusChanged = { st ->
                    agentStatusText = st
                }
            )
            isAgentWorking = false
            agentStatusText = ""
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (shellSubMode == 0) "ADB AI Agent" else "ADB Shell Terminal",
                color = Color.White,
                fontFamily = DisplayFontFamily,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdbFilterPill(
                    label = "AI Agent Chat",
                    selected = shellSubMode == 0,
                    testTag = "adb_mode_ai_agent_btn",
                    onClick = { shellSubMode = 0 }
                )
                AdbFilterPill(
                    label = "Raw Shell",
                    selected = shellSubMode == 1,
                    testTag = "adb_mode_raw_shell_btn",
                    onClick = { shellSubMode = 1 }
                )
                if (!adbConnected) {
                    AdbActionChip(
                        label = "Connect ADB",
                        icon = Icons.Default.Link,
                        accent = AmberAccent,
                        testTag = "adb_shell_connect_btn",
                        onClick = onOpenConnectGuide
                    )
                }
                if (shellSubMode == 0) {
                    AdbActionChip(
                        label = if (savedMemories.isNotEmpty()) "Memory (${savedMemories.size})" else "Memory",
                        icon = Icons.Default.Psychology,
                        accent = if (autoMemoryEnabled) VioletSecondary else Color(0xFF64748B),
                        testTag = "adb_agent_memory_btn",
                        onClick = { showMemoryDialog = true }
                    )
                    AdbActionChip(
                        label = "New Chat",
                        icon = Icons.Default.Refresh,
                        accent = Color(0xFF64748B),
                        testTag = "adb_agent_new_chat_btn",
                        onClick = {
                            if (!isAgentWorking) {
                                agentMessages = listOf(
                                    AdbAgentMessage(
                                        role = AdbAgentRole.ASSISTANT,
                                        text = "New ADB Agent session ready. Tell me what to inspect, script, or change."
                                    )
                                )
                            }
                        }
                    )
                }
            }
        }

        if (shellSubMode == 0) {
            // Conversational Agentic ADB AI Mode
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(RnaAdbAiAssistant.agentStarterPrompts, key = { it }) { starter ->
                    AdbFilterPill(
                        label = starter,
                        selected = false,
                        testTag = "adb_agent_starter_${starter.hashCode()}",
                        onClick = { sendAgentMessage(starter) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF04070E),
                border = BorderStroke(1.dp, VioletSecondary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = agentListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 72.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(agentMessages, key = { it.id }) { msg ->
                            when (msg.role) {
                                AdbAgentRole.USER -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = CyanPrimary.copy(alpha = 0.22f),
                                            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.55f)),
                                            modifier = Modifier.widthIn(max = 560.dp)
                                        ) {
                                            Text(
                                                text = msg.text,
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                            )
                                        }
                                    }
                                }
                                AdbAgentRole.TOOL_EXEC -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF0B1222),
                                        border = BorderStroke(1.dp, if (msg.isError) Color(0xFFF87171).copy(alpha = 0.5f) else EmeraldSuccess.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (msg.text.isNotBlank()) {
                                                RnaMarkdownInlineText(
                                                    markdown = msg.text,
                                                    color = Color(0xFFCBD5E1),
                                                    boldColor = Color.White,
                                                    accentColor = CyanPrimary,
                                                    fontSize = 11.5.sp,
                                                    lineHeight = 16.sp
                                                )
                                            }
                                            Text(
                                                text = "$ ${msg.command}",
                                                color = CyanPrimary,
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                            Text(
                                                text = msg.commandOutput,
                                                color = if (msg.isError) Color(0xFFF87171) else Color(0xFF86EFAC),
                                                fontFamily = MonoFontFamily,
                                                fontSize = 11.5.sp,
                                                lineHeight = 16.sp
                                            )
                                        }
                                    }
                                }
                                AdbAgentRole.ASSISTANT -> {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = AdbCardBg,
                                        border = BorderStroke(1.dp, if (msg.isError) Color(0xFFF87171).copy(alpha = 0.5f) else VioletSecondary.copy(alpha = 0.4f)),
                                        modifier = Modifier.widthIn(max = 640.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            RnaMarkdownBlockView(
                                                markdown = msg.text,
                                                textColor = if (msg.isError) Color(0xFFF87171) else Color(0xFFE2E8F0),
                                                headingColor = if (msg.isError) Color(0xFFFCA5A5) else Color.White,
                                                accentColor = CyanPrimary,
                                                fontSize = 13.5.sp,
                                                lineHeight = 19.5.sp,
                                                blockSpacing = 6.dp
                                            )
                                            if (msg.modelUsed.isNotBlank()) {
                                                Text(
                                                    text = msg.modelUsed,
                                                    color = Color(0xFF64748B),
                                                    fontFamily = MonoFontFamily,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isAgentWorking && agentStatusText.isNotBlank()) {
                            item(key = "agent_working_status") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = VioletSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = agentStatusText,
                                        color = VioletSecondary,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }

                    TvRightSideScrollArrows(
                        listState = agentListState,
                        accentColor = VioletSecondary,
                        upTestTag = "adb_agent_scroll_up_btn",
                        downTestTag = "adb_agent_scroll_down_btn",
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                    )
                }
            }

            // Conversational Chat Input Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = agentInput,
                    onValueChange = { agentInput = it },
                    placeholder = { Text("Tell ADB Agent what to script, inspect, or modify...", fontSize = 12.5.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("adb_agent_chat_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VioletSecondary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                AdbActionChip(
                    label = if (isAgentWorking) "Working..." else "Send",
                    icon = Icons.Default.AutoAwesome,
                    accent = VioletSecondary,
                    testTag = "adb_agent_send_btn",
                    onClick = { sendAgentMessage(agentInput) }
                )
            }
        } else {
            // Raw Shell Terminal Mode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    placeholder = { Text("Enter ADB / bash command (e.g. wm density 320, pm list packages -3)...", fontSize = 12.5.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("adb_shell_command_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                AdbActionChip(
                    label = if (isRunning) "Running..." else "Run",
                    icon = Icons.Default.PlayArrow,
                    accent = CyanPrimary,
                    testTag = "adb_shell_run_btn",
                    onClick = {
                        val cmd = commandText
                        commandText = ""
                        executeCommand(cmd)
                    }
                )
                AdbActionChip(
                    label = "Clear",
                    icon = Icons.Default.ClearAll,
                    accent = Color(0xFF64748B),
                    testTag = "adb_shell_clear_btn",
                    onClick = { logs = emptyList() }
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(RnaAdbAiAssistant.quickPresets, key = { it.title }) { preset ->
                    AdbFilterPill(
                        label = preset.title,
                        selected = false,
                        testTag = "adb_preset_${preset.title.lowercase().replace(" ", "_")}",
                        onClick = { executeCommand(preset.command) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF04070E),
                border = BorderStroke(1.dp, Color(0x3338BDF8)),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = shellListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 72.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(logs, key = { it.id }) { entry ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (entry.isAiGenerated) "AI $" else "$",
                                        color = if (entry.isAiGenerated) VioletSecondary else CyanPrimary,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = entry.command,
                                        color = Color.White,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                                val hasMarkdown = remember(entry.output, entry.isAiGenerated) {
                                    entry.isAiGenerated ||
                                        entry.output.contains("**") ||
                                        entry.output.contains("```") ||
                                        entry.output.contains("\n# ") ||
                                        entry.output.startsWith("# ") ||
                                        entry.output.contains("\n## ") ||
                                        entry.output.startsWith("## ") ||
                                        entry.output.contains("`")
                                }
                                if (hasMarkdown) {
                                    RnaMarkdownBlockView(
                                        markdown = entry.output,
                                        textColor = if (entry.isError) Color(0xFFF87171) else Color(0xFF86EFAC),
                                        headingColor = if (entry.isError) Color(0xFFFCA5A5) else Color.White,
                                        accentColor = CyanPrimary,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                        blockSpacing = 5.dp
                                    )
                                } else {
                                    Text(
                                        text = entry.output,
                                        color = if (entry.isError) Color(0xFFF87171) else Color(0xFF86EFAC),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                            }
                        }
                    }

                    TvRightSideScrollArrows(
                        listState = shellListState,
                        accentColor = CyanPrimary,
                        upTestTag = "adb_shell_scroll_up_btn",
                        downTestTag = "adb_shell_scroll_down_btn",
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                    )
                }
            }
        }
    }

    if (showMemoryDialog) {
        AdbAiMemoryManagerDialog(
            onDismiss = { showMemoryDialog = false }
        )
    }

    pendingAiShellCmd?.let { (cmd, decision) ->
        AdbAiConfirmCommandDialog(
            command = cmd,
            onDecision = { approved ->
                pendingAiShellCmd = null
                decision.complete(approved)
            }
        )
    }
}

@Composable
private fun AdbAiConfirmCommandDialog(
    command: String,
    onDecision: (Boolean) -> Unit
) {
    val denyFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { denyFocus.requestFocus() }
    }
    Dialog(
        onDismissRequest = { onDecision(false) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            dialogView.filterTouchesWhenObscured = true
            onDispose { }
        }
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0E1526),
            border = BorderStroke(1.5.dp, AmberAccent.copy(alpha = 0.7f)),
            modifier = Modifier
                .widthIn(min = 420.dp, max = 640.dp)
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = AmberAccent,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "Confirm AI ADB Command",
                        color = Color.White,
                        fontFamily = DisplayFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF070A12),
                    border = BorderStroke(1.dp, AdbCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = command,
                        color = CyanPrimary,
                        fontFamily = MonoFontFamily,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                ) {
                    AdbActionChip(
                        label = "Deny",
                        icon = Icons.Default.Close,
                        accent = Color(0xFFEF4444),
                        testTag = "adb_ai_confirm_deny_btn",
                        onClick = { onDecision(false) },
                        modifier = Modifier.focusRequester(denyFocus)
                    )
                    AdbActionChip(
                        label = "Allow & Run",
                        icon = Icons.Default.PlayArrow,
                        accent = EmeraldSuccess,
                        testTag = "adb_ai_confirm_allow_btn",
                        onClick = { onDecision(true) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdbAiMemoryManagerDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val memoryRevision by RnaAdbAiMemoryStore.revision.collectAsState()
    val autoEnabled = remember(memoryRevision) { RnaAdbAiMemoryStore.isAutoMemoryEnabled(context) }
    val memories = remember(memoryRevision) { RnaAdbAiMemoryStore.getMemories(context) }
    val listState = rememberLazyListState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0E1526),
            border = BorderStroke(1.5.dp, VioletSecondary.copy(alpha = 0.55f)),
            modifier = Modifier
                .widthIn(min = 520.dp, max = 660.dp)
                .heightIn(max = 540.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            imageVector = Icons.Default.Psychology,
                            contentDescription = null,
                            tint = VioletSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "ADB AI Memory",
                            color = Color.White,
                            fontFamily = DisplayFontFamily,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    AdbActionChip(
                        label = "Close",
                        icon = Icons.Default.Close,
                        accent = Color(0xFF64748B),
                        testTag = "adb_memory_dialog_close_btn",
                        onClick = onDismiss
                    )
                }

                AdbAdvancedToggleRow(
                    title = "Automatic AI Memory",
                    description = "Automatically saves scripts, device setup, and preferences across sessions",
                    icon = Icons.Default.AutoAwesome,
                    checked = autoEnabled,
                    accent = VioletSecondary,
                    testTag = "adb_memory_dialog_auto_toggle",
                    onToggle = { next ->
                        RnaAdbAiMemoryStore.setAutoMemoryEnabled(context, next)
                    }
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF070B14),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (memories.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No saved memories yet",
                                color = Color(0xFF64748B),
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 66.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(memories, key = { it.id }) { item ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = AdbCardBg,
                                        border = BorderStroke(1.dp, AdbCardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            AdbMiniBadge(item.category, VioletSecondary)
                                            Text(
                                                text = item.text,
                                                color = Color(0xFFE2E8F0),
                                                fontSize = 12.5.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            AdbActionChip(
                                                label = "Delete",
                                                icon = Icons.Default.Delete,
                                                accent = Color(0xFFF87171),
                                                testTag = "adb_memory_delete_${item.id.take(8)}",
                                                onClick = { RnaAdbAiMemoryStore.removeMemory(context, item.id) }
                                            )
                                        }
                                    }
                                }
                            }
                            TvRightSideScrollArrows(
                                listState = listState,
                                accentColor = VioletSecondary,
                                upTestTag = "adb_memory_scroll_up_btn",
                                downTestTag = "adb_memory_scroll_down_btn",
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 8.dp)
                            )
                        }
                    }
                }

                if (memories.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        AdbActionChip(
                            label = "Clear All (${memories.size})",
                            icon = Icons.Default.DeleteSweep,
                            accent = Color(0xFFF87171),
                            testTag = "adb_memory_clear_all_btn",
                            onClick = {
                                RnaAdbAiMemoryStore.clearAll(context)
                                Toast.makeText(context, "ADB AI memory cleared", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// TAB 3: NORMAL ADB SETTINGS (DEFAULT HOME, ANIMATIONS, DPI, SCREENSHOT, POWER)
// ══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AdbTvNormalSettingsTab(
    adbConnected: Boolean,
    onOpenConnectGuide: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun requireAdbAndRun(label: String, block: suspend () -> AdbCommandResult) {
        if (!adbConnected) {
            Toast.makeText(context, "Connect Wireless ADB first to use $label.", Toast.LENGTH_SHORT).show()
            onOpenConnectGuide()
            return
        }
        scope.launch {
            val res = block()
            Toast.makeText(
                context,
                if (res.success) "$label applied!" else res.error.ifBlank { "$label failed" },
                Toast.LENGTH_LONG
            ).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "ADB System Controls",
            color = Color.White,
            fontFamily = DisplayFontFamily,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold
        )

        // Automatic ADB AI Memory (menu options)
        val memoryRevision by RnaAdbAiMemoryStore.revision.collectAsState()
        val autoAiMemory = remember(memoryRevision) { RnaAdbAiMemoryStore.isAutoMemoryEnabled(context) }
        val savedAiMemories = remember(memoryRevision) { RnaAdbAiMemoryStore.getMemories(context) }
        var showMemoryManager by remember { mutableStateOf(false) }

        AdbSettingSectionCard(
            title = "ADB AI Memory",
            description = if (savedAiMemories.isEmpty()) "Automatically remembers scripts, device settings, and preferences." else "${savedAiMemories.size} saved items in memory",
            icon = Icons.Default.Psychology,
            accent = VioletSecondary
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdbAdvancedToggleRow(
                    title = "Auto-Save AI Memory",
                    description = "AI remembers scripts & device tweaks automatically",
                    icon = Icons.Default.AutoAwesome,
                    checked = autoAiMemory,
                    accent = VioletSecondary,
                    testTag = "adb_ai_auto_memory_toggle",
                    onToggle = { next ->
                        RnaAdbAiMemoryStore.setAutoMemoryEnabled(context, next)
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdbActionChip(
                        label = "View Memory (${savedAiMemories.size})",
                        icon = Icons.Default.List,
                        accent = VioletSecondary,
                        testTag = "adb_settings_view_memory_btn",
                        onClick = { showMemoryManager = true }
                    )
                    if (savedAiMemories.isNotEmpty()) {
                        AdbActionChip(
                            label = "Clear Memory",
                            icon = Icons.Default.DeleteSweep,
                            accent = Color(0xFFF87171),
                            testTag = "adb_settings_clear_memory_btn",
                            onClick = {
                                RnaAdbAiMemoryStore.clearAll(context)
                                Toast.makeText(context, "ADB AI memory cleared", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }
        }
        if (showMemoryManager) {
            AdbAiMemoryManagerDialog(onDismiss = { showMemoryManager = false })
        }

        // Default System Home App Card (with optional Force Replace Stock Launcher)
        var forceReplaceLauncher by remember { mutableStateOf(RnaAdbEngine.isForceReplaceLauncherEnabled(context)) }
        var isApplyingForceLauncher by remember { mutableStateOf(false) }
        var pluginInstalledVersion by remember { mutableStateOf(RnaUpdateManager.getInstalledPluginVersion(context)) }
        var showPluginMissingDialog by remember { mutableStateOf(false) }
        var showStockActionDialog by remember { mutableStateOf(false) }
        var isInstallingPlugin by remember { mutableStateOf(false) }
        var pluginInstallStatus by remember { mutableStateOf("") }
        var showPluginDownloadDialog by remember { mutableStateOf(false) }
        var pluginDownloadState by remember { mutableStateOf<ApkDownloadStatus>(ApkDownloadStatus.Idle) }

        LaunchedEffect(showPluginMissingDialog, showStockActionDialog, isInstallingPlugin, showPluginDownloadDialog) {
            pluginInstalledVersion = RnaUpdateManager.getInstalledPluginVersion(context)
        }

        fun triggerInstallPlugin() {
            if (isInstallingPlugin) {
                showPluginDownloadDialog = true
                return
            }
            isInstallingPlugin = true
            showPluginDownloadDialog = true
            pluginInstallStatus = "Preparing download..."
            pluginDownloadState = ApkDownloadStatus.Downloading(0f, 0f, 0f, 0.02f)
            scope.launch {
                RnaUpdateManager.downloadAndInstallPluginApk(
                    context = context,
                    onStatus = { status -> pluginInstallStatus = status },
                    onProgress = { progress -> pluginDownloadState = progress }
                )
                isInstallingPlugin = false
                pluginInstalledVersion = RnaUpdateManager.getInstalledPluginVersion(context)
            }
        }

        RnaPluginDownloadProgressDialog(
            visible = showPluginDownloadDialog,
            assetTitle = "RNA Plugin",
            status = pluginDownloadState,
            statusText = pluginInstallStatus,
            onRetry = { triggerInstallPlugin() },
            onDismiss = { showPluginDownloadDialog = false },
            onInstallNow = { file -> promptInstallApkFile(context, file) }
        )

        AdbSettingSectionCard(
            title = "System Default Home App",
            description = if (pluginInstalledVersion != null) {
                "RNA Plugin v$pluginInstalledVersion installed"
            } else {
                "RNA Plugin not installed"
            },
            icon = Icons.Default.Home,
            accent = CyanPrimary
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdbAdvancedToggleRow(
                    title = "Force Replace Stock Launcher (ADB)",
                    description = "Disables stock Android TV launcher",
                    icon = Icons.Default.Android,
                    checked = forceReplaceLauncher,
                    accent = EmeraldSuccess,
                    testTag = "adb_force_replace_launcher_toggle",
                    onToggle = { next ->
                        if (isApplyingForceLauncher) return@AdbAdvancedToggleRow
                        if (next && !RnaAdbEngine.isRnaPluginInstalled(context)) {
                            showPluginMissingDialog = true
                            return@AdbAdvancedToggleRow
                        }
                        if (!adbConnected) {
                            Toast.makeText(context, "Connect ADB first", Toast.LENGTH_SHORT).show()
                            onOpenConnectGuide()
                            return@AdbAdvancedToggleRow
                        }
                        isApplyingForceLauncher = true
                        scope.launch {
                            val res = if (next) {
                                RnaAdbEngine.disableStockLaunchersViaAdb(context)
                            } else {
                                RnaAdbEngine.restoreStockTvHome(context)
                            }
                            isApplyingForceLauncher = false
                            if (res.success) {
                                forceReplaceLauncher = next
                                Toast.makeText(
                                    context,
                                    if (next) "Stock launcher disabled" else "Stock launcher restored",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                Toast.makeText(context, res.error.ifBlank { "Failed to update stock launcher" }, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdbActionChip(
                        label = "Set Plugin as Default Launcher",
                        icon = Icons.Default.CheckCircle,
                        accent = EmeraldSuccess,
                        testTag = "adb_set_default_home_btn"
                    ) {
                        if (!RnaAdbEngine.isRnaPluginInstalled(context)) {
                            showPluginMissingDialog = true
                        } else {
                            requireAdbAndRun("Plugin Default Home") {
                                RnaAdbEngine.setPluginAsDefaultHome(context)
                            }
                        }
                    }
                    if (pluginInstalledVersion == null) {
                        AdbActionChip(
                            label = if (isInstallingPlugin) pluginInstallStatus.ifBlank { "Downloading..." } else "Install RNA Plugin",
                            icon = Icons.Default.CloudDownload,
                            accent = CyanPrimary,
                            testTag = "adb_install_plugin_btn"
                        ) {
                            triggerInstallPlugin()
                        }
                    }
                    AdbActionChip(
                        label = "Restore Stock Home",
                        icon = Icons.Default.Restore,
                        accent = Color(0xFF64748B),
                        testTag = "adb_restore_stock_home_btn"
                    ) {
                        requireAdbAndRun("Restore Stock Home") {
                            RnaAdbEngine.restoreStockTvHome(context).also { r ->
                                if (r.success) forceReplaceLauncher = false
                            }
                        }
                    }
                }
            }
        }

        if (showPluginMissingDialog) {
            AlertDialog(
                onDismissRequest = { showPluginMissingDialog = false },
                containerColor = AdbCardBg,
                titleContentColor = Color.White,
                textContentColor = Color(0xFFCBD5E1),
                title = { Text("Install RNA Plugin First", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Removing or disabling the stock launcher without RNA Plugin can trap your TV in a boot loop if RNA TV crashes."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showPluginMissingDialog = false
                            triggerInstallPlugin()
                        },
                        modifier = Modifier.testTag("adb_dialog_install_plugin_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = Color(0xFF07111C))
                    ) {
                        Text("Install RNA Plugin", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showPluginMissingDialog = false },
                        modifier = Modifier.testTag("adb_dialog_cancel_plugin_btn")
                    ) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                }
            )
        }

        if (showStockActionDialog) {
            AlertDialog(
                onDismissRequest = { showStockActionDialog = false },
                containerColor = AdbCardBg,
                titleContentColor = Color.White,
                textContentColor = Color(0xFFCBD5E1),
                title = { Text("Stock Launcher Action", fontWeight = FontWeight.Bold) },
                text = {
                    Text("Choose whether to disable or uninstall the stock launcher for user 0.")
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                showStockActionDialog = false
                                requireAdbAndRun("Disable Stock Launcher") {
                                    RnaAdbEngine.disableStockLaunchersViaAdb(context).also { r ->
                                        if (r.success) forceReplaceLauncher = true
                                    }
                                }
                            },
                            modifier = Modifier.testTag("adb_dialog_disable_stock_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = Color(0xFF10131C))
                        ) {
                            Text("Disable Stock Launcher", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                showStockActionDialog = false
                                requireAdbAndRun("Uninstall Stock Launcher") {
                                    RnaAdbEngine.uninstallStockLaunchersViaAdb(context).also { r ->
                                        if (r.success) forceReplaceLauncher = true
                                    }
                                }
                            },
                            modifier = Modifier.testTag("adb_dialog_uninstall_stock_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White)
                        ) {
                            Text("Uninstall Stock Launcher", fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showStockActionDialog = false },
                        modifier = Modifier.testTag("adb_dialog_cancel_stock_btn")
                    ) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                }
            )
        }

        // Real ADB RAM & Closed-App Killer (synced with Control Panel)
        var autoKillClosedApps by remember { mutableStateOf(TvResourceOptimizer.isAutoKillBackgroundEnabled(context)) }
        var isKillingApps by remember { mutableStateOf(false) }
        AdbSettingSectionCard(
            title = "RAM & Closed-App Killer (ADB)",
            description = "Keeps only RNA. TV (or RNA. TV + your active app) running and kills closed apps & stock launcher.",
            icon = Icons.Default.Memory,
            accent = EmeraldSuccess
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdbAdvancedToggleRow(
                    title = "Auto-Kill Closed Apps (ADB)",
                    description = "Synced with Control Panel",
                    icon = Icons.Default.CleaningServices,
                    checked = autoKillClosedApps,
                    accent = EmeraldSuccess,
                    testTag = "adb_auto_kill_closed_apps_toggle",
                    onToggle = { next ->
                        autoKillClosedApps = next
                        TvResourceOptimizer.setAutoKillBackgroundEnabled(context, next)
                        if (next && adbConnected) {
                            scope.launch {
                                val report = TvResourceOptimizer.killUnusedAppsViaAdb(context, activeForegroundPackage = null, trimCaches = false)
                                if (report.adbConnected) {
                                    Toast.makeText(context, "Stopped ${report.killedPackageCount} apps • ${report.availableRamMb} MB free", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdbActionChip(
                        label = if (isKillingApps) "Stopping Apps..." else "Kill Unused Apps Now",
                        icon = Icons.Default.Memory,
                        accent = EmeraldSuccess,
                        testTag = "adb_kill_unused_apps_now_btn"
                    ) {
                        if (!adbConnected) {
                            Toast.makeText(context, "Connect ADB first", Toast.LENGTH_SHORT).show()
                            onOpenConnectGuide()
                            return@AdbActionChip
                        }
                        if (!isKillingApps) {
                            isKillingApps = true
                            scope.launch {
                                val report = TvResourceOptimizer.killUnusedAppsViaAdb(
                                    context = context,
                                    activeForegroundPackage = null,
                                    trimCaches = true
                                )
                                isKillingApps = false
                                val stockTxt = if (report.stockLauncherKilled) " + stock launcher" else ""
                                Toast.makeText(
                                    context,
                                    if (report.adbConnected) "Stopped ${report.killedPackageCount} apps$stockTxt • ${report.availableRamMb} MB free"
                                    else report.error.ifBlank { "ADB cleanup failed" },
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                    AdbActionChip(
                        label = "Kill Stock Launcher",
                        icon = Icons.Default.StopCircle,
                        accent = AmberAccent,
                        testTag = "adb_kill_stock_launcher_btn"
                    ) {
                        if (!RnaAdbEngine.isRnaPluginInstalled(context)) {
                            showPluginMissingDialog = true
                        } else {
                            showStockActionDialog = true
                        }
                    }
                }
            }
        }

        // System Animation Speeds
        AdbSettingSectionCard(
            title = "System Animation Speed",
            description = "Speed up or disable Android TV window & transition animations globally via ADB.",
            icon = Icons.Default.Speed,
            accent = VioletSecondary
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(0f to "Off (Instant)", 0.5f to "0.5x Fast", 1f to "1.0x Normal").forEach { (scale, lbl) ->
                    AdbActionChip(
                        label = lbl,
                        icon = Icons.Default.Bolt,
                        accent = VioletSecondary,
                        testTag = "adb_anim_scale_$scale"
                    ) {
                        requireAdbAndRun("Animation Scale $lbl") { RnaAdbEngine.setAnimationScales(scale) }
                    }
                }
            }
        }

        // Display Density (DPI)
        AdbSettingSectionCard(
            title = "TV Display Density (DPI)",
            description = "Adjust UI scaling across all Android TV apps or reset back to factory default DPI.",
            icon = Icons.Default.AspectRatio,
            accent = AmberAccent
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("240" to "240 Compact", "320" to "320 Standard", "360" to "360 Large").forEach { (dpi, lbl) ->
                    AdbActionChip(
                        label = lbl,
                        icon = Icons.Default.Tv,
                        accent = AmberAccent,
                        testTag = "adb_dpi_$dpi"
                    ) {
                        requireAdbAndRun("DPI $dpi") { RnaAdbEngine.executeShell("wm density $dpi") }
                    }
                }
                AdbActionChip(
                    label = "Reset DPI",
                    icon = Icons.Default.RestartAlt,
                    accent = Color(0xFF64748B),
                    testTag = "adb_dpi_reset"
                ) {
                    requireAdbAndRun("Reset DPI") { RnaAdbEngine.executeShell("wm density reset") }
                }
            }
        }

        // Utilities & Power
        AdbSettingSectionCard(
            title = "TV Utilities & Power",
            description = "Capture lossless screenshots to Downloads, keep screen awake, or reboot your TV via ADB.",
            icon = Icons.Default.PowerSettingsNew,
            accent = EmeraldSuccess
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdbActionChip(
                    label = "Take TV Screenshot",
                    icon = Icons.Default.Screenshot,
                    accent = EmeraldSuccess,
                    testTag = "adb_take_screenshot_btn"
                ) {
                    if (!adbConnected) {
                        Toast.makeText(context, "Connect Wireless ADB first.", Toast.LENGTH_SHORT).show()
                        onOpenConnectGuide()
                    } else {
                        scope.launch {
                            val png = RnaAdbEngine.captureScreenshotPng()
                            if (png != null) {
                                val outDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                                    ?: File(context.filesDir, "screenshots")
                                outDir.mkdirs()
                                val outFile = File(outDir, "RNA_TV_${System.currentTimeMillis()}.png")
                                withContext(Dispatchers.IO) { outFile.writeBytes(png) }
                                Toast.makeText(context, "Saved screenshot: Pictures/${outFile.name}", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "Screenshot failed.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                AdbActionChip(
                    label = "Trim All Caches",
                    icon = Icons.Default.CleaningServices,
                    accent = CyanPrimary,
                    testTag = "adb_trim_caches_btn"
                ) {
                    requireAdbAndRun("Trim Caches") { RnaAdbEngine.executeShell("pm trim-caches 999999999999") }
                }
                AdbActionChip(
                    label = "Reboot TV",
                    icon = Icons.Default.RestartAlt,
                    accent = Color(0xFFF87171),
                    testTag = "adb_reboot_tv_btn"
                ) {
                    requireAdbAndRun("Reboot TV") { RnaAdbEngine.executeShell("reboot") }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// TAB 4: ADVANCED ADB (ADB REMOTE, ADB KEYBOARD IME, MOBILE BRIDGE, RSA KEYS)
// ══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AdbTvAdvancedTab(
    adbState: AdbConnectionSnapshot,
    onOpenConnectGuide: () -> Unit
) {
    val context = LocalContext.current
    var adbRemoteEnabled by remember { mutableStateOf(RnaAdbEngine.isAdbRemoteInputEnabled(context)) }
    var adbKeyboardEnabled by remember { mutableStateOf(RnaAdbEngine.isAdbKeyboardImeEnabled(context)) }
    var mobileBridgeAllowed by remember { mutableStateOf(RnaAdbEngine.isMobileBridgeAllowed(context)) }
    var rsaFingerprint by remember { mutableStateOf(RnaAdbEngine.getRsaFingerprint(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Advanced ADB Integration",
            color = Color.White,
            fontFamily = DisplayFontFamily,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold
        )

        AdbAdvancedToggleRow(
            title = "Use ADB for TV Remote Input",
            description = "Route mobile remote D-Pad, OK, Back, Home & media commands through native ADB `input keyevent` instead of Accessibility Service.",
            icon = Icons.Default.SettingsRemote,
            checked = adbRemoteEnabled,
            accent = CyanPrimary,
            testTag = "adb_adv_remote_toggle",
            onToggle = { next ->
                adbRemoteEnabled = next
                RnaAdbEngine.setAdbRemoteInputEnabled(context, next)
                Toast.makeText(
                    context,
                    if (next) "ADB Remote Input enabled (active while ADB is connected)" else "Switched back to standard Remote Input",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )

        AdbAdvancedToggleRow(
            title = "Use ADB for Keyboard / Text Input",
            description = "Inject typed text from your phone remote directly via ADB `input text` instead of requiring RNA Keyboard IME or Accessibility.",
            icon = Icons.Default.Keyboard,
            checked = adbKeyboardEnabled,
            accent = VioletSecondary,
            testTag = "adb_adv_keyboard_toggle",
            onToggle = { next ->
                adbKeyboardEnabled = next
                RnaAdbEngine.setAdbKeyboardImeEnabled(context, next)
                Toast.makeText(
                    context,
                    if (next) "ADB Keyboard Text Input enabled" else "Switched back to RNA Keyboard IME",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )

        AdbAdvancedToggleRow(
            title = "RNA TV → Mobile ADB Bridge",
            description = "Allow the paired RNA Mobile app to run ADB commands, disable/uninstall TV apps, capture TV screenshots, and install APKs through this TV's active ADB session without pairing the phone separately.",
            icon = Icons.Default.PhonelinkSetup,
            checked = mobileBridgeAllowed,
            accent = EmeraldSuccess,
            testTag = "adb_adv_bridge_toggle",
            onToggle = { next ->
                mobileBridgeAllowed = next
                RnaAdbEngine.setMobileBridgeAllowed(context, next)
            }
        )

        // RSA Key & Session Management
        AdbSettingSectionCard(
            title = "ADB RSA Keypair & Session",
            description = "RSA-2048 Fingerprint: ${rsaFingerprint.ifBlank { "Auto-generated on connect" }}",
            icon = Icons.Default.VpnKey,
            accent = AmberAccent
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdbActionChip(
                    label = if (adbState.status == AdbConnectionStatus.CONNECTED) "Reconnect ADB" else "Connect ADB",
                    icon = Icons.Default.Refresh,
                    accent = CyanPrimary,
                    testTag = "adb_adv_reconnect_btn",
                    onClick = onOpenConnectGuide
                )
                AdbActionChip(
                    label = "Reset RSA Keys",
                    icon = Icons.Default.DeleteSweep,
                    accent = Color(0xFFF87171),
                    testTag = "adb_adv_reset_keys_btn"
                ) {
                    RnaAdbEngine.disconnect()
                    rsaFingerprint = RnaAdbEngine.resetRsaKeys(context)
                    Toast.makeText(context, "Generated fresh ADB RSA keypair.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// SHARED AESTHETIC TV COMPONENTS FOR RNA ADB
// ══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AdbNavRailButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            focused -> Color.White
            selected -> accent.copy(alpha = 0.22f)
            else -> Color.Transparent
        },
        border = BorderStroke(
            if (focused) 2.dp else 1.dp,
            when {
                focused -> Color.White
                selected -> accent.copy(alpha = 0.7f)
                else -> Color.Transparent
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) Color(0xFF0A0E1A) else if (selected) accent else Color(0xFF94A3B8),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = if (focused) Color(0xFF0A0E1A) else if (selected) Color.White else Color(0xFFCBD5E1),
                fontFamily = BodyFontFamily,
                fontSize = 13.5.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdbActionChip(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (focused) Color.White else accent.copy(alpha = 0.22f),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Color.White else accent.copy(alpha = 0.65f)),
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) Color(0xFF0A0F1C) else Color.White,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = label,
                color = if (focused) Color(0xFF0A0F1C) else Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AdbFilterPill(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Surface(
        shape = CircleShape,
        color = when {
            focused -> Color.White
            selected -> CyanPrimary.copy(alpha = 0.28f)
            else -> AdbCardBg
        },
        border = BorderStroke(
            if (focused) 2.dp else 1.dp,
            if (focused) Color.White else if (selected) CyanPrimary else AdbCardBorder
        ),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(CircleShape)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .focusable(interactionSource = src)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = label,
                color = if (focused) Color(0xFF0A0F1C) else Color.White,
                fontSize = 12.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun AdbMiniBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun AdbDialogActionRow(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (focused) Color.White else Color(0xFF141E33),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Color.White else accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .focusable(interactionSource = src)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) Color(0xFF0A0F1C) else accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = if (focused) Color(0xFF0A0F1C) else Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun AdbSettingSectionCard(
    title: String,
    description: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = AdbCardBg,
        border = BorderStroke(1.dp, AdbCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(description, color = Color(0xFF94A3B8), fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
            content()
        }
    }
}

@Composable
private fun AdbAdvancedToggleRow(
    title: String,
    description: String,
    icon: ImageVector,
    checked: Boolean,
    accent: Color,
    testTag: String,
    onToggle: (Boolean) -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (focused) Color(0xFF1A2842) else AdbCardBg,
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Color.White else if (checked) accent.copy(alpha = 0.6f) else AdbCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(interactionSource = src, indication = null) { onToggle(!checked) }
            .focusable(interactionSource = src)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(description, color = Color(0xFF94A3B8), fontSize = 12.sp, lineHeight = 16.sp)
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent
                )
            )
        }
    }
}
