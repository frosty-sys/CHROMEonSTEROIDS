# 🚀🎉 RNA. TV — v4.0 "The Connected Living Room" Major Release

> **Welcome to RNA. TV v4.0 — our biggest milestone release yet! ✨ Scan a QR code to control your entire TV straight from any phone browser with zero app install, resume anything from a unified Continue Watching & HDMI shelf, browse faster with built-in Adblock, Multi-Tabs & floating PiP, stream straight from your NAS over SMB/WebDAV, and automate your TV with plain-English AI Triggers.**

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.0-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0/RNA-v4.0-github.apk) | Supports in-app auto updates |
| 🛍️ **F-Droid Release APK** | [`RNA-v4.0-fdroid.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.0/RNA-v4.0-fdroid.apk) | Built for F-Droid distribution |
| 📂 **Source Code Archive** | [`RNA-v4.0.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.0/RNA-v4.0.source-code.zip) | Full v4.0 repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Feature | Where It Works |
| :--- | :--- | :--- |
| 🌐 **Web Companion** | QR-scannable 1:1 browser remote, gamepad, Tools/ADB & APK installer | Any Phone/Tablet Browser (Wi-Fi) |
| 📺 **Home Shelf** | Unified **Continue Watching** + **Live HDMI Input Switcher** | Standard & Ultra TV Modes |
| 🛡️ **RNA. Browser** | Ad/Tracker/Cookie Blocker, **6-Tab Manager** & **Floating PiP** | Standard & Ultra TV Modes |
| 💾 **File Explorer** | **SMB2/SMB3 & WebDAV** network shares with local HTTP Range streaming | Standard & Ultra TV Modes |
| 🤖 **AI Automation** | Plain-English **AI Visual Triggers** (Gemini 3.5 Flash Lite) & Smart Picks | Standard TV Mode |
| ⏱️ **System Care** | Persistent **Screen Time**, **Startup App Blocker** & **Auto-RAM Trim** | Control Panel (TV) |
| 📱 **Phone Companion** | **Touchpad Air-Mouse**, **Clipboard Beam**, **Mic Dictation** & **Find TV/Phone** | Android Phone & Web |
| 🏗️ **Release Builds** | Full **R8 Shrinking** fix (`smbj`, `mbassy`, BouncyCastle & WebView bridges) | GitHub Actions CI |

---

## 🎉 What's New in v4.0

### 🌐📲 QR-Scannable Local Web Companion (No App Install Needed!)
Never scramble to install a companion APK just to type a password, navigate a TV menu, or grab a screenshot — **RNA. TV v4.0 hosts its own full Web Companion right on your TV over local Wi-Fi (port `49215`)!**
- **📷 Instant QR Code Pairing**: Open **Devices & Controllers → RNA Controller** on your TV to see a crisp, custom-encoded QR code (`http://<tv-ip>:49215/?pin=XXXX`), complete with a **full-screen zoom dialog** and Player 1 / Player 2 slot switcher.
- **🎨 1:1 Native Mobile Design (Pure HTML, CSS & JS)**: Rebuilt from the ground up with zero frameworks or heavy bundles so it loads instantly and looks **identical** to the native RNA Mobile app — complete with Dark/Light themes and live custom font loading from your TV's bundled fonts.
- **🎮 Real-Time Remote & Virtual Gamepads over WebSocket**:
  - **Portrait TV Remote**: Circular hold-to-repeat D-Pad, **Touchpad Air-Mouse** (drag, tap, long-press, two-finger scroll), **Clip Beam**, live volume slider, Back/Home/Type/Mic, Utility Dock (Recents, Taskbar, RNA AI, Find TV), and pinned **TV Apps** launcher strip.
  - **Landscape Xbox & PPSSPP/PSP Decks**: Dual analog sticks with deadzone & sensitivity curves, slideable D-Pad, triggers/shoulders, Guide button, automatic portrait-rotation fallback, and quick Xbox ↔ PSP layout switching.
  - **Google AI API Key Beam**: Send your Gemini API key straight to TV from your phone browser (defaulting to **Gemini 3.5 Flash Lite**, with **3.6 Flash** and **4 Hydrogen**).
