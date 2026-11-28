"""Selective visual-only 1.5x Ghast basic-projectile model author.

SkeletonVisuals resolves these item models with ItemDisplayContext.NONE, so a
fixed/ground display scale alone would have no effect. Scale model coordinates
and rotation origins around the same (8,8,8) centre. Native projectile hit size,
path, timing, server fields and item selectors are untouched.
"""

import argparse
from copy import deepcopy
import json
from pathlib import Path

from piglin_brute_weapon import author, ASSETS, REPO


def build():
    """Return exactly the two existing model paths, without writing files."""
    module = author()
    profile = module.animation_profiles()["profiles"]["ghast"]
    outputs = {}
    for charged, state in ((False, "normal"), (True, "charged")):
        elements = deepcopy(module.material_geometry(module.projectile_geometry("ghast", charged)))
        for element in elements:
            for field in ("from", "to"):
                element[field] = [round(8 + (value - 8) * 1.5, 5) for value in element[field]]
            if "rotation" in element:
                element["rotation"]["origin"] = [round(8 + (value - 8) * 1.5, 5)
                                                    for value in element["rotation"]["origin"]]
        model = {"ambientocclusion": False,
                 "textures": module.textures(profile, f"item/weapon/ghast/{'charged' if charged else 'idle'}"),
                 "display": {"ground": {"scale": [.52]*3}, "fixed": {"scale": [.52]*3},
                             "gui": {"rotation": [25, -30, 0], "scale": [.8]*3}},
                 "elements": elements}
        path = ASSETS / "models/item/basic_projectile/ghast" / (state + ".json")
        outputs[path] = (json.dumps(model, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    return outputs


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--preview-dir", type=Path)
    args = parser.parse_args()
    directory = args.preview_dir.resolve() if args.preview_dir else None
    target = (REPO / "target").resolve()
    if directory is not None and directory != target and target not in directory.parents:
        raise ValueError("Projectile preview must stay under target/")
    for path, data in build().items():
        dest = directory / path.relative_to(REPO) if directory else path
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)
    print("Authored only the two Ghast basic-projectile models at visual scale 1.5.")


if __name__ == "__main__":
    main()
