# 🚀✨ RNA. TV — v4.0.3 "GitHub Releases & Showcase Web" Release

> **Direct updates from GitHub Releases and a brand-new home on the web! ✨ RNA. TV v4.0.3 upgrades the main app updater to extract release descriptions and APKs straight from GitHub Releases (keeping companion apps safely on EdVanced), launches a sleek translucent-glass showcase website with automatic Light & Dark mode, and bumps every file in the repository to `v4.0.3`.**

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.0.3-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.3/RNA-v4.0.3-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.0.3.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.3/RNA-v4.0.3.source-code.zip) | Full v4.0.3 repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Update | Modes |
| :--- | :--- | :--- |
| 🔄 **GitHub Releases Updater** | Extracts latest tag, full Markdown description & `*-github.apk` asset from `frosty-sys/rnatv` | TV, Mobile & Web Companion |
| 🧩 **Companion Apps Preserved** | Third-party partner apps (`app1..app20`), directory & wallpapers stay on `edvanced.ct.ws` | TV Updates Drawer & More |
| 🌐 **Showcase Website** | New pure HTML/CSS/JS site (`website/`) with frosted-glass top bar, auto Light/Dark & live release feed | Mobile & Desktop Browsers |
| 🔄 **Version Sync** | Unified **`v4.0.3` (`versionCode 403`)** across app, web, badges, docs & HTTP headers | App & Repository |

---

## 🎉 What's New in v4.0.3

### 🔄📦 Seamless GitHub Releases Updater (Main RNA. TV App)
No more manually duplicating release descriptions across servers!
- **Direct GitHub Releases API Parsing (`RnaUpdateManager`)**:
  - Fetches `https://api.github.com/repos/frosty-sys/rnatv/releases/latest` and automatically extracts the release tag, cleaned Markdown description body (stripping HTML comments & extracting a clean first-sentence summary), release page URL, and preferred `*-github.apk` download asset (falling back to any non-F-Droid APK asset if needed).
  - Gracefully falls back to `https://edvanced.ct.ws/update/description.html` / `description.txt` and `rna.apk` if GitHub is unreachable or rate-limited.
- **TV Updates Drawer (`TvUpdatesDrawer.kt`)**:
  - Main RNA. TV update checks now resolve the exact GitHub Release description and APK URL first, download directly into Downloads with proper redirect support, and display `Update source: GitHub Releases` (or `edvanced.ct.ws` when falling back).
  - **All companion apps (`app1..app20`) remain untouched on `edvanced.ct.ws`** with full InfinityFree anti-bot challenge handling intact.
- **Mobile Companion (`MobileCompanionScreen.kt`) & Local Web Companion (`RnaWebCompanionServer.kt`)**:
  - Mobile Updates resolves the exact GitHub Release APK URL and description in one flow.
  - Web Companion `/api/install/info` now exposes `githubApkUrl`, `releasePageUrl`, and `updateSource` alongside bundled `v4.0.3` release notes.

### 🌐✨ Brand-New Responsive Showcase Website (`website/`)
A fast, zero-build-step website tailored strictly to RNA. TV!
- **Translucent Frosted-Glass Design**: Sticky blurred top bar with the RNA. TV logo, bold tight-tracked display typography, luminous sky-blue interactive feature showcases, mobile slide-down menu, floating bottom download pill on scroll, and clean multi-column footer.
- **Automatic Light & Dark Mode**: Follows device color preference via `prefers-color-scheme: dark` automatically, with an optional `Auto / Light / Dark` override saved locally.
- **Interactive Feature Previews**: Live `Standard ↔ Ultra Lite` engine toggle, animated AI voice waveform & prompt cycling, `Remote / Xbox / PSP` Web Companion preview, RNA. Browser Adblock/PiP mockup, key remapper animation, real app screenshots carousel, expandable FAQ accordion, and a **motion Pause/Resume** button.
- **Live GitHub Release Integration**: Automatically fetches the latest release tag, APK file size, download link, and Markdown release notes safely (with built-in `v4.0.3` fallback).

### 🔄🏷️ Complete Repository-Wide `v4.0.3` Sync
- Bumped `versionCode = 403` and `versionName = "4.0.3"` in `app/build.gradle.kts` and matching Web Companion metadata/download name (`RNA-v4.0.3.apk`).
- Updated `README.md` (including `website/` in the project structure), `SECURITY.md`, `CONTRIBUTING.md`, `.github/ISSUE_TEMPLATE/bug_report.yml`, `AI_SYSTEM.md`, `assets/release-badge.svg`, bundled notes in `RnaWebCompanionServer.kt`, and HTTP `User-Agent` / `Client-Agent` headers in `RnaFreeAiRouter.kt` and `TvSearchDialog.kt`.

---

## 🛠️ Fixes, Stability & Performance
- **Host-Scoped InfinityFree Cookie Isolation**: `__test` cookies are now attached strictly to `edvanced.ct.ws` requests and never sent to GitHub API or CDN hosts.
- **Safer Redirect & Protocol Handling**: Increased redirect hops (up to 8) for GitHub Release CDN redirects and removed automatic `https:// → http://` downgrades on non-`edvanced.ct.ws` URLs.
- **Markdown-Aware Update Summary Extraction**: `RnaUpdateManager.extractFirstSentence` now skips headings, tables, badges, and dividers when building the short update reminder preview.
- **Consistent v4.0.x Foundation**: Preserves Full Screen controller toggles (v4.0.2), zero-Compose pure native View Ultra Lite Mode (v4.0.1), Continue Watching OFF by default, Browser Adblock/6-Tab Manager/Floating PiP, SMB/WebDAV streaming, AI Visual Triggers, and R8 shrinking fixes.

---

## 💡 Quick Start Tips
1. **Check for Updates via GitHub Releases**: On TV open **Updates → Check for Updates** (or on Mobile open the **Updates** tab). RNA. TV pulls the latest description and APK straight from GitHub Releases automatically.
2. **Preview the Website Locally**: Open `website/index.html` in any browser or deploy the `website/` folder to any static host. (Note: GitHub Pages is currently used by `.github/workflows/fdroid-repo.yml` for the F-Droid repository.)

---

## 📋 Upgrade & Compatibility Notes
- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `v4.0.3` (`versionCode 403`) • Android 6.0+ (API 23+) • Standard Compose, Pure-View Ultra Lite, Mobile & Web Companion.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
