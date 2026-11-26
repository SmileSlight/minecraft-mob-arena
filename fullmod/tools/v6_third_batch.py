"""Apply another group of v6 combat rules without replacing hero or skill IDs."""

from roster_v5 import effect, shield
from v6_second_batch import buff, damage, describe


def silverfish(hero):
    hero["description"] = "贴近石墙潜行的资源干扰师。用虫群侦扰近敌，再以掀砖和断层切断敌方连招。"
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("hide", "gnaw", "sidetrack", "masonry", "fault"))
    stone = dict(type="surface_tag", subject="self", key="mobarena:roster/burrow")
    wall = dict(type="solid_wall_nearby", subject="self", value=1)
    sheltered = dict(type="any", children=[stone, wall])
    passive["condition"] = sheltered
    passive["effects"][0]["amount"] = 9
    passive["effects"][2]["duration"] = 50
    describe(passive, "石纹匿", "贴墙或踩石时潜行，可隐匿、加速并回能。",
             "距离实心墙体1格以内或站在石质地表时进入潜行，回复9点能量，获得20%加速2秒与潜行隐匿2.5秒。每5秒可触发一次。")
    q["cooldown"] = 5.5
    q["effects"][0].update(amount=50, perRank=16, adRatio=.40)
    q["effects"][1].update(amount=24, perRank=6, condition=sheltered)
    q["effects"][2]["duration"] = 50
    describe(q, "碎岩颚", "蓄力啃咬并抽取敌人资源，贴墙或踩石时追加魔法伤害。",
             "啃咬周围2.4格内敌人，造成50/66/82/98（+40%攻击力）点物理伤害，并施加2.5秒资源流失。"
             "在墙边或石面施放时额外造成24/30/36/42点魔法伤害。蓄力最多1.75秒，伤害和范围提高到1.7倍。")
    w["cooldown"] = 8
    w["effects"][0].update(amount=3.2 / 4.8, perRank=0)
    describe(w, "穿隙唤蠹", "向前冲刺，短暂免控并加速，唤出两只蠹虫攻击。",
             "向前突进最多3.2格，获得0.4秒免控与15%加速1.2秒。召唤两只可被击毁的蠹虫，各有70点生命，"
             "持续7秒，每1秒可造成16点伤害。")
    e["area"]["radius"] = 2.2
    e["effects"][1]["duration"] = 12
    e["effects"][2].update(amount=45, perRank=13)
    describe(e, "震砖掀", "掀起砖石拉拢并击飞敌人，自身获盾并缩短碎岩颚冷却。",
             "在8格内指定地面，预警0.4秒后将半径2.2格内的敌人拉向中心并击飞0.6秒。"
             "获得45/58/71/84点白盾2秒，缩短「碎岩颚」剩余冷却2秒。")
    r["area"].update(length=12, radius=.75, width=1.5, delay=7, duration=8)
    r["drag"]["maxLength"] = 12
    r["effects"][0].update(amount=88, perRank=24)
    r["effects"][1].update(amount=.30, duration=30)
    r["effects"][2].update(amount=10, duration=70)
    describe(r, "石隙大断层", "拖出一条断层，震伤、减速并持续消耗敌人的资源。",
             "在8格内指定起点，拖出最长12格、宽1.5格的断层。预警0.35秒后，对沿线敌人造成88/112/136/160（+48%法术强度）点魔法伤害。"
             "使敌人减速30%持续1.5秒，并在3.5秒内每秒流失10点职业资源。")


