"""Audit generated roster ingredients in UV space. Requires NumPy and Pillow.

    python -B tools/check_vfx_roster.py
    python -B tools/check_vfx_roster.py --hero blaze --size 257 --frames 11 --details

Each look is probed with its own mark, shared materials, beam, spark and noise.
Include additional surface variants from recipe event routes. These material
probes do not assert that every skill draws all of its ingredients simultaneously.
Sample the attack and hold through phase .6, before dissolution. Live fields
use a one-second hold sample. Ratios count visible mask area, not screen pixels.
Projection, moving gameplay bounds, occlusion and compositing require live review.
"""
import argparse
from collections import defaultdict
from dataclasses import dataclass
from functools import lru_cache
import json
from pathlib import Path
import sys

import numpy as np
from PIL import Image


ASSETS = Path(__file__).resolve().parents[1] / "src/client/resources/assets/mobarena"
VFX = ASSETS / "vfx"
THRESHOLD = np.float32(0.985)  # RosterLibrary
LIMIT = 0.10
SLASH = {"CUT", "CLEAVE", "CLAW", "JAB", "DASH"}
SOLID = {"WARD", "SEAL", "TRAP", "SUMMON"}


@dataclass(frozen=True)
class Probe:
    role: str
    mesh: str
    strength: float = 1
    rim: float = 1
    angle: float = 360
    seconds: float = 0  # zero denotes a sustained field
    shadow: bool = False
    scroll: tuple = (0, 0, .32, -.63)
    fade: tuple = (0, 0)


def probes(timing, style, routes):
    """Representative RosterPainter placements, plus the cropped field variants."""
    rim = timing["rim"]
    yield Probe("mark", "sprite", .98, seconds=timing["burst"])
    yield Probe("spark", "sprite", seconds=timing["hit"])
    yield Probe("glint", "sprite", seconds=timing["hit"])
    yield Probe("slash", "round", rim=rim, seconds=timing["sweep"])
    yield Probe("beam", "line")
    yield Probe("ring", "round", rim=rim)
    yield Probe("ground", "round", .76, shadow=True, fade=(.04, .04))
    if style == "GUARD":
        yield Probe("beam", "guard", seconds=timing["burst"])
    if style == "POOL":
        yield Probe("ground", "round", .74, scroll=(0, 0, .86, -.4))
    if style in SOLID | {"GUARD", "STORM", "VEIL", "VORTEX"}:
        yield Probe("beam", "wall", .87 if style in SOLID else .65, scroll=(.46, 0, -.43, .7))

    for mode, size in routes:
        if mode in {"area", "fixed", "cone"}:
            mesh = "cone" if mode == "cone" else "round"
            angle = size if mode == "cone" else 360
            yield Probe("mark", mesh, .98, rim if style in SLASH else 1, angle)
            if mode == "cone":
                yield Probe("ring", mesh, rim=rim, angle=angle)
                yield Probe("ground", mesh, .76, angle=angle, shadow=True, fade=(.04, .04))
        elif mode == "bolt":
            yield Probe("mark", "sprite", .98)
        elif mode in {"line", "box", "wall"}:
            mesh = "box" if mode == "box" else "line"
            yield Probe("mark", mesh, .98)
            yield Probe("noise", mesh, .76, shadow=True, fade=(.04, .04))
            if mesh == "line" and style in {"CHAIN", "LANCE", "STORM"}:
                yield Probe("beam", "ribbon", .94, scroll=(0, 0, 1.9, -1.3))
            else:
                speed = 1.7 if style in {"SIPHON", "VORTEX"} else -1.7
                yield Probe("noise", mesh, .59, scroll=(speed, 0, .4, .21), fade=(.09, .17))


@lru_cache(maxsize=256)
def red(key):
    with Image.open(ASSETS / "textures" / (key + ".png")) as image:
        return np.asarray(image.getchannel("R"), dtype=np.float32) / 255


@lru_cache(maxsize=32)
def domain(size, mesh, rim, angle):
    grid = (np.arange(size, dtype=np.float32) + .5) / size
    u, v = np.meshgrid(grid, grid)
    if mesh not in {"round", "cone"}:
        return u.ravel(), v.ravel()
    # Cartesian disk/sector UVs. Approximate the polygon edges by a circular arc.
    x, z = u * 2 - 1, 1 - v * 2
    r = np.hypot(x, z)
    inside = r <= 1
    if angle < 360:
        inside &= np.abs(np.arctan2(x, z)) <= np.radians(angle / 2)
    r = r[inside]
    seam = 1 - rim / 3
    radial = np.where(r < seam, r * (2 / 3) / seam, 1 - (1 - r) / rim)
    scale = .5 * radial / np.maximum(r, 1e-8)
    return .5 + x[inside] * scale, .5 - z[inside] * scale


