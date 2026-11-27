"""Cuboid studio meshes from the roster's front, side and rear design boards."""

import importlib
import math


MATERIALS = ("CLOTH", "PLATE", "TRIM", "ACCENT", "MASK", "EYE", "DARK", "SECONDARY")
C, P, T, A, M, E, D, S = MATERIALS
SIDES = ((-1, "right"), (1, "left"))

# These authors replace only the retained humanoids/mounts that were found to
# lose large silhouette features in actual fixed-camera screenshots. Imports
# stay lazy: each module may use Shape locally without a circular import.
RETAINED_AUTHORS = {
    "drowned": "retained_drowned_shapes",
    "zombie": "retained_zombie_shapes",
    "skeleton_horse_rider": "retained_horse_shapes",
    "skeleton_horse_mount": "retained_horse_shapes",
    "spider_jockey": "retained_spider_jockey_shapes",
    "spider_mount": "retained_spider_jockey_shapes",
    "stray": "retained_spectral_shapes",
    "wither_skeleton": "retained_spectral_shapes",
    "warden": "retained_sculk_piglin_shapes",
    "zombified_piglin": "retained_sculk_piglin_shapes",
    "piglin": "retained_piglin_shapes",
    "piglin_brute": "retained_piglin_shapes",
    "enderman": "retained_giant_void_shapes",
    "iron_golem": "retained_giant_void_shapes",
    "mutant_zombie": "retained_giant_void_shapes",
}


def retained_author(style):
    name = RETAINED_AUTHORS.get(style)
    return importlib.import_module(name) if name else None


def retained_palette(style, fallback):
    """Keep reference-derived palette choices beside the corresponding author."""
    author = retained_author(style)
    palette = getattr(author, "PALETTES", {}).get(style, fallback)
    if len(palette) != len(MATERIALS) or any(
            not isinstance(color, str) or len(color) != 6
            or any(character not in "0123456789abcdefABCDEF" for character in color)
            for color in palette):
        raise ValueError(f"Invalid retained costume palette for {style}")
    return palette


def retained_materials(style):
    """Optional named colors remain scoped to one retained costume author."""
    author = retained_author(style)
    materials = getattr(author, "EXTRA_MATERIALS", {}).get(style, {})
    if not isinstance(materials, dict) or any(
            not isinstance(name, str) or not name or name in MATERIALS
            or not isinstance(color, str) or len(color) != 6
            or any(character not in "0123456789abcdefABCDEF" for character in color)
            for name, color in materials.items()):
        raise ValueError(f"Invalid retained extra materials for {style}")
    return materials


class Shape:
    def __init__(self, uv_bounds=(48, 24)):
        self.bones = {}
        self.uv_bounds = uv_bounds

    def bone(self, name, parent=None, offset=(0, 0, 0), rotation=(0, 0, 0)):
        self.bones[name] = {"parent": parent, "offset": offset, "rotation": rotation, "boxes": []}
        return name

    def add(self, bone, material, x, y, z, w, h, d):
        if min(w, h, d) <= 0 or 2 * (w + d) > self.uv_bounds[0] or h + d > self.uv_bounds[1]:
            raise ValueError(f"Invalid UV bounds on {bone}: {w}, {h}, {d}")
        self.bones[bone]["boxes"].append((material, *(round(v, 3) for v in (x, y, z, w, h, d))))

    def center(self, bone, material, x, y, z, w, h, d):
        self.add(bone, material, x - w / 2, y - h / 2, z - d / 2, w, h, d)

    def rod(self, name, parent, material, start, end, width, depth):
        x, y, z = (b - a for a, b in zip(start, end))
        length = math.sqrt(x * x + y * y + z * z)
        pitch = math.degrees(math.acos(max(-1, min(1, y / length))))
        yaw = math.degrees(math.atan2(x, z))
        joint = self.bone(name, parent, start, (round(pitch, 3), round(yaw, 3), 0))
        self.add(joint, material, -width / 2, 0, -depth / 2, width, length, depth)
        return joint


class MonsterShape(Shape):
    """Wide creature bodies use the same 160px row atlas without humanoid limits."""
    def __init__(self):
        super().__init__((152, 128))


