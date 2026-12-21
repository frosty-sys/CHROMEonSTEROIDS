#!/usr/bin/env python3
"""Generate static GitHub Pages update feeds (update.json, description.txt, description.html)
from the latest GitHub Release, falling back gracefully to app/releases/RELEASE_NOTES_v*.md.
"""
from __future__ import annotations

import json
import os
import re
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
REPO = os.environ.get("GITHUB_REPOSITORY", "frosty-sys/rnatv")
OUT_DIR = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "_site"


def strip_html_comments(text: str) -> str:
    cleaned = re.sub(r"<!--[\s\S]*?-->", "", text).strip()
    seen_fc = set()
    out_lines = []
    for line in cleaned.splitlines():
        key = line.strip()
        if key.startswith("**Full Changelog**:") or key.startswith("Full Changelog:"):
            if key in seen_fc:
                continue
            seen_fc.add(key)
        out_lines.append(line)
    return "\n".join(out_lines).strip()


def extract_first_sentence(body: str) -> str:
    clean = strip_html_comments(body)
    for raw_line in clean.splitlines():
        line = raw_line.strip()
        if not line or line.startswith(("#", "|", "---", "***", "![", "[![", "<")):
            continue
        line = line.lstrip(">").strip()
        line = re.sub(r"^[•*\-+]\s+", "", line)
        line = re.sub(r"\[([^\]]+)]\([^)]+\)", r"\1", line)
        line = line.replace("**", "").replace("__", "").replace("`", "").strip()
        if not line:
            continue
        m = re.search(r"(?<!\d)\.(?=\s|$)|[!?](?=\s|$)", line)
        return line[: m.end()].strip() if m else line
    return ""


def read_gradle_version() -> tuple[str, int]:
    gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    vn = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)
    vc = re.search(r"versionCode\s*=\s*(\d+)", gradle)
    return (vn.group(1) if vn else "4.0.5", int(vc.group(1)) if vc else 405)


def pick_best_apk(assets: list[dict]) -> dict | None:
    best = None
    best_score = -1
    for a in assets:
        name = str(a.get("name", ""))
        url = str(a.get("browser_download_url", ""))
        if not name.lower().endswith(".apk") or not url:
            continue
        lower = name.lower()
        if "-github.apk" in lower or "_github.apk" in lower:
            score = 3
        elif "fdroid" not in lower and "f-droid" not in lower:
            score = 2
        else:
            score = 0
        if score > best_score:
            best_score = score
            best = a
    return best


def fetch_latest_release() -> dict | None:
    token = os.environ.get("GITHUB_TOKEN", "").strip()
    headers = {
        "Accept": "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "RNA-TV-Pages-Builder",
    }
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(f"https://api.github.com/repos/{REPO}/releases/latest", headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            if resp.status == 200:
                return json.loads(resp.read().decode("utf-8"))
    except Exception as exc:
        print(f"WARN: GitHub API fetch failed ({exc}); using local release notes fallback.", file=sys.stderr)
    return None


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    gradle_ver, gradle_code = read_gradle_version()
    release = fetch_latest_release()

    if release:
        tag_name = str(release.get("tag_name") or f"v{gradle_ver}").strip()
        ver_norm = tag_name.lstrip("vV")
        title = str(release.get("name") or f"RNA. TV {tag_name}").strip()
        body = strip_html_comments(str(release.get("body") or "")).replace("\r\n", "\n")
        html_url = str(release.get("html_url") or f"https://github.com/{REPO}/releases/latest")
        published_at = str(release.get("published_at") or "")
        best_apk = pick_best_apk(release.get("assets") or [])
        apk_url = str(best_apk.get("browser_download_url")) if best_apk else f"https://github.com/{REPO}/releases/download/{tag_name}/RNA-{tag_name}-github.apk"
        apk_name = str(best_apk.get("name")) if best_apk else f"RNA-{tag_name}-github.apk"
        apk_size = int(best_apk.get("size") or 0) if best_apk else 0
        source = "GitHub Releases"
    else:
        tag_name = f"v{gradle_ver}"
        ver_norm = gradle_ver
        title = f"RNA. TV — {tag_name}"
        notes_path = ROOT / "app/releases" / f"RELEASE_NOTES_{tag_name}.md"
        if notes_path.exists():
            body = strip_html_comments(notes_path.read_text(encoding="utf-8")).replace("\r\n", "\n")
        else:
            body = f"# RNA. TV {tag_name}\n\nLatest release available on GitHub Releases."
        html_url = f"https://github.com/{REPO}/releases/tag/{tag_name}"
        published_at = ""
        apk_url = f"https://github.com/{REPO}/releases/download/{tag_name}/RNA-{tag_name}-github.apk"
        apk_name = f"RNA-{tag_name}-github.apk"
        apk_size = 0
        source = "GitHub Pages"

    first_sentence = extract_first_sentence(body) or f"RNA. TV {tag_name} is available."
    payload = {
        "tag_name": tag_name,
        "version": ver_norm,
        "version_code": gradle_code,
        "name": title,
        "first_sentence": first_sentence,
        "body": body,
        "published_at": published_at,
        "html_url": html_url,
        "apk_url": apk_url,
        "apk_name": apk_name,
        "apk_size": apk_size,
        "source": source,
    }

    (OUT_DIR / "update.json").write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    legacy_text = f"{tag_name}- {first_sentence}\n\n{body}\n"
    (OUT_DIR / "description.txt").write_text(legacy_text, encoding="utf-8")
    (OUT_DIR / "description.html").write_text(legacy_text, encoding="utf-8")
    print(f"OK: Generated update.json, description.txt, description.html for {tag_name} in {OUT_DIR}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
