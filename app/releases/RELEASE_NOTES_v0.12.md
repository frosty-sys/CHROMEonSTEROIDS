# Chrome on Steroids v0.12

<!-- SUMMARY_START -->
> **Dual-engine browsing powered by Mozilla GeckoView 150 by default on Android 8.0+ with a Settings toggle back to Android WebView, automatic Android 6–7 WebView fallback, a dedicated lightweight WebView-only release APK, plus full toolbar customization and Live Voice controls.**
<!-- SUMMARY_END -->

---

## Highlights

- **Mozilla GeckoView Engine (Default on Android 8.0+):** Chrome on Steroids now ships with a real embedded GeckoView 150 rendering engine (`org.mozilla.geckoview:geckoview`) with `GeckoRuntime`, `GeckoSession`, tracking protection, desktop mode, find-in-page, downloads, and `WebExtensionController.install()` support.
- **Instant Switch Between GeckoView & Android WebView:** A new **Settings → Basics → Browser engine** screen lets you toggle back and forth between GeckoView and Android System WebView at any time; returning to the browser reloads tabs on the chosen engine cleanly.
- **Android 6.0 & 7.x Support Preserved:** The main APK keeps `minSdk = 23`. On Android 6.0–7.x (API 23–25), the app safely skips loading GeckoView classes and runs automatically on Android WebView (two GeckoView versions cannot be bundled inside one APK due to identical package names and native `libxul.so` libraries).
- **Dedicated WebView-Only Release APK:** A new `webview` build flavor excludes GeckoView completely for users who want a minimal APK size and Android WebView-only footprint. Both APKs are now built, signed, checksummed, and attached to every GitHub Release.
- **Full Toolbar Customization & Voice Fixes:** Every button on both the top and bottom toolbars can now be customized, **Downloads** replaces **Home** by default, any toolbar slot can be assigned directly to **Live Voice Mode**, the small square button closes voice mode, and tapping the AI-assigned voice button again toggles it off.

## Added

- **Dual-Engine Architecture (`engine` flavor dimension):**
  - `gecko` flavor (default): Bundles GeckoView 150 (`150.0.20260511200624`) with `BuildConfig.HAS_GECKOVIEW = true`, `tools:overrideLibrary="org.mozilla.geckoview"` for API 23 installation, and strict `SDK_INT >= 26` class-load guarding.
  - `webview` flavor: Zero GeckoView dependency (`BuildConfig.HAS_GECKOVIEW = false`), smallest APK size, Android 6.0+.
- **Browser Engine Wrapper (`BrowserEngine.kt`, `GeckoEngineImpl.kt`):**
  - Flavor-safe reflective bridge (`BrowserEngineManager`) that never imports GeckoView types in `src/main` or `src/webview`.
  - Full session lifecycle wiring in `MainActivity` for navigation, history/title/progress callbacks, Back/Forward/Reload, desktop site toggling, find-in-page (`SessionFinder`), downloads (`onExternalResponse`), new-tab requests (`onNewSession`), and built-in Dino game loading (`resource://android/assets/dino/dino.html`).
  - `WebExtensionController.install(uri)` hook for installing signed WebExtensions / XPI packages when running on GeckoView.
- **Settings → Browser Engine Picker (`SettingsActivity.kt`, `ChromePrefs.kt`):**
  - New **Browser engine** screen under **Basics** (and searchable via Settings search) showing active engine, build variant, and compatibility notes.
  - Active engine & flavor tag displayed under **Settings → About Chrome**.
- **Dual-APK Release Pipeline (`.github/workflows/build.yml`):**
  - Builds, zipaligns, signs, verifies, and checksums both `:app:assembleGithubGeckoRelease` and `:app:assembleGithubWebviewRelease`.

## Changed & Improved

- **Toolbar Defaults & Customization (`ToolbarActionCatalog.kt`, `ChromePrefs.kt`, `MainActivity.kt`, `SettingsActivity.kt`):**
  - All 3 top toolbar slots and all 4 bottom toolbar slots are now customizable.
  - **Downloads** replaces **Home** by default on both toolbars (**Home** remains available in the picker).
  - Added **Live Voice Mode** directly to the toolbar action catalog.
- **Live Voice Stop & Toggle Controls (`CometVoiceController.kt`, `MainActivity.kt`):**
  - Small square button stops and closes Live Voice Mode immediately.
  - Pressing the voice button again when assigned to AI (or any toolbar Live Voice button) closes voice mode.
- **R8 Rules (`proguard-rules.pro`):** Added keep rules for `BrowserEngineManager`, `GeckoEngineImpl`, and `org.mozilla.geckoview.**`, plus `-dontwarn` rules for WebView-only builds.

## Assets

- `ChromeOnSteroids-v0.12-github.apk` — Signed GeckoView + WebView APK (GeckoView 150 default on Android 8.0+, automatic WebView fallback on Android 6.0–7.x)
- `ChromeOnSteroids-v0.12-github-webview.apk` — Signed lightweight WebView-only APK (no GeckoView, Android 6.0+)
- `ChromeOnSteroids-v0.12.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` — SHA-256 verification checksums for both APKs and source archive

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.11...v0.12
