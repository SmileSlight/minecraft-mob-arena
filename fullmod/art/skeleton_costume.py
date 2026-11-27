"""Bake the skeleton archer's poseable costume and matching portrait from its three-view sheet."""

from io import BytesIO
import json
import math

from PIL import Image, ImageOps


ATLAS_WIDTH = 192
DENSITY = 6
ELBOW_Y = 4.37

# Samples are from the 1280×720 three-view board. Keep the concept's large, warm
# pixels on the mesh, with darker leather and visibly recessed cavities.
MATERIALS = {
    "skull": ((177, 61, 271, 105), (224, 210, 182), .87),
    "temple": ((602, 62, 688, 128), (206, 191, 165), .86),
    "ivory": ((299, 176, 354, 224), (213, 195, 166), .90),
    "bone_edge": ((618, 189, 659, 218), (183, 167, 141), .88),
    "rib": ((170, 211, 198, 226), (221, 203, 174), .62),
    "teeth": ((187, 156, 249, 165), (211, 193, 163), .58),
    "leather": ((151, 317, 199, 347), (68, 54, 43), .88),
    "cloth": ((248, 399, 274, 468), (51, 43, 38), .93),
    "hide": ((985, 467, 1027, 516), (85, 67, 53), .74),
    "seam": ((198, 339, 243, 363), (113, 89, 65), .67),
    "buckle": ((200, 346, 234, 361), (158, 135, 102), .54),
    "sole": ((119, 607, 184, 636), (47, 38, 31), .68),
    "wood": ((1028, 283, 1064, 323), (83, 59, 39), .87),
    "binding": ((1037, 202, 1081, 244), (133, 101, 65), .81),
    "shaft": ((1126, 114, 1140, 153), (106, 78, 52), .71),
    "feather": ((725, 133, 734, 163), (223, 214, 190), .55),
    "socket": ((175, 115, 193, 136), (23, 18, 14), .25),
}


