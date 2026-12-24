package com.frostysys.ui.tv

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.SettingsInputHdmi
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tv
import androidx.compose.ui.graphics.vector.ImageVector
import com.frostysys.RnaHomeInterceptorService
import org.json.JSONObject

data class TvCustomInputMeta(
    val customName: String = "",
    val iconKey: String = "hdmi"
)

data class TvInputSourceOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val isPreviousToken: Boolean = false,
    val iconKey: String = "hdmi"
)

/**
 * Unified Android TV Hardware Input / HDMI Source discovery, custom aliases/icons, CEC status, and launcher.
 * Shared across the launcher top bar, Home Quick Switcher, Setup Wizard, boot warm-up, and Triggers & Macros.
 */
object TvInputSourceManager {
    const val SOURCE_PREVIOUS = "PREVIOUS"
    const val PREF_KEY_LAST_TV_INPUT_SOURCE = "selected_tv_input_source"
    const val PREF_KEY_LAST_TV_INPUT_LABEL = "selected_tv_input_source_label"
    private const val PREF_KEY_CUSTOM_INPUT_META_JSON = "custom_tv_input_meta_v1"
    const val KEY_SHOW_RAW_HDMI_INPUT_IDS = "show_raw_hdmi_input_ids"
    const val KEY_HIDDEN_HDMI_INPUT_IDS = "hidden_hdmi_input_ids_v1"

    val INPUT_ICON_OPTIONS: List<Pair<String, String>> = listOf(
        "hdmi" to "HDMI",
        "console" to "Console",
        "pc" to "PC",
        "stick" to "Streaming",
        "sound" to "Audio / ARC",
        "cable" to "AV / Cable",
        "tv" to "Live TV"
    )

    fun resolveInputIconVector(iconKey: String): ImageVector = when (iconKey.lowercase()) {
        "console" -> Icons.Default.SportsEsports
        "pc" -> Icons.Default.Computer
        "stick" -> Icons.Default.Cast
        "sound" -> Icons.Default.Speaker
        "cable" -> Icons.Default.Cable
        "tv" -> Icons.Default.LiveTv
        "hdmi" -> Icons.Default.SettingsInputHdmi
        else -> Icons.Default.Tv
    }

    fun isHdmiCecEnabled(context: Context): Boolean {
        return runCatching {
            val globalVal = Settings.Global.getInt(context.contentResolver, "hdmi_control_enabled", -1)
            if (globalVal >= 0) return globalVal == 1
            val mgr = context.getSystemService("hdmi_control")
            mgr != null
        }.getOrDefault(false)
    }

