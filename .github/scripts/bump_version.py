#!/usr/bin/env python3
"""Safely bump or sync ALL active Chrome on Steroids version references across the repository.

Preserves historical release archives under app/releases/*, fastlane/metadata/android/en-US/changelogs/*,
and CHANGELOG.md, as well as historical audit tables (e.g. documentation.md section 25 migration history).
Supports both two-part (e.g., 0.09, 1.0) and three-part (e.g., 1.0.1) versions.
"""
from __future__ import annotations

import argparse
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
VER_RE = re.compile(r"^\d+\.\d+(?:\.\d+)?$")
VER_NUM = r"\d+\.\d+(?:\.\d+)?"


def normalize_version(raw: str) -> str:
    cleaned = raw.strip().lstrip("vV")
    if not VER_RE.match(cleaned):
        raise ValueError(f"Expected version X.Y or X.Y.Z, got: {raw!r}")
    return cleaned


def version_tuple(ver: str) -> tuple[int, ...]:
    parts = [int(p) for p in ver.split(".")]
    while len(parts) < 3:
        parts.append(0)
    return tuple(parts)


def compute_version_code(version: str, current_code: int) -> int:
    parts = [int(p) for p in version.split(".")]
    if len(parts) == 2:
        candidate = parts[0] * 100 + parts[1]
    else:
        candidate = parts[0] * 10000 + parts[1] * 100 + parts[2]
    if candidate <= 0:
        return max(1, current_code)
    if candidate < current_code:
        return current_code + 1
    return candidate


def read_gradle_version_info() -> tuple[str, int]:
    gradle_path = ROOT / "app/build.gradle.kts"
    text = gradle_path.read_text(encoding="utf-8")
    m_name = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    m_code = re.search(r"versionCode\s*=\s*(\d+)", text)
    if not m_name:
        raise ValueError("Could not find versionName in app/build.gradle.kts")
    return m_name.group(1).strip(), int(m_code.group(1)) if m_code else 1


def update_file(rel_path: str, transform, check_only: bool = False) -> bool:
    path = ROOT / rel_path
    if not path.exists():
        print(f"SKIP: {rel_path} not found")
        return False
    original = path.read_text(encoding="utf-8")
    updated = transform(original)
    if updated != original:
        if check_only:
            print(f"OUTDATED: {rel_path}")
        else:
            path.write_text(updated, encoding="utf-8")
            print(f"UPDATED: {rel_path}")
        return True
    print(f"UNCHANGED: {rel_path}")
    return False


def replace_common_artifacts(text: str, ver: str) -> str:
    text = re.sub(rf"ChromeOnSteroids-v{VER_NUM}-github\.apk", f"ChromeOnSteroids-v{ver}-github.apk", text)
    text = re.sub(rf"ChromeOnSteroids-v{VER_NUM}-github-(arm64-v8a|armeabi-v7a|x86_64)\.apk", rf"ChromeOnSteroids-v{ver}-github-\1.apk", text)
    text = re.sub(rf"ChromeOnSteroids-v{VER_NUM}-github-webview\.apk", f"ChromeOnSteroids-v{ver}-github-webview.apk", text)
    text = re.sub(rf"ChromeOnSteroids-v{VER_NUM}\.source-code\.zip", f"ChromeOnSteroids-v{ver}.source-code.zip", text)
    text = re.sub(rf"(releases/download/v){VER_NUM}(/)", rf"\g<1>{ver}\g<2>", text)
    text = re.sub(rf"(ChromeOnSteroids/){VER_NUM}", rf"\g<1>{ver}", text)
    text = re.sub(rf"(ChromeOnSteroids:){VER_NUM}(:android)", rf"\g<1>{ver}\g<2>", text)
    return text


def sync_website_index(text: str, ver: str) -> str:
    text = replace_common_artifacts(text, ver)
    text = re.sub(rf'(id="(?:hero-version-pill|floating-version-text)">Chrome on Steroids v){VER_NUM}', rf"\g<1>{ver}", text)
    text = re.sub(rf'(id="(?:release-tag-pill|footer-version-label)">v){VER_NUM}(<)', rf"\g<1>{ver}\g<2>", text)
    text = re.sub(rf'(id="release-title">Chrome on Steroids v){VER_NUM}', rf"\g<1>{ver}", text)
    text = re.sub(rf'((?:styles\.css|app\.js)\?v=){VER_NUM}', rf"\g<1>{ver}", text)
    text = re.sub(rf"(Chrome on Steroids v){VER_NUM}", rf"\g<1>{ver}", text)
    return text


