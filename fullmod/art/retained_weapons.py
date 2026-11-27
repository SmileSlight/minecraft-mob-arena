"""Selective, reproducible retained-hero weapon JSON; never runs Paper authors.

Wither Skeleton owns only its existing 18 model files.  The horse rider retains
an explicit old source recipe, so revising the sword cannot silently change its
derived lance on the next roster-art run.  No PNG or rules data is authored.
"""

from __future__ import annotations

import argparse
import copy
import hashlib
import importlib
import json
from pathlib import Path
import sys


FULLMOD = Path(__file__).resolve().parents[1]
REPO = FULLMOD.parent
ASSETS = FULLMOD / "src/main/resources/assets/mobarena"
HERO = "wither_skeleton"
LEGACY_PROFILE = {
    "name": "炭脊石剑", "family": "sword", "empoweredFamily": "sword",
    "textures": ["blackstone", "stone", "polished_blackstone", "gray_concrete"],
    "empoweredFeature": "炭脊刃齿与凋骨护手", "projectile": {"kind": "none"},
}


def author():
    """Load the canonical pure geometry helper, without any build entry point."""
    directory = str(REPO / "tools")
    if directory not in sys.path:
        sys.path.insert(0, directory)
    module = importlib.import_module("weapon_art")
    if Path(module.__file__).resolve() != (REPO / "tools/weapon_art.py").resolve():
        raise ValueError("A different weapon_art module is already loaded")
    return module


def encoded(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def metadata():
    return copy.deepcopy(author().animation_profiles()["profiles"][HERO])


def legacy_geometry(charged=False):
    """The original nine-box sword, retained solely as the rider's recipe input."""
    module = author()
    parts = []

    def part(x, y, z, w, h, d, surface=0, tilt=0):
        element = module.box(8 + x, 8 + y, 8 + z, w, h, d, surface,
                             ("z", tilt) if tilt else None)
        parts.append(element)

    part(0, -4, 0, 2.4, 8, 2.4, 2)
    for y in (-7, -5, -3):
        part(0, y, 0, 2.8, .65, 2.8, 1)
    part(0, 0, 0, 7, 1.6, 2.5, 1)
    part(0, 5.3, 0, 3, 9.5, 1.7)
    part(3 * .41, 5.3, .04, .75, 9.5, 1.85, 1)
    part(-3 * .24, 5.3, .94, .48, 9.5 * .82, .25, 3)
    part(.4, 10.9, 0, 2, 2.8, 1.4, 1, -22.5)
    if charged:
        for y in (2.7, 5.3, 7.9):
            part(-2.3, y, 0, 1.3, 1.8, 1.6, 1, -22.5)
        for side in (-1, 1):
            part(side * 4.1, .7, 0, 1.6, 3.2, 2, 3, -side * 22.5)
            parts[-1]["_accent"] = True
    return parts


def legacy_frame(phase):
    module = author()
    charged = phase.startswith("charged")
    return {
        "parent": f"mobarena:item/weapon/{HERO}/{'charged_' if charged else ''}shape",
        "display": module.display_poses(LEGACY_PROFILE, phase),
        "textures": module.textures(LEGACY_PROFILE, f"item/weapon/{HERO}/{phase}"),
    }


def legacy_flat(phase):
    """Equivalent to flatten(old WSkel phase), independent of revised assets."""
    module = author()
    frame = legacy_frame(phase)
    return {
        "ambientocclusion": False,
        "display": frame["display"],
        "elements": module.material_geometry(legacy_geometry(phase.startswith("charged"))),
        "textures": frame["textures"],
    }


def build():
    module = author()
    profile = metadata()
    outputs = {}
    base = ASSETS / "models/item/weapon" / HERO
    for charged, phase in ((False, "idle"), (True, "charged")):
        pieces = module.charged_geometry(HERO) if charged else module.geometry(HERO)
        outputs[base / ("charged_shape.json" if charged else "shape.json")] = encoded({
            "ambientocclusion": False,
            "display": module.display_poses(profile, phase),
            "elements": module.material_geometry(pieces),
        })
    for phase in module.PHASES:
        outputs[base / (phase + ".json")] = encoded({
            "parent": f"mobarena:item/weapon/{HERO}/{'charged_' if phase.startswith('charged') else ''}shape",
            "display": module.display_poses(profile, phase),
            "textures": module.textures(profile, f"item/weapon/{HERO}/{phase}"),
        })
    return outputs


def validate(outputs):
    module = author()
    expected = {ASSETS / "models/item/weapon" / HERO / (phase + ".json")
                for phase in (*module.PHASES, "shape", "charged_shape")}
    if set(outputs) != expected:
        raise ValueError("Selective weapon author escaped its exact model allowlist")
    atlas = json.loads((FULLMOD / "src/main/resources/assets/minecraft/atlases/items.json").read_text(encoding="utf-8"))
    sprites = {row.get("sprite", row.get("resource")) for row in atlas["sources"]}
    for path, data in outputs.items():
        model = json.loads(data)
        for texture in model.get("textures", {}).values():
            if texture.startswith("mobarena:item/weapon_surface/") and texture not in sprites:
                raise ValueError(f"Weapon texture is not in the item atlas: {texture}")
        for element in model.get("elements", []):
            if not all(-16 <= coordinate <= 32 for field in ("from", "to") for coordinate in element[field]):
                raise ValueError(f"Weapon cuboid escaped vanilla model bounds: {path.name}")
            if any(low >= high for low, high in zip(element["from"], element["to"])):
                raise ValueError("Weapon cuboid has no volume")
        if "elements" not in model and model["display"] != module.display_poses(LEGACY_PROFILE, path.stem):
            raise ValueError("Selective art changed the existing weapon pose contract")


def source_pins():
    return {"art/retained_weapons.py": hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
            "../tools/weapon_art.py": hashlib.sha256((REPO / "tools/weapon_art.py").read_bytes()).hexdigest(),
            "../art/weapon-animation-profiles.json": hashlib.sha256((REPO / "art/weapon-animation-profiles.json").read_bytes()).hexdigest()}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    outputs = build()
    validate(outputs)
    changed = []
    for path, data in outputs.items():
        if path.is_file() and path.read_bytes() == data:
            continue
        changed.append(path.relative_to(FULLMOD).as_posix())
        if not args.check:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    if args.check and changed:
        raise ValueError("Selective retained weapon artwork is stale: " + ", ".join(changed))
    print(f"{len(outputs)} retained weapon JSON files {'verified' if args.check else 'authored'}; 0 PNG/rules writes")


if __name__ == "__main__":
    main()
