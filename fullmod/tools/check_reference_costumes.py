"""Check the eight reference rebuilds through their shipped mesh, skin and HUD portrait.

Pass --base <git-revision> to check the scope of a rebuild against its starting
revision, or --jar <release.jar> to also check the resources packaged for the client.
"""

import argparse
from io import BytesIO
import json
import math
from pathlib import Path
import subprocess
from zipfile import ZipFile

from PIL import Image, ImageChops


FULLMOD = Path(__file__).resolve().parents[1]
ROOT = FULLMOD.parent
RESOURCES = FULLMOD / "src/main/resources"
ASSETS = RESOURCES / "assets/mobarena"
MESH = ASSETS / "costume_meshes.json"
OUTFITS = ASSETS / "default_outfits.json"
DATA = RESOURCES / "data/mobarena/mobarena"
CATALOG = DATA / "catalog/default.json"
MAGMA_HERO = DATA / "professions/magma_cube.json"
CREEPER_HERO = DATA / "professions/creeper.json"
CREEPER_RUN = DATA / "statuses/creeper_burning_run_v8.json"
TEXTURES = ASSETS / "textures/entity/costume"
PORTRAITS = ASSETS / "textures/gui/costume_portrait"
ITEM_TEXTURES = ASSETS / "textures/item/portrait"
ITEMS = ASSETS / "items/portrait"
ITEM_MODELS = ASSETS / "models/item/roster/portrait"
STYLES = ("blaze", "charged_creeper", "creeper", "magma_cube", "panda", "silverfish", "slime", "wither")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def vec(values, size):
    return len(values) == size and all(type(n) in (int, float) and math.isfinite(n) for n in values)


def read(path):
    return json.loads(path.read_bytes())


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT)


def check_scope(base, meshes):
    def previous(path):
        return git("show", f"{base}:{path.relative_to(ROOT).as_posix()}")

    old = json.loads(previous(MESH))
    require(meshes.keys() == old.keys(), "Mesh registry gained or lost styles")
    changed = {key for key in meshes if meshes[key] != old[key]}
    require(changed == set(STYLES), f"Unexpected mesh change set: {sorted(changed)}")
    old_catalog = json.loads(previous(CATALOG))
    magma = old_catalog["professions"]["magma_cube"]
    creeper = old_catalog["professions"]["creeper"]
    run = old_catalog["buffs"]["creeper_burning_run_v8"]
    for node, field, before, after in (
        (magma, "description", "八层玄武岩", "层叠的玄武岩"),
        (creeper, "description", "尾腹火药", "背部火药"),
        (creeper["skills"]["leap"], "summary", "尾腹火药", "背部火药"),
        (run, "description", "尾腹火药", "背部火药"),
    ):
        require(node[field].count(before) == 1, f"Missing baseline wording: {before}")
        node[field] = node[field].replace(before, after)
    for path, expected in ((CATALOG, old_catalog), (MAGMA_HERO, magma), (CREEPER_HERO, creeper), (CREEPER_RUN, run)):
        require(read(path) == expected, f"Unexpected catalog change: {path.name}")
    allowed = {path.relative_to(ROOT).as_posix() for path in (MESH, CATALOG, MAGMA_HERO, CREEPER_HERO, CREEPER_RUN)}
    for directory, ext in ((TEXTURES, "png"), (PORTRAITS, "png"), (ITEM_TEXTURES, "png"),
                           (ITEMS, "json"), (ITEM_MODELS, "json")):
        path = directory.relative_to(ROOT).as_posix()
        allowed.update(f"{path}/{style}.{ext}" for style in STYLES)
        if directory not in (TEXTURES, PORTRAITS):
            continue
        for style in STYLES:
            image_path = directory / f"{style}.png"
            with Image.open(BytesIO(previous(image_path))) as before, Image.open(image_path) as after:
                if before.size == after.size:
                    diff = ImageChops.difference(before.convert("RGBA"), after.convert("RGBA"))
                    require(diff.getbbox(alpha_only=False), f"{style}: {directory.name} pixels did not change")
    tree = RESOURCES.relative_to(ROOT).as_posix()
    tracked = git("diff", "--name-only", "-z", "--no-renames", base, "--", tree)
    untracked = git("ls-files", "-z", "--others", "--exclude-standard", "--", tree)
    changed = set((tracked + untracked).decode().split("\0")) - {""}
    require(changed == allowed, f"Resource scope: missing {sorted(allowed-changed)}, extra {sorted(changed-allowed)}")


