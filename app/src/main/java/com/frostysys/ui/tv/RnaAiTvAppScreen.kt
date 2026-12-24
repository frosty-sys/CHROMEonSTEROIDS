package com.frostysys.ui.tv

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.frostysys.R
import com.frostysys.ui.theme.BodyFontFamily
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

const val RNAAI_PACKAGE_NAME = "com.rna.ai"
const val RNAAI_UNIQUE_KEY = "rna_builtin_rnaai"
const val KEY_RNAAI_ENABLED_IN_CONTROL_PANEL = "rna_ai_app_enabled_in_control_panel"

private const val PREF_KEY_RNAAI_SESSIONS = "rna_ai_saved_chat_sessions_v1"
private const val PREF_KEY_RNAAI_SETTINGS = "rna_ai_custom_settings_v1"

// Control Panel / AI Manage surface tokens — crisp neutral charcoal with white focus pills
private val AiCanvas = Color(0xFF10131C)
private val AiRail = Color(0xFF1A1C28)
private val AiSurface = Color(0xFF141620)
private val AiSurfaceElevated = Color(0xFF1C2030)
private val AiBorder = Color(0x28FFFFFF)
private val AiBorderSubtle = Color(0x1FFFFFFF)
private val AiInkPrimary = Color.White
private val AiInkSecondary = Color(0xFF9E9FAF)
private val AiInkMuted = Color(0xFF6B7280)

data class RnaAiChatMessage(
    val id: String,
    val role: String, // "user" or "ai"
    val text: String,
    val actionSummary: String? = null,
    val modelUsedBadge: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class RnaAiChatSession(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val messages: List<RnaAiChatMessage>,
    val lastModelUsed: String? = null
)

data class RnaAiColorPreset(
    val id: String,
    val name: String,
    val primaryHex: String,
    val secondaryHex: String
)

val RNAAI_COLOR_PRESETS = listOf(
    RnaAiColorPreset("electric_blue", "Sky Cyan", "#38BDF8", "#2563EB"),
    RnaAiColorPreset("cyan_neon", "Periwinkle", "#BAC3FF", "#4F46E5"),
    RnaAiColorPreset("emerald_matrix", "Emerald", "#34D399", "#059669"),
    RnaAiColorPreset("violet_galaxy", "Violet", "#C084FC", "#7C3AED"),
    RnaAiColorPreset("crimson_nova", "Rose", "#FB7185", "#E11D48"),
    RnaAiColorPreset("amber_solar", "Amber", "#FBBF24", "#D97706"),
    RnaAiColorPreset("arctic_white", "Arctic", "#F8FAFC", "#94A3B8")
)

const val YT_BEHAVIOR_YOUTUBE_APP = "YOUTUBE_APP"
const val YT_BEHAVIOR_ASK_DIALOG = "ASK_DIALOG"
const val YT_BEHAVIOR_BROWSER_ONLY = "BROWSER_ONLY"

data class RnaAiCustomizationSettings(
    val chatbotTone: String = "Helpful & Concise",
    val chatbotCustomInstructions: String = "",
    val agentCustomInstructions: String = "",
    val agentSpeedMode: String = "Balanced", // "Fast", "Balanced", "Careful"
    val agentAutoScreenshot: Boolean = true,
    val appThemeColorHex: String = "#F8FAFC",
    val agentGlowColorHex: String = "#38BDF8",
    val agentSecondaryGlowHex: String = "#2563EB",
    val youtubeLinkBehavior: String = YT_BEHAVIOR_YOUTUBE_APP
)

internal fun isYouTubeUrl(rawUrl: String?): Boolean {
    if (rawUrl.isNullOrBlank()) return false
    val lower = rawUrl.trim().lowercase(Locale.US)
    return lower.contains("youtube.com") || lower.contains("youtu.be") || lower.contains("m.youtube.com")
}

internal fun launchYouTubeAppForUrl(context: Context, rawUrl: String): Boolean {
    val normalized = rawUrl.trim().let {
        if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it"
    }
    val uri = runCatching { Uri.parse(normalized) }.getOrNull() ?: return false
    val pm = context.packageManager
    val ytPackages = listOf(
        "com.google.android.youtube.tv",
        "com.google.android.youtube",
        "com.liskovsoft.smarttubetv.beta",
        "com.liskovsoft.smarttubetv2.beta",
        "com.teamsmart.videomanager.tv"
    )
    for (pkg in ytPackages) {
        val isInstalled = runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        if (!isInstalled) continue
        val launched = runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            true
        }.getOrDefault(false)
        if (launched) return true
    }
    return runCatching {
        val genericIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val resolved = pm.resolveActivity(genericIntent, 0)
        if (resolved != null && resolved.activityInfo.packageName != context.packageName) {
            context.startActivity(genericIntent)
            true
        } else {
            false
        }
    }.getOrDefault(false)
}

fun parseComposeColor(hex: String, fallback: Color = Color(0xFFF8FAFC)): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

fun loadRnaAiSettings(prefs: SharedPreferences): RnaAiCustomizationSettings {
    val raw = prefs.getString(PREF_KEY_RNAAI_SETTINGS, null) ?: return RnaAiCustomizationSettings()
    return try {
        val obj = JSONObject(raw)
        RnaAiCustomizationSettings(
            chatbotTone = obj.optString("chatbotTone", "Helpful & Concise"),
            chatbotCustomInstructions = obj.optString("chatbotCustomInstructions", ""),
            agentCustomInstructions = obj.optString("agentCustomInstructions", ""),
            agentSpeedMode = obj.optString("agentSpeedMode", "Balanced"),
            agentAutoScreenshot = obj.optBoolean("agentAutoScreenshot", true),
            appThemeColorHex = obj.optString("appThemeColorHex", "#F8FAFC"),
            agentGlowColorHex = obj.optString("agentGlowColorHex", "#38BDF8"),
            agentSecondaryGlowHex = obj.optString("agentSecondaryGlowHex", "#2563EB"),
            youtubeLinkBehavior = obj.optString("youtubeLinkBehavior", YT_BEHAVIOR_YOUTUBE_APP)
                .takeIf { it in setOf(YT_BEHAVIOR_YOUTUBE_APP, YT_BEHAVIOR_ASK_DIALOG, YT_BEHAVIOR_BROWSER_ONLY) }
                ?: YT_BEHAVIOR_YOUTUBE_APP
        )
    } catch (_: Exception) {
        RnaAiCustomizationSettings()
    }
}

fun saveRnaAiSettings(prefs: SharedPreferences, settings: RnaAiCustomizationSettings) {
    val obj = JSONObject().apply {
        put("chatbotTone", settings.chatbotTone)
        put("chatbotCustomInstructions", settings.chatbotCustomInstructions)
        put("agentCustomInstructions", settings.agentCustomInstructions)
        put("agentSpeedMode", settings.agentSpeedMode)
        put("agentAutoScreenshot", settings.agentAutoScreenshot)
        put("appThemeColorHex", settings.appThemeColorHex)
        put("agentGlowColorHex", settings.agentGlowColorHex)
        put("agentSecondaryGlowHex", settings.agentSecondaryGlowHex)
        put("youtubeLinkBehavior", settings.youtubeLinkBehavior)
    }
    prefs.edit().putString(PREF_KEY_RNAAI_SETTINGS, obj.toString()).apply()
    RnaAutonomousAgentController.applyCustomizationSettings(settings)
}

fun loadRnaAiChatSessions(prefs: SharedPreferences): List<RnaAiChatSession> {
    val raw = prefs.getString(PREF_KEY_RNAAI_SESSIONS, null) ?: return emptyList()
    return try {
        val arr = JSONArray(raw)
        val out = mutableListOf<RnaAiChatSession>()
        for (i in 0 until arr.length()) {
            val sObj = arr.optJSONObject(i) ?: continue
            val msgArr = sObj.optJSONArray("messages") ?: JSONArray()
            val msgs = mutableListOf<RnaAiChatMessage>()
            for (j in 0 until msgArr.length()) {
                val mObj = msgArr.optJSONObject(j) ?: continue
                msgs.add(
                    RnaAiChatMessage(
                        id = mObj.optString("id", "m_${i}_$j"),
                        role = mObj.optString("role", "user"),
                        text = mObj.optString("text", ""),
                        actionSummary = mObj.optString("actionSummary", "").takeIf { it.isNotBlank() },
                        modelUsedBadge = mObj.optString("modelUsedBadge", "").takeIf { it.isNotBlank() },
                        timestamp = mObj.optLong("timestamp", 0L)
                    )
                )
            }
            val savedModel = sObj.optString("lastModelUsed", "").takeIf { it.isNotBlank() }
                ?: msgs.lastOrNull { it.role == "ai" && !it.modelUsedBadge.isNullOrBlank() }?.modelUsedBadge
            out.add(
                RnaAiChatSession(
                    id = sObj.optString("id", "chat_$i"),
                    title = sObj.optString("title", "Chat"),
                    updatedAt = sObj.optLong("updatedAt", System.currentTimeMillis()),
                    messages = msgs,
                    lastModelUsed = savedModel
                )
            )
        }
        out.sortedByDescending { it.updatedAt }
    } catch (_: Exception) {
        emptyList()
    }
}

