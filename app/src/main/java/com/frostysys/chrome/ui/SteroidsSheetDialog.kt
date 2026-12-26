package com.frostysys.chrome.ui

import android.animation.ObjectAnimator
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.chrome.ai.BrowserAgentHelper
import com.frostysys.chrome.ai.SteroidsAiRouter
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.AiChatMessage
import com.frostysys.chrome.model.AiChatSession
import com.frostysys.chrome.model.BrowserTab
import com.frostysys.chrome.util.FaviconLoader
import com.frostysys.chrome.util.LogoHelper
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Chrome-exact bottom sheet for "Steroids on Chrome" AI assistant.
 * v0.03 upgrades:
 * - Modern rounded dark dropdown menu & model selector (no legacy AlertDialog boxes)
 * - Full AI Chat History view matching the aurora-dark AI design
 * - Mic button launches the compact VoiceAgentDialog (same AI agent)
 * - Full agentic browser command execution directly inside normal text chat
 * - Plain transparent SVG/vector logo (zero square background)
 */
class SteroidsSheetDialog(
    private val hostActivity: MainActivity,
    private val currentTab: BrowserTab?,
    private val activeWebView: WebView?,
    private val onExecuteAgentAction: (action: String, value: String, extra: String) -> Unit,
    private val onOpenVoiceAgent: () -> Unit
) : BottomSheetDialog(hostActivity, R.style.Theme_ChromeOnSteroids_BottomSheet) {

    private var sessionId: String = UUID.randomUUID().toString()
    private val isLockedIncognito: Boolean = currentTab?.isIncognito == true
    private var isIncognitoChat: Boolean = isLockedIncognito
    private val messages = mutableListOf<AiChatMessage>()
    private val agentMemory = mutableListOf<String>()
    private val adapter = AiMessageAdapter()
    private var attachedTab: BrowserTab? = null
    private var isSending = false
    private var shimmerAnim: ObjectAnimator? = null
    private var activePopup: PopupWindow? = null
    private var btnIncognito: ImageButton? = null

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

        findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)?.let { sheet ->
            val lp = sheet.layoutParams
            lp.height = (hostActivity.resources.displayMetrics.heightPixels * 0.78f).toInt()
            sheet.layoutParams = lp
            BottomSheetBehavior.from(sheet).apply {
                state = BottomSheetBehavior.STATE_EXPANDED
                skipCollapsed = true
            }
        }

        findViewById<ImageView>(R.id.ivSteroidsHeroLogo)?.let { LogoHelper.applySelectedLogo(context, it) }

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

        updateHeaderBadge()
        SteroidsAiRouter.preWarmProviderCatalogs(context)

        if (currentTab != null && !currentTab.isNewTab && ChromePrefs.isSteroidsShareTabDefault(context)) {
            attachedTab = currentTab
            renderAttachedChip()
        }

        // Load active conversation (never load normal history when locked to Incognito)
        messages.clear()
        if (!isIncognitoChat) {
            messages.addAll(ChromeStore.loadAiChat(context))
        }

        val hasPage = currentTab != null && !currentTab.isNewTab
        val prompts = if (hasPage) {
            listOf(
                "Summarise this page",
                "Give me the key takeaways in bullet points",
                "Explain this page simply like I'm 12"
            )
        } else {
            listOf(
                "Open YouTube",
                "Give me 5 productivity tips for studying",
                "Explain how DNS works in plain English"
            )
        }
        bindPrompt(R.id.promptRow1, R.id.tvPrompt1, prompts[0])
        bindPrompt(R.id.promptRow2, R.id.tvPrompt2, prompts[1])
        bindPrompt(R.id.promptRow3, R.id.tvPrompt3, prompts[2])

        btnIncognito = findViewById(R.id.btnSheetIncognito)
        updateIncognitoIcon()
        btnIncognito?.setOnClickListener {
            if (isLockedIncognito) {
                Toast.makeText(context, "AI is locked to Incognito inside Incognito tabs", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            isIncognitoChat = !isIncognitoChat
            sessionId = UUID.randomUUID().toString()
            messages.clear()
            if (!isIncognitoChat) {
                messages.addAll(ChromeStore.loadAiChat(context))
            }
            updateIncognitoIcon()
            updateHeaderBadge()
            refreshMessagesUi()
            Toast.makeText(
                context,
                if (isIncognitoChat) "Incognito AI chat — not saved to history" else "Returned to normal AI chat",
                Toast.LENGTH_SHORT
            ).show()
        }
        val btnMore = findViewById<ImageButton>(R.id.btnSheetMore)!!
        btnMore.setOnClickListener { showModernSheetMenu(btnMore) }
        findViewById<ImageButton>(R.id.btnSteroidsModels)?.setOnClickListener { showModernModelPicker() }
        // Clicking the microphone in normal AI chat opens the compact Voice Agent!
        findViewById<ImageButton>(R.id.btnSteroidsMic)?.setOnClickListener {
            dismiss()
            onOpenVoiceAgent()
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

        shimmerView.visibility = View.VISIBLE
        heroView.visibility = View.GONE
        rvMessages.visibility = View.GONE
        shimmerAnim = UiAnimUtil.startShimmerPulse(shimmerView)
        hostActivity.lifecycleScope.launch {
            delay(300L)
            shimmerAnim?.cancel()
            shimmerView.visibility = View.GONE
            refreshMessagesUi()
        }
    }

    override fun onStop() {
        activePopup?.dismiss()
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

    private fun updateIncognitoIcon() {
        btnIncognito?.imageTintList = android.content.res.ColorStateList.valueOf(
            if (isIncognitoChat) Color.parseColor("#C084FC") else Color.parseColor("#9AA0A6")
        )
    }

    private fun updateHeaderBadge() {
        val route = SteroidsAiRouter.getActiveRoutingSummary(context)
        tvProviderBadge.text = when {
            isLockedIncognito -> "Incognito (Locked) · $route"
            isIncognitoChat -> "Incognito · $route"
            else -> route
        }
    }

    private fun persistCurrentSession() {
        if (isIncognitoChat) return
        ChromeStore.saveAiChat(context, messages)
        if (messages.isNotEmpty()) {
            val firstUser = messages.firstOrNull { it.isUser }?.text.orEmpty()
            val title = firstUser.take(44).ifBlank { "Conversation" }
            ChromeStore.upsertAiSession(
                context,
                AiChatSession(
                    id = sessionId,
                    title = title,
                    messages = messages.toList(),
                    updatedAtMs = System.currentTimeMillis()
                )
            )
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
        persistCurrentSession()
        refreshMessagesUi()

        // Fast-path deterministic agentic browser commands (e.g. "open google.com", "search cats", "new tab")
        val fastCmd = BrowserAgentHelper.tryLocalCommand(prompt)
        if (fastCmd != null) {
            messages.add(AiChatMessage(isUser = false, text = fastCmd.reply, modelBadge = "Agent"))
            persistCurrentSession()
            refreshMessagesUi()
            onExecuteAgentAction(fastCmd.action, fastCmd.value, fastCmd.extra)
            if (fastCmd.action in listOf("open_url", "search", "new_tab", "new_incognito_tab", "view_source", "open_history", "open_bookmarks", "open_downloads", "open_settings")) {
                dismiss()
            }
            return
        }

        setSending(true)
        if (tabForCtx != null && activeWebView != null && !tabForCtx.isNewTab) {
            extractPageText(activeWebView) { pageText ->
                BrowserAgentHelper.extractInteractiveElements(activeWebView) { elements ->
                    executeGeneration(prompt, tabForCtx, pageText, elements)
                }
            }
        } else {
            executeGeneration(prompt, null, "", "")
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

    private fun executeGeneration(userPrompt: String, tab: BrowserTab?, pageText: String, interactiveElements: String) {
        val historyContext = messages.takeLast(6).dropLast(1).joinToString("\n") {
            if (it.isUser) "User: ${it.text}" else "Assistant: ${it.text.take(400)}"
        }
        agentMemory.add("User asked: \"$userPrompt\"")

        hostActivity.lifecycleScope.launch {
            val maxSteps = 8
            var currentElements = interactiveElements
            var currentTabCtx = tab
            for (step in 1..maxSteps) {
                val systemPrompt = BrowserAgentHelper.buildAgentSystemPrompt(
                    host = hostActivity,
                    activeTab = currentTabCtx,
                    extraContext = if (step == 1) pageText else "",
                    interactiveElements = currentElements,
                    agentMemory = agentMemory,
                    stepNumber = step
                )
                val promptToSend = if (step == 1) {
                    if (historyContext.isNotBlank()) "$historyContext\n\nUser: $userPrompt" else userPrompt
                } else {
                    "Continue completing: \"$userPrompt\". Review Previous Actions and updated Interactive Elements. Emit done=true with action=\"finish\" when finished."
                }
                val res = SteroidsAiRouter.generate(context, systemPrompt, promptToSend)
                if (res.isFailure) {
                    val err = res.exceptionOrNull()
                    messages.add(
                        AiChatMessage(
                            isUser = false,
                            text = err?.message ?: "No AI provider responded. Check Settings → Steroids in Chrome.",
                            modelBadge = "Error",
                            isError = true
                        )
                    )
                    break
                }
                val outcome = res.getOrThrow()
                val directive = BrowserAgentHelper.parseDirective(outcome.text)
                val terminal = BrowserAgentHelper.isTerminalAction(directive.action) || directive.done
                val badge = if (!BrowserAgentHelper.isTerminalAction(directive.action)) {
                    "Agent Step $step · ${outcome.provider} · ${outcome.latencyMs / 1000.0}s"
                } else {
                    "${outcome.provider} · ${outcome.modelName} · ${outcome.latencyMs / 1000.0}s"
                }
                messages.add(AiChatMessage(isUser = false, text = directive.reply, modelBadge = badge))
                persistCurrentSession()
                refreshMessagesUi()
                updateHeaderBadge()

                if (!BrowserAgentHelper.isTerminalAction(directive.action)) {
                    onExecuteAgentAction(directive.action, directive.value, directive.extra)
                    agentMemory.add("Step $step: ${directive.action}(${directive.value}${if (directive.extra.isNotBlank()) ", text=${directive.extra}" else ""})")
                }
                if (terminal) break

                delay(if (directive.action in listOf("open_url", "search", "reload", "go_back", "go_forward")) 2_100L else 950L)
                currentTabCtx = hostActivity.getActiveTabForAgent()
                val liveWv = hostActivity.getActiveWebViewForAgent()
                currentElements = extractElementsSuspend(liveWv)
            }
            setSending(false)
            persistCurrentSession()
            refreshMessagesUi()
            updateHeaderBadge()
        }
    }

    private suspend fun extractElementsSuspend(wv: WebView?): String {
        val def = kotlinx.coroutines.CompletableDeferred<String>()
        BrowserAgentHelper.extractInteractiveElements(wv) {
            if (!def.isCompleted) def.complete(it)
        }
        return def.await()
    }

    private fun setSending(sending: Boolean) {
        isSending = sending
        ivSend.visibility = if (sending) View.GONE else View.VISIBLE
        pbSending.visibility = if (sending) View.VISIBLE else View.GONE
    }

    // Modern rounded dark dropdown menu (replaces ugly flat AlertDialog)
    private fun showModernSheetMenu(anchor: View) {
        activePopup?.dismiss()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_modern_dropdown)
            val padV = UiAnimUtil.dp(context, 8)
            setPadding(0, padV, 0, padV)
            elevation = 20f
        }

        val popup = PopupWindow(
            container,
            UiAnimUtil.dp(context, 250),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            animationStyle = R.style.ChromePopupMenuAnimation
        }
        activePopup = popup

        fun addMenuRow(iconRes: Int, label: String, onClick: () -> Unit) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val h = UiAnimUtil.dp(context, 16)
                val v = UiAnimUtil.dp(context, 12)
                setPadding(h, v, h, v)
                minimumHeight = UiAnimUtil.dp(context, 48)
                val tv = android.util.TypedValue()
                context.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
                setBackgroundResource(tv.resourceId)
                isClickable = true
                isFocusable = true
                setOnClickListener { popup.dismiss(); onClick() }
            }
            val iv = ImageView(context).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#CBD5E1"))
            }
            val txt = TextView(context).apply {
                text = label
                textSize = 14.5f
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = UiAnimUtil.dp(context, 14)
                }
            }
            row.addView(iv, LinearLayout.LayoutParams(UiAnimUtil.dp(context, 20), UiAnimUtil.dp(context, 20)))
            row.addView(txt)
            container.addView(row)
        }

        fun addDivider() {
            container.addView(View(context).apply {
                setBackgroundColor(Color.parseColor("#1FFFFFFF"))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiAnimUtil.dp(context, 1)).apply {
                    topMargin = UiAnimUtil.dp(context, 4)
                    bottomMargin = UiAnimUtil.dp(context, 4)
                    marginStart = UiAnimUtil.dp(context, 16)
                    marginEnd = UiAnimUtil.dp(context, 16)
                }
            })
        }

        addMenuRow(R.drawable.ic_add, "New chat") {
            persistCurrentSession()
            sessionId = UUID.randomUUID().toString()
            messages.clear()
            ChromeStore.clearAiChat(context)
            refreshMessagesUi()
        }
        addMenuRow(R.drawable.ic_history, "Chat history") {
            showAiHistorySheet()
        }
        addDivider()
        addMenuRow(R.drawable.ic_steroids, "Choose AI provider / model") {
            showModernModelPicker()
        }
        addMenuRow(R.drawable.ic_globe, if (attachedTab != null) "Detach current page" else "Attach current page") {
            attachedTab = if (attachedTab != null) null else currentTab?.takeIf { !it.isNewTab }
            renderAttachedChip()
        }
        addDivider()
        addMenuRow(R.drawable.ic_settings, "Steroids in Chrome settings") {
            dismiss()
            val i = Intent(hostActivity, SettingsActivity::class.java)
                .putExtra(SettingsActivity.EXTRA_SCREEN, SettingsActivity.SCREEN_STEROIDS)
            UiAnimUtil.startSlideActivity(hostActivity, i)
        }

        popup.showAsDropDown(anchor, -UiAnimUtil.dp(context, 200), UiAnimUtil.dp(context, 4))
    }

    // Matching AI History sheet styled identically to the Steroids aurora-dark UI
    private fun showAiHistorySheet() {
        persistCurrentSession()
        val sheet = BottomSheetDialog(hostActivity, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_steroids_sheet)
            val hp = UiAnimUtil.dp(context, 20)
            setPadding(hp, UiAnimUtil.dp(context, 14), hp, UiAnimUtil.dp(context, 22))
        }

        // Drag handle
        root.addView(View(context).apply {
            setBackgroundResource(R.drawable.bg_pill_white)
            alpha = 0.32f
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(context, 38), UiAnimUtil.dp(context, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = UiAnimUtil.dp(context, 14)
            }
        })

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = "Chat history"
            textSize = 20f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())

        fun populateHistory() {
            listContainer.removeAllViews()
            val sessions = ChromeStore.loadAiSessions(context)
            if (sessions.isEmpty()) {
                listContainer.addView(TextView(context).apply {
                    text = "No saved AI conversations yet.\nStart chatting with Steroids on Chrome!"
                    textSize = 14f
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(0, UiAnimUtil.dp(context, 32), 0, UiAnimUtil.dp(context, 32))
                })
                return
            }
            sessions.forEach { s ->
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_cosmic_card)
                    val cp = UiAnimUtil.dp(context, 14)
                    setPadding(cp, cp, UiAnimUtil.dp(context, 6), cp)
                    isClickable = true
                    isFocusable = true
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiAnimUtil.dp(context, 8) }
                    setOnClickListener {
                        sessionId = s.id
                        messages.clear()
                        messages.addAll(s.messages)
                        ChromeStore.saveAiChat(context, messages)
                        refreshMessagesUi()
                        sheet.dismiss()
                    }
                }
                val textCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                textCol.addView(TextView(context).apply {
                    text = s.title
                    textSize = 15f
                    paint.isFakeBoldText = true
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(Color.WHITE)
                })
                val lastReply = s.messages.lastOrNull()?.text.orEmpty().replace("**", "").take(70)
                textCol.addView(TextView(context).apply {
                    text = "${fmt.format(Date(s.updatedAtMs))} · ${s.messages.size} msgs" + if (lastReply.isNotBlank()) " — $lastReply" else ""
                    textSize = 12f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(0, UiAnimUtil.dp(context, 3), 0, 0)
                })
                val btnDel = ImageButton(context).apply {
                    setImageResource(R.drawable.ic_delete)
                    background = null
                    imageTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#94A3B8"))
                    contentDescription = "Delete conversation"
                    setOnClickListener {
                        ChromeStore.deleteAiSession(context, s.id)
                        populateHistory()
                    }
                }
                card.addView(textCol)
                card.addView(btnDel, LinearLayout.LayoutParams(UiAnimUtil.dp(context, 48), UiAnimUtil.dp(context, 48)))
                listContainer.addView(card)
            }
        }

        val btnClearAll = TextView(context).apply {
            text = "Clear all"
            textSize = 13f
            setTextColor(Color.parseColor("#F28B82"))
            val hp = UiAnimUtil.dp(context, 12)
            setPadding(hp, hp, hp, hp)
            minimumHeight = UiAnimUtil.dp(context, 48)
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setOnClickListener {
                ChromeStore.clearAiSessions(context)
                populateHistory()
            }
        }
        header.addView(btnClearAll)
        root.addView(header)

        val scroll = ScrollView(context).apply {
            addView(listContainer)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (hostActivity.resources.displayMetrics.heightPixels * 0.48f).toInt()
            ).apply { topMargin = UiAnimUtil.dp(context, 12) }
        }
        root.addView(scroll)
        populateHistory()
        sheet.setContentView(root)
        UiAnimUtil.configureExpandableBottomSheet(sheet, scroll)
        sheet.show()
    }

    // Modern bottom-sheet AI provider/model selector
    private fun showModernModelPicker() {
        val items = mutableListOf<Triple<String, String, String>>()
        items.add(Triple("", "Auto-Route (Best Available)", "Automatic failover across active free providers"))
        if (SteroidsAiRouter.isGeminiEnabled(context)) {
            SteroidsAiRouter.getGeminiModels(context).take(4).forEach {
                items.add(Triple(it.id, it.displayName, "Google Gemini"))
            }
        }
        if (SteroidsAiRouter.getSandbaseKey(context).isNotBlank()) {
            SteroidsAiRouter.getSandbaseModels(context).take(4).forEach {
                items.add(Triple(it.id, it.displayName, "Sandbase"))
            }
        }
        if (SteroidsAiRouter.isCustomConfigured(context)) {
            SteroidsAiRouter.getCustomModels(context).take(4).forEach {
                items.add(Triple(it.id, it.displayName, "Custom OpenAI"))
            }
        }
        SteroidsAiRouter.getStraModels(context).forEach {
            items.add(Triple(it.id, it.displayName, "Local AI API (.stra)"))
        }
        SteroidsAiRouter.FREE_CATALOG.forEach {
            items.add(Triple(it.id, it.displayName, SteroidsAiRouter.prettyProvider(it.provider)))
        }
        val current = SteroidsAiRouter.getSingleModelOverride(context)

        val sheet = BottomSheetDialog(hostActivity, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_steroids_sheet)
            val hp = UiAnimUtil.dp(context, 20)
            setPadding(hp, UiAnimUtil.dp(context, 14), hp, UiAnimUtil.dp(context, 22))
        }
        root.addView(View(context).apply {
            setBackgroundResource(R.drawable.bg_pill_white)
            alpha = 0.32f
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(context, 38), UiAnimUtil.dp(context, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = UiAnimUtil.dp(context, 14)
            }
        })
        root.addView(TextView(context).apply {
            text = "Choose AI model"
            textSize = 19f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, UiAnimUtil.dp(context, 12))
        })

        val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        items.forEach { (id, title, sub) ->
            val selected = id == current
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(if (selected) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
                val cp = UiAnimUtil.dp(context, 14)
                setPadding(cp, cp, cp, cp)
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiAnimUtil.dp(context, 8) }
                setOnClickListener {
                    SteroidsAiRouter.setSingleModelOverride(context, id)
                    tvProviderBadge.text = SteroidsAiRouter.getActiveRoutingSummary(context)
                    Toast.makeText(context, "Active: $title", Toast.LENGTH_SHORT).show()
                    sheet.dismiss()
                }
            }
            val tc = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            tc.addView(TextView(context).apply {
                text = title
                textSize = 14.5f
                paint.isFakeBoldText = true
                setTextColor(Color.WHITE)
            })
            tc.addView(TextView(context).apply {
                text = sub
                textSize = 12f
                setTextColor(Color.parseColor("#94A3B8"))
            })
            card.addView(tc)
            if (selected) {
                card.addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_check_circle)
                    imageTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#22D3EE"))
                    layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(context, 20), UiAnimUtil.dp(context, 20))
                })
            }
            listCol.addView(card)
        }
        val scroll = ScrollView(context).apply {
            addView(listCol)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (hostActivity.resources.displayMetrics.heightPixels * 0.5f).toInt()
            )
        }
        root.addView(scroll)
        sheet.setContentView(root)
        UiAnimUtil.configureExpandableBottomSheet(sheet, scroll)
        sheet.show()
    }
}
