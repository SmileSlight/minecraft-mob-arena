"""Source-only retained spider rider/mount repair from the three-view boards.

The player joints and the mount's animated joint names are kept intact.  No
world scale, rider offset, collision shape, or gameplay actor is authored here.
"""

import math


PALETTES = {
    # The plate surfaces on the source sheet are dark violet chitin. Ivory is
    # reserved for the exposed skeleton, seams, webbing and the quiver bands.
    "spider_jockey": ("302b3c", "453e52", "c9bba4", "b4484a", "c4b6a0", "f66354", "1c1929", "473c52"),
    "spider_mount": ("2e2535", "514654", "c1b7a4", "b02937", "544350", "f45b56", "241d2a", "695771"),
}


def model(style):
    if style == "spider_jockey":
        return _rider()
    if style == "spider_mount":
        return _mount()
    raise ValueError(f"Unknown spider-jockey style: {style}")


def _rider():
    from costume_shapes import Shape, C, P, T, A, M, E, D, S

    mesh = Shape()
    for name in ("head", "body"):
        mesh.bone(name)
    mesh.bone("hat", "head")
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.bone(side + "_arm", offset=(sign * 5, 2, 0))
        mesh.bone(side + "_leg", offset=(sign * 1.9, 12, 0))

    # A hood surrounds a smaller, inset skull.  The side and rear walls leave
    # the face genuinely open instead of painting a face onto an opaque cube.
    mesh.center("head", D, 0, -4.25, .65, 7.65, 7.9, 4.9)
    mesh.center("head", P, 0, -7.65, -.05, 6.65, 1.35, 7.25)
    mesh.center("head", C, 0, -8.12, .20, 5.1, .65, 5.8)
    for sign in (-1, 1):
        mesh.center("head", P, sign * 3.51, -4.22, -2.11, 1.13, 6.9, 3.35)
        mesh.center("head", S, sign * 3.72, -2.07, -.78, .63, 2.9, 4.9)
        mesh.center("head", C, sign * 3.15, -6.7, -3.39, .85, 1.47, .74)
    mesh.center("head", M, 0, -4.0, -2.9, 5.55, 4.7, 1.10)
    mesh.center("head", T, 0, -5.44, -3.61, 5.63, 1.3, .72)
    mesh.center("head", D, -1.57, -4.38, -3.62, 1.48, 1.09, .23)
    mesh.center("head", D, 1.57, -4.38, -3.62, 1.48, 1.09, .23)
    mesh.center("head", T, 0, -4.20, -3.74, .72, 1.07, .47)
    mesh.center("head", D, 0, -3.32, -3.73, .73, .67, .24)
    mesh.center("head", T, 0, -2.61, -3.57, 4.35, .82, .61)
    mesh.center("head", D, 0, -1.71, -3.52, 2.85, 1.02, .39)
    for i in range(5):
        mesh.center("head", T, -1.42 + i * .71, -1.76, -3.81,
                    .37, 1.47 if 0 < i < 4 else 1.18, .62)
    for sign in (-1, 1):
        mesh.center("head", M, sign * 2.44, -2.83, -3.53, .51, 1.79, .67)
    # Five large cabochons across the hood are real stepped volumes.
    for i in range(5):
        x = (i - 2) * 1.22
        y = -6.58 - .16 * (2 - abs(i - 2))
        mesh.center("head", D, x, y, -3.85, 1.05, 1.31, .75)
        mesh.center("head", A, x, y, -4.16, .79, 1.02, .53)
        mesh.center("head", E, x - .12, y - .18, -4.43, .32, .43, .17)

    mesh.center("body", D, 0, 5.55, .10, 6.9, 11.1, 3.65)
    mesh.center("body", C, 0, 2.05, -.12, 7.15, 3.2, 4.10)
    mesh.center("body", S, 0, 9.60, .05, 7.08, 1.42, 4.14)
    mesh.center("body", T, 0, 9.65, -2.13, 6.36, .68, .57)
    mesh.center("body", M, 0, 9.59, -2.47, 1.61, 1.21, .51)
    mesh.center("body", D, 0, 9.59, -2.77, .73, .57, .16)
    mesh.center("body", T, 0, 1.17, -2.14, 1.06, 2.09, .55)
    mesh.center("body", T, 0, 4.5, -2.29, .70, 5.82, .61)
    for row, reach in enumerate((2.65, 2.84, 2.72, 2.39)):
        y = 2.38 + row * 1.35
        for sign, side in ((-1, "right"), (1, "left")):
            mesh.rod(f"rib_{side}_{row}", "body", T,
                     (sign * .36, y, -2.50),
                     (sign * reach, y + .48, -2.17), .48, .57)
            mesh.center("body", M, sign * (reach - .20), y + .60, -2.13,
                        .55, .54, .51)
    # Pelvis and hanging hip plates remain attached to the body/leg joints.
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.rod("pelvis_" + side, "body", T,
                 (sign * .7, 10.1, -2.30), (sign * 2.5, 11.3, -2.16), .66, .58)
        a, leg = side + "_arm", side + "_leg"
        mesh.center(a, D, sign * .09, 4.1, .03, 2.7, 10.8, 2.91)
        mesh.center(a, T, 0, 3.07, -.02, 2.32, 2.63, 2.5)
        for tier, (y, width, depth) in enumerate(((-.95, 4.15, 4.35),
                                                 (.15, 4.51, 4.59),
                                                 (1.14, 4.77, 4.72))):
            mesh.center(a, P if tier != 1 else S, sign * .21, y, .02,
                        width, 1.32, depth)
            mesh.center(a, C, sign * .27, y - .33, -.25, width - .57, .61, depth - .13)
        for i in range(3):
            start = (sign * (1.43 + .12 * i), -.48 + .63 * i, 1.25 - .25 * i)
            end = (sign * (3.07 + .28 * i), -1.83 + .37 * i, .83 - .17 * i)
            mesh.rod(f"rider_shoulder_spike_{side}_{i}", a, T, start, end, .67, .72)
        mesh.center(a, P, 0, 6.90, -.32, 3.02, 3.63, 3.46)
        mesh.center(a, S, sign * .30, 6.93, -1.83, 2.15, 3.29, .69)
        mesh.center(a, T, -sign * .95, 6.92, -1.80, .58, 3.5, .66)
        mesh.center(a, T, sign * .95, 6.92, -1.80, .58, 3.5, .66)
        mesh.center(a, D, 0, 9.58, -.03, 2.68, 1.8, 2.99)
        mesh.center(a, T, 0, 9.65, -1.57, 1.63, 1.31, .32)
        mesh.center(leg, D, 0, 2.12, 0, 2.92, 4.75, 3.3)
        mesh.center(leg, P, sign * .07, 1.86, -.08, 3.21, 3.42, 3.55)
        mesh.center(leg, T, -sign * 1.31, 2.07, -.31, .55, 3.51, 3.72)
        # A neutral bind shin preserves standing/previews.  Mounted knee
        # compensation belongs to the runtime's explicit seated pose.
        calf = mesh.bone(side + "_shin", leg, (0, 4.70, 0))
        mesh.center(calf, T, 0, .20, -1.85, 2.66, 1.95, .71)
        mesh.center(calf, D, 0, 2.90, 0, 2.86, 6.0, 3.13)
        mesh.center(calf, P, 0, 2.95, -.30, 3.01, 4.35, 3.49)
        mesh.center(calf, T, -sign * 1.17, 3.20, -1.89, .56, 4.09, .58)
        mesh.center(calf, T, 0, 4.90, -.15, 3.13, .71, 3.63)
        mesh.center(calf, P, 0, 5.73, -.69, 3.23, 1.78, 4.56)
        mesh.center(calf, T, 0, 5.78, -2.83, 2.08, .74, .52)

    _cloak(mesh)
    _quivers(mesh)
    return mesh.bones


