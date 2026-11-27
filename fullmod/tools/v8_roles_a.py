"""V8 skill rules for heroes 01--06, authored from the complete Chinese brief.

Only update(catalog) mutates the supplied in-memory catalog.  This module has
no generator, filesystem writes, builds, game commands or digest checks.
The four printed rank values retain their linear step at the existing fifth
active rank; progression/unlock metadata is deliberately preserved.
"""

from copy import deepcopy

from roster_v5 import effect, shield
from v6_second_batch import buff, damage, describe


HEROES = ("skeleton", "zombie", "creeper", "ender_dragon", "wither", "elder_guardian")

# Explicit integration contracts; these are not silently ignored catalog keys.
RUNTIME_REQUIREMENTS = (
    {"hero": "skeleton", "skill": "shaft", "contract": "condition.type=returning uses the actual region return leg", "agreed": True},
    {"hero": "wither", "skill": "storm", "contract": "slow_immune status mechanic blocks only movement slows", "agreed": True},
    {"hero": "wither", "skill": "chorus_skull", "contract": "area.projectile.volleyCount=3 creates independent primary flight zones before the existing instantaneous chain_damage impact", "agreed": True},
    {"hero": "zombie", "skill": "carrion", "contract": "brief leaves high-tenacity strength unspecified; approved 60% for 20 ticks, removed on completion/interruption, hard controls still interrupt", "agreed": True},
)


def _has(key, subject="self"):
    return dict(type="buff", subject=subject, key=key, value=1)


def _not(rule):
    return dict(type="not", children=[rule])


def _status(statuses, key, name, description, *, duration=60, mechanic="none", stats=None,
            strength=0, color="#B8C4C5", kind="buff"):
    statuses[key] = dict(name=name, description=description, kind=kind, mechanic=mechanic,
                         duration=duration, interval=20, maxStacks=1, stats=stats or {},
                         strength=strength, color=color, icon="PAPER", priority=45, tenacity=False)


def _skill(hero, key, *, source=None, **rule):
    """Replace mechanics, retaining only stable progression and presentation."""
    old = hero["skills"][source or key]
    result = {field: deepcopy(old[field]) for field in
              ("slot", "maxRank", "requiredLevel", "levelStep", "presentation") if field in old}
    result.update(trigger=old.get("trigger", "cast"), cooldown=0, cost=0, interval=20, effects=[])
    result.update(rule)
    hero["skills"][key] = result
    return result


def _text(skill, name, summary, detail):
    describe(skill, name, summary, detail)
    return skill


def _keep(hero, keys):
    hero["skills"] = {key: hero["skills"][key] for key in keys}


