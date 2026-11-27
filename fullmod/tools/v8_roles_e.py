"""v8 heroes 25--30: data-only catalog transform, with no file output.

The authoritative four-rank values are encoded as amount/perRank. Existing
rank/level gates are deliberately retained for roster_v8's unified rank pass.
RUNTIME_REQUIREMENTS names mechanics that need authoritative Java hooks; no
unknown effect fields are emitted to pretend those hooks already exist.
"""

from copy import deepcopy


HEROES = ("ravager", "silverfish", "skeleton_horse_rider", "slime", "spider", "spider_jockey")
RAVAGER_MOMENTUM = "ravager_momentum_v8"
RAVAGER_GUARD = "ravager_projectile_guard_v8"
HORSE_GUARD = "skeleton_horse_rider_front_guard_v8"
HORSE_HASTE = "skeleton_horse_rider_slow_immunity_v8"
SILVER_DRAIN = "silverfish_resource_drain_v8"
SPIDER_AMBUSH = "spider_ambush_v6"

RUNTIME_REQUIREMENTS = {
    "ravager": (
        "10 momentum/second while moving; decay only after 40 stopped ticks; cap 100; update the old *25 HUD projection",
        "uppercut: +25 momentum per actual enemy hero hit; watch: +30 per collided enemy",
        "repair: front-only two projectile blocks for 50 ticks, +35 momentum for each successful block",
        "at 100, next basic hit or collision consumes momentum for 65+23/rank +7% owner max HP physical damage and a small knockback",
    ),
    "silverfish": ("sidetrack summons: each confirmed hit drains 4 of the victim's class resource",),
    "skeleton_horse_rider": (
        "8 momentum/second of movement, movement-only cap 50; skills may reach 100; hard control resets it",
        "momentum gives proportional 0--35% AD; full first basic hit/collision applies 14 armor break",
        "edge outer ring +25 momentum; scabbard +20/second for 60 ticks and slow immunity only",
        "sidestep: stop on first enemy; front-only 45% reduction during travel and 30 ticks after actual end; collision or front damage grants +30 momentum",
        "sentence: multiply true damage by current momentum from 1x to 1.5x; remove legacy landing-auto-full and dismount logic",
    ),
    "spider": (
        "grant spider_ambush_v6 for 60 ticks when actual wall climbing or concealment ends, not at cast/sneak start",
        "spool must be one collision-checked silk missile whose pull uses caster origin, not projectile contact center",
    ),
    "spider_jockey": (
        "shove ground lease is a real 100-tick first-entry web; if it is single-consumption, close on its first successful trigger",
        "draw must preserve the field at takeoff while the single 5-block travel moves the rider",
    ),
}


def _effect(kind, target="self", **fields):
    return dict(type=kind, target=target, **fields)


def _damage(amount, step=0, ad=0, ap=0, kind="physical", **fields):
    return _effect("damage", "enemy", key=kind, amount=amount, perRank=step,
                   adRatio=ad, apRatio=ap, **fields)


def _buff(key, amount=0, ticks=20, target="self", **fields):
    return _effect("buff", target, key=key, amount=amount, duration=ticks, **fields)


def _status(name, description, *, mechanic="none", duration=60, strength=0, stacks=1,
            color="#B9CBD3", icon="PAPER", kind="buff", **fields):
    return dict(name=name, description=description, kind=kind, mechanic=mechanic,
                duration=duration, strength=strength, maxStacks=stacks, stats={},
                color=color, icon=icon, interval=20, **fields)


def _area(radius, *, shape="sphere", anchor="fixed", delay=0, duration=1,
          every=1, hit="once", **fields):
    return dict(shape=shape, anchor=anchor, radius=radius, delay=delay,
                duration=duration, every=every, hit=hit, **fields)


