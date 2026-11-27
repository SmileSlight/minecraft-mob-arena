"""Drowned sea-knight anatomy authored from the retained three-view board.

Author pixels, Y down, soles at Y=24.  The original player bind joints and
held-item attachment stay unchanged; coral and kelp are visual children only.
"""

PALETTES = {"drowned": ("234648", "38656c", "aa9a7b", "69c6bb",
                         "325f60", "8af6ef", "142e31", "354b39")}


def model(style):
    if style != "drowned":
        raise ValueError(f"Unsupported retained Drowned style: {style}")
    return build_drowned()


def build_drowned():
    # Local import lets costume_shapes dispatch here without an import cycle.
    from costume_shapes import Shape, C, P, T, A, M, E, D, S

    m = Shape()
    for name in ("head", "body"):
        m.bone(name)
    m.bone("hat", "head")
    # NativeRig copies the head pose to the vanilla hat as well.  Keep that
    # compatibility bone empty: visible hood geometry follows the head once.
    m.bone("drowned_shell", "head")
    for sign, side in ((-1, "right"), (1, "left")):
        m.bone(side + "_arm", offset=(sign * 5, 2, 0))
        m.bone(side + "_leg", offset=(sign * 1.9, 12, 0))

    # A rounded, stepped ocean-worn hood; no flat rim or giant hard collar.
    for y, width, depth, height in ((-7.72, 4.45, 5.00, .67),
                                   (-7.12, 6.00, 6.16, .69),
                                   (-6.47, 7.12, 6.96, .73),
                                   (-5.76, 7.90, 7.34, .79)):
        m.center("drowned_shell", P, 0, y, .16, width, height, depth)
    m.center("head", M, 0, -3.60, -.05, 6.82, 6.56, 6.03)
    m.center("drowned_shell", C, 0, -3.15, 3.21, 7.63, 5.24, 1.13)
    for sign in (-1, 1):
        for y, x, z, width, height in ((-5.02, 3.53, .06, 1.16, 1.25),
                                      (-3.78, 3.76, .15, 1.03, 1.43),
                                      (-2.42, 3.72, .18, .98, 1.43),
                                      (-1.21, 3.54, .27, 1.09, 1.13)):
            m.center("drowned_shell", P, sign * x, y, z, width, height, 6.97)
        # Inset dark sockets with narrow turquoise eyes under heavy brows.
        m.center("head", D, sign * 1.54, -4.20, -3.22, 1.89, 1.40, .39)
        m.center("head", E, sign * 1.54, -4.28, -3.48, 1.07, .68, .23)
        m.center("head", P, sign * 1.61, -5.12, -3.50, 2.21, .76, .58)
        m.center("head", M, sign * 2.52, -2.95, -3.19, 1.34, 1.56, .81)
        for i in range(3):
            m.center("drowned_shell", S, sign * (2.10 + i * .43), -6.60 + i * 1.35,
                     -2.20 + i * .15, .48, 1.73, .37)
    m.center("head", M, 0, -3.22, -3.51, .79, 1.52, .73)
    m.center("head", D, 0, -1.83, -3.28, 4.23, 1.19, .48)

    # Broad kelp blades frame the face and become a broken seaweed beard.
    # Each blade bends in short visible sections rather than forming a flat bib.
    for i in range(9):
        x = -3.25 + i * .81
        start_y = -2.64 + abs(i - 4) * .14
        length = (4.7, 5.8, 6.3, 5.4, 6.8, 5.8, 6.4, 5.1, 4.9)[i]
        points = [(x, start_y, -3.72),
                  (x + ((i % 3) - 1) * .18, start_y + length * .44, -3.93),
                  (x + ((i % 2) * 2 - 1) * .29, start_y + length * .80, -3.72),
                  (x + ((i % 3) - 1) * .35, start_y + length, -3.50)]
        for j in range(3):
            m.rod(f"face_kelp_{i}_{j}", "head", S if (i + j) % 3 else C,
                  points[j], points[j + 1], .54 if j < 2 else .40, .29)
        m.center("head", P, x, start_y + .20, -3.84, .62, .53, .32)

    # Independent teal armour plates: beveled shoulders, scaled breastplate,
    # waist seams and raised bronze/stone edging instead of a generic X strap.
    m.center("body", C, 0, 5.50, 0, 7.30, 10.90, 3.86)
    m.center("body", D, 0, 4.73, -.02, 7.65, 8.91, 4.07)
    for row, (y, width, depth) in enumerate(((1.17, 8.10, 4.56),
                                            (3.10, 7.94, 4.91),
                                            (5.06, 7.54, 5.00),
                                            (7.02, 7.15, 4.77))):
        m.center("body", P, 0, y, -.08, width, 1.94, depth)
        for sign in (-1, 1):
            m.center("body", T, sign * (width * .42), y + .72, -.25,
                     .30, .38, depth + .12)
            m.center("body", M, sign * width * .29, y - .30, -depth / 2 - .12,
                     width * .35, .43, .30)
    for sign in (-1, 1):
        m.rod("chest_edge_" + str(sign), "body", T,
              (sign * 3.48, .70, -2.57), (sign * .70, 5.83, -2.72), .34, .31)
        m.rod("chest_lower_edge_" + str(sign), "body", T,
              (sign * 3.05, 6.39, -2.57), (sign * .72, 8.66, -2.42), .31, .27)
    for y, width in ((2.18, .80), (4.20, 1.03), (6.23, .96), (8.06, .70)):
        m.center("body", A, 0, y, -2.71, width, .85, .40)
        m.center("body", T, 0, y, -2.65, width + .36, 1.19, .24)
        m.center("body", A, 0, y, -2.88, width * .73, .64, .24)
    m.center("body", S, 0, 9.55, .04, 8.01, 1.83, 4.89)
    m.center("body", T, 0, 9.65, -2.56, 2.04, 1.73, .51)
    m.center("body", A, 0, 9.65, -2.93, 1.23, 1.16, .42)

    for sign, side in ((-1, "right"), (1, "left")):
        arm = side + "_arm"
        leg = side + "_leg"
        # Arms remain on the original player hand axis, with thicker articulated cuffs.
        m.center(arm, C, 0, 4.52, 0, 3.12, 11.07, 3.20)
        for y, width, height, depth in ((-.18, 4.69, 1.69, 4.57),
                                       (.96, 4.16, 1.36, 4.43),
                                       (5.68, 3.70, 2.07, 3.94),
                                       (7.38, 4.06, 1.64, 4.20),
                                       (9.16, 3.48, 2.00, 3.75)):
            m.center(arm, P, sign * .19, y, -.03, width, height, depth)
            if y > 4:
                m.center(arm, T, sign * .19, y - height / 2 + .16,
                         -.04, width + .11, .29, depth + .10)
        for x in (-.85, 0, .85):
            m.center(arm, M, x, 9.74, -1.97, .63, 1.48, .36)
        # The knees and boots project forwards; soles never pass Y=24.
        m.center(leg, C, sign * .03, 5.63, .08, 3.16, 11.22, 3.55)
        for y, width, height, depth in ((1.27, 3.52, 2.37, 3.78),
                                       (4.15, 3.74, 2.43, 4.15),
                                       (6.48, 3.30, 2.09, 3.90),
                                       (8.77, 3.36, 2.27, 3.91)):
            m.center(leg, P, sign * .07, y, -.13, width, height, depth)
            m.center(leg, T, sign * .07, y + height / 2 - .13,
                     -.13, width + .08, .26, depth + .08)
        m.center(leg, P, sign * .09, 10.80, -.55, 3.65, 2.40, 5.10)
        m.center(leg, T, sign * .09, 11.74, -.55, 3.72, .47, 5.18)
        for toe in range(3):
            m.center(leg, M, -.99 + toe * 1.04, 10.96, -3.16, .80, 1.42, .38)
        # Split waist flaps follow their own thigh rather than bridging the legs.
        for j in range(3):
            x = sign * (.32 + j * .78)
            m.center(leg, C if j % 2 else S, x, .40 + j * .18, -2.40,
                     .67, 4.97 - j * .39, .43)
            m.center(leg, T, x, 2.60 - j * .02, -2.65, .42, .88, .29)

    # Kelp anchored to the torso covers the back to the calves. Segmented blades
    # have irregular lengths and side offsets, with real gaps between their tips.
    for i in range(13):
        x = -3.70 + i * .62
        end_y = (18.4, 20.5, 21.1, 18.8, 22.0, 20.7, 21.5,
                 19.4, 21.7, 20.0, 18.6, 20.8, 17.9)[i]
        y0 = -.75 + (i % 3) * .38
        z0 = 3.02 + (i % 2) * .25
        for j in range(5):
            ya = y0 + (end_y - y0) * j / 5
            yb = y0 + (end_y - y0) * (j + 1) / 5
            xa = x + ((i % 3) - 1) * .17 * j
            xb = x + ((i % 3) - 1) * .17 * (j + 1)
            # The lower blades bow away from the legs.  A straight body-bound
            # curtain would enter the thigh volume during the sweep's forward
            # torso lean, even though it clears the legs in the bind pose.
            za = z0 + .12 * j + 4.50 * (j / 5) ** 2
            zb = z0 + .12 * (j + 1) + 4.50 * ((j + 1) / 5) ** 2
            m.rod(f"back_kelp_{i}_{j}", "body", S if (i + j) % 4 else C,
                  (xa, ya, za), (xb, yb, zb), .59 - j * .045, .27)
            if j < 4 and (i + j) % 2 == 0:
                m.center("body", M, xa + .21, ya + .75, za + .13, .40, 1.23, .22)
    # A smaller set of side hanging weeds silhouettes against the legs and arms.
    for sign in (-1, 1):
        for i in range(3):
            m.rod(f"hip_kelp_{sign}_{i}", "body", S,
                  (sign * (3.12 + i * .49), 9.3 + i * .35, .55 + i * .35),
                  (sign * (4.10 + i * .45), 15.5 + i * .95, 1.0 + i * .58), .49, .31)

    # Bone-white, branching coral grown over one shoulder and both belt corners.
    # Coral is made of thick irregular stalks and short side branches, not spikes.
    def coral_cluster(prefix, parent, center, scale, count):
        cx, cy, cz = center
        for i in range(count):
            dx = ((i * 7) % 5 - 2) * .52 * scale
            dz = ((i * 3) % 7 - 3) * .34 * scale
            top = (2.20 + (i % 4) * .64) * scale
            start = (cx + dx * .60, cy + .45 * scale, cz + dz * .60)
            fork = (cx + dx, cy - top * .52, cz + dz)
            tip = (cx + dx * 1.30, cy - top, cz + dz * 1.25)
            width = (.52 + (i % 3) * .09) * scale
            m.rod(prefix + f"_{i}_base", parent, T, start, fork, width, width * .92)
            m.rod(prefix + f"_{i}_tip", parent, T, fork, tip, width * .74, width * .75)
            direction = -1 if i % 2 else 1
            bud = (fork[0] + direction * .94 * scale,
                   fork[1] - (.58 + i % 2 * .31) * scale,
                   fork[2] + (.40 if i % 3 else -.56) * scale)
            m.rod(prefix + f"_{i}_fork", parent, T, fork, bud, width * .66, width * .66)
            m.center(parent, M, *fork, width * 1.05, width * .73, width * 1.05)

    # Broad, encrusted bases fill the shoulder caps.  Without these short
    # lobes the branches read as sparse antlers instead of dense stony coral.
    for sign, side, size in ((1, "left", 1.0), (-1, "right", .73)):
        arm = side + "_arm"
        for y, width, depth in ((-.64, 4.05, 4.65), (-1.25, 3.60, 3.86),
                                (-1.82, 2.70, 2.94)):
            m.center(arm, T, sign * .80, y, .02, width * size, .74 * size, depth * size)
        for i in range(12 if side == "left" else 8):
            x = sign * .80 + ((i * 3) % 5 - 2) * .68 * size
            z = ((i * 5) % 7 - 3) * .59 * size
            m.center(arm, T, x, -1.24 - (i % 3) * .44 * size, z,
                     .81 * size, .91 * size, .88 * size)
    coral_cluster("great_coral", "left_arm", (1.02, -.69, .06), 1.04, 15)
    coral_cluster("lesser_coral", "right_arm", (-.79, -.37, .17), .68, 8)
    coral_cluster("waist_coral_right", "body", (-3.63, 10.10, -1.74), .61, 5)
    coral_cluster("waist_coral_left", "body", (3.61, 10.40, -1.46), .58, 5)
    return m.bones
