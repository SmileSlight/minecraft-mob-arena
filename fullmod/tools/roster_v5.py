#!/usr/bin/env python3
"""Author the Fabric v5 roster from tracked records, not the historical Paper catalog.

This is an explicit authoring recipe, never a build or server-start migration.
"""

import argparse
from copy import deepcopy
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "src/main/resources/data/mobarena/mobarena"
COPYWRITING = ROOT / "tools/hero-copywriting.zh-CN.json"
SHIELD_NAMES = {"universal": "白盾", "magic": "魔法紫盾", "black": "免控黑盾",
                "physical": "物理橙盾", "spell": "法术格挡", "projectile": "弹道格挡"}
WEAPON_NAMES = {"ravager": "劫掠双角", "chicken_jockey": "骑手啄刃", "spider_jockey": "蛛网骨弓",
                "skeleton_horse_rider": "亡骑骨矛", "charged_creeper": "导雷撞角",
                "killer_rabbit": "赤瞳裂齿", "mutant_zombie": "裂躯巨爪"}
THEMES = {
    "skeleton": (700, "新手游射射手：穿透、弹药和回程预判，不依赖长期叠层。",
                 ["远距命中换来游射能量；击杀缩短骨镖冷却。", "双发折返骨镖，可穿过一名敌人，回程再命中。", "近身骨踢后重新拉开距离。", "储备骨箭：三次充能换短促的强化射击窗口。", "两段环桩：先封路，再次施放补上第二轮骨桩。"]),
    "zombie": (940, "入门重装战士：越残血越凶，主动花费生命换撕裂，低血盾给一次反打机会。",
               ["低血受击触发不叠加的白盾。", "腐尸扑击命中后返还撕裂的冷却。", "消耗生命横撕，依据自身已损生命提高伤害。", "打开反击窗口，物理护盾保护肉搏。", "尸潮吞噬：短引导后召来两名腐尸帮手。"]),
    "creeper": (850, "入门爆破坦克：普攻攒怒、脱战衰减，预警爆区和蓄力提供清楚的反制。",
                ["普攻与受击积累怒气，怒气随时间衰减。", "持住技能按钮蓄力，扩大爆区与伤害；快捷键立即用基础爆破。", "两段气喷跳：留一段用于撤离。", "一次弹道格挡，换取安全拆弹窗口。", "有预警的十字过载，击杀返还部分冷却。"]),
    "ender_dragon": (1120, "晶巢双姿态法坦：手动栖落改变同槽技能，龙息引导和晶巢脉冲控制空间。",
                     ["晶巢回响在低血时给魔法护盾。", "龙息持续扫射，受击或硬控可以打断。", "翼扫推开敌人并缩短栖落冷却。", "手动切换飞翔与栖落，栖落时Q/W改变。", "拖拽裂隙起终点，龙云延迟爆发并持续灼烧。"]),
    "wither": (1080, "三首亡灵法坦：骨甲、法术格挡与可打断的三首葬歌，召来的凋骨负责压阵。",
               ["受击时低血触发不叠加的物理骨甲。", "三枚独立充能的凋首弹，贯穿后伤害递减。", "凋烙命中会缩短护命棺的冷却。", "护命棺提供一次法术格挡，再用免控黑盾保命。", "三首葬歌分次引导发射，同时唤出两名凋骨守卫。"]),
    "elder_guardian": (1200, "海晶阵地法坦：锁定引导、可破海晶掩体与魔法黑盾，适合队友交叉火力。",
                       ["受到攻击时以棘刺反击，并形成短暂魔法盾。", "锁定后持续聚焦，断视线或控制会终止引导。", "海晶掩体挡人挡弹，敌人可以拆除。", "潮甲黑盾保护队友，盾存续期间免疫控制。", "延迟潮汐产生恐惧，让敌人远离施术者。"]),
    "warden": (1400, "声纹重坦：声纹追猎、真伤音爆和不可被普通受击中断的蓄音，羊毛仍是反制。",
               ["声纹来自附近移动目标而非必须普攻叠层。", "敲地留下延迟声纹区。", "听声守势挡一次飞行弹道。", "追声命中会缩短听声守势。", "定型声束延迟释放真实伤害，并恐惧敌人。"]),
    "stray": (720, "寒骨控制射手：箭支充能、仅英雄命中的冷箭与可破冰镜，兼顾远距和反扑。",
              ["远距命中寒霜目标返还能量。", "冷箭穿过怪物，只命中英雄，至多穿透两名。", "冰镜附一次法术格挡，但范围攻击仍可穿过。", "三次雪步充能用于拉扯。", "冻墓先预警后开裂，击杀刷新一部分雪步。"]),
    "wither_skeleton": (880, "凋骨决斗者：短反击窗口、生命代价、冷却联动与无视护盾的低血斩杀。",
                        ["成功击杀返还全技能的一部分冷却。", "花费生命出炭脊剑，残血越低剑伤越高。", "开短物理盾窗口，成功受击时反击。", "抽鞘加速，命中凋零目标缩短剑技冷却。", "低于生命阈值直接斩杀；阈值以上仍受到普通真伤。"]),
    "drowned": (1020, "水岸长兵：充能三叉戟、潮甲分流与可打断的雷潮引导。",
                ["近水回能和短暂潮甲，保留地形条件。", "三次三叉戟充能，命中返还潮门冷却。", "激流两段，保留一段回岸。", "潮门给盟友免控黑盾并解除软控制。", "雷潮引导持续敲击落点，受击可终止。"]),
    "zombified_piglin": (950, "复仇团战战士：受击标仇、队友号令、凋金守卫和击杀冷却回收。",
                         ["受击立下仇约，击杀被追猎者返还技能冷却。", "金剑双段连击。", "集结为队友叠加白盾，但同名被动不重复叠。", "仇链拖回敌人，命中后缩短金剑冷却。", "召来两名金骨守卫，持续攻击可见敌军。"]),
    "spider": (780, "蛛丝游击：充能蛛线、脆弱假身与拖拽蛛网阵地，利用地形高低差。",
               ["依附表面维持敏捷，不改变玩家碰撞箱。", "双段扑击，第二段留给撤退。", "三次蛛线充能，连接后牵制敌人。", "蜕下可被摧毁的假身，再隐蔽撤离。", "拖拽蛛网的起点与终点，线内持续减速和短禁锢。"]),
    "cave_spider": (740, "矿道毒刺：生命代价、毒囊风险、毒蛛召唤和技能互相刷新。",
                    ["毒牙受击反应以短毒伤压迫，不无限叠层。", "花费生命注毒，命中后缩短穿隙冷却。", "两次穿隙充能，玩家身体体积保持原状。", "可破毒囊提供窄区拒止。", "唤出三只脆弱矿蛛攻击敌人，毒伤与机关形成包夹。"]),
    "silverfish": (800, "石缝机关斗士：蓄力碎颚、短命蠹群与裂砖掩体，不提供实心墙内穿行。",
                   ["贴石表面形成短白盾。", "碎颚蓄力扩大裂口，快捷键立即小范围咬击。", "叫出两只蠹虫搜索近处敌人。", "裂砖可被敌方拆除，拆墙回收碎颚冷却。", "拖拽断层线，预警后连锁震裂。"]),
    "bee": (680, "花圃支援刺客：花粉充能、线性回春光环与用生命换伤害的终针。",
            ["击杀或助战回收花粉，给队友短白盾。", "三次花粉充能，命中后缩短植花冷却。", "双段翼振改变交战距离。", "花圃线性回春和减速，离开仍有短尾效。", "终针消耗生命，按目标损失生命放大伤害。"]),
    "magma_cube": (1040, "熔核代价坦克：血量联动、蓄力压落、双跳和延迟喷口，控制自己的热量。",
                   ["低血受击形成橙色物理护盾。", "蓄力压落，越久范围与熔核冲击越强。", "双段弹跳。", "消耗生命开喷口，回收弹跳冷却。", "熔池先预警后多次脉冲，快慢节奏可以反制。"]),
    "blaze": (760, "过热法师：施法升温、冷却期散热，过热会反噬；火球充能和炉笼引导分工。",
              ["热量满阈值时自灼并强制排热，不能无脑连放。", "三枚火球充能，施法增加热量；弹道可被队友挡住。", "升流短位移用于排热。", "炽棒魔法护盾保护引导，施放增加热量。", "炉笼持续引导连发，普通受击可中断。"]),
    "guardian": (880, "棱镜光路法师：持续激光、棘刺反击、法术格挡和拖拽定型光路。",
                 ["近身受击用棘刺反击。", "激光连续引导，断视线或控制终止。", "双段尾击移动。", "鳞甲提供一次法术格挡及魔法盾。", "拖拽棱镜起终点，沿定型光路持续折射。"]),
    "piglin_brute": (1100, "怒金突围战士：普攻与受击攒怒、满怒自动强化，斧技多段并带斩杀。",
                     ["战斗攒怒，满怒自动进入蛮勇；怒气持续衰减。", "两段破城斧，低血放大斧伤。", "双段践踏，命中回收行军冷却。", "橙盾行军帮助突破飞行火力。", "满怒状态下强化狂战，击杀返还斧技冷却。"]),
    "phantom": (760, "空袭游击：短命僚机、双段俯冲和带预警的航线，不改变玩家身体体积。",
                ["夜行空袭回收能量。", "两次攀升充能。", "双段俯冲，命中缩短盘旋。", "留下一具脆弱幻翼假身诱导瞄准。", "沿拖拽航线唤出两架幻翼僚机压迫敌军。"]),
    "iron_golem": (1350, "护阵重坦：低血保护、两拳充能、弹道守势与白盾修复，避免所有技能都伤害叠层。",
                   ["低血时自动生成不叠加的守护白盾。", "两次铁拳充能，把敌人击飞。", "守花阻挡两次飞行弹道，范围伤害可穿过。", "为近处盟友修复生命与叠加白盾。", "夹阵先预警后拉拢敌人，并以自身已损生命增强冲击。"]),
    "panda": (1250, "黑白代价斗士：蓄力翻滚、可中断休息、反击式喷嚏与可破竹阵。",
              ["低血时形成短橙盾，给起身留窗口。", "蓄力翻滚扩大滚动冲击。", "安睡引导恢复，受击可以打断。", "喷嚏双充能，用于打断和后撤。", "竹阵可交互可拆除，并守护盟友。"]),
    "enderman": (800, "裂隙刺客：保留四秒印记，但加入返影假身、背袭充能与击杀回收，避免重复叠层。",
                 ["普攻或瞬移留下四秒裂隙印记，新印记回复能量，旧印记不续期。", "背袭有两次充能，只能追击带裂隙印记的目标。", "搬砖与投掷形成同槽两段，命中返还返影冷却。", "先留一具可被打碎的假身再闪现，可再次返回。", "夜庭标记多人并开放短冷却折影，击杀回收背袭充能节奏。"]),
    "piglin": (820, "易物信用射手：命中和击杀产出战斗金粒，资源用来换强化箭、盾或脱身，不是商店金币。",
               ["战斗金粒支撑易物，击杀返还弩箭冷却。", "两次猎弩充能，命中后减少追债冷却。", "开启易物窗口，在强化箭、护盾和珍珠间选择。", "追债命中再领取资源。", "结算一次法术格挡与金粒，支付后切换强化招式。"]),
    "ghast": (900, "哭魂炮手：可反弹火球、可打碎的假身、生命代价连射与明显落点预警。",
              ["保留火球反弹博弈，近身受击换短魔法盾。", "两次泪晶充能，命中返还升流冷却。", "假身停留原地吸引对方火力。", "双段升流保留撤退机会。", "消耗生命引导三轮魂火，受击可以打断。"]),
    "slime": (1180, "胶团地形斗士：可争抢胶团、折射、三次压身和双方可踩的弹床，不假装实现濒死复活。",
              ["蜕下胶团作为可争抢资源，低血受击带短白盾。", "胶弹折射，命中缩短弹床冷却。", "三次压身充能。", "弹床对双方生效，靠踩踏而不是主动射击触发。", "三段胶颤，逐次选择落点形成压迫。"]),
}


