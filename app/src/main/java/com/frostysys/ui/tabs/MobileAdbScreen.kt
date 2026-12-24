package com.frostysys.ui.tabs

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MonoFontFamily
import com.frostysys.ui.tv.AdbAgentMessage
import com.frostysys.ui.tv.AdbAgentRole
import com.frostysys.ui.tv.RnaMarkdownBlockView
import com.frostysys.ui.tv.AdbCommandResult
import com.frostysys.ui.tv.AdbConnectionStatus
import com.frostysys.ui.tv.BridgeTvAppInfo
import com.frostysys.ui.tv.DiscoveredAdbService
import com.frostysys.ui.tv.MobileAdbInteractionMode
import com.frostysys.ui.tv.RnaAdbAiAssistant
import com.frostysys.ui.tv.RnaAdbEngine
import com.frostysys.ui.tv.RnaControllerNetworkBridge
import com.frostysys.ui.tv.TvAdbBridgeStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

private enum class MobileAdbWorkspaceTab(val label: String, val icon: ImageVector) {
    TOOLS("Tools", Icons.Default.Build),
    SHELL_AI("Shell & AI", Icons.Default.Terminal),
    SYSTEM("System", Icons.Default.Tune),
    SETTINGS("ADB & Setup", Icons.Default.Settings)
}

private enum class MobileAdbToolWindow(val title: String, val icon: ImageVector) {
    SEND_FILE("Send File", Icons.Default.CloudUpload),
    INSTALL_APK("Install APK", Icons.Default.InstallMobile),
    SCREENSHOT("Screenshot", Icons.Default.CameraAlt),
    SCREEN_RECORD("Screen Record", Icons.Default.Videocam),
    APP_MANAGER("App Manager", Icons.Default.Apps),
    ADB_REMOTE("TV Remote", Icons.Default.SettingsRemote),
    MANAGE_AI("Manage AI", Icons.Default.AutoAwesome),
    ADD_AI_API("Add AI API", Icons.Default.Key),
    BACKUP_RESTORE("Backup & Restore", Icons.Default.Download),
    PUSH_SYNC("Push Link / .rna", Icons.Default.Link)
}

