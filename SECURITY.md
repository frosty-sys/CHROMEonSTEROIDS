# Security Policy

## 🛡️ Supported Versions

Security updates, regression fixes, and privacy improvements are actively provided for the latest release branch of **Chrome on Steroids**:

| Version | Status | Support Details |
| :--- | :---: | :--- |
| **`v0.22`** *(Latest)* | ✅ | Active security patches, bug fixes, and verified GitHub Release APKs (`versionCode 26`) |
| **`< v0.01`** | ❌ | No prior Chrome on Steroids releases supported |

Legacy predecessor builds are no longer maintained in this repository. Users should install and stay up to date with official **Chrome on Steroids** `-github` APKs built directly by GitHub Actions.

---

## 🔒 Security & Privacy Architecture

**Chrome on Steroids** is engineered around local-first privacy, minimal permissions, zero Jetpack Compose overhead, and verifiable software supply-chain integrity from **Android 6.0 (API 23)** through **Android 16 (API 36)**:

* **100% Local Browser Data & Zero Telemetry:** Bookmarks, browsing history, tab sessions, tab group definitions, Incognito isolation, accessibility zoom preferences, ad-block counters, and Steroids AI usage logs remain strictly on your device. Chrome on Steroids includes no cloud account requirement, no advertising SDKs, and no background analytics telemetry.
* **Encrypted API Key Storage (`KeystoreCrypto`):** Optional user-supplied keys for **Sandbase**, **Google Gemini**, and **custom OpenAI-compatible endpoints** are encrypted at rest via `KeystoreCrypto.kt` using Android Keystore (`AES/GCM/NoPadding`), with safe backward compatibility for older Android 6.0 (API 23) devices and automatic migration for legacy plaintext preference entries.
* **Zero Hardcoded Developer API Keys:** No developer API keys, OAuth client secrets, or private signing credentials are embedded in source code or APKs. The **Steroids on Chrome** assistant (`SteroidsAiRouter.kt`) relies on keyless free-tier public endpoints by default (`Kilo Gateway`, `OVHcloud AI`, `Pollinations.ai`, `AI Horde`) or optional user-supplied keys stored locally.
* **Strict Transport Policy (`NetworkPolicy`):** Custom OpenAI-compatible endpoints must use `https://` for public hosts (`NetworkPolicy.isHttpsOrPrivateLanUrl`). Plain `http://` is permitted only for private LAN / loopback hosts (e.g., local Ollama or LM Studio instances) to keep user prompts and keys encrypted in transit over the public internet.
* **Built-In Ad, Tracker & Annoyance Blocking (`AdBlocker`):** WebView network interception filters known advertising and tracking domains before requests leave the device, cutting bandwidth usage, third-party script exposure, and fingerprinting surface.
* **Verified Releases & Checksums:** Official signed APKs (`ChromeOnSteroids-v<ver>-github.apk`), matching source archives (`ChromeOnSteroids-v<ver>.source-code.zip`), and `SHA256SUMS.txt` files are built and published exclusively via GitHub Actions on [GitHub Releases](https://github.com/frosty-sys/CHROMEonSTEROIDS/releases). Release APKs are signed with `v1 + v2 + v3` APK Signature Schemes to guarantee compatibility from Android 6.0 onward. Verify manually with:

  ```bash
  sha256sum -c SHA256SUMS.txt --ignore-missing
  ```

* **Verified In-App APK Updater & Installer (`ChromeUpdater`):**
  * Accessible from **Settings → Updates & installer** and **Settings → About**.
  * Queries `https://frosty-sys.github.io/CHROMEonSTEROIDS/update.json` over HTTPS with modern TLS first, with automatic fallback to `https://api.github.com/repos/frosty-sys/CHROMEonSTEROIDS/releases/latest`.
  * Refuses non-HTTPS APK download URLs (`ensureHttps` + `require(info.apkUrl.startsWith("https://"))`) and restricts downloads to pinned GitHub release hosts.
  * Streams downloads into an app-private cache directory (`cacheDir/updates/*.part`), automatically deletes stale APK files, computes SHA-256 on the fly (fail-closed), and verifies that the downloaded APK's signing certificate matches the installed app.
  * Compares the computed digest against the published hash from `update.json` or `SHA256SUMS.txt` and aborts installation immediately on mismatch.
  * Exposes the verified APK to the Android system package installer exclusively through a narrowed `FileProvider` (`${applicationId}.fileprovider`, backed by `res/xml/file_paths.xml`) with `FLAG_GRANT_READ_URI_PERMISSION`.
  * Requests `REQUEST_INSTALL_PACKAGES` cleanly through Android 8.0+ `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` without attempting silent installs or bypassing user consent.
* **Isolated Incognito Sessions & Data Deletion:** Incognito tabs separate session state from standard browsing profiles, and **Delete browsing data** (`DeleteDataActivity`) allows granular clearing of history, cookies, site storage, and cache.
* **Minimal, Purpose-Bound Android Permissions:** Chrome on Steroids requests only permissions directly tied to browser functionality (`INTERNET`, network state, optional voice input/downloads, and `REQUEST_INSTALL_PACKAGES` for user-initiated in-app updates). No broad media-library scraping, SMS, contacts, location tracking, or background Accessibility interception services are required.
* **Hardened Build & CI Pipeline:**
  * `.github/workflows/build.yml` builds only the `:app:assembleGithubRelease` variant (no F-Droid build), auto-detects `versionName` and `versionCode` from `app/build.gradle.kts`, validates Fastlane metadata, signs using repository secrets (`KEYSTORE_BASE64`, `STORE_PASSWORD`/`KEYSTORE_PASSWORD`, `KEY_PASSWORD`, `KEY_ALIAS`), and generates `SHA256SUMS.txt`.
  * Workflows default to `permissions: contents: read` and elevate to `contents: write` only on release publication or version-bump commits.
  * Signing keystores, passwords, and `.env` files are excluded from source control via `.gitignore` and never printed in CI logs.
  * `dependenciesInfo.includeInApk = false` in `app/build.gradle.kts` omits unnecessary encrypted dependency blobs from the published APK.

---

## 🌐 Threat Model & Third-Party Boundaries

To help security researchers prioritize reports effectively, the following table clarifies what is **in scope** versus **out of scope** for Chrome on Steroids:

| Component / Area | Scope | Notes |
| :--- | :---: | :--- |
| WebView request interception, URL validation & `NetworkPolicy` | In scope | Bypassing HTTPS enforcement, intent-URI abuse, or arbitrary file read |
| `KeystoreCrypto` secret storage & migration | In scope | Plaintext API key leakage, backup exposure, or broken encryption |
| `ChromeUpdater` download, checksum verification & `FileProvider` | In scope | MITM downgrade, path traversal, or checksum verification bypass |
| `SteroidsAiRouter` prompt/response handling & custom endpoints | In scope | SSRF bypass on public HTTP checks, unsafe header injection, or key leakage |
| `build.yml` / `deploy-website.yml` CI supply chain | In scope | Script injection, privilege escalation, or artifact tampering |
| Third-party websites opened inside the browser | Out of scope | Unless caused by a Chrome on Steroids WebView configuration defect |
| Rate limits or downtime of external free AI providers | Out of scope | Public services (Kilo, OVHcloud, Pollinations, AI Horde) are operated externally |
| Android OS / System WebView CVEs outside our control | Out of scope | Report upstream to Google / device vendor |

---

## 🚨 Reporting a Vulnerability

> [!CAUTION]
> **Please do not open a public GitHub issue for security vulnerabilities.** Public disclosure before a patch is available puts users at risk.

If you discover a security issue affecting WebView handling, `KeystoreCrypto`, `ChromeUpdater` / `FileProvider`, `SteroidsAiRouter`, `AdBlocker`, the showcase website, or GitHub Actions workflows, please report it privately using one of the following methods:

1. **GitHub Private Vulnerability Reporting *(Recommended)*:** Navigate to the [**Security Advisories**](https://github.com/frosty-sys/CHROMEonSTEROIDS/security/advisories) tab and click **"Report a vulnerability"** to submit a confidential report.
2. **Direct Maintainer Contact:** Reach out directly to [`@frosty-sys`](https://github.com/frosty-sys) with details of the issue and request a private coordination channel.

### 📋 What to Include in Your Report

* **Vulnerability Description:** Clear summary of the issue, affected class/file (e.g., `ChromeUpdater.kt`, `NetworkPolicy.kt`, `build.yml`), and potential impact.
* **Reproduction Steps:** Minimal step-by-step instructions, sample URL/payload, or proof-of-concept.
* **Environment Details:** Affected Chrome on Steroids version (e.g., `v0.22`), Android device model, Android OS version (API 23–36), and installed Android System WebView version.
* **Suggested Fix *(Optional)*:** Any recommended patch or mitigation ideas.

### ⏱️ Response Timeline & Disclosure Process

* **Initial Acknowledgment:** Within **48 hours** of receiving your report.
* **Triage & Severity Assessment:** Within **5 business days**, including confirmation of reproducibility and expected remediation plan.
* **Patch & Release:** Once verified, a fix is developed on a private branch, verified via Gradle builds and manual testing on Android 6.0+ compatibility targets, and shipped as a new versioned release with updated `SHA256SUMS.txt`.
* **Coordinated Advisory:** Public credit (if desired) and technical advisory details are published only after the patched APK is live and available via the in-app updater.