def check_mesh(style, mesh, atlas):
    def check(ok, message):
        require(ok, f"{style}: {message}")

    bones = mesh["bones"]
    check(mesh["rig"] == "monster" and "body" in bones and bones["body"]["parent"] is None, "missing monster body root")
    lo, hi = mesh["visualBounds"]
    check(vec(lo, 3) and vec(hi, 3) and all(a < b for a, b in zip(lo, hi)), "invalid culling bounds")
    check(0 < mesh["previewScale"] <= 1, "invalid preview scale")
    check(atlas.size == (4 * mesh["width"], 4 * mesh["height"]), f"atlas dimensions disagree: {atlas.size}")
    pixels = atlas.convert("RGBA")
    passes = mesh["renderPasses"]
    check(1 <= len(passes) <= 4 and len({p["id"] for p in passes}) == len(passes), "invalid pass count or IDs")
    assignment = {}
    for render_pass in passes:
        blend = render_pass["blend"]
        check(blend in ("opaque", "translucent") and type(render_pass["emissive"]) is bool, "invalid draw pass")
        for name, indices in render_pass["boxes"].items():
            for i in indices:
                key = (name, i)
                check(key not in assignment and name in bones and type(i) is int and 0 <= i < len(bones[name]["boxes"]),
                      f"invalid or repeated pass index {key}")
                assignment[key] = blend

    ordered = set()
    count = 0
    for name, bone in bones.items():
        check(bone["parent"] is None or bone["parent"] in ordered, f"{name} has unordered/missing parent")
        ordered.add(name)
        check(vec(bone["offset"], 3) and vec(bone["rotation"], 3), f"{name} has invalid pose")
        for idx, points in bone.get("corners", {}).items():
            check(0 <= int(idx) < len(bone["boxes"]) and len(points) == 8 and all(vec(v, 3) for v in points),
                  f"{name}/{idx} has invalid facet vertices")
        for i, row in enumerate(bone["boxes"]):
            check(vec(row, 8), f"invalid cube {name}/{i}")
            u, v, _, _, _, w, h, d = row
            check(type(u) is int and type(v) is int and min(u, v) >= 0 and min(w, h, d) > 0,
                  f"{name}/{i} has invalid dimensions")
            check(u + 2*(w+d) <= mesh["width"] and v + d+h <= mesh["height"], f"{name}/{i} UV outside atlas")
            key = (name, i)
            check(key in assignment, f"{name}/{i} not drawn by any pass")
            # Sample the center of each of the six native box UV faces. This catches
            # unpainted islands and a transparent shell accidentally routed to cutout.
            centers = ((d+w/2, d+h/2), (d+w+d/2, d+h/2), (d+w/2, d/2),
                       (d/2, d+h/2), (2*d+w+w/2, d+h/2), (d+w+w/2, d/2))
            for x, y in centers:
                alpha = pixels.getpixel((int((u+x)*4), int((v+y)*4)))[3]
                check(alpha > 0 and (alpha < 255) == (assignment[key] == "translucent"),
                      f"{name}/{i}: texture alpha {alpha} disagrees with {assignment[key]} pass")
            count += 1
    check(count > 0, "empty costume")
    animated = {
        "blaze": {"head", "core", *(f"rod_{ring}_{i}" for ring in range(3) for i in range(4))},
        "charged_creeper": {"head", *(f"{side}_{end}_leg" for side in ("left", "right") for end in ("front", "hind"))},
        "creeper": {"head", *(f"leg_{end}_{side}" for side in ("left", "right") for end in ("front", "rear"))},
        "magma_cube": {"core", *(f"layer_{i}" for i in range(5))},
        "panda": {"head", *(f"{end}_{side}_leg" for side in ("left", "right") for end in ("front", "hind"))},
        "silverfish": {f"segment_{i}" for i in range(7)},
        "slime": {"core", "shell"},
        "wither": {"head", "head_left", "head_right", "jaw", "jaw_left", "jaw_right"},
    }[style]
    check(animated <= ordered, f"missing animated anchors: {sorted(animated-ordered)}")
    if style == "magma_cube":
        tiers = {name for name in ordered if name.startswith("layer_") and name[6:].isdigit()}
        check(tiers == animated - {"core"}, "expected five independent basalt courses")
    if style == "wither":
        for suffix in ("", "_left", "_right"):
            name = "mouth_origin" + suffix
            chain = []
            while name is not None and name in bones:
                chain.append(name)
                name = bones[name]["parent"]
            check("head" + suffix in chain and "body" in chain and len(chain) <= 32, f"unusable mouth {suffix}")
        check(len(bones) <= 2048, "server mouth rig exceeds its bone limit")
    return count


