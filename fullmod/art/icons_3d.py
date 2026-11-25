"""Build native, shaded relief icons without repainting any released bitmap."""
import argparse
import copy
import hashlib
import json
import math
from pathlib import Path
import sys


HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
RESOURCES = ROOT / "fullmod/src/main/resources"
ART = RESOURCES / "assets/mobarena"
DATA = RESOURCES / "data/mobarena/mobarena/professions"
FACES = ("up", "down", "east", "west", "north", "south")
UV = ([0, 0, 8, 8], [8, 0, 16, 8], [0, 8, 8, 16], [8, 8, 16, 16])
DISPLAY = {"gui": {"rotation": [12, -18, 0], "translation": [0, 0, 0], "scale": [.94, .94, .82]},
           "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [.5, .5, .15]},
           "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, .3]}}


def save(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")


def asset_key(value):
    return value.replace(":", "/")


def round_point(values):
    return [round(value, 5) for value in values]


def box(x, y, z, w, h, d, tone=0, rotation=None):
    result = {"from": round_point((x - w / 2, y - h / 2, z - d / 2)),
              "to": round_point((x + w / 2, y + h / 2, z + d / 2)), "shade": True,
              "faces": {face: {"texture": "#ink", "uv": UV[tone]} for face in FACES}}
    if rotation:
        result["rotation"] = {"origin": [x, y, z], "axis": rotation[0], "angle": rotation[1]}
    return result


def rim():
    backing = box(8, 8, 6, 13.2, 13.2, 2, 3)
    backing["faces"] = {face: {"texture": "#back", "uv": [4, 4, 12, 12]} for face in FACES}
    return [backing,
            box(8, 14.45, 7.3, 13.4, .9, 1.8, 1, ("x", 22.5)),
            box(8, 1.55, 7.3, 13.4, .9, 1.8, 2, ("x", -22.5)),
            box(1.55, 8, 7.3, .9, 12, 1.8, 0, ("y", -22.5)),
            box(14.45, 8, 7.3, .9, 12, 1.8, 2, ("y", 22.5)),
            box(1.55, 14.4, 8, 1.25, 1.25, 1.25, 1),
            box(14.45, 14.4, 8, 1.25, 1.25, 1.25, 0),
            box(1.55, 1.6, 8, 1.25, 1.25, 1.25, 2),
            box(14.45, 1.6, 8, 1.25, 1.25, 1.25, 2)]


def passive(hero):
    pieces = []

    def b(x, y, w, h, tone=0, z=9.8, d=2.2, rotate=None):
        pieces.append(box(x, y, z, w, h, d, tone, rotate))

    def ring(x=8, y=8, radius=4.5, tone=1, count=8):
        for i in range(count):
            angle = i * math.tau / count
            b(x + math.cos(angle) * radius, y + math.sin(angle) * radius, 2, 1, tone,
              rotate=("z", 45 if i % 2 else 0))

    def eye(x=8, y=8, size=1, tone=0):
        b(x, y, 6 * size, 3 * size, tone)
        b(x, y, 2 * size, 3.5 * size, 3, z=11)
        b(x - .55 * size, y + .5 * size, .6 * size, .6 * size, 1, z=12, d=.8)

    def skull(x=8, y=9, size=1, tone=0):
        b(x, y, 6 * size, 5 * size, tone, d=3)
        b(x, y - 3 * size, 4.4 * size, 1.6 * size, 1)
        for side in (-1, 1):
            b(x + side * 1.5 * size, y + .3 * size, 1.5 * size, 1.5 * size, 3, z=11.6, d=.7)
        b(x, y - 1.5 * size, .7 * size, 1.2 * size, 2, z=11.7, d=.6)

    def flame(x=8, y=8, tone=1):
        b(x, y - 1, 5, 4, tone)
        b(x, y + 2.2, 2.5, 3.5, tone, rotate=("z", -22.5))
        b(x - 3, y, 1.5, 4, 0, rotate=("z", 22.5))
        b(x + 3, y - .3, 1.5, 3, 0, rotate=("z", -22.5))
        b(x, y - 1.4, 1.5, 2, 0, z=11.5, d=1)

    if hero == "skeleton":
        ring(radius=4.1, tone=0)
        b(8, 8, 1.1, 10.8, 1, z=11)
        b(8, 8, 10.8, 1.1, 1, z=11)
        b(8, 8, 1.7, 1.7, 3, z=12.4, d=.8)
        for x in (4, 12):
            b(x, 4, 1.2, 2.6, 0, rotate=("z", 45))
    elif hero == "zombie":
        b(5.7, 10.1, 4, 4, 0, rotate=("z", 22.5))
        b(10.3, 10.1, 4, 4, 0, rotate=("z", -22.5))
        b(8, 7.4, 6, 5, 0)
        b(8, 4.8, 2.4, 2.4, 1, rotate=("z", 45))
        for x, y in ((5.6, 10), (8.1, 8.6), (10.3, 10.5)):
            b(x, y, 1.2, 1.4, 2, z=11.4, d=.7)
        b(4.7, 6.7, 1.6, 3, 1, z=12, d=.8)
    elif hero == "creeper":
        b(8, 6, 6.2, 5.2, 0, d=4)
        b(8, 7.8, 2, 2, 3, z=12.1, d=.7)
        b(8, 10.7, 1.2, 4, 2, rotate=("z", -22.5))
        b(9.1, 13, 1.4, 1.4, 1, rotate=("z", 45))
        for x, y in ((5.7, 12.6), (11.8, 11.1), (11.4, 13.7)):
            b(x, y, .8, .8, 1, z=12.4, d=.8)
    elif hero == "ender_dragon":
        for side in (-1, 1):
            b(8 + side * 3.5, 9, 4, 1.2, 0, rotate=("z", -side * 22.5))
            b(8 + side * 4.3, 7.5, 2.4, 3.4, 2, rotate=("z", side * 22.5))
            b(8 + side * 4.7, 11.1, .8, 3.4, 1, rotate=("z", -side * 22.5))
        b(8, 8, 2.7, 5.5, 1, d=4, rotate=("z", 45))
        b(8, 12, 1.3, 1.3, 0, z=11.5, d=1.3)
        b(8, 4.3, 4.5, .8, 0)
    elif hero == "wither":
        b(8, 8.5, 8.5, 9.2, 2, d=3)
        for y in (5.1, 7.4, 9.7, 12):
            b(6, y, 3.2, .8, 1, z=11.5, d=.9)
            b(10, y, 3.2, .8, 0, z=11.4, d=.9)
        b(8, 8, .85, 10, 1, z=12, d=.9)
        b(8, 3.5, 4.5, 1.4, 1)
    elif hero == "elder_guardian":
        eye(size=1.2, tone=0)
        for x, y, angle in ((3.5, 11.8, -45), (12.5, 11.8, 45), (3.5, 4.2, 45), (12.5, 4.2, -45)):
            b(x, y, .9, 4, 1, rotate=("z", angle))
        b(8, 12.7, 6.4, .9, 2)
        b(8, 3.3, 6.4, .9, 2)
    elif hero == "warden":
        b(8, 6.8, 3.8, 6, 0, d=3.5)
        for side in (-1, 1):
            b(8 + side * 3.8, 10, 1.2, 5, 0, rotate=("z", -side * 22.5))
            b(8 + side * 4.5, 12.7, 2.7, 1.2, 1)
            b(8 + side * 4.7, 5.5, 2.4, .8, 1)
        for y, width in ((9.4, 3.2), (7.1, 4.4), (4.8, 3.2)):
            b(8, y, width, .85, 1, z=12, d=.9)
    elif hero == "stray":
        for angle in (0, 45, -45):
            b(8, 8, 1.1, 11, 1, rotate=("z", angle))
        b(8, 8, 11, 1.1, 1)
        b(8, 8, 2.5, 2.5, 0, z=12, d=2)
        for x in (4, 12):
            b(x, 4.3, 2.6, .65, 0, rotate=("z", 45))
            b(x, 11.7, 2.6, .65, 0, rotate=("z", -45))
    elif hero == "wither_skeleton":
        b(8.5, 8.7, 2.1, 9, 0, rotate=("z", -22.5))
        b(6.2, 4.1, 5.1, 1, 1, rotate=("z", -22.5))
        b(5.4, 3.4, 1, 2.3, 2, rotate=("z", -22.5))
        for x, y in ((4.4, 10.5), (12.1, 7.2), (11, 12.5)):
            b(x, y, 1.2, 2.5, 1, rotate=("z", 22.5))
    elif hero == "drowned":
        b(8, 7.8, 7.2, 6.2, 0, d=3.5)
        for x, y in ((5.7, 6), (10.3, 6), (5.7, 10), (10.3, 10)):
            b(x, y, 2.2, 2.2, 1, z=12.3, d=1.2)
        for y, width in ((12.8, 9.7), (3.2, 9.7)):
            b(8, y, width, .7, 1)
        b(8, 8, 1.1, 7.6, 2, z=13, d=.7)
    elif hero == "zombified_piglin":
        skull(5, 8.6, .65)
        skull(11, 8.6, .65, 2)
        b(8, 12.5, 8, 1, 1)
        b(8, 4, 9, .9, 1)
        b(8, 8, .9, 6.8, 1, z=12.5, d=.9)
    elif hero == "spider":
        b(8, 8, 3.1, 4.8, 0, d=3.7)
        for side in (-1, 1):
            for y in (4, 6.5, 9, 11.5):
                b(8 + side * 3.1, y, 4, .8, 1, rotate=("z", -side * 22.5))
                b(8 + side * 5.1, y - .7, .8, 2.5, 2)
        b(7.2, 10, .65, .65, 1, z=12.4, d=.7)
        b(8.8, 10, .65, .65, 1, z=12.4, d=.7)
    elif hero == "cave_spider":
        for side in (-1, 1):
            b(8 + side * 2.7, 10, 2.4, 5.4, 0, rotate=("z", side * 22.5))
            b(8 + side * 1.8, 6.5, 1.5, 3.7, 1, rotate=("z", -side * 22.5))
        for x, y in ((4.5, 4), (8, 3.5), (11.5, 4)):
            b(x, y, 1.4, 1.8, 1, z=11.8, d=1.8, rotate=("z", 45))
    elif hero == "silverfish":
        for x, y, tone in ((5, 11.1, 0), (10.5, 11.1, 2), (4.5, 5.1, 2), (11, 5.1, 0)):
            b(x, y, 4.3, 3.3, tone, d=2.8)
        for i in range(5):
            b(5.2 + i * 1.45, 8.5 - .4 * (i % 2), 1.5, 2, 1, z=12, d=2)
        b(11.6, 9.6, 2, .7, 1, z=12, d=.9, rotate=("z", 45))
    elif hero == "bee":
        for side in (-1, 1):
            b(8 + side * 2.9, 8.4, 2.8, 5.1, 0, rotate=("z", -side * 22.5))
        b(8, 11.6, 5.2, .9, 1)
        b(8, 5.2, 5.2, .9, 2)
        b(8, 8.4, 3.7, 3.7, 3, z=11.7, d=1)
        for x, y in ((3.4, 12.4), (5, 3.6), (12.4, 4.3)):
            b(x, y, 1.3, 1.3, 1, z=11, d=1.3, rotate=("z", 45))
    elif hero == "magma_cube":
        for x in (5.6, 10.4):
            for y in (5.6, 10.4):
                b(x, y, 4.3, 4.3, 0 if x == y else 2, d=3.8)
        b(8, 8, 1.5, 8.8, 1, z=12.3, d=.9)
        b(8, 8, 8.8, 1.5, 1, z=12.3, d=.9)
        b(8, 8, 2.8, 2.8, 1, z=13.2, d=1.5, rotate=("z", 45))
    elif hero == "blaze":
        for i in range(6):
            angle = i * math.tau / 6
            b(8 + math.cos(angle) * 4.2, 8 + math.sin(angle) * 4.2, 1.1, 3.5, 0,
              rotate=("z", 45 if i % 2 else 0))
        b(8, 8, 3, 3, 1, z=12, d=3)
        b(8, 8, 1, 1, 3, z=13.8, d=.5)
    elif hero == "guardian":
        eye(size=1.05, tone=1)
        for side in (-1, 1):
            b(8 + side * 4.7, 8, 2.2, 1.1, 0)
            b(8 + side * 2.7, 12, .9, 3.1, 2, rotate=("z", -side * 22.5))
            b(8 + side * 2.7, 4, .9, 3.1, 2, rotate=("z", side * 22.5))
    elif hero == "piglin_brute":
        b(6, 7.7, 3.8, 8.1, 2, d=3)
        b(10.5, 10.1, 4.3, 3.3, 0, rotate=("z", -22.5))
        b(10.4, 5.3, 3.8, 3.5, 1, rotate=("z", 22.5))
        b(8, 8, .9, 9, 3, z=12.3, d=.8, rotate=("z", 22.5))
        b(12.8, 8, 1, 1, 1, z=12, d=1, rotate=("z", 45))
    elif hero == "phantom":
        b(8, 8.4, 2, 4.1, 0, d=3)
        for side in (-1, 1):
            b(8 + side * 3.1, 9, 4.4, 1.2, 1, rotate=("z", -side * 22.5))
            b(8 + side * 4.2, 7.1, 2.9, 2.9, 0, rotate=("z", side * 22.5))
        b(11, 12.3, 3.2, 1.2, 1)
        b(12.4, 11.2, 1.2, 2.5, 1)
        b(5, 3.9, 3, .8, 2)
    elif hero == "iron_golem":
        for x, y in ((5.1, 8.1), (10.7, 8.4)):
            b(x, y, 4.1, 8.8, 0, d=3.4)
        b(8, 7.7, 1.3, 9.9, 3, z=12, d=.6, rotate=("z", 22.5))
        b(8, 4, 7.7, 1.3, 2)
        for x, y in ((10.8, 9.8), (12.1, 8.4), (10.8, 7), (9.4, 8.4)):
            b(x, y, 1.6, 1.6, 1, z=12.7, d=.9)
    elif hero == "panda":
        ring(tone=2, count=12)
        b(6.2, 9.8, 4.5, 4.5, 0, d=3)
        b(9.8, 6.2, 4.5, 4.5, 3, z=11, d=3)
        b(9.3, 10.1, 3.1, 2.5, 0, d=3)
        b(6.7, 5.9, 3.1, 2.5, 3, z=11, d=3)
        b(6.2, 9.8, 1, 1, 3, z=12.2, d=.6)
        b(9.8, 6.2, 1, 1, 0, z=12.8, d=.6)
    elif hero == "enderman":
        b(3.5, 8, 1.1, 10.9, 0)
        b(12.5, 8, 1.1, 10.9, 0)
        b(8, 13, 10, 1, 1)
        b(8, 3, 10, 1, 2)
        eye(size=1.15, tone=1)
    elif hero == "piglin":
        b(8, 7.4, 7.3, 7.2, 0, d=4)
        b(8, 11.8, 4.6, 1.4, 2)
        b(8, 12.8, 2.5, 1.2, 1)
        b(8, 7.5, 4.2, 2.4, 1, z=12.4, d=1.7)
        b(8, 7.8, 2.7, .7, 0, z=13.4, d=.6)
        b(5.4, 4.7, 1.2, 1.2, 2, z=12, d=.7)
    elif hero == "ghast":
        b(8, 7, 4.3, 4.6, 0, d=3.7)
        b(8, 10.2, 2.8, 3.1, 1, rotate=("z", 45))
        b(8, 4.5, 2.2, 1.8, 1)
        b(4.1, 10.5, 1.1, 4.5, 2)
        b(5.6, 12.2, 3.7, 1.1, 2)
        b(4.1, 7.8, 2.3, 2.3, 1, rotate=("z", 45))
    elif hero == "slime":
        b(8, 8.7, 6.8, 6.8, 0, d=4.5)
        b(8, 11.5, 5.2, 1.7, 1, z=12.2, d=1)
        b(8, 4.3, 9.7, 1.5, 2, d=3)
        b(8, 7.8, 1.1, 3.4, 1, z=12.8, d=.8)
        b(8, 7.8, 3.4, 1.1, 1, z=12.8, d=.8)
        b(3.2, 4.3, 1.7, 1.7, 1, d=1.7)
    else:
        raise ValueError(f"No authored passive relief for {hero}")
    return pieces


def flatten(reference):
    path = ART / "models" / (reference.split(":", 1)[1] + ".json")
    value = json.loads(path.read_text(encoding="utf-8"))
    result = flatten(value["parent"]) if value.get("parent", "").startswith("mobarena:") else {}
    textures = {**result.get("textures", {}), **value.get("textures", {})}
    result.update(value)
    result["textures"] = textures
    return result


def rotate(point, axis, degrees, origin=(0, 0, 0), rescale=False):
    p = [point[i] - origin[i] for i in range(3)]
    index = "xyz".index(axis)
    a, b = (index + 1) % 3, (index + 2) % 3
    radians = math.radians(degrees)
    c, s = math.cos(radians), math.sin(radians)
    p[a], p[b] = p[a] * c - p[b] * s, p[a] * s + p[b] * c
    if rescale:
        p[a] /= c
        p[b] /= c
    return [p[i] + origin[i] for i in range(3)]


def vertices(element):
    points = [[element[corner & 1 and "to" or "from"][0],
               element[corner & 2 and "to" or "from"][1],
               element[corner & 4 and "to" or "from"][2]] for corner in range(8)]
    if "rotation" in element:
        r = element["rotation"]
        points = [rotate(p, r["axis"], r["angle"], r["origin"], r.get("rescale", False)) for p in points]
    return points


def relief(source, grounded):
    elements = copy.deepcopy(source["elements"])
    original = [point for element in elements for point in vertices(element)]
    extent = [max(p[i] for p in original) - min(p[i] for p in original) for i in range(3)]
    # A world-space path cannot be uniformly miniaturized and still read as an icon.
    grounded = extent[1] < .6 * max(extent[0], extent[2]) or extent[2] > 1.5 * max(extent[0], extent[1])

    def orient(p):
        return [p[0], p[2], -p[1]] if grounded else list(p)

    all_points = [orient(point) for element in elements for point in vertices(element)]
    lower = [min(p[i] for p in all_points) for i in range(3)]
    upper = [max(p[i] for p in all_points) for i in range(3)]
    spans = [upper[i] - lower[i] for i in range(3)]
    scale = min(10.8 / max(spans[0], .01), 10.8 / max(spans[1], .01))
    depth_scale = min(scale, 5 / max(spans[2], .01))
    centers = [(lower[i] + upper[i]) / 2 for i in range(2)]

    def point(p):
        p = orient(p)
        return round_point([8 + (p[0] - centers[0]) * scale,
                            8 + (p[1] - centers[1]) * scale, 8.3 + (p[2] - lower[2]) * depth_scale])

    for element in elements:
        old_rotation = element.get("rotation")
        new_axis = {"x": "x", "y": "z", "z": "y"}[old_rotation["axis"]] if old_rotation and grounded else old_rotation["axis"] if old_rotation else ""
        retain_rotation = new_axis == "z"
        corners = [point(p) for p in (vertices(element) if old_rotation and not retain_rotation else [element["from"], element["to"]])]
        lower_corner = [min(p[i] for p in corners) for i in range(3)]
        upper_corner = [max(p[i] for p in corners) for i in range(3)]
        for i, minimum in enumerate((.65, .65, .55)):
            if upper_corner[i] - lower_corner[i] < minimum:
                center = (upper_corner[i] + lower_corner[i]) / 2
                lower_corner[i], upper_corner[i] = center - minimum / 2, center + minimum / 2
        element["from"], element["to"] = round_point(lower_corner), round_point(upper_corner)
        element["shade"] = True
        for face in element["faces"].values():
            face.pop("cullface", None)
        if grounded:
            remap = {"up": "north", "down": "south", "south": "up", "north": "down", "east": "east", "west": "west"}
            element["faces"] = {remap[name]: face for name, face in element["faces"].items()}
        if old_rotation and retain_rotation:
            r = element["rotation"]
            r["origin"] = point(r["origin"])
            if grounded:
                old = r["axis"]
                r["axis"] = {"x": "x", "y": "z", "z": "y"}[old]
                if old == "y":
                    r["angle"] = -r["angle"]
        else:
            element.pop("rotation", None)
    return elements


def reference(hero, skill):
    return f"mobarena:item/icon3d/{asset_key(hero)}/{asset_key(skill)}"


def selector(model):
    return {"hand_animation_on_swap": False, "model": {"type": "minecraft:model", "model": model}}


def roster():
    return [json.loads(path.read_text(encoding="utf-8")) for path in sorted(DATA.glob("*.json"))]


def build():
    metadata = json.loads((ART / "arena_art.json").read_text(encoding="utf-8"))
    records = []
    for hero in roster():
        hero_id = hero["id"]
        key = asset_key(hero_id)
        slots = {}
        for skill_id, skill in hero["skills"].items():
            slot = int(skill.get("slot", 0))
            if slot not in slots and skill.get("trigger", "cast") != "variant":
                slots[slot] = skill_id
            motif = metadata["castBindings"].get(hero_id, {}).get(skill_id)
            if motif:
                source_ref = f"mobarena:item/cast/{key}/{motif}"
                source = flatten(source_ref)
                parts = relief(source, metadata["castProfiles"][motif].get("grounded", False))
                textures = source["textures"]
            else:
                if slot != 0:
                    raise ValueError(f"Missing semantic cast model for {hero_id}/{skill_id}")
                source_ref = "authored_passive:" + hero_id
                parts = passive(hero_id)
                textures = {"ink": f"mobarena:item/cast/{key}", "particle": "#ink"}
            textures["back"] = "mobarena:item/hud/clock_face"
            model = {"ambientocclusion": True, "gui_light": "side", "textures": textures,
                     "display": DISPLAY, "elements": rim() + parts}
            model_ref = reference(hero_id, skill_id)
            path = ART / "models" / (model_ref.split(":", 1)[1] + ".json")
            save(path, model)
            save(ART / f"items/skill_icon/{key}/{asset_key(skill_id)}.json", selector(model_ref))
            records.append({"hero": hero_id, "skill": skill_id, "name": skill.get("name", skill_id), "source": source_ref,
                            "model": model_ref, "elements": len(model["elements"]),
                            "sha256": hashlib.sha256(path.read_bytes()).hexdigest()})
        for slot, label in ((0, "passive"), (1, "q"), (2, "w"), (3, "e"), (4, "r")):
            path = ART / f"items/kit/{key}/{label}.json"
            value = json.loads(path.read_text(encoding="utf-8"))
            value["model"]["fallback"] = selector(reference(hero_id, slots[slot]))["model"]
            save(path, value)
    save(HERE / "icons-3d-manifest.json", {"version": 1, "geometry": "native-relief", "icons": records})
    check()


def check():
    manifest = json.loads((HERE / "icons-3d-manifest.json").read_text(encoding="utf-8"))
    expected = {(hero["id"], skill) for hero in roster() for skill in hero["skills"]}
    actual = {(record["hero"], record["skill"]) for record in manifest["icons"]}
    if expected != actual:
        raise ValueError(f"Icon identity mismatch: missing={expected-actual}, extra={actual-expected}")
    shape_hashes = set()
    for record in manifest["icons"]:
        path = ART / "models" / (record["model"].split(":", 1)[1] + ".json")
        raw = path.read_bytes()
        if hashlib.sha256(raw).hexdigest() != record["sha256"]:
            raise ValueError(f"Stale native icon manifest: {path}")
        model = json.loads(raw)
        if model.get("gui_light") != "side" or not 10 <= len(model["elements"]) <= 96:
            raise ValueError(f"Invalid shaded geometry budget: {path}")
        for element in model["elements"]:
            if any(not math.isfinite(v) or not -16 <= v <= 32 for p in (element["from"], element["to"]) for v in p):
                raise ValueError(f"Invalid icon geometry: {path}")
            if any(element["to"][i] <= element["from"][i] for i in range(3)):
                raise ValueError(f"Flat or inverted icon element: {path}")
            if "rotation" in element:
                rotation = element["rotation"]
                if (rotation["axis"] not in "xyz" or rotation["angle"] not in (-45, -22.5, 0, 22.5, 45)
                        or any(not math.isfinite(value) for value in rotation["origin"])):
                    raise ValueError(f"Invalid native element rotation: {path}")
        geometry = [{key: element[key] for key in ("from", "to", "rotation") if key in element}
                    for element in model["elements"]]
        shape_hashes.add(hashlib.sha256(json.dumps(geometry, sort_keys=True).encode()).hexdigest())
        key = asset_key(record["hero"])
        icon = json.loads((ART / f"items/skill_icon/{key}/{asset_key(record['skill'])}.json").read_text())
        if icon != selector(record["model"]):
            raise ValueError(f"Native icon selector not installed: {record['model']}")
    for hero in roster():
        for slot, label in ((0, "passive"), (1, "q"), (2, "w"), (3, "e"), (4, "r")):
            skill = next(key for key, definition in hero["skills"].items()
                         if int(definition.get("slot", 0)) == slot and definition.get("trigger", "cast") != "variant")
            value = json.loads((ART / f"items/kit/{asset_key(hero['id'])}/{label}.json").read_text())
            if value["model"]["fallback"] != selector(reference(hero["id"], skill))["model"]:
                raise ValueError(f"Native kit icon not installed: {hero['id']}/{label}")
            for case in value["model"].get("cases", []):
                if case["model"].get("model") != f"mobarena:item/weapon/{asset_key(hero['id'])}/idle":
                    raise ValueError(f"Kit icon changed the held weapon: {hero['id']}/{label}")
    if len(shape_hashes) != len(actual):
        raise ValueError("Native skill reliefs share coordinate geometry; do not count recolors as distinct shapes")
    print(f"Native icon geometry OK: {len(actual)} stable skills, {len(shape_hashes)} distinct relief geometries; "
          f"{min(r['elements'] for r in manifest['icons'])}..{max(r['elements'] for r in manifest['icons'])} elements/icon.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Verify native geometry and all stable bindings without rewriting files")
    parser.add_argument("--preview", action="store_true", help="Render geometric contact sheets; not a Minecraft screenshot")
    args = parser.parse_args()
    check() if args.check else build()
    if args.preview:
        sys.path.insert(0, str(HERE))
        from icon_model_preview import main
        main()
