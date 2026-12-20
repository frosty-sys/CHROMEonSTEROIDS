# 🚀✨ RNA. TV — v4.0.4 "GitHub Pages Auto-Deploy & Rock-Solid Ultra Lite" Release

> **Zero-effort GitHub Pages publishing, a crash-free pure-View Ultra Lite Mode, full RNA. AI & File Explorer by default with opt-in Lite toggles, and automated version-bump CI! ✨ RNA. TV v4.0.4 fixes every snag in Ultra Lite and automates both website deployment and version updates end to end.**

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.0.4-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.4/RNA-v4.0.4-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.0.4.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.4/RNA-v4.0.4.source-code.zip) | Full v4.0.4 repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Update | Modes |
| :--- | :--- | :--- |
| 🌐 **Auto GitHub Pages** | New `deploy-website.yml` deploys `website/` + live `update.json` while preserving `/repo/` | Website & Updates |
| 🔄 **Pages Update Feed** | `RnaUpdateManager` checks `frosty-sys.github.io/rnatv/update.json` first (no API rate limits) | TV, Mobile & Web |
| ⚡ **Ultra Lite Crash Fix** | Fixed fatal `IllegalStateException` double-attach crash on launch + tighter memory & view pooling | Ultra Lite TV |
| 🧠 **Full AI & Files Default** | Keeps full RNA. AI & File Explorer by default; adds opt-in **OFF-by-default** Lite toggles in Ultra Settings | Standard & Ultra TV |
| 🤖 **Auto Version Bump CI** | New `bump-version.yml` + `bump_version.py` syncs active version references automatically on release | Repository Automation |

---

## 🎉 What's New in v4.0.4

### 🌐🚀 Automated GitHub Pages Website & Update Feed
No manual steps required — publishing to `main` or cutting a release deploys automatically!
- **New `.github/workflows/deploy-website.yml`**:
  - Deploys `website/` directly to the GitHub Pages root (`https://frosty-sys.github.io/rnatv/`) with `.nojekyll` enabled.
  - Runs `.github/scripts/generate_update_feed.py` to publish `update.json`, `description.txt`, and `description.html` directly from the latest GitHub Release (falling back to local release notes if the API is unavailable).
  - Preserves existing F-Droid repository files under `/repo/` so website updates never wipe out the F-Droid index.
- **Unified `.github/workflows/fdroid-repo.yml`**:
  - Builds the F-Droid repo into `_site/repo/` alongside `website/` and `update.json` inside the same `_site/` artifact so release workflows and website deploys never overwrite each other.
- **Seamless GitHub Pages Updater (`RnaUpdateManager.kt` & `website/app.js`)**:
  - Checks `https://frosty-sys.github.io/rnatv/update.json` first (zero GitHub API rate limits), falls back to GitHub Releases API, and keeps `edvanced.ct.ws` as a legacy fallback.
  - **Companion apps (`app1..app20`), the directory, and wallpapers remain untouched on `edvanced.ct.ws`.**

### ⚡🛠️ Crash-Free, Truly Lightweight Ultra Lite Mode
- **Fixed Fatal Launch Crash**: Fixed `IllegalStateException: The specified child already has a parent` caused by `ensureHomeView()` → `rebuildHomeView()` attaching the Home container before `switchTab()` attempted to add it a second time.
- **Safer & Leaner Memory Usage**:
  - Added a shared `RecyclerView.RecycledViewPool` across horizontal rows to cut view inflation overhead.
  - Tightened `UltraIconLoader` cache ceiling to **8 MB**, copied unscaled system `BitmapDrawable` bitmaps safely before caching, and checked `imageView.isAttachedToWindow` before posting decoded bitmaps.
  - Moved `customMap` updates onto the Main thread in `loadAppsAsync()` to prevent concurrent race conditions.
  - Guarded all `Dialog`, `Toast`, `startActivity`, and `TvResourceOptimizer` calls with lifecycle checks and safe casts.
  - Sanitized intent extras forwarded from `MainActivity` to `UltraLiteLauncherActivity`.

### 🧠📁 Full RNA. AI & File Explorer by Default (Optional Lite Toggles)
- **Default Experience Preserved**: Even when **Ultra Lite Mode** is active, opening **RNA. AI** or **File Explorer** now launches the full regular apps by default.
- **Two Opt-In Toggles in Control Panel → Ultra Settings (OFF by default)**:
  - `Ultra Lite File Manager` (`ultra_lite_use_lite_file_manager`)
  - `Ultra Lite AI App` (`ultra_lite_use_lite_ai_app`)
  - Available in both the pure-View Ultra Lite Control Panel and the standard Compose Control Panel.

### 🤖🔄 Automated Repository Version Bump Workflow
- Added `.github/workflows/bump-version.yml` and `.github/scripts/bump_version.py`.
- Automatically updates active version references (`app/build.gradle.kts`, Web Companion, HTTP headers, website fallback tag, `SECURITY.md`, `CONTRIBUTING.md`, bug report template, `AI_SYSTEM.md`, `assets/release-badge.svg`, and `README.md` APK links) on every published release or manual dispatch — while never modifying historical release notes or changelogs.
- Uses `[skip ci]` so automated version-bump commits never trigger infinite workflow loops.

---

## 💡 Quick Start Tips
1. **Enable GitHub Pages (one-time repo setting)**: In GitHub **Settings → Pages**, set **Source** to **GitHub Actions**. Every push to `website/` or new release publishes automatically to `https://frosty-sys.github.io/rnatv/`.
2. **Toggle Optional Lite Apps**: In Ultra Lite Mode open **Controls → Ultra Settings** to optionally enable **Ultra Lite File Manager** or **Ultra Lite AI App** (both stay OFF by default).

---

## 📋 Upgrade & Compatibility Notes
- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `v4.0.4` (`versionCode 404`) • Android 6.0+ (API 23+) • Standard Compose, Pure-View Ultra Lite, Mobile & Web Companion.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
