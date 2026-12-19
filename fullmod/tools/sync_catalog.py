"""Check the Fabric catalog and the skill and level tables in docs/heroes.

Use --write after editing the individual profession or status JSON files.
Those files are the source of truth and are never written by this tool.
"""
import argparse
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "src/main/resources/data/mobarena/mobarena"
DOCS = ROOT.parent / "docs/heroes"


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
    link = f"[{hero['name']}](skills.zh-CN.md#{hero['name']})"
    return "| " + " | ".join([link, hp, defenses, *(timer(i) for i in [1, 2, 3]),
                              active[4]["name"], timer(4)]) + " |"


def reference(heroes):
    lines = [
        f"# {len(heroes)} 位英雄技能手册", "",
        "技能说明、基础属性和消耗来自当前模组的职业文件。属性按 1 级裸装列出。普通技能五阶，大招三阶，分别在 6、11、16 级解锁。变招与原技能共用加点。",
        "表中冷却单位为秒，未计急速。消耗只列直接扣除的主资源，生命代价、热量变动、弹药、充能和命中返还见效果栏。多段数值按每段说明阅读。",
        "", "[成长与冷却对照](levels.zh-CN.md)", "",
        " · ".join(f"[{hero['name']}](#{hero['name']})" for _, hero in sorted(heroes.items())), "",
    ]
    units = {"mana": "法力", "energy": "能量", "heat": "热量", "rage": "怒气", "none": "无资源槽"}
    aliases = {"creeper": "火药", "charged_creeper": "电能", "piglin": "战斗金粒"}
    for key, hero in sorted(heroes.items()):
        stats, res = hero["stats"], hero["resource"]
        unit = aliases.get(key, units[res["type"]])
        cap = f"{unit}上限 {res['max']:g}" if res["max"] else unit
        lines.extend([
            f"## {hero['name']}", "",
            f"生命 {stats['health']:g} · 护甲 {stats['armor']:g} · 魔抗 {stats['magic_resist']:g} · "
            f"攻击力 {stats['attack_damage']:g} · 法强 {stats['ability_power']:g} · 攻速 {stats['attack_speed']:g} · "
            f"普攻距离 {stats['attack_range']:g} 格 · {cap}", "",
            "| 技能 | 名称 | 基础冷却 | 消耗 | 效果 |",
            "| --- | --- | --- | --- | --- |",
        ])
        def order(item):
            name, skill = item
            return (0 if name == hero["passiveId"] else skill.get("slot") or 5, skill.get("trigger") == "variant")
        for name, skill in sorted(hero["skills"].items(), key=order):
            slot = skill.get("slot", 0)
            label = "被动" if name == hero["passiveId"] else "联动"
            cd = cost = "—"
            if slot:
                label = "QWER"[slot - 1] + (" 变招" if skill.get("trigger") == "variant" else "")
                values = times(skill)
                cd = " / ".join(f"{v:g}" for v in dict.fromkeys(values))
                if skill["cost"]:
                    cost = f"{skill['cost']:g} {unit}"
            effect = " ".join(skill["description"].strip().splitlines()).replace("|", "｜")
            lines.append(f"| {label} | {skill['name']} | {cd} | {cost} | {effect} |")
        lines.append("")
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="sync catalog/default.json and both Markdown tables")
    args = parser.parse_args()
    path = DATA / "catalog/default.json"
    catalog = load(path)
    heroes = sync_rows(catalog, "professions", "professions")
    buffs = sync_rows(catalog, "buffs", "statuses")
    table = [
        "# 裸装成长和技能冷却", "",
        "生命列依次为 1、6、11、16、18 级。双抗取 18 级。未计装备、符文、增益及护盾。",
        "冷却以秒计，Q、W、E 列出一阶和五阶的基础冷却，数值相同时只列一次。R 列出 6、11、16 级解锁的三档。",
        "点击英雄名可查看[技能手册](skills.zh-CN.md)中各阶数值、充能时间、变招和命中返还。",
        "", "| 英雄 | 生命 | 护甲 / 魔抗 | Q | W | E | 大招 | R |",
        "| --- | --- | --- | --- | --- | --- | --- | --- |",
    ]
    for name, hero in sorted(heroes.items()):
        table.append(row(hero, check(name, hero)))
    tables = {
        DOCS / "skills.zh-CN.md": reference(heroes),
        DOCS / "levels.zh-CN.md": "\n".join(table) + "\n",
    }
    if args.write:
        DOCS.mkdir(parents=True, exist_ok=True)
        catalog.update(professions=heroes, buffs=buffs)
        path.write_text(json.dumps(catalog, indent=2, ensure_ascii=False, allow_nan=False) + "\n",
                        encoding="utf-8", newline="\n")
        for output, content in tables.items():
            output.write_text(content, encoding="utf-8", newline="\n")
    elif (heroes != catalog["professions"] or buffs != catalog["buffs"]
          or any(not output.exists() or output.read_text(encoding="utf-8") != content
                 for output, content in tables.items())):
        raise SystemExit("Fallback or reference tables are stale. Re-run with --write.")
    print(f"{len(heroes)} heroes, {len(buffs)} statuses, {4*len(heroes)} active slots")


if __name__ == "__main__":
    main()
