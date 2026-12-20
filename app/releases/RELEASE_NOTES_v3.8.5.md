# 🚀 RNA. TV — v3.8.5 Release

## 📦 Downloads

- 📱 **[Download Release APK (`RNA-v3.8.5-github.apk`)](https://github.com/frosty-sys/rnatv/releases/download/v3.8.5/RNA-v3.8.5-github.apk)** *(Supports in-app auto updates)*
- 📂 **[Download Source Code (`RNA-v3.8.5.source-code.zip`)](https://github.com/frosty-sys/rnatv/releases/download/v3.8.5/RNA-v3.8.5.source-code.zip)**

---

## ✨ What's New

### 🎙️ Instant Early Google STT Initialization for RNA AI
- **Pre-Warmed Google Speech Recognition**: Restored early Google `SpeechRecognizer` pre-warming (`RnaGoogleSttController`) at launcher and AI launch so pressing the mic button in the TV Voice AI overlay or RNA AI app starts listening immediately without stalling on "Starting microphone".
- **Persistent Warm Recognizer Reuse**: Keeps the Google recognition service warm between turns instead of tearing down and re-binding on every prompt.

### 🎬 MKV Embedded Subtitles & Instant Video HUD Hide
- **Fast Progressive MKV In-File Subtitles**: Fixed the startup race condition between Android `MediaPlayer` and the native EBML MKV subtitle parser, cut random-access disk I/O read amplification by 16× with a 4 KB seek buffer, added support for laced blocks, chained `SeekHead` tables, and large track numbers, and enabled progressive cue streaming so embedded `.mkv` subtitles (`S_TEXT/UTF8`, `S_TEXT/ASS`, `S_TEXT/SSA`, `S_TEXT/WEBVTT`) appear almost immediately even on multi-GB movies.
- **Clear Bitmap Subtitle Notice**: Detects image-based PGS/VobSub tracks in `.mkv` containers and notifies the user clearly in the Subtitles menu.
- **Instant "Hide" HUD Button**: Replaced the **Open with** button in the built-in video player with a **Hide** button that dismisses the player HUD immediately without waiting 10 seconds, while keeping D-Pad focus trapped cleanly for instant wake.

### 🟢 Crisp Play Store Icon for Non-Rectangle Shapes
- **Custom Play Store Artwork on White Canvas**: Whenever any app icon shape other than **Rectangle** is active (Circle, Squircle, Hexagon, Shield, Leaf, etc.) in both Standard and Ultra Mode, Google Play Store (`com.android.vending`) now renders a clean, properly proportioned Play Store icon centered on a pure white background instead of a cropped or distorted system icon.

### ⚙️ Automated GitHub Release Asset Verification & Gradle Caching
- **Automatic Missing Release Asset Attachment**: Updated `.github/workflows/build.yml` to automatically inspect the newest published GitHub Release and attach the Release APK and/or source-code zip if either or both are missing.
- **Faster CI Builds with Gradle Caching**: Enabled `gradle/actions/setup-gradle` caching and `--build-cache` in `build.yml`.

---

## 📋 Upgrade Notes
- **Direct Update**: Install over your existing RNA. TV installation or update directly via the in-app **Updates** drawer. All saved chats, paired remotes, triggers, fonts, and custom launcher layouts are fully preserved.
