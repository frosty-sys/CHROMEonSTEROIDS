## 📝 Summary

<!-- Briefly describe what this pull request changes and why. -->

Fixes #(issue number)

---

## 🔧 Type of Change

- [ ] 🐛 **Bug Fix** (non-breaking change that fixes an issue)
- [ ] ✨ **New Feature** (non-breaking change that adds functionality)
- [ ] 🎨 **UI / UX Polish** (Kotlin + XML Views layout, Chrome-faithful spacing, or animations)
- [ ] 🤖 **Steroids AI Routing** (free provider catalog, failover, or encrypted BYOK options)
- [ ] 🔒 **Privacy / Security** (Adblock, HTTPS-First, Keystore encryption, SHA-256 updater)
- [ ] 📚 **Documentation** (README, documentation.md, Help Center, CHANGELOG, Fastlane)

---

## 🧪 Testing Environment

* **Device / Emulator:** <!-- e.g., Pixel 8, Galaxy S24, Android 6.0 (API 23) Emulator -->
* **Android OS Version:** <!-- e.g., Android 6.0 / 12 / 14 / 16 -->
* **WebView Version:** <!-- optional -->

---

## ✅ Pre-Submission Checklist

- [ ] **Zero Jetpack Compose:** All new UI uses pure Kotlin + XML Views (`res/layout/`, `res/drawable/`, Material Components).
- [ ] **Android 6.0+ Compatible:** New system APIs are guarded for `minSdk = 23`.
- [ ] **No Hardcoded Secrets:** Zero developer API keys, tokens, or personal credentials exist in source code.
- [ ] **Local-First Privacy:** Bookmarks, history, AI logs, and encrypted BYOK keys remain on-device.
- [ ] **Clean Build:** `:app:assembleGithubDebug` (and release if applicable) compiles without errors.
- [ ] **Docs / Release Notes:** Updated relevant guides or `CHANGELOG.md` if behavior changed.

---

## 📸 Screenshots / Screen Recordings (If Applicable)

<!-- Drag and drop screenshots or short videos demonstrating the change. -->
