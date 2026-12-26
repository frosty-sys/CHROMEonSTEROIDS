# Chrome on Steroids — AI System Architecture (`SteroidsAiRouter`)

**Chrome on Steroids** replaces Google Chrome's Gemini entry point with a playful, Chrome-faithful assistant called **Steroids on Chrome**. It opens as a native XML bottom sheet (`SteroidsSheetDialog.kt`, `dialog_steroids_sheet.xml`) with the custom `ic_steroids` vector logo and routes requests through **`SteroidsAiRouter.kt`** — a zero-Compose, keyless-first multi-provider AI router ported directly from the predecessor ecosystem's routing strategy and hardened with **`KeystoreCrypto.kt`** and **`NetworkPolicy.kt`**.

---

## 1. Design Goals & Principles

1. **Works Out of the Box (Keyless First):** Users can open the Steroids bottom sheet and ask questions immediately without signing up, creating accounts, or entering API keys.
2. **Zero Hardcoded Developer Secrets:** No developer API keys, OAuth tokens, or billing credentials are compiled into the APK or committed to source control.
3. **Optional Bring-Your-Own-Key (BYOK):** Users who want higher rate limits, lower latency, or private local inference can configure **Sandbase**, **Google Gemini**, or any **custom OpenAI-compatible endpoint** (such as Ollama, LM Studio, vLLM, or OpenRouter) directly inside **Settings → Steroids in Chrome**.
4. **Encrypted Local Storage:** All user-supplied API keys are encrypted at rest via Android Keystore (`AES/GCM/NoPadding`) through `KeystoreCrypto.kt` and remain strictly on-device.
5. **Transport Security:** Public custom OpenAI endpoints must use `https://`. Plain `http://` is permitted only for private LAN and loopback addresses (`NetworkPolicy.isHttpsOrPrivateLanUrl`).
6. **Automatic Reliability & Failover:** Every model's success rate, EWMA reliability, latency, and rate-limit cooldown are tracked locally so failing or throttled models are automatically skipped in favor of healthy candidates.
7. **Android 6.0+ Compatibility:** Built on standard `java.net.HttpURLConnection`, `org.json`, and Kotlin Coroutines (`Dispatchers.IO`) so there is zero dependency on newer platform-only TLS stacks or heavy SDK wrappers.
8. **Chrome-Native Presentation:** Unlike heavy full-screen chat apps, Steroids on Chrome stays inside a rounded Chrome-styled bottom sheet (`dialog_steroids_sheet.xml`) that feels native to mobile browsing.

---

## 2. High-Level Architecture

```text
┌────────────────────────────────────────────────────────────────────────┐
│                          User Interaction                              │
│  • Bottom Toolbar Steroids Icon   • NTP "AI Mode" Pill                 │
│  • Omnibox Action Trigger         • Overflow Menu → Steroids           │
└───────────────────────────────┬────────────────────────────────────────┘
                                │
                                ▼
┌────────────────────────────────────────────────────────────────────────┐
│              SteroidsSheetDialog (Pure XML Bottom Sheet)               │
│  • dialog_steroids_sheet.xml + item_ai_message.xml                     │
│  • Optional active-tab context (URL + title + page summary excerpt)    │
│  • Displays active provider badge, model name, latency, reliability    │
│  • Quick prompt chips + freeform chat input                            │
└───────────────────────────────┬────────────────────────────────────────┘
                                │ suspend generate(ctx, system, user, temp)
                                ▼
┌────────────────────────────────────────────────────────────────────────┐
│                        SteroidsAiRouter.kt                             │
│  1. Read single-model override (if user pinned a model in Settings)    │
│  2. Build candidate pool:                                              │
│       [Gemini?] → [Sandbase?] → [Custom OpenAI?] → [4 Free Tiers]      │
│  3. Score & sort candidates using local reliability + latency + cd     │
│  4. Execute HTTP request (with <think> tag stripping & error parsing)  │
│  5. Record metrics (EWMA, avgLatencyMs, consecutiveFailures, cooldown) │
│  6. Append compact entry to local usage log (max 60 records)           │
│  7. Fail over automatically to next candidate until success/exhausted  │
└───────────────────────────────┬────────────────────────────────────────┘
                                │
        ┌───────────────────────┼───────────────────────┐
        ▼                       ▼                       ▼
┌───────────────┐      ┌─────────────────┐     ┌─────────────────┐
│ KeystoreCrypto│      │  NetworkPolicy  │     │ Background Warm │
│ AES/GCM/NoPad │      │ HTTPS / LAN     │     │ 30-min TTL      │
│ at-rest keys  │      │ URL enforcement │     │ /models refresh │
└───────────────┘      └─────────────────┘     └─────────────────┘
```

