# 🚀✨ RNA. TV — v4.2.0 "Ultra-Lite XML Parity & CI Modernization" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.2.0 rebuilds Ultra-Lite Mode into a pure Kotlin + Android XML launcher with zero Jetpack Compose, exact Material 3 Expressive visual parity, all 19 app icon shapes, spring focus animations, live backdrop crossfades, a two-pane Control Panel, side drawers, and updated GitHub Actions workflows across the repository (while keeping RNA Plugin at v0.04).**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.2.0-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.0/RNA-v4.2.0-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.04-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.0/RNA-Plugin-v0.04-github.apk) | Optional pure-Java failsafe HOME launcher (v0.04) |
| 📂 **Source Code Archive** | [`RNA-v4.2.0.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.0/RNA-v4.2.0.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.0/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.0/RNA-v4.2.0-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.0/RNA-Plugin-v0.04-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.2.0/RNA-v4.2.0.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.2.0/SHA256SUMS.txt)**

Verify downloads locally:
```bash
sha256sum -c SHA256SUMS.txt
```

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| ⚡ **Ultra-Lite XML Engine** | Zero Jetpack Compose with exact Tonal Spot Dark visual parity | Ultra-Lite TV |
| 🔷 **All 19 Icon Shapes** | Full `Canvas` path masking + 16:9 banners + Live Move Mode | Ultra-Lite TV |
| 🎛️ **Two-Pane Control Panel** | 5 colored tabs, live shape preview, 53-font picker & 22 functions | Ultra-Lite TV |
| ⚙️ **GitHub Actions CI** | Upgraded to `checkout@v7`, `upload-artifact@v7`, `setup-java@v6` & more | CI / Releases |

---

## 🎉 What's New in v4.2.0

### ⚡ Ultra-Lite TV Launcher (100% Pure Kotlin + Android XML)
- **Zero Jetpack Compose**: Rebuilt `UltraLiteLauncherActivity` and modular controllers under `ui/tv/ultralite/` using pure Android Views, XML layouts, and vector drawables with zero `androidx.compose.*` imports or `ComposeView`.
- **Frosted-Glass Top Bar**: Profile pill, dual-capsule navigation (Search, RNA AI, Home, Apps, Browser) and tools (Devices, Control Center, HDMI Inputs, Wallpapers, Settings), Sleep Timer pill, and Clock/Updates trigger with safe D-pad down routing.
- **Backdrop & Motion Engine**: Solid `#0C0E14`, dual-`ImageView` static/slideshow crossfades with Low-RAM `RGB_565` decoding, live MP4 video wallpaper playback via `TextureView`, exact 5-stop vertical gradient scrim, Night Warmth amber filter, and zero-dependency `Choreographer` spring physics.
- **19 App Icon Shapes & Live Move Mode**: Custom `UltraShapedAppIconView` renders all 19 `TvAppIconShape` masks plus 16:9 wide banners for `RECTANGLE`, spring focus rings, pulsing move badges, and live D-pad reordering.
- **Home, Apps & Lazy Browser Tabs**: Bottom-anchored Home tab (Continue Watching, Widgets strip, YouTube search bar with animated IME lift, Recent Apps, Smart Picks, 1-row/2-row Favorites Dock), dynamic-span Apps grid with filters and built-in RNA tool entries, and lazy `WebView` Browser using `RnaWebSecurityPolicy.configureWebView`.
- **Full Dialog & Drawer Suite**: Two-pane Control Panel (5 colored tabs, 22 function cards, live font picker, Night Warmth filter), long-press Context Menu with `ignoredFirstOk` key-up guard, App Details, Customize App, Add Apps to Home, left Devices drawer, right Updates drawer, Wallpaper Gallery, HDMI Inputs, Search, Sleep Timer, Ambient Screensaver, and About dialog.

### ⚙️ GitHub Actions Modernization
- Upgraded workflows across `.github/workflows/` to latest stable major versions: `actions/checkout@v7`, `actions/setup-java@v6`, `actions/setup-python@v7`, `gradle/actions/setup-gradle@v6`, `actions/upload-artifact@v7`, `softprops/action-gh-release@v3`, `actions/configure-pages@v6`, `actions/upload-pages-artifact@v5`, and `actions/deploy-pages@v5`.
- Preserved all build flavors (`github`, `fdroid`, `plugin`), keystore signing steps, artifact names, and release asset paths.

---

## 🛠️ Fixes, Stability & Performance

- **Zero-Dependency Spring Physics**: Implemented damped-harmonic spring animations directly on `Choreographer` with no new Gradle dependencies added.
- **Consistent RNA Plugin Launching**: Ultra-Lite launches reuse `RnaUpdateManager.applyPluginLaunchExtrasIfNeeded` so manual opens of RNA Plugin v0.04 stay inside the plugin UI.
- **Legacy Path Audit**: Confirmed zero remaining stale `com/frosty-sys/` source directory paths in active code, scripts, or workflows.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV installation. All profiles, layouts, bookmarks, paired remotes, fonts, and settings are preserved.
- **📱 Version Info**: `RNA. TV v4.2.0` (`versionCode 420`) • `RNA Plugin v0.04` (`versionCode 4`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Open an issue on GitHub with your TV model, Android version, and active mode.
