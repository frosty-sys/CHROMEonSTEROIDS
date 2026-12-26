package com.frostysys.chrome.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.frostysys.chrome.model.AiModelBinding
import com.frostysys.chrome.model.BrowserTrigger
import com.frostysys.chrome.model.TriggerStep
import com.frostysys.chrome.model.WebAiApiConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Persistent storage and `.str` / `.stra` import-export helper for Triggers & Steroids AI APIs.
 * Zero pre-populated example triggers are shipped inside the app.
 */
object TriggerStore {
    private const val PREFS_NAME = "chrome_steroids_triggers_v1"
    private const val KEY_TRIGGERS = "triggers_json"
    private const val KEY_AI_APIS = "web_ai_apis_json"

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ── Triggers (.str) ───────────────────────────────────────────────────────────────────────────
    fun loadTriggers(ctx: Context): MutableList<BrowserTrigger> {
        val raw = p(ctx).getString(KEY_TRIGGERS, null).orEmpty()
        if (raw.isBlank()) return mutableListOf()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::triggerFromJson) }.toMutableList()
        }.getOrDefault(mutableListOf())
    }

    fun saveTriggers(ctx: Context, list: List<BrowserTrigger>) {
        val arr = JSONArray()
        list.forEach { arr.put(triggerToJson(it)) }
        p(ctx).edit().putString(KEY_TRIGGERS, arr.toString()).apply()
    }

    fun upsertTrigger(ctx: Context, trigger: BrowserTrigger) {
        val list = loadTriggers(ctx)
        val idx = list.indexOfFirst { it.id == trigger.id }
        if (idx >= 0) list[idx] = trigger else list.add(0, trigger)
        saveTriggers(ctx, list)
    }

    fun deleteTrigger(ctx: Context, id: String) {
        val list = loadTriggers(ctx).filterNot { it.id == id }
        saveTriggers(ctx, list)
    }

    fun findMatchingAutoTriggers(ctx: Context, url: String): List<BrowserTrigger> {
        if (url.isBlank()) return emptyList()
        val lower = url.lowercase(Locale.US)
        return loadTriggers(ctx).filter { t ->
            t.enabled && t.mode == BrowserTrigger.MODE_AUTO && !t.floatingEnabled && matchesUrlPattern(lower, t.urlPattern)
        }
    }

    fun findMatchingFloatingTriggers(ctx: Context, url: String): List<BrowserTrigger> {
        if (url.isBlank()) return emptyList()
        val lower = url.lowercase(Locale.US)
        return loadTriggers(ctx).filter { t ->
            t.enabled && t.floatingEnabled && (
                t.urlPattern.isBlank() || t.urlPattern.trim() == "*" || matchesUrlPattern(lower, t.urlPattern)
            )
        }
    }

    fun matchesUrlPattern(urlLower: String, rawPattern: String): Boolean {
        val pat = rawPattern.trim().lowercase(Locale.US)
        if (pat.isBlank()) return false
        if (pat.contains("*")) {
            val escaped = Regex.escape(pat).replace("\\*", ".*")
            return runCatching { Regex(escaped).containsMatchIn(urlLower) }.getOrDefault(false)
        }
        return urlLower.contains(pat)
    }

    fun maybeApplyUrlRewrite(trigger: BrowserTrigger, url: String): String? {
        if (trigger.rewriteFrom.isBlank()) return null
        val updated = if (trigger.rewriteRegex) {
            runCatching { url.replace(Regex(trigger.rewriteFrom), trigger.rewriteTo) }.getOrNull() ?: return null
        } else {
            if (!url.contains(trigger.rewriteFrom)) return null
            url.replace(trigger.rewriteFrom, trigger.rewriteTo)
        }
        return if (updated != url && (updated.startsWith("http://") || updated.startsWith("https://"))) updated else null
    }

    // ── Web AI API Bridge (.stra) ─────────────────────────────────────────────────────────────────
    fun loadAiApis(ctx: Context): MutableList<WebAiApiConfig> {
        val raw = p(ctx).getString(KEY_AI_APIS, null).orEmpty()
        if (raw.isBlank()) return mutableListOf()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::aiApiFromJson) }.toMutableList()
        }.getOrDefault(mutableListOf())
    }

    fun saveAiApis(ctx: Context, list: List<WebAiApiConfig>) {
        val arr = JSONArray()
        list.forEach { arr.put(aiApiToJson(it)) }
        p(ctx).edit().putString(KEY_AI_APIS, arr.toString()).apply()
    }

    fun upsertAiApi(ctx: Context, config: WebAiApiConfig) {
        val list = loadAiApis(ctx)
        val idx = list.indexOfFirst { it.id == config.id }
        if (idx >= 0) list[idx] = config else list.add(0, config)
        saveAiApis(ctx, list)
    }

    fun deleteAiApi(ctx: Context, id: String) {
        val list = loadAiApis(ctx).filterNot { it.id == id }
        saveAiApis(ctx, list)
    }

    fun getEnabledAiApis(ctx: Context): List<WebAiApiConfig> = loadAiApis(ctx).filter { it.enabled }

    // ── Export & Import (.str / .stra) ────────────────────────────────────────────────────────────
    fun serializeTriggerStr(trigger: BrowserTrigger): String =
        JSONObject().apply {
            put("format", "chrome-on-steroids-trigger")
            put("version", 1)
            put("trigger", triggerToJson(trigger))
        }.toString(2)

    fun serializeAiApiStra(ctx: Context, config: WebAiApiConfig): String =
        JSONObject().apply {
            put("format", "chrome-on-steroids-ai-api")
            put("version", 1)
            put("endpoint", JSONObject().apply {
                put("host", ChromePrefs.getLocalAiServerHost(ctx))
                put("port", ChromePrefs.getLocalAiServerPort(ctx))
                put("apiKey", ChromePrefs.getLocalAiServerKey(ctx))
            })
            put("aiApi", aiApiToJson(config))
        }.toString(2)

    fun serializeAllAiApisStra(ctx: Context): String =
        JSONObject().apply {
            put("format", "chrome-on-steroids-ai-api-bundle")
            put("version", 1)
            put("endpoint", JSONObject().apply {
                put("host", ChromePrefs.getLocalAiServerHost(ctx))
                put("port", ChromePrefs.getLocalAiServerPort(ctx))
                put("apiKey", ChromePrefs.getLocalAiServerKey(ctx))
            })
            put("aiApis", JSONArray().apply { loadAiApis(ctx).forEach { put(aiApiToJson(it)) } })
        }.toString(2)

    sealed class ImportResult {
        data class TriggerImported(val trigger: BrowserTrigger) : ImportResult()
        data class AiApisImported(val count: Int, val firstName: String) : ImportResult()
        data class Error(val message: String) : ImportResult()
    }

    fun importFromUri(ctx: Context, uri: Uri): ImportResult {
        return runCatching {
            val raw = ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty().trim()
            if (raw.isBlank()) return ImportResult.Error("Selected file is empty.")
            val obj = JSONObject(raw)
            val format = obj.optString("format").lowercase(Locale.US)
            when {
                format == "chrome-on-steroids-trigger" || obj.has("trigger") -> {
                    val tObj = obj.optJSONObject("trigger") ?: return ImportResult.Error("Missing trigger object.")
                    val parsed = triggerFromJson(tObj).copy(id = UUID.randomUUID().toString())
                    upsertTrigger(ctx, parsed)
                    ImportResult.TriggerImported(parsed)
                }
                format == "chrome-on-steroids-ai-api" || obj.has("aiApi") -> {
                    applyEndpointIfPresent(ctx, obj.optJSONObject("endpoint"))
                    val aObj = obj.optJSONObject("aiApi") ?: return ImportResult.Error("Missing AI API object.")
                    val parsed = aiApiFromJson(aObj).copy(id = UUID.randomUUID().toString())
                    upsertAiApi(ctx, parsed)
                    ImportResult.AiApisImported(1, parsed.name.ifBlank { parsed.siteUrl })
                }
                format == "chrome-on-steroids-ai-api-bundle" || obj.has("aiApis") -> {
                    applyEndpointIfPresent(ctx, obj.optJSONObject("endpoint"))
                    val arr = obj.optJSONArray("aiApis") ?: JSONArray()
                    var count = 0
                    var first = ""
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val parsed = aiApiFromJson(item).copy(id = UUID.randomUUID().toString())
                        upsertAiApi(ctx, parsed)
                        if (first.isBlank()) first = parsed.name
                        count++
                    }
                    if (count == 0) ImportResult.Error("No valid AI API configs found.")
                    else ImportResult.AiApisImported(count, first.ifBlank { "AI API" })
                }
                // Raw trigger fallback if JSON has steps + name
                obj.has("steps") && obj.has("name") -> {
                    val parsed = triggerFromJson(obj).copy(id = UUID.randomUUID().toString())
                    upsertTrigger(ctx, parsed)
                    ImportResult.TriggerImported(parsed)
                }
                // Raw AI API fallback if JSON has inputSelector + sendSelector
                obj.has("inputSelector") && obj.has("sendSelector") -> {
                    val parsed = aiApiFromJson(obj).copy(id = UUID.randomUUID().toString())
                    upsertAiApi(ctx, parsed)
                    ImportResult.AiApisImported(1, parsed.name.ifBlank { parsed.siteUrl })
                }
                else -> ImportResult.Error("Unrecognized .str / .stra file format.")
            }
        }.getOrElse { ImportResult.Error("Invalid file: ${it.message ?: "parse error"}") }
    }

    private fun applyEndpointIfPresent(ctx: Context, ep: JSONObject?) {
        if (ep == null) return
        val h = ep.optString("host").trim()
        if (h.isNotBlank()) ChromePrefs.setLocalAiServerHost(ctx, h)
        val port = ep.optInt("port", -1)
        if (port in 1024..65535) ChromePrefs.setLocalAiServerPort(ctx, port)
        val key = ep.optString("apiKey").trim()
        if (ep.has("apiKey")) ChromePrefs.setLocalAiServerKey(ctx, key)
    }

    /** Saves a `.str` or `.stra` file directly into the device Downloads directory (API 23–36 safe). */
    fun exportToDownloads(ctx: Context, rawFileName: String, contents: String): Result<String> = runCatching {
        val safeName = rawFileName.replace(Regex("[^a-zA-Z0-9._-]+"), "_").trim('_').ifBlank { "export.str" }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = ctx.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create file in Downloads")
            resolver.openOutputStream(uri)?.use { it.write(contents.toByteArray(Charsets.UTF_8)) }
                ?: throw IllegalStateException("Could not open Downloads output stream")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Downloads/$safeName"
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val out = File(dir, safeName)
            out.writeText(contents, Charsets.UTF_8)
            out.absolutePath
        }
    }

    // ── JSON Mapping ──────────────────────────────────────────────────────────────────────────────
    private fun stepToJson(s: TriggerStep) = JSONObject().apply {
        put("type", s.type)
        put("selector", s.selector)
        put("label", s.label)
        put("value", s.value)
        put("delayMs", s.delayMs)
    }

    private fun stepFromJson(o: JSONObject) = TriggerStep(
        type = o.optString("type", "click"),
        selector = o.optString("selector", ""),
        label = o.optString("label", ""),
        value = o.optString("value", ""),
        delayMs = o.optLong("delayMs", 350L).coerceIn(0L, 10_000L)
    )

    private fun stepsToJson(list: List<TriggerStep>) = JSONArray().apply { list.forEach { put(stepToJson(it)) } }

    private fun stepsFromJson(arr: JSONArray?): List<TriggerStep> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::stepFromJson) }
    }

    fun triggerToJson(t: BrowserTrigger) = JSONObject().apply {
        put("id", t.id)
        put("name", t.name)
        put("mode", t.mode)
        put("urlPattern", t.urlPattern)
        put("startUrl", t.startUrl)
        put("rewriteFrom", t.rewriteFrom)
        put("rewriteTo", t.rewriteTo)
        put("rewriteRegex", t.rewriteRegex)
        put("enabled", t.enabled)
        put("steps", stepsToJson(t.steps))
        put("createdAtMs", t.createdAtMs)
        put("floatingEnabled", t.floatingEnabled)
        put("floatingIcon", t.floatingIcon)
        put("floatingTargetUrl", t.floatingTargetUrl)
        put("floatingOpenMode", t.floatingOpenMode)
    }

    fun triggerFromJson(o: JSONObject) = BrowserTrigger(
        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
        name = o.optString("name", "Trigger"),
        mode = o.optString("mode", BrowserTrigger.MODE_MANUAL).ifBlank { BrowserTrigger.MODE_MANUAL },
        urlPattern = o.optString("urlPattern", ""),
        startUrl = o.optString("startUrl", ""),
        rewriteFrom = o.optString("rewriteFrom", ""),
        rewriteTo = o.optString("rewriteTo", ""),
        rewriteRegex = o.optBoolean("rewriteRegex", false),
        enabled = o.optBoolean("enabled", true),
        steps = stepsFromJson(o.optJSONArray("steps")),
        createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
        floatingEnabled = o.optBoolean("floatingEnabled", false),
        floatingIcon = o.optString("floatingIcon", "bolt").ifBlank { "bolt" },
        floatingTargetUrl = o.optString("floatingTargetUrl", ""),
        floatingOpenMode = o.optString("floatingOpenMode", BrowserTrigger.OPEN_NEW_TAB_SWITCH).ifBlank { BrowserTrigger.OPEN_NEW_TAB_SWITCH }
    )

    fun aiApiToJson(c: WebAiApiConfig) = JSONObject().apply {
        put("id", c.id)
        put("name", c.name)
        put("siteUrl", c.siteUrl)
        put("enabled", c.enabled)
        put("runInBackground", c.runInBackground)
        put("openNewChatEachRequest", c.openNewChatEachRequest)
        put("inputSelector", c.inputSelector)
        put("sendSelector", c.sendSelector)
        put("stopSelector", c.stopSelector)
        put("copySelector", c.copySelector)
        put("newChatSteps", stepsToJson(c.newChatSteps))
        put("models", JSONArray().apply {
            c.models.forEach { m ->
                put(JSONObject().apply {
                    put("apiName", m.apiName)
                    put("dropdownSelector", m.dropdownSelector)
                    put("optionSelector", m.optionSelector)
                    put("optionLabel", m.optionLabel)
                })
            }
        })
        put("createdAtMs", c.createdAtMs)
    }

    fun aiApiFromJson(o: JSONObject): WebAiApiConfig {
        val mArr = o.optJSONArray("models")
        val models = if (mArr == null) emptyList() else (0 until mArr.length()).mapNotNull { i ->
            val m = mArr.optJSONObject(i) ?: return@mapNotNull null
            val name = m.optString("apiName").trim()
            if (name.isBlank()) null else AiModelBinding(
                apiName = name,
                dropdownSelector = m.optString("dropdownSelector", ""),
                optionSelector = m.optString("optionSelector", ""),
                optionLabel = m.optString("optionLabel", "")
            )
        }
        return WebAiApiConfig(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = o.optString("name", "Web AI API"),
            siteUrl = o.optString("siteUrl", ""),
            enabled = o.optBoolean("enabled", true),
            runInBackground = o.optBoolean("runInBackground", true),
            openNewChatEachRequest = o.optBoolean("openNewChatEachRequest", false),
            inputSelector = o.optString("inputSelector", ""),
            sendSelector = o.optString("sendSelector", ""),
            stopSelector = o.optString("stopSelector", ""),
            copySelector = o.optString("copySelector", ""),
            newChatSteps = stepsFromJson(o.optJSONArray("newChatSteps")),
            models = models,
            createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
        )
    }
}
