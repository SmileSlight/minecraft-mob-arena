"""Draw three textured views of the eight released costumes beside their reference boards.

Requires Pillow and NumPy. Reads the packaged meshes and atlases; never writes game assets.
"""
import argparse
from dataclasses import dataclass
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from hero_costumes import costume_faces, transform


ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "fullmod/src/main/resources/assets/mobarena"
REFERENCES = ROOT / "docs/art-concepts-v7-monsters/reference-updates/eight-heroes"
DESTINATION = ROOT / "docs/acceptance/v9/eight-costumes"
HEROES = {"panda": "熊猫", "blaze": "烈焰人", "creeper": "苦力怕", "charged_creeper": "闪电苦力怕",
          "slime": "史莱姆", "magma_cube": "岩浆怪", "silverfish": "蠹虫", "wither": "凋零"}
FRONT_ANGLES = {"blaze": -7, "charged_creeper": -25, "creeper": -25, "magma_cube": -20,
                "panda": -4, "silverfish": -28, "slime": -8, "wither": -5}
PITCH = 12
FRAME = (408, 380)
BACKGROUND = "#20282c"
FOREGROUND = "#eff4f1"
SECONDARY = "#c0ceca"


@dataclass
class Face:
    vertices: np.ndarray
    uv: np.ndarray
    diffuse: float
    translucent: bool


def geometry(entry):
    matrices = {}

    def matrix(name):
        if name not in matrices:
            bone = entry["bones"][name]
            origin = np.array(transform((0, 0, 0), bone))
            local = np.eye(4)
            local[:3, :3] = (np.array([transform(axis, bone) for axis in np.eye(3)]) - origin).T
            local[:3, 3] = origin
            matrices[name] = matrix(bone["parent"]) @ local if bone["parent"] else local
        return matrices[name]

    passes = {(bone, index): group for group in entry["renderPasses"]
              for bone, indices in group["boxes"].items() for index in indices}
    faces = []
    key_light = np.array([-.34, -.76, -.54])
    key_light /= np.linalg.norm(key_light)
    for name, bone in entry["bones"].items():
        pose = matrix(name)
        for index, row in enumerate(bone["boxes"]):
            group = passes[name, index]
            shaped = str(index) in bone.get("corners", {})
            for side, (points, u, v, width, height, _, _) in enumerate(costume_faces(bone, index, row)):
                vertices = np.array(points) @ pose[:3, :3].T + pose[:3, 3]
                normal = -np.cross(vertices[2] - vertices[0], vertices[3] - vertices[1])
                if side == 5:
                    normal *= -1
                length = np.linalg.norm(normal)
                if length < 1e-9:
                    continue
                diffuse = 1.0 if group["emissive"] else .84 + .29 * max(0., normal @ key_light / length)
                u, v = u + row[0], v + row[1]
                uv = np.array([(u, v), (u + width, v), (u + width, v + height), (u, v + height)])
                if shaped:
                    order = [2, 3, 0, 1] if side == 5 else [1, 0, 3, 2]
                    vertices, uv = vertices[order], uv[order]
                faces.append(Face(vertices, uv, diffuse, group["blend"] == "translucent"))
    return faces


def projection(yaw):
    a, b = math.radians(yaw), math.radians(PITCH)
    ca, sa, cb, sb = math.cos(a), math.sin(a), math.cos(b), math.sin(b)
    return np.array([[ca, 0, -sa], [-sb * sa, cb, -sb * ca], [cb * sa, sb, cb * ca]])


def background(width, height):
    y, x = np.ogrid[:height, :width]
    glow = np.maximum(0, 1 - ((x - .46 * width) / (.8 * width)) ** 2 - ((y - .4 * height) / height) ** 2)
    return (np.array([28, 36, 40]) + glow[:, :, None] * [15, 18, 18]).astype(np.uint8)


def draw_triangle(image, depth, vertices, uv, face, atlas, density, limits):
    lower = np.maximum(0, np.floor(vertices[:, :2].min(axis=0)).astype(int))
    upper = np.minimum([image.shape[1], image.shape[0]], np.ceil(vertices[:, :2].max(axis=0)).astype(int))
    if np.any(upper <= lower):
        return
    left, top = lower
    right, bottom = upper
    a, b, c = vertices
    e, f = b - a, c - a
    determinant = e[0] * f[1] - e[1] * f[0]
    if abs(determinant) < 1.e-7:
        return
    y, x = np.ogrid[top:bottom, left:right]
    x, y = x + .5 - a[0], y + .5 - a[1]
    h, v = (x * f[1] - y * f[0]) / determinant, (e[0] * y - e[1] * x) / determinant
    z = a[2] + h * e[2] + v * f[2]
    region_depth = depth[top:bottom, left:right]
    valid = (z < region_depth)
    for weight, edge in ((1 - h - v, c - b), (h, a - c), (v, b - a)):
        dx, dy = edge[:2] * (1 if determinant > 0 else -1)
        closed = dy < -1e-9 or (abs(dy) <= 1e-9 and dx > 0)
        valid &= weight >= -1e-9 if closed else weight > 1e-9
    if not valid.any():
        return
    uvs = (uv[0] + h[valid, None] * (uv[1] - uv[0]) + v[valid, None] * (uv[2] - uv[0])) * density
    pixels = np.clip(np.floor(uvs).astype(int), *limits)
    texels = atlas[pixels[:, 1], pixels[:, 0]]
    rgb = np.minimum(255, texels[:, :3] * face.diffuse)
    region = image[top:bottom, left:right]
    if face.translucent:
        opacity = texels[:, 3:4] / 255.
        region[valid] = np.rint(rgb * opacity + region[valid] * (1 - opacity))
    else:
        region[valid] = np.rint(rgb)
        region_depth[valid] = z[valid]


