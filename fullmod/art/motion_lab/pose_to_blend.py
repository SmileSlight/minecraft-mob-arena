"""Bake an offline pose review into new Blender files, never the source rigs.

python -B fullmod/art/motion_lab/pose_to_blend.py poses.json [-o new_directory]

Requires the same bpy environment and target/motionlab/final files as blend.py.
Each exported key contains local deltas, not a complete absolute pose. Unlisted
bones at a key have zero correction. Public frame numbers are one-based.
An idleBase key sets the loop's default correction at both implicit endpoints.
Per-action locks override position and rotation after interpolation, never scale.
"""
import argparse
import json
import math
from pathlib import Path
import tempfile

import blend
from mathutils import Euler, Matrix, Quaternion, Vector

SOURCE = blend.OUT / "final"
IDENTITY = (Vector((0, 0, 0)), Quaternion((1, 0, 0, 0)))
REST = [0., 0., 0., 0., 0., 0., 1., 1., 1., 1.]


def unique_object(pairs):
    obj = {}
    for k, v in pairs:
        if k in obj:
            raise ValueError(f"重复的 JSON 字段 {k}")
        obj[k] = v
    return obj


def correction(values, label):
    if (not isinstance(values, list) or len(values) != 7 or
            any(type(x) not in (int, float) or not math.isfinite(x) for x in values)):
        raise ValueError(f"{label} 需要三个平移分量和四个四元数分量")
    if not math.isclose(math.hypot(*values[3:]), 1., abs_tol=.001):
        raise ValueError(f"{label} 旋转四元数未归一化")
    x, y, z, qx, qy, qz, qw = values
    pos = Vector((x, y, z))
    if not all(map(math.isfinite, pos)):
        raise ValueError(f"{label} 位移超出可表示范围")
    return pos, Quaternion((qw, qx, qy, qz)).normalized()


def read_keys(label, record, actor, clip):
    for field in ("frames", "fps", "skillId"):
        if record.get(field) != clip[field]:
            raise ValueError(f"{label} 的 {field} 与当前动作版本不一致")
    poses = record.get("keys")
    if not isinstance(poses, list):
        raise ValueError(f"{label} 缺少关键帧列表")
    if not poses and not record.get("locks"):
        raise ValueError(f"{label} 需要至少一个关键帧或一根锁定骨骼")
    keys = {}
    idle_base = None
    for pose in poses:
        frame = pose.get("frame") if isinstance(pose, dict) else None
        if type(frame) is not int or not 1 <= frame <= clip["frames"] or frame in keys:
            raise ValueError(f"{label} 帧号无效或重复 {frame}")
        if not isinstance(pose.get("bones"), dict):
            raise ValueError(f"{label} 第 {frame} 帧缺少骨骼表")
        if not isinstance(pose.get("idleBase", False), bool):
            raise ValueError(f"{label} 第 {frame} 帧的 idleBase 必须是布尔值")
        if pose.get("idleBase"):
            if clip["id"] != "idle" or idle_base is not None:
                raise ValueError(f"{label} 只能在待机动作中指定一个基础姿势")
            idle_base = frame
        keys[frame] = {}
        for name, values in pose["bones"].items():
            if name not in actor["bones"]:
                raise ValueError(f"{label} 第 {frame} 帧未知骨骼 {name}")
            keys[frame][name] = correction(values, f"{label} 第 {frame} 帧 {name}")
    if idle_base is not None:
        last = clip["frames"]
        if 1 in keys and last in keys:
            raise ValueError(f"{label} 已保存首尾两帧，无法同时指定待机基础姿势")
        # A single explicit endpoint (even an empty correction) closes the loop.
        boundary = keys.get(1, keys.get(last, keys[idle_base]))
        keys[1] = keys[last] = boundary
    return keys


