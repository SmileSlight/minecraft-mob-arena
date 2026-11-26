"""Finish the v6 rules for six heroes while preserving their saved skill IDs."""

from roster_v5 import effect, helper, shield
from v6_second_batch import buff, damage, describe


def condition(kind, value=1, *, subject="self", key=None):
    rule = dict(type=kind, subject=subject, value=value)
    if key is not None:
        rule["key"] = key
    return rule


def negate(rule):
    return dict(type="not", children=[rule])


def spell_area(radius, *, anchor="fixed", delay=0, duration=1, **options):
    return dict(shape="sphere", anchor=anchor, radius=radius, delay=delay, duration=duration, **options)


def status(name, description, duration, color, **options):
    return dict(name=name, description=description, kind="buff", duration=duration,
                color=color, **options)


def enderman(hero):
    hero["description"] = "借普攻和闪现留下裂隙印记，用背袭、影砖和返影假身穿插刺杀。"
    hero["stats"]["attack_range"] = 3.4
    skills = hero["skills"]
    passive, q, w, w2, e, e2, r, q2 = (skills[key] for key in (
        "gaze", "ambush", "borrow", "hurl", "afterimage", "return_image", "court", "frenzy_step"))
    passive["effects"][1].update(amount=5, perRank=2)
    q["effects"][0].update(amount=38, perRank=12, adRatio=.48)
    q2["effects"][0].update(amount=24, perRank=8, adRatio=.30)
    w2["effects"][1].update(amount=64, perRank=20, adRatio=.45)
    w2["effects"][2].update(amount=28, perRank=10, condition=condition("effect", 4, key=w["effects"][0]["tag"]))
    e2["effects"][1].update(amount=64, perRank=18)
    describe(passive, "裂隙回响", "远离视线也能留下裂隙印记。普攻命中或闪现落地时标记敌人并回能。",
             "普攻命中或闪现至敌人4格内时，为尚未标记的一个敌人留下4秒「裂隙印记」，并回复5/7/9/11点能量。"
             "击杀缩短「虚空背袭」剩余冷却3秒及「紫雾留影」剩余冷却1.5秒。")
    describe(q, "虚空背袭", "闪现到被标记的敌人背后，刺伤并限制目标。",
             "闪现至12格内带「裂隙印记」的敌人身后，造成38/50/62/74（+48%攻击力）点物理伤害。"
             "减速30%持续1秒，目标在2秒内每秒流失5点职业资源。最多储存2次，每8秒回复1次。")
    describe(q2, "夜庭 · 折影", "夜庭期间，用更短的冷却连环背袭带裂隙印记的敌人。",
             "闪现至8格内带「裂隙印记」的敌人身后，造成24/32/40/48（+30%攻击力）点物理伤害。"
             "减速30%持续0.6秒，目标在1秒内流失5点职业资源。")
    describe(w, "攫砖", "抱起影砖，提高护甲并解锁影掷。有有效掩体时可以拆墙。",
             "尝试拆毁前方4格内的敌方临时掩体，抱砖期间护甲提高10点，持续4秒。期间再次使用W可施放「影掷」。"
             "拆墙成功时，「影掷」可获得额外伤害。")
    describe(w2, "影掷", "掷出影砖眩晕敌人。刚拆毁掩体时显著提高伤害。",
             "投出碰撞半径0.7格的影砖，造成64/84/104/124（+45%攻击力）点物理伤害并眩晕0.55秒。"
             "4秒内拆过敌方掩体时追加28/38/48/58点物理伤害。命中缩短「紫雾留影」剩余冷却2秒。")
    describe(e, "紫雾留影", "留下一具假身并向前闪现，短暂隐身。再次使用可返回原位。",
             "原地留下一具40点生命的假身，持续3.5秒，可被击毁。向前闪现最多7格，获得0.3秒免控和1.2秒隐身。"
             "闪现成功后有2.5秒可使用「归影」。")
    describe(e2, "归影", "闪回假身锚点，净化软控制并获得白盾。",
             "闪回32格内的返影锚点，解除返影、净化自身软控制并获得64/82/100/118点白盾，持续1.5秒。"
             "落点可触发「裂隙回响」。")
    describe(r, "末地夜庭公审", "骤然标记周围敌人，提速并开放夜庭连环背袭。",
             "预警0.5秒后，给身边7格内敌人刻上4秒「裂隙印记」，使其在2秒内流失职业资源。"
             "获得15%移速并开启「夜庭 · 折影」，持续3.4秒。")