def _skeleton(hero, statuses):
    hero["description"] = "依靠七步游射、折返骨镖与后跃回马箭拉开距离的脆皮射手；没有护盾或净化。"
    _status(statuses, "skeleton_stride_040", "游射", "远距离普攻命中后，移速提高15%。",
            duration=30, mechanic="haste", strength=.15, color="#C8D3C9")
    _status(statuses, "skeleton_draw", "连弦箭雨", "攻速提高，普通攻击附加物理伤害。",
            duration=70, mechanic="attack_haste", strength=.45, color="#C8D3C9")
    shot = "skeleton_return_shot_v8"
    _status(statuses, shot, "回马箭", "下一次普攻射程增加1.5格，并附加额外物理伤害；命中后消耗。",
            duration=70, stats={"attack_range": 1.5}, color="#EBD99A")
    p = _skill(hero, "notch", trigger="attack", cooldown=2, hostileTrigger=True,
               condition=dict(type="distance_at_least", subject="target", value=7),
               effects=[effect("resource", amount=8), buff("skeleton_stride_040", .15, 30)])
    _text(p, "七步穿杨", "普攻命中远处敌人时回能，并短暂加速。",
          "普攻命中至少7格外的敌人时，回复8点能量，移速提高15%，持续1.5秒。每2秒可触发一次。")
    q = _skill(hero, "shaft", cooldown=5.5, cost=10, input="aimed",
               area=dict(shape="sphere", anchor="path", originHeight=1.25, radius=.8,
                         outline="#C5C7C4", duration=21, every=1, hit="per_leg", obstacle="return",
                         penetrationPerLeg=True,
                         path=[dict(tick=0, x=0, y=0, z=0), dict(tick=10, x=0, y=0, z=8),
                               dict(tick=20, x=0, y=0, z=0)],
                         projectile=dict(blockByActors=True, blockByWalls=True, hitPlayers=True,
                                         hitMobs=True, penetration=1, falloff=.75)),
               effects=[damage("physical", 56, 18, ad=.42),
                        buff("slow", .40, 24, "enemy", condition=dict(type="returning")),
                        effect("visual", "enemy", key="bone_flight")])
    _text(q, "折返镖", "掷出穿透折返骨镖；回程命中还会减速。",
          "掷出最远8格的单发骨镖，去程和回程各造成56/74/92/110（+42%攻击力）点物理伤害。"
          "每程可再穿透1名敌人，后续伤害保留75%。回程命中额外减速40%，持续1.2秒；碰墙折返。")
    w = _skill(hero, "shove", cooldown=9, cost=10, input="aimed", movementRangeScale=1,
               effects=[effect("recoil", amount=4.2 / 4.8), buff(shot, duration=70)])
    _text(w, "后跃", "后跃拉开距离，并强化下一次回身普攻。",
          "向后跃退最多4.2格，不提供护盾或净化。获得3.5秒「回马箭」：下一次普攻射程增加1.5格，"
          "以回身满弦重射额外造成35/50/65/80（+25%攻击力）点物理伤害，命中后消耗。")
    follow = _skill(hero, "return_shot_v8", source="shove", trigger="attack", slot=0, learnedRankSlot=2,
                    hostileTrigger=True, condition=_has(shot),
                    effects=[damage("physical", 35, 15, ad=.25), effect("remove_buff", key=shot)])
    _text(follow, "回马箭", "后跃后的下一次普攻附加物理伤害。", "回马箭命中后消耗，附加伤害随「后跃」阶数成长。")
    e = _skill(hero, "draw", cooldown=11, cost=12, input="instant_buff",
               effects=[buff("skeleton_draw", .45, 70, perRank=.05)])
    _text(e, "连弦箭雨", "单次开启短暂速射，普攻附加物理伤害。",
          "开启3.5秒速射，攻速提高45%/50%/55%/60%，普通攻击附加12/16/20/24点物理伤害。")
    hit = _skill(hero, "draw_impact", trigger="attack", slot=0, learnedRankSlot=3,
                 hostileTrigger=True, condition=_has("skeleton_draw"), effects=[damage("physical", 12, 4)])
    _text(hit, "连弦骨矢", "速射期间普攻附加伤害。", "附加12/16/20/24点物理伤害，随「连弦箭雨」阶数成长。")
    r = _skill(hero, "palisade", cooldown=18, cost=22, input="aimed",
               area=dict(shape="ring", anchor="ground", radius=3.4, innerRadius=2,
                         centerRadius=.65, range=12, delay=12, duration=13, every=1,
                         hit="once", outline="#C5C7C4"),
               effects=[damage("physical", 130, 40, ad=.65), buff("root", duration=20, target="enemy")])
    _text(r, "骨桩阵", "唤起单轮双环骨桩与中央骨柱，伤害并禁锢敌人。",
          "在12格内选地，预警0.6秒后升起单轮骨桩阵：外环半径3.4格、内环半径2格，中央骨柱半径0.65格。"
          "造成130/170/210/250（+65%攻击力）点物理伤害并禁锢1秒。")
    _keep(hero, ("notch", "shaft", "shove", "draw", "palisade", "return_shot_v8", "draw_impact"))


