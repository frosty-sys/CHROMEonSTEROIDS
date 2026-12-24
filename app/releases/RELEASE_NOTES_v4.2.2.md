# 🚀✨ RNA. TV — v4.2.2 "SHA-256 Verification, Background Updates & Unified AI Palette" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.2.2 fixes SHA-256 checksum verification across fallback mirrors, moves RNA. TV and RNA Plugin downloads to an application-scoped background updater with persistent ready/checksum-failed prompts, and aligns the AI UI palette with the Control Panel and AI Manage theme (while keeping RNA Plugin at v0.04).**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.2.2-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.2/RNA-v4.2.2-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.04-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.2/RNA-Plugin-v0.04-github.apk) | Optional pure-Java failsafe HOME launcher (v0.04) |
| 📂 **Source Code Archive** | [`RNA-v4.2.2.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.2/RNA-v4.2.2.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.2/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.2/RNA-v4.2.2-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.2/RNA-Plugin-v0.04-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.2.2/RNA-v4.2.2.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.2.2/SHA256SUMS.txt)**

Verify downloads locally:
```bash
sha256sum -c SHA256SUMS.txt
```

---

## 🌟 At a Glance

| Area | Headline Fix | Modes |
| :--- | :--- | :--- |
| 🔐 **SHA-256 Checksum Lookup** | Always looks up metadata `targetFileName` first + Pages mirror fallback in `:plugin` | TV, Mobile, Plugin |
| ⬇️ **Background Updater** | Downloads survive drawer/app exit; silent completion with persistent reopen banner | Compose TV, Ultra-Lite, Plugin |
| ⚠️ **Checksum Failed Prompt** | Keeps staged APK on SHA-256 mismatch with **Install Anyway** & **Cancel** controls | TV, Mobile, Plugin |
| 🎨 **Unified AI Palette** | Aligns RNA AI & AI Manager dialogs with Control Panel neutral charcoal tokens | Compose TV |

---

## 🛠️ Changes in v4.2.2

- **Fixed SHA-256 mirror lookups**: `TvUpdatesDrawer`, `RnaUpdateManager`, and `RnaBackgroundUpdateManager` now resolve `SHA256SUMS.txt` using the release metadata asset filename (`targetFileName`) and original release URL instead of fallback mirror filenames (`rna.apk` / `plugin.apk`).
- **Added GitHub Pages checksum mirror to `:plugin`**: `RnaRecoveryUpdater.java` falls back to `https://frosty-sys.github.io/rnatv/update/SHA256SUMS.txt` when the primary release checksum URL is unavailable.
- **Kept staged APKs on SHA-256 mismatch**: Corrupt APKs, wrong package names, downgrades, and mismatched signing certificates are still strictly rejected and deleted. When only SHA-256 verification fails or cannot be fetched, the staged APK is kept and prompts `"SHA-256 checksum failed"` with **Install Anyway** and **Cancel** (deletes staged file).
- **Application-scoped background downloads**: Added `RnaBackgroundUpdateManager` (`:app`) and background executor + persisted prefs (`:plugin`). Downloads continue after closing drawers or leaving the app, never pop installers over other apps, and persist `READY` / `CHECKSUM_FAILED` state for a persistent banner/dialog on next reopen.
- **Control Panel AI palette alignment**: Updated `RnaAiTvAppScreen.kt` and `RnaFreeAiRouter.kt` dialogs to use Control Panel / AI Manage charcoal surfaces (`#10131C`, `#141620`, `#1A1C28`, `#1C2030`, `#28FFFFFF`), muted labels (`#9E9FAF`), and white focus pills with `#10131C` text.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV installation.
- **📱 Version Info**: `RNA. TV v4.2.2` (`versionCode 422`) • `RNA Plugin v0.04` (`versionCode 4`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Open an issue on GitHub with your TV model, Android version, and active mode.