def mutant_zombie(hero, statuses):
    hero["description"] = "以生命为代价开团的攻城重坦，可抛掷巨石、蓄力重锤并多次撼裂战场。"
    hero["stats"]["attack_range"] = 3
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("frenzy", "lunge", "rend", "ironhide", "carrion"))
    frenzy = "mutant_zombie_frenzy_v6"
    guard = "mutant_zombie_regeneration_v6"
    statuses[frenzy] = status("巨躯狂化", "每层提高15%韧性，并按已损生命持续回复。", 120,
                             "#A5C66B", maxStacks=2, independentStacks=True,
                             mechanic="missing_health_regen", interval=20, stats=dict(tenacity=.15))
    statuses[guard] = status("吞腐再生", "引导期间减轻受到的伤害，硬控制可打断引导。", 40,
                            "#80D59D", mechanic="damage_reduction", strength=.2)
    passive.pop("condition", None)
    passive.update(trigger="health_spent", cooldown=0, effects=[buff(frenzy, .012, 120, perRank=.003)])
    describe(passive, "巨躯狂化", "支付生命后狂化，每层提高韧性并持续回复生命。",
             "支付技能生命消耗后叠加一层狂化，最多2层，每层独立持续6秒。"
             "每层提高15%韧性，每秒回复1.2%/1.5%/1.8%/2.1%自身已损生命。")

    charged = condition("cast_strength_at_least", 1 + 20 / 45)
    q.update(cooldown=6, effects=[q["effects"][0], damage("physical", 62, 20, ad=.55),
             buff("slow", .30, 20, target="enemy", condition=negate(charged)),
             buff("airborne", .55, 12, target="enemy", condition=charged)])
    describe(q, "巨臂重锤", "蓄力横砸并拆毁掩体，长蓄力会改为击飞。",
             "重砸身边半径2.4格，尝试拆毁前方临时掩体，造成62/82/102/122（+55%攻击力）点物理伤害。"
             "普通蓄力减速30%持续1秒，蓄力至少1秒改为击飞0.6秒。蓄力最多2.25秒，伤害与范围最多翻倍。")

    w.update(cooldown=10, healthCost=50, area=spell_area(2.4, anchor="ground", range=10, delay=11,
             duration=12, outline="#D7AD65"), effects=[
                 damage("physical", 70, 22, ad=.50, scaling=dict(ownerMaxHealth=.06)),
                 buff("stun", duration=14, target="enemy")])
    describe(w, "抛石", "献出生命掷出巨石，远距离眩晕落点周围的敌人。",
             "消耗50点生命，向10格内的地面抛石。预警0.55秒后击中半径2.4格，造成70/92/114/136"
             "（+50%攻击力，另加6%自身最大生命）点物理伤害，并眩晕0.7秒。")

    e.update(cooldown=13, startBuff=dict(key=guard, duration=40),
             channel=dict(durationTicks=40, intervalTicks=0, interruptible=True,
                          interruptOnDamage=False, interruptOnSilence=False, endBuff=guard),
             effects=[effect("heal", amount=140, perRank=40, scaling=dict(ownerMissingHealth=.12))])
    describe(e, "吞腐再生", "卖血引导再生，完成后回复大量生命。硬控制能打断引导。",
             "消耗40点生命引导2秒，期间减伤20%。完成时回复140/180/220/260点生命，另加12%自身已损生命。"
             "普通受击不会打断，硬控制可中止引导并结束减伤。")

    r.update(cooldown=19, startBuff=dict(key="cc_immune", duration=10),
             area=dict(shape="line", anchor="fixed", length=6, width=1.8, radius=.9,
                       delay=22, duration=23, outline="#D7AD65"), effects=[
                 damage("physical", 115, 33, ad=.70), buff("slow", .35, 24, target="enemy"),
                 buff("fear", duration=17, target="enemy")])
    describe(r, "三连撼地狂砸", "免控蓄势，最多连续三次震裂前方直线，恐惧并减速敌人。",
             "每段开始获得0.5秒免控。预警1.1秒后，震击长6格、宽1.8格的直线，造成115/148/181/214"
             "（+70%攻击力）点物理伤害，减速35%持续1.2秒并恐惧0.85秒。6秒内最多施放3段。")


