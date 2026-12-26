package com.frostysys.chrome.ai

import android.content.Context
import com.frostysys.BuildConfig
import com.frostysys.chrome.data.TriggerStore
import com.frostysys.chrome.util.KeystoreCrypto
import com.frostysys.chrome.util.NetworkPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

data class AiProviderOption(
    val id: String,
    val displayName: String,
    val shortLabel: String
)

data class AiModelSpec(
    val id: String,
    val displayName: String,
    val provider: String, // kilo, ovh, pollinations, aihorde, sandbase, gemini, custom_openai
    val openAiModelId: String = id,
    val baseReliability: Int = 75
)

data class AiModelMetric(
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val consecutiveFailures: Int = 0,
    val avgLatencyMs: Long = 0L,
    val ewmaRate: Double = 0.0,
    val cooldownUntilMs: Long = 0L
)

data class AiGenerationOutcome(
    val text: String,
    val modelName: String,
    val provider: String,
    val latencyMs: Long,
    val reliability: Int
)

data class AiUsageLog(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long = System.currentTimeMillis(),
    val provider: String,
    val modelName: String,
    val promptSnippet: String,
    val latencyMs: Long,
    val success: Boolean,
    val attempts: Int
)

private class ProviderHttpException(
    val provider: String,
    val httpCode: Int,
    message: String
) : IllegalStateException(message) {
    val isRateLimited get() = httpCode == 429
    val isModelNotFound get() = httpCode == 400 || httpCode == 404
}

/**
 * Multi-provider free AI routing engine for Chrome on Steroids.
 * Zero developer API keys hardcoded. Works keyless out of the box using:
 *   Kilo Gateway -> OVHcloud AI -> Pollinations.ai -> AI Horde
 * With optional encrypted BYOK overrides for Sandbase, Google Gemini, or Custom OpenAI endpoints.
 */
object SteroidsAiRouter {
    private const val PREFS_NAME = "steroids_ai_router_prefs"
    private const val KEY_DISABLED_PROVIDERS = "disabled_providers"
    private const val KEY_METRICS_JSON = "model_metrics_v1"
    private const val KEY_LOGS_JSON = "usage_logs_v1"
    private const val KEY_SINGLE_MODEL_OVERRIDE = "single_model_override"

    private const val KEY_SANDBASE_API_KEY = "sandbase_api_key"
    private const val KEY_SANDBASE_MODELS = "sandbase_models_json"

    private const val KEY_GEMINI_ENABLED = "gemini_enabled"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_GEMINI_MODEL = "gemini_model"
    private const val KEY_GEMINI_MODELS = "gemini_models_json"

    private const val KEY_CUSTOM_ENDPOINT = "custom_openai_endpoint"
    private const val KEY_CUSTOM_API_KEY = "custom_openai_api_key"
    private const val KEY_CUSTOM_MODELS = "custom_openai_models_json"

    const val GOOGLE_NATIVE_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    const val SANDBASE_BASE_URL = "https://api.sandbase.ai/v1"
    const val SANDBASE_DEFAULT_MODEL = "alibaba/qwen3.7-flash"
    private const val LIVE_CATALOG_TTL_MS = 30 * 60_000L

    private val warmupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val kiloRefreshing = AtomicBoolean(false)
    private val ovhRefreshing = AtomicBoolean(false)
    private val pollRefreshing = AtomicBoolean(false)
    private val hordeRefreshing = AtomicBoolean(false)

    @Volatile private var cachedKiloIds: List<String> = emptyList()
    @Volatile private var cachedKiloAt: Long = 0L
    @Volatile private var cachedOvhIds: List<String> = emptyList()
    @Volatile private var cachedOvhAt: Long = 0L
    @Volatile private var cachedPollIds: List<String> = emptyList()
    @Volatile private var cachedPollAt: Long = 0L
    @Volatile private var cachedHordeIds: List<String> = emptyList()
    @Volatile private var cachedHordeAt: Long = 0L

    val FREE_PROVIDERS = listOf(
        AiProviderOption("kilo", "Kilo Gateway", "Kilo"),
        AiProviderOption("ovh", "OVHcloud AI", "OVHcloud"),
        AiProviderOption("pollinations", "Pollinations.ai", "Pollinations"),
        AiProviderOption("aihorde", "AI Horde", "AI Horde")
    )

    val DEFAULT_GEMINI_MODELS = listOf(
        AiModelSpec("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite", "gemini", "gemini-2.5-flash-lite", 96),
        AiModelSpec("gemini-2.5-flash", "Gemini 2.5 Flash", "gemini", "gemini-2.5-flash", 95),
        AiModelSpec("gemini-2.0-flash", "Gemini 2.0 Flash", "gemini", "gemini-2.0-flash", 93)
    )

