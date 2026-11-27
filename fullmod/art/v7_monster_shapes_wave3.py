"""V7 wave three: two eight-legged spiders, a four-legged rabbit and seven-segment silverfish.

Native hide/chitin/fur remains the large surface; bands, dust/web and bright
eyes/venom are attached accents.  All appendages are visual costume geometry,
never gameplay actors or a substitute for private target poison marks.
Forward is -Z, Y points down, and the resting contact plane is Y=24.
"""

import math

from costume_shapes import Shape, C, P, T, A, M, E, D, S


# Eight materials retain the shared atlas contract. C/P/D are native anatomy;
# natural dust, web, cloth or venom occupy S/M/A; T is restricted to attachments.
PALETTES = {
    "cave_spider": ("193f46", "275d63", "655b50", "72d843", "258b39", "ef3028", "10282d", "81837c"),
    "spider": ("302922", "46372e", "a2937b", "872825", "62574b", "f32b25", "181614", "bfc0b1"),
    "killer_rabbit": ("ede9dc", "d4cbbb", "68635d", "632728", "46302a", "ff3b25", "261e1b", "ba8c83"),
    "silverfish": ("7b929b", "2c414e", "c4cabb", "58a7a7", "927550", "a474c3", "15252e", "526c79"),
}

# Mineral colours belong to specific plates, inlaid faults and worn teeth;
# they are neither a whole-body recolour nor a permanent poison/skill aura.
EXTRA_MATERIALS = {"silverfish": {
    "ORE_BLUE": "4d7187", "ORE_OCHRE": "9b805d", "ORE_QUARTZ": "c8d7d0",
    "VEIN_CYAN": "4caaa6", "DRAIN_VIOLET": "976cb1", "FAULT_AMBER": "be9254",
}}

# Only the outer membrane belongs to the translucent pass.  Mouthparts also
# use M, so a style-wide material alpha would incorrectly fade the fangs.
BONE_ALPHAS = {"cave_spider": {"venom_sac": {M: 144}}}
# Small poison inclusions are visible inside the membrane; they are not a
# second opaque green rear cover, and the external A mouthparts do not glow.
BONE_EMISSIVE = {"cave_spider": {"venom_sac": (A,)}}

# Explicit subsequent size design: the player requested a 2-3x Silverfish;
# 2.5x is visual only, independent from all three gameplay radii/collision.
SILVERFISH_VISUAL_SCALE = 2.5


def _scale_about_feet(bones, scale):
    """One similarity transform for the complete rig around feet Y=24.

    Scaling cubes alone leaves pivots and attachment points behind.  Every
    child offset scales with its geometry, while root offsets scale around
    the shared feet origin; rotations and the animation bone graph stay intact.
    Bounds, inventory fit, anatomy endpoints and wall support then all read
    these actual model-space dimensions through the existing metadata path.
    """
    for bone in bones.values():
        x, y, z = bone["offset"]
        bone["offset"] = (x * scale, 24 + (y - 24) * scale, z * scale) \
            if bone["parent"] is None else (x * scale, y * scale, z * scale)
        bone["boxes"] = [(box[0], *(value * scale for value in box[1:])) for box in bone["boxes"]]
    return bones


def _hull(mesh, bone, material, center, size, steps=7):
    """Stepped, solid native anatomy; separate slices fit the existing UV cells."""
    cx, cy, cz = center
    w, h, d = size
    for i in range(steps):
        q = (i + .5) * 2 / steps - 1
        taper = math.sqrt(max(.12, 1 - q * q))
        mesh.center(bone, material, cx, cy - h / 2 + h * (i + .5) / steps,
                    cz, w * taper, h / steps + .035, d * taper)


def _rod(mesh, name, parent, material, start, end, width, depth=None, tapered=False):
    """A tapered local-Y shaft with a stable parent for appendage animation."""
    depth = width if depth is None else depth
    dx, dy, dz = (b - a for a, b in zip(start, end))
    length = math.sqrt(dx * dx + dy * dy + dz * dz)
    rotation = (math.degrees(math.acos(max(-1, min(1, dy / length)))),
                math.degrees(math.atan2(dx, dz)), 0)
    joint = mesh.bone(name, parent, start, tuple(round(v, 3) for v in rotation))
    if tapered:
        for start_y, share, scale in ((0, .46, 1), (.46, .33, .75), (.79, .21, .43)):
            mesh.add(joint, material, -width * scale / 2, length * start_y,
                     -depth * scale / 2, width * scale, length * share + .025, depth * scale)
    else:
        mesh.add(joint, material, -width / 2, 0, -depth / 2, width, length, depth)
    return joint, length


