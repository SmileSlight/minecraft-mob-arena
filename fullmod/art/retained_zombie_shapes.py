"""Zombie armour from the retained front/side/rear board, in player bind space.

The hand joints and soles remain the native humanoid joints.  Chains, fingers
and metal plates are authored volumes; this module does not change gameplay
size, player scale, animation rules, materials on other costumes or assets.
"""

import math


# The existing zombie TRIM is brown.  The concept uses worn grey iron for its
# chains, forehead band, knee plates and toe caps; the other seven colours are
# retained.  The integrating baker may select this explicit per-style palette.
PALETTES = {"zombie": ("264a54", "614735", "7a7770", "789254", "526744", "171f1b", "25232a", "46405b")}


def model(style):
    if style != "zombie":
        raise ValueError(f"Retained zombie author cannot build {style}")
    # Local import lets costume_shapes remain the single dispatch integrator.
    from costume_shapes import Shape, C, P, T, A, M, E, D, S, SIDES

    mesh = Shape()
    mesh.bone("head")
    mesh.bone("hat", "head")
    mesh.bone("body")
    # Retained rig names from the former crossed harness.  The new chain links
    # have their own boxes, but old animation lookups keep valid descendants.
    mesh.bone("sling_right", "body", (-3.25, .75, -2.67), (39.354, 89.116, 0))
    mesh.bone("sling_left", "body", (3.31, .1, -2.65), (33.03, -89.081, 0))

    # Green block head, with recessed eye/mouth cavities instead of a helmet
    # drawn over a dark universal cube.  The cheek and jaw edges stay stepped.
    mesh.center("head", M, 0, -4.0, .34, 7.8, 8.0, 6.65)
    mesh.center("head", A, 0, -6.35, -3.16, 7.94, 3.65, 1.08)
    mesh.center("head", M, -3.11, -2.04, -3.19, 1.58, 3.7, 1.15)
    mesh.center("head", M, 3.11, -2.04, -3.19, 1.58, 3.7, 1.15)
    mesh.center("head", M, -1.63, -.65, -3.21, 1.52, 1.28, 1.12)
    mesh.center("head", M, 1.63, -.65, -3.21, 1.52, 1.28, 1.12)
    mesh.center("head", A, -.17, -2.7, -3.5, .85, 2.85, 1.22)
    for sign, _ in SIDES:
        mesh.center("head", E, sign * 1.93, -4.05, -3.67, 2.05, 1.08, .4)
        mesh.center("head", M, sign * 2.06, -3.25, -3.46, 2.28, .49, .72)
        mesh.center("head", A, sign * 3.14, -1.82, -3.83, .43, 1.9, .32)
    mesh.center("head", E, 0, -1.08, -3.68, 1.65, 1.58, .45)
    mesh.center("head", M, -.63, -.13, -3.9, .6, .37, .46)

    # Complete iron band and perpendicular forehead strap, with rust islands.
    for z in (-3.82, 3.69):
        mesh.center("head", T, 0, -5.75, z, 8.24, .81, .43)
    for sign, _ in SIDES:
        mesh.center("head", T, sign * 4.0, -5.75, -.05, .4, .81, 7.74)
    mesh.center("head", T, 0, -6.8, -3.94, .98, 3.09, .55)
    for x, y, z, w, h, d in ((-2.8, -5.73, -4.06, .91, .46, .11),
                               (2.69, -5.8, -4.06, .79, .4, .11),
                               (.09, -6.44, -4.25, .47, .85, .13),
                               (-4.23, -5.77, 1.35, .1, .42, .9),
                               (4.23, -5.73, -.95, .1, .35, 1.0)):
        mesh.center("head", P, x, y, z, w, h, d)

    # The board has a teal tunic, not a solid brown chest plate.  It broadens
    # below the shoulders and tucks inside the actual belt.
    mesh.center("body", C, 0, 5.0, 0, 8.05, 10.0, 4.37)
    mesh.center("body", C, 0, 7.75, .04, 8.4, 3.75, 4.55)
    mesh.center("body", D, 0, .16, -.1, 3.25, .72, 3.4)
    mesh.center("body", C, 0, 10.8, .04, 8.02, 1.9, 4.14)
    mesh.center("body", P, 0, 9.83, .03, 8.73, 1.72, 4.88)

    def chain(name, start, end, count, z_depth=.24):
        """Open rectangular links, alternated in depth, along a body-space path."""
        dx, dy, dz = (b - a for a, b in zip(start, end))
        angle = math.degrees(-math.atan2(dx, dy))
        for i in range(count):
            phase = i / max(1, count - 1)
            xyz = tuple(a + phase * (b - a) for a, b in zip(start, end))
            bone = mesh.bone(f"{name}_{i}", "body", xyz, (0, 0, angle))
            # The hole remains visible between all four solid iron sides.
            width, length = (.65, .96) if i % 2 == 0 else (.49, 1.02)
            for sign in (-1, 1):
                mesh.center(bone, T, sign * (width - .18) / 2, 0, 0, .18, length, z_depth)
                mesh.center(bone, T, 0, sign * (length - .18) / 2, 0, width, .18, z_depth)
            # One worn facet makes each link a shaded volume, not a flat line.
            if i % 3 == 0:
                mesh.center(bone, P, (width - .18) / 2, .1, -.04, .19, .29, z_depth + .07)

    # Two exposed X chains on the front; Y chains on the back, as shown by the
    # three-view board.  Foreground offsets avoid z fighting at the crossing.
    chain("chain_front_a", (-3.34, .7, -2.62), (3.27, 8.41, -2.7), 12)
    chain("chain_front_b", (3.34, .7, -2.87), (-3.27, 8.41, -2.94), 12)
    chain("chain_back_right", (-3.36, .76, 2.66), (0, 4.78, 2.84), 7)
    chain("chain_back_left", (3.36, .76, 2.66), (0, 4.78, 2.84), 7)
    chain("chain_back_drop", (0, 5.25, 2.84), (0, 9.02, 2.84), 6)

    # A metal buckle with a real dark centre, and individually raised studs.
    for sign, _ in SIDES:
        mesh.center("body", T, sign * .96, 9.81, -2.59, .37, 1.65, .43)
        mesh.center("body", T, 0, 9.81 + sign * .65, -2.59, 2.22, .35, .43)
    mesh.center("body", T, .04, 9.82, -2.88, .36, 1.28, .24)
    for x in (-3.66, -2.62, 2.62, 3.66):
        for z in (-2.56, 2.58):
            mesh.center("body", T, x, 9.81, z, .52, 1.38, .27)

    for sign, side in SIDES:
        arm = mesh.bone(side + "_arm", offset=(sign * 5, 2, 0))
        leg = mesh.bone(side + "_leg", offset=(sign * 1.9, 12, 0))

        # Square wooden pauldrons sit above teal sleeves.  Separate plank and
        # rim geometry follows all three sides, rather than a thin brown flap.
        mesh.center(arm, C, sign * .25, 2.78, .02, 3.36, 7.14, 3.83)
        mesh.center(arm, P, sign * .43, .15, .03, 5.36, 4.24, 5.28)
        mesh.center(arm, P, sign * .43, -1.54, .03, 5.5, .63, 5.47)
        mesh.center(arm, D, sign * .43, 1.95, .03, 5.45, .43, 5.42)
        for x in (-1.72, -.56, .61, 1.77):
            for z in (-2.69, 2.73):
                mesh.center(arm, P, x + sign * .43, -.04, z, 1.02, 3.73, .27)

        # Thick wood/leather wrist band with the iron retaining clasp.
        mesh.center(arm, P, sign * .18, 5.53, -.04, 3.97, 2.0, 4.27)
        for y in (4.72, 6.34):
            mesh.center(arm, T, sign * .18, y, -.04, 4.1, .3, 4.39)
        mesh.center(arm, T, sign * .18, 5.51, -2.3, 1.16, 1.46, .43)
        mesh.center(arm, P, sign * .18, 5.5, -2.57, .58, .85, .19)

        # Broad green palms, four bent fingers and a separate inner thumb.
        # They follow the existing arm bone, preserving all weapon anchors.
        mesh.center(arm, M, sign * .18, 7.8, -.03, 3.74, 2.9, 3.27)
        mesh.center(arm, A, sign * .18, 7.31, -1.5, 3.36, 1.62, .48)
        for i, x in enumerate((-1.3, -.43, .43, 1.3)):
            hand = mesh.bone(f"{side}_finger_{i}", arm, (x + sign * .18, 8.72, -.87))
            length = (1.61, 1.95, 1.85, 1.4)[i]
            mesh.center(hand, M, 0, length / 2, -.02, .66, length, 1.03)
            mesh.center(hand, M, 0, length + .3, -.34, .63, .75, .98)
            mesh.center(hand, D, 0, length + .54, -.75, .57, .48, .42)
            mesh.center(hand, A, 0, .48, -.56, .5, .67, .19)
        thumb = mesh.bone(side + "_thumb", arm, (-sign * 1.88, 7.86, -.44), (0, 0, sign * -23))
        mesh.center(thumb, M, 0, .58, -.08, .93, 1.55, 1.2)
        mesh.center(thumb, M, 0, 1.45, -.49, .87, .81, 1.15)
        mesh.center(thumb, A, 0, .45, -.72, .62, .74, .22)

        # Purple trousers, raised knee caps and heavy iron-toed boots.  Every
        # sole terminates at local 12 + the native leg joint 12 = world Y24.
        mesh.center(leg, S, sign * .02, 5.4, .06, 3.46, 10.8, 3.9)
        mesh.center(leg, D, -sign * 1.34, 3.2, -1.91, .41, 5.55, .24)
        mesh.center(leg, P, 0, 5.28, .02, 3.72, 1.68, 4.23)
        mesh.center(leg, T, 0, 5.18, -2.26, 3.67, 2.43, .85)
        mesh.center(leg, T, 0, 4.22, -2.15, 2.76, .49, .96)
        mesh.center(leg, T, 0, 6.32, -2.04, 3.2, .4, .81)
        mesh.center(leg, P, 0, 5.16, -2.74, .58, 1.32, .15)
        boot = mesh.bone(side + "_boot", leg, (sign * .24, 0, 0))
        mesh.center(boot, P, 0, 9.4, -.12, 3.79, 2.73, 4.45)
        mesh.center(boot, T, 0, 10.37, -1.34, 3.99, 1.88, 4.83)
        mesh.center(boot, T, 0, 9.58, -2.27, 3.57, .73, 2.52)
        mesh.center(boot, T, 0, 10.31, -3.5, 3.86, 1.55, .61)
        mesh.center(boot, P, 0, 11.11, -.74, 4.07, .68, 5.72)
        mesh.center(boot, D, 0, 11.73, -.79, 4.12, .54, 6.0)
        for x in (-1.36, 0, 1.36):
            mesh.center(boot, P, x, 10.22, -3.84, .32, .71, .14)

    return mesh.bones
