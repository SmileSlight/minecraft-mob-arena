"""Author the remaining v6 support, lightning, and deep-dark skill rules."""

from roster_v5 import effect, shield
from v6_second_batch import buff, damage, describe, has, recover_cooldown


def at_least(kind, value, key=None, subject="self"):
    rule = dict(type=kind, value=value, subject=subject)
    if key:
        rule["key"] = key
    return rule


def warden(hero, statuses):
    hero["stats"]["attack_range"] = 3.7
    hero["resource"].update(max=85, regen=5, initial=85)
    s = hero["skills"]
    statuses["sculk_echo"].update(name="声纹", duration=120, maxStacks=3)
    s["vibration"]["interval"] = 20
    describe(s["vibration"], "听声辨位", "移动中的敌人会留下声纹。潜行和静音地面可避开侦测。",
             "每1秒侦测6格内正在移动且未潜行的敌人，叠加一层声纹，持续6秒，最多3层。羊毛、地毯等静音地面可屏蔽侦测。")
    q = s["tap"]
    q["cooldown"] = 4.5
    q["effects"][0].update(amount=72, perRank=20, adRatio=.46)
    q["effects"][2]["duration"] = 15
    describe(q, "裂地叩", "以幽匿重爪震击近敌，留下声纹并沉默。",
             "对3.2格内敌人造成72/92/112/132（+46%攻击力）点物理伤害，叠加一层声纹并沉默0.75秒。")
    w = s["listen"]
    quiet = w.pop("condition", None)
    if quiet is None:
        quiet = w["effects"][0]["condition"]
    for node in w["effects"]:
        if node.get("target") == "enemy":
            node["condition"] = quiet
        elif node["type"] == "shield":
            node["oncePerCast"] = True
    w["effects"][0].update(amount=22, perRank=8, apRatio=.12)
    describe(w, "幽匿听井", "在地面布下听井，反复叠加声纹并致盲。自身获得一次弹道格挡。",
             "在10格内开启半径3格的听井并获得一次弹道格挡，格挡存续2.25秒。听井每秒对未踩静音地面的敌人造成22/30/38/46（+12%法术强度）点魔法伤害，叠加一层声纹并致盲0.6秒。")
    e = s["pursue"]
    e["effects"][0]["duration"] = 10
    e["effects"][-1]["seconds"] = 2
    describe(e, "循声索", "拉近带有声纹的敌人并减速。满声纹目标还会恐惧。",
             "拉近至少带两层声纹的敌人，再叠一层声纹并减速30%，持续1.2秒。原先有三层声纹时恐惧0.5秒。缩短「幽匿听井」剩余冷却2秒。")
    r = s["sonic"]
    r.update(targetRange=12, requireInitialTarget=True)
    r["channel"]["interruptOnSilence"] = False
    r["effects"][0].update(amount=180, perRank=45, apRatio=.55, adRatio=0)
    describe(r, "贯岩音爆", "对满声纹敌人蓄音，发出贯穿直线的真伤声束，沉默并恐惧。",
             "对满三层声纹的敌人引导1.5秒，沿长12格、宽2.5格发出声束。消耗声纹，造成180/225/270/315（+55%法术强度）点真实伤害，沉默1秒并恐惧1.75秒。硬控可打断引导。")


