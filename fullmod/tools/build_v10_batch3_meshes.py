"""Articulate the two mounts and four ground creatures on their existing bind poses.

The extensions are full shape definitions. Each source cuboid keeps its UVs and
each shaped corner is moved into the same local frame as its parent cuboid.
"""
from __future__ import annotations

import json
import math
from pathlib import Path

from PIL import Image, ImageDraw


ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena"
EXTENSIONS = ASSETS / "costume_extensions"
TEXTURES = ASSETS / "textures/entity/costume"
SIDES = ("left", "right")


def joint(parent, offset):
    return {"parent": parent, "offset": list(offset), "rotation": [0, 0, 0], "boxes": []}


def move_boxes(bones, source, destination, indices, offset):
    """Extract a hinged section, retaining the original world-space bind shape."""
    node = bones[source]
    child = joint(source, offset)
    boxes, corners = node["boxes"], node.get("corners", {})
    node["boxes"] = []
    node.pop("corners", None)
    for index, row in enumerate(boxes):
        moving = index in indices
        target = child if moving else node
        delta = offset if moving else (0, 0, 0)
        local = [value - shift for value, shift in zip(row[2:5], delta)]
        number = str(len(target["boxes"]))
        target["boxes"].append(row[:2] + local + row[5:])
        if str(index) in corners:
            target.setdefault("corners", {})[number] = [
                [value - shift for value, shift in zip(point, delta)]
                for point in corners[str(index)]
            ]
    bones[destination] = child


def passes(mesh, glow, translucent=()):
    """Assign a box to exactly one render pass, preserving alpha of the venom sac."""
    masks = {"opaque": {}, "emissive_opaque": {}, "translucent": {}}
    for bone, node in mesh["bones"].items():
        lights = glow.get(bone, ())
        for index in range(len(node["boxes"])):
            name = "translucent" if bone in translucent else (
                "emissive_opaque" if index in lights else "opaque")
            masks[name].setdefault(bone, []).append(index)
    mesh["renderPasses"] = [
        {"id": key, "blend": "translucent" if key == "translucent" else "opaque",
         "emissive": key == "emissive_opaque", "boxes": indexes}
        for key, indexes in masks.items() if indexes
    ]


def horse(mesh):
    bones = mesh["bones"]
    for side in SIDES:
        for end in ("front", "hind"):
            prefix = f"{side}_{end}"
            # The fetlock and hoof break independently during the recovery stride.
            move_boxes(bones, prefix + "_leg", prefix + "_knee", range(2, 6), (0, 3.9, 0))
            move_boxes(bones, prefix + "_knee", prefix + "_hoof", (2, 3), (0, 3.95, 0))
    move_boxes(bones, "head", "horse_jaw", (3,), (0, 1.55, -3.15))


def hunt_spider(mesh):
    # The three original oblique leg pieces were siblings. Both shank sections
    # now pivot through their common raised elbow, retaining the ankle's angle.
    bones = mesh["bones"]
    tree = {}
    for name, bone in bones.items():
        if name.startswith("spider_link_") and name.endswith(("_1", "_2")):
            knee = name.rsplit("_", 1)[0].replace("spider_link_", "spider_knee_")
            if knee not in tree:
                tree[knee] = joint(bone["parent"], bone["offset"])
            pivot = tree[knee]["offset"]
            bone["offset"] = [p - q for p, q in zip(bone["offset"], pivot)]
            bone["parent"] = knee
        tree[name] = bone
    mesh["bones"] = tree


def panda(mesh):
    bones = mesh["bones"]
    glow = {"taiji_medallion": range(76, 94)}
    for side in SIDES:
        glow["eye_patch_" + side] = (8, 10)
        for end in ("front", "hind"):
            prefix = f"{end}_{side}"
            upper, elbow, paw = (prefix + suffix for suffix in ("_leg", "_elbow", "_paw"))
            # 11 faces per barrel strip. The rope cuffs land on the forearm and
            # the separate paw section carries all four distal claws.
            move_boxes(bones, upper, elbow, range(33, 200), (0, 6.264, .4))
            move_boxes(bones, elbow, paw, [*range(33, 63), *range(159, 167)], (0, 7.34, -.8))
            # Recessed faceted sleeves bridge the two seams as the arm folds.
            for bone, width, height, depth in ((elbow, 6.25, 3.25, 6.1), (paw, 5.4, 2.4, 5.25)):
                # Sample a single dark fur island, expanding its corners instead
                # of extending UVs into the neighbouring cuff material.
                index = str(len(bones[bone]["boxes"]))
                bones[bone]["boxes"].append(bones[upper]["boxes"][12].copy())
                bones[bone]["corners"][index] = [
                    [x * width / 2, y * height / 2, z * depth / 2]
                    for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)
                ]
    passes(mesh, glow)