fun saveRnaAiChatSessions(prefs: SharedPreferences, sessions: List<RnaAiChatSession>) {
    val arr = JSONArray()
    sessions.take(35).forEach { session ->
        val msgArr = JSONArray()
        session.messages.takeLast(40).forEach { m ->
            msgArr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("role", m.role)
                    put("text", m.text)
                    if (!m.actionSummary.isNullOrBlank()) put("actionSummary", m.actionSummary)
                    if (!m.modelUsedBadge.isNullOrBlank()) put("modelUsedBadge", m.modelUsedBadge)
                    put("timestamp", m.timestamp)
                }
            )
        }
        val resolvedLastModel = session.lastModelUsed
            ?: session.messages.lastOrNull { it.role == "ai" && !it.modelUsedBadge.isNullOrBlank() }?.modelUsedBadge
        arr.put(
            JSONObject().apply {
                put("id", session.id)
                put("title", session.title)
                put("updatedAt", session.updatedAt)
                if (!resolvedLastModel.isNullOrBlank()) put("lastModelUsed", resolvedLastModel)
                put("messages", msgArr)
            }
        )
    }
    prefs.edit().putString(PREF_KEY_RNAAI_SESSIONS, arr.toString()).apply()
}

private const val PREF_KEY_LAST_LIVE_AI_REPLY = "rna_ai_last_live_reply_v1"
private const val PREF_KEY_LAST_LIVE_AI_QUERY = "rna_ai_last_live_query_v1"

object RnaAiHistorySync {
    val version = MutableStateFlow(0L)

    fun notifyUpdated() {
        version.value = System.currentTimeMillis()
    }
}

/**
 * Persists a live Voice/Overlay AI exchange directly into the RNA AI app's chat history
 * (and stores the latest AI reply text), keeping multi-turn overlay conversations grouped
 * under [sessionId] and notifying any open RNA AI screen immediately.
 */
fun appendLiveVoiceExchangeToHistory(
    prefs: SharedPreferences,
    sessionId: String,
    userQuery: String,
    aiReply: String,
    actionSummary: String? = null,
    modelBadge: String? = null
) {
    val cleanedQuery = userQuery.trim()
    val cleanedReply = aiReply.trim()
    if (cleanedQuery.isEmpty() && cleanedReply.isEmpty()) return

    val now = System.currentTimeMillis()
    val newMessages = buildList {
        if (cleanedQuery.isNotEmpty()) {
            add(
                RnaAiChatMessage(
                    id = "live_u_$now",
                    role = "user",
                    text = cleanedQuery,
                    timestamp = now
                )
            )
        }
        if (cleanedReply.isNotEmpty()) {
            add(
                RnaAiChatMessage(
                    id = "live_a_${now + 1}",
                    role = "ai",
                    text = cleanedReply,
                    actionSummary = actionSummary?.takeIf { it.isNotBlank() },
                    modelUsedBadge = modelBadge?.takeIf { it.isNotBlank() },
                    timestamp = now + 1
                )
            )
        }
    }

    val existing = loadRnaAiChatSessions(prefs)
    val idx = existing.indexOfFirst { it.id == sessionId }
    val updated = if (idx >= 0) {
        val current = existing[idx]
        val resolvedTitle = if (current.title.isBlank() || current.title == "Live Voice") {
            cleanedQuery.take(38).ifBlank { "Live Voice" }
        } else {
            current.title
        }
        existing.toMutableList().apply {
            removeAt(idx)
            add(
                0,
                current.copy(
                    title = resolvedTitle,
                    updatedAt = now,
                    messages = current.messages + newMessages,
                    lastModelUsed = modelBadge?.takeIf { it.isNotBlank() } ?: current.lastModelUsed
                )
            )
        }
    } else {
        val title = cleanedQuery.take(38).ifBlank { "Live Voice" }
        listOf(
            RnaAiChatSession(
                id = sessionId,
                title = title,
                updatedAt = now,
                messages = newMessages,
                lastModelUsed = modelBadge?.takeIf { it.isNotBlank() }
            )
        ) + existing
    }

    saveRnaAiChatSessions(prefs, updated)
    prefs.edit()
        .putString(PREF_KEY_LAST_LIVE_AI_QUERY, cleanedQuery)
        .putString(PREF_KEY_LAST_LIVE_AI_REPLY, cleanedReply)
        .apply()
    RnaAiHistorySync.notifyUpdated()
}

fun loadLastSavedLiveAiExchange(prefs: SharedPreferences): Pair<String, String> {
    val q = prefs.getString(PREF_KEY_LAST_LIVE_AI_QUERY, "").orEmpty()
    val r = prefs.getString(PREF_KEY_LAST_LIVE_AI_REPLY, "").orEmpty()
    return q to r
}

internal data class ExplorePromptItem(
    val category: String,
    val title: String,
    val prompt: String,
    val isActionOrAgent: Boolean = false
)

internal val EXPLORE_PROMPTS = listOf(
    ExplorePromptItem(
        category = "TV ACTIONS",
        title = "Search nature videos on YouTube",
        prompt = "Open YouTube in the RNA browser and search for HDR nature documentaries",
        isActionOrAgent = true
    ),
    ExplorePromptItem(
        category = "AGENT",
        title = "Research top movies with Agent",
        prompt = "Use the autonomous agent to open Google in the browser and search for the top movies of 2026",
        isActionOrAgent = true
    ),
    ExplorePromptItem(
        category = "CINEMA",
        title = "Five sci-fi films for tonight",
        prompt = "Recommend 5 mind-bending sci-fi movies to watch on TV tonight with a short plot hook for each."
    ),
    ExplorePromptItem(
        category = "EXPLAIN",
        title = "Quantum computing in 2 minutes",
        prompt = "Explain how quantum computers work in simple, vivid terms suitable for a 2-minute TV read."
    ),
    ExplorePromptItem(
        category = "WEB",
        title = "Open Wikipedia in RNA Browser",
        prompt = "Open https://en.wikipedia.org in the RNA browser",
        isActionOrAgent = true
    ),
    ExplorePromptItem(
        category = "DISPLAY",
        title = "Calibrate HDR & gaming settings",
        prompt = "What are the best calibration settings for HDR movies vs low-latency gaming on a modern TV?"
    )
)

/**
 * Simple, Editorial, TV-First RNA AI App.
 * Designed from scratch for 10-foot living-room readability and effortless D-Pad navigation
 * while keeping every feature at hand: multi-turn local chat history, incognito mode,
 * live voice dictation, TTS listen, Live Voice AI, Autonomous Agent, Provider/Model switcher,
 * YouTube link routing, RNA Tools execution, and full AI/Agent customization settings.
 */
