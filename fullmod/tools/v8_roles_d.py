"""Apply v8 heroes 19--24 without I/O or changing shared status definitions.

The handoff Markdown is authoritative; Piglin's three JSON variant records agree
with it. Four authored values keep their linear step at rank five. Learned-rank
caps and level gates remain owned by the common progression author.
"""

from copy import deepcopy


HEROES = ("magma_cube", "mutant_zombie", "panda", "phantom", "piglin", "piglin_brute")
_PRESENTATION = {"slot", "trigger", "input", "maxRank", "requiredLevel", "levelStep",
                 "presentation", "visual", "clientFx", "sounds", "icon", "hidden"}


def _effect(kind, target="self", **fields):
    return dict(type=kind, target=target, **fields)


def _buff(key, amount=0, duration=0, target="self", **fields):
    return _effect("buff", target, key=key, amount=amount, duration=duration, **fields)


def _damage(amount, step=0, *, ad=0, ap=0, kind="physical", **fields):
    return _effect("damage", "enemy", key=kind, amount=amount, perRank=step,
                   adRatio=ad, apRatio=ap, **fields)


def _has(key, value=1, subject="target"):
    return dict(type="buff", subject=subject, key=key, value=value)


def _all(*conditions):
    return dict(type="all", children=list(conditions))


def _not(condition):
    return dict(type="not", children=[condition])


def _skill(skills, key, name, summary, description, effects, *, cooldown=0, cost=0, **rules):
    old = skills[key]
    row = {field: deepcopy(value) for field, value in old.items() if field in _PRESENTATION}
    row.update(name=name, summary=summary, description=description, cooldown=cooldown,
               cost=cost, interval=20, effects=deepcopy(effects))
    row.update(rules)
    skills[key] = row
    return row


def _area(shape, radius, color, **fields):
    return dict(shape=shape, anchor="fixed", radius=radius, outline=color,
                delay=0, duration=1, every=1, hit="once", **fields)


def _shield(amount, step, duration, kind="universal", **fields):
    return _effect("shield", amount=amount, perRank=step, duration=duration,
                   shieldType=kind, shieldMode="timed", stackPolicy="replace", **fields)


def _magma(hero):
    hero["description"] = "八层玄武岩包裹熔核，以弹簧跳跃跨越地形，落地溅火并用重压引爆控制。喷口需要支付生命。"
    hero["resource"] = dict(type="energy", max=90, regen=6, initial=90)
    s = hero["skills"]
    spring_movement_scale = s["spring"].get("movementRangeScale", 1)
    _skill(s, "hearth", "熔核溅射", "Q或W落地时溅出引燃，并获得物理护盾。",
           "Q或W落地时向周围2.8格溅射熔浆，施加2秒引燃，并获得75/92/109/126（+6%最大生命）点物理护盾，持续3秒。该效果每4秒最多触发一次。",
           [_buff("ignite", duration=40, target="enemy"),
            _shield(75, 17, 60, "physical", scaling=dict(ownerMaxHealth=.06))],
           cooldown=4, area=_area("sphere", 2.8, "#F28739"))
    _skill(s, "splash", "重压拍", "蓄力砸击周围敌人；带引燃的目标还会被眩晕。",
           "蓄力最多2秒，将伤害由100%提高至190%。砸击周围2.8格，造成64/82/100/118（+45%攻击力）点物理伤害并小幅击退。命中已经引燃的敌人时，额外眩晕0.65秒。",
           [_buff("stun", duration=13, target="enemy", condition=_has("ignite")),
            _damage(64, 18, ad=.45), _effect("knockback", "enemy", amount=.45, radial=True)],
           cooldown=6, cost=8, input="instant_area", area=_area("sphere", 2.8, "#F28739"),
           charge=dict(maxTicks=40, minMultiplier=1, maxMultiplier=1.9, scaleRadius=False),
           linkedPassive="hearth")
    spring_area = _area("sphere", 2.8, "#F28739")
    spring_area.update(delay=12, duration=13)
    _skill(s, "spring", "熔岩弹簧", "四秒内可跳跃两次，落地触发熔核溅射。",
           "4秒内可分两段施放，每段消耗12能量。八层玄武岩纵向拉长并高跃越障，落地触发熔核溅射；跳跃本身不提供护盾或控制免疫。",
           [], cooldown=8.5, cost=12, input="aimed", recast=dict(count=2, windowTicks=80),
           linkedPassive="hearth", area=spring_area,
           travel=dict(impact="landing", distance=5.5, ticks=12, arc=1.7),
           movementRangeScale=spring_movement_scale)
    _skill(s, "vent", "炽流喷口", "支付生命喷出直线熔流，减速并引燃敌人。",
           "消耗45生命和10能量，喷出7×1.8格直线熔流，造成52/68/84/100（+35%法术强度）点魔法伤害，并减速45%、施加引燃，持续2.5秒。",
           [_damage(52, 16, ap=.35, kind="magic"), _buff("slow", .45, 50, "enemy"),
            _buff("ignite", 12, 50, "enemy", apRatio=.08)],
           cooldown=8, cost=10, input="aimed", healthCost=45,
           area=_area("line", .9, "#F28739", length=7, width=1.8))
    caldera_area = _area("ring", 4, "#F28739", innerRadius=1.8, range=11)
    caldera_area.update(anchor="ground", delay=12, duration=60, every=16, hit="repeat")
    _skill(s, "caldera", "火山口大爆发", "唤起中空熔池，持续灼伤并使敌人易伤。",
           "在11格内选定落点，0.6秒预警后形成外半径4格、内半径1.8格的中空熔池。熔池持续2.4秒，每0.8秒造成48/62/76/90（+24%法术强度）点魔法伤害，施加引燃与20%易伤。",
           [_damage(48, 14, ap=.24, kind="magic"), _buff("ignite", 12, 30, "enemy", apRatio=.08),
            _buff("exposed", .2, 24, "enemy")], cooldown=19, cost=22, input="aimed", area=caldera_area)


