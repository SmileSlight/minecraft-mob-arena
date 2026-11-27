"""Reference-led candidates for three retained humanoids.

These are bind-space meshes only. They do not change native player joints,
combat radii, world scale, server rules, or animation timing.
"""

import math


PALETTES = {
    "enderman": ("17151f", "282331", "592978", "8f36b5", "231b2c", "f35aff", "0d0c13", "3a244c"),
    "iron_golem": ("494137", "b5b6aa", "d4d3c5", "b62921", "8f9184", "ed3425", "2d2c25", "627238"),
    "mutant_zombie": ("244a4f", "657a3f", "c6b78d", "56405d", "6e6548", "fff0a2", "26312a", "555752"),
}

EXTRA_MATERIALS = {
    "enderman": {"VOID_RUNE": "b04bda"},
    "iron_golem": {"GOLEM_LEAF_LIGHT": "879148"},
    "mutant_zombie": {"MUTANT_SCAR": "87795c", "MUTANT_FLESH_LIGHT": "7b8c4d"},
}


def model(style):
    if style == "enderman":
        return _enderman()
    if style == "iron_golem":
        return _iron_golem()
    if style == "mutant_zombie":
        return _mutant()
    raise ValueError(f"Unknown giant/void retained style: {style}")


def _rig():
    from costume_shapes import Shape
    mesh = Shape()
    mesh.bone("head")
    mesh.bone("hat", "head")
    mesh.bone("body")
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.bone(side + "_arm", offset=(sign * 5, 2, 0))
        mesh.bone(side + "_leg", offset=(sign * 1.9, 12, 0))
    return mesh


