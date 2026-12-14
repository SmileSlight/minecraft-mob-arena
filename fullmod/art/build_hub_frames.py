"""Original portrait frames for the lobby, collection, chat and battle panel.

Run py -B art/build_hub_frames.py --preview from fullmod with Pillow and NumPy.
HubCatalog controls display order and enamel colours. The drawing grid is shared
with the draft emblems. Each frame has a clear aperture over the portrait.
"""
import argparse
from math import cos, radians, sin
from pathlib import Path
import re

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from build_match_art import Badge, DARK, IVORY, METAL, ROOT, SCALE, SIZE

CATALOG = ROOT / "src/main/java/dev/mobarena/fullmod/match/HubCatalog.java"
DEST = ROOT / "src/main/resources/assets/mobarena/textures/gui/hub/frames.png"
SILVER = "#d9edf9"
GOLD_TINT = "#ffdc61"


def rgb(h):
    return np.array(list(bytes.fromhex(h.lstrip("#"))), dtype=float)


def hex_color(v):
    return "#" + bytes(np.clip(v, 0, 255).astype("uint8")).hex()


def radial(angle, radius, across=0):
    a = radians(angle)
    return (50 + radius * sin(a) + across * cos(a),
            50 - radius * cos(a) + across * sin(a))


def local(angle, radius, points):
    return [tuple(k for i in range(0, len(p), 2)
                  for k in radial(angle, radius + p[i+1], p[i])) for p in points]


class Bezel(Badge):
    def __init__(self, name, primary, secondary):
        super().__init__()
        self.name = "frame/" + name
        self.primary, self.secondary = "#" + primary, "#" + secondary
        p, q = rgb(primary), rgb(secondary)
        self.light = hex_color(.50 * q + 127)
        self.dark = hex_color(.48 * p + 2)
        self.shade = hex_color(.30 * p + 4)
        METAL[self.name] = tuple(color[1:] for color in
                                 (self.dark, self.secondary, self.light, self.primary,
                                  self.secondary, self.dark, self.primary))
        self.base_band(p, q)

    def base_band(self, p, q):
        # Brushed metal with bevels on either side of a recessed enamel channel.
        y, x = (np.mgrid[:SIZE, :SIZE] + .5) / SCALE - 50
        r = np.hypot(x, y)
        a = np.arctan2(y, x)
        highlight = (np.cos(2 * a - 1.18) + 1) / 2
        light = .22 + .52 * highlight + .22 * np.cos(7 * a + 1.4)
        inner = 42.7 if self.name == "frame/default" else 41.2
        t = (r - inner) / (47.5 - inner)
        channel = np.interp(t, [0, .09, .20, .29, .50, .75, .80, .95, 1],
                            [0, .86, .48, .08, .53, .31, .78, .95, .02])
        strength = np.clip(channel * .90 + light * .69 - .33, 0, 1)
        pixels = p * .91 + (q - .91 * p) * strength[..., None]
        pixels *= (.44 + channel * .78 + .28 * light)[..., None]
        pixels = np.dstack((pixels, np.where((t >= 0) & (t <= 1), 255, 0)))
        self.ring(48.4, 49 - inner, DARK)
        self.image.alpha_composite(Image.fromarray(np.uint8(np.clip(pixels, 0, 255))))
        self.ring(inner + .4, .58, self.secondary)

    def stamp(self, angle, points, fill=None, stroke=.8, r=44):
        self.shape(local(angle, r, points), fill or self.name, stroke)

    def arc(self, start, end, r, color, width=1):
        self.line([radial(a, r) for a in np.linspace(start, end, 75)], width, color)

    def facet(self, angle, radius=44, w=4, h=6, tint=None):
        shade, light = (tint, IVORY) if tint else (self.primary, self.light)
        self.stamp(angle, [(0, h), (w, 0), (0, -h), (-w, 0)], shade, .8, radius)
        self.stamp(angle, [(-w, 0), (0, h), (0, -.8)], light, 0, radius)
        self.stamp(angle, [(w, 0), (0, -h), (0, -.8)], self.dark, 0, radius)
        self.stamp(angle, [(w, 0), (0, h), (0, -.8)], self.secondary, 0, radius)

    def bead(self, angle, radius=44, s=2.5, color=None):
        self.pearl(*radial(angle, radius), s, color)

    def pearl(self, x, y, s=2.5, color=None):
        self.ring(s + .8, s + .8, DARK, x, y)
        self.ring(s, s, color or self.name, x, y)
        self.ring(.36 * s, .36 * s, self.light, x - s * .18, y - s * .32)

    def feather(self, angle, side, width, tip, shade=None, r=43):
        u = side * width
        self.stamp(angle, [(0, -2), (u * .08, tip * .45, u, tip),
                           (u * .75, .6, 0, -2)], shade, .75, r)
        self.stamp(angle, [(0, -1), (u * .28, tip * .35, u * .92, tip * .92),
                           (u * .34, tip * .12, 0, -1)], self.light, 0, r)


