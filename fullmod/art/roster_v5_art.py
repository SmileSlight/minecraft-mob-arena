#!/usr/bin/env python3
"""Generate derived Fabric roster artwork without importing the historical Paper catalog.

Run from fullmod: python3 art/roster_v5_art.py; verify with the same command plus
--check. On a v7 catalog this composes the current independent v7 JSON authors,
retains existing 33-hero routing and refuses to replace their item/model files.
Only JSON is written; PNGs remain byte-for-byte unchanged. A local official
client JAR is optional for checking native texture paths; no game is launched.
"""

import argparse
import copy
import hashlib
import json
import math
from pathlib import Path
import sys
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / "src/main/resources"
ASSETS = RESOURCES / "assets/mobarena"
RULES = RESOURCES / "data/mobarena/mobarena/professions"
DERIVED = {
    "ravager": "iron_golem",
    "chicken_jockey": "zombie",
    "spider_jockey": "skeleton",
    "skeleton_horse_rider": "wither_skeleton",
    "charged_creeper": "creeper",
    "killer_rabbit": "panda",
    "mutant_zombie": "zombie",
}
FAMILIES = {
    "ravager": ("ram", "heavy_fist"),
    "chicken_jockey": ("claw", "rake"),
    "spider_jockey": ("bow", "bow"),
    "skeleton_horse_rider": ("spear", "spear"),
    "charged_creeper": ("ram", "ram"),
    "killer_rabbit": ("claw", "venom_bite"),
    "mutant_zombie": ("heavy_fist", "rake"),
}
ACTIVE_ACTIONS = {
    "ravager": [("sweep", 14, 1.25), ("roar", 18, 1.1), ("guard", 14, .85), ("shield_charge", 24, 1.25)],
    "chicken_jockey": [("claw", 12, .75), ("plant", 16, .75), ("blink", 12, .85), ("roar", 20, .95)],
    "spider_jockey": [("bow", 18, .95), ("plant", 20, .85), ("blink", 12, .8), ("pull", 24, 1.05)],
    "skeleton_horse_rider": [("thrust", 20, 1.15), ("plant", 16, .65), ("shield_charge", 20, 1.05), ("thrust", 28, 1.35)],
    "charged_creeper": [("channel", 22, 1.05), ("shield_charge", 14, .9), ("guard", 16, 1.15), ("roar", 28, 1.45)],
    "killer_rabbit": [("claw", 12, .95), ("claw", 14, 1.2), ("backflip", 16, .75), ("slam", 22, 1.25)],
    "mutant_zombie": [("slam", 24, 1.3), ("plant", 20, 1), ("channel", 28, .95), ("slam", 26, 1.5)],
}
FEATURE_NAMES = {
    "ravager": "paired bone horns and reinforced brow",
    "chicken_jockey": "shell plates, beak and comb",
    "spider_jockey": "cross-web braces and spider fangs",
    "skeleton_horse_rider": "long bone lance and saddle guard",
    "charged_creeper": "electrode cage and stepped lightning",
    "killer_rabbit": "paired incisors and fur claws",
    "mutant_zombie": "oversized wrists and broken stone claws",
}
ROLES = {0: "passive", 1: "q", 2: "w", 3: "e", 4: "r"}
V6_INTERNAL_SPRITES = {("blaze", "heat_indicator_v6"), ("panda", "tai_chi_strike"), ("spider", "ambush_hit_v6")}
FRAMES = ["idle", "charged"] + [f"{prefix}attack_{i}" for prefix in ("", "charged_") for i in range(6)]
TEXTURES = {
    "bone": "mobarena:item/weapon_surface/bone_block_side",
    "white": "mobarena:item/weapon_surface/white_wool",
    "black": "mobarena:item/weapon_surface/black_wool",
    "gray": "mobarena:item/weapon_surface/light_gray_concrete",
    "green": "mobarena:item/weapon_surface/green_terracotta",
    "brown": "mobarena:item/weapon_surface/brown_wool",
    "red": "mobarena:item/weapon_surface/magma",
    "yellow": "mobarena:item/weapon_surface/yellow_terracotta",
    "blue": "mobarena:item/weapon_surface/light_blue_terracotta",
    "light": "mobarena:item/weapon_surface/sea_lantern",
}
OUTFITS = {
    "ravager": {"model": "ravager", "texture": "minecraft:textures/entity/illager/ravager.png", "scale": .62},
    "chicken_jockey": {
        "model": "chicken", "texture": "minecraft:textures/entity/chicken/temperate_chicken.png", "scale": 1.3,
        "layers": [{"model": "zombie", "texture": "minecraft:textures/entity/zombie/zombie.png", "scale": .65, "heightOffset": .55, "mounted": True}],
    },
    "spider_jockey": {
        "model": "spider", "texture": "minecraft:textures/entity/spider/spider.png", "scale": .9,
        "layers": [{"model": "skeleton", "texture": "minecraft:textures/entity/skeleton/skeleton.png", "scale": .65, "heightOffset": .5, "mounted": True}],
    },
    "skeleton_horse_rider": {
        "model": "skeleton_horse", "texture": "minecraft:textures/entity/horse/horse_skeleton.png", "scale": .72,
        "layers": [{"model": "skeleton", "texture": "minecraft:textures/entity/skeleton/skeleton.png", "scale": .66, "heightOffset": .8, "mounted": True}],
    },
    "charged_creeper": {
        "model": "creeper", "texture": "minecraft:textures/entity/creeper/creeper.png", "scale": 1,
        "overlayModel": "creeper", "overlayTexture": "minecraft:textures/entity/creeper/creeper_armor.png",
    },
    "killer_rabbit": {"model": "rabbit", "texture": "minecraft:textures/entity/rabbit/caerbannog.png", "scale": 1.8},
    "mutant_zombie": {"model": "zombie", "texture": "minecraft:textures/entity/zombie/zombie.png", "scale": 1.25},
}


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def encoded(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def payload(value):
    """Retain each newer author's exact JSON encoding in the shared manifest."""
    return value if isinstance(value, bytes) else encoded(value)


def asset_key(key):
    return key.replace(":", "/")


def item(model):
    return {"hand_animation_on_swap": False, "model": {"type": "minecraft:model", "model": model}}


def kit_skill(hero, skill):
    return {
        "hand_animation_on_swap": False,
        "model": {
            "type": "minecraft:select", "property": "minecraft:display_context",
            "cases": [{"when": ["firstperson_lefthand", "firstperson_righthand", "thirdperson_lefthand", "thirdperson_righthand"],
                       "model": {"type": "minecraft:model", "model": f"mobarena:item/weapon/{asset_key(hero)}/idle"}}],
            "fallback": {"type": "minecraft:model", "model": f"mobarena:item/skill/{asset_key(hero)}/{asset_key(skill)}"},
        },
    }


def cube(x, y, z, width, height, depth, texture, angle=0, axis="z"):
    result = {
        "from": [round(x - width / 2, 4), round(y - height / 2, 4), round(z - depth / 2, 4)],
        "to": [round(x + width / 2, 4), round(y + height / 2, 4), round(z + depth / 2, 4)],
        "faces": {face: {"texture": texture, "uv": [0, 0, 16, 16]} for face in ("down", "up", "north", "south", "east", "west")},
    }
    if angle:
        result["rotation"] = {"origin": [x, y, z], "axis": axis, "angle": angle}
    return result


def features(hero, charged=False):
    parts = []
    if hero == "ravager":
        for x, angle in ((4.2, -22.5), (11.8, 22.5)):
            parts.append(cube(x, 13, 10.8, 1.7, 6, 1.8, TEXTURES["bone"], angle))
            parts.append(cube(x, 15.9, 10.8, 1.05, 2.5, 1.1, TEXTURES["white"]))
        parts.append(cube(8, 10, 11.5, 8.6, 1.4, 2.4, TEXTURES["gray"]))
    elif hero == "chicken_jockey":
        parts += [cube(8, 11.6, 10.9, 5, 3.2, 2.1, TEXTURES["white"]), cube(8, 11, 12.3, 2.6, 1.1, 1.5, TEXTURES["yellow"])]
        for x in (6.4, 8, 9.6):
            parts.append(cube(x, 14, 10.6, 1, 1.4, 1.2, TEXTURES["red"]))
    elif hero == "spider_jockey":
        for angle in (-45, 45):
            parts.append(cube(8, 10, 10.5, 9, .45, .45, TEXTURES["white"], angle))
        for x in (6.2, 9.8):
            parts.append(cube(x, 9.1, 11.2, .6, 2.5, .6, TEXTURES["bone"]))
    elif hero == "skeleton_horse_rider":
        parts += [cube(8, 11.5, 8, .9, 24, .9, TEXTURES["bone"]), cube(8, 24, 8, 1.2, 3.5, 1.2, TEXTURES["white"]),
                  cube(8, 8, 8, 5.5, .75, 3.2, TEXTURES["brown"])]
    elif hero == "charged_creeper":
        for x in (4.7, 11.3):
            parts.append(cube(x, 11, 8.2, 1, 9, 1.1, TEXTURES["blue"]))
        for y, angle in ((8, -22.5), (11, 22.5), (14, -22.5)):
            parts.append(cube(8, y, 11.7, 6, .7, .65, TEXTURES["light"], angle))
    elif hero == "killer_rabbit":
        parts.append(cube(8, 10, 8.5, 6, 4.5, 4.5, TEXTURES["white"]))
        for x in (6.4, 9.6):
            parts.append(cube(x, 12.9, 11.4, 1.2, 6.4, 1.3, TEXTURES["bone"]))
            parts.append(cube(x, 14.6, 10.8, .8, .8, .5, TEXTURES["red"]))
    elif hero == "mutant_zombie":
        parts.append(cube(8, 9.4, 8, 9.8, 7.2, 7.8, TEXTURES["green"]))
        for x in (3.4, 12.6):
            parts.append(cube(x, 8.5, 8, 2.2, 5.5, 7.8, TEXTURES["gray"]))
        for x in (4.8, 7, 9.2, 11.4):
            parts.append(cube(x, 14.2, 11, 1, 5.4, 1.8, TEXTURES["bone"]))
    if charged:
        for x in (5.5, 10.5):
            parts.append(cube(x, 15, 10.2, .9, 2.4, .9, TEXTURES["light"]))
    return parts


def transform(parts, scale=1, offset=(0, 0, 0)):
    result = copy.deepcopy(parts)
    for part in result:
        for field in ("from", "to"):
            part[field] = [round(8 + (value - 8) * scale + offset[i], 4) for i, value in enumerate(part[field])]
        if "rotation" in part:
            part["rotation"]["origin"] = [round(8 + (value - 8) * scale + offset[i], 4) for i, value in enumerate(part["rotation"]["origin"])]
    return result


def model_path(reference):
    namespace, key = reference.split(":", 1) if ":" in reference else ("minecraft", reference)
    return RESOURCES / f"assets/{namespace}/models/{key}.json"


def flatten(reference, ancestry=()):
    if reference in ancestry:
        raise ValueError(f"Cyclic model parent: {reference}")
    path = model_path(reference)
    if not path.is_file():
        if reference.startswith("minecraft:"):
            return {}
        raise ValueError(f"Missing source model: {reference}")
    own = read(path)
    parent = own.get("parent", "")
    merged = flatten(parent, ancestry + (reference,)) if parent.startswith("mobarena:") else {}
    for key, value in own.items():
        if key == "parent":
            continue
        if key in ("textures", "display"):
            merged[key] = {**merged.get(key, {}), **copy.deepcopy(value)}
        else:
            merged[key] = copy.deepcopy(value)
    return merged


def face_textures(model):
    return [face for element in model.get("elements", []) for face in element.get("faces", {}).values()]


def bind_geometry_materials(model):
    """Minecraft resolves each cuboid face through the model's named texture slots."""
    faces = face_textures(model)
    if not faces:
        return
    textures = model.setdefault("textures", {})
    by_reference = {reference: slot for slot, reference in textures.items() if slot != "particle"}
    slot_index = 0
    for face in faces:
        reference = face["texture"]
        if reference.startswith("#"):
            continue
        if reference not in by_reference:
            while f"feature_{slot_index}" in textures:
                slot_index += 1
            slot = f"feature_{slot_index}"
            by_reference[reference] = slot
            textures[slot] = reference
        face["texture"] = "#" + by_reference[reference]
    textures.setdefault("particle", faces[0]["texture"])


def model_references(value):
    found = []
    if isinstance(value, dict):
        if value.get("type") == "minecraft:model" and isinstance(value.get("model"), str):
            found.append(value["model"])
        for nested in value.values():
            found.extend(model_references(nested))
    elif isinstance(value, list):
        for nested in value:
            found.extend(model_references(nested))
    return found


def mesh_bounds(parts):
    points = []
    for part in parts:
        rotation = part.get("rotation", {})
        angle = math.radians(rotation.get("angle", 0))
        pivot = rotation.get("origin", [8, 8, 8])
        axis = rotation.get("axis", "z")
        a, b = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}[axis]
        for x in (part["from"][0], part["to"][0]):
            for y in (part["from"][1], part["to"][1]):
                for z in (part["from"][2], part["to"][2]):
                    point = [x, y, z]
                    if angle:
                        u, v = point[a] - pivot[a], point[b] - pivot[b]
                        point[a] = pivot[a] + u * math.cos(angle) - v * math.sin(angle)
                        point[b] = pivot[b] + u * math.sin(angle) + v * math.cos(angle)
                    points.append([(value - 8) / 16 for value in point])
    return [round(min(p[i] for p in points), 6) for i in range(3)] + [round(max(p[i] for p in points), 6) for i in range(3)]