def _skill(hero, key, name, summary, description, slot, cooldown, cost, effects,
           *, trigger="cast", input="aimed", **fields):
    prior = hero["skills"].get(key, {})
    # Keep learned progression and current visual binding, never stale combat
    # fields such as charge/recast/startBuff/condition/restoreForm.
    kept = {k: deepcopy(prior[k]) for k in ("maxRank", "requiredLevel", "levelStep", "presentation", "sounds") if k in prior}
    skill = dict(kept, name=name, summary=summary, description=description,
                 trigger=trigger, slot=slot, cooldown=cooldown, cost=cost,
                 interval=20, effects=effects, **fields)
    if trigger in ("cast", "variant"):
        skill["input"] = input
    hero["skills"][key] = skill
    return skill


def _retain(hero, keys):
    hero["skills"] = {key: value for key, value in hero["skills"].items() if key in keys}


def _ravager(hero, statuses):
    _retain(hero, {"cracks", "uppercut", "poppy", "repair", "watch"})
    hero["description"] = "以挑击与正面挡箭主动积攒冲势的四足攻城先锋；小技能没有位移或容量护盾。"
    statuses[RAVAGER_MOMENTUM] = _status("蛮角冲势", "积攒到100点后，下一次普攻或撞击消耗冲势并强化伤害。",
                                       duration=60, stacks=100, color="#D4A969", icon="RAVAGER_SPAWN_EGG")
    statuses[RAVAGER_GUARD] = _status("铁眉御矢", "压低铁眉，只格挡来自正前方的至多两次飞行弹道。",
                                    duration=50, stacks=2, color="#B9AAA0", icon="SHIELD")
    _skill(hero, "cracks", "蛮角冲势", "挑击、挡箭和冲撞积攒冲势，满势强化下一次普攻或撞击。",
           "移动每秒只获得10点冲势；停步2秒后衰减。满100时，下一次普攻或撞击消耗全部冲势，"
           "额外造成65/88/111/134（+7%自身最大生命）点物理伤害并小幅击退，不获得护盾。",
           0, 0, 0, [], trigger="trait")
    _skill(hero, "uppercut", "双角挑", "单次猛挑前方敌人，击飞英雄并积攒冲势。",
           "挑击前方3.6格、80°扇形，造成70/92/114/136（+50%攻击力）点物理伤害并击飞0.75秒。"
           "每命中一名敌方英雄，立刻获得25点冲势。", 1, 6.5, 0,
           [_damage(70, 22, ad=.50), _buff("airborne", .68, 15, "enemy", requireHit=True)],
           area=_area(1, shape="cone", length=3.6, angle=80, originHeight=.95))
    _skill(hero, "poppy", "灾厄狂哮", "原地咆哮，震伤并恐惧周围敌人。",
           "对5格内敌人造成78/100/122/144（+36%攻击力）点物理伤害并恐惧1.3秒。", 2, 12, 0,
           [_damage(78, 22, ad=.36), _buff("fear", 0, 26, "enemy", requireHit=True)],
           input="instant_area", area=_area(5))
    _skill(hero, "repair", "铁眉御矢", "原地压低铁眉，挡下正前方弹道并积攒冲势。",
           "保持2.5秒挡箭架势，不发生位移；最多格挡来自前方的两次飞行弹道，每成功挡下一次立刻获得35点冲势。",
           3, 11, 0, [_buff(RAVAGER_GUARD, 0, 50, stacks=2)], input="instant_buff")
    _skill(hero, "watch", "破城狂奔", "蓄力后撞穿敌阵，终点或撞墙震裂地面。",
           "蓄力最多1.8秒，冲锋倍率1至1.8倍，最长14格、宽2.4格。免控冲锋造成100/132/164/196"
           "（+58%攻击力+8%自身最大生命）点物理伤害并撞飞沿途敌人，每撞到一人获得30点冲势。"
           "终点或撞墙震击3.8格，眩晕1秒并削减18点护甲。", 4, 22, 0,
           [_damage(100, 32, ad=.58, scaling={"ownerMaxHealth": .08}),
            _buff("airborne", .55, 12, "enemy", requireHit=True),
            _buff("stun", 0, 20, "enemy", finishOnly=True),
            _buff("armor_break", 18, 60, "enemy", finishOnly=True)],
           area=_area(1.2/1.8, shape="line", length=14/1.8, width=2.4/1.8, duration=24),
           charge=dict(maxTicks=36, minMultiplier=1, maxMultiplier=1.8, scaleRadius=True),
           startBuff=dict(key="cc_immune", duration=24),
           travel=dict(impact="line", ticks=14, arc=.05, finishRadius=3.8), movementRangeScale=1.0)


