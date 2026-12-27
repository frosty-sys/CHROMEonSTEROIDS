package com.frostysys.chrome.ui

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.KeyEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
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
 * 1:1 Comet-style inline Live Voice Agent controller:
 *  - Shows what the user is speaking live in a distinct indigo speech bubble (`userSpeechCard`)
 *    unless "Hide speech box while speaking" is turned ON in Settings (OFF by default).
 *  - Shows AI replies independently in the warm amber <-> deep cyan-teal glass card (`responseCard`),
 *    controlled ONLY by "Hide AI text display entirely".
 *  - Speaks AI replies immediately via TTS (queues pending reply if TTS engine is still initializing).
 */
class CometVoiceController(
    private val host: MainActivity,
    private val centerPill: View,
    private val waveBar: CometWaveBarView,
    private val btnStop: View,
    private val stopSquare: View,
    private val overlayStack: View,
    private val userSpeechCard: View,
    private val tvUserSpeech: TextView,
    private val responseCard: View,
    private val cardGlowBg: View,
    private val tvTranscript: TextView,
    private val btnMute: ImageButton,
    private val btnMic: ImageButton,
    private val typingRow: View,
    private val etTypeInput: EditText,
    private val btnTypeSend: View,
    private val bottomOffsetDp: () -> Int,
    private val onExecuteAction: (action: String, value: String, extra: String) -> Unit
) {

    var isOpen: Boolean = false
        private set

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    @Volatile
    private var pendingTtsText: String? = null
    private var isMuted = false
    private var isTypingMode = false
    private var isListening = false
    private var isCardShown = false
    private var isUserSpeechShown = false

    private var agentLoopJob: Job? = null
    private var streamTextJob: Job? = null
    private var autoHideCardJob: Job? = null
    private var pillWidthAnimator: ValueAnimator? = null
    private var colorAnimator: ValueAnimator? = null
    private val argb = ArgbEvaluator()
    private val smoothOut = PathInterpolatorCompat.create(0.22f, 1f, 0.36f, 1f)

    private var voiceSessionId: String = UUID.randomUUID().toString()
    private val voiceMessages = mutableListOf<AiChatMessage>()
    private val agentMemory = mutableListOf<String>()

    // Comet 1:1 Warm Peach/Amber (listening) <-> Deep Cyan/Teal (speaking) palette for AI reply card
    private val cardWarmTop = Color.parseColor("#CC6A4F22")
    private val cardWarmBot = Color.parseColor("#D91E1914")
    private val cardTealTop = Color.parseColor("#CC1D4652")
    private val cardTealBot = Color.parseColor("#D90F1A1E")

    private val pillWarmBg = Color.parseColor("#FF2D1E14")
    private val pillWarmStroke = Color.parseColor("#59E59866")
    private val stopWarmFill = Color.parseColor("#FFD99B72")

    private val pillTealBg = Color.parseColor("#FF14272D")
    private val pillTealStroke = Color.parseColor("#5956B4C8")
    private val stopTealFill = Color.parseColor("#FF5BC0DE")

    private var curCardTop = cardWarmTop
    private var curCardBot = cardWarmBot
    private var curPillBg = pillWarmBg
    private var curPillStroke = pillWarmStroke
    private var curStopFill = stopWarmFill

    init {
        // Distinct indigo/violet glass pill for the user's own speech transcript
        userSpeechCard.background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#E6312257"), Color.parseColor("#E61E2749"))
        ).apply {
            cornerRadius = UiAnimUtil.dp(host, 20).toFloat()
            setStroke(UiAnimUtil.dp(host, 1), Color.parseColor("#66A78BFA"))
        }

        applyThemeDrawables(curCardTop, curCardBot, curPillBg, curPillStroke, curStopFill)

        // Small square button stops and closes Live Voice Mode
        btnStop.setOnClickListener { close() }

        // Single tap on the voice pill activates voice listening (never opens keyboard)
        val activateVoice: () -> Unit = {
            if (isOpen) {
                if (isTypingMode) toggleTypingMode(false)
                agentLoopJob?.cancel()
                autoHideCardJob?.cancel()
                pendingTtsText = null
                tts?.stop()
                startListening()
            }
        }
        centerPill.setOnClickListener { activateVoice() }

        // Press & hold on the voice pill reveals the typing bar WITHOUT auto-opening keyboard
        centerPill.setOnLongClickListener {
            if (!isOpen) false
            else {
                showTypingRowWithoutKeyboard()
                true
            }
        }

        // Tapping the reply card reveals the typing bar without auto-opening the keyboard
        responseCard.setOnClickListener {
            if (!isTypingMode) showTypingRowWithoutKeyboard()
        }

        // Only open the soft keyboard when the user explicitly taps the text input field
        etTypeInput.setOnClickListener {
            etTypeInput.requestFocus()
            val imm = host.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(etTypeInput, InputMethodManager.SHOW_IMPLICIT)
        }

        btnMute.setOnClickListener {
            isMuted = !isMuted
            btnMute.setImageResource(if (isMuted) R.drawable.ic_headphones_off else R.drawable.ic_headphones)
            btnMute.alpha = if (isMuted) 0.55f else 1f
            if (isMuted) {
                pendingTtsText = null
                tts?.stop()
            }
        }

        btnMic.setOnClickListener {
            if (isTypingMode) toggleTypingMode(false)
            agentLoopJob?.cancel()
            autoHideCardJob?.cancel()
            pendingTtsText = null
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

        // Pre-warm TTS early so first voice reply talks back immediately with zero lag
        initTtsIfNeeded()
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
        autoHideCardJob?.cancel()
        typingRow.visibility = View.GONE
        tvTranscript.visibility = View.VISIBLE
        tvTranscript.text = ""
        tvUserSpeech.text = ""
        etTypeInput.setText("")
        btnMute.setImageResource(if (isMuted) R.drawable.ic_headphones_off else R.drawable.ic_headphones)

        isCardShown = false
        responseCard.visibility = View.GONE
        responseCard.alpha = 0f
        isUserSpeechShown = false
        userSpeechCard.visibility = View.GONE
        userSpeechCard.alpha = 0f

        initTtsIfNeeded()
        updateCardBottomMargin()
        animatePillWidth(open = true)
        animateColorsTo(warm = true)
        waveBar.setMode(CometWaveBarView.Mode.LISTENING)
        startListening()
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        isListening = false
        isTypingMode = false
        pendingTtsText = null
        agentLoopJob?.cancel()
        streamTextJob?.cancel()
        autoHideCardJob?.cancel()
        hideKeyboard()
        stopListening()
        runCatching { tts?.stop() }
        waveBar.setMode(CometWaveBarView.Mode.IDLE)
        hideUserSpeech()
        hideCard()
        animatePillWidth(open = false)
    }

    fun destroy() {
        isOpen = false
        pendingTtsText = null
        agentLoopJob?.cancel()
        streamTextJob?.cancel()
        autoHideCardJob?.cancel()
        pillWidthAnimator?.cancel()
        colorAnimator?.cancel()
        stopListening()
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
    }

    fun updateCardBottomMargin() {
        val lp = overlayStack.layoutParams as? FrameLayout.LayoutParams ?: return
        val desired = UiAnimUtil.dp(host, bottomOffsetDp())
        if (lp.bottomMargin != desired) {
            lp.bottomMargin = desired
            overlayStack.layoutParams = lp
        }
    }

    private fun initTtsIfNeeded() {
        if (tts != null) return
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
                        override fun onError(utteranceId: String?) {
                            if (utteranceId == "cos_comet_reply_final") {
                                onReplySpeechFinished()
                            }
                        }
                        override fun onDone(utteranceId: String?) {
                            if (utteranceId == "cos_comet_reply_final") {
                                onReplySpeechFinished()
                            }
                        }
                    })
                }
                ttsReady = true
                val queued = pendingTtsText
                pendingTtsText = null
                if (!queued.isNullOrBlank() && isOpen && !isMuted && !isTypingMode) {
                    host.runOnUiThread { speakReplyNow(queued) }
                }
            }
        }
    }

    private fun onReplySpeechFinished() {
        if (!isOpen || isTypingMode) return
        host.lifecycleScope.launch {
            delay(260L)
            if (!isOpen || isTypingMode) return@launch
            if (ChromePrefs.isAutoListenAfterSpeakEnabled(host)) {
                startListening()
            }
        }
    }

    private fun speakReplyNow(text: String) {
        if (isMuted || isTypingMode || text.isBlank()) {
            scheduleFallbackAutoListen()
            return
        }
        if (!ttsReady || tts == null) {
            pendingTtsText = text
            initTtsIfNeeded()
            return
        }
        val result = runCatching {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cos_comet_reply_final")
        }.getOrNull()
        if (result != TextToSpeech.SUCCESS) {
            scheduleFallbackAutoListen()
        }
    }

    private fun scheduleFallbackAutoListen() {
        if (isOpen && !isTypingMode && ChromePrefs.isAutoListenAfterSpeakEnabled(host)) {
            host.lifecycleScope.launch {
                delay(1_100L)
                if (isOpen && !isTypingMode && !isListening) startListening()
            }
        }
    }

    private fun animatePillWidth(open: Boolean) {
        pillWidthAnimator?.cancel()
        val parentWidth = (centerPill.parent as? View)?.width ?: host.resources.displayMetrics.widthPixels
        val screenDp = (parentWidth / host.resources.displayMetrics.density).toInt()
        val maxSafePillDp = (screenDp - 4 * 48 - 12).coerceIn(104, 144)
        val targetWidth = if (open) UiAnimUtil.dp(host, maxSafePillDp) else 0
        val startWidth = if (centerPill.visibility == View.VISIBLE) centerPill.layoutParams.width.coerceAtLeast(0) else 0

        if (open) {
            centerPill.visibility = View.VISIBLE
            centerPill.alpha = 0f
            centerPill.animate().alpha(1f).setDuration(220L).setInterpolator(smoothOut).start()
        } else {
            centerPill.animate().alpha(0f).setDuration(180L).setInterpolator(DecelerateInterpolator()).start()
        }

        pillWidthAnimator = ValueAnimator.ofInt(startWidth, targetWidth).apply {
            duration = if (open) 280L else 220L
            interpolator = smoothOut
            addUpdateListener { anim ->
                val lp = centerPill.layoutParams
                lp.width = anim.animatedValue as Int
                centerPill.layoutParams = lp
                if (!open && lp.width == 0) {
                    centerPill.visibility = View.GONE
                }
            }
            start()
        }
    }

    private fun showUserSpeech(text: String) {
        // Respect the "Hide speech box while speaking" toggle (OFF by default)
        if (ChromePrefs.isHideVoiceCardWhenSpeaking(host)) {
            hideUserSpeech()
            return
        }
        val clean = text.trim()
        if (clean.isEmpty()) return
        updateCardBottomMargin()
        tvUserSpeech.text = clean
        if (isUserSpeechShown && userSpeechCard.visibility == View.VISIBLE) return
        isUserSpeechShown = true
        userSpeechCard.visibility = View.VISIBLE
        userSpeechCard.animate().cancel()
        userSpeechCard.alpha = 0f
        userSpeechCard.translationY = UiAnimUtil.dp(host, 8).toFloat()
        userSpeechCard.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(160L)
            .setInterpolator(smoothOut)
            .start()
    }

    private fun hideUserSpeech() {
        if (!isUserSpeechShown && userSpeechCard.visibility != View.VISIBLE) return
        isUserSpeechShown = false
        userSpeechCard.animate().cancel()
        userSpeechCard.animate()
            .alpha(0f)
            .translationY(UiAnimUtil.dp(host, 6).toFloat())
            .setDuration(150L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                if (!isUserSpeechShown) userSpeechCard.visibility = View.GONE
            }
            .start()
    }

    private fun hideCard() {
        autoHideCardJob?.cancel()
        if (!isCardShown && responseCard.visibility != View.VISIBLE) return
        isCardShown = false
        responseCard.animate().cancel()
        responseCard.animate()
            .alpha(0f)
            .translationY(UiAnimUtil.dp(host, 10).toFloat())
            .setDuration(180L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                if (!isCardShown) responseCard.visibility = View.GONE
            }
            .start()
    }

    private fun showTypingRowWithoutKeyboard() {
        isTypingMode = true
        autoHideCardJob?.cancel()
        stopListening()
        pendingTtsText = null
        tts?.stop()
        hideKeyboard()
        hideUserSpeech()
        waveBar.setMode(CometWaveBarView.Mode.IDLE)
        animateColorsTo(warm = true)
        showCard(forceShow = true)
        tvTranscript.visibility = View.GONE
        typingRow.visibility = View.VISIBLE
        etTypeInput.clearFocus()
    }

    private fun toggleTypingMode(enable: Boolean) {
        isTypingMode = enable
        if (enable) {
            showTypingRowWithoutKeyboard()
        } else {
            hideKeyboard()
            typingRow.visibility = View.GONE
            tvTranscript.visibility = View.VISIBLE
            if (ChromePrefs.isHideVoiceTextEntirely(host)) {
                hideCard()
            }
            startListening()
        }
    }

    private fun showCard(forceShow: Boolean = false) {
        // ONLY "Hide AI text display entirely" controls the AI response card
        if (!forceShow && ChromePrefs.isHideVoiceTextEntirely(host)) return
        autoHideCardJob?.cancel()
        updateCardBottomMargin()
        if (isCardShown && responseCard.visibility == View.VISIBLE) return
        isCardShown = true
        responseCard.visibility = View.VISIBLE
        responseCard.animate().cancel()
        responseCard.alpha = 0f
        responseCard.translationY = UiAnimUtil.dp(host, 14).toFloat()
        responseCard.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(220L)
            .setInterpolator(smoothOut)
            .start()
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
        isTypingMode = false
        typingRow.visibility = View.GONE
        tvTranscript.visibility = View.VISIBLE
        streamTextJob?.cancel()
        showUserSpeech(text)
        handleCommand(text)
    }

    private fun startListening() {
        if (!isOpen || isTypingMode) return
        streamTextJob?.cancel()
        pendingTtsText = null
        tts?.stop()
        waveBar.setMode(CometWaveBarView.Mode.LISTENING)
        animateColorsTo(warm = true)

        if (!SpeechRecognizer.isRecognitionAvailable(host)) {
            showCard()
            tvTranscript.text = "Tap here to type a command"
            waveBar.setMode(CometWaveBarView.Mode.IDLE)
            return
        }

        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(host).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                }

                override fun onBeginningOfSpeech() {
                    waveBar.setAudioLevel(0.75f)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val level = ((rmsdB + 2f) / 10f).coerceIn(0.20f, 1.0f)
                    waveBar.setAudioLevel(level)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                    if (isOpen && !isTypingMode) {
                        waveBar.setMode(CometWaveBarView.Mode.THINKING)
                    }
                }

                override fun onError(error: Int) {
                    isListening = false
                    if (!isOpen || isTypingMode) return
                    waveBar.setMode(CometWaveBarView.Mode.IDLE)
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        showCard()
                        tvTranscript.text = "Microphone permission required"
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!isOpen || isTypingMode) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        showUserSpeech(partial)
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    if (!isOpen) return
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (spoken.isBlank()) {
                        waveBar.setMode(CometWaveBarView.Mode.IDLE)
                        return
                    }
                    showUserSpeech(spoken)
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
        animateColorsTo(warm = true)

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
                val activeTab = host.getActiveTabForAgent()
                val elements = extractElementsSuspend()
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
                if (lastReply.isNotBlank()) {
                    animateColorsTo(warm = false)
                    waveBar.setMode(CometWaveBarView.Mode.SPEAKING)
                    if (!ChromePrefs.isHideVoiceTextEntirely(host)) {
                        showCard()
                        streamWordsIntoTranscript(lastReply, fast = true)
                    } else {
                        hideCard()
                    }
                }
                onExecuteAction(dir.action, dir.value, dir.extra)
                agentMemory.add("Step $step: ${dir.action}(${dir.value}${if (dir.extra.isNotBlank()) ", text=${dir.extra}" else ""}) -> $lastReply")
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
        if (!isOpen) return
        val cleanReply = speakText.replace("**", "").trim()
        waveBar.setMode(CometWaveBarView.Mode.SPEAKING)
        animateColorsTo(warm = false)

        // Start talking back (TTS) RIGHT AWAY before UI streaming or disk writes!
        if (cleanReply.isNotBlank()) {
            speakReplyNow(cleanReply)
            if (ChromePrefs.isHideVoiceTextEntirely(host)) {
                hideCard()
            } else {
                tvTranscript.visibility = View.VISIBLE
                typingRow.visibility = View.GONE
                showCard()
                streamWordsIntoTranscript(cleanReply, fast = false)
            }
        } else {
            scheduleFallbackAutoListen()
        }

        if (executeFirst && !BrowserAgentHelper.isTerminalAction(action)) {
            onExecuteAction(action, value, extra)
        }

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
            val delayMs = if (fast) 18L else (if (words.size > 30) 26L else 38L)
            for (i in words.indices) {
                if (!isOpen) return@launch
                if (i > 0) sb.append(' ')
                sb.append(words[i])
                tvTranscript.text = sb.toString()
                delay(delayMs)
            }
        }
    }

    private fun animateColorsTo(warm: Boolean) {
        colorAnimator?.cancel()
        val sCT = curCardTop
        val sCB = curCardBot
        val sPB = curPillBg
        val sPS = curPillStroke
        val sSF = curStopFill

        val tCT = if (warm) cardWarmTop else cardTealTop
        val tCB = if (warm) cardWarmBot else cardTealBot
        val tPB = if (warm) pillWarmBg else pillTealBg
        val tPS = if (warm) pillWarmStroke else pillTealStroke
        val tSF = if (warm) stopWarmFill else stopTealFill

        colorAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 460L
            interpolator = smoothOut
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                curCardTop = argb.evaluate(f, sCT, tCT) as Int
                curCardBot = argb.evaluate(f, sCB, tCB) as Int
                curPillBg = argb.evaluate(f, sPB, tPB) as Int
                curPillStroke = argb.evaluate(f, sPS, tPS) as Int
                curStopFill = argb.evaluate(f, sSF, tSF) as Int
                applyThemeDrawables(curCardTop, curCardBot, curPillBg, curPillStroke, curStopFill)
            }
            start()
        }
    }

    private fun applyThemeDrawables(
        cardTop: Int,
        cardBot: Int,
        pillBg: Int,
        pillStroke: Int,
        stopFill: Int
    ) {
        cardGlowBg.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(cardTop, cardBot)
        ).apply {
            cornerRadius = UiAnimUtil.dp(host, 22).toFloat()
            setStroke(UiAnimUtil.dp(host, 1), Color.parseColor("#2EFFFFFF"))
        }

        centerPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = UiAnimUtil.dp(host, 18).toFloat()
            setColor(pillBg)
            setStroke(UiAnimUtil.dp(host, 1), pillStroke)
        }

        stopSquare.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = UiAnimUtil.dp(host, 4.5f.toInt()).toFloat()
            setColor(stopFill)
        }
    }
}
