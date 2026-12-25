# Chrome on Steroids v0.01

<!-- SUMMARY_START -->
> **Initial release of Chrome on Steroids (`v0.01`, `versionCode 1`) — a 1:1 Chrome-styled Android browser built with pure Kotlin + XML Views, Android 6.0+ compatibility, Steroids on Chrome multi-provider free AI routing, privacy shield, verified in-app APK updater, and a 37-guide Help Center.**
<!-- SUMMARY_END -->

---

## Highlights

- **Pure Kotlin + XML Views (Zero Jetpack Compose):** Fast, lightweight native Android View architecture with `minSdk 23` (Android 6.0 Marshmallow) through `targetSdk 36`.
- **1:1 Chrome Interface & Animations:** New Tab Page (NTP) with Doodle-style header, rounded pill Omnibox with Voice/Lens controls, `AI Mode` / `Incognito` pills, quick shortcuts, Discover cards, adaptive bottom toolbar, tab-count badge, and smooth spring/slide transitions.
- **Full Browser Suite:** Multi-tab switcher with Grid/List/Groups views, Tab Groups with custom colors & titles, Incognito mode with isolated sessions, Bookmarks manager, Browsing History, Recently Closed Tabs, Downloads manager, Find in Page, Desktop Site toggle, Share, Translate shortcut, and Delete Browsing Data.
- **Steroids on Chrome AI Sheet:** Chrome-style bottom sheet assistant backed by the keyless free-tier routing strategy (`SteroidsAiRouter`), plus optional SandBase, Google Gemini, or custom OpenAI-compatible endpoints configured securely inside Settings (keys encrypted with `KeystoreCrypto`).
- **In-App APK Updater & Installer:** Built-in updater (`ChromeUpdater`) under **Settings → Updates & installer** and **Settings → About** that checks `update.json` (with GitHub Releases API fallback), downloads `ChromeOnSteroids-v<ver>-github.apk` over HTTPS with live progress, verifies SHA-256 against `SHA256SUMS.txt`, handles Android 8.0+ unknown-source permission flows, and launches the system package installer via `FileProvider`.
- **Privacy, Ad Blocking & Accessibility:** Built-in host/tracker blocker (`AdBlocker`), HTTPS-first and network policy enforcement (`NetworkPolicy`), Android Keystore encryption (`KeystoreCrypto`), and live page zoom / accessibility scaling.
- **Website & 37-Guide Help Center:** Refactored showcase & download website (`website/`) with interactive replicas plus a searchable 37-article Help Center (`website/help/`).
- **Automated CI/CD & Fastlane:** GitHub Actions workflow (`build.yml`) automatically detects `versionName`/`versionCode` from `app/build.gradle.kts`, validates Fastlane metadata, builds & signs `ChromeOnSteroids-v0.01-github.apk` (no F-Droid build), packages `ChromeOnSteroids-v0.01.source-code.zip`, generates `SHA256SUMS.txt`, and publishes release assets.

## Assets

- `ChromeOnSteroids-v0.01-github.apk` — Signed universal Android APK (Android 6.0+ / API 23+)
- `ChromeOnSteroids-v0.01.source-code.zip` — Complete source archive for `v0.01`
- `SHA256SUMS.txt` — SHA-256 checksums for APK and source verification

## Verification

Verify the downloaded APK before installing (optional — the in-app updater checks this automatically):

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

## Notes

- First release (`v0.01`): no prior Chrome on Steroids versions to compare against.
- No personal data or telemetry is collected by the browser; third-party sites and user-selected AI providers follow their own privacy policies.
