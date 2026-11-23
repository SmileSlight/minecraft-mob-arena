"""Build the standalone Chinese player guide from the catalog and played kits."""

import json
import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs"
CATALOG = ROOT / "mob-core/src/main/resources/professions.json"
OUTPUT = DOCS / "roster-guide.md"
CHAPTERS = ("hero-skills.md", "new-mob-designs.md", "enderman-piglin.md", "ghast-slime.md")
SECTION = re.compile(r"^#{2,3} ([^\n]+)\n([\s\S]*?)(?=^#{1,3} |\Z)", re.MULTILINE)
SKILL_ROW = re.compile(r"^\| (?:被动|P|[QWER])(?:（变招）)? \|", re.MULTILINE)


def resource_label(hero, profession):
    resource = profession["resource"]
    if resource["type"] == "none":
        return "无"
    special = {"enderman": "虚空能量", "piglin": "战斗金粒"}
    names = {"energy": "能量", "rage": "怒气", "mana": "法力"}
    name = special.get(hero) or names[resource["type"]]
    return f'{name} {resource["max"]:g} · +{resource["regen"]:g}/秒'


def render():
    roster = json.loads(CATALOG.read_text(encoding="utf-8"))["professions"]
    sections = {}
    for chapter in CHAPTERS:
        for heading, body in SECTION.findall((DOCS / chapter).read_text(encoding="utf-8")):
            if heading in sections:
                raise ValueError(f"Duplicate heading in guide sources: {heading}")
            sections[heading] = body.strip()
    skills = sum(len(hero["skills"]) for hero in roster.values())
    title = "# 生物职业大乱斗 · 玩家技能手册 v0.9.0"
    introduction = (
        f"本手册收录 {len(roster)} 个可玩职业和 {skills} 项技能，含形态切换与临时变招。"
        "初次进场可从骷髅、僵尸和苦力怕选起。点击表中的职业名可跳转至技能数值与对抗方法。"
    )
    controls = """## 快捷栏与升级

| 快捷栏 | 如何使用 |
| --- | --- |
| 第 1 格 · 普攻 | 近战武器左键攻击。职业远程武器按说明用右键发射。 |
| 第 2–5 格 · Q、W、E、R | 切格准备、右键施放，成功后立即切回普攻武器。瞄准技能的范围虚线仅自己可见。 |
| 第 6 格 · 被动 | 按 E 打开物品栏，悬停查看说明。被动按技能写明的条件发动。 |

职业最高 18 级。一次有效击杀获得 12 经验。1 升 2 需要 280 经验，3 级累计需要 620，18 级累计需要 20,985。每次升级获得 1 技能点。Q、W、E 的四阶分别在职业 1、3、5、7 级开放，R 在 3、6、9、12 级开放。技能开放时自动取得一阶，其后三阶各花 1 点。按住疾跑键（默认左 Ctrl）切到对应技能格升阶；OP 可右键第 8 格，在英雄面板点「训练升级」升一级，测试加点。第 9 格退出英雄，所有玩家也可用 `/mobcore leave` 退出。

冷却时图标显示剩余秒数。就绪时图标右上角的三个方格表示额外升级次数，升一阶亮一格。变招使用同槽技能的阶数，冷却按招式独立记录。

血条显示当前生命和上限。技能表中的四个数依次对应一到四阶，AD 为攻击力，AP 为法术强度。伤害是计算抗性前的数值，护盾与治疗还会受到施法者属性影响。距离以格计，在 20 TPS 下 20 tick 为 1 秒。队友指施法者记分板上的同队玩家。"""
    overview = [
        "## 职业索引与面板",
        "",
        "表中除满级生命外均为一级裸属性。资源列同时列出上限与每秒自然回复。",
        "",
        "| 职业 | 一级生命 | 满级生命 | 攻击力 | 法强 | 护甲 / 魔抗 | 攻速（次/秒） | 普攻射程（格） | 资源 |",
        "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |",
    ]
    content = []
    for hero, profession in roster.items():
        name = profession["name"]
        body = sections[name]
        entries = profession["skills"].values()
        if len(SKILL_ROW.findall(body)) != len(profession["skills"]):
            raise ValueError(f"Wrong number of skill rows for {name}")
        for entry in entries:
            if entry["name"] not in body:
                raise ValueError(f"Missing skill for {name}: {entry['name']}")
        stats = profession["stats"]
        last = profession["progression"]["maxLevel"]
        hp = stats["health"]
        maximum = hp + (last - 1) * profession["growth"].get("health", 0)
        overview.append(
            f"| [{name}](#{hero}) | {hp:g} | {maximum:g} | {stats['attack_damage']:g} "
            f"| {stats['ability_power']:g} | {stats['armor']:g} / {stats['magic_resist']:g} "
            f"| {stats['attack_speed']:g} | {stats['attack_range']:g} | {resource_label(hero, profession)} |"
        )
        content.append(f'<a id="{hero}"></a>\n\n## {name}\n\n{body}')
    return "\n\n".join([title, introduction, controls, "\n".join(overview), *content]) + "\n"


if __name__ == "__main__":
    OUTPUT.write_text(render(), encoding="utf-8")
    print(OUTPUT)
