# Chrome on Steroids v0.05

**Build:** `versionCode = 5` · **Package:** `com.frostysys.chromeonsteroids` · **Min Android:** 6.0 (API 23)

## What's New

### Customizable Top Bar Buttons
- **Top-bar Tabs button hidden by default** for a cleaner toolbar when using the bottom bar, with a toggle in **Settings → Appearance → Show tabs button on top bar**.
- **Replace both the Tabs button slot and Share button slot** with **any action from the three-dot overflow menu**, Tab switcher, Voice search, or Hidden.

### Universal Long-Press Video Downloader
- **Press and hold any `<video>` on the internet** (including YouTube and other major video platforms) to open a modern download sheet with **Download video (MP4)**, **Download audio (MP3)**, **Copy video link**, and direct stream options.
- Direct media files queue immediately via Android `DownloadManager`. YouTube and social platform videos resolve through dynamic public Cobalt-compatible API instances with automatic failover and graceful fallback options if a server rate-limits a link.

### Real-Time SPA URL Sync & Safer YouTube Trailing-Dot AdBlock
- Fixed URL bar not updating on YouTube and other Single-Page Apps (SPAs) until reload by combining `WebViewClient.doUpdateVisitedHistory` with a live JavaScript `pushState` / `replaceState` / `popstate` / `hashchange` / `yt-navigate-finish` bridge.
- Triggers watch-video trailing-dot AdBlock immediately upon clicking into a video (when AdBlock is enabled), while adding SSL error and blank-page recovery so mobile YouTube never gets stuck on a black screen.

### Home Screen & Polish
- **Centered New Tab Page**: Vertically centered the search engine logo, search pill, AI/Incognito pills, and shortcuts card cleanly both with and without bookmarks/shortcuts enabled.
- **Hide Search Engine Logo Toggle**: Toggle **Show search engine logo** in **Customise new tab page** or **Settings → Appearance**.
- **Settings Gear on Home**: Replaced the profile avatar icon in the top-right corner of the home screen with the Settings gear icon.
- **Online Help Center**: **Help and feedback** now opens `https://frosty-sys.github.io/CHROMEonSTEROIDS/help/index.html` right inside the browser.
- **Cleaner Setup Wizard**: Removed the version badge from the onboarding welcome card.

## Fixes
- **Fixed Launcher Logo & App Name Switching on Android**: `LogoHelper.applyLauncherIdentity()` previously constructed alias component names using `applicationId` instead of the manifest `namespace` (`com.frostysys`), causing launcher alias swaps to silently fail. Aliases now resolve accurately and enable the target alias before disabling old ones.
