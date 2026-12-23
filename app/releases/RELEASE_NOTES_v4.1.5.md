# 🚀✨ RNA. TV — v4.1.5 "Security Hardening & Direct Keystore Encryption" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.1.5 completes a comprehensive security hardening pass across all privileged boundaries: direct Android Keystore AES-256-GCM encryption for API keys and pairing tokens, 6-character rotating pairing codes with on-TV approval and bearer-token Web Companion authentication, strict HTTPS & SHA-256/certificate APK update verification, hardened WebViews, password-safe IME/Accessibility handling, and automated `SHA256SUMS.txt` release checksums.**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.1.5-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.5/RNA-v4.1.5-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.01-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.5/RNA-Plugin-v0.01-github.apk) | Optional pure-Java failsafe HOME launcher |
| 📂 **Source Code Archive** | [`RNA-v4.1.5.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.5/RNA-v4.1.5.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.5/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.5/RNA-v4.1.5-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.5/RNA-Plugin-v0.01-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.1.5/RNA-v4.1.5.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.1.5/SHA256SUMS.txt)**

---

## 🌟 At a Glance

| Area | Headline Improvement | Modes |
| :--- | :--- | :--- |
| 🔐 **Direct Keystore Crypto** | Hardware-backed AES-256-GCM encryption (`RnaKeystoreCrypto`) with transparent migration for API keys and pairing tokens; backups exclude sensitive credentials | TV / Mobile |
| 🤝 **Hardened Pairing & Web Companion** | 6-char rotating alphanumeric PIN, 5-attempt lockout, mandatory on-TV approval, 256-bit bearer tokens, same-origin CSRF checks, RFC1918 LAN filtering, and encrypted UDP controls | TV / Phone / Web |
| 📦 **Verified APK Updates & ADB** | Strict HTTPS update downloads, SHA-256 checksum & signing-cert verification, anti-downgrade check, interactive confirmation for AI ADB commands, and owner-only ADB keys | TV / CI |
| 🌐 **WebView, AI, IME & Accessibility** | Disabled file/mixed-content access, fail-closed SSL errors, strict capability bridge origin checks, password-field masking in IME/Accessibility/screenshots, and tapjacking protection | TV / Browser / AI |

---

## 🎉 What's New in v4.1.5

### 🔐 Keystore Encryption & Storage Hygiene
- **Zero-Dependency `RnaKeystoreCrypto`**: Encrypts sensitive preferences using direct `AndroidKeyStore` AES-256-GCM (StrongBox with TEE fallback, fresh 12-byte IV per write) and migrates legacy plaintext API keys transparently.
- **Backup & File Exposure Hardening**: Disabled cloud backup (`allowBackup="false"`), tightened `backup_rules.xml`, `data_extraction_rules.xml`, and `file_paths.xml`, excluded pairing tokens and ADB keys from backup/export archives, and added Zip Slip and path-traversal guards.
- **Network Security Config**: System CAs only in release builds, strict HTTPS on public/API domains, and preserved local RFC1918 LAN HTTP for Home Assistant, Ollama, router dashboards, and the Phone Web Companion.

### 🤝 Pairing, Web Companion & Network Bridge
- **Stronger Pairing Flow**: Replaced IP-derived 4-digit PINs with 6-character unambiguous alphanumeric codes (`SecureRandom`, 60-second TTL, single-use rotation), 5-attempt / 5-minute lockout, and mandatory on-TV interactive approval (default focus on Deny).
- **Authenticated Web Companion**: Required 256-bit bearer tokens on protected HTTP endpoints and `/ws`, removed wildcard CORS, enforced same-origin checks, added `X-Content-Type-Options: nosniff` and `X-Frame-Options: DENY`, and added a **Revoke All Paired Devices** action in the TV Devices drawer.
- **Encrypted Remote Controls**: Non-loopback UDP gamepad/mouse/touchpad packets use AES-256-GCM framing, and key injection validates keycodes before using `InputManager` (with connected ADB fallback).

### 📦 Verified Updates, ADB & Release Supply Chain
- **APK Integrity Verification (`RnaApkVerifier`)**: Self-updates enforce strict HTTPS, atomic staging, SHA-256 checksum matching against `SHA256SUMS.txt`, signing certificate match, and anti-downgrade protection.
- **Safer ADB Tools**: Removed raw shell fallbacks, added unencrypted Port `5555` warning where Wireless Debugging isn't supported, gated AI-proposed shell commands behind an interactive confirmation dialog, and validated package names.
- **CI Checksums**: Both release workflows now generate, upload, and attach `SHA256SUMS.txt` alongside the APKs and source archive, and delete the decoded signing keystore after signing.

### 🌐 WebView, AI, IME & Accessibility Protection
- **WebView Hardening**: Disabled file/content/universal file access and mixed content across launcher/browser WebViews, canceled invalid SSL certificates in `onReceivedSslError`, removed the browser `@JavascriptInterface` bridge in favor of `evaluateJavascript`, and gated `RnaCapabilityBridge` to verified virtual origins.
- **Privacy & Tapjacking Protection**: `RnaTvInputMethodService` refuses reading/syncing password fields, `RnaHomeInterceptorService` skips password nodes and password-manager/authenticator screenshots, autonomous AI launches block sensitive system/installer packages, and installer/ADB/approval dialogs enable `filterTouchesWhenObscured`.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. Existing API keys migrate automatically to Android Keystore encryption. Existing paired phones will need to pair once with the new 6-character code and on-TV approval.
- **📱 Version Info**: `RNA. TV v4.1.5` (`versionCode 415`) • `RNA Plugin v0.01` (`versionCode 1`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or security concern? Check `SECURITY.md` or open an issue on GitHub.
