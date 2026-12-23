package com.frostysys.ui.tv

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class AiPromptTarget(val id: String, val label: String) {
    CHAT("chat", "AI Chat"),
    AGENT("agent", "Autonomous Agent"),
    ADB_AGENT("adb_agent", "ADB Agent")
}

data class AiPromptPartSpec(
    val key: String,
    val label: String,
    val defaultText: String,
    val injectedAfterLabel: String? = null
)

object RnaAiManagerPrefs {
    private const val PREFS_NAME = "rna_ai_manager_prefs"
    private const val KEY_CALL_ALL_FREE_MODELS = "call_all_free_models"
    private const val KEY_LIVE_STREAMING = "live_text_streaming"
    private const val KEY_SAVE_ADB_CHATS = "save_adb_agent_chats"
    private const val KEY_SHOW_FULL_MODEL_NAME = "show_full_model_name"
    private const val KEY_PROMPT_PART_PREFIX = "prompt_part_"

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun bump() {
        _revision.value = _revision.value + 1L
        RnaFreeAiRouter.notifyConfigChanged()
    }

    fun isCallAllFreeModelsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CALL_ALL_FREE_MODELS, false)

    fun setCallAllFreeModelsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CALL_ALL_FREE_MODELS, enabled).apply()
        bump()
    }

    fun isLiveTextStreamingEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LIVE_STREAMING, true)

    fun setLiveTextStreamingEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LIVE_STREAMING, enabled).apply()
        bump()
    }

    fun isSaveAdbAgentChatsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SAVE_ADB_CHATS, true)

    fun setSaveAdbAgentChatsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SAVE_ADB_CHATS, enabled).apply()
        bump()
    }

    fun isShowFullModelNameEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_FULL_MODEL_NAME, true)

    fun setShowFullModelNameEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_FULL_MODEL_NAME, enabled).apply()
        bump()
    }

    fun getPromptParts(target: AiPromptTarget): List<AiPromptPartSpec> = when (target) {
        AiPromptTarget.CHAT -> listOf(
            AiPromptPartSpec(
                key = "chat_intro",
                label = "Part 1 · Identity & Role",
                defaultText = "You are RNA AI, the full-screen Smart TV AI companion inside RNA. TV.",
                injectedAfterLabel = "Auto-Injected: Tone, Custom User Instructions, Profile, Installed Apps & RNA Tools"
            ),
            AiPromptPartSpec(
                key = "chat_rules",
                label = "Part 2 · Capabilities & Action Rules",
                defaultText = """
                    CAPABILITIES & ACTION TAGS:
                    1. Answer any question conversationally using the previous chat history context.
                    2. NEVER open an external browser app on the device. Whenever the user asks to open a website, search the web, or open something in the browser, ALWAYS use the internal RNA Browser tag:
                       [OPEN_BROWSER: https://...]
                       (For search queries, use [OPEN_BROWSER: https://www.google.com/search?q=...] or for YouTube in browser use [OPEN_BROWSER: https://www.youtube.com/results?search_query=...])
                    3. If the user asks to launch an installed TV app, you can use `${'$'}start [package_name] rna-tools;` or `[OPEN_APP: package_or_app_name]`.
                    4. If the user asks to change a wallpaper, profile, performance mode (Ultra Lite / Standard), or Control Panel setting, emit the matching `${'$'}start [command] rna-tools;` directive.
                    5. To write or save a file inside RNA's workspace, use `${'$'}start file.write[relative/path.txt]{file contents} rna-tools;`.
                    6. If the user asks to create or build an app, emit `${'$'}start app-name.[Name] app-tools;`, `${'$'}start app-name.[Name].img-gen app-tools;`, and either `${'$'}start app-url.[url] app-tools;` or `${'$'}start app-html.{<!DOCTYPE html>...} app-tools;`.
                    7. If the user asks to summarize the current webpage, use the auto-injected active webpage context.
                    8. If the user asks the autonomous agent to perform a multi-step action on the screen, include [AGENT_GOAL: <goal description>].
                """.trimIndent(),
                injectedAfterLabel = "Auto-Injected: Active Webpage Context & Conversation History"
            ),
            AiPromptPartSpec(
                key = "chat_closing",
                label = "Part 3 · Response Closing Instruction",
                defaultText = "Respond to the latest USER message now:"
            )
        )
        AiPromptTarget.AGENT -> listOf(
            AiPromptPartSpec(
                key = "agent_intro",
                label = "Part 1 · Identity & Brevity",
                defaultText = "You are the Autonomous RNA TV Agent.\nKeep your spoken status message under 18 words.",
                injectedAfterLabel = null
            ),
            AiPromptPartSpec(
                key = "agent_rules",
                label = "Part 2 · Command & Browser Rules",
                defaultText = """
                    AUTONOMOUS COMMAND SYNTAX (you can chain multiple commands in exact execution order in a single response):
                    1. Screenshot Tool: ${'$'}start screenshot tool;
                    2. D-Pad, Hold, Double-Press & Hardware Remote Tools (`tool`):
                       - Single press: ${'$'}start d-pad.ok tool; ${'$'}start d-pad.up tool; ${'$'}start d-pad.down tool; ${'$'}start d-pad.left tool; ${'$'}start d-pad.right tool;
                       - Press and hold: ${'$'}start d-pad.ok[hold] tool;
                       - Double press: ${'$'}start d-pad.ok[double] tool;
                       - System keys: ${'$'}start volume.up tool; ${'$'}start volume.down tool; ${'$'}start volume.mute tool; ${'$'}start home tool; ${'$'}start back tool; ${'$'}start menu tool; ${'$'}start play_pause tool;
                    3. Browser Toolbar Controls (`browser-tools`): home, previous-page, next-page, reload, search-bar, scroll-down, scroll-up.
                    4. Website DOM Buttons & Input Fields (`site-tools`): ${'$'}start [element-slug] site-tools;
                    5. Typing Text (`type`): ${'$'}start {your text here} type;
                    6. Open App or Website directly: ${'$'}start [package-name] app; or ${'$'}start [https://url] browser;
                       NEVER open external browsers. Always use `${'$'}start https://... browser;`.
                    7. File write: ${'$'}start file.write[relative/path.txt]{file contents} rna-tools;
                    8. Launcher mode switch: ${'$'}start performance_mode.on rna-tools; (Ultra Lite) or performance_mode.off (Standard).
                """.trimIndent(),
                injectedAfterLabel = "Auto-Injected: Custom Agent Instructions, Active Screen / Browser DOM, Installed Apps & Execution History"
            ),
            AiPromptPartSpec(
                key = "agent_closing",
                label = "Part 3 · Completion Rule",
                defaultText = "When the user's goal is completely fulfilled, include [DONE] at the end of your reply.\nIf you need to see the screen after performing actions or after opening a page/app, include `${'$'}start screenshot tool;` at the end of your commands so you receive the updated screen!"
            )
        )
        AiPromptTarget.ADB_AGENT -> listOf(
            AiPromptPartSpec(
                key = "adb_intro",
                label = "Part 1 · Identity & Scope",
                defaultText = "You are RNA ADB Agent for Android TV and Android devices.\nYou can converse with the user, inspect the device, write or modify shell scripts in /data/local/tmp/, execute ADB shell commands, read the real output, fix issues, and verify changes.",
                injectedAfterLabel = "Auto-Injected: Active Device Info & Persistent ADB Memory"
            ),
            AiPromptPartSpec(
                key = "adb_protocol",
                label = "Part 2 · Output Protocol",
                defaultText = """
                    STRICT OUTPUT PROTOCOL:
                    When you need to inspect, write a script, modify a previous script, or run a command, output:
                    THOUGHT: <short 1-line plan>
                    RUN: <exact single-line sh/adb command without "adb shell " prefix>

                    Whenever you learn an important durable fact worth remembering across sessions, optionally include:
                    MEMORY: <short concise fact to remember>

                    When finished, output:
                    REPLY: <clear, concise conversational response formatted in clean Markdown explaining what you did or found>
                """.trimIndent(),
                injectedAfterLabel = null
            ),
            AiPromptPartSpec(
                key = "adb_rules",
                label = "Part 3 · Safety & Style Rules",
                defaultText = """
                    RULES:
                    - You may write/update scripts with: cat <<'EOF' > /data/local/tmp/myscript.sh ... EOF && chmod +x /data/local/tmp/myscript.sh
                    - Never run catastrophic destructive commands (rm -rf /, mkfs, dd to /dev/block, wipe data, reboot bootloader).
                    - Use saved PERSISTENT_MEMORY facts when relevant so the user never has to repeat preferences or script locations.
                    - Keep replies concise, helpful, and direct.
                """.trimIndent()
            )
        )
    }

    fun getPromptPart(context: Context, partKey: String, defaultText: String): String {
        val raw = prefs(context).getString("$KEY_PROMPT_PART_PREFIX$partKey", null)
        return if (raw.isNullOrBlank()) defaultText else raw
    }

    fun getPromptPart(context: Context, target: AiPromptTarget, partKey: String): String {
        val spec = getPromptParts(target).firstOrNull { it.key == partKey } ?: return ""
        return getPromptPart(context, spec.key, spec.defaultText)
    }

    fun isPromptPartModified(context: Context, target: AiPromptTarget, partKey: String): Boolean {
        val spec = getPromptParts(target).firstOrNull { it.key == partKey } ?: return false
        val saved = prefs(context).getString("$KEY_PROMPT_PART_PREFIX$partKey", null)
        return saved != null && saved != spec.defaultText
    }

    fun setPromptPart(context: Context, partKey: String, text: String) {
        val editor = prefs(context).edit()
        if (text.isBlank()) {
            editor.remove("$KEY_PROMPT_PART_PREFIX$partKey")
        } else {
            editor.putString("$KEY_PROMPT_PART_PREFIX$partKey", text)
        }
        editor.apply()
        bump()
    }

    fun resetPromptPart(context: Context, partKey: String) {
        prefs(context).edit().remove("$KEY_PROMPT_PART_PREFIX$partKey").apply()
        bump()
    }

    fun resetAllPrompts(context: Context, target: AiPromptTarget? = null) {
        val editor = prefs(context).edit()
        val targets = if (target != null) listOf(target) else AiPromptTarget.entries
        targets.forEach { t ->
            getPromptParts(t).forEach { part ->
                editor.remove("$KEY_PROMPT_PART_PREFIX${part.key}")
            }
        }
        editor.apply()
        bump()
    }

    fun buildAdbAgentSystemPrompt(context: Context): String {
        val intro = getPromptPart(context, AiPromptTarget.ADB_AGENT, "adb_intro")
        val protocol = getPromptPart(context, AiPromptTarget.ADB_AGENT, "adb_protocol")
        val rules = getPromptPart(context, AiPromptTarget.ADB_AGENT, "adb_rules")
        return "$intro\n\n$protocol\n\n$rules".trim()
    }
}

