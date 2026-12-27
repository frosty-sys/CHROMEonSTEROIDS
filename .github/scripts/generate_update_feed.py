#!/usr/bin/env python3
"""Generate static GitHub Pages update feeds for Chrome on Steroids:
  - update.json, description.txt, description.html
  - update/SHA256SUMS.txt (when available from GitHub Releases or local root)

Falls back gracefully to local Gradle versions & release notes when offline / API unavailable.
"""
from __future__ import annotations

import json
import os
import re
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
REPO = os.environ.get("GITHUB_REPOSITORY", "frosty-sys/CHROMEonSTEROIDS")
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


SUMMARY_TAG_RE = re.compile(
    r"<!--\s*SUMMARY_START\s*-->([\s\S]*?)<!--\s*SUMMARY_END\s*-->",
    re.IGNORECASE,
)


def _clean_blockquote_lines(block: str) -> str:
    cleaned_lines = []
    for raw_line in block.splitlines():
        line = raw_line.strip()
        if not line:
            continue
        if line.startswith(">"):
            line = line[1:].strip()
        if line:
            cleaned_lines.append(line)
    return re.sub(r"\s+", " ", " ".join(cleaned_lines)).strip()


def _unwrap_outer_bold(text: str) -> str:
    s = text.strip()
    if s.startswith("**") and s.endswith("**") and len(s) > 4:
        inner = s[2:-2].strip()
        if "**" not in inner:
            return inner
    return s


def to_plain_summary(text: str) -> str:
    s = re.sub(r"\[([^\]]+)]\([^)]+\)", r"\1", text)
    s = s.replace("**", "").replace("__", "").replace("`", "")
    return re.sub(r"\s+", " ", s).strip()


def _truncate_clean(text: str, max_len: int = 380) -> str:
    s = re.sub(r"\s+", " ", text).strip()
    if len(s) <= max_len:
        return s
    cut = s[:max_len].rsplit(" ", 1)[0].rstrip(" ,;:-")
    return f"{cut}…"


def extract_release_summary(raw_body: str) -> str:
    normalized = str(raw_body or "").replace("\r\n", "\n").replace("\r", "\n")

    tag_match = SUMMARY_TAG_RE.search(normalized)
    if tag_match:
        tagged = _unwrap_outer_bold(_clean_blockquote_lines(tag_match.group(1)))
        if tagged:
            return tagged

    clean = strip_html_comments(normalized)
    lines = clean.splitlines()
    for idx, raw_line in enumerate(lines):
        stripped = raw_line.strip()
        if not stripped or stripped.startswith("#"):
            continue
        if stripped.startswith(">"):
            quote_lines = []
            j = idx
            while j < len(lines) and lines[j].strip().startswith(">"):
                q = lines[j].strip()[1:].strip()
                if q:
                    quote_lines.append(q)
                j += 1
            joined = _unwrap_outer_bold(" ".join(quote_lines))
            if joined:
                return _truncate_clean(joined)
        break

    para_lines = []
    for raw_line in lines:
        line = raw_line.strip()
        if not line:
            if para_lines:
                break
            continue
        if line.startswith(("#", "|", "---", "***", "___", "![", "[![", "<")):
            if para_lines:
                break
            continue
        line = re.sub(r"^[•*\-+]\s+", "", line.lstrip(">").strip())
        if line:
            para_lines.append(line)
    if para_lines:
        return _truncate_clean(" ".join(para_lines))
    return ""


def read_gradle_version(
    rel_path: str = "app/build.gradle.kts",
    default_ver: str = "0.01",
    default_code: int = 1,
) -> tuple[str, int]:
    path = ROOT / rel_path
    if not path.exists():
        return (default_ver, default_code)
    gradle = path.read_text(encoding="utf-8")
    vn = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)
    vc = re.search(r"versionCode\s*=\s*(\d+)", gradle)
    return (vn.group(1) if vn else default_ver, int(vc.group(1)) if vc else default_code)


SUPPORTED_SPLIT_ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64", "x86")


def extract_abi_from_apk_name(lower_name: str) -> str | None:
    if "webview" in lower_name:
        return None
    for abi in SUPPORTED_SPLIT_ABIS:
        if f"-{abi}.apk" in lower_name or f"_{abi}.apk" in lower_name:
            return abi
    return None


def pick_edition_apks(assets: list[dict]) -> tuple[dict | None, dict | None, dict[str, dict]]:
    """Pick universal GeckoView APK, WebView-only APK, and per-ABI GeckoView split APKs."""
    full_apk = None
    full_score = -1
    webview_apk = None
    webview_score = -1
    abi_apks: dict[str, dict] = {}
    for a in assets:
        name = str(a.get("name", "")).strip()
        url = str(a.get("browser_download_url", "")).strip()
        lower = name.lower()
        if not lower.endswith(".apk") or not url:
            continue
        if "chromeonsteroids" not in lower:
            continue
        if "fdroid" in lower or "f-droid" in lower:
            continue
        if "webview" in lower:
            score = 5 if lower.startswith("chromeonsteroids-v") and "github" in lower else 3
            if score > webview_score:
                webview_score = score
                webview_apk = a
        else:
            abi = extract_abi_from_apk_name(lower)
            if abi:
                abi_apks[abi] = a
            else:
                if lower.startswith("chromeonsteroids-v") and ("-github.apk" in lower or "_github.apk" in lower):
                    score = 5
                elif "chromeonsteroids" in lower and ("-github.apk" in lower or "_github.apk" in lower):
                    score = 4
                else:
                    score = 3
                if score > full_score:
                    full_score = score
                    full_apk = a
    return (full_apk, webview_apk, abi_apks)