def bee(hero, statuses):
    hero["stats"]["attack_range"] = 2.5
    hero["resource"].update(max=96, regen=4, initial=96)
    statuses["bee_spent"].update(duration=60, description="尾针耗尽，攻击力降低22点。")
    s = hero["skills"]
    p = s["nectar"]
    p.pop("condition", None)
    p.update(trigger="support_hit", cooldown=3, effects=[effect("resource", amount=6, perRank=1),
             buff("haste", .18, 30), buff("haste", .18, 30, allyRadius=4, allyCount=1)])
    describe(p, "采蜜", "技能伤害敌方英雄或治疗队友时回蓝，并给自己与近处的队友加速。参与击杀会回蓝并套盾。",
             "每3秒可触发一次，回复6/7/8/9点法力，并使自己与4格内生命比例最低的一名队友获得18%加速，持续1.5秒。参与击杀回复20点法力并获得70点白盾，持续2秒。")
    q = s["dust"]
    q["effects"][0].update(amount=36, perRank=12, apRatio=.30)
    q["effects"][1]["duration"] = 24
    q["effects"][3].update(amount=42, perRank=12, apRatio=.25)
    q["effects"][4]["duration"] = 60
    q["effects"][-1] = recover_cooldown("flower", 2) | {"oncePerCast": True, "onceAcrossTargets": True}
    describe(q, "金粉撒", "向地面扬粉，减速并虚弱敌人，治疗周围队友。可储存三次。",
             "0.3秒后在8格内选定的2.5格花粉圈造成36/48/60/72（+30%法术强度）点魔法伤害，减速30%持续1.2秒，虚弱20%持续2秒。队友回复42/54/66/78（+25%法术强度）点生命并回春3秒。命中敌人使「繁花之圃」剩余冷却缩短2秒。")
    w = s["wingbeat"]
    buzz = next(node for node in w["effects"] if node["type"] == "function")
    w.update(travel=dict(distance=3, ticks=6, arc=.25, impact="landing"),
             area=dict(shape="sphere", anchor="fixed", radius=3, delay=6, duration=7, hit="once", outline="#EEC96B"),
             effects=[buzz, buff("haste", .20, 30), shield("universal", 40, 40, perRank=12, apRatio=.15,
                                                          allyRadius=3, allyCount=1, useCenter=True)])
    describe(w, "双振翅", "两段振翅位移，落地为近处队友套盾。",
             "向前突进最多3格，获得缓降和20%加速，持续1.5秒。落点3格内生命比例最低的一名队友获得40/52/64/76（+15%法术强度）点白盾，持续2秒。4秒内可施放两段。")
    e = s["flower"]
    e["area"]["radius"] = 3.8
    e["effects"][2]["amount"] = .25
    describe(e, "繁花之圃", "花圃持续为友方回春，并减速敌人。",
             "在10格内绽放半径3.8格的花圃，持续4秒。每0.2秒为自身与队友附加回春，并使敌人减速25%。效果随距离衰减，离开保留1秒。")
    r = s["sting"]
    r["healthCost"] = 50
    r["area"].update(delay=5, duration=6, length=3.8, angle=70)
    r["effects"] = [damage("magic", 75, 20, ap=.45), effect("knockback", "enemy", amount=1.1),
                    buff("poison", 8.4, 50, "enemy", stacks=2), buff("grievous", .50, 60, "enemy"),
                    buff("bee_spent", duration=60), effect("heal", amount=55, perRank=20, apRatio=.30, allyRadius=5),
                    shield("universal", 110, 60, perRank=30, apRatio=.35, allyRadius=5)]
    describe(r, "舍命护巢针", "以毒针击退敌人，同时为近处队友治疗并套盾。",
             "支付50点生命后蓄势0.25秒。3.8格、70度扇形内敌人受到75/95/115/135（+45%法术强度）点魔法伤害，被击退并受到两层毒伤2.5秒和重伤3秒。5格内队友回复55/75/95/115（+30%法术强度）点生命，获得110/140/170/200（+35%法术强度）点白盾，持续3秒。自己失针3秒。")


