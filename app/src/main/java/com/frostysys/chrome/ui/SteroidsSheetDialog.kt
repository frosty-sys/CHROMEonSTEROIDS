package com.frostysys.chrome.ui

import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.chrome.ai.SteroidsAiRouter
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.AiChatMessage
import com.frostysys.chrome.model.BrowserTab
import com.frostysys.chrome.util.FaviconLoader
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONTokener

/**
 * Chrome-exact bottom sheet for "Steroids on Chrome" AI assistant.
 * Features aurora dark sheet chrome, skeleton shimmer reveal, context-aware prompt rows,
 * removable attached tab chip, live DOM text extraction, and keyless multi-provider routing
 * (Kilo -> OVHcloud -> Pollinations -> AI Horde) plus optional Sandbase / Gemini / Custom OpenAI.
 */
class SteroidsSheetDialog(
    private val hostActivity: MainActivity,
    private val currentTab: BrowserTab?,
    private val activeWebView: WebView?,
    private val onRequestVoice: ((String) -> Unit) -> Unit
) : BottomSheetDialog(hostActivity, R.style.Theme_ChromeOnSteroids_BottomSheet) {

    private val messages = mutableListOf<AiChatMessage>()
    private val adapter = AiMessageAdapter()
    private var attachedTab: BrowserTab? = null
    private var isSending = false
    private var shimmerAnim: ObjectAnimator? = null

    private lateinit var tvProviderBadge: TextView
    private lateinit var shimmerView: View
    private lateinit var heroView: View
    private lateinit var rvMessages: RecyclerView
    private lateinit var attachedChip: LinearLayout
    private lateinit var ivAttachedFavicon: ImageView
    private lateinit var tvAttachedTitle: TextView
    private lateinit var etInput: EditText
    private lateinit var ivSend: ImageView
    private lateinit var pbSending: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.dialog_steroids_sheet)

        // Expand sheet to comfortable height
        findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)?.let { sheet ->
            val lp = sheet.layoutParams
            lp.height = (hostActivity.resources.displayMetrics.heightPixels * 0.78f).toInt()
            sheet.layoutParams = lp
            BottomSheetBehavior.from(sheet).apply {
                state = BottomSheetBehavior.STATE_EXPANDED
                skipCollapsed = true
            }
        }

        tvProviderBadge = findViewById(R.id.tvSheetProviderBadge)!!
        shimmerView = findViewById(R.id.steroidsShimmer)!!
        heroView = findViewById(R.id.steroidsHero)!!
        rvMessages = findViewById(R.id.rvAiMessages)!!
        attachedChip = findViewById(R.id.attachedTabChip)!!
        ivAttachedFavicon = findViewById(R.id.ivAttachedFavicon)!!
        tvAttachedTitle = findViewById(R.id.tvAttachedTitle)!!
        etInput = findViewById(R.id.etSteroidsInput)!!
        ivSend = findViewById(R.id.ivSendIcon)!!
        pbSending = findViewById(R.id.pbSteroidsSending)!!

        rvMessages.layoutManager = LinearLayoutManager(context).apply { stackFromEnd = true }
        rvMessages.adapter = adapter

        tvProviderBadge.text = SteroidsAiRouter.getActiveRoutingSummary(context)
        SteroidsAiRouter.preWarmProviderCatalogs(context)

        // Attach current webpage tab by default if preference enabled
        if (currentTab != null && !currentTab.isNewTab && ChromePrefs.isSteroidsShareTabDefault(context)) {
            attachedTab = currentTab
            renderAttachedChip()
        }

        // Load existing conversation
        messages.clear()
        messages.addAll(ChromeStore.loadAiChat(context))

        // Setup context-aware prompt suggestions (matching Video 1 Chrome Gemini sheet)
        val hasPage = currentTab != null && !currentTab.isNewTab
        val prompts = if (hasPage) {
            listOf(
                "Summarise this page",
                "Give me the key takeaways in bullet points",
                "Explain this page simply like I'm 12"
            )
        } else {
            listOf(
                "Write a quick Python script to organize files",
                "Give me 5 productivity tips for studying",
                "Explain how DNS works in plain English"
            )
        }
        bindPrompt(R.id.promptRow1, R.id.tvPrompt1, prompts[0])
        bindPrompt(R.id.promptRow2, R.id.tvPrompt2, prompts[1])
        bindPrompt(R.id.promptRow3, R.id.tvPrompt3, prompts[2])

        findViewById<ImageButton>(R.id.btnSheetClose)?.setOnClickListener { dismiss() }
        findViewById<ImageButton>(R.id.btnSheetMore)?.setOnClickListener { showSheetMenu() }
        findViewById<ImageButton>(R.id.btnSteroidsModels)?.setOnClickListener { showQuickModelPicker() }
        findViewById<ImageButton>(R.id.btnSteroidsMic)?.setOnClickListener {
            onRequestVoice { spoken ->
                etInput.setText(spoken)
                etInput.setSelection(spoken.length)
            }
        }
        findViewById<ImageView>(R.id.btnRemoveAttachedTab)?.setOnClickListener {
            attachedTab = null
            renderAttachedChip()
        }
        findViewById<FrameLayout>(R.id.btnSteroidsSend)?.setOnClickListener { sendCurrentInput() }
        etInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_SEND || (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                sendCurrentInput()
                true
            } else false
        }

        // Chrome-style brief shimmer skeleton reveal animation
        shimmerView.visibility = View.VISIBLE
        heroView.visibility = View.GONE
        rvMessages.visibility = View.GONE
        shimmerAnim = UiAnimUtil.startShimmerPulse(shimmerView)
        hostActivity.lifecycleScope.launch {
            delay(420L)
            shimmerAnim?.cancel()
            shimmerView.visibility = View.GONE
            refreshMessagesUi()
        }
    }

    override fun onStop() {
        shimmerAnim?.cancel()
        super.onStop()
    }

    private fun bindPrompt(rowId: Int, textId: Int, prompt: String) {
        findViewById<TextView>(textId)?.text = prompt
        findViewById<View>(rowId)?.setOnClickListener {
            etInput.setText(prompt)
            sendCurrentInput()
        }
    }

    private fun renderAttachedChip() {
        val tab = attachedTab
        if (tab == null || tab.isNewTab) {
            attachedChip.visibility = View.GONE
        } else {
            attachedChip.visibility = View.VISIBLE
            tvAttachedTitle.text = tab.title.ifBlank { FaviconLoader.displayHost(tab.url) }
            FaviconLoader.load(ivAttachedFavicon, tab.url, tab.title)
        }
    }

    private fun refreshMessagesUi() {
        if (messages.isEmpty()) {
            heroView.visibility = View.VISIBLE
            rvMessages.visibility = View.GONE
        } else {
            heroView.visibility = View.GONE
            rvMessages.visibility = View.VISIBLE
            adapter.submit(messages.toList())
            rvMessages.scrollToPosition(messages.size - 1)
        }
    }

    private fun sendCurrentInput() {
        if (isSending) return
        val prompt = etInput.text.toString().trim()
        if (prompt.isBlank()) return
        etInput.setText("")

        val tabForCtx = attachedTab
        messages.add(
            AiChatMessage(
                isUser = true,
                text = prompt,
                attachedTabTitle = tabForCtx?.title.orEmpty()
            )
        )
        ChromeStore.saveAiChat(context, messages)
        refreshMessagesUi()
        setSending(true)

        if (tabForCtx != null && activeWebView != null && !tabForCtx.isNewTab) {
            extractPageText(activeWebView) { pageText ->
                executeGeneration(prompt, tabForCtx, pageText)
            }
        } else {
            executeGeneration(prompt, null, "")
        }
    }

    private fun extractPageText(wv: WebView, cb: (String) -> Unit) {
        val js = "(function(){try{var t=(document.body&&document.body.innerText)||'';return t.replace(/\\s+/g,' ').slice(0,5500);}catch(e){return '';}})();"
        runCatching {
            wv.evaluateJavascript(js) { raw ->
                val text = runCatching {
                    if (raw == null || raw == "null") ""
                    else JSONTokener(raw).nextValue()?.toString().orEmpty()
                }.getOrDefault("")
                cb(text)
            }
        }.onFailure { cb("") }
    }

    private fun executeGeneration(userPrompt: String, tab: BrowserTab?, pageText: String) {
        val systemPrompt = buildString {
            append("You are Steroids on Chrome, a sharp, concise, helpful browser AI assistant built into Chrome on Steroids. ")
            append("Respond clearly in plain text (short paragraphs or bullet points).")
            if (tab != null && pageText.isNotBlank()) {
                append("\n\nAttached tab context:\nTitle: ${tab.title}\nURL: ${tab.url}\nPage text excerpt:\n$pageText")
            }
        }
        val historyContext = messages.takeLast(6).dropLast(1).joinToString("\n") {
            if (it.isUser) "User: ${it.text}" else "Assistant: ${it.text.take(400)}"
        }
        val finalPrompt = if (historyContext.isNotBlank()) "$historyContext\n\nUser: $userPrompt" else userPrompt

        hostActivity.lifecycleScope.launch {
            val res = SteroidsAiRouter.generate(context, systemPrompt, finalPrompt)
            setSending(false)
            res.onSuccess { outcome ->
                val badge = "${outcome.provider} · ${outcome.modelName} · ${outcome.latencyMs / 1000.0}s"
                messages.add(AiChatMessage(isUser = false, text = outcome.text, modelBadge = badge))
            }.onFailure { err ->
                messages.add(
                    AiChatMessage(
                        isUser = false,
                        text = err.message ?: "No AI provider responded. Check your connection or open Settings → Steroids in Chrome.",
                        modelBadge = "Error",
                        isError = true
                    )
                )
            }
            ChromeStore.saveAiChat(context, messages)
            refreshMessagesUi()
            tvProviderBadge.text = SteroidsAiRouter.getActiveRoutingSummary(context)
        }
    }

    private fun setSending(sending: Boolean) {
        isSending = sending
        ivSend.visibility = if (sending) View.GONE else View.VISIBLE
        pbSending.visibility = if (sending) View.VISIBLE else View.GONE
    }

    private fun showSheetMenu() {
        val options = arrayOf(
            "New chat (clear history)",
            "Choose AI provider / model",
            if (attachedTab != null) "Detach current page" else "Attach current page",
            "Steroids in Chrome settings"
        )
        AlertDialog.Builder(context)
            .setTitle("Steroids on Chrome")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        messages.clear()
                        ChromeStore.clearAiChat(context)
                        refreshMessagesUi()
                    }
                    1 -> showQuickModelPicker()
                    2 -> {
                        attachedTab = if (attachedTab != null) null else currentTab?.takeIf { !it.isNewTab }
                        renderAttachedChip()
                    }
                    3 -> {
                        dismiss()
                        val i = Intent(hostActivity, SettingsActivity::class.java)
                            .putExtra(SettingsActivity.EXTRA_SCREEN, SettingsActivity.SCREEN_STEROIDS)
                        UiAnimUtil.startSlideActivity(hostActivity, i)
                    }
                }
            }
            .show()
    }

    private fun showQuickModelPicker() {
        val labels = mutableListOf("Auto-Route (best available)")
        val ids = mutableListOf("")
        if (SteroidsAiRouter.isGeminiEnabled(context)) {
            SteroidsAiRouter.getGeminiModels(context).take(4).forEach {
                labels.add("Gemini · ${it.displayName}")
                ids.add(it.id)
            }
        }
        if (SteroidsAiRouter.getSandbaseKey(context).isNotBlank()) {
            SteroidsAiRouter.getSandbaseModels(context).take(4).forEach {
                labels.add("Sandbase · ${it.displayName}")
                ids.add(it.id)
            }
        }
        if (SteroidsAiRouter.isCustomConfigured(context)) {
            SteroidsAiRouter.getCustomModels(context).take(4).forEach {
                labels.add("Custom · ${it.displayName}")
                ids.add(it.id)
            }
        }
        SteroidsAiRouter.FREE_CATALOG.forEach {
            labels.add("${SteroidsAiRouter.prettyProvider(it.provider)} · ${it.displayName}")
            ids.add(it.id)
        }
        val current = SteroidsAiRouter.getSingleModelOverride(context)
        val checked = ids.indexOf(current).coerceAtLeast(0)
        AlertDialog.Builder(context)
            .setTitle("AI Routing Model")
            .setSingleChoiceItems(labels.toTypedArray(), checked) { d, which ->
                SteroidsAiRouter.setSingleModelOverride(context, ids[which])
                tvProviderBadge.text = SteroidsAiRouter.getActiveRoutingSummary(context)
                Toast.makeText(context, "Active: ${labels[which]}", Toast.LENGTH_SHORT).show()
                d.dismiss()
            }
            .setNeutralButton("Settings") { _, _ ->
                dismiss()
                val i = Intent(hostActivity, SettingsActivity::class.java)
                    .putExtra(SettingsActivity.EXTRA_SCREEN, SettingsActivity.SCREEN_STEROIDS)
                UiAnimUtil.startSlideActivity(hostActivity, i)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
