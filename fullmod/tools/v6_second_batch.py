"""Apply the second group of v6 combat rules while retaining the saved skill IDs."""

from roster_v5 import effect, shield


def describe(skill, name, summary, description):
    skill.update(name=name, summary=summary, description=description)


def buff(key, amount=0, duration=0, target="self", **fields):
    return effect("buff", target, key=key, amount=amount, duration=duration, **fields)


def damage(kind, base, step=0, *, ad=0, ap=0, **fields):
    return effect("damage", "enemy", key=kind, amount=base, perRank=step, adRatio=ad, apRatio=ap, **fields)


def recover_cooldown(key, seconds):
    return effect("cooldown", "enemy", key=key, seconds=seconds, recipient="self", requireHit=True)


def has(key, subject="target"):
    return dict(type="buff", subject=subject, key=key, value=1)


def wither(hero):
    hero["description"] = "三首轮唱的亡灵法坦。穿透黑颅压低敌方法抗，吟唱葬魂曲后可让副首连弹、召守卫或主动引爆终鸣。"
    hero["periodicHealing"] = dict(mechanic="wither", fraction=.2, range=10)
    skills = hero["skills"]
    passive, q, chain, w, e, burst, r = (skills[key] for key in
        ("armor", "skull", "chorus_skull", "brand", "ward", "chorus_break", "storm"))
    passive["effects"][0]["projectileOnly"] = True
    describe(passive, "亡骨之甲", "低生命受击时披上物理橙盾。附近敌人受到自身凋零伤害时为自己回血。",
             "生命低于50%时受击，获得120（+8%自身最大生命值）点物理橙盾，持续4秒，每25秒可触发一次。"
             "橙盾吸收飞行弹道造成的物理伤害。"
             "10格内的敌人受到你施加的凋零伤害时，你回复实际生命伤害的20%。")

    q["effects"][0].update(amount=68, perRank=20)
    chain["effects"][0].update(amount=76, perRank=20)
    chain["effects"][1]["duration"] = 50
    describe(q, "主首 · 凋亡颅", "发射穿透黑颅，附加凋零并削减敌人的魔抗。可以储存三发。",
             "发射半径0.85格的黑颅，造成68/88/108/128（+42%法术强度）点魔法伤害，附加凋零并削减10点魔抗，持续3秒。"
             "最多命中3名敌人，每穿透一人，后续伤害保留70%。黑颅撞墙即停止。最多储存3次，每8秒回复一次。")
    describe(chain, "侧首 · 连弹颅", "合唱期间掷出连弹黑颅，对首个目标附加凋零。",
             "「三首合唱」期间可用。黑颅弹向最多3名敌人。每名敌人受到76/96/116/136（+45%法术强度）点魔法伤害。"
             "首个目标还会受到2.5秒凋零。")

    w["condition"]["value"] = .65
    w["effects"] = [damage("magic", 96, 26, ap=.50),
                    buff("silence", duration=16, target="enemy", condition=has("wither"), requireHit=True),
                    effect("heal", amount=52, perRank=12, apRatio=.20), recover_cooldown("ward", 2)]
    describe(w, "摄魂低语", "侵蚀低生命敌人并回复自身生命。命中后加快骨盾。",
             "对生命低于65%的敌人施放，造成96/122/148/174（+50%法术强度）点魔法伤害，自身回复52/64/76/88（+20%法术强度）点生命。"
             "命中后缩短「骨盾」冷却2秒。带凋零的目标还会被沉默0.8秒。")

    e.update(cooldown=10, effects=[shield("universal", 90, 60, perRank=25, apRatio=.25),
                                   buff("spellvamp", .18, 50), shield("spell", 0, 60, stacks=1),
                                   effect("visual", key="crown_chord")])
    burst["effects"][2].update(amount=105, perRank=30)
    describe(e, "骨盾", "获得白盾、法术吸血和一次法术格挡。",
             "获得90/115/140/165（+25%法术强度）点白盾和一次法术格挡，均持续3秒。法术吸血提高18%，持续2.5秒。")
    describe(burst, "侧首 · 终鸣爆", "提前终结合唱，释放震波击退并虚弱近处的敌人。",
             "移除「三首合唱」及法术吸血。半径4格内的敌人受到105/135/165/195（+55%法术强度）点魔法伤害并被击退，"
             "造成的伤害降低25%，持续2秒。")

    r["channel"].update(durationTicks=40, intervalTicks=20, interruptOnDamage=False, interruptOnSilence=False)
    r["effects"][2].update(amount=55, perRank=25, shieldKey="wither_chorus")
    r["effects"][-1]["summon"].update(health=145, damage=22)
    describe(r, "三首葬魂曲", "引导葬魂曲，刷新合唱增益，并召唤两名凋零骷髅守卫。普通受击不会打断引导。",
             "引导2秒，每1秒刷新「三首合唱」、20%法术吸血与55/80/105/130点白盾，持续6秒。"
             "合唱提高56点法术强度，并切换Q与E。首次结算召唤两名守卫，存续8秒，各有145点生命，每1秒可造成22点伤害。"
             "硬控或主动施放其他技能会停止引导。")


