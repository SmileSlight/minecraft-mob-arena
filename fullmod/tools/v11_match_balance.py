"""Validate the hand-tuned 5v5 source data and sync its runtime fallback.

The individual profession/status files are authoritative. Updating the fallback
must never restore numbers from an earlier balance pass.
"""
import argparse
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "src/main/resources/data/mobarena/mobarena"
TABLE = ROOT.parent / "docs/acceptance/v11/alpha5/levels.zh-CN.md"


def load(path):
    return json.loads(path.read_text(encoding="utf-8"))


def sync_rows(catalog, key, folder):
    paths = {p.stem: p for p in (DATA / folder).glob("*.json")}
    diff = paths.keys() ^ catalog[key].keys()
    if diff:
        raise ValueError(f"{folder} and fallback ids differ: {sorted(diff)}")
    return {name: load(paths[name]) for name in catalog[key]}


def check(name, hero):
    rule = hero["progression"]
    if (rule["maxLevel"], rule["pointsPerLevel"], rule.get("bonusPointLevels", [])) != (18, 1, []):
        raise ValueError(f"{name}: expected one point per level without bonus grants")
    active = {}
    for key, skill in hero["skills"].items():
        slot = skill.get("slot", 0)
        if not slot:
            continue
        expected = (3, 6, 5) if slot == 4 else (5, 1, 2)
        if (skill["maxRank"], skill["requiredLevel"], skill["levelStep"]) != expected:
            raise ValueError(f"{name}/{key}: expected maxRank, requiredLevel, levelStep {expected}")
        if skill.get("trigger", "cast") != "cast":
            continue
        if slot in active:
            raise ValueError(f"{name}: duplicate active slot {slot}")
        active[slot] = skill
        if min(times(skill)) < 0 or (slot == 4 and min(times(skill)) <= 0):
            raise ValueError(f"{name}/{key}: invalid cooldown")
    if set(active) != {1, 2, 3, 4}:
        raise ValueError(f"{name}: incomplete active skill set")
    return active


def times(skill):
    return [skill["cooldown"] + i * skill.get("cooldownPerRank", 0) for i in range(skill["maxRank"])]


def row(hero, active):
    def stat(key, level):
        return hero["stats"][key] + (level - 1) * hero["growth"].get(key, 0)
    def timer(slot):
        cd = times(active[slot])
        if slot == 4:
            return " / ".join(f"{v:g}" for v in cd)
        return f"{cd[0]:g}" if cd[0] == cd[-1] else f"{cd[0]:g}→{cd[-1]:g}"
    hp = " / ".join(f"{stat('health', l):g}" for l in [1, 6, 11, 16, 18])
    defenses = f"{stat('armor',18):g} / {stat('magic_resist',18):g}"
    return "| " + " | ".join([hero["name"], hp, defenses, *(timer(i) for i in [1, 2, 3]),
                              active[4]["name"], timer(4)]) + " |"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="update fallback and balance table")
    args = parser.parse_args()
    path = DATA / "catalog/default.json"
    catalog = load(path)
    heroes = sync_rows(catalog, "professions", "professions")
    buffs = sync_rows(catalog, "buffs", "statuses")
    table = [
        "# 裸装成长和技能冷却", "",
        "生命列依次为 1、6、11、16、18 级。双抗取 18 级。未计装备、符文、增益及护盾。",
        "冷却以秒计，Q、W、E 显示一阶至五阶的基础冷却，R 显示 6、11、16 级解锁的三档。充能技的补充时间、变招和命中返还另按技能说明结算。",
        "", "| 英雄 | 生命 | 护甲 / 魔抗 | Q | W | E | 大招 | R |",
        "| --- | --- | --- | --- | --- | --- | --- | --- |",
    ]
    for name, hero in sorted(heroes.items()):
        table.append(row(hero, check(name, hero)))
    data = "\n".join(table) + "\n"
    if args.write:
        catalog.update(professions=heroes, buffs=buffs)
        path.write_text(json.dumps(catalog, indent=2, ensure_ascii=False, allow_nan=False) + "\n",
                        encoding="utf-8", newline="\n")
        TABLE.parent.mkdir(parents=True, exist_ok=True)
        TABLE.write_text(data, encoding="utf-8", newline="\n")
    elif (heroes != catalog["professions"] or buffs != catalog["buffs"]
          or not TABLE.exists() or TABLE.read_text(encoding="utf-8") != data):
        raise SystemExit("Fallback or balance table is stale. Re-run with --write.")
    print(f"{len(heroes)} heroes, {len(buffs)} statuses, {4*len(heroes)} active slots")


if __name__ == "__main__":
    main()
