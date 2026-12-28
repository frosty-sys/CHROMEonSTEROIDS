# Chrome on Steroids v0.17

<!-- SUMMARY_START -->
> **Chrome on Steroids v0.17 restores the Home button as the default top-left toolbar action, fixes AI Agent clicking in GeckoView mode, stops GeckoView extension popups from closing when scrolling upward, restyles the live voice user speech box to match the full-width Comet frosted glass card in blue (paired with the warm yellowish/amber AI reply card), and upgrades GeckoView to stable 162 (`162.0.20261214154921`).**
<!-- SUMMARY_END -->

## What's New

### GeckoView 162 & Stability Fixes
- Upgraded **GeckoView** from `150.0.20260511200624` to the latest stable **162 (`162.0.20261214154921`)** for faster rendering, newer web platform APIs, and updated security patches (updated `compileSdk` to `37`, kept `minSdk = 23` WebView support).
- Fixed **extension popups closing while scrolling up**: disabled bottom-sheet drag interception over the extension `GeckoView`, added a dedicated drag-only handle and close (`X`) button, and expanded popup height dynamically to 72% of the screen.

### Reliable AI Agent Clicking in GeckoView
- Added `geckoViewAddons` and `activeTab` permissions to the built-in `cos_agent` bridge extension (`v1.1.0`) and switched content injection to `document_end`.
- Added automatic on-demand script injection fallback when messaging tabs opened before bridge initialization.
- Upgraded DOM targeting and clicking with open Shadow DOM traversal, closest clickable ancestor resolution, instant `scrollIntoView`, full pointer/mouse click sequences with element coordinates, and anchor navigation fallback.
- Added automatic built-in bridge re-initialization and brief retry queueing when sending commands while the extension port is reconnecting.

### Comet-Style Live Voice Cards & Toolbar Default
- Restored the **top-left toolbar button** default to **Home** (still fully customizable in Settings).
- Replaced the small purple floating user speech bubble with a **full-width Comet frosted glass card** matching the exact dimensions, circular icon badge, rounded corners, and typography of the AI reply card — colored **bluish** for user speech and **warm yellowish/amber** for AI replies.
- Kept **Hide speech box while speaking** (default OFF) controlling only the user speech card and **Hide AI text display entirely** controlling only the AI reply card.

## Downloads
- `ChromeOnSteroids-v0.17-github-arm64-v8a.apk` (recommended for most modern phones)
- `ChromeOnSteroids-v0.17-github-armeabi-v7a.apk` (32-bit ARM devices)
- `ChromeOnSteroids-v0.17-github-x86_64.apk` (64-bit x86 emulators / Chromebooks)
- `ChromeOnSteroids-v0.17-github.apk` (universal GeckoView + WebView)
- `ChromeOnSteroids-v0.17-github-webview.apk` (lightweight WebView-only, `com.frostysys.chromeonsteroids2`)
- `ChromeOnSteroids-v0.17.source-code.zip`
- `SHA256SUMS.txt`

## Metadata
- `versionName`: `0.17`
- `versionCode`: `21`