def panda(hero, statuses):
    hero["description"] = "借力打力的黑白武僧。靠太极重拳反手，醉卧抗压，再用竹阵封锁战场。"
    hero["stats"]["attack_range"] = 2.9
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("belly", "roll", "nap", "sneeze", "grove"))
    tai_chi = "panda_tai_chi_v6"
    statuses[tai_chi] = status("太极劲", "受到近敌伤害时积攒。叠满后下一次普攻释放反手重拳。",
                              100, "#E1CE9C", maxStacks=3, mechanic="none")
    statuses["panda_prone"]["description"] = "提高18点护甲，降低移动速度，保持醉卧太极的引导姿态。"
    passive.update(cooldown=0, hostileTrigger=True, condition=condition("distance_at_most", 5, subject="target"),
                   effects=[buff(tai_chi, duration=100)])
    helper(hero, "tai_chi_strike", "attack", [damage("physical", 45, 15, ad=.35),
           shield("physical", 95, 60, perRank=20), effect("remove_buff", key=tai_chi)],
           condition("buff", 3, key=tai_chi))
    skills["tai_chi_strike"]["hostileTrigger"] = True
    describe(passive, "太极劲", "近敌的伤害积攒太极劲，满层后反手重击并获得橙盾。",
             "受到5格内敌人伤害时获得一层持续5秒的「太极劲」，最多3层。"
             "叠满后下一次普通攻击消耗层数，额外造成45/60/75/90（+35%攻击力）点物理伤害，"
             "并获得95/115/135/155点物理橙盾3秒。")
    describe(skills["tai_chi_strike"], "反手重拳", "消耗太极劲，震伤敌人并取得橙盾。", passive["description"])

    charged = condition("cast_strength_at_least", 1.4)
    q.update(cooldown=6.5, startBuff=dict(key="haste", amount=.15, duration=20),
             area=dict(shape="line", anchor="fixed", length=3.5 * 1.3 / 1.8, radius=2.3, duration=10,
                       delay=0, every=1, hit="once", outline="#D9DFCA"),
             travel=dict(impact="line", ticks=8, arc=.12), effects=[damage("physical", 48, 14, ad=.40),
                 buff("slow", .30, 20, target="enemy", condition=negate(charged)),
                 buff("airborne", .5, 10, target="enemy", condition=charged)])
    describe(q, "滚滚冲", "滚成战球碾过敌人，长蓄力命中可击飞。",
             "提速15%持续1秒，向前翻滚最多4.55格。碾伤沿途敌人，造成48/62/76/90（+40%攻击力）点物理伤害。"
             "减速30%持续1秒，蓄力至少1秒时改为击飞0.5秒。蓄力最多2秒，范围与伤害最多提升至1.8倍。")

    completing = condition("cast_time_at_least", 40)
    w.update(cooldown=10, startBuff=dict(key="panda_prone", duration=40),
             channel=dict(durationTicks=40, intervalTicks=10, interruptible=True, interruptOnDamage=False,
                          interruptOnSilence=False, endBuff="panda_prone"),
             area=spell_area(3.2, anchor="follow", delay=10, duration=41, every=10, hit="repeat", outline="#DED69B"),
             effects=[shield("universal", 45, 40, perRank=15, shieldKey="panda_nap"),
                      buff("taunt", duration=12, target="enemy", condition=condition("distance_at_most", 2.6, subject="target")),
                      damage("magic", 60, 20, scaling=dict(ownerMissingHealth=.40), condition=completing),
                      buff("weaken", .20, 30, target="enemy", condition=completing)])
    describe(w, "醉卧太极", "醉卧守势，以护甲和白盾吸收火力，完成后震伤并虚弱敌人。",
             "引导2秒，护甲提高18点。每0.5秒刷新45/60/75/90点白盾，持续2秒，并嘲讽2.6格内敌人0.6秒。"
             "完成时震击3.2格内敌人，造成60/80/100/120点魔法伤害，另加40%自身已损生命；虚弱20%持续1.5秒。"
             "普通受击不会打断，硬控制可中止引导。")

    e["effects"][0].update(amount=46, perRank=14, apRatio=.30)
    e["effects"][3]["duration"] = 14
    describe(e, "大喷嚏", "以扇形气浪击退、虚弱并缴械敌人，借反作用力后撤。",
             "朝长4格、夹角85°的前方扇形喷出气浪，造成46/60/74/88（+30%法术强度）点魔法伤害。"
             "击退敌人，虚弱25%持续2秒，缴械0.7秒。自身后撤最多2.4格并获缓降。"
             "可储存2次，每9秒回复1次。")

    in_grove = condition("own_area", key="grove")
    r.update(area=spell_area(3.6, delay=8, duration=68, every=20, hit="repeat", outline="#80CE75"),
             effects=[damage("physical", 52, 16, ad=.32), buff("slow", .40, 20, target="enemy"),
                      buff("lifesteal", .20, 20, condition=in_grove),
                      effect("terrain", key="bamboo_block", duration=60, ringRadius=3.6, oncePerCast=True)])
    describe(r, "翠竹困阵", "立起可拆毁的竹墙围困敌人，阵内持续震击并强化自身吸血。",
             "预警0.4秒后，半径3.6格处立起能阻挡移动的竹墙，持续3秒。每秒震击一次，造成52/68/84/100"
             "（+32%攻击力）点物理伤害并减速40%持续1秒。自身在阵内获得20%吸血。")


