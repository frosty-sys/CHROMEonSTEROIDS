# Contributing to Chrome on Steroids

Thank you for your interest in contributing to **Chrome on Steroids**! Whether you are reporting a bug on an older Android 6.0 phone or a flagship tablet, refining a 1:1 Chrome XML layout, improving the **Steroids on Chrome** multi-provider AI router, writing Help Center documentation, or submitting a pull request, your contributions help keep the browser fast, private, and fun for everyone.

---

## 🧭 Code of Conduct

Please read and follow our [Code of Conduct](CODE_OF_CONDUCT.md). Keep all discussions, issues, and code reviews respectful, constructive, and welcoming, and never share private browsing data, personal accounts, or API keys in issues or pull requests.

---

## 🐞 Reporting Bugs

Before opening a new issue, please search existing [Issues](https://github.com/frosty-sys/CHROMEonSTEROIDS/issues) to avoid duplicates. Use the **Bug Report** issue template (`.github/ISSUE_TEMPLATE/bug_report.yml`) and include:

* **Device & OS Details:** Phone or tablet model, RAM class, Android version (Android 6.0 / API 23 through Android 16 / API 36), and Android System WebView version.
* **App Version:** The exact release tag shown in **Settings → About** (e.g., `v0.01`) or commit hash.
* **Feature Area:** NTP/Omnibox, Tabs & Groups, Incognito, Bookmarks/History/Downloads, Steroids AI Router, Ad Blocker, Settings, In-App Updater, Website, or CI/Workflow.
* **Steps to Reproduce:** Clear step-by-step instructions (including whether Incognito mode, Desktop Site, Ad Blocker, or a custom AI endpoint was enabled).
* **Expected vs. Actual Behavior:** What you expected to happen and what actually occurred.
* **Logs / Screenshots:** Redacted `adb logcat` snippets or screenshots/screen recordings if applicable.

---

## 💡 Suggesting Features

We welcome ideas for Chrome-faithful UI refinements, tab productivity features, ad-blocking rules, accessibility improvements, Help Center articles, and keyless AI provider support. Open a feature request issue (`.github/ISSUE_TEMPLATE/feature_request.yml`) describing:

* The browsing problem or workflow you want to improve.
* How the feature fits Chrome's native mobile design language and XML View layouts.
* Any Android 6.0 (API 23) compatibility, memory, or battery considerations.
* Whether the feature touches privacy, network permissions, or `KeystoreCrypto`.

---

## 🛠️ Setting Up Your Development Environment

### Prerequisites

* **Android Studio** (latest stable release with Kotlin and Gradle Kotlin DSL support)
* **JDK 11–17** (project compiles with Java 11 bytecode compatibility)
* **Android SDK 36** installed (with `minSdk = 23` / Android 6.0 compatibility)
* **Python 3.10+** (for release/version helper scripts under `.github/scripts/`)
* A physical Android phone/tablet or emulator running Android 6.0 (API 23) or newer
* ADB access for side-by-side device testing (`adb devices`)

### Local Setup

1. **Fork & Clone** the repository:
   ```bash
   git clone https://github.com/frosty-sys/CHROMEonSTEROIDS.git
   cd CHROMEonSTEROIDS
   ```
2. **Sync & Open:** Open the repository root in Android Studio and let Gradle sync using `gradle/libs.versions.toml`.
3. **Do Not Commit Secrets:** Never create or commit `.env` secrets, upload keystores (`*.jks`), passwords, or real AI API keys. Debug builds use `debug.keystore`.
4. **Build the GitHub Debug APK:**
   ```bash
   ./gradlew :app:assembleGithubDebug
   ```
5. **Install on a Connected Device:**
   ```bash
   adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk
   ```

---

## 🧪 Testing & Verification

Run the local JVM test suite and release-style checks before opening a pull request:

```bash
# Run local unit and Robolectric tests
./gradlew :app:testGithubDebugUnitTest

# Check Kotlin/XML compilation for the GitHub release flavor (unsigned locally)
./gradlew :app:assembleGithubRelease

# Validate GitHub Python helper scripts
python3 -m py_compile .github/scripts/bump_version.py .github/scripts/generate_update_feed.py .github/scripts/append_release_changelog.py
```

### Manual QA Checklist

When changing UI, navigation, AI routing, or the updater, verify:

* **Pure XML Views:** Zero Jetpack Compose imports or `@Composable` annotations added.
* **Android 6.0+ Safety:** API 24+ / 26+ / 29+ / 33+ calls are guarded by `Build.VERSION.SDK_INT` checks (for example, `canRequestPackageInstalls()` on API 26+).
* **Light & Dark Themes:** Check NTP, Omnibox, Tab Switcher, Overflow Menu, Steroids AI Sheet, and Settings in both light and dark modes.
* **Animations & Responsiveness:** Ensure transitions via `UiAnimUtil.kt` feel crisp without dropped frames or leaked views.
* **Accessibility & Zoom:** Verify `contentDescription` labels, `48dp` minimum touch targets, and live page zoom controls.
* **Updater Safety:** Confirm `ChromeUpdater.kt` keeps HTTPS enforcement and SHA-256 verification intact.
* **No Personal Data:** Ensure no author names, accounts, or personal screenshots slip into resources, defaults, or docs.

---

## 📁 Project Structure

```text
chrome-on-steroids/  (GitHub repo: frosty-sys/CHROMEonSTEROIDS)
├── app/
│   ├── releases/                   # Release notes archive (RELEASE_NOTES_v*.md) & TEMPLATE.md
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/frostysys/chrome/
│   │   │   │   ├── ChromeApp.kt            # Application entry point & startup hooks
│   │   │   │   ├── ai/                     # SteroidsAiRouter (free multi-provider + BYOK)
│   │   │   │   ├── data/                   # ChromePrefs & ChromeStore local persistence
│   │   │   │   ├── model/                  # Tab, Group, Bookmark, History & Download models
│   │   │   │   ├── ui/                     # Activities, Dialogs, Adapters & UiAnimUtil
│   │   │   │   └── util/                   # AdBlocker, ChromeUpdater, FaviconLoader, KeystoreCrypto, NetworkPolicy
│   │   │   ├── res/
│   │   │   │   ├── drawable/               # Chrome-faithful vector icons, backgrounds & launcher art
│   │   │   │   ├── layout/                 # Pure XML ViewBinding layouts (17 layout files)
│   │   │   │   ├── values/                 # Colors, themes, styles & strings
│   │   │   │   └── xml/                    # FileProvider paths & backup rules
│   │   │   └── AndroidManifest.xml
│   │   └── test/                           # Local JVM & Robolectric tests
│   ├── proguard-rules.pro
│   └── build.gradle.kts
├── fastlane/metadata/android/en-US/        # Store listing metadata & per-version changelogs
├── website/                                # Showcase & download site + 37-guide Help Center
│   ├── assets/                             # Chrome on Steroids & Steroids AI logos
│   └── help/                               # 37 Help Center HTML guides, index, search-index.js
├── .github/
│   ├── ISSUE_TEMPLATE/                     # Bug report & feature request forms
│   ├── scripts/                            # bump_version.py, generate_update_feed.py, append_release_changelog.py
│   └── workflows/                          # build.yml, bump-version.yml, deploy-website.yml
├── AI_SYSTEM.md                            # Steroids on Chrome AI routing & provider reference
├── CHANGELOG.md                            # Keep-a-Changelog release history
├── CODE_OF_CONDUCT.md                      # Community standards
├── CONTRIBUTING.md                         # This guide
├── documentation.md                        # Deep technical reference manual
├── SECURITY.md                             # Security policy & vulnerability reporting
├── LICENSE                                 # GNU GPL v3.0
└── README.md                               # Project overview & installation guide
```

---

## 🎨 Coding & Architecture Standards

To keep **Chrome on Steroids** lightweight, fast, and maintainable across Android 6.0 through Android 16:

1. **Pure Kotlin + XML Views Only:** Use `AppCompat`, Material Components, `ViewBinding`, `RecyclerView`, `ConstraintLayout`, and `SwipeRefreshLayout`. Do **not** introduce Jetpack Compose dependencies.
2. **1:1 Chrome Visual Fidelity:** Match Chrome's spacing, pill radii, card grouping (`bg_settings_item_*`), typography hierarchy, overflow menu structure, and smooth animations (`UiAnimUtil.kt`).
3. **Zero Hardcoded Developer Keys:** All AI integrations must work through keyless public endpoints in `SteroidsAiRouter.kt` or user-supplied keys encrypted with `KeystoreCrypto.kt`.
4. **Local-First Privacy:** Never add third-party analytics, crash-reporting trackers, or cloud sync requirements without explicit project consensus.
5. **Flavor Awareness:** Remember that `app/build.gradle.kts` produces outputs under flavor paths (`app/build/outputs/apk/github/release/`). Keep `.github/workflows/build.yml` focused on `:app:assembleGithubRelease` (no F-Droid artifact).
6. **Version Consistency:** Never hardcode version tags like `vX.X` in workflows or release notes. Use `.github/scripts/bump_version.py` so `app/build.gradle.kts`, website download links, Help Center cache-busting tags, `SECURITY.md`, and `ChromeUpdater.kt` stay synchronized.

---

## 🌐 Website & Help Center Contributions

The showcase site (`website/`) and 37-article Help Center (`website/help/`) are pure HTML, CSS, and JavaScript with **no bundler or build step**:

* Keep light and dark themes working cleanly via CSS custom properties in `website/styles.css` and `website/help/help.css`.
* When adding or editing a Help Center guide, keep `website/help/index.html` and `website/help/search-index.js` synchronized so instant search works accurately.
* Do not add unredacted personal screenshots; use the placeholder gallery section until official captures are ready.
* Test locally by serving `website/` with `python3 -m http.server -d website 8080`.

---

## 🔀 Release & Version Bump Checklist (Maintainers)

1. Update version references cleanly:
   ```bash
   python3 .github/scripts/bump_version.py --version 0.02
   ```
2. Add `app/releases/RELEASE_NOTES_v0.02.md` using `app/releases/TEMPLATE.md` (keep the `<!-- SUMMARY_START -->` / `<!-- SUMMARY_END -->` block).
3. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
4. Add a matching section to `CHANGELOG.md`.
5. Commit, push, and tag `v0.02` so `.github/workflows/build.yml` builds, validates Fastlane metadata, signs `ChromeOnSteroids-v0.02-github.apk`, packages `ChromeOnSteroids-v0.02.source-code.zip`, writes `SHA256SUMS.txt`, and publishes the release.

---

## 🔀 Pull Request Process

1. Create a descriptive branch from `main`:
   ```bash
   git checkout -b feat/your-feature-name
   ```
2. Keep commits focused, atomic, and well-described.
3. Confirm `:app:assembleGithubDebug` and relevant tests pass cleanly.
4. Update documentation (`README.md`, `documentation.md`, `AI_SYSTEM.md`, or `website/help/`) when behavior or settings change.
5. Open a **Pull Request** against `main` using `.github/pull_request_template.md`, including screenshots or recordings for visual changes and noting any Android 6.0+ checks performed.

---

## ⚖️ License

By contributing to **Chrome on Steroids**, you agree that your contributions will be licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](LICENSE) file for complete details.