---

## 3. Source Files Involved

| File | Responsibility |
| :--- | :--- |
| `app/src/main/java/com/frostysys/chrome/ai/SteroidsAiRouter.kt` | Complete routing engine: provider catalogs, live model warmup, BYOK storage, scoring formula, HTTP clients, `<think>` stripper, metrics persistence, and usage log |
| `app/src/main/java/com/frostysys/chrome/ui/SteroidsSheetDialog.kt` | Chrome-styled bottom sheet UI controller, tab-context attachment, message rendering, and error feedback |
| `app/src/main/java/com/frostysys/chrome/ui/SettingsActivity.kt` | **Settings → Steroids in Chrome** UI for provider toggles, key entry, dynamic `/models` fetch, single-model pinning, metric reset, and usage log viewer |
| `app/src/main/java/com/frostysys/chrome/util/KeystoreCrypto.kt` | Android Keystore encryption/decryption helper with migration from legacy plaintext keys |
| `app/src/main/java/com/frostysys/chrome/util/NetworkPolicy.kt` | Validates HTTPS for public hosts while allowing private LAN/loopback HTTP endpoints |
| `app/src/main/java/com/frostysys/chrome/ChromeApp.kt` | Triggers non-blocking `SteroidsAiRouter.preWarmProviderCatalogs(this)` on app startup |
| `app/src/main/res/layout/dialog_steroids_sheet.xml` | Pure XML layout for the bottom sheet dialog |
| `app/src/main/res/layout/item_ai_message.xml` | Pure XML layout for user and AI message bubbles |
| `app/src/main/res/drawable/ic_steroids.xml` | Custom Steroids emblem vector drawable |

---

## 4. Provider Tiers & Built-In Model Catalog

### 4.1 Keyless Free-Tier Providers (Enabled by Default)

No API key or user account is required. Users can toggle any provider on or off inside **Settings → Steroids in Chrome**.

| Tier | Provider ID | Display Name | Base Endpoint | Auth Header | Catalog Notes |
| :---: | :--- | :--- | :--- | :--- | :--- |
| **1** | `kilo` | Kilo Gateway | `https://api.kilo.ai/api/gateway` | `Bearer anonymous` + `HTTP-Referer`/`X-Title` | Fast anonymous free-tier gateway; filters live `:free` / `/free` models |
| **2** | `ovh` | OVHcloud AI | `https://oai.endpoints.kepler.ai.cloud.ovh.net/v1` | None (keyless) | Free 2 RPM fallback; filters out `whisper`, `embed`, and `rerank` models |
| **3** | `pollinations` | Pollinations.ai | `https://text.pollinations.ai/openai` | None (keyless) | Sends `"private": true` in JSON body |
| **4** | `aihorde` | AI Horde | `https://aihorde.net/api/v2/generate/text/async` | `apikey: 0000000000` | Async volunteer cluster queue; polls up to 12 × 1.25s = 15s |

Built-in `FREE_CATALOG` defaults and prior reliability weights (`baseReliability`):

| Model ID | Display Name | Provider | Upstream Model ID | Base Reliability |
| :--- | :--- | :--- | :--- | :---: |
| `kilo-auto` | Kilo Auto | `kilo` | `kilo-auto/free` | 94 |
| `nemotron-3-nano` | Nemotron 3 Nano | `kilo` | `nvidia/nemotron-3-nano-30b-a3b:free` | 91 |
| `qwen3-coder-free` | Qwen3 Coder | `kilo` | `qwen/qwen3-coder:free` | 89 |
| `qwen3.5-9b` | Qwen3.5 9B | `ovh` | `Qwen3.5-9B` | 79 |
| `llama-3.3-70b` | Llama 3.3 70B | `ovh` | `Meta-Llama-3_3-70B-Instruct` | 78 |
| `mistral-small-3.2` | Mistral Small 3.2 | `ovh` | `Mistral-Small-3.2-24B-Instruct-2506` | 76 |
| `gpt-oss-20b` | GPT Oss 20B | `ovh` | `gpt-oss-20b` | 74 |
| `pollinations-openai` | Pollinations OpenAI | `pollinations` | `openai` | 74 |
| `pollinations-openai-fast` | Pollinations Fast | `pollinations` | `openai-fast` | 73 |
| `pollinations-deepseek` | Pollinations DeepSeek | `pollinations` | `deepseek` | 71 |
| `pollinations-mistral` | Pollinations Mistral | `pollinations` | `mistral` | 69 |
| `aihorde-default` | AI Horde Cluster | `aihorde` | `aihorde` | 60 |