def rabbit(mesh):
    bones = mesh["bones"]
    glow = {}
    for side in SIDES:
        glow["eye_" + side] = (0, 1)
        for i in range(3):
            glow[f"steel_claw_{side}_{i}"] = (2,)
        ear = "ear_" + side
        move_boxes(bones, ear, "ear_tip_" + side, range(6, len(bones[ear]["boxes"])), (0, -2.65, 0))
    passes(mesh, glow)


def miner(mesh):
    bones = mesh["bones"]
    # The dorsal plates move in sequence. Each pivot is on the segment's back
    # instead of the chain origin, so charging does not pull the tail off-axis.
    for i in range(7):
        parent = f"segment_{i}"
        boxes = bones[parent]["boxes"]
        hinge_y = max(row[3] + row[6] for row in boxes[9:15])
        move_boxes(bones, parent, f"crest_{i}", range(9, 15), (0, hinge_y, -1.4))
    glow = {name: range(len(b["boxes"])) for name, b in bones.items()
            if name.startswith(("eye_", "joint_light_"))}
    passes(mesh, glow)


def cave_spider(mesh):
    bones = mesh["bones"]
    # An articulated sac compresses around the glowing venom cores. Separate
    # fang tips and the small catchlights remain readable from above.
    glow = {f"venom_core_{i}": range(5) for i in range(4)}
    glow["head"] = [i for i in range(8, 32) if (i - 8) % 3 != 0]
    for side in SIDES:
        glow[f"fang_tip_{side}"] = (0, 1, 2)
        glow[f"palp_{side}"] = (3,)
        for i in range(4):
            glow[f"claw_{side}_{i}"] = (0,)
        # Reuse the actual sac-rib joint as the hinge for the small fan of silk.
        sign = -1 if side == "right" else 1
        for i in range(3):
            rib = bones[f"sac_rib_{sign}_{i}"]
            rib["rotation"][2] += sign * (i + 1) * 2
    passes(mesh, glow, {"venom_sac"})


def emission(style, mesh, regions):
    """Bake a new material mask from native cube UV islands at the atlas's 4x scale."""
    width, height = mesh["width"] * 4, mesh["height"] * 4
    mask = Image.new("RGBA", (width, height))
    draw = ImageDraw.Draw(mask)
    for name, indexes, color in regions:
        for index in indexes:
            u, v, _, _, _, x, y, z = mesh["bones"][name]["boxes"][index]
            # Use the real floating dimensions from CubeListBuilder. Most of the
            # glints on these rigs are smaller than a single unscaled UV pixel.
            left, top = int(u * 4), int(v * 4)
            right = min(width, math.ceil((u + 2 * x + 2 * z) * 4))
            bottom = min(height, math.ceil((v + z + y) * 4))
            draw.rectangle((left, top, right - 1, bottom - 1), color)
    mask.save(TEXTURES / f"{style}_emissive.png")


def main():
    models = json.loads((ASSETS / "costume_meshes.json").read_text(encoding="utf-8"))
    EXTENSIONS.mkdir(exist_ok=True)
    for style, author in (("panda", panda), ("killer_rabbit", rabbit), ("silverfish", miner),
                          ("cave_spider", cave_spider), ("skeleton_horse_mount", horse),
                          ("spider_mount", hunt_spider)):
        mesh = models[style]
        author(mesh)
        (EXTENSIONS / f"{style}.json").write_text(json.dumps(mesh, separators=(",", ":")) + "\n",
                                                   encoding="utf-8")
    ice, twilight = (84, 184, 231, 205), (154, 70, 224, 187)
    emission("skeleton_horse_rider", models["skeleton_horse_rider"], [
        ("head", (6, 9), ice), ("rider_pauldron_left", (4, 6), ice),
        ("rider_pauldron_right", (4, 6), ice), ("body", (9, 10), (43, 85, 110, 150))])
    # Removing the jaw from the head moved the two original eye islands down one index.
    emission("skeleton_horse_mount", models["skeleton_horse_mount"], [
        ("head", (5, 7), ice),
        *((f"{side}_{end}_hoof", (1,), (37, 100, 138, 145))
          for side in SIDES for end in ("front", "hind"))])
    emission("spider_jockey", models["spider_jockey"], [
        ("head", (11, 12), twilight), ("head", range(26, 39, 3), (193, 83, 171, 176)),
        ("body", (5,), twilight)])
    emission("spider_mount", models["spider_mount"], [
        ("head", (5, 8, 11, 14, 19, 22, 25, 28), twilight),
        ("head", (6, 9, 12, 15, 20, 23, 26, 29), (245, 161, 207, 227)),
        ("spinneret", (3,), (124, 58, 158, 142))])


if __name__ == "__main__":
    main()
