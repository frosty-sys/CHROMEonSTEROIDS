package com.frostysys

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.MonoFontFamily
import com.frostysys.ui.tv.RnaCursorDesign
import com.frostysys.ui.tv.drawRnaCursorDesign
import kotlinx.coroutines.delay
import java.util.Locale

internal data class UniversalCursorUiState(
    val visible: Boolean = false,
    val cursorDesign: RnaCursorDesign = RnaCursorDesign.CYBER_RING,
    val x: Float = 960f,
    val y: Float = 540f,
    val isPressed: Boolean = false,
    val scrollPulseLabel: String = ""
)

@Composable
internal fun RnaUniversalMouseCursorOverlay(
    state: UniversalCursorUiState
) {
    if (!state.visible) return
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("rna_universal_mouse_canvas")
        ) {
            if (state.scrollPulseLabel.isNotBlank()) {
                drawCircle(
                    color = CyanPrimary.copy(alpha = 0.25f),
                    radius = 34f,
                    center = Offset(state.x, state.y),
                    style = Stroke(width = 3f)
                )
            }
            drawRnaCursorDesign(
                cursorDesign = state.cursorDesign,
                cursorX = state.x,
                cursorY = state.y,
                isCursorPressed = state.isPressed
            )
        }
    }
}

@Composable
internal fun RnaScreenRecordingTimerBadge(
    elapsedSeconds: Int
) {
    val mins = elapsedSeconds / 60
    val secs = elapsedSeconds % 60
    val formatted = String.format(Locale.US, "%02d:%02d", mins, secs)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 18.dp, start = 20.dp),
        contentAlignment = Alignment.TopStart
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xD90E121D),
            border = BorderStroke(1.5.dp, Color(0xFFEF4444).copy(alpha = 0.8f)),
            modifier = Modifier.testTag("rna_screen_record_timer_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444))
                )
                Text(
                    text = formatted,
                    color = Color.White,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
internal fun RnaStartScreenRecordingPopup(
    initialShowTimer: Boolean,
    onStart: (showTimerBadge: Boolean) -> Unit,
    onCancel: () -> Unit
) {
    var showTimer by remember { mutableStateOf(initialShowTimer) }
    val startFocusRequester = remember { FocusRequester() }
    var toggleFocused by remember { mutableStateOf(false) }
    var startFocused by remember { mutableStateOf(false) }
    var cancelFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(70L)
        runCatching { startFocusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x9904070E)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xF5111726),
            border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
            modifier = Modifier
                .width(420.dp)
                .testTag("rna_start_screen_record_popup")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = "Screen Recording",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = "Start screen recording?",
                        color = Color.White,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                }

                // D-pad controllable toggle for top-left red timer
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (toggleFocused) Color(0xFF1E293B) else Color(0xFF161E2E),
                    border = BorderStroke(
                        width = if (toggleFocused) 2.dp else 1.dp,
                        color = if (toggleFocused) CyanPrimary else Color(0x22FFFFFF)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { toggleFocused = it.isFocused }
                        .clickable { showTimer = !showTimer }
                        .testTag("rna_record_timer_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Show recording timer",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Switch(
                            checked = showTimer,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFFEF4444)
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (cancelFocused) Color.White else Color(0xFF1A2234),
                        border = BorderStroke(
                            width = if (cancelFocused) 2.dp else 1.dp,
                            color = if (cancelFocused) CyanPrimary else Color(0x26FFFFFF)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .onFocusChanged { cancelFocused = it.isFocused }
                            .clickable { onCancel() }
                            .testTag("rna_record_cancel_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Cancel",
                                color = if (cancelFocused) Color(0xFF0A0F1A) else Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (startFocused) Color(0xFFEF4444) else Color(0xFFDC2626),
                        border = BorderStroke(
                            width = if (startFocused) 2.5.dp else 1.dp,
                            color = if (startFocused) Color.White else Color(0x66EF4444)
                        ),
                        modifier = Modifier
                            .weight(1.35f)
                            .height(48.dp)
                            .focusRequester(startFocusRequester)
                            .onFocusChanged { startFocused = it.isFocused }
                            .clickable { onStart(showTimer) }
                            .testTag("rna_record_start_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FiberManualRecord,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = "Start Recording",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
