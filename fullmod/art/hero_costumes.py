"""Bake costume meshes, dense material atlases and matching head portraits."""

import argparse
import hashlib
from io import BytesIO
import json
import math
from pathlib import Path
import random

from PIL import Image, ImageColor
from costume_shapes import MATERIALS, MOUNT_PALETTES, RETAINED_AUTHORS, humanoid, mount, retained_palette, retained_materials
import v7_monster_shapes as monsters
import v7_pillager_shapes as pillager


FULLMOD = Path(__file__).resolve().parents[1]
ASSETS = FULLMOD / "src/main/resources/assets/mobarena"
CATALOG = FULLMOD / "src/main/resources/data/mobarena/mobarena/catalog/default.json"
CONCEPTS = FULLMOD.parent / "docs/art-concepts/armor-3views"
MONSTER_CONCEPTS = FULLMOD.parent / "docs/art-concepts-v7-monsters/models-3views"
REFERENCE_BOARDS = MONSTER_CONCEPTS.parent / "reference-updates/eight-heroes"
# Integer UV coordinates are in model pixels; the actual PNG is four times as dense.
DENSITY = 4
ATLAS_WIDTH = 160
PORTRAIT_SIZE = 192

MATERIAL_FINISHES = {
    "skeleton": "bone", "skeleton_horse_rider": "bone", "spider_jockey": "bone", "wither": "bone",
    "wither_skeleton": "bone", "stray": "bone",
    "ender_dragon": "scales", "ender_dragon_grounded": "scales", "elder_guardian": "scales",
    "guardian": "scales", "silverfish": "scales",
    "creeper": "mosaic", "charged_creeper": "charge", "drowned": "mosaic", "slime": "gel",
    "blaze": "cinder", "magma_cube": "cinder", "warden": "sculk", "iron_golem": "stone"
}


def reference(board):
    """Read actual surface variation from the front, side and rear panels."""
    with Image.open(board) as original:
        w, h = original.size
        figures = [original.crop((w * start, h * .08, w * end, h * .88)).convert("RGB")
                   .resize((90, 228), Image.Resampling.LANCZOS)
                   for start, end in ((.08, .27), (.415, .596), (.737, .923))]
    views = []
    for figure in figures:
        patches = []
        for y in range(0, figure.height - 15, 10):
            for x in range(0, figure.width - 15, 9):
                patch = tuple(figure.getpixel((x + dx, y + dy)) for dy in range(15) for dx in range(15))
                colors = sorted(patch, key=luminance)
                center = colors[37:187]
                mean = tuple(sum(c[channel] for c in center) / len(center) for channel in range(3))
                if luminance(center[-1]) - luminance(center[0]) > 4:
                    patches.append((mean, patch))
        if not patches:
            raise ValueError(f"Could not sample material detail from {board}")
        views.append(patches)
    return views


def luminance(rgb):
    return rgb[0] * .21 + rgb[1] * .72 + rgb[2] * .07


