# Changelog

All notable changes to **Chrome on Steroids** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project uses sequential versioning synced with `app/build.gradle.kts` (`versionName` and `versionCode`).

---

## [0.01] - 2026-12-25 (`versionCode 1`)

Initial public release of **Chrome on Steroids** — a fast, 1:1 Chrome-styled Android browser written in pure **Kotlin + XML Views** (zero Jetpack Compose), compatible with **Android 6.0 Marshmallow (API 23)** through **Android 16 (API 36)**, featuring **Steroids on Chrome** free multi-provider AI routing and a verified in-app APK updater.

### Added

#### Core Browser & 1:1 Chrome UI (Pure Kotlin + XML Views)
- Complete zero-Compose native Android View architecture using ViewBinding, `AppCompat`, Material Components, `RecyclerView`, `SwipeRefreshLayout`, `ConstraintLayout`, and `androidx.webkit`.
- **New Tab Page (NTP)** mirroring Chrome's mobile layout: custom header, search/Doodle centerpiece, rounded pill Omnibox with Voice & Lens action buttons, `AI Mode` and `Incognito` quick pills, shortcut grid (`item_shortcut.xml`), and Discover feed cards (`item_discover_card.xml`).
- **Custom Launcher Icon & Branding**: Adaptive Chrome-styled launcher icon with playful steroids emblem and `Chrome on Steroids` launcher label.
- **Omnibox & Navigation**: Unified URL bar and search input with live suggestions (`item_omnibox_suggestion.xml`), page load progress bar, back/forward/refresh controls, adaptive bottom toolbar, tab-count badge, and smooth spring/slide animations (`UiAnimUtil.kt`).
- **Tabs, Tab Groups & Incognito**:
  - Tab switcher with Grid, List, and Tab Groups views (`item_tab_card.xml`, `item_tab_group.xml`).
  - Create, rename, color-code, and manage Tab Groups (`dialog_tab_group.xml`).
  - Dedicated Incognito tabs with isolated browsing state and dark Incognito styling.
- **Browser Overflow Menu (`popup_chrome_menu.xml`)**:
  - Quick access to New tab, New Incognito tab, Add tab to group, New window, History, Delete browsing data, Downloads, Bookmarks, Recent tabs, Steroids on Chrome AI, Settings, Customise new tab page, Find in page, Desktop site, Share, Translate, and Help.
- **Productivity & Management Screens**:
  - **BookmarksActivity**: Save, browse, open, and remove bookmarked pages.
  - **HistoryActivity**: Timestamped browsing history with quick search, open, and clear actions.
  - **RecentTabsActivity**: Restore recently closed tabs and inspect session entries.
  - **DownloadsActivity**: View and manage downloaded files.
  - **DeleteDataActivity**: Selective deletion of browsing history, cookies/site data, cache, and saved state.
  - **Customise NTP Dialog (`dialog_customise_ntp.xml`)**: Toggle NTP modules, shortcuts, Discover feed, and visual preferences.
  - **SettingsActivity**: Grouped Chrome-styled Settings cards (`bg_settings_item_*`) covering Search engine, Privacy & security, Ad blocking, Steroids AI providers, Appearance & theme, Accessibility & page zoom, New tab page, Downloads, Languages, Site settings, Updates & installer, and About, complete with built-in Settings search.

#### Steroids on Chrome AI Assistant
- **SteroidsSheetDialog (`dialog_steroids_sheet.xml`, `item_ai_message.xml`)**: Chrome-styled bottom sheet chat UI launched from the Omnibox / bottom bar / overflow menu using the custom `ic_steroids` vector logo.
- **SteroidsAiRouter (`SteroidsAiRouter.kt`)**:
  - Preserves the keyless free-tier multi-provider routing strategy from the predecessor ecosystem so AI works out of the box without mandatory API keys.
  - Optional provider overrides in Settings: **SandBase**, **Google Gemini**, or any **custom OpenAI-compatible endpoint** (base URL, model ID, API key).
  - Context-aware helpers for summarizing the current tab, explaining selected pages, answering research questions, and drafting text directly inside the browser.

#### In-App APK Updater & Installer
- **ChromeUpdater (`ChromeUpdater.kt`)**:
  - Dedicated **Settings → Updates & installer** screen and quick check trigger in **Settings → About**.
  - Fetches `https://frosty-sys.github.io/rnatv/update.json` first and falls back cleanly to the GitHub Releases REST API (`releases/latest`).
  - Compares both `versionCode` and semantic `versionName` components to avoid downgrade prompts and catch patch bumps reliably.
  - Streams `ChromeOnSteroids-v<ver>-github.apk` over HTTPS via OkHttp into `cacheDir/updates/` with a live horizontal progress dialog (percentage, MB downloaded, cancel support).
  - Automatically computes SHA-256 while downloading and verifies it against `update.json` / `SHA256SUMS.txt` before allowing installation.
  - Supports **Android 8.0+ (`O`)** `REQUEST_INSTALL_PACKAGES` permission checks with guided Settings redirect and **Android 6.0+ (`M`)** `FileProvider` content URIs (`${applicationId}.fileprovider`).

