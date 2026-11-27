"""v8 roles31--34 from the authoritative Markdown, with no generation or I/O.

The coordinator calls update(catalog) on its in-memory authored catalog. Stable
main skill IDs/slots and existing rank-unlock thresholds remain unchanged.
Four-term linear damage series continue through rank5 via amount/perRank.
"""

from copy import deepcopy


HERO_IDS = ("stray", "wither_skeleton", "zombified_piglin", "pillager")
OMEN = "pillager_omen"
SMOKE = "pillager_smoke_blind"
ARMOR = "pillager_hard_plate"
AIMING = "pillager_curtain_salvo"
FINALE = "pillager_finale_stride"
GRUDGE = "zombified_piglin_grudge"


def _effect(kind, target="self", **fields):
    return dict(type=kind, target=target, **fields)


def _buff(key, amount=0, duration=0, target="self", **fields):
    return _effect("buff", target, key=key, amount=amount, duration=duration, **fields)


def _damage(kind, amount, per_rank=0, *, ad=0, ap=0, **fields):
    return _effect("damage", "enemy", key=kind, amount=amount, perRank=per_rank,
                   adRatio=ad, apRatio=ap, **fields)


def _condition(kind, value=1, *, subject="self", key=None, **fields):
    row = dict(type=kind, subject=subject, value=value, **fields)
    if key is not None:
        row["key"] = key
    return row


def _skill(previous, name, summary, description, *, cooldown, cost, effects, **fields):
    # Discard obsolete charge/recast/travel/automatic helper machinery. The
    # presentation/timing owner can continue to use these same stable records.
    keep = ("slot", "maxRank", "requiredLevel", "levelStep", "interval", "icon", "presentation",
            "windupTicks", "recoveryTicks", "castTiming", "actionTiming", "learnedRankSlot")
    row = {key: deepcopy(previous[key]) for key in keep if key in previous}
    row.update(name=name, summary=summary, description=description,
               trigger="cast", input="aimed", cooldown=cooldown, cost=cost,
               interval=previous.get("interval", 20), effects=effects)
    row.update(fields)
    return row


def _status(name, description, duration, color, *, kind="buff", mechanic="none", stats=None, **fields):
    return dict(name=name, description=description, kind=kind, mechanic=mechanic,
                duration=duration, maxStacks=1, stats={} if stats is None else stats,
                color=color, priority=35, tenacity=False, interval=20, **fields)