def check_portrait(style, portrait):
    require(portrait.mode == "RGBA" and portrait.size == (192, 192), f"{style}: invalid HUD portrait")
    alpha = portrait.getchannel("A")
    require(alpha.getpixel((96, 96)) == 255 and all(alpha.getpixel(pos) == 0
            for pos in ((0, 0), (191, 0), (0, 191), (191, 191))), f"{style}: invalid portrait mask")
    # The circular gradient remains present even when every model face fails to draw.
    # Compare its interior with the exact HUD backdrop to catch an empty portrait.
    subject = 0
    for y in range(32, 160):
        for x in range(32, 160):
            light = 1 - math.hypot(x+.5-96, y+.5-96) / (192*28/62)
            if light > 0:
                plain = (int(18+22*light), int(26+33*light), int(34+28*light), 255)
                subject += portrait.getpixel((x, y)) != plain
    require(subject > 0, f"{style}: portrait shows only its background")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", help="git revision from before the eight-style rebuild")
    parser.add_argument("--jar", type=Path, help="verify the release archive contains the working costume files")
    args = parser.parse_args()
    meshes, outfits, heroes = read(MESH), read(OUTFITS)["outfits"], read(CATALOG)["professions"]
    if args.base:
        check_scope(args.base, meshes)
    files = [MESH, OUTFITS, CATALOG, MAGMA_HERO, CREEPER_HERO, CREEPER_RUN]
    for style in STYLES:
        hero = heroes[style]
        appearance = hero["presentation"].get("appearance", {})
        require(style in outfits and style in hero["skins"] and appearance in ({}, {"model": style}),
                f"{style}: default selection would bypass its custom costume")
        atlas_path, portrait_path = (folder / f"{style}.png" for folder in (TEXTURES, PORTRAITS))
        token, model = (folder / f"{style}.json" for folder in (ITEMS, ITEM_MODELS))
        item_texture = ITEM_TEXTURES / f"{style}.png"
        files.extend((atlas_path, portrait_path, token, model, item_texture))
        require(read(token)["model"] == {"type": "minecraft:model", "model": f"mobarena:item/roster/portrait/{style}"}
                and read(model) == {"parent": "minecraft:item/generated", "textures": {"layer0": f"mobarena:item/portrait/{style}"}},
                f"{style}: hero selector does not point at its costume portrait")
        require(item_texture.read_bytes() == portrait_path.read_bytes(), f"{style}: selection and HUD portraits differ")
        mesh = meshes[style]
        with Image.open(atlas_path) as atlas, Image.open(portrait_path) as portrait:
            check_portrait(style, portrait)
            count = check_mesh(style, mesh, atlas)
            print(f"{style:16} {len(mesh['bones']):4} bones  {count:5} cubes  {6*count:6} quads  "
                  f"{len(mesh['renderPasses'])} passes  {atlas.width}x{atlas.height}")
    if args.jar:
        with ZipFile(args.jar) as jar:
            for path in files:
                name = path.relative_to(RESOURCES).as_posix()
                require(jar.namelist().count(name) == 1 and jar.read(name) == path.read_bytes(),
                        f"Missing, duplicate or stale release resource: {name}")


if __name__ == "__main__":
    main()
