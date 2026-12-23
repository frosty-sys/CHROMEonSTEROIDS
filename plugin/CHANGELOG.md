# RNA Plugin Changelog

All notable changes to the **RNA Plugin** (`com.frostysys.rnaplugin`) failsafe launcher are documented in this file.

## v0.04 (`versionCode = 4`) — Manual Launch Fix & Circuit Breaker Cleanup
- **Intentional Manual Open Detection**: Added `EXTRA_OPEN_PLUGIN_UI` (`com.frostysys.rnaplugin.EXTRA_OPEN_PLUGIN_UI`) and distinguished manual `ACTION_MAIN` launches (without `CATEGORY_HOME`) from OS `CATEGORY_HOME` launches in both `onCreate()` and `onNewIntent()`.
- **No Bounce-Back or False Crash Banner**: Opening RNA Plugin manually from RNA. TV or the app drawer now stays cleanly inside the Plugin UI, clears stale `last_auto_launch_ms = 0L`, never auto-redirects back to RNA. TV, and never increments `rapid_fail_count`.
- **Separated Auto-Launch Timestamp**: Replaced `last_launch_ms` tracking with `last_auto_launch_ms` and standardized the real `CATEGORY_HOME` crash bounce window to `< 5000 ms`.
- **Updated Client Metadata**: Bumped `versionCode = 4`, `versionName = "0.04"`, and `User-Agent` to `RNA-Plugin/0.04`.

## v0.03 (`versionCode = 3`) — Fail-Closed Recovery Checksums & Hardening
- **Fail-Closed `SHA256SUMS.txt` (`>= 4.1.5`)**: Rejects missing, unparseable, or mismatched `SHA256SUMS.txt` entries for RNA. TV release versions `>= 4.1.5` (with normalized filename matching).
- **Certificate Allowlist Support**: Supports matching either the running RNA Plugin signing certificate or an explicit pinned official release certificate allowlist.
- **Updated Client Metadata**: Bumped `versionCode = 3`, `versionName = "0.03"`, and `User-Agent` to `RNA-Plugin/0.03`.

## v0.02 (`versionCode = 2`) — Security Hardening Release
- **HTTPS-Only Recovery Downloads (`RNA-03`)**: Set `android:usesCleartextTraffic="false"` in `AndroidManifest.xml`, disabled automatic cross-protocol redirects, and enforced `https://` plus a strict trusted host allowlist (`frosty-sys.github.io`, `github.com`, `api.github.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`, `raw.githubusercontent.com`) on every redirect hop.
- **Cryptographic APK Verification**: Added background verification of downloaded recovery APKs before installation — confirming package name (`com.frostysys.rnatv`), matching signing certificate SHA-256 against RNA Plugin's own signing certificate (supporting both API 28+ `GET_SIGNING_CERTIFICATES` and API 23–27 `GET_SIGNATURES`), preventing version downgrades when RNA TV is already installed, and checking `SHA256SUMS.txt` when available.
- **Safe Cleanup & Error Handling**: Automatically deletes staged `.tmp` files on any verification or network error and updates User-Agent to `RNA-Plugin/0.02`.

## v0.01 (`versionCode = 1`) — Initial Release & Dark Glass Redesign
- Pure-Java, zero-dependency failsafe HOME launcher matching RNA. TV's dark glass aesthetic.
- Bundled dark wallpaper (`bg_wallpaper.jpg`), **Home** and **Apps** tabs only, live clock, Android Settings button, and **About** popup (`frosty-sys` / `FrostySYS`, links, architecture, GPL-3.0).
- Circular Favorites dock keeping **Restore RNA** always pinned first with add/reorder/remove/App Info actions.
- 3-step Setup Wizard matching RNA. TV's onboarding layout.
- Synchronous `SharedPreferences.commit()` crash-loop circuit breaker (`< 6000 ms` bounce-back / `> 15000 ms` reset) and built-in pure-Java emergency TCP ADB console.
