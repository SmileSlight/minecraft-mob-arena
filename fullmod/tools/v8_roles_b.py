"""v8 heroes 07--12, authored only from the complete Chinese handoff MD.

The source's four values define amount/perRank; the existing five-rank learning
metadata is retained, so rank five continues the same step.  This module has no
I/O and returns an independent catalog.  Cast windup/recovery is applied by the
shared v8 author, not represented by artificial channels here.
"""

from copy import deepcopy


def _condition(kind, key=None, value=None, subject="target", **options):
    row = {"type": kind, "subject": subject, **options}
    if key is not None:
        row["key"] = key
    if value is not None:
        row["value"] = value
    return row


def _not(condition):
    return {"type": "not", "children": [condition]}


def _all(*conditions):
    return {"type": "all", "children": list(conditions)}


def _effect(kind, target="enemy", key=None, **options):
    row = {"type": kind, "target": target, **options}
    if key is not None:
        row["key"] = key
    return row


def _damage(kind, amount, step=0, ad=0, ap=0, **options):
    return _effect("damage", key=kind, amount=amount, perRank=step,
                   adRatio=ad, apRatio=ap, **options)


def _buff(key, amount=0, duration=0, target="enemy", **options):
    row = _effect("buff", target, key, **options)
    if amount:
        row["amount"] = amount
    if duration:
        row["duration"] = duration
    return row


def _shield(amount, step, ap, duration, **options):
    return _effect("shield", "self", amount=amount, perRank=step,
                   apRatio=ap, duration=duration, shieldType="universal",
                   shieldMode="timed", stackPolicy="replace", **options)


def _area(shape="sphere", radius=1, anchor="fixed", **options):
    return {"shape": shape, "anchor": anchor, "radius": radius, **options}


def _skill(old, name, summary, description, effects, cooldown=0, cost=0,
           trigger="cast", input="aimed", **options):
    # Deliberately allowlist metadata: old charges, refunds, summons, functions,
    # activation buffs and mobility must never survive a v8 replacement by accident.
    row = {key: deepcopy(old[key]) for key in
           ("slot", "maxRank", "requiredLevel", "levelStep", "presentation") if key in old}
    row.update(name=name, summary=summary, description=description,
               trigger=trigger, cooldown=cooldown, cost=cost, interval=20,
               effects=effects)
    if trigger == "cast":
        row["input"] = input
    row.update(options)
    return row


def _full_poison():
    full = _condition("buff", "poison", 4)
    return [_buff("break_passive", duration=40, condition=deepcopy(full)),
            _buff("grievous", .5, 60, condition=deepcopy(full))]


def _summon_chickens(count, duration, health, damage, interval, at_caster=False):
    return _effect("summon", "self", "minecraft:chicken", count=count,
                   duration=duration, oncePerCast=True,
                   summon={"behavior": "attack", "health": health,
                           "damage": damage, "range": 12,
                           "intervalTicks": interval, "atCaster": at_caster,
                           "targetPriorityBuff": "chicken_quarry_v6"})