def humanoid(style, design, heads):
    """Player bind pose stays stable so tools and skills still meet the hands."""
    author = retained_author(style)
    if author is not None:
        return author.model(style)
    mesh = Shape()
    mesh.bone("head")
    mesh.bone("hat", "head")
    mesh.bone("body")
    width, arm, leg, thickness = {
        "slim": (6.2, 2.55, 2.55, 3.4),
        "light": (7.0, 2.85, 2.9, 3.75),
        "medium": (7.9, 3.4, 3.4, 4.25),
        "heavy": (8.4, 3.9, 3.65, 4.75),
    }[design["weight"]]
    mesh.center("body", C, 0, 5.5, 0, width - .45, 11, thickness - .35)
    mesh.center("body", P, 0, 3.9, -.05, width, 7.2, thickness)
    mesh.center("body", D, 0, 8.8, 0, width * .86, 2.25, thickness * .87)
    mesh.center("body", S, 0, 9.8, -.02, width * .91, 1.15, thickness)
    for sign, side in SIDES:
        a = mesh.bone(side + "_arm", offset=(sign * 5, 2, 0))
        l = mesh.bone(side + "_leg", offset=(sign * 1.9, 12, 0))
        mesh.center(a, C, sign * .22, 3.95, 0, arm * .78, 11.35, arm * .87)
        mesh.center(a, P, sign * .41, -.25, 0, arm * 1.12, 3.35, arm * 1.13)
        mesh.center(a, T, sign * .43, 1.1, -.12, arm * 1.15, .4, arm * 1.18)
        mesh.center(a, S, sign * .18, 6.45, -.03, arm * .89, 3.15, arm)
        mesh.center(a, D, sign * .13, 9.25, .02, arm * .83, 1.95, arm * .91)
        mesh.center(l, C, sign * .05, 4.9, 0, leg * .89, 10.2, thickness * .83)
        mesh.center(l, P, sign * .11, 6.45, -.3, leg, 3.35, thickness * .84)
        mesh.center(l, S, sign * .14, 10.4, -.4, leg * 1.02, 3.2, thickness)
        mesh.center(l, D, sign * .14, 11.6, -.64, leg * 1.04, .8, thickness * 1.13)

    helmet = "default" if design["helmet"] == "visor" else design["helmet"]
    for group in (["base"] + ([] if helmet == "cyclops" else ["eyes"]) + [helmet]):
        for part in heads[group]:
            mesh.add("head", *part)

    # Directional constructions below follow details visible on the rear/side boards.
    # Every named style adds shaped volumes beyond the shared bind anatomy.
    if style == "zombie":
        harness(mesh, T, S, crossed=True)
        mesh.center("head", S, -2.1, -6.65, -3.8, 1.18, 2.64, .63)
        stepping_plates(mesh, .95, T, 2)
        mesh.center("body", S, 0, 5.0, 2.4, 4, 6.5, .9)
    elif style in ("creeper", "charged_creeper"):
        charged = style == "charged_creeper"
        if charged:
            ridge(mesh, "head", A, [(3.25, -6.9, 0), (3.65, -8.4, -.06), (4.5, -9.8, -.05)], .73)
        else:
            mesh.center("head", D, 0, -2.73, -3.87, 2.05, 2.3, .46)
            for sign, _ in SIDES:
                mesh.center("head", D, sign * 1.85, -2.66, -3.91, 1.18, 1.58, .45)
        for sign, side in SIDES:
            bomb = mesh.bone("cell_" + side, "body", (sign * 2, 2.3, 2.15), (0, 0, -sign * 8))
            mesh.center(bomb, A if charged else "TNT", 0, 4.4, 1.19, 2.7, 8.45, 2.4)
            for y in (1.6, 3.4, 5.38, 7.15):
                mesh.center(bomb, D, 0, y, 1.2, 2.98, .54, 2.62)
            if not charged:
                mesh.center(bomb, "LABEL", 0, 4.4, 1.22, 2.79, 1.13, 2.49)
            mesh.center(bomb, T, 0, -.15, 1.12, 1.3, .71, 1.32)
            mesh.center(bomb, E if charged else A, 0, -.68, 1.1, .52, .72, .5)
            mesh.center(side + "_arm", D, sign * .39, 7.1, -.02, 3.88, 4.36, 4.0)
            for x in (-.62, .64):
                mesh.center(side + "_arm", A if charged else T, x, 6.7, -2.03, .53, 2.52, .34)
        insignia(mesh, A, double=True)
    elif style.startswith("ender_dragon"):
        grounded = style.endswith("grounded")
        horns(mesh, 3.0, -9.75 if grounded else -10.45, P, A, reach=2.0)
        bat_wings(mesh, 10.95 if grounded else 13.25, 13.2, P, S, A, folded=grounded)
        tail(mesh, 11 if grounded else 13, P, A, .52, -17 if grounded else -25)
        shoulder_crystals(mesh, S, A, 4 if grounded else 2, 3.05 if grounded else 1.48)
        insignia(mesh, A, double=True)
        claw(mesh, T, 2.45, curved=True)
    elif style == "wither":
        horns(mesh, 3.1, -9.25, T, P, reach=1.5)
        cape(mesh, 13.8, 5, D, S, ripped=True)
        ribs(mesh, T, 5, False)
        for sign, side in SIDES:
            mesh.center(side + "_arm", P, sign * 1.55, -.5, 0, 2.85, 3.1, 3.18)
            mesh.center(side + "_arm", E, sign * 1.75, -.9, -1.63, 1.12, .45, .42)
    elif style in ("elder_guardian", "guardian"):
        elder = style == "elder_guardian"
        crown(mesh, T if elder else A, P, 5 if elder else 3, 2.93)
        shoulder_crystals(mesh, T, A if elder else T, 3, 2.7)
        scale_ridge(mesh, T if elder else A, P, 6, 4.7)
        tail(mesh, 8.3, P, T, .9, -20)
        insignia(mesh, A)
        if not elder:
            mesh.center("head", E, 0, -4.75, -4.05, 1.44, .74, .6)
    elif style == "warden":
        horns(mesh, 3.2, -10.5, S, A, reach=2.15)
        ribs(mesh, T, 4, True)
        insignia(mesh, A, double=True)
        for sign, side in SIDES:
            mesh.center(side + "_arm", S, sign * .34, 8, .15, 4.25, 4.25, 4.45)
            mesh.center(side + "_arm", A, sign * .53, 8, -2.19, 1.3, 2.66, .3)
    elif style == "bee":
        bee_wings(mesh)
        stripes(mesh, D, A, (.7, 2.85, 5.2, 7.5, 10.2))
        for sign, side in SIDES:
            mesh.rod("antenna_" + side, "head", D, (sign * 2.45, -7.2, 0), (sign * 3.2, -10.8, -.26), .6, .71)
            mesh.center("antenna_" + side, T, 0, 3.55, 0, 1.04, .65, .95)
            mesh.center("head", E, sign * 1.22, -3.7, -3.88, 1.18, .75, .24)
    elif style == "blaze":
        insignia(mesh, A, double=True)
        crown(mesh, T, D, 3, 2.28)
        for sign, side in SIDES:
            for i, distance in enumerate((3.7, 5.5)):
                rod = mesh.bone(f"torch_{side}_{i}", "body", (sign * distance, 1.5 + i * .24, 2.52),
                                (3, 0, sign * (-14 - i * 8)))
                mesh.center(rod, S, 0, 1.0, 0, 1.21, 5.4, 1.31)
                mesh.center(rod, A, 0, -1.5, 0, 1.42, 1.67, 1.47)
                mesh.center(rod, T, 0, -2.7, -.15, .69, 1.07, .7)
    elif style in ("cave_spider", "spider"):
        spider_arms(mesh, 7.55 if style == "spider" else 6.35, D, S)
        claw(mesh, A if style == "cave_spider" else S, 3.75, curved=True)
        jaw(mesh, D, A, 3.51, .61)
        shoulder_crystals(mesh, P, T, 2, 1.58)
        for sign, side in SIDES:
            for i in range(3 if style == "cave_spider" else 2):
                mesh.center("head", E, sign * (1.05 + i * .63), -4.7 + i * .68, -3.83 - i * .04,
                            .41, .38, .23)
    elif style == "chicken_jockey":
        for i in range(5):
            mesh.center("head", A, 0, -8.1 - (2 - abs(i - 2)) * .54, -1.95 + i * .72,
                        1.25 - .06 * i, 1.45, .77)
        feather_panels(mesh, T, P, 5, jointed=True)
        harness(mesh, T, S, crossed=False)
        stepping_plates(mesh, 1.1, A, 2)
    elif style == "drowned":
        cape(mesh, 13.2, 4.6, S, C, ripped=True)
        stepping_plates(mesh, 1.05, T, 3)
        harness(mesh, T, D, crossed=True)
        for i in range(5):
            x = -2.55 + i * 1.12
            mesh.rod(f"kelp_{i}", "head", S, (x, -5.9 + (i % 2) * .28, 3.25),
                     (x + (i - 2) * .36, 2.75 + (i % 3) * 1.0, 3.65 + i * .11), .52, .71)
    elif style == "enderman":
        horns(mesh, 2.9, -9.0, S, A, reach=1.9)
        cape(mesh, 14.4, 4.1, D, S, ripped=True, split=True)
        insignia(mesh, A, double=False)
        for sign, side in SIDES:
            mesh.center(side + "_arm", S, sign * 1.28, 4.2, .15, .63, 8.5, 2.12)
            mesh.center(side + "_arm", A, sign * .64, 8.5, -1.51, .44, 2.68, .3)
    elif style == "ghast":
        cape(mesh, 13.75, 4.7, P, S, ripped=True)
        feather_panels(mesh, P, T, 6)
        mesh.center("head", D, 0, -2.87, -3.85, 1.76, .76, .37)
        for sign, side in SIDES:
            mesh.rod("tear_" + side, "head", S, (sign * 2.0, -4.2, -3.98),
                     (sign * 2.18, -1.28, -3.89), .42, .24)
            mesh.rod("sash_" + side, "body", T, (sign * 3.8, 0, -2.69), (.7 * sign, 3.2, -2.77), 1.29, .41)
    elif style == "iron_golem":
        stepping_plates(mesh, 1.5, P, 3, blocky=True)
        vines(mesh, S, C, 3, True)
        mesh.center("head", T, 0, -2.8, -4.4, 1.6, 2.63, 1.35)
        mesh.center("head", E, 0, -4.76, -3.86, 4.66, .31, .38)
        mesh.center("body", A, 1.77, 3.17, -2.87, 1.89, 1.4, .41)
    elif style == "killer_rabbit":
        horns(mesh, 1.8, -13.3, T, S, reach=1.14)
        mesh.center("head", E, 0, -3.38, -4.01, 4.13, 2.47, .44)
        for i in range(5):
            mesh.center("head", T, -.99 + i * .49, -2.72 + (i % 2) * .33, -4.29,
                        .27, .71 + (i % 2) * .23, .36)
        jaw(mesh, D, T, 4.36, .67)
        harness(mesh, S, T, crossed=True)
        feather_panels(mesh, P, T, 4)
        claw(mesh, S, 3.2, curved=False)
    elif style == "magma_cube":
        for part, width, z, bands in (("head", 7.56, 3.7, (-6.5, -4.76, -2.7)),
                                       ("body", 8.67, 2.85, (1.45, 3.75, 6.1, 8.35))):
            for y in bands:
                mesh.center(part, A, 0, y, 0, width, .52, z * 2)
                mesh.center(part, P, 0, y + .71, 0, width + .3, .72, z * 2 + .2)
        for _, side in SIDES:
            for part in (side + "_arm", side + "_leg"):
                for y in (3.8, 6.25, 8.3, 10.3):
                    mesh.center(part, A, 0, y, -.08, 3.45, .46, 4.35)
    elif style == "mutant_zombie":
        armscale(mesh, 1.7, P, S)
        scale_ridge(mesh, T, S, 7, 3.8)
        mesh.center("head", M, 0, -2.54, -4.11, 6.3, 2.6, 1.12)
        for x in (-2.3, -1.25, .9, 2.17):
            mesh.center("head", T, x, -2.66, -4.72, .44, .86, .42)
        mesh.center("body", S, 0, 5.55, -2.71, 4.45, 6.3, .61)
    elif style == "panda":
        ears(mesh, 3.4, -8.65, D, 1.89)
        eye_patch(mesh, D, T, -.28)
        harness(mesh, T, S, crossed=False)
        for side in ("left", "right"):
            for i in range(4):
                mesh.center(side + "_arm", S, .29, -.45, -1.96 + i * 1.12, 4.2, 3.33, .82)
        for i in range(3):
            mesh.rod(f"bamboo_{i}", "body", S if i % 2 else A, (-2.4 + i * .87, 10.4, 2.83),
                     (2.15 + i * .65, -.92 + i * .65, 3.13), .56, .72)
    elif style == "phantom":
        bat_wings(mesh, 10.5, 11.5, P, S, T)
        tail(mesh, 8.2, D, T, .74, -24)
        ribs(mesh, T, 3, True)
        claw(mesh, T, 3.1, curved=True)
        mesh.center("head", E, 0, -4.18, -3.9, 2.98, .64, .26)
    elif style in ("piglin", "piglin_brute", "zombified_piglin"):
        brute = style == "piglin_brute"
        undead = style == "zombified_piglin"
        ears(mesh, 3.95, -6.1, S if undead else M, 1.7)
        mesh.center("head", M, 0, -3.06, -4.19, 2.78, 1.71, 1.54)
        for sign, side in SIDES:
            mesh.center("head", D, sign * .68, -3.25, -5.01, .45, .61, .17)
            mesh.center("head", T, sign * 1.47, -2.87, -4.55, .37, 1.15, .45)
            for y in (2.63, 6.8, 8.6):
                mesh.center(side + "_arm", T, sign * .48, y, -1.98, .71, .64, .45)
        harness(mesh, T, S, crossed=brute or undead)
        if undead:
            mesh.center("head", P, 2.0, -4.85, -3.96, 1.9, 2.53, .41)
            vines(mesh, S, A, 3, False)
        elif brute:
            cape(mesh, 14.4, 5.2, S, C, ripped=True)
            stepping_plates(mesh, 1.33, T, 3)
        else:
            mesh.rod("crossbow_sling", "body", S, (-2.95, 9, 2.8), (2.77, .6, 3.22), 2.18, 1.05)
    elif style == "ravager":
        horns(mesh, 3.47, -9.4, T, P, reach=2.78)
        jaw(mesh, P, T, 6.28, 1.08)
        armscale(mesh, 1.76, P, T)
        cape(mesh, 12.3, 5.6, S, C, ripped=True, split=False)
        shoulder_crystals(mesh, P, T, 2, 1.63)
    elif style == "silverfish":
        ridge(mesh, "head", T, [(2.8, -5.1, 2.65), (3.52, -6.6, 3.95), (3.67, -8.45, 5.16)], .92)
        scale_ridge(mesh, T, P, 7, 4.6)
        shoulder_crystals(mesh, T, P, 4, 1.27)
        ribs(mesh, S, 5, True)
        claw(mesh, P, 2.27, curved=False)
    elif style == "skeleton_horse_rider":
        cape(mesh, 15.5, 4.65, S, C, ripped=True, split=True)
        ribs(mesh, T, 5, True)
        ridge(mesh, "head", E, [(.7, -7.2, .25), (1.48, -9.43, 2.13), (2.75, -9.52, 4.4)], 1.05, mirror=False)
        shoulder_crystals(mesh, T, E, 2, 1.1)
    elif style == "slime":
        gel_panels(mesh)
        insignia(mesh, A, double=True)
        mesh.center("head", E, 0, -3.25, -3.92, 2.3, .63, .35)
        for sign, side in SIDES:
            mesh.center(side + "_arm", S, sign * .45, 5.7, 0, 4.38, 5.43, 4.5)
            mesh.center(side + "_arm", A, sign * .39, 5.85, -2.21, 2.5, .5, .29)
    elif style == "spider_jockey":
        cape(mesh, 14, 5.35, S, C, ripped=True, split=True)
        ribs(mesh, T, 4, False)
        quiver(mesh, P, T, 5)
        web(mesh, T)
        mesh.center("head", A, 0, -6.95, -3.9, 5.8, .56, .51)
    elif style == "stray":
        cape(mesh, 14.9, 4.9, S, C, ripped=True, split=True)
        quiver(mesh, P, A, 4)
        shoulder_crystals(mesh, S, A, 4, 3.52)
        mesh.center("head", D, 0, -5, 1.1, 7.8, 5.1, 5.79)
        harness(mesh, T, S, crossed=True)
    elif style == "wither_skeleton":
        crown(mesh, S, D, 4, 1.97)
        cape(mesh, 14.5, 5, D, S, ripped=True)
        shoulder_crystals(mesh, P, S, 4, 2.21)
        ribs(mesh, T, 5, False)
        stepping_plates(mesh, 1.05, P, 3)
    else:
        raise ValueError(f"No shape model for {style}")
    return mesh.bones


