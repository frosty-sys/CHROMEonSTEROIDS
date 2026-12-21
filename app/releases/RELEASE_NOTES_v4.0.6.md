# 🚀✨ RNA. TV — v4.0.6 "Multi-Provider AI, Manage AI & Continue Watching Fixes"

> **Add Google, SandBase (Recommended), or any Custom OpenAI Endpoint from TV, mobile, or web companion, manage providers and individual models live, disable the fallback chain to use a single model, and enjoy improved Continue Watching placement and WebDAV stability.**

---

### 🤖✨ Add AI API & Live Manage AI
- **Unified Add AI API Flow**: Replaced the Gemini-only key prompt across TV, mobile app, and web companion with **Add AI API** offering **Google**, **SandBase** (green **Recommended** badge), and **Custom OpenAI Endpoint**.
- **Step-by-Step Setup & Dynamic Fetching**: Guides users through creating and copying keys for Google AI Studio and SandBase, auto-fetches available models from Google, SandBase, and Custom OpenAI endpoints, and supports manual model ID entry for Custom OpenAI.
- **SandBase Safe Default & Rate-Limit Notice**: Only `alibaba/qwen3.7-flash` is enabled by default on SandBase; attempting to enable any other SandBase model prompts a confirmation notice on TV, mobile, and web.
- **Single-Model Override & Conditional Providers**: Added **"Disable fallback chain and use only"** on TV to lock requests to a single model, and BYO providers appear in the reliability bar only after being added.
- **Mobile & Web Manage AI**: Added **Manage AI** and **Add AI API** inside Tools with expandable provider chevrons before each toggle switch and instant live TV synchronization.

### 📺 Continue Watching & Server Stability
- **Improved Shelf Placement**: Continue Watching now renders above the YouTube search bar when enabled with cleaner D-Pad focus transitions.
- **Stable Network Shares**: Added connection pooling, explicit timeouts, and error guards to WebDAV/network share operations to prevent TV lag and crashes.

---

### 📋 Upgrade Notes
- **Safe Direct Update**: Install directly over your existing RNA. TV app — all chats, remotes, shares, triggers, profiles, bookmarks, and layouts are preserved.
