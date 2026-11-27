"""Port three more v6 combat kits without changing saved skill identifiers."""

from roster_v5 import effect, shield
from v6_second_batch import buff, damage, describe, has, recover_cooldown


def ghast(hero):
    hero["description"] = "靠远距离火球争夺阵地的炮手。泪弹可以被拍返，假弹则会炸到企图拍返的人。"
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("return_to_sender", "tear", "feint", "updraft", "salvo"))
    passive.update(hostileTrigger=True, effects=[effect("resource", amount=3)])
    skills["cry_guard"]["hostileTrigger"] = True
    describe(passive, "还泪", "普攻回蓝，火球命中远处敌人额外回蓝。被近身攻击时获得魔法紫盾。",
             "普攻命中时回复3点法力，每1秒可触发一次。未被拍返的泣弹或魂火命中距发射点至少10格的敌人时回复8点法力，每颗火球至多一次。"
             "受到4格内敌人攻击时获得75点魔法紫盾，持续2秒，每10秒可触发一次。被反弹火球打中会眩晕。")
    q["effects"] = [
        effect("object", key="tear", amount=58, perRank=16, apRatio=.62,
               object=dict(range=24, radius=2.6, hitCooldownSkill="updraft", hitCooldownSeconds=2,
                           hitResource=8, hitResourceMinRange=10)),
    ]
    describe(q, "悲恸泣弹", "发射可被拍返的超远火球。爆炸引燃敌人并缩短幽烟虚行冷却。",
             "向前发射最远24格的泪弹，撞击后对半径2.6格内的敌人造成58/74/90/106（+62%法术强度）点魔法伤害，"
             "并引燃2秒。未被拍返的泪弹命中时缩短「幽烟虚行」剩余冷却2秒。最多储存2次，每9秒回复1次。")
    w["effects"][0]["perRank"] = 12
    describe(w, "空哭诱饵", "投出虚泪并留下假身。敌人试图拍返假弹时，假弹会当场爆开。",
             "向前投出最远18格的虚泪。正常爆炸造成42/54/66/78（+45%法术强度）点魔法伤害的40%，减速20%持续1秒。"
             "若被敌人拍返，假弹在对方身边爆开，改为造成全额伤害、致盲1.2秒并减速35%持续1.2秒。"
             "留下有40点生命的可攻击假身，持续4秒。")
    e["effects"][1].update(amount=64, perRank=18)
    e["effects"][2]["duration"] = 40
    describe(e, "幽烟虚行", "升起白烟并获得护盾。短暂进入免疫物理伤害的虚无状态。",
             "向上浮起，获得缓降和64/82/100/118（+25%法术强度）点白盾，白盾持续3秒。"
             "进入虚无2秒，免疫物理伤害，期间无法普攻且承受的魔法伤害提高35%。4秒内可施放两次。")
    r.update(cost=28, healthCost=60)
    r["area"].update(radius=4, delay=15)
    r["effects"] = [
        effect("object", key="salvo", amount=55, perRank=15, apRatio=.42,
               object=dict(range=24, radius=2.2, windup=0, hitResource=8, hitResourceMinRange=10)),
        buff("fear", duration=16, target="enemy", firstPulse=True),
    ]
    describe(r, "三声长恸", "先恐惧贴身敌人，随后连续发射三轮远程魂火。引导可被受击和硬控打断。",
             "支付60点生命，对自身4格内敌人施加0.8秒恐惧。引导3秒，首发预警0.75秒，之后每1秒发射一轮魂火。"
             "魂火最远飞24格，爆炸对半径2.2格内的敌人造成55/70/85/100（+42%法术强度）点魔法伤害并引燃2秒。魂火可被拍返。")


