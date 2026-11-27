"""Retained Stray and Wither Skeleton studio-board costume geometry.

The public entry point returns author-space bones, never a runtime entity or a
gameplay shape.  Player bind joints and the y=24 boot sole stay unchanged.
Local imports let costume_shapes dispatch here without a module import cycle.
"""

from __future__ import annotations


STYLES = frozenset(("stray", "wither_skeleton"))

# CLOTH, PLATE, TRIM, ACCENT, MASK, EYE, DARK, SECONDARY.
# Bone stays pale on Stray; the cold blue belongs to the layered cloth and ice.
PALETTES = {
    "stray": ("24434c", "507781", "bddee3", "75d7ed", "d0d4ce", "c3f4ff", "152930", "355861"),
    "wither_skeleton": ("252626", "4b4946", "8c8376", "a2572a", "353432", "efc3a0", "141719", "3a3a38"),
}


def _bind(mesh):
    mesh.bone("head")
    mesh.bone("hat", "head")
    mesh.bone("body")
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.bone(side + "_arm", offset=(sign * 5, 2, 0))
        mesh.bone(side + "_leg", offset=(sign * 1.9, 12, 0))


def _skeleton_frame(mesh, icy):
    from costume_shapes import C, P, T, A, M, D, S

    bone = M if icy else P
    edge = T
    # An exposed rib cage and separated arm bones replace the flat chest slab.
    mesh.center("body", D, 0, 4.7, 0, 5.7, 8.9, 3.05)
    mesh.center("body", bone, 0, -.2, .05, 1.9, 2.8, 1.85)
    mesh.center("body", bone, 0, 4.7, -1.8, .85, 7.7, .85)
    for row in range(5):
        y = 1.65 + row * 1.22
        extent = 3.25 - row * .18
        for sign, side in ((-1, "right"), (1, "left")):
            mesh.rod(f"rib_{side}_{row}", "body", bone,
                     (sign * .48, y, -2.0), (sign * extent, y - .58, -1.6), .6, .6)
            mesh.rod(f"rib_side_{side}_{row}", "body", bone,
                     (sign * extent, y - .58, -1.6), (sign * (extent + .06), y - .24, .75), .54, .54)
    mesh.center("body", P if icy else T, 0, 9.0, 0, 6.65, 1.45, 4.25)
    for sign, side in ((-1, "right"), (1, "left")):
        arm, leg = side + "_arm", side + "_leg"
        mesh.center(arm, bone, sign * .1, 3.6, 0, 1.63, 6.7, 1.82)
        for x in (-.45, .45):
            mesh.center(arm, bone, x, 7.0, 0, .57, 4.05, .85)
        mesh.center(arm, edge, .02, 4.65, -.1, 2.13, 1.3, 2.18)
        mesh.center(arm, C, sign * .13, 6.65, -.05, 2.56, 3.0, 2.75)
        mesh.center(arm, P, sign * .13, 6.05, -.08, 2.74, .58, 2.94)
        mesh.center(arm, P, sign * .13, 7.83, -.08, 2.74, .58, 2.94)
        mesh.center(arm, T if icy else A, sign * .13, 7.86, -1.58, 2.14, .3, .24)
        mesh.center(arm, bone, 0, 9.75, -.1, 2.45, 2.2, 1.72)
        for finger in range(3):
            mesh.center(arm, bone, -.77 + finger * .77, 10.85 + (finger == 1) * .12,
                        -.24, .59, 1.35, 1.47)
        mesh.center(arm, bone, -sign * 1.34, 9.7, -.3, .6, 1.38, 1.05)
        mesh.center(leg, bone, 0, 2.85, .05, 1.65, 5.65, 1.95)
        mesh.center(leg, P, 0, 5.3, -.9, 2.75, 1.9, 1.75)
        mesh.center(leg, edge, 0, 5.43, -1.83, 1.54, .79, .25)
        mesh.center(leg, D, 0, 8.33, 0, 2.08, 4.7, 2.43)
        mesh.center(leg, C, 0, 8.75, -.1, 2.84, 4.0, 3.0)
        for y in (7.04, 9.7):
            mesh.center(leg, P, 0, y, -.14, 3.13, .71, 3.28)
            mesh.center(leg, T if icy else A, 0, y + .1, -1.83, 2.13, .27, .23)
        # The exact bottom is 12+12=24, matching the original player bind feet.
        mesh.center(leg, bone, 0, 11.28, -.85, 3.1, 1.44, 4.65)
        for toe in range(3):
            mesh.center(leg, bone, -.98 + toe * .98, 11.43, -2.55, .82, 1.1, 1.45)
        mesh.center(leg, P if icy else D, 0, 11.73, -.77, 3.24, .54, 4.94)
    # Narrow, separate tassets show the two bony legs, not a solid skirt block.
    for sign, side in ((-1, "right"), (1, "left")):
        for panel in range(3):
            joint = mesh.bone(f"tasset_{side}_{panel}", side + "_leg",
                              (sign * (.13 + panel * .62), -.25 + panel * .15, -1.6),
                              (0, 0, sign * (-7 - panel * 8)))
            mesh.center(joint, C, 0, 2.3, 0, .92, 4.8 - panel * .45, .68)
            mesh.center(joint, P, 0, 2.6, -.38, .47, 3.3 - panel * .3, .24)


