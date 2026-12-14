"""Articulate the six soft-body and aquatic costumes from their original, UV-mapped meshes.

The extensions own geometry and material passes. They share the original, high-resolution
atlases, so no second full-body glow draw or new collision volume is required.
"""
from __future__ import annotations

import json
from copy import deepcopy
from pathlib import Path


ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena"
SIDES = (("right", -1), ("left", 1))
HEROES = ("slime", "magma_cube", "creeper", "charged_creeper", "guardian", "elder_guardian")


def relative(point, origin):
    return [round(coord - pivot, 5) for coord, pivot in zip(point, origin)]


class Costume:
    def __init__(self, base):
        self.base = base["bones"]
        self.mesh = deepcopy(base)
        self.bones = self.mesh["bones"]
        self.passes = {item["id"]: item["boxes"] for item in self.mesh["renderPasses"]}
        if "emissive_opaque" not in self.passes:
            glow = {}
            self.mesh["renderPasses"].append({
                "id": "emissive_opaque", "blend": "opaque", "emissive": True, "boxes": glow,
            })
            self.passes["emissive_opaque"] = glow

    def joint(self, name, parent, offset, rotation=(0, 0, 0)):
        self.bones[name] = dict(parent=parent, offset=list(offset), rotation=list(rotation), boxes=[])
        return name

    def separate(self, source, groups, assign):
        """Keep each facet and its authored UV/pass when moving it to a child pivot."""
        old = self.bones[source]
        old_boxes = old["boxes"]
        old_corners = old.pop("corners", {})
        old["boxes"] = []
        pivots = {source: (0, 0, 0)}
        for target, parent, pivot in groups:
            self.joint(target, parent, relative(pivot, pivots[parent]))
            pivots[target] = pivot
        material = {}
        for pass_name, table in self.passes.items():
            for index in table.pop(source, []):
                material[index] = pass_name
        for index, box in enumerate(old_boxes):
            target = assign(index, box) or source
            pivot = pivots[target]
            node = self.bones[target]
            new_index = len(node["boxes"])
            node["boxes"].append(box[:2] + relative(box[2:5], pivot) + box[5:])
            if str(index) in old_corners:
                node.setdefault("corners", {})[str(new_index)] = [
                    relative(vertex, pivot) for vertex in old_corners[str(index)]
                ]
            self.passes[material[index]].setdefault(target, []).append(new_index)

    def light(self, bone, indices):
        """Light only the chosen inserts, leaving their supporting metal in normal light."""
        opaque = self.passes["opaque"][bone]
        lit = self.passes["emissive_opaque"].setdefault(bone, [])
        for index in indices:
            opaque.remove(index)
            lit.append(index)
        if not opaque:
            del self.passes["opaque"][bone]

    def facet(self, bone, sample, corners, material="opaque"):
        # CubeListBuilder derives UV extents from the original box. The face positions
        # are substituted after baking, using the same eight-corner ordering as v9.
        part = self.bones[bone]
        index = len(part["boxes"])
        source, sample_index = sample
        part["boxes"].append(self.base[source]["boxes"][sample_index])
        part.setdefault("corners", {})[str(index)] = [
            [round(coord, 4) for coord in vertex] for vertex in corners
        ]
        self.passes[material].setdefault(bone, []).append(index)

    def taper(self, bone, sample, rear, front, material="opaque"):
        """A tapered block, endpoints given as (x, y, z, half-width, half-height)."""
        self.facet(bone, sample, [
            (x + sx * width, y + sy * height, z)
            for sx in (-1, 1) for sy in (-1, 1)
            for x, y, z, width, height in (front, rear)
        ], material)

    def write(self, hero):
        # Include the resting extremities when the avatar is close to a frustum edge.
        target = ASSETS / "costume_extensions" / (hero + ".json")
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps(self.mesh, ensure_ascii=False, separators=(",", ":")) + "\n",
                          encoding="utf-8")


