"""v7 wave two: authored non-humanoid anatomy from the original JPEG boards.

Coordinates are model pixels, Y down, ground at 24.  Hover is supplied by the
runtime.  The rider and rooster are one cosmetic rig, never two combat actors.
The small stepped volumes retain the reference silhouettes without UV overflow.
"""

import math

from costume_shapes import Shape, C, P, T, A, M, E, D, S, SIDES


# C/P are native body surfaces; S is the natural transition surface.  Hardware
# uses narrow T/D strips, and E is reserved for the actual eye focal points.
PALETTES = {
    "bee": ("#D5A13D", "#EFD48A", "#916438", "#C0803D", "#183B39", "#66D6B6", "#292227", "#C5E8DC"),
    "guardian": ("#397F81", "#579493", "#8B784B", "#ED7A42", "#E1D8B9", "#EE3E24", "#254E50", "#76A9A4"),
    "phantom": ("#282B43", "#3C405E", "#B6AE9B", "#77728D", "#202A35", "#29E76E", "#161B2A", "#777B8D"),
    "chicken_jockey": ("#D9D3BC", "#F1E8D3", "#AF8746", "#A82B25", "#6D8950", "#F7F2D6", "#3C352C", "#287A83"),
}

# Only the four pale wing membranes use S on the bee.  Veins/rims remain
# opaque P, and the body, collar and pollen retain their opaque materials.
ALPHAS = {"bee": {S: 150}}
EXTRA_MATERIALS = {"bee": {"BEE_IVORY": "f7e4ba", "BEE_CHITIN": "654431", "BEE_NECTAR": "7fd7bc"}}


def _axis(mesh, name, parent, start, end):
    """A local +Y axis pointing from start to end, for tapered anatomical rods."""
    dx, dy, dz = (b - a for a, b in zip(start, end))
    length = math.sqrt(dx * dx + dy * dy + dz * dz)
    rotation = (math.degrees(math.acos(max(-1, min(1, dy / length)))),
                math.degrees(math.atan2(dx, dz)), 0)
    mesh.bone(name, parent, start, tuple(round(v, 3) for v in rotation))
    return length


def _soft_box(mesh, bone, material, x, y, z, w, h, d, bevel=.45):
    """Crossed shallow volumes provide voxel bevels without a full armour shell."""
    mesh.center(bone, material, x, y, z, w - bevel * 2, h, d - bevel * 2)
    mesh.center(bone, material, x, y, z, w, h - bevel * 2, d - bevel * 2)
    mesh.center(bone, material, x, y, z, w - bevel * 2, h - bevel * 2, d)


def _scale_at_ground(bones, scale):
    """Keep a complete small-animal rig proportional around the y=24 anchor."""
    for bone in bones.values():
        bone["offset"] = tuple(round(v * scale + (24 * (1 - scale)
                                if axis == 1 and bone["parent"] is None else 0), 3)
                               for axis, v in enumerate(bone["offset"]))
        bone["boxes"] = [(part[0], *(round(v * scale, 3) for v in part[1:]))
                         for part in bone["boxes"]]
    return bones


def _taper(mesh, name, parent, start, end, width, base, tip, steps=5):
    length = _axis(mesh, name, parent, start, end)
    for i in range(steps):
        fraction = i / steps
        breadth = width * (1 - .94 * i / max(1, steps - 1))
        mesh.center(name, tip if i >= steps - 2 else base,
                    0, length * (i + .5) / steps, 0,
                    breadth, length / steps + .025, breadth)
    return name


def _bee_wing(mesh, name, side, rear=False):
    sign = -1 if side == "right" else 1
    length = 4.6 if rear else 6.2
    root = (sign * 3.35, 13.05, 2.5 if rear else -.4)
    mesh.bone(name, "body", root, (12 if rear else -10, sign * (26 if rear else -20), -sign * 30))
    # Thin leaf-shaped stepped membrane.  Separate roots give exactly four wings.
    for i in range(9):
        u = (i + .5) / 9
        width = (.18 + math.sin(math.pi * u) * (1.45 if rear else 2.05))
        z = (1 if rear else -1) * length * u * .48
        mesh.center(name, S, sign * length * u, 0, z, length / 9 + .025, .16, width)
        if i in (2, 5, 7):
            mesh.center(name, P, sign * length * u, -.105, z, .09, .08, width * .91)
    mesh.rod(name + "_vein", name, P, (0, -.12, 0),
             (sign * length, -.12, (1 if rear else -1) * length * .48), .14, .15)
    for branch in range(1, 4):
        u = branch / 4
        stem = (sign * length * u, -.13, (1 if rear else -1) * length * u * .48)
        for edge in (-1, 1):
            mesh.rod(f"{name}_branch_{branch}_{edge}", name, T, stem,
                     (sign * length * (u + .11), -.13,
                      stem[2] + edge * math.sin(math.pi * u) * (1.25 if rear else 1.72)), .09, .10)
    for edge in (-1, 1):
        previous = (0, -.08, 0)
        for i in range(1, 6):
            u = i / 5
            end = (sign * length * u, -.08,
                   (1 if rear else -1) * length * u * .48 + edge * math.sin(math.pi * u) * (1.20 if rear else 1.68))
            mesh.rod(f"{name}_rim_{edge}_{i}", name, P, previous, end, .13, .13)
            previous = end


