# 🚀✨ RNA. TV — v4.1.7 "Hardened Core & Plugin v0.02" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.1.7 remediates all 14 security findings (`RNA-01`–`RNA-14`) with ECDH+PIN pairing, `ENC2:` replay-protected LAN encryption, hardened WebView sandbox isolation, WebSocket first-frame auth, default-deny AI ADB confirmation, encrypted SMB/WebDAV passwords, and expanded screen-capture protection—while shipping RNA Plugin v0.02 (`versionCode 2`) with strict HTTPS/certificate-pinned self-recovery, least-privilege CI workflows, and OkHttp 4.12.0.**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.1.7-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.7/RNA-v4.1.7-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.02-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.7/RNA-Plugin-v0.02-github.apk) | Optional pure-Java failsafe HOME launcher (v0.02) |
| 📂 **Source Code Archive** | [`RNA-v4.1.7.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.7/RNA-v4.1.7.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.7/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.7/RNA-v4.1.7-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.7/RNA-Plugin-v0.02-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.1.7/RNA-v4.1.7.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.1.7/SHA256SUMS.txt)**

Verify downloads locally:
```bash
sha256sum -c SHA256SUMS.txt
```

---

## 🌟 At a Glance

| Area | Headline Improvement | Modes |
| :--- | :--- | :--- |
| 🔐 **LAN Pairing & Crypto** | P-256 ECDH+PIN key agreement, `ENC2:` AAD frames & 64-packet UDP replay window | TV / Mobile / Web |
| 🧱 **WebView Sandbox** | Per-bundle isolation, `WebMessageListener` bridge & nonce-guarded container | Standard / Ultra / Web Apps |
| 🌐 **Web Companion** | Strict Host/Origin checks, WebSocket first-frame auth & per-IP persisted lockout | Web / TV |
| 🤖 **ADB AI Agent** | Read-only allowlist, interactive confirmation gate & prompt-injection delimiters | TV / Mobile / Web |
| 🛡️ **RNA Plugin v0.02** | Strict HTTPS host allowlist, redirect validation & signing-cert APK pinning | Plugin (Pure Java) |
| ⚙️ **Supply Chain & CI** | Least-privilege GitHub Actions `permissions:` & OkHttp `4.12.0` | Repository |

---

## 🎉 What's New in v4.1.7

### 🔐 Complete Security Remediation (`RNA-01` – `RNA-14`)
All 14 confirmed security issues have been remediated while keeping the exact Material 3 Expressive TV UI, Ultra Lite Mode, and existing workflows intact:
- **`RNA-01` Loopback Auth Bypass Removed**: Replaced unauthenticated loopback `"rna_phone_local"` exemptions on TCP/UDP control ports with a RAM-only ephemeral process token checked in constant time.
- **`RNA-02` Strict `.rna` Bundle Isolation**: Scoped virtual-origin serving to the active bundle directory under `filesDir/rna_bundles/<id>/` with canonical separator checks and tightened allow/block extension lists.
- **`RNA-03` RNA Plugin v0.02 Hardened Recovery**: Disabled cleartext traffic, enforced a trusted HTTPS host allowlist on initial and redirected hops, capped metadata reads at 2 MB, and verified package name, signing certificate SHA-256, anti-downgrade, and `SHA256SUMS.txt` before install. See `plugin/CHANGELOG.md`.
- **`RNA-04` Non-Exported Web Container**: Set `WebContainerActivity` to `android:exported="false"` and authenticated internal arbitrary-URL/manifest/flag extras with a process-ephemeral nonce.
- **`RNA-05` Web Companion Origin & WS Auth**: Enforced bound-host `Host` validation and strict `Origin == Host` checks, removed URL `?token=` auth, moved WebSocket auth to a 5-second first JSON `AUTH` frame, and persisted bounded per-IP pairing lockouts.
- **`RNA-06` Hardened `window.rna` Bridge**: Switched supported WebViews to `WebViewCompat.addWebMessageListener` + document-start frozen shim (checking both `isMainFrame` and exact `VIRTUAL_ORIGIN`), keeping synchronous reads intact for `.rna` and WASM apps.
- **`RNA-07` ECDH+PIN & `ENC2:` Replay Protection**: Added native P-256 ECDH+PIN key derivation for `PAIR_WITH_PIN`, `ENC2:` AES-256-GCM envelopes for sensitive TCP commands, AAD-bound `ENC2:` UDP frames with a 64-packet sliding bitmap replay window, and HTTP caution banners on Web Companion API key forms.
- **`RNA-08` Default-Deny ADB AI Agent**: Replaced blocklist-only auto-execution with a strict zero-metacharacter read-only allowlist, interactive confirmation (`/api/bridge/agent/confirm` on Web Companion), and `<untrusted_device_output>` prompt-injection delimiters.
- **`RNA-09` WebView Scheme & Asset Gate**: Returned `403 Forbidden` for virtual-origin requests outside sandboxed apps and restricted `intent://` `browser_fallback_url` redirects strictly to non-virtual `http://`/`https://`.
- **`RNA-10` Encrypted Network Share Passwords**: Encrypted SMB/WebDAV passwords at rest using Android Keystore AES-256-GCM with automatic legacy plaintext migration, and excluded `rna_tv_network_shares_prefs.xml` from Android backups.
- **`RNA-11` Backup Integrity & Passphrase Helper**: Relabeled static-salt manifest hashes as corruption-detection `integrityChecksum` (constant-time verified, legacy compatible) and added a `PBKDF2WithHmacSHA256` HMAC helper.
- **`RNA-12` Screen Capture Protection**: Expanded sensitive package detection (Settings, PackageInstaller, PermissionController, Play Store, banking/auth/OTP), added bounded multi-window BFS password-field scanning, and displayed a capture toast.
- **`RNA-13` AI Endpoint Transport Guard**: Required `https://` for public Custom OpenAI endpoints while preserving `http://` for private LAN servers.
- **`RNA-14` Boot Broadcast Hardening**: Removed unprotected `QUICKBOOT_POWERON` / `QUICKBOOT_POWEROFF` filters, enforced a strict protected action allowlist, and added an `elapsedRealtime()` boot sanity check.

---

## 🛠️ CI, Dependencies & Plugin v0.02

- **Least-Privilege GitHub Actions**: Lowered top-level `permissions:` to `contents: read` across `BUILD_TEST.yml`, `build.yml`, `build4.yml`, `bump-version.yml`, and `screenshots.yml` (granting `contents: write` only on release/bump jobs).
- **Dependency Update**: Upgraded `okhttp` and `logging-interceptor` from `4.10.0` to `4.12.0`.
- **RNA Plugin v0.02 (`versionCode = 2`)**: Pure-Java zero-dependency failsafe launcher updated with strict HTTPS/pinning verification and its own dedicated `plugin/CHANGELOG.md`.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Direct Upgrade**: Install over your existing RNA. TV installation. Previously paired phones will re-pair once using the 6-character TV code to establish the new ECDH+PIN `ENC2:` session keys.
- **📱 Version Info**: `RNA. TV v4.1.7` (`versionCode 417`) • `RNA Plugin v0.02` (`versionCode 2`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Security Reports**: Report security issues privately via GitHub Security Advisories (`SECURITY.md`).
