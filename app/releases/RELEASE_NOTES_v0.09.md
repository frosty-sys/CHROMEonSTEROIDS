# Chrome on Steroids v0.09

<!-- SUMMARY_START -->
> **Multi-store extension installs for Chrome Web Store, Firefox Add-ons (.xpi), Edge, and Opera with a native Add to Steroids bar, expanded chrome.*/browser.* APIs, dynamic BuildConfig version headers, and automated repo-wide version syncing.**
<!-- SUMMARY_END -->

---

## Highlights

- **Chrome, Firefox (`.xpi`), Edge & Opera Extension Support:** Install WebExtensions directly from Chrome Web Store, Firefox Add-ons (`addons.mozilla.org`), Microsoft Edge Add-ons, Opera Add-ons, direct `.crx`/`.xpi` links, or local `.crx`/`.xpi`/`.zip` files.
- **Native Store Install Bar & Unlocked Store Buttons:** A crisp native **Add to Chrome on Steroids** bar now appears right above the bottom toolbar on extension detail pages — never shrunk by desktop viewport zoom or blocked by unsupported-browser warnings. On Chrome Web Store and Firefox Add-ons, misleading banners are hidden and disabled buttons are unlocked as **Add to Steroids**.
- **Automated Repo-Wide Version Sync:** Upgraded `.github/scripts/bump_version.py` and `.github/workflows/bump-version.yml` so every active version reference across Gradle, `website/`, all 49 Help Center guides, `search-index.js`, `README.md`, `SECURITY.md`, `AI_SYSTEM.md`, `documentation.md`, and issue templates stays automatically synced — and switched Kotlin `User-Agent`/`Client-Agent` headers to `BuildConfig.VERSION_NAME`.

## Added

- **Multi-Store Extension Installer (`ExtensionStore.kt`):**
  - Added Firefox Add-ons (AMO) API v5 lookup with `latest.xpi` fallback, Edge Add-ons `.crx` downloader, Opera Add-ons downloader, and direct `.crx`/`.xpi`/`.zip` URL installer.
  - Added Firefox manifest compatibility (`browser_specific_settings.gecko.id`, `applications.gecko.id`, multiple `background.scripts`).
  - Added Chrome/Firefox/Edge/Opera URL detection, installed-state matching, and in-place updates for all 4 store sources.
- **Native Android Store Install Bar (`activity_main.xml`, `MainActivity.kt`):**
  - Crisp native bottom bar showing store source, extension ID/slug, installed version status, and **Add** / **Update** / **Installing…** / **Retry** action button.
- **Expanded Extensions Manager & Quick Sheet (`ExtensionsActivity.kt`, `activity_extensions.xml`):**
  - Added **Chrome Store**, **Firefox Add-ons**, **Edge**, **Opera**, and **CRX/XPI/ZIP** buttons with `application/x-xpinstall` picker support.
  - Added **Firefox** quick-launch button inside the in-browser Extensions popup sheet.
- **Enhanced WebExtension API Shim (`ExtensionEngine.kt`):**
  - Expanded `chrome.*` and Promise-based `browser.*` runtime with `runtime.getBrowserInfo`, `runtime.getPlatformInfo`, `runtime.connect`, `storage.managed`, `extension`, `tabs.get`/`getCurrent`/`remove` & events, plus safe stubs for `windows`, `contextMenus`, `webRequest`, and `cookies`.
- **Automatic Version Check Mode (`bump_version.py --check`):** Added full coverage across all Help Center guides, `search-index.js`, `README.md`, `SECURITY.md`, `AI_SYSTEM.md`, and `documentation.md`.

## Changed & Improved

- Replaced hardcoded `"ChromeOnSteroids/0.05"` and `"ChromeOnSteroids/0.01"` / `"ChromeOnSteroids:0.01:android"` headers in `VideoDownloadHelper.kt` and `SteroidsAiRouter.kt` with dynamic `BuildConfig.VERSION_NAME`.
- Updated `website/help/extensions.html` to document Firefox `.xpi`, Edge, and Opera support along with an honest WebView vs. native Chromium fork (Titanium Browser) compatibility note.
- Bumped active version references to **`v0.09` (`versionCode = 9`)** across the entire repository.
- Extended `.github/workflows/bump-version.yml` trigger paths so pushes touching app code, release notes, docs, or Help Center pages automatically sync active version numbers.

## Fixed

- Fixed Chrome Web Store displaying *"Item currently unavailable. Please check the troubleshooting guide."* with a disabled **Add to Chrome** button and missing/tiny floating install bar on desktop viewports.
- Fixed outdated `v0.01`–`v0.08` version numbers lingering across Help Center guides, `search-index.js`, `README.md`, `SECURITY.md`, `AI_SYSTEM.md`, `documentation.md`, and network User-Agent headers.
- Fixed duplicate content-script execution across SPA navigations by guarding injected scripts per extension, file, and page URL.

## Security & Privacy

- Zero external executable (`.dex`/`.jar`/`.so`) dynamic code loading — extensions strictly extract JS/CSS/HTML/JSON/image assets inside app-private storage with Zip-Slip path traversal protection.
- Direct `.crx`/`.xpi`/`.zip` downloads validate package magic bytes (`Cr24` / `PK\x03\x04`) and enforce download and extracted size caps.
- Updated `SECURITY.md` supported version row to **`v0.09` (`versionCode 9`)**.

## Assets

- `ChromeOnSteroids-v0.09-github.apk` — Signed universal Android APK (Android 6.0+ / API 23+)
- `ChromeOnSteroids-v0.09.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` — SHA-256 verification checksums

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.08...v0.09