def _silverfish(hero, statuses):
    _retain(hero, {"hide", "gnaw", "sidetrack", "masonry", "fault"})
    hero["description"] = "贴墙石纹隐匿，以侦查蠹虫与断层持续干扰敌人资源的战术辅助；没有位移或护盾。"
    stone = dict(type="surface_tag", subject="self", key="mobarena:roster/burrow")
    sheltered = dict(type="any", children=[stone, dict(type="solid_wall_nearby", subject="self", value=1)])
    statuses[SILVER_DRAIN] = _status("资源流失", "持续损失职业资源，可被净化解除；没有职业资源的目标不受影响。",
                                   mechanic="resource_drain", duration=50, strength=5,
                                   kind="debuff", color="#7991DF", icon="LAPIS_LAZULI", tenacity=False)
    _skill(hero, "hide", "石纹匿", "贴墙或站在石面时潜行，可隐匿、回能并加速。",
           "在实心墙1格内或石质地表进入潜行，回复10点能量、获得25%加速2秒，并潜行隐匿2.5秒。每5秒一次。",
           0, 5, 0, [_effect("resource", amount=10), _buff("haste", .25, 40), _buff("camouflage", 0, 50)],
           trigger="sneak", condition=sheltered)
    _skill(hero, "gnaw", "碎岩颚", "蓄力啃咬并使目标流失资源，贴墙或石面追加伤害。",
           "啃咬周围2.4格，造成54/72/90/108（+42%攻击力）点物理伤害，附加2.5秒资源流失。"
           "贴墙或石面追加28/36/44/52点魔法伤害。最多蓄力1.75秒，倍率1至1.7倍。", 1, 5.5, 8,
           [_damage(54, 18, ad=.42), _damage(28, 8, kind="magic", condition=deepcopy(sheltered)),
            _buff(SILVER_DRAIN, 5, 50, "enemy", requireHit=True)],
           input="instant_area", area=_area(2.4), charge=dict(maxTicks=35, minMultiplier=1, maxMultiplier=1.7, scaleRadius=True))
    _skill(hero, "sidetrack", "缝隙唤蠹", "钻出两只侦查蠹虫，持续攻击并抽取敌人资源。",
           "朝目标方向召唤两只侦查蠹虫，持续7秒、各75生命，每秒造成16点物理伤害并抽干目标4点职业资源。"
           "本体不发生位移，也不获得免控。", 2, 9, 10,
           [_effect("summon", key="minecraft:silverfish", count=2, duration=140, oncePerCast=True,
                    summon=dict(behavior="attack", health=75, damage=16, range=12, intervalTicks=20, spawnAhead=1.2, hitResourceDrain=4))],
           input="instant_buff")
    _skill(hero, "masonry", "震砖掀", "震裂地砖，将敌人拉拢并击飞打断引导。",
           "8格内选定半径2.2格地面，0.4秒后将敌人拉向中心并击飞0.65秒，不获得护盾。", 3, 10, 12,
           [_effect("pull", "enemy", amount=.5), _buff("airborne", .48, 13, "enemy")],
           area=_area(2.2, anchor="ground", range=8, delay=8, duration=9))
    _skill(hero, "fault", "石隙大断层", "沿拖拽断层震伤、减速并持续抽干资源。",
           "拖出12格、宽1.5格断层，造成92/118/144/170（+50%法术强度）点魔法伤害、30%减速，"
           "并使目标3.5秒内每秒流失12点职业资源。", 4, 17, 20,
           [_damage(92, 26, ap=.50, kind="magic"), _buff("slow", .30, 30, "enemy", requireHit=True),
            _buff(SILVER_DRAIN, 12, 70, "enemy", requireHit=True)],
           area=_area(.75, shape="line", anchor="ground", range=8, length=12, width=1.5, height=3),
           drag=dict(startRange=8, maxLength=12))


