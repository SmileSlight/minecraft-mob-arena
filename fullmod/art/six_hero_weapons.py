"""Build the six reworked weapons. Run after legacy kit generators.

Wrist-local coordinates, grip at zero. Holding points down -Z; projectile
rendering maps +Z to velocity. Each attack frame shares one static grip mesh.
"""
import argparse
import json
from pathlib import Path
from PIL import Image

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena"
# Four groups of 4 values: grip, metal, element, empowered element.
PALETTES = {
    "stray": ("ice_lance", "冰晶护翼展开，矛尖凝霜", "122335 253951 456081 6d96b6 445d87 7796b8 b6cfdf f6feff 1d6ea9 2fabe4 75d2ff cdf8ff 4350b4 687fff 8decff ffffff"),
    "bogged": ("blowgun", "毒囊鼓起，荧光孢针出膛", "1d1f1a 423628 7a6047 b38b5c 534120 807539 b4a860 f0ca83 22412b 478331 83c42b c6ff65 482452 8f3b96 e169c6 ffd5f1"),
    "parched": ("twin_flintlocks", "扳机回落，双铳喷出赤阳火舌", "251a1e 583029 93442f c56639 613418 af6220 eaac46 fbe09b 20242e 484754 786b66 bfa287 9b2518 f3671f ffb632 fff7a2"),
    "illusioner": ("prism_blade", "飞棱解锁，镜面分瓣", "15112e 332653 534781 8176bd 423d76 756b9d b7b3d8 efedff 282584 443ed8 937aff e5beff 214990 2a9bbe 69e7fa eaffff"),
    "creeper": ("phosphor_beam", "磷火聚束，导管喷出幽焰", "152022 243031 3f5143 657767 46301f 875538 c38f43 ffdf81 1e5022 4b8f20 94ca22 dfff53 056852 17bb74 76ff8a dbffcb"),
    "charged_creeper": ("lightning_claw", "电弧沿爪尖分叉", "0b1225 182541 293f56 3f6477 2c3751 505c8f 93b0d8 dcebff 14337a 146db5 36d4f3 ccffff 38228f 7042e5 a493ff fcfaff"),
}
HANDS = [f"{person}person_{side}hand" for person in ("first", "third") for side in ("left", "right")]


