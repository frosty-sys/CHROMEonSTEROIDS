# Chrome on Steroids v0.15

<!-- SUMMARY_START -->
> **Chrome on Steroids v0.15 introduces compressed per-ABI GeckoView builds (~60–70 MB) with automatic ABI-aware updates, a separate package name for the WebView-only edition, cross-edition `.data` Backup & Restore, full Chrome-style Site Settings with real runtime permission granting, per-site WebView switching, dynamic Firefox theme tinting, a 1:1 default-browser Settings card, and a cleaned-up dark-mode Dino game.**
<!-- SUMMARY_END -->

## What's New

### Compressed Per-ABI GeckoView APKs & Auto-ABI Updater
- Added legacy native library packaging (`useLegacyPackaging = true`) and per-ABI GeckoView splits (`arm64-v8a`, `armeabi-v7a`, `x86_64`) alongside the universal `ChromeOnSteroids-v0.15-github.apk`, shrinking typical downloads dramatically.
- Updated `ChromeUpdater`, `generate_update_feed.py`, `bump_version.py`, and CI workflows to automatically pick the best compatible ABI APK for your device (falling back to universal).
- Assigned the WebView-only edition its own package name (`com.frostysys.chromeonsteroids2`) so both editions can be installed side by side, with strict same-signer verification in the updater.

### Full Chrome-Style Site Settings & Real Permission Granting
- Added **All sites** search, cookie/override summaries, and a **Delete and reset?** confirmation dialog.
- Expanded **Site settings** with all 17 permissions, 13 content toggles, **Dark theme for websites**, **Saved zoom for sites**, **Data stored**, and **Automatically remove permissions**.
- Upgraded **Site Info** with a per-site **Use Android WebView for this site** toggle (when GeckoView is active) and an expandable **More permissions** section.
- Enabling runtime-backed permissions (Camera, Microphone, Location, Notifications, VR, AR) now requests the real Android system permission across both GeckoView and WebView.

### Default Browser Card, Firefox Themes & Backup/Restore
- Added a dismissible 1:1 Chrome-style default-browser banner at the top of Settings featuring the Chrome on Steroids logo.
- Fixed Firefox static theme support in GeckoView by extracting `theme.colors` from `.xpi` manifests (with AMO API v5 fallback) and dynamically tinting toolbars, omnibox pill, status/navigation bars, icons, text, and NTP background.
- Added **Backup & restore** in Settings to export and import portable `.data` backups (bookmarks, site data & cookies, history, favorites/shortcuts, per-site configs, and general settings) across both editions.

### Cleaned-Up Chrome Dino Game
- Removed third-party branding, social widgets, external scripts, and the legacy Chrome-only user-agent gate from `dino.html`.
- Added automatic dark/night mode support when running in dark theme on both GeckoView and WebView.

## Downloads
- `ChromeOnSteroids-v0.15-github-arm64-v8a.apk` (recommended for most modern phones)
- `ChromeOnSteroids-v0.15-github-armeabi-v7a.apk` (32-bit ARM devices)
- `ChromeOnSteroids-v0.15-github-x86_64.apk` (64-bit x86 emulators / Chromebooks)
- `ChromeOnSteroids-v0.15-github.apk` (universal GeckoView + WebView)
- `ChromeOnSteroids-v0.15-github-webview.apk` (lightweight WebView-only, `com.frostysys.chromeonsteroids2`)
- `ChromeOnSteroids-v0.15.source-code.zip`
- `SHA256SUMS.txt`

## Metadata
- `versionName`: `0.15`
- `versionCode`: `19`