### 4.2 Optional BYOK Providers (User-Configured in Settings)

| Provider ID | Display Name | Base Endpoint | Auth Mechanism | Default / Fallback Models |
| :--- | :--- | :--- | :--- | :--- |
| `gemini` | Google Gemini | `https://generativelanguage.googleapis.com/v1beta` | `?key=<encoded>` query param | `gemini-2.5-flash-lite` (default, 96), `gemini-2.5-flash` (95), `gemini-2.0-flash` (93) |
| `sandbase` | Sandbase | `https://api.sandbase.ai/v1` | `Authorization: Bearer <key>` | `alibaba/qwen3.7-flash` (95) + fetched catalog |
| `custom_openai` | Custom OpenAI | User-defined (`https://` or private LAN `http://`) | Optional `Authorization: Bearer <key>` | User-selected model IDs from `/models` fetch (base reliability 88) |

> **Candidate Cap Note:** When Sandbase or Custom OpenAI is configured, `buildCandidateList` places up to **2** models from each ahead of the free catalog so failover stays fast and never loops endlessly across dozens of stale custom IDs. When Gemini is enabled with a saved key, the selected Gemini model enters the pool with base reliability **98**.

---

## 5. Candidate Scoring, EWMA Metrics & Cooldown Algorithm

When `single_model_override` is empty, `SteroidsAiRouter.generate()` ranks every candidate in the active pool using `scoreModel(spec, metric, now)`:

```kotlin
private fun scoreModel(spec: AiModelSpec, m: AiModelMetric?, now: Long): Double {
    if (m == null) return spec.baseReliability.toDouble()
    val cooledDownPenalty = if (m.cooldownUntilMs > now) -60.0 else 0.0
    val total = m.successCount + m.failureCount
    val empirical = if (total == 0) {
        spec.baseReliability.toDouble()
    } else {
        ((m.successCount + 2.0 * (spec.baseReliability / 100.0)) / (total + 2.0)) * 100.0
    }
    val speedBonus = when {
        m.avgLatencyMs in 1..3000 -> 6.0
        m.avgLatencyMs > 12000 -> -8.0
        else -> 0.0
    }
    return empirical + speedBonus + cooledDownPenalty
}
```

### How Each Metric Updates (`recordResult`)

| Field | Update Rule |
| :--- | :--- |
| `successCount` | Incremented by `1` on HTTP 2xx with non-empty parsed text |
| `failureCount` | Incremented by `1` on HTTP error, timeout, or empty completion |
| `consecutiveFailures` | Reset to `0` on success; incremented by `1` on failure |
| `avgLatencyMs` | On success: `latMs` if first success, else `0.7 * prev + 0.3 * latMs` |
| `ewmaRate` | Exponential moving average: `0.7 * prev + 0.3 * (1.0 or 0.0)` |
| `cooldownUntilMs` | Set to `now + 60_000 ms` on HTTP `429` rate limit, or `now + 30_000 ms` after `>= 2` consecutive failures; cleared to `0L` on success |

### Why Bayesian Smoothing (`+ 2.0`)?

Without a prior weight of `2.0`, a single transient network hiccup on a great model would drop its empirical rate from 100% to 0%. The Bayesian smoothing keeps rankings steady on small sample counts while still allowing real empirical outages to sink unreliable providers below healthy ones.

### Single-Model Override

When the user pins a specific model via `setSingleModelOverride(ctx, modelId)`, `buildCandidateList` checks if the pinned ID exists in the active pool and returns **only that single model** — bypassing failover so power users can benchmark or strictly force one provider.