@Composable
internal fun MobileAdbScreen(
    palette: MobilePalette,
    savedTvIp: String,
    isTvCompanionConnected: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val directState by RnaAdbEngine.connectionState.collectAsState()
    val liveRemoteConnected by RnaControllerNetworkBridge.phoneConnectedState.collectAsState()
    val effectiveRemoteConnected = isTvCompanionConnected || liveRemoteConnected
    var interactionMode by remember { mutableStateOf(RnaAdbEngine.getMobileInteractionMode(context)) }
    var useAdbForRemote by remember { mutableStateOf(RnaAdbEngine.isMobileRemoteUsingAdb(context)) }

    var tvIpInput by remember(savedTvIp) {
        mutableStateOf(
            savedTvIp
                .ifBlank { RnaControllerNetworkBridge.getActivePhoneTvIp(context) }
                .ifBlank { RnaAdbEngine.getLastHost(context) }
        )
    }
    var adbPortInput by remember {
        mutableStateOf(RnaAdbEngine.getLastPort(context).takeIf { it in 1..65535 }?.toString() ?: "5555")
    }
    var adbPairingPortInput by remember { mutableStateOf("") }
    var adbPairingCodeInput by remember { mutableStateOf("") }
    var isPairingDirectAdb by remember { mutableStateOf(false) }
    var directPairStatusMessage by remember { mutableStateOf("") }
    var directPairSucceeded by remember { mutableStateOf(false) }
    var showDirectAdbPanel by remember { mutableStateOf(interactionMode == MobileAdbInteractionMode.DIRECT_PHONE) }
    var showAdvancedDropdown by remember { mutableStateOf(false) }
    var directAdbIsModern by remember { mutableStateOf(true) } // true = Android 11+/13+ two-step, false = Legacy/5555
    var showTvBridgePairingDialog by remember { mutableStateOf(false) }

    var bridgeStatus by remember { mutableStateOf(TvAdbBridgeStatus()) }
    var isRefreshingBridge by remember { mutableStateOf(false) }
    var isScanningMdns by remember { mutableStateOf(false) }
    var discoveredServices by remember { mutableStateOf<List<DiscoveredAdbService>>(emptyList()) }
    var showSetupGuide by remember { mutableStateOf(false) }
    var manualDisconnected by remember { mutableStateOf(false) }

    // Workspace navigation
    var activeTab by remember { mutableStateOf(MobileAdbWorkspaceTab.TOOLS) }
    var activeToolWindow by remember { mutableStateOf<MobileAdbToolWindow?>(null) }

    // File / APK Transfer state
    var isTransferring by remember { mutableStateOf(false) }
    var transferLabel by remember { mutableStateOf("") }
    var transferProgress by remember { mutableFloatStateOf(0f) }
    var lastTransferResult by remember { mutableStateOf<String?>(null) }

    // Screenshot state
    var isCapturingScreenshot by remember { mutableStateOf(false) }
    var screenshotBytes by remember { mutableStateOf<ByteArray?>(null) }
    var screenshotBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    // Screen Recording state
    var isRecordingTv by remember { mutableStateOf(false) }
    var isStoppingRecord by remember { mutableStateOf(false) }
    var recordElapsedSec by remember { mutableIntStateOf(0) }
    var recordDownloadProgress by remember { mutableFloatStateOf(0f) }
    var directRecordPid by remember { mutableStateOf("") }
    var directRecordRemotePath by remember { mutableStateOf("/data/local/tmp/rna_mobile_rec.mp4") }
    var lastSavedVideoName by remember { mutableStateOf<String?>(null) }

    // App Manager state
    var tvApps by remember { mutableStateOf<List<BridgeTvAppInfo>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(false) }
    var appSearchQuery by remember { mutableStateOf("") }
    var appFilterIndex by remember { mutableIntStateOf(0) } // 0=All, 1=User, 2=System, 3=Disabled
    var selectedApp by remember { mutableStateOf<BridgeTvAppInfo?>(null) }
    var isRunningAppAction by remember { mutableStateOf(false) }

    // Remote state
    var quickRemoteText by remember { mutableStateOf("") }

    // Shell & Conversational AI Agent state
    var shellSubMode by remember { mutableIntStateOf(0) } // 0 = AI Agent, 1 = Raw Shell
    var agentMessages by remember { mutableStateOf<List<AdbAgentMessage>>(emptyList()) }
    var agentInput by remember { mutableStateOf("") }
    var isAgentWorking by remember { mutableStateOf(false) }
    var agentStatusText by remember { mutableStateOf("") }
    var shellInput by remember { mutableStateOf("") }
    var shellOutput by remember { mutableStateOf("") }
    var isRunningShell by remember { mutableStateOf(false) }

    // System state
    var isRunningSystemCmd by remember { mutableStateOf(false) }
    var showRebootConfirm by remember { mutableStateOf(false) }
    var showManageAiDialog by remember { mutableStateOf(false) }
    var showAddAiApiDialog by remember { mutableStateOf(false) }
    var adbRequiredPromptFeature by remember { mutableStateOf<String?>(null) }

    val directConnected = directState.status == AdbConnectionStatus.CONNECTED
    val tvAppReachable = bridgeStatus.reachable || effectiveRemoteConnected
    val bridgeReady = bridgeStatus.reachable && bridgeStatus.bridgeAllowed && bridgeStatus.tvAdbConnected
    val hasAdbConnected = !manualDisconnected && (bridgeReady || directConnected)
    val useBridgeActive = interactionMode != MobileAdbInteractionMode.DIRECT_PHONE
    val activeTransportLabel = when {
        interactionMode == MobileAdbInteractionMode.DIRECT_PHONE && directConnected -> "DIRECT ADB"
        bridgeReady -> "TV BRIDGE + ADB"
        effectiveRemoteConnected || bridgeStatus.reachable -> "TV BRIDGE"
        directConnected -> "DIRECT ADB"
        tvIpInput.isNotBlank() -> "DISCONNECTED"
        else -> "OFFLINE"
    }

    fun requireAdbOrPrompt(featureLabel: String): Boolean {
        if (hasAdbConnected) return true
        adbRequiredPromptFeature = featureLabel
        return false
    }

    BackHandler(enabled = true) {
        when {
            activeToolWindow != null -> activeToolWindow = null
            else -> onClose()
        }
    }

    LaunchedEffect(isRecordingTv) {
        if (isRecordingTv) {
            recordElapsedSec = 0
            while (isRecordingTv) {
                delay(1000L)
                recordElapsedSec += 1
            }
        }
    }

    fun refreshBridgeStatus(autoEnterWorkspace: Boolean = true) {
        val ip = tvIpInput.trim()
        if (ip.isBlank()) {
            bridgeStatus = TvAdbBridgeStatus(reachable = false, message = "Enter TV IP")
            return
        }
        scope.launch {
            isRefreshingBridge = true
            val res = RnaControllerNetworkBridge.queryTvAdbBridgeStatus(ip)
            bridgeStatus = res
            if (autoEnterWorkspace && res.reachable && res.bridgeAllowed && res.tvAdbConnected) {
                manualDisconnected = false
            }
            isRefreshingBridge = false
        }
    }

    LaunchedEffect(tvIpInput, effectiveRemoteConnected) {
        if (effectiveRemoteConnected) {
            val activeIp = RnaControllerNetworkBridge.getActivePhoneTvIp(context)
            if (activeIp.isNotBlank() && activeIp != tvIpInput) {
                tvIpInput = activeIp
            }
            manualDisconnected = false
        }
        if (tvIpInput.isNotBlank() && !manualDisconnected) {
            refreshBridgeStatus(autoEnterWorkspace = true)
        }
    }

    suspend fun runAdbShellRouted(command: String): AdbCommandResult {
        val ip = tvIpInput.trim()
        return when (interactionMode) {
            MobileAdbInteractionMode.TV_BRIDGE -> {
                if (ip.isBlank()) AdbCommandResult(false, "", "Connect TV Bridge first")
                else RnaControllerNetworkBridge.executeTvAdbBridgeShell(ip, command)
            }
            MobileAdbInteractionMode.DIRECT_PHONE -> {
                RnaAdbEngine.executeShell(command)
            }
        }
    }

    fun loadTvApps() {
        scope.launch {
            isLoadingApps = true
            val ip = tvIpInput.trim()
            val loaded = if (ip.isNotBlank() && (tvAppReachable || !directConnected)) {
                RnaControllerNetworkBridge.fetchTvAppsViaBridge(ip)
            } else if (directConnected) {
                withContext(Dispatchers.IO) {
                    val allRes = RnaAdbEngine.executeShell("pm list packages", timeoutMs = 15_000L)
                    val userRes = RnaAdbEngine.executeShell("pm list packages -3", timeoutMs = 10_000L)
                    val disabledRes = RnaAdbEngine.executeShell("pm list packages -d", timeoutMs = 10_000L)
                    val userSet = userRes.output.lines().map { it.removePrefix("package:").trim() }.filter { it.isNotBlank() }.toSet()
                    val disabledSet = disabledRes.output.lines().map { it.removePrefix("package:").trim() }.filter { it.isNotBlank() }.toSet()
                    allRes.output.lines()
                        .map { it.removePrefix("package:").trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .map { pkg ->
                            BridgeTvAppInfo(
                                packageName = pkg,
                                label = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                                versionName = "",
                                versionCode = 0L,
                                isSystem = pkg !in userSet,
                                isEnabled = pkg !in disabledSet
                            )
                        }
                        .sortedBy { it.label.lowercase() }
                }
            } else emptyList()
            tvApps = loaded
            isLoadingApps = false
        }
    }

    fun handlePickedUriTransfer(uri: Uri, autoInstallApk: Boolean) {
        scope.launch {
            val meta = queryUriMeta(context, uri)
            val fileName = meta.first.ifBlank { if (autoInstallApk) "app.apk" else "file.bin" }
            val totalBytes = meta.second
            if (totalBytes <= 0L) {
                Toast.makeText(context, "Could not read selected file", Toast.LENGTH_SHORT).show()
                return@launch
            }
            isTransferring = true
            transferLabel = if (autoInstallApk) "Installing $fileName..." else "Sending $fileName..."
            transferProgress = 0.05f
            lastTransferResult = null

            val res = withContext(Dispatchers.IO) {
                val inputStream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
                    ?: return@withContext AdbCommandResult(false, "", "Failed to open file")
                inputStream.use { stream ->
                    val ip = tvIpInput.trim()
                    if (ip.isNotBlank() && (tvAppReachable || !directConnected)) {
                        RnaControllerNetworkBridge.pushFileToTvViaBridge(
                            tvIp = ip,
                            fileName = fileName,
                            inputStream = stream,
                            totalBytes = totalBytes,
                            autoInstallApk = autoInstallApk,
                            onProgress = { p -> transferProgress = p }
                        )
                    } else if (directConnected) {
                        if (autoInstallApk) {
                            RnaAdbEngine.installApkStream(
                                inputStream = stream,
                                totalBytes = totalBytes,
                                fileName = fileName,
                                onProgress = { p -> transferProgress = p }
                            )
                        } else {
                            val safeName = fileName.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
                            RnaAdbEngine.pushStream(
                                inputStream = stream,
                                totalBytes = totalBytes,
                                remotePath = "/sdcard/Download/$safeName",
                                onProgress = { p -> transferProgress = p }
                            )
                        }
                    } else {
                        AdbCommandResult(false, "", "Not connected")
                    }
                }
            }
            isTransferring = false
            transferProgress = 0f
            val msg = if (res.success) {
                if (autoInstallApk) "Installed $fileName on TV" else "Sent $fileName to TV Downloads"
            } else {
                res.error.ifBlank { "Transfer failed" }
            }
            lastTransferResult = msg
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    val sendFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUriTransfer(uri, autoInstallApk = false)
    }

    val installApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUriTransfer(uri, autoInstallApk = true)
    }

    fun startTvScreenRecording() {
        scope.launch {
            lastSavedVideoName = null
            val ip = tvIpInput.trim()
            val res = if (ip.isNotBlank() && (tvAppReachable || !directConnected)) {
                RnaControllerNetworkBridge.startTvScreenRecordingViaBridge(ip)
            } else if (directConnected) {
                val path = "/data/local/tmp/rna_mobile_rec_${System.currentTimeMillis()}.mp4"
                directRecordRemotePath = path
                RnaAdbEngine.startRemoteScreenRecording(path).also { r ->
                    if (r.success) directRecordPid = r.output.trim()
                }
            } else {
                AdbCommandResult(false, "", "Set TV IP on the 4th tab first")
            }
            if (res.success) {
                isRecordingTv = true
            } else {
                Toast.makeText(context, res.error.ifBlank { "Failed to start recording" }, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun stopAndSaveTvScreenRecording() {
        scope.launch {
            isRecordingTv = false
            isStoppingRecord = true
            recordDownloadProgress = 0.05f
            val ip = tvIpInput.trim()
            val tmpFile = File(context.cacheDir, "rna_tv_record_${System.currentTimeMillis()}.mp4")
            val pullRes = withContext(Dispatchers.IO) {
                if (ip.isNotBlank() && (tvAppReachable || !directConnected)) {
                    RnaControllerNetworkBridge.stopAndDownloadTvScreenRecordingViaBridge(
                        tvIp = ip,
                        destFile = tmpFile,
                        onProgress = { p -> recordDownloadProgress = p }
                    )
                } else if (directConnected) {
                    RnaAdbEngine.stopRemoteScreenRecording(directRecordPid)
                    directRecordPid = ""
                    val remoteSize = RnaAdbEngine.getRemoteFileSize(directRecordRemotePath)
                    val res = FileOutputStream(tmpFile).use { fos ->
                        RnaAdbEngine.pullStream(
                            remotePath = directRecordRemotePath,
                            outputStream = fos,
                            expectedBytes = remoteSize,
                            onProgress = { p -> recordDownloadProgress = p }
                        )
                    }
                    RnaAdbEngine.executeShell("rm -f \"$directRecordRemotePath\"")
                    res
                } else {
                    AdbCommandResult(false, "", "Set TV IP on the 4th tab first")
                }
            }

            if (pullRes.success && tmpFile.exists() && tmpFile.length() > 0L) {
                val savedName = saveMp4ToPhoneMovies(context, tmpFile)
                runCatching { tmpFile.delete() }
                if (savedName != null) {
                    lastSavedVideoName = savedName
                    Toast.makeText(context, "Saved to Movies/RNA_TV/$savedName", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, "Could not save video to Movies", Toast.LENGTH_LONG).show()
                }
            } else {
                runCatching { tmpFile.delete() }
                Toast.makeText(context, pullRes.error.ifBlank { "Failed to download recording" }, Toast.LENGTH_LONG).show()
            }
            isStoppingRecord = false
            recordDownloadProgress = 0f
        }
    }

    var pendingAiConfirmCmd by remember { mutableStateOf<String?>(null) }
    var pendingAiConfirmDeferred by remember { mutableStateOf<kotlinx.coroutines.CompletableDeferred<Boolean>?>(null) }

    pendingAiConfirmCmd?.let { cmdToConfirm ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                pendingAiConfirmDeferred?.complete(false)
                pendingAiConfirmDeferred = null
                pendingAiConfirmCmd = null
            },
            containerColor = palette.surface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text("Confirm ADB Command", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("The AI agent requested to run this command:")
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.canvas,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = cmdToConfirm,
                            color = palette.accent,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingAiConfirmDeferred?.complete(true)
                        pendingAiConfirmDeferred = null
                        pendingAiConfirmCmd = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF07111C)),
                    modifier = Modifier.testTag("mobile_adb_confirm_run_btn")
                ) {
                    Text("Run Command", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        pendingAiConfirmDeferred?.complete(false)
                        pendingAiConfirmDeferred = null
                        pendingAiConfirmCmd = null
                    },
                    modifier = Modifier.testTag("mobile_adb_confirm_deny_btn")
                ) {
                    Text("Deny", color = palette.textPrimary)
                }
            },
            modifier = Modifier.testTag("mobile_adb_confirm_dialog")
        )
        val view = androidx.compose.ui.platform.LocalView.current
        LaunchedEffect(cmdToConfirm) {
            view.rootView?.filterTouchesWhenObscured = true
        }
    }

    fun sendAgentMessage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank() || isAgentWorking) return
        agentInput = ""
        val historyBefore = agentMessages
        isAgentWorking = true
        agentStatusText = "Thinking..."
        scope.launch {
            RnaAdbAiAssistant.runAgentTurn(
                context = context,
                existingHistory = historyBefore,
                userPrompt = clean,
                shellExecutor = { cmd -> runAdbShellRouted(cmd) },
                onMessageAppended = { msg -> agentMessages = agentMessages + msg },
                onStatusChanged = { status -> agentStatusText = status },
                onConfirmCommand = { cmd ->
                    val deferred = kotlinx.coroutines.CompletableDeferred<Boolean>()
                    withContext(Dispatchers.Main) {
                        pendingAiConfirmDeferred?.complete(false)
                        pendingAiConfirmDeferred = deferred
                        pendingAiConfirmCmd = cmd
                    }
                    deferred.await()
                }
            )
            isAgentWorking = false
            agentStatusText = ""
        }
    }

    fun executeShellCommandUi(command: String) {
        val clean = command.trim()
        if (clean.isBlank()) return
        scope.launch {
            isRunningShell = true
            val res = runAdbShellRouted(clean)
            val block = buildString {
                append("$ ").append(clean).append('\n')
                if (res.output.isNotBlank()) append(res.output.trim()).append('\n')
                if (res.error.isNotBlank()) append("[ERR] ").append(res.error.trim()).append('\n')
                if (res.output.isBlank() && res.error.isBlank()) {
                    append(if (res.success) "(OK)" else "(Failed)").append('\n')
                }
            }
            shellOutput = block + "\n" + shellOutput.take(4000)
            isRunningShell = false
        }
    }

    // Always enter Tools workspace directly — ADB connection is optional on the 4th tab (ADB & Setup)

    // ══════════════════════════════════════════════════════════════════════════
    // STAGE 2A: DEDICATED TOOL SUB-WINDOW (Opens when tapping a tool in Tools tab)
    // ══════════════════════════════════════════════════════════════════════════
    val openTool = activeToolWindow
    if (openTool != null) {
        Scaffold(
            containerColor = palette.canvas,
            topBar = {
                Box(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { activeToolWindow = null },
                                modifier = Modifier.size(44.dp).testTag("mobile_adb_tool_back_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                            }
                            Text(
                                text = openTool.title,
                                color = palette.textPrimary,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                        }
                        if (openTool == MobileAdbToolWindow.APP_MANAGER) {
                            IconButton(
                                onClick = { loadTvApps() },
                                modifier = Modifier.size(44.dp).testTag("mobile_adb_apps_refresh_btn")
                            ) {
                                if (isLoadingApps) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Apps", tint = palette.accent)
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(modifier = Modifier.fillMaxSize().widthIn(max = 560.dp)) {
                    when (openTool) {
                        MobileAdbToolWindow.SEND_FILE -> {
                            MobileFileTransferWindow(
                                palette = palette,
                                isApk = false,
                                isTransferring = isTransferring,
                                transferLabel = transferLabel,
                                transferProgress = transferProgress,
                                lastResult = lastTransferResult,
                                onPick = { sendFileLauncher.launch(arrayOf("*/*")) }
                            )
                        }
                        MobileAdbToolWindow.INSTALL_APK -> {
                            MobileFileTransferWindow(
                                palette = palette,
                                isApk = true,
                                isTransferring = isTransferring,
                                transferLabel = transferLabel,
                                transferProgress = transferProgress,
                                lastResult = lastTransferResult,
                                onPick = { installApkLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*")) }
                            )
                        }
                        MobileAdbToolWindow.SCREENSHOT -> {
                            MobileScreenshotWindow(
                                palette = palette,
                                isCapturing = isCapturingScreenshot,
                                bitmap = screenshotBitmap,
                                hasBytes = screenshotBytes != null,
                                onCapture = {
                                    scope.launch {
                                        isCapturingScreenshot = true
                                        val ip = tvIpInput.trim()
                                        val bytes = if (ip.isNotBlank() && (tvAppReachable || !directConnected)) {
                                            RnaControllerNetworkBridge.captureTvScreenshotViaBridge(ip)
                                        } else if (directConnected) {
                                            RnaAdbEngine.captureScreenshotPng()
                                        } else null
                                        isCapturingScreenshot = false
                                        if (bytes != null && bytes.isNotEmpty()) {
                                            screenshotBytes = bytes
                                            screenshotBitmap = withContext(Dispatchers.Default) {
                                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                            }
                                        } else {
                                            Toast.makeText(context, "Could not capture TV screenshot. Check TV IP on the 4th tab.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onSave = {
                                    val png = screenshotBytes ?: return@MobileScreenshotWindow
                                    scope.launch {
                                        val ok = savePngToPhoneGallery(context, png)
                                        Toast.makeText(
                                            context,
                                            if (ok) "Saved to Pictures/RNA_TV" else "Failed to save screenshot",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                        MobileAdbToolWindow.SCREEN_RECORD -> {
                            MobileScreenRecordWindow(
                                palette = palette,
                                isRecording = isRecordingTv,
                                isStopping = isStoppingRecord,
                                elapsedSec = recordElapsedSec,
                                downloadProgress = recordDownloadProgress,
                                lastSavedName = lastSavedVideoName,
                                onStart = { startTvScreenRecording() },
                                onStop = { stopAndSaveTvScreenRecording() }
                            )
                        }
                        MobileAdbToolWindow.APP_MANAGER -> {
                            LaunchedEffect(Unit) {
                                if (tvApps.isEmpty() && !isLoadingApps) loadTvApps()
                            }
                            MobileAppsManagerWindow(
                                palette = palette,
                                apps = tvApps,
                                isLoading = isLoadingApps,
                                searchQuery = appSearchQuery,
                                onSearchChange = { appSearchQuery = it },
                                filterIndex = appFilterIndex,
                                onFilterChange = { appFilterIndex = it },
                                onSelectApp = { selectedApp = it }
                            )
                        }
                        MobileAdbToolWindow.MANAGE_AI, MobileAdbToolWindow.ADD_AI_API -> Unit
                        MobileAdbToolWindow.BACKUP_RESTORE -> {
                            MobileBackupRestoreWindow(
                                palette = palette,
                                tvIp = tvIpInput
                            )
                        }
                        MobileAdbToolWindow.PUSH_SYNC -> {
                            MobilePushSyncWindow(
                                palette = palette,
                                tvIp = tvIpInput
                            )
                        }
                        MobileAdbToolWindow.ADB_REMOTE -> {
                            MobileAdbRemoteWindow(
                                palette = palette,
                                quickText = quickRemoteText,
                                onQuickTextChange = { quickRemoteText = it },
                                onKey = { keyCode ->
                                    scope.launch {
                                        if (directConnected && !useBridgeActive) {
                                            RnaAdbEngine.sendKeyEvent(keyCode)
                                        } else if (hasAdbConnected) {
                                            runAdbShellRouted("input keyevent $keyCode")
                                        } else {
                                            val cmdName = when (keyCode) {
                                                KeyEvent.KEYCODE_DPAD_UP -> "DPAD_UP"
                                                KeyEvent.KEYCODE_DPAD_DOWN -> "DPAD_DOWN"
                                                KeyEvent.KEYCODE_DPAD_LEFT -> "DPAD_LEFT"
                                                KeyEvent.KEYCODE_DPAD_RIGHT -> "DPAD_RIGHT"
                                                KeyEvent.KEYCODE_DPAD_CENTER -> "DPAD_CENTER"
                                                KeyEvent.KEYCODE_BACK -> "BACK"
                                                KeyEvent.KEYCODE_HOME -> "HOME"
                                                KeyEvent.KEYCODE_VOLUME_UP -> "VOL_UP"
                                                KeyEvent.KEYCODE_VOLUME_DOWN -> "VOL_DOWN"
                                                KeyEvent.KEYCODE_VOLUME_MUTE -> "MUTE"
                                                else -> "HOME"
                                            }
                                            RnaControllerNetworkBridge.sendRemoteCommandFromPhone(cmdName)
                                        }
                                    }
                                },
                                onSendText = { txt ->
                                    if (txt.isNotBlank()) {
                                        scope.launch {
                                            if (hasAdbConnected) {
                                                val escaped = txt.replace(" ", "%s").replace("\"", "\\\"")
                                                runAdbShellRouted("input text \"$escaped\"")
                                            } else {
                                                RnaControllerNetworkBridge.sendTextToTvOpenTextBox(txt)
                                            }
                                            quickRemoteText = ""
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    } else {
        // ══════════════════════════════════════════════════════════════════════
        // STAGE 2B: CONNECTED 4-TAB WORKSPACE
        // ══════════════════════════════════════════════════════════════════════
        Scaffold(
            containerColor = palette.canvas,
            topBar = {
                Box(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.size(44.dp).testTag("mobile_adb_back_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                            }
                            Text(
                                text = "Tools",
                                color = palette.textPrimary,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                                letterSpacing = (-0.4).sp
                            )
                        }

                        val statusColor = when {
                            hasAdbConnected -> EmeraldSuccess
                            tvAppReachable -> palette.accent
                            else -> palette.textSecondary
                        }
                        Surface(
                            onClick = { activeTab = MobileAdbWorkspaceTab.SETTINGS },
                            shape = RoundedCornerShape(50),
                            color = palette.surface,
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Text(
                                    text = activeTransportLabel,
                                    color = statusColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 560.dp)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            MobileAdbWorkspaceTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                Surface(
                                    onClick = { activeTab = tab },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) palette.accent.copy(alpha = 0.14f) else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp)
                                        .testTag("mobile_adb_tab_${tab.name.lowercase()}")
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label,
                                            tint = if (selected) palette.accent else palette.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = tab.label,
                                            color = if (selected) palette.accent else palette.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(modifier = Modifier.fillMaxSize().widthIn(max = 560.dp)) {
                    when (activeTab) {
                        MobileAdbWorkspaceTab.TOOLS -> {
                            MobileToolsGridTab(
                                palette = palette,
                                isRecordingTv = isRecordingTv,
                                recordElapsedSec = recordElapsedSec,
                                onOpenTool = { tool ->
                                    when (tool) {
                                        MobileAdbToolWindow.MANAGE_AI -> showManageAiDialog = true
                                        MobileAdbToolWindow.ADD_AI_API -> showAddAiApiDialog = true
                                        else -> {
                                            activeToolWindow = tool
                                            if (tool == MobileAdbToolWindow.APP_MANAGER && tvApps.isEmpty()) {
                                                loadTvApps()
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        MobileAdbWorkspaceTab.SHELL_AI -> {
                            MobileShellAndAiTab(
                                palette = palette,
                                subMode = shellSubMode,
                                onSubModeChange = { shellSubMode = it },
                                agentMessages = agentMessages,
                                agentInput = agentInput,
                                onAgentInputChange = { agentInput = it },
                                isAgentWorking = isAgentWorking,
                                agentStatusText = agentStatusText,
                                onSendAgent = {
                                    if (requireAdbOrPrompt("ADB AI Shell")) sendAgentMessage(it)
                                },
                                onNewChat = { agentMessages = emptyList() },
                                shellInput = shellInput,
                                onShellInputChange = { shellInput = it },
                                shellOutput = shellOutput,
                                isRunningShell = isRunningShell,
                                onRunShell = {
                                    if (requireAdbOrPrompt("ADB Shell")) executeShellCommandUi(it)
                                }
                            )
                        }
                        MobileAdbWorkspaceTab.SYSTEM -> {
                            MobileSystemTab(
                                palette = palette,
                                isRunning = isRunningSystemCmd,
                                onRunCmd = { label, cmd ->
                                    if (!requireAdbOrPrompt(label)) return@MobileSystemTab
                                    scope.launch {
                                        isRunningSystemCmd = true
                                        val res = runAdbShellRouted(cmd)
                                        isRunningSystemCmd = false
                                        Toast.makeText(
                                            context,
                                            if (res.success) "$label applied" else res.error.ifBlank { "Command failed" },
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                onRequestReboot = {
                                    if (requireAdbOrPrompt("Reboot TV")) showRebootConfirm = true
                                }
                            )
                        }
                        MobileAdbWorkspaceTab.SETTINGS -> {
                            MobileSettingsTab(
                                palette = palette,
                                tvIpInput = tvIpInput,
                                onTvIpChange = { tvIpInput = it },
                                adbPortInput = adbPortInput,
                                onAdbPortChange = { adbPortInput = it.filter { ch -> ch.isDigit() }.take(5) },
                                adbPairingPortInput = adbPairingPortInput,
                                onAdbPairingPortChange = { adbPairingPortInput = it.filter { ch -> ch.isDigit() }.take(5) },
                                adbPairingCodeInput = adbPairingCodeInput,
                                onAdbPairingCodeChange = { adbPairingCodeInput = it.filter { ch -> ch.isDigit() }.take(6) },
                                activeTransportLabel = activeTransportLabel,
                                tvModel = bridgeStatus.tvModel.ifBlank { directState.deviceBanner },
                                isBridgeConnected = effectiveRemoteConnected || bridgeStatus.reachable,
                                isBridgeAdbActive = bridgeReady,
                                isDirectConnected = directConnected,
                                isRefreshingBridge = isRefreshingBridge,
                                isPairingDirectAdb = isPairingDirectAdb,
                                isDirectConnecting = directState.status == AdbConnectionStatus.DISCOVERING,
                                isScanningMdns = isScanningMdns,
                                discoveredServices = discoveredServices,
                                directPairStatusMessage = directPairStatusMessage,
                                directPairSucceeded = directPairSucceeded,
                                statusFeedback = when {
                                    directState.status == AdbConnectionStatus.AWAITING_AUTHORIZATION -> "Approve USB Debugging prompt on TV"
                                    directState.status == AdbConnectionStatus.ERROR && directState.statusMessage.isNotBlank() -> directState.statusMessage
                                    bridgeReady -> "ADB enabled on TV"
                                    (effectiveRemoteConnected || bridgeStatus.reachable) && !bridgeStatus.tvAdbConnected -> "TV Bridge connected"
                                    bridgeStatus.message.isNotBlank() && !bridgeStatus.reachable -> bridgeStatus.message
                                    else -> ""
                                },
                                showDirectAdbPanel = showDirectAdbPanel,
                                showAdvancedDropdown = showAdvancedDropdown,
                                onToggleAdvancedDropdown = { showAdvancedDropdown = !showAdvancedDropdown },
                                onSelectDirectAdbFromMenu = {
                                    showAdvancedDropdown = false
                                    showDirectAdbPanel = true
                                },
                                onUseTvBridgeMode = {
                                    showDirectAdbPanel = false
                                    interactionMode = MobileAdbInteractionMode.TV_BRIDGE
                                    RnaAdbEngine.setMobileInteractionMode(context, MobileAdbInteractionMode.TV_BRIDGE)
                                },
                                directAdbIsModern = directAdbIsModern,
                                onSelectDirectAdbType = { isModern ->
                                    directAdbIsModern = isModern
                                    if (!isModern && adbPortInput.isBlank()) adbPortInput = "5555"
                                },
                                onOpenBridgePairing = {
                                    manualDisconnected = false
                                    showTvBridgePairingDialog = true
                                },
                                onRefreshBridge = {
                                    manualDisconnected = false
                                    refreshBridgeStatus(autoEnterWorkspace = true)
                                },
                                onPairDirectAdb = {
                                    val host = tvIpInput.trim()
                                    val pairPort = adbPairingPortInput.toIntOrNull() ?: 0
                                    val pairCode = adbPairingCodeInput.trim()
                                    scope.launch {
                                        isPairingDirectAdb = true
                                        directPairStatusMessage = ""
                                        directPairSucceeded = false
                                        val res = RnaAdbEngine.pairWirelessDebugging(context, host, pairPort, pairCode)
                                        isPairingDirectAdb = false
                                        directPairSucceeded = res.success
                                        directPairStatusMessage = if (res.success) res.output else res.error
                                    }
                                },
                                onConnectDirectAdb = {
                                    manualDisconnected = false
                                    val host = tvIpInput.trim()
                                    val port = adbPortInput.toIntOrNull() ?: 5555
                                    if (host.isBlank()) {
                                        Toast.makeText(context, "Enter device IP", Toast.LENGTH_SHORT).show()
                                    } else {
                                        interactionMode = MobileAdbInteractionMode.DIRECT_PHONE
                                        RnaAdbEngine.setMobileInteractionMode(context, MobileAdbInteractionMode.DIRECT_PHONE)
                                        scope.launch {
                                            RnaAdbEngine.connect(context, host, port, isLocalTv = false)
                                        }
                                    }
                                },
                                onScanMdns = {
                                    scope.launch {
                                        isScanningMdns = true
                                        discoveredServices = RnaAdbEngine.discoverWirelessAdbServices(context, 4_000L)
                                        isScanningMdns = false
                                    }
                                },
                                onSelectDiscovered = { svc ->
                                    tvIpInput = svc.host
                                    if (svc.isPairingService) {
                                        directAdbIsModern = true
                                        adbPairingPortInput = svc.port.toString()
                                    } else {
                                        adbPortInput = svc.port.toString()
                                    }
                                },
                                useAdbForRemote = useAdbForRemote,
                                onToggleAdbRemote = { enabled ->
                                    useAdbForRemote = enabled
                                    RnaAdbEngine.setMobileRemoteUsingAdb(context, enabled)
                                },
                                showSetupGuide = showSetupGuide,
                                onToggleGuide = { showSetupGuide = !showSetupGuide },
                                onDisconnectBridge = {
                                    manualDisconnected = true
                                    bridgeStatus = TvAdbBridgeStatus()
                                    RnaControllerNetworkBridge.disconnectPhoneFromTv()
                                },
                                onDisconnectDirectAdb = {
                                    scope.launch { RnaAdbEngine.disconnect() }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // App Action Dialog (from App Manager sub-window)
    val appToManage = selectedApp
    if (appToManage != null) {
        AlertDialog(
            onDismissRequest = { if (!isRunningAppAction) selectedApp = null },
            containerColor = palette.surface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Column {
                    Text(appToManage.label, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(appToManage.packageName, fontFamily = MonoFontFamily, fontSize = 11.sp, color = palette.accent)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    fun runAppOp(action: String, fallbackShell: String, needsAdb: Boolean = true) {
                        if (needsAdb && !requireAdbOrPrompt("$action ${appToManage.label}")) {
                            selectedApp = null
                            return
                        }
                        scope.launch {
                            isRunningAppAction = true
                            val ip = tvIpInput.trim()
                            val res = if (ip.isNotBlank() && (tvAppReachable || useBridgeActive)) {
                                RnaControllerNetworkBridge.performTvAppActionViaBridge(ip, appToManage.packageName, action, appToManage.isSystem)
                            } else {
                                runAdbShellRouted(fallbackShell)
                            }
                            isRunningAppAction = false
                            selectedApp = null
                            Toast.makeText(
                                context,
                                if (res.success) "Done" else res.error.ifBlank { "Action failed" },
                                Toast.LENGTH_SHORT
                            ).show()
                            loadTvApps()
                        }
                    }

                    AdbDialogActionRow(
                        palette = palette,
                        icon = Icons.Default.PlayArrow,
                        label = "Launch App",
                        tint = EmeraldSuccess
                    ) {
                        runAppOp("LAUNCH", "monkey -p ${appToManage.packageName} -c android.intent.category.LEANBACK_LAUNCHER 1 || monkey -p ${appToManage.packageName} 1", needsAdb = false)
                    }

                    if (appToManage.isEnabled) {
                        AdbDialogActionRow(
                            palette = palette,
                            icon = Icons.Default.StopCircle,
                            label = "Disable App (ADB)",
                            tint = Color(0xFFF59E0B)
                        ) {
                            runAppOp("DISABLE", "pm disable-user --user 0 ${appToManage.packageName}", needsAdb = true)
                        }
                    } else {
                        AdbDialogActionRow(
                            palette = palette,
                            icon = Icons.Default.PlayArrow,
                            label = "Enable App (ADB)",
                            tint = EmeraldSuccess
                        ) {
                            runAppOp("ENABLE", "pm enable --user 0 ${appToManage.packageName}", needsAdb = true)
                        }
                    }

                    AdbDialogActionRow(
                        palette = palette,
                        icon = Icons.Default.Close,
                        label = "Force Stop (ADB)",
                        tint = palette.accent
                    ) {
                        runAppOp("FORCE_STOP", "am force-stop ${appToManage.packageName}", needsAdb = true)
                    }

                    AdbDialogActionRow(
                        palette = palette,
                        icon = Icons.Default.Delete,
                        label = if (appToManage.isSystem) "Uninstall User 0 (ADB)" else "Uninstall App (ADB)",
                        tint = palette.danger
                    ) {
                        val cmd = if (appToManage.isSystem) "pm uninstall -k --user 0 ${appToManage.packageName}" else "pm uninstall ${appToManage.packageName}"
                        runAppOp("UNINSTALL", cmd, needsAdb = true)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { if (!isRunningAppAction) selectedApp = null }) {
                    Text("Close", color = palette.textSecondary)
                }
            }
        )
    }

    if (showTvBridgePairingDialog) {
        RnaTvBridgePairingDialog(
            palette = palette,
            initialTvIp = tvIpInput,
            onDismiss = { showTvBridgePairingDialog = false },
            onConnected = { connectedIp ->
                showTvBridgePairingDialog = false
                manualDisconnected = false
                interactionMode = MobileAdbInteractionMode.TV_BRIDGE
                RnaAdbEngine.setMobileInteractionMode(context, MobileAdbInteractionMode.TV_BRIDGE)
                if (connectedIp.isNotBlank()) {
                    tvIpInput = connectedIp
                }
                refreshBridgeStatus(autoEnterWorkspace = true)
            }
        )
    }

    val pendingAdbFeature = adbRequiredPromptFeature
    if (pendingAdbFeature != null) {
        AlertDialog(
            onDismissRequest = { adbRequiredPromptFeature = null },
            containerColor = palette.surface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text("Connection Required", fontWeight = FontWeight.Bold) },
            text = { Text("$pendingAdbFeature requires TV Bridge with ADB enabled.") },
            confirmButton = {
                Button(
                    onClick = {
                        adbRequiredPromptFeature = null
                        if (!effectiveRemoteConnected && !bridgeStatus.reachable) {
                            showTvBridgePairingDialog = true
                        } else {
                            activeToolWindow = null
                            activeTab = MobileAdbWorkspaceTab.SETTINGS
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Text(
                        if (!effectiveRemoteConnected && !bridgeStatus.reachable) "Connect" else "Open Setup",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { adbRequiredPromptFeature = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }

    if (showRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showRebootConfirm = false },
            containerColor = palette.surface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text("Reboot TV?", fontWeight = FontWeight.Bold) },
            text = { Text("Your Android TV will restart immediately.") },
            confirmButton = {
                Button(
                    onClick = {
                        showRebootConfirm = false
                        scope.launch { runAdbShellRouted("reboot") }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = Color.White)
                ) {
                    Text("Reboot")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRebootConfirm = false }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }

    if (showManageAiDialog) {
        com.frostysys.ui.tv.ManageAiProvidersDialog(
            context = context,
            isMobileCompanion = isTvCompanionConnected || tvAppReachable,
            onActionToTv = { action, onDone ->
                RnaControllerNetworkBridge.sendManageAiActionFromPhone(action, onDone)
            },
            onRefreshSnapshot = { onDone ->
                RnaControllerNetworkBridge.fetchAiStateFromTv(onDone)
            },
            onOpenAddAiApi = {
                showManageAiDialog = false
                showAddAiApiDialog = true
            },
            onDismiss = { showManageAiDialog = false }
        )
    }

    if (showAddAiApiDialog) {
        com.frostysys.ui.tv.AddAiApiDialog(
            context = context,
            isMobileCompanion = isTvCompanionConnected || tvAppReachable,
            onSendConfigToTv = { payload ->
                RnaControllerNetworkBridge.sendAiApiConfigFromPhone(payload)
            },
            onDismiss = { showAddAiApiDialog = false }
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// TAB 1: TOOLS GRID (Opens dedicated sub-windows)
// ══════════════════════════════════════════════════════════════════════════════

@Composable
private fun MobileToolsGridTab(
    palette: MobilePalette,
    isRecordingTv: Boolean,
    recordElapsedSec: Int,
    onOpenTool: (MobileAdbToolWindow) -> Unit
) {
    val rows = remember { MobileAdbToolWindow.entries.chunked(2) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isRecordingTv) {
            Surface(
                onClick = { onOpenTool(MobileAdbToolWindow.SCREEN_RECORD) },
                shape = RoundedCornerShape(16.dp),
                color = palette.danger.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.FiberManualRecord, contentDescription = null, tint = palette.danger, modifier = Modifier.size(14.dp))
                        Text("Recording TV", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Text(
                        text = formatTimerMmSs(recordElapsedSec),
                        color = palette.danger,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { tool ->
                    val isLiveRec = tool == MobileAdbToolWindow.SCREEN_RECORD && isRecordingTv
                    val iconTint = when (tool) {
                        MobileAdbToolWindow.SCREEN_RECORD -> if (isLiveRec) palette.danger else Color(0xFFEF4444)
                        MobileAdbToolWindow.INSTALL_APK -> EmeraldSuccess
                        MobileAdbToolWindow.SCREENSHOT -> Color(0xFF38BDF8)
                        MobileAdbToolWindow.APP_MANAGER -> Color(0xFFA78BFA)
                        MobileAdbToolWindow.ADB_REMOTE -> Color(0xFFF59E0B)
                        MobileAdbToolWindow.MANAGE_AI -> Color(0xFF22C55E)
                        MobileAdbToolWindow.ADD_AI_API -> Color(0xFFC084FC)
                        MobileAdbToolWindow.BACKUP_RESTORE -> Color(0xFF38BDF8)
                        MobileAdbToolWindow.PUSH_SYNC -> Color(0xFFF59E0B)
                        MobileAdbToolWindow.SEND_FILE -> palette.accent
                    }
                    Surface(
                        onClick = { onOpenTool(tool) },
                        shape = RoundedCornerShape(20.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, if (isLiveRec) palette.danger else palette.border),
                        modifier = Modifier
                            .weight(1f)
                            .height(124.dp)
                            .testTag("mobile_adb_tool_${tool.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(iconTint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = tool.title,
                                    tint = iconTint,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            Text(
                                text = if (isLiveRec) "Recording ${formatTimerMmSs(recordElapsedSec)}" else tool.title,
                                color = if (isLiveRec) palette.danger else palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// DEDICATED TOOL SUB-WINDOWS
// ══════════════════════════════════════════════════════════════════════════════

@Composable
private fun MobileFileTransferWindow(
    palette: MobilePalette,
    isApk: Boolean,
    isTransferring: Boolean,
    transferLabel: String,
    transferProgress: Float,
    lastResult: String?,
    onPick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(22.dp))
                .background((if (isApk) EmeraldSuccess else palette.accent).copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isApk) Icons.Default.InstallMobile else Icons.Default.CloudUpload,
                contentDescription = null,
                tint = if (isApk) EmeraldSuccess else palette.accent,
                modifier = Modifier.size(34.dp)
            )
        }
        Text(
            text = if (isApk) "Install APK on TV" else "Send File to TV Downloads",
            color = palette.textPrimary,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp
        )

        if (isTransferring) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(transferLabel, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    LinearProgressIndicator(
                        progress = { transferProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = if (isApk) EmeraldSuccess else palette.accent,
                        trackColor = palette.surfaceElevated,
                        strokeCap = StrokeCap.Round
                    )
                    Text("${(transferProgress * 100).toInt()}%", color = palette.textSecondary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                }
            }
        } else {
            Button(
                onClick = onPick,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isApk) EmeraldSuccess else palette.accent,
                    contentColor = Color(0xFF041019)
                ),
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag(if (isApk) "mobile_adb_pick_apk_btn" else "mobile_adb_pick_file_btn")
            ) {
                Icon(if (isApk) Icons.Default.InstallMobile else Icons.Default.CloudUpload, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(if (isApk) "Select APK File" else "Select File", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        if (!lastResult.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = lastResult,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
private fun MobileScreenshotWindow(
    palette: MobilePalette,
    isCapturing: Boolean,
    bitmap: ImageBitmap?,
    hasBytes: Boolean,
    onCapture: () -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                when {
                    isCapturing -> CircularProgressIndicator(color = palette.accent)
                    bitmap != null -> Image(
                        bitmap = bitmap,
                        contentDescription = "TV Screenshot",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    else -> Icon(Icons.Default.CameraAlt, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(42.dp))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onCapture,
                enabled = !isCapturing,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                modifier = Modifier.weight(1f).height(52.dp).testTag("mobile_adb_capture_shot_btn")
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Capture", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onSave,
                enabled = hasBytes && !isCapturing,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.weight(1f).height(52.dp).testTag("mobile_adb_save_shot_btn")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save", color = palette.textPrimary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MobileScreenRecordWindow(
    palette: MobilePalette,
    isRecording: Boolean,
    isStopping: Boolean,
    elapsedSec: Int,
    downloadProgress: Float,
    lastSavedName: String?,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .size(86.dp)
                .clip(CircleShape)
                .background(if (isRecording) palette.danger.copy(alpha = 0.18f) else palette.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isRecording) Icons.Default.FiberManualRecord else Icons.Default.Videocam,
                contentDescription = "Screen Record",
                tint = if (isRecording) palette.danger else palette.accent,
                modifier = Modifier.size(40.dp)
            )
        }

        if (isRecording) {
            Text(
                text = formatTimerMmSs(elapsedSec),
                color = palette.danger,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 36.sp
            )
        } else {
            Text(
                text = if (isStopping) "Saving recording to phone..." else "TV Screen Recording",
                color = palette.textPrimary,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }

        if (isStopping) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Transferring MP4 to Phone...", color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    LinearProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = palette.accent,
                        trackColor = palette.surfaceElevated,
                        strokeCap = StrokeCap.Round
                    )
                    Text("${(downloadProgress * 100).toInt()}%", color = palette.textSecondary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                }
            }
        } else if (isRecording) {
            Button(
                onClick = onStop,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("mobile_adb_stop_record_btn")
            ) {
                Icon(Icons.Default.StopCircle, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Stop & Save to Phone", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        } else {
            Button(
                onClick = onStart,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("mobile_adb_start_record_btn")
            ) {
                Icon(Icons.Default.FiberManualRecord, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Start Recording", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        if (!lastSavedName.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = EmeraldSuccess.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Saved: Movies/RNA_TV/$lastSavedName",
                    color = EmeraldSuccess,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
private fun MobileAppsManagerWindow(
    palette: MobilePalette,
    apps: List<BridgeTvAppInfo>,
    isLoading: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    filterIndex: Int,
    onFilterChange: (Int) -> Unit,
    onSelectApp: (BridgeTvAppInfo) -> Unit
) {
    val filtered = remember(apps, searchQuery, filterIndex) {
        val q = searchQuery.trim().lowercase()
        apps.filter { app ->
            val matchFilter = when (filterIndex) {
                1 -> !app.isSystem
                2 -> app.isSystem
                3 -> !app.isEnabled
                else -> true
            }
            val matchQuery = q.isBlank() || app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.textSecondary) },
            placeholder = { Text("Search apps...", fontSize = 13.sp) },
            modifier = Modifier.fillMaxWidth().testTag("mobile_adb_apps_search"),
            colors = adbTextFieldColors(palette)
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "User", "System", "Disabled").forEachIndexed { idx, label ->
                val selected = filterIndex == idx
                Surface(
                    onClick = { onFilterChange(idx) },
                    shape = RoundedCornerShape(50),
                    color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.surface,
                    border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                    modifier = Modifier.height(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                        Text(
                            text = label,
                            color = if (selected) palette.accent else palette.textSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        if (isLoading && apps.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    Surface(
                        onClick = { onSelectApp(app) },
                        shape = RoundedCornerShape(14.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = app.packageName,
                                    color = palette.textSecondary,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!app.isEnabled) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFF59E0B).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "DISABLED",
                                        color = Color(0xFFF59E0B),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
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

@Composable
private fun MobileAdbRemoteWindow(
    palette: MobilePalette,
    quickText: String,
    onQuickTextChange: (String) -> Unit,
    onKey: (Int) -> Unit,
    onSendText: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // D-Pad cluster
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RemoteCircleBtn(palette, Icons.Default.KeyboardArrowUp, "Up") { onKey(KeyEvent.KEYCODE_DPAD_UP) }
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RemoteCircleBtn(palette, Icons.Default.KeyboardArrowLeft, "Left") { onKey(KeyEvent.KEYCODE_DPAD_LEFT) }
                Surface(
                    onClick = { onKey(KeyEvent.KEYCODE_DPAD_CENTER) },
                    shape = CircleShape,
                    color = palette.accent,
                    modifier = Modifier.size(68.dp).testTag("mobile_adb_remote_ok")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("OK", color = palette.onAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
                RemoteCircleBtn(palette, Icons.Default.KeyboardArrowRight, "Right") { onKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
            }
            RemoteCircleBtn(palette, Icons.Default.KeyboardArrowDown, "Down") { onKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        }

        // System nav row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RemotePillBtn(palette, Icons.AutoMirrored.Filled.ArrowBack, "Back") { onKey(KeyEvent.KEYCODE_BACK) }
            RemotePillBtn(palette, Icons.Default.Home, "Home") { onKey(KeyEvent.KEYCODE_HOME) }
            RemotePillBtn(palette, Icons.Default.PowerSettingsNew, "Power", tint = palette.danger) { onKey(KeyEvent.KEYCODE_POWER) }
        }

        // Volume row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RemotePillBtn(palette, Icons.Default.VolumeDown, "Vol -") { onKey(KeyEvent.KEYCODE_VOLUME_DOWN) }
            RemotePillBtn(palette, Icons.Default.VolumeOff, "Mute") { onKey(KeyEvent.KEYCODE_VOLUME_MUTE) }
            RemotePillBtn(palette, Icons.Default.VolumeUp, "Vol +") { onKey(KeyEvent.KEYCODE_VOLUME_UP) }
        }

        // Text input
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = quickText,
                onValueChange = onQuickTextChange,
                singleLine = true,
                placeholder = { Text("Type text on TV...", fontSize = 13.sp) },
                modifier = Modifier.weight(1f),
                colors = adbTextFieldColors(palette)
            )
            Surface(
                onClick = { onSendText(quickText) },
                shape = RoundedCornerShape(14.dp),
                color = palette.accent,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = palette.onAccent)
                }
            }
        }
    }
}

@Composable
private fun RemoteCircleBtn(palette: MobilePalette, icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.size(58.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = palette.textPrimary, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun RemotePillBtn(palette: MobilePalette, icon: ImageVector, label: String, tint: Color = palette.textPrimary, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Text(label, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// TAB 2: SHELL & CONVERSATIONAL AI AGENT
// ══════════════════════════════════════════════════════════════════════════════

@Composable
private fun MobileShellAndAiTab(
    palette: MobilePalette,
    subMode: Int,
    onSubModeChange: (Int) -> Unit,
    agentMessages: List<AdbAgentMessage>,
    agentInput: String,
    onAgentInputChange: (String) -> Unit,
    isAgentWorking: Boolean,
    agentStatusText: String,
    onSendAgent: (String) -> Unit,
    onNewChat: () -> Unit,
    shellInput: String,
    onShellInputChange: (String) -> Unit,
    shellOutput: String,
    isRunningShell: Boolean,
    onRunShell: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Segmented toggle: AI Agent vs Raw Shell
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { onSubModeChange(0) },
                shape = RoundedCornerShape(12.dp),
                color = if (subMode == 0) palette.accent.copy(alpha = 0.16f) else palette.surface,
                border = BorderStroke(1.dp, if (subMode == 0) palette.accent else palette.border),
                modifier = Modifier.weight(1f).height(42.dp).testTag("mobile_adb_submode_ai")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = if (subMode == 0) palette.accent else palette.textSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("AI Agent", color = if (subMode == 0) palette.accent else palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            Surface(
                onClick = { onSubModeChange(1) },
                shape = RoundedCornerShape(12.dp),
                color = if (subMode == 1) palette.accent.copy(alpha = 0.16f) else palette.surface,
                border = BorderStroke(1.dp, if (subMode == 1) palette.accent else palette.border),
                modifier = Modifier.weight(1f).height(42.dp).testTag("mobile_adb_submode_shell")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Terminal, contentDescription = null, tint = if (subMode == 1) palette.accent else palette.textSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Shell", color = if (subMode == 1) palette.accent else palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            if (subMode == 0 && agentMessages.isNotEmpty()) {
                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier.size(42.dp).testTag("mobile_adb_agent_new_chat")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "New Chat", tint = palette.textSecondary)
                }
            }
        }

        if (subMode == 0) {
            // Conversational ADB Agent
            val listState = rememberLazyListState()
            LaunchedEffect(agentMessages.size, isAgentWorking) {
                if (agentMessages.isNotEmpty()) {
                    listState.animateScrollToItem(agentMessages.lastIndex)
                }
            }

            if (agentMessages.isEmpty()) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Spacer(Modifier.height(6.dp))
                    RnaAdbAiAssistant.agentStarterPrompts.forEach { starter ->
                        Surface(
                            onClick = { onSendAgent(starter) },
                            shape = RoundedCornerShape(14.dp),
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                Text(starter, color = palette.textPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(agentMessages, key = { it.id }) { msg ->
                        when (msg.role) {
                            AdbAgentRole.USER -> {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                                        color = palette.accent.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.4f)),
                                        modifier = Modifier.widthIn(max = 310.dp)
                                    ) {
                                        Text(
                                            text = msg.text,
                                            color = palette.textPrimary,
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                                        )
                                    }
                                }
                            }
                            AdbAgentRole.TOOL_EXEC -> {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF0A101B),
                                    border = BorderStroke(1.dp, if (!msg.isError) EmeraldSuccess.copy(alpha = 0.45f) else palette.danger.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(11.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "$ ${msg.command}",
                                            color = if (!msg.isError) EmeraldSuccess else palette.danger,
                                            fontFamily = MonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (msg.commandOutput.isNotBlank()) {
                                            Text(
                                                text = msg.commandOutput.take(900),
                                                color = Color(0xFFCBD5E1),
                                                fontFamily = MonoFontFamily,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                            AdbAgentRole.ASSISTANT -> {
                                Surface(
                                    shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
                                    color = palette.surface,
                                    border = BorderStroke(1.dp, palette.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    RnaMarkdownBlockView(
                                        markdown = msg.text,
                                        textColor = palette.textPrimary,
                                        headingColor = palette.textPrimary,
                                        accentColor = palette.accent,
                                        codeBgColor = palette.surfaceElevated,
                                        codeTextColor = palette.textPrimary,
                                        codeBorderColor = palette.border,
                                        inlineCodeBgColor = palette.surfaceElevated,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        blockSpacing = 6.dp,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (isAgentWorking) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                                Text(agentStatusText.ifBlank { "Working..." }, color = palette.accent, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Agent prompt input bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = agentInput,
                    onValueChange = onAgentInputChange,
                    singleLine = true,
                    placeholder = { Text("Describe what to run or modify...", fontSize = 13.sp) },
                    modifier = Modifier.weight(1f).testTag("mobile_adb_agent_input"),
                    colors = adbTextFieldColors(palette)
                )
                Surface(
                    onClick = { onSendAgent(agentInput) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (agentInput.isNotBlank() && !isAgentWorking) palette.accent else palette.surfaceElevated,
                    modifier = Modifier.size(52.dp).testTag("mobile_adb_agent_send_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = if (agentInput.isNotBlank() && !isAgentWorking) palette.onAccent else palette.textMuted
                        )
                    }
                }
            }
        } else {
            // Raw Shell
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "Model" to "getprop ro.product.model",
                    "Storage" to "df -h /data",
                    "RAM" to "free -m",
                    "IP" to "ip route"
                ).forEach { (label, cmd) ->
                    Surface(
                        onClick = { onRunShell(cmd) },
                        shape = RoundedCornerShape(50),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF070C15),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Text(
                    text = shellOutput.ifBlank { "$ _" },
                    color = EmeraldSuccess,
                    fontFamily = MonoFontFamily,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = shellInput,
                    onValueChange = onShellInputChange,
                    singleLine = true,
                    placeholder = { Text("Enter shell command...", fontSize = 13.sp) },
                    modifier = Modifier.weight(1f).testTag("mobile_adb_shell_input"),
                    colors = adbTextFieldColors(palette)
                )
                Surface(
                    onClick = {
                        val c = shellInput.trim()
                        if (c.isNotBlank() && !isRunningShell) {
                            onShellInputChange("")
                            onRunShell(c)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = palette.accent,
                    modifier = Modifier.size(52.dp).testTag("mobile_adb_shell_run_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isRunningShell) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.onAccent)
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Run", tint = palette.onAccent)
                        }
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// TAB 3: SYSTEM TWEAKS
// ══════════════════════════════════════════════════════════════════════════════

@Composable
private fun MobileSystemTab(
    palette: MobilePalette,
    isRunning: Boolean,
    onRunCmd: (String, String) -> Unit,
    onRequestReboot: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SystemControlCard(palette = palette, title = "Default Home Launcher") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onRunCmd("RNA. TV Home", "cmd package set-home-activity com.frostysys.rnatv/com.frostysys.MainActivity") },
                    enabled = !isRunning,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Text("Set RNA. TV", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = { onRunCmd("Stock Home", "pm enable com.google.android.tvlauncher || pm enable com.google.android.apps.tv.launcherx") },
                    enabled = !isRunning,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Text("Restore Stock", color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }

        SystemControlCard(palette = palette, title = "Animation Speed") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("0x" to "0", "0.5x" to "0.5", "1x" to "1").forEach { (label, scale) ->
                    OutlinedButton(
                        onClick = {
                            onRunCmd(
                                "Animations $label",
                                "settings put global window_animation_scale $scale && settings put global transition_animation_scale $scale && settings put global animator_duration_scale $scale"
                            )
                        },
                        enabled = !isRunning,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Text(label, color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        SystemControlCard(palette = palette, title = "Display Density (DPI)") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("240" to "wm density 240", "320" to "wm density 320", "Reset" to "wm density reset").forEach { (label, cmd) ->
                    OutlinedButton(
                        onClick = { onRunCmd("DPI $label", cmd) },
                        enabled = !isRunning,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Text(label, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onRunCmd("Trim Caches", "pm trim-caches 999999999999") },
                enabled = !isRunning,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Icon(Icons.Default.CleaningServices, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Trim Cache", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onRequestReboot,
                enabled = !isRunning,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = Color.White),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reboot TV", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SystemControlCard(
    palette: MobilePalette,
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            content()
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// TAB 4: SETTINGS TAB
// ══════════════════════════════════════════════════════════════════════════════

@Composable
private fun MobileSettingsTab(
    palette: MobilePalette,
    tvIpInput: String,
    onTvIpChange: (String) -> Unit,
    adbPortInput: String,
    onAdbPortChange: (String) -> Unit,
    adbPairingPortInput: String,
    onAdbPairingPortChange: (String) -> Unit,
    adbPairingCodeInput: String,
    onAdbPairingCodeChange: (String) -> Unit,
    activeTransportLabel: String,
    tvModel: String,
    isBridgeConnected: Boolean,
    isBridgeAdbActive: Boolean,
    isDirectConnected: Boolean,
    isRefreshingBridge: Boolean,
    isPairingDirectAdb: Boolean,
    isDirectConnecting: Boolean,
    isScanningMdns: Boolean,
    discoveredServices: List<DiscoveredAdbService>,
    directPairStatusMessage: String,
    directPairSucceeded: Boolean,
    statusFeedback: String,
    showDirectAdbPanel: Boolean,
    showAdvancedDropdown: Boolean,
    onToggleAdvancedDropdown: () -> Unit,
    onSelectDirectAdbFromMenu: () -> Unit,
    onUseTvBridgeMode: () -> Unit,
    directAdbIsModern: Boolean,
    onSelectDirectAdbType: (Boolean) -> Unit,
    onOpenBridgePairing: () -> Unit,
    onRefreshBridge: () -> Unit,
    onPairDirectAdb: () -> Unit,
    onConnectDirectAdb: () -> Unit,
    onScanMdns: () -> Unit,
    onSelectDiscovered: (DiscoveredAdbService) -> Unit,
    useAdbForRemote: Boolean,
    onToggleAdbRemote: (Boolean) -> Unit,
    showSetupGuide: Boolean,
    onToggleGuide: () -> Unit,
    onDisconnectBridge: () -> Unit,
    onDisconnectDirectAdb: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Primary card: TV Bridge only
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("TV Bridge", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        text = listOfNotNull(
                            activeTransportLabel,
                            tvModel.ifBlank { null }
                        ).joinToString(" • "),
                        color = if (isBridgeConnected || isDirectConnected) EmeraldSuccess else palette.accent,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp
                    )
                }

                if (tvIpInput.isNotBlank()) {
                    Text(
                        text = tvIpInput,
                        color = palette.textSecondary,
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenBridgePairing,
                        enabled = !isRefreshingBridge,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                        modifier = Modifier.weight(1.4f).height(48.dp).testTag("tools_bridge_connect_btn")
                    ) {
                        if (isRefreshingBridge) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.onAccent)
                        } else {
                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(if (isBridgeConnected) "Reconnect" else "Connect", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    if (isBridgeConnected) {
                        OutlinedButton(
                            onClick = onRefreshBridge,
                            enabled = !isRefreshingBridge,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.weight(0.9f).height(48.dp).testTag("tools_bridge_refresh_btn")
                        ) {
                            Text("Refresh", color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }

                if (statusFeedback.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.surfaceElevated,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusFeedback,
                            color = if (isBridgeAdbActive) EmeraldSuccess else palette.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                if (isBridgeConnected) {
                    OutlinedButton(
                        onClick = onDisconnectBridge,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tools_bridge_disconnect_btn")
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, tint = palette.danger, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Disconnect TV Bridge", color = palette.danger, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        // Use ADB for TV Remote switch
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Use ADB for TV Remote", color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Switch(
                    checked = useAdbForRemote,
                    onCheckedChange = onToggleAdbRemote,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent)
                )
            }
        }

        // Advanced Dropdown Button -> Direct ADB (not recommended)
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onToggleAdvancedDropdown,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tools_advanced_dropdown_btn")
            ) {
                Text("Advanced", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Advanced options", tint = palette.textSecondary)
            }
            DropdownMenu(
                expanded = showAdvancedDropdown,
                onDismissRequest = onToggleAdvancedDropdown
            ) {
                DropdownMenuItem(
                    text = { Text("Direct ADB (not recommended)") },
                    onClick = onSelectDirectAdbFromMenu,
                    modifier = Modifier.testTag("tools_advanced_direct_adb_item")
                )
                if (showDirectAdbPanel) {
                    DropdownMenuItem(
                        text = { Text("Use TV Bridge") },
                        onClick = {
                            onToggleAdvancedDropdown()
                            onUseTvBridgeMode()
                        }
                    )
                }
            }
        }

        // Direct ADB expanded section
        if (showDirectAdbPanel) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth().testTag("tools_direct_adb_panel")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Direct ADB", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (isDirectConnected) {
                            Text("CONNECTED", color = EmeraldSuccess, fontFamily = MonoFontFamily, fontSize = 11.sp)
                        }
                    }

                    // Device type selector: Android 11+/13+ TV vs Legacy
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(
                            true to "Android 11+ / TV 13+",
                            false to "Older Android"
                        ).forEach { (isModern, label) ->
                            val selected = directAdbIsModern == isModern
                            Surface(
                                onClick = { onSelectDirectAdbType(isModern) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.surfaceElevated,
                                border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                    Text(
                                        text = label,
                                        color = if (selected) palette.accent else palette.textPrimary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = tvIpInput,
                        onValueChange = onTvIpChange,
                        singleLine = true,
                        label = { Text("IP Address", fontSize = 12.sp) },
                        placeholder = { Text("192.168.1.50", fontSize = 13.sp) },
                        modifier = Modifier.fillMaxWidth().testTag("mobile_adb_ip_input"),
                        colors = adbTextFieldColors(palette)
                    )

                    if (directAdbIsModern) {
                        // Step 1: Pair (IP + Pairing Port + 6-digit Pairing Code)
                        Text("1. Pair", color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = adbPairingPortInput,
                                onValueChange = onAdbPairingPortChange,
                                singleLine = true,
                                label = { Text("Pairing Port", fontSize = 12.sp) },
                                modifier = Modifier.weight(1f).testTag("mobile_adb_pairing_port_input"),
                                colors = adbTextFieldColors(palette)
                            )
                            OutlinedTextField(
                                value = adbPairingCodeInput,
                                onValueChange = onAdbPairingCodeChange,
                                singleLine = true,
                                label = { Text("6-Digit Code", fontSize = 12.sp) },
                                modifier = Modifier.weight(1f).testTag("mobile_adb_pairing_code_input"),
                                colors = adbTextFieldColors(palette)
                            )
                        }

                        Button(
                            onClick = onPairDirectAdb,
                            enabled = !isPairingDirectAdb && tvIpInput.isNotBlank() && adbPairingPortInput.isNotBlank() && adbPairingCodeInput.length == 6,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.surfaceElevated, contentColor = palette.textPrimary),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mobile_adb_pair_btn")
                        ) {
                            if (isPairingDirectAdb) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Pair", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        if (directPairStatusMessage.isNotBlank()) {
                            Text(
                                text = directPairStatusMessage,
                                color = if (directPairSucceeded) EmeraldSuccess else palette.danger,
                                fontSize = 12.sp
                            )
                        }

                        HorizontalDivider(color = palette.border)
                        Text("2. Connect", color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }

                    OutlinedTextField(
                        value = adbPortInput,
                        onValueChange = onAdbPortChange,
                        singleLine = true,
                        label = { Text("Connection Port", fontSize = 12.sp) },
                        placeholder = { Text(if (directAdbIsModern) "e.g. 37123" else "5555", fontSize = 13.sp) },
                        modifier = Modifier.fillMaxWidth().testTag("mobile_adb_port_input"),
                        colors = adbTextFieldColors(palette)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onConnectDirectAdb,
                            enabled = !isDirectConnecting && tvIpInput.isNotBlank() && adbPortInput.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                            modifier = Modifier.weight(1.4f).height(48.dp).testTag("mobile_adb_connect_direct_btn")
                        ) {
                            if (isDirectConnecting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.onAccent)
                            } else {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(if (isDirectConnected) "Reconnect" else "Connect", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = onScanMdns,
                            enabled = !isScanningMdns,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.weight(0.9f).height(48.dp).testTag("mobile_adb_scan_btn")
                        ) {
                            if (isScanningMdns) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                            } else {
                                Icon(Icons.Default.WifiFind, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Scan", color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }

                    if (isDirectConnected) {
                        Button(
                            onClick = onDisconnectDirectAdb,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mobile_adb_disconnect_btn")
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Disconnect Direct ADB", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (discoveredServices.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Discovered Services", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        discoveredServices.forEach { svc ->
                            Surface(
                                onClick = { onSelectDiscovered(svc) },
                                shape = RoundedCornerShape(12.dp),
                                color = palette.surfaceElevated,
                                border = BorderStroke(1.dp, palette.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = if (svc.isPairingService) "Pairing • ${svc.serviceName}" else svc.serviceName,
                                            color = palette.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                        Text("${svc.host}:${svc.port}", color = palette.accent, fontFamily = MonoFontFamily, fontSize = 11.sp)
                                    }
                                    Icon(Icons.Default.Link, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onToggleGuide,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Default.HelpOutline, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (showSetupGuide) "Hide Setup Guide" else "Setup Guide", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
        }

        if (showSetupGuide) {
            AdbSetupGuideCard(palette = palette)
        }
    }
}

@Composable
private fun AdbSetupGuideCard(palette: MobilePalette) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Setup Steps", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("1. On TV: Settings → Device Preferences → About → click Build 7 times.", color = palette.textSecondary, fontSize = 12.sp)
            Text("2. Open Developer Options → enable USB Debugging (and Wireless Debugging on Android 11+).", color = palette.textSecondary, fontSize = 12.sp)
            Text("3. Connect ADB Tools on TV for TV Bridge, or connect directly via IP:Port.", color = palette.textSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun AdbDialogActionRow(
    palette: MobilePalette,
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = palette.surfaceElevated,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
            Text(label, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun adbTextFieldColors(palette: MobilePalette) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = palette.textPrimary,
    unfocusedTextColor = palette.textPrimary,
    focusedBorderColor = palette.accent,
    unfocusedBorderColor = palette.border,
    cursorColor = palette.accent,
    focusedLabelColor = palette.accent,
    unfocusedLabelColor = palette.textSecondary
)

private fun formatTimerMmSs(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}

private fun queryUriMeta(context: Context, uri: Uri): Pair<String, Long> {
    var name = ""
    var size = -1L
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = c.getString(nameIdx).orEmpty()
                if (sizeIdx >= 0) size = c.getLong(sizeIdx)
            }
        }
    }
    if (size <= 0L) {
        runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length > 0L) size = afd.length
            }
        }
    }
    return name to size
}

private suspend fun savePngToPhoneGallery(context: Context, pngBytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
    val fileName = "RNA_TV_${System.currentTimeMillis()}.png"
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/RNA_TV")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
            resolver.openOutputStream(uri)?.use { out ->
                out.write(pngBytes)
                out.flush()
            } ?: return@withContext false
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "RNA_TV")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { it.write(pngBytes) }
            true
        }
    } catch (_: Exception) {
        false
    }
}

private suspend fun saveMp4ToPhoneMovies(context: Context, sourceMp4: File): String? = withContext(Dispatchers.IO) {
    val fileName = "RNA_TV_${System.currentTimeMillis()}.mp4"
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/RNA_TV")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceMp4).use { fis -> fis.copyTo(out, 32 * 1024) }
                out.flush()
            } ?: return@withContext null
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            fileName
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "RNA_TV")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            FileInputStream(sourceMp4).use { fis ->
                FileOutputStream(outFile).use { fos -> fis.copyTo(fos, 32 * 1024) }
            }
            fileName
        }
    } catch (_: Exception) {
        null
    }
}