def elder_guardian(hero):
    hero["description"] = "构筑礁墙的海底神殿守卫。用缴械压制敌方射手，用白盾和免控黑盾护住队友，再以潮眼聚敌。"
    skills = hero["skills"]
    passive, q, w, e, r, guard = (skills[key] for key in
        ("spines", "ray", "reef", "warding_tide", "sanctum", "spine_guard"))
    passive["hostileTrigger"] = guard["hostileTrigger"] = True
    passive["effects"][1]["amount"] = 36
    passive["effects"][2]["duration"] = 24
    describe(passive, "海晶棘", "受击提高护甲，并反击和虚弱攻击者。另有独立的魔法护盾。",
             "受到敌方攻击可获得10点护甲，持续3秒，并反击36（+20%法术强度）点魔法伤害。"
             "攻击者造成的伤害降低15%，持续1.2秒，该组效果每6秒可触发一次。每8秒受击还可获得70点魔法紫盾，持续2秒。")
    describe(guard, "棘壳紫幕", "受到敌方攻击时获得魔法紫盾。", "获得70点魔法紫盾，持续2秒，每8秒可触发一次。")
    q["cooldown"] = 7
    q["effects"][0].update(amount=72, perRank=20, apRatio=.48)
    describe(q, "深渊凝视", "锁定敌人持续射击，缴械并降低攻速。受击或丢失视线会中止引导。",
             "锁定12格内敌人并引导2秒。预警0.5秒后，每0.5秒在目标周围1.1格内造成72/92/112/132（+48%法术强度）点魔法伤害，"
             "缴械0.9秒、降低30%攻速2.5秒。受到伤害、断开视线或无法施法时结束。")
    w["effects"][1].update(amount=55, perRank=20)
    describe(w, "神殿升礁", "升起海晶礁墙阻挡弹道和通行，并保护和加速自己。",
             "向前升起4秒临时海晶墙，可被拆墙技能摧毁。自身获得55/75/95/115点白盾，持续2秒，移速提高15%，持续1秒。")
    for node in e["effects"][:2]:
        node.update(amount=75, perRank=20)
    describe(e, "潮甲护佑", "净化自己和队友，赋予白盾与韧性。队友再获得免控黑盾。",
             "净化自身和周围5格内队友的软控，赋予75/95/115/135（+30%法术强度）点白盾和25%韧性，均持续3秒。"
             "附近队友另外获得150点免控黑盾，持续4秒。")
    r["effects"][0].update(amount=32, perRank=10)
    r["effects"][3].update(amount=44, perRank=12, apRatio=.20)
    r["area"]["duration"] = 61
    describe(r, "深海大潮眼", "唤起漩涡牵引、恐惧和减速敌人，分轮治疗队友。",
             "在13格内指定半径4格的潮眼。预警0.5秒后每1秒造成32/42/52/62（+16%法术强度）点魔法伤害，"
             "将敌人向中心牵引，减速25%持续0.6秒，并恐惧1.5秒。每轮治疗范围内队友44/56/68/80（+20%法术强度）点生命。")