def slots(definition):
    found = {}
    passive = definition.get("passiveId", "")
    if passive in definition["skills"]:
        found["passive"] = passive
    for key, skill in definition["skills"].items():
        slot = int(skill.get("slot", -1))
        if slot not in ROLES or slot > 0 and skill.get("trigger", "cast") != "cast":
            continue
        found.setdefault(ROLES[slot], key)
    return found


def icon_source(hero, skill, roster, art, retained_sources=None):
    # v7 authors new PNGs for internal procs too, but deliberately retains the
    # established GUI aliases. Presence of a new PNG must not change routing.
    retained = (retained_sources or {}).get(f"{hero}/{skill}")
    if retained:
        source_hero, source_skill = retained.split("/", 1)
        if not (ASSETS / f"textures/item/skill/{source_hero}/{source_skill}.png").is_file():
            raise ValueError(f"Missing retained icon source: {retained}")
        return source_hero, source_skill
    if (ASSETS / f"textures/item/skill/{asset_key(hero)}/{asset_key(skill)}.png").is_file():
        return hero, skill
    base = DERIVED.get(hero, hero)
    choices = [skill]
    slot = int(roster[hero]["skills"][skill].get("slot", 0))
    choices += [art["skillSlots"][base].get(ROLES.get(slot, "passive"), ""), art["skillSlots"][base]["passive"]]
    for candidate in choices:
        if candidate and (ASSETS / f"textures/item/skill/{asset_key(base)}/{asset_key(candidate)}.png").is_file():
            return base, candidate
    raise ValueError(f"No same-family PNG for {hero}/{skill}")


