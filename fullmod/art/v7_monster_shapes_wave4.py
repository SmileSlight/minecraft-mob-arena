"""Wave four creature rigs, traced against the six original v7 design boards.

Author space is 16 pixels/block with Y down and resting feet at Y=24.
These are visual skeletons only; none of the dimensions changes collision.
Magma has eight independently movable rock layers.  Panda is a true four-leg
bear.  Slime has a solid floating core inside a separate translucent shell.
"""

import math

from costume_shapes import MonsterShape as Shape, C, P, T, A, M, E, D, S


PALETTES = {
    "magma_cube": ("282321", "37302b", "6c5137", "ff7009",
                   "493b31", "ffda43", "151313", "d93d08"),
    "panda": ("e5e3d9", "20241f", "73804a", "af9d71",
              "f4f0e4", "dca04a", "090d0b", "8d7149"),
    "slime": ("8bcd73", "23552b", "73824a", "e2ffbf",
              "69c271", "e6f59e", "000902", "56b95f"),
}

# Inner core, eyes, mouth and the moss stones remain opaque.  Pane and rim
# opacity are distinct so the inner face remains legible through the shell.
ALPHAS = {"slime": {C: 35, M: 105, S: 135, A: 180}}

# Cold forged chain is an attachment, separate from the basalt palette.
EXTRA_MATERIALS = {"magma_cube": {"CHAIN_IRON": "69655f", "CHAIN_EDGE": "969086"}}


def _rounded(mesh, bone, material, center, size, bevel):
    """A full, stepped voxel volume, rather than an intersection of flat skins."""
    x, y, z = center
    w, h, d = size
    mesh.center(bone, material, x, y, z, w, h - 2 * bevel, d - 2 * bevel)
    mesh.center(bone, material, x, y, z, w - 2 * bevel, h, d - 2 * bevel)
    mesh.center(bone, material, x, y, z, w - 2 * bevel, h - 2 * bevel, d)


def _magma_link(mesh, name, parent, center, width, height, rotation=(0, 0, 0)):
    """Four real iron rails leave an open centre, including edge-on links."""
    link = mesh.bone(name, parent, center, rotation)
    rail, depth = .28, .36
    for sign in (-1, 1):
        mesh.center(link, "CHAIN_IRON", sign * (width - rail) / 2, 0, 0,
                    rail, height, depth)
        mesh.center(link, "CHAIN_IRON", 0, sign * (height - rail) / 2, 0,
                    width - 2 * rail, rail, depth)
    # A narrow edge glint does not fill the hole or make a luminous solid bar.
    mesh.center(link, "CHAIN_EDGE", -(width - rail) / 2 - .045, 0, -.195,
                .11, height - .18, .065)
    return link


