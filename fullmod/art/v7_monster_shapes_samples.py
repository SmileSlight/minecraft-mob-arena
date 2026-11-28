"""The four v7 monster sample rigs, traced from the original approved JPEGs.

References: docs/art-concepts-v7-monsters/{models-3views,skill-forms}/
04-ender-dragon, 09-blaze, 11-charged-creeper and 25-ravager.
Coordinates are model pixels, +Y down, -Z forward; ground is Y=24.  Native
anatomy owns the silhouette.  All equipment is attached to that anatomy.
"""

import math

from costume_shapes import Shape, C, P, T, A, M, E, D, S


PALETTES = {
    # cloth/membrane, native skin, trim, accent, mask/hardware, eye, dark, secondary
    "ender_dragon": ("302334", "22282a", "8b8a80", "a17acb", "44494b", "edb2ff", "0f1316", "3d4445"),
    "ender_dragon_grounded": ("302334", "22282a", "8b8a80", "a17acb", "44494b", "edb2ff", "0f1316", "3d4445"),
    "blaze": ("302c27", "b56420", "b2903c", "ffc126", "484036", "fff1ae", "201e1b", "5b5550"),
    "charged_creeper": ("514036", "6d8051", "393c38", "4fc2e2", "986146", "efffff", "17221b", "83915e"),
    "ravager": ("602c2d", "484943", "c7baa0", "8e5c32", "383a38", "ffb342", "242722", "62625b"),
}

# Smoke uses its own non-metallic volume; the skull, basalt and twelve rods
# remain opaque. The renderer separates these materials before submission.
ALPHAS = {"blaze": {C: 64, S: 24}}
# Only this authored subtree receives fullbright lighting, never the soot or
# the complete creature. Child corona volumes inherit the same core pose.
EMISSIVE_BONES = {
    "ender_dragon": ("eye_glow_left", "eye_glow_right"),
    "ender_dragon_grounded": ("eye_glow_left", "eye_glow_right"),
    "blaze": ("core",),
    "charged_creeper": ("storm_arc_upper", "storm_arc_middle", "storm_arc_lower",
                        "skin_fissure_0", "skin_fissure_1", "skin_fissure_2",
                        "skin_fissure_3", "skin_fissure_4",
                        "eye_glow_left", "eye_glow_right"),
}
BONE_ALPHAS = {
    "charged_creeper": {
        **{f"storm_arc_{layer}": {A: 88} for layer in ("upper", "middle", "lower")},
        **{f"skin_fissure_{index}": {A: 80} for index in range(5)},
    },
}

# Local iron colours keep chain links legible without brightening the hide,
# brow plates, hoof cuffs or the rest of the saddle hardware.
EXTRA_MATERIALS = {"ravager": {"CHAIN_IRON": "858b88", "CHAIN_EDGE": "a0a6a1"}}

# Original 1.21.11 blaze.png head pixels, read from the official local client
# resource. The six 8x8 faces retain the vanilla white eyes/dark pupils and
# yellow-to-charred-orange gradient, without concept-board colour blending.
_BLAZE_COLORS = ("000000", "310e0b", "5f0201", "6c3100", "8b3401", "ab7501",
                 "d17800", "fc9600", "ffd528", "fff847", "ffff84", "ffffff")
_BLAZE_HEAD_ROWS = (
    "00000000889999884443432200000000", "0000000089aa98983323233400000000",
    "00000000889aa9883232332400000000", "000000009a8aaaa94332222300000000",
    "000000009989aa984322223300000000", "000000008999a9893232222400000000",
    "000000009aa99a984323323400000000", "00000000889999894433243200000000",
    "99aa9aa9a999999a9aa9aa999aaaa9aa", "8aa8a9889aaaa9a8889a8aa889aa6989",
    "69a8987889aa999887898a9676877687", "569697767b1981b76779696567746467",
    "45667575656657655757665446434446", "44454464543445344644544443234324",
    "24344323433434333234434323232323", "23223223232323223223223322232223",
)
EXTRA_MATERIALS["blaze"] = {"VANILLA_BLAZE_HEAD": "fff847"}
FLAT_MATERIALS = {"blaze": tuple(EXTRA_MATERIALS["blaze"])}
MATERIAL_TEXTURES = {"blaze": {"VANILLA_BLAZE_HEAD": {
    "palette": _BLAZE_COLORS, "rows": _BLAZE_HEAD_ROWS,
    # Same face order as hero_costumes.faces: front/right/top/left/back/bottom.
    "faces": ((8, 8, 8, 8), (16, 8, 8, 8), (8, 0, 8, 8),
              (0, 8, 8, 8), (24, 8, 8, 8), (16, 0, 8, 8)),
}}}

SIDES = ((-1, "right"), (1, "left"))


def _block(mesh, bone, material, x, y, z, w, h, d):
    """Split broad native masses without exceeding the shared dense-atlas UVs."""
    nx, ny, nz = (max(1, math.ceil(value / 11.4)) for value in (w, h, d))
    for ix in range(nx):
        for iy in range(ny):
            for iz in range(nz):
                mesh.center(bone, material,
                            x - w / 2 + w * (ix + .5) / nx,
                            y - h / 2 + h * (iy + .5) / ny,
                            z - d / 2 + d * (iz + .5) / nz,
                            w / nx, h / ny, d / nz)


def _chain(mesh, name, parent, points, material, width, depth=None, taper=.84):
    """Individually jointed angular cuboids, rather than a smoothed tube."""
    depth = width if depth is None else depth
    for i, (start, end) in enumerate(zip(points, points[1:])):
        mesh.rod(f"{name}_{i}", parent, material, start, end,
                 width * taper ** i, depth * taper ** i)


def _long_rod(mesh, name, parent, material, start, end, width, depth):
    delta = tuple(b - a for a, b in zip(start, end))
    length = math.sqrt(sum(value * value for value in delta))
    pitch = math.degrees(math.acos(max(-1, min(1, delta[1] / length))))
    yaw = math.degrees(math.atan2(delta[0], delta[2]))
    joint = mesh.bone(name, parent, start, (round(pitch, 3), round(yaw, 3), 0))
    count = max(1, math.ceil(length / (23.5 - depth)))
    for i in range(count):
        mesh.add(joint, material, -width / 2, length * i / count, -depth / 2,
                 width, length / count, depth)
    return joint


