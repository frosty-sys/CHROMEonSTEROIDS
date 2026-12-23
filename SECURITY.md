# Security Policy

## 🛡️ Supported Versions

Security updates and bug fixes are actively provided for the latest release branch of **RNA. TV**:

| Version | Status | Support Details |
| :--- | :---: | :--- |
| **`v4.1.9`** *(Latest)* | ✅ | Active security patches and bug fixes |
| **`RNA Plugin v0.03`** *(Latest)* | ✅ | Optional pure-Java failsafe HOME launcher (`versionCode 3`) |
| **`< v4.1.9`** | ❌ | Unsupported — please upgrade via in-app updater |

---

## 🔒 Security & Privacy Architecture

**RNA. TV** is engineered around local-first security and strict user privacy:

* **100% Local Storage & Encrypted Secrets:** All user profiles, browser sessions, clipboard history, AI conversation logs, and preferences remain strictly on your device—no cloud accounts or tracking telemetry are collected. Sensitive tokens and SMB/WebDAV network share passwords are encrypted at rest via Android Keystore (`AES-256-GCM`) and excluded from Android backups.
* **Zero Hardcoded Developer API Keys:** Free AI routing relies on keyless public endpoints or user-supplied API keys stored locally on-device. Custom OpenAI endpoints require `https://` on public hosts (`http://` allowed only for private LAN servers).
* **Verified Releases & Checksums:** Official APKs, source archives, and `SHA256SUMS.txt` checksums are published exclusively on [GitHub Releases](https://github.com/frosty-sys/rnatv/releases). Verify downloads locally with `sha256sum -c SHA256SUMS.txt`.
* **Secure In-App & Plugin Updates:** The built-in updater (`Controls > Functions > Updates`) and **RNA Plugin v0.03** recovery updater enforce **HTTPS** with trusted host allowlists, redirect validation, package name and signing-certificate SHA-256 checks, anti-downgrade checks (strictly scoped to the target package), and `SHA256SUMS.txt` verification (fail-closed for releases `>= 4.1.5` in RNA Plugin) using original release URLs plus GitHub Pages mirror fallback.
* **Hardened LAN Pairing & Companion:** Local Wi-Fi controller pairing uses P-256 ECDH+PIN key agreement with `ENC2:` AES-256-GCM envelopes, monotonic TCP `seq` + `sessionId` replay protection, AAD-bound UDP frames with a 64-packet sliding replay window, per-IP persisted pairing lockouts, constant-time ephemeral process tokens (no loopback bypasses), bounded HTTP/WebSocket pools, strict `Host`/`Origin` validation, and WebSocket first-frame JSON `AUTH`.
* **Isolated WebView & `.rna` Sandbox:** `WebContainerActivity` is non-exported with internal launch nonces, shared `RnaWebSecurityPolicy` guards across all 7 WebViews (blocking `file://`, `content://`, `data:`, `javascript:`, `vbscript:`, `blob:`, and untrusted `appassets.rnatv.local` navigation), sanitized external intents without URI grant flags, and origin-scoped `WebMessageListener` + document-start frozen shims where supported.
* **Default-Deny ADB AI & Backup Integrity:** AI ADB commands enforce a strict read-only allowlist (zero shell metacharacters, no path traversal/null bytes, narrow `/proc` & `dumpsys` regexes, no `logcat`/`settings`), require interactive confirmation fail-closed for mutating commands (including `/api/bridge/agent/confirm`), and frame device output in `<untrusted_device_output>` delimiters. Backups verify manifest corruption checksums (`integrityChecksum`) in constant time and exclude sensitive auth/lockout keys.
* **Minimal, Purpose-Bound Permissions & Screen Protection:** Accessibility Service, Overlay (`SYSTEM_ALERT_WINDOW`), and IME permissions are used solely for Home/Back button interception, custom TV keyboard input, and on-screen AI agent overlays. Dynamic broadcast receivers use `Context.RECEIVER_NOT_EXPORTED` on API 33+. Screen capture for AI skips sensitive packages, scans multi-window trees for visible password fields (recycling nodes on API < 33), and shows a capture toast. Boot handling accepts only protected boot actions with an `elapsedRealtime()` sanity check.
* **Least-Privilege CI:** GitHub Actions workflows default to `permissions: contents: read`, elevating to `contents: write` only on release and version-bump jobs, with Dependabot configured for `github-actions`.

---

## 🚨 Reporting a Vulnerability

> [!CAUTION]
> **Please do not open a public GitHub issue for security vulnerabilities.** Public disclosure before a patch is available puts users at risk.

If you discover a security issue affecting WebView isolation, `.rna` web bundles, local Wi-Fi controller pairing, RNA Plugin recovery, or Accessibility/IME services, please report it privately using one of the following methods:

1. **GitHub Private Vulnerability Reporting *(Recommended)*:** Navigate to the [**Security Advisories**](https://github.com/frosty-sys/rnatv/security/advisories) tab and click **"Report a vulnerability"** to submit a confidential report.
2. **Direct Maintainer Contact:** Reach out directly to [`@frosty-sys`](https://github.com/frosty-sys) with details of the issue.

### 📋 What to Include in Your Report

* **Vulnerability Description:** Summary of the issue and its potential security impact.
* **Reproduction Steps:** Clear step-by-step instructions or a proof-of-concept.
* **Environment Details:** Affected RNA. TV version (e.g., `v4.1.9` / Plugin `v0.03`), TV device model, and Android TV OS version.

### ⏱️ Response Timeline

* **Initial Acknowledgment:** Within **48 hours** of receiving your report.
* **Patch & Disclosure:** Once verified, a fix will be developed and published in a new release before any public security advisory is disclosed.