def piglin(hero):
    hero["description"] = "以战养商的黑石弩手。赚取战斗金粒、易物换招，并对悬赏目标一口气多段清算。"
    hero["stats"]["attack_range"] = 11
    skills = hero["skills"]
    passive, q, w, e, r, q2, w2, e2 = (skills[key] for key in (
        "nugget", "bolt", "barter", "warrant", "payout", "bargain_bolt", "bargain_ward", "bargain_pearl"))
    passive["effects"][0].update(amount=6, perRank=0)
    passive["effects"][1]["amount"] = .12
    describe(passive, "黑石钱袋", "普攻和击杀赚取战斗金粒，命中悬赏目标时提速。",
             "普攻命中给予6点战斗金粒，命中带「黄金悬赏」的敌人时额外提高12%移速，持续1秒。"
             "击杀额外获得15点金粒，并缩短「穿甲弩」剩余冷却3秒。")
    q["effects"][0].update(amount=26, perRank=8)
    q["effects"][1].update(amount=58, perRank=18, adRatio=.48)
    q["effects"][2]["amount"] = 12
    describe(q, "穿甲弩", "射出破甲弩矢，悬赏目标受到更多伤害。",
             "射出碰撞半径0.55格的弩矢，造成58/76/94/112（+48%攻击力）点物理伤害，削减12点护甲2秒。"
             "命中敌人缩短「黄金通缉」冷却1.5秒，若目标带「黄金悬赏」，追加26/34/42/50点物理伤害。"
             "最多储存2次，每7秒回复1次。")
    q2["effects"][1].update(amount=92, perRank=24, adRatio=.55)
    q2["effects"][2]["duration"] = 17
    q2["area"]["radius"] = .55
    describe(q2, "易物 · 禁金矢", "用易物窗口换取黄金重箭，命中时缴械并减速。",
             "结束易物窗口，发射碰撞半径0.55格的重箭，造成92/116/140/164（+55%攻击力）点物理伤害。"
             "缴械0.85秒并减速40%持续1.2秒。")
    describe(w, "以物易物", "用战斗金粒换取禁金矢、抗火盾或珍珠闪。",
             "支付20点战斗金粒开启3秒易物窗口。Q、W、E临时切换为「禁金矢」「抗火盾」「珍珠闪」，三选一。")
    w2["effects"][1].update(amount=90, perRank=24, adRatio=.25)
    describe(w2, "易物 · 抗火盾", "兑换白盾和抗火，立刻净化自身软控制。",
             "结束易物窗口，净化自身软控制，获得3秒抗火与90/114/138/162（+25%攻击力）点白盾，持续3秒。")
    e.update(targetRange=14)
    e["effects"][1]["duration"] = 10
    describe(e, "黄金通缉", "悬赏远处敌人，短暂魅惑目标并提速。",
             "对14格内目标施加「黄金悬赏」5秒并魅惑0.5秒。自身提高15%移速1秒。")
    e2["effects"][1].update(amount=5.5, perRank=0)
    describe(e2, "易物 · 珍珠闪", "兑换一次安全闪现和短暂移速。",
             "结束易物窗口，向前闪现最多5.5格至安全落点，落地时获得20%移速1秒。")
    r.update(targetRange=14)
    for row in r["effects"][:5]:
        row.update(amount=32, perRank=8, adRatio=.20)
    describe(r, "堡垒总清算", "清空战斗金粒，对悬赏目标每满20点结算一次爆发，并获得法术格挡。",
             "可对14格内带「黄金悬赏」的敌人使用，至少需要20点战斗金粒。每满20点打出一段，最多5段，"
             "每段造成32/40/48/56（+20%攻击力）点物理伤害。缴械0.6秒，清空所有战斗金粒，并获得3秒内可用的一次法术格挡。")