def components():
    """Coordinates use each player's original animated joint as the origin."""
    bones = {}

    def group(name, pivot, rotation=(0, 0, 0), parent=None):
        boxes = []
        bones[name] = {"pivot": pivot, "rotation": rotation, "parent": parent, "boxes": boxes}

        def box(material, x, y, z, w, h, d):
            boxes.append((material, x, y, z, w, h, d))

        return box

    head = group("head", (0, 0, 0))
    group("hat", (0, 0, 0), parent="head")
    # The dark socket interior is behind the brow and cheeks. There is a real
    # step around the cavity and a broken lower outline under the exposed teeth.
    head("temple", -3.35, -6.82, -1.93, 6.70, 5.91, 5.23)
    head("skull", -3.12, -7.04, -3.08, 6.24, .65, 6.10)
    head("skull", -3.37, -6.65, -3.32, 6.74, 2.08, 1.52)
    head("ivory", -3.38, -4.64, -3.41, 6.76, .31, .71)
    head("temple", -3.35, -4.45, -3.24, .44, 2.03, 1.41)
    head("temple", 2.91, -4.45, -3.24, .44, 2.03, 1.41)
    head("ivory", -.63, -4.47, -3.39, 1.26, 1.22, 1.50)
    head("ivory", -.83, -3.29, -3.48, 1.66, .38, 1.53)
    head("socket", -3.08, -4.44, -2.12, 6.16, 2.87, .34)
    head("ivory", -3.11, -2.92, -3.41, 2.73, .74, 1.56)
    head("ivory", .38, -2.92, -3.41, 2.73, .74, 1.56)
    head("rib", -.60, -2.44, -3.37, 1.20, .35, 1.36)
    head("teeth", -1.57, -2.15, -3.37, 3.14, .51, 1.30)
    head("socket", -1.46, -1.66, -3.20, 2.92, 1.20, .89)
    for x in (-1.49, -.75, -.04, .68, 1.40):
        head("teeth", x, -1.77, -3.46, .32, 1.45 if abs(x) < 1 else 1.23, 1.03)
    for x in (-2.76, 2.15):
        head("bone_edge", x, -2.23, -2.85, .61, 1.53, 2.11)

    body = group("body", (0, 0, 0))
    body("leather", -3.70, .08, -1.96, 7.40, 7.18, 3.92)
    body("cloth", -3.38, 6.96, -1.82, 6.76, 3.61, 3.64)
    body("leather", -3.39, 9.85, -1.91, 6.78, 2.67, 3.82)
    body("bone_edge", -.77, -.64, -.75, 1.54, 1.32, 1.5)
    body("rib", -.43, .78, -2.43, .86, 5.42, .58)
    for y, reach in ((1.20, 2.97), (2.64, 2.89), (4.04, 2.72), (5.33, 2.47)):
        for sign in (-1, 1):
            x = .34 if sign > 0 else -.34 - reach
            body("rib", x, y, -2.44, reach, .48, .58)
            x = reach - .15 if sign > 0 else -reach - .44
            body("bone_edge", x, y + .33, -2.32, .60, .38, .49)
    body("rib", -.36, .65, 1.95, .72, 7.32, .41)
    for y, x in ((1.32, 1.75), (2.72, 1.68), (4.12, 1.49), (5.51, 1.40)):
        body("bone_edge", -x, y, 1.91, x * 2, .38, .37)
    body("seam", -3.55, 8.90, -2.10, 7.10, 1.22, 4.20)
    body("hide", -3.53, 9.00, -2.22, 7.06, .98, .30)
    body("buckle", -.94, 9.17, -2.38, 1.74, .66, .37)
    body("seam", .76, 9.70, -2.27, .56, 1.25, .35)
    body("seam", 1.08, 10.83, -2.14, .51, .81, .34)
    for x in (-2.82, 2.30):
        body("hide", x, 8.70, -2.28, .52, 1.53, .51)

    for side, sign in (("right", -1), ("left", 1)):
        arm = group(side + "_arm", (sign * 5, 2, 0))
        hold = .08 if sign > 0 else -.08
        arm("cloth", -1.49 + hold, -1.98, -1.54, 2.98, 6.38, 3.08)
        arm("cloth", -1.28, 3.60, -1.21, 2.56, 1.44, 2.42)
        forearm = group(side + "_forearm", (0, ELBOW_Y, 0), parent=side + "_arm")
        forearm("leather", -1.44, -.44, -1.47, 2.88, 4.50, 2.94)
        forearm("hide", -1.36, 8.13 - ELBOW_Y, -1.38, 2.72, 2.28, 2.76)
        forearm("seam", -1.41, 8.16 - ELBOW_Y, -1.44, 2.82, .50, 2.88)
        forearm("sole", -1.15, 9.58 - ELBOW_Y, -1.43, .48, .51, .12)
        pauldron = group(side + "_pauldron", (sign * .22, -.45, 0), (0, 0, sign * 8), side + "_arm")
        pauldron("bone_edge", -1.94, -.98, -1.97, 3.88, 2.66, 3.94)
        pauldron("ivory", -1.79, -1.57, -1.80, 3.58, 2.03, 3.60)
        pauldron("ivory", -1.49, -1.84, -1.52, 2.98, .37, 3.04)
        pauldron("bone_edge", -1.73, 1.48, -1.89, 3.46, .48, 3.78)
        pauldron("ivory", -1.99, .69, -1.90, 3.98, .58, 3.80)
        forearm("bone_edge", -1.40, 4.46 - ELBOW_Y, -1.92, 2.80, 3.68, 1.04)
        forearm("ivory", -1.06, 4.22 - ELBOW_Y, -2.06, 2.12, 4.21, .49)
        forearm("ivory", -1.29, 4.84 - ELBOW_Y, -2.12, 2.58, 2.54, .52)
        forearm("ivory", -.65, 5.15 - ELBOW_Y, -2.19, 1.30, 1.82, .37)
        forearm("bone_edge", -1.33, 4.56 - ELBOW_Y, 1.27, 2.66, 3.59, .55)

        leg = group(side + "_leg", (sign * 2.31, 12, 0))
        leg("cloth", -1.58, -.33, -1.66, 3.16, 5.39, 3.32)
        leg("leather", -1.54, 4.80, -1.65, 3.08, 6.12, 3.3)
        leg("hide", -1.52, 1.04, -1.78, .43, 3.87, .28)
        leg("seam", -1.61, 5.22, -1.72, 3.22, .56, 3.44)
        leg("bone_edge", -1.58, 4.65, -2.00, 3.16, 2.74, .61)
        leg("ivory", -1.34, 4.48, -2.30, 2.68, 2.51, .65)
        leg("ivory", -.91, 4.14, -2.35, 1.82, .48, .61)
        leg("bone_edge", -.66, 6.93, -2.11, 1.32, .72, .55)
        leg("bone_edge", -.70, 5.12, 1.63, 1.40, 1.73, .30)
        leg("seam", -1.57, 8.25, -1.73, 3.14, .47, 3.46)
        leg("hide", -1.62, 9.31, -1.79, 3.24, .72, 3.58)
        leg("leather", -1.66, 10.15, -2.59, 3.32, 1.84, 4.61)
        leg("sole", -1.66, 11.65, -2.62, 3.32, .34, 4.67)
        leg("hide", -1.52, 10.08, -2.32, 3.04, .41, 1.30)

    # From the rear, the leather quiver runs from the waist to the shoulder.
    # Three arrows have separate shafts and stepped feather vanes.
    quiver = group("quiver", (-.70, 2.50, 2.22), (-10, 0, -30), "body")
    quiver("wood", -1.23, -3.22, .02, 2.46, 9.00, 1.96)
    quiver("leather", -1.37, -3.68, -.04, 2.74, .78, 2.17)
    quiver("socket", -1.04, -3.74, .23, 2.08, .13, 1.64)
    quiver("binding", -1.34, -2.85, -.05, 2.68, .64, 2.17)
    quiver("binding", -1.30, 4.07, -.06, 2.60, .63, 2.16)
    quiver("hide", -1.38, 5.43, -.04, 2.76, .40, 2.12)
    quiver("leather", -.24, -2.14, 1.99, .45, 6.26, .16)
    for i, (x, z) in enumerate(((-.66, .57), (.05, 1.29), (.62, .64))):
        top = -7.50 + i * .35
        quiver("shaft", x - .12, top, z - .12, .24, -3.08 - top, .24)
        quiver("feather", x - .29, top + .70, z - .08, .58, 1.28, .16)
        quiver("feather", x - .10, top + .80, z - .36, .20, 1.04, .72)
        quiver("bone_edge", x - .23, top + 1.95, z - .08, .46, .39, .16)
    return bones


