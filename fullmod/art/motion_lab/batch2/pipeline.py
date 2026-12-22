"""Independent Batch 2 pipeline: generate -> blend -> verify -> clearance -> publish.

Strict isolation:
- Source code: fullmod/art/motion_lab/batch2/
- Build files: target/motionlab/batch2/
- Review output: ../outputs/MobArena-Motion/Batch2/
Never modifies shared motion_lab scripts, Batch 1 outputs, or Skeleton/Pillager exemplars.
"""
from __future__ import annotations

import argparse
import base64
import gzip
from importlib import import_module
import json
import math
from pathlib import Path
import shutil
import subprocess
import sys
import time
import traceback

BATCH2_DIR = Path(__file__).resolve().parent
MOTION_LAB_DIR = BATCH2_DIR.parent
for p in (str(BATCH2_DIR), str(MOTION_LAB_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

from registry import (
    BPY_PYTHON,
    BUILD_ROOT,
    BY_ID,
    HEROES,
    HUB_TABS,
    OUTPUT_ROOT,
    PRIMARY_HEROES,
    RIG_IDS,
    SHARED_TARGET,
    TAB_LISTS,
)


def _compact(obj) -> str:
    return json.dumps(obj, ensure_ascii=False, allow_nan=False, separators=(",", ":"))


def _b64(data: bytes) -> str:
    return base64.b64encode(data).decode("ascii")


def _select_rigs(names: list[str] | None) -> list[str]:
    if not names:
        return list(RIG_IDS)
    expanded = []
    for n in names:
        if n == "ender_dragon" and "ender_dragon_grounded" not in names:
            expanded.extend(["ender_dragon", "ender_dragon_grounded"])
        elif n in BY_ID:
            expanded.append(n)
        else:
            raise ValueError(f"Unknown Batch 2 rig '{n}'. Valid: {list(RIG_IDS)}")
    return list(dict.fromkeys(expanded))


# ---------------------------------------------------------------------------
# 1. GENERATE RAW JSONS
# ---------------------------------------------------------------------------
def cmd_generate(rigs: list[str]) -> None:
    for d in ("raw", "blend", "final"):
        (BUILD_ROOT / d).mkdir(parents=True, exist_ok=True)
    for rig_id in rigs:
        spec = BY_ID[rig_id]
        mod = import_module(spec.module)
        t0 = time.monotonic()
        payload = mod.build_rig(rig_id)
        out_path = BUILD_ROOT / "raw" / f"{rig_id}.json"
        out_path.write_text(_compact(payload), encoding="utf8")
        n_bones = len(payload["bones"])
        n_boxes = sum(len(b["boxes"]) for b in payload["bones"].values())
        n_clips = len(payload["clips"])
        n_frames = sum(c["frames"] for c in payload["clips"])
        print(
            f"[GEN] {rig_id:<22} | {n_bones:3d} bones | {n_boxes:4d} boxes | "
            f"{n_clips:2d} clips | {n_frames:4d} frames | {time.monotonic() - t0:.2f}s",
            flush=True,
        )


# ---------------------------------------------------------------------------
# 2. BLENDER 4.5 BAKE (uses the project bpy environment or the current interpreter)
# ---------------------------------------------------------------------------
def cmd_blend_worker(rigs: list[str]) -> None:
    import blend

    blend.OUT = BUILD_ROOT
    for rig_id in rigs:
        t0 = time.monotonic()
        blend.build(rig_id)
        print(f"[BLEND] {rig_id:<22} | {time.monotonic() - t0:.2f}s", flush=True)


def cmd_blend(rigs: list[str]) -> None:
    if not BPY_PYTHON.exists():
        raise FileNotFoundError(f"Blender Python not found: {BPY_PYTHON}")
    proc = subprocess.run(
        [str(BPY_PYTHON), "-B", str(Path(__file__).resolve()), "_blend_worker", *rigs],
        check=False,
    )
    if proc.returncode != 0:
        raise SystemExit(proc.returncode)


# ---------------------------------------------------------------------------
# 3. BLENDER 4.5 READBACK VERIFICATION (matrix + F-curve + vertex < 0.00025)
# ---------------------------------------------------------------------------
def cmd_verify_blend_worker(rigs: list[str]) -> None:
    import bpy
    from math import radians
    from mathutils import Euler, Matrix, Quaternion, Vector
    import numpy as np

    DEFAULT = [0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 1.0, 1.0, 1.0]
    t_start = time.monotonic()
    ver_path = BUILD_ROOT / "verification.json"
    existing = json.loads(ver_path.read_text("utf8")) if ver_path.exists() else {"rows": [], "failed": {}}
    row_map = {r["name"]: r for r in existing.get("rows", [])}
    failed = {k: v for k, v in existing.get("failed", {}).items() if k not in rigs}

    def check_one(rig_id: str) -> dict:
        blend_file = BUILD_ROOT / "blend" / f"{rig_id}.blend"
        final_file = BUILD_ROOT / "final" / f"{rig_id}.json"
        assert bpy.ops.wm.open_mainfile(filepath=str(blend_file), load_ui=False, use_scripts=False) == {"FINISHED"}
        data = json.loads(final_file.read_text("utf8"))
        bones = data["bones"]
        keys = list(bones)
        clips = data["clips"]
        assert rig_id == data["id"]
        assert len(set(c["id"] for c in clips)) == len(clips)
        assert [c["id"] for c in clips[:7]] == ["idle", "move", "attack", "q", "w", "e", "r"]
        scene = bpy.context.scene
        (actor,) = [a for a in scene.objects if a.type == "ARMATURE"]
        (mesh,) = [a for a in scene.objects if a.type == "MESH"]
        assert mesh.parent == actor and mesh.matrix_local.is_identity
        assert len(actor.pose.bones) == len(bones) and set(actor.pose.bones.keys()) == set(keys)
        (mod,) = mesh.modifiers
        assert mod.type == "ARMATURE" and mod.object == actor and mod.use_vertex_groups
        assert len(bpy.data.actions) == len(clips)
        assert scene.render.fps == 40
        (track,) = actor.animation_data.nla_tracks
        assert not track.mute and len(track.strips) == len(clips)
        assert scene.frame_end == sum(c["frames"] for c in clips)
        nverts = len(mesh.data.vertices)
        seams = {}
        if data.get("triangleAtlas"):
            from dragon_review.blender_skin import verify_skin
            from dragon_review.seams import weights

            vertices = verify_skin(data, mesh.data)
            seams = weights(bones)
            assert not mod.use_deform_preserve_volume
        else:
            vertices = {k: np.array([box["v"] for box in b["boxes"]]).reshape(-1, 3)
                        for k, b in bones.items()}
            assert nverts == sum(len(b["boxes"]) for b in bones.values()) * 8
            assert len(mesh.data.polygons) == nverts // 8 * 6
        assert mesh.data.color_attributes.active_color.name == "Costume"

        by_key = {k: i for i, k in enumerate(keys)}
        owner = np.repeat(np.arange(len(keys)), [len(vertices[k]) for k in keys])
        assert all(actor.data.bones[g.name].use_deform for g in mesh.vertex_groups)
        for i, v in enumerate(mesh.data.vertices):
            name = keys[owner[i]]
            if i in seams:
                expected = seams[i]
                actual = {mesh.vertex_groups[g.group].name: g.weight for g in v.groups}
                assert len(expected) >= 2 and name in expected and expected.keys() == actual.keys()
                assert abs(sum(actual.values()) - 1.) < 1e-6
                assert all(0. < w < 1. and abs(actual[k] - w) < 1e-6 for k, w in expected.items())
            else:
                (g,) = v.groups
                assert mesh.vertex_groups[g.group].name == name and g.weight == 1.0

        local = np.empty((nverts, 4), dtype=np.float64)
        local[:, 3] = 1.0
        cur = 0
        states = []
        bind = []
        for k, b in bones.items():
            assert (actor.data.bones[k].parent.name if actor.data.bones[k].parent else None) == b["parent"]
            rot_m = Euler(tuple(map(radians, b["rotation"])), "XYZ").to_matrix().to_4x4()
            states.append((k, rot_m, Vector(b["offset"]), by_key[b["parent"]] if b["parent"] else None))
            rest = np.array(rot_m, dtype=np.float64)
            rest[:3, 3] = np.array(b["offset"]) / 16.0
            if b["parent"]:
                rest = bind[by_key[b["parent"]]] @ rest
            else:
                rest[1, 3] -= 1.5
            bind.append(rest)
            m = len(vertices[k])
            if m:
                local[cur : cur + m, :3] = vertices[k] / 16.0
            cur += m

        if seams:
            # Original coordinates are local to the source bone. Convert each
            # seam point through the rest pose into every influencing frame.
            rest = np.array(bind)
            points = np.einsum("ijk,ik->ij", rest[owner], local)
            actual = np.empty((nverts, 3), dtype=np.float32)
            mesh.data.vertices.foreach_get("co", actual.ravel())
            assert np.allclose(actual, points[:, :3], rtol=0., atol=1e-5)
            indices, bones_at_seam, coefficients = map(np.array, zip(*(
                (i, by_key[k], w) for i, influences in seams.items() for k, w in influences.items()
            )))
            starts = np.flatnonzero(np.r_[True, indices[1:] != indices[:-1]])
            joined = indices[starts]
            seam_local = np.einsum("ijk,ik->ij", np.linalg.inv(rest)[bones_at_seam], points[indices])
            seam_local *= coefficients[:, None]

        pbs = [actor.pose.bones[k] for k in keys]
        max_matrix = max_vertex = max_curve = 0.0
        nframes = nmat = nbee = ncurve = nkey = nsample = 0
        start = 1
        for segment, c in zip(track.strips, clips):
            size = c["frames"]
            assert segment.frame_start == start and segment.frame_end == start + size - 1
            assert segment.action_slot is not None and segment.action.use_fake_user and not segment.mute
            assert c["id"].upper() in segment.action.name
            at = c["contact"] if c["contact"] >= 0 else size // 2
            assert 0 <= at < size
            fcurves = segment.action.fcurves
            assert len(fcurves) > 0
            shape = np.tile(np.array([0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0, 1.0, 1.0]), (len(keys), 1))
            for curve in fcurves:
                assert curve.is_valid and not curve.mute and len(curve.keyframe_points) in (2, size)
                key = curve.group.name
                path = curve.data_path.split(".")[-1]
                col = {"location": 0, "rotation_quaternion": 3, "scale": 7}[path] + curve.array_index
                shape[by_key[key], col] = curve.evaluate(at + 1)
                ncurve += 1
                nkey += len(curve.keyframe_points)
            # Check matrices and all skinned vertices every frame, F-curves at contact.
            for frame in range(size):
                scene.frame_set(start + frame)
                nframes += 1
                mats = []
                for j, (key, rot_m, offset, parent) in enumerate(states):
                    v = c["tracks"][key][frame] if key in c["tracks"] else DEFAULT
                    qv = Quaternion((v[6], v[3], v[4], v[5])).normalized()
                    m = rot_m @ qv.to_matrix().to_4x4() @ Matrix.Diagonal(tuple(v[7:]) + (1.0,))
                    m.translation = (offset + Vector(v[:3])) / 16.0
                    if parent is None:
                        m.translation -= Vector((0.0, 1.5, 0.0))
                    else:
                        m = mats[parent] @ m
                    mats.append(m)
                want = np.array(mats, dtype=np.float64)
                actual = np.array([x.matrix for x in pbs], dtype=np.float64)
                err = float(np.max(np.abs(want - actual)))
                assert np.isfinite(err) and err < 0.00025, (rig_id, c["id"], frame, "matrix", err)
                nmat += len(keys)
                max_matrix = max(max_matrix, err)
                if frame == at:
                    active = np.array([list(p.location) + list(p.rotation_quaternion) + list(p.scale) for p in pbs])
                    err = float(np.max(np.abs(shape - active)))
                    assert np.isfinite(err) and err < 0.00025, (rig_id, c["id"], frame, "fcurve", err)
                    max_curve = max(max_curve, err)
                    nbee += 1
                evaluated = mesh.evaluated_get(bpy.context.evaluated_depsgraph_get())
                positions = np.empty((nverts, 3), dtype=np.float32)
                evaluated.data.vertices.foreach_get("co", positions.ravel())
                predicted = np.einsum("ijk,ik->ij", want[owner, :3], local)
                if seams:
                    parts = np.einsum("ijk,ik->ij", want[bones_at_seam, :3], seam_local)
                    predicted[joined] = np.add.reduceat(parts, starts, axis=0)
                err = float(np.max(np.abs(positions - predicted)))
                assert np.isfinite(err) and err < 0.00025, (rig_id, c["id"], frame, "mesh", err)
                max_vertex = max(max_vertex, err)
                nsample += nverts
            start += size
        return dict(
            name=rig_id,
            bones=len(keys),
            vertices=nverts,
            groups=len(mesh.vertex_groups),
            actions=len(clips),
            time_frames=start - 1,
            evaluated_frames=nframes,
            bone_matrices=nmat,
            playback_samples=nbee,
            vertex_samples=nsample,
            curves=ncurve,
            authored_keys=nkey,
            worst_matrix=max_matrix,
            worst_vertex=max_vertex,
            worst_curve=max_curve,
        )

    for rig_id in rigs:
        try:
            row = check_one(rig_id)
            row_map[rig_id] = row
            print(
                f"[VERIFY] {rig_id:<22} | clips={row['actions']:2d} | frames={row['time_frames']:4d} | "
                f"max_mat={row['worst_matrix']:.2e} | max_vtx={row['worst_vertex']:.2e}",
                flush=True,
            )
        except Exception:
            failed[rig_id] = traceback.format_exc()
            print(f"[FAIL] {rig_id}\n{failed[rig_id]}", flush=True)

    rows = [row_map[r] for r in RIG_IDS if r in row_map]
    summary = (
        {
            k: (max(row[k] for row in rows) if k.startswith("worst") else sum(row[k] for row in rows))
            for k in rows[0]
            if k != "name"
        }
        if rows
        else {}
    )
    summary.update(
        opened=len(rows) + len(failed),
        passed=len(rows),
        blender=bpy.app.version_string,
        seconds=round(time.monotonic() - t_start, 2),
    )
    ver_path.write_text(
        json.dumps(dict(summary=summary, rows=rows, failed=failed), ensure_ascii=False, indent=2),
        encoding="utf8",
    )
    if failed:
        sys.exit(1)


def cmd_verify_blend(rigs: list[str]) -> None:
    proc = subprocess.run(
        [str(BPY_PYTHON), "-B", str(Path(__file__).resolve()), "_verify_blend_worker", *rigs],
        check=False,
    )
    if proc.returncode != 0:
        raise SystemExit(proc.returncode)


# ---------------------------------------------------------------------------
# 4. FLOOR CLEARANCE, CONTINUITY & TIMING VERIFICATION (NumPy/SciPy)
# ---------------------------------------------------------------------------
def cmd_verify_clearance(rigs: list[str]) -> None:
    import numpy as np
    from verify_skeleton_clearance import world
    from compose import DATA
    from common import core_slot_skill

    clr_path = BUILD_ROOT / "clearance.json"
    existing = json.loads(clr_path.read_text("utf8")) if clr_path.exists() else {"heroes": {}}
    results = existing.get("heroes", {})
    any_fail = False

    for rig_id in rigs:
        spec = BY_ID[rig_id]
        data = json.loads((BUILD_ROOT / "final" / f"{rig_id}.json").read_text("utf8"))
        bones = data["bones"]
        clips = data["clips"]
        by_id = {c["id"]: c for c in clips}
        issues = []

        # 1) Live skill name & slot alignment check
        base = rig_id.removesuffix("_grounded")
        live_skills = DATA[base]["skills"]
        for slot, cid in enumerate(("q", "w", "e", "r"), 1):
            c = by_id[cid]
            sk, sk_name = core_slot_skill(rig_id, slot)
            if c["skillId"] != sk or c["name"] != sk_name:
                issues.append(f"skill_mismatch:{cid} expected=({sk},{sk_name}) got=({c['skillId']},{c['name']})")

        # 2) Loop closure & non-degenerate scale check
        worst_loop = 0.0
        min_scale_seen = 1.0
        for c in clips:
            for bname, tr in c["tracks"].items():
                arr = np.asarray(tr, dtype=float)
                if not np.isfinite(arr).all():
                    issues.append(f"non_finite:{c['id']}/{bname}")
                smin = float(arr[:, 7:10].min())
                if smin < 0.0005:
                    issues.append(f"singular_scale:{c['id']}/{bname} min={smin}")
                min_scale_seen = min(min_scale_seen, smin)
                if c.get("loop") and len(arr) > 1 and not bname.startswith("fx_"):
                    perr = float(np.max(np.abs(arr[0, [0, 1, 2, 7, 8, 9]] - arr[-1, [0, 1, 2, 7, 8, 9]])))
                    worst_loop = max(worst_loop, perr)
                    if perr > 1e-3:
                        issues.append(f"loop_gap:{c['id']}/{bname} err={perr:.4f}")

        # 3) Floor clearance check (pixel space: ground is at y = 24.0; negative y is up!)
        # Note: measure baseline rest lowest y at idle frame 0 to account for native costume sole thickness.
        native = bool(data.get("triangleAtlas"))
        geom_idle = dict(world(bones, by_id["idle"], rate=1))
        idle_floor = max(
            float(g[2][0, :, 1].max())
            for name, g in geom_idle.items()
            if not name.startswith("fx_") and name != "arrow"
        )
        max_floor_sink = 0.0
        worst_floor_clip = ""
        worst_floor_bone = ""
        # Intentional burrow/dive clips can dip below ground (silverfish burrow/w/q_unburrow, death)
        burrow_ok = {"burrow_in", "burrow_idle", "unburrow", "w", "q", "death", "respawn"} if rig_id == "silverfish" else {"death", "respawn"}
        for c in clips:
            if not native and (spec.hover or c["id"] in burrow_ok):
                continue
            for bname, (_, _, upper) in world(bones, c, rate=2 if native else 1):
                if bname.startswith("fx_") or bname == "arrow":
                    continue
                sink = float(upper[:, :, 1].max()) - (24.0 if native else max(24.0, idle_floor))
                if sink > max_floor_sink:
                    max_floor_sink = sink
                    worst_floor_clip = c["id"]
                    worst_floor_bone = bname

        # Threshold: grounded non-death clips should not sink more than 2.2 px below rest sole/ground
        if (native and max_floor_sink > .05) or (not spec.hover and max_floor_sink > 2.2):
            issues.append(f"floor_sink:{worst_floor_clip}/{worst_floor_bone} depth={max_floor_sink:.2f}px")

        status = "PASS" if not issues else "WARN"
        if native and issues:
            status = "FAIL"
            any_fail = True
        if any(i.startswith(("skill_mismatch", "non_finite", "singular_scale", "loop_gap")) for i in issues):
            status = "FAIL"
            any_fail = True

        results[rig_id] = dict(
            status=status,
            clips=len(clips),
            bones=len(bones),
            frames=sum(c["frames"] for c in clips),
            idle_sole_y=round(idle_floor, 3),
            max_floor_sink_px=round(max_floor_sink, 3),
            worst_floor_ref=f"{worst_floor_clip}/{worst_floor_bone}" if worst_floor_clip else "",
            worst_loop_err=round(worst_loop, 6),
            issues=issues,
        )
        print(
            f"[CLEAR]  {rig_id:<22} | {status:4s} | sink={max_floor_sink:5.2f}px ({worst_floor_clip or '-'}) | "
            f"loop={worst_loop:.1e} | issues={len(issues)}",
            flush=True,
        )
        for iss in issues:
            print("   ->", iss, flush=True)

    clr_path.write_text(json.dumps({"heroes": results}, ensure_ascii=False, indent=2), encoding="utf8")
    if any_fail:
        raise SystemExit(1)


# ---------------------------------------------------------------------------
# 5. PUBLISH PER-HERO STUDIOS & UNIFIED BATCH 2 HUB
# ---------------------------------------------------------------------------
def _prepare_bundle_data(rig_id: str, hub_only_7: bool = False) -> dict:
    from publish import ASSETS, guide, icon

    spec = BY_ID[rig_id]
    base = rig_id.removesuffix("_grounded")
    src = json.loads((BUILD_ROOT / "final" / f"{rig_id}.json").read_text("utf8"))
    clips = src["clips"]
    src["clips"] = clips[:7]
    guide(rig_id, src)
    src["clips"] = clips[:7] if hub_only_7 else clips
    src["hover"] = spec.hover

    core_effects = {c["skillId"]: c.get("effect") for c in clips[3:7] if c.get("effect")}
    for i, c in enumerate(src["clips"]):
        if i >= 7 and not c.get("effect") and c["skillId"] in core_effects:
            c["effect"] = core_effects[c["skillId"]]
        c["icon"] = icon(ASSETS / "textures/item/skill" / base / f"{c['skillId']}.png")
        if i == 2:
            c["icon"] = (
                icon(ASSETS / "textures/item/basic" / f"{base}.png")
                or icon(ASSETS / "textures/item/weapon" / base / "attack.png")
            )
        for k, samples in list(c["tracks"].items()):
            if samples and samples.count(samples[0]) == len(samples):
                c["tracks"][k] = samples[:1]
    return src


def _render_html(data_script: str, studio_link: str, is_solo: bool) -> str:
    read = lambda f: (MOTION_LAB_DIR / f).read_text("utf8")
    read_b2 = lambda f: (BATCH2_DIR / f).read_text("utf8")
    page = read("review.html").replace("<!--STUDIO_LINK-->", studio_link)
    lib = "/*" + (SHARED_TARGET / "three.LICENSE").read_text("utf8") + "*/\n" + (
        SHARED_TARGET / "three.min.js"
    ).read_text("utf8")
    pose_editor = "\n".join([
        read("bone_labels.js"),
        read_b2("batch2_bone_labels.js"),
        read("pose_ik.js"),
        read("pose_editor.js"),
    ])
    sources = {
        "LIB": lib,
        "DATA": data_script,
        "EDITOR_CSS": read("pose_editor.css"),
        "SKELETON_CSS": read("skeleton_view.css") if is_solo else "",
        "SKELETON_JS": (read_b2("batch2_view.js") + "\n" + read("skeleton_export.js")) if is_solo else read_b2("batch2_hub.js"),
        "POSE_EDITOR": pose_editor,
    }
    for k, v in sources.items():
        marker = f"/*{k}*/"
        assert marker in page, f"Missing marker {marker}"
        page = page.replace(marker, v)
    return page


def publish_solo(hero_id: str) -> Path:
    from publish import ASSETS, icon

    spec = BY_ID[hero_id]
    mod = import_module(spec.module)
    out_dir = OUTPUT_ROOT / spec.folder
    out_dir.mkdir(parents=True, exist_ok=True)

    rig_ids = ["ender_dragon", "ender_dragon_grounded"] if hero_id == "ender_dragon" else [hero_id]
    catalog = {}
    bundles = {}
    studio_meta = {}
    for rid in rig_ids:
        rspec = BY_ID[rid]
        data = _prepare_bundle_data(rid, hub_only_7=False)
        portrait = (
            icon(ASSETS / "textures/gui/costume_portrait" / f"{hero_id}.png", 110)
            or icon(ASSETS / "textures/item/portrait" / f"{hero_id}.png", 110)
        )
        catalog[rid] = dict(name=rspec.name, portrait=portrait, style=rspec.style, batch=0)
        bundles[rid] = _b64(gzip.compress(_compact(data).encode("utf8"), compresslevel=6, mtime=0))
        studio_meta[rid] = dict(
            kicker=rspec.kicker,
            noteHint=rspec.note_hint,
            jointHint=rspec.joint_hint,
            sequence=getattr(mod, "viewing_order", lambda _r: [c["id"] for c in data["clips"]])(rid),
            cameraGroups=getattr(mod, "camera_groups", lambda _r: [])(rid),
            chains=getattr(mod, "chains", lambda _r: [])(rid),
        )
        # Copy editable .blend file to output directory
        blend_src = BUILD_ROOT / "blend" / f"{rid}.blend"
        blend_name = (
            "EnderDragonGrounded.blend" if rid == "ender_dragon_grounded" else f"{spec.folder}.blend"
        )
        shutil.copy2(blend_src, out_dir / blend_name)

    blend_b64 = _b64((BUILD_ROOT / "blend" / f"{hero_id}.blend").read_bytes())
    script = (
        f"const SKELETON_STUDIO=true,STUDIO_HERO='{hero_id}',"
        f"STUDIO_META={_compact(studio_meta)},"
        f"CATALOG={_compact(catalog)},LIST=[[\"{hero_id}\"]],BUNDLES={_compact(bundles)};\n"
        f"const SKELETON_BLEND=\"{blend_b64}\";\n"
    )
    if hero_id == "ender_dragon":
        g_b64 = _b64((BUILD_ROOT / "blend" / "ender_dragon_grounded.blend").read_bytes())
        script += f"const SKELETON_BLEND_GROUNDED=\"{g_b64}\";\n"

    back_link = (
        f'<a id="switchStudio" class="studioLink" href="../MobArena-Motion.html#roster/{hero_id}">'
        '<svg viewBox="0 0 20 20" aria-hidden="true">'
        '<path d="M2 2h6v6H2z M12 2h6v6h-6z M2 12h6v6H2z M12 12h6v6h-6z"/></svg>'
        f'第二批总览<span>24 位</span></a>'
    )
    html = _render_html(script, back_link, is_solo=True)
    if hero_id == 'ender_dragon':
        from dragon_review.web import enhance
        html = enhance(html.replace("studioHero+'-v1'", "'ender_dragon-client-v2'"))
    html_path = out_dir / "MobArena-Motion.html"
    html_path.write_text(html, encoding="utf8")
    print(f"[PUB]    {hero_id:<22} -> {html_path} ({html_path.stat().st_size / 1024:.0f} KB)", flush=True)
    return html_path


def publish_hub() -> Path:
    from publish import ASSETS, icon

    OUTPUT_ROOT.mkdir(parents=True, exist_ok=True)
    catalog = {}
    bundles = {}
    studio_links = {}
    present_tabs = [[], [], []]

    for h in PRIMARY_HEROES:
        final_file = BUILD_ROOT / "final" / f"{h.id}.json"
        if not final_file.exists():
            continue
        present_tabs[h.tab].append(h.id)
        portrait = (
            icon(ASSETS / "textures/gui/costume_portrait" / f"{h.id}.png", 110)
            or icon(ASSETS / "textures/item/portrait" / f"{h.id}.png", 110)
        )
        full_clips = json.loads(final_file.read_text("utf8"))["clips"]
        clip_total = len(full_clips)
        if h.id == "ender_dragon" and (BUILD_ROOT / "final" / "ender_dragon_grounded.json").exists():
            g_clips = json.loads((BUILD_ROOT / "final" / "ender_dragon_grounded.json").read_text("utf8"))["clips"]
            clip_total += len(g_clips)
        studio_links[h.id] = dict(name=h.name, href=f"{h.folder}/MobArena-Motion.html", clips=clip_total)

        rig_ids = ["ender_dragon", "ender_dragon_grounded"] if h.id == "ender_dragon" else [h.id]
        for rid in rig_ids:
            if not (BUILD_ROOT / "final" / f"{rid}.json").exists():
                continue
            rspec = BY_ID[rid]
            data = _prepare_bundle_data(rid, hub_only_7=True)
            catalog[rid] = dict(name=rspec.name, portrait=portrait, batch=rspec.tab, style=rspec.style)
            bundles[rid] = _b64(gzip.compress(_compact(data).encode("utf8"), compresslevel=5, mtime=0))

    # Keep non-empty tabs only
    active_lists = [lst for lst in present_tabs if lst]
    active_names = [HUB_TABS[i] for i, lst in enumerate(present_tabs) if lst]
    # Reindex catalog batch numbers if any tab is temporarily empty during incremental wave builds
    tab_remap = {}
    idx = 0
    for orig_i, lst in enumerate(present_tabs):
        if lst:
            tab_remap[orig_i] = idx
            idx += 1
    for entry in catalog.values():
        entry["batch"] = tab_remap[entry["batch"]]

    data_script = (
        f"const HUB_TAB_NAMES={_compact(active_names)},"
        f"HUB_STUDIOS={_compact(studio_links)},"
        f"CATALOG={_compact(catalog)},LIST={_compact(active_lists)},BUNDLES={_compact(bundles)};"
    )
    first_hero = active_lists[0][0] if active_lists else "spider_jockey"
    first_info = studio_links[first_hero]
    studio_banner = (
        f'<div class="studioLinks">'
        f'<a id="openHeroStudio" class="studioLink" href="{first_info["href"]}">'
        f'<img data-hero="{first_hero}" alt="">'
        f'<b>{first_info["name"]}专版</b>'
        f'<span>{first_info["clips"]} 段动作</span></a>'
        f'</div>'
    )
    html = _render_html(data_script, studio_banner, is_solo=False)
    if 'ender_dragon' in bundles:
        from dragon_review.web import enhance
        html = enhance(html)
    hub_path = OUTPUT_ROOT / "MobArena-Motion.html"
    hub_path.write_text(html, encoding="utf8")
    print(f"[HUB]    {len(studio_links)} heroes -> {hub_path} ({hub_path.stat().st_size / 1024:.0f} KB)", flush=True)
    return hub_path


def cmd_publish(rigs: list[str], hub: bool = True) -> None:
    primaries = list(dict.fromkeys(r.removesuffix("_grounded") for r in rigs))
    for hero_id in primaries:
        publish_solo(hero_id)
    if hub:
        publish_hub()


def main() -> None:
    parser = argparse.ArgumentParser(description="Batch 2 Motion Lab independent pipeline")
    parser.add_argument(
        "action",
        choices=["generate", "blend", "_blend_worker", "verify", "_verify_blend_worker", "clearance", "publish", "all"],
    )
    parser.add_argument("rigs", nargs="*", help="Hero/rig IDs (default: all 25 Batch 2 rigs)")
    parser.add_argument("--no-hub", action="store_true", help="Skip rebuilding unified Batch 2 hub on publish")
    args = parser.parse_args()
    rigs = _select_rigs(args.rigs)

    if args.action == "generate":
        cmd_generate(rigs)
    elif args.action == "blend":
        cmd_blend(rigs)
    elif args.action == "_blend_worker":
        cmd_blend_worker(rigs)
    elif args.action == "verify":
        cmd_verify_blend(rigs)
        cmd_verify_clearance(rigs)
    elif args.action == "_verify_blend_worker":
        cmd_verify_blend_worker(rigs)
    elif args.action == "clearance":
        cmd_verify_clearance(rigs)
    elif args.action == "publish":
        cmd_publish(rigs, hub=not args.no_hub)
    elif args.action == "all":
        cmd_generate(rigs)
        cmd_blend(rigs)
        cmd_verify_blend(rigs)
        cmd_verify_clearance(rigs)
        cmd_publish(rigs, hub=not args.no_hub)


if __name__ == "__main__":
    main()