#### Privacy, Security & Performance
- **AdBlocker (`AdBlocker.kt`)**: Fast host/domain and tracker blocking integrated directly into `WebViewClient` request interception.
- **NetworkPolicy (`NetworkPolicy.kt`)**: Enforces safe URL handling, HTTPS upgrades/guards, and download policy validation.
- **KeystoreCrypto (`KeystoreCrypto.kt`)**: Encrypts optional user-supplied AI API keys locally using the Android Keystore (`AES/GCM/NoPadding`) with safe fallback for older API 23 devices.
- **FaviconLoader (`FaviconLoader.kt`)**: Lightweight async favicon fetching and caching with memory discipline.
- **No Personal Data**: Zero hardcoded user names, accounts, or analytics beacons.

#### Website & 37-Guide Help Center
- **Showcase & Download Website (`website/`)**: Clean, responsive pure HTML/CSS/JS site with light/dark theme support, interactive 1:1 browser UI replicas (NTP/Omnibox, Steroids AI sheet, Tabs & Groups, Overflow Menu, Privacy/Appearance, Accessibility Zoom), APK download links, and a placeholder screenshots section ready for real captures.
- **37-Article Help Center (`website/help/`)**: Complete, searchable documentation covering every feature of Chrome on Steroids with `index.html`, `search-index.js`, `help.css`, and `help.js`.

#### CI/CD, Release Automation & Fastlane
- **`.github/workflows/build.yml`**:
  - Builds `:app:assembleGithubRelease` only (no F-Droid artifact).
  - Auto-detects `versionName` and `versionCode` directly from `app/build.gradle.kts` (no hardcoded `vX.X`).
  - Resolves APK outputs safely across flavor paths (`github/release`, `release`, fallback `find`).
  - Validates Fastlane metadata under `fastlane/metadata/android/en-US/`.
  - Signs with v1 + v2 + v3 schemes using repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`/`STORE_PASSWORD`, `KEY_PASSWORD`, `KEY_ALIAS` default `upload`).
  - Packages `ChromeOnSteroids-v<ver>-github.apk`, `ChromeOnSteroids-v<ver>.source-code.zip`, and `SHA256SUMS.txt`.
  - Creates/updates GitHub Release from `app/releases/RELEASE_NOTES_v<ver>.md` and attaches missing assets to the newest published release automatically.
- **`.github/workflows/deploy-website.yml`**: Deploys the showcase site, 37-guide Help Center, `update.json`, `description.txt`, `description.html`, and mirrored `SHA256SUMS.txt` to GitHub Pages.
- **`.github/workflows/bump-version.yml` & `.github/scripts/`**:
  - `bump_version.py` syncs `versionName`/`versionCode` across Gradle, website, Help Center, issue templates, `SECURITY.md`, and `ChromeUpdater.kt` User-Agent.
  - `generate_update_feed.py` builds `update.json` and mirrors checksums for `ChromeOnSteroids-v<ver>-github.apk`.
  - `append_release_changelog.py` updates release notes with commit summaries.
- **Fastlane Metadata (`fastlane/metadata/android/en-US/`)**: Added `title.txt`, `short_description.txt`, `full_description.txt`, and `changelogs/1.txt`.

### Removed
- Removed legacy RNA. TV application code, RNA Plugin module, Web Companion assets, old release notes (`v3.8`–`v4.2.4`), old wallpaper gallery assets (`website/wallpapers/`), plugin update feed (`website/update/plugin.txt`), legacy screenshots, and deprecated workflows (`fdroid-repo.yml`, `build4.yml`, `BUILD_TEST.yml`, `screenshots.yml`).
- Removed Jetpack Compose dependencies and unused Gradle plugins from the app build.

### Fixed
- Resolved GitHub Actions `build.yml` APK lookup error (`find: 'app/build/outputs/apk/release': No such file or directory`) caused by flavor-scoped Gradle output paths (`app/build/outputs/apk/github/release/`) and an overwritten legacy workflow file.
- Ensured `generate_update_feed.py` and `ChromeUpdater.kt` ignore F-Droid assets and prefer `ChromeOnSteroids-v<ver>-github.apk`.

---

## Versioning Notes

- **Initial Release**: `v0.01` (`versionCode 1`).
- Future releases should update `app/build.gradle.kts` via `.github/scripts/bump_version.py`, add `app/releases/RELEASE_NOTES_vX.Y.md`, add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, and record user-facing entries here.
