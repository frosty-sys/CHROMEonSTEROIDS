<div align="center">
  <img src="website/assets/chrome-steroids-logo.svg" alt="Chrome on Steroids logo" width="128" height="128">

  # Chrome on Steroids

  ***A 1:1 Chrome-styled Android browser built with pure Kotlin + XML Views, Android 6.0+ support, ad blocking, and Steroids on Chrome free multi-provider AI routing***

  [![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square)](LICENSE)
  [![Version v0.09](https://img.shields.io/badge/Release-v0.09-1A73E8?style=flat-square)](https://github.com/frosty-sys/CHROMEonSTEROIDS/releases/latest)
  [![Android 6.0+](https://img.shields.io/badge/Android-6.0%2B%20(API%2023)-2B3137?style=flat-square&logo=android)](https://developer.android.com/about/versions/marshmallow)
  [![Pure Kotlin + XML](https://img.shields.io/badge/UI-Kotlin%20%2B%20XML%20Views-0F9D58?style=flat-square)](#architecture-and-tech-stack)
  [![Zero Compose](https://img.shields.io/badge/Jetpack%20Compose-None-EA4335?style=flat-square)](#architecture-and-tech-stack)
  [![Issues](https://img.shields.io/github/issues/frosty-sys/CHROMEonSTEROIDS?style=flat-square)](https://github.com/frosty-sys/CHROMEonSTEROIDS/issues)
</div>

<br>

**Chrome on Steroids** (`com.frostysys.chromeonsteroids`, **`v0.09`**) is a fast, lightweight, open-source Android browser designed to replicate Google Chrome's mobile look, feel, layouts, and animations using **100% pure Kotlin and classic Android XML Views** — with **zero Jetpack Compose**. It runs smoothly all the way back to **Android 6.0 Marshmallow (API 23)** through **Android 16 (API 36)**, featuring **native desktop Chrome Extensions & Chrome Web Store support** (CRX2/CRX3/ZIP unpacking, MV2/MV3 manifest parsing, `chrome.*` JS API shim, popup/options UI, toolbar slot), a built-in **Chrome Dino game** (`steroids://dino` & offline with persistent high score), an **in-app PDF & DOCX viewer & text editor** with mobile mode and system document handling, **Triggers (`.str`)** interactive Click & Show web automation and URL rewrite rules, the **Steroids AI API Bridge (`.stra`)** with progressive copy retry backoff (`1s → 2s → 3s → 4s → 5s → 5s…`) and a pure-Kotlin localhost OpenAI-compatible server (`127.0.0.1:11435/v1`), **hands-free multi-step autonomous Voice & Text agents** with rolling memory and auto-listen after speaking, **deep Settings search** across every toggle, expandable scroll-safe bottom sheets, **scroll-safe pull-to-refresh** (inner-container guard + **Settings → Appearance → Pull down to reload** toggle), seamless transparent vector logos (**Chrome on Steroids** and **Classic Chrome**, plus custom Photo Picker) with proper `26dp` adaptive launcher icon padding and working **launcher app name & icon switching** (`Chrome on Steroids` ↔ `Chrome`), **customizable top-bar button slots** (Tabs button hidden by default, both Tabs and Share replaceable with any three-dot menu action), a **universal press-and-hold video downloader** (direct `DownloadManager` + dynamic Cobalt API resolver for YouTube/social platforms), **real-time SPA URL synchronization**, a **vertically centered New Tab Page** with a **Show search engine logo** toggle and Settings gear icon, a **5-step Comet-style onboarding wizard**, **Steroids on Chrome** modern dark AI dropdowns with persistent **Chat History**, **Incognito AI chats** (locked inside Incognito tabs), **live webpage clickable-button & form control**, **watch-only YouTube trailing-dot AdBlock** with loop and blank-screen recovery, crash-free **View Source** HTML viewer, **standalone Web App windows**, active **17-provider Secure DNS (DoH)** blocking, **swipe-to-close tabs**, **Site Info SSL & per-origin permissions**, Chrome-style **Downloads** management, online **Help Center** integration, and a strictly verified in-app APK updater and installer.

> **Quick links:** [Latest Release](https://github.com/frosty-sys/CHROMEonSTEROIDS/releases/latest) · [Help Center (37 Guides)](website/help/index.html) · [Changelog](CHANGELOG.md) · [Technical Documentation](documentation.md) · [AI System Guide](AI_SYSTEM.md) · [Contributing](CONTRIBUTING.md) · [Security Policy](SECURITY.md)

---

## 📸 Screenshots

Official **Chrome on Steroids** screenshots are **coming soon**. The showcase website (`website/index.html`) already provides live interactive HTML/CSS replicas of the key browser screens while real device captures are prepared for an upcoming release.

| Planned Capture | Screen Description |
| :--- | :--- |
| **New Tab Page (NTP)** | Turbo Serum mark, authentic search engine wordmark & logo, pill Omnibox, Voice & real Lens intent, `AI Mode` / `Incognito` pills, clean customizable shortcuts |
| **Setup Wizard (Comet-style)** | 5-step cosmic dark onboarding: Welcome slider, AI toggle, search engine picker, bookmarks toggle, optional Google Assistant login |
| **Steroids on Chrome AI & Voice Agent** | Dark bottom sheet assistant + animated equalizer Voice Agent triggered via hardware volume keys |
| **Tabs & Tab Groups** | Grid/List tab switcher, Incognito toggle track, color-coded group chips, and creation dialog |
| **Chrome Overflow Menu, View Source & Site Info** | Right-aligned popup menu with View Source HTML viewer, SSL Site Info with per-origin Camera/Mic/Location permissions, and grouped Settings cards |
| **Downloads & Updates** | Chrome-style Downloads with storage summary & category filter chips, plus in-app SHA-256 verified APK updater |

---

## 🌟 Key Features

### 1:1 Chrome Interface & Native XML Animations
- **Zero Jetpack Compose:** Built strictly with Kotlin, `ViewBinding`, `AppCompat`, Material Components, `ConstraintLayout`, `RecyclerView`, `SwipeRefreshLayout`, and `androidx.webkit` for low memory overhead and snappy cold starts on older hardware.
- **Clean New Tab Page (NTP):** Features the **Turbo Serum** app mark, authentic **Plus Jakarta Sans** Google wordmark and full-color vector icons for Bing, DuckDuckGo, Brave, and Yahoo!, pill-shaped Omnibox with Voice and real Google Lens app launch (`com.google.ar.lens` with fallback), rounded **`AI Mode`** and **`Incognito`** action pills, and customizable shortcut grid (`item_shortcut.xml`) — with zero fake news/Discover bloat.
- **Adaptive Bottom Toolbar & Tab Badge:** Quick Home, **Steroids on Chrome** AI button, New Tab (`+`), and live bordered Tab Count badge (`bg_tab_count_box.xml`). Automatically hides the duplicate top-bar plus button when the bottom toolbar is enabled.
- **Smooth Native Transitions (`UiAnimUtil.kt`):** Spring/fade/slide transitions for menus, tab cards, bottom sheets, and dialog surfaces matching Chrome's tactile motion language.
- **Transparent Vector Logos & Launcher Name Toggle:** Adaptive launcher icons use a crisp white background layer strictly on the phone home screen, while all in-app emblems are pure transparent vector/SVG drawables (`logo_chrome_steroids_vector.xml`, `logo_classic_chrome_vector.xml`). Switch between the 2 built-in logos (+ custom Photo Picker image) and toggle the launcher app name between **Chrome on Steroids** and **Chrome** right from **Settings → Appearance**.
- **5-Step Comet-Style First-Time Setup Wizard (`SetupWizardActivity`):** Sleek cosmic onboarding covering Welcome Slider, AI toggle (*"Do you want AI slop?"* — opt-in/opt-out), default search engine picker, home bookmarks toggle, and optional Google Assistant login with animated *"You are all set"* completion screen.
- **Compact Voice Agent & Agentic Text Chat (`VoiceAgentDialog`, `BrowserAgentHelper`):** Comet-style dark bottom sheet with live equalizer bars, `SpeechRecognizer` STT, `TextToSpeech` TTS, and `SteroidsAiRouter` silent JSON browser actions — triggered from hardware volume keys or the microphone button inside normal AI chat. Normal text chat also executes agentic browser commands and formats inline `**bold**` markdown cleanly.
- **View Source, Fullscreen, Standalone Web Apps & Downloads:** Inspect raw HTML source crash-free (`EXTRA_HTML_FILE` + off-thread syntax highlighting) with **Copy**, **Download (`.html`)**, **Share**, and **Word Wrap** (`ViewSourceActivity`); toggle **Fullscreen** from the menu; install any site as a standalone **Web App** (`WebAppActivity`) with persistent notification controls (**Open in Chrome on Steroids** + **Copy URL**) or pin a home screen shortcut; check SSL/TLS certificates and per-origin Camera/Mic/Location toggles (`dialog_site_info.xml`); and manage files in the redesigned `DownloadsActivity` with `StatFs` storage header and **All / Videos / Audio / Images / Pages / Other** filter chips.
- **Zero Personal Data:** No hardcoded personal names, sample accounts, or placeholder profiles appear anywhere in the app.

### Tabs, Tab Groups, Incognito & Browsing Suite
- **Multi-Tab Switcher:** Switch seamlessly between **Grid**, **List**, and **Tab Groups** views using the Chrome-style segmented toggle track (`bg_switcher_toggle_track.xml`).
- **Color-Coded Tab Groups (`dialog_tab_group.xml`):** Organize tabs into named, colored groups, add the current tab to a group directly from the overflow menu, and expand/collapse groups inside the switcher.
- **Isolated Incognito Mode:** Open Incognito tabs with dedicated dark Incognito surfaces and isolated browsing sessions that keep history separate from standard browsing.
- **Complete Overflow Menu (`popup_chrome_menu.xml`):** Quick-action row with **Fullscreen**, plus New tab, New Incognito tab, Add tab to group, New window, History, Delete browsing data, Downloads, Bookmarks, Recent tabs, **Install and create shortcut**, **View Source**, **Steroids on Chrome**, Settings, Customise new tab page, Find in page, Desktop site, Share, Translate shortcut, and Help.
- **Productivity Managers:**
  - **Bookmarks (`BookmarksActivity`):** Save, star, inspect, launch, and remove bookmarks.
  - **History (`HistoryActivity`):** Timestamped local browsing history with fast search, open, and clear tools.
  - **Recent Tabs (`RecentTabsActivity`):** Reopen recently closed tabs and browse session history.
  - **Downloads (`DownloadsActivity`):** Inspect downloaded items and manage local download state.
  - **Delete Browsing Data (`DeleteDataActivity`):** Selectively wipe history, cookies/site data, cached files, and saved state.
  - **Customise New Tab Page (`dialog_customise_ntp.xml`):** Toggle shortcuts, Discover feed, and NTP appearance.

### Steroids on Chrome — Free Multi-Provider AI Assistant
Instead of a locked-in chatbot, the AI button opens the Chrome-styled **Steroids on Chrome** bottom sheet (`SteroidsSheetDialog.kt`, `dialog_steroids_sheet.xml`) with the transparent **Chrome on Steroids** emblem, modern rounded dropdown menus, persistent aurora-dark **Chat History** sheet (view, reopen, delete, or clear saved chats), inline bold markdown formatting, agentic browser command execution, and smart multi-provider routing (`SteroidsAiRouter.kt`):
- **Works Out of the Box (Zero API Key Required):** Automatically routes across 4 free-tier public provider tiers with live catalog warmup (`preWarmProviderCatalogs`):
  1. **Tier 1 — Kilo Gateway** (`kilo-auto/free`, Nemotron 3 Nano, Qwen3 Coder)
  2. **Tier 2 — OVHcloud AI** (Qwen3.5 9B, Llama 3.3 70B, Mistral Small 3.2, GPT Oss 20B)
  3. **Tier 3 — Pollinations.ai** (OpenAI, Fast, DeepSeek, Mistral)
  4. **Tier 4 — AI Horde** (volunteer cluster async queue fallback)
- **Optional Encrypted BYOK Providers in Settings:** Configure **Sandbase** (`api.sandbase.ai/v1`), **Google Gemini** (`generativelanguage.googleapis.com/v1beta`), or any **custom OpenAI-compatible endpoint** (Ollama, LM Studio, OpenRouter, vLLM, etc.).
- **Dynamic Model Fetching & Single-Model Pinning:** Fetch live `/models` catalogs for Gemini, Sandbase, or custom endpoints directly from Settings, or pin a specific model override.
- **Adaptive Reliability Scoring:** Tracks per-model success/failure counts, EWMA rate, rolling latency, and automatic cooldowns after `429` rate limits or consecutive failures (`30s` / `60s`), plus a local usage log (capped at 60 entries).
- **Encrypted Storage (`KeystoreCrypto.kt`):** Optional API keys are encrypted locally using Android Keystore (`AES/GCM/NoPadding`).
- See [AI_SYSTEM.md](AI_SYSTEM.md) for the complete architecture, provider table, scoring formula, and security guards.

### Settings, Privacy Shield, Secure DNS & Accessibility
- **Chrome-Style Grouped Settings (`SettingsActivity.kt`):** Rounded section cards (`bg_settings_item_top/mid/bottom/single.xml`) with live Settings search covering:
  - **Search Engine** selection
  - **Steroids in Chrome** AI router, providers, API keys, model fetching, metrics & logs
  - **Privacy & Security** (ad/tracker blocker with YouTube trailing-dot injection, modern 17-provider **Secure DNS** bottom sheet with color-coded filter badges & Custom DoH URL, HTTPS policy, Delete browsing data)
  - **Appearance & Theme** (Light, Dark, System default, transparent logo picker, launcher app name toggle, toolbar options)
  - **Accessibility** (live page zoom & text scaling)
  - **New Tab Page** customization
  - **Downloads** preferences
  - **Site Settings** & **Languages**
  - **Updates & Installer** (check updates, download APK, verify SHA-256 + `packageName`, manage unknown-app permission)
  - **About** (`v0.09`, `versionCode 11`, quick update check, links)
- **Built-In Ad & Tracker Blocker (`AdBlocker.kt`):** Filters advertising and tracking requests inside `WebViewClient` interception and automatically injects a trailing dot after `.com` on YouTube URLs when enabled.
- **Strict Network Policy (`NetworkPolicy.kt`):** Enforces HTTPS for public AI endpoints while allowing HTTP only on private LAN/loopback hosts.

### In-App APK Updater & Installer (`ChromeUpdater.kt`)
Built directly into **Settings → Updates & installer** and **Settings → About**:
1. Queries `https://frosty-sys.github.io/CHROMEonSTEROIDS/update.json` first and falls back cleanly to the GitHub Releases REST API (`releases/latest`, scanning recent releases if latest is a legacy non-Chrome on Steroids release).
2. Strictly rejects any non-`ChromeOnSteroids` APK asset name and compares both `versionCode` and semantic `versionName` components to detect real upgrades reliably.
3. Streams **`ChromeOnSteroids-v<ver>-github.apk`** over HTTPS via OkHttp into `cacheDir/updates/` with a live horizontal progress dialog (percentage, MB downloaded, cancel support).
4. Computes **SHA-256** on the fly, verifies it against `update.json` / `SHA256SUMS.txt`, and verifies `packageManager.getPackageArchiveInfo(apk)?.packageName == context.packageName` before allowing installation.
5. Handles **Android 8.0+ (`O`)** `REQUEST_INSTALL_PACKAGES` permission flows gracefully and launches the Android system package installer via **`FileProvider`** (`${applicationId}.fileprovider`) on **Android 6.0+**.

### Showcase Website & 37-Guide Help Center
- **`website/index.html`:** Responsive pure HTML/CSS/JS download page (zero build step) with auto Light/Dark theme, interactive 1:1 replicas of the browser's key screens, dynamic release metadata loading from `update.json`, SHA-256 display, and a screenshots-coming-soon section.
- **`website/help/`:** Complete **37-guide searchable Help Center** covering onboarding, NTP, Omnibox, tabs, tab groups, Incognito, Steroids AI providers, ad blocking, privacy, accessibility, downloads, updater verification, troubleshooting, and developer builds.

---

## 📋 System Requirements

| Requirement | Details |
| :--- | :--- |
| **Operating System** | Android 6.0 Marshmallow (API 23) or newer (targetSdk 36 / Android 16) |
| **Form Factors** | Android phones, tablets, foldables, and ChromeOS Android containers |
| **UI Stack** | Pure Kotlin + XML Views + Android System WebView (`androidx.webkit`) |
| **Network** | Internet connection for web browsing, favicon fetching, AI routing, and in-app updates |
| **Permissions** | Standard browser permissions + optional `REQUEST_INSTALL_PACKAGES` for in-app updates |
| **Google Play Services** | Not required |

> For best security and modern CSS/JS compatibility on Android 6.0–10 devices, keep **Android System WebView** updated where supported.

---

## 📥 Installation

### Option 1: Direct APK Download (Recommended)
1. Open the [Latest Release](https://github.com/frosty-sys/CHROMEonSTEROIDS/releases/latest) page or the project website (`website/index.html`).
2. Download **`ChromeOnSteroids-v0.09-github.apk`** (or the latest automatically versioned `-github` APK).
3. *(Optional)* Verify integrity using the published `SHA256SUMS.txt`:
   ```bash
   sha256sum -c SHA256SUMS.txt --ignore-missing
   ```
4. Tap the downloaded APK on your Android device. When prompted on Android 8.0+, allow **Install unknown apps** for your browser or file manager, then tap **Install**.

### Option 2: Install via ADB
```bash
adb install ChromeOnSteroids-v0.09-github.apk
```
To upgrade an existing installation in place:
```bash
adb install -r ChromeOnSteroids-v0.09-github.apk
```

### Option 3: Update In-App After First Install
Once installed, you never have to manually hunt for APKs:
1. Open **Chrome on Steroids → ⋮ Menu → Settings → Updates & installer** (or **Settings → About → Check for updates**).
2. Tap **Check for updates**.
3. If a newer version is available, tap **Download & Install** to stream the signed APK, verify its SHA-256 digest automatically, and launch Android's package installer.

> **Release Channels:** Chrome on Steroids publishes only the signed `-github` APK (`:app:assembleGithubRelease`). There is no F-Droid artifact built in `build.yml`.

---

## 🔐 Permissions & Privacy Summary

Chrome on Steroids is designed around local-first privacy with minimal permissions:

| Permission | Purpose | When Needed |
| :--- | :--- | :--- |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Load web pages, fetch favicons, call selected AI providers, check updates | Standard browsing |
| `REQUEST_INSTALL_PACKAGES` | Hand off verified downloaded update APKs to Android's package installer | User-initiated in-app updates (Android 8.0+) |
| Voice input / system intents | Optional Omnibox voice search, Share sheet, and external app links | Only when tapped by the user |

- **No accounts, no cloud sync, no ads, no analytics SDKs.**
- Optional AI API keys are encrypted at rest via `KeystoreCrypto.kt`.
- Third-party websites and external AI providers (Kilo, OVHcloud, Pollinations, AI Horde, Sandbase, Gemini, or custom endpoints) are governed by their own privacy policies.

---

## 🏗️ Architecture and Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language** | Kotlin (JVM target 11) |
| **UI Framework** | Pure Android XML Views + `ViewBinding` (**zero Jetpack Compose**) |
| **Core Libraries** | `androidx.core:core-ktx`, `appcompat`, `material`, `constraintlayout`, `recyclerview`, `swiperefreshlayout`, `activity-ktx`, `lifecycle-runtime-ktx`, `webkit` |
| **Web Engine** | System WebView (`androidx.webkit`) with custom `WebViewClient` ad-blocking and download hooks |
| **Networking** | `OkHttp` (in-app updater & downloads) + `HttpURLConnection` (lightweight zero-overhead AI router requests) |
| **Concurrency** | Kotlin Coroutines (`Dispatchers.IO` / `Main`, `SupervisorJob` background catalog warmup) |
| **Security** | Android Keystore (`AES/GCM/NoPadding`), `NetworkPolicy` HTTPS checks, `FileProvider` URI scoping, SHA-256 verification |
| **Packaging** | Gradle Kotlin DSL (`libs.versions.toml`), `github` flavor (`com.frostysys.chromeonsteroids`), `v1+v2+v3` release signing |
| **CI/CD** | GitHub Actions (`build.yml`, `deploy-website.yml`, `bump-version.yml`) + Fastlane metadata validation |

---

## 🔧 Development Setup

### Prerequisites
- Android Studio (latest stable)
- JDK 11 or JDK 17
- Android SDK 36 (project targets API 36 with `minSdk = 23`)
- Python 3.10+ (for version/feed helper scripts)

### Clone & Build

```bash
git clone https://github.com/frosty-sys/CHROMEonSTEROIDS.git
cd rnatv
```

Build the debug APK:
```bash
./gradlew :app:assembleGithubDebug
```

Install the debug build via ADB:
```bash
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk
```

Build the release APK locally (unsigned unless `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` are set):
```bash
./gradlew :app:assembleGithubRelease
```

The Gradle output lands at:
```text
app/build/outputs/apk/github/release/app-github-release*.apk
```

> **Note:** `app/build.gradle.kts` keeps `signingConfigs` intact for automated signing and local test builds. Never commit `.jks` files, passwords, or private API keys.

---

## 🧪 Testing

Run unit / Robolectric tests:
```bash
./gradlew :app:testGithubDebugUnitTest
```

Verify Python automation scripts:
```bash
python3 -m py_compile \
  .github/scripts/bump_version.py \
  .github/scripts/generate_update_feed.py \
  .github/scripts/append_release_changelog.py
```

Preview the website & 37-guide Help Center locally:
```bash
python3 -m http.server -d website 8080
```
Then visit `http://localhost:8080` and `http://localhost:8080/help/index.html`.

---

## ⚙️ Automated CI/CD, Versioning & Fastlane

| Workflow / File | Purpose |
| :--- | :--- |
| `.github/workflows/build.yml` | Builds `:app:assembleGithubRelease` (no F-Droid build), auto-detects `versionName` & `versionCode` from `app/build.gradle.kts`, validates Fastlane metadata, signs APK (`v1+v2+v3`), packages `ChromeOnSteroids-v<ver>.source-code.zip`, generates `SHA256SUMS.txt`, uploads artifacts, and publishes/attaches GitHub Release assets. |
| `.github/workflows/deploy-website.yml` | Publishes `website/` + `website/help/`, runs `generate_update_feed.py` to generate `update.json`, `description.txt`, `description.html`, and mirrors `SHA256SUMS.txt` to GitHub Pages. |
| `.github/workflows/bump-version.yml` | Manual/automated version bump workflow invoking `.github/scripts/bump_version.py`. |
| `.github/scripts/bump_version.py` | Syncs `versionName` and `versionCode` across Gradle, website download links, Help Center cache-bust tags, issue templates, `SECURITY.md`, and `ChromeUpdater.kt` User-Agent. |
| `.github/scripts/generate_update_feed.py` | Builds `update.json` from the latest GitHub Release (or local `app/releases/RELEASE_NOTES_v*.md` fallback) selecting `ChromeOnSteroids-v<ver>-github.apk`. |
| `.github/scripts/append_release_changelog.py` | Appends structured commit summaries to release notes during release automation. |
| `fastlane/metadata/android/en-US/` | Store listing metadata (`title.txt`, `short_description.txt`, `full_description.txt`, `changelogs/1.txt`, `changelogs/2.txt`) validated automatically by `build.yml`. |

To bump or sync the version cleanly across the whole repository:
```bash
python3 .github/scripts/bump_version.py --version 0.03
# Or verify everything matches app/build.gradle.kts:
python3 .github/scripts/bump_version.py --sync-current
```

---

## 📂 Project Structure

```text
chrome-on-steroids/  (GitHub repo: frosty-sys/CHROMEonSTEROIDS)
├── app/
│   ├── releases/
│   │   ├── RELEASE_NOTES_v0.09.md          # Current release notes (v0.09)
│   │   ├── RELEASE_NOTES_v0.01.md          # Previous release notes
│   │   └── TEMPLATE.md                     # Template for future releases
│   ├── src/
│   │   └── main/
│   │       ├── java/com/frostysys/chrome/
│   │       │   ├── ChromeApp.kt            # Application init & AI catalog pre-warmup
│   │       │   ├── ai/
│   │       │   │   └── SteroidsAiRouter.kt # Keyless free-tier router + Sandbase/Gemini/Custom
│   │       │   ├── data/
│   │       │   │   ├── ChromePrefs.kt      # Settings & preferences persistence
│   │       │   │   └── ChromeStore.kt      # Tabs, Groups, Bookmarks, History & Downloads store
│   │       │   ├── model/
│   │       │   │   └── ChromeModels.kt     # Pure Kotlin domain data classes
│   │       │   ├── ui/
│   │       │   │   ├── MainActivity.kt             # Browser shell, NTP, Omnibox, WebView, Tab Switcher
│   │       │   │   ├── SettingsActivity.kt         # Grouped Chrome Settings + Search + Updates screen
│   │       │   │   ├── SteroidsSheetDialog.kt      # Chrome-style AI bottom sheet chat UI
│   │       │   │   ├── BookmarksActivity.kt        # Bookmarks manager
│   │       │   │   ├── HistoryActivity.kt          # Browsing history manager
│   │       │   │   ├── RecentTabsActivity.kt       # Recently closed tabs
│   │       │   │   ├── DownloadsActivity.kt        # Downloads manager
│   │       │   │   ├── DeleteDataActivity.kt       # Selective browsing data wipe
│   │       │   │   ├── BrowserListRowAdapter.kt    # Shared list adapter for managers
│   │       │   │   ├── ChromeAdapters.kt           # Tab, Group, Shortcut, Discover & AI adapters
│   │       │   │   └── UiAnimUtil.kt               # Native XML spring/fade/slide helpers
│   │       │   └── util/
│   │       │       ├── AdBlocker.kt                # Domain/tracker interception rules
│   │       │       ├── ChromeUpdater.kt            # update.json + SHA-256 + FileProvider installer
│   │       │       ├── FaviconLoader.kt            # Async favicon caching
│   │       │       ├── KeystoreCrypto.kt           # Android Keystore AES/GCM secret storage
│   │       │       └── NetworkPolicy.kt            # HTTPS / private LAN URL guards
│   │       ├── res/
│   │       │   ├── drawable/                       # Chrome vector icons, shapes & custom launcher art
│   │       │   ├── layout/                         # 17 pure XML ViewBinding layouts
│   │       │   ├── values/                         # Themes, colors, styles & strings
│   │       │   └── xml/                            # file_paths.xml & backup rules
│   │       └── AndroidManifest.xml
│   ├── proguard-rules.pro
│   └── build.gradle.kts
├── fastlane/metadata/android/en-US/        # Title, descriptions & per-versionCode changelogs
├── website/
│   ├── assets/                             # chrome-steroids-logo.png & steroids-ai-logo.png
│   ├── help/                               # 37 Help Center HTML guides + index + search-index.js
│   ├── index.html                          # Download & showcase landing page
│   ├── app.js                              # Release feed loader & interactive replica logic
│   └── styles.css                          # Light/Dark responsive styles
├── .github/
│   ├── ISSUE_TEMPLATE/                     # bug_report.yml, feature_request.yml, config.yml
│   ├── scripts/                            # bump_version.py, generate_update_feed.py, append_release_changelog.py
│   ├── workflows/                          # build.yml, bump-version.yml, deploy-website.yml
│   └── pull_request_template.md
├── AI_SYSTEM.md                            # Deep-dive Steroids on Chrome AI routing docs
├── CHANGELOG.md                            # Release changelog (v0.09)
├── CODE_OF_CONDUCT.md                      # Contributor Covenant Code of Conduct
├── CONTRIBUTING.md                         # Developer setup & PR guidelines
├── documentation.md                        # Complete technical & user manual
├── SECURITY.md                             # Security architecture & vulnerability disclosure
├── build.gradle.kts
├── settings.gradle.kts
├── LICENSE                                 # GNU GPL v3.0
└── README.md
```

---

## 🛠️ Troubleshooting

### App will not install on my device
- Confirm you downloaded **`ChromeOnSteroids-v0.09-github.apk`** from the official [Releases page](https://github.com/frosty-sys/CHROMEonSTEROIDS/releases).
- On Android 8.0+, enable **Install unknown apps** for the browser, file manager, or Chrome on Steroids itself (when updating in-app).
- Check free storage space and verify the download digest against `SHA256SUMS.txt`.
- If switching from a differently signed debug build, uninstall the debug APK first (different signing keys cannot upgrade in place).

### In-app updater reports "SHA-256 checksum mismatch"
- The downloaded APK was truncated or tampered with in transit. Chrome on Steroids refuses to install mismatched APKs automatically.
- Retry on a stable Wi-Fi connection, or download directly from [GitHub Releases](https://github.com/frosty-sys/CHROMEonSTEROIDS/releases/latest) and verify manually.

### Steroids on Chrome AI returns no response or times out
- Check your internet connection. Public free providers (`Kilo`, `OVHcloud`, `Pollinations`, `AI Horde`) occasionally throttle traffic — the router automatically cools down failing models and falls over to the next tier.
- Open **Settings → Steroids in Chrome** to inspect active provider toggles, usage logs, or reset cooldown metrics.
- For consistent high-speed responses, configure an optional **Gemini**, **Sandbase**, or **custom OpenAI-compatible** endpoint (encrypted locally with `KeystoreCrypto`).

### Custom OpenAI endpoint is rejected
- Public endpoints must use **`https://`**. Plain `http://` is permitted only for private LAN / loopback hosts such as `192.168.x.x`, `10.x.x.x`, or `127.0.0.1` (`NetworkPolicy.kt`).

### Websites look outdated on Android 6.0–9.0
- Update **Android System WebView** on devices where it is still supported; Chrome on Steroids uses the device's system WebView engine for rendering performance and security.

### GitHub Actions `build.yml` fails looking for the APK
- Flavor-based builds output under `app/build/outputs/apk/github/release/`, not `app/build/outputs/apk/release/`. The current `.github/workflows/build.yml` runs `:app:assembleGithubRelease` and checks `github/release` first with safe fallback discovery.

---

## 🤝 Contributing

Contributions of code, XML layout polish, AI router improvements, Help Center articles, bug reports, and documentation updates are welcome!

Before opening a pull request:
1. Read [CONTRIBUTING.md](CONTRIBUTING.md) and [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).
2. Search existing [issues](https://github.com/frosty-sys/CHROMEonSTEROIDS/issues) to avoid duplicates.
3. Keep the UI 100% pure Kotlin + XML Views (zero Jetpack Compose).
4. Respect Android 6.0+ (`minSdk 23`) compatibility and local-first privacy.
5. Never commit API keys, signing keystores, passwords, or personal data.

Useful links:
- [Report a bug](https://github.com/frosty-sys/CHROMEonSTEROIDS/issues/new/choose)
- [Request a feature](https://github.com/frosty-sys/CHROMEonSTEROIDS/issues/new/choose)
- [Security Advisories](https://github.com/frosty-sys/CHROMEonSTEROIDS/security/advisories)
- [View Pull Requests](https://github.com/frosty-sys/CHROMEonSTEROIDS/pulls)

---

## ⚖️ License & Open Source

**Chrome on Steroids** is free and open-source software licensed under the **GNU General Public License v3.0 (GPL-3.0)**.

All browsing data, settings, and encrypted optional API keys stay on your device. Third-party websites and external AI providers used through the browser operate under their own terms and privacy policies.

See [LICENSE](LICENSE) for the full license text.

---

## 🧭 Screen-by-Screen Walkthrough

Every primary screen in **Chrome on Steroids** is crafted with native Android XML layouts (`app/src/main/res/layout/`) and ViewBinding so rendering stays crisp and predictable from Android 6.0 through Android 16:

| Screen / Component | Layout File(s) | Kotlin Class | Purpose |
| :--- | :--- | :--- | :--- |
| **New Tab Page & Web Shell** | `activity_main.xml` | `MainActivity.kt` | Hosts the top chrome bar, rounded pill Omnibox, load progress indicator, NTP scroll canvas, `WebView`, bottom navigation bar, and integrated tab switcher overlay |
| **NTP Shortcuts Grid** | `item_shortcut.xml` | `ChromeAdapters.kt` | Circular favicon shortcut tiles with one-tap navigation and add-new affordance |
| **Discover Feed Cards** | `item_discover_card.xml` | `ChromeAdapters.kt` | Chrome-styled rounded news/article cards on the New Tab Page (toggleable in Customise NTP) |
| **Omnibox Suggestions** | `item_omnibox_suggestion.xml` | `ChromeAdapters.kt` | Live history, bookmark, URL, and search query suggestion rows as you type |
| **Tab Switcher Cards** | `item_tab_card.xml` | `ChromeAdapters.kt` | Preview cards for Grid/List tab browsing with close control, favicon, and active selection border |
| **Tab Groups** | `item_tab_group.xml`, `dialog_tab_group.xml` | `MainActivity.kt`, `ChromeAdapters.kt` | Group header rows and dialog to create, rename, color-tag, and assign tabs into groups |
| **Overflow Menu** | `popup_chrome_menu.xml` | `MainActivity.kt` | Anchored Chrome-style popup menu with New tab, Incognito, Groups, History, Downloads, Bookmarks, Recent tabs, Steroids AI, Settings, Customise NTP, Find in page, Desktop site, Share, Translate, and Help |
| **Steroids on Chrome Sheet** | `dialog_steroids_sheet.xml`, `item_ai_message.xml` | `SteroidsSheetDialog.kt` | Bottom sheet chat assistant with custom `ic_steroids` badge, prompt chips, active-tab context toggle, message list, and live provider metadata |
| **Customise NTP Dialog** | `dialog_customise_ntp.xml` | `MainActivity.kt` | Toggle shortcuts, Discover feed, and New Tab Page appearance options |
| **Bookmarks / History / Downloads / Recent Tabs** | `activity_list_page.xml`, `item_browser_list_row.xml` | `BookmarksActivity.kt`, `HistoryActivity.kt`, `DownloadsActivity.kt`, `RecentTabsActivity.kt`, `BrowserListRowAdapter.kt` | Consistent Chrome-styled list pages with search/filter, open, share, and delete actions |
| **Delete Browsing Data** | `activity_delete_data.xml` | `DeleteDataActivity.kt` | Granular clearing for browsing history, cookies/site data, cached images/files, and stored session data |
| **Settings & Updates** | `activity_settings.xml`, `item_settings_row.xml`, `item_settings_section.xml` | `SettingsActivity.kt` | Grouped rounded Settings cards, live Settings search, Steroids AI provider manager, Privacy & Security, Appearance, Accessibility Zoom, **Updates & installer**, and About |

---

## ⚙️ Complete Settings Reference

Open **⋮ Menu → Settings** (or use the built-in Settings search bar) to configure every subsystem of Chrome on Steroids:

1. **Search Engine:** Choose the default Omnibox search provider used when typing non-URL queries.
2. **Address Bar Position:** Place the address bar at the top or bottom to match one-handed ergonomics.
3. **Steroids in Chrome (AI Assistant):**
   - View active routing summary (`Free Auto-Router`, `Gemini`, `Sandbase + Free Router`, `Custom OpenAI + Free Router`, or `Pinned`).
   - Toggle individual keyless free-tier providers (**Kilo Gateway**, **OVHcloud AI**, **Pollinations.ai**, **AI Horde**).
   - Add, update, test, or clear encrypted API keys for **Sandbase**, **Google Gemini**, and **custom OpenAI-compatible endpoints**.
   - Fetch live `/models` lists dynamically from any configured provider.
   - Pin a single model override or clear the override to resume automatic reliability-based failover.
   - Inspect the local AI usage log (last 60 requests) and reset reliability/cooldown metrics.
4. **Privacy & Security:**
   - Enable or disable the built-in **Ad & Tracker Blocker** (`AdBlocker.kt`).
   - Review HTTPS and private LAN policies (`NetworkPolicy.kt`).
   - Run a local **Safety Check** summary or jump directly to **Delete browsing data**.
5. **Appearance & Theme:** Switch Light, Dark, or System default theme and adjust visual chrome options.
6. **Accessibility & Page Zoom:** Configure default page zoom / text scaling so sites remain comfortable to read across small phones and large tablets.
7. **New Tab Page & Customise NTP:** Toggle shortcuts, Discover cards, and NTP visual widgets.
8. **Downloads, Site Settings & Languages:** Manage local download behavior, JavaScript/cookie/site controls, and preferred languages.
9. **Default Browser & Notifications:** Guidance for setting Chrome on Steroids as your default Android browser and managing notification preferences.
10. **Updates & Installer (`ChromeUpdater.kt`):**
    - Shows installed `versionName` (`v0.09`) and `versionCode` (`11`).
    - Checks `https://frosty-sys.github.io/CHROMEonSTEROIDS/update.json` with automatic fallback to GitHub Releases REST API.
    - Displays release summary, APK filename, download size, and SHA-256 verification status.
    - Offers one-tap **Download & Install** with live horizontal progress bar and Android 8.0+ unknown-source permission management.
11. **About Chrome on Steroids:** Version metadata, build flavor, quick **Check for updates** row, open-source license, and links to GitHub Releases and the Help Center.

---

## 📚 37-Guide Help Center Directory

The full searchable documentation lives under `website/help/` (zero build step — open `website/help/index.html` locally or via GitHub Pages):

| Category | Guides Included |
| :--- | :--- |
| **Getting Started** | `getting-started.html`, `first-launch-overview.html`, `android-6-compatibility.html`, `installation-and-apk.html` |
| **New Tab Page & Search** | `new-tab-page.html`, `customise-ntp.html`, `shortcuts-and-discover.html`, `omnibox-and-search.html`, `voice-and-visual-search.html`, `address-bar-position.html` |
| **Tabs, Groups & Navigation** | `tabs-and-switcher.html`, `tab-groups.html`, `incognito-mode.html`, `recently-closed-tabs.html`, `overflow-menu.html`, `find-in-page.html`, `desktop-site-and-zoom.html`, `share-and-translate.html` |
| **Data & Productivity** | `bookmarks.html`, `browsing-history.html`, `downloads-manager.html`, `delete-browsing-data.html` |
| **Steroids on Chrome AI** | `steroids-overview.html`, `free-ai-router.html`, `attached-tab-context.html`, `byok-sandbase-gemini.html`, `custom-openai-endpoint.html` |
| **Privacy, Security & Shield** | `privacy-and-security.html`, `ad-and-tracker-blocker.html`, `safety-check.html`, `site-settings-and-languages.html` |
| **Appearance, System & Updates** | `settings-overview.html`, `appearance-and-themes.html`, `accessibility-and-zoom.html`, `default-browser-and-notifications.html`, `updates-and-checksums.html`, `troubleshooting-and-faq.html` |

---

## 🔎 Manual APK Verification Guide

Although **ChromeUpdater** verifies SHA-256 checksums automatically inside the app, you can verify any manually downloaded release artifact from the command line:

### Linux / macOS
```bash
# Verify downloaded APK and source archive against SHA256SUMS.txt
sha256sum -c SHA256SUMS.txt --ignore-missing

# Compute digest directly
sha256sum ChromeOnSteroids-v0.09-github.apk
```

### Windows (PowerShell)
```powershell
Get-FileHash .\ChromeOnSteroids-v0.09-github.apk -Algorithm SHA256
# Compare output (case-insensitive) against SHA256SUMS.txt
```

### Verify APK Signature Schemes (`v1 + v2 + v3`)
```bash
apksigner verify --verbose --print-certs ChromeOnSteroids-v0.09-github.apk
```

Confirm that `Verified using v1 scheme (JAR signing): true` and `v2`/`v3` are enabled so the APK installs cleanly on **Android 6.0 Marshmallow** as well as modern Android 12–16 devices.

---

## ❓ Frequently Asked Questions (FAQ)

**Does Chrome on Steroids use Jetpack Compose?**
No. Every screen, list row, popup menu, and dialog is built strictly with pure Kotlin and Android XML layouts using `ViewBinding`.

**Why are there still `rnatv` references inside GitHub URLs?**
The repository itself is hosted at `github.com/frosty-sys/CHROMEonSTEROIDS` so GitHub Pages update feeds (`https://frosty-sys.github.io/CHROMEonSTEROIDS/update.json`), existing stars/issues, and release history stay intact without breaking links. All app code, package IDs (`com.frostysys.chromeonsteroids`), APK filenames (`ChromeOnSteroids-v0.09-github.apk`), docs, website UI, and Help Center guides are fully branded for **Chrome on Steroids**.

**Is an F-Droid build published?**
No. By design, `.github/workflows/build.yml` builds and publishes only the signed `-github` universal APK (`:app:assembleGithubRelease`), its matching source archive, and `SHA256SUMS.txt`.

**Do I need an API key to use Steroids on Chrome AI?**
No. The built-in router works keyless out of the box across four public free tiers (Kilo Gateway, OVHcloud AI, Pollinations.ai, AI Horde). API keys for Sandbase, Google Gemini, or custom OpenAI-compatible endpoints are strictly optional.

**Does the in-app updater silently install APKs?**
No. It downloads the APK to app cache, verifies SHA-256 against `SHA256SUMS.txt`, asks for your confirmation, and hands off to Android's native Package Installer via `FileProvider`.

**Can I run Chrome on Steroids on a phone with Android 6.0?**
Yes. `minSdk = 23` is explicitly configured and maintained, with API-level guards around Android 8.0+ (`O`) install permissions and newer platform features.

---

## 🗺️ Roadmap

- [ ] Capture and publish official **Chrome on Steroids** screenshots for `README.md`, `website/index.html`, and Fastlane listings.
- [ ] Expand custom **AdBlocker** filter rules with user allowlist/denylist toggles per site.
- [ ] Add export/import for bookmarks and custom shortcut tiles using zero-permission Android document pickers.
- [ ] Add streaming token rendering inside `SteroidsSheetDialog` for supported OpenAI-compatible providers.
- [ ] Broaden automated Robolectric unit test coverage for `ChromeUpdater`, `SteroidsAiRouter`, `NetworkPolicy`, and `AdBlocker`.
- [ ] Keep every release verified through `.github/workflows/build.yml` with Fastlane validation and automatic version syncing.