def portrait(hero):
    parts = []
    add = lambda x, y, z, w, h, d, color, angle=0, axis="z": parts.append(cube(x, y, z, w, h, d, TEXTURES[color], angle, axis))
    if hero in ("ravager", "skeleton_horse_rider"):
        color = "gray" if hero == "ravager" else "bone"
        add(8, 9, 8.5, 9, 7, 9, color)
        for x in (4.7, 11.3):
            for z in (5, 12): add(x, 3.2, z, 2.2, 6.4, 2.2, color)
        add(8, 15, 3.6, 7.5 if hero == "ravager" else 4, 7, 5.4, color)
        add(8, 13.5, .5, 6 if hero == "ravager" else 3.5, 3, 3.2, "brown")
        if hero == "ravager":
            for x in (3.8, 12.2): add(x, 19, 4, 1.4, 5, 1.4, "bone", 22.5 if x < 8 else -22.5)
        else:
            add(8, 15.6, 9.5, 3.6, 5.2, 2.1, "bone")
            add(8, 20, 9.5, 3.5, 3.5, 3.5, "white")
            add(12, 16, 8.5, .5, 13, .5, "bone", -22.5)
    elif hero in ("chicken_jockey", "spider_jockey"):
        if hero == "chicken_jockey":
            add(8, 7, 9.5, 7, 6, 6.5, "white")
            add(8, 12, 5.4, 4.5, 5.5, 4.5, "white")
            add(8, 11.5, 2.5, 3, 1.2, 2, "yellow")
            add(8, 9.8, 3, 1.3, 2, 1, "red")
            for x in (5.8, 10.2): add(x, 2.4, 9.5, 1, 4, 1, "yellow")
        else:
            add(8, 5, 9, 8, 4.5, 7, "black")
            add(8, 5, 3.8, 5, 3.5, 3.5, "black")
            for x in (6.5, 9.5): add(x, 5.6, 1.8, .8, .8, .4, "red")
            for z in (4.6, 7, 9.4, 11.8):
                for x, angle in ((2.5, 22.5), (13.5, -22.5)): add(x, 3.6, z, 5.5, .75, .75, "black", angle)
        rider = "green" if hero == "chicken_jockey" else "bone"
        add(8, 15, 9.5, 4, 5.5, 2.5, rider)
        add(8, 20, 9.5, 4, 4, 4, rider)
        for x in (4.8, 11.2): add(x, 15.3, 8.8, 1.5, 5, 1.5, rider)
    elif hero == "charged_creeper":
        add(8, 11, 8, 5, 11, 4, "green")
        add(8, 19, 8, 8, 8, 8, "green")
        for x in (5.7, 10.3):
            for z in (5.6, 10.4): add(x, 2.5, z, 2.8, 5, 3, "green")
        for x in (5.7, 10.3): add(x, 20, 3.8, 1.5, 1.5, .5, "black")
        add(8, 17.2, 3.8, 2.5, 2, .5, "black")
        for x in (2.2, 13.8): add(x, 15, 8, .7, 17, .7, "blue")
    elif hero == "killer_rabbit":
        add(8, 7.3, 9, 7, 6, 7, "white")
        add(8, 13, 5.5, 6, 6, 5, "white")
        for x in (6, 10):
            add(x, 20, 5.5, 1.5, 9, 1.5, "white", 22.5 if x < 8 else -22.5)
            add(x, 13.8, 2.8, 1, 1, .6, "red")
            add(x, 2.8, 8.4, 2.5, 3.5, 5, "white")
            add(x, 11, 2.5, 1, 2, .7, "bone")
    elif hero == "mutant_zombie":
        add(8, 12.5, 8, 9, 11, 6, "green")
        add(8, 21, 8, 7, 7, 7, "green")
        for x in (2, 14):
            add(x, 12, 8, 4, 11, 5, "green")
            add(x, 8.5, 8, 4.5, 3, 5.5, "gray")
        for x in (5.5, 10.5): add(x, 3.3, 8, 3.5, 6.6, 4, "brown")
    return {"ambientocclusion": False, "elements": parts,
            "display": {"gui": {"rotation": [8, 157, 0], "translation": [0, -1, 0], "scale": [.56, .56, .56]}}}