---

## 6. Background Live Catalog Warmup

Public free-tier catalogs change model slugs frequently. On startup (`ChromeApp.kt`), `preWarmProviderCatalogs(ctx)` runs inside an IO `SupervisorJob` coroutine scope and refreshes each enabled provider catalog at most once every **30 minutes** (`LIVE_CATALOG_TTL_MS = 30 * 60_000L`):

| Provider | Catalog Endpoint | Filtering Logic | Guard Atomic Flag |
| :--- | :--- | :--- | :--- |
| **Kilo** | `GET https://api.kilo.ai/api/gateway/models` | Keeps IDs containing `:free`, `/free`, or matching `kilo-auto/free` | `kiloRefreshing` |
| **OVHcloud** | `GET https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/models` | Excludes `whisper`, `embed`, `rerank` | `ovhRefreshing` |
| **Pollinations** | `GET https://text.pollinations.ai/models` | Accepts either root JSON array or `{ "data": [...] }` | `pollRefreshing` |
| **AI Horde** | `GET https://aihorde.net/api/v2/status/models?type=text` | Keeps models where active worker `count > 0` | `hordeRefreshing` |

- Connect timeout: `3,500 ms`; read timeout: `4,000 ms`.
- Warmup failures are silently swallowed so offline launches never crash or delay rendering.
- Because catalogs are stored in `@Volatile` in-memory lists, they add zero disk bloat while speeding up the first AI request of each session.

---

## 7. Response Parsing & `<think>` Tag Cleanup

Many reasoning-capable open-weights models emit internal chain-of-thought blocks inside `<think>...</think>` or populate `reasoning_content` when `content` is empty. `extractOpenAiText()` and `stripThink()` handle all common shapes safely:

1. Checks for JSON `{ "error": { "message": "..." } }` and throws a readable error string (truncated to 180 chars).
2. Reads `choices[0].message.content`. If non-blank and not literally `"null"`, runs `stripThink()`.
3. Falls back to `choices[0].message.reasoning_content` (with `stripThink()`), then legacy `choices[0].text`.
4. Accepts plain-text non-HTML bodies (ignoring HTML error pages starting with `<`).
5. Strips `(?s)<think>.*?</think>` cleanly; if stripping yields an empty string, removes bare `<think>` / `</think>` markers so the user still sees useful output.

---

## 8. Provider Timeouts & Payload Contracts

| Provider | Connect Timeout | Read Timeout | Temperature | Max Output | Notable Headers / Body Fields |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **Kilo Gateway** | 5 s | 20 s | caller (`0.6`) | `1400` tokens | `HTTP-Referer: https://chromeonsteroids.app`, `X-Title: Chrome on Steroids` |
| **OVHcloud AI** | 5 s | 20 s | caller (`0.6`) | `1400` tokens | Standard OpenAI chat/completions |
| **Pollinations.ai** | 5 s | 16 s | caller (`0.6`) | server default | `User-Agent: ChromeOnSteroids/0.09`, `"private": true` |
| **AI Horde** | 6 s (post) / 5 s (poll) | 10 s (post) / 5 s (poll) | `0.4` | `384` tokens | `apikey: 0000000000`, `Client-Agent: ChromeOnSteroids:0.09:android`, `max_context_length: 4096` |
| **Sandbase** | 5 s | 20 s | caller (`0.6`) | `1400` tokens | `Authorization: Bearer <key>` |
| **Google Gemini** | 6 s | 20 s | caller (`0.6`) | server default | Native `generateContent` payload (`contents[0].parts[0].text`) |
| **Custom OpenAI** | 5 s | 20 s | caller (`0.6`) | `1400` tokens | Optional `Authorization: Bearer <key>`, base URL normalized by `normalizeBaseUrl()` |

### Base URL Normalization (`normalizeBaseUrl`)

When a user pastes a custom endpoint URL such as `https://my-host.example/v1/chat/completions/` or `192.168.1.50:11434/v1/models`, `normalizeBaseUrl()`:
1. Trims whitespace and trailing slashes.
2. Prepends `https://` if no scheme is supplied.
3. Strips trailing `/chat/completions` or `/models` so both `/models` fetching and `/chat/completions` calls work consistently.

---

## 9. Security, Privacy & Prompt Hygiene

