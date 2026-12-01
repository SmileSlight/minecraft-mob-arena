#!/usr/bin/env python3
"""
Builds v10 Batch-1 hero emissive costume textures and enhanced emissive weapon/block models:
  01. skeleton         - Pale cyan-emerald soul-fire eyes + left-hand recurve bone bow emissive string & limb runes
  02. zombie           - Heterochromatic eyes (toxic green right / blood red left) + chest rot-vein glow
  03. drowned          - Bioluminescent abyssal cyan eyes, chest/forearm prismarine fissures + glowing trident tines
  04. zombified_piglin - Molten gold revenge eye + glowing chain accents + molten rune golden broadsword
  05. enderman         - Violet-magenta rift eyes, chest void core, void rift claws + W1 3D obsidian shadow_block
  06. pillager         - Ominous banner crimson skull rune + 4th finale cartridge glow + 4-chamber crossbow/cannon lights
"""
from __future__ import annotations

import json
import math
from pathlib import Path
from PIL import Image
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/mobarena"
COSTUME_TEX_DIR = ASSETS / "textures/entity/costume"
WEAPON_MODEL_DIR = ASSETS / "models/item/weapon"
WEAPON_TEX_DIR = ASSETS / "textures/item/weapon"
ITEMS_DIR = ASSETS / "items"


def box_uv_rects(box: list[float], sx: int, sy: int, img_w: int, img_h: int) -> dict[str, tuple[int, int, int, int]]:
    """Returns exact pixel rectangles (x0, y0, x1, y1) for standard MC CubeListBuilder 6-face UV layout."""
    u, v, _x, _y, _z, w, h, d = box
    dx, dy, dz = max(1, int(math.floor(w))), max(1, int(math.floor(h))), max(1, int(math.floor(d)))
    faces = {
        "down":  (u + dz + dx, v,      u + dz + 2 * dx, v + dz),
        "up":    (u + dz,      v,      u + dz + dx,     v + dz),
        "west":  (u,           v + dz, u + dz,          v + dz + dy),
        "north": (u + dz,      v + dz, u + dz + dx,     v + dz + dy),  # Front (-Z) in ModelPart space
        "east":  (u + dz + dx, v + dz, u + 2 * dz + dx, v + dz + dy),
        "south": (u + 2 * dz + dx, v + dz, u + 2 * dz + 2 * dx, v + dz + dy),  # Back (+Z)
    }
    clamped = {}
    for k, (x0, y0, x1, y1) in faces.items():
        px0 = max(0, min(img_w, int(round(x0 * sx))))
        py0 = max(0, min(img_h, int(round(y0 * sy))))
        px1 = max(px0 + 1, min(img_w, int(round(x1 * sx))))
        py1 = max(py0 + 1, min(img_h, int(round(y1 * sy))))
        clamped[k] = (px0, py0, px1, py1)
    return clamped


def paint_glow_spot(out: np.ndarray, rect: tuple[int, int, int, int], u_frac: tuple[float, float],
                    v_frac: tuple[float, float], rgb: tuple[int, int, int], intensity: float = 0.88) -> None:
    x0, y0, x1, y1 = rect
    rw, rh = max(1, x1 - x0), max(1, y1 - y0)
    gx0 = x0 + int(round(rw * u_frac[0]))
    gx1 = max(gx0 + 1, x0 + int(round(rw * u_frac[1])))
    gy0 = y0 + int(round(rh * v_frac[0]))
    gy1 = max(gy0 + 1, y0 + int(round(rh * v_frac[1])))
    cx, cy = 0.5 * (gx0 + gx1 - 1), 0.5 * (gy0 + gy1 - 1)
    rx, ry = max(1.0, 0.55 * (gx1 - gx0)), max(1.0, 0.55 * (gy1 - gy0))
    for py in range(max(y0, gy0 - 1), min(y1, gy1 + 2)):
        for px in range(max(x0, gx0 - 1), min(x1, gx1 + 2)):
            dist = math.hypot((px - cx) / rx, (py - cy) / ry)
            falloff = max(0.0, 1.0 - 0.55 * dist * dist)
            if falloff <= 0.05:
                continue
            a = min(255, int(round(255 * intensity * falloff)))
            if a > out[py, px, 3]:
                out[py, px, 0] = int(round(rgb[0] * (0.72 + 0.28 * falloff)))
                out[py, px, 1] = int(round(rgb[1] * (0.72 + 0.28 * falloff)))
                out[py, px, 2] = int(round(rgb[2] * (0.72 + 0.28 * falloff)))
                out[py, px, 3] = a


