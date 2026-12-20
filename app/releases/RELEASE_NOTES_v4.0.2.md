# 🚀✨ RNA. TV — v4.0.2 "Immersive Controller" Release

> **Play and navigate completely distraction-free! ✨ RNA. TV v4.0.2 adds a crisp one-tap Full Screen button across every controller mode on both the Android Phone Companion and the QR Local Web Companion, while syncing every version tag, badge, doc, and network header to `v4.0.2`.**

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.0.2-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.2/RNA-v4.0.2-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.0.2.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.2/RNA-v4.0.2.source-code.zip) | Full v4.0.2 repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Update | Modes |
| :--- | :--- | :--- |
| 📱 **Phone Companion** | One-tap **Full Screen** toggle hiding status & nav bars edge-to-edge | TV Remote, Xbox/PPSSPP & PSP |
| 🌐 **Web Companion** | Matching browser **Full Screen** toggle synced with `fullscreenchange` events | TV Remote, Xbox/PPSSPP & PSP |
| 🔄 **Version Sync** | Unified **`v4.0.2` (`versionCode 402`)** across app, web, badges, docs & HTTP headers | App & Repository |
| ⚡ **v4.0.1 Foundation** | Zero-Compose pure native View Ultra Lite Mode, Continue Watching OFF by default & updated README | Standard & Ultra TV |

---

## 🎉 What's New in v4.0.2

### 🖥️🎮 One-Tap Full Screen Mode (Android App & Local Web Companion)
Stop accidentally swiping the status bar or navigation bar mid-game!
- **Android Phone Companion (`RnaPhoneControllerScreen`)**:
  - Added a dedicated **Full Screen / Exit Full Screen** icon button to **TV Remote (Portrait)**, **Xbox / PPSSPP Dual-Stick Deck (Landscape)**, and **PSP Handheld Deck (Landscape)**.
  - Uses `WindowInsetsControllerCompat` with `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` on both the controller `Dialog` window and host `Activity` window, removing system-bar padding when active so decks span edge-to-edge.
  - Automatically restores system bars when you exit Full Screen or close the controller.
- **QR-Scannable Local Web Companion (`index.html`, `styles.css`, `app.js`)**:
  - Added matching Full Screen buttons inside **TV Remote**, **Xbox / PPSSPP**, and **PSP** headers powered by the standard + vendor-prefixed Fullscreen API (`navigationUI: "hide"`).
  - Listens to `fullscreenchange` / `webkitfullscreenchange` so the icon, label, and active highlight stay accurate even when exiting via browser gesture or `Esc`.
  - Gracefully shows a short toast on browsers without element fullscreen support and automatically exits fullscreen when closing the remote modal.

### 🔄🏷️ Complete Repository-Wide `v4.0.2` Sync
- Bumped `versionCode = 402` and `versionName = "4.0.2"` in `app/build.gradle.kts` and matching defaults/download filename (`RNA-v4.0.2.apk`) in the Web Companion.
- Updated `README.md`, `SECURITY.md`, `CONTRIBUTING.md`, `.github/ISSUE_TEMPLATE/bug_report.yml`, `AI_SYSTEM.md`, `assets/release-badge.svg`, and bundled offline notes in `RnaWebCompanionServer.kt`.
- Updated outbound `User-Agent` and `Client-Agent` headers in `RnaFreeAiRouter.kt` and `TvSearchDialog.kt` to report `4.0.2`.

---

## 🛠️ Fixes, Stability & Performance

- **Proper Dialog Window Fullscreen**: Targets the Compose `DialogWindowProvider` window in addition to the host `Activity` window so system bars actually hide inside the modal controller overlay.
- **Consistent v4.0.1 & v4.0 Platform**: Keeps zero-Compose native Android View Ultra Lite Mode (with optional custom XML animations toggle), Continue Watching OFF by default, Browser Adblock/6-Tab Manager/Floating PiP, SMB/WebDAV streaming, AI Visual Triggers, and R8 shrinking rules intact.

---

## 💡 Quick Start Tips

1. **Go Full Screen on Mobile**: Open **RNA Controller** → connect to your TV → tap the **Full Screen** icon in the top bar of TV Remote, Xbox/PPSSPP, or PSP mode. Swipe from an edge anytime to peek at system bars.
2. **Go Full Screen in the Browser**: Scan the TV QR code → open any controller mode → tap the **Full Screen** icon in the top bar (or press `Esc` / tap again to exit).

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `v4.0.2` (`versionCode 402`) • Android 6.0+ (API 23+) • Standard Compose, Pure-View Ultra Lite, Mobile & Web Companion.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