def ridge(mesh, parent, material, points, width, mirror=True):
    pairs = SIDES if mirror else ((1, "single"),)
    for sign, side in pairs:
        for i, (a, b) in enumerate(zip(points, points[1:])):
            mesh.rod(f"{parent}_ridge_{side}_{i}", parent, material,
                     (a[0] * sign, a[1], a[2]), (b[0] * sign, b[1], b[2]),
                     width * (.84 ** i), width * (.88 ** i))


def horns(mesh, x, tip_y, base, highlight, reach):
    for sign, side in SIDES:
        points = ((sign * x, -6.56, .65), (sign * (x + reach * .55), -8.02, .47),
                  (sign * (x + reach), tip_y, .09))
        mesh.rod("horn_base_" + side, "head", base, points[0], points[1], 1.31, 1.44)
        mesh.rod("horn_tip_" + side, "head", highlight, points[1], points[2], .79, .82)


def crown(mesh, material, base, count, reach):
    for i in range(count):
        x = (i - (count - 1) / 2) * (5.5 / max(1, count - 1))
        mesh.rod(f"crown_{i}", "head", material if i % 2 else base, (x, -6.8, .85),
                 (x * 1.24, -7.5 - reach * (.55 + .27 * (i % 2)), 1.9 + i * .14), 1, 1.14)


