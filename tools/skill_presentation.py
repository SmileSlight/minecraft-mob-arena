"""1.21.4 display-context skill cards, tooltip nine-slices and private aim geometry."""
import json

from skill_hud import canvas, png, rect


def add_skill_assets(entries, encode):
    root = "assets/mobarena/"
    # The client chooses independently for its own hand and for a tracked player's hands.
    for path, raw in list(entries.items()):
        if path.startswith(root + "items/skill/") or path in (
                root + "items/hud/skill.json", root + "items/hud/cooldown.json"):
            display = json.loads(raw)
            display["model"] = {
                "type": "minecraft:select", "property": "minecraft:display_context",
                "cases": [{"when": ["firstperson_lefthand", "firstperson_righthand",
                                    "thirdperson_lefthand", "thirdperson_righthand"],
                           "model": {"type": "minecraft:empty"}}],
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
            ("edge", (14, 85, 99, 255), (101, 243, 237, 255)),
            ("hit", (14, 79, 88, 255), (166, 255, 231, 255)),
            ("miss", (77, 34, 45, 255), (255, 128, 111, 255))):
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
