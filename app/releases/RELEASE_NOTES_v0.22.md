# Chrome on Steroids v0.22

<!-- SUMMARY_START -->
> **Standalone Install as Web App with real manifest icons, true multi-window browser instances, permanent GeckoView black-screen fix, full GeckoView feature parity with automatic extension injection, unified expressive bottom-sheet dialogs matching the updater UI, and hardened GeckoView URL routing & local AI server timeouts.**
<!-- SUMMARY_END -->

---

## Highlights

- **Standalone Install as Web App:** Fetches the site's web manifest and real favicon/icon, shows an editable confirmation dialog before calling Android's Pin Shortcut prompt (without stealing focus), records apps in `WebAppRegistry`, and respects the active engine (GeckoView or WebView).
- **Real Multi-Window Support:** Adds `SecondaryBrowserActivity` with isolated per-window tab stacks scoped by `windowId`, `cos-window://$windowId` data URIs, and adjacent multi-task launching across menus, tab context options, shortcuts, and link long-press actions.
- **Permanent GeckoView Black-Screen Fix:** Keeps a single persistent `GeckoView` inside the tab host using visibility toggling and clean `releaseSession()`/`setActive()` swaps instead of detaching views, with automatic crash/kill recovery (up to 2 reloads in 10 seconds).
- **Full GeckoView Parity & Automatic Extension Injection:** Brings native printing, view source (`get_outer_html`), TLS security details in Site Info, fullscreen video with Back exit, media sniffing, automation record/replay, live feature config sync, automatic `browser_specific_settings.gecko.id` manifest injection, and dynamic content-script fallback registration for incompatible Chrome extensions.
- **Unified Expressive Dialogs:** Migrates every `AlertDialog` across the entire app to `SteroidsExpressiveDialog`, matching the updater bottom-sheet design 1:1 with scrollable bodies, pill inputs, and single-fire cancel/dismiss guards.

## Added

- **`WebAppRegistry` & Installed Web Apps Management:** Persists pinned web apps and adds an **Installed Web Apps** section inside Settings with quick launch and remove actions.
- **`SecondaryBrowserActivity` & Window-Scoped Storage:** Independent `windowId` scoping in `ChromeStore` for `loadTabs`, `saveTabs`, `getActiveTabId`, and `clearWindowTabs`.
- **`SteroidsExpressiveDialog` & `dialog_expressive_sheet.xml`:** Shared expressive bottom-sheet dialog helper supporting confirmations, pill inputs, radio lists, multi-choice checklists, item menus, and adaptive bitmap icons.
- **GeckoView Extension Compatibility Helpers (`ExtensionStore.kt`):** Automatically injects `browser_specific_settings.gecko.id` into extension manifests and registers fallback content scripts when installing Chrome MV2/MV3 extensions under GeckoView.
- **GeckoView Agent Parity (`cos_agent`):** Adds `get_outer_html`, `scan_videos`, `automation_record_start`/`automation_record_stop`, `automation_replay`, and live `ChromePrefs` feature config push.

## Changed & Improved

- **Updater Sheet Scrolling (`dialog_updater_sheet.xml`, `ChromeUpdater.kt`):** Wrapped the body in a `NestedScrollView` with pinned header and action buttons capped at 86% screen height so release notes always scroll smoothly.
- **Complete Dialog Unification:** Replaced all `AlertDialog.Builder` usages across `MainActivity`, `SettingsActivity`, `DownloadsActivity`, `ExtensionsActivity`, `TriggersActivity`, `BookmarksActivity`, `HardenedWebViewFactory`, `WebViewDialogHelper`, and `GeckoEngineImpl` with `SteroidsExpressiveDialog`.
- **Site Info & Print on GeckoView:** Surfaces `ProgressDelegate.onSecurityChange` TLS certificate summary in Site Info and wires native `printPageContent()`.
- **Lifecycle Hygiene:** Properly forwards `onResume()`/`onPause()` to the active browser engine so GeckoView stays responsive after app switching.

## Fixed

- **Install as Web App Pin Prompt Interruption:** Removed the immediate `startActivity(WebAppActivity)` call that dismissed Android's system shortcut pin dialog, replaced the app logo placeholder with the site's real icon bitmap, and attached a broadcast `IntentSender` callback with a Snackbar **Open App** action.
- **GeckoView Black Screen After Tab Switch or Resume:** Eliminated `removeAllViews()` detachment of `GeckoView`, guarded session activation with `isAttachedToWindow`, updated `webExtensionController.setTabActive`, and added auto-recovery when a content process crashes.
- **GeckoView Fullscreen Exit:** Wired `ContentDelegate.onFullScreen` with Back-button exit handling.
- **Duplicate URL Fallback in Video Downloader:** Added safe User-Agent fallback handling when downloading detected media streams.

## Security & Privacy

- **GeckoView `onLoadRequest()` Enforcement:** Routes external URL schemes through `HardenedWebViewFactory.handleExternalScheme()` and returns `DENY`, while enforcing main-frame HTTPS-first upgrades and ad/malware blocklist filtering.
- **Local OpenAI Server Timeout Hardening (`LocalOpenAiServer.kt`):** Runs completions via `runBlocking(Dispatchers.IO)` with `withTimeoutOrNull(60_000L)`, returning HTTP `408 Request Timeout` (`timeout_error` JSON) instead of hanging or returning `502`.
- **Adaptive Shortcut Identity:** Uses SHA-256 `shortcutId` values for pinned Web Apps and explicit `ACTION_VIEW` intents.

## Assets

- `ChromeOnSteroids-v0.22-github.apk` — Signed universal Android APK (Android 6.0+ / API 23+)
- `ChromeOnSteroids-v0.22.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` — SHA-256 verification checksums

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.21...v0.22