def _zombie(hero, statuses):
    hero["description"] = "越残越能吸血的无位移重装坦克，以撕咬拆墙、耗血掘爪和重装尸潮推进阵地。"
    resilience = "zombie_resilience_v6"
    _status(statuses, resilience, "腐躯韧性", "生命低于40%时，韧性提高30%。",
            duration=6, stats={"tenacity": .30}, color="#ACBF71")
    windup = "zombie_carrion_windup_v8"
    _status(statuses, windup, "尸潮蓄势", "尸潮蓄势期间韧性提高60%；硬控制仍可打断蓄势。",
            duration=20, stats={"tenacity": .60}, color="#BBA16C")
    p = _skill(hero, "frenzy", trigger="attack", cooldown=1, hostileTrigger=True,
               effects=[effect("heal", amount=5, perRank=1, perMissingHealthTenth=True)])
    _text(p, "腐朽不屈", "生命损失越多，普攻命中回血越多；濒危时提高韧性。",
          "每损失10%最大生命，普攻命中额外回复5/6/7/8点生命，每1秒可触发一次。生命低于40%时常驻30%韧性。")
    low = dict(type="health_below", subject="self", value=.4)
    helper = _skill(hero, "rot_resilience", trigger="pulse", interval=5,
                    effects=[buff(resilience, duration=6, condition=low),
                             effect("remove_buff", key=resilience, condition=_not(low))])
    _text(helper, "腐躯韧性", "低生命时提高韧性。", "生命低于40%时获得30%韧性；恢复至阈值后失去该加成。")
    q = _skill(hero, "lunge", cooldown=5, input="instant_area",
               area=dict(shape="sphere", anchor="fixed", radius=2.4, outline="#ACBF71"),
               effects=[effect("break_wall"), damage("physical", 64, 22, ad=.55),
                        buff("slow", .25, 20, "enemy"), buff("armor_break", 14, 60, "enemy")])
    _text(q, "破门咬", "撕咬近敌、破甲，并拆毁前方敌方临时掩体。",
          "撕咬周围2.4格敌人，造成64/86/108/130（+55%攻击力）点物理伤害，减速25%持续1秒，"
          "并削减14点护甲3秒。同时拆毁前方4格内瞄准的敌方临时掩体。")
    w = _skill(hero, "rend", cooldown=8, healthCost=45, input="aimed",
               area=dict(shape="sphere", anchor="ground", radius=1.8, range=8, delay=8,
                         duration=9, outline="#ACBF71"),
               effects=[damage("physical", 55, 20, ad=.35, scaling={"ownerMissingHealth": .14}),
                        buff("grab", 1.6, 8, "enemy", grabToCenter=True), buff("slow", .40, 28, "enemy")])
    _text(w, "掘墓爪", "消耗生命掘爪，抓向中心并减速；残血时更痛。",
          "消耗45点生命，在8格内选定半径1.8格区域，延迟0.4秒后造成55/75/95/115"
          "（+35%攻击力、+14%自身已损生命）点物理伤害，向中心抓取敌人并减速40%，持续1.4秒。")
    e = _skill(hero, "ironhide", cooldown=11, input="instant_buff",
               effects=[shield("physical", 130, 60, perRank=25, scaling={"ownerMaxHealth": .07}),
                        buff("haste", .15, 60)])
    _text(e, "腐甲狂行", "获得物理橙盾与短暂加速。",
          "获得130/155/180/205（+7%最大生命）点物理橙盾，并提高15%移速，持续3秒。")
    r = _skill(hero, "carrion", cooldown=17, input="aimed", startBuff=dict(key=windup, duration=20),
               area=dict(shape="line", anchor="fixed", length=6.5, radius=.8, width=1.6,
                         delay=20, duration=21, hit="once", outline="#ACBF71"),
               channel=dict(durationTicks=20, intervalTicks=0, interruptible=True,
                            interruptOnDamage=False, interruptOnSilence=False, endBuff=windup),
               effects=[damage("physical", 135, 40, ad=.75), buff("slow", .35, 28, "enemy"),
                        effect("summon", key="minecraft:zombie", count=2, duration=180,
                               summon=dict(behavior="attack", health=150, damage=28, range=12,
                                           intervalTicks=20, atCaster=True), oncePerCast=True)])
    _text(r, "尸潮过境", "蓄势后释放尸潮，并召唤两名重装僵尸。",
          "高韧性蓄势1秒，仅硬控制可打断，随后沿长6.5格、宽1.6格轰出尸潮，造成135/175/215/255"
          "（+75%攻击力）点物理伤害并减速35%。召唤2名重装僵尸，持续9秒，各有150生命，每秒造成28伤害。")
    _keep(hero, ("frenzy", "lunge", "rend", "ironhide", "carrion", "rot_resilience"))