def guardian(hero, statuses):
    hero["description"] = "擅长锁定光束的持续法师。通过棱光射线逐层削弱敌人的魔抗，并用摆尾和逆鳞盾保持距离。"
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("quill", "thread", "flick", "scale", "prism"))
    passive.update(hostileTrigger=True, condition=dict(type="distance_at_most", subject="target", value=3))
    passive["effects"][0]["amount"] = 26
    passive["effects"][2]["duration"] = 50
    describe(passive, "海晶逆刺", "近身受击反刺敌人，显露敌人并削减其魔抗。",
             "受到3格内敌人攻击，反击26（+16%法术强度）点魔法伤害，显露目标2秒，并降低8点魔抗2.5秒。每5秒可触发一次。")

    scorch = "guardian_prism_sear_v6"
    statuses[scorch] = dict(name="棱光灼痕", description="每层降低12点魔抗，最多叠加4层。",
                            kind="debuff", mechanic="mr_break", strength=12, maxStacks=4, duration=50,
                            stats={}, visual="", color="#CA91D9", icon="AMETHYST_SHARD", interval=20)
    q["cooldown"] = 6.5
    q["effects"][0]["amount"] = .18
    q["effects"][1].update(amount=28, perRank=8, apRatio=.20)
    q["effects"][2] = buff(scorch, 12, 50, "enemy", requireHit=True)
    describe(q, "棱光射线", "引导激光逐轮削减敌人魔抗，并获得法术吸血。",
             "锁定12格内的敌人并引导2秒。预警0.5秒后，每0.5秒在目标周围0.9格内造成28/36/44/52（+20%法术强度）点魔法伤害。"
             "每轮获得18%法术吸血0.8秒，对命中目标叠一层棱光灼痕，每层降低12点魔抗，最多4层，持续2.5秒。"
             "受到伤害、断开视线或无法施法时结束。")

    w["effects"][0].update(amount=2.8 / 4.8, perRank=0)
    w["effects"][1].update(amount=30, duration=24)
    describe(w, "摆尾退", "快速后撤，获得小额白盾并加速，短时间内可以施放两次。",
             "向后撤步最多2.8格，获得30点白盾1.2秒，移速提高20%，持续1秒。4秒内可以施放两段。")
    e["cooldown"] = 10
    e["effects"][0].update(amount=48, perRank=12)
    describe(e, "逆鳞盾", "震退并虚弱近处敌人，获得魔法紫盾和一次法术格挡。",
             "震击3格内的敌人，造成48/60/72/84（+32%法术强度）点魔法伤害并击退，降低其20%伤害1.5秒。"
             "自身获得90点魔法紫盾和一次法术格挡，均持续2秒。")
    r["effects"][0]["amount"] = .22
    r["effects"][1].update(amount=95, perRank=27, apRatio=.58)
    r["effects"][2]["amount"] = 16
    r["area"]["duration"] = 1
    describe(r, "棱镜折光廊", "在直线上折射强光降低敌人魔抗，同时提高自己的法术吸血。",
             "在10格内指定光路起点并拖出最多14格、宽1.4格的直线。施放时获得22%法术吸血，持续3秒。"
             "对沿线敌人造成95/122/149/176（+58%法术强度）点魔法伤害，并降低16点魔抗，持续3秒。")


def magma_cube(hero):
    hero["description"] = "掌控岩浆的弹跳坦克。以蓄力重拍或连跳打散阵形，落地溅射引燃周围敌人并附上物理橙盾。"
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("hearth", "splash", "spring", "vent", "caldera"))
    passive.pop("condition", None)
    passive.update(trigger="linked_area", cooldown=4, area=dict(shape="sphere", anchor="fixed", radius=2.8, duration=1),
                   effects=[buff("ignite", duration=40, target="enemy"),
                            shield("physical", 70, 60, perRank=15, scaling={"ownerMaxHealth": .05})])
    describe(passive, "熔核溅射", "重压拍或熔岩弹簧落地时，引燃周围敌人并获得物理橙盾。",
             "重压拍命中时点或熔岩弹簧落地时，向周围2.8格溅射熔浆，引燃敌人2秒，并获得70/85/100/115（+5%最大生命值）点物理橙盾，"
             "持续3秒。两种触发方式共用4秒冷却。")
    q.update(cooldown=5.5, linkedPassive="hearth")
    q["effects"][0]["duration"] = 11
    q["effects"][1].update(amount=60, perRank=16)
    describe(q, "重压拍", "蓄力并重拍地面，击退敌人并眩晕已经被引燃的敌人。",
             "预警0.25秒后砸击周围2.8格，造成60/76/92/108（+42%攻击力）点物理伤害并击退。"
             "砸击前已被引燃的目标额外眩晕0.55秒。长按最多蓄力2.25秒，伤害和半径从1倍提高到1.9倍。"
             "此次重拍结算后可触发「熔核溅射」。")
    w.update(cooldown=8.5, input="aimed", linkedPassive="hearth",
             startBuff=dict(key="cc_immune", duration=16),
             area=dict(shape="sphere", anchor="fixed", radius=2.8, outline="#F28739", delay=12, duration=13),
             travel=dict(impact="landing", distance=5.5, ticks=12, arc=1.7),
             effects=[shield("universal", 40, 40, perRank=15, apRatio=.20)])
    describe(w, "熔岩弹簧", "弹跳越过低障碍，起跳时免控，落地获得白盾。可以短时间连续使用两次。",
             "跃向前方，地形可能缩短距离。起跳时获得0.8秒免控，落地获得40/55/70/85（+20%法术强度）点白盾，"
             "持续2秒，并可触发「熔核溅射」。4秒内最多施放两段。")

    e["effects"][0].update(amount=46, perRank=14)
    e["effects"][1]["duration"] = 24
    e["effects"][2]["duration"] = 50
    describe(e, "炽流喷口", "耗血喷出岩浆，减速并引燃敌人。命中可以缩短弹簧冷却。",
             "支付45点生命，预警0.45秒后喷出长7格、宽1.8格的岩浆，造成46/60/74/88（+32%法术强度）点魔法伤害，"
             "减速45%持续1.2秒并引燃2.5秒。造成伤害后缩短「熔岩弹簧」冷却2秒。")
    r["effects"][0].update(amount=44, perRank=12, apRatio=.22)
    r["effects"][2]["duration"] = 24
    r["area"]["duration"] = 60
    describe(r, "火山口大爆发", "唤起环状熔池，逐轮灼烧、引燃并施加易伤。",
             "在11格内选定地面。预警0.6秒后，外圈4格、内圈1.8格的熔池持续2.4秒。"
             "每0.8秒造成44/56/68/80（+22%法术强度）点魔法伤害，引燃1.5秒并提高敌人承受伤害20%，持续1.2秒。")