def piglin_brute(hero):
    hero["description"] = "破盾近战斗士。用重斧先破盾再重伤敌人，攒足怒气后以降低双抗换取攻速。"
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("breach", "axe", "stamp", "stride", "fervor"))
    passive["effects"][0].update(amount=45, perRank=10)
    for key in ("breach", "anger_hit", "anger_hurt", "axe_return"):
        skills[key]["hostileTrigger"] = True
    describe(passive, "裂盾刃", "普攻破盾、吸血并攒怒，高怒进入赤金狂呼。",
             "每3秒一次，普攻击破最多45/55/65/75点护盾，并获得15%吸血2秒。普攻回复14点怒气，触发这次破盾时额外回复8点。"
             "受敌方攻击时回复12点怒气。怒气达到85时，周期获得2秒「赤金狂呼」。击杀缩短「破盾巨斧」60%剩余冷却。")
    q["shieldedDamageMultiplier"] = 1.25
    q["effects"][0].update(amount=70, perRank=25)
    q["effects"][1].update(amount=60, perRank=18, adRatio=.50)
    q["effects"][3]["condition"] = dict(type="cast_resource_at_least", value=85)
    describe(q, "破盾巨斧", "先粉碎护盾再劈斩，原本有盾的目标受到更多伤害。高怒时停用敌方被动。",
             "预警0.35秒后，劈斩前方长3.8格、夹角75°的扇形。先击破最多70/95/120/145点护盾，再造成60/78/96/114（+50%攻击力）点物理伤害。"
             "原本有容量护盾的目标额外受到25%伤害。降低18点护甲3秒，施放前怒气至少85时额外破坏敌方被动2秒。4秒内可施放两次。")
    w["effects"][0].update(amount=50, perRank=14, adRatio=.28)
    describe(w, "重踏", "十字重踏限制位移，成功命中可加快蛮横强突。",
             "在8格内指定地面，预警0.35秒后震击长4格、宽1.6格的十字臂。造成50/64/78/92（+28%攻击力）点物理伤害，"
             "并使敌人残废1.2秒。命中缩短「蛮横强突」冷却1.5秒，4秒内可施放两次。")
    e["effects"] = [effect("cleanse", key="control"), buff("haste", .25, 32), shield("physical", 135, 50, perRank=20)]
    describe(e, "蛮横强突", "净化可解除的控制并加速，以物理橙盾保护自己。",
             "净化可解除的控制，移速提高25%，持续1.6秒。获得135/155/175/195点物理橙盾，持续2.5秒。")
    r["cooldown"] = 18
    r["area"]["radius"] = 3.2
    r["effects"][3]["amount"] = .20
    r["effects"][4].update(amount=80, perRank=22, adRatio=.45)
    describe(r, "赤金狂战嚎", "震伤周围敌人并进入狂战，获得免控、魔免和吸血。",
             "对3.2格内敌人造成80/102/124/146（+45%攻击力）点物理伤害。获得赤金狂呼、免疫控制、"
             "魔法免疫和20%吸血，均持续4秒。")


def phantom(hero):
    hero["description"] = "以短距滑掠寻找空袭角度。催眠敌人后划定航道，靠破梦斩击和僚机追杀残血。"
    hero["earlyOffensiveHit"] = True
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("nightfall", "climb", "dive", "bank", "flyby"))
    passive.update(trigger="offensive_hit", hostileTrigger=True)
    passive["condition"]["value"] = .5
    passive["effects"][0]["amount"] = 8
    passive["effects"][3].update(amount=.18, duration=30)
    describe(passive, "猎夜瞳", "普攻或技能命中半血以下的敌人时回能并强化自己，显露目标。",
             "普攻或主动技能命中的敌人生命低于50%时，回复8点能量，提高18%伤害1.5秒，"
             "获得夜视与缓降并显露目标3秒。每4秒可触发一次。")

    q["charges"]["rechargeSeconds"] = 8.5
    q["effects"] = []
    q.update(startBuff=dict(key="haste", amount=.22, duration=24),
             area=dict(shape="sphere", anchor="fixed", radius=.7, delay=8, duration=9, outline="#657ED3"),
             travel=dict(impact="landing", distance=3.4, ticks=8, arc=1.05))
    describe(q, "掠翼升", "振翼掠过矮障并提速，最多储存两次。",
             "振翼向前移动最多3.4格，可越过低矮障碍，移速提高22%，持续1.2秒。最多储存2次，每8.5秒回复一次。")
    w["area"].update(delay=9, duration=10)
    w["effects"][0].update(amount=64, perRank=18, adRatio=.48)
    describe(w, "俯冲", "朝指定地点发动两轮空袭，显露和减速敌人。命中加快催眠翼尘。",
             "在11格内指定落区，预警0.45秒后，对半径2.2格内敌人造成64/82/100/118（+48%攻击力）点物理伤害。"
             "显露目标3秒，并减速25%持续1秒。命中缩短「催眠翼尘」冷却2秒，4秒内可施放两次。")

    e.update(cooldown=10, effects=[
        buff("sleep", duration=32, target="enemy"), effect("function", key="mobarena:skills/roster/phantom/bank"),
        effect("summon", key="minecraft:phantom", count=1, duration=100, oncePerCast=True,
               summon=dict(behavior="decoy", health=40, damage=0, range=12, intervalTicks=20, atCaster=True)),
    ])
    e["area"].update(radius=2.2, delay=11, duration=12)
    describe(e, "催眠翼尘", "让目标区域的敌人睡眠，同时获得缓降并在身边留下幻翼假身。",
             "在10格内指定半径2.2格的区域，预警0.55秒后使敌人睡眠1.6秒，直接伤害会惊醒。"
             "自身获得缓降并在身边召出一具幻翼假身，持续5秒。假身有40点生命，可以被击毁，且不会主动攻击。")

    r["effects"][0].update(amount=60, perRank=20, adRatio=.35)
    r["effects"][1].update(amount=95, perRank=25, adRatio=.60)
    r["effects"][2]["amount"] = .25
    r["effects"][3]["summon"]["damage"] = 22
    describe(r, "暗翼大编队", "沿指定航线袭击、减速敌人并召唤僚机。额外重创睡眠目标。",
             "在9格内指定起点并拖出最长14格、宽1.4格的航线。造成95/120/145/170（+60%攻击力）点物理伤害并减速25%持续1秒。"
             "击醒睡眠目标时，额外造成60/80/100/120（+35%攻击力）点物理伤害。"
             "召唤两只僚机守卫，持续7秒，各有90点生命，每1秒可造成22点伤害。")