@Composable
fun RnaAiTvAppScreen(
    prefs: SharedPreferences,
    allApps: List<UnifiedLauncherApp>,
    initialTab: Int = 0, // 0: Chat, 1: Explore, 2: Settings
    onLaunchAppByPackageOrName: (String) -> Unit,
    onOpenUrlInRnaBrowser: (String) -> Unit,
    onLaunchLiveVoiceAssistant: () -> Unit,
    onStartAutonomousAgentWithGoal: (String) -> Unit,
    onExitApp: () -> Unit
) {
    if (TvPerformanceMode.isUltraMode && TvPerformanceMode.useUltraLiteAiApp) {
        UltraLiteRnaAiScreen(
            prefs = prefs,
            allApps = allApps,
            initialTab = initialTab,
            onLaunchAppByPackageOrName = onLaunchAppByPackageOrName,
            onOpenUrlInRnaBrowser = onOpenUrlInRnaBrowser,
            onLaunchLiveVoiceAssistant = onLaunchLiveVoiceAssistant,
            onStartAutonomousAgentWithGoal = onStartAutonomousAgentWithGoal,
            onExitApp = onExitApp
        )
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current

    var customSettings by remember { mutableStateOf(loadRnaAiSettings(prefs)) }
    LaunchedEffect(customSettings) {
        RnaAutonomousAgentController.applyCustomizationSettings(customSettings)
    }

    val accentColor = remember(customSettings.appThemeColorHex) {
        parseComposeColor(customSettings.appThemeColorHex, Color(0xFFF8FAFC))
    }

    var savedSessions by remember { mutableStateOf(loadRnaAiChatSessions(prefs)) }
    val historySyncVersion by RnaAiHistorySync.version.collectAsState()
    LaunchedEffect(historySyncVersion) {
        if (historySyncVersion > 0L) {
            savedSessions = loadRnaAiChatSessions(prefs)
        }
    }
    var activeSessionId by remember {
        mutableStateOf(savedSessions.firstOrNull()?.id ?: "chat_${System.currentTimeMillis()}")
    }
    var isIncognito by remember { mutableStateOf(false) }
    var incognitoMessages by remember { mutableStateOf<List<RnaAiChatMessage>>(emptyList()) }

    val activeMessages: List<RnaAiChatMessage> = remember(isIncognito, incognitoMessages, savedSessions, activeSessionId) {
        if (isIncognito) {
            incognitoMessages
        } else {
            savedSessions.firstOrNull { it.id == activeSessionId }?.messages.orEmpty()
        }
    }
    val activeSessionTitle = remember(isIncognito, savedSessions, activeSessionId) {
        if (isIncognito) {
            "Private Chat"
        } else {
            savedSessions.firstOrNull { it.id == activeSessionId }?.title ?: "New Conversation"
        }
    }

    var activeSection by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var inputText by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    var thinkingSeconds by remember { mutableIntStateOf(0) }
    var isListeningMic by remember { mutableStateOf(false) }
    var isPreparingMic by remember { mutableStateOf(false) }
    var liveMicTranscript by remember { mutableStateOf("") }

    var showHistoryPanel by remember { mutableStateOf(false) }
    var showFallbackManagerDialog by remember { mutableStateOf(false) }
    var pendingYouTubeLinkUrl by remember { mutableStateOf<String?>(null) }

    val routerConfigVersion by RnaFreeAiRouter.configVersion.collectAsState()
    val liveModelBadge by RnaFreeAiRouter.activeProviderAndModelBadge.collectAsState()
    val activeModelBadge = remember(routerConfigVersion, liveModelBadge) {
        liveModelBadge.ifBlank { RnaFreeAiRouter.getActiveCompactModelBadge(context) }
    }

    val listState = rememberLazyListState()
    val inputFieldFocus = remember { FocusRequester() }
    val sendButtonFocus = remember { FocusRequester() }
    val historyPanelFirstFocus = remember { FocusRequester() }

    LaunchedEffect(isThinking) {
        if (isThinking) {
            thinkingSeconds = 0
            while (true) {
                delay(1000L)
                thinkingSeconds += 1
            }
        } else {
            thinkingSeconds = 0
        }
    }

    LaunchedEffect(Unit) {
        RnaGoogleSttController.preWarm(context)
        RnaTtsController.preWarm(context)
        RnaFreeAiRouter.preWarmProviderCatalogs(context)
    }

    LaunchedEffect(activeMessages.size, isThinking) {
        if (activeMessages.isNotEmpty()) {
            runCatching {
                listState.animateScrollToItem((activeMessages.size - 1).coerceAtLeast(0))
            }
        }
    }

    fun startNewChat() {
        isIncognito = false
        activeSessionId = "chat_${System.currentTimeMillis()}"
        activeSection = 0
        inputText = ""
    }

    fun appendMessageToCurrentChat(msg: RnaAiChatMessage) {
        if (isIncognito) {
            incognitoMessages = incognitoMessages + msg
            return
        }
        val existingIdx = savedSessions.indexOfFirst { it.id == activeSessionId }
        val now = System.currentTimeMillis()
        val updatedList = if (existingIdx >= 0) {
            val current = savedSessions[existingIdx]
            val newTitle = if (current.messages.isEmpty() && msg.role == "user") {
                msg.text.trim().take(34)
            } else {
                current.title
            }
            val updated = current.copy(
                title = newTitle.ifBlank { "Chat" },
                updatedAt = now,
                messages = current.messages + msg,
                lastModelUsed = msg.modelUsedBadge ?: current.lastModelUsed
            )
            savedSessions.toMutableList().apply {
                removeAt(existingIdx)
                add(0, updated)
            }
        } else {
            val title = if (msg.role == "user") msg.text.trim().take(34).ifBlank { "Chat" } else "Chat"
            val created = RnaAiChatSession(
                id = activeSessionId,
                title = title,
                updatedAt = now,
                messages = listOf(msg),
                lastModelUsed = msg.modelUsedBadge
            )
            listOf(created) + savedSessions
        }
        savedSessions = updatedList
        saveRnaAiChatSessions(prefs, updatedList)
    }

    fun upsertMessageById(msg: RnaAiChatMessage, persist: Boolean) {
        if (isIncognito) {
            val idx = incognitoMessages.indexOfFirst { it.id == msg.id }
            incognitoMessages = if (idx >= 0) {
                incognitoMessages.toMutableList().apply { set(idx, msg) }
            } else {
                incognitoMessages + msg
            }
            return
        }
        val existingIdx = savedSessions.indexOfFirst { it.id == activeSessionId }
        val now = System.currentTimeMillis()
        val updatedList = if (existingIdx >= 0) {
            val current = savedSessions[existingIdx]
            val msgIdx = current.messages.indexOfFirst { it.id == msg.id }
            val nextMsgs = if (msgIdx >= 0) {
                current.messages.toMutableList().apply { set(msgIdx, msg) }
            } else {
                current.messages + msg
            }
            val updated = current.copy(
                updatedAt = now,
                messages = nextMsgs,
                lastModelUsed = msg.modelUsedBadge ?: current.lastModelUsed
            )
            savedSessions.toMutableList().apply {
                removeAt(existingIdx)
                add(0, updated)
            }
        } else {
            val created = RnaAiChatSession(
                id = activeSessionId,
                title = "Chat",
                updatedAt = now,
                messages = listOf(msg),
                lastModelUsed = msg.modelUsedBadge
            )
            listOf(created) + savedSessions
        }
        savedSessions = updatedList
        if (persist) {
            saveRnaAiChatSessions(prefs, updatedList)
        }
    }

    fun deleteSession(sessionId: String) {
        val next = savedSessions.filterNot { it.id == sessionId }
        savedSessions = next
        saveRnaAiChatSessions(prefs, next)
        if (activeSessionId == sessionId) {
            activeSessionId = next.firstOrNull()?.id ?: "chat_${System.currentTimeMillis()}"
        }
    }

    fun speakMessageText(text: String) {
        if (text.isBlank()) return
        val cleanSpoken = text
            .replace(Regex("```[\\s\\S]*?```"), " code block ")
            .replace(Regex("[#*_`~>]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        RnaTtsController.speak(context, cleanSpoken)
    }

    fun handleAiBrowserUrl(url: String) {
        if (isYouTubeUrl(url)) {
            when (customSettings.youtubeLinkBehavior) {
                YT_BEHAVIOR_YOUTUBE_APP -> {
                    if (!launchYouTubeAppForUrl(context, url)) {
                        onOpenUrlInRnaBrowser(url)
                    }
                }
                YT_BEHAVIOR_ASK_DIALOG -> {
                    pendingYouTubeLinkUrl = url
                }
                else -> {
                    onOpenUrlInRnaBrowser(url)
                }
            }
        } else {
            onOpenUrlInRnaBrowser(url)
        }
    }

    fun sendUserMessage(rawQuery: String, autoSpeakReply: Boolean = false) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty() || isThinking) return
        inputText = ""
        activeSection = 0
        keyboardController?.hide()

        val userMsg = RnaAiChatMessage(
            id = "u_${System.currentTimeMillis()}",
            role = "user",
            text = trimmed
        )
        val historySnapshot = activeMessages + userMsg
        appendMessageToCurrentChat(userMsg)
        isThinking = true

        scope.launch {
            val aiMsgId = "a_${System.currentTimeMillis()}"
            val streamEnabled = RnaAiManagerPrefs.isLiveTextStreamingEnabled(context)
            var lastStreamUiUpdateMs = 0L
            val response = generateRnaAiChatResponse(
                context = context,
                history = historySnapshot,
                installedApps = allApps,
                settings = customSettings,
                onStreamDelta = if (streamEnabled) { partial ->
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastStreamUiUpdateMs >= 80L) {
                        lastStreamUiUpdateMs = nowMs
                        upsertMessageById(
                            RnaAiChatMessage(id = aiMsgId, role = "ai", text = partial),
                            persist = false
                        )
                    }
                } else null
            )
            isThinking = false

            var actionSummary: String? = response.toolsSummary
            if (!response.openBrowserUrl.isNullOrBlank()) {
                val url = response.openBrowserUrl
                val openLabel = if (isYouTubeUrl(url) && customSettings.youtubeLinkBehavior == YT_BEHAVIOR_YOUTUBE_APP) {
                    "Opened in YouTube App"
                } else {
                    "Opened Link: $url"
                }
                actionSummary = listOfNotNull(actionSummary, openLabel).joinToString(" · ")
            } else if (!response.openAppTarget.isNullOrBlank()) {
                actionSummary = listOfNotNull(actionSummary, "Opened ${response.openAppTarget}").joinToString(" · ")
            } else if (!response.agentGoal.isNullOrBlank()) {
                actionSummary = listOfNotNull(actionSummary, "Agent: ${response.agentGoal}").joinToString(" · ")
            }

            val aiMsg = RnaAiChatMessage(
                id = aiMsgId,
                role = "ai",
                text = response.replyText,
                actionSummary = actionSummary,
                modelUsedBadge = response.modelUsedBadge
            )
            upsertMessageById(aiMsg, persist = true)
            if (autoSpeakReply) {
                speakMessageText(response.replyText)
            }

            if (!response.openBrowserUrl.isNullOrBlank()) {
                delay(260L)
                handleAiBrowserUrl(response.openBrowserUrl)
            } else if (!response.openAppTarget.isNullOrBlank()) {
                val target = response.openAppTarget.trim()
                val lower = target.lowercase(Locale.US)
                if (lower in listOf("browser", "chrome", "internet", "web", "google chrome", "firefox")) {
                    delay(260L)
                    onOpenUrlInRnaBrowser("https://www.google.com")
                } else {
                    delay(260L)
                    onLaunchAppByPackageOrName(target)
                }
            } else if (!response.agentGoal.isNullOrBlank()) {
                delay(260L)
                onStartAutonomousAgentWithGoal(response.agentGoal)
            }
        }
    }

    // Shared pre-warmed Google SpeechRecognizer pipeline for instant, accurately synced Microphone dictation
    var speechSessionSeq by remember { mutableIntStateOf(0) }
    var latestPartialTranscript by remember { mutableStateOf("") }
    var hasSubmittedSpeechForSession by remember { mutableStateOf(false) }
    var silenceAutoSubmitJob by remember { mutableStateOf<Job?>(null) }
    var endOfSpeechFallbackJob by remember { mutableStateOf<Job?>(null) }
    var micReadyTimeoutJob by remember { mutableStateOf<Job?>(null) }

    val preparedSpeechIntent = remember(context) {
        RnaGoogleSttController.buildFastIntent(context)
    }

    fun cancelSpeechJobs() {
        silenceAutoSubmitJob?.cancel()
        silenceAutoSubmitJob = null
        endOfSpeechFallbackJob?.cancel()
        endOfSpeechFallbackJob = null
        micReadyTimeoutJob?.cancel()
        micReadyTimeoutJob = null
    }

    fun ensurePreWarmedSpeechRecognizer(forceRecreate: Boolean = false): SpeechRecognizer? {
        return RnaGoogleSttController.acquire(context, forceRecreate = forceRecreate)
    }

    fun stopMicListening(destroyEngine: Boolean = false) {
        cancelSpeechJobs()
        isPreparingMic = false
        isListeningMic = false
        liveMicTranscript = ""
        RnaGoogleSttController.stopAndKeepWarm(alsoCancel = true)
        if (destroyEngine) {
            RnaGoogleSttController.preWarm(context)
        }
    }

    fun finalizeAndSubmitSpeech(sessionId: Int, finalText: String?) {
        if (sessionId != speechSessionSeq || hasSubmittedSpeechForSession) return
        val candidate = finalText?.trim()?.takeIf { it.isNotEmpty() && it != "Listening…" }
            ?: latestPartialTranscript.trim().takeIf { it.isNotEmpty() && it != "Listening…" }
        hasSubmittedSpeechForSession = true
        cancelSpeechJobs()
        isPreparingMic = false
        isListeningMic = false
        liveMicTranscript = ""
        latestPartialTranscript = ""
        RnaGoogleSttController.stopAndKeepWarm(alsoCancel = true)
        if (!candidate.isNullOrBlank()) {
            sendUserMessage(candidate, autoSpeakReply = true)
        }
    }

    fun startSpeechRecognizerInternal(retryAttempt: Int = 0) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Toast.makeText(context, "Voice recognition unavailable on this device", Toast.LENGTH_SHORT).show()
            return
        }
        val activeSession = speechSessionSeq + 1
        speechSessionSeq = activeSession
        latestPartialTranscript = ""
        hasSubmittedSpeechForSession = false
        cancelSpeechJobs()

        try {
            val recognizer = ensurePreWarmedSpeechRecognizer(forceRecreate = retryAttempt > 0) ?: run {
                isPreparingMic = false
                isListeningMic = false
                return
            }

            // Strictly wait for Google STT onReadyForSpeech before showing Mic as actively listening
            isPreparingMic = true
            isListeningMic = false
            liveMicTranscript = ""

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (activeSession != speechSessionSeq) return
                    micReadyTimeoutJob?.cancel()
                    isPreparingMic = false
                    isListeningMic = true
                    liveMicTranscript = "Listening…"
                }
                override fun onBeginningOfSpeech() {
                    if (activeSession != speechSessionSeq) return
                    micReadyTimeoutJob?.cancel()
                    isPreparingMic = false
                    isListeningMic = true
                }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    if (activeSession != speechSessionSeq || hasSubmittedSpeechForSession) return
                    silenceAutoSubmitJob?.cancel()
                    if (latestPartialTranscript.isNotBlank()) {
                        liveMicTranscript = latestPartialTranscript
                    }
                    endOfSpeechFallbackJob?.cancel()
                    endOfSpeechFallbackJob = scope.launch {
                        delay(450L)
                        if (activeSession == speechSessionSeq && !hasSubmittedSpeechForSession) {
                            finalizeAndSubmitSpeech(activeSession, latestPartialTranscript)
                        }
                    }
                }
                override fun onError(error: Int) {
                    if (activeSession != speechSessionSeq) return
                    RnaGoogleSttController.markSessionActive(false)
                    val isRecoverableStartError = error == SpeechRecognizer.ERROR_CLIENT ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_AUDIO
                    if (!hasSubmittedSpeechForSession && latestPartialTranscript.isNotBlank()) {
                        finalizeAndSubmitSpeech(activeSession, latestPartialTranscript)
                        return
                    }
                    if (isRecoverableStartError && retryAttempt == 0 && !hasSubmittedSpeechForSession) {
                        cancelSpeechJobs()
                        isPreparingMic = true
                        isListeningMic = false
                        micReadyTimeoutJob = scope.launch {
                            delay(120L)
                            if (activeSession == speechSessionSeq && !hasSubmittedSpeechForSession) {
                                startSpeechRecognizerInternal(retryAttempt = 1)
                            }
                        }
                        return
                    }
                    cancelSpeechJobs()
                    isPreparingMic = false
                    isListeningMic = false
                    liveMicTranscript = ""
                    latestPartialTranscript = ""
                    if (isRecoverableStartError || error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        ensurePreWarmedSpeechRecognizer(forceRecreate = true)
                    }
                }
                override fun onResults(results: Bundle?) {
                    if (activeSession != speechSessionSeq) return
                    RnaGoogleSttController.markSessionActive(false)
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    finalizeAndSubmitSpeech(activeSession, spoken)
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    if (activeSession != speechSessionSeq || hasSubmittedSpeechForSession) return
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (partial.isNotEmpty()) {
                        micReadyTimeoutJob?.cancel()
                        isPreparingMic = false
                        isListeningMic = true
                        latestPartialTranscript = partial
                        liveMicTranscript = partial
                        silenceAutoSubmitJob?.cancel()
                        silenceAutoSubmitJob = scope.launch {
                            delay(1250L)
                            if (activeSession == speechSessionSeq && !hasSubmittedSpeechForSession) {
                                finalizeAndSubmitSpeech(activeSession, latestPartialTranscript)
                            }
                        }
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            micReadyTimeoutJob = scope.launch {
                val waitMs = if (retryAttempt == 0) 1400L else 3200L
                delay(waitMs)
                if (activeSession == speechSessionSeq && isPreparingMic && !isListeningMic) {
                    if (retryAttempt == 0) {
                        startSpeechRecognizerInternal(retryAttempt = 1)
                    } else {
                        isPreparingMic = false
                        RnaGoogleSttController.markSessionActive(false)
                        liveMicTranscript = ""
                        ensurePreWarmedSpeechRecognizer(forceRecreate = true)
                    }
                }
            }
            RnaGoogleSttController.markSessionActive(true)
            recognizer.startListening(preparedSpeechIntent)
        } catch (_: Exception) {
            isPreparingMic = false
            isListeningMic = false
            RnaGoogleSttController.markSessionActive(false)
            liveMicTranscript = ""
            ensurePreWarmedSpeechRecognizer(forceRecreate = true)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startSpeechRecognizerInternal()
        } else {
            Toast.makeText(context, "Microphone permission required for voice input", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleMicDictation() {
        if (isListeningMic || isPreparingMic) {
            if (latestPartialTranscript.isNotBlank()) {
                finalizeAndSubmitSpeech(speechSessionSeq, latestPartialTranscript)
            } else {
                stopMicListening(destroyEngine = false)
            }
            return
        }
        RnaTtsController.stop()
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            startSpeechRecognizerInternal()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopMicListening(destroyEngine = false)
            RnaTtsController.stop()
        }
    }

    BackHandler {
        when {
            pendingYouTubeLinkUrl != null -> pendingYouTubeLinkUrl = null
            showFallbackManagerDialog -> showFallbackManagerDialog = false
            showHistoryPanel -> showHistoryPanel = false
            activeSection != 0 -> activeSection = 0
            else -> onExitApp()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AiCanvas)
            .testTag("rna_ai_tv_app_root")
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // ════════════════════════════════════════════════════════════════════
            // SLIM ARCHITECTURAL TV LEFT RAIL
            // ════════════════════════════════════════════════════════════════════
            Surface(
                color = AiRail,
                border = BorderStroke(1.dp, AiBorderSubtle),
                modifier = Modifier
                    .width(248.dp)
                    .fillMaxHeight()
                    .testTag("rna_ai_left_rail")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Brand + Active Compact Provider · First Model Name Pill
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = AiSurfaceElevated,
                                border = BorderStroke(1.dp, AiBorder),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_foreground_img),
                                    contentDescription = "RNA AI",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            }
                            Text(
                                text = "RNA AI",
                                color = AiInkPrimary,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                letterSpacing = (-0.4).sp
                            )
                        }

                        // Compact Model Switcher Pill (Provider · ModelFirstName)
                        var modelPillFocused by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (modelPillFocused) Color.White else AiSurface,
                            border = BorderStroke(
                                1.dp,
                                if (modelPillFocused) Color.White else AiBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { modelPillFocused = it.isFocused }
                                .clickable { showFallbackManagerDialog = true }
                                .testTag("rna_ai_model_badge_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (modelPillFocused) AiCanvas else accentColor)
                                    )
                                    Text(
                                        text = activeModelBadge,
                                        color = if (modelPillFocused) AiCanvas else AiInkPrimary,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Manage AI Models",
                                    tint = if (modelPillFocused) AiCanvas else AiInkMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    // Primary New Chat CTA
                    var newChatFocused by remember { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (newChatFocused) Color.White else AiSurfaceElevated,
                        border = BorderStroke(1.dp, if (newChatFocused) Color.White else AiBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .onFocusChanged { newChatFocused = it.isFocused }
                            .clickable { startNewChat() }
                            .testTag("rna_ai_new_chat_btn")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = if (newChatFocused) AiCanvas else AiInkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "New Chat",
                                color = AiCanvas,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }

                    // Primary Navigation
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AiRailNavItem(
                            label = "Chat",
                            icon = Icons.Default.Forum,
                            selected = activeSection == 0,
                            accentColor = accentColor,
                            onClick = { activeSection = 0 },
                            testTag = "rna_ai_nav_chat"
                        )
                        AiRailNavItem(
                            label = "Explore",
                            icon = Icons.Default.Explore,
                            selected = activeSection == 1,
                            accentColor = accentColor,
                            onClick = { activeSection = 1 },
                            testTag = "rna_ai_nav_explore"
                        )
                        AiRailNavItem(
                            label = "History",
                            icon = Icons.Default.History,
                            selected = showHistoryPanel,
                            accentColor = accentColor,
                            onClick = { showHistoryPanel = !showHistoryPanel },
                            testTag = "rna_ai_nav_history"
                        )
                        AiRailNavItem(
                            label = "Settings",
                            icon = Icons.Default.Settings,
                            selected = activeSection == 2,
                            accentColor = accentColor,
                            onClick = { activeSection = 2 },
                            testTag = "rna_ai_nav_settings"
                        )
                    }

                    // Quick Companion Modes Row: Voice Live, Agent, Incognito
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiCompactIconChip(
                            label = "Voice",
                            icon = Icons.Default.GraphicEq,
                            active = false,
                            accentColor = accentColor,
                            onClick = onLaunchLiveVoiceAssistant,
                            testTag = "rna_ai_live_voice_btn",
                            modifier = Modifier.weight(1f)
                        )
                        AiCompactIconChip(
                            label = "Agent",
                            icon = Icons.Default.SmartToy,
                            active = false,
                            accentColor = accentColor,
                            onClick = { onStartAutonomousAgentWithGoal("") },
                            testTag = "rna_ai_launch_agent_btn",
                            modifier = Modifier.weight(1f)
                        )
                        AiCompactIconChip(
                            label = if (isIncognito) "Private" else "Incog",
                            icon = Icons.Default.VisibilityOff,
                            active = isIncognito,
                            accentColor = accentColor,
                            onClick = {
                                isIncognito = !isIncognito
                                if (isIncognito) {
                                    incognitoMessages = emptyList()
                                    activeSection = 0
                                }
                            },
                            testTag = "rna_ai_incognito_btn",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Bottom Exit Action
                    AiRailNavItem(
                        label = "Back to TV",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        selected = false,
                        accentColor = accentColor,
                        onClick = onExitApp,
                        testTag = "rna_ai_exit_btn"
                    )
                }
            }

            // ════════════════════════════════════════════════════════════════════
            // MAIN EDITORIAL TV STAGE
            // ════════════════════════════════════════════════════════════════════
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(AiCanvas),
                contentAlignment = Alignment.TopCenter
            ) {
                when (activeSection) {
                    // ── SECTION 0: CHAT STAGE ──
                    0 -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 860.dp)
                            .padding(horizontal = 40.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Subtle Top Context Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isIncognito) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = AiSurfaceElevated,
                                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = "PRIVATE",
                                            color = accentColor,
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.sp,
                                            letterSpacing = 1.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = activeSessionTitle,
                                    color = AiInkSecondary,
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val lastAiReply = activeMessages.lastOrNull { it.role == "ai" }?.text
                            if (!lastAiReply.isNullOrBlank()) {
                                var listenTopFocused by remember { mutableStateOf(false) }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (listenTopFocused) Color.White else AiSurface,
                                    border = BorderStroke(1.dp, if (listenTopFocused) Color.White else AiBorder),
                                    modifier = Modifier
                                        .onFocusChanged { listenTopFocused = it.isFocused }
                                        .clickable { speakMessageText(lastAiReply) }
                                        .testTag("rna_ai_listen_latest_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Read reply aloud",
                                            tint = if (listenTopFocused) AiCanvas else accentColor,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Listen",
                                            color = if (listenTopFocused) AiCanvas else AiInkPrimary,
                                            fontFamily = BodyFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }

                        // Chat Stream or Serene Welcome Centerpiece
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            if (activeMessages.isEmpty() && !isThinking) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.Start
                                ) {
                                    Text(
                                        text = activeModelBadge.uppercase(Locale.US),
                                        color = accentColor,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        letterSpacing = 1.6.sp
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (isIncognito) "Private session." else "What can I help with?",
                                        color = AiInkPrimary,
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 36.sp,
                                        lineHeight = 42.sp,
                                        letterSpacing = (-1.0).sp
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (isIncognito) {
                                            "Messages in private mode are never saved to local history."
                                        } else {
                                            "Ask a question, launch TV apps, search YouTube, or hand a task to the Agent."
                                        },
                                        color = AiInkSecondary,
                                        fontFamily = BodyFontFamily,
                                        fontSize = 15.sp
                                    )

                                    Spacer(modifier = Modifier.height(28.dp))

                                    // Clean 2x2 Starter Prompt Grid
                                    val starters = remember { EXPLORE_PROMPTS.take(4) }
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            AiPromptCard(
                                                item = starters[0],
                                                accentColor = accentColor,
                                                onClick = { sendUserMessage(starters[0].prompt) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            AiPromptCard(
                                                item = starters[1],
                                                accentColor = accentColor,
                                                onClick = { sendUserMessage(starters[1].prompt) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            AiPromptCard(
                                                item = starters[2],
                                                accentColor = accentColor,
                                                onClick = { sendUserMessage(starters[2].prompt) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            AiPromptCard(
                                                item = starters[3],
                                                accentColor = accentColor,
                                                onClick = { sendUserMessage(starters[3].prompt) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("rna_ai_chat_stream"),
                                        verticalArrangement = Arrangement.spacedBy(22.dp),
                                        contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp, end = 64.dp)
                                    ) {
                                        items(activeMessages, key = { it.id }) { msg ->
                                            if (msg.role == "user") {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(20.dp),
                                                        color = AiSurfaceElevated,
                                                        border = BorderStroke(1.dp, AiBorder),
                                                        modifier = Modifier.widthIn(max = 580.dp)
                                                    ) {
                                                        Text(
                                                            text = msg.text,
                                                            color = AiInkPrimary,
                                                            fontFamily = BodyFontFamily,
                                                            fontWeight = FontWeight.Medium,
                                                            fontSize = 15.5.sp,
                                                            lineHeight = 22.sp,
                                                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                                                        )
                                                    }
                                                }
                                            } else {
                                                Column(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    // Editorial full-width AI response (full Markdown)
                                                    RnaMarkdownBlockView(
                                                        markdown = msg.text,
                                                        textColor = Color(0xFFE2E8F0),
                                                        headingColor = AiInkPrimary,
                                                        accentColor = accentColor,
                                                        fontSize = 15.5.sp,
                                                        lineHeight = 23.5.sp
                                                    )

                                                // Subtle footer metadata: compact provider·model chip + action chip + Listen button
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    if (!msg.modelUsedBadge.isNullOrBlank()) {
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = AiSurface,
                                                            border = BorderStroke(1.dp, AiBorderSubtle)
                                                        ) {
                                                            Text(
                                                                text = msg.modelUsedBadge,
                                                                color = AiInkSecondary,
                                                                fontFamily = MonoFontFamily,
                                                                fontSize = 10.5.sp,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                    }

                                                    if (!msg.actionSummary.isNullOrBlank()) {
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = accentColor.copy(alpha = 0.12f),
                                                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
                                                        ) {
                                                            Text(
                                                                text = msg.actionSummary,
                                                                color = accentColor,
                                                                fontFamily = MonoFontFamily,
                                                                fontSize = 10.5.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                    }

                                                    var msgSpeakFocused by remember { mutableStateOf(false) }
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = if (msgSpeakFocused) Color.White else Color.Transparent,
                                                        border = if (msgSpeakFocused) BorderStroke(1.dp, Color.White) else null,
                                                        modifier = Modifier
                                                            .onFocusChanged { msgSpeakFocused = it.isFocused }
                                                            .clickable { speakMessageText(msg.text) }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                                                contentDescription = "Listen",
                                                                tint = if (msgSpeakFocused) AiCanvas else AiInkMuted,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                            Text(
                                                                text = "Listen",
                                                                color = if (msgSpeakFocused) AiCanvas else AiInkMuted,
                                                                fontFamily = BodyFontFamily,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Medium
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (isThinking) {
                                        item(key = "thinking_row") {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.padding(vertical = 6.dp)
                                            ) {
                                                if (!TvPerformanceMode.animationsDisabled) {
                                                    CircularProgressIndicator(
                                                        color = accentColor,
                                                        strokeWidth = 2.dp,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                Text(
                                                    text = if (thinkingSeconds > 0) {
                                                        "Thinking (${thinkingSeconds}s) · $activeModelBadge"
                                                    } else {
                                                        "Thinking · $activeModelBadge"
                                                    },
                                                    color = AiInkSecondary,
                                                    fontFamily = MonoFontFamily,
                                                    fontSize = 12.sp
                                                )
                                            }
                                            }
                                        }
                                    }

                                    TvRightSideScrollArrows(
                                        listState = listState,
                                        accentColor = accentColor,
                                        upTestTag = "rna_ai_scroll_up_btn",
                                        downTestTag = "rna_ai_scroll_down_btn",
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 4.dp)
                                    )
                                }
                            }
                        }

                        // Live Mic Transcript Pill (when dictating)
                        if (isListeningMic) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = AiSurfaceElevated,
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = liveMicTranscript.ifBlank { "Listening…" },
                                        color = AiInkPrimary,
                                        fontFamily = BodyFontFamily,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Clean Bottom Command Composer Dock
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = AiSurface,
                            border = BorderStroke(1.dp, AiBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rna_ai_composer_dock")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Voice Mic Button — lights up strictly when Google STT onReadyForSpeech fires
                                var micFocused by remember { mutableStateOf(false) }
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        micFocused -> Color.White
                                        isListeningMic -> accentColor
                                        else -> AiSurfaceElevated
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            micFocused -> Color.White
                                            isListeningMic -> accentColor
                                            else -> AiBorder
                                        }
                                    ),
                                    modifier = Modifier
                                        .size(44.dp)
                                        .onFocusChanged { micFocused = it.isFocused }
                                        .clickable { toggleMicDictation() }
                                        .testTag("rna_ai_mic_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isPreparingMic && !isListeningMic && !TvPerformanceMode.animationsDisabled) {
                                            CircularProgressIndicator(
                                                color = if (micFocused) AiCanvas else AiInkSecondary,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Mic,
                                                contentDescription = if (isListeningMic) "Listening" else "Voice Input",
                                                tint = when {
                                                    micFocused || isListeningMic -> AiCanvas
                                                    isPreparingMic -> AiInkMuted
                                                    else -> AiInkPrimary
                                                },
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    singleLine = true,
                                    placeholder = {
                                        Text(
                                            text = "Ask RNA AI anything…",
                                            color = AiInkMuted,
                                            fontFamily = BodyFontFamily,
                                            fontSize = 15.sp
                                        )
                                    },
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        color = AiInkPrimary,
                                        fontFamily = BodyFontFamily,
                                        fontSize = 15.sp
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent,
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        cursorColor = accentColor
                                    ),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(
                                        onSend = { sendUserMessage(inputText) }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(inputFieldFocus)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown &&
                                                (ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER ||
                                                    ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)
                                            ) {
                                                if (inputText.isNotBlank()) {
                                                    sendUserMessage(inputText)
                                                    true
                                                } else false
                                            } else false
                                        }
                                        .testTag("rna_ai_input_field")
                                )

                                // Send Button
                                var sendFocused by remember { mutableStateOf(false) }
                                val canSend = inputText.isNotBlank() && !isThinking
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        sendFocused -> Color.White
                                        canSend -> accentColor
                                        else -> AiSurfaceElevated
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .focusRequester(sendButtonFocus)
                                        .onFocusChanged { sendFocused = it.isFocused }
                                        .clickable(enabled = canSend) { sendUserMessage(inputText) }
                                        .testTag("rna_ai_send_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Send Message",
                                            tint = if (sendFocused || canSend) AiCanvas else AiInkMuted,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── SECTION 1: EXPLORE PROMPTS ──
                    1 -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 900.dp)
                            .padding(horizontal = 40.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "EXPLORE",
                                color = accentColor,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                letterSpacing = 1.4.sp
                            )
                            Text(
                                text = "Suggested TV Prompts",
                                color = AiInkPrimary,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 30.sp,
                                letterSpacing = (-0.7).sp
                            )
                        }

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(EXPLORE_PROMPTS) { item ->
                                AiPromptCard(
                                    item = item,
                                    accentColor = accentColor,
                                    onClick = { sendUserMessage(item.prompt) }
                                )
                            }
                        }
                    }

                    // ── SECTION 2: CLEAN ZERO-GLOW AI SETTINGS ──
                    else -> RnaAiCleanSettingsView(
                        context = context,
                        settings = customSettings,
                        accentColor = accentColor,
                        onUpdateSettings = { updated ->
                            customSettings = updated
                            saveRnaAiSettings(prefs, updated)
                        }
                    )
                }
            }

            // ════════════════════════════════════════════════════════════════════
            // RIGHT-SIDE HISTORY DRAWER PANEL
            // ════════════════════════════════════════════════════════════════════
            if (showHistoryPanel) {
                LaunchedEffect(Unit) {
                    delay(50L)
                    runCatching { historyPanelFirstFocus.requestFocus() }
                }
                Surface(
                    color = AiRail,
                    border = BorderStroke(1.dp, AiBorderSubtle),
                    modifier = Modifier
                        .width(304.dp)
                        .fillMaxHeight()
                        .testTag("rna_ai_history_panel")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "History",
                                color = AiInkPrimary,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                letterSpacing = (-0.4).sp
                            )
                            var closeFocused by remember { mutableStateOf(false) }
                            Surface(
                                shape = CircleShape,
                                color = if (closeFocused) Color.White else AiSurface,
                                border = BorderStroke(1.dp, if (closeFocused) Color.White else AiBorder),
                                modifier = Modifier
                                    .size(34.dp)
                                    .then(
                                        if (savedSessions.isEmpty()) Modifier.focusRequester(historyPanelFirstFocus) else Modifier
                                    )
                                    .onFocusChanged { closeFocused = it.isFocused }
                                    .clickable { showHistoryPanel = false }
                                    .testTag("rna_ai_history_close_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close History",
                                        tint = if (closeFocused) AiCanvas else AiInkSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = AiBorderSubtle, thickness = 1.dp)

                        if (savedSessions.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No history yet",
                                    color = AiInkMuted,
                                    fontFamily = BodyFontFamily,
                                    fontSize = 13.5.sp
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(savedSessions.size, key = { savedSessions[it].id }) { index ->
                                    val session = savedSessions[index]
                                    val isCurrent = !isIncognito && session.id == activeSessionId && activeSection == 0
                                    AiHistoryRow(
                                        title = session.title,
                                        selected = isCurrent,
                                        accentColor = accentColor,
                                        onSelect = {
                                            isIncognito = false
                                            activeSessionId = session.id
                                            activeSection = 0
                                            showHistoryPanel = false
                                        },
                                        onDelete = { deleteSession(session.id) },
                                        rowFocusRequester = if (index == 0) historyPanelFirstFocus else null
                                    )
                                }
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

        // AI Manager Dialog
        if (showFallbackManagerDialog) {
            RnaAiManagerDialog(
                context = context,
                onDismiss = { showFallbackManagerDialog = false }
            )
        }

        // Clean Obsidian YouTube Link Chooser Dialog
        pendingYouTubeLinkUrl?.let { ytUrl ->
            val ytAppFocus = remember { FocusRequester() }
            LaunchedEffect(ytUrl) {
                delay(60L)
                runCatching { ytAppFocus.requestFocus() }
            }
            Dialog(
                onDismissRequest = { pendingYouTubeLinkUrl = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = AiSurface,
                    border = BorderStroke(1.dp, AiBorder),
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .widthIn(min = 420.dp, max = 520.dp)
                        .testTag("rna_ai_youtube_chooser_dialog")
                ) {
                    Column(
                        modifier = Modifier.padding(26.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Open YouTube Link",
                                color = AiInkPrimary,
                                fontFamily = DisplayFontFamily,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = ytUrl,
                                color = AiInkMuted,
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        var ytFocused by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (ytFocused) Color.White else AiSurfaceElevated,
                            border = BorderStroke(1.dp, if (ytFocused) Color.White else AiBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(ytAppFocus)
                                .onFocusChanged { ytFocused = it.isFocused }
                                .clickable {
                                    pendingYouTubeLinkUrl = null
                                    if (!launchYouTubeAppForUrl(context, ytUrl)) {
                                        onOpenUrlInRnaBrowser(ytUrl)
                                    }
                                }
                                .focusable()
                                .testTag("yt_chooser_open_app_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayCircle,
                                    contentDescription = null,
                                    tint = if (ytFocused) Color(0xFFDC2626) else Color(0xFFEF4444),
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = "Open in YouTube App",
                                        color = if (ytFocused) AiCanvas else AiInkPrimary,
                                        fontFamily = BodyFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.5.sp
                                    )
                                    Text(
                                        text = "Launch directly in Android TV YouTube",
                                        color = if (ytFocused) Color(0xFF475569) else AiInkSecondary,
                                        fontFamily = BodyFontFamily,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                        }

                        var browserFocused by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (browserFocused) Color.White else AiSurfaceElevated,
                            border = BorderStroke(1.dp, if (browserFocused) Color.White else AiBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { browserFocused = it.isFocused }
                                .clickable {
                                    pendingYouTubeLinkUrl = null
                                    onOpenUrlInRnaBrowser(ytUrl)
                                }
                                .focusable()
                                .testTag("yt_chooser_open_browser_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Public,
                                    contentDescription = null,
                                    tint = if (browserFocused) AiCanvas else accentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = "Open in RNA Browser",
                                        color = if (browserFocused) AiCanvas else AiInkPrimary,
                                        fontFamily = BodyFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.5.sp
                                    )
                                    Text(
                                        text = "Stay inside RNA. TV's built-in browser",
                                        color = if (browserFocused) Color(0xFF475569) else AiInkSecondary,
                                        fontFamily = BodyFontFamily,
                                        fontSize = 11.5.sp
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

@Composable
private fun AiRailNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            focused -> Color.White
            selected -> AiSurfaceElevated
            else -> Color.Transparent
        },
        border = when {
            focused -> BorderStroke(1.5.dp, Color.White)
            selected -> BorderStroke(1.dp, AiBorder)
            else -> null
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    focused -> AiCanvas
                    selected -> AiInkPrimary
                    else -> AiInkSecondary
                },
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = when {
                    focused -> AiCanvas
                    selected -> AiInkPrimary
                    else -> AiInkSecondary
                },
                fontFamily = BodyFontFamily,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.5.sp
            )
        }
    }
}

@Composable
private fun AiCompactIconChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            focused -> Color.White
            active -> AiSurfaceElevated
            else -> AiSurface
        },
        border = BorderStroke(
            1.dp,
            when {
                focused -> Color.White
                active -> AiBorder
                else -> AiBorderSubtle
            }
        ),
        modifier = modifier
            .height(50.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    focused -> AiCanvas
                    active -> AiInkPrimary
                    else -> AiInkSecondary
                },
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                color = when {
                    focused -> AiCanvas
                    active -> AiInkPrimary
                    else -> AiInkSecondary
                },
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AiHistoryRow(
    title: String,
    selected: Boolean,
    accentColor: Color,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    rowFocusRequester: FocusRequester? = null
) {
    var rowFocused by remember { mutableStateOf(false) }
    var delFocused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = when {
                rowFocused -> Color.White
                selected -> AiSurfaceElevated
                else -> Color.Transparent
            },
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
                .then(if (rowFocusRequester != null) Modifier.focusRequester(rowFocusRequester) else Modifier)
                .onFocusChanged { rowFocused = it.isFocused }
                .clickable { onSelect() }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (selected && !rowFocused) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
                Text(
                    text = title,
                    color = when {
                        rowFocused -> AiCanvas
                        selected -> AiInkPrimary
                        else -> AiInkSecondary
                    },
                    fontFamily = BodyFontFamily,
                    fontWeight = if (selected || rowFocused) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (delFocused) Color(0xFFEF4444) else Color.Transparent,
            modifier = Modifier
                .size(30.dp)
                .onFocusChanged { delFocused = it.isFocused }
                .clickable { onDelete() }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete chat",
                    tint = if (delFocused) Color.White else AiInkMuted,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun AiPromptCard(
    item: ExplorePromptItem,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatPerf(
        targetValue = if (focused) 1.02f else 1f,
        label = "AiPromptCardScale"
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (focused) Color.White else AiSurface,
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) Color.White else AiBorder
        ),
        modifier = modifier
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = item.category,
                color = if (focused) Color(0xFF334155) else accentColor,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp
            )
            Text(
                text = item.title,
                color = if (focused) AiCanvas else AiInkPrimary,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RnaAiCleanSettingsView(
    context: Context,
    settings: RnaAiCustomizationSettings,
    accentColor: Color,
    onUpdateSettings: (RnaAiCustomizationSettings) -> Unit
) {
    var chatCustomDraft by remember(settings.chatbotCustomInstructions) {
        mutableStateOf(settings.chatbotCustomInstructions)
    }
    var agentCustomDraft by remember(settings.agentCustomInstructions) {
        mutableStateOf(settings.agentCustomInstructions)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 880.dp)
            .padding(horizontal = 40.dp, vertical = 26.dp)
            .testTag("rna_ai_settings_list"),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "PREFERENCES",
                    color = accentColor,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.4.sp
                )
                Text(
                    text = "RNA AI Settings",
                    color = AiInkPrimary,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 30.sp,
                    letterSpacing = (-0.7).sp
                )
            }
        }

        // 1. AI Providers, Models & API Key Control
        item {
            ControlPanelAiRouterSection(context = context)
        }

        // 2. YouTube Link Routing
        item {
            AiSettingsCard(title = "YOUTUBE LINK BEHAVIOR") {
                val options = listOf(
                    Triple(YT_BEHAVIOR_YOUTUBE_APP, "Open in YouTube App", "Launches YouTube links directly in Android TV YouTube"),
                    Triple(YT_BEHAVIOR_ASK_DIALOG, "Ask Every Time", "Shows a chooser for YouTube App or RNA Browser"),
                    Triple(YT_BEHAVIOR_BROWSER_ONLY, "Open in RNA Browser", "Always opens YouTube links inside the built-in browser")
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (id, title, sub) ->
                        val selected = settings.youtubeLinkBehavior == id
                        var focused by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                focused -> Color.White
                                selected -> AiSurfaceElevated
                                else -> Color.Transparent
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    focused -> Color.White
                                    selected -> accentColor.copy(alpha = 0.6f)
                                    else -> AiBorderSubtle
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focused = it.isFocused }
                                .clickable { onUpdateSettings(settings.copy(youtubeLinkBehavior = id)) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        color = if (focused) AiCanvas else AiInkPrimary,
                                        fontFamily = BodyFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = sub,
                                        color = if (focused) Color(0xFF475569) else AiInkSecondary,
                                        fontFamily = BodyFontFamily,
                                        fontSize = 12.sp
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = if (focused) AiCanvas else accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Chatbot Tone & Custom Instructions
        item {
            AiSettingsCard(title = "CHAT PERSONALITY") {
                val tones = listOf("Helpful & Concise", "Detailed & Analytical", "Creative & Witty", "Direct TV Brief")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tones) { tone ->
                        val selected = settings.chatbotTone == tone
                        var focused by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                focused -> Color.White
                                selected -> accentColor
                                else -> AiSurfaceElevated
                            },
                            border = BorderStroke(1.dp, if (focused) Color.White else AiBorder),
                            modifier = Modifier
                                .onFocusChanged { focused = it.isFocused }
                                .clickable { onUpdateSettings(settings.copy(chatbotTone = tone)) }
                        ) {
                            Text(
                                text = tone,
                                color = if (focused || selected) AiCanvas else AiInkPrimary,
                                fontFamily = BodyFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = chatCustomDraft,
                    onValueChange = {
                        chatCustomDraft = it
                        onUpdateSettings(settings.copy(chatbotCustomInstructions = it))
                    },
                    placeholder = {
                        Text(
                            "Optional custom instructions for RNA AI…",
                            color = AiInkMuted,
                            fontFamily = BodyFontFamily,
                            fontSize = 13.sp
                        )
                    },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = AiInkPrimary,
                        fontFamily = BodyFontFamily,
                        fontSize = 13.5.sp
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = AiBorder,
                        focusedContainerColor = AiCanvas,
                        unfocusedContainerColor = AiCanvas,
                        cursorColor = accentColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 4. Autonomous Agent Settings
        item {
            AiSettingsCard(title = "AUTONOMOUS AGENT") {
                val speeds = listOf("Fast", "Balanced", "Careful")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Execution Speed",
                        color = AiInkPrimary,
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        speeds.forEach { sp ->
                            val selected = settings.agentSpeedMode == sp
                            var focused by remember { mutableStateOf(false) }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    focused -> Color.White
                                    selected -> accentColor
                                    else -> AiSurfaceElevated
                                },
                                modifier = Modifier
                                    .onFocusChanged { focused = it.isFocused }
                                    .clickable { onUpdateSettings(settings.copy(agentSpeedMode = sp)) }
                            ) {
                                Text(
                                    text = sp,
                                    color = if (focused || selected) AiCanvas else AiInkPrimary,
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto Screen Inspection",
                            color = AiInkPrimary,
                            fontFamily = BodyFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Allow agent to inspect visual layout automatically",
                            color = AiInkSecondary,
                            fontFamily = BodyFontFamily,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = settings.agentAutoScreenshot,
                        onCheckedChange = { onUpdateSettings(settings.copy(agentAutoScreenshot = it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = AiCanvas,
                            checkedTrackColor = accentColor,
                            uncheckedThumbColor = AiInkSecondary,
                            uncheckedTrackColor = AiSurfaceElevated
                        )
                    )
                }

                OutlinedTextField(
                    value = agentCustomDraft,
                    onValueChange = {
                        agentCustomDraft = it
                        onUpdateSettings(settings.copy(agentCustomInstructions = it))
                    },
                    placeholder = {
                        Text(
                            "Optional custom rules for the Autonomous Agent…",
                            color = AiInkMuted,
                            fontFamily = BodyFontFamily,
                            fontSize = 13.sp
                        )
                    },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = AiInkPrimary,
                        fontFamily = BodyFontFamily,
                        fontSize = 13.5.sp
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = AiBorder,
                        focusedContainerColor = AiCanvas,
                        unfocusedContainerColor = AiCanvas,
                        cursorColor = accentColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 5. Accent & Agent Overlay Color Presets
        item {
            AiSettingsCard(title = "ACCENT & AGENT OVERLAY COLOR") {
                Text(
                    text = "App Accent",
                    color = AiInkSecondary,
                    fontFamily = BodyFontFamily,
                    fontSize = 12.5.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(RNAAI_COLOR_PRESETS) { preset ->
                        val swatchColor = parseComposeColor(preset.primaryHex)
                        val selected = settings.appThemeColorHex.equals(preset.primaryHex, ignoreCase = true)
                        var focused by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (focused) Color.White else AiSurfaceElevated,
                            border = BorderStroke(
                                width = if (focused || selected) 1.5.dp else 1.dp,
                                color = if (focused) Color.White else if (selected) swatchColor else AiBorder
                            ),
                            modifier = Modifier
                                .onFocusChanged { focused = it.isFocused }
                                .clickable {
                                    onUpdateSettings(settings.copy(appThemeColorHex = preset.primaryHex))
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                )
                                Text(
                                    text = preset.name,
                                    color = if (focused) AiCanvas else AiInkPrimary,
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Agent Border Accent",
                    color = AiInkSecondary,
                    fontFamily = BodyFontFamily,
                    fontSize = 12.5.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(RNAAI_COLOR_PRESETS) { preset ->
                        val swatchColor = parseComposeColor(preset.primaryHex)
                        val selected = settings.agentGlowColorHex.equals(preset.primaryHex, ignoreCase = true)
                        var focused by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (focused) Color.White else AiSurfaceElevated,
                            border = BorderStroke(
                                width = if (focused || selected) 1.5.dp else 1.dp,
                                color = if (focused) Color.White else if (selected) swatchColor else AiBorder
                            ),
                            modifier = Modifier
                                .onFocusChanged { focused = it.isFocused }
                                .clickable {
                                    onUpdateSettings(
                                        settings.copy(
                                            agentGlowColorHex = preset.primaryHex,
                                            agentSecondaryGlowHex = preset.secondaryHex
                                        )
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                )
                                Text(
                                    text = preset.name,
                                    color = if (focused) AiCanvas else AiInkPrimary,
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiSettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AiSurface,
        border = BorderStroke(1.dp, AiBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                color = AiInkMuted,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp,
                letterSpacing = 1.3.sp
            )
            content()
        }
    }
}

// Markdown rendering is provided by shared RnaMarkdownBlockView in RnaMarkdownText.kt

// ════════════════════════════════════════════════════════════════════════════════
// AI GENERATION & TOOLS ENGINE PIPELINE
// ════════════════════════════════════════════════════════════════════════════════

internal data class RnaAiParsedResponse(
    val replyText: String,
    val openAppTarget: String? = null,
    val openBrowserUrl: String? = null,
    val agentGoal: String? = null,
    val toolsSummary: String? = null,
    val modelUsedBadge: String? = null
)

internal suspend fun generateRnaAiChatResponse(
    context: Context,
    history: List<RnaAiChatMessage>,
    installedApps: List<UnifiedLauncherApp>,
    settings: RnaAiCustomizationSettings,
    onStreamDelta: ((String) -> Unit)? = null
): RnaAiParsedResponse = withContext(Dispatchers.IO) {
    val rnaToolsSystemSection = RnaAiToolsEngine.buildRnaToolsAndAppToolsSystemPrompt(context, installedApps)
    val conversationContext = history.takeLast(14).joinToString("\n") { m ->
        val speaker = if (m.role == "user") "USER" else "RNA AI"
        "$speaker: ${m.text}"
    }
    val activePageContext = if (BrowserAgentBridge.currentUrl.isNotBlank()) {
        "ACTIVE WEBPAGE CONTEXT:\n- URL: ${BrowserAgentBridge.currentUrl}\n- Title: ${BrowserAgentBridge.currentTitle}"
    } else ""

    val partIntro = RnaAiManagerPrefs.getPromptPart(context, AiPromptTarget.CHAT, "chat_intro")
    val partRules = RnaAiManagerPrefs.getPromptPart(context, AiPromptTarget.CHAT, "chat_rules")
    val partClosing = RnaAiManagerPrefs.getPromptPart(context, AiPromptTarget.CHAT, "chat_closing")

    val prompt = """
        $partIntro
        Tone preference: ${settings.chatbotTone}
        ${if (settings.chatbotCustomInstructions.isNotBlank()) "Custom User Behavior Instructions: ${settings.chatbotCustomInstructions}" else ""}

        $rnaToolsSystemSection

        $partRules

        $activePageContext

        CONVERSATION HISTORY:
        $conversationContext

        $partClosing
    """.trimIndent()

    var rawOutput = ""
    var modelBadge: String? = null
    val latestUserMessageText = history.lastOrNull { it.role == "user" }?.text?.trim()
    try {
        val outcome = RnaFreeAiRouter.generateTextOrVision(
            context = context,
            prompt = prompt,
            temperature = 0.35f,
            source = "RNA. AI Chat",
            userDisplayPrompt = latestUserMessageText,
            onStreamDelta = onStreamDelta
        )
        rawOutput = outcome.text
        modelBadge = RnaFreeAiRouter.formatModelDisplayBadge(context, outcome.providerUsed, outcome.modelUsedName)
    } catch (e: Exception) {
        rawOutput = e.localizedMessage
            ?: "All free AI models are currently busy. You can manage providers or add your own Gemini API key in Settings."
    }

    val toolsReport = withContext(Dispatchers.Main) {
        RnaAiToolsEngine.processAndExecuteTools(context, rawOutput)
    }

    val openBrowserRegex = Regex("""\[OPEN_BROWSER:\s*([^\]]+)\]""", RegexOption.IGNORE_CASE)
    val openAppRegex = Regex("""\[OPEN_APP:\s*([^\]]+)\]""", RegexOption.IGNORE_CASE)
    val agentGoalRegex = Regex("""\[AGENT_GOAL:\s*([^\]]+)\]""", RegexOption.IGNORE_CASE)

    val browserUrl = openBrowserRegex.find(toolsReport.cleanedText)?.groupValues?.getOrNull(1)?.trim()
    val appTarget = openAppRegex.find(toolsReport.cleanedText)?.groupValues?.getOrNull(1)?.trim()
    val agentGoal = agentGoalRegex.find(toolsReport.cleanedText)?.groupValues?.getOrNull(1)?.trim()

    val cleanReply = toolsReport.cleanedText
        .replace(openBrowserRegex, "")
        .replace(openAppRegex, "")
        .replace(agentGoalRegex, "")
        .trim()
        .ifBlank {
            if (toolsReport.executedSummaries.isNotEmpty()) {
                "Done. ${toolsReport.executedSummaries.joinToString(", ")}."
            } else {
                "Done."
            }
        }

    RnaAiParsedResponse(
        replyText = cleanReply,
        openAppTarget = appTarget,
        openBrowserUrl = browserUrl,
        agentGoal = agentGoal,
        toolsSummary = toolsReport.executedSummaries.takeIf { it.isNotEmpty() }?.joinToString(" · "),
        modelUsedBadge = modelBadge
    )
}
