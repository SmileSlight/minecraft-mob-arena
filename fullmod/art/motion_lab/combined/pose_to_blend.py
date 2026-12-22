"""Import unified review exports into new, full-length Blender projects.

From the repository root, with Python 3.11 and bpy 4.5:
python -B fullmod/art/motion_lab/combined/pose_to_blend.py poses.json

Multiple files may be supplied if their edits do not overlap. The unified
studio supports all clips. Legacy files without a studio use seven actions.
The two dragon forms always retain separate rigs. Text notes are not poses.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path
import sys

LAB = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(LAB), str(LAB.parent)]
from batch1 import roster
from batch2 import registry

ROOT = registry.SHARED_TARGET
OUT = ROOT / "combined"
SOURCE = {**dict.fromkeys(roster.HEROES, roster.OUT),
          **dict.fromkeys(registry.RIG_IDS, registry.BUILD_ROOT),
          "pillager": ROOT / "pillager-v1"}
STUDIOS = {f"batch1-{rig}-v1": {rig} for rig in roster.HEROES}
STUDIOS.update({f"{rig}-v1": {rig} for rig in (*registry.RIG_IDS, "pillager")})
# The flight and grounded variants share one editor and one exported file.
DRAGON = "ender_dragon-client-v2"
STUDIOS[DRAGON] = {"ender_dragon", "ender_dragon_grounded"}
STUDIOS["ender_dragon-v1"] = STUDIOS[DRAGON]
CORE = ("idle", "move", "attack", "q", "w", "e", "r")


def invalid_number(value):
    raise ValueError(f"无效 JSON 数值 {value}")


def read_export(path, records):
    from motion_lab import pose_to_blend as base

    if path.stat().st_size > 30 * 1024 * 1024:
        raise ValueError(f"{path} 超出审阅室的 30 MiB 文件限制")
    package = json.loads(path.read_text("utf-8-sig"), object_pairs_hook=base.unique_object,
                         parse_constant=invalid_number)
    if (not isinstance(package, dict) or package.get("format") != "mobarena-pose-v1"
            or type(package.get("version", 1)) is not int or package.get("version", 1) != 1):
        raise ValueError(f"{path} 不是 mobarena-pose-v1 动作文件")
    legacy = "studio" not in package
    edition = package.get("studio", "all-heroes-v1")
    hub = edition == "all-heroes-v1"
    if not isinstance(edition, str) or (not hub and edition not in STUDIOS):
        raise ValueError(f"{path} 的审阅室标识不受支持")
    allowed = SOURCE if hub else STUDIOS[edition]
    motions = package.get("motions")
    if not isinstance(motions, dict) or not motions:
        raise ValueError(f"{path} 没有已保存的姿势或固化骨骼")
    for label, record in motions.items():
        if not isinstance(record, dict):
            raise ValueError(f"{label} 的动作格式不正确")
        rig, action = record.get("hero"), record.get("action")
        if not isinstance(rig, str) or rig not in allowed:
            raise ValueError(f"{label} 不属于审阅室 {edition}")
        if not isinstance(action, str) or label != f"{rig}/{action}" or (legacy and action not in CORE):
            raise ValueError(f"{label} 与审阅室的动作列表不匹配")
        if type(record.get("frames")) is not int or type(record.get("fps")) is not int:
            raise ValueError(f"{label} 缺少有效帧数或帧率")
        if rig in STUDIOS[DRAGON] and record.get("rig") != DRAGON:
            print(f"跳过旧版末影龙姿势 {label}，模型支点已更换。", file=sys.stderr)
            continue
        actions = records.setdefault(rig, {})
        if action in actions:
            raise ValueError(f"{label} 在多个文件中重复，请先在审阅室合并修改")
        actions[action] = record


def prepare(rig, actions):
    from motion_lab import pose_to_blend as base

    # A studio can edit only a registry entry, never a path from the export.
    source = SOURCE[rig] / "final" / f"{rig}.json"
    actor = json.loads(source.read_text("utf-8-sig"), object_pairs_hook=base.unique_object)
    clips = {clip["id"]: clip for clip in actor["clips"]}
    if (actor["id"] != rig or len(clips) != len(actor["clips"])
            or tuple(clips)[:7] != CORE):
        raise ValueError(f"{source} 与当前原始工程不匹配")
    markers = {}
    for action, record in actions.items():
        label = f"{rig}/{action}"
        if action not in clips:
            raise ValueError(f"当前工程没有动作 {label}")
        clip = clips[action]
        keys = base.read_keys(label, record, actor, clip)
        markers[action] = sorted(k["frame"] for k in record["keys"])
        base.apply_keys(clip, keys)
        base.apply_locks(label, record.get("locks", {}), actor, clip)
        # Match the review editor's import limit for both deltas and locks.
        transforms = [values for key in record["keys"] for values in key["bones"].values()]
        transforms.extend(lock["transform"] for lock in record.get("locks", {}).values())
        if any(abs(value) >= 1e5 for transform in transforms for value in transform[:3]):
            raise ValueError(f"{label} 骨骼位移超出审阅室范围")
    return actor, markers


class Projects:
    """Stream one rig at a time through the shared baker's items() interface."""

    def __init__(self, paths):
        self.records = {}
        for path in paths:
            read_export(path, self.records)
        if not self.records:
            raise ValueError("没有与当前骨架兼容的姿势，请使用新版审阅室保存动作")
        # Validate even the final rig before creating an output directory.
        # Do not retain all 53 expanded sets of animation tracks in memory.
        for rig, actions in self.records.items():
            prepare(rig, actions)

    def items(self):
        from motion_lab import pose_to_blend as base

        for rig, actions in self.records.items():
            # original_height() must read the same edition as the edited idle.
            base.SOURCE = SOURCE[rig] / "final"
            yield rig, prepare(rig, actions)

    def bake(self, destination):
        from motion_lab import pose_to_blend as base

        if destination is not None:
            destination = destination.resolve()
            for root in {ROOT, OUT, *SOURCE.values()}:
                for name in ("raw", "final", "blend", "review", "viewer", "studio"):
                    if destination.is_relative_to((root / name).resolve()):
                        raise ValueError("请选择原始动作、工程和审阅页以外的新目录")
        previous_out, previous_source = base.blend.OUT, base.SOURCE
        try:
            base.blend.OUT = OUT
            # The shared baker creates an exclusive new directory. It also
            # preserves the original idle height and marks only authored keys.
            return base.bake(self, destination)
        finally:
            base.blend.OUT, base.SOURCE = previous_out, previous_source


def main():
    parser = argparse.ArgumentParser(description="导入全英雄审阅室的动作与固化骨骼，生成独立 Blender 工程")
    parser.add_argument("poses", type=Path, nargs="+", help="一个或多个动作与批注 JSON")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("-o", "--out", type=Path, help="新目录，默认在 target/motionlab/combined/edits 内创建")
    mode.add_argument("--check", action="store_true", help="只校验并试算姿势，不写入文件")
    args = parser.parse_args()
    try:
        projects = Projects(args.poses)
        print(f"已校验 {len(projects.records)} 个形态、{sum(map(len, projects.records.values()))} 段动作")
        if not args.check:
            print(f"新工程目录 {projects.bake(args.out) / 'blend'}")
    except ModuleNotFoundError as exc:
        parser.error(f"缺少 {exc.name}，请使用安装了 bpy 4.5 的 Python 3.11 环境")
    except (ValueError, OverflowError, OSError, KeyError, RecursionError) as exc:
        parser.error(str(exc))


if __name__ == "__main__":
    main()
