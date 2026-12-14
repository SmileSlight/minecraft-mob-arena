"""Build the original Shard Basin lane, role and team insignia (Pillow, NumPy).

Run py -B art/build_match_art.py --preview from fullmod. All coordinates below
are on a 100-unit drafting grid. The last two numbers in a four-number point
are the end of a quadratic curve, the first two are its control point.
"""
import argparse
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageColor, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
ATLAS = ROOT / "src/main/resources/assets/mobarena/textures/gui/match/insignia.png"
SCALE = 5
SIZE = 100 * SCALE
DARK = "#07121e"
NAVY = "#122b3a"
INK = "#081b26"
MINT = "#96fff3"
IVORY = "#fff4cd"
METAL = {
    "gold": ("a5682c", "ffdd84", "fff5b6", "e5ac55", "fff0a6", "9e5923", "f3b258"),
    "silver": ("6a95aa", "b2d5df", "efffff", "679bb3", "cadbe5", "396984", "7a9aaf"),
    "blue": ("285389", "64caff", "cafaff", "298cd7", "76daff", "1a447a", "409de0"),
    "red": ("801c39", "ff7a60", "ffc6a9", "ec5345", "ff9160", "8c2036", "f55851"),
    "jade": ("286579", "63f6eb", "c5fff5", "2cbeb9", "9bfef6", "155276", "4fcbbf"),
    "dim": ("284659", "518596", "78afc2", "36617b", "437082", "1d4255", "4e8195"),
    "onyx": ("0c1a28", "1b475d", "245274", "132c42", "1a4054", "07192b", "234258"),
}


@lru_cache(maxsize=None)
def alloy(name):
    stops = [ImageColor.getrgb("#" + c) for c in METAL[name]]
    y, x = np.mgrid[0:SIZE, 0:SIZE] / SIZE
    # Two polished bands, broad soft key from above and a reflected lower rim.
    t = y * .88 + x * .12 + .09 * (x - .5) ** 2
    ramp = np.stack([np.interp(t, [0, .18, .32, .52, .635, .89, 1], component)
                     for component in zip(*stops)], axis=-1)
    return Image.fromarray(np.uint8(ramp)).convert("RGBA")


def mirrored(points):
    return [tuple(100 - x if i % 2 == 0 else x for i, x in enumerate(p)) for p in points]


def path(points):
    x, y = points[0]
    output = [(x, y)]
    for p in points[1:]:
        if len(p) == 4:
            a, b, s, t = p
            for j in range(1, 25):
                w = j / 24
                k = 1 - w
                output.append((k*k*x + 2*w*k*a + w*w*s, k*k*y + 2*w*k*b + w*w*t))
            x, y = s, t
        else:
            x, y = p
            output.append(p)
    return [(round(x * SCALE), round(y * SCALE)) for x, y in output]


class Badge:
    def __init__(self):
        self.image = Image.new("RGBA", (SIZE, SIZE))
        self.pen = ImageDraw.Draw(self.image)

    def layer(self, color, mask):
        if color in METAL:
            self.image.paste(alloy(color), (0, 0), mask)
            # The polished bevel catches a single key light from upper left.
            for direction, tone, opacity in ((-1, INK, .34), (1, "#fff9ea", .65)):
                offset = round(direction * SCALE * 1.45)
                inner = ImageChops.offset(mask, offset, offset)
                rim = ImageChops.subtract(mask, inner, scale=1 / opacity)
                self.image.paste(tone, (0, 0, SIZE, SIZE), rim)
        else:
            self.image.paste(ImageColor.getrgb(color), (0, 0, SIZE, SIZE), mask)

    def line(self, points, width, color):
        self.pen.line(path(points), color, max(1, round(width * SCALE)), joint="curve")

    def shape(self, points, fill="gold", edge=2):
        trace = path(points)
        mask = Image.new("L", (SIZE, SIZE))
        pen = ImageDraw.Draw(mask)
        pen.polygon(trace, 255)
        if edge:
            outline = trace + trace[:1]
            self.pen.line(outline, DARK, round(edge * SCALE * 2), joint="curve")
        self.layer(fill, mask)

    def pair(self, points, fill="gold", edge=2):
        self.shape(points, fill, edge)
        self.shape(mirrored(points), fill, edge)

    def ring(self, radius, width, fill, x=50, y=50):
        mask = Image.new("L", (SIZE, SIZE))
        pen = ImageDraw.Draw(mask)
        pen.ellipse(tuple(round(q * SCALE) for q in (x - radius, y - radius, x + radius, y + radius)),
                    outline=255, width=round(width * SCALE))
        self.layer(fill, mask)

    def jewel(self, x, y, a, b, color="jade", edge=1.6):
        top, right, base, left = (x, y - b), (x + a, y), (x, y + b), (x - a, y)
        center = (x - a * .14, y - b * .16)
        self.shape([top, right, base, left], color, edge)
        self.shape([top, left, center], {"gold": IVORY, "red": "#ffcdad"}.get(color, "#d9fffb"), 0)
        self.shape([right, base, center], {"gold": "#b96e26", "red": "#aa1930",
                                         "blue": "#1371bc"}.get(color, "#087381"), 0)

    def shine(self, x, y, radius=4.5):
        self.shape([(x, y - radius), (x + 1, y - 1), (x + radius, y), (x + 1, y + 1),
                    (x, y + radius), (x - 1, y + 1), (x - radius, y), (x - 1, y - 1)], IVORY, 0)