def _horse(hero, statuses):
    _retain(hero, {"soot", "edge", "scabbard", "sidestep", "sentence"})
    hero["description"] = "始终骑乘骨马的雷蹄枪骑兵。技能积势，正面举盾冲锋；侧背承伤没有盾冲减伤。"
    hero["riderInertia"] = True
    statuses[HORSE_GUARD] = _status("铁骑盾冲", "冲锋及落地后1.5秒，只减少来自正前方45%的攻击与技能伤害。",
                                  duration=38, strength=.45, color="#A9D8EE", icon="SHIELD")
    statuses[HORSE_HASTE] = _status("雷蹄疾驰", "免疫减速，技能持续期间每秒获得20点势能。",
                                  mechanic="slow_immune", duration=60, color="#BFE8F2", icon="SUGAR")
    _skill(hero, "soot", "雷蹄惯性", "奔跑与技能积攒势能，提高攻击力；硬控会清空势能。",
           "纯移动每秒积攒8点势能，最多只到50；技能可使势能达到100。按势能比例获得0至35%攻击力。"
           "满势首次普攻或冲撞附加14点破甲；受到硬控时势能立即清零。", 0, 0, 0, [], trigger="trait")
    _skill(hero, "edge", "策马旋矛", "保持移动横扫骨矛，外圈命中破甲并积势。",
           "单次横扫内1.5格、外3.6格环带，不蓄力、不降低移速。造成68/90/112/134（+60%攻击力）点物理伤害；"
           "外圈命中附加16点破甲并立刻获得25点势能。", 1, 5, 8,
           [_damage(68, 22, ad=.60), _buff("armor_break", 16, 60, "enemy", requireHit=True)],
           input="instant_area", area=_area(3.6, shape="ring", innerRadius=1.5))
    _skill(hero, "scabbard", "雷蹄疾驰", "短暂爆发加速并免疫减速，持续积攒势能。",
           "3秒内获得35%移速并免疫减速，每秒额外积攒20点势能，可突破纯移动的50点上限。",
           2, 9, 10, [_buff("haste", .35, 60), _buff(HORSE_HASTE, 0, 60)], input="instant_buff")
    _skill(hero, "sidestep", "铁骑盾冲", "单段举盾冲锋，正面减伤并撞退首个敌人。",
           "沿直线冲锋5.5格，撞退首个敌人并造成55/74/93/112（+38%攻击力）点物理伤害。"
           "冲锋及落地后1.5秒内，正面所有攻击与技能伤害降低45%，侧背不减伤。撞敌或正面承伤获得30点势能。",
           3, 10, 10, [_damage(55, 19, ad=.38), _effect("knockback", "enemy", amount=.65, requireHit=True)],
           area=_area(.75, shape="line", length=5.5, width=1.5, duration=9, maxTargets=1, consumeOnHit=True),
           startBuff=dict(key=HORSE_GUARD, amount=.45, duration=38),
           travel=dict(impact="line", ticks=8, arc=.08), movementRangeScale=1.0)
    _skill(hero, "sentence", "雷暴绝命骑冲", "蓄雷后贯穿战线，以势能强化真实伤害。",
           "蓄雷0.6秒，沿拖拽15格、宽1.8格战线贯穿敌人，造成110/142/174/206（+38%攻击力）点真实伤害并强力击退。"
           "当前势能使伤害获得1至1.5倍倍率。", 4, 20, 22,
           [_damage(110, 32, ad=.38, kind="true"), _effect("knockback", "enemy", amount=1.2, requireHit=True)],
           area=_area(.9, shape="line", length=15, width=1.8, height=2.4, range=10, delay=12, duration=39),
           drag=dict(startRange=10, maxLength=15), travel=dict(impact="line", ticks=18, arc=.12), movementRangeScale=1.0)


