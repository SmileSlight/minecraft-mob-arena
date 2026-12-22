"""Read the project costume atlases into the bone/face data described by CONTRACT.md.

All public operations work on fresh objects. They never update the original models.
"""
from functools import cache
from io import BytesIO
import json
from pathlib import Path
import sys

from PIL import Image

ART = Path(__file__).resolve().parent.parent
ASSETS = ART.parent / "src/main/resources/assets/mobarena"
TEXTURES = ASSETS / "textures/entity/costume"
RIDERS = frozenset(("spider_jockey", "skeleton_horse_rider"))


def _read(path):
    return json.loads(path.read_text(encoding="utf8"))


@cache
def _library():
    shapes = _read(ASSETS / "costume_meshes.json")
    shapes["skeleton"] = _read(ASSETS / "skeleton_archer.json")
    for path in sorted((ASSETS / "costume_expansion").glob("*.json")):
        shapes[path.stem] = _read(path)
    # Same patch semantics as HumanoidCostumes.load. A replacement with its own
    # UV layout must not retain bones that referenced the former atlas.
    for path in sorted((ASSETS / "costume_extensions").glob("*.json")):
        extra = _read(path)
        if "width" in extra:
            shapes[path.stem] = extra
        else:
            shapes[path.stem]["bones"].update(extra["bones"])
            if "renderPasses" in extra:
                shapes[path.stem]["renderPasses"] = extra["renderPasses"]
    return shapes


@cache
def _dragon_texture(hero):
    # The regular texture file in the runtime is UV-mapped to a triangle mesh.
    # Repaint the block rig with its matching, project-authored scale swatches.
    sys.path.insert(0, str(ART))
    try:
        from hero_costumes import bake_costume
        from v7_monster_shapes import model, palette
        mesh, data = bake_costume(hero, palette(hero, None), None, model(hero))
        original = _library()[hero]
        if any(mesh[k] != original[k] for k in ("width", "height")):
            raise ValueError(f"Dragon atlas mismatch: {hero}")
        return data
    finally:
        sys.path.pop(0)


def _vertices(lo, hi):
    return [[hi[i] if n & bit else lo[i] for i, bit in enumerate((4, 2, 1))]
            for n in range(8)]


def box(lo, hi, color):
    """Construct a uniformly painted local cuboid, e.g. a weapon grip."""
    return {"v": _vertices(lo, hi), "c": [color] * 6}


def _rects(row):
    u, v, _, _, _, w, h, d = row
    # Minecraft unfolded cube net in -X,+X,-Y,+Y,-Z,+Z order.
    return ((u, v + d, d, h), (u + d + w, v + d, d, h),
            (u + d, v, w, d), (u + d + w, v, w, d),
            (u + d, v + d, w, h), (u + 2 * d + w, v + d, w, h))


def _sampler(texture, shape):
    pixels = texture.load()
    sx = texture.width / shape["width"]
    sy = texture.height / shape["height"]
    xmax = texture.width - 1
    ymax = texture.height - 1

    def color(u, v, width, height):
        # Keep taps inside the face so fractional UV islands never borrow
        # their neighbours' colours. Preserve authored opacity on gel and glass.
        taps = [pixels[min(xmax, int((u + width * x) * sx)),
                       min(ymax, int((v + height * y) * sy))]
                for x, y in ((.5, .5), (.22, .22), (.78, .22), (.22, .78), (.78, .78))]
        values = [p for p in taps if p[3]]
        if not values:
            return None
        channels = [round(sum(t) / len(values)) for t in zip(*values)]
        return "#" + bytes(channels[:3] if channels[3] == 255 else channels).hex()
    return color


def _part(row, corners, sample):
    points = [list(p) for p in corners] if corners is not None else _vertices(
        row[2:5], [round(row[d] + row[d + 3], 6) for d in (2, 3, 4)])
    colors = [sample(*rect) for rect in _rects(row)]
    # A paper-thin cap can cover less than one texel. Match adjacent material
    # rather than introducing a black edge or a hole into the costume.
    skin = colors[4] or next((c for c in colors if c), "#00000000")
    return {"v": points, "c": [c or skin for c in colors]}


def _ordered(bones):
    result = {}
    stack = set()

    def visit(name):
        if name in result:
            return
        if name in stack:
            raise ValueError(f"Loop in armature at {name}")
        stack.add(name)
        parent = bones[name]["parent"]
        if parent is not None:
            visit(parent)
        result[name] = bones[name]
        stack.remove(name)

    for name in bones:
        visit(name)
    return result


def raw(hero):
    """Return a fresh bone dictionary, including the ground-space root."""
    shape = _library()[hero]
    source = (BytesIO(_dragon_texture(hero)) if hero in ("ender_dragon", "ender_dragon_grounded")
              else TEXTURES / (hero + ".png"))
    bones = {"root": {"parent": None, "offset": [0, 24, 0],
                      "rotation": [0, 0, 0], "boxes": []}}
    with Image.open(source) as atlas:
        sample = _sampler(atlas.convert("RGBA"), shape)
        for name, node in shape["bones"].items():
            offset = list(node.get("offset", node.get("pivot")))
            if node["parent"] is None:
                offset[1] -= 24
            corners = node.get("corners", {})
            bones[name] = {
                "parent": node["parent"] or "root",
                "offset": offset, "rotation": list(node["rotation"]),
                "boxes": [_part(row, corners.get(str(i)), sample)
                          for i, row in enumerate(node["boxes"])]}
    if hero == 'slime':
        from math import atan2, tau
        groups = [[] for _ in range(5)]
        for cell in bones["bubbles"]["boxes"]:
            x, _, z = [sum(axis) for axis in zip(*cell["v"])]
            groups[round(atan2(x,-z)*5/tau)%5].append(cell)
        bones["bubbles"]["boxes"]=[]
        for i, cells in enumerate(groups):
            bones["bubble_"+str(i)]={"parent":"bubbles", "offset":[0,0,0], "rotation":[0,0,0], "boxes":cells}
    return _ordered(bones)


def build(hero):
    """Combine a costume with its articulated limbs, mount and hand gear."""
    bones = raw(hero)
    if _library()[hero].get("rig") != "monster" and not hero.endswith("_mount"):
        import humanoid
        import weapons
        humanoid.adapt(hero, bones)
        if hero in RIDERS:
            import mounts
            mounts.adapt(hero, bones)
        weapons.equip(hero, bones)
    return {"bones": _ordered(bones)}