def write(path, value, compact=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, allow_nan=False,
                    indent=None if compact else 2, separators=(",", ":") if compact else None) + "\n", encoding="utf-8", newline="\n")


def apply_copywriting(catalog, check=False):
    """Keep approved wording separate from the gameplay authoring recipe."""
    if not COPYWRITING.is_file():
        return
    approved = json.loads(COPYWRITING.read_text(encoding="utf-8"))
    if not isinstance(approved, dict):
        raise ValueError("copywriting root must be an object")
    unknown = set(approved) - {"schemaVersion", "professions", "statuses", "sourceDocument", "sourceSha256"}
    if unknown:
        raise ValueError(f"unknown copywriting root fields: {sorted(unknown)}")
    if type(approved.get("schemaVersion")) is not int or approved["schemaVersion"] != 1:
        raise ValueError("copywriting schemaVersion must be 1")
    for key in ("sourceDocument", "sourceSha256"):
        if key in approved and (not isinstance(approved[key], str) or not approved[key].strip()):
            raise ValueError(f"copywriting {key} must be a nonempty string")
    professions = approved.get("professions")
    if not isinstance(professions, dict):
        raise ValueError("copywriting professions must be an object")
    changes = []

    def fields(row, target, allowed, location):
        if not isinstance(row, dict):
            raise ValueError(f"copywriting {location} must be an object")
        unknown = set(row) - allowed
        if unknown:
            raise ValueError(f"unknown copywriting fields at {location}: {sorted(unknown)}")
        for field, value in row.items():
            if field == "skills":
                continue
            if not isinstance(value, str) or not value.strip():
                raise ValueError(f"copywriting {location}.{field} must be a nonempty string")
            changes.append((target, field, value, f"{location}.{field}"))

    for hero_id, row in professions.items():
        if hero_id not in catalog["professions"]:
            raise ValueError(f"unknown copywriting profession ID: {hero_id}")
        hero = catalog["professions"][hero_id]
        fields(row, hero, {"name", "description", "skills"}, hero_id)
        skills = row.get("skills", {})
        if not isinstance(skills, dict):
            raise ValueError(f"copywriting {hero_id}.skills must be an object")
        for skill_id, copy in skills.items():
            if skill_id not in hero["skills"]:
                raise ValueError(f"unknown copywriting skill ID: {hero_id}/{skill_id}")
            fields(copy, hero["skills"][skill_id], {"name", "summary", "description"}, f"{hero_id}/{skill_id}")
    statuses = approved.get("statuses", {})
    if not isinstance(statuses, dict):
        raise ValueError("copywriting statuses must be an object")
    for status_id, row in statuses.items():
        if status_id not in catalog["buffs"]:
            raise ValueError(f"unknown copywriting status ID: {status_id}")
        fields(row, catalog["buffs"][status_id], {"description"}, f"status/{status_id}")
    for target, field, value, location in changes:
        if check:
            if target.get(field) != value:
                raise ValueError(f"catalog copywriting differs from approved {location}")
        else:
            target[field] = value


