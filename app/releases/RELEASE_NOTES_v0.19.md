# Chrome on Steroids v0.19 — Shared KMP Core & 1:1 Mobile-to-PC Parity

<!-- SUMMARY_START -->
- **True Shared KMP Core (`:shared`)**: Moved the real AI router, extension CRX2/CRX3/XPI/ZIP unpacker & store installer, ad/tracker blocker rules, 17-provider DoH DNS catalog, 17 site permissions + 13 content settings, 31 toolbar actions, 5 search engines, and cross-platform `.data` v2 backup format into zero-dependency Kotlin Multiplatform code shared by Android and Windows.
- **Real Ask Steroids AI on Windows (`DesktopAiService` + `DesktopAiPanel`)**: Replaced the desktop placeholder with the real multi-provider router (keyless Kilo Gateway → OVHcloud AI → Pollinations.ai → AI Horde + BYOK Sandbase, Gemini, and Custom OpenAI with live model fetch, usage logs, and routing metrics) inside a 1:1 **Comet frosted glass** side panel (warm amber AI reply card + bluish user speech card) with Windows SAPI TTS.
- **Full Desktop Extension Manager**: Install directly from Chrome Web Store, Firefox Add-ons, Edge Add-ons, and Opera Add-ons URLs/IDs, load local `.crx`/`.xpi`/`.zip` packages or unpacked folders, view MV2/MV3 badges, decoded icons, permissions & DNR rules, enable/disable, pin, and remove.
- **1:1 Mobile-to-PC Settings & Browser Pages**: Expanded Windows Settings to mirror all 24 mobile settings screens (zero profiles, zero accounts, 100% local-first), plus persistent Bookmarks, History, Downloads (real HTTP streaming), Delete browsing data, Triggers (`.str`/`.stra`), View source, and the Chrome Dino game.
- **Cross-Platform `.data` v2 Backup & Restore**: Export and import user-selectable bookmarks, history, shortcuts, per-site settings, and general settings between Android and Windows in the same `.data` v2 format.
<!-- SUMMARY_END -->

## Downloads & Variant Matrix

| Platform | Variant | Files |
| --- | --- | --- |
| Android (API 23+) | GeckoView + WebView (Split ABIs) | `ChromeOnSteroids-v0.19-github-arm64-v8a.apk`, `armeabi-v7a`, `x86_64` |
| Android (API 23+) | GeckoView + WebView (Universal) | `ChromeOnSteroids-v0.19-github.apk` |
| Android (API 23+) | WebView-only | `ChromeOnSteroids-v0.19-github-webview.apk` |
| Windows Desktop | JCEF + WebView2 (Switchable) | `ChromeOnSteroids-v0.19-windows-jcef-webview2-setup.exe` / `-portable.zip` |
| Windows Desktop | WebView2-only (Lightweight) | `ChromeOnSteroids-v0.19-windows-webview2-setup.exe` / `-portable.zip` |
| Source & Verification | All platforms | `ChromeOnSteroids-v0.19.source-code.zip`, `SHA256SUMS.txt` |

## What's New in v0.19 (versionCode 23)

### Shared Kotlin Multiplatform Core (`:shared`)
- **Zero-Dependency JSON & Models (`MiniJson.kt`, `SharedModels.kt`)**: RFC-8259 JSON parser/serializer and unified data models for tabs, groups, bookmarks, history, closed tabs, downloads, shortcuts, AI sessions, extensions, and `.str`/`.stra` triggers.
- **Shared Catalogs (`SharedCatalogs.kt`)**: Exact 1:1 ports of `NetworkPolicyShared`, `DnsCatalogShared` (17 DoH providers), `AdBlockRulesShared` (domain/path/subdomain rules, cosmetic CSS/JS, YouTube dot helper, HTML preview sanitizer), `SitePermissionCatalogShared` (17 permissions + 13 content settings), and `ToolbarActionCatalogShared` (31 actions).
- **Shared AI Router (`SharedAiRouter.kt`)**: Live `/models` catalog warmup, EWMA/latency/cooldown scoring, usage logs, single-model override, keyless Kilo/OVHcloud/Pollinations/AI Horde routing, and BYOK Sandbase, Google Gemini, and Custom OpenAI endpoints.
- **Shared Extension Installer (`SharedExtensionInstaller.kt`)**: Chrome, Firefox AMO v5, Edge, and Opera store URL detectors and builders, binary CRX2/CRX3/XPI/ZIP unpacker with canonical Zip-Slip protection and size/entry caps, and MV2/MV3 `manifest.json` parser with `_locales` i18n.
- **Shared Backup Format (`SharedBackupFormat.kt`)**: Cross-platform `.data` v2 archive format compatible with Android `BackupRestoreManager`.
- **Search Engines & Local Settings (`SearchEngines.kt`, `LocalSettings.kt`)**: Added Yahoo! (all 5 engines matching mobile) and expanded persistent settings to cover every mobile toggle.

### Windows Desktop 1:1 Parity (`:desktopApp`)
- **Comet-Styled Ask Steroids AI Panel (`DesktopAiPanel.kt`, `DesktopAiService.kt`)**: Frosted amber AI reply cards and bluish user speech cards, live provider/model/latency/reliability badges, active tab attachment, session switcher/new/delete, quick prompts, non-blocking Windows SAPI TTS, and full `hideUserSpeechBox` (OFF by default) / `hideTextDisplay` toggle support.
- **Full Extension Manager (`DesktopExtensionsPage.kt`)**: Chrome/Firefox/Edge/Opera store launch chips, direct store URL/ID/package installer, local file picker, Load unpacked folder, icon decoding, MV2/MV3 & source badges, permissions/DNR detail dialog, enable/pin/remove, and store-page context-menu quick install.
- **1:1 Settings & Built-In Pages (`DesktopSettingsScreen.kt`, `DesktopSettingsAiTab.kt`, `DesktopSettingsExtraTabs.kt`, `DesktopBrowserPages.kt`)**: All 24 mobile settings screens mirrored in a local-first Chrome-style sidebar (no profiles, no cloud sync), plus Bookmarks, History, Downloads with real HTTP streaming, Delete browsing data, Triggers (`.str`/`.stra`), View source, and the built-in Chrome Dino game.
- **Persistent Local Data (`DesktopDataStore.kt`)**: Stores bookmarks, history, shortcuts, downloads, tab groups, extensions, AI sessions, routing metrics, triggers, per-site permissions, Force WebView2 overrides, and `.data` v2 backups under `%LOCALAPPDATA%\ChromeOnSteroids\`.
