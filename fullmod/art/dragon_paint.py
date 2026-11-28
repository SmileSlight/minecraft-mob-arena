"""Project the Ender Dragon's painted scale and patagium swatches onto its bind pose."""
import math
from functools import lru_cache
from pathlib import Path

from PIL import Image, ImageStat


STYLES = {"ender_dragon", "ender_dragon_grounded"}
PALETTE = ("45324F", "382F49", "927F9A", "B16DDA", "42364F", "F4BCFF", "211B2D", "50405F")
MATERIALS = {
    "DRAGON_SCUTE": "463B59", "DRAGON_RIDGE": "716283", "DRAGON_VENTRAL": "756181",
    "DRAGON_CORE": "EA8EFF", "DRAGON_MEMBRANE": "44304F", "DRAGON_MEMBRANE_EDGE": "624569",
    "DRAGON_SKULL": "3D324A", "DRAGON_BROW": "63506F", "DRAGON_HORN": "54465D",
    "DRAGON_HORN_TIP": "94789F", "DRAGON_MOUTH": "301831", "DRAGON_GUM": "65334F",
    "DRAGON_ENAMEL": "D6C0B7", "DRAGON_IRIS": "C250FF", "DRAGON_PUPIL_LIGHT": "FFDBFF",
    "DRAGON_NOSTRIL": "160F1C",
}
MEMBRANES = {"CLOTH", "DRAGON_MEMBRANE", "DRAGON_MEMBRANE_EDGE"}
SCALES = {"PLATE", "SECONDARY", "DARK", "MASK", "DRAGON_SCUTE", "DRAGON_SKULL",
          "DRAGON_RIDGE", "DRAGON_VENTRAL", "DRAGON_BROW"}
SOURCE = Path(__file__).with_name("materials") / "ender-dragon-scales-and-membrane.png"


@lru_cache(maxsize=2)
def swatch(membrane):
    with Image.open(SOURCE) as sheet:
        w, h = sheet.size
        x = w // 2 if membrane else 0
        tile = sheet.crop((x, 0, x + w // 2, h)).convert("RGB").resize((128, 128), Image.Resampling.LANCZOS)
    return tile, ImageStat.Stat(tile).mean


@lru_cache(maxsize=64)
def palette_tile(material, rgb):
    """Tint the authored reflectance while retaining its painted violet/blue edge hues."""
    membrane = material in MEMBRANES
    tile, mean = swatch(membrane or material not in SCALES)
    strength = .80 if membrane else .72 if material in SCALES else .16
    if material in {"DARK", "DRAGON_SKULL", "DRAGON_BROW", "DRAGON_RIDGE", "DRAGON_VENTRAL"}:
        strength = .43
    channels = [channel.point([round(max(0, min(255, rgb[i] + strength * (p - mean[i]))))
                               for p in range(256)]) for i, channel in enumerate(tile.split())]
    return Image.merge("RGB", channels)


def bake(mesh, shapes, colors, density, costume_faces, transform):
    """Neighbouring pieces sample the same anatomical coordinates across separate UV islands."""
    image = Image.new("RGB", (density * mesh["width"], density * mesh["height"]))
    pixels = image.load()
    for name, bone in mesh["bones"].items():
        chain = []
        node = name
        while node is not None:
            chain.append(mesh["bones"][node])
            node = chain[-1]["parent"]
        for i, box in enumerate(bone["boxes"]):
            ox, oy = box[:2]
            material = shapes[name]["boxes"][i][0]
            tile = palette_tile(material, colors[material]).load()
            # The left swatch has seven scale columns. One model block spans roughly four of them.
            rate = 128 / (62 if material in MEMBRANES else 26)
            for quad, u, v, width, height, _, _ in costume_faces(bone, i, box):
                projected = []
                for point in quad:
                    for parent in chain:
                        point = transform(point, parent)
                    bx, by, bz = point
                    # The mirrored wing lobes carry the same outward grain. On the body, a
                    # continuous flank/dorsal projection keeps the point of each scale aft.
                    along = abs(bx) if material in MEMBRANES else bx + .65 * by
                    projected.append((along * rate, (bz + .31 * by) * rate))
                a, b, c, e = projected
                left, top = (ox + u) * density, (oy + v) * density
                extent_x, extent_y = width * density, height * density
                for py in range(math.floor(top), math.ceil(top + extent_y)):
                    t = min(1, max(0, (py + .5 - top) / extent_y))
                    sx, sy = a[0] + (e[0] - a[0]) * t, a[1] + (e[1] - a[1]) * t
                    ex, ey = b[0] + (c[0] - b[0]) * t, b[1] + (c[1] - b[1]) * t
                    for px in range(math.floor(left), math.ceil(left + extent_x)):
                        s = min(1, max(0, (px + .5 - left) / extent_x))
                        pixels[px, py] = tile[math.floor(sx + (ex - sx) * s) % 128,
                                               math.floor(sy + (ey - sy) * s) % 128]
    return image