def stray(hero):
    hero["description"] = "最擅长远距离风筝的寒骨射手。每三发普攻冻缓敌人，再用穿兵寒箭和退步控制间距。"
    hero["earlyOffensiveHit"] = True
    skills = hero["skills"]
    passive, q, w, e, r, refund = (skills[key] for key in ("rime", "fletch", "iceblind", "snowshoe", "thaw", "frost_refund"))
    frost = dict(type="surface_tag", subject="self", key="mobarena:roster/frost")
    passive.update(trigger="offensive_hit", cooldown=2, hostileTrigger=True, condition=has("slow"),
                   effects=[effect("resource", amount=9), effect("resource", amount=5, condition=frost), buff("haste", .15, 20)])
    skills["frost_third_hit"] = dict(name="三弦凝霜", summary="每第三次普攻命中使敌人减速。",
                                    description="每第三次对敌人有效的普攻，使目标减速25%，持续1.5秒。",
                                    trigger="attack", slot=0, maxRank=4, requiredLevel=1, levelStep=5,
                                    cooldown=0, cost=0, attackEvery=3, hostileTrigger=True,
                                    effects=[buff("slow", .25, 30, "enemy")])
    describe(passive, "寒霜息", "每第三次普攻减速敌人，攻击已减速的目标会回能并加速。",
             "每第三次对敌人有效的普攻附加25%减速，持续1.5秒。普攻或主动技能命中已经减速的敌人，"
             "回复9点能量并提高15%移速1秒，在冰雪地面时回复量改为14点。回能每2秒可触发一次。")

    q["effects"][1].update(amount=58, perRank=16)
    q["effects"][2].update(amount=34, perRank=8)
    describe(q, "追猎寒箭", "寒箭射穿怪物，只伤害敌方玩家。减缓移速和攻速，对疾跑敌人额外造成魔伤。",
             "射出半径0.7格的寒箭，只命中敌方玩家，最多穿透3人，后续伤害每次保留75%。"
             "造成58/74/90/106（+45%攻击力）点物理伤害，附加30%减速和20%攻速降低，持续1.5秒。"
             "疾跑目标额外受到34/42/50/58点魔法伤害。已减速的疾跑目标还会残废1.3秒。最多储存2支箭，每7秒恢复1支。")
    w.update(cooldown=12, effects=[effect("terrain", key="packed_ice", duration=80), shield("spell", 0, 60, stacks=1)])
    describe(w, "冰镜", "竖起浮冰墙并挡下一个完整的敌方技能。",
             "在前方竖起4秒浮冰墙，阻挡通行和弹道。获得一次法术格挡，持续3秒。")
    e["charges"].update(max=2, rechargeSeconds=10)
    e["effects"][0].update(amount=2.8 / 4.8, perRank=0)
    describe(e, "踏雪步", "灵巧后退，净化软控、加速并缓降。可以储存两次充能。",
             "向后撤步最多2.8格，净化软控并缓降。移速提高20%，持续1.5秒。最多2次充能，每10秒回复一次。")
    r["effects"][0].update(amount=96, perRank=24)
    r["effects"][1]["duration"] = 32
    r["effects"][2].update(amount=.50, duration=50)
    refund.update(triggerSource="thaw", hostileTrigger=True)
    describe(r, "凛冬冻墓", "在远处布下冻墓环，爆裂后减速并施加重伤。该技能击杀会加快踏雪步。",
             "在12格内选地，外圈半径3.8格、内圈半径1.8格。预警0.65秒后造成96/120/144/168（+50%法术强度）点魔法伤害，"
             "减速55%持续1.6秒，并施加50%重伤2.5秒。由本技能击杀目标时缩短「踏雪步」剩余冷却3秒。")
    describe(refund, "踏霜追猎", "凛冬冻墓击杀缩短踏雪步冷却。", "凛冬冻墓击杀敌人时，踏雪步回复充能的时间缩短3秒。")


def update(catalog):
    heroes = catalog["professions"]
    wither(heroes["wither"])
    elder_guardian(heroes["elder_guardian"])
    guardian(heroes["guardian"], catalog["buffs"])
    magma_cube(heroes["magma_cube"])
    stray(heroes["stray"])
