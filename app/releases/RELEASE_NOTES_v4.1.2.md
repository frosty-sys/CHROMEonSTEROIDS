# 🚀✨ RNA. TV — v4.1.2 "Failsafe RNA Plugin & Fixed WebView D-Pad" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.1.2 introduces the standalone pure-Java RNA Plugin v0.01 failsafe launcher to protect TVs from boot loops, restores reliable native-first spatial D-pad navigation across the Browser and .rna apps, removes the redundant Browser Home button, and automatically extracts and saves real website logos for AI-created apps.**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.1.2-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.2/RNA-v4.1.2-github.apk) | Main launcher with in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.01-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.2/RNA-Plugin-v0.01-github.apk) | Optional pure-Java failsafe HOME launcher |
| 📂 **Source Code Archive** | [`RNA-v4.1.2.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.2/RNA-v4.1.2.source-code.zip) | Full repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🛡️ **RNA Plugin v0.01** | Standalone pure-Java + legacy XML failsafe HOME launcher with crash-loop circuit breaker, recovery ladder, and built-in ADB console | TV / Separate APK |
| 🎮 **WebView D-Pad Engine** | Unified `RnaWebViewDpadHelper` with `Auto` / `Native` / `Spatial` modes, open Shadow DOM + iframe scanning, and `evaluateJavascript` injection | Browser & `.rna` Apps |
| 🧹 **Browser Toolbar Cleanup** | Removed redundant **Home** button from both the embedded Browser and `.rna` container top bars | Standard / Ultra |
| 🖼️ **AI Auto-Logo Extraction** | Automatically parses `apple-touch-icon`, `manifest.json`, favicons, and `og:image`, saving real downsampled PNG icons locally | AI App Creator |
| ⚙️ **Safe ADB Controls** | Gates **Kill Stock Launcher** behind RNA Plugin with **Disable** vs **Uninstall** options and adds **Set Plugin as Default Launcher** | RNA ADB |

---

## 🎉 What's New in v4.1.2

### 🛡️ Standalone Failsafe Launcher — RNA Plugin `v0.01`
Built as an independent zero-dependency pure-Java module (`com.frostysys.rnaplugin`) using classic legacy XML Views so it stays responsive even on the slowest low-RAM TVs:
- **Crash-Loop Circuit Breaker**: Uses synchronous `SharedPreferences.commit()` launch timestamps (`< 6000ms` bounce-back trips Safe Fallback Mode; `> 15000ms` resets healthy count).
- **Escalating Recovery Ladder**: Places **Restore RNA** strictly first above your apps grid, backed by **Clear RNA Storage**, **Check Latest RNA TV APK** (GitHub Releases / `update.json` with atomic download and pure-Java `ContentProvider`), **Uninstall**, and **Install Downloaded RNA TV**.
- **Built-In Emergency ADB Recovery**: Lightweight pure-Java TCP ADB console (`CNXN`/`AUTH`/`OPEN`/`WRTE`/`OKAY`/`CLSE`) with quick recovery actions to re-enable stock launchers, clear RNA TV data, list home handlers, or reboot.
- **First-Time Setup Wizard**: 3-step D-pad navigable wizard covering plugin purpose, Install Unknown Apps, Accessibility Service, and optional ADB setup.
- **Hardcoded in More Apps & Auto Update Check**: Install RNA Plugin straight from **Updates → More Apps** with live status badges (`Not Installed` / `Installed v0.01` / `Update Available`). When installed, RNA TV checks `update/plugin.txt` and notifies you only when a newer plugin version is published.

### 🎮 Fixed WebView D-Pad Navigation
- **Isolated `RnaWebViewDpadHelper`**: Cleanly separates D-pad handling from other WebView features and uses `evaluateJavascript(...)` consistently across both **Browser** and compiled `.rna` apps.
- **Native-First Spatial Engine (`__rnaSpatialV3`)**: Sends cancelable `Arrow*` / `Enter` `KeyboardEvent`s first for TV-native sites, falling back to enhanced spatial scanning across ARIA controls, `[onclick]`, `contenteditable`, `video`/`audio[controls]`, `cursor: pointer` tiles, open Shadow DOM trees, and same-origin iframes.
- **Per-App Engine Toggle**: Switch between `Auto`, `Native`, and `Spatial` right from the Quick Menu when D-Pad mode is active.

### 🖼️ Automatic Website Logos for AI-Created Apps
- **Fixed Override Bug**: Clears SVG placeholder precedence when a URL is supplied so website logo detection always runs.
- **Multi-Source Icon Scoring**: Ranks `<link rel="apple-touch-icon">`, `<link rel="icon">`, web `manifest.json` icons, `og:image`, and `<origin>/favicon.ico`, rejecting invalid HTML responses and saving downsampled `192×192` PNG icons locally in internal storage.

---

## 🛠️ Fixes, Stability & Performance

- **Browser D-Pad Regression**: Replaced broken `loadUrl()` JS injection and mismatched return-value checks in `TvBrowserTab.kt` with `evaluateJavascript` via `RnaWebViewDpadHelper`.
- **Update Asset Filtering**: `RnaUpdateManager.parseGitHubReleaseJson` and `RnaRecoveryUpdater` now strictly exclude `plugin` APKs when selecting RNA TV updates.
- **Redundant Browser Home Button Removed**: Cleaned up the Browser top toolbar in both `WebContainerActivity.kt` and `TvBrowserTab.kt`.
- **Dual-APK CI Pipeline**: Updated `.github/workflows/build.yml` and `build4.yml` to build, align, sign, and attach both `RNA-v4.1.2-github.apk` and `RNA-Plugin-v0.01-github.apk`.

---

## 💡 Quick Start Tips

1. **Install RNA Plugin**: Open **Updates → More Apps → RNA Plugin → Download**.
2. **Protect Against Boot Loops**: Complete the 3-step RNA Plugin setup wizard, then open **RNA ADB → System Default Home App → Set Plugin as Default Launcher**.
3. **Disable or Uninstall Stock Launcher Safely**: In **RNA ADB**, tap **Kill Stock Launcher** once RNA Plugin is installed to choose between disabling or uninstalling the stock launcher.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved profiles, apps, layouts, paired remotes, and settings are preserved.
- **📱 Version Info**: `RNA. TV v4.1.2` (`versionCode 412`) • `RNA Plugin v0.01` (`versionCode 1`) • Android 6.0+ (API 23+).
- **💬 Feedback & Issues**: Open an issue on [GitHub Releases](https://github.com/frosty-sys/rnatv/releases) with your TV model and Android version.
