# Chrome on Steroids v0.18 — Kotlin Multiplatform (Android + Windows Desktop)

<!-- SUMMARY_START -->
- **Kotlin Multiplatform + Windows Desktop**: Added shared `:shared` KMP module and `:desktopApp` Compose Multiplatform Windows browser in two variants — **JCEF + WebView2** (switchable engine) and **WebView2-only** — packaged as both `.exe` installers and portable `.zip` bundles.
- **Android File & Image Upload Fix**: Wired `WebChromeClient.onShowFileChooser` (WebView) and `PromptDelegate.onFilePrompt` (GeckoView) to the system file/image picker with MIME filtering and multi-select support.
- **Desktop Chrome Parity (Local-First, No Profiles)**: Frameless merged draggable/tear-off tab strip, Search Tabs (`Ctrl+Shift+A`), `Ask Steroids` side split panel, omnibox `Install app` 2-step Windows shortcut creator (`--app=<url>`), pinned extension icons with popups + `Load unpacked`, Tools & Actions menu, right-click Context Menu (`Inspect` / `F12`), keyboard shortcuts, and Chrome-style Settings UI.
- **Chrome-Style Silent Background Updates**: Windows updater checks in the background, strictly matches `windows-jcef-webview2` or `windows-webview2-only`, verifies SHA-256, and stages updates to apply seamlessly on exit/relaunch (toggleable in Settings).
- **Android Feature Parity**: Added long-press image/link/page context menus, Print (`PrintManager`), Search this tab with Google Lens, **On startup**, and **Performance** (Memory Saver & Preload pages) settings.
- **Website Smart Downloads & More Menu**: Primary Download APK button auto-detects device ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64`, fallback Universal), with a circular `⋮` button right next to it on the same row opening every Android APK, Windows `.exe`/`.zip` variant, source archive, and `SHA256SUMS.txt`.
<!-- SUMMARY_END -->

## Downloads & Variant Matrix

| Platform | Variant | Files |
| --- | --- | --- |
| Android (API 23+) | GeckoView + WebView (Split ABIs) | `ChromeOnSteroids-v0.18-github-arm64-v8a.apk`, `armeabi-v7a`, `x86_64` |
| Android (API 23+) | GeckoView + WebView (Universal) | `ChromeOnSteroids-v0.18-github.apk` |
| Android (API 23+) | WebView-only | `ChromeOnSteroids-v0.18-github-webview.apk` |
| Windows Desktop | JCEF + WebView2 (Switchable) | `ChromeOnSteroids-v0.18-windows-jcef-webview2-setup.exe` / `-portable.zip` |
| Windows Desktop | WebView2-only (Lightweight) | `ChromeOnSteroids-v0.18-windows-webview2-setup.exe` / `-portable.zip` |
| Source & Verification | All platforms | `ChromeOnSteroids-v0.18.source-code.zip`, `SHA256SUMS.txt` |

## What's New in v0.18 (versionCode 22)

### Android Fixes & Parity
- **File & Image Uploads Fixed**: Sites using `<input type="file">` or photo pickers now properly launch the Android picker on both WebView and GeckoView engines.
- **Long-Press Context Menus**: Long-pressing links, images, or pages offers Open in new tab, Ask Steroids, Search with Google Lens, Download, Copy URL, Print, and View source.
- **Print & Google Lens**: Added **Print** (`PrintManager`) and **Search this tab with Google Lens** in the browser overflow menu.
- **On startup & Performance Settings**: Choose between New Tab Page, Continue where you left off, or specific startup URLs, plus Memory Saver and Preload pages controls.

### Windows Desktop (Kotlin Multiplatform + Compose Multiplatform)
- **Two Dedicated Variants**: Build and install either `windows-jcef-webview2` (WebView2 default, switchable to bundled JCEF Chromium) or `windows-webview2-only` (lightweight using Evergreen WebView2 Runtime).
- **Persistent Local-First Data**: Stored in `%LOCALAPPDATA%\ChromeOnSteroids\UserData` and `settings.json` with zero accounts, zero cloud sync, and zero profile clutter.
- **Native Windows Integrations**: Start Menu & optional Desktop `.lnk` web app installation (`--app=<url>`), launch-on-Windows-startup toggle, proxy settings launcher, WebView2 Evergreen runtime check/bootstrap, and native file/folder/save dialogs.
- **Silent Background Updater**: Variant-strict matching with SHA-256 checksum validation and apply-on-exit staging in `PendingUpdate`.

### Website & GitHub Actions
- Added a `build-windows` (`windows-latest`) job in `.github/workflows/build.yml` to compile, zip, checksum, and sync both Windows desktop variants to GitHub Releases without overwriting release notes.
- Updated the website download button to auto-select the visitor's Android ABI and added a circular `⋮` button on the same row for all Android and Windows builds.