def active(hero, slot):
    return next((skill for skill in hero["skills"].values()
                 if skill.get("trigger", "cast") == "cast" and skill.get("slot") == slot), None)


def passive(hero):
    return next(skill for skill in hero["skills"].values() if skill.get("slot", 0) == 0)


def effect(kind, target="self", **values):
    return dict(type=kind, target=target, **values)


def add(hero, slot, *effects):
    active(hero, slot).setdefault("effects", []).extend(effects)


def shield(kind="universal", amount=80, duration=60, target="self", **values):
    policy = values.pop("stackPolicy", "replace")
    return effect("shield", target, amount=amount, duration=duration, shieldType=kind,
                  shieldMode="timed", stackPolicy=policy, **values)


def cd(key="all", seconds=0, percent=0):
    return effect("cooldown", key=key, seconds=seconds, percent=percent)


def summon(entity, count=1, duration=160, behavior="attack", health=120, damage=25, interval=20):
    return effect("summon", key="minecraft:" + entity, count=count, duration=duration,
                  summon=dict(behavior=behavior, health=health, damage=damage, range=12, intervalTicks=interval))


def charges(hero, slot, maximum, recharge):
    active(hero, slot)["charges"] = dict(max=maximum, rechargeSeconds=recharge)


def recast(hero, slot, count=2, window=80):
    active(hero, slot)["recast"] = dict(count=count, windowTicks=window)


def charge(hero, slot, ticks=40, maximum=1.8):
    active(hero, slot)["charge"] = dict(maxTicks=ticks, minMultiplier=1, maxMultiplier=maximum, scaleRadius=True)


def channel(hero, slot, duration=40, interval=10, interruptible=True, interrupt_on_damage=None):
    skill = active(hero, slot)
    skill["channel"] = dict(durationTicks=duration, intervalTicks=interval,
                            interruptible=interruptible, interruptOnDamage=interruptible if interrupt_on_damage is None else interrupt_on_damage)
    if "area" in skill:
        skill["area"]["duration"] = duration + 1
        skill["area"]["delay"] = duration if interval == 0 else interval
        skill["area"]["every"] = max(1, interval)
        if interval:
            skill["area"]["hit"] = "repeat"


def drag(hero, slot, length=12, start_range=10):
    skill = active(hero, slot)
    skill["drag"] = dict(startRange=start_range, maxLength=length)
    old = skill.get("area", {})
    skill["area"] = dict(shape="line", anchor="ground", range=start_range, length=length,
                         radius=old.get("width", 1.4) / 2, width=old.get("width", 1.4),
                         height=3, duration=old.get("duration", 80),
                         delay=min(old.get("delay", 10), old.get("duration", 80) - 1), every=old.get("every", 20),
                         hit=old.get("hit", "repeat"), maxTargets=16)


def low_guard(hero, kind="universal", threshold=.35, amount=100, cooldown=28):
    skill = passive(hero)
    for key in ("area", "aura", "blinkRadius"):
        skill.pop(key, None)
    skill.update(trigger="hurt", cooldown=cooldown, cost=0,
                 condition=dict(type="health_below", subject="self", value=threshold),
                 effects=[shield(kind, amount, 80, shieldKey="passive_guard",
                                 scaling=dict(ownerMaxHealth=.08))])


def helper(hero, key, trigger, effects, condition=None, cooldown=0):
    hero["skills"][key] = dict(name="联动 · " + key, summary="由职业机制自动触发。", description="",
                              trigger=trigger, slot=0, maxRank=4, requiredLevel=1, levelStep=5,
                              cooldown=cooldown, cost=0, interval=20, effects=effects)
    if condition:
        hero["skills"][key]["condition"] = condition


def projectile(hero, slot, **values):
    skill = active(hero, slot)
    skill.setdefault("area", {}).setdefault("projectile", {}).update(values)


def addition_signature(item):
    value = deepcopy(item)
    value.pop("oncePerCast", None)
    if value.get("type") == "cooldown":
        for key in ("target", "requireHit"):
            value.pop(key, None)
        if value.get("recipient") == "self": value.pop("recipient")
        if value.get("condition", {}).get("key", "").startswith("v5_wall_"):
            value.pop("condition")
    return json.dumps(value, sort_keys=True, separators=(",", ":"))


def normalize_additions(catalog):
    # Derived once-per-cast metadata must not make a rerun append a second node.
    for hero in catalog["professions"].values():
        for skill in hero["skills"].values():
            unique, seen = [], set()
            for item in skill.get("effects", []):
                derived = item.get("type") in ("cooldown", "summon", "toggle_buff") or (item.get("type") == "resource"
                          and item.get("target", "self") == "self")
                signature = addition_signature(item) if derived else None
                if signature is not None and signature in seen:
                    continue
                if signature is not None: seen.add(signature)
                unique.append(item)
            skill["effects"] = unique


