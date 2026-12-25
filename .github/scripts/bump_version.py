#!/usr/bin/env python3
"""Safely bump or sync active Chrome on Steroids version references across the repository.

Preserves historical release archives under app/releases/* and fastlane/metadata/android/en-US/changelogs/*.
Supports both two-part (e.g., 0.01, 0.02, 1.0) and three-part (e.g., 1.0.1) versions.
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
VER_RE = re.compile(r"^\d+\.\d+(?:\.\d+)?$")


def normalize_version(raw: str) -> str:
    cleaned = raw.strip().lstrip("vV")
    if not VER_RE.match(cleaned):
        raise ValueError(f"Expected version X.Y or X.Y.Z, got: {raw!r}")
    return cleaned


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
    parser = argparse.ArgumentParser(description="Bump or sync Chrome on Steroids version references.")
    parser.add_argument("--version", default="", help="Target version (e.g. 0.01 or 1.0.0).")
    parser.add_argument("--version-code", type=int, default=0, help="Explicit Android versionCode.")
    parser.add_argument("--sync-current", action="store_true", help="Sync active files to app/build.gradle.kts.")
    args = parser.parse_args()

    cur_ver, cur_code = read_gradle_version_info()
    if args.sync_current and not args.version:
        ver = normalize_version(cur_ver)
        vcode = args.version_code if args.version_code > 0 else cur_code
    elif args.version:
        ver = normalize_version(args.version)
        if ver == cur_ver and args.version_code <= 0:
            vcode = cur_code
        else:
            vcode = args.version_code if args.version_code > 0 else compute_version_code(ver, cur_code)
    else:
        parser.error("Provide --version X.Y[.Z] or --sync-current")
        return 2

    print(f"Chrome on Steroids target: v{ver} (versionCode {vcode}, previous v{cur_ver} / {cur_code})")
    changed = False

    # 1. Gradle
    changed |= update_file(
        "app/build.gradle.kts",
        lambda t: re.sub(
            r'(versionName\s*=\s*")\d+\.\d+(?:\.\d+)?(")',
            rf"\g<1>{ver}\g<2>",
            re.sub(r"(versionCode\s*=\s*)\d+", rf"\g<1>{vcode}", t),
        ),
    )

    # 2. Website main page & JS
    changed |= update_file(
        "website/index.html",
        lambda t: re.sub(
            r"ChromeOnSteroids-v\d+\.\d+(?:\.\d+)?-github\.apk",
            f"ChromeOnSteroids-v{ver}-github.apk",
            re.sub(
                r"(releases/download/v)\d+\.\d+(?:\.\d+)?(/)",
                rf"\g<1>{ver}\g<2>",
                re.sub(
                    r'(id="(?:hero-version-pill|floating-version-text)">Chrome on Steroids v)\d+\.\d+(?:\.\d+)?',
                    rf"\g<1>{ver}",
                    re.sub(
                        r'(id="(?:release-tag-pill|footer-version-label)">v)\d+\.\d+(?:\.\d+)?(<)',
                        rf"\g<1>{ver}\g<2>",
                        re.sub(
                            r'(id="release-title">Chrome on Steroids v)\d+\.\d+(?:\.\d+)?',
                            rf"\g<1>{ver}",
                            re.sub(
                                r'((?:styles\.css|app\.js)\?v=)\d+\.\d+(?:\.\d+)?',
                                rf"\g<1>{ver}",
                                t,
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )
    changed |= update_file(
        "website/app.js",
        lambda t: re.sub(r'(DEFAULT_TAG\s*=\s*"v)\d+\.\d+(?:\.\d+)?(")', rf"\g<1>{ver}\g<2>", t),
    )

    # 3. Website help center cache-bust & download links
    help_dir = ROOT / "website/help"
    if help_dir.exists():
        for hp in sorted(help_dir.glob("*.html")):
            rel = str(hp.relative_to(ROOT))
            changed |= update_file(
                rel,
                lambda t: re.sub(
                    r"ChromeOnSteroids-v\d+\.\d+(?:\.\d+)?-github\.apk",
                    f"ChromeOnSteroids-v{ver}-github.apk",
                    re.sub(
                        r"(releases/download/v)\d+\.\d+(?:\.\d+)?(/)",
                        rf"\g<1>{ver}\g<2>",
                        re.sub(r'((?:help\.css|help\.js|search-index\.js)\?v=)\d+\.\d+(?:\.\d+)?', rf"\g<1>{ver}", t),
                    ),
                ),
            )

    # 4. Bug report template & Security table
    changed |= update_file(
        ".github/ISSUE_TEMPLATE/bug_report.yml",
        lambda t: re.sub(r"(placeholder:\s*e\.g\.,\s*v)\d+\.\d+(?:\.\d+)?", rf"\g<1>{ver}", t),
    )
    changed |= update_file(
        "SECURITY.md",
        lambda t: re.sub(r"(\|\s*\*\*`v)\d+\.\d+(?:\.\d+)?(`\*\*\s*\*\(Latest\)\*)", rf"\g<1>{ver}\g<2>", t),
    )

    # 5. In-app updater User-Agent header fallback
    changed |= update_file(
        "app/src/main/java/com/frostysys/chrome/util/ChromeUpdater.kt",
        lambda t: re.sub(r'(USER_AGENT\s*=\s*"ChromeOnSteroids/)\d+\.\d+(?:\.\d+)?(")', rf"\g<1>{ver}\g<2>", t),
    )

    print(f"DONE (changed={changed})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