def light_box_faces(out: np.ndarray, base_rgb: np.ndarray, rect_map: dict[str, tuple[int, int, int, int]],
                    faces: tuple[str, ...], tint_rgb: tuple[int, int, int], alpha: int = 215,
                    luma_boost: float = 0.35) -> None:
    for fname in faces:
        x0, y0, x1, y1 = rect_map[fname]
        src = base_rgb[y0:y1, x0:x1].astype(np.float32) / 255.0
        luma = 0.299 * src[:, :, 0] + 0.587 * src[:, :, 1] + 0.114 * src[:, :, 2]
        factor = np.clip(luma_boost + (1.0 - luma_boost) * np.clip(luma * 1.45, 0.2, 1.0), 0.25, 1.0)
        for c in range(3):
            out[y0:y1, x0:x1, c] = np.maximum(
                out[y0:y1, x0:x1, c],
                np.clip(np.round(tint_rgb[c] * factor), 0, 255).astype(np.uint8),
            )
        out[y0:y1, x0:x1, 3] = np.maximum(out[y0:y1, x0:x1, 3], int(alpha))


def build_emissive_textures() -> None:
    meshes = json.loads((ASSETS / "costume_meshes.json").read_text(encoding="utf-8"))
    archer = json.loads((ASSETS / "skeleton_archer.json").read_text(encoding="utf-8"))

    # ------------------------------------------------------------------
    # 01. SKELETON: Pale soul-emerald eye socket flames (#8CFCE0)
    # ------------------------------------------------------------------
    skel_img = np.array(Image.open(COSTUME_TEX_DIR / "skeleton.png").convert("RGB"))
    h, w, _ = skel_img.shape
    sx, sy = int(round(w / archer["width"])), int(round(h / archer["height"]))
    out = np.zeros((h, w, 4), dtype=np.uint8)
    eye_backing = archer["bones"]["head"]["boxes"][8]  # (-3.08, -4.44, -2.12, 6.16, 2.87, 0.34)
    rects = box_uv_rects(eye_backing, sx, sy, w, h)
    # Right eye & Left eye centered inside socket openings on north face
    paint_glow_spot(out, rects["north"], (0.14, 0.36), (0.18, 0.56), (146, 252, 226), 0.90)
    paint_glow_spot(out, rects["north"], (0.64, 0.86), (0.18, 0.56), (146, 252, 226), 0.90)
    Image.fromarray(out, "RGBA").save(COSTUME_TEX_DIR / "skeleton_emissive.png")

    # ------------------------------------------------------------------
    # 02. ZOMBIE: Heterochromatic eyes (right=#84FC44, left=#E02838) + chest rot glow
    # ------------------------------------------------------------------
    zom_spec = meshes["zombie"]
    zom_img = np.array(Image.open(COSTUME_TEX_DIR / "zombie.png").convert("RGB"))
    h, w, _ = zom_img.shape
    sx, sy = int(round(w / zom_spec["width"])), int(round(h / zom_spec["height"]))
    out = np.zeros((h, w, 4), dtype=np.uint8)
    r_eye = box_uv_rects(zom_spec["bones"]["head"]["boxes"][7], sx, sy, w, h)
    l_eye = box_uv_rects(zom_spec["bones"]["head"]["boxes"][10], sx, sy, w, h)
    # In ModelPart X: negative X is character's right eye (toxic green), positive X is character's left eye (blood red)!
    paint_glow_spot(out, r_eye["north"], (0.22, 0.72), (0.18, 0.82), (132, 252, 68), 0.92)
    paint_glow_spot(out, l_eye["north"], (0.28, 0.78), (0.18, 0.82), (226, 40, 56), 0.92)
    # Chest cavity necrotic veins: scan front-torso boxes for recessed/rib fissure pixels & add eerie green pulse
    torso_front = box_uv_rects(zom_spec["bones"]["body"]["boxes"][0], sx, sy, w, h)["north"]
    paint_glow_spot(out, torso_front, (0.30, 0.70), (0.22, 0.34), (108, 236, 58), 0.68)
    paint_glow_spot(out, torso_front, (0.34, 0.66), (0.40, 0.52), (108, 236, 58), 0.65)
    paint_glow_spot(out, torso_front, (0.38, 0.62), (0.58, 0.68), (96, 220, 52), 0.58)
    Image.fromarray(out, "RGBA").save(COSTUME_TEX_DIR / "zombie_emissive.png")

    # ------------------------------------------------------------------
    # 03. DROWNED: Abyssal cyan eyes (#1CE8FF), mouth glow, chest & forearm sea-lantern fissures
    # ------------------------------------------------------------------
    drw_spec = meshes["drowned"]
    drw_img = np.array(Image.open(COSTUME_TEX_DIR / "drowned.png").convert("RGB"))
    h, w, _ = drw_img.shape
    sx, sy = int(round(w / drw_spec["width"])), int(round(h / drw_spec["height"]))
    out = np.zeros((h, w, 4), dtype=np.uint8)
    # Eyes (head[2] & head[6]) + mouth glow (head[10])
    for idx in (2, 6):
        light_box_faces(out, drw_img, box_uv_rects(drw_spec["bones"]["head"]["boxes"][idx], sx, sy, w, h),
                        ("north", "west", "east", "up", "down"), (28, 232, 255), 235, 0.65)
    mouth_rect = box_uv_rects(drw_spec["bones"]["head"]["boxes"][10], sx, sy, w, h)["north"]
    paint_glow_spot(out, mouth_rect, (0.28, 0.72), (0.22, 0.78), (28, 224, 250), 0.78)
    # Scan body, right_arm, left_arm for bright prismarine/cyan pixels (G > 145 and B > 140) + chest rib glow
    for bname in ("body", "right_arm", "left_arm"):
        for box in drw_spec["bones"][bname]["boxes"]:
            rmap = box_uv_rects(box, sx, sy, w, h)
            for fname in ("north", "west", "east", "south"):
                x0, y0, x1, y1 = rmap[fname]
                patch = drw_img[y0:y1, x0:x1]
                mask = (patch[:, :, 1] > 142) & (patch[:, :, 2] > 136) & ((patch[:, :, 1].astype(int) - patch[:, :, 0].astype(int)) > 35)
                if np.any(mask):
                    out[y0:y1, x0:x1, 0] = np.where(mask, 28, out[y0:y1, x0:x1, 0])
                    out[y0:y1, x0:x1, 1] = np.where(mask, 228, out[y0:y1, x0:x1, 1])
                    out[y0:y1, x0:x1, 2] = np.where(mask, 255, out[y0:y1, x0:x1, 2])
                    out[y0:y1, x0:x1, 3] = np.where(mask, 210, out[y0:y1, x0:x1, 3])
    chest_front = box_uv_rects(drw_spec["bones"]["body"]["boxes"][0], sx, sy, w, h)["north"]
    paint_glow_spot(out, chest_front, (0.34, 0.66), (0.24, 0.34), (28, 232, 255), 0.72)
    paint_glow_spot(out, chest_front, (0.36, 0.64), (0.40, 0.50), (28, 232, 255), 0.68)
    for arm_name in ("right_arm", "left_arm"):
        arm_r = box_uv_rects(drw_spec["bones"][arm_name]["boxes"][0], sx, sy, w, h)
        for fn in ("north", "west", "east"):
            paint_glow_spot(out, arm_r[fn], (0.32, 0.68), (0.52, 0.84), (28, 226, 255), 0.66)
    Image.fromarray(out, "RGBA").save(COSTUME_TEX_DIR / "drowned_emissive.png")

    # ------------------------------------------------------------------
    # 04. ZOMBIFIED PIGLIN: Blazing amber-gold left eye (#FFAE38) + glowing chain links
    # ------------------------------------------------------------------
    zp_spec = meshes["zombified_piglin"]
    zp_img = np.array(Image.open(COSTUME_TEX_DIR / "zombified_piglin.png").convert("RGB"))
    h, w, _ = zp_img.shape
    sx, sy = int(round(w / zp_spec["width"])), int(round(h / zp_spec["height"]))
    out = np.zeros((h, w, 4), dtype=np.uint8)
    # Left skull eye socket (character's left side x > 0, front face of head[2] / head[0])
    for idx, box in enumerate(zp_spec["bones"]["head"]["boxes"]):
        _u, _v, bx, by, bz, bw, bh, _bd = box
        # Any small front eye box on +X side or warm gold pixel in head
        rmap = box_uv_rects(box, sx, sy, w, h)
        x0, y0, x1, y1 = rmap["north"]
        patch = zp_img[y0:y1, x0:x1]
        warm = (patch[:, :, 0] > 165) & (patch[:, :, 1] > 105) & (patch[:, :, 2] < 110)
        if np.any(warm):
            out[y0:y1, x0:x1, 0] = np.where(warm, 255, out[y0:y1, x0:x1, 0])
            out[y0:y1, x0:x1, 1] = np.where(warm, 174, out[y0:y1, x0:x1, 1])
            out[y0:y1, x0:x1, 2] = np.where(warm, 56, out[y0:y1, x0:x1, 2])
            out[y0:y1, x0:x1, 3] = np.where(warm, 235, out[y0:y1, x0:x1, 3])
    # Guarantee crisp left revenge eye spot on head[2] (left half of face: x=0..4, y=-8.15..-0.05)
    left_face = box_uv_rects(zp_spec["bones"]["head"]["boxes"][2], sx, sy, w, h)["north"]
    paint_glow_spot(out, left_face, (0.34, 0.66), (0.44, 0.60), (255, 174, 56), 0.94)
    # Glowing molten gold highlights on left arm & body chain links
    for bname, bone in zp_spec["bones"].items():
        if bname.startswith("chain_") or bname == "left_arm":
            for box in bone["boxes"]:
                rmap = box_uv_rects(box, sx, sy, w, h)
                for fn in ("north", "south", "west", "east", "up", "down"):
                    x0, y0, x1, y1 = rmap[fn]
                    patch = zp_img[y0:y1, x0:x1]
                    gold_mask = (patch[:, :, 0] > 155) & (patch[:, :, 1] > 105) & ((patch[:, :, 0].astype(int) - patch[:, :, 2].astype(int)) > 65)
                    if np.any(gold_mask):
                        out[y0:y1, x0:x1, 0] = np.where(gold_mask, 232, out[y0:y1, x0:x1, 0])
                        out[y0:y1, x0:x1, 1] = np.where(gold_mask, 146, out[y0:y1, x0:x1, 1])
                        out[y0:y1, x0:x1, 2] = np.where(gold_mask, 38, out[y0:y1, x0:x1, 2])
                        out[y0:y1, x0:x1, 3] = np.where(gold_mask, 175, out[y0:y1, x0:x1, 3])
    Image.fromarray(out, "RGBA").save(COSTUME_TEX_DIR / "zombified_piglin_emissive.png")

    # ------------------------------------------------------------------
    # 05. ENDERMAN: Vivid violet-magenta rift eyes (#E066FF), chest void core, void claws & fissures
    # ------------------------------------------------------------------
    end_spec = meshes["enderman"]
    end_img = np.array(Image.open(COSTUME_TEX_DIR / "enderman.png").convert("RGB"))
    h, w, _ = end_img.shape
    sx, sy = int(round(w / end_spec["width"])), int(round(h / end_spec["height"]))
    out = np.zeros((h, w, 4), dtype=np.uint8)
    # Scan all bones for violet/magenta glow pixels (R > 105 and B > 125)
    for bname, bone in end_spec["bones"].items():
        for box in bone["boxes"]:
            rmap = box_uv_rects(box, sx, sy, w, h)
            for fn in ("north", "south", "west", "east", "up", "down"):
                x0, y0, x1, y1 = rmap[fn]
                patch = end_img[y0:y1, x0:x1]
                violet = (patch[:, :, 2] > 115) & (patch[:, :, 0] > 90) & ((patch[:, :, 2].astype(int) - patch[:, :, 1].astype(int)) > 35)
                if np.any(violet):
                    out[y0:y1, x0:x1, 0] = np.where(violet, 224, out[y0:y1, x0:x1, 0])
                    out[y0:y1, x0:x1, 1] = np.where(violet, 96, out[y0:y1, x0:x1, 1])
                    out[y0:y1, x0:x1, 2] = np.where(violet, 255, out[y0:y1, x0:x1, 2])
                    out[y0:y1, x0:x1, 3] = np.where(violet, 225, out[y0:y1, x0:x1, 3])
    # Explicit crisp horizontal Enderman rift eyes on head[0], chest insignia core, and void claw tips!
    end_head = box_uv_rects(end_spec["bones"]["head"]["boxes"][0], sx, sy, w, h)["north"]
    paint_glow_spot(out, end_head, (0.10, 0.42), (0.50, 0.68), (228, 102, 255), 0.95)
    paint_glow_spot(out, end_head, (0.58, 0.90), (0.50, 0.68), (228, 102, 255), 0.95)
    if "insignia" in end_spec["bones"]:
        for box in end_spec["bones"]["insignia"]["boxes"]:
            light_box_faces(out, end_img, box_uv_rects(box, sx, sy, w, h),
                            ("north", "west", "east", "up", "down"), (220, 88, 255), 220, 0.55)
    for bname, bone in end_spec["bones"].items():
        if bname.startswith(("void_finger_", "void_thumb_", "void_rune_", "void_back_fissure_")):
            for box in bone["boxes"]:
                light_box_faces(out, end_img, box_uv_rects(box, sx, sy, w, h),
                                ("north", "south", "west", "east", "up", "down"), (214, 78, 255), 205, 0.50)
    Image.fromarray(out, "RGBA").save(COSTUME_TEX_DIR / "enderman_emissive.png")

    # ------------------------------------------------------------------
    # 06. PILLAGER: Ominous banner skull rune (#DC2E3E) + 4th finale cartridge warhead (#FF5A28)
    # ------------------------------------------------------------------
    pil_spec = meshes["pillager"]
    pil_img = np.array(Image.open(COSTUME_TEX_DIR / "pillager.png").convert("RGB"))
    h, w, _ = pil_img.shape
    sx, sy = int(round(w / pil_spec["width"])), int(round(h / pil_spec["height"]))
    out = np.zeros((h, w, 4), dtype=np.uint8)
    # Ominous banner skull rune boxes (indices >= 9 are the sculpted skull emblem!) + crimson trim (1..8)
    for idx, box in enumerate(pil_spec["bones"]["ominous_banner"]["boxes"]):
        if idx == 0:
            continue
        rmap = box_uv_rects(box, sx, sy, w, h)
        col = (224, 48, 62) if idx >= 9 else (175, 34, 46)
        alpha = 205 if idx >= 9 else 140
        light_box_faces(out, pil_img, rmap, ("north", "south", "west", "east"), col, alpha, 0.55)
    # 4th finale cartridge glowing crimson warhead (finale_cartridge[0, 4, 5, 6])
    for idx in (0, 4, 5, 6):
        if idx < len(pil_spec["bones"]["finale_cartridge"]["boxes"]):
            rmap = box_uv_rects(pil_spec["bones"]["finale_cartridge"]["boxes"][idx], sx, sy, w, h)
            light_box_faces(out, pil_img, rmap, ("north", "south", "west", "east", "up", "down"), (255, 88, 42), 215, 0.55)
    Image.fromarray(out, "RGBA").save(COSTUME_TEX_DIR / "pillager_emissive.png")
    print("Generated all 6 Batch-1 *_emissive.png costume textures.")