def pick_best_apk(assets: list[dict]) -> dict | None:
    """Pick the best Chrome on Steroids APK asset (strictly ignore legacy/unrelated APKs)."""
    full_apk, webview_apk, abi_apks = pick_edition_apks(assets)
    return full_apk or next(iter(abi_apks.values()), None) or webview_apk


def _github_get_json(url: str) -> object | None:
    token = os.environ.get("GITHUB_TOKEN", "").strip()
    headers = {
        "Accept": "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "ChromeOnSteroids-Pages-Builder",
    }
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            if resp.status == 200:
                return json.loads(resp.read().decode("utf-8"))
    except Exception as exc:
        print(f"WARN: GitHub API fetch failed for {url} ({exc}).", file=sys.stderr)
    return None


def fetch_latest_release() -> dict | None:
    data = _github_get_json(f"https://api.github.com/repos/{REPO}/releases/latest")
    return data if isinstance(data, dict) else None


def _download_text(url: str) -> str | None:
    if not url.lower().startswith("https://"):
        return None
    req = urllib.request.Request(url, headers={"User-Agent": "ChromeOnSteroids-Pages-Builder"})
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            if resp.status == 200:
                raw = resp.read(256 * 1024)
                return raw.decode("utf-8", errors="replace")
    except Exception as exc:
        print(f"WARN: Failed to fetch {url} ({exc}).", file=sys.stderr)
    return None


def parse_sha256sums(text: str) -> dict[str, str]:
    mapping: dict[str, str] = {}
    for raw_line in (text or "").splitlines():
        line = raw_line.strip()
        if not line:
            continue
        parts = line.split()
        if len(parts) < 2:
            continue
        digest = parts[0].strip().lower()
        if not re.fullmatch(r"[0-9a-f]{64}", digest):
            continue
        file_part = parts[-1].lstrip("*").strip()
        basename = file_part.rsplit("/", 1)[-1].rsplit("\\", 1)[-1].lower()
        if basename:
            mapping[basename] = digest
    return mapping


def find_checksums_asset_url(release: dict | None) -> str:
    if not release:
        return ""
    for a in release.get("assets") or []:
        name = str(a.get("name", "")).strip().lower()
        url = str(a.get("browser_download_url", "")).strip()
        if name == "sha256sums.txt" and url.lower().startswith("https://"):
            return url
    return ""


