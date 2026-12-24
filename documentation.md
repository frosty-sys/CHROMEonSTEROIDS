# RNA. TV Complete Documentation (v4.2.4)

Official unified documentation for **RNA. TV (v4.2.4)** and **RNA Plugin (v0.04)**, created by **frosty-sys** (`FrostySYS`) and licensed under **GPL-3.0**.

- **Repository:** https://github.com/frosty-sys/rnatv
- **Releases:** https://github.com/frosty-sys/rnatv/releases
- **Issues:** https://github.com/frosty-sys/rnatv/issues/new/choose
- **Raw Docs:** https://raw.githubusercontent.com/frosty-sys/rnatv/main/documentation.md

## Table of Contents
1. [Getting Started & Installation](#getting-started-installation) — *Start Here*
2. [First-Run Setup Wizard](#first-run-setup-wizard) — *Start Here*
3. [Home Screen & Docks](#home-screen-docks) — *Launcher & UI*
4. [Favorites & Moving Apps](#favorites-moving-apps) — *Launcher & UI*
5. [Apps Drawer & Uninstalling](#apps-drawer-uninstalling) — *Launcher & UI*
6. [Creating Web & .rna Apps](#creating-web-rna-apps) — *Launcher & UI*
7. [RNA. Browser Overview](#rna-browser-overview) — *Browser*
8. [Browser Settings & Profiles](#browser-settings-profiles) — *Browser*
9. [Tabs, Sleeping Tabs, PiP & Adblock](#tabs-sleeping-tabs-pip-adblock) — *Browser*
10. [Home Widgets, Clock & Search Bar](#home-widgets-clock-search-bar) — *Customization*
11. [Wallpapers & Auto-Loader](#wallpapers-auto-loader) — *Customization*
12. [Icon Shapes, Fonts & About](#icon-shapes-fonts-about) — *Customization*
13. [Ultra Lite Mode (Zero-Compose)](#ultra-lite-mode-zero-compose) — *Performance*
14. [Profiles & Parental Controls](#profiles-parental-controls) — *Accounts & Safety*
15. [Screen Time, Night Filter & Display](#screen-time-night-filter-display) — *Performance*
16. [RNA. AI Assistant](#rna-ai-assistant) — *AI & Automation*
17. [AI Router, Free Tier & API Keys](#ai-router-free-tier-api-keys) — *AI & Automation*
18. [Autonomous Agent & Safety](#autonomous-agent-safety) — *AI & Automation*
19. [Voice AI & Built-In Keyboard IME](#voice-ai-built-in-keyboard-ime) — *AI & Automation*
20. [Remote Key Remapper & Key Links](#remote-key-remapper-key-links) — *Controls & Input*
21. [AI Visual Triggers & Macros](#ai-visual-triggers-macros) — *Controls & Input*
22. [File Explorer, SMB/WebDAV & APK Editor](#file-explorer-smbwebdav-apk-editor) — *Files & Media*
23. [Web Companion Remote (QR, Port 49215)](#web-companion-remote-qr-port-49215) — *Phone & Remote*
24. [Virtual Gamepads (Xbox & PPSSPP)](#virtual-gamepads-xbox-ppsspp) — *Phone & Remote*
25. [RNA ADB Wireless Tools](#rna-adb-wireless-tools) — *Advanced & Recovery*
26. [RNA Plugin Failsafe Launcher (v0.04)](#rna-plugin-failsafe-launcher-v004) — *Advanced & Recovery*
27. [Updates, More Apps & SHA-256](#updates-more-apps-sha-256) — *Advanced & Recovery*
28. [Backup, Restore & Security](#backup-restore-security) — *Accounts & Safety*
29. [Ambient Mode & Photo Slideshow](#ambient-mode-photo-slideshow) — *Customization*
30. [Native Mobile Companion App](#native-mobile-companion-app) — *Phone & Remote*
31. [Troubleshooting & FAQ](#troubleshooting-faq) — *Support*
32. [AI Agent Guide & documentation.md](#ai-agent-guide-documentationmd) — *Support*

---

## Getting Started & Installation
*Section: Start Here • Web Page: `help/getting-started.html`*

Install RNA. TV on Android TV or Google TV devices running Android 6.0 (API 23) or newer.

### System Requirements
- **OS:** Android 6.0 (Marshmallow, API 23) or later on Android TV or Google TV.
- **Input:** D-Pad remote, air-mouse, or game controller recommended.
- **Network:** Required only for browsing, updates, remote pairing, cloud AI, and network shares. Core launcher features work fully offline.
- **Play Services:** Not required for local launcher features.

> [!NOTE]
> The `-github` APK supports in-app updates directly from GitHub Releases and GitHub Pages (`update.json`). F-Droid builds receive updates only through F-Droid-compatible stores.

### Option 1: Send Files to TV (Recommended)
1. Install **Send Files to TV (SFTV)** on both your TV and Android phone.
2. Download `RNA-v4.2.4-github.apk` from the [GitHub Releases](https://github.com/frosty-sys/rnatv/releases/latest) page or the main website.
3. Open SFTV on your TV (select **Receive**) and on your phone (select **Send**), then transfer the APK over local Wi-Fi.
4. Open the transferred file on your TV, allow **Install from unknown sources** for your file manager when prompted, and click **Install**.

> [!WARNING]
> If Google Play Protect blocks sideloading during installation, temporarily disable Play Store under **Settings → Apps → See all apps → Google Play Store → Disable**, finish installing RNA. TV, and re-enable Play Store afterward.

### Option 2: Install Over ADB
```bash
adb connect <TV_IP_ADDRESS>:5555
adb install -r RNA-v4.2.4-github.apk
```
To verify your download before installing, compare it against `SHA256SUMS.txt` on the release page:
```bash
sha256sum -c SHA256SUMS.txt
```

### Essential First-Time Permissions
| Permission | Used For |
| --- | --- |
| **Accessibility Service** | Home and Back button interception, remote key remapping, and optional Google Assistant replacement. |
| **Display over other apps** | Floating PiP browser window, voice/AI overlays, and on-screen controls. |
| **Usage Access** | Recent apps detection, Screen Time ledger, and daily per-app limits. |
| **Install unknown apps** | In-app updates, More Apps installs, APK Editor output, and RNA Plugin. |
| **Storage / media** | Local File Explorer, custom wallpapers, slideshow folders, and APK installs. |

---

## First-Run Setup Wizard
*Section: Start Here • Web Page: `help/setup-wizard.html`*

Configure core permissions, default launcher behavior, and optional Ultra Lite routing in one guided flow.

### What the Setup Wizard Covers
On first launch, RNA. TV opens `TvFirstRunSetupWizardOverlay` so you can configure the launcher safely with a D-Pad remote:
1. **Welcome & Mode Selection:** Choose between the **Standard** Jetpack Compose TV interface or **Ultra Lite Mode** (zero-Compose native Android Views for 1 GB RAM TVs).
2. **Accessibility Service:** Enable **RNA. Home Interceptor Service** so pressing **Home** routes cleanly back to RNA. TV.
3. **Overlay & Usage Access:** Grant **Display over other apps** (floating PiP & overlays) and **Usage Access** (Recent Apps & Screen Time).
4. **Optional Setup:** Link your preferred input sources, enable **Auto-Load Wallpapers**, or pair a phone companion right away.

### Re-Running or Skipping Steps
- You can skip optional permissions and enable them later under **Control Panel → Settings / Functions**.
- On low-RAM hardware where the stock launcher is slow or unstable, install [RNA Plugin](rna-plugin.html) before disabling the stock launcher.

### RNA Plugin Setup Wizard
The separate **RNA Plugin** (`com.frostysys.rnaplugin`) includes its own lightweight 3-step Java Setup Wizard (`1 / 3` through `3 / 3`) covering:
1. Purpose overview and crash-loop protection rules.
2. **Install Unknown Apps** and optional **Accessibility Service**.
3. Optional **Emergency TCP ADB** host/port settings for recovery commands.

---

## Home Screen & Docks
*Section: Launcher & UI • Web Page: `help/home-screen.html`*

Navigate the ad-free RNA. TV Home screen, docks, Recent Apps, HDMI switcher, and Continue Watching shelf.

### Layout Structure
- **Top Navigation Bar:** Switch smoothly across **Home**, **Apps**, **Search**, and the **Control Panel** with D-Pad left/right.
- **Favorites Dock:** Shows your pinned apps in either a **Single-Row** horizontal dock or a **Two-Row** grid.
- **Optional Home Widgets:** Clock, date, weather, network/storage status, Now Playing card, and optional YouTube search bar.
- **Control Panel:** Press up/right or select the Control Panel button to access Settings, Profiles, Devices, Updates, and **Functions** (with **About** at the end of Functions).

### Unified Continue Watching Shelf
The **Continue Watching** shelf is **OFF by default** for a minimal Home screen. When enabled, it unifies:
- Paused Android **Media Sessions**.
- Local File Explorer and **SMB/WebDAV** video resume positions.
- Closed **Floating PiP** video streams from RNA. Browser.

### HDMI Input Switcher
Switch directly to HDMI, AV, or Tuner inputs from the Home screen or Control Panel (`TvInputSourceManager`):
- Rename inputs with friendly labels (for example, `PS5`, `Cable Box`, `PC`).
- Assign custom icons for each input source.
- Bind an HDMI input directly to a remote button in [Remote Key Remapper](key-remapper.html).

### Startup App Blocker & Smart Picks
- **Smart Time-of-Day Picks:** Optional Home recommendations powered strictly by local usage history.
- **Startup App Blocker:** Prevents unwanted apps from auto-launching at boot.
- **Auto-Back on USB Boot Detection (< 1 min):** Helps return cleanly to the launcher when a box boots with attached USB storage.

---

## Favorites & Moving Apps
*Section: Launcher & UI • Web Page: `help/favorites-and-moving.html`*

Pin, unpin, and reorder your favorite apps smoothly on both Standard and Ultra Lite Home screens.

### Pinning & Unpinning Apps
1. Open the **Apps** tab or long-press an app tile on **Home**.
2. Choose **Add to Favorites** (pin) or **Remove from Favorites** (unpin).
3. You can also launch **App Info**, create shortcuts, or manage app settings directly from the action menu.

### Moving Apps in Favorites
1. Long-press (or open the tile menu for) a pinned favorite on **Home** and select **Move**.
2. Use **D-Pad Left / Right** (and **Up / Down** in Two-Row mode) to shift the app into its new position.
3. Press **OK / Center** (or **Back**) to confirm and exit Move mode.

### Anchored Moving Behavior (v4.1.6 Fix)
> [!TIP]
> Starting in **v4.1.6**, moving an app in Favorites keeps the moving tile anchored near the **3rd visible slot** while neighboring apps scroll past it — preventing the tile from sliding off-screen or losing D-Pad focus.

- In **Single-Row** mode, the list smoothly anchors around slot index `2` (the 3rd visible tile).
- In **Two-Row** mode, the grid anchors around column `2` so both rows remain visible as you swap left/right.
- **Faster Saving:** `moveAppInList` only writes the swapped index range (`minIdx..maxIdx`) to persistent storage instead of rewriting every app on every keypress, eliminating stutter on low-RAM TVs.

### Favorites in RNA Plugin
In [RNA Plugin](rna-plugin.html), the circular Favorites dock keeps **Restore RNA** pinned first at all times. You can pin additional apps via the **Add Apps** button, move them left/right, remove them, or open App Info.

---

## Apps Drawer & Uninstalling
*Section: Launcher & UI • Web Page: `help/apps-and-uninstalling.html`*

Browse all installed TV, sideloaded, and .rna web apps, inspect details, disable bloatware, or uninstall.

### Browsing All Apps
Open the **Apps** tab to view every installed application:
- Standard Android TV / Leanback apps.
- Sideloaded phone APKs (shown with adapted icons so nothing stays hidden).
- Custom website apps and imported `.rna` / `.wasm` bundles.
- Fast cached loading avoids re-querying package icons on every visit.

### App Tile Actions
Long-press (or press Menu on) any app tile to access:
- **Open:** Launch the app normally.
- **Pin / Unpin Favorite:** Add or remove from the Home Favorites dock.
- **Move:** Reorder directly when editing Favorites.
- **App Info:** Jump straight to Android's system App Info page (force stop, clear cache, clear storage, permissions).
- **Uninstall:** Trigger Android's standard package uninstall confirmation for user-installed apps.

### Disabling or Uninstalling System Apps
System apps cannot be removed through the standard uninstall dialog. To disable or remove preinstalled bloatware safely:
1. Open **All Apps → RNA ADB** and connect local ADB.
2. Open the **Apps** workspace inside RNA ADB (`RnaAdbTvAppScreen`).
3. Toggle **Disable / Enable**, **Uninstall** (for user 0), or open the built-in **APK Editor**.

> [!WARNING]
> Before disabling or uninstalling your TV's stock launcher, install and set [RNA Plugin](rna-plugin.html) as the default HOME app to prevent boot-loop lockouts.

---

## Creating Web & .rna Apps
*Section: Launcher & UI • Web Page: `help/creating-apps.html`*

Turn any website or local .rna / .wasm bundle into a standalone TV app with custom icons and per-app profiles.

### RNA Studio (Website to TV App)
Open **RNA Studio** (`TvRnaStudioScreen`) from the Control Panel or browser toolbar to wrap any website into a standalone launcher app:
1. Enter the target **URL** and app **Name**.
2. Choose or design an icon using the built-in **Logo Builder** — or let RNA. TV automatically detect the real website icon (`apple-touch-icon`, `manifest.json`, favicon, or `og:image`).
3. Save to pin the new web app right into **Apps** and **Favorites**.

### AI-Created Apps with Auto-Logo Detection
When you ask [RNA. AI](rna-ai-assistant.html) to create a website app for you, it automatically extracts, downsamples, and saves the site's real logo locally even if no icon URL is provided in the prompt.

### Sandboxed `.rna` & `.wasm` Runtime
The **Web & Wasm Hub** (`RnaSandboxHubScreen`) imports and runs local `.rna` bundles and single-threaded WebAssembly (`.wasm`) apps:
- Served via `WebViewAssetLoader` on a virtual HTTPS origin with explicit `application/wasm` MIME handling.
- Strict WebView teardown releases memory when closing apps on 1–2 GB RAM TVs.
- **Per-App Profiles:** Remember navigation mode (`Auto` / `Native` / `Spatial`), User-Agent, ad-block state, and zoom per app.
- **Custom Remote-to-Key Mappings:** Bind remote buttons (Red/Green/Yellow/Blue, Rewind/FF, Menu) to keyboard keys (`Space`, `F`, `Esc`, etc.) inside each `.rna` app.

---

## RNA. Browser Overview
*Section: Browser • Web Page: `help/browser-overview.html`*

Browse the web comfortably on a TV remote with standalone mode, unified D-Pad navigation, and virtual cursor.

### Standalone Browser App Mode
RNA. Browser runs as its own focused TV workspace with a clean toolbar — without a redundant Home button cluttering the address bar.

### Unified D-Pad, Virtual Cursor & Passthrough
`RnaWebViewDpadHelper` solves the toughest part of TV web browsing by supporting three selectable modes inside the browser Quick Menu:
| Mode | Best For |
| --- | --- |
| **Auto** | Automatically balances native site focus with smart spatial navigation. |
| **Native** | Sites with built-in keyboard/TV remote handlers (e.g., video players). |
| **Spatial** | Complex desktop websites using cancelable `Arrow*` / `Enter` events, open Shadow DOM, and same-origin iframe scanning. |

### Virtual Mouse Cursor & Controls
- Switch smoothly between D-Pad mode and the **Virtual Cursor** (with customizable cursor designs including **Tactical Crosshair**).
- Full **HTML5 fullscreen video** support.
- Built-in **On-Screen D-Pad Keyboard** for entering URLs and search queries without a physical keyboard.
- One-tap **Convert Website to RNA App** right from the browser menu.

---

## Browser Settings & Profiles
*Section: Browser • Web Page: `help/browser-settings.html`*

Tune User-Agent, zoom, Browser Performance Mode, memory limits, downloads, and per-app profiles.

### Key Browser Settings
- **User-Agent Switching:** Toggle between **Desktop**, **Mobile**, or TV-optimized User-Agent per tab or per saved app.
- **Zoom Controls:** Adjust text and page scale for comfortable couch viewing distances.
- **Browser Performance Mode:** Reduces rendering overhead and visual effects on low-RAM Android TV boxes.
- **Disable Browser Memory Limits:** Optional toggle for higher-RAM TVs that want more active background content without automatic tab freezing.
- **Downloads:** Download files directly to local storage and access them inside [File Explorer](file-explorer-and-smb.html).

### Per-App & Per-Site Profiles
Every `.rna` app and converted website remembers its own settings independently:
- Navigation mode (`Auto` / `Native` / `Spatial`)
- User-Agent string
- Ad-blocker enabled/disabled state
- Zoom level
- Custom remote-to-key bindings

### Security Defaults in WebView
- **Fail-Closed SSL Errors:** Invalid certificates are never silently bypassed.
- **Disabled File & Mixed-Content Access:** Blocks unintended local file reads from remote webpages and blocks insecure mixed content.
- **Isolated Profile Storage:** Separate offline profiles keep cookies, history, and bookmarks strictly separated.

---

## Tabs, Sleeping Tabs, PiP & Adblock
*Section: Browser • Web Page: `help/browser-tabs-pip-adblock.html`*

Use up to 6 concurrent tabs with sleeping tab snapshots, ad/cookie blocking, Floating PiP, and Private mode.

### 6-Tab Manager & Session Restore
- Open up to **6 concurrent tabs** cleanly from the top tab strip.
- **Session Restore:** Reopens your previous tabs automatically after returning to the browser.
- **Sleeping Tabs:** Inactive background tabs freeze into lightweight snapshots to dramatically reduce RAM consumption on 1–2 GB TV boxes.

### Ad, Tracker & Cookie-Banner Blocker
`TvBrowserAdBlocker` filters noisy banners, known tracker domains, and intrusive cookie popups:
- Toggle the **Shield** icon directly in the browser toolbar to inspect blocked counts or temporarily pause filtering on a specific site.
- Can be configured independently for each `.rna` app profile.

### Floating PiP Mini-WebView
Keep a video stream playing in a corner overlay while switching apps or browsing the launcher:
1. Open the browser Quick Menu and select **Floating PiP**.
2. Move/cycle corners, **mute**, **close**, or **expand** back to full browser view.
3. Closed PiP streams can appear in the [Continue Watching](home-screen.html) shelf when enabled.

### Bookmarks, History & Private Mode
- Save and organize **Bookmarks** (syncable from the phone/web companion).
- View or clear **History** in `TvBrowserHistoryAndPrivate`.
- Launch **Private Mode** when you do not want URLs or cookies saved.

---

## Home Widgets, Clock & Search Bar
*Section: Customization • Web Page: `help/widgets-and-clock.html`*

Customize the Home screen with live clock, date, weather, network/storage status, Now Playing, and search.

### Available Home Widgets (`TvHomeWidgets`)
Toggle each widget independently to keep your Home screen minimal or informative:
- **Clock & Date:** Crisp, large living-room clock with configurable font styling.
- **Weather:** Local condition indicator when enabled.
- **Network & Storage Status:** Quick glance at Wi-Fi/Ethernet status and free storage space.
- **Now Playing Card:** Displays active playback metadata from Android Media Sessions.
- **Optional YouTube Search Bar:** Quick jump to search video content directly from Home.

### Universal Search
Press the **Search** icon on the top bar (or bind a remote button in [Key Remapper](key-remapper.html)) to open `TvSearchDialog`:
- Search installed apps immediately.
- Search local files and web shortcuts.
- Ask [RNA. AI](rna-ai-assistant.html) directly from the same pill.

### Live Control Panel Telemetry
Inside the **Control Panel**, you also get:
- **Live Free-RAM Meter** to check available memory before opening heavy games/browsers.
- **Live Network Speed Test** to verify streaming throughput on your TV.

---

## Wallpapers & Auto-Loader
*Section: Customization • Web Page: `help/wallpapers.html`*

Switch between bundled dark wallpapers, auto-loaded online collections, custom local photos, and video loops.

### Slim Bundled Set
To keep the APK lightweight, RNA. TV bundles **5 core wallpapers**:
`wp_03`, `wp_14`, `wp_24`, `wp_27`, and `wp_43`.

### Auto-Load Wallpapers (`wp_list.txt`)
- **Auto-Load Wallpapers** is **ON by default** and downloads the extended wallpaper collection from GitHub Pages (`wallpapers/wp_list.txt`).
- Turn it off in Wallpaper settings if you prefer strictly bundled/offline wallpapers.
- **Low-RAM Stability (v4.1.1+):** Uses `RGB_565` downsampled thumbnails and capped parallel decoding so browsing large galleries will not crash or lag low-memory TVs.

### Custom Photos & Live Video Wallpapers
- Add custom image files from local storage or USB using the file manager (`RnaWallpaperGalleryDialog`).
- Any wallpaper that is bundled, downloaded, or added from the file manager is automatically available as a **Profile In-App Photo** in [Profiles](profiles-and-parental.html).
- Supports **live video wallpapers** for animated living-room backdrops.

### Wallpaper Slideshow
Want wallpapers to cycle automatically? See [Ambient Mode & Photo Slideshow](ambient-and-slideshow.html).

---

## Icon Shapes, Fonts & About
*Section: Customization • Web Page: `help/icon-shapes-and-themes.html`*

Personalize app tiles with 19 icon shapes, 50+ custom fonts, dark glass styling, and the built-in About screen.

### 19 App Icon Shapes
Customize your Home dock and Apps grid inside `TvWallpapersAndShapesEngine`:
- Choose from **19 distinct icon shapes** (circle, squircle, rounded square, teardrop, hexagon, and more).
- Changes apply across both the Home Favorites dock and All Apps grid immediately.

### 50+ Custom Fonts
- Pick from **50+ bundled/selectable fonts** for clocks, titles, and launcher labels.
- Typography updates consistently across standard Material 3 TV cards.

### Exact Dark Expressive TV Aesthetic
- RNA. TV uses a dark Material 3 TV layout with crisp focus rings, pill navigation capsules, and clean spacing designed for 10-foot viewing.
- On older hardware, enable [Ultra Lite Mode](ultra-lite-mode.html) for solid flat obsidian surfaces (`#0A0E17`) with zero overdraw.

### Full-Screen About Screen (v4.1.6)
Open **Control Panel → Functions → About** (placed at the very end of the Functions tab in both **Standard** and **Ultra Lite** modes) to view:
- App version, package name, and creator (`frosty-sys` / `FrostySYS`).
- Direct clickable links to the **Website**, **GitHub Repository**, **Releases**, **Help Center**, **Issues**, and **Security Policy**.
- Architecture overview, open-source library attributions, and full **GPL-3.0** license summary.

---

## Ultra Lite Mode (Zero-Compose)
*Section: Performance • Web Page: `help/ultra-lite-mode.html`*

Run RNA. TV at full speed on 1 GB RAM TVs using zero-Compose native Android Views.

### Why Ultra Lite Mode Is So Fast
When enabled, RNA. TV routes the launcher through `UltraLiteLauncherActivity`, bypassing Jetpack Compose completely:
- **Flat Native Android Views:** Fixed-size recycled `RecyclerView`s with a shared `RecycledViewPool`.
- **Zero Overdraw:** Pure solid backdrop (`#0A0E17`) instead of translucent blurs or layered gradients.
- **8 MB Safe Icon Cache (`UltraIconLoader`):** Downsampled `RGB_565` lazy icon bitmaps prevent Out-Of-Memory crashes.
- **Zero Default Animations/Shadows:** Instant D-Pad focus switching with minimal CPU usage.

### Ultra Lite Controls
| Toggle | Default | Effect |
| --- | --- | --- |
| **Ultra Lite Mode** | User choice | Routes launcher to native View engine. |
| **Full Animations (Custom XML)** | OFF | Adds lightweight XML focus scale transitions. |
| **Pure Solid Backdrop** | ON | Uses flat single-layer `#0A0E17` background. |
| **Low-RAM Bitmaps (`RGB_565`)** | ON | Downsamples icons into an 8 MB LRU cache. |
| **Ultra Lite File Manager** | OFF | Keeps full File Explorer enabled by default. |
| **Ultra Lite AI App** | OFF | Keeps full RNA. AI enabled by default. |
| **Continue Watching Shelf** | OFF | Keeps Home minimal until opted in. |

> [!TIP]
> Turning on Ultra Lite Mode does **not** disable RNA. AI or the full File Explorer. Lightweight variants are optional toggles inside Ultra Lite Controls.

### Scheduled Auto-RAM Trim
Pair Ultra Lite Mode with **Scheduled Auto-RAM Trim** and the **Startup App Blocker** inside Control Panel / Functions to keep background memory free during long TV sessions.

---

## Profiles & Parental Controls
*Section: Accounts & Safety • Web Page: `help/profiles-and-parental.html`*

Create isolated offline user profiles with custom In-App Photos and PIN-protected parental controls.

### Offline Multi-User Profiles (`TvProfileManager`)
RNA. TV requires **no cloud accounts**. Create completely local profiles for family members:
- Separate Home Favorites, layouts, and app visibility.
- **Isolated Browser Data:** Each profile keeps its own cookies, history, and bookmarks.
- Fast profile switching from the top bar or Control Panel.

### Profile Avatars & In-App Photos (v4.1.1+)
When changing a profile picture, select **In-App Photos** to pick from:
1. All **5 bundled** default wallpapers.
2. All **auto-loaded / downloaded** wallpapers from the gallery.
3. Any custom image you selected from the **file manager** and added to wallpapers.
4. Preset offline avatars or local files.

### Parental Controls (`TvParentalControlsEngine`)
- Protect parent/admin settings and restricted apps behind a **PIN lock**.
- Restrict specific apps or browser access on child profiles.
- Combine with per-app daily time limits in [Screen Time & Display](screen-time-and-display.html).

---

## Screen Time, Night Filter & Display
*Section: Performance • Web Page: `help/screen-time-and-display.html`*

Track reboot-safe Screen Time, enforce daily app limits, reduce eye strain, and tune display DPI.

### Persistent Screen Time Ledger (`TvScreenTimeAndDisplay`)
- Tracks app usage time locally in a **reboot-safe** ledger (requires **Usage Access** permission).
- View daily usage breakdowns per app inside the Screen Time panel.
- **Per-App Daily Time Limits:** Set maximum minutes per day for games or streaming apps.

### Warm Night Filter & Sleep Timer
- **Warm Night Filter:** Adjustable amber blue-light filter intensity for comfortable late-night viewing.
- **Automatic Sleep Timer:** Schedule TV rest timers from **15 to 90 minutes**.

### Display Density (DPI) & Animation Speed
Using [RNA ADB Tools](adb-wireless-tools.html), you can also adjust system-wide display settings without root:
- **TV Display Density (DPI):** Quick presets for `240`, `320`, `360`, or `Reset`.
- **System Animation Speed:** Set window/transition/animator scales to `0x` (snappiest), `0.5x`, or `1.0x`.

---

## RNA. AI Assistant
*Section: AI & Automation • Web Page: `help/rna-ai-assistant.html`*

Use the split-pane RNA. AI TV app for answers, page summaries, launcher actions, and automatic app creation.

### Split-Pane Living-Room UI (`RnaAiTvAppScreen`)
Designed specifically for D-Pad remotes with a clean dark obsidian layout:
- **Left Rail:** `+ New Chat`, **Chat**, **History**, **Settings**, and quick mode chips (**Voice**, **Agent**, **Incognito**).
- **Main Pane:** Clear readable replies with clickable **Markdown tables and links**, quick prompts, and remote/voice composer.

### Mode Chips
| Chip | Behavior |
| --- | --- |
| **Voice** | Enables spoken voice input & optional Text-to-Speech replies. |
| **Agent** | Activates [Autonomous Agent](autonomous-agent.html) tool actions (with safety confirmations for privileged commands). |
| **Incognito** | Runs the current conversation without saving it to History. |

### Built-In AI Capabilities
- **Launcher Commands:** Open apps, switch performance modes, change settings, or navigate screens by natural language.
- **Page Actions:** Summarize the current webpage inside RNA. Browser.
- **File Writing:** Assist with creating notes or `.rna` bundles.
- **Website App Creation with Auto-Logos:** When asked to create a website app, RNA. AI automatically detects, downsamples, and saves the site's real logo.

### Cross-Device AI Management
Manage providers, keys, and models uniformly from **TV**, the **Mobile Companion**, or the **Local Web Companion** via **Add AI API** and **Manage AI**.

---

## AI Router, Free Tier & API Keys
*Section: AI & Automation • Web Page: `help/ai-router-and-keys.html`*

Configure keyless free-tier routing, Bring-Your-Own-Key Gemini, or custom OpenAI-compatible endpoints.

### Keyless Free-Tier Routing (`RnaFreeAiRouter`)
RNA. TV works out of the box with **zero hardcoded developer API keys** by routing through supported keyless free-tier options (with built-in rate-limit guards).

### Adding Your Own API Key (BYOK)
1. Open **RNA. AI → Settings → Add AI API** (or use **Manage AI** on your phone / Web Companion).
2. Choose **Google Gemini** (`gemini-3.5-flash-lite` default) or a **custom endpoint**.
3. Paste your API key. It is encrypted locally using hardware-backed **AES-256-GCM** via `RnaKeystoreCrypto`.

### Model Controls
- **Dynamic Model Fetching:** Pull available models from your configured provider.
- **Single-Model Override:** Pin one specific model ID across all requests.
- **Backup Exclusion:** When exporting a `.data` backup, you can exclude API keys so backups stay safe to share or archive.

---

## Autonomous Agent & Safety
*Section: AI & Automation • Web Page: `help/autonomous-agent.html`*

Let RNA. AI perform multi-step launcher actions while keeping privileged ADB commands behind interactive confirmation.

### What the Autonomous Agent Does (`RnaAutonomousAgent`)
Enable the **Agent** chip inside RNA. AI to let it plan and execute safe launcher tools:
- Launch installed apps and open system settings.
- Toggle Ultra Lite / performance options.
- Create `.rna` website apps with auto-detected logos.
- Read/summarize webpages and assist inside **RNA ADB Shell**.

### Dedicated ADB AI & Memory
Inside **RNA ADB → Shell + AI** (`RnaAdbAiAssistant`), a dedicated assistant helps explain and draft ADB commands with an **Automatic AI Memory** manager for device-specific context.

### Interactive Confirmation Gate (v4.1.5+ Security)
> [!WARNING]
> AI-suggested ADB commands **never** execute silently with elevated privileges. Every destructive or privileged ADB command requires explicit on-TV user confirmation before running.

### AI & Agent Ambient Glow
Customize the subtle screen-edge **AI & Agent Ambient Glow** indicator so you can always see at a glance when voice listening or the agent is active.

---

## Voice AI & Built-In Keyboard IME
*Section: AI & Automation • Web Page: `help/voice-and-keyboard.html`*

Use fast voice dictation with spoken replies, replace Google Assistant, and type effortlessly with the D-Pad keyboard.

### Voice AI & Text-to-Speech (`TvVoiceAssistantOverlay`)
- **Fast Early Mic Init:** Reduces delay before Google STT starts listening.
- **Spoken Replies (TTS):** Optional Text-to-Speech reads answers aloud from across the room.
- **Phone Mic Voice Dictation:** Dictate straight from your phone using the [Web Companion](web-companion-remote.html) or Mobile Companion.

### Replace Google Assistant
You can optionally set **RNA. AI** to trigger instead of Google Assistant (requires the **Accessibility Service** and remote shortcut mapping).

### Built-In D-Pad TV Keyboard (`RnaTvInputMethodService`)
RNA. TV ships its own remote-friendly input method (IME):
- Large, clear D-Pad-navigable keys designed for TV screens.
- Works inside RNA. TV and across other Android TV apps when selected as the system IME.
- **Password-Field Masking (v4.1.5+):** Sensitive password fields are strictly masked in IME/Accessibility handling and excluded from screenshots/logging.

---

## Remote Key Remapper & Key Links
*Section: Controls & Input • Web Page: `help/key-remapper.html`*

Remap TV remote buttons for single, double, triple, and long presses without root access.

### Supported Gestures (`TvKeyRemapperScreen`)
Assign actions to physical buttons (including **HOME**, **MIC**, **MENU**, **VOLUME**, and OEM streaming shortcuts):
- **Single Press**
- **Double Press**
- **Triple Press**
- **Long Press**

### Actions You Can Bind
- Launch any installed app or `.rna` web app.
- Open **RNA. AI**, **Universal Search**, **Recent Apps**, or **Quick Taskbar**.
- Trigger [Macros](triggers-and-macros.html) or switch an **HDMI Input**.
- Toggle **System-Wide Mouse Cursor Mode**.
- Open **Ultra Lite Controls**, **File Explorer**, or **Web Remote QR**.

### Key Links Editor & Back Button Safety
- Use **Key Links Editor** (`TvKeyLinksEditorOverlay`) for quick multi-action button bindings.
- The **Back Button** is listed unassigned by default with a **safety warning** before binding single press, preventing you from accidentally trapping yourself without a Back action.

---

## AI Visual Triggers & Macros
*Section: Controls & Input • Web Page: `help/triggers-and-macros.html`*

Automate repetitive TV tasks using plain-English triggers, boot routines, and multi-step macros.

### How Triggers Work (`RnaTriggersAndMacros`)
Build simple **When → Do** automations right on your TV without writing code:
- **Boot Routines:** Run actions automatically when your TV powers on.
- **App-Launch Rules:** Trigger settings (for example, Night Filter or mouse cursor mode) when a specific app opens.
- **Remote Macro Triggers:** Execute a sequence of actions from one button bound in [Remote Key Remapper](key-remapper.html).

### Plain-English Creation
Describe what you want in natural language (such as *"When I open Kodi at night, dim the blue-light filter"*) and review the generated trigger rule before enabling it.

---

## File Explorer, SMB/WebDAV & APK Editor
*Section: Files & Media • Web Page: `help/file-explorer-and-smb.html`*

Browse local storage, USB drives, and NAS shares, stream MKV with subtitles, and edit/re-sign APKs on-TV.

### Local, USB & Network Shares
- **Local & USB Storage:** Browse, copy, move, delete, inspect, and install APK files directly (`RnaFileExplorerScreen`).
- **SMB2/SMB3 & WebDAV (`RnaNetworkShareEngine`):** Connect to home NAS shares (`\\192.168.x.x`) over LAN.
- **HTTP Range Streaming Proxy:** Stream large MKV/MP4 files smoothly with full seeking and resume positions linked to [Continue Watching](home-screen.html).
- **MKV Embedded Subtitle Parsing (`MkvSubtitleParser`):** Reads embedded subtitle tracks during local/network playback.

### Built-In APK Editor (`RnaApkEditorEngine`)
Available inside **File Explorer** and **RNA ADB**:
1. Select an installed app or local `.apk` file.
2. Patch the **binary manifest app label** (rename the app).
3. Swap the **launcher icon** with your own image.
4. Automatically **re-sign** the edited APK using a persistent local signing key before reinstalling.

> [!NOTE]
> Re-signed APKs have a different signature from the original store APK. You may need to uninstall the original before installing the edited version, and store auto-updates will no longer apply to the modified copy.

---

## Web Companion Remote (QR, Port 49215)
*Section: Phone & Remote • Web Page: `help/web-companion-remote.html`*

Control your TV from any phone or laptop browser with zero app install — secured by rotating codes and approval.

### Zero-Install Pairing
1. Connect your TV and phone/computer to the same local Wi-Fi network.
2. Open **Control Panel → Devices & Controllers → RNA Controller** on your TV.
3. Scan the on-screen QR code (opens `http://<tv-ip>:49215/?pin=...`) in your phone browser.

### Hardened Pairing Security (v4.1.5+)
- **6-Character Rotating Pairing Codes** replace guessable short PINs.
- **5-Attempt Lockout** slows brute-force attempts.
- **Mandatory On-TV Approval** prompts you before a new device can pair.
- **256-Bit Bearer Tokens** stored encrypted in Android Keystore.
- **Same-Origin CSRF Checks** & encrypted UDP remote packets protect LAN commands.

### Features in the Web Companion
- **D-Pad Remote:** Directional controls, OK, Back, Home, Volume slider, Mic, and Type mode.
- **Air-Mouse Touchpad:** Drag to move the TV cursor, tap to click, two-finger scroll.
- **Clip Beam & Clipboard Sync:** Paste long URLs, passwords, or text from your phone straight to TV.
- **Tools & AI Manager:** Manage AI API keys, sync bookmarks/`.rna` apps, and access the **TV → Mobile ADB Bridge**.
- **Install Tab:** Direct download link for the **main RNA. TV APK** only (never confused with the Plugin APK).

---

## Virtual Gamepads (Xbox & PPSSPP)
*Section: Phone & Remote • Web Page: `help/gamepads-xbox-ppsspp.html`*

Turn phones into low-latency Xbox or PSP/PPSSPP virtual gamepads with multi-player slot support.

### Supported Controller Layouts
Available in both the **Web Companion** and the **Native Mobile Companion**:
- **Xbox-Style Layout:** Dual analog sticks, D-Pad, ABXY, bumpers, triggers, Start/Select.
- **PSP / PPSSPP Layout:** Ergonomic button spacing tailored for emulator gaming on TV.
- **Multi-Player Slots (`P1`, `P2`, …):** Pair multiple phones simultaneously for couch co-op.

### Handy Companion Extras
- **One-Tap Fullscreen Mode:** Hides browser chrome on your phone for maximum thumb area.
- **Bi-Directional Find My TV / Phone:** Trigger a quick chime/alert when the remote or phone goes missing.
- **Low-Latency LAN Bridge:** Commands travel directly over local Wi-Fi via WebSocket/UDP (`RnaControllerNetworkBridge`).

---

## RNA ADB Wireless Tools
*Section: Advanced & Recovery • Web Page: `help/adb-wireless-tools.html`*

Manage apps, shell commands with AI help, DPI, animation speed, RAM trim, and default HOME via local ADB.

### Automatic Discovery & Onboarding
`RnaAdbEngine` guides you through enabling **Developer Options → USB / Wireless Debugging** and automatically discovers local `_adb-tls-connect` services on your network.

### The 4 Dedicated Workspaces (`RnaAdbTvAppScreen`)
| Workspace | Tools Included |
| --- | --- |
| **Apps** | Disable/enable apps, uninstall (user 0), launch built-in **APK Editor**. |
| **Shell + ADB AI** | Interactive ADB/Bash shell paired with `RnaAdbAiAssistant`, **Automatic AI Memory**, and mandatory confirmation for AI commands. |
| **ADB Settings** | **System Default Home App** (Set Plugin as Default, Force Replace Stock Launcher, Restore Stock Home, safety-gated Kill Stock Launcher), **RAM & Closed-App Killer**, **Animation Speed** (`0x / 0.5x / 1.0x`), **TV DPI** (`240 / 320 / 360 / Reset`), **Lossless TV Screenshot**, **Reboot TV**. |
| **Advanced** | ADB Remote Input, ADB Keyboard/Text Input, **RNA TV → Mobile ADB Bridge**, and RSA keypair/session management. |

### Safety Gate for Stock Launcher Removal
The **Kill Stock Launcher** option only unlocks its **Disable** (safer, reversible) and **Uninstall** actions after [RNA Plugin](rna-plugin.html) is installed.

---

## RNA Plugin Failsafe Launcher (v0.04)
*Section: Advanced & Recovery • Web Page: `help/rna-plugin.html`*

Zero-dependency pure-Java failsafe launcher styled just like RNA. TV with crash-loop recovery and emergency ADB.

### What RNA Plugin Is
**RNA Plugin** (`com.frostysys.rnaplugin`, `v0.04`) is a separate, tiny **pure-Java + legacy XML Views** module with **zero external dependencies**. It protects your TV from boot loops if RNA. TV ever crashes repeatedly — especially if you disabled your stock launcher.

### Redesigned RNA. TV-Style UI (v4.1.6)
- Matches RNA. TV's dark glass look with a bundled dark wallpaper (`bg_wallpaper.jpg`).
- **ONLY Home & Apps Tabs:** Zero profiles, zero browser, zero AI bloat.
- **Top Bar:** Live clock, **About** button (opens popup with `frosty-sys` / `FrostySYS`, website/GitHub/Releases/Help links, architecture, and GPL-3.0 license), and **Settings** button (opens Android Settings).
- **Circular Favorites Dock:** **Restore RNA** is always pinned first; pin additional favorite apps, reorder left/right, remove, or open App Info.
- **Matching Setup Wizard:** 3-step Java onboarding flow (`1 / 3`–`3 / 3`) styled to match RNA. TV.

### Crash-Loop Circuit Breaker & Recovery Ladder
- Records launch timestamps with synchronous `SharedPreferences.commit()`.
- Bounce-backs under **6000 ms** trip Safe Fallback Mode; healthy runs over **15000 ms** reset the counter.
- Escalating recovery actions: **Restore RNA**, **Clear RNA Storage**, **Check Latest RNA TV APK**, **Uninstall**, and **Install Downloaded RNA TV**.
- **Built-In Emergency TCP ADB Console:** Pure-Java ADB client (`CNXN`/`AUTH`/`OPEN`/`WRTE`/`OKAY`/`CLSE`) with persistent RSA-2048 keys and one-tap recovery presets.

### How to Install RNA Plugin
1. **From TV (Recommended):** Open **Control Panel → Functions → Updates → More Apps → RNA Plugin → Download RNA Plugin**.
2. **From Website:** Click the small **Plugin icon button** next to **Download APK** on the main website (never mixed with the main RNA APK).
3. **Manual ADB:**
```bash
adb install -r RNA-Plugin-v0.04-github.apk
```
Then open **RNA ADB → ADB Settings → System Default Home App → Set Plugin as Default Launcher**.

---

## Updates, More Apps & SHA-256
*Section: Advanced & Recovery • Web Page: `help/updates-and-checksums.html`*

Keep RNA. TV and RNA Plugin updated automatically and verify every downloaded APK with SHA-256 checksums.

### How In-App Updates Work (`RnaUpdateManager`)
- Checks GitHub Pages **`update.json`** first (fast, lightweight) and falls back automatically to the **GitHub Releases API**.
- Reads concise summaries inside `<!-- SUMMARY_START -->` ... `<!-- SUMMARY_END -->` tags on the update banner; click **See all** to read full release notes with clickable Markdown links and tables.
- Uses smart reminder backoff (`1 → 2 → 4 → 8 days`) so notifications never nag constantly.

### Strict APK Separation
- **RNA. TV Update / Website Download APK / Web Companion Install Tab:** Always download **`RNA-vX.Y.Z-github.apk`**.
- **RNA Plugin Icon Button / More Apps → RNA Plugin:** Always downloads **`RNA-Plugin-vX.YY-github.apk`** (tracked separately via `update/plugin.txt`).

### More Apps Catalog (`apps/apps.txt`)
RNA. TV reads `apps/apps.txt` (comma-separated folder names) from GitHub Pages so loading stays instantaneous without probing missing paths. Each folder contains `name.txt`, `description.txt`, and its APK.

### Verifying Integrity (`SHA256SUMS.txt`)
Every release generates a **`SHA256SUMS.txt`** checksum manifest. In-app downloads enforce:
- Strict **HTTPS** only.
- **SHA-256 checksum** validation when available.
- **Signing-certificate verification** and **anti-downgrade** checks before invoking the installer.

To verify manually on Linux/macOS:
```bash
sha256sum -c SHA256SUMS.txt
```
On Windows PowerShell:
```powershell
Get-FileHash .\RNA-v4.2.4-github.apk -Algorithm SHA256
```

---

## Backup, Restore & Security
*Section: Accounts & Safety • Web Page: `help/backup-and-security.html`*

Back up your entire launcher setup as a .data file and review RNA. TV's hardware-backed security architecture.

### `.data` Backup & Restore (`TvBackupRestoreEngine`)
Export and import your launcher configuration as a single `.data` archive via the Phone or Web Companion:
- Home Favorites dock and layout preferences.
- Remote Key Remapper bindings.
- Per-app browser/`.rna` profiles.
- Installed `.rna` web apps.
- Option to **exclude API keys** before exporting.

### Hardware-Backed Encryption (v4.1.5+)
- **`RnaKeystoreCrypto`** encrypts API keys and pairing tokens using **Android Keystore AES-256-GCM** with transparent migration from legacy preferences.
- Android Auto Backup excludes sensitive credential stores so secrets never leave the device.

### Defense-in-Depth Hardening
- **Network & Updates:** Strict HTTPS, SHA-256 & signing-cert checks, anti-downgrade protection.
- **Web Companion:** 6-character rotating codes, 5-attempt lockout, mandatory on-TV approval, 256-bit bearer tokens, CSRF checks, encrypted UDP packets.
- **WebView:** Fail-closed SSL errors, disabled file access, blocked mixed content.
- **Accessibility / IME / UI:** Password-field masking in IME/Accessibility/screenshots and tapjacking protection (`filterTouchesWhenObscured`).
- **Privacy:** 100% local storage for profiles, browser history, chats, and wallpapers — zero tracking telemetry.

To report a security issue privately, see [SECURITY.md](https://github.com/frosty-sys/rnatv/blob/main/SECURITY.md) — never open a public issue for vulnerabilities.

---

## Ambient Mode & Photo Slideshow
*Section: Customization • Web Page: `help/ambient-and-slideshow.html`*

Turn your TV into a calm photo frame or clock screensaver using local photos and folders.

### Photo Slideshow (`TvSlideshowManager`)
- Select individual images or entire folders from local storage or USB.
- Enable **Shuffle** to randomize photo order.
- Set the slideshow as your **Home** wallpaper or as your **Ambient Mode** screensaver.

### Ambient Mode Screensaver
- Displays a clean living-room **clock + photo gallery** when your TV sits idle.
- Uses low-overhead image decoding to stay gentle on older hardware.

### AI & Agent Ambient Glow
While RNA. TV does **not** include a separate music-synced "Light Show" mode, it provides:
- Customizable **AI & Agent Ambient Glow** around the screen edge during voice/agent activity.
- Adjustable **Warm Night Filter** for eye-care dimming.

---

## Native Mobile Companion App
*Section: Phone & Remote • Web Page: `help/mobile-companion.html`*

Install the exact same RNA. TV APK on your Android phone for an adaptive touch-first companion app.

### One APK, Two Adaptive Interfaces
Install **`RNA-v4.2.4-github.apk`** on your Android phone — RNA. TV automatically switches to a dedicated mobile companion UI.

### Pairing with Your TV
1. Ensure both devices share the same local Wi-Fi network.
2. On TV, open **Control Panel → Devices & Controllers → RNA Controller**.
3. On your phone, open **RNA.** and tap **Remote**.
4. Enter the pairing code or TV IP address, then approve the request on your TV screen.

### What You Can Do from Your Phone
- Full D-Pad remote, Air-Mouse touchpad, and Xbox/PPSSPP virtual gamepads.
- **Clip Beam** link/text sender and clipboard sync.
- Phone mic **voice dictation** straight to TV.
- Unified **Add AI API** / **Manage AI** synced with the TV.
- Local **bookmark & `.rna` app sync** and `.data` backup/restore.
- Share or download the main RNA. TV APK cleanly.

---

## Troubleshooting & FAQ
*Section: Support • Web Page: `help/troubleshooting.html`*

Quick fixes for common Android TV setup, performance, ADB, pairing, and recovery issues.

### App Lagging or Crashing on 1 GB RAM TVs
- Enable [Ultra Lite Mode](ultra-lite-mode.html) and leave **Full Animations (Custom XML)** turned **OFF**.
- Keep **Low-RAM Bitmaps (`RGB_565`)** and **Pure Solid Backdrop** turned **ON**.
- Use the **RAM & Closed-App Killer** inside Control Panel / RNA ADB.
- Turn off **Auto-Load Wallpapers** if storage or RAM is extremely tight.

### Pressing Home Opens the Old Stock Launcher
1. Open **Android Settings → Accessibility → RNA. Home Interceptor Service** and toggle it **ON**.
2. Optionally set RNA. TV or [RNA Plugin](rna-plugin.html) as the default HOME app via **RNA ADB → ADB Settings → System Default Home App**.

### Google Play Protect Blocks APK Installation
- Temporarily disable **Google Play Store** (`Settings → Apps → See all apps → Google Play Store → Disable`), install the APK, then re-enable Play Store.

### Phone Cannot Pair with Web Companion
- Confirm TV and phone are on the **same Wi-Fi subnet** (guest Wi-Fi with AP isolation blocks port `49215`).
- Check if you triggered the **5-attempt lockout** and wait before retrying with the fresh 6-character code.
- Remember to **approve the prompt on your TV screen**.

### Wireless ADB Will Not Connect
- Re-enable **Developer Options → Wireless Debugging** and accept the RSA authorization prompt on your TV.
- Try disconnecting stale ADB sessions inside **RNA ADB → Advanced**.

### TV Stuck in a Crash Loop
- If [RNA Plugin](rna-plugin.html) is installed, it automatically trips Safe Fallback Mode after bounce-backs under `6000 ms`.
- Tap **Restore RNA**, **Clear RNA Storage**, or open the **Emergency TCP ADB Console** to re-enable your stock launcher.

### Still Stuck?
Open a bug report on GitHub with your **TV model**, **Android TV version**, **RNA. TV version (`v4.2.4`)**, and reproduction steps.

---

## AI Agent Guide & documentation.md
*Section: Support • Web Page: `help/ai-guide.html`*

Give any AI assistant complete, up-to-date context on RNA. TV with one-click Copy or Download of documentation.md.

### Complete Markdown Manual (`documentation.md`)
Use the buttons below to copy or download the entire RNA. TV Help Center compiled into a single clean Markdown file (`documentation.md`) ready to paste into ChatGPT, Gemini, Claude, or any coding/support agent.

  <button class="btn btn-primary" type="button" data-copy-docs-md>Copy documentation.md</button>

### Recommended Prompt Template
```text
You are helping me use and troubleshoot RNA. TV (v4.2.4) on Android TV.
Use the attached documentation.md as your single source of truth.
My TV model: <MODEL>
Android TV version: <VERSION>
My question: <YOUR QUESTION>
```

### Contributing Corrections or Missing Topics
Found something outdated or missing in these docs?
- Open an issue on [GitHub Issues](https://github.com/frosty-sys/rnatv/issues/new/choose).
- Browse the source repository at [github.com/frosty-sys/rnatv](https://github.com/frosty-sys/rnatv).

---

## Security Hardening Summary (v4.1.7 / Plugin v0.02)

- **Pairing & LAN Transport (`RNA-01`, `RNA-05`, `RNA-07`)**: Removed unauthenticated loopback bypasses; added RAM-only ephemeral process token, per-IP persisted pairing lockout (max 64 IPs), native P-256 ECDH+PIN key agreement, `ENC2:` AES-256-GCM TCP/UDP frames with a 64-packet sliding bitmap replay window, strict Web Companion `Host`/`Origin` matching, WebSocket first-frame `AUTH` (no `?token=` in URLs), and HTTP LAN caution banners on API key forms.
- **WebView & Sandbox Isolation (`RNA-02`, `RNA-04`, `RNA-06`, `RNA-09`)**: Set `WebContainerActivity` to `android:exported="false"` with internal launch nonce verification; isolated virtual-origin serving to `filesDir/rna_bundles/<id>/`; returned `403` outside sandboxed apps; validated `intent://` fallbacks strictly as non-virtual `http://`/`https://`; migrated supported WebViews to `WebViewCompat.addWebMessageListener` + document-start frozen `window.rna` shim.
- **AI Agent, Storage, Backup & IME (`RNA-08`, `RNA-10`–`RNA-14`)**: Replaced blocklist-only ADB AI execution with a zero-metacharacter read-only allowlist, interactive confirmation (`/api/bridge/agent/confirm`), and `<untrusted_device_output>` prompt-injection delimiters; encrypted SMB/WebDAV passwords via Android Keystore with backup exclusion; clarified backup `integrityChecksum` and added PBKDF2-HMAC-SHA256 helper; expanded screen-capture blocking with bounded multi-window password BFS; required `https://` for public Custom OpenAI endpoints; removed unprotected `QUICKBOOT_*` receivers.
- **RNA Plugin v0.02 (`RNA-03`)**: Disabled cleartext traffic, enforced a trusted HTTPS host allowlist across redirects, capped metadata fetches at 2 MB, and verified package name, signing certificate SHA-256, anti-downgrade, and `SHA256SUMS.txt`. Dedicated plugin changelog: `plugin/CHANGELOG.md`.
- **CI & Dependencies**: Lowered GitHub Actions top-level `permissions:` to `contents: read` (job-level `contents: write` only where releasing/bumping) and upgraded `okhttp`/`logging-interceptor` to `4.12.0`.

---

## v4.2.4 Feature Reference

### 6-Character Pairing PIN & Unified TV Bridge (`pin-pairing-and-tv-bridge.html`)
- Mobile pairing uses the TV's uppercase 6-character alphanumeric code displayed in a **2×3** layout (two rows of three).
- **Auto** mode is removed from the mobile Tools tab. Connecting Remote automatically connects **TV Bridge**, and tapping **Connect** inside Tools keeps you in Tools after pairing.
- When ADB is enabled on the TV, Tools automatically unlocks additional ADB functions through the bridge.
- Stopping TV screen recording in Tools sends authenticated stop and MP4 download requests so recordings transfer cleanly to the phone.
- Remote keys (D-Pad, OK, Back, Home, Volume, Text) dispatch via ADB shell input, active IME, and Accessibility fallbacks to work reliably across third-party apps.

### Direct ADB Wireless Pairing (`direct-adb-wireless-pairing.html`)
- In mobile Tools, expand **Advanced** and choose **Direct ADB (not recommended)** for unmanaged devices.
- **Android 11+ / TV 13+**: Supports two-step SPAKE2 TLS wireless pairing (`adb pair` with pairing port + 6-digit pairing code, followed by `adb connect` on the separate connection port).
- **Legacy (`adb tcpip 5555`)**: Leave the pairing code blank and connect directly via IP and port `5555`.

### Updater SHA-256, Cert Warnings & Reminders (`updater-sha256-and-notifications.html`)
- Fixes fallback mirror filename lookup (`rna.apk` / `plugin.apk`) against canonical `SHA256SUMS.txt` entries.
- Adds a **Disable SHA-256 check** toggle under **More Apps**, guarded by a warning dialog (**Turn Off Anyway** / **Cancel**).
- Prompts **Install Anyway** / **Cancel** if a downloaded APK has a missing or mismatched signing certificate.
- Prevents `RnaFileExplorerActivity` from intercepting RNA Plugin install intents from More Apps.
- Adds exponential backoff for RNA Plugin update reminders (**Later**: 1 → 2 → 4 → 8 days) plus separate **Update notifications** and **Companion app notifications** toggles.

### HDMI Inputs, Raw IDs & Wallpapers Toggle (`hdmi-input-customization.html`)
- Raw Android `TvInputInfo` IDs are hidden by default inside the HDMI / Input selector.
- The HDMI **Edit** dialog includes a **Hide** button alongside **Reset**, **Cancel**, and **Save**.
- Control Panel (**System & AI**) includes **Show Raw HDMI IDs** and **Restore Hidden HDMI**.
- **Auto-load Wallpapers** has moved from the **Home & Layout** tab to the top of the **Wallpapers & Ambient** tab.

### Ultra Lite Control Panel & About Screen (`ultra-lite-control-panel-and-about.html`)
- Pure Kotlin + Android Views (**zero Jetpack Compose**) matching the standard Control Panel 1:1: icon-badged left navigation rail, 2-column icon toggles with custom pill switches, 4-column 19-shape studio, and 3-column Functions grid.
- **Pure Solid Backdrop** defaults to **OFF** so wallpapers remain visible by default; tiles, docks, and icon rings use softer translucent hairlines.
- Ultra Lite **About** screen mirrors the full-screen standard About layout (navy gradient, circular back button, logo, version line, 3×2 link cards, and 4 info sections).