def tune(catalog):
    heroes = catalog["professions"]
    first = catalog.get("designVersion") != 5
    for hero_id, (health, theme, summaries) in THEMES.items():
        hero = heroes[hero_id]
        hero["description"] = theme
        hero["stats"]["health"] = health
        if first:
            hero["growth"]["health"] = round(hero["growth"].get("health", 20) * 1.7, 2)
            for skill in hero["skills"].values():
                for item in skill.get("effects", []):
                    if item.get("type") in ("damage", "chain_damage", "heal", "shield", "break_shield"):
                        item["amount"] = round(item.get("amount", 0) * 1.8, 3)
                        if "perRank" in item:
                            item["perRank"] = round(item["perRank"] * 1.8, 3)
        hero.pop("passiveValues", None)
        p = passive(hero)
        p["maxRank"], p["requiredLevel"], p["levelStep"] = 4, 1, 5
        p["summary"] = summaries[0]
        for slot in range(1, 5):
            active(hero, slot)["summary"] = summaries[slot]
        hero["weapon"]["projectile"] = dict(blockByActors=True, blockByWalls=True, hitPlayers=True,
                                             hitMobs=True, penetration=0, falloff=1)
        if hero["resource"].get("type") == "rage":
            hero["resource"].update(initial=0, regen=-3)
        else:
            hero["resource"]["initial"] = hero["resource"].get("max", 0)
    # Rebuild controlled additions so this recipe can be rerun without duplicating effects.
    def append_once(hero, slot, *items):
        effects = active(hero, slot).setdefault("effects", [])
        for item in items:
            if not any(addition_signature(item) == addition_signature(old) for old in effects):
                effects.append(item)
    h = heroes["skeleton"]
    recast(h, 1, 2, 50); charges(h, 3, 3, 9); recast(h, 4, 2, 40)
    projectile(h, 1, blockByActors=True, blockByWalls=True, hitPlayers=True, hitMobs=True, penetration=1, falloff=.75)
    helper(h, "kill_return", "kill", [cd("shaft", 2), effect("resource", amount=12)])
    h = heroes["zombie"]
    low_guard(h); append_once(h, 1, cd("rend", 2))
    active(h, 2)["healthCost"] = 45
    for item in active(h, 2)["effects"]:
        if item.get("type") == "damage": item["scaling"] = dict(ownerMissingHealth=.12)
    append_once(h, 3, shield("physical", 120, 40)); channel(h, 4, 40, 0)
    append_once(h, 4, summon("zombie", 2, 180))
    h = heroes["creeper"]
    helper(h, "anger_hit", "attack", [effect("resource", amount=15)])
    helper(h, "anger_hurt", "hurt", [effect("resource", amount=12)])
    charge(h, 1); recast(h, 2); append_once(h, 3, shield("projectile", 0, 40, stacks=1))
    helper(h, "detonation_refund", "kill", [cd("overload", 0, .35)])
    h = heroes["ender_dragon"]
    low_guard(h, "magic", .4, 90, 24); channel(h, 1, 40, 10)
    append_once(h, 2, cd("glide", 2))
    active(h, 3).pop("area", None)
    if active(h, 3).get("condition") == dict(type="buff", subject="self", value=1, key="dragon_grounded"):
        active(h, 3).pop("condition")
    active(h, 3)["effects"] = [effect("toggle_buff", key="dragon_grounded"), shield("universal", 90, 40)]
    drag(h, 4, 13, 10)
    h = heroes["wither"]
    low_guard(h, "physical", .5, 120, 25); charges(h, 1, 3, 8)
    projectile(h, 1, blockByActors=True, blockByWalls=True, hitPlayers=True, hitMobs=True, penetration=2, falloff=.7)
    append_once(h, 2, cd("ward", 2)); append_once(h, 3, shield("spell", 0, 60, stacks=1), shield("black", 70, 60))
    channel(h, 4, 60, 20); append_once(h, 4, summon("wither_skeleton", 2, 160, "guard", 140, 20))
    h = heroes["elder_guardian"]
    helper(h, "spine_guard", "hurt", [shield("magic", 70, 40)], cooldown=8)
    append_once(h, 3, shield("black", 150, 80, "ally", stackPolicy="add"))
    channel(h, 1, 40, 10); append_once(h, 4, effect("buff", "enemy", key="fear", duration=30))
    h = heroes["warden"]
    append_once(h, 2, shield("projectile", 0, 45, stacks=1)); append_once(h, 3, cd("listen", 2))
    channel(h, 4, 30, 0, True, False)
    for item in active(h, 4)["effects"]:
        if item.get("type") == "damage": item["key"] = "true"
    append_once(h, 4, effect("buff", "enemy", key="fear", duration=35))
    h = heroes["stray"]
    charges(h, 1, 2, 7); charges(h, 3, 3, 11)
    projectile(h, 1, blockByActors=True, blockByWalls=True, hitPlayers=True, hitMobs=False,
               passThroughExcluded=True, penetration=2, falloff=.75)
    append_once(h, 2, shield("spell", 0, 60, stacks=1)); helper(h, "frost_refund", "kill", [cd("snowshoe", 3)])
    h = heroes["wither_skeleton"]
    helper(h, "execution_refund", "kill", [cd("all", 0, .35)])
    active(h, 1)["healthCost"] = 35
    for item in active(h, 1)["effects"]:
        if item.get("type") == "damage": item["scaling"] = dict(ownerMissingHealth=.08)
    append_once(h, 2, shield("physical", 100, 14))
    append_once(h, 4, effect("execute", "enemy", threshold=.16, ignoreShield=True, amount=60, key="true"))
    h = heroes["drowned"]
    charges(h, 1, 3, 8); recast(h, 2); append_once(h, 1, cd("shore", 1.5))
    append_once(h, 3, shield("black", 120, 60, "ally", stackPolicy="add")); channel(h, 4, 60, 15)
    h = heroes["zombified_piglin"]
    recast(h, 1); append_once(h, 2, shield("universal", 100, 60, "ally", stackPolicy="add"))
    append_once(h, 3, cd("sword", 2)); append_once(h, 4, summon("zombified_piglin", 2, 180, "guard"))
    helper(h, "feud_return", "kill", [cd("all", 0, .3)])
    h = heroes["spider"]
    recast(h, 1); charges(h, 2, 3, 10)
    active(h, 3)["effects"].insert(0, summon("spider", 1, 100, "decoy", 45, 0)) if first else None
    drag(h, 4, 12, 8)
    h = heroes["cave_spider"]
    active(h, 1)["healthCost"] = 25; append_once(h, 1, cd("burrow", 1.5)); charges(h, 2, 2, 9)
    append_once(h, 4, summon("cave_spider", 3, 150, "attack", 65, 15))
    h = heroes["silverfish"]
    charge(h, 1, 35, 1.7); append_once(h, 2, summon("silverfish", 2, 140, "attack", 70, 16))
    append_once(h, 3, cd("gnaw", 2)); drag(h, 4, 11, 8)
    h = heroes["bee"]
    charges(h, 1, 3, 7); append_once(h, 1, cd("flower", 2)); recast(h, 2)
    active(h, 4)["healthCost"] = 80
    for item in active(h, 4)["effects"]:
        if item.get("type") == "damage": item["scaling"] = dict(targetMissingHealth=.15)
    helper(h, "nectar_return", "kill", [effect("resource", amount=20), shield("universal", 70, 40)])
    passive(h)["summary"] = "远距花粉命中换回能量；击杀回收花粉并为自己形成短白盾。"
    h = heroes["magma_cube"]
    low_guard(h, "physical", .4, 110); charge(h, 1, 45, 1.9); recast(h, 2)
    active(h, 3)["healthCost"] = 45; append_once(h, 3, cd("spring", 2))
    h = heroes["blaze"]
    h["resource"].update(type="heat", max=100, initial=0, regen=-7)
    passive(h).pop("area", None)
    passive(h).update(trigger="pulse", interval=20, cooldown=3,
                      condition=dict(type="resource_at_least", subject="self", value=90),
                      effects=[effect("damage", amount=60, key="true"), effect("resource", amount=-60)])
    charges(h, 1, 3, 6)
    for slot in range(1, 5):
        active(h, slot)["cost"] = 0
        append_once(h, slot, effect("resource", amount=18 if slot != 4 else 30))
    append_once(h, 3, shield("magic", 130, 60)); channel(h, 4, 60, 15)
    h = heroes["guardian"]
    channel(h, 1, 40, 10); recast(h, 2); append_once(h, 3, shield("spell", 0, 40, stacks=1), shield("magic", 90, 40))
    drag(h, 4, 14, 10)
    h = heroes["piglin_brute"]
    helper(h, "anger_hit", "attack", [effect("resource", amount=14)])
    helper(h, "anger_hurt", "hurt", [effect("resource", amount=12)])
    helper(h, "full_anger", "pulse", [effect("buff", key="piglin_brute_fury", duration=40)],
           dict(type="resource_at_least", subject="self", value=85))
    recast(h, 1); recast(h, 2); append_once(h, 2, cd("stride", 1.5)); append_once(h, 3, shield("physical", 130, 50))
    helper(h, "axe_return", "kill", [cd("axe", 0, .6)])
    h = heroes["phantom"]
    charges(h, 1, 2, 9); recast(h, 2); append_once(h, 2, cd("bank", 2))
    append_once(h, 3, summon("phantom", 1, 100, "decoy", 40, 0)); drag(h, 4, 14, 9)
    append_once(h, 4, summon("phantom", 2, 140, "guard", 90, 20))
    h = heroes["iron_golem"]
    low_guard(h, "universal", .35, 160, 35); charges(h, 1, 2, 8)
    append_once(h, 2, shield("projectile", 0, 50, stacks=2))
    append_once(h, 3, shield("universal", 140, 60, "ally", stackPolicy="add"))
    for item in active(h, 4)["effects"]:
        if item.get("type") == "damage": item["scaling"] = dict(ownerMissingHealth=.14)
    h = heroes["panda"]
    low_guard(h, "physical", .4, 120, 30); charge(h, 1, 40, 1.8); channel(h, 2, 40, 10)
    charges(h, 3, 2, 9); append_once(h, 4, shield("universal", 100, 60, "ally", stackPolicy="add"))
    h = heroes["enderman"]
    charges(h, 1, 2, 8)
    if first: active(h, 3)["effects"].insert(0, summon("enderman", 1, 70, "decoy", 40, 0))
    helper(h, "rift_return", "kill", [cd("ambush", 3), cd("afterimage", 1.5)])
    if "hurl" in h["skills"]: h["skills"]["hurl"]["effects"].append(cd("afterimage", 2)) if first else None
    h = heroes["piglin"]
    charges(h, 1, 2, 7); append_once(h, 1, cd("warrant", 1.5))
    append_once(h, 4, shield("spell", 0, 60, stacks=1)); helper(h, "credit_return", "kill", [cd("bolt", 3), effect("resource", amount=15)])
    h = heroes["ghast"]
    helper(h, "cry_guard", "hurt", [shield("magic", 75, 40)],
           dict(type="distance_at_most", subject="target", value=4), 10)
    charges(h, 1, 2, 9); append_once(h, 1, cd("updraft", 2))
    append_once(h, 2, summon("ghast", 1, 80, "decoy", 40, 0)); recast(h, 3)
    active(h, 4)["healthCost"] = 70; channel(h, 4, 60, 20)
    h = heroes["slime"]
    charges(h, 2, 3, 9); append_once(h, 1, cd("springboard", 2)); recast(h, 4, 3, 100)
    helper(h, "gel_guard", "hurt", [shield("universal", 90, 60)],
           dict(type="health_below", subject="self", value=.35), 30)
    catalog["buffs"]["dragon_grounded"]["duration"] = 72000
    catalog["designVersion"] = 5


