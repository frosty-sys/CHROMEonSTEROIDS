# Chrome on Steroids v0.07

<!-- SUMMARY_START -->
> **Progressive AI copy retry backoff, scroll-safe pull-to-refresh with a Settings toggle, native Chrome Extensions & Web Store support, offline Dino game (`steroids://dino`), and built-in PDF/DOCX viewer & editor.**
<!-- SUMMARY_END -->

---

## Highlights

- **Progressive AI copy retry backoff (`.stra` Bridge):** When copying a reply from a mapped web AI page takes time or the clipboard isn't ready yet, Chrome on Steroids now waits **1s**, then **2s**, **3s**, **4s**, and **5s**, then retries every **5s** until the real copied reply is captured instead of falling back prematurely.
- **Scroll-safe pull-to-refresh + Settings toggle:** Pulling down to reload now only triggers when the page — including inner scrollable containers inside SPAs — cannot scroll up any further. A new **Pull down to reload** toggle under **Settings → Appearance** lets you turn the gesture off completely.
- **Desktop Chrome Extensions & Web Store Support:** Install `.crx`/`.zip` extensions or add directly from the Chrome Web Store via a Zip-Slip-safe CRX2/CRX3 unpacker, Manifest V2/V3 parser, `chrome.*` JS API shim, popup/options dialog, overflow menu item, and optional toolbar slot.
- **Built-in Chrome Dino Game (`steroids://dino`):** Classic pixel-art runner accessible offline or via `steroids://dino` / `chrome://dino` with persistent high score, cacti and pterodactyls, duck/fast-fall, day/night inversion, and 8-bit audio.
- **In-App PDF & DOCX Viewer & Text Editor:** Open `.pdf` and `.docx` files directly from websites or as the system document handler with mobile reading mode and inline text editing.

## Added

- **Settings → Appearance → Pull down to reload:** Enable or disable the pull-to-refresh reload gesture across browser tabs and standalone Web App windows (searchable in Settings search).
- **Inner-container scroll guard (`ScrollGuard`):** Lightweight JS observer wired to `CosScrollBridge` in both `MainActivity` and `WebAppActivity` to track scroll position across `window`, `scrollingElement`, `body`, and nested `overflow-y: auto/scroll/overlay` elements.
- **Desktop Chrome Extensions (`ExtensionsActivity`, `ExtensionStore`, `ExtensionEngine`, `ExtensionPopupDialog`):**
  - Supports CRX2/CRX3/ZIP packages and direct Chrome Web Store installs with an on-page install banner.
  - Injects matching content scripts/styles (`document_start` / `document_idle`) with a `chrome.*` compatibility shim and persistent `chrome.storage`.
  - Accessible from **⋮ Menu → Extensions** and assignable to customizable top toolbar slots.
  - Documented in the online Help Center (`website/help/extensions.html`).
- **Chrome Dino Game (`assets/dino/dino.html`):** Opens on offline errors or at `steroids://dino` / `chrome://dino` with persistent high score (`CosDinoBridge`), speed progression, day/night cycles, and tap/key controls.
- **Document Viewer & Editor (`DocumentViewerActivity`, `PdfTextParser`, `DocxCodec`):** Exported manifest intent filters allow Chrome on Steroids to open local or web PDF and DOCX files with mobile-friendly reflow and text editing.

## Changed & Improved

- **Smarter `.stra` Clipboard Wait (`WebAutomationEngine.kt`):** Replaced single-shot copy + DOM text fallback with a progressive backoff loop (`1s → 2s → 3s → 4s → 5s → 5s…`) and a generous async clipboard window (`550ms` post-click settle, extended deadline up to 3 minutes) so slow-generating AI models finish copying cleanly.
- **Synchronized Version & Docs:** Bumped to **`v0.07` (`versionCode = 7`)** across Gradle, website, Help Center, `update.json`, `SECURITY.md`, issue templates, Fastlane metadata, and `CHANGELOG.md`.

## Fixed

- **Premature AI Response Fallback:** Fixed the `.stra` bridge returning a broken fallback delta when a web AI site took extra time to populate the clipboard after clicking Copy.
- **Accidental Reload While Scrolling Up:** Fixed `SwipeRefreshLayout` intercepting upward scrolls inside SPAs and nested scrollable containers when the page could still scroll further up.

## Security & Privacy

- **Zip-Slip-Safe Extension Unpacking:** `ExtensionStore` validates archive entry paths before extracting `.crx`/`.zip` packages into app-private storage.
- **On-Device Document Handling:** PDF and DOCX viewing/editing happens locally inside `DocumentViewerActivity` without uploading documents to external servers.
- **Updater Verification Unchanged:** `ChromeUpdater` continues verifying HTTPS origin, `ChromeOnSteroids` asset naming, `packageName`, and SHA-256 checksums before installation.

## Assets

- `ChromeOnSteroids-v0.07-github.apk` — Signed universal Android APK (Android 6.0+ / API 23+)
- `ChromeOnSteroids-v0.07.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` — SHA-256 verification checksums

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.06...v0.07
