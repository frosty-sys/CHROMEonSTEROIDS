# 🚀✨ RNA. TV — v4.2.3 "6-Character Pairing PIN, Unified TV Bridge, Direct ADB Pairing & Safe Release Notes CI" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.2.3 updates Mobile pairing to the 6-character alphanumeric code (2 rows of 3), unifies Tools TV Bridge with the Remote connection (removing Auto mode and staying in Tools after connecting), adds an Advanced Direct ADB menu supporting both Android 11+/13+ wireless pairing (`adb pair` + `adb connect`) and legacy port 5555, and fixes CI release workflows so auto-generated changelogs only append safely to the bottom (while keeping RNA Plugin at v0.04).**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.2.3-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.3/RNA-v4.2.3-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.04-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.3/RNA-Plugin-v0.04-github.apk) | Optional pure-Java failsafe HOME launcher (v0.04) |
| 📂 **Source Code Archive** | [`RNA-v4.2.3.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.3/RNA-v4.2.3.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.3/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.3/RNA-v4.2.3-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.3/RNA-Plugin-v0.04-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.2.3/RNA-v4.2.3.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.2.3/SHA256SUMS.txt)**

Verify downloads locally:
```bash
sha256sum -c SHA256SUMS.txt
```

---

## 🌟 At a Glance

| Area | Headline Fix | Modes |
| :--- | :--- | :--- |
| 🔑 **6-Char Pairing PIN** | Supports uppercase alphanumeric 6-character TV codes in a 2×3 layout | Mobile Remote & Tools |
| 🔗 **Unified TV Bridge** | Connecting Remote connects TV Bridge automatically; removes Auto mode; Tools stays in Tools | Mobile Tools |
| 🛠️ **Advanced Direct ADB** | Dropdown adds Direct ADB with two-step Android 11+/13+ SPAKE2 pairing and legacy 5555 connect | Mobile Tools |
| 📝 **Safe Changelog CI** | Snapshots release state and appends auto-generated changelogs with prefix & draft checks | GitHub Actions |

---

## 🛠️ Changes in v4.2.3

- **Updated Mobile pairing PIN**: Replaced the legacy 4-digit numeric PIN input with a shared 6-character uppercase alphanumeric input arranged in 2 rows of 3 boxes (`RnaSixCharPinBoxes`), matching the TV pairing code generator. Updated stale 4-digit error messages in `RnaControllerNetworkBridge`.
- **Unified Tools TV Bridge**: When Remote is connected, TV Bridge automatically reflects connected status and uses TV ADB features whenever enabled on TV. Removed `Auto` mode completely so `TV Bridge` is the single default mode.
- **Stay-in-Tools pairing**: Clicking **Connect** on TV Bridge inside Tools opens the same 2×3 6-character PIN modal (`RnaTvBridgePairingDialog`) and keeps the user inside Tools upon connecting instead of opening Remote.
- **Advanced dropdown with Direct ADB**: Added an **Advanced** dropdown inside `ADB & Setup` with **Direct ADB (not recommended)**, supporting both **Android 11+ / TV 13+** (two-step: IP + Pairing Port + 6-digit Pairing Code via pure-Kotlin TLSv1.3/SPAKE2-Ed25519 `adb pair`, followed by Connection Port `adb connect`) and **Older Android** (legacy IP + port `5555`).
- **Fixed GitHub Release notes overwrite**: Updated `build.yml`, `build4.yml`, and `BUILD_TEST.yml` with `.github/scripts/append_release_changelog.py` to snapshot existing release notes and `draft` state, disable `generate_release_notes` replacement in `softprops/action-gh-release`, and append auto-generated changelogs strictly at the bottom with idempotency, prefix, marker, and draft verification checks.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV installation.
- **📱 Version Info**: `RNA. TV v4.2.3` (`versionCode 423`) • `RNA Plugin v0.04` (`versionCode 4`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Open an issue on GitHub with your TV model, Android version, and active mode.