def _stray(hero):
    old = hero["skills"]
    hero.update(description="十三格射程的无位移寒霜弓手。以寒箭、冰镜与极地霜风阻挡强突，没有撤步或白盾。",
                passiveId="rime", earlyOffensiveHit=True)
    hero["stats"].update(health=660, armor=24, magic_resist=28, attack_range=13)
    hero["resource"].update(type="energy", max=90, regen=6, initial=90)
    q_area = deepcopy(old["fletch"]["area"])
    q_area["projectile"] = dict(blockByActors=True, blockByWalls=True, hitPlayers=True,
                                 hitMobs=False, penetration=2, falloff=1, passThroughExcluded=True)
    sprinting = _condition("sprinting", subject="target")
    hero["skills"] = {
        "rime": _skill(old["rime"], "寒霜息", "每第三次普攻减速。命中已减速目标回能并短暂加速。",
            "每第三次普攻命中施加25%减速，持续1.5秒。攻击或技能命中已减速敌人时回复9点能量，"
            "在冰雪表面额外回复5点，并提高15%移速1秒；该回能与加速每2秒最多触发一次。",
            cooldown=2, cost=0, trigger="offensive_hit", hostileTrigger=True,
            condition=_condition("buff", subject="target", key="slow"),
            effects=[_effect("resource", amount=9),
                     _effect("resource", amount=5, condition=_condition("surface_tag", key="mobarena:roster/frost")),
                     _buff("haste", .15, 20)]),
        "fletch": _skill(old["fletch"], "追猎寒箭", "单发寒箭穿过怪物，只伤英雄；射中疾跑者追加魔伤与残废。",
            "射出单发寒箭，穿过怪物而只伤英雄，首名后还能穿透两名英雄，伤害不递减。"
            "造成64/82/100/118/136（+48%攻击力）点物理伤害、30%减速与20%攻速降低，持续1.5秒。"
            "命中疾跑敌人追加38/48/58/68/78点魔法伤害，并施加1.3秒残废。没有额外充能。",
            cooldown=6.5, cost=9, area=q_area,
            effects=[_damage("physical", 64, 18, ad=.48),
                     _damage("magic", 38, 10, condition=deepcopy(sprinting)),
                     _buff("grounded", .25, 26, "enemy", condition=deepcopy(sprinting)),
                     _buff("slow", .30, 30, "enemy"), _buff("attack_slow", .20, 30, "enemy")]),
        "iceblind": _skill(old["iceblind"], "冰镜", "升起可拆冰墙，并获得一次法术格挡。",
            "前方升起持续4秒、阻挡通行与弹道的可拆浮冰墙；自身获得一次法术格挡，持续3秒。没有白盾。",
            cooldown=12, cost=13, input="instant_buff",
            effects=[_effect("terrain", key="packed_ice", duration=80),
                     _effect("shield", amount=0, duration=60, shieldType="spell", shieldMode="timed", stackPolicy="replace", stacks=1)]),
        "snowshoe": _skill(old["snowshoe"], "极地霜风", "正前方极地寒风推开并减速近敌，自身加速，完全无位移。",
            "向前方4.5格、85度扇区吹出寒风，造成45/60/75/90/105（+30%法术强度）点魔法伤害，"
            "小幅推开敌人并减速40%1.5秒；自身提高20%移速1.5秒。没有撤步、闪现、净化或充能。",
            cooldown=10, cost=10,
            area=dict(shape="cone", anchor="fixed", originHeight=1, length=4.5, angle=85, radius=1,
                      delay=0, duration=1, every=1, hit="once", outline="#A9E6F2"),
            effects=[_damage("magic", 45, 15, ap=.30), _effect("knockback", "enemy", amount=.25),
                     _buff("slow", .40, 30, "enemy"), _buff("haste", .20, 30)]),
        "thaw": _skill(old["thaw"], "凛冬冻墓", "远处环状冻墓爆裂，强减速并施加重伤。",
            "在12格内召出外半径3.8格、内半径1.8格的环状冻墓，预警0.65秒后爆裂，"
            "造成105/135/165/195/225（+52%法术强度）点魔法伤害，并施加55%减速与50%重伤，持续2.5秒。",
            cooldown=19, cost=22,
            area=dict(shape="ring", anchor="ground", range=12, radius=3.8, innerRadius=1.8,
                      delay=13, duration=14, every=1, hit="once", outline="#A9E6F2"),
            effects=[_damage("magic", 105, 30, ap=.52), _buff("slow", .55, 50, "enemy"),
                     _buff("grievous", .50, 50, "enemy")]),
        "frost_third_hit": _skill(old["frost_third_hit"], "寒霜三环", "第三次普攻附加减速。",
            "每第三次普攻命中施加25%减速，持续1.5秒；这是寒霜息的三环计数，不提供额外伤害或冷却返还。",
            cooldown=0, cost=0, trigger="attack", hostileTrigger=True, attackEvery=3,
            effects=[_buff("slow", .25, 30, "enemy")]),
    }


