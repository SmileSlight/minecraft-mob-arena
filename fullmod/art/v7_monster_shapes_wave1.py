"""V7 wave 1: four native monster silhouettes in y-down costume pixels.

Author-space ground is y=24 (16 pixels/block).  The runtime supplies hover;
none of these meshes contains a hidden humanoid or a permanent skill shield.
The original v7 three-view and skill-form JPEGs are the geometric reference.
"""

import math

from costume_shapes import Shape, C, P, T, A, M, E, D, S


# C/P/M are exposed native surfaces; S is the natural/flexible transition;
# T/D are sparse restraints and fittings, and A/E are restrained focal light.
PALETTES = {
    "creeper": ("64823B", "4D692F", "766044", "C77B25", "789448", "F2BD45", "272821", "49372B"),
    "wither": ("282C2D", "393C3B", "58544A", "6EA4B2", "1B2022", "81E3F4", "11171B", "303240"),
    "elder_guardian": ("B4B09A", "999C86", "445F59", "B77A4B", "CDC7AD", "F0803C", "263D3B", "315D58"),
    "ghast": ("D3D1C6", "B9B9B0", "514940", "A75442", "E0DDD2", "F69A50", "292A29", "A3A49F"),
}

# Alpha and emission are cosmetic subtree properties: smoke never makes the
# existing body/cloth translucent, and light is confined to flame/star bones.
EXTRA_MATERIALS = {
    "creeper": {"FUSE_SMOKE": "e1e1da"},
    "wither": {"WITHER_SMOKE": "28292c", "WITHER_SMOKE_WISP": "414147"},
    "ghast": {"GHAST_TIP_SMOKE": "f1f2ec", "GHAST_TIP_HAZE": "dde4df"},
}
BONE_ALPHAS = {
    "creeper": {"fuse_smoke": {"FUSE_SMOKE": 100}},
    "wither": {"smoke_vortex": {"WITHER_SMOKE": 138, "WITHER_SMOKE_WISP": 72}},
    "ghast": {"tentacle_" + str(i) + "_smoke": {"GHAST_TIP_SMOKE": 112, "GHAST_TIP_HAZE": 64}
              for i in range(9)},
}
EMISSIVE_BONES = {
    "creeper": ("fuse_flame",),
    "wither": ("star_core", "star_core_rear"),
}

FORM_INFO = {
    "creeper": {"hover": 0, "features": "four independent short feet; crossed hide harness; single TNT tank and fuse"},
    "wither": {"hover": .50, "features": "three skulls and jaws; open barrel ribs; five-joint spine; torn shoulder shrouds; low smoke vortex and floating broken ribs"},
    "elder_guardian": {"hover": .40, "features": "one eye; exactly twelve radial spikes; three-joint tail and forked fins"},
    "ghast": {"hover": .80, "features": "29.44px cube; exactly nine three-joint tentacles; translucent smoke tips; lifting lids and opening mouth"},
}


def _box(mesh, bone, material, x, y, z, w, h, d):
    """Tile large volumes so every cuboid also fits the legacy 48x24 UV net."""
    nx, ny, nz = (max(1, math.ceil(n / 10)) for n in (w, h, d))
    for ix in range(nx):
        for iy in range(ny):
            for iz in range(nz):
                mesh.add(bone, material, x + w * ix / nx, y + h * iy / ny,
                         z + d * iz / nz, w / nx, h / ny, d / nz)


def _center(mesh, bone, material, x, y, z, w, h, d):
    _box(mesh, bone, material, x - w / 2, y - h / 2, z - d / 2, w, h, d)


def _aim(mesh, name, parent, start, end):
    dx, dy, dz = (b - a for a, b in zip(start, end))
    length = math.sqrt(dx * dx + dy * dy + dz * dz)
    pitch = math.degrees(math.acos(max(-1, min(1, dy / length))))
    yaw = math.degrees(math.atan2(dx, dz))
    mesh.bone(name, parent, start, (round(pitch, 3), round(yaw, 3), 0))
    return length


def _taper(mesh, name, parent, start, end, width, depth, material=P, tip=A, steps=4):
    length = _aim(mesh, name, parent, start, end)
    for i in range(steps):
        shrink = 1 - .78 * i / (steps - 1)
        _center(mesh, name, tip if i == steps - 1 else material,
                0, length * (i + .5) / steps, 0,
                width * shrink, length / steps + .055, depth * shrink)
    return name


def _ring(mesh, bone, material, x, y, z, w, h, d, t=.42):
    """An open rectangular cuff in the X/Z plane, not a solid armour block."""
    _center(mesh, bone, material, x, y, z - d / 2, w, h, t)
    _center(mesh, bone, material, x, y, z + d / 2, w, h, t)
    _center(mesh, bone, material, x - w / 2, y, z, t, h, d)
    _center(mesh, bone, material, x + w / 2, y, z, t, h, d)


def _front_bar(mesh, name, parent, material, start, end, width=.65, depth=.32):
    length = _aim(mesh, name, parent, start, end)
    _center(mesh, name, material, 0, length / 2, 0, width, length, depth)
    return name