def _skull(mesh, icy):
    from costume_shapes import P, T, M, E, D

    bone = M if icy else P
    # Shaped brow, cheeks and teeth retain depth in all three studio views.
    mesh.center("head", bone, 0, -4.55, .0, 7.2, 7.7, 7.35)
    mesh.center("head", bone, 0, -5.6, -3.43, 6.7, 4.7, .85)
    mesh.center("head", D, 0, -4.4, -3.94, 5.5, 1.83, .24)
    for sign in (-1, 1):
        mesh.center("head", D, sign * 1.74, -4.85, -4.13, 1.72, 1.56, .31)
        mesh.center("head", E, sign * 1.75, -4.94, -4.35, .68, .73 if icy else .34, .19)
        mesh.center("head", bone, sign * 2.88, -3.85, -3.74, .88, 2.11, 1.2)
        mesh.center("head", T if icy else P, sign * 2.93, -6.61, -3.48, 1.1, 1.36, .93)
    mesh.center("head", D, 0, -3.14, -4.11, .87, 1.05, .38)
    mesh.center("head", D, 0, -1.87, -3.91, 4.64, 1.15, .46)
    for tooth in range(5):
        mesh.center("head", bone, -1.95 + tooth * .975, -1.68 + (tooth % 2) * .12,
                    -4.13, .67, 1.66 - (tooth % 2) * .23, .77)
    if not icy:
        # Uneven stone crown edges follow the cranium rather than four spikes.
        for i, (x, y, width) in enumerate(((-3.25, -7.9, 1.3), (-1.7, -8.45, 1.65),
                                            (.0, -8.61, 1.7), (1.7, -8.28, 1.58), (3.1, -7.8, 1.18))):
            mesh.center("head", T if i in (0, 3) else P, x, y, .1, width, 1.18, 6.7)
        for sign in (-1, 1):
            mesh.rod(f"skull_cheek_{sign}", "head", T,
                     (sign * 3.4, -6.4, -3.8), (sign * 2.94, -2.7, -4.18), .43, .52)


def _layered_cape(mesh, icy):
    from costume_shapes import C, P, D, S

    # A continuous backing plus overlapping jagged strips produces the broad,
    # ankle-length cape on the boards.  The old four narrow rails ended at knee
    # height.  Lower rows curve away from the leg swing, rather than down through it.
    for sign, side in ((-1, "right"), (1, "left")):
        root = mesh.bone("ornament_" + side, "body", (sign * .15, 1.1, 2.8))
        for row in range(5):
            y = row * 3.45
            z = .20 + row * .70
            spread = 4.85 + row * .35
            for col in range(4):
                x = sign * (.55 + col * spread / 3.7)
                reach = 5.15 + ((row + col) % 3) * .22
                if row == 4:
                    reach = (6.2, 5.3, 6.8, 4.65)[col] if icy else (5.4, 6.65, 5.9, 6.9)[col]
                panel = mesh.bone(f"cape_{side}_{row}_{col}", root, (x, y, z),
                                  (8 + row * 1.5, sign * (col - 1) * 3, sign * (col - 1.5) * -2.6))
                cloth = S if (row + col) % 4 == 0 else C
                mesh.center(panel, cloth, 0, reach / 2, 0, 1.78, reach, .63)
                mesh.center(panel, D if not icy else P, -sign * .52, reach * .5,
                            -.36, .25, reach * .77, .18)
                if col == 3 or row == 4:
                    mesh.center(panel, cloth, sign * .25, reach - .03, .01, .79, .72, .65)
        # Layered shoulder fringe wraps to the side, keeping the long back cloth
        # readable even when a quiver covers its centre.
        for row in range(3):
            for col in range(3):
                panel = mesh.bone(f"mantle_{side}_{row}_{col}", "body",
                                  (sign * (3.5 + col * .74), 1.8 + row * 1.65, .25 + col * .79),
                                  (8 + row * 4, sign * 9, sign * (-18 - col * 6)))
                mesh.center(panel, S if (row + col) % 2 else C, 0, 1.35, 0, 1.28, 3.75 - col * .37, .77)
                mesh.center(panel, P, 0, 2.65 - col * .26, -.41, 1.02, .55, .23)