def _mutant(hero, statuses):
    hero["description"] = "没有位移的双足巨坦。耗血施法积累狂化，抛石控制远敌，再以三段重砸压迫前排。"
    hero["resource"] = dict(type="none", max=0, regen=0, initial=0)
    s = hero["skills"]
    _skill(s, "frenzy", "巨躯狂化", "耗血施法积累狂化，提高韧性并回复已损生命。",
           "每次施放耗血技能获得1层狂化，最多2层，持续6秒。每层提高15%韧性，并每秒回复1.2%/1.5%/1.8%/2.1%已损生命。",
           [_buff("mutant_zombie_frenzy_v6", .012, 120, perRank=.003)])
    statuses["mutant_zombie_frenzy_v6"].update(
        duration=120, maxStacks=2, independentStacks=True, interval=20,
        mechanic="missing_health_regen", stats=dict(tenacity=.15))
    charged = dict(type="cast_strength_at_least", subject="self", value=1 + 21 / 40)
    _skill(s, "lunge", "巨臂重锤", "蓄力横砸并拆除掩体，长蓄力可将敌人击飞。",
           "蓄力最多2秒，将伤害由100%提高至200%。横砸周围2.4格并拆毁前方敌方临时掩体，造成64/86/108/130（+55%攻击力）点物理伤害和减速。蓄力超过1秒时，减速改为0.6秒击飞。",
           [_effect("break_wall"), _damage(64, 22, ad=.55),
            _buff("slow", .3, 20, "enemy", condition=_not(charged)),
            _buff("airborne", .55, 12, "enemy", condition=charged)],
           cooldown=6, input="instant_area", area=_area("sphere", 2.4, "#ACBF71"),
           charge=dict(maxTicks=40, minMultiplier=1, maxMultiplier=2, scaleRadius=False))
    rock_area = _area("sphere", 2.4, "#D7AD65", range=10)
    rock_area.update(anchor="ground", delay=11, duration=12)
    _skill(s, "rend", "抛石", "支付生命向远处抛掷巨石，砸伤并眩晕敌人。",
           "消耗50生命，向10格内半径2.4格区域抛掷巨石。0.55秒预警后，造成75/98/121/144（+50%攻击力+6%最大生命）点物理伤害，并眩晕0.7秒。",
           [_damage(75, 23, ad=.5, scaling=dict(ownerMaxHealth=.06)),
            _buff("stun", duration=14, target="enemy")],
           cooldown=10, healthCost=50, input="aimed", area=rock_area)
    statuses["mutant_zombie_regeneration_v6"].update(
        description="引导期间提高韧性；硬控制可打断，普通伤害和沉默不会打断本次引导。",
        mechanic="none", strength=0, duration=40, stats=dict(tenacity=.6))
    _skill(s, "ironhide", "吞腐再生", "支付生命进入高韧性引导，完成后大量回复生命。",
           "消耗40生命，引导2秒并获得高韧性。普通受击和沉默不会打断，硬控制可中断。完成时回复145/185/225/265（+12%已损生命）点生命。",
           [_effect("heal", amount=145, perRank=40, scaling=dict(ownerMissingHealth=.12))],
           cooldown=13, healthCost=40, input="instant_buff",
           channel=dict(durationTicks=40, intervalTicks=0, interruptible=True,
                        interruptOnDamage=False, interruptOnSilence=False, endBuff="mutant_zombie_regeneration_v6"),
           startBuff=dict(key="mutant_zombie_regeneration_v6", duration=40))
    _skill(s, "carrion", "三连撼地狂砸", "六秒内三段重砸，每段短暂免控并恐惧前方敌人。",
           "6秒内可分三段施放。每段立即获得0.5秒控制免疫，沿6×1.8格震裂地面，造成115/148/181/214（+70%攻击力）点物理伤害、35%减速与0.85秒恐惧。",
           [_damage(115, 33, ad=.7), _buff("slow", .35, 24, "enemy"),
            _buff("fear", duration=17, target="enemy")],
           cooldown=19, input="aimed", recast=dict(count=3, windowTicks=120),
           startBuff=dict(key="cc_immune", duration=10),
           area=_area("line", .9, "#D7AD65", length=6, width=1.8))


