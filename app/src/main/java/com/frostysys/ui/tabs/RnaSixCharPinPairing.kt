package com.frostysys.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.tv.RnaControllerNetworkBridge
import java.util.Locale

internal const val RNA_PAIRING_CODE_LENGTH = 6

internal fun sanitizeRnaPairingCode(raw: String): String {
    return raw.filter { it.isLetterOrDigit() }
        .uppercase(Locale.US)
        .take(RNA_PAIRING_CODE_LENGTH)
}

/**
 * Shared 6-character alphanumeric pairing PIN input laid out in 2 rows of 3 boxes.
 * Single unified BasicTextField accepts letters & digits directly (auto-uppercased).
 */
@Composable
internal fun RnaSixCharPinBoxes(
    pinInput: String,
    onPinChange: (String) -> Unit,
    isSubmitting: Boolean,
    accentColor: Color = CyanPrimary,
    filledColor: Color = Color(0xFF222A44),
    activeColor: Color = Color(0xFF192038),
    emptyColor: Color = Color(0xFF101320),
    borderIdleColor: Color = Color(0x44FFFFFF),
    placeholderColor: Color = Color(0xFF5D627A),
    textColor: Color = Color.White,
    testTag: String = "phone_controller_pin_input",
    onSubmit: () -> Unit
) {
    val pinFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var isPinFocused by remember { mutableStateOf(false) }
    val cleanPin = sanitizeRnaPairingCode(pinInput)

    BasicTextField(
        value = TextFieldValue(
            text = cleanPin,
            selection = TextRange(cleanPin.length)
        ),
        onValueChange = { updated ->
            onPinChange(sanitizeRnaPairingCode(updated.text))
        },
        singleLine = true,
        textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            keyboardType = KeyboardType.Ascii,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                if (cleanPin.length == RNA_PAIRING_CODE_LENGTH && !isSubmitting) {
                    keyboardController?.hide()
                    onSubmit()
                }
            }
        ),
        modifier = Modifier
            .focusRequester(pinFocusRequester)
            .onFocusChanged { isPinFocused = it.isFocused }
            .testTag(testTag),
        decorationBox = { innerTextField ->
            Box(contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.size(1.dp)) {
                    innerTextField()
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        pinFocusRequester.requestFocus()
                        keyboardController?.show()
                    }
                ) {
                    // 2 rows of 3 boxes (0..2 on top, 3..5 below)
                    listOf(0..2, 3..5).forEach { rowRange ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (i in rowRange) {
                                val ch = cleanPin.getOrNull(i)?.toString()
                                val isFilled = ch != null
                                val isActiveSlot = isPinFocused && (
                                    i == cleanPin.length ||
                                        (cleanPin.length == RNA_PAIRING_CODE_LENGTH && i == RNA_PAIRING_CODE_LENGTH - 1)
                                    )
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = when {
                                        isFilled -> filledColor
                                        isActiveSlot -> activeColor
                                        else -> emptyColor
                                    },
                                    border = BorderStroke(
                                        width = if (isFilled || isActiveSlot) 2.dp else 1.dp,
                                        color = when {
                                            isActiveSlot -> accentColor
                                            isFilled -> accentColor.copy(alpha = 0.75f)
                                            else -> borderIdleColor
                                        }
                                    ),
                                    modifier = Modifier.size(width = 62.dp, height = 64.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        when {
                                            isFilled -> Text(
                                                text = ch.orEmpty(),
                                                color = textColor,
                                                fontSize = 26.sp,
                                                fontWeight = FontWeight.Black,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            isActiveSlot -> Box(
                                                modifier = Modifier
                                                    .width(2.5.dp)
                                                    .height(26.dp)
                                                    .background(accentColor, RoundedCornerShape(2.dp))
                                            )
                                            else -> Text(
                                                text = "•",
                                                color = placeholderColor,
                                                fontSize = 26.sp,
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
            }
        }
    )
}

/**
 * Modal 6-character alphanumeric pairing dialog used from Tools -> TV Bridge Connect.
 * Stays in Tools upon successful pairing instead of switching to Remote.
 */
@Composable
internal fun RnaTvBridgePairingDialog(
    palette: MobilePalette,
    initialTvIp: String,
    onDismiss: () -> Unit,
    onConnected: (tvIp: String) -> Unit
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var showManualIp by remember { mutableStateOf(false) }
    var manualIp by remember { mutableStateOf(initialTvIp) }
    var isConnecting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    fun submitPair() {
        if (pinInput.length != RNA_PAIRING_CODE_LENGTH || isConnecting) return
        isConnecting = true
        errorMessage = ""
        val controllerName = RnaControllerNetworkBridge.getSavedPhoneControllerName(context)
        RnaControllerNetworkBridge.pairPhoneWithPin(
            context = context,
            pinCode = pinInput,
            controllerName = controllerName,
            mode = "REMOTE",
            optionalTargetIp = manualIp.takeIf { showManualIp && it.isNotBlank() }
        ) { success, message ->
            isConnecting = false
            if (success) {
                val resolvedIp = RnaControllerNetworkBridge.getActivePhoneTvIp(context)
                    .ifBlank { manualIp.trim() }
                onConnected(resolvedIp)
            } else {
                errorMessage = message.ifBlank { "Pairing failed" }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isConnecting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("tools_tv_bridge_pairing_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Connect TV Bridge",
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isConnecting,
                        modifier = Modifier.testTag("tools_pairing_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = palette.textSecondary
                        )
                    }
                }

                RnaSixCharPinBoxes(
                    pinInput = pinInput,
                    onPinChange = { pinInput = it },
                    isSubmitting = isConnecting,
                    accentColor = palette.accent,
                    filledColor = palette.surfaceElevated,
                    activeColor = palette.surfaceElevated,
                    emptyColor = palette.canvas,
                    borderIdleColor = palette.border,
                    placeholderColor = palette.textSecondary.copy(alpha = 0.55f),
                    textColor = palette.textPrimary,
                    testTag = "tools_pairing_pin_input",
                    onSubmit = ::submitPair
                )

                Text(
                    text = if (showManualIp) "Hide TV IP" else "Enter TV IP manually",
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { showManualIp = !showManualIp }
                )

                if (showManualIp) {
                    OutlinedTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it },
                        label = { Text("TV IP Address") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border,
                            focusedLabelColor = palette.accent,
                            unfocusedLabelColor = palette.textSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Button(
                    onClick = ::submitPair,
                    enabled = pinInput.length == RNA_PAIRING_CODE_LENGTH && !isConnecting,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("tools_pairing_connect_btn")
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            color = palette.onAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Connecting...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Connect", fontWeight = FontWeight.Bold)
                    }
                }

                if (errorMessage.isNotBlank()) {
                    Text(
                        text = errorMessage,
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
