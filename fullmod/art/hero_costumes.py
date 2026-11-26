"""Paint the material atlas for each native humanoid costume."""

import argparse
import hashlib
from io import BytesIO
import json
import math
from pathlib import Path
import random

from PIL import Image, ImageColor


FULLMOD = Path(__file__).resolve().parents[1]
ASSETS = FULLMOD / "src/main/resources/assets/mobarena"
CATALOG = FULLMOD / "src/main/resources/data/mobarena/mobarena/catalog/default.json"
CONCEPTS = FULLMOD.parent / "docs/art-concepts/armor-3views"
# Minecraft's baked model uses the logical UV sizes. The texture sampler uses normalized UVs.
TILE_WIDTH, TILE_HEIGHT = 48, 24
DENSITY = 3
PORTRAIT_SIZE = 192
MATERIALS = ("CLOTH", "PLATE", "TRIM", "ACCENT", "MASK", "EYE", "DARK", "SECONDARY")

MATERIAL_FINISHES = {
    "skeleton": "bone", "skeleton_horse_rider": "bone", "spider_jockey": "bone", "wither": "bone",
    "wither_skeleton": "bone", "stray": "bone",
    "ender_dragon": "scales", "ender_dragon_grounded": "scales", "elder_guardian": "scales",
    "guardian": "scales", "silverfish": "scales",
    "creeper": "mosaic", "charged_creeper": "charge", "drowned": "mosaic", "slime": "gel",
    "blaze": "cinder", "magma_cube": "cinder", "warden": "sculk", "iron_golem": "stone"
}


def reference(front):
    """Collect material swatches from the concept board's front figure, above the ground shadow."""
    with Image.open(front) as original:
        w, h = original.size
        figure = original.crop((w * .105, h * .065, w * .243, h * .88))
        figure = figure.convert("RGB").resize((100, 270), Image.Resampling.LANCZOS)
    patches = []
    for y in range(0, figure.height - 15, 8):
        for x in range(0, figure.width - 15, 8):
            patch = tuple(figure.getpixel((x + dx, y + dy)) for dy in range(15) for dx in range(15))
            colors = sorted(patch, key=luminance)
            # Avoid borrowing shadows from neighbouring armour edges or the board's background.
            center = colors[37:187]
            mean = tuple(sum(c[channel] for c in center) / len(center) for channel in range(3))
            variation = luminance(center[-1]) - luminance(center[0])
            if variation > 4:
                patches.append((mean, patch))
    if not patches:
        raise ValueError(f"Could not sample material detail from {front}")
    return patches


def luminance(rgb):
    return rgb[0] * .21 + rgb[1] * .72 + rgb[2] * .07


