# 🚀✨ RNA. TV — v4.0.7 "Sandboxed Web/Wasm Runtime & Native D-Pad Engine" Release

> **Introducing RNA. TV's first-class sandboxed Web & WebAssembly app runtime! Load offline `.rna`/`.wasm` mini-apps over a secure virtual HTTPS origin with built-in Spatial D-Pad Navigation, smooth Virtual Cursor, Passthrough gaming mode, curated cloud presets, smarter Accessibility guidance, and unrestricted browser memory controls. ✨**

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.0.7-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.7/RNA-v4.0.7-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.0.7.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.0.7/RNA-v4.0.7.source-code.zip) | Full repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🧩 **Sandboxed `.rna` / Wasm Runtime** | Serves local `.rna` and `.wasm` bundles on `https://appassets.rnatv.local/` with `application/wasm` MIME type and Zip Slip protection | TV |
| 🧭 **Spatial D-Pad & Cursor Engine** | Built-in `D-Pad`, smooth `Cursor`, `Scroll`, and raw `Passthrough` modes with auto-hiding HUD & Quick-Menu | TV |
| 🌐 **Web & Wasm Hub** | Curated presets (**Wasm Demo**, **Xbox Cloud Gaming**, **Discord**, **PairDrop**, **Home Assistant**) + 1-click Web App / `.rna` import | TV |
| 🔐 **Capability Bridge (`window.rna`)** | Origin-checked, permission-gated `storage`, `toast`, `nav`, and `exitApp` APIs isolated per app ID | TV |
| ♿ **Accessibility Focus & Wizard Toast** | Setup Wizard guides to `Device Preferences → Accessibility → RNA. TV`; Home banner focuses **How to Enable** first | Standard / Ultra |
| 🧠 **Disable Browser Memory Limits** | Control Panel toggle bypasses low-memory auto-kill watchdogs and removes the 6-tab browser cap | Standard / Ultra |

---

## 🎉 What's New in v4.0.7

### 🧩 Sandboxed Web & WebAssembly Runtime
A hardened container runtime built for low-RAM Android TV boxes (1GB–2GB RAM) without relying on unstable cross-origin isolation.
- **Unified `RnaAppManifest`**: Validates app ID, entry URL/path, `userAgentMode` (`desktop`/`tv`/`mobile`), `defaultNavMode` (`dpad`/`cursor`/`passthrough`), permissions, and ad-block toggle with safe scheme guards.
- **Virtual HTTPS Asset Origin (`RnaAssetServer`)**: Serves APK assets and extracted `.rna` bundles through `WebViewAssetLoader` at `https://appassets.rnatv.local/` with explicit `application/wasm` MIME headers, single-threaded WebAssembly support, canonical path checks, and bounded Zip Slip-safe extraction on `Dispatchers.IO`.
- **Capability-Gated `window.rna` Bridge**: Provides per-app namespaced `storage`, `toast`, `nav` switching, and `exitApp` methods behind strict origin and manifest permission verification, with explicit `@Keep` and ProGuard rules.

### 🧭 Built-In Spatial D-Pad, Virtual Cursor & Passthrough Input Engine
- **4-Mode Native Key Router**: Seamlessly switches between **D-Pad** (spatial navigation), **Cursor** (smooth hold acceleration, instant release stop, edge auto-scroll, synthetic hover/click events), **Scroll**, and **Passthrough** (raw key forwarding for cloud gaming and emulators).
- **Spatial Navigation v2**: Idempotent zero-dependency JS engine with modal/overlay awareness, weighted directional bounding-box scoring, floating `pointer-events: none` focus ring, clean IME input handling, throttled `MutationObserver` (250ms debounce), and zero idle polling or `requestAnimationFrame` loops.
- **Quick-Menu & Predictable Back Stack**: Press **Menu** (or long-press **Back**) to toggle Navigation Mode, Desktop/TV user agent, Reload, or Exit. Short **Back** cleanly unwinds Quick-Menu → active input focus → WebView history → Launcher.

### 🌐 Web & Wasm Hub & Offline Proof-of-Concept
- **Curated Presets**: Launch **Wasm Demo** (offline 70-byte single-threaded `demo.wasm` mini-app exercising `window.rna`), **Xbox Cloud Gaming** (`passthrough`), **Discord** (`desktop` + `cursor`), **PairDrop** (`desktop` + `dpad`), or **Home Assistant** (editable self-hosted URL).
- **1-Click Custom App & `.rna` Importer**: Pin any `http://`/`https://` web app with Desktop or TV mode, or import a local `.rna` bundle using Android's zero-permission document picker.

---

## 🛠️ Fixes, Stability & Performance

- **WebView Security & Teardown Hardening**: Disabled `allowFileAccess`, `allowContentAccess`, `allowFileAccessFromFileURLs`, and `allowUniversalAccessFromFileURLs` in `WebContainerActivity`; enforced strict teardown (`destroy()` JS hook, `removeJavascriptInterface`, `stopLoading`, `loadUrl("about:blank")`, `clearHistory`, `removeAllViews`, `destroy`).
- **RnaPackageEngine Zip Slip Fix**: Replaced unguarded zip extraction with canonical path verification, extension allow-listing (adding `.wasm`, `.mjs`, `.json`, `.svg`, `.png`, `.webp`, fonts, audio), and size limits, emitting virtual HTTPS bundle URLs.
- **Setup Wizard Accessibility Toast**: Opening Accessibility Settings from the last wizard step now displays a toast instructing users to go to **Device Preferences → Accessibility** and enable **RNA. TV**.
- **Home Accessibility Banner D-Pad Order**: Pressing **Down** from the Home top bar when the Accessibility banner is visible now focuses **How to Enable** first before **Dismiss**, with clean **Up**/**Down** navigation back to the top bar and content shelf.
- **Disable Browser Memory Limits Toggle**: Added across Standard, Ultra, and Control Panel dialogs to bypass `onLowMemory`, `onTrimMemory`, the 5s low-RAM polling watchdog, and lift the 6-tab limit on capable hardware.

---

## 💡 Quick Start Tips

1. **Open Web & Wasm Hub**: Go to **Control Panel → Functions → Web & Wasm Hub** to launch presets, try the offline **Wasm Demo**, or import a `.rna` bundle.
2. **Switch Navigation Modes**: Hold **OK** to cycle modes or press **Menu** (or hold **Back**) to open the Quick-Menu.
3. **Lift Browser RAM Limits**: Open **Control Panel → System & Performance → Disable Browser Memory Limits** to stop automatic tab kills and unlock extra tabs.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `v4.0.7` (`versionCode 407`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
