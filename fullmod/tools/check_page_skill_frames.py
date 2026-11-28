"""Check the first two roster pages against an explicit previous release, using shipped data.

--table writes one evidence row per actual weapon, active, alternate and passive.
This audit does not start Minecraft or infer playtest outcomes from authored data.
"""
import argparse
import json
from pathlib import Path
import re
import subprocess
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "fullmod/src/main/resources"
DATA = RES / "data/mobarena/mobarena"
CATALOG = DATA / "catalog/default.json"
SCENES = RES / "assets/mobarena/native_skill_scenes.json"
STAGES = ("windup", "warning", "cast", "projectile", "field", "impact")
STAGE_NAMES = dict(zip(STAGES, ("蓄势", "预警", "释放", "弹道", "区域", "命中")))
SOURCES = {"basic": "普攻", "cast": "施法", "area": "区域延迟", "channel": "引导", "charge": "蓄力", "trigger": "事件"}
HEROES = ("bee", "blaze", "cave_spider", "charged_creeper", "creeper", "drowned", "elder_guardian",
          "ender_dragon", "enderman", "ghast", "guardian", "iron_golem", "killer_rabbit", "magma_cube",
          "mutant_zombie", "panda")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def previous(base, path):
    return subprocess.check_output(["git", "show", f"{base}:{path.relative_to(ROOT).as_posix()}"], cwd=ROOT)


def read(path):
    return json.loads(path.read_bytes())


def strings(value):
    if isinstance(value, str):
        yield value
    elif isinstance(value, dict):
        for key, item in value.items():
            yield key
            yield from strings(item)
    elif isinstance(value, list):
        for item in value:
            yield from strings(item)


def checked_scope(base, catalog, old, scenes, prior):
    heroes = catalog["professions"]
    require(heroes.keys() == old["professions"].keys() == scenes["skills"].keys(), "Roster/scene ID set changed")
    require(tuple(sorted(k for k, v in heroes.items() if not v.get("hidden"))[:16]) == HEROES,
            "The visible 16-hero roster has changed; review authored coverage")
    for hero in heroes.keys() - set(HEROES):
        require(heroes[hero] == old["professions"][hero] and scenes["skills"][hero] == prior["skills"][hero]
                and scenes["heroShields"].get(hero) == prior["heroShields"].get(hero), f"Unrelated hero changed: {hero}")
    for name, hero in heroes.items():
        require(read(DATA / f"professions/{name}.json") == hero, f"{name}: standalone profession differs")
    for key, status in catalog["buffs"].items():
        require(read(DATA / f"statuses/{key}.json") == status, f"{key}: standalone status differs")
    for key in ("buffs", "visuals", "models"):
        require(catalog[key] == old[key], f"Unscoped catalog changes in {key}")
    for key in ("shields", "objects", "visuals"):
        require(scenes[key] == prior[key], f"Unscoped VFX binding change in {key}")
    target_refs = set().union(*(set(strings(old["professions"][k])) for k in HEROES))
    # The server applies this variant when the spider walks over its live web cells.
    target_refs.add("cave_spider_web_stride_v9")
    other_refs = set().union(*(set(strings(old["professions"][k])) for k in heroes.keys()-set(HEROES)))
    for status in prior["statuses"].keys() | scenes["statuses"].keys():
        if prior["statuses"].get(status) != scenes["statuses"].get(status):
            require(status in target_refs - other_refs, f"Shared or unrelated status art changed: {status}")
    require(old["professions"]["bee"]["skills"]["sting"] == heroes["bee"]["skills"]["sting"], "Bee R rule changed")
    require(prior["skills"]["bee"]["sting"] == scenes["skills"]["bee"]["sting"]
            and prior["statuses"]["bee_stingless"] == scenes["statuses"]["bee_stingless"], "Bee R scene changed")
    for path in (RES / "assets/mobarena/textures/effect/honeycomb_tile.png",
                 ROOT / "fullmod/art/bee_sting_scene.py", ROOT / "fullmod/tools/v9_bee_sting.py",
                 ROOT / "fullmod/tools/fixtures/v9/BeeStingRecoveryFixture.java",
                 ROOT / "fullmod/src/main/java/dev/mobarena/fullmod/server/BeeStingRecovery.java",
                 ROOT / "fullmod/src/client/java/dev/mobarena/fullmod/client/BeeStingAudio.java",
                 ROOT / "fullmod/src/client/java/dev/mobarena/fullmod/visual/BeeStingVisuals.java"):
        before, current = previous(base, path), path.read_bytes()
        equal = before == current if path.suffix == ".png" else before.splitlines() == current.splitlines()
        require(equal, f"Bee R asset changed: {path.name}")


