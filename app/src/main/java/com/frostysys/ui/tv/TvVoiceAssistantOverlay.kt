package com.frostysys.ui.tv

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private const val TAG = "RnaVoiceAssistant"
private const val MODEL_NAME = "gemini-3.5-flash-lite"

sealed interface ParsedAssistantCommand {
    data class StartApp(val targetPackageOrName: String) : ParsedAssistantCommand
    data class StartBrowser(val targetUrl: String) : ParsedAssistantCommand
}

data class AssistantResponseResult(
    val spokenDisplayReply: String,
    val commands: List<ParsedAssistantCommand>
)

/**
 * AI Engine powered by RNA. AI (backed by RnaFreeAiRouter reliability-sorted free AI fallback chain
 * or optional user-provided Google Gemini API key).
 * Parses `$start [app] app;` and `$start [url] browser;` commands while stripping them from visible/spoken text.
 */
internal object RnaVoiceAssistantEngine {

    private val commandRegex = Regex(
        pattern = "\\\$start\\s+([^\\s;]+(?:\\s+[^\\s;]+)*?)\\s+(app|browser)\\s*;?",
        option = RegexOption.IGNORE_CASE
    )

    fun parseAndCleanResponse(rawResponse: String): AssistantResponseResult {
        val commands = mutableListOf<ParsedAssistantCommand>()
        commandRegex.findAll(rawResponse).forEach { match ->
            val target = match.groupValues.getOrNull(1)?.trim().orEmpty()
            val kind = match.groupValues.getOrNull(2)?.trim()?.lowercase(Locale.US).orEmpty()
            if (target.isNotEmpty()) {
                when (kind) {
                    "app" -> {
                        if (RnaAutonomousAgentController.isExternalBrowserNameOrPackage(target)) {
                            commands.add(ParsedAssistantCommand.StartBrowser("https://www.google.com"))
                        } else {
                            commands.add(ParsedAssistantCommand.StartApp(target))
                        }
                    }
                    "browser" -> commands.add(ParsedAssistantCommand.StartBrowser(target))
                }
            }
        }

        // Remove all $start ...; directives from the text shown on screen and spoken by TTS
        val stripped = rawResponse
            .replace(commandRegex, "")
            .replace(Regex("\\\$start[^\\n;]*;?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        val finalDisplay = if (stripped.isNotBlank()) {
            stripped
        } else {
            when (commands.firstOrNull()) {
                is ParsedAssistantCommand.StartApp -> "Opening application now."
                is ParsedAssistantCommand.StartBrowser -> "Opening in RNA Browser now."
                null -> "Done."
            }
        }

        return AssistantResponseResult(
            spokenDisplayReply = finalDisplay,
            commands = commands
        )
    }

    suspend fun generateAssistantReply(
        context: Context,
        userQuery: String,
        installedApps: List<UnifiedLauncherApp>
    ): AssistantResponseResult = withContext(Dispatchers.IO) {
        val rnaToolsSystemPrompt = RnaAiToolsEngine.buildRnaToolsAndAppToolsSystemPrompt(context, installedApps)

        val fullPrompt = """
            You are the RNA TV Voice Assistant.
            CRITICAL RULES:
            1. If asked who you are, say you are RNA TV Voice Assistant.
            2. Keep your conversational reply VERY SHORT (maximum 1 to 2 short sentences, under 22 words) so Text-to-Speech finishes quickly.
            3. You can perform real actions on the TV using these exact command formats at the end of your reply:
               - To open an installed app: ${'$'}start [package-name] app; (or ${'$'}start [package-name] rna-tools;)
               - To open a website or search in the built-in RNA Browser: ${'$'}start [website-url] browser;
               - To change wallpapers, profiles, or Control Panel settings: ${'$'}start [command] rna-tools;
               - To create an RNA App or HTML5 TV App: ${'$'}start app-name.[Name] app-tools; ${'$'}start app-name.[Name].img-gen app-tools; and ${'$'}start app-url.[url] app-tools; OR ${'$'}start app-html.{<!DOCTYPE html>...} app-tools;
            4. NEVER OPEN EXTERNAL BROWSER APPS:
               - When asked to open the browser or open anything in the browser, NEVER open any external browser app on the device (like Chrome, Firefox, or Browser). Always use ${'$'}start [website-url] browser; so it opens directly inside the RNA app's built-in Browser!
            5. SMART APP VS WEBSITE CHOICE:
               - If the user asks to simply open an app (for example: "open Netflix" or "open YouTube"), use the app command with its package name, e.g.:
                 Opening Netflix. ${'$'}start com.netflix.mediaclient app;
               - However, if the user asks to search for a specific topic/video IN YouTube (for example: "search for funny cats in YouTube" or "play lofi beats on YouTube"), you MUST open the YouTube website search URL in the RNA Browser because you cannot directly search inside the YouTube TV app:
                 Searching YouTube for funny cats. ${'$'}start https://www.youtube.com/results?search_query=funny+cats browser;
               - If the user asks to find or search something on Google or the web (for example: "find newest movies in Google"), respond with:
                 Here are the newest movies on Google. ${'$'}start https://www.google.com/search?q=newest+movies browser;

            $rnaToolsSystemPrompt

            USER REQUEST: "$userQuery"
        """.trimIndent()

        val outcome = RnaFreeAiRouter.generateTextOrVision(
            context = context,
            prompt = fullPrompt,
            temperature = 0.25f,
            source = "Voice Assistant",
            userDisplayPrompt = userQuery
        )
        val rawText = outcome.text

        val toolsReport = withContext(Dispatchers.Main) {
            RnaAiToolsEngine.processAndExecuteTools(context, rawText)
        }
        val parsed = parseAndCleanResponse(toolsReport.cleanedText)
        if (parsed.spokenDisplayReply == "Done." && toolsReport.executedSummaries.isNotEmpty()) {
            parsed.copy(spokenDisplayReply = toolsReport.executedSummaries.joinToString(". "))
        } else {
            parsed
        }
    }
}

/**
 * Helper to silence Android SpeechRecognizer start/stop system beeps during continuous
 * background "Hey RNA" wake-word listening, and to play a single crisp microphone-start
 * sound ONLY when "Hey RNA" is spoken and the bottom AI bar pops up.
 */
internal object WakeWordAudioSilencer {
    private val streamsToMute = intArrayOf(
        AudioManager.STREAM_SYSTEM,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_RING,
        AudioManager.STREAM_MUSIC
    )