def lane(b, code):
    upper = [(9, 76), (9, 22), (22, 9), (76, 9), (61, 24), (30, 24), (24, 30), (24, 61)]
    lower = [(100 - x, 100 - y) for x, y in upper]
    cross = [(22, 63), (62, 23), (78, 22), (77, 38), (37, 78), (22, 78)]
    for key, segment in (("top", upper), ("bot", lower), ("mid", cross)):
        if key != code:
            b.shape(segment, "dim")
    if code == "mid":
        b.shape([(14, 67), (65, 16), (85, 15), (84, 35), (33, 86), (14, 86)])
        b.line([(17, 68), (67, 18), (82, 18)], 2, IVORY)
    else:
        b.shape(upper if code == "top" else lower)
        b.line([(11, 68), (11, 23), (23, 11), (70, 11)] if code == "top" else
               [(31, 78), (69, 78), (78, 69), (78, 31)], 2, IVORY)
    corner = {"top": (21, 21), "mid": (50, 50), "bot": (79, 79)}[code]
    b.jewel(*corner, 11, 11)


def jungle(b):
    b.pair([(6, 18), (26, 23, 48, 50), (52, 73), (34, 64, 32, 62),
            (31, 40, 6, 18)])
    b.shape([(50, 5), (65, 29), (50, 70), (35, 29)])
    b.shape([(50, 7), (50, 61), (39, 29)], IVORY, 0)
    b.pair([(10, 51), (36, 55, 51, 75), (50, 94), (20, 77, 10, 51)])
    b.jewel(50, 68, 12, 20)


def support(b):
    b.pair([(5, 20), (39, 27), (48, 55), (22, 44)])
    b.pair([(15, 47), (44, 57), (42, 72), (28, 65)])
    b.shape([(50, 32), (63, 51), (50, 93), (37, 51)])
    b.jewel(50, 28, 16, 21)
    b.jewel(50, 59, 6, 11, "gold", 1)


def auto(b):
    # Two opposed angular comets around the unassigned centre point.
    comet = [(8, 56), (8, 36), (32, 12), (57, 12), (55, 5), (83, 19), (57, 37),
             (58, 26), (38, 26), (23, 41), (23, 54), (16, 63)]
    b.shape(comet)
    b.shape([(100 - x, 100 - y) for x, y in comet])
    b.jewel(50, 50, 15, 15)


def fighter(b):
    b.pair([(21, 74), (38, 57), (44, 63), (25, 87), (17, 84), (14, 78)], "silver")
    b.pair([(8, 8), (29, 13), (71, 59), (60, 71), (13, 29)])
    b.pair([(9, 9), (65, 65), (62, 68), (16, 27)], IVORY, 0)
    b.pair([(84, 51), (91, 59), (59, 91), (51, 84)])
    b.jewel(50, 48, 10, 12)


def tank(b):
    b.shape([(50, 6), (90, 21), (88, 63, 50, 94), (12, 63, 10, 21)])
    b.shape([(50, 19), (78, 29), (74, 60, 50, 78), (26, 60, 22, 29)], "onyx", 1)
    b.pair([(16, 20), (35, 13), (50, 7), (50, 16)], IVORY, 0)
    b.jewel(50, 45, 19, 26, "gold")
    b.jewel(50, 44, 10, 15)


def mage(b):
    b.pair([(10, 16), (18, 49, 43, 58), (50, 79), (1, 58, 10, 16)])
    b.shape([(49, 49), (65, 68), (50, 94), (35, 68)])
    b.jewel(50, 35, 21, 30)
    b.jewel(50, 69, 6, 10, "gold")
    b.pair([(14, 73), (31, 78), (38, 91), (23, 85)], "silver", 1)


def assassin(b):
    b.shape([(12, 77), (32, 55), (38, 61), (21, 90), (10, 89)], "silver")
    b.shape([(31, 45), (50, 12, 92, 9), (60, 30, 58, 48), (80, 38),
             (67, 63, 43, 67)])
    b.shape([(34, 46), (47, 20, 82, 13), (55, 26, 47, 50)], IVORY, 0)
    b.shape([(12, 35), (35, 40), (61, 66), (67, 91), (52, 76), (44, 75),
             (24, 55), (22, 47)])
    b.jewel(37, 60, 11, 12)