def _crystal(mesh, name, parent, point, size, lean=0):
    crystal = mesh.bone(name, parent, point, (lean, 0, 10 if lean >= 0 else -10))
    mesh.center(crystal, S, 0, -.13 * size, 0, .94 * size, .58 * size, .85 * size)
    mesh.center(crystal, A, 0, -.83 * size, 0, .62 * size, 1.1 * size, .58 * size)
    mesh.center(crystal, A, 0, -1.56 * size, 0, .35 * size, .6 * size, .33 * size)
    mesh.center(crystal, E, -.08 * size, -1.88 * size, -.03 * size,
                .13 * size, .21 * size, .16 * size)


def _dragon_web(mesh, bone, sign, outline):
    """A stepped XZ wing surface; Y follows its authored camber/fold."""
    step = .64
    x = min(point[0] for point in outline) + step / 2
    while x < max(point[0] for point in outline):
        crossings = []
        for a, b in zip(outline, outline[1:] + outline[:1]):
            if (a[0] <= x < b[0]) or (b[0] <= x < a[0]):
                t = (x - a[0]) / (b[0] - a[0])
                crossings.append((a[2] + t * (b[2] - a[2]), a[1] + t * (b[1] - a[1])))
        crossings.sort()
        for (z0, y0), (z1, y1) in zip(crossings[::2], crossings[1::2]):
            if z1 - z0 <= .12:
                continue
            count = max(1, math.ceil(max((z1 - z0) / 2.2, abs(y1 - y0) / 1.25)))
            for j in range(count):
                t = (j + .5) / count
                mesh.center(bone, C, sign * x, y0 + t * (y1 - y0), z0 + t * (z1 - z0),
                            step + .04, .25 + abs(y1 - y0) / count, (z1 - z0) / count + .035)
        x += step


def _dragon_wing(mesh, side, sign, grounded):
    # Shoulder -> elbow -> wrist -> outer web/fingers, rather than one
    # vertical placard parented straight to the torso.
    root = mesh.bone("wing_" + side, "body", (sign * 2.0, 5.8, -4.185))
    elbow_at = (3.9, .6, 5.3) if grounded else (11.5, -1.4, -3.0)
    wrist_at = (2.1, -3.7, 5.9) if grounded else (10.0, -.85, -2.3)
    p = lambda point: (sign * point[0], point[1], point[2])
    mesh.rod("wing_upper_" + side, root, P, (0, 0, 0), p(elbow_at), 1.7, 1.45)
    elbow = mesh.bone("wing_elbow_" + side, root, p(elbow_at))
    mesh.center(elbow, S, 0, 0, 0, 2.0, 1.8, 2.0)
    mesh.rod("wing_span_" + side, elbow, P, (0, 0, 0), p(wrist_at), 1.05, .9)
    wrist = mesh.bone("wing_wrist_" + side, elbow, p(wrist_at))
    mesh.center(wrist, P, 0, 0, 0, 1.6, 1.4, 1.8)
    outer = mesh.bone("wingtip_" + side, wrist)
    if grounded:
        tip = (1.85, 2.0, 11.0)
        fingers = ((1.9, 19.2, 10.0), (.3, 17.3, 5.9), (-1.5, 15.1, -.2))
        notches = ((1.1, 13.4, 7.1), (-.4, 11.4, 2.6))
        elbow_edge, shoulder_edge = (-2.1, 3.7, -5.9), (-6.0, 3.1, -11.2)
    else:
        tip = (10.6, -1.2, -1.8)
        fingers = ((11.4, 1.7, 13.5), (2.0, 3.1, 20.5), (-8.3, 3.6, 18.0))
        notches = ((6.4, 2.4, 12.2), (-3.0, 3.3, 16.4))
        elbow_edge, shoulder_edge = (-10.0, .85, 2.3), (-21.5, 2.25, 5.3)
    outline = [(0, 0, 0), tip, fingers[0], notches[0], fingers[1],
               notches[1], fingers[2], shoulder_edge, elbow_edge]
    _dragon_web(mesh, outer, sign, outline)
    mesh.rod("wing_tip_spar_" + side, outer, P, (0, 0, 0), p(tip), .75, .65)
    for i, end in enumerate(fingers):
        _long_rod(mesh, f"wing_finger_{side}_{i}", outer, P, (0, 0, 0), p(end),
                  .73 - .1 * i, .61 - .08 * i)
        mesh.rod(f"wing_hook_{side}_{i}", outer, T, p(end),
                 p((end[0] - .55, end[1] + .6, end[2] + .75)), .28, .27)
    # A hooked wing thumb and overlapping leading scales expose the joints.
    _chain(mesh, "wing_thumb_" + side, wrist,
           [(0, 0, 0), (sign * .9, -1.7, -.5), (sign * 1.1, -2.2, -1.7)], T, .44, .41, .68)
    for i in range(5):
        t = (i + .4) / 5
        mesh.center(elbow, S, sign * wrist_at[0] * t, wrist_at[1] * t - .45,
                    wrist_at[2] * t, 1.1, .36, .9)
    if grounded:
        for i in range(4):
            t = (i + .5) / 4
            _crystal(mesh, f"wing_crystal_{side}_{i}", outer,
                     (sign * (.6 + .3 * i), 1.4 + 11 * t, 1.5 + 5.8 * t), .7 + .08 * i, -12)
    # Larger membranes grow through the existing elbow/wrist hierarchy. The
    # grounded fold keeps its vertical reach so the web cannot enter the floor.
    for name, bone in mesh.bones.items():
        node = name
        while node is not None and node != root:
            node = mesh.bones[node]["parent"]
        if node != root:
            continue
        sx, sy, sz = 1.30, 1.0 if grounded else 1.20, 1.30
        if name != root:
            bone["offset"] = tuple(v * s for v, s in zip(bone["offset"], (sx, sy, sz)))
        bone["boxes"] = [(mat, x*sx, y*sy, z*sz, w*sx, h*sy, d*sz)
                         for mat, x, y, z, w, h, d in bone["boxes"]]


def _dragon_leg_angles(sign, fore, grounded):
    if grounded:
        return ((-22 if fore else 32, 0, sign * 5),
                (36 if fore else -52, 0, 0), (-14 if fore else 20, 0, 0))
    return ((60 if fore else 76, 0, sign * 6),
            (-105 if fore else -122, 0, 0), (45 if fore else 46, 0, 0))