def _panda(hero, statuses):
    hero["description"] = "圆滚武僧战熊，近战挨打积累太极劲，以蓄力翻滚进场、仰卧反击和翠竹困阵限制对手。"
    hero["resource"] = dict(type="none", max=0, regen=0, initial=0)
    s = hero["skills"]
    _skill(s, "belly", "太极劲", "近处受击积累太极劲，满层后强化下一次普攻。",
           "受到5格内敌方攻击时获得1层太极劲，最多3层，持续5秒。满层后的下一次普攻消耗全部层数，额外造成55/75/95/115（+40%攻击力）点物理伤害并小幅击退。",
           [_buff("panda_tai_chi_v6", duration=100)], hostileTrigger=True,
           condition=dict(type="distance_at_most", subject="target", value=5))
    statuses["panda_tai_chi_v6"].update(duration=100, maxStacks=3, mechanic="none", stats={})
    charged = dict(type="cast_strength_at_least", subject="self", value=1 + .8 * 21 / 40)
    roll_area = _area("line", 2.3, "#D9DFCA", length=3.5)
    roll_area["duration"] = 10
    _skill(s, "roll", "滚滚冲", "蓄力化作熊球翻滚，长蓄力命中可击飞。",
           "蓄力最多2秒，将伤害由100%提高至180%。向前翻滚3.5格，造成50/66/82/98（+42%攻击力）点物理伤害与减速；蓄力超过1秒时，减速改为0.55秒击飞。",
           [_damage(50, 16, ad=.42), _buff("slow", .3, 20, "enemy", condition=_not(charged)),
            _buff("airborne", .5, 11, "enemy", condition=charged)],
           cooldown=6.5, input="aimed", area=roll_area,
           charge=dict(maxTicks=40, minMultiplier=1, maxMultiplier=1.8, scaleRadius=False),
           travel=dict(impact="line", ticks=8, arc=.12), movementRangeScale=1)
    statuses["panda_prone"].update(
        duration=40, mechanic="none", strength=0, stats=dict(armor=18, tenacity=.6),
        description="醉卧太极引导姿态：提高18点护甲并获得高韧性，硬控制仍可打断引导。")
    final_pulse = dict(type="cast_time_at_least", subject="self", value=40)
    nap_area = _area("sphere", 3.2, "#DED69B")
    nap_area.update(anchor="follow", delay=10, duration=41, every=10, hit="repeat")
    _skill(s, "nap", "醉卧太极", "仰卧引导刷新护盾并嘲讽近敌，结束时反击并虚弱。",
           "高韧性引导2秒并提高18点护甲，每0.5秒获得50/65/80/95点白盾、嘲讽2.6格内敌人。引导结束时震荡周围3.2格，造成65/85/105/125（+45%已损生命）点魔法伤害，并使敌人造成的伤害降低20%。",
           [_shield(50, 15, 10, shieldKey="panda_nap"),
            _buff("taunt", duration=12, target="enemy",
                  condition=dict(type="distance_at_most", subject="target", value=2.6)),
            _damage(65, 20, kind="magic", scaling=dict(ownerMissingHealth=.45), condition=final_pulse),
            _buff("weaken", .2, 30, "enemy", condition=final_pulse)],
           cooldown=10, input="instant_buff", area=nap_area,
           channel=dict(durationTicks=40, intervalTicks=10, interruptible=True,
                        interruptOnDamage=False, interruptOnSilence=False, endBuff="panda_prone"),
           startBuff=dict(key="panda_prone", duration=40))
    _skill(s, "sneeze", "大喷嚏", "单次扇形喷嚏击退敌人，并短暂缴械。",
           "向前方4格、85度扇形打出一次喷嚏，造成55/72/89/106（+35%法术强度）点魔法伤害，强力击退并缴械0.8秒。没有额外充能或后跃。",
           [_damage(55, 17, ap=.35, kind="magic"), _effect("knockback", "enemy", amount=.9),
            _buff("disarm", duration=16, target="enemy")],
           cooldown=9, input="aimed", area=_area("cone", 1, "#CACDBC", length=4, angle=85, originHeight=1.3))
    grove_area = _area("sphere", 3.6, "#80CE75")
    grove_area.update(delay=0, duration=60, every=20, hit="repeat", aura=dict(falloff="none", linger=0))
    _skill(s, "grove", "翠竹困阵", "以可拆竹墙围困敌人，阵中获得吸血。",
           "以自身为中心升起半径3.6格的可拆翠竹围墙，持续3秒。阵内敌人每1秒受到55/72/89/106（+35%攻击力）点物理伤害并减速40%。自己留在阵内时获得20%吸血。",
           [_damage(55, 17, ad=.35), _buff("slow", .4, 20, "enemy"),
            _buff("lifesteal", .2, 20, condition=dict(type="own_area", subject="self", value=1, key="grove")),
            _effect("terrain", key="bamboo_block", duration=60, ringRadius=3.6, oncePerCast=True)],
           cooldown=19, input="instant_area", area=grove_area)
    _skill(s, "tai_chi_strike", "反手重拳", "太极劲满层后的普攻重击。",
           "消耗3层太极劲，使本次普攻额外造成55/75/95/115（+40%攻击力）点物理伤害并小幅击退。",
           [_damage(55, 20, ad=.4), _effect("knockback", "enemy", amount=.45),
            _effect("remove_buff", key="panda_tai_chi_v6")],
           hostileTrigger=True, condition=_has("panda_tai_chi_v6", 3, "self"))