def write(path, data, pretty=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    style = dict(indent=2) if pretty else dict(separators=(",", ":"))
    path.write_text(json.dumps(data, ensure_ascii=False, **style) + "\n", encoding="utf-8", newline="\n")


def atlas(path, palette):
    image = Image.new("RGB", (64, 64))
    for index, color in enumerate(palette.split()):
        rgb = bytes.fromhex(color)
        for u in range(16):
            for v in range(16):
                grain = ((u * 7 + v * 11 + v // 3) % 11) - 5
                rim = 12 if u == 1 or v == 1 else -10 if u == 14 or v == 14 else 0
                pixel = tuple(max(0, min(255, c + grain + rim)) for c in rgb)
                image.putpixel((index % 4 * 16 + u, index // 4 * 16 + v), pixel)
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


def box(x, y, z, w, h, length, tint, axis=None, angle=0, glow=0):
    lo, hi = [], []
    for center, size in zip((x, y, z), (w, h, length)):
        lo.append(round(8 + center - size / 2, 3))
        hi.append(round(8 + center + size / 2, 3))
    assert all(-16 <= a < b <= 32 for a, b in zip(lo, hi))
    faces = {}
    for face, delta in zip(("down", "up", "east", "west", "north", "south"), (-1, 1, 0, 0, 1, -1)):
        i = tint // 4 * 4 + max(0, min(3, tint % 4 + delta))
        u, v = i % 4 * 4, i // 4 * 4
        faces[face] = {"texture": "#surface", "uv": [u + .25, v + .25, u + 3.75, v + 3.75]}
    res = {"from": lo, "to": hi, "faces": faces}
    if angle:
        res["rotation"] = dict(origin=[round(8 + c, 3) for c in (x, y, z)], axis=axis, angle=angle)
    if glow:
        res["light_emission"] = glow
    return res


def body(hero):
    if hero == "stray":
        yield box(0, 0, -4.3, 1.15, 1.15, 15.5, 2, "z", 45)
        for z in (-10, -8.2, -2, 1.8, 3.25):
            yield box(0, 0, z, 1.6, 1.6, .54, 6, "z", 45)
        yield box(0, 0, -12, 2, 2, 5.2, 9, "z", 45, 4)
        for i in (-1, 1):
            yield box(i * .79, 0, -15.2, .97, .76, 4.55, 10, "y", i * 22.5, 7)
            yield box(0, i * .65, -14.9, .55, .85, 4.2, 9, "x", -i * 22.5, 5)
        yield box(0, 0, -16.4, .62, .62, 3.9, 11, "z", 45, 10)
    elif hero == "bogged":
        for i in (-1, 1):
            yield box(i * .5, 0, -4.5, .52, 1.28, 14.2, 2)
            yield box(0, i * .5, -4.5, .56, .5, 14.2, 1)
            yield box(i * 1.27, .54, -7.3, .6, .4, 2.4, 9, "y", -i * 22.5)
        for z in (2.25, 1.5, -2.5, -4.9, -5.65, -9, -10.65):
            yield box(0, 0, z, 1.84, 1.84, .39, 6 if z > -10 else 10, "z", 45)
        yield box(0, -1.02, -4.12, 1.08, 1.4, .72, 5)
        yield box(0, 0, -11.64, 1.43, 1.43, .12, 0)
    elif hero == "parched":
        yield box(0, -.1, .05, 1.56, 4.39, 1.63, 2, "x", -22.5)
        yield box(0, -2.15, .92, 1.86, 1.18, 2.2, 6, "x", -22.5)
        yield box(0, 1.39, -3.68, 1.85, 1.3, 8.2, 1)
        yield box(0, 2.36, -5.35, 1.34, 1.36, 8.63, 9, "z", 45)
        yield box(0, 2.36, -9.8, 1.89, 1.91, 1.21, 6, "z", 45)
        yield box(0, 2.36, -10.43, 1.16, 1.16, .09, 8, "z", 45)
        yield box(0, 3.32, -8.8, .36, .82, .69, 7)
        yield box(0, .49, -2.95, .46, 2, .47, 5, "x", 22.5)
        yield box(0, -.41, -1.29, .5, .44, 2.57, 6)
        for i in (-1, 1):
            yield box(i * .96, 1.92, -2.2, .32, 1.27, 4.33, 5)
            yield box(i * 1.19, 1.91, -2.25, .16, .96, .96, 13, "x", 45, 5)
    elif hero == "illusioner":
        yield box(0, 0, -.56, 1.04, 1.04, 5.62, 1, "z", 45)
        yield box(0, 0, -3.72, 2.66, .67, 2.66, 5, "y", 45)
        yield box(0, 0, -7.67, .77, .77, 8.55, 10, "z", 45, 5)
        for i in (-1, 1):
            yield box(i * 1.34, 0, -8.25, 1.55, .48, 7.2, 9, "y", i * 22.5, 3)
            yield box(i * 2.15, 0, -3.97, .8, .73, 3.29, 6, "y", -i * 45)
            yield box(i * 1.81, 0, -8.15, .41, .61, 7.4, 7, "y", i * 22.5)
    elif hero == "creeper":
        yield box(0, 0, -.05, 2.75, 2.75, 4.76, 1, "z", 45)
        for i in (-1, 1):
            yield box(i * 1.96, .2, -2.5, .95, 1.87, 5.75, 5)
            yield box(0, i * 1.94, -2.9, 1.87, .9, 5.46, 2)
        for z in (-4.85, -1.44, 1.45):
            yield box(0, 0, z, 3.56, 3.56, .64, 5, "z", 45)
        yield box(0, 0, -5.22, 2.96, 2.96, .17, 0, "z", 45)
    else:
        yield box(0, 0, 0, 4.7, 2.62, 3.73, 1)
        yield box(0, 1.17, 0, 3.42, .84, 3.42, 5, "y", 45)
        yield box(0, 1.8, 0, 1.64, .64, 1.64, 10, "y", 45, 9)
        for i in (-1, 0, 1):
            yield box(i * 1.76, .2, -2.21, 1.16, 1.16, 3.28, 5, "z", 45)
            yield box(i * 1.76, -.41, -4.49, .71, .91, 2.61, 6, "x", -22.5)


def mechanism(hero, charged, frame):
    # Wind-up, impact at frame four, recovery.
    pull = (.19, .43, .72, 1, .47, .14, 0)[frame]
    shot = frame == 4
    c = 14 if charged else 10
    if hero == "stray":
        for i in (-1, 1):
            yield box(i * (1.36 + pull), 0, -9.65 + pull, .68, .76, 5.2, c,
                      "y", i * 22.5, 11)
            yield box(0, i * (1.45 + pull * .36), -11, .63, .4, 4.55, c + 1, "x", -i * 22.5, 10)
    elif hero == "bogged":
        q = 1.69 + pull * .6
        yield box(0, -2.22, -4.12, q, q + .3, q, c - 1, "y", 45, 6)
        yield box(0, -2.12, -4.12, q + .42, .31, q + .42, 6, "y", 45)
        yield box(0, 0, -11.9 - pull * .36, .44, .44, 1.58 if shot else .46, c + 1, "z", 45, 9)
    elif hero == "parched":
        yield box(0, 3.12, -.51 + .84 * pull, .63, 1.91, .77, 9, "x", 45 if not shot else -22.5)
        yield box(0, 3.76, -.37 + .84 * pull, .84, .57, 1.3, 14 if charged else 6)
        if shot:
            yield box(0, 2.36, -11.9, 1.37, 1.37, 4.26, 15, "z", 45, 15)
            for i in (-1, 1):
                yield box(0, 2.36 + i * .96, -11.54, .47, .67, 3.57, 14, "x", i * 45, 13)
    elif hero == "illusioner":
        for i in (-1, 1):
            yield box(0, i * (.56 + pull * .36), -4.34, 1.95, .43, 1.95, c + 1, "y", 45, 13)
            yield box(i * (2.51 + pull), 0, -7.71 + pull, .87, .71, 4.31, c, "y", i * 22.5, 9)
    elif hero == "creeper":
        yield box(0, 0, -5.43 - pull * .34, 1.48, 1.48, 4.12 if shot else .75, c + 1, "z", 45, 15)
        for i in (-1, 1):
            yield box(i * 1.31, i * 1.31, -3.14 - pull, .43, .43, 4.8, c, "z", 45, 11)
    else:
        for i in (-1, 0, 1):
            yield box(i * 1.76, -.92, -5.01 - pull, .53, .56, 3.63, c, "x", -22.5, 14)
            yield box(i * 1.76, -1.72, -6.17 - pull, .33, 1.96, .36, c + 1, "x", 22.5, 14)


def projectile(hero, charged):
    c = 14 if charged else 10
    if hero == "stray":
        yield box(0, 0, 0, 1.43, 1.43, 11, c, "z", 45, 10)
        for i in (-1, 1):
            yield box(i * .97, 0, 3.7, 1.4, 1.1, 5.62, c + 1, "y", -i * 22.5, 12)
            yield box(0, i * .84, -2.95, .67, .67, 4.47, 9, "x", i * 22.5, 6)
    elif hero == "bogged":
        yield box(0, 0, 0, .68, .68, 8.13, 6, "z", 45)
        yield box(0, 0, 2.24, 1.44, 1.44, 2.96, c, "z", 45, 10)
        yield box(0, 0, 4.11, .41, .41, 1.89, c + 1, "z", 45, 9)
        for i in (-1, 1):
            yield box(i * .75, 0, -2.84, 1.02, .41, 2.42, c, "y", -i * 22.5, 6)
    elif hero == "parched":
        yield box(0, 0, 1.26, 2.41, 2.41, 3.1, 14 if charged else 6, "z", 45, 11)
        yield box(0, 0, 2.86, 1.87, 1.87, .97, 15, "z", 45, 15)
        yield box(0, 0, -.39, 1.89, 1.89, 1.9, 13, "z", 45, 10)
        yield box(0, 0, -2.98, .86, .86, 5.77 if charged else 3.96, 14, "z", 45, 9)
    elif hero == "illusioner":
        yield box(0, 0, -.32, 1.93, .92, 1.93, c + 1, "y", 45, 15)
        for i in (-1, 1):
            yield box(i * 1.46, 0, 1.56, 1.48, .55, 6.77, c, "y", -i * 22.5, 10)
            yield box(i * 1.69, 0, -2.21, .75, .57, 3.94, 7, "y", i * 45, 9)
    else:
        yield box(0, 0, .19, 1.17, 1.17, 8.25, c + 1, "z", 45, 15)
        yield box(0, 0, 1.88, 2.92, 2.92, 2.92, c, "z", 45, 13)
        for i in (-1, 1):
            yield box(i * 1.3, i * .53, -1.45, .68, .68, 6.4, c - 1, "y", -i * 22.5, 9)


def model(hero, parts, held=True):
    parts = list(parts)
    assert 0 < len(parts) <= 64
    texture = "mobarena:item/weapon/" + hero
    data = {"textures": {"particle": texture, "surface": texture}, "elements": parts}
    if held:
        data["display"] = {
            key: dict(rotation=[0, 0, 0], translation=[-1, -2, 0], scale=[.84]*3)
            if key.startswith("third") else
            dict(rotation=[8, 12, 0], translation=[-1, 2, -1], scale=[.67]*3)
            for key in HANDS
        }
    return data


def reference(path):
    return {"type": "minecraft:model", "model": "mobarena:item/" + path}


def selector(layer):
    return {"hand_animation_on_swap": False, "model": layer}


def costume_mount(out, hero):
    """Monster disguises suppress held items. Attach details to animated joints instead."""
    path = Path("costume_extensions") / f"{hero}.json"
    costume = json.loads((ASSETS / path).read_text("utf-8"))
    passes = {layer["id"]: layer["boxes"] for layer in costume["renderPasses"]}

    def add(name, parent, offset, base, glow):
        assert parent in costume["bones"]
        costume["bones"][name] = dict(parent=parent, offset=offset, rotation=[0, 0, 0], boxes=base + glow)
        passes["opaque"][name] = list(range(len(base)))
        passes["emissive_opaque"][name] = list(range(len(base), len(base) + len(glow)))

    if hero == "creeper":
        # Sample the existing darkened metal and moss surfaces. Keep the face unobscured.
        casing, fire = [], []
        for x in (-1.02, 0, 1.02):
            for y in (-1.02, 0, 1.02):
                if x and y:
                    continue
                casing.append([381, 52, x - .5, y - .5, -.75, 1, 1, 1])
                if y:
                    fire.append([412, 47, x - .32, y - .32, -.93, .64, .64, .2])
            casing.append([498, 83, x - .5, -.5, -1.19, 1, 1, .51])
            fire.append([412, 47, x - .35, -.35, -1.31, .7, .7, .17])
        add("phosphor_nozzle", "body", [0, 8.24, -4.4], casing, fire)
    else:
        for side in ("left", "right"):
            claws, arcs = [], []
            for x in (-1.04, 0, 1.04):
                claws.append([445, 53, x - .48, -.44, -.8, .96, .86, 1])
                arcs.append([57, 83, x - .31, -.19, -1.6, .62, .63, .89])
                arcs.append([225, 89, x - .18, .22, -1.98, .36, .31, .6])
            add("storm_talons_" + side, side + "_front_leg_pad", [0, .78, -1.48], claws, arcs)
    write(out / path, costume)


def generate(out, professions):
    art = json.loads((ASSETS / "arena_art.json").read_text("utf-8"))
    for hero, (family, label, colors) in PALETTES.items():
        source = json.loads((professions / f"{hero}.json").read_text("utf-8"))
        spec = source["weapon"]
        assert spec.get("model", family) == family, hero
        slots = {v["slot"]: k for k, v in source["skills"].items()}
        art["skillSlots"][hero] = {k: slots[i] for i, k in enumerate(("passive", "q", "w", "e", "r"))}
        info = {"kind": "none"}
        art["weapons"][hero] = dict(name=spec["name"], family=family, empoweredFamily=family,
                                    textures=["mobarena:item/weapon/" + hero], basicIcon=True,
                                    empoweredFeature=label, projectile=info)
        atlas(out / f"textures/item/weapon/{hero}.png", colors)
        if hero in ("creeper", "charged_creeper"):
            costume_mount(out, hero)
        base = f"weapon/{hero}"
        write(out / f"models/item/{base}/body.json", model(hero, body(hero)))
        if spec["mode"] == "ranged":
            path = "mobarena:basic_projectile/" + hero
            info.update(kind=family, model=path + "/normal", chargedModel=path + "/charged",
                        speed=spec["projectileSpeed"], radius=.14)
        for charged in (False, True):
            if info["kind"] != "none":
                path = f"basic_projectile/{hero}/" + ("charged" if charged else "normal")
                write(out / f"models/item/{path}.json", model(hero, projectile(hero, charged), False))
                write(out / f"items/{path}.json", selector(reference(path)))
            for frame in range(-1, 6):
                variant = ("charged" if charged else "idle") if frame < 0 else (
                    ("charged_" if charged else "") + f"attack_{frame}")
                path = f"{base}/{variant}"
                write(out / f"models/item/{path}.json", model(hero, mechanism(hero, charged, frame)))
                layer = {"type": "minecraft:composite", "models": [reference(base + "/body"), reference(path)]}
                write(out / f"items/{path}.json", selector(layer))
                if variant == "idle":
                    write(out / f"items/kit/{hero}/basic.json", selector({
                        "type": "minecraft:select", "property": "minecraft:display_context",
                        "cases": [{"when": HANDS, "model": layer}], "fallback": reference("basic/" + hero)
                    }))
                    for slot in ("passive", "q", "w", "e", "r"):
                        key = Path(f"items/kit/{hero}/{slot}.json")
                        item = json.loads((ASSETS / key).read_text("utf-8"))
                        for case in item["model"]["cases"]:
                            if set(case["when"]) == set(HANDS):
                                case["model"] = layer
                        write(out / key, item)
    write(out / "arena_art.json", art, True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", type=Path, default=ASSETS)
    parser.add_argument("--professions", type=Path, default=ASSETS.parents[1] / "data/mobarena/mobarena/professions")
    args = parser.parse_args()
    generate(args.out, args.professions)