def blaze(hero, statuses):
    hero["resource"].update(max=100, regen=-7)
    s = hero["skills"]
    p = s["cage"]
    p.update(interval=1, cooldown=0)
    p["effects"][2:] = [effect("visual", key="blaze_hit")]
    describe(p, "过热回炉", "高温时提高技能伤害，超温则灼伤自身并排热。",
             "50至89点热量使技能伤害提高20%。到达90点热量时，自身受到60点真实伤害并强制排出60点热量。")
    hero["resourceSpellBoost"] = dict(minimum=50, maximum=90, multiplier=1.2)
    hot = "blaze_hot_v6"
    statuses[hot] = dict(name="高温炽燃", kind="buff", mechanic="none", duration=7,
                         description="对敌人的技能伤害提高20%。热量离开50至89点时失去此效果。",
                         color="#EAB260", icon="BLAZE_POWDER", stats={})
    s["heat_indicator_v6"] = dict(name="高温炽燃", summary="炉温在适当范围内时提高技能伤害。",
                                  description="热量处于50至89点时提高20%技能伤害。", trigger="pulse", interval=5,
                                  condition=dict(type="all", children=[at_least("resource_at_least", 50),
                                      dict(type="not", children=[at_least("resource_at_least", 90)])]),
                                  effects=[buff(hot, duration=7)])
    q = s["salvo"]
    q["effects"][0].update(amount=26, perRank=8, apRatio=.18)
    q["effects"][-1].update(amount=18, oncePerCast=True)
    describe(q, "三连火浪", "朝前方喷出三轮火浪，伤害并引燃敌人。可储存三次。",
             "在长9格、宽1.5格的直线内每0.35秒喷射一轮，共三轮。每轮造成26/34/42/50（+18%法术强度）点魔法伤害，并引燃1.5秒。每次施放增加18点热量。")
    w = s["updraft"]
    w["effects"][0].update(amount=36, perRank=12)
    w["effects"][-1].update(amount=-25, perRank=0)
    describe(w, "热流升空", "借热流浮空，获得白盾、加速并主动散热。",
             "在水外获得浮空和缓降，获得36/48/60/72点白盾，持续2秒，移速提高20%持续1秒。排出25点热量。")
    e = s["stoke"]
    statuses["blaze_rods"]["stats"]["armor"] = 16
    statuses["blaze_open"]["stats"]["armor"] = -13
    e["effects"][2].update(amount=48, perRank=12, apRatio=.22)
    next(node for node in e["effects"] if node["type"] == "resource").update(amount=12, perRank=0)
    describe(e, "护体炉棒", "封炉收拢烈焰棒，净化软控并获得双盾与护甲。",
             "净化软控制，获得16点护甲持续3秒，48/60/72/84（+22%法术强度）点白盾持续2秒，并获得130点魔法紫盾持续3秒。增加12点热量。")
    r = s["furnace"]
    r["startBuff"] = dict(key="blaze_open", duration=70, remove="blaze_rods")
    r["effects"][1].update(amount=115, perRank=27, apRatio=.60)
    r["effects"] = [node for node in r["effects"] if node.get("key") not in ("blaze_rods", "blaze_open")]
    r["effects"][-1].update(oncePerCast=True, amount=30, perRank=0)
    describe(r, "开炉大喷射", "敞开胸炉持续喷火，削减着火敌人的魔抗。开炉时自身护甲降低。",
             "开启胸炉3.5秒，护甲降低13点。向前方9格、75度扇形引导3秒，每0.75秒造成115/142/169/196（+60%法术强度）点魔法伤害，并降低已被引燃目标16点魔抗，持续3秒。增加30点热量。受击或硬控会打断引导。")


def cave_spider(hero):
    hero["stats"]["attack_range"] = 2.3
    hero["resource"].update(max=90, regen=6, initial=90)
    s = hero["skills"]
    describe(s["poison"], "蚀骨毒", "普攻叠毒，四层时破坏被动并施加重伤。",
             "每秒可用普攻叠一层持续4秒的毒伤，最多四层。叠满时停用目标被动2秒，所受治疗降低50%并持续3秒。")
    q = s["pinch"]
    q["effects"][5].update(amount=45, perRank=13, adRatio=.35)
    for node in q["effects"][1:5]:
        node.update(amount=14, perRank=4, apRatio=.05)
    describe(q, "萃毒咬", "付出生命引爆四层毒伤，短暂获得法术吸血。",
             "支付25点生命，获得25%法术吸血1秒。咬中2.4格内敌人时造成45/58/71/84（+35%攻击力）点物理伤害。敌人每层毒伤额外造成14/18/22/26（+5%法术强度）点魔法伤害，再叠一层毒。命中使「暗隙穿」剩余冷却缩短1.5秒。")
    w = s["burrow"]
    w["effects"][0]["amount"] = 2.8 / 4.8
    describe(w, "暗隙穿", "借矿道穿行，瞬间免疫伤害和控制。可储存两次。",
             "向前突进最多2.8格，获得夜视、25%加速持续1.4秒，并在0.25秒内免疫伤害与控制。")
    e = s["sac"]
    e["area"].update(radius=2, duration=11, every=1)
    e["effects"][0].update(amount=50, perRank=15, apRatio=.35)
    describe(e, "毒囊", "抛出毒囊，炸裂后叠加两层毒伤和强减速。",
             "在9格内选地，0.5秒后炸裂半径2格。造成50/65/80/95（+35%法术强度）点魔法伤害，叠加两层毒伤，并减速45%持续1.3秒。")
    r = s["mine"]
    r["effects"][0].update(amount=35, perRank=11, apRatio=.18)
    r["effects"][1].update(amount=28, perRank=8, apRatio=.14)
    r["effects"][-1]["summon"].update(health=65, damage=16, intervalTicks=20)
    describe(r, "毒蛛巢穴", "地面毒脉反复喷发，并召来三只矿蛛。满毒敌人受到额外伤害。",
             "在10格内选定半径3.3格的巢穴，预警0.5秒后每秒造成35/46/57/68（+18%法术强度）点魔法伤害并刷新毒伤。满四层时额外造成28/36/44/52（+14%法术强度）点魔法伤害。召唤三只生命65的矿蛛协战7.5秒，每只每秒造成16点伤害。")


