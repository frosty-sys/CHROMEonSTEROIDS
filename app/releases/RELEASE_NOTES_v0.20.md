# Chrome on Steroids v0.20

<!-- SUMMARY_START -->
> **Replaced the Windows KMP desktop target with a standalone repackaged LibreWolf x86_64 browser featuring the bundled Ask Steroids WebExtension sidebar, zero-API-key offline voice pack, and dedicated Windows CI builds.**
<!-- SUMMARY_END -->

---

## Highlights

- **Standalone Windows Browser (Repackaged LibreWolf):** Replaced the retired Windows KMP (`desktopApp/` and `shared/`) target with a dedicated `desktop-windows/` pipeline that deeply rebrands the official LibreWolf Windows x86_64 Portable build into **Chrome on Steroids** (`ChromeOnSteroids-Setup.exe` and `ChromeOnSteroids-Portable.zip`).
- **Bundled Ask Steroids Sidebar Extension (`chrome-on-steroids-agent@frostysys`):** MV2 WebExtension with native sidebar (`Alt+S`), dark Android-matched Comet stacked cards (bluish user prompt + warm amber AI reply), active tab context capture, custom triggers, and Web-to-API drivers for ChatGPT, Gemini, Claude, and Perplexity.
- **Out-of-the-Box Offline Voice (Zero API Keys):** Local Whisper WASM speech-to-text, energy-based VAD auto-stop, Windows `speechSynthesis`, and optional local Kokoro neural TTS (`q8`) with real-time sentence streaming and zero bundled API keys.

## Added

- **`desktop-windows/` Repackaging Pipeline:** Added `build_ico.py` (multi-resolution `.ico` from the real Chrome on Steroids logo), `rebrand_and_pack.py` (strict `ZIP_STORED` `omni.ja` & `browser/omni.ja` patching, branding replacement, PE metadata patching via `rcedit`, native C# root launcher), `librewolf.overrides.cfg`, `policies.json` (retaining uBlock Origin and force-installing the Agent XPI via runtime `file:///` URI), and native disguise stylesheets (`userChrome.css` / `userContent.css`).
- **Ask Steroids WebExtension (`desktop-windows/extension/`):** Added `manifest.json`, `build-extension.mjs` (local esbuild worker bundling + ONNX Runtime WASM copy + secret scanner), `background.js`, `content/site-driver.js`, `drivers/selectors.js`, `voice/` workers and engine, and the sidebar UI (`sidebar.html`, `sidebar.css`, `sidebar.js`).
- **Inno Setup Installer & Dedicated CI Workflow:** Added `desktop-windows/installer/ChromeOnSteroids.iss` and `.github/workflows/build-windows.yml` to produce `ChromeOnSteroids-Setup.exe`, `ChromeOnSteroids-Portable.zip`, and `SHA256SUMS-windows.txt` on tag push or manual dispatch.

## Changed & Improved

- **Retired Obsolete Windows KMP Target:** Removed `desktopApp/`, `shared/`, KMP includes from `settings.gradle.kts`, and the old KMP Windows job from `.github/workflows/build.yml` without modifying the Android app or Android CI workflow.
- **Comet Live Voice Controls (Android):** Tapping the voice pill or yellow/teal square activates voice listening; long-press reveals the typing bar without auto-opening the keyboard, and the keyboard opens only when tapping the text input.

## Fixed

- **Windows Extension Force-Install Portability:** Native `Launcher.cs` and Inno Setup `[Code]` dynamically materialize `app/distribution/policies.json` from `policies.template.json` with the exact runtime `file:///` URI so `force_installed` + `locked: true` works in both Setup and moved Portable installs.
- **Mixed-Content Hardening (Android):** Tightened `WebAutomationEngine.kt` to `WebSettings.MIXED_CONTENT_NEVER_ALLOW`.

## Security & Privacy

- **Zero Hardcoded API Keys:** Automated secret scanning in both `build-extension.mjs` and `rebrand_and_pack.py` blocks packaging if any key pattern (`gsk_*`, `sk-*`, `AIza*`) is ever detected. All optional BYOK fields remain blank by default.
- **Strict Archive Integrity:** `rebrand_and_pack.py` repacks `omni.ja` and `browser/omni.ja` strictly with `ZIP_STORED` and verifies every entry post-write.

## Assets

- `ChromeOnSteroids-v0.20-github.apk` — Signed universal Android APK (Android 6.0+ / API 23+)
- `ChromeOnSteroids-v0.20-github-arm64-v8a.apk` — Android arm64-v8a split APK
- `ChromeOnSteroids-v0.20-github-armeabi-v7a.apk` — Android armeabi-v7a split APK
- `ChromeOnSteroids-v0.20-github-x86_64.apk` — Android x86_64 split APK
- `ChromeOnSteroids-v0.20-github-webview.apk` — Android WebView-only APK
- `ChromeOnSteroids-Setup.exe` — Windows x64 Inno Setup installer (LibreWolf repack)
- `ChromeOnSteroids-Portable.zip` — Windows x64 Portable archive (LibreWolf repack)
- `ChromeOnSteroids-v0.20.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` / `SHA256SUMS-windows.txt` — SHA-256 verification checksums

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
sha256sum -c SHA256SUMS-windows.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.19...v0.20
