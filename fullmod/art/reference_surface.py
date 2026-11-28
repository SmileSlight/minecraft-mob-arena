"""Paint costume UVs with the material palette and front, flank and rear reference swatches."""
import math
from functools import lru_cache

from PIL import Image, ImageColor, ImageStat


# Centres on the actual three-view sheets, measured on a 373 × 210 thumbnail.
# Each list stays inside the painted figure: pale fur, jaw, cuffs and mantle on
# the panda; face plates, webbing, straps and pack fittings on the creepers, etc.
SWATCHES = {
    "blaze": (
        ((60, 48), (65, 61), (66, 73), (46, 38), (65, 131), (71, 141)),
        ((182, 47), (176, 57), (188, 66), (196, 45), (184, 134), (213, 137)),
        ((299, 43), (297, 59), (309, 72), (324, 43), (310, 138), (336, 135))),
    "charged_creeper": (
        ((45, 42), (62, 54), (52, 79), (52, 113), (41, 140), (77, 163)),
        ((157, 45), (172, 66), (180, 114), (200, 91), (209, 86), (168, 162)),
        ((298, 41), (310, 58), (302, 88), (310, 104), (303, 133), (331, 164))),
    "creeper": (
        ((44, 48), (61, 59), (52, 88), (50, 114), (47, 154), (30, 178)),
        ((158, 47), (173, 66), (191, 85), (212, 84), (180, 123), (160, 165)),
        ((295, 49), (304, 59), (296, 82), (311, 97), (304, 128), (288, 167))),
    "magma_cube": (
        ((55, 48), (63, 62), (50, 81), (75, 98), (53, 122), (66, 145)),
        ((179, 49), (196, 66), (174, 83), (200, 112), (178, 134), (199, 151)),
        ((293, 48), (307, 63), (288, 82), (316, 104), (300, 123), (311, 150))),
    "panda": (
        ((48, 58), (51, 66), (52, 84), (53, 111), (32, 121), (33, 147)),
        ((150, 71), (166, 66), (181, 74), (184, 97), (212, 86), (215, 120)),
        ((311, 65), (306, 80), (311, 92), (323, 108), (292, 126), (300, 147))),
    "silverfish": (
        ((44, 105), (49, 97), (43, 116), (60, 94), (68, 104), (46, 126)),
        ((128, 114), (156, 99), (183, 108), (197, 100), (214, 114), (230, 116)),
        ((322, 91), (314, 103), (329, 99), (324, 115), (315, 124), (331, 127))),
    "slime": (
        ((52, 56), (74, 66), (37, 89), (56, 110), (75, 135), (44, 151)),
        ((183, 58), (177, 76), (190, 100), (176, 117), (198, 135), (163, 150)),
        ((305, 56), (286, 86), (307, 110), (323, 91), (328, 137), (302, 151))),
    "wither": (
        ((62, 47), (64, 58), (28, 66), (77, 80), (61, 95), (68, 142)),
        ((166, 51), (190, 64), (192, 75), (173, 91), (180, 117), (180, 145)),
        ((293, 48), (276, 64), (318, 69), (294, 93), (294, 116), (298, 143))),
}


def _samples(style, board):
    with Image.open(board) as source:
        sheet = source.convert("RGB")
    width, height = sheet.size
    radius = max(2, round(height * .011))
    views = []
    for anchors in SWATCHES[style]:
        swatches = []
        for x, y in anchors:
            cx, cy = round(x * width / 373), round(y * height / 210)
            broad = sheet.crop((cx-radius, cy-radius, cx+radius+1, cy+radius+1))
            broad = broad.resize((6, 6), Image.Resampling.BOX)
            swatches.append((ImageStat.Stat(broad).mean, broad))
        views.append(swatches)
    return views


