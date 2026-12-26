package com.frostysys.chrome.model

import java.util.UUID

/**
 * Single replayable browser automation step used by both `.str` Triggers and `.stra` AI APIs.
 * Types: "click" | "type" | "wait" | "rewrite_url"
 */
data class TriggerStep(
    val type: String = "click",
    val selector: String = "",
    val label: String = "",
    val value: String = "",
    val delayMs: Long = 350L
)

/**
 * Saved website trigger rule (exported/imported as `.str` JSON).
 * Zero pre-populated defaults — users create or import their own triggers.
 */
data class BrowserTrigger(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "",
    var mode: String = MODE_MANUAL, // "manual" (Play button) | "auto" (runs on URL match)
    var urlPattern: String = "",
    var startUrl: String = "",
    var rewriteFrom: String = "",
    var rewriteTo: String = "",
    var rewriteRegex: Boolean = false,
    var enabled: Boolean = true,
    var steps: List<TriggerStep> = emptyList(),
    var createdAtMs: Long = System.currentTimeMillis(),
    // Floating quick-action button shown above the bottom toolbar on matching sites
    var floatingEnabled: Boolean = false,
    var floatingIcon: String = "bolt",
    var floatingTargetUrl: String = "",
    var floatingOpenMode: String = OPEN_NEW_TAB_SWITCH
) {
    companion object {
        const val MODE_MANUAL = "manual"
        const val MODE_AUTO = "auto"

        const val OPEN_NEW_TAB_SWITCH = "new_tab_switch"
        const val OPEN_NEW_TAB_BG = "new_tab_bg"
        const val OPEN_POPUP = "popup"
    }
}

/**
 * Maps an exposed OpenAI model ID to a recorded model dropdown + option click sequence
 * inside a web-based AI chat interface.
 */
data class AiModelBinding(
    val apiName: String,
    val dropdownSelector: String = "",
    val optionSelector: String = "",
    val optionLabel: String = ""
)

/**
 * Saved web-to-OpenAI API bridge configuration (exported/imported as `.stra` JSON).
 */
data class WebAiApiConfig(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "",
    var siteUrl: String = "",
    var enabled: Boolean = true,
    var runInBackground: Boolean = true,
    var openNewChatEachRequest: Boolean = false,
    var inputSelector: String = "",
    var sendSelector: String = "",
    var stopSelector: String = "",
    var copySelector: String = "",
    var newChatSteps: List<TriggerStep> = emptyList(),
    var models: List<AiModelBinding> = emptyList(),
    var createdAtMs: Long = System.currentTimeMillis()
)
