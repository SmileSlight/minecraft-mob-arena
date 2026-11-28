"""Selectively author the corrected piglin-brute axe's eighteen model JSONs.

Only pure geometry/display helpers are imported from the original recipe;
the historical Paper entry point, PNG authors and digest checks are never run.
All first/third-person and left/right display transforms remain the established
weapon animation contract. The head, bevel and charged edge share one corrected
blade direction. Item selectors, kit routing and skill GUI icons stay separate.
"""

import argparse
import importlib
import json
from pathlib import Path
import sys


FULLMOD = Path(__file__).resolve().parents[1]
REPO = FULLMOD.parent
ASSETS = FULLMOD / "src/main/resources/assets/mobarena"
HERO = "piglin_brute"


def author():
    directory = str(REPO / "tools")
    if directory not in sys.path:
        sys.path.insert(0, directory)
    module = importlib.import_module("weapon_art")
    if Path(module.__file__).resolve() != (REPO / "tools/weapon_art.py").resolve():
        raise ValueError("Unexpected weapon geometry helper")
    return module


def _json(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def build():
    """Return only the existing axe model paths and bytes, without writes."""
    module = author()
    profile = module.animation_profiles()["profiles"][HERO]
    base = ASSETS / "models/item/weapon" / HERO
    outputs = {}
    for charged, phase in ((False, "idle"), (True, "charged")):
        geometry = module.charged_geometry(HERO) if charged else module.geometry(HERO)
        outputs[base / ("charged_shape.json" if charged else "shape.json")] = _json({
            "ambientocclusion": False, "display": module.display_poses(profile, phase),
            "elements": module.material_geometry(geometry)})
    for phase in module.PHASES:
        outputs[base / (phase + ".json")] = _json({
            "parent": f"mobarena:item/weapon/{HERO}/{'charged_' if phase.startswith('charged') else ''}shape",
            "display": module.display_poses(profile, phase),
            "textures": module.textures(profile, f"item/weapon/{HERO}/{phase}")})
    expected = {base / (name + ".json") for name in (*module.PHASES, "shape", "charged_shape")}
    if set(outputs) != expected or len(outputs) != 18:
        raise ValueError("Selective axe author escaped its eighteen original model paths")
    return outputs


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--preview-dir", type=Path,
                        help="Write a review tree under target/ instead of production models")
    args = parser.parse_args()
    outputs = build()
    directory = args.preview_dir.resolve() if args.preview_dir else None
    target = (REPO / "target").resolve()
    if directory is not None and directory != target and target not in directory.parents:
        raise ValueError("Axe preview must stay under target/")
    for path, data in outputs.items():
        dest = directory / path.relative_to(REPO) if directory else path
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)
    print("Authored eighteen piglin-brute axe model JSONs; no PNG or kit routing changes.")


if __name__ == "__main__":
    main()