def sync_help_html(text: str, ver: str) -> str:
    text = replace_common_artifacts(text, ver)
    text = re.sub(rf'((?:help\.css|help\.js|search-index\.js)\?v=){VER_NUM}', rf"\g<1>{ver}", text)
    text = re.sub(rf"(Chrome on Steroids v){VER_NUM}", rf"\g<1>{ver}", text)
    text = re.sub(rf"((?:Grab|Download) v){VER_NUM}( or (?:report|open))", rf"\g<1>{ver}\g<2>", text)
    text = re.sub(rf"(Latest Release: v){VER_NUM}", rf"\g<1>{ver}", text)
    text = re.sub(rf"(>v){VER_NUM}(<)", rf"\g<1>{ver}\g<2>", text)
    return text


def sync_readme(text: str, ver: str, vcode: int) -> str:
    text = replace_common_artifacts(text, ver)
    text = re.sub(rf"(\[!\[Version v){VER_NUM}(\]\(https://img\.shields\.io/badge/Release-v){VER_NUM}(-)", rf"\g<1>{ver}\g<2>{ver}\g<3>", text)
    text = re.sub(rf"(\*\*Chrome on Steroids\*\* \(`com\.frostysys\.chromeonsteroids`, \*\*`v){VER_NUM}(`\*\*\))", rf"\g<1>{ver}\g<2>", text)
    text = re.sub(rf"(\*\*About\*\* \(`v){VER_NUM}(`, `versionCode )\d+(`)", rf"\g<1>{ver}\g<2>{vcode}\g<3>", text)
    text = re.sub(rf"(Shows installed `versionName` \(`v){VER_NUM}(`\) and `versionCode` \(`)\d+(`\))", rf"\g<1>{ver}\g<2>{vcode}\g<3>", text)
    text = re.sub(rf"(RELEASE_NOTES_v){VER_NUM}(\.md\s+# Current release notes \(v){VER_NUM}(\))", rf"\g<1>{ver}\g<2>{ver}\g<3>", text)
    text = re.sub(rf"(CHANGELOG\.md\s+# Release changelog \(v){VER_NUM}(\))", rf"\g<1>{ver}\g<2>", text)
    return text


def sync_security_md(text: str, ver: str, vcode: int) -> str:
    text = re.sub(rf"(\|\s*\*\*`v){VER_NUM}(`\*\*\s*\*\(Latest\)\*.*?`versionCode )\d+(`)", rf"\g<1>{ver}\g<2>{vcode}\g<3>", text)
    text = re.sub(rf"(\|\s*\*\*`v){VER_NUM}(`\*\*\s*\*\(Latest\)\*)", rf"\g<1>{ver}\g<2>", text)
    text = re.sub(rf"(Affected Chrome on Steroids version \(e\.g\., `v){VER_NUM}(`\))", rf"\g<1>{ver}\g<2>", text)
    return text


def sync_documentation_md(text: str, ver: str, vcode: int) -> str:
    lines = text.splitlines(keepends=True)
    in_migration_audit = False
    out = []
    for line in lines:
        if line.startswith("## 25. Repository Cleanup & Migration Audit"):
            in_migration_audit = True
        elif in_migration_audit and line.startswith("## "):
            in_migration_audit = False
        if not in_migration_audit:
            line = re.sub(rf"(\*\*Version:\*\*\s*`v){VER_NUM}(`\s*\(`versionCode )\d+(`\))", rf"\g<1>{ver}\g<2>{vcode}\g<3>", line)
            line = re.sub(rf"(Installed version display \(`v){VER_NUM}(` / `versionCode )\d+(`\))", rf"\g<1>{ver}\g<2>{vcode}\g<3>", line)
            line = re.sub(rf"(version \(`){VER_NUM}(`\), version code \(`)\d+(`\))", rf"\g<1>{ver}\g<2>{vcode}\g<3>", line)
            line = re.sub(rf"(displaying version \(`v){VER_NUM}(`\))", rf"\g<1>{ver}\g<2>", line)
            line = replace_common_artifacts(line, ver)
            line = re.sub(rf'("tag_name":\s*"v){VER_NUM}(")', rf"\g<1>{ver}\g<2>", line)
            line = re.sub(rf'("version":\s*"){VER_NUM}(")', rf"\g<1>{ver}\g<2>", line)
            line = re.sub(rf'("version_code":\s*)\d+(,)', rf"\g<1>{vcode}\g<2>", line)
            line = re.sub(rf'("name":\s*"Chrome on Steroids v){VER_NUM}(")', rf"\g<1>{ver}\g<2>", line)
            line = re.sub(rf'(Chrome on Steroids \(v){VER_NUM}(, versionCode )\d+(\))', rf"\g<1>{ver}\g<2>{vcode}\g<3>", line)
            line = re.sub(rf'("body":\s*"# Chrome on Steroids v){VER_NUM}', rf"\g<1>{ver}", line)
            line = re.sub(rf'("html_url":\s*"https://github\.com/frosty-sys/CHROMEonSTEROIDS/releases/tag/v){VER_NUM}(")', rf"\g<1>{ver}\g<2>", line)
            line = re.sub(rf"(## 28\. Manual QA Test Matrix \(`v){VER_NUM}(`\))", rf"\g<1>{ver}\g<2>", line)
            line = re.sub(rf"(Quick orientation to Chrome on Steroids `v){VER_NUM}(`)", rf"\g<1>{ver}\g<2>", line)
            line = re.sub(rf"(e\.g\., v){VER_NUM}", rf"\g<1>{ver}", line)
        out.append(line)
    return "".join(out)