def gel(costume):
    # The eyebrows close independently while the mouth compresses for the pad spit.
    costume.separate("face", [
        ("pupil_right", "face", (-2.98, 0, -5.9)),
        ("pupil_left", "face", (2.98, 0, -5.9)),
        ("mouth", "face", (0, 3.22, -6.18)),
    ], lambda i, box: "mouth" if i >= 6 else {2: "pupil_right", 5: "pupil_left"}.get(i))
    # Each gel hand is a folded extension of the shell. The luminous bubble sits
    # inside the transparent palm and trails its extrusion by a few frames.
    for side, sign in SIDES:
        arm = costume.joint("gel_arm_" + side, "body", (sign * 7.7, 3.45, -2.8))
        palm = costume.joint("gel_palm_" + side, arm, (sign * 1.87, .58, -2.82))
        seed = costume.joint("seed_" + side, palm, (0, -.36, -1.73))
        costume.taper(arm, ("shell", 13), (0, 0, 1.6, 1.6, 1.38),
                      (sign * 1.92, .55, -3.4, 1.31, 1.79), "translucent")
        costume.taper(palm, ("shell", 11), (0, 0, .72, 1.36, 1.64),
                      (sign * .36, -.18, -1.98, 1.92, 1.88), "translucent")
        costume.taper(palm, ("shell", 14), (sign * .36, -.18, -1.98, 1.92, 1.88),
                      (sign * .32, -.29, -3.14, 1.04, .97), "translucent")
        costume.taper(seed, ("face", 2), (0, 0, .5, .28, .34),
                      (.18 * sign, -.14, -.45, .36, .49), "emissive_opaque")
        for j in range(3):
            # Pellets of the denser core show through the thin gel fingers.
            joint = costume.joint(f"digit_{side}_{j}", palm, ((j - 1) * .86, -.14, -2.25))
            costume.taper(joint, ("core", 8 + j), (0, 0, .4, .34, .62),
                          (.07 * sign, -.2, -.82 + abs(j - 1) * .23, .28, .39))
    costume.mesh["visualBounds"] = [[-11.85, 2.34, -10.0679], [11.85, 24, 9.857]]


def basalt(costume):
    # Melt rims breathe independently of the basalt. Keep the old five tier pivots
    # so the existing leap solver and the new arm joints share the same parent motion.
    for layer in range(4):
        node = f"layer_{layer}"
        seam = f"seam_{layer}"
        joints = [(seam, node, (0, -2.62, 0))]
        select = {}
        hot = costume.passes["emissive_opaque"][node]
        if layer == 3:
            for side, sign in SIDES:
                brow = "lens_" + side
                joints.append((brow, node, (sign * 4.0, .45, -10.3)))
                start = 267 if sign < 0 else 273
                select.update({i: brow for i in range(start, start + 6)})
        for i in hot:
            select.setdefault(i, seam)
        costume.separate(node, joints, lambda i, box: select.get(i))

    for side, sign in SIDES:
        cuff = costume.joint("cuff_" + side, "layer_2", (sign * 11.31, .85, -2.55))
        fist = costume.joint("basalt_fist_" + side, cuff, (1.77 * sign, 1.36, -3.59))
        costume.taper(cuff, ("layer_2", 21), (0, -.25, .8, 1.34, 1.94),
                      (sign * 1.77, 1.36, -3.7, 1.8, 1.51))
        costume.taper(fist, ("layer_3", 34), (0, 0, 1.1, 1.52, 1.5),
                      (0, .12, -1.74, 2.04, 2.06))
        costume.taper(fist, ("layer_3", 270), (0, .12, -1.74, 1.92, 1.88),
                      (0, 0, -2.12, 1.87, 1.86), "emissive_opaque")
        for i in range(3):
            x = (i - 1) * 1.26
            costume.taper(fist, ("layer_2", 26 + i), (x, .04, -2.04, .55, 1.84),
                          (x + sign * .1, -.32, -3.4 + .37 * abs(i - 1), .46, 1.22))
    costume.mesh["visualBounds"][0][0] = -15.12
    costume.mesh["visualBounds"][1][0] = 15.12


def legs(charged):
    for side, sign in SIDES:
        for fore in (True, False):
            if charged:
                bone = side + ("_front_leg" if fore else "_hind_leg")
            else:
                bone = ("leg_front_" if fore else "leg_rear_") + side
            yield side, sign, fore, bone


