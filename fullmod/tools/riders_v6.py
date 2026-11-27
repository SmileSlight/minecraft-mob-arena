"""Update the shipped catalog and split records for the two v6 riders."""

import json
from pathlib import Path

DATA = Path(__file__).resolve().parents[1] / "src/main/resources/data/mobarena/mobarena"
FORM = "horse_dismounted_v6"


def effect(kind, target="self", **options):
    return {"type": kind, "target": target, **options}


def buff(key, amount=0, duration=0, target="self"):
    return effect("buff", target, key=key, amount=amount, duration=duration)


def damage(amount, per_rank, ratio, kind="physical"):
    return effect("damage", "enemy", key=kind, amount=amount, perRank=per_rank, adRatio=ratio)


def shield(amount, duration, kind="universal"):
    return effect("shield", amount=amount, duration=duration, shieldType=kind)


def area(radius, delay, duration, every=1, hit="once", **options):
    return {"shape": "sphere", "anchor": "fixed", "radius": radius,
            "delay": delay, "duration": duration, "every": every, "hit": hit, **options}


def line(length, reach, duration, every=1, hit="once"):
    return area(.9, 12, duration, every, hit, shape="line", width=1.8, height=2.4,
                length=length, range=reach)


def set_skill(hero, key, name, summary, description, slot, cooldown, cost, effects, **options):
    skill = hero["skills"][key]
    for field in ("area", "charge", "charges", "recast", "channel", "drag", "healthCost",
                  "condition", "travel"):
        skill.pop(field, None)
    skill.update(name=name, summary=summary, description=description, slot=slot,
                 cooldown=cooldown, cost=cost, effects=effects, **options)


def horse(hero):
    hero["description"] = "亡灵重装枪骑兵。伏身策马时能把速度化为矛锋，失势便弃鞍留下空马，再跨骑杀回战场。"
    hero["stats"]["attack_range"] = 3.5
    hero["riderInertia"] = True
    set_skill(hero, "soot", "雷蹄惯性",
              "骑乘奔跑积累势能。额外移速会提高攻击力，满势后的首次普攻或冲撞破甲。",
              "骑乘持续奔跑时积累驰骋势能。满势时攻击力至少提高10%，额外移速与角色等级可将加成提高到35%。\n"
              "满势后首次普攻或骑乘冲撞命中会消耗势能，降低目标12点护甲，持续2.5秒。",
              0, 0, 0, [])
    set_skill(hero, "edge", "马上旋矛扫", "策马旋矛横扫外环。移动时也能蓄力，扩大伤害与范围。",
              "挥动骨矛扫过内圈半径1.5格、外圈半径3.6格的环带，预警0.3秒。\n"
              "敌人受到65/85/105/125（+60%攻击力）点物理伤害，护甲降低16点，持续3秒。\n"
              "最多蓄力1.8秒，伤害和范围最多提高至1.8倍。蓄力时可以移动。",
              1, 5.5, 8, [damage(65, 20, .6), buff("armor_break", 16, 60, "enemy")],
              input="instant_area", area=area(3.6, 6, 8, shape="ring", innerRadius=1.5, outline="#A9D8EE"),
              charge=dict(maxTicks=36, minMultiplier=1, maxMultiplier=1.8, scaleRadius=True),
              condition=dict(type="not", children=[dict(type="buff", key=FORM)]))
    set_skill(hero, "scabbard", "骨马踏阵", "跨上战马短途踏阵，可在短窗口内再冲一次。",
              "重新上马并向前突进最多6.5格。落地冲撞附近敌人，造成35/48/61/74（+30%攻击力）点物理伤害，减速25%持续0.8秒。\n"
              "自身获得55点白盾1.5秒、加速25%持续1.8秒，并蓄满雷蹄势能。4秒内可再冲一次，每次独立扣费。",
              2, 9, 10, [shield(55, 30), buff("haste", .25, 36), damage(35, 13, .3), buff("slow", .25, 16, "enemy")],
              input="instant_area", area=area(2, 6, 7, outline="#A9D8EE"),
              recast=dict(count=2, windowTicks=80),
              travel=dict(distance=6.5, ticks=6, arc=.45, impact="landing", restoreForm=FORM))
    set_skill(hero, "sidestep", "弃鞍疑阵",
              "翻身下马并净化软控制。空鞍战马假身继续前冲，被击毁会释放骨霜。",
              "骑手下马2秒，解除软控制，并加速35%持续2秒。施放骨马踏阵或雷暴绝命骑冲可提前上马。\n"
              "空鞍战马向前奔出，存续5秒，生命值65。敌人击毁假身时，2.5格内的敌人减速30%持续1秒。",
              3, 10, 9, [buff(FORM, duration=40), effect("cleanse", key="soft"), buff("haste", .35, 40),
                          effect("summon", key="minecraft:skeleton_horse", count=1, duration=100, oncePerCast=True,
                                 summon=dict(behavior="decoy", health=65, damage=0, range=12, intervalTicks=20,
                                             spawnAhead=1.5, rushTicks=20, deathSlowRadius=2.5)),
                          effect("visual", key="bone_sparks", duration=15)],
              input="instant_buff")
    set_skill(hero, "sentence", "雷暴绝命骑冲",
              "重新跨骑，沿标出的雷暴战线贯穿敌阵，造成真实伤害并击退敌人。",
              "重新上马，在10格内拖出最长15格、宽1.8格的战线。预警0.6秒后沿战线冲锋。\n"
              "沿途敌人各受105/135/165/195（+35%攻击力）点真实伤害并被击退。掩体会截断实际冲锋。",
              4, 20, 22, [damage(105, 30, .35, "true"), effect("knockback", "enemy", amount=1.2)],
              input="aimed", area=line(15, 10, 39), drag=dict(startRange=10, maxLength=15),
              travel=dict(ticks=18, arc=.12, impact="line", restoreForm=FORM))