def neighbors(uv, n):
    pos = uv * n - .5
    base = np.floor(pos)
    i = base.astype(np.int32) % n
    return i, (i + 1) % n, pos - base


def sample(image, u, v):
    """GL_REPEAT and bilinear filtering on the original, unmodified red channel."""
    x, x1, fx = neighbors(u, image.shape[1])
    y, y1, fy = neighbors(v, image.shape[0])
    lo = image[y, x] * (1 - fx) + image[y, x1] * fx
    hi = image[y1, x] * (1 - fx) + image[y1, x1] * fx
    return lo * (1 - fy) + hi * fy


def smooth(t):
    t = np.clip(t, 0, 1)
    return t * t * (3 - 2 * t)


def edge(uv, width):
    if width == 0:
        return 1
    return smooth(uv / width) * smooth((1 - uv) / width)


def luma(color):
    # Brightness proxy in the shader's RGB space, prior to background blending.
    rgb = int(color.removeprefix("#"), 16)
    return (.2126 * (rgb >> 16) + .7152 * (rgb >> 8 & 255) + .0722 * (rgb & 255)) / 255


@dataclass
class Result:
    label: str
    role: str
    peak: float = 0
    age: float = 0
    strong: float = 0
    weighted: float = 0
    bright: float = 0
    coverage: float = 0
    suspect: str = ""


def measure(args, atlas, name, keys, palette, probe):
    key = keys[probe.role]
    main, noise = red(key), red(keys["noise"])
    u0, v0, u1, v1, transpose, gain = atlas[key]
    flip = bool(transpose) ^ (probe.mesh == "sprite" and key == keys["beam"])
    gain = min(2, gain + .4)
    u, v = domain(args.size, probe.mesh, probe.rim, probe.angle)
    if flip:
        u, v = v, u
    u, v = u0 + u * (u1 - u0), v0 + v * (v1 - v0)
    edges = edge(u, probe.fade[0]) * edge(v, probe.fade[1])
    du, dv, nu, nv = probe.scroll
    shadow, body, highlight = palette
    # RosterPainter disables the highlight band when a noise map is itself
    # the main mask. A regular mask still uses the actual per-action noise.
    highlight_enabled = not probe.shadow and "/noises/" not in key
    role = probe.role + ("-bed" if probe.shadow else "")
    lifetime = f"{probe.seconds:g}s" if probe.seconds else "hold"
    result = Result(f"{name} {role}/{probe.mesh} {lifetime} {key} + {keys['noise']} flip={int(flip)} gain={gain:g}"
                    + ("" if highlight_enabled else " no-highlight"), role)
    raw = sample(main, u, v)
    # A solid background with sparse dark ink often signals an inverted decal.
    # Diagnose, but never invert automatically. RosterPainter has no invert flag.
    if not probe.shadow and (raw > .75).mean() > .70 and (raw < .25).any():
        result.suspect = "bright background, check polarity"

    end = probe.seconds * .6 if probe.seconds else 1
    for age in np.linspace(0, end, args.frames, dtype=np.float32):
        if du or dv:
            raw = sample(main, u + du * age, v + dv * age)
        n = sample(noise, u + nu * age, v + nv * age)
        mask = raw + (gain - 1) * raw * (1 - raw)
        # The first opacity key is 85%. At phase .13 the expo attack reaches full.
        phase = min(.5, age / .12 * .5) if not probe.seconds else age / probe.seconds
        opacity = 1 - .15 * 2 ** (-10 * phase / .13) if phase < .13 else 1
        alpha = mask * edges * (int(255 * probe.strength * opacity + .5) / 255)
        visible = alpha >= .005
        count = np.count_nonzero(visible)
        if not count:
            continue
        result.coverage = max(result.coverage, np.count_nonzero(alpha > .10) / len(alpha))
        if probe.shadow:
            result.bright = max(result.bright, float(alpha.max() * shadow))
            continue

        # Match vfx_stylized.fsh. The body uses the lifted mask. Highlights
        # always use the original mask, even on materials with boosted gain.
        tone = .70 * mask + .30 * n
        rgb_y = shadow + (body - shadow) * smooth((tone - .42) / .38)
        if highlight_enabled:
            raw_tone = .70 * raw + .30 * n
            hot = visible & (raw_tone > THRESHOLD)
            ratio = np.count_nonzero(hot) / count
            if ratio > result.peak:
                result.peak, result.age = ratio, age
            if ratio:
                weight = smooth((raw_tone - THRESHOLD) / (1 - THRESHOLD))
                rgb_y += (highlight - rgb_y) * weight
                result.strong = max(result.strong, np.count_nonzero(visible & (weight >= .5)) / count)
                result.weighted = max(result.weighted, float(alpha[hot].sum() / alpha[visible].sum()))
        result.bright = max(result.bright, float((alpha * rgb_y).max()))
    if result.coverage == 0:
        result.suspect = "empty or uniformly faint mask"
    elif not probe.shadow and result.bright < .05:
        result.suspect = "near-black emission"
    return result


