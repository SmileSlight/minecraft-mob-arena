"""Apply the v9 role-B rules in memory; no files or resources are generated here.

Skill IDs, slots and progression gates belong to saved profiles and remain stable.
The v9 block is consumed by V9RoleBRuntime/ArenaSkills, while chargeGeometry is
shared by the server hit geometry and the client preview.
"""

from copy import deepcopy


HEROES = ("slime", "magma_cube", "mutant_zombie", "skeleton_horse_rider",
          "panda", "phantom", "killer_rabbit")
SLIME_Q = "slime_bank_shot_knockback_v9"
_PRESENTATION = {"slot", "trigger", "input", "maxRank", "requiredLevel", "levelStep",
                 "presentation", "visual", "clientFx", "sounds", "icon", "hidden", "castTiming"}


def _replace(skills, key, **rules):
    prior = skills[key]
    row = {name: deepcopy(value) for name, value in prior.items() if name in _PRESENTATION}
    row.update(rules)
    skills[key] = row
    return row


def _damage(amount, step, ap=0, ad=0, kind="physical"):
    return dict(type="damage", target="enemy", key=kind, amount=amount, perRank=step,
                apRatio=ap, adRatio=ad)


def _buff(key, amount=0, duration=0, target="enemy", **fields):
    return dict(type="buff", target=target, key=key, amount=amount, duration=duration, **fields)


def _slime(hero, statuses):
    skills = hero["skills"]
    statuses[SLIME_Q] = dict(name="弹性重击", description="普通攻击命中后将目标向远离自己的方向击退。控制免疫可阻止这次位移。",
                            kind="buff", mechanic="none", duration=80, maxStacks=1,
                            stats={}, color="#84CF8A", icon="SLIME_BALL")
    _replace(skills, "bank_shot", name="弹性重击", summary="一段时间内，普通攻击会将命中的敌人击退。",
             description="使接下来4秒的普通攻击附带击退。每次普攻真实命中后，将敌人向远离自己的方向推开；地形与控制免疫可阻止位移。",
             input="instant_buff", cooldown=6, cost=0, interval=20,
             effects=[_buff(SLIME_Q, .45, 80, "self")],
             v9=dict(basicKnockback=dict(status=SLIME_Q, power=.45)))
    skills["body_slam"]["summary"] = "跃向选定落点，以身体重砸地面并击飞近敌。"
    skills["body_slam"]["description"] = (
        "跃向8格内的选定落点，落地时压扁身体后弹起，造成85/112/139/166/193（+50%法术强度）点魔法伤害，"
        "并将敌人击飞0.65秒。落地留下可拾取的凝胶；外观伸缩不会改变命中半径。")
    pad = skills["springboard"]
    pad["summary"] = "放置弹垫，让接触者沿自己的移动方向弹出。"
    pad["description"] = "在8格内放置持续5秒的弹垫。接触者沿接触前的水平移动方向弹出，静止时沿其面向弹出；每个单位每1.5秒最多触发一次，潜行可避免触发。墙壁会缩短弹出距离。"
    for effect in pad["effects"]:
        if effect.get("type") == "object" and effect.get("key") == "pad":
            effect.setdefault("object", {}).update(direction="movement", bounceDistance=4.2,
                                                    bounceTicks=12, bounceArc=.85)
    _replace(skills, "quiver", name="五裂坠击", summary="选点重砸后分为五团凝胶，依次砸击附近五个落点；重复命中追加重压。",
             description="跃向8格内、半径3.2格的落点，造成55/72/89/106/123（+35%法术强度）点魔法伤害。"
                         "落地后分出五团凝胶，依次砸向附近五个半径1.7格的小圆，每团造成主砸50%的伤害。"
                         "同一敌人被本次施法的不同落圈命中至少两次时，额外受到20/28/36/44/52（+15%法术强度）点魔法伤害，"
                         "并减速40%，持续1.5秒；额外重压每次施法对每名敌人只触发一次。",
             input="aimed", cooldown=18, cost=0, interval=20,
             area=dict(shape="sphere", anchor="ground", range=8, radius=3.2,
                       delay=0, duration=1, every=1, hit="once", outline="#84CF8A"),
             effects=[_damage(55, 17, ap=.35, kind="magic")],
             v9=dict(splitSlam=dict(jumpTicks=10, jumpArc=1.25, count=5, spreadRadius=2.4,
                                   fragmentRadius=1.7, firstDelayTicks=5, intervalTicks=2,
                                   fragmentMultiplier=.5, bonus=_damage(20, 8, ap=.15, kind="magic"),
                                   repeatDebuff=_buff("slow", .4, 30))))
    skills["quiver_fragment"] = dict(name="五裂坠击·凝胶分体", summary="分体落圈，命中伤害为主砸的一半。",
                                    description="五裂坠击的分体落点；与主砸共享重复命中计次，不会再次驱动玩家跳跃动作。",
                                    trigger="linked_area", slot=0, hidden=True, maxRank=5,
                                    requiredLevel=1, levelStep=1, cooldown=0, cost=0, interval=20,
                                    v9=dict(visualFlight=dict(arc=.9)),
                                    effects=[_damage(27.5, 8.5, ap=.175, kind="magic")],
                                    area=dict(shape="sphere", anchor="fixed", radius=1.7,
                                              delay=0, duration=2, every=1, hit="once", outline="#84CF8A"))