def ears(mesh, x, y, material, size):
    for sign, side in SIDES:
        ear = mesh.bone("ear_" + side, "head", (sign * x, y, .3), (0, sign * 6, sign * 18))
        mesh.center(ear, material, 0, .2, 0, size * 1.2, size * 1.4, size)
        mesh.center(ear, S, 0, .17, -.49 * size, size * .6, size * .71, .23)


def eye_patch(mesh, material, highlight, y):
    for sign, side in SIDES:
        patch = mesh.bone("patch_" + side, "head", (sign * 1.76, -4.37 + y, -3.88), (0, 0, sign * 20))
        mesh.center(patch, material, 0, 0, 0, 1.91, 2.45, .36)
        mesh.center(patch, highlight, 0, -.38, -.21, .51, .56, .23)


def jaw(mesh, plate, tusk, width, length):
    hinge = mesh.bone("jaw", "head", (0, -1.76, -2.77))
    mesh.center(hinge, plate, 0, .55, -1.12, width, .78, 1.41)
    for sign, _ in SIDES:
        mesh.center(hinge, tusk, sign * width * .38, .1 - length * .35,
                    -1.52, .43, length, .48)


def insignia(mesh, material, double=False):
    panel = mesh.bone("insignia", "body", (0, 4.26, -2.79), (0, 0, 45))
    mesh.center(panel, D, 0, 0, 0, 2.79, 2.79, .52)
    mesh.center(panel, material, 0, 0, -.32, 1.82, 1.82, .35)
    if double:
        mesh.center(panel, E, 0, 0, -.55, .88, .88, .25)


