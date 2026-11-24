"""Build the personal combat HUD for the unmodified Java 1.21.11 client."""
from skill_hud import DIGITS, png
from progression_art import bar_rows
from status_art import shield_glyphs, status_assets

PANEL = 81
STEPS = 40
# Matching codepoints in CombatHudFont. Colours are authored in the texture, not chat formatting.
PALETTES = (
    ((55, 224, 153), (19, 145, 96)),   # health
    ((72, 183, 252), (30, 105, 199)),   # mana
    ((255, 122, 74), (198, 67, 43)),    # rage
    ((255, 215, 95), (193, 145, 39)),   # energy
    ((218, 168, 113), (153, 100, 65)),  # food when no profession is equipped
)


def panel_rows(count, palette):
    filled = round(count * (PANEL - 4) / STEPS)
    for y in range(9):
        row = bytearray()
        for x in range(PANEL):
            if x in (0, PANEL - 1) or y in (0, 8):
                color = (15, 21, 26)
            elif x in (1, PANEL - 2) or y in (1, 7):
                color = (134, 122, 90) if y < 7 else (72, 68, 58)
            elif x - 2 < filled:
                color = palette[y >= 4]
                if (x - 2) % 19 == 0 and y >= 5:
                    color = tuple(round(c * 0.66) for c in color)
            else:
                color = (29, 40, 46) if y < 5 else (23, 31, 36)
            row.extend((*color, 255))
        yield row


def add_combat_hud(entries, encode):
    status_assets(entries, encode)
    prefix = "assets/mobarena/"
    providers = []
    # 1.21.11 still centres overlay messages at (guiWidth/2, guiHeight-68), text starts 4 px above.
    # Bitmap bearing is 7-ascent; ascent -26 puts the panel exactly at guiHeight-39.
    def bitmap(name, rows, chars, height, ascent):
        entries[prefix + "textures/font/" + name + ".png"] = png(rows)
        providers.append({"type": "bitmap", "file": "mobarena:font/" + name + ".png",
                          "height": height, "ascent": ascent, "chars": chars})

    for i, palette in enumerate(PALETTES):
        atlas = [row for step in range(STEPS + 1) for row in panel_rows(step, palette)]
        bitmap("combat_panel_" + str(i), atlas, [chr(0xE400 + i * 64 + j) for j in range(STEPS + 1)], 9, -26)
    patterns = [*DIGITS, ("001","001","010","100","100"), ("0","0","0","0","1"),
                ("000","010","111","010","000"), ("000","000","111","000","000")]
    rows = []
    for pattern in patterns:
        for bits in pattern:
            row = bytearray(3 * 4)
            for x, bit in enumerate(bits):
                if bit == "1":
                    row[4*x:4*x+4] = b"\xff\xff\xff\xff"
            rows.append(row)
    bitmap("combat_digits", rows, [chr(0xE550 + j) for j in range(len(patterns))], 5, -28)
    advances = {chr(0xE600 + i): i for i in range(1, 257)}
    advances.update({chr(0xE710 + i): -i for i in range(1, 257)})
    providers.append({"type": "space", "advances": advances})
    # Move only the resource panel above the actual number of vehicle-heart rows.
    for mount_rows in (1, 2, 3):
        mounted = [dict(provider, ascent=provider["ascent"] + 10 * mount_rows) if "ascent" in provider else provider
                   for provider in providers]
        entries[prefix + f"font/combat_hud_mounted_{mount_rows}.json"] = encode({"providers": mounted})
    # Shields stay above the unshifted health bar. Only the base HUD draws their digits.
    shield_glyphs(bitmap)
    # Creative mode omits the native experience strip. Bake its matching 182x5 fallback.
    back, filled = bar_rows(False), bar_rows(True)
    xp = []
    for step in range(STEPS + 1):
        cut = round(step * 182 / STEPS) * 4
        xp.extend(a[:cut] + b[cut:] for a,b in zip(filled,back))
    bitmap("combat_xp", xp, [chr(0xea00 + j) for j in range(STEPS + 1)], 5, -36)
    entries[prefix + "font/combat_hud.json"] = encode({"providers": providers})
    # Native Unihex advances are width/2 + 1. Fixed advances let a transient hint use the regular
    # overlay row without shifting either lower bar when the client centres the combined string.
    entries[prefix + "font/combat_hint.json"] = encode({"providers": [
        {"type": "space", "advances": {" ": 4}},
        {"type": "unihex", "hex_file": "minecraft:font/unifont.zip", "size_overrides": [
            {"from": "!", "to": "~", "left": 0, "right": 7},
            {"from": "\u0080", "to": "\U0010ffff", "left": 0, "right": 15}]}]})

    # Draw segment sprites as a fallback even if another server/plugin owns the overlay message.
    # The client can then still show real food and hearts outside an arena or with a local pack.
    sprite = "assets/minecraft/textures/gui/sprites/hud/"
    def segment(fill, palette, right=False):
        rows = []
        for y in range(9):
            row = bytearray()
            for x in range(9):
                if not 2 <= y <= 6:
                    row.extend((0, 0, 0, 0))
                else:
                    active = (8-x if right else x) < fill
                    color = (24, 28, 31) if y in (2, 6) else palette[y >= 4] if active else (55, 55, 52)
                    row.extend((*color, 255) if not fill or active else (0, 0, 0, 0))
            rows.append(row)
        return png(rows)
    for state, palette in (("", PALETTES[0]), ("poisoned_", ((168,195,86),(94,125,64))),
                           ("withered_", ((135,123,150),(74,63,88))),
                           ("absorbing_", PALETTES[3]), ("frozen_", PALETTES[1])):
        for mode in ("", "hardcore_"):
            for blink in ("", "_blinking"):
                container = "container_hardcore" if mode else "container"
                entries[sprite + "heart/" + container + blink + ".png"] = segment(0, palette)
                for which, fill in (("full",9), ("half",5)):
                    entries[sprite + "heart/" + state + mode + which + blink + ".png"] = segment(fill, palette)
    for which, fill in (("empty", 0), ("half", 5), ("full", 9)):
        for effect in ("", "_hunger"):
            entries[sprite + "food_" + which + effect + ".png"] = segment(fill, PALETTES[4], right=True)