def _band(mesh, bone, material, y, width, depth, thickness=.3):
    # An actual open four-sided cuff, rather than a solid armour sleeve.
    mesh.center(bone, material, 0, y, -depth / 2, width + thickness, .35, thickness)
    mesh.center(bone, material, 0, y, depth / 2, width + thickness, .35, thickness)
    mesh.center(bone, material, -width / 2, y, 0, thickness, .35, depth)
    mesh.center(bone, material, width / 2, y, 0, thickness, .35, depth)


def _web(mesh, parent, points, material=S, width=.095, prefix="web"):
    for i, (a, b) in enumerate(zip(points, points[1:])):
        _rod(mesh, f"{prefix}_{i}", parent, material, a, b, width, width)


def _shell_web(mesh, parent, points, normal, width, prefix):
    """Loose silk follows the outside of a stepped shell, never its interior.

    Subdivide before lifting each short span over the shell's actual boxes.
    Merely lifting the endpoints of a long diagonal still cuts through the
    convex abdomen.  Original span names remain available to the pose code.
    """
    axis, sign = normal
    shell = [box[1:] for box in mesh.bones[parent]["boxes"] if box[0] in (C, P)]
    path, labels = [], []
    for i, (a, b) in enumerate(zip(points, points[1:])):
        divisions = max(1, math.ceil(math.dist(a, b) / 1.35))
        for n in range(divisions):
            path.append([a[j] + (b[j] - a[j]) * n / divisions for j in range(3)])
            labels.append(f"{prefix}_{i}" if n == 0 else f"{prefix}_{i}_detail_{n}")
    path.append(list(points[-1]))
    # Adjacent spans share the same lifted node; no disconnected white dashes.
    for a, b in zip(path, path[1:]):
        candidates = [box for box in shell
                      if min(a[1], b[1]) - width / 2 <= box[1] + box[4]
                      and max(a[1], b[1]) + width / 2 >= box[1]]
        if candidates:
            limit = max(sign * (box[axis] + (box[axis + 3] if sign > 0 else 0))
                        for box in candidates) + width / 2 + .065
            for point in (a, b):
                point[axis] = sign * max(sign * point[axis], limit)
    for name, a, b in zip(labels, path, path[1:]):
        _rod(mesh, name, parent, S, a, b, width)


def _spider_leg(mesh, side, sign, index, hip, knee, toe, cave):
    root = mesh.bone(f"leg_{side}_{index}", "body", hip)
    k = tuple(b - a for a, b in zip(hip, knee))
    t = tuple(b - a for a, b in zip(hip, toe))
    thick = .88 if cave else 1.2
    upper, length = _rod(mesh, f"upper_{side}_{index}", root, C, (0, 0, 0), k, thick, tapered=True)
    mesh.center(upper, P, -.16 * sign, length * .26, -thick * .38,
                thick * .38, length * .43, thick * .28)
    joint = mesh.bone(f"knee_{side}_{index}", root, k)
    _hull(mesh, joint, P, (0, 0, 0), (thick * 1.18, thick * 1.25, thick * 1.13), 3)
    delta = tuple(b - a for a, b in zip(k, t))
    lower, length = _rod(mesh, f"lower_{side}_{index}", joint, C, (0, 0, 0), delta,
                         thick * .77, thick * .82, tapered=True)
    _band(mesh, lower, T, length * .36, thick * .8, thick * .85, .18 if cave else .22)
    _band(mesh, lower, T, length * .36 + .5, thick * .8, thick * .85, .18 if cave else .22)
    if cave:
        # The rusted mine cuff carries small separate rivets, not full leg armour.
        for sx in (-1, 1):
            mesh.center(lower, D, sx * thick * .47, length * .36 + .25, -.05, .2, .24, .24)
    else:
        # Short sparse chitin setae remain attached to the same eight legs.
        for n in range(3):
            y = length * (.56 + n * .115)
            _rod(mesh, f"leg_seta_{side}_{index}_{n}", lower, P,
                 (sign * thick * .25, y, 0), (sign * thick * .62, y + .63, .13), .12, tapered=True)
    claw = mesh.bone(f"claw_{side}_{index}", joint, delta)
    mesh.center(claw, D, 0, -.16, -.08, .27 if cave else .36, .32, .5)