def _blob(*, scatter=0, hop=False, first=False):
    fields = dict(object=dict(pickupStatuses=[dict(key="haste", strength=.15, duration=40)], scatter=scatter))
    if first:
        fields["firstPulse"] = True
    else:
        fields["oncePerCast"] = True
    return _effect("object", key="hop_blob" if hop else "blob", amount=40, perRank=10, apRatio=.16, **fields)


def _slime(hero):
    _retain(hero, {"molt", "bank_shot", "body_slam", "springboard", "quiver"})
    hero["description"] = "与敌人争抢回血胶团的地形斗士。胶球折墙禁锢，弹床敌我共用，没有护盾。"
    _skill(hero, "molt", "遗胶", "受击或技能落地散胶，抢回胶团回复生命并加速。",
           "受击每6秒或技能落地脱落可争抢胶团。拾回回复40/50/60/70（+16%法术强度）点生命，"
           "获得15%加速2秒；敌人先踩中会直接销毁。", 0, 6, 0, [_blob(scatter=1.5)], trigger="hurt", hostileTrigger=True)
    _skill(hero, "bank_shot", "弹壁球", "胶球直击减速，折墙后增伤并禁锢。",
           "胶球造成42/54/66/78（+45%法术强度）点魔法伤害并减速35%；经墙体反弹后伤害提高40%，改为禁锢1秒。",
           1, 6, 0, [_effect("object", key="bank", amount=42, perRank=12, apRatio=.45,
                            object=dict(bankMultiplier=1.4, statuses=[dict(scope="direct", key="slow", strength=.35, duration=24),
                                                                    dict(scope="bank", key="root", strength=0, duration=20)]))])
    _skill(hero, "body_slam", "压顶", "单次重压落地，击飞并留下一团胶。",
           "跃向8格内半径2.4格地面，造成85/112/139/166（+50%法术强度）点魔法伤害并击飞0.65秒。落点留下1团回血胶。",
           2, 8.5, 0, [_damage(85, 27, ap=.50, kind="magic"), _buff("airborne", .55, 13, "enemy", requireHit=True), _blob()],
           area=_area(2.4, anchor="ground", range=8, delay=9, duration=10),
           travel=dict(impact="landing", distance=8, ticks=9, arc=.65, targetGround=True), movementRangeScale=1.0)
    _skill(hero, "springboard", "奇趣弹床", "铺设敌我共用弹床，潜行可以安全通过。",
           "8格内铺设半径1.1格凝胶弹床，持续5秒；踩上会被弹起，潜行时不弹。不附带护盾或免控。",
           3, 11, 0, [_effect("object", key="pad", object=dict(radius=1.1, duration=100))],
           area=_area(1.1, anchor="ground", range=8, delay=6, duration=7))
    _skill(hero, "quiver", "震胶三连跃", "五秒内连跃三段，震伤击退敌人并撒胶。",
           "5秒内可连续弹跃3段。每段震荡半径3.2格，造成55/72/89/106（+35%法术强度）点魔法伤害，"
           "击退、减速敌人并洒下可争抢的胶团。", 4, 18, 0,
           [_damage(55, 17, ap=.35, kind="magic"), _effect("knockback", "enemy", amount=.45, radial=True, requireHit=True),
            _buff("slow", .25, 12, "enemy", requireHit=True), _blob(scatter=2.1), _blob(scatter=1.8, hop=True, first=True)],
           input="instant_area", area=_area(3.2, anchor="follow", delay=6, duration=7), recast=dict(count=3, windowTicks=100))


