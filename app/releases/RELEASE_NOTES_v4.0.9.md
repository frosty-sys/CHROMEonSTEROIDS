# 🚀✨ RNA. TV — v4.0.9 "Slim APK, Smart Wallpapers & Table-Ready Release"

> **A lighter, faster RNA. TV with smart background wallpaper loading, a brand-new Wallpaper Gallery & jiggle manager, proper Markdown tables across TV, mobile, and web, and dramatically larger, more playable mobile web PPSSPP & Xbox controllers. ✨**

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.0.9-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.9/RNA-v4.0.9-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.0.9.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.9/RNA-v4.0.9.source-code.zip) | Full repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🖼️ **Slim APK Wallpapers** | Keeps 5 bundled wallpapers (`wp_03`, `wp_43`, `wp_27`, `wp_14`, `wp_24`) and auto-loads 38 more from GitHub Pages into persistent storage | Standard / Ultra |
| 🗂️ **Gallery, Jiggle & Omitted** | Adds **Manage Wallpapers** (jiggle & delete), **Wallpaper Gallery** (translucent green download overlay), and **Omitted Wallpapers** restore dialog | TV |
| 📊 **Markdown Tables Everywhere** | Responsive GFM pipe-table rendering with alignment, inline formatting, and horizontal scrolling | TV / Mobile / Web |
| 🎮 **Larger Web Controllers** | Ergonomic `dvw`/`dvh`/`vmin` scaling for mobile web **PPSSPP** and **Xbox** decks with safe-area padding and multi-touch safeguards | Mobile Web |

---

## 🎉 What's New in v4.0.9

### 🖼️ Slim APK Wallpaper System & Auto-Loader
Keeping every wallpaper bundled bloated the APK — now RNA. TV ships lean and loads the full collection seamlessly in the background.
- **5 Bundled Core Wallpapers**: Only `wp_03.jpg`, `wp_43.jpg`, `wp_27.jpg`, `wp_14.jpg`, and `wp_24.jpg` stay inside `assets/wallpapers/` for instant offline rendering (`wp_03.jpg` is the new default).
- **38 Hosted Wallpapers + `wp_list.txt`**: All remaining wallpapers live on GitHub Pages (`/rnatv/wallpapers/`) and are indexed via a comma-separated `wp_list.txt`.
- **Setup Wizard & Control Panel Toggles**: **Auto-load Wallpapers** sits alongside **Single-Row Home** in the Setup Wizard (ON by default) and directly above **Set RNA. TV as Default Launcher** in both Control Panel dialogs. Clicking **Next** in setup starts downloading immediately in an app-scoped coroutine so downloads finish even after setup closes.
- **Persistent Boot Checks & Live Updates**: Every app launch checks for missing wallpapers when enabled, writing atomically (`.tmp` → rename) into `filesDir/wallpapers/` so wallpapers survive APK updates. Each downloaded wallpaper pops into the grid one by one in real time.

### 🗂️ Manage Wallpapers, Gallery & Omitted Wallpapers
Three always-available D-pad buttons sit at the bottom of the static Wallpapers screen regardless of the Auto-load toggle.
- **Manage Wallpapers**: Toggles iPhone-style jiggle rotation (disabled automatically when **Ultra** animations are off) with a crisp `✕` badge on focused cards and an RNA. TV confirmation dialog (**"Delete this wallpaper?"**). Deleting removes local files and adds the wallpaper to your omitted list so auto-load never re-downloads it.
- **Wallpaper Gallery**: Streams downsampled remote thumbnails (`480×270`, `RGB_565`) without permanently saving them. Undownloaded wallpapers show a subtle translucent green overlay and **Download** badge; clicking downloads atomically to `filesDir/wallpapers/`, clears any omitted flag, and updates the main grid live.
- **Omitted Wallpapers**: Lists deleted/hidden wallpapers with one-click **Restore** to un-hide bundled assets or re-download hosted ones.

### 📊 Markdown Tables Across All 3 Platforms
Release notes and AI responses containing Markdown tables now render crisply everywhere.
- **Native Compose (TV & Mobile App)**: Added full GFM pipe-table parsing and horizontally scrollable M3 dark tables in `RnaMarkdownText.kt` with column alignment, subtle borders, header highlight, zebra striping, and inline formatting (`**bold**`, `*italic*`, `` `code` ``, links).
- **Mobile Web Companion & RNA TV Website**: Upgraded `renderMarkdown()` and `renderMarkdownSafe()` with strict HTML escaping, escaped-pipe support, column alignment, and responsive scrollable `.md-table-wrap` styling.

### 🎮 Ergonomic Mobile Web PPSSPP & Xbox Controllers
- **Larger Playable Controls**: Rebuilt controller sizing in `web_companion/styles.css` using responsive `dvw`/`dvh`/`vmin` CSS custom properties so bumpers, triggers, analog sticks, slideable D-pad, PSP knurled nub, face clusters, Guide orb, and Start/Select buttons scale up cleanly on 16:9 and 20:9 phones.
- **Portrait Auto-Rotate & Multi-Touch Safety**: Fixed portrait auto-rotation to use `100dvh`/`100dvw` with axis-swapped sizing variables and `env(safe-area-inset-*)` padding, plus added `lostpointercapture` cleanup in `web_companion/app.js` so multi-touch inputs never get stuck.

---

## 🛠️ Fixes, Stability & Performance

- **Removed Legacy Wallpaper Loader**: Eliminated the old `edvanced.ct.ws/wallpapers/` batch fetcher and `"Load More Wallpapers (+5)"` button from `WallpaperCustomizerDialog`.
- **Path Traversal & Image Validation**: Every `wp_list.txt` filename is validated against a strict regex and canonical directory check, and every download validates JPEG/PNG/WebP magic bytes and max size before atomic rename.
- **Safe Default Fallback**: Existing installs referencing the moved `wp_01.jpg` asset gracefully fall back to bundled `wp_03.jpg` until `wp_01.jpg` is downloaded.
- **Low-RAM Thumbnail Decoding**: Wallpaper grids decode downsampled `480×270` `RGB_565` bitmaps to keep 1–2 GB TV boxes smooth.

---

## 💡 Quick Start Tips

1. **Manage or Download Wallpapers**: Open **Control Panel → Wallpapers Gallery**, then scroll to **Manage Wallpapers**, **Wallpaper Gallery**, or **Omitted Wallpapers**.
2. **Toggle Auto-Load Anytime**: Open **Control Panel** and flip **Auto-load Wallpapers** right above **Set RNA. TV as Default Launcher**.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `v4.0.9` (`versionCode 409`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