def apply_keys(clip, keys):
    count = clip["frames"]
    # Add implicit identity endpoints without turning those into review markers.
    stops = {1: {}, count: {}, **keys}
    frames = sorted(stops)
    tracks = clip["tracks"]
    for name in sorted(set().union(*stops.values())):
        series = tracks.get(name, [REST] * count)
        for a, b in zip(frames, frames[1:]):
            if name not in stops[a] and name not in stops[b]:
                continue
            pa, qa = stops[a].get(name, IDENTITY)
            pb, qb = stops[b].get(name, IDENTITY)
            if qa.dot(qb) < 0:
                qb = -qb
            # A shared boundary must receive exactly one correction.
            for frame in range(a, b + int(b == count)):
                u = (frame - a) / (b - a)
                weight = u * u * (3 - 2 * u)
                base = series[frame - 1]
                delta = pa.lerp(pb, weight)
                rot = Quaternion((base[6], *base[3:6])) @ qa.slerp(qb, weight)
                rot.normalize()
                series[frame - 1] = [
                    *(base[i] + delta[i] for i in range(3)),
                    rot.x, rot.y, rot.z, rot.w, *base[7:],
                ]
        tracks[name] = series


def apply_locks(label, locks, actor, clip):
    if not isinstance(locks, dict):
        raise ValueError(f"{label} 锁定骨骼表格式不正确")
    count = clip["frames"]
    for name, lock in locks.items():
        if name not in actor["bones"] or not isinstance(lock, dict):
            raise ValueError(f"{label} 锁定骨骼无效 {name}")
        frame = lock.get("frame")
        if type(frame) is not int or not 1 <= frame <= count:
            raise ValueError(f"{label} 锁定骨骼 {name} 的参考帧无效 {frame}")
        pos, rot = correction(lock.get("transform"), f"{label} 锁定骨骼 {name}")
        # The lock is already in track space, relative to the rest transform.
        # Reuse one fixed quaternion hemisphere even if the source track turns.
        fixed = [*pos, rot.x, rot.y, rot.z, rot.w]
        series = clip["tracks"].get(name, [REST] * count)
        clip["tracks"][name] = [fixed + sample[7:] for sample in series]


def prepare(path):
    global SOURCE
    package = json.loads(path.read_text("utf-8-sig"), object_pairs_hook=unique_object)
    if not isinstance(package, dict) or package.get("format") != "mobarena-pose-v1":
        raise ValueError("请使用审阅室导出的 mobarena-pose-v1 动作文件")
    edition = package.get("studio")
    if edition not in (None, "skeleton-v2", "pillager-v1"):
        raise ValueError("不支持的审阅版本")
    SOURCE = (blend.OUT / edition if edition else blend.OUT) / "final"
    motions = package.get("motions")
    if not isinstance(motions, dict) or not motions:
        raise ValueError("导出文件没有保存姿势的动作")
    # Use only known local filenames. No path from the export is opened directly.
    sources = {p.stem: p for p in SOURCE.glob("*.json")}
    actors = {}
    for label, record in motions.items():
        if not isinstance(record, dict):
            raise ValueError(f"{label} 的动作格式不正确")
        hero, action = record.get("hero"), record.get("action")
        if not isinstance(hero, str) or hero not in sources or label != f"{hero}/{action}":
            raise ValueError(f"{label} 不匹配或找不到原始形态，请检查 {SOURCE}")
        if hero not in actors:
            actor = json.loads(sources[hero].read_text("utf8"))
            if actor["id"] != hero:
                raise ValueError(f"{hero} 的原始形态文件不匹配")
            actors[hero] = actor, {}
        actor, markers = actors[hero]
        clip = next((c for c in actor["clips"] if c["id"] == action), None)
        if clip is None:
            raise ValueError(f"{label} 的动作不存在")
        keys = read_keys(label, record, actor, clip)
        # Never label synthesized loop endpoints as user-authored poses.
        markers[action] = sorted(pose["frame"] for pose in record["keys"])
        apply_keys(clip, keys)
        apply_locks(label, record.get("locks", {}), actor, clip)
    return actors


