# 🚀✨ RNA. TV — v4.1.1 "Crash-Free Wallpapers & Expanded In-App Photos" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.1.1 eliminates wallpaper picker crashes and lag during background downloads with capped parallel decoding, downsampled RGB_565 thumbnails, off-main-thread scanning, and batched refreshes — and expands Profile In-App Photos to include downloaded wallpapers and custom photos added from the file manager.**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.1.1-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.1/RNA-v4.1.1-github.apk) | Supports in-app auto updates |
| 📂 **Source Code Archive** | [`RNA-v4.1.1.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.1.1/RNA-v4.1.1.source-code.zip) | Full repository snapshot |

---

## 🌟 At a Glance

| Area | Headline Feature | Modes |
| :--- | :--- | :--- |
| 🛡️ **Crash-Free Wallpapers** | Caps Coil parallel bitmap decodes (`1` low-RAM / `2` standard), tightens memory cache on low-RAM TVs, removes `fd.sync()` stalls, and eliminates main-thread `listFiles()` / `canonicalFile` I/O | Standard / Ultra |
| ⚡ **Smoother Grid & Sync** | Batches live wallpaper list refreshes and throttles background downloads while pickers are open, with `RGB_565` `Precision.INEXACT` thumbnails and `0.dp` card elevation | TV |
| 🖼️ **Expanded In-App Photos** | Profile **In-App Photos** now displays bundled, downloaded, and custom file-manager wallpapers (including legacy pre-v4.1.1 custom wallpapers) with downsampled circular avatars | TV |

---

## 🎉 What's New in v4.1.1

### 🛡️ Crash-Free Wallpaper Downloads & Browsing
Opening the Wallpapers grid while all remaining hosted wallpapers downloaded in the background could spike memory and cause lags or crashes on low-RAM Android TV boxes.
- **Bounded Parallel Decoding & Low-RAM Cache (`RnaApplication.kt`)**: Caps Coil's `bitmapFactoryMaxParallelism` (`1` on low-RAM / Ultra / Performance TVs, `2` on higher-RAM devices) and adapts the memory cache cap based on `ActivityManager.isLowRamDevice` and `memoryClass`.
- **Zero Main-Thread Disk I/O**: `GoogleTvLauncherScreen` and `TvProfileManager` now refresh wallpaper state asynchronously on `Dispatchers.IO`, and `RnaWallpaperGalleryDialog` uses pre-resolved local URIs instead of calling `File.canonicalFile` during scroll.
- **Picker-Aware Download Throttling & Batching**: `RnaWallpaperRepository` tracks open picker screens, gives the TV CPU and flash storage breathing room between downloads (`650ms` while browsing, `280ms` in background), batches grid refreshes every 3 downloads while a picker is open, deduplicates identical StateFlow emissions, and drops blocking `output.fd.sync()` calls.
- **Leaner Thumbnails & GPU Layers**: Wallpapers grid and Wallpaper Gallery now decode thumbnails at `320×180` (low-RAM/Ultra) or `360×202` (standard) with `RGB_565`, `Precision.INEXACT`, disabled hardware-layer allocations, disabled redundant disk caching for local files, and `0.dp` card elevation.

### 🖼️ Expanded Profile In-App Photos
- **All Static Wallpapers Included**: **Profile Photo → In-App Photos** now collects `RnaWallpaperRepository.wallpapers` live, showing **bundled wallpapers**, **downloaded wallpapers**, and **custom wallpapers selected from the file manager** (plus existing custom file-manager wallpapers saved before v4.1.1).
- **Persistent Custom Wallpaper Registration**: Picking a static wallpaper from the file manager copies it atomically into internal storage as a content-hashed `custom_<hash>.<ext>` file (preventing duplicates and surviving USB/SD removal), so it appears in both **Wallpapers** and **In-App Photos**. Deleting a custom wallpaper removes it cleanly without adding it to **Omitted Wallpapers**.
- **Downsampled Circular Previews**: Avatar cards in **In-App Photos** now decode at `180×180` / `220×220` `RGB_565` instead of full 1080p/4K bitmaps.

---

## 🛠️ Fixes, Stability & Performance

- **Fixed Wallpaper Picker Crashes & Jank**: Eliminated main-thread disk scans, parallel full-resolution JPEG decode storms, and per-file recomposition floods while wallpapers download.
- **Fixed Custom Wallpaper Visibility**: File-manager wallpapers now persist inside `filesDir/wallpapers/` and surface automatically across both the Wallpapers picker and Profile **In-App Photos**.
- **Safer Grid Keys**: Switched wallpaper and profile-avatar grids to key by unique URI rather than filename so legacy custom photos with matching filenames never collide.
- **Fixed Omitted Wallpapers Dead-End**: Deleting custom wallpapers no longer adds them to **Omitted Wallpapers** where remote restore does not apply.

---

## 💡 Quick Start Tips

1. **Use Any Wallpaper as a Profile Photo**: Open your profile → **In-App Photos** to pick from bundled, downloaded, or custom file-manager wallpapers.
2. **Add Custom Wallpapers Safely**: Open **Wallpapers → Choose Custom Photo** and select any image — it is automatically registered into both **Wallpapers** and **In-App Photos**.

---

## 📋 Upgrade & Compatibility Notes

- **✅ Safe Direct Update**: Install directly over your existing RNA. TV app or update via the in-app **Updates** drawer. All saved chats, paired remotes, network shares, profiles, parental limits, triggers, bookmarks, fonts, downloaded wallpapers, and launcher layouts are preserved.
- **📱 Version Info**: `v4.1.1` (`versionCode 411`) • Android 6.0+ (API 23+) • Standard & Ultra Performance Modes.
- **💬 Feedback & Issues**: Found a bug or have an idea? Open an issue on [GitHub Releases](https://github.com/frosty-sys/rnatv/releases) with your TV model, Android version, and active permissions so we can squash it fast!