def powder(costume, charged):
    # The low rows of overlapping scales hide the two seam lines when the knee
    # folds. All claws and the charged variant's ankle cuff follow the same foot.
    for _, sign, fore, leg in legs(charged):
        direction = -1 if fore else 1
        knee = leg + "_knee"
        foot = leg + "_pad"
        def assign(index, box):
            if 12 <= index <= 14 or index >= 63:
                return foot
            if 6 <= index < 12 or 31 <= index < 63:
                return knee
            return leg
        costume.separate(leg, [
            (knee, leg, (.96 * sign, 3.36, direction * 1.35)),
            (foot, knee, (1.62 * sign, 7.05, direction * 2.15)),
        ], assign)
    costume.separate("tail_0", [("brush", "tail_0", (.24, 1.26, 4.55))],
                     lambda i, row: "brush" if row[4] + row[7] * .5 > 4.55 else None)
    costume.light("sternum_clasp", [1])
    for side, sign in SIDES:
        # Tucked, folded leaf horns stretch forward on impact. The conductive
        # variant has forked tips and a separate, luminous copper filament.
        horn = costume.joint("brow_plate_" + side, "head", (sign * 3.43, -3.02, -4.01))
        tip = costume.joint("brow_tip_" + side, horn, (.31 * sign, -.72, -1.12))
        costume.taper(horn, ("head", 0), (0, 0, .78, 1, .76), (.31 * sign, -.72, -1.18, .68, .67))
        costume.taper(tip, ("head", 17), (0, 0, .19, .71, .69),
                      (.29 * sign, -.35, -1.15, .14, .16))
        costume.taper(tip, ("face_embers", 2), (0, -.64, .04, .14, .06),
                      (.27 * sign, -.53, -1.12, .08, .05), "emissive_opaque")
        if charged:
            costume.taper(tip, ("capacitor_crystal", 0), (sign * .28, -.24, -.15, .21, .27),
                          (sign * .89, -.89, -.85, .05, .08), "emissive_opaque")
    costume.mesh["visualBounds"][0][2] = -7.98


def marine(costume, elder):
    anchor = "eye" if elder else "head"
    if elder:
        # Move the convex iris as one unit. Its ivory surround stays in place.
        iris = [i for i, row in enumerate(costume.bones[anchor]["boxes"])
                if row[7] <= .39 and abs(row[2] + row[5] / 2) < 1.04]
        for side, _ in SIDES:
            costume.light("brow_" + side, [2, 5, 8, 11])
    else:
        iris = [22, 23, 24, 25]
    costume.separate(anchor, [("iris", anchor, (0, 0, -2.65 if elder else -.86))],
                     lambda i, box: "iris" if i in iris else None)
    # Keep the dark pupil within its glowing amber edging.
    lit_iris = [0, 2, 3]
    if elder:
        lit_iris = [i for i, box in enumerate(costume.bones["iris"]["boxes"]) if box[5] != .87]
    costume.light("iris", lit_iris)
    for i in range(12):
        spike = f"spike_{i:02}"
        tip = f"thorn_{i:02}"
        index = 3 if elder else 4
        base = costume.bones[spike]["boxes"][index][3]
        costume.separate(spike, [(tip, spike, (0, base, 0))],
                         lambda j, box: tip if j in (index, index + 1) else None)
        costume.light(tip, [1])
    # Set folding fins just behind the forward lateral spines. Thin inner rays
    # keep their glow as the larger stone plates fan out in side view.
    for side, sign in SIDES:
        parent = "fin_" + side if elder else "body"
        pivot = (sign * 1.4, 0, 1.25) if elder else (sign * 5.36, 16.1, .8)
        fin = costume.joint("sail_" + side, parent, pivot)
        length = 1.4 if elder else 1
        for j in range(3):
            y = (j - 1) * length * .71
            reach = length * (3.3 - abs(j-1) * .72)
            costume.taper(fin, ("body", 2), (sign * reach, y * 2.2, reach * 1.19, .14, .18),
                          (0, y * .8, -.53, .61, .56))
            costume.taper(fin, ("spike_00", 4), (sign * reach, y * 2.2, reach * 1.19, .12, .1),
                          (sign * .71, y - .24, .09, .12, .13), "emissive_opaque")
    if elder:
        # Three separate, stepped crown tines follow the elder's nod on reef and R.
        for i in range(3):
            x = (i - 1) * 3.33
            tine = costume.joint(f"diadem_{i}", "body", (x, -13.27, -7.37))
            height = 5.03 - abs(i-1) * 1.34
            costume.taper(tine, ("spike_00", 0), ((i - 1) * 1.3, -height, 1.75, .23, .27),
                          (0, -.35, -1.58, 1.56, 1.45))
            costume.taper(tine, ("brow_right", 2), ((i - 1) * 1.3, -height-.14, 1.68, .14, .16),
                          (0, -1.53, -1.59, .31, .38), "emissive_opaque")
        costume.mesh["visualBounds"][0][1] = -10.8382
    else:
        costume.mesh["visualBounds"][0][0] = -8.8
        costume.mesh["visualBounds"][1][0] = 8.8


def main():
    source = json.loads((ASSETS / "costume_meshes.json").read_text(encoding="utf-8"))
    for hero in HEROES:
        costume = Costume(source[hero])
        if hero == "slime":
            gel(costume)
        elif hero == "magma_cube":
            basalt(costume)
        elif hero.endswith("creeper"):
            powder(costume, hero == "charged_creeper")
        else:
            marine(costume, hero == "elder_guardian")
        costume.write(hero)


if __name__ == "__main__":
    main()