### 9.1 `KeystoreCrypto.kt` Encryption Lifecycle
- Stored in `SharedPreferences("steroids_ai_router_prefs", Context.MODE_PRIVATE)`.
- API keys (`sandbase_api_key`, `gemini_api_key`, `custom_openai_api_key`) are encrypted via `KeystoreCrypto.putEncrypted()` before saving.
- On read, `KeystoreCrypto.getDecryptedOrMigrate()` transparently decrypts encrypted blobs and migrates any legacy plaintext entry in place.
- Clearing a key in Settings removes the secret immediately from preferences.

### 9.2 `NetworkPolicy.kt` Custom Endpoint Guard
Both `saveCustomOpenAi()` and `fetchCustomModels()` enforce:
```kotlin
require(NetworkPolicy.isHttpsOrPrivateLanUrl(base)) {
    "Use https:// for public endpoints (http:// allowed only on private LAN hosts)."
}
```
This prevents accidental plaintext transmission of prompts and bearer tokens across public Wi-Fi networks while preserving local LAN workflows (Ollama, LM Studio, llama.cpp server).

### 9.3 Local Usage Logs & Active-Tab Context
- `appendLog()` retains only the **60 most recent** entries in `usage_logs_v1`.
- Each log stores provider, model name, timestamp, latency, success flag, attempt count, and a short 70-character `promptSnippet` — **full AI responses are never logged**.
- Users can clear logs anytime with `clearLogs(ctx)` or reset routing metrics with `resetMetrics(ctx)`.
- Active-tab context is attached only when explicitly invoked inside `SteroidsSheetDialog`.

---

## 10. Dynamic Model Fetching Reference

Users can refresh available models directly from **Settings → Steroids in Chrome**:

1. **Gemini (`fetchGeminiModels`)**: Calls `GET /v1beta/models?key=<key>`, filters to entries where `supportedGenerationMethods` includes `"generateContent"`, strips `"models/"` prefix, and saves via `saveGeminiModels()`.
2. **Sandbase (`fetchSandbaseModels`)**: Calls `GET https://api.sandbase.ai/v1/models` with bearer auth, preserves `alibaba/qwen3.7-flash` at the top of the returned list, and saves via `saveSandbaseKey()`.
3. **Custom OpenAI (`fetchCustomModels`)**: Calls `GET <normalizedBase>/models` (with optional bearer auth), accepts either `{ "data": [...] }` or `{ "models": [...] }`, extracts string IDs or `{ "id" | "name" }` objects, and returns deduplicated model IDs.

---

## 11. Active Routing Summary Badge

`getActiveRoutingSummary(ctx)` produces the crisp subtitle displayed in **Settings**:

| Active State | Summary String |
| :--- | :--- |
| Single model pinned | `Pinned: <modelId>` |
| Gemini enabled with key | `Gemini · <selectedGeminiModel>` |
| Sandbase key present | `Sandbase + Free Router` |
| Custom OpenAI configured | `Custom OpenAI + Free Router` |
| Default keyless mode | `Free Auto-Router (<N> providers)` |

---

## 12. Adding a New AI Provider (Contributor Recipe)

To add a new provider cleanly without breaking existing Android 6.0+ users or privacy guarantees:

1. **Register Provider Option:** Add an `AiProviderOption("newid", "Display Name", "Short")` entry to `FREE_PROVIDERS` (if keyless) or add dedicated encrypted BYOK preference keys using `KeystoreCrypto`.
2. **Add Default Model Specs:** Add `AiModelSpec` entries with conservative `baseReliability` values (65–85 for public tiers) so existing proven providers remain primary until empirical metrics confirm stability.
3. **Implement HTTP Call:** Use `callOpenAiCompatible()` whenever the provider follows the standard OpenAI `/chat/completions` schema. Keep connect timeout `<= 6s` and read timeout `<= 20s` so failover feels snappy.
4. **Enforce `NetworkPolicy`:** Validate any user-supplied base URL with `NetworkPolicy.isHttpsOrPrivateLanUrl()`.
5. **Update `when (spec.provider)` and `prettyProvider()`:** Wire dispatch inside `generate()` and add a clean label for the bottom sheet badge.
6. **Optional Warmup:** If the provider exposes a public `/models` endpoint, add a guarded `AtomicBoolean` async warmup method inside `preWarmProviderCatalogs()`.
7. **Update Docs & Help Center:** Document the provider in this file (`AI_SYSTEM.md`), `documentation.md`, and the relevant guide under `website/help/`.

