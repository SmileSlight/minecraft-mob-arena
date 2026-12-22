"""Bake one batch 1 studio's exported poses and locks into a new .blend.

From the repository root with Python 3.11 and bpy 4.5:
python -B fullmod/art/motion_lab/batch1/pose_to_blend_batch1.py poses.json [-o NEW_DIRECTORY]

Each page owns a different rig. Only its matching batch1/final/<hero>.json
may act as the base, even when an older studio has a hero with the same ID.
"""
import argparse
import json
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from batch1 import roster


def prepare(path):
    import pose_to_blend as poses

    package = json.loads(path.read_text("utf-8-sig"), object_pairs_hook=poses.unique_object)
    if (not isinstance(package, dict) or package.get("format") != "mobarena-pose-v1"
            or package.get("version", 1) != 1):
        raise ValueError("请使用第一批独立审阅室导出的 mobarena-pose-v1 动作文件")
    hero = next((h for h in roster.HEROES if package.get("studio") == f"batch1-{h}-v1"), None)
    if hero is None:
        raise ValueError("审阅室标识与第一批独立工程不匹配")
    motions = package.get("motions")
    if not isinstance(motions, dict) or not motions:
        raise ValueError("导出文件没有保存姿势或固化骨骼的动作")
    source = roster.OUT / "final" / f"{hero}.json"
    if not source.is_file():
        raise ValueError(f"缺少第一批 {hero} 的 Blender 回读数据，请先生成 {source}")
    actor = json.loads(source.read_text("utf-8-sig"), object_pairs_hook=poses.unique_object)
    if actor.get("id") != hero:
        raise ValueError(f"{hero} 的原始形态文件不匹配")
    clips = {c["id"]: c for c in actor["clips"]}
    markers = {}
    for label, record in motions.items():
        if not isinstance(record, dict) or record.get("hero") != hero:
            raise ValueError(f"{label} 不属于当前审阅室 {hero}")
        action = record.get("action")
        if not isinstance(action, str) or label != f"{hero}/{action}" or action not in clips:
            raise ValueError(f"{label} 与当前动作不匹配")
        clip = clips[action]
        keys = poses.read_keys(label, record, actor, clip)
        # Mark only authored keys, never the idle loop's synthetic endpoints.
        markers[action] = sorted(key["frame"] for key in record["keys"])
        poses.apply_keys(clip, keys)
        poses.apply_locks(label, record.get("locks", {}), actor, clip)
    return {hero: (actor, markers)}


def bake(actors, destination=None):
    import pose_to_blend as poses

    # Reuse the standard baker's new-directory checks, marker placement, and
    # original idle height. Restore both roots for repeated imports in Python.
    previous_out, previous_source = poses.blend.OUT, poses.SOURCE
    if destination is not None:
        destination = destination.resolve()
        for root in (previous_out, roster.OUT):
            for folder in ("raw", "final", "blend", "review", "viewer"):
                if destination.is_relative_to((root / folder).resolve()):
                    raise ValueError("请选择原始动作、工程和审阅页以外的新目录")
    try:
        poses.blend.OUT = roster.OUT
        poses.SOURCE = roster.OUT / "final"
        return poses.bake(actors, destination)
    finally:
        poses.blend.OUT, poses.SOURCE = previous_out, previous_source


def main():
    parser = argparse.ArgumentParser(description="将第一批审阅室的姿势和骨骼固化应用到新 Blender 工程")
    parser.add_argument("poses", type=Path, help="第一批独立审阅室导出的动作与批注 JSON")
    parser.add_argument("-o", "--out", type=Path, help="必须是新目录，默认在 target/motionlab/batch1/edits 下创建")
    args = parser.parse_args()
    try:
        actors = prepare(args.poses)
        result = bake(actors, args.out)
    except (ValueError, OverflowError, OSError) as exc:
        parser.error(str(exc))
    except ModuleNotFoundError as exc:
        parser.error(f"缺少 {exc.name}，请使用安装了 bpy 4.5 的 Python 3.11 环境")
    print(f"已生成 {result / 'blend' / (next(iter(actors)) + '.blend')}")


if __name__ == "__main__":
    main()