def charged_creeper(hero, statuses):
    status = "charged_static_v6"
    statuses[status] = dict(name="感电", description="受到的伤害提高12%。可被净化解除。", kind="debuff",
                            mechanic="exposed", strength=.12, duration=60, color="#76E3F5", icon="COPPER_INGOT", stats={})
    hero["stats"]["attack_range"] = 2.5
    hero["resource"].update(max=100, regen=-3)
    s = hero["skills"]
    s["fuse"]["effects"][0]["amount"] = 18
    describe(s["fuse"], "雷电怒壳", "普攻与受击积攒怒气。高怒气时向最近的敌人落雷并使其感电。",
             "普攻命中获得18怒气并加速10%持续1秒，受击获得14怒气。怒气达到50时，每2秒对4格内最近的敌人造成26/34/42/50（+15%法术强度）点魔法伤害并感电3秒。")
    s["anger_hit"].update(name="静电弧", trigger="area", interval=40, area=dict(shape="sphere", anchor="fixed", radius=4, maxTargets=1),
                          condition=at_least("resource_at_least", 50), effects=[damage("magic", 26, 8, ap=.15), buff(status, .12, 60, "enemy")])
    q = s["spark"]
    q["area"].update(radius=2.2, duration=9, every=1)
    q["charge"] = dict(maxTicks=45, minMultiplier=1, maxMultiplier=2)
    q["effects"] = [damage("magic", 66, 20, ap=.36), buff("slow", .35, 20, "enemy"),
                    effect("chain_damage", "enemy", key="magic", amount=40, perRank=12, apRatio=.20,
                           requireHit=True, chainSecondaryOnly=True, condition=has(status))]
    describe(q, "感电爆", "蓄力炸开雷能，命中感电敌人会向其他敌人弹射电弧。",
             "预警0.4秒后伤害2.2格内敌人，造成66/86/106/126（+36%法术强度）点魔法伤害，并减速35%持续1秒。命中感电敌人时，额外弹射到最多两名其他敌人，造成40/52/64/76（+20%法术强度）点魔法伤害。蓄力2.25秒可使基础爆炸半径和伤害翻倍。")
    w = s["leap"]
    w.update(cooldown=7, cost=10, travel=dict(distance=4.5, ticks=8, arc=.12, impact="line"),
             area=dict(shape="line", anchor="fixed", length=5.85, radius=.7, width=1.4, delay=1, duration=12, every=1, hit="once", outline="#76E3F5"),
             effects=[buff("haste", .15, 20), damage("magic", 45, 15, ap=.28), buff(status, .12, 60, "enemy")])
    describe(w, "雷弧穿刺", "化身雷弧贯穿前方，伤害并感电路径上的敌人。",
             "向前突进最多5.85格，在宽1.4格的路径上造成45/60/75/90（+28%法术强度）点魔法伤害并感电3秒。自身获得15%加速持续1秒。")
    e = s["defuse"]
    e["cooldown"] = 10
    e["effects"][0].update(amount=95, perRank=20, apRatio=.25)
    for node in e["effects"]:
        if node.get("key") in ("charged_fuse_060", "mobarena:skills/charged_fuse"):
            node["condition"] = at_least("cast_resource_at_least", 85)
        if node.get("key") == "charged_fuse_060":
            node["duration"] = 100
    describe(e, "泄压雷盾", "泄放怒气换取白盾、黑盾与弹道格挡。高怒气时进入高压引信。",
             "净化软控制，获得95/115/135/155（+25%法术强度）点白盾和140点免控黑盾，持续3秒，再获得一次弹道格挡，持续2秒。额外排出30怒气。施放前怒气达到85时，进入高压引信5秒。")
    r = s["overload"]
    r["cooldown"] = 20
    r["effects"][0].update(amount=170, perRank=42, apRatio=.80, adRatio=0, scaling=dict(ownerMaxHealth=.08))
    r["effects"][2].update(amount=50, perRank=12, apRatio=.15, adRatio=0, scaling=dict(ownerMaxHealth=.08))
    describe(r, "天雷十字审判", "降下十字天雷。高压引信会破甲并重创外端的敌人。",
             "随身展开单臂长5格、宽1.8格的雷阵，2秒后造成170/212/254/296（+80%法术强度、+8%自身最大生命）点真实伤害并击退敌人。高压引信使敌人损失18点护甲3秒，至少3格外的目标改为拉向中心，追加50/62/74/86（+15%法术强度、+8%自身最大生命）点真实伤害。")
    statuses["charged_fuse_060"]["description"] = "强化天雷十字审判，削减目标护甲并拉扯外端敌人，追加真实伤害。"


