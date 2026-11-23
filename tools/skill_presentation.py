"""1.21.4 display-context skill cards, tooltip nine-slices and private aim geometry."""
import json
import math

from weapon_art import weapon_selector
from skill_hud import canvas, png, rect


def held_weapon_model(name):
    if name == "trident":
        return {"type": "minecraft:special", "base": "minecraft:item/trident_in_hand",
                "model": {"type": "minecraft:trident"}}
    if name == "wither_skeleton_skull":
        return {"type": "minecraft:special", "base": "minecraft:item/template_skull",
                "model": {"type": "minecraft:head", "kind": "wither_skeleton"}}
    return {"type": "minecraft:model", "model": "minecraft:item/" + name}


def add_skill_assets(entries, encode, weapons, roster):
    root = "assets/mobarena/"
    # The client chooses independently for its own hand and for a tracked player's hands.
    hand = {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
            "cases": [{"when": name, "model": held_weapon_model(name)} for name in weapons],
            "fallback": held_weapon_model("iron_sword")}
    for path, raw in list(entries.items()):
        if path.startswith(root + "items/skill/") or path in (
                root + "items/hud/skill.json", root + "items/hud/cooldown.json"):
            hero = path.split("/")[4] if path.startswith(root + "items/skill/") else None
            heroes = [hero] if hero else roster
            equipped = {"type":"minecraft:select", "property":"minecraft:custom_model_data",
                        "cases":[{"when":"mobarena:weapon/"+key, "model":weapon_selector(key)} for key in heroes],
                        "fallback":hand}
            display = json.loads(raw)
            display["model"] = {
                "type": "minecraft:select", "property": "minecraft:display_context",
                "cases": [{"when": ["firstperson_lefthand", "firstperson_righthand",
                                    "thirdperson_lefthand", "thirdperson_righthand"],
                           "model": equipped}],
                "fallback": display["model"],
            }
            entries[path] = encode(display)

    background, frame = canvas(), canvas()
    rect(background, 6, 6, 20, 20, (13, 22, 30, 250))
    rect(background, 7, 7, 18, 18, (20, 32, 41, 250))
    for edge in (5, 26):
        rect(frame, 6, edge, 20, 1, (162, 134, 83, 255))
        rect(frame, edge, 6, 1, 20, (100, 99, 80, 255))
    for x in (5, 25):
        for y in (5, 25):
            rect(frame, x, y, 2, 2, (236, 202, 136, 255))
    for suffix, rows in (("background", background), ("frame", frame)):
        path = root + f"textures/gui/sprites/tooltip/ability_{suffix}.png"
        entries[path] = png(rows)
        entries[path + ".mcmeta"] = encode({"gui": {"scaling": {
            "type": "nine_slice", "width": 32, "height": 32, "border": 9, "stretch_inner": True}}})

    for name, base, accent in (
            ("edge", (77, 86, 88, 255), (157, 170, 172, 255)),
            ("hit", (74, 88, 83, 255), (163, 181, 165, 255)),
            ("miss", (89, 77, 73, 255), (187, 161, 151, 255))):
        tile = canvas(base)
        if name == "edge":
            rect(tile, 0, 8, 32, 16, accent)
        else:
            for y in range(4, 28):
                for x in range(4, 28):
                    mark = abs(x - 15.5) + abs(y - 15.5)
                    if (name == "hit" and 8 <= mark <= 12) or (
                            name == "miss" and min(abs(x-y), abs(x+y-31)) < 3):
                        rect(tile, x, y, 1, 1, accent)
        entries[root + f"textures/item/aim/{name}.png"] = png(tile)
        ref = f"mobarena:item/aim/{name}"
        # Explicit cube: item_display in the NONE context centers this on the segment midpoint.
        faces = {face: {"texture": "#ink", "uv": [0, 0, 16, 16]}
                 for face in ("up", "down", "east", "west", "north", "south")}
        entries[root + f"models/item/aim/{name}.json"] = encode({
            "ambientocclusion": False, "textures": {"ink": ref, "particle": ref},
            "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces, "shade": False}]})
        entries[root + f"items/aim/{name}.json"] = encode({"model": {"type": "minecraft:model", "model": ref}})

    # A shot, including its directional tip, still fits in a single display. Use fewer dashes
    # on short segments so their gaps stay visible at normal GUI and render distances.
    for count in (1, 4, 12, 32):
        pitch = 16 / count
        for arrow in (False, True):
            segments = [{"from": [0, 0, (i + .19) * pitch], "to": [16, 16, (i + .81) * pitch],
                         "faces": faces, "shade": False} for i in range(count)]
            if arrow:
                segments[-1]["to"][2] = (count - .48) * pitch
                for i, width in enumerate((46, 32, 18)):
                    z = 16 - (.48 - i * .16) * pitch
                    segments.append({"from": [8 - width / 2, 0, z],
                                     "to": [8 + width / 2, 16, min(16, z + .16 * pitch)],
                                     "faces": faces, "shade": False})
            name = f"{'arrow' if arrow else 'edge'}_{count}"
            aim_model(entries, encode, name, "mobarena:item/aim/edge", segments)

    # A transparent, two-sided plane draws the whole radius with one display. Larger circles
    # use a finer rim to keep adjacent inner and outer ring boundaries distinguishable.
    for name, width, dashes in (("circle", 4.5, 16), ("fine_circle", 2.5, 32)):
        size = 128
        rows = [bytearray(size * 4) for _ in range(size)]
        for y, row in enumerate(rows):
            for x in range(size):
                dx, dy = x + .5 - size / 2, y + .5 - size / 2
                depth = size / 2 - math.hypot(dx, dy)
                phase = (math.atan2(dy, dx) * dashes / math.tau) % 1
                if 0 < depth < width and .16 < phase < .84:
                    color = (163, 176, 177, 255) if .6 < depth < width - .6 else (84, 97, 99, 255)
                    row[x * 4:x * 4 + 4] = bytes(color)
        ref = f"mobarena:item/aim/{name}"
        entries[root + f"textures/item/aim/{name}.png"] = png(rows)
        faces = {face: {"texture": "#ink", "uv": [0, 0, 16, 16]} for face in ("up", "down")}
        elements = [{"from": [0, 7.95, 0], "to": [16, 8.05, 16], "faces": faces, "shade": False}]
        aim_model(entries, encode, name, ref, elements)

    # A transparent cube has six quads and all twelve dashed edges.
    rows = [bytearray(64 * 4) for _ in range(64)]
    for y, row in enumerate(rows):
        for x in range(64):
            if ((x < 3 or x >= 61) and 2 <= y % 16 < 12
                    or (y < 3 or y >= 61) and 2 <= x % 16 < 12):
                row[x * 4:x * 4 + 4] = bytes((153, 167, 168, 255))
    entries[root + "textures/item/aim/cell.png"] = png(rows)
    faces = {face: {"texture": "#ink", "uv": [0, 0, 16, 16]}
             for face in ("up", "down", "north", "south", "west", "east")}
    elements = [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces, "shade": False}]
    aim_model(entries, encode, "cell", "mobarena:item/aim/cell", elements)


def aim_model(entries, encode, name, texture, elements):
    root = "assets/mobarena/"
    ref = f"mobarena:item/aim/{name}"
    entries[root + f"models/item/aim/{name}.json"] = encode({
        "ambientocclusion": False, "textures": {"ink": texture, "particle": texture}, "elements": elements})
    entries[root + f"items/aim/{name}.json"] = encode({"model": {"type": "minecraft:model", "model": ref}})