def _phantom(hero):
    hero["description"] = "无盾的夜空刺客。以星尘催眠目标，再用俯冲或航线空袭唤醒破梦；没有假身或召唤僚机。"
    hero["resource"] = dict(type="energy", max=90, regen=6, initial=90)
    s = hero["skills"]
    _skill(s, "nightfall", "猎夜瞳", "命中残血目标获得短时增伤并揭露目标。",
           "攻击或技能命中生命低于50%的目标时，自己的伤害提高18%，持续2秒，并使目标显形3秒。",
           [_buff("damage_boost", .18, 40), _buff("mark", duration=60, target="enemy")],
           hostileTrigger=True, condition=dict(type="health_below", subject="target", value=.5))
    _skill(s, "climb", "掠翼升", "单段快速掠过障碍，并获得短时加速。",
           "沿瞄准方向掠行3.8格，可越过墙体并落在合法空位，随后加速20%，持续1.2秒。该技能只有一次施放，不储存充能。",
           [_effect("blink", key="forward", amount=3.8)], cooldown=7.5, cost=10, input="aimed",
           blinkOverWall=True, movementRangeScale=1,
           startBuff=dict(key="haste", amount=.2, duration=24))
    bank_area = _area("sphere", 2.3, "#8799CC", range=10)
    bank_area.update(anchor="ground", delay=11, duration=12)
    _skill(s, "bank", "催眠翼尘", "洒下星尘使敌人入睡，直接伤害会惊醒目标。",
           "向10格内半径2.3格区域洒下星尘。0.55秒预警后，敌人陷入1.8秒睡眠；受到直接伤害会提前醒来。",
           [_buff("sleep", duration=36, target="enemy")], cooldown=10, cost=12, input="aimed",
           slot=2, area=bank_area)
    dive_area = _area("sphere", 2.2, "#657ED3", range=11)
    dive_area.update(anchor="ground", delay=8, duration=9)
    _skill(s, "dive", "俯冲裂斩", "俯冲砸击落点，唤醒睡眠目标时追加破梦重击。",
           "向11格内半径2.2格区域高速俯冲，造成70/92/114/136（+52%攻击力）点物理伤害。若目标正在睡眠，额外造成65/85/105/125（+35%攻击力）点物理伤害并将其唤醒。",
           [_damage(65, 20, ad=.35, condition=_has("sleep")), _damage(70, 22, ad=.52)],
           cooldown=8, cost=12, input="aimed", slot=3, area=dive_area,
           travel=dict(impact="landing", targetGround=True, ticks=8, arc=.8), movementRangeScale=1)
    flyby_area = _area("line", .75, "#657ED3", length=14, width=1.5, height=3, range=9)
    flyby_area.update(anchor="ground", duration=31, maxTargets=64)
    _skill(s, "flyby", "暗翼空袭", "沿拖拽航线掠袭，睡眠中的敌人额外承受破梦重击。",
           "拖拽最长14格、宽1.5格的航线，高速掠袭沿途敌人，造成105/135/165/195（+65%攻击力）点物理伤害并减速。命中睡眠目标时追加70/95/120/145（+38%攻击力）点物理伤害并将其唤醒。",
           [_damage(70, 25, ad=.38, condition=_has("sleep")), _damage(105, 30, ad=.65),
            _buff("slow", .25, 20, "enemy")],
           cooldown=18, cost=22, input="aimed", area=flyby_area,
           drag=dict(startRange=9, maxLength=14), travel=dict(impact="line", ticks=12, arc=.1), movementRangeScale=1)