def _enderman():
    from costume_shapes import C, P, T, A, M, E, D, S
    mesh = _rig()
    # Narrow angular void mask with separate eye wells and a proud center bar.
    mesh.center("head", D, 0, -3.82, .10, 6.42, 6.94, 6.1)
    mesh.center("head", P, 0, -6.65, .10, 5.7, 1.05, 5.8)
    for sign in (-1, 1):
        mesh.center("head", C, sign * 2.20, -3.48, -2.99, 1.62, 5.45, .75)
        mesh.center("head", P, sign * 2.49, -6.12, -2.78, 1.14, 1.33, 1.2)
        mesh.center("head", D, sign * 1.39, -3.79, -3.31, 1.1, 1.76, .42)
        mesh.center("head", A, sign * 1.46, -4.08, -3.59, .79, .95, .34)
        mesh.center("head", E, sign * 1.46, -4.29, -3.81, .42, .51, .17)
        mesh.center("head", T, sign * 1.31, -2.49, -3.44, .36, 2.21, .31)
        mesh.center("head", A, sign * 1.31, -2.97, -3.64, .20, 1.38, .13)
    mesh.center("head", P, 0, -2.83, -3.31, 1.05, 4.62, .93)
    mesh.center("head", C, 0, -.54, -2.62, 5.99, .62, 1.48)
    # Three rearward flared fins on each temple. The first fin reuses both
    # original horn names; the other rows add their own articulated volumes.
    for sign, side in ((-1, "right"), (1, "left")):
        for row in range(3):
            y = -4.91 + row * .96
            start = (sign * 2.96, y, .50)
            middle = (sign * (4.56 - .29 * row), y - .40, 1.87 + .16 * row)
            end = (sign * (5.57 - .37 * row), y - 1.24 + .28 * row, 2.83 + .17 * row)
            base_name = "horn_base_" + side if row == 0 else f"void_fin_base_{side}_{row}"
            tip_name = "horn_tip_" + side if row == 0 else f"void_fin_tip_{side}_{row}"
            mesh.rod(base_name, "head", S, start, middle, .82 - .10 * row, .89)
            mesh.rod(tip_name, "head", T, middle, end, .68 - .08 * row, .73)
            mesh.center(base_name, A, 0, .74, -.42, .49, .68, .15)

    mesh.center("body", D, 0, 5.6, .09, 5.95, 11.35, 3.50)
    mesh.center("body", P, 0, 2.05, -.04, 6.22, 3.25, 3.75)
    mesh.center("body", C, 0, 8.42, -.08, 5.83, 2.50, 3.62)
    mesh.center("body", S, 0, 10.30, -.03, 5.95, .79, 3.87)
    # Tall folded collar and purple-edged lapels leave the dark torso visible.
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.rod("void_collar_" + side, "body", P,
                 (sign * 1.14, -.15, 1.0), (sign * 2.40, .18, -2.01), .83, .94)
        mesh.rod("void_lapel_" + side, "body", P,
                 (sign * 2.45, .35, -2.18), (sign * .97, 7.55, -2.18), 1.28, .67)
        mesh.rod("void_lapel_trim_" + side, "body", T,
                 (sign * 2.57, .46, -2.59), (sign * 1.12, 7.50, -2.59), .25, .21)
        arm, leg = side + "_arm", side + "_leg"
        mesh.center(arm, C, -sign * .13, 3.94, .06, 2.34, 10.85, 2.50)
        for y, width in ((-.61, 3.14), (.40, 3.39), (1.10, 3.54)):
            mesh.center(arm, P, sign * .08, y, .03, width, 1.02, 3.41)
        mesh.center(arm, T, 0, 3.18, -.03, 2.40, .44, 2.61)
        mesh.center(arm, P, 0, 6.90, -.14, 2.78, 5.04, 2.91)
        for row in range(3):
            rune = mesh.bone(f"void_rune_{side}_{row}", arm, (0, 5.1 + row * 1.56, -1.72), (0, 0, 4))
            for x in (-.36, .36):
                mesh.center(rune, "VOID_RUNE", x, 0, 0, .15, .80, .15)
            for y in (-.36, .36):
                mesh.center(rune, "VOID_RUNE", 0, y, 0, .80, .15, .15)
            mesh.center(rune, T, .04, .03, -.03, .18, .31 if row != 1 else .15, .15)
        mesh.center(arm, D, 0, 9.89, -.03, 2.15, 1.35, 2.42)
        for i in range(4):
            x = -1.0 + i * .66
            length = (3.0, 4.1, 4.65, 3.55)[i]
            finger = mesh.rod(f"void_finger_{side}_{i}", arm, T,
                              (x, 10.28, -.23), (x + sign * .15, 10.28 + length, -.74), .42, .50)
            mesh.center(finger, A, 0, length * .45, -.27, .20, length * .59, .16)
        mesh.rod("void_thumb_" + side, arm, P,
                 (-sign * 1.07, 9.68, -.49), (-sign * 1.46, 11.72, -1.13), .49, .58)
        mesh.center(leg, C, 0, 4.93, .05, 2.59, 10.18, 3.25)
        mesh.center(leg, P, 0, 5.30, -.34, 2.77, 2.29, 3.38)
        for row in range(3):
            mesh.center(leg, T, 0, 4.7 + row * 1.65, -2.03, .64, .63, .24)
        mesh.center(leg, P, 0, 9.93, -.42, 2.94, 2.94, 3.75)
        mesh.center(leg, C, 0, 11.03, -.84, 3.12, 1.89, 4.8)
        mesh.center(leg, T, 0, 11.71, -.84, 3.19, .57, 4.88)
        gem = mesh.bone("void_boot_gem_" + side, leg, (0, 10.55, -2.84), (0, 0, 45))
        mesh.center(gem, "VOID_RUNE", 0, 0, 0, .82, .82, .21)
        mesh.center(gem, D, 0, 0, -.13, .42, .42, .13)
    _void_coat(mesh)
    # Preserve the old body-parent insignia semantic joint as a broken seam
    # detail instead of the previous conspicuous central diamond badge.
    crest = mesh.bone("insignia", "body", (0, 4.26, -2.32))
    for i in range(4):
        mesh.center(crest, A if i % 2 else T, (-1) ** i * .31, i * .64 - 1.0, 0, .48, .59, .18)
    return mesh.bones


