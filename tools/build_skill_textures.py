"""Render the MobArena skill sprites at native pixel resolution (Python 3 + Pillow).

Pass an installed Minecraft Java 1.21.4 client JAR, or a copy downloaded from
the official launcher metadata. Only derived skill PNGs belong in the pack.
"""
from __future__ import annotations

import argparse
from functools import lru_cache
import hashlib
import io
import json
from pathlib import Path
from zipfile import ZipFile

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont, ImageOps


ROOT = Path(__file__).resolve().parents[1]
SKILL_DIR = ROOT / "skill-pack/assets/mobarena/textures/item/skill"
CLIENT_SHA1 = "a7e5a6024bfd3cd614625aa05629adf760020304"
SIZE = 32
NEAREST = Image.Resampling.NEAREST

# Panel, shadow, primary, highlight, secondary, hot accent. These palettes
# tint the sampled relief of the materials without blurring their texels.
PALETTES = {
    "skeleton": ("#272627", "#14151a", "#ddcaa1", "#fff1cd", "#8e7361", "#eab44d"),
    "zombie": ("#252c23", "#131915", "#95b85b", "#d6e892", "#627645", "#f79a69"),
    "creeper": ("#223124", "#101c17", "#80c34b", "#d4f480", "#527d42", "#ffb740"),
    "ender_dragon": ("#2b203b", "#171125", "#bd75eb", "#f1ceff", "#7860ae", "#f9a5df"),
    "wither": ("#202731", "#10141e", "#91a4bc", "#e2eafa", "#586580", "#84e5e4"),
    "elder_guardian": ("#17353a", "#102128", "#61c7b7", "#c1f0d4", "#448889", "#ffb76e"),
    "warden": ("#142d35", "#0c1726", "#43c4c6", "#a6fae5", "#407a91", "#eddaa2"),
}
BASE_TEXTURE = {
    "skeleton": "block/bone_block_side", "zombie": "block/moss_block",
    "creeper": "block/moss_block", "ender_dragon": "block/amethyst_block",
    "wither": "block/polished_blackstone_bricks",
    "elder_guardian": "block/prismarine_bricks", "warden": "block/sculk",
}


def points(coords):
    return [tuple(map(int, entry.split(","))) for entry in coords.split()]


def rgb(value):
    return tuple(bytes.fromhex(value[1:]))


def tint(color, factor):
    return tuple(round(min(255, channel * factor)) for channel in color)


def solid(size, color):
    return Image.new("RGBA", size, color)


def offsets(img, dx, dy):
    result = Image.new(img.mode, img.size)
    result.paste(img, (dx, dy))
    return result


