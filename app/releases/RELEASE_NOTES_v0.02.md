# Chrome on Steroids v0.02

**Release Date:** 2026-12-25  
**Version Code:** `2`  
**Minimum Android:** Android 6.0 (API 23)  
**Target Android:** Android 16 (API 36)  

## Highlights

### Branding, Turbo Serum Logo & Logo Picker
- **New Turbo Serum Logo:** Updated app launcher adaptive icon, legacy mipmaps (mdpi through xxxhdpi), in-app home screen mark, website assets, and repository branding to the Turbo Serum emblem on a crisp white background, with dark and clean Turbine variants.
- **Logo Picker in Settings:** Added **Settings → Appearance → App logo** so users can switch between 4 built-in Turbo Serum / Turbine presets or choose a custom image using the zero-permission Android Photo Picker (`PickVisualMedia`).
- **Legacy Cleanup:** Cleaned up remaining legacy prose references across source comments, documentation, website stylesheets, and release tooling while preserving repository URLs for seamless OTA update feeds and release links.

### Comet-Style First-Time Setup Wizard
- **5-Step Cosmic Onboarding Flow:**
  1. **Welcome Slider** showcasing the Chrome on Steroids logo and key capabilities.
  2. **AI Toggle** (*"Do you want AI slop?"* — *"We aren't a big fan, but it's your device, and it's your choice."*) with **Don't enable AI features** and **Enable AI features** options.
  3. **Search Engine Selection** with authentic icons for Google, Bing, DuckDuckGo, Brave, and Yahoo!.
  4. **Bookmarks Toggle** to show or hide shortcut bookmarks under the home search bar.
  5. **Optional Google Assistant Login** with skip option leading into an animated **"You are all set"** completion screen.
- Accessible anytime again from **Settings → Appearance → Run setup wizard again**.

### Voice Agent (Volume Button Trigger)
- **Comet-Style Voice Bottom Sheet:** Dark animated voice overlay with pulsing sound-wave equalizer bars, real-time speech recognition (`SpeechRecognizer`), spoken replies (`TextToSpeech`), and `SteroidsAiRouter` natural-language command execution.
- **Silent Action Execution:** Deterministic fast-path actions and JSON directives run directly in the browser without leaking raw command syntax into spoken or displayed output.
- **Volume Button Trigger:** Double-tap or long-press the hardware volume key to invoke the Voice Agent (configurable in Settings). Requests `RECORD_AUDIO` permission dynamically only when activated.

### Home Screen, Toolbar & Browser Engine Fixes
- **Removed Fake News Feed:** Stripped Discover articles and bloat from the home screen for a clean, focused New Tab page.
- **Authentic Search Engine Branding:** Installed **Plus Jakarta Sans** locally for the Google wordmark and added authentic multi-color vector icons for Bing, DuckDuckGo, Brave, and Yahoo!. Preserved full-color rendering in Settings rows.
- **Overflow Menu & Toolbar Fixes:** Fixed three-dots overflow menu alignment so it anchors cleanly to the right edge, and hid the duplicate plus/New Tab button in the top bar whenever the bottom toolbar is enabled.
- **Real Google Lens Launch:** Tapping the Lens icon launches the actual Google Lens app (`com.google.ar.lens` / Google Search fallback) with a graceful fallback if unavailable.
- **View Source Viewer:** Added **View Source** inside the overflow menu to inspect the active tab's raw HTML DOM in a dedicated viewer screen.

### Security, Ad Blocker & Chrome-Style Downloads
- **Site Info Popup:** Shows SSL/TLS certificate status and details, live per-origin Camera/Microphone/Location permission toggles, and an **About this site** overlay without leaving the active tab.
- **On-Demand WebView Permissions:** Properly handles `onPermissionRequest` and `onGeolocationPermissionsShowPrompt` per origin with runtime prompts only when requested by the webpage.
- **Upgraded Ad & Tracker Blocker:** Expanded filter lists, MIME-matched empty responses with CORS/no-store headers, cosmetic CSS ad and cookie-banner hiding, and live blocked tracker counter.
- **Chrome-Style Downloads:** Upgraded `DownloadManager` integration with cookies, `Referer`, MIME detection, `data:`/`blob:` support, and `ACTION_DOWNLOAD_COMPLETE` receiver (`RECEIVER_NOT_EXPORTED`). Redesigned `DownloadsActivity` with `StatFs` storage summary, **All / Videos / Audio / Images / Pages / Other** filter chips, category icons, and MIME-typed `FileProvider` opening.

## Artifacts
- **`ChromeOnSteroids-v0.02-github.apk`** — Signed universal release APK (v1 + v2 + v3 signatures for Android 6.0+ compatibility)
- **`ChromeOnSteroids-v0.02.source-code.zip`** — Complete GPL-3.0 source archive
- **`SHA256SUMS.txt`** — Verification checksums