def ravager(hero, statuses):
    hero["description"] = "持续移动积攒冲势的重装先锋。顶盾穿过弹幕，以吼声和长距离冲锋冲散阵形。"
    hero["stats"]["attack_range"] = 3.8
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("cracks", "uppercut", "poppy", "repair", "watch"))
    momentum = "ravager_momentum_v6"
    statuses[momentum] = status("蛮角冲势", "每层代表25点冲势。满层后下一次普攻或技能命中释放冲撞。",
                               40, "#D4A969", maxStacks=4, decayStacksEvery=20, mechanic="none")
    passive.update(trigger="pulse", cooldown=0, interval=20, condition=condition("moving"),
                   effects=[buff(momentum, duration=40)])
    for key, trigger in (("momentum_attack", "attack"), ("momentum_skill", "offensive_hit")):
        helper(hero, key, trigger, [damage("physical", 55, 20, scaling=dict(ownerMaxHealth=.06)),
               buff("armor_break", 16, 60, target="enemy"), effect("knockback", "enemy", amount=.25),
               shield("universal", 110, 50, perRank=20), effect("remove_buff", key=momentum)],
               condition("buff", 4, key=momentum))
        skills[key]["hostileTrigger"] = True
        describe(skills[key], "蛮角震退", "满冲势时强化命中、破甲并获得白盾。", "由「蛮角冲势」触发。")
    describe(passive, "蛮角冲势", "奔跑积攒冲势。满冲势后强化下一次命中，并获得白盾。",
             "移动时每秒积攒25点冲势，最高100。停步约2秒后每秒失去25点。"
             "满冲势时，下次普攻或技能伤害命中消耗全部冲势，追加55/75/95/115（另加6%自身最大生命）点物理伤害，"
             "削减16点护甲3秒并短暂击退目标。自身获得110/130/150/170点白盾2.5秒。")

    q["cooldown"] = 7
    q["effects"][0].update(amount=64, perRank=18, adRatio=.48)
    describe(q, "双角挑", "可在短窗口内连挑两次，击飞并破甲。",
             "预警0.3秒后横挑3.6格、夹角80°的前方扇形，造成64/82/100/118（+48%攻击力）点物理伤害。"
             "击飞0.7秒并削减15点护甲3秒。4秒内可施放两段。")
    w.update(cooldown=12, effects=[damage("physical", 75, 20, ad=.35), buff("fear", duration=28, target="enemy")])
    describe(w, "灾厄狂哮", "发出咆哮，震伤周围敌人并让他们逃离。",
             "咆哮震击身边半径5格的敌人，造成75/95/115/135（+35%攻击力）点物理伤害并恐惧1.4秒。")
    e.update(cooldown=11, input="aimed", startBuff=dict(key="cc_immune", duration=12), effects=[
        shield("projectile", 0, 60, stacks=2), buff(momentum, duration=40, stacks=2), effect("dash", amount=4 / 4.8)])
    describe(e, "御矢重蹄", "顶盾短冲，免控并挡下两次飞行弹道，同时积攒冲势。",
             "向前突进最多4格，获得0.6秒免控、3秒内可用的两次弹道格挡，并补充50点冲势。")

    r.update(cooldown=22, startBuff=dict(key="cc_immune", duration=24),
             area=dict(shape="line", anchor="fixed", length=14 / 1.8, radius=1.2 / 1.8,
                       width=2.4 / 1.8, delay=0, duration=24, every=1, hit="once", outline="#EF9860"),
             travel=dict(impact="line", ticks=14, arc=.05, finishRadius=3.8),
             charge=dict(maxTicks=36, minMultiplier=1, maxMultiplier=1.8, scaleRadius=True), effects=[
                 damage("physical", 95, 30, ad=.55, scaling=dict(ownerMaxHealth=.08)),
                 buff("airborne", .55, 12, target="enemy"), buff("stun", duration=20, target="enemy", finishOnly=True),
                 buff("armor_break", 18, 60, target="enemy", finishOnly=True)])
    describe(r, "破城狂奔", "免控冲锋撞飞沿途敌人，在终点重砸地面，眩晕并破甲。",
             "最多蓄力1.8秒，冲锋最长14格、最宽2.4格。撞击造成95/125/155/185（+55%攻击力，另加8%自身最大生命）"
             "点物理伤害并击飞0.6秒。蓄力可使伤害与冲锋范围最高提高至1.8倍。"
             "到达终点或被墙挡停时，震击半径3.8格，眩晕1秒并削减18点护甲3秒。")