def harness(mesh, material, buckle, crossed):
    mesh.rod("sling_left", "body", material, (3.31, .1, -2.65), (-2.3, 8.73, -2.56), .76, .52)
    if crossed:
        mesh.rod("sling_right", "body", material, (-3.25, .75, -2.67), (2.58, 7.86, -2.58), .67, .46)
    mesh.center("body", buckle, .3, 8.92, -2.69, 2.25, 1.43, .63)


def ribs(mesh, material, count, arch):
    for i in range(count):
        y = 1.56 + i * 1.38
        for sign, side in SIDES:
            width = 3.15 - i * .22
            mesh.rod(f"rib_{side}_{i}", "body", material, (sign * .39, y, -2.72),
                     (sign * width, y + (-.68 if arch else .27), -2.52), .57, .57)
    mesh.center("body", material, 0, 4.12, -2.76, .65, count * 1.25, .55)


def stripes(mesh, dark, bright, heights):
    for i, y in enumerate(heights):
        mesh.center("body", dark if i % 2 else bright, 0, y, 0, 7.9 - .35 * i, .61, 4.39 - .08 * i)


def armscale(mesh, extra, material, trim):
    for sign, side in SIDES:
        arm = side + "_arm"
        mesh.center(arm, material, sign * .69, 2.25, .1, 3.25 + extra, 5.45, 3.99 + extra * .37)
        mesh.center(arm, material, sign * .53, 6.35, .04, 3.5 + extra, 4.34, 4.18 + extra * .32)
        mesh.center(arm, trim, sign * .62, 6, -2.3, 2.63, 2.23, .71)
        mesh.center(arm, D, sign * .43, 9.54, .09, 3.34 + extra * .65, 1.65, 3.77)