def read(file):
    return json.loads((VFX / (file + ".json")).read_text(encoding="utf-8-sig"))


def audit(args, manifest):
    atlas = read("atlas")
    rows, warnings = [], set()
    action_count = 0
    for hero in args.hero or manifest["heroes"]:
        recipe = read("heroes/" + hero)
        palette = tuple(map(luma, recipe["palette"]))
        if not palette[0] < palette[1] < palette[2]:
            warnings.add(f"{hero} check palette order {recipe['palette']}")
        routes = defaultdict(set)
        for skill, mode, size in recipe["events"].values():
            routes[skill].add((mode, size))
        for skill, action in recipe["actions"].items():
            action_count += 1
            name = hero + "/" + skill
            keys = {**recipe["materials"], **action}
            if not keys["noise"].startswith("vfx/noises/") or red(keys["noise"]).max() < .005:
                warnings.add(f"{name} invalid noise {keys['noise']}")
            variants = list(probes(manifest, action["style"], sorted(routes[skill])))
            if name in {"charged_creeper/sky_splitter", "blaze/cage"}:
                variants.append(Probe("beam", "sprite"))
            for probe in dict.fromkeys(variants):
                result = measure(args, atlas, name, keys, palette, probe)
                if result.suspect:
                    warnings.add(f"{result.label} {result.suspect} "
                                 f"(coverage={result.coverage:.3%}, peakY={result.bright:.3f})")
                if args.details:
                    print(f"{result.peak:8.4%} strong={result.strong:.4%} weighted={result.weighted:.4%} "
                          f"coverage={result.coverage:.3%} peakY={result.bright:.3f} {result.label}")
                rows.append(result)
    if not rows:
        raise ValueError("No roster recipes selected")
    print(f"{len(args.hero or manifest['heroes'])} heroes, {action_count} actions, "
          f"{len(rows)} material probes, {len(rows) * args.frames} samples")
    print("Any highlight as % of visible mask, before dissolution. Strong means >=50% highlight mix.")
    print("Coverage is area above 10% alpha. PeakY is peak RGB luma times alpha. UV estimates exclude compositing.")
    for role in sorted({r.role for r in rows}):
        group = [r for r in rows if r.role == role]
        peak = max(group, key=lambda r: r.peak)
        print(f"{role:11} {len(group):4}  max {peak.peak:8.4%}  min coverage {min(r.coverage for r in group):8.4%}"
              + (f"  {peak.label.split()[0]}" if peak.peak else ""))
    worst = max(rows, key=lambda r: r.peak)
    print(f"Peak {worst.peak:.5%} at {worst.age:.4f}s {worst.label}")
    weighted = max(rows, key=lambda r: r.weighted)
    print(f"Max strong {max(r.strong for r in rows):.5%}, alpha-weighted {weighted.weighted:.5%} {weighted.label}")
    failed = [r for r in rows if r.peak >= LIMIT]
    for row in failed:
        print(f"FAIL {row.peak:.4%} {row.label}")
    for warning in sorted(warnings):
        print(f"REVIEW {warning}")
    print(f"{len(failed)} at or above {LIMIT:.0%}, {len(warnings)} readability warnings")
    return int(bool(failed or any(r.coverage == 0 for r in rows)))


def main():
    manifest = read("roster")
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--hero", nargs="+", choices=manifest["heroes"], help="Only audit these bundled recipes")
    parser.add_argument("--details", action="store_true", help="Print each sampled material combination")
    parser.add_argument("--size", type=int, default=131, help="UV samples per axis")
    parser.add_argument("--frames", type=int, default=5, help="Sample ages per probe")
    args = parser.parse_args()
    if args.frames < 2 or args.size < 16:
        parser.error("Use at least 2 ages and 16 samples per axis")
    print(f"{args.size}x{args.size} UV grid, {args.frames} ages, highlight threshold {THRESHOLD:g}")
    return audit(args, manifest)


if __name__ == "__main__":
    sys.exit(main())