def slime(hero, statuses):
    hero["description"] = "争抢胶团续航的地形斗士。胶球借墙折射，弹床让敌我都能跃起。"
    hero["stats"]["attack_range"] = 2.5
    skills = hero["skills"]
    skills.pop("gel_guard", None)
    passive, q, w, e, r = (skills[key] for key in ("molt", "bank_shot", "body_slam", "springboard", "quiver"))
    gel = "slime_gel_tenacity_v6"
    statuses[gel] = status("凝胶韧性", "每层提高15%韧性，缩短受韧性影响的控制。", 40,
                           "#A7D97D", maxStacks=3, mechanic="none", stats=dict(tenacity=.15))
    pickup = [dict(key="haste", strength=.15, duration=40), dict(key=gel, duration=40)]
    passive.update(hostileTrigger=True, effects=[effect("object", key="blob", amount=38, perRank=8, apRatio=.15,
                                                      object=dict(pickupStatuses=pickup, scatter=1.5))])
    describe(passive, "遗胶", "受击或技能落地时散出凝胶，拾回可恢复生命并叠加韧性。",
             "受到敌方伤害时散出1团凝胶，每6秒一次。拾取这团凝胶回复38/46/54/62（+15%法术强度）点生命。"
             "拾取胶团后获得15%移速及一层15%韧性，持续2秒，韧性最多3层。敌人先踩中会销毁胶团。")
    q["effects"][0].update(amount=36, perRank=10, apRatio=.42)
    describe(q, "弹壁球", "胶球经墙折射后增伤并禁锢，施放可加快弹床冷却。",
             "弹性胶球造成36/46/56/66（+42%法术强度）点魔法伤害。直击减速35%持续1.2秒，"
             "经墙体折射后提高35%伤害，改为禁锢1秒。施放缩短「奇趣弹床」剩余冷却2秒。")
    w["effects"][0].update(amount=80, perRank=25, apRatio=.48)
    w["effects"][2].update(amount=30, perRank=8, object=dict(pickupStatuses=pickup))
    w["area"]["range"] = 10.4
    w["travel"] = dict(impact="landing", distance=10.4, ticks=9, arc=.65, targetGround=True)
    describe(w, "压顶", "向指定地面压落击飞敌人，留下可争抢的胶团。",
             "跃向10.4格内选定地面，预警0.45秒后震击半径2.4格，造成80/105/130/155（+48%法术强度）点魔法伤害并击飞0.6秒。"
             "掉落一团凝胶，拾取治疗30/38/46/54（+15%法术强度）点生命。最多储存3次，每9秒回复一次。")
    e["effects"][0]["object"] = dict(radius=1.1, duration=100)
    e["effects"][1].update(amount=35, perRank=15)
    e["area"]["radius"] = 1.1
    describe(e, "奇趣弹床", "布置敌我可共用的弹床，并为自身提供短暂护盾和免控。",
             "选取8格内地面，预警0.3秒后铺设半径1.1格的弹床，持续5秒。单位踩上时被弹起，保持潜行可安全通过。"
             "获得35/50/65/80点白盾2秒与0.4秒免控。")
    r["effects"][0].update(amount=52, perRank=16, apRatio=.32)
    r["effects"][2]["amount"] = .25
    r["effects"][3].update(key="blob", amount=18, perRank=4, object=dict(pickupStatuses=pickup, scatter=2.1))
    r["effects"][4:] = [effect("object", key="hop_blob", amount=18, perRank=4,
                              firstPulse=True, object=dict(pickupStatuses=pickup, scatter=1.8))]
    describe(r, "震胶三连跃", "连续弹跃震伤、击退并减速敌人，同时散落胶团。",
             "每段起跳后预警0.3秒，半径3.2格内每0.5秒震荡一次，持续1.35秒。每轮造成52/68/84/100"
             "（+32%法术强度）点魔法伤害，击退敌人并减速25%持续0.6秒。散出的胶团可回复18/22/26/30点生命。"
             "5秒内最多施放3段。")


def update(catalog):
    heroes = catalog["professions"]
    statuses = catalog["buffs"]
    enderman(heroes["enderman"])
    mutant_zombie(heroes["mutant_zombie"], statuses)
    panda(heroes["panda"], statuses)
    piglin(heroes["piglin"])
    ravager(heroes["ravager"], statuses)
    slime(heroes["slime"], statuses)
