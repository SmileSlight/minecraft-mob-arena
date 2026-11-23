"""Vanilla XP bar sprites and the operator's gilded advancement insignia."""
from skill_hud import png


def bar_rows(filled):
    # Native GUI sprites are 182x5. A thin brass rail and ten tick marks retain legibility at 1x.
    palette = (("443119", "e8bf67", "ffd982", "b48942", "372919") if filled
               else ("382f27", "63533b", "24242b", "302a2a", "332b25"))
    rows = []
    for y, band in enumerate(palette):
        row = bytearray()
        for x in range(182):
            color = band
            if 0 < y < 4 and x in (0, 181):
                color = "85663d"
            elif y == 1 and x > 0 and x % 18 == 0:
                color = "957b50"
            row.extend(bytes.fromhex(color + "ff"))
        rows.append(row)
    return rows


def bar_sprite(filled):
    return png(bar_rows(filled))


def insignia():
    pattern = [
        "................",
        ".......GG.......",
        "......GhhG......",
        ".....GggghG.....",
        "....GtggggtG....",
        "...GtttddtttG...",
        "..GtttdhhdtgtG..",
        ".GgttdhGGhdtggG.",
        ".GgtdhGttGhdtgG.",
        "..GggGthhtGggG..",
        "...GgtthhttgG...",
        "....GgtggtgG....",
        ".....GggggG.....",
        "......GggG......",
        ".......GG.......",
        "................",
    ]
    palette = {".": "00000000", "G": "765132ff", "h": "ffe3a2ff", "g": "d3a255ff",
               "t": "286e70ff", "d": "193841ff"}
    rows = []
    for line in pattern:
        row = b"".join(bytes.fromhex(palette[pixel]) * 2 for pixel in line)
        rows.extend([row, row])
    return png(rows)


def add_progression_art(entries, encode):
    hud = "assets/minecraft/textures/gui/sprites/hud/experience_bar_"
    entries[hud + "background.png"] = bar_sprite(False)
    entries[hud + "progress.png"] = bar_sprite(True)
    path = "hud/level_token"
    entries["assets/mobarena/textures/item/" + path + ".png"] = insignia()
    entries["assets/mobarena/models/item/" + path + ".json"] = encode({
        "parent": "minecraft:item/generated", "textures": {"layer0": "mobarena:item/" + path}})
    entries["assets/mobarena/items/" + path + ".json"] = encode({
        "model": {"type": "minecraft:model", "model": "mobarena:item/" + path}})
