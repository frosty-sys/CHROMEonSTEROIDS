# 🚀✨ RNA. TV — v4.1.8 "Reliable Updater & Hardened Runtime" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.1.8 fixes in-app RNA TV and RNA Plugin downloads (no more D-pad focus bounce back to Control Panel, live progress bar across all entry points, original-URL `SHA256SUMS.txt` verification, and clear retryable error messages), closes all 8 newly audited security findings (`V417-SEC-01`–`08`) and 7 runtime bugs (`BUG-01`–`07`), publishes checksums in website update feeds, and ships RNA Plugin v0.03 (`versionCode 3`).**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.1.8-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/RNA-v4.1.8-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.03-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/RNA-Plugin-v0.03-github.apk) | Optional pure-Java failsafe HOME launcher (v0.03) |
| 📂 **Source Code Archive** | [`RNA-v4.1.8.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/RNA-v4.1.8.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/RNA-v4.1.8-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/RNA-Plugin-v0.03-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/RNA-v4.1.8.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/SHA256SUMS.txt)**

Verify downloads locally:
```bash
sha256sum -c SHA256SUMS.txt
```

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🔄 **In-App Updater & Plugin** | Fixed download progress dialog, D-pad focus stability, original-URL `SHA256SUMS.txt` lookup & clear Retry UI | TV / Mobile / Plugin |
| 🔐 **Security Hardening** | Fail-closed ADB AI confirmation, shared WebView policy, TCP `ENC2_ENVELOPE` replay protection, `RECEIVER_NOT_EXPORTED` | TV / Mobile / Web |
| 🛡️ **RNA Plugin v0.03** | Fail-closed `SHA256SUMS.txt` for `>= 4.1.5`, multi-cert allowlist support & `RNA-Plugin/0.03` User-Agent | Plugin (`v0.03`) |
| ⚡ **Stability & Performance** | Bounded Web Companion pool + shared WS ticker, clean Screen Recorder teardown, API < 33 node recycling, async `.apply()` | TV / Background |

---

## 🎉 What's New in v4.1.8

### 🔄 Reliable In-App Updates & RNA Plugin Downloads
- **Fixed More Apps D-Pad Focus Bounce**: Clicking Download on **RNA Plugin** no longer disables the focused button mid-download; it stays focusable as `"Downloading... (OK to Cancel)"` and smoothly scrolls to the live progress card.
- **Shared Progress Dialog Everywhere**: Added `RnaPluginDownloadProgressDialog` in RNA TV's dark Material 3 Expressive style for **ADB Plugin Install** and **Plugin Update Reminder** flows with progress bar, percentage/MB transfer, **Install Now**, **Retry**, and **Releases**.
- **Accurate `SHA256SUMS.txt` Verification**: Always derives `SHA256SUMS.txt` from the original `github.com` release URL (never post-redirect CDN hosts) with GitHub Pages mirror fallback and basename normalization.
- **No Silent Failures or Browser Kicks**: Reads HTTP response codes before disconnecting, emits progress safely on `Dispatchers.Main`, returns early after opening unknown-sources Settings on API 26+, and displays real error messages with a **Retry** action instead of bouncing to the browser.
- **Website Checksum Feed**: `generate_update_feed.py` mirrors `SHA256SUMS.txt` to `/SHA256SUMS.txt` and `/update/SHA256SUMS.txt` and publishes `sha256` and `sha256sums_url` in `update.json` and `update/plugin.json`.

### 🔐 Security Hardening (`V417-SEC-01`–`V417-SEC-08`)
- **Fail-Closed ADB AI Confirmation**: Non-read-only commands require interactive approval (mobile confirmation dialog wired via `CompletableDeferred<Boolean>` with `filterTouchesWhenObscured = true`); missing confirmation handlers deny execution.
- **Stricter Read-Only Allowlist**: Rejects `..`, null bytes, `logcat`, `settings `, and narrows `cat /proc/` and `dumpsys` to explicit safe regex allowlists.
- **Shared WebView & Intent Policy**: Centralized `RnaWebSecurityPolicy` applied across all 7 WebViews and `TvWatchNextHelper`, blocking `file://`, `content://`, `data:`, `javascript:`, `vbscript:`, `blob:`, and untrusted `appassets.rnatv.local` navigation while stripping URI grant flags from external intents.
- **TCP Replay Protection**: Added monotonic `seq` and `sessionId` bound into `ENC2_ENVELOPE` AAD on both TV server and phone client, rejecting replayed or stale-session frames.
- **RNA Plugin v0.03 Recovery Hardening**: Supports official release cert allowlist alongside running plugin cert and fails closed when `SHA256SUMS.txt` is missing or mismatched for releases `>= 4.1.5`.
- **Non-Exported Dynamic Receivers**: Switched screen-on, media-mounted, and USB-attached receivers in `RnaHomeInterceptorService` to `Context.RECEIVER_NOT_EXPORTED` on API 33+.
- **CI Hygiene**: Removed obsolete `.old` workflow files and added `.github/dependabot.yml` for weekly `github-actions` updates.

---

## 🛠️ Fixes, Stability & Performance (`BUG-01`–`BUG-07`)

- **Bounded Web Companion Threading (`BUG-01`)**: Replaced unbounded cached thread pool with a bounded `ThreadPoolExecutor` (max 16 threads, queue 32, HTTP `503` on saturation), capped concurrent WebSockets at 8, and replaced per-socket `Thread.sleep(2000L)` threads with a single shared `ScheduledExecutorService`.
- **Fail-Closed Plugin Checksums (`BUG-02`)**: Verified basename normalization and enforced missing-checksum rejection on `>= 4.1.5` in `RnaRecoveryUpdater.java`.
- **Screen Recorder Cleanup (`BUG-03`)**: Released `VirtualDisplay`/`MediaProjection` and cancelled `svcScope` cleanly inside `RnaScreenRecordService.onDestroy()`.
- **Accessibility Node Recycling (`BUG-05`)**: Recycled owned root and child `AccessibilityNodeInfo` instances on API < 33 in `hasVisiblePasswordNode()`.
- **Null-Safety Cleanup (`BUG-06`)**: Removed mutable `!!` assertions in `RnaFileExplorerScreen.kt`, `RnaApkEditorEngine.kt`, and `RnaHomeInterceptorService.kt`.
- **Async Preferences (`BUG-07`)**: Replaced blocking UI-thread `.commit()` calls with `.apply()` in `TvPerformanceMode.kt`, `RnaTriggersAndMacros.kt`, and `TvProfileManager.kt`.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV installation. All profiles, layouts, bookmarks, paired remotes, and settings are preserved.
- **📱 Version Info**: `RNA. TV v4.1.8` (`versionCode 418`) • `RNA Plugin v0.03` (`versionCode 3`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Security**: Report security issues privately via [GitHub Security Advisories](https://github.com/frosty-sys/rnatv/security/advisories).