def paint_samples(board):
    with Image.open(board) as source:
        source = source.convert("RGB").resize((1280, 720), Image.Resampling.LANCZOS)
    samples = {}
    for name, (bounds, tint, amount) in MATERIALS.items():
        patch = source.crop(bounds).resize((12, 12), Image.Resampling.BOX)
        pixels = list(patch.getdata())
        mean = tuple(sum(color[c] for color in pixels) / len(pixels) for c in range(3))
        samples[name] = [
            tuple(round(max(0, min(255, base + (observed - midpoint) * amount)))
                  for base, observed, midpoint in zip(tint, color, mean))
            for color in pixels
        ]
    return samples


def paint_box(atlas, colors, u, v, width, height, depth, index):
    """Fill the full cuboid UV net with evenly sized material pixels."""
    bounds = (math.ceil((2 * width + 2 * depth) * DENSITY), math.ceil((depth + height) * DENSITY))
    patch = Image.new("RGB", bounds)
    patch.putdata([colors[((x // 3 + index * 5) % 12) + ((y // 3 + index * 7) % 12) * 12]
                   for y in range(bounds[1]) for x in range(bounds[0])])
    atlas.paste(patch, (u * DENSITY, v * DENSITY))


def portrait_quads(box, u, v):
    _, x, y, z, w, h, d = box
    x2, y2, z2 = x + w, y + h, z + d
    angle, pitch = math.radians(-23), math.radians(13)
    c, s, cp, sp = math.cos(angle), math.sin(angle), math.cos(pitch), math.sin(pitch)

    def project(px, py, pz):
        depth = s * px + c * pz
        return c * px - s * pz, cp * py - sp * depth, sp * py + cp * depth

    faces = (
        (((x, y, z), (x2, y, z), (x2, y2, z), (x, y2, z)), (u + d, v + d, w, h), .99),
        (((x2, y, z), (x2, y, z2), (x2, y2, z2), (x2, y2, z)), (u + d + w, v + d, d, h), .78),
        (((x, y, z2), (x2, y, z2), (x2, y, z), (x, y, z)), (u + d, v, w, d), 1.05),
    )
    return [(tuple(project(*point) for point in corners),
             ((a, b), (a + face_w, b), (a + face_w, b + face_h), (a, b + face_h)), light)
            for corners, (a, b, face_w, face_h), light in faces]


def bake_archer(board, render_portrait):
    bones = components()
    samples = paint_samples(board)
    u = v = 1
    row_height = 0
    assignments = []
    head = []
    for name, bone in bones.items():
        mapped = []
        for box in bone["boxes"]:
            material, x, y, z, w, h, d = box
            pack_w = math.ceil(2 * w + 2 * d) + 2
            pack_h = math.ceil(h + d) + 2
            if u + pack_w > ATLAS_WIDTH:
                u, v, row_height = 1, v + row_height, 0
            mapped.append([u, v, x, y, z, w, h, d])
            assignments.append((material, u, v, w, h, d))
            if name == "head":
                head.extend(portrait_quads(box, u, v))
            u += pack_w
            row_height = max(row_height, pack_h)
        bone["boxes"] = mapped

    atlas_height = math.ceil((v + row_height) / 16) * 16
    image = Image.new("RGB", (ATLAS_WIDTH * DENSITY, atlas_height * DENSITY), (38, 30, 23))
    for index, (material, u, v, width, height, depth) in enumerate(assignments):
        paint_box(image, samples[material], u, v, width, height, depth, index)
    stream = BytesIO()
    image.save(stream, "PNG")
    texture = stream.getvalue()
    manifest = {"width": ATLAS_WIDTH, "height": atlas_height, "bones": bones}
    mesh = (json.dumps(manifest, separators=(",", ":")) + "\n").encode("utf-8")
    return mesh, texture, render_portrait(texture, head, DENSITY)
