#!/usr/bin/env python3
"""Safely bump active RNA. TV version references across the repository.

Intentionally skips historical archives (app/releases/* and
fastlane/metadata/android/en-US/changelogs/*) so release history is never rewritten.
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SEMVER_RE = re.compile(r"^\d+\.\d+\.\d+$")


def normalize_version(raw: str) -> str:
    cleaned = raw.strip().lstrip("vV")
    if not SEMVER_RE.match(cleaned):
        raise ValueError(f"Expected semantic version X.Y.Z, got: {raw!r}")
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
    parser = argparse.ArgumentParser(description="Bump active RNA. TV version references.")
    parser.add_argument("--version", required=True, help="Target version (e.g. 4.0.4 or v4.0.4)")
    parser.add_argument("--version-code", type=int, default=0, help="Optional explicit Android versionCode")
    args = parser.parse_args()

    ver = normalize_version(args.version)

    gradle_path = ROOT / "app/build.gradle.kts"
    gradle_text = gradle_path.read_text(encoding="utf-8")
    m_code = re.search(r"versionCode\s*=\s*(\d+)", gradle_text)
    current_code = int(m_code.group(1)) if m_code else 0
    vcode = args.version_code if args.version_code > 0 else compute_version_code(ver, current_code)
    print(f"Target version: v{ver} (versionCode {vcode}, previous {current_code})")

    changed_any = False

    # 1. app/build.gradle.kts
    changed_any |= update_file(
        "app/build.gradle.kts",
        lambda t: replace_sub(
            replace_sub(t, r"(versionCode\s*=\s*)\d+", rf"\g<1>{vcode}", "gradle versionCode"),
            r'(versionName\s*=\s*")\d+\.\d+\.\d+(")',
            rf"\g<1>{ver}\g<2>",
            "gradle versionName",
        ),
    )

    # 2. Web companion app.js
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

    # 3. Web companion index.html (targeted element IDs only)
    def bump_web_companion_html(t: str) -> str:
        t = replace_sub(t, r'(id="install-version-badge"[^>]*>v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "install-version-badge")
        t = replace_sub(t, r'(id="fdroid-version-sub"[^>]*>v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "fdroid-version-sub")
        t = replace_sub(t, r'(id="install-status-sub"[^>]*>Installed v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "install-status-sub")
        t = replace_sub(t, r'(id="setting-version-val"[^>]*>v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "setting-version-val")
        return t

    changed_any |= update_file("app/src/main/assets/web_companion/index.html", bump_web_companion_html)

    # 4. Outbound HTTP headers in RnaFreeAiRouter.kt & TvSearchDialog.kt
    def bump_headers(t: str) -> str:
        t = replace_sub(t, r"(RNA-TV-Launcher/)\d+\.\d+\.\d+", rf"\g<1>{ver}", "User-Agent header")
        t = replace_sub(t, r"(RNA-TV:)\d+\.\d+\.\d+(:android)", rf"\g<1>{ver}\g<2>", "Client-Agent header", required=False)
        return t

    changed_any |= update_file("app/src/main/java/com/frosty-sys/ui/tv/RnaFreeAiRouter.kt", bump_headers)
    changed_any |= update_file("app/src/main/java/com/frosty-sys/ui/tv/TvSearchDialog.kt", bump_headers)

    # 5. Website fallback version strings
    def bump_website_html(t: str) -> str:
        t = replace_sub(t, r'(id="hero-version-pill">RNA\. TV v)\d+\.\d+\.\d+', rf"\g<1>{ver}", "hero-version-pill")
        t = replace_sub(t, r'(id="release-tag-pill">v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "release-tag-pill")
        t = replace_sub(t, r'(id="release-title">RNA\. TV v)\d+\.\d+\.\d+', rf"\g<1>{ver}", "release-title")
        t = replace_sub(t, r'(id="floating-version-text">RNA\. TV v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "floating-version-text")
        t = replace_sub(t, r'(id="footer-version-label">v)\d+\.\d+\.\d+(<)', rf"\g<1>{ver}\g<2>", "footer-version-label")
        t = replace_sub(t, r'(href="styles\.css\?v=)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", "styles.css cache-bust")
        t = replace_sub(t, r'(src="app\.js\?v=)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", "app.js cache-bust")
        t = re.sub(r"https://github\.com/frosty-sys/rnatv/releases/download/v\d+\.\d+\.\d+/RNA-v\d+\.\d+\.\d+-github\.apk", f"https://github.com/frosty-sys/rnatv/releases/download/v{ver}/RNA-v{ver}-github.apk", t)
        return t

    def bump_website_js(t: str) -> str:
        t = re.sub(r'(String\(raw \|\| "v)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r'(if \(!t\) return "v)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r'(feed\.tag \|\| "v)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = re.sub(r'(rel\.tag_name \|\| "v)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", t)
        t = replace_sub(t, r'(data\.versionName \|\| "v)\d+\.\d+\.\d+(")', rf"\g<1>{ver}\g<2>", "website fallback tag")
        t = replace_sub(t, r'(Showing bundled v)\d+\.\d+\.\d+', rf"\g<1>{ver}", "website offline fallback")
        return t

    changed_any |= update_file("website/index.html", bump_website_html)
    changed_any |= update_file("website/app.js", bump_website_js)

    # 6. Small docs / templates / badges (targeted lines only!)
    changed_any |= update_file(
        "SECURITY.md",
        lambda t: replace_sub(
            replace_sub(
                replace_sub(t, r"(\|\s*\*\*`v)\d+\.\d+\.\d+(`\*\*\s*\*\(Latest\)\*)", rf"\g<1>{ver}\g<2>", "SECURITY latest row"),
                r"(\|\s*\*\*`< v)\d+\.\d+\.\d+(`\*\*)",
                rf"\g<1>{ver}\g<2>",
                "SECURITY older row",
            ),
            r"(e\.g\.,\s*`v)\d+\.\d+\.\d+(`)",
            rf"\g<1>{ver}\g<2>",
            "SECURITY example",
            required=False,
        ),
    )

    changed_any |= update_file(
        "CONTRIBUTING.md",
        lambda t: replace_sub(t, r"(e\.g\.,\s*`v)\d+\.\d+\.\d+(`)", rf"\g<1>{ver}\g<2>", "CONTRIBUTING example"),
    )

    changed_any |= update_file(
        ".github/ISSUE_TEMPLATE/bug_report.yml",
        lambda t: replace_sub(t, r"(placeholder:\s*e\.g\.,\s*v)\d+\.\d+\.\d+", rf"\g<1>{ver}", "bug_report placeholder"),
    )

    changed_any |= update_file("AI_SYSTEM.md", bump_headers)

    changed_any |= update_file(
        "assets/release-badge.svg",
        lambda t: replace_sub(
            replace_sub(t, r"(release:\s*v)\d+\.\d+\.\d+", rf"\g<1>{ver}", "release-badge aria/title"),
            r"(>v)\d+\.\d+\.\d+(<)",
            rf"\g<1>{ver}\g<2>",
            "release-badge text",
        ),
    )

    changed_any |= update_file(
        "README.md",
        lambda t: replace_sub(
            replace_sub(t, r"(RNA-v)\d+\.\d+\.\d+(-github\.apk)", rf"\g<1>{ver}\g<2>", "README github apk"),
            r"(RNA-v)\d+\.\d+\.\d+(\.apk)",
            rf"\g<1>{ver}\g<2>",
            "README web companion apk",
        ),
    )

    print(f"DONE (changed={changed_any})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