NEW = {
    "ravager": ("劫掠兽", "iron_golem", 1400, "ravager", "minecraft:textures/entity/illager/ravager.png",
                ["抵角白盾", "双角横犁", "劫掠咆哮", "挡箭重蹄", "破阵狂奔"]),
    "chicken_jockey": ("鸡骑士", "zombie", 800, "chicken_jockey", "minecraft:textures/entity/chicken/temperate_chicken.png",
                       ["快步啄击", "三跃追咬", "唤鸡围堵", "遗留假骑", "鸡群奔袭"]),
    "spider_jockey": ("蜘蛛骑士", "skeleton", 850, "spider_jockey", "minecraft:textures/entity/spider/spider.png",
                      ["骑射回能", "缚网骨箭", "蛛群护卫", "骑手换位", "拖网围猎"]),
    "skeleton_horse_rider": ("骷髅马骑兵", "wither_skeleton", 980, "skeleton_horse_rider", "minecraft:textures/entity/horse/horse_skeleton.png",
                             ["亡骑回锋", "蓄势骨矛", "空鞍诱敌", "双段冲马", "亡骨冲锋"]),
    "charged_creeper": ("闪电苦力怕", "creeper", 900, "charged_creeper", "minecraft:textures/entity/creeper/creeper.png",
                        ["导雷怒壳", "蓄能电爆", "雷壳跃迁", "导雷泄压", "雷十字审判"]),
    "killer_rabbit": ("杀人兔", "panda", 660, "killer_rabbit", "minecraft:textures/entity/rabbit/caerbannog.png",
                      ["猎杀续跳", "双跃啮咬", "裂口啃噬", "避刃急退", "赤瞳处决"]),
    "mutant_zombie": ("变异巨尸", "zombie", 1650, "mutant_zombie", "minecraft:textures/entity/zombie/zombie.png",
                      ["裂躯自保", "蓄力巨臂", "腐尸护卫", "吞腐再生", "三段震坟"]),
}