- **🧰 Full Tools & TV ADB Bridge Workspace**: Open **Tools** right inside the browser to **Send Files** (with live upload progress), **Install APKs**, capture **Screenshots**, record **Screen Video (MP4)** with a live timer, manage TV apps (Launch/Disable/Enable/Force Stop/Clear Cache/Uninstall), chat with the **Markdown ADB AI Agent** or run raw **Shell** commands (with right-side Up/Down scroll arrows!), and connect/disconnect **TV Bridge ADB** *(omits Direct Phone-to-TV ADB, which requires native Android)*.
- **📥 Dedicated `Install` Tab**: Replaces the mobile *Updates* tab so anyone using the Web Companion can download **`RNA-v4.0.apk`** directly from the TV with a live MB/% progress bar, browse Markdown release notes in the **More** modal, or jump straight to F-Droid on F-Droid builds.

---

### 📺🍿 Unified "Continue Watching" & Live HDMI Input Switcher Shelf
Your Home screen just got way smarter without sacrificing the clean, fast feel you love.
- **▶️ Continue Watching Row Above Apps**: A sleek, dismissible shelf right above Recent Apps & Favorites brings together:
  - Currently paused shows and videos from **Live Media Sessions** with instant resume controls.
  - Local **File Explorer** videos *and* **SMB / WebDAV** network share videos with saved playback timestamps so you pick up on the exact second you left off.
  - Closed **Floating PiP** browser streams saved automatically when you back out of PiP mode.
- **🔌 One-Click HDMI & Hardware Input Switcher**: Switch effortlessly between HDMI 1/2/3, AV, Tuner, or external consoles directly from the Home shelf — complete with **custom port names and icons** so "HDMI 2" becomes your PS5, PC, or Soundbar!
- **⚡ Works Everywhere**: Fully supported in both **Standard Mode** and **Ultra Performance Mode**.

---

### 🛡️🌍 RNA. Browser Upgrade: Adblock, Multi-Tabs & Floating PiP
TV web browsing is finally fast, clean, and multitasking-ready.
- **🚫 Built-In Ad, Tracker & Cookie-Banner Blocker**: Intercepts ad/tracker domains right inside WebView's request pipeline and automatically dismisses annoying TV cookie popups and *"Open in App"* nag overlays — toggleable **globally or per site**, and active in **Ultra Performance Mode** too!
- **🗂️ Multi-Tab Manager (Up to 6 Lightweight Tabs)**: Switch smoothly between up to 6 open pages using a sleek TV tab strip and thumbnail/title cards, with an optional **"Reopen last tabs"** toggle on launch so you never lose a video stream while checking another site.
- **⚠️ Optional Safe-RAM Auto-Kill Toggle**: Need a heavy web page or live stream to stay alive in the background? You can now toggle off Safe-RAM website auto-kill inside Browser Settings *(clearly labeled as dangerous for low-RAM TVs)*.
- **🪟 Floating Picture-in-Picture (PiP) Mini-WebView**: Pin a live sports score, security camera feed, or video player into a corner overlay card while freely navigating the rest of RNA. TV! Hit **Back** to close it, and (if enabled) it lands neatly inside **Continue Watching** for instant recall later.

---

### 💾🌐 SMB2/SMB3 & WebDAV Network Shares in File Explorer
Turn your home NAS, PC shared folder, or self-hosted WebDAV server into a seamless TV media center — no extra apps needed!
- **🔐 Mount & Remember Shares**: Add **SMB2/SMB3** and **WebDAV** shares right inside **File Explorer** (both Standard & Ultra Modes) with saved credentials and quick reconnect.
- **🎬 Local HTTP Range Streaming Proxy**: Videos hosted over SMB or WebDAV stream smoothly straight into the built-in RNA. Video Player via a lightweight local HTTP Range proxy — supporting seeking, MKV subtitles, and automatic **Continue Watching** resume tracking.
- **📥 Browse & Download Anything**: Navigate folders, open media, install APKs, and grab files directly from your network shares over Wi-Fi/Ethernet.

---

