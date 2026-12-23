# 🚀✨ RNA. TV — v4.1.6 "RNA Plugin Redesign, About Screens & Help Center" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.1.6 redesigns the pure-Java RNA Plugin failsafe launcher to match RNA. TV's dark glass UI (Home & Apps tabs, bundled wallpaper, circular Favorites dock, Setup Wizard, live clock, Android Settings, and About popup), adds a full-screen About page at the end of Functions in both Standard and Ultra Lite modes, fixes Favorites app-moving focus by anchoring the moving tile near the third slot with faster saves, and ships a new 33-page searchable Help Center with `documentation.md` and dedicated Plugin APK download buttons.**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.1.6-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.6/RNA-v4.1.6-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.01-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.6/RNA-Plugin-v0.01-github.apk) | Optional pure-Java failsafe HOME launcher |
| 📂 **Source Code Archive** | [`RNA-v4.1.6.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.6/RNA-v4.1.6.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.6/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.6/RNA-v4.1.6-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.6/RNA-Plugin-v0.01-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.1.6/RNA-v4.1.6.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.1.6/SHA256SUMS.txt)**

Verify downloads locally:
```bash
sha256sum -c SHA256SUMS.txt
```

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🛡️ **RNA Plugin Redesign** | Pure-Java, zero-dependency failsafe launcher matching RNA. TV's dark glass UI with Home & Apps tabs, bundled wallpaper, circular Favorites dock, live clock, Settings, and About popup | Plugin (`v0.01`) |
| ℹ️ **Full-Screen About** | New About screen at the very end of Functions with creator info (`frosty-sys`), website/GitHub/Releases/Help/Issues/Security links, architecture, open-source libraries, and GPL-3.0 license | Standard / Ultra Lite |
| ⭐ **Favorites Move Fix** | Anchors the moving app tile near the 3rd visible slot so neighboring tiles scroll past instead of losing focus; saves only the swapped index range | Standard / Ultra Lite |
| 📚 **Help Center & Website** | 33-page searchable Help site (`website/help/`), unified `documentation.md` with Copy/Download for AI agents, and dedicated Plugin icon download button next to Download APK | Website / Docs |

---

## 🎉 What's New in v4.1.6

### 🛡️ Pure-Java RNA Plugin UI Overhaul (`v0.01`)
- **RNA. TV Dark Glass Styling**: Rebuilt the legacy XML interface in lightweight, zero-dependency pure Java matching RNA. TV's colors, capsules, circular icons, focus states, and bundled dark wallpaper (`bg_wallpaper.jpg`).
- **Focused Navigation**: Keeps strictly **Home** and **Apps** tabs only (no profiles, browser, or AI overhead) alongside a live clock, **About** button, and **Settings** button opening Android Settings.
- **Circular Favorites Dock**: Always keeps **Restore RNA** pinned first while letting you pin additional apps, move left/right, remove, open App Info, or toggle Recovery actions.
- **Matching Setup Wizard & About Popup**: Updated the 3-step Setup Wizard (`1 / 3`–`3 / 3`) and added an About popup listing `frosty-sys` / `FrostySYS`, project links, architecture details, and GPL-3.0 licensing.
- **Recovery Preserved**: Retains synchronous `SharedPreferences.commit()` crash-loop protection (`< 6000 ms` bounce-back / `> 15000 ms` reset) and the built-in emergency TCP ADB console.

### ℹ️ Full-Screen About Function in RNA. TV
- **Accessible Everywhere**: Added **About** at the end of **Control Panel → Functions** in both **Standard** and **Ultra Lite** modes.
- **Complete Project Info**: Shows version metadata, creator (`frosty-sys` / `FrostySYS`), clickable links (Website, GitHub, Releases, Help Center, Issues, Security Policy), architecture notes, open-source libraries, and GPL-3.0 license text.

### 📚 Help Center, `documentation.md` & Plugin Download Button
- **Dedicated Plugin Icon Button**: Added a compact Plugin SVG download button directly beside **Download APK** on the website hero and release card, synced separately via `update/plugin.txt` and GitHub Releases assets so main RNA APK downloads stay strictly separated.
- **33-Page Searchable Help Center**: New `website/help/` site sharing the main website's light/dark theme with sidebar navigation, instant client-side search, GitHub Issues buttons, and **More Help & Full Documentation** under FAQ.
- **AI Agent Manual (`documentation.md`)**: Compiled unified Markdown manual at repo root and `website/help/documentation.md` with one-click **Copy** and **Download** buttons on the Help Center.

---

## 🛠️ Fixes, Stability & Performance

- **Favorites Reordering Anchoring**: Moving an app in Favorites on both Standard and Ultra Lite Home screens now anchors the moving tile near slot `2` (3rd visible item) in single-row mode and column `2` in two-row mode so neighbors scroll past smoothly without losing focus.
- **Faster Favorites Persistence**: `moveAppInList` now updates storage only for the swapped range (`minIdx..maxIdx`) instead of rewriting every app on every D-Pad press, preventing lag on low-RAM TVs.
- **Ultra Lite About Icon Fix**: Added the missing `Icons.Default.Info` import for the Ultra Lite About function tile.

---

## 💡 Quick Start Tips

1. **Open About in RNA. TV**: Go to `Control Panel → Functions` and scroll to the very last tile (**About**).
2. **Download RNA Plugin from the Website**: Click the small **Plugin icon button** directly beside **Download APK** — or install from TV via `Control Panel → Functions → Updates → More Apps → RNA Plugin`.
3. **Explore the Help Center**: Visit `help/index.html` on the website, press `/` to search across all 32 guides, or click **Copy documentation.md** for AI assistants.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `RNA. TV v4.1.6` (`versionCode 416`) • `RNA Plugin v0.01` (`versionCode 1`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
