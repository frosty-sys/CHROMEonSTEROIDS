# 🚀✨ RNA. TV — v4.0.1 "Pure Native Ultra & Full Sync" Release

> **A huge polish and speed release on top of v4.0! ✨ Ultra Lite Mode is now a 100% pure native Android View launcher that completely bypasses Jetpack Compose on low-RAM TVs (with an optional custom XML animations toggle), RNA Controller drops redundant subtext on mobile & web, Continue Watching starts OFF by default, README & project structure are fully updated, and every version tag across the entire repository is locked at `v4.0.1`.**

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.0.1-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.1/RNA-v4.0.1-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.0.1.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.1/RNA-v4.0.1.source-code.zip) | Full v4.0.1 repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Update | Modes |
| :--- | :--- | :--- |
| ⚡ **Ultra Lite UI** | Rebuilt as **100% pure native Android Views** (`RecyclerView` + flat layouts, zero Compose!) | Ultra Performance TV |
| 🎞️ **Optional XML Anims** | Zero animations by default; opt-in **Full Animations (Custom XML)** toggle in Ultra Settings | Ultra Performance TV |
| 📱 **RNA Controller** | Cleaner header subtitle (`Remote & Xbox Gamepad`) without clutter | Android Phone & Web |
| 📺 **Home Screen** | **Continue Watching** shelf now **OFF by default** for a lighter, cleaner start | Standard & Ultra TV |
| 📖 **README & Docs** | Expanded feature guide + accurate current project structure tree | Repository Docs |
| 🔄 **Version Sync** | Unified **`v4.0.1` (`versionCode 401`)** across app, web companion, badges & HTTP headers | App & Repository |

---

## 🎉 What's New in v4.0.1

### ⚡🧊 Zero-Compose Native Android View Ultra Lite Mode
Old and low-RAM Android TVs deserve instant frame pacing — not Compose overhead.
- **Zero Jetpack Compose Initialization**: When Ultra Lite Mode is active on TV, `MainActivity` routes straight to **`UltraLiteLauncherActivity`** (`android.app.Activity`) **before** `enableEdgeToEdge()` or `setContent {}` ever run — no `ComposeView`, no `Recomposer`, and no `MaterialTheme` memory footprint.
- **Recycled Fixed-Size `RecyclerView` Architecture**: Home rows (**Favorites**, **Recent**, **Continue Watching**, **Smart Picks**), the **All Apps** grid, and the **Ultra Lite Control Panel** all use `RecyclerView` with `setHasFixedSize(true)`, `itemAnimator = null`, and flat single-level XML `ViewHolder`s (`item_ultra_app_tile.xml`, `item_ultra_control_row.xml`).
- **Minimal Overdraw & Zero Default Effects**: Flat solid-color selectors (`#0A0E17`, `#141923`, focused `#222E46` with `2dp` `#BAC3FF` stroke) with zero transitions, ripples, elevation shadows, blurs, or alpha fades by default.
- **Lazy Downsampled Low-RAM Icons (`UltraIconLoader`)**: Decodes icons and banners off the main thread with `inSampleSize` downsampling, optional **`RGB_565`** bitmaps to cut RAM in half, a bounded `LruCache` (capped at 12 MB), and recycled-`ViewHolder` tag checks to prevent stale icon flashes.
- **Opt-In Custom XML Animations Toggle**: Open **Controls → Ultra Settings → Full Animations (Custom XML)** *(OFF by default)* to opt into snappy GPU-composited XML animations (`res/anim/ultra_focus_in.xml`, `ultra_focus_out.xml`, `ultra_tab_enter.xml`, `ultra_dialog_enter.xml`) without touching Compose.
- **Instant Bidirectional Mode Switching**: Turning Ultra Lite **ON** in Standard Mode immediately launches `UltraLiteLauncherActivity` and finishes `MainActivity` to free Compose RAM; turning it **OFF** switches straight back to the Material 3 launcher with zero transition delay.
- **Built-In Native Views**: Includes Home (with optional YouTube Search, HDMI Input Switcher, Continue Watching, Recents, Favorites, and Smart Picks), All Apps grid, WebView **Browser** tab (with **`TvBrowserAdBlocker`** + cookie popup auto-dismiss), OK-long-press App Menu, Quick Search dialog, and RAM cleanup via `TvResourceOptimizer`.