def frame_values(row, kind, location):
    presentation = row["presentation"]
    frame = presentation["frameProfile"]
    source = frame["windupSource"]
    windup, active = frame["windupTicks"], frame["activeTicks"]
    recovery, tail = presentation.get("castRecovery", 0), frame["cancelableTicks"]
    buffer = frame["bufferTicks"]
    require(source in SOURCES and all(type(n) is int and n >= 0 for n in (windup, active, recovery, tail, buffer))
            and active >= 1 and buffer <= 3, f"{location}: invalid timing")
    require(0 <= frame["windupMoveSpeedMult"] <= 1 and frame["interruptibleBy"] in ("NONE", "STANDARD", "HARD_CC_ONLY")
            and 0 <= frame["interruptCooldownTicks"] <= 40, f"{location}: invalid control policy")
    if kind == "被动":
        require(source == "trigger" and windup == buffer == 0 and "castWindup" not in presentation
                and "castRecovery" not in presentation, f"{location}: automatic trigger can lock input")
    elif kind == "普攻":
        require(source in ("basic", "cast") and 2 <= buffer <= 3, f"{location}: invalid attack profile")
    else:
        require(source not in ("trigger", "basic") and 2 <= buffer <= 3 and tail > 0,
                f"{location}: missing action buffer or tail")
        require(presentation["castWindup"] == (windup if source == "cast" else 0),
                f"{location}: windup can be charged twice")
        if source == "area":
            require(windup == row["area"]["delay"], f"{location}: telegraph differs from authoritative area delay")
    return f"{windup}/{active}/{recovery}/{tail}", ("普攻" if kind == "普攻" else SOURCES[source]), buffer


def scene_values(row, scene, old_scene, kind, location):
    stages, visual = scene["stages"], scene.get("visual", {})
    if scene.get("hidden"):
        require(kind == "被动", f"{location}: active skill scene is hidden")
        return ("—", "隐藏状态或由实际触发者显示", 0, 0)
    require(stages.keys() == set(STAGES), f"{location}: incomplete scene stage map")
    fx = visual.get("groundFx")
    if kind != "被动":
        require(fx, f"{location}: missing authored ground effect")
    if fx:
        require(fx["role"] in {"attack", "benefit", "control"} and len({fx[k] for k in ("attack", "control", "benefit")}) == 3
                and all(re.fullmatch(r"#[a-fA-F0-9]{6}", fx[k]) for k in ("attack", "benefit", "control")),
                f"{location}: invalid visual role or palette")
        require(fx["budget"] == (48 if row.get("slot") == 4 else 24), f"{location}: wrong particle cap")
        require(fx["socket"] in {"mouth", "eye", "tail", "claw", "weapon", "core", "feet", "body", "wing"}
                and fx["pattern"] in {"ripple", "hex", "fracture", "weave", "current", "ember"}, f"{location}: unsupported projector")
    particles = visual.get("particles", {})
    burst = max((event["count"] for event in particles.values()), default=0)
    require(not fx or burst <= fx["budget"], f"{location}: emission exceeds cap")
    largest_stage = max(map(len, stages.values()))
    if kind != "被动":
        require(largest_stage <= (6 if row["slot"] == 4 else 3), f"{location}: stage exceeds mesh layer budget")
        require(any(stages.values()), f"{location}: active scene has no physical geometry")
    updates = [STAGE_NAMES[k] for k in STAGES if stages[k] != old_scene["stages"][k]]
    detail = "、".join(updates) or ("投影配置" if fx else "沿用触发场景")
    return (fx["socket"] if fx else "—", detail, largest_stage, burst)