def iron_golem(hero):
    hero["description"] = "低生命时双抗更高的护阵坦克。举花保护队友、锻铁修复自身，并镇压近处突进的敌人。"
    hero["missingHealthResistance"] = dict(skill="cracks", armor=6, armorPerRank=2, magicResist=4, magicResistPerRank=2)
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("cracks", "uppercut", "poppy", "repair", "watch"))
    passive.pop("condition", None)
    passive.update(trigger="trait", cooldown=0, effects=[])
    describe(passive, "裂纹铁躯", "损失的生命越多，获得的护甲和魔抗越高。",
             "每损失20%最大生命，获得6/8/10/12点护甲和4/6/8/10点魔抗，最多计算4档。回血会立即重新计算。")
    q["effects"][0]["amount"] = 64
    describe(q, "铁拳升空", "上勾拳击飞前方敌人并削减护甲，可以储存两次。",
             "预警0.3秒后，对前方长3.6格、夹角80°的扇形造成64/82/100/118（+47%攻击力）点物理伤害。"
             "将敌人击飞0.7秒，削减15点护甲3秒。最多储存2次，每8秒回复1次。")
    w.update(cooldown=12, effects=[
        shield("universal", 65, 60, "ally", perRank=20, scaling=dict(ownerMaxHealth=.06)),
        effect("heal", "ally", amount=35, perRank=10, condition=dict(type="health_below", subject="target", value=.5)),
        buff("cc_immune", duration=10), buff("cc_immune", duration=10, target="ally"),
        shield("projectile", 0, 50, stacks=2),
    ])
    describe(w, "虞美人之誓", "庇护并治疗低生命的队友，自身拦截两次飞行弹道。",
             "为5格内队友提供65/85/105/125（+6%自身最大生命值）点白盾3秒。生命低于50%的队友额外恢复35/45/55/65点生命。"
             "自己和附近队友获得0.5秒免控，自身还可在2.5秒内拦截两次飞行弹道。")
    e.update(input="instant_area", area=dict(shape="sphere", anchor="fixed", radius=3.2, duration=1, outline="#B3BA9F"),
             effects=[damage("physical", 40, 15, ad=.30), effect("knockback", "enemy", amount=.60),
                      effect("cleanse", key="soft"), effect("heal", amount=55, perRank=20, scaling=dict(ownerMissingHealth=.06)),
                      shield("universal", 70, 50, condition=dict(type="surface_tag", subject="self", key="mobarena:roster/forge"))])
    describe(e, "锻铁震修", "震退近处敌人，净化自身软控并回血。在锻造地面上额外获得白盾。",
             "锤击周围3.2格内敌人，造成40/55/70/85（+30%攻击力）点物理伤害并击退。"
             "净化软控并回复55/75/95/115（+6%自身已损生命值）点生命。站在铁块或铁砧等锻造地面上时，额外获得70点白盾2.5秒。")
    r["area"].update(radius=.6, duration=35, lockedTargetOnly=True)
    r["effects"][2].update(amount=22, perRank=7, adRatio=.15)
    describe(r, "铁腕绝对镇压", "锁定单个目标，连续压制并削减其护甲。自身损失的生命越多，伤害越高。",
             "锁定4格内一名敌人。预警0.25秒后，每0.4秒镇压目标，持续1.5秒。"
             "每轮使自己禁锢0.5秒，压制目标0.5秒，并使其失去18点护甲2秒。"
             "造成22/29/36/43（+15%攻击力，+14%自身已损生命值）点物理伤害。")


def update(catalog):
    heroes = catalog["professions"]
    silverfish(heroes["silverfish"])
    piglin_brute(heroes["piglin_brute"])
    phantom(heroes["phantom"])
    iron_golem(heroes["iron_golem"])