### 🧼📱 Cleaner RNA Controller Header (Mobile & Web)
Focused, distraction-free UI across both companion experiences.
- **Trimmed Controller Subtitle**: Removed the redundant *"Material 3 Expressive"* prefix under **RNA Controller** so both the native Android Phone Companion and the QR-scannable **Local Web Companion** simply display **`Remote & Xbox Gamepad`**.
- **1:1 Parity Preserved**: Visual layout, pairing flow, Touchpad Air-Mouse, Clip Beam, Xbox & PPSSPP/PSP decks, and Tools/ADB workspace remain identical between mobile and web.

### 📺🔇 Continue Watching Off by Default
A cleaner, faster Home screen straight out of the box while keeping the full shelf just one toggle away.
- **Lighter Fresh Start**: The unified **Continue Watching** shelf is now **disabled by default** in `TvWatchNextHelper`, **Standard Mode**, and **Ultra Lite Mode**.
- **Zero Extra Background Polling**: When left off, Home skips Watch Next / media shelf loading and keeps focus landing cleanly on your apps.
- **Turn It On Anytime**: Enable it anytime from **Control Panel → Continue Watching**.

### 📖🗂️ README Overhaul & Repository-Wide `v4.0.1` Sync
Documentation and metadata now match everything RNA. TV actually ships!
- **Comprehensive `README.md` Update**: Added full documentation for the QR Local Web Companion, Zero-Compose Native View Ultra Lite Mode, Continue Watching & HDMI Input Switcher, Browser Adblock/6-Tab Manager/Floating PiP, SMB/WebDAV Network Shares, AI Visual Triggers (Gemini 3.5 Flash Lite), Smart Time-of-Day Picks, Persistent Screen Time & App Limits, Startup App Blocker, Auto-RAM Trim, Phone Companion upgrades, File Explorer with MKV subtitles, Screen Recording, Parental Controls, and Backup/Restore.
- **Accurate Project Structure**: Updated the `README.md` directory tree to match the current `com/frosty-sys/` layout, `app/releases/`, `app/src/main/assets/web_companion/`, and new native XML `res/anim/` and `res/layout/` files — and fixed the `LICENSE` link.
- **Cleaner Release Notes Template**: Removed F-Droid download links from `app/releases/TEMPLATE.md` and `RELEASE_NOTES_v4.0.1.md`.
- **Unified `v4.0.1` (`versionCode 401`) Everywhere**: Updated `app/build.gradle.kts`, Web Companion (`index.html`, `app.js`, `RnaWebCompanionServer.kt`), `SECURITY.md`, `CONTRIBUTING.md`, `.github/ISSUE_TEMPLATE/bug_report.yml`, `AI_SYSTEM.md`, widened `assets/release-badge.svg`, and updated HTTP `User-Agent` / `Client-Agent` headers in `RnaFreeAiRouter.kt` and `TvSearchDialog.kt`.

---

## 🛠️ Fixes, Stability & Performance

- **Lower RAM & Faster Cold Boot in Ultra Lite**: Eliminating Compose initialization and using downsampled `RGB_565` recycled `ViewHolder`s cuts memory footprint and prevents frame drops on older Android TV boxes.
- **R8 Shrinking & Release Builds**: Preserves the full ProGuard/R8 configuration from `v4.0` for clean minified builds (`smbj`, `mbassy`, BouncyCastle, and WebView JS bridges).
- **Zero Regressions to v4.0 Features**: Keeps QR Web Companion pairing, Browser Ad/Tracker/Cookie Blocker, 6-Tab Manager with session restore, Floating PiP Mini-WebView, SMB2/SMB3 & WebDAV Range streaming, AI Visual Triggers, persistent Screen Time, Startup App Blocker, and Auto-RAM Trim fully intact.

---

## 💡 Quick Start Tips

1. **Try Pure Native Ultra Lite Mode**: Open **Control Panel → Ultra Lite Mode** to switch to the zero-Compose Android View launcher; opt into smooth XML transitions anytime under **Ultra Settings → Full Animations (Custom XML)**.
2. **Toggle Continue Watching**: Open **Control Panel → Continue Watching** in either Standard or Ultra Lite Mode to switch the shelf on or off whenever you like.
3. **Launch the Local Web Companion**: Open **Devices & Controllers → RNA Controller** on TV and scan the QR code from any phone or tablet browser on the same Wi-Fi — no app install required.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `v4.0.1` (`versionCode 401`) • Android 6.0+ (API 23+) • Standard Compose & Pure-View Ultra Lite Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
