# 🚀✨ RNA. TV — v4.0.6 "Flawless Widgets & Lightning-Fast WebDAV" Release

> **Continue Watching now sits properly above YouTube search when enabled, remote navigation and card focus are crisp and reliable, and WebDAV / network share streaming is heavily optimized with strict timeouts to prevent any TV lag or crashes! ✨**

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
| 📺 **Widget & Shelf Layout** | Continue Watching is now cleanly positioned above YouTube search when enabled | TV / Standard / Ultra |
| 🎮 **Remote Focus & D-Pad** | Perfect up/down/left/right card focus routing with zero corner jumps or glitches | TV |
| ⚡ **WebDAV & Server Speed** | Optimized OkHttp connection pooling, 8s timeouts, and non-blocking IO to eliminate TV lag | TV / File Explorer |
| 🌐 **Direct APK Download** | Website and update feeds point directly to `/releases/download/v4.0.6/RNA-v4.0.6-github.apk` | Web |

---

## 🎉 What's New in v4.0.6

### 📺✨ Perfectly Positioned Continue Watching Shelf
- **Above YouTube Search**: When enabled, the Continue Watching shelf sits proudly above the YouTube search bar, establishing a natural, TV-first layout hierarchy.
- **Robust Remote Focus**: Fixed all D-Pad focus traversal issues so pressing UP from recent apps/favorites lands smoothly on the active card / play button without jumping to screen corners.
- **Real Media & Watch Next**: Clean presentation of active media sessions, local video resumes, browser bookmarks, and Watch Next programs with zero placeholder clutter.

### ⚡🚀 Lag-Free WebDAV & Network Shares
- **Optimized Connection Pool**: Configured dedicated OkHttp connection pooling, keep-alive cleanup, and strict connect (8s) / read (15s) timeouts for WebDAV and HTTP streaming.
- **Crash-Proof Error Handling**: Wrapped all WebDAV directory PROPFIND parsing, SMB share browsing, and stream proxy requests in robust background execution (`Dispatchers.IO`) and exception guards so slow or unresponsive servers never lag or freeze the TV.

---

## 🛠️ Fixes, Stability & Performance
- **Version Bump to v4.0.6**: Synchronized `versionCode = 406`, app strings, companion server bundled notes, website headers, and CI release workflows.
- **Automated Workflow Run Triggers**: Configured clean true/false toggle flags (`AUTO_RUN_ON_COMMIT`, `AUTO_RUN_ON_TAG`, `AUTO_RUN_ON_RELEASE`) across build workflows.

---

## 💡 Quick Start Tips
1. **Enable Continue Watching**: Open **Control Panel → Home & Layout** and turn ON Continue Watching to see it appear above the YouTube search bar.
2. **Browse Network Shares**: Add your WebDAV or SMB server in **File Explorer → Network Shares** with zero fear of lag or thread blocking.

---

## 📋 Upgrade & Compatibility Notes
- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app — all saved chats, remotes, network shares, profiles, bookmarks, and launcher layouts are preserved.
- **📱 Version Info**: `v4.0.6` (`versionCode 406`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
