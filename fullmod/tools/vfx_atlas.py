"""Derive UV bounds and mask gains from the indexed VFX PNGs using Pillow.

Run with --write to refresh the JSON, or without it to verify the current file.
Each entry is [u0, v0, u1, v1, transpose, gain]. Swap the local UV axes before
mapping into these bounds when transpose is 1 and local U follows the beam.
For mask x, use x + (gain - 1) * x * (1 - x) to lift midtones without clipping.
"""
import argparse
import json
import math
import re
from pathlib import Path

from PIL import Image


ROOT = Path(__file__).resolve().parents[1]
INDEX = ROOT.parent / "docs/vfx_assets_index.md"
ASSETS = ROOT / "src/client/resources/assets/mobarena"
TEXTURES = ASSETS / "textures"
ATLAS = ASSETS / "vfx/atlas.json"


def indexed_textures():
    keys = re.findall(r"\[`(vfx/[a-z]+/[a-z0-9_]+)`\]\(", INDEX.read_text(encoding="utf-8"))
    files = {p.relative_to(TEXTURES).with_suffix("").as_posix() for p in (TEXTURES / "vfx").glob("*/*.png")}
    if not keys or len(set(keys)) != len(keys):
        raise ValueError("Missing or duplicate VFX index entries")
    if set(keys) != files:
        raise ValueError(f"VFX index and PNGs differ: {sorted(set(keys) ^ files)}")
    return sorted(keys)


def radial_padding(mask):
    # A rectangle around a crescent can still clip its tips on a round mesh.
    # Find the furthest nonzero texel center using both ends of each scanline.
    size = mask.width
    pixels = mask.tobytes()
    center = (size - 1) / 2
    radius = 0
    for y in range(size):
        row = pixels[y * size:(y + 1) * size]
        right = len(row.rstrip(b"\0"))
        if right:
            left = size - len(row.lstrip(b"\0"))
            dx = max(center - left, right - 1 - center)
            radius = max(radius, math.hypot(dx, y - center))
    # Allow room for bilinear filtering and the polygonal edge of the mesh.
    return max(0, size // 2 - math.ceil(radius + 2))


def visible_brightness(mask):
    # Weight by source opacity. Ignore samples below the shader's 0.005 discard.
    hist = mask.histogram()
    hist[0] = hist[1] = 0
    mass = sum(i * count for i, count in enumerate(hist))
    if not mass:
        raise ValueError("Mask has no visible texels")
    mean = sum(i * i * count for i, count in enumerate(hist)) / (255 * mass)
    # Expected increase for one unit of the bounded midtone lift above.
    lift = sum(i * i * (255 - i) * count for i, count in enumerate(hist)) / (255 ** 2 * mass)
    return mean, lift


def analyze(key):
    category = key.split("/")[1]
    with Image.open(TEXTURES / (key + ".png")) as image:
        if image.mode != "RGBA" or image.width != image.height or image.width % 2:
            raise ValueError(f"{key} must be an even-sized square RGBA mask")
        mask = image.getchannel("R")
    mean, lift = visible_brightness(mask)
    if category == "noises":
        # Preserve seamless repetition and the distribution used for dissolve.
        return [0, 0, 1, 1, 0, 1], mean

    size = mask.width
    x0, y0, x1, y1 = mask.getbbox()
    transpose = int(category == "beams" and y1 - y0 > x1 - x0)
    if category in {"rings", "slashes", "decals"}:
        inset = radial_padding(mask)
        bounds = (inset, inset, size - inset, size - inset)
    else:
        bounds = (max(0, x0 - 1), max(0, y0 - 1), min(size, x1 + 1), min(size, y1 + 1))
    if not (bounds[0] <= x0 < x1 <= bounds[2] and bounds[1] <= y0 < y1 <= bounds[3]):
        raise ValueError(f"Clipped mask for {key}")

    # Aim for 60% opacity-weighted brightness. A 1.6 cap adds at most 0.15
    # at mid-gray and leaves both fully transparent and solid texels unchanged.
    gain = round(min(1.6, 1 + (0.60 - mean) / lift), 3) if mean < 0.60 and lift else 1
    uv = [v / size if 0 < v < size else v // size for v in bounds]
    return [*uv, transpose, gain], mean


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="Refresh the atlas JSON only")
    parser.add_argument("--report", action="store_true", help="List visible brightness, bounds, axis swap and gain")
    args = parser.parse_args()
    rows = {}
    for key in indexed_textures():
        rows[key], mean = analyze(key)
        if args.report:
            print(f"{key:<45} {mean:.3f}  {rows[key]}")
    lines = [f'  "{k}":{json.dumps(v, separators=(",", ":"))}' for k, v in rows.items()]
    text = "{\n" + ",\n".join(lines) + "\n}\n"
    if args.write:
        ATLAS.parent.mkdir(parents=True, exist_ok=True)
        ATLAS.write_text(text, encoding="utf-8", newline="\n")
    elif not ATLAS.is_file() or ATLAS.read_text(encoding="utf-8") != text:
        parser.error("Stale atlas. Refresh with --write.")
    print(f"{len(rows)} textures, {sum(v[4] for v in rows.values())} vertical beams, "
          f"{sum(v[5] > 1 for v in rows.values())} midtone lifts")


if __name__ == "__main__":
    main()