    val FREE_CATALOG = listOf(
        // Tier 1: Kilo Gateway (fast anonymous free tier)
        AiModelSpec("kilo-auto", "Kilo Auto", "kilo", "kilo-auto/free", 94),
        AiModelSpec("nemotron-3-nano", "Nemotron 3 Nano", "kilo", "nvidia/nemotron-3-nano-30b-a3b:free", 91),
        AiModelSpec("qwen3-coder-free", "Qwen3 Coder", "kilo", "qwen/qwen3-coder:free", 89),
        // Tier 2: OVHcloud AI (free 2 RPM fallback)
        AiModelSpec("qwen3.5-9b", "Qwen3.5 9B", "ovh", "Qwen3.5-9B", 79),
        AiModelSpec("llama-3.3-70b", "Llama 3.3 70B", "ovh", "Meta-Llama-3_3-70B-Instruct", 78),
        AiModelSpec("mistral-small-3.2", "Mistral Small 3.2", "ovh", "Mistral-Small-3.2-24B-Instruct-2506", 76),
        AiModelSpec("gpt-oss-20b", "GPT Oss 20B", "ovh", "gpt-oss-20b", 74),
        // Tier 3: Pollinations.ai keyless
        AiModelSpec("pollinations-openai", "Pollinations OpenAI", "pollinations", "openai", 74),
        AiModelSpec("pollinations-openai-fast", "Pollinations Fast", "pollinations", "openai-fast", 73),
        AiModelSpec("pollinations-deepseek", "Pollinations DeepSeek", "pollinations", "deepseek", 71),
        AiModelSpec("pollinations-mistral", "Pollinations Mistral", "pollinations", "mistral", 69),
        // Tier 4: AI Horde volunteer cluster
        AiModelSpec("aihorde-default", "AI Horde Cluster", "aihorde", "aihorde", 60)
    )

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun preWarmProviderCatalogs(ctx: Context) {
        val app = ctx.applicationContext
        warmupScope.launch {
            if (isProviderEnabled(app, "kilo")) refreshKiloAsync()
            if (isProviderEnabled(app, "ovh")) refreshOvhAsync()
            if (isProviderEnabled(app, "pollinations")) refreshPollinationsAsync()
            if (isProviderEnabled(app, "aihorde")) refreshHordeAsync()
        }
    }

    // ── Provider Toggles & BYOK Storage ───────────────────────────────────────────────────────
    fun isProviderEnabled(ctx: Context, id: String): Boolean =
        id !in p(ctx).getStringSet(KEY_DISABLED_PROVIDERS, emptySet()).orEmpty()

    fun setProviderEnabled(ctx: Context, id: String, enabled: Boolean) {
        val set = p(ctx).getStringSet(KEY_DISABLED_PROVIDERS, emptySet()).orEmpty().toMutableSet()
        if (enabled) set.remove(id) else set.add(id)
        p(ctx).edit().putStringSet(KEY_DISABLED_PROVIDERS, set).apply()
    }

    fun getSandbaseKey(ctx: Context): String = KeystoreCrypto.getDecryptedOrMigrate(ctx, p(ctx), KEY_SANDBASE_API_KEY)
    fun saveSandbaseKey(ctx: Context, key: String, models: List<AiModelSpec>? = null) {
        val ed = p(ctx).edit()
        KeystoreCrypto.putEncrypted(ctx, ed, KEY_SANDBASE_API_KEY, key)
        if (key.isBlank()) {
            ed.remove(KEY_SANDBASE_MODELS)
        } else if (models != null) {
            ed.putString(KEY_SANDBASE_MODELS, serializeModels(models))
        }
        ed.apply()
    }
    fun getSandbaseModels(ctx: Context): List<AiModelSpec> {
        val parsed = deserializeModels(p(ctx).getString(KEY_SANDBASE_MODELS, "").orEmpty())
        val def = AiModelSpec("sandbase:$SANDBASE_DEFAULT_MODEL", "Qwen3.7 Flash", "sandbase", SANDBASE_DEFAULT_MODEL, 95)
        return listOf(def) + parsed.filterNot { it.openAiModelId.equals(SANDBASE_DEFAULT_MODEL, true) }
    }