---

## 13. Troubleshooting Common AI Routing Issues

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| `"All AI providers are disabled"` | Every provider toggle was switched off | Enable at least one provider in **Settings → Steroids in Chrome** |
| Slow first answer (8–15 s) | Tier 1–3 temporarily rate-limited; router fell through to **AI Horde** async queue | Retry later or configure an optional Gemini / Sandbase / local Ollama key |
| `"Endpoint HTTP 401"` / `"403"` | Invalid or expired BYOK API key | Re-enter the key in **Settings → Steroids in Chrome** and re-fetch models |
| `"Use https:// for public endpoints"` | Custom OpenAI URL used `http://` on a non-LAN domain | Switch URL to `https://` (or use a private LAN IP like `192.168.x.x`) |
| `"AI Horde queue timeout"` | Volunteer cluster busy (> 15 s) | Wait briefly or switch off AI Horde to fail faster on transient errors |
| Empty response after model change | Upstream model ID deprecated or emitted unsupported format | Re-run **Fetch models** in Settings or clear **Single-Model Override** |
| Repeatedly hitting a slow model | Outdated local latency/metric history | Tap **Reset metrics** in **Settings → Steroids in Chrome** |

---

## 14. Privacy Disclaimer & Third-Party Policies

- Chrome on Steroids sends prompts directly from the user's device to the selected AI provider — there is **no intermediary Chrome on Steroids proxy server**.
- In keyless default mode, requests may be routed to **Kilo Gateway**, **OVHcloud AI**, **Pollinations.ai**, or **AI Horde** depending on availability and local reliability scores.
- Avoid pasting sensitive passwords, banking details, or private secrets into any cloud AI endpoint. For strictly local/private AI processing, configure a **custom OpenAI-compatible endpoint** pointing to a local server (e.g., `http://192.168.x.x:11434/v1` running Ollama or LM Studio).
- Each external provider's terms of service and data retention practices apply to requests routed to that provider.

---

## 15. Wire-Level Request & Response Examples

The examples below document the exact HTTP request and response structures handled by `SteroidsAiRouter.kt` for every supported protocol family.

### 15.1 OpenAI-Compatible Request (`Kilo`, `OVHcloud`, `Sandbase`, `Custom OpenAI`)

```http
POST /chat/completions HTTP/1.1
Content-Type: application/json; charset=UTF-8
Accept: application/json
User-Agent: ChromeOnSteroids/0.09
Authorization: Bearer <anonymous | user-api-key>
```

```json
{
  "model": "kilo-auto/free",
  "messages": [
    {
      "role": "system",
      "content": "You are Steroids on Chrome, a helpful concise browser assistant."
    },
    {
      "role": "user",
      "content": "Summarize the key takeaways from this article in 4 bullets."
    }
  ],
  "temperature": 0.6,
  "max_tokens": 1400
}
```

Example successful response parsed by `extractOpenAiText()`:

```json
{
  "id": "chatcmpl-example",
  "choices": [
    {
      "index": 0,
      "message": {
        "role": "assistant",
        "content": "<think>Drafting concise bullets.</think>\n- Main point one\n- Main point two"
      }
    }
  ]
}
```

After `stripThink()`, the bottom sheet renders only:

```text
- Main point one
- Main point two
```

### 15.2 Pollinations.ai Request

```http
POST https://text.pollinations.ai/openai HTTP/1.1
Content-Type: application/json; charset=UTF-8
Accept: application/json
User-Agent: ChromeOnSteroids/0.09
```

```json
{
  "model": "openai",
  "messages": [
    { "role": "system", "content": "..." },
    { "role": "user", "content": "..." }
  ],
  "temperature": 0.6,
  "private": true
}
```

### 15.3 Google Gemini Native Request

```http
POST https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent?key=<encoded-key> HTTP/1.1
Content-Type: application/json; charset=UTF-8
```

```json
{
  "contents": [
    {
      "parts": [
        { "text": "<systemPrompt>\n\n<userPrompt>" }
      ]
    }
  ],
  "generationConfig": {
    "temperature": 0.6
  }
}
```

