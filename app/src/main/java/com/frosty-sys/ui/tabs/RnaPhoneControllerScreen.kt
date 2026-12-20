package com.frostysys.ui.tabs

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.frostysys.ui.tv.PerfAnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Canvas
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.R
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.BodyFontFamily
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MonoFontFamily
import com.frostysys.ui.theme.VioletSecondary
import com.frostysys.ui.tv.ExportedTvAppInfo
import com.frostysys.ui.tv.RnaControllerNetworkBridge
import com.frostysys.ui.tv.XboxButtonBits
import com.frostysys.ui.wizard.decodeDataUriToImageBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

private const val PREF_SAVED_REMOTE_SHORTCUT_PKGS = "rna_phone_remote_shortcut_pkgs"
private const val PREF_XBOX_PPSSPP_MODE = "rna_xbox_ppsspp_mode_v1"

@Composable
fun RnaPhoneControllerModal(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val prefs = remember {
        context.getSharedPreferences("rna_controller_prefs", Context.MODE_PRIVATE)
    }

    val isConnected by RnaControllerNetworkBridge.phoneConnectedState.collectAsState()
    val assignedSlot by RnaControllerNetworkBridge.phoneAssignedSlot.collectAsState()
    val statusMsg by RnaControllerNetworkBridge.phoneConnectionStatusMessage.collectAsState()
    val tvVolumePercent by RnaControllerNetworkBridge.phoneTvVolumePercent.collectAsState()
    val availableTvApps by RnaControllerNetworkBridge.phoneAvailableTvApps.collectAsState()

    // Mode: "REMOTE" (Portrait Material 3 Remote) vs "CONTROLLER" (Landscape Xbox / PSP Controller)
    var currentMode by remember { mutableStateOf("REMOTE") }
    var showModeDropdown by remember { mutableStateOf(false) }
    var isControllerFullscreen by remember { mutableStateOf(false) }
    val defaultPpssppOn = remember { prefs.getBoolean(PREF_XBOX_PPSSPP_MODE, false) }
    val defaultSimplePspUiOnPpsspp = remember {
        prefs.getBoolean(RnaControllerNetworkBridge.PREF_PSP_SIMPLE_UI_DEFAULT_ON_PPSSPP, false)
    }
    var isPpssppMode by remember {
        mutableStateOf(defaultPpssppOn)
    }
    var isPspLayoutActive by remember {
        mutableStateOf(
            defaultPpssppOn && (
                defaultSimplePspUiOnPpsspp ||
                    prefs.getBoolean(RnaControllerNetworkBridge.PREF_PSP_LAYOUT_ACTIVE, false)
                )
        )
    }
    var joystickSensitivity by remember {
        mutableFloatStateOf(RnaControllerNetworkBridge.getSavedJoystickSensitivity(prefs))
    }
    var proportionalPspAnalog by remember {
        mutableStateOf(prefs.getBoolean(RnaControllerNetworkBridge.PREF_PSP_PROPORTIONAL_ANALOG, false))
    }

    // Controller Name (set on phone and displayed on TV)
    var controllerName by remember {
        mutableStateOf(RnaControllerNetworkBridge.getSavedPhoneControllerName(context))
    }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showApiKeyDialog by remember { mutableStateOf(false) }

    // Pairing 4-digit PIN & Optional Manual TV IP
    var pinInput by remember { mutableStateOf("") }
    var manualTvIp by remember {
        mutableStateOf(RnaControllerNetworkBridge.getSavedTvIp(prefs).orEmpty())
    }
    var showManualIpField by remember { mutableStateOf(false) }
    var isConnecting by remember { mutableStateOf(false) }

    // Keyboard Modal for sending text to open TV text box
    var showKeyboardDialog by remember { mutableStateOf(false) }
    var keyboardText by remember { mutableStateOf("") }

    // TV App Shortcuts Picker Modal
    var showAddTvAppsDialog by remember { mutableStateOf(false) }
    val pinnedAppPackages = remember {
        mutableStateListOf<String>().apply {
            val savedJson = prefs.getString(PREF_SAVED_REMOTE_SHORTCUT_PKGS, null)
            if (!savedJson.isNullOrBlank()) {
                runCatching {
                    val arr = JSONArray(savedJson)
                    for (i in 0 until arr.length()) {
                        val pkg = arr.optString(i)
                        if (pkg.isNotBlank()) add(pkg)
                    }
                }
            }
        }
    }

    fun savePinnedPackages() {
        val arr = JSONArray()
        pinnedAppPackages.forEach { arr.put(it) }
        prefs.edit().putString(PREF_SAVED_REMOTE_SHORTCUT_PKGS, arr.toString()).apply()
    }

    var showFindMyPhoneAlert by remember { mutableStateOf(false) }
    var lastSeenFindPhonePingId by remember { mutableStateOf("") }

    // Automatically attempt zero-PIN auto-reconnect if previously paired on the same Wi-Fi or Hotspot
    LaunchedEffect(Unit) {
        if (!isConnected) {
            RnaControllerNetworkBridge.attemptPhoneAutoReconnect(context)
        }
    }

    LaunchedEffect(isConnected) {
        while (isConnected) {
            val poll = RnaControllerNetworkBridge.pollTvCompanionStatus()
            if (poll != null &&
                poll.findPhonePingId.isNotBlank() &&
                poll.findPhonePingId != lastSeenFindPhonePingId &&
                poll.findPhoneAgeMs < 20_000L
            ) {
                lastSeenFindPhonePingId = poll.findPhonePingId
                showFindMyPhoneAlert = true
            }
            delay(2_400L)
        }
    }

    // Seed initial pinned TV apps once TV sends its app list if none saved yet
    LaunchedEffect(availableTvApps) {
        if (pinnedAppPackages.isEmpty() && availableTvApps.isNotEmpty()) {
            availableTvApps.take(4).forEach { app ->
                if (app.packageName !in pinnedAppPackages) {
                    pinnedAppPackages.add(app.packageName)
                }
            }
            savePinnedPackages()
        }
    }

    // Automatically switch phone orientation to Landscape when in Xbox Controller Mode, and restore on exit!
    DisposableEffect(currentMode, isConnected) {
        if (isConnected && currentMode == "CONTROLLER") {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDismiss()
    }

    Dialog(
        onDismissRequest = {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        LaunchedEffect(isControllerFullscreen, dialogView, activity) {
            val windows = listOfNotNull(
                (dialogView.parent as? DialogWindowProvider)?.window,
                activity?.window
            ).distinct()
            windows.forEach { win ->
                val ctrl = WindowCompat.getInsetsController(win, dialogView)
                ctrl.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (isControllerFullscreen) {
                    ctrl.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    ctrl.show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        DisposableEffect(dialogView, activity) {
            onDispose {
                val windows = listOfNotNull(
                    (dialogView.parent as? DialogWindowProvider)?.window,
                    activity?.window
                ).distinct()
                windows.forEach { win ->
                    WindowCompat.getInsetsController(win, dialogView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF0B0E18),
                            Color(0xFF121626),
                            Color(0xFF0D101B)
                        )
                    )
                )
                .then(
                    if (isControllerFullscreen) Modifier
                    else Modifier.statusBarsPadding().navigationBarsPadding()
                )
                .testTag("rna_phone_controller_modal")
        ) {
            if (!isConnected) {
                // ── PAIRING SCREEN (4-DIGIT PIN + CONTROLLER NAME + AUTO-RECONNECT) ──
                PhoneControllerPairingView(
                    controllerName = controllerName,
                    onEditControllerName = { showEditNameDialog = true },
                    pinInput = pinInput,
                    onPinChange = { next ->
                        if (next.length <= 4 && next.all { it.isDigit() }) {
                            pinInput = next
                        }
                    },
                    manualTvIp = manualTvIp,
                    showManualIpField = showManualIpField,
                    onToggleManualIpField = { showManualIpField = !showManualIpField },
                    onManualTvIpChange = { manualTvIp = it },
                    statusMessage = statusMsg,
                    isConnecting = isConnecting,
                    onConnectClick = {
                        if (pinInput.length == 4) {
                            isConnecting = true
                            RnaControllerNetworkBridge.pairPhoneWithPin(
                                context = context,
                                pinCode = pinInput,
                                controllerName = controllerName,
                                mode = currentMode,
                                optionalTargetIp = manualTvIp.takeIf { showManualIpField && it.isNotBlank() }
                            ) { _, _ ->
                                isConnecting = false
                            }
                        }
                    },
                    onClose = {
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        onDismiss()
                    }
                )
            } else if (currentMode == "CONTROLLER") {
                // ── LANDSCAPE XBOX / PSP GO CONTROLLER MODE (SMOOTH MULTI-TOUCH + ORDERED UDP) ──
                XboxLandscapeGamepadView(
                    controllerName = controllerName,
                    assignedSlot = assignedSlot,
                    currentMode = currentMode,
                    isPpssppMode = isPpssppMode,
                    isPspLayoutActive = isPspLayoutActive,
                    joystickSensitivity = joystickSensitivity,
                    proportionalPspAnalog = proportionalPspAnalog,
                    onTogglePpssppMode = { enabled ->
                        isPpssppMode = enabled
                        prefs.edit().putBoolean(PREF_XBOX_PPSSPP_MODE, enabled).apply()
                        if (!enabled) {
                            isPspLayoutActive = false
                            prefs.edit().putBoolean(RnaControllerNetworkBridge.PREF_PSP_LAYOUT_ACTIVE, false).apply()
                        } else if (defaultSimplePspUiOnPpsspp) {
                            isPspLayoutActive = true
                            prefs.edit().putBoolean(RnaControllerNetworkBridge.PREF_PSP_LAYOUT_ACTIVE, true).apply()
                        }
                    },
                    onSetPspLayoutActive = { active ->
                        isPspLayoutActive = active
                        if (active && !isPpssppMode) {
                            isPpssppMode = true
                            prefs.edit().putBoolean(PREF_XBOX_PPSSPP_MODE, true).apply()
                        }
                        prefs.edit().putBoolean(RnaControllerNetworkBridge.PREF_PSP_LAYOUT_ACTIVE, active).apply()
                    },
                    showModeDropdown = showModeDropdown,
                    onToggleModeDropdown = { showModeDropdown = it },
                    onSelectMode = { chosenMode ->
                        showModeDropdown = false
                        if (chosenMode == "API_KEY") {
                            showApiKeyDialog = true
                        } else {
                            currentMode = chosenMode
                            RnaControllerNetworkBridge.updatePhoneModeAndName(
                                context = context,
                                controllerName = controllerName,
                                mode = chosenMode
                            )
                        }
                    },
                    isFullscreen = isControllerFullscreen,
                    onToggleFullscreen = { isControllerFullscreen = !isControllerFullscreen },
                    onOpenEditName = { showEditNameDialog = true },
                    onDisconnect = {
                        RnaControllerNetworkBridge.disconnectPhoneFromTv()
                    },
                    onClose = {
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        onDismiss()
                    }
                )
            } else {
                // ── MATERIAL 3 EXPRESSIVE TV REMOTE MODE (PORTRAIT) ──
                ExpressiveTvRemoteView(
                    controllerName = controllerName,
                    assignedSlot = assignedSlot,
                    currentMode = currentMode,
                    showModeDropdown = showModeDropdown,
                    onToggleModeDropdown = { showModeDropdown = it },
                    onSelectMode = { chosenMode ->
                        showModeDropdown = false
                        if (chosenMode == "API_KEY") {
                            showApiKeyDialog = true
                        } else {
                            currentMode = chosenMode
                            RnaControllerNetworkBridge.updatePhoneModeAndName(
                                context = context,
                                controllerName = controllerName,
                                mode = chosenMode
                            )
                        }
                    },
                    tvVolumePercent = tvVolumePercent,
                    availableTvApps = availableTvApps,
                    pinnedAppPackages = pinnedAppPackages,
                    onOpenAddTvApps = { showAddTvAppsDialog = true },
                    onRemovePinnedApp = { pkg ->
                        pinnedAppPackages.remove(pkg)
                        savePinnedPackages()
                    },
                    isFullscreen = isControllerFullscreen,
                    onToggleFullscreen = { isControllerFullscreen = !isControllerFullscreen },
                    onOpenKeyboard = { showKeyboardDialog = true },
                    onOpenEditName = { showEditNameDialog = true },
                    onDisconnect = {
                        RnaControllerNetworkBridge.disconnectPhoneFromTv()
                    },
                    onClose = {
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        onDismiss()
                    }
                )
            }

            if (showFindMyPhoneAlert) {
                FindMyPhoneAlertDialog(
                    onDismiss = { showFindMyPhoneAlert = false }
                )
            }

            // ── SUBMIT GOOGLE AI API KEY TO TV DIALOG (OPENED FROM CONTROLLER DROPDOWN) ──
            if (showApiKeyDialog) {
                var draftApiKey by remember {
                    mutableStateOf(com.frostysys.ui.tv.RnaFreeAiRouter.getUserGeminiApiKey(context))
                }
                var draftModel by remember {
                    mutableStateOf(com.frostysys.ui.tv.RnaFreeAiRouter.getSelectedGeminiModel(context))
                }
                Dialog(onDismissRequest = { showApiKeyDialog = false }) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF171B2B),
                        border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, tint = CyanPrimary)
                                Column {
                                    Text(
                                        text = "Google AI API Key for TV",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp
                                    )
                                    Text(
                                        text = "Paste your Gemini API key on your phone to beam it directly to RNA. TV",
                                        color = Color(0xFFAAB4CF),
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = draftApiKey,
                                onValueChange = { draftApiKey = it },
                                singleLine = true,
                                label = { Text("Google Gemini API Key (AIza...)", color = Color(0xFFAAB4CF)) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = CyanPrimary,
                                    unfocusedBorderColor = Color(0x44FFFFFF)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("phone_controller_gemini_api_key_input")
                            )

                            Text(
                                text = "Preferred Gemini Model:",
                                color = CyanPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                com.frostysys.ui.tv.RnaFreeAiRouter.AVAILABLE_GEMINI_MODELS.forEach { (modelId, label) ->
                                    val isSel = draftModel == modelId
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSel) CyanPrimary.copy(alpha = 0.25f) else Color(0xFF101524),
                                        border = BorderStroke(1.dp, if (isSel) CyanPrimary else Color(0x33FFFFFF)),
                                        modifier = Modifier.clickable { draftModel = modelId }
                                    ) {
                                        Text(
                                            text = label.substringBefore(" ("),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        draftApiKey = ""
                                        com.frostysys.ui.tv.RnaFreeAiRouter.saveUserGeminiApiKey(context, "", autoActivate = false)
                                        RnaControllerNetworkBridge.sendGeminiApiKeyFromPhone("", draftModel)
                                        Toast.makeText(context, "Cleared API key on TV (Free AI Fallback active)", Toast.LENGTH_SHORT).show()
                                        showApiKeyDialog = false
                                    }
                                ) {
                                    Text("Use Free AI Instead", color = AmberAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { showApiKeyDialog = false }) {
                                        Text("Cancel", color = Color(0xFFAAB4CF))
                                    }
                                    Button(
                                        onClick = {
                                            val clean = draftApiKey.trim()
                                            com.frostysys.ui.tv.RnaFreeAiRouter.saveUserGeminiApiKey(
                                                context = context,
                                                apiKey = clean,
                                                autoActivate = clean.isNotBlank()
                                            )
                                            com.frostysys.ui.tv.RnaFreeAiRouter.setSelectedGeminiModel(context, draftModel)
                                            RnaControllerNetworkBridge.sendGeminiApiKeyFromPhone(clean, draftModel)
                                            Toast.makeText(
                                                context,
                                                if (clean.isNotBlank()) "Sent Google AI API Key to TV!" else "Switched TV to Free AI Fallback Chain",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            showApiKeyDialog = false
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CyanPrimary,
                                            contentColor = Color(0xFF0A0E17)
                                        ),
                                        modifier = Modifier.testTag("phone_controller_send_api_key_btn")
                                    ) {
                                        Text("Send to TV", fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── EDIT CONTROLLER NAME DIALOG ──
            if (showEditNameDialog) {
                var draftName by remember(controllerName) { mutableStateOf(controllerName) }
                Dialog(onDismissRequest = { showEditNameDialog = false }) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF171B2B),
                        border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Controller Name",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "This name is displayed on RNA TV under Connected Controllers:",
                                color = Color(0xFFB5B7C8),
                                fontSize = 12.5.sp
                            )
                            OutlinedTextField(
                                value = draftName,
                                onValueChange = { draftName = it.take(22) },
                                singleLine = true,
                                label = { Text("Phone Controller Name") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = CyanPrimary,
                                    unfocusedBorderColor = Color(0x55FFFFFF)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("phone_controller_name_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(onClick = { showEditNameDialog = false }) {
                                    Text("Cancel", color = Color.White)
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Button(
                                    onClick = {
                                        val finalName = draftName.trim().ifBlank { "RNA Phone" }.take(22)
                                        controllerName = finalName
                                        RnaControllerNetworkBridge.updatePhoneModeAndName(
                                            context = context,
                                            controllerName = finalName,
                                            mode = currentMode
                                        )
                                        showEditNameDialog = false
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanPrimary,
                                        contentColor = Color(0xFF0E1324)
                                    )
                                ) {
                                    Text("Save Name", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }

            // ── SEND KEYBOARD TEXT TO TV DIALOG ──
            if (showKeyboardDialog) {
                Dialog(onDismissRequest = { showKeyboardDialog = false }) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF171B2B),
                        border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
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
                                    imageVector = Icons.Default.Keyboard,
                                    contentDescription = null,
                                    tint = CyanPrimary
                                )
                                Column {
                                    Text(
                                        text = "TV Remote Keyboard",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Type below and tap Send to fill the active text box on RNA TV",
                                        color = Color(0xFFA9ABBC),
                                        fontSize = 11.5.sp
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = keyboardText,
                                onValueChange = { keyboardText = it },
                                placeholder = { Text("Type text to send to TV...") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = CyanPrimary,
                                    unfocusedBorderColor = Color(0x55FFFFFF)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("phone_remote_keyboard_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        keyboardText = ""
                                        showKeyboardDialog = false
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Close", color = Color.White)
                                }

                                Button(
                                    onClick = {
                                        if (keyboardText.isNotEmpty()) {
                                            RnaControllerNetworkBridge.sendTextToTvOpenTextBox(keyboardText)
                                            keyboardText = ""
                                            showKeyboardDialog = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanPrimary,
                                        contentColor = Color(0xFF0E1324)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("phone_remote_keyboard_send_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Send to TV", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }

            // ── ADD TV APPS AS SHORTCUT BUTTONS DIALOG ──
            if (showAddTvAppsDialog) {
                Dialog(onDismissRequest = { showAddTvAppsDialog = false }) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF151929),
                        border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(500.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Add TV Apps to Remote",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Tap any TV app to pin or unpin it as a quick-launch button",
                                        color = Color(0xFFA9ABBC),
                                        fontSize = 11.5.sp
                                    )
                                }
                                IconButton(onClick = { showAddTvAppsDialog = false }) {
                                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = Color(0x26FFFFFF))
                            Spacer(modifier = Modifier.height(10.dp))

                            if (availableTvApps.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Waiting for TV app catalog...",
                                        color = Color(0xFF9E9FAF),
                                        fontSize = 13.sp
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(
                                        items = availableTvApps,
                                        key = { it.packageName }
                                    ) { tvApp ->
                                        val isPinned = tvApp.packageName in pinnedAppPackages
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (isPinned) Color(0xFF232B44) else Color(0xFF1B1F30),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isPinned) CyanPrimary else Color(0x28FFFFFF)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    if (isPinned) {
                                                        pinnedAppPackages.remove(tvApp.packageName)
                                                    } else {
                                                        pinnedAppPackages.add(tvApp.packageName)
                                                    }
                                                    savePinnedPackages()
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    TvExportedAppIcon(
                                                        app = tvApp,
                                                        modifier = Modifier.size(40.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = tvApp.title,
                                                            color = Color.White,
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = tvApp.packageName,
                                                            color = Color(0xFF8F92A6),
                                                            fontSize = 10.5.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }

                                                Surface(
                                                    shape = CircleShape,
                                                    color = if (isPinned) CyanPrimary else Color(0xFF282D42),
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = if (isPinned) Icons.Default.Check else Icons.Default.Add,
                                                            contentDescription = null,
                                                            tint = if (isPinned) Color(0xFF0E1324) else Color.White,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { showAddTvAppsDialog = false },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = Color(0xFF0E1324)
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Done", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneControllerPairingView(
    controllerName: String,
    onEditControllerName: () -> Unit,
    pinInput: String,
    onPinChange: (String) -> Unit,
    manualTvIp: String,
    showManualIpField: Boolean,
    onToggleManualIpField: () -> Unit,
    onManualTvIpChange: (String) -> Unit,
    statusMessage: String,
    isConnecting: Boolean,
    onConnectClick: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = CyanPrimary.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, CyanPrimary),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.SettingsRemote,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "RNA Controller",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Remote & Xbox Gamepad",
                        color = CyanPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("phone_controller_close_btn")
            ) {
                Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Controller Identity Card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF171C2D),
            border = BorderStroke(1.dp, Color(0x38FFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEditControllerName() }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "YOUR CONTROLLER NAME ON TV",
                        color = CyanPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = controllerName,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF242B44)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Name",
                            tint = CyanPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text("Rename", color = CyanPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 4-Digit Code Card
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF151929),
            border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Wifi,
                    contentDescription = null,
                    tint = CyanPrimary,
                    modifier = Modifier.size(32.dp)
                )

                Text(
                    text = "Enter 4-Digit TV Code",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Text(
                    text = "On RNA TV, open Devices (top bar) → RNA Controller to view the 4-digit pairing code.",
                    color = Color(0xFFB5B7C8),
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp
                )

                // Directly Typeable 4-Digit Number Boxes (single unified input — no duplicate text box)
                val pinFocusRequester = remember { FocusRequester() }
                val keyboardController = LocalSoftwareKeyboardController.current
                var isPinFocused by remember { mutableStateOf(false) }

                BasicTextField(
                    value = TextFieldValue(
                        text = pinInput,
                        selection = TextRange(pinInput.length)
                    ),
                    onValueChange = { updated ->
                        val digitsOnly = updated.text.filter { it.isDigit() }.take(4)
                        onPinChange(digitsOnly)
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
                    cursorBrush = SolidColor(Color.Transparent),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (pinInput.length == 4 && !isConnecting) {
                                keyboardController?.hide()
                                onConnectClick()
                            }
                        }
                    ),
                    modifier = Modifier
                        .focusRequester(pinFocusRequester)
                        .onFocusChanged { isPinFocused = it.isFocused }
                        .testTag("phone_controller_pin_input"),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.Center) {
                            Box(modifier = Modifier.size(1.dp)) {
                                innerTextField()
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    pinFocusRequester.requestFocus()
                                    keyboardController?.show()
                                }
                            ) {
                                for (i in 0 until 4) {
                                    val digit = pinInput.getOrNull(i)?.toString()
                                    val isFilled = digit != null
                                    val isActiveSlot = isPinFocused && (
                                        i == pinInput.length || (pinInput.length == 4 && i == 3)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = when {
                                            isFilled -> Color(0xFF222A44)
                                            isActiveSlot -> Color(0xFF192038)
                                            else -> Color(0xFF101320)
                                        },
                                        border = BorderStroke(
                                            width = if (isFilled || isActiveSlot) 2.dp else 1.dp,
                                            color = when {
                                                isActiveSlot -> CyanPrimary
                                                isFilled -> CyanPrimary.copy(alpha = 0.75f)
                                                else -> Color(0x44FFFFFF)
                                            }
                                        ),
                                        modifier = Modifier.size(width = 58.dp, height = 68.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (isFilled) {
                                                Text(
                                                    text = digit ?: "",
                                                    color = Color.White,
                                                    fontSize = 28.sp,
                                                    fontWeight = FontWeight.Black,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            } else if (isActiveSlot) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(2.5.dp)
                                                        .height(28.dp)
                                                        .background(CyanPrimary, RoundedCornerShape(2.dp))
                                                )
                                            } else {
                                                Text(
                                                    text = "•",
                                                    color = Color(0xFF5D627A),
                                                    fontSize = 28.sp,
                                                    fontWeight = FontWeight.Black,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                )

                // Optional Direct IP Override for complex routers
                Text(
                    text = if (showManualIpField) "Hide Manual TV IP" else "Optional: Enter TV IP Address Manually",
                    color = CyanPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onToggleManualIpField() }
                )

                PerfAnimatedVisibility(visible = showManualIpField) {
                    OutlinedTextField(
                        value = manualTvIp,
                        onValueChange = onManualTvIpChange,
                        label = { Text("TV Local IP (e.g. 192.168.1.50)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = CyanPrimary,
                            unfocusedBorderColor = Color(0x44FFFFFF)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Button(
                    onClick = onConnectClick,
                    enabled = pinInput.length == 4 && !isConnecting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = Color(0xFF0E1324)
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("phone_controller_pair_btn")
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            color = Color(0xFF0E1324),
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Connecting to RNA TV...", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    } else {
                        Icon(imageVector = Icons.Default.SettingsRemote, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pair & Open Remote", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    }
                }

                if (statusMessage.isNotBlank()) {
                    Text(
                        text = statusMessage,
                        color = AmberAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Clean, Uncluttered Material 3 Portrait Phone Remote Mode:
 * - Minimal top bar (Mode selector + live status subtitle on left, overflow menu & close on right)
 * - Sculpted circular D-Pad wheel with tactile center OK disc
 * - Borderless primary nav row (Back, Home, Keyboard)
 * - Slim single-row volume capsule with mute tap + slider
 * - Unified smart utility bar (Recents, Taskbar, RNA AI)
 * - Compact TV Apps dock with clean Edit mode toggle
 */
@Composable
private fun ExpressiveTvRemoteView(
    controllerName: String,
    assignedSlot: Int,
    currentMode: String,
    showModeDropdown: Boolean,
    onToggleModeDropdown: (Boolean) -> Unit,
    onSelectMode: (String) -> Unit,
    tvVolumePercent: Int,
    availableTvApps: List<ExportedTvAppInfo>,
    pinnedAppPackages: List<String>,
    onOpenAddTvApps: () -> Unit,
    onRemovePinnedApp: (String) -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenKeyboard: () -> Unit,
    onOpenEditName: () -> Unit,
    onDisconnect: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var remoteInputTab by remember { mutableIntStateOf(0) }
    var sliderVolume by remember(tvVolumePercent) { mutableFloatStateOf(tvVolumePercent.toFloat()) }
    var lastNonZeroVolume by remember { mutableFloatStateOf(tvVolumePercent.coerceAtLeast(25).toFloat()) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var isEditingApps by remember { mutableStateOf(false) }
    val launchMicDictation = rememberPhoneMicDictationLauncher { spokenText ->
        RnaControllerNetworkBridge.sendTextToTvOpenTextBox(spokenText)
        Toast.makeText(context, "Sent: $spokenText", Toast.LENGTH_SHORT).show()
    }

    val pinnedApps = remember(availableTvApps, pinnedAppPackages.toList()) {
        pinnedAppPackages.mapNotNull { pkg ->
            availableTvApps.find { it.packageName == pkg }
        }
    }

    LaunchedEffect(pinnedApps.isEmpty()) {
        if (pinnedApps.isEmpty()) {
            isEditingApps = false
        }
    }

    val surfaceBase = Color(0xFF151B29)
    val surfaceElevated = Color(0xFF1C2436)
    val hairline = Color.White.copy(alpha = 0.07f)
    val textPrimary = Color(0xFFF2F5FA)
    val textMuted = Color(0xFF8B97AD)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF0A0D14),
                        Color(0xFF0E131F),
                        Color(0xFF090C13)
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 440.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Minimalist Top Bar (Mode Selector + Subtle Status on Left, Overflow & Close on Right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = surfaceBase,
                            border = BorderStroke(1.dp, hairline),
                            modifier = Modifier
                                .clickable { onToggleModeDropdown(true) }
                                .testTag("phone_controller_mode_dropdown_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SettingsRemote,
                                    contentDescription = null,
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (currentMode == "REMOTE") "TV Remote" else "Xbox Controller",
                                    color = textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Switch Mode",
                                    tint = textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showModeDropdown,
                            onDismissRequest = { onToggleModeDropdown(false) },
                            modifier = Modifier.background(Color(0xFF171E2E))
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.SettingsRemote, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(18.dp))
                                        Text("TV Remote (Portrait)", color = textPrimary, fontWeight = FontWeight.SemiBold)
                                    }
                                },
                                onClick = { onSelectMode("REMOTE") }
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.Gamepad, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
                                        Text("Xbox / PPSSPP Pad (Landscape)", color = textPrimary, fontWeight = FontWeight.SemiBold)
                                    }
                                },
                                onClick = { onSelectMode("CONTROLLER") }
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.Key, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(18.dp))
                                        Text("Google AI API Key", color = AmberAccent, fontWeight = FontWeight.SemiBold)
                                    }
                                },
                                onClick = { onSelectMode("API_KEY") }
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenEditName() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(EmeraldSuccess)
                        )
                        Text(
                            text = "$controllerName · P$assignedSlot",
                            color = textMuted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("remote_fullscreen_btn")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isFullscreen) "Exit Full Screen" else "Full Screen",
                            tint = if (isFullscreen) CyanPrimary else textMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Remote Options",
                                tint = textMuted,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            modifier = Modifier.background(Color(0xFF171E2E))
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(18.dp))
                                        Text("Rename Controller", color = textPrimary)
                                    }
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenEditName()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.Key, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(18.dp))
                                        Text("Google AI API Key", color = textPrimary)
                                    }
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onSelectMode("API_KEY")
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.LinkOff, contentDescription = null, tint = CoralAccent, modifier = Modifier.size(18.dp))
                                        Text("Unpair TV", color = CoralAccent)
                                    }
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onDisconnect()
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Remote",
                            tint = textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // 1.5 Remote Mode Switcher (D-Pad • Touchpad • Clip Beam)
            PhoneRemoteModeTabRow(
                selectedTab = remoteInputTab,
                onSelectTab = { remoteInputTab = it }
            )

            // 2. Sculpted Circular D-Pad / Touchpad Air-Mouse / Clipboard Beam
            when (remoteInputTab) {
                1 -> PhoneRemoteTouchpadSurface()
                2 -> PhoneClipboardBeamPanel()
                else -> Box(
                modifier = Modifier
                    .padding(vertical = 4.dp)
                    .size(244.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF1D263A),
                                Color(0xFF141B2A),
                                Color(0xFF101623)
                            )
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.09f), CircleShape)
                    .testTag("phone_remote_dpad_pad"),
                contentAlignment = Alignment.Center
            ) {
                // Subtle inner guide ring
                Box(
                    modifier = Modifier
                        .size(106.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0C101A))
                )

                // UP
                SculptedDpadDirectionButton(
                    icon = Icons.Default.KeyboardArrowUp,
                    label = "Up",
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .size(width = 88.dp, height = 64.dp)
                        .testTag("phone_remote_dpad_up"),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        RnaControllerNetworkBridge.sendRemoteCommandFromPhone("DPAD_UP")
                    }
                )

                // DOWN
                SculptedDpadDirectionButton(
                    icon = Icons.Default.KeyboardArrowDown,
                    label = "Down",
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .size(width = 88.dp, height = 64.dp)
                        .testTag("phone_remote_dpad_down"),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        RnaControllerNetworkBridge.sendRemoteCommandFromPhone("DPAD_DOWN")
                    }
                )

                // LEFT
                SculptedDpadDirectionButton(
                    icon = Icons.Default.KeyboardArrowLeft,
                    label = "Left",
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 8.dp)
                        .size(width = 64.dp, height = 88.dp)
                        .testTag("phone_remote_dpad_left"),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        RnaControllerNetworkBridge.sendRemoteCommandFromPhone("DPAD_LEFT")
                    }
                )

                // RIGHT
                SculptedDpadDirectionButton(
                    icon = Icons.Default.KeyboardArrowRight,
                    label = "Right",
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp)
                        .size(width = 64.dp, height = 88.dp)
                        .testTag("phone_remote_dpad_right"),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        RnaControllerNetworkBridge.sendRemoteCommandFromPhone("DPAD_RIGHT")
                    }
                )

                // CENTER OK DISC
                var okPressed by remember { mutableStateOf(false) }
                Surface(
                    shape = CircleShape,
                    color = if (okPressed) CyanPrimary else surfaceElevated,
                    border = BorderStroke(
                        width = if (okPressed) 2.dp else 1.5.dp,
                        color = if (okPressed) Color.White else CyanPrimary.copy(alpha = 0.55f)
                    ),
                    shadowElevation = if (okPressed) 2.dp else 10.dp,
                    modifier = Modifier
                        .size(84.dp)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                okPressed = true
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                RnaControllerNetworkBridge.sendRemoteCommandFromPhone("DPAD_OK")
                                waitForUpOrCancellation()
                                okPressed = false
                            }
                        }
                        .testTag("phone_remote_dpad_ok")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "OK",
                            color = if (okPressed) Color(0xFF0A0E17) else textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
            }
            }

            // 3. Borderless Primary Navigation Row (Back • Home • Keyboard • Mic)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TonalRemotePillButton(
                    label = "Back",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    containerColor = surfaceBase,
                    contentColor = textPrimary,
                    testTag = "phone_remote_back_btn",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        RnaControllerNetworkBridge.sendRemoteCommandFromPhone("BACK")
                    }
                )

                TonalRemotePillButton(
                    label = "Home",
                    icon = Icons.Default.Home,
                    containerColor = CyanPrimary.copy(alpha = 0.16f),
                    contentColor = CyanPrimary,
                    testTag = "phone_remote_home_btn",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        RnaControllerNetworkBridge.sendRemoteCommandFromPhone("HOME")
                    }
                )

                TonalRemotePillButton(
                    label = "Type",
                    icon = Icons.Default.Keyboard,
                    containerColor = surfaceBase,
                    contentColor = textPrimary,
                    testTag = "phone_remote_keyboard_btn",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onOpenKeyboard()
                    }
                )

                TonalRemotePillButton(
                    label = "Mic",
                    icon = Icons.Default.Mic,
                    containerColor = VioletSecondary.copy(alpha = 0.16f),
                    contentColor = VioletSecondary,
                    testTag = "phone_remote_mic_btn",
                    modifier = Modifier.weight(0.92f),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        launchMicDictation()
                    }
                )
            }

            // 4. Slim Single-Row Volume Capsule
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = surfaceBase,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("phone_remote_volume_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            if (sliderVolume > 0.5f) {
                                lastNonZeroVolume = sliderVolume
                                sliderVolume = 0f
                            } else {
                                sliderVolume = lastNonZeroVolume.coerceIn(15f, 100f)
                            }
                            RnaControllerNetworkBridge.sendVolumeSliderFromPhone(sliderVolume.roundToInt())
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (sliderVolume <= 0.5f) {
                                Icons.AutoMirrored.Filled.VolumeOff
                            } else {
                                Icons.AutoMirrored.Filled.VolumeUp
                            },
                            contentDescription = "Toggle Mute",
                            tint = if (sliderVolume <= 0.5f) textMuted else CyanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Slider(
                        value = sliderVolume,
                        onValueChange = { next ->
                            sliderVolume = next
                            if (next > 0.5f) lastNonZeroVolume = next
                            RnaControllerNetworkBridge.sendVolumeSliderFromPhone(next.roundToInt())
                        },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = textPrimary,
                            activeTrackColor = CyanPrimary,
                            inactiveTrackColor = Color(0xFF263047)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("phone_remote_volume_slider")
                    )

                    Text(
                        text = "${sliderVolume.roundToInt()}%",
                        color = textMuted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(36.dp)
                    )
                }
            }

            // 5. Unified Smart Utility Dock (Recents • Taskbar • RNA AI)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = surfaceBase,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockedUtilitySegment(
                        label = "Recents",
                        icon = Icons.Default.History,
                        tint = textPrimary,
                        testTag = "phone_remote_recent_apps_btn",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            RnaControllerNetworkBridge.sendRemoteCommandFromPhone("RECENT_APPS")
                        }
                    )

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(24.dp)
                            .background(hairline)
                    )

                    DockedUtilitySegment(
                        label = "Taskbar",
                        icon = Icons.Default.ViewCarousel,
                        tint = textPrimary,
                        testTag = "phone_remote_taskbar_btn",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            RnaControllerNetworkBridge.sendRemoteCommandFromPhone("TASKBAR")
                        }
                    )

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(24.dp)
                            .background(hairline)
                    )

                    DockedUtilitySegment(
                        label = "RNA AI",
                        icon = Icons.Default.AutoAwesome,
                        tint = CyanPrimary,
                        testTag = "phone_remote_ai_bar_btn",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            RnaControllerNetworkBridge.sendRemoteCommandFromPhone("RNA_AI_BAR")
                        }
                    )

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(24.dp)
                            .background(hairline)
                    )

                    DockedUtilitySegment(
                        label = "Find TV",
                        icon = Icons.Default.NotificationsActive,
                        tint = AmberAccent,
                        testTag = "phone_remote_find_tv_btn",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            scope.launch {
                                val ok = RnaControllerNetworkBridge.pingFindMyTv()
                                Toast.makeText(
                                    context,
                                    if (ok) "Pinging TV!" else "TV did not respond",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }
            }

            // 6. Clean Compact TV Apps Dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TV APPS",
                        color = textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (pinnedApps.isNotEmpty()) {
                            Text(
                                text = if (isEditingApps) "Done" else "Edit",
                                color = if (isEditingApps) CyanPrimary else textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { isEditingApps = !isEditingApps }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = surfaceElevated,
                            modifier = Modifier
                                .size(32.dp)
                                .clickable { onOpenAddTvApps() }
                                .testTag("phone_remote_add_tv_apps_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Add TV Apps",
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (pinnedApps.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = surfaceBase,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable { onOpenAddTvApps() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Pin TV apps for one-tap launch",
                                color = textMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(
                            items = pinnedApps,
                            key = { it.packageName }
                        ) { app ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(68.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                        if (isEditingApps) {
                                            onRemovePinnedApp(app.packageName)
                                        } else {
                                            RnaControllerNetworkBridge.sendLaunchTvAppFromPhone(app.packageName)
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                                    .testTag("phone_remote_tv_app_btn_${app.packageName}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Surface(
                                        shape = CircleShape,
                                        color = surfaceBase,
                                        modifier = Modifier.size(52.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(4.dp)
                                        ) {
                                            TvExportedAppIcon(
                                                app = app,
                                                modifier = Modifier.size(44.dp)
                                            )
                                        }
                                    }

                                    if (isEditingApps) {
                                        Surface(
                                            shape = CircleShape,
                                            color = CoralAccent,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(18.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Remove ${app.title}",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Text(
                                    text = app.title,
                                    color = textMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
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
private fun SculptedDpadDirectionButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    LaunchedEffect(isPressed) {
        if (isPressed) {
            onClick()
            delay(320L)
            while (isPressed) {
                onClick()
                delay(115L)
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CircleShape)
            .background(if (isPressed) CyanPrimary.copy(alpha = 0.2f) else Color.Transparent)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    waitForUpOrCancellation()
                    isPressed = false
                }
            }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isPressed) CyanPrimary else Color(0xFFD2DAE8),
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
private fun TonalRemotePillButton(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(27.dp),
        color = containerColor,
        modifier = modifier
            .height(54.dp)
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = contentColor,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DockedUtilitySegment(
    label: String,
    icon: ImageVector,
    tint: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable { onClick() }
            .testTag(testTag),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = tint.copy(alpha = 0.9f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * Modern Responsive Landscape Controller Suite (Xbox Wireless / PPSSPP Dual-Stick / Handheld PSP Deck):
 * - Uses BoxWithConstraints + displayCutoutPadding so every stick, D-Pad, trigger, and face cluster
 *   scales smoothly to fit 100% on-screen across compact, standard, and tall-aspect phones with zero clipping.
 * - Matches RNA TV's modern Obsidian / Glass / Cyan / Sapphire visual language.
 * - Supports optional Proportional PSP Analog Pulsing (Bresenham duty-cycle diagonals) when enabled in Settings.
 */
@Composable
private fun XboxLandscapeGamepadView(
    controllerName: String,
    assignedSlot: Int,
    currentMode: String,
    isPpssppMode: Boolean,
    isPspLayoutActive: Boolean,
    joystickSensitivity: Float,
    proportionalPspAnalog: Boolean,
    onTogglePpssppMode: (Boolean) -> Unit,
    onSetPspLayoutActive: (Boolean) -> Unit,
    showModeDropdown: Boolean,
    onToggleModeDropdown: (Boolean) -> Unit,
    onSelectMode: (String) -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenEditName: () -> Unit,
    onDisconnect: () -> Unit,
    onClose: () -> Unit
) {
    val view = LocalView.current

    var leftStickX by remember { mutableFloatStateOf(0f) }
    var leftStickY by remember { mutableFloatStateOf(0f) }
    var rightStickX by remember { mutableFloatStateOf(0f) }
    var rightStickY by remember { mutableFloatStateOf(0f) }
    var leftTrigger by remember { mutableFloatStateOf(0f) }
    var rightTrigger by remember { mutableFloatStateOf(0f) }
    var hatX by remember { mutableFloatStateOf(0f) }
    var hatY by remember { mutableFloatStateOf(0f) }
    var buttonsMask by remember { mutableIntStateOf(0) }
    var showSwitchToPspLayoutDialog by remember { mutableStateOf(false) }

    val pspBlue = Color(0xFF5DA9FF)
    val pspPink = Color(0xFFF48FB1)
    val pspGreen = Color(0xFF4ADE80)
    val pspRed = Color(0xFFFF6B6B)
    val accentTheme = if (isPpssppMode) pspBlue else CyanPrimary
    val latestIsPpssppMode by rememberUpdatedState(isPpssppMode || isPspLayoutActive)
    val latestProportional by rememberUpdatedState(proportionalPspAnalog)

    DisposableEffect(Unit) {
        onDispose {
            RnaControllerNetworkBridge.clearActivePhoneGamepadState(isPpssppMode = false)
        }
    }

    LaunchedEffect(isPpssppMode, isPspLayoutActive, proportionalPspAnalog) {
        val activePpsspp = isPpssppMode || isPspLayoutActive
        RnaControllerNetworkBridge.sendXboxGamepadFrameUdp(
            lx = leftStickX,
            ly = leftStickY,
            rx = rightStickX,
            ry = rightStickY,
            lt = leftTrigger,
            rt = rightTrigger,
            hatX = hatX,
            hatY = hatY,
            buttonsMask = buttonsMask,
            isPpssppMode = activePpsspp,
            proportionalAnalog = activePpsspp && proportionalPspAnalog
        )
    }

    fun resetAllControls(ppssppFlag: Boolean) {
        buttonsMask = 0
        leftStickX = 0f
        leftStickY = 0f
        rightStickX = 0f
        rightStickY = 0f
        leftTrigger = 0f
        rightTrigger = 0f
        hatX = 0f
        hatY = 0f
        RnaControllerNetworkBridge.clearActivePhoneGamepadState(isPpssppMode = ppssppFlag)
    }

    fun pushGamepadFrame(ppssppOverride: Boolean = latestIsPpssppMode) {
        RnaControllerNetworkBridge.sendXboxGamepadFrameUdp(
            lx = leftStickX,
            ly = leftStickY,
            rx = rightStickX,
            ry = rightStickY,
            lt = leftTrigger,
            rt = rightTrigger,
            hatX = hatX,
            hatY = hatY,
            buttonsMask = buttonsMask,
            isPpssppMode = ppssppOverride,
            proportionalAnalog = ppssppOverride && latestProportional
        )
    }

    fun handleButtonPress(
        keyCode: Int,
        maskBit: Int,
        isDown: Boolean,
        ppssppOverride: Boolean = latestIsPpssppMode
    ) {
        if (isDown) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            buttonsMask = buttonsMask or maskBit
        } else {
            buttonsMask = buttonsMask and maskBit.inv()
        }
        RnaControllerNetworkBridge.sendXboxButtonEventImmediate(
            keyCode = keyCode,
            isDown = isDown
        )
        pushGamepadFrame(ppssppOverride = ppssppOverride)
    }

    fun handleDpadDirections(up: Boolean, down: Boolean, left: Boolean, right: Boolean, ppssppOverride: Boolean) {
        hatX = when {
            left -> -1f
            right -> 1f
            else -> 0f
        }
        hatY = when {
            up -> -1f
            down -> 1f
            else -> 0f
        }
        val upBit = 1 shl XboxButtonBits.BIT_DPAD_UP
        val downBit = 1 shl XboxButtonBits.BIT_DPAD_DOWN
        val leftBit = 1 shl XboxButtonBits.BIT_DPAD_LEFT
        val rightBit = 1 shl XboxButtonBits.BIT_DPAD_RIGHT
        var nextMask = buttonsMask and (upBit or downBit or leftBit or rightBit).inv()
        if (up) nextMask = nextMask or upBit
        if (down) nextMask = nextMask or downBit
        if (left) nextMask = nextMask or leftBit
        if (right) nextMask = nextMask or rightBit
        if (nextMask != buttonsMask) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            buttonsMask = nextMask
        }
        pushGamepadFrame(ppssppOverride = ppssppOverride)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        if (isPpssppMode) Color(0xFF0E1729) else Color(0xFF0D1524),
                        Color(0xFF07090F)
                    )
                )
            )
            .displayCutoutPadding()
    ) {
        if (isPpssppMode && isPspLayoutActive) {
            // ══════════════════════════════════════════════════════════════════════════
            // REDESIGNED PSP HANDHELD DECK — RESPONSIVE FIT + LARGE ANALOG STICK
            // ══════════════════════════════════════════════════════════════════════════
            PspGoNoScreenGamepadView(
                assignedSlot = assignedSlot,
                leftStickX = leftStickX,
                leftStickY = leftStickY,
                joystickSensitivity = joystickSensitivity,
                showModeDropdown = showModeDropdown,
                onToggleModeDropdown = onToggleModeDropdown,
                onSelectMode = onSelectMode,
                onSwitchToXboxLayout = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    resetAllControls(ppssppFlag = true)
                    onSetPspLayoutActive(false)
                },
                onAnalogAxisChanged = { nx, ny ->
                    leftStickX = nx
                    leftStickY = ny
                    pushGamepadFrame(ppssppOverride = true)
                },
                onDpadDirectionChanged = { up, down, left, right ->
                    handleDpadDirections(up, down, left, right, ppssppOverride = true)
                },
                onButtonPress = { keyCode, maskBit, pressed ->
                    handleButtonPress(
                        keyCode = keyCode,
                        maskBit = maskBit,
                        isDown = pressed,
                        ppssppOverride = true
                    )
                },
                isFullscreen = isFullscreen,
                onToggleFullscreen = onToggleFullscreen,
                onDisconnect = onDisconnect,
                onClose = onClose
            )
        } else {
            // ══════════════════════════════════════════════════════════════════════════
            // REDESIGNED XBOX / PPSSPP DUAL-STICK DECK — ZERO OVERFLOW ON ALL SCREENS
            // ══════════════════════════════════════════════════════════════════════════
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("xbox_controller_landscape_root")
            ) {
                val rootW = maxWidth
                val rootH = maxHeight
                val shoulderH = (rootH * 0.125f).coerceIn(34.dp, 44.dp)
                val deckH = (rootH - shoulderH - 8.dp).coerceAtLeast(180.dp)
                val stickSize = minOf(deckH * 0.45f, rootW * 0.165f).coerceIn(82.dp, 128.dp)
                val dpadSize = minOf(deckH * 0.43f, rootW * 0.16f).coerceIn(80.dp, 124.dp)
                val faceClusterSize = minOf(deckH * 0.47f, rootW * 0.175f).coerceIn(92.dp, 136.dp)
                val faceBtnSize = (faceClusterSize * 0.34f).coerceIn(32.dp, 46.dp)
                val shoulderW = (rootW * 0.12f).coerceIn(58.dp, 98.dp)
                val guideSize = (deckH * 0.21f).coerceIn(42.dp, 56.dp)
                val microBtnW = (rootW * 0.068f).coerceIn(42.dp, 58.dp)
                val microBtnH = (deckH * 0.125f).coerceIn(28.dp, 36.dp)

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // ── TOP SHOULDER TRIGGER BAR: [LT] [LB] — [Mode / PPSSPP / Close] — [RB] [RT] ──
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(shoulderH),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PspShoulderBumper(
                                label = if (isPpssppMode) "MENU" else "LT",
                                accentColor = if (isPpssppMode) AmberAccent else accentTheme,
                                isLeft = true,
                                modifier = Modifier
                                    .width(shoulderW)
                                    .fillMaxHeight()
                                    .testTag("xbox_btn_lt"),
                                onPressChange = { pressed ->
                                    leftTrigger = if (pressed) 1f else 0f
                                    handleButtonPress(KeyEvent.KEYCODE_BUTTON_L2, 1 shl XboxButtonBits.BIT_LT, pressed)
                                }
                            )
                            PspShoulderBumper(
                                label = if (isPpssppMode) "L" else "LB",
                                accentColor = accentTheme,
                                isLeft = false,
                                modifier = Modifier
                                    .width(shoulderW)
                                    .fillMaxHeight()
                                    .testTag("xbox_btn_lb"),
                                onPressChange = { pressed ->
                                    handleButtonPress(KeyEvent.KEYCODE_BUTTON_L1, 1 shl XboxButtonBits.BIT_LB, pressed)
                                }
                            )
                        }

                        // Center Control Pill Island
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF101522),
                            border = BorderStroke(1.dp, Color(0x22FFFFFF))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { onToggleModeDropdown(true) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (isPpssppMode) pspBlue else EmeraldSuccess)
                                        )
                                        Text(
                                            text = if (isPpssppMode) "PPSSPP #$assignedSlot" else "Xbox #$assignedSlot",
                                            color = Color(0xFFF1F5F9),
                                            fontFamily = MonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = null,
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showModeDropdown,
                                        onDismissRequest = { onToggleModeDropdown(false) },
                                        modifier = Modifier.background(Color(0xFF121826))
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("TV Remote", color = Color.White, fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold) },
                                            onClick = { onSelectMode("REMOTE") }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Xbox / PSP Controller", color = EmeraldSuccess, fontFamily = BodyFontFamily, fontWeight = FontWeight.Bold) },
                                            onClick = { onSelectMode("CONTROLLER") }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Google AI API Key", color = AmberAccent, fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold) },
                                            onClick = { onSelectMode("API_KEY") }
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isPpssppMode) pspBlue.copy(alpha = 0.22f) else Color(0xFF192033),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isPpssppMode) pspBlue else Color(0x28FFFFFF)
                                    ),
                                    modifier = Modifier
                                        .clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            val next = !isPpssppMode
                                            resetAllControls(ppssppFlag = next)
                                            onTogglePpssppMode(next)
                                            val autoSimplePsp = view.context
                                                .getSharedPreferences("rna_controller_prefs", Context.MODE_PRIVATE)
                                                .getBoolean(RnaControllerNetworkBridge.PREF_PSP_SIMPLE_UI_DEFAULT_ON_PPSSPP, false)
                                            if (next && !autoSimplePsp) {
                                                showSwitchToPspLayoutDialog = true
                                            }
                                        }
                                        .testTag("xbox_ppsspp_mode_toggle")
                                ) {
                                    Text(
                                        text = if (isPpssppMode) "PPSSPP ON" else "PPSSPP",
                                        color = if (isPpssppMode) pspBlue else Color(0xFF94A3B8),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.6.sp,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }

                                IconButton(
                                    onClick = onToggleFullscreen,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("xbox_fullscreen_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                        contentDescription = if (isFullscreen) "Exit Full Screen" else "Full Screen",
                                        tint = if (isFullscreen) accentTheme else Color(0xFFCBD5E1),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(onClick = onDisconnect, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.LinkOff, contentDescription = "Unpair", tint = CoralAccent, modifier = Modifier.size(15.dp))
                                }
                                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFE2E8F0), modifier = Modifier.size(17.dp))
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PspShoulderBumper(
                                label = if (isPpssppMode) "R" else "RB",
                                accentColor = accentTheme,
                                isLeft = true,
                                modifier = Modifier
                                    .width(shoulderW)
                                    .fillMaxHeight()
                                    .testTag("xbox_btn_rb"),
                                onPressChange = { pressed ->
                                    handleButtonPress(KeyEvent.KEYCODE_BUTTON_R1, 1 shl XboxButtonBits.BIT_RB, pressed)
                                }
                            )
                            PspShoulderBumper(
                                label = if (isPpssppMode) "FF" else "RT",
                                accentColor = if (isPpssppMode) AmberAccent else accentTheme,
                                isLeft = false,
                                modifier = Modifier
                                    .width(shoulderW)
                                    .fillMaxHeight()
                                    .testTag("xbox_btn_rt"),
                                onPressChange = { pressed ->
                                    rightTrigger = if (pressed) 1f else 0f
                                    handleButtonPress(KeyEvent.KEYCODE_BUTTON_R2, 1 shl XboxButtonBits.BIT_RT, pressed)
                                }
                            )
                        }
                    }

                    // ── MAIN ERGONOMIC OBSIDIAN CONTROLLER CHASSIS ──
                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = Color(0xFF0E1320),
                        border = BorderStroke(1.dp, Color(0x1EFFFFFF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // ── LEFT ZONE: STAGGERED ANALOG STICK (TOP-OUTER) + SLIDEABLE D-PAD (BOTTOM-INNER) ──
                            Box(
                                modifier = Modifier
                                    .weight(1.15f)
                                    .fillMaxHeight()
                            ) {
                                Row(
                                    modifier = Modifier.align(Alignment.TopStart),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SmoothAnalogJoystick(
                                        stickLabel = if (isPpssppMode) "PSP" else "LS",
                                        accentColor = accentTheme,
                                        sensitivity = joystickSensitivity,
                                        currentX = leftStickX,
                                        currentY = leftStickY,
                                        onAxisChanged = { nx, ny ->
                                            leftStickX = nx
                                            leftStickY = ny
                                            pushGamepadFrame()
                                        },
                                        modifier = Modifier
                                            .size(stickSize)
                                            .testTag("xbox_left_analog_square_box")
                                    )
                                    GamepadHoldButton(
                                        label = if (isPpssppMode) "SAVE" else "L3",
                                        accentColor = if (isPpssppMode) EmeraldSuccess else accentTheme,
                                        modifier = Modifier
                                            .size(width = microBtnW, height = microBtnH)
                                            .testTag("xbox_btn_l3"),
                                        onPressChange = { pressed ->
                                            handleButtonPress(KeyEvent.KEYCODE_BUTTON_THUMBL, 1 shl XboxButtonBits.BIT_THUMBL, pressed)
                                        }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(dpadSize)
                                        .clip(CircleShape)
                                        .background(Color(0xFF090C14))
                                        .border(1.2.dp, Color(0x26FFFFFF), CircleShape)
                                        .padding(7.dp)
                                        .testTag("xbox_dpad_cluster"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PspSlideableDpad(
                                        accentColor = accentTheme,
                                        onDirectionChanged = { up, down, left, right ->
                                            handleDpadDirections(up, down, left, right, ppssppOverride = latestIsPpssppMode)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            // ── CENTER HUB: PSP SWITCH + RNA GUIDE ORB + SELECT / START ──
                            Column(
                                modifier = Modifier
                                    .weight(0.75f)
                                    .fillMaxHeight()
                                    .padding(horizontal = 6.dp),
                                verticalArrangement = Arrangement.SpaceEvenly,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isPpssppMode) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color(0xFF172238),
                                            border = BorderStroke(1.dp, pspBlue.copy(alpha = 0.7f)),
                                            modifier = Modifier
                                                .clickable {
                                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                    resetAllControls(ppssppFlag = true)
                                                    onSetPspLayoutActive(true)
                                                }
                                                .testTag("xbox_switch_to_psp_btn")
                                        ) {
                                            Text(
                                                text = "PSP DECK",
                                                color = pspBlue,
                                                fontFamily = MonoFontFamily,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 1.1.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    var guidePressed by remember { mutableStateOf(false) }
                                    val currentGuidePress by rememberUpdatedState<(Boolean) -> Unit> { down ->
                                        handleButtonPress(KeyEvent.KEYCODE_BUTTON_MODE, 1 shl XboxButtonBits.BIT_MODE, down)
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (guidePressed) accentTheme else Color(0xFF131A2B),
                                        border = BorderStroke(1.8.dp, if (guidePressed) Color.White else accentTheme.copy(alpha = 0.8f)),
                                        modifier = Modifier
                                            .size(guideSize)
                                            .pointerInput(Unit) {
                                                awaitEachGesture {
                                                    awaitFirstDown(requireUnconsumed = false)
                                                    guidePressed = true
                                                    currentGuidePress(true)
                                                    waitForUpOrCancellation()
                                                    guidePressed = false
                                                    currentGuidePress(false)
                                                }
                                            }
                                            .testTag("xbox_btn_rna_guide")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_launcher_foreground_img),
                                                contentDescription = "RNA Guide Button",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(guideSize * 0.72f)
                                                    .clip(CircleShape)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GamepadHoldButton(
                                        label = if (isPpssppMode) "SELECT" else "BACK",
                                        accentColor = Color(0xFF94A3B8),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(32.dp)
                                            .testTag("xbox_btn_select"),
                                        onPressChange = { pressed ->
                                            handleButtonPress(KeyEvent.KEYCODE_BUTTON_SELECT, 1 shl XboxButtonBits.BIT_SELECT, pressed)
                                        }
                                    )
                                    GamepadHoldButton(
                                        label = "START",
                                        accentColor = Color(0xFF94A3B8),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(32.dp)
                                            .testTag("xbox_btn_start"),
                                        onPressChange = { pressed ->
                                            handleButtonPress(KeyEvent.KEYCODE_BUTTON_START, 1 shl XboxButtonBits.BIT_START, pressed)
                                        }
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFF141A29),
                                    border = BorderStroke(1.dp, Color(0x1EFFFFFF)),
                                    modifier = Modifier.clickable { onOpenEditName() }
                                ) {
                                    Text(
                                        text = "$controllerName · P$assignedSlot",
                                        color = Color(0xFF94A3B8),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // ── RIGHT ZONE: FACE BUTTONS (TOP-OUTER) + RIGHT STICK (BOTTOM-INNER) ──
                            Box(
                                modifier = Modifier
                                    .weight(1.15f)
                                    .fillMaxHeight()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(faceClusterSize)
                                        .clip(CircleShape)
                                        .background(Color(0xFF090C14))
                                        .border(1.2.dp, Color(0x24FFFFFF), CircleShape)
                                        .padding(6.dp)
                                        .testTag("xbox_xyab_cluster")
                                ) {
                                    XboxFaceButton(
                                        letter = if (isPpssppMode) "△" else "Y",
                                        accentColor = if (isPpssppMode) pspGreen else AmberAccent,
                                        buttonSize = faceBtnSize,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .testTag("xbox_btn_y"),
                                        onPressChange = { pressed ->
                                            handleButtonPress(KeyEvent.KEYCODE_BUTTON_Y, 1 shl XboxButtonBits.BIT_Y, pressed)
                                        }
                                    )
                                    XboxFaceButton(
                                        letter = if (isPpssppMode) "×" else "A",
                                        accentColor = if (isPpssppMode) pspBlue else EmeraldSuccess,
                                        buttonSize = faceBtnSize,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .testTag("xbox_btn_a"),
                                        onPressChange = { pressed ->
                                            handleButtonPress(KeyEvent.KEYCODE_BUTTON_A, 1 shl XboxButtonBits.BIT_A, pressed)
                                        }
                                    )
                                    XboxFaceButton(
                                        letter = if (isPpssppMode) "□" else "X",
                                        accentColor = if (isPpssppMode) pspPink else CyanPrimary,
                                        buttonSize = faceBtnSize,
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .testTag("xbox_btn_x"),
                                        onPressChange = { pressed ->
                                            handleButtonPress(KeyEvent.KEYCODE_BUTTON_X, 1 shl XboxButtonBits.BIT_X, pressed)
                                        }
                                    )
                                    XboxFaceButton(
                                        letter = if (isPpssppMode) "○" else "B",
                                        accentColor = if (isPpssppMode) pspRed else CoralAccent,
                                        buttonSize = faceBtnSize,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .testTag("xbox_btn_b"),
                                        onPressChange = { pressed ->
                                            handleButtonPress(KeyEvent.KEYCODE_BUTTON_B, 1 shl XboxButtonBits.BIT_B, pressed)
                                        }
                                    )
                                }

                                Row(
                                    modifier = Modifier.align(Alignment.BottomStart),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GamepadHoldButton(
                                        label = if (isPpssppMode) "LOAD" else "R3",
                                        accentColor = VioletSecondary,
                                        modifier = Modifier
                                            .size(width = microBtnW, height = microBtnH)
                                            .testTag("xbox_btn_r3"),
                                        onPressChange = { pressed ->
                                            handleButtonPress(KeyEvent.KEYCODE_BUTTON_THUMBR, 1 shl XboxButtonBits.BIT_THUMBR, pressed)
                                        }
                                    )
                                    SmoothAnalogJoystick(
                                        stickLabel = if (isPpssppMode) "CAM" else "RS",
                                        accentColor = VioletSecondary,
                                        sensitivity = joystickSensitivity,
                                        currentX = rightStickX,
                                        currentY = rightStickY,
                                        onAxisChanged = { nx, ny ->
                                            rightStickX = nx
                                            rightStickY = ny
                                            pushGamepadFrame()
                                        },
                                        modifier = Modifier
                                            .size(stickSize)
                                            .testTag("xbox_right_analog_square_box")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── PPSSPP ENABLED POPUP: "Switch to PSP layout?" ──
        if (showSwitchToPspLayoutDialog) {
            Dialog(onDismissRequest = { showSwitchToPspLayoutDialog = false }) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF0E1320),
                    border = BorderStroke(1.dp, Color(0x2AFFFFFF)),
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .testTag("psp_layout_prompt_dialog")
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "PPSSPP MODE",
                                color = pspBlue,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.2.sp
                            )
                            Text(
                                text = "Switch to PSP layout?",
                                color = Color(0xFFF8FAFC),
                                fontFamily = DisplayFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    showSwitchToPspLayoutDialog = false
                                    onSetPspLayoutActive(false)
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("psp_prompt_keep_xbox_btn")
                            ) {
                                Text(
                                    text = "Keep Xbox",
                                    color = Color(0xFFCBD5E1),
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                            Button(
                                onClick = {
                                    showSwitchToPspLayoutDialog = false
                                    resetAllControls(ppssppFlag = true)
                                    onSetPspLayoutActive(true)
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = pspBlue,
                                    contentColor = Color(0xFF070A12)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("psp_prompt_switch_psp_btn")
                            ) {
                                Text(
                                    text = "Switch to PSP",
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Redesigned PSP Handheld Deck:
 * - Fully responsive via BoxWithConstraints so ZERO buttons clip on any phone aspect ratio.
 * - Features a MUCH LARGER, comfortable PSP Analog Stick positioned naturally beside the D-Pad
 *   for effortless thumb steering & diagonal precision.
 * - Matches RNA TV's sleek Obsidian / Glass / Sapphire styling.
 */
@Composable
private fun PspGoNoScreenGamepadView(
    assignedSlot: Int,
    leftStickX: Float,
    leftStickY: Float,
    joystickSensitivity: Float,
    showModeDropdown: Boolean,
    onToggleModeDropdown: (Boolean) -> Unit,
    onSelectMode: (String) -> Unit,
    onSwitchToXboxLayout: () -> Unit,
    onAnalogAxisChanged: (Float, Float) -> Unit,
    onDpadDirectionChanged: (up: Boolean, down: Boolean, left: Boolean, right: Boolean) -> Unit,
    onButtonPress: (keyCode: Int, maskBit: Int, pressed: Boolean) -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onDisconnect: () -> Unit,
    onClose: () -> Unit
) {
    val pspBlue = Color(0xFF5DA9FF)
    val pspGreen = Color(0xFF4ADE80)
    val pspRed = Color(0xFFFF6B6B)
    val pspPink = Color(0xFFF48FB1)
    val ringBorderBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0x5593C5FD),
                Color(0x18FFFFFF),
                Color(0x4560A5FA)
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("psp_go_controller_landscape_root")
    ) {
        val rootW = maxWidth
        val rootH = maxHeight
        val shoulderH = (rootH * 0.13f).coerceIn(36.dp, 46.dp)
        val shoulderW = (rootW * 0.21f).coerceIn(104.dp, 168.dp)
        val deckH = (rootH - shoulderH - 8.dp).coerceAtLeast(180.dp)

        // Generously sized PSP Analog Stick + balanced D-Pad & Face wells that always fit cleanly
        val dpadWellSize = minOf(deckH * 0.62f, rootW * 0.22f).coerceIn(112.dp, 160.dp)
        val analogStickSize = minOf(deckH * 0.58f, rootW * 0.21f).coerceIn(112.dp, 154.dp)
        val faceWellSize = minOf(deckH * 0.68f, rootW * 0.24f).coerceIn(120.dp, 174.dp)
        val faceBtnSize = (faceWellSize * 0.30f).coerceIn(36.dp, 52.dp)
        val guideSize = (deckH * 0.20f).coerceIn(40.dp, 52.dp)

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ── TOP SHOULDER ROW: [L Bumper] — [Compact Glass Control Island] — [R Bumper] ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(shoulderH),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PspShoulderBumper(
                    label = "L",
                    accentColor = pspBlue,
                    isLeft = true,
                    modifier = Modifier
                        .width(shoulderW)
                        .fillMaxHeight()
                        .testTag("psp_btn_l"),
                    onPressChange = { pressed ->
                        onButtonPress(KeyEvent.KEYCODE_BUTTON_L1, 1 shl XboxButtonBits.BIT_LB, pressed)
                    }
                )

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF101522),
                    border = BorderStroke(1.dp, Color(0x24FFFFFF))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onToggleModeDropdown(true) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(pspBlue)
                                )
                                Text(
                                    text = "PSP #$assignedSlot",
                                    color = Color(0xFFF1F5F9),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(15.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showModeDropdown,
                                onDismissRequest = { onToggleModeDropdown(false) },
                                modifier = Modifier.background(Color(0xFF121826))
                            ) {
                                DropdownMenuItem(
                                    text = { Text("TV Remote", color = Color.White, fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold) },
                                    onClick = { onSelectMode("REMOTE") }
                                )
                                DropdownMenuItem(
                                    text = { Text("Switch to Xbox Layout", color = EmeraldSuccess, fontFamily = BodyFontFamily, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        onToggleModeDropdown(false)
                                        onSwitchToXboxLayout()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Google AI API Key", color = AmberAccent, fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold) },
                                    onClick = { onSelectMode("API_KEY") }
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF162235),
                            border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .clickable { onSwitchToXboxLayout() }
                                .testTag("psp_switch_to_xbox_btn")
                        ) {
                            Text(
                                text = "XBOX",
                                color = EmeraldSuccess,
                                fontFamily = MonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.9.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }

                        GamepadHoldButton(
                            label = "MENU",
                            accentColor = Color(0xFF94A3B8),
                            modifier = Modifier
                                .width(48.dp)
                                .height(26.dp)
                                .testTag("psp_btn_menu"),
                            onPressChange = { pressed ->
                                onButtonPress(KeyEvent.KEYCODE_BUTTON_L2, 1 shl XboxButtonBits.BIT_LT, pressed)
                            }
                        )

                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("psp_fullscreen_btn")
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = if (isFullscreen) "Exit Full Screen" else "Full Screen",
                                tint = if (isFullscreen) pspBlue else Color(0xFFCBD5E1),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(onClick = onDisconnect, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.LinkOff, contentDescription = "Unpair", tint = CoralAccent, modifier = Modifier.size(15.dp))
                        }
                        IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFE2E8F0), modifier = Modifier.size(17.dp))
                        }
                    }
                }

                PspShoulderBumper(
                    label = "R",
                    accentColor = pspBlue,
                    isLeft = false,
                    modifier = Modifier
                        .width(shoulderW)
                        .fillMaxHeight()
                        .testTag("psp_btn_r"),
                    onPressChange = { pressed ->
                        onButtonPress(KeyEvent.KEYCODE_BUTTON_R1, 1 shl XboxButtonBits.BIT_RB, pressed)
                    }
                )
            }

            // ── MAIN PSP OBSIDIAN HANDHELD DECK ──
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = Color(0xFF0E1320),
                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // ── LEFT: D-PAD RING + LARGE PSP ANALOG STICK SIDE BY SIDE (STAGGERED ERGONOMICALLY) ──
                    Row(
                        modifier = Modifier
                            .weight(1.45f)
                            .fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.Start),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Top)
                                .padding(top = 4.dp)
                                .size(dpadWellSize)
                                .clip(CircleShape)
                                .background(Color(0xFF090C14))
                                .border(width = 2.dp, brush = ringBorderBrush, shape = CircleShape)
                                .padding(10.dp)
                                .testTag("psp_dpad_ring_well"),
                            contentAlignment = Alignment.Center
                        ) {
                            PspSlideableDpad(
                                accentColor = pspBlue,
                                onDirectionChanged = onDpadDirectionChanged,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // BIG, COMFORTABLE PSP ANALOG STICK
                        Box(
                            modifier = Modifier
                                .align(Alignment.Bottom)
                                .padding(bottom = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PspGoKnurledAnalogNub(
                                currentX = leftStickX,
                                currentY = leftStickY,
                                sensitivity = joystickSensitivity,
                                onAxisChanged = onAnalogAxisChanged,
                                modifier = Modifier
                                    .size(analogStickSize)
                                    .testTag("psp_analog_nub")
                            )
                        }
                    }

                    // ── CENTER SPINE: RNA GUIDE ORB + SELECT / START CAPSULES ──
                    Column(
                        modifier = Modifier
                            .weight(0.55f)
                            .fillMaxHeight()
                            .padding(horizontal = 6.dp),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        var rnaGuidePressed by remember { mutableStateOf(false) }
                        val currentPspGuidePress by rememberUpdatedState<(Boolean) -> Unit> { down ->
                            onButtonPress(KeyEvent.KEYCODE_BUTTON_MODE, 1 shl XboxButtonBits.BIT_MODE, down)
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (rnaGuidePressed) pspBlue else Color(0xFF131A2B),
                            border = BorderStroke(1.8.dp, if (rnaGuidePressed) Color.White else pspBlue.copy(alpha = 0.75f)),
                            modifier = Modifier
                                .size(guideSize)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        rnaGuidePressed = true
                                        currentPspGuidePress(true)
                                        waitForUpOrCancellation()
                                        rnaGuidePressed = false
                                        currentPspGuidePress(false)
                                    }
                                }
                                .testTag("psp_btn_rna_guide")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_foreground_img),
                                    contentDescription = "RNA Guide Button",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(guideSize * 0.72f)
                                        .clip(CircleShape)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("psp_select_start_pod"),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            GamepadHoldButton(
                                label = "SELECT",
                                accentColor = Color(0xFF94A3B8),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .testTag("psp_btn_select"),
                                onPressChange = { pressed ->
                                    onButtonPress(KeyEvent.KEYCODE_BUTTON_SELECT, 1 shl XboxButtonBits.BIT_SELECT, pressed)
                                }
                            )
                            GamepadHoldButton(
                                label = "START",
                                accentColor = pspBlue,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .testTag("psp_btn_start"),
                                onPressChange = { pressed ->
                                    onButtonPress(KeyEvent.KEYCODE_BUTTON_START, 1 shl XboxButtonBits.BIT_START, pressed)
                                }
                            )
                        }
                    }

                    // ── RIGHT: PLAYSTATION △ ○ × □ RING WELL ──
                    Box(
                        modifier = Modifier
                            .weight(1.0f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Box(
                            modifier = Modifier
                                .size(faceWellSize)
                                .clip(CircleShape)
                                .background(Color(0xFF090C14))
                                .border(width = 2.dp, brush = ringBorderBrush, shape = CircleShape)
                                .padding(10.dp)
                                .testTag("psp_face_ring_well")
                        ) {
                            PspRingFaceButton(
                                symbol = "△",
                                accentColor = pspGreen,
                                buttonSize = faceBtnSize,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .testTag("psp_btn_triangle"),
                                onPressChange = { pressed ->
                                    onButtonPress(KeyEvent.KEYCODE_BUTTON_Y, 1 shl XboxButtonBits.BIT_Y, pressed)
                                }
                            )
                            PspRingFaceButton(
                                symbol = "×",
                                accentColor = pspBlue,
                                buttonSize = faceBtnSize,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .testTag("psp_btn_cross"),
                                onPressChange = { pressed ->
                                    onButtonPress(KeyEvent.KEYCODE_BUTTON_A, 1 shl XboxButtonBits.BIT_A, pressed)
                                }
                            )
                            PspRingFaceButton(
                                symbol = "□",
                                accentColor = pspPink,
                                buttonSize = faceBtnSize,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .testTag("psp_btn_square"),
                                onPressChange = { pressed ->
                                    onButtonPress(KeyEvent.KEYCODE_BUTTON_X, 1 shl XboxButtonBits.BIT_X, pressed)
                                }
                            )
                            PspRingFaceButton(
                                symbol = "○",
                                accentColor = pspRed,
                                buttonSize = faceBtnSize,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .testTag("psp_btn_circle"),
                                onPressChange = { pressed ->
                                    onButtonPress(KeyEvent.KEYCODE_BUTTON_B, 1 shl XboxButtonBits.BIT_B, pressed)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PspShoulderBumper(
    label: String,
    isLeft: Boolean,
    accentColor: Color = Color(0xFF60A5FA),
    modifier: Modifier = Modifier,
    onPressChange: (Boolean) -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }
    val currentOnPressChange by rememberUpdatedState(onPressChange)
    val shape = if (isLeft) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 12.dp)
    } else {
        RoundedCornerShape(topStart = 10.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 10.dp)
    }
    Surface(
        shape = shape,
        color = if (isPressed) accentColor else Color(0xFF121828),
        border = BorderStroke(1.2.dp, if (isPressed) Color.White else accentColor.copy(alpha = 0.42f)),
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                currentOnPressChange(true)
                waitForUpOrCancellation()
                isPressed = false
                currentOnPressChange(false)
            }
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (isPressed) Color(0xFF070A12) else Color(0xFFE2E8F0),
                fontFamily = DisplayFontFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        }
    }
}

@Composable
private fun PspSlideableDpad(
    onDirectionChanged: (up: Boolean, down: Boolean, left: Boolean, right: Boolean) -> Unit,
    accentColor: Color = Color(0xFF5DA9FF),
    modifier: Modifier = Modifier
) {
    var upHeld by remember { mutableStateOf(false) }
    var downHeld by remember { mutableStateOf(false) }
    var leftHeld by remember { mutableStateOf(false) }
    var rightHeld by remember { mutableStateOf(false) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    val currentOnDirectionChanged by rememberUpdatedState(onDirectionChanged)

    fun updateFromPoint(pos: Offset) {
        val cx = padSize.width / 2f
        val cy = padSize.height / 2f
        val r = (minOf(padSize.width, padSize.height) / 2f).coerceAtLeast(1f)
        val dx = (pos.x - cx) / r
        val dy = (pos.y - cy) / r
        val dist = hypot(dx, dy)
        if (dist < 0.16f) {
            if (upHeld || downHeld || leftHeld || rightHeld) {
                upHeld = false; downHeld = false; leftHeld = false; rightHeld = false
                currentOnDirectionChanged(false, false, false, false)
            }
            return
        }
        val nUp = dy < -0.26f
        val nDown = dy > 0.26f
        val nLeft = dx < -0.26f
        val nRight = dx > 0.26f
        if (nUp != upHeld || nDown != downHeld || nLeft != leftHeld || nRight != rightHeld) {
            upHeld = nUp; downHeld = nDown; leftHeld = nLeft; rightHeld = nRight
            currentOnDirectionChanged(nUp, nDown, nLeft, nRight)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .onSizeChanged { padSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    updateFromPoint(down.position)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change != null && change.pressed) {
                            updateFromPoint(change.position)
                            change.consume()
                        }
                    } while (event.changes.any { it.id == pointerId && it.pressed })
                    upHeld = false; downHeld = false; leftHeld = false; rightHeld = false
                    currentOnDirectionChanged(false, false, false, false)
                }
            }
    ) {
        val side = minOf(maxWidth, maxHeight)
        val armLong = (side * 0.35f).coerceIn(26.dp, 46.dp)
        val armShort = (side * 0.31f).coerceIn(24.dp, 42.dp)
        val centerDot = (side * 0.16f).coerceIn(14.dp, 22.dp)

        PspDpadKeyCap("▲", upHeld, accentColor, Modifier.align(Alignment.TopCenter).size(width = armShort, height = armLong))
        PspDpadKeyCap("▼", downHeld, accentColor, Modifier.align(Alignment.BottomCenter).size(width = armShort, height = armLong))
        PspDpadKeyCap("◀", leftHeld, accentColor, Modifier.align(Alignment.CenterStart).size(width = armLong, height = armShort))
        PspDpadKeyCap("▶", rightHeld, accentColor, Modifier.align(Alignment.CenterEnd).size(width = armLong, height = armShort))
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(centerDot)
                .clip(CircleShape)
                .background(Color(0xFF151C2C))
                .border(1.dp, Color(0x1EFFFFFF), CircleShape)
        )
    }
}

@Composable
private fun PspDpadKeyCap(
    glyph: String,
    pressed: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (pressed) accentColor else Color(0xFF181F31),
        border = BorderStroke(1.dp, if (pressed) Color.White else Color(0x28FFFFFF)),
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = glyph,
                color = if (pressed) Color(0xFF070A12) else Color(0xFFCBD5E1),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PspRingFaceButton(
    symbol: String,
    accentColor: Color,
    buttonSize: Dp = 46.dp,
    modifier: Modifier = Modifier,
    onPressChange: (Boolean) -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }
    val currentOnPressChange by rememberUpdatedState(onPressChange)
    Surface(
        shape = CircleShape,
        color = if (isPressed) accentColor else Color(0xFF151B2B),
        border = BorderStroke(1.5.dp, if (isPressed) Color.White else accentColor.copy(alpha = 0.55f)),
        modifier = modifier
            .size(buttonSize)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    currentOnPressChange(true)
                    waitForUpOrCancellation()
                    isPressed = false
                    currentOnPressChange(false)
                }
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = symbol,
                color = if (isPressed) Color(0xFF070A12) else accentColor,
                fontSize = if (buttonSize < 40.dp) 16.sp else 19.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

/**
 * Shared silky-smooth analog stick math:
 * - Circular vector normalization (diagonals match cardinal magnitude cleanly)
 * - Micro-deadzone (0.06f) remapped linearly to 0..1
 * - Subtle response curve (mag^1.18) scaled by customizable user sensitivity (0.4x..2.0x)
 * - Exponential smoothing (EMA) to eliminate touch-digitizer stair-stepping jitter
 */
private fun computeSmoothStickAxes(
    dx: Float,
    dy: Float,
    maxRadiusPx: Float,
    sensitivity: Float,
    prevX: Float,
    prevY: Float
): Pair<Float, Float> {
    val rawDist = hypot(dx, dy)
    if (rawDist <= 0.001f || maxRadiusPx <= 1f) return 0f to 0f

    val normalizedMag = (rawDist / maxRadiusPx).coerceIn(0f, 1f)
    val deadzone = 0.06f
    if (normalizedMag <= deadzone) return 0f to 0f

    val remapped = ((normalizedMag - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
    val curved = remapped.pow(1.18f)
    val scaledMag = (curved * sensitivity).coerceIn(0f, 1f)

    val dirX = dx / rawDist
    val dirY = dy / rawDist
    val targetX = (dirX * scaledMag).coerceIn(-1f, 1f)
    val targetY = (dirY * scaledMag).coerceIn(-1f, 1f)

    val smoothing = 0.55f
    val outX = prevX + (targetX - prevX) * smoothing
    val outY = prevY + (targetY - prevY) * smoothing
    return outX.coerceIn(-1f, 1f) to outY.coerceIn(-1f, 1f)
}

/**
 * Large, high-precision PSP Analog Stick with responsive concave thumb cap,
 * subtle directional ring guide, and multi-touch pointer-ID tracking.
 */
@Composable
private fun PspGoKnurledAnalogNub(
    currentX: Float,
    currentY: Float,
    sensitivity: Float,
    onAxisChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var isEngaged by remember { mutableStateOf(false) }
    val currentOnAxisChanged by rememberUpdatedState(onAxisChanged)
    val currentSensitivity by rememberUpdatedState(sensitivity)

    BoxWithConstraints(
        modifier = modifier
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF141B2D), Color(0xFF090C14))
                )
            )
            .border(
                width = 2.dp,
                color = if (isEngaged) Color(0xFF60A5FA) else Color(0x3893C5FD),
                shape = CircleShape
            )
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    isEngaged = true
                    var smoothX = 0f
                    var smoothY = 0f
                    val centerX = boxSize.width / 2f
                    val centerY = boxSize.height / 2f
                    val maxRadius = (minOf(boxSize.width, boxSize.height) * 0.38f).coerceAtLeast(1f)

                    fun emitFrom(pos: Offset) {
                        val (nx, ny) = computeSmoothStickAxes(
                            dx = pos.x - centerX,
                            dy = pos.y - centerY,
                            maxRadiusPx = maxRadius,
                            sensitivity = currentSensitivity,
                            prevX = smoothX,
                            prevY = smoothY
                        )
                        smoothX = nx
                        smoothY = ny
                        currentOnAxisChanged(nx, ny)
                    }

                    emitFrom(down.position)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change != null && change.pressed) {
                            emitFrom(change.position)
                            change.consume()
                        }
                    } while (event.changes.any { it.id == pointerId && it.pressed })

                    isEngaged = false
                    currentOnAxisChanged(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val capSize = (minOf(maxWidth, maxHeight) * 0.46f).coerceIn(48.dp, 68.dp)

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color(0xFF60A5FA).copy(alpha = if (isEngaged) 0.24f else 0.10f),
                radius = size.minDimension * 0.36f,
                style = Stroke(width = 1.2.dp.toPx())
            )
            val tickR = size.minDimension * 0.44f
            val tickColor = Color.White.copy(alpha = 0.14f)
            drawCircle(color = tickColor, radius = 2.dp.toPx(), center = Offset(center.x, center.y - tickR))
            drawCircle(color = tickColor, radius = 2.dp.toPx(), center = Offset(center.x, center.y + tickR))
            drawCircle(color = tickColor, radius = 2.dp.toPx(), center = Offset(center.x - tickR, center.y))
            drawCircle(color = tickColor, radius = 2.dp.toPx(), center = Offset(center.x + tickR, center.y))
        }

        val travelPx = (minOf(boxSize.width, boxSize.height) * 0.27f).coerceAtLeast(1f)
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (currentX * travelPx).roundToInt(),
                        y = (currentY * travelPx).roundToInt()
                    )
                }
                .size(capSize)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = if (isEngaged) {
                            listOf(Color(0xFF3B82F6), Color(0xFF1E3A6E))
                        } else {
                            listOf(Color(0xFF283247), Color(0xFF171E2E))
                        }
                    )
                )
                .border(1.8.dp, if (isEngaged) Color(0xFFBFDBFE) else Color(0x4893C5FD), CircleShape)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = size.width / 6f
                val dotColor = Color.White.copy(alpha = if (isEngaged) 0.34f else 0.18f)
                for (gx in 1..5) {
                    for (gy in 1..5) {
                        val px = gx * step
                        val py = gy * step
                        if (hypot(px - size.width / 2f, py - size.height / 2f) < size.width * 0.35f) {
                            drawCircle(color = dotColor, radius = 1.8f, center = Offset(px, py))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Sleek Multi-Touch Circular Analog Joystick for Xbox / PPSSPP Dual-Stick Layout.
 */
@Composable
private fun SmoothAnalogJoystick(
    stickLabel: String,
    accentColor: Color,
    sensitivity: Float,
    currentX: Float,
    currentY: Float,
    onAxisChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var isEngaged by remember { mutableStateOf(false) }
    val currentOnAxisChanged by rememberUpdatedState(onAxisChanged)
    val currentSensitivity by rememberUpdatedState(sensitivity)

    BoxWithConstraints(
        modifier = modifier
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF141B2D), Color(0xFF090C14))
                )
            )
            .border(
                width = 1.8.dp,
                color = if (isEngaged) accentColor else accentColor.copy(alpha = 0.38f),
                shape = CircleShape
            )
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    isEngaged = true
                    var smoothX = 0f
                    var smoothY = 0f
                    val centerX = boxSize.width / 2f
                    val centerY = boxSize.height / 2f
                    val maxRadius = (minOf(boxSize.width, boxSize.height) * 0.40f).coerceAtLeast(1f)

                    fun emitFrom(pos: Offset) {
                        val (nx, ny) = computeSmoothStickAxes(
                            dx = pos.x - centerX,
                            dy = pos.y - centerY,
                            maxRadiusPx = maxRadius,
                            sensitivity = currentSensitivity,
                            prevX = smoothX,
                            prevY = smoothY
                        )
                        smoothX = nx
                        smoothY = ny
                        currentOnAxisChanged(nx, ny)
                    }

                    emitFrom(down.position)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change != null && change.pressed) {
                            emitFrom(change.position)
                            change.consume()
                        }
                    } while (event.changes.any { it.id == pointerId && it.pressed })

                    isEngaged = false
                    currentOnAxisChanged(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val capSize = (minOf(maxWidth, maxHeight) * 0.44f).coerceIn(36.dp, 54.dp)

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = accentColor.copy(alpha = if (isEngaged) 0.22f else 0.08f),
                radius = size.minDimension * 0.34f,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        val maxOffsetPx = (minOf(boxSize.width, boxSize.height) * 0.27f).coerceAtLeast(1f)
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (currentX * maxOffsetPx).roundToInt(),
                        y = (currentY * maxOffsetPx).roundToInt()
                    )
                }
                .size(capSize)
                .clip(CircleShape)
                .background(if (isEngaged) accentColor else Color(0xFF1F283D))
                .border(1.5.dp, if (isEngaged) Color.White else accentColor.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stickLabel.take(3),
                color = if (isEngaged) Color(0xFF070A12) else Color(0xFFCBD5E1),
                fontFamily = MonoFontFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun XboxFaceButton(
    letter: String,
    accentColor: Color,
    buttonSize: Dp = 42.dp,
    modifier: Modifier = Modifier,
    onPressChange: (Boolean) -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }
    val currentOnPressChange by rememberUpdatedState(onPressChange)
    Surface(
        shape = CircleShape,
        color = if (isPressed) accentColor else Color(0xFF151C2D),
        border = BorderStroke(1.5.dp, if (isPressed) Color.White else accentColor.copy(alpha = 0.7f)),
        modifier = modifier
            .size(buttonSize)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    currentOnPressChange(true)
                    waitForUpOrCancellation()
                    isPressed = false
                    currentOnPressChange(false)
                }
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = letter,
                color = if (isPressed) Color(0xFF070A12) else accentColor,
                fontFamily = DisplayFontFamily,
                fontSize = if (buttonSize < 38.dp) 15.sp else 18.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
private fun GamepadHoldButton(
    label: String,
    subLabel: String? = null,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onPressChange: (Boolean) -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }
    val currentOnPressChange by rememberUpdatedState(onPressChange)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isPressed) accentColor else Color(0xFF151B2B),
        border = BorderStroke(1.dp, if (isPressed) Color.White else accentColor.copy(alpha = 0.45f)),
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                currentOnPressChange(true)
                waitForUpOrCancellation()
                isPressed = false
                currentOnPressChange(false)
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                color = if (isPressed) Color(0xFF070A12) else Color(0xFFE2E8F0),
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (!subLabel.isNullOrBlank()) {
                Text(
                    text = subLabel,
                    color = if (isPressed) Color(0xFF070A12) else accentColor,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TvExportedAppIcon(
    app: ExportedTvAppInfo,
    modifier: Modifier = Modifier
) {
    val decodedBitmap = remember(app.packageName, app.iconBase64) {
        app.iconBase64?.takeIf { it.isNotBlank() }?.let { decodeDataUriToImageBitmap(it) }
    }

    if (decodedBitmap != null) {
        Image(
            bitmap = decodedBitmap,
            contentDescription = app.title,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(CircleShape)
        )
    } else if (app.packageName == "com.rna.tv.ai.app") {
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_foreground_img),
            contentDescription = app.title,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(CircleShape)
        )
    } else {
        Surface(
            shape = CircleShape,
            color = Color(0xFF2A3250),
            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f)),
            modifier = modifier
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = app.title.take(2).uppercase(),
                    color = CyanPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
