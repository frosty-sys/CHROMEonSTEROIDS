<!-- SUMMARY_START -->
> **Chrome on Steroids v0.03** ships transparent vector logos (zero square background boxes in-app), a launcher app name toggle (`Chrome on Steroids` ↔ `Chrome`), modern AI dropdowns with an aurora-dark Chat History sheet, a compact Voice Agent with agentic commands inside normal text chat, YouTube extra trailing-dot ad blocking, a View Source Binder crash fix with Copy/Download/Share/Wrap actions, standalone Web App windows with persistent notification controls, a modern 17-provider Secure DNS selector, and strict updater verification blocking legacy non-Chrome on Steroids APKs.
<!-- SUMMARY_END -->

# Chrome on Steroids v0.03

Released: 2026-12-25 · Android `versionCode 3` · Minimum OS: Android 6.0 (API 23) · Target SDK: 36

---

## Highlights

### Transparent Vector Logos & App Name Toggle
- Replaced opaque square PNG logos in-app with pure transparent vector/SVG drawables (`logo_chrome_steroids_vector.xml`, `logo_classic_chrome_vector.xml`, `website/assets/chrome-steroids-logo.svg`, and `classic-chrome-logo.svg`). The white adaptive background stays strictly on the phone home screen launcher layer (`ic_launcher_background.xml`).
- Trimmed built-in logo presets in **Settings → Appearance → App logo** to 2 clean icons (**Chrome on Steroids** and **Classic Chrome**), plus zero-permission Android Photo Picker custom logo selection.
- Added **Launcher app name** toggle (`Chrome on Steroids` ↔ `Chrome`) powered by manifest `<activity-alias>` entries so both icon and app label switch cleanly on supported launchers.
- Updated `website/index.html` and all 37 Help Center pages to use the transparent SVG emblem.

### Modern AI Dropdowns, Chat History & Compact Agentic Voice/Text AI
- Upgraded **Steroids on Chrome** menu (`showSheetMenu`) and model picker (`showQuickModelPicker`) from flat system `AlertDialog` boxes to sleek rounded dark popups and bottom sheets matching the aurora-dark AI theme.
- Added **Chat History** (`AiChatSession` persisted in `ChromeStore`) with a matching aurora-dark bottom sheet to browse, reopen, delete individual conversations, or clear all saved AI chats.
- Tapping the **microphone button** in normal AI chat now launches the **same compact `VoiceAgentDialog`** with animated equalizer bars, STT, and TTS.
- Enabled **agentic browser commands** directly inside normal text chat (`BrowserAgentHelper`) and added clean inline `**bold**` markdown rendering in AI replies instead of raw asterisks.

### Strict In-App Updater & Website Protection
- Fixed the root cause that caused the updater and website to download legacy `RNA-v4.x-github.apk` builds:
  - `ChromeUpdater.kt` now strictly requires `chromeonsteroids` in APK asset names, scans recent GitHub releases if `/releases/latest` is a legacy non-Chrome on Steroids release, and verifies `packageManager.getPackageArchiveInfo(apk)?.packageName == context.packageName` before accepting or installing any downloaded APK.
  - `.github/scripts/generate_update_feed.py` strictly filters for `chromeonsteroids` APK assets and falls back to local Gradle `v0.03` metadata if the latest GitHub release is legacy.
  - `website/app.js` ignores non-Chrome on Steroids feed entries and GitHub release assets so visitors always get the right APK.
- Generated `website/update.json` for `v0.03` (`ChromeOnSteroids-v0.03-github.apk`).

### YouTube Extra AdBlock, View Source Fix, Web Apps & 17 Secure DNS Providers
- **YouTube Extra AdBlock Dot Injection**: When AdBlocker is enabled, `AdBlocker.maybeInjectYouTubeDot()` automatically rewrites YouTube hostnames (`m.youtube.com/watch?...` → `m.youtube.com./watch?...`) without redirect loops.
- **View Source Crash Fix & Toolbar Actions**: Fixed `TransactionTooLargeException` by passing a cache file path (`EXTRA_HTML_FILE`) instead of raw HTML extras; added off-thread syntax highlighting plus **Copy**, **Download (`.html`)**, **Share**, and **Word Wrap** buttons.
- **Overflow Menu Fullscreen & Install / Create Shortcut**: Added **Fullscreen** to the top quick-action row and a Chrome-style **Install and create shortcut** sheet (available on all sites) offering:
  - **Install as Web App**: Opens a standalone chrome-free `WebAppActivity` with a persistent ongoing top notification featuring **Open in Chrome on Steroids** and **Copy URL** actions (runtime `POST_NOTIFICATIONS` on Android 13+).
  - **Create Shortcut**: Pins a home screen shortcut letting you choose **Open in Chrome on Steroids** or **Separate WebView window**.
- **Modern Secure DNS Selector**: Added `DnsCatalog.kt` with **17 DoH providers** (Cloudflare Standard/Security/Family, AdGuard Default/Unfiltered/Family, Quad9, Control D Ads/Malware, Mullvad Base/Adblock, NextDNS, OpenDNS Standard/FamilyShield, Google, plus Custom DoH URL) in a sleek bottom sheet with color-coded filter badges.

---

## Verification & Build
- Pure Kotlin + Android XML Views (`ViewBinding`, zero Jetpack Compose).
- Compatible with Android 6.0 Marshmallow (API 23) through Android 16 (API 36).
- Artifact: `ChromeOnSteroids-v0.03-github.apk` + `ChromeOnSteroids-v0.03.source-code.zip` + `SHA256SUMS.txt`.
