"""Apply the v6 Killer Rabbit skill rules to a Fabric catalog."""

from roster_v5 import effect, shield


def set_copy(skill, name, summary, description):
    skill.update(name=name, summary=summary, description=description)


def update(catalog):
    hero = catalog["professions"]["killer_rabbit"]
    hero["description"] = "杀人兔用飞跃撕开伤口，借噬喉攻击残血敌人。短暂的法术格挡能化解反击，击杀后可立刻再度跃咬。"
    hero["stats"]["attack_range"] = 2.6
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("belly", "roll", "nap", "sneeze", "grove"))
    mark = "killer_rabbit_laceration_v6"
    catalog["buffs"][mark] = dict(name="裂口", description="杀人兔的「噬喉」可消耗裂口获得额外伤害，并对目标施加重伤。",
                                  kind="debuff", mechanic="none", duration=80, stats={}, color="#CD4659", icon="RED_DYE")

    passive.update(hostileTrigger=True,
                   effects=[effect("cooldown", key="roll", refillCharge=True),
                            effect("heal", amount=90, perRank=18), effect("buff", key="haste", amount=.25, duration=30)])
    set_copy(passive, "嗜血续跳", "击杀回复生命、提高移速并立即补充一次跃咬。",
             "击杀敌人时补充一次「跃咬」充能，恢复90/108/126/144点生命，并提高25%移速，持续1.5秒。")

    q.update(travel=dict(impact="landing", distance=3, arc=.42, ticks=6),
             effects=[effect("damage", "enemy", key="physical", amount=44, perRank=10, adRatio=.38),
                      effect("buff", "enemy", key="slow", amount=.25, duration=20),
                      effect("buff", "enemy", key=mark, duration=80),
                      effect("buff", key="haste", amount=.15, duration=20)])
    q["area"].update(radius=2.3, delay=6, duration=7)
    q["charges"].update(max=2, rechargeSeconds=6)
    set_copy(q, "跃咬", "突进后撕咬落点附近敌人，使他们减速并留下裂口。",
             "向前突进最多3格，落地后提高15%移速，持续1秒。落点半径2.3格内的敌人受到44/54/64/74（+38%攻击力）点物理伤害，"
             "减速25%持续1秒，并留下4秒「裂口」。最多储存2次充能，每6秒回复1次。")

    marked = dict(type="buff", key=mark, subject="target", value=1)
    w.update(cooldown=8, targetRange=2.6, effects=[
        effect("damage", "enemy", key="physical", amount=78, perRank=24, adRatio=.40,
               scaling=dict(targetMissingHealth=.10), condition=dict(type="not", children=[marked])),
        effect("damage", "enemy", key="physical", amount=78, perRank=24, adRatio=.40,
               scaling=dict(targetMissingHealth=.16), condition=marked),
        effect("buff", "enemy", key="grievous", amount=.40, duration=60, condition=marked),
        effect("remove_buff", "enemy", key=mark, condition=marked),
    ])
    set_copy(w, "噬喉", "咬住近处敌人，按其已损生命追加伤害。消耗裂口时增伤并附加重伤。",
             "咬住2.6格内的敌人，造成78/102/126/150（+40%攻击力，+10%目标已损生命）点物理伤害。"
             "消耗目标的「裂口」时，已损生命加成提高至16%，目标受到40%重伤，持续3秒。")

    e.update(cooldown=9, effects=[shield("spell", amount=0, duration=15, stacks=1),
                                 effect("recoil", amount=2/3)])
    set_copy(e, "脱刃步", "后退并获得一次短暂的法术格挡。",
             "立即获得一次法术格挡，持续0.75秒。向后退最多3.2格，地形会缩短撤退距离。")

    r.update(cooldown=18, effects=[effect("execute", "enemy", key="true", threshold=.18,
                                         exclusiveThreshold=True, ignoreShield=True,
                                         amount=105, perRank=30, adRatio=.40)])
    r["area"].update(length=3.2, radius=3.2, angle=65)
    set_copy(r, "赤瞳断头斩", "挥出裂齿，处决低血量敌人。其他目标受到真实伤害。",
             "攻击正前方长3.2格、夹角65°的扇形区域。生命低于18%的敌人会被直接斩杀，处决无视容量护盾。"
             "其他目标受到105/135/165/195（+40%攻击力）点真实伤害。")