def _spider(cave):
    mesh = Shape()
    # A smaller, lower, slimmer cave spider and a broad long-legged hunter.
    root_y = 17.4 if cave else 16.4
    mesh.bone("body", offset=(0, root_y, 0))
    _hull(mesh, "body", C, (0, -.15, -.85),
          (4.65, 3.55, 5.4) if cave else (6.45, 4.9, 7.2))
    mesh.center("body", D, 0, 1.2, -.1, 3.3 if cave else 4.5, .65, 4.1 if cave else 5.5)
    abdomen = mesh.bone("abdomen", "body", (0, -1.35 if cave else -2.2, 4.1 if cave else 5.2))
    aw, ah, ad = (6.1, 7.6, 8.0) if cave else (9.0, 9.0, 10.25)
    if cave:
        # The rear abdomen is an open split carapace, not a solid chitin egg
        # behind the poison.  Its forward volume still overlaps the thorax.
        _hull(mesh, abdomen, C, (0, -.25, -1.7), (aw, ah, 4.6), 9)
    else:
        _hull(mesh, abdomen, C, (0, -.25, 0), (aw, ah, ad), 9)
    # Longitudinal top plates stop short of the open venom sac / rear silk tuft.
    for i in range(5):
        z = -ad * .37 + i * ad * .175
        w = aw * (.69 + .16 * math.sin(i * .8))
        mesh.center(abdomen, P, 0, -ah * .43 + abs(i - 2) * .12, z, w, .26, ad * .16)
        for sign in (-1, 1):
            mesh.center(abdomen, C, sign * w * .43, -ah * .31, z + .12, .45, .72, ad * .15)
    if cave:
        sac = mesh.bone("venom_sac", abdomen, (0, .35, 1.55))
        _hull(mesh, sac, M, (0, 0, 0), (5.05, 5.5, 4.8), 9)
        # Separate internal inclusions give the membrane depth from every
        # side.  The previous broad A rear panel made even a translucent
        # membrane look like one opaque green wall.
        for i, (x, y, z, size) in enumerate(((-.6, .1, .15, (1.25, 2.4, 1.5)),
                                           (.85, -.75, -.35, (.95, 1.55, 1.05)),
                                           (.9, .95, .65, (.85, 1.3, 1.1)),
                                           (-1.2, 1.0, -.6, (.6, .8, .75)))):
            core = mesh.bone(f"venom_core_{i}", sac, (x, y, z))
            _hull(mesh, core, A, (0, 0, 0), size, 5)
        # Broken side carapace ribs expose the sac rather than covering it.
        for sign in (-1, 1):
            for i in range(3):
                _rod(mesh, f"sac_rib_{sign}_{i}", abdomen, C,
                     (sign * (2.8 + .08 * i), -2.65 + i * .4, .65 + i * .95),
                     (sign * (2.55 - .22 * i), 2.35, 1.75 + i * .95), .34, .42, tapered=True)
        web_mat = S
    else:
        # Dark dorsal spurs and a bone dust ridge are small attachments.
        for i in range(5):
            _rod(mesh, f"dorsal_spur_{i}", abdomen, T if i in (0, 4) else P,
                 (0, -ah * .45, -3.9 + i * 1.65),
                 (0, -ah * .45 - (.6 + .19 * (i % 3)), -3.55 + i * 1.65), .34, .4, tapered=True)
        web_mat = S
    # Sparse, irregular silk is a cage of individual threads, with open chitin between.
    if cave:
        # Posterior threads must be outside the membrane's maximum Z=3.95,
        # not buried under it at Z=3.6.  These open diagonals frame the bulb
        # and meet below it, as in the reference's hanging mine-web cage.
        for sign in (-1, 1):
            _web(mesh, abdomen, [(sign * .25, -4.16, -2.3),
                                (sign * 2.55, -2.65, 0),
                                (sign * 2.85, -.65, 2.5),
                                (sign * 1.25, 2.65, 4.25)], web_mat, .10,
                 f"abdomen_silk_{sign}")
            _web(mesh, abdomen, [(sign * .25, -3.65, 2.35),
                                (sign * 2.65, -1.7, 3.35),
                                (sign * 2.4, 1.2, 4.2)], web_mat, .10, f"silk_cross_{sign}")
            _web(mesh, abdomen, [(sign * .1, -4.15, 1.0),
                                (sign * 2.1, -2.75, 2.85),
                                (sign * 2.85, -.4, 3.25),
                                (sign * 1.25, 2.2, 4.4),
                                (0, 3.55, 4.65)], web_mat, .11, f"outer_silk_{sign}")
            _web(mesh, abdomen, [(sign * 2.25, -1.45, 4.15),
                                (-sign * .65, .2, 4.28),
                                (sign * .75, 1.8, 4.4),
                                (0, 3.55, 4.65)], web_mat, .10, f"rear_cross_silk_{sign}")
        _web(mesh, abdomen, [(-aw * .3, -ah * .37, -1.1), (0, -4.14, .1),
                            (aw * .35, -ah * .34, 1.2)], web_mat, .10, "silk_crown")
    else:
        for sign in (-1, 1):
            _shell_web(mesh, abdomen, [(sign * .25, -ah * .49, -3.1),
                                      (sign * aw * .36, -ah * .36, -1.2),
                                      (sign * aw * .49, -ah * .06, 1.6),
                                      (sign * aw * .27, ah * .33, ad * .45)], (0, sign), .095,
                       f"abdomen_silk_{sign}")
            _shell_web(mesh, abdomen, [(sign * aw * .1, -ah * .48, .8),
                                      (sign * aw * .42, -ah * .27, .2),
                                      (sign * aw * .47, ah * .13, 2.0)], (0, sign), .085,
                       f"silk_cross_{sign}")
            _shell_web(mesh, abdomen, [(sign * .1, -ah * .55, -ad * .25),
                                (sign * aw * .29, -ah * .46, -ad * .13),
                                (sign * aw * .49, -ah * .27, ad * .03),
                                (sign * aw * .5, -.1, ad * .27),
                                (sign * aw * .2, ah * .31, ad * .48)], (0, sign),
                       .105, f"outer_silk_{sign}")
            _shell_web(mesh, abdomen, [(sign * aw * .1, -ah * .55, ad * .16),
                                (sign * aw * .38, -ah * .4, ad * .08),
                                (sign * aw * .48, -ah * .12, -ad * .22),
                                (sign * aw * .35, ah * .2, -ad * .35)], (0, sign), .095,
                       f"outer_cross_silk_{sign}")
            # The reference's posterior web crosses the broad rear face, not
            # just the sides.  Its uneven open branches leave dark chitin visible.
            _shell_web(mesh, abdomen, [(sign * .35, -4.35, 2.25),
                                      (sign * 2.3, -2.8, 3.75),
                                      (sign * 3.25, -.7, 4.6),
                                      (sign * 2.35, 1.6, 4.45),
                                      (sign * .9, 3.05, 3.9)], (2, 1), .10,
                       f"rear_silk_{sign}")
            _shell_web(mesh, abdomen, [(sign * 2.2, -2.65, 4.05),
                                      (-sign * .7, -1.35, 4.75),
                                      (sign * 1.65, .55, 4.9),
                                      (sign * 2.35, 1.6, 4.45)], (2, 1), .09,
                       f"rear_cross_silk_{sign}")
        _web(mesh, abdomen, [(-aw * .3, -4.98, -1.1), (0, -4.98, .1),
                            (aw * .35, -4.98, 1.2)], web_mat, .085, "silk_crown")
    spinner = mesh.bone("spinnerets", abdomen, (0, ah * .22, ad * .48))
    for sign in (-1, 1):
        _rod(mesh, f"spinneret_{sign}", spinner, C if cave else M, (sign * .35, 0, 0),
             (sign * .45, .3, .95), .38, tapered=True)
    head = mesh.bone("head", "body", (0, -.4, -4.0 if cave else -5.4))
    hw, hh, hd = (4.6, 3.4, 3.9) if cave else (6.25, 4.8, 5.4)
    _hull(mesh, head, C, (0, -.45, -.2), (hw, hh, hd), 7)
    mesh.center(head, P, 0, -hh * .42, -.35, hw * .64, .35, hd * .64)
    # Exactly eight separate ruby eyes; both side and front faces carry real volumes.
    eye_layout = ((.58, -.65, 1.0), (1.18, -.86, .85), (.8, .03, .83), (1.64, -.18, .68))
    eye_scale = .7 if cave else .9
    for sign, side in ((-1, "right"), (1, "left")):
        for i, (ex, ey, sz) in enumerate(eye_layout):
            mesh.center(head, D, sign * ex * hw / 4.8, ey, -hd * .49, sz * eye_scale * 1.17,
                        sz * eye_scale * 1.12, .25)
            mesh.center(head, E, sign * ex * hw / 4.8, ey, -hd * .49 - .16,
                        sz * eye_scale * .77, sz * eye_scale * .77, .22)
            mesh.center(head, A if not cave else E, sign * ex * hw / 4.8 - .07, ey - .09,
                        -hd * .49 - .29, sz * eye_scale * .2, sz * eye_scale * .2, .09)
        jaw = mesh.bone(f"jaw_{side}", head, (sign * hw * .27, hh * .24, -hd * .36))
        _hull(mesh, jaw, C, (0, .35, -.5), (.9 if cave else 1.15, 1.2, 1.5), 3)
        _rod(mesh, f"fang_base_{side}", jaw, M if cave else T, (0, .3, -.8),
             (sign * .38, 1.8 if cave else 2.2, -1.35), .64 if cave else .78, tapered=True)
        _rod(mesh, f"fang_tip_{side}", jaw, A, (sign * .38, 1.7 if cave else 2.1, -1.35),
             (-sign * .18, 2.6 if cave else 3.05, -2.0), .4 if cave else .48, tapered=True)
        # Inner pedipalps are mouthparts, not extra walking legs.
        _rod(mesh, f"palp_{side}", head, C, (sign * .48, .65, -hd * .47),
             (sign * .42, 1.7, -hd * .66), .42, tapered=True)
        mesh.center(f"palp_{side}", M if cave else T, 0, .67, 0, .4, .37, .4)
    if cave:
        hip_x, knee_x, toe_x = 1.8, 6.15, 8.2
        hip_y, knee_y, toe_y = -.15, -3.3, 6.47
        pairs = ((-2.5, -4.8, -8.3), (-1.0, -2.0, -3.8), (.55, 1.65, 2.6), (2.0, 4.55, 8.25))
    else:
        hip_x, knee_x, toe_x = 2.65, 9.15, 12.12
        hip_y, knee_y, toe_y = -.1, -3.8, 7.42
        pairs = ((-3.2, -6.4, -11.75), (-1.2, -2.4, -4.5), (1.0, 3.1, 5.0), (3.0, 7.0, 11.75))
    for sign, side in ((-1, "right"), (1, "left")):
        for i, (hz, kz, tz) in enumerate(pairs):
            _spider_leg(mesh, side, sign, i, (sign * hip_x, hip_y, hz),
                        (sign * (knee_x - abs(i - 1.5) * .26), knee_y + (i % 2) * .24, kz),
                        (sign * (toe_x - abs(i - 1.5) * .11), toe_y, tz), cave)
    return mesh.bones


