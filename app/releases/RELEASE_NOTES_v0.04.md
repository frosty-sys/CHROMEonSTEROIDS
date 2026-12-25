<!-- SUMMARY_START -->
> **Chrome on Steroids v0.04** fixes the logo seam and launcher icon zoom, updates every repository link to `github.com/frosty-sys/CHROMEonSTEROIDS`, restricts YouTube trailing-dot AdBlock strictly to video watch/shorts links with loop protection, empowers both Voice and Text AI agents to read and click buttons on live websites, adds Incognito AI chats (locked inside Incognito tabs), saves voice assistant history by default with a Settings toggle, removes the AI close `X` button and voice hint subheading, activates real DoH DNS blocking with live latency testing, adds swipe-to-close tabs, and eliminates accidental pull-to-refresh while scrolling up.
<!-- SUMMARY_END -->

# Chrome on Steroids v0.04

Released: 2026-12-25 · Android `versionCode 4` · Minimum OS: Android 6.0 (API 23) · Target SDK: 36

---

## Highlights

### Seamless Logo, Fixed Launcher Icon Zoom & Official Repo URL
- Removed the dark diagonal hairline band between the green and red segments across both vector logos (`logo_chrome_steroids_vector.xml`, `logo_classic_chrome_vector.xml`), both website SVGs, and all 20 legacy launcher mipmaps (`mdpi`–`xxxhdpi`), using seamless overlapping wedges.
- Increased adaptive icon foreground safe-zone padding to `26dp` so the launcher icon is crisply framed with zero mobile zoom clipping, and regenerated every legacy launcher PNG so older launchers never display the old icon.
- Updated every repository link, updater feed URL, website button, Help Center guide, and script reference to **`https://github.com/frosty-sys/CHROMEonSTEROIDS`** and **`https://frosty-sys.github.io/CHROMEonSTEROIDS/`**.

### Watch-Only YouTube Trailing-Dot AdBlock (Loop-Free)
- Restricted `AdBlocker.maybeInjectYouTubeDot()` strictly to video links (`/watch?v=...` and `/shorts/<id>`). Homepage, search, feeds, channels, and API paths are never touched.
- Added a per-video cooldown guard to eliminate redirect loops, plus automatic `onReceivedError` fallback (`stripYouTubeDot`) if a carrier DNS rejects trailing-dot hosts.

### Interactive Webpage Control, Incognito AI Chats & Cleaner UI
- **Live Webpage Button Clicking & Typing**: When active on a website, both `VoiceAgentDialog` and `SteroidsSheetDialog` extract visible clickable controls (`buttons`, `links`, `tabs`, `inputs`) and feed them into the AI prompt so the agent can directly tap buttons (`click_element`) and type/submit forms (`type_text`).
- **Incognito AI Chats**: Added an **Incognito** toggle button next to the three-dots menu in the AI sheet. In normal mode, toggle it to chat without saving to history; inside an Incognito browser tab, AI is **locked to Incognito**.
- **Voice History Saved by Default**: Voice agent commands and replies are saved to AI Chat History automatically unless Incognito or turned off under **Settings → Steroids in Chrome → Permissions → Save voice assistant history**.
- **Cleaner AI Sheets**: Removed the redundant `X` close button from the AI sheet (dismiss by tapping outside or pressing Back) and removed the *"Say Open YouTube…"* hint subheading from the compact Voice Agent.

### Working Secure DNS (DoH), Swipe-to-Close Tabs & Scroll Fix
- **Active Secure DNS (`SecureDnsResolver`)**: Connected all 17 DoH providers + Custom DoH URL to live DNS-over-HTTPS block checks inside `WebView` subresource interception with an LRU cache, cache reset on provider switch, a live **Test active DoH** button, and a shortcut to Android **System Private DNS** settings.
- **Swipe-to-Close Tabs**: Added smooth horizontal left/right swipe dismissal with fade animation on tab cards inside the tab switcher (`ItemTouchHelper`).
- **Fixed Pull-to-Refresh Sensitivity**: Raised `SwipeRefreshLayout` drag distance and added strict `onChildScrollUpCallback` checks in both `MainActivity` and `WebAppActivity` so scrolling up on websites never triggers accidental reloads.