def _magma_cube():
    mesh = Shape()
    mesh.bone("body", offset=(0, 24, 0))
    core = mesh.bone("core", "body", (0, -13.2, 0))
    mesh.center(core, S, 0, 0, 0, 9.4, 25.5, 9.4)
    mesh.center(core, A, 0, 0, 0, 7.0, 26.0, 7.0)
    mesh.center(core, E, 0, 0, 0, 3.8, 26.15, 3.8)
    # The stack is exactly 25.6 wide/deep and 26.4 high.  The eight slabs
    # are separate direct children, so a spring opens seven real gaps.
    pitch = (26.4 - 2.64) / 7
    for i in range(8):
        layer = mesh.bone(f"layer_{i}", "body", (0, -1.32 - i * pitch, 0))
        mesh.center(layer, C, 0, 0, 0, 25.35, 2.64, 25.35)
        mesh.center(layer, D, 0, 1.15, 0, 25.6, .34, 25.6)
        mesh.center(layer, P, 0, -1.20, 0, 25.05, .24, 25.05)
        if i < 7:
            # A thin lava film travels with each lower slab; the central
            # column still connects the stack when the films pull apart.
            mesh.center(layer, S, 0, -1.56, 0, 24.9, .47, 24.9)
            mesh.center(layer, A, 0, -1.67, 0, 24.2, .36, 24.2)
        # Irregular basalt faces repeat around all four sides, not only
        # the front.  Interruptions in the outlines expose glowing cracks.
        for k in range(4):
            x = -9.45 + 6.30 * k
            stagger = ((k * 5 + i * 3) % 7 - 3) * .055
            for sign in (-1, 1):
                mesh.center(layer, P if (k + i) % 3 == 0 else C,
                            x, stagger, sign * 12.65,
                            5.81 + ((i + k) % 2) * .17, 2.13, .3)
                if (k + i) % 2 == 0:
                    mesh.center(layer, D, x - .7, .30 + stagger, sign * 12.83,
                                .18, .74, .10)
                if (i + k) % 4 == 0:
                    mesh.center(layer, S, x + .85, -.65, sign * 12.84,
                                .21, .46, .11)
            z = -9.45 + k * 6.30
            for sign in (-1, 1):
                mesh.center(layer, P if (k + i) % 4 == 0 else C,
                            sign * 12.66, -stagger, z, .29, 2.10, 5.89)
                if (k + i) % 2 == 1:
                    mesh.center(layer, D, sign * 12.83, -.38, z + .58,
                                .10, .80, .19)
        # Sparse forged corner clamps match the bronze/obsidian reference,
        # while every layer can still articulate without a rigid metal cage.
        if i in (0, 1, 2, 5, 6, 7):
            for sign in (-1, 1):
                x = sign * (10.55 if i < 3 else 9.85)
                mesh.center(layer, M, x, 0, -12.85, .90, 2.42, .42)
                mesh.center(layer, T, x, -.12, -13.08, .42, 1.96, .16)
                mesh.center(layer, D, x, -.12, -13.19, .19, .62, .12)
                mesh.center(layer, T, sign * 12.84, .18, 8.65,
                            .31, 1.95, .75)
                mesh.center(layer, M, x, .13, 12.84, .78, 2.26, .35)
        # Dark chipped ridges stay below the horizontal silhouette.
        for sign in (-1, 1):
            mesh.center(layer, D, sign * 11.85, -.88, sign * 11.2,
                        1.30, .68, 2.6)

    # Angry pixel eyes are part of the fourth slab from the top, never
    # attached to a humanoid head or to the stationary root.
    face = "layer_4"
    for sign in (-1, 1):
        mesh.center(face, D, sign * 4.9, 0, -12.98, 4.4, 2.27, .38)
        mesh.center(face, S, sign * 4.9, .16, -13.19, 3.55, 1.87, .13)
        mesh.center(face, A, sign * 4.9, .24, -13.29, 2.82, 1.39, .12)
        mesh.center(face, E, sign * 4.65, .36, -13.39, 1.65, .98, .13)
        mesh.center(face, C, sign * 3.65, -.78, -13.45, 1.18, .65, .14)
        mesh.center(face, C, sign * 5.95, -.97, -13.45, 1.12, .32, .14)

    # Reference top pendants hang freely from the top slab.  They do not bind
    # the eight spring layers into a rigid cage when the stack opens.
    for label, center, yaw in (("front", (-7.85, -1.25, -13.62), 0),
                               ("side", (-13.62, -1.25, -7.85), 90)):
        hanger = mesh.bone("upper_chain_" + label, "layer_7", center, (0, yaw, 0))
        mesh.center(hanger, "CHAIN_IRON", 0, .10, .54, 1.38, .55, 1.26)
        mesh.center(hanger, "CHAIN_EDGE", 0, -.20, .22, .96, .16, .48)
        for i in range(6):
            _magma_link(mesh, f"upper_chain_{label}_link_{i}", hanger,
                        (0, .65 + i * 1.42, 0), 1.38, 2.02,
                        (0, 58 if i % 2 else 0, 0))

    # The lower forged belt belongs to the second slab only. Alternating
    # face-on/tilted hollow links stay outside the rock and above the sole;
    # no chain spans all eight layer pivots or changes their animation.
    belt = mesh.bone("lower_chain_belt", "layer_1", (0, .95, 0))
    for label, yaw in (("front", 0), ("left", 90), ("back", 180), ("right", 270)):
        side = mesh.bone("lower_chain_" + label, belt, rotation=(0, yaw, 0))
        for i in range(10):
            tangent = -11.475 + i * 2.55
            sag = 1.20 * (1 - (tangent / 11.475) ** 2)
            slope = math.degrees(math.atan(-2.40 * tangent / 11.475 ** 2))
            _magma_link(mesh, f"lower_chain_{label}_link_{i}", side,
                        (tangent, sag, -14.08 if i % 2 else -13.47),
                        2.70, 1.55, (65 if i % 2 else 0, 0, slope))
    for i, (x, z, yaw) in enumerate(((-13.47, -13.47, -45), (13.47, -13.47, 45),
                                     (13.47, 13.47, 135), (-13.47, 13.47, 225))):
        _magma_link(mesh, f"lower_chain_corner_{i}", belt,
                    (x, 0, z), 1.24, 1.55, (0, yaw, 0))
    return mesh.bones