def _cloak(mesh):
    from costume_shapes import C, P, T, D

    # Broad shoulder-to-calf cloth follows the mounted reference backwards
    # across the abdomen, so the coat does not pass vertically through it.
    # Each short strip is a proper volume, not a paper-thin billboard.
    mesh.bone("ornament_right", "body")
    mesh.bone("ornament_left", "body")
    profiles = ((.35, 2.55, 4.35), (4.35, 3.40, 5.05),
                (8.4, 4.95, 5.60), (10.6, 8.30, 6.10),
                (12.0, 12.80, 6.45), (16.50, 14.80, 6.35))
    for col in range(7):
        u = (col - 3) / 3
        parent = "ornament_right" if col < 3 else "ornament_left" if col > 3 else "body"
        for row in range(len(profiles) - 1):
            ya, za, wa = profiles[row]
            yb, zb, wb = profiles[row + 1]
            if row == 4:
                yb += (0, .7, 1.65, .15, 1.05, 2.0, .3)[col]
                zb += (0, .25, .4, .1, .2, .4, .15)[col]
            start, end = (u * wa, ya, za), (u * wb, yb, zb)
            width = (wa + wb) / 7 * 1.11
            mesh.rod(f"rider_cape_{col}_{row}", parent, C if (col + row) % 3 else D,
                     start, end, width, .62)
            if col in (0, 6):
                mesh.rod(f"rider_cape_edge_{col}_{row}", parent, P,
                         (start[0], ya, za + .34), (end[0], yb, zb + .34), .42, .45)
    # Web filaments follow the same folded surface, rather than an obscured
    # flat panel at the rider's back. Sparse spokes and offset arcs retain dark
    # negative space between the eight ivory strands.
    for sign, side in ((-1, "right"), (1, "left")):
        parent = "ornament_" + side
        for line in range(3):
            u = sign * ((.10, .54, .86)[line])
            for row in range(5):
                ya, za, wa = profiles[row]
                yb, zb, wb = profiles[row + 1]
                name = f"web_{side}_{row}" if line == 0 and row < 4 else f"rider_web_spoke_{sign}_{line}_{row}"
                # Historical web joints retain their direct body parent. They
                # span the center seam; the remaining web follows its cape half.
                web_parent = "body" if name.startswith("web_") else parent
                mesh.rod(name, web_parent, T,
                         (u * wa, ya + .12, za + .46),
                         (u * wb, yb + .12, zb + .46), .17, .18)
    for row in (1, 2, 3, 4):
        y, z, width = profiles[row]
        for col in range(6):
            ua, ub = (col - 3) / 3, (col - 2) / 3
            dip = .55 * (1 - abs((ua + ub) / 2))
            parent = "ornament_right" if col < 2 else "ornament_left" if col > 3 else "body"
            mesh.rod(f"rider_web_arc_{row}_{col}", parent, T,
                     (ua * width, y + dip, z + .47),
                     (ub * width, y + .15 + dip, z + .47), .15, .18)