def stepping_plates(mesh, broad, material, count, blocky=False):
    for sign, side in SIDES:
        for part, offset in ((side + "_arm", .6), (side + "_leg", .43)):
            for i in range(count):
                w = (2.45 + .55 * broad) * (.96 ** i)
                y = (4.15 if part.endswith("_leg") else -.56) + i * (2.1 if blocky else 1.6)
                mesh.center(part, material, sign * offset, y, -1.44, w, 1.63, 2.03 if blocky else 1.26)
                mesh.center(part, S, sign * offset, y + .74, -1.64, w - .16, .32, .95)


def shoulder_crystals(mesh, base, tip, count, reach):
    for sign, side in SIDES:
        for i in range(count):
            start = (sign * (1.32 + .12 * i), -.32 - i * .14, -1.18 + i * .86)
            middle = (sign * (1.66 + .24 * i + reach * .33), -.45 - reach * .32 - i * .26, start[2] + .4)
            end = (sign * (1.82 + .27 * i + reach * .54), -reach * .76 - i * .28, start[2] + .66)
            mesh.rod(f"socket_{side}_{i}", side + "_arm", base, start, middle, .98, .94)
            mesh.rod(f"spike_{side}_{i}", side + "_arm", tip, middle, end, .59, .62)


def claw(mesh, material, reach, curved):
    for sign, side in SIDES:
        for i in range(2):
            x = sign * (.2 + i * .65)
            points = ((x, 9.2, -.85 + i * .39), (x + sign * .4, 10.55 + reach * .35, -1.2 + i * .39),
                      (x + sign * (1.05 if curved else .46), 10 + reach, -2.1 + i * .4))
            for j in range(2):
                mesh.rod(f"claw_{side}_{i}_{j}", side + "_arm", material,
                         points[j], points[j + 1], .74 - .26 * j, .69 - .22 * j)


def cape(mesh, length, width, cloth, trim, *, ripped, split=False):
    for sign, side in SIDES:
        joint = mesh.bone("ornament_" + side, "body", (sign * (1.05 if split else .58), 1.08, 2.41),
                          (11 if split else 7, sign * 9, sign * -5))
        for i in range(4):
            reach = length - (i * .85 if ripped else 0)
            x = sign * (.45 + i * width / 4)
            mesh.center(joint, cloth if i % 2 else trim, x, reach / 2,
                        .11 + .16 * i, width / 4 + .14, reach, .72)


def bat_wings(mesh, span, drop, rim, membrane, glow, folded=False):
    for sign, side in SIDES:
        base = mesh.bone("ornament_" + side, "body", (sign * 2.48, 1.75, 2.3),
                         (3, sign * (-51 if folded else -12), sign * (-12 if folded else -24)))
        root, bowl, tip = ((0, 0, 0), (sign * span * .44, -2.7, .7), (sign * span, -.46, 1.54))
        mesh.rod("wing_spur_" + side, base, rim, root, bowl, 1.54, 1.31)
        mesh.rod("wing_span_" + side, base, rim, bowl, tip, .97, .9)
        for i in range(5):
            extent = span * (.17 + .173 * i)
            length = drop * (.75 + .18 * math.sin((i + 1) * 1.19)) * (1 - i * .073)
            y = -1.1 + .38 * i
            mesh.center(base, membrane if i % 2 else rim, sign * extent, y + length * .47, .09 + i * .25,
                        span * .183, length, .42 if i % 2 else .52)
            mesh.rod(f"vein_{side}_{i}", base, glow, (sign * extent, y, -.08 + i * .25),
                     (sign * (extent + span * .039), y + length * .93, -.08 + i * .25), .36, .39)
        mesh.rod("wing_hook_" + side, base, glow, tip, (sign * (span + .7), 2.65, 1.68), .65, .63)


def bee_wings(mesh):
    for sign, side in SIDES:
        base = mesh.bone("ornament_" + side, "body", (sign * 2.27, 1.48, 2.37), (0, sign * -32, sign * -18))
        for i, (span, height) in enumerate(((6.46, 2.52), (7.18, 2.15), (4.57, 1.81))):
            mesh.center(base, A if i == 1 else T, sign * span / 2, i * 1.63, .31, span, height, .55)
            mesh.rod(f"wing_stripe_{side}_{i}", base, S,
                     (sign * .4, i * 1.61, -.03), (sign * (span - .74), i * 1.52 + .35, -.03), .25, .26)


def tail(mesh, span, base, gleam, width, bend):
    joint = mesh.bone("tail_base", "body", (0, 8.85, 2.4), (bend, 0, 0))
    piece = span / 5
    for i in range(5):
        scale = width + (4 - i) * .255
        mesh.center(joint, base, 0, .08, piece / 2, scale, scale * .82, piece + .24)
        mesh.center(joint, gleam, 0, -scale * .44, piece / 2, scale * .51, .48, piece * .63)
        if i < 4:
            joint = mesh.bone(f"tail_{i}", joint, (0, 0, piece), (2 + i * 4, 0, 0))


def scale_ridge(mesh, rim, base, count, width):
    for i in range(count):
        for sign, side in SIDES:
            joint = mesh.bone(f"scale_{side}_{i}", "body", (sign * (width / 3 - .06 * i), i * 1.8 + .54, 2.16),
                              (20 + i * 2, sign * -24, sign * 7))
            mesh.center(joint, base, 0, 0, .47, width / 2, 2.25, 1.09)
            mesh.center(joint, rim, 0, .12, 1.01, width / 2 - .33, .64, .49)


