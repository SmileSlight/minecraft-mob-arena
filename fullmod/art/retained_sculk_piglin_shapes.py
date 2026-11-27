"""Source-only retained Warden and undead Piglin studio-board constructions.

Player joints are deliberately unchanged. The added ribs, chains and feelers
are cosmetic child bones; they do not describe gameplay size or collision.
Material order is costume_shapes.MATERIALS. Imported lazily for registry use.
"""

import math


STYLES = frozenset(("warden", "zombified_piglin"))
PALETTES = {
    "warden": ("132632", "19374a", "c3bda2", "16aeb8", "10222b", "4ce5e5", "08151d", "246774"),
    "zombified_piglin": ("4d3030", "76613a", "b59b55", "536744", "b88673", "f23c1e", "28251f", "b4b58b"),
}


def _bind():
    from costume_shapes import Shape
    mesh = Shape()
    mesh.bone("head")
    mesh.bone("hat", "head")
    mesh.bone("body")
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.bone(side + "_arm", offset=(sign * 5, 2, 0))
        mesh.bone(side + "_leg", offset=(sign * 1.9, 12, 0))
    return mesh


def _path(mesh, prefix, parent, material, points, widths, depth=None):
    for index, (start, end) in enumerate(zip(points, points[1:])):
        width = widths[min(index, len(widths) - 1)]
        mesh.rod(prefix + str(index), parent, material, start, end, width, depth or width)


