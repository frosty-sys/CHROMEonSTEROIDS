# 🚀 RNA. TV — v3.8.4 Major Update

## 📦 Downloads

- 📱 **[Download Release APK (`RNA-v3.8.4-github.apk`)](https://github.com/frosty-sys/rnatv/releases/download/v3.8.4/RNA-v3.8.4-github.apk)** *(Supports in-app auto updates)*
- 📂 **[Download Source Code (`RNA-v3.8.4.source-code.zip`)](https://github.com/frosty-sys/rnatv/releases/download/v3.8.4/RNA-v3.8.4.source-code.zip)**

---

## ✨ What's New

### ⚡ Android 6+ Support, Ultra-Light TV Optimization & Background RAM Cleaner
- **Android 6.0 (Marshmallow, API 23) Compatibility**: Lowered minimum SDK to Android 6.0 with safe API guards across gesture services and download streams so older Android TV boxes run RNA. TV smoothly.
- **Auto-Kill Unused Background Apps & One-Tap RAM Cleaner**: Performance Mode and Ultra Mode now automatically clean unused background app processes and trim image memory caches when returning to Home, plus a manual **Free Unused TV RAM Now** button inside Control Panel → Performance & AI.
- **Full All-App Disk Caching**: Expanded instant Frame-1 icon & metadata caching from Favorites only to **all installed TV apps**, with automatic cleanup of uninstalled entries and `RGB_565` low-RAM decoding in Ultra Mode.
- **Ultra Mode Visual Parity**: Upgraded Ultra Mode to closely mirror the standard launcher aesthetic — seamless cinema wallpaper vignette, smoked-glass top bar pills, matched tile sizing, and full support for all 19 custom app icon shapes — while keeping zero animations and ultra-low memory footprint.

### 🧭 Built-In Interactive Help App & Standalone Browser App Mode
- **Interactive Help Guide App (Non-Techy Friendly)**: Added a dedicated **Help** app (in All Apps, not pinned to Favorites by default) explaining every RNA. TV feature — especially all **Functions, Triggers, Macros, Key Remapper, and Key Links** — in plain everyday language with live quick buttons to toggle or try every feature right away. Can be disabled anytime via **Control Panel → Performance & AI** or by **pressing and holding** the Help app icon.
- **Standalone Browser App Toggle**: Added a **Browser as Standalone App** switch in **Control Panel → Performance & AI** that removes Browser from the top bar tabs and converts it into a dedicated launcher app with a custom minimalist orbital compass icon.

### 🎨 Aesthetic & Typography Refinements
- **Cohesive TV Voice AI Glow**: Refined the TV Voice AI overlay aura to match RNA. TV's smoked-obsidian, frosted-white specular rim, and subtle Cyan under-diffusion aesthetic.
- **Crisp System Default Font on TV**: Fixed an issue where selecting Android TV's System Default font rendered UI labels overly bold; System Default now displays at crisp, balanced normal weight.
- **Clean `com.frostysys` Source Namespace**: Migrated internal package folders cleanly from `com.example` to `com.frostysys`.

### 🔔 Smart Update Reminders, Mobile Changelog & TV Download Scroll Fixes
- **Smart Update Reminders (TV & Mobile)**: Automatically cross-checks the installed app version against the remote changelog header (`vX.Y.Z- ...`). When a newer version is available, RNA. TV displays a clean **New Update Available** popup with the first-sentence highlight and **Update Now** / **Remind Me Later** (smart backoff: 1 → 2 → 4 → 8 days, capped at 8 days). Toggleable anytime in TV Control Panel and Mobile Settings.
- **First-Sentence Summary + "More" Full Changelog Popup**: Both TV and Mobile Updates screens now display a clean first-sentence summary with a **More** button to open the full changelog dialog.
- **Fixed Mobile Changelog Stuck on "Loading…"**: Mobile release notes now load immediately on launch and independently of APK downloads, with automatic InfinityFree stale-cookie retry and a manual Refresh button.
- **Fixed TV Scrolling During APK Download**: Downloading an update on TV no longer locks D-Pad focus or blocks vertical scrolling in the Updates drawer.

---

## 📋 Upgrade Notes
- **Direct Update**: Install over your existing RNA. TV installation or update directly via the in-app **Updates** drawer. All saved chats, paired remotes, triggers, fonts, and custom launcher layouts are fully preserved.