def chicken_jockey(hero, statuses):
    hero["stats"]["attack_range"] = 2.6
    feather = "chicken_flock_v6"
    prey = "chicken_quarry_v6"
    statuses[feather] = dict(name="疾羽", kind="buff", mechanic="none", duration=8, maxStacks=5,
                            description="每层提高6%移速和10%攻速，最多五层。", color="#EABE6F", icon="FEATHER",
                            stats={"move_speed": .06, "attack_speed": .10}, percentStats=True)
    statuses[prey] = dict(name="战鸡集火", kind="mark", mechanic="mark", duration=60, description="附近战鸡优先攻击这名目标。",
                          color="#EABE6F", icon="FEATHER", stats={})
    s = hero["skills"]
    p = s["frenzy"]
    p.pop("condition", None)
    p.update(trigger="pulse", interval=5, cooldown=0,
             effects=[buff(feather, duration=8, summonStacks=dict(type="minecraft:chicken", radius=14, max=5))])
    describe(p, "疾羽风行", "自己的战鸡越多，移速与攻速越高。",
             "14格内每只由自己召唤的战鸡提高6%移速和10%攻速，最多计算五只。")
    q = s["lunge"]
    q.update(cooldown=6, travel=dict(distance=2, ticks=5, arc=.15, impact="landing"),
             area=dict(shape="sphere", anchor="fixed", radius=2.2, delay=5, duration=6, hit="once", outline="#EABE6F"),
             effects=[damage("physical", 48, 16, ad=.45), buff("slow", .25, 20, "enemy"), buff(prey, duration=60, target="enemy")])
    describe(q, "三连啄", "短距扑咬并给战鸡标记集火目标。可连放三段。",
             "向前突进最多2格后，伤害落点2.2格内敌人，造成48/64/80/96（+45%攻击力）点物理伤害，减速25%持续1秒，并让战鸡优先围攻目标。3.5秒内可连用三段。")
    w = s["rend"]
    w.update(cooldown=9, healthCost=35)
    w["effects"][0]["summon"]["targetPriorityBuff"] = prey
    describe(w, "唤鸡围堵", "支付生命召出三只战鸡，围攻敌人并提高自身攻速与移速。",
             "支付35点生命，召唤三只战鸡协战7秒。每只生命60，每0.8秒可造成18点物理伤害。")
    e = s["ironhide"]
    e["effects"][0]["summon"].update(health=45)
    e["effects"] = [e["effects"][0], effect("cleanse", key="soft"), buff("haste", .30, 36)]
    describe(e, "金蝉脱骑", "抛下僵尸假骑吸引火力，同时净化并加速脱身。",
             "原地留下一具生命45的僵尸假身，持续4秒，假身不会进攻。净化自身软控制并获得30%加速，持续1.8秒。")
    r = s["carrion"]
    summon = r["effects"][-1]
    summon["summon"].update(health=85, damage=22, intervalTicks=15, targetPriorityBuff=prey)
    r.update(cooldown=17, area=dict(shape="sphere", anchor="ground", radius=3, range=8, delay=8, duration=9, hit="once", outline="#EABE6F"),
             effects=[damage("physical", 70, 25, ad=.45), buff("slow", .30, 24, "enemy"), summon])
    describe(r, "战鸡大狂潮", "向选定地面发出冲锋号令，减速敌人并召出四只强化战鸡。",
             "在8格内选地，对落点3格内敌人造成70/95/120/145（+45%攻击力）点物理伤害，减速30%持续1.2秒。召唤四只强化战鸡协战9秒，每只生命85，每0.75秒可造成22点物理伤害。")