def plain(b):
    for a in (-90, 90, 0):
        b.facet(a, 45, 2.7, 3.4)
    b.facet(180, 44, 5.2, 4.3)
    for a in (160, 192):
        b.arc(a, a+8, 45, SILVER, 1.15)


def sunrise(b):
    b.pair([(4, 51), (8, 24, 28, 12), (15, 25, 11, 39)], "gold", .8)
    b.pair([(14, 27), (26, 9), (21, 23)], b.secondary, .6)
    b.shape([(29, 2.3), (40, 7), (43, 3), (50, 9), (57, 3), (60, 7),
             (71, 2.3), (67, 13), (50, 7, 33, 13)], "gold", .8)
    b.pair([(31, 3.5), (38, 9), (34, 11)], IVORY, 0)
    b.facet(0, 42.5, 7, 6.7, "#f38519")
    for a in (128, 143, 158, 202, 217, 232):
        b.stamp(a, [(-2.7, 1), (0, 5), (2.7, 1), (0, -3)], "gold", .6)
    b.stamp(180, [(-16, 0), (0, 4), (16, 0), (9, -3), (0, -6), (-9, -3)], "gold")
    b.facet(180, 43, 6, 5.8, "#d95122")
    b.shine(48, 5, 3.5)


def tide(b):
    for a in (45, 135, 225, 315):
        b.stamp(a, [(-15, -6), (-6, 10, 5, 7), (12, 5, 9, 0),
                    (6, -3, 3, 1), (9, 6, 0, 3), (-7, -4, -15, -6)])
        b.stamp(a, [(-14, -5), (-4, 12, 7, 6), (2, 8, -14, -5)], b.light, 0)
        b.bead(a + 15, 46, 1.5)
    b.shape([(34, 93), (50, 79, 66, 93), (50, 102, 34, 93)], b.secondary, .75)
    b.bead(180, 42.3, 5, b.dark)
    b.bead(180, 42.3, 2.7, "jade")
    b.facet(0, 44, 4.7, 4.7)


def thorn(b):
    for direction in (1, -1):
        for angle in (24, 59, 81, 116, 137, 155):
            a = angle * direction
            b.stamp(a, [(direction * -9, -2), (direction * 4, 4), (direction * 3, 0),
                        (direction * 9, -5), (0, -1)], b.name, .5)
    for a, s in ((-43, 6.5), (43, 6.5), (180, 6.1)):
        x, y = radial(a, 44 if a != 180 else 41.1)
        for i in range(5):
            t = i * 1.257
            b.pearl(x + s*.62*cos(t), y + s*.62*sin(t), .55*s, b.primary)
        b.pearl(x, y, .57*s, b.dark)
        b.pearl(x-.6, y, .31*s, b.secondary)
    b.facet(0, 44, 3.4, 4.7)


def star(b):
    for a in (-54, 126):
        b.stamp(a, [(-18, -6), (2, 6, 13, 1), (8, 6, -13, 0)], "silver", .4)
        b.bead(a, 46, 5.2)
        b.shine(*radial(a, 46, -1), 3.5)
    for a in (28, 87, 159, 206, 257):
        b.bead(a, 44, 1.4)
    for a in (47, 222):
        b.facet(a, 44, 4.5, 7.2)
        b.shine(*radial(a, 44), 3.6)
    b.facet(0, 44, 2.9, 4.4)
    b.bead(180, 44, 3.7, "jade")