def merge_v7(outputs, roster, art, actions, outfits, icon_sources):
    """Compose v7 owners' exact resource JSON without authoring any PNG.

    The historical 33-hero routing stays owned by the recipe above. New native
    weapon/mesh JSON is computed by its actual author and replaces only its
    explicit resource paths. Compact newer JSON remains byte-for-byte compact.
    """
    import hero_costumes
    import v6_skill_effects as fx
    import v7_pillager_weapon as weapon
    import v7_pillager_status_icons as status_icons
    import retained_weapons

    if "pillager" not in roster:
        raise ValueError("The v7 roster requires Pillager")
    weapon_outputs = weapon.build()
    weapon.validate(weapon_outputs)
    action_source = ROOT / "tools/v7_pillager_actions.json"
    if action_source.read_bytes() != weapon_outputs[action_source]:
        raise ValueError("Pillager catalog action source differs from its weapon author")
    for path, data in weapon_outputs.items():
        if path.is_relative_to(ASSETS) and path.suffix == ".json":
            outputs[path] = data
    art["weapons"]["pillager"] = weapon.metadata()
    retained_outputs = retained_weapons.build()
    retained_weapons.validate(retained_outputs)
    outputs.update(retained_outputs)
    art["weapons"][retained_weapons.HERO] = retained_weapons.metadata()
    for path, data in status_icons.build().items():
        outputs[path] = data
    art["statusIds"] = list(dict.fromkeys([*art.get("statusIds", []), *status_icons.STATUSES]))
    art["castBindings"]["pillager"] = {}
    authored_actions = weapon.actions()
    actions["skills"]["pillager"] = {"magazine": {"profile": "guard", "duration": 8, "power": .35},
                                       **copy.deepcopy(authored_actions["skills"])}
    base, accent, motifs = fx.HEROES["pillager"]
    texture = "fx/v6/pillager"
    # Reproduce the existing compatibility source models, rather than snapshot
    # whichever files happen to exist when the manifest is generated.
    expected_texture = fx.png(base, accent)
    texture_path = ASSETS / f"textures/item/{texture}.png"
    if not texture_path.is_file() or texture_path.read_bytes() != expected_texture:
        raise ValueError("Pillager compatibility PNG differs from its v6_skill_effects author")
    for index, (skill_id, skill) in enumerate(roster["pillager"]["skills"].items()):
        slot = int(skill.get("slot", 0))
        motif = fx.VARIANTS.get(skill_id, motifs.split()[max(1, min(4, slot)) - 1])
        mesh = fx.model(motif, index + 1 if skill.get("trigger", "") != "cast" else 0)
        selector = f"fx/v6/pillager/{skill_id}"
        model = {"ambientocclusion": False,
                 "textures": {"mat": f"mobarena:item/{texture}", "particle": "#mat"}, "elements": mesh.elements}
        outputs[ASSETS / f"models/item/{selector}.json"] = (json.dumps(model, ensure_ascii=False, separators=(",", ":")) + "\n").encode("utf-8")
        outputs[ASSETS / f"items/{selector}.json"] = (json.dumps({"model": {"type": "minecraft:model", "model": f"mobarena:item/{selector}"}}, separators=(",", ":")) + "\n").encode("utf-8")
        outputs[ASSETS / f"items/fx/cast/pillager/{skill_id}.json"] = item(f"mobarena:item/{selector}")
        key = f"v7_pillager_{skill_id}"
        art["castBindings"]["pillager"][skill_id] = key
        art["castProfiles"][key] = fx.profile(motif, selector, accent, mesh, slot)
        icon_sources[f"pillager/{skill_id}"] = f"pillager/{skill_id}"
    costume_outputs = hero_costumes.v7_json_outputs()
    for path, data in costume_outputs.items():
        outputs[path] = data
    outfits["outfits"]["pillager"] = {"model": "pillager", "customMesh": True}
    sources = [Path(__file__), Path(weapon.__file__), Path(fx.__file__), Path(hero_costumes.__file__),
               ROOT / "tools/v7_pillager_actions.json", ROOT / "art/v7_pillager_shapes.py",
               ROOT / "art/v7_monster_shapes.py", ROOT / "art/skeleton_kit.py", ROOT / "art/costume_shapes.py",
               Path(status_icons.__file__)]
    sources.extend(sorted((ROOT / "art").glob("v7_monster_shapes_*.py")))
    sources.extend(sorted((ROOT / "art").glob("retained_*_shapes.py")))
    pins = {path.resolve().relative_to(ROOT).as_posix(): hashlib.sha256(path.read_bytes()).hexdigest() for path in sources}
    pins.update(retained_weapons.source_pins())
    return pins