def paint_surface(x, y, material, finish):
    """Fine creases, scales, crystal veins, and trim worn on the bevels of the armour."""
    px, py = x // DENSITY, y // DENSITY
    if material == "CLOTH":
        return (3 if (x + y) % 4 == 0 else -2) + (3 if (x - y) % 8 == 0 else 0)
    if material in ("TRIM", "SECONDARY") and finish == "bone":
        return 5 if (x + py // 3) % 8 < 2 else -3
    if finish == "cinder":
        ledge = (y + (px // 3 % 4)) % 19
        if material in ("ACCENT", "EYE", "SECONDARY"):
            return 24 if ledge < 3 else -16 if ledge < 10 else 7
        return -13 if ledge < 3 else 9 if ledge == 4 else 0
    if finish in ("charge", "sculk") and material in ("PLATE", "MASK", "DARK", "SECONDARY"):
        seam = (x + y // 2 + 5 * (py // 3 % 3)) % 31
        return (3, 36, 46) if seam == 1 and (px + py) % 7 > 2 else -2
    if finish == "scales" and material in ("PLATE", "MASK", "DARK", "SECONDARY"):
        band = (y + 2 * ((x + (6 if py % 6 < 3 else 0)) // 3 % 4)) % 18
        return -12 if band < 2 else 11 if band == 3 else 1
    if finish in ("mosaic", "gel", "stone"):
        tile = (px * 71 ^ py * 37 ^ (px // 3 + py // 3) * 11) % 17 - 8
        if finish == "gel":
            return tile + (15 if (x - y) % 22 < 3 else 0)
        return tile
    if material in ("ACCENT", "EYE"):
        return 8 if (x + y // 2) % 13 < 3 else -2
    return 5 if (x * 2 + y // 2) % 29 == 0 else 0


def pack_bones(shapes):
    """Return the exact mesh and material UV pieces without opening any image."""
    if any(bone.get("corners") for bone in shapes.values()):
        # Keep dense sculpted surfaces at full texel density without oversized GPU textures.
        return pack_faceted_bones(shapes)
    # A dense row pack keeps the longest garment and mounted legs on the same atlas.
    x = y = 1
    row = 0
    pieces = []
    bones = {}
    for name, bone in shapes.items():
        boxes = []
        for material, ox, oy, oz, width, height, depth in bone["boxes"]:
            span, tall = math.ceil(2 * (width + depth)) + 2, math.ceil(height + depth) + 2
            if x + span >= ATLAS_WIDTH:
                x, y, row = 1, y + row, 0
            boxes.append([x, y, ox, oy, oz, width, height, depth])
            pieces.append((x, y, width, height, depth, material))
            x += span
            row = max(row, tall)
        bones[name] = {**bone, "boxes": boxes}
    height = y + row + 1
    return {"width": ATLAS_WIDTH, "height": height, "bones": bones}, pieces


def pack_faceted_bones(shapes):
    islands = []
    bones = {name: {**bone, "boxes": [None] * len(bone["boxes"])} for name, bone in shapes.items()}
    for name, bone in shapes.items():
        for index, (material, *box) in enumerate(bone["boxes"]):
            w, h, d = box[-3:]
            span, tall = math.ceil(2 * (w + d)) + 2, math.ceil(h + d) + 2
            islands.append((tall, span, name, index, material, box))
    # Long, thin wing strips sit beside similar strips rather than beside tall horn sections.
    width = 512
    x = y = 1
    row = 0
    pieces = []
    for tall, span, name, index, material, box in sorted(islands, key=lambda i: (-i[0], -i[1])):
        if x + span >= width:
            x, y, row = 1, y + row, 0
        bones[name]["boxes"][index] = [x, y, *box]
        pieces.append((x, y, *box[-3:], material))
        x += span
        row = max(row, tall)
    return {"width": width, "height": y + row + 1, "bones": bones}, pieces


def surface_properties(shapes, alphas=None, bone_alphas=None, emissive_bones=(), bone_emissive=None):
    """Resolve each cuboid once; bone overrides apply only to that subtree."""
    declared = set(bone_alphas or {}) | set(emissive_bones) | set(bone_emissive or {})
    if declared - shapes.keys():
        raise ValueError(f"Unknown render-property bones: {sorted(declared - shapes.keys())}")
    result = {}
    for name, bone in shapes.items():
        chain = []
        node = name
        while node is not None:
            chain.insert(0, node)
            node = shapes[node]["parent"]
        values = []
        for material, *_ in bone["boxes"]:
            alpha = (alphas or {}).get(material, 255)
            emission = any(node in emissive_bones for node in chain)
            for node in chain:
                alpha = (bone_alphas or {}).get(node, {}).get(material, alpha)
                emission |= material in (bone_emissive or {}).get(node, ())
            if not isinstance(alpha, int) or not 0 <= alpha <= 255:
                raise ValueError(f"Invalid alpha on {name}/{material}: {alpha}")
            values.append((alpha, emission))
        result[name] = values
    return result


def render_passes(shapes, properties):
    """Every cuboid belongs to exactly one pass; emission never duplicates it."""
    groups = {}
    for name, values in properties.items():
        for index, (alpha, emissive) in enumerate(values):
            key = (alpha < 255, bool(emissive))
            groups.setdefault(key, {}).setdefault(name, []).append(index)
    result = []
    # Depth-writing solids precede the sorted alpha surfaces around them.
    for translucent, emissive in ((False, False), (False, True), (True, False), (True, True)):
        if (translucent, emissive) not in groups:
            continue
        result.append({"id": ("emissive_" if emissive else "") + ("translucent" if translucent else "opaque"),
                       "blend": "translucent" if translucent else "opaque", "emissive": emissive,
                       "boxes": groups[(translucent, emissive)]})
    return result


def author_properties(style, shapes):
    author = monsters.author(style)
    return surface_properties(shapes, getattr(author, "ALPHAS", {}).get(style),
                              getattr(author, "BONE_ALPHAS", {}).get(style),
                              getattr(author, "EMISSIVE_BONES", {}).get(style, ()),
                              getattr(author, "BONE_EMISSIVE", {}).get(style))


def bake_costume(style, palette, board, shapes, alphas=None, bone_alphas=None, extra_materials=None):
    """Pack an independent skin for each cuboid's front, sides and rear surfaces."""
    colors = dict(zip(MATERIALS, (ImageColor.getrgb("#" + value.lstrip("#")) for value in palette)))
    if extra_materials is None and style in monsters.STYLES:
        extra_materials = getattr(monsters.author(style), "EXTRA_MATERIALS", {}).get(style)
    colors.update({material: ImageColor.getrgb("#" + value.lstrip("#"))
                   for material, value in (extra_materials or {}).items()})
    if style in monsters.REFERENCE_AUTHORS:
        from reference_surface import bake
        author = monsters.author(style)
        mesh, _ = pack_bones(shapes)
        if hasattr(author, "bake"):
            # Some designs project their own board onto the complete bind pose (layered basalt).
            image = author.bake(mesh, shapes, colors, DENSITY, costume_faces, transform)
        else:
            properties = author_properties(style, shapes)
            flat = getattr(author, "FLAT_MATERIALS", {}).get(style, ())
            materials = getattr(author, "MATERIAL_TEXTURES", {}).get(style, {})
            image = bake(style, mesh, shapes, colors, board, properties, flat, material_textures=materials)
        stream = BytesIO()
        image.save(stream, "PNG")
        return mesh, stream.getvalue()
    if style in {"ender_dragon", "ender_dragon_grounded"}:
        from dragon_paint import bake
        mesh, _ = pack_bones(shapes)
        stream = BytesIO()
        bake(mesh, shapes, colors, DENSITY, costume_faces, transform).save(stream, "PNG")
        return mesh, stream.getvalue()
    if style == "creeper":
        colors.update(TNT=(149, 61, 50), LABEL=(201, 175, 137))
    references = reference(board)
    samples = {material: [sorted(view, key=lambda patch: sum((a - b) ** 2 for a, b in zip(patch[0], rgb)))[:5]
                          for view in references]
               for material, rgb in colors.items()}
    mesh, pieces = pack_bones(shapes)
    properties = surface_properties(shapes, alphas, bone_alphas)
    alpha_by_uv = {(box[0], box[1]): properties[name][index][0]
                   for name, bone in mesh["bones"].items() for index, box in enumerate(bone["boxes"])}
    height = mesh["height"]
    rgba = bool(alphas or bone_alphas)
    image = Image.new("RGBA" if rgba else "RGB", (mesh["width"] * DENSITY, height * DENSITY))
    pixels = image.load()
    seed = int.from_bytes(hashlib.sha256(style.encode("ascii")).digest()[:4], "big")
    rng = random.Random(seed)
    finish = MATERIAL_FINISHES.get(style, "metal")
    flat_materials = set(getattr(monsters.author(style), "FLAT_MATERIALS", {}).get(style, ())) if style in monsters.STYLES else set()
    texture_materials = getattr(monsters.author(style), "MATERIAL_TEXTURES", {}).get(style, {}) if style in monsters.STYLES else {}
    for ox, oy, width, tall, depth, material in pieces:
        rgb = colors[material]
        left, top = ox * DENSITY, oy * DENSITY
        for face_index, face in enumerate(faces(0, 0, 0, width, tall, depth)):
            _, u, v, face_width, face_height, view, _ = face
            (mean, surface), sx, sy = rng.choice(samples[material][view]), rng.randrange(15), rng.randrange(15)
            for y in range(math.floor(v * DENSITY), math.ceil((v + face_height) * DENSITY)):
                for x in range(math.floor(u * DENSITY), math.ceil((u + face_width) * DENSITY)):
                    source = surface[(x + sx) % 15 + ((y + sy) % 15) * 15]
                    grain = paint_surface(x + left, y + top, material, finish)
                    if isinstance(grain, int):
                        grain = (grain, grain, grain)
                    color = tuple(round(base + max(-26, min(26, observed - tone)) * .72
                                        + max(-15, min(15, tone - base)) * .4 + relief)
                                  for base, observed, tone, relief in zip(rgb, source, mean, grain))
                    color = tuple(max(0, min(255, c)) for c in color)
                    if material in texture_materials:
                        patch = texture_materials[material]
                        pu, pv, pw, ph = patch["faces"][face_index]
                        px = min(pw - 1, max(0, math.floor((x / DENSITY - u) * pw / face_width)))
                        py = min(ph - 1, max(0, math.floor((y / DENSITY - v) * ph / face_height)))
                        color = ImageColor.getrgb("#" + patch["palette"][int(patch["rows"][pv + py][pu + px], 36)])
                    elif material in flat_materials:
                        color = rgb
                    pixels[left + x, top + y] = (*color, alpha_by_uv[(ox, oy)]) if rgba else color
    stream = BytesIO()
    image.save(stream, "PNG")
    return mesh, stream.getvalue()


def faces(x, y, z, w, h, d):
    right, bottom, back = x + w, y + h, z + d
    return (
        (((x, y, z), (right, y, z), (right, bottom, z), (x, bottom, z)), d, d, w, h, 0, .99),
        (((right, y, z), (right, y, back), (right, bottom, back), (right, bottom, z)), d + w, d, d, h, 1, .73),
        (((x, y, back), (right, y, back), (right, y, z), (x, y, z)), d, 0, w, d, 1, 1.12),
        (((x, y, back), (x, y, z), (x, bottom, z), (x, bottom, back)), 0, d, d, h, 1, .8),
        (((right, y, back), (x, y, back), (x, bottom, back), (right, bottom, back)), d * 2 + w, d, w, h, 2, .77),
        (((x, bottom, z), (right, bottom, z), (right, bottom, back), (x, bottom, back)), d + w, 0, w, d, 1, .6),
    )


def costume_faces(bone, index, row):
    """Map each face's four UV corners to bone-local positions in model pixels."""
    ordinary = faces(*row[-6:])
    points = bone.get("corners", {}).get(str(index))
    if points is None:
        return ordinary
    # Order on each face is top-left, top-right, bottom-right, bottom-left on
    # the native texture net (including the flipped V of the bottom face).
    indices = ((0, 4, 6, 2), (4, 5, 7, 6), (1, 5, 4, 0),
               (1, 0, 2, 3), (5, 1, 3, 7), (3, 7, 6, 2))
    result = []
    for side, (face, order) in enumerate(zip(ordinary, indices)):
        _, u, v, width, height, view, light = face
        a, b, c, d = corners = tuple(points[i] for i in order)
        ax, ay, az = (c[i] - a[i] for i in range(3))
        bx, by, bz = (b[i] - d[i] for i in range(3))
        x, y, z = ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx
        if side == 5:
            x, y, z = -x, -y, -z
        area = x*x + y*y + z*z
        if area > 0:
            # Blend the existing six face lights in the actual facet's direction.
            light = (x*x * (.73 if x > 0 else .8) + y*y * (.6 if y > 0 else 1.12)
                     + z*z * (.77 if z > 0 else .99)) / area
        result.append((corners, u, v, width, height, view, light))
    return result


def transform(point, bone):
    """The costume rig uses Minecraft's Z, Y, X application order."""
    x, y, z = point
    rx, ry, rz = (math.radians(a) for a in bone["rotation"])
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    x, z = x * math.cos(ry) + z * math.sin(ry), z * math.cos(ry) - x * math.sin(ry)
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    return tuple(a + b for a, b in zip((x, y, z), bone["offset"]))


def visual_bounds(bones):
    points = []
    for name, bone in bones.items():
        for index, row in enumerate(bone["boxes"]):
            corners = bone.get("corners", {}).get(str(index))
            if corners is None:
                x, y, z, w, h, d = row[-6:]
                corners = ((xx, yy, zz) for xx in (x, x + w) for yy in (y, y + h) for zz in (z, z + d))
            for point in corners:
                node = name
                while node is not None:
                    point = transform(point, bones[node])
                    node = bones[node]["parent"]
                points.append(point)
    return [[round(fn(p[i] for p in points), 4) for i in range(3)] for fn in (min, max)]


def monster_metadata(mesh, style=None, shapes=None):
    """Shared author metadata for both JSON-only validation and full art baking."""
    mesh["rig"] = "monster"
    bounds = visual_bounds(mesh["bones"])
    mesh["visualBounds"] = bounds
    mesh["previewScale"] = round(min(1, 28 / max(b - a for a, b in zip(*bounds))), 5)
    if style is not None and shapes is not None:
        mesh["renderPasses"] = render_passes(shapes, author_properties(style, shapes))
    return mesh


def retained_metadata(mesh, style):
    """Expose the actual bind envelope without changing the humanoid rig kind."""
    if style not in RETAINED_AUTHORS:
        return mesh
    bounds = visual_bounds(mesh["bones"])
    mesh["visualBounds"] = bounds
    mesh["previewScale"] = round(min(1, 28 / max(b - a for a, b in zip(*bounds))), 5)
    return mesh


def mesh_bytes(meshes):
    # The optional v7 hero follows the legacy mount rows in both full and
    # selective builds, regardless of the order in which recipes were baked.
    ordered = dict(meshes)
    if "pillager" in ordered:
        ordered["pillager"] = ordered.pop("pillager")
    rows = [f"  {json.dumps(style)}: {json.dumps(shape, separators=(',', ':'))}"
            for style, shape in ordered.items()]
    return ("{\n" + ",\n".join(rows) + "\n}\n").encode("utf-8")


def portrait_item_outputs(style):
    """Use the same painted portrait for the selection item and the combat HUD."""
    values = {
        f"models/item/roster/portrait/{style}.json": {"parent": "minecraft:item/generated",
            "textures": {"layer0": f"mobarena:item/portrait/{style}"}},
        f"items/portrait/{style}.json": {"model": {"type": "minecraft:model",
            "model": f"mobarena:item/roster/portrait/{style}"}, "hand_animation_on_swap": False},
    }
    return {ASSETS / path: (json.dumps(value, separators=(",", ":")) + "\n").encode("utf-8")
              for path, value in values.items()}


def pillager_json_outputs():
    """Small JSON bindings; the generated PNG remains an independent artifact."""
    result = portrait_item_outputs("pillager")
    manifest_path = ASSETS / "default_outfits.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    manifest["outfits"]["pillager"] = {"model": "pillager", "customMesh": True}
    result[manifest_path] = (json.dumps(manifest, indent=2) + "\n").encode("utf-8")
    return result


def v7_json_outputs():
    """Reproduce all 21 v7 model entries and bindings, with zero image reads/writes.

    Existing non-v7 rows are retained exactly as author data. The same UV packer,
    metadata builder and JSON serializers are used by the full costume baker.
    Returned keys are absolute resource Paths and values are expected file bytes.
    """
    path = ASSETS / "costume_meshes.json"
    meshes = json.loads(path.read_text(encoding="utf-8"))
    for style in sorted(monsters.STYLES):
        shapes = monsters.model(style)
        mesh, _ = pack_bones(shapes)
        meshes[style] = monster_metadata(mesh, style, shapes)
    meshes["pillager"], _ = pack_bones(pillager.model("pillager"))
    return {path: mesh_bytes(meshes), **pillager_json_outputs()}


def portrait(texture, bones, whole=False):
    """Rasterize the exact baked head geometry and all attached ornaments."""
    yaw, pitch = math.radians(-25), math.radians(12)
    cy, sy = math.cos(yaw), math.sin(yaw)
    cp, sp = math.cos(pitch), math.sin(pitch)

    def project(x, y, z):
        depth = sy * x + cy * z
        return cy * x - sy * z, cp * y - sp * depth, sp * y + cp * depth

    quads = []
    for name, bone in bones.items():
        chain = []
        parent = name
        while parent is not None:
            chain.append(parent)
            parent = bones[parent]["parent"]
        if not whole and "head" not in chain:
            continue
        for index, row in enumerate(bone["boxes"]):
            ox, oy = row[:2]
            shaped = str(index) in bone.get("corners", {})
            for side, (corners, u, v, width, height, _, light) in enumerate(costume_faces(bone, index, row)):
                for node in chain:
                    corners = tuple(transform(corner, bones[node]) for corner in corners)
                u, v = u + ox, v + oy
                uv = ((u, v), (u + width, v), (u + width, v + height), (u, v + height))
                points = tuple(project(*corner) for corner in corners)
                if shaped:
                    # Match the game's 0–2 triangle diagonal in native vertex order.
                    order = (2, 3, 0, 1) if side == 5 else (1, 0, 3, 2)
                    points, uv = tuple(points[i] for i in order), tuple(uv[i] for i in order)
                quads.append((points, uv, light))

    return render_portrait(texture, quads, DENSITY)


def _raster_shapes(points, uv):
    if any(abs(points[0][i] + points[2][i] - points[1][i] - points[3][i]) > 1e-7 for i in range(3)):
        for order in ((0, 1, 2), (0, 2, 3)):
            yield tuple(points[i] for i in order), tuple(uv[i] for i in order)
    else:
        yield points, uv


def _owns_edge(a, b):
    dx, dy = b[0] - a[0], b[1] - a[1]
    return dy < -1e-10 or abs(dy) <= 1e-10 and dx > 0


def render_portrait(texture, quads, density):
    points = [point for corners, _, _ in quads for point in corners]
    left, right = min(p[0] for p in points), max(p[0] for p in points)
    top, bottom = min(p[1] for p in points), max(p[1] for p in points)
    center = PORTRAIT_SIZE / 2
    scale = 129 / max(right - left, bottom - top)
    radius = PORTRAIT_SIZE * 28 / 62
    output = Image.new("RGBA", (PORTRAIT_SIZE, PORTRAIT_SIZE))
    pixels = output.load()
    skin = Image.open(BytesIO(texture))
    palette = skin.load()
    if skin.mode == "RGBA":
        # Opaque core first, then the translucent shell back-to-front. The shell
        # must not write depth over the crystal inside it.
        def translucent(quad):
            u = min(p[0] for p in quad[1])
            v = min(p[1] for p in quad[1])
            return palette[int(density * u), int(density * v)][3] < 255
        quads = sorted(quads, key=lambda q: (translucent(q), -sum(p[2] for p in q[0])))
    z_buffer = [math.inf] * (PORTRAIT_SIZE * PORTRAIT_SIZE)
    for y in range(PORTRAIT_SIZE):
        for x in range(PORTRAIT_SIZE):
            r = math.hypot(x + .5 - center, y + .5 - center) / radius
            if r <= 1:
                light = 1 - r
                pixels[x, y] = (int(18 + 22 * light), int(26 + 33 * light), int(34 + 28 * light), 255)
    for corners, uv, light in quads:
        points = tuple((center + (x - (left + right) / 2) * scale,
                        center + (y - (top + bottom) / 2) * scale, z) for x, y, z in corners)
        for patch, tex in _raster_shapes(points, uv):
            a, b, c = patch[0], patch[1], patch[-1]
            ax, ay, az = (b[i] - a[i] for i in range(3))
            bx, by, bz = (c[i] - a[i] for i in range(3))
            det = ax * by - ay * bx
            if abs(det) < .001:
                continue
            triangle = len(patch) == 3
            if triangle:
                # Only one triangle owns a shared edge, even for translucent fins.
                own_a, own_b, own_c = (_owns_edge(p, q) if det > 0 else _owns_edge(q, p)
                                       for p, q in ((b, c), (c, a), (a, b)))
            du1, dv1 = tex[1][0] - tex[0][0], tex[1][1] - tex[0][1]
            du2, dv2 = tex[-1][0] - tex[0][0], tex[-1][1] - tex[0][1]
            min_u = math.floor(min(p[0] for p in uv) * density)
            min_v = math.floor(min(p[1] for p in uv) * density)
            max_u = math.ceil(max(p[0] for p in uv) * density) - 1
            max_v = math.ceil(max(p[1] for p in uv) * density) - 1
            for y in range(max(0, math.floor(min(p[1] for p in patch))),
                           min(PORTRAIT_SIZE, math.ceil(max(p[1] for p in patch)))):
                for x in range(max(0, math.floor(min(p[0] for p in patch))),
                               min(PORTRAIT_SIZE, math.ceil(max(p[0] for p in patch)))):
                    dx, dy = x + .5 - a[0], y + .5 - a[1]
                    h, v = (dx * by - dy * bx) / det, (ax * dy - ay * dx) / det
                    if triangle:
                        w = 1 - h - v
                        if (min(w, h, v) < -1e-10 or abs(w) <= 1e-10 and not own_a
                                or abs(h) <= 1e-10 and not own_b or abs(v) <= 1e-10 and not own_c):
                            continue
                    elif not (0 <= h < 1 and 0 <= v < 1):
                        continue
                    index = y * PORTRAIT_SIZE + x
                    z = a[2] + h * az + v * bz
                    if z >= z_buffer[index] or pixels[x, y][3] == 0:
                        continue
                    u_tex = int(density * (tex[0][0] + h * du1 + v * du2))
                    v_tex = int(density * (tex[0][1] + h * dv1 + v * dv2))
                    texel = palette[max(min_u, min(u_tex, max_u)), max(min_v, min(v_tex, max_v))]
                    rgb = tuple(min(255, int(channel * light)) for channel in texel[:3])
                    alpha = texel[3] if len(texel) == 4 else 255
                    if alpha == 255:
                        z_buffer[index] = z
                    background = pixels[x, y]
                    pixels[x, y] = (*[round((fg * alpha + bg * (255 - alpha)) / 255)
                                      for fg, bg in zip(rgb, background[:3])], 255)
    stream = BytesIO()
    output.save(stream, "PNG")
    return stream.getvalue()


def main():
    from skeleton_costume import bake_archer

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--v7", action="store_true", help="Author/check only the 19 creature redesigns and grounded dragon")
    parser.add_argument("--styles", nargs="+", help="Author/check only named styles, preserving every other asset byte")
    args = parser.parse_args()
    designs = json.loads((ASSETS / "humanoid_costumes.json").read_text(encoding="utf-8"))
    heads = json.loads((ASSETS / "humanoid_heads.json").read_text(encoding="utf-8"))
    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    roster = catalog["professions"]
    if "pillager" in roster:
        designs["pillager"] = {"palette": pillager.PALETTES["pillager"]}
    expected_designs = set(roster) | {"ender_dragon_grounded"}
    # Keep the retired costume available for existing saved profiles.
    if int(catalog.get("designVersion", 0)) >= 9:
        expected_designs.add("chicken_jockey")
    if set(designs) != expected_designs:
        raise ValueError("Costume designs must cover the complete roster and the grounded dragon")
    boards = {path.stem.split("-", 1)[1].removesuffix("-3view").replace("-", "_"): path
              for path in CONCEPTS.glob("*-3view.jpg")}
    boards["ender_dragon"] = boards.pop("ender_dragon_soaring")
    monster_boards = {path.stem.split("-", 1)[1].removesuffix("-monster-3view").replace("-", "_"): path
                      for path in MONSTER_CONCEPTS.glob("*-monster-3view.jpg")}
    monster_boards["ender_dragon_grounded"] = monster_boards["ender_dragon"]
    monster_boards.update({style: REFERENCE_BOARDS / f"{style}.jpg" for style in monsters.REFERENCE_AUTHORS})
    selected = set(args.styles) if args.styles else (set(monsters.STYLES) | ({"pillager"} if "pillager" in roster else set())) if args.v7 else None
    if selected is not None and not selected <= set(designs) | set(MOUNT_PALETTES):
        raise ValueError(f"Unknown costume styles: {selected - set(designs) - set(MOUNT_PALETTES)}")
    output = ASSETS / "textures/entity/costume"
    portraits = ASSETS / "textures/gui/costume_portrait"
    if not args.check:
        output.mkdir(parents=True, exist_ok=True)
        portraits.mkdir(parents=True, exist_ok=True)

    def write(target, data):
        if target.is_file() and target.read_bytes() == data:
            return
        if args.check:
            raise ValueError(f"Costume artwork is missing or stale: {target}")
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)

    mesh_path = ASSETS / "costume_meshes.json"
    meshes = json.loads(mesh_path.read_text(encoding="utf-8")) if selected is not None else {}
    for style, design in designs.items():
        if selected is not None and style not in selected:
            continue
        if len(design["palette"]) != 8:
            raise ValueError(f"{style} requires eight base material colors")
        path = output / (style + ".png")
        if style == "skeleton":
            mesh, texture, artwork = bake_archer(boards[style], render_portrait)
            write(ASSETS / "skeleton_archer.json", mesh)
        elif style == "pillager":
            meshes[style], texture = bake_costume(style, pillager.PALETTES[style], boards[style], pillager.model(style))
            artwork = portrait(texture, meshes[style]["bones"])
        elif style in monsters.STYLES:
            author = monsters.author(style)
            alphas = getattr(author, "ALPHAS", {}).get(style)
            bone_alphas = getattr(author, "BONE_ALPHAS", {}).get(style)
            shapes = monsters.model(style)
            meshes[style], texture = bake_costume(style, monsters.palette(style, design["palette"]),
                                                  monster_boards[style], shapes, alphas, bone_alphas)
            monster_metadata(meshes[style], style, shapes)
            # A face stays legible in the small HUD slot. The three heads of the Wither frame it together.
            head_crop = style in {"panda", "blaze", "creeper", "charged_creeper", "silverfish"}
            artwork = portrait(texture, meshes[style]["bones"], whole=not head_crop)
        else:
            meshes[style], texture = bake_costume(style, retained_palette(style, design["palette"]),
                                                  boards[style], humanoid(style, design, heads),
                                                  extra_materials=retained_materials(style))
            retained_metadata(meshes[style], style)
            artwork = portrait(texture, meshes[style]["bones"])
        write(path, texture)
        write(portraits / path.name, artwork)
        if style in monsters.REFERENCE_AUTHORS:
            write(ASSETS / "textures/item/portrait" / path.name, artwork)
            for target, data in portrait_item_outputs(style).items():
                write(target, data)
    for style, palette in MOUNT_PALETTES.items():
        if selected is not None and style not in selected:
            continue
        board = boards["chicken_jockey"] if style == "chicken_mount" else boards[style]
        meshes[style], texture = bake_costume(style, retained_palette(style, palette), board, mount(style),
                                              extra_materials=retained_materials(style))
        retained_metadata(meshes[style], style)
        write(output / (style + ".png"), texture)
    write(mesh_path, mesh_bytes(meshes))
    white = BytesIO()
    Image.new("RGBA", (1, 1), (255, 255, 255, 255)).save(white, "PNG")
    write(ASSETS / "textures/entity/costume/hit_flash_white.png", white.getvalue())
    if "pillager" in roster and (selected is None or "pillager" in selected):
        write(ASSETS / "textures/item/portrait/pillager.png", (portraits / "pillager.png").read_bytes())
        for target, data in pillager_json_outputs().items():
            write(target, data)
    print(f"{len(roster)} heroes, {len(designs)} costumes, {len(MOUNT_PALETTES)} mounts and circular portraits verified")


if __name__ == "__main__":
    main()