def _quivers(mesh):
    from costume_shapes import P, T, D, S

    # Two diagonal tubes, not a single generic arrow canister.  Extra arrows
    # continue above the collar on each side, as in the rear design panel.
    mesh.bone("quiver", "body")
    for sign, side in ((-1, "right"), (1, "left")):
        start, end = (sign * 2.9, 10.0, 3.91), (-sign * 4.0, -2.0, 3.91)
        bone = mesh.rod("rider_quiver_" + side, "quiver", D, start, end, 1.83, 1.83)
        length = math.dist(start, end)
        for x in (-.65, .65):
            mesh.center(bone, P, x, length * .48, -.80, .42, length * .91, .45)
        for i, ratio in enumerate((.05, .19, .63, .92)):
            mesh.center(bone, T, 0, length * ratio, 0, 2.21, .64 if i != 3 else 1.13, 2.18)
        for i, (x, z) in enumerate(((-.48, -.39), (.45, -.38), (-.37, .4), (.42, .35))):
            arrow = mesh.bone(f"rider_arrow_{side}_{i}", bone,
                              (x, length - .38, z))
            shaft = 4.14 + (i % 3) * .38
            mesh.center(arrow, S, 0, shaft / 2, 0, .26, shaft, .26)
            mesh.center(arrow, T, 0, shaft - 1.16, 0, .43, 1.55, .93)
            mesh.center(arrow, T, 0, shaft - 1.16, 0, .93, 1.55, .43)