def _dragon_finish(mesh):
    # The same grounded reference keeps both bodies at one anchor while the
    # airborne feet tuck up. Scaling about Y=24 preserves planted claw tips.
    reference = {}
    for sign, side in SIDES:
        for fore, kind in ((True, "front"), (False, "hind")):
            angles = _dragon_leg_angles(sign, fore, True)
            for suffix, rotation in zip(("leg", "knee", "ankle"), angles):
                reference[f"{side}_{kind}_{suffix}"] = rotation
            for i in range(3):
                reference[f"{side}_{kind}_toe_{i}"] = (0, 0, 0)

    def world(point, node):
        while node is not None:
            bone = mesh.bones[node]
            x, y, z = point
            rx, ry, rz = (math.radians(a) for a in reference.get(node, bone["rotation"]))
            y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
            x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
            x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
            point = tuple(a + b for a, b in zip((x, y, z), bone["offset"]))
            node = bone["parent"]
        return point

    soles = {}
    for side in ("left", "right"):
        for kind in ("front", "hind"):
            stem = f"{side}_{kind}"
            soles[stem] = max(world((xx, yy, zz), name)[1]
                for name in [stem + "_ankle"] + [stem + f"_toe_{i}" for i in range(3)]
                for _, x, y, z, w, h, d in mesh.bones[name]["boxes"]
                for xx in (x, x + w) for yy in (y, y + h) for zz in (z, z + d))
    floor = max(soles.values())
    for stem, sole in soles.items():
        bone = mesh.bones[stem + "_leg"]
        x, y, z = bone["offset"]
        bone["offset"] = (x, y + floor - sole, z)
    mesh.bones["body"]["offset"] = (0, 24 - floor, 0)
    scale = 1.6
    for name, bone in mesh.bones.items():
        bone["offset"] = tuple(value * scale for value in bone["offset"])
        if name == "body":
            x, y, z = bone["offset"]
            bone["offset"] = (x, y + 24 * (1 - scale), z)
        bone["boxes"] = [(material, *(round(value * scale, 3) for value in values))
                         for material, *values in bone["boxes"]]
    # Rounding dense cuboids must not accumulate into a new planted-foot Y.
    floor = max(world((xx, yy, zz), name)[1]
                for stem in soles for name in [stem + "_ankle"] + [stem + f"_toe_{i}" for i in range(3)]
                for _, x, y, z, w, h, d in mesh.bones[name]["boxes"]
                for xx in (x, x + w) for yy in (y, y + h) for zz in (z, z + d))
    x, y, z = mesh.bones["body"]["offset"]
    mesh.bones["body"]["offset"] = (x, y + 24 - floor, z)
    return mesh.bones


def _dragon(grounded=False):
    mesh = Shape(uv_bounds=(152, 128))
    body = mesh.bone("body")
    # Narrow sternum, tucked waist and long pelvis let the wings dominate the
    # silhouette, following Riot's current Shyvana dragon-form proportions.
    _block(mesh, body, P, 0, 8.8, .0, 4.25, 3.7, 16.2)
    _block(mesh, body, P, 0, 9.0, 9.99, 3.35, 3.15, 10.53)
    _block(mesh, body, S, 0, 9.35, 15.525, 3.6, 3.2, 8.37)
    _block(mesh, body, P, 0, 7.7, -5.4, 4.55, 4.2, 14.04)
    for sign, side in SIDES:
        for i in range(7):
            z = (-5.4 + i * 2.65) * 1.35
            mesh.center(body, S if i % 2 == 0 else P, sign * .5 * (4.4, 4.25, 4.1, 4.1, 4.1, 3.28, 3.5)[i],
                        8.5 + .09 * (i % 2), z, .36, 2.2 - .09 * i, 3.645)
            if i in (2, 5):
                mesh.center(body, A, sign * (2.3 if i == 2 else 1.86), 9.15, z, .1, .55, .297)
        for fore, z in ((True, -5.0), (False, 9.1)):
            kind = "front" if fore else "hind"
            upper_angle, knee_angle, ankle_angle = _dragon_leg_angles(sign, fore, grounded)
            leg = mesh.bone(f"{side}_{kind}_leg", body, (sign * 1.85, 9.8 if fore else 10.05, z * 1.35), upper_angle)
            mesh.center(leg, P, sign * .27, 2.7, .1, 2.3 if fore else 3.0, 6.25, 2.7 if fore else 3.35)
            mesh.center(leg, S, sign * .4, .9, -.35, 2.5 if fore else 3.05, 1.8, 2.85)
            knee = mesh.bone(f"{side}_{kind}_knee", leg, (sign * .45, 5.2, -.2 if fore else .8), knee_angle)
            mesh.center(knee, P, 0, 2.8, 0, 1.58 if fore else 1.88, 6.1, 1.9)
            mesh.center(knee, S, 0, .2, -.18, 2.0, 1.45, 2.2)
            ankle = mesh.bone(f"{side}_{kind}_ankle", knee, (0, 6.0, -.2), ankle_angle)
            mesh.center(ankle, P, 0, .95, -1.0, 2.65, 1.6, 4.3)
            for i in range(3):
                toe = mesh.bone(f"{side}_{kind}_toe_{i}", ankle,
                                ((i - 1) * .9, 1.2, -2.2), (0 if grounded else 22, 0, 0))
                mesh.center(toe, S, 0, .35, -.55, .64, 1.03, 2.4)
                mesh.center(toe, T, 0, .67, -1.85, .44, .54, 1.5)
    # An extended S-neck places the narrow hunting skull ahead of the chest.
    neck = mesh.bone("neck_base", body, (0, 6.5, -9.18))
    mesh.center(neck, P, 0, -1.3, -1.7, 4.55, 6.1, 8.4)
    upper = mesh.bone("neck_upper", neck, (0, -5.1 if grounded else -4.2, -3.1),
                      (-7 if grounded else -4, 0, 0))
    mesh.center(upper, P, 0, -1.05, -1.7, 3.4, 4.5, 7.5)
    for node, y, z, width, count in ((neck, -3.8, -5.7, 3.8, 4), (upper, -3.1, -5.3, 2.8, 3)):
        for i in range(count):
            mesh.center(node, S, 0, y + i * 1.28, z + i * .13, width - .13 * i, .82, .54)
    head = mesh.bone("head", upper, (0, -2.9 if grounded else -2.2, -3.7),
                     (7 if grounded else 4, 0, 0))
    mesh.center(head, P, 0, -.12, -1.5, 5.65, 3.35, 6.8)
    mesh.center(head, P, 0, .35, -5.9, 4.5, 2.0, 7.75)
    mesh.center(head, S, 0, .89, -6.3, 4.25, .9, 8.1)
    for sign, side in SIDES:
        mesh.center(head, D, sign * 2.64, -.49, -3.0, .43, 1.15, 2.8)
        eye = mesh.bone("eye_glow_" + side, head)
        mesh.center(eye, E, sign * 2.84, -.5, -3.15, .13, .39, 1.45)
        mesh.center(head, P, sign * 2.73, -1.14, -3.0, .8, .57, 3.7)
        mesh.center(head, D, sign * 1.3, -.17, -10.1, .85, .4, .16)
        _chain(mesh, "horn_" + side, head,
               [(sign * 2.05, -1.43, .8), (sign * 3.45, -3.19, 1.6),
                (sign * 4.1, -4.37, .0), (sign * 3.77, -4.79, -2.7),
                (sign * 3.12, -4.37, -4.5)], P, 1.25, 1.15, .76)
        mesh.center(head, T, sign * 3.18, -4.42, -4.34, .35, .35, .69)
        for i in range(2):
            _chain(mesh, f"cheek_spur_{side}_{i}", head,
                   [(sign * 2.45, .16 + i * .64, .8), (sign * (4.05 - i * .24), -.16 + i * .56, 3.2),
                    (sign * (4.35 - i * .24), -.8 + i * .56, 4.1)], S, .58, .55, .65)
    jaw = mesh.bone("jaw", head, (0, 1.0, -2.4), (5 if grounded else 9, 0, 0))
    mesh.center(jaw, D, 0, .2, -3.0, 3.95, .57, 8.2)
    mesh.center(jaw, P, 0, .72, -3.15, 4.25, .79, 8.5)
    for sign, _ in SIDES:
        for i in range(4):
            mesh.center(head, T, sign * 1.93, 1.27, -3.4 - i * 1.5, .26, .67 if i == 0 else .45, .38)
            mesh.center(jaw, T, sign * 1.78, -.2, -1.0 - i * 1.5, .25, .5, .35)
    _crystal(mesh, "crown_crystal", head, (0, -1.65, .3), .66, -12)
    for i in range(7):
        z = (-5.5 + i * 2.8) * 1.35
        ridge_y = 4.4 if i < 3 else 6.1 if i < 5 else 6.5 if i == 5 else 6.9
        _crystal(mesh, f"dorsal_crystal_{i}", body, (0, ridge_y, z),
                 .96 + .18 * math.sin((i + 1) * .65), 14)
        mesh.rod(f"dorsal_spine_{i}", body, P, (0, ridge_y + 1.2, z),
                 (0, ridge_y - .9, z + 1.9), .62, .65)
    tail = mesh.bone("tail_0", body, (0, 9.0, 16.335), (-5, 0, 0))
    for i in range(6):
        size, length = 2.5 - .31 * i, (2.8 - .14 * i) * 1.20
        mesh.center(tail, P, 0, 0, length / 2, size, size * .76, length + .3)
        mesh.center(tail, S, 0, -size * .31, length / 2, size * .82, .57, length + .07)
        _crystal(mesh, f"tail_crystal_{i}", tail, (0, -size * .38, length * .53), .5 - .043 * i, -16)
        if i < 5:
            tail = mesh.bone(f"tail_{i + 1}", tail, (0, .06, length), (-2 - i, 4 if i % 2 else -3, 0))
    for sign, side in SIDES:
        _chain(mesh, "tail_fork_" + side, tail,
               [(0, 0, 1.9), (sign * 1.2, -.4, 2.8), (sign * 2.1, -1.1, 3.9)], P, .75, .71, .6)
        _dragon_wing(mesh, side, sign, grounded)
    return _dragon_finish(mesh)


