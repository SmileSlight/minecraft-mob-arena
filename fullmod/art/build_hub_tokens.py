"""Generate two original animated item sprites in the Shard Basin insignia palette."""
from math import cos, pi, sin
from pathlib import Path

from PIL import Image

from build_match_art import Badge, DARK, INK, IVORY, MINT


ITEMS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena/textures/item/hub"
SIDE = 128
FRAMES = 8


def social(b, phase):
    # An enamel speech bubble with the speaker and a smaller guest in a gold frame.
    b.shape([(13, 18), (29, 10), (68, 10), (87, 19), (94, 33), (94, 60),
             (83, 75), (62, 79), (53, 78), (23, 94), (24, 76), (7, 62), (7, 33)], "gold", 3)
    b.shape([(16, 25), (31, 16), (69, 16), (84, 24), (88, 36), (88, 56),
             (79, 69), (54, 72), (31, 83), (33, 71), (13, 57), (13, 34)], "onyx", 1.5)
    b.line([(14, 38), (18, 27), (31, 19), (69, 19), (82, 26)], 1.9, "#5cdbdf")
    b.shape([(18, 54), (21, 43, 33, 43), (44, 43, 52, 58), (27, 61)], "gold")
    b.ring(12, 12, DARK, 33, 37)
    b.ring(9.6, 10, "gold", 33, 37)
    b.shape([(24, 67), (31, 47, 53, 47), (73, 47, 79, 65), (57, 68), (40, 76),
             (42, 68)], "jade", 2.5)
    b.line([(30, 63), (41, 51, 54, 52), (66, 52, 73, 61)], 2.1, MINT)
    b.ring(16, 16, INK, 54, 39)
    b.ring(13.2, 14, "jade", 54, 39)
    b.line([(44, 38), (46, 29, 55, 29)], 2.4, "#fbfff3")
    b.jewel(80, 69, 18, 22, "gold", 2.5)
    b.jewel(80, 69, 13.5, 16.4, "jade", 1)
    b.line([(80, 60), (80, 78)], 5, IVORY)
    b.line([(72, 69), (88, 69)], 5, IVORY)
    b.shine(79, 23, 5 + 2.75 * cos(phase))
    b.shine(20, 67, 4 - 1.75 * cos(phase))


def battle(b, phase):
    # A four-point dial with twin coloured needles. Keep the outline stationary
    # so the extruded sides of the Minecraft generated item stay watertight.
    b.ring(43, 43, DARK)
    b.ring(40.8, 40, "gold")
    b.ring(35.6, 36, "onyx")
    b.ring(31.2, 1.2, "gold")
    for n in range(4):
        t = n * pi / 2
        x, y = cos(t), sin(t)
        b.jewel(50 + x * 39, 50 + y * 39, 8.5, 8.5, "gold", 1.6)
        b.jewel(50 + x * 39, 50 + y * 39, 3.6, 3.6, "jade", .8)
    for n in range(16):
        t = n * pi / 8
        x, y = cos(t), sin(t)
        b.line([(50 + x * 30, 50 + y * 30), (50 + x * 26, 50 + y * 26)], 1.6, IVORY)
    b.shape([(29, 23), (48, 35), (79, 77), (56, 66)], "gold")
    b.shape([(29, 23), (48, 35), (50, 50)], IVORY, 0)
    b.shape([(29, 23), (50, 50), (35, 44)], "gold", 1)
    # The shafts are drawn in opposite directions to suggest the two sides of the map.
    for sign, gem, light in ((1, "red", "#ffb797"), (-1, "blue", "#a4faff")):
        tips = [(50 + sign * x, 50 + sign * y) for x, y in
                ((38, -38), (21, 1), (2, 12), (-11, -2), (-1, -21))]
        b.shape(tips, gem, 2.6)
        b.shape([tips[0], tips[4], (50, 50)], light, 0)
        b.line([tips[0], (50, 50)], 1.75, IVORY)
    b.jewel(50, 50, 16, 16, "gold", 2.7)
    b.jewel(50, 50, 8.9, 8.9, "jade", 1.8)
    b.shine(48, 47, 4.5 + 1.7 * cos(phase))
    b.shine(33 + 7 * sin(phase), 15 - 3.5 * sin(phase), 5 - 1.8 * cos(phase))


def write(name, draw):
    atlas = Image.new("RGBA", (SIDE, SIDE * FRAMES))
    for i in range(FRAMES):
        b = Badge()
        draw(b, i * 2 * pi / FRAMES)
        sprite = b.image.resize((SIDE, SIDE), Image.Resampling.LANCZOS)
        sprite.putalpha(sprite.getchannel("A").point(lambda a: 0 if a < 64 else 255))
        atlas.paste(sprite, (0, i * SIDE))
    atlas.save(ITEMS / (name + ".png"))


if __name__ == "__main__":
    ITEMS.mkdir(parents=True, exist_ok=True)
    write("social", social)
    write("battle", battle)
