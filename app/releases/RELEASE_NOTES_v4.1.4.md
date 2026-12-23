# 🚀✨ RNA. TV — v4.1.4 "Fast Indexed More Apps & Clean RNA Branding" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.1.4 completely removes all remaining legacy third-party branding, URLs, and anti-bot challenge code across the app, website, and docs, and upgrades More Apps to fast GitHub Pages discovery via `apps/apps.txt` so RNA. TV loads only the app folders that actually exist instead of probing 20 slots.**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.1.4-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.4/RNA-v4.1.4-github.apk) | Main launcher with in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.01-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.4/RNA-Plugin-v0.01-github.apk) | Optional pure-Java failsafe HOME launcher |
| 📂 **Source Code Archive** | [`RNA-v4.1.4.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.4/RNA-v4.1.4.source-code.zip) | Full repository snapshot |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.4/RNA-v4.1.4-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.4/RNA-Plugin-v0.01-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.1.4/RNA-v4.1.4.source-code.zip)**

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| ⚡ **Fast More Apps (`apps/apps.txt`)** | Reads comma-separated folder names from `apps/apps.txt` and loads each folder's `name.txt`, `description.txt`, optional logo, and APK in parallel | TV / GitHub Pages |
| 🧹 **Zero Legacy Branding** | Removed all remaining legacy names, comments, old host URLs, and anti-bot challenge/cookie code across app, website, and docs | App / Web / Docs |
| 🔄 **Auto `apps/apps.json` Index** | `generate_update_feed.py` indexes folders listed in `apps/apps.txt` so any APK or logo filename resolves immediately with zero extra probes | GitHub Pages |
| 🌐 **Updated Mobile Directory & About** | Mobile **Explore Directory** and **About** WebViews now load cleanly from `frosty-sys.github.io/rnatv/` | Mobile |

---

## 🎉 What's New in v4.1.4

### ⚡ Fast Indexed More Apps on GitHub Pages (`apps/apps.txt`)
Just like `wallpapers/wp_list.txt` eliminates blind wallpaper probing, **More Apps** now lives inside `apps/` on the GitHub Pages website:
- **`website/apps/apps.txt`**: Comma-separated list of app folder names inside `website/apps/` (starting with `plugin`).
- **Per-App Folder Layout**: Each folder contains `name.txt`, `description.txt`, optional `logo.png` (or `icon.png`), and the app's `.apk` file.
- **Instant Parallel Loading**: RNA. TV fetches `apps/apps.txt` first and loads **only** the listed folders in parallel — zero wasted requests probing `app1..app20`.
- **Automatic Filename Discovery (`apps/apps.json`)**: `generate_update_feed.py` scans every folder listed in `apps/apps.txt` during website deployment and publishes `apps/apps.json` so any `.apk` filename works out of the box (with fallback to `<folder>.apk` / `app.apk`, and automatic GitHub Releases linking for `plugin`).
- **RNA Plugin Folder (`website/apps/plugin/`)**: Ships with `name.txt` and `description.txt` while continuing to resolve the latest released `RNA-Plugin-v*.apk` from `update/plugin.json` / GitHub Releases.

### 🧹 Complete Removal of Legacy Branding
- **Code & Identifiers**: Renamed legacy assistant tags, engine objects, and submit helpers to clean `RnaVoiceAssistant` equivalents, and updated all remaining comments in `GoogleTvLauncherScreen.kt`, `RnaFreeAiRouter.kt`, `TvVoiceAssistantOverlay.kt`, `MobileCompanionScreen.kt`, and `AI_SYSTEM.md`.
- **Update & WebView Endpoints**: Replaced all old legacy host URLs across `TvUpdatesDrawer.kt`, `RnaUpdateManager.kt`, `MoreScreen.kt`, `website/app.js`, and `website/index.html` with `frosty-sys.github.io/rnatv/` and GitHub Releases URLs.
- **Removed Dead Anti-Bot Code**: Deleted the obsolete AES challenge solver, anti-bot cookie injection, `javax.crypto.*` imports, and `https:// -> http://` downgrades from `TvUpdatesDrawer.kt`.

---

## 🛠️ Fixes, Stability & Performance

- **Dynamic APK Download Filenames**: More Apps now saves and displays the actual APK filename (`targetFileName`) instead of hardcoding `app1.apk`, `app2.apk`, etc.
- **Dynamic Fallback Update URL**: `RNA_UPDATE_APK_URL` now derives from `BuildConfig.VERSION_NAME` on GitHub Releases rather than pointing to a hardcoded legacy host.
- **Smaller, Faster `TvUpdatesDrawer.kt`**: Removed ~120 lines of obsolete challenge/cookie/20-slot probing code and kept More Apps fast even on low-RAM Android TV boxes.

---

## 💡 Quick Start Tips

1. **Add a New App to More Apps**: Create `website/apps/<folder>/` with `name.txt`, `description.txt`, optional `logo.png`, and your `.apk`, then add `<folder>` (comma-separated) to `website/apps/apps.txt`.
2. **Browse More Apps on TV**: Open **Updates → More Apps** to load every listed app instantly.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `RNA. TV v4.1.4` (`versionCode 414`) • `RNA Plugin v0.01` (`versionCode 1`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