def build():
    from v6_skill_icons import CONCEPT_SPRITES

    roster = {path.stem: read(path) for path in sorted(RULES.glob("*.json"))}
    missing = set(DERIVED) - roster.keys()
    if missing:
        raise ValueError(f"Missing authored heroes: {sorted(missing)}")
    art = read(ASSETS / "arena_art.json")
    actions = read(ASSETS / "player_actions.json")
    outfits = read(ASSETS / "default_outfits.json")
    v7 = read(RESOURCES / "data/mobarena/mobarena/catalog/default.json").get("designVersion", 0) >= 7
    retained_sources = copy.deepcopy(art.get("rosterV5", {}).get("iconSources", {})) if v7 else {}
    outputs = {}
    icon_sources = {}
    def put(path, value):
        if path.startswith("models/"):
            bind_geometry_materials(value)
        outputs[ASSETS / path] = value
    art["skillSlots"] = {hero: slots(definition) for hero, definition in roster.items()}

    for hero, base in DERIVED.items():
        # The retained rider's lance recipe is pinned to its original source
        # geometry/materials; a WSkel greatblade revision must not leak into it.
        retained_rider = v7 and hero == "skeleton_horse_rider"
        if retained_rider:
            import retained_weapons
        weapon = copy.deepcopy(retained_weapons.LEGACY_PROFILE if retained_rider else art["weapons"][base])
        weapon["name"] = roster[hero].get("weapon", {}).get("name", hero)
        weapon["family"], weapon["empoweredFamily"] = FAMILIES[hero]
        weapon["derivedFrom"] = base
        weapon["empoweredFeature"] = FEATURE_NAMES[hero]
        art["weapons"][hero] = weapon
        for charged in (False, True):
            kind = "charged" if charged else "idle"
            shape = retained_weapons.legacy_flat(kind) if retained_rider else flatten(f"mobarena:item/weapon/{base}/{kind}")
            if v7 and hero == "spider_jockey":
                # This rider retained the original nocked recurve. Skeleton's
                # later empty idle is a separate authored first-person change.
                from skeleton_kit import bone_bow
                shape["elements"] = bone_bow(0, True, 0)
            shape["elements"] += features(hero, charged)
            put(f"models/item/weapon/{hero}/{'charged_' if charged else ''}shape.json", shape)
        for frame in FRAMES:
            model = retained_weapons.legacy_frame(frame) if retained_rider else copy.deepcopy(read(ASSETS / f"models/item/weapon/{base}/{frame}.json"))
            if v7 and hero == "spider_jockey" and frame == "idle":
                from skeleton_kit import bone_bow
                model["elements"] = bone_bow(0, True, 0)
            model["parent"] = f"mobarena:item/weapon/{hero}/{'charged_' if frame.startswith('charged') else ''}shape"
            if hero == "skeleton_horse_rider" and "attack_" in frame:
                phase = [0, .2, .65, 1, .45, 0][int(frame[-1])]
                for context, pose in model.get("display", {}).items():
                    if "hand" in context:
                        pose["rotation"] = [10 - phase * 12, 12 if "left" in context else -12, 0]
                        pose.setdefault("translation", [0, 0, 0])[2] += phase * 5
            put(f"models/item/weapon/{hero}/{frame}.json", model)
            put(f"items/weapon/{hero}/{frame}.json", item(f"mobarena:item/weapon/{hero}/{frame}"))
        put(f"items/kit/{hero}/basic.json", item(f"mobarena:item/weapon/{hero}/idle"))
        for variant in ("normal", "charged"):
            source = ASSETS / f"models/item/basic_projectile/{base}/{variant}.json"
            model = read(source) if source.is_file() else (retained_weapons.legacy_flat("charged" if variant == "charged" else "idle")
                                                        if retained_rider else flatten(f"mobarena:item/weapon/{base}/{'charged' if variant == 'charged' else 'idle'}"))
            model = copy.deepcopy(model)
            model.setdefault("elements", []).extend(transform(features(hero, variant == "charged"), .3))
            put(f"models/item/basic_projectile/{hero}/{variant}.json", model)
            put(f"items/basic_projectile/{hero}/{variant}.json", item(f"mobarena:item/basic_projectile/{hero}/{variant}"))
        put(f"models/item/roster/portrait/{hero}.json", portrait(hero))
        put(f"items/portrait/{hero}.json", item(f"mobarena:item/roster/portrait/{hero}"))
        for part in ("body", "left", "right"):
            model = flatten(f"mobarena:item/outfit/{base}/{part}")
            if part == "body":
                model.setdefault("elements", []).extend(transform(features(hero), .65, (0, 3, 0)))
            put(f"models/item/outfit/{hero}/{part}.json", model)
            put(f"items/outfit/{hero}/{part}.json", item(f"mobarena:item/outfit/{hero}/{part}"))
        outfits["outfits"][hero] = copy.deepcopy(OUTFITS[hero])

    for hero, definition in roster.items():
        if hero == "pillager" and v7:
            continue
        base = DERIVED.get(hero, hero)
        actions["skills"].setdefault(hero, {})
        art["castBindings"].setdefault(hero, {})
        base_bindings = art["castBindings"][base]
        fallback = base_bindings[art["skillSlots"][base]["e"]]
        for skill_id, skill in definition["skills"].items():
            source_hero, source_skill = icon_source(hero, skill_id, roster, art, retained_sources)
            icon_sources[f"{hero}/{skill_id}"] = f"{source_hero}/{source_skill}"
            if (hero, skill_id) != (source_hero, source_skill):
                put(f"models/item/skill/{asset_key(hero)}/{asset_key(skill_id)}.json",
                    {"parent": f"mobarena:item/skill/{asset_key(source_hero)}/{asset_key(source_skill)}"})
                put(f"items/skill_icon/{asset_key(hero)}/{asset_key(skill_id)}.json", item(f"mobarena:item/skill/{asset_key(hero)}/{asset_key(skill_id)}"))
            else:
                model = f"models/item/skill/{asset_key(hero)}/{asset_key(skill_id)}.json"
                texture = f"mobarena:item/skill/{asset_key(hero)}/{asset_key(skill_id)}"
                if hero in DERIVED or (hero, skill_id) in CONCEPT_SPRITES or v7 and (hero, skill_id) in V6_INTERNAL_SPRITES:
                    put(model, {"parent": "minecraft:item/generated", "textures": {"layer0": texture}})
                    put(f"items/skill_icon/{asset_key(hero)}/{asset_key(skill_id)}.json", item(texture))
            slot = int(skill.get("slot", 0))
            source_id = skill_id if skill_id in base_bindings and slot > 0 else art["skillSlots"][base].get(ROLES.get(slot, "e"), art["skillSlots"][base]["e"])
            source_motif = base_bindings.get(source_id, fallback) if slot > 0 else fallback
            if hero in DERIVED:
                motif = f"v5_{hero}_{asset_key(skill_id).replace('/', '_')}"
                source_selector = read(ASSETS / f"items/fx/cast/{base}/{source_id}.json") if (ASSETS / f"items/fx/cast/{base}/{source_id}.json").is_file() and slot > 0 else read(ASSETS / f"items/fx/cast/{base}/{art['skillSlots'][base]['e']}.json")
                references = model_references(source_selector)
                if not references:
                    raise ValueError(f"No cast mesh for {base}/{source_id}")
                model = flatten(references[0])
                extra = transform(features(hero), .35 if slot == 0 else .6, (0, 2 if slot == 4 else 0, 0))
                if slot in (2, 4):
                    extra += transform(features(hero), .28, (-5, 0, 0))
                    extra += transform(features(hero), .28, (5, 0, 0))
                model.setdefault("elements", []).extend(extra)
                put(f"models/item/cast/{hero}/{motif}.json", model)
                profile = copy.deepcopy(art["castProfiles"][source_motif])
                profile["bounds"] = mesh_bounds(model["elements"])
                profile["derivedFrom"] = f"{base}/{source_motif}"
                art["castProfiles"][motif] = profile
                art["castBindings"][hero][skill_id] = motif
                put(f"items/fx/cast/{hero}/{asset_key(skill_id)}.json", item(f"mobarena:item/cast/{hero}/{motif}"))
                if 1 <= slot <= 4:
                    profile, duration, power = ACTIVE_ACTIONS[hero][slot - 1]
                    actions["skills"][hero][skill_id] = {"profile": profile, "duration": duration, "power": power}
                else:
                    actions["skills"][hero][skill_id] = {"profile": "guard", "duration": 8, "power": .35}
            elif slot == 0 or skill_id not in art["castBindings"][hero]:
                art["castBindings"][hero][skill_id] = source_motif
                source_selector = read(ASSETS / f"items/fx/cast/{hero}/{art['skillSlots'][hero]['e']}.json")
                put(f"items/fx/cast/{asset_key(hero)}/{asset_key(skill_id)}.json", source_selector)
                actions["skills"][hero][skill_id] = {"profile": "guard", "duration": 8, "power": .35}
        for role, skill_id in art["skillSlots"][hero].items():
            if hero in DERIVED:
                put(f"items/kit/{hero}/{role}.json", kit_skill(hero, skill_id))

    source_authors = {}
    if v7:
        source_authors = merge_v7(outputs, roster, art, actions, outfits, icon_sources)
    rules_digest = hashlib.sha256(encoded(roster)).hexdigest()
    art["rosterV5"] = {"heroes": len(roster), "skills": sum(len(row["skills"]) for row in roster.values()),
                       "rulesSha256": rules_digest, "derivedHeroes": DERIVED,
                       "iconPolicy": "Use a dedicated flat PNG where available, with same-family fallback", "iconSources": icon_sources}
    put("arena_art.json", art)
    put("player_actions.json", actions)
    put("default_outfits.json", outfits)
    manifest = {"format": 1, "generator": "art/roster_v5_art.py", "rulesSha256": rules_digest,
                "heroes": len(roster), "skills": art["rosterV5"]["skills"], "derivedHeroes": DERIVED,
                "pngWrites": 0, "outfits": "Native vanilla rigs; voxel portraits and three-part models are presentation fallbacks",
                "files": {str(path.relative_to(ROOT)): hashlib.sha256(payload(value)).hexdigest() for path, value in sorted(outputs.items())}}
    if v7:
        manifest["designVersion"] = 7
        manifest["sourceAuthors"] = source_authors
        manifest["outfits"] = "Authored v7 creature/Pillager meshes; retained vanilla and three-part presentation fallbacks"
    outputs[ROOT.parent / "target/art/roster_v5_art_manifest.json"] = manifest
    return outputs, roster, art, actions, outfits


