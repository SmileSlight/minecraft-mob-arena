"""Author both forms of the v6 dragon while preserving its saved skill IDs."""

from roster_v5 import effect


def describe(skill, name, summary, description):
    skill.update(name=name, summary=summary, description=description)


def update(catalog):
    hero = catalog["professions"]["ender_dragon"]
    hero["description"] = (
        "盘踞晶巢的双形态法坦。盘旋时用龙息划分战场，收翼栖落后则靠龙颚与翼震主宰近身。"
        "每次切相都为下一次命中蓄积裂晶之力。"
    )
    skills = hero["skills"]
    passive, breath, jaws, sweep, wings, change, fissure = (
        skills[key] for key in ("crystal", "breath", "landed_jaws", "sweep", "seam", "glide", "cloud")
    )

    reserve = "dragon_crystal_ready_v6"
    statuses = catalog["buffs"]
    statuses["dragon_grounded"]["description"] = (
        "末影龙收翼栖落，提高16点护甲和12点魔抗，移动速度略降。再次施放「栖落切换」可回到盘旋。"
    )
    statuses["dragon_crack"].update(
        duration=60, visual="ender_mark",
        description="末影龙可用「裂晶咬」削减带有裂晶的敌人的魔抗，也可用「震巢翼风」使其虚弱。",
    )
    statuses[reserve] = dict(
        name="裂晶蓄势", kind="buff", mechanic="none", description="切相后的下一次普攻或主动技能命中会附加魔伤与裂晶。",
        strength=0, maxStacks=1, duration=80, stats={}, visual="", color="#D78AF0",
        icon="AMETHYST_SHARD", priority=56, tenacity=False, interval=20,
    )
    describe(passive, "晶巢龙鳞", "低生命值受击时获得魔法紫盾。切相会强化下一次命中。",
             "生命低于40%时受到伤害，获得90点（+8%自身最大生命值）魔法紫盾，持续4秒。每24秒可触发一次。\n"
             "切相后的4秒内，下一次普攻或主动技能命中额外造成24/34/44/54点（+15%法术强度）魔法伤害，并附加「裂晶」3秒。")
    skills["crystal_followup"] = dict(
        name="裂晶追击", summary="切相后，下一次命中附带裂晶。",
        description="额外造成24/34/44/54点（+15%法术强度）魔法伤害，并附加「裂晶」3秒。",
        trigger="offensive_hit", slot=0, maxRank=4, requiredLevel=1, levelStep=5, cooldown=0, cost=0,
        condition=dict(type="buff", key=reserve),
        effects=[
            effect("remove_buff", key=reserve),
            effect("damage", "enemy", key="magic", amount=24, perRank=10, apRatio=.15),
            effect("buff", "enemy", key="dragon_crack", duration=60),
        ],
    )

    breath["effects"][0].update(amount=36, perRank=10)
    breath["effects"][2]["duration"] = 60
    describe(breath, "盘旋 · 龙息", "引导龙息灼烧目标区域，造成魔伤、减速和裂晶。受伤或硬控会打断引导。",
             "选定13格内半径2.8格的区域并引导2秒。预警0.5秒后每0.5秒灼烧一轮。\n"
             "每轮造成36/46/56/66点（+18%法术强度）魔法伤害，使敌人减速20%持续0.6秒，并施加「裂晶」3秒。")

    jaws["effects"][0].update(amount=102, perRank=22)
    jaws["effects"][1].update(amount=16, requireHit=True)
    describe(jaws, "栖落 · 裂晶咬", "狠咬前方敌人，对带裂晶的目标削减魔抗。",
             "撕咬前方长3.6格、夹角85°的扇形，造成102/124/146/168点（+62%攻击力）物理伤害。\n"
             "对已经带有「裂晶」的目标削减16点魔抗，持续3秒。")

    dash = next(node for node in sweep["effects"] if node["type"] == "dash")
    immunity = next(node for node in sweep["effects"] if node.get("key") == "cc_immune")
    followup = [node for node in sweep["effects"] if node is not dash and node is not immunity]
    dash.update(amount=4 / 4.8, perRank=0)
    immunity["duration"] = 9
    sweep["effects"] = [immunity, dash, *followup]
    describe(sweep, "盘旋 · 掠空", "振翼突进并短暂免控，加快下次切相。",
             "向前突进最多4格，免疫控制0.45秒，并缩短「栖落切换」剩余冷却2秒。")

    wings["effects"][0].update(amount=72, perRank=20)
    wings["effects"][1]["requireHit"] = True
    wings["effects"][2]["requireHit"] = True
    describe(wings, "栖落 · 震巢翼风", "震翼伤害并击退周围敌人，使带裂晶的目标虚弱。",
             "横扫周围半径4格，造成72/92/112/132点（+35%法术强度）魔法伤害并击退敌人。\n"
             "已经带有「裂晶」的敌人造成的伤害降低20%，持续2秒。")

    change["cooldown"] = 8
    change.pop("condition", None)
    change["effects"] = [*change["effects"][:2], effect("buff", key=reserve, duration=80)]
    describe(change, "栖落切换", "切换盘旋与栖落，获得白盾并蓄起下一次裂晶追击。",
             "切换形态，获得90点白盾，持续2秒，并为「晶巢龙鳞」蓄势4秒。\n"
             "栖落时提高16点护甲和12点魔抗，稍降移速，Q与W切为近战招式。再次施放回到盘旋形态。")

    if fissure["effects"][0].get("key") == "cc_immune":
        fissure["effects"].pop(0)
    fissure["startBuff"] = dict(key="cc_immune", duration=9)
    fissure["area"].update(duration=50, delay=10, every=10)
    fissure["effects"][0].update(amount=80, perRank=25, apRatio=.45)
    describe(fissure, "终界大裂隙", "划开一道裂隙持续灼烧敌人并施加易伤，施放时短暂免控。",
             "施放时获得0.45秒免控。拖拽起点可选在10格内，最长13格，裂隙宽1.4格。直接按键施放默认直线。\n"
             "预警0.5秒后，裂隙存续2秒，每0.5秒灼烧一轮。每轮造成80/105/130/155点（+45%法术强度）魔法伤害，并使敌人受到的伤害提高15%，持续2秒。")
