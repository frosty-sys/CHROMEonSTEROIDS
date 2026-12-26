# Chrome on Steroids v0.10

<!-- SUMMARY_START -->
> **Comet-style Live Voice Agent & chat refresh, persistent WebExtension background host with byte-0 API injection, MV3 DNR blocking, YouTube AdBlock/SponsorBlock boosters, fixed Opera/store tabs, popup scroll lock, edge-to-edge Extensions UI, and 7 new Help Center guides.**
<!-- SUMMARY_END -->

---

## Highlights

- **Comet-Style Live Voice Agent & Chat UI:** Bottom toolbar icons glide outward while a dot-matrix waveform pill blooms beneath a floating translucent glass card with warm-amber ↔ deep-teal ambient glow, word-by-word streaming transcript, tap-to-type inline input, and a Live-to-Send morph button.
- **Upgraded WebExtension Engine:** Persistent headless MV2/MV3 background host (`ExtensionBackgroundHost`), byte-0 HTML `chrome.*`/`browser.*` API injection (fixing blank popups and stuck splashes), MV3 `declarativeNetRequest` rule engine, CORS-bypassing native OkHttp fetch bridge, Firefox vs. Chrome identity spoofing, and YouTube AdBlock + SponsorBlock boosters.
- **Fixed Extension Stores & Manager UI:** Fresh desktop-mode store tab launching (`EXTRA_OPEN_STORE_URL`) stops fallback to the previous site, Opera Add-ons downloads now work cleanly, edge-to-edge system bar insets stop header overlap, and the Delete button stays pinned right so it's never pushed off-screen.

## Added

- **`CometVoiceController.kt` & `CometWaveBarView.kt`:** Inline 60fps dot-matrix equalizer bar, frosted glass response card above the toolbar, animated warm-to-teal glow, streaming replies, mute/mic/keyboard/stop controls, and tap-to-type mode.
- **Comet Chat Sheet Refresh:** Added site context header card, side-by-side **Summarise** and **Translate** quick tiles, inline prompt voice dictation (`Listening…` pill directly into the input box), and dual-mode white circular **Live ↔ Send** button.
- **`ExtensionBackgroundHost.kt`:** Persistent headless WebView host for MV2 `background.page`/`scripts` and MV3 `service_worker`, central message router connecting background ↔ popup ↔ content scripts, and native OkHttp CORS-bypassing fetch bridge.
- **`ExtensionRuleEngine.kt`:** Lightweight MV3 `declarativeNetRequest` static JSON ruleset evaluator hooked into `shouldInterceptRequest()`.
- **YouTube Boosters:** Automatic YouTube ad-hiding/skipping when an ad blocker is enabled and live SponsorBlock segment skipping via `sponsor.ajay.app`.
- **7 New Help Center Guides (56 Total):**
  - `comet-live-voice-agent.html`
  - `comet-chat-and-dictation.html`
  - `extension-runtime-and-background.html`
  - `youtube-adblock-and-sponsorblock.html`
  - `opera-edge-firefox-extensions.html`
  - `extension-popups-and-scrolling.html`
  - `troubleshooting-extensions.html`

## Changed & Improved

- Extensions overflow sheet now shows scrollable **Chrome**, **Firefox**, **Edge**, **Opera**, and **Manage** store chips opening fresh desktop-mode tabs.
- Extension popups now lock `BottomSheetBehavior.isDraggable` while touching inside the WebView, lock `textZoom = 100`, and include **Fit / 1:1**, **Reload**, and **Close** controls.
- Extension cards in `ExtensionsActivity` use a horizontally scrollable left action strip (`Open` / `Options` / `Details`) with right-pinned `Refresh` and red `Delete` buttons.

## Fixed

- Fixed MV2 `background.scripts` manifest parsing bug (`json.optJSONArray("scripts")` → `bg.optJSONArray("scripts")`).
- Fixed blank popups and stuck splash screens (uBlock Origin, AdGuard, SponsorBlock, Search by Image) via byte-0 HTML API injection before extension scripts execute.
- Fixed Opera Add-ons downloads using `OPR/116` headers, `Referer`, and detail-page scraping fallback.
- Fixed dragging downward inside extension popups closing the sheet instead of scrolling up.
- Fixed `ExtensionsActivity` header going underneath the status bar and off-screen Delete buttons.
- Fixed Chrome/Firefox store buttons bouncing back to the previous webpage.

## Security & Privacy

- Incognito tabs never save Live Voice Agent transcripts to AI history.
- Extension DNR blocking and background fetches operate strictly inside the sandboxed local app runtime with no telemetry.

## Assets

- `ChromeOnSteroids-v0.10-github.apk` — Signed universal Android APK (Android 6.0+ / API 23+)
- `ChromeOnSteroids-v0.10.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` — SHA-256 verification checksums

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.09...v0.10
