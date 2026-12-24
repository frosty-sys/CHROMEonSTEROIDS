# 🚀✨ RNA. TV — v4.2.4 "Updater Fixes, Cross-App Remote, Clean HDMI Selector & Ultra Lite 1:1 Parity" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.2.4 fixes mirror SHA-256 verification and RNA Plugin install bounce-back, adds SHA-256 & signing certificate override warnings, adds Plugin reminder backoff and notification toggles, fixes Tools screen recording stop/transfer, makes remote control work reliably across all apps, cleans up the HDMI input selector, moves Auto-load Wallpapers to the Wallpapers tab, upgrades Ultra Lite Mode's pure-XML Control Panel and About screen to 1:1 visual parity (zero Compose), and adds 5 new Help Center guides (while keeping RNA Plugin at v0.04).**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.2.4-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-v4.2.4-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.04-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-Plugin-v0.04-github.apk) | Optional pure-Java failsafe HOME launcher (v0.04) |
| 📂 **Source Code Archive** | [`RNA-v4.2.4.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-v4.2.4.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-v4.2.4-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-Plugin-v0.04-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-v4.2.4.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/SHA256SUMS.txt)**

---

## 🌟 What's New in v4.2.4

- **Updater & SHA-256 Integrity**: Fixes fallback mirror filename lookup (`rna.apk` / `plugin.apk`) against `SHA256SUMS.txt`; adds a **Disable SHA-256 check** toggle under **More Apps** with warning confirmation (`Turn Off Anyway` / `Cancel`); adds **Install Anyway / Cancel** warning on missing or mismatched signing certificates.
- **RNA Plugin Install & Reminders**: Fixes install intent bounce-back into RNA File Explorer when installing RNA Plugin from More Apps; adds exponential `Later` snooze backoff (1 → 2 → 4 → 8 days) plus **Update notifications** and **Companion app notifications** toggles.
- **Tools Screen Recording Stop & Transfer**: Passes authenticated bridge bearer token & device ID and extends stop/finalize timeout so TV screen recordings stop properly and transfer MP4s to the phone.
- **Cross-App Remote Control**: Improves D-Pad, OK, Back, Home, Volume, and text dispatch with ADB shell input, active IME checks, and Accessibility fallback so remote controls work inside all apps.
- **Clean HDMI Input Selector & Wallpaper Toggle**: Hides raw Android TV input IDs by default, adds a **Hide** button inside the HDMI **Edit** dialog, adds **Show Raw HDMI IDs** and **Restore Hidden HDMI** in Control Panel, and moves **Auto-load Wallpapers** to the **Wallpapers & Ambient** tab.
- **Ultra Lite XML 1:1 Parity (Zero Compose)**: Pure solid backdrop defaults to OFF; softens app tile, dock, and icon ring borders; rebuilds the Control Panel (icon-badged tabs, 2-col icon toggles with pill switches, 4-col 19-shape studio, 3-col Functions grid) and full-screen About screen strictly in Kotlin + Android Views.
- **Documentation**: Adds 5 new Help Center guides (37 total) and updates `documentation.md` and `ultra-lite-mode.html`.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Direct Upgrade**: Install over your existing RNA. TV installation. All profiles, layouts, bookmarks, paired remotes, and settings are preserved.
- **📱 Version Info**: `RNA. TV v4.2.4` (`versionCode 424`) • `RNA Plugin v0.04` (`versionCode 4`) • Android 6.0+ (API 23+).
- **💬 Feedback & Security**: Report issues privately via [GitHub Security Advisories](https://github.com/frosty-sys/rnatv/security/advisories).
