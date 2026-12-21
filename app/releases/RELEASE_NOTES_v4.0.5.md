# 🚀✨ RNA. TV — v4.0.5 "Real 1:1 Web Replicas, Mobile Polish & Clean Changelogs" Release

> **The RNA. TV website now showcases authentic, fully interactive 1:1 HTML/CSS/JS replicas of the real Android TV app, delivers a razor-clean mobile top bar with zero horizontal overflow, and eliminates duplicate Full Changelog lines across every GitHub Release workflow! ✨**

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.0.5-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.5/RNA-v4.0.5-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.0.5.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.5/RNA-v4.0.5.source-code.zip) | Full repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🖥️ **1:1 Website Replicas** | Six real interactive HTML/CSS/JS replicas matching RNA. TV's exact dark obsidian UI | Web |
| 📱 **Mobile Top Bar Fix** | Removed `Download APK` text on mobile and eliminated horizontal stretching down to 320px | Web |
| 🔁 **Clean Release Notes** | Workflows now check for an existing changelog before auto-generating another one | CI / Releases |
| 🌐 **Auto-Synced Updates** | Website & updater sync cleanly via GitHub Pages `update.json` with companion apps untouched | App & Web |

---

## 🎉 What's New in v4.0.5

### 🖥️✨ Authentic 1:1 Interactive Website App Replicas
Replaced every simplified demo card with pure HTML/CSS/JS replicas built directly from the app's exact obsidian color tokens (`#070A12`, `#0A0E17`, `#131823`, `#BAC3FF`), layouts, and interactive behaviors:

- **Hero — RNA. TV Home Launcher**: Switch between **Home**, **Apps**, and **Browser** tabs, click **Search** / **Controls** pills or HDMI/favorite tiles, view the live clock, and see live toast feedback. Toggling **Continue Watching Shelf** in Ultra Lite Controls updates this launcher preview immediately!
- **Ultra Lite Controls Dialog**: Exact row layout matching `UltraLiteLauncherActivity` and `item_ultra_control_row.xml`, including the **Standard / Ultra Lite** engine toggle and live switches for **Full Animations (Custom XML)**, **Pure Solid Backdrop**, **Low-RAM Bitmaps (RGB_565)**, **Ultra Lite File Manager** (OFF by default), **Ultra Lite AI App** (OFF by default), and **Continue Watching Shelf** (OFF by default).
- **RNA. AI Split-Pane TV App**: Authentic split-pane layout (`New Chat`, `History`, `Settings`, `Voice` / `Agent` / `Incognito` chips, `gemini-3.5-flash-lite` badge, quick prompts, and live interactive chat composer).
- **Web Companion Remote**: Matches `web_companion/index.html` with the green-dot `RNA Phone · P1` pill, segmented **D-Pad / Touchpad / Clip Beam** switcher, circular D-Pad, draggable Air-Mouse touchpad with cursor dot, Clip Beam sender, **Back / Home / Type / Mic** pills, and working `0–100%` volume slider.
- **6-Tab RNA. Browser**: Interactive tab strip (add up to 6 tabs, switch, close), URL bar, live **Adblock Shield** toggle that hides/shows a simulated banner ad and increments blocked count, and working **Floating PiP** overlay toggle.
- **Remote Key Remapper**: Real `HOME`, `VOLUME_UP`, `MIC`, and `MENU` rows with **Single / Double / Long** gesture chips and live action dropdowns.

### 📱🧹 Mobile Header & Zero-Overflow Responsive Polish
- **Decluttered Mobile Top Bar**: On viewports under `960px`, the `Download APK` text button is completely hidden from the sticky translucent header — leaving only the **RNA. TV** logo, wordmark, theme icon, and hamburger menu (with Download APK conveniently inside the slide-down drawer).
- **Zero Horizontal Stretching**: Enforced `overflow-x: clip`, `min-width: 0` grid/flex containment, and responsive breakpoints so no element stretches the page horizontally on compact phones (`320px+`).
- **Automatic Dark & Light Mode**: Automatically follows system `prefers-color-scheme` with a manual Auto / Light / Dark override saved locally.

### 🔁🛡️ Duplicate Changelog Prevention Across All Workflows
- **Workflow Guard (`check_notes`)**: Updated `.github/workflows/BUILD_TEST.yml`, `.github/workflows/build.yml`, and `.github/workflows/build4.yml` to inspect the existing GitHub Release body via `gh release view` and skip `generate_release_notes` whenever a `**Full Changelog**:` / `Full Changelog` line is already present.
- **Feed & Website Deduplication**: Added defensive deduplication in both `.github/scripts/generate_update_feed.py` and `website/app.js` (`renderMarkdownSafe`) so repeated changelog lines never render twice.

---

## 🛠️ Fixes, Stability & Performance
- **Version-Bump Script Sync**: Updated `.github/scripts/bump_version.py` regexes to cleanly match the new website element IDs with zero warnings and full idempotency.
- **Bundled Server Notes Updated**: Updated `RnaWebCompanionServer.kt` bundled release notes and fallback summary for `v4.0.5`.
- **No Unwanted Additions**: Zero Gemini website branding, zero Windows/macOS downloads, and companion apps (`app1..app20`), directory, and wallpapers remain powered by `edvanced.ct.ws`.

---

## 💡 Quick Start Tips
1. **Try Live Synced Controls**: Toggle **Continue Watching Shelf** inside the **Ultra Lite Controls** replica on the website, then scroll back to the Hero launcher to see the shelf appear instantly.
2. **Explore Web Remote Modes**: Tap **Touchpad** in the remote preview and drag anywhere inside the pad to move the live TV cursor dot.
3. **Update In-App**: Open **Quick Controls → Updates** on your TV to pull the latest release straight from GitHub Pages `update.json` (with automatic fallback to GitHub Releases API and `edvanced.ct.ws`).

---

## 📋 Upgrade & Compatibility Notes
- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `v4.0.5` (`versionCode 405`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