def _panda():
    mesh = Shape()
    # Center of the bear, used for a complete body roll and supine guard.
    mesh.bone("body", offset=(0, 12, 0))
    _rounded(mesh, "body", C, (0, -1.4, 2.15), (21.6, 13.5, 13.5), 1.6)
    # Natural black shoulder mantle leaves the broad white rear and belly.
    _rounded(mesh, "body", P, (0, -.9, -5.9), (21.25, 12.9, 8.0), 1.10)
    _rounded(mesh, "body", M, (0, 2.2, -.2), (15.7, 6.6, 15.7), 1.5)
    # Layered white haunches, rather than a robe/skirt over human hips.
    for sign in (-1, 1):
        _rounded(mesh, "body", C, (sign * 7.2, 1.0, 5.1),
                 (6.2, 9.4, 7.0), 1.15)

    head = mesh.bone("head", "body", (0, -7.3, -4.9))
    for low, high, width, depth in (
            (-6.8, -5.2, 12.8, 8.0), (-5.2, -3.6, 16.2, 10.3),
            (-3.6, 4.5, 17.8, 11.2), (4.5, 6.1, 16.2, 10.4),
            (6.1, 6.8, 13.8, 8.9)):
        mesh.center(head, C, 0, (low + high) / 2, 0,
                    width, high - low, depth)
    # Snowy cheek pads preserve the round, broad muzzle in side view.
    for sign, side in ((1, "left"), (-1, "right")):
        mesh.center(head, M, sign * 7.6, 2.65, -2.50, 2.0, 4.7, 5.1)
        ear = mesh.bone("ear_" + side, head, (sign * 6.25, -5.98, -4.3),
                        (0, 0, sign * 10))
        _rounded(mesh, ear, D, (0, 0, 0), (3.8, 3.4, 2.8), .58)
        mesh.center(ear, P, 0, .12, -1.40, 2.08, 1.85, .23)
        patch = mesh.bone("eye_patch_" + side, head,
                          (sign * 4.3, .20, -5.58), (0, 0, sign * 12))
        _rounded(mesh, patch, P, (0, 0, 0), (3.85, 5.30, .65), .28)
        mesh.center(patch, D, -sign * .30, -.42, -.42, 1.55, 1.75, .25)
        mesh.center(patch, E, -sign * .28, -.39, -.58, .85, 1.02, .13)
        mesh.center(patch, D, -sign * .24, -.33, -.68, .40, .76, .12)
        mesh.center(patch, M, -sign * .40, -.68, -.76, .21, .25, .09)
        mesh.center(head, P, sign * 4.05, -2.83, -5.72, 2.18, .49, .28)
    _rounded(mesh, head, M, (0, 3.30, -6.05), (7.50, 4.65, 3.45), .65)
    mesh.center(head, D, 0, 2.30, -7.90, 3.05, 1.47, .40)
    mesh.center(head, D, 0, 3.06, -7.94, 1.43, .79, .28)
    mesh.center(head, D, 0, 4.10, -7.82, .37, 1.10, .22)
    mesh.center(head, D, -.78, 4.65, -7.73, 1.46, .32, .20)
    mesh.center(head, D, .78, 4.65, -7.73, 1.46, .32, .20)

    # Four full-weight-bearing legs, each with its own shoulder/hip pivot.
    for sign, side in ((1, "left"), (-1, "right")):
        for front, label, z in ((True, "front", -5.5), (False, "hind", 5.5)):
            leg = mesh.bone(f"{label}_{side}_leg", "body",
                            (sign * 6.75, .50 if front else 1.2, z))
            height = 11.5 if front else 10.8
            _rounded(mesh, leg, P, (0, height / 2, 0),
                     (7.3, height, 7.05), .65)
            _rounded(mesh, leg, D, (0, height - 1.62, -.40 if front else 0),
                     (7.65, 3.24, 7.2), .47)
            # Pale blunt claws belong to the paws, not held weapons.
            for j in (-1, 0, 1):
                mesh.center(leg, S, j * 1.77, height - .79,
                            -4.03 if front else -3.63, .89, 1.15, .47)
            if front:
                cuff = mesh.bone("bamboo_cuff_" + side, leg, (0, 7.55, 0))
                _rounded(mesh, cuff, T, (0, 0, 0), (7.75, 2.85, 7.55), .24)
                for j in range(-3, 4):
                    mesh.center(cuff, D, j * .93, 0, -3.80, .13, 2.15, .10)
                for y in (-1.11, 1.11):
                    mesh.center(cuff, A, 0, y, 0, 7.85, .37, 7.65)
            else:
                for j, y in enumerate((6.25, 7.30, 8.32)):
                    mesh.center(leg, A, 0, y, 0, 7.47, .51, 7.21)
                    mesh.rod(f"rope_{side}_{j}", leg, A,
                             (-3.55, y - .45, -3.73),
                             (3.55, y + .48, -3.73), .38, .30)

    tail = mesh.bone("tail", "body", (0, .35, 9.28))
    _rounded(mesh, tail, M, (0, 0, 0), (3.15, 3.5, 1.84), .58)
    sash = mesh.bone("bamboo_sash", "body")
    # The body is a stepped solid, not an ellipsoid: its top reaches Y=-8.15
    # at |X|<=9.2, then the middle flank steps out to |X|=10.8.  Bamboo follows
    # those actual outer surfaces with slight inward overlap and real thickness.
    # It is not hidden beneath the broad white haunch or floating off the fur.
    for i in range(-4, 5):
        x = i * 2.05
        y = -8.43 + (abs(i) / 4) ** 2 * .04
        mesh.center(sash, T, x, y, 3.90, 1.91, .65, 5.65)
        for z in (1.48, 6.25):
            mesh.center(sash, A, x, y - .37, z, 2.05, .22, .39)
    for sign in (-1, 1):
        for j in range(5):
            z = 1.55 + j * 1.12
            # Three joined pieces conform to the top bevel and broad flank.
            mesh.center(sash, T, sign * 9.40, -7.36, z, .50, 1.58, .95)
            mesh.center(sash, T, sign * 10.245, -6.68, z, 2.07, .34, .95)
            mesh.center(sash, T, sign * 11.03, -1.39, z, .50, 10.26, .95)
            mesh.center(sash, D, sign * 11.32, -1.30, z + .38, .10, 9.75, .10)
        for y in (-5.9, 1.55):
            mesh.center(sash, A, sign * 11.38, y, 3.78, .28, .38, 5.55)
        # Bamboo cord necklace follows the shoulder, meeting a bronze disk.
        mesh.rod("necklace_" + str(sign), "body", T,
                 (sign * 7.65, -7.25, -9.95), (sign * 1.35, -.30, -10.30),
                 .64, .70)
    medal = mesh.bone("taiji_medallion", "body", (0, .55, -10.35))
    mesh.center(medal, S, 0, 0, 0, 3.12, 4.5, .75)
    mesh.center(medal, S, 0, 0, 0, 4.23, 3.32, .75)
    mesh.center(medal, D, 0, 0, -.43, 2.72, 3.68, .18)
    mesh.center(medal, D, 0, 0, -.43, 3.45, 2.65, .18)
    mesh.center(medal, M, -.75, -.25, -.57, 1.38, 2.53, .14)
    mesh.center(medal, M, .35, -1.0, -.57, 1.50, 1.18, .14)
    mesh.center(medal, D, -.49, .48, -.68, .78, .90, .11)
    mesh.center(medal, M, .61, .73, -.68, .40, .44, .12)
    mesh.center(medal, D, -.45, -.80, -.69, .39, .43, .12)
    # A few physical bamboo leaves; their motion never creates a bubble.
    for i, (x, y, z, rz) in enumerate(((-9.4, 1.8, 5.5, -29),
                                     (9.4, 2.2, 4.9, 32),
                                     (-8.8, -3.3, 5.6, -48),
                                     (8.8, -4.1, 5.0, 48))):
        leaf = mesh.bone(f"bamboo_leaf_{i}", "body", (x, y, z), (8, 0, rz))
        mesh.center(leaf, T, 0, 0, 0, .46, 4.5, .42)
        mesh.center(leaf, T, .16, .72, -.03, 1.03, 2.95, .30)
        mesh.center(leaf, T, .19, 1.65, -.03, .62, 1.20, .29)
    # Author-space proportions only: longer, taller, narrower bear while the
    # old sole plane Y=24 remains fixed. Every existing joint name survives.
    for name, bone in mesh.bones.items():
        x, y, z = bone["offset"]
        bone["offset"] = (x * .85, 24 + (y - 24) * 1.2 if name == "body" else y * 1.2, z * 2)
        bone["boxes"] = [(mat, x*.85, y*1.2, z*2, w*.85, h*1.2, d*2)
                         for mat, x, y, z, w, h, d in bone["boxes"]]
    # These wraps run horizontally across the hind paws. Re-aim their long
    # local Y axes after the anisotropic morph, rather than lengthening the
    # horizontal rope by the bear's vertical factor and widening one flank.
    rise, run = .93 * 1.2, 7.10 * .85
    for side in ("left", "right"):
        for i in range(3):
            bone = mesh.bones[f"rope_{side}_{i}"]
            length = math.hypot(run, rise)
            bone["rotation"] = (math.degrees(math.acos(rise / length)), 90, 0)
            bone["boxes"] = [(A, -.38, 0, -.18, .76, length, .36)]
    return mesh.bones


