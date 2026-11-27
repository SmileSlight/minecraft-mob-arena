"""Pillager captain's authored humanoid costume from the three archived views.

Author space: pixels, Y down, feet Y=24. Player joints remain unchanged. The
crossbow is a separate held item so reload/aim/cannon states share one weapon.
"""

from costume_shapes import Shape, C, P, T, A, M, E, D, S, SIDES


PALETTES = {"pillager": ("292522", "373637", "a08c6d", "762b2c",
                         "a49c91", "73b99e", "181716", "584532")}
PALETTES8 = PALETTES


def model(style):
    if style != "pillager":
        return None
    m = Shape()
    m.bone("head")
    m.bone("hat", "head")
    m.bone("body")
    # The illager face is inset in an open hood, not printed over a helmet.
    m.center("head", M, 0, -3.66, -.25, 6.48, 7.05, 5.90)
    m.center("head", D, 0, -4.85, -3.30, 6.15, 1.41, .30)
    for sign, _ in SIDES:
        m.center("head", M, sign * 2.25, -2.50, -3.27, 1.73, 3.75, .54)
        m.center("head", M, sign * 1.50, -6.37, -3.31, 2.77, 1.25, .40)
        m.center("head", E, sign * 1.73, -4.91, -3.57, .99, .65, .26)
        m.center("head", D, sign * 1.99, -4.94, -3.73, .30, .64, .11)
        m.center("head", T, sign * 1.46, -4.72, -3.65, .22, .17, .10)
        # Angled thick brows are independent solid volumes over the sockets.
        b = m.bone("brow_" + str(sign), "head", (sign * 1.58, -5.76, -3.66), (0, 0, -sign * 9))
        m.center(b, D, 0, 0, 0, 2.78, .72, .51)
    m.center("head", M, 0, -2.99, -4.12, 1.74, 4.13, 1.82)
    m.center("head", M, 0, -1.19, -4.47, 1.79, .76, 1.08)
    m.center("head", S, 0, -.42, -3.36, 2.65, .23, .39)
    m.center("head", M, 0, -.23, -3.30, 3.66, .43, .50)
    # Rear, sides and roof share the same narrowing crown. A full-width rear
    # box reaching the highest roof would turn the original arched hood into
    # a flat cube from behind, even if narrower roof pieces were added above it.
    for y, h, width, z, depth in ((-3.41, 6.50, 8.29, 3.15, 2.12),
                                  (-6.93, .70, 7.72, 3.12, 1.95),
                                  (-7.58, .70, 6.82, 2.98, 1.75),
                                  (-8.235, .72, 5.35, 2.52, 1.20)):
        m.center("hat", C, 0, y, z, width, h, depth)
    for y, h, width, depth in ((-8.23, .72, 5.50, 5.85),
                                (-7.58, .64, 6.95, 7.90),
                                (-6.95, .64, 8.05, 8.38)):
        m.center("hat", C, 0, y, .02, width, h, depth)
    for sign, _ in SIDES:
        m.center("hat", C, sign * 3.67, -3.48, .01, 1.57, 6.12, 8.38)
        m.center("hat", C, sign * 3.55, -6.61, .01, 1.54, .40, 8.38)
        for y, x in ((-6.80, 3.25), (-5.91, 3.65), (-4.80, 3.79), (-3.64, 3.86), (-2.45, 3.91), (-1.26, 3.97)):
            m.center("hat", A, sign * x, y, -4.36, .70, 1.19, .49)
        m.center("hat", A, sign * 2.98, -.13, -2.94, 2.21, .61, 2.42)
    for x, y in ((-2.6, -7.16), (-1.65, -7.54), (-.55, -7.62), (.55, -7.62), (1.65, -7.54), (2.6, -7.16)):
        m.center("hat", A, x, y, -4.29, 1.03, .67, .49)
    for row in range(5):
        for col in range(5):
            if (row * 3 + col) % 4 == 0:
                m.center("hat", P, -3.15 + col * 1.55, -6.00 + row * 1.23, 4.28, 1.14, 1.06, .14)

    m.center("body", C, 0, 5.66, 0, 7.50, 11.33, 4.02)
    m.center("body", D, 0, 4.54, -2.14, 6.69, 8.32, .51)
    m.center("body", S, 0, 9.90, 0, 8.01, 1.52, 4.75)
    # Long maroon opening, folded lapels and the belt's recessed square buckle.
    for sign, side in SIDES:
        lapel = m.bone("lapel_" + side, "body", (sign * 2.80, .16, -2.52), (0, 0, sign * 20))
        m.center(lapel, S, 0, 2.52, 0, .78, 5.50, .57)
        m.center(lapel, A, -sign * .35, 2.66, -.30, .35, 5.78, .24)
        m.center("body", A, sign * .62, 6.00, -2.51, .59, 8.06, .32)
    m.center("body", D, 0, 9.87, -2.69, 1.94, 1.69, .47)
    for x, y, w, h in ((-.98, 9.87, .24, 1.77), (.98, 9.87, .24, 1.77), (0, 9.07, 2.14, .23), (0, 10.68, 2.14, .23)):
        m.center("body", T, x, y, -2.96, w, h, .24)
    m.center("body", T, .47, 9.86, -3.08, 1.06, .18, .23)
    for x in (-3.10, 2.77):
        m.center("body", S, x, 9.85, -2.62, .51, 2.01, .50)
    # Crossed rear leather harness and four obvious rounds on the front strap.
    for sign in (-1, 1):
        strap = m.bone("rear_harness_" + str(sign), "body", (sign * 3.08, .55, 2.23), (0, 0, sign * 38))
        m.center(strap, S, 0, 4.57, 0, .88, 9.61, .54)
        m.center(strap, T, 0, 4.63, .30, .11, 9.41, .13)
    band = m.bone("ammunition_band", "body", (2.78, .48, -2.78), (0, 0, 38))
    m.center(band, S, 0, 4.48, 0, 1.49, 10.13, .65)
    m.center(band, D, 0, 4.50, -.39, 1.21, 9.92, .21)
    for i in range(3):
        y = 3.08 + i * 1.62
        m.center(band, M, 0, y, -.85, 1.60, 1.13, .86)
        m.center(band, D, 0, y + .10, -1.32, 1.72, .31, .21)
        m.center(band, T, 0, y - .44, -1.33, 1.75, .21, .17)
        m.center(band, M, -.10, y - .76, -.91, .69, .62, .68)
    rocket = m.bone("finale_cartridge", "body", (2.72, 2.19, -3.36), (0, 0, 33))
    m.center(rocket, A, 0, .50, 0, 1.29, 2.95, 1.29)
    for y in (-.38, .55, 1.48):
        m.center(rocket, T, 0, y, 0, 1.38, .32, 1.38)
    for y, w in ((-1.19, 1.42), (-1.66, 1.01), (-2.02, .59), (-2.28, .23)):
        m.center(rocket, A, 0, y, 0, w, .50, w)
    m.center(rocket, T, 0, 2.13, 0, .66, .46, .71)
    # Belt pouch and smoke/powder tin are visible in side and rear views.
    pouch = m.bone("powder_pouch", "body", (3.93, 10.57, .74), (0, -8, -4))
    m.center(pouch, S, 0, .37, 0, 2.12, 3.02, 2.01)
    m.center(pouch, S, 0, -.94, -.18, 2.36, .78, 2.19)
    m.center(pouch, T, 0, .03, -1.17, .46, 1.23, .21)
    tin = m.bone("smoke_tin", "body", (-3.94, 10.62, .51), (0, 0, 10))
    m.center(tin, P, 0, .67, 0, 1.47, 3.38, 1.45)
    for y in (-.94, -.49, 1.86, 2.20):
        m.center(tin, T, 0, y, 0, 1.64, .26, 1.62)
    m.center(tin, D, 0, -1.25, 0, .80, .51, .79)

    for sign, side in SIDES:
        arm = m.bone(side + "_arm", offset=(sign * 5, 2, 0))
        leg = m.bone(side + "_leg", offset=(sign * 1.9, 12, 0))
        m.center(arm, C, 0, 2.65, 0, 3.20, 6.53, 3.45)
        m.center(arm, M, 0, 5.33, -.02, 2.93, 4.00, 3.04)
        m.center(arm, S, 0, 7.04, -.04, 3.47, 3.96, 3.67)
        m.center(arm, P, 0, 7.00, -.22, 3.11, 3.15, 3.59)
        m.center(arm, S, 0, 5.54, -.11, 3.54, .46, 3.75)
        m.center(arm, S, 0, 8.57, -.11, 3.54, .45, 3.75)
        m.center(arm, M, 0, 9.45, -.04, 2.80, 1.82, 2.96)
        for finger in range(3):
            m.center(arm, M, -.87 + finger * .86, 9.91, -1.53, .65, .92, .32)
        shoulder = m.bone("pauldron_" + side, arm, (sign * .17, -1.13, 0), (0, 0, -sign * 11))
        m.center(shoulder, S, 0, 1.10, 0, 4.47, 3.55, 4.61)
        m.center(shoulder, P, 0, .64, -.04, 4.21, 3.00, 4.70)
        m.center(shoulder, P, 0, -.73, .02, 3.18, .65, 3.89)
        for x in (-1.45, 1.45):
            for y in (-.14, 1.64):
                m.center(shoulder, T, x, y, -2.44, .36, .35, .23)
        m.center(arm, A, 0, 2.78, 0, 3.63, .70, 3.86)
        m.center(leg, C, 0, 4.56, .02, 3.29, 9.16, 3.75)
        m.center(leg, S, 0, 7.50, -.03, 3.40, 2.79, 3.85)
        m.center(leg, P, 0, 9.66, -.45, 3.59, 3.58, 4.44)
        m.center(leg, D, 0, 11.50, -.61, 3.73, 1.00, 4.67)
        m.center(leg, S, 0, 10.10, -2.79, 3.53, .39, .24)
        for x in (-1.11, 1.11):
            m.center(leg, S, x, 8.37, -2.30, .39, 1.92, .35)
        # Each quarter of the coat follows only its own thigh. Its inner edge
        # stays outside the centre slit while successive outer steps flare
        # from the fitted waist. Walking never drags a single rigid rear sheet
        # across both legs; the original player joints and boot spacing stay put.
        skirt = m.bone("coat_" + side, leg, (0, -.52, .12), (0, 0, -sign * 3))
        for row, (top, bottom, width) in enumerate(((-.42, 1.40, 3.60), (1.25, 3.00, 3.95),
                                                   (2.85, 4.70, 4.30), (4.55, 6.35, 4.65))):
            y, h = (top + bottom) / 2, bottom - top
            rear_z, front_z = 1.84 + row * .12, -2.01 - row * .11
            m.center(skirt, C, sign * (width / 2 - 1.50), y, rear_z, width, h, .76)
            front_width = width - .40
            m.center(skirt, C, sign * (front_width / 2 - 1.30), y, front_z, front_width, h, .58)
            m.center(skirt, C, sign * (width - 1.75), y, -.02, .83, h, 4.65 + row * .20)
            m.center(skirt, A, -sign * 1.18, y, front_z - .34, .26, h, .20)
            m.center(skirt, A, sign * (width - 1.57), y, rear_z + .45, .26, h, .19)
        # Separate unequal strips create an actual broken silhouette. The red
        # edging follows each surviving tail instead of drawing a straight bar.
        for i, length in enumerate((.80, 1.25, .62, 1.06, 1.47, .90)):
            x, y = sign * (-1.11 + i * .765), 6.10 + length / 2
            m.center(skirt, C, x, y, 2.20, .66, length, .83)
            m.center(skirt, A, x, 6.10 + length - .10, 2.65, .72, .22, .18)
        for i, length in enumerate((.42, .78, .55, .95, .68)):
            x, y = sign * (-1.00 + i * .77), 6.10 + length / 2
            m.center(skirt, C, x, y, -2.35, .63, length, .65)
            m.center(skirt, A, x, 6.10 + length - .09, -2.75, .69, .20, .18)
    # Back-mounted compact ominous banner: solid pole, tattered cloth and a skull
    # assembled from pixels on both faces. It remains attached to the body.
    pole = m.bone("banner_pole", "body", (3.92, 1.21, 3.20), (0, 0, 4))
    m.center(pole, S, 0, -4.20, 0, .49, 16.69, .53)
    for y in (-12.42, -11.83, -11.21):
        m.center(pole, P, 0, y, 0, .83, .35, .82)
    m.center(pole, P, 0, -12.77, 0, .49, .42, .49)
    m.center(pole, S, 2.64, -10.64, 0, 6.28, .45, .49)
    for x in (5.56, .11):
        m.center(pole, T, x, -10.64, 0, .31, .73, .77)
    flag = m.bone("ominous_banner", pole, (2.67, -10.33, .04), (0, -8, 0))
    m.center(flag, C, 0, 4.32, 0, 5.15, 8.65, .31)
    for sign in (-1, 1):
        m.center(flag, A, sign * 2.47, 4.30, 0, .35, 8.72, .43)
        for i in range(3):
            m.center(flag, A, sign * (2.0 - i * .69), 8.89 + i * .27, 0, .56, 1.02 - i * .14, .42)
    # The board's ominous face has a broad brow, angular cheek steps and a
    # long split jaw. Its aspect is deliberately taller than a generic skull.
    skull = ("001111100", "011111110", "111111111", "110010011", "110010011",
             "011010110", "011010110", "001111100", "001111100", "001010100",
             "001010100", "000101000", "000101000")
    for row, line in enumerate(skull):
        for col, ink in enumerate(line):
            if ink == "1":
                for z in (-.215, .215):
                    m.center(flag, M, (col - 4) * .37, 1.35 + row * .42, z, .38, .43, .15)
    return m.bones