def drowned(hero):
    hero["stats"]["attack_range"] = 3.6
    hero["resource"].update(max=105, regen=3.5, initial=105)
    s = hero["skills"]
    wet = dict(type="any", children=[dict(type="surface_tag", subject="self", key="mobarena:roster/reef"),
                                    dict(type="in_water"), dict(type="own_area", key="drowned_tide_v6")])
    tide = "drowned_tide_v6"
    s[tide] = dict(name="潮汐区", summary="掷锚和返潮留下短暂水迹。", description="溺尸站在潮汐区内可以巡礁。",
                   trigger="linked_area", area=dict(shape="sphere", anchor="fixed", radius=2.5, duration=80, every=80, outline="#70D4CE"),
                   effects=[effect("visual", key="drowned_hit")])
    p = s["shoal"]
    p["condition"] = wet
    p["effects"][0].update(amount=10, perRank=0)
    p["effects"][-1].update(amount=.20, duration=30)
    describe(p, "巡礁", "水体、海晶礁石和自身的潮汐区都可加速回复法力。",
             "在水中、海晶礁石上或自身潮汐区内，每2秒回复10点法力，获得短暂水下呼吸与持续1.5秒的20%加速。")
    q = s["tines"]
    q["linkedPassive"] = tide
    q["effects"][1].update(amount=54, perRank=16, adRatio=.40)
    q["effects"][2]["duration"] = 15
    q["effects"][-1].update(oncePerCast=True, onceAcrossTargets=True)
    describe(q, "掷锚戟", "投掷锚戟拉拢并缠绕敌人，留下潮汐区。可储存三次。",
             "在10格内选定半径2.5格区域，0.4秒后拉拢敌人，造成54/70/86/102（+40%攻击力）点物理伤害，缠绕0.75秒，留下4秒潮汐区。命中使「返潮护盾」剩余冷却缩短1.5秒。")
    w = s["riptide"]
    w.update(travel=dict(distance=3.5, ticks=6, arc=.2, impact="landing"),
             area=dict(shape="sphere", anchor="fixed", radius=1.5, delay=6, duration=7, hit="once", outline="#70D4CE"),
             effects=[buff("haste", .20, 24, condition=wet), buff("slow", .20, 16, "enemy")])
    describe(w, "激流突", "可连续两段突进，减速落点附近敌人。在水岸更灵活。",
             "向前突进最多3.5格，落点1.5格内的敌人减速20%持续0.8秒。在水中、礁石或潮汐区获得短暂加速。4秒内可用两段。")
    e = s["shore"]
    e["linkedPassive"] = tide
    e["area"]["radius"] = 3.8
    for node in e["effects"]:
        if node["type"] == "heal":
            node.update(amount=42, perRank=14, apRatio=.22)
    e["effects"][-1] = shield("black", 130, 60, "ally")
    describe(e, "返潮护盾", "击退近敌，治疗并净化队友，为队友施加免控黑盾。",
             "召出3.8格返潮击退敌人，留下4秒潮汐区。自身与近处队友净化软控制并回复42/56/70/84（+22%法术强度）点生命。队友另获得130点免控黑盾，持续3秒。")
    r = s["surge"]
    r["effects"] = [effect("chain_damage", "enemy", key="magic", amount=72, perRank=20, apRatio=.42,
                            chainBuffs=[dict(key="slow", amount=.35, duration=30), dict(key="resource_drain", amount=6, duration=60)])]
    describe(r, "引雷三叉戟", "引导雷暴轮番弹射敌人，减速并流失资源。",
             "引导3秒，每0.75秒发出一轮雷击，可在最多三名敌人间弹射。每轮造成72/92/112/132（+42%法术强度）点魔法伤害，减速35%持续1.5秒，并流失资源3秒。受击或硬控可打断引导。")