def _spider(hero, statuses):
    _retain(hero, {"feet", "pounce", "spool", "molt", "snare", "ambush_hit_v6"})
    hero["description"] = "攀壁寻位的脆弱伏击刺客。蜕壳假身掩护潜行，再以抽丝与蛛网封锁退路，没有护盾或吸血。"
    statuses[SPIDER_AMBUSH] = _status("伏击", "脱离攀壁或结束潜行后，3秒内下一次普攻附加伏击物理伤害。",
                                    duration=60, color="#D5817A", icon="SPIDER_EYE")
    _skill(hero, "feet", "攀壁", "贴墙潜行攀升，脱离攀壁或隐匿后准备伏击。",
           "贴墙潜行可八足沿壁攀升。脱离攀爬或结束潜行后3秒内，下一次普攻额外造成42/56/70/84（+30%攻击力）点物理伤害。",
           0, 1.5, 0, [_effect("function", key="mobarena:skills/roster/spider/climb")],
           trigger="sneak", condition=dict(type="wall_nearby", key="mobarena:roster/climb"))
    _skill(hero, "ambush_hit_v6", "伏击", "现身后的第一击附加伏击伤害。",
           "消耗伏击，追加42/56/70/84（+30%攻击力）点物理伤害。", 0, 0, 0,
           [_damage(42, 14, ad=.30), _effect("remove_buff", key=SPIDER_AMBUSH)],
           trigger="attack", passiveRanked=True, condition=dict(type="buff", subject="self", key=SPIDER_AMBUSH, value=1))
    _skill(hero, "pounce", "伏檐扑", "单段扑向落点，伤害并残废敌人。",
           "向前扑3格，落点2格内敌人受到68/88/108/128（+48%攻击力）点物理伤害，并残废30%持续1.2秒，期间不能主动位移。",
           1, 6, 9, [_damage(68, 20, ad=.48), _buff("grounded", .30, 24, "enemy", requireHit=True)],
           area=_area(2, range=3, delay=6, duration=7), travel=dict(distance=3, ticks=6, impact="landing", arc=.30), movementRangeScale=1.0)
    _skill(hero, "spool", "抽丝缚", "单发蛛丝扯近敌人，缠绕并标记显形。",
           "射出一发粘性蛛丝，将命中的敌人扯近、缠绕0.8秒并标记3秒；标记使隐匿目标现形。",
           2, 8.5, 10, [_effect("pull", "enemy", amount=.38, pullToCaster=True),
                        _buff("tether", 0, 16, "enemy"), _buff("mark", 0, 60, "enemy")],
           area=_area(.35, anchor="projectile", originHeight=1.05, speed=.8, duration=11,
                      projectile=dict(blockByActors=True, blockByWalls=True, hitPlayers=True, hitMobs=True, penetration=0, falloff=1)))
    _skill(hero, "molt", "金蝉空蜕", "蜕下脆弱假身，后跃并潜行。",
           "原地留下一具蜘蛛假身，生命45、持续5秒。本体向后跃3.4格并潜行2秒；现身触发被动伏击，不获得护盾或净化。",
           3, 10.5, 13,
           [_effect("summon", key="minecraft:spider", count=1, duration=100, oncePerCast=True,
                    summon=dict(behavior="decoy", health=45, damage=0, range=12, intervalTicks=20, atCaster=True)),
            _effect("recoil", amount=3.4/4.8), _buff("camouflage", 0, 40)], movementRangeScale=1.0)
    _skill(hero, "snare", "天罗大蛛网", "拖出狭长蛛网带，缠绕并持续残废敌人。",
           "拖出12格、宽1.5格蛛网带，0.55秒后造成95/120/145/170（+50%攻击力）点物理伤害，"
           "缠绕0.8秒，并残废35%持续1.6秒。", 4, 19, 20,
           [_damage(95, 25, ad=.50), _buff("tether", 0, 16, "enemy", requireHit=True), _buff("grounded", .35, 32, "enemy", requireHit=True)],
           area=_area(.75, shape="line", anchor="ground", range=8, length=12, width=1.5, height=3, delay=11, duration=12),
           drag=dict(startRange=8, maxLength=12))