def _void_coat(mesh):
    from costume_shapes import C, P, T, A
    # Rear coat remains continuous down to the upper legs; only the lower
    # hem splits.  Two detached side tails alone would expose the whole back.
    mesh.center("body", C, 0, 8.21, 2.42, 6.48, 15.85, .81)
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.rod("void_rear_center_tail_" + side, "body", C,
                 (sign * 1.39, 15.1, 2.77), (sign * 2.23, 19.25, 3.26), 2.20, .65)
    # A single irregular purple seam crosses the main rear panel.
    back_points = ((-1.18, .4), (-.53, 2.30), (1.07, 4.13),
                   (-.74, 6.20), (.78, 8.06), (-.48, 10.09),
                   (.85, 12.00), (-.36, 14.02), (.24, 16.12))
    for i, (start, end) in enumerate(zip(back_points, back_points[1:])):
        mesh.rod(f"void_back_fissure_{i}", "body", A if i % 3 == 1 else T,
                 (start[0], start[1], 2.92), (end[0], end[1], 2.92), .31, .24)
    for sign, side in ((-1, "right"), (1, "left")):
        root = mesh.bone("ornament_" + side, "body")
        # Separate front and back tails keep the reference's long open coat,
        # flared hem and negative space around the legs.
        for face, zsign in (("front", -1), ("back", 1)):
            profiles = ((1.0, 2.59, 2.37), (7.7, 2.80, 2.45),
                        (13.1, 3.62, 2.77), (20.0, 4.78, 3.24))
            for row, ((ya, xa, za), (yb, xb, zb)) in enumerate(zip(profiles, profiles[1:])):
                for strip in range(2):
                    shift = (strip - .5) * 1.18
                    end_y = yb + (.76 if row == 2 and strip else -.35)
                    mesh.rod(f"void_coat_{face}_{side}_{row}_{strip}", root, C,
                             (sign * (xa + shift), ya, zsign * za),
                             (sign * (xb + shift), end_y, zsign * zb), 1.38, .66)
                mesh.rod(f"void_coat_edge_{face}_{side}_{row}", root, P,
                         (sign * (xa + .72), ya, zsign * (za + .36)),
                         (sign * (xb + .72), yb + .74, zsign * (zb + .36)), .41, .38)
                # Step the purple fissure across the cloth rather than drawing
                # one straight decorative stripe from neck to ankle.
                for k in range(3):
                    t1, t2 = k / 3, (k + 1) / 3
                    x1 = xa + (xb - xa) * t1 + (.15 if (row + k) % 2 else -.18)
                    x2 = xa + (xb - xa) * t2 + (-.18 if (row + k) % 2 else .15)
                    mesh.rod(f"void_seam_{face}_{side}_{row}_{k}", root, A if k == 1 else T,
                             (sign * x1, ya + (yb - ya) * t1, zsign * (za + (zb - za) * t1 + .39)),
                             (sign * x2, ya + (yb - ya) * t2, zsign * (za + (zb - za) * t2 + .39)), .22, .21)


