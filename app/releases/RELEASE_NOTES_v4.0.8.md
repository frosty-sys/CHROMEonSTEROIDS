# 🚀✨ RNA. TV — v4.0.8 "AI Manager, Per-App Profiles & Companion Sync" Release

> **A complete redesign of RNA. TV's AI control center plus smarter TV-grade runtime polish! Manage every provider, prompt, fallback rule, and live streaming flag from one clean sidebar dialog, while enjoying auto-extracted website logos, per-app remote key mappings, Back-button remapper safety, sleeping browser tabs with live free-RAM readouts, and one-tap `.data` backup/restore & link/`.rna` sync from your phone. ✨**

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.0.8-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.8/RNA-v4.0.8-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.0.8.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.8/RNA-v4.0.8.source-code.zip) | Full repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🤖 **Full-Screen AI Manager** | Replaces the cluttered inline AI editor with a clean 4-tab sidebar (**Home**, **Models & Keys**, **Prompts**, **Behavior**) | Standard / Ultra |
| ⚡ **AI Actions, File Writes & Logos** | Safe webpage summaries, launcher mode switches, jailed `file.write` tool, and automatic website logo extraction for AI-created URL apps | TV |
| 🎛️ **Per-App Profiles & Remote Keys** | Saves nav mode, User-Agent, ad-block, zoom, and Red/Green/Yellow/Blue/Rewind/FF/Menu key maps per app or domain | TV |
| 🛡️ **Back Button Remapper Safety** | Automatically lists the Back button unassigned in the key remapper with a confirmation warning before overriding single press | TV |
| 💤 **Sleeping Tabs & Free-RAM Meter** | Marks inactive browser tabs as sleeping and adds a live free-RAM meter right under the Control Panel speed test | Standard / Ultra |
| 📦 **`.data` Sync & One-Tap Push** | Export/import `.data` backups (with **Exclude API keys** toggle) and push links or `.rna` bundles straight from phone app & web | Mobile / Web / TV |

---

## 🎉 What's New in v4.0.8

### 🤖 Redesigned Full-Screen AI Manager
The old inline AI editor in Control Panel and RNA AI settings has been replaced by a single **Manage AI Models** button that opens a dedicated sidebar dialog matching RNA. TV's Control Panel design.
- **Home Tab**: Toggle **Disable Fallback Chain**, pick a single override model or open the **Fallback Chain Manager**, launch **AI Usage Metrics**, toggle **Show Full Model Name**, and control **Save ADB Agent Conversations**.
- **Models & Keys Tab**: One-tap **Re-fetch Models** and **Add AI API**, view/reveal/delete saved API keys, and enable/disable individual models (including SandBase rate-limit warnings).
- **Prompts Tab**: Switch between **AI Chat**, **Autonomous Agent**, and **ADB Agent** with split editable prompt sections separated by read-only **Auto-Injected Context** chips, per-part **Save** / **Reset**, and **Reset All**.
- **Behavior Tab**: Toggle **Call all free models** (default OFF — races enabled keyless free servers and picks the first valid answer) and **Text streaming live** (default ON — streams live responses in AI Chat, Autonomous Agent, and ADB Agent).
- **Numbers-Only Fallback Chain Table**: Removed wide visual metric bars in `FreeAiFallbackManagerDialog` so model names have generous breathing room alongside compact **Rel**, **Spd**, and **Int** numbers.

### ⚡ AI Page Actions, File Writes & Website Logo Auto-Extraction
- **Webpage & Launcher Commands**: Ask RNA AI to summarize the active browser page (auto-injects current `BrowserAgentBridge` URL and title), launch installed apps, or switch between `mode.ultralite` and `mode.standard`.
- **Safe Jailed File Writes**: Added `$start file.write[relative/path]{content} rna-tools;` with canonical path verification jailed under `filesDir/rna_ai_files/` (256 KB cap per file).
- **Automatic Logo Extraction**: When RNA AI creates a URL app, it fetches the site's `apple-touch-icon`, `rel="icon"`, `og:image`, or `/favicon.ico` and saves it directly to the Home Screen tile.
- **Saved ADB Agent Chats**: ADB Agent conversations persist cleanly when **Save ADB Agent Conversations** is enabled.

