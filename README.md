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

- **Ad-Free Google TV Launcher:** Clean, lightning-fast home screen with customizable single-row or two-row app docks, optional Recent Apps history, Home widgets, Now Playing card, optional YouTube search bar, and instant app launching.
- **Zero-Compose Native Android View Ultra Lite Mode:** Completely bypasses Jetpack Compose on older or low-RAM TVs via `UltraLiteLauncherActivity` using fixed-size recycled `RecyclerView`s, flat solid single-level layouts, downsampled `RGB_565` lazy icons (`UltraIconLoader`), zero animations/ripples/shadows by default, and an optional **Full Animations (Custom XML)** toggle in Ultra Settings.
- **Unified Continue Watching & HDMI Input Switcher:** Optional Home shelf *(OFF by default)* combining paused Media Sessions, local File Explorer & SMB/WebDAV video resume positions, and closed Floating PiP streams alongside one-click HDMI/AV/Tuner switching with custom port names and icons.
- **QR-Scannable Local Web Companion (No App Install Needed):** Built-in HTTP + WebSocket server (`RnaWebCompanionServer`, port `49215`) serving a pure HTML/CSS/JS 1:1 mirror of the mobile companion — pair instantly by scanning the TV QR code for Remote, Touchpad Air-Mouse, Clip Beam, Xbox/PPSSPP/PSP Gamepads, Tools/ADB Bridge Workspace, and direct APK downloads.
- **Upgraded RNA. Browser:** Full-featured TV browser with built-in **Ad, Tracker & Cookie-Banner Blocker** (`TvBrowserAdBlocker`), **6-Tab Manager & Session Restore**, **Floating PiP Mini-WebView**, bookmarks/history/private mode, Desktop/Mobile UA switching, virtual mouse, zoom, HTML5 fullscreen video, downloads, on-screen D-Pad keyboard, and one-tap website-to-RNA-app conversion.
- **SMB2/SMB3 & WebDAV Network Shares + File Explorer:** Browse NAS shares (`\\192.168.x.x`), stream MKV/MP4 videos through a local HTTP Range seeking proxy with **MKV Subtitle Parsing**, manage local files, extract/install APKs, and resume playback positions.
- **RNA. AI Assistant, Agentic Control & Visual Triggers:** Full-screen AI assistant with keyless free-tier routing + optional BYOK Gemini (`gemini-3.5-flash-lite` default), autonomous D-Pad/screenshot/shell actions, local chat history, and plain-English **AI Visual Triggers & Routines** builder (see [AI_SYSTEM.md](AI_SYSTEM.md)).
- **Smart Time-of-Day Picks & Persistent Screen Time:** Optional Home recommendations driven by local usage habits, persistent reboot-safe Screen Time ledger, and per-app daily time limits.
- **Startup App Blocker & Scheduled Auto-RAM Trim:** Keep low-RAM TVs snappy with automatic background cleanup, boot-time package blocking, and one-tap RAM trimming via `TvResourceOptimizer`.
- **Phone Companion & Cross-Device Tools:** Native Android phone UI with **Touchpad Air-Mouse** (two-finger scroll), **Clipboard Sync & Instant Link Beam**, **Phone Mic Voice Dictation**, **Bi-Directional Find My TV / Phone**, Xbox & PSP/PPSSPP gamepads, and ADB Tools + Screen Recorder.
- **Remote Button Remapper & Custom Key Links:** Assign single, double, triple, and long presses on any TV remote key to apps, AI, Recent Apps, Quick Taskbar, macros, or HDMI inputs.
- **43+ Bundled 4K Wallpapers, Live Wallpapers & Custom Fonts:** Switch between static 4K presets, photo slideshows, custom images, native video live wallpapers, 19 app icon shapes, custom display DPI, and bundled fonts.
- **Multi-User Offline Profiles, Parental Controls & Backup/Restore:** Separate profiles with offline preset avatars or custom photos, optional isolated browser data, PIN-locked parent/child controls, and full local backup/restore.
- **Built-In Keyboard IME, Screen Recorder & In-App Updates:** Custom D-Pad TV keyboard (`RnaTvInputMethodService`), MediaProjection MP4 screen recording, and GitHub release auto-updater.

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
1. Download the latest RNA. TV installation APK (`RNA-v4.1.0-github.apk`) on your phone from the [Latest Release](https://github.com/frosty-sys/rnatv/releases/latest) page.
2. Open **Send Files to TV** on both your TV (select **Receive**) and your phone (select **Send**).
3. Select the downloaded `RNA-v4.1.0-github.apk` file on your phone and choose your TV to transfer the file wirelessly over your local Wi-Fi network.

#### Step 3: Install the App on Your TV
1. On your TV, open your file manager (or the File Explorer inside SFTV / Downloads).
2. Click on the transferred `RNA-v4.1.0-github.apk` file.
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
adb install RNA-v4.1.0-github.apk

```

If RNA. TV is already installed, update it with:

```bash
adb install -r RNA-v4.1.0-github.apk

```

---

## 📱 Pairing RNA. Controller

To use your phone as a remote or gamepad bridge over local Wi-Fi:

1. Ensure both your TV and phone are connected to the same local Wi-Fi network.
2. Install the **same RNA-v4.1.0-github.apk** on your phone (it automatically adapts to a dedicated mobile UI).
3. On your TV, open **RNA. Controller** from the **Control Panel → Functions** tab.
4. On your phone, open the **RNA.** app, tap the **Remote** button, and enter either the **4-digit pairing code** or the **TV IP address** displayed on the TV screen.

### Option B: Zero-Install Local Web Companion (QR Code)

1. Ensure your TV and phone/tablet are on the same local Wi-Fi network.
2. Open **Devices & Controllers → RNA Controller** on your TV.
3. Scan the on-screen QR code with your phone camera to open the full 1:1 Web Companion (`http://<tv-ip>:49215/?pin=XXXX`) directly in your browser — with Remote, Air-Mouse, Gamepads, Tools, TV Bridge ADB, and an **Install** tab to download `RNA-v4.1.0.apk`.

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

Open **Controls** in the top bar to access:

* **YT Search Widget**
* **Startup Wallpaper Splash Screen**
* **Performance Mode**
* **Sleep timers**
* **Blue-light warmth filters**
* **Voice assistant settings**
* **Remote Remapper**
* **Updates**

The Updates section (`Control Panel > Functions > Updates`) can download and install new GitHub releases directly on the device. The **Remapper** in the Functions tab lets you quickly customize your remote buttons.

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
├── app/
│   ├── metadata/                       # Store metadata and listing assets
│   ├── releases/                       # Release notes archive (RELEASE_NOTES_v*.md) & TEMPLATE.md
│   ├── src/
│   │   ├── main/
│   │   │   ├── assets/
│   │   │   │   ├── web_companion/      # Pure HTML/CSS/JS QR-scannable Local Web Companion
│   │   │   │   └── ...                 # Bundled 4K wallpapers, live wallpapers, avatars & fonts
│   │   │   ├── java/com/frosty-sys/
│   │   │   │   ├── data/               # Room database, DAOs, entities & repositories
│   │   │   │   ├── ui/
│   │   │   │   │   ├── tabs/           # Mobile companion, Phone Controller & Mobile ADB/Tools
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
* **`data/`:** Room database (`RnaDatabase.kt`), `RnaAppDao.kt`, `RnaAppEntity.kt`, `TvAppCustomEntity.kt`, `RnaRepository.kt`, and `model/RnaApp.kt`.
* **`ui/tv/` (Core TV Ecosystem):**
  * **Launchers & Ultra Lite:** `GoogleTvLauncherScreen.kt`, `UltraLiteLauncherActivity.kt` (pure native Android Views), `UltraIconLoader.kt`, `UltraLiteTvUi.kt`, `UltraLiteAppScreens.kt`, `TvPerformanceMode.kt`, `TvControlPanelDialog.kt`, `TvHomeWidgets.kt`, `TvContinueWatchingShelf.kt`, `TvSmartRecommendations.kt`, `TvInputSourceManager.kt`.
  * **Browser:** `TvBrowserTab.kt`, `TvBrowserAdBlocker.kt`, `TvBrowserTabsAndPip.kt`, `TvBrowserHistoryAndPrivate.kt`.
  * **AI & Automation:** `RnaFreeAiRouter.kt`, `RnaAutonomousAgent.kt`, `RnaAiToolsEngine.kt`, `RnaAiTvAppScreen.kt`, `RnaAdbAiAssistant.kt`, `RnaTriggersAndMacros.kt`, `TvVoiceAssistantOverlay.kt` (see [AI_SYSTEM.md](AI_SYSTEM.md)).
  * **Files & Network Shares:** `RnaFileExplorerScreen.kt`, `RnaNetworkShareEngine.kt`, `RnaNetworkShareUi.kt`, `MkvSubtitleParser.kt`, `RnaApkEditorEngine.kt`.
  * **Cross-Device & Web Companion:** `RnaControllerNetworkBridge.kt`, `RnaWebCompanionServer.kt`, `RnaQrCodeGenerator.kt`, `TvDevicesDrawer.kt`.
  * **System, Security & Media:** `RnaAdbEngine.kt`, `RnaAdbTvAppScreen.kt`, `TvResourceOptimizer.kt`, `TvScreenTimeAndDisplay.kt`, `TvMediaSessionMonitor.kt`, `TvKeyRemapperScreen.kt`, `TvKeyLinksEditorOverlay.kt`, `TvParentalControlsEngine.kt`, `TvProfileManager.kt`, `TvBackupRestoreEngine.kt`, `TvWallpapersAndShapesEngine.kt`, `TvSlideshowManager.kt`, `TvUpdatesDrawer.kt`, `RnaUpdateManager.kt`, `TvRnaStudioScreen.kt`.
* **`ui/tabs/`:** `MobileCompanionScreen.kt`, `RnaPhoneControllerScreen.kt`, `RnaPhoneRemoteExtensions.kt`, `MobileAdbScreen.kt`, `HomeScreen.kt`, `ManageScreen.kt`, `MoreScreen.kt`.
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
