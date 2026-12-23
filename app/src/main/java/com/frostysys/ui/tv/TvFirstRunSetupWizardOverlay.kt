package com.frostysys.ui.tv

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Input
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.RnaTvInputMethodService
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.BodyFontFamily
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

private val WizardCanvasBg = Color(0xFF070A12)
private val WizardSurface = Color(0xFF101522)
private val WizardCardBg = Color(0xFF161D2E)
private val WizardCardFocused = Color(0xFF212C45)
private val WizardBorder = Color(0x28FFFFFF)
private val WizardTextMuted = Color(0xFF94A3B8)

private fun isUsageAccessGranted(context: Context): Boolean {
    return try {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }
}

private fun isOverlayPermissionGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    } else {
        true
    }
}

private fun openTvPermissionIntent(context: Context, vararg intents: Intent, fallbackToast: String) {
    for (intent in intents) {
        val launched = runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (launched) return
    }
    Toast.makeText(context, fallbackToast, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun TvFirstRunSetupWizardOverlay(
    initialProfile: TvUserProfile,
    selectedAppIconShape: TvAppIconShape,
    singleRowHomeApps: Boolean,
    showRecentAppsRow: Boolean,
    splashScreenEnabled: Boolean,
    ambientIdleMinutes: Int,
    initialReplaceGoogleAssistant: Boolean = false,
    onCompleteSetup: (
        updatedProfile: TvUserProfile,
        chosenShape: TvAppIconShape,
        singleRow: Boolean,
        showRecent: Boolean,
        splashOn: Boolean,
        ambientMins: Int,
        askWhoIsWatching: Boolean,
        replaceGoogleAssistant: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val wizardPrefs = remember {
        context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
    }

    var step by remember { mutableIntStateOf(0) }
    var profileName by remember { mutableStateOf(initialProfile.name.ifBlank { "Main" }) }
    var selectedAvatarUri by remember {
        mutableStateOf(initialProfile.avatarUri.ifBlank { PRESET_PROFILE_AVATARS.first().presetUri })
    }
    var chosenWallpaperMode by remember {
        mutableStateOf(
            if (initialProfile.wallpaperModeType == "LIVE" && initialProfile.liveWallpaperUri.isNotBlank()) "LIVE" else "STATIC"
        )
    }
    var chosenStaticWallpaper by remember {
        mutableStateOf(
            RnaWallpaperRepository.resolveValidActiveWallpaperUri(
                context,
                initialProfile.wallpaperUri.ifBlank { RnaWallpaperRepository.DEFAULT_WALLPAPER_URI }
            )
        )
    }
    var chosenLiveWallpaper by remember {
        mutableStateOf(initialProfile.liveWallpaperUri.ifBlank { BUNDLED_LIVE_WALLPAPERS.first().uri })
    }
    var chosenAmbientMins by remember { mutableIntStateOf(if (ambientIdleMinutes >= 0) ambientIdleMinutes else 5) }
    var chosenShape by remember { mutableStateOf(selectedAppIconShape) }
    var chosenSingleRow by remember { mutableStateOf(singleRowHomeApps) }
    var chosenShowRecent by remember { mutableStateOf(showRecentAppsRow) }
    var chosenAutoLoadWallpapers by remember {
        mutableStateOf(RnaWallpaperRepository.isAutoLoadEnabled(context))
    }
    var chosenSplash by remember { mutableStateOf(splashScreenEnabled) }
    var chosenAskWhoWatching by remember {
        mutableStateOf(wizardPrefs.getBoolean("ask_who_is_watching_on_boot", false))
    }
    var chosenReplaceGoogleAssistant by remember { mutableStateOf(initialReplaceGoogleAssistant) }
    val wizardWallpapers by RnaWallpaperRepository.wallpapers.collectAsState()

    val availableBootSources = remember {
        TvInputSourceManager.getAvailableSourceOptions(context, includePreviousOption = true)
    }
    var chosenBootSourceId by remember {
        mutableStateOf(RnaTriggersStore.getBootDefaultHdmiSourceId(wizardPrefs))
    }

    var isAccessibilityReady by remember {
        mutableStateOf(RnaHomeInterceptorService.isAccessibilityServiceEnabled(context))
    }
    var isOverlayReady by remember {
        mutableStateOf(isOverlayPermissionGranted(context))
    }
    var isUsageReady by remember {
        mutableStateOf(isUsageAccessGranted(context))
    }
    var isRnaImeActiveNow by remember {
        mutableStateOf(RnaTvInputMethodService.isDefaultSystemIme(context))
    }
    var showNameKeyboard by remember { mutableStateOf(false) }

    val step0Focus = remember { FocusRequester() }
    val step1Focus = remember { FocusRequester() }
    val step2Focus = remember { FocusRequester() }
    val step3Focus = remember { FocusRequester() }
    val nextBtnFocus = remember { FocusRequester() }

    val noAnim = TvPerformanceMode.animationsDisabled

    LaunchedEffect(step, showNameKeyboard) {
        if (!showNameKeyboard) {
            delay(if (noAnim) 20L else 70L)
            when (step) {
                0 -> step0Focus.safeRequestFocus()
                1 -> step1Focus.safeRequestFocus()
                2 -> step2Focus.safeRequestFocus()
                else -> step3Focus.safeRequestFocus()
            }
        }
    }

    LaunchedEffect(step) {
        if (step == 3) {
            wizardPrefs.edit().putBoolean(RnaHomeInterceptorService.KEY_INTERCEPT_HOME, true).apply()
            while (step == 3) {
                isAccessibilityReady = RnaHomeInterceptorService.isAccessibilityServiceEnabled(context)
                isOverlayReady = isOverlayPermissionGranted(context)
                isUsageReady = isUsageAccessGranted(context)
                isRnaImeActiveNow = RnaTvInputMethodService.isDefaultSystemIme(context)
                delay(1000L)
            }
        }
    }

    val handleBack: () -> Unit = {
        when {
            showNameKeyboard -> showNameKeyboard = false
            step > 0 -> step--
        }
    }

    val stepTitles = listOf(
        "Profile",
        "Look & Wallpaper",
        "Boot Source & Ambient",
        "Permissions"
    )

    Dialog(
        onDismissRequest = handleBack,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        EnableSystemKeyboardInDialog()

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(WizardCanvasBg)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown &&
                        (keyEvent.key == Key.Back || keyEvent.key == Key.Escape)
                    ) {
                        if (showNameKeyboard || step > 0) {
                            handleBack()
                            true
                        } else {
                            true
                        }
                    } else {
                        false
                    }
                }
                .testTag("tv_first_run_setup_wizard")
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = WizardSurface),
                border = BorderStroke(1.2.dp, WizardBorder),
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.90f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Compact Top Progress Header
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "RNA. TV",
                                    color = CyanPrimary,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                                Text(
                                    text = stepTitles.getOrElse(step) { "Setup" },
                                    color = Color.White,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "${step + 1} / ${stepTitles.size}",
                                color = WizardTextMuted,
                                fontFamily = MonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            stepTitles.indices.forEach { idx ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(
                                            when {
                                                idx < step -> EmeraldSuccess
                                                idx == step -> CyanPrimary
                                                else -> Color(0xFF232B3E)
                                            }
                                        )
                                )
                            }
                        }
                    }

                    // Middle Body (Strictly bounded with weight(1f) so footer is ALWAYS visible on TV)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    ) {
                        PerfAnimatedContent(
                            targetState = step,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "WizardStepContent"
                        ) { currentStep ->
                            when (currentStep) {
                                // STEP 0: PROFILE
                                0 -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = WizardCardBg,
                                                border = BorderStroke(2.dp, CyanPrimary),
                                                modifier = Modifier.size(74.dp)
                                            ) {
                                                TvProfileAvatarImage(
                                                    avatarUri = selectedAvatarUri,
                                                    contentDescription = profileName,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }

                                            OutlinedTextField(
                                                value = profileName,
                                                onValueChange = { if (it.length <= 24) profileName = it },
                                                singleLine = true,
                                                label = {
                                                    Text(
                                                        "Profile Name",
                                                        fontFamily = BodyFontFamily,
                                                        fontSize = 12.sp
                                                    )
                                                },
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                                keyboardActions = KeyboardActions(onDone = {
                                                    nextBtnFocus.safeRequestFocus()
                                                }),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = Color.White,
                                                    unfocusedBorderColor = CyanPrimary.copy(alpha = 0.55f),
                                                    focusedTextColor = Color.White,
                                                    unfocusedTextColor = Color.White,
                                                    focusedLabelColor = CyanPrimary,
                                                    unfocusedLabelColor = WizardTextMuted,
                                                    cursorColor = CyanPrimary,
                                                    focusedContainerColor = WizardCardFocused,
                                                    unfocusedContainerColor = WizardCardBg
                                                ),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .focusRequester(step0Focus)
                                                    .testTag("wizard_profile_name_input")
                                            )

                                            WizardActionChipButton(
                                                label = "Keyboard",
                                                icon = Icons.Default.Keyboard,
                                                accentColor = CyanPrimary,
                                                onClick = { showNameKeyboard = true },
                                                testTag = "wizard_profile_name_btn"
                                            )
                                        }

                                        WizardToggleRow(
                                            title = "Ask Who's Watching on Boot",
                                            checked = chosenAskWhoWatching,
                                            onToggle = { chosenAskWhoWatching = !chosenAskWhoWatching },
                                            testTag = "wizard_ask_who_watching_toggle"
                                        )

                                        Text(
                                            text = "Avatar",
                                            color = Color.White,
                                            fontFamily = DisplayFontFamily,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )

                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)
                                        ) {
                                            items(PRESET_PROFILE_AVATARS, key = { it.id }) { preset ->
                                                val isSel = selectedAvatarUri == preset.presetUri
                                                var avFocused by remember { mutableStateOf(false) }
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                                    modifier = Modifier
                                                        .onFocusChanged { avFocused = it.isFocused }
                                                        .clickable { selectedAvatarUri = preset.presetUri }
                                                        .testTag("wizard_avatar_${preset.id}")
                                                ) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = WizardCardBg,
                                                        border = BorderStroke(
                                                            width = if (avFocused || isSel) 2.5.dp else 1.dp,
                                                            color = when {
                                                                avFocused -> Color.White
                                                                isSel -> CyanPrimary
                                                                else -> WizardBorder
                                                            }
                                                        ),
                                                        modifier = Modifier.size(64.dp)
                                                    ) {
                                                        TvProfileAvatarImage(
                                                            avatarUri = preset.presetUri,
                                                            contentDescription = preset.label,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                    Text(
                                                        text = preset.label,
                                                        color = if (avFocused || isSel) Color.White else WizardTextMuted,
                                                        fontFamily = BodyFontFamily,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = if (isSel || avFocused) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // STEP 1: LOOK & WALLPAPER
                                1 -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            listOf("STATIC" to "Static", "LIVE" to "Live").forEachIndexed { idx, (modeKey, label) ->
                                                val isSelected = chosenWallpaperMode == modeKey
                                                WizardChoiceChip(
                                                    label = label,
                                                    selected = isSelected,
                                                    onClick = { chosenWallpaperMode = modeKey },
                                                    modifier = if (idx == 0) Modifier.focusRequester(step1Focus) else Modifier,
                                                    testTag = "wizard_wp_mode_${modeKey.lowercase()}"
                                                )
                                            }
                                        }

                                        if (chosenWallpaperMode == "STATIC") {
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)
                                            ) {
                                                items(wizardWallpapers.take(12), key = { it.fileName }) { wpEntry ->
                                                    val uri = wpEntry.uri
                                                    val isSel = chosenStaticWallpaper == uri
                                                    var wpFocused by remember { mutableStateOf(false) }
                                                    val imageRequest = remember(uri) {
                                                        ImageRequest.Builder(context)
                                                            .data(uri)
                                                            .size(320, 180)
                                                            .bitmapConfig(Bitmap.Config.RGB_565)
                                                            .crossfade(false)
                                                            .build()
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .width(184.dp)
                                                            .height(104.dp)
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .background(WizardCardBg)
                                                            .border(
                                                                width = if (wpFocused || isSel) 2.5.dp else 1.dp,
                                                                color = when {
                                                                    wpFocused -> Color.White
                                                                    isSel -> CyanPrimary
                                                                    else -> WizardBorder
                                                                },
                                                                shape = RoundedCornerShape(14.dp)
                                                            )
                                                            .onFocusChanged { wpFocused = it.isFocused }
                                                            .clickable {
                                                                chosenWallpaperMode = "STATIC"
                                                                chosenStaticWallpaper = uri
                                                            }
                                                            .testTag("wizard_static_wp_${uri.hashCode()}")
                                                    ) {
                                                        AsyncImage(
                                                            model = imageRequest,
                                                            contentDescription = "Wallpaper",
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                        if (isSel) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier
                                                                    .align(Alignment.TopEnd)
                                                                    .padding(6.dp)
                                                                    .size(22.dp)
                                                                    .clip(CircleShape)
                                                                    .background(CyanPrimary)
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Check,
                                                                    contentDescription = "Selected",
                                                                    tint = WizardCanvasBg,
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)
                                            ) {
                                                items(BUNDLED_LIVE_WALLPAPERS, key = { it.id }) { liveItem ->
                                                    val isSel = chosenLiveWallpaper == liveItem.uri
                                                    var liveFocused by remember { mutableStateOf(false) }
                                                    val liveTitle = remember(liveItem.uri) {
                                                        liveItem.uri
                                                            .substringAfterLast('/')
                                                            .substringBeforeLast('.')
                                                            .replace(Regex("^live_wp_\\d+_"), "")
                                                            .split('_')
                                                            .filter { it.isNotBlank() }
                                                            .joinToString(" ") { part ->
                                                                part.replaceFirstChar { it.uppercase() }
                                                            }
                                                            .ifBlank { "Live Wallpaper" }
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .width(184.dp)
                                                            .height(104.dp)
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .background(if (liveFocused) WizardCardFocused else WizardCardBg)
                                                            .border(
                                                                width = if (liveFocused || isSel) 2.5.dp else 1.dp,
                                                                color = when {
                                                                    liveFocused -> Color.White
                                                                    isSel -> CyanPrimary
                                                                    else -> WizardBorder
                                                                },
                                                                shape = RoundedCornerShape(14.dp)
                                                            )
                                                            .onFocusChanged { liveFocused = it.isFocused }
                                                            .clickable {
                                                                chosenWallpaperMode = "LIVE"
                                                                chosenLiveWallpaper = liveItem.uri
                                                            }
                                                            .padding(12.dp)
                                                            .testTag("wizard_live_wp_${liveItem.id}")
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.fillMaxSize(),
                                                            verticalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.PlayArrow,
                                                                contentDescription = null,
                                                                tint = if (isSel) CyanPrimary else Color.White,
                                                                modifier = Modifier.size(22.dp)
                                                            )
                                                            Text(
                                                                text = liveTitle,
                                                                color = Color.White,
                                                                fontFamily = DisplayFontFamily,
                                                                fontSize = 13.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Text(
                                            text = "Icon Shape",
                                            color = Color.White,
                                            fontFamily = DisplayFontFamily,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(TvAppIconShape.entries) { shapeItem ->
                                                WizardChoiceChip(
                                                    label = shapeItem.label,
                                                    selected = chosenShape == shapeItem,
                                                    onClick = { chosenShape = shapeItem },
                                                    testTag = "wizard_shape_${shapeItem.id}"
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            WizardToggleRow(
                                                title = "Single-Row Home",
                                                checked = chosenSingleRow,
                                                onToggle = { chosenSingleRow = !chosenSingleRow },
                                                modifier = Modifier.weight(1f),
                                                testTag = "wizard_single_row_toggle"
                                            )
                                            WizardToggleRow(
                                                title = "Recent Apps Row",
                                                checked = chosenShowRecent,
                                                onToggle = { chosenShowRecent = !chosenShowRecent },
                                                modifier = Modifier.weight(1f),
                                                testTag = "wizard_recent_row_toggle"
                                            )
                                        }

                                        WizardToggleRow(
                                            title = "Auto-load Wallpapers",
                                            checked = chosenAutoLoadWallpapers,
                                            onToggle = {
                                                val next = !chosenAutoLoadWallpapers
                                                chosenAutoLoadWallpapers = next
                                                RnaWallpaperRepository.setAutoLoadEnabled(
                                                    context,
                                                    next,
                                                    triggerSyncImmediately = false
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            testTag = "wizard_auto_load_wallpapers_toggle"
                                        )
                                    }
                                }

                                // STEP 2: BOOT HDMI SOURCE & AMBIENT
                                2 -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Text(
                                            text = "On Boot Open RNA. TV Then Switch To",
                                            color = Color.White,
                                            fontFamily = DisplayFontFamily,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )

                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)
                                        ) {
                                            itemsIndexed(availableBootSources, key = { _, item -> item.id }) { idx, option ->
                                                val isSel = chosenBootSourceId.equals(option.id, ignoreCase = true)
                                                WizardChoiceChip(
                                                    label = if (option.isPreviousToken) "Previous HDMI / TV" else option.label,
                                                    selected = isSel,
                                                    icon = Icons.Default.Input,
                                                    onClick = {
                                                        chosenBootSourceId = option.id
                                                        RnaTriggersStore.setBootDefaultHdmiSource(
                                                            wizardPrefs,
                                                            option.id,
                                                            option.label
                                                        )
                                                    },
                                                    modifier = if (idx == 0) Modifier.focusRequester(step2Focus) else Modifier,
                                                    testTag = "wizard_boot_source_${option.id}"
                                                )
                                            }
                                        }

                                        Text(
                                            text = "Ambient Screensaver Timer",
                                            color = Color.White,
                                            fontFamily = DisplayFontFamily,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(AMBIENT_IDLE_MINUTE_OPTIONS) { mins ->
                                                WizardChoiceChip(
                                                    label = if (mins == 0) "Off" else "$mins min",
                                                    selected = chosenAmbientMins == mins,
                                                    onClick = { chosenAmbientMins = mins },
                                                    testTag = "wizard_ambient_$mins"
                                                )
                                            }
                                        }

                                        WizardToggleRow(
                                            title = "Launch Splash Screen",
                                            checked = chosenSplash,
                                            onToggle = { chosenSplash = !chosenSplash },
                                            testTag = "wizard_splash_toggle"
                                        )
                                    }
                                }

                                // STEP 3: PERMISSIONS & DEFAULTS (Single-column full-width scrollable TV list)
                                else -> {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("wizard_permissions_list"),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp)
                                    ) {
                                        item(key = "perm_accessibility") {
                                            WizardPermissionRow(
                                                icon = Icons.Default.AccessibilityNew,
                                                title = "Accessibility Service",
                                                statusText = if (isAccessibilityReady) "GRANTED" else "REQUIRED",
                                                statusColor = if (isAccessibilityReady) EmeraldSuccess else AmberAccent,
                                                actionLabel = if (isAccessibilityReady) "Settings" else "Grant",
                                                actionHighlighted = !isAccessibilityReady,
                                                onAction = {
                                                    Toast.makeText(
                                                        context,
                                                        "Go to Device Preferences → Accessibility and enable RNA. TV",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    openTvPermissionIntent(
                                                        context,
                                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                                                        Intent(Settings.ACTION_SETTINGS),
                                                        fallbackToast = "Go to Device Preferences → Accessibility and enable RNA. TV"
                                                    )
                                                },
                                                actionModifier = Modifier.focusRequester(step3Focus),
                                                testTag = "wizard_perm_accessibility_btn"
                                            )
                                        }

                                        item(key = "perm_overlay") {
                                            WizardPermissionRow(
                                                icon = Icons.Default.Layers,
                                                title = "Display Over Other Apps",
                                                statusText = if (isOverlayReady) "GRANTED" else "RECOMMENDED",
                                                statusColor = if (isOverlayReady) EmeraldSuccess else CyanPrimary,
                                                actionLabel = if (isOverlayReady) "Settings" else "Grant",
                                                actionHighlighted = !isOverlayReady,
                                                onAction = {
                                                    val pkgUri = Uri.parse("package:${context.packageName}")
                                                    openTvPermissionIntent(
                                                        context,
                                                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri),
                                                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri),
                                                        fallbackToast = "Open Settings > Special App Access > Display over other apps"
                                                    )
                                                },
                                                testTag = "wizard_perm_overlay_btn"
                                            )
                                        }

                                        item(key = "perm_usage") {
                                            WizardPermissionRow(
                                                icon = Icons.Default.QueryStats,
                                                title = "Usage Access",
                                                statusText = if (isUsageReady) "GRANTED" else "RECOMMENDED",
                                                statusColor = if (isUsageReady) EmeraldSuccess else CyanPrimary,
                                                actionLabel = if (isUsageReady) "Settings" else "Grant",
                                                actionHighlighted = !isUsageReady,
                                                onAction = {
                                                    val pkgUri = Uri.parse("package:${context.packageName}")
                                                    openTvPermissionIntent(
                                                        context,
                                                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkgUri),
                                                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                                                        Intent(Settings.ACTION_SETTINGS),
                                                        fallbackToast = "Open Settings > Special App Access > Usage access"
                                                    )
                                                },
                                                testTag = "wizard_perm_usage_btn"
                                            )
                                        }

                                        item(key = "perm_assistant") {
                                            WizardDualActionPermissionRow(
                                                icon = Icons.Default.Mic,
                                                title = "Replace Google Assistant",
                                                statusText = if (chosenReplaceGoogleAssistant) "ON" else "OPTIONAL",
                                                statusColor = if (chosenReplaceGoogleAssistant) EmeraldSuccess else WizardTextMuted,
                                                primaryLabel = if (chosenReplaceGoogleAssistant) "Enabled" else "Enable",
                                                primaryActive = chosenReplaceGoogleAssistant,
                                                onPrimary = {
                                                    chosenReplaceGoogleAssistant = !chosenReplaceGoogleAssistant
                                                },
                                                secondaryLabel = "Voice Settings",
                                                onSecondary = {
                                                    openTvPermissionIntent(
                                                        context,
                                                        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
                                                        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
                                                        Intent(Settings.ACTION_SETTINGS),
                                                        fallbackToast = "Open Settings > Apps > Default Digital Assistant"
                                                    )
                                                },
                                                primaryTag = "wizard_perm_assistant_toggle",
                                                secondaryTag = "wizard_perm_assistant_settings"
                                            )
                                        }

                                        item(key = "perm_keyboard") {
                                            WizardDualActionPermissionRow(
                                                icon = Icons.Default.Keyboard,
                                                title = "RNA TV Keyboard",
                                                statusText = if (isRnaImeActiveNow) "ACTIVE" else "OPTIONAL",
                                                statusColor = if (isRnaImeActiveNow) EmeraldSuccess else WizardTextMuted,
                                                primaryLabel = "Enable IME",
                                                primaryActive = isRnaImeActiveNow,
                                                onPrimary = {
                                                    openTvPermissionIntent(
                                                        context,
                                                        Intent(Settings.ACTION_INPUT_METHOD_SETTINGS),
                                                        Intent(Settings.ACTION_SETTINGS),
                                                        fallbackToast = "Open Settings > Device Preferences > Keyboard"
                                                    )
                                                },
                                                secondaryLabel = "Select IME",
                                                onSecondary = {
                                                    runCatching {
                                                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                                        imm?.showInputMethodPicker()
                                                    }.onFailure {
                                                        Toast.makeText(context, "Switch keyboard in Android Settings", Toast.LENGTH_SHORT).show()
                                                    }
                                                },
                                                primaryTag = "wizard_perm_ime_enable",
                                                secondaryTag = "wizard_perm_ime_select"
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Pinned Bottom Bar (Always visible & D-Pad reachable)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (step > 0) {
                            var backFocused by remember { mutableStateOf(false) }
                            OutlinedButton(
                                onClick = { step-- },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (backFocused) 2.5.dp else 1.dp,
                                    color = if (backFocused) CyanPrimary else WizardBorder
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (backFocused) Color.White else WizardCardBg,
                                    contentColor = if (backFocused) WizardCanvasBg else Color.White
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .onFocusChanged { backFocused = it.isFocused }
                                    .testTag("tv_setup_wizard_back_btn")
                            ) {
                                Text(
                                    text = "Back",
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        var nextFocused by remember { mutableStateOf(false) }
                        Button(
                            onClick = {
                                if (step == 1) {
                                    RnaWallpaperRepository.setAutoLoadEnabled(
                                        context,
                                        chosenAutoLoadWallpapers,
                                        triggerSyncImmediately = chosenAutoLoadWallpapers
                                    )
                                }
                                if (step < stepTitles.lastIndex) {
                                    step++
                                } else {
                                    RnaWallpaperRepository.setAutoLoadEnabled(
                                        context,
                                        chosenAutoLoadWallpapers,
                                        triggerSyncImmediately = chosenAutoLoadWallpapers
                                    )
                                    val chosenOpt = availableBootSources.firstOrNull {
                                        it.id.equals(chosenBootSourceId, ignoreCase = true)
                                    }
                                    RnaTriggersStore.setBootDefaultHdmiSource(
                                        wizardPrefs,
                                        chosenOpt?.id ?: TvInputSourceManager.SOURCE_PREVIOUS,
                                        chosenOpt?.label ?: "Previously Opened HDMI / TV Source"
                                    )
                                    val finalProf = initialProfile.copy(
                                        name = profileName.trim().ifBlank { "Main" },
                                        avatarUri = selectedAvatarUri,
                                        wallpaperUri = chosenStaticWallpaper,
                                        wallpaperModeType = chosenWallpaperMode,
                                        liveWallpaperUri = if (chosenWallpaperMode == "LIVE") chosenLiveWallpaper else "",
                                        appIconShape = chosenShape.id,
                                        singleRowHomeApps = chosenSingleRow,
                                        showRecentAppsRow = chosenShowRecent,
                                        ambientIdleMinutes = chosenAmbientMins
                                    )
                                    onCompleteSetup(
                                        finalProf,
                                        chosenShape,
                                        chosenSingleRow,
                                        chosenShowRecent,
                                        chosenSplash,
                                        chosenAmbientMins,
                                        chosenAskWhoWatching,
                                        chosenReplaceGoogleAssistant
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (nextFocused) Color.White else CyanPrimary,
                                contentColor = WizardCanvasBg
                            ),
                            border = BorderStroke(
                                width = if (nextFocused) 2.5.dp else 1.dp,
                                color = if (nextFocused) CyanPrimary else Color.Transparent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .focusRequester(nextBtnFocus)
                                .onFocusChanged { nextFocused = it.isFocused }
                                .testTag("tv_setup_wizard_next_btn")
                        ) {
                            Text(
                                text = if (step < stepTitles.lastIndex) "Next" else "Finish Setup",
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }

            // Optional built-in RNA Keyboard for editing profile name without leaving the dialog
            RnaTvKeyboardOverlay(
                visible = showNameKeyboard,
                currentText = profileName,
                fieldHint = "Profile Name",
                showTextPreviewBar = false,
                onTextChange = { if (it.length <= 24) profileName = it },
                onCommitChar = { if (profileName.length < 24) profileName += it },
                onBackspace = {
                    if (profileName.isNotEmpty()) {
                        profileName = profileName.dropLast(1)
                    }
                },
                onSearchOrSubmit = { showNameKeyboard = false },
                onDismiss = { showNameKeyboard = false }
            )
        }
    }
}

@Composable
private fun WizardChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> Color.White
        selected -> CyanPrimary
        else -> WizardCardBg
    }
    val fg = if (focused || selected) WizardCanvasBg else Color.White

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(
            width = if (focused) 2.5.dp else 1.dp,
            color = if (focused) CyanPrimary else WizardBorder
        ),
        modifier = modifier
            .height(48.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                color = fg,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WizardActionChipButton(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (focused) Color.White else WizardCardBg,
        border = BorderStroke(
            width = if (focused) 2.5.dp else 1.2.dp,
            color = if (focused) accentColor else accentColor.copy(alpha = 0.55f)
        ),
        modifier = modifier
            .height(52.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) WizardCanvasBg else accentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = if (focused) WizardCanvasBg else Color.White,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun WizardToggleRow(
    title: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (focused) WizardCardFocused else WizardCardBg,
        border = BorderStroke(
            width = if (focused) 2.5.dp else 1.dp,
            color = when {
                focused -> Color.White
                checked -> CyanPrimary.copy(alpha = 0.6f)
                else -> WizardBorder
            }
        ),
        modifier = modifier
            .heightIn(min = 50.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onToggle() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = Color.White,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = WizardCanvasBg,
                    checkedTrackColor = CyanPrimary
                )
            )
        }
    }
}

@Composable
private fun WizardPermissionRow(
    icon: ImageVector,
    title: String,
    statusText: String,
    statusColor: Color,
    actionLabel: String,
    actionHighlighted: Boolean,
    onAction: () -> Unit,
    actionModifier: Modifier = Modifier,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(WizardCardBg)
            .border(1.dp, WizardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusColor.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                color = Color.White,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            WizardStatusBadge(label = statusText, color = statusColor)
        }

        Spacer(modifier = Modifier.width(12.dp))

        Button(
            onClick = onAction,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = when {
                    focused -> Color.White
                    actionHighlighted -> CyanPrimary
                    else -> Color(0xFF232C42)
                },
                contentColor = if (focused || actionHighlighted) WizardCanvasBg else Color.White
            ),
            border = BorderStroke(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) CyanPrimary else Color.Transparent
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
            modifier = actionModifier
                .height(48.dp)
                .onFocusChanged { focused = it.isFocused }
                .testTag(testTag)
        ) {
            Text(
                text = actionLabel,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
            )
        }
    }
}

@Composable
private fun WizardDualActionPermissionRow(
    icon: ImageVector,
    title: String,
    statusText: String,
    statusColor: Color,
    primaryLabel: String,
    primaryActive: Boolean,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
    primaryTag: String,
    secondaryTag: String
) {
    var primaryFocused by remember { mutableStateOf(false) }
    var secondaryFocused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(WizardCardBg)
            .border(1.dp, WizardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusColor.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                color = Color.White,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            WizardStatusBadge(label = statusText, color = statusColor)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onPrimary,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        primaryFocused -> Color.White
                        primaryActive -> EmeraldSuccess
                        else -> Color(0xFF232C42)
                    },
                    contentColor = if (primaryFocused || primaryActive) WizardCanvasBg else Color.White
                ),
                border = BorderStroke(
                    width = if (primaryFocused) 2.5.dp else 1.dp,
                    color = if (primaryFocused) CyanPrimary else Color.Transparent
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .onFocusChanged { primaryFocused = it.isFocused }
                    .testTag(primaryTag)
            ) {
                Text(
                    text = primaryLabel,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            OutlinedButton(
                onClick = onSecondary,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (secondaryFocused) Color.White else Color(0xFF1A2236),
                    contentColor = if (secondaryFocused) WizardCanvasBg else Color.White
                ),
                border = BorderStroke(
                    width = if (secondaryFocused) 2.5.dp else 1.dp,
                    color = if (secondaryFocused) CyanPrimary else WizardBorder
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .onFocusChanged { secondaryFocused = it.isFocused }
                    .testTag(secondaryTag)
            ) {
                Text(
                    text = secondaryLabel,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun WizardStatusBadge(
    label: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
