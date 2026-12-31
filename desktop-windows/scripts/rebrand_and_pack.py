#!/usr/bin/env python3
"""Deep rebranding & repackaging script for Chrome on Steroids (Windows Desktop).

Takes an unpacked official LibreWolf Windows x86_64 Portable directory and produces a
fully rebranded Chrome on Steroids browser directory ready for Inno Setup and Portable ZIP:
  1. Converts real repo Chrome on Steroids logo -> multi-resolution .ico + branding PNGs/SVGs
  2. Patches omni.ja & browser/omni.ja strictly repacked with zipfile.ZIP_STORED (uncompressed)
  3. Replaces all user-facing "LibreWolf" strings & links in localization/branding files
  4. Replaces branding icons/logos inside chrome/browser/content/branding/ & chrome/icons/
  5. Patches application.ini & platform.ini (Name, RemotingName, Vendor, Profile)
  6. Renames librewolf.exe -> ChromeOnSteroids.exe & patches Windows PE metadata via rcedit
  7. Builds a root ChromeOnSteroids.exe launcher targeting ChromeOnSteroids-Profile
  8. Injects librewolf.overrides.cfg, distribution/policies.json, bundled .xpi, userChrome.css,
     userContent.css, and seeded profile user.js
  9. Audits output to verify zero hardcoded API keys & strict ZIP_STORED integrity
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DESKTOP_DIR = ROOT / "desktop-windows"
CONFIG_DIR = DESKTOP_DIR / "config"
CHROME_CSS_DIR = DESKTOP_DIR / "chrome"
SCRIPTS_DIR = DESKTOP_DIR / "scripts"
FONT_SRC = ROOT / "app/src/main/res/font/plus_jakarta_sans.ttf"

EXT_ID = "chrome-on-steroids-agent@frostysys"
EXT_FILENAME = f"{EXT_ID}.xpi"
REPO_URL = "https://github.com/frosty-sys/CHROMEonSTEROIDS"
RELEASES_URL = f"{REPO_URL}/releases"

# Strict localization/text file extensions inside omni.ja safe to patch for user-facing strings
BRAND_TEXT_EXTS = {".ftl", ".dtd", ".properties", ".xhtml", ".html"}
BRAND_PATH_HINTS = (
    "brand",
    "aboutdialog",
    "appmenu",
    "newtab",
    "privatebrowsing",
    "preferences",
    "browser.ftl",
    "titlebar",
    "safebrowsing",
    "profiles",
    "onboarding",
    "firefoxview",
    "asrouter",
    "lwsettings",
    "librewolf",
)

# Forbidden secret patterns (abort pack if ever found in our configs/extension)
SECRET_PATTERNS = [
    re.compile(r"gsk_[A-Za-z0-9]{20,}"),
    re.compile(r"sk-[A-Za-z0-9_-]{24,}"),
    re.compile(r"AIza[0-9A-Za-z_-]{32,}"),
]


def read_app_version() -> str:
    gradle = ROOT / "app/build.gradle.kts"
    if gradle.is_file():
        m = re.search(r'versionName\s*=\s*"([^"]+)"', gradle.read_text(encoding="utf-8"))
        if m:
            return m.group(1).strip()
    return "0.20"


def find_browser_dir(unpacked_root: Path) -> Path:
    """Locate the directory containing librewolf.exe + omni.ja inside LibreWolf Portable."""
    if (unpacked_root / "omni.ja").is_file() and (
        (unpacked_root / "librewolf.exe").is_file() or (unpacked_root / "ChromeOnSteroids.exe").is_file()
    ):
        return unpacked_root
    for candidate in unpacked_root.rglob("omni.ja"):
        parent = candidate.parent
        if parent.name.lower() == "browser":
            continue
        if (parent / "librewolf.exe").is_file() or (parent / "ChromeOnSteroids.exe").is_file():
            return parent
    raise FileNotFoundError(f"Could not locate browser directory with omni.ja inside {unpacked_root}")


def patch_brand_text(text: str, rel_path: str) -> str:
    """Replace user-facing LibreWolf branding strings while preserving internal config filenames."""
    # Protect exact config filenames & internal pref keys so Gecko still reads librewolf.overrides.cfg
    protected = {
        "librewolf.overrides.cfg": "__COS_KEEP_OVCFG__",
        "librewolf.cfg": "__COS_KEEP_CFG__",
        "librewolf-portable": "__COS_KEEP_PORT__",
        "librewolf.exe": "__COS_KEEP_EXE__",
        "io.gitlab.librewolf": "__COS_KEEP_ID__",
    }
    for k, tok in protected.items():
        text = text.replace(k, tok)

    # Replace support & project URLs first
    url_replacements = [
        (r"https?://(?:www\.)?librewolf\.net[^\s\"'<>)]*", REPO_URL),
        (r"https?://gitlab\.com/librewolf-community[^\s\"'<>)]*", REPO_URL),
        (r"https?://codeberg\.org/librewolf[^\s\"'<>)]*", REPO_URL),
        (r"https?://docs\.librewolf\.net[^\s\"'<>)]*", RELEASES_URL),
    ]
    for pat, repl in url_replacements:
        text = re.sub(pat, repl, text, flags=re.IGNORECASE)

    # Only replace display text safely (avoid touching FTL message IDs on the left of '=')
    low = rel_path.lower()
    if low.endswith(".ftl"):
        out_lines = []
        for line in text.splitlines(keepends=True):
            if "=" in line and not line.lstrip().startswith("#"):
                left, right = line.split("=", 1)
                # Keep message identifier untouched; replace brand text on value side
                right = right.replace("LibreWolf Community", "frosty-sys")
                right = right.replace("LibreWolf", "Chrome on Steroids")
                right = right.replace("Librewolf", "Chrome on Steroids")
                line = f"{left}={right}"
            out_lines.append(line)
        text = "".join(out_lines)
    elif low.endswith(".properties"):
        out_lines = []
        for line in text.splitlines(keepends=True):
            if "=" in line and not line.lstrip().startswith("#"):
                left, right = line.split("=", 1)
                right = right.replace("LibreWolf Community", "frosty-sys")
                right = right.replace("LibreWolf", "Chrome on Steroids")
                right = right.replace("Librewolf", "Chrome on Steroids")
                line = f"{left}={right}"
            out_lines.append(line)
        text = "".join(out_lines)
    elif low.endswith(".dtd"):
        # Replace inside entity quoted values only
        def _repl_dtd(m: re.Match) -> str:
            val = m.group(2)
            val = val.replace("LibreWolf Community", "frosty-sys")
            val = val.replace("LibreWolf", "Chrome on Steroids")
            val = val.replace("Librewolf", "Chrome on Steroids")
            return f"{m.group(1)}{val}{m.group(3)}"

        text = re.sub(r'(<!ENTITY\s+[^\s]+\s+")([^"]*)(")', _repl_dtd, text)
    elif low.endswith((".html", ".xhtml")):
        text = text.replace("LibreWolf Community", "frosty-sys")
        text = text.replace("LibreWolf", "Chrome on Steroids")
        text = text.replace("Librewolf", "Chrome on Steroids")

    for k, tok in protected.items():
        text = text.replace(tok, k)
    return text


def pick_replacement_asset(rel_name: str, assets_dir: Path) -> Path | None:
    """Map an internal branding icon/logo file to the closest sized Chrome on Steroids asset."""
    low = rel_name.lower()
    if low.endswith(".ico"):
        return assets_dir / "ChromeOnSteroids.ico"
    if low.endswith(".svg"):
        return assets_dir / "chrome-steroids-logo.svg"
    if low.endswith(".png"):
        m = re.search(r"(\d{2,4})", Path(low).stem)
        target_sz = int(m.group(1)) if m else 128
        available = [16, 22, 24, 32, 48, 64, 128, 192, 256, 512]
        best = min(available, key=lambda s: abs(s - target_sz))
        return assets_dir / f"logo-{best}.png"
    return None


def patch_omni_ja(ja_path: Path, assets_dir: Path) -> tuple[int, int]:
    """Unpack, patch branding localization & icons, and repack omni.ja strictly with ZIP_STORED."""
    if not ja_path.is_file():
        print(f"SKIP: {ja_path} not present")
        return 0, 0

    text_patched = 0
    assets_replaced = 0
    tmp_ja = ja_path.with_suffix(".ja.tmp")

    with zipfile.ZipFile(ja_path, "r") as zin, zipfile.ZipFile(tmp_ja, "w", compression=zipfile.ZIP_STORED) as zout:
        for info in zin.infolist():
            data = zin.read(info.filename)
            name_low = info.filename.lower()
            ext = Path(name_low).suffix

            # Overwrite internal branding icons/logos
            if (
                "chrome/browser/content/branding/" in name_low
                or "chrome/icons/default/" in name_low
                or "branding/about-logo" in name_low
                or "branding/icon" in name_low
                or "branding/firefox-wordmark" in name_low
            ) and ext in {".png", ".svg", ".ico"}:
                repl = pick_replacement_asset(info.filename, assets_dir)
                if repl and repl.is_file():
                    data = repl.read_bytes()
                    assets_replaced += 1
            elif ext in BRAND_TEXT_EXTS and any(h in name_low for h in BRAND_PATH_HINTS):
                try:
                    decoded = data.decode("utf-8")
                    patched = patch_brand_text(decoded, info.filename)
                    if patched != decoded:
                        data = patched.encode("utf-8")
                        text_patched += 1
                except UnicodeDecodeError:
                    pass

            # STRICTLY ZIP_STORED so Gecko reads the jar archive without corruption
            new_info = zipfile.ZipInfo(filename=info.filename, date_time=info.date_time)
            new_info.compress_type = zipfile.ZIP_STORED
            new_info.external_attr = info.external_attr
            zout.writestr(new_info, data, compress_type=zipfile.ZIP_STORED)

    tmp_ja.replace(ja_path)

    # Double-check every entry is truly ZIP_STORED
    with zipfile.ZipFile(ja_path, "r") as zchk:
        compressed = [i.filename for i in zchk.infolist() if i.compress_type != zipfile.ZIP_STORED]
        if compressed:
            raise RuntimeError(f"omni.ja integrity failure — compressed entries found: {compressed[:5]}")

    print(f"Patched {ja_path.name}: {text_patched} text files, {assets_replaced} icons (ZIP_STORED verified)")
    return text_patched, assets_replaced


def patch_ini_file(ini_path: Path, version: str, is_application_ini: bool) -> None:
    if not ini_path.is_file():
        return
    text = ini_path.read_text(encoding="utf-8", errors="replace")
    replacements = {
        "Vendor": "frosty-sys",
        "Name": "Chrome on Steroids",
        "RemotingName": "chromeonsteroids",
        "Profile": "ChromeOnSteroids",
        "CodeName": "Chrome on Steroids",
        "URL": REPO_URL,
    }
    if is_application_ini:
        replacements["Version"] = version

    out_lines = []
    for line in text.splitlines(keepends=True):
        m = re.match(r"^([A-Za-z0-9_]+)\s*=", line)
        if m and m.group(1) in replacements:
            key = m.group(1)
            # Only overwrite Vendor/Name/RemotingName/Profile/Version in [App]
            ending = "\n" if line.endswith("\n") else ""
            out_lines.append(f"{key}={replacements[key]}{ending}")
        else:
            out_lines.append(line)
    ini_path.write_text("".join(out_lines), encoding="utf-8")
    print(f"Patched {ini_path.name}")


def overrides_to_user_js(overrides_text: str) -> str:
    """Mirror defaultPref(...) entries into profile user_pref(...) so both portable & installed modes work."""
    out = [
        "// Chrome on Steroids — Seeded Profile Defaults (generated from librewolf.overrides.cfg)",
    ]
    for line in overrides_text.splitlines():
        s = line.strip()
        if s.startswith("defaultPref("):
            out.append(s.replace("defaultPref(", "user_pref(", 1))
        elif s.startswith("//"):
            out.append(s)
    return "\n".join(out) + "\n"


def run_rcedit(rcedit_exe: Path | None, target_exe: Path, ico_path: Path, version: str) -> None:
    if not rcedit_exe or not rcedit_exe.is_file():
        print(f"INFO: rcedit not supplied; skipping PE metadata patch for {target_exe.name}")
        return
    win_ver = version if re.match(r"^\d+\.\d+\.\d+$", version) else f"{version}.0"
    cmd = [
        str(rcedit_exe),
        str(target_exe),
        "--set-icon", str(ico_path),
        "--set-version-string", "FileDescription", "Chrome on Steroids",
        "--set-version-string", "ProductName", "Chrome on Steroids",
        "--set-version-string", "CompanyName", "frosty-sys",
        "--set-version-string", "OriginalFilename", "ChromeOnSteroids.exe",
        "--set-version-string", "InternalName", "ChromeOnSteroids",
        "--set-version-string", "LegalCopyright", "Copyright (c) frosty-sys (GPL-3.0)",
        "--set-file-version", win_ver,
        "--set-product-version", win_ver,
    ]
    subprocess.run(cmd, check=True)
    print(f"Patched PE metadata & icon on {target_exe.name} via rcedit")


def build_root_launcher(out_dir: Path, browser_rel_exe: str, ico_path: Path, version: str, rcedit_exe: Path | None) -> Path:
    """Compile a native tiny Windows launcher exe (via .NET csc.exe) so ChromeOnSteroids.exe at root
    opens directly with ChromeOnSteroids-Profile and zero console flash."""
    win_ver_3 = version if re.match(r"^\d+\.\d+\.\d+$", version) else f"{version}.0"
    assembly_ver = f"{win_ver_3}.0"
    win_rel_exe = browser_rel_exe.replace("/", "\\")
    cs_source = f"""