def sync_ai_system_md(text: str, ver: str) -> str:
    return replace_common_artifacts(text, ver)


def main() -> int:
    parser = argparse.ArgumentParser(description="Bump or sync active Chrome on Steroids version references.")
    parser.add_argument("--version", default="", help="Target version (e.g. 0.09 or 1.0.0).")
    parser.add_argument("--version-code", type=int, default=0, help="Explicit Android versionCode.")
    parser.add_argument("--sync-current", action="store_true", help="Sync active files to app/build.gradle.kts.")
    parser.add_argument("--no-downgrade", action="store_true", help="Skip without modifying files if target version is lower than Gradle versionName.")
    parser.add_argument("--check", action="store_true", help="Check if any active file is out of sync without modifying files.")
    args = parser.parse_args()

    cur_ver, cur_code = read_gradle_version_info()
    if (args.sync_current or args.check) and not args.version:
        ver = normalize_version(cur_ver)
        vcode = args.version_code if args.version_code > 0 else cur_code
    elif args.version:
        ver = normalize_version(args.version)
        if args.no_downgrade and version_tuple(ver) < version_tuple(cur_ver):
            print(f"SKIP: Requested v{ver} is older than current Gradle v{cur_ver} (--no-downgrade active).")
            return 0
        if ver == cur_ver and args.version_code <= 0:
            vcode = cur_code
        else:
            vcode = args.version_code if args.version_code > 0 else compute_version_code(ver, cur_code)
    else:
        parser.error("Provide --version X.Y[.Z], --sync-current, or --check")
        return 2

    print(f"Chrome on Steroids target: v{ver} (versionCode {vcode}, previous v{cur_ver} / {cur_code})")
    changed = False
    chk = args.check

    # 1. Gradle
    changed |= update_file(
        "app/build.gradle.kts",
        lambda t: re.sub(
            rf'(versionName\s*=\s*"){VER_NUM}(")',
            rf"\g<1>{ver}\g<2>",
            re.sub(r"(versionCode\s*=\s*)\d+", rf"\g<1>{vcode}", t),
        ),
        chk,
    )

    # 2. Website main page & JS
    changed |= update_file("website/index.html", lambda t: sync_website_index(t, ver), chk)
    changed |= update_file(
        "website/app.js",
        lambda t: replace_common_artifacts(
            re.sub(rf'(DEFAULT_TAG\s*=\s*"v){VER_NUM}(")', rf"\g<1>{ver}\g<2>", t),
            ver,
        ),
        chk,
    )

    # 3. Website help center (ALL html guides + search index)
    help_dir = ROOT / "website/help"
    if help_dir.exists():
        for hp in sorted(help_dir.glob("*.html")):
            rel = str(hp.relative_to(ROOT))
            changed |= update_file(rel, lambda t: sync_help_html(t, ver), chk)
        changed |= update_file("website/help/search-index.js", lambda t: replace_common_artifacts(t, ver), chk)

    # 4. Docs & GitHub templates
    changed |= update_file("README.md", lambda t: sync_readme(t, ver, vcode), chk)
    changed |= update_file("SECURITY.md", lambda t: sync_security_md(t, ver, vcode), chk)
    changed |= update_file("AI_SYSTEM.md", lambda t: sync_ai_system_md(t, ver), chk)
    changed |= update_file("documentation.md", lambda t: sync_documentation_md(t, ver, vcode), chk)
    changed |= update_file(
        ".github/ISSUE_TEMPLATE/bug_report.yml",
        lambda t: re.sub(rf"(placeholder:\s*e\.g\.,\s*v){VER_NUM}", rf"\g<1>{ver}", t),
        chk,
    )

    # 5. Kotlin User-Agent fallback safety check (prefers BuildConfig.VERSION_NAME)
    for kt_rel in (
        "app/src/main/java/com/frostysys/chrome/util/ChromeUpdater.kt",
        "app/src/main/java/com/frostysys/chrome/util/VideoDownloadHelper.kt",
        "app/src/main/java/com/frostysys/chrome/ai/SteroidsAiRouter.kt",
    ):
        changed |= update_file(kt_rel, lambda t: replace_common_artifacts(t, ver), chk)

    print(f"DONE (changed={changed}, check_only={chk})")
    return 1 if (chk and changed) else 0


if __name__ == "__main__":
    raise SystemExit(main())
