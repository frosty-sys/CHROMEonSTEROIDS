<div align="center">
  <img src="app/metadata/android/en-US/images/cropped_circle_image.png" alt="RNA. TV circular icon" width="128" height="128">

  # RNA. TV

  ***The ultimate Android TV & Google TV launcher, web container, and AI ecosystem***

  [![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square)](LICENSE)
  [![Latest release](assets/release-badge.svg)](https://github.com/frosty-sys/rnatv/releases/latest)
  [![OpenApk](assets/openapk-shield.svg)](https://www.openapk.net/rna-tv/com.frostysys.rnatv/)
  [![Android 6+](https://img.shields.io/badge/Android-6%2B%20(API%2023)-2B3137?style=flat-square&logo=android)](https://developer.android.com/about/versions/marshmallow)
  [![Issues](https://img.shields.io/github/issues/frosty-sys/rnatv?style=flat-square)](https://github.com/frosty-sys/rnatv/issues)
</div>

<br>


**RNA. TV** is a high-performance, ad-free Android TV / Google TV launcher and application runtime built with Kotlin and Jetpack Compose. It combines native Android capabilities with a built-in web browser, offline profiles, remote control tools, a phone controller, live wallpapers, and an integrated AI assistant.

---

## 📸 Screenshots

<table>
  <thead>
    <tr>
      <th width="50%" align="center">Home Screen</th>
      <th width="50%" align="center">Search</th>
    </tr>
  </thead>
  <tbody>
    <tr>
      <td align="center"><a href="app/src/main/res/drawable/ic_tv_banner2.png"><img src="app/src/main/res/drawable/ic_tv_banner2.png" alt="Home Screen" width="100%"></a></td>
      <td align="center"><a href="assets/screenshots/search.png"><img src="assets/screenshots/search.png" alt="Search" width="100%"></a></td>
    </tr>
  </tbody>
</table>

<!--
<table>
  <thead>
    <tr>
      <th width="50%" align="center">RNA. AI Assistant</th>
      <th width="50%" align="center">Control Panel</th>
    </tr>
  </thead>
  <tbody>
    <tr>
      <td align="center"><a href="assets/screenshots/ai-assistant.png"><img src="assets/screenshots/ai-assistant.png" alt="RNA. AI Assistant" width="100%"></a></td>
      <td align="center"><a href="assets/screenshots/search.png"><img src="assets/screenshots/search.png" alt="Control Panel" width="100%"></a></td>
    </tr>
  </tbody>
</table>
-->

<table>
  <thead>
    <tr>
      <th width="50%" align="center">File Explorer</th>
      <th width="50%" align="center">Setup Wizard</th>
    </tr>
  </thead>
  <tbody>
    <tr>
      <td align="center"><a href="assets/screenshots/file.png"><img src="assets/screenshots/file.png" alt="File Explorer" width="100%"></a></td>
      <td align="center"><a href="assets/screenshots/setup.png"><img src="assets/screenshots/setup.png" alt="Setup Wizard" width="100%"></a></td>
    </tr>
  </tbody>
</table>

---

## 🌟 Key Features

### Launcher, Modes & Home Screen
- **Ad-Free Google TV Launcher:** Clean, lightning-fast home screen with customizable single-row or two-row app docks, optional Recent Apps history, Home widgets (clock, date, weather, network & storage status), Now Playing card, optional YouTube search bar, all-app instant caching, and one-tap launching.
- **Zero-Compose Native Android View Ultra Lite Mode:** Completely bypasses Jetpack Compose on older or low-RAM TVs via `UltraLiteLauncherActivity` using fixed-size recycled `RecyclerView`s, flat solid single-level layouts, downsampled `RGB_565` lazy icons (`UltraIconLoader`), zero animations/ripples/shadows by default, and an optional **Full Animations (Custom XML)** toggle in Ultra Settings.
- **Unified Continue Watching & HDMI Input Switcher:** Optional Home shelf *(OFF by default)* combining paused Media Sessions, local File Explorer & SMB/WebDAV video resume positions, and closed Floating PiP streams alongside one-click HDMI/AV/Tuner switching with custom port names and icons.
- **Smart Time-of-Day Picks & Persistent Screen Time:** Optional Home recommendations driven by local usage habits, reboot-safe Screen Time ledger, and per-app daily time limits.
- **Startup App Blocker & Scheduled Auto-RAM Trim:** Keep low-RAM TVs snappy with automatic background cleanup, boot-time package blocking, **Auto-Back on USB Boot Detection (< 1 min)**, and a **Live Free-RAM Meter** + **Live Network Speed Test** inside the Control Panel.

### Failsafe Launcher — RNA Plugin (`v0.01`, Separate Module)
- **Boot-Loop Protection (`com.frostysys.rnaplugin`):** Independent, zero-dependency **pure-Java + legacy XML Views** HOME launcher (~876 KB debug APK) designed to stay responsive even on the slowest TVs.
- **Synchronous Crash-Loop Circuit Breaker:** Tracks launch timestamps via synchronous `SharedPreferences.commit()` (`< 6000ms` bounce-back trips Safe Fallback Mode; `> 15000ms` resets healthy count).
- **Escalating Recovery Ladder:** Keeps **Restore RNA** strictly first above your apps grid, backed by **Clear RNA Storage** (App Info or ADB `pm clear`), **Check Latest RNA TV APK** (GitHub Releases / `update.json` with atomic download & pure-Java `ContentProvider`), **Uninstall**, and **Install Downloaded RNA TV**.
- **Built-In Emergency TCP ADB Console:** Standalone pure-Java ADB client (`CNXN`/`AUTH`/`OPEN`/`WRTE`/`OKAY`/`CLSE`) with persistent RSA-2048 keys and one-tap recovery presets (Re-enable Stock Launchers, Clear RNA Data, List Launchers, Reboot TV).
- **Smart Plugin Updates:** Hardcoded inside **Updates → More Apps** with live status badges (`Not Installed` / `Installed v0.01` / `Update Available`). When installed, RNA. TV checks `update/plugin.txt` and notifies you only when a newer version is published.

### Built-In RNA ADB App (TV & Mobile Bridge)
- **4 Dedicated Workspaces (`RnaAdbTvAppScreen`):**
  - **Apps:** Disable/enable, uninstall, and launch the built-in **APK Editor** on installed apps.
  - **Shell + Dedicated ADB AI:** Interactive ADB/Bash shell paired with an AI command assistant and persistent **Automatic AI Memory** manager.
  - **ADB Settings:** **System Default Home App** (with **Set Plugin as Default Launcher**, **Force Replace Stock Launcher**, **Restore Stock Home**, and safety-gated **Kill Stock Launcher** offering **Disable** vs **Uninstall** once RNA Plugin is installed), **RAM & Closed-App Killer**, **System Animation Speed** (`0x / 0.5x / 1.0x`), **TV Display Density (DPI)** (`240 / 320 / 360 / Reset`), **Lossless TV Screenshot**, and **Reboot TV**.
  - **Advanced:** ADB Remote Input, ADB Keyboard/Text Input, **RNA TV → Mobile ADB Bridge**, and RSA Keypair/Session management.
- **Automatic Discovery & Onboarding:** Guided Developer Options + USB/Wireless Debugging setup with automatic local wireless ADB service discovery (`_adb-tls-connect`).

### Sandboxed Web / `.wasm` App Runtime & RNA Studio
- **Sandboxed `.rna` & Single-Threaded WebAssembly Runtime:** Serves local `.rna` / `.wasm` bundles via `WebViewAssetLoader` on a virtual HTTPS origin with explicit `application/wasm` MIME handling and strict WebView teardown for 1–2 GB TVs.
- **Unified D-Pad, Virtual Cursor & Passthrough Engine (`RnaWebViewDpadHelper`):** Native-first spatial navigation (`Auto` / `Native` / `Spatial` toggle in the Quick Menu) with cancelable `Arrow*`/`Enter` events, open Shadow DOM + same-origin iframe scanning, and **Per-App Profiles** remembering nav mode, User-Agent, ad-block, and zoom per app/URL.
- **Custom Remote-to-Key Mappings Inside `.rna` Apps:** Map TV remote buttons (Red/Green/Yellow/Blue, Rewind/FF, Menu) to web shortcuts (`Space`, `F`, `Esc`, etc.) or quick nav-mode toggles per app.
- **Web & Wasm Hub + RNA Studio:** Offline proof-of-concept hub, `.rna` bundle importer, and **RNA Studio** to convert any website into a standalone TV app with the built-in Logo Builder.

### Upgraded RNA. Browser
- **Ad, Tracker & Cookie-Banner Blocker (`TvBrowserAdBlocker`):** Built-in blocking rules to keep TV browsing clean and fast.
- **6-Tab Manager, Session Restore & Sleeping Tabs:** Freezes inactive background tabs into lightweight snapshots to cut RAM usage on low-memory boxes, with optional **Browser Performance Mode** and **Disable Browser Memory Limits** toggles.
- **Floating PiP Mini-WebView & Standalone App Mode:** Watch floating video windows in any corner, cycle/mute/expand back to browser, or run Browser as its own standalone app with a clean toolbar (no redundant Home button).
- **Full TV Ergonomics:** Bookmarks/history/private mode, Desktop/Mobile UA switching, virtual cursor with customizable designs (including Tactical Crosshair), zoom, HTML5 fullscreen video, downloads, on-screen D-Pad keyboard, and one-tap website-to-RNA-app conversion.

### RNA. AI Assistant, Agentic Control & Triggers
- **Keyless Free-Tier Routing & BYOK Gemini:** Supports keyless free-tier routing plus optional custom endpoints and Google Gemini (`gemini-3.5-flash-lite` default), **Single-Model Override**, dynamic model fetching, and SandBase rate-limit guards (see [AI_SYSTEM.md](AI_SYSTEM.md)).
- **AI Page Actions, Launcher Commands & Auto-Logo Apps:** Run safe intents like summarizing webpages, opening apps, switching performance modes, and writing files; AI-created website apps **automatically extract, downsample, and save real website logos** (`apple-touch-icon`, `manifest.json`, favicons, `og:image`).
- **Voice AI, TTS & Assistant Replacement:** Instant early Google STT mic init, optional spoken replies (Text-to-Speech), customizable **AI & Agent Ambient Glow**, and option to **Use RNA AI instead of Google Assistant** (requires Accessibility Service).
- **Cross-Platform AI Management:** Unified **"Add AI API"** and live **"Manage AI"** across TV, Mobile Companion, and Local Web Companion.
- **AI Visual Triggers & Macros:** Plain-English automation builder for boot routines, app-launch actions, and remote triggers.

### Files, Network Shares & APK Editor
- **SMB2/SMB3 & WebDAV Network Shares + File Explorer:** Browse NAS shares (`\\192.168.x.x`), stream MKV/MP4 videos via a local HTTP Range seeking proxy with **MKV Embedded Subtitle Parsing**, manage local files, extract/install APKs, and resume playback positions.
- **Built-In APK Editor (`RnaApkEditorEngine`):** Patch binary manifest app labels, swap launcher icons, and re-sign edited APKs right inside File Explorer or RNA ADB using a persistent local signing key.

### Phone Companion, Web Companion & Sync
- **QR-Scannable Local Web Companion (No App Install Needed):** Built-in HTTP + WebSocket server (`RnaWebCompanionServer`, port `49215`) serving a pure HTML/CSS/JS mirror of the mobile companion — pair by scanning the TV QR code for Remote, Touchpad Air-Mouse, Xbox/PPSSPP/PSP Gamepads, Tools/ADB Bridge Workspace, and direct APK downloads.
- **Native Phone Companion & Cross-Device Tools:** Touchpad Air-Mouse (two-finger scroll), **Clipboard Sync & Instant Link Beam**, **Phone Mic Voice Dictation**, **Bi-Directional Find My TV / Phone**, ergonomic Xbox & PSP/PPSSPP controllers, **One-Tap Full Screen Mode**, and **Local Bookmark & `.rna` Sync** straight from phone/web to TV.
- **`.data` Launcher Backup & Restore:** Export/import favorites, layout, remote remaps, per-app profiles, and installed `.rna` apps as a single `.data` file via the phone/web companion (with an option to exclude API keys).

### Customization, Ambient Mode, Security & System Utilities
- **Slim Wallpaper System & Auto-Loader:** Bundles 5 core wallpapers (`wp_03`, `wp_14`, `wp_24`, `wp_27`, `wp_43`) to keep the APK lightweight; optional **Auto-Load Wallpapers** *(ON by default)* downloads the rest from GitHub Pages (`wp_list.txt`) with low-RAM `RGB_565` thumbnails and capped parallel decoding.
- **Photo Slideshow & Ambient Mode Screensaver:** Build custom slideshows from individual photos or whole folders (`TvSlideshowManager`), shuffle them, and use them on Home or as an **Ambient Mode** clock/gallery screensaver. *(Note: RNA. TV provides Ambient Mode, customizable AI/Agent Ambient Glow, and a Warm Night Filter; there is no separate music-synced "Light Show" mode.)*
- **19 App Icon Shapes, 50+ Custom Fonts, Night Filter & Sleep Timer:** Customize icon shapes, live video wallpapers, typography, warm blue-light eye-care filter intensity, and 15–90 min automatic sleep timers.
- **Multi-User Offline Profiles, In-App Photos & Parental Controls:** Separate profiles with offline preset avatars, **Profile In-App Photos** (including bundled, downloaded, and file-manager custom wallpapers), isolated browser data, and PIN-locked parent/child controls.
- **Remote Key Remapper & Key Link Editor:** Single, double, triple, and long-press mappings for apps, AI, Recent Apps, Quick Taskbar, macros, HDMI inputs, and **system-wide mouse cursor mode**. Automatically lists the **Back Button** unassigned with a safety warning before binding single press.
- **Built-In Keyboard IME, Screen Recorder & Interactive Help App:** Custom D-Pad TV keyboard (`RnaTvInputMethodService`), MediaProjection MP4 screen recording, and a plain-language **Help** app with direct feature shortcuts.
- **Updates Hub, More Apps & Rich Markdown:** GitHub Releases auto-updater with `<!-- SUMMARY_START -->` / `<!-- SUMMARY_END -->` summaries, **See all** changelog view, **Markdown tables & clickable links** across TV/Mobile/Web, exponential backoff reminders (`1 → 2 → 4 → 8 days`), and the **More Apps** catalog.

---

## 📋 System Requirements

- Android 6.0 (Marshmallow) or later (API 23+)
- Android TV or Google TV device
- An internet connection for browsing, updates, controller pairing, and cloud AI features
- Accessibility, overlay, usage-access, or installer permissions may be required for specific features
- A D-Pad remote or game controller is recommended
- Google Play Services are not required for all local launcher features

> Hardware requirements vary depending on device specifications and enabled features.

---

## 📥 Installation

> [!NOTE]
> The `-github` build supports in-app updates. F-Droid builds may receive updates only through F-Droid or another F-Droid-compatible store.

<a href="https://www.openapk.net/rna-tv/com.frostysys.rnatv/">
  <img src="assets/openapk-badge.png" alt="Get it on OpenAPK" height="60">
</a>

### Option 1 (Recommended): Transfer with Send Files to TV

To install and configure **RNA. TV** on your Android TV or Google TV device, follow these step-by-step instructions:

#### Step 1: Install "Send Files to TV" (SFTV) on TV and Phone
1. On your **Android TV / Google TV**, open the Google Play Store, search for **"Send Files to TV" (SFTV)**, and install it.
   > **Note:** After installing SFTV, it is recommended to temporarily disable the Google Play Store (`Settings > Apps > See all apps > Google Play Store > Disable`). Otherwise, Google Play Protect may block the installation of the RNA. TV APK. Once RNA. TV is installed, you can re-enable the Google Play Store.
2. On your **Android Phone / Tablet**, open the Google Play Store, search for **"Send Files to TV" (SFTV)**, and install the companion app.

#### Step 2: Transfer the APK File to Your TV
1. Download the latest RNA. TV installation APK (`RNA-v4.1.3-github.apk`) on your phone from the [Latest Release](https://github.com/frosty-sys/rnatv/releases/latest) page.
2. Open **Send Files to TV** on both your TV (select **Receive**) and your phone (select **Send**).
3. Select the downloaded `RNA-v4.1.3-github.apk` file on your phone and choose your TV to transfer the file wirelessly over your local Wi-Fi network.

#### Step 3: Install the App on Your TV
1. On your TV, open your file manager (or the File Explorer inside SFTV / Downloads).
2. Click on the transferred `RNA-v4.1.3-github.apk` file.
3. When prompted by Android Security, allow installation from unknown sources for your file manager, then click **Install**.

#### Step 4: Grant Accessibility Permission *(Crucial for TV Home Button Interception)*
To ensure that pressing the **Home** or **Back** button on your TV remote always keeps you inside RNA. TV (replacing the default stock launcher seamlessly):
1. On your Android TV, open **Settings**.
2. Navigate to **Device Preferences** (or **Settings > Accessibility**).
3. Select **Accessibility**.
4. Find **RNA.** (or **RNA. Home Interceptor Service**) in the list of services and toggle it **ON**.
5. Grant any other requested permissions (such as **Display over other apps** and **Usage Access**) when prompted during first launch to enable Live AI assistant overlays and fast app switching.

---

### Option 2: Install Over ADB

Download the latest `-github` APK from the [Latest Release](https://github.com/frosty-sys/rnatv/releases/latest) page, then run:

```bash
adb connect <TV_IP_ADDRESS>:5555
adb install RNA-v4.1.3-github.apk

```

If RNA. TV is already installed, update it with:

```bash
adb install -r RNA-v4.1.3-github.apk

```

---

## 🛡️ Installing RNA Plugin (Failsafe Launcher) from RNA. TV

**RNA Plugin** (`com.frostysys.rnaplugin`, `v0.01`) is an optional, separate pure-Java failsafe launcher that protects your TV from boot loops if RNA. TV ever crashes repeatedly — especially before disabling or uninstalling the stock TV launcher.

### Install Directly from RNA. TV *(Recommended)*
1. On your TV, open **RNA. TV → Control Panel → Functions → Updates**.
2. Select **More Apps**.
3. Open **RNA Plugin** *(always pinned at the top with its live status badge: `Not Installed` / `Installed v0.01` / `Update Available`)*.
4. Click **Download RNA Plugin** to fetch `RNA-Plugin-v0.01-github.apk` directly from the latest GitHub Release.
5. When the download finishes, allow **Install unknown apps** if prompted and select **Install**.

### First-Time Setup & Recommended Home Configuration
1. Launch **RNA Plugin** once to complete its 3-step **Setup Wizard** (purpose overview, **Install Unknown Apps**, optional **Accessibility Service**, and optional **Emergency ADB** configuration).
2. Open **RNA. TV → All Apps → RNA ADB** and connect local ADB.
3. Go to **ADB Settings → System Default Home App** and select **Set Plugin as Default Launcher** (`com.frostysys.rnaplugin/.PluginHomeActivity`).
4. *(Optional)* Only **after** RNA Plugin is installed and set as default, tap **Kill Stock Launcher** in **RNA ADB** to choose between **Disable Stock Launcher** *(safer, reversible)* or **Uninstall Stock Launcher** for user 0.

### Alternative: Manual Install
You can also download `RNA-Plugin-v0.01-github.apk` directly from the [Latest Release](https://github.com/frosty-sys/rnatv/releases/latest) page and install it via **Send Files to TV** or ADB:

```bash
adb install -r RNA-Plugin-v0.01-github.apk
```

---

## 📱 Pairing RNA. Controller

To use your phone as a remote or gamepad bridge over local Wi-Fi:

1. Ensure both your TV and phone are connected to the same local Wi-Fi network.
2. Install the **same RNA-v4.1.3-github.apk** on your phone (it automatically adapts to a dedicated mobile UI).
3. On your TV, open **RNA. Controller** from the **Control Panel → Functions** tab.
4. On your phone, open the **RNA.** app, tap the **Remote** button, and enter either the **4-digit pairing code** or the **TV IP address** displayed on the TV screen.

### Option B: Zero-Install Local Web Companion (QR Code)

1. Ensure your TV and phone/tablet are on the same local Wi-Fi network.
2. Open **Devices & Controllers → RNA Controller** on your TV.
3. Scan the on-screen QR code with your phone camera to open the full 1:1 Web Companion (`http://<tv-ip>:49215/?pin=XXXX`) directly in your browser — with Remote, Air-Mouse, Gamepads, Tools, TV Bridge ADB, and an **Install** tab to download `RNA-v4.1.3.apk`.

> **One-time setup:** After pairing once, simply open the RNA. app (or revisit the Web Companion bookmark) whenever your TV is powered on and connected to the same Wi-Fi network to use the remote or Xbox/PSP gamepad bridge instantly.

---

## 🔐 Permissions & Privacy

RNA. TV stores profiles, browser sessions, conversations, wallpapers, and preferences locally on the device.

Common permissions include:

* **Accessibility Service:** Detects Home and Back button actions.
* **Display over other apps:** Enables AI assistant and quick-action overlays.
* **Usage Access:** Provides recent-app detection and fast app switching.
* **Storage / media access:** Allows custom wallpapers and local file selection.
* **Network access:** Supports browsing, downloads, updates, AI features, remote-controller communication, and device discovery.
* **Package installation:** Required for the built-in update installer.

RNA. TV provides keyless AI fallback options and supports optional user-provided keys. Never add real API keys or credentials to source files or `.env` files before contributing.

---

## 🛠️ Control Panel

Open **Controls** in the top bar across 5 tabs (**Home & Layout**, **Icon Shapes**, **Display & Ambient**, **System & AI**, **Functions**) to access:

* **Auto-load Wallpapers** *(downloads remaining wallpapers from GitHub Pages via `wp_list.txt`)*
* **YT Search Widget** & **Recent Apps Row**
* **Startup Wallpaper Splash Screen** & **Who is Watching? on Startup**
* **Single Row Apps on Home Tab** & **50+ App Fonts**
* **Performance Mode** *(Standard / Performance / Ultra Lite)*, **Browser Performance Mode**, & **Disable Browser Memory Limits**
* **Auto-Kill Closed Apps (ADB)** & **Auto-Back on USB Boot Detection**
* **Live Network Speed Test** & **Live Free-RAM Meter**
* **Sleep Timers** *(15–90 min)*, **Warm Night / Blue-Light Filters**, **Ambient Mode**, & **Photo Slideshow**
* **Voice Assistant Settings**, **Text-to-Speech**, **Use RNA AI instead of Google Assistant**, & **Customize RNA AI & Agent Glow**
* **Remote Key Remapper**, **Key Link Editor**, **RNA TV Keyboard**, **Web & Wasm Hub**, **RNA. Studio Settings**, **Devices & Remote**, & **Updates**

The Updates section (`Control Panel > Functions > Updates`) can download and install new GitHub releases directly on the device and houses **More Apps** (including **RNA Plugin**).

---

## 🔧 Development Setup

### Prerequisites

* Android Studio with Kotlin and Jetpack Compose support
* JDK 17 or newer
* Android SDK 23 or later
* Android SDK 36 recommended for the current project configuration
* A physical Android TV / Google TV device or an emulator
* ADB access for device testing

### Clone and Build

```bash
git clone [https://github.com/frosty-sys/rnatv.git](https://github.com/frosty-sys/rnatv.git)
cd rnatv

```

Open the repository in Android Studio and allow Gradle to sync.

Copy `.env.example` to `.env` only if local environment configuration is needed. Never commit secrets, tokens, or API keys.

Build the GitHub debug APK:

```bash
./gradlew assembleGithubDebug

```

Install it on a connected Android TV or Google TV device:

```bash
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk

```

Release APK output names and signing requirements may vary by build configuration.

---

## 🧪 Testing

Run local JVM tests:

```bash
./gradlew test

```

Run on-device instrumented tests:

```bash
./gradlew connectedAndroidTest

```

Test locations:

* `app/src/test/java/` — local unit and Robolectric tests
* `app/src/androidTest/java/` — on-device instrumented tests

Before submitting a UI or navigation change, test:

* 1080p and 4K layouts
* D-Pad movement, focus, and Back behavior
* Center/OK and remote-button activation
* Profile switching
* Browser and keyboard behavior
* Accessibility and overlay interactions
* Performance Mode
* Physical Android TV devices and emulators
* Low-memory or resource-constrained devices

Include screenshots, a recording, device model, Android version, and reproduction steps in the pull request when relevant.

---

## 📂 Project Structure

```text
rnatv/
├── website/                            # Responsive pure HTML/CSS/JS showcase site (auto Light/Dark)
├── plugin/                             # Standalone pure-Java + legacy XML failsafe launcher (com.frostysys.rnaplugin)
│   ├── src/main/java/com/frostysys/rnaplugin/
│   │   ├── PluginHomeActivity.java     # Failsafe HOME launcher, commit() circuit breaker, recovery ladder & app grid
│   │   ├── SetupWizardActivity.java    # 3-step D-pad setup wizard
│   │   ├── AdbRecoveryActivity.java    # Built-in emergency TCP ADB console UI
│   │   ├── AdbClient.java              # Pure-Java TCP ADB client with persistent RSA-2048 keys
│   │   ├── RnaRecoveryUpdater.java     # Atomic GitHub Release / update.json APK downloader
│   │   ├── PluginApkFileProvider.java  # Zero-dependency path-confined ContentProvider
│   │   ├── PluginAccessibilityService.java
│   │   └── PluginPrefs.java            # Synchronous SharedPreferences.commit() state
│   ├── src/main/res/                   # Classic dark legacy XML layouts, drawables & styles
│   └── build.gradle.kts                # Zero-dependency pure AGP configuration
├── app/
│   ├── metadata/                       # Store metadata and listing assets
│   ├── releases/                       # Release notes archive (RELEASE_NOTES_v*.md) & TEMPLATE.md
│   ├── src/
│   │   ├── main/
│   │   │   ├── assets/
│   │   │   │   ├── web_companion/      # Pure HTML/CSS/JS QR-scannable Local Web Companion
│   │   │   │   └── ...                 # 5 bundled core wallpapers, live wallpapers, avatars & fonts
│   │   │   ├── java/com/frosty-sys/
│   │   │   │   ├── data/               # Room database, DAOs, entities & repositories
│   │   │   │   ├── runtime/            # Sandboxed .rna/.wasm runtime, WebViewAssetLoader & D-pad/cursor engine
│   │   │   │   ├── ui/
│   │   │   │   │   ├── tabs/           # Mobile companion, Phone Controller, Sync/Backup & Mobile ADB/Tools
│   │   │   │   │   ├── theme/          # Material 3 theming, colors & custom font manager
│   │   │   │   │   ├── tv/             # Standard launcher, pure-View Ultra Lite, Browser, AI, SMB, Web Server
│   │   │   │   │   └── wizard/         # App Creation Wizard & Logo Builder
│   │   │   │   ├── util/               # Package engine, shortcuts, starter apps & Watch Next
│   │   │   │   └── *.kt                # Activities, Accessibility, IME, Media & Overlay services
│   │   │   ├── res/
│   │   │   │   ├── anim/               # Opt-in custom XML animations for Ultra Lite Mode
│   │   │   │   ├── drawable/           # Vector icons, banners & flat Ultra Lite selectors
│   │   │   │   ├── layout/             # Flat single-level XML layouts for Ultra Lite Views
│   │   │   │   └── values/             # Themes, strings & styles
│   │   │   └── AndroidManifest.xml
│   │   ├── test/java/                  # Local JVM & Robolectric unit tests
│   │   └── androidTest/java/           # Instrumented Android tests
│   ├── proguard-rules.pro              # R8 keep/dontwarn rules (smbj, mbassy, BouncyCastle, WebView)
│   └── build.gradle.kts                # App module configuration
├── assets/                             # Repository badges (release-badge.svg) & screenshots
├── fastlane/                           # Store metadata & per-version changelogs (changelogs/*.txt)
├── gradle/                             # Gradle wrapper & libs.versions.toml version catalog
├── public/                             # Public web assets
├── AI_SYSTEM.md                        # Deep-dive AI Router, Free APIs & Autonomous Agent docs
├── CONTRIBUTING.md                     # Contribution guidelines
├── SECURITY.md                         # Security policy & reporting instructions
├── build.gradle.kts                    # Project-level Gradle configuration
├── settings.gradle.kts                 # Gradle module settings
├── LICENSE                             # GNU GPL v3.0
└── README.md
```

Main source areas (`app/src/main/java/com/frosty-sys/`):

* **Activities & Services (root):** `MainActivity.kt` (zero-Compose routing into Ultra Lite when enabled), `RnaAiActivity.kt`, `RnaAssistantOverlayActivity.kt`, `RnaQuickOverlayActivity.kt`, `WebContainerActivity.kt`, `RnaHomeInterceptorService.kt`, `RnaMediaNotificationListenerService.kt`, `RnaTvInputMethodService.kt`, `RnaTvKeyboardActivity.kt`, `RnaAdbToolsActivity.kt`, `RnaFileExplorerActivity.kt`, `RnaScreenRecorderManager.kt`, `PackageInstallerActivity.kt`, `RnaBootAndUpdateReceiver.kt`.
* **`runtime/` (Sandboxed Web & Wasm Engine):** `RnaAppManifest.kt`, `RnaAssetServer.kt` (`WebViewAssetLoader` + `application/wasm`), `RnaCapabilityBridge.kt`, `RnaAppProfilesAndKeys.kt`, `RnaRuntimeInputController.kt`, `RnaWebViewDpadHelper.kt`, `RnaSpatialNavScript.kt`, `RnaSandboxRuntimeUi.kt`.
* **`data/`:** Room database (`RnaDatabase.kt`), `RnaAppDao.kt`, `RnaAppEntity.kt`, `TvAppCustomEntity.kt`, `RnaRepository.kt`, and `model/RnaApp.kt`.
* **`ui/tv/` (Core TV Ecosystem):**
  * **Launchers & Ultra Lite:** `GoogleTvLauncherScreen.kt`, `UltraLiteLauncherActivity.kt` (pure native Android Views), `UltraIconLoader.kt`, `UltraLiteTvUi.kt`, `UltraLiteAppScreens.kt`, `TvPerformanceMode.kt`, `TvControlPanelDialog.kt`, `TvHomeWidgets.kt`, `TvContinueWatchingShelf.kt`, `TvSmartRecommendations.kt`, `TvInputSourceManager.kt`, `RnaHelpTvAppScreen.kt`.
  * **Browser:** `TvBrowserTab.kt`, `TvBrowserAdBlocker.kt`, `TvBrowserTabsAndPip.kt`, `TvBrowserHistoryAndPrivate.kt`.
  * **AI & Automation:** `RnaFreeAiRouter.kt`, `RnaAutonomousAgent.kt`, `RnaAiToolsEngine.kt`, `RnaAiTvAppScreen.kt`, `RnaAiManagerDialog.kt`, `RnaAiManagerPrefsAndPrompts.kt`, `RnaAiApiDialogs.kt`, `RnaAdbAiAssistant.kt`, `RnaTriggersAndMacros.kt`, `TvVoiceAssistantOverlay.kt` (see [AI_SYSTEM.md](AI_SYSTEM.md)).
  * **Files, Network Shares & APK Tools:** `RnaFileExplorerScreen.kt`, `RnaNetworkShareEngine.kt`, `RnaNetworkShareUi.kt`, `MkvSubtitleParser.kt`, `RnaApkEditorEngine.kt`.
  * **Cross-Device & Web Companion:** `RnaControllerNetworkBridge.kt`, `RnaWebCompanionServer.kt`, `RnaQrCodeGenerator.kt`, `TvDevicesDrawer.kt`.
  * **System, Security, Wallpapers & Updates:** `RnaAdbEngine.kt`, `RnaAdbTvAppScreen.kt`, `TvResourceOptimizer.kt`, `TvScreenTimeAndDisplay.kt`, `TvMediaSessionMonitor.kt`, `TvKeyRemapperScreen.kt`, `TvKeyLinksEditorOverlay.kt`, `TvParentalControlsEngine.kt`, `TvProfileManager.kt`, `TvBackupRestoreEngine.kt`, `RnaWallpaperRepository.kt`, `RnaWallpaperGalleryDialog.kt`, `TvWallpapersAndShapesEngine.kt`, `TvSlideshowManager.kt`, `TvUpdatesDrawer.kt`, `RnaUpdateManager.kt`, `RnaMarkdownText.kt`, `RnaSandboxHubScreen.kt`, `TvRnaStudioScreen.kt`.
* **`ui/tabs/`:** `MobileCompanionScreen.kt`, `MobileSyncAndBackupWindows.kt`, `RnaPhoneControllerScreen.kt`, `RnaPhoneRemoteExtensions.kt`, `MobileAdbScreen.kt`, `HomeScreen.kt`, `ManageScreen.kt`, `MoreScreen.kt`.
* **`ui/theme/` & `ui/wizard/`:** `Theme.kt`, `Color.kt`, `Type.kt`, `AppFontManager.kt`, `AppFontPickerDialog.kt`, `AppCreationWizardDialog.kt`, `LogoBuilderComponents.kt`.
* **`util/`:** `RnaPackageEngine.kt`, `TvWatchNextHelper.kt`, `ShortcutHelper.kt`, `StarterApps.kt`, `AppCheckHelper.kt`.

---

## 🛠️ Troubleshooting

### RNA. TV does not replace the stock launcher

Enable RNA. TV in the device’s Accessibility settings, grant overlay and usage-access permissions, and select RNA. TV under **Settings → Apps → Default apps → Home app** if supported.

### Home or Back does not work correctly

Check that **RNA. Home Interceptor Service** is enabled. TV manufacturers and third-party remotes may use custom intercept rules, so test the exact remote and Android TV build in use.

### The APK cannot be installed

* Verify that the APK came from the official [RNA. TV releases page](https://github.com/frosty-sys/rnatv/releases).
* Enable installation from unknown sources for the selected file manager.
* Remove an incompatible older package if the package signature or application ID changed.
* Check that the device has sufficient free storage.

### UI or video playback is slow

Enable **Ultra Lite Mode** (pure native Android Views with zero Compose overhead) or **Performance Mode**, close unused apps, and test while the TV is connected to a stable network. Live wallpapers and heavy overlays can increase memory usage.

### Remote navigation does not reach a control

Use only the D-Pad and report the screen, device model, Android version, and remote type in an issue.

---

## ↩️ Restoring the Stock Launcher

To return to the original launcher:

1. Open **Control Panel**.
2. Find the current home/launcher settings.
3. Toggle **`set RNA. TV as default launcher`** off.
4. Disable the RNA. TV Accessibility service if it is no longer needed.
5. Uninstall RNA. TV only if you no longer want to keep it installed.

Exact menu names vary by Android TV manufacturer.

---

## 🤝 Contributing

Contributions, bug reports, feature requests, documentation fixes, and test improvements are welcome.

Before opening a pull request:

1. Read [CONTRIBUTING.md](CONTRIBUTING.md).
2. Search existing [issues](https://github.com/frosty-sys/rnatv/issues).
3. Keep changes focused and atomic.
4. Follow D-Pad-first and low-memory TV UX practices.
5. Never commit API keys, passwords, keystores, or personal data.
6. Test on an Android TV or Google TV device or emulator.

Development discussions and bug reports can be opened through the repository:

* [Report a bug](https://github.com/frosty-sys/rnatv/issues/new)
* [Request a feature](https://github.com/frosty-sys/rnatv/issues/new)
* [View open pull requests](https://github.com/frosty-sys/rnatv/pulls)

---

## ⚖️ License & Open Source

RNA. TV is licensed under the **GNU General Public License v3.0 (GPL-3.0)**.

Profiles, browser sessions, preferences, and supported local app data are designed to remain on the device. Third-party network services used by browsing or AI features are governed by their own privacy policies.

See [LICENSE](LICENSE) for the complete license text.