def _warden():
    from costume_shapes import C, P, T, A, M, E, D, S
    mesh = _bind()
    # Deep face cavity, rather than a bright frame around the entire head.
    mesh.center("head", P, 0, -4.0, .15, 8.25, 8.1, 7.8)
    mesh.center("head", M, 0, -3.55, -3.86, 6.5, 6.45, .48)
    mesh.center("head", D, 0, -3.75, -4.13, 5.55, 5.3, .23)
    mesh.center("head", C, 0, -7.9, -.1, 7.5, .6, 7.1)
    mesh.center("head", P, 0, -.25, -3.97, 7.45, .6, .48)
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.center("head", C, sign * 3.65, -4.1, -4.05, .8, 6.7, .7)
        for i, (x, y) in enumerate(((1.95, -4.7), (.55, -5.2), (2.4, -2.9), (.8, -1.8))):
            mesh.center("head", E if i % 2 else A, sign * x, y, -4.28, .2, .25, .12)
        # The board's outer C-curves grow out and up, then curl inward at tips.
        points = [(sign * x, y, z) for x, y, z in (
            (3.65, -5.8, .4), (4.8, -6.5, .4), (6.05, -7.75, .3),
            (6.8, -9.3, .2), (6.7, -10.85, .05), (5.95, -12.15, -.15),
            (5.25, -12.8, -.25))]
        for i, (start, end) in enumerate(zip(points, points[1:])):
            name = "horn_base_" + side if i == 0 else "horn_tip_" + side if i == 5 else f"feeler_{side}_{i}"
            width = (1.65, 1.6, 1.43, 1.26, 1.04, .76)[i]
            mesh.rod(name, "head", S if i < 2 else A if i < 5 else E, start, end, width, width * .94)
            # Front-facing cyan scale facets retain the stepped studio silhouette.
            mid = tuple((a + b) / 2 for a, b in zip(start, end))
            mesh.center("head", A if i < 3 else E, mid[0], mid[1], mid[2] - width * .49,
                        width * .69, width * .65, .18)

    mesh.center("body", C, 0, 5.45, 0, 7.7, 10.9, 4.45)
    mesh.center("body", P, 0, 4.15, -.05, 8.2, 7.9, 4.7)
    mesh.center("body", D, 0, 10.0, 0, 7.55, 1.55, 4.3)
    mesh.center("body", S, 0, 10.0, -2.26, 6.9, .58, .3)
    mesh.center("body", P, 0, 11.2, 0, 7.5, 1.45, 4.45)
    # Both views carry a large ivory anatomical cage, not two short back strips.
    for rear, z in ((False, -2.65), (True, 2.65)):
        prefix = "back_" if rear else ""
        if rear:
            mesh.center("body", T, 0, 4.85, z, .78, 8.95, .75)
        for i in range(4):
            y = .65 + i * 1.82
            for sign, side in ((-1, "right"), (1, "left")):
                x_outer = 3.8 - i * .14
                points = ((sign * x_outer, y, z), (sign * 2.6, y + 1.05, z + (.12 if rear else -.12)),
                          (sign * 1.35, y + 1.42, z + (.22 if rear else -.22)))
                for j, (start, end) in enumerate(zip(points, points[1:])):
                    name = f"{prefix}rib_{side}_{i}" + ("" if j == 0 else "_inner")
                    mesh.rod(name, "body", T, start, end, .7, .65)
        if rear:
            for sign, side in ((-1, "right"), (1, "left")):
                mesh.rod("back_clavicle_" + side, "body", T,
                         (sign * .4, 2.2, 2.98), (sign * 3.6, .55, 2.8), .75, .7)
    # Cyan concentric chest socket; no opaque full-torso emissive plate.
    mesh.bone("insignia", "body", (0, 4.8, -3.08))
    mesh.center("insignia", D, 0, 0, 0, 3.6, 4.05, .58)
    for i in range(12):
        angle = 2 * math.pi * i / 12
        mesh.center("insignia", A if i % 3 else E, math.sin(angle) * 1.35,
                    math.cos(angle) * 1.48, -.42, .65, .68, .35)
    mesh.center("insignia", E, 0, 0, -.48, 1.1, 1.3, .39)

    for sign, side in ((-1, "right"), (1, "left")):
        arm = side + "_arm"
        mesh.center(arm, C, sign * .18, 4.6, 0, 3.5, 10.7, 4.05)
        for i, (y, width, depth) in enumerate(((-.3, 4.45, 5.2), (1.0, 4.4, 5.12), (2.3, 3.95, 4.85))):
            mesh.center(arm, P, sign * .3, y, 0, width, 1.35, depth)
            mesh.center(arm, T, sign * .3, y + .6, 0, width + .14, .46, depth + .12)
            mesh.center(arm, S if i else A, sign * .3, y, -depth / 2 - .09, width * .72, .65, .21)
        mesh.center(arm, P, sign * .25, 5.05, 0, 3.65, 2.3, 4.2)
        mesh.center(arm, S, sign * .35, 8.3, -.1, 4.3, 4.2, 4.5)
        mesh.center(arm, P, sign * .35, 6.5, -.05, 4.0, .75, 4.35)
        mesh.center(arm, A, sign * .35, 8.6, -2.36, 3.05, 2.4, .3)
        mesh.center(arm, E, sign * .35, 8.8, -2.57, 1.1, 1.15, .2)
        for finger in range(3):
            mesh.center(arm, A, sign * (.35 + (finger - 1) * 1.02), 10.65, -.42,
                        .83, .75, 3.65)
        leg = side + "_leg"
        mesh.center(leg, C, sign * .06, 5.25, .1, 3.3, 10.5, 4.0)
        mesh.center(leg, P, sign * .11, 2.0, -.1, 3.5, 4.1, 4.25)
        mesh.center(leg, S, sign * .14, 6.75, -.2, 3.55, 3.9, 4.3)
        mesh.center(leg, A, sign * .14, 7.45, -2.42, 1.9, 1.55, .35)
        mesh.rod("knee_trim_" + side, leg, T, (-1.25, 4.55, -2.35), (1.25, 5.15, -2.35), .55, .45)
        mesh.center(leg, P, sign * .12, 10.45, -.45, 3.75, 3.1, 5.2)
        mesh.center(leg, A, sign * .12, 10.2, -3.1, 2.3, 1.4, .35)
        mesh.center(leg, T, sign * .12, 9.1, -.45, 3.8, .5, 5.25)
        mesh.center(leg, D, sign * .12, 11.7, -.5, 3.85, .6, 5.35)
    return mesh.bones


def _chain(mesh, prefix, points, links):
    """Each link is an open 3D four-bar frame, with alternating planes."""
    from costume_shapes import T, P
    distances = [0.0]
    for a, b in zip(points, points[1:]):
        distances.append(distances[-1] + math.dist(a, b))
    for index in range(links):
        distance = distances[-1] * (index + .5) / links
        segment = next(i for i in range(len(points) - 1) if distances[i + 1] >= distance)
        a, b = points[segment:segment + 2]
        t = (distance - distances[segment]) / (distances[segment + 1] - distances[segment])
        p = tuple(x + (y - x) * t for x, y in zip(a, b))
        dx, dy, _ = (y - x for x, y in zip(a, b))
        roll = math.degrees(math.atan2(-dx, dy))
        bone = mesh.bone(f"{prefix}_link_{index}", "body", p, (0, 35 if index % 2 else -20, roll))
        material = T if index % 3 else P
        # Inner aperture .48 x .66; depth and alternating planes read in side view.
        mesh.center(bone, material, -.36, 0, 0, .23, 1.12, .33)
        mesh.center(bone, material, .36, 0, 0, .23, 1.12, .33)
        mesh.center(bone, material, 0, -.46, 0, .72, .22, .33)
        mesh.center(bone, material, 0, .46, 0, .72, .22, .33)