def jade(b):
    for a in range(0, 360, 30):
        b.stamp(a, [(-1.2, 3), (1.5, 3), (1, 0), (1.4, -3), (-1.1, -3)],
                b.secondary, .5)
    for a in (-132, 48):
        b.feather(a, 1, 8, 8)
        b.feather(a - 6, -1, 13, 5, "jade")
        b.feather(a - 9, 1, 12, 1, "jade", 39)
        b.feather(a + 16, 1, 9, .5)
        b.bead(a, 44, 2.8)
    b.facet(180, 44, 4.6, 4.6)


def ember(b):
    for a in range(0, 360, 30):
        b.stamp(a, [(-9.7, 2.9), (9.7, 2.9), (7, -2.2), (-7, -2.2)], "onyx", .6)
        b.stamp(a, [(-5, 1.6), (5, 1.6), (3.4, -.7), (-3.4, -.7)], b.name, .2)
    b.pair([(38, 94), (13, 93, 5, 63), (16, 78), (9, 55), (25, 84), (24, 72)], b.name, .9)
    b.pair([(31, 91), (16, 85, 12, 74), (21, 85), (19, 75)], b.secondary, 0)
    b.facet(0, 44, 5, 4.5)
    b.stamp(180, [(-9, 1), (-6, 4), (6, 4), (9, 1), (5, -6), (-5, -6)], "onyx")
    b.facet(180, 43, 5, 5)
    b.shine(49, 92, 3)


def frost(b):
    for sign in (-1, 1):
        for k in range(4):
            b.feather((61 + k * 9) * sign, -sign, 12, 7 - k * 1.6, "silver" if k % 2 else b.name)
        b.facet(sign * 134, 44, 4.8, 8)
        b.facet(sign * 153, 44, 3, 5.6)
    b.facet(0, 43, 4.5, 6)
    for a in range(0, 360, 60):
        b.shape([(x, y + 41) for x, y in local(
            a, 0, [(0, 7), (-1.7, 3.6), (0, -.3), (1.7, 3.6)])], b.secondary, .4)
    b.bead(180, 41, 2.4, "blue")


def storm(b):
    for a in (45, 135, 225, 315):
        b.stamp(a, [(-17, -4), (1, 7), (0, 2), (14, -1), (-6, -3),
                    (-5, 2)], "gold")
        b.stamp(a, [(-13, -2.6), (0, 6), (-1, 4)], IVORY, 0)
    for a in (-90, 90):
        b.facet(a, 43, 4, 5)
    b.facet(0, 44, 3.5, 4)
    b.stamp(180, [(-11, -4), (0, -7), (11, -4), (7, 3), (-7, 3)], b.name)
    b.facet(180, 42, 5.6, 6, GOLD_TINT)


def honey(b):
    for a in (36, 48, 60, 120, 132, 144, -36, -48, -60, -120, -132, -144):
        base = 46 if a % 24 == 0 else 43
        cell = [(-4, -2.4), (0, -4.8), (4, -2.4), (4, 2.4), (0, 4.8), (-4, 2.4)]
        b.stamp(a, cell, "gold", .8, base)
        b.stamp(a, [(x * .67, y * .67) for x, y in cell], b.primary, .4, base)
    b.pair([(50, 9), (32, -1, 35, 7), (37, 14, 50, 9)], "silver", .7)
    b.bead(0, 41, 5, "gold")
    b.line([(46, 8), (54, 8)], 1.8, b.shade)
    b.stamp(180, [(0, 4), (11, 4, 0, -7), (-11, 4, 0, 4)])
    b.shine(48, 92, 2.5)


def moon(b):
    for sign in (-1, 1):
        b.arc(104 * sign, 163 * sign, 47.7, SILVER, .9)
        b.arc(108 * sign, 161 * sign, 41, SILVER, .9)
        for a in (54, 134, 153):
            b.shine(*radial(a * sign, 44), 4.4 if a != 153 else 2.2)
    b.shape([(55, 2), (42, 1, 42, 10), (44, 20, 57, 14), (44, 13, 55, 2)], b.name, .8)
    b.shine(54, 8, 4)
    b.facet(180, 42, 5, 6.2)
    b.pair([(31, 86), (44, 98), (46, 91)], "silver", .75)