def _rabbit():
    mesh = Shape()
    mesh.bone("body", offset=(0, 19.65, .8))
    _hull(mesh, "body", C, (0, -.2, .5), (6.4, 5.0, 8.5), 9)
    _hull(mesh, "body", P, (0, 1.05, .1), (4.4, 2.65, 6.8), 5)
    # Overlapping stepped fur tufts break up a smooth toy-like surface.
    for sign in (-1, 1):
        for i in range(5):
            mesh.center("body", C, sign * (2.48 - .1 * abs(i - 2)), -.5 + (i % 2) * .23,
                        -2.8 + i * 1.48, .5, 1.15, .9)
        for i in range(3):
            mesh.center("body", P, sign * 1.35, -2.5, -.9 + i * 1.5, 1.05, .32, 1.3)
    head = mesh.bone("head", "body", (0, -2.0, -4.7))
    _hull(mesh, head, C, (0, -.35, -.1), (5.6, 4.25, 4.45), 9)
    for sign, side in ((-1, "right"), (1, "left")):
        # Cheek fur protrudes around the red eye without creating a helmet.
        for i in range(3):
            mesh.center(head, P if i == 2 else C, sign * (2.48 + .07 * i), .15 + i * .45,
                        -.35 - i * .16, .7, .65, 1.9 - i * .24)
        # Eyes face across the front/side corner of the actual head surface.
        # The former Z=-1.64 anchor buried both socket and iris inside the fur.
        eye = mesh.bone(f"eye_{side}", head, (sign * 2.5, -.55, -2.5), (0, sign * -45, sign * -13))
        mesh.center(eye, D, 0, 0, 0, 1.2, .97, .4)
        mesh.center(eye, E, 0, .08, -.25, .68, .47, .21)
        mesh.center(eye, C, sign * -.07, -.52, -.01, 1.5, .36, .54)
        ear = mesh.bone(f"ear_{side}", head, (sign * 1.23, -1.92, .28), (6, sign * -6, sign * 11))
        # Six distinct fur steps form the long tapered ear; one iron notch only.
        for i, width in enumerate((1.35, 1.6, 1.6, 1.45, 1.12, .63)):
            mesh.center(ear, C, sign * i * .035, -.47 - i * .88, .03, width, .97, .7)
            if i < 5:
                mesh.center(ear, S, sign * i * .035, -.52 - i * .88, -.36,
                            max(.3, width - .62), .86, .13)
        if side == "right":
            mesh.center(ear, T, -.55, -2.65, -.05, .6, 1.0, .94)
            mesh.center(ear, T, -.38, -3.65, -.07, .64, .7, .92)
            for y in (-2.85, -3.5):
                mesh.center(ear, D, -.59, y, -.56, .18, .18, .12)
    # White two-lobed muzzle and a dark, separately hinged toothed jaw.
    mesh.center(head, D, 0, 1.03, -1.75, 2.5, 1.45, .7)
    for sign in (-1, 1):
        _hull(mesh, head, C, (sign * .63, .68, -2.02), (1.45, 1.1, 1.3), 3)
    mesh.center(head, S, 0, .42, -2.79, .62, .42, .25)
    jaw = mesh.bone("jaw", head, (0, 1.03, -.7))
    mesh.center(jaw, C, 0, .78, -1.02, 2.15, .46, 1.65)
    mesh.center(jaw, A, 0, .48, -1.78, .75, .19, .38)
    for sign in (-1, 1):
        for i in range(3):
            mesh.center(head, C, sign * (.37 + i * .39), 1.02 + (i % 2) * .11,
                        -2.22, .22, .56 if i == 2 else .4, .27)
            mesh.center(jaw, C, sign * (.32 + i * .36), .37, -1.76, .2, .42, .25)
    # A ragged neck cloth with two independently posed rear ties.
    scarf = mesh.bone("scarf", "body", (0, -1.1, -2.5))
    mesh.center(scarf, A, 0, .05, -.05, 5.25, .86, 3.15)
    for i, width in enumerate((4.4, 3.5, 2.65, 1.55, .65)):
        mesh.center(scarf, A, 0, .65 + i * .48, -1.59 - i * .04, width, .6, .45)
        if i < 4:
            mesh.center(scarf, M, -.16, .64 + i * .48, -1.86, width * .6, .13, .12)
    for sign, side in ((-1, "right"), (1, "left")):
        tie = mesh.bone(f"scarf_tail_{side}", scarf, (sign * 1.7, -.2, 1.0), (0, sign * -12, sign * -22))
        for i in range(3):
            mesh.center(tie, A, sign * i * .22, -.25 + i * .1, .8 + i * .64,
                        1.25 - i * .25, .48, .95)
        # Four walking limbs, with huge rear hocks and small clawed forepaws.
        front = mesh.bone(f"front_leg_{side}", "body", (sign * 2.55, .5, -2.3), (0, 0, sign * -4))
        _hull(mesh, front, C, (0, 1.16, -.1), (1.9, 3.1, 2.05), 5)
        _band(mesh, front, M, 2.0, 1.87, 1.95, .22)
        _band(mesh, front, M, 2.55, 1.9, 2.0, .22)
        foot = mesh.bone(f"front_paw_{side}", front, (0, 3.0, -.37))
        _hull(mesh, foot, C, (0, .1, -.6), (2.15, 1.3, 2.8), 3)
        for i in range(3):
            claw, length = _rod(mesh, f"steel_claw_{side}_{i}", foot, T, ((i - 1) * .61, 0, -1.5),
                                ((i - 1) * .65, .55, -2.5), .3, tapered=True)
            mesh.center(claw, A, 0, length * .79, 0, .2, length * .34, .22)
        hind = mesh.bone(f"hind_leg_{side}", "body", (sign * 3.32, .15, 3.12), (0, 0, sign * 5))
        _hull(mesh, hind, C, (sign * .25, .75, -.05), (3.35, 3.65, 3.3), 7)
        hock = mesh.bone(f"hind_hock_{side}", hind, (sign * .08, 2.2, .55), (-18, 0, 0))
        _hull(mesh, hock, P, (0, .4, 0), (1.65, 1.9, 1.8), 3)
        _band(mesh, hock, M, .75, 1.72, 1.85, .2)
        paw = mesh.bone(f"hind_paw_{side}", hind, (sign * .12, 3.0, -.35))
        _hull(mesh, paw, C, (0, .28, -.3), (2.25, 1.45, 3.0), 3)
        for i in range(3):
            mesh.center(paw, M, (i - 1) * .54, .48, -1.8, .23, .44, .48)
    tail = mesh.bone("tail", "body", (0, -.75, 5.8), (-20, 0, 0))
    _hull(mesh, tail, C, (0, -.4, .35), (2.4, 2.3, 2.5), 5)
    mesh.center(tail, P, -.6, -.25, .8, .8, .85, 1.1)
    return mesh.bones


