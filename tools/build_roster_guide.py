"""Build the Chinese player guide directly from the editable combat catalog."""

import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs"
CATALOG = ROOT / "mob-core/src/main/resources/professions.json"
OUTPUT = DOCS / "roster-guide.md"


def resource_label(hero, profession):
    resource = profession["resource"]
    if resource["type"] == "none":
        return "无"
    special = {"enderman": "虚空能量", "piglin": "战斗金粒"}
    names = {"energy": "能量", "rage": "怒气", "mana": "法力"}
    name = special.get(hero) or names[resource["type"]]
    return f'{name} {resource["max"]:g} · +{resource["regen"]:g}/秒'


def render():
    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    roster = catalog["professions"]
    skills = sum(len(hero["skills"]) for hero in roster.values())
    title = "# 生物职业大乱斗 · 玩家技能手册 v0.9.0 状态与普攻重设计"
    introduction = (
        f"本手册收录 {len(roster)} 个可玩职业和 {skills} 项技能，含形态切换与临时变招。"
        "本轮为 Paper / Minecraft Java 原版客户端 1.21.11、Java 21 的 0.9.0 候选版，无需客户端 Mod。"
        "初次进场可从骷髅、僵尸和苦力怕选起。点击表中的职业名可跳转至技能数值与对抗方法。"
        "以下技能描述、消耗、冷却和状态引用直接来自同一份 professions.json，不再从旧设计稿拼接。"
        "机制组合与未实现的灵感边界见[状态重设计说明](status-roster-v2.zh-CN.md)。"
        "Core 需要 MobPlatform 与指定 ProtocolLib 5.5.0-dev-20261124；"
        "四插件安装和固定件校验见[依赖准备](dependencies-1.21.11.zh-CN.md)与[操作手册](operations.zh-CN.md)。"
        "客户端包使用 min_format/max_format 75，数据包使用 [94, 1]；本轮 HTML/预览素材冻结，旧 1.21.4 来源不改写。"
    )
    controls = """## 快捷栏与升级

| 快捷栏 | 如何使用 |
| --- | --- |
| 第 1 格 · 普攻 | 所有职业均右键攻击，按住右键按攻速连续攻击，松开停止后续攻击。普通与强化 3D 武器按每轮攻速播放六帧。 |
| 第 2–5 格 · Q、W、E、R | 直接切格在下一服务器 tick 尝试施放并回第 1 格；先在第 1 格按住右键再切格则显示私人范围，松开右键尝试施放。瞄准时切回第 1 格取消，不扣技能资源或冷却，并立刻清除范围。 |
| 第 6 格 · 被动 | 按 E 打开物品栏，悬停查看说明。被动按技能写明的条件发动。 |

职业最高 18 级。一次有效击杀获得 12 经验。1 升 2 需要 280 经验，3 级累计需要 620，18 级累计需要 20,985。每次升级获得 1 技能点。Q、W、E 的四阶分别在职业 1、3、5、7 级开放，R 在 3、6、9、12 级开放。技能开放时自动取得一阶，其后三阶各花 1 点。按住疾跑键（默认左 Ctrl）切到对应技能格升阶；OP 可右键第 8 格，在英雄面板点「训练升级」升一级，测试加点，OP 第 9 格退出。所有玩家也可用 `/mobcore leave` 退出。新的晋阶事务支架不替换当前等级、技能点和存档。

冷却时图标显示剩余秒数。就绪时图标右上角的三个方格表示额外升级次数，升一阶亮一格。变招使用同槽技能的阶数，冷却按招式独立记录。

在 20 TPS 下，切格与松手请求通常下一 tick 执行；动画按周期采样，不是伤害结算时钟，高攻速会跳帧。1.21.11 原生 USE_EFFECTS 去除物品使用自身减速并允许疾跑，不倍增移动属性；职业/Buff 减速和饥饿规则仍有效，组件失败或旧/未知/快照协议会拒绝职业右键输入。八个远程用真实原生箭或不爆炸、不点火的安全 Snowball 载体，其余为视线近战。公共装饰只发包，不代表旧机关或普攻弹体已全虚拟化。[普攻模型与边界](basic-attack-art-v3.zh-CN.md)

血条显示当前生命和上限，并区分原版吸收与职业护盾；当前原生生命上限 1024 未改动。生命伤害确认后才有飘字，暴击为更大粗体金字，纯盾吸收不冒充扣血。技能表的四个数对应一到四阶，AD 为攻击力、AP 为法强；伤害为抗性前数值，盾/治疗另受属性和重伤影响。距离以格计，20 TPS 下 20 tick 为一秒，队友按施法者记分板识别。真实画面与输入仍待客户端验收。

状态 UI 显示已承受的 Buff、Debuff、形态、标记与剩余时间，名称相同不表示无限叠层；强短结束后弱长可继续，只有写明的词条使用层数。光环按距离/独立来源更新，真实退出才按配置解除或保留尾效。切职/卸职撤回自己的状态、姿态、连招、光环与旧动作，但保留已经完成施加的外来 Buff/Debuff 和其他来源仍覆盖自己的光环；死亡/退出/换世界与重载仍完整清理。旧 lease 失效后回调不能继续，保留状态不是恢复旧技能。护盾显示真实容量/类型，直接治疗不伪造持续 Buff；致死普攻仅在原始 lease 有效时允许攻击者自身触发，不对尸体追加目标效果。[原生战斗适配边界](combat-adapter-boundaries.zh-CN.md)"""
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
        weapon = profession.get("weapon", {})
        ranged = weapon.get("mode") in {"ranged", "arrow"}
        projectile = {"arrow": "原生箭", "fireball": "安全火球", "wither_skull": "安全凋零头",
                      "prismarine": "安全海晶光弹"}.get(weapon.get("projectile", "arrow"), "自定义弹体")
        attack = projectile if ranged else "视线近战"
        rows = [profession["description"], "",
                f"**普攻：** {weapon.get('name', '职业武器')} · {attack} · 右键触发，按住连续攻击。",
                "", "| 槽位 | 技能 | 实际效果与四阶数值 | 消耗 | 基础冷却 |", "| --- | --- | --- | ---: | ---: |"]
        for ident, entry in profession["skills"].items():
            trigger = entry["trigger"]
            slot = "QWER"[entry["slot"] - 1] + ("（变招）" if trigger == "variant" else "") if trigger in ("cast", "variant") else "被动"
            rows.append(f"| {slot} | {entry['name']} | {entry['description'].replace('|', ' / ')} | {entry.get('cost', 0):g} | {entry.get('cooldown', 0):g}秒 |")
        referenced = []
        for entry in profession["skills"].values():
            for effect in entry["effects"]:
                if effect["type"] in ("buff", "toggle_buff") and effect["key"] not in referenced:
                    referenced.append(effect["key"])
        if referenced:
            rows += ["", "**状态引用**", ", ".join(f"{catalog['buffs'][key]['name']} (`{key}`)" for key in referenced) + "。状态强度、时长和来源以该次技能为准。"]
        body = "\n".join(rows)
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