def _creeper(hero, statuses):
    hero["description"] = "积攒怒气后蓄力火药爆炸的法坦，以火药加速贴近敌人，再用高压壳强化十字过载；没有突进。"
    run = "creeper_burning_run_v8"
    pressure = "creeper_high_pressure_v8"
    _status(statuses, run, "炽燃疾冲", "移速提高35%，尾腹火药燃烧期间逐次回复怒气。",
            duration=44, mechanic="haste", strength=.35, color="#D7CB83")
    _status(statuses, pressure, "高压引信", "强化下一次十字过载核心：破甲，并拉回外端敌人追加魔法伤害。",
            duration=100, kind="form", color="#D7CB83")
    p = _skill(hero, "fuse", trigger="attack", hostileTrigger=True, effects=[effect("resource", amount=18)])
    _text(p, "引信", "普攻与受击积累怒气，怒气越高引信越盛。", "普攻命中回复18怒气，受到敌方攻击回复12怒气；怒气越高，引信火花越盛。")
    hurt = _skill(hero, "anger_hurt", trigger="hurt", hostileTrigger=True,
                  effects=[effect("resource", amount=12)])
    _text(hurt, "受击引燃", "受击积累怒气。", "受到敌方攻击时回复12怒气。")
    q = _skill(hero, "spark", cooldown=7.5, input="instant_area",
               area=dict(shape="sphere", anchor="fixed", radius=2.1, delay=8, duration=9,
                         every=1, hit="once", outline="#C6E46C"),
               charge=dict(maxTicks=40, minMultiplier=1, maxMultiplier=1.8, scaleRadius=True),
               effects=[damage("magic", 68, 20, ap=.40), buff("slow", .40, 20, "enemy")])
    _text(q, "火药爆", "蓄力炸开周围火药，伤害并减速敌人。",
          "蓄力最多2秒，使伤害和范围从1倍提高至1.8倍。基础半径2.1格，预警0.4秒后造成68/88/108/128"
          "（+40%法术强度）点魔法伤害，并减速40%，持续1秒。")
    w = _skill(hero, "leap", cooldown=8, input="instant_buff", startBuff=dict(key=run, amount=.35, duration=44),
               area=dict(shape="sphere", anchor="follow", radius=.1, delay=4, duration=45,
                         every=4, hit="repeat", outline="#C6E46C"),
               effects=[effect("resource", amount=15 / 11)])
    _text(w, "炽燃疾冲", "燃烧尾腹火药加速，并持续回复怒气。",
          "立刻提高35%移速，持续2.2秒。期间分11次共回复15怒气；该技能不产生突进位移。")
    e = _skill(hero, "defuse", cooldown=10, cost=15, input="instant_buff",
               effects=[shield("universal", 110, 60, perRank=25, apRatio=.28),
                        buff(pressure, duration=100, condition=dict(type="cast_resource_at_least", value=85))])
    _text(e, "高压壳", "撑起球形气壳获得白盾；高怒施放进入高压引信。",
          "获得110/135/160/185（+28%法术强度）点白盾，持续3秒。没有净化或弹道格挡。"
          "施放前怒气至少85时，额外进入5秒「高压引信」。")
    boosted = dict(type="consumed_buff", key=pressure)
    outer = dict(type="all", children=[boosted, dict(type="distance_at_least", subject="target", value=3)])
    r = _skill(hero, "overload", cooldown=18, cost=45, input="instant_area", consumeBuff=pressure,
               area=dict(shape="cross", anchor="follow", length=5, radius=.9, width=1.8,
                         delay=20, duration=21, hit="once", outline="#C6E46C"),
               effects=[damage("magic", 185, 45, ap=.85),
                        effect("knockback", "enemy", amount=.9, radial=True, condition=_not(outer)),
                        buff("armor_break", 18, 60, "enemy", condition=boosted),
                        effect("pull", "enemy", amount=1.1, condition=outer),
                        damage("magic", 55, 15, ap=.18, condition=outer)])
    _text(r, "十字过载核心", "引爆随身十字区域；高压引信会破甲并拉回外端敌人。",
          "展开单臂长5格、宽1.8格的随身十字爆区，预警1秒后造成185/230/275/320（+85%法术强度）点魔法伤害并击退。"
          "消耗「高压引信」时削减18点护甲3秒；至少3格外的敌人改为被拉向中心，追加55/70/85/100（+18%法术强度）点魔法伤害。")
    _keep(hero, ("fuse", "spark", "leap", "defuse", "overload", "anger_hurt"))


