# Chrome on Steroids v0.14

<!-- SUMMARY_START -->
> **Native Firefox extensions & themes in GeckoView with full permission prompts, native popup sheets, and Add-ons store management; Chrome on Steroids rebranding on addons.mozilla.org ("Add to Steroids"); GeckoView AI agent DOM bridge (click, type, scroll, and page reading); and redesigned Extensions quick sheet store menus with experimental store modals.**
<!-- SUMMARY_END -->

---

## Highlights

- **Native Firefox Extensions & Themes in GeckoView:** `.xpi` extensions and themes now install directly into GeckoView's native `WebExtensionController` with permission confirmation dialogs, automatic enabling, native popup bottom sheets (`ActionDelegate`), tab creation (`TabDelegate`), and full enable/disable/uninstall management inside both the Extensions quick sheet and **ExtensionsActivity**.
- **Rebranded Firefox Add-ons Store (`addons.mozilla.org`):** When browsing AMO in GeckoView mode, a built-in WebExtension automatically swaps the Firefox logo for the **Chrome on Steroids** logo, changes **"Firefox Browser"** above **ADD-ONS** to **"Chrome on Steroids"**, rewrites **"Add to Firefox"** / **"Install Theme"** buttons to **"Add to Steroids"**, and routes clicks straight into native GeckoView installation.
- **AI Agent Now Works in GeckoView Tabs:** Added a built-in GeckoView agent bridge (`cos_agent`) connected over native messaging so **Steroids on Chrome** chat, **Voice Agent**, and **Comet Live Voice** can extract page text and interactive elements, click buttons/links, type into forms, scroll, and navigate back/forward/reload natively inside GeckoView tabs.
- **Redesigned Extensions Quick Sheet & Experimental Store Modals:**
  - In **GeckoView mode**: shows **`Store`** (opens the rebranded native Add-ons store), **`More`** (opens a centered modal listing **Chrome Web Store**, **Edge Add-ons**, and **Opera Add-ons** as **(experimental)**), and **`Manage`**.
  - In **WebView mode**: shows **`View Stores`** (opens a centered modal listing **Firefox Add-ons**, **Chrome Web Store**, **Edge Add-ons**, and **Opera Add-ons** — all clearly marked **(experimental)**) and **`Manage`**.

## Added

- **Built-in GeckoView Bridge Extension (`app/src/gecko/assets/extensions/cos_agent/`):**
  - `manifest.json`, `background.js`, `content_agent.js`, `content_amo.js`, and bundled `cos_logo.png`.
  - Connects via `runtime.connectNative("cosAgent")` for real-time AI agent DOM actions and AMO install status updates.
- **Native GeckoView WebExtension Controller (`GeckoEngineImpl.kt`, `BrowserEngine.kt`):**
  - `PromptDelegate`, `AddonManagerDelegate`, `ActionDelegate`, and `TabDelegate` wired to `GeckoRuntime.webExtensionController`.
  - Full `list`, `enable`, `disable`, `uninstall`, `openExtensionPopup`, and `openExtensionOptions` APIs exposed cleanly across flavors.
- **AMO `.xpi` Resolver (`ExtensionStore.resolveAmoXpiUrl`):**
  - Resolves both extensions and themes via AMO v5 API (with `latest.xpi` fallback) for one-tap native GeckoView installation from either the page button or bottom install bar.

## Changed & Improved

- `MainActivity.openStoreInNewTab` now opens store tabs in GeckoView when GeckoView mode is active (instead of always creating a WebView tab).
- `MainActivity.renderActiveTab` updates `setTabActive` on GeckoView sessions so `browser.tabs.query({active: true})` works accurately for both extensions and the AI agent.
- `MainActivity.executeAgentAction`, `SteroidsSheetDialog`, `VoiceAgentDialog`, and `CometVoiceController` now route page text/element extraction and actions to GeckoView whenever a GeckoView tab is active.
- `ExtensionsActivity` switches seamlessly between managing native GeckoView add-ons & themes and WebView compatibility extensions depending on the active engine.

## Assets

- `ChromeOnSteroids-v0.14-github.apk` — Signed GeckoView + WebView APK (Android 8.0+ GeckoView 150, Android 6–7 WebView fallback)
- `ChromeOnSteroids-v0.14-github-webview.apk` — Signed lightweight WebView-only APK (no GeckoView, Android 6.0+)
- `ChromeOnSteroids-v0.14.source-code.zip` — Source archive matching the release tag
- `SHA256SUMS.txt` — SHA-256 verification checksums for both APKs and source archive

## Verification

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

**Full Changelog**: https://github.com/frosty-sys/CHROMEonSTEROIDS/compare/v0.13...v0.14
