package com.frostysys.ui.tabs

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostysys.BuildConfig
import com.frostysys.R
import com.frostysys.ui.theme.AppFontManager
import com.frostysys.ui.theme.AppFontPickerDialog
import com.frostysys.ui.theme.BodyFontFamily
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MonoFontFamily
import com.frostysys.ui.tv.ApkDownloadStatus
import com.frostysys.ui.tv.RNA_UPDATE_APK_URL
import com.frostysys.ui.tv.RNA_UPDATE_DESC_URL
import com.frostysys.ui.tv.RnaControllerNetworkBridge
import com.frostysys.ui.tv.RnaFullChangelogDialog
import com.frostysys.ui.tv.RnaMarkdownInlineText
import com.frostysys.ui.tv.RnaParsedUpdateInfo
import com.frostysys.ui.tv.RnaUpdateManager
import com.frostysys.ui.tv.RnaUpdateReminderDialog
import com.frostysys.ui.tv.TvPerformanceMode
import com.frostysys.ui.tv.downloadRnaApkUpdate
import com.frostysys.ui.tv.fetchRemoteRawText
import com.frostysys.ui.tv.hasActiveInternetConnection
import com.frostysys.ui.tv.openAllowInstallUnknownAppsSettings
import com.frostysys.ui.tv.openFDroidForAppUpdate
import com.frostysys.ui.tv.promptInstallApkFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private const val MOBILE_CONTROLLER_PREFS = "rna_controller_prefs"
private const val MOBILE_PREF_XBOX_PPSSPP = "rna_xbox_ppsspp_mode_v1"

internal data class MobilePalette(
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color
)

private fun mobilePalette(isDark: Boolean): MobilePalette = if (isDark) {
    MobilePalette(
        canvas = Color(0xFF070A12),
        surface = Color(0xFF0E1320),
        surfaceElevated = Color(0xFF151D30),
        border = Color(0x1EFFFFFF),
        borderStrong = Color(0x33FFFFFF),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF8B98B1),
        textMuted = Color(0xFF5D6B82),
        accent = CyanPrimary,
        onAccent = Color(0xFF041019),
        danger = Color(0xFFF87171)
    )
} else {
    MobilePalette(
        canvas = Color(0xFFF3F6FB),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFEAF0F8),
        border = Color(0x180F172A),
        borderStrong = Color(0x280F172A),
        textPrimary = Color(0xFF0B1220),
        textSecondary = Color(0xFF475569),
        textMuted = Color(0xFF64748B),
        accent = Color(0xFF0284C7),
        onAccent = Color(0xFFFFFFFF),
        danger = Color(0xFFDC2626)
    )
}

/**
 * Strictly Mobile-only Companion UI (never shown on Android TV).
 * Three focused tabs:
 * 0. Home     — Large Launch TV Remote button + compact paired TV status
 * 1. Updates  — Direct mobile app updater (or F-Droid link on F-Droid builds)
 * 2. Settings — Remote customization (PPSSPP default, Simple PSP UI default, joystick sensitivity, name)
 */