def _wither_skeleton(hero):
    old = hero["skills"]
    hero.update(description="用凋零与重伤封锁续航的炭剑战士。收剑格挡下一次物理爆发后立即反斩，丧钟只作斩杀，不提供白盾或冷却返还。",
                passiveId="soot")
    hero["stats"].update(health=980, armor=34, magic_resist=32, attack_range=3.3)
    hero["resource"].update(type="energy", max=90, regen=6, initial=90)
    hero["skills"] = {
        "soot": _skill(old["soot"], "蚀骨凋刃", "普攻附加凋零与重伤，封锁续航。",
            "普攻命中每1.5秒最多为目标附加一次3秒凋零与40%重伤；不产生白盾或刷新技能冷却。",
            cooldown=1.5, cost=0, trigger="attack", hostileTrigger=True,
            effects=[_buff("wither", 10, 60, "enemy", adRatio=.08), _buff("grievous", .40, 60, "enemy")]),
        "edge": _skill(old["edge"], "月轮斩", "耗血横扫环状剑气，按已损生命增伤并破甲。",
            "消耗35点生命，横扫内半径1.5格、外半径3.5格的环状炭脊剑气，造成72/92/112/132/152"
            "（+55%攻击力、+12%自身已损生命）点物理伤害，并削减16点护甲3秒。",
            cooldown=5, cost=8, input="instant_area", healthCost=35,
            area=deepcopy(old["edge"]["area"]),
            effects=[_damage("physical", 72, 20, ad=.55, scaling=dict(ownerMissingHealth=.12)),
                     _buff("armor_break", 16, 60, "enemy")]),
        "sidestep": _skill(old["sidestep"], "收剑格挡", "短撤步后精准格挡下一次物理爆发，成功立即反斩。",
            "后撤2格，进入0.75秒收剑架势，完整阻断下一次独立物理伤害，不是容量盾或白盾。"
            "成功格挡立即反斩前方3.8格锥形剑气，造成70/92/114/136/158（+48%攻击力）点物理伤害，"
            "使敌人减速35%、自身加速25%，持续1.2秒。",
            cooldown=8, cost=9, movementRangeScale=1,
            effects=[_effect("recoil", amount=2 / 4.8),
                     _effect("shield", amount=0, duration=15, shieldType="physical_block", shieldMode="timed",
                             stackPolicy="replace", stacks=1, shieldKey="charcoal_parry")]),
        "scabbard": _skill(old["scabbard"], "烬刃突刺", "单段前突横扫，并短暂提高伤害。",
            "向前突进3.2格并横扫，造成50/66/82/98/114（+35%攻击力）点物理伤害，"
            "随后提高自身伤害15%持续2秒；不返还其他技能冷却。",
            cooldown=8.5, cost=10, movementRangeScale=1,
            area=deepcopy(old["scabbard"]["area"]), travel=dict(impact="landing", distance=3.2, ticks=7, arc=.2),
            effects=[_damage("physical", 50, 16, ad=.35), _buff("damage_boost", .15, 40)]),
        "sentence": _skill(old["sentence"], "丧钟大裁决", "重剑锁定裁决，低血量直接斩杀，否则追加真实伤害。",
            "锁定9格内敌人，0.6秒后降下重剑，造成110/138/166/194/222（+60%攻击力）点物理伤害与50%重伤。"
            "结算时目标生命严格低于16%则无视护盾直接斩杀，否则追加70点真实伤害；击杀不返冷却。",
            cooldown=20, cost=22, area=deepcopy(old["sentence"]["area"]),
            effects=[_damage("physical", 110, 28, ad=.60), _buff("grievous", .50, 60, "enemy"),
                     _effect("execute", "enemy", key="true", amount=70, threshold=.16, ignoreShield=True, exclusiveThreshold=True)]),
        "parry_counter": _skill(old["parry_counter"], "收剑反斩", "成功格挡后立即反斩，不需再次按技能。",
            "只在收剑架势实际阻断一次物理伤害后触发。前方3.8格锥形剑气造成70/92/114/136/158"
            "（+48%攻击力）点物理伤害，减速35%并自身加速25%，持续1.2秒，随W阶数成长。",
            cooldown=0, cost=0, trigger="shield_absorbed", triggerSource="charcoal_parry", learnedRankSlot=2,
            area=dict(shape="cone", anchor="fixed", length=3.8, radius=1, angle=80, originHeight=.9,
                      duration=1, every=1, hit="once", outline="#A7866D"),
            effects=[_damage("physical", 70, 22, ad=.48), _buff("slow", .35, 24, "enemy"), _buff("haste", .25, 24)]),
    }