### 🤖✨ AI Visual Triggers & Smart Time-of-Day Picks
Automation shouldn't require digging through complex forms.
- **🪄 Plain-English AI Trigger Builder**: Inside **Triggers & Macros**, describe what you want in natural language (e.g., *"When I switch to HDMI 2 at night, trim RAM and lower volume"*), and **Gemini 3.5 Flash Lite** turns it into a ready-to-run automation rule supporting app launches, schedules, HDMI switches, and RAM cleanup actions.
- **🌤️ Smart Time-of-Day Home Picks**: An optional strip on Home dynamically highlights fitting apps and wallpapers for morning, afternoon, evening, or late-night viewing.

---

### ⏱️🧹 Persistent Screen Time, Startup Blocker & Auto-RAM Trim
Keep low-RAM Android TVs feeling snappy week after week.
- **📊 Persistent Screen Time Tracking**: Usage history now survives device reboots cleanly, paired with direct per-app daily time limits for better household and parental management.
- **🚦 Startup App Blocker**: Stop unwanted background apps from bogging down boot time right from the Control Panel.
- **🧹 Scheduled Auto-RAM Trim**: Configure automatic background RAM cleanup schedules alongside the real ADB RAM & Background App Killer so your TV stays cool and responsive.

---

### 📱⚡ Native Phone Companion Cross-Device Upgrades
Your paired Android phone gets four huge quality-of-life upgrades in v4.0:
- **🖱️ Touchpad Air-Mouse**: Smooth cursor glide across your TV with single-tap click, long-press, two-finger vertical scroll, and one-tap **Hide**.
- **📋 Clipboard Sync & Instant Link Beam**: Paste or send any URL, YouTube link, magnet/APK URL, or long password straight from your phone into the TV's focused text box, TV Clipboard, TV Browser, or TV Downloads.
- **🎙️ Phone Mic Voice Dictation**: Speak directly into your phone's microphone (`RECORD_AUDIO`) to dictate searches and messages straight onto your TV without fighting the on-screen keyboard.
- **🔔 Bi-Directional Find My TV / Find My Phone**: Misplaced your phone? Ping it from RNA. TV with an alert tone & vibration alarm. Can't spot which TV is paired? Ring it right from your phone!

---

## 🛠️ Fixes, Stability & Build Improvements

- **🏗️ R8 Shrinking & Release CI Fixed**: Added complete ProGuard/R8 keep and `-dontwarn` rules in `app/proguard-rules.pro` for `smbj`, `net.engio.mbassy` reflective handlers, BouncyCastle crypto providers, and WebView `@JavascriptInterface` bridges — restoring clean minified GitHub & F-Droid release builds in both `build.yml` and `BUILD_TEST.yml`.
- **📐 Zero-Dependency ISO QR Code Matrix Encoder**: Fixed the dark-module preservation and zig-zag data bit placement in `RnaQrCodeGenerator.kt` and verified with dedicated JUnit tests (`RnaQrCodeGeneratorTest`).
- **📂 Organized Release Notes Archive**: All release notes now live neatly inside `app/releases/` alongside a reusable `TEMPLATE.md` format for all future versions.
- **🔁 Thread-Safe WebSocket Lifecycle**: Replaced local `@Volatile` state with `AtomicBoolean` in `RnaWebCompanionServer.kt` for rock-solid concurrent WebSocket gamepad/touchpad sessions.

---

## 💡 Quick Start Tips

1. **Try the New Web Companion**: On TV, open **Devices & Controllers → RNA Controller**, scan the **QR Code** with your phone camera, and start controlling immediately — tap the QR card to zoom full-screen!
2. **Rename Your HDMI Ports**: Customize your TV inputs on the **Continue Watching & Inputs** shelf so consoles and boxes show clear names and icons.
3. **Stream from Your PC / NAS**: Open **File Explorer → Network Shares** to mount an SMB2/SMB3 or WebDAV share and watch movies with instant resume.
4. **Build a Trigger with AI**: Open **Triggers & Macros**, type your routine in plain English, and let **Gemini 3.5 Flash Lite** assemble it for you.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV installation or update straight from the in-app **Updates** drawer (or the new Web Companion **Install** tab!). All saved chats, paired remotes, network shares, parental controls, triggers, bookmarks, custom fonts, and launcher layouts are fully preserved.
- **📱 Version Info**: `v4.0` (`versionCode 400`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Spotted a bug or have a feature idea for v4.1? Open a GitHub issue with your TV model, Android version, and active permissions!
