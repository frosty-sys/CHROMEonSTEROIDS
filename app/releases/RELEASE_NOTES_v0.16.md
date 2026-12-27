# Chrome on Steroids v0.16

<!-- SUMMARY_START -->
> **Chrome on Steroids v0.16 fixes the default-browser card logo and Settings alignment, polishes All sites & Search sites, preserves Google logins and cookies reliably across app updates, upgrades `.data` Backup & Restore to export/restore real SQLite cookies and WebView localStorage, fixes the live speech box toggle (now OFF by default with a distinct indigo user speech bubble), and makes the AI Voice Agent talk back (TTS) immediately.**
<!-- SUMMARY_END -->

## What's New

### Polished Settings UI: Default Browser Card, All Sites & Backup
- Replaced the launcher mipmap inside the default-browser Settings card with the transparent `logo_chrome_steroids_vector` asset, removing the white square box behind the logo.
- Matched the default-browser card surface, corner radius, and text/button colors to the rest of Settings in both light and dark modes.
- Removed double horizontal margins on the default-browser card, **Search sites**, **All sites** rows, and **Backup & restore** checkboxes card so every screen aligns edge-to-edge cleanly.
- Rebuilt **Search sites** as a matching omnibox-style search pill with a search icon and clear button, and switched **All sites** site badges to clean neutral circles with real SQLite cookie counts.
- Added extra bottom scroll padding in Settings so bottom info cards are never clipped.

### Persistent Logins & Real Site Data Backup/Restore (`.data` v2)
- Enabled `CookieManager.setAcceptCookie(true)` at app startup and added eager `CookieManager.flush()` calls on page load, `onPause`, `onStop`, and immediately before launching APK updates so Google logins and session cookies persist reliably across updates.
- Upgraded **Backup & restore** to format v2 (fully backward-compatible with v1):
  - Exports real structured cookies directly from **WebView SQLite (`Cookies`)**, **GeckoView SQLite (`cookies.sqlite`)**, and `CookieManager` fallback (including root-domain auth cookies like `.google.com`).
  - Preserves full cookie attributes (`Domain`, `Path`, `Secure`, `HttpOnly`, `SameSite`, `Expires`, and `Max-Age`) on restore instead of creating session-only cookies.
  - Restores cookies into both WebView `CookieManager` (flushed to disk) and GeckoView `cookies.sqlite`, and includes WebView `Local Storage/leveldb` files safely with path-traversal protection.

### Voice Agent: Distinct Speech Bubble, Fixed Toggle & Instant TTS
- Added a dedicated **indigo/violet user speech bubble** above the AI response card showing your live spoken words during speech recognition.
- Fixed the **Hide speech box while speaking** toggle so it hides **only** your live speech box (never the AI response card), renamed it clearly in Settings & Search, and migrated it to a new key defaulting to **OFF**.
- **Hide AI text display entirely** remains separate and controls only the AI response card.
- Fixed delayed/dropped TTS replies by pre-warming `TextToSpeech` with speech `AudioAttributes`, adding `Locale.US` fallback, queuing pending replies until TTS finishes initializing, and speaking replies immediately before UI streaming or history writes.

## Downloads
- `ChromeOnSteroids-v0.16-github-arm64-v8a.apk` (recommended for most modern phones)
- `ChromeOnSteroids-v0.16-github-armeabi-v7a.apk` (32-bit ARM devices)
- `ChromeOnSteroids-v0.16-github-x86_64.apk` (64-bit x86 emulators / Chromebooks)
- `ChromeOnSteroids-v0.16-github.apk` (universal GeckoView + WebView)
- `ChromeOnSteroids-v0.16-github-webview.apk` (lightweight WebView-only, `com.frostysys.chromeonsteroids2`)
- `ChromeOnSteroids-v0.16.source-code.zip`
- `SHA256SUMS.txt`

## Metadata
- `versionName`: `0.16`
- `versionCode`: `20`