def new_heroes(catalog):
    for hero_id, (name, base, health, model, texture, names) in NEW.items():
        existing_presentation = catalog["professions"].get(hero_id, {}).get("presentation", {})
        h = deepcopy(catalog["professions"][base])
        h["id"] = hero_id
        h["name"] = name
        h["description"] = "变种与组合职业。外观使用原版网格与独立动作，玩家碰撞体积仍与普通玩家相同。"
        h["stats"]["health"] = health
        h["weapon"]["name"] = WEAPON_NAMES[hero_id]
        presentation = h.setdefault("presentation", {})
        # Hover belongs to this hero, not its authoring prototype.
        presentation.pop("hover", None)
        if "hover" in existing_presentation:
            presentation["hover"] = deepcopy(existing_presentation["hover"])
        presentation["appearance"] = dict(model=model)
        h["skins"] = [hero_id]
        h["skills"] = {key: skill for key, skill in h["skills"].items()
                       if skill.get("trigger") in ("cast", "variant") or key == next(iter(h["skills"]))}
        passive(h)["name"] = names[0]
        for slot in range(1, 5): active(h, slot)["name"] = names[slot]
        # New variants keep only mechanisms explicitly defined for this new actor.
        h["skills"] = {key: skill for key, skill in h["skills"].items() if skill.get("trigger") != "variant"}
        for skill in h["skills"].values():
            for key in ("charge", "charges", "channel", "recast", "drag"):
                skill.pop(key, None)
            skill["effects"] = [item for item in skill.get("effects", [])
                                if item.get("type") not in ("cooldown", "summon", "execute")]
        catalog["professions"][hero_id] = h
    h = catalog["professions"]["ravager"]
    low_guard(h, "universal", .4, 180, 32); recast(h, 1)
    active(h, 2).pop("area", None)
    active(h, 2)["area"] = dict(shape="sphere", anchor="fixed", radius=5, height=4, duration=2, delay=0, every=1, hit="once")
    active(h, 2)["effects"] = [effect("buff", "enemy", key="fear", duration=30), effect("damage", "enemy", amount=80, perRank=20)]
    active(h, 3).pop("area", None); active(h, 3)["effects"] = [shield("projectile", 0, 60, stacks=2)]
    charge(h, 4, 40, 2); add(h, 4, effect("buff", "enemy", key="fear", duration=30))
    h = catalog["professions"]["chicken_jockey"]
    recast(h, 1, 3, 70); active(h, 2)["effects"] = [summon("chicken", 3, 140, "attack", 60, 18, 16)]
    active(h, 2).pop("area", None)
    active(h, 3).pop("area", None); active(h, 3)["effects"] = [summon("zombie", 1, 80, "decoy", 40, 0), effect("buff", key="haste", duration=30)]
    active(h, 4)["effects"] = [summon("chicken", 4, 180, "attack", 80, 20, 16)]
    active(h, 4).pop("area", None)
    h = catalog["professions"]["spider_jockey"]
    charges(h, 1, 2, 7); add(h, 1, effect("buff", "enemy", key="root", duration=15))
    active(h, 2).pop("area", None); active(h, 2)["effects"] = [summon("spider", 2, 160, "guard", 100, 20)]
    active(h, 3).pop("area", None); active(h, 3)["effects"] = [effect("blink", amount=5), shield("physical", 70, 30)]; recast(h, 3)
    drag(h, 4, 12, 8); active(h, 4)["effects"] = [effect("buff", "enemy", key="slow", duration=30), effect("damage", "enemy", amount=30, perRank=8)]
    h = catalog["professions"]["skeleton_horse_rider"]
    charge(h, 1, 40, 1.8); active(h, 2).pop("area", None); active(h, 2)["effects"] = [summon("skeleton_horse", 1, 100, "decoy", 50, 0)]
    active(h, 3).pop("area", None); active(h, 3)["effects"] = [effect("dash", amount=7 / 4.8), shield("universal", 60, 30)]; recast(h, 3)
    drag(h, 4, 15, 10); active(h, 4)["effects"] = [effect("damage", "enemy", amount=100, perRank=30, key="true"), effect("knockback", "enemy", amount=1.2)]
    h = catalog["professions"]["charged_creeper"]
    helper(h, "anger_hit", "attack", [effect("resource", amount=18)])
    helper(h, "anger_hurt", "hurt", [effect("resource", amount=14)])
    charge(h, 1, 45, 2); add(h, 3, shield("black", 140, 60), effect("resource", amount=-30))
    active(h, 4).setdefault("area", {}).update(delay=40, duration=44, every=1)
    for item in active(h, 4)["effects"]:
        if item.get("type") == "damage": item.update(key="true", scaling=dict(ownerMaxHealth=.08))
    h = catalog["professions"]["killer_rabbit"]
    h["stats"].update(attack_speed=1.25, attack_range=2.6, move_speed=.12)
    passive(h).pop("condition", None); passive(h)["trigger"] = "kill"; passive(h)["cooldown"] = 0
    passive(h)["effects"] = [cd("roll", 0, 1), effect("heal", amount=90, perRank=15)]
    charges(h, 1, 2, 6); active(h, 2).pop("area", None)
    active(h, 2)["effects"] = [effect("damage", "enemy", amount=85, perRank=25, scaling=dict(targetMissingHealth=.1))]
    active(h, 3).pop("area", None); active(h, 3)["effects"] = [shield("spell", 0, 14, stacks=1), effect("recoil", amount=3 / 4.8)]
    active(h, 4)["effects"] = [effect("execute", "enemy", threshold=.18, ignoreShield=True, amount=100, perRank=25, key="true")]
    active(h, 4)["area"] = dict(shape="cone", anchor="fixed", length=3, radius=3, angle=65, duration=2, delay=0, every=1, hit="once")
    h = catalog["professions"]["mutant_zombie"]
    low_guard(h, "universal", .3, 200, 45); charge(h, 1, 45, 2)
    active(h, 2).pop("area", None); active(h, 2)["effects"] = [summon("zombie", 2, 200, "guard", 220, 30)]
    active(h, 3).pop("area", None); active(h, 3)["effects"] = [effect("heal", amount=150, perRank=40)]
    active(h, 3)["healthCost"] = 40; channel(h, 3, 40, 0)
    recast(h, 4, 3, 120); add(h, 4, effect("buff", "enemy", key="fear", duration=20))
    for hero_id in NEW:
        hero = catalog["professions"][hero_id]
        passive(hero)["summary"] = passive(hero)["name"] + "：按职业触发条件获得反打或续战能力。"
        for slot in range(1, 5):
            skill = active(hero, slot)
            skill["summary"] = skill["name"] + "：" + mechanism_summary(skill)


def configure_hover(catalog):
    for hero_id in ("bee", "blaze", "ghast", "phantom", "wither", "ender_dragon"):
        hover = dict(enabled=True, height=.35, bobAmplitude=.03, bobPeriodTicks=72)
        if hero_id == "ender_dragon":
            hover["disabledBuff"] = "dragon_grounded"
        catalog["professions"][hero_id].setdefault("presentation", {}).setdefault("hover", hover)


def values(item, ranks):
    return "/".join(f"{item.get('amount', 0) + item.get('perRank', 0) * i:g}" for i in range(ranks))


def mechanism_summary(skill):
    features = []
    if "charges" in skill: features.append("储存独立充能")
    if "recast" in skill: features.append("短窗口内可再次施放")
    if "charge" in skill: features.append("鼠标持住蓄力，扩大冲击")
    if "channel" in skill: features.append("持续引导" if skill["channel"]["intervalTicks"] else "蓄势后释放")
    if "drag" in skill: features.append("拖拽起终点定型")
    if any(i.get("type") == "summon" for i in skill.get("effects", [])): features.append("召出可被击毁的单位")
    if any(i.get("type") == "execute" for i in skill.get("effects", [])): features.append("低血斩杀")
    return "，".join(features) + "。" if features else "按当前目标与范围执行职业效果。"


def configure_refunds(catalog):
    for hero_id, hero in catalog["professions"].items():
        for skill_id, skill in hero["skills"].items():
            if skill.get("trigger", "cast") not in ("cast", "variant"):
                continue
            damage_seen = False
            wall_tag = None
            for item in skill.get("effects", []):
                if item.get("type") in ("summon", "toggle_buff") or (item.get("type") == "resource"
                        and item.get("target", "self") == "self" and not skill.get("area", {}).get("aura")):
                    item["oncePerCast"] = True
                if item.get("type") in ("damage", "blink_strike", "chain_damage", "execute"):
                    damage_seen = item.get("target", "self") == "enemy" or damage_seen
                if item.get("type") == "break_wall":
                    wall_tag = f"v5_wall_{hero_id}_{skill_id}"
                    item["tag"] = wall_tag
                if item.get("type") != "cooldown":
                    continue
                if damage_seen:
                    item.update(target="enemy", recipient="self", requireHit=True)
                elif wall_tag:
                    item.update(target="self", recipient="self")
                    item["condition"] = dict(type="effect", subject="self", key=wall_tag, value=0)
                else:
                    item.update(target="self", recipient="self")