def wither_skeleton(hero):
    hero["description"] = "用凋零压制回复的剑客。精准退步格挡后反斩，最后以丧钟终结残血目标。"
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("soot", "edge", "sidestep", "scabbard", "sentence"))
    passive["hostileTrigger"] = True
    passive["effects"][2]["amount"] = 35
    describe(passive, "蚀骨凋刃", "普攻附加凋零与重伤。攻击低血量敌人获得护盾，击杀缩短自身技能冷却。",
             "每1.5秒一次，普攻附加凋零和40%重伤，均持续3秒。目标生命低于55%时，自身额外获得35点白盾2秒。"
             "击杀敌人后缩短全部技能剩余冷却35%。")
    skills["execution_refund"]["hostileTrigger"] = True
    q["effects"][0].update(amount=68, scaling=dict(ownerMissingHealth=.10))
    describe(q, "月轮斩", "以生命为代价挥出环状剑轮。自身生命越低，伤害越高，并削减敌方护甲。",
             "支付35点生命，预警0.35秒后对内圈半径1.5格、外圈半径3.5格之间的敌人造成68/86/104/122"
             "（+55%攻击力，+10%自身已损生命）点物理伤害，削减16点护甲3秒。")
    w.update(cooldown=8, effects=[
        effect("recoil", amount=2.4 / 4.8),
        shield("physical", 120, 15, perRank=20, shieldKey="charcoal_parry"),
    ])
    skills["parry_counter"] = dict(
        name="收剑反斩", summary="格挡盾吸收敌方伤害时立即反击。",
        description="反斩前方3.5格，造成55/72/89/106（+40%攻击力）点物理伤害，敌人减速35%，自己加速25%，均持续1.2秒。",
        slot=0, maxRank=4, trigger="shield_absorbed", triggerSource="charcoal_parry", learnedRankSlot=2, cooldown=.75,
        area=dict(shape="cone", anchor="fixed", length=3.5, radius=1, angle=80, originHeight=.9, duration=1, outline="#A7866D"),
        effects=[damage("physical", 55, 17, ad=.40), buff("slow", .35, 24, "enemy"), buff("haste", .25, 24)])
    describe(w, "收剑格挡", "退步架剑。格挡盾吸收敌人造成的物理伤害时，立即反斩并提速。",
             "向后撤步最多2.4格，获得120/140/160/180点物理橙盾，持续0.75秒。受敌方物理伤害被本盾吸收时，"
             "反斩前方3.5格，造成55/72/89/106（+40%攻击力）点物理伤害，敌人减速35%，自己加速25%，均持续1.2秒。")
    e.update(input="aimed", area=dict(shape="sphere", anchor="fixed", radius=2.6, delay=7, duration=8, outline="#8C7998"),
             travel=dict(impact="landing", distance=3, ticks=7, arc=.20),
             effects=[damage("physical", 44, 14, ad=.30), buff("damage_boost", .15, 40),
                      recover_cooldown("edge", 1.5) | {"condition": has("wither")}])
    describe(e, "烬刃突刺", "向前突进并横扫落点，随后提高伤害。砍中被凋零的目标时缩短月轮斩冷却。",
             "向前突进最多3格，横扫落点2.6格内的敌人，造成44/58/72/86（+30%攻击力）点物理伤害。提高自身伤害15%持续2秒。"
             "命中带有凋零的敌人时，缩短「月轮斩」剩余冷却1.5秒。")
    r["area"]["lockedTargetOnly"] = True
    r["effects"] = [
        damage("physical", 105, 25, ad=.60), buff("grievous", .50, 60, "enemy"),
        damage("magic", 38, 12, condition=dict(type="health_below", subject="target", value=.40)),
        effect("execute", "enemy", key="true", amount=65, threshold=.16, ignoreShield=True, exclusiveThreshold=True),
    ]
    describe(r, "丧钟大裁决", "落剑重伤锁定目标，斩杀濒死目标；未达斩杀阈值时追加真实伤害。",
             "锁定9格内单个敌人，预警0.6秒后造成105/130/155/180（+60%攻击力）点物理伤害和50%重伤3秒。"
             "目标生命低于40%时附加38/50/62/74点魔法伤害。最后检查生命，低于16%时无视护盾斩杀，否则造成65点真实伤害。")