### 🎛️ Per-App Profiles & Custom Remote-to-Key Mappings
- **Automatic Per-App Memory**: Remembers `navMode` (`D-Pad` / `Cursor` / `Scroll` / `Passthrough`), `userAgentMode`, `enableAdBlock`, and `zoomPercent` per app ID or URL host so Xbox Cloud Gaming, Discord, and Home Assistant reopen pre-configured.
- **Remote Keys Inside Quick Menu**: Open the sandbox Quick Menu → **Remote Keys** to map **Red**, **Green**, **Yellow**, **Blue**, **Rewind**, **Fast Forward**, **Menu**, and **Info** to keyboard shortcuts (`Space`, `F`, `Esc`, `Enter`, arrows, `M`) or nav-mode toggles.

### 🛡️ TV Key Remapper Back Button Safety
- **Auto-Included Back Button**: `KEYCODE_BACK` is now automatically present in the TV key remapper with nothing assigned by default so advanced users can configure long-press or double-press actions without manual detection.
- **Single-Press Warning**: Attempting to assign an action to **Back button single press** displays a confirmation warning before saving.

### 💤 Sleeping Browser Tabs & Live Free-RAM Meter
- **Sleeping Background Tabs**: Inactive browser tabs automatically flip to a sleeping state with a compact **Sleeping** pill in the tab switcher so low-RAM TV boxes stay snappy.
- **Live Free-RAM Meter**: Added a compact `ActivityManager.MemoryInfo` free-RAM meter refreshing every 2 seconds directly beneath **Live Network Speed Test** in the Control Panel.

### 📦 `.data` Backup/Restore & One-Tap Phone Sync
- **Expanded `.data` Archives**: Now includes `rna_app_profiles_prefs`, `rna_ai_manager_prefs`, and installed `.rna` bundle directories (`rna_bundles` and `imported_*`) with canonical Zip Slip checks on restore.
- **Exclude API Keys Option**: Enabled by default on both Mobile App and Web Companion exports so setups can be cloned safely across TVs without sharing private Gemini, SandBase, or custom endpoint keys.
- **One-Tap Push Link & `.rna` Bundle**: Push `http(s)` links/bookmarks directly to the TV browser or upload and install `.rna` packages from the **Tools** tab in both the Android mobile app and web companion.

---

## 🛠️ Fixes, Stability & Performance

- **Web Companion `.rna` Upload Fix**: Passed `Uri.fromFile(tmp)` to `RnaPackageEngine.parseRnaPackage` in `/api/bridge/push-rna-bundle` for reliable package parsing.
- **Live Streaming UI Throttling**: Throttled streaming partial bubble updates in RNA AI Chat to keep TV scrolling and focus smooth during generation.
- **Clean Minimal Copy**: Removed unnecessary subtext clutter across the new AI Manager, Backup & Restore, and Push Link/`.rna` screens.
- **Safe Jailed I/O**: Enforced strict canonical path checks and size limits on AI file writes, `.data` restores, and `.rna` bundle uploads.

---

## 💡 Quick Start Tips

1. **Manage AI Models**: Open `Control Panel → Manage AI Models` (or inside `RNA AI Settings`) to configure providers, prompts, fallback chains, live streaming, and parallel free-model racing.
2. **Per-App Remote Keys**: Inside any `.rna` or web app, open the Quick Menu (`Menu` or long-press `Back`) and select **Remote Keys** to cycle actions for color and media buttons.
3. **Backup & Phone Sync**: Open `Tools → Backup & Restore` or `Tools → Push Link / .rna` on the Android mobile app or web companion to clone your TV setup or beam links/`.rna` bundles in one tap.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `v4.0.8` (`versionCode 408`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
