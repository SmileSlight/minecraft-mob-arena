#!/usr/bin/env python3
"""Author Pillager's real cuboid crossbow, ammunition and action bindings.

No old weapon/image generator is run. --check compares only this author's
resources. Hold-space has barrel +Z and grip +Y: the axes are perpendicular.
Loaded/finale/deployed choices are server-owned and resolved by the client.
"""

import argparse
import copy
from io import BytesIO
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw


FULLMOD = Path(__file__).resolve().parents[1]
ASSETS = FULLMOD / "src/main/resources/assets/mobarena"
MATERIALS = {
    "wood": (84, 58, 36), "wood_edge": (119, 85, 54), "iron": (58, 59, 58),
    "iron_edge": (101, 101, 96), "silver": (184, 187, 181), "leather": (46, 34, 25),
    "red": (151, 35, 28), "gold": (229, 165, 49), "light": (255, 222, 130),
    "string": (152, 145, 128), "dark": (22, 22, 21),
}
STATES = ("empty", "loaded", "finale", "cannon", "cannon_finale")
FRAMES = ["idle", "loaded", "empty", "charged", "finale", "cannon", "cannon_finale"] + [
    f"{prefix}attack_{i}" for prefix in ("", "charged_", "cannon_", "cannon_finale_") for i in range(6)]