def zombified_piglin(hero):
    hero["description"] = "被攻击后标记仇敌的复仇战士。用金链拽回仇敌，让双段利刃和守卫围攻。"
    skills = hero["skills"]
    grudge = "zombified_piglin_grudge"
    marked = has(grudge)
    passive, q, w, e, r = (skills[key] for key in ("feud", "sword", "rally", "drag", "warrant"))
    passive.update(hostileTrigger=True, effects=[buff(grudge, duration=100, target="enemy"),
                  buff("haste", .22, 50), buff("attack_haste", .25, 50)])
    skills["feud_return"]["hostileTrigger"] = True
    describe(passive, "血仇", "受击时标记攻击者并提高速度，守卫优先追杀仇敌。击杀缩短自身技能冷却。",
             "受到敌人伤害时，给攻击者施加「金剑寻仇」5秒，自己移速提高22%、攻速提高25%，均持续2.5秒。每4秒可触发一次。"
             "击杀敌人后缩短全部技能剩余冷却30%。")
    q["effects"][0].update(amount=40, perRank=10)
    q["effects"][1].update(amount=55, perRank=17, adRatio=.48)
    q["effects"][2].update(amount=14, duration=50)
    describe(q, "讨债金斩", "挥斩前方敌人，标记中的仇敌会受到额外伤害和破甲。",
             "斩向前方长3.6格、夹角80°的扇形，造成55/72/89/106（+48%攻击力）点物理伤害。"
             "对带有「金剑寻仇」的敌人额外造成40/50/60/70点物理伤害，并削减14点护甲2.5秒。4秒内可施放两次。")
    w["area"]["radius"] = 4.5
    w["effects"] = [
        buff("taunt", duration=14, target="enemy"), buff(grudge, duration=80, target="enemy"),
        shield("universal", 85, 50, perRank=20), buff("zombified_piglin_march", duration=60),
    ]
    describe(w, "红眼怒吼", "嘲讽并标记周围敌人，为自己附上白盾并提速。",
             "嘲讽周围4.5格内敌人0.7秒，同时标记「金剑寻仇」4秒。自身获得85/105/125/145点白盾2.5秒与「同群追击」3秒。")
    e.update(targetRange=10, effects=[
        effect("pull", "enemy", amount=.6, perRank=.10), buff("grounded", .35, 24, "enemy"),
        effect("cooldown", key="sword", seconds=2, recipient="self"),
    ])
    describe(e, "索命金链", "拉回被标记的仇敌，使敌人残废并缩短讨债金斩冷却。",
             "锁定10格内带有「金剑寻仇」的敌人，拉向自己，使其残废1.2秒。期间无法突进或闪现，移速降低35%。"
             "缩短「讨债金斩」剩余冷却2秒。")
    r["effects"][0].update(amount=22, perRank=6)
    r["effects"][1].update(amount=26, perRank=8, adRatio=.16)
    r["effects"][2]["duration"] = 80
    r["effects"][3]["amount"] = .25
    r["effects"][4].update(amount=.25, duration=20)
    r["effects"][5]["summon"].update(health=125, damage=26, targetPriorityBuff=grudge)
    describe(r, "怒群踏营", "展开随身复仇阵，攻击敌人并刷新标记，召唤两名守卫袭击仇敌。",
             "在周围4格展开战阵，持续2.55秒，每1秒对敌人造成26/34/42/50（+16%攻击力）点物理伤害。"
             "对原本被标记的敌人额外造成22/28/34/40点魔法伤害。每轮刷新「金剑寻仇」4秒、减速25%持续0.6秒，自己获得25%攻速1秒。"
             "召唤两名守卫，优先攻击仇敌，各有125点生命，每1秒可造成26点伤害，持续9秒。")


def update(catalog):
    heroes = catalog["professions"]
    ghast(heroes["ghast"])
    wither_skeleton(heroes["wither_skeleton"])
    zombified_piglin(heroes["zombified_piglin"])