def _blaze_head(mesh, head):
    # One cube, six exact palette-indexed texture patches. Keeping this as
    # texture data avoids hundreds of pixel cuboids and their hidden faces.
    mesh.center(head, "VANILLA_BLAZE_HEAD", 0, 0, 0, 9.4, 8.8, 8.8)


def _blaze():
    mesh = Shape()
    body = mesh.bone("body")
    head = mesh.bone("head", body, (0, .4, 0))
    _blaze_head(mesh, head)
    # The reference has a solid, incandescent sun at the centre of the soot,
    # not a small gold outline around a dark hole. Overlapping white-gold
    # volumes expose the same filled core from front, side and rear views.
    core = mesh.bone("core", body, (0, 12.0, -.3))
    for y, width, depth in ((-2.55, 2.4, 2.2), (-1.75, 4.1, 3.7),
                            (-.75, 5.25, 4.65), (.35, 5.5, 4.8),
                            (1.45, 4.35, 3.9), (2.4, 2.8, 2.5)):
        mesh.center(core, E, 0, y, 0, width, 1.25, depth)
    # Broken amber corona, with irregular short rays around the large white
    # volume. The core subtree alone is emissive; these are not smoke cubes.
    for i in range(12):
        angle = i * math.tau / 12
        radius = 2.5 + .15 * (i % 3)
        node = mesh.bone(f"core_flare_{i}", core,
                         (math.cos(angle) * radius, math.sin(angle) * radius * 1.12,
                          -.08 + .17 * (i % 3)), (0, 0, i * 30))
        mesh.center(node, A, 0, 0, 0, .65 + .16 * (i % 3), 1.05, 1.65)
        if i % 3 == 0:
            mesh.center(node, E, -.12, -.15, -.88, .3, .62, .16)
    # A continuous but airy charcoal column. Closely spaced, overlapping
    # low-alpha lobes read as smoke, while their staggered sides leave true
    # negative space and keep the front of the central sun visible. The old
    # separated opaque cubes made this silhouette a stack of floating rocks.
    for i in range(25):
        y = 5.4 + i * .66
        angle = i * 2.39996
        radius = .55 + .18 * (i % 3)
        if 9.0 < y < 15.5:
            radius += .30
        # One controlled plume iteration: 30% wider billows, 15% longer tail
        # from the fixed neck. Head, solar core and all rod rings stay in place.
        x, z = math.cos(angle) * radius * 1.30, (math.sin(angle) * radius + .85) * 1.30
        y = 5.4 + (y - 5.4) * 1.15
        node = mesh.bone(f"smoke_{i}", body, (x, y, z),
                         (i * 7 % 25, i * 19 % 90, i * 11 % 31))
        size = (2.15 + .27 * (i % 4)) * 1.30
        mesh.center(node, C, 0, 0, 0, size * .70, size * .80, size * .72)
        mesh.center(node, S, 0, 0, 0, size, size * .57, size * .62)
        mesh.center(node, S, 0, 0, 0, size * .62, size * .91, size * .91)
    for i in range(8):
        a = i * 2.37
        radius = 2.6 + .55 * (i % 3)
        x, z = math.cos(a) * radius, math.sin(a) * radius
        # The front-centre shard hid the sun as a black plug in native view.
        # Keep it beside the smoke, outside the filled core's front silhouette.
        if i == 2:
            x = 3.6
        node = mesh.bone(f"basalt_{i}", body,
                         (x, 7.5 + i * 2.12, z),
                         (21 + i * 7, i * 17, 13 + i * 3))
        size = .62 + .14 * (i % 3) if i < 5 else 1.05 + .11 * (i % 2)
        mesh.center(node, M if i % 2 else D, 0, 0, 0, size, size * 1.24, size * .86)
    for layer, (radius, height, phase) in enumerate(((11.1, 7.3, 17), (9.0, 12.5, 64), (7.1, 18.0, 111))):
        for i in range(4):
            angle = math.radians(phase + i * 90)
            length = 5.55 + .42 * ((i + layer) % 3)
            node = mesh.bone(f"rod_{layer}_{i}", body,
                             (math.cos(angle) * radius, height + .36 * ((i + layer) % 3 - 1), math.sin(angle) * radius),
                             (4 * ((i + layer) % 3 - 1), phase + i * 90, (i % 2 * 2 - 1) * (4 + layer)))
            mesh.center(node, A, 0, .2, 0, .88, length, .89)
            mesh.center(node, P, -.08, -.9, .03, .98, length * .52, .98)
            mesh.center(node, D, 0, -length * .42, 0, 1.02, length * .28, 1.0)
            mesh.center(node, M, 0, -length * .57, 0, .68, .61, .67)
            mesh.center(node, T, 0, length * .25, 0, 1.01, .48, 1.02)
            mesh.center(node, D, 0, length * .25, -.53, .43, .27, .1)
            mesh.center(node, E, 0, length * .44, -.46, .44, .31, .1)
    return mesh.bones