def encoded(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def box(x, y, z, w, h, d, material):
    return {"from": [round(x-w/2, 4), round(y-h/2, 4), round(z-d/2, 4)],
            "to": [round(x+w/2, 4), round(y+h/2, 4), round(z+d/2, 4)],
            "faces": {face: {"texture": "#" + material, "uv": [0, 0, 16, 16]}
                      for face in ("up", "down", "north", "south", "east", "west")}}


def texture(name, rgb):
    """Small bespoke native surfaces, with stable grain and large voxel seams."""
    im = Image.new("RGB", (32, 32))
    pixels = im.load()
    for y in range(32):
        for x in range(32):
            grain = ((x*17 + y*11 + (x//4)*7) % 13) - 6
            if name.startswith("wood"):
                grain += -15 if (x//2 + y//11) % 7 == 0 else 3
            elif name.startswith("iron"):
                grain += 12 if x in (0, 1, 30, 31) or y in (0, 1, 30, 31) else -2
                grain += -9 if (x//4+y//4) % 5 == 0 else 0
            elif name == "red":
                grain += 12 if (x-y//2) % 13 < 2 else -3
            elif name in ("gold", "silver"):
                grain += 15 if (x+y) % 17 < 3 else -1
            pixels[x, y] = tuple(max(0, min(255, c+grain)) for c in rgb)
    out = BytesIO()
    im.save(out, "PNG")
    return out.getvalue()


def segment(parts, start, end, width, material, depth=None):
    """Axis-agnostic voxel rod avoids Minecraft's restricted element angles."""
    distance = math.dist(start, end)
    n = max(1, math.ceil(distance / max(.20, width*.82)))
    for i in range(n+1):
        p = [a+(b-a)*i/n for a, b in zip(start, end)]
        parts.append(box(*p, width, width, depth or width, material))


def rocket(parts, x, y, z, size=1):
    parts.append(box(x, y, z, 1.38*size, 1.38*size, 3.78*size, "red"))
    for offset in (-1.24, -.23, .88):
        parts.append(box(x, y, z+offset*size, 1.49*size, 1.49*size, .32*size, "gold"))
    for offset, width in ((2.02, 1.55), (2.50, 1.10), (2.86, .67), (3.12, .27)):
        parts.append(box(x, y, z+offset*size, width*size, width*size, .52*size, "red"))
    parts.append(box(x, y, z-2.11*size, .67*size, .68*size, .61*size, "gold"))


def geometry(state):
    cannon = state.startswith("cannon")
    finale = state in ("finale", "cannon_finale")
    loaded = state != "empty"
    parts = []
    def b(*args):
        parts.append(box(*args))
    # Grip centered around the model's (.5,.5,.5) hand anchor. The barrel
    # extends perpendicular to the forearm, rather than continuing along it.
    b(8, 6.16, 5.60, 2.05, 4.82, 2.88, "wood")
    b(8, 4.09, 5.60, 2.24, .50, 3.08, "iron")
    b(8, 6.09, 4.09, 1.64, 3.65, .34, "leather")
    b(8, 9.00, 3.77, 3.54, 3.45, 6.15, "wood")
    b(8, 8.13, .46, 4.05, 4.16, 1.10, "iron")
    b(8, 9.63, 11.42, 3.13, 3.27, 13.76, "wood")
    b(8, 9.54, 19.41, 3.54, 3.77, 3.22, "wood_edge")
    for x in (6.28, 9.72):
        b(x, 9.47, 11.91, .47, 3.11, 15.85, "wood_edge")
        b(x, 11.03, 12.26, .57, .39, 17.11, "iron_edge")
        b(x, 8.31, 11.26, .52, .47, 16.21, "iron")
    b(8, 11.30, 12.66, 1.29, .38, 17.69, "dark")
    b(8, 11.62, 12.76, .44, .36, 17.21, "iron_edge")
    for z in (4.37, 8.31, 13.79, 19.47):
        b(8, 9.49, z, 4.06, 3.85, .51, "iron")
        for x in (5.88, 10.12):
            b(x, 10.11, z, .29, .42, .35, "iron_edge")
    # Open trigger guard and the support hand's lower foregrip are real volumes.
    b(8, 6.74, 9.62, .42, 1.84, .45, "iron")
    b(8, 5.93, 8.22, .44, .39, 3.15, "iron")
    b(8, 7.06, 7.07, .44, 2.49, .45, "iron")
    b(8, 7.29, 8.83, .36, 1.24, .39, "iron_edge")
    b(8, 7.02, 14.47, 2.26, 2.41, 4.79, "wood")
    for z in (12.73, 13.74, 14.75, 15.76):
        b(8, 7.00, z, 2.42, 2.49, .24, "leather")
    # A visibly four-chamber cluster, not a flat generic crossbow silhouette.
    for i, (x, y) in enumerate(((6.70, 12.27), (9.30, 12.27), (6.70, 14.32), (9.30, 14.32))):
        b(x, y, 7.65, 2.28, 1.95, 5.40, "iron")
        b(x, y, 10.47, 2.41, 2.09, .50, "iron_edge")
        b(x, y, 10.79, 1.47, 1.29, .22, "dark")
        b(x, y, 4.77, 2.38, 2.03, .48, "iron_edge")
        if loaded and (not finale or i == 3):
            b(x, y, 10.96, .87, .75, .41, "red" if i == 3 else "silver")
            b(x, y, 5.05, 1.43, 1.19, .36, "gold" if i == 3 else "silver")
    b(8, 15.49, 6.46, 4.90, .43, 3.31, "iron")
    b(8, 15.85, 5.70, .48, .76, .47, "iron_edge")
    # Heavy curved limbs sweep sideways in a true horizontal X/Z bow plane.
    spread = 1.28 if cannon else 1
    forward = 2.10 if cannon else 0
    for sign in (-1, 1):
        nodes = [(8+sign*x*spread, 9.67, z+forward) for x, z in ((1.75, 19.40), (4.10, 19.25), (6.35, 18.50), (8.55, 17.36), (10.44, 15.67), (11.17, 13.68))]
        for a, c in zip(nodes, nodes[1:]):
            segment(parts, a, c, 1.09, "iron")
            segment(parts, (a[0], a[1]+.57, a[2]), (c[0], c[1]+.57, c[2]), .36, "iron_edge")
        tip = nodes[-1]
        b(tip[0], tip[1], tip[2], 1.43, 2.13, 1.31, "iron_edge")
        string_end = (8, 10.21, 6.66 if loaded else 13.68+forward)
        segment(parts, (tip[0], 10.21, tip[2]), string_end, .22, "string")
    if loaded:
        if finale or cannon:
            rocket(parts, 8, 11.99, 20.79+forward, 1.13 if cannon else .84)
        else:
            # Three cold steel bolts are fitted in parallel above the rail.
            for x in (7.21, 8, 8.79):
                b(x, 12.01, 17.15, .26, .25, 10.55, "silver")
                for delta, width in ((4.94, .66), (5.31, .43), (5.62, .18)):
                    b(x, 12.01, 17.15+delta, width, .30, .47, "silver")
                b(x, 12.10, 12.33, .56, .71, 1.06, "iron_edge")
    if cannon:
        # R unfolds side hinges, telescopes the rail and adds shoulder stock and
        # two support struts. The muzzle rings are supplied by actual R VFX.
        b(8, 9.50, -2.69, 4.93, 4.70, 3.88, "wood")
        b(8, 9.50, -4.88, 5.28, 5.12, .77, "iron")
        b(8, 10.44, 24.17, 4.19, 4.45, 7.26, "wood")
        for x in (5.63, 10.37):
            b(x, 10.44, 24.17, .53, 4.58, 7.65, "iron")
        for z in (21.55, 24.76, 27.57):
            b(8, 10.44, z, 5.22, 5.03, .52, "iron_edge")
        b(8, 10.44, 28.13, 4.12, 3.93, .25, "dark")
        b(8, 10.44, 28.31, 2.16, 2.02, .17, "red" if finale else "gold")
        for sign in (-1, 1):
            b(8+sign*3.75, 9.48, 19.70, 3.23, 3.45, 3.03, "iron")
            b(8+sign*3.75, 9.48, 21.30, 2.03, 2.13, .34, "iron_edge")
            segment(parts, (8+sign*3.04, 7.85, 14.05), (8+sign*5.77, 3.15, 22.11), .68, "iron")
            b(8+sign*5.77, 2.93, 22.11, 2.44, .58, 2.36, "iron_edge")
    return parts


def display(frame):
    # These frames start at the accepted projectile cue, so recoil peaks at
    # frame zero and settles in three ticks instead of kicking during windup.
    phase = [1, .52, .14, 0, 0, 0][int(frame[-1])] if "attack_" in frame else 0
    cannon = frame.startswith("cannon")
    size = .70 if cannon else .78
    # Barrel +Z and grip +Y remain 90 degrees apart in every whole-item pose.
    # Aimed arm keyframes supply shoulder rotation; these poses do not tip the
    # gun upright along the arm or use an enlarged 2D skill icon as the weapon.
    return {
        "firstperson_righthand": {"rotation": [-phase*4.2, 180, 0], "translation": [1.1, 1.9+phase*.16, -3.4+phase*1.30], "scale": [size]*3},
        "firstperson_lefthand": {"rotation": [-phase*4.2, 180, 0], "translation": [-1.1, 1.9+phase*.16, -3.4+phase*1.30], "scale": [size]*3},
        "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 1.7, .9-phase*.85], "scale": [size]*3},
        "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 1.7, .9-phase*.85], "scale": [size]*3},
        "gui": {"rotation": [21, -38, -8], "translation": [0, 0, 0], "scale": [.48 if cannon else .58]*3},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2.5, 0], "scale": [.40]*3},
        "fixed": {"rotation": [0, 90, 0], "scale": [.52]*3},
    }


def frame_state(frame):
    if frame.startswith("cannon_finale"):
        return "cannon_finale"
    if frame.startswith("cannon"):
        return "cannon"
    if frame in ("charged", "finale") or frame.startswith("charged_"):
        return "finale"
    return "empty" if frame == "empty" else "loaded"


def item(model):
    return {"hand_animation_on_swap": False, "model": {"type": "minecraft:model", "model": model}}


def metadata():
    """Shared registration, used by both this author and the roster manifest."""
    return {"name": "四膛灾厄连弩", "model": "pillager_crossbow", "family": "crossbow", "empoweredFamily": "crossbow",
            "author": "art/v7_pillager_weapon.py", "states": list(STATES), "native3d": True}


def skill_item(skill):
    return {"hand_animation_on_swap": False, "model": {
        "type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": ["firstperson_lefthand", "firstperson_righthand", "thirdperson_lefthand", "thirdperson_righthand"],
                   "model": {"type": "minecraft:model", "model": "mobarena:item/weapon/pillager/idle"}}],
        "fallback": {"type": "minecraft:model", "model": f"mobarena:item/skill/pillager/{skill}"}}}


def action(profile, frames, duration=18):
    return {"profile": profile, "duration": duration, "angleUnit": "degrees", "keyframes": frames}


def pose(time, **joints):
    return {"time": time, **joints}


def actions():
    aim = {"rightArm": {"pitch": -89, "yaw": -9, "roll": -2},
           "leftArm": {"pitch": -82, "yaw": 29, "roll": 8}, "body": {"yaw": -7}}
    recoil = copy.deepcopy(aim)
    recoil["rightArm"].update(pitch=-96, z=.7)
    recoil["leftArm"].update(pitch=-89, z=.7)
    basic = action("crossbow", [pose(0, **aim), pose(.21, **aim), pose(.36, **recoil), pose(.76, **aim), pose(1, **aim)], 15)
    slide = action("roll", [
        pose(0, **aim),
        pose(.20, root={"y": -.23, "roll": -9}, body={"pitch": 17, "yaw": -22}, rightArm={"pitch": -64, "yaw": -19}, leftArm={"pitch": -96, "yaw": 56}, rightLeg={"pitch": -72, "roll": 9}, leftLeg={"pitch": 39, "roll": -7}),
        pose(.52, root={"y": -.31, "roll": -13}, body={"pitch": 22, "yaw": -26}, rightArm={"pitch": -75, "yaw": -12}, leftArm={"pitch": -93, "yaw": 36, "x": -1.2, "z": -2.1}, rightLeg={"pitch": -79, "roll": 8}, leftLeg={"pitch": 56}),
        pose(.79, root={"y": -.11}, **aim), pose(1, **aim)], 12)
    kneel = {"root": {"y": -.25}, "head": {"pitch": -5}, "body": {"pitch": 5, "yaw": -12},
             "rightArm": {"pitch": -91, "yaw": -10, "roll": -2}, "leftArm": {"pitch": -83, "yaw": 30, "roll": 8},
             "rightLeg": {"pitch": -71, "roll": 6}, "leftLeg": {"pitch": 44, "roll": -5}}
    return {"basic": basic, "empowered": copy.deepcopy(basic), "skills": {
        "powder_bolt": action("crossbow", [pose(0, **aim), pose(.23, **aim), pose(.40, **recoil), pose(.78, **aim), pose(1, **aim)], 16),
        "smokescreen": action("throw", [pose(0, **aim), pose(.25, rightArm={"pitch": -65}, leftArm={"pitch": -151, "yaw": 39}, body={"yaw": 18}), pose(.53, rightArm={"pitch": -69}, leftArm={"pitch": -91, "yaw": 7}, body={"yaw": -13}), pose(1, **aim)], 18),
        "quick_slide": slide,
        "curtain_salvo": action("channel", [pose(0, **aim), pose(.13, **kneel), pose(.90, **kneel), pose(1, **kneel)], 120),
    }}


def preview():
    """Geometry review only, with fixed author camera and no game claims."""
    im = Image.new("RGB", (1200, 735), (224, 222, 215))
    draw = ImageDraw.Draw(im)
    draw.text((22, 14), "PILLAGER CROSSBOW | SOFTWARE / AUTHOR SPACE / NOT IN-GAME", fill=(43, 40, 36))
    yaw, pitch = math.radians(-36), math.radians(24)
    def rotate(p):
        x, y, z = p[0]-8, p[1]-9, p[2]-11
        x, z = x*math.cos(yaw)+z*math.sin(yaw), z*math.cos(yaw)-x*math.sin(yaw)
        y, z = y*math.cos(pitch)-z*math.sin(pitch), z*math.cos(pitch)+y*math.sin(pitch)
        return x, y, z
    for index, state in enumerate(STATES):
        cellx, celly = index % 3 * 400, index // 3 * 340 + 42
        draw.rectangle((cellx+10, celly, cellx+389, celly+322), fill=(237, 235, 229))
        polygons = []
        for element in geometry(state):
            x0, y0, z0 = element["from"]
            x1, y1, z1 = element["to"]
            quads = (
                ([(x0,y0,z0),(x1,y0,z0),(x1,y1,z0),(x0,y1,z0)], .69),
                ([(x1,y0,z1),(x0,y0,z1),(x0,y1,z1),(x1,y1,z1)], .96),
                ([(x1,y0,z0),(x1,y0,z1),(x1,y1,z1),(x1,y1,z0)], .82),
                ([(x0,y0,z1),(x0,y0,z0),(x0,y1,z0),(x0,y1,z1)], .59),
                ([(x0,y1,z0),(x1,y1,z0),(x1,y1,z1),(x0,y1,z1)], 1.13),
                ([(x0,y0,z1),(x1,y0,z1),(x1,y0,z0),(x0,y0,z0)], .49),
            )
            rgb = MATERIALS[next(iter(element["faces"].values()))["texture"][1:]]
            for vertices, light in quads:
                points = [rotate(p) for p in vertices]
                color = tuple(min(255, round(c*light)) for c in rgb)
                polygons.append((sum(p[2] for p in points)/4, points, color))
        for _, points, color in sorted(polygons):
            draw.polygon([(cellx+200+x*8.55, celly+155-y*8.55) for x,y,z in points], fill=color)
        draw.text((cellx+24, celly+295), f"{state.upper()} | {len(geometry(state))} CUBOIDS", fill=(48, 44, 38))
    draw.text((824, 445), "BARREL +Z / GRIP +Y", fill=(48, 44, 38))
    draw.text((824, 471), "PERPENDICULAR HOLD AXES: 90 DEGREES", fill=(48, 44, 38))
    draw.text((824, 513), "Actual ammo, reload and R state come", fill=(48, 44, 38))
    draw.text((824, 533), "from the server's PillagerRuntime lease.", fill=(48, 44, 38))
    draw.text((824, 575), "First/third-person transforms still need", fill=(48, 44, 38))
    draw.text((824, 595), "fixed-camera Minecraft acceptance.", fill=(48, 44, 38))
    out = BytesIO()
    im.save(out, "PNG")
    return out.getvalue()


def build():
    out = {}
    def put(path, value):
        out[ASSETS / path] = encoded(value)
    textures = {name: f"mobarena:item/weapon/pillager_surface/{name}" for name in MATERIALS}
    textures["particle"] = textures["iron"]
    for name, rgb in MATERIALS.items():
        out[ASSETS / f"textures/item/weapon/pillager_surface/{name}.png"] = texture(name, rgb)
    counts = {}
    for state in STATES:
        elements = geometry(state)
        counts[state] = len(elements)
        put(f"models/item/weapon/pillager/{state}_shape.json", {"ambientocclusion": False, "textures": textures, "elements": elements})
    for frame in FRAMES:
        model = f"mobarena:item/weapon/pillager/{frame}"
        put(f"models/item/weapon/pillager/{frame}.json", {"parent": f"mobarena:item/weapon/pillager/{frame_state(frame)}_shape", "display": display(frame)})
        put(f"items/weapon/pillager/{frame}.json", item(model))
    put("items/kit/pillager/basic.json", item("mobarena:item/weapon/pillager/idle"))
    put("items/pillager_crossbow.json", item("mobarena:item/weapon/pillager/idle"))
    roles = {"magazine": "passive", "powder_bolt": "q", "smokescreen": "w", "quick_slide": "e", "curtain_salvo": "r"}
    for skill in (*roles, "finale_round"):
        put(f"models/item/skill/pillager/{skill}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mobarena:item/skill/pillager/{skill}"}})
        put(f"items/skill_icon/pillager/{skill}.json", skill_item(skill))
        if skill in roles:
            put(f"items/kit/pillager/{roles[skill]}.json", skill_item(skill))
    for state, charged in (("normal", False), ("charged", True)):
        parts = []
        if charged:
            rocket(parts, 8, 8, 8, 1.32)
        else:
            for x in (6.75, 8, 9.25):
                parts.append(box(x, 8, 8, .27, .28, 10.0, "silver"))
                for z, w in ((13.1, .82), (13.6, .53), (14.03, .22)):
                    parts.append(box(x, 8, z, w, .38, .55, "silver"))
                parts.append(box(x, 8, 3.83, .84, 1.05, 1.39, "iron_edge"))
        put(f"models/item/basic_projectile/pillager/{state}.json", {"ambientocclusion": False, "textures": textures, "elements": parts})
        put(f"items/basic_projectile/pillager/{state}.json", item(f"mobarena:item/basic_projectile/pillager/{state}"))
    put("pillager_weapon_actions.json", actions())
    out[FULLMOD / "tools/v7_pillager_actions.json"] = encoded(actions())
    put("pillager_weapon.json", {"version": 1, "hero": "pillager", "model": "pillager_crossbow", "family": "crossbow", "empoweredFamily": "crossbow", "holdAxes": {"barrel": [0, 0, 1], "grip": [0, 1, 0], "angleDegrees": 90},
        "states": {"reload": "weapon/pillager/empty", "loaded": "weapon/pillager/loaded", "finale": "weapon/pillager/finale", "deployed": "weapon/pillager/cannon", "deployedFinale": "weapon/pillager/cannon_finale"},
        "cuboids": counts, "references": ["docs/art-concepts/armor-3views/34-pillager-3view.jpg", "docs/art-concepts/skill-forms/34-pillager-skill-forms.jpg"], "authority": "PillagerRuntime state projection; never infer ammunition from animation", "validation": "AUTHOR SPACE; native item transforms require fixed-camera in-game acceptance"})
    return out


def validate(outputs):
    total = 0
    def require(path):
        if path not in outputs and not path.is_file():
            raise ValueError(f"Missing Pillager resource dependency: {path.relative_to(FULLMOD)}")
    def references(value):
        if isinstance(value, dict):
            for key, child in value.items():
                if key in ("parent", "model") and isinstance(child, str) and child.startswith("mobarena:"):
                    require(ASSETS / "models" / (child.split(":", 1)[1] + ".json"))
                elif key == "textures" and isinstance(child, dict):
                    for texture_ref in child.values():
                        if texture_ref.startswith("mobarena:"):
                            require(ASSETS / "textures" / (texture_ref.split(":", 1)[1] + ".png"))
                else:
                    references(child)
        elif isinstance(value, list):
            for child in value:
                references(child)
    for path, data in outputs.items():
        if path.suffix != ".json":
            continue
        value = json.loads(data)
        if "models" in path.parts or "items" in path.parts:
            references(value)
        for el in value.get("elements", []):
            if any(a >= b for a, b in zip(el["from"], el["to"])):
                raise ValueError(f"Degenerate cuboid: {path}")
            if min(el["from"]) < -16 or max(el["to"]) > 32:
                raise ValueError(f"Native item bounds exceeded: {path}")
            total += 1
    return total


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--preview", action="store_true", help="Render a crossbow contact sheet under target/art")
    parser.add_argument("--bind", action="store_true", help="Merge only Pillager weapon metadata into arena_art.json")
    args = parser.parse_args()
    outputs = build()
    cuboids = validate(outputs)
    if args.preview:
        target = FULLMOD.parent / "target/art/pillager-weapon.png"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(preview())
        if not args.check:
            print(f"Rendered {target}")
            return
    for path, data in outputs.items():
        if args.check:
            if not path.is_file() or path.read_bytes() != data:
                raise ValueError(f"Missing/stale Pillager weapon asset: {path.relative_to(FULLMOD)}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    if args.bind:
        path = ASSETS / "arena_art.json"
        art = json.loads(path.read_text(encoding="utf-8"))
        entry = metadata()
        slots = {"passive": "magazine", "q": "powder_bolt", "w": "smokescreen", "e": "quick_slide", "r": "curtain_salvo"}
        if args.check:
            if art.get("weapons", {}).get("pillager") != entry or art.get("skillSlots", {}).get("pillager") != slots:
                raise ValueError("Stale Pillager arena_art weapon binding")
        else:
            art.setdefault("weapons", {})["pillager"] = entry
            art.setdefault("skillSlots", {})["pillager"] = slots
            path.write_bytes(encoded(art))
    print(f"Verified {len(outputs)} Pillager weapon assets; {cuboids} native cuboids, perpendicular hold axes.")


if __name__ == "__main__":
    main()
