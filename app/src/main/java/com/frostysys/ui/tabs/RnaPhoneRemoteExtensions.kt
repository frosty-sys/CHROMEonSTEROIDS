package com.frostysys.ui.tabs

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import com.frostysys.ui.tv.RnaControllerNetworkBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun PhoneRemoteModeTabRow(
    selectedTab: Int, // 0 = D-Pad, 1 = Touchpad, 2 = Clip Beam
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = listOf("D-Pad", "Touchpad", "Clip Beam")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF151B29))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { idx, label ->
            val selected = selectedTab == idx
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selected) CyanPrimary.copy(alpha = 0.22f) else Color.Transparent,
                border = BorderStroke(1.dp, if (selected) CyanPrimary else Color.Transparent),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clickable { onSelectTab(idx) }
                    .testTag("phone_remote_mode_tab_$idx")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(vertical = 10.dp)
                ) {
                    Text(
                        text = label,
                        color = if (selected) CyanPrimary else Color(0xFF8B97AD),
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun PhoneRemoteTouchpadSurface(
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var pointerCount by remember { mutableStateOf(0) }
    var lastStatus by remember { mutableStateOf("Touchpad Air-Mouse") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(236.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF1C253A), Color(0xFF111726), Color(0xFF0C101B))
                    )
                )
                .border(1.5.dp, CyanPrimary.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downTime = System.currentTimeMillis()
                        var prevSinglePos = firstDown.position
                        var maxPointers = 1
                        var totalMove = 0f
                        var prevTwoAvgY: Float? = null
                        var longPressSent = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val active = event.changes.filter { it.pressed }
                            pointerCount = active.size
                            if (active.isEmpty()) break
                            if (active.size > maxPointers) maxPointers = active.size

                            if (active.size >= 2) {
                                val avgY = (active[0].position.y + active[1].position.y) * 0.5f
                                val lastY = prevTwoAvgY
                                if (lastY != null) {
                                    val dy = (avgY - lastY) * 2.2f
                                    if (abs(dy) >= 2.5f) {
                                        RnaControllerNetworkBridge.sendPhoneTouchpadPacketUdp(0f, dy, "SCROLL_Y")
                                        lastStatus = "Two-Finger Scroll"
                                    }
                                }
                                prevTwoAvgY = avgY
                                active.forEach { it.consume() }
                            } else {
                                prevTwoAvgY = null
                                val c = active[0]
                                val delta = c.position - prevSinglePos
                                prevSinglePos = c.position
                                val dist = abs(delta.x) + abs(delta.y)
                                totalMove += dist
                                val elapsed = System.currentTimeMillis() - downTime
                                if (dist > 0.8f) {
                                    RnaControllerNetworkBridge.sendPhoneTouchpadPacketUdp(
                                        dx = delta.x * 1.65f,
                                        dy = delta.y * 1.65f,
                                        action = "MOVE"
                                    )
                                    lastStatus = "Moving Cursor"
                                } else if (!longPressSent && elapsed >= 580L && totalMove < 16f && maxPointers == 1) {
                                    longPressSent = true
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    RnaControllerNetworkBridge.sendPhoneTouchpadPacketUdp(0f, 0f, "LONG_PRESS")
                                    lastStatus = "Long Press"
                                }
                                c.consume()
                            }
                        }

                        val elapsed = System.currentTimeMillis() - downTime
                        pointerCount = 0
                        if (maxPointers == 1 && !longPressSent && totalMove < 18f && elapsed < 360L) {
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            RnaControllerNetworkBridge.sendPhoneTouchpadPacketUdp(0f, 0f, "TAP")
                            lastStatus = "Click"
                        }
                    }
                }
                .testTag("phone_remote_touchpad_surface"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = CyanPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Mouse,
                            contentDescription = "Touchpad Air-Mouse",
                            tint = CyanPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = if (pointerCount >= 2) "Scrolling..." else lastStatus,
                    color = Color(0xFFD2DAE8),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    RnaControllerNetworkBridge.sendPhoneTouchpadPacketUdp(0f, 0f, "TAP")
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.45f)),
                contentPadding = PaddingValues(vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Text("Click", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    RnaControllerNetworkBridge.sendPhoneTouchpadPacketUdp(0f, 0f, "LONG_PRESS")
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, VioletSecondary.copy(alpha = 0.45f)),
                contentPadding = PaddingValues(vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Text("Hold", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    RnaControllerNetworkBridge.sendPhoneTouchpadPacketUdp(0f, 0f, "HIDE")
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                contentPadding = PaddingValues(vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.VisibilityOff, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Hide", color = Color(0xFFCBD5E1), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun PhoneClipboardBeamPanel(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("") }

    fun readPhoneClipboard(): String {
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        }.getOrDefault("")
    }

    LaunchedEffect(Unit) {
        val clip = readPhoneClipboard()
        if (clip.isNotBlank() && inputText.isBlank()) {
            inputText = clip
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF151B29),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("phone_clipboard_beam_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Clipboard & Link Beam",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                OutlinedButton(
                    onClick = {
                        val clip = readPhoneClipboard()
                        if (clip.isNotBlank()) {
                            inputText = clip
                        } else {
                            Toast.makeText(context, "Phone clipboard is empty", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = "Paste Clipboard", tint = CyanPrimary, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Paste", color = CyanPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Paste URL, magnet link, or password...", color = Color(0xFF64748B), fontSize = 12.5.sp) },
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = Color(0x33FFFFFF)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("phone_beam_text_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val payload = inputText.trim()
                        if (payload.isNotEmpty()) {
                            scope.launch {
                                val (_, msg) = RnaControllerNetworkBridge.beamClipboardOrLinkToTv(payload, "CLIPBOARD")
                                statusText = msg
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF232C44), contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("phone_beam_copy_btn")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("To Clipboard", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        val payload = inputText.trim()
                        if (payload.isNotEmpty()) {
                            scope.launch {
                                val (_, msg) = RnaControllerNetworkBridge.beamClipboardOrLinkToTv(payload, "TYPE")
                                statusText = msg
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary.copy(alpha = 0.22f), contentColor = CyanPrimary),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("phone_beam_type_btn")
                ) {
                    Icon(Icons.Default.Keyboard, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Type on TV", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val payload = inputText.trim()
                        if (payload.isNotEmpty()) {
                            scope.launch {
                                val (_, msg) = RnaControllerNetworkBridge.beamClipboardOrLinkToTv(payload, "OPEN_BROWSER")
                                statusText = msg
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = Color(0xFF0A0E17)),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("phone_beam_browser_btn")
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Open URL", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                }

                Button(
                    onClick = {
                        val payload = inputText.trim()
                        if (payload.isNotEmpty()) {
                            scope.launch {
                                val (_, msg) = RnaControllerNetworkBridge.beamClipboardOrLinkToTv(payload, "DOWNLOAD")
                                statusText = msg
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess.copy(alpha = 0.22f), contentColor = EmeraldSuccess),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("phone_beam_download_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Download", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (statusText.isNotBlank()) {
                Text(statusText, color = EmeraldSuccess, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun rememberPhoneMicDictationLauncher(
    onDictatedText: (String) -> Unit
): () -> Unit {
    val context = LocalContext.current

    fun launchSystemSpeechRecognizer() {
        runCatching {
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    Toast.makeText(context, "Listening...", Toast.LENGTH_SHORT).show()
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    Toast.makeText(context, "Mic recognition stopped ($error)", Toast.LENGTH_SHORT).show()
                    sr.destroy()
                }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                    if (spoken.isNotBlank()) {
                        onDictatedText(spoken)
                    }
                    sr.destroy()
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            sr.startListening(intent)
        }
    }

    val speechActivityLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty().trim()
            if (spoken.isNotBlank()) {
                onDictatedText(spoken)
            }
        }
    }

    fun startSpeechCapture() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to type on TV")
        }
        val canResolveActivity = intent.resolveActivity(context.packageManager) != null
        if (canResolveActivity) {
            runCatching { speechActivityLauncher.launch(intent) }
                .onFailure { launchSystemSpeechRecognizer() }
        } else if (SpeechRecognizer.isRecognitionAvailable(context)) {
            launchSystemSpeechRecognizer()
        } else {
            Toast.makeText(context, "Speech service unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startSpeechCapture()
        } else {
            Toast.makeText(context, "Microphone permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    return {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            startSpeechCapture()
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

@Composable
fun FindMyPhoneAlertDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    DisposableEffect(Unit) {
        val vibrator: Vibrator? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()

        onDispose {
            runCatching { vibrator?.cancel() }
        }
    }

    LaunchedEffect(Unit) {
        val vibrator: Vibrator? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 300), 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(longArrayOf(0, 400, 300), 0)
            }
        }

        val tg = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 95) }.getOrNull()
        try {
            repeat(15) {
                tg?.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 500)
                delay(750L)
            }
        } finally {
            runCatching { tg?.release() }
            runCatching { vibrator?.cancel() }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF1A1220),
            border = BorderStroke(2.dp, CoralAccent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = "Find My Phone",
                    tint = CoralAccent,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "TV is Pinging This Phone",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp
                )
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralAccent, contentColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("phone_stop_find_alert_btn")
                ) {
                    Text("Stop Alarm", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
