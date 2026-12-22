"""Low-end mesh fallback for the six reworked heroes' native cast scenes."""
import argparse
import json
from pathlib import Path

from six_hero_weapons import ASSETS, reference, selector, write
from v6_skill_effects import Model, model


# Per-skill motion and form are also used by the client when GPU effects are disabled.
SKILLS = {
    "stray": ("#9DE4EE", "ice pulse brace", "lance thrust reach", "fletch coil charge",
              "tundra rise spread", "tether thrust reach"),
    "bogged": ("#B6FA4D", "spore pulse brace", "mist coil charge", "sac rise reach",
               "fang shatter swing", "needle thrust reach"),
    "parched": ("#FFBC34", "coin orbit swing", "bolt thrust reach", "gust wing spread",
                "rubble rise charge", "beam thrust spread"),
    "illusioner": ("#B27EFF", "prism pulse brace", "shard thrust reach", "shell orbit charge",
                   "execution shatter swing", "court rise spread"),
    "creeper": ("#B8E055", "grave rise brace", "skull pulse reach", "vortex coil charge",
                "slash bloom swing", "storm orbit spread"),
    "charged_creeper": ("#9FEFF4", "lightning coil charge", "claws thrust reach", "fang shatter swing",
                        "fissure rise charge", "crater bloom spread"),
}


def fallback(hero, slot, motif):
    if (hero, slot) in (("bogged", "passive"), ("stray", "e"), ("parched", "e"), ("parched", "r"),
                        ("illusioner", "q"), ("illusioner", "w"), ("creeper", "passive"),
                        ("creeper", "e"), ("charged_creeper", "e")):
        mesh = Model()
    else:
        mesh = model(motif)
    b = mesh.box
    if hero == "stray":
        if slot == "e":
            for x, z, h in ((0, 0, 10), (-5, -3, 6), (4, -4, 4), (4, 5, 7), (-3, 5, 5)):
                b(x, 0, z, 2.5, h * .63, 2.5, 2, 45)
                b(x, h * .56, z, 1.1, h * .46, 1.1, 4, 45)
        elif slot == "r":
            for z in (-6, -.5, 5):
                for side in (-1, 1):
                    b(side * 2, -.38, z, .86, .85, 4.15, 4, side * 22.5)
        else:
            for side in (-1, 1):
                b(side * 1.42, -.5, 3.04, 1.57, 1.03, 6.62, 4, side * -22.5)
    elif hero == "bogged":
        if slot == "passive":
            for i in (-1, 0, 1):
                b(i * 3.12, 0, i * 2, 1.28, 3 + i, 1.28, 1)
                b(i * 3.12, 3 + i, i * 2, 3.56, 1.87, 3.56, 3, 45)
                b(i * 3.12, 4.8 + i, i * 2, 1.83, .78, 1.83, 4, 45)
        elif slot == "w":
            b(0, 3.2, 0, 2.52, 2.8, 2.52, 1, 45)
            b(0, 6, 0, 3.27, 1.22, 3.27, 3, 45)
        else:
            for i in (-1, 1):
                b(i * 3.3, -.4, .82, .72, .91, 9, 4, 0 if slot == "r" else -i * 22.5)
                b(i * 3.3, -.94, -2, 1.61, 1.91, 1.61, 3, 45)
    elif hero == "parched":
        if slot == "e":
            for i in range(7):
                x, z = (i * 5) % 13 - 6, (i * 7) % 11 - 5
                b(x, i % 3 + .2, z, .9, 5, .9, 4, -22.5, "x")
                b(x, 0, z, 2.75, .54, 2.51, 3, 45)
        elif slot == "r":
            for i in range(-2, 3):
                b(i * 2.86, -.37, 0, .75, .74, 13, 3, 22.5 * i)
                b(i * 4.57, -.82, 4.7, 1.73, 1.64, 2.5, 4, 22.5 * i)
        else:
            for i in (-1, 1):
                b(2.69 * i, .2, 1.32 * i, 1.32, .96, 4, 4, i * 22.5)
    elif hero == "illusioner":
        if slot == "q":
            for i in (-1, 1):
                b(i * 1.65, -.65, 1, 1.84, 1.3, 10.9, 3, -i * 22.5)
                b(i * 2.16, -.3, -4.61, 1.27, .6, 5.66, 4, 45 * i)
            b(0, -1, -.33, 2, 2, 2, 4, 45)
        elif slot == "w":
            for i in (-1, 1):
                b(i * 2.76, -1.61, 0, .98, 5.26, 1.24, 3, i * 45, "z")
                b(i * 2.76, -1.61, 0, .98, 5.26, 1.24, 3, -i * 45, "z")
            b(0, -1, 0, 3, 3, 3, 4, 45)
        else:
            b(0, .25, 0, 3.27, 4.15, 3.27, 3, 45)
            b(0, 4.13, 0, 2.16, 2.27, 2.16, 4, 45)
    elif hero == "creeper":
        if slot == "passive":
            b(0, 0, 0, 3.45, 7.24, 2.57, 1)
            b(0, 6.6, 0, 5.18, 5.15, 4.78, 2)
            for side in (-1, 1):
                b(side * 1.25, 9, 2.41, 1.07, .97, .28, 4)
                b(side * 2.1, .2, 0, 1.64, 1.78, 4.1, 1)
        elif slot == "e":
            for i in range(-2, 3):
                b(i * 3.14, .23, 2 - abs(i), 3.72, 1.02, 1.13, 4, -22.5 * i)
                b(i * 3.14, 1, -abs(i), 2.24, .79, 1.08, 2, -22.5 * i)
        else:
            for side in (-1, 1):
                b(side * 3.02, 2.43, 1.15, 5.65, .81, 1.94, 1, side * 22.5, "z")
                b(side * 4.02, 1.35, 2.15, 1.25, 1.25, 1.25, 4, 45)
    else:
        if slot == "e":
            for i, angle in enumerate((-22.5, 45, -22.5)):
                b((0, .69, 0)[i], i * 4, 0, 1.56, 5.24, 1.51, 4, angle, "z")
            for i in (-1, 1):
                b(i * 3.25, 0, 0, 6, .65, 1.03, 3, -i * 22.5)
                b(i * 4.75, .3, 1.72, 3.42, .62, 1.11, 4, i * 45)
        else:
            for i in (-1, 0, 1):
                b(i * 3, .2, 1, .73, 1.35, 8.23, 4, 22.5 * i)
    assert 0 < len(mesh.elements) <= 64
    for part in mesh.elements:
        if part["faces"]["up"]["uv"][0] >= 6:
            part["light_emission"] = 12
    return mesh


