"""Geometry, woven textures and HUD glyphs for persistent combat status."""
import math

from skill_hud import DIGITS, png

# Each palette has a shadow, a midtone and its lit edge.
LAYERS = {
    "timed": ((33, 87, 137), (70, 172, 224), (167, 236, 255)),
    "decaying": ((67, 74, 81), (150, 161, 166), (222, 229, 228)),
    "charges": ((113, 76, 29), (217, 161, 62), (255, 230, 155)),
    "aura": ((61, 91, 82), (100, 179, 146), (196, 240, 190)),
}


def facet(x, y, z, w, h, d):
    return {"from": [round(x-w/2, 3), round(y-h/2, 3), round(z-d/2, 3)],
            "to": [round(x+w/2, 3), round(y+h/2, 3), round(z+d/2, 3)],
            "faces": {f: {"texture": "#ink", "uv": [0, 0, 16, 16]}
                      for f in ("north", "south", "east", "west", "up", "down")}}


def status_assets(entries, encode):
    prefix = "assets/mobarena/"
    layers = []
    for index, (key, palette) in enumerate(LAYERS.items()):
        texture = "mobarena:item/status/" + key
        tex = []
        for y in range(16):
            row = bytearray()
            for x in range(16):
                value = 2 if x == 0 or y == 0 or (x+y)%17 == 0 else 0 if x > 12 or y > 12 else 1
                row.extend((*palette[value], 255))
            tex.append(row)
        entries[prefix + "textures/item/status/" + key + ".png"] = png(tex)
        pieces = []
        for i in range(8):
            a = math.pi * (i/4 + .1*index)
            r = (9.0, 10.5, 10.2, 9.8)[index]
            x, z = 8 + r*math.cos(a), 8 + r*math.sin(a)
            if key == "aura":
                pieces.append(facet(x, 8.8, z, 1.9, .65, 1.9))
                pieces.append(facet(x + math.sin(a)*2, 9, z - math.cos(a)*2, 1.05, .5, 1.05))
            elif key == "charges":
                pieces.extend([facet(x, 24, z, 1.8, 3.2, 1.8), facet(x, 25.6, z, 2.8, 1, 2.8)])
            elif key == "decaying":
                pieces.extend([facet(x, 13.3, z, 2, 2, 2), facet(x, 15.1, z, 1, 1.1, 1)])
            else:
                pieces.extend([facet(x, 20.3, z, 2.2, 2.6, 2.2), facet(x, 18.7, z, 1.2, 1.3, 1.2)])
        ref = "mobarena:item/status/" + key
        entries[prefix + "models/item/status/" + key + ".json"] = encode({
            "ambientocclusion": False, "textures": {"ink": texture, "particle": texture}, "elements": pieces})
        layers.append({"type": "minecraft:condition", "property": "minecraft:custom_model_data",
                       "index": index, "on_true": {"type": "minecraft:model", "model": ref},
                       "on_false": {"type": "minecraft:empty"}})
    entries[prefix + "items/status/orbit.json"] = encode({"model": {"type": "minecraft:composite", "models": layers}})


def shield_glyphs(bitmap):
    # Each font strip reads as a coloured shield, its capacity, and (gold only) the remaining hits.
    patterns = [*DIGITS, ("000","000","000","000","010"), ("000","101","010","101","000"),
                ("101","101","110","101","101"), ("101","111","111","101","101"),
                ("111","111","111","101","010")]
    for i, (_, palette) in enumerate(list(LAYERS.items())[:3]):
        rows = []
        for pattern in patterns:
            for y, bits in enumerate(pattern):
                row = bytearray(12)
                for x, bit in enumerate(bits):
                    if bit == "1":
                        row[x*4:x*4+4] = bytes((*palette[2 if y < 3 else 1], 255))
                rows.append(row)
        bitmap("shield_digits_"+str(i), rows, [chr(0xeb00+i*32+j) for j in range(len(patterns))], 5, -21)
