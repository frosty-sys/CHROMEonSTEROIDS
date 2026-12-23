<!--
  RNA. TV Release Notes Template (Standard Format — v4.0+)
  Save new release notes in: app/releases/RELEASE_NOTES_v<VERSION>.md
  Rules for authors & AI:
    1. Keep the headline celebratory with emojis and write a concise 1-3 sentence release summary inside `<!-- SUMMARY_START -->` and `<!-- SUMMARY_END -->` tags covering ALL main changes (this exact block powers compact update notifications and cards on TV, mobile, and web — never relies on splitting at the first period).
    2. Include a compact "At a Glance" highlight table summarizing the biggest wins.
    3. Give every major feature its own `### <emoji> Section Title` with detailed, practical
       sub-bullets explaining WHAT it does, HOW to access/use it, and Standard/Ultra parity.
    4. Never compress an entire release into 5-6 bare one-liners.
    5. Include dedicated sections for Bug Fixes & Polish, Performance & Build Notes,
       Downloads, Quick Start / Setup Tips (when new workflows are introduced), and Upgrade Notes.
    6. Keep every claim strictly accurate to the actual code shipped in this version.
    7. Match release download asset names (`RNA-v<VERSION>-github.apk`, `RNA-Plugin-v<PLUGIN_VERSION>-github.apk`, `RNA-v<VERSION>.source-code.zip`, `SHA256SUMS.txt`), update `website/update/plugin.txt` if the plugin version changed, and update `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
-->

# 🚀✨ RNA. TV — v<VERSION> "<CODENAME / THEME>" Release

<!-- SUMMARY_START -->
> **<Short 1-3 sentence summary covering all main changes in this release. Shown verbatim in compact update notifications and cards until the user taps See all.>**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v<VERSION>-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v<VERSION>/RNA-v<VERSION>-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v<PLUGIN_VERSION>-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v<VERSION>/RNA-Plugin-v<PLUGIN_VERSION>-github.apk) | Optional pure-Java failsafe HOME launcher |
| 📂 **Source Code Archive** | [`RNA-v<VERSION>.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v<VERSION>/RNA-v<VERSION>.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v<VERSION>/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v<VERSION>/RNA-v<VERSION>-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v<VERSION>/RNA-Plugin-v<PLUGIN_VERSION>-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v<VERSION>/RNA-v<VERSION>.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v<VERSION>/SHA256SUMS.txt)**

Verify downloads locally:
```bash
sha256sum -c SHA256SUMS.txt
```

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| <emoji> **<Area>** | <Short punchy summary> | <Standard / Ultra / Mobile / Web> |
| <emoji> **<Area>** | <Short punchy summary> | <Standard / Ultra / Mobile / Web> |

---

## 🎉 What's New in v<VERSION>

### <emoji> <Feature Category 1>
<Optional 1-sentence intro setting the context.>
- **<Highlight Name>**: <Clear explanation of what it does, where to find it, and why it's awesome.>
- **<Highlight Name>**: <Details, edge cases handled, limits, or mode support.>

### <emoji> <Feature Category 2>
- **<Highlight Name>**: <Clear explanation and user benefit.>

---

## 🛠️ Fixes, Stability & Performance

- **<Bug/Fix Name>**: <What was broken, root cause if helpful, and how it behaves now.>
- **<Build/R8/RAM Improvement>**: <Concrete improvement to speed, size, memory, or reliability.>

---

## 💡 Quick Start Tips

1. **<New Workflow 1>**: <Exact navigation path, e.g., `Devices & Controllers → RNA Controller → Scan QR`.>
2. **<New Workflow 2>**: <Exact navigation path and quick tip.>

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `RNA. TV v<VERSION>` (`versionCode <VERSION_CODE>`) • `RNA Plugin v<PLUGIN_VERSION>` (`versionCode <PLUGIN_VERSION_CODE>`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
