# 🚀✨ RNA. TV — v4.1.0 "Reliable Updates, Tagged Summaries & Clickable Links" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.1.0 fixes missing TV update notifications across both Standard and Ultra Lite modes, replaces first-dot summary truncation with dedicated summary tags so compact update cards always show the full highlights before clicking See all, and makes Markdown links clickable across TV, mobile, and web.**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.1.0-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.0/RNA-v4.1.0-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.1.0.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.0/RNA-v4.1.0.source-code.zip) | Full repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🔔 **Reliable TV Update Alerts** | Adds retry backoff, `ON_RESUME` & `NetworkCallback` re-checks, 30-min cache TTL, and native Ultra Lite update reminders | Standard / Ultra |
| 🏷️ **Tagged Release Summaries** | Uses `<!-- SUMMARY_START -->` / `<!-- SUMMARY_END -->` instead of splitting at the first period (`RNA.`) | TV / Mobile / Web |
| 👀 **See all Flow Everywhere** | Adds a **See all** button directly inside the update reminder popup and standardizes **See all** across TV, Mobile, and Web Companion | TV / Mobile / Web |
| 🔗 **Clickable Markdown Links** | Enables clickable, strictly validated `http://` and `https://` Markdown links and bare URLs, plus D-Pad link buttons on TV | TV / Mobile / Web |

---

## 🎉 What's New in v4.1.0

### 🔔 Reliable TV Update Notifications (Standard & Ultra Lite)
TVs often connect to Wi-Fi/Ethernet several seconds after boot and stay running in memory for days without restarting. v4.1.0 ensures update alerts show reliably in every mode:
- **Boot Retry & Network Watchers**: Both Standard (`GoogleTvLauncherScreen`) and Ultra Lite (`UltraLiteLauncherActivity`) retry update checks with backoff (`1.5s`, `5s`, `12s`, `25s`) and automatically re-check on `ON_RESUME` and when internet connectivity comes online via `ConnectivityManager.NetworkCallback`.
- **Ultra Lite Update Reminders**: Adds a lightweight native `AlertDialog` update reminder and scrollable full changelog dialog directly to `UltraLiteLauncherActivity` with zero Compose overhead.
- **Smart Cache TTL**: `RnaUpdateManager` now refreshes cached release info after 30 minutes instead of keeping stale data for the lifetime of a long-running TV process.

### 🏷️ Dedicated Release Summary Tags & `See all` Flow
Compact update notices previously stopped at the very first dot — cutting notes right after `RNA.`.
- **Explicit Summary Tags**: `app/releases/TEMPLATE.md` now wraps the 1–3 sentence release summary in `<!-- SUMMARY_START -->` and `<!-- SUMMARY_END -->`. Both `generate_update_feed.py` and `RnaUpdateManager` extract this block from the **raw** release notes *before* stripping HTML comments.
- **Smart Backward Compatibility**: Older untagged releases fall back to the full opening blockquote or prose paragraph instead of truncating at `RNA.` or version decimals.
- **Summary-First `update.json`**: GitHub Pages feeds now publish both `summary` (rich inline Markdown) and `first_sentence` (plain text for older app versions), and `RnaWebCompanionServer` derives its offline fallback directly from the bundled notes.
- **`See all` Button Everywhere**: Added **See all** directly inside `RnaUpdateReminderDialog` (without snoozing the reminder) and updated **More** → **See all** across the TV Updates Drawer, Mobile Updates tab, and Web Companion.

### 🔗 Clickable Markdown Links (App & Web)
- **Jetpack Compose (`RnaMarkdownText.kt`)**: `[label](https://...)` links and bare `https://...` URLs now use `LinkAnnotation.Url` with strict `http://` / `https://` validation and safe external launch handling (with a friendly Toast if no browser is installed on TV). HTML comments are stripped everywhere.
- **TV D-Pad Link Buttons**: `RnaFullChangelogDialog` (and the Ultra Lite native changelog dialog) automatically surface safe release links as remote-focusable buttons so TV users can open downloads and links without touching inline text.
- **Mobile Web Companion & RNA Website**: Both `web_companion/app.js` and `website/app.js` now use a placeholder-based inline Markdown formatter that strips HTML comments, prevents underscores/asterisks inside URLs or code spans from breaking formatting, validates `http://`/`https://`, and renders clickable `target="_blank" rel="noopener noreferrer"` links.

---

## 🛠️ Fixes, Stability & Performance

- **Fixed First-Dot Truncation (`RNA.`)**: Replaced the naive period-splitting regex in both `RnaUpdateManager.kt` and `.github/scripts/generate_update_feed.py` with tag-first extraction and safe word-boundary truncation.
- **Fixed Comment Stripping Order**: Summary extraction now runs *before* `stripHtmlComments()`, ensuring `<!-- SUMMARY_START -->` / `<!-- SUMMARY_END -->` tags are always detected cleanly.
- **Fixed Stale Fallback Notes**: Removed the outdated hardcoded fallback summary inside `RnaWebCompanionServer.kt` in favor of live extraction from `BUNDLED_LATEST_RELEASE_NOTES`.
- **Main-Thread Safe Network Callbacks**: Dispatches `ConnectivityManager.NetworkCallback` triggers onto the main `Looper` and cleanly unregisters callbacks on dispose/destroy.
- **Web Companion HTML Comments**: `renderMarkdown()` in `web_companion/app.js` now strips HTML comments so template markers never appear in the changelog dialog.

---

## 💡 Quick Start Tips

1. **Check Updates on TV**: Open **Control Panel → Updates** (or wait for the automatic reminder when a newer version is released) — click **See all** to read the full changelog and open release links with the remote.
2. **Authoring Future Releases**: Copy `app/releases/TEMPLATE.md` and keep your 1–3 sentence overview inside `<!-- SUMMARY_START -->` and `<!-- SUMMARY_END -->`.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `v4.1.0` (`versionCode 410`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on [GitHub Releases](https://github.com/frosty-sys/rnatv/releases) with your TV model, Android version, and active permissions so we can squash it fast!
