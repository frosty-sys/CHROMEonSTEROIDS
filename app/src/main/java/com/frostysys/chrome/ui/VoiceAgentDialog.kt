package com.frostysys.chrome.ui

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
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
import com.frostysys.chrome.model.BrowserTab
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

/**
 * Compact Comet-style live Voice Agent using SpeechRecognizer (STT) + TextToSpeech (TTS)
 * + shared BrowserAgentHelper + SteroidsAiRouter.
 * Sends visible clickable webpage elements to the AI so it can actually press buttons & navigate sites.
 * Saves voice conversations into Chat History by default (unless Incognito or turned off in Settings).
 */
class VoiceAgentDialog(
    private val host: MainActivity,
    private val onExecuteAction: (action: String, value: String, extra: String) -> Unit
) : BottomSheetDialog(host, R.style.Theme_ChromeOnSteroids_BottomSheet) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isMuted = false
    private var waveAnimator: ValueAnimator? = null
    private val waveBars = mutableListOf<View>()
    private var activeLevel = 0.2f
    private val voiceSessionId: String = UUID.randomUUID().toString()
    private val voiceMessages = mutableListOf<AiChatMessage>()

    private lateinit var tvStatus: TextView
    private lateinit var tvSubStatus: TextView
    private lateinit var tvTranscript: TextView
    private lateinit var btnMute: ImageButton
    private lateinit var waveContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.dialog_voice_agent)

        tvStatus = findViewById(R.id.tvVoiceStatus)!!
        tvSubStatus = findViewById(R.id.tvVoiceSubStatus)!!
        tvTranscript = findViewById(R.id.tvVoiceTranscript)!!
        btnMute = findViewById(R.id.btnVoiceMute)!!
        waveContainer = findViewById(R.id.voiceWaveContainer)!!

        tvSubStatus.visibility = View.GONE
        buildWaveBars()
        startWaveAnimation()

        btnMute.setOnClickListener {
            isMuted = !isMuted
            btnMute.setImageResource(if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up)
            if (isMuted) tts?.stop()
        }
        findViewById<View>(R.id.btnVoiceClose)?.setOnClickListener { dismiss() }
        findViewById<View>(R.id.btnVoiceRestart)?.setOnClickListener { startListening() }

        tts = TextToSpeech(host) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                ttsReady = true
            }
        }

        setOnDismissListener { cleanup() }
        startListening()
    }

    private fun buildWaveBars() {
        waveContainer.removeAllViews()
        waveBars.clear()
        val colors = listOf(0xFF22D3EE.toInt(), 0xFF38BDF8.toInt(), 0xFF818CF8.toInt(), 0xFFA78BFA.toInt())
        repeat(14) { i ->
            val bar = View(host).apply {
                setBackgroundResource(R.drawable.bg_pill_white)
                backgroundTintList = android.content.res.ColorStateList.valueOf(colors[i % colors.size])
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
        tvStatus.text = "Working…"
        tvSubStatus.visibility = View.GONE

        val fast = BrowserAgentHelper.tryLocalCommand(utterance)
        if (fast != null) {
            applyDirective(utterance, fast.action, fast.value, fast.extra, fast.reply)
            return
        }

        val activeTab: BrowserTab? = host.getActiveTabForAgent()
        val wv = host.getActiveWebViewForAgent()
        // Extract visible clickable buttons/links/inputs on the current webpage before calling the AI
        BrowserAgentHelper.extractInteractiveElements(wv) { elements ->
            host.lifecycleScope.launch {
                val system = BrowserAgentHelper.buildAgentSystemPrompt(
                    host = host,
                    activeTab = activeTab,
                    interactiveElements = elements
                )
                val outcome = SteroidsAiRouter.generate(
                    ctx = host,
                    systemPrompt = system,
                    userPrompt = utterance
                )
                outcome.onSuccess { res ->
                    val parsed = BrowserAgentHelper.parseDirective(res.text)
                    applyDirective(utterance, parsed.action, parsed.value, parsed.extra, parsed.reply)
                }.onFailure {
                    applyDirective(utterance, "search", utterance, "", "Searching for $utterance.")
                }
            }
        }
    }

    private fun applyDirective(
        userText: String,
        action: String,
        value: String,
        extra: String,
        speakText: String
    ) {
        val cleanReply = speakText.replace("**", "")
        activeLevel = 0.45f
        tvStatus.text = "Done"
        tvSubStatus.visibility = View.GONE
        tvTranscript.text = cleanReply

        val isIncognitoTab = host.getActiveTabForAgent()?.isIncognito == true
        if (!isIncognitoTab && ChromePrefs.isSaveVoiceHistoryEnabled(host)) {
            voiceMessages.add(AiChatMessage(isUser = true, text = userText))
            voiceMessages.add(
                AiChatMessage(
                    isUser = false,
                    text = cleanReply,
                    modelBadge = if (action != "reply") "Voice Agent" else "Voice"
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

        if (action != "reply") {
            onExecuteAction(action, value, extra)
        }
        if (!isMuted && ttsReady) {
            tts?.speak(cleanReply, TextToSpeech.QUEUE_FLUSH, null, "cos_voice_reply")
        }
    }

    private fun cleanup() {
        waveAnimator?.cancel()
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
    }
}
