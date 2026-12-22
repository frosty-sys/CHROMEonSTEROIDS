# 🚀✨ RNA. TV — v4.0.6 "Multi-Provider AI, Manage AI & Continue Watching Fixes" Release

> **Bring your own AI with one unified Add AI API flow across TV, mobile, and web — featuring Google, SandBase (Recommended), and Custom OpenAI Endpoints with dynamic model fetching, live Manage AI controls, single-model override, improved Continue Watching placement, and rock-solid WebDAV stability! ✨**

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.0.6-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.6/RNA-v4.0.6-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.0.6.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.6/RNA-v4.0.6.source-code.zip) | Full repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🤖 **Add AI API** | Unified setup for **Google**, **SandBase** (`Recommended`), and **Custom OpenAI Endpoint** | Standard / Ultra / Mobile / Web |
| 🔄 **Dynamic Model Fetching** | Auto-fetches available models from Google, SandBase, and Custom OpenAI (+ manual entry) | TV / Mobile / Web |
| 🎛️ **Live Manage AI** | Expandable provider rows with chevron-before-switch controls and instant live TV sync | TV / Mobile / Web |
| 🔒 **Single-Model Override** | **Disable fallback chain and use only** button locks requests to one chosen model | TV / Mobile / Web |
| 📺 **Continue Watching Shelf** | Moved above the YouTube search bar for natural D-Pad navigation when enabled | Standard / Ultra |
| 🌐 **WebDAV & Server Stability** | Connection pooling, explicit timeouts, and error guards prevent TV lag and crashes | TV |

---

## 🎉 What's New in v4.0.6

### 🤖✨ Unified "Add AI API" Flow Across TV, Mobile & Web
Replaced every legacy `"Google AI API Key"` / `"Gemini API Key"` prompt across the TV Control Panel, Android phone controller (`RnaPhoneControllerScreen`), Tools tab (`MobileAdbScreen`), and browser-based Web Companion with a unified **Add AI API** dialog offering three providers:

- **SandBase (`Recommended` green badge)** — *"Free $1 credit that goes a long way."* Includes step-by-step instructions with a direct link to `https://sandbase.ai`, connects to `https://api.sandbase.ai/v1`, auto-fetches models via `GET /models`, and saves safely with only `alibaba/qwen3.7-flash` (`Qwen3.7 Flash`) enabled by default.
- **Google** — *"Google's frontier models, highly limited by rate limits on free plans."* Walks through opening Google AI Studio (`https://aistudio.google.com/app/apikey`), creating a project if none exists, copying your key, and fetching available models via the Gemini `v1beta/models` API.
- **Custom OpenAI Endpoint** — Clean, zero-clutter setup accepting any HTTP/HTTPS OpenAI-compatible base URL plus an optional API key. Supports auto-fetching models from `GET <BASE_URL>/models` with checkboxes to pick which models to keep, as well as typing comma-separated or single model IDs manually.
- **Parity Everywhere**: Identical provider options, exact badges, and instructions appear in the TV Control Panel, phone controller dropdown menus, mobile **Tools** grid, and **Web Companion** modals.

### 🔄 Dynamic Model Fetching & SandBase Rate-Limit Guard
Hardcoded model lists are no longer required for BYO providers — RNA. TV queries your configured provider live:

- **Automatic Model Discovery**: `fetchGoogleModels`, `fetchSandBaseModels`, and `fetchCustomOpenAiModels` retrieve available models directly from each endpoint (with the TV's embedded server proxying `POST /api/ai-fetch-models` for the Web Companion to avoid browser CORS errors).
- **Safe SandBase Default**: When a SandBase API key is saved, `alibaba/qwen3.7-flash` is the sole model enabled by default and all other fetched SandBase models start disabled so you don't burn through quota unexpectedly.
- **Rate-Limit Confirmation Notice**: Whenever you try to toggle ON any SandBase model other than `alibaba/qwen3.7-flash` — on TV, mobile app, or web companion — RNA. TV asks: *"These models have higher rate limits. Are you sure you want to use them?"* before enabling it.
- **Dynamic Google Model Selection**: `getSelectedGeminiModel` and `setSelectedGeminiModel` now persist any dynamically fetched Google model ID instead of clamping strictly to a hardcoded list (defaulting to `gemini-3.5-flash-lite` when unset).

### 🎛️ Live "Manage AI" on Mobile & Web + Conditional Providers
Managing your TV's AI providers and individual models now works from the couch on your phone or browser with instant synchronization:

- **Tools Grid Shortcuts**: Added **Manage AI** and **Add AI API** cards directly inside the **Tools** grid in both the Android companion (`MobileAdbScreen`) and the **Web Companion** (`web_companion/index.html`).
- **Expandable Provider Rows**: Each provider row places a clean chevron arrow (`>`) **before** the master ON/OFF switch. Tapping the chevron expands all individual models inside that provider with independent ON/OFF switches, plus a remove button for BYO providers.
- **Conditional BYO Visibility**: Added providers (`sandbase`, `gemini`, `custom_openai`) appear in the TV provider toggle bar and reliability editor **only once configured**, keeping the default interface uncluttered.
- **Instant Live Sync**: Backed by `GET_AI_STATE` / `MANAGE_AI_ACTION` / `SUBMIT_AI_API_CONFIG` over the TCP bridge and `GET /api/ai-state` / `POST /api/ai-manage` / `POST /api/ai-config` on the Web Companion server (`RnaWebCompanionServer`), every toggle applies on the TV immediately.

### 🔒 Single-Model Override ("Disable fallback chain and use only")
- **Exclusive Model Lock**: Added the **"Disable fallback chain and use only"** button on the TV Control Panel (and mirrored inside **Manage AI** on mobile and web).
- **Bypasses Full Chain**: When locked to a single model, RNA. TV sends requests exclusively to that model — bypassing hedging, secondary passes, and Pollinations fallback — and provides a one-tap **Re-enable Fallback Chain** / **Reset** button to return to automatic fallback.

---

## 🛠️ Fixes, Stability & Performance

- **Continue Watching Shelf Placement**: Moved `TvContinueWatchingShelf` above `HomeYoutubeSearchBar` on the Home screen (`GoogleTvLauncherScreen.kt`) with updated focus requesters so pressing Up/Down with the remote moves naturally between the YouTube search bar and Continue Watching.
- **WebDAV & Network Share Hardening**: Added an `OkHttp` connection pool (`ConnectionPool(16, 5, TimeUnit.MINUTES)`), explicit connect/read/write timeouts (`8s` / `15s` / `10s`), socket timeouts (`12s` / `25s`), and `runCatching` guards in `RnaNetworkShareEngine.kt` to prevent background network stalls from lagging or crashing the TV.
- **Companion Protocol Hardening**: Validated HTTP/HTTPS schemes for Custom OpenAI endpoint URLs, kept raw API keys out of logs, escaped all dynamic HTML in `web_companion/app.js`, and preserved backward compatibility with `SUBMIT_GEMINI_API_KEY`.
- **Clean Build & JS Verification**: Verified both `app/src/main/assets/web_companion/app.js` and `website/app.js` with `node --check`, and confirmed `:app:compileGithubDebugKotlin` builds cleanly.
- **Bundled Server Notes Synced**: Updated `BUNDLED_LATEST_RELEASE_NOTES` in `RnaWebCompanionServer.kt` to match this `v4.0.6` release notes template.

---

## 💡 Quick Start Tips

1. **Add SandBase or Google from Phone/Web**: Open **Tools → Add AI API** (or tap the controller dropdown → **Add AI API**), pick **SandBase** (`Recommended`), **Google**, or **Custom OpenAI Endpoint**, follow the quick instructions, optionally tap **Fetch Models**, and hit **Send to TV**.
2. **Fine-Tune Individual Models Live**: Open **Tools → Manage AI** on your phone or browser, tap the chevron (`>`) beside any provider to expand its models, and flip individual ON/OFF switches — changes apply to your TV immediately.
3. **Lock to One Model**: On TV, open **Control Panel → AI Router → Disable fallback chain and use only** to route every request through a single chosen model, or tap **Re-enable Fallback Chain** anytime to restore multi-provider redundancy.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `v4.0.6` (`versionCode 406`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