    fun setSilentForWakeWordCycle(context: Context, mute: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val dir = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
        for (stream in streamsToMute) {
            runCatching { am.adjustStreamVolume(stream, dir, 0) }
        }
    }

    fun playMicReadyChime(context: Context) {
        setSilentForWakeWordCycle(context, mute = false)
        runCatching {
            val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching { toneGen.release() }
            }, 220L)
        }
    }
}

/**
 * Google Assistant-style TV Voice & Type AI Overlay powered by RNA. AI.
 * - Automatically starts speech recognition on open and plays the microphone ready chime.
 * - Features a Type button, Listen button, and a tiny Agent logo button right in the AI bar.
 * - Shows 3 suggested questions.
 * - Speaks short replies using Android TextToSpeech (when enabled in Control Panel or when Listen is clicked).
 * - Executes `$start [app] app;` and `$start [url] browser;` automatically without speaking or showing `$start...`.
 */
@Composable
fun TvVoiceAssistantOverlay(
    visible: Boolean,
    initialWakeQuery: String? = null,
    allApps: List<UnifiedLauncherApp>,
    ttsEnabled: Boolean,
    onToggleTts: (Boolean) -> Unit,
    onLaunchAppByPackageOrName: (String) -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    onDismiss: () -> Unit,
    onEnterAgentMode: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val overlayPrefs = remember(context) {
        context.getSharedPreferences(com.frostysys.RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
    }

    var isListening by remember { mutableStateOf(false) }
    var isThinking by remember { mutableStateOf(false) }
    var thinkingSeconds by remember { mutableStateOf(0) }
    var isTypingMode by remember { mutableStateOf(false) }
    var typedInput by remember { mutableStateOf("") }
    var liveTranscript by remember { mutableStateOf("") }
    var completedQuery by remember { mutableStateOf("") }
    var liveSessionId by remember { mutableStateOf("live_${System.currentTimeMillis()}") }
    val routerConfigVer by RnaFreeAiRouter.configVersion.collectAsState()
    val liveModelBadge by RnaFreeAiRouter.activeProviderAndModelBadge.collectAsState()
    val activeModelBadge = remember(routerConfigVer, liveModelBadge) {
        liveModelBadge.ifBlank { RnaFreeAiRouter.getActiveCompactModelBadge(context) }
    }
    var savedAiReplyText by remember {
        mutableStateOf(loadLastSavedLiveAiExchange(overlayPrefs).second)
    }
    var hasLiveAiResponse by remember { mutableStateOf(false) }
    var assistantStatusText by remember { mutableStateOf("Ask RNA AI") }

    val micButtonFocus = remember { FocusRequester() }
    val typeButtonFocus = remember { FocusRequester() }
    val listenButtonFocus = remember { FocusRequester() }
    val agentButtonFocus = remember { FocusRequester() }
    val textFieldFocus = remember { FocusRequester() }
    val replyScrollState = rememberScrollState()

    // Pre-warm singleton Google STT, Google TTS & provider catalogs immediately for zero first-speech lag
    LaunchedEffect(Unit) {
        RnaGoogleSttController.preWarm(context)
        RnaTtsController.preWarm(context)
        RnaFreeAiRouter.preWarmProviderCatalogs(context)
    }

    LaunchedEffect(isThinking) {
        if (isThinking) {
            val startedAtMs = System.currentTimeMillis()
            thinkingSeconds = 0
            while (isThinking) {
                thinkingSeconds = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt()
                delay(250L)
            }
        } else {
            thinkingSeconds = 0
        }
    }

    LaunchedEffect(savedAiReplyText) {
        if (savedAiReplyText.isNotBlank()) {
            runCatching { replyScrollState.scrollTo(0) }
        }
    }

    fun speakTextForce(textToSpeak: String) {
        if (textToSpeak.isBlank()) return
        WakeWordAudioSilencer.setSilentForWakeWordCycle(context, mute = false)
        RnaTtsController.speak(context, textToSpeak)
    }

    fun speakTextIfEnabled(textToSpeak: String) {
        if (!ttsEnabled) return
        speakTextForce(textToSpeak)
    }

    var isPreparingVoiceMic by remember { mutableStateOf(false) }
    var voiceSessionSeq by remember { mutableStateOf(0) }
    var hasSubmittedVoiceSession by remember { mutableStateOf(false) }
    var latestVoicePartial by remember { mutableStateOf("") }
    var voiceSilenceJob by remember { mutableStateOf<Job?>(null) }
    var voiceEndFallbackJob by remember { mutableStateOf<Job?>(null) }
    var voiceReadyTimeoutJob by remember { mutableStateOf<Job?>(null) }

    val preparedVoiceIntent = remember(context) {
        RnaGoogleSttController.buildFastIntent(context)
    }

    fun ensurePreWarmedVoiceRecognizer(forceRecreate: Boolean = false): SpeechRecognizer? {
        return RnaGoogleSttController.acquire(context, forceRecreate = forceRecreate)
    }

    fun cancelVoiceJobs() {
        voiceSilenceJob?.cancel()
        voiceSilenceJob = null
        voiceEndFallbackJob?.cancel()
        voiceEndFallbackJob = null
        voiceReadyTimeoutJob?.cancel()
        voiceReadyTimeoutJob = null
    }

    fun stopActiveRecognizerSafely(alsoCancel: Boolean = false) {
        RnaGoogleSttController.stopAndKeepWarm(alsoCancel = alsoCancel)
    }

    fun submitQueryToAssistant(queryText: String) {
        val cleanedQuery = queryText.trim()
        if (cleanedQuery.isEmpty() || isThinking) return

        cancelVoiceJobs()
        isPreparingVoiceMic = false
        isListening = false
        stopActiveRecognizerSafely()
        liveTranscript = cleanedQuery
        completedQuery = cleanedQuery
        isThinking = true
        assistantStatusText = "Thinking…"

        scope.launch {
            try {
                val result = withTimeout(60_000L) {
                    RnaVoiceAssistantEngine.generateAssistantReply(
                        context = context,
                        userQuery = cleanedQuery,
                        installedApps = allApps
                    )
                }
                isThinking = false
                val replyText = result.spokenDisplayReply.trim()
                savedAiReplyText = replyText
                hasLiveAiResponse = replyText.isNotBlank()
                assistantStatusText = replyText.ifBlank { "Done" }

                val actionSummary = result.commands.firstOrNull()?.let { cmd ->
                    when (cmd) {
                        is ParsedAssistantCommand.StartApp -> "Opened ${cmd.targetPackageOrName}"
                        is ParsedAssistantCommand.StartBrowser -> "Opened in Browser"
                    }
                }
                val resolvedModelBadge = RnaFreeAiRouter.activeProviderAndModelBadge.value
                    .ifBlank { activeModelBadge }

                // Persist BOTH the AI reply text and the full live conversation in RNA AI chat history
                appendLiveVoiceExchangeToHistory(
                    prefs = overlayPrefs,
                    sessionId = liveSessionId,
                    userQuery = cleanedQuery,
                    aiReply = replyText,
                    actionSummary = actionSummary,
                    modelBadge = resolvedModelBadge
                )

                speakTextIfEnabled(replyText)

                // Execute any $start [app] app; or $start [url] browser; commands
                if (result.commands.isNotEmpty()) {
                    val ytBehavior = loadRnaAiSettings(overlayPrefs).youtubeLinkBehavior
                    delay(360L)
                    result.commands.forEach { cmd ->
                        when (cmd) {
                            is ParsedAssistantCommand.StartApp -> {
                                onLaunchAppByPackageOrName(cmd.targetPackageOrName)
                                onDismiss()
                            }
                            is ParsedAssistantCommand.StartBrowser -> {
                                if (isYouTubeUrl(cmd.targetUrl) && ytBehavior == YT_BEHAVIOR_YOUTUBE_APP) {
                                    if (!launchYouTubeAppForUrl(context, cmd.targetUrl)) {
                                        onOpenUrlInBrowser(cmd.targetUrl)
                                    }
                                } else {
                                    onOpenUrlInBrowser(cmd.targetUrl)
                                }
                                onDismiss()
                            }
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                isThinking = false
                assistantStatusText = "Timed out. Try again."
                speakTextIfEnabled(assistantStatusText)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "RNA Voice AI query failed", e)
                isThinking = false
                assistantStatusText = e.localizedMessage ?: "AI provider unreachable."
            }
        }
    }

    fun finalizeVoiceSession(sessionId: Int, finalText: String?) {
        if (sessionId != voiceSessionSeq || hasSubmittedVoiceSession) return
        val chosen = finalText?.trim()?.takeIf { it.isNotEmpty() }
            ?: latestVoicePartial.trim().takeIf { it.isNotEmpty() }
        hasSubmittedVoiceSession = true
        cancelVoiceJobs()
        isPreparingVoiceMic = false
        isListening = false
        latestVoicePartial = ""
        stopActiveRecognizerSafely(alsoCancel = true)
        if (!chosen.isNullOrBlank()) {
            submitQueryToAssistant(chosen)
        } else if (liveTranscript.isBlank()) {
            assistantStatusText = "Ask RNA AI"
        }
    }

    // Fallback system speech activity launcher when inline SpeechRecognizer service is absent
    val systemSpeechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        isPreparingVoiceMic = false
        isListening = false
        val spokenList = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val firstSpoken = spokenList?.firstOrNull()?.trim()
        if (!firstSpoken.isNullOrBlank()) {
            submitQueryToAssistant(firstSpoken)
        }
    }

    fun startVoiceRecognitionInternal(retryAttempt: Int = 0) {
        RnaTtsController.stop()
        cancelVoiceJobs()
        val activeSession = voiceSessionSeq + 1
        voiceSessionSeq = activeSession
        hasSubmittedVoiceSession = false
        latestVoicePartial = ""

        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            try {
                // Reuse pre-warmed Google STT recognizer immediately; only recreate on retry after busy/client error
                val recognizer = ensurePreWarmedVoiceRecognizer(forceRecreate = retryAttempt > 0)
                if (recognizer != null) {
                    // Strictly wait for Google STT onReadyForSpeech before showing Mic as actively listening
                    isPreparingVoiceMic = true
                    isListening = false
                    assistantStatusText = "Starting microphone…"

                    recognizer.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            if (activeSession != voiceSessionSeq) return
                            voiceReadyTimeoutJob?.cancel()
                            isPreparingVoiceMic = false
                            isListening = true
                            assistantStatusText = "Listening…"
                            WakeWordAudioSilencer.playMicReadyChime(context)
                        }

                        override fun onBeginningOfSpeech() {
                            if (activeSession != voiceSessionSeq) return
                            voiceReadyTimeoutJob?.cancel()
                            isPreparingVoiceMic = false
                            isListening = true
                        }

                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            if (activeSession != voiceSessionSeq || hasSubmittedVoiceSession) return
                            voiceSilenceJob?.cancel()
                            voiceEndFallbackJob?.cancel()
                            voiceEndFallbackJob = scope.launch {
                                delay(450L)
                                if (activeSession == voiceSessionSeq && !hasSubmittedVoiceSession) {
                                    finalizeVoiceSession(activeSession, latestVoicePartial)
                                }
                            }
                        }

                        override fun onError(error: Int) {
                            if (activeSession != voiceSessionSeq) return
                            RnaGoogleSttController.markSessionActive(false)
                            val isRecoverableStartError = error == SpeechRecognizer.ERROR_CLIENT ||
                                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                                error == SpeechRecognizer.ERROR_AUDIO
                            if (!hasSubmittedVoiceSession && latestVoicePartial.isNotBlank()) {
                                finalizeVoiceSession(activeSession, latestVoicePartial)
                                return
                            }
                            if (isRecoverableStartError && retryAttempt == 0 && !hasSubmittedVoiceSession) {
                                cancelVoiceJobs()
                                isPreparingVoiceMic = true
                                isListening = false
                                voiceReadyTimeoutJob = scope.launch {
                                    delay(120L)
                                    if (activeSession == voiceSessionSeq && !hasSubmittedVoiceSession) {
                                        startVoiceRecognitionInternal(retryAttempt = 1)
                                    }
                                }
                                return
                            }
                            cancelVoiceJobs()
                            isPreparingVoiceMic = false
                            isListening = false
                            if (liveTranscript.isBlank()) {
                                assistantStatusText = "Ask RNA AI"
                            }
                            if (isRecoverableStartError || error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                                ensurePreWarmedVoiceRecognizer(forceRecreate = true)
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            if (activeSession != voiceSessionSeq) return
                            RnaGoogleSttController.markSessionActive(false)
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val topMatch = matches?.firstOrNull()?.trim()
                            finalizeVoiceSession(activeSession, topMatch)
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            if (activeSession != voiceSessionSeq || hasSubmittedVoiceSession) return
                            val partials = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val topPartial = partials?.firstOrNull()?.trim()
                            if (!topPartial.isNullOrBlank()) {
                                voiceReadyTimeoutJob?.cancel()
                                isPreparingVoiceMic = false
                                isListening = true
                                latestVoicePartial = topPartial
                                liveTranscript = topPartial
                                voiceSilenceJob?.cancel()
                                voiceSilenceJob = scope.launch {
                                    delay(1250L)
                                    if (activeSession == voiceSessionSeq && !hasSubmittedVoiceSession) {
                                        finalizeVoiceSession(activeSession, latestVoicePartial)
                                    }
                                }
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })

                    voiceReadyTimeoutJob = scope.launch {
                        val waitMs = if (retryAttempt == 0) 1400L else 3200L
                        delay(waitMs)
                        if (activeSession == voiceSessionSeq && isPreparingVoiceMic && !isListening) {
                            if (retryAttempt == 0) {
                                startVoiceRecognitionInternal(retryAttempt = 1)
                            } else {
                                isPreparingVoiceMic = false
                                RnaGoogleSttController.markSessionActive(false)
                                ensurePreWarmedVoiceRecognizer(forceRecreate = true)
                                if (liveTranscript.isBlank()) {
                                    assistantStatusText = "Ask RNA AI"
                                }
                            }
                        }
                    }
                    RnaGoogleSttController.markSessionActive(true)
                    recognizer.startListening(preparedVoiceIntent)
                    return
                }
            } catch (_: Exception) {
                isPreparingVoiceMic = false
                isListening = false
                RnaGoogleSttController.markSessionActive(false)
                ensurePreWarmedVoiceRecognizer(forceRecreate = true)
            }
        }

        // Fallback to system speech recognizer activity or switch to typing mode smoothly
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to RNA Voice Assistant")
            }
            systemSpeechLauncher.launch(intent)
        } catch (_: Exception) {
            isPreparingVoiceMic = false
            isListening = false
            isTypingMode = true
            assistantStatusText = "Type your question"
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceRecognitionInternal()
        } else {
            isListening = false
            isTypingMode = true
            assistantStatusText = "Microphone permission declined"
        }
    }

    fun triggerVoiceCapture() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            startVoiceRecognitionInternal()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Automatically start listening immediately when the overlay opens, with a fresh History session
    LaunchedEffect(visible, initialWakeQuery) {
        if (visible) {
            KeyRemapperBridge.ensureOverlayPermissionOnFirstLiveUse(context, overlayPrefs)
            liveSessionId = "live_${System.currentTimeMillis()}"
            isTypingMode = false
            typedInput = ""
            liveTranscript = ""
            completedQuery = ""
            hasLiveAiResponse = false
            val (_, lastSavedReply) = loadLastSavedLiveAiExchange(overlayPrefs)
            savedAiReplyText = lastSavedReply
            micButtonFocus.safeRequestFocus()
            if (!initialWakeQuery.isNullOrBlank()) {
                submitQueryToAssistant(initialWakeQuery)
            } else {
                triggerVoiceCapture()
            }
        } else {
            cancelVoiceJobs()
            isPreparingVoiceMic = false
            isListening = false
            stopActiveRecognizerSafely()
            RnaTtsController.stop()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cancelVoiceJobs()
            RnaTtsController.stop()
            RnaGoogleSttController.stopAndKeepWarm(alsoCancel = true)
        }
    }

    // Back button closes the overlay cleanly (no X button needed)
    BackHandler(enabled = visible) {
        onDismiss()
    }

    val prismPhase: Float
    val wavePhase: Float
    if (TvPerformanceMode.animationsDisabled) {
        prismPhase = 0f
        wavePhase = 0f
    } else {
        val ambientTransition = rememberInfiniteTransition(label = "ObsidianPrismAmbient")
        val animatedPrism by ambientTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "PrismSweepPhase"
        )
        val animatedWave by ambientTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "AcousticWavePhase"
        )
        prismPhase = animatedPrism
        wavePhase = animatedWave
    }

    PerfAnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { it / 3 }, animationSpec = tween(240, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(140)) + slideOutVertically(targetOffsetY = { it / 3 }, animationSpec = tween(180))
    ) {
        val typography = MaterialTheme.typography
        val showEditorialStage = hasLiveAiResponse && savedAiReplyText.isNotBlank()
        val glowIntensity = when {
            isListening -> 1.0f
            isThinking -> 0.88f
            showEditorialStage -> 0.72f
            else -> 0.56f
        }
        val dockCorner = 28.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.66f to Color(0x1603060E),
                        0.86f to Color(0x6B03060E),
                        1.0f to Color(0xBA03060E)
                    )
                )
                .clickable { onDismiss() }
                .testTag("tv_voice_assistant_overlay")
        ) {
            // RNA TV Cohesive Obsidian-Glass Floating AI Dock
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 32.dp, vertical = 24.dp)
                    .widthIn(min = 520.dp, max = 880.dp)
                    .fillMaxWidth(0.82f)
                    .drawBehind {
                        val cr = dockCorner.toPx()
                        val w = size.width
                        val h = size.height
                        // Gentle architectural sheen sweeping along the smoked-glass rim
                        val sheenCenter = (prismPhase * 1.6f - 0.3f) * w
                        val rimSheenBrush = Brush.linearGradient(
                            0.0f to Color(0x1EFFFFFF),
                            0.35f to Color(0x28FFFFFF),
                            0.46f to CyanPrimary.copy(alpha = if (isListening) 0.72f else 0.38f),
                            0.50f to Color(0xE6F8FAFC).copy(alpha = if (isListening) 0.90f else 0.56f),
                            0.54f to CyanPrimary.copy(alpha = if (isListening) 0.65f else 0.32f),
                            0.65f to Color(0x26FFFFFF),
                            1.0f to Color(0x18FFFFFF),
                            start = Offset(sheenCenter - w * 0.55f, 0f),
                            end = Offset(sheenCenter + w * 0.55f, h)
                        )

                        if (!TvPerformanceMode.animationsDisabled) {
                            // Subtle grounded ambient shadow + cool RNA Cyan under-diffusion
                            drawRoundRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        CyanPrimary.copy(alpha = (if (isListening) 0.16f else 0.08f) * glowIntensity),
                                        Color(0xFF94A3B8).copy(alpha = 0.04f * glowIntensity),
                                        Color.Transparent
                                    ),
                                    center = Offset(w * 0.5f, h * 0.82f),
                                    radius = (w * 0.56f).coerceAtLeast(120f)
                                ),
                                topLeft = Offset(-22.dp.toPx(), -10.dp.toPx()),
                                size = Size(w + 44.dp.toPx(), h + 32.dp.toPx()),
                                cornerRadius = CornerRadius(cr + 18.dp.toPx(), cr + 18.dp.toPx())
                            )

                            // Feather-thin edge bloom matching RNA TV focus chrome (no thick neon halo box)
                            val softBloom = 3.5.dp.toPx()
                            drawRoundRect(
                                brush = rimSheenBrush,
                                topLeft = Offset(-softBloom, -softBloom),
                                size = Size(w + softBloom * 2f, h + softBloom * 2f),
                                cornerRadius = CornerRadius(cr + softBloom, cr + softBloom),
                                alpha = (if (isListening) 0.22f else 0.11f) * glowIntensity
                            )
                        }

                        // Crisp 1.1dp architectural glass hairline with gentle moving sheen
                        drawRoundRect(
                            brush = rimSheenBrush,
                            topLeft = Offset(-0.6.dp.toPx(), -0.6.dp.toPx()),
                            size = Size(w + 1.2.dp.toPx(), h + 1.2.dp.toPx()),
                            cornerRadius = CornerRadius(cr + 0.6.dp.toPx(), cr + 0.6.dp.toPx()),
                            style = Stroke(width = 1.15.dp.toPx()),
                            alpha = 0.85f * glowIntensity
                        )
                    }
                    .clickable(enabled = false) {}
                    .testTag("tv_voice_assistant_sheet")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(dockCorner))
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color(0xF5121724),
                                0.55f to Color(0xFA0D111C),
                                1.0f to Color(0xFC080B12)
                            )
                        )
                        .drawBehind {
                            // Subtle top machined-glass specular highlight
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    0.0f to Color.Transparent,
                                    0.22f to Color(0x1EFFFFFF),
                                    0.5f to Color(0x32FFFFFF),
                                    0.78f to Color(0x1EFFFFFF),
                                    1.0f to Color.Transparent
                                ),
                                start = Offset(dockCorner.toPx(), 1f),
                                end = Offset(size.width - dockCorner.toPx(), 1f),
                                strokeWidth = 1f
                            )
                        }
                        .then(
                            if (TvPerformanceMode.animationsDisabled) Modifier
                            else Modifier.animateContentSize(
                                animationSpec = spring(
                                    dampingRatio = 0.86f,
                                    stiffness = 380f
                                )
                            )
                        )
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // ZONE A: Full-Width Editorial AI Response Stage (uses full freed width!)
                        if (showEditorialStage) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Quiet Editorial Header: User Prompt + Whisper-Subtle Model Attribution
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = Color(0xFF38BDF8),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        if (completedQuery.isNotBlank()) {
                                            Text(
                                                text = completedQuery,
                                                style = typography.labelLarge.copy(
                                                    fontSize = 13.5.sp,
                                                    lineHeight = 18.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    letterSpacing = 0.05.sp
                                                ),
                                                color = Color(0xFF7DD3FC),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Text(
                                        text = activeModelBadge,
                                        style = typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            letterSpacing = 0.35.sp
                                        ),
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Full-Width Editorial AI Reply Body (full Markdown + right-side TV scroll arrows)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 210.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(replyScrollState)
                                            .padding(end = if (replyScrollState.maxValue > 0) 60.dp else 0.dp)
                                    ) {
                                        RnaMarkdownBlockView(
                                            markdown = savedAiReplyText,
                                            textColor = Color(0xFFF1F5F9),
                                            headingColor = Color.White,
                                            accentColor = CyanPrimary,
                                            fontSize = 16.5.sp,
                                            lineHeight = 25.sp,
                                            blockSpacing = 6.dp,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (replyScrollState.maxValue > 0) {
                                        TvRightSideScrollArrows(
                                            scrollState = replyScrollState,
                                            accentColor = CyanPrimary,
                                            upTestTag = "voice_ai_scroll_up_btn",
                                            downTestTag = "voice_ai_scroll_down_btn",
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .padding(end = 2.dp)
                                        )
                                    }
                                }
                            }

                            // Razor-thin luminous hairline divider
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(0.8.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            0.0f to Color.Transparent,
                                            0.12f to Color(0x1EFFFFFF),
                                            0.5f to Color(0x2BFFFFFF),
                                            0.88f to Color(0x1EFFFFFF),
                                            1.0f to Color.Transparent
                                        )
                                    )
                            )
                        }

                        // ZONE B: Sculpted Control Rail — Luminous Voice Orb + Live Status + Minimal Icon-Only Actions
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // 1. Luminous Voice Orb (Live Acoustic Wave / Thinking Ring / Crisp Mic)
                            var micFocused by remember { mutableStateOf(false) }
                            val micScale by animateFloatPerf(
                                targetValue = when {
                                    TvPerformanceMode.animationsDisabled -> 1f
                                    micFocused -> 1.07f
                                    else -> 1f
                                },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "VoiceOrbScale"
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(50.dp)
                                    .scale(micScale)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            micFocused -> Brush.radialGradient(
                                                listOf(Color(0xFFFFFFFF), Color(0xFFE2E8F0))
                                            )
                                            isListening -> Brush.radialGradient(
                                                listOf(CyanPrimary, Color(0xFF0E7490))
                                            )
                                            isThinking -> Brush.radialGradient(
                                                listOf(Color(0xFF1A2234), Color(0xFF0E1320))
                                            )
                                            else -> Brush.radialGradient(
                                                listOf(Color(0xFF161D2D), Color(0xFF0D111C))
                                            )
                                        }
                                    )
                                    .drawBehind {
                                        val ringColor = when {
                                            micFocused -> Color.White
                                            isListening -> CyanPrimary
                                            else -> Color(0x40FFFFFF)
                                        }
                                        drawCircle(
                                            color = ringColor,
                                            radius = (size.minDimension / 2f) - 1.dp.toPx(),
                                            style = Stroke(width = if (micFocused || isListening) 1.75.dp.toPx() else 1.dp.toPx())
                                        )
                                    }
                                    .focusRequester(micButtonFocus)
                                    .onFocusChanged { micFocused = it.isFocused }
                                    .clickable {
                                        if (isListening || isPreparingVoiceMic) {
                                            cancelVoiceJobs()
                                            isPreparingVoiceMic = false
                                            isListening = false
                                            stopActiveRecognizerSafely(alsoCancel = true)
                                            if (liveTranscript.isBlank()) assistantStatusText = "Ask RNA AI"
                                        } else {
                                            triggerVoiceRecognitionOrPermission(
                                                onTrigger = { triggerVoiceCapture() }
                                            )
                                        }
                                    }
                                    .focusable()
                                    .testTag("tv_ai_mic_button")
                            ) {
                                when {
                                    isListening -> {
                                        // Live 4-bar acoustic voice equalizer
                                        VoiceAcousticWaveIndicator(
                                            phase = wavePhase,
                                            barColor = if (micFocused) Color(0xFF090E1A) else Color.White,
                                            animate = !TvPerformanceMode.animationsDisabled
                                        )
                                    }
                                    (isPreparingVoiceMic || isThinking) && !TvPerformanceMode.animationsDisabled -> {
                                        CircularProgressIndicator(
                                            color = if (micFocused) Color(0xFF090E1A) else Color(0xFF38BDF8),
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                    else -> {
                                        Icon(
                                            imageVector = Icons.Default.Mic,
                                            contentDescription = "Speak",
                                            tint = if (micFocused) Color(0xFF090E1A) else Color(0xFF7DD3FC),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }

                            // 2. Center Live Voice Status / Transcript Stage (expands generously without clutter)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (!showEditorialStage) {
                                    if (liveTranscript.isNotBlank() && (isListening || isThinking)) {
                                        Text(
                                            text = liveTranscript,
                                            style = typography.bodyLarge.copy(
                                                fontSize = 18.sp,
                                                lineHeight = 25.sp,
                                                fontWeight = FontWeight.Medium,
                                                letterSpacing = (-0.15).sp
                                            ),
                                            color = Color(0xFFF8FAFC),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else {
                                        val thinkingLabel = if (thinkingSeconds == 1) "1s" else "${thinkingSeconds}s"
                                        Text(
                                            text = if (isThinking) "Thinking · $thinkingLabel" else assistantStatusText,
                                            style = typography.titleMedium.copy(
                                                fontSize = 17.5.sp,
                                                lineHeight = 24.sp,
                                                fontWeight = FontWeight.Medium,
                                                letterSpacing = (-0.1).sp
                                            ),
                                            color = when {
                                                isListening -> Color(0xFFF8FAFC)
                                                isThinking -> Color(0xFFBAE6FD)
                                                else -> Color(0xFFE2E8F0)
                                            },
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Quiet single-line model attribution below when idle/thinking (never bulky pills)
                                    if (!isListening && !isPreparingVoiceMic) {
                                        Text(
                                            text = activeModelBadge,
                                            style = typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                letterSpacing = 0.35.sp
                                            ),
                                            color = Color(0xFF64748B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    // Editorial stage above holds the full AI reply; bottom center shows live follow-up state only
                                    val followUpStatus = when {
                                        isThinking -> {
                                            val s = if (thinkingSeconds == 1) "1s" else "${thinkingSeconds}s"
                                            "Thinking · $s"
                                        }
                                        isListening && liveTranscript.isNotBlank() -> liveTranscript
                                        isListening -> "Listening…"
                                        isPreparingVoiceMic -> "Starting microphone…"
                                        else -> ""
                                    }
                                    if (followUpStatus.isNotBlank()) {
                                        Text(
                                            text = followUpStatus,
                                            style = typography.bodyMedium.copy(
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = if (isListening) Color(0xFF7DD3FC) else Color(0xFF94A3B8),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // 3. Minimal Ghost Action Tray (Icon-Only: Type, Replay, TTS, Agent Logo — NO Agent text, NO X button!)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0x0DFFFFFF),
                                border = BorderStroke(0.75.dp, Color(0x16FFFFFF))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    // Type Icon Button
                                    ObsidianDockIconAction(
                                        icon = Icons.Default.Keyboard,
                                        contentDescription = "Type",
                                        active = isTypingMode,
                                        accentColor = VioletSecondary,
                                        focusRequester = typeButtonFocus,
                                        testTag = "tv_ai_type_button",
                                        onClick = {
                                            isTypingMode = !isTypingMode
                                            if (isTypingMode) {
                                                cancelVoiceJobs()
                                                isPreparingVoiceMic = false
                                                isListening = false
                                                stopActiveRecognizerSafely()
                                                scope.launch {
                                                    delay(60L)
                                                    textFieldFocus.safeRequestFocus()
                                                }
                                            }
                                        }
                                    )

                                    // Replay Audio Icon Button
                                    ObsidianDockIconAction(
                                        icon = Icons.Default.Replay,
                                        contentDescription = "Replay Audio",
                                        active = false,
                                        idleTint = if (savedAiReplyText.isNotBlank()) Color(0xFFCBD5E1) else Color(0xFF475569),
                                        accentColor = EmeraldSuccess,
                                        focusRequester = listenButtonFocus,
                                        testTag = "tv_ai_listen_again_button",
                                        onClick = {
                                            val textToReplay = savedAiReplyText.ifBlank { assistantStatusText }
                                            if (textToReplay.isNotBlank() &&
                                                textToReplay != "Ask RNA AI" &&
                                                textToReplay != "Listening…" &&
                                                textToReplay != "Starting microphone…"
                                            ) {
                                                speakTextForce(textToReplay)
                                            }
                                        }
                                    )

                                    // TTS Voice Output Toggle Icon Button
                                    ObsidianDockIconAction(
                                        icon = if (ttsEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                        contentDescription = if (ttsEnabled) "Mute Voice" else "Enable Voice",
                                        active = false,
                                        idleTint = if (ttsEnabled) Color(0xFF7DD3FC) else Color(0xFF64748B),
                                        accentColor = CyanPrimary,
                                        testTag = "tv_assistant_tts_toggle_chip",
                                        onClick = {
                                            val next = !ttsEnabled
                                            if (!next) RnaTtsController.stop()
                                            onToggleTts(next)
                                        }
                                    )

                                    // Autonomous Agent Logo-Only Icon Button (Zero Text!)
                                    ObsidianDockIconAction(
                                        icon = Icons.Default.SmartToy,
                                        contentDescription = "Autonomous Agent",
                                        active = true,
                                        activeContainerColor = Color(0x2638BDF8),
                                        idleTint = Color(0xFF38BDF8),
                                        accentColor = Color(0xFF38BDF8),
                                        focusRequester = agentButtonFocus,
                                        testTag = "tv_ai_agent_mode_button",
                                        onClick = {
                                            cancelVoiceJobs()
                                            isPreparingVoiceMic = false
                                            isListening = false
                                            stopActiveRecognizerSafely()
                                            RnaTtsController.stop()
                                            RnaAutonomousAgentController.installedAppsSnapshot = allApps
                                            RnaAutonomousAgentController.enterAgentMode()
                                            if (onEnterAgentMode != null) {
                                                onEnterAgentMode.invoke()
                                            } else {
                                                onDismiss()
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // ZONE C: Seamless Inline Keyboard Input Row when Type is active
                        PerfAnimatedVisibility(visible = isTypingMode) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = typedInput,
                                    onValueChange = { typedInput = it },
                                    placeholder = {
                                        Text(
                                            text = "Ask RNA AI…",
                                            style = typography.bodyMedium.copy(fontSize = 14.5.sp),
                                            color = Color(0xFF64748B)
                                        )
                                    },
                                    textStyle = typography.bodyLarge.copy(
                                        fontSize = 15.5.sp,
                                        color = Color(0xFFF8FAFC)
                                    ),
                                    singleLine = true,
                                    shape = RoundedCornerShape(22.dp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            if (typedInput.isNotBlank()) {
                                                val q = typedInput
                                                typedInput = ""
                                                submitQueryToAssistant(q)
                                            }
                                        }
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color(0xFF38BDF8),
                                        unfocusedBorderColor = Color(0x24FFFFFF),
                                        focusedTextColor = Color(0xFFF8FAFC),
                                        unfocusedTextColor = Color(0xFFF8FAFC),
                                        focusedContainerColor = Color(0xCC0D1424),
                                        unfocusedContainerColor = Color(0x990D1424),
                                        cursorColor = Color(0xFF38BDF8)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(textFieldFocus)
                                        .testTag("tv_ai_type_input_field")
                                )

                                var sendFocused by remember { mutableStateOf(false) }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                sendFocused -> Color.White
                                                typedInput.isNotBlank() -> Color(0xFF38BDF8)
                                                else -> Color(0xFF182338)
                                            }
                                        )
                                        .onFocusChanged { sendFocused = it.isFocused }
                                        .clickable {
                                            if (typedInput.isNotBlank()) {
                                                val q = typedInput
                                                typedInput = ""
                                                submitQueryToAssistant(q)
                                            }
                                        }
                                        .focusable()
                                        .testTag("tv_ai_send_typed_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send",
                                        tint = if (sendFocused || typedInput.isNotBlank()) Color(0xFF070B14) else Color(0xFF64748B),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating App Creation Hover Card (for $start ... app-tools;)
            RnaAppCreationHoverCardOverlay(
                context = context,
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
    }
}

@Composable
private fun ObsidianDockIconAction(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    accentColor: Color,
    idleTint: Color = Color(0xFFCBD5E1),
    activeContainerColor: Color = accentColor.copy(alpha = 0.24f),
    focusRequester: FocusRequester? = null,
    testTag: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatPerf(
        targetValue = if (isFocused && !TvPerformanceMode.animationsDisabled) 1.08f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "DockIconScale_$testTag"
    )

    val containerColor = when {
        isFocused -> Color.White
        active -> activeContainerColor
        else -> Color.Transparent
    }
    val iconTint = when {
        isFocused -> Color(0xFF070B14)
        active -> accentColor
        else -> idleTint
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(containerColor)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick)
            .focusable()
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun VoiceAcousticWaveIndicator(
    phase: Float,
    barColor: Color,
    animate: Boolean
) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val barCount = 4
        val barWidth = 2.8.dp.toPx()
        val gap = 3.dp.toPx()
        val totalWidth = barCount * barWidth + (barCount - 1) * gap
        val startX = (size.width - totalWidth) / 2f
        val centerY = size.height / 2f
        val maxHalfHeight = size.height * 0.42f
        val minHalfHeight = size.height * 0.14f

        for (i in 0 until barCount) {
            val weight = if (animate) {
                val wave = sin(phase + i * 1.15f)
                ((wave + 1f) * 0.5f).coerceIn(0f, 1f)
            } else {
                when (i) {
                    1, 2 -> 0.85f
                    else -> 0.42f
                }
            }
            val halfH = minHalfHeight + (maxHalfHeight - minHalfHeight) * weight
            val x = startX + i * (barWidth + gap) + barWidth / 2f
            drawLine(
                color = barColor,
                start = Offset(x, centerY - halfH),
                end = Offset(x, centerY + halfH),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun formatVoiceAiRichText(raw: String): AnnotatedString {
    return buildAnnotatedString {
        var idx = 0
        while (idx < raw.length) {
            val boldStart = raw.indexOf("**", idx)
            if (boldStart < 0) {
                append(raw.substring(idx))
                break
            }
            if (boldStart > idx) {
                append(raw.substring(idx, boldStart))
            }
            val boldEnd = raw.indexOf("**", boldStart + 2)
            if (boldEnd < 0) {
                append(raw.substring(boldStart + 2))
                break
            }
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = Color.White)) {
                append(raw.substring(boldStart + 2, boldEnd))
            }
            idx = boldEnd + 2
        }
    }
}

private inline fun triggerVoiceRecognitionOrPermission(onTrigger: () -> Unit) {
    onTrigger()
}