def orchid(b):
    for a in (125, -125, -40, 40):
        for j in (-1, 1):
            b.feather(a, j, 11, 3)
            b.feather(a, j, 6, 7, b.secondary)
        b.facet(a, 46, 3.3, 6)
        b.bead(a, 42, 2.6, "gold")
    b.facet(0, 44, 5, 4.8)
    b.facet(180, 43, 6, 5.3)
    for a in (-90, 90):
        b.bead(a, 44, 2, b.light)


def reef(b):
    for sign in (-1, 1):
        for a in (36, 48, 57, 80):
            b.bead(a * sign, 44, 2.2 if a != 48 else 4.3, "jade")
        for arc in (118, 142):
            coral = [(-11, -2), (-9, 1), (-4, 2), (-6, 7), (-2, 6), (0, 1),
                     (5, 0), (5, 5), (8, 5), (8, 0), (11, -4), (1, -2), (-5, -1)]
            b.stamp(arc * sign, [(x * sign, y) for x, y in coral], b.primary, .5, 43)
    for i in (-2, 2, -1, 1, 0):
        b.shape([(50, 97), (44+i*4, 87, 50+i*6, 84+abs(i)*2),
                 (56+i*4, 87, 50, 97)], b.name, .5)
    b.bead(180, 45, 3.2, "jade")
    b.bead(0, 44, 3.5, "jade")


def sculk(b):
    for a in range(0, 360, 9):
        b.stamp(a, [(-1.7, 2), (1.7, 2), (1, -2), (-1, -2)],
                b.secondary if a % 27 == 0 else b.shade, .4)
    b.pair([(16, 32), (6, 28), (6, 22), (11, 16), (12, 22), (17, 22),
            (16, 15), (20, 10), (24, 20)], b.dark, 1)
    b.pair([(13, 28), (8, 24), (10, 19), (11, 24)], b.secondary, 0)
    for a in (120, 135, 150, -120, -135, -150):
        b.facet(a, 44, 4, 5)
    b.stamp(180, [(-14, 0), (-5, 4), (5, 4), (14, 0), (0, -7)], b.shade)
    b.facet(180, 43, 6.2, 5.4, "#19bd9d")
    b.bead(180, 43, 2, b.secondary)


def dusk(b):
    for a in (46, 85, -46, -85):
        b.shine(*radial(a, 44), 3)
    b.pair([(7, 64), (24, 92, 48, 89), (19, 103, 7, 64)], b.name, 1)
    b.pair([(15, 57), (23, 72, 39, 90), (12, 78, 15, 57)], b.name, .9)
    b.pair([(16, 78), (24, 87, 39, 91), (26, 92, 16, 78)], b.secondary, 0)
    b.bead(0, 39.7, 8.2, "gold")
    for y, w in ((9, 14), (12, 10), (15, 6)):
        b.line([(50 - w, y), (50 + w, y)], 1.7, b.dark)
    b.facet(180, 44, 6, 5.2, GOLD_TINT)


def obsidian(b):
    for sign in (-1, 1):
        for a in (30, 48, 66, 84, 102, 120, 138):
            b.stamp(sign * a, [(-8, 0), (0, 7 if a in (48, 120, 138) else 4),
                               (8, 0), (0, -5)], "onyx")
            b.stamp(sign * a, [(-7, 0), (0, 2), (7, 0), (0, -3)], b.name, .3)
    b.pair([(17, 26), (6, 25, 9, 18), (17, 23, 26, 15)], "silver", .9)
    b.pair([(42, 94), (31, 89), (37, 89), (28, 77), (48, 86)], "onyx", .8)
    b.stamp(180, [(-10, -3), (0, -8), (10, -3), (4, 4), (-4, 4)], "onyx")
    b.pair([(41, 88), (47, 89), (47, 92)], b.secondary, .55)
    b.facet(0, 43, 6, 5.6)
    b.facet(180, 43, 2, 4)