@Composable
fun MobileCompanionScreen(
    isDarkTheme: Boolean,
    onToggleDarkTheme: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = remember(isDarkTheme) { mobilePalette(isDarkTheme) }
    val controllerPrefs = remember {
        context.getSharedPreferences(MOBILE_CONTROLLER_PREFS, Context.MODE_PRIVATE)
    }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Home, 1 = Updates, 2 = Settings
    var showRemoteModal by remember { mutableStateOf(false) }
    var showMobileAdbScreen by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showFontPickerDialog by remember { mutableStateOf(false) }

    val isConnected by RnaControllerNetworkBridge.phoneConnectedState.collectAsState()
    var savedTvIp by remember {
        mutableStateOf(RnaControllerNetworkBridge.getSavedTvIp(controllerPrefs).orEmpty())
    }
    var controllerName by remember {
        mutableStateOf(RnaControllerNetworkBridge.getSavedPhoneControllerName(context))
    }
    var ppssppDefault by remember {
        mutableStateOf(controllerPrefs.getBoolean(MOBILE_PREF_XBOX_PPSSPP, false))
    }
    var pspSimpleUiOnPpsspp by remember {
        mutableStateOf(
            controllerPrefs.getBoolean(
                RnaControllerNetworkBridge.PREF_PSP_SIMPLE_UI_DEFAULT_ON_PPSSPP,
                false
            )
        )
    }
    var proportionalPspAnalog by remember {
        mutableStateOf(
            controllerPrefs.getBoolean(
                RnaControllerNetworkBridge.PREF_PSP_PROPORTIONAL_ANALOG,
                false
            )
        )
    }
    var joystickSensitivity by remember {
        mutableFloatStateOf(RnaControllerNetworkBridge.getSavedJoystickSensitivity(controllerPrefs))
    }
    var perfModeEnabled by remember { mutableStateOf(TvPerformanceMode.isEnabled) }
    var updateRemindersEnabled by remember {
        mutableStateOf(RnaUpdateManager.isUpdateRemindersEnabled(context))
    }

    // Mobile Updates tab state (hoisted so download continues smoothly across tab switches)
    var parsedUpdateInfo by remember { mutableStateOf(RnaUpdateManager.cachedUpdateInfo) }
    var updateNotes by remember { mutableStateOf(RnaUpdateManager.cachedUpdateInfo?.fullChangelog.orEmpty()) }
    var isFetchingNotes by remember { mutableStateOf(false) }
    var notesError by remember { mutableStateOf<String?>(null) }
    var downloadStatus by remember { mutableStateOf<ApkDownloadStatus>(ApkDownloadStatus.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var pendingUpdateReminder by remember { mutableStateOf<RnaParsedUpdateInfo?>(null) }

    fun refreshMobileUpdateNotes(force: Boolean = false) {
        if (BuildConfig.IS_FDROID || isFetchingNotes) return
        scope.launch {
            if (!hasActiveInternetConnection(context)) {
                notesError = "No internet connection"
                return@launch
            }
            isFetchingNotes = true
            notesError = null
            val info = RnaUpdateManager.fetchLatestUpdateInfo(context, forceRefresh = force)
            if (info != null && info.fullChangelog.isNotBlank()) {
                parsedUpdateInfo = info
                updateNotes = info.fullChangelog
            } else {
                val raw = fetchRemoteRawText(RNA_UPDATE_DESC_URL)
                if (!raw.isNullOrBlank()) {
                    val parsed = RnaUpdateManager.parseDescription(raw)
                    parsedUpdateInfo = parsed
                    updateNotes = parsed.fullChangelog
                } else if (updateNotes.isBlank()) {
                    notesError = "Could not load update log right now"
                }
            }
            isFetchingNotes = false
        }
    }

    // Check for newer version immediately on launch (populates changelog & shows reminder if due)
    LaunchedEffect(Unit) {
        if (!BuildConfig.IS_FDROID) {
            val info = RnaUpdateManager.fetchLatestUpdateInfo(context)
            if (info != null) {
                parsedUpdateInfo = info
                updateNotes = info.fullChangelog
                if (updateRemindersEnabled && RnaUpdateManager.shouldShowUpdateReminder(context, info)) {
                    pendingUpdateReminder = info
                }
            }
        }
    }

    // Whenever user opens the Updates tab, ensure changelog is loaded immediately (never wait for APK download)
    LaunchedEffect(activeTab) {
        if (activeTab == 1 && !BuildConfig.IS_FDROID && updateNotes.isBlank()) {
            refreshMobileUpdateNotes(force = true)
        }
    }

    fun startMobileUpdateCheck() {
        if (BuildConfig.IS_FDROID) return
        if (downloadStatus is ApkDownloadStatus.Downloading) return
        if (!hasActiveInternetConnection(context)) {
            downloadStatus = ApkDownloadStatus.Error("No internet connection")
            return
        }
        // Resolve latest release metadata from GitHub Pages / GitHub Releases,
        // update changelog immediately, then download the exact release APK asset.
        downloadJob?.cancel()
        downloadJob = scope.launch {
            isFetchingNotes = updateNotes.isBlank()
            val info = RnaUpdateManager.fetchLatestUpdateInfo(context, forceRefresh = true)
            if (info != null) {
                parsedUpdateInfo = info
                if (info.fullChangelog.isNotBlank()) {
                    updateNotes = info.fullChangelog
                    notesError = null
                }
            }
            isFetchingNotes = false
            val safeInfoUrl = info?.apkDownloadUrl
                ?.takeIf { it.isNotBlank() && !RnaUpdateManager.isPluginAsset(info.apkAssetName, it) }
            val primaryApkUrl = safeInfoUrl ?: RNA_UPDATE_APK_URL
            val fallbackApkUrl = if (primaryApkUrl != RNA_UPDATE_APK_URL) RNA_UPDATE_APK_URL else null
            val targetApkName = info?.apkAssetName
                ?.takeIf { it.isNotBlank() && !RnaUpdateManager.isPluginAsset(it) }
                ?: "rna.apk"
            downloadRnaApkUpdate(
                context = context,
                primaryUrl = primaryApkUrl,
                fallbackUrl = fallbackApkUrl,
                targetFileName = targetApkName,
                expectedSha256Hint = info?.expectedSha256.orEmpty(),
                checksumsUrlHint = info?.checksumsUrl.orEmpty(),
                missingMessage = "No update file found in release",
                onStatusChange = { downloadStatus = it }
            )
        }
    }

    BackHandler(enabled = activeTab != 0) {
        activeTab = 0
    }

    Scaffold(
        containerColor = palette.canvas,
        topBar = {
            MobileCompanionTopBar(
                palette = palette,
                isConnected = isConnected,
                savedTvIp = savedTvIp
            )
        },
        bottomBar = {
            MobileCompanionBottomBar(
                palette = palette,
                activeTab = activeTab,
                onSelectTab = { activeTab = it }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
            ) {
                when (activeTab) {
                    0 -> MobileHomeTab(
                        palette = palette,
                        isConnected = isConnected,
                        savedTvIp = savedTvIp,
                        controllerName = controllerName,
                        ppssppDefault = ppssppDefault,
                        pspSimpleUiOnPpsspp = pspSimpleUiOnPpsspp,
                        onLaunchRemote = { showRemoteModal = true },
                        onOpenAdbSettings = { showMobileAdbScreen = true },
                        onEditName = { showRenameDialog = true },
                        onDisconnect = {
                            RnaControllerNetworkBridge.disconnectPhoneFromTv()
                            Toast.makeText(context, "Disconnected", Toast.LENGTH_SHORT).show()
                        }
                    )

                    1 -> MobileUpdatesTab(
                        palette = palette,
                        isDarkTheme = isDarkTheme,
                        parsedUpdateInfo = parsedUpdateInfo,
                        updateNotes = updateNotes,
                        isFetchingNotes = isFetchingNotes,
                        notesError = notesError,
                        downloadStatus = downloadStatus,
                        onRefreshNotes = { refreshMobileUpdateNotes(force = true) },
                        onOpenFDroid = { openFDroidForAppUpdate(context) },
                        onCheckAndDownload = { startMobileUpdateCheck() },
                        onCancelDownload = {
                            downloadJob?.cancel()
                            downloadJob = null
                            downloadStatus = ApkDownloadStatus.Idle
                        },
                        onInstallApk = { file -> promptInstallApkFile(context, file) },
                        onDeleteApk = { file ->
                            runCatching { if (file.exists()) file.delete() }
                            downloadStatus = ApkDownloadStatus.Idle
                        },
                        onOpenInstallPermission = { openAllowInstallUnknownAppsSettings(context) }
                    )

                    else -> MobileSettingsTab(
                        palette = palette,
                        controllerName = controllerName,
                        savedTvIp = savedTvIp,
                        ppssppDefault = ppssppDefault,
                        pspSimpleUiOnPpsspp = pspSimpleUiOnPpsspp,
                        proportionalPspAnalog = proportionalPspAnalog,
                        joystickSensitivity = joystickSensitivity,
                        perfModeEnabled = perfModeEnabled,
                        updateRemindersEnabled = updateRemindersEnabled,
                        isDarkTheme = isDarkTheme,
                        onEditName = { showRenameDialog = true },
                        onForgetTv = {
                            RnaControllerNetworkBridge.disconnectPhoneFromTv()
                            RnaControllerNetworkBridge.saveLastTvIp(controllerPrefs, "")
                            savedTvIp = ""
                            Toast.makeText(context, "Cleared saved TV", Toast.LENGTH_SHORT).show()
                        },
                        onTogglePpssppDefault = { next ->
                            ppssppDefault = next
                            val editor = controllerPrefs.edit()
                                .putBoolean(MOBILE_PREF_XBOX_PPSSPP, next)
                            if (next && pspSimpleUiOnPpsspp) {
                                editor.putBoolean(RnaControllerNetworkBridge.PREF_PSP_LAYOUT_ACTIVE, true)
                            } else if (!next) {
                                editor.putBoolean(RnaControllerNetworkBridge.PREF_PSP_LAYOUT_ACTIVE, false)
                            }
                            editor.apply()
                        },
                        onTogglePspSimpleUiDefault = { next ->
                            pspSimpleUiOnPpsspp = next
                            val editor = controllerPrefs.edit()
                                .putBoolean(
                                    RnaControllerNetworkBridge.PREF_PSP_SIMPLE_UI_DEFAULT_ON_PPSSPP,
                                    next
                                )
                            if (ppssppDefault) {
                                editor.putBoolean(RnaControllerNetworkBridge.PREF_PSP_LAYOUT_ACTIVE, next)
                            } else if (!next) {
                                editor.putBoolean(RnaControllerNetworkBridge.PREF_PSP_LAYOUT_ACTIVE, false)
                            }
                            editor.apply()
                        },
                        onToggleProportionalPspAnalog = { next ->
                            proportionalPspAnalog = next
                            controllerPrefs.edit()
                                .putBoolean(RnaControllerNetworkBridge.PREF_PSP_PROPORTIONAL_ANALOG, next)
                                .apply()
                        },
                        onChangeJoystickSensitivity = { next ->
                            val stepped = ((next * 10f).toInt() / 10f).coerceIn(0.4f, 2.0f)
                            joystickSensitivity = stepped
                            RnaControllerNetworkBridge.saveJoystickSensitivity(controllerPrefs, stepped)
                        },
                        onTogglePerfMode = { next ->
                            perfModeEnabled = next
                            TvPerformanceMode.setPerformanceMode(context, next)
                        },
                        onToggleUpdateReminders = { next ->
                            updateRemindersEnabled = next
                            RnaUpdateManager.setUpdateRemindersEnabled(context, next)
                        },
                        onToggleDarkTheme = onToggleDarkTheme,
                        onOpenFontPicker = { showFontPickerDialog = true }
                    )
                }
            }
        }
    }

    if (showRemoteModal) {
        RnaPhoneControllerModal(
            onDismiss = {
                showRemoteModal = false
                savedTvIp = RnaControllerNetworkBridge.getSavedTvIp(controllerPrefs).orEmpty()
                controllerName = RnaControllerNetworkBridge.getSavedPhoneControllerName(context)
                ppssppDefault = controllerPrefs.getBoolean(MOBILE_PREF_XBOX_PPSSPP, false)
                pspSimpleUiOnPpsspp = controllerPrefs.getBoolean(
                    RnaControllerNetworkBridge.PREF_PSP_SIMPLE_UI_DEFAULT_ON_PPSSPP,
                    false
                )
                joystickSensitivity = RnaControllerNetworkBridge.getSavedJoystickSensitivity(controllerPrefs)
            }
        )
    }

    if (showMobileAdbScreen) {
        MobileAdbScreen(
            palette = palette,
            savedTvIp = savedTvIp,
            isTvCompanionConnected = isConnected,
            onClose = { showMobileAdbScreen = false }
        )
    }

    if (showFontPickerDialog) {
        AppFontPickerDialog(
            isTv = false,
            isDarkTheme = isDarkTheme,
            onDismiss = { showFontPickerDialog = false }
        )
    }

    pendingUpdateReminder?.let { updateInfo ->
        RnaUpdateReminderDialog(
            isTv = false,
            isDarkTheme = isDarkTheme,
            updateInfo = updateInfo,
            onUpdateNow = {
                pendingUpdateReminder = null
                activeTab = 1
                startMobileUpdateCheck()
            },
            onRemindLater = { nextDays ->
                pendingUpdateReminder = null
                Toast.makeText(
                    context,
                    "We'll remind you again in $nextDays ${if (nextDays == 1) "day" else "days"}",
                    Toast.LENGTH_SHORT
                ).show()
            },
            context = context
        )
    }

    if (showRenameDialog) {
        var draftName by remember(controllerName) { mutableStateOf(controllerName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = palette.surface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Device Name",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it.take(28) },
                    singleLine = true,
                    placeholder = { Text("RNA Remote", color = palette.textMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.borderStrong,
                        cursorColor = palette.accent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mobile_rename_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = draftName.trim().ifBlank { "RNA Remote" }
                        RnaControllerNetworkBridge.savePhoneControllerName(controllerPrefs, cleaned)
                        controllerName = cleaned
                        showRenameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("mobile_rename_save_btn")
                ) {
                    Text("Save", fontFamily = BodyFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel", color = palette.textSecondary, fontFamily = BodyFontFamily)
                }
            }
        )
    }
}

@Composable
private fun MobileCompanionTopBar(
    palette: MobilePalette,
    isConnected: Boolean,
    savedTvIp: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = palette.surfaceElevated,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.size(36.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_foreground_img),
                        contentDescription = "RNA. TV",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
                Text(
                    text = "RNA.",
                    color = palette.textPrimary,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    letterSpacing = (-0.5).sp
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = palette.surface,
                border = BorderStroke(
                    1.dp,
                    if (isConnected) EmeraldSuccess.copy(alpha = 0.5f) else palette.border
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isConnected) EmeraldSuccess else palette.textMuted)
                    )
                    Text(
                        text = when {
                            isConnected -> "CONNECTED"
                            savedTvIp.isNotBlank() -> "PAIRED"
                            else -> "STANDBY"
                        },
                        color = if (isConnected) EmeraldSuccess else palette.textSecondary,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        letterSpacing = 1.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun MobileHomeTab(
    palette: MobilePalette,
    isConnected: Boolean,
    savedTvIp: String,
    controllerName: String,
    ppssppDefault: Boolean,
    pspSimpleUiOnPpsspp: Boolean,
    onLaunchRemote: () -> Unit,
    onOpenAdbSettings: () -> Unit,
    onEditName: () -> Unit,
    onDisconnect: () -> Unit
) {
    val activePresetLabel = when {
        ppssppDefault && pspSimpleUiOnPpsspp -> "PPSSPP · PSP UI"
        ppssppDefault -> "PPSSPP"
        else -> "XBOX"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Large Primary Launch Remote Button
        Surface(
            onClick = onLaunchRemote,
            shape = RoundedCornerShape(30.dp),
            color = palette.accent,
            contentColor = palette.onAccent,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 210.dp)
                .testTag("mobile_launch_remote_btn")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.24f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.85f, size.height * 0.18f),
                                radius = size.width * 0.72f
                            ),
                            radius = size.width * 0.72f,
                            center = Offset(size.width * 0.85f, size.height * 0.18f)
                        )
                    }
                    .padding(26.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(26.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(palette.onAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SettingsRemote,
                                contentDescription = "Launch TV Remote",
                                tint = palette.onAccent,
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = palette.onAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = activePresetLabel,
                                color = palette.onAccent,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 0.9.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = if (isConnected) "Open\nRemote" else "Launch\nTV Remote",
                            color = palette.onAccent,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 34.sp,
                            lineHeight = 36.sp,
                            letterSpacing = (-1.0).sp
                        )

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.onAccent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }

        // Single Compact ADB Settings Button (right below Launch Remote & above Paired Device / Rename card)
        Surface(
            onClick = onOpenAdbSettings,
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("mobile_open_adb_settings_btn")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Tools",
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "Tools",
                        color = palette.textPrimary,
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Compact Paired Device Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = null,
                            tint = if (isConnected) EmeraldSuccess else palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = controllerName,
                            color = palette.textPrimary,
                            fontFamily = BodyFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (savedTvIp.isNotBlank()) savedTvIp else "Not paired",
                            color = palette.textMuted,
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp
                        )
                    }
                }

                if (isConnected) {
                    Surface(
                        onClick = onDisconnect,
                        shape = RoundedCornerShape(12.dp),
                        color = palette.surfaceElevated,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("mobile_disconnect_tv_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Disconnect",
                                color = palette.danger,
                                fontFamily = BodyFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = onEditName,
                        shape = RoundedCornerShape(12.dp),
                        color = palette.surfaceElevated,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("mobile_edit_device_name_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Rename",
                                color = palette.textSecondary,
                                fontFamily = BodyFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileUpdatesTab(
    palette: MobilePalette,
    isDarkTheme: Boolean,
    parsedUpdateInfo: RnaParsedUpdateInfo?,
    updateNotes: String,
    isFetchingNotes: Boolean,
    notesError: String?,
    downloadStatus: ApkDownloadStatus,
    onRefreshNotes: () -> Unit,
    onOpenFDroid: () -> Unit,
    onCheckAndDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: (java.io.File) -> Unit,
    onDeleteApk: (java.io.File) -> Unit,
    onOpenInstallPermission: () -> Unit
) {
    var showFullChangelogDialog by remember { mutableStateOf(false) }

    if (showFullChangelogDialog && updateNotes.isNotBlank()) {
        RnaFullChangelogDialog(
            isTv = false,
            isDarkTheme = isDarkTheme,
            versionLabel = parsedUpdateInfo?.remoteVersionRaw?.ifBlank { "Latest Release" } ?: "Latest Release",
            fullChangelog = updateNotes,
            onDismiss = { showFullChangelogDialog = false }
        )
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("mobile_updates_list"),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Updates",
                    color = palette.textPrimary,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    letterSpacing = (-0.8).sp
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.border)
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        color = palette.accent,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (BuildConfig.IS_FDROID) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SystemUpdateAlt,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "F-Droid",
                                    color = palette.textPrimary,
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 19.sp
                                )
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    color = palette.textSecondary,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Button(
                            onClick = onOpenFDroid,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("mobile_open_fdroid_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Open F-Droid",
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        } else {
            // Direct / GitHub updater card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.surfaceElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = when (downloadStatus) {
                                            is ApkDownloadStatus.Completed -> Icons.Default.CheckCircle
                                            is ApkDownloadStatus.ChecksumFailed -> Icons.Default.Warning
                                            is ApkDownloadStatus.Error -> Icons.Default.CloudOff
                                            else -> Icons.Default.CloudDownload
                                        },
                                        contentDescription = null,
                                        tint = when (downloadStatus) {
                                            is ApkDownloadStatus.Completed -> EmeraldSuccess
                                            is ApkDownloadStatus.ChecksumFailed -> Color(0xFFF59E0B)
                                            is ApkDownloadStatus.Error -> palette.danger
                                            else -> palette.accent
                                        },
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "RNA. TV",
                                        color = palette.textPrimary,
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 19.sp
                                    )
                                    Text(
                                        text = when (downloadStatus) {
                                            is ApkDownloadStatus.Idle -> "Installed v${BuildConfig.VERSION_NAME}"
                                            is ApkDownloadStatus.Downloading -> "Downloading update"
                                            is ApkDownloadStatus.Completed -> String.format(
                                                Locale.US,
                                                "Ready · %.1f MB",
                                                downloadStatus.downloadedMb
                                            )
                                            is ApkDownloadStatus.ChecksumFailed -> if (downloadStatus.certFailed) "Signing certificate warning" else "SHA-256 checksum failed"
                                            is ApkDownloadStatus.Error -> downloadStatus.message
                                        },
                                        color = when (downloadStatus) {
                                            is ApkDownloadStatus.Completed -> EmeraldSuccess
                                            is ApkDownloadStatus.ChecksumFailed -> Color(0xFFF59E0B)
                                            is ApkDownloadStatus.Error -> palette.danger
                                            else -> palette.textSecondary
                                        },
                                        fontFamily = MonoFontFamily,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        when (downloadStatus) {
                            is ApkDownloadStatus.Downloading -> {
                                val pct = (downloadStatus.progressFraction * 100f).toInt().coerceIn(0, 100)
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    LinearProgressIndicator(
                                        progress = { downloadStatus.progressFraction },
                                        color = palette.accent,
                                        trackColor = palette.surfaceElevated,
                                        strokeCap = StrokeCap.Round,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(50))
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = String.format(
                                                Locale.US,
                                                "%.1f / %.1f MB",
                                                downloadStatus.downloadedMb,
                                                downloadStatus.totalMb
                                            ),
                                            color = palette.textSecondary,
                                            fontFamily = MonoFontFamily,
                                            fontSize = 11.5.sp
                                        )
                                        Text(
                                            text = "$pct%",
                                            color = palette.accent,
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = onCancelDownload,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, palette.borderStrong),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = palette.textPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("mobile_cancel_download_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Cancel",
                                        fontFamily = BodyFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.5.sp
                                    )
                                }
                            }

                            is ApkDownloadStatus.Completed -> {
                                Button(
                                    onClick = { onInstallApk(downloadStatus.apkFile) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldSuccess,
                                        contentColor = Color(0xFF04140B)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("mobile_install_update_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.InstallMobile,
                                        contentDescription = null,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Install Update",
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.5.sp
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenInstallPermission,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, palette.border),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = palette.textSecondary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("mobile_install_permission_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Security,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Permission",
                                            fontFamily = BodyFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onDeleteApk(downloadStatus.apkFile) },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, palette.border),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = palette.danger
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("mobile_delete_apk_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Delete",
                                            fontFamily = BodyFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }

                            is ApkDownloadStatus.ChecksumFailed -> {
                                val detail = when {
                                    downloadStatus.expectedSha.isNotBlank() && downloadStatus.actualSha.isNotBlank() ->
                                        "exp ${downloadStatus.expectedSha.take(10)}… · got ${downloadStatus.actualSha.take(10)}…"
                                    downloadStatus.reason.isNotBlank() -> downloadStatus.reason
                                    else -> downloadStatus.apkFile.name
                                }
                                Text(
                                    text = detail,
                                    color = palette.textSecondary,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.5.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onDeleteApk(downloadStatus.apkFile) },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, palette.border),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = palette.textPrimary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("mobile_checksum_cancel_btn")
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            fontFamily = BodyFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.5.sp
                                        )
                                    }
                                    Button(
                                        onClick = { onInstallApk(downloadStatus.apkFile) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.accent,
                                            contentColor = palette.onAccent
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("mobile_checksum_install_anyway_btn")
                                    ) {
                                        Text(
                                            text = "Install Anyway",
                                            fontFamily = DisplayFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp
                                        )
                                    }
                                }
                            }

                            is ApkDownloadStatus.Idle,
                            is ApkDownloadStatus.Error -> {
                                Button(
                                    onClick = onCheckAndDownload,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accent,
                                        contentColor = palette.onAccent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("mobile_check_update_btn")
                                ) {
                                    Icon(
                                        imageVector = if (downloadStatus is ApkDownloadStatus.Error) {
                                            Icons.Default.Refresh
                                        } else {
                                            Icons.Default.SystemUpdateAlt
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (downloadStatus is ApkDownloadStatus.Error) {
                                            "Retry Update"
                                        } else {
                                            "Check & Download"
                                        },
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                val summary = parsedUpdateInfo?.firstSentence?.ifBlank { updateNotes } ?: updateNotes
                val sectionTitle = if (parsedUpdateInfo?.isNewerThanInstalled == true) {
                    "NEW UPDATE • ${parsedUpdateInfo.remoteVersionRaw}"
                } else {
                    "RELEASE NOTES"
                }
                MobileSettingsSection(palette = palette, title = sectionTitle) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when {
                            isFetchingNotes && summary.isBlank() -> {
                                Text(
                                    text = "Checking latest release notes...",
                                    color = palette.textSecondary,
                                    fontFamily = BodyFontFamily,
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp
                                )
                            }
                            summary.isNotBlank() -> {
                                RnaMarkdownInlineText(
                                    markdown = summary,
                                    color = palette.textPrimary,
                                    boldColor = palette.textPrimary,
                                    accentColor = palette.accent,
                                    codeBgColor = palette.surfaceElevated,
                                    fontFamily = BodyFontFamily,
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = { showFullChangelogDialog = true },
                                        modifier = Modifier.testTag("mobile_update_more_changelog_btn")
                                    ) {
                                        Text(
                                            text = "See all",
                                            color = palette.accent,
                                            fontFamily = DisplayFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp
                                        )
                                    }
                                    TextButton(
                                        onClick = onRefreshNotes,
                                        modifier = Modifier.testTag("mobile_update_refresh_notes_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Refresh release notes",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Refresh",
                                            color = palette.textSecondary,
                                            fontSize = 12.5.sp
                                        )
                                    }
                                }
                            }
                            else -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = notesError ?: "Tap Refresh to load latest changelog",
                                        color = palette.textSecondary,
                                        fontFamily = BodyFontFamily,
                                        fontSize = 13.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = onRefreshNotes,
                                        modifier = Modifier.testTag("mobile_update_retry_notes_btn")
                                    ) {
                                        Text(
                                            text = "Refresh",
                                            color = palette.accent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                val context = LocalContext.current
                var sha256Disabled by remember { mutableStateOf(RnaUpdateManager.isSha256CheckDisabled(context)) }
                var showDisableShaDialog by remember { mutableStateOf(false) }
                var allUpdateNotifs by remember { mutableStateOf(RnaUpdateManager.isUpdateRemindersEnabled(context)) }
                var pluginUpdateNotifs by remember { mutableStateOf(RnaUpdateManager.isPluginUpdateRemindersEnabled(context)) }

                if (showDisableShaDialog) {
                    AlertDialog(
                        onDismissRequest = { showDisableShaDialog = false },
                        containerColor = palette.surface,
                        titleContentColor = palette.textPrimary,
                        textContentColor = palette.textSecondary,
                        title = { Text("Disable SHA-256 check?", fontWeight = FontWeight.Bold) },
                        text = { Text("Not recommended. Turning off SHA-256 skips integrity verification for downloaded APKs.") },
                        confirmButton = {
                            Button(
                                onClick = {
                                    sha256Disabled = true
                                    RnaUpdateManager.setSha256CheckDisabled(context, true)
                                    showDisableShaDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B), contentColor = Color(0xFF10131C))
                            ) {
                                Text("Turn Off Anyway", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDisableShaDialog = false }) {
                                Text("Cancel", color = palette.textSecondary)
                            }
                        }
                    )
                }

                MobileSettingsSection(palette = palette, title = "UPDATE OPTIONS") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Disable SHA-256 check", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Switch(
                                checked = sha256Disabled,
                                onCheckedChange = { wantOff ->
                                    if (wantOff) {
                                        showDisableShaDialog = true
                                    } else {
                                        sha256Disabled = false
                                        RnaUpdateManager.setSha256CheckDisabled(context, false)
                                    }
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Update notifications", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Switch(
                                checked = allUpdateNotifs,
                                onCheckedChange = { next ->
                                    allUpdateNotifs = next
                                    RnaUpdateManager.setUpdateRemindersEnabled(context, next)
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Companion app notifications", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Switch(
                                checked = pluginUpdateNotifs,
                                enabled = allUpdateNotifs,
                                onCheckedChange = { next ->
                                    pluginUpdateNotifs = next
                                    RnaUpdateManager.setPluginUpdateRemindersEnabled(context, next)
                                }
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun MobileSettingsTab(
    palette: MobilePalette,
    controllerName: String,
    savedTvIp: String,
    ppssppDefault: Boolean,
    pspSimpleUiOnPpsspp: Boolean,
    proportionalPspAnalog: Boolean,
    joystickSensitivity: Float,
    perfModeEnabled: Boolean,
    updateRemindersEnabled: Boolean,
    isDarkTheme: Boolean,
    onEditName: () -> Unit,
    onForgetTv: () -> Unit,
    onTogglePpssppDefault: (Boolean) -> Unit,
    onTogglePspSimpleUiDefault: (Boolean) -> Unit,
    onToggleProportionalPspAnalog: (Boolean) -> Unit,
    onChangeJoystickSensitivity: (Float) -> Unit,
    onTogglePerfMode: (Boolean) -> Unit,
    onToggleUpdateReminders: (Boolean) -> Unit,
    onToggleDarkTheme: () -> Unit,
    onOpenFontPicker: () -> Unit
) {
    val context = LocalContext.current
    var showAboutDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("mobile_settings_list"),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Text(
                text = "Settings",
                color = palette.textPrimary,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                letterSpacing = (-0.8).sp
            )
        }

        // Section 1: Remote & Controller
        item {
            MobileSettingsSection(palette = palette, title = "REMOTE & CONTROLLER") {
                MobileSettingsActionRow(
                    palette = palette,
                    icon = Icons.Default.Edit,
                    title = "Controller Name",
                    value = controllerName,
                    onClick = onEditName,
                    testTag = "mobile_settings_rename_row"
                )
                HorizontalDivider(color = palette.border, thickness = 1.dp)
                MobileSettingsToggleRow(
                    palette = palette,
                    icon = Icons.Default.SportsEsports,
                    title = "PPSSPP Mode Default",
                    checked = ppssppDefault,
                    onCheckedChange = onTogglePpssppDefault,
                    testTag = "mobile_settings_ppsspp_toggle"
                )
                HorizontalDivider(color = palette.border, thickness = 1.dp)
                MobileSettingsToggleRow(
                    palette = palette,
                    icon = Icons.Default.Gamepad,
                    title = "Simple PSP UI on PPSSPP",
                    checked = pspSimpleUiOnPpsspp,
                    onCheckedChange = onTogglePspSimpleUiDefault,
                    testTag = "mobile_settings_psp_layout_toggle"
                )
                HorizontalDivider(color = palette.border, thickness = 1.dp)
                MobileSettingsToggleRow(
                    palette = palette,
                    icon = Icons.Default.Tune,
                    title = "Proportional PSP Analog",
                    checked = proportionalPspAnalog,
                    onCheckedChange = onToggleProportionalPspAnalog,
                    testTag = "mobile_settings_psp_proportional_toggle"
                )
                HorizontalDivider(color = palette.border, thickness = 1.dp)

                // Joystick Sensitivity Slider (0.4x – 2.0x)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                        .testTag("mobile_settings_joystick_sensitivity_section"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Joystick Sensitivity",
                                color = palette.textPrimary,
                                fontFamily = BodyFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.surfaceElevated,
                                border = BorderStroke(1.dp, palette.border)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.1fx", joystickSensitivity),
                                    color = palette.accent,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (abs(joystickSensitivity - 1.0f) > 0.04f) {
                                Text(
                                    text = "Reset",
                                    color = palette.textSecondary,
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .clickable { onChangeJoystickSensitivity(1.0f) }
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                        .testTag("mobile_settings_joystick_reset_btn")
                                )
                            }
                        }
                    }

                    Slider(
                        value = joystickSensitivity,
                        onValueChange = onChangeJoystickSensitivity,
                        valueRange = 0.4f..2.0f,
                        steps = 15,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent,
                            inactiveTrackColor = palette.surfaceElevated
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mobile_settings_joystick_sensitivity_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "0.4x",
                            color = palette.textMuted,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.5.sp
                        )
                        Text(
                            text = "1.0x",
                            color = palette.textMuted,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.5.sp
                        )
                        Text(
                            text = "2.0x",
                            color = palette.textMuted,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.5.sp
                        )
                    }
                }

                if (savedTvIp.isNotBlank()) {
                    HorizontalDivider(color = palette.border, thickness = 1.dp)
                    MobileSettingsActionRow(
                        palette = palette,
                        icon = Icons.Default.LinkOff,
                        title = "Forget Saved TV",
                        value = savedTvIp,
                        accentColor = palette.danger,
                        onClick = onForgetTv,
                        testTag = "mobile_settings_forget_tv_row"
                    )
                }
            }
        }

        // Section 2: App
        item {
            val currentFont = AppFontManager.selectedOption
            val currentFontFamily = remember(currentFont.id) {
                AppFontManager.getPreviewFontFamily(currentFont)
            }
            MobileSettingsSection(palette = palette, title = "APP") {
                MobileSettingsActionRow(
                    palette = palette,
                    icon = Icons.Default.TextFields,
                    title = "Font",
                    value = currentFont.displayName,
                    valueFontFamily = currentFontFamily,
                    onClick = onOpenFontPicker,
                    testTag = "mobile_settings_font_row"
                )
                HorizontalDivider(color = palette.border, thickness = 1.dp)
                MobileSettingsToggleRow(
                    palette = palette,
                    icon = Icons.Default.Speed,
                    title = "Performance Mode",
                    checked = perfModeEnabled,
                    onCheckedChange = onTogglePerfMode,
                    testTag = "mobile_settings_perf_toggle"
                )
                HorizontalDivider(color = palette.border, thickness = 1.dp)
                MobileSettingsToggleRow(
                    palette = palette,
                    icon = Icons.Default.NotificationsActive,
                    title = "Update Reminders",
                    checked = updateRemindersEnabled,
                    onCheckedChange = onToggleUpdateReminders,
                    testTag = "mobile_settings_update_reminders_toggle"
                )
                HorizontalDivider(color = palette.border, thickness = 1.dp)
                MobileSettingsToggleRow(
                    palette = palette,
                    icon = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                    title = "Dark Theme",
                    checked = isDarkTheme,
                    onCheckedChange = { onToggleDarkTheme() },
                    testTag = "mobile_settings_theme_toggle"
                )
                HorizontalDivider(color = palette.border, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Version",
                            color = palette.textPrimary,
                            fontFamily = BodyFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp
                        )
                    }
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        color = palette.textSecondary,
                        fontFamily = MonoFontFamily,
                        fontSize = 12.5.sp
                    )
                }
                HorizontalDivider(color = palette.border, thickness = 1.dp)
                MobileSettingsActionRow(
                    palette = palette,
                    icon = Icons.Default.Info,
                    title = "About RNA. TV",
                    value = "GPL-3.0",
                    onClick = { showAboutDialog = true },
                    testTag = "mobile_settings_about_row"
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showAboutDialog) {
        com.frostysys.ui.tv.RnaTvAboutFullScreenDialog(
            context = context,
            isMobile = true,
            onDismiss = { showAboutDialog = false }
        )
    }
}

@Composable
private fun MobileSettingsSection(
    palette: MobilePalette,
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            color = palette.textMuted,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp,
            modifier = Modifier.padding(start = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun MobileSettingsActionRow(
    palette: MobilePalette,
    icon: ImageVector,
    title: String,
    value: String,
    accentColor: Color = palette.textPrimary,
    valueFontFamily: FontFamily = MonoFontFamily,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (accentColor == palette.textPrimary) palette.textSecondary else accentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                color = accentColor,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                color = palette.textSecondary,
                fontFamily = valueFontFamily,
                fontSize = if (valueFontFamily == MonoFontFamily) 12.sp else 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MobileSettingsToggleRow(
    palette: MobilePalette,
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) palette.accent else palette.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                color = palette.textPrimary,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.surfaceElevated
            )
        )
    }
}

@Composable
private fun MobileCompanionBottomBar(
    palette: MobilePalette,
    activeTab: Int,
    onSelectTab: (Int) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.canvas)
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .testTag("mobile_bottom_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MobileNavPill(
                    palette = palette,
                    label = "Home",
                    icon = Icons.Default.Home,
                    selected = activeTab == 0,
                    onClick = { onSelectTab(0) },
                    testTag = "nav_tab_home",
                    modifier = Modifier.weight(1f)
                )
                MobileNavPill(
                    palette = palette,
                    label = "Updates",
                    icon = Icons.Default.SystemUpdateAlt,
                    selected = activeTab == 1,
                    onClick = { onSelectTab(1) },
                    testTag = "nav_tab_updates",
                    modifier = Modifier.weight(1f)
                )
                MobileNavPill(
                    palette = palette,
                    label = "Settings",
                    icon = Icons.Default.Settings,
                    selected = activeTab == 2,
                    onClick = { onSelectTab(2) },
                    testTag = "nav_tab_settings",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MobileNavPill(
    palette: MobilePalette,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) palette.surfaceElevated else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, palette.borderStrong) else null,
        modifier = modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) palette.accent else palette.textMuted,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (selected) palette.textPrimary else palette.textMuted,
                fontFamily = BodyFontFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