def _slime():
    mesh = Shape()
    # The renderer scales the whole root with x=z=1/sqrt(y), and translates
    # its center by 10.8*(1-y), keeping the sole at 24 and volume constant.
    mesh.bone("body", offset=(0, 13.2, 0))
    shell = mesh.bone("shell", "body")
    # Six thin panes plus substantial wet bevels give a complete cube with
    # a genuinely separate inner space.  No limbs, armor or human head.
    for sign in (-1, 1):
        mesh.center(shell, C, 0, 0, sign * 10.59, 20.52, 20.52, .42)
        mesh.center(shell, C, sign * 10.59, 0, 0, .42, 20.52, 20.52)
        mesh.center(shell, C, 0, sign * 10.59, 0, 20.52, .42, 20.52)
    for a in (-1, 1):
        for b in (-1, 1):
            mesh.center(shell, S, a * 10.25, b * 10.25, 0, 1.10, 1.10, 21.6)
            mesh.center(shell, S, a * 10.25, 0, b * 10.25, 1.10, 21.6, 1.10)
            mesh.center(shell, S, 0, a * 10.25, b * 10.25, 21.6, 1.10, 1.10)
    # Broken high-key glints are confined to the wet outer rim.
    for sign in (-1, 1):
        mesh.center(shell, A, sign * 10.38, -4.7, -10.64, .39, 6.4, .22)
        mesh.center(shell, A, sign * 10.38, 7.5, -10.64, .39, 2.5, .22)
        mesh.center(shell, A, sign * 5.4, -10.61, -10.35, 4.6, .21, .38)
        mesh.center(shell, M, sign * 10.62, .9, 5.1, .22, 8.3, .42)
    crown = mesh.bone("crown", shell)
    for i in range(7):
        x = -8.8 + i * 2.88
        mesh.center(crown, M, x, -10.38, -9.93, 1.45, .74, 1.30)
        mesh.center(crown, A, x + .20, -10.72, -10.09, .54, .12, .59)
    # Opaque, floating forest-green cube, clearly visible on all three
    # reference views.  Its front face carries the only expression.
    core = mesh.bone("core", "body", (0, -.45, -.55))
    _rounded(mesh, core, P, (0, 0, 0), (13.2, 13.2, 13.2), .35)
    for ix in range(5):
        for iy in range(5):
            if (ix * 7 + iy * 3) % 4 == 0:
                mesh.center(core, P, -5.05 + ix * 2.5, -5.05 + iy * 2.5,
                            6.62, 1.60, 1.62, .13)
                mesh.center(core, P, 6.62, -5.05 + iy * 2.5,
                            -5.05 + ix * 2.5, .13, 1.62, 1.60)
    for sign in (-1, 1):
        mesh.center(core, D, sign * 3.12, -.70, -6.76, 2.60, 2.80, .24)
    # Slightly crooked small mouth, not a second human face on the shell.
    mesh.center(core, D, -.50, 2.42, -6.73, 1.83, .79, .21)
    mesh.center(core, D, .69, 2.05, -6.73, .76, .83, .21)
    # Suspended, differently sized air bubbles sit outside the solid core.
    bubbles = ((-8.2, -6.7, -8.5, .65), (7.8, -4.8, -8.7, .72),
               (-8.7, 3.8, -8.6, .55), (7.5, 6.9, -8.9, .82),
               (5.4, -8.2, 7.9, .66), (-5.5, 6.4, 8.3, .83),
               (-8.1, -1.3, 5.4, .52), (8.7, 1.7, 3.9, .70),
               (-2.8, -8.9, -3.5, .44), (3.6, 8.6, 1.1, .58))
    for i, (x, y, z, size) in enumerate(bubbles):
        bubble = mesh.bone(f"bubble_{i}", shell, (x, y, z))
        mesh.center(bubble, A, 0, 0, 0, size, size, size)
        mesh.center(bubble, C, .08, .08, -.08, size * .63, size * .63, size * .63)
    moss = mesh.bone("moss", "body")
    # Swamp stones remain a restrained wet bottom fringe, not a pedestal.
    for i in range(17):
        x = -9.8 + i * 1.22
        size = .65 + (i * 7 % 5) * .13
        for sign in (-1, 1):
            mesh.center(moss, T, x, 10.8 - size / 2, sign * 9.63,
                        .89, size, 1.39)
    for sign in (-1, 1):
        for i in range(13):
            z = -8.2 + i * 1.36
            size = .63 + (i * 3 % 4) * .14
            mesh.center(moss, T, sign * 9.72, 10.8 - size / 2, z,
                        1.29, size, .95)
    # Small attached gel drops preserve the cubic footprint and travel
    # with the same volume-conserving deformation as the parent shell.
    for i, (x, z, size) in enumerate(((-8.6, -9.3, .95), (6.8, -9.8, .72),
                                     (9.4, 7.7, .80), (-9.4, 4.8, .65))):
        drop = mesh.bone(f"gel_drop_{i}", "body", (x, 10.45, z))
        mesh.center(drop, S, 0, 0, 0, size, .65, size)
        mesh.center(drop, A, -.15, -.28, -.18, size * .35, .12, size * .34)
    return mesh.bones


def model(style):
    if style == "magma_cube":
        return _magma_cube()
    if style == "panda":
        return _panda()
    if style == "slime":
        return _slime()
    return None