def _zombified_piglin(hero, statuses):
    old = hero["skills"]
    owned_mark = _condition("owned_buff", subject="target", key=GRUDGE)
    guard = "zombified_piglin_red_eye_guard_v8"
    lifesteal = "zombified_piglin_revenge_lifesteal_v8"
    hero.update(description="受击立血仇的金剑战士。只有追逐自己的寻仇目标才加速，只有亲手击杀该仇敌才返一半剩余冷却；没有白盾或召唤守卫。",
                passiveId="feud")
    hero["stats"].update(health=1040, armor=36, magic_resist=32, attack_range=3)
    hero["resource"].update(type="energy", max=90, regen=6, initial=90)
    hero["skills"] = {
        "feud": _skill(old["feud"], "血仇", "受击标记攻击者，追仇提速，击杀本人仇敌返冷却。",
            "受击时对攻击者留下5秒本人来源的金剑寻仇，每4秒最多触发一次。追击该仇敌时移速提高25%、"
            "攻速提高30%；只有击杀仍带本人金剑寻仇的仇敌，才返还所有技能50%剩余冷却。",
            cooldown=4, cost=0, trigger="hurt", hostileTrigger=True,
            effects=[_buff(GRUDGE, duration=100, target="enemy")]),
        "sword": _skill(old["sword"], "讨债金斩", "单次前方金剑重斩，命中本人仇敌追加物伤并破甲。",
            "单次横扫前方3.6格、80度扇区，造成65/86/107/128/149（+52%攻击力）点物理伤害。"
            "命中本人金剑寻仇目标额外造成55/72/89/106/123点物理伤害，并削减16点护甲；没有再次连斩。",
            cooldown=5, cost=7, area=deepcopy(old["sword"]["area"]),
            effects=[_damage("physical", 55, 17, condition=deepcopy(owned_mark)),
                     _buff("armor_break", 16, 50, "enemy", condition=deepcopy(owned_mark)),
                     _damage("physical", 65, 21, ad=.52)]),
        "rally": _skill(old["rally"], "红眼怒吼", "嘲讽周围敌人并强制标仇，自身短暂减伤。",
            "震吼半径4.5格，嘲讽敌人0.8秒并给所有命中敌人刻下4秒本人金剑寻仇；"
            "自身获得25%伤害减免2秒，不产生白盾或额外移速。",
            cooldown=10, cost=12, input="instant_area", area=deepcopy(old["rally"]["area"]),
            effects=[_buff("taunt", duration=16, target="enemy"), _buff(GRUDGE, duration=80, target="enemy"),
                     _buff(guard, .25, 40)]),
        "drag": _skill(old["drag"], "索命金链", "只锁定本人仇敌，将其拉回身前并施加残废。",
            "锁定10格内仍带本人金剑寻仇的仇敌，金链沿真实安全路径将其强拉回身前，"
            "并施加35%残废1.2秒；不能拉无寻仇目标，不返还Q冷却。",
            cooldown=8.5, cost=9, condition=deepcopy(owned_mark), targetRange=10,
            effects=[_effect("pull", "enemy", amount=1, duration=12, pullToCaster=True, toCasterFront=1.2),
                     _buff("grounded", .35, 24, "enemy")]),
        "warrant": _skill(old["warrant"], "怒群踏营", "自身周围复仇血阵连续三斩，持续标仇并获得吸血与攻速。",
            "开启半径4格、持续3秒的复仇血阵，每1秒斩击周围敌人一次，造成40/54/68/82/96"
            "（+24%攻击力）点物理伤害；对本人仇敌追加32/42/52/62/72点魔法伤害。"
            "每次斩击刷新5秒本人金剑寻仇，期间获得30%吸血与30%攻速；不召唤守卫或附加额外减速。",
            cooldown=19, cost=20, input="instant_area",
            area=dict(shape="sphere", anchor="follow", radius=4, delay=0, duration=60, every=20, hit="repeat", outline="#DB9179"),
            effects=[_damage("magic", 32, 10, condition=deepcopy(owned_mark)),
                     _damage("physical", 40, 14, ad=.24), _buff(GRUDGE, duration=100, target="enemy"),
                     _buff(lifesteal, .30, 60, oncePerCast=True), _buff("attack_haste", .30, 60, oncePerCast=True)]),
        "feud_return": _skill(old["feud_return"], "雪恨", "只有击杀本人仍有效的寻仇目标才返冷却。",
            "亲手击杀仍有本人金剑寻仇的仇敌时，返还全部技能50%剩余冷却；无标记、过期或他人来源的标记均不触发。",
            cooldown=0, cost=0, trigger="kill", hostileTrigger=True, condition=deepcopy(owned_mark),
            effects=[_effect("cooldown", key="all", percent=.50, seconds=0)]),
        "feud_pursuit": _skill(old["feud_return"], "追仇", "只有实际向本人寻仇目标追击才提供移速与攻速。",
            "实际朝12格内本人寻仇敌人追击、方向夹角不超过60度时，提高25%移速与30%攻速；停止追击即失去该短租约。",
            cooldown=0, cost=0, trigger="pulse", interval=2,
            condition=_condition("chasing_mark", 12, key=GRUDGE, angle=60),
            effects=[_buff("haste", .25, 3), _buff("attack_haste", .30, 3)]),
    }
    statuses.pop("zombified_piglin_march", None)
    statuses[GRUDGE] = _status("金剑寻仇", "只有施加者追仇、追加伤害与亲手击杀返冷却使用此标记。", 100,
                               "#D8C080", kind="mark", mechanic="mark", independentStacks=True, privateMark=True)
    statuses[guard] = _status("红眼减伤", "怒吼后短暂减少25%所受伤害，不提供护盾容量。", 40,
                              "#C76B56", mechanic="damage_reduction")
    statuses[lifesteal] = _status("复仇吸血", "怒群踏营期间获得30%生命偷取。", 60,
                                  "#D7A65C", mechanic="lifesteal")