    fun isGeminiEnabled(ctx: Context): Boolean = p(ctx).getBoolean(KEY_GEMINI_ENABLED, false) && getGeminiKey(ctx).isNotBlank()
    fun setGeminiEnabled(ctx: Context, enabled: Boolean) = p(ctx).edit().putBoolean(KEY_GEMINI_ENABLED, enabled).apply()
    fun getGeminiKey(ctx: Context): String = KeystoreCrypto.getDecryptedOrMigrate(ctx, p(ctx), KEY_GEMINI_API_KEY)
    fun saveGeminiKey(ctx: Context, key: String, autoEnable: Boolean = true) {
        val ed = p(ctx).edit()
        KeystoreCrypto.putEncrypted(ctx, ed, KEY_GEMINI_API_KEY, key)
        ed.putBoolean(KEY_GEMINI_ENABLED, autoEnable && key.isNotBlank())
        ed.apply()
    }
    fun getSelectedGeminiModel(ctx: Context): String =
        p(ctx).getString(KEY_GEMINI_MODEL, "gemini-2.5-flash-lite") ?: "gemini-2.5-flash-lite"
    fun setSelectedGeminiModel(ctx: Context, modelId: String) =
        p(ctx).edit().putString(KEY_GEMINI_MODEL, modelId.trim()).apply()
    fun getGeminiModels(ctx: Context): List<AiModelSpec> =
        deserializeModels(p(ctx).getString(KEY_GEMINI_MODELS, "").orEmpty()).ifEmpty { DEFAULT_GEMINI_MODELS }
    fun saveGeminiModels(ctx: Context, list: List<AiModelSpec>) {
        if (list.isNotEmpty()) p(ctx).edit().putString(KEY_GEMINI_MODELS, serializeModels(list)).apply()
    }

    fun getCustomEndpoint(ctx: Context): String = p(ctx).getString(KEY_CUSTOM_ENDPOINT, "").orEmpty().trim()
    fun getCustomApiKey(ctx: Context): String = KeystoreCrypto.getDecryptedOrMigrate(ctx, p(ctx), KEY_CUSTOM_API_KEY)
    fun getCustomModels(ctx: Context): List<AiModelSpec> = deserializeModels(p(ctx).getString(KEY_CUSTOM_MODELS, "").orEmpty())
    fun isCustomConfigured(ctx: Context): Boolean = getCustomEndpoint(ctx).isNotBlank() && getCustomModels(ctx).isNotEmpty()
    fun saveCustomOpenAi(ctx: Context, endpoint: String, apiKey: String, modelIds: List<String>) {
        val base = normalizeBaseUrl(endpoint)
        val ed = p(ctx).edit()
        if (base.isBlank() || modelIds.isEmpty()) {
            ed.putString(KEY_CUSTOM_ENDPOINT, "").putString(KEY_CUSTOM_API_KEY, "").remove(KEY_CUSTOM_MODELS)
        } else {
            require(NetworkPolicy.isHttpsOrPrivateLanUrl(base)) {
                "Use https:// for public endpoints (http:// allowed only on private LAN hosts)."
            }
            val specs = modelIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().map {
                AiModelSpec("custom_openai:$it", it, "custom_openai", it, 88)
            }
            ed.putString(KEY_CUSTOM_ENDPOINT, base).putString(KEY_CUSTOM_MODELS, serializeModels(specs))
            KeystoreCrypto.putEncrypted(ctx, ed, KEY_CUSTOM_API_KEY, apiKey)
        }
        ed.apply()
    }

    fun getSingleModelOverride(ctx: Context): String = p(ctx).getString(KEY_SINGLE_MODEL_OVERRIDE, "").orEmpty()
    fun setSingleModelOverride(ctx: Context, modelId: String?) = p(ctx).edit().putString(KEY_SINGLE_MODEL_OVERRIDE, modelId.orEmpty().trim()).apply()

    fun getStraModels(ctx: Context): List<AiModelSpec> {
        val out = mutableListOf<AiModelSpec>()
        TriggerStore.getEnabledAiApis(ctx).forEach { cfg ->
            if (cfg.models.isEmpty()) {
                val slug = LocalOpenAiServer.slug(cfg.name)
                out.add(AiModelSpec("stra:${cfg.id}:$slug", cfg.name.ifBlank { "Web AI" }, "stra_local", slug, 92))
            } else {
                cfg.models.forEach { m ->
                    out.add(AiModelSpec("stra:${cfg.id}:${m.apiName}", "${cfg.name} · ${m.apiName}", "stra_local", m.apiName, 92))
                }
            }
        }
        return out
    }

    fun getActiveRoutingSummary(ctx: Context): String {
        val override = getSingleModelOverride(ctx)
        if (override.isNotBlank()) return "Pinned: ${override.substringAfterLast(":")}"
        if (isGeminiEnabled(ctx)) return "Gemini · ${getSelectedGeminiModel(ctx)}"
        if (getSandbaseKey(ctx).isNotBlank()) return "Sandbase + Free Router"
        if (isCustomConfigured(ctx)) return "Custom OpenAI + Free Router"
        val straCount = getStraModels(ctx).size
        val enabledCount = FREE_PROVIDERS.count { isProviderEnabled(ctx, it.id) }
        return if (straCount > 0) "Auto-Router ($enabledCount free + $straCount AI API)" else "Free Auto-Router ($enabledCount providers)"
    }

