# 🚀 RNA. TV — v3.8.2 Update

## 📦 Downloads

- 📱 **[Download Release APK (`RNA-v3.8.2-github.apk`)](https://github.com/frosty-sys/rnatv/releases/download/v3.8.2/RNA-v3.8.2-github.apk)** *(Supports in-app auto updates)*
- 📂 **[Download Source Code (`RNA-v3.8.2.source-code.zip`)](https://github.com/frosty-sys/rnatv/releases/download/v3.8.2/RNA-v3.8.2.source-code.zip)**

---

## ✨ What's New

### 🎮 Redesigned Landscape Controllers, Larger PSP Analog & Proportional Diagonal Pulsing
- **Modernized Obsidian Glass Controller UI**: Completely redesigned the landscape **Xbox Controller**, **PPSSPP Xbox**, and **PSP Handheld** layouts to match RNA TV's modern dark glass aesthetic with responsive `BoxWithConstraints` + cutout-safe sizing so buttons never clip off-screen on any phone.
- **Significantly Larger PSP Analog Stick**: Enlarged the knurled PSP analog nub (`112dp–154dp` adaptive scaling) for comfortable thumb control without crowding the D-Pad or face buttons.
- **Optional Proportional PSP Analog Mode**: Added a **`Proportional PSP Analog`** toggle in Mobile Settings (off by default). When enabled in PPSSPP/PSP mode, leaning diagonally holds the dominant axis solid while proportionally pulsing the secondary axis using a low-latency 18ms Bresenham PWM loop for smooth angled steering and movement.

### 📡 Real Hardware Button Signals for Normal TV Remote
- **True `VIRTUAL_KEYBOARD` / `DPAD` Key Injection**: Upgraded normal TV Remote buttons (D-Pad, OK/Select, Media keys) to emit genuine `KeyEvent` taps via `RnaTvInputMethodService` first before falling back to Accessibility actions—fixing navigation and playback responsiveness inside YouTube TV and other external Android TV apps without double-firing swipes.

### ✨ Sleek Compact TV Voice AI Bar (With Ambient Glow) & Instant Mic Start
- **Compact Floating TV AI Dock**: Replaced the oversized voice sheet with a sleek, compact floating bottom TV AI bar that keeps TV content visible while preserving the signature animated multi-color ambient glow around the bar (automatically flattened in Performance Mode).
- **Fixed First-Tap Microphone Hang**: Eliminated the `"Starting microphone..."` freeze in both the TV Voice AI bar and the RNA AI app by guarding idle `SpeechRecognizer.cancel()` calls and adding automatic single-retry recovery when Google STT reports busy/client errors or stalls.

### 🤖 Autonomous Agent Stability & Cross-App Control Fixes
- **Fixed Overlay Flashing / Disappearing Loop**: Prevented the Agent's own system overlay window events from overwriting the active foreground app package, keeping the Agent HUD rock-steady over external apps.
- **Non-Blocking Pass-Through Overlay**: Applied `FLAG_NOT_TOUCHABLE` to the full-screen Agent overlay when keyboard input is hidden so Agent taps and gestures pass directly through to YouTube and other external apps instead of being swallowed by the overlay.
- **Reliable Cross-App Agent Actions**: Wired Agent D-Pad, OK, media, and typing actions through real IME key/text injection first before Accessibility fallback, and removed redundant 500ms overlay refresh spam during reasoning ticks.

### 🛠️ Release Build Pipeline V3
- **Universal Signed Release Workflow**: Added **`Create and build signed apks and code V3`** (`build.yml`), dynamically reading the version from `app/build.gradle.kts`, building universal signed GitHub & F-Droid APKs with full R8 shrinking/minification, packaging the source code zip, and attaching `RNA-v3.8.2-github.apk` + `RNA-v3.8.2.source-code.zip` directly to GitHub Releases.

---

## 📋 Upgrade Notes
- **Existing GitHub Build Users**: Install directly over your existing RNA. TV installation (or update via the in-app **Updates** drawer)—all settings, paired remotes, triggers, fonts, and AI configurations are preserved.
- **Proportional PSP Analog**: Enable anytime in **Mobile Settings → Proportional PSP Analog**.
