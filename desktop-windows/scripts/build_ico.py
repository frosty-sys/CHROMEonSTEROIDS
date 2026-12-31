#!/usr/bin/env python3
"""Build multi-resolution Windows .ico and PNG branding assets from the repo's real logo.

Source priority (never fabricates a new logo):
  1. website/assets/chrome-steroids-logo.svg  (exact vector port of Android logo_chrome_steroids_vector.xml)
  2. website/assets/chrome-steroids-logo.png  (512x512 official raster logo)
  3. app/src/main/res/drawable-nodpi/ic_launcher_fg_img.png (432x432 Android launcher logo)
"""
from __future__ import annotations

import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SVG_SRC = ROOT / "website/assets/chrome-steroids-logo.svg"
PNG_FALLBACK = ROOT / "website/assets/chrome-steroids-logo.png"
ANDROID_FG = ROOT / "app/src/main/res/drawable-nodpi/ic_launcher_fg_img.png"
STEROIDS_ICON_SVG_OUT = "agent-icon.svg"
ICO_SIZES = [16, 32, 48, 64, 128, 256]
BRAND_PNG_SIZES = [16, 22, 24, 32, 48, 64, 128, 192, 256, 512]


def render_svg_to_png(svg_path: Path, out_png: Path, size: int) -> bool:
    """Try cairosvg, rsvg-convert, or inkscape to rasterize SVG with full transparency."""
    try:
        import cairosvg  # type: ignore

        cairosvg.svg2png(url=str(svg_path), write_to=str(out_png), output_width=size, output_height=size)
        return out_png.is_file() and out_png.stat().st_size > 0
    except Exception:
        pass

    for tool, args in [
        ("rsvg-convert", ["-w", str(size), "-h", str(size), "-o", str(out_png), str(svg_path)]),
        ("inkscape", [str(svg_path), "--export-type=png", f"--export-filename={out_png}", f"-w", str(size), "-h", str(size)]),
    ]:
        exe = shutil.which(tool)
        if exe:
            try:
                subprocess.run([exe, *args], check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
                if out_png.is_file() and out_png.stat().st_size > 0:
                    return True
            except Exception:
                continue
    return False


def make_circular_transparent(img):
    """Apply clean anti-aliased circular mask if source PNG is opaque RGB."""
    from PIL import Image, ImageDraw

    rgba = img.convert("RGBA")
    # If image already has meaningful alpha, preserve it verbatim
    extrema = rgba.getchannel("A").getextrema()
    if extrema and extrema[0] < 250:
        return rgba

    w, h = rgba.size
    mask = Image.new("L", (w * 2, h * 2), 0)
    draw = ImageDraw.Draw(mask)
    pad = int(min(w, h) * 0.04) * 2
    draw.ellipse((pad, pad, w * 2 - pad, h * 2 - pad), fill=255)
    mask = mask.resize((w, h), Image.Resampling.LANCZOS)
    rgba.putalpha(mask)
    return rgba


def build_assets(out_dir: Path) -> Path:
    from PIL import Image

    out_dir.mkdir(parents=True, exist_ok=True)
    master_png = out_dir / "master-512.png"

    rendered = False
    if SVG_SRC.is_file():
        shutil.copy2(SVG_SRC, out_dir / "chrome-steroids-logo.svg")
        rendered = render_svg_to_png(SVG_SRC, master_png, 512)
        if rendered:
            print(f"Rendered SVG master logo from {SVG_SRC.relative_to(ROOT)}")

    if not rendered:
        src = PNG_FALLBACK if PNG_FALLBACK.is_file() else ANDROID_FG
        if not src.is_file():
            raise FileNotFoundError(f"No Chrome on Steroids logo found at {SVG_SRC}, {PNG_FALLBACK}, or {ANDROID_FG}")
        img = Image.open(src).convert("RGBA")
        img = make_circular_transparent(img)
        img = img.resize((512, 512), Image.Resampling.LANCZOS)
        img.save(master_png, format="PNG")
        print(f"Generated master logo PNG from {src.relative_to(ROOT)}")

    base = Image.open(master_png).convert("RGBA")

    # Export multi-resolution PNGs for omni.ja branding & installer
    for sz in BRAND_PNG_SIZES:
        resized = base.resize((sz, sz), Image.Resampling.LANCZOS)
        resized.save(out_dir / f"logo-{sz}.png", format="PNG")

    # Build multi-resolution Windows ICO (16, 32, 48, 64, 128, 256)
    ico_path = out_dir / "ChromeOnSteroids.ico"
    base.save(ico_path, format="ICO", sizes=[(s, s) for s in ICO_SIZES])
    print(f"Generated {ico_path} with layers {ICO_SIZES}")

    # Copy real Android syringe+lightning SVG icon (converted from ic_steroids.xml vector path)
    agent_svg = out_dir / STEROIDS_ICON_SVG_OUT
    agent_svg.write_text(
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="64" height="64">\n'
        '  <path fill="#E3E3E3" d="M18.7,2.3l-1.4,1.4 1.3,1.3 -2.2,2.2 -1.3,-1.3 -1.4,1.4 1.3,1.3 -6.4,6.4c-0.6,0.6 -0.6,1.5 0,2.1l0.3,0.3 -2.3,2.3 -1.3,-1.3 -1.4,1.4 3.4,3.4 1.4,-1.4 -1.3,-1.3 2.3,-2.3 0.3,0.3c0.6,0.6 1.5,0.6 2.1,0l6.4,-6.4 1.3,1.3 1.4,-1.4 -1.3,-1.3 2.2,-2.2 1.3,1.3 1.4,-1.4 -3,-3zM10.4,16.1l-2.5,-2.5 5.7,-5.7 2.5,2.5 -5.7,5.7z"/>\n'
        '  <path fill="#A8C7FA" d="M5.5,3L4,6.5 2,6.5 4.2,10.5 5.8,7 7.8,7z"/>\n'
        '</svg>\n',
        encoding="utf-8",
    )
    return ico_path


def main() -> int:
    out_dir = Path(sys.argv[1]) if len(sys.argv) > 1 else (ROOT / "desktop-windows/build/assets")
    build_assets(out_dir)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