    private fun loadAllCustomMeta(context: Context): MutableMap<String, TvCustomInputMeta> {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(PREF_KEY_CUSTOM_INPUT_META_JSON, "{}") ?: "{}"
        val result = mutableMapOf<String, TvCustomInputMeta>()
        runCatching {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val child = obj.optJSONObject(k) ?: continue
                result[k] = TvCustomInputMeta(
                    customName = child.optString("name", "").trim(),
                    iconKey = child.optString("icon", "hdmi").ifBlank { "hdmi" }
                )
            }
        }
        return result
    }

    fun getCustomInputMeta(context: Context, sourceId: String): TvCustomInputMeta? {
        val map = loadAllCustomMeta(context)
        return map.entries.firstOrNull { it.key.equals(sourceId.trim(), ignoreCase = true) }?.value
    }

    fun setCustomInputAlias(context: Context, sourceId: String, customName: String, iconKey: String) {
        val cleanId = sourceId.trim()
        if (cleanId.isBlank()) return
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val obj = runCatching { JSONObject(prefs.getString(PREF_KEY_CUSTOM_INPUT_META_JSON, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        val trimmedName = customName.trim()
        if (trimmedName.isBlank() && iconKey == "hdmi") {
            obj.remove(cleanId)
        } else {
            obj.put(cleanId, JSONObject().apply {
                put("name", trimmedName)
                put("icon", iconKey.ifBlank { "hdmi" })
            })
        }
        prefs.edit().putString(PREF_KEY_CUSTOM_INPUT_META_JSON, obj.toString()).apply()
        if (getLastOpenedSourceId(context).equals(cleanId, ignoreCase = true)) {
            val updatedLabel = trimmedName.ifBlank { formatSourceDisplayName(context, cleanId) }
            prefs.edit().putString(PREF_KEY_LAST_TV_INPUT_LABEL, updatedLabel).apply()
        }
    }

    fun isShowRawInputIdsEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SHOW_RAW_HDMI_INPUT_IDS, false)
    }

    fun setShowRawInputIdsEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_SHOW_RAW_HDMI_INPUT_IDS, enabled).apply()
    }

    fun getHiddenInputIds(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_HIDDEN_HDMI_INPUT_IDS, emptySet())
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()
    }

    fun isInputHidden(context: Context, sourceId: String): Boolean {
        val clean = sourceId.trim()
        if (clean.isBlank()) return false
        return getHiddenInputIds(context).any { it.equals(clean, ignoreCase = true) }
    }

    fun setInputHidden(context: Context, sourceId: String, hidden: Boolean) {
        val clean = sourceId.trim()
        if (clean.isBlank()) return
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val current = getHiddenInputIds(context).toMutableSet()
        current.removeAll { it.equals(clean, ignoreCase = true) }
        if (hidden) current.add(clean)
        prefs.edit().putStringSet(KEY_HIDDEN_HDMI_INPUT_IDS, current).apply()
    }

    fun clearAllHiddenInputs(context: Context) {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_HIDDEN_HDMI_INPUT_IDS).apply()
    }

    fun getLastOpenedSourceId(context: Context): String {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(PREF_KEY_LAST_TV_INPUT_SOURCE, null).orEmpty().trim()
        return if (saved.isBlank() || saved.equals(SOURCE_PREVIOUS, ignoreCase = true)) {
            "HDMI 1"
        } else {
            saved
        }
    }

    fun getLastOpenedSourceLabel(context: Context): String {
        val id = getLastOpenedSourceId(context)
        val custom = getCustomInputMeta(context, id)?.customName.orEmpty()
        if (custom.isNotBlank()) return custom
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val savedLabel = prefs.getString(PREF_KEY_LAST_TV_INPUT_LABEL, null).orEmpty().trim()
        if (savedLabel.isNotBlank() && !savedLabel.equals(SOURCE_PREVIOUS, ignoreCase = true)) {
            return savedLabel
        }
        return formatSourceDisplayName(context, id)
    }

    fun recordOpenedSource(context: Context, sourceId: String, label: String? = null) {
        val cleanId = sourceId.trim()
        if (cleanId.isBlank() || cleanId.equals(SOURCE_PREVIOUS, ignoreCase = true)) return
        val customName = getCustomInputMeta(context, cleanId)?.customName.orEmpty()
        val cleanLabel = customName.ifBlank { label?.trim().orEmpty() }.ifBlank { formatSourceDisplayName(context, cleanId) }
        context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_KEY_LAST_TV_INPUT_SOURCE, cleanId)
            .putString(PREF_KEY_LAST_TV_INPUT_LABEL, cleanLabel)
            .apply()
    }

    fun resolveTargetSource(context: Context, configuredSource: String?): String {
        val trimmed = configuredSource?.trim().orEmpty()
        return if (trimmed.isBlank() || trimmed.equals(SOURCE_PREVIOUS, ignoreCase = true)) {
            getLastOpenedSourceId(context)
        } else {
            trimmed
        }
    }

    fun formatSourceDisplayName(context: Context, sourceId: String?): String {
        val trimmed = sourceId?.trim().orEmpty()
        if (trimmed.isBlank() || trimmed.equals(SOURCE_PREVIOUS, ignoreCase = true)) {
            return "Previously Opened HDMI / TV Source"
        }
        val custom = getCustomInputMeta(context, trimmed)?.customName.orEmpty()
        if (custom.isNotBlank()) return custom
        val tvInputManager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        val matched = runCatching {
            tvInputManager?.tvInputList?.firstOrNull { it.id.equals(trimmed, ignoreCase = true) }
        }.getOrNull()
        if (matched != null) {
            return resolveTvInputInfoLabel(context, matched)
        }
        return trimmed
    }

    private fun resolveTvInputInfoLabel(context: Context, info: TvInputInfo): String {
        val customAlias = getCustomInputMeta(context, info.id)?.customName.orEmpty()
        if (customAlias.isNotBlank()) return customAlias
        val custom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { info.loadCustomLabel(context)?.toString()?.trim() }.getOrNull().orEmpty()
        } else {
            ""
        }
        if (custom.isNotBlank()) return custom
        val label = runCatching { info.loadLabel(context)?.toString()?.trim() }.getOrNull().orEmpty()
        if (label.isNotBlank()) return label
        return when (info.type) {
            TvInputInfo.TYPE_HDMI -> "HDMI Input"
            TvInputInfo.TYPE_COMPOSITE -> "AV / Composite"
            TvInputInfo.TYPE_COMPONENT -> "Component"
            TvInputInfo.TYPE_TUNER -> "Live TV"
            else -> info.id.substringAfterLast('/').ifBlank { "TV Source" }
        }
    }

    /**
     * Returns all selectable TV/HDMI input sources:
     * - Optional "Previously Opened HDMI / TV Source" dynamic token
     * - Real hardware inputs discovered via Android's [TvInputManager]
     * - Standard HDMI 1..4, AV, and Live TV fallbacks so users can always pick any port.
     */
    fun getAvailableSourceOptions(
        context: Context,
        includePreviousOption: Boolean = true,
        includeHidden: Boolean = false
    ): List<TvInputSourceOption> {
        val hiddenIds = if (includeHidden) emptySet() else getHiddenInputIds(context).map { it.lowercase() }.toSet()
        val result = mutableListOf<TvInputSourceOption>()
        val seenIds = mutableSetOf<String>()
        val seenLabels = mutableSetOf<String>()

        if (includePreviousOption) {
            val lastLabel = getLastOpenedSourceLabel(context)
            result.add(
                TvInputSourceOption(
                    id = SOURCE_PREVIOUS,
                    label = "Previously Opened HDMI / TV Source",
                    subtitle = "Automatically opens your last active source ($lastLabel)",
                    isPreviousToken = true
                )
            )
            seenIds.add(SOURCE_PREVIOUS.lowercase())
        }

        val tvInputManager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        val hwInputs = runCatching { tvInputManager?.tvInputList ?: emptyList() }.getOrDefault(emptyList())
        hwInputs
            .filter { info ->
                info.type == TvInputInfo.TYPE_HDMI ||
                    info.type == TvInputInfo.TYPE_COMPOSITE ||
                    info.type == TvInputInfo.TYPE_COMPONENT ||
                    info.type == TvInputInfo.TYPE_SVIDEO ||
                    info.type == TvInputInfo.TYPE_SCART ||
                    info.type == TvInputInfo.TYPE_VGA ||
                    info.type == TvInputInfo.TYPE_DVI ||
                    info.type == TvInputInfo.TYPE_DISPLAY_PORT ||
                    info.type == TvInputInfo.TYPE_TUNER
            }
            .sortedWith(
                compareBy<TvInputInfo>(
                    { if (it.type == TvInputInfo.TYPE_HDMI) 0 else 1 },
                    { resolveTvInputInfoLabel(context, it).lowercase() }
                )
            )
            .forEach { info ->
                val label = resolveTvInputInfoLabel(context, info)
                val typeDesc = when (info.type) {
                    TvInputInfo.TYPE_HDMI -> "Detected HDMI hardware input"
                    TvInputInfo.TYPE_TUNER -> "Detected Live TV tuner"
                    TvInputInfo.TYPE_COMPOSITE, TvInputInfo.TYPE_COMPONENT -> "Detected AV input"
                    else -> "Detected TV hardware input"
                }
                if (seenIds.add(info.id.lowercase())) {
                    seenLabels.add(label.lowercase().replace(" ", ""))
                    val meta = getCustomInputMeta(context, info.id)
                    val defaultIcon = when (info.type) {
                        TvInputInfo.TYPE_TUNER -> "tv"
                        TvInputInfo.TYPE_COMPOSITE, TvInputInfo.TYPE_COMPONENT -> "cable"
                        else -> "hdmi"
                    }
                    result.add(
                        TvInputSourceOption(
                            id = info.id,
                            label = meta?.customName?.takeIf { it.isNotBlank() } ?: label,
                            subtitle = typeDesc,
                            iconKey = meta?.iconKey ?: defaultIcon
                        )
                    )
                }
            }

        val standardPresets = listOf(
            Triple("HDMI 1", "HDMI 1", "HDMI Port 1"),
            Triple("HDMI 2", "HDMI 2", "HDMI Port 2"),
            Triple("HDMI 3", "HDMI 3", "HDMI Port 3"),
            Triple("HDMI 4", "HDMI 4", "HDMI Port 4"),
            Triple("AV", "AV", "AV / Composite"),
            Triple("TV", "Live TV", "TV Tuner")
        )
        standardPresets.forEach { (id, label, subtitle) ->
            val normLabel = label.lowercase().replace(" ", "")
            val normId = id.lowercase().replace(" ", "")
            if (normLabel !in seenLabels && normId !in seenLabels && seenIds.add(id.lowercase())) {
                val meta = getCustomInputMeta(context, id)
                val defaultIcon = when (id) {
                    "AV" -> "cable"
                    "TV" -> "tv"
                    else -> "hdmi"
                }
                result.add(
                    TvInputSourceOption(
                        id = id,
                        label = meta?.customName?.takeIf { it.isNotBlank() } ?: label,
                        subtitle = subtitle,
                        iconKey = meta?.iconKey ?: defaultIcon
                    )
                )
            }
        }

        return if (hiddenIds.isEmpty()) result else result.filter { it.id.lowercase() !in hiddenIds }
    }

    /**
     * Switches the Android TV to the requested HDMI / AV / TV / hardware [TvInputInfo] source.
     * Supports passing [SOURCE_PREVIOUS] to automatically reopen the last opened TV/HDMI source.
     */
    fun launchTvHardwareInput(
        context: Context,
        chosenInput: String,
        recordAsLast: Boolean = true,
        showFallbackToast: Boolean = true
    ): Boolean {
        val resolvedInput = resolveTargetSource(context, chosenInput)
        val tvInputManager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        val allInputs: List<TvInputInfo> =
            runCatching { tvInputManager?.tvInputList ?: emptyList() }.getOrDefault(emptyList())

        fun tryStartIntent(intent: Intent): Boolean {
            return try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                false
            }
        }

        // 1. Match exact TvInputInfo.id first, then port/type heuristics
        val matchedInput: TvInputInfo? =
            allInputs.firstOrNull { it.id.equals(resolvedInput, ignoreCase = true) }
                ?: when {
                    resolvedInput.startsWith("HDMI", ignoreCase = true) -> {
                        val portNum = resolvedInput.removePrefix("HDMI").trim().toIntOrNull() ?: 1
                        val hdmiInputs = allInputs.filter { info ->
                            info.type == TvInputInfo.TYPE_HDMI ||
                                info.id.contains("hdmi", ignoreCase = true) ||
                                info.loadLabel(context)?.toString()?.contains("hdmi", ignoreCase = true) == true
                        }.sortedBy { it.id }

                        hdmiInputs.firstOrNull { info ->
                            val label = info.loadLabel(context)?.toString().orEmpty()
                            val customLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                info.loadCustomLabel(context)?.toString().orEmpty()
                            } else {
                                ""
                            }
                            val id = info.id
                            label.contains("HDMI $portNum", ignoreCase = true) ||
                                label.contains("HDMI$portNum", ignoreCase = true) ||
                                customLabel.contains("HDMI $portNum", ignoreCase = true) ||
                                id.contains("hdmi$portNum", ignoreCase = true) ||
                                id.contains("hdmi_$portNum", ignoreCase = true) ||
                                id.endsWith("/HW$portNum", ignoreCase = true) ||
                                id.endsWith("_$portNum") ||
                                id.endsWith("$portNum")
                        } ?: hdmiInputs.getOrNull(portNum - 1)
                    }

                    resolvedInput.equals("AV", ignoreCase = true) -> {
                        allInputs.firstOrNull { info ->
                            info.type == TvInputInfo.TYPE_COMPOSITE ||
                                info.type == TvInputInfo.TYPE_COMPONENT ||
                                info.type == TvInputInfo.TYPE_SVIDEO ||
                                info.type == TvInputInfo.TYPE_SCART ||
                                info.id.contains("av", ignoreCase = true) ||
                                info.id.contains("composite", ignoreCase = true) ||
                                info.id.contains("cvbs", ignoreCase = true) ||
                                info.loadLabel(context)?.toString()?.contains("AV", ignoreCase = true) == true ||
                                info.loadLabel(context)?.toString()?.contains("Composite", ignoreCase = true) == true
                        }
                    }

                    resolvedInput.equals("TV", ignoreCase = true) ||
                        resolvedInput.equals("Live TV", ignoreCase = true) -> {
                        allInputs.firstOrNull { info ->
                            info.type == TvInputInfo.TYPE_TUNER ||
                                info.id.contains("tuner", ignoreCase = true) ||
                                info.id.contains("dtv", ignoreCase = true) ||
                                info.id.contains("atv", ignoreCase = true) ||
                                info.loadLabel(context)?.toString()?.contains("TV", ignoreCase = true) == true ||
                                info.loadLabel(context)?.toString()?.contains("Channels", ignoreCase = true) == true
                        }
                    }

                    else -> null
                }

        if (recordAsLast) {
            val friendlyLabel = matchedInput?.let { resolveTvInputInfoLabel(context, it) } ?: resolvedInput
            recordOpenedSource(context, resolvedInput, friendlyLabel)
        }

        if (matchedInput != null) {
            val uri = if (matchedInput.isPassthroughInput) {
                TvContract.buildChannelUriForPassthroughInput(matchedInput.id)
            } else {
                TvContract.buildChannelsUriForInput(matchedInput.id)
            }
            if (tryStartIntent(Intent(Intent.ACTION_VIEW, uri))) return true
            if (tryStartIntent(Intent("com.android.tv.action.VIEW_INPUT", uri).apply {
                    putExtra("input_id", matchedInput.id)
                })
            ) return true
        }

        // 2. If "TV" (Live Tuner / Channels) was chosen, try opening Live TV / Channels URI directly
        if (resolvedInput.equals("TV", ignoreCase = true) || resolvedInput.equals("Live TV", ignoreCase = true)) {
            if (tryStartIntent(Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI))) return true
            val liveTvPackages = listOf(
                "com.google.android.tv",
                "com.android.tv",
                "com.sony.dtv.tvx",
                "com.tcl.tv",
                "com.hisense.tv",
                "com.xiaomi.mitv.tvplayer",
                "org.dtvkit.inputsource"
            )
            for (pkg in liveTvPackages) {
                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                if (launch != null && tryStartIntent(launch)) return true
            }
        }

        // 3. Common OEM passthrough URIs for HDMI 1..4 and AV (Amlogic / MediaTek / Realtek / Google TV / Sony / TCL)
        val candidateInputIds = when {
            resolvedInput.startsWith("HDMI", ignoreCase = true) -> {
                val portNum = resolvedInput.removePrefix("HDMI").trim().toIntOrNull() ?: 1
                val amlogicHw = portNum + 4
                listOf(
                    "com.droidlogic.tvinput/.services.Hdmi${portNum}InputService/HW$amlogicHw",
                    "com.droidlogic.tvinput/.services.Hdmi${portNum}InputService/HW$portNum",
                    "com.mediatek.tvinput/.hdmi.HDMIInputService/HW$portNum",
                    "com.realtek.tv.tvinput/.hdmi.HdmiInputService/HW$portNum",
                    "com.google.android.tv.btservices/.HdmiInputService/HW$portNum",
                    "com.tcl.tvinput/.hdmi.HDMI${portNum}Service",
                    "com.sony.dtv.tvinput/.hdmi.Hdmi${portNum}Service"
                )
            }
            resolvedInput.equals("AV", ignoreCase = true) -> {
                listOf(
                    "com.droidlogic.tvinput/.services.Av1InputService/HW1",
                    "com.droidlogic.tvinput/.services.AvInputService/HW1",
                    "com.mediatek.tvinput/.composite.CompositeInputService/HW1",
                    "com.realtek.tv.tvinput/.av.AvInputService/HW1"
                )
            }
            else -> emptyList()
        }

        for (candidateId in candidateInputIds) {
            val passthroughUri = TvContract.buildChannelUriForPassthroughInput(candidateId)
            val viewIntent = Intent(Intent.ACTION_VIEW, passthroughUri)
            if (context.packageManager.resolveActivity(viewIntent, 0) != null) {
                if (tryStartIntent(viewIntent)) return true
            }
        }

        // 4. OEM input switch intents with port parameters
        val switchActions = listOf(
            "com.android.tv.action.SWITCH_INPUT",
            "android.media.tv.action.SWITCH_INPUT",
            "android.intent.action.TV_INPUT_BUTTON",
            TvInputManager.ACTION_SETUP_INPUTS
        )
        for (action in switchActions) {
            val intent = Intent(action).apply {
                putExtra("input_label", resolvedInput)
                putExtra("source", resolvedInput)
                if (resolvedInput.startsWith("HDMI", ignoreCase = true)) {
                    val portNum = resolvedInput.removePrefix("HDMI").trim().toIntOrNull() ?: 1
                    putExtra("hdmi_port", portNum)
                }
            }
            if (tryStartIntent(intent)) return true
        }

        if (showFallbackToast) {
            Toast.makeText(context, "Opening $resolvedInput...", Toast.LENGTH_SHORT).show()
        }
        return false
    }
}