def _spider_jockey(hero):
    _retain(hero, {"notch", "shaft", "shove", "draw", "palisade", "wall_ride_v6"})
    hero["description"] = "巨蛛与骑手以网阱、折返骨箭协猎受困目标。蛛跃只有一段，没有召唤小蛛或护盾。"
    control = dict(type="any", children=[dict(type="buff", subject="target", key=k, value=1) for k in ("root", "tether", "slow")])
    _skill(hero, "notch", "人蛛协猎", "普攻追击受困敌人回能，并可骑蛛附壁攀高。",
           "普攻命中被禁锢、缠绕或减速的敌人时，额外造成24/34/44/54（+18%攻击力）点物理伤害并回复8点能量，每1.5秒一次。"
           "贴墙潜行可短暂攀高，每4秒一次。", 0, 1.5, 0,
           [_damage(24, 10, ad=.18), _effect("resource", amount=8)], trigger="attack", condition=control)
    _skill(hero, "wall_ride_v6", "猎蛛攀壁", "贴墙潜行时短暂攀高。", "骑乘巨蛛贴近墙面开始潜行，可攀升1秒，每4秒一次。",
           0, 4, 0, [_effect("function", key="mobarena:skills/roster/spider/climb")], trigger="sneak",
           condition=dict(type="wall_nearby", key="mobarena:roster/climb"))
    _skill(hero, "shaft", "缚网折箭", "单发骨箭穿透折返，去回均可禁锢。",
           "缚网骨箭飞行8格后折返，去回各造成54/72/90/108（+38%攻击力）点物理伤害并禁锢0.75秒。"
           "每程可再穿一名敌人，后续命中保留75%伤害。", 1, 6.5, 10,
           [_damage(54, 18, ad=.38), _buff("root", 0, 15, "enemy", requireHit=True)],
           area=_area(.8, anchor="path", originHeight=1.25, duration=21, hit="per_leg", obstacle="return", penetrationPerLeg=True,
                      path=[dict(tick=0, x=0, y=0, z=0), dict(tick=10, x=0, y=0, z=8), dict(tick=20, x=0, y=0, z=0)],
                      projectile=dict(blockByActors=True, blockByWalls=True, hitPlayers=True, hitMobs=True, penetration=1, falloff=.75)))
    _skill(hero, "shove", "猎蛛网阱", "喷出滞留蛛网，踩中会缠绕、显形并受伤。",
           "坐骑向前喷吐半径1.8格、持续5秒的蛛网陷阱。敌人踩中立刻受到45/62/79/96（+30%攻击力）点物理伤害、"
           "缠绕1秒并显形，为协猎普攻创造机会。", 2, 10, 10,
           [_damage(45, 17, ad=.30), _buff("tether", 0, 20, "enemy", requireHit=True), _buff("mark", 0, 60, "enemy", requireHit=True)],
           area=_area(1.8, anchor="ground", duration=100, consumeOnHit=True))
    _skill(hero, "draw", "蛛跃换位", "单段骑蛛跃迁，起跳处留下减速网。",
           "骑蛛弧线跃迁5格，在起跳原地留下1.8秒粘网，减速30%；没有护盾。", 3, 10.5, 12,
           [_buff("slow", .30, 8, "enemy")], input="instant_area",
           area=_area(1.8, duration=36, every=1, hit="repeat"),
           travel=dict(distance=5, ticks=9, arc=1.35, impact="field"), movementRangeScale=1.0)
    _skill(hero, "palisade", "绝路天罗围猎", "巨蛛喷网、骑手三箭围猎，持续伤害并强减速。",
           "拖出12格、宽1.8格蛛网带，持续3秒，每秒造成40/52/64/76（+25%攻击力）点物理伤害，并使敌人减速45%。",
           4, 17, 22, [_damage(40, 12, ad=.25), _buff("slow", .45, 24, "enemy", requireHit=True)],
           area=_area(.9, shape="line", length=12, width=1.8, height=2.4, range=8, duration=60, every=20, hit="repeat"),
           drag=dict(startRange=8, maxLength=12))


def update(catalog):
    """Transform only the six owned heroes and their own status namespace."""
    heroes, statuses = catalog["professions"], catalog["buffs"]
    for key in ("horse_dismounted_v6", "ravager_momentum_v6", "slime_gel_tenacity_v6"):
        statuses.pop(key, None)
    _ravager(heroes["ravager"], statuses)
    _silverfish(heroes["silverfish"], statuses)
    _horse(heroes["skeleton_horse_rider"], statuses)
    _slime(heroes["slime"])
    _spider(heroes["spider"], statuses)
    _spider_jockey(heroes["spider_jockey"])
    return catalog