def _ground(mesh):
    """Put the actual transformed lowest point at the common y=24 baseline."""
    bottom = -math.inf
    for name, bone in mesh.bones.items():
        chain, parent = [], name
        while parent is not None:
            chain.append(mesh.bones[parent])
            parent = mesh.bones[parent]["parent"]
        for _, xx, yy, zz, w, h, d in bone["boxes"]:
            for x in (xx, xx + w):
                for y in (yy, yy + h):
                    for z in (zz, zz + d):
                        px, py, pz = x, y, z
                        for node in chain:
                            rx, ry, rz = (math.radians(a) for a in node["rotation"])
                            py, pz = py * math.cos(rx) - pz * math.sin(rx), py * math.sin(rx) + pz * math.cos(rx)
                            px, pz = px * math.cos(ry) + pz * math.sin(ry), pz * math.cos(ry) - px * math.sin(ry)
                            px, py = px * math.cos(rz) - py * math.sin(rz), px * math.sin(rz) + py * math.cos(rz)
                            px, py, pz = (a + b for a, b in zip((px, py, pz), node["offset"]))
                        bottom = max(bottom, py)
    x, y, z = mesh.bones["body"]["offset"]
    mesh.bones["body"]["offset"] = (x, round(y + 24 - bottom, 5), z)
    return mesh.bones


def _creeper():
    mesh = Shape()
    mesh.bone("body")
    # The stalk is an uninterrupted organic column, not a human chest/pelvis.
    _box(mesh, "body", C, -4.1, 6.45, -3.35, 8.2, 12.9, 6.7)
    _center(mesh, "body", P, 0, 18.35, .05, 6.4, 2.25, 5.9)
    mesh.bone("head", "body", (0, 2.1, -.05))
    _box(mesh, "head", C, -5.8, -5.3, -5.45, 11.6, 10.6, 10.9)
    # A narrow stepped organic rim keeps the classical flat, hornless cube.
    _center(mesh, "head", M, 0, -5.29, .0, 10.9, .22, 10.2)
    for sign in (-1, 1):
        _center(mesh, "head", P, sign * 5.8, -.2, .15, .14, 9.8, 9.75)
        _center(mesh, "head", D, sign * 2.13, -.85, -5.52, 2.05, 2.15, .22)
        _center(mesh, "head", E, sign * 2.13, -.46, -5.67, .45, .70, .12)
        _center(mesh, "head", A, sign * 2.13, -.15, -5.7, .21, .25, .10)
    # Pixel-perfect creeper mouth: centre notch, two lower fangs, green bottom.
    _center(mesh, "head", D, 0, 1.12, -5.54, 1.77, 2.2, .25)
    _center(mesh, "head", D, 0, 2.1, -5.55, 4.0, 1.76, .27)
    for sign in (-1, 1):
        _center(mesh, "head", D, sign * 1.27, 3.16, -5.55, 1.47, 1.60, .27)

    # Brown leather crosses, two buckles and rope ties leave the green exposed.
    for sign, word in ((-1, "right"), (1, "left")):
        _front_bar(mesh, "harness_" + word, "body", S,
                   (sign * 3.72, 7.6, -3.58), (-sign * 3.72, 16.7, -3.58), .94, .37)
        _center(mesh, "body", S, sign * 4.2, 8.5, .05, .32, .94, 6.9)
        _center(mesh, "body", S, sign * 4.2, 16.5, .05, .32, 1.10, 6.9)
    _center(mesh, "body", S, 0, 17.15, -3.57, 8.55, 1.24, .40)
    for x, y, angle in ((-1.68, 10.6, -40), (1.1, 14.65, 40), (-2.45, 17.15, 0)):
        b = mesh.bone("buckle_" + str(y), "body", (x, y, -3.91), (0, 0, angle))
        _center(mesh, b, T, 0, -.57, 0, 1.45, .24, .20)
        _center(mesh, b, T, 0, .57, 0, 1.45, .24, .20)
        for sign in (-1, 1):
            _center(mesh, b, T, sign * .61, 0, 0, .23, .95, .20)
        _center(mesh, b, T, .05, .0, -.09, .17, 1.12, .17)
    for x in (-3.2, -1.5, .2, 1.9, 3.35):
        _center(mesh, "body", T, x, 17.16, -3.83, .19, .25, .16)

    # Four visibly separate, short block feet; each cuff only covers the ankle.
    for sign, side in ((-1, "right"), (1, "left")):
        for fore, z in (("front", -3.83), ("rear", 3.83)):
            name = "leg_" + fore + "_" + side
            mesh.bone(name, "body", (sign * 3.77, 17.1, z), (0, 0, -sign * 2))
            _center(mesh, name, C, 0, 3.40, 0, 4.3, 6.8, 4.48)
            _center(mesh, name, P, .0, 5.98, -.10, 4.48, 1.12, 4.65)
            _ring(mesh, name, D, 0, 4.55, 0, 4.57, .90, 4.76, .28)
            _center(mesh, name, T, 0, 4.56, -2.54, 1.25, 1.18, .32)
            for clawx in (-1.15, 1.15):
                _center(mesh, name, D, clawx, 5.82, -2.47, .50, 1.64, .46)
            for rx in (-1.8, 1.8):
                _center(mesh, name, T, rx, 4.55, -2.50, .23, .23, .22)

    # One red/ivory wood-framed powder tank.  The existing baker knows these
    # two material names, so this stays distinct from the charged copper tower.
    mesh.bone("powder_tank", "body", (0, 11.72, 5.18), (0, 0, -3))
    _center(mesh, "powder_tank", "LABEL", 0, 0, 0, 3.30, 9.0, 3.30)
    for yy in (-2.87, 2.88):
        _center(mesh, "powder_tank", "TNT", 0, yy, 0, 3.39, 1.30, 3.39)
    for yy in (-4.45, 0, 4.45):
        _ring(mesh, "powder_tank", D, 0, yy, 0, 3.56, .72, 3.56, .37)
        for xx in (-1.25, 1.25):
            _center(mesh, "powder_tank", T, xx, yy, 1.98, .19, .22, .18)
    _center(mesh, "powder_tank", D, 0, -4.99, 0, 2.5, .66, 2.5)
    _center(mesh, "powder_tank", T, 0, -5.45, 0, 1.65, .50, 1.65)
    fuse_tip = (.55, -12.9, 1.17)
    _front_bar(mesh, "fuse", "powder_tank", S, (0, -5.6, 1.05), fuse_tip, .43, .43)
    # A small stepped tongue and separated white puffs match the neutral
    # three-view's burning wick, without particles, fire blocks or hitboxes.
    mesh.bone("fuse_flame", "powder_tank", fuse_tip)
    _center(mesh, "fuse_flame", A, 0, -.50, 0, .82, 1.05, .78)
    _center(mesh, "fuse_flame", A, .14, -1.20, .02, .62, .88, .56)
    _center(mesh, "fuse_flame", A, .28, -1.82, .04, .35, .72, .33)
    _center(mesh, "fuse_flame", E, -.06, -.54, -.08, .43, .87, .75)
    _center(mesh, "fuse_flame", E, .08, -1.10, -.04, .31, .68, .54)
    mesh.bone("fuse_smoke", "powder_tank", fuse_tip)
    for i in range(6):
        name = "fuse_smoke_" + str(i)
        side = -1 if i % 2 else 1
        mesh.bone(name, "fuse_smoke", (side * (.09 + i * .025), -2.55 - i * .85, .04 * i))
        size = .42 + (i % 3) * .11
        _center(mesh, name, "FUSE_SMOKE", 0, 0, 0, size, size, size)
        _center(mesh, name, "FUSE_SMOKE", side * .17, -.14, .10, size * .72, size * .68, size * .72)
    _center(mesh, "body", S, 0, 8.35, 3.68, 7.95, .92, .54)
    _center(mesh, "body", S, 0, 16.45, 3.68, 7.95, 1.05, .54)
    return _ground(mesh)


