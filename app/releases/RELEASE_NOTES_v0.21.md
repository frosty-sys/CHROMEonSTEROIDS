# Chrome on Steroids v0.21

<!-- SUMMARY_START -->
> **Full security and stability hardening pass across WebViews, encrypted backups, extension isolation, and GeckoView permissions, plus Windows LibreWolf CI fix, legacy branding cleanup, and automated app screenshot capture.**
<!-- SUMMARY_END -->

---

## Highlights

- **Comprehensive Security & Privacy Hardening:** Encrypted v3 `.data` backups (PBKDF2-HMAC-SHA256 + AES-256-GCM), strict WebView sandboxing via `HardenedWebViewFactory`, origin-verified extension bridge methods, SSRF-safe DNS resolution, and non-exported internal activities in release builds.
- **Standalone Web Apps & Media Upgrades:** Added file upload picker, JS/HTTP auth dialogs, Safe Browsing warnings, and HTML5 fullscreen video playback with Picture-in-Picture support on Android 8.0+.
- **Windows LibreWolf CI Build Fix:** Fixed the `.xpi` packaging path mismatch in `.github/workflows/build-windows.yml`, normalized 4-part Inno Setup versions, verified `omni.ja` storage integrity, and enforced `esbuild` bundling in CI.
- **Automated App Screenshots:** Added `.github/workflows/screenshots.yml` using a debug-only manifest overlay to capture all 11 core screens into `screenshots/` and display them directly in `README.md`.

## Added

- **`HardenedWebViewFactory` & `WebViewDialogHelper`:** Unified WebView hardening, HTTPS-first upgrades, allowlisted external intent prompts with user confirmation, exact Dino asset matching, and omnibox bang shortcuts (`!g`, `!ddg`, `!b`/`!brave`, `!w`/`!wiki`, `!gh`, `!yt`, `!r`/`!reddit`, `!so`, `!mdn`).
- **`DocxSanitizer`:** Strict HTML allowlist sanitizer and per-load nonce CSP wrapper for the in-app DOCX viewer and editor.
- **Encrypted Backup Format (v3 `.data`):** RFC 2898 PBKDF2-HMAC-SHA256 (200,000 iterations) + AES-256-GCM envelope required whenever exporting site data and cookies, with passphrase prompt dialogs in Settings.
- **HTML5 Fullscreen Video & PiP:** Fullscreen video support (`onShowCustomView` / `onHideCustomView` + back-press exit) in `MainActivity` and `WebAppActivity`, plus automatic Picture-in-Picture entry on Android 8.0+ when leaving fullscreen video.
- **Automated Screenshot Workflow (`.github/workflows/screenshots.yml`):** Headless Android emulator CI job capturing Setup Wizard, Home/NTP, Settings, Extensions, Bookmarks, History, Downloads, Recent Tabs, Triggers, Delete Browsing Data, and View Source into `screenshots/`.

## Changed & Improved

- **Legacy Branding Cleanup:** Removed unused `com.frostysys.runtime` ProGuard rules, updated `cd rnatv` clone instructions and FAQ text in `README.md` and `CONTRIBUTING.md`, and renamed all `--rna-*` / `.rna-*` CSS tokens and classes across `website/` to `--cos-*` / `.cos-*`.
- **Windows CI Hardening:** Updated `.github/workflows/build-windows.yml` to locate `chrome-on-steroids-agent@frostysys.xpi` at the output root, add explicit exit-code and asset checks, verify `omni.ja` uses `ZIP_STORED`, and package portable archives using Python `zipfile` (`ZIP_DEFLATED`, Zip64).
- **Debug-Only Activity Exports:** Internal management activities remain `android:exported="false"` in release builds while `app/src/debug/AndroidManifest.xml` exports them strictly for debug screenshot automation.
- **Incognito Transparency:** Added a one-time notice clarifying Android System WebView Incognito limitations.

## Fixed

- **Extension Bridge Origin Enforcement:** Enforced `isCallerOriginTrusted` checks on every `CosExtBridge` method and confined background hosts strictly to their own extension origin.
- **Extension Network Safety:** Added custom `ssrfSafeDns` blocking loopback, private, link-local, multicast, CGNAT, reserved, and IPv4-mapped IPv6 ranges, failing closed on DNS lookup errors.
- **GeckoView Prompts & Permissions:** Changed unmapped `onContentPermissionRequest` defaults from allow to deny and wired alert, confirm, prompt, and HTTP auth dialogs on GeckoView sessions.
- **Local OpenAI Server Stability:** Bounded concurrent `runBlocking` completions with `Semaphore(2, true)` (returning HTTP 429 when saturated) and a 95-second timeout.
- **Crash & Null-Safety Hardening:** Removed unsafe `!!` assertions across `BackupRestoreManager`, `MainActivity`, `WebAppActivity`, `VoiceAgentDialog`, `SteroidsSheetDialog`, and `ExtensionStore`.
- **Document Viewer Isolation:** Blocked external network, file, and content loads inside `DocumentViewerActivity`.

## Security & Privacy

- Excluded `app_webview`, `databases`, `mozilla`, and `extensions` directories from Android auto-backup and device-to-device transfer rules (`backup_rules.xml`, `data_extraction_rules.xml`).
- Defaulted cookie/site-data backup export to unchecked and enforced an 8+ character passphrase when included.
- Switched `WebAppActivity` DNS blocking checks to non-blocking cached lookups and enabled Safe Browsing across hardened WebViews.
- Zero hardcoded API keys anywhere in Android or Windows sources.

## Assets

- `ChromeOnSteroids-v0.21-github.apk` — Signed universal Android APK (Android 6.0+ / API 23+)
- `ChromeOnSteroids-v0.21.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` — SHA-256 verification checksums

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.20...v0.21
