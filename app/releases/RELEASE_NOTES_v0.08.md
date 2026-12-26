# Chrome on Steroids v0.08

<!-- SUMMARY_START -->
> **Resumable downloads saved to Downloads/Chrome on Steroids with live MB left & ETA, Chrome-style progress ring, Continue & cross-link auto-resume, plus exported Activity Intents and steroids:// deep links.**
<!-- SUMMARY_END -->

---

## Highlights

- **Resumable Download Engine (`DownloadEngine.kt`):** Downloads now save into **`Downloads/Chrome on Steroids`** with persistent `.part` storage, HTTP `Range` resume, and automatic resume even when retrying the same filename from a different mirror or refreshed link.
- **Chrome-Style Downloads Manager:** Shows circular progress ring around Pause/Continue, live `downloaded/total MB • MB left • secs left`, `Continue` & `New link` action pills, date headers (`Just now`, `Today`, `Yesterday`), item overflow menu (`Share`, `Rename`, `Delete`), and long-press multi-select.
- **Exported Activity Intents & `steroids://` Deep Links:** Launch every screen (Settings, Downloads, History, Bookmarks, Extensions, Triggers, Dino, AI Chat, Voice Agent, Incognito, View Source, Document Viewer, Setup Wizard) easily from shortcuts, Tasker/MacroDroid, or `adb`.

## Added

- **`DownloadEngine` (`com.frostysys.chrome.download.DownloadEngine`):**
  - Default public destination folder: `Downloads/Chrome on Steroids` (MediaStore on Android 10+, public Downloads with runtime `WRITE_EXTERNAL_STORAGE` prompt on Android 6.0–9).
  - Persistent `.part` files flushed safely to storage so progress survives dropped connections, app restarts, and expired links.
  - Automatic cross-link resume: clicking a download link for the same filename — even on a different URL/mirror — automatically continues from the saved byte offset.
  - Live download notifications with progress bar, MB downloaded/left, and ETA.
- **Chrome-Style Downloads UI (`DownloadsActivity`, `DownloadProgressView`, `item_download_row.xml`):**
  - Custom circular progress ring wrapping Pause / Continue icon.
  - Exact Chrome-style subtitles: `151.70 MB/524.29 MB • 372.59 MB left • 19 secs left`.
  - Prominent **`Continue`** and **`New link`** recovery buttons when paused, offline, or when a link expires (`401`/`403`/`404`/`410`).
  - Date headers (`Just now`, `Today - …`, `Yesterday - …`), collapsible search bar, item overflow menu (`Share`, `Rename`, `Delete`), and long-press multi-select (`N selected` with batch Share & Delete).
- **Exported Activity Intents (`AppIntents.kt`, `AndroidManifest.xml`):**
  - Added exported `com.frostysys.chromeonsteroids.action.*` intents and `steroids://` deep links for all 13 app activities.
  - Documented full intent tables, extras, and `adb shell am start` examples in `documentation.md` and the new Help Center guide (`website/help/activity-intents.html`).
- **Help Center Updates:** Added `activity-intents.html` (now **49 Guides**) and refreshed `downloads-manager.html`.

## Changed & Improved

- Routed `MainActivity` browser downloads, `data:` URL saves, `WebAppActivity` video downloads, and `ViewSourceActivity` HTML exports through `DownloadEngine` into `Downloads/Chrome on Steroids`.
- Bumped active version references to **`v0.08` (`versionCode = 8`)** across Gradle, website, Help Center, issue templates, and `SECURITY.md`.

## Fixed

- Fixed downloads failing or restarting from 0% when internet connectivity drops or a temporary download link expires.
- Fixed legacy storage permission prompting on Android 6.0–9 before writing to public `Downloads/Chrome on Steroids`.
- Fixed missing resume feedback when re-tapping the same file from a fresh mirror link.

## Security & Privacy

- Android 10+ uses Scoped Storage (`MediaStore.Downloads`) with zero broad storage permissions required.
- Legacy `WRITE_EXTERNAL_STORAGE` is scoped strictly with `android:maxSdkVersion="28"` and requested at runtime only when downloading on Android 6.0–9.
- Exported Activity Intents open screens safely without permitting silent destructive actions (e.g., data deletion always requires explicit in-app confirmation).

## Assets

- `ChromeOnSteroids-v0.08-github.apk` — Signed universal Android APK (Android 6.0+ / API 23+)
- `ChromeOnSteroids-v0.08.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` — SHA-256 verification checksums

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.07...v0.08