def fetch_checksums_text(release: dict | None, tag_name: str) -> tuple[str, str]:
    asset_url = find_checksums_asset_url(release)
    if asset_url:
        txt = _download_text(asset_url)
        if txt:
            return (txt, asset_url)
    candidate = f"https://github.com/{REPO}/releases/download/{tag_name}/SHA256SUMS.txt"
    txt = _download_text(candidate)
    if txt:
        return (txt, candidate)
    local_sums = ROOT / "SHA256SUMS.txt"
    if local_sums.is_file():
        return (local_sums.read_text(encoding="utf-8", errors="replace"), "")
    return ("", "")


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    gradle_ver, gradle_code = read_gradle_version()
    release = fetch_latest_release()
    full_apk, webview_apk, abi_apks = pick_edition_apks(release.get("assets") or []) if release else (None, None, {})
    best_apk = full_apk or next(iter(abi_apks.values()), None) or webview_apk
    if release and not best_apk:
        print(
            f"WARN: Latest GitHub release {release.get('tag_name')} has no ChromeOnSteroids APK asset; "
            f"falling back to local Gradle v{gradle_ver}.",
            file=sys.stderr,
        )
        release = None

    if release and best_apk:
        tag_name = str(release.get("tag_name") or f"v{gradle_ver}").strip()
        ver_norm = tag_name.lstrip("vV")
        title = str(release.get("name") or f"Chrome on Steroids {tag_name}").strip()
        raw_body = str(release.get("body") or "").replace("\r\n", "\n").replace("\r", "\n")
        body = strip_html_comments(raw_body)
        html_url = str(release.get("html_url") or f"https://github.com/{REPO}/releases/latest")
        published_at = str(release.get("published_at") or "")
        apk_url = str((full_apk or best_apk).get("browser_download_url"))
        apk_name = str((full_apk or best_apk).get("name"))
        apk_size = int((full_apk or best_apk).get("size") or 0)
        if webview_apk:
            webview_apk_name = str(webview_apk.get("name"))
            webview_apk_url = str(webview_apk.get("browser_download_url"))
            webview_apk_size = int(webview_apk.get("size") or 0)
        else:
            webview_apk_name = f"ChromeOnSteroids-{tag_name}-github-webview.apk"
            webview_apk_url = f"https://github.com/{REPO}/releases/download/{tag_name}/{webview_apk_name}"
            webview_apk_size = 0
        source = "GitHub Releases"
    else:
        tag_name = f"v{gradle_ver}"
        ver_norm = gradle_ver
        title = f"Chrome on Steroids — {tag_name}"
        notes_path = ROOT / "app/releases" / f"RELEASE_NOTES_{tag_name}.md"
        if notes_path.exists():
            raw_body = notes_path.read_text(encoding="utf-8").replace("\r\n", "\n").replace("\r", "\n")
        else:
            raw_body = (
                f"# Chrome on Steroids {tag_name}\n\n"
                "Dual-engine Android browser with Mozilla GeckoView and Android WebView, Chrome-style tabs, "
                "privacy shield, Android 6.0+ support, and Steroids on Chrome AI routing."
            )
        body = strip_html_comments(raw_body)
        html_url = f"https://github.com/{REPO}/releases/tag/{tag_name}"
        published_at = ""
        apk_name = f"ChromeOnSteroids-{tag_name}-github.apk"
        apk_url = f"https://github.com/{REPO}/releases/download/{tag_name}/{apk_name}"
        apk_size = 0
        webview_apk_name = f"ChromeOnSteroids-{tag_name}-github-webview.apk"
        webview_apk_url = f"https://github.com/{REPO}/releases/download/{tag_name}/{webview_apk_name}"
        webview_apk_size = 0
        source = "GitHub Pages"

    sums_text, sums_source_url = fetch_checksums_text(release, tag_name)
    sums_map = parse_sha256sums(sums_text)
    update_dir = OUT_DIR / "update"
    update_dir.mkdir(parents=True, exist_ok=True)
    if sums_text:
        (OUT_DIR / "SHA256SUMS.txt").write_text(sums_text.rstrip() + "\n", encoding="utf-8")
        (update_dir / "SHA256SUMS.txt").write_text(sums_text.rstrip() + "\n", encoding="utf-8")
        print(f"OK: Mirrored SHA256SUMS.txt ({len(sums_map)} entries) to {OUT_DIR}")

    main_sha256 = sums_map.get(apk_name.lower(), "")
    webview_sha256 = sums_map.get(webview_apk_name.lower(), "")
    main_sums_url = (
        sums_source_url
        or f"https://github.com/{REPO}/releases/download/{tag_name}/SHA256SUMS.txt"
    )

    summary_md = extract_release_summary(raw_body) or f"Chrome on Steroids {tag_name} is available."
    summary_plain = to_plain_summary(summary_md) or f"Chrome on Steroids {tag_name} is available."
    feed_version_code = gradle_code
    if ver_norm != gradle_ver:
        m_vc = re.search(r"versionCode\s*=\s*(\d+)", raw_body)
        feed_version_code = int(m_vc.group(1)) if m_vc else 0
    abi_apks_payload: dict[str, dict] = {}
    if abi_apks:
        for abi, asset in sorted(abi_apks.items()):
            a_name = str(asset.get("name") or "").strip()
            a_url = str(asset.get("browser_download_url") or "").strip()
            if a_name and a_url:
                abi_apks_payload[abi] = {
                    "apk_name": a_name,
                    "apk_url": a_url,
                    "apk_size": int(asset.get("size") or 0),
                    "sha256": sums_map.get(a_name.lower(), ""),
                }
    else:
        for abi in ("arm64-v8a", "armeabi-v7a", "x86_64"):
            a_name = f"ChromeOnSteroids-{tag_name}-github-{abi}.apk"
            abi_apks_payload[abi] = {
                "apk_name": a_name,
                "apk_url": f"https://github.com/{REPO}/releases/download/{tag_name}/{a_name}",
                "apk_size": 0,
                "sha256": sums_map.get(a_name.lower(), ""),
            }

    payload = {
        "tag_name": tag_name,
        "version": ver_norm,
        "version_code": feed_version_code,
        "name": title,
        "summary": summary_md,
        "first_sentence": summary_plain,
        "body": body,
        "published_at": published_at,
        "html_url": html_url,
        "apk_url": apk_url,
        "apk_name": apk_name,
        "apk_size": apk_size,
        "sha256": main_sha256,
        "abi_apks": abi_apks_payload,
        "webview_apk_url": webview_apk_url,
        "webview_apk_name": webview_apk_name,
        "webview_apk_size": webview_apk_size,
        "webview_sha256": webview_sha256,
        "sha256sums_url": main_sums_url,
        "source": source,
    }

    (OUT_DIR / "update.json").write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    legacy_text = f"{tag_name}- {summary_plain}\n\n{body}\n"
    (OUT_DIR / "description.txt").write_text(legacy_text, encoding="utf-8")
    (OUT_DIR / "description.html").write_text(legacy_text, encoding="utf-8")
    print(f"OK: Generated update.json, description.txt, description.html for {tag_name} ({apk_name}, {webview_apk_name}) in {OUT_DIR}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