def _bee():
    mesh = Shape()
    mesh.bone("body")
    # Flower-nest queen: a faceted little face, mane, narrow thorax and pear
    # abdomen replace the vanilla bee's single long rectangular barrel.
    mesh.bone("head", "body", (0, 16.15, -3.6))
    for y, width, depth, height in ((-1.55, 4.6, 3.55, 1.45),
                                    (0, 5.55, 4.1, 1.90), (1.55, 3.65, 3.25, 1.45)):
        _soft_box(mesh, "head", C, 0, y, .25, width, height, depth, .30)
    for y, width in ((-.92, 3.5), (.12, 4.05), (1.16, 2.75)):
        mesh.center("head", "BEE_CHITIN", 0, y, -2.22, width, 1.15, .72)
    for sign, side in SIDES:
        _soft_box(mesh, "head", C, sign * 2.02, .3, -2.02, 1.18, 2.85, 1.55, .14)
    mesh.center("head", P, 0, -1.18, -2.50, 1.20, 1.40, .36)
    for sign, side in SIDES:
        _taper(mesh, "mandible_" + side, "head", (sign * .82, 1.8, -2.32),
               (sign * 1.35, 2.85, -3.02), .58, "BEE_CHITIN", "BEE_IVORY", 3)
    crest = mesh.bone("royal_crest", "head", (0, -2.55, -.45))
    mesh.center(crest, T, 0, .08, 0, 4.4, .38, 1.55)
    for x, height in ((-1.45, 2.8), (0, 4.1), (1.45, 2.8)):
        _taper(mesh, "crest_prong_" + str(x), crest, (x, 0, 0),
               (x * 1.35, -height, -.42), .82, T, P, 4)
    mesh.center(crest, "BEE_NECTAR", 0, -.53, -.82, .78, 1.10, .32)
    mesh.center(crest, "BEE_NECTAR", 0, -2.62, -.54, .68, 1.34, .33)
    for sign in (-1, 1):
        mesh.center(crest, P, sign * 1.77, -1.73, -.24, .82, 1.15, .50)
        mesh.center(crest, "BEE_NECTAR", sign * 1.77, -1.80, -.54, .48, .70, .25)
    # Furry thorax and open shoulder scales stay biological, not a human cuirass.
    _soft_box(mesh, "body", C, 0, 16.05, -.65, 5.50, 6.0, 3.55, .48)
    _soft_box(mesh, "body", D, 0, 16.25, 1.0, 3.50, 3.85, 3.6, .25)
    for sign, side in SIDES:
        for j in range(4):
            mesh.center("body", "BEE_IVORY", sign * (2.6 + .16 * (j % 2)),
                        13.85 + j * .62, -1.1 + .40 * (j % 2), .90, 1.12, 1.45)
        shoulder = mesh.bone("shoulder_scale_" + side, "body", (sign * 2.45, 14.5, -.8), (0, 0, -sign * 18))
        mesh.center(shoulder, T, 0, 0, 0, 1.35, 1.8, 2.25)
        mesh.center(shoulder, P, sign * .1, -.22, -.12, .92, 1.35, 1.85)
    for y, width in ((14.7, 2.1), (15.65, 2.75), (16.6, 2.1), (17.55, 1.35)):
        mesh.center("body", T, 0, y, -2.45, width, .86, .42)
    mesh.center("body", "BEE_NECTAR", 0, 15.65, -2.72, .93, 1.02, .22)
    mesh.bone("abdomen", "body", (0, 16.35, -.65))
    profiles = ((.85, 1.2, 3.8, 4.0), (2.1, 1.45, 5.7, 5.5),
                (3.55, 1.55, 7.45, 6.35), (5.05, 1.55, 7.0, 5.9),
                (6.45, 1.35, 5.4, 4.7), (7.6, 1.10, 3.4, 3.0))
    for i, (z, depth, width, height) in enumerate(profiles):
        material = C if i % 2 == 0 else D
        _soft_box(mesh, "abdomen", material, 0, .12 * i, z, width, height, depth, .30)
        # Raised amber dorsal plates and inset charcoal seams emphasize the
        # wasp waist / swollen queen abdomen instead of a square striped box.
        mesh.center("abdomen", P if i % 2 == 0 else "BEE_CHITIN", 0,
                    .12 * i - height / 2 - .10, z, width * .60, .28, depth * .78)
        for sign, _ in SIDES:
            mesh.center("abdomen", C, sign * width * .47, .12 * i - .45,
                        z, .38, height * .54, depth * .84)
            if i in (2, 4):
                mesh.center("abdomen", "BEE_NECTAR", sign * width * .50,
                            -.35, z - depth * .16, .19, .48, .62)
    # A narrow bronze neck clasp, with a hanging open hex pendant on each side.
    mesh.center("body", T, 0, 13.3, -.92, 5.8, .26, .56)
    for sign, side in SIDES:
        mesh.center("body", T, sign * 2.95, 15.4, -.96, .25, 3.9, .50)
        pendant = mesh.bone("clasp_" + side, "body", (sign * 3.10, 16.6, -.96))
        for y, z, h, d in ((-1.0, 0, .25, .75), (1.0, 0, .25, .75),
                            (-.53, -.48, .76, .22), (.53, -.48, .76, .22),
                            (-.53, .48, .76, .22), (.53, .48, .76, .22)):
            mesh.center(pendant, A, 0, y, z, .18, h, d)
        mesh.center(pendant, T, 0, 1.65, 0, .22, .9, .42)
        # Dark compound eyes with cyan upper facets, no humanoid face plate.
        for column in range(3):
            height = 2.35 if column == 1 else 1.78
            mesh.center("head", M, sign * (.88 + column * .68), .55, -2.77,
                        .71, height, .31)
            if column < 2:
                mesh.center("head", E, sign * (.88 + column * .68), -.25, -2.96,
                            .65, .69 if column == 0 else .42, .12)
        mesh.center("head", D, sign * 1.55, -1.05, -2.82, .60, .73, .24)
        antenna = mesh.bone("antenna_" + side, "head", (sign * 1.5, -2.35, -.75))
        mesh.rod("antenna_stem_" + side, antenna, D, (0, 0, 0),
                 (sign * .35, -1.65, -.36), .39, .41)
        mesh.rod("antenna_hook_" + side, antenna, D,
                 (sign * .35, -1.65, -.36), (sign * .94, -2.08, -.81), .43, .43)
        mesh.center(antenna, D, sign * .94, -2.08, -.81, .63, .62, .63)
        _bee_wing(mesh, "wing_" + side, side)
        _bee_wing(mesh, "wing_rear_" + side, side, True)
        for i, z in enumerate((-.9, 2.3, 5.3)):
            leg = mesh.bone(f"leg_{side}_{i}", "body", (sign * 2.45, 19.45, z))
            mesh.rod(f"leg_upper_{side}_{i}", leg, D, (0, 0, 0),
                     (sign * .55, 1.45, .48), .69, .71)
            shin = mesh.rod(f"leg_lower_{side}_{i}", leg, D, (sign * .55, 1.45, .48),
                            (sign * 1.0, 3.25, 1.18), .53, .60)
            mesh.center(shin, D, 0, 1.48, 0, .84, .42, .87)
            mesh.center(leg, D, sign * 1.07, 3.67, .99, .72, .56, 1.1)
            mesh.center(leg, T, sign * .52, 1.45, .3, .72, .42, 1.15)
            for hair in (-1, 1):
                mesh.center(leg, D, sign * .9 + hair * .35, 2.54, .89, .2, .56, .26)
            if i == 2:
                pollen = mesh.bone("pollen_" + side, leg, (sign * 1.1, 2.65, .69))
                _soft_box(mesh, pollen, "BEE_NECTAR", 0, 0, 0, 1.25, 1.65, 1.25, .15)
                for petal in range(6):
                    angle = petal * math.tau / 6
                    mesh.center(pollen, P if petal % 2 else C, .70 * math.cos(angle), .14,
                                .70 * math.sin(angle), .66, 1.12, .66)
                for j in range(5):
                    mesh.center(pollen, P, (-.6 + (j % 3) * .6), .45 + (j // 3) * .35,
                                -.51 + (j % 2) * .92, .36, .37, .37)
    mesh.bone("stinger_base", "abdomen", (0, .25, 8.25), (5, 0, 0))
    _soft_box(mesh, "stinger_base", D, 0, 0, .25, 2.7, 2.7, 1.3, .22)
    mesh.center("stinger_base", T, 0, -1.20, .25, 2.25, .34, 1.85)
    for sign, side in SIDES:
        sheath = mesh.bone("needle_sheath_" + side, "stinger_base", (sign * 1.10, 0, .25), (0, sign * 22, 0))
        mesh.center(sheath, "BEE_CHITIN", 0, 0, .45, .70, 1.48, 2.0)
        mesh.center(sheath, T, 0, -.53, .57, .76, .29, 1.95)
    mesh.bone("stinger", "stinger_base", (0, 0, .82))
    for i, (width, length) in enumerate(((1.70, .85), (1.25, .80), (.70, .80), (.24, .90))):
        mesh.center("stinger", D if i % 2 == 0 else T, 0, 0, .42 + i * .78,
                    width, width, length)
    for sign, side in SIDES:
        _taper(mesh, "stinger_barb_" + side, "stinger", (sign * .37, 0, 1.6),
               (sign * .82, -.10, .85), .40, D, T, 3)
    return _scale_at_ground(mesh.bones, .91)


def _guardian():
    mesh = Shape()
    mesh.bone("body")
    _soft_box(mesh, "body", C, 0, 15.55, -.65, 11.1, 11.0, 11.2, .72)
    mesh.bone("head", "body", (0, 15.55, -6.4))
    # Layered native scales on all four exposed sides; no covering metal shell.
    for sign, side in SIDES:
        for row in range(5):
            for col in range(5):
                mesh.center("body", P if (row + col) % 4 == 0 else C,
                            sign * (5.51 + (row % 2) * .045), 11.6 + row * 1.96,
                            -4.57 + col * 2.0 + (row % 2) * .24,
                            .16, 1.4, 1.43)
        for i in range(5):
            mesh.center("body", S, sign * (1.5 + i * .7), 20.5 + (i % 3) * .29, -5.7,
                        .22, .8 + (i % 2) * .45, .24)
    for row in range(4):
        for col in range(5):
            mesh.center("body", P if (row + col) % 4 == 0 else C,
                        -4.05 + col * 2.0, 10.04, -4.35 + row * 2.75,
                        1.62, .15, 2.0)
    # The almond eye is a stepped ivory lens inside a narrow bronze contour.
    for i in range(9):
        x = (i - 4) * .91
        height = (2.0, 3.9, 5.6, 6.8, 7.25, 6.8, 5.6, 3.9, 2.0)[i]
        mesh.center("head", T, x, -.1, -.28, .96, height + .65, .48)
        mesh.center("head", M, x, -.1, -.61, .91, height, .29)
        if i in (2, 3, 5, 6):
            mesh.center("head", P, x, -height / 2 - .77, -.04, .98, 1.25, .56)
    mesh.center("head", E, 0, -.13, -.86, 1.28, 6.95, .17)
    mesh.center("head", D, 0, -.10, -.97, .45, 6.65, .12)
    mesh.center("head", E, 0, -3.70, -.81, .45, .65, .18)
    mesh.center("head", E, 0, 3.45, -.81, .45, .65, .18)
    # Exactly twelve radial anatomical spikes. Each root can telescope for E.
    starts = []
    for z in (-3.8, 2.4):
        for x, y in ((-4.2, -4.0), (4.2, -4.0), (-4.2, 4.0), (4.2, 4.0)):
            starts.append((x, y, z))
    starts.extend(((0, -5.25, -.7), (0, 5.25, -.7), (-5.3, 0, -.7), (5.3, 0, -.7)))
    for index, (x, y, z) in enumerate(starts):
        norm = math.hypot(x, y)
        direction = (x / norm, y / norm)
        length = 4.45 if index < 8 else 3.25
        start = (x, y + 15.55, z)
        end = (x + direction[0] * length, y + 15.55 + direction[1] * length, z + .2)
        spike = f"spike_{index:02d}"
        _taper(mesh, spike, "body", start, end, 2.27, C, A, 6)
        mesh.center(spike, T, 0, .13, 0, 2.42, .25, 2.42)
        for side_sign in (-1, 1):
            mesh.center(spike, S, side_sign * .66, .86, -.65, .15, 1.03, .16)
    mesh.bone("tail_0", "body", (0, 16.9, 4.52), (-10, 0, 0))
    for i, (length, width) in enumerate(((4.5, 4.4), (4.25, 3.22), (3.65, 2.35))):
        name = f"tail_{i}"
        if i:
            mesh.bone(name, f"tail_{i - 1}", (0, 0, (4.5, 4.25)[i - 1]),
                      (-3, 8 if i == 1 else -8, 0))
        _soft_box(mesh, name, C, 0, 0, length / 2, width, width * .86, length, .25)
        mesh.center(name, T, 0, 0, .35, width + .23, width * .86 + .23, .37)
        for j in range(3):
            mesh.center(name, P, 0, -width * .44 - .07, .9 + j * .9,
                        width * .72, .17, .42)
    fin = mesh.bone("tail_fin", "tail_2", (0, 0, 3.55))
    # Both oblique original panels show three orange terminal tips.  One upper
    # median lobe and two equally lowered lateral lobes also retain the broad
    # downward fork visible in the rear panel.  Upper/lower does not map to
    # left/right: coupling those signs made the previous tail diagonally skew.
    lobes = (("upper", 0, -1, 3.4),
             ("lower_right", -1, 1, 2.2), ("lower_left", 1, 1, 2.2))
    for side, lateral, vertical, vertical_span in lobes:
        for i in range(7):
            u = i / 6
            x = lateral * (.2 + u * 3.4)
            y = vertical * (.2 + u * vertical_span)
            z = 1.45 + u * 1.8
            length = 2.4 - u * 1.2 + math.sin(u * math.pi)
            height = .88 if lateral else .65
            mesh.center(fin, C, x, y, z, .65, height, length)
            mesh.center(fin, A, x, y, z + length / 2 - .16, .65, height, .32)
            mesh.rod(f"fin_ray_{side}_{i}", fin, P, (0, 0, .2),
                     (x, y, z + length / 2 - .2), .12, .14)
    return mesh.bones


def _phantom_wing(mesh, side):
    sign = -1 if side == "right" else 1
    wing = mesh.bone("wing_" + side, "body", (sign * 2.0, 16.2, -2.0), (0, -sign * 6, sign * 2))
    tip = mesh.bone("wingtip_" + side, wing, (sign * 7.3, .2, 1.2))
    # A stepped X/Z membrane with large concave trailing notches, never a cloak.
    for i in range(23):
        x = (i + .5) * .62
        leading = -.9 + x * .23
        trailing = 6.3 - x * .055
        # Repeated torn scallops have several-pixel depth visible from above.
        trailing -= (0, .3, .8, 1.6, .8, .2)[i % 6]
        trailing -= max(0, x - 10.8) * .56
        parent = wing if x < 7.3 else tip
        local_x = sign * (x if parent == wing else x - 7.3)
        local_z = (leading + trailing) / 2 - (0 if parent == wing else 1.2)
        mesh.center(parent, C if i % 6 else P, local_x, .11 + .035 * x, local_z,
                    .65, .20, trailing - leading)
        if i % 3 == 0:
            mesh.center(parent, P, local_x, -.04 + .035 * x, local_z - .4,
                        .18, .10, max(.35, trailing - leading - 1.7))
    mesh.rod("wing_leading_" + side, wing, T, (0, -.12, -.9),
             (sign * 7.3, .08, .78), .34, .35)
    mesh.rod("wingtip_leading_" + side, tip, T, (0, -.12, -.42),
             (sign * 7.5, .20, 1.45), .26, .28)
    mesh.rod("wing_spar_inner_" + side, wing, T, (sign * .55, .0, -.65),
             (sign * 4.3, .27, 5.7), .25, .27)
    mesh.rod("wing_spar_middle_" + side, wing, T, (sign * 7.15, .10, .70),
             (sign * 7.0, .4, 5.8), .24, .25)
    mesh.rod("wing_spar_outer_" + side, tip, T, (0, -.08, -.35),
             (sign * 6.8, .28, 3.3), .21, .23)
    mesh.center(wing, T, sign * 7.3, .0, .72, .85, .73, .79)
    for i in range(7):
        mesh.center(tip, P, sign * (5.1 + (i % 3) * .64), .4 + (i % 2) * .12,
                    2.4 + i * .42, .30, .20, .35)


def _phantom():
    mesh = Shape()
    mesh.bone("body")
    _soft_box(mesh, "body", C, 0, 16.55, -1.2, 4.9, 2.9, 10.0, .35)
    mesh.bone("head", "body", (0, 16.5, -6.65), (-5, 0, 0))
    _soft_box(mesh, "head", C, 0, 0, -.15, 3.7, 2.55, 4.5, .32)
    _soft_box(mesh, "head", M, 0, .55, -1.89, 2.7, 1.3, 1.4, .2)
    for sign, side in SIDES:
        mesh.center("head", D, sign * 1.72, -.05, -.45, .26, 1.0, 2.0)
        mesh.center("head", E, sign * 1.89, -.10, -.72, .16, .45, 1.43)
        mesh.center("head", E, sign * 1.18, -.08, -2.34, .44, .35, .17)
        for tooth in range(3):
            mesh.center("head", T, sign * (1.11 - tooth * .20), 1.03, -1.40 - tooth * .40,
                        .18, .27, .23)
        _phantom_wing(mesh, side)
        # Curved ventral cage: three bends per rib, attached to the ray torso.
        for i in range(5):
            z = -4.2 + i * 1.4
            x = 1.7 + math.sin((i + 1) * math.pi / 6) * .3
            for j, (start, end) in enumerate((((sign * x, 16.7, z), (sign * 2.26, 18.4, z + .25)),
                                              ((sign * 2.26, 18.4, z + .25), (sign * 1.40, 19.45, z + .50)),
                                              ((sign * 1.40, 19.45, z + .50), (sign * .28, 19.8, z + .54)))):
                mesh.rod(f"rib_{side}_{i}_{j}", "body", T, start, end, .26, .28)
    for i in range(10):
        z = -5.5 + i * 1.0
        mesh.center("body", T, 0, 14.94, z, .56, .31, .72)
        if 2 <= i <= 7:
            _taper(mesh, f"dorsal_{i}", "body", (0, 14.94, z),
                   (0, 13.8 + abs(i - 4.5) * .17, z + .35), .59, C, T, 3)
    mesh.bone("tail_0", "body", (0, 16.25, 3.75), (0, 0, 0))
    for i, (length, width) in enumerate(((3.25, 2.3), (3.0, 1.7), (2.6, 1.1), (2.15, .65))):
        name = f"tail_{i}"
        if i:
            mesh.bone(name, f"tail_{i - 1}", (0, 0, (3.25, 3.0, 2.6)[i - 1]),
                      (0, 4 if i % 2 else -4, 0))
        _soft_box(mesh, name, C, 0, 0, length / 2, width, .82, length, .13)
        mesh.center(name, T, 0, -.48, length / 2, .26, .20, length)
        for j in range(3):
            mesh.center(name, T, 0, -.50, .25 + j * length / 3, .47, .26, .24)
        if i >= 2:
            for sign, side in SIDES:
                mesh.rod(f"tail_feather_{side}_{i}", name, P, (sign * width * .30, .0, .50),
                         (sign * (1.5 if i == 2 else 1.0), .10, length + .65), .41, .22)
    return mesh.bones


def _chicken_wing(mesh, side):
    sign = -1 if side == "right" else 1
    wing = mesh.bone("wing_" + side, "body", (sign * 4.9, 13.0, -.25), (-12, -sign * 12, sign * 17))
    _soft_box(mesh, wing, C, sign * .25, 1.95, 1.25, 2.4, 4.7, 5.2, .32)
    for row in range(3):
        for i in range(6):
            mesh.center(wing, P if (i + row) % 3 else C, sign * (.95 + row * .14),
                        .3 + row * 1.06 + i * .23, -.95 + i * 1.05,
                        .56, 1.5 + row * .31, 1.52)
    for i in range(7):
        feather = mesh.bone(f"wing_feather_{side}_{i}", wing,
                            (sign * .8, 2.9 + i * .13, .40 + i * .56),
                            (-17 - i * 2.0, sign * 6, -sign * (8 + i * 2.0)))
        mesh.center(feather, P, 0, 1.08, .77, .74, 2.9 - abs(3 - i) * .14, 1.8)
        mesh.center(feather, C, 0, 2.25, 1.0, .57, .93, 1.4)
    mesh.center(wing, T, sign * 1.22, .7, .2, .20, .67, 1.06)


def _chicken_rider(mesh):
    # Everything belonging to the small zombie hangs below this single root.
    rider = mesh.bone("rider", "body", (0, 10.85, 1.1))
    _soft_box(mesh, rider, S, 0, -2.12, 0, 3.55, 4.6, 2.40, .20)
    for i in range(5):
        mesh.center(rider, S, -.1 + (i - 2) * .64, .19 + (i % 2) * .28, -.72,
                    .72, .75, 1.14)
    mesh.center(rider, D, 0, .42, 0, 3.2, .9, 2.18)
    neck = mesh.bone("rider_head", rider, (0, -5.15, -.18), (0, 0, -6))
    _soft_box(mesh, neck, M, 0, -.55, 0, 4.0, 3.75, 3.45, .24)
    for sign, side in SIDES:
        mesh.center(neck, D, sign * .95, -.73, -1.82, .79, .48, .19)
        mesh.center(neck, D, sign * .34, .25, -1.82, .38, .27, .17)
        mesh.center(neck, M, sign * 1.94, .20, .10, .31, 1.10, 1.05)
    mesh.center(neck, D, 0, .72, -1.78, 1.05, .23, .18)
    # Crooked open helmet, not a full metal zombie head.
    _soft_box(mesh, neck, D, 0, -2.37, .05, 4.35, 1.3, 3.82, .28)
    _soft_box(mesh, neck, D, 0, -3.04, .09, 3.42, .57, 2.91, .15)
    mesh.center(neck, T, 0, -1.94, -1.9, 4.46, .28, .22)
    mesh.center(neck, T, 0, -2.95, .0, .37, .22, 3.65)
    for sign, side in SIDES:
        mesh.center(neck, T, sign * 2.08, -2.24, .14, .20, 1.10, .38)
        leg = mesh.bone("rider_leg_" + side, rider, (sign * 1.15, .28, .0), (8, 0, -sign * 23))
        mesh.center(leg, D, 0, .58, 0, 1.39, 1.35, 1.67)
        mesh.center(leg, M, 0, 1.65, -.32, 1.18, 1.82, 1.26)
        mesh.center(leg, M, 0, 2.49, -.65, 1.20, .56, 1.70)
        for i in range(2):
            mesh.center(leg, P, -.3 + i * .6, 1.88, -1.01, .13, .43, .13)
        arm = mesh.bone("rider_arm_" + side, rider, (sign * 1.76, -3.3, -.1))
        if side == "left":
            end1, end2 = (sign * 1.0, -.90, -.55), (sign * 1.10, -2.05, -.85)
        else:
            end1, end2 = (sign * .71, .78, -1.13), (sign * .4, 1.18, -2.16)
        mesh.rod("rider_sleeve_" + side, arm, S, (0, 0, 0), end1, 1.25, 1.25)
        mesh.rod("rider_forearm_" + side, arm, M, end1, end2, 1.00, 1.02)
        mesh.center(arm, M, *end2, 1.12, 1.03, 1.10)
        if side == "left":
            blade = mesh.bone("rider_blade", arm, end2, (0, 0, 7))
            mesh.center(blade, D, 0, -.63, 0, .34, 1.4, .41)
            mesh.center(blade, T, 0, -1.1, 0, 1.5, .22, .5)
            for i in range(5):
                mesh.center(blade, D, .10 + i * .055, -1.48 - i * .47, .0,
                            .74 - i * .115, .56, .24)
                mesh.center(blade, T, -.20 + i * .09, -1.50 - i * .47, -.16,
                            .14, .50, .13)
    return rider


def _chicken_jockey():
    mesh = Shape()
    mesh.bone("body")
    # Five changing cross sections form a pear-shaped feather body rather than
    # placing a rooster neck on a rectangular human torso.
    for y, h, w, d in ((11.8, 1.6, 6.4, 7.6), (13.4, 2.0, 8.2, 9.3),
                        (15.45, 2.2, 8.8, 10.0), (17.5, 2.1, 8.1, 9.3),
                        (19.15, 1.8, 6.8, 8.1)):
        _soft_box(mesh, "body", C, 0, y, .85, w, h, d, .34)
    for y, w, d in ((12.5, 5.5, 4.8), (14.4, 6.2, 5.6), (16.35, 5.8, 4.8)):
        _soft_box(mesh, "body", P, 0, y, -2.4, w, 2.25, d, .32)
    mesh.bone("neck", "body", (0, 13.5, -3.75), (-11, 0, 0))
    _soft_box(mesh, "neck", P, 0, -2.55, -.18, 4.2, 7.3, 4.5, .64)
    mesh.bone("head", "neck", (0, -5.3, -.63))
    _soft_box(mesh, "head", P, 0, .0, -.3, 4.7, 4.13, 4.3, .36)
    for row in range(5):
        for col in range(5):
            x = (col - 2) * 1.04 + (row % 2) * .19
            mesh.center("body", P if (row + col) % 3 else C,
                        x, 12.45 + row * 1.41, -5.24 + abs(x) * .045 + max(0, row - 2) * .44,
                        .96, 1.62, .29)
            mesh.center("body", C if row % 2 else P,
                        x, 13.1 + row * 1.31, 5.61 - abs(x) * .10,
                        .94, 1.57, .30)
    for row in range(4):
        for col in range(3):
            x = (col - 1) * 1.0 + (row % 2) * .12
            mesh.center("neck", P if (row + col) % 3 else C,
                        x, -4.95 + row * 1.45, -2.45,
                        .93, 1.72, .25)
    # Directional chest and neck feathers, including the rear/side silhouettes.
    for sign, side in SIDES:
        for row in range(4):
            for col in range(4):
                mesh.center("body", P if (row + col) % 3 else C,
                            sign * (3.69 - row * .13), 12.7 + row * 1.63,
                            -2.67 + col * 2.0 + (row % 2) * .25,
                            .59, 2.0, 1.25)
        for row in range(4):
            for col in range(3):
                mesh.center("neck", P, sign * (1.69 + row * .11), -5.3 + row * 1.57,
                            -1.3 + col * 1.18, .55, 1.76, .89)
        _chicken_wing(mesh, side)
        # Red face patch, focused black/white eye, and downward red wattles.
        mesh.center("head", A, sign * 2.29, -.18, -.79, .22, 1.63, 2.13)
        mesh.center("head", D, sign * 2.43, -.27, -1.0, .13, .78, 1.04)
        mesh.center("head", E, sign * 2.51, -.40, -1.19, .10, .31, .39)
        wattle = mesh.bone("wattle_" + side, "head", (sign * .72, 1.56, -1.77))
        _soft_box(mesh, wattle, A, 0, .88, 0, .91, 2.5, .91, .19)
        leg = mesh.bone("leg_" + side, "body", (sign * 2.35, 19.6, .2), (0, 0, -sign * 3))
        _soft_box(mesh, leg, C, 0, .0, .1, 2.6, 2.5, 2.6, .3)
        mesh.center(leg, T, 0, 1.98, -.05, 1.07, 3.07, 1.20)
        for j in range(4):
            mesh.center(leg, P, 0, 1.06 + j * .6, -.68, .92, .10, .12)
        mesh.center(leg, D, 0, 2.82, -.05, 1.47, .38, 1.50)
        mesh.center(leg, T, 0, 3.76, -.65, 1.35, .72, 2.0)
        for toe in range(3):
            x = (toe - 1) * .78
            mesh.rod(f"toe_{side}_{toe}", leg, T, (x * .40, 3.72, -.60),
                     (x, 3.96, -2.28 + abs(toe - 1) * .35), .46, .51)
            mesh.center(leg, D, x, 3.95, -2.33 + abs(toe - 1) * .35, .40, .28, .59)
        mesh.rod("rear_toe_" + side, leg, T, (0, 3.74, .0), (sign * .20, 3.94, 1.3), .40, .43)
        _taper(mesh, "spur_" + side, leg, (sign * .64, 2.72, .2),
               (sign * 1.53, 2.43, .78), .52, D, D, 3)
    # A multi-lobed scarlet comb, visibly separate from the rider helmet.
    for i in range(5):
        mesh.center("head", A, 0, -2.39 - (1.0 - abs(i - 2) / 3) * .63,
                    -1.55 + i * .72, .70, 1.2 + (i % 2) * .59, .88)
    # Hooked golden beak with a dark seam and separate lower jaw for Q pecks.
    mesh.center("head", T, 0, .22, -2.85, 2.35, 1.21, 1.45)
    mesh.center("head", T, 0, .59, -3.49, 1.63, 1.16, .92)
    mesh.center("head", T, 0, 1.10, -3.63, 1.14, .68, .55)
    jaw = mesh.bone("jaw", "head", (0, .88, -2.53))
    mesh.center(jaw, D, 0, .12, -.38, 1.85, .19, 1.59)
    mesh.center(jaw, T, 0, .45, -.42, 1.70, .45, 1.47)
    # Brown leather saddle and reins stay small, leaving the feather body exposed.
    mesh.center("body", D, 0, 10.96, 1.17, 5.0, .46, 4.33)
    for sign, side in SIDES:
        mesh.center("body", D, sign * 2.4, 12.3, 1.20, .42, 2.9, 4.17)
        mesh.center("body", T, sign * 2.66, 12.47, 2.16, .20, .57, .70)
        mesh.rod("rein_" + side, "body", D, (sign * 2.05, 10.6, -4.8),
                 (sign * 1.6, 10.4, .6), .18, .23)
        # The neck/chest feather envelope reaches z=-6.33 in this band.  Keep
        # the loose red kerchief in front of that surface instead of burying
        # its border and torn panels behind the white plumage.
        mesh.rod("scarf_edge_" + side, "body", A, (sign * 2.15, 11.8, -6.30),
                 (0, 15.6, -6.50), .55, .28)
        for i in range(4):
            mesh.center("body", A, sign * (.45 + i * .48), 14.6 - i * .37, -6.25,
                        .65, 1.73 - i * .13, .30)
    # Overlapping sickle feathers rise from the saddle, arc back, then droop.
    # The original ten named pivots remain the rig contract; dense stepped
    # vanes replace the sparse upward bars without moving the rider or feet.
    fan = mesh.bone("tail_fan", "body", (0, 13.15, 4.6))
    for sign, side in SIDES:
        for i in range(5):
            feather = mesh.bone(f"tail_feather_{side}_{i}", fan,
                                (sign * (.25 + i * .50), .15 + i * .18, 0))
            length, drop, lift = 8.0 - i * .58, 5.0 - i * .28, 3.1 + i * .12
            for j in range(10):
                if j == 0 and i in (2, 3):
                    continue  # These root sections sit wholly inside the rump.
                u0, u1 = j / 10, (j + 1) / 10
                u = (u0 + u1) / 2
                y0 = -lift * math.sin(math.pi * u0) + drop * u0 * u0
                y1 = -lift * math.sin(math.pi * u1) + drop * u1 * u1
                width = (1.40 - i * .055) * (1 - .73 * u ** 3)
                x = sign * (.18 + i * .25) * u
                # Two overlapping vane strips make a solid curved feather,
                # with fine irregular edges rather than isolated crossbars.
                for vane in (-1, 1):
                    mesh.center(feather, P if (j + i + vane) % 4 else C,
                                x + vane * width * .25, (y0 + y1) / 2 + vane * .025 + .05,
                                length * u - .08,
                                width * .55, abs(y1 - y0) + .28, length / 10 + .24)
            # Short coverts overlap the roots and close the back-view gaps.
            for j in range(5):
                if j == 0 and i > 0:
                    continue  # Covered by the body and neighbouring root feathers.
                u = (j + .5) / 5
                mesh.center(feather, C if j % 3 == 0 else P,
                            sign * .20 * u, -.26 - 1.55 * math.sin(math.pi * u) + 1.9 * u * u,
                            2.9 * u, 1.42 - .55 * u, .62, .91)
    _chicken_rider(mesh)
    return mesh.bones


def model(style):
    """Return the complete monster rig, or None for styles owned by other waves."""
    builder = {"bee": _bee, "guardian": _guardian, "phantom": _phantom,
               "chicken_jockey": _chicken_jockey}.get(style)
    return None if builder is None else builder()
