# 🚀✨ RNA. TV — v4.2.1 "Ultra-Lite XML Parity & Reliability" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.2.1 resolves all 10 Ultra-Lite XML UI bugs and design irregularities (UL-01 through UL-10), including the Web Companion port mismatch, backdrop scrim and Night Warmth z-order, SharedPreferences sync with Compose Mode, Devices drawer QR/PIN pairing, live wallpaper aspect ratio scaling, static slideshow LRU caching, icon shape geometry polish, Browser Private Mode/intent hardening, and full color/dimen token centralization (while keeping RNA Plugin at v0.04).**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.2.1-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.1/RNA-v4.2.1-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.04-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.1/RNA-Plugin-v0.04-github.apk) | Optional pure-Java failsafe HOME launcher (v0.04) |
| 📂 **Source Code Archive** | [`RNA-v4.2.1.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.1/RNA-v4.2.1.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.1/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.1/RNA-v4.2.1-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.1/RNA-Plugin-v0.04-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.2.1/RNA-v4.2.1.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.2.1/SHA256SUMS.txt)**

Verify downloads locally:
```bash
sha256sum -c SHA256SUMS.txt
```

---

## 🌟 At a Glance

| Area | Headline Fix | Modes |
| :--- | :--- | :--- |
| 🔗 **Devices & Remote Drawer** | Correct port `49215`, QR code, 6-char pairing PIN, approvals & Disconnect | Ultra-Lite TV |
| 🖼️ **Backdrop & Live Wallpaper** | Fixed scrim/Night Warmth z-order, center-crop scaling, quality cap & LRU cache | Ultra-Lite TV |
| 🔄 **Compose Prefs Parity** | Unified wallpaper, Night Warmth, widgets, sleep timer, labels & hidden apps keys | Ultra-Lite TV |
| 🎨 **Shape, Browser & Tokens** | Golden Move Mode ring, rounded icon paths, Private Mode & zero hardcoded hex | Ultra-Lite TV |

---

## 🛠️ Fixes in v4.2.1 (`UL-01` – `UL-10`)

- **UL-01 [CRITICAL] — Web Companion Port**: Replaced hardcoded port `8765` in Ultra-Lite Devices drawer with `RnaControllerNetworkBridge.WEB_COMPANION_PORT` (`49215`).
- **UL-02 [HIGH] — Backdrop Z-Order**: Isolated crossfading static wallpaper layers inside `ultra_wp_static_layers` so the vertical scrim and Night Warmth overlays always render above wallpapers.
- **UL-03 [HIGH] — SharedPreferences Sync**: Synced Ultra-Lite wallpaper URI, Float `night_warmth_intensity` (with matching amber + dim overlays), widgets strip, sleep timer, app labels, and hidden packages keys with Compose Mode plus transparent legacy migration.
- **UL-04 [MEDIUM] — Updates Drawer Status**: Avoids reporting `"Up to date"` when update checks fail offline or RNA Plugin is not installed.
- **UL-05 [MEDIUM] — Full Devices Drawer Parity**: Added QR code rendering, 6-character pairing PIN, pending pairing Approve/Reject controls, connected controller Disconnect actions, and Wi-Fi/Bluetooth shortcuts.
- **UL-06 [MEDIUM] — Live Wallpaper Scaling & Resolution**: Applied center-crop matrix scaling for non-16:9 videos and honored `KEY_CONTROL_LIVE_WALLPAPER_RES` buffer sizing.
- **UL-07 [MEDIUM] — Slideshow Memory Management**: Added bounded `LruCache` (2–12 MB), decode job cancellation, and outgoing drawable release for static wallpaper slideshows.
- **UL-08 [MEDIUM] — Shaped Icon Visuals**: Corrected Move Mode ring color to golden amber (`#FFD584`), increased stroke inset to prevent edge clipping, and smoothed polygon/scallop vertices with rounded `quadTo` curves.
- **UL-09 [LOW] — Browser Privacy & External Intents**: Added a Private Mode toggle guarding browsing history recording and safe external intent/fallback handling via `RnaWebSecurityPolicy`.
- **UL-10 [LOW] — Design Token Centralization**: Replaced hardcoded hex color literals across `ultralite/*.kt` with `colors_ultra.xml` tokens and replaced hardcoded font sizes in `ultra_item_shaped_app.xml` with `@dimen/ultra_*` tokens.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV installation. Existing Ultra-Lite preferences are migrated automatically.
- **📱 Version Info**: `RNA. TV v4.2.1` (`versionCode 421`) • `RNA Plugin v0.04` (`versionCode 4`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Open an issue on GitHub with your TV model, Android version, and active mode.