def _hood(mesh):
    from costume_shapes import C, P, D, S

    # NativeRig copies the player head rotation to both head and hat.  A filled
    # hat parented under head would therefore rotate twice; leave that required
    # bind joint empty and attach the actual hood to head exactly once instead.
    hood = mesh.bone("frost_hood", "head")
    # The open face is framed by an actual arched hood, not a flat cube cap.
    for col in range(11):
        x = (col - 5) * .9
        top = -10.05 + abs(col - 5) * .39
        mesh.center(hood, S if col % 4 == 0 else C, x, top + .57, .0, 1.02, 1.2, 9.05)
        mesh.center(hood, P if col in (1, 4, 8) else S, x, top + .38, -4.5, .95, 1.1, .56)
    for sign in (-1, 1):
        for row in range(5):
            x = sign * (4.35 + .08 * row)
            y = -7.64 + row * 1.28
            mesh.center(hood, C if row % 2 else S, x, y, .1 + row * .1, 1.2, 1.45, 8.85)
            mesh.center(hood, S if row % 2 else P, x - sign * .30, y + .12, -4.39,
                        .55, 1.26, .66)
        # Broken lower edges remain clear of the skull teeth.
        mesh.center(hood, C, sign * 4.42, -.86, .5, 1.22, 1.88, 8.1)
    for row in range(3):
        mesh.center(hood, C if row % 2 else S, 0, -7.2 + row * 2.6, 4.22,
                    8.5 + row * .28, 3.2, 1.25)
    for row in range(3):
        # Nested scarf folds form a V under the face and cover the neck gap.
        for sign in (-1, 1):
            mesh.rod(f"scarf_{row}_{sign}", "body", S if row % 2 else C,
                     (sign * (4.1 - row * .24), -.65 + row * .65, -.9),
                     (sign * .12, 1.45 + row * .62, -3.7 - row * .15), 1.05, .8)
    mesh.center("body", D, 0, .25, .5, 4.6, 1.6, 3.1)


def _ice_pauldron(mesh):
    from costume_shapes import C, P, T, A

    for sign, side in ((-1, "right"), (1, "left")):
        arm = side + "_arm"
        mesh.center(arm, C, sign * .45, -.05, 0, 4.15, 2.36, 4.6)
        # Shingled plates continue into the cloth rather than a small flat pad.
        for row in range(3):
            for col in range(3):
                plate = mesh.bone(f"ice_mantle_{side}_{row}_{col}", arm,
                                  (sign * (.15 + col * .62), -.72 + row * .9, -1.5 + col * 1.32),
                                  (10 + row * 5, 0, sign * (-12 - row * 7)))
                mesh.center(plate, P, 0, .55, 0, 1.37, 2.33, 1.49)
                mesh.center(plate, T, 0, -.55, -.12, 1.3, .44, 1.4)
        for i, (z, rise, outward) in enumerate(((-1.68, 2.7, 2.5), (-.57, 4.4, 2.2),
                                                (.62, 5.45, 2.65), (1.67, 3.65, 3.15))):
            start = (sign * (1.05 + i * .1), -.7, z)
            middle = (sign * (1.6 + outward * .36), -rise * .65, z + .13)
            tip = (sign * (1.9 + outward * .54), -rise, z + .24)
            mesh.rod(f"socket_{side}_{i}", arm, P, start, middle, 1.0, .94)
            mesh.rod(f"spike_{side}_{i}", arm, A, middle, tip, .7, .69)
            mesh.rod(f"ice_tip_{side}_{i}", arm, T, tip,
                     (tip[0] + sign * .28, tip[1] - .82, tip[2] + .07), .37, .39)