def spider(hero, statuses):
    hero["stats"]["attack_range"] = 2.7
    hero["resource"].update(max=90, regen=6, initial=90)
    ready = "spider_ambush_v6"
    statuses[ready] = dict(name="伏击", kind="buff", mechanic="none", duration=60,
                           description="下一次普攻额外造成物理伤害。", color="#D5817A", icon="SPIDER_EYE", stats={})
    s = hero["skills"]
    p = s["feet"]
    p["condition"] = dict(type="wall_nearby", key="mobarena:roster/climb")
    if len(p["effects"]) == 1:
        p["effects"].append(buff(ready, duration=80))
    describe(p, "攀壁", "贴墙潜行可攀升，攀壁或潜行后可强化下一次普攻。",
             "贴近可攀爬墙面并潜行时，可短暂沿墙攀升。攀壁或潜行结束后的3秒内，下一次普攻额外造成36/48/60/72（+25%攻击力）点物理伤害。")
    s["ambush_hit_v6"] = dict(name="伏击", summary="现身后的第一击造成额外物理伤害。",
                              description="普攻附加36/48/60/72（+25%攻击力）点物理伤害。", trigger="attack", passiveRanked=True,
                              condition=has(ready, "self"), effects=[damage("physical", 36, 12, ad=.25), effect("remove_buff", key=ready)])
    q = s["pounce"]
    q.update(travel=dict(distance=2.8, ticks=6, impact="landing", arc=.30))
    q["area"].update(anchor="fixed", range=2.8)
    q["effects"] = [damage("physical", 62, 18, ad=.45), buff("grounded", .25, 22, "enemy"), buff("lifesteal", .18, 40)]
    describe(q, "伏檐扑", "两段扑咬，落点伤害并限制敌人位移。",
             "向前突进最多2.8格，落地时伤害2格内的敌人，造成62/80/98/116（+45%攻击力）点物理伤害，残废1.1秒。自身获得18%吸血，持续2秒。4秒内可连用两段。")
    w = s["spool"]
    w["effects"][1]["duration"] = 16
    describe(w, "抽丝缚", "抽丝扯近目标、缠绕并标记。可储存三次。",
             "向自身拉近目标，缠绕0.8秒并标记3秒。标记可使潜行目标现身。")
    e = s["molt"]
    e["effects"][1]["amount"] = 3.4 / 4.8
    e["effects"][2].update(amount=40, perRank=14)
    e["effects"][6]["duration"] = 36
    if not any(node.get("key") == ready for node in e["effects"]):
        e["effects"].append(buff(ready, duration=96))
    describe(e, "金蝉空蜕", "留下假身后净化、带盾跃退并潜行。",
             "原地留下一具生命45的假身，存续5秒。净化软控制，向后跃出最多3.4格并获缓降。获得40/54/68/82点白盾2秒、15%加速1秒和潜行1.8秒。现身后可用伏击强化普攻。")
    r = s["snare"]
    r["area"].update(radius=.75, width=1.5)
    r["effects"][0].update(amount=88, perRank=22, adRatio=.48)
    r["effects"][1]["duration"] = 16
    r["effects"][2]["duration"] = 32
    describe(r, "天罗大蛛网", "拖拽布下狭长蛛网，缠绕并残废敌人。",
             "在8格内拖拽最长12格、宽1.5格的蛛网。预警0.55秒后造成88/110/132/154（+48%攻击力）点物理伤害，并缠绕0.8秒、残废1.6秒。")


def update(catalog):
    h, statuses = catalog["professions"], catalog["buffs"]
    warden(h["warden"], statuses)
    bee(h["bee"], statuses)
    blaze(h["blaze"], statuses)
    cave_spider(h["cave_spider"])
    charged_creeper(h["charged_creeper"], statuses)
    chicken_jockey(h["chicken_jockey"], statuses)
    drowned(h["drowned"])
    spider(h["spider"], statuses)