Extracted path: `candidates[0].content.parts[0].text`.

### 15.4 AI Horde Async Queue Protocol

1. Submit job (`POST https://aihorde.net/api/v2/generate/text/async`):
   ```json
   {
     "prompt": "<clamped-to-5000-chars>",
     "trusted_workers": false,
     "slow_workers": true,
     "params": {
       "max_length": 384,
       "max_context_length": 4096,
       "temperature": 0.4
     }
   }
   ```
2. Receive `{ "id": "<job-uuid>" }`.
3. Poll `GET https://aihorde.net/api/v2/generate/text/status/<job-uuid>` up to **12 times** at **1,250 ms** intervals.
4. When `done == true`, read `generations[0].text`.
5. If `faulted == true` or `is_possible == false`, abort immediately and fail over cleanly.

---

## 16. Local Preferences Schema (`steroids_ai_router_prefs`)

| Preference Key | Type | Encrypted? | Format / Meaning |
| :--- | :--- | :---: | :--- |
| `disabled_providers` | `StringSet` | No | Set of disabled provider IDs (e.g., `"aihorde"`, `"ovh"`) |
| `model_metrics_v1` | `String` (JSON) | No | Map of `modelId -> { s, f, cf, lat, ewma, cd }` |
| `usage_logs_v1` | `String` (JSON) | No | Array of up to 60 `{ id, ts, p, m, q, lat, ok, a }` entries |
| `single_model_override` | `String` | No | Optional pinned `AiModelSpec.id` |
| `sandbase_api_key` | `String` | **Yes** | `KeystoreCrypto`-wrapped Sandbase bearer key |
| `sandbase_models_json` | `String` (JSON) | No | Cached fetched Sandbase `AiModelSpec` array |
| `gemini_enabled` | `Boolean` | No | Whether Gemini participates in routing when key is present |
| `gemini_api_key` | `String` | **Yes** | `KeystoreCrypto`-wrapped Google Gemini API key |
| `gemini_model` | `String` | No | Active Gemini model ID (default `"gemini-2.5-flash-lite"`) |
| `gemini_models_json` | `String` (JSON) | No | Cached fetched Gemini `AiModelSpec` array |
| `custom_openai_endpoint` | `String` | No | Normalized base URL validated by `NetworkPolicy` |
| `custom_openai_api_key` | `String` | **Yes** | `KeystoreCrypto`-wrapped optional custom bearer key |
| `custom_openai_models_json` | `String` (JSON) | No | Cached fetched Custom OpenAI `AiModelSpec` array |

---

## 17. Self-Hosted Local AI Setup Guide (Ollama / LM Studio)

Users who want 100% private inference with zero cloud traffic can point **Chrome on Steroids** at a local OpenAI-compatible server on the same Wi-Fi network:

### 17.1 Ollama Example
1. Start Ollama bound to your LAN interface:
   ```bash
   OLLAMA_HOST=0.0.0.0:11434 ollama serve
   ollama pull llama3.2:3b
   ```
2. Open **Chrome on Steroids → ⋮ Menu → Settings → Steroids in Chrome → Custom OpenAI Endpoint**.
3. Enter:
   - **Base URL:** `http://192.168.1.50:11434/v1` *(replace with your host LAN IP; allowed by `NetworkPolicy.isPrivateLanHost`)*
   - **API Key:** *(leave blank or enter a placeholder if not required by your server)*
4. Tap **Fetch models** → select `llama3.2:3b` → save.
5. Optionally pin `custom_openai:llama3.2:3b` under **Single-Model Override** if you never want requests to fall back to public free providers.

### 17.2 LM Studio Example
1. Enable **Local Server** in LM Studio on port `1234` and serve over your LAN.
2. Enter `http://<LAN-IP>:1234/v1` inside **Settings → Steroids in Chrome → Custom OpenAI Endpoint**.
3. Tap **Fetch models** and save the loaded model ID.

### 17.3 Security Checklist for LAN Servers
- Do **not** port-forward port `11434` or `1234` to the public internet without TLS and strong bearer authentication.
- Public domain endpoints (`https://your-gateway.example/v1`) **always require HTTPS** — `NetworkPolicy` blocks plain HTTP on non-private hosts automatically.

---

## 18. End-to-End Routing Trace Examples