using System;
using System.Diagnostics;
using System.IO;
using System.Reflection;

[assembly: AssemblyTitle("Chrome on Steroids")]
[assembly: AssemblyDescription("Chrome on Steroids")]
[assembly: AssemblyCompany("frosty-sys")]
[assembly: AssemblyProduct("Chrome on Steroids")]
[assembly: AssemblyCopyright("Copyright (c) frosty-sys (GPL-3.0)")]
[assembly: AssemblyVersion("{assembly_ver}")]

class Program {{
    static void CopyDirIfMissing(string src, string dst) {{
        if (!Directory.Exists(src)) return;
        Directory.CreateDirectory(dst);
        foreach (string file in Directory.GetFiles(src)) {{
            string destFile = Path.Combine(dst, Path.GetFileName(file));
            if (!File.Exists(destFile)) File.Copy(file, destFile, false);
        }}
        foreach (string dir in Directory.GetDirectories(src)) {{
            CopyDirIfMissing(dir, Path.Combine(dst, Path.GetFileName(dir)));
        }}
    }}

    static void SyncPoliciesFile(string root) {{
        try {{
            string distDir = Path.Combine(root, "app", "distribution");
            string tplPath = Path.Combine(distDir, "policies.template.json");
            string outPath = Path.Combine(distDir, "policies.json");
            string xpiPath = Path.Combine(distDir, "extensions", "{EXT_FILENAME}");
            if (!File.Exists(tplPath) || !File.Exists(xpiPath)) return;

            string xpiUri = new Uri(xpiPath).AbsoluteUri;
            string desired = File.ReadAllText(tplPath).Replace("__COS_AGENT_XPI_URL__", xpiUri);
            if (!File.Exists(outPath) || File.ReadAllText(outPath) != desired) {{
                File.WriteAllText(outPath, desired, new System.Text.UTF8Encoding(false));
            }}
        }} catch {{
            // Ignore write errors on read-only install dirs (Setup already writes exact path)
        }}
    }}

