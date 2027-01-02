package com.frostysys.chrome.ui

import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.frostysys.R
import com.frostysys.chrome.ai.BrowserAgentHelper
import com.frostysys.chrome.ai.SteroidsAiRouter
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.AiChatMessage
import com.frostysys.chrome.model.AiChatSession
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

/**
 * Compact autonomous multi-step Voice Agent:
 *  - Rolling context memory across turns & steps
 *  - Multi-step loop executing up to 10 actions until AI emits done=true / finish / stop_agent
 *  - Automatic hands-free re-listening after TTS finishes speaking (with Settings + header toggle)
 */
class VoiceAgentDialog(
    private val host: MainActivity,
    private val onExecuteAction: (action: String, value: String, extra: String) -> Unit
) : BottomSheetDialog(host, R.style.Theme_ChromeOnSteroids_BottomSheet) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    @Volatile private var pendingTtsText: String? = null
    private var isMuted = false
    private var isClosing = false
    private var waveAnimator: ValueAnimator? = null
    private val waveBars = mutableListOf<View>()
    private var activeLevel = 0.2f
    private val voiceSessionId: String = UUID.randomUUID().toString()
    private val voiceMessages = mutableListOf<AiChatMessage>()
    private val agentMemory = mutableListOf<String>()
    private var agentLoopJob: Job? = null

    private lateinit var tvStatus: TextView
    private lateinit var tvSubStatus: TextView
    private lateinit var tvTranscript: TextView
    private lateinit var btnMute: ImageButton
    private lateinit var btnAutoListen: ImageButton
    private lateinit var waveContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.dialog_voice_agent)

        tvStatus = requireNotNull(findViewById(R.id.tvVoiceStatus)) { "Missing tvVoiceStatus" }
        tvSubStatus = requireNotNull(findViewById(R.id.tvVoiceSubStatus)) { "Missing tvVoiceSubStatus" }
        tvTranscript = requireNotNull(findViewById(R.id.tvVoiceTranscript)) { "Missing tvVoiceTranscript" }
        btnMute = requireNotNull(findViewById(R.id.btnVoiceMute)) { "Missing btnVoiceMute" }
        btnAutoListen = requireNotNull(findViewById(R.id.btnVoiceAutoListen)) { "Missing btnVoiceAutoListen" }
        waveContainer = requireNotNull(findViewById(R.id.voiceWaveContainer)) { "Missing voiceWaveContainer" }

        tvSubStatus.visibility = View.GONE
        buildWaveBars()
        startWaveAnimation()
        refreshAutoListenIcon()

        btnAutoListen.setOnClickListener {
            val next = !ChromePrefs.isAutoListenAfterSpeakEnabled(host)
            ChromePrefs.setAutoListenAfterSpeakEnabled(host, next)
            refreshAutoListenIcon()
            tvSubStatus.visibility = View.VISIBLE
            tvSubStatus.text = if (next) "Auto-listen ON" else "Auto-listen OFF"
        }

        btnMute.setOnClickListener {
            isMuted = !isMuted
            btnMute.setImageResource(if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up)
            if (isMuted) tts?.stop()
        }
        findViewById<View>(R.id.btnVoiceClose)?.setOnClickListener { dismiss() }
        findViewById<View>(R.id.btnVoiceRestart)?.setOnClickListener {
            agentLoopJob?.cancel()
            startListening()
        }

        tts = TextToSpeech(host.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                runCatching {
                    tts?.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    val res = tts?.setLanguage(Locale.getDefault())
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale.US)
                    }
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onError(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            if (utteranceId == "cos_voice_reply_final" && !isClosing && ChromePrefs.isAutoListenAfterSpeakEnabled(host)) {
                                host.runOnUiThread {
                                    waveContainer.postDelayed({
                                        if (!isClosing && isShowing) startListening()
                                    }, 300L)
                                }
                            }
                        }
                    })
                }
                ttsReady = true
                val queued = pendingTtsText
                pendingTtsText = null
                if (!queued.isNullOrBlank() && !isClosing && !isMuted) {
                    host.runOnUiThread {
                        tts?.speak(queued, TextToSpeech.QUEUE_FLUSH, null, "cos_voice_reply_final")
                    }
                }
            }
        }

        setOnDismissListener { cleanup() }
        startListening()
    }

    private fun refreshAutoListenIcon() {
        val on = ChromePrefs.isAutoListenAfterSpeakEnabled(host)
        btnAutoListen.imageTintList = ColorStateList.valueOf(
            if (on) Color.parseColor("#22D3EE") else Color.parseColor("#64748B")
        )
    }

    private fun buildWaveBars() {
        waveContainer.removeAllViews()
        waveBars.clear()
        val colors = listOf(0xFF22D3EE.toInt(), 0xFF38BDF8.toInt(), 0xFF818CF8.toInt(), 0xFFA78BFA.toInt())
        repeat(14) { i ->
            val bar = View(host).apply {
                setBackgroundResource(R.drawable.bg_pill_white)
                backgroundTintList = ColorStateList.valueOf(colors[i % colors.size])
                layoutParams = LinearLayout.LayoutParams(
                    UiAnimUtil.dp(host, 4),
                    UiAnimUtil.dp(host, 10)
                ).apply {
                    marginEnd = UiAnimUtil.dp(host, 5)
                    gravity = Gravity.CENTER_VERTICAL
                }
            }
            waveBars.add(bar)
            waveContainer.addView(bar)
        }
    }

    private fun startWaveAnimation() {
        waveAnimator?.cancel()
        waveAnimator = ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
            duration = 900L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val phase = anim.animatedValue as Float
                waveBars.forEachIndexed { idx, bar ->
                    val wave = (kotlin.math.sin(phase + idx * 0.55f) + 1f) * 0.5f
                    val h = UiAnimUtil.dp(host, (8 + (wave * 24 * (0.4f + activeLevel))).toInt())
                    val lp = bar.layoutParams
                    lp.height = h
                    bar.layoutParams = lp
                }
            }
            start()
        }
    }

    private fun startListening() {
        if (isClosing) return
        tts?.stop()
        tvStatus.text = "Listening…"
        tvSubStatus.visibility = View.GONE
        tvTranscript.text = "Go ahead, I'm listening."
        activeLevel = 0.35f

        if (!SpeechRecognizer.isRecognitionAvailable(host)) {
            tvStatus.text = "Voice unavailable"
            tvTranscript.text = "Speech recognition service is not installed."
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(host).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { tvStatus.text = "Listening…" }
                override fun onBeginningOfSpeech() { activeLevel = 0.7f }
                override fun onRmsChanged(rmsdB: Float) {
                    activeLevel = ((rmsdB + 2f) / 10f).coerceIn(0.15f, 1.0f)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { tvStatus.text = "Thinking…"; activeLevel = 0.25f }
                override fun onError(error: Int) {
                    tvStatus.text = "Tap mic to try again"
                    tvTranscript.text = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — tap mic to retry."
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                        else -> "Voice recognition paused."
                    }
                    activeLevel = 0.1f
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!p.isNullOrBlank()) tvTranscript.text = "“$p”"
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isBlank()) {
                        tvStatus.text = "Tap mic to try again"
                        return
                    }
                    tvTranscript.text = "“$text”"
                    handleCommand(text)
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
        runCatching { speechRecognizer?.startListening(intent) }.onFailure {
            tvStatus.text = "Could not start mic"
        }
    }

    private fun handleCommand(utterance: String) {
        agentLoopJob?.cancel()
        tvStatus.text = "Working…"
        tvSubStatus.visibility = View.GONE

        // Fast deterministic single-step shortcut
        val fast = BrowserAgentHelper.tryLocalCommand(utterance)
        if (fast != null) {
            agentMemory.add("User asked: \"$utterance\" -> Executed ${fast.action}(${fast.value})")
            applyFinalReply(utterance, fast.action, fast.value, fast.extra, fast.reply, executeFirst = true)
            return
        }

        // Autonomous multi-step loop (up to 10 steps until AI emits done=true / finish)
        agentLoopJob = host.lifecycleScope.launch {
            agentMemory.add("User goal: \"$utterance\"")
            val maxSteps = 10
            var lastReply = "Done."
            var anyActionTaken = false

            for (step in 1..maxSteps) {
                if (isClosing) return@launch
                tvStatus.text = if (step == 1) "Thinking…" else "Step $step…"
                val activeTab = host.getActiveTabForAgent()
                val elements = extractElementsSuspend()
                val system = BrowserAgentHelper.buildAgentSystemPrompt(
                    host = host,
                    activeTab = activeTab,
                    interactiveElements = elements,
                    agentMemory = agentMemory,
                    stepNumber = step
                )
                val prompt = if (step == 1) utterance else "Continue the user goal: \"$utterance\". Check the updated page and previous actions. Return done=true with action=\"finish\" once complete."
                val outcome = SteroidsAiRouter.generate(ctx = host, systemPrompt = system, userPrompt = prompt)
                val res = outcome.getOrNull()
                if (res == null) {
                    if (!anyActionTaken) {
                        applyFinalReply(utterance, "search", utterance, "", "Searching for $utterance.", executeFirst = true)
                    } else {
                        applyFinalReply(utterance, "finish", "", "", lastReply, executeFirst = false)
                    }
                    return@launch
                }

                val dir = BrowserAgentHelper.parseDirective(res.text)
                lastReply = dir.reply.replace("**", "")
                tvSubStatus.visibility = View.VISIBLE
                tvSubStatus.text = "${dir.action} (step $step)"
                tvTranscript.text = lastReply

                if (BrowserAgentHelper.isTerminalAction(dir.action) || dir.done) {
                    if (!BrowserAgentHelper.isTerminalAction(dir.action)) {
                        onExecuteAction(dir.action, dir.value, dir.extra)
                        agentMemory.add("Step $step: ${dir.action}(${dir.value}) [final]")
                    }
                    applyFinalReply(utterance, dir.action, dir.value, dir.extra, lastReply, executeFirst = false)
                    return@launch
                }

                anyActionTaken = true
                onExecuteAction(dir.action, dir.value, dir.extra)
                agentMemory.add("Step $step: ${dir.action}(${dir.value}${if (dir.extra.isNotBlank()) ", text=${dir.extra}" else ""}) -> $lastReply")
                // Give navigation/DOM actions time to settle before re-scanning
                delay(if (dir.action in listOf("open_url", "search", "reload", "go_back", "go_forward")) 2_100L else 950L)
            }

            applyFinalReply(utterance, "finish", "", "", lastReply, executeFirst = false)
        }
    }

    private suspend fun extractElementsSuspend(): String {
        val def = CompletableDeferred<String>()
        host.extractInteractiveElementsForAgent {
            if (!def.isCompleted) def.complete(it)
        }
        return def.await()
    }

    private fun applyFinalReply(
        userText: String,
        action: String,
        value: String,
        extra: String,
        speakText: String,
        executeFirst: Boolean
    ) {
        val cleanReply = speakText.replace("**", "")
        activeLevel = 0.45f
        tvStatus.text = "Done"
        tvSubStatus.visibility = View.GONE
        tvTranscript.text = cleanReply

        if (!isMuted && cleanReply.isNotBlank()) {
            if (ttsReady && tts != null) {
                tts?.speak(cleanReply, TextToSpeech.QUEUE_FLUSH, null, "cos_voice_reply_final")
            } else {
                pendingTtsText = cleanReply
            }
        } else if (!isClosing && ChromePrefs.isAutoListenAfterSpeakEnabled(host)) {
            host.lifecycleScope.launch {
                delay(1_200L)
                if (!isClosing && isShowing) startListening()
            }
        }

        val isIncognitoTab = host.getActiveTabForAgent()?.isIncognito == true
        if (!isIncognitoTab && ChromePrefs.isSaveVoiceHistoryEnabled(host)) {
            voiceMessages.add(AiChatMessage(isUser = true, text = userText))
            voiceMessages.add(
                AiChatMessage(
                    isUser = false,
                    text = cleanReply,
                    modelBadge = if (!BrowserAgentHelper.isTerminalAction(action)) "Voice Agent" else "Voice"
                )
            )
            val title = "🎙 " + (voiceMessages.firstOrNull { it.isUser }?.text?.take(38) ?: "Voice chat")
            ChromeStore.upsertAiSession(
                host,
                AiChatSession(
                    id = voiceSessionId,
                    title = title,
                    messages = voiceMessages.toList(),
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }

        if (executeFirst && !BrowserAgentHelper.isTerminalAction(action)) {
            onExecuteAction(action, value, extra)
        }
    }

    private fun cleanup() {
        isClosing = true
        agentLoopJob?.cancel()
        waveAnimator?.cancel()
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
    }
}