def update(catalog):
    """Return v8 roles B without changing the input or unrelated catalog rows."""
    result = deepcopy(catalog)
    heroes, statuses = result["professions"], result["buffs"]

    # 07: the release gate locks a marked direction; it must not filter every
    # subsequent victim in the through-wall line down to marked targets only.
    old = heroes["warden"]["skills"]
    quiet = _not(_condition("surface_tag", "mobarena:quiet_footing"))
    warden = {
        "vibration": _skill(old["vibration"], "听声辨位",
            "监听移动敌人叠声纹；潜行与静音表面可避开。",
            "每秒监听6格内未潜行且未立于羊毛、地毯等静音表面的移动敌人，叠1层声纹；最高3层，持续6秒。",
            [_buff("sculk_echo", duration=120)], trigger="area", interval=20,
            area=_area(radius=6, outline=""),
            condition=_all(_condition("moving", value=1), deepcopy(quiet))),
        "tap": _skill(old["tap"], "裂地叩", "周围震击，叠声纹并短暂沉默。",
            "震荡周围3.2格，造成75/96/117/138（+48% AD）物理伤害，叠1层声纹并沉默0.75秒。冷却5秒，消耗8能量。",
            [_damage("physical", 75, 21, ad=.48), _buff("sculk_echo", duration=120),
             _buff("silence", duration=15)], cooldown=5, cost=8,
            input="instant_area", area=_area(radius=3.2, outline="#68D0C3")),
        "listen": _skill(old["listen"], "幽匿听井", "持续听井伤敌叠声纹并致盲。",
            "在10格内开启半径3格、持续2秒的听井，每1秒一轮。对未踩静音表面的敌人造成26/36/46/56（+15% AP）魔法伤害，叠1层声纹并致盲0.6秒。冷却9.5秒，消耗11能量。",
            [_damage("magic", 26, 10, ap=.15, condition=deepcopy(quiet)),
             _buff("sculk_echo", duration=120, condition=deepcopy(quiet)),
             _buff("blind", duration=12, condition=deepcopy(quiet))],
            cooldown=9.5, cost=11,
            area=_area(radius=3, anchor="ground", range=10, duration=40,
                       every=20, hit="repeat", outline="#68D0C3")),
        "pursue": _skill(old["pursue"], "循声索", "拉回两层声纹目标；满层追加恐惧。",
            "锁定至少2层声纹的目标并拉向自身，减速35%持续1.2秒；若目标已有3层声纹，额外恐惧0.6秒。冷却9秒，消耗10能量。",
            [_buff("fear", duration=12, condition=_condition("buff", "sculk_echo", 3)),
             _effect("pull", amount=.55), _buff("slow", .35, 24)],
            cooldown=9, cost=10, condition=_condition("buff", "sculk_echo", 2)),
        "sonic": _skill(old["sonic"], "贯岩音爆", "满层锁向蓄音，贯岩音爆造成真伤与恐惧。",
            "锁定满3层声纹目标的方向，高韧性蓄音1.5秒，仅硬控制可以打断。沿12×2.5格贯穿岩壁，消耗命中目标声纹，造成185/235/285/335（+55% AP）真实伤害并恐惧1.6秒。冷却18秒，消耗20能量。",
            [_damage("true", 185, 50, ap=.55),
             _effect("remove_buff", key="sculk_echo"), _buff("fear", duration=32)],
            cooldown=18, cost=20, targetRange=12, requireInitialTarget=True,
            initialTargetCondition=_condition("buff", "sculk_echo", 3),
            channel={"durationTicks": 30, "intervalTicks": 0, "interruptible": True,
                     "interruptOnDamage": False, "interruptOnSilence": False},
            area=_area("line", 1.25, length=12, originHeight=1.2,
                       delay=30, duration=31, every=1, hit="once",
                       occlusion="ignore", outline="#68D0C3")),
    }
    heroes["warden"]["skills"] = warden

    # 08: no kill helper, charge stock, second dash, cooldown refund or renewal
    # status survives. Healing uses immediate amounts each actual zone pulse.
    old = heroes["bee"]["skills"]
    heroes["bee"]["skills"] = {
        "nectar": _skill(old["nectar"], "采蜜", "技能命中或治疗友军回蓝，并加速最近友军。",
            "技能命中敌方或治疗友军时回复8/9/10/11法力，并为最近一名友军提供15%加速，持续1.5秒；触发冷却3秒。",
            [_effect("resource", "self", amount=8, perRank=1),
             _buff("haste", .15, 30, target="self", allyRadius=4,
                   allyCount=1, allyOrder="nearest")], trigger="support_hit", cooldown=3),
        "dust": _skill(old["dust"], "金粉撒", "单次扬粉，伤敌减速并直接治疗友军。",
            "向8格内半径2.5格区域单次扬粉，对敌造成42/56/70/84（+32% AP）魔法伤害并减速30%持续1.2秒，为友军回复48/62/76/90（+28% AP）生命。冷却6.5秒，消耗9法力。",
            [_damage("magic", 42, 14, ap=.32), _buff("slow", .30, 24),
             _effect("heal", "ally", amount=48, perRank=14, apRatio=.28)],
            cooldown=6.5, cost=9,
            area=_area(radius=2.5, anchor="ground", range=8, duration=1,
                       hit="once", outline="#F2CA50")),
        "wingbeat": _skill(old["wingbeat"], "振翅护航", "单段前突并缓降，落地保护附近一名友军。",
            "单段向前突进3.2格并缓降；落地为近旁3格内一名友军提供50/66/82/98（+18% AP）白盾，持续2秒。冷却8.5秒，消耗10法力。",
            [_effect("function", "self", "mobarena:skills/roster/bee/buzz", firstPulse=True, oncePerCast=True),
             _shield(50, 16, .18, 40, allyRadius=3, allyCount=1, useCenter=True)],
            cooldown=8.5, cost=10, movementRangeScale=1.0,
            travel={"distance": 3.2, "ticks": 6, "arc": .25, "impact": "landing"},
            area=_area(radius=3, delay=6, duration=7, hit="once", outline="#EEC96B")),
        "flower": _skill(old["flower"], "繁花之圃", "花圃每半秒直接治疗友军，并减速敌人。",
            "在10格内绽放半径3.8格、持续4秒的花圃，每0.5秒为阵内友军回复16/22/28/34（+10% AP）生命，并令敌人减速25%。冷却12秒，消耗15法力。",
            [_effect("heal", "ally", amount=16, perRank=6, apRatio=.10),
             _buff("slow", .25, 12)], cooldown=12, cost=15,
            area=_area(radius=3.8, anchor="ground", range=10, duration=80,
                       every=10, hit="repeat", outline="#B8D98A")),
        "sting": _skill(old["sting"], "舍命护巢针", "耗血尾针击退上毒，同时展开友军蜂巢白盾。",
            "消耗50生命，以正前方3.8格、70°扇形尾针造成85/110/135/160（+45% AP）魔法伤害，强力击退并叠2层毒伤；同时为自身周围5格友军提供125/160/195/230（+38% AP）白盾，持续3秒。冷却18秒，消耗20法力。",
            [_damage("magic", 85, 25, ap=.45), _effect("knockback", amount=1.1),
             _buff("poison", stacks=2), _shield(125, 35, .38, 60, allyRadius=5)],
            cooldown=18, cost=20, healthCost=50,
            area=_area("cone", 1, length=3.8, angle=70, originHeight=1.05,
                       duration=1, hit="once", outline="#F2CA50")),
    }

    # 09: no mobility function and no shield effect remains anywhere in this kit.
    old = heroes["blaze"]["skills"]
    hot = _all(_condition("resource_at_least", value=50, subject="self"),
               _not(_condition("resource_at_least", value=90, subject="self")))
    heroes["blaze"]["resourceSpellBoost"] = {"minimum": 50, "maximum": 90, "multiplier": 1.2}
    heroes["blaze"]["skills"] = {
        "cage": _skill(old["cage"], "过热回炉", "50—89热增伤；达到90热立即自灼并排热。",
            "热量处于50—89时，全技能伤害提高20%；达到90热立即受到60点真实自伤并强制排热60点。",
            [_effect("damage", "self", "true", amount=60),
             _effect("resource", "self", amount=-60)], trigger="pulse", interval=1,
            condition=_condition("resource_at_least", value=90, subject="self")),
        "salvo": _skill(old["salvo"], "三连火浪", "三次储能，每次释放三轮直线火浪。",
            "最多储存3次充能，每6秒回复1次。每次沿正前方9×1.5格喷射3轮火浪，每轮造成28/36/44/52（+18% AP）魔法伤害并引燃，施放升温18点。",
            [_effect("resource", "self", amount=18, firstPulse=True, oncePerCast=True),
             _damage("magic", 28, 8, ap=.18), _buff("ignite")], cooldown=6,
            charges={"max": 3, "rechargeSeconds": 6},
            area=_area("line", .75, length=9, originHeight=1.35,
                       delay=1, duration=16, every=7, hit="repeat", outline="#F9BA48")),
        "updraft": _skill(old["updraft"], "高压排热", "原地排热，以蒸汽推开贴脸敌人并短暂加速。",
            "原地释放冷却蒸汽，主动排热25点，小幅击退半径3格内敌人，并获得15%加速持续1.5秒。冷却7.5秒。",
            [_effect("resource", "self", amount=-25),
             _buff("haste", .15, 30, target="self"),
             _effect("knockback", amount=.35, radial=True)],
            cooldown=7.5, input="instant_area",
            area=_area(radius=3, duration=1, hit="once", outline="#F9BA48")),
        "stoke": _skill(old["stoke"], "护体炉棒", "收拢炉棒解除外露，获得双抗与减伤。",
            "移除炉心外露，12根金棒紧旋，获得20点护甲、16点魔抗和20%伤害减免，持续3秒；升温12点。冷却11秒。",
            [_effect("remove_buff", "self", "blaze_open"),
             _buff("blaze_rods", duration=60, target="self"),
             _effect("resource", "self", amount=12)],
            cooldown=11, input="instant_buff"),
        "furnace": _skill(old["furnace"], "开炉大喷射", "敞核引导扇形喷射，对引燃敌人削魔抗。",
            "附加炉心外露，护甲降低13点。朝前方9格、75°扇形引导3秒，预警0.75秒后每0.75秒一轮，每轮造成120/150/180/210（+60% AP）魔法伤害，对引燃目标削减16点魔抗；施放升温30点。冷却18秒。",
            [_effect("resource", "self", amount=30, firstPulse=True, oncePerCast=True),
             _buff("mr_break", 16, 60, condition=_condition("buff", "ignite", 1)),
             _damage("magic", 120, 30, ap=.60)], cooldown=18,
            channel={"durationTicks": 60, "intervalTicks": 15,
                     "interruptible": True, "interruptOnDamage": True},
            startBuff={"key": "blaze_open", "duration": 70, "remove": "blaze_rods"},
            area=_area("cone", 1, length=9, angle=75, originHeight=1.35,
                       delay=15, duration=61, every=15, hit="repeat", outline="#F9BA48")),
        "heat_indicator_v6": _skill(old.get("heat_indicator_v6", old["cage"]),
            "高温炽燃", "显示实际50—89热甜点区。", "处于50—89热时显示高温炽燃状态，离开该区间后失效。",
            [_buff("blaze_hot_v6", duration=7, target="self")],
            trigger="pulse", interval=5, condition=hot),
    }
    statuses["blaze_rods"].update(name="护体炉棒", duration=60,
        stats={"armor": 20, "magic_resist": 16}, mechanic="damage_reduction", strength=.20,
        description="炉棒紧旋，提高20点护甲、16点魔抗，并减免20%受到的伤害，持续3秒。")
    statuses["blaze_open"]["description"] = "炉心外露，护甲降低13点；护体炉棒可提前移除。"
    statuses["blaze_hot_v6"]["description"] = "实际热量50—89时技能伤害提高20%；离开该区间后失效。"

    # 10: check existing poison layers before Q adds its new layer. R only
    # refreshes this owner's poison; a clean victim must never gain free stacks.
    old = heroes["cave_spider"]["skills"]
    full = _condition("buff", "poison", 4)
    heroes["cave_spider"]["skills"] = {
        "poison": _skill(old["poison"], "蚀骨毒", "普攻叠毒；满四层触发破坏与重伤。",
            "普攻每1秒可叠1层毒伤，持续4秒、上限4层；目标叠满4层时立即受到2秒破坏（停用被动）和50%重伤，重伤持续3秒。",
            [_buff("poison", duration=80)] + _full_poison(), trigger="attack", cooldown=1),
        "pinch": _skill(old["pinch"], "萃毒咬", "耗血撕咬，按已有毒层逐层引爆，再叠一层。",
            "消耗25生命，撕咬半径2.4格，造成48/62/76/90（+35% AD）物理伤害；目标每有1层毒伤，各追加16/21/26/31（+6% AP）魔法伤害，最多4次，随后再叠1层毒伤。冷却5秒，消耗8能量。",
            [_damage("physical", 48, 14, ad=.35)] +
            [_damage("magic", 16, 5, ap=.06, condition=_condition("buff", "poison", n))
             for n in range(1, 5)] + [_buff("poison", duration=80)] + _full_poison(),
            cooldown=5, cost=8, healthCost=25, input="instant_area",
            area=_area(radius=2.4, duration=1, hit="once", outline="#70BA63")),
        "burrow": _skill(old["burrow"], "暗隙穿", "单段穿隙，短暂无敌并加速。",
            "单段向前穿行3.0格，瞬间获得0.25秒绝对无敌，免疫伤害和控制，并获得25%加速持续1.2秒。冷却8.5秒，消耗10能量。",
            [_buff("invulnerable", duration=5, target="self"),
             _effect("dash", "self", amount=3.0 / 4.8),
             _buff("haste", .25, 24, target="self")],
            cooldown=8.5, cost=10, movementRangeScale=1.0),
        "sac": _skill(old["sac"], "毒囊", "延迟毒囊爆裂，直挂两层毒伤与重减速。",
            "向9格内半径2格区域投出毒囊，0.5秒后造成55/72/89/106（+36% AP）魔法伤害，直接叠2层毒伤并减速45%持续1.3秒。冷却9秒，消耗12能量。",
            [_damage("magic", 55, 17, ap=.36), _buff("poison", duration=80, stacks=2),
             _buff("slow", .45, 26)] + _full_poison(), cooldown=9, cost=12,
            area=_area(radius=2, anchor="ground", range=9, delay=10, duration=11,
                       hit="once", outline="#70BA63")),
        "mine": _skill(old["mine"], "剧毒爆脉", "毒阵反复刷新毒伤，满层目标每轮追加毒爆与致盲。",
            "在10格内催动半径3.4格、持续2.5秒的毒阵，每0.8秒造成42/56/70/84（+22% AP）魔法伤害，并刷新已有毒伤；对满4层毒目标每轮额外造成45/60/75/90（+20% AP）魔法伤害并致盲0.6秒。冷却18秒，消耗20能量。",
            [_damage("magic", 42, 14, ap=.22),
             _damage("magic", 45, 15, ap=.20, condition=deepcopy(full)),
             _buff("blind", duration=12, condition=deepcopy(full)),
             _buff("poison", duration=80, refreshOnly=True)], cooldown=18, cost=20,
            area=_area(radius=3.4, anchor="ground", range=10, duration=50,
                       every=16, hit="repeat", outline="#70BA63")),
    }

    # 11: capture pre-payment rage through the lease condition, then pay E's
    # normal cost and its additional explicit 30-point vent exactly once.
    old = heroes["charged_creeper"]["skills"]
    primed_outer = _all(_condition("buff", "charged_fuse_060", 1, subject="self"),
                        _condition("distance_at_least", value=3))
    heroes["charged_creeper"]["skills"] = {
        "fuse": _skill(old["fuse"], "雷电怒壳", "普攻与受击积怒；高怒周期落雷并感电。",
            "普攻回复18怒气，受击回复14怒气；怒气至少50时，每2秒向4格内1名敌人落雷，造成28/38/48/58（+16% AP）魔法伤害并附加12%感电易伤，持续3秒。",
            [_effect("resource", "self", amount=18)], trigger="attack"),
        "spark": _skill(old["spark"], "感电爆", "蓄力电爆；命中感电目标向另外两敌弹射。",
            "在周围2.2格蓄力最多2秒，将伤害从1倍提升至2倍，造成68/88/108/128（+36% AP）魔法伤害并减速35%；命中带感电目标时，向附近最多另外2名敌人弹射42/56/70/84（+20% AP）魔法伤害。冷却8秒。",
            [_damage("magic", 68, 20, ap=.36), _buff("slow", .35, 20),
             _effect("chain_damage", key="magic", amount=42, perRank=14, apRatio=.20,
                     requireHit=True, chainSecondaryOnly=True,
                     condition=_condition("buff", "charged_static_v6", 1))],
            cooldown=8, input="instant_area",
            charge={"maxTicks": 40, "minMultiplier": 1, "maxMultiplier": 2, "scaleRadius": False},
            area=_area(radius=2.2, duration=1, hit="once", outline="#76E3F5")),
        "leap": _skill(old["leap"], "雷弧穿刺", "单段直线穿刺，沿途伤敌并直接感电。",
            "化雷向前单段穿刺4.5格，宽1.4格，对沿途敌人造成50/66/82/98（+30% AP）魔法伤害并附加感电。冷却7.5秒，消耗10怒气。",
            [_damage("magic", 50, 16, ap=.30), _buff("charged_static_v6", .12, 60)],
            cooldown=7.5, cost=10, movementRangeScale=1.0,
            travel={"distance": 4.5, "ticks": 8, "arc": .12, "impact": "line"},
            area=_area("line", .7, length=4.5, width=1.4, delay=1,
                       duration=9, every=1, hit="once", outline="#76E3F5")),
        "defuse": _skill(old["defuse"], "泄压黑盾", "泄怒净化软控，获得黑盾；高怒点燃高压引信。",
            "主动泄放30怒气，净化自身软控制并获得160点免控黑盾，持续3秒；若施放支付前怒气至少85，则进入5秒高压引信。冷却10秒，另消耗15怒气。",
            [_buff("charged_fuse_060", duration=100, target="self",
                   condition=_condition("cast_resource_at_least", value=85, subject="self")),
             _effect("cleanse", "self", "soft"),
             _effect("shield", "self", amount=160, duration=60, shieldType="black",
                     shieldMode="timed", stackPolicy="replace"),
             _effect("resource", "self", amount=-30)],
            cooldown=10, cost=15, input="instant_buff"),
        "overload": _skill(old["overload"], "天雷十字审判", "十字预警后降下真伤；高压引信拉回外端并追加真伤。",
            "随身展开单臂5×1.8格十字雷阵，预警2秒后造成175/220/265/310（+80% AP+8%最大生命）真实伤害并击退；若带高压引信，将至少3格外端的敌人拉回中心，并追加55/70/85/100（+15% AP+8%最大生命）真实伤害。冷却20秒，消耗45怒气。",
            [_damage("true", 175, 45, ap=.80, scaling={"ownerMaxHealth": .08}),
             _effect("knockback", amount=.9, condition=_not(deepcopy(primed_outer))),
             _damage("true", 55, 15, ap=.15, scaling={"ownerMaxHealth": .08},
                     condition=deepcopy(primed_outer)),
             _effect("pull", amount=1.1, condition=deepcopy(primed_outer))],
            cooldown=20, cost=45, input="instant_area",
            area=_area("cross", .9, anchor="follow", length=5, delay=40,
                       duration=41, hit="once", outline="#76E3F5")),
        "anger_hit": _skill(old["anger_hit"], "静电弧", "高怒时每两秒向附近一敌落雷并感电。",
            "怒气至少50时，每2秒对4格内1名敌人造成28/38/48/58（+16% AP）魔法伤害并附加12%感电，持续3秒。",
            [_damage("magic", 28, 10, ap=.16), _buff("charged_static_v6", .12, 60)],
            trigger="area", interval=40, area=_area(radius=4, maxTargets=1),
            condition=_condition("resource_at_least", value=50, subject="self")),
        "anger_hurt": _skill(old["anger_hurt"], "受击积怒", "受到攻击回复14怒气。",
            "受到攻击时回复14怒气。", [_effect("resource", "self", amount=14)], trigger="hurt"),
    }
    statuses["charged_fuse_060"]["description"] = "强化天雷十字审判：将至少3格外端敌人拉回中心，并追加真实伤害，持续5秒。"

    # 12: the only summons are the explicitly authored W and R chickens.
    # E applies one identical timed status to the actor and all valid owned units.
    old = heroes["chicken_jockey"]["skills"]
    rush_key = "chicken_jockey_v8_feather_rush"
    statuses[rush_key] = {"name": "羽潮疾行", "description": "移动速度提高30%，并无视单位碰撞，持续2秒。",
        "kind": "buff", "mechanic": "unit_phase", "strength": 0, "duration": 40,
        "maxStacks": 1, "stats": {"move_speed": .30}, "percentStats": True,
        "color": "#F8E3A2", "icon": "FEATHER", "priority": 35, "tenacity": False,
        "interval": 20, "visual": ""}
    heroes["chicken_jockey"]["skills"] = {
        "frenzy": _skill(old["frenzy"], "疾羽风行", "自己的存活战鸡按数量叠加移速与攻速。",
            "14格内每存活1只己方召唤小鸡，自身获得6%移动速度和10%攻击速度；最多计5只，合计最高30%移速和50%攻速。",
            [_buff("chicken_flock_v6", duration=8, target="self",
                   summonStacks={"type": "minecraft:chicken", "radius": 14, "max": 5})],
            trigger="pulse", interval=5),
        "lunge": _skill(old["lunge"], "三连啄", "三段前扑啄击，减速并标记战鸡集火目标。",
            "3.5秒内可施放3段扑咬，每段前突2格，对半径2.2格敌人造成48/64/80/96（+45% AD）物理伤害，减速25%并标记目标，令附近战鸡优先集火。冷却6.5秒。",
            [_damage("physical", 48, 16, ad=.45), _buff("slow", .25, 20),
             _buff("chicken_quarry_v6", duration=60)], cooldown=6.5, input="instant_area",
            recast={"count": 3, "windowTicks": 70}, movementRangeScale=1.0,
            travel={"distance": 2, "ticks": 5, "arc": .15, "impact": "landing"},
            area=_area(radius=2.2, delay=5, duration=6, hit="once", outline="#EABE6F")),
        "rend": _skill(old["rend"], "唤鸡围堵", "耗血召来三只高速战鸡。",
            "消耗35生命，在自身周围召唤3只高速小鸡，存续7秒；每只生命65，每0.8秒造成19点物理伤害。冷却9秒。",
            [_summon_chickens(3, 140, 65, 19, 16, at_caster=True)],
            cooldown=9, healthCost=35, input="instant_buff"),
        "ironhide": _skill(old["ironhide"], "羽潮疾行", "自身与全场己方战鸡加速并无视单位碰撞。",
            "吹响短哨，为自身及场上全部己方战鸡提供30%爆发加速和无视单位碰撞，持续2秒。冷却10秒。",
            [_buff(rush_key, duration=40, target="self"),
             _effect("summon_buff", "self", rush_key, duration=40, stacks=1)],
            cooldown=10, input="instant_buff"),
        "carrion": _skill(old["carrion"], "战鸡大狂潮", "目标区落鸡震击，召来四只强化战鸡。",
            "向8格内半径3格目标区召出4只强化战鸡，落地造成75/100/125/150（+48% AD）物理伤害并减速30%；战鸡存续9秒，每只生命90，每0.75秒造成24点物理伤害。冷却17秒。",
            [_damage("physical", 75, 25, ad=.48), _buff("slow", .30, 24),
             _summon_chickens(4, 180, 90, 24, 15)], cooldown=17,
            area=_area(radius=3, anchor="ground", range=8, duration=1,
                       hit="once", outline="#EABE6F")),
    }
    statuses["chicken_flock_v6"].update(name="疾羽",
        description="14格内每只己方存活召唤战鸡提供6%移速和10%攻速，最多5层。",
        maxStacks=5, stats={"move_speed": .06, "attack_speed": .10}, percentStats=True)
    return result