def _stepped_bolt(mesh, name, parent, points, width=.2):
    # Right-angled stair segments are deliberately disconnected at selected
    # corners, preserving energetic lightning rather than a uniform halo.
    root = mesh.bone(name, parent)
    for i, (a, b) in enumerate(zip(points, points[1:])):
        mid = (b[0], a[1], a[2]) if i % 2 == 0 else (a[0], b[1], a[2])
        for j, (start, end) in enumerate(((a, mid), (mid, b))):
            length = math.dist(start, end)
            if length > .08:
                mesh.rod(f"{name}_step_{i}_{j}", root, E, start, end, width, width)
    return root


def _charged_bolt(mesh, name, parent, points, width):
    """Reference's cyan volume and white core, not a single hairline wire.

    A is a translucent electric sheath only in this explicit subtree; E is
    its opaque white core. Both are emissive without lighting moss or cuffs.
    The interrupted, open stair paths keep native skin plainly visible.
    """
    root = mesh.bone(name, parent)
    for i, (a, b) in enumerate(zip(points, points[1:])):
        segment = mesh.bone(f"{name}_segment_{i}", root, a)
        mid = (b[0], a[1], a[2]) if i % 2 == 0 else (a[0], b[1], a[2])
        for j, (start, end) in enumerate(((a, mid), (mid, b))):
            length = math.dist(start, end)
            if length <= .08:
                continue
            # One small break per several steps prevents a solid circular
            # cage; no whole-body transparent sphere or continuous halo.
            if (i + j) % 5 == 3 and length > width * 1.8:
                inset = min(.13, length * .08)
                direction = tuple((y-x)/length for x, y in zip(start, end))
                start = tuple(x + d*inset for x, d in zip(start, direction))
                end = tuple(y - d*inset for y, d in zip(end, direction))
            start = tuple(value - origin for value, origin in zip(start, a))
            end = tuple(value - origin for value, origin in zip(end, a))
            mesh.rod(f"{name}_band_{i}_{j}", segment, A, start, end, width, width * .84)
            mesh.rod(f"{name}_core_{i}_{j}", segment, E, start, end, width * .34, width * .31)
    return root