def _iron_golem():
    from costume_shapes import C, P, T, A, M, E, D, S
    mesh = _rig()
    mesh.center("head", M, 0, -3.82, .04, 7.05, 7.52, 6.52)
    mesh.center("head", P, 0, -6.55, -.05, 7.44, 2.05, 6.84)
    mesh.center("head", T, 0, -7.51, .03, 6.53, .55, 6.0)
    mesh.center("head", P, 0, -4.70, -3.35, 6.65, .95, 1.14)
    for sign in (-1, 1):
        mesh.center("head", D, sign * 1.58, -3.74, -3.48, 1.71, 1.43, .73)
        mesh.center("head", A, sign * 1.58, -3.73, -3.89, .66, .64, .25)
        mesh.center("head", E, sign * 1.58, -3.85, -4.04, .28, .37, .13)
        mesh.center("head", T, sign * 2.61, -2.38, -3.37, 1.34, 2.82, .97)
    mesh.center("head", T, 0, -2.74, -3.82, 1.48, 4.27, 1.52)
    mesh.center("head", M, 0, -.82, -4.05, 1.69, .72, 1.48)
    mesh.center("body", C, 0, 5.77, 0, 8.50, 11.28, 4.41)
    for row, (y, w, h, z) in enumerate(((1.85, 9.35, 3.74, -.10),
                                       (4.77, 8.82, 2.55, -.12),
                                       (7.06, 7.61, 2.14, -.10))):
        mesh.center("body", P, 0, y, z, w, h, 5.16 - row * .35)
        mesh.center("body", T, 0, y - h * .31, -2.74 + row * .17,
                    w - .57, .60, .49)
    mesh.center("body", M, 0, 9.23, .06, 7.58, 2.02, 4.55)
    mesh.center("body", P, 0, 10.70, -.25, 5.81, 1.43, 4.53)
    mesh.center("body", T, 0, 10.68, -2.70, 3.67, 1.54, .62)
    for sign, side in ((-1, "right"), (1, "left")):
        arm, leg = side + "_arm", side + "_leg"
        mesh.center(arm, C, sign * .43, 4.52, .03, 3.33, 10.9, 3.77)
        mesh.center(arm, M, sign * .67, -.30, .09, 5.20, 4.06, 5.26)
        mesh.center(arm, P, sign * .71, -.62, -.20, 5.10, 3.51, 5.10)
        mesh.center(arm, T, sign * .71, -1.95, -.10, 4.51, .71, 4.59)
        mesh.center(arm, P, sign * .33, 3.10, -.01, 3.84, 1.17, 4.13)
        mesh.center(arm, P, sign * .45, 6.25, -.10, 4.66, 4.12, 4.78)
        mesh.center(arm, T, sign * .45, 4.62, -.32, 4.77, .71, 4.79)
        mesh.center(arm, M, sign * .48, 8.17, -.10, 4.33, .79, 4.49)
        mesh.center(arm, P, sign * .31, 9.86, -.12, 4.37, 2.81, 4.50)
        for i in range(3):
            x = sign * .31 - 1.35 + i * 1.32
            mesh.center(arm, M, x, 10.11, -2.42, .92, 2.24, .64)
            mesh.center(arm, T, x, 9.51, -2.78, .78, .70, .19)
        mesh.center(arm, D, sign * .31, 10.37, -2.67, 2.72, .20, .12)
        mesh.center(arm, P, -sign * 1.83, 9.42, -1.30, 1.10, 1.74, 1.96)
        mesh.center(leg, C, 0, 4.92, .09, 3.75, 10.47, 3.76)
        mesh.center(leg, P, sign * .30, 1.29, -.08, 4.21, 2.41, 4.25)
        mesh.center(leg, M, 0, 4.80, -.42, 4.24, 1.70, 4.12)
        mesh.center(leg, P, 0, 7.48, -.18, 4.40, 4.0, 4.41)
        mesh.center(leg, T, 0, 6.07, -2.36, 3.74, .86, .47)
        mesh.center(leg, M, 0, 9.70, -.19, 4.17, .86, 4.29)
        mesh.center(leg, P, 0, 10.81, -.89, 4.35, 2.35, 5.38)
        mesh.center(leg, T, 0, 10.04, -2.39, 3.8, .73, 2.18)
        mesh.center(leg, M, 0, 11.65, -.95, 4.46, .60, 5.49)
    _golem_vines(mesh)
    # Six petal volumes make the small red poppy read as a flower.
    flower = mesh.bone("poppy", "body", (2.53, 2.56, -2.98))
    mesh.center(flower, D, 0, 0, -.16, .83, .83, .36)
    for i in range(6):
        angle = math.tau * i / 6
        mesh.center(flower, A if i % 2 else E, math.cos(angle) * .66,
                    math.sin(angle) * .66, -.13, .88, .88, .54)
    # The dark center stays recessed behind the six petals.
    _separate_legs(mesh, .40)
    return mesh.bones


def _golem_vines(mesh):
    from costume_shapes import S, C
    front = ((-3.50, -.40, -2.95), (-3.78, 1.83, -3.02),
             (-3.12, 4.00, -2.92), (-2.63, 6.30, -2.62),
             (-2.90, 8.55, -2.43), (-2.65, 10.64, -2.72), (-3.00, 13.28, -2.64))
    back = ((-2.95, -.5, 2.61), (-2.77, 2.00, 2.92),
            (-1.83, 4.27, 2.96), (-2.17, 6.64, 2.73),
            (-1.06, 8.72, 2.54), (-1.35, 10.85, 2.62))
    for view, points in (("front", front), ("back", back)):
        for i, (start, end) in enumerate(zip(points, points[1:])):
            name = f"vine_{i // 2}_{'top' if i % 2 == 0 else 'tip'}" if view == "front" else f"golem_vine_back_{i}"
            mesh.rod(name, "body", S, start, end, .62, .73)
            for leaf in range(3):
                t = (leaf + .5) / 3
                center = [a + (b - a) * t for a, b in zip(start, end)]
                center[0] += (.52 if (leaf + i) % 2 else -.44)
                center[2] += -.34 if view == "front" else .34
                parent = mesh.bone(f"golem_leaf_{view}_{i}_{leaf}", "body", center,
                                   (0, (-1) ** leaf * 9, (-1) ** (leaf + i) * 24))
                mesh.center(parent, "GOLEM_LEAF_LIGHT" if leaf != 1 else S, 0, 0, 0, .98, .72, .41)
                mesh.center(parent, S, -.07, .11, -.11 if view == "front" else .11, .49, .41, .29)
    for i in range(3):
        mesh.rod(f"golem_shoulder_vine_{i}", "body", S,
                 (-3.6 + .29 * i, -.6, -1.7 + i * .99),
                 (-3.17 + .23 * i, -.73, 2.45), .59, .63)