def views(style, entry, texture):
    faces = geometry(entry)
    positions = np.array([face.vertices for face in faces])
    atlas = np.asarray(texture.convert("RGBA"))
    density = np.array([texture.width / entry["width"], texture.height / entry["height"]])
    projections = [positions @ projection(yaw).T for yaw in (FRONT_ANGLES[style], -84, 180)]
    envelopes = [(p.min(axis=(0, 1)), p.max(axis=(0, 1))) for p in projections]
    width, height = FRAME
    scale = min(min((width - 30)/(hi[0] - lo[0]), (height - 28)/(hi[1] - lo[1])) for lo, hi in envelopes)
    result = []
    for projected, (lo, hi) in zip(projections, envelopes):
        projected[:, :, :2] = (projected[:, :, :2] - (lo[:2] + hi[:2]) / 2) * scale + [width / 2, height / 2]
        depth = np.full((height, width), np.inf)
        image = background(width, height)
        # The solid core writes depth first. The shell and translucent trim composite far-to-near.
        order = sorted(range(len(faces)), key=lambda i: (faces[i].translucent,
                       -projected[i, :, 2].mean() if faces[i].translucent else 0))
        for i in order:
            face = faces[i]
            lo_uv = np.maximum(0, np.floor(face.uv.min(axis=0) * density).astype(int))
            hi_uv = np.minimum([texture.width - 1, texture.height - 1], np.ceil(face.uv.max(axis=0) * density).astype(int) - 1)
            for tri in ([0, 1, 2], [0, 2, 3]):
                draw_triangle(image, depth, projected[i][tri], face.uv[tri], face, atlas, density, (lo_uv, hi_uv))
        result.append(Image.fromarray(image))
    return result


def font(size):
    for path in ("C:/Windows/Fonts/msyh.ttc", "/System/Library/Fonts/PingFang.ttc",
                 "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"):
        if Path(path).is_file():
            return ImageFont.truetype(path, size)
    raise RuntimeError("A Chinese font is required: Microsoft YaHei, PingFang, or Noto Sans CJK")


def card(style, renders, reference):
    board = Image.new("RGB", (1280, 1276), BACKGROUND)
    draw = ImageDraw.Draw(board)
    draw.text((27, 15), HEROES[style], fill=FOREGROUND, font=font(33))
    draw.text((1248, 31), "参考原图", anchor="ra", fill=SECONDARY, font=font(20))
    board.paste(reference.resize((1280, 720), Image.Resampling.LANCZOS), (0, 74))
    draw.text((27, 811), "模组模型与贴图", font=font(25), fill=FOREGROUND)
    draw.text((1248, 819), "静态姿态  ·  模型空间渲染", anchor="ra", font=font(16), fill=SECONDARY)
    for i, (render, title) in enumerate(zip(renders, ("正面", "侧面", "背面"))):
        x = 18 + 418 * i
        board.paste(render, (x, 858))
        draw.text((x + FRAME[0]/2, 1240), title, anchor="ma", font=font(16), fill=SECONDARY)
    return board


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--assets", type=Path, default=ASSETS, help="Optional staged assets/mobarena directory")
    parser.add_argument("--output", type=Path, default=DESTINATION)
    parser.add_argument("--styles", nargs="+", choices=HEROES, default=list(HEROES))
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    entries = json.loads((args.assets / "costume_meshes.json").read_text(encoding="utf-8"))
    preview = {}
    for style in args.styles:
        with Image.open(args.assets / "textures/entity/costume" / (style + ".png")) as texture:
            renders = views(style, entries[style], texture)
        preview[style] = renders[0]
        with Image.open(REFERENCES / (style + ".jpg")) as reference:
            card(style, renders, reference).save(args.output / (style + ".jpg"), quality=93, subsampling=0)
        print(style, flush=True)
    if len(preview) == len(HEROES):
        overview = Image.new("RGB", (4*FRAME[0]+5*12, 890), BACKGROUND)
        draw = ImageDraw.Draw(overview)
        draw.text((16, 8), "英雄时装", font=font(27), fill=FOREGROUND)
        draw.text((overview.width-18, 16), "模组模型与贴图  ·  正面", anchor="ra", font=font(17), fill=SECONDARY)
        for i, style in enumerate(HEROES):
            x, y = 12+(i%4)*(FRAME[0]+12), 56+(i//4)*412
            overview.paste(preview[style], (x, y))
            draw.text((x+10, y+378), HEROES[style], font=font(18), fill=FOREGROUND)
        overview.save(args.output / "overview.jpg", quality=94, subsampling=0)


if __name__ == "__main__":
    main()