def _pillager(hero, statuses):
    old = hero["skills"]
    hero.update(description="四膛灾厄弹仓弩手。前三发散射，第四发终章礼炮；烟幕掩护滑步装填，架炮后手动发射四轮礼炮。",
                passiveId="magazine")
    hero["stats"].update(health=720, armor=28, magic_resist=28, attack_range=8.5)
    hero["resource"].update(type="none", max=0, regen=0, initial=0)
    config = hero["pillager"]
    config["magazine"].update(capacity=4, shotPeriodTicks=15, reloadTicks=40, idleRefillTicks=140,
                              scatterRange=8.5, finaleRange=11, slideBoost=.15, slideBoostPerRank=0)
    config["attackSpeedConversion"].update(adPerBonus=.4, finaleHastePerBonus=.2)
    config["scatter"].update(pellets=3, angleDegrees=24, firstHitRatio=1, additionalHitRatio=.45)
    config["finale"].update(attackRatio=1.5, missingHealthRatio=.14, blastRadius=2.2, splashRatio=.6,
                           haste=.25, hasteTicks=36, omen=OMEN, omenDamage=35, omenDamagePerRank=13,
                           omenHasteExtraTicks=16, hasteStatus=FINALE)
    config["slide"].update(armorStatus=ARMOR, armorTicks=80, heroHitCooldownRefund=1,
                          distance=3.4, durationTicks=6, arc=.08)
    hero["skills"] = {
        "magazine": _skill(old["magazine"], "四膛弹仓", "四发固定弹仓：前三发三重散射，第四发必暴击并狂欢加速。",
            "固定4发弹仓与0.75秒射速。前三发射程8.5格、24度三重散射：同一目标首支100%攻击力，后两支各45%，全中190%。"
            "第四发射程11格，必暴击造成150%攻击力与14%目标已损生命物理伤害，终点半径2.2格溅射60%，"
            "并提高25%移速1.8秒；命中本人不祥之兆追加35/48/61/74/87点物理伤害，加速延长0.8秒。"
            "空仓换弹2秒，脱战7秒自动补满。每10%额外攻速转为4%攻击力与2个百分点狂欢移速。",
            cooldown=0, cost=0, trigger="trait", effects=[]),
        "powder_bolt": _skill(old["powder_bolt"], "爆裂礼花矢", "穿透留火药轨，二段引爆；撞墙提前爆炸并拆敌方临时墙。",
            "10格长、1.3格宽的穿透矢造成48/64/80/96/112（+45%攻击力）点物理伤害。"
            "0.6秒后火药轨与终点半径2格爆炸，造成78/104/130/156/182（+65%攻击力）点物理伤害。"
            "撞实心墙或敌方临时墙时改为0.15秒提前引爆，并拆毁撞到的敌方临时墙；换弹期间可用。",
            cooldown=7, cost=0, effects=[_damage("physical", 48, 16, ad=.45)],
            area=deepcopy(old["powder_bolt"]["area"]),
            powderTrail=dict(length=10, delayTicks=12, wallDelayTicks=3, blastRadius=2,
                             damage=_damage("physical", 78, 26, ad=.65))),
        "smokescreen": _skill(old["smokescreen"], "黑火药烟幕筒", "浓灰烟幕致盲、减速并留下不祥之兆。",
            "在10格内炸出半径3格、持续3秒的烟幕，造成40/54/68/82/96（+35%法术强度）点魔法伤害。"
            "区内敌人视野大幅缩窄、移速降低35%，并获得4.5秒不祥之兆。",
            cooldown=13, cost=0, area=deepcopy(old["smokescreen"]["area"]),
            smokeImpact=_damage("magic", 40, 14, ap=.35),
            effects=[_buff(SMOKE, duration=5, target="enemy"), _buff("slow", .35, 5, "enemy"),
                     _buff(OMEN, duration=90, target="enemy")]),
        "quick_slide": _skill(old["quick_slide"], "滑步装填", "滑步叠硬甲并按余弹装填，满仓或仅余礼炮时强化下一发。",
            "滑步3.4格，获得一层10护甲的劫掠硬甲，持续4秒、最多2层。立即补1发；换弹期中断换弹并补2发。"
            "满仓或仅剩第四发时保留弹序，改为下一发伤害提高15%。普攻命中英雄缩短E剩余冷却1秒，每轮齐射一次。",
            cooldown=11, cost=0, movementRangeScale=1,
            effects=[_effect("dash", amount=3.4 / 4.8), _buff(ARMOR, duration=80)]),
        "curtain_salvo": _skill(old["curtain_salvo"], "灾厄礼炮齐射", "单膝架炮，18格射界内手动四发礼炮；收炮补满常态四膛。",
            "展开战旗并原地架炮最多6秒，在18格、55度扇区内手动发射4发礼炮；再按R或受到打断时收炮，补满常态4发。"
            "前三发每发造成75/98/121/144/167（+42%攻击力）点物理伤害、65%减速与显形的不祥之兆。"
            "第四发必暴击造成150/195/240/285/330（+80%攻击力、+20%目标已损生命）点物理伤害，"
            "命中本人不祥之兆额外眩晕0.6秒。没有自动代发礼炮。",
            cooldown=22, cost=0, effects=[], area=deepcopy(old["curtain_salvo"]["area"]),
            salvo=dict(rounds=4, durationTicks=120, shotPeriodTicks=1, collisionRadius=.9, speed=2.2,
                       radius=2.2, finaleRadius=3, aimingStatus=AIMING,
                       projectile=dict(blockByActors=True, blockByWalls=True, hitPlayers=True, hitMobs=False, passThroughExcluded=True),
                       shotDamage=_damage("physical", 75, 23, ad=.42),
                       finalDamage=_damage("physical", 150, 45, ad=.80, scaling=dict(targetMissingHealth=.20)),
                       onShot=[_buff("slow", .65, 16, "enemy"), _buff(OMEN, duration=90, target="enemy")],
                       finalOmenStunTicks=12)),
    }
    statuses[ARMOR] = _status("劫掠硬甲", "每层提高10点护甲，持续4秒，上限两层；不由受击或普攻刷新。", 80,
                              "#DCB478", stats=dict(armor=10))
    statuses[ARMOR]["maxStacks"] = 2
    statuses[OMEN] = _status("不祥之兆", "本人来源的终章礼炮追加伤害，末发大招追加眩晕；只向施加者提供私有标记。", 90,
                             "#E7745C", kind="mark", mechanic="mark", independentStacks=True, privateMark=True, icon="RED_BANNER")
    statuses[SMOKE] = _status("烟幕遮蔽", "在烟幕内大幅缩窄对烟幕外单位的视野，离开后恢复。", 5,
                              "#AC8D84", kind="debuff", icon="FIRE_CHARGE")
    statuses[AIMING] = _status("礼炮架势", "原地架炮，手动逐发发射四发礼炮；收炮后补满常态弹仓。", 120,
                               "#D76D50", kind="form", icon="CROSSBOW")
    statuses[FINALE] = _status("狂欢加速", "第四发射出后的狂欢移速；额外攻速可提高此移速。", 36,
                               "#E89558", mechanic="haste", icon="FIREWORK_ROCKET")


def update(catalog):
    """Apply only these four heroes and their owned status IDs, in memory.

    No disk read/write, generation, launch, build, digest, timing pass or change
    to progression unlock thresholds occurs here. Return the same catalog for
    coordinators that chain author functions.
    """
    heroes, statuses = catalog["professions"], catalog["buffs"]
    _stray(heroes["stray"])
    _wither_skeleton(heroes["wither_skeleton"])
    _zombified_piglin(heroes["zombified_piglin"], statuses)
    _pillager(heroes["pillager"], statuses)
    return catalog