### Case A — Healthy Default Free Session
1. User taps **Steroids** button on the bottom toolbar and asks *"Compare HTTP/2 and HTTP/3 briefly"*.
2. `buildCandidateList()` returns all enabled `FREE_CATALOG` models (12 entries).
3. `scoreModel()` places `kilo-auto` (`94.0`) at the top.
4. `callKilo()` succeeds in `1,180 ms`.
5. `recordResult()` records `s=1, f=0, cf=0, avgLatencyMs=1180, ewma=1.0, cd=0`.
6. Bottom sheet displays the answer tagged **`Kilo · Kilo Auto`** with latency badge.

### Case B — Rate Limit (`HTTP 429`) Failover
1. Tier 1 `kilo-auto` returns `HTTP 429 Too Many Requests`.
2. `ProviderHttpException("kilo", 429, ...)` sets `isRateLimited = true`.
3. `recordResult()` sets `cooldownUntilMs = now + 60_000 ms` (`-60.0` score penalty on subsequent requests for 1 minute).
4. Router immediately tries the next highest-scored candidate (`nemotron-3-nano` or `ovh` `Qwen3.5-9B`).
5. Next user prompt automatically skips the cooling-down model with zero wasted latency.

### Case C — Gemini BYOK with Free Fallback
1. User saves a Gemini API key and selects `gemini-2.5-flash-lite`.
2. `gemini-2.5-flash-lite` enters the candidate pool with base reliability `98`.
3. Normal requests hit Gemini directly.
4. If the user exhausts Gemini's free daily quota (`HTTP 429`), Gemini cools down for 60 seconds and requests automatically stay functional via **Kilo → OVHcloud → Pollinations → AI Horde**.

---

## 19. Lifecycle & Resource Management Guarantees

- **Zero Activity Leaks:** `SteroidsAiRouter` stores only `ctx.applicationContext` inside `p(ctx)` and `preWarmProviderCatalogs(ctx)`.
- **Non-Blocking IO:** All network calls, JSON parsing, catalog warmups, and key encryption operations execute strictly inside `withContext(Dispatchers.IO)` or the IO `SupervisorJob` scope.
- **No Unbounded Growth:** Usage logs cap strictly at **60 entries** (`list.take(60)`), catalog lists live only in memory with a 30-minute TTL, and prompt snippets cap at **70 characters**.
- **Safe Teardown:** `SteroidsSheetDialog` cancels or ignores stale callbacks when dismissed so detached views never crash.

---

## 20. Quick Verification & Diagnostics Reference

Use these quick checks when auditing or debugging changes to `SteroidsAiRouter.kt`:

```bash
# Confirm no hardcoded API keys exist inside the AI package
grep -rnE "AIza|sk-[A-Za-z0-9]{16,}|Bearer [A-Za-z0-9._-]{20,}" app/src/main/java/com/frostysys/chrome/ai/

# Confirm NetworkPolicy guards custom OpenAI endpoints
grep -n "isHttpsOrPrivateLanUrl" app/src/main/java/com/frostysys/chrome/ai/SteroidsAiRouter.kt

# Confirm KeystoreCrypto wraps all BYOK secrets
grep -n "KeystoreCrypto\." app/src/main/java/com/frostysys/chrome/ai/SteroidsAiRouter.kt

# Watch router logs on a connected device
adb logcat | grep -iE "SteroidsAi|ChromeUpdater|KeystoreCrypto"
```

---

## 21. Design Decisions Summary

| Decision | Rationale |
| :--- | :--- |
| **`HttpURLConnection` over Retrofit** | Zero reflection, tiny APK footprint, reliable on Android 6.0 (API 23), zero extra dependencies |
| **30-min in-memory catalog cache** | Tracks rotating `:free` model slugs without persisting stale junk or slowing cold start |
| **No forced proxy server** | Keeps infrastructure cost at zero, avoids centralizing user prompts, preserves open-source independence |
| **Bayesian smoothing (`+ 2.0`)** | Prevents one transient timeout from permanently burying an otherwise fast provider |
| **Strict cap of 2 models per BYOK provider in failover** | Keeps fallback fast while letting pinned overrides target any fetched model explicitly |
| **Stripping `<think>` tags** | Ensures reasoning-capable open models produce crisp browser-friendly answers |
