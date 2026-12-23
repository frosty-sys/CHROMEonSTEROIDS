# 🚀✨ RNA. TV — v4.1.3 "Clean APK Update Feeds & Auto Plugin Sync" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.1.3 fixes the update download bug where website, mobile, web companion, and TV updates could pick the RNA Plugin APK instead of RNA. TV, adds automatic latest-plugin feed generation (`update/plugin.json` and `update/plugin.txt`), and ensures release templates and notes always include direct plugin download links.**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.1.3-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.3/RNA-v4.1.3-github.apk) | Main launcher with in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.01-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.3/RNA-Plugin-v0.01-github.apk) | Optional pure-Java failsafe HOME launcher |
| 📂 **Source Code Archive** | [`RNA-v4.1.3.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.3/RNA-v4.1.3.source-code.zip) | Full repository snapshot |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.3/RNA-v4.1.3-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.3/RNA-Plugin-v0.01-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.1.3/RNA-v4.1.3.source-code.zip)**

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🐛 **Update APK Routing Fix** | Website, Mobile, Web Companion, and TV main updater now strictly download `RNA-v*.apk` only — never `RNA-Plugin-*.apk` | Web / Mobile / TV |
| 🔄 **Auto Plugin Update Feed** | `generate_update_feed.py` now publishes `update/plugin.json` and `update/plugin.txt` from the latest available GitHub release containing a plugin APK | GitHub Pages / TV |
| 🛡️ **More Apps & ADB Downloads** | RNA Plugin stays available in **Updates → More Apps** and **RNA ADB**, synced automatically from `update/plugin.json` with GitHub Releases fallback | TV |
| 📝 **Template & Docs Updates** | Release template and notes include direct RNA Plugin download links alongside the updated `README.md` feature guide | Releases / Docs |

---

## 🎉 What's New in v4.1.3

### 🔄 Automatic Latest-Plugin Update Feed
- **Auto-Generated `update/plugin.json` & `update/plugin.txt`**: `.github/scripts/generate_update_feed.py` now scans the latest GitHub release (and up to 30 recent non-draft releases if the newest release doesn't bundle a plugin asset) to publish `update/plugin.json` and `update/plugin.txt` alongside `update.json` on every website deploy.
- **Zero-Rate-Limit Plugin Checks on TV**: `RnaUpdateManager` now reads `update/plugin.json` first to resolve the exact latest RNA Plugin version and download URL, falling back gracefully to `update/plugin.txt` and the GitHub Releases API when needed.
- **Gradle Trigger Sync**: `.github/workflows/deploy-website.yml` now watches `plugin/build.gradle.kts` so plugin version bumps automatically refresh the published website feed.

### 📝 Release Template & Plugin Links
- **Standardized Quick-Download Links**: `app/releases/TEMPLATE.md` and `v4.1.3` release notes include both the **Downloads** table row and quick-download links for `RNA-v4.1.3-github.apk`, `RNA-Plugin-v0.01-github.apk`, and `RNA-v4.1.3.source-code.zip`.

---

## 🛠️ Fixes, Stability & Performance

- **Root Cause Fixed in `generate_update_feed.py`**: Previously `pick_best_apk` scored any `*-github.apk` equally without excluding `plugin`, so `RNA-Plugin-v0.01-github.apk` sorted alphabetically before `RNA-v*.apk` and poisoned `update.json`. It now strictly excludes plugin assets and prefers `RNA-v*-github.apk`.
- **Website Download Protection**: `website/app.js` now filters out any asset or URL containing `plugin` across `pickPreferredApk`, `applyReleaseData`, and `loadLatestRelease`, falling back to the direct `RNA-v*.apk` URL if a feed is ever stale.
- **TV, Mobile & Web Companion Guards**: `RnaUpdateManager.parsePagesUpdateJson`, `RnaWebCompanionServer.handleInstallInfo`, `TvUpdatesDrawer`, and `MobileCompanionScreen` all enforce explicit plugin exclusion so main Download/Update buttons only ever deliver the RNA. TV APK.
- **RNA Plugin Recovery Updater Fix**: `RnaRecoveryUpdater.java` now reads `apk_url` (matching `update.json`) in addition to `apkUrl`/`downloadUrl` while continuing to reject plugin APKs.

---

## 💡 Quick Start Tips

1. **Update RNA. TV**: Use the **Download APK** button on the website, the **Install** tab on the Web Companion, Mobile Updates, or TV **Updates** — all deliver `RNA-v4.1.3-github.apk` only.
2. **Install or Update RNA Plugin**: On TV, open **Updates → More Apps → RNA Plugin** or launch **RNA ADB** to install/update the latest `RNA-Plugin-*.apk`.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `RNA. TV v4.1.3` (`versionCode 413`) • `RNA Plugin v0.01` (`versionCode 1`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