def _charged_creeper():
    mesh = Shape()
    body = mesh.bone("body")
    mesh.center(body, P, 0, 11.5, .05, 7.55, 14.5, 6.8)
    mesh.center(body, S, 0, 13.0, .08, 7.7, 8.9, 6.9)
    head = mesh.bone("head", body, (0, 1.05, -.4))
    # Flat, pure creeper block: no horns, ears, crest, helmet or shoulder arms.
    mesh.center(head, P, 0, 0, 0, 11.6, 10.7, 10.5)
    mesh.center(head, S, 0, -5.23, -.03, 11.55, .3, 10.46)
    for sign, side in SIDES:
        mesh.center(head, D, sign * 2.65, -.08, -5.33, 2.48, 2.65, .22)
        eye = mesh.bone("eye_glow_" + side, head, (sign * 2.65, .25, -5.47))
        mesh.center(eye, E, 0, 0, 0, 1.02, 1.45, .12)
        mesh.center(head, P, sign * 2.65, -1.38, -5.57, 2.63, .35, .35)
    mesh.center(head, D, 0, 1.82, -5.34, 2.18, 1.75, .24)
    mesh.center(head, D, 0, 3.15, -5.34, 4.9, 2.38, .24)
    for sign, _ in SIDES:
        mesh.center(head, D, sign * 1.85, 4.65, -5.34, 1.2, 1.18, .24)
    # Small bark-like raised plates interrupt only a fraction of native skin.
    for i, (x, y, z, w, h, d) in enumerate((
        (-4.8, -2.8, -5.31, 1.12, 2.0, .2), (4.8, 3.1, -5.31, 1.12, 1.6, .2),
        (5.85, -2.2, .8, .2, 2.1, 1.7), (-5.85, 1.9, 1.9, .2, 2.1, 1.45),
        (1.0, -3.3, 5.31, 2.2, 1.2, .2), (-2.4, 2.1, 5.31, 1.6, 2.0, .2),
    )):
        mesh.center(head, S if i % 2 else P, x, y, z, w, h, d)
    for sign, side in SIDES:
        for kind, z in (("front", -3.55), ("hind", 3.55)):
            leg = mesh.bone(f"{side}_{kind}_leg", body, (sign * 3.35, 18.0, z))
            mesh.center(leg, P, 0, 2.9, 0, 4.65, 6.2, 4.55)
            mesh.center(leg, S, 0, .55, 0, 4.72, 1.75, 4.6)
            mesh.center(leg, T, 0, 4.5, 0, 4.93, 1.35, 4.83)
            mesh.center(leg, D, 0, 5.7, -.1, 4.7, .6, 4.7)
            # The ground chain clasp is a small outside attachment.
            mesh.center(leg, M, sign * 2.55, 4.65, -.18, .55, 1.1, 1.05)
            mesh.center(leg, D, sign * 2.87, 5.32, -.18, .24, 1.02, .65)
            for x in (-1.42, 1.42):
                mesh.center(leg, T, x, 5.5, -2.44 if kind == "front" else 2.44, .56, 1.05, .6)
    # Supple crossed leather harness, straps, and separate metal buckles.
    _chain(mesh, "harness_cross_a", body, [(-3.8, 5.7, -3.51), (3.8, 15.1, -3.51)], C, 1.04, .41, 1)
    _chain(mesh, "harness_cross_b", body, [(3.8, 5.8, -3.55), (-3.8, 15.1, -3.55)], C, 1.04, .41, 1)
    for y in (6.3, 15.6):
        mesh.center(body, C, 0, y, 0, 8.1, 1.15, 7.28)
        # Native skin is restored above/below the thin belt rather than hidden
        # in a thick whole-body shell.
        mesh.center(body, M, -2.05, y, -3.83, 1.6, 1.6, .34)
        mesh.center(body, D, -2.05, y, -4.03, 1.0, 1.0, .12)
        mesh.center(body, C, -2.05, y, -4.11, .68, .68, .13)
    buckle = mesh.bone("harness_center", body, (0, 10.1, -3.93), (0, 0, 45))
    mesh.center(buckle, M, 0, 0, 0, 1.45, 1.45, .38)
    mesh.center(buckle, C, 0, 0, -.25, .9, .9, .18)
    for sign, side in SIDES:
        tower = mesh.bone("tower_" + side, body, (sign * 2.4, 10.4, 5.0))
        mesh.center(tower, T, 0, 2.1, 0, 2.45, 6.2, 2.05)
        for i in range(4):
            mesh.center(tower, T, 0, 5.1 + .7 * i, .04, 1.7 - .26 * i, .8, 1.45 - .22 * i)
        mesh.center(tower, M, 0, -1.7, 0, 1.3, 8.1, 1.22)
        mesh.center(tower, M, 0, -6.4, 0, .76, 2.25, .72)
        mesh.center(tower, M, 0, -7.85, 0, .36, 1.0, .36)
        mesh.center(tower, A, -.52, -1.7, -.67, .27, 7.7, .18)
        mesh.center(tower, E, .2, -1.0, -.7, .14, 4.5, .1)
        mesh.center(tower, T, 0, .75, -.1, 2.68, 1.5, 2.4)
        for y in (.35, 1.2):
            mesh.center(tower, M, sign * .83, y, -1.36, .27, .27, .18)
    for name, radius, y, phase, coverage in (("upper", 8.5, -.9, 18, 285), ("middle", 7.9, 10.6, 132, 265)):
        points = []
        for i in range(12):
            a = math.radians(phase + coverage * i / 11)
            points.append((math.cos(a) * radius, y + math.sin(a * 2.3) * 1.7,
                           math.sin(a) * (radius * .76)))
        # Outer band is 4.1–4.8% of the 11.6px head width; its thin white core
        # stays distinct instead of replacing the reference's 3D electric belt.
        _charged_bolt(mesh, "storm_arc_" + name, body, points, .48 if name != "middle" else .56)
    # Two open, vertically stepped discharges replace the old low horizontal
    # belt. They can flicker independently and never form a static floor ring.
    lower = mesh.bone("storm_arc_lower", body)
    for sign, side in SIDES:
        points = [(sign*6.7, 14.8, 2.5), (sign*8.3, 17.3, 3.5),
                  (sign*7.2, 19.1, 1.2), (sign*8.7, 21.1, -.5),
                  (sign*6.3, 22.1, -3.8)]
        _charged_bolt(mesh, "storm_arc_lower_" + side, lower, points, .48)
    for i, points in enumerate((
        [(-3.86, 8.1, -3.58), (-2.2, 9.1, -3.58), (-2.6, 11.1, -3.58), (-1.8, 11.9, -3.58)],
        [(5.86, -2.0, -1.3), (5.86, -.8, -.6), (5.86, .6, -1.4), (5.86, 2.0, -.8)],
        [(-4.0, 18.5, 5.9), (-3.0, 20.0, 5.9), (-3.7, 21.1, 5.9)],
        [(2.8, 7.6, -3.59), (1.2, 8.4, -3.59), (1.7, 10.2, -3.59), (.8, 10.8, -3.59)],
        [(-1.7, 1.5, 5.34), (-.4, 2.4, 5.34), (-.9, 3.4, 5.34), (.5, 4.0, 5.34)],
    )):
        _charged_bolt(mesh, f"skin_fissure_{i}", head if i in (1, 4) else body, points, .19)
    return mesh.bones


def _chain_links(mesh, name, parent, points):
    """Open square iron links with alternating orientation, not solid cables."""
    for i, (x, y, z) in enumerate(points):
        link = mesh.bone(f"{name}_{i}", parent, (x, y, z), (0, 0 if i % 2 else 70, 14 * (i % 3 - 1)))
        mesh.center(link, M, -.4, 0, 0, .23, 1.2, .24)
        mesh.center(link, M, .4, 0, 0, .23, 1.2, .24)
        mesh.center(link, S, 0, -.52, 0, .86, .23, .24)
        mesh.center(link, M, 0, .52, 0, .86, .23, .24)


