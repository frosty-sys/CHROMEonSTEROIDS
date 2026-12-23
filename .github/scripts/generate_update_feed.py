#!/usr/bin/env python3
"""Generate static GitHub Pages update feeds:
  - update.json, description.txt, description.html (RNA. TV APK only — NEVER plugin)
  - update/plugin.json, update/plugin.txt (latest available RNA Plugin APK from GitHub Releases)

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

    # 1. Preferred: explicit <!-- SUMMARY_START --> ... <!-- SUMMARY_END --> block
    tag_match = SUMMARY_TAG_RE.search(normalized)
    if tag_match:
        tagged = _unwrap_outer_bold(_clean_blockquote_lines(tag_match.group(1)))
        if tagged:
            return tagged

    # 2. Fallback for older untagged releases: first contiguous blockquote block after title
    clean = strip_html_comments(normalized)
    lines = clean.splitlines()
    for idx, raw_line in enumerate(lines):
        stripped = raw_line.strip()
        if not stripped:
            continue
        if stripped.startswith("#"):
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

    # 3. Last-resort fallback: first prose paragraph (never splits on "RNA." or decimals)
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


def extract_first_sentence(body: str) -> str:
    return to_plain_summary(extract_release_summary(body))


def read_gradle_version(rel_path: str = "app/build.gradle.kts", default_ver: str = "4.1.3", default_code: int = 413) -> tuple[str, int]:
    path = ROOT / rel_path
    if not path.exists():
        return (default_ver, default_code)
    gradle = path.read_text(encoding="utf-8")
    vn = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)
    vc = re.search(r"versionCode\s*=\s*(\d+)", gradle)
    return (vn.group(1) if vn else default_ver, int(vc.group(1)) if vc else default_code)


def read_plugin_gradle_version() -> tuple[str, int]:
    return read_gradle_version("plugin/build.gradle.kts", default_ver="0.01", default_code=1)


def is_plugin_asset(name: str, url: str = "") -> bool:
    return "plugin" in name.lower() or "plugin" in url.lower()


def pick_best_apk(assets: list[dict]) -> dict | None:
    """Pick the best main RNA. TV APK asset. Strictly EXCLUDES any RNA Plugin APK."""
    best = None
    best_score = -1
    for a in assets:
        name = str(a.get("name", "")).strip()
        url = str(a.get("browser_download_url", "")).strip()
        lower = name.lower()
        if not lower.endswith(".apk") or not url:
            continue
        # CRITICAL: Never pick RNA Plugin APK as the main RNA. TV update!
        if is_plugin_asset(name, url):
            continue
        if lower.startswith("rna-v") and ("-github.apk" in lower or "_github.apk" in lower):
            score = 4
        elif "-github.apk" in lower or "_github.apk" in lower:
            score = 3
        elif "fdroid" not in lower and "f-droid" not in lower:
            score = 2
        else:
            score = 0
        if score > best_score:
            best_score = score
            best = a
    return best


def pick_best_plugin_apk(assets: list[dict]) -> dict | None:
    """Pick the best RNA Plugin APK asset. Strictly REQUIRES 'plugin' in filename/url."""
    best = None
    best_score = -1
    for a in assets:
        name = str(a.get("name", "")).strip()
        url = str(a.get("browser_download_url", "")).strip()
        lower = name.lower()
        if not lower.endswith(".apk") or not url:
            continue
        if not is_plugin_asset(name, url):
            continue
        if "rna-plugin" in lower and ("-github.apk" in lower or "_github.apk" in lower):
            score = 4
        elif "rna-plugin" in lower:
            score = 3
        elif "fdroid" not in lower and "f-droid" not in lower:
            score = 2
        else:
            score = 1
        if score > best_score:
            best_score = score
            best = a
    return best


def extract_plugin_version_from_name(name: str, fallback: str) -> str:
    m = re.search(r"[vV]?(\d+(?:\.\d+)+)", name)
    if m:
        return m.group(1).strip()
    return fallback.strip().lstrip("vV")


def _github_get_json(url: str) -> object | None:
    token = os.environ.get("GITHUB_TOKEN", "").strip()
    headers = {
        "Accept": "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "RNA-TV-Pages-Builder",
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


def fetch_recent_releases(limit: int = 30) -> list[dict]:
    data = _github_get_json(f"https://api.github.com/repos/{REPO}/releases?per_page={limit}")
    if isinstance(data, list):
        return [r for r in data if isinstance(r, dict) and not r.get("draft")]
    return []


def _download_text(url: str) -> str | None:
    if not url.lower().startswith("https://"):
        return None
    req = urllib.request.Request(url, headers={"User-Agent": "RNA-TV-Pages-Builder"})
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
    """Return (text, source_url) for SHA256SUMS.txt if available."""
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


def find_latest_plugin_release(latest_release: dict | None) -> tuple[dict, dict] | None:
    """Return (release, plugin_asset) for the newest non-draft release containing a plugin APK."""
    if latest_release and not latest_release.get("draft"):
        asset = pick_best_plugin_apk(latest_release.get("assets") or [])
        if asset:
            return (latest_release, asset)

    for rel in fetch_recent_releases(limit=30):
        asset = pick_best_plugin_apk(rel.get("assets") or [])
        if asset:
            return (rel, asset)
    return None


def generate_plugin_feed(
    out_dir: Path,
    latest_release: dict | None,
    main_tag_name: str,
    main_sums_map: dict[str, str],
) -> dict:
    plugin_ver_default, plugin_code_default = read_plugin_gradle_version()
    update_dir = out_dir / "update"
    update_dir.mkdir(parents=True, exist_ok=True)

    found = find_latest_plugin_release(latest_release)
    plugin_rel: dict | None = None
    if found:
        rel, asset = found
        plugin_rel = rel
        rel_tag = str(rel.get("tag_name") or main_tag_name).strip()
        apk_name = str(asset.get("name") or f"RNA-Plugin-v{plugin_ver_default}-github.apk").strip()
        apk_url = str(asset.get("browser_download_url") or "").strip()
        apk_size = int(asset.get("size") or 0)
        plugin_ver = extract_plugin_version_from_name(apk_name, plugin_ver_default)
        html_url = str(rel.get("html_url") or f"https://github.com/{REPO}/releases/tag/{rel_tag}")
        published_at = str(rel.get("published_at") or "")
        source = "GitHub Releases"
    else:
        rel_tag = main_tag_name
        plugin_ver = plugin_ver_default
        apk_name = f"RNA-Plugin-v{plugin_ver}-github.apk"
        apk_url = f"https://github.com/{REPO}/releases/download/{rel_tag}/{apk_name}"
        apk_size = 0
        html_url = f"https://github.com/{REPO}/releases/tag/{rel_tag}"
        published_at = ""
        source = "GitHub Pages"

    plugin_sha256 = main_sums_map.get(apk_name.lower(), "")
    plugin_sums_url = f"https://github.com/{REPO}/releases/download/{rel_tag}/SHA256SUMS.txt"
    if not plugin_sha256 and plugin_rel is not None and rel_tag != main_tag_name:
        rel_sums_txt, rel_sums_url = fetch_checksums_text(plugin_rel, rel_tag)
        if rel_sums_url:
            plugin_sums_url = rel_sums_url
        if rel_sums_txt:
            plugin_sha256 = parse_sha256sums(rel_sums_txt).get(apk_name.lower(), "")
    if not plugin_sha256 and (update_dir / "SHA256SUMS.txt").is_file():
        plugin_sums_url = "https://frosty-sys.github.io/rnatv/update/SHA256SUMS.txt"

    plugin_payload = {
        "name": "RNA Plugin",
        "package_name": "com.frostysys.rnaplugin",
        "version": plugin_ver,
        "version_code": plugin_code_default,
        "tag_name": f"v{plugin_ver}",
        "release_tag": rel_tag,
        "apk_name": apk_name,
        "apk_url": apk_url,
        "apk_size": apk_size,
        "sha256": plugin_sha256,
        "sha256sums_url": plugin_sums_url,
        "html_url": html_url,
        "published_at": published_at,
        "source": source,
    }

    (update_dir / "plugin.json").write_text(
        json.dumps(plugin_payload, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    (update_dir / "plugin.txt").write_text(f"{plugin_ver}\n", encoding="utf-8")
    print(f"OK: Generated update/plugin.json and update/plugin.txt for RNA Plugin v{plugin_ver} ({apk_name})")
    return plugin_payload


def generate_apps_index(out_dir: Path, plugin_payload: dict) -> dict:
    """Scan folders listed in website/apps/apps.txt and write _site/apps/apps.json."""
    src_apps_dir = ROOT / "website/apps"
    out_apps_dir = out_dir / "apps"
    out_apps_dir.mkdir(parents=True, exist_ok=True)

    apps_txt_path = src_apps_dir / "apps.txt"
    raw_list = apps_txt_path.read_text(encoding="utf-8") if apps_txt_path.exists() else "plugin"
    folder_ids = []
    seen = set()
    for part in re.split(r"[,\n]+", raw_list):
        fid = part.strip().strip("/")
        if not fid or ".." in fid or "/" in fid or "\\" in fid:
            continue
        if fid.lower() in seen:
            continue
        seen.add(fid.lower())
        folder_ids.append(fid)

    entries = []
    for fid in folder_ids:
        fdir = src_apps_dir / fid
        name_file = fdir / "name.txt"
        desc_file = fdir / "description.txt"
        name = name_file.read_text(encoding="utf-8").strip() if name_file.exists() else fid.replace("-", " ").replace("_", " ").title()
        desc = desc_file.read_text(encoding="utf-8").strip() if desc_file.exists() else ""

        apk_files = sorted([p.name for p in fdir.iterdir() if p.is_file() and p.suffix.lower() == ".apk"]) if fdir.exists() else []
        logo_file = ""
        if fdir.exists():
            for cand in ("logo.png", "icon.png", "logo.webp", "icon.webp", "logo.jpg", "icon.jpg"):
                if (fdir / cand).is_file():
                    logo_file = cand
                    break

        apk_name = apk_files[0] if apk_files else ""
        apk_url = ""
        apk_sha256 = ""
        apk_sums_url = ""
        if apk_name:
            apk_url = f"https://frosty-sys.github.io/rnatv/apps/{fid}/{apk_name}"
            if fid.lower() == "plugin":
                apk_sha256 = str(plugin_payload.get("sha256") or "")
                apk_sums_url = str(plugin_payload.get("sha256sums_url") or "")
        elif fid.lower() == "plugin":
            apk_name = str(plugin_payload.get("apk_name") or "")
            apk_url = str(plugin_payload.get("apk_url") or "")
            apk_sha256 = str(plugin_payload.get("sha256") or "")
            apk_sums_url = str(plugin_payload.get("sha256sums_url") or "")

        entries.append({
            "id": fid,
            "name": name,
            "description": desc,
            "apk_name": apk_name,
            "apk_url": apk_url,
            "sha256": apk_sha256,
            "sha256sums_url": apk_sums_url,
            "logo": logo_file,
        })

    payload = {"apps": entries}
    (out_apps_dir / "apps.json").write_text(
        json.dumps(payload, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    print(f"OK: Generated apps/apps.json for {len(entries)} app folder(s): {', '.join(folder_ids) or 'none'}")
    return payload


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    gradle_ver, gradle_code = read_gradle_version()
    release = fetch_latest_release()

    if release:
        tag_name = str(release.get("tag_name") or f"v{gradle_ver}").strip()
        ver_norm = tag_name.lstrip("vV")
        title = str(release.get("name") or f"RNA. TV {tag_name}").strip()
        raw_body = str(release.get("body") or "").replace("\r\n", "\n").replace("\r", "\n")
        body = strip_html_comments(raw_body)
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
            raw_body = notes_path.read_text(encoding="utf-8").replace("\r\n", "\n").replace("\r", "\n")
        else:
            raw_body = f"# RNA. TV {tag_name}\n\nLatest release available on GitHub Releases."
        body = strip_html_comments(raw_body)
        html_url = f"https://github.com/{REPO}/releases/tag/{tag_name}"
        published_at = ""
        apk_url = f"https://github.com/{REPO}/releases/download/{tag_name}/RNA-{tag_name}-github.apk"
        apk_name = f"RNA-{tag_name}-github.apk"
        apk_size = 0
        source = "GitHub Pages"

    # Extra safety invariant: update.json must NEVER point to a plugin APK.
    if is_plugin_asset(apk_name, apk_url):
        apk_name = f"RNA-{tag_name}-github.apk"
        apk_url = f"https://github.com/{REPO}/releases/download/{tag_name}/{apk_name}"
        apk_size = 0

    sums_text, sums_source_url = fetch_checksums_text(release, tag_name)
    sums_map = parse_sha256sums(sums_text)
    update_dir = OUT_DIR / "update"
    update_dir.mkdir(parents=True, exist_ok=True)
    if sums_text:
        (OUT_DIR / "SHA256SUMS.txt").write_text(sums_text.rstrip() + "\n", encoding="utf-8")
        (update_dir / "SHA256SUMS.txt").write_text(sums_text.rstrip() + "\n", encoding="utf-8")
        print(f"OK: Mirrored SHA256SUMS.txt ({len(sums_map)} entries) to {OUT_DIR}")

    main_sha256 = sums_map.get(apk_name.lower(), "")
    main_sums_url = (
        sums_source_url
        or f"https://github.com/{REPO}/releases/download/{tag_name}/SHA256SUMS.txt"
    )

    summary_md = extract_release_summary(raw_body) or f"RNA. TV {tag_name} is available."
    summary_plain = to_plain_summary(summary_md) or f"RNA. TV {tag_name} is available."
    payload = {
        "tag_name": tag_name,
        "version": ver_norm,
        "version_code": gradle_code,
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
        "sha256sums_url": main_sums_url,
        "source": source,
    }

    (OUT_DIR / "update.json").write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    legacy_text = f"{tag_name}- {summary_plain}\n\n{body}\n"
    (OUT_DIR / "description.txt").write_text(legacy_text, encoding="utf-8")
    (OUT_DIR / "description.html").write_text(legacy_text, encoding="utf-8")
    print(f"OK: Generated update.json, description.txt, description.html for {tag_name} ({apk_name}) in {OUT_DIR}")

    plugin_payload = generate_plugin_feed(OUT_DIR, release, tag_name, sums_map)
    generate_apps_index(OUT_DIR, plugin_payload)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