def bake(style, mesh, shapes, colors, board, properties, flat_materials=(), *, material_textures=None):
    """Return a DENSITY-resolution PIL atlas. Geometry and pass assignments stay intact."""
    from hero_costumes import DENSITY, costume_faces

    rgba = any(alpha != 255 for entries in properties.values() for alpha, _ in entries)
    atlas = Image.new("RGBA" if rgba else "RGB", (mesh["width"] * DENSITY, mesh["height"] * DENSITY))
    flat = set(flat_materials)
    views = _samples(style, board)

    @lru_cache(maxsize=None)
    def authored_face(material, side):
        patch = material_textures[material]
        x, y, width, height = patch["faces"][side]
        palette = [ImageColor.getrgb("#" + color.lstrip("#")) for color in patch["palette"]]
        tile = Image.new("RGB", (width, height))
        tile.putdata([palette[int(digit, 36)] for row in patch["rows"][y:y+height]
                      for digit in row[x:x+width]])
        return tile

    @lru_cache(maxsize=512)
    def swatch(material, view, lift, emissive):
        rgb = colors[material]
        # The sheet contributes reflectance only. Even similarly dark materials
        # keep the hue chosen by their sculptor (charcoal fur, iron, ash, hide).
        mean, source = min(views[view], key=lambda entry: sum(
            (entry[0][i] - rgb[i])**2 for i in range(3)))
        tile = Image.new("RGB", source.size)
        tone = tile.load()
        pixels = source.load()
        for y in range(source.height):
            for x in range(source.width):
                # Nonrepeating, wide-painted values. Rim light is contained
                # within the plane and skips fullbright surfaces.
                edge = 0 if emissive else (1 - y / 5) * (1 - x / 5) * 2.5
                surface = tuple(max(0, min(255, round(base + lift + edge
                                + max(-8, min(8, (pixels[x,y][c] - mean[c]) * .20)))))
                                for c, base in enumerate(rgb))
                tone[x, y] = surface
        return tile

    for name, bone in mesh["bones"].items():
        for index, row in enumerate(bone["boxes"]):
            material = shapes[name]["boxes"][index][0]
            alpha, emissive = properties[name][index]
            base = (*colors[material], alpha) if rgba else colors[material]
            patches = []
            for side, (_, u, v, w, h, view, light) in enumerate(costume_faces(bone, index, row)):
                if w <= 0 or h <= 0:
                    continue
                left, top = (row[0] + u) * DENSITY, (row[1] + v) * DENSITY
                right, bottom = left + w * DENSITY, top + h * DENSITY
                coverage = (math.floor(left), math.floor(top), math.ceil(right), math.ceil(bottom))
                atlas.paste(base, coverage)
                authored = material_textures is not None and material in material_textures
                if not authored and material in flat:
                    continue
                # The edge of a native UV island often falls partway through a
                # texel. Sample centres determine the face that owns the texel;
                # uncovered edge slivers still carry their cuboid colour/alpha.
                rect = tuple(math.ceil(value - .5) for value in (left, top, right, bottom))
                size = rect[2] - rect[0], rect[3] - rect[1]
                if min(size) > 0:
                    lift = 0 if emissive else round((light - .9) * 7)
                    if authored:
                        tile = authored_face(material, side)
                        # Inverse-map destination texel centres into the source
                        # face; rounding the native UV extent first shifts the
                        # pattern on thin bevels and fractional shell panels.
                        sx, sy = tile.width / (right-left), tile.height / (bottom-top)
                        matrix = (sx, 0, (rect[0]-left)*sx, 0, sy, (rect[1]-top)*sy)
                        ink = tile.transform(size, Image.Transform.AFFINE, matrix, Image.Resampling.NEAREST)
                    else:
                        ink = swatch(material, view, lift, emissive).resize(size, Image.Resampling.BILINEAR)
                    patches.append((rect, ink))
            for rect, ink in patches:
                if rgba:
                    ink.putalpha(alpha)
                atlas.paste(ink, rect)
    return atlas