def _mutant(hero):
    hero["description"] = "耗血施法积累狂化的双足巨坦，以抛石控制远敌，再连续选择落点跳起重砸。"
    _replace(hero["skills"], "carrion", name="三连撼地狂砸", summary="连续跳起重砸三次，期间可选择下一落点；不重新选点则在原地再砸。",
             description="连续进行三次跳跃重砸，每次落地后停顿0.3秒再起跳。初次施放选择8格内的落点，"
                         "后续施法输入只更新下一次跳跃落点，不会立即打断或重播当前动作；不重新选点时，在当前落点再次起跳重砸。"
                         "每次落地震击半径2.6格，造成115/148/181/214/247（+70%攻击力）点物理伤害、35%减速和0.85秒恐惧。"
                         "每次起跳获得0.5秒控制免疫；硬控制可在免疫结束后打断后续连跳。",
             input="aimed", cooldown=19, cost=0, interval=20,
             area=dict(shape="sphere", anchor="ground", range=8, radius=2.6,
                       delay=0, duration=1, every=1, hit="once", outline="#D7AD65"),
             effects=[_damage(115, 33, ad=.7), _buff("slow", .35, 24), _buff("fear", duration=17)],
             startBuff=dict(key="cc_immune", duration=10),
             v9=dict(jumpChain=dict(count=3, jumpTicks=10, jumpArc=1.3, landingPauseTicks=6)))


def _horse(hero):
    skill = hero["skills"]["sentence"]
    skill.pop("drag", None)
    skill["summary"] = "从自身向前冲锋，长按延长冲锋距离，终点挥出弧扇裁决。"
    skill["description"] = ("蓄力最多2秒，从自身位置沿直线冲锋3至15格，终点向前展开4格、110度弧扇。"
                            "冲锋路径与终点弧扇对每个敌人合计只命中一次，造成110/142/174/206/238（+38%攻击力）点真实伤害并击退。"
                            "短按会短冲；地形提前阻挡时，在实际终点展开弧扇，特效与真实行进距离一致。")
    skill["charge"] = dict(maxTicks=40, minMultiplier=1, maxMultiplier=2,
                           scaleRadius=False, scaleDamage=False)
    skill["area"].update(shape="line_fan", anchor="fixed", length=3, width=1.8,
                         radius=.9, range=15, delay=0, duration=24,
                         endLength=4, endAngle=110,
                         chargeGeometry=dict(minLength=3, maxLength=15, minWidth=1.8, maxWidth=1.8,
                                             minTravelTicks=4, maxTravelTicks=18))
    skill["travel"].update(impact="line", ticks=4, arc=.12, finishRadius=4)
    skill["travel"].update(finishShape="cone", finishLength=4, finishAngle=110)


def _panda(hero):
    skill = hero["skills"]["roll"]
    skill["summary"] = "原地蓄力后滚向前方；蓄力越久，滚得越快、越远，命中范围越窄。"
    skill["description"] = ("蓄力最多2秒，期间不能移动或起跳，但可以转向。随蓄力增加，滚动距离从3.5格增至8格、"
                            "宽度从3格收窄至1.2格，滚动时间从0.6秒缩短至0.35秒，伤害由100%提高至180%。"
                            "命中造成50/66/82/98/114（+42%攻击力）点物理伤害并减速；蓄力超过1秒时，减速改为0.55秒击飞。")
    skill["charge"].update(maxTicks=40, minMultiplier=1, maxMultiplier=1.8,
                            scaleRadius=False, lockMovement=True, allowTurn=True)
    skill["area"].update(length=3.5, width=3, radius=1.5, duration=14,
                         chargeGeometry=dict(minLength=3.5, maxLength=8, minWidth=3, maxWidth=1.2,
                                             minTravelTicks=12, maxTravelTicks=7))
    skill["travel"].update(impact="line", ticks=12, arc=.12)


def _phantom(hero):
    skill = hero["skills"]["flyby"]
    skill["summary"] = "先以普通移速150%掠至选定起点，再沿直线切过敌人；对沉睡者追加伤害。"
    skill["description"] = ("先以普通移动速度的150%掠行至9格内选定的技能起点，再沿14×1.5格直线穿行，"
                            "造成105/135/165/195/225（+65%攻击力）点物理伤害，并减速25%、持续1秒。"
                            "对沉睡目标先追加70/95/120/145/170（+38%攻击力）点物理伤害。掠行有真实行进过程，"
                            "并非瞬移，墙壁会阻挡行进。")
    skill["travel"]["approachSpeedMultiplier"] = 1.5


def _rabbit(hero):
    hero["description"] = "依靠击杀全刷双充能跃咬续战的脆身刺客，沿选定敌人的反方向跳离，并以扇形裂齿斩杀残血敌人。"
    skill = hero["skills"]["sneeze"]
    _replace(hero["skills"], "sneeze", name="脱刃步", summary="背离选定敌人跳开，沿目标到自己的连线拉开距离。",
             description="选定9格内可见的敌人，沿该目标指向自己的直线继续远离，后跃最多3.2格。"
                         "这次跳跃不提供护盾、法术格挡或控制免疫；墙壁会缩短距离。没有有效敌方目标时不会消耗冷却。",
             input="aimed", cooldown=skill["cooldown"], cost=skill.get("cost", 0), interval=20,
             requireInitialTarget=True, targetRange=9,
             effects=[],
             v9=dict(targetRetreat=dict(distance=3.2, ticks=9, arc=.75)))


def update(catalog):
    """Mutate only assigned heroes and the role-B-exclusive new status."""
    heroes = catalog["professions"]
    _slime(heroes["slime"], catalog["buffs"])
    # Magma's authored two-hop mechanics remain; landing animation is a visual lease.
    _mutant(heroes["mutant_zombie"])
    _horse(heroes["skeleton_horse_rider"])
    _panda(heroes["panda"])
    _phantom(heroes["phantom"])
    _rabbit(heroes["killer_rabbit"])
