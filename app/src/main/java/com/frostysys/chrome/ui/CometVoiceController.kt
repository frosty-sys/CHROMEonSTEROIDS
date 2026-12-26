package com.frostysys.chrome.ui

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.KeyEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.animation.PathInterpolatorCompat
import androidx.lifecycle.lifecycleScope
import com.frostysys.R
import com.frostysys.chrome.ai.BrowserAgentHelper
import com.frostysys.chrome.ai.SteroidsAiRouter
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.AiChatMessage
import com.frostysys.chrome.model.AiChatSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

/**
 * Inline Comet-style Live Voice Agent overlay controller:
 *  - Morphs bottom toolbar icons outward while blooming the live dot-matrix equalizer pill up.
 *  - Renders a floating translucent glass card directly above the toolbar with dynamic
 *    warm amber/gold (listening/thinking) <-> deep teal/cyan (speaking/replying) ambient glow.
 *  - Streams AI responses word-by-word with TTS playback & optional auto-listen continuation.
 *  - Tapping the response card or keyboard icon toggles an inline typing input inside the panel.
 */
class CometVoiceController(
    private val host: MainActivity,
    private val rootOverlay: View,
    private val responseCard: View,
    private val cardGlowBg: View,
    private val tvStatus: TextView,
    private val tvTranscript: TextView,
    private val btnCardClose: View,
    private val btnMute: ImageButton,
    private val btnKeyboard: ImageButton,
    private val btnMic: ImageButton,
    private val typingRow: View,
    private val etTypeInput: EditText,
    private val btnTypeSend: View,
    private val livePill: View,
    private val waveBar: CometWaveBarView,
    private val btnStop: View,
    private val toolbarViewsToMorph: () -> List<View>,
    private val onExecuteAction: (action: String, value: String, extra: String) -> Unit
) {

    var isOpen: Boolean = false
        private set

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isMuted = false
    private var isTypingMode = false
    private var isListening = false

    private var agentLoopJob: Job? = null
    private var streamTextJob: Job? = null
    private var glowAnimator: ValueAnimator? = null
    private var currentGlowTop = Color.parseColor("#66B8862D")
    private var currentGlowBottom = Color.parseColor("#D914181F")
    private val argb = ArgbEvaluator()
    private val smoothOut = PathInterpolatorCompat.create(0.22f, 1f, 0.36f, 1f)

    private var voiceSessionId: String = UUID.randomUUID().toString()
    private val voiceMessages = mutableListOf<AiChatMessage>()
    private val agentMemory = mutableListOf<String>()

    private val glowWarmTop = Color.parseColor("#66B8862D")
    private val glowWarmBot = Color.parseColor("#E61B1710")
    private val glowThinkTop = Color.parseColor("#66A16207")
    private val glowThinkBot = Color.parseColor("#E616161B")
    private val glowTealTop = Color.parseColor("#661E5C6B")
    private val glowTealBot = Color.parseColor("#E6101B20")
    private val glowIdleTop = Color.parseColor("#40334155")
    private val glowIdleBot = Color.parseColor("#E614181F")

    init {
        applyGlowDrawable(glowWarmTop, glowWarmBot)

        btnStop.setOnClickListener { close() }
        btnCardClose.setOnClickListener { close() }

        btnMute.setOnClickListener {
            isMuted = !isMuted
            btnMute.setImageResource(if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up)
            btnMute.alpha = if (isMuted) 0.55f else 1f
            if (isMuted) tts?.stop()
        }

        btnKeyboard.setOnClickListener { toggleTypingMode(!isTypingMode) }
        responseCard.setOnClickListener {
            if (!isTypingMode) toggleTypingMode(true)
        }
        btnMic.setOnClickListener {
            if (isTypingMode) toggleTypingMode(false)
            agentLoopJob?.cancel()
            tts?.stop()
            startListening()
        }

        btnTypeSend.setOnClickListener { submitTypedQuery() }
        etTypeInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_SEND ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                submitTypedQuery()
                true
            } else false
        }
    }

    fun open() {
        if (isOpen) {
            if (!isTypingMode) startListening()
            return
        }
        isOpen = true
        isTypingMode = false
        voiceSessionId = UUID.randomUUID().toString()
        voiceMessages.clear()
        agentMemory.clear()
        typingRow.visibility = View.GONE
        etTypeInput.setText("")
        btnMute.setImageResource(if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up)
        tvStatus.text = "Listening…"
        tvTranscript.text = "Ask anything or tell me what to do on this page."

        initTtsIfNeeded()
        animateOpen()
        startListening()
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        isListening = false
        isTypingMode = false
        agentLoopJob?.cancel()
        streamTextJob?.cancel()
        hideKeyboard()
        stopListening()
        runCatching { tts?.stop() }
        waveBar.setMode(CometWaveBarView.Mode.IDLE)
        animateClose()
    }

    fun destroy() {
        isOpen = false
        agentLoopJob?.cancel()
        streamTextJob?.cancel()
        glowAnimator?.cancel()
        stopListening()
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    private fun initTtsIfNeeded() {
        if (tts != null) return
        tts = TextToSpeech(host) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onError(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == "cos_comet_reply_final" && isOpen && !isTypingMode &&
                            ChromePrefs.isAutoListenAfterSpeakEnabled(host)
                        ) {
                            host.runOnUiThread {
                                if (isOpen && !isTypingMode) startListening()
                            }
                        }
                    }
                })
                ttsReady = true
            }
        }
    }

    private fun animateOpen() {
        rootOverlay.visibility = View.VISIBLE
        rootOverlay.alpha = 1f

        // Slide existing bottom toolbar icons outward toward left & right edges
        val items = toolbarViewsToMorph().filter { it.visibility == View.VISIBLE }
        val mid = (items.size - 1) / 2f
        items.forEachIndexed { idx, v ->
            val dir = if (idx < mid) -1f else if (idx > mid) 1f else 0f
            val dist = UiAnimUtil.dp(host, 64).toFloat()
            v.animate().cancel()
            v.animate()
                .translationX(dir * dist)
                .scaleX(0.72f)
                .scaleY(0.72f)
                .alpha(0f)
                .setDuration(260L)
                .setInterpolator(smoothOut)
                .start()
        }

        // Bloom live equalizer pill up from center
        livePill.animate().cancel()
        livePill.alpha = 0f
        livePill.scaleX = 0.72f
        livePill.scaleY = 0.85f
        livePill.translationY = UiAnimUtil.dp(host, 18).toFloat()
        livePill.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(320L)
            .setInterpolator(OvershootInterpolator(1.05f))
            .start()

        // Rise floating translucent response card above panel
        responseCard.animate().cancel()
        responseCard.alpha = 0f
        responseCard.scaleX = 0.94f
        responseCard.scaleY = 0.94f
        responseCard.translationY = UiAnimUtil.dp(host, 24).toFloat()
        responseCard.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setStartDelay(55L)
            .setDuration(310L)
            .setInterpolator(smoothOut)
            .start()

        animateGlowTo(glowWarmTop, glowWarmBot)
        waveBar.setMode(CometWaveBarView.Mode.LISTENING)
    }

    private fun animateClose() {
        responseCard.animate().cancel()
        responseCard.animate()
            .alpha(0f)
            .scaleX(0.94f)
            .scaleY(0.94f)
            .translationY(UiAnimUtil.dp(host, 18).toFloat())
            .setDuration(190L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        livePill.animate().cancel()
        livePill.animate()
            .alpha(0f)
            .scaleX(0.75f)
            .scaleY(0.85f)
            .translationY(UiAnimUtil.dp(host, 14).toFloat())
            .setDuration(200L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                if (!isOpen) rootOverlay.visibility = View.GONE
            }
            .start()

        // Glide toolbar icons back smoothly from the sides
        toolbarViewsToMorph().forEach { v ->
            v.animate().cancel()
            v.animate()
                .translationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setStartDelay(40L)
                .setDuration(260L)
                .setInterpolator(smoothOut)
                .start()
        }
    }

    private fun toggleTypingMode(enable: Boolean) {
        isTypingMode = enable
        if (enable) {
            stopListening()
            tts?.stop()
            waveBar.setMode(CometWaveBarView.Mode.IDLE)
            animateGlowTo(glowIdleTop, glowIdleBot)
            tvStatus.text = "Type a command"
            typingRow.visibility = View.VISIBLE
            typingRow.alpha = 0f
            typingRow.animate().alpha(1f).setDuration(180L).start()
            etTypeInput.requestFocus()
            val imm = host.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(etTypeInput, InputMethodManager.SHOW_IMPLICIT)
        } else {
            hideKeyboard()
            typingRow.visibility = View.GONE
            startListening()
        }
    }

    private fun hideKeyboard() {
        val imm = host.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(etTypeInput.windowToken, 0)
    }

    private fun submitTypedQuery() {
        val text = etTypeInput.text?.toString()?.trim().orEmpty()
        if (text.isBlank()) return
        etTypeInput.setText("")
        hideKeyboard()
        streamTextJob?.cancel()
        tvTranscript.text = "“$text”"
        handleCommand(text)
    }

    private fun startListening() {
        if (!isOpen || isTypingMode) return
        streamTextJob?.cancel()
        tts?.stop()
        waveBar.setMode(CometWaveBarView.Mode.LISTENING)
        animateGlowTo(glowWarmTop, glowWarmBot)
        tvStatus.text = "Listening…"
        if (tvTranscript.text.isNullOrBlank()) {
            tvTranscript.text = "Go ahead, I'm listening."
        }

        if (!SpeechRecognizer.isRecognitionAvailable(host)) {
            tvStatus.text = "Tap card to type"
            tvTranscript.text = "Speech recognition isn't available on this device — tap here to type instead."
            waveBar.setMode(CometWaveBarView.Mode.IDLE)
            return
        }

        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(host).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    tvStatus.text = "Listening…"
                }

                override fun onBeginningOfSpeech() {
                    waveBar.setAudioLevel(0.7f)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val level = ((rmsdB + 2f) / 10f).coerceIn(0.2f, 1.0f)
                    waveBar.setAudioLevel(level)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                    if (isOpen && !isTypingMode) {
                        tvStatus.text = "Thinking…"
                        waveBar.setMode(CometWaveBarView.Mode.THINKING)
                        animateGlowTo(glowThinkTop, glowThinkBot)
                    }
                }

                override fun onError(error: Int) {
                    isListening = false
                    if (!isOpen || isTypingMode) return
                    waveBar.setMode(CometWaveBarView.Mode.IDLE)
                    animateGlowTo(glowIdleTop, glowIdleBot)
                    tvStatus.text = "Tap mic or card to type"
                    tvTranscript.text = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — tap mic to retry or tap here to type."
                        SpeechRecognizer.ERROR_AUDIO -> "Audio input issue — tap mic to retry."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                        else -> "Paused — tap mic to speak or tap here to type."
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!p.isNullOrBlank()) tvTranscript.text = "“$p”"
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    if (!isOpen) return
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (spoken.isBlank()) {
                        tvStatus.text = "Tap mic to try again"
                        waveBar.setMode(CometWaveBarView.Mode.IDLE)
                        return
                    }
                    tvTranscript.text = "“$spoken”"
                    handleCommand(spoken)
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
            tvStatus.text = "Tap card to type"
            Toast.makeText(host, "Could not start voice input", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopListening() {
        isListening = false
        runCatching { speechRecognizer?.stopListening() }
        runCatching { speechRecognizer?.cancel() }
    }

    private fun handleCommand(utterance: String) {
        agentLoopJob?.cancel()
        waveBar.setMode(CometWaveBarView.Mode.THINKING)
        animateGlowTo(glowThinkTop, glowThinkBot)
        tvStatus.text = "Working…"

        val fast = BrowserAgentHelper.tryLocalCommand(utterance)
        if (fast != null) {
            agentMemory.add("User asked: \"$utterance\" -> Executed ${fast.action}(${fast.value})")
            applyFinalReply(utterance, fast.action, fast.value, fast.extra, fast.reply, executeFirst = true)
            return
        }

        agentLoopJob = host.lifecycleScope.launch {
            agentMemory.add("User goal: \"$utterance\"")
            val maxSteps = 10
            var lastReply = "Done."
            var anyActionTaken = false

            for (step in 1..maxSteps) {
                if (!isOpen) return@launch
                tvStatus.text = if (step == 1) "Thinking…" else "Step $step…"
                val activeTab = host.getActiveTabForAgent()
                val wv = host.getActiveWebViewForAgent()
                val elements = extractElementsSuspend(wv)
                val system = BrowserAgentHelper.buildAgentSystemPrompt(
                    host = host,
                    activeTab = activeTab,
                    interactiveElements = elements,
                    agentMemory = agentMemory,
                    stepNumber = step
                )
                val prompt = if (step == 1) utterance else {
                    "Continue the user goal: \"$utterance\". Check the updated page and previous actions. Return done=true with action=\"finish\" once complete."
                }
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
                if (BrowserAgentHelper.isTerminalAction(dir.action) || dir.done) {
                    if (!BrowserAgentHelper.isTerminalAction(dir.action)) {
                        onExecuteAction(dir.action, dir.value, dir.extra)
                        agentMemory.add("Step $step: ${dir.action}(${dir.value}) [final]")
                    }
                    applyFinalReply(utterance, dir.action, dir.value, dir.extra, lastReply, executeFirst = false)
                    return@launch
                }

                anyActionTaken = true
                tvStatus.text = "${dir.action.replace('_', ' ')} · Step $step"
                streamWordsIntoTranscript(lastReply, fast = true)
                onExecuteAction(dir.action, dir.value, dir.extra)
                agentMemory.add("Step $step: ${dir.action}(${dir.value}${if (dir.extra.isNotBlank()) ", text=${dir.extra}" else ""}) -> $lastReply")
                delay(if (dir.action in listOf("open_url", "search", "reload", "go_back", "go_forward")) 2_100L else 950L)
            }

            applyFinalReply(utterance, "finish", "", "", lastReply, executeFirst = false)
        }
    }

    private suspend fun extractElementsSuspend(wv: android.webkit.WebView?): String {
        val def = CompletableDeferred<String>()
        BrowserAgentHelper.extractInteractiveElements(wv) {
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
        if (!isOpen) return
        val cleanReply = speakText.replace("**", "")
        waveBar.setMode(CometWaveBarView.Mode.SPEAKING)
        animateGlowTo(glowTealTop, glowTealBot)
        tvStatus.text = if (isMuted || !ttsReady) "Done · tap card to type" else "Speaking…"
        streamWordsIntoTranscript(cleanReply, fast = false)

        val isIncognitoTab = host.getActiveTabForAgent()?.isIncognito == true
        if (!isIncognitoTab && ChromePrefs.isSaveVoiceHistoryEnabled(host)) {
            voiceMessages.add(AiChatMessage(isUser = true, text = userText))
            voiceMessages.add(
                AiChatMessage(
                    isUser = false,
                    text = cleanReply,
                    modelBadge = if (!BrowserAgentHelper.isTerminalAction(action)) "Voice Agent" else "Comet Live"
                )
            )
            val title = "Live: " + (voiceMessages.firstOrNull { it.isUser }?.text?.take(38) ?: "Voice chat")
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

        if (!isMuted && ttsReady && !isTypingMode) {
            tts?.speak(cleanReply, TextToSpeech.QUEUE_FLUSH, null, "cos_comet_reply_final")
        } else if (isOpen && !isTypingMode && ChromePrefs.isAutoListenAfterSpeakEnabled(host)) {
            host.lifecycleScope.launch {
                delay(1_600L)
                if (isOpen && !isTypingMode && !isListening) startListening()
            }
        }
    }

    private fun streamWordsIntoTranscript(fullText: String, fast: Boolean) {
        streamTextJob?.cancel()
        val words = fullText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) {
            tvTranscript.text = fullText
            return
        }
        streamTextJob = host.lifecycleScope.launch {
            val sb = StringBuilder()
            val delayMs = if (fast) 18L else (if (words.size > 40) 28L else 42L)
            for (i in words.indices) {
                if (!isOpen) return@launch
                if (i > 0) sb.append(' ')
                sb.append(words[i])
                tvTranscript.text = sb.toString()
                delay(delayMs)
            }
        }
    }

    private fun animateGlowTo(targetTop: Int, targetBottom: Int) {
        glowAnimator?.cancel()
        val startTop = currentGlowTop
        val startBot = currentGlowBottom
        glowAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 520L
            interpolator = smoothOut
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                currentGlowTop = argb.evaluate(f, startTop, targetTop) as Int
                currentGlowBottom = argb.evaluate(f, startBot, targetBottom) as Int
                applyGlowDrawable(currentGlowTop, currentGlowBottom)
            }
            start()
        }
    }

    private fun applyGlowDrawable(topColor: Int, bottomColor: Int) {
        val gd = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topColor, bottomColor)
        ).apply {
            cornerRadius = UiAnimUtil.dp(host, 24).toFloat()
            setStroke(UiAnimUtil.dp(host, 1), Color.parseColor("#30FFFFFF"))
        }
        cardGlowBg.background = gd
    }
}
