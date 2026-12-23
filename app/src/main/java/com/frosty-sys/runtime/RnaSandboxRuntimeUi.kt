package com.frostysys.runtime

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tv
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostysys.WebContainerActivity
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import kotlinx.coroutines.delay

/**
 * Minimal auto-hiding HUD pill showing the active input mode inside the sandboxed runtime.
 */
@Composable
fun RnaRuntimeModeHudPill(
    inputMode: Int,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val (label, icon, accent) = when (inputMode) {
        WebContainerActivity.MODE_MOUSE -> Triple("Cursor", Icons.Default.Mouse, CyanPrimary)
        WebContainerActivity.MODE_SCROLL -> Triple("Scroll", Icons.Default.SwapVert, VioletSecondary)
        WebContainerActivity.MODE_PASSTHROUGH -> Triple("Passthrough", Icons.Default.Gamepad, AmberAccent)
        else -> Triple("D-Pad", Icons.Default.Tv, EmeraldSuccess)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(220)),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xE0111622),
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.85f)),
            shadowElevation = 8.dp,
            modifier = Modifier.testTag("runtime_mode_hud_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * D-Pad-navigable Quick-Menu overlay triggered by Menu key or long-press Back.
 */
@Composable
fun RnaRuntimeQuickMenuOverlay(
    appName: String,
    inputMode: Int,
    userAgentMode: String,
    remoteKeyMappings: Map<Int, String> = emptyMap(),
    onSetRemoteKeyMapping: ((Int, String?) -> Unit)? = null,
    onSelectInputMode: (Int) -> Unit,
    dpadEngineMode: String = RnaSpatialNavScript.ENGINE_AUTO,
    onSelectDpadEngineMode: ((String) -> Unit)? = null,
    onToggleUserAgent: () -> Unit,
    onReload: () -> Unit,
    onExitApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstItemFocus = remember { FocusRequester() }
    var showRemoteKeys by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(50L)
        runCatching { firstItemFocus.requestFocus() }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA070B14))
            .clickable { onDismiss() }
            .onKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Back) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .testTag("runtime_quick_menu_overlay")
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF141928),
            border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.65f)),
            modifier = Modifier
                .widthIn(min = 320.dp, max = 460.dp)
                .padding(24.dp)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = appName,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp
                    )
                    QuickMenuIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close Menu",
                        onClick = onDismiss,
                        testTag = "runtime_menu_close_btn"
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "Navigation Mode",
                    color = Color(0xFF9EB0CC),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickMenuModeChip(
                        label = "D-Pad",
                        icon = Icons.Default.Tv,
                        selected = inputMode == WebContainerActivity.MODE_DPAD,
                        accent = EmeraldSuccess,
                        onClick = {
                            onSelectInputMode(WebContainerActivity.MODE_DPAD)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(firstItemFocus),
                        testTag = "runtime_menu_mode_dpad"
                    )
                    QuickMenuModeChip(
                        label = "Cursor",
                        icon = Icons.Default.Mouse,
                        selected = inputMode == WebContainerActivity.MODE_MOUSE,
                        accent = CyanPrimary,
                        onClick = {
                            onSelectInputMode(WebContainerActivity.MODE_MOUSE)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "runtime_menu_mode_cursor"
                    )
                    QuickMenuModeChip(
                        label = "Pass",
                        icon = Icons.Default.Gamepad,
                        selected = inputMode == WebContainerActivity.MODE_PASSTHROUGH,
                        accent = AmberAccent,
                        onClick = {
                            onSelectInputMode(WebContainerActivity.MODE_PASSTHROUGH)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "runtime_menu_mode_passthrough"
                    )
                }

                if (onSelectDpadEngineMode != null && inputMode == WebContainerActivity.MODE_DPAD) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            RnaSpatialNavScript.ENGINE_AUTO to "Auto",
                            RnaSpatialNavScript.ENGINE_NATIVE to "Native",
                            RnaSpatialNavScript.ENGINE_SPATIAL to "Spatial"
                        ).forEach { (modeKey, label) ->
                            QuickMenuModeChip(
                                label = label,
                                icon = Icons.Default.Tv,
                                selected = dpadEngineMode.equals(modeKey, ignoreCase = true),
                                accent = CyanPrimary,
                                onClick = {
                                    onSelectDpadEngineMode(modeKey)
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "runtime_menu_dpad_engine_${modeKey.lowercase()}"
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                QuickMenuActionRow(
                    label = if (userAgentMode == RnaAppManifest.UA_DESKTOP) "Mode: Desktop" else "Mode: TV",
                    icon = if (userAgentMode == RnaAppManifest.UA_DESKTOP) Icons.Default.DesktopWindows else Icons.Default.Tv,
                    accent = VioletSecondary,
                    onClick = {
                        onToggleUserAgent()
                        onDismiss()
                    },
                    testTag = "runtime_menu_toggle_ua"
                )
                if (onSetRemoteKeyMapping != null) {
                    QuickMenuActionRow(
                        label = if (showRemoteKeys) "Hide Remote Keys" else "Remote Keys",
                        icon = Icons.Default.Keyboard,
                        accent = EmeraldSuccess,
                        onClick = { showRemoteKeys = !showRemoteKeys },
                        testTag = "runtime_menu_remote_keys"
                    )
                    if (showRemoteKeys) {
                        val actionCycle = remember {
                            listOf<Pair<String?, String>>(null to "Off") + RnaAppProfilesStore.AVAILABLE_WEB_ACTIONS
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 2.dp)
                        ) {
                            RnaAppProfilesStore.AVAILABLE_REMOTE_KEYS.forEach { (keyCode, keyLabel) ->
                                val current = remoteKeyMappings[keyCode]
                                val curIdx = actionCycle.indexOfFirst { it.first == current }.coerceAtLeast(0)
                                val curLabel = actionCycle[curIdx].second
                                QuickMenuActionRow(
                                    label = "$keyLabel → $curLabel",
                                    icon = Icons.Default.Keyboard,
                                    accent = CyanPrimary,
                                    onClick = {
                                        val nextPair = actionCycle[(curIdx + 1) % actionCycle.size]
                                        onSetRemoteKeyMapping(keyCode, nextPair.first)
                                    },
                                    testTag = "runtime_menu_key_$keyCode"
                                )
                            }
                        }
                    }
                }
                QuickMenuActionRow(
                    label = "Reload",
                    icon = Icons.Default.Refresh,
                    accent = CyanPrimary,
                    onClick = {
                        onReload()
                        onDismiss()
                    },
                    testTag = "runtime_menu_reload"
                )
                QuickMenuActionRow(
                    label = "Exit to Launcher",
                    icon = Icons.AutoMirrored.Filled.ExitToApp,
                    accent = Color(0xFFFB7185),
                    onClick = onExitApp,
                    testTag = "runtime_menu_exit"
                )
            }
        }
    }
}

@Composable
private fun QuickMenuModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            focused -> Color.White
            selected -> accent.copy(alpha = 0.24f)
            else -> Color(0xFF1F263B)
        },
        border = BorderStroke(
            width = if (focused) 2.5.dp else 1.dp,
            color = if (focused) accent else if (selected) accent else Color(0x33FFFFFF)
        ),
        modifier = modifier
            .height(52.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else false
            }
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) Color(0xFF0A0E17) else if (selected) accent else Color.White,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = if (focused) Color(0xFF0A0E17) else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun QuickMenuActionRow(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (focused) Color.White else Color(0xFF1D2437),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) accent else Color(0x28FFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else false
            }
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) Color(0xFF0A0E17) else accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = if (focused) Color(0xFF0A0E17) else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun QuickMenuIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (focused) Color.White else Color(0xFF1F263B),
        border = BorderStroke(1.dp, if (focused) CyanPrimary else Color(0x33FFFFFF)),
        modifier = Modifier
            .size(48.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else false
            }
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (focused) Color(0xFF0A0E17) else Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
