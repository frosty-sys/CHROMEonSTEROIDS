# Chrome on Steroids — Complete Technical & User Documentation

**Version:** `v0.10` (`versionCode 10`)  
**Package ID:** `com.frostysys.chromeonsteroids`  
**Minimum SDK:** Android 6.0 Marshmallow (`API 23`)  
**Target / Compile SDK:** Android 16 (`API 36`)  
**UI Stack:** Pure Kotlin + Android XML Views (`ViewBinding`, **zero Jetpack Compose**)  
**License:** GNU General Public License v3.0 (`GPL-3.0`)  
**Repository:** `https://github.com/frosty-sys/CHROMEonSTEROIDS`

---

## Table of Contents

1. [Overview & Philosophy](#1-overview--philosophy)
2. [Architecture & Module Map](#2-architecture--module-map)
3. [Data Models (`ChromeModels.kt`)](#3-data-models-chromemodelskt)
4. [Preferences Reference (`ChromePrefs.kt`)](#4-preferences-reference-chromeprefskt)
5. [Local Persistence (`ChromeStore.kt`)](#5-local-persistence-chromestorekt)
6. [Main Browser Shell (`MainActivity.kt`)](#6-main-browser-shell-mainactivitykt)
7. [New Tab Page, Omnibox & Animations](#7-new-tab-page-omnibox--animations)
8. [Tabs, Tab Groups & Incognito Mode](#8-tabs-tab-groups--incognito-mode)
9. [Productivity Manager Activities](#9-productivity-manager-activities)
10. [Chrome-Style Settings (`SettingsActivity.kt`)](#10-chrome-style-settings-settingsactivitykt)
11. [Steroids on Chrome AI System (`SteroidsAiRouter.kt`)](#11-steroids-on-chrome-ai-system-steroidsairouterkt)
12. [Privacy, Ad Blocking & Cookie Dismissal (`AdBlocker.kt`)](#12-privacy-ad-blocking--cookie-dismissal-adblockerkt)
13. [Security, Encryption & Transport Guards (`KeystoreCrypto`, `NetworkPolicy`)](#13-security-encryption--transport-guards-keystorecrypto-networkpolicy)
14. [In-App APK Updater & Installer (`ChromeUpdater.kt`)](#14-in-app-apk-updater--installer-chromeupdaterkt)
15. [Android 6.0+ Compatibility Strategy](#15-android-60-compatibility-strategy)
16. [Resources, XML Layouts & Custom Assets](#16-resources-xml-layouts--custom-assets)
17. [Showcase Website & 37-Guide Help Center](#17-showcase-website--37-guide-help-center)
18. [CI/CD, Signing, Fastlane & Release Automation](#18-cicd-signing-fastlane--release-automation)
19. [Build, Testing & Debugging Guide](#19-build-testing--debugging-guide)
20. [Troubleshooting Matrix](#20-troubleshooting-matrix)
21. [Glossary & Maintenance Checklist](#21-glossary--maintenance-checklist)

---

## 1. Overview & Philosophy

**Chrome on Steroids** delivers a faithful 1:1 recreation of Google Chrome's mobile Android experience without shipping Compose runtime overhead, proprietary telemetry, forced accounts, or cloud lock-in. It swaps Chrome's Gemini entry point for **Steroids on Chrome**, a playful bottom-sheet AI assistant powered by a keyless-first multi-provider router (`SteroidsAiRouter.kt`) with optional encrypted BYOK overrides for **Sandbase**, **Google Gemini**, and **custom OpenAI-compatible endpoints**.

### Core Engineering Pillars

- **Zero Jetpack Compose:** Every activity, adapter, dialog, bottom sheet, and popup menu uses classic Android Views inflated from XML with `ViewBinding`. This keeps APK size compact, memory usage predictable, and scrolling responsive even on older dual-/quad-core phones.
- **Android 6.0 Marshmallow First (`minSdk = 23`):** Modern platform APIs (`canRequestPackageInstalls`, `AppCompatDelegate`, adaptive launcher icons, edge-to-edge behavior) are guarded properly behind `Build.VERSION.SDK_INT` checks so older devices run stably without `NoSuchMethodError` crashes.
- **Local-First Privacy:** Bookmarks, history, tabs, groups, downloads, AI logs, and settings stay strictly on the device. Optional user-provided AI API keys are encrypted at rest with Android Keystore (`AES/GCM/NoPadding`).
- **No Personal Data or Bloat:** Zero hardcoded user names, zero mock accounts, zero advertising SDKs, zero analytics beacons, and no legacy launcher/plugin leftovers.
- **Self-Updating via Verified GitHub Releases:** Built-in `ChromeUpdater.kt` checks `update.json` (with GitHub Releases API fallback), verifies `SHA-256` against `SHA256SUMS.txt`, and launches the Android system package installer through `FileProvider`.

---

## 2. Architecture & Module Map

Chrome on Steroids follows a clean, lightweight package layout under `app/src/main/java/com/frostysys/chrome/`:

```text
com.frostysys.chrome
├── ChromeApp.kt                    # Application class; applies saved theme & pre-warms AI catalogs
├── ai/
│   └── SteroidsAiRouter.kt         # Keyless multi-provider AI router + encrypted BYOK + metrics
├── data/
│   ├── ChromePrefs.kt              # SharedPreferences wrapper for all browser settings
│   └── ChromeStore.kt              # JSON-backed store for tabs, groups, bookmarks, history, downloads
├── model/
│   └── ChromeModels.kt             # Immutable/mutable domain models & enums (TabGroupColor, SearchEngine)
├── ui/
│   ├── MainActivity.kt             # Primary browser shell, NTP, Omnibox, WebView, Tab Switcher, Menus
│   ├── SettingsActivity.kt         # Grouped Chrome Settings, live search, AI manager & Updates screen
│   ├── SteroidsSheetDialog.kt      # Rounded Chrome-style bottom sheet AI chat interface
│   ├── BookmarksActivity.kt        # Saved bookmarks manager
│   ├── HistoryActivity.kt          # Chronological browsing history manager
│   ├── RecentTabsActivity.kt       # Recently closed tabs restorer
│   ├── DownloadsActivity.kt        # Local downloads list & launcher
│   ├── DeleteDataActivity.kt       # Selective clearing of history, cookies, cache & sessions
│   ├── BrowserListRowAdapter.kt    # Reusable RecyclerView adapter for manager list screens
│   ├── ChromeAdapters.kt           # Adapters for tabs, groups, shortcuts, Discover & AI messages
│   └── UiAnimUtil.kt               # dp() helper & native spring/fade/slide view animations
└── util/
    ├── AdBlocker.kt                # Domain/path blocker + cookie-consent banner dismissal JS
    ├── ChromeUpdater.kt            # HTTPS APK updater with SHA-256 verification & FileProvider installer
    ├── FaviconLoader.kt            # Lightweight async favicon fetcher & in-memory cache
    ├── KeystoreCrypto.kt           # Android Keystore AES/GCM secret storage & plaintext migration
    └── NetworkPolicy.kt            # Public HTTPS vs. private LAN HTTP validator
```

### Namespace vs. Application ID

In `app/build.gradle.kts`:

- `namespace = "com.frostysys"` — keeps generated `R` and `BuildConfig` imports stable across all classes under `com.frostysys.chrome.*`.
- `applicationId = "com.frostysys.chromeonsteroids"` — unique package identifier on Android devices and `FileProvider` authority (`com.frostysys.chromeonsteroids.fileprovider`).
- Product flavors define `distribution`: `github` (`isDefault = true`, `IS_FDROID = false`) and `fdroid` (`IS_FDROID = true`). Release automation in `.github/workflows/build.yml` builds **only `:app:assembleGithubRelease`** (no F-Droid artifact is produced or uploaded).

---

## 3. Data Models (`ChromeModels.kt`)

All domain models live cleanly in `app/src/main/java/com/frostysys/chrome/model/ChromeModels.kt`:

### 3.1 `TabGroupColor` Enum

Nine Chrome-faithful group palette chips mapped to XML color resources:

| ID | Label | Resource |
| :--- | :--- | :--- |
| `grey` | Grey | `R.color.tab_group_grey` |
| `blue` | Blue | `R.color.tab_group_blue` |
| `red` | Red | `R.color.tab_group_red` |
| `yellow` | Yellow | `R.color.tab_group_yellow` |
| `green` | Green | `R.color.tab_group_green` |
| `pink` | Pink | `R.color.tab_group_pink` |
| `purple` | Purple | `R.color.tab_group_purple` |
| `cyan` | Cyan | `R.color.tab_group_cyan` |
| `orange` | Orange | `R.color.tab_group_orange` |

Helper `TabGroupColor.fromId(id)` performs case-insensitive lookup with `GREY` fallback.

### 3.2 `SearchEngine` Enum

Five built-in search providers with query URL templates and badge colors:

| ID | Display Name | Domain | Template | Badge Color |
| :--- | :--- | :--- | :--- | :--- |
| `google` | Google | `google.com` | `https://www.google.com/search?q=%s` | `#4285F4` |
| `brave` | Brave | `search.brave.com` | `https://search.brave.com/search?q=%s` | `#FB542B` |
| `bing` | Microsoft Bing | `bing.com` | `https://www.bing.com/search?q=%s` | `#008373` |
| `yahoo` | Yahoo! | `search.yahoo.com` | `https://search.yahoo.com/search?p=%s` | `#6001D2` |
| `duckduckgo` | DuckDuckGo | `duckduckgo.com` | `https://duckduckgo.com/?q=%s` | `#DE5833` |

### 3.3 Core Entity Models

| Data Class | Key Fields | Purpose |
| :--- | :--- | :--- |
| `BrowserTab` | `id`, `url`, `title`, `isIncognito`, `groupId`, `desktopMode`, `lastActiveAtMs` | Represents a single tab; defines `NEW_TAB_URL = "chrome://newtab"`, `INCOGNITO_URL = "chrome://incognito"`, and `isNewTab` helper |
| `TabGroup` | `id`, `title`, `colorId`, `updatedAtMs`, `isIncognito` | Named, color-coded tab collection |
| `BookmarkItem` | `id`, `title`, `url`, `folder` (default `"Mobile bookmarks"`), `createdAtMs` | Saved bookmark entry |
| `HistoryItem` | `id`, `title`, `url`, `visitedAtMs` | Visited page record |
| `ClosedTabItem` | `title`, `url`, `closedAtMs` | Entry displayed in Recently Closed Tabs |
| `DownloadItem` | `id`, `fileName`, `url`, `filePath`, `sizeBytes`, `status`, `createdAtMs` | Local download tracking entry |
| `ShortcutItem` | `id`, `title`, `url` | Quick-access circular tile on the New Tab Page |
| `DiscoverStory` | `title`, `source`, `timeAgo`, `url`, `accentColor` | Discover card content displayed on the NTP |
| `AiChatMessage` | `id`, `isUser`, `text`, `modelBadge`, `attachedTabTitle`, `isError`, `timestampMs` | Message item rendered inside `SteroidsSheetDialog` |

---

## 4. Preferences Reference (`ChromePrefs.kt`)

All user preferences live in `SharedPreferences("chrome_on_steroids_prefs", Context.MODE_PRIVATE)`. Values are read and written through strongly typed helpers on the `ChromePrefs` singleton:

### 4.1 Basics & Search
| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `search_engine` | `String` | `"google"` | Default Omnibox search engine ID (`google`, `brave`, `bing`, `yahoo`, `duckduckgo`) |

### 4.2 Appearance & Navigation
| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `theme_mode` | `String` | `"dark"` | `system`, `light`, or `dark`; applied immediately via `AppCompatDelegate.setDefaultNightMode` |
| `address_bar_pos` | `String` | `"top"` | `top` or `bottom` Omnibox placement |
| `address_shortcut_enabled` | `Boolean` | `true` | Shows customizable toolbar action shortcut button |
| `address_shortcut` | `String` | `"auto"` | `auto`, `share`, `voice`, `translate`, `bookmark`, or `listen` |
| `bottom_toolbar_enabled` | `Boolean` | `true` | Displays Chrome-style bottom navigation toolbar |
| `show_steroids_toolbar` | `Boolean` | `true` | Toggles the Steroids AI button on the bottom toolbar |
| `homepage_enabled` | `Boolean` | `true` | Enables the Home icon action |
| `homepage_url` | `String` | `"chrome://newtab"` | Custom homepage URL (falls back to `chrome://newtab` when blank) |
| `ntp_shortcuts` | `Boolean` | `true` | Shows shortcut tiles on the New Tab Page |
| `ntp_discover` | `Boolean` | `true` | Shows Discover cards on the New Tab Page |

### 4.3 Privacy, Security & Site Controls
| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `third_party_cookies` | `Boolean` | `true` | Controls third-party cookie acceptance in WebView |
| `do_not_track` | `Boolean` | `true` | Sends Do Not Track preference header where supported |
| `preload_pages` | `Boolean` | `true` | Enables optional page preloading hint |
| `lock_incognito` | `Boolean` | `false` | Optional lock preference when returning to Incognito tabs |
| `safe_browsing` | `String` | `"Enhanced protection"` | Safe Browsing protection mode label |
| `pw_breach_warn` | `Boolean` | `true` | Password hygiene warning preference |
| `https_first` | `Boolean` | `true` | Prefers HTTPS navigation upgrades |
| `secure_dns` | `String` | `"Automatic"` | Secure DNS status preference |
| `ad_block_enabled` | `Boolean` | `true` | Master switch for `AdBlocker.isAdOrTracker()` & cookie dismissal |
| `js_enabled` | `Boolean` | `true` | Enables JavaScript execution inside WebView |
| `block_popups` | `Boolean` | `true` | Blocks unsolicited pop-up windows |
| `desktop_default` | `Boolean` | `false` | Requests desktop User-Agent on new tabs by default |
| `dark_websites` | `Boolean` | `true` | Applies WebView dark rendering where supported |
| `save_passwords` | `Boolean` | `true` | Password manager toggle |

### 4.4 Tabs, Groups & Accessibility
| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `inactive_tab_days` | `Int` | `21` | Threshold for inactive tab management |
| `auto_open_tab_groups` | `Boolean` | `false` | Automatically expands newly opened tab groups |
| `default_zoom_pct` | `Int` | `100` | Default WebView page zoom clamped to `50..200` |
| `show_zoom_in_menu` | `Boolean` | `false` | Surfaces quick zoom controls in the overflow menu |
| `force_enable_zoom` | `Boolean` | `false` | Allows pinch-to-zoom even on viewport-locked pages |
| `simplified_view` | `Boolean` | `false` | Optional simplified reading preference |

### 4.5 Steroids Permissions, Languages & Downloads
| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `steroids_location` | `Boolean` | `false` | Optional location sharing toggle for AI prompts |
| `steroids_mic` | `Boolean` | `true` | Enables voice microphone trigger inside Steroids UI |
| `steroids_share_tab` | `Boolean` | `true` | Attaches active tab context by default when opening Steroids |
| `offer_translate` | `Boolean` | `true` | Shows Translate option inside browsing menus |
| `ask_download_location` | `Boolean` | `false` | Prompts before saving downloads |
| `preferred_languages` | `String` | `"English (US)||English (UK)||English"` | `||`-delimited preferred content languages list |

---

## 5. Local Persistence (`ChromeStore.kt`)

`ChromeStore.kt` stores structured user collections strictly inside private app storage (`SharedPreferences` + JSON serialization via `org.json`):

- **Open Tabs & Active Selection:** Persists normal tabs across app restarts while keeping Incognito tabs ephemeral/isolated.
- **Tab Groups:** Persists group names, `TabGroupColor` IDs, and timestamps so groups survive process death.
- **Bookmarks:** Add, update, check-if-bookmarked (for toggling `ic_star` vs. `ic_star_filled`), list, and delete entries.
- **History:** Appends non-Incognito page loads with title, URL, and visit timestamp; supports search and single-item/full deletion.
- **Recently Closed Tabs:** Pushes closed standard tabs onto a capped stack so users can restore accidentally closed pages instantly.
- **Downloads:** Records metadata for files downloaded through the browser so `DownloadsActivity` displays file size, status, and tap-to-open actions.
- **Custom NTP Shortcuts:** Supports adding, removing, and reordering quick-launch shortcut tiles displayed on the New Tab Page.

Using `org.json` rather than a heavy ORM eliminates annotation processing, cuts build time, reduces APK size, and guarantees fast reads on Android 6.0 devices.

---

## 6. Main Browser Shell (`MainActivity.kt`)

`MainActivity.kt` coordinates the entire primary browsing workspace inside `activity_main.xml`:

1. **Dual Mode Rendering:** Switches smoothly between the native **New Tab Page (NTP)** / **Incognito NTP** overlay and the live `WebView` surface depending on `tab.isNewTab`.
2. **Dynamic Toolbar Placement:** Reads `ChromePrefs.getAddressBarPosition(this)` so users can browse comfortably with either a **Top** or **Bottom** address bar.
3. **WebView Configuration & Security:**
   - Applies `ChromePrefs.isJsEnabled`, `isBlockPopupsEnabled`, `isThirdPartyCookiesEnabled`, `getDefaultZoomPercent`, `isForceEnableZoom`, and `isDarkWebsitesEnabled` (guarded for API level support).
   - Intercepts subresource requests via `shouldInterceptRequest` and returns `AdBlocker.emptyResponse()` when `isAdBlockEnabled` is on and `AdBlocker.isAdOrTracker(url)` matches.
   - Injects `AdBlocker.injectCookieDismiss(view)` after page load completes when ad/annoyance blocking is active.
   - Respects per-tab `desktopMode` User-Agent toggling without restarting the entire app.
4. **Pull-to-Refresh:** Wrapped cleanly with `SwipeRefreshLayout` so downward swipes reload the active page reliably without interfering with internal vertical scroll containers.
5. **Find in Page:** Uses `WebView.findAllAsync()` and `findNext(forward)` with match count indicators and clear close action.
6. **Overflow Menu (`popup_chrome_menu.xml`):** Anchors cleanly beside the `⋮` button with tactile fade/scale motion from `UiAnimUtil.kt`, providing single-tap access to every core Chrome feature.
7. **Share & Translate:** Uses Android's native `Intent.ACTION_SEND` share sheet and opens Google Translate URL wrapping for quick one-tap page translation.
8. **Tab Context Handoff:** Passes active tab title, URL, and extracted page text summary into `SteroidsSheetDialog` when `steroids_share_tab` is enabled.

---

## 7. New Tab Page, Omnibox & Animations

### New Tab Page (NTP)
- Rounded centerpiece visual and pill-shaped Omnibox (`bg_omnibox_pill.xml`).
- Quick action buttons inside the Omnibox: `+` (new/attach), **Voice Search** (`ic_mic`), and **Visual Search / Lens** (`ic_lens`).
- Pill buttons directly beneath the Omnibox (`bg_ntp_action_pill.xml`): **`AI Mode`** (opens Steroids on Chrome) and **`Incognito`** (opens an isolated Incognito tab).
- Four-column circular **Shortcuts** container (`bg_chrome_card_24.xml`, `item_shortcut.xml`) with automatic favicons via `FaviconLoader.kt`.
- **Discover** story cards (`item_discover_card.xml`) toggleable via **Customise NTP** (`dialog_customise_ntp.xml`).

### Omnibox Smart Resolution
When the user submits text inside the Omnibox:
- Full URLs (`http://`, `https://`, `chrome://`) load directly.
- Bare domain-like inputs (e.g., `wikipedia.org`, `192.168.1.1:8080`) prepend `https://` (or `http://` for private LAN hosts via `NetworkPolicy.isPrivateLanHost`).
- Everything else is URL-encoded and substituted into `ChromePrefs.getSearchEngine(ctx).searchUrlTemplate`.

### Live Suggestions (`item_omnibox_suggestion.xml`)
As the user types, the Omnibox filters matching entries from **Bookmarks**, **History**, and **Shortcuts**, plus a quick "Search for …" row and insert-arrow button (`ic_arrow_insert.xml`).

### Native XML Animations (`UiAnimUtil.kt`)
All animations operate on hardware-accelerated view properties (`alpha`, `translationY`, `scaleX`, `scaleY`) with short, snappy durations so transitions remain fluid on 60 Hz Android 6.0 hardware and 120 Hz modern displays alike.

---

## 8. Tabs, Tab Groups & Incognito Mode

### Tab Switcher Architecture
The tab switcher presents three Chrome-faithful views selected via the top segmented toggle track (`bg_switcher_toggle_track.xml` / `bg_switcher_toggle_selected.xml`):

1. **Standard Tabs:** Displays non-Incognito `BrowserTab` cards (`item_tab_card.xml`) with favicon, title, domain preview, active highlight (`bg_tab_card_selected.xml` vs. `bg_tab_card_normal.xml`), and close button.
2. **Incognito Tabs:** Switches to dark Incognito surface styling (`ic_incognito`) keeping private tabs completely separated from normal browsing history and recently closed lists.
3. **Tab Groups (`item_tab_group.xml`):** Renders named, color-coded group cards (`TabGroupColor` palette) showing member tab counts and one-tap expand/open actions.

### Managing Tab Groups (`dialog_tab_group.xml`)
- Tap **Add tab to group** in the overflow menu (or create a group in the Tab Groups pane).
- Choose a custom title (optional) and one of the 9 Chrome group colors (`grey`, `blue`, `red`, `yellow`, `green`, `pink`, `purple`, `cyan`, `orange`).
- Rename, recolor, add more tabs, or ungroup anytime without losing open tab URLs.
- Closing a normal tab records it in `ClosedTabItem` so it can be restored immediately from **Recent tabs**.

### Bottom Tab Count Badge
The bordered rounded square (`bg_tab_count_box.xml`) in the toolbar displays the live count of open tabs in the active mode (normal or Incognito) and animates subtly on tab creation/closure.

---

## 9. Productivity Manager Activities

Four dedicated activities share `activity_list_page.xml`, `item_browser_list_row.xml`, and `BrowserListRowAdapter.kt` for cohesive Chrome styling and minimal XML duplication, paired with `DeleteDataActivity.kt` for granular clearing:

| Activity | Layout | Core Capabilities |
| :--- | :--- | :--- |
| **`BookmarksActivity`** | `activity_list_page.xml` | Displays saved `BookmarkItem` entries with favicons, folder label (`Mobile bookmarks`), search filter, tap-to-open back into `MainActivity`, and delete action |
| **`HistoryActivity`** | `activity_list_page.xml` | Displays chronological `HistoryItem` rows with timestamps, live search filtering, tap-to-open, single-entry deletion, and quick link to **Delete browsing data** |
| **`RecentTabsActivity`** | `activity_list_page.xml` | Displays `ClosedTabItem` records so users can reopen accidentally closed tabs in one tap |
| **`DownloadsActivity`** | `activity_list_page.xml` | Displays `DownloadItem` records with file name, formatted byte size, completion status, and safe viewer handoff |
| **`DeleteDataActivity`** | `activity_delete_data.xml` | Checkboxes for Browsing history, Cookies & site data, Cached images & files, and Closed tabs/sessions with explicit confirmation action |

All secondary activities inherit the app's active Light/Dark theme via `ChromePrefs.applyThemeMode()` and provide clear back navigation to `MainActivity`.

---

## 10. Chrome-Style Settings (`SettingsActivity.kt`)

`SettingsActivity.kt` implements Chrome's modern grouped rounded card aesthetic using four dedicated drawable backgrounds:
- `bg_settings_item_single.xml` — standalone row with all 4 corners rounded
- `bg_settings_item_top.xml` — first item in a multi-row card
- `bg_settings_item_mid.xml` — middle item in a multi-row card
- `bg_settings_item_bottom.xml` — final item in a multi-row card

### Built-In Settings Search
The top search input filters across all Settings screens and deep rows (including **Steroids in Chrome**, **Ad Blocker**, **Address bar position**, **Page zoom**, **Privacy & security**, and **Updates & installer**), allowing instant jump navigation without hunting through nested submenus.

### Settings Screen Map
| Screen ID / Section | Configurable Options |
| :--- | :--- |
| **Root Overview** | Search engine, Steroids in Chrome, Privacy & security, Safety Check, Appearance, Accessibility, Tabs & tab groups, Site settings, Languages, Downloads, **Updates & installer**, About Chrome on Steroids |
| **Search Engine** | Radio selector across Google, Brave, Microsoft Bing, Yahoo!, and DuckDuckGo |
| **Steroids in Chrome** | Routing summary badge; toggles for Kilo Gateway, OVHcloud AI, Pollinations.ai, AI Horde; encrypted API key dialogs for Sandbase, Google Gemini, and Custom OpenAI-compatible endpoints; live `/models` fetch; Single-Model Override picker; active-tab/mic/location defaults; metrics reset; usage log viewer |
| **Privacy & Security** | Ad & tracker blocker toggle, HTTPS-first toggle, Do Not Track, Third-party cookies, Preload pages, Lock Incognito, Safe Browsing mode, Secure DNS mode, Password breach warnings, jump to **Delete browsing data** |
| **Safety Check** | Local audit summary card (`bg_safety_good.xml`) verifying ad blocker status, HTTPS-first policy, safe browsing mode, and available app updates |
| **Appearance** | Theme (`System`, `Light`, `Dark`), Address bar position (`Top` / `Bottom`), Toolbar shortcut toggle & action picker, Bottom toolbar toggle, Steroids button toggle, Homepage toggle & URL, Dark websites toggle, NTP shortcuts & Discover toggles |
| **Accessibility** | Default page zoom (`50%–200%`), Show zoom in menu, Force enable zoom, Simplified view |
| **Tabs & Tab Groups** | Inactive tab threshold (days), Auto-open tab groups toggle |
| **Site Settings** | JavaScript toggle, Block pop-ups, Desktop site default |
| **Languages** | Offer translate toggle, Preferred languages list |
| **Downloads** | Ask where to save files toggle |
| **`SCREEN_UPDATES` (`Updates & installer`)** | Installed version display (`v0.10` / `versionCode 10`), live **Check for updates** action querying `ChromeUpdater.checkForUpdates()`, latest release card with summary/size/SHA-256 status, **Download & Install** trigger with progress bar dialog, Android 8.0+ **Install unknown apps** permission status & Settings shortcut, and link to GitHub Releases |
| **About** | App name (`Chrome on Steroids`), version (`0.10`), version code (`10`), distribution channel (`github`), quick **Check for updates** row, open-source GPL-3.0 notice, Help Center & repository links |

---

## 11. Steroids on Chrome AI System (`SteroidsAiRouter.kt`)

For full architecture diagrams, scoring equations, and contributor instructions, see [AI_SYSTEM.md](AI_SYSTEM.md). Summary of key behaviors:

- **UI Entry Point:** `SteroidsSheetDialog.kt` inflates `dialog_steroids_sheet.xml` and displays `item_ai_message.xml` bubbles inside a rounded Chrome-style bottom sheet featuring the custom `ic_steroids` vector logo.
- **Default Keyless Tier Order:**
  1. `kilo` — **Kilo Gateway** (`https://api.kilo.ai/api/gateway`, anonymous bearer)
  2. `ovh` — **OVHcloud AI** (`https://oai.endpoints.kepler.ai.cloud.ovh.net/v1`, keyless)
  3. `pollinations` — **Pollinations.ai** (`https://text.pollinations.ai/openai`, `"private": true`)
  4. `aihorde` — **AI Horde** (`https://aihorde.net/api/v2/generate/text/async`, async polling)
- **Optional Encrypted BYOK Providers:**
  - `gemini` — **Google Gemini** (`https://generativelanguage.googleapis.com/v1beta`, default `gemini-2.5-flash-lite`)
  - `sandbase` — **Sandbase** (`https://api.sandbase.ai/v1`, default `alibaba/qwen3.7-flash`)
  - `custom_openai` — Any OpenAI-compatible `/v1` server (`https://` for public hosts; `http://` allowed for private LAN/loopback hosts)
- **Adaptive Scoring & Failover:** Bayesian-smoothed reliability (`+ 2.0` prior weight), EWMA rate (`0.7 / 0.3`), rolling latency bonus (`+6` under 3s, `-8` over 12s), and cooldown penalty (`-60` for `60s` on HTTP 429 or `30s` after 2 consecutive failures).
- **Live Catalog Pre-Warmup:** `ChromeApp.onCreate()` calls `SteroidsAiRouter.preWarmProviderCatalogs(this)` on `Dispatchers.IO` with a 30-minute TTL (`LIVE_CATALOG_TTL_MS`).
- **Response Cleanup:** Strips `<think>...</think>` blocks and handles `reasoning_content` / legacy `text` fallbacks cleanly.
- **Usage Log Cap:** Keeps the latest **60** request summaries (no full responses stored) with 70-character prompt snippets.

---

## 12. Privacy, Ad Blocking & Cookie Dismissal (`AdBlocker.kt`)

`AdBlocker.kt` provides zero-dependency request interception directly inside the browser without requiring external filter downloads or background VPN services:

### 12.1 Domain & Subdomain Matching (`BLOCK_DOMAINS`)
Uses a constant-time `HashSet` of 55+ major ad networks, trackers, analytics pixels, and intrusive consent platforms — including `doubleclick.net`, `googlesyndication.com`, `googleadservices.com`, `adnxs.com`, `rubiconproject.com`, `pubmatic.com`, `openx.net`, `criteo.com`, `taboola.com`, `outbrain.com`, `google-analytics.com`, `googletagmanager.com`, `hotjar.com`, `clarity.ms`, `mixpanel.com`, `amplitude.com`, `connect.facebook.net`, `ads.tiktok.com`, `cookiebot.com`, `onetrust.com`, and `usercentrics.eu`.

Matching walks every parent domain suffix (`sub.a.example.com` → `a.example.com` → `example.com`) so tracker subdomains are caught automatically.

### 12.2 Host Prefix & Path Heuristics
- Blocks hosts starting with `ads.`, `adservice.`, or `telemetry.`.
- Blocks URLs containing `/pagead/`, `/doubleclick/`, `/adsense/`, `/adserver/`, `/popunder`, `/prebid`, or `/openrtb`.
- Returns `emptyResponse()` (`WebResourceResponse("text/plain", "utf-8", ByteArray(0))`) so blocked requests resolve instantaneously with zero network traffic.

### 12.3 Cookie Consent Banner Dismissal (`injectCookieDismiss`)
After page finish, `AdBlocker.injectCookieDismiss(webView)` runs an idempotent script (`window.__cosCookieCleaned`) targeting common consent overlays (`#onetrust-banner-sdk`, `#CybotCookiebotDialog`, `.fc-consent-root`, `.qc-cmp2-container`, `.cc-window`, `.cc-banner`, and generic `cookie-banner` IDs/classes) and re-runs once after `900 ms` to catch late-injected banners.

---

## 13. Security, Encryption & Transport Guards (`KeystoreCrypto`, `NetworkPolicy`)

### 13.1 `KeystoreCrypto.kt`
- Encrypts sensitive strings (Sandbase, Gemini, and Custom OpenAI API keys) inside `SharedPreferences` using Android Keystore (`AES/GCM/NoPadding`) with unique random IVs per write.
- Provides `getDecryptedOrMigrate()` so any legacy plaintext value is transparently upgraded to encrypted storage on first read.
- Provides safe handling across Android 6.0 (API 23) through Android 16 (API 36).

### 13.2 `NetworkPolicy.kt`
- `isPrivateLanHost(rawHost)` accurately identifies `localhost`, `127.0.0.1`, `::1`, `*.local`, `*.lan`, RFC 1918 IPv4 ranges (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`), link-local `169.254.0.0/16`, and IPv6 link-local/ULA prefixes (`fe80:`, `fc`, `fd`).
- `isHttpsOrPrivateLanUrl(url)` returns `true` only for `https://` URLs with non-blank hosts or `http://` URLs targeting private LAN hosts. Rejects `file://`, `javascript:`, `ftp://`, and public `http://` endpoints.

### 13.3 Manifest & Provider Hardening
- `FileProvider` is registered under `${applicationId}.fileprovider` with `android:exported="false"` and `android:grantUriPermissions="true"`, exposing only explicitly mapped cache paths via `res/xml/file_paths.xml` (`<cache-path name="cache" path="." />`).
- `dependenciesInfo.includeInApk = false` in `app/build.gradle.kts` prevents encrypted dependency metadata blobs inside published release APKs.

---

## 14. In-App APK Updater & Installer (`ChromeUpdater.kt`)

Modeled after the predecessor project's reliable updater, `ChromeUpdater.kt` delivers end-to-end self-updating without relying on any app store:

### 14.1 Update Discovery Pipeline
1. **Primary Feed (`fetchFromUpdateFeed`):** Fetches `https://frosty-sys.github.io/CHROMEonSTEROIDS/update.json` via OkHttp with `Cache-Control: no-cache` and `User-Agent: ChromeOnSteroids/0.10`.
2. **Fallback Feed (`fetchFromGitHubApi`):** If GitHub Pages is unreachable, queries `https://api.github.com/repos/frosty-sys/CHROMEonSTEROIDS/releases/latest` directly.
3. **Asset Scoring (`pick_best_apk` mirror logic):** Ignores any F-Droid APK and prefers `ChromeOnSteroids-v<ver>-github.apk` → `chromeonsteroids*github*.apk` → `*github*.apk` → any non-F-Droid APK.
4. **Checksum Discovery:** Reads `sha256` directly from `update.json`, or downloads `SHA256SUMS.txt` from the matching release to extract the 64-hex lowercase digest for the exact APK filename.

### 14.2 Upgrade Comparison (`isNewer`)
- First checks `remoteCode > BuildConfig.VERSION_CODE` when `version_code` is provided by `update.json`.
- Then compares numeric segments of `remoteVersion` vs. `BuildConfig.VERSION_NAME` (stripping leading `v`/`V`, splitting on `.`, `-`, `_`). Example: `0.02 > 0.01`, `1.0.1 > 1.0`.

### 14.3 Streaming Download & Fail-Closed SHA-256 Verification
- Enforces HTTPS (`require(info.apkUrl.startsWith("https://"))`).
- Cleans older APKs inside `context.cacheDir/updates/` so cache never accumulates stale binaries.
- Streams bytes through a 16 KB buffer into `<apkName>.part` while updating `MessageDigest.getInstance("SHA-256")` incrementally.
- Reports live progress (`downloadedBytes`, `totalBytes`, status string) to a non-cancelable-outside horizontal `ProgressBar` dialog with an explicit **Cancel** button that cancels the coroutine `Job`.
- Compares actual vs. expected SHA-256 digest when published; on mismatch, deletes `.part` immediately and refuses to launch the installer.
- Atomically renames `.part` to the final APK file only after download and checksum verification succeed.

### 14.4 Android 6.0+ & Android 8.0+ Installer Handoff
- `canInstallApks(context)` returns `true` automatically below Android 8.0 (`API < 26`), and checks `packageManager.canRequestPackageInstalls()` on Android 8.0+.
- When unknown-source permission is disabled, displays a clear confirmation dialog launching `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` scoped to `package:${activity.packageName}`.
- Once allowed, creates a scoped `content://` URI via `FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", apkFile)` and starts `Intent.ACTION_VIEW` with MIME type `application/vnd.android.package-archive`, `FLAG_ACTIVITY_NEW_TASK`, and `FLAG_GRANT_READ_URI_PERMISSION`.

---

## 15. Android 6.0+ Compatibility Strategy

Chrome on Steroids is built specifically to stay reliable across **14 Android API generations (`API 23` → `API 36`)**:

| Platform Area | API 23–25 (Android 6.0–7.1) | API 26+ (Android 8.0+) |
| :--- | :--- | :--- |
| **APK Signing Schemes** | `v1` (JAR signing) required | `v2` & `v3` verified in CI (`build.yml`) |
| **Unknown-Source Installs** | System global toggle (no per-app API) | `REQUEST_INSTALL_PACKAGES` + `canRequestPackageInstalls()` |
| **APK Installer URI** | `FileProvider` `content://` (no `FileUriExposedException` anywhere) | `FileProvider` `content://` with `FLAG_GRANT_READ_URI_PERMISSION` |
| **Vector Drawables** | `vectorDrawables.useSupportLibrary = true` | Native vector rendering |
| **App Launcher Icon** | Legacy `mipmap-*` fallback assets | Adaptive icon foreground/background layers |
| **Theme Switching** | `AppCompatDelegate.setDefaultNightMode()` | `AppCompatDelegate` + system dark sync |
| **Networking** | `OkHttp` + `HttpURLConnection` (Java 11 bytecode target) | Same unified stack |

---

## 16. Resources, XML Layouts & Custom Assets

### 16.1 Complete Layout Inventory (17 XML Layouts)
| Layout File | Used By |
| :--- | :--- |
| `activity_main.xml` | `MainActivity` (NTP, Omnibox, WebView, bottom bar, tab switcher overlay) |
| `activity_settings.xml` | `SettingsActivity` (toolbar, search field, scrollable grouped cards) |
| `activity_list_page.xml` | `BookmarksActivity`, `HistoryActivity`, `RecentTabsActivity`, `DownloadsActivity` |
| `activity_delete_data.xml` | `DeleteDataActivity` |
| `dialog_customise_ntp.xml` | Customise New Tab Page modal |
| `dialog_steroids_sheet.xml` | `SteroidsSheetDialog` bottom sheet AI assistant |
| `dialog_tab_group.xml` | Tab group create/edit/color modal |
| `item_ai_message.xml` | Message bubble row in `SteroidsSheetDialog` |
| `item_browser_list_row.xml` | Shared row layout for Bookmarks, History, Recent Tabs & Downloads |
| `item_discover_card.xml` | Discover story card on New Tab Page |
| `item_omnibox_suggestion.xml` | Live suggestion row beneath Omnibox |
| `item_settings_row.xml` | Single clickable/toggleable row inside grouped Settings cards |
| `item_settings_section.xml` | Section header label inside `SettingsActivity` |
| `item_shortcut.xml` | Circular favicon shortcut tile on NTP |
| `item_tab_card.xml` | Tab preview card in Tab Switcher |
| `item_tab_group.xml` | Expandable Tab Group header row |
| `popup_chrome_menu.xml` | Overflow `⋮` popup menu mirroring Chrome |

### 16.2 Key Drawable & Graphic Assets
- **Branding & Logos:** `ic_chrome_steroids_src.jpg`, `img_steroids_hero_logo.jpg`, `ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_steroids.xml`.
- **Card & Pill Shapes:** `bg_chrome_card_24.xml`, `bg_chrome_menu.xml`, `bg_circle_surface.xml`, `bg_ntp_action_pill.xml`, `bg_omnibox_pill.xml`, `bg_safety_good.xml`, `bg_settings_item_{top,mid,bottom,single}.xml`, `bg_steroids_input.xml`, `bg_steroids_sheet.xml`, `bg_switcher_add_pill.xml`, `bg_switcher_toggle_{selected,track}.xml`, `bg_tab_card_{normal,selected}.xml`, `bg_tab_count_box.xml`, `bg_tab_group_row.xml`.
- **Icons:** Complete crisp vector set (`ic_add`, `ic_ai_search`, `ic_arrow_back`, `ic_arrow_forward`, `ic_arrow_insert`, `ic_check`, `ic_check_circle`, `ic_close`, `ic_delete`, `ic_desktop`, `ic_download`, `ic_download_done`, `ic_edit`, `ic_expand_more`, `ic_find_in_page`, `ic_folder`, `ic_globe`, `ic_google_g`, `ic_help`, `ic_history`, `ic_home`, `ic_incognito`, `ic_info`, `ic_lens`, `ic_lock`, `ic_mic`, `ic_more_vert`, `ic_new_window`, `ic_person`, `ic_plus_box`, `ic_prompt_arrow`, `ic_recent_tabs`, `ic_refresh`, `ic_search`, `ic_send_up`, `ic_settings`, `ic_share`, `ic_star`, `ic_star_filled`, `ic_steroids`, `ic_tab_groups`, `ic_translate`, `ic_tune`).

---

## 17. Showcase Website & 37-Guide Help Center

### 17.1 Showcase & Download Site (`website/`)
- Pure static HTML (`index.html`), CSS (`styles.css`), and vanilla JS (`app.js`) — **zero npm, bundler, or Node build step**.
- Automatically adapts between **Light** and **Dark** themes.
- Renders interactive HTML/CSS replicas of Chrome on Steroids screens (NTP/Omnibox, Steroids AI sheet, Tabs & Groups, Overflow Menu, Privacy/Appearance, Accessibility Zoom) while real device screenshots are prepared (**"Screenshots coming soon"** placeholder).
- Fetches live release metadata from `update.json` (with fallback defaults synchronized by `bump_version.py`), displaying version (`v0.10`), download button for `ChromeOnSteroids-v0.10-github.apk`, source archive link, and SHA-256 verification info.

### 17.2 Searchable 37-Guide Help Center (`website/help/`)
Contains **37 dedicated guide HTML pages**, plus `index.html`, `search-index.js`, `help.css`, and `help.js`:
- **Onboarding & Installs:** `getting-started.html`, `first-launch-overview.html`, `android-6-compatibility.html`, `installation-and-apk.html`, `updates-and-checksums.html`
- **NTP & Omnibox:** `new-tab-page.html`, `customise-ntp.html`, `shortcuts-and-discover.html`, `omnibox-and-search.html`, `voice-and-visual-search.html`, `address-bar-position.html`
- **Tabs & Browsing Tools:** `tabs-and-switcher.html`, `tab-groups.html`, `incognito-mode.html`, `recently-closed-tabs.html`, `overflow-menu.html`, `find-in-page.html`, `desktop-site-and-zoom.html`, `share-and-translate.html`
- **Saved Data:** `bookmarks.html`, `browsing-history.html`, `downloads-manager.html`, `delete-browsing-data.html`
- **Steroids AI:** `steroids-overview.html`, `free-ai-router.html`, `attached-tab-context.html`, `byok-sandbase-gemini.html`, `custom-openai-endpoint.html`
- **Privacy, Settings & Help:** `privacy-and-security.html`, `ad-and-tracker-blocker.html`, `safety-check.html`, `site-settings-and-languages.html`, `settings-overview.html`, `appearance-and-themes.html`, `accessibility-and-zoom.html`, `default-browser-and-notifications.html`, `troubleshooting-and-faq.html`

---

## 18. CI/CD, Signing, Fastlane & Release Automation

### 18.1 Workflows (`.github/workflows/`)
| Workflow | Trigger | Actions Performed |
| :--- | :--- | :--- |
| **`build.yml`** | Push / PR / Tag (`v*`) / Manual dispatch | Auto-detects `VERSION_NAME` & `VERSION_CODE` from `app/build.gradle.kts`; validates Fastlane metadata (`fastlane/metadata/android/en-US/`); builds **`:app:assembleGithubRelease`** only (no F-Droid artifact); locates APK cleanly across `github/release`, `release`, and fallback `find`; decodes keystore (`KEYSTORE_BASE64`), runs `zipalign` + `apksigner` (`v1 + v2 + v3`); packages `ChromeOnSteroids-v${VERSION_NAME}.source-code.zip`; writes `SHA256SUMS.txt`; uploads build artifacts; creates/updates GitHub Release from `app/releases/RELEASE_NOTES_v${VERSION_NAME}.md`; attaches missing assets to the newest published release automatically |
| **`deploy-website.yml`** | Push to `website/`, `app/releases/`, or after `build.yml` | Copies `website/` + `website/help/`; executes `.github/scripts/generate_update_feed.py` to generate `update.json`, `description.txt`, `description.html`, and mirrored `SHA256SUMS.txt`; deploys to GitHub Pages |
| **`bump-version.yml`** | Manual `workflow_dispatch` | Runs `.github/scripts/bump_version.py` to keep version numbers synchronized across the repository |

### 18.2 Root Cause of Previous `build.yml` Failure (Fixed)
Previously, an external commit replaced `build.yml` with a legacy workflow running `:app:assembleRelease` and searching only `app/build/outputs/apk/release`, which does not exist when Gradle `productFlavors` (`github`, `fdroid`) are defined — outputs live at `app/build/outputs/apk/github/release/`. The rewritten `build.yml` builds `:app:assembleGithubRelease` explicitly, auto-detects the real version from `app/build.gradle.kts`, drops F-Droid outputs completely, validates Fastlane metadata, and checks flavor output paths reliably.

### 18.3 Required GitHub Actions Secrets (For Signed Releases)
| Secret | Purpose |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64-encoded release `.jks` keystore |
| `KEYSTORE_PASSWORD` *(or `STORE_PASSWORD`)* | Keystore password |
| `KEY_PASSWORD` | Signing key password |
| `KEY_ALIAS` | Key alias (defaults to `upload` if omitted) |

### 18.4 Fastlane Metadata (`fastlane/metadata/android/en-US/`)
- `title.txt` — `Chrome on Steroids`
- `short_description.txt` — Concise listing summary (`<= 80` characters)
- `full_description.txt` — Full feature overview
- `changelogs/<versionCode>.txt` — Release notes matching `app/build.gradle.kts` `versionCode` (starting with `changelogs/1.txt` for `v0.01`)

### 18.5 Automation Scripts (`.github/scripts/`)
- `bump_version.py` — Updates or verifies (`--sync-current`) `versionName` / `versionCode` across Gradle, `website/index.html`, `website/app.js`, all `website/help/*.html`, `.github/ISSUE_TEMPLATE/bug_report.yml`, `SECURITY.md`, and `ChromeUpdater.kt` `USER_AGENT`.
- `generate_update_feed.py` — Builds `update.json`, `description.txt`, `description.html`, and mirrors `SHA256SUMS.txt` from the latest GitHub Release or falls back to local `app/releases/RELEASE_NOTES_v*.md`. Extracts crisp one-sentence summaries between `<!-- SUMMARY_START -->` and `<!-- SUMMARY_END -->`.
- `append_release_changelog.py` — Appends commit summaries to release notes markdown files during automated releases.

---

## 19. Build, Testing & Debugging Guide

### Standard Local Commands
```bash
# Build debug APK (GitHub flavor)
./gradlew :app:assembleGithubDebug

# Install debug build on connected device / emulator
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk

# Build release APK locally (unsigned unless signing env vars are set)
./gradlew :app:assembleGithubRelease

# Run local JVM / Robolectric unit tests
./gradlew :app:testGithubDebugUnitTest

# Check Python release scripts syntax
python3 -m py_compile .github/scripts/*.py

# Check version sync across repo without modifying files
python3 .github/scripts/bump_version.py --sync-current

# Serve showcase site & 37-guide Help Center locally
python3 -m http.server -d website 8080
```

### Viewing Logs via `adb logcat`
```bash
adb logcat | grep -iE "chromeonsteroids|ChromeUpdater|SteroidsAi|AndroidRuntime"
```

### Verifying APK Signatures & Checksums
```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
apksigner verify --verbose --print-certs ChromeOnSteroids-v0.10-github.apk
```

---

## 20. Troubleshooting Matrix

| Symptom | Probable Cause | Recommended Solution |
| :--- | :--- | :--- |
| APK refuses to install ("App not installed") | Signature conflict with debug build, low storage, or corrupted download | Verify `SHA256SUMS.txt`, free storage, uninstall differently signed builds first |
| Android 8.0+ blocks in-app update | Unknown-source permission disabled for Chrome on Steroids | Tap **Open Settings** when prompted and toggle **Allow from this source** |
| Updater reports "SHA-256 checksum mismatch" | Interrupted download or mismatched checksum on mirror | Retry download on stable Wi-Fi or grab APK directly from GitHub Releases |
| `update.json` unreachable | Temporary GitHub Pages outage | `ChromeUpdater` automatically falls back to GitHub Releases REST API |
| Steroids AI says all providers disabled | All toggles switched off in Settings | Enable at least one free provider in **Settings → Steroids in Chrome** |
| Custom OpenAI URL rejected | Public endpoint used `http://` instead of `https://` | Use `https://` for public domains; `http://` is allowed only on private LAN IPs |
| Website renders blank or outdated JS on Android 6.0 | Outdated Android System WebView | Update System WebView on supported devices or toggle Desktop Site |
| Ad blocker hides part of a legitimate site layout | Overly broad selector or third-party script dependency | Temporarily toggle off **Ad & tracker blocker** in **Settings → Privacy & security** |
| Release workflow fails finding APK | Looking in `outputs/apk/release` instead of flavor path | Always build `:app:assembleGithubRelease` and inspect `app/build/outputs/apk/github/release/` |

---

## 21. Glossary & Maintenance Checklist

### Glossary
- **BYOK (Bring Your Own Key):** Optional user-supplied API key stored encrypted on-device via `KeystoreCrypto.kt` for Sandbase, Google Gemini, or a custom OpenAI-compatible server.
- **EWMA:** Exponentially Weighted Moving Average used by `SteroidsAiRouter` to blend recent success/latency observations smoothly.
- **`FileProvider`:** Android Support/AndroidX content provider that shares app-private cache APKs safely with the system package installer using temporary read grants.
- **NTP (New Tab Page):** Default landing screen displaying Omnibox, shortcut tiles, quick action pills, and Discover feed cards.
- **Omnibox:** Chrome's unified search and URL address bar.
- **Steroids on Chrome:** Chrome on Steroids' bottom-sheet AI assistant powered by `SteroidsAiRouter.kt`.
- **ViewBinding:** Compile-time safe binding between XML layouts and Kotlin code without reflection or Jetpack Compose.

### Pre-Release Checklist (Maintainers)
1. Confirm zero Jetpack Compose imports and clean `:app:assembleGithubRelease` build.
2. Run `python3 .github/scripts/bump_version.py --version <X.Y>` (updates Gradle, website, Help Center, templates, `SECURITY.md`, and `ChromeUpdater.kt`).
3. Write `app/releases/RELEASE_NOTES_v<X.Y>.md` using `app/releases/TEMPLATE.md` including `<!-- SUMMARY_START -->` / `<!-- SUMMARY_END -->`.
4. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
5. Update `CHANGELOG.md` and relevant docs (`README.md`, `documentation.md`, `AI_SYSTEM.md`, `website/help/`).
6. Verify Python scripts with `python3 -m py_compile .github/scripts/*.py`.
7. Push and tag `v<X.Y>` so GitHub Actions builds, validates Fastlane metadata, signs `ChromeOnSteroids-v<X.Y>-github.apk`, packages `ChromeOnSteroids-v<X.Y>.source-code.zip`, writes `SHA256SUMS.txt`, and deploys GitHub Pages `update.json`.

---

## 22. End-to-End User Flows & State Transitions

This section traces the primary user journeys through the Kotlin + XML codebase so contributors and reviewers can follow every intent, store mutation, and UI update.

### 22.1 First Launch Flow
1. `ChromeApp.onCreate()` runs `ChromePrefs.applyThemeMode(this)` to apply the saved Light/Dark/System mode before the first frame paints, then starts `SteroidsAiRouter.preWarmProviderCatalogs(this)` asynchronously on `Dispatchers.IO`.
2. `MainActivity.onCreate()` inflates `activity_main.xml` via `ViewBinding`, initializes `ChromeStore`, loads persisted tabs (creating a default `chrome://newtab` tab if none exist), configures `WebView` settings, attaches click/swipe listeners, and renders the New Tab Page.
3. No login screen, no telemetry consent nag, no personal account banner, and no blocking startup network call slows first launch.

### 22.2 Omnibox Navigation Flow
1. User taps the Omnibox pill on either the NTP or an active webpage.
2. Live suggestions appear in `item_omnibox_suggestion.xml` rows filtered across `ChromeStore` bookmarks, history, and shortcuts.
3. Submitting text executes URL resolution:
   - Explicit scheme (`https://`, `http://`, `chrome://`) → load directly.
   - Domain-like token → prepend `https://` (or `http://` when `NetworkPolicy.isPrivateLanHost(host)` is true).
   - Freeform search query → format into `ChromePrefs.getSearchEngine(this).searchUrlTemplate`.
4. `MainActivity` updates `activeTab.url`, hides the NTP overlay, shows the loading progress bar, calls `webView.loadUrl(resolvedUrl)`, and records non-Incognito page loads into `ChromeStore` history once `onPageFinished` fires.

### 22.3 Steroids on Chrome Assistant Flow
1. User taps the **Steroids** button on the bottom toolbar, the **AI Mode** pill on the NTP, or **Steroids on Chrome** inside the `⋮` overflow menu.
2. `SteroidsSheetDialog` opens using `dialog_steroids_sheet.xml` with smooth slide-up motion (`UiAnimUtil.kt`).
3. If `ChromePrefs.isSteroidsShareTabDefault(ctx)` is enabled and the active tab is not an NTP, a subtle attached-tab chip shows the active page title/URL.
4. User taps a starter prompt chip or types a custom question.
5. `SteroidsSheetDialog` launches a lifecycle-safe coroutine calling `SteroidsAiRouter.generate(ctx, systemPrompt, userPrompt)`.
6. When `Result.success(outcome)` returns, `item_ai_message.xml` renders the response along with a compact badge showing provider, model name, latency (`ms`), and reliability percentage.

### 22.4 Tab Group Lifecycle Flow
1. From an open tab, user taps **⋮ Menu → Add tab to group** (or opens the **Groups** tab in the Tab Switcher).
2. `dialog_tab_group.xml` lets the user pick an existing group or create a new one with a title and one of the 9 `TabGroupColor` swatches.
3. `activeTab.groupId` updates and `ChromeStore` persists both the tab and the group atomically.
4. Returning to the Tab Switcher shows the updated count inside the group card (`item_tab_group.xml`).

### 22.5 In-App Update & Install Flow
1. User navigates to **⋮ Menu → Settings → Updates & installer** (or **Settings → About → Check for updates**).
2. `SettingsActivity` invokes `ChromeUpdater.checkForUpdates()`.
3. `ChromeUpdater` queries `update.json` (fallback: GitHub Releases API), checks `SHA256SUMS.txt` if needed, and computes `isUpdateAvailable` via `isNewer(remoteVersion, remoteCode)`.
4. If an update is available, user taps **Download & Install** → `ChromeUpdater.startUpdateDownloadDialog()`.
5. Download streams over HTTPS into `cacheDir/updates/<apkName>.part` while updating `MessageDigest("SHA-256")` and the live horizontal `ProgressBar`.
6. After successful checksum match, the final APK is renamed into place and the user sees **Update ready to install** with **Install Now**.
7. On Android 8.0+, if `canInstallApks()` is false, the user is guided cleanly to **Install unknown apps** settings; once permitted, `FileProvider` hands the APK URI to Android's native Package Installer.

---

## 23. Detailed CI/CD Workflow Specification (`.github/workflows/build.yml`)

Below is the exact contract enforced by `.github/workflows/build.yml` on every push, pull request, release tag (`v*`), and manual dispatch:

### 23.1 Permissions & Triggers
- Default workflow permission: `contents: read`.
- Release / asset-attachment steps elevate only as required with the repository `GITHUB_TOKEN`.
- Supports `push`, `pull_request`, `workflow_dispatch`, and `v*` tag pushes.

### 23.2 Step-by-Step Pipeline Execution
| Step | Action | Output / Guarantee |
| :---: | :--- | :--- |
| **1** | Checkout repository | Full source tree including `app/`, `fastlane/`, `.github/scripts/` |
| **2** | Set up JDK 17 + Gradle | Cached dependencies for fast incremental CI runs |
| **3** | Auto-detect Version | Parses `versionName` and `versionCode` directly from `app/build.gradle.kts` (no literal `vX.X` anywhere) |
| **4** | Validate Fastlane Metadata | Verifies `title.txt`, `short_description.txt` (`<= 80` chars), `full_description.txt`, and `changelogs/<versionCode>.txt` exist and are non-empty |
| **5** | Build Release Variant | Runs `./gradlew :app:assembleGithubRelease` (**no F-Droid build**) |
| **6** | Locate APK Reliably | Checks `app/build/outputs/apk/github/release/`, then `app/build/outputs/apk/release/`, then fallback `find` excluding `*fdroid*` |
| **7** | Sign & Align (when secrets set) | Decodes `KEYSTORE_BASE64`, runs `zipalign -p 4`, signs via `apksigner` with `v1 + v2 + v3` enabled, and verifies signatures |
| **8** | Package Release Artifacts | Produces `ChromeOnSteroids-v${VERSION_NAME}-github.apk`, `ChromeOnSteroids-v${VERSION_NAME}.source-code.zip`, and `SHA256SUMS.txt` |
| **9** | Upload Workflow Artifacts | Saves APK, source zip, and checksums to GitHub Actions artifacts |
| **10** | Publish / Attach to Release | On tag push, creates/updates the release using `app/releases/RELEASE_NOTES_v${VERSION_NAME}.md`; also ensures missing assets are attached to the newest published release |

### 23.3 Why Flavor Path Lookup Matters
Because `app/build.gradle.kts` declares:
```kotlin
flavorDimensions += "distribution"
productFlavors {
    create("github") { isDefault = true; dimension = "distribution" }
    create("fdroid") { dimension = "distribution" }
}
```
Gradle **never** writes release APKs to `app/build/outputs/apk/release/`. It writes them to `app/build/outputs/apk/github/release/`. The previous external workflow ran `:app:assembleRelease` and searched only `app/build/outputs/apk/release/`, causing the exact failure screenshot reported during development (`find: 'app/build/outputs/apk/release': No such file or directory`). Building `:app:assembleGithubRelease` explicitly and searching `github/release` first eliminates that failure completely.

---

## 24. `update.json` Feed Schema (`generate_update_feed.py`)

When `.github/workflows/deploy-website.yml` runs, `.github/scripts/generate_update_feed.py` writes `update.json` with the following exact JSON schema consumed by both `website/app.js` and `ChromeUpdater.kt`:

```json
{
  "tag_name": "v0.10",
  "version": "0.10",
  "version_code": 10,
  "name": "Chrome on Steroids v0.10",
  "summary": "Initial release of Chrome on Steroids (v0.10, versionCode 10)...",
  "first_sentence": "Initial release of Chrome on Steroids (v0.10, versionCode 10)...",
  "body": "# Chrome on Steroids v0.10\n\n...",
  "published_at": "2026-12-25T00:00:00Z",
  "html_url": "https://github.com/frosty-sys/CHROMEonSTEROIDS/releases/tag/v0.10",
  "apk_url": "https://github.com/frosty-sys/CHROMEonSTEROIDS/releases/download/v0.10/ChromeOnSteroids-v0.10-github.apk",
  "apk_name": "ChromeOnSteroids-v0.10-github.apk",
  "apk_size": 0,
  "sha256": "<64-hex-sha256-when-available>",
  "sha256sums_url": "https://github.com/frosty-sys/CHROMEonSTEROIDS/releases/download/v0.10/SHA256SUMS.txt",
  "source": "GitHub Releases"
}
```

### Legacy Mirror Files
For compatibility with simple curl/script consumers, `generate_update_feed.py` also generates:
- `description.txt` — plain-text release tag, summary, and body.
- `description.html` — HTML mirror path containing release notes.
- `SHA256SUMS.txt` and `update/SHA256SUMS.txt` — mirrored checksum files when available from GitHub Releases or repository root.

### Summary Tag Extraction Rule
Release notes files under `app/releases/RELEASE_NOTES_v<ver>.md` wrap the single-sentence banner summary in HTML comments:
```markdown
<!-- SUMMARY_START -->
> **Concise release summary shown in update.json and website release cards.**
<!-- SUMMARY_END -->
```
`generate_update_feed.py` strips HTML comments from `body` while extracting the crisp text inside the summary markers into `summary` and `first_sentence`.

---

## 25. Repository Cleanup & Migration Audit (`v0.01`)

To establish a clean, single-purpose codebase for **Chrome on Steroids**, the following legacy components from the predecessor repository were removed during the `v0.01` migration:

| Removed Path / Component | Reason Removed |
| :--- | :--- |
| Legacy TV launcher & Jetpack Compose source files | Replaced with pure Kotlin + XML Views browser (`com.frostysys.chrome.*`) |
| Standalone failsafe launcher plugin module | Not applicable to a standalone mobile browser |
| Local Web Companion server & assets | Out of scope for Chrome on Steroids |
| `website/wallpapers/` | Old TV wallpaper gallery assets unused by browser website |
| `website/apps/` & `website/update/plugin.txt` | Old plugin catalog and update feed |
| Old TV screenshots (`shot-*.png`) | Replaced by clean "Screenshots coming soon" placeholder |
| Old release notes (`RELEASE_NOTES_v3.*`, `v4.*`) | Replaced with `app/releases/RELEASE_NOTES_v0.01.md` & `TEMPLATE.md` |
| `.github/workflows/fdroid-repo.yml` | No F-Droid distribution artifact requested |
| `.github/workflows/build4.yml`, `BUILD_TEST.yml`, `screenshots.yml` | Redundant legacy CI workflows replaced by unified `build.yml` |
| Hardcoded personal names / accounts | Removed completely across app UI, defaults, website, and docs |

### Preserved Core Files
- `.github/workflows/build.yml` (rewritten & fixed for Chrome on Steroids)
- `.github/workflows/deploy-website.yml` (updated for Chrome on Steroids website & Help Center)
- `.github/workflows/bump-version.yml` + `.github/scripts/*.py` (updated for Chrome on Steroids)
- `website/` showcase site (refactored) & `website/help/` (37 new Chrome on Steroids guides)
- `AI_SYSTEM.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, `README.md`, `documentation.md`, `LICENSE` (rewritten & expanded)
- `app/build.gradle.kts` `signingConfigs` & `debug.keystore*` (preserved untouched for safe signing)

---

## 26. Dependency Catalog & APK Size Discipline

All dependencies are declared centrally in `gradle/libs.versions.toml` and referenced in `app/build.gradle.kts`:

| Dependency | Purpose | Runtime Size Impact |
| :--- | :--- | :--- |
| `androidx.core:core-ktx` | AndroidX compatibility & Kotlin helpers | Low |
| `androidx.appcompat:appcompat` | Android 6.0+ Activity/Toolbar/Theme support | Moderate |
| `com.google.android.material:material` | Material pills, dialogs, bottom sheets | Moderate |
| `androidx.constraintlayout:constraintlayout` | Flat responsive XML layouts | Low |
| `androidx.recyclerview:recyclerview` | Efficient scrolling for tabs, history, bookmarks, AI chat | Low |
| `androidx.swiperefreshlayout:swiperefreshlayout` | Native pull-to-refresh on WebView | Very Low |
| `androidx.activity:activity-ktx` | Modern Activity result APIs | Very Low |
| `androidx.lifecycle:lifecycle-runtime-ktx` | Coroutine lifecycle integration | Very Low |
| `androidx.webkit:webkit` | Safe WebView feature checks across API 23–36 | Very Low |
| `com.squareup.okhttp3:okhttp` | Streaming HTTPS APK updater & redirects | Low |
| `org.jetbrains.kotlinx:kotlinx-coroutines-*` | Non-blocking IO/Main concurrency | Low |
| **Test only:** `junit`, `androidx.test.*`, `kotlinx-coroutines-test`, `robolectric` | Fast local JVM unit & Robolectric tests | Zero APK impact |

### Packaging Rules
- Excluded duplicate metadata (`META-INF/DEPENDENCIES`, `META-INF/LICENSE*`, `META-INF/NOTICE*`, `META-INF/INDEX.LIST`, `META-INF/*.kotlin_module`).
- `vectorDrawables.useSupportLibrary = true` avoids generating dozens of redundant raster PNGs for crisp icons.
- `isCrunchPngs = false` speeds up CI release builds without degrading custom artwork.

---

## 27. Accessibility & Ergonomics Standards

Every screen and interactive element in **Chrome on Steroids** follows practical mobile accessibility standards:

- **Touch Targets:** Primary toolbar buttons, Omnibox actions, tab close icons, and Settings rows maintain comfortable `>= 48dp` interactive targets.
- **Content Descriptions:** Image buttons and vector icons expose concise `contentDescription` strings for TalkBack screen readers.
- **Text & Page Scaling:** `ChromePrefs.getDefaultZoomPercent()` adjusts page zoom smoothly between `50%` and `200%`, and `isForceEnableZoom()` overrides pages that disable pinch-to-zoom.
- **Light & Dark Contrast:** Colors in `res/values/colors.xml` and `res/values-night/` maintain readable contrast ratios across NTP cards, Incognito dark surfaces, Omnibox hints, popup menus, and Settings rows.
- **One-Handed Reach:** Users on tall modern screens can switch **Address bar position** to **Bottom** in Settings while keeping tab switching and Steroids AI within thumb reach.

---

## 28. Manual QA Test Matrix (`v0.10`)

Before cutting any tagged release, test the following critical scenarios across at least one older device/emulator (API 23–28) and one modern device (API 33–36):

| # | Test Area | Action | Expected Result |
| :-: | :--- | :--- | :--- |
| 1 | **Cold Start** | Launch freshly installed app | NTP appears immediately in Dark theme with zero crashes and no personal names |
| 2 | **Omnibox Search** | Type `"android developer docs"` and press enter | Opens configured default search engine (`Google` / `Brave` / `Bing` / `Yahoo!` / `DuckDuckGo`) |
| 3 | **Direct URL** | Type `wikipedia.org` | Prepends `https://` and loads page with progress indicator |
| 4 | **Ad Blocker** | Visit an ad-heavy news article with Ad Blocker ON | Known ad/tracker hosts return empty responses and cookie overlays dismiss |
| 5 | **Tabs & Groups** | Open 3 tabs, group 2 with Blue color & title `"Docs"` | Group card appears in Tab Switcher with count `2`; survives app restart |
| 6 | **Incognito** | Open Incognito tab and visit a site | Does not appear in standard History or Recently Closed Tabs |
| 7 | **Bookmarks / History** | Star a page, open Bookmarks & History | Entry appears in both lists; delete removes cleanly |
| 8 | **Find in Page** | Run Find in Page on a long article | Highlights matches and cycles cleanly forward/backward |
| 9 | **Steroids AI (Keyless)** | Tap Steroids icon and send a prompt | Free auto-router answers with provider/model/latency badge |
| 10 | **Steroids AI (BYOK)** | Configure Gemini / Sandbase / local Ollama | API key encrypts via `KeystoreCrypto`; `/models` fetch succeeds |
| 11 | **Settings Search** | Type `"zoom"` or `"update"` in Settings search | Immediately filters and opens matching sub-screen |
| 12 | **In-App Updater** | Open **Settings → Updates & installer** → **Check for updates** | Reads `update.json` (or GitHub API fallback) and reports current/latest version |
| 13 | **Unknown-App Gate** | Trigger install with permission disabled (API 26+) | Opens system toggle for `com.frostysys.chromeonsteroids` |
| 14 | **Checksum Fail-Closed** | Tampered APK / mismatched SHA-256 | `ChromeUpdater` deletes `.part` and blocks installation |
| 15 | **Website & Help Center** | Open `website/index.html` & `website/help/index.html` | Light/Dark toggles work; instant search indexes all 37 guides |
| 16 | **CI Build Workflow** | Trigger `.github/workflows/build.yml` | Builds `:app:assembleGithubRelease`, validates Fastlane, outputs real-version APK + source zip + `SHA256SUMS.txt` |

---

## 29. Version Synchronization Reference

Never edit version strings in only one file. Use `.github/scripts/bump_version.py` so every location stays aligned atomically:

| Target File | Synchronized Field |
| :--- | :--- |
| `app/build.gradle.kts` | `versionName` and `versionCode` |
| `website/index.html` | Hero pill, floating pill, release tag, release title, APK links, cache-busting `?v=` params |
| `website/app.js` | `DEFAULT_TAG` constant |
| `website/help/*.html` | APK download links and `help.css` / `help.js` / `search-index.js` `?v=` params |
| `.github/ISSUE_TEMPLATE/bug_report.yml` | Version placeholder (`e.g., v0.10`) |
| `SECURITY.md` | Supported Versions table row (`Latest`) |
| `app/src/main/java/com/frostysys/chrome/util/ChromeUpdater.kt` | `USER_AGENT` string |

Run verification anytime without mutating files:
```bash
python3 .github/scripts/bump_version.py --sync-current
```
Expected result when everything matches `app/build.gradle.kts`: `DONE (changed=False)`.

---

## 30. Complete 37-Guide Help Center Index

Every guide under `website/help/` is linked from `website/help/index.html` and indexed inside `website/help/search-index.js` for zero-latency client-side search:

### 30.1 Getting Started & Installation
1. `getting-started.html` — Quick orientation to Chrome on Steroids `v0.10`
2. `first-launch-overview.html` — What happens on first launch (theme, NTP, AI pre-warmup)
3. `android-6-compatibility.html` — Android 6.0 Marshmallow (`API 23`) support and WebView notes
4. `installation-and-apk.html` — Installing `ChromeOnSteroids-v0.10-github.apk` via browser or ADB
5. `updates-and-checksums.html` — Using the in-app updater and verifying `SHA256SUMS.txt`

### 30.2 New Tab Page & Omnibox
6. `new-tab-page.html` — Touring the Chrome-style NTP header, Omnibox pill, and action pills
7. `customise-ntp.html` — Toggling shortcuts, Discover cards, and NTP visual options
8. `shortcuts-and-discover.html` — Adding, editing, and managing circular shortcut tiles and cards
9. `omnibox-and-search.html` — Unified URL/search input, suggestions, and default search engines
10. `voice-and-visual-search.html` — Using Voice and Lens triggers from the Omnibox
11. `address-bar-position.html` — Switching between Top and Bottom address bar placement

### 30.3 Tabs, Groups & In-Page Controls
12. `tabs-and-switcher.html` — Managing open tabs across Grid and List switcher views
13. `tab-groups.html` — Creating, naming, recoloring, and organizing color-coded Tab Groups
14. `incognito-mode.html` — Private browsing sessions separated from standard history
15. `recently-closed-tabs.html` — Restoring closed tabs from the Recent tabs manager
16. `overflow-menu.html` — Full breakdown of every action inside the `⋮` popup menu
17. `find-in-page.html` — Searching within loaded webpages and stepping across matches
18. `desktop-site-and-zoom.html` — Requesting Desktop User-Agent and adjusting zoom per tab
19. `share-and-translate.html` — Sharing links via Android Share sheet and quick translation

### 30.4 Saved Data & Productivity Managers
20. `bookmarks.html` — Starring, organizing, searching, and removing saved bookmarks
21. `browsing-history.html` — Reviewing, filtering, opening, and deleting visited URLs
22. `downloads-manager.html` — Viewing downloaded files, sizes, status, and safe opening
23. `delete-browsing-data.html` — Selective clearing of history, cookies, cache, and sessions

### 30.5 Steroids on Chrome AI
24. `steroids-overview.html` — Introducing the Steroids on Chrome bottom sheet assistant
25. `free-ai-router.html` — How Kilo, OVHcloud, Pollinations, and AI Horde failover works
26. `attached-tab-context.html` — Sharing active tab title/URL/context with prompts
27. `byok-sandbase-gemini.html` — Configuring encrypted Sandbase and Google Gemini API keys
28. `custom-openai-endpoint.html` — Connecting Ollama, LM Studio, or any OpenAI-compatible server

### 30.6 Privacy, Security & Site Controls
29. `privacy-and-security.html` — Local-first privacy, Keystore storage, and HTTPS policy
30. `ad-and-tracker-blocker.html` — Domain blocking and automatic cookie-banner dismissal
31. `safety-check.html` — Running local security and update health checks
32. `site-settings-and-languages.html` — JavaScript, pop-ups, desktop defaults, and preferred languages

### 30.7 Appearance, System & Troubleshooting
33. `settings-overview.html` — Navigating grouped Settings cards and using Settings search
34. `appearance-and-themes.html` — Light, Dark, System themes, toolbar toggles, and dark websites
35. `accessibility-and-zoom.html` — Default zoom (`50%–200%`), force-enable zoom, and simplified view
36. `default-browser-and-notifications.html` — Setting Chrome on Steroids as default browser
37. `troubleshooting-and-faq.html` — Solving install, WebView, AI routing, and updater issues

---

## 31. `AndroidManifest.xml` & Component Checklist

When reviewing manifest changes in pull requests, confirm every item below remains accurate:

- **Permissions:**
  - `android.permission.INTERNET` (required for browsing, favicons, AI routing, and updates)
  - `android.permission.ACCESS_NETWORK_STATE` (optional connectivity awareness)
  - `android.permission.REQUEST_INSTALL_PACKAGES` (required on Android 8.0+ for user-initiated in-app updates via `ChromeUpdater.kt`)
  - No broad media/storage scraping permissions (`READ_MEDIA_*`, `MANAGE_EXTERNAL_STORAGE`), no SMS, no contacts, no background location, no `AccessibilityService`.
- **Exported Activities:**
  - Only `MainActivity` exposes the `LAUNCHER` / browser intent filters.
  - Secondary screens (`SettingsActivity`, `BookmarksActivity`, `HistoryActivity`, `RecentTabsActivity`, `DownloadsActivity`, `DeleteDataActivity`) remain internal (`exported="false"`).
- **`FileProvider` Declaration:**
  - Authority: `${applicationId}.fileprovider`
  - `android:exported="false"`
  - `android:grantUriPermissions="true"`
  - Meta-data `@xml/file_paths` mapping `<cache-path name="cache" path="." />` so downloaded update APKs in `cacheDir/updates/` share safely with Android's system Package Installer.

---

## 32. Complete Kotlin Source File Index

```text
app/src/main/java/com/frostysys/chrome/
├── ChromeApp.kt
│   └── Application entry point: theme init + non-blocking AI catalog pre-warmup
├── ai/
│   └── SteroidsAiRouter.kt
│       └── 4 free tiers + Sandbase/Gemini/Custom OpenAI + EWMA scoring + cooldowns
├── data/
│   ├── ChromePrefs.kt
│   │   └── Strongly typed SharedPreferences wrapper for every Settings screen
│   └── ChromeStore.kt
│       └── JSON persistence for tabs, tab groups, bookmarks, history, closed tabs, downloads, shortcuts
├── model/
│   └── ChromeModels.kt
│       └── TabGroupColor, SearchEngine, BrowserTab, TabGroup, BookmarkItem, HistoryItem, etc.
├── ui/
│   ├── BookmarksActivity.kt
│   │   └── Saved bookmarks list, search, open & remove
│   ├── BrowserListRowAdapter.kt
│   │   └── Shared RecyclerView adapter for manager activities
│   ├── ChromeAdapters.kt
│   │   └── Adapters for Tab cards, Tab Groups, Shortcuts, Discover, Omnibox suggestions, AI chat
│   ├── DeleteDataActivity.kt
│   │   └── Selective browsing data wipe screen
│   ├── DownloadsActivity.kt
│   │   └── Downloads list, metadata & open actions
│   ├── HistoryActivity.kt
│   │   └── Timestamped browsing history list & search
│   ├── MainActivity.kt
│   │   └── Primary browser shell, NTP, Omnibox, WebView, Find in Page, Overflow Menu, Tab Switcher
│   ├── RecentTabsActivity.kt
│   │   └── Recently closed tabs restorer
│   ├── SettingsActivity.kt
│   │   └── Grouped Chrome Settings, live search, AI provider manager, Updates & installer, About
│   ├── SteroidsSheetDialog.kt
│   │   └── Rounded Chrome-style AI bottom sheet with active-tab context & prompt chips
│   └── UiAnimUtil.kt
│       └── dp() helper & native spring/fade/slide view animations
└── util/
    ├── AdBlocker.kt
    │   └── Domain/path blocker + idempotent cookie-banner dismissal script
    ├── ChromeUpdater.kt
    │   └── update.json + GitHub API updater, SHA-256 verification & FileProvider installer
    ├── FaviconLoader.kt
    │   └── Async favicon fetching & lightweight memory cache
    ├── KeystoreCrypto.kt
    │   └── Android Keystore AES/GCM secret storage with legacy plaintext migration
    └── NetworkPolicy.kt
        └── Public HTTPS enforcement vs. private LAN / loopback HTTP allowances
```

---

## 33. Code Style & Review Guidelines

### Kotlin & XML Rules
- Prefer explicit, descriptive resource IDs (`snake_case`) and string entries in `res/values/strings.xml`.
- Keep all UI code in classic Android XML + `ViewBinding` — **never** add `@Composable` functions or Compose compiler plugins.
- Always guard API-level methods above `minSdk = 23` using `Build.VERSION.SDK_INT`.
- Use `applicationContext` in singletons (`ChromePrefs`, `ChromeStore`, `SteroidsAiRouter`, `ChromeUpdater`) to prevent `Activity` memory leaks.
- Keep `try`/`catch` blocks tight and surface readable error messages to users when network operations fail.
- Never log full API keys, bearer tokens, cookies, or private browsing history to `logcat`.

### Documentation Sync Rules
When adding or modifying a user-visible feature:
1. Update the matching HTML guide under `website/help/` (and `website/help/search-index.js` if title/keywords change).
2. Add or update the corresponding row in `README.md` and `documentation.md`.
3. If the change affects AI routing or providers, update `AI_SYSTEM.md`.
4. If the change affects permissions, crypto, WebView policy, or updater verification, update `SECURITY.md`.
5. Record the change in `CHANGELOG.md` and the upcoming `app/releases/RELEASE_NOTES_vX.Y.md`.

---

## 34. Licensing, Attribution & Privacy Statement

- **License:** GNU General Public License v3.0 (`GPL-3.0`) — see the root `LICENSE` file for full terms.
- **Community Standards:** Governed by `CODE_OF_CONDUCT.md` (Contributor Covenant v2.1).
- **Security Disclosures:** Governed by `SECURITY.md` (private GitHub Security Advisories recommended).
- **Data Privacy:** Chrome on Steroids collects zero telemetry and requires no account. All local data stays strictly on your Android device. External websites and third-party AI providers follow their own privacy policies and terms of service.

---

## 35. Resumable Downloads Engine (`DownloadEngine.kt`) — v0.08

Chrome on Steroids replaces opaque `DownloadManager` queueing with a persistent, resumable OkHttp download engine (`app/src/main/java/com/frostysys/chrome/download/DownloadEngine.kt`):

### Storage & Permissions
- **Default Destination:** `Downloads/Chrome on Steroids/`
  - **Android 10+ (API 29+):** Writes finalized files via `MediaStore.Downloads` with `RELATIVE_PATH = "Download/Chrome on Steroids"` (zero broad storage permissions required).
  - **Android 6.0–9 (API 23–28):** Prompts for runtime `WRITE_EXTERNAL_STORAGE` (scoped with `android:maxSdkVersion="28"`) and writes directly to `Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)/Chrome on Steroids`.
- **Crash-Safe `.part` Files:** Active downloads stream into persistent `.part` files under `getExternalFilesDir(DIRECTORY_DOWNLOADS)/Chrome on Steroids/.parts/<id>.part`. On app restart, `DownloadEngine.ensureInitialized(ctx)` transitions interrupted `"Downloading"` entries to `"Paused"` preserving exact disk length.

### HTTP Range Resume & Cross-Link Auto-Resume
- Sends `Range: bytes=<offset>-` when resuming any partial download.
- Handles `206 Partial Content` (append from offset), `416 Range Not Satisfiable` (complete if already full size), `200 OK` (clean restart when server lacks Range support), `401/403/404/410/451` (`Link expired` state with mirror prompt), and network drop exceptions (`Offline` state preserving all bytes written).
- **Automatic Same-Filename Resume:** Clicking any download link whose normalized filename matches an incomplete entry — **even from a different URL or mirror** — automatically updates the target URL and resumes from the saved byte offset.

### Chrome-Style Downloads UI (`DownloadsActivity.kt`, `DownloadProgressView.kt`)
- Circular progress ring (`DownloadProgressView`) wrapping Pause / Continue toggle.
- Live progress readout: `151.70 MB/524.29 MB • 372.59 MB left • 19 secs left`.
- Prominent **Continue** and **New link** recovery pills when paused, offline, or expired.
- Date headers (`Just now`, `Today - dd MMM yyyy`, `Yesterday - dd MMM yyyy`), collapsible search bar, item overflow menu (`Share`, `Rename`, `Delete`), and long-press multi-select (`N selected` with batch Share & Delete).

---

## 36. Exported Activity Intents & `steroids://` Deep Links (`AppIntents.kt`) — v0.08

All primary screens are exported in `AndroidManifest.xml` so launchers, Tasker, MacroDroid, shortcuts, and `adb shell am start` can launch them directly.

**Package Name:** `com.frostysys.chromeonsteroids`

| Screen / Feature | Intent Action | `steroids://` URI | Optional Extras / Query |
| :--- | :--- | :--- | :--- |
| New Tab / Home | `android.intent.action.VIEW` | `steroids://home` | — |
| Open URL in New Tab | `android.intent.action.VIEW` | `steroids://open?url=https://...` | `url` |
| Incognito Tab | `com.frostysys.chromeonsteroids.action.OPEN_INCOGNITO` | `steroids://incognito` | — |
| Chrome Dino Game | `com.frostysys.chromeonsteroids.action.OPEN_DINO` | `steroids://dino` | — |
| Steroids AI Chat | `com.frostysys.chromeonsteroids.action.OPEN_AI` | `steroids://ai?prompt=...` | `extra_prompt` / `prompt` |
| Voice Agent | `com.frostysys.chromeonsteroids.action.OPEN_VOICE_AGENT` | `steroids://voice` | — |
| Tab Switcher | `com.frostysys.chromeonsteroids.action.OPEN_TABS` | `steroids://tabs` | — |
| Start / Resume Download | `com.frostysys.chromeonsteroids.action.DOWNLOAD_URL` | `steroids://download?url=...&name=...` | `extra_url`, `extra_file_name` |
| Settings (any screen) | `com.frostysys.chromeonsteroids.action.OPEN_SETTINGS` | `steroids://settings/<screen>` | `extra_settings_screen` |
| Downloads Manager | `com.frostysys.chromeonsteroids.action.OPEN_DOWNLOADS` | `steroids://downloads` | — |
| Bookmarks | `com.frostysys.chromeonsteroids.action.OPEN_BOOKMARKS` | `steroids://bookmarks` | — |
| History | `com.frostysys.chromeonsteroids.action.OPEN_HISTORY` | `steroids://history` | — |
| Recent Tabs | `com.frostysys.chromeonsteroids.action.OPEN_RECENT_TABS` | `steroids://recent-tabs` | — |
| Delete Browsing Data | `com.frostysys.chromeonsteroids.action.OPEN_DELETE_DATA` | `steroids://delete-data` | — |
| Extensions Manager | `com.frostysys.chromeonsteroids.action.OPEN_EXTENSIONS` | `steroids://extensions` | — |
| Triggers (`.str` / `.stra`) | `com.frostysys.chromeonsteroids.action.OPEN_TRIGGERS` | `steroids://triggers` | — |
| View Page Source | `com.frostysys.chromeonsteroids.action.VIEW_SOURCE` | `steroids://view-source?url=...` | `extra_url` |
| PDF / DOCX Viewer | `com.frostysys.chromeonsteroids.action.OPEN_DOCUMENT` | `steroids://document?url=...` | `data` URI (`pdf` / `docx`) |
| Setup Wizard | `com.frostysys.chromeonsteroids.action.OPEN_SETUP` | `steroids://setup` | — |
| Web App Window | `com.frostysys.chromeonsteroids.action.OPEN_WEBAPP` | `steroids://webapp?url=...` | `extra_url` |

### Settings Sub-Screen Slugs
`search_engine`, `privacy`, `safety_check`, `autofill`, `tabs`, `appearance`, `address_bar`, `address_shortcut`, `logo_picker`, `steroids`, `steroids_permissions`, `steroids_providers`, `accessibility`, `site_settings`, `languages`, `downloads`, `updates`, `about`.

### Example `adb` Commands
```bash
# Open Downloads Manager
adb shell am start -a com.frostysys.chromeonsteroids.action.OPEN_DOWNLOADS

# Open Privacy Settings directly
adb shell am start -a android.intent.action.VIEW -d "steroids://settings/privacy"

# Launch Chrome Dino game
adb shell am start -a android.intent.action.VIEW -d "steroids://dino"

# Open Steroids AI Voice Agent
adb shell am start -a com.frostysys.chromeonsteroids.action.OPEN_VOICE_AGENT

# Start or auto-resume a download into Downloads/Chrome on Steroids
adb shell am start -a com.frostysys.chromeonsteroids.action.DOWNLOAD_URL \
  --es extra_url "https://example.com/archive.zip" \
  --es extra_file_name "archive.zip"
```

### Security Note
Exported Activity Intents only navigate to user-facing screens. Destructive actions such as deleting browsing data or clearing downloads always require explicit in-app confirmation.

---

## 23. v0.10 Upgrades — Comet Voice Agent & WebExtension Runtime

### 23.1 Comet-Style Live Voice Agent & Chat Sheet
- **`CometVoiceController.kt` & `CometWaveBarView.kt`:** Inline bottom overlay that slides toolbar buttons outward while blooming a 60fps dot-matrix equalizer pill beneath a floating translucent glass response card. Ambient glow transitions smoothly between warm amber/gold (listening/thinking) and deep teal/cyan (speaking/replying). Supports word-by-word streaming replies, tap-to-type inline input, mute, mic restart, and clean stop/cancel reverse animations. Works seamlessly with both Top and Bottom address bar modes.
- **`SteroidsSheetDialog.kt` & `dialog_steroids_sheet.xml`:** Added site context header card, side-by-side **Summarise** and **Translate** quick tiles, inline `SpeechRecognizer` dictation directly into `etSteroidsInput` (`Listening…` pill), and a dual-mode circular white **Live ↔ Send** button.

### 23.2 WebExtension Engine, Multi-Store Fixes & Popup Scroll Lock
- **`ExtensionBackgroundHost.kt`:** Persistent headless WebView host running MV2 `background.page` / `background.scripts` and MV3 `service_worker` (including ES modules), bidirectional runtime message router connecting background ↔ popup/options ↔ active tab content scripts, and CORS-bypassing `performNativeFetch()` OkHttp helper.
- **`ExtensionRuleEngine.kt`:** Static MV3 `declarativeNetRequest` JSON ruleset evaluator hooked into `MainActivity.shouldInterceptRequest()`.
- **`ExtensionEngine.kt` & `ExtensionStore.kt`:** Byte-0 HTML injection of viewport reset CSS and `chrome.*`/`browser.*` APIs before extension scripts execute, Firefox (`amo`) vs. Chromium identity spoofing, MV2 `background.scripts` parsing fix, Opera Add-ons (`OPR/116`) header + HTML fallback scraper, and YouTube AdBlock + SponsorBlock boosters.
- **`ExtensionsActivity.kt` & `ExtensionPopupDialog.kt`:** Edge-to-edge system bar insets, horizontally scrollable left action strip (`Open` / `Options` / `Details`) with right-pinned `Refresh` + red `Delete` buttons, fresh desktop-mode store tab launches (`MainActivity.EXTRA_OPEN_STORE_URL`), and popup scroll lock (`BottomSheetBehavior.isDraggable` paused while touching the WebView) with `textZoom = 100` and **Fit/1:1** toggle.

### 23.3 New Help Center Guides (56 Total)
1. `website/help/comet-live-voice-agent.html`
2. `website/help/comet-chat-and-dictation.html`
3. `website/help/extension-runtime-and-background.html`
4. `website/help/youtube-adblock-and-sponsorblock.html`
5. `website/help/opera-edge-firefox-extensions.html`
6. `website/help/extension-popups-and-scrolling.html`
7. `website/help/troubleshooting-extensions.html`