def _zombified_piglin():
    from costume_shapes import C, P, T, A, M, E, D, S
    mesh = _bind()
    # Exposed skin and green skeletal half replace the old enclosing square helmet.
    mesh.center("head", D, 0, -4.1, .1, 8.1, 8.2, 7.65)
    mesh.center("head", M, -2.05, -4.12, -.02, 4.08, 8.05, 7.9)
    mesh.center("head", A, 2.0, -4.1, .02, 4.0, 8.1, 7.95)
    for i, (x, y, w, h) in enumerate(((.35, -7.1, .65, 1.7), (2.9, -7.2, 1.25, 1.25),
                                      (3.25, -3.45, .8, 1.4), (1.25, -1.35, .7, 1.1))):
        mesh.center("head", S, x, y, -4.12, w, h, .43)
    mesh.center("head", D, -2.08, -4.8, -4.12, 1.65, .95, .3)
    mesh.center("head", D, 1.7, -4.6, -4.18, 2.1, 1.65, .43)
    mesh.center("head", E, 1.55, -4.6, -4.48, .55, .65, .2)
    mesh.center("head", M, -1.65, -2.7, -4.55, 3.25, 1.9, 1.35)
    for x in (-2.42, -1.24):
        mesh.center("head", D, x, -2.75, -5.26, .43, .73, .2)
    # The other half exposes cheek and jaw rather than a symmetric pig snout.
    mesh.center("head", S, 2.1, -2.65, -4.15, 2.7, 1.0, .85)
    mesh.center("head", D, 1.7, -1.75, -4.2, 2.5, .55, .5)
    for i in range(4):
        mesh.center("head", S, .85 + i * .57, -1.58 + (i % 2) * .11, -4.57, .39, .62, .5)
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.rod("tusk_" + side, "head", S,
                 (sign * 1.8, -1.7, -4.7), (sign * 2.05, -3.0, -4.85), .4, .45)
        ear = mesh.bone("ear_" + side, "head", (sign * 4.0, -6.25, -.25), (0, sign * 8, -sign * 18))
        mesh.center(ear, M, sign * .72, .8, 0, 1.85, 2.3, 1.3)
        mesh.center(ear, M, sign * 1.4, 2.0, -.02, 1.2, 1.7, 1.12)
        mesh.center(ear, C, sign * 1.4, 2.0, -.64, .66, 1.15, .14)
    # Asymmetric patches are raised volumes on the back and side of the skull.
    for x, y, z, w, h, d in ((2.7, -6.7, 3.95, 1.6, 2.0, .3), (.75, -3.5, 3.98, 1.0, 4.0, .3),
                             (-.8, -6.65, 3.98, .9, 1.7, .3), (4.1, -2.4, 1.2, .3, 2.5, 1.2)):
        mesh.center("head", A if x < 2 else P, x, y, z, w, h, d)
    # Skin remains on the face/ear. The board's rear scalp is dark necrotic
    # tissue with olive islands, rather than another broad pink face.
    mesh.center("head", C, -2.05, -4.1, 4.03, 4.05, 8.0, .26)
    for x, y, w, h in ((-3.05, -6.6, 1.0, 2.2), (-1.25, -2.7, .8, 3.5), (-.45, -6.9, .65, 1.9)):
        mesh.center("head", A if x < -2 else D, x, y, 4.22, w, h, .18)

    mesh.center("body", C, 0, 5.7, 0, 7.7, 11.4, 4.4)
    mesh.center("body", D, 0, 4.6, -.05, 7.8, 8.8, 4.5)
    for sign in (-1, 1):
        for i in range(4):
            mesh.center("body", C, sign * (1.4 + (i % 2) * .65), 1.7 + i * 1.8,
                        -2.4, 2.2, 1.4, .35)
            mesh.center("body", C, sign * (1.15 + (i % 2) * .6), 1.7 + i * 1.8,
                        2.4, 2.5, 1.5, .35)
        mesh.center("body", P, sign * 3.5, 4.5, 0, .65, 6.8, 4.65)
    # Broad gold belt and open buckle.
    mesh.center("body", P, 0, 10.0, 0, 8.15, 1.65, 4.85)
    for x in (-.8, .8):
        mesh.center("body", T, x, 10.0, -2.78, .33, 1.55, .42)
    for y in (9.34, 10.66):
        mesh.center("body", T, 0, y, -2.78, 1.6, .3, .42)
    mesh.center("body", C, 0, 10.0, -2.65, 1.1, 1.0, .25)
    # Four fully external chain paths across the chest and back.
    for rear, z in ((False, -3.15), (True, 3.15)):
        prefix = "rear" if rear else "front"
        for sign, side in ((-1, "right"), (1, "left")):
            points = ((sign * 3.65, .55, z), (sign * 2.6, 3.3, z * 1.06),
                      (-sign * .65, 7.0, z * 1.09), (-sign * 3.6, 8.7, z))
            _chain(mesh, f"chain_{prefix}_{side}", points, 13)
    # Keep the previous named harness anchors available for author/pose contracts.
    mesh.bone("sling_left", "body")
    mesh.bone("sling_right", "body")
    for sign, side in ((-1, "right"), (1, "left")):
        arm = side + "_arm"
        mesh.center(arm, C, sign * .1, 4.6, 0, 3.4, 10.8, 3.95)
        mesh.center(arm, D, sign * .12, 4.1, -.05, 3.5, 3.5, 4.05)
        mesh.center(arm, P, sign * .4, -.15, 0, 4.45, 3.6, 5.2)
        for y in (-1.55, 1.3):
            mesh.center(arm, T, sign * .4, y, 0, 4.55, .4, 5.25)
        for edge in (-1, 1):
            mesh.center(arm, T, sign * .4 + edge * 1.9, -.1, -2.7, .42, 2.5, .3)
        mesh.center(arm, A, sign * .4, -.1, -2.71, 1.1, 1.3, .35)
        for i in range(3):
            mesh.center(arm, S if i % 2 else P, sign * .15, 2.3 + i * 1.0, -2.1,
                        3.1, .65, .36)
        mesh.center(arm, P, sign * .2, 7.9, 0, 3.85, 3.25, 4.45)
        for y in (6.4, 9.35):
            mesh.center(arm, T, sign * .2, y, 0, 3.95, .4, 4.55)
        mesh.center(arm, A, sign * .2, 7.85, -2.3, 1.9, 1.8, .25)
        mesh.center(arm, C, sign * .12, 10.1, -.05, 3.35, 1.45, 4.1)

        leg = side + "_leg"
        mesh.center(leg, C, sign * .03, 5.2, .1, 3.35, 10.4, 3.9)
        # Individual tattered panels follow the legs, leaving the centre free.
        for panel in range(3):
            y = 1.0 + panel * 1.55
            height = 3.5 - panel * .35
            mesh.center(leg, C, sign * (.35 + (panel % 2) * .25), y + height / 2,
                        2.3 + panel * .13, 3.45 - panel * .25, height, .55)
            mesh.center(leg, C, sign * (.25 + (panel % 2) * .2), y + height / 2,
                        -2.3 - panel * .13, 2.9 - panel * .25, height, .48)
        # Broken coat tails flare outside the thigh instead of becoming flat
        # colour patches on trousers. All tails remain owned by that leg.
        for strip, (x, y, h, z) in enumerate(((1.52, 1.7, 4.7, 2.65),
                                            (1.85, 2.7, 4.1, 1.1),
                                            (1.5, 1.35, 4.15, -2.6))):
            tail = mesh.bone(f"ragged_skirt_{side}_{strip}", leg,
                             (sign * x, y, z), (0, sign * (7 if strip == 1 else 3), -sign * 5))
            mesh.center(tail, C, 0, h / 2, 0, .95, h, .52 if strip != 1 else 2.7)
            mesh.center(tail, D, sign * .21, h - .3, -.02, .5, .6, .56 if strip != 1 else 2.75)
        mesh.center(leg, P, sign * .13, 6.3, -.1, 3.6, 3.3, 4.45)
        for y in (4.8, 7.8):
            mesh.center(leg, T, sign * .13, y, 0, 3.7, .4, 4.6)
        mesh.center(leg, A, sign * .13, 6.3, -2.4, 1.6, 1.55, .3)
        mesh.center(leg, C, sign * .12, 8.8, .05, 3.2, 1.5, 3.95)
        mesh.center(leg, P, sign * .15, 10.5, -.5, 3.8, 3.0, 5.2)
        mesh.center(leg, T, sign * .15, 10.65, -3.15, 2.8, 1.05, .3)
        mesh.center(leg, D, sign * .15, 11.72, -.5, 3.9, .56, 5.35)
    return mesh.bones


def model(style):
    if style == "warden":
        return _warden()
    if style == "zombified_piglin":
        return _zombified_piglin()
    raise ValueError(f"Not a retained sculk/piglin author style: {style}")