def _ravager_chain_links(mesh, name, parent, points, surface_normal=(1, 0, 0)):
    """Connected open iron rings following the outside of the native hide."""
    root = mesh.bone(name, parent)
    lengths = [math.dist(a, b) for a, b in zip(points, points[1:])]
    total = sum(lengths)
    count = max(1, math.ceil(total / 1.14))

    def sample(distance):
        for start, end, length in zip(points, points[1:], lengths):
            if distance <= length:
                return tuple(a + (b - a) * distance / length for a, b in zip(start, end))
            distance -= length
        return points[-1]

    centers = [sample(total * i / count) for i in range(count + 1)]
    for i, point in enumerate(centers):
        before, after = centers[max(0, i - 1)], centers[min(count, i + 1)]
        delta = tuple(b - a for a, b in zip(before, after))
        size = math.sqrt(sum(value * value for value in delta))
        along = tuple(value / size for value in delta)
        # A broad ring face lies against the flank; alternate links turn out
        # of that plane to retain real open interlocking geometry in 3 views.
        nx, ny, nz = surface_normal
        across = (along[1] * nz - along[2] * ny,
                  along[2] * nx - along[0] * nz,
                  along[0] * ny - along[1] * nx)
        size = math.sqrt(sum(value * value for value in across))
        across = tuple(value / size for value in across)
        normal = (along[1] * across[2] - along[2] * across[1],
                  along[2] * across[0] - along[0] * across[2],
                  along[0] * across[1] - along[1] * across[0])
        twist = math.radians(70 if i % 2 else 0)
        across = tuple(a * math.cos(twist) + n * math.sin(twist)
                       for a, n in zip(across, normal))
        normal = (across[1] * along[2] - across[2] * along[1],
                  across[2] * along[0] - across[0] * along[2],
                  across[0] * along[1] - across[1] * along[0])
        ry = math.asin(max(-1, min(1, -across[2])))
        if abs(math.cos(ry)) > 1e-6:
            rx, rz = math.atan2(along[2], normal[2]), math.atan2(across[1], across[0])
        else:
            rx, rz = 0, math.atan2(-along[0], along[1])
        link = mesh.bone(f"{name}_{i}", root, point,
                         tuple(math.degrees(value) for value in (rx, ry, rz)))
        mesh.center(link, "CHAIN_IRON", -.42, 0, 0, .24, 1.42, .28)
        mesh.center(link, "CHAIN_IRON", .42, 0, 0, .24, 1.42, .28)
        mesh.center(link, "CHAIN_EDGE", 0, -.59, 0, 1.08, .24, .28)
        mesh.center(link, "CHAIN_IRON", 0, .59, 0, 1.08, .24, .28)


