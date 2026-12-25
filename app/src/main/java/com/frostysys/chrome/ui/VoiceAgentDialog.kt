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
import com.frostysys.chrome.ai.SteroidsAiRouter
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.model.BrowserTab
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

/**
 * Comet-style live Voice Agent using SpeechRecognizer (STT) + TextToSpeech (TTS) + SteroidsAiRouter.
 * Parses silent JSON directives from the AI so raw command syntax is NEVER shown to the user —
 * only natural spoken/displayed responses appear while browser actions execute immediately.
 */
class VoiceAgentDialog(
    private val host: MainActivity,
    private val onExecuteAction: (action: String, value: String) -> Unit
) : BottomSheetDialog(host, R.style.Theme_ChromeOnSteroids_BottomSheet) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isMuted = false
    private var waveAnimator: ValueAnimator? = null
    private val waveBars = mutableListOf<View>()
    private var activeLevel = 0.2f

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
        repeat(15) { i ->
            val bar = View(host).apply {
                setBackgroundResource(R.drawable.bg_pill_white)
                backgroundTintList = android.content.res.ColorStateList.valueOf(colors[i % colors.size])
                layoutParams = LinearLayout.LayoutParams(
                    UiAnimUtil.dp(host, 5),
                    UiAnimUtil.dp(host, 12)
                ).apply {
                    marginStart = UiAnimUtil.dp(host, 4)
                    marginEnd = UiAnimUtil.dp(host, 4)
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
            duration = 950L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val phase = anim.animatedValue as Float
                waveBars.forEachIndexed { idx, bar ->
                    val wave = (kotlin.math.sin(phase + idx * 0.55f) + 1f) * 0.5f
                    val h = UiAnimUtil.dp(host, (10 + (wave * 34 * (0.4f + activeLevel))).toInt())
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
        tvSubStatus.text = "Try \"Open YouTube\", \"Search weather\", \"New tab\", \"Scroll down\""
        tvTranscript.text = "Go ahead, I'm listening."
        activeLevel = 0.35f

        if (!SpeechRecognizer.isRecognitionAvailable(host)) {
            tvStatus.text = "Voice unavailable"
            tvTranscript.text = "Speech recognition service is not installed on this device."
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
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — tap the mic and try again."
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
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
        tvStatus.text = "Thinking…"
        tvSubStatus.text = "Executing silently in background"

        // Fast local deterministic commands execute instantaneously with zero latency!
        val fast = tryLocalCommand(utterance)
        if (fast != null) {
            applyDirective(fast.first, fast.second, fast.third)
            return
        }

        // Fallback to SteroidsAiRouter with strict JSON action schema
        host.lifecycleScope.launch {
            val activeTab: BrowserTab? = host.getActiveTabForAgent()
            val system = """
                You are Chrome on Steroids voice browser agent.
                Respond ONLY with a single raw JSON object (no markdown, no explanation outside JSON):
                {"action":"open_url|search|go_back|go_forward|reload|new_tab|new_incognito_tab|close_tab|scroll_down|scroll_up|summarize_page|reply","value":"url or query or empty","speak":"Short natural friendly sentence max 18 words"}
                Active tab URL: ${activeTab?.url.orEmpty()}
                Active tab title: ${activeTab?.title.orEmpty()}
                Default search engine: ${ChromePrefs.getSearchEngine(host).displayName}
            """.trimIndent()

            val outcome = SteroidsAiRouter.generate(
                ctx = host,
                systemPrompt = system,
                userPrompt = utterance
            )
            outcome.onSuccess { res ->
                val parsed = parseDirective(res.text)
                applyDirective(parsed.first, parsed.second, parsed.third)
            }.onFailure {
                // Safe fallback: treat as web search
                applyDirective("search", utterance, "Searching for $utterance.")
            }
        }
    }

    private fun tryLocalCommand(raw: String): Triple<String, String, String>? {
        val q = raw.trim().lowercase(Locale.US)
        return when {
            q.startsWith("open ") -> {
                val target = q.removePrefix("open ").trim().removeSuffix(".")
                val url = when {
                    target.contains("youtube") -> "https://m.youtube.com"
                    target.contains("google") -> "https://www.google.com"
                    target.contains("github") -> "https://github.com"
                    target.contains("wikipedia") -> "https://en.m.wikipedia.org"
                    target.contains("reddit") -> "https://www.reddit.com"
                    target.contains("twitter") || target == "x" -> "https://x.com"
                    target.contains(".") -> if (target.startsWith("http")) target else "https://$target"
                    else -> "https://${target.replace(" ", "")}.com"
                }
                Triple("open_url", url, "${target.replaceFirstChar { it.uppercase() }} is open.")
            }
            q.startsWith("search for ") -> {
                val term = raw.substringAfter("for ", "").trim()
                Triple("search", term, "Searching for $term.")
            }
            q.startsWith("search ") -> {
                val term = raw.substringAfter(" ", "").trim()
                Triple("search", term, "Searching for $term.")
            }
            q in listOf("go back", "back", "previous page") -> Triple("go_back", "", "Going back.")
            q in listOf("go forward", "forward", "next page") -> Triple("go_forward", "", "Going forward.")
            q in listOf("reload", "refresh", "reload page", "refresh page") -> Triple("reload", "", "Refreshing page.")
            q.contains("incognito") -> Triple("new_incognito_tab", "", "Opening an Incognito tab.")
            q in listOf("new tab", "open new tab") -> Triple("new_tab", "", "Opening a new tab.")
            q in listOf("close tab", "close this tab") -> Triple("close_tab", "", "Closed the current tab.")
            q.contains("scroll down") -> Triple("scroll_down", "", "Scrolling down.")
            q.contains("scroll up") -> Triple("scroll_up", "", "Scrolling up.")
            else -> null
        }
    }

    private fun parseDirective(raw: String): Triple<String, String, String> {
        val cleaned = raw.trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            runCatching {
                val obj = JSONObject(cleaned.substring(start, end + 1))
                val action = obj.optString("action", "reply")
                val value = obj.optString("value", "")
                val speak = obj.optString("speak", "Done.").trim()
                return Triple(action, value, speak.ifBlank { "Done." })
            }
        }
        // Never leak raw JSON syntax if model returned text
        val safeReply = cleaned.replace(Regex("[{}\\[\\]\"]"), "").trim().take(180).ifBlank { "Done." }
        return Triple("reply", "", safeReply)
    }

    private fun applyDirective(action: String, value: String, speakText: String) {
        activeLevel = 0.45f
        tvStatus.text = "Done"
        tvSubStatus.text = "Tap mic to give another command"
        tvTranscript.text = speakText
        if (action != "reply") {
            onExecuteAction(action, value)
        }
        if (!isMuted && ttsReady) {
            tts?.speak(speakText, TextToSpeech.QUEUE_FLUSH, null, "cos_voice_reply")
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