class Artist:
    def __init__(self, archive, hero):
        self.archive = archive
        self.hero = hero
        self.sources = set()
        keys = ("panel", "ink", "main", "hi", "dim", "hot")
        self.colors = dict(zip(keys, map(rgb, PALETTES[hero])))
        self.colors.update(white=(255, 249, 234), night=tint(self.colors["panel"], .68))
        self.panel = self.backplate()
        self.ink = Image.new("RGBA", (SIZE, SIZE))

    def source(self, path):
        self.sources.add(path)
        return read_source(self.archive, path).copy()

    def backplate(self):
        bg = solid((SIZE, SIZE), self.colors["night"])
        texture = self.source(BASE_TEXTURE[self.hero])
        relief = ImageOps.grayscale(texture.crop((0, 0, 16, 16))).resize((32, 32), NEAREST)
        dark = tint(self.colors["panel"], .6)
        light = tint(self.colors["panel"], 1.50)
        bg.alpha_composite(ImageOps.colorize(relief, dark, light).convert("RGBA"))
        # Polish the common bevel with deepslate grain. Keep the colored panel
        # unobstructed underneath the art so the silhouette survives downscaling.
        deepslate = self.source("block/polished_deepslate").convert("L")
        trim = ImageOps.colorize(ImageOps.autocontrast(deepslate), self.colors["panel"],
                                 tint(self.colors["dim"], .82)).resize((32, 32), NEAREST)
        border = Image.new("L", (32, 32))
        brush = ImageDraw.Draw(border)
        brush.rectangle((1, 1, 30, 30), outline=255)
        bg.paste(trim, mask=border)
        pencil = ImageDraw.Draw(bg)
        pencil.rectangle((0, 0, 31, 31), outline=tint(self.colors["dim"], .57))
        for x, y in ((1, 1), (27, 1), (1, 27), (27, 27)):
            pencil.rectangle((x, y, x + 2, y + 2), fill=tint(self.colors["dim"], .61))
        return bg

    def material(self, key, material):
        ink = self.colors[key]
        sample = self.source(material or BASE_TEXTURE[self.hero])
        # Block animations are vertical strips. The first still has the full tile.
        width = min(sample.width, sample.height)
        tile = ImageOps.grayscale(sample.crop((0, 0, width, width)))
        tile = ImageOps.autocontrast(tile, cutoff=2)
        tiled = Image.new("L", (SIZE, SIZE))
        for y in range(0, SIZE, width):
            for x in range(0, SIZE, width):
                tiled.paste(tile, (x, y))
        return ImageOps.colorize(tiled, tint(ink, .78), tint(ink, 1.11)).convert("RGBA")

    def fill(self, mask, key, material=None, rim=True):
        tone = self.material(key, material)
        if rim:
            # One-pixel cast shadow and illuminated upper-left bevel for readable
            # depth on materials as different as sculk and sun-bleached bone.
            lower = ImageChops.subtract(mask, offsets(mask, -1, -1))
            upper = ImageChops.subtract(mask, offsets(mask, 1, 1))
            tone.paste(tint(self.colors[key], .68), mask=lower)
            tone.paste(tint(self.colors[key], 1.21), mask=upper)
            outline = mask.filter(ImageFilter.MaxFilter(3))
            self.ink.paste((*self.colors["ink"], 255), mask=outline)
        self.ink.paste(tone, mask=mask)

    def poly(self, coords, key="main", material=None, rim=True):
        mask = Image.new("L", (SIZE, SIZE))
        ImageDraw.Draw(mask).polygon(points(coords), fill=255)
        self.fill(mask, key, material, rim)

    def stroke(self, coords, key="hi", width=2, outline=False):
        mask = Image.new("L", (SIZE, SIZE))
        ImageDraw.Draw(mask).line(points(coords), fill=255, width=width)
        if outline:
            self.ink.paste((*self.colors["ink"], 255), mask=mask.filter(ImageFilter.MaxFilter(3)))
        self.ink.paste((*self.colors[key], 255), mask=mask)

    def spark(self, x, y, radius=2, key="hot"):
        brush = ImageDraw.Draw(self.ink)
        brush.line((x - radius, y, x + radius, y), fill=self.colors[key])
        brush.line((x, y - radius, x, y + radius), fill=self.colors[key])
        brush.point((x, y), fill=self.colors["white"])

    def sprite(self, path, box, crop=None, flip=False, rotate=0, tint_key=None):
        item = self.source(path)
        if crop is not None:
            item = item.crop(crop)
        else:
            item = item.crop(item.getbbox())
        if flip:
            item = ImageOps.mirror(item)
        if rotate:
            item = item.rotate(rotate, NEAREST, expand=True)
            item = item.crop(item.getbbox())
        if tint_key:
            tone = self.colors[tint_key]
            lum = ImageOps.autocontrast(ImageOps.grayscale(item))
            tinted = ImageOps.colorize(lum, tint(tone, .36), tint(tone, 1.20)).convert("RGBA")
            tinted.putalpha(item.getchannel("A"))
            item = tinted
        x, y, w, h = box
        # Resize both up and down while keeping original sprite proportions.
        factor = min(w / item.width, h / item.height)
        item = item.resize((max(1, round(item.width * factor)), max(1, round(item.height * factor))), NEAREST)
        layer = Image.new("RGBA", (SIZE, SIZE))
        layer.alpha_composite(item, (x + (w - item.width) // 2, y + (h - item.height) // 2))
        self.ink.paste((*self.colors["ink"], 255), mask=layer.getchannel("A").filter(ImageFilter.MaxFilter(3)))
        self.ink.alpha_composite(layer)

    def finish(self):
        mask = self.ink.getchannel("A")
        shadow = offsets(mask.filter(ImageFilter.MaxFilter(3)), 0, 1)
        self.panel.paste((*self.colors["night"], 255), mask=shadow)
        self.panel.alpha_composite(self.ink)
        return self.panel


@lru_cache(maxsize=64)
def read_source(archive, path):
    with archive.open(f"assets/minecraft/textures/{path}.png") as handle:
        return Image.open(io.BytesIO(handle.read())).convert("RGBA")


# Each skill has its own deliberately composed 32-pixel silhouette. Coordinates
# are integer grid points; native sprites are transformed only with nearest-neighbour.
def notch(a):
    a.sprite("item/bone", (4, 5, 24, 23))
    a.stroke("17,10 14,13 17,14 12,18", "ink", 3)
    a.stroke("17,10 14,13 16,14", "hot", 1)
    a.spark(7, 10, 2)
    a.spark(23, 23, 2)


def shaft(a):
    a.poly("3,24 9,16 12,16 19,9 16,9 28,3 25,15 24,12 13,21 13,24 6,28 8,23", "main")
    a.stroke("8,22 23,9", "hi", 2)
    a.stroke("4,16 10,12", "hot", 2)
    a.stroke("15,26 21,21", "hot", 2)


def shove(a):
    a.poly("5,6 12,6 16,9 19,14 19,19 15,24 8,27 6,25 12,21 14,17 14,13 10,10", "main")
    a.stroke("5,7 7,25", "dim", 1)
    a.poly("17,11 21,11 24,14 26,14 26,11 30,16 26,21 26,18 21,18", "hot")
    a.stroke("4,14 9,14", "hi", 2)


def draw(a):
    a.sprite("item/bow_pulling_2", (7, 4, 22, 23), tint_key="hi")
    a.stroke("13,8 18,6 24,6", "hot", 1)
    a.stroke("3,18 8,13", "hot", 2)
    a.stroke("3,23 7,19", "hi", 2)
    a.stroke("12,28 17,23", "hot", 2)


def palisade(a):
    a.stroke("3,23 26,23", "hot", 2, True)
    for x, y in ((3, 12), (11, 9), (19, 6)):
        a.poly(f"{x},{y} {x+2},{y+1} {x+3},{y-2} {x+5},{y} {x+5},{y+3} {x+7},{y+10} {x+4},{y+8} {x+2},{y+5}", "hi")
    a.spark(26, 24, 2)


def frenzy(a):
    a.sprite("item/rotten_flesh", (5, 11, 20, 17))
    a.stroke("10,10 9,7 12,5", "hi", 2)
    a.stroke("17,11 20,8 18,5 20,3", "main", 2)
    a.spark(25, 12, 2)


def lunge(a):
    for x, y in ((3, 13), (9, 15), (15, 17)):
        a.poly(f"{x},{y+7} {x+2},{y} {x+9},{y-8} {x+8},{y-3} {x+5},{y+3}", "main")
        a.stroke(f"{x+2},{y+2} {x+7},{y-4}", "hi", 1)
    a.stroke("8,24 13,24 18,21", "hot", 2)


def rend(a):
    a.stroke("3,22 11,17", "hot", 2)
    a.stroke("7,27 15,22", "hi", 2)
    a.poly("6,18 9,11 17,9 21,5 24,5 23,9 27,7 28,9 24,13 28,12 26,16 21,19 16,19 13,22", "main")
    a.poly("4,20 9,14 15,18 11,24 8,25", "dim", "block/warped_wart_block")


def ironhide(a):
    for x, y, size in ((3, 15, 9), (20, 15, 9), (10, 6, 13)):
        a.sprite("entity/zombie/zombie", (x, y, size, size), (8, 8, 16, 16), tint_key="main")
    a.stroke("11,24 15,22 19,24", "hot", 2)
    a.stroke("9,27 15,24 21,27", "hot", 2)


def carrion(a):
    a.poly("4,7 9,5 19,5 26,8 27,13 22,11 20,15 17,10 13,11 11,16 8,11 5,12", "hi")
    a.poly("4,18 9,20 11,16 13,21 17,22 20,16 22,21 27,17 25,24 19,27 11,26 6,23", "main")
    a.spark(16, 16, 2, "hot")


def fuse(a):
    a.sprite("item/gunpowder", (5, 12, 19, 16))
    a.stroke("15,15 18,12 18,8 22,7", "hot", 2, True)
    a.spark(24, 6, 4, "hot")
    a.spark(27, 13, 1, "hi")


def spark(a):
    a.poly("4,24 7,17 11,17 12,12 14,15 21,8 19,14 27,10 22,17 25,17 18,21 12,20 9,26", "hot", "block/magma")
    a.poly("8,21 13,16 15,17 19,14 16,19 12,20", "hi", rim=False)
    a.spark(23, 6, 2, "hot")
    a.spark(26, 21, 2)


def leap(a):
    a.poly("4,22 10,23 8,17 14,21 17,18 17,24 23,24 18,28 9,27", "hot", "block/magma")
    a.poly("12,18 18,12 16,10 21,6 27,4 25,13 22,11 16,19", "main")
    a.stroke("17,16 23,9", "hi", 2)
    a.stroke("7,17 8,13", "hi", 2)


def defuse(a):
    a.poly("5,8 13,7 16,4 20,7 26,8 25,19 21,24 16,28 10,24 6,19", "main", "block/moss_block")
    a.poly("16,8 22,11 21,18 16,23", "dim", rim=False)
    a.stroke("10,18 21,9", "hi", 3)
    a.spark(10, 11, 2, "hot")


def overload(a):
    a.poly("3,12 10,13 7,5 14,9 18,3 20,10 27,7 24,14 29,17 23,19 25,26 18,22 14,29 11,22 5,25 8,18", "hot", "block/tnt_top")
    a.sprite("entity/creeper/creeper", (10, 10, 13, 13), (8, 8, 16, 16))
    a.spark(25, 5, 1, "hi")


def crystal(a):
    a.poly("3,7 9,9 13,14 14,11 16,17 13,23 12,18 9,21 9,16 4,13", "dim", "block/dragon_egg")
    a.poly("16,16 18,11 27,5 25,12 27,11 24,17 22,16 20,20 18,19 16,24 14,21", "main")
    a.stroke("16,19 21,12 26,8", "hi", 1)
    a.spark(7, 24, 2, "hot")


def breath(a):
    a.poly("3,23 12,16 7,16 15,11 12,10 23,7 24,13 17,20 16,17 8,24 10,20", "dim")
    a.sprite("item/amethyst_shard", (15, 4, 14, 15))
    a.stroke("5,26 15,18", "hot", 2)
    a.spark(10, 7, 2)


def landed_jaws(a):
    a.poly("3,10 8,6 12,7 13,4 17,8 21,7 22,9 28,10 27,14 23,14 21,18 20,14 13,14 12,18 10,13 5,15", "main", "block/dragon_egg")
    a.poly("5,17 10,19 14,21 22,20 24,17 26,19 24,23 16,26 10,24 6,21", "dim")
    a.stroke("10,10 14,10", "hot", 2)
    a.stroke("13,13 12,17", "hi", 2)
    a.stroke("23,13 21,17", "hi", 2)


def sweep(a):
    a.poly("3,24 10,13 16,9 28,4 24,11 19,13 23,13 17,19 12,19 14,21 7,25", "main")
    a.stroke("7,22 14,15 24,8", "hi", 2)
    a.stroke("13,23 18,20", "hot", 2)
    a.stroke("17,26 24,20", "hot", 2)


def seam(a):
    a.poly("4,23 13,20 17,22 27,22 24,26 17,27 13,25 6,27", "dim", "block/end_stone")
    a.poly("7,10 12,5 15,6 14,13 10,18 7,16", "main")
    a.poly("17,13 24,8 25,13 20,20 17,19", "hi")
    a.stroke("16,4 17,9 14,13 16,14 13,19", "hot", 2)
    a.spark(24, 5, 2)


def glide(a):
    a.poly("3,22 7,19 13,18 20,18 26,20 28,23 24,26 17,28 10,26 5,25", "dim", "block/dragon_egg")
    a.stroke("5,22 10,24 17,25 24,23 26,21", "main", 2)
    a.poly("10,21 9,17 13,13 13,8 16,11 15,16 19,13 20,5 24,10 23,15 19,20 15,22", "main")
    a.stroke("15,20 17,18 20,17", "hi", 2)
    a.spark(7, 10, 2)


def cloud(a):
    a.stroke("3,25 12,26 20,24 21,21 17,19 11,20 8,18 11,15", "hot", 3, True)
    a.poly("5,16 11,14 13,10 11,4 17,8 19,11 23,6 24,8 23,11 28,12 27,16 21,16 18,19 16,15 13,18 10,19", "main")
    a.stroke("21,12 23,12", "hi", 2)
    a.spark(27, 22, 2)


def armor(a):
    a.sprite("item/bone", (4, 6, 24, 21), tint_key="main")
    a.poly("11,14 14,11 17,13 17,17 15,21 12,19 12,16", "dim", "block/soul_soil")
    a.stroke("15,15 15,20", "hot", 2)
    a.poly("21,20 23,23 23,25 21,27 19,25 19,24", "hot", "block/sculk", False)


def skull(a):
    a.poly("3,25 9,17 6,17 14,11 20,10 19,18 13,22 13,20 7,25", "dim")
    a.sprite("entity/wither/wither", (12, 5, 15, 15), (8, 8, 16, 16), tint_key="main")
    a.stroke("14,11 17,11", "hot", 2)
    a.stroke("21,11 24,11", "hot", 2)
    a.stroke("4,27 10,23", "hot", 1)


def chorus_skull(a):
    for x, y in ((2, 16), (21, 16), (11, 4)):
        a.sprite("entity/wither/wither", (x, y, 10, 10), (8, 8, 16, 16), tint_key="hi")
    a.stroke("7,14 10,10", "hot", 2)
    a.stroke("22,10 26,14", "hot", 2)
    a.stroke("12,25 15,27 19,25", "hot", 2)


def brand(a):
    a.poly("4,13 9,8 14,7 11,12 8,15 12,17 14,21 9,20 4,16", "main")
    a.poly("28,13 23,8 18,7 21,12 24,15 20,17 18,21 23,20 28,16", "main")
    a.poly("15,4 19,10 16,14 18,15 14,22 14,17 12,15 15,11", "hot", "block/sculk")
    a.spark(16, 25, 2)


def ward(a):
    a.poly("4,8 9,5 14,8 16,12 12,16 12,21 15,26 9,23 5,17", "main")
    a.poly("27,8 22,5 17,8 15,12 19,16 19,21 16,26 22,23 26,17", "dim")
    a.stroke("7,10 10,12", "hot", 2)
    a.stroke("24,10 21,12", "hot", 2)
    a.stroke("12,7 16,5 19,7", "hi", 2)


def chorus_break(a):
    a.poly("3,9 9,12 11,6 14,14 12,16 14,19 10,23 6,22", "main")
    a.poly("18,14 20,5 23,12 28,7 26,21 20,24 18,22 21,19 17,18", "hi")
    a.stroke("17,8 15,14 17,17 14,23", "hot", 2)
    a.stroke("4,25 2,26", "hot", 2)
    a.stroke("26,24 29,26", "hot", 2)


def storm(a):
    a.poly("3,11 5,8 11,13 15,4 20,13 26,8 28,10 25,21 20,25 12,25 7,21", "main")
    a.poly("6,13 11,16 15,10 20,16 25,13 23,19 9,19", "dim", rim=False)
    a.stroke("9,22 15,24 23,21", "hot", 2)
    for x, y in ((8, 15), (15, 12), (23, 15)):
        a.spark(x, y, 1, "hot")


def spines(a):
    a.poly("3,13 9,13 6,6 13,10 17,3 19,10 25,7 24,13 29,16 23,19 26,25 19,22 17,28 13,22 7,25 9,19 3,18", "hot", "block/raw_copper_block")
    a.poly("9,13 15,9 21,12 23,18 17,22 11,20 8,17", "main")
    a.stroke("11,15 14,13 18,13", "hi", 2)


def ray(a):
    a.poly("3,16 7,10 13,8 20,12 22,16 17,21 11,22 5,19", "main")
    a.poly("6,16 11,12 16,12 19,16 15,19 10,19", "hi", rim=False)
    a.poly("10,16 13,12 16,14 16,17 13,20", "hot", "block/raw_copper_block")
    a.stroke("15,15 27,6", "hot", 3, True)
    a.stroke("17,14 27,6", "white", 1)
    a.spark(27, 6, 2, "hot")


def reef(a):
    a.poly("3,11 19,6 28,10 12,16", "hi")
    a.poly("3,11 12,15 12,26 3,22", "dim")
    a.poly("12,15 28,10 28,21 12,27", "main")
    a.stroke("13,20 27,15", "dim", 2)
    a.stroke("19,13 19,17", "dim", 2)
    a.stroke("22,18 22,22", "dim", 2)
    a.stroke("5,17 11,20", "ink", 1)
    a.stroke("4,26 8,28", "hot", 2)


def warding_tide(a):
    a.poly("2,10 6,9 9,6 15,9 15,16 11,21 9,23 5,20 2,16", "dim")
    a.poly("14,10 18,9 22,6 28,9 28,17 25,21 21,25 17,22 14,17", "main")
    a.stroke("4,21 8,24 14,25 18,23", "hi", 2)
    a.stroke("19,15 25,15", "hi", 2)
    a.stroke("22,12 22,18", "hi", 2)


def sanctum(a):
    a.stroke("4,18 7,15 15,13 24,14 28,18 26,22 20,25 10,25 4,22 4,18", "main", 3, True)
    a.stroke("6,20 11,22 19,23 25,20", "hi", 2)
    a.poly("7,12 11,8 15,7 20,7 26,11 22,15 17,17 12,16", "hi", "block/sea_lantern")
    a.poly("13,11 16,8 19,10 19,13 16,15 13,13", "hot", "block/raw_copper_block")
    a.stroke("16,10 16,12", "ink", 2)
    a.spark(7, 8, 2)
    a.spark(25, 24, 1)


def vibration(a):
    a.poly("4,8 6,5 8,6 8,12 11,15 11,10 13,9 15,11 14,17 11,20 8,21 6,17", "main")
    a.stroke("16,9 20,11 22,15 21,19 17,22", "hot", 2, True)
    a.stroke("21,5 26,9 28,15 27,21 22,26", "hi", 2, True)


def tap(a):
    a.poly("6,5 10,5 16,9 15,13 12,15 9,13 5,10", "dim")
    a.poly("9,15 13,11 17,11 21,15 21,18 17,21 13,20", "main")
    a.stroke("3,23 9,22 12,25 16,21 20,24 27,22", "hot", 2, True)
    a.stroke("17,23 15,28", "hi", 2)
    a.spark(23, 15, 2)


def listen(a):
    a.poly("4,19 13,14 20,14 28,18 27,23 18,27 10,25 4,23", "dim", "block/sculk_shrieker_top")
    a.stroke("6,20 14,23 19,23 26,19", "hot", 2)
    a.poly("7,20 6,16 8,9 11,6 11,11 10,15 12,20", "main", "block/sculk_sensor_tendril_active")
    a.poly("20,21 20,16 23,12 23,7 26,9 26,15 24,20", "main", "block/sculk_sensor_tendril_active")
    a.spark(16, 15, 2, "hi")


def pursue(a):
    for x, y, w, h in ((4, 17, 8, 11), (14, 5, 9, 11)):
        a.poly(f"{x},{y+3} {x+2},{y} {x+5},{y} {x+w},{y+2} {x+w-1},{y+6} {x+5},{y+7} {x+2},{y+6}", "main")
        a.poly(f"{x+1},{y+8} {x+4},{y+10} {x+4},{y+h} {x},{y+h} {x-1},{y+9}", "hi", rim=False)
    a.stroke("14,26 19,23 22,18", "hot", 2)
    a.spark(26, 13, 2)


def sonic(a):
    a.poly("3,17 9,14 11,14 9,18 15,17 7,24 8,20 3,22", "hot", "block/sculk_catalyst_side_bloom")
    a.stroke("12,10 16,12 19,17 19,20", "main", 3, True)
    a.stroke("16,6 21,9 24,14 25,20", "hi", 3, True)
    a.stroke("22,4 26,7 29,12", "main", 2)
    a.spark(24, 25, 2, "hot")


ART = {
    "skeleton": [notch, shaft, shove, draw, palisade],
    "zombie": [frenzy, lunge, rend, ironhide, carrion],
    "creeper": [fuse, spark, leap, defuse, overload],
    "ender_dragon": [crystal, breath, landed_jaws, sweep, seam, glide, cloud],
    "wither": [armor, skull, chorus_skull, brand, ward, chorus_break, storm],
    "elder_guardian": [spines, ray, reef, warding_tide, sanctum],
    "warden": [vibration, tap, listen, pursue, sonic],
}


def build(client, output, manifest):
    if hashlib.sha1(client.read_bytes()).hexdigest() != CLIENT_SHA1:
        raise ValueError("Expected the official unmodified Minecraft Java 1.21.4 client JAR")
    roster = json.loads((ROOT / "mob-core/src/main/resources/professions.json").read_text())["professions"]
    sources = {}
    with ZipFile(client) as archive:
        for hero, painters in ART.items():
            for painter in painters:
                key = painter.__name__
                if key not in roster[hero]["skills"]:
                    raise ValueError(f"Unknown skill {hero}/{key}")
                artist = Artist(archive, hero)
                painter(artist)
                destination = output / hero / f"{key}.png"
                destination.parent.mkdir(parents=True, exist_ok=True)
                artist.finish().save(destination, optimize=True)
                sources[f"{hero}/{key}"] = sorted(artist.sources)
    manifest.parent.mkdir(parents=True, exist_ok=True)
    manifest.write_text(json.dumps(sources, ensure_ascii=False, indent=2) + "\n")
    print(f"Rendered {len(sources)} icons in {output}")


def contact_sheet(output, font_path):
    catalog = json.loads((ROOT / "mob-core/src/main/resources/professions.json").read_text())["professions"]
    image = Image.new("RGB", (1200, 908), "#141b1a")
    brush = ImageDraw.Draw(image)
    title = ImageFont.truetype(str(font_path), 35)
    text = ImageFont.truetype(str(font_path), 18)
    small = ImageFont.truetype(str(font_path), 15)
    brush.text((30, 16), "生物职业技能图标", font=title, fill="#eff0d9")
    brush.text((1168, 39), "Minecraft Java 1.21.4   /   32 × 32 px",
               anchor="rm", font=text, fill="#a9b4ab")
    cols = [235 + 145 * i for i in range(7)]
    for x, heading in zip(cols, ("被动", "Q", "W", "E", "R", "变招一", "变招二")):
        brush.text((x, 77), heading, font=small, anchor="mm", fill="#a9b4ab")
    for row, (hero, _) in enumerate(ART.items()):
        profession = catalog[hero]
        top = 95 + row * 114
        brush.line((30, top, 1170, top), fill="#35403b")
        accent = PALETTES[hero][2]
        brush.rectangle((31, top + 38, 34, top + 73), fill=accent)
        brush.text((47, top + 54), profession["name"], font=text, anchor="lm", fill="#eff0d9")
        base, variants = [], []
        for key, skill in profession["skills"].items():
            (variants if skill["trigger"] == "variant" else base).append((key, skill))
        for col, (key, skill) in enumerate(sorted(base, key=lambda pair: pair[1]["slot"]) + variants):
            x = cols[col]
            with Image.open(output / hero / f"{key}.png") as icon:
                image.paste(icon.resize((64, 64), NEAREST), (x - 32, top + 12))
            name = skill["name"].split(" · ")[-1]
            if col >= 5:
                name = "QWER"[skill["slot"] - 1] + "′ " + name
            brush.text((x, top + 92), name, font=small, anchor="mm", fill="#e0e9df")
    destination = ROOT / "docs/images/skill-icons.png"
    destination.parent.mkdir(parents=True, exist_ok=True)
    image.save(destination, optimize=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("client", type=Path)
    parser.add_argument("--output", type=Path, default=SKILL_DIR)
    parser.add_argument("--sources", type=Path, default=ROOT / "art/skill-texture-sources.json")
    parser.add_argument("--sheet-font", type=Path, help="CJK font to also render docs/images/skill-icons.png")
    args = parser.parse_args()
    build(args.client, args.output, args.sources)
    if args.sheet_font:
        contact_sheet(args.output, args.sheet_font)
