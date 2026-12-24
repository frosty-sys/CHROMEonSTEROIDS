package com.frostysys.ui.tv

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SettingsInputHdmi
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import com.frostysys.util.RealWatchNextProgram
import com.frostysys.util.TvWatchNextHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Clean, dismissible Home shelf strictly above Recent Apps / Favorites.
 * Combines:
 *  - Live HDMI-CEC / Input Quick Switcher tile (customizable port label & icon)
 *  - Live / Paused system MediaSession playback card
 *  - Android TV Watch Next, File Explorer local video resume, and Browser/PiP media bookmarks
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvContinueWatchingShelf(
    programs: List<RealWatchNextProgram>,
    nowPlayingState: TvNowPlayingState,
    selectedTvInputSource: String,
    isUltraMode: Boolean,
    firstShelfItemFocusRequester: FocusRequester,
    attachFirstContentFocus: Boolean,
    firstContentFocusRequester: FocusRequester,
    upFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester,
    onResumeProgram: (RealWatchNextProgram) -> Unit,
    onDismissProgram: (RealWatchNextProgram) -> Unit,
    onQuickSwitchHdmi: (String) -> Unit,
    onOpenHdmiSwitcherDialog: () -> Unit,
    onHideShelf: () -> Unit
) {
    val context = LocalContext.current
    val cecEnabled = remember { TvInputSourceManager.isHdmiCecEnabled(context) }
    val activeInputLabel = remember(selectedTvInputSource) {
        TvInputSourceManager.formatSourceDisplayName(context, selectedTvInputSource)
    }
    val activeInputMeta = remember(selectedTvInputSource) {
        TvInputSourceManager.getCustomInputMeta(context, selectedTvInputSource)
    }
    val activeInputIcon = remember(selectedTvInputSource, activeInputMeta) {
        TvInputSourceManager.resolveInputIconVector(activeInputMeta?.iconKey ?: "hdmi")
    }

    var attachedFirstItem by remember { mutableStateOf(false) }

    fun itemKeyNavModifier(isFirst: Boolean): Modifier {
        return Modifier
            .then(
                if (isFirst) {
                    if (attachFirstContentFocus) {
                        Modifier
                            .focusRequester(firstContentFocusRequester)
                            .focusRequester(firstShelfItemFocusRequester)
                    } else {
                        Modifier.focusRequester(firstShelfItemFocusRequester)
                    }
                } else {
                    Modifier
                }
            )
            .onPreviewKeyEvent { ev ->
                if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (ev.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP -> runCatching { upFocusRequester.requestFocus() }.isSuccess
                        KeyEvent.KEYCODE_DPAD_DOWN -> runCatching { downFocusRequester.requestFocus() }.isSuccess
                        else -> false
                    }
                } else false
            }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .testTag("tv_continue_watching_shelf")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 38.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = CyanPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Continue Watching",
                    color = if (isUltraMode) Color(0xFFF3F5FC) else Color(0xFFF2F3FA),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            var hideFocused by remember { mutableStateOf(false) }
            Surface(
                shape = CircleShape,
                color = if (hideFocused) Color.White else Color(0x44161A28),
                border = BorderStroke(1.dp, if (hideFocused) CyanPrimary else Color(0x28FFFFFF)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .onFocusChanged { hideFocused = it.isFocused }
                    .focusable()
                    .clickable(onClick = onHideShelf)
                    .testTag("tv_continue_watching_hide_btn")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Hide Continue Watching",
                        tint = if (hideFocused) Color(0xFF10131C) else Color(0xFFB6C0D8),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 38.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tv_continue_watching_row")
        ) {
            // 1. Live / Paused System Media Session Card (if active)
            if (nowPlayingState.hasPermission && nowPlayingState.hasActiveSession) {
                item(key = "cw_now_playing") {
                    attachedFirstItem = true
                    var focused by remember { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (focused) Color(0xFFF2F4FC) else if (isUltraMode) Color(0xFF141824) else Color(0xCC161B2C),
                        border = BorderStroke(
                            width = if (focused) 2.dp else 1.dp,
                            color = if (focused) CyanPrimary else Color(0x38FFFFFF)
                        ),
                        modifier = Modifier
                            .width(236.dp)
                            .height(106.dp)
                            .then(itemKeyNavModifier(isFirst = true))
                            .onFocusChanged { focused = it.isFocused }
                            .combinedClickable(
                                onClick = { TvMediaSessionMonitor.dispatchTransport(context, "toggle") },
                                onLongClick = { TvMediaSessionMonitor.openNotificationListenerSettings(context) }
                            )
                            .focusable()
                            .testTag("cw_media_session_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(11.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (nowPlayingState.artBitmap != null) {
                                    Image(
                                        bitmap = nowPlayingState.artBitmap.asImageBitmap(),
                                        contentDescription = nowPlayingState.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                } else {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(CyanPrimary.copy(alpha = 0.2f))
                                    ) {
                                        Icon(
                                            imageVector = if (nowPlayingState.isPlaying) Icons.Default.Pause else Icons.Default.MusicNote,
                                            contentDescription = null,
                                            tint = if (focused) Color(0xFF10131C) else CyanPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (nowPlayingState.isPlaying) EmeraldSuccess.copy(alpha = 0.22f) else CyanPrimary.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = if (nowPlayingState.isPlaying) "PLAYING" else "PAUSED",
                                            color = if (focused) Color(0xFF0E131E) else if (nowPlayingState.isPlaying) EmeraldSuccess else CyanPrimary,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = nowPlayingState.title,
                                        color = if (focused) Color(0xFF10131C) else Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (nowPlayingState.durationMs > 0L) {
                                val frac = (nowPlayingState.positionMs.toFloat() / nowPlayingState.durationMs.toFloat()).coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { frac },
                                    color = CyanPrimary,
                                    trackColor = if (focused) Color(0x33000000) else Color(0x33FFFFFF),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            } else {
                                Text(
                                    text = if (nowPlayingState.isPlaying) "Pause" else "Resume",
                                    color = if (focused) Color(0xFF334155) else Color(0xFFB4BED6),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // 2. Continue Watching Programs (File Explorer Videos, Browser Streams/PiP, Android TV Watch Next)
            itemsIndexed(
                items = programs,
                key = { _, item -> "cw_${item.id}" }
            ) { index, program ->
                val isVeryFirst = !(nowPlayingState.hasPermission && nowPlayingState.hasActiveSession) && index == 0
                var cardFocused by remember { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (cardFocused) Color(0xFFF2F4FC) else if (isUltraMode) Color(0xFF141824) else Color(0xCC161B2C),
                    border = BorderStroke(
                        width = if (cardFocused) 2.dp else 1.dp,
                        color = if (cardFocused) CyanPrimary else Color(0x38FFFFFF)
                    ),
                    modifier = Modifier
                        .width(236.dp)
                        .height(106.dp)
                        .then(itemKeyNavModifier(isFirst = isVeryFirst))
                        .onFocusChanged { cardFocused = it.isFocused }
                        .combinedClickable(
                            onClick = { onResumeProgram(program) },
                            onLongClick = { onDismissProgram(program) }
                        )
                        .focusable()
                        .testTag("cw_program_card_${index}")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (program.posterArtUri.isNotBlank() && !isUltraMode) {
                            AsyncImage(
                                model = program.posterArtUri,
                                contentDescription = program.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                alpha = if (cardFocused) 0.18f else 0.34f
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                if (cardFocused) Color(0xCCF2F4FC) else Color(0xEE111524),
                                                if (cardFocused) Color(0x99F2F4FC) else Color(0x88111524)
                                            )
                                        )
                                    )
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(11.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val typeIcon = when {
                                    program.targetUrlOrIntent.startsWith("RNA_FILE_VIDEO:") -> Icons.Default.Movie
                                    program.targetUrlOrIntent.startsWith("http") -> Icons.Default.Public
                                    else -> Icons.Default.Tv
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (cardFocused) Color(0xFF1A2236) else CyanPrimary.copy(alpha = 0.18f))
                                ) {
                                    Icon(
                                        imageVector = typeIcon,
                                        contentDescription = null,
                                        tint = CyanPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = program.title,
                                        color = if (cardFocused) Color(0xFF10131C) else Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${program.sourceApp} • ${program.progressLabel}",
                                        color = if (cardFocused) Color(0xFF334155) else Color(0xFFB4BED6),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (cardFocused) Color(0x22000000) else Color(0x33FFFFFF),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { onDismissProgram(program) }
                                        .testTag("cw_dismiss_btn_$index")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove ${program.title}",
                                            tint = if (cardFocused) Color(0xFF10131C) else Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }

                            if (program.progressFraction > 0.01f) {
                                LinearProgressIndicator(
                                    progress = { program.progressFraction.coerceIn(0f, 1f) },
                                    color = CyanPrimary,
                                    trackColor = if (cardFocused) Color(0x33000000) else Color(0x33FFFFFF),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = CyanPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Resume",
                                        color = CyanPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. HDMI-CEC / Input Quick Switcher & Live Preview Card
            item(key = "cw_hdmi_quick_switcher") {
                val isFirstInRow = !(nowPlayingState.hasPermission && nowPlayingState.hasActiveSession) && programs.isEmpty()
                var hdmiFocused by remember { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (hdmiFocused) Color(0xFFF2F4FC) else if (isUltraMode) Color(0xFF141824) else Color(0xCC151B2E),
                    border = BorderStroke(
                        width = if (hdmiFocused) 2.dp else 1.2.dp,
                        color = if (hdmiFocused) CyanPrimary else VioletSecondary.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .width(214.dp)
                        .height(106.dp)
                        .then(itemKeyNavModifier(isFirst = isFirstInRow))
                        .onFocusChanged { hdmiFocused = it.isFocused }
                        .combinedClickable(
                            onClick = { onQuickSwitchHdmi(selectedTvInputSource) },
                            onLongClick = onOpenHdmiSwitcherDialog
                        )
                        .focusable()
                        .testTag("tv_hdmi_quick_switcher_tile")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(11.dp),
                        verticalArrangement = Arrangement.SpaceBetween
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
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(VioletSecondary.copy(alpha = 0.22f))
                                ) {
                                    Icon(
                                        imageVector = activeInputIcon,
                                        contentDescription = activeInputLabel,
                                        tint = if (hdmiFocused) Color(0xFF1A2236) else VioletSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (cecEnabled) EmeraldSuccess.copy(alpha = 0.22f) else CyanPrimary.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = if (cecEnabled) "HDMI-CEC" else "LIVE INPUT",
                                        color = if (hdmiFocused) Color(0xFF0E131E) else if (cecEnabled) EmeraldSuccess else CyanPrimary,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = if (hdmiFocused) Color(0x22000000) else Color(0x28FFFFFF),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onOpenHdmiSwitcherDialog() }
                                    .testTag("tv_hdmi_quick_customize_btn")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "All Inputs",
                                        tint = if (hdmiFocused) Color(0xFF10131C) else Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }

                        Column {
                            Text(
                                text = activeInputLabel,
                                color = if (hdmiFocused) Color(0xFF10131C) else Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedTvInputSource,
                                color = if (hdmiFocused) Color(0xFF334155) else Color(0xFFA2AEC8),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Upgraded HDMI / Input Quick Switcher Dialog supporting real detected TvInputInfo ports,
 * HDMI-CEC badge, Live Input preview header, and per-port Custom Name & Icon customization.
 */
@Composable
fun TvEnhancedInputSelectorDialog(
    selectedInput: String,
    onSelectInput: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cecEnabled = remember { TvInputSourceManager.isHdmiCecEnabled(context) }
    val showRawInputIds = remember { TvInputSourceManager.isShowRawInputIdsEnabled(context) }
    var refreshNonce by remember { mutableStateOf(0) }
    val options = remember(refreshNonce) {
        TvInputSourceManager.getAvailableSourceOptions(context, includePreviousOption = false, includeHidden = false)
    }
    var customizingOption by remember { mutableStateOf<TvInputSourceOption?>(null) }
    val firstFocusRequester = remember { FocusRequester() }

    LaunchedEffect(customizingOption) {
        if (customizingOption == null) {
            delay(50L)
            runCatching { firstFocusRequester.requestFocus() }
        }
    }

    if (customizingOption != null) {
        val target = customizingOption!!
        val existingMeta = remember(target.id) { TvInputSourceManager.getCustomInputMeta(context, target.id) }
        var aliasText by remember(target.id) { mutableStateOf(existingMeta?.customName ?: target.label) }
        var iconKey by remember(target.id) { mutableStateOf(existingMeta?.iconKey ?: target.iconKey) }

        Dialog(onDismissRequest = { customizingOption = null }) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161924)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tv_hdmi_customize_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Customize ${target.id}",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    OutlinedTextField(
                        value = aliasText,
                        onValueChange = { aliasText = it },
                        label = { Text("Port Name", color = Color(0xFFB2BAD4)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hdmi_custom_name_input")
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(TvInputSourceManager.INPUT_ICON_OPTIONS) { _, (key, label) ->
                            val selected = iconKey == key
                            var iconFocused by remember { mutableStateOf(false) }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    iconFocused -> Color.White
                                    selected -> CyanPrimary.copy(alpha = 0.25f)
                                    else -> Color(0xFF222738)
                                },
                                border = BorderStroke(1.5.dp, if (iconFocused || selected) CyanPrimary else Color(0x28FFFFFF)),
                                modifier = Modifier
                                    .onFocusChanged { iconFocused = it.isFocused }
                                    .clickable { iconKey = key }
                                    .focusable()
                                    .testTag("hdmi_icon_opt_$key")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = TvInputSourceManager.resolveInputIconVector(key),
                                        contentDescription = label,
                                        tint = if (iconFocused) Color(0xFF10131C) else if (selected) CyanPrimary else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = label,
                                        color = if (iconFocused) Color(0xFF10131C) else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    TvInputSourceManager.setCustomInputAlias(context, target.id, "", "hdmi")
                                    refreshNonce++
                                    customizingOption = null
                                },
                                modifier = Modifier.testTag("hdmi_custom_reset_btn")
                            ) {
                                Text("Reset", color = Color(0xFFD6D5E2))
                            }
                            OutlinedButton(
                                onClick = {
                                    TvInputSourceManager.setInputHidden(context, target.id, true)
                                    refreshNonce++
                                    customizingOption = null
                                },
                                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.65f)),
                                modifier = Modifier.testTag("hdmi_custom_hide_btn")
                            ) {
                                Text("Hide", color = Color(0xFFFCA5A5))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { customizingOption = null },
                                modifier = Modifier.testTag("hdmi_custom_cancel_btn")
                            ) {
                                Text("Cancel", color = Color(0xFFD6D5E2))
                            }
                            Button(
                                onClick = {
                                    TvInputSourceManager.setCustomInputAlias(context, target.id, aliasText, iconKey)
                                    refreshNonce++
                                    customizingOption = null
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = Color(0xFF0A0E17)
                                ),
                                modifier = Modifier.testTag("hdmi_custom_save_btn")
                            ) {
                                Text("Save", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1C26)),
            border = BorderStroke(1.5.dp, Color(0x38FFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .testTag("rna_input_selector_dialog")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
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
                            imageVector = Icons.Default.SettingsInputHdmi,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "TV Inputs",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (cecEnabled) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = EmeraldSuccess.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "CEC ON",
                                    color = EmeraldSuccess,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF282B3A),
                            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = TvInputSourceManager.formatSourceDisplayName(context, selectedInput),
                                color = CyanPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(options, key = { _, opt -> opt.id }) { idx, option ->
                        var rowFocused by remember { mutableStateOf(false) }
                        var editFocused by remember { mutableStateOf(false) }
                        val isSelected = selectedInput.equals(option.id, ignoreCase = true)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = when {
                                    rowFocused -> Color(0xFFE8EAED)
                                    isSelected -> Color(0xFF293048)
                                    else -> Color(0xFF222532)
                                },
                                border = BorderStroke(
                                    width = if (rowFocused) 2.5.dp else 1.dp,
                                    color = when {
                                        rowFocused -> CyanPrimary
                                        isSelected -> CyanPrimary.copy(alpha = 0.7f)
                                        else -> Color(0x26FFFFFF)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .then(if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                                    .onFocusChanged { rowFocused = it.isFocused }
                                    .clickable { onSelectInput(option.id) }
                                    .focusable()
                                    .testTag("input_option_${option.id.lowercase().replace(" ", "_")}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (rowFocused) Color(0xFF1A1C26) else Color(0xFF2E3244),
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = TvInputSourceManager.resolveInputIconVector(option.iconKey),
                                                    contentDescription = option.label,
                                                    tint = if (rowFocused) CyanPrimary else Color.White,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = option.label,
                                                color = if (rowFocused) Color(0xFF111318) else Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (showRawInputIds && !option.label.equals(option.id, ignoreCase = true)) {
                                                Text(
                                                    text = option.id,
                                                    color = if (rowFocused) Color(0xFF475569) else Color(0xFF94A3B8),
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }

                                    if (isSelected) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (rowFocused) Color(0xFF111318) else CyanPrimary.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = "ACTIVE",
                                                color = CyanPrimary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (editFocused) Color.White else Color(0xFF222532),
                                border = BorderStroke(1.5.dp, if (editFocused) CyanPrimary else Color(0x26FFFFFF)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .onFocusChanged { editFocused = it.isFocused }
                                    .clickable { customizingOption = option }
                                    .focusable()
                                    .testTag("input_edit_${idx}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Customize ${option.label}",
                                        tint = if (editFocused) Color(0xFF111318) else Color(0xFFD0D4E6),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("input_selector_close_btn")
                    ) {
                        Text("Close", color = Color(0xFFD6D5E2))
                    }
                }
            }
        }
    }
}