def _skull(mesh, name, parent, offset, scale=1, crown=False):
    mesh.bone(name, parent, offset)
    def b(material, x, y, z, w, h, d):
        _center(mesh, name, material, x * scale, y * scale, z * scale,
                w * scale, h * scale, d * scale)
    # Stepped vault and cheekbones, with genuine openings between the teeth.
    b(C, 0, -1.55, .2, 8.4, 4.9, 7.15)
    b(P, 0, -3.80, .25, 6.7, 1.1, 6.1)
    b(C, 0, .75, .5, 6.65, 2.2, 6.15)
    b(P, -3.32, .35, -2.78, 1.75, 2.8, 1.45)
    b(P, 3.32, .35, -2.78, 1.75, 2.8, 1.45)
    for sign in (-1, 1):
        b(D, sign * 2.10, -.65, -3.48, 2.45, 2.1, .45)
        b(E, sign * 2.10, -.67, -3.77, 1.08, 1.04, .19)
        b(A, sign * 2.10, -.67, -3.9, .50, .52, .13)
        b(P, sign * 1.97, -2.04, -3.39, 2.72, .66, .76)
    b(D, 0, .56, -3.30, .94, 1.50, .65)
    b(D, 0, 2.03, -2.98, 4.9, 1.72, .72)
    for xx in (-1.92, -1.12, -.32, .48, 1.28, 2.08):
        b(T, xx, 1.57, -3.43, .39, .76, .46)
    jaw = name.replace("head", "jaw", 1)
    mesh.bone(name.replace("head", "mouth_origin", 1), name,
              (0, 2.03 * scale, -3.72 * scale))
    mesh.bone(jaw, name, (0, 2.15 * scale, .70 * scale))
    _center(mesh, jaw, C, 0, .85 * scale, -.80 * scale, 5.4 * scale, 1.27 * scale, 5.4 * scale)
    for xx in (-1.94, -1.16, -.38, .4, 1.18, 1.96):
        _center(mesh, jaw, T, xx * scale, .12 * scale, -3.35 * scale, .36 * scale, .68 * scale, .43 * scale)
    if crown:
        _ring(mesh, name, D, 0, -4.11, .22, 8.62, .88, 7.30, .53)
        for sign in (-1, 1):
            for zz in (-2.7, 2.7):
                _taper(mesh, name + "_crown_" + str(sign) + "_" + str(zz), name,
                       (sign * 3.74, -4.46, zz), (sign * 4.03, -7.35, zz), .91, .91, D, T, 4)
        _taper(mesh, "crown_front", name, (0, -4.45, -3.35), (0, -8.05, -3.38), .95, .90, D, T, 5)
        _center(mesh, name, T, 0, -4.20, -3.67, 1.07, .75, .44)