def spider_arms(mesh, spread, base, tip):
    for sign, side in SIDES:
        root = mesh.bone("ornament_" + side, "body", (sign * 2.15, .99, 2.62), (6, sign * 17, 0))
        for i in range(3):
            y = i * 1.39
            points = ((0, y, .2), (sign * (spread * .47 - i * .16), y - 1.42, 1.62 + .24 * i),
                      (sign * (spread - i * 1.14), y + 1.14 + i * .64, 3.58 + i * .62),
                      (sign * (spread - i * 1.1 - .28), y + 4.32 + i * .58, 3.79 + i * .59))
            for j in range(3):
                mesh.rod(f"limb_{side}_{i}_{j}", root, base if j < 2 else tip, points[j], points[j + 1],
                         1.06 - j * .3, 1.14 - j * .28)


def feather_panels(mesh, highlight, base, count, jointed=False):
    for sign, side in SIDES:
        parent = mesh.bone("ornament_" + side, "body", (0, 9.42, 0)) if jointed else "body"
        for i in range(count):
            x = sign * (1.22 + i * .67)
            joint = mesh.bone(f"feather_{side}_{i}", parent, (x, 0 if jointed else 9.42, -.79 + i * .78),
                              (i * 4, 0, sign * -13))
            mesh.center(joint, base, 0, 1.35, 0, 1.09, 4.18 - .29 * i, 1.41)
            mesh.center(joint, highlight, 0, 2.71, -.51, .82, 1.47, .68)


def vines(mesh, material, secondary, count, front):
    for i in range(count):
        sign = -1 if i % 2 == 0 else 1
        z = (-1 if front else 1) * (2.64 + i * .06)
        start, turn = ((sign * (2.22 - i * .14), i * 1.52, z), (sign * (1.25 - i * .25), 4.9 + i, z + .235))
        mesh.rod(f"vine_{i}_top", "body", material, start, turn, .68, .41)
        mesh.rod(f"vine_{i}_tip", "body", secondary, turn, (sign * (2.7 - i * .37), 9.9 + .3 * i, z + .31),
                 .58, .47)


def quiver(mesh, leather, feather, count):
    joint = mesh.bone("quiver", "body", (.8, 2.7, 2.72), (18, 0, 25))
    mesh.center(joint, leather, 0, 3.9, .74, 2.58, 8.51, 2.41)
    for y in (1.1, 6.7):
        mesh.center(joint, D, 0, y, .71, 2.85, .54, 2.63)
    for i in range(count):
        x = (i - (count - 1) / 2) * .59
        y = -2.93 - (i % 3) * .59
        mesh.center(joint, S, x, y + 1.34, .66 + (i % 2) * .59, .31, 4.13, .33)
        mesh.center(joint, feather, x, y - .66, 1.16 + (i % 2) * .47, .47, 1.57, .64)


def web(mesh, material):
    for sign, side in SIDES:
        a = (sign * .5, 3.7, 3.75)
        for i in range(4):
            b = (sign * (1.41 + i * 1.12), 8 + (3 - i) * 1.05, 4.15 + .18 * i)
            mesh.rod(f"web_{side}_{i}", "body", material, a, b, .16, .24)


def gel_panels(mesh):
    for sign, side in SIDES:
        for joint, y, z in ((side + "_arm", 1, -2), (side + "_leg", 7, -2.26)):
            mesh.center(joint, P, sign * .35, y, z, 3.4, 3.91, 1.2)
            mesh.center(joint, A, sign * .89, y - 1.59, z - .49, 2.43, .49, .49)
    mesh.center("head", S, 0, -7.3, -.33, 7.32, 1.12, 6.66)
    mesh.center("head", A, 0, -6.85, -3.6, 6.3, .48, .44)


MOUNT_PALETTES = {
    "skeleton_horse_mount": ("28354a", "ad9c7f", "d8ceb4", "b1d7e5", "706451", "d3f0f2", "151e2b", "49617d"),
    "spider_mount": ("2e2535", "514654", "c1b7a4", "b02937", "544350", "f45b56", "241d2a", "695771"),
    "chicken_mount": ("a9a29a", "c9c0ae", "f3e6c6", "db9c34", "aa7540", "e95743", "51433d", "ded8c9"),
}