def marksman(b):
    b.line([(10, 13), (24, 76), (87, 90)], 4, "#c5def3")
    b.shape([(9, 10), (44, 13, 61, 28), (88, 54, 90, 91), (79, 78),
             (60, 40, 20, 21)])
    b.shape([(14, 76), (56, 34), (48, 24), (93, 7), (77, 51), (67, 42),
             (25, 86), (10, 91)])
    b.shape([(89, 11), (56, 26), (67, 34)], IVORY, 0)
    b.jewel(38, 63, 10, 10)


def enchanter(b):
    b.pair([(6, 33), (36, 36, 49, 63), (50, 78), (15, 76, 6, 33)])
    b.pair([(8, 68), (32, 76), (49, 88), (21, 88)], "silver", 1.5)
    b.shape([(50, 6), (70, 38), (50, 82), (30, 38)], "jade")
    b.shape([(45, 22), (55, 22), (55, 33), (66, 33), (66, 43),
             (55, 43), (55, 55), (45, 55), (45, 43), (34, 43), (34, 33), (45, 33)], IVORY, 1)
    b.jewel(50, 78, 9, 14, "gold")


def bot_ai(b):
    b.pair([(6, 30), (20, 40), (22, 71), (6, 60)], "silver")
    b.shape([(18, 23), (50, 11), (82, 23), (81, 68), (63, 86), (37, 86), (19, 68)], "silver")
    b.shape([(24, 35), (76, 35), (73, 59), (61, 67), (39, 67), (27, 59)], INK)
    b.pair([(29, 42), (45, 46), (45, 56), (33, 54)], MINT, 0)
    b.line([(39, 76), (61, 76)], 5, NAVY)
    b.jewel(50, 19, 15, 14, "gold")


def human(b):
    b.shape([(8, 83), (15, 65), (36, 53), (64, 53), (85, 65), (92, 83), (50, 91)])
    b.shape([(32, 63), (50, 77), (68, 63), (64, 84), (50, 90), (36, 84)], NAVY, 0)
    b.shape([(50, 6), (77, 8, 72, 39), (67, 63, 50, 65), (33, 63, 28, 39),
             (23, 8, 50, 6)], "silver", 3)
    b.shape([(27, 36), (21, 17, 38, 12), (41, 4), (78, 4, 73, 41),
             (64, 27), (59, 32), (37, 24), (28, 44)], "onyx", 1.6)
    b.shape([(31, 24), (42, 8, 61, 13), (43, 14, 31, 24)], "silver", 0)
    b.jewel(50, 76, 10, 13, "gold")


def rank(b, level):
    accent = ("jade", "blue", "red")[level - 1]
    # Chevron count remains meaningful with colour perception differences.
    for i in range(level):
        row = 52 - 18 * i + (level - 1) * 5
        width = 35 + i * 3
        b.shape([(50, row), (50 + width, row + 20), (50 + width - 2, row + 35),
                 (50, row + 17), (52 - width, row + 35), (50 - width, row + 20)],
                "gold" if i else accent, 1.6)
    b.jewel(50, 52 - 18 * (level - 1) + (level - 1) * 5 - 5,
            21 - level * 3, 26 - level * 4, accent)


def ban(b):
    b.ring(45, 18, DARK)
    b.ring(42, 12, "red")
    b.shape([(16, 25), (25, 16), (84, 75), (75, 84)], "red", 0)
    b.line([(25, 18), (78, 71)], 1.6, "#ffbdaa")


def pick(b):
    b.pair([(7, 50), (50, 6), (50, 22), (23, 50), (50, 78), (50, 94)])
    b.jewel(50, 50, 21, 23)


def ready(b):
    b.shape([(6, 51), (19, 38), (39, 58), (83, 14), (95, 28), (39, 85)], "jade", 3)
    b.line([(9, 51), (19, 41), (39, 61), (83, 17)], 2.3, "#d6ffef")


def lock(b):
    b.ring(27, 16, DARK, 50, 35)
    b.ring(25, 11, "silver", 50, 35)
    b.shape([(15, 45), (25, 36), (75, 36), (85, 45), (85, 81), (75, 90),
             (25, 90), (15, 81)])
    b.jewel(50, 62, 15, 18, "onyx")
    b.jewel(50, 60, 6, 10)


def crest(b, color):
    # The two crystal banners share material, but not their silhouette.
    if color == "blue":
        b.pair([(7, 16), (33, 28), (45, 62), (14, 50)], color)
        b.pair([(14, 56), (41, 66), (46, 83), (22, 71)], "silver")
    else:
        b.pair([(9, 9), (40, 38), (45, 66), (20, 48)], color)
        b.pair([(8, 46), (41, 63), (47, 87), (18, 68)], "gold")
    b.jewel(50, 49, 26, 44, "gold" if color == "red" else "silver")
    b.jewel(50, 46, 17, 32, color)
    b.shine(46, 29)