def _wither():
    mesh = Shape()
    mesh.bone("body")
    # Massive scapular beam is exposed charred bone rather than iron armour.
    _center(mesh, "body", C, 0, .35, .75, 29.6, 3.0, 6.5)
    _center(mesh, "body", P, 0, -1.15, .65, 21.2, 1.25, 5.45)
    for sign, side in ((-1, "right"), (1, "left")):
        _center(mesh, "body", C, sign * 13.65, .15, .75, 5.0, 4.1, 7.2)
        for k in range(3):
            _taper(mesh, "scapula_" + side + str(k), "body",
                   (sign * (10.0 + k * 2.15), -1.28 + k * .55, 1.05),
                   (sign * (11.0 + k * 2.35), -3.8 + k * .2, 1.4),
                   1.45, 1.7, C, P, 3)
    _skull(mesh, "head", "body", (0, -9.25, -.25), 1.03, True)
    _skull(mesh, "head_left", "body", (12.1, -3.9, .4), .86)
    _skull(mesh, "head_right", "body", (-12.1, -3.9, .4), .86)
    for xx in (-12.1, 0, 12.1):
        _center(mesh, "body", C, xx, -1.85 if xx else -4.05, .85,
                3.8 if xx else 4.4, 4.3 if xx else 5.0, 3.9)

    # Open barrel ribcage.  The thin spinal column leaves large shadow gaps.
    _center(mesh, "body", C, 0, 6.3, 2.88, 3.36, 10.4, 2.44)
    for i, (yy, width, depth) in enumerate(((2.62, 15.84, 8.32), (4.54, 14.4, 9.6),
                                          (6.54, 12.72, 10.16), (8.54, 10.4, 9.6),
                                          (10.38, 8.0, 8.24), (11.94, 4.8, 6.16))):
        # Each side has a sloped front rib, a side turn, and the rear arch.
        for sign, side in ((-1, "right"), (1, "left")):
            rib = mesh.bone(f"rib_{i}_{side}", "body", (0, yy, 0), (0, 0, sign * (5 + i * 1.2)))
            _center(mesh, rib, P, sign * width * .255, .20, -depth / 2,
                    width * .48, .944, 1.224)
            _center(mesh, rib, C, sign * width * .48, .05, -.05, 1.192, 1.20, depth)
            _center(mesh, rib, C, sign * width * .255, 0, depth / 2,
                    width * .48, 1.0, 1.24)
            # Sparse weathered caps, never a continuous enclosing chest plate.
            _center(mesh, rib, T, sign * width * .35, -.20, -depth / 2 - .376, 1.64, .184, .352)
    _center(mesh, "body", C, 0, 7.46, -4.672, 1.0, 9.28, 1.096)
    mesh.bone("star_core", "body", (0, 6.86, -5.04), (0, 0, 45))
    _center(mesh, "star_core", E, 0, 0, 0, 2.6, 2.6, 1.72)
    _center(mesh, "star_core", A, 0, 0, -.68, 3.4, .816, .60)
    _center(mesh, "star_core", E, 0, 0, -.68, .816, 3.4, .608)
    # The concept shows the same blue star through the rear ribcage.  Its
    # outward star points face +Z, instead of being buried on the front face.
    mesh.bone("star_core_rear", "body", (0, 6.86, 5.04), (0, 0, 45))
    _center(mesh, "star_core_rear", E, 0, 0, 0, 2.6, 2.6, 1.72)
    _center(mesh, "star_core_rear", A, 0, 0, .68, 3.4, .816, .60)
    _center(mesh, "star_core_rear", E, 0, 0, .68, .816, 3.4, .608)

    # Cloth hangs from the shoulder sockets, not from phantom human arms.
    for sign, side in ((-1, "right"), (1, "left")):
        shroud = mesh.bone("shroud_" + side, "body", (sign * 12.3, .45, 2.85), (0, 0, sign * -5))
        for k in range(5):
            xx = sign * (-3.1 + k * 1.5)
            length = (13.0, 16.8, 15.3, 18.1, 12.9)[k]
            _center(mesh, shroud, S, xx, length / 2, .2 + .28 * (k % 2), 1.65, length, .64)
            _center(mesh, shroud, D, xx, 2.0 + k * .45, -.21, 1.67, .55, .20)
            _center(mesh, shroud, S, xx + sign * .22, length + .6, .15, .53, 1.9, .48)
        for i in range(4):
            _center(mesh, "body", T, sign * (9.2 + i * 1.6), 1.5 + i * .6, -2.9,
                    1.0, 1.18, .57)

    # U chain, made of open links so the ribcage remains visually legible.
    for sign, side in ((-1, "right"), (1, "left")):
        chain = mesh.bone("chain_" + side, "body", (sign * 10.1, 2.5, .85))
        for i in range(7):
            xx, yy = sign * (1.0 - .70 * i), i * 1.76
            for ox, oy, ww, hh in ((-.48, 0, .22, 1.40), (.48, 0, .22, 1.40),
                                    (0, -.64, 1.06, .22), (0, .64, 1.06, .22)):
                _center(mesh, chain, T, xx + ox, yy + oy, -2.0 + .20 * (i % 2), ww, hh, .32)

    # Five articulated vertebrae taper to a curled, clearly non-leg ending.
    parent = "body"
    offsets = ((0, 13.2, 1.1), (0, 2.8, .25), (0, 2.6, .2), (0, 2.15, -.1), (0, 1.55, -.1))
    for i, (off, width) in enumerate(zip(offsets, (6.9, 5.65, 4.4, 3.1, 1.9))):
        name = "tail_" + str(i)
        mesh.bone(name, parent, off, (4 + i * 5, 0, -3 - i * 4))
        _center(mesh, name, C, 0, 1.1, 0, width, 2.30, width * .74)
        _center(mesh, name, P, 0, .12, 0, width + .65, .62, width * .83)
        _center(mesh, name, M, 0, 2.15, 0, width * .68, .65, width * .63)
        for sign in (-1, 1):
            _center(mesh, name, C, sign * width * .54, .62, .75, 1.10, .80, 1.70)
        parent = name

    # A low open smoke vortex surrounds the spine end.  Every puff remains
    # above the original tail bottom, so _ground preserves the old body root.
    # Alpha belongs only to this cosmetic subtree; bone/cloth stay opaque.
    smoke = mesh.bone("smoke_vortex", "body", (0, 20.25, .6))
    for i in range(24):
        angle = i * math.tau / 24
        x, z = 14.5 * math.cos(angle), 9.0 * math.sin(angle)
        y = .7 * math.sin(angle * 2) + .35 * math.sin(angle * 5)
        _center(mesh, smoke, "WITHER_SMOKE", x, y, z, 3.65, 1.9, 3.4)
        _center(mesh, smoke, "WITHER_SMOKE", x + .25, y - .65, z + .2, 2.9, 1.7, 2.8)
        _center(mesh, smoke, "WITHER_SMOKE_WISP", x - .3, y - 1.05, z - .25, 2.4, 1.5, 2.3)
    for i, angle in enumerate((.2, .95, 2.6, 3.5, 4.45, 5.6)):
        root_x, root_z = round(14.0 * math.cos(angle), 3), round(9.0 * math.sin(angle), 3)
        wisp = mesh.bone("smoke_wisp_" + str(i), smoke, (root_x, 0, root_z))
        for j in range(4):
            curl = angle + .12 * j
            radius = 14.0 + .35 * math.sin(i + j)
            size = 2.15 - .28 * j
            _center(mesh, wisp, "WITHER_SMOKE" if j < 2 else "WITHER_SMOKE_WISP",
                    radius * math.cos(curl) - root_x, -.55 - j * 1.5,
                    9.0 * math.sin(curl) - root_z, size, size * 1.08, size)

    # Eight separate broken rib pieces float within/above the ring, never
    # real entities or a second set of limbs.  Their open curved profile is
    # distinct from the softer translucent charcoal puffs around them.
    debris = mesh.bone("floating_bones", "body")
    for i in range(8):
        angle = i * math.tau / 8 + .18
        radius = 11.6 + (i % 2) * 2.0
        fragment = mesh.bone("bone_fragment_" + str(i), debris,
                             (radius * math.cos(angle), 15.9 + (i % 3) * 1.6,
                              7.8 * math.sin(angle)),
                             (18 + (i % 3) * 13, i * 23, -38 + i * 11))
        for j in range(3):
            _center(mesh, fragment, P if j != 1 else C, .20 * (j - 1) ** 2,
                    (j - 1) * .92, 0, 1.16 if j != 1 else .88, 1.16, .94)
    return _ground(mesh)