/**
 * Persistent conversation history store for the ADB Agent inside RNA. TV.
 */
object RnaAdbAgentChatStore {
    private const val PREFS_NAME = "rna_adb_agent_chats_prefs"
    private const val KEY_MESSAGES = "adb_agent_messages_v1"
    private const val MAX_MESSAGES = 80

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadMessages(context: Context): List<AdbAgentMessage> {
        if (!RnaAiManagerPrefs.isSaveAdbAgentChatsEnabled(context)) return emptyList()
        val raw = prefs(context).getString(KEY_MESSAGES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val roleName = o.optString("role", "USER")
                    val role = runCatching { AdbAgentRole.valueOf(roleName) }.getOrDefault(AdbAgentRole.USER)
                    add(
                        AdbAgentMessage(
                            id = o.optLong("id", AdbAgentMessage.nextMsgId()),
                            role = role,
                            text = o.optString("text"),
                            command = o.optString("command"),
                            commandOutput = o.optString("commandOutput"),
                            isError = o.optBoolean("isError", false),
                            modelUsed = o.optString("modelUsed")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveMessages(context: Context, messages: List<AdbAgentMessage>) {
        if (!RnaAiManagerPrefs.isSaveAdbAgentChatsEnabled(context)) return
        val arr = JSONArray()
        messages.takeLast(MAX_MESSAGES).forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("role", m.role.name)
                    put("text", m.text)
                    put("command", m.command)
                    put("commandOutput", m.commandOutput)
                    put("isError", m.isError)
                    put("modelUsed", m.modelUsed)
                }
            )
        }
        prefs(context).edit().putString(KEY_MESSAGES, arr.toString()).apply()
    }

    fun clearMessages(context: Context) {
        prefs(context).edit().remove(KEY_MESSAGES).apply()
    }
}