def aurora(b):
    for sign in (-1, 1):
        for i in range(4):
            b.feather((69 + i * 9) * sign, -sign, 11, 8 - i * 1.6,
                      ("jade", b.name, "blue", "silver")[i], 42)
        b.facet(62 * sign, 44, 3.5, 5)
        for i in range(3):
            b.feather((163 - 8 * i) * sign, sign, 13, 4 + i,
                      ("blue", "jade", b.name)[i], 42)
    for a in (-19, 19, -33, 33, -117, 117):
        b.shine(*radial(a, 44), 3)
    b.facet(0, 43, 5.5, 5.6, "#57c2ff")
    b.facet(180, 42.6, 7, 6, "#62efa6")
    b.shine(49, 90, 3)


AUTHORS = {"default": plain, "sunrise": sunrise, "tide": tide, "thorn": thorn, "pearl": star,
           "jade": jade, "ember": ember, "frost": frost, "storm": storm, "honey": honey,
           "moon": moon, "orchid": orchid, "reef": reef, "sculk": sculk, "dusk": dusk,
           "obsidian": obsidian, "aurora": aurora}


def build():
    frames = re.findall(r'new Frame\("(\w+)", "([^"]+)", 0x(\w+), 0x(\w+)\)',
                        CATALOG.read_text(encoding="utf8"))
    if set(f[0] for f in frames) != set(AUTHORS) or len(frames) > 20:
        raise ValueError("Frame catalogue changed. Update artists and atlas layout.")
    atlas = Image.new("RGBA", (1024, 1024))
    for index, (key, title, primary, secondary) in enumerate(frames):
        b = Bezel(key, primary, secondary)
        AUTHORS[key](b)
        # One transparent pixel on every side prevents bilinear sampling of adjacent frames.
        for cell, band in ((194, 0), (92, 776), (40, 960), (24, 1000)):
            tile = cell - 2
            resized = b.image.resize((tile, tile), Image.Resampling.LANCZOS)
            columns = atlas.width // cell
            atlas.paste(resized, (index % columns * cell + 1, band + index // columns * cell + 1))
    return atlas, frames


def preview(atlas, frames):
    family = next((p for p in ("C:/Windows/Fonts/msyh.ttc", "/System/Library/Fonts/PingFang.ttc",
                   "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc") if Path(p).is_file()), None)

    def font(size):
        if family:
            return ImageFont.truetype(family, size)
        return ImageFont.load_default(size)

    sheet = Image.new("RGB", (1180, 1040), "#081824")
    pen = ImageDraw.Draw(sheet)
    pen.text((36, 50), "裂晶峡谷" if family else "Shard Basin", font=font(28), fill=IVORY, anchor="lm")
    pen.text((1144, 50), "肖像框收藏" if family else "Portrait frames",
             font=font(21), fill=SILVER, anchor="rm")
    pen.line((36, 90, 1144, 90), "#967246")
    for i, (key, title, _, _) in enumerate(frames):
        row, col = divmod(i, 6)
        x, y = 128 + 185 * col + (92 if row == 2 else 0), 182 + row * 304
        pen.rectangle((x-89, y-78, x+89, y+213), "#102531")
        x1, y1 = i % 5 * 194 + 1, i // 5 * 194 + 1
        art = atlas.crop((x1, y1, x1+192, y1+192)).resize((164, 164), Image.Resampling.LANCZOS)
        sheet.paste(art, (x-82, y-68), art)
        pen.text((x, y+121), title if family else key, font=font(17), fill=IVORY, anchor="mm")
        small = atlas.crop((i * 40, 960, i * 40 + 40, 1000))
        sheet.paste(small, (x-20, y+153), small)
    return sheet


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--preview", action="store_true")
    options = cli.parse_args()
    atlas, frames = build()
    DEST.parent.mkdir(parents=True, exist_ok=True)
    atlas.save(DEST, optimize=True)
    if options.preview:
        path = ROOT.parent / "target/hub-frames.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        preview(atlas, frames).save(path)
        print(path)


if __name__ == "__main__":
    main()