def _piglin(hero, statuses):
    hero["description"] = "远程黑石弩手，以战斗金粒换取重矢、抗火盾或珍珠闪，再对黄金悬赏目标清空金粒完成总清算。"
    hero["resource"] = dict(type="energy", max=100, regen=2.5, initial=0)
    s = hero["skills"]
    _skill(s, "nugget", "黑石钱袋", "普攻与击杀积攒独立的战斗金粒。",
           "普通攻击命中获得6战斗金粒，击杀敌人额外获得20。金粒最多100，自然每秒恢复2.5，每20点为一档，共5档；与商店金币独立。",
           [_effect("resource", amount=6)], hostileTrigger=True)
    bolt_area = _area("sphere", .55, "#E5B65A", originHeight=1.25)
    bolt_area.update(anchor="projectile", speed=1.4, duration=11)
    _skill(s, "bolt", "穿甲弩", "射出一发穿甲弩箭，对悬赏目标追加伤害。",
           "射出一发黑石弩箭，造成64/84/104/124（+50%攻击力）点物理伤害并削减12点护甲。命中黄金悬赏目标时，追加30/40/50/60点物理伤害。",
           [_damage(64, 20, ad=.5), _damage(30, 10, condition=_has("piglin_wanted_060")),
            _buff("armor_break", 12, 40, "enemy")], cooldown=5.5, input="aimed", area=bolt_area)
    statuses["piglin_trade_060"].update(duration=60,
        description="3秒内下次Q、W或E三选一：禁金矢、抗火盾或珍珠闪。选中任一项即消耗易物窗口。")
    statuses["piglin_wanted_060"].update(duration=100,
        description="黄金悬赏持续5秒，穿甲弩对其追加伤害，总清算只能锁定悬赏目标。")
    _skill(s, "barter", "以物易物", "支付金粒，开启三选一的易物窗口。",
           "消耗20战斗金粒，开启3秒易物窗口。下次施放Q、W或E时，分别换成禁金矢、抗火盾或珍珠闪，只能选择其中一项。",
           [_buff("piglin_trade_060", duration=60)], cooldown=9, cost=20, input="instant_buff")
    _skill(s, "warrant", "黄金通缉", "锁定远处目标，挂上悬赏并短暂魅惑。",
           "锁定14格内目标，施加5秒黄金悬赏，并魅惑0.5秒。",
           [_buff("piglin_wanted_060", duration=100, target="enemy"),
            _buff("charm", duration=10, target="enemy")], cooldown=9, input="aimed", targetRange=14,
           condition=dict(type="distance_at_most", subject="target", value=14))
    # Snapshot resource conditions survive the first pulse clearing the wallet.
    # 20Hz represents 0.12s intervals by the nearest legal tick at 0/2/5/7/10.
    # Drain before damage, so a kill reward earned by this cast is not erased.
    # At exactly20 the automatic minimum cost already leaves zero; in that case
    # a resource effect reports no delta, so time-gate it as well as deduplicating.
    pulses = [_effect("resource", amount=-100, oncePerCast=True,
                      condition=_not(dict(type="cast_time_at_least", subject="self", value=1)))]
    for index, tick in enumerate((0, 2, 5, 7, 10)):
        when = _all(dict(type="cast_resource_at_least", subject="self", value=20 * (index + 1)),
                    dict(type="cast_time_at_least", subject="self", value=tick),
                    _not(dict(type="cast_time_at_least", subject="self", value=tick + 1)))
        pulses += [_damage(35, 10, ad=.22, condition=when),
                   _buff("disarm", duration=12, target="enemy", condition=when)]
    payout_area = _area("sphere", .15, "#E5B65A", range=14, lockedTargetOnly=True)
    payout_area.update(anchor="lock", duration=11, every=1, hit="repeat")
    _skill(s, "payout", "堡垒总清算", "清空金粒，对悬赏目标按金粒档数连续清算。",
           "锁定14格内的黄金悬赏目标，消耗全部战斗金粒，至少需要20点。每满20点发射一段清算，最多5段；每段造成35/45/55/65（+22%攻击力）点物理伤害，并缴械0.6秒。",
           pulses, cooldown=19, cost=20, input="aimed", targetRange=14, requireInitialTarget=True,
           condition=_all(_has("piglin_wanted_060"), dict(type="distance_at_most", subject="target", value=14)),
           area=payout_area)
    bargain_area = _area("sphere", .8, "#F6A43D", originHeight=1.25)
    bargain_area.update(anchor="projectile", speed=1.1, duration=11)
    _skill(s, "bargain_bolt", "易物 · 禁金矢", "消耗易物窗口，射出缴械减速的宽幅金矢。",
           "消耗易物窗口，射出宽幅金矢，造成98/126/154/182（+58%攻击力）点物理伤害，并缴械0.9秒、减速40%。",
           [_effect("remove_buff", key="piglin_trade_060"), _damage(98, 28, ad=.58),
            _buff("disarm", duration=18, target="enemy"), _buff("slow", .4, 24, "enemy")],
           cooldown=1, input="aimed", activationBuff="piglin_trade_060", area=bargain_area)
    _skill(s, "bargain_ward", "易物 · 抗火盾", "消耗易物窗口，获得抗火和短时白盾。",
           "消耗易物窗口，获得3秒抗火及95/120/145/170（+28%攻击力）点白盾，护盾持续3秒。",
           [_effect("remove_buff", key="piglin_trade_060"), _shield(95, 25, 60, adRatio=.28),
            _effect("function", key="mobarena:skills/piglin/fire_ward")],
           cooldown=1, input="instant_buff", activationBuff="piglin_trade_060")
    _skill(s, "bargain_pearl", "易物 · 珍珠闪", "消耗易物窗口，向前安全闪现。",
           "消耗易物窗口，沿瞄准方向安全闪现最多5.5格。",
           [_effect("remove_buff", key="piglin_trade_060"), _effect("blink", key="forward", amount=5.5)],
           cooldown=1, input="aimed", activationBuff="piglin_trade_060", blinkOverWall=True, movementRangeScale=1)
    _skill(s, "credit_return", "黑石钱袋 · 击杀收入", "击杀获得战斗金粒。",
           "击杀敌人时额外获得20战斗金粒，不返还技能冷却。",
           [_effect("resource", amount=20)], hostileTrigger=True)