def descriptions(catalog):
    for hero in catalog["professions"].values():
        for skill in hero["skills"].values():
            ranks = skill.get("maxRank", 4)
            details = [skill.get("summary", skill["name"])]
            area = skill.get("area")
            if area:
                shape = area.get("shape", "sphere")
                if shape in ("line", "box"):
                    width = area.get("radius", 2.5) * 2 if shape == "line" else area.get("width", area.get("radius", 2.5) * 2)
                    details.append(f"长度{area.get('length', 5):g}格，宽{width:g}格。")
                elif shape == "cone":
                    details.append(f"扇面长度{area.get('length', 5):g}格，夹角{area.get('angle', 70):g}度。")
                elif shape == "cross":
                    details.append(f"十字单臂长{area.get('length', 5):g}格，宽{area.get('radius', 2.5) * 2:g}格。")
                elif shape == "ring":
                    details.append(f"外圈半径{area.get('radius', 2.5):g}格，内圈半径{area.get('innerRadius', area.get('radius', 2.5) * .5):g}格。")
                    if area.get("centerRadius", 0): details.append(f"中央另有半径{area['centerRadius']:g}格的独立命中区。")
                else:
                    details.append(f"范围半径{area.get('radius', 2.5):g}格。")
                if area.get("delay", 0): details.append(f"{'引导预警' if 'channel' in skill else '预警'}{area['delay'] / 20:g}秒后首次生效。")
                if area.get("anchor") in ("projectile", "path"):
                    rules = area.get("projectile", {})
                    filters = "玩家与怪物" if rules.get("hitPlayers", True) and rules.get("hitMobs", True) else "玩家" if rules.get("hitPlayers", True) else "怪物" if rules.get("hitMobs", True) else "无伤害目标"
                    details.append(f"弹道伤害目标：{filters}；{'实体可拦截，队友也可挡弹' if rules.get('blockByActors', True) else '不会被实体拦截'}；"
                                   f"{'墙体可拦截' if rules.get('blockByWalls', True) else '穿过墙体'}。")
                    if rules.get("passThroughExcluded"): details.append("穿过未被纳入伤害目标的单位。")
                    if rules.get("penetration", 0): details.append(f"首个目标后可再穿透{rules['penetration']}个目标，每次命中保留前次{rules.get('falloff', 1) * 100:g}%伤害。")
            for item in skill.get("effects", []):
                if "damageType" in item:
                    item["key"] = item.pop("damageType")
                for old, new in (("adScale", "adRatio"), ("apScale", "apRatio")):
                    if old in item: item[new] = item.pop(old)
                if item.get("type") in ("blink", "dash", "recoil") and "length" in item:
                    distance = item.pop("length")
                    item["amount"] = distance if item["type"] == "blink" else distance / 4.8
                kind = item.get("type")
                if kind in ("damage", "chain_damage", "blink_strike"):
                    damage = {"physical": "物理", "magic": "魔法", "true": "真实"}.get(item.get("key", "physical"), "物理")
                    text = f"造成{values(item, ranks)}点{damage}伤害"
                    for stat, label in (("adRatio", "攻击力"), ("apRatio", "法术强度")):
                        if item.get(stat): text += f"（+{item[stat] * 100:g}%{label}）"
                    for key, label in (("ownerMaxHealth", "自身最大生命"), ("ownerMissingHealth", "自身已损生命"),
                                       ("targetMaxHealth", "目标最大生命"), ("targetMissingHealth", "目标已损生命")):
                        if item.get("scaling", {}).get(key): text += f"，另加{item['scaling'][key] * 100:g}%{label}"
                    details.append(text + "。")
                elif kind == "shield":
                    shield_kind = item.get("shieldType", "universal")
                    if shield_kind in ("spell", "projectile"):
                        details.append(f"{SHIELD_NAMES[shield_kind]}抵挡{max(1, item.get('stacks', 1))}次，持续{item.get('duration', 40) / 20:g}秒。")
                    else:
                        text = f"获得{values(item, ranks)}点{SHIELD_NAMES[shield_kind]}"
                        for key, label in (("ownerMaxHealth", "自身最大生命"), ("ownerMissingHealth", "自身已损生命")):
                            if item.get("scaling", {}).get(key): text += f"（+{item['scaling'][key] * 100:g}%{label}）"
                        details.append(text + f"，持续{item.get('duration', 60) / 20:g}秒。")
                elif kind in ("buff", "toggle_buff"):
                    status = catalog["buffs"].get(item.get("key"), {})
                    duration = item.get("duration", status.get("duration", 20))
                    details.append(f"{'切换' if kind == 'toggle_buff' else '附加'}「{status.get('name', item.get('key', '状态'))}」，持续{duration / 20:g}秒。")
                elif kind in ("heal", "resource"):
                    details.append(f"{'恢复生命' if kind == 'heal' else '改变职业资源'}{values(item, ranks)}点。")
                elif kind in ("blink", "dash", "recoil"):
                    distance = item.get("amount", 0) * (1 if kind == "blink" else 4.8)
                    details.append(f"{'闪现' if kind == 'blink' else '后撤' if kind == 'recoil' else '突进'}最多{distance:g}格，真实路径仍受碰撞与地形校验。")
                elif kind == "cooldown":
                    target_name = hero["skills"].get(item.get("key"), {}).get("name", "全部技能" if item.get("key", "all") == "all" else item.get("key"))
                    timing = "本次成功命中后" if item.get("requireHit") else "成功拆墙后" if item.get("condition", {}).get("key", "").startswith("v5_wall_") else "触发时"
                    details.append(f"{timing}减少自身「{target_name}」剩余冷却{item.get('seconds', 0):g}秒及{item.get('percent', 0) * 100:g}%。")
                elif kind == "summon":
                    unit = item.get("summon", {})
                    details.append(f"召唤{item.get('count', 1)}个{item['key'].split(':')[-1]}，存续{item.get('duration', 160) / 20:g}秒，"
                                   f"每个生命{unit.get('health', 120):g}，每{unit.get('intervalTicks', 20) / 20:g}秒伤害{unit.get('damage', 0):g}；可以被敌人击毁。")
                    if unit.get("behavior") == "decoy": details.append("假身不主动寻敌攻击，停留在放置处。")
                elif kind == "execute":
                    details.append(f"目标生命低于{item.get('threshold', .15) * 100:g}%时斩杀，{'无视护盾' if item.get('ignoreShield') else '受护盾影响'}；阈值以上造成{values(item, ranks)}点真实伤害。")
            if skill.get("healthCost"): details.append(f"施放消耗{skill['healthCost']:g}点生命，生命不足时不能施放。")
            if "charges" in skill:
                data = skill["charges"]; details.append(f"最多储存{data['max']}次充能，每{data['rechargeSeconds']:g}秒回复一次。")
            if "recast" in skill:
                data = skill["recast"]; details.append(f"{data['windowTicks'] / 20:g}秒内共可施放{data['count']}段，每段仍支付资源。")
            if "charge" in skill:
                data = skill["charge"]; details.append(f"最多蓄力{data['maxTicks'] / 20:g}秒，伤害与范围倍率从{data['minMultiplier']:g}变为{data['maxMultiplier']:g}。")
            if "channel" in skill:
                data = skill["channel"]
                details.append(f"引导{data['durationTicks'] / 20:g}秒，{'受击可打断' if data.get('interruptOnDamage', data['interruptible']) else '普通受击不会打断'}；"
                               f"{'硬控制会打断' if data['interruptible'] else '硬控制不打断该次引导'}，换职、死亡或重载仍会清理。")
                if data["intervalTicks"]:
                    details.append(f"每{data['intervalTicks'] / 20:g}秒结算一轮，上述伤害/治疗数值是每轮数值，不是整段引导总额。")
            elif area and area.get("hit") == "repeat":
                details.append(f"区域持续{area.get('duration', 1) / 20:g}秒，每{area.get('every', 1) / 20:g}秒可再次结算，上述伤害/治疗是每轮数值。")
            if "drag" in skill:
                data = skill["drag"]; details.append(f"起点在自身{data['startRange']:g}格内，拖线最长{data['maxLength']:g}格；按键立即施放默认线。")
            if any(item.get("oncePerCast") for item in skill.get("effects", [])):
                details.append("召唤、切相及自身一次性资源节点按每次施法执行一次，不随伤害脉冲重复。")
            skill["description"] = "\n".join(details)