def _mount():
    from costume_shapes import Shape, C, P, T, A, M, E, D, S

    mesh = Shape()
    body = mesh.bone("body")
    # Feet and saddle keep their old shared player coordinate system.  The
    # improved proportion is authored into a much wider/longer abdomen and
    # legs, rather than scaling the entire mount or moving the rider upward.
    mesh.center(body, D, 0, 15.5, -.35, 9.30, 5.7, 8.7)
    mesh.center(body, P, 0, 13.5, -.42, 9.85, 2.20, 8.8)
    # Convex hind abdomen assembled as short cross sections, within UV bounds.
    for row, (z, width, height) in enumerate(((2.30, 9.5, 6.4),
                                           (4.15, 12.4, 7.0),
                                           (6.10, 13.3, 7.4),
                                           (8.05, 13.0, 7.35),
                                           (10.0, 11.3, 6.6),
                                           (11.6, 7.9, 5.0))):
        mesh.center(body, P, 0, 15.65, z, width, height, 2.16)
        mesh.center(body, C, 0, 12.15 + (7.4 - height) * .26, z,
                    width * .78, .68, 2.18)
        for sign in (-1, 1):
            mesh.center(body, S, sign * (width / 2 - .3), 15.85, z,
                        .64, height * .54, 2.08)
    # A thick, rising saddle with a pale rim remains centered under hip Y=12.
    mesh.center(body, D, 0, 12.28, .55, 7.6, .92, 8.50)
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.rod("saddle_rail_" + side, body, T,
                 (sign * 3.72, 11.85, -3.5), (sign * 3.78, 10.30, 3.43), .62, .70)
        mesh.rod("saddle_back_" + side, body, T,
                 (sign * 3.78, 10.30, 3.43), (sign * 2.7, 8.98, 4.26), .66, .75)
        for i in range(3):
            mesh.center(body, T, sign * 4.72, 14.55 + i * 1.05,
                        -1.95 + i * 1.68, .71, .63, 1.1)
    # Saddle front and rear arch are segmented, avoiding a square tray rim.
    for i in range(7):
        x = (i - 3) * .93
        arch = .15 + abs(i - 3) * .17
        mesh.center(body, T, x, 11.86 + arch, -3.63, 1.03, .7, .75)
        mesh.center(body, T, x, 9.07 + abs(i - 3) * .38, 4.27, 1.01, .71, .76)
    # Eight eyes, thick head plates and four ivory, red-tipped mouth claws.
    head = mesh.bone("head", body, (0, 16.1, -5.28))
    mesh.center(head, D, 0, 1.15, -.27, 8.4, 5.55, 6.6)
    mesh.center(head, P, 0, -.70, -.47, 7.8, 2.1, 6.45)
    mesh.center(head, C, 0, -1.38, -.26, 6.3, .87, 5.2)
    mesh.center(head, S, 0, .50, -3.36, 6.9, 2.15, .70)
    for sign, side in ((-1, "right"), (1, "left")):
        for i, (x, y, size) in enumerate(((.82, -.02, .94), (2.38, -.02, 1.04),
                                         (1.31, 1.33, 1.14), (2.93, 1.21, 1.01))):
            mesh.center(head, D, sign * x, y, -3.80, size + .28, size + .28, .59)
            mesh.center(head, A, sign * x, y, -4.09, size, size, .52)
            mesh.center(head, E, sign * x - .10, y - .13, -4.37,
                        size * .40, size * .47, .14)
        for i in range(2):
            start = (sign * (1.30 + 1.37 * i), 2.35, -2.89)
            middle = (sign * (1.48 + 1.49 * i), 4.37, -4.02)
            end = (sign * (1.05 + 1.35 * i), 5.53, -4.92)
            old_name = "mandible_" + side if i == 0 else "outer_mandible_" + side
            bone = mesh.rod(old_name, head, T, start, middle, .91, 1.01)
            mesh.rod(old_name + "_hook", head, T, middle, end, .76, .83)
            mesh.center(head, A, end[0], end[1], end[2], .76, .75, .79)
    # Four animated attachment joints per side are preserved.  Each leg has
    # the same three named links, now thick and widely fanned like the board.
    for sign, side in ((-1, "right"), (1, "left")):
        for i in range(4):
            anchor = (sign * 4.20, 14.72, -4.0 + i * 2.78)
            leg = mesh.bone(f"spider_leg_{side}_{i}", body, anchor)
            fan = (i - 1.5)
            a = (0, 0, 0)
            b = (sign * (4.8 + .3 * (i % 2)), -3.24 - .22 * (i % 2), fan * 1.26)
            c = (sign * (8.65 + .35 * (i % 2)), 2.15, fan * 1.96)
            d = (sign * (10.65 + .28 * (i % 2)), 8.48, fan * 2.29)
            for k, (start, end) in enumerate(zip((a, b, c), (b, c, d))):
                mesh.rod(f"spider_link_{side}_{i}_{k}", leg,
                         P if k != 1 else S, start, end, 2.07 - k * .29, 1.9 - k * .29)
                # Angular pale cuffs split the segments instead of a single
                # unbroken thin stick, while preserving the animation parent.
                joint = f"spider_link_{side}_{i}_{k}"
                length = math.dist(start, end)
                mesh.center(joint, T, 0, length * .82, 0,
                            2.17 - k * .29, .73, 2.0 - k * .29)
            mesh.center(leg, M, b[0], b[1], b[2], 2.2, 1.38, 2.1)
    # Surface web spokes and arcs track the convex abdomen.  They are authored
    # over the shell, not inside it, and end in a faceted spinneret.
    for sign in (-1, 1):
        for i in range(3):
            x = sign * (1.2 + i * 1.38)
            mesh.rod(f"mount_web_spoke_{sign}_{i}", body, T,
                     (x * .55, 11.70, 3.55), (x, 12.11, 10.85), .18, .19)
        for row in range(3):
            y, z = 11.85 + row * .17, 5.0 + row * 2.07
            mesh.rod(f"mount_web_arc_{sign}_{row}", body, T,
                     (0, y, z), (sign * (3.7 + row * .20), y + .18, z + .63), .18, .19)
    spinner = mesh.bone("spinneret", body, (0, 16.7, 12.4), (-31, 0, 0))
    for i in range(4):
        mesh.center(spinner, T, 0, i * .51, i * .72,
                    2.45 - i * .47, 1.02 - i * .13, 1.39 - i * .18)
    return mesh.bones