def mount(style):
    author = retained_author(style)
    if author is not None:
        return author.model(style)
    mesh = Shape()
    body = mesh.bone("body")
    if style == "skeleton_horse_mount":
        mesh.center(body, D, 0, 14.5, .15, 7.6, 6.5, 11.9)
        mesh.center(body, P, 0, 13.2, -.3, 7.03, 5.5, 11.7)
        mesh.center(body, S, 0, 11, .05, 8.0, 1.05, 7.2)
        for sign, side in SIDES:
            mesh.center(body, C, sign * 3.52, 14.6, -.28, .89, 6.05, 8.65)
            mesh.center(body, T, sign * 4.01, 16.78, -.2, .51, .67, 8.45)
            for i in range(4):
                mesh.rod(f"horse_rib_{side}_{i}", body, T, (sign * 3.61, 13.1, -4.4 + i * 2.18),
                         (sign * 3.53, 16.55, -3.98 + i * 2.05), .49, .72)
            for z, gait in ((-4.02, "front"), (3.99, "hind")):
                leg = mesh.bone(f"{side}_{gait}_leg", body, (sign * 2.52, 16.14, z))
                mesh.center(leg, P, 0, 1.6, 0, 1.41, 4.57, 1.61)
                mesh.center(leg, T, 0, 5, .18, 1.09, 3.91, 1.28)
                mesh.center(leg, D, 0, 7.12, -.09, 1.57, 1.55, 1.89)
        neck = mesh.bone("neck", body, (0, 14, -4.33), (38, 0, 0))
        mesh.center(neck, P, 0, -3.41, .08, 3.31, 7.86, 3.6)
        mesh.center(neck, C, 0, -2.39, -1.58, 3.59, 5.21, 1.17)
        head = mesh.bone("head", neck, (0, -6.85, -.55), (-16, 0, 0))
        mesh.center(head, T, 0, -.24, -1.95, 3.5, 3.85, 5.48)
        mesh.center(head, P, 0, 1.22, -3.23, 2.71, 3.06, 4.61)
        for sign, side in SIDES:
            mesh.center(head, D, sign * 1.63, -.24, -2.88, .5, .66, 1.05)
            mesh.center(head, E, sign * 1.82, -.28, -2.97, .16, .26, .54)
            mesh.rod("horse_ear_" + side, head, T, (sign * .99, -1.4, .32),
                     (sign * 1.48, -4.33, 1.39), .82, .83)
        for i in range(6):
            mesh.center(neck, A if i % 2 else E, 0, -5.22 + i * .78, 1.85 + i * .25, 2.3 - .13 * i, 1.08, 1.62)
        tail = mesh.bone("tail_base", body, (0, 12.83, 5.98), (-32, 0, 0))
        for i in range(5):
            mesh.center(tail, A if i % 2 else E, 0, i * 1.57, i * .29, 2.28 - .27 * i, 1.71, 1.56 - .11 * i)
    elif style == "spider_mount":
        mesh.center(body, D, 0, 16.6, 2.85, 8.5, 6.9, 9.1)
        mesh.center(body, P, 0, 14.53, 2.85, 8.1, 5.29, 9.37)
        mesh.center(body, C, 0, 13.03, -.77, 8.8, 1.15, 5.31)
        mesh.center(body, T, 0, 13.05, .5, 8.94, .52, 1.37)
        mesh.center(body, T, 0, 13.02, 4.68, 7.82, .56, 1.18)
        head = mesh.bone("head", body, (0, 16.3, -3.72))
        mesh.center(head, D, 0, 1.1, -.43, 6.84, 5.23, 4.7)
        for sign, side in SIDES:
            for i in range(3):
                mesh.center(head, E, sign * (.63 + i * .83), .2 + .46 * i, -2.87, .51, .53, .55)
            mesh.rod("mandible_" + side, head, T, (sign * 2.35, 2.44, -2.27),
                     (sign * 2.84, 4.6, -2.92), .81, .81)
            for i in range(4):
                a = (sign * 3.19, 15.35, -4.1 + i * 2.55)
                leg = mesh.bone(f"spider_leg_{side}_{i}", body, a)
                b = (sign * (2.64 + .54 * (i % 2)), -2.3 - (i % 2) * .56, (i - 1.5) * .67)
                c = (sign * (5.26 + i * .45), .77, (i - 1.5) * 1.22)
                d = (sign * (5.91 + i * .52), 8.45, (i - 1.5) * 1.59)
                for k, (p, q) in enumerate(zip(((0, 0, 0), b, c), (b, c, d))):
                    mesh.rod(f"spider_link_{side}_{i}_{k}", leg, D if k % 2 else P, p, q,
                             1.62 - k * .32, 1.55 - k * .39)
                mesh.center(leg, T, c[0], c[1], c[2], 1.21, 1.36, 1.28)
    elif style == "chicken_mount":
        mesh.center(body, S, 0, 18.5, .48, 6.52, 5.97, 7.75)
        mesh.center(body, T, 0, 15.87, -.18, 5.89, 1.61, 5.69)
        mesh.center(body, C, 0, 15.1, .88, 5.1, .73, 4.47)
        mesh.center(body, S, 0, 17.24, -4.37, 3.86, 4.3, 4.16)
        head = mesh.bone("head", body, (0, 15.97, -6.13))
        mesh.center(head, T, 0, -.7, 0, 4.05, 4.08, 3.83)
        mesh.center(head, A, 0, .42, -2.23, 2.51, 1.31, 1.97)
        mesh.center(head, E, 0, 1.57, -1.79, .91, 1.85, .73)
        for i, lift in enumerate((.62, .86, .49)):
            mesh.center(head, E, 0, -2.65 - lift / 2, -1.14 + i * .62, .62, lift, .74)
        for sign, side in SIDES:
            mesh.center(head, D, sign * 1.63, -1.15, -1.43, .66, .49, .47)
            mesh.center(body, P, sign * 3.36, 18.44, 1.2, 1.18, 3.44, 5.81)
            leg = mesh.bone(side + "_front_leg", body, (sign * 1.42, 20.52, -.14))
            mesh.center(leg, M, 0, 1.47, 0, 1.21, 3.91, 1.02)
            mesh.center(leg, A, 0, 3.13, -.67, 2.12, .91, 2.78)
    else:
        raise ValueError(f"Unknown mount {style}")
    return mesh.bones