def guide(catalog):
    heroes = catalog["professions"]
    rows = ["# Fabric 0.5.0 全职业规则手册", "",
            "此文件由 `fullmod/tools/roster_v5.py` 从默认目录生成。数值为裸装基础规则，不含技能极速、状态、装备提供者或服务器外部数据包覆盖。",
            "技能描述中的斜线表示各学习阶数；游戏内已学习技能只显示当前阶数。这里保留完整成长数据供设计与调参。",
            "规则编译与资源引用检查不等于实机玩法、平衡或美术验收。HTML 为全英雄只读技能介绍页，不包含模型、动画或战斗演练。", "",
            f"默认目录：{len(heroes)} 职业，{sum(len(h['skills']) for h in heroes.values())} 技能记录，{len(catalog['buffs'])} 共享状态。", "",
            "| 职业 ID | 名称 | 一级生命 | 普攻武器 | 资源类型 |", "| --- | --- | --- | --- | --- |"]
    for hero_id, hero in heroes.items():
        rows.append(f"| `{hero_id}` | {hero['name']} | {hero['stats']['health']:g} | {hero['weapon']['name']} | {hero['resource'].get('type', 'none')} |")
    labels = {"health": "生命", "attack_damage": "攻击力", "ability_power": "法术强度", "armor": "护甲",
              "magic_resist": "魔法抗性", "attack_speed": "攻击速度", "crit_chance": "暴击几率",
              "crit_multiplier": "暴击倍率", "health_regen": "生命恢复每秒", "mana": "法力",
              "mana_regen": "法力恢复每秒", "ability_haste": "技能极速", "armor_penetration": "物理穿透",
              "life_steal": "生命偷取", "spell_vamp": "法术吸血", "tenacity": "韧性",
              "heal_shield_power": "治疗与护盾效果", "attack_range": "攻击距离格", "move_speed": "原版移动属性"}
    slots = {1: "Q", 2: "W", 3: "E", 4: "R"}
    for hero_id, hero in heroes.items():
        rows.extend(["", f"## {hero['name']} · `{hero_id}`", "", hero.get("description", ""), "",
                     f"普攻：{hero['weapon']['name']}，{'远程' if hero['weapon'].get('mode') == 'ranged' else '近战'}，"
                     f"基础攻击距离 {hero['stats'].get('attack_range', 3):g} 格。资源上限 {hero['resource'].get('max', 0):g}，"
                     f"基础每 5 秒变化 {hero['resource'].get('regen', 0) * 5:g}；负数表示衰减。", "",
                     "| 属性 | 一级基础值 | 每级成长 |", "| --- | --- | --- |"])
        for key, value in hero["stats"].items():
            rows.append(f"| {labels.get(key, key)} (`{key}`) | {value:g} | {hero.get('growth', {}).get(key, 0):g} |")
        for skill_id, skill in hero["skills"].items():
            slot = skill.get("slot", 0)
            prefix = slots.get(slot, "被动" if skill_id == hero.get("passiveId") else "自动联动")
            if skill.get("trigger") == "variant": prefix += "变招"
            rows.extend(["", f"### {prefix} · {skill['name']} · `{skill_id}`", "",
                         f"触发 `{skill.get('trigger', 'cast')}`；基础冷却 {skill.get('cooldown', 0):g} 秒；"
                         f"每段资源消耗 {skill.get('cost', 0):g}；最高 {skill.get('maxRank', 4)} 阶，"
                         f"首学 {skill.get('requiredLevel', 1)} 级，每 {skill.get('levelStep', 1)} 级开放下一阶。", "",
                         skill["description"]])
            if skill.get("condition"):
                rows.extend(["", "触发条件：`" + json.dumps(skill["condition"], ensure_ascii=False, separators=(",", ":")) + "`。"])
            if skill.get("activationBuff"):
                status = catalog["buffs"].get(skill["activationBuff"], {})
                rows.extend(["", f"同槽变招条件：持有「{status.get('name', skill['activationBuff'])}」。"])
    rows.extend(["", "## 实现边界", "",
                 "召唤物是有界原生实体 AI，假身停在原处，不是完整玩家动作镜像。拖拽目前为有界起终点直线，不是任意多边形。",
                 "死亡继续作战、条件复活、完整分身镜像、敌方技能复制和完整战争迷雾尚未实现；这份默认目录不将这些灵感标为可用机制。",
                 "装备、召唤师技能及商店金币由 `BattleLoadout.Provider` 预留。默认无提供者，不能据占位图标购买或使用未设计的物品。", ""])
    return "\n".join(rows)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true", help="check authored records without rewriting them")
    args = parser.parse_args()
    catalog = json.loads((DATA / "catalog/default.json").read_text(encoding="utf-8"))
    guide_path = ROOT.parent / "docs/roster-fabric-0.5.0.zh-CN.md"
    if args.check:
        apply_copywriting(catalog, check=True)
        assert catalog.get("designVersion") == 5
        assert all((DATA / f"professions/{key}.json").is_file() for key in catalog["professions"])
        for key, hero in catalog["professions"].items():
            assert json.loads((DATA / f"professions/{key}.json").read_text(encoding="utf-8")) == hero, key
            assert hero.get("id") == key, key
            assert all(skill.get("summary") and skill.get("description") for skill in hero["skills"].values()), key
            assert all(not any(alias in item for alias in ("damageType", "adScale", "apScale", "length"))
                       for skill in hero["skills"].values() for item in skill.get("effects", []) if item.get("type") in
                       ("damage", "chain_damage", "blink_strike", "execute", "blink", "dash", "recoil")), key
        print(f"v5 authoring parity: {len(catalog['professions'])} heroes, {sum(len(h['skills']) for h in catalog['professions'].values())} skill records")
        assert guide_path.read_text(encoding="utf-8") == guide(catalog), "generated roster guide differs from the catalog"
        return
    normalize_additions(catalog)
    tune(catalog)
    new_heroes(catalog)
    configure_hover(catalog)
    configure_refunds(catalog)
    descriptions(catalog)
    apply_copywriting(catalog)
    for key, hero in catalog["professions"].items(): write(DATA / f"professions/{key}.json", hero)
    for key, status in catalog["buffs"].items(): write(DATA / f"statuses/{key}.json", status)
    write(DATA / "catalog/default.json", catalog, True)
    guide_path.write_text(guide(catalog), encoding="utf-8")
    print(f"authored {len(catalog['professions'])} heroes; raw catalog {len(json.dumps(catalog, ensure_ascii=False, separators=(',', ':')))} characters")


if __name__ == "__main__":
    main()
