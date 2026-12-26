# Chrome on Steroids v0.06

<!-- SUMMARY_START -->
> **Deep settings search, interactive Triggers (.str), the Steroids AI API bridge (.stra) with a localhost OpenAI-compatible server, and hands-free multi-step autonomous Voice & Text agents.**
<!-- SUMMARY_END -->

---

## Highlights

- **Triggers (`.str`) — Click & Show + Manual/Auto Rules:** Open **⋮ Menu → Triggers** to record multi-step tap sequences directly on live websites or build manual/automatic URL rewrite and click rules with a visual button picker. No pre-populated examples—import, export to Downloads, toggle, edit, and run only your own triggers.
- **Steroids AI API Bridge (`.stra`) & Localhost OpenAI Server:** Turn any logged-in web AI chat site into a local OpenAI-compatible API (`127.0.0.1:11435/v1` by default) with a guided 7-step setup wizard, Seen vs Background mode, JSON and SSE streaming, optional Bearer/X-API-Key auth, customizable host/port, and seamless integration into the in-app AI router and model picker.
- **Multi-Step Autonomous Voice & Text Agents:** Both the Voice Agent and text chat now retain rolling step memory, chain up to multiple webpage actions until the AI reports completion, and automatically resume listening after speaking replies when hands-free mode is enabled.
- **Deep Settings Search:** Search matches individual toggles, sliders, and options across every Settings sub-screen and hides unrelated items immediately.

## Added

- **Triggers & AI API Manager (`TriggersActivity`)**: Accessible from **⋮ Menu → Triggers** and **Settings → Steroids in Chrome → Triggers & AI API bridge**, featuring segmented **Triggers (`.str`)** and **AI APIs (`.stra`)** tabs, SAF document import, Downloads export, enable/disable switches, edit, re-record, delete, and instant **Play** execution.
- **Interactive On-Page Recorder (`recordingPromptBar`)**: Step-by-step bottom prompt bar above the toolbar during **Click & Show** trigger recording and the 7-step `.stra` AI API setup wizard (supports typing test input, optional Stop/Copy/New Chat selectors, and looping to map multiple models).
- **Pure-Kotlin Localhost OpenAI Server (`LocalOpenAiServer`)**: Exposes `GET /health`, `GET /v1/models`, and `POST /v1/chat/completions` (JSON + SSE `stream: true`) with CORS headers, optional auth key, and customizable host/port. Automatically starts on app launch when enabled.
- **Auto-Listen After Speaking Toggle**: Added a header toggle in **Voice Agent** and a preference under **Settings → Steroids in Chrome → Permissions** (enabled by default).
- **Customizable Toolbar Slot Option**: Added **Triggers** to `ToolbarActionCatalog` so it can be placed directly on the customizable top toolbar slots.

## Changed & Improved

- **Expandable Bottom Sheets (`configureExpandableBottomSheet`)**: Bottom sheets (Secure DNS selector, toolbar slot picker, AI history, model picker, video download sheet) now open fully expanded and allow scrolling upward inside nested content without accidentally collapsing or dismissing the sheet.
- **Multi-Step Agent Context & Loop**: `BrowserAgentHelper` tracks `done` / `finish` / `stop_agent` terminal states, rolling `agentMemory`, and step counts so autonomous Voice (up to 10 steps) and Text (up to 8 steps) agents inspect fresh DOM controls between actions.
- **`.stra` Integration in Steroids AI Router**: Imported and recorded `.stra` models now appear directly inside the in-app model picker and participate in automatic routing alongside free-tier and BYOK providers.
- **Version Sync**: Bumped to **`v0.06` (`versionCode = 6`)** across Gradle, website, Help Center, Fastlane metadata, `SECURITY.md`, issue templates, and update feeds.

## Fixed

- **Settings Search Filtering**: Replaced shallow section-header matching with a full multi-token search index covering every sub-screen control, hiding non-matching groups and rows cleanly.
- **BottomSheet Scroll Dismissal Conflict**: Added nested-scroll-safe touch handling so scrolling long option lists inside bottom sheets no longer fights the sheet drag gesture.

## Security & Privacy

- **Localhost Default & Optional API Key**: The `.stra` OpenAI-compatible server defaults to loopback (`127.0.0.1:11435`) and supports optional Bearer / `X-API-Key` protection for LAN use.
- **ToS & Account Safety Notice**: Displayed directly on the AI API bridge screen to inform users about potential third-party terms-of-service restrictions before automating logged-in web AI sites.
- **Local-Only Trigger Storage**: All `.str` and `.stra` definitions are stored locally in app preferences and exported/imported exclusively via explicit user actions. No third-party dependencies were added.

## Assets

- `ChromeOnSteroids-v0.06-github.apk` — Signed universal Android APK (Android 6.0+ / API 23+)
- `ChromeOnSteroids-v0.06.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` — SHA-256 verification checksums

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.05...v0.06