def _mutant():
    from costume_shapes import C, P, T, A, M, E, D, S
    mesh = _rig()
    # No invented forehead horns: the reference has a scarred heavy brow,
    # open beast jaw, bright narrow eyes and large bone corner tusks.
    mesh.center("head", P, 0, -3.79, .10, 7.12, 7.25, 6.62)
    mesh.center("head", P, 0, -6.60, .05, 6.20, 1.08, 6.02)
    mesh.center("head", "MUTANT_FLESH_LIGHT", 0, -6.96, -.35, 4.61, .60, 5.24)
    for sign in (-1, 1):
        mesh.center("head", D, sign * 1.50, -3.66, -3.50, 1.91, 1.08, .52)
        brow = mesh.bone("mutant_brow_" + str(sign), "head", (sign * 1.55, -4.45, -3.61), (0, 0, sign * -11))
        mesh.center(brow, P, 0, 0, 0, 2.37, 1.14, 1.11)
        mesh.center("head", E, sign * 1.56, -3.74, -3.86, .91, .39, .20)
        mesh.center("head", M, sign * 2.58, -2.43, -3.38, .90, 2.47, .86)
    mesh.center("head", P, 0, -3.46, -3.55, 1.18, 1.64, 1.17)
    mesh.center("head", D, 0, -1.42, -3.61, 5.40, 1.68, .51)
    mesh.center("head", M, 0, -.49, -3.13, 6.08, 1.06, 1.71)
    mesh.center("head", P, 0, -.04, -2.91, 5.37, .62, 1.93)
    for i in range(6):
        mesh.center("head", T, -1.76 + i * .70, -1.46, -3.98,
                    .39, 1.11 + (i % 2) * .25, .64)
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.rod("mutant_tusk_" + side, "head", T,
                 (sign * 2.45, -.68, -3.98), (sign * 2.49, -2.83, -4.20), .77, .84)
        mesh.center("head", "MUTANT_SCAR", sign * 1.42, -5.94, -3.42, .66, 1.50, .35)
        mesh.center("head", M, sign * 1.02, -5.10, -3.60, .53, 1.09, .31)
    mesh.center("body", D, 0, 5.53, .07, 8.58, 11.12, 4.64)
    mesh.center("body", P, 0, 2.82, -.08, 9.35, 5.60, 4.91)
    for sign in (-1, 1):
        for row in range(3):
            mesh.center("body", P if row % 2 else "MUTANT_FLESH_LIGHT", sign * 1.37,
                        5.4 + row * 1.36, -2.42, 2.26, 1.14, .77)
    # Torn teal vest with an open center and short irregular tabs.
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.rod("mutant_vest_lapel_" + side, "body", C,
                 (sign * 2.0, -.03, -2.07), (sign * 3.06, 5.54, -2.30), 2.33, .91)
        mesh.center("body", C, sign * 3.58, 3.40, -.16, 1.88, 7.20, 4.97)
        for i in range(3):
            mesh.center("body", C, sign * (1.75 + i * .72), 5.75 + (i % 2) * .51,
                        -2.67, .70, 1.49 + (i % 2) * .65, .56)
        mesh.center("body", C, sign * 2.68, 4.61, 2.61, 3.50, 9.08, .80)
        buckle = mesh.bone("mutant_lapel_buckle_" + side, "body", (sign * 2.74, 1.75, -2.98), (0, 0, sign * -9))
        mesh.center(buckle, T, 0, 0, 0, 1.08, 1.22, .38)
        mesh.center(buckle, D, 0, 0, -.22, .57, .69, .17)
    mesh.center("body", C, 0, 9.08, -.03, 8.75, 1.25, 4.95)
    mesh.center("body", A, -3.62, 9.03, -.08, 1.56, 1.30, 5.03)
    mesh.center("body", A, 3.62, 9.03, -.08, 1.56, 1.30, 5.03)
    mesh.center("body", T, 0, 9.07, -2.67, 2.12, 1.66, .66)
    mesh.center("body", M, 0, 9.07, -3.04, 1.14, .91, .19)
    for i in range(5):
        mesh.center("body", C, (i - 2) * .75, 11.11 + (i % 2) * .55,
                    -2.40, .82, 2.98 + (i % 2) * .65, .77)
    # Keep the fourteen old scale joint names, but build the reference's
    # central paired vertebrae/spine instead of two lateral ribbed strips.
    for row in range(7):
        y = -.14 + row * 1.49
        for sign, side in ((-1, "right"), (1, "left")):
            bone = mesh.bone(f"scale_{side}_{row}", "body", (sign * .42, y, 2.91), (-14, 0, sign * -7))
            mesh.center(bone, T, 0, 0, 0, 1.10, 1.10, 1.37)
            mesh.center(bone, T, -sign * .15, -.32, .91, .67, .74, 1.18 + .12 * (6 - row))
            mesh.center(bone, M, sign * .18, .43, -.21, .97, .30, .77)
    for sign, side in ((-1, "right"), (1, "left")):
        arm, leg = side + "_arm", side + "_leg"
        mesh.center(arm, P, sign * .75, 3.27, .05, 4.73, 8.44, 4.91)
        for row, (y, w, h, d) in enumerate(((-.77, 4.25, 1.12, 4.56),
                                            (.15, 5.80, 2.09, 5.83),
                                            (1.54, 5.91, 1.60, 5.78))):
            mesh.center(arm, P, sign * .83, y, -.02, w, h, d)
            if row == 1:
                mesh.center(arm, "MUTANT_FLESH_LIGHT", sign * .86, -.46, -.23, 4.61, .81, 4.75)
        mesh.center(arm, P, sign * .61, 6.39, -.09, 5.37, 4.95, 5.42)
        mesh.center(arm, "MUTANT_SCAR", sign * .72, 5.44, -2.87, 1.10, 2.64, .38)
        mesh.center(arm, M, sign * 1.30, 3.40, -2.51, 1.31, 1.68, .43)
        mesh.center(arm, T, sign * .52, 9.61, -.19, 4.95, 3.16, 5.25)
        for i in range(4):
            x = sign * .52 - 1.69 + i * 1.11
            length = (4.25, 5.10, 5.68, 4.62)[i]
            finger = mesh.rod(f"mutant_finger_{side}_{i}", arm, T,
                              (x, 10.77, -1.13), (x + sign * .10, 10.77 + length, -1.55), .90, 1.11)
            mesh.center(finger, M, 0, length * .77, -.07, .79, .69, 1.02)
        mesh.rod("mutant_thumb_" + side, arm, T,
                 (-sign * 1.73, 9.49, -1.87), (-sign * 2.51, 11.65, -2.29), 1.05, 1.14)
        mesh.center(leg, P, 0, 2.40, .04, 3.97, 4.86, 4.11)
        mesh.center(leg, M, sign * .43, 3.73, -2.08, 1.27, 1.59, .45)
        mesh.center(leg, A, 0, 5.21, -.08, 4.08, 1.10, 4.25)
        mesh.center(leg, P, 0, 5.35, -2.12, 2.57, 1.53, .74)
        mesh.center(leg, T, 0, 5.41, -2.55, 1.0, 1.03, .25)
        mesh.center(leg, D, 0, 8.23, -.02, 3.54, 5.50, 3.91)
        mesh.center(leg, S, 0, 8.10, -.38, 3.74, 4.78, 4.23)
        for y in (7.16, 9.67):
            mesh.center(leg, A, 0, y, -.31, 3.96, .68, 4.37)
        mesh.center(leg, T, 0, 9.75, -2.69, .81, .86, .41)
        mesh.center(leg, S, 0, 10.90, -.89, 3.99, 2.20, 5.30)
        mesh.center(leg, M, 0, 11.63, -.93, 4.10, .68, 5.39)
    _separate_legs(mesh, .25)
    return mesh.bones


def _separate_legs(mesh, amount):
    """Broader visual greaves retain the native hip joint and a center gap."""
    for sign, side in ((-1, "right"), (1, "left")):
        name = side + "_leg"
        boxes = mesh.bones[name]["boxes"]
        mesh.bones[name]["boxes"] = [
            (material, round(x + sign * amount, 3), y, z, w, h, d)
            for material, x, y, z, w, h, d in boxes
        ]
