# Changelog

All notable changes to **Chrome on Steroids** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project uses sequential versioning synced with `app/build.gradle.kts` (`versionName` and `versionCode`).

---

## [0.22] - 2027-01-02 (`versionCode 26`)

Fixed **Install as Web App**, added **real multi-window browser instances**, permanently resolved the **GeckoView black-screen bug**, completed **GeckoView feature parity & automatic extension injection**, unified **every dialog in the app** with the expressive updater bottom sheet (plus fixed updater sheet scrolling), and hardened **GeckoView `onLoadRequest()`** and **`LocalOpenAiServer` timeouts**.

### Added
- **Multi-Window Support (`SecondaryBrowserActivity.kt`, `ChromeStore.kt`, `MainActivity.kt`)**: Added independent `windowId`-scoped tab stacks, `cos-window://$windowId` data URIs, adjacent multi-task launching, and New Window actions across menus, tab context options, shortcuts, and link long-press menus.
- **Installed Web Apps Registry (`WebAppRegistry.kt`, `SettingsActivity.kt`)**: Persists pinned web apps and exposes an **Installed Web Apps** management section inside Settings.
- **Unified Expressive Dialogs (`SteroidsExpressiveDialog.kt`, `dialog_expressive_sheet.xml`)**: Shared bottom-sheet dialog matching `dialog_updater_sheet.xml` 1:1 with pill inputs, radio/multi-choice lists, bitmap icon support, and single-fire cancel/dismiss guards.
- **Automatic GeckoView Extension Injection (`ExtensionStore.kt`, `ExtensionsActivity.kt`, `MainActivity.kt`)**: Auto-injects `browser_specific_settings.gecko.id` into extension manifests and registers fallback content scripts when installing Chrome extensions on GeckoView.
- **GeckoView Parity (`GeckoEngineImpl.kt`, `cos_agent/`)**: Added native `printPageContent()`, `get_outer_html` view source, TLS security summary in Site Info, `ContentDelegate.onFullScreen` with Back exit, `scan_videos` media sniffing, `automation_record_start`/`stop` & `automation_replay`, and live `ChromePrefs` feature config push.

### Changed & Fixed
- **Install as Web App (`MainActivity.kt`, `WebAppActivity.kt`, `AndroidManifest.xml`)**: Stopped stealing focus from Android's system pin prompt, fetched real manifest/favicon bitmaps, used SHA-256 `shortcutId` and broadcast `IntentSender` callbacks with a Snackbar **Open App** action, and respected the chosen browser engine.
- **GeckoView Black-Screen Fix (`GeckoEngineImpl.kt`, `MainActivity.kt`)**: Maintained a single persistent `GeckoView` inside `webViewHost` with visibility toggling, clean `releaseSession()`/`setActive()` swaps, `webExtensionController.setTabActive`, `isAttachedToWindow` guards, crash auto-recovery (up to 2 reloads in 10s), and proper `onResume()`/`onPause()` forwarding.
- **Updater Sheet Scrolling (`dialog_updater_sheet.xml`, `ChromeUpdater.kt`)**: Wrapped dialog content in `NestedScrollView` with pinned header/buttons and an 86% max height.
- **Dialog Migration**: Replaced all remaining `AlertDialog.Builder` calls across `MainActivity`, `SettingsActivity`, `DownloadsActivity`, `ExtensionsActivity`, `TriggersActivity`, `BookmarksActivity`, `HardenedWebViewFactory`, `WebViewDialogHelper`, and `GeckoEngineImpl`.

### Security & Hardening
- **GeckoView `onLoadRequest()` (`GeckoEngineImpl.kt`)**: Routes external schemes through `HardenedWebViewFactory.handleExternalScheme()` and returns `DENY`, while enforcing main-frame HTTPS-first upgrades and ad/malware blocklist filtering.
- **Local OpenAI Server (`LocalOpenAiServer.kt`)**: Switched to `runBlocking(Dispatchers.IO)` with `withTimeoutOrNull(60_000L)`, returning HTTP `408 Request Timeout` (`timeout_error` JSON) on expiry.

---

## [0.21] - 2027-01-01 (`versionCode 25`)

Full security and stability hardening pass across Android WebViews, encrypted backups, extension isolation, and GeckoView permissions, plus the **Windows LibreWolf CI packaging fix**, **legacy RNA-TV cleanup**, and **automated screenshot workflow**.

### Added
- **Security & Browsing Helpers (`HardenedWebViewFactory.kt`, `WebViewDialogHelper.kt`, `DocxSanitizer.kt`)**: Unified hardened WebView settings, HTTPS-first upgrades, allowlisted external intent confirmations, exact Dino asset matching, omnibox bang shortcuts (`!g`, `!ddg`, `!b`/`!brave`, `!w`/`!wiki`, `!gh`, `!yt`, `!r`/`!reddit`, `!so`, `!mdn`), and nonce-CSP HTML sanitization for DOCX previews.
- **Encrypted v3 `.data` Backups (`BackupRestoreManager.kt`, `SettingsActivity.kt`)**: PBKDF2-HMAC-SHA256 (200,000 iterations) + AES-256-GCM encrypted backup envelope with cookies unchecked by default and an 8+ character passphrase requirement when exporting site data/cookies.
- **HTML5 Fullscreen Video, PiP & WebApp Parity (`MainActivity.kt`, `WebAppActivity.kt`)**: Added fullscreen video playback (`onShowCustomView`/`onHideCustomView` + back exit), Android 8.0+ Picture-in-Picture on leaving fullscreen video, file upload picker, JS/HTTP auth dialogs, and Safe Browsing warnings.
- **Automated Screenshot CI (`.github/workflows/screenshots.yml`, `app/src/debug/AndroidManifest.xml`, `README.md`)**: Debug-only manifest export overlay capturing 11 key screens into `screenshots/` with a gallery in `README.md`.

### Changed & Fixed
- **Extension & Network Isolation (`ExtensionBackgroundHost.kt`, `LocalOpenAiServer.kt`, `GeckoEngineImpl.kt`, `DocumentViewerActivity.kt`)**: Added `isCallerOriginTrusted` checks on every `CosExtBridge` method, SSRF-safe DNS blocking private/reserved/CGNAT/mapped-IPv6 targets (fail-closed), fail-closed GeckoView permission defaults + prompt delegates, bounded `LocalOpenAiServer` concurrency (`Semaphore(2, true)` + 95s timeout), sandboxed document viewer, and Android backup exclusions (`backup_rules.xml`, `data_extraction_rules.xml`).
- **Windows LibreWolf CI & Installer (`.github/workflows/build-windows.yml`, `ChromeOnSteroids.iss`, `build-extension.mjs`)**: Fixed `.xpi` output path, normalized 4-part Inno Setup version, verified `omni.ja` `ZIP_STORED`, switched portable archive packaging to Python `zipfile`, and required `esbuild` in CI.
- **Legacy Cleanup & Null Safety**: Removed unused `com.frostysys.runtime` ProGuard rules, fixed `cd rnatv` and FAQ copy in `README.md`/`CONTRIBUTING.md`, renamed `--rna-*`/`.rna-*` tokens across `website/` to `--cos-*`/`.cos-*`, locked 10 internal activities to `android:exported="false"` in release builds, and removed remaining unsafe Kotlin `!!` assertions.

---

## [0.20] - 2026-12-31 (`versionCode 24`)

Replaced the obsolete **Windows Kotlin Multiplatform (KMP)** desktop target (`desktopApp/`, `shared/`) with a standalone **Windows x64 desktop browser** built by **repackaging the official LibreWolf Windows x86_64 Portable build** in `desktop-windows/` via `.github/workflows/build-windows.yml`, complete with the bundled **Ask Steroids** WebExtension sidebar, **zero-API-key offline voice**, and **Android Comet voice & mixed-content fixes**.