def _dragon(hero, statuses):
    hero["description"] = "在盘旋龙息与栖落重咬之间切换的双形态巨龙，切相积蓄裂晶，以长线裂隙撕开阵地。"
    ready = "dragon_crystal_ready_v6"
    _status(statuses, ready, "裂晶蓄势", "切换形态后的下一次攻击或技能命中，附加魔法伤害与裂晶。",
            duration=80, color="#D78AF0")
    # The existing form ID is also the runtime hover/form visual contract.
    _status(statuses, "dragon_grounded", "栖落相", "栖落时护甲提高18点、魔抗提高14点，移速降至325。",
            duration=72000, kind="form", stats={"armor": 18, "magic_resist": 14, "move_speed": -.004412}, color="#B486BE")
    _status(statuses, "dragon_crack", "裂晶", "裂晶咬命中时削减18点魔抗，持续3秒。",
            duration=60, kind="mark", mechanic="mark", color="#C6A1DC")
    p = _skill(hero, "crystal", trigger="trait")
    _text(p, "晶巢龙鳞", "切换形态后，强化下一次攻击或技能命中。",
          "每次切换盘旋或栖落后4秒内，下次攻击或技能命中额外造成28/40/52/64（+18%法术强度）点魔法伤害，并施加3秒「裂晶」。")
    helper = _skill(hero, "crystal_followup", trigger="offensive_hit", condition=_has(ready), hostileTrigger=True,
                    effects=[effect("remove_buff", key=ready), damage("magic", 28, 12, ap=.18),
                             buff("dragon_crack", duration=60, target="enemy")])
    _text(helper, "裂晶余震", "切相后的下一次命中附加魔伤与裂晶。", "命中后消耗裂晶蓄势；伤害随被动阶数成长。")
    hero["earlyOffensiveHit"] = True
    q = _skill(hero, "breath", cooldown=8, cost=13, input="aimed",
               area=dict(shape="sphere", anchor="ground", radius=3, range=13, delay=0,
                         every=10, duration=40, hit="repeat", outline="#C687EE"),
               channel=dict(durationTicks=40, intervalTicks=10, interruptible=True, interruptOnDamage=False),
               effects=[damage("magic", 38, 10, ap=.18), buff("slow", .20, 12, "enemy"),
                        buff("dragon_crack", duration=60, target="enemy")])
    _text(q, "龙息", "盘旋时引导龙息，持续伤害、减速并留下裂晶。",
          "在13格内选定半径3格区域，引导2秒，每0.5秒造成38/48/58/68（+18%法术强度）点魔法伤害、20%减速，并施加3秒「裂晶」。")
    bite = _skill(hero, "landed_jaws", trigger="variant", cooldown=4.5, cost=8, activationBuff="dragon_grounded", input="aimed",
                  area=dict(shape="cone", anchor="fixed", originHeight=1.45, length=4, angle=85,
                            radius=1.3, outline="#C687EE"),
                  effects=[damage("physical", 108, 24, ad=.65),
                           buff("mr_break", 18, 60, "enemy", condition=_has("dragon_crack", "target"), requireHit=True)])
    _text(bite, "裂晶咬", "栖落时重咬前方；命中裂晶目标削减魔抗。",
          "撕咬前方长4格的扇形区域，造成108/132/156/180（+65%攻击力）点物理伤害。命中带有「裂晶」的目标时，削减18点魔抗3秒。")
    w = _skill(hero, "sweep", cooldown=8.5, cost=10, input="aimed", movementRangeScale=1,
               effects=[buff("cc_immune", duration=9), effect("dash", amount=4.5 / 4.8)])
    _text(w, "掠空", "盘旋时免控向前突进。", "振翼向前突进最多4.5格，突进期间免疫控制。")
    wind = _skill(hero, "seam", trigger="variant", cooldown=8.5, cost=10,
                  activationBuff="dragon_grounded", input="instant_area",
                  area=dict(shape="sphere", anchor="fixed", radius=4.2, outline="#C687EE"),
                  effects=[damage("magic", 75, 23, ap=.38), effect("knockback", "enemy", amount=1.1, radial=True)])
    _text(wind, "震巢翼风", "栖落时以翼风震伤并击退近敌。", "震击周围4.2格，造成75/98/121/144（+38%法术强度）点魔法伤害并强力击退。")
    e = _skill(hero, "glide", cooldown=7, input="instant_buff",
               effects=[effect("toggle_buff", key="dragon_grounded", oncePerCast=True), buff(ready, duration=80)])
    _text(e, "栖落切换", "自由切换盘旋与栖落，不提供免费护盾。", "切换盘旋或栖落形态。栖落时护甲提高18点、魔抗提高14点、移速降至325；不提供白盾。切相后获得4秒裂晶蓄势。")
    r = _skill(hero, "cloud", cooldown=18, cost=21, input="aimed", startBuff=dict(key="cc_immune", duration=9),
               drag=dict(startRange=13, maxLength=13),
               area=dict(shape="line", anchor="ground", range=13, length=13, width=1.4, radius=.7,
                         height=3, delay=10, duration=50, every=10, hit="repeat", maxTargets=16, outline="#C687EE"),
               effects=[damage("magic", 82, 26, ap=.45), buff("exposed", .15, 40, "enemy")])
    _text(r, "终界大裂隙", "短暂免控后拖出直线裂隙，持续造成魔伤与易伤。",
          "立刻获得0.45秒免控，在13格内拖出长13格、宽1.4格的裂隙。预警0.5秒后持续2秒，每0.5秒造成82/108/134/160"
          "（+45%法术强度）点魔法伤害，并施加15%易伤。")
    _keep(hero, ("crystal", "breath", "landed_jaws", "sweep", "seam", "glide", "cloud", "crystal_followup"))


