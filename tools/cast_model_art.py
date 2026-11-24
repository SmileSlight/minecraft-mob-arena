"""Public cast models. Model coordinates are sixteenths of a block around (8,8,8)."""
import argparse
from collections import defaultdict
from itertools import product
import json
import math
from pathlib import Path

from skill_hud import canvas, png
from cast_motifs import PROFILES, species_motifs


FACES = ("down", "up", "north", "south", "east", "west")
# Four 16x16 pixel samples in one 32px atlas: carved body, pale edge, bindings and luminous inset.
SWATCHES = ((0, 0, 8, 8), (8, 0, 16, 8), (0, 8, 8, 16), (8, 8, 16, 16))
MOTIONS = {"pulse", "rise", "orbit", "thrust", "wing", "coil", "shatter", "bloom"}


def swatches(colors):
    palette = [tuple(bytes.fromhex(value)) + (255,) for value in colors]
    rows = canvas()
    for y in range(32):
        for x in range(32):
            u, v = x % 16, y % 16
            grain = (u * 3 + v // 5 + (v // 7) * 2) % 13
            if y < 16:
                tone = (1 if grain < 3 else 3 if grain > 10 else 2)
                if x >= 16:
                    tone = 3 if grain > 2 else 2
                if (u, v) in {(4, 5), (5, 6), (5, 7), (6, 8), (12, 12), (11, 13)}:
                    tone = 1
            elif x < 16:
                tone = (4, 4, 1, 0, 4, 2)[(u + v // 2) % 6]
            else:
                tone = 3 if (u + 2 * v) % 11 < 2 else 5
            rows[y][x * 4:x * 4 + 4] = bytes(palette[tone])
    return png(rows)


def box(x, y, z, w, h, d, swatch=0, rot=None):
    low = [round(v, 3) for v in (x-w/2, y-h/2, z-d/2)]
    high = [round(v, 3) for v in (x+w/2, y+h/2, z+d/2)]
    element = {"from": low, "to": high, "faces": {
        face: {"texture": "#ink", "uv": SWATCHES[swatch]} for face in FACES}}
    if rot:
        axis, angle = rot
        element["rotation"] = {"origin": [round(v, 3) for v in (x, y, z)],
                               "axis": axis, "angle": angle}
    return element


def boomerang():
    parts = [box(8, 8, 4.7, 4.2, 2.8, 5, 2), box(8, 9.4, 4.7, 2.4, .6, 2.4, 3)]
    for sign in (-1, 1):
        angle = sign * 45
        parts += [box(8 + sign*3.6, 8, 7.8, 3.4, 2.2, 8.3, rot=("y", angle)),
                  box(8 + sign*4.1, 8, 8.3, 3.8, 2.55, 1, 2, ("y", angle)),
                  box(8 + sign*6.9, 8, 12.2, 2.6, 1.7, 5.4, 1, ("y", sign*22.5)),
                  box(8 + sign*7.8, 8, 15.4, 1.3, 1.3, 3.2, 1)]
    return parts


def palisade():
    parts = []
    for i in range(7):
        angle = 2 * math.pi * i / 7
        x, z = 8 + math.sin(angle)*21, 8 + math.cos(angle)*21
        height = (18.5, 12, 20, 15, 17, 13, 16)[i]
        girth = (1, .84, 1.12, .92, 1.02, .88, .98)[i]
        group = [box(x, 9.3, z, 4.5*girth, 2.6, 4.5*girth, 2),
                 box(x-.7, 10.9, z, 2.8*girth, 3, 3.9*girth),
                 box(x+1, 11.3, z, 2.2*girth, 3.5, 3.2*girth, 1),
                 box(x, 8 + height*.45, z, 2.65*girth, height*.8, 2.6*girth),
                 box(x, 8 + height*.33, z, 3.05*girth, 1, 2.95*girth, 2),
                 box(x, 8 + height*.76, z, 2.05*girth, height*.34, 1.95*girth, 1),
                 box(x+.22, 8 + height*.94, z+.1, 1.1*girth, height*.2, 1.05*girth, 1)]
        # Several points lean tangentially. Keep each rooted inside the damaging annulus.
        if i in (1, 3, 6):
            axis, tilt = (("z", -22.5) if i == 1 else ("x", 22.5 if i == 3 else -22.5))
            pivot = [round(x, 3), 11, round(z, 3)]
            for piece in group[3:]:
                piece["rotation"] = {"origin": pivot, "axis": axis, "angle": tilt}
        parts.extend(group)
    return parts


def shapes():
    b = box
    diamond = [b(8, 8, 8, 7, 8, 7, 0, ("y", 45)), b(8, 13, 8, 4.6, 3, 4.6, 1, ("y", 45)),
               b(8, 15.3, 8, 2, 1.8, 2, 3), b(8, 3.5, 8, 4.6, 2.4, 4.6, 2, ("y", 45))]
    fang, wings, slash, trident = [], [], [], []
    for side in (-1, 1):
        fang += [b(8+side*5.5, 9.5, 8, 3.2, 4, 9, 0, ("y", -side*22.5)),
                 b(8+side*6.5, 7, 10.5, 1.5, 4.5, 2.4, 1, ("x", -22.5)),
                 b(8+side*5.1, 7.8, 6, 1.3, 3, 1.6, 1)]
        wings += [b(8+side*5, 9, 8, 10, 1.6, 4.8, 0, ("z", side*22.5)),
                  b(8+side*8.8, 11, 5, 2.4, 1.4, 7, 1, ("y", side*22.5)),
                  b(8+side*6.4, 10, 4.7, 2, 1.4, 6.5, 0, ("y", side*22.5)),
                  b(8+side*3.8, 9.2, 5, 1.7, 1.4, 5.4, 3)]
        slash += [b(8+side*5.5, 8, 8, 8, 1.5, 3.3, 0, ("y", -side*22.5)),
                  b(8+side*9, 8, 5, 4, 1, 1.8, 1, ("y", -side*45))]
        trident += [b(8+side*3.9, 8, 11, 1.3, 1.5, 7, 1),
                    b(8+side*2, 8, 8, 4.8, 1.8, 1.8, 0)]
    slash.append(b(8, 8, 9.3, 5, 1.7, 3.1, 1))
    core = [b(8, 8, 8, 6.5, 6, 6.5, 0), b(8, 8, 8, 7, 2, 7, 2)]
    seal, reef, bloom, web, burst = [], [], [], [], []
    for i in range(8):
        a = i*math.pi/4
        x, z = 8+math.sin(a)*7, 8+math.cos(a)*7
        axis = ("y", 45 if i % 4 == 1 else -45) if i%2 else None
        w, d = (5.7, 1.3) if i%4 in (0, 1, 3) else (1.3, 5.7)
        seal += [b(x, 8.5, z, w, .8, d, 1, axis), b(x, 9, z, 1.25, 1.4, 1.25, 3)]
        reef += [b(x, 10.4, z, 2, 4.8, 2, 0), b(x, 13.5, z, 1.1, 1.8, 1.1, 1)]
        bloom += [b(x, 8.8+i%2*.6, z, 3, 1.8, 3, i%2), b(x, 9.9+i%2*.6, z, 1.3, .65, 1.3, 3)]
        burst += [b(x, 8+i%2, z, 2.5, 2, 2.5, 0), b(x, 10+i%2, z, 1.2, 2.2, 1.2, 3)]
    for i in range(4):
        rot = ("y", 45 if i == 1 else -45) if i%2 else None
        web.append(b(8, 8.35, 8, 18 if i != 2 else .55, .35, .55 if i != 2 else 18, 1, rot))
    for side in (-1, 1):
        web.extend([b(8+side*3.9, 8.4, 8, .55, .5, 8, 0), b(8, 8.4, 8+side*3.9, 8, .5, .55, 0)])
    bolt = [b(8, 8, 7, 1.3, 1.3, 14, 2), b(8, 8, 14, 4, 1.8, 3.8, 0, ("y", 45)),
            b(8, 8, 16, 1.3, 1.2, 2.5, 1), b(8, 8, 1.4, 3.6, .75, 4.2, 1), b(8, 8, 1.4, .75, 3.6, 4.2, 1)]
    sword = [b(8, 4, 8, 1.7, 5, 1.7, 2), b(8, 6.2, 8, 6.5, 1.4, 2, 3),
             b(8, 11.4, 8, 3.3, 9, 1.3, 0), b(9.4, 11.4, 8, .65, 9, 1.3, 1), b(8.6, 16.4, 8, 1.9, 1.5, 1.3, 1)]
    skull = [b(8, 9.5, 8, 9, 7.5, 8, 0), b(8, 5.2, 9.3, 6, 2, 5.1, 1),
             b(5.7, 9.6, 12.1, 2.4, 2, .6, 2), b(10.3, 9.6, 12.1, 2.4, 2, .6, 2),
             b(5.7, 9.5, 12.45, 1, .9, .3, 3), b(10.3, 9.5, 12.45, 1, .9, .3, 3)]
    chain = []
    for i in range(3):
        z = 3+i*5
        for side in (-1, 1):
            chain += ([b(8+2*side, 8, z, 1, 1.2, 5, 0), b(8, 8, z+2*side, 4.6, 1.2, 1, 1)] if i%2 == 0
                      else [b(8, 8+2*side, z, 1.2, 1, 5, 1), b(8, 8, z+2*side, 1.2, 4.6, 1, 0)])
    wards = [b(8, 8, 8, 8, 9, 1.6, 0), b(8, 8, 9, 5, 5, 1, 3, ("z", 45)),
             b(8, 13, 8, 9, 1.5, 2, 1), b(8, 2.8, 8, 5.5, 2, 1.6, 2)]
    fault = [b(8+x, 8.6+h/2, 8+z, w, h, w, i%2, ("z", -22.5 if i%2 else 22.5))
             for i,(x,z,h,w) in enumerate([(-6,-2,4,3),(-3,0,6,3),(0,1,8,3.4),(3.4,1,5,3),(6,3,3.6,2.8)])]
    swarm = [b(8+x, 8+y, 8+z, 3.2, 2, 4.3, 0, ("y", 22.5 if i%2 else -22.5))
             for i,(x,y,z) in enumerate([(-5,1,2),(3,-1,4),(0,2,-1),(5,0,-2),(-2,0,-5)])]
    fireball = [b(8, 8, 8, 10, 10, 10, 2),
                b(8, 8, 8, 12, 6, 7, 0), b(8, 8, 8, 6, 12, 6, 3), b(8, 8, 8, 6, 6, 12, 3),
                b(7.4, 8.8, 14.05, 4.8, 2.6, .55, 2, ("z", 22.5)),
                b(11, 13.2, 8, 2.2, 3.6, 2.8, 3, ("z", -22.5)),
                b(5.8, 12.9, 6.4, 2.2, 5.2, 2.4, 1, ("z", -22.5))]
    glob = [b(8, 8, 8, 10, 9, 10, 0), b(8, 8, 8, 12, 6.5, 7, 0),
            b(8, 8, 8, 7, 6.5, 12, 0), b(8, 13.2, 8, 6.8, 1.5, 6.8, 1),
            b(6, 10, 14.05, 2.4, 1.6, .35, 3)]
    pickup = [b(8, 7.8, 8, 12, 5.6, 10, 0), b(8, 10.8, 8, 8.8, 3.5, 7, 0),
              b(8, 13, 8, 4.8, 2.5, 4, 1), b(6.4, 11.8, 11.7, 2.1, .9, .55, 3)]
    springpad = [b(8, 8.7, 8, 16, 1.4, 15, 2), b(8, 9.9, 8, 12, 1.2, 12, 0),
                 b(8, 11, 8, 14.6, 1.6, 13.6, 0), b(8, 12.3, 8, 10.5, 1.3, 10, 1),
                 b(8, 13, 8, 4.6, .3, 4.6, 3, ("y", 45))]
    geometry = {
        "fireball": fireball, "glob": glob, "pickup": pickup, "springpad": springpad,
        "boomerang": boomerang(), "palisade": palisade(), "palisade_core": [
            b(8,9.5,8,15,3,14,2), b(8,12.5,8,12,5,12,0,("y",22.5)),
            b(8,19,8,8,12,8,0), b(8,18,8,9.8,1.6,9.8,2), b(8,21,8,9,1.2,9,2),
            b(8.5,25,8,6,7,6,1), b(9,29,8,3,4,3,1),
            b(4.7,21,8,2.3,7,3,0,("z",22.5)), b(11,23,8,2.5,7,3,1,("z",-22.5)),
            b(8,13,13.8,3.4,3,1,3)], "wing": wings, "fang": fang,
        "bow": slash + [b(8, 8, 4, 16, .45, .45, 2)], "slash": slash, "fault": fault,
        "crown": seal + reef[::2], "swarm": swarm, "mine": core + [b(9, 13, 8, 1.5, 4, 1.5, 2, ("z", -22.5)), b(9.9, 15, 8, 1.6, 1.5, 1.6, 3)],
        "burst": burst+core, "ward": wards, "rift": seal+fault, "crystal": diamond, "skull": skull,
        "crest": wards+[b(8, 15, 8, 1.7, 3.1, 1.7, 3)], "reef": reef, "chain": chain,
        "beam": [b(8, 8, 8, 1.7, 1.7, 16, 3), b(8, 8, 7.6, 3.5, 3.5, 2.3, 0, ("z", 45)),
                 b(8, 8, 3.5, 2.9, 2.9, 1.4, 1, ("z", 45))],
        "bolt": bolt, "sword": sword, "trident": trident+[b(8, 8, 7, 1.55, 1.55, 19, 0)],
        "seal": seal, "web": web+seal, "bloom": bloom+[b(8, 9, 8, 4.5, 3, 4.5, 3)],
        "block": core+[b(8, 11, 8, 4.4, 1.3, 4.4, 3)],
        "axe": [b(8, 8, 8, 1.9, 16, 1.9, 2), b(5.8, 12.8, 8, 5.6, 3.4, 2.4, 0),
                b(3, 11.6, 8, 2.8, 6.5, 2.3, 1, ("z", -22.5)), b(10, 13, 8, 3, 2.4, 2.5, 3)]
    }
    motifs = species_motifs(b, geometry)
    for name, pieces in motifs.items():
        if PROFILES.get(name, {}).get("grounded"):
            # Ground art uses y=8 as its floor; translate rotation pivots with the mesh.
            lift = -model_bounds(pieces)[1]*16
            for piece in pieces:
                for key in ("from", "to"):
                    piece[key][1] = round(piece[key][1] + lift, 6)
                if "rotation" in piece:
                    piece["rotation"]["origin"][1] = round(piece["rotation"]["origin"][1] + lift, 6)
    geometry.update(motifs)
    return geometry


def model_bounds(pieces):
    vertices = []
    for piece in pieces:
        for point in product(*zip(piece["from"], piece["to"])):
            rotation = piece.get("rotation")
            if rotation:
                origin = rotation["origin"]
                x, y, z = (point[i] - origin[i] for i in range(3))
                angle = math.radians(rotation["angle"])
                c, s = math.cos(angle), math.sin(angle)
                if rotation["axis"] == "x":
                    point = (x, c*y-s*z, s*y+c*z)
                elif rotation["axis"] == "y":
                    point = (c*x+s*z, y, -s*x+c*z)
                else:
                    point = (c*x-s*y, s*x+c*y, z)
                point = tuple(point[i] + origin[i] for i in range(3))
            vertices.append(tuple((point[i]-8)/16 for i in range(3)))
    # Expand rather than round inward: these bounds are used for client display culling.
    low = [math.floor(min(point[i] for point in vertices)*1e6)/1e6 for i in range(3)]
    high = [math.ceil(max(point[i] for point in vertices)*1e6)/1e6 for i in range(3)]
    return low + high


def validate_cast_assets(catalog, geometry):
    for shape, pieces in geometry.items():
        if not 1 <= len(pieces) <= 64:
            raise ValueError(f"{shape}: expected 1..64 elements")
        for piece in pieces:
            if len(piece["from"]) != 3 or len(piece["to"]) != 3:
                raise ValueError(f"{shape}: expected three element coordinates")
            for low, high in zip(piece["from"], piece["to"]):
                if not math.isfinite(low) or not math.isfinite(high) or not -16 <= low < high <= 32:
                    raise ValueError(f"{shape}: invalid element coordinates {piece}")
            rotation = piece.get("rotation")
            if rotation and (rotation["axis"] not in ("x", "y", "z") or
                             rotation["angle"] not in (-45, -22.5, 0, 22.5, 45) or
                             len(rotation["origin"]) != 3 or
                             not all(math.isfinite(v) for v in rotation["origin"])):
                raise ValueError(f"{shape}: invalid element rotation {rotation}")
    for hero, theme in catalog.items():
        materials = set(theme["skills"].values()) | set(theme.get("objects", {}))
        if materials - set(geometry):
            raise ValueError(f"{hero}: unknown cast shapes {materials - set(geometry)}")
        for shape, profile in theme.get("profiles", {}).items():
            if shape not in theme["skills"].values():
                raise ValueError(f"{hero}/{shape}: profile does not belong to a skill binding")
            scale = profile.get("scale")
            lift = profile.get("lift")
            if (type(profile.get("grounded")) is not bool or profile.get("motion") not in MOTIONS or
                    type(lift) not in (int, float) or not math.isfinite(lift) or not 0 <= lift <= 1 or
                    not isinstance(scale, list) or len(scale) != 3 or
                    not all(type(v) in (int, float) and math.isfinite(v) and .2 <= v <= 2 for v in scale)):
                raise ValueError(f"{hero}/{shape}: invalid motion profile {profile}")
            bounds = profile.get("bounds")
            if bounds is not None:
                if (not isinstance(bounds, list) or len(bounds) != 6 or
                        not all(type(v) in (int, float) and math.isfinite(v) for v in bounds) or
                        any(bounds[i] >= bounds[i+3] for i in range(3))):
                    raise ValueError(f"{hero}/{shape}: invalid culling bounds {bounds}")
                actual = model_bounds(geometry[shape])
                if any(bounds[i] > actual[i]+1e-6 or bounds[i+3] < actual[i+3]-1e-6 for i in range(3)):
                    raise ValueError(f"{hero}/{shape}: culling bounds exclude part of its mesh; expected {actual}")


def add_cast_models(entries, encode, core, roster):
    root = "assets/mobarena/"
    catalog = json.loads((core / "cast-models.json").read_text(encoding="utf8"))
    expected = {(p, s) for p, hero in roster.items() for s, skill in hero["skills"].items()
                if skill["trigger"] in ("cast", "variant")}
    bound = {(p, s) for p, hero in catalog.items() for s in hero["skills"]}
    if expected != bound:
        raise ValueError(f"Cast bindings differ from playable skills: {expected ^ bound}")
    geometry = shapes()
    validate_cast_assets(catalog, geometry)
    for shape, pieces in geometry.items():
        entries[root+f"models/item/cast/shape/{shape}.json"] = encode({"ambientocclusion": False, "elements": pieces})
    by_item = defaultdict(list)
    for hero, theme in catalog.items():
        atlas = f"mobarena:item/cast/{hero}"
        entries[root+f"textures/item/cast/{hero}.png"] = swatches(theme["colors"])
        materials = {shape: theme["item"] for shape in theme["skills"].values()}
        materials.update(theme.get("objects", {}))
        for shape, item in sorted(materials.items()):
            if shape not in geometry:
                raise ValueError(f"Unknown cast model {hero}/{shape}")
            ref = f"mobarena:item/cast/{hero}/{shape}"
            entries[root+f"models/item/cast/{hero}/{shape}.json"] = encode({
                "parent": f"mobarena:item/cast/shape/{shape}", "textures": {"ink": atlas, "particle": atlas}})
            by_item[item].append({"when": f"mobarena:{hero}/{shape}",
                                  "model": {"type":"minecraft:model", "model":ref}})
    for item, cases in by_item.items():
        fallback = "block/slime_block" if item == "slime_block" else f"item/{item}"
        entries[f"assets/minecraft/items/{item}.json"] = encode({"model": {
            "type":"minecraft:select", "property":"minecraft:custom_model_data", "cases":cases,
            "fallback":{"type":"minecraft:model", "model":f"minecraft:{fallback}"}}})


def main():
    parser = argparse.ArgumentParser(description="Inspect cast geometry without generating a pack or editing files")
    parser.add_argument("--bounds", action="store_true", help="Print current raw culling bounds by bound skill shape")
    args = parser.parse_args()
    core = Path(__file__).resolve().parents[1] / "mob-core/src/main/resources"
    catalog = json.loads((core / "cast-models.json").read_text(encoding="utf8"))
    geometry = shapes()
    if args.bounds:
        names = {shape for theme in catalog.values() for shape in theme["skills"].values()
                 if shape not in ("boomerang", "palisade")}
        print(json.dumps({shape: model_bounds(geometry[shape]) for shape in sorted(names)}, indent=2))
        return
    validate_cast_assets(catalog, geometry)
    bindings = sum(len(theme["skills"]) for theme in catalog.values())
    print(f"{len(catalog)} professions, {bindings} cast bindings, {len(geometry)} shapes: valid")


if __name__ == "__main__":
    main()