def _ravager():
    mesh = Shape()
    body = mesh.bone("body")
    _block(mesh, body, P, 0, 7.8, 3.8, 19.2, 15.6, 24.3)
    _block(mesh, body, S, 0, 9.8, 9.4, 18.1, 13.4, 15.1)
    _block(mesh, body, P, 0, 6.0, -4.3, 21.0, 15.4, 12.4)
    # Exposed, overlapping slate-hide folds: armour is confined to saddle,
    # brow, cuffs and a few small riveted shoulder plates.
    for sign, side in SIDES:
        for i in range(7):
            z = -6.8 + i * 3.2
            mesh.center(body, S if i % 2 else P, sign * (9.65 - .15 * max(0, i - 3)),
                        6.4 + .4 * (i % 3), z, 1.27, 9.5 - .36 * i, 3.25)
        for kind, z in (("front", -5.5), ("hind", 12.0)):
            leg = mesh.bone(f"{side}_{kind}_leg", body, (sign * 7.3, 12.4, z))
            mesh.center(leg, P, sign * .5, 1.2, .05, 5.8, 7.1, 6.5)
            mesh.center(leg, S, sign * .4, 5.2, -.15, 4.9, 6.1, 5.5)
            mesh.center(leg, M, sign * .4, 6.8, -.15, 5.25, 1.25, 5.8)
            mesh.center(leg, P, sign * .35, 9.8, -.7, 5.7, 3.6, 6.9)
            for i in range(3):
                mesh.center(leg, S if i % 2 else P, sign * .35 + (i - 1) * 1.76,
                            10.4, -3.65, 1.6, 2.4, 2.1)
            for x in (-1.55, 1.55):
                mesh.center(leg, S, x + sign * .4, 6.75, -3.14, .48, .5, .22)
    neck = mesh.bone("neck", body, (0, 5.6, -7.4))
    _block(mesh, neck, P, 0, -.2, -1.6, 13.8, 12.4, 11.2)
    head = mesh.bone("head", neck, (0, -.4, -6.3), (-4, 0, 0))
    _block(mesh, head, P, 0, .9, -.6, 13.2, 10.4, 10.8)
    mesh.center(head, S, 0, 4.6, -6.8, 10.0, 6.3, 5.2)
    mesh.center(head, M, 0, 3.0, -9.1, 9.2, 1.2, 1.1)
    mesh.center(head, D, 0, 4.8, -9.5, 6.5, 2.7, .25)
    for sign, side in SIDES:
        mesh.center(head, D, sign * 5.7, -.3, -4.65, 1.65, 1.7, 2.5)
        mesh.center(head, E, sign * 5.99, -.26, -4.8, 1.16, .55, 1.6)
        mesh.center(head, D, sign * 4.8, -.3, -6.08, 2.28, 1.38, .22)
        mesh.center(head, E, sign * 4.8, -.25, -6.23, 1.28, .56, .12)
        brow = mesh.bone("brow_" + side, head, (sign * 4.2, -1.8, -4.8), (0, sign * -7, sign * 9))
        mesh.center(brow, M, 0, 0, 0, 5.7, 1.6, 2.35)
        mesh.center(brow, S, 0, -.72, -.8, 5.4, .27, .38)
        for i in range(3):
            mesh.center(brow, S, -1.9 + i * 1.85, .1, -1.26, .34, .36, .18)
        # Curled ivory horns are native anatomy, with a small iron root collar.
        horn = mesh.bone("horn_" + side, head, (sign * 6.0, -1.4, -.65))
        mesh.center(horn, M, sign * .5, .1, 0, 2.1, 3.2, 3.2)
        points = [(sign * .9, 0, -.1), (sign * 3.5, .0, -1.15), (sign * 5.95, 1.3, -2.5),
                  (sign * 7.55, 3.0, -4.0), (sign * 7.65, 4.7, -5.3),
                  (sign * 6.6, 5.7, -6.4), (sign * 5.5, 5.25, -7.0)]
        _chain(mesh, "horn_ivory_" + side, horn, points, T, 2.85, 2.9, .83)
        for i, point in enumerate(points[1:-1]):
            mesh.center(horn, T, point[0], point[1], point[2], 2.4 * .84 ** i,
                        1.3 * .87 ** i, 2.5 * .83 ** i)
    # Two narrow brow plates leave most of the enormous stone face exposed.
    for i in range(4):
        mesh.center(head, M, 0, -3.6 + i * .4, 2.5 - i * 2.3, 4.7 + i * .5, .7, 2.7)
    jaw = mesh.bone("jaw", head, (0, 4.6, -4.1), (7, 0, 0))
    mesh.center(jaw, D, 0, .65, -2.5, 8.9, 1.4, 5.9)
    mesh.center(jaw, P, 0, 1.55, -2.7, 9.6, 1.7, 6.5)
    for sign, _ in SIDES:
        mesh.center(head, T, sign * 3.5, 5.6, -7.6, .78, 1.6, .91)
        mesh.center(jaw, T, sign * 3.2, -.25, -4.3, .65, 1.55, .82)
    ring = mesh.bone("nose_ring", head, (0, 5.4, -9.75))
    points = [(math.sin(math.radians(30 + i * 42.85)) * 2.15,
               1.9 - math.cos(math.radians(30 + i * 42.85)) * 2.15, 0) for i in range(8)]
    _chain(mesh, "nose_ring_segment", ring, points, M, .48, .48, 1)
    mesh.center(ring, S, -1.05, 0, 0, .7, .65, .55)
    mesh.center(ring, S, 1.05, 0, 0, .7, .65, .55)
    saddle = mesh.bone("saddle", body, (0, -1.3, 3.4))
    _block(mesh, saddle, C, 0, -.05, 0, 13.6, .9, 15.3)
    _block(mesh, saddle, M, 0, -.68, 0, 11.6, 1.1, 13.9)
    mesh.center(saddle, D, 0, -1.3, 0, 8.6, .27, 10.5)
    for z in (-6.4, 6.4):
        mesh.center(saddle, M, 0, -2.6, z, 12.8, 3.8, 1.1)
        mesh.center(saddle, S, 0, -4.28, z, 13.0, .47, 1.2)
        for sign, _ in SIDES:
            mesh.center(saddle, M, sign * 6.1, -3.4, z, 1.25, 4.3, 1.3)
    for sign, side in SIDES:
        banner = mesh.bone("banner_" + side, body, (sign * 10.2, 2.8, 4.5))
        for i in range(6):
            length = (7.9, 10.3, 12.1, 11.2, 9.0, 7.0)[i]
            z = -5.8 + i * 2.13
            mesh.center(banner, C, 0, length / 2, z, .46, length, 2.2)
            mesh.center(banner, D, sign * .27, length - .38, z + .45, .08, .7, .94)
        # Tattered black illager chevron, visible against the dark-red weave.
        _chain(mesh, "banner_sigil_" + side, banner,
               [(sign * .28, 3.0, -3.8), (sign * .28, 7.1, 0), (sign * .28, 3.0, 3.8)], D, .38, .48, 1)
        for z in (-5.4, -2.7, 0, 2.7, 5.4):
            mesh.center(banner, M, sign * .22, .3, z, .33, .62, .62)
        # The old flat side flag ended at Z=10.45, entirely in front of the
        # rump (Z=16.95). Fold just its trailing corner around the haunch,
        # leaving a broad open centre for the existing tail and both feet.
        fold = [(10.2, 9.8), (10.7, 12.0), (10.7, 14.3),
                (10.3, 16.6), (8.8, 17.45), (7.2, 17.45)]
        for i, ((x0, z0), (x1, z1)) in enumerate(zip(fold, fold[1:])):
            dx, dz = sign * (x1 - x0), z1 - z0
            length = (7.6, 9.2, 11.0, 10.2, 8.7)[i]
            panel = mesh.bone(f"banner_rear_fold_{side}_{i}", body,
                              (sign * (x0 + x1) / 2, 2.8, (z0 + z1) / 2),
                              (0, math.degrees(math.atan2(dx, dz)), 0))
            span = math.hypot(dx, dz) + .06
            mesh.center(panel, C, 0, length / 2, 0, .46, length, span)
            mesh.center(panel, D, sign * .27, length - .34, span * .2,
                        .08, .68, min(.7, span * .45))
        # The previous chain centres X=7.8..10.5 were buried in the X=10.5
        # shoulder or coincident with the side flag. Keep all drooping rings
        # outside that surface; short upper runs return to the iron saddle.
        for strand, sag in (("upper", 3.5), ("lower", 5.8)):
            points = [(sign * x, y, z) for x, y, z in (
                (6.5, -5.8, -3.0), (11.65, -1.6, -3.2),
                (11.75, sag - 1.4, -.3), (11.85, sag, 3.4),
                (11.75, sag - 1.4, 7.1), (11.65, -1.6, 10.1),
                (6.5, -5.8, 9.8))]
            _ravager_chain_links(mesh, f"saddle_chain_{side}_{strand}", body, points)
        # A rear quarter-chain lies beyond the rump and folded flag, rather
        # than depending on edge-on side rings to suggest the rear drape.
        _ravager_chain_links(mesh, "rear_chain_" + side, body,
                             [(sign * x, y, z) for x, y, z in (
                                 (2.0, -.2, 18.3), (5.2, .8, 18.3),
                                 (8.2, 3.3, 18.3), (10.8, 4.6, 18.3))], (0, 0, 1))
        # A second short cheek chain hangs from the horn collar.
        _ravager_chain_links(mesh, "cheek_chain_" + side, head,
                             [(sign * 7.55, .4, -.2)] +
                             [(sign * 7.55, 1.8 + i * .93, -.2 - i * .38) for i in range(6)])
        for i in range(3):
            plate = mesh.bone(f"shoulder_plate_{side}_{i}", body,
                              (sign * (5.8 + i * 1.5), .3 + i * 1.1, -4.9), (0, 0, sign * (8 + 7 * i)))
            mesh.center(plate, M, 0, 0, 0, 2.1, .68, 7.9)
            mesh.center(plate, S, 0, -.39, -2.6, .37, .22, .37)
            mesh.center(plate, S, 0, -.39, 2.6, .37, .22, .37)
    tail = mesh.bone("tail_0", body, (0, 8.4, 15.8), (24, 0, 0))
    _chain(mesh, "tail_link", tail, [(0, 0, 0), (0, 2.2, 1.5), (.2, 4.6, 2.0)], P, 1.23, 1.25, .77)
    mesh.center(tail, D, .2, 5.2, 2.2, 1.63, 2.3, 1.68)
    return mesh.bones


def model(style):
    """Return only the sample monster rigs, leaving other styles to their owner."""
    if style in ("ender_dragon", "ender_dragon_grounded"):
        return _dragon(style.endswith("_grounded"))
    if style == "blaze":
        return _blaze()
    if style == "charged_creeper":
        return _charged_creeper()
    if style == "ravager":
        return _ravager()
    return None