def _silverfish():
    mesh = Shape()
    mesh.bone("body", offset=(0, 20.4, -.3))
    # Exactly seven serial, independently articulated body segments.  The head,
    # feelers and terminal three tail filaments are not additional body segments.
    sizes = ((5.1, 4.1, 2.35), (6.5, 5.2, 2.65), (7.0, 5.55, 2.75),
             (6.35, 4.95, 2.45), (5.2, 4.05, 2.1), (3.7, 2.9, 1.7), (2.3, 1.85, 1.35))
    parent = "body"
    prev_z = 0
    z = -3.9
    for index, (w, h, depth) in enumerate(sizes):
        w, h, depth = w * 1.25, h * 1.38, depth * .9
        segment = mesh.bone(f"segment_{index}", parent, (0, 0, z if parent == "body" else z - prev_z))
        _hull(mesh, segment, P, (0, -.25, 0), (w, h, depth), 11)
        # Keep an arched ring and curved flex seam.  Broad high C slabs used
        # to cover this arch and made every tergite a rectangular stair block.
        _hull(mesh, segment, D, (0, -.15, depth * .43), (w * .82, h * .72, .18), 9)
        for tile in range(7):
            x = (tile - 3) * w * .14
            y = -.25 - h * .5 * math.sqrt(max(.1, 1 - (2 * x / w) ** 2))
            for row in range(2):
                # Different mineral strata across the seven rings: blue slate
                # shoulders, pale lifting plates, then ochre-broken tail rings.
                plate = (C if index in (0, 2, 3) else "ORE_BLUE" if index in (1, 4) else S)
                if (tile + row + index) % 4 == 0:
                    plate = "ORE_OCHRE" if index >= 4 else S
                mesh.center(segment, plate,
                            x + (.05 if row else -.05), y - .05,
                            (row - .5) * depth * .39, w * .14, .2, depth * .38)
                if tile in (1, 3, 5) and row == (index + tile) % 2:
                    # Broken, forked inlays sit ON each existing tile top.
                    # Dark cut plus two short coloured arms reads as a vein,
                    # rather than a continuous glowing cage around the animal.
                    vein = "DRAIN_VIOLET" if index in (1, 4, 6) else "VEIN_CYAN"
                    px, pz = x + (.05 if row else -.05), (row - .5) * depth * .39
                    mesh.center(segment, D, px, y - .18, pz, w * .115, .055, depth * .30)
                    mesh.center(segment, vein, px - w * .018, y - .225, pz,
                                w * .026, .035, depth * .27)
                    mesh.center(segment, vein, px + w * .019, y - .226, pz - depth * .055,
                                w * .075, .035, depth * .055)
        # Seven overlapping stone splinters form a small splayed fan.  Roots
        # sit in the actual curved top scales: -.47*h buried the short side
        # splinters under those scales and left only three needle-like tips.
        fan_scale = 1 if index < 4 else (1 - (index - 3) * .15)
        for n in range(7):
            spread = n - 3
            x = spread * .095 * fan_scale
            top = -.25 - h * .5 * math.sqrt(1 - (2 * x / w) ** 2) - .11
            rise = (1.5 - abs(spread) * .18) * fan_scale
            shard, _ = _rod(mesh, f"dorsal_bristle_{index}_{n}", segment, T,
                 (x, top, -depth * .08),
                 (spread * .36 * fan_scale, top - rise,
                  depth * (.4 + abs(spread) * .045)),
                 .25 * fan_scale, .21 * fan_scale, tapered=True)
            # Preserve every fan joint, but show stone, exposed ore and worn
            # quartz at different depths of the same splinter.
            boxes = mesh.bones[shard]["boxes"]
            boxes[0] = (("ORE_BLUE" if index % 2 else P), *boxes[0][1:])
            boxes[1] = (("FAULT_AMBER" if index in (0, 5, 6) else "VEIN_CYAN"), *boxes[1][1:])
            boxes[2] = ("ORE_QUARTZ", *boxes[2][1:])
        if index < 5:
            # Ochre rubble and quartz inclusions collect in limited cracks.
            for n in range(2):
                mesh.center(segment, M, (-1 if (n + index) % 2 else 1) * w * .29,
                            -h * .39 + n * .18, depth * .28, .62 + .13 * n, .33, .67)
            mesh.center(segment, "ORE_QUARTZ" if index in (2, 3) else "ORE_OCHRE",
                        w * .13, -h * .49, -.12, .75, .31, .55)
        # Two lateral bristle bundles per segment, each with three short setae.
        for sign, side in ((-1, "right"), (1, "left")):
            # Paired, rearward broken chevrons evoke drilling through seams
            # and the two summoned insects.  All bars sit beyond the true
            # ring's X extent, so they cannot disappear inside its stone.
            groove = [(sign * (w * .5 + .045), -h * .18, -depth * .28),
                      (sign * (w * .5 + .045), -h * .025, 0),
                      (sign * (w * .5 + .045), -h * .18, depth * .28)]
            _web(mesh, segment, groove, D, .19, f"ore_groove_{side}_{index}")
            inlay = [(a + sign * .075, b, c) for a, b, c in groove]
            _web(mesh, segment, inlay, "DRAIN_VIOLET" if index in (1, 4, 6) else "VEIN_CYAN",
                 .075, f"ore_chevron_{side}_{index}")
            bristles = mesh.bone(f"bristles_{side}_{index}", segment, (sign * w * .43, h * .19, 0))
            for n in range(3):
                reach = (1.4 - index * .075) * (1 - abs(n - 1) * .14)
                _rod(mesh, f"seta_{side}_{index}_{n}", bristles, T if n == 1 else S,
                     (0, -.08 + n * .08, (n - 1) * .3),
                     (sign * reach, .45 + .18 * (n % 2), .42 + (n - 1) * .33),
                     .2 if index < 4 else .15, tapered=True)
            if index in (1, 2, 3, 4):
                # Tiny intermittent purple/cyan seams, not a bright full-body glow.
                mesh.center(segment, E if index % 2 else A, sign * w * .47, h * .08,
                            depth * .35, .15, .38, .18)
        prev_z, parent = z, segment
        z += depth * .86
    head = mesh.bone("head", "body", (0, .15, -5.95))
    _hull(mesh, head, C, (0, -.1, 0), (4.5, 3.35, 3.9), 7)
    _hull(mesh, head, P, (0, .55, -1.05), (2.7, 1.95, 2.3), 5)
    mesh.center(head, C, 0, -.99, -1.1, 2.5, .36, 1.9)
    # A fractured amber forehead seam and pale quarry-cut edges identify the
    # rock crusher at the front; no toxic sac is invented for resource drain.
    mesh.center(head, D, 0, -1.83, -.65, .42, .065, 1.3)
    mesh.center(head, "FAULT_AMBER", -.06, -1.879, -.65, .12, .035, 1.2)
    mesh.center(head, "FAULT_AMBER", .10, -1.88, -.90, .38, .035, .13)
    for sign, side in ((-1, "right"), (1, "left")):
        # Crystal eyes turn over the front/side surface corner.  The former
        # tiny side boxes were swallowed by the opaque head at its widest row.
        eye = mesh.bone(f"ore_eye_{side}", head, (sign * 2.1, -.2, -2.03), (0, sign * -35, 0))
        mesh.center(eye, D, 0, 0, 0, .72, .60, .20)
        mesh.center(eye, E, 0, .015, -.14, .40, .31, .11)
        mesh.center(eye, "ORE_QUARTZ", 0, -.37, -.01, .86, .12, .24)
        jaw = mesh.bone(f"jaw_{side}", head, (sign * 1.03, .62, -1.3))
        fang, _ = _rod(mesh, f"mandible_base_{side}", jaw, P, (0, 0, 0), (sign * .25, .38, -.82), .51, tapered=True)
        mesh.center(fang, "FAULT_AMBER", 0, .37, -.27, .15, .55, .07)
        _rod(mesh, f"mandible_tip_{side}", jaw, "ORE_QUARTZ", (sign * .25, .38, -.8),
             (-sign * .31, .65, -1.45), .32, tapered=True)
        antenna = mesh.bone(f"antenna_{side}", head, (sign * 1.55, .46, -.96))
        _web(mesh, antenna, [(0, 0, 0), (sign * .55, -.15, -1.0),
                             (sign * 1.04, .12, -1.8), (sign * 1.21, .5, -2.25)], T, .15,
             f"feeler_{side}")
    # Three tapering terminal tail filaments, not feet or extra segments.
    for sign, label in ((-1, "right"), (0, "center"), (1, "left")):
        tail = mesh.bone(f"tail_{label}", "segment_6", (sign * .4, .2, .52))
        _web(mesh, tail, [(0, 0, 0), (sign * .48, .12, .7), (sign * .82, .38, 1.35),
                          (sign * 1.03, .55, 1.95)], T, .16 if sign else .21, f"tail_fiber_{label}")
    return _scale_about_feet(mesh.bones, SILVERFISH_VISUAL_SCALE)


def model(style):
    if style == "cave_spider":
        return _spider(True)
    if style == "spider":
        return _spider(False)
    if style == "killer_rabbit":
        return _rabbit()
    if style == "silverfish":
        return _silverfish()
    return None