def original_height(hero):
    # The standard studio grounds frame 1 automatically. If that pose was
    # changed, keep its vertical edit instead of moving *all* seven actions.
    source = json.loads((SOURCE / f"{hero}.json").read_text("utf8"))
    if source.get("triangleAtlas"):
        return 0.  # Both dragon forms use the authored ground, even when idle is airborne.
    idle = source["clips"][0]["tracks"]
    world, heights = {}, []
    for name, b in source["bones"].items():
        v = idle[name][0] if name in idle else REST
        rot = Euler(tuple(map(math.radians, b["rotation"])), "XYZ").to_quaternion()
        rot @= Quaternion((v[6], *v[3:6])).normalized()
        loc = (Vector(b["offset"]) + Vector(v[:3])) / blend.SCALE
        local = Matrix.LocRotScale(loc, rot, Vector(v[7:]))
        if b["parent"]:
            local = world[b["parent"]] @ local
        else:
            local.translation -= Vector((0, 24 / blend.SCALE, 0))
        world[name] = local
        if b.get("triangles"):
            from dragon_review.blender_skin import local_vertices
            points = local_vertices(b)
        else:
            points = (p for box in b["boxes"] for p in box["v"])
        heights.extend(-(local @ (Vector(p) / blend.SCALE)).y for p in points)
    lo, hi = min(heights), max(heights)
    return -lo + (.2 * (hi - lo) if hero in blend.FLOATERS else 0.)


def bake(actors, destination):
    if destination is None:
        root = blend.OUT / "edits"
        root.mkdir(parents=True, exist_ok=True)
        destination = Path(tempfile.mkdtemp(prefix="review-", dir=root))
    else:
        destination = destination.resolve()
        for child in ("raw", "final", "blend"):
            if destination.is_relative_to((blend.OUT / child).resolve()):
                raise ValueError("请选择原始动作和 Blender 工程以外的输出目录")
        destination.mkdir(parents=True, exist_ok=False)
    for child in ("raw", "final", "blend"):
        (destination / child).mkdir()
    original = blend.OUT
    try:
        blend.OUT = destination
        for hero, (actor, markers) in actors.items():
            raw = destination / "raw" / f"{hero}.json"
            raw.write_text(json.dumps(actor, ensure_ascii=False, allow_nan=False), "utf8")
            blend.build(hero)
            scene = blend.bpy.context.scene
            if "idle" in markers:
                rig = next(o for o in scene.objects if o.type == "ARMATURE")
                rig.location.z = original_height(hero)
            start = 1
            authored = []
            first_action = None
            for clip in actor["clips"]:
                if clip["id"] in markers and first_action is None:
                    first_action = start
                for frame in markers.get(clip["id"], []):
                    at = start + frame - 1
                    scene.timeline_markers.new(f"POSE {clip['id'].upper()} · {frame}", frame=at)
                    authored.append(at)
                start += clip["frames"]
            scene.frame_set(authored[0] if authored else first_action)
            saved = blend.bpy.ops.wm.save_as_mainfile(
                filepath=str(destination / "blend" / f"{hero}.blend"), compress=True)
            if "FINISHED" not in saved:
                raise RuntimeError(f"{hero} 无法保存动作标记")
    finally:
        blend.OUT = original
    return destination


def main():
    parser = argparse.ArgumentParser(description="将审阅室导出的关键帧应用到独立的 Blender 工程副本")
    parser.add_argument("poses", type=Path, help="导出的动作 JSON 文件")
    parser.add_argument("-o", "--out", type=Path, help="新建的输出目录，默认在 target/motionlab/edits 下")
    args = parser.parse_args()
    try:
        actors = prepare(args.poses)
        result = bake(actors, args.out)
    except (ValueError, OverflowError, OSError) as exc:
        parser.error(str(exc))
    print(f"{len(actors)} 个工程已生成于 {result / 'blend'}")


if __name__ == "__main__":
    main()