### Added
- **Standalone Windows LibreWolf Repack (`desktop-windows/`)**: Added `build_ico.py` (multi-res `.ico` from real repo SVG/PNG), `rebrand_and_pack.py` (strict `ZIP_STORED` `omni.ja`/`browser/omni.ja` patching, localization/icon rebranding, PE metadata via `rcedit`, native C# launcher with runtime `policies.json` `file:///` URI sync), `librewolf.overrides.cfg`, `policies.json` (retaining uBlock Origin), and `userChrome.css`/`userContent.css`.
- **Ask Steroids WebExtension (`desktop-windows/extension/`)**: MV2 sidebar (`Alt+S`) with Comet stacked cards (bluish user prompt + warm amber AI reply), active tab context capture, custom triggers, Web-to-API drivers (ChatGPT, Gemini, Claude, Perplexity), local Whisper WASM STT + VAD, Windows `speechSynthesis`, optional local Kokoro neural TTS (`q8`), and automated secret scanning.
- **Installer & Dedicated Windows CI (`desktop-windows/installer/ChromeOnSteroids.iss`, `.github/workflows/build-windows.yml`)**: Builds `ChromeOnSteroids-Setup.exe`, `ChromeOnSteroids-Portable.zip`, and `SHA256SUMS-windows.txt` on tag push or manual dispatch with zero hardcoded API keys.

### Changed & Fixed
- **Retired Windows KMP Target**: Deleted `desktopApp/` and `shared/`, cleaned `settings.gradle.kts`, and removed the old KMP Windows job from `.github/workflows/build.yml` without modifying the Android app or Android CI job.
- **Android Comet Voice & Security**: Fixed tap/long-press behavior in `CometVoiceController.kt` (tap starts voice, long-press reveals typing bar without opening keyboard) and tightened `WebAutomationEngine.kt` to `MIXED_CONTENT_NEVER_ALLOW`.

---

## [0.19] - 2026-12-29 (`versionCode 23`)

Unified **Android and Windows Desktop** on a **true zero-dependency Kotlin Multiplatform (`:shared`) core** with **1:1 mobile-to-PC feature parity** — real multi-provider **Ask Steroids AI** in a **Comet frosted glass** side panel, **full extension management** (Chrome/Firefox/Edge/Opera + CRX2/CRX3/XPI/ZIP + unpacked), **all 24 mobile settings** (100% local-first, zero profiles), **persistent browser pages**, and cross-platform **`.data` v2 backup & restore**.

### Added & Unified
- **Shared KMP Core (`:shared`)**: Added `MiniJson`, `SharedModels`, `SharedCatalogs` (NetworkPolicy, 17 DoH DNS providers, full AdBlock rules/CSS/JS, 17 site permissions + 13 content settings, 31 toolbar actions), `SharedAiRouter` (keyless Kilo → OVHcloud → Pollinations → AI Horde + BYOK Sandbase/Gemini/Custom OpenAI), `SharedExtensionInstaller` (CRX2/CRX3/XPI/ZIP unpacker with Zip-Slip protection + MV2/MV3 manifest parser + AMO v5 resolver), `SharedBackupFormat` (`.data` v2), Yahoo! in `SearchEngines`, and expanded `LocalSettings`.
- **Windows AI & Comet Panel (`DesktopAiService.kt`, `DesktopAiPanel.kt`)**: Wired real `SharedAiRouter` with live `/models` warmup, routing metrics, BYOK controls, session management, quick prompts, Windows SAPI TTS, warm amber AI cards, and bluish user speech cards (`aiHideUserSpeechBox` OFF by default).
- **Windows Extensions, Pages & 1:1 Settings (`DesktopDataStore.kt`, `DesktopExtensionsPage.kt`, `DesktopBrowserPages.kt`, `DesktopSettingsScreen.kt`, `DesktopSettingsAiTab.kt`, `DesktopSettingsExtraTabs.kt`)**: Added persistent `%LOCALAPPDATA%\ChromeOnSteroids\` storage, store/local/unpacked extension installer with icons & permissions dialog, Bookmarks, History, streaming HTTP Downloads, Delete browsing data, Triggers (`.str`/`.stra`), View source, Dino game, all 24 settings screens (no profiles), and `.data` v2 export/import.

---

## [0.18] - 2026-12-28 (`versionCode 22`)

Added **Kotlin Multiplatform (`:shared` + `:desktopApp` Compose Multiplatform)** for **Windows Desktop** in two variants (**JCEF + WebView2** and **WebView2-only**, both `.exe` and portable `.zip`), fixed **Android file & image uploads** in both WebView and GeckoView, delivered **Chrome Desktop UI/UX parity** (merged draggable/tear-off tab strip, Search Tabs `Ctrl+Shift+A`, `Ask Steroids` side panel, omnibox `Install app` 2-step Windows shortcut installer, pinned extension icons + `Load unpacked`, Tools & Actions menu, right-click Context Menu / `Inspect`, Chrome-style Settings without profiles, and silent variant-strict background updates), added **Android parity** (long-press context menu, Print, Search this tab with Google Lens, On startup, and Performance/Memory Saver settings), updated the **website** with ABI auto-detection and a circular `⋮` all-builds menu on the same row, and added a **`build-windows`** job to `.github/workflows/build.yml`.

### Added & Fixed
- **Android File & Image Uploads (`BrowserEngine.kt`, `GeckoEngineImpl.kt`, `MainActivity.kt`)**: Wired `WebChromeClient.onShowFileChooser` and GeckoView `PromptDelegate.onFilePrompt` to a shared `ActivityResultLauncher` with MIME filtering and multi-select support.
- **Android Parity (`ChromePrefs.kt`, `popup_chrome_menu.xml`, `ic_print.xml`, `MainActivity.kt`, `SettingsActivity.kt`)**: Added long-press image/link/page context menu, Print (`PrintManager`), Search this tab with Google Lens, On startup mode & URL list, Performance (Memory Saver & Preload pages), pinned extension prefs, and restored Home as default top-left slot hint.
- **Shared KMP Module (`:shared`)**: Added `SteroidsConfig`, `LocalSettings`, `SearchEngines` / `BrowserShortcuts`, and strict variant-matching `UpdateMatcher` + SHA-256 parser.
- **Windows Desktop Compose Multiplatform (`:desktopApp`)**: Implemented `DesktopEngineAdapter` (`WebView2EngineAdapter` + reflection-safe `JcefEngineAdapter`), `WindowsIntegration` (persistent `%LOCALAPPDATA%\ChromeOnSteroids\UserData`, WebView2 Evergreen check/bootstrap, native dialogs, Start Menu & Desktop `.lnk` web app installer, startup registry toggle, proxy launcher), `DesktopUpdater` (variant-strict silent background updates + SHA-256 + apply-on-exit staging), `DesktopBrowserWindow`, `DesktopSettingsScreen`, and `Main.kt` (`--app=<url>` & multi-window tear-off tabs).
- **Website & CI (`website/`, `.github/workflows/build.yml`)**: Auto-detect device ABI on primary Download APK button with circular `⋮` overflow menu on the same row listing every Android & Windows build; added `build-windows` (`windows-latest`) job building, zipping, hashing, and syncing both Windows variants to GitHub Releases while preserving notes.

---

## [0.17] - 2026-12-27 (`versionCode 21`)

Restored **Home as the default top-left toolbar button**, fixed **AI Agent clicking in GeckoView mode**, fixed **GeckoView extension popups closing on scroll up**, restyled the **live voice user speech box** to match the full-width **Comet frosted glass card** in **bluish** (paired with the warm **yellowish/amber** AI reply card), and bumped **GeckoView to stable 162 (`162.0.20261214154921`)**.

### Fixed & Improved
- **Top-Left Toolbar Default (`ChromePrefs.kt`, `MainActivity.kt`)**: Restored the default top-left toolbar button action from `downloads` back to `home` (remains fully customizable in Settings).
- **GeckoView 162 Upgrade (`gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/gecko/AndroidManifest.xml`)**: Updated GeckoView from `150.0.20260511200624` to stable `162.0.20261214154921`, bumped `compileSdk` to `37` (keeping `minSdk = 23` and `targetSdk = 36`), added `com.google.android.gms.fido` to the gecko `tools:overrideLibrary` list, and enabled `-Xskip-metadata-version-check` for transitive `kotlin-stdlib:2.4.21`.
- **AI Agent Clicking in GeckoView (`cos_agent/manifest.json`, `background.js`, `content_agent.js`, `GeckoEngineImpl.kt`)**: Added `geckoViewAddons` and `activeTab` permissions (`v1.1.0`), `document_end` injection with on-demand `tabs.executeScript` fallback, open Shadow DOM traversal, closest clickable ancestor resolution, full pointer/mouse click sequence with coordinates, anchor navigation fallback, and automatic bridge reconnection/retry queueing when `agentPort` is temporarily null.
- **Extension Popup Scrolling (`GeckoEngineImpl.kt`)**: Disabled `BottomSheetDialog` dragging over the popup `GeckoView`, disabled nested scrolling with touch-intercept suppression, added a header close (`X`) button and handle-only drag-to-dismiss, and sized popups dynamically to 72% of screen height.
- **Comet Live Voice Cards (`activity_main.xml`, `CometVoiceController.kt`)**: Replaced the purple floating user speech bubble with a full-width Comet frosted glass card matching the exact geometry and typography of the AI reply card, colored bluish for user speech while keeping the AI reply card warm yellowish/amber.

---

## [0.16] - 2026-12-27 (`versionCode 20`)

Fixed the **default-browser card logo & alignment**, polished **All sites & Search sites**, prevented **Google login and cookie loss across app updates**, upgraded **`.data` Backup & Restore to v2** with real SQLite cookies and WebView `localStorage`, fixed the **live speech box toggle** (now **OFF by default** with a distinct indigo user speech bubble), and made the **AI Voice Agent talk back (TTS) immediately**.

### Fixed & Improved
- **Settings UI Polish (`item_default_browser_card.xml`, `activity_settings.xml`, `SettingsActivity.kt`)**: Replaced the white-background launcher mipmap on the default-browser card with the transparent `logo_chrome_steroids_vector`, matched card colors to Settings, removed double horizontal margins on the default-browser card, **Search sites**, **All sites**, and **Backup & restore**, rebuilt **Search sites** as an omnibox-style pill with icon and clear button, and used neutral badges with real SQLite cookie counts.
- **Persistent Logins Across Updates (`ChromeApp.kt`, `MainActivity.kt`, `ChromeUpdater.kt`)**: Enabled cookie acceptance at startup and flushed `CookieManager` eagerly on page load, `onPause`, `onStop`, and right before launching APK updates.
- **Real Site Data Backup & Restore v2 (`BackupRestoreManager.kt`, `SettingsActivity.kt`)**: Reads and writes real cookies from WebView Chromium SQLite (`Cookies`), GeckoView SQLite (`cookies.sqlite`), and `CookieManager` fallback with full RFC attributes (`Domain`, `Path`, `Secure`, `HttpOnly`, `SameSite`, `Expires`, `Max-Age`), plus WebView `Local Storage/leveldb` files with path-traversal protection.
- **Voice Speech Bubble, Toggle Fix & Instant TTS (`activity_main.xml`, `CometVoiceController.kt`, `VoiceAgentDialog.kt`, `ChromePrefs.kt`)**: Added a distinct indigo/violet user speech bubble showing live speech transcripts, migrated `"Hide speech box while speaking"` to default **OFF** and fixed it so it never hides the AI response card, and pre-warmed TTS with `AudioAttributes`, `Locale.US` fallback, pending reply queueing, and immediate speaking before disk writes.

---

## [0.15] - 2026-12-27 (`versionCode 19`)

Added a **1:1 Chrome-style default browser prompt card** in Settings, **per-site Android WebView switching** from the Site Info popup, **full Chrome-style Site Settings & All Sites** with real Android runtime permission granting, **working Firefox theme tinting** in GeckoView, a **separate WebView-only package ID** (`com.frostysys.chromeonsteroids2`), **cross-edition `.data` backup & restore**, **compressed per-ABI GeckoView APKs (~60–70 MB)** with **automatic ABI-aware updates**, and a **cleaned-up Chrome Dino game** with automatic night mode.

### Added
- **Default Browser Card (`item_default_browser_card.xml`, `SettingsActivity.kt`)**: Dismissible Chrome-style banner at the top of Settings when Chrome on Steroids is not the default browser, with the Chrome on Steroids logo and **Open settings** button.
- **Full Site Settings, All Sites & Real Permission Grants (`SitePermissionCatalog.kt`, `SettingsActivity.kt`, `dialog_site_info.xml`, `GeckoEngineImpl.kt`)**: 17 site permissions, 13 content toggles, Dark theme for websites, Saved zoom for sites, Data stored, Automatically remove permissions, **All sites** search & **Delete and reset?** dialog, expandable **More permissions** in Site Info, and real Android runtime permission requests on both GeckoView and WebView.
- **Per-Site WebView Override (`ChromePrefs.kt`, `MainActivity.kt`)**: Toggle **"Use Android WebView for this site"** directly inside Site Info to switch and reload that site's tab between GeckoView and Android WebView.
- **Cross-Edition Backup & Restore (`BackupRestoreManager.kt`, `SettingsActivity.kt`)**: Export and import user-selectable `.data` archives covering bookmarks, site data & cookies, history, favorites/shortcuts, per-site configs (safely ignored when unsupported in WebView-only), and general settings.
- **Separate WebView-Only Package ID (`app/build.gradle.kts`, `ChromeUpdater.kt`)**: `webview` flavor now builds as `com.frostysys.chromeonsteroids2` so both editions can be installed side by side, with strict same-signer verification across both package IDs in the updater.
- **Compressed Per-ABI GeckoView Splits & ABI-Aware Updater (`app/build.gradle.kts`, `ChromeUpdater.kt`, `generate_update_feed.py`, `bump_version.py`, `build.yml`)**: Enabled `useLegacyPackaging = true` and opt-in `-PenableGeckoAbiSplits=true` to produce `arm64-v8a`, `armeabi-v7a`, and `x86_64` APKs alongside the universal APK; the in-app updater automatically selects the smallest compatible ABI APK for the device.

### Fixed & Improved
- **Firefox Themes in GeckoView (`FirefoxThemeHelper.kt`, `GeckoEngineImpl.kt`, `MainActivity.kt`)**: Extracts `theme.colors` from `.xpi` packages (with AMO API v5 fallback) and dynamically tints toolbars, omnibox pill, status/navigation bars, icons, text, and NTP background; cleanly restores original chrome styling on disable/uninstall.
- **Chrome Dino Game (`app/src/main/assets/dino/dino.html`)**: Removed third-party branding, social widgets, external scripts, and the Chrome UA gate, and added automatic night mode matching system/app dark theme on both GeckoView and WebView.

---

## [0.14] - 2026-12-27 (`versionCode 18`)

Enabled **native Firefox extensions & themes in GeckoView**, rebranded **`addons.mozilla.org`** in GeckoView mode (**Chrome on Steroids** logo, header text, and **"Add to Steroids"** install buttons), added a built-in **GeckoView AI agent DOM bridge** so the AI agent clicks/types/scrolls/reads natively, and redesigned the **Extensions quick sheet store menus** with centered experimental store modals.

### Added
- **Native GeckoView WebExtensions & Themes (`GeckoEngineImpl.kt`, `BrowserEngine.kt`)**: Full `PromptDelegate`, `AddonManagerDelegate`, `ActionDelegate` (native popup bottom sheets), and `TabDelegate` wiring, plus native listing, enable/disable, uninstall, and options launching in both the Extensions quick sheet and `ExtensionsActivity`.
- **Built-in GeckoView Bridge Extension (`app/src/gecko/assets/extensions/cos_agent/`)**: Native messaging bridge connecting `cosAgent` for AI agent DOM actions (`extract_page_text`, `extract_elements`, `click_element`, `type_text`, `scroll_down`, `scroll_up`) and `addons.mozilla.org` rebranding & click interception.
- **AMO `.xpi` Resolver (`ExtensionStore.resolveAmoXpiUrl`)**: Resolves both extensions and themes to signed `.xpi` URLs via AMO v5 API (with `latest.xpi` fallback) for native GeckoView installation.

### Changed & Improved
- `MainActivity.showExtensionsQuickSheet()` shows **`Store`** + **`More`** (experimental modal: Chrome, Edge, Opera) + **`Manage`** in GeckoView mode, and **`View Stores`** (all experimental modal: Firefox, Chrome, Edge, Opera) + **`Manage`** in WebView mode.
- `MainActivity.openStoreInNewTab` now opens store tabs in GeckoView when GeckoView mode is active.
- `MainActivity.renderActiveTab` updates `setTabActive` on GeckoView sessions for accurate active-tab resolution in extensions and the AI agent.
- `SteroidsSheetDialog`, `VoiceAgentDialog`, `CometVoiceController`, and `MainActivity.executeAgentAction` now operate seamlessly on both GeckoView and WebView tabs.

---

## [0.13] - 2026-12-26 (`versionCode 17`)

Upgraded the **in-app updater** with **edition-matched updates** and **SHA-256 verification for both APKs**, **cross-edition download buttons**, **toggleable startup update checks**, redesigned **M3 Expressive updater popups**, **updated AndroidX/Material dependencies**, and **Node 24 / v7 GitHub Actions**.

### Added
- **Edition-Aware Updater & Cross-Edition Switcher (`ChromeUpdater.kt`, `generate_update_feed.py`)**: Full builds update to `ChromeOnSteroids-v<ver>-github.apk` and WebView-only builds update to `ChromeOnSteroids-v<ver>-github-webview.apk`, with exact SHA-256 verification from `update.json` or `SHA256SUMS.txt` for both. Added **"Get full app (GeckoView + WebView)"** / **"Get WebView-only version"** buttons in **Settings → Updates & installer**.
- **M3 Expressive Updater Popups (`dialog_updater_sheet.xml`, `ChromeUpdater.kt`)**: Replaced legacy `AlertDialog` popups (update available, downloading APK, ready to install, permission prompt, and failure) with modern rounded bottom sheets, badge pills, and animated `LinearProgressIndicator` cards.
- **Startup Update Check (`MainActivity.kt`, `ChromePrefs.kt`, `SettingsActivity.kt`)**: Automatically checks for updates on launch (enabled by default, toggleable in **Settings → Updates & installer**) and remembers dismissed tags when tapping **Later**.

### Changed & Improved
- Updated `appcompat` (`1.7.1`), `material` (`1.13.0`), `constraintlayout` (`2.2.1`), `activity-ktx` (`1.11.0`), `lifecycle-runtime-ktx` (`2.9.4`), and `webkit` (`1.14.0`).
- Migrated GitHub Actions workflows to `actions/checkout@v7`, `actions/upload-artifact@v7`, `actions/setup-python@v7`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6`, and `softprops/action-gh-release@v3`.

---

## [0.12] - 2026-12-26 (`versionCode 16`)

Added **dual-engine browsing** with **Mozilla GeckoView 150** as the default engine on Android 8.0+ and a **Settings toggle** back to Android WebView, preserved **Android 6.0–7.x** compatibility via automatic WebView fallback, introduced a dedicated **WebView-only release APK flavor**, and refined **toolbar customization** and **Live Voice** controls.

### Added
- **Dual-Engine Product Flavors (`app/build.gradle.kts`, `settings.gradle.kts`, `libs.versions.toml`)**: Added `engine` flavor dimension (`gecko` default with GeckoView 150 and `tools:overrideLibrary` for API 23 install; `webview` lightweight flavor excluding GeckoView entirely).
- **GeckoView Engine Bridge (`BrowserEngine.kt`, `GeckoEngineImpl.kt`)**: Implemented flavor-safe reflective loading guarded by `SDK_INT >= 26`, full `GeckoSession` navigation/title/progress/download/find/new-tab/desktop-mode wiring, built-in Dino loading, and `WebExtensionController.install()` support.
- **Browser Engine Settings (`SettingsActivity.kt`, `ChromePrefs.kt`)**: Added **Settings → Basics → Browser engine** with radio toggle between GeckoView and Android WebView, searchable entry, compatibility messages, and flavor/engine display in **About Chrome**.
- **Dual-APK CI Pipeline (`.github/workflows/build.yml`)**: Builds, zipaligns, signs, checksums, and attaches both `ChromeOnSteroids-v0.12-github.apk` (GeckoView + WebView) and `ChromeOnSteroids-v0.12-github-webview.apk` (WebView-only).

### Changed & Improved
- All top (Left, Tabs, Share) and bottom (Buttons 1–4) toolbar slots are customizable, **Downloads** replaces **Home** by default, and **Live Voice Mode** can be assigned directly to any toolbar button.
- The small square stop button closes Live Voice Mode immediately, and re-tapping the voice button when assigned to AI (or any Live Voice toolbar button) toggles it off.
- Added R8 keep rules for `BrowserEngineManager`, `GeckoEngineImpl`, and `org.mozilla.geckoview.**`.

---

## [0.11] - 2026-12-26 (`versionCode 13`)

Refined **Live Voice controls** (tap activates voice, press-and-hold reveals typing without opening keyboard, auto-listen after speech, new hide toggles), isolated **WebExtension message buses** with async reply correlation, `_locales` i18n, and rebuilt MV3 **DNR rules**, comprehensive **security hardening** across browsing tabs, extension sandboxing, localhost AI server, updater, TLS, DNS, backups, and exports, plus **6 new Help Center guides (62 total)**.

### Added
- **Voice Display Toggles (`SettingsActivity`, `ChromePrefs`, `CometVoiceController`)**: Added **Hide AI card when speaking** and **Hide AI text display entirely** (both off by default).
- **Isolated Extension Messaging & i18n (`ExtensionEngine.kt`, `ExtensionBackgroundHost.kt`)**: Added per-extension isolated buses, async `reqId` reply correlation (Promise + callback, 10s timeout), `_locales` placeholder loading, `importScripts()` shim, `onInstalled`/`onStartup` dispatch, `tabsProvider`/`onUpdated` events, and dynamic DNR rule methods.
- **6 New Help Center Guides (`62 Guides`)**: Added `voice-controls-and-display.html`, `extension-isolation-and-messaging.html`, `extension-sandbox-and-permissions.html`, `local-ai-server-security.html`, `verified-updates-and-tls.html`, and `geckoview-roadmap.html`.

### Changed & Fixed
- Single-tapping the amber button or voice waveform pill activates voice directly; press-and-hold or card tap shows the typing bar without auto-opening the keyboard; only tapping the input box opens the keyboard. Both `CometVoiceController` and `VoiceAgentDialog` wait `300ms` after speech completes before resuming listening.
- Rebuilt `ExtensionRuleEngine.kt` with accurate `urlFilter`, length-guarded `regexFilter`, resource-type/initiator-domain filters, priority sorting, and bounded limits; added LRU cap (`MAX_BG_HOSTS = 8`) and `onTrimMemory` cleanup.
- Upgraded `SecureDnsResolver.kt` with synchronized 5-minute TTL caching and async background warming.
- Fixed `routeRuntimeMessage` arity bug, unintercepted `cos-ext-*.local` assets in tabs, orphaned sanitized storage keys on uninstall, and root cache document exports.
- Disabled automatic YouTube trailing-dot URL rewriting (kept dot stripping recovery) and added confirmation dialogs for external install/download intents.

### Security & Privacy
- Replaced global `CosExtBridge` in browsing tabs with origin-restricted `CosStoreBridge` and narrow `CosExtMsgBridge` web message listeners.
- Enforced canonical extension path confinement (`resolveSafeExtensionFile`), MV2/MV3 `web_accessible_resources` checks, modern TLS + local-address blocking on extension fetches, and strict `ext.id` bridge scoping.
- Hardened `LocalOpenAiServer` to loopback-only with mandatory Keystore-backed Bearer auth (constant-time check), no wildcard CORS, and `nosniff`/`no-store` headers.
- Hardened `ChromeUpdater` with modern TLS, pinned hosts, fail-closed SHA-256 verification, and installed-app signing cert matching.
- Disabled default cleartext traffic and mixed content, narrowed `FileProvider` paths, bounded CRX/ZIP/DOCX unpacking, and excluded sensitive prefs from cloud backups and device transfers.
- Bumped to **`v0.11` (`versionCode = 13`)**.

---

## [0.10] - 2026-12-26 (`versionCode 10`)

Comet-style **Live Voice Agent** & refreshed AI chat sheet with inline dictation, persistent **WebExtension background host** with byte-0 API injection, MV3 **declarativeNetRequest** blocking, **YouTube AdBlock & SponsorBlock** boosters, fixed **Opera Add-ons** & store tab launches, popup scroll lock, edge-to-edge **Extensions UI**, and **7 new Help Center guides (56 total)**.

### Added
- **Comet Live Voice Agent (`CometVoiceController.kt`, `CometWaveBarView.kt`)**: Morphs bottom toolbar icons outward while blooming a 60fps dot-matrix waveform pill beneath a frosted glass card with warm-amber ↔ deep-teal ambient glow, streaming replies, mute/mic/keyboard/stop controls, and tap-to-type inline input.
- **Comet Chat Refresh (`SteroidsSheetDialog.kt`, `dialog_steroids_sheet.xml`)**: Added site context header card, **Summarise** / **Translate** quick tiles, inline `SpeechRecognizer` dictation directly into the prompt field, and dual-mode white circular **Live ↔ Send** morph button.
- **Extension Background Host & DNR Engine (`ExtensionBackgroundHost.kt`, `ExtensionRuleEngine.kt`)**: Persistent headless WebView host for MV2 `background.page`/`scripts` & MV3 `service_worker`, central message router, native OkHttp CORS-bypassing fetch bridge, and MV3 static JSON DNR blocking in `shouldInterceptRequest()`.
- **YouTube AdBlock & SponsorBlock Boosters (`ExtensionEngine.kt`)**: Automatic ad skipping/hiding for ad blockers and live SponsorBlock segment skipping via `sponsor.ajay.app`.
- **7 New Help Center Guides (`56 Guides`)**: Added `comet-live-voice-agent.html`, `comet-chat-and-dictation.html`, `extension-runtime-and-background.html`, `youtube-adblock-and-sponsorblock.html`, `opera-edge-firefox-extensions.html`, `extension-popups-and-scrolling.html`, and `troubleshooting-extensions.html`.

### Changed & Fixed
- Fixed MV2 `background.scripts` parsing bug in `ExtensionStore.kt` and moved `chrome.*`/`browser.*` injection to byte-0 inside `interceptExtensionResource()`.
- Fixed Opera Add-ons downloads with `OPR/116` headers, `Referer`, and detail-page scraping fallback.
- Fixed Chrome/Firefox/Edge/Opera store launches via `openStoreInNewTab()` and `EXTRA_OPEN_STORE_URL`.
- Fixed extension popup scroll lock (`BottomSheetBehavior.isDraggable` paused while touching WebView), `textZoom = 100`, and **Fit/1:1** toggle.
- Fixed `ExtensionsActivity` edge-to-edge system bar insets and right-pinned `Refresh` + red `Delete` buttons.
- Bumped to **`v0.10` (`versionCode = 10`)** across Gradle, website, Help Center, Fastlane, `SECURITY.md`, `README.md`, `AI_SYSTEM.md`, and `documentation.md`.

---

## [0.09] - 2026-12-26 (`versionCode 9`)

Multi-store extension installs for **Chrome Web Store**, **Firefox Add-ons (`.xpi`)**, **Microsoft Edge Add-ons**, and **Opera Add-ons** with a native **Add to Chrome on Steroids** bar, expanded `chrome.*` / `browser.*` APIs, dynamic `BuildConfig.VERSION_NAME` headers, and upgraded automated repo-wide version syncing.

### Added
- **Multi-Store Extension Support (`ExtensionStore.kt`, `ExtensionsActivity.kt`)**: Install and update extensions from Chrome Web Store (`.crx`), Firefox Add-ons (`.xpi` via AMO API v5 + `latest.xpi` fallback), Edge Add-ons, Opera Add-ons, direct `.crx`/`.xpi` links, and local `.crx`/`.xpi`/`.zip` files.
- **Native Store Install Bar (`activity_main.xml`, `MainActivity.kt`)**: Crisp Android bar rendered directly above the bottom toolbar on supported store detail pages so desktop viewport zoom never hides or shrinks the install button.
- **Enhanced `chrome.*` & `browser.*` Shim (`ExtensionEngine.kt`)**: Added Firefox `browser_specific_settings.gecko.id`, multiple `background.scripts`, `runtime.getBrowserInfo`/`getPlatformInfo`/`connect`, `storage.managed`, `extension`, `tabs` events, and stubs for `windows`, `contextMenus`, `webRequest`, and `cookies`.
- **Automated Repo-Wide Version Sync (`bump_version.py`, `bump-version.yml`)**: Expanded sync coverage to all 49 Help Center guides, `search-index.js`, `README.md`, `SECURITY.md`, `AI_SYSTEM.md`, and `documentation.md`, plus a `--check` verification mode.

### Changed & Fixed
- Fixed Chrome Web Store *"Item currently unavailable"* banner and disabled **Add to Chrome** button by unlocking/relabeling store buttons as **Add to Steroids**.
- Replaced hardcoded `0.01` / `0.05` User-Agent & Client-Agent headers in `VideoDownloadHelper.kt` and `SteroidsAiRouter.kt` with `BuildConfig.VERSION_NAME`.
- Bumped to **`v0.09` (`versionCode = 9`)** across Gradle, website, Help Center, Fastlane, `SECURITY.md`, `README.md`, `AI_SYSTEM.md`, `documentation.md`, and issue templates.

---

## [0.08] - 2026-12-26 (`versionCode 8`)

Resumable downloads saved to **`Downloads/Chrome on Steroids`** with Chrome-style progress ring, MB left & ETA, **Continue** and cross-link auto-resume, plus exported **Activity Intents** and **`steroids://`** deep links documented in `documentation.md` and the Help Center.

### Added
- **Resumable Download Engine (`DownloadEngine.kt`)**: Persistent `.part` files, HTTP `Range` resume, automatic resume from a different link/mirror for the same filename, live progress notifications, Android 10+ `MediaStore.Downloads` (`Download/Chrome on Steroids`), and Android 6.0–9 runtime `WRITE_EXTERNAL_STORAGE` permission handling.
- **Chrome-Style Downloads UI (`DownloadsActivity.kt`, `DownloadProgressView.kt`)**: Circular progress ring around Pause/Continue icon, live `downloaded/total MB • MB left • secs left`, `Continue` & `New link` pills, date headers (`Just now`, `Today`, `Yesterday`), item overflow menu (`Share`, `Rename`, `Delete`), and long-press multi-select.
- **Exported Activity Intents & `steroids://` Deep Links (`AppIntents.kt`, `AndroidManifest.xml`)**: Exported actions and URIs for launching every app activity cleanly from shortcuts, automation apps, or `adb`.
- **Docs & Help Center (`49 Guides`)**: Created `app/releases/RELEASE_NOTES_v0.08.md` from `TEMPLATE.md`, updated `documentation.md`, added `website/help/activity-intents.html`, and refreshed `website/help/downloads-manager.html`.

### Changed & Fixed
- Routed `MainActivity`, `WebAppActivity`, and `ViewSourceActivity` downloads through `DownloadEngine` into `Downloads/Chrome on Steroids`.
- Bumped to **`v0.08` (`versionCode = 8`)** across Gradle, website, Help Center, issue templates, and `SECURITY.md`.

---

## [0.07] - 2026-12-25 (`versionCode 7`)

Progressive AI copy retry backoff, scroll-safe pull-to-refresh with a Settings toggle, native desktop Chrome Extensions & Chrome Web Store support, the offline Chrome Dino game (`steroids://dino`), and a built-in PDF/DOCX viewer & text editor for **Chrome on Steroids**.

### Added
- **Pull Down to Reload Toggle (`SettingsActivity`, `ChromePrefs`)**: Added **Pull down to reload** under **Settings → Appearance** (indexed in deep Settings search) to disable the pull-to-refresh gesture across browser tabs and Web App windows.
- **Inner-Container Scroll Guard (`ScrollGuard.kt`)**: Added a capturing JS scroll/touch observer wired to `CosScrollBridge` in `MainActivity` and `WebAppActivity` so pull-to-refresh only activates when the window and any nested scrollable container can no longer scroll up.
- **Desktop Chrome Extensions & Chrome Web Store (`ExtensionsActivity`, `ExtensionStore`, `ExtensionEngine`, `ExtensionPopupDialog`)**: Added Zip-Slip-safe CRX2/CRX3/ZIP unpacking, MV2/MV3 manifest parsing, `chrome.*` JS shim with persistent `chrome.storage`, Chrome Web Store install banner, overflow menu entry, toolbar slot support, and Help Center guide (`website/help/extensions.html`).
- **Chrome Dino Game (`assets/dino/dino.html`)**: Added the classic offline runner accessible at `steroids://dino`, `chrome://dino`, or offline errors with persistent high score, cacti, pterodactyls, duck/fast-fall, day/night inversion, and 8-bit sounds.
- **In-App PDF & DOCX Viewer & Editor (`DocumentViewerActivity`, `PdfTextParser`, `DocxCodec`)**: Added mobile-friendly reading mode, inline text editing, and exported manifest intent filters to act as a system PDF/DOCX viewer.

### Changed & Fixed
- **Progressive AI Copy Retry Backoff (`WebAutomationEngine.kt`)**: Replaced single-shot copy + premature fallback with progressive backoff (`1s → 2s → 3s → 4s → 5s → 5s…`) and async clipboard wait so slow web AI responses copy cleanly instead of returning broken DOM text deltas.
- **Scroll-Safe Pull-to-Refresh**: Fixed `SwipeRefreshLayout` triggering reload prematurely while webpages or SPA inner scroll containers can still scroll upward.
- **Version Sync**: Bumped to **`v0.07` (`versionCode = 7`)** across Gradle, website, Help Center, `website/update.json`, `SECURITY.md`, issue templates, and Fastlane metadata.

---

## [0.06] - 2026-12-25 (`versionCode 6`)

Deep Settings search, expandable scroll-safe bottom sheets, the **Triggers (`.str`)** web automation system, the **Steroids AI API Bridge (`.stra`)** with a pure-Kotlin localhost OpenAI-compatible server, and hands-free multi-step autonomous Voice & Text agents for **Chrome on Steroids**.

### Added
- **Triggers (`.str`) System (`TriggersActivity`, `TriggerStore`, `WebAutomationEngine`)**:
  - Added **Triggers** to the three-dot menu, customizable top toolbar slots (`ToolbarActionCatalog`), and **Settings → Steroids in Chrome**.
  - Supports **Click & Show** interactive on-page recording via the live `recordingPromptBar` and **Manual / Automatic** rule building with a visual button picker and URL pattern matching/rewriting.
  - Zero pre-populated example triggers; supports **Play**, Enable/Disable, Edit, Delete, export `.str` to Downloads, and SAF import.
- **Steroids AI API Bridge (`.stra`) & Localhost OpenAI Server (`LocalOpenAiServer`)**:
  - Guided 7-step interactive setup wizard on logged-in web AI sites (input test, Send button, optional Stop/Copy/New Chat buttons, multi-model `+` loop).
  - Pure-Kotlin localhost HTTP server (`127.0.0.1:11435/v1` customizable host/port/optional auth key) serving `/health`, `/v1/models`, and `/v1/chat/completions` (JSON + SSE streaming) in **Background** or **Seen** mode.
  - Export/import `.stra` profiles and use configured models directly inside the in-app **SteroidsAiRouter** and model picker.
- **Hands-Free Multi-Step Autonomous Agents (`BrowserAgentHelper`, `VoiceAgentDialog`, `SteroidsSheetDialog`)**:
  - Added rolling `agentMemory`, `done` / `finish` / `stop_agent` terminal handling, and multi-step execution loops (up to 10 steps in Voice Agent, 8 steps in Text Chat) refreshing DOM controls between actions.
  - Added **Auto-listen after speaking** (`UtteranceProgressListener` on `TextToSpeech`) with both a Voice Agent header toggle and a Settings permission toggle.

### Changed & Fixed
- **Deep Settings Search (`SettingsActivity.kt`)**: Expanded multi-token search index to cover individual toggles, sliders, and options across every sub-screen, hiding non-matching items immediately.
- **Scroll-Safe Expandable Bottom Sheets (`UiAnimUtil.configureExpandableBottomSheet`)**: Bottom sheets now open expanded and let nested ScrollViews scroll upward without collapsing or dismissing the sheet.
- **Version Sync**: Bumped to **`v0.06` (`versionCode = 6`)** across Gradle, website, Help Center, `website/update.json`, `SECURITY.md`, issue templates, and Fastlane metadata.

---

## [0.05] - 2026-12-25 (`versionCode 5`)

Customization, universal long-press video downloading, real-time SPA URL synchronization, centered home screen layout, online Help Center routing, and launcher icon/name switching fix for **Chrome on Steroids**.

### Added
- **Customizable Top Bar Slots (`ToolbarActionCatalog`, `ChromePrefs`, `MainActivity`, `SettingsActivity`)**:
  - Top-bar **Tabs** button is now **hidden by default**, with a toggle in **Settings → Appearance → Show tabs button on top bar**.
  - Both the **Tabs slot** and **Share slot** on the top toolbar can be replaced with **any action from the three-dot overflow menu**, Tab switcher, Voice search, or Hidden.
- **Universal Long-Press Video Downloader (`VideoDownloadHelper`)**:
  - Long-pressing any `<video>` element across the web (or YouTube/social video players) opens a dark bottom sheet with **Download video (MP4)**, **Download audio (MP3)**, **Copy video link**, and direct stream options.
  - Direct MP4/WebM streams queue straight into Android `DownloadManager`; YouTube and social platform URLs resolve through dynamic public Cobalt-compatible API instances with failover.
- **Hide Search Engine Logo Toggle**: Added **Show search engine logo** in both **Customise new tab page** and **Settings → Appearance**.

### Changed & Fixed
- **Fixed Launcher Logo & App Name Switching (`LogoHelper.kt`)**: Fixed the manifest namespace (`com.frostysys`) vs `applicationId` (`com.frostysys.chromeonsteroids`) mismatch that caused `setComponentEnabledSetting()` to silently fail.
- **Real-Time SPA URL Sync & Safer YouTube Trailing-Dot AdBlock**: Added `doUpdateVisitedHistory` and an injected JS `pushState` / `replaceState` / `popstate` / `hashchange` / `yt-navigate-finish` bridge so YouTube and other SPAs update the address bar instantly without reloading, trigger watch-video dot injection immediately when AdBlock is enabled, and recover from SSL/blank-page failures cleanly.
- **Vertically Centered Home Screen**: Centered the NTP hero/search/pills/shortcuts layout cleanly both with and without shortcuts/bookmarks enabled.
- **Home Settings Gear & Setup Cleanup**: Replaced the NTP profile icon with the Settings gear icon and removed the version badge from the Setup Wizard welcome card.
- **Help and Feedback**: Now opens `https://frosty-sys.github.io/CHROMEonSTEROIDS/help/index.html` right inside the browser.
- **Version Sync**: Bumped to **`v0.05` (`versionCode = 5`)** across Gradle, website, Help Center, `website/update.json`, `SECURITY.md`, issue templates, and Fastlane metadata.

---

## [0.04] - 2026-12-25 (`versionCode 4`)

Polish, bug fixes, interactive webpage agent control, Incognito AI chats, real DoH DNS blocking, swipe-to-close tabs, and scroll ergonomics for **Chrome on Steroids**.

### Added
- **Interactive Webpage Agent Control (`BrowserAgentHelper`, `VoiceAgentDialog`, `SteroidsSheetDialog`)**:
  - Extracts up to 60 visible clickable controls (buttons, links, tabs, inputs) on the active webpage and injects them into the AI prompt.
  - Added `click_element` and `type_text` agent actions so both voice and text AI can press exact buttons and fill/submit forms on live websites.
- **Incognito AI Chats**:
  - Added an **Incognito** toggle button next to the three-dots menu in `dialog_steroids_sheet.xml`. Normal mode lets you start ephemeral AI chats that aren't saved to history; inside an Incognito browser tab, AI is **locked to Incognito**.
- **Voice Assistant History Saved by Default**:
  - Voice conversations are saved to `ChromeStore` AI Chat History automatically unless Incognito or disabled in **Settings → Steroids in Chrome → Permissions → Save voice assistant history**.
- **Active Secure DNS (`SecureDnsResolver.kt`)**:
  - Wired all 17 DoH providers + Custom DoH URL into `WebView` subresource interception with an LRU cache to enforce DNS-level ad/malware/adult blocking, cleared cache on switch, and added **Test active DoH** + **System Private DNS** shortcut buttons.
- **Swipe-to-Close Tabs (`MainActivity.kt`)**:
  - Added smooth horizontal swipe dismissal (`ItemTouchHelper`) with fade animation on tab cards inside the tab switcher.

### Changed & Fixed
- **Seamless Logo & Fixed Launcher Icon Zoom**:
  - Removed the dark diagonal hairline seam between the green and red segments in `logo_chrome_steroids_vector.xml`, `logo_classic_chrome_vector.xml`, `website/assets/*.svg`, and all 20 regenerated legacy launcher mipmaps (`mdpi`–`xxxhdpi`).
  - Increased adaptive icon foreground inset to `26dp` so the mobile launcher icon fits cleanly with generous white padding.
- **Repository URL Updated Everywhere**: Updated all in-app, website, Help Center, script, and documentation links to `https://github.com/frosty-sys/CHROMEonSTEROIDS` and `https://frosty-sys.github.io/CHROMEonSTEROIDS/`.
- **YouTube Watch-Only Trailing-Dot AdBlock (`AdBlocker.kt`)**:
  - Fixed the blank reload loop by restricting trailing-dot injection strictly to `/watch?v=...` and `/shorts/<id>` video URLs, adding a per-video cooldown guard, and adding `onReceivedError` recovery via `stripYouTubeDot()`.
- **Cleaner AI Sheet UI**: Removed the redundant `X` close button from `dialog_steroids_sheet.xml` and removed the *"Say Open YouTube…"* subheading from `dialog_voice_agent.xml`.
- **Fixed Pull-to-Refresh Sensitivity**: Raised `SwipeRefreshLayout` drag threshold and added `onChildScrollUpCallback` checks in `MainActivity` and `WebAppActivity` so scrolling up never triggers accidental reloads.
- **Version Sync**: Bumped to **`v0.04` (`versionCode = 4`)** across Gradle, website, Help Center, `website/update.json`, `SECURITY.md`, issue templates, and Fastlane metadata.

---

## [0.03] - 2026-12-25 (`versionCode 3`)

Transparency, agentic AI UX, standalone Web Apps, DNS, YouTube AdBlock, View Source stability, and strict updater protection upgrade for **Chrome on Steroids**, keeping pure **Kotlin + XML Views** (zero Jetpack Compose) and **Android 6.0+ (`minSdk = 23`)** compatibility.

### Added
- **Transparent Vector Logos & Launcher App Name Toggle**:
  - Added pure transparent vector emblems (`logo_chrome_steroids_vector.xml`, `logo_classic_chrome_vector.xml`) and matching transparent SVGs (`website/assets/chrome-steroids-logo.svg`, `classic-chrome-logo.svg`). White background lives strictly on the phone launcher adaptive icon layer (`ic_launcher_background.xml`).
  - Trimmed built-in logo picker presets to **Chrome on Steroids** and **Classic Chrome** (plus zero-permission Photo Picker custom image).
  - Added **Launcher app name** toggle (`Chrome on Steroids` ↔ `Chrome`) using manifest `<activity-alias>` entries.
- **Modern AI Dropdowns & Aurora-Dark Chat History (`SteroidsSheetDialog`, `ChromeStore`)**:
  - Replaced flat `AlertDialog` menus in the AI sheet with rounded dark popups and a modern quick model picker bottom sheet.
  - Added persistent `AiChatSession` storage and a matching aurora-dark **Chat History** bottom sheet to browse, reopen, delete, or clear saved chats.
- **Agentic Text Chat & Compact Voice Agent (`BrowserAgentHelper`, `VoiceAgentDialog`)**:
  - Tapping the microphone button inside normal AI chat launches the compact `VoiceAgentDialog`.
  - Enabled agentic browser command execution directly inside normal text chat, plus clean `**bold**` markdown formatting in AI replies (`ChromeAdapters.kt`).
- **Standalone Web Apps & Chrome-Style Install / Shortcut Sheet (`WebAppActivity`, `dialog_install_shortcut.xml`)**:
  - Added **Fullscreen** action to the overflow menu top quick-action row.
  - Added **Install and create shortcut** sheet (all sites) offering **Install as Web App** (standalone `WebAppActivity` with ongoing top notification featuring **Open in Chrome on Steroids** and **Copy URL** actions, requesting `POST_NOTIFICATIONS` on Android 13+) and **Create shortcut** (**Open in Chrome on Steroids** vs **Separate WebView window**).
- **YouTube Extra AdBlock Dot Injection (`AdBlocker.maybeInjectYouTubeDot`)**:
  - Automatically injects a trailing dot after `.com` on YouTube URLs when AdBlocker is enabled, guarding against redirect loops.
- **Modern 17-Provider Secure DNS Selector (`DnsCatalog.kt`)**:
  - Replaced plain DNS dialog with a modern bottom sheet featuring 17 DoH providers (Cloudflare, AdGuard, Quad9, Control D, Mullvad, NextDNS, OpenDNS, Google, plus Custom DoH URL) with color-coded filter badges.

### Changed & Fixed
- **Strict Updater & Website Guard (`ChromeUpdater.kt`, `generate_update_feed.py`, `website/app.js`)**:
  - Fixed updater and website accidentally matching/downloading legacy `RNA-v4.x-github.apk` assets. All three now strictly require `chromeonsteroids` in APK asset names, scan recent releases when `/releases/latest` is legacy, and fall back safely to local Gradle metadata (`website/update.json`).
  - Added `packageManager.getPackageArchiveInfo(apk)?.packageName == context.packageName` verification before accepting downloads or launching the system installer.
- **View Source Crash Fix & Toolbar Actions (`ViewSourceActivity`, `activity_view_source.xml`)**:
  - Fixed Binder `TransactionTooLargeException` crash by passing HTML via cache file (`EXTRA_HTML_FILE`) instead of raw Intent string extras; added off-thread syntax highlighting plus **Copy**, **Download (`.html`)**, **Share**, and **Word Wrap** buttons.
- **Removed Opaque Square Logo PNGs**: Deleted `logo_serum_white.png`, `logo_serum_dark.png`, `logo_turbine_white.png`, and `logo_turbine_dark.png` from `res/drawable-nodpi/`.
- **Website SVG Branding**: Updated `website/index.html` and all 37 Help Center pages to render transparent `chrome-steroids-logo.svg`.
- **Version Sync**: Bumped `app/build.gradle.kts` (`versionCode = 3`, `versionName = "0.03"`), website, Help Center, `SECURITY.md`, issue templates, `website/update.json`, `app/releases/RELEASE_NOTES_v0.03.md`, and `fastlane/metadata/android/en-US/changelogs/3.txt`.

---

## [0.02] - 2026-12-25 (`versionCode 2`)

Major polish, branding, onboarding, security, and browser-engine upgrade for **Chrome on Steroids**, keeping pure **Kotlin + XML Views** (zero Jetpack Compose) and **Android 6.0+ (`minSdk = 23`)** compatibility.

### Added
- **Turbo Serum Logo & Logo Picker**:
  - Updated launcher adaptive icon foreground, all 5 legacy mipmap densities (`mdpi`–`xxxhdpi`, standard and circular round), in-app home mark, `README.md`, and website assets to the Turbo Serum emblem (white background default plus dark and clean Turbine variants).
  - Added **Settings → Appearance → App logo** picker with 4 built-in presets and custom device image selection powered by the zero-permission Android Photo Picker (`PickVisualMedia`).
- **5-Step Comet-Style First-Time Setup Wizard (`SetupWizardActivity`)**:
  - Cosmic dark swipeable onboarding covering Welcome Slider, AI toggle (*"Do you want AI slop?"* — *"We aren't a big fan, but it's your device, and it's your choice."*), Search Engine picker, Show Bookmarks Under Search Bar toggle, and optional Google Assistant login with animated *"You are all set"* completion screen.
  - Added **Settings → Appearance → Run setup wizard again**.
- **Voice Agent (`VoiceAgentDialog`) & Volume Button Trigger**:
  - Dark animated voice bottom sheet with equalizer bars, `SpeechRecognizer` STT, `TextToSpeech` TTS, and `SteroidsAiRouter` silent JSON action execution (never leaks raw command syntax).
  - Configurable hardware volume button double-tap / long-press trigger with dynamic `RECORD_AUDIO` permission request only when activated.
- **View Source HTML Viewer (`ViewSourceActivity`)**:
  - Added **View Source** in the three-dots overflow menu to fetch and display the active tab's raw HTML DOM in a dedicated viewer screen.
- **Site Info Popup & Per-Origin Permissions (`dialog_site_info.xml`)**:
  - Displays live SSL/TLS certificate status and details, per-origin Camera/Microphone/Location permission toggles, and an **About this site** overlay without leaving the active tab.
- **Authentic Search Engine Branding**:
  - Installed **Plus Jakarta Sans** locally (`res/font/plus_jakarta_sans.ttf`) for the Google wordmark and added authentic full-color vector icons for Bing, DuckDuckGo, Brave, and Yahoo! (preserving full-color rendering in Settings rows).

### Changed & Fixed
- **Home Screen Cleanup**: Removed fake Discover/news feed cards and deleted `item_discover_card.xml` and the Customize NTP Discover toggle.
- **Overflow Menu & Toolbar Fixes**: Fixed three-dots overflow menu right-edge alignment (`showAtLocation`) and hid the duplicate plus/New Tab button in the top bar whenever the bottom toolbar is enabled or AI is off.
- **Google Lens Intent**: Tapping Lens launches the real Google Lens app (`com.google.ar.lens` / Google Search fallback) with a graceful fallback if not installed.
- **Upgraded Ad & Tracker Blocker (`AdBlocker.kt`)**: Expanded filter lists, MIME-matched empty responses with CORS/no-store headers, cosmetic CSS ad/cookie hiding, and live blocked tracker counter shown in Settings.
- **Upgraded Downloads & Chrome-Style `DownloadsActivity`**: Added cookies, `Referer`, MIME detection, `data:`/`blob:` support, and `ACTION_DOWNLOAD_COMPLETE` receiver (`RECEIVER_NOT_EXPORTED`). Redesigned `DownloadsActivity` with `StatFs` storage summary, **All / Videos / Audio / Images / Pages / Other** filter chips, category icons, and MIME-typed `FileProvider` opening.
- **On-Demand WebView Permissions**: Implemented per-origin `onPermissionRequest` and `onGeolocationPermissionsShowPrompt` flows requesting dangerous permissions only when needed by the webpage.
- **Legacy Reference Cleanup**: Cleaned remaining non-URL legacy prose references across source comments, docs, and website stylesheets.
- **Version Sync**: Bumped `app/build.gradle.kts` (`versionCode = 2`, `versionName = "0.02"`), website, Help Center, `SECURITY.md`, issue templates, `app/releases/RELEASE_NOTES_v0.02.md`, and `fastlane/metadata/android/en-US/changelogs/2.txt`.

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
  - Fetches `https://frosty-sys.github.io/CHROMEonSTEROIDS/update.json` first and falls back cleanly to the GitHub Releases REST API (`releases/latest`).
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
- Removed legacy predecessor TV application code, plugin module, Web Companion assets, old release notes (`v3.8`–`v4.2.4`), old wallpaper gallery assets (`website/wallpapers/`), plugin update feed (`website/update/plugin.txt`), legacy screenshots, and deprecated workflows (`fdroid-repo.yml`, `build4.yml`, `BUILD_TEST.yml`, `screenshots.yml`).
- Removed Jetpack Compose dependencies and unused Gradle plugins from the app build.

### Fixed
- Resolved GitHub Actions `build.yml` APK lookup error (`find: 'app/build/outputs/apk/release': No such file or directory`) caused by flavor-scoped Gradle output paths (`app/build/outputs/apk/github/release/`) and an overwritten legacy workflow file.
- Ensured `generate_update_feed.py` and `ChromeUpdater.kt` ignore F-Droid assets and prefer `ChromeOnSteroids-v<ver>-github.apk`.

---

## Versioning Notes

- **Initial Release**: `v0.01` (`versionCode 1`).
- Future releases should update `app/build.gradle.kts` via `.github/scripts/bump_version.py`, add `app/releases/RELEASE_NOTES_vX.Y.md`, add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, and record user-facing entries here.