def audit(base):
    catalog, scenes = read(CATALOG), read(SCENES)
    old, prior = json.loads(previous(base, CATALOG)), json.loads(previous(base, SCENES))
    checked_scope(base, catalog, old, scenes, prior)
    rows = []
    for name in HEROES:
        hero = catalog["professions"][name]
        require(hero["skills"].keys() == old["professions"][name]["skills"].keys() == scenes["skills"][name].keys(),
                f"{name}: lost/extra skill ID")
        old_hero = old["professions"][name]
        require({k: v for k, v in hero.items() if k not in {"weapon", "skills"}}
                == {k: v for k, v in old_hero.items() if k not in {"weapon", "skills"}},
                f"{name}: unrelated hero metadata changed")
        moves = [("basic", hero["weapon"]), *hero["skills"].items()]
        for key, rule in moves:
            where = f"{name}/{key}"
            if where == "bee/sting":
                rows.append((hero["name"], key, rule["name"], "R", "5/3/3/7", "专用", 3, "tail", "沿用蜂针和地阵", "专用", "专用"))
                continue
            trigger = rule.get("trigger")
            old_rule = old_hero["weapon"] if key == "basic" else old_hero["skills"][key]
            require({k: v for k, v in rule.items() if k not in {"presentation", "sounds"}}
                    == {k: v for k, v in old_rule.items() if k not in {"presentation", "sounds"}},
                    f"{where}: unrelated gameplay rule changed")
            kind = "普攻" if key == "basic" else "主动" if trigger == "cast" else "变招" if trigger == "variant" else "被动"
            timing, owner, buffer = frame_values(rule, kind, where)
            if kind == "普攻":
                visual = ("—", "普攻反馈", "—", "—")
            else:
                visual = scene_values(rule, scenes["skills"][name][key], prior["skills"][name][key], kind, where)
            label = kind if kind in ("被动", "普攻") else ("变招 " if kind == "变招" else "")+"QWER"[rule["slot"]-1]
            rows.append((hero["name"], key, rule["name"], label, timing, owner, buffer, *visual))
    require(len(rows) == 109, f"Expected 109 actions; reviewed {len(rows)}")
    return rows


def write_table(path, rows):
    lines = ["# 前两页英雄逐招覆盖", "",
             "范围覆盖 16 次普通攻击、64 个基础主动技能、5 个变招和 24 个自动触发记录。名单取自标准高度名册的前 16 位可见英雄。窗口较矮时每页显示人数会减少。",
             "", "四段以游戏刻表示，依次为前摇、生效、硬直、可取消尾段。普攻实际尾段按攻速周期结算。蓄力行的前摇数值指松手后的固定等待，按住的蓄力时长从技能本身读取。引导行标记首次生效，后续脉冲沿用技能时钟。被动由命中、受击、地形或状态事件触发。蜜蜂 R 沿用原有专用逻辑。",
             "", "网格列是单个场景阶段声明的最多网格层数，粒子列是单次配置发射的最大数量。两者均为文件读数。投影点取自地面特效的解剖绑定。改动阶段来自生产场景与上一版的逐项比较。实机观察与运行时断言另列。",
             "", "|英雄|技能（稳定 ID）|输入|四段 tick|时钟来源|缓冲 tick|投影点|相对上一版变更|网格|粒子|",
             "|---|---|---|---|---|---:|---|---|---:|---:|"]
    for hero, key, name, slot, frames, source, buffer, socket, stages, meshes, particles in rows:
        lines.append(f"|{hero}|{name} `{key}`|{slot}|{frames}|{source}|{buffer}|{socket}|{stages}|{meshes}|{particles}|")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines)+"\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", required=True, help="local git commit with the pre-rework alpha.5 production assets")
    parser.add_argument("--table", type=Path, help="write the checked 109-row table")
    parser.add_argument("--jar", type=Path, help="also compare the JAR's production resources")
    args = parser.parse_args()
    rows = audit(args.base)
    if args.jar:
        with ZipFile(args.jar) as jar:
            for path in (CATALOG, SCENES, *(DATA / f"professions/{name}.json" for name in HEROES)):
                require(jar.read(path.relative_to(RES).as_posix()) == path.read_bytes(), f"Stale release entry: {path}")
    if args.table:
        write_table(args.table, rows)
    print(f"{len(HEROES)} heroes, {len(rows)} weapon/skill/trigger rows checked")