def _elder_guardian():
    mesh = Shape()
    mesh.bone("body")
    # Weathered chalky prismarine fish, 1.5-block core with rounded step edges.
    _box(mesh, "body", C, -11.5, -13.9, -11.0, 23.0, 23.0, 22.0)
    _center(mesh, "body", M, 0, -14.08, 0, 21.3, .40, 20.3)
    _center(mesh, "body", P, 0, 9.02, .1, 20.9, .55, 19.9)
    for sign in (-1, 1):
        _center(mesh, "body", M, sign * 11.5, -2.6, 0, .47, 20.9, 19.8)
        _center(mesh, "body", P, sign * 10.72, -2.3, -11.14, .7, 20.8, .44)
        for i in range(5):
            _center(mesh, "body", P, sign * (7.7 + (i % 2) * 1.15), -11.4 + i * 3.95,
                    -11.25, .53, 1.6 + (i % 2) * .4, .40)
    # A solid convex almond: the sclera has depth in both X and Y rather than
    # seven coplanar white bars.  Each voxel column shares an overlapping rear
    # volume, and the iris follows the same surface instead of sinking into it.
    mesh.bone("eye", "body", (0, -2.75, -11.18))
    eye_rows = ((-4.45, 9.3, 1.80), (-3.20, 13.3, 1.80),
                (-1.55, 15.5, 1.80), (.20, 16.2, 1.85),
                (1.95, 14.8, 1.80), (3.55, 11.6, 1.75),
                (4.75, 7.3, 1.45))

    def eye_front(x, y):
        radial = max(0, 1 - (x / 8.35) ** 2 - (y / 5.65) ** 2)
        return -.68 - 2.35 * math.sqrt(radial)

    for yy, ww, hh in eye_rows:
        _center(mesh, "eye", D, 0, yy, -.12, ww + 1.7, hh + .12, .65)
        column = ww / 7
        for i in range(7):
            xx = -ww / 2 + column * (i + .5)
            front, back = eye_front(xx, yy), -.28
            _center(mesh, "eye", M, xx, yy, (front + back) / 2,
                    column + .045, hh, back - front)
        # The tall slit is also stepped over the eye's depth profile.  Small
        # overlaps seal its row seams while keeping one unbroken pupil.
        for material, width, low, high, projection, depth in (
                (A, 3.58, -4.625, 4.825, .18, .38),
                (E, 1.93, -4.00, 4.20, .31, .26),
                (D, .87, -4.375, 4.575, .41, .23)):
            top, bottom = max(yy - hh / 2, low), min(yy + hh / 2, high)
            if bottom > top:
                front = eye_front(0, yy) - projection
                _center(mesh, "eye", material, 0, (top + bottom) / 2,
                        front + depth / 2, width, bottom - top, depth)
    _center(mesh, "eye", E, -.92, -1.6, eye_front(0, -1.55) - .355,
            .42, 1.4, .16)
    for sign, word in ((-1, "right"), (1, "left")):
        brow = mesh.bone("brow_" + word, "body", (0, -2.75, -11.9))
        for i in range(5):
            xx = sign * (1.75 + i * 1.45)
            _center(mesh, brow, T, xx, -6.4 + i * .67, -.12, 2.05, 1.88, 1.23)
            _center(mesh, brow, S, xx, 5.65 - i * .45, -.05, 2.05, 1.10, 1.01)
            if i < 4:
                _center(mesh, brow, A, xx, -6.85 + i * .67, -.82, .35, .27, .23)

    # Twelve only: the eight oblique corner spines plus four middle spines.
    starts, ends = [], []
    for xx in (-1, 1):
        for yy in (-1, 1):
            for zz in (-1, 1):
                starts.append((xx * 9.20, -2.4 + yy * 9.05, zz * 8.55))
                ends.append((xx * 17.7, -2.4 + yy * 15.6, zz * 14.8))
    starts += [(-11.0, -2.4, 0), (11.0, -2.4, 0), (0, -13.5, 0), (0, 8.5, 0)]
    ends += [(-18.8, -2.4, 0), (18.8, -2.4, 0), (0, -18.0, 0), (0, 13.2, 0)]
    for i, (start, end) in enumerate(zip(starts, ends)):
        name = _taper(mesh, f"spike_{i:02}", "body", start, end, 3.45, 3.35, T, A, 5)
        _center(mesh, name, D, 0, .42, 0, 3.70, .65, 3.60)
        _center(mesh, name, A, -.91, 1.45, -.98, .37, .60, .37)

    # Patchy algae drape from the belly; not a uniform skirt hiding the fish.
    for sign, side in ((-1, "right"), (1, "left")):
        weeds = mesh.bone("weed_" + side, "body", (sign * 7.5, 8.55, -4.9))
        for i in range(5):
            length = (3.4, 5.1, 2.6, 4.4, 3.0)[i]
            _center(mesh, weeds, S, sign * (-2.25 + i * 1.12), length / 2,
                    i * 2.2, .54 + .14 * (i % 2), length, .64)
        fin = mesh.bone("fin_" + side, "body", (sign * 11.25, 4.1, 4.55), (0, 0, -sign * 28))
        for i in range(3):
            _center(mesh, fin, S, sign * (1.2 + i * .6), i * 1.0, i * .7,
                    3.6 - i * .70, .54, 4.2 - i * .8)
    # The reference's ragged algae fringe attaches to the actual front lip.
    # Keep the older belly strands too: moving them all forward would leave
    # the fish's sides bare.  Uneven clumps and open gaps avoid a rigid skirt.
    front_weeds = mesh.bone("weed_front", "body", (0, 8.65, -11.12))
    for i, (xx, length, width) in enumerate((
            (-9.7, 2.7, .56), (-8.1, 4.3, .62), (-6.7, 3.2, .50),
            (-4.5, 5.0, .64), (-3.2, 3.6, .52), (-1.8, 4.6, .58),
            (.5, 3.1, .54), (2.0, 5.2, .62), (3.4, 4.0, .50),
            (5.7, 2.8, .60), (7.1, 4.8, .58), (8.5, 3.5, .50),
            (9.8, 2.6, .54))):
        depth = .53 + .07 * (i % 3)
        lean = (-.17, .10, .21, -.08)[i % 4]
        _center(mesh, front_weeds, S, xx, length * .28 - .12,
                .03 * (i % 3), width, length * .62 + .20, depth)
        _center(mesh, front_weeds, S, xx + lean, length * .77 - .10,
                -.08 + .06 * (i % 2), width * .68, length * .48 + .12, depth * .72)
        if i % 3 != 2:
            _center(mesh, front_weeds, S, xx + (-.29 if i % 2 else .30),
                    length * .54, -.11, width + .45, .33, depth * .80)
    for i in range(12):
        sign = -1 if i % 2 else 1
        _center(mesh, "body", M, sign * (7.0 + i % 3 * 1.0), 5.8 - i % 5 * 3.7,
                -11.45, .35 + .13 * (i % 2), .42, .42)

    # Three articulated tapering tail lobes, bronze collars, and forked fins.
    for i, (parent, off, rotation, ww, length) in enumerate((
            ("body", (0, 4.0, 10.35), (62, 0, 0), 8.8, 9.7),
            ("tail_0", (0, 8.65, 0), (10, 0, 0), 6.8, 8.3),
            ("tail_1", (0, 7.6, 0), (-8, 0, 0), 4.9, 7.3))):
        name = "tail_" + str(i)
        mesh.bone(name, parent, off, rotation)
        _center(mesh, name, C, 0, length / 2, 0, ww, length, ww * .72)
        _center(mesh, name, M, 0, 1.1, -.1, ww + .50, 2.1, ww * .77)
        _ring(mesh, name, T, 0, length * .72, 0, ww + .25, .75, ww * .75, .32)
        for sign in (-1, 1):
            _center(mesh, name, S, sign * ww * .4, length * .6, .3, .62, 3.3, ww * .6)
    for sign, side in ((-1, "right"), (1, "left")):
        name = "tail_fin_" + side
        _taper(mesh, name, "tail_2", (0, 6.8, 0), (sign * 8.3, 13.0, .3), 3.4, 1.4, T, A, 5)
        _center(mesh, name, S, -.2, 2.0, .0, 3.1, 3.9, 1.7)
    return _ground(mesh)