def verify(outputs, roster, art, actions, outfits, vanilla):
    errors = []
    atlas = read(RESOURCES / "assets/minecraft/atlases/items.json")
    sprites = {entry.get("sprite", entry.get("resource")) for entry in atlas["sources"]}
    visited = set()
    validated_geometry = set()

    def model(reference):
        if not reference.startswith("mobarena:") or reference in visited:
            return
        visited.add(reference)
        path = model_path(reference)
        if not path.is_file():
            errors.append(f"Missing local model: {reference}")
            return
        value = read(path)
        parent = value.get("parent", "")
        if parent:
            model(parent)
        for texture in value.get("textures", {}).values():
            if texture.startswith("mobarena:") and texture not in sprites:
                if not (RESOURCES / f"assets/mobarena/textures/{texture.split(':', 1)[1]}.png").is_file():
                    errors.append(f"Missing local texture: {texture}")

    def validate_geometry(reference):
        if not reference.startswith("mobarena:") or reference in validated_geometry or not model_path(reference).is_file():
            return
        validated_geometry.add(reference)
        geometry = flatten(reference)
        textures = geometry.get("textures", {})
        atlases = set()
        for key in {face["texture"] for face in face_textures(geometry)}:
            if not key.startswith("#"):
                errors.append(f"Use a named texture slot in {reference}: {key}")
                continue
            original = key
            visited_slots = set()
            while key.startswith("#") and key not in visited_slots:
                visited_slots.add(key)
                key = textures.get(key[1:], "")
            if not key or key.startswith("#"):
                errors.append(f"Unresolved texture slot in {reference}: {original}")
                continue
            texture_path = key.split(":")[-1]
            if key in sprites or texture_path.startswith("item/"):
                atlases.add("items")
            elif texture_path.startswith("block/"):
                atlases.add("blocks")
        if len(atlases) > 1:
            errors.append(f"Mixed texture atlases in {reference}: {', '.join(sorted(atlases))}")

    def selector(key):
        path = ASSETS / f"items/{key}.json"
        if not path.is_file():
            errors.append(f"Missing item selector: {key}")
            return
        for reference in model_references(read(path)):
            model(reference)
            validate_geometry(reference)

    for hero, definition in roster.items():
        if hero not in art["weapons"] or hero not in outfits["outfits"]:
            errors.append(f"Missing weapon/outfit metadata: {hero}")
        selector(f"portrait/{asset_key(hero)}")
        selector(f"kit/{asset_key(hero)}/basic")
        for role, skill_id in slots(definition).items():
            selector(f"kit/{asset_key(hero)}/{role}")
            if art["skillSlots"].get(hero, {}).get(role) != skill_id:
                errors.append(f"Incorrect skill role: {hero}/{role}")
        for frame in FRAMES:
            selector(f"weapon/{asset_key(hero)}/{frame}")
        if hero in DERIVED or definition.get("weapon", {}).get("mode") == "ranged":
            for variant in ("normal", "charged"):
                selector(f"basic_projectile/{asset_key(hero)}/{variant}")
        for skill_id in definition["skills"]:
            selector(f"skill_icon/{asset_key(hero)}/{asset_key(skill_id)}")
            selector(f"fx/cast/{asset_key(hero)}/{asset_key(skill_id)}")
            motif = art["castBindings"].get(hero, {}).get(skill_id, "")
            if motif not in art["castProfiles"]:
                errors.append(f"Missing cast binding/profile: {hero}/{skill_id}")
            if skill_id not in actions["skills"].get(hero, {}):
                errors.append(f"Missing player action: {hero}/{skill_id}")
        if hero in DERIVED:
            for part in ("body", "left", "right"):
                selector(f"outfit/{asset_key(hero)}/{part}")
    for status in art.get("statusIds", []):
        if status.startswith("pillager_"):
            selector(f"status_icon/{status}")
            if not (ASSETS / f"textures/gui/sprites/status/{status}.png").is_file():
                errors.append(f"Missing Pillager status GUI sprite: {status}")
    for path, expected in outputs.items():
        if path.is_relative_to(RESOURCES) and (not path.is_file() or path.read_bytes() != payload(expected)):
            errors.append(f"Generated JSON differs: {path.relative_to(ROOT.parent)}")
    native = {row[key] for entry in outfits["outfits"].values() for row in [entry] + entry.get("layers", [])
              for key in ("texture", "overlayTexture") if key in row}
    checked_native = False
    if vanilla and vanilla.is_file():
        with ZipFile(vanilla) as archive:
            names = set(archive.namelist())
            for reference in native:
                namespace, key = reference.split(":", 1)
                if f"assets/{namespace}/{key}" not in names:
                    errors.append(f"Missing official native outfit texture: {reference}")
        checked_native = True
    if errors:
        for error in errors:
            print(error, file=sys.stderr)
        return False
    print(f"Checked {len(roster)} heroes, {sum(len(row['skills']) for row in roster.values())} skill selectors/cast bindings/actions, "
          f"{len(roster) * len(FRAMES)} weapon frames, {len(roster)} portraits, {len(visited)} reachable local models, "
          f"{len(outputs)} reproducible resource files; 0 PNG writes.")
    print(f"Native outfit textures: {len(native)} {'verified against local 1.21.11 client JAR' if checked_native else 'paths retained; client JAR unavailable, resource check skipped'}. Runtime rendering/animations are not validated.")
    return True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Verify generated JSON and all current Fabric roster bindings; no writes")
    parser.add_argument("--minecraft-client", type=Path, default=Path.home() / ".gradle/caches/fabric-loom/1.21.11/minecraft-client.jar")
    args = parser.parse_args()
    outputs, roster, art, actions, outfits = build()
    if not args.check:
        if read(RESOURCES / "data/mobarena/mobarena/catalog/default.json").get("designVersion", 0) >= 7:
            for path, value in outputs.items():
                relative = path.relative_to(ASSETS) if path.is_relative_to(ASSETS) else None
                retained = relative is not None and relative.parts[0] in ("items", "models") and "pillager" not in relative.parts
                if retained and path.is_file() and path.read_bytes() != payload(value):
                    raise ValueError(f"Refusing to overwrite retained pre-v7 item/model: {relative}")
        for path, value in outputs.items():
            if path.suffix == ".png":
                if not path.is_file() or path.read_bytes() != payload(value):
                    raise ValueError(f"Run the scoped Pillager status-icon author first: {path}")
                continue
            path.parent.mkdir(parents=True, exist_ok=True)
            if not path.is_file() or path.read_bytes() != payload(value):
                path.write_bytes(payload(value))
        print(f"Generated {sum(path.suffix == '.json' for path in outputs)} JSON files from the current Fabric catalog; no legacy import or PNG changes.")
    return 0 if verify(outputs, roster, art, actions, outfits, args.minecraft_client) else 1


if __name__ == "__main__":
    raise SystemExit(main())