    [STAThread]
    static int Main(string[] args) {{
        string root = AppDomain.CurrentDomain.BaseDirectory;
        string profileDir = Path.Combine(root, "ChromeOnSteroids-Profile");
        string defaultsDir = Path.Combine(root, "profile-defaults");
        CopyDirIfMissing(defaultsDir, profileDir);
        SyncPoliciesFile(root);

        string exePath = Path.Combine(root, @"{win_rel_exe}");
        if (!File.Exists(exePath)) {{
            System.Windows.Forms.MessageBox.Show("Browser binary not found: " + exePath, "Chrome on Steroids");
            return 1;
        }}

        string extra = "";
        foreach (string a in args) {{
            extra += " \\"" + a.Replace("\\"", "\\\\\\"") + "\\"";
        }}

        var psi = new ProcessStartInfo {{
            FileName = exePath,
            Arguments = "-no-remote -profile \\"" + profileDir + "\\"" + extra,
            WorkingDirectory = Path.GetDirectoryName(exePath),
            UseShellExecute = false
        }};
        Process.Start(psi);
        return 0;
    }}
}}
"""
    root_exe = out_dir / "ChromeOnSteroids.exe"
    csc_candidates = [
        shutil.which("csc.exe"),
        r"C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe",
        r"C:\Windows\Microsoft.NET\Framework\v4.0.30319\csc.exe",
    ]
    csc = next((Path(c) for c in csc_candidates if c and Path(c).is_file()), None)
    if csc:
        with tempfile.TemporaryDirectory() as td:
            cs_file = Path(td) / "Launcher.cs"
            cs_file.write_text(cs_source, encoding="utf-8")
            subprocess.run(
                [
                    str(csc),
                    "/nologo",
                    "/target:winexe",
                    f"/win32icon:{ico_path}",
                    f"/out:{root_exe}",
                    "/reference:System.Windows.Forms.dll",
                    str(cs_file),
                ],
                check=True,
            )
        run_rcedit(rcedit_exe, root_exe, ico_path, version)
        print(f"Compiled native launcher: {root_exe}")
        return root_exe

    # Non-Windows dry-run fallback
    bat_path = out_dir / "ChromeOnSteroids.cmd"
    bat_path.write_text(
        f'@echo off\r\nsetlocal\r\nstart "" "%~dp0{win_rel_exe}" -no-remote -profile "%~dp0ChromeOnSteroids-Profile" %*\r\n',
        encoding="utf-8",
    )
    print(f"INFO: csc.exe unavailable (non-Windows host); wrote {bat_path.name} dry-run launcher")
    return bat_path


def scan_for_secrets(paths: list[Path]) -> None:
    for p in paths:
        if not p.is_file():
            continue
        text = p.read_text(encoding="utf-8", errors="ignore")
        for pat in SECRET_PATTERNS:
            if pat.search(text):
                raise RuntimeError(f"SECURITY VIOLATION: Possible hardcoded API key found in {p}")


def main() -> int:
    parser = argparse.ArgumentParser(description="Rebrand LibreWolf Portable into Chrome on Steroids.")
    parser.add_argument("--input-dir", required=True, help="Unpacked LibreWolf Portable directory")
    parser.add_argument("--output-dir", required=True, help="Final rebranded output directory")
    parser.add_argument("--xpi", required=True, help="Path to built chrome-on-steroids-agent@frostysys.xpi")
    parser.add_argument("--rcedit", default="", help="Optional path to rcedit-x64.exe")
    parser.add_argument("--version", default="", help="App version override (defaults to app/build.gradle.kts)")
    parser.add_argument("--skip-omni", action="store_true", help="Skip omni.ja patching (debug only)")
    args = parser.parse_args()

    version = (args.version or read_app_version()).lstrip("vV")
    input_dir = Path(args.input_dir).resolve()
    out_dir = Path(args.output_dir).resolve()
    xpi_path = Path(args.xpi).resolve()
    rcedit_exe = Path(args.rcedit).resolve() if args.rcedit else None

    if not xpi_path.is_file():
        raise FileNotFoundError(f"Agent WebExtension XPI not found: {xpi_path}")

    # Security scan on our configs & CSS before packaging
    scan_for_secrets([
        CONFIG_DIR / "librewolf.overrides.cfg",
        CONFIG_DIR / "policies.json",
        CHROME_CSS_DIR / "userChrome.css",
        CHROME_CSS_DIR / "userContent.css",
    ])

    # 1. Build multi-resolution .ico and PNG assets from the real repo logo
    assets_dir = out_dir.parent / "branding-assets"
    if assets_dir.exists():
        shutil.rmtree(assets_dir)
    subprocess.run([sys.executable, str(SCRIPTS_DIR / "build_ico.py"), str(assets_dir)], check=True)
    ico_path = assets_dir / "ChromeOnSteroids.ico"

    # 2. Copy unpacked browser cleanly into output_dir
    if out_dir.exists():
        shutil.rmtree(out_dir)
    browser_src = find_browser_dir(input_dir)
    browser_out = out_dir / "app"
    browser_out.mkdir(parents=True, exist_ok=True)
    shutil.copytree(browser_src, browser_out, dirs_exist_ok=True)
    print(f"Copied browser engine from {browser_src} -> {browser_out}")

    # Remove any leftover LibreWolf wrapper/updater executables from browser folder
    for stale in ("LibreWolf-Portable.exe", "LibreWolf-WinUpdater.exe", "librewolf-portable.ini"):
        sp = browser_out / stale
        if sp.exists():
            sp.unlink()

    # 3. Deep patch omni.ja & browser/omni.ja strictly with ZIP_STORED
    if not args.skip_omni:
        patch_omni_ja(browser_out / "omni.ja", assets_dir)
        patch_omni_ja(browser_out / "browser/omni.ja", assets_dir)

    # 4. Replace loose default window icons inside browser/chrome/icons/default/
    default_icons_dir = browser_out / "browser/chrome/icons/default"
    default_icons_dir.mkdir(parents=True, exist_ok=True)
    for icon_name in ("default.ico", "default16.png", "default32.png", "default48.png", "default64.png", "default128.png"):
        if icon_name.endswith(".ico"):
            shutil.copy2(ico_path, default_icons_dir / icon_name)
        else:
            sz = re.search(r"(\d+)", icon_name).group(1)
            shutil.copy2(assets_dir / f"logo-{sz}.png", default_icons_dir / icon_name)

    # 5. Patch application.ini & platform.ini
    patch_ini_file(browser_out / "application.ini", version, is_application_ini=True)
    patch_ini_file(browser_out / "platform.ini", version, is_application_ini=False)

    # 6. Rename librewolf.exe -> ChromeOnSteroids.exe & patch PE metadata via rcedit
    inner_old = browser_out / "librewolf.exe"
    inner_exe = browser_out / "ChromeOnSteroids.exe"
    if inner_old.is_file():
        inner_old.rename(inner_exe)
    if inner_exe.is_file():
        run_rcedit(rcedit_exe, inner_exe, ico_path, version)

    # 7. Inject librewolf.overrides.cfg + user.js + profile defaults (CSS & font)
    overrides_text = (CONFIG_DIR / "librewolf.overrides.cfg").read_text(encoding="utf-8")
    (browser_out / "librewolf.overrides.cfg").write_text(overrides_text, encoding="utf-8")
    (out_dir / "librewolf.overrides.cfg").write_text(overrides_text, encoding="utf-8")

    # Seed browser/defaults/profile AND root profile-defaults AND initial ChromeOnSteroids-Profile
    user_js_text = overrides_to_user_js(overrides_text)
    for target_profile in (
        browser_out / "browser/defaults/profile",
        out_dir / "profile-defaults",
        out_dir / "ChromeOnSteroids-Profile",
    ):
        chrome_dir = target_profile / "chrome"
        chrome_dir.mkdir(parents=True, exist_ok=True)
        shutil.copy2(CHROME_CSS_DIR / "userChrome.css", chrome_dir / "userChrome.css")
        shutil.copy2(CHROME_CSS_DIR / "userContent.css", chrome_dir / "userContent.css")
        shutil.copy2(assets_dir / "chrome-steroids-logo.svg", chrome_dir / "chrome-steroids-logo.svg")
        if FONT_SRC.is_file():
            shutil.copy2(FONT_SRC, chrome_dir / "plus_jakarta_sans.ttf")
        (target_profile / "user.js").write_text(user_js_text, encoding="utf-8")
        (target_profile / "librewolf.overrides.cfg").write_text(overrides_text, encoding="utf-8")

    # 8. Inject bundled Agent WebExtension (.xpi) into distribution/extensions & write policies.json
    dist_dir = browser_out / "distribution"
    ext_dir = dist_dir / "extensions"
    ext_dir.mkdir(parents=True, exist_ok=True)
    dest_xpi = ext_dir / EXT_FILENAME
    shutil.copy2(xpi_path, dest_xpi)

    # Also copy policies.json with file:/// placeholder resolved for bundled sideload
    # Note: Gecko auto-loads distribution/extensions/<id>.xpi on first boot AND honors policies.json ExtensionSettings
    policies = json.loads((CONFIG_DIR / "policies.json").read_text(encoding="utf-8"))
    # Using relative URI fails on some Windows installs; write exact policies with dynamic file:/// path patched in installer OR sideloaded via distribution/extensions
    # Keep normal_installed / force_installed compatible across both Portable & Setup!
    agent_policy = policies["policies"]["ExtensionSettings"][EXT_ID]
    agent_policy["install_url"] = f"https://github.com/frosty-sys/CHROMEonSTEROIDS/releases/download/v{version}/{EXT_FILENAME}"
    # Remove install_url requirement by keeping locked sideload inside distribution/extensions when offline
    # On Gecko, "installation_mode": "force_installed" + local file:/// path OR placing XPI in distribution/extensions works cleanly
    agent_policy.pop("install_url", None)
    agent_policy["installation_mode"] = "allowed"
    agent_policy["locked"] = True
    # Also place XPI in browser/features (system add-on dir) OR keep in distribution/extensions with autoDisableScopes=0
    features_dir = browser_out / "browser/features"
    features_dir.mkdir(parents=True, exist_ok=True)
    shutil.copy2(xpi_path, features_dir / EXT_FILENAME)
    (dist_dir / "policies.json").write_text(json.dumps(policies, indent=2) + "\n", encoding="utf-8")
    # Save policies template for Inno Setup post-install exact file:/// URL patch if desired
    raw_policies_tpl = (CONFIG_DIR / "policies.json").read_text(encoding="utf-8")
    (dist_dir / "policies.template.json").write_text(raw_policies_tpl, encoding="utf-8")

    # Save icon at root for shortcuts & uninstaller
    shutil.copy2(ico_path, out_dir / "ChromeOnSteroids.ico")

    # 9. Build root ChromeOnSteroids.exe launcher pointing at app/ChromeOnSteroids.exe + ChromeOnSteroids-Profile
    build_root_launcher(out_dir, "app/ChromeOnSteroids.exe", ico_path, version, rcedit_exe)

    # Validate policies.json syntax
    json.loads((dist_dir / "policies.json").read_text(encoding="utf-8"))
    print(f"SUCCESS: Chrome on Steroids v{version} packaged cleanly at {out_dir}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
