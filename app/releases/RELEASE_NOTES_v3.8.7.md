# 🚀 RNA. TV — v3.8.7 Release

### 📥 Downloads
- 📱 **[Download Release APK (`RNA-v3.8.7-github.apk`)](https://github.com/frosty-sys/rnatv/releases/download/v3.8.7/RNA-v3.8.7-github.apk)** *(Supports in-app auto updates)*
- 📂 **[Download Source Code (`RNA-v3.8.7.source-code.zip`)](https://github.com/frosty-sys/rnatv/releases/download/v3.8.7/RNA-v3.8.7.source-code.zip)**

---

### ✨ What's New in v3.8.7
- **ADB Tools TV App Overhaul**:
  - Renamed to **ADB Tools** with the new custom logo across standard and Ultra-Lite TV launchers.
  - Isolated into its own dedicated full-screen Activity with clean D-pad focus handling (fixes focus staying on the launcher when auto-connected).
  - Replaced single-shot shell AI with a full **Conversational Agentic ADB AI** that chats naturally, writes and runs scripts, inspects output, and modifies previous changes across turns.
- **Lightweight Default Gemini API Models**:
  - Updated Gemini API key model options to lightweight fast models by default: **Gemini 3.5 Flash-Lite** (default), **Gemini 3.6 Flash**, **Gemini 4 Hydrogen**, **Gemini 3.5 Flash**, **Gemini 2.5 Flash-Lite**, and **Gemini 2.5 Flash**.
- **Redesigned Mobile ADB Companion**:
  - Clean two-stage flow: opens directly into a focused Connection screen, then launches a structured **4-tab workspace** (**Tools**, **Shell & AI**, **System**, **Settings**).
  - Dedicated full-screen tool sub-windows for **Send File**, **Install APK**, **Screenshot**, **TV Screen Recording** (records live until stopped, then transfers the MP4 straight to your phone's Movies folder), **App Manager** (Disable/Enable/Uninstall/Force Stop/Launch), and **ADB Remote**.
- **New System-Wide Button Remapper Actions (Works Across All Apps)**:
  - **Universal Mouse Cursor**: System-wide mouse cursor using your selected RNA Browser cursor design — D-pad moves cursor, OK clicks, **double-click Up/Down/Left/Right scrolls**, and **Back** always dismisses the cursor cleanly.
  - **Take Screenshot**: Captures the screen across any app and saves PNG directly to **Downloads**.
  - **Screen Recording**: Opens a D-pad-controllable **"Start screen recording?"** confirmation popup with a **"Show recording timer"** toggle (displays a red `MM:SS` badge at top-left while recording). Press the remapped button again anytime to stop and save the MP4 to **Downloads**.