def rim(b, accent):
    b.ring(48.5, 7.5, DARK)
    b.ring(47, 4.7, accent)
    if accent == "dim":
        return
    b.ring(47, 1, "#f5eccc")
    b.pair([(1, 50), (8, 38), (8, 62)], accent, .7)
    b.jewel(50, 92, 7, 6, accent, 1)
    b.shine(22, 15, 4)


def build():
    # Row order matches the glyph indices in client/MatchArt.java.
    entries = [
        ("top", lane, "top"), ("jungle", jungle), ("mid", lane, "mid"), ("bot", lane, "bot"),
        ("support", support), ("auto", auto),
        ("fighter", fighter), ("tank", tank), ("mage", mage),
        ("assassin", assassin), ("marksman", marksman), ("enchanter", enchanter),
        ("bot_ai", bot_ai), ("human", human),
        ("easy", rank, 1), ("normal", rank, 2), ("hard", rank, 3),
        ("ban", ban), ("pick", pick), ("ready", ready), ("lock", lock),
        ("blue", crest, "blue"), ("red", crest, "red"),
        ("ring_gold", rim, "gold"), ("ring_blue", rim, "blue"),
        ("ring_red", rim, "red"), ("ring_idle", rim, "dim")
    ]
    atlas = Image.new("RGBA", (1024, 1024))
    keys = []
    for index, (name, draw_icon, *args) in enumerate(entries):
        badge = Badge()
        draw_icon(badge, *args)
        keys.append(name)
        for tile, base in ((160, 0), (64, 800), (32, 928), (16, 960)):
            image = badge.image.resize((tile, tile), Image.Resampling.LANCZOS)
            columns = atlas.width // tile
            atlas.paste(image, (index % columns * tile, base + index // columns * tile))
    return atlas, keys


def preview(atlas, keys):
    chinese = next((Path(name) for name in ("C:/Windows/Fonts/msyh.ttc",
                   "/System/Library/Fonts/PingFang.ttc", "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc")
                   if Path(name).is_file()), None)

    def font(size):
        if chinese:
            return ImageFont.truetype(str(chinese), size)
        return ImageFont.load_default(size)

    names = ("上路 打野 中路 下路 辅助 补位 战士 坦克 法师 刺客 射手 辅助 "
             "人机 玩家 简单 普通 困难 禁用 选择 已准备 锁定 蓝方 红方 选中 蓝方 红方 默认").split()
    sheet = Image.new("RGB", (1140, 882), "#091821")
    pen = ImageDraw.Draw(sheet)
    title, subtitle = (("裂晶峡谷", "对局徽章") if chinese else ("Shard Basin", "Draft emblems"))
    pen.text((38, 50), title, font=font(27), anchor="lm", fill=IVORY)
    pen.text((1102, 50), subtitle, font=font(19), anchor="rm", fill="#a9cbd3")
    pen.line((39, 91, 1101, 91), "#ac8752")
    rows = [("分路", "Lane", 6), ("职业", "Role", 6), ("人机模式", "AI mode", 5),
            ("禁选与阵营", "Draft", 6), ("肖像框", "Portrait", 4)]
    index = 0
    for row, (name, en, length) in enumerate(rows):
        y = 100 + row * 150
        pen.rectangle((39, y, 1101, y + 142), "#112a37")
        pen.rectangle((39, y, 192, y + 142), "#10232f")
        pen.text((61, y + 49), f"0{row + 1}", font=font(15), anchor="lm", fill="#7dbbbf")
        pen.text((61, y + 81), name if chinese else en, font=font(18), anchor="lm", fill="#f0d497")
        for col in range(length):
            x = round(192 + (col + .5) * 909 / length)
            sx, sy = index % 6 * 160, index // 6 * 160
            image = atlas.crop((sx, sy, sx + 160, sy + 160)).resize((94, 94), Image.Resampling.LANCZOS)
            sheet.paste(image, (x - 47, y + 10), image)
            pen.text((x, y + 117), names[index] if chinese else keys[index], font=font(16),
                     anchor="mm", fill="#bacfd6")
            index += 1
    return sheet


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--preview", action="store_true")
    args = parser.parse_args()
    atlas, keys = build()
    ATLAS.parent.mkdir(parents=True, exist_ok=True)
    atlas.save(ATLAS, optimize=True)
    if args.preview:
        path = ROOT.parent / "target/draft-icons.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        preview(atlas, keys).save(path)
        print(path)


if __name__ == "__main__":
    main()
