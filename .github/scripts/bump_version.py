#!/usr/bin/env python3
"""Safely bump or sync active RNA. TV and RNA Plugin version references across the repository.

Intentionally preserves historical release archives and historical version notes:
  - app/releases/*
  - fastlane/metadata/android/en-US/changelogs/*
  - plugin/CHANGELOG.md
  - app/src/test/* test fixtures and inline historical notes (e.g. v4.1.1+, v4.1.5+, v4.1.6, v4.1.7 Fix)

Plugin version detection:
  1. Checks plugin/src/main/java/com/frostysys/rnaplugin/PluginHomeActivity.java first for any
     explicit hardcoded version constant (PLUGIN_VERSION / VERSION_NAME / APP_VERSION).
  2. Falls back to plugin/build.gradle.kts (which feeds BuildConfig.VERSION_NAME / VERSION_CODE
     used directly by PluginHomeActivity.java).
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SEMVER_RE = re.compile(r"^\d+\.\d+\.\d+$")
PLUGIN_VER_RE = re.compile(r"^\d+\.\d+(?:\.\d+)?$")


def normalize_tv_version(raw: str) -> str:
    cleaned = raw.strip().lstrip("vV")
    if not SEMVER_RE.match(cleaned):
        raise ValueError(f"Expected semantic TV version X.Y.Z, got: {raw!r}")
    return cleaned


def normalize_plugin_version(raw: str) -> str:
    cleaned = raw.strip().lstrip("vV")
    if not PLUGIN_VER_RE.match(cleaned):
        raise ValueError(f"Expected plugin version X.YY or X.Y.Z, got: {raw!r}")
    return cleaned


def compute_version_code(version: str, current_code: int) -> int:
    major, minor, patch = (int(p) for p in version.split("."))
    if minor < 10 and patch < 10:
        candidate = major * 100 + minor * 10 + patch
    else:
        candidate = major * 10000 + minor * 100 + patch
    if candidate < current_code:
        # Never allow accidental downgrade of versionCode
        return current_code + 1
    return candidate


def compute_plugin_version_code(version: str, current_code: int) -> int:
    parts = [int(p) for p in version.split(".")]
    if len(parts) == 2:
        candidate = parts[0] * 100 + parts[1]
    else:
        candidate = parts[0] * 10000 + parts[1] * 100 + parts[2]
    if candidate < current_code:
        return current_code + 1
    return candidate


def read_gradle_version_info(rel_path: str) -> tuple[str, int]:
    gradle_path = ROOT / rel_path
    text = gradle_path.read_text(encoding="utf-8")
    m_name = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    m_code = re.search(r"versionCode\s*=\s*(\d+)", text)
    if not m_name:
        raise ValueError(f"Could not find versionName in {rel_path}")
    return m_name.group(1).strip(), int(m_code.group(1)) if m_code else 0


def detect_plugin_version_info() -> tuple[str, int, str]:
    """Detect RNA Plugin (ADB/failsafe plugin) version from PluginHomeActivity.java or plugin/build.gradle.kts."""
    gradle_ver, gradle_code = read_gradle_version_info("plugin/build.gradle.kts")
    main_activity = ROOT / "plugin/src/main/java/com/frostysys/rnaplugin/PluginHomeActivity.java"

    if main_activity.exists():
        java_text = main_activity.read_text(encoding="utf-8")
        # Check for an explicit hardcoded version literal in PluginHomeActivity.java first.
        ver_match = re.search(
            r'\b(?:PLUGIN_VERSION|VERSION_NAME|APP_VERSION|PLUGIN_VER)\s*=\s*"v?(\d+\.\d+(?:\.\d+)?)"',
            java_text,
        )
        code_match = re.search(
            r"\b(?:PLUGIN_VERSION_CODE|VERSION_CODE|APP_VERSION_CODE)\s*=\s*(\d+)",
            java_text,
        )
        if ver_match:
            ver = normalize_plugin_version(ver_match.group(1))
            code = int(code_match.group(1)) if code_match else gradle_code
            return ver, code, "PluginHomeActivity.java"

    return normalize_plugin_version(gradle_ver), gradle_code, "plugin/build.gradle.kts (referenced via BuildConfig in PluginHomeActivity.java)"


def replace_sub(text: str, pattern: str, repl: str, label: str, required: bool = True) -> str:
    new_text, count = re.subn(pattern, repl, text, flags=re.MULTILINE)
    if required and count == 0:
        print(f"WARN: pattern not matched for {label}", file=sys.stderr)
    return new_text


def update_file(rel_path: str, transform) -> bool:
    path = ROOT / rel_path
    if not path.exists():
        print(f"SKIP: {rel_path} not found")
        return False
    original = path.read_text(encoding="utf-8")
    updated = transform(original)
    if updated != original:
        path.write_text(updated, encoding="utf-8")
        print(f"UPDATED: {rel_path}")
        return True
    print(f"UNCHANGED: {rel_path}")
    return False


def main() -> int:
    parser = argparse.ArgumentParser(description="Bump or sync active RNA. TV and RNA Plugin version references.")
    parser.add_argument("--version", default="", help="Target RNA. TV version (e.g. 4.2.0 or v4.2.0). Omit with --sync-current.")
    parser.add_argument("--version-code", type=int, default=0, help="Optional explicit Android versionCode for RNA. TV.")
    parser.add_argument("--plugin-version", default="", help="Optional target RNA Plugin version (e.g. 0.04 or v0.04).")
    parser.add_argument("--plugin-version-code", type=int, default=0, help="Optional explicit Android versionCode for RNA Plugin.")
    parser.add_argument(
        "--sync-current",
        action="store_true",
        help="Read current versions from app/build.gradle.kts and PluginHomeActivity.java/plugin/build.gradle.kts and sync all active references without bumping.",
    )
    args = parser.parse_args()

    current_tv_ver, current_tv_code = read_gradle_version_info("app/build.gradle.kts")
    detected_plugin_ver, detected_plugin_code, plugin_source = detect_plugin_version_info()

    if args.sync_current and not args.version:
        ver = normalize_tv_version(current_tv_ver)
        vcode = args.version_code if args.version_code > 0 else current_tv_code
    elif args.version:
        ver = normalize_tv_version(args.version)
        if ver == current_tv_ver and args.version_code <= 0:
            vcode = current_tv_code
        else:
            vcode = args.version_code if args.version_code > 0 else compute_version_code(ver, current_tv_code)
    else:
        parser.error("Provide --version X.Y.Z or --sync-current")
        return 2

    if args.plugin_version:
        pver = normalize_plugin_version(args.plugin_version)
        if pver == detected_plugin_ver and args.plugin_version_code <= 0:
            pcode = detected_plugin_code
        else:
            pcode = args.plugin_version_code if args.plugin_version_code > 0 else compute_plugin_version_code(pver, detected_plugin_code)
        p_source = "CLI override"
    else:
        pver = detected_plugin_ver
        pcode = args.plugin_version_code if args.plugin_version_code > 0 else detected_plugin_code
        p_source = plugin_source

    pver_slug = pver.replace(".", "")
    print(f"RNA. TV target: v{ver} (versionCode {vcode}, previous {current_tv_code})")
    print(f"RNA Plugin target: v{pver} (versionCode {pcode}, source: {p_source})")

    changed_any = False

    # 1. Gradle configs
    changed_any |= update_file(
        "app/build.gradle.kts",
        lambda t: replace_sub(
            replace_sub(t, r"(versionCode\s*=\s*)\d+", rf"\g<1>{vcode}", "app gradle versionCode"),
            r'(versionName\s*=\s*")\d+\.\d+\.\d+(")',
            rf"\g<1>{ver}\g<2>",
            "app gradle versionName",
        ),
    )

    changed_any |= update_file(
        "plugin/build.gradle.kts",
        lambda t: replace_sub(
            replace_sub(t, r"(versionCode\s*=\s*)\d+", rf"\g<1>{pcode}", "plugin gradle versionCode"),
            r'(versionName\s*=\s*")\d+\.\d+(?:\.\d+)?(")',
            rf"\g<1>{pver}\g<2>",
            "plugin gradle versionName",
        ),
    )

    # 2. Static plugin version feed
    changed_any |= update_file("website/update/plugin.txt", lambda _t: f"{pver}\n")

    # 3. RNA Plugin source & layout files
    changed_any |= update_file(
        "plugin/src/main/java/com/frostysys/rnaplugin/RnaRecoveryUpdater.java",
        lambda t: replace_sub(
            t,
            r'(USER_AGENT\s*=\s*"RNA-Plugin/)\d+\.\d+(?:\.\d+)?(")',
            rf"\g<1>{pver}\g<2>",
            "RnaRecoveryUpdater USER_AGENT",
        ),
    )

    changed_any |= update_file(
        "plugin/src/main/res/layout/dialog_plugin_about.xml",
        lambda t: replace_sub(
            t,
            r'(android:text="v)\d+\.\d+(?:\.\d+)?( \(code )\d+(\) • Created by frosty-sys \(FrostySYS\)")',
            rf"\g<1>{pver}\g<2>{pcode}\g<3>",
            "dialog_plugin_about version text",
        ),
    )

    # 4. In-app plugin fallback strings (TV app)
    def sync_update_manager(t: str) -> str:
        t = replace_sub(
            t,
            r'(RNA-Plugin-v\$\{version\.ifBlank \{ ")\d+\.\d+(?:\.\d+)?(" \}\}-github\.apk)',
            rf"\g<1>{pver}\g<2>",
            "RnaUpdateManager parsePluginFeedJson apkName fallback",
        )
        t = replace_sub(
            t,
            r'(version = version\.ifBlank \{ ")\d+\.\d+(?:\.\d+)?(" \},)',
            rf"\g<1>{pver}\g<2>",
            "RnaUpdateManager parsePluginFeedJson version fallback",
        )
        t = replace_sub(
            t,
            r'(remoteVersion = remote\.ifBlank \{ ")\d+\.\d+(?:\.\d+)?(" \},)',
            rf"\g<1>{pver}\g<2>",
            "RnaUpdateManager fetchPluginStoreStatus remoteVersion fallback",
        )
        t = replace_sub(
            t,
            r'(RNA-Plugin-v\$\{cleanRemote\.ifBlank \{ ")\d+\.\d+(?:\.\d+)?(" \}\}-github\.apk)',
            rf"\g<1>{pver}\g<2>",
            "RnaUpdateManager fetchPluginStoreStatus apkAssetName fallback",
        )
        t = replace_sub(
            t,
            r'(preferredAssetName\.ifBlank \{ "RNA-Plugin-v)\d+\.\d+(?:\.\d+)?(-github\.apk" \})',
            rf"\g<1>{pver}\g<2>",
            "RnaUpdateManager downloadAndInstallPluginApk fallback",
        )
        return t

    changed_any |= update_file("app/src/main/java/com/frostysys/ui/tv/RnaUpdateManager.kt", sync_update_manager)
    changed_any |= update_file(
        "app/src/main/java/com/frostysys/ui/tv/TvUpdatesDrawer.kt",
        lambda t: replace_sub(
            t,
            r'("RNA-Plugin-v)\d+\.\d+(?:\.\d+)?(-github\.apk")',
            rf"\g<1>{pver}\g<2>",
            "TvUpdatesDrawer plugin APK fallbacks",
        ),
    )

    # 5. Web companion app.js & index.html
    changed_any |= update_file(
        "app/src/main/assets/web_companion/app.js",
        lambda t: replace_sub(
            replace_sub(
                replace_sub(t, r'(versionName:\s*")\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", "web app.js versionName"),
                r"(versionCode:\s*)\d+",
                rf"\g<1>{vcode}",
                "web app.js versionCode",
            ),
            r'(dlFileName:\s*"RNA-v)\d+\.\d+\.\d+(\.apk")',
            rf"\g<1>{ver}\g<2>",
            "web app.js dlFileName",
        ),
    )

    def bump_web_companion_html(t: str) -> str:
        t = replace_sub(t, r'(id="install-version-badge"[^>]*>v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "install-version-badge")
        t = replace_sub(t, r'(id="fdroid-version-sub"[^>]*>v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "fdroid-version-sub")
        t = replace_sub(t, r'(id="install-status-sub"[^>]*>Installed v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "install-status-sub")
        t = replace_sub(t, r'(id="setting-version-val"[^>]*>v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "setting-version-val")
        t = replace_sub(t, r'(id="about-version-meta"[^>]*>v)\d+\.\d+\.\d+', rf"\g<1>{ver}", "about-version-meta")
        return t

    changed_any |= update_file("app/src/main/assets/web_companion/index.html", bump_web_companion_html)

    # 6. Outbound HTTP headers in RnaFreeAiRouter.kt, TvSearchDialog.kt & AI_SYSTEM.md
    def bump_headers(t: str) -> str:
        t = replace_sub(t, r"(RNA-TV-Launcher/)\d+\.\d+\.\d+", rf"\g<1>{ver}", "User-Agent header")
        t = replace_sub(t, r"(RNA-TV:)\d+\.\d+\.\d+(:android)", rf"\g<1>{ver}\g<2>", "Client-Agent header", required=False)
        return t

    changed_any |= update_file("app/src/main/java/com/frostysys/ui/tv/RnaFreeAiRouter.kt", bump_headers)
    changed_any |= update_file("app/src/main/java/com/frostysys/ui/tv/TvSearchDialog.kt", bump_headers)
    changed_any |= update_file("AI_SYSTEM.md", bump_headers)

    # 7. Main Website (website/index.html & website/app.js)
    def bump_website_html(t: str) -> str:
        t = replace_sub(t, r'(id="hero-version-pill">RNA\. TV v)\d+\.\d+\.\d+', rf"\g<1>{ver}", "hero-version-pill")
        t = replace_sub(t, r'(id="release-tag-pill">v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "release-tag-pill")
        t = replace_sub(
            t,
            r'(id="release-title">RNA\. TV v)\d+\.\d+\.\d+( — .*?Plugin v)\d+\.\d+(?:\.\d+)?(<)',
            rf"\g<1>{ver}\g<2>{pver}\g<3>",
            "release-title",
            required=False,
        )
        t = replace_sub(t, r'(id="release-title">RNA\. TV v)\d+\.\d+\.\d+', rf"\g<1>{ver}", "release-title tv")
        t = replace_sub(t, r'(id="plugin-version-chip">v)\d+\.\d+(?:\.\d+)?(<)', rf"\g<1>{pver}\g<2>", "plugin-version-chip")
        t = replace_sub(t, r'(title="Download RNA Plugin APK \(v)\d+\.\d+(?:\.\d+)?(\)")', rf"\g<1>{pver}\g<2>", "plugin button tooltip")
        t = replace_sub(t, r'(id="floating-version-text">RNA\. TV v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "floating-version-text")
        t = replace_sub(t, r'(id="footer-version-label">v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "footer-version-label")
        t = replace_sub(t, r'(href="styles\.css\?v=)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", "styles.css cache-bust")
        t = replace_sub(t, r'(src="app\.js\?v=)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", "app.js cache-bust")
        t = re.sub(
            r"https://github\.com/frosty-sys/rnatv/releases/download/v\d+\.\d+\.\d+/RNA-v\d+\.\d+\.\d+-github\.apk",
            f"https://github.com/frosty-sys/rnatv/releases/download/v{ver}/RNA-v{ver}-github.apk",
            t,
        )
        t = re.sub(
            r"https://github\.com/frosty-sys/rnatv/releases/download/v\d+\.\d+\.\d+/RNA-Plugin-v\d+\.\d+(?:\.\d+)?-github\.apk",
            f"https://github.com/frosty-sys/rnatv/releases/download/v{ver}/RNA-Plugin-v{pver}-github.apk",
            t,
        )
        return t

    def bump_website_js(t: str) -> str:
        t = replace_sub(t, r'(Got it! On RNA\. TV v)\d+\.\d+\.\d+', rf"\g<1>{ver}", "website AI demo version")
        t = re.sub(r'(String\(raw \|\| "v)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r'(if \(!t\) return "v)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r'(feed\.tag \|\| "v)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r'(rel\.tag_name \|\| "v)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = replace_sub(t, r'(data\.versionName \|\| "v)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", "website fallback tag")
        t = replace_sub(
            t,
            r'(feed\.tag \|\| "v)\d+\.\d+\.\d+(")',
            rf"\g<1>{ver}\g<2>",
            "website feedTag fallback",
            required=False,
        )
        t = replace_sub(
            t,
            r'(String\(pluginVer \|\| ")\d+\.\d+(?:\.\d+)?("\)\.trim\(\)\.replace\(/\^v/i, ""\) \|\| ")\d+\.\d+(?:\.\d+)?(")',
            rf"\g<1>{pver}\g<2>{pver}\g<3>",
            "website pluginVer fallback",
        )
        t = replace_sub(t, r'(Showing bundled v)\d+\.\d+\.\d+', rf"\g<1>{ver}", "website offline fallback")
        t = replace_sub(t, r'(syncPluginFromMeta\("v)\d+\.\d+\.\d+("\);)', rf"\g<1>{ver}\g<2>", "website syncPluginFromMeta fallback")
        return t

    changed_any |= update_file("website/index.html", bump_website_html)
    changed_any |= update_file("website/app.js", bump_website_js)

    # 8. Full Help Documentation Website (website/help/*.html & search-index.js)
    def bump_help_html(t: str) -> str:
        t = re.sub(
            r'(<meta name="description" content="Official documentation for RNA\. TV v)\d+\.\d+\.\d+( and RNA Plugin v)\d+\.\d+(?:\.\d+)?(\." />)',
            rf"\g<1>{ver}\g<2>{pver}\g<3>",
            t,
        )
        t = re.sub(r'(href="help\.css\?v=)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r'(src="search-index\.js\?v=)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r'(src="help\.js\?v=)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = re.sub(
            r"(<span>RNA\. TV v)\d+\.\d+\.\d+( • RNA Plugin v)\d+\.\d+(?:\.\d+)?( • Licensed under GPL-3\.0</span>)",
            rf"\g<1>{ver}\g<2>{pver}\g<3>",
            t,
        )
        t = re.sub(r"(RNA Plugin Failsafe Launcher \(v)\d+\.\d+(?:\.\d+)?(\))", rf"\g<1>{pver}\g<2>", t)
        t = re.sub(r"(RNA Plugin \(v)\d+\.\d+(?:\.\d+)?(\))", rf"\g<1>{pver}\g<2>", t)
        t = re.sub(r"(<div class=\"doc-badge\">RNA\. TV v)\d+\.\d+\.\d+( • )", rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r"(accurate reference docs for RNA\. TV v)\d+\.\d+\.\d+( in one step\.)", rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r"(You are helping me use and troubleshoot RNA\. TV \(v)\d+\.\d+\.\d+(\) on Android TV\.)", rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r"(RNA\. TV version \(<code>v)\d+\.\d+\.\d+(</code>\))", rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r"(<code>com\.frostysys\.rnaplugin</code>, <code>v)\d+\.\d+(?:\.\d+)?(</code>)", rf"\g<1>{pver}\g<2>", t)
        t = re.sub(r"RNA-v\d+\.\d+\.\d+-github\.apk", f"RNA-v{ver}-github.apk", t)
        t = re.sub(r"RNA-Plugin-v\d+\.\d+(?:\.\d+)?-github\.apk", f"RNA-Plugin-v{pver}-github.apk", t)
        return t

    help_dir = ROOT / "website/help"
    if help_dir.exists():
        for html_path in sorted(help_dir.glob("*.html")):
            rel = str(html_path.relative_to(ROOT))
            changed_any |= update_file(rel, bump_help_html)

    changed_any |= update_file(
        "website/help/search-index.js",
        lambda t: replace_sub(
            t,
            r"(RNA Plugin Failsafe Launcher \(v)\d+\.\d+(?:\.\d+)?(\))",
            rf"\g<1>{pver}\g<2>",
            "help search-index plugin title",
        ),
    )

    # 9. Unified documentation.md (preserving historical notes like v4.1.1+, v4.1.5+, v4.1.6, Security Hardening Summary v4.1.7)
    def bump_documentation_md(t: str) -> str:
        t = replace_sub(t, r"^(# RNA\. TV Complete Documentation \(v)\d+\.\d+\.\d+(\))$", rf"\g<1>{ver}\g<2>", "docs H1 version")
        t = replace_sub(
            t,
            r"^(Official unified documentation for \*\*RNA\. TV \(v)\d+\.\d+\.\d+(\)\*\* and \*\*RNA Plugin \(v)\d+\.\d+(?:\.\d+)?(\)\*\*)",
            rf"\g<1>{ver}\g<2>{pver}\g<3>",
            "docs header summary",
        )
        t = replace_sub(
            t,
            r"(\[RNA Plugin Failsafe Launcher \(v)\d+\.\d+(?:\.\d+)?(\)\]\(#rna-plugin-failsafe-launcher-v)\d+(\))",
            rf"\g<1>{pver}\g<2>{pver_slug}\g<3>",
            "docs TOC plugin link",
        )
        t = replace_sub(
            t,
            r"^(## RNA Plugin Failsafe Launcher \(v)\d+\.\d+(?:\.\d+)?(\))$",
            rf"\g<1>{pver}\g<2>",
            "docs plugin H2 heading",
        )
        t = replace_sub(
            t,
            r"(\*\*RNA Plugin\*\* \(`com\.frostysys\.rnaplugin`, `v)\d+\.\d+(?:\.\d+)?(`\))",
            rf"\g<1>{pver}\g<2>",
            "docs plugin intro version",
        )
        t = replace_sub(
            t,
            r"(RNA\. TV version \(`v)\d+\.\d+\.\d+(`\))",
            rf"\g<1>{ver}\g<2>",
            "docs troubleshooting version",
        )
        t = replace_sub(
            t,
            r"(You are helping me use and troubleshoot RNA\. TV \(v)\d+\.\d+\.\d+(\) on Android TV\.)",
            rf"\g<1>{ver}\g<2>",
            "docs AI prompt version",
        )
        t = re.sub(r"RNA-v\d+\.\d+\.\d+-github\.apk", f"RNA-v{ver}-github.apk", t)
        t = re.sub(r"RNA-Plugin-v\d+\.\d+(?:\.\d+)?-github\.apk", f"RNA-Plugin-v{pver}-github.apk", t)
        return t

    changed_any |= update_file("documentation.md", bump_documentation_md)

    # 10. Root docs, templates & badges
    def bump_security_md(t: str) -> str:
        t = replace_sub(t, r"(\|\s*\*\*`v)\d+\.\d+\.\d+(`\*\*\s*\*\(Latest\)\*)", rf"\g<1>{ver}\g<2>", "SECURITY latest TV row")
        t = replace_sub(
            t,
            r"(\|\s*\*\*`RNA Plugin v)\d+\.\d+(?:\.\d+)?(`\*\*\s*\*\(Latest\)\*\s*\|\s*✅\s*\|\s*Optional pure-Java failsafe HOME launcher \(`versionCode )\d+(`\)\s*\|)",
            rf"\g<1>{pver}\g<2>{pcode}\g<3>",
            "SECURITY latest plugin row",
        )
        t = replace_sub(t, r"(\|\s*\*\*`< v)\d+\.\d+\.\d+(`\*\*)", rf"\g<1>{ver}\g<2>", "SECURITY older row")
        t = replace_sub(t, r"(\*\*RNA Plugin v)\d+\.\d+(?:\.\d+)?(\*\* recovery updater)", rf"\g<1>{pver}\g<2>", "SECURITY plugin updater line")
        t = replace_sub(
            t,
            r"(e\.g\.,\s*`v)\d+\.\d+\.\d+(`\s*/\s*Plugin\s*`v)\d+\.\d+(?:\.\d+)?(`)",
            rf"\g<1>{ver}\g<2>{pver}\g<3>",
            "SECURITY report example",
            required=False,
        )
        return t

    changed_any |= update_file("SECURITY.md", bump_security_md)

    changed_any |= update_file(
        "CONTRIBUTING.md",
        lambda t: replace_sub(t, r"(e\.g\.,\s*`v)\d+\.\d+\.\d+(`)", rf"\g<1>{ver}\g<2>", "CONTRIBUTING example"),
    )

    changed_any |= update_file(
        ".github/ISSUE_TEMPLATE/bug_report.yml",
        lambda t: replace_sub(t, r"(placeholder:\s*e\.g\.,\s*v)\d+\.\d+\.\d+", rf"\g<1>{ver}", "bug_report placeholder"),
    )

    changed_any |= update_file(
        "assets/release-badge.svg",
        lambda t: replace_sub(
            replace_sub(t, r"(release:\s*v)\d+\.\d+\.\d+", rf"\g<1>{ver}", "release-badge aria/title"),
            r"(>v)\d+\.\d+\.\d+(<)",
            rf"\g<1>{ver}\g<2>",
            "release-badge text",
        ),
    )

    def bump_readme(t: str) -> str:
        t = replace_sub(t, r"(RNA-v)\d+\.\d+\.\d+(-github\.apk)", rf"\g<1>{ver}\g<2>", "README github apk")
        t = replace_sub(t, r"(RNA-v)\d+\.\d+\.\d+(\.apk)", rf"\g<1>{ver}\g<2>", "README web companion apk")
        t = replace_sub(t, r"(RNA-Plugin-v)\d+\.\d+(?:\.\d+)?(-github\.apk)", rf"\g<1>{pver}\g<2>", "README plugin apk")
        t = replace_sub(
            t,
            r"(### Failsafe Launcher — RNA Plugin \(`v)\d+\.\d+(?:\.\d+)?(`, Separate Module\))",
            rf"\g<1>{pver}\g<2>",
            "README plugin heading",
        )
        t = replace_sub(t, r"(`Installed v)\d+\.\d+(?:\.\d+)?(`)", rf"\g<1>{pver}\g<2>", "README plugin badge")
        t = replace_sub(
            t,
            r"(\*\*RNA Plugin\*\* \(`com\.frostysys\.rnaplugin`, `v)\d+\.\d+(?:\.\d+)?(`\))",
            rf"\g<1>{pver}\g<2>",
            "README plugin intro version",
        )
        return t

    changed_any |= update_file("README.md", bump_readme)

    print(f"DONE (changed={changed_any})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