def _ghast():
    mesh = Shape()
    mesh.bone("body")
    # 2.3-block cube, not a head on a robe. Small joints stay below the cube.
    _box(mesh, "body", C, -18.4, -30.4, -18.4, 36.8, 36.8, 36.8)
    _center(mesh, "body", M, 0, -30.43, 0, 35.3, .28, 35.3)
    for sign in (-1, 1):
        _center(mesh, "body", P, sign * 18.48, -12.4, 0, .18, 35.1, 35.2)
    # Sparse crumbling lower edge, plaster chips, and weathered rear fissures.
    for i in range(15):
        xx = -16.9 + i * 2.42
        yy = 6.0 + (i % 4) * .34
        _center(mesh, "body", P if i % 3 == 0 else C, xx, yy, -17.9,
                1.4 + (i % 2) * .55, 1.25 + (i % 3) * .4, 1.4)
    for x, y, z, w, h in ((-7.3, -21, 18.49, .5, 7.0), (-4.9, -16, 18.49, 4.1, .5),
                           (-2.6, -11.6, 18.49, .48, 8.2), (5.6, -6.1, 18.49, .45, 6.8),
                           (3.6, -9.5, 18.49, 4.2, .47)):
        _center(mesh, "body", S, x, y, z, w, h, .22)
    # Side gills are shallow breathing slots; they do not turn into armour.
    for sign, side in ((-1, "right"), (1, "left")):
        gill = mesh.bone("gill_" + side, "body", (sign * 18.58, -14.9, -3.0))
        for i in range(6):
            ww = 5.7 + (2 - abs(2.5 - i)) * .65
            _center(mesh, gill, S, 0, -5.0 + i * 1.84, 0, .21, .58, ww)
            _center(mesh, gill, M, sign * .05, -4.44 + i * 1.84, 0, .25, .38, ww + .3)
    # A face root permits subtle compression independently of the big cube.
    mesh.bone("head", "body")
    for sign, side in ((-1, "right"), (1, "left")):
        xx = sign * 7.80
        mesh.bone("eye_" + side, "head", (xx, -13.55, -18.57))
        _center(mesh, "eye_" + side, D, 0, 0, 0, 7.6, 4.4, .27)
        _center(mesh, "eye_" + side, A, 0, .16, -.19, 5.7, 2.8, .18)
        _center(mesh, "eye_" + side, E, -sign * .28, .45, -.32, 2.3, 1.85, .10)
        # Solid plaster lids cover angry eyes at rest, then lift during casts.
        lid = mesh.bone("lid_" + side, "head", (xx, -15.9, -18.95))
        _center(mesh, lid, C, 0, 2.12, 0, 7.95, 4.35, .48)
        for i in range(5):
            px = sign * (-3.15 + i * 1.53)
            py = 3.30 + (.38, .76, .82, .4, -.25)[i]
            _center(mesh, lid, D, px, py, -.31, 1.72, .71, .22)
            _center(mesh, lid, S, px, py + .58, -.16, 1.64, .43, .18)
        # Irregular tears remain charcoal gray rather than glowing eye bands.
        for i in range(3):
            _center(mesh, "head", S if i != 1 else P, xx + sign * (i - 1) * 1.25,
                    -7.65 + (i % 2) * .4, -18.57, .49 + i * .16, 6.6 - i * 1.2, .22)

    # Idle downward mouth; a lower jaw hinge reveals the burning cast opening.
    mesh.bone("mouth", "head", (0, -5.50, -18.58))
    for yy, ww in ((-2.9, 2.5), (-1.65, 4.5), (-.4, 6.5), (.85, 8.5), (2.1, 8.9)):
        _center(mesh, "mouth", D, 0, yy, -.04, ww, 1.32, .26)
    _center(mesh, "mouth", A, 0, .15, -.21, 5.2, 3.5, .15)
    _center(mesh, "mouth", E, 0, .3, -.31, 2.5, 2.6, .10)
    mesh.bone("mouth_cover", "mouth", (0, 2.6, -.50))
    _center(mesh, "mouth_cover", C, 0, -2.0, 0, 9.0, 8.2, .40)
    for sign in (-1, 1):
        _front_bar(mesh, "mouth_frown_" + str(sign), "mouth_cover", D,
                   (0, -4.37, -.31), (sign * 4.2, -1.2, -.31), 1.18, .23)

    # Worn corner brackets only occupy the top corners of the pale body.
    for sx in (-1, 1):
        for sz in (-1, 1):
            corner = mesh.bone(f"corner_{sx}_{sz}", "body", (sx * 18.05, -30.1, sz * 18.05))
            _center(mesh, corner, T, -sx * 2.0, -.12, -sz * 1.1, 4.7, .65, 2.9)
            for i in range(4):
                _center(mesh, corner, T, -sx * .24, 1.0 + i * 1.1, -sz * (.2 + i * .38),
                        .74, 1.55, 4.0 - i * .85)
                _center(mesh, corner, D, -sx * (1.1 + i * .36), 1.0 + i * 1.1, -sz * .24,
                        3.5 - i * .72, 1.55, .68)
            _center(mesh, corner, P, -sx * .57, 1.1, -sz * .57, .40, .43, .42)

    # Exactly 3x3 hanging tentacles.  Three joints make asynchronous travelling
    # waves and the violent R splay possible without translating the whole cube.
    for row in range(3):
        for col in range(3):
            i = row * 3 + col
            name = "tentacle_" + str(i)
            xx, zz = (col - 1) * 11.3, (row - 1) * 11.3
            l0 = 6.4 + (i % 3) * .25
            l1 = 5.1 + ((i + 1) % 3) * .26
            l2 = 5.75 + ((i + 2) % 3) * .30
            mesh.bone(name, "body", (xx, 5.9, zz), ((row - 1) * 4, 0, (1 - col) * 5))
            _center(mesh, name, C, 0, l0 / 2, 0, 4.35, l0, 4.35)
            _ring(mesh, name, P, 0, 2.8, 0, 4.38, .34, 4.38, .15)
            mid = name + "_mid"
            mesh.bone(mid, name, (0, l0 - .17, 0), (7 + (i % 2) * 4, 0, (col - 1) * 7))
            _center(mesh, mid, M, 0, l1 / 2, 0, 3.35, l1, 3.35)
            _ring(mesh, mid, P, 0, 2.25, 0, 3.38, .32, 3.38, .14)
            tip = name + "_tip"
            mesh.bone(tip, mid, (0, l1 - .15, 0), (12 - row * 4, 0, (col - 1) * 10))
            for j in range(3):
                _center(mesh, tip, M if j < 2 else S, 0, l2 * (j + .5) / 3, 0,
                        2.55 - j * .70, l2 / 3 + .05, 2.55 - j * .70)
            if i in (0, 4, 8):
                _ring(mesh, mid, T, 0, 1.35, 0, 3.77, 1.02, 3.77, .33)
                for sx in (-1, 1):
                    _center(mesh, mid, D, sx * 1.55, 1.4, -2.07, .32, .30, .20)
    # A broken open chain on the left flank; it sways as its own appendage.
    chain = mesh.bone("chain_left", "body", (-17.6, 4.2, -8.8), (0, 0, -14))
    for i in range(8):
        yy = i * 1.30
        xx = .10 * i * i
        for ox, oy, ww, hh in ((-.41, 0, .20, 1.12), (.41, 0, .20, 1.12),
                                (0, -.51, .91, .20), (0, .51, .91, .20)):
            _center(mesh, chain, D, xx + ox, yy + oy, .18 * (i % 2), ww, hh, .26)
    # Preserve the solid cube/tentacle ground anchor before adding decorative
    # mist.  Its real extended bounds are still computed by monster_metadata.
    _ground(mesh)
    for i in range(9):
        l2 = 5.75 + ((i + 2) % 3) * .30
        smoke = mesh.bone("tentacle_" + str(i) + "_smoke", "tentacle_" + str(i) + "_tip",
                          (0, l2 - .10, 0))
        for j, size in enumerate((1.05, .82, .60, .38)):
            _center(mesh, smoke, "GHAST_TIP_SMOKE" if j < 2 else "GHAST_TIP_HAZE",
                    .20 * math.sin(i * .7 + j * .9), .18 + j * .66,
                    .18 * math.cos(i * .9 + j * .7), size, size, size)
        for j in range(2):
            _center(mesh, smoke, "GHAST_TIP_HAZE", (-1 if i % 2 else 1) * (.57 + j * .12),
                    .76 + j * .82, .35 * math.sin(i + j),
                    .52 - j * .13, .52 - j * .13, .52 - j * .13)
    # Uniform visual-only reduction around the old Y=24 tentacle anchor.
    # Hover, projectile recipes and all combat radii belong to other systems.
    for name, bone in mesh.bones.items():
        x, y, z = bone["offset"]
        bone["offset"] = (x * .8, 24 + (y - 24) * .8 if name == "body" else y * .8, z * .8)
        bone["boxes"] = [(mat, *(value * .8 for value in values))
                         for mat, *values in bone["boxes"]]
    return mesh.bones


def model(style):
    """Return a native monster bone graph, or None for another author's style."""
    factory = {"creeper": _creeper, "wither": _wither,
               "elder_guardian": _elder_guardian, "ghast": _ghast}.get(style)
    return factory() if factory else None