def spider(hero):
    hero["description"] = "骷髅骑手与暗影猎蛛协同作战。骑手追射被蛛网制住的敌人，巨蛛攀墙跃迁、吐出护卫和伏击蛛网。"
    any_control = {"type": "any", "children": [{"type": "buff", "subject": "target", "key": key}
                                              for key in ("root", "tether", "slow")]}
    set_skill(hero, "notch", "人蛛协猎", "连续追射受困目标，并借猎蛛攀墙抢占高点。",
              "普攻命中被禁锢、缠绕或减速的敌人时，追加20/28/36/44（+15%攻击力）点物理伤害，并回复8点能量。每1.5秒可触发一次。\n"
              "贴近可攀墙面时按下潜行，可攀升1秒。攀升每4秒可触发一次。",
              0, 1.5, 0, [damage(20, 8, .15), effect("resource", amount=8)], condition=any_control)
    hero["skills"]["wall_ride_v6"] = dict(
        name="猎蛛攀壁", summary="贴近墙面按下潜行，猎蛛可短暂攀升。", description="贴墙时开始潜行，向上攀升1秒。",
        trigger="sneak", slot=0, maxRank=1, requiredLevel=1, levelStep=5, cooldown=4,
        cost=0, interval=20, condition=dict(type="wall_nearby", key="mobarena:roster/climb"),
        effects=[effect("function", key="mobarena:skills/roster/spider/climb")])
    path = hero["skills"]["shaft"]["area"]
    path.update(penetrationPerLeg=True, outline="#B697BE")
    set_skill(hero, "shaft", "缚网折箭", "骨箭穿透并折返，两段都能禁锢目标。",
              "射出碰撞半径0.8格的缚网折箭，飞行8格后折返。去回程各可命中两名敌人，第二次命中保留75%伤害。\n"
              "每次命中造成50/66/82/98（+36%攻击力）点物理伤害，并禁锢0.75秒。储存2次，每7秒回复1次。",
              1, 5, 10, [damage(50, 16, .36), buff("root", duration=15, target="enemy")],
              input="aimed", area=path, charges=dict(max=2, rechargeSeconds=7))
    set_skill(hero, "shove", "蛛群吐卫", "巨蛛向前吐出两只护卫蜘蛛，协助拦截靠近的敌人。",
              "召唤两只护卫蜘蛛，存续8秒，每只生命100。护卫每秒撕咬一名附近敌人，造成20点物理伤害并减速20%，持续0.8秒。",
              2, 11, 10, [effect("summon", key="minecraft:spider", count=2, duration=160, oncePerCast=True,
                                 summon=dict(behavior="guard", health=100, damage=20, range=12, intervalTicks=20,
                                             spawnAhead=1.8, hitSlow=.20))], input="instant_buff")
    set_skill(hero, "draw", "蛛跃换位", "载着骑手弧线跃迁，在起跳处留网，并撑起物理护盾。",
              "猎蛛向前跃出最多5格，可翻过低矮障碍。起跳处留下半径1.8格的粘网，维持1.5秒，减速踏入的敌人25%。\n"
              "人蛛获得55点物理盾，持续1.2秒。4秒内可再次跃迁，每次独立扣费。",
              3, 11, 12, [shield(55, 24, "physical") | {"oncePerCast": True},
                          buff("slow", .25, 8, "enemy")], input="instant_area",
              area=area(1.8, 0, 30, 5, "repeat", outline="#B697BE"),
              recast=dict(count=2, windowTicks=80), travel=dict(distance=5, ticks=9, arc=1.35, impact="field"))
    set_skill(hero, "palisade", "绝路天罗围猎", "沿标出的蛛网带围猎，在网中的敌人持续受伤和减速。",
              "在8格内拖出最长12格、宽1.8格的蛛网带。预警0.6秒后生效，持续3秒，每秒结算一轮。\n"
              "每轮造成36/46/56/66（+22%攻击力）点物理伤害，并减速45%持续1.5秒。",
              4, 17, 22, [damage(36, 10, .22), buff("slow", .45, 30, "enemy")],
              input="aimed", area=line(12, 8, 72, 20, "repeat"), drag=dict(startRange=8, maxLength=12))


def configure_riders(catalog):
    horse(catalog["professions"]["skeleton_horse_rider"])
    spider(catalog["professions"]["spider_jockey"])
    catalog["buffs"][FORM] = dict(name="弃鞍步战", description="骨马隐藏。2秒后或再次施放骨马踏阵、雷暴绝命骑冲时上马。",
                                  kind="form", mechanic="none", maxStacks=1, duration=40,
                                  stats={}, visual="", color="#A9D8EE", icon="SADDLE", priority=40,
                                  tenacity=False, interval=20)


def write(path, value, compact=False):
    mode = {"separators": (",", ":")} if compact else {"indent": 2}
    path.write_text(json.dumps(value, ensure_ascii=False, **mode) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    default = DATA / "catalog/default.json"
    catalog = json.loads(default.read_bytes())
    configure_riders(catalog)
    for key in ("skeleton_horse_rider", "spider_jockey"):
        write(DATA / "professions" / (key + ".json"), catalog["professions"][key])
    write(DATA / "statuses" / (FORM + ".json"), catalog["buffs"][FORM])
    write(default, catalog, compact=True)
