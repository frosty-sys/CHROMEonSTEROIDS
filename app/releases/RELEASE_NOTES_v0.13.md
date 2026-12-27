# Chrome on Steroids v0.13

<!-- SUMMARY_START -->
> **Edition-aware in-app updater (GeckoView+WebView updates to GeckoView+WebView, WebView-only updates to WebView-only) with cross-edition switcher buttons, full SHA-256 verification for both APKs, automatic startup update checks (toggleable), redesigned M3 Expressive updater popups, updated AndroidX/Material dependencies, and Node 24 / v7 GitHub Actions workflows.**
<!-- SUMMARY_END -->

---

## Highlights

- **Edition-Matched Updates & Cross-Edition Switcher:** The GeckoView + WebView build automatically updates to `ChromeOnSteroids-v<ver>-github.apk`, and the WebView-only build automatically updates to `ChromeOnSteroids-v<ver>-github-webview.apk`. Inside **Settings → Updates & installer**, WebView-only users now get a **"Get full app (GeckoView + WebView)"** button, and GeckoView + WebView users get a **"Get WebView-only version"** button.
- **SHA-256 Checksum Verification for Both APKs:** Both `generate_update_feed.py` and `ChromeUpdater` now resolve, publish, and verify exact SHA-256 digests from `update.json` or `SHA256SUMS.txt` for both APKs, followed by signing-certificate matching before launching the installer.
- **Automatic Startup Update Checks (Toggleable):** Chrome on Steroids now checks quietly for updates when opened and displays an update notification sheet when a newer edition-matched release is available. You can toggle **"Check for updates on startup"** anytime in **Settings → Updates & installer**.
- **Material 3 Expressive Updater Popups:** Replaced legacy `AlertDialog` popups across the entire update flow (update available, downloading APK, SHA-256 verified / ready to install, install permission, and error sheets) with modern rounded bottom sheets, badge pills, expressive `LinearProgressIndicator` progress cards, and full-pill action buttons matching the app theme.
- **Dependencies & Node 24 GitHub Actions:** Updated AndroidX & Material libraries (`material 1.13.0`, `appcompat 1.7.1`, `constraintlayout 2.2.1`, `activity-ktx 1.11.0`, `lifecycle-runtime-ktx 2.9.4`, `webkit 1.14.0`) and upgraded workflows to `actions/checkout@v7`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6`, `actions/upload-artifact@v7`, `actions/setup-python@v7`, and `softprops/action-gh-release@v3` to eliminate Node.js 20 and `setup-java v4` deprecation warnings.

## Added

- **`dialog_updater_sheet.xml` & M3 Expressive Sheets (`ChromeUpdater.kt`):**
  - Modern rounded bottom sheets with drag handles, tinted icon badges, status/edition chips, meta info cards, live percentage pill + animated `LinearProgressIndicator`, and full-pill buttons.
- **Dual-Edition Update Feed (`generate_update_feed.py`):**
  - Emits `webview_apk_name`, `webview_apk_url`, `webview_apk_size`, and `webview_sha256` alongside the full edition fields in `update.json`.
- **Startup Update Check & Toggle (`ChromePrefs.kt`, `MainActivity.kt`, `SettingsActivity.kt`):**
  - Enabled by default (`auto_check_updates_on_launch = true`), silently skips when offline, remembers dismissed release tags when tapping **Later**, and is toggleable and searchable in Settings.
- **Cross-Edition Download Rows (`SettingsActivity.kt`):**
  - **"Get full app (GeckoView + WebView)"** on WebView-only builds and **"Get WebView-only version"** on GeckoView + WebView builds.

## Changed & Improved

- Updated `appcompat` (`1.7.1`), `material` (`1.13.0`), `constraintlayout` (`2.2.1`), `activity-ktx` (`1.11.0`), `lifecycle-runtime-ktx` (`2.9.4`), and `webkit` (`1.14.0`) while keeping `compileSdk 36` compatibility.
- Migrated `.github/workflows/build.yml` and `.github/workflows/bump-version.yml` to the latest Node.js 24 GitHub Actions major versions (`checkout@v7`, `upload-artifact@v7`, `setup-python@v7`, `setup-java@v6`, `setup-gradle@v6`, `action-gh-release@v3`).

## Assets

- `ChromeOnSteroids-v0.13-github.apk` — Signed GeckoView + WebView APK (Android 8.0+ GeckoView 150, Android 6–7 WebView fallback)
- `ChromeOnSteroids-v0.13-github-webview.apk` — Signed lightweight WebView-only APK (no GeckoView, Android 6.0+)
- `ChromeOnSteroids-v0.13.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` — SHA-256 verification checksums for both APKs and source archive

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.12...v0.13