    // ── Dynamic Model Fetching ────────────────────────────────────────────────────────────────
    suspend fun fetchGeminiModels(apiKey: String): Result<List<AiModelSpec>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = apiKey.trim()
            require(clean.isNotBlank()) { "Enter a Gemini API key first." }
            val url = "$GOOGLE_NATIVE_BASE_URL/models?key=${URLEncoder.encode(clean, "UTF-8")}"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000; readTimeout = 12_000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Gemini HTTP $code: ${body.take(120)}")
            val arr = JSONObject(body).optJSONArray("models") ?: JSONArray()
            val out = mutableListOf<AiModelSpec>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val methods = o.optJSONArray("supportedGenerationMethods")
                val canGen = methods == null || (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                if (!canGen) continue
                val id = o.optString("name").removePrefix("models/").trim()
                if (id.isNotBlank()) out.add(AiModelSpec(id, o.optString("displayName").ifBlank { id }, "gemini", id, 94))
            }
            out.ifEmpty { throw IllegalStateException("No compatible Gemini models returned.") }
        }
    }

    suspend fun fetchSandbaseModels(apiKey: String): Result<List<AiModelSpec>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = apiKey.trim()
            require(clean.isNotBlank()) { "Enter a Sandbase API key first." }
            val conn = (URL("$SANDBASE_BASE_URL/models").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000; readTimeout = 12_000
                setRequestProperty("Authorization", "Bearer $clean")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Sandbase HTTP $code: ${body.take(120)}")
            val arr = JSONObject(body).optJSONArray("data") ?: JSONArray()
            val out = mutableListOf<AiModelSpec>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                if (id.isNotBlank()) out.add(AiModelSpec("sandbase:$id", o.optString("name").ifBlank { id }, "sandbase", id, 86))
            }
            out
        }
    }

    suspend fun fetchCustomModels(endpoint: String, apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(endpoint)
            require(NetworkPolicy.isHttpsOrPrivateLanUrl(base)) {
                "Use https:// for public endpoints (http:// allowed only on private LAN hosts)."
            }
            val conn = (URL("$base/models").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000; readTimeout = 12_000
                setRequestProperty("Accept", "application/json")
                if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Endpoint HTTP $code: ${body.take(120)}")
            val root = JSONObject(body)
            val arr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
            val ids = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                val id = when (item) {
                    is JSONObject -> item.optString("id").ifBlank { item.optString("name") }.trim()
                    is String -> item.trim()
                    else -> ""
                }
                if (id.isNotBlank() && id !in ids) ids.add(id)
            }
            ids.ifEmpty { throw IllegalStateException("No models returned from $base/models") }
        }
    }

    // ── Main Chat Generation with Smart Routing & Fallback ────────────────────────────────────
    suspend fun generate(
        ctx: Context,
        systemPrompt: String,
        userPrompt: String,
        temperature: Float = 0.6f
    ): Result<AiGenerationOutcome> = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        val override = getSingleModelOverride(app)
        val allCandidates = buildCandidateList(app, override)
        if (allCandidates.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("All AI providers are disabled. Enable at least one in Settings → Steroids in Chrome."))
        }

        val metrics = loadMetrics(app)
        val now = System.currentTimeMillis()
        val ordered = if (override.isNotBlank()) allCandidates else allCandidates.sortedByDescending { spec ->
            scoreModel(spec, metrics[spec.id], now)
        }

        var lastErr: Exception? = null
        var attempts = 0
        for (spec in ordered) {
            attempts++
            val t0 = System.currentTimeMillis()
            try {
                val text = when (spec.provider) {
                    "stra_local" -> callStraLocal(app, spec, "$systemPrompt\n\n$userPrompt")
                    "gemini" -> callGemini(getGeminiKey(app), spec.openAiModelId, "$systemPrompt\n\n$userPrompt", temperature)
                    "sandbase" -> callOpenAiCompatible(SANDBASE_BASE_URL, getSandbaseKey(app), "sandbase", spec.openAiModelId, systemPrompt, userPrompt, temperature)
                    "custom_openai" -> callOpenAiCompatible(getCustomEndpoint(app), getCustomApiKey(app), "custom_openai", spec.openAiModelId, systemPrompt, userPrompt, temperature)
                    "kilo" -> callKilo(spec, systemPrompt, userPrompt, temperature)
                    "ovh" -> callOvh(spec, systemPrompt, userPrompt, temperature)
                    "pollinations" -> callPollinations(spec, systemPrompt, userPrompt, temperature)
                    "aihorde" -> callAiHorde("$systemPrompt\n\n$userPrompt")
                    else -> throw IllegalStateException("Unknown provider: ${spec.provider}")
                }
                val lat = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                val newRel = recordResult(app, spec, true, lat, false)
                appendLog(app, AiUsageLog(provider = spec.provider, modelName = spec.displayName, promptSnippet = userPrompt.take(70), latencyMs = lat, success = true, attempts = attempts))
                return@withContext Result.success(
                    AiGenerationOutcome(
                        text = text,
                        modelName = spec.displayName,
                        provider = prettyProvider(spec.provider),
                        latencyMs = lat,
                        reliability = newRel
                    )
                )
            } catch (e: Exception) {
                val lat = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                val rateLimited = e is ProviderHttpException && e.isRateLimited
                recordResult(app, spec, false, lat, rateLimited)
                lastErr = e
            }
        }
        appendLog(app, AiUsageLog(provider = "router", modelName = "All failed", promptSnippet = userPrompt.take(70), latencyMs = 0L, success = false, attempts = attempts))
        Result.failure(lastErr ?: IllegalStateException("No AI provider responded. Check your internet connection or API keys."))
    }

    private fun buildCandidateList(ctx: Context, overrideId: String): List<AiModelSpec> {
        val pool = mutableListOf<AiModelSpec>()
        val stra = getStraModels(ctx)
        if (overrideId.startsWith("stra:")) {
            val hit = stra.firstOrNull { it.id == overrideId }
            if (hit != null) return listOf(hit)
        }
        if (getGeminiKey(ctx).isNotBlank() && isGeminiEnabled(ctx)) {
            val selId = getSelectedGeminiModel(ctx)
            pool.add(AiModelSpec(selId, selId, "gemini", selId, 98))
        }
        if (getSandbaseKey(ctx).isNotBlank() && isProviderEnabled(ctx, "sandbase")) {
            pool.addAll(getSandbaseModels(ctx).take(2))
        }
        if (isCustomConfigured(ctx) && isProviderEnabled(ctx, "custom_openai")) {
            pool.addAll(getCustomModels(ctx).take(2))
        }
        pool.addAll(stra)
        FREE_CATALOG.filter { isProviderEnabled(ctx, it.provider) }.forEach { pool.add(it) }
        if (overrideId.isNotBlank()) {
            val hit = pool.firstOrNull { it.id == overrideId }
            if (hit != null) return listOf(hit)
        }
        return pool
    }

    private suspend fun callStraLocal(ctx: Context, spec: AiModelSpec, combinedPrompt: String): String {
        val parts = spec.id.split(":", limit = 3)
        val cfgId = parts.getOrNull(1).orEmpty()
        val cfg = TriggerStore.getEnabledAiApis(ctx).firstOrNull { it.id == cfgId }
            ?: throw IllegalStateException("AI API config is disabled or removed.")
        return WebAutomationEngine.runWebAiCompletion(ctx, cfg, spec.openAiModelId, combinedPrompt)
            .getOrThrow()
    }

    private fun scoreModel(spec: AiModelSpec, m: AiModelMetric?, now: Long): Double {
        if (m == null) return spec.baseReliability.toDouble()
        val cooledDownPenalty = if (m.cooldownUntilMs > now) -60.0 else 0.0
        val total = m.successCount + m.failureCount
        val empirical = if (total == 0) spec.baseReliability.toDouble() else ((m.successCount + 2.0 * (spec.baseReliability / 100.0)) / (total + 2.0)) * 100.0
        val speedBonus = if (m.avgLatencyMs in 1..3000) 6.0 else if (m.avgLatencyMs > 12000) -8.0 else 0.0
        return empirical + speedBonus + cooledDownPenalty
    }

    // ── Provider HTTP Implementations ─────────────────────────────────────────────────────────
    private fun callKilo(spec: AiModelSpec, systemPrompt: String, userPrompt: String, temp: Float): String {
        val modelId = resolveKiloModel(spec)
        return callOpenAiCompatible(
            baseUrl = "https://api.kilo.ai/api/gateway",
            apiKey = "anonymous",
            providerId = "kilo",
            modelId = modelId,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            temp = temp,
            extraHeaders = mapOf("HTTP-Referer" to "https://chromeonsteroids.app", "X-Title" to "Chrome on Steroids")
        )
    }

    private fun callOvh(spec: AiModelSpec, systemPrompt: String, userPrompt: String, temp: Float): String {
        val live = cachedOvhIds
        val modelId = live.firstOrNull { it.equals(spec.openAiModelId, true) }
            ?: live.firstOrNull { !it.contains("guard", true) }
            ?: spec.openAiModelId
        return callOpenAiCompatible(
            baseUrl = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1",
            apiKey = "",
            providerId = "ovh",
            modelId = modelId,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            temp = temp
        )
    }

    private fun callPollinations(spec: AiModelSpec, systemPrompt: String, userPrompt: String, temp: Float): String {
        val modelId = if (cachedPollIds.isNotEmpty() && spec.openAiModelId !in cachedPollIds) "openai" else spec.openAiModelId
        val conn = (URL("https://text.pollinations.ai/openai").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5_000
            readTimeout = 16_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ChromeOnSteroids/${BuildConfig.VERSION_NAME}")
        }
        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", buildMessages(systemPrompt, userPrompt))
            put("temperature", temp.toDouble())
            put("private", true)
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()); it.flush() }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw ProviderHttpException("pollinations", code, "Pollinations HTTP $code: ${body.take(160)}")
        return extractOpenAiText(body)
    }

    private suspend fun callAiHorde(combinedPrompt: String): String {
        val clamped = if (combinedPrompt.length > 5000) combinedPrompt.take(2000) + "\n...\n" + combinedPrompt.takeLast(2800) else combinedPrompt
        val conn = (URL("https://aihorde.net/api/v2/generate/text/async").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6_000
            readTimeout = 10_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("apikey", "0000000000")
            setRequestProperty("Client-Agent", "ChromeOnSteroids:${BuildConfig.VERSION_NAME}:android")
        }
        val payload = JSONObject().apply {
            put("prompt", clamped)
            put("trusted_workers", false)
            put("slow_workers", true)
            put("params", JSONObject().put("max_length", 384).put("max_context_length", 4096).put("temperature", 0.4))
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()); it.flush() }
        val code = conn.responseCode
        val initBody = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw ProviderHttpException("aihorde", code, "AI Horde HTTP $code")
        val jobId = JSONObject(initBody).optString("id")
        if (jobId.isBlank()) throw IllegalStateException("AI Horde missing job ID")
        repeat(12) {
            delay(1_250L)
            val poll = (URL("https://aihorde.net/api/v2/generate/text/status/$jobId").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000; readTimeout = 5_000
                setRequestProperty("Client-Agent", "ChromeOnSteroids:${BuildConfig.VERSION_NAME}:android")
            }
            if (poll.responseCode in 200..299) {
                val json = JSONObject(poll.inputStream.bufferedReader().use { it.readText() })
                if (json.optBoolean("done", false)) {
                    val text = json.optJSONArray("generations")?.optJSONObject(0)?.optString("text", "")?.trim().orEmpty()
                    if (text.isNotEmpty()) return text
                }
                if (json.optBoolean("faulted", false) || !json.optBoolean("is_possible", true)) {
                    throw IllegalStateException("AI Horde worker unavailable")
                }
            }
        }
        throw IllegalStateException("AI Horde queue timeout")
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        providerId: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        temp: Float,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val conn = (URL("$cleanBase/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ChromeOnSteroids/${BuildConfig.VERSION_NAME}")
            if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", buildMessages(systemPrompt, userPrompt))
            put("temperature", temp.toDouble())
            put("max_tokens", 1400)
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()); it.flush() }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw ProviderHttpException(providerId, code, "$providerId HTTP $code ($modelId): ${body.take(180)}")
        return extractOpenAiText(body)
    }

    private fun callGemini(apiKey: String, modelId: String, prompt: String, temp: Float): String {
        val url = "$GOOGLE_NATIVE_BASE_URL/models/$modelId:generateContent?key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            put("generationConfig", JSONObject().put("temperature", temp.toDouble()))
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()); it.flush() }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw ProviderHttpException("gemini", code, "Gemini HTTP $code: ${body.take(180)}")
        val text = JSONObject(body)
            .optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text", "")
            ?.trim()
            .orEmpty()
        if (text.isBlank()) throw IllegalStateException("Empty Gemini response")
        return text
    }

    private fun buildMessages(systemPrompt: String, userPrompt: String): JSONArray = JSONArray().apply {
        if (systemPrompt.isNotBlank()) put(JSONObject().put("role", "system").put("content", systemPrompt))
        put(JSONObject().put("role", "user").put("content", userPrompt))
    }

    private fun extractOpenAiText(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) {
            val json = JSONObject(trimmed)
            json.optJSONObject("error")?.let { throw IllegalStateException(it.optString("message", it.toString()).take(180)) }
            val first = json.optJSONArray("choices")?.optJSONObject(0)
            val msg = first?.optJSONObject("message")
            val content = msg?.optString("content", "")?.trim().orEmpty()
            val cleaned = if (content.isNotBlank() && !content.equals("null", true)) {
                stripThink(content)
            } else {
                val reasoning = msg?.optString("reasoning_content", "")?.trim().orEmpty()
                if (reasoning.isNotBlank()) stripThink(reasoning) else first?.optString("text", "")?.trim().orEmpty()
            }
            if (cleaned.isNotBlank()) return cleaned
        } else if (trimmed.isNotEmpty() && !trimmed.startsWith("<")) {
            return stripThink(trimmed)
        }
        throw IllegalStateException("Empty AI completion response")
    }

    private fun stripThink(s: String): String {
        val cleaned = s.replace(Regex("(?s)<think>.*?</think>"), "").trim()
        return cleaned.ifBlank { s.replace("<think>", "").replace("</think>", "").trim() }
    }

    private fun resolveKiloModel(spec: AiModelSpec): String {
        if (spec.id == "kilo-auto") return "kilo-auto/free"
        val live = cachedKiloIds
        if (live.isNotEmpty()) {
            live.firstOrNull { it.equals(spec.openAiModelId, true) }?.let { return it }
            live.firstOrNull { it.contains("kilo-auto", true) }?.let { return it }
            return live.first()
        }
        return spec.openAiModelId
    }

    // ── Background Catalog Warmup ─────────────────────────────────────────────────────────────
    private fun refreshKiloAsync() {
        if (System.currentTimeMillis() - cachedKiloAt < LIVE_CATALOG_TTL_MS && cachedKiloAt > 0L) return
        if (!kiloRefreshing.compareAndSet(false, true)) return
        warmupScope.launch {
            try {
                val conn = (URL("https://api.kilo.ai/api/gateway/models").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3_500; readTimeout = 4_000
                    setRequestProperty("Authorization", "Bearer anonymous")
                }
                if (conn.responseCode in 200..299) {
                    val data = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optJSONArray("data")
                    val ids = mutableListOf<String>()
                    if (data != null) for (i in 0 until data.length()) {
                        val o = data.optJSONObject(i) ?: continue
                        val id = o.optString("id").trim()
                        if (id.contains(":free", true) || id == "kilo-auto/free" || id.endsWith("/free", true)) ids.add(id)
                    }
                    if (ids.isNotEmpty()) cachedKiloIds = ids.distinct()
                }
            } catch (_: Exception) {
            } finally {
                cachedKiloAt = System.currentTimeMillis()
                kiloRefreshing.set(false)
            }
        }
    }

    private fun refreshOvhAsync() {
        if (System.currentTimeMillis() - cachedOvhAt < LIVE_CATALOG_TTL_MS && cachedOvhAt > 0L) return
        if (!ovhRefreshing.compareAndSet(false, true)) return
        warmupScope.launch {
            try {
                val conn = (URL("https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/models").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3_500; readTimeout = 4_000
                }
                if (conn.responseCode in 200..299) {
                    val data = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optJSONArray("data")
                    val ids = mutableListOf<String>()
                    if (data != null) for (i in 0 until data.length()) {
                        val id = data.optJSONObject(i)?.optString("id").orEmpty().trim()
                        val l = id.lowercase(Locale.US)
                        if (id.isNotBlank() && !l.contains("whisper") && !l.contains("embed") && !l.contains("rerank")) ids.add(id)
                    }
                    if (ids.isNotEmpty()) cachedOvhIds = ids.distinct()
                }
            } catch (_: Exception) {
            } finally {
                cachedOvhAt = System.currentTimeMillis()
                ovhRefreshing.set(false)
            }
        }
    }

    private fun refreshPollinationsAsync() {
        if (System.currentTimeMillis() - cachedPollAt < LIVE_CATALOG_TTL_MS && cachedPollAt > 0L) return
        if (!pollRefreshing.compareAndSet(false, true)) return
        warmupScope.launch {
            try {
                val conn = (URL("https://text.pollinations.ai/models").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3_500; readTimeout = 4_000
                }
                if (conn.responseCode in 200..299) {
                    val raw = conn.inputStream.bufferedReader().use { it.readText() }.trim()
                    val arr = if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw).optJSONArray("data")
                    val ids = mutableListOf<String>()
                    if (arr != null) for (i in 0 until arr.length()) {
                        val n = arr.optJSONObject(i)?.optString("name", arr.optJSONObject(i)?.optString("id", "")).orEmpty().trim()
                        if (n.isNotBlank()) ids.add(n)
                    }
                    if (ids.isNotEmpty()) cachedPollIds = ids.distinct()
                }
            } catch (_: Exception) {
            } finally {
                cachedPollAt = System.currentTimeMillis()
                pollRefreshing.set(false)
            }
        }
    }

    private fun refreshHordeAsync() {
        if (System.currentTimeMillis() - cachedHordeAt < LIVE_CATALOG_TTL_MS && cachedHordeAt > 0L) return
        if (!hordeRefreshing.compareAndSet(false, true)) return
        warmupScope.launch {
            try {
                val conn = (URL("https://aihorde.net/api/v2/status/models?type=text").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3_500; readTimeout = 4_000
                    setRequestProperty("Client-Agent", "ChromeOnSteroids:${BuildConfig.VERSION_NAME}:android")
                }
                if (conn.responseCode in 200..299) {
                    val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                    val ids = mutableListOf<String>()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val n = o.optString("name").trim()
                        if (n.isNotBlank() && o.optInt("count", 0) > 0) ids.add(n)
                    }
                    if (ids.isNotEmpty()) cachedHordeIds = ids.distinct()
                }
            } catch (_: Exception) {
            } finally {
                cachedHordeAt = System.currentTimeMillis()
                hordeRefreshing.set(false)
            }
        }
    }

    // ── Metrics & Usage Logs ──────────────────────────────────────────────────────────────────
    private fun loadMetrics(ctx: Context): MutableMap<String, AiModelMetric> {
        val raw = p(ctx).getString(KEY_METRICS_JSON, null) ?: return mutableMapOf()
        val out = mutableMapOf<String, AiModelMetric>()
        runCatching {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val m = obj.optJSONObject(k) ?: continue
                out[k] = AiModelMetric(
                    successCount = m.optInt("s"),
                    failureCount = m.optInt("f"),
                    consecutiveFailures = m.optInt("cf"),
                    avgLatencyMs = m.optLong("lat"),
                    ewmaRate = m.optDouble("ewma", 0.0),
                    cooldownUntilMs = m.optLong("cd", 0L)
                )
            }
        }
        return out
    }

    private fun recordResult(ctx: Context, spec: AiModelSpec, ok: Boolean, latMs: Long, rateLimited: Boolean): Int {
        val map = loadMetrics(ctx)
        val prev = map[spec.id] ?: AiModelMetric()
        val s = prev.successCount + if (ok) 1 else 0
        val f = prev.failureCount + if (ok) 0 else 1
        val cf = if (ok) 0 else prev.consecutiveFailures + 1
        val avgLat = if (ok) (if (prev.avgLatencyMs <= 0L) latMs else (prev.avgLatencyMs * 0.7 + latMs * 0.3).toLong()) else prev.avgLatencyMs
        val ewma = if (prev.successCount + prev.failureCount == 0) (if (ok) 1.0 else 0.0) else prev.ewmaRate * 0.7 + (if (ok) 1.0 else 0.0) * 0.3
        val cd = if (!ok && (rateLimited || cf >= 2)) System.currentTimeMillis() + (if (rateLimited) 60_000L else 30_000L) else 0L
        map[spec.id] = AiModelMetric(s, f, cf, avgLat, ewma, cd)
        val obj = JSONObject()
        map.forEach { (k, m) ->
            obj.put(k, JSONObject().put("s", m.successCount).put("f", m.failureCount).put("cf", m.consecutiveFailures).put("lat", m.avgLatencyMs).put("ewma", m.ewmaRate).put("cd", m.cooldownUntilMs))
        }
        p(ctx).edit().putString(KEY_METRICS_JSON, obj.toString()).apply()
        return (((s + 2.0 * (spec.baseReliability / 100.0)) / (s + f + 2.0)) * 100.0).roundToInt().coerceIn(0, 100)
    }

    fun resetMetrics(ctx: Context) = p(ctx).edit().remove(KEY_METRICS_JSON).apply()

    fun getUsageLogs(ctx: Context): List<AiUsageLog> {
        val raw = p(ctx).getString(KEY_LOGS_JSON, null) ?: return emptyList()
        val out = mutableListOf<AiUsageLog>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    AiUsageLog(
                        id = o.optString("id"),
                        timestampMs = o.optLong("ts"),
                        provider = o.optString("p"),
                        modelName = o.optString("m"),
                        promptSnippet = o.optString("q"),
                        latencyMs = o.optLong("lat"),
                        success = o.optBoolean("ok"),
                        attempts = o.optInt("a", 1)
                    )
                )
            }
        }
        return out
    }

    private fun appendLog(ctx: Context, log: AiUsageLog) {
        val list = getUsageLogs(ctx).toMutableList()
        list.add(0, log)
        val arr = JSONArray()
        list.take(60).forEach { l ->
            arr.put(JSONObject().put("id", l.id).put("ts", l.timestampMs).put("p", l.provider).put("m", l.modelName).put("q", l.promptSnippet).put("lat", l.latencyMs).put("ok", l.success).put("a", l.attempts))
        }
        p(ctx).edit().putString(KEY_LOGS_JSON, arr.toString()).apply()
    }

    fun clearLogs(ctx: Context) = p(ctx).edit().remove(KEY_LOGS_JSON).apply()

    fun normalizeBaseUrl(raw: String): String {
        var u = raw.trim().trimEnd('/')
        if (u.isBlank()) return ""
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) u = "https://$u"
        if (u.endsWith("/chat/completions", true)) u = u.dropLast("/chat/completions".length).trimEnd('/')
        if (u.endsWith("/models", true)) u = u.dropLast("/models".length).trimEnd('/')
        return u
    }

    private fun serializeModels(list: List<AiModelSpec>): String = JSONArray().apply {
        list.forEach { s -> put(JSONObject().put("id", s.id).put("name", s.displayName).put("p", s.provider).put("m", s.openAiModelId).put("r", s.baseReliability)) }
    }.toString()

    private fun deserializeModels(raw: String): List<AiModelSpec> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                AiModelSpec(o.optString("id"), o.optString("name"), o.optString("p"), o.optString("m"), o.optInt("r", 82))
            }
        }.getOrDefault(emptyList())
    }

    fun prettyProvider(id: String): String = when (id.lowercase(Locale.US)) {
        "kilo" -> "Kilo"
        "ovh" -> "OVHcloud"
        "pollinations" -> "Pollinations"
        "aihorde" -> "AI Horde"
        "sandbase" -> "Sandbase"
        "gemini" -> "Gemini"
        "custom_openai" -> "Custom"
        "stra_local" -> "AI API (.stra)"
        else -> id
    }
}