def paint_surface(x, y, material, finish):
    """Fine creases, scales, crystal veins, and trim worn on the bevels of the armour."""
    px, py = x // DENSITY, y // DENSITY
    if material == "CLOTH":
        return (3 if (x + y) % 4 == 0 else -2) + (3 if (x - y) % 8 == 0 else 0)
    if material in ("TRIM", "SECONDARY") and finish == "bone":
        return 5 if (x + py // 3) % 8 < 2 else -3
    if finish == "cinder":
        ledge = (y + (px // 3 % 4)) % 19
        if material in ("ACCENT", "EYE", "SECONDARY"):
            return 24 if ledge < 3 else -16 if ledge < 10 else 7
        return -13 if ledge < 3 else 9 if ledge == 4 else 0
    if finish in ("charge", "sculk") and material in ("PLATE", "MASK", "DARK", "SECONDARY"):
        seam = (x + y // 2 + 5 * (py // 3 % 3)) % 31
        return (3, 36, 46) if seam == 1 and (px + py) % 7 > 2 else -2
    if finish == "scales" and material in ("PLATE", "MASK", "DARK", "SECONDARY"):
        band = (y + 2 * ((x + (6 if py % 6 < 3 else 0)) // 3 % 4)) % 18
        return -12 if band < 2 else 11 if band == 3 else 1
    if finish in ("mosaic", "gel", "stone"):
        tile = (px * 71 ^ py * 37 ^ (px // 3 + py // 3) * 11) % 17 - 8
        if finish == "gel":
            return tile + (15 if (x - y) % 22 < 3 else 0)
        return tile
    if material in ("ACCENT", "EYE"):
        return 8 if (x + y // 2) % 13 < 3 else -2
    return 5 if (x * 2 + y // 2) % 29 == 0 else 0


def atlas(style, palette, swatches):
    width, height = TILE_WIDTH * DENSITY, TILE_HEIGHT * DENSITY
    image = Image.new("RGB", (4 * width, 2 * height))
    pixels = image.load()
    seed = int.from_bytes(hashlib.sha256(style.encode("ascii")).digest()[:4], "big")
    rng = random.Random(seed)
    finish = MATERIAL_FINISHES.get(style, "metal")
    for tile, (material, code) in enumerate(zip(MATERIALS, palette)):
        rgb = ImageColor.getrgb("#" + code)
        left, top = tile % 4 * width, tile // 4 * height
        # Pick several source swatches instead of copying a single face or optical shadow.
        matches = sorted(swatches, key=lambda s: sum((a - b) ** 2 for a, b in zip(s[0], rgb)))[:10]
        blocks = [
            [(rng.choice(matches), rng.randrange(15), rng.randrange(15)) for _ in range((width + 14) // 15)]
            for _ in range((height + 14) // 15)
        ]
        for y in range(height):
            for x in range(width):
                (mean, surface), ox, oy = blocks[y // 15][x // 15]
                source = surface[(x + ox) % 15 + ((y + oy) % 15) * 15]
                grain = paint_surface(x, y, material, finish)
                if isinstance(grain, int):
                    grain = (grain, grain, grain)
                # Centre the source's fine details around the original material colour.
                color = tuple(round(base + max(-24, min(24, observed - tone)) * .70
                                    + max(-15, min(15, tone - base)) * .35 + relief)
                              for base, observed, tone, relief in zip(rgb, source, mean, grain))
                pixels[left + x, top + y] = tuple(max(0, min(255, c)) for c in color)
    stream = BytesIO()
    image.save(stream, "PNG")
    return stream.getvalue()


def portrait(texture, head, geometry):
    """Rasterize the same helmet cuboids that the client puts on the humanoid head."""
    yaw, pitch = math.radians(-25), math.radians(12)
    cy, sy = math.cos(yaw), math.sin(yaw)
    cp, sp = math.cos(pitch), math.sin(pitch)

    def project(x, y, z):
        depth = sy * x + cy * z
        return cy * x - sy * z, cp * y - sp * depth, sp * y + cp * depth

    quads = []
    shape = geometry.get(head, geometry["default"])
    boxes = geometry["base"] + ([] if head == "cyclops" else geometry["eyes"]) + shape
    for material, x, y, z, width, height, depth in boxes:
        right, bottom, back = x + width, y + height, z + depth
        # Front, right and top face of the same box UV net used by CubeListBuilder.
        material_index = MATERIALS.index(material)
        u, v = material_index % 4 * TILE_WIDTH, material_index // 4 * TILE_HEIGHT
        faces = (
            (((x, y, z), (right, y, z), (right, bottom, z), (x, bottom, z)),
             (u + depth, v + depth, width, height), .98),
            (((right, y, z), (right, y, back), (right, bottom, back), (right, bottom, z)),
             (u + depth + width, v + depth, depth, height), .70),
            (((x, y, back), (right, y, back), (right, y, z), (x, y, z)),
             (u + depth, v, width, depth), 1.14),
        )
        for corners, (u, v, width, height), light in faces:
            quads.append((tuple(project(*corner) for corner in corners),
                          ((u, v), (u + width, v), (u + width, v + height), (u, v + height)), light))

    return render_portrait(texture, quads, DENSITY)


def render_portrait(texture, quads, density):
    points = [point for corners, _, _ in quads for point in corners]
    left, right = min(p[0] for p in points), max(p[0] for p in points)
    top, bottom = min(p[1] for p in points), max(p[1] for p in points)
    center = PORTRAIT_SIZE / 2
    scale = 129 / max(right - left, bottom - top)
    radius = PORTRAIT_SIZE * 28 / 62
    output = Image.new("RGBA", (PORTRAIT_SIZE, PORTRAIT_SIZE))
    pixels = output.load()
    palette = Image.open(BytesIO(texture)).load()
    z_buffer = [math.inf] * (PORTRAIT_SIZE * PORTRAIT_SIZE)
    for y in range(PORTRAIT_SIZE):
        for x in range(PORTRAIT_SIZE):
            r = math.hypot(x + .5 - center, y + .5 - center) / radius
            if r <= 1:
                light = 1 - r
                pixels[x, y] = (int(18 + 22 * light), int(26 + 33 * light), int(34 + 28 * light), 255)
    for corners, uv, light in quads:
        points = tuple((center + (x - (left + right) / 2) * scale,
                        center + (y - (top + bottom) / 2) * scale, z) for x, y, z in corners)
        a, b, _, d = points
        ax, ay, az = (b[i] - a[i] for i in range(3))
        bx, by, bz = (d[i] - a[i] for i in range(3))
        det = ax * by - ay * bx
        if abs(det) < .001:
            continue
        for y in range(max(0, math.floor(min(p[1] for p in points))),
                       min(PORTRAIT_SIZE, math.ceil(max(p[1] for p in points)))):
            for x in range(max(0, math.floor(min(p[0] for p in points))),
                           min(PORTRAIT_SIZE, math.ceil(max(p[0] for p in points)))):
                dx, dy = x + .5 - a[0], y + .5 - a[1]
                horizontal, vertical = (dx * by - dy * bx) / det, (ax * dy - ay * dx) / det
                if not (0 <= horizontal < 1 and 0 <= vertical < 1) or pixels[x, y][3] == 0:
                    continue
                z = a[2] + horizontal * az + vertical * bz
                index = y * PORTRAIT_SIZE + x
                if z >= z_buffer[index]:
                    continue
                z_buffer[index] = z
                texel = palette[int(density * (uv[0][0] + horizontal * (uv[1][0] - uv[0][0]))),
                                int(density * (uv[0][1] + vertical * (uv[3][1] - uv[0][1])))]
                pixels[x, y] = (*[min(255, int(channel * light)) for channel in texel], 255)
    stream = BytesIO()
    output.save(stream, "PNG")
    return stream.getvalue()


def main():
    from skeleton_costume import bake_archer

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    designs = json.loads((ASSETS / "humanoid_costumes.json").read_text(encoding="utf-8"))
    heads = json.loads((ASSETS / "humanoid_heads.json").read_text(encoding="utf-8"))
    roster = json.loads(CATALOG.read_text(encoding="utf-8"))["professions"]
    if set(designs) != set(roster) | {"ender_dragon_grounded"}:
        raise ValueError("Costume designs must cover the complete roster and the grounded dragon")
    boards = {path.stem.split("-", 1)[1].removesuffix("-3view").replace("-", "_"): path
              for path in CONCEPTS.glob("*-3view.jpg")}
    boards["ender_dragon"] = boards.pop("ender_dragon_soaring")
    output = ASSETS / "textures/entity/costume"
    portraits = ASSETS / "textures/gui/costume_portrait"
    if not args.check:
        output.mkdir(parents=True, exist_ok=True)
        portraits.mkdir(parents=True, exist_ok=True)
    for style, design in designs.items():
        if len(design["palette"]) != 8:
            raise ValueError(f"{style} requires exactly eight material tiles")
        path = output / (style + ".png")
        if style == "skeleton":
            mesh, texture, artwork = bake_archer(boards[style], render_portrait)
            assets = ((ASSETS / "skeleton_archer.json", mesh),)
        else:
            texture = atlas(style, design["palette"], reference(boards[style]))
            artwork = portrait(texture, design["helmet"], heads)
            assets = ()
        for target, data in ((path, texture), (portraits / path.name, artwork), *assets):
            if args.check:
                if not target.is_file() or target.read_bytes() != data:
                    raise ValueError(f"Costume artwork is missing or stale: {target}")
            else:
                target.write_bytes(data)
    print(f"{len(roster)} heroes, {len(designs)} costume atlases and circular portraits verified")


if __name__ == "__main__":
    main()
