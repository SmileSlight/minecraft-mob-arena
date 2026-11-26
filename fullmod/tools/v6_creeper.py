"""Apply the v6 Creeper skill rules to a Fabric catalog."""

from roster_v5 import effect, shield


def set_copy(skill, name, summary, description):
    skill.update(name=name, summary=summary, description=description)


def update(catalog):
    hero = catalog["professions"]["creeper"]
    hero["description"] = "以怒火点燃引信的爆破法坦。苦力怕在近身交战中积攒怒气，借火药突进选择站位，再用高压引信封锁十字爆区。"
    hero["resource"].update(max=100, regen=-3, initial=0, decayAfterCombatTicks=80)
    hero["stats"]["attack_range"] = 2.5
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("fuse", "spark", "leap", "defuse", "overload"))

    passive.update(hostileTrigger=True, effects=[effect("buff", key="haste", amount=.12, duration=20)])
    skills["anger_hit"].update(hostileTrigger=True, effects=[effect("resource", amount=18)])
    skills["anger_hurt"].update(hostileTrigger=True, effects=[effect("resource", amount=12)])
    skills["detonation_refund"].update(hostileTrigger=True, effects=[effect("cooldown", key="overload", percent=.35)])
    set_copy(passive, "引信", "普攻命中敌人积攒怒气并提速，受到敌方伤害也会攒怒。击杀缩短十字过载核心的冷却。",
             "普攻命中敌人增加18点怒气，移速提高12%，持续1秒。受到敌方伤害增加12点怒气。"
             "连续4秒未造成或受到敌对伤害后，怒气每秒衰减3点。击杀敌人使「十字过载核心」的剩余冷却缩短35%。")
    set_copy(skills["anger_hit"], "普攻引燃", "普攻命中敌人时积攒怒气。", "普攻命中敌人增加18点怒气。")
    set_copy(skills["anger_hurt"], "受击蓄压", "受到敌方伤害时积攒怒气。", "受到敌方伤害增加12点怒气。")
    set_copy(skills["detonation_refund"], "爆芯回流", "击杀缩短大招冷却。", "击杀敌人使「十字过载核心」的剩余冷却缩短35%。")

    q.update(cost=0, cooldown=8, charge=dict(maxTicks=40, minMultiplier=1, maxMultiplier=1.8, scaleRadius=True),
             effects=[effect("damage", "enemy", key="magic", amount=66, perRank=20, apRatio=.38),
                      effect("buff", "enemy", key="slow", amount=.4, duration=20),
                      effect("visual", "enemy", key="fuse_spark")])
    q["area"].update(radius=2.1, delay=8, duration=9, hit="once")
    set_copy(q, "火药爆", "引爆周身火药，造成魔法伤害并减速。蓄力扩大爆炸范围和威力。",
             "在半径2.1格内引爆火药，预警0.4秒后造成66/86/106/126（+38%法术强度）点魔法伤害。"
             "敌人减速40%，持续1秒。最多蓄力2秒，伤害和半径从基础值提高至1.8倍。")

    w.update(cost=0, cooldown=6, recast=dict(count=2, windowTicks=80),
             effects=[effect("dash", amount=.75), effect("buff", key="haste", amount=.15, duration=20),
                      effect("visual", key="powder_blast")])
    set_copy(w, "气喷跳", "借火药喷气突进并提速，短时间内可再次使用。",
             "向前突进最多3.6格，地形会缩短突进距离。移速提高15%，持续1秒。4秒内最多施放两次。")

    fuse = "charged_fuse_060"
    high_rage = dict(type="cast_resource_at_least", value=85)
    e.update(cost=15, cooldown=9,
             effects=[effect("cleanse", key="soft"),
                      shield("universal", amount=100, perRank=20, apRatio=.25, duration=60),
                      shield("projectile", amount=0, duration=40, stacks=1),
                      effect("buff", key=fuse, duration=100, condition=high_rage),
                      effect("function", key="mobarena:skills/charged_fuse", condition=high_rage),
                      effect("visual", key="fuse_spark")])
    set_copy(e, "高压壳", "净化软控制，获得白盾与弹道格挡。高怒施放时点燃高压引信。",
             "净化自身软控制，获得100/120/140/160（+25%法术强度）点白盾，持续3秒。"
             "同时获得一次弹道格挡，持续2秒。支付15点消耗前若有至少85点怒气，获得5秒的「高压引信」。")

    charged = dict(type="consumed_buff", key=fuse)
    outer = dict(type="all", children=[charged, dict(type="distance_at_least", subject="target", value=3)])
    r.update(cost=45, cooldown=18, consumeBuff=fuse,
             effects=[effect("damage", "enemy", key="magic", amount=178, perRank=42, apRatio=.85),
                      effect("knockback", "enemy", amount=.9, condition=dict(type="not", children=[outer])),
                      effect("damage", "enemy", key="magic", amount=52, perRank=12, apRatio=.15, condition=outer),
                      effect("pull", "enemy", amount=1.1, condition=outer),
                      effect("buff", "enemy", key="armor_break", amount=18, duration=60, condition=charged),
                      effect("visual", "enemy", key="powder_blast")])
    r["area"].update(shape="cross", anchor="follow", radius=.9, length=5, delay=20, duration=21, hit="once")
    set_copy(r, "十字过载核心", "预警后引爆十字区域。高压引信使爆炸破甲，并将外端敌人拉向中心。",
             "展开随身十字爆区，每臂长5格、宽1.8格。预警1秒后，造成178/220/262/304（+85%法术强度）点魔法伤害并击退敌人。"
             "施放时消耗已有的「高压引信」，使所有命中的敌人损失18点护甲，持续3秒。距自身至少3格的外端敌人改为被拉向中心，"
             "额外受到52/64/76/88（+15%法术强度）点魔法伤害。")