def generate(out):
    art = json.loads((ASSETS / "arena_art.json").read_text("utf-8"))
    fx = json.loads((ASSETS / "v6_skill_effects.json").read_text("utf-8"))
    for hero, (color, *profiles) in SKILLS.items():
        profession = ASSETS.parents[1] / f"data/mobarena/mobarena/professions/{hero}.json"
        skills = json.loads(profession.read_text("utf-8"))["skills"]
        bindings = art["castBindings"][hero] = {}
        effects = fx["skills"][hero] = {}
        for slot, recipe in zip(("passive", "q", "w", "e", "r"), profiles, strict=True):
            skill = art["skillSlots"][hero][slot]
            motif, motion, form = recipe.split()
            mesh = fallback(hero, slot, motif)
            path = f"fx/v6/{hero}/{skill}"
            item = selector(reference(path))
            write(out / f"items/{path}.json", item)
            write(out / f"items/fx/cast/{hero}/{skill}.json", item)
            write(out / f"models/item/{path}.json",
                  dict(ambientocclusion=False, textures=dict(mat="mobarena:item/fx/v6/" + hero, particle="#mat"),
                       elements=mesh.elements))
            field = skills[skill].get("area", {}).get("anchor") == "ground"
            meta = dict(motion=motion, grounded=field, bounds=mesh.bounded())
            effects[skill] = dict(**meta, selector=path, color=color, motif=motif, form=form,
                                  weight=.38 if slot != "r" else .56)
            binding = bindings[skill] = f"{hero}_{skill}"
            art["castProfiles"][binding] = dict(**meta, scale=[1, 1, 1], lift=0)
    write(out / "arena_art.json", art, True)
    write(out / "v6_skill_effects.json", fx)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", type=Path, default=ASSETS)
    generate(parser.parse_args().out)