def _wither(hero, statuses):
    hero["description"] = "以凋零持续侵蚀和回血的三首法坦，骨盾提供一次法术格挡，合唱期间魂颅三首齐射，终曲震爆近敌。"
    chorus = "wither_chorus_050"
    _status(statuses, chorus, "三首合唱", "法术强度提高55点，免疫减速，Q切换为三首魂颅。",
            duration=120, kind="form", mechanic="slow_immune", stats={"ability_power": 55}, color="#9D91AD")
    hero["periodicHealing"] = dict(mechanic="wither", fraction=.20, range=10)
    p = _skill(hero, "armor", trigger="trait")
    _text(p, "凋零蚀魂", "技能挂凋零；附近敌人的凋零实际伤害为自己回血。",
          "技能命中为目标施加3秒「凋零」，持续扣除生命。10格内敌人承受你施加的凋零伤害时，你回复实际生命伤害的20%。")
    def blight():
        return buff("wither", duration=60, target="enemy", condition=_not(_has("break_passive")))
    q = _skill(hero, "skull", cooldown=4.5, cost=9, input="aimed",
               area=dict(shape="sphere", anchor="projectile", originHeight=1.5, radius=.85,
                         speed=.6, duration=21, every=1, outline="#A1B6C5",
                         projectile=dict(blockByActors=True, blockByWalls=True, hitPlayers=True,
                                         hitMobs=True, penetration=2, falloff=.7)),
               effects=[damage("magic", 72, 22, ap=.45), blight()])
    _text(q, "凋亡黑颅", "单发穿透魂颅；合唱期间切换为三首连锁齐射。",
          "发射单发黑颅，造成72/94/116/138（+45%法术强度）点魔法伤害并附加3秒凋零。可再穿透2名敌人，每次穿透后伤害保留70%。"
          "「三首合唱」期间切换为三颗可在最多3名敌人间连锁弹射的魂颅。")
    # Agreed v8 contract: three independent primary projectile zones. Each
    # impact then invokes the existing instantaneous three-target chain.
    chain = effect("chain_damage", "enemy", key="magic", amount=72, perRank=22, apRatio=.45,
                   chainBuffs=[dict(key="wither", amount=0, duration=60)])
    variant = _skill(hero, "chorus_skull", trigger="variant", cooldown=4.5, cost=9, input="aimed",
                     activationBuff=chorus,
                     area=dict(shape="sphere", anchor="projectile", originHeight=1.5, radius=.85,
                               speed=.6, duration=21, every=1, outline="#A1B6C5",
                               projectile=dict(blockByActors=True, blockByWalls=True, hitPlayers=True,
                                               hitMobs=True, penetration=0, falloff=1, volleyCount=3)),
                     effects=[chain])
    _text(variant, "三首魂颅", "合唱期间三首齐射，魂颅连锁最多3名敌人。",
          "三首各射出一颗魂颅，每颗对最多3名敌人造成72/94/116/138（+45%法术强度）点魔法伤害，并附加3秒凋零。")
    w = _skill(hero, "brand", cooldown=9, cost=12, input="aimed", targetRange=10,
               effects=[damage("magic", 90, 26, ap=.48),
                        buff("silence", duration=20, target="enemy", condition=_has("wither", "target"), requireHit=True), blight()])
    _text(w, "摄魂禁言", "侵蚀单体；已有凋零的敌人还会被沉默。",
          "对10格内目标造成90/116/142/168（+48%法术强度）点魔法伤害。目标原先带有凋零时，额外沉默1秒。")
    e = _skill(hero, "ward", cooldown=11, cost=12, input="instant_buff",
               effects=[shield("universal", 95, 60, perRank=25, apRatio=.25), shield("spell", 0, 60, stacks=1)])
    _text(e, "焦黑骨盾", "召来六面骨盾，获得白盾与一次法术格挡。",
          "六面焦黑骷髅骨盾环绕公转，获得95/120/145/170（+25%法术强度）点白盾，并获得1次法术格挡，持续3秒。")
    r = _skill(hero, "storm", cooldown=20, cost=20, input="instant_buff",
               startBuff=dict(key=chorus, duration=120),
               area=dict(shape="sphere", anchor="follow", radius=4, delay=120, duration=121,
                         every=1, hit="once", outline="#A1B6C5"),
               effects=[damage("magic", 110, 35, ap=.55), effect("knockback", "enemy", amount=.9, radial=True), blight()])
    _text(r, "三首葬魂曲", "开启三首合唱；持续结束时震爆周围敌人。",
          "进入6秒「三首合唱」，法术强度提高55点，免疫减速，Q升级为三首齐射；双侧副首离体悬浮。"
          "持续结束时震爆周围4格，造成110/145/180/215（+55%法术强度）点魔法伤害并击退。")
    _keep(hero, ("armor", "skull", "chorus_skull", "brand", "ward", "storm"))