def _brute(hero, statuses):
    hero["description"] = "以巨斧粉碎护盾的狂战士。怒气饱满会提高攻速却牺牲双抗，没有位移和护盾，需要谨慎选择开战时机。"
    hero["resource"] = dict(type="rage", max=100, regen=-3, initial=0)
    s = hero["skills"]
    # The new passive earns its full22 on its own2.5s trigger. The old14-point
    # every-hit helper and kill-to-refund helper would add unapproved mechanics.
    s.pop("anger_hit", None)
    s.pop("axe_return", None)
    _skill(s, "breach", "裂盾刃", "普攻周期性粉碎护盾并积攒怒气，受击也会涨怒。",
           "普通攻击每2.5秒可粉碎目标50/60/70/80点护盾，并获得22怒气。受到敌方攻击获得12怒气。怒气达到85时自动进入赤金狂呼：攻速提高0.6，护甲降低18、魔抗降低12。",
           [_effect("break_shield", "enemy", amount=50, perRank=10), _effect("resource", amount=22)],
           cooldown=2.5, hostileTrigger=True)
    _skill(s, "axe", "破盾巨斧", "单次重斧先破盾再伤害，高怒时还能停用敌人被动。",
           "对前方扇形猛劈一次，先粉碎90/115/140/165点护盾，再造成72/94/116/138（+55%攻击力）点物理伤害并削减18点护甲。目标在本次攻击前持有护盾时，伤害提高30%。施放前怒气达到85时，额外施加2秒破坏，使目标被动失效。",
           [_effect("break_shield", "enemy", amount=90, perRank=25), _damage(72, 22, ad=.55),
            _buff("armor_break", 18, 60, "enemy"),
            _buff("break_passive", duration=40, target="enemy",
                  condition=dict(type="cast_resource_at_least", subject="self", value=85))],
           cooldown=5.5, cost=10, input="aimed", shieldedDamageMultiplier=1.3,
           area=_area("cone", 1, "#DE9D51", length=3.8, angle=75, originHeight=1.2))
    stamp_area = _area("cross", .8, "#DE9D51", length=4, width=1.6, range=8)
    stamp_area.update(anchor="ground")
    _skill(s, "stamp", "重踏", "单次十字重踏，减速敌人并封锁位移。",
           "在8格内引发一次十字重踏，每条单臂长4格、宽1.6格，造成60/78/96/114（+35%攻击力）点物理伤害，并施加40%残废，持续1.4秒；残废期间无法起跳或施放位移。",
           [_damage(60, 18, ad=.35), _buff("grounded", .4, 28, "enemy")],
           cooldown=8, cost=10, input="aimed", area=stamp_area)
    _skill(s, "stride", "蛮横强突", "净化可解除控制并短时加速；不提供位移或护盾。",
           "净化自身可解除的控制，并提高30%移动速度，持续2秒。该技能没有冲刺、闪现或护盾。",
           [_effect("cleanse", key="control"), _buff("haste", .3, 40)],
           cooldown=10, cost=10, input="instant_buff")
    statuses["piglin_brute_fury"].update(duration=80, maxStacks=1,
        stats=dict(attack_speed=.6, armor=-18, magic_resist=-12),
        description="赤金狂呼：攻速提高0.6，护甲降低18点、魔抗降低12点。")
    _skill(s, "fervor", "赤金狂战嚎", "震伤近敌，进入狂呼、免控、魔免与吸血的四重狂战。",
           "震伤周围3.2格敌人，造成85/110/135/160（+48%攻击力）点物理伤害。立即获得4秒赤金狂呼、控制免疫、魔法免疫和25%吸血。赤金狂呼同时提高0.6攻速、降低18护甲和12魔抗。",
           [_buff("piglin_brute_fury", duration=80), _buff("cc_immune", duration=80),
            _buff("magic_immune", duration=80), _buff("lifesteal", .25, 80), _damage(85, 25, ad=.48)],
           cooldown=18, cost=20, input="instant_buff", area=_area("sphere", 3.2, "#DE9D51"))
    _skill(s, "anger_hurt", "裂盾刃 · 受击怒气", "受到敌方攻击时积攒怒气。",
           "受到敌方攻击时获得12怒气。", [_effect("resource", amount=12)], hostileTrigger=True)
    _skill(s, "full_anger", "裂盾刃 · 赤金狂呼", "高怒气时自动维持赤金狂呼。",
           "怒气达到85时维持赤金狂呼，提高0.6攻速并降低18护甲、12魔抗。",
           [_buff("piglin_brute_fury", duration=2)], interval=1,
           condition=dict(type="resource_at_least", subject="self", value=85))


def update(catalog):
    """Mutate only the six owned hero records and their existing private states."""
    heroes, statuses = catalog["professions"], catalog["buffs"]
    _magma(heroes["magma_cube"])
    _mutant(heroes["mutant_zombie"], statuses)
    _panda(heroes["panda"], statuses)
    _phantom(heroes["phantom"])
    _piglin(heroes["piglin"], statuses)
    _brute(heroes["piglin_brute"], statuses)