def make_solid_png(path: Path, size: int, rgba_a: tuple[int, int, int, int], rgba_b: tuple[int, int, int, int]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    arr = np.zeros((size, size, 4), dtype=np.uint8)
    for y in range(size):
        for x in range(size):
            checker = ((x // 2 + y // 2) % 2) == 0
            arr[y, x] = rgba_a if checker else rgba_b
    Image.fromarray(arr, "RGBA").save(path)


def upgrade_weapons() -> None:
    # 1. SKELETON: Left-hand bone recurve bow with glowing soul-emerald bowstring & limb runes
    make_solid_png(WEAPON_TEX_DIR / "skeleton/soul_glow.png", 16, (168, 255, 232, 255), (122, 242, 214, 255))
    skel_dir = WEAPON_MODEL_DIR / "skeleton"
    for model_path in sorted(skel_dir.glob("*.json")):
        data = json.loads(model_path.read_text(encoding="utf-8"))
        if "elements" not in data:
            continue
        is_charged = "charged" in model_path.stem
        textures = data.setdefault("textures", {})
        textures["soul_glow"] = "mobarena:item/weapon/skeleton/soul_glow"
        for idx, elem in enumerate(data["elements"]):
            z0, z1 = elem["from"][2], elem["to"][2]
            w_x = elem["to"][0] - elem["from"][0]
            # Thin string segments (w_x < 0.25 and z0 > 11.0) + inner limb rune strips (indices 8,10,12,14,19,21,23,25)
            is_string = w_x < 0.25 and z0 > 11.0
            is_limb_rune = idx in (10, 12, 21, 23) or (is_charged and idx in (8, 14, 19, 25, 32, 33, 34))
            if is_string or is_limb_rune:
                elem["light_emission"] = 15
                elem["shade"] = False
                if is_string:
                    for face in elem["faces"].values():
                        face["texture"] = "#soul_glow"
        model_path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")

    # 2. DROWNED: Right-hand prismarine trident with full-bright bioluminescent cyan 3-prong tines
    drw_shape_path = WEAPON_MODEL_DIR / "drowned/shape.json"
    drw_shape = json.loads(drw_shape_path.read_text(encoding="utf-8"))
    for elem in drw_shape.get("elements", []):
        # Upper trident crown & three glowing prismarine prongs (y_to >= 11.0)
        if elem["to"][1] >= 11.5:
            tex = next(iter(elem["faces"].values()))["texture"]
            if tex in ("#surface_1", "#surface_3"):
                elem["light_emission"] = 15
                elem["shade"] = False
    drw_shape_path.write_text(json.dumps(drw_shape, indent=2) + "\n", encoding="utf-8")

    # 3. ZOMBIFIED PIGLIN: Old Golden Broadsword with molten gold rune fissure along blade center
    make_solid_png(WEAPON_TEX_DIR / "zombified_piglin/molten_rune.png", 16, (255, 196, 68, 255), (255, 138, 28, 255))
    zp_dir = WEAPON_MODEL_DIR / "zombified_piglin"
    for zp_file in zp_dir.glob("*.json"):
        d = json.loads(zp_file.read_text(encoding="utf-8"))
        if "textures" in d:
            d["textures"]["molten_rune"] = "mobarena:item/weapon/zombified_piglin/molten_rune"
            zp_file.write_text(json.dumps(d, indent=2) + "\n", encoding="utf-8")
    zp_shape_path = zp_dir / "shape.json"
    zp_shape = json.loads(zp_shape_path.read_text(encoding="utf-8"))
    # Filter out any previously injected rune boxes so running this script is 100% idempotent
    zp_elems = [e for e in zp_shape.get("elements", []) if next(iter(e["faces"].values()))["texture"] != "#molten_rune"]
    # Blade spans x=[6.0..10.0], y=[8.55..18.05], z=[7.15..8.85]; add glowing central rune core & cross-notches!
    def rune_box(x0: float, y0: float, z0: float, x1: float, y1: float, z1: float) -> dict:
        faces = {f: {"texture": "#molten_rune", "uv": [0, 0, 16, 16]} for f in ("down", "up", "north", "south", "east", "west")}
        return {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces, "light_emission": 15, "shade": False}

    zp_elems.append(rune_box(7.55, 9.1, 7.08, 8.45, 17.6, 8.92))
    for ry in (10.2, 12.0, 13.8, 15.6):
        zp_elems.append(rune_box(6.95, ry, 7.06, 9.05, ry + 0.42, 8.94))
    zp_shape["elements"] = zp_elems
    zp_shape_path.write_text(json.dumps(zp_shape, indent=2) + "\n", encoding="utf-8")

    # 4. ENDERMAN: W1 3D Cracked Violet Obsidian "shadow_block" held between both claws!
    make_solid_png(WEAPON_TEX_DIR / "enderman/obsidian_dark.png", 16, (18, 12, 28, 255), (28, 18, 42, 255))
    make_solid_png(WEAPON_TEX_DIR / "enderman/void_vein.png", 16, (226, 92, 255, 255), (168, 42, 232, 255))
    shadow_block_model = {
        "ambientocclusion": False,
        "textures": {
            "obsidian": "mobarena:item/weapon/enderman/obsidian_dark",
            "vein": "mobarena:item/weapon/enderman/void_vein",
            "particle": "mobarena:item/weapon/enderman/obsidian_dark",
        },
        "display": {
            "thirdperson_righthand": {"rotation": [12, 18, -8], "translation": [-3.2, 2.5, -2.2], "scale": [0.72, 0.72, 0.72]},
            "thirdperson_lefthand": {"rotation": [12, -18, 8], "translation": [3.2, 2.5, -2.2], "scale": [0.72, 0.72, 0.72]},
            "firstperson_righthand": {"rotation": [8, 24, 0], "translation": [-1.5, 2.0, -1.0], "scale": [0.55, 0.55, 0.55]},
            "firstperson_lefthand": {"rotation": [8, -24, 0], "translation": [1.5, 2.0, -1.0], "scale": [0.55, 0.55, 0.55]},
            "gui": {"rotation": [30, 45, 0], "scale": [0.62, 0.62, 0.62]},
        },
        "elements": [
            {
                "from": [2.5, 2.5, 2.5],
                "to": [13.5, 13.5, 13.5],
                "faces": {f: {"texture": "#obsidian", "uv": [0, 0, 16, 16]} for f in ("down", "up", "north", "south", "east", "west")},
            },
            {
                "from": [2.25, 6.8, 2.25],
                "to": [13.75, 8.2, 13.75],
                "faces": {f: {"texture": "#vein", "uv": [0, 0, 16, 16]} for f in ("down", "up", "north", "south", "east", "west")},
                "light_emission": 15,
                "shade": False,
            },
            {
                "from": [6.8, 2.25, 2.25],
                "to": [8.2, 13.75, 13.75],
                "faces": {f: {"texture": "#vein", "uv": [0, 0, 16, 16]} for f in ("down", "up", "north", "south", "east", "west")},
                "light_emission": 15,
                "shade": False,
            },
            {
                "from": [2.25, 2.25, 7.1],
                "to": [13.75, 13.75, 8.5],
                "faces": {f: {"texture": "#vein", "uv": [0, 0, 16, 16]} for f in ("down", "up", "north", "south", "east", "west")},
                "light_emission": 15,
                "shade": False,
            },
        ],
    }
    (WEAPON_MODEL_DIR / "enderman/shadow_block.json").write_text(json.dumps(shadow_block_model, indent=2) + "\n", encoding="utf-8")
    shadow_item_def = {
        "model": {
            "type": "minecraft:model",
            "model": "mobarena:item/weapon/enderman/shadow_block",
        }
    }
    (ITEMS_DIR / "weapon/enderman/shadow_block.json").parent.mkdir(parents=True, exist_ok=True)
    (ITEMS_DIR / "weapon/enderman/shadow_block.json").write_text(json.dumps(shadow_item_def, indent=2) + "\n", encoding="utf-8")

    # 5. PILLAGER: 4-chamber revolving calamity crossbow & mortar cannon emissive chamber indicators
    pil_dir = WEAPON_MODEL_DIR / "pillager"
    for shape_name in ("loaded_shape.json", "finale_shape.json", "empty_shape.json", "cannon_shape.json", "cannon_finale_shape.json"):
        sp = pil_dir / shape_name
        if not sp.exists():
            continue
        sd = json.loads(sp.read_text(encoding="utf-8"))
        is_finale = "finale" in shape_name
        for elem in sd.get("elements", []):
            tex = next(iter(elem["faces"].values()))["texture"]
            if tex == "#light" or (is_finale and tex == "#red"):
                elem["light_emission"] = 15
                elem["shade"] = False
        sp.write_text(json.dumps(sd, indent=2) + "\n", encoding="utf-8")
    print("Upgraded all Batch-1 weapon models & Enderman 3D shadow_block.")


if __name__ == "__main__":
    build_emissive_textures()
    upgrade_weapons()