def _elder(hero, statuses):
    hero["description"] = "用可拆海晶墙与缴械死光限制敌人的硬辅，以团队免控黑盾护佑友军，并以深海漩涡聚敌治疗。"
    p = _skill(hero, "spines", trigger="hurt", cooldown=5, hostileTrigger=True,
               effects=[damage("magic", 38, 10, ap=.20), buff("weaken", .15, 30, "enemy")])
    _text(p, "海晶棘", "受击弹棘反伤，并短暂虚弱攻击者。",
          "受到敌方攻击时，12根橙棘弹出，反击38/48/58/68（+20%法术强度）点魔法伤害，并施加15%虚弱1.5秒。每5秒可触发一次。")
    q = _skill(hero, "ray", cooldown=7.5, cost=10, input="aimed",
               area=dict(shape="sphere", anchor="lock", lockedTargetOnly=True, radius=1.1, range=12,
                         delay=10, duration=41, every=10, hit="repeat", outline="#77DFCB"),
               channel=dict(durationTicks=40, intervalTicks=10, interruptible=True, interruptOnDamage=False),
               effects=[damage("magic", 65, 20, ap=.42), buff("disarm", duration=18, target="enemy"),
                        buff("attack_slow", .30, 50, "enemy")])
    _text(q, "深渊凝视", "锁定敌人引导射线，逐轮伤害、缴械并降低攻速。",
          "锁定12格内目标，引导2秒。预警0.5秒后每0.5秒一轮，每轮造成65/85/105/125（+42%法术强度）点魔法伤害，"
          "缴械0.9秒，并使攻速降低30%。")
    w = _skill(hero, "reef", cooldown=13, cost=15, input="aimed",
               effects=[effect("terrain", key="prismarine", duration=80)])
    _text(w, "神殿升礁", "升起可拆海晶石墙，阻挡双方通行与弹道。",
          "在前方升起持续4秒的可拆海晶石墙，阻挡敌我通行与弹道；不提供白盾或加速。")
    e = _skill(hero, "warding_tide", cooldown=12, cost=15, input="instant_buff",
               area=dict(shape="sphere", anchor="fixed", radius=5, outline="#77DFCB"),
               effects=[effect("cleanse", key="soft"), effect("cleanse", "ally", key="soft"),
                        shield("black", 150, 80), shield("black", 150, 80, "ally")])
    _text(e, "潮甲护佑", "净化自己与附近友军的软控，赋予免控黑盾。",
          "净化自身及5格内友军的软控制，各获得150点免控黑盾，持续4秒。黑盾阻止新的控制；不附加白盾或韧性。")
    r = _skill(hero, "sanctum", cooldown=22, cost=24, input="aimed",
               area=dict(shape="sphere", anchor="ground", radius=4, range=13, delay=0,
                         every=20, duration=51, hit="repeat", outline="#77DFCB"),
               effects=[damage("magic", 34, 12, ap=.18), effect("pull", "enemy", amount=.5),
                        buff("fear", duration=28, target="enemy"),
                        effect("heal", "ally", amount=48, perRank=14, apRatio=.22)])
    _text(r, "深海大潮眼", "展开深海漩涡，分轮聚敌、伤害与恐惧，并治疗友军。",
          "在13格内展开半径4格、持续2.55秒的深海漩涡，每1秒结算一轮：向中心拉拢敌人，造成34/46/58/70"
          "（+18%法术强度）点魔法伤害并恐惧1.4秒；每轮治疗友军48/62/76/90（+22%法术强度）点生命。")
    _keep(hero, ("spines", "ray", "reef", "warding_tide", "sanctum"))


def update(catalog):
    """Apply only this group's v8 mechanics to the supplied catalog in memory."""
    heroes, statuses = catalog["professions"], catalog["buffs"]
    for key, author in (("skeleton", _skeleton), ("zombie", _zombie), ("creeper", _creeper),
                        ("ender_dragon", _dragon), ("wither", _wither), ("elder_guardian", _elder)):
        author(heroes[key], statuses)
    return catalog