def _wither_pauldron(mesh):
    from costume_shapes import P, T, D, S

    for sign, side in ((-1, "right"), (1, "left")):
        arm = side + "_arm"
        mesh.center(arm, D, sign * .25, -.05, 0, 3.6, 2.38, 4.45)
        for tier in range(3):
            joint = mesh.bone(f"shoulder_plate_{side}_{tier}", arm,
                              (sign * (.22 + tier * .16), -.45 + tier * .8, -.08),
                              (0, 0, sign * (10 + tier * 4)))
            mesh.center(joint, P if tier != 1 else S, sign * .5, 0, 0,
                        4.2 - tier * .27, 1.03, 4.7 - tier * .25)
            mesh.center(joint, T, sign * .6, -.35, -2.24 + tier * .1,
                        3.77 - tier * .3, .42, .5)
        # Broad plates curl upward at the outside corners, as in front/back refs.
        for front, z in (("front", -1.75), ("back", 1.69)):
            start, bend, tip = ((sign * 1.5, -.5, z), (sign * 3.0, -1.6, z + .12),
                                (sign * 3.47, -3.9, z + .28))
            mesh.rod(f"shoulder_horn_base_{side}_{front}", arm, P, start, bend, 1.48, 1.42)
            mesh.rod(f"shoulder_horn_tip_{side}_{front}", arm, T, bend, tip, .91, .91)
        mesh.center(arm, P, sign * .1, 7.4, -.08, 3.16, 4.3, 3.33)
        for row in range(3):
            mesh.center(arm, S if row % 2 else P, sign * .12, 6.2 + row * 1.28,
                        -1.71 - row * .05, 3.22, 1.1, .63)


def _quiver(mesh):
    from costume_shapes import P, T, A, D, S

    # A long, inclined back quiver with visibly icy arrowheads and a real opening.
    root = mesh.bone("quiver", "body", (1.75, 2.0, 4.45), (4, 0, 22))
    mesh.center(root, S, 0, 3.65, 0, 2.63, 9.45, 2.58)
    for x in (-1.25, 1.25):
        mesh.center(root, P, x, 3.7, -.02, .48, 9.45, 2.75)
    for y in (-.8, 3.0, 7.7):
        mesh.center(root, T, 0, y, -.1, 3.13, .68, 3.02)
    mesh.center(root, D, 0, -1.18, -.07, 2.22, .3, 2.05)
    for i in range(4):
        x, z = ((-.65, -.62), (.53, -.4), (-.52, .64), (.58, .67))[i]
        top = -9.5 - (i % 2) * .63
        mesh.center(root, D, x, top + 3.95, z, .3, 8.2, .32)
        mesh.center(root, A, x, top - .15, z, .67, 1.75, .66)
        mesh.center(root, T, x, top - 1.0, z, .38, .57, .37)


def model(style):
    """Return a complete mesh using the original seven player bind joints."""
    from costume_shapes import Shape, C, P, T, A, S

    if style not in STYLES:
        raise ValueError(f"No retained spectral costume for {style}")
    mesh = Shape()
    icy = style == "stray"
    _bind(mesh)
    _skeleton_frame(mesh, icy)
    _skull(mesh, icy)
    _layered_cape(mesh, icy)
    if icy:
        _hood(mesh)
        _ice_pauldron(mesh)
        _quiver(mesh)
        # The single diagonal bow strap leaves the rib-cage silhouette visible.
        mesh.rod("sling_left", "body", P, (3.3, .55, -2.34), (-2.3, 8.35, -2.43), .84, .54)
        mesh.center("body", T, -.6, 6.8, -2.75, 1.38, .69, .43)
    else:
        _wither_pauldron(mesh)
        mesh.center("body", A, 0, 4.18, -2.31, .26, 6.2, .22)
        for sign in (-1, 1):
            mesh.center("body", S, sign * 2.6, 8.45, -.12, 1.3, 1.75, 3.94)
            mesh.center("body", P, sign * 2.6, 8.75, -2.19, 1.13, 1.27, .45)
    return mesh.bones
