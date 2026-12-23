# 🚀✨ RNA. TV — v4.1.9 "Clean Architecture, Unified About & Plugin Fix" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.1.9 fixes the RNA Plugin launch bounce-back and false crash-loop trigger (with RNA Plugin v0.04), normalizes source directories from `com/frosty-sys/` to `com/frostysys/`, centralizes all WebView security configuration, deduplicates `documentation.md`, fixes Help Portal navigation/code overflow and desktop Plugin button label, fixes Web Companion code-block overflow, fixes TV About D-pad scrolling, and adds matching About screens to both Mobile and Web Companion.**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.1.9-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.9/RNA-v4.1.9-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.04-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.9/RNA-Plugin-v0.04-github.apk) | Optional pure-Java failsafe HOME launcher |
| 📂 **Source Code Archive** | [`RNA-v4.1.9.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.9/RNA-v4.1.9.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.9/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.9/RNA-v4.1.9-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.1.9/RNA-Plugin-v0.04-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.1.9/RNA-v4.1.9.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.1.9/SHA256SUMS.txt)**

Verify downloads locally:
```bash
sha256sum -c SHA256SUMS.txt
```

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🛡️ **RNA Plugin v0.04** | Manual opens stay cleanly in Plugin UI with zero bounce-back or false crash banner | Plugin (`v0.04`) / TV |
| ℹ️ **Unified About & D-Pad** | Smooth TV About D-pad scrolling + matching About views in Mobile & Web Companion | TV / Mobile / Web |
| 🧱 **Directory & WebView Cleanup** | Normalized `com/frostysys/` paths, centralized `configureWebView`, single `documentation.md` | Core / CI |
| 🌐 **Website & Help Portal** | Split brand/Help links, desktop `Plugin` label & responsive code/table overflow | Web / Help |
| 💬 **Web Companion Polish** | Contained horizontal `<pre>` scrolling and wrapped inline `<code>` inside AI/agent bubbles | Web Companion |

---

## 🎉 What's New in v4.1.9

### 🛡️ RNA Plugin v0.04 — Manual Open & Circuit Breaker Fix
- **Intentional Manual Open Detection**: Added `EXTRA_OPEN_PLUGIN_UI` (`com.frostysys.rnaplugin.EXTRA_OPEN_PLUGIN_UI`) in both `:plugin` (`PluginHomeActivity.java`) and `:app` (`RnaUpdateManager.applyPluginLaunchExtrasIfNeeded`) and distinguished manual `ACTION_MAIN` launches (without `CATEGORY_HOME`) from OS `CATEGORY_HOME` launches in both `onCreate()` and `onNewIntent()`.
- **No Bounce-Back or False Crash Banner**: Opening RNA Plugin manually from RNA. TV or the app drawer clears stale `last_auto_launch_ms = 0L`, stays inside the Plugin UI without redirecting back to RNA. TV, and never increments `rapid_fail_count`. Real OS `CATEGORY_HOME` bounce-backs within `< 5000 ms` continue to trigger the failsafe circuit breaker normally.

### ℹ️ Unified About & TV D-Pad Scrolling
- **TV About Screen Scrolling**: Added `rememberLazyListState()`, smooth D-pad `animateScrollBy` key handling, and focusable info cards to `RnaTvAboutScreen.kt` so TV remotes scroll reliably top-to-bottom.
- **Mobile & Web Companion About**: Added matching About views to `MobileCompanionScreen.kt` (Settings → **About RNA. TV**), `MoreScreen.kt` (replacing the embedded WebView with native Compose `RnaAboutContent`), and the Mobile Web Companion (`#dlg-about` synced live from `/api/bootstrap`).

### 🧱 Structural Cleanup & Single Source of Truth
- **Normalized Source Directories**: Moved `app/src/{main,test,androidTest}/java/com/frosty-sys/` to `com/frostysys/` matching declared Kotlin packages, updating hardcoded source paths in `.github/scripts/bump_version.py`, `README.md`, and `AI_SYSTEM.md` while keeping all `github.com/frosty-sys/rnatv` and `frosty-sys.github.io` URLs untouched.
- **Centralized WebView Configuration**: Expanded `RnaWebSecurityPolicy.kt` with `configureWebView(...)` and migrated all remaining WebViews (`WebContainerActivity`, `TvBrowserTab`, `TvBrowserTabsAndPip`, `UltraLiteAppScreens`, `UltraLiteLauncherActivity`, and `MoreScreen` Explore) to the single shared helper.
- **Single `documentation.md`**: Removed duplicate `website/help/documentation.md`, added it to `.gitignore`, copied root `documentation.md` into `_site/help/documentation.md` in `.github/workflows/deploy-website.yml` (with `documentation.md` in `on.push.paths`), and added a `raw.githubusercontent.com` fallback in `website/help/help.js`.

---

## 🛠️ Fixes, Stability & Performance

- **Help Portal Header Navigation**: Split the combined brand anchor across all 33 HTML pages under `website/help/` into independent **`RNA. TV`** (`../index.html`) and **`Help`** (`./index.html`) links.
- **Desktop Plugin Button Label**: Added `<span class="plugin-btn-label">Plugin</span>` next to the plug icon on `website/index.html`, visible on desktop and icon-only on mobile (`<= 768px`).
- **Help Portal & Web Companion Code Overflow**: Added `min-width: 0`, `overflow-x: auto`, `-webkit-overflow-scrolling: touch`, and inline `code` wrapping across `website/help/help.css` and `app/src/main/assets/web_companion/styles.css`.
- **Stale Artifacts Verified Clean**: Confirmed `.old` workflow files and unused `kotlin.random.Random` import remain removed.

---

## 💡 Quick Start Tips

1. **Open RNA Plugin Directly**: Launch **RNA Plugin** from RNA. TV or your TV's app drawer to browse Favorites, Apps, Recovery tools, and About without redirecting back to RNA. TV.
2. **View About Everywhere**: Open **Functions → About** on TV, **Settings → About RNA. TV** on Mobile, or **Settings → About RNA. TV** in the Web Companion.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, and launcher layouts are preserved.
- **📱 Version Info**: `RNA. TV v4.1.9` (`versionCode 419`) • `RNA Plugin v0.04` (`versionCode 4`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on GitHub with your TV model, Android version, and active permissions so we can squash it fast!
