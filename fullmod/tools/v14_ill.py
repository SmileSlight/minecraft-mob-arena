"""Author the four v14 spellcaster kits. Only write the individual professions."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PROF = ROOT / "src/main/resources/data/mobarena/mobarena/professions"
SLOTS = ("passive", "q", "w", "e", "r")


def source(name):
    return json.loads((PROF / (name + ".json")).read_text(encoding="utf-8"))


def base(key, name, description, icon, weapon, model, color, family, sound_ids, stats, growth,
         template="stray", mana=0, regen=0):
    # Only inherit common progression, unmodified base stats and presentation defaults.
    hero = source(template)
    data = {k: hero[k] for k in ("weapon", "presentation", "progression", "stats", "growth", "combatRadii")}
    data.update(id=key, name=name, description=description, icon=icon, hidden=False, skins=[key],
                passiveId="passive", skills={}, attackVisual=key + "_hit")
    data["stats"].update(stats)
    data["growth"].update(growth)
    data["stats"].update(mana=mana, mana_regen=regen if mana else 0)
    cap = mana or 100
    data["resource"] = dict(type="mana" if mana else "energy", max=cap, initial=cap, regen=regen)
    w = data["weapon"]
    w.update(name=weapon, model=model, range=stats["attack_range"])
    w["presentation"]["frameProfile"].update(soundFamily=family, origin="weapon", windupSource="basic")
    data["sounds"] = {k: "minecraft:entity." + v for k, v in zip(("windup", "release", "hit", "cast"), sound_ids)}
    data["sounds"].update(kill=f"minecraft:entity.{key}.death", cancel="minecraft:block.tripwire.click_off")
    pres = data["presentation"]
    pres.pop("appearance", None)
    pres["hurtMaterialSound"] = f"minecraft:entity.{key}.hurt"
    pres["feedback"]["groundAnchor"]["color"] = color
    pres["feedback"]["soundLayers"].update(cast=data["sounds"]["release"], transient=data["sounds"]["hit"])
    if key == "vex":
        pres["hover"] = dict(enabled=True, height=.42, bobAmplitude=.04, bobPeriodTicks=58)
        pres["hurtProfile"] = "floating_hover"
        data["combatRadii"].update(hit=.55, selection=.9)
    return data


def trait(hero, name, summary, description, cooldown, effects, trigger="attack", **settings):
    pres = source("bee")["skills"]["nectar"]["presentation"]
    pres["frameProfile"].update(soundFamily=hero["weapon"]["presentation"]["frameProfile"]["soundFamily"], origin="weapon")
    if trigger == "attack":
        settings["hostileTrigger"] = True
    hero["skills"]["passive"] = dict(name=name, summary=summary, description=description,
        slot=0, maxRank=4, requiredLevel=1, levelStep=5, cooldown=cooldown, cost=0, interval=20,
        trigger=trigger, presentation=pres, effects=effects, **settings)


def cast(hero, key, name, summary, description, cost, cd, step, windup, active, recovery,
         tier, sound, effects, area=None, move=.75, origin="weapon", **settings):
    slot = SLOTS.index(key)
    ultimate = key == "r"
    delay = area and area["delay"] > 0
    if area:
        area.setdefault("outline", hero["presentation"]["feedback"]["groundAnchor"]["color"])
        settings["area"] = area
    settings.setdefault("input", "instant_area" if area else "instant_buff")
    action = dict(windupTicks=windup, activeTicks=active, cancelableTicks=4, bufferTicks=3,
        windupMs=windup * 50, activeMs=active * 50, logicRecoveryMs=min(150, recovery * 50),
        animRecoveryMs=recovery * 50, cancelableMs=200, bufferMs=150,
        windupMoveSpeedMult=move, interruptibleBy="HARD_CC_ONLY" if ultimate else "STANDARD",
        interruptCooldownTicks=40, earlyDash="travel" in settings or key == "r" and hero["id"] == "vex",
        feedbackTier=tier, soundFamily=hero["weapon"]["presentation"]["frameProfile"]["soundFamily"],
        origin=origin, windupSource="area" if delay else "cast")
    impact = {"heavy": 55, "utility": 0, "light": 15, "normal": 26, "control": 36}[tier]
    pres = dict(castWindup=0 if delay else windup, castRecovery=recovery, castAim="accept", frameProfile=action,
                feedback=dict(hitstopMs=impact, cameraShake=dict(durationMs=90 if impact else 0, amplitude=impact/1000)))
    hero["skills"][key] = dict(slot=slot, maxRank=3 if ultimate else 5, requiredLevel=6 if ultimate else 1,
        levelStep=5 if ultimate else 2, name=name, summary=summary, description=description,
        trigger="cast", cooldown=cd, cooldownPerRank=step, cost=cost, interval=20, effects=effects,
        presentation=pres, sounds={"release": "minecraft:entity." + sound}, **settings)


def region(radius, delay=0, reach=None, shape="sphere", anchor="fixed", **params):
    area = dict(shape=shape, anchor=anchor, radius=radius, delay=delay, hit="once", every=1, duration=delay + 1)
    if reach is not None:
        area.update(anchor="ground", range=reach)
    area.update(params)
    return area


def dmg(amount, per_rank, ad=0, ap=0, kind="magic", **extra):
    return dict(type="damage", target="enemy", amount=amount, perRank=per_rank, key=kind, adRatio=ad, apRatio=ap, **extra)


def buff(key, ticks, amount=0, target="enemy", **extra):
    return dict(type="buff", target=target, key=key, amount=amount, duration=ticks, **extra)


def status(key, own=False, subject="target"):
    return dict(type="owned_buff" if own else "buff", subject=subject, key=key, value=1)


def evoker():
    h = base("evoker", "唤魔者", "以獠牙封锁走位的召唤法师。普攻蚀穿魔抗，再放出恼鬼追猎。留着环牙对付切入者，或先用大阵聚敌再以长牙贯穿。",
             "TOTEM_OF_UNDYING", "缄誓牙杖", "bone", "#7DD1AD", "evocation",
             ("evoker.prepare_attack", "evoker.cast_spell", "evoker_fangs.attack", "evoker.prepare_summon"),
             dict(health=708, attack_damage=50, ability_power=55, armor=24, magic_resist=29,
                  attack_speed=.74, move_speed=.099, attack_range=7.8, health_regen=1.5),
             dict(health=34, attack_damage=2.4, ability_power=6.2, armor=1.1, magic_resist=1,
                  attack_speed=.012, health_regen=.035, mana=6), mana=124, regen=4.75)
    trait(h, "破咒契印", "普攻削减魔抗，令獠牙和恼鬼更具威胁。",
          "普攻命中使敌人魔抗降低8/10/12/14点，持续3.5秒。每3秒至多触发一次。",
          3, [buff("mr_break", 70, 8, perRank=2)])
    cast(h, "q", "地脊穿牙", "沿地面召出一列獠牙，对已被自己削减魔抗的敌人追加伤害。",
         "0.3秒后，长9格、宽1.65格的獠牙造成58/77/96/115/134（+58%法强）点魔法伤害。已受自己破咒契印影响的敌人额外受到22/31/40/49/58（+18%法强）点魔法伤害。",
         14, 7, -.5, 6, 3, 6, "normal", "evoker_fangs.attack",
         [dmg(58, 19, ap=.58), dmg(22, 9, ap=.18, condition=status("mr_break", True))],
         region(.825, 6, shape="line", length=9, width=1.65, originHeight=.25), input="aimed")
    cast(h, "w", "双魂递令", "召唤两只恼鬼追击敌人，优先攻击英雄和被自己刻印的目标。",
         "指定8.5格内的地面，0.25秒后在落点两侧各召出1只恼鬼，存续5秒。每只拥有165点生命，每1.1秒可近身攻击一次，造成12/17/22/27/32（+7.5%法强）点魔法伤害。优先追击敌方英雄，同类优先选择带有自己契印的目标。",
         22, 16, -1, 5, 3, 7, "utility", "evoker.prepare_summon",
         [dict(type="summon", target="self", key="minecraft:vex", count=2, duration=100, oncePerCast=True,
               amount=12, perRank=5, apRatio=.075,
               summon=dict(behavior="attack", health=165, damageType="magic", range=12, intervalTicks=22,
                           targetPriorityBuff="mr_break"))],
         region(1.8, 5, 8.5), input="aimed")
    cast(h, "e", "闭颚之环", "在脚下唤出咬合的兽颚，禁锢靠近的敌人。",
         "0.25秒后，施法位置周围3.4格内的敌人受到40/52/64/76/88（+28%法强）点魔法伤害并被禁锢0.95秒。",
         18, 14, -.75, 5, 2, 6, "control", "evoker_fangs.attack",
         [dmg(40, 12, ap=.28), buff("root", 19)], region(3.4, 5), origin="feet")
    cast(h, "r", "万齿归墟", "召唤巨颚，将范围内的敌人拖向中心并减速。",
         "在9格内指定半径3.5格的区域。0.65秒后，巨颚合拢造成150/228/306（+80%法强）点魔法伤害，将敌人拉向中心并使其减速42%，持续1.5秒。",
         34, 68, -7, 13, 4, 9, "heavy", "evoker_fangs.attack",
         [dmg(150, 78, ap=.8), dict(type="pull", target="enemy", amount=.38), buff("slow", 30, .42)],
         region(3.5, 13, 9), input="aimed", move=.55)
    return h


def vex():
    h = base("vex", "恼鬼", "来回穿阵的近战刺客。先以绯翼撕开护甲，再绕背回斩，争取第二次突进。虚化时能避开物理反击并斩出双刃，显形后靠连续普攻续命。",
             "IRON_SWORD", "绯痕裂刃", "iron_sword", "#82D4F5", "vex",
             ("vex.charge", "player.attack.sweep", "player.attack.crit", "vex.charge"),
             dict(health=706, attack_damage=67, ability_power=0, armor=25, magic_resist=32,
                  attack_speed=.8, move_speed=.107, attack_range=2.85, health_regen=1.5),
             dict(health=36, attack_damage=4.1, armor=1.3, magic_resist=1.1, attack_speed=.019, health_regen=.04),
             template="phantom", regen=7)
    trait(h, "索魂三击", "每第三次普攻命中汲走敌人的生命。",
          "每第3次普攻命中额外造成10/16/22/28（+12%攻击力）点魔法伤害，并回复14/19/24/29（+10%攻击力）点生命。",
          0, [dmg(10, 6, ad=.12), dict(type="heal", target="self", amount=14, perRank=5, adRatio=.1)], attackEvery=3)
    cast(h, "q", "绯翼穿阵", "向前疾掠，撕开沿途敌人的护甲。",
         "向前突进至多4.5格，对沿途1.25格内的敌人造成52/70/88/106/124（+65%攻击力）点物理伤害并削减8/10/12/14/16点护甲，持续3秒。每名敌人只受一次打击。",
         18, 9, -.5, 2, 6, 5, "normal", "vex.charge",
         [dmg(52, 18, ad=.65, kind="physical"), buff("armor_break", 60, 8, perRank=2, requireHit=True)],
         region(1.25, anchor="follow", duration=7), input="aimed", move=1,
         travel=dict(distance=4.5, impact="field", ticks=6, arc=.12))
    cast(h, "w", "薄暮相位", "暂时虚化，避开物理伤害并强化寒刃，代价是不能普攻且更怕魔法。",
         "进入虚无1.15秒，期间免疫物理伤害、无法普攻，承受的魔法伤害提高20%。同时移速提高24/27/30/33/36%，持续1.6秒。",
         16, 15, -1, 2, 2, 5, "utility", "vex.ambient",
         [buff("ethereal", 23, .2, "self"), buff("haste", 32, .24, "self", perRank=.03)],
         move=1, origin="wing")
    cast(h, "e", "寒魄交剪", "横扫前方减速敌人，虚无中出手会追加一记幽刃。",
         "对前方4格、100°扇形内的敌人造成48/64/80/96/112（+60%攻击力）点物理伤害，并减速35%，持续1.25秒。若命中时自身处于虚无，追加30/40/50/60/70（+28%攻击力）点魔法伤害。",
         20, 9.5, -.5, 4, 2, 6, "normal", "player.attack.sweep",
         [dmg(48, 16, ad=.6, kind="physical"), buff("slow", 25, .35),
          dmg(30, 10, ad=.28, condition=status("ethereal", subject="self"))],
         region(1, shape="cone", length=4, angle=100, originHeight=.9), input="aimed")
    cast(h, "r", "绯痕回斩", "闪到敌人背后刺出一剑。命中被自己穿阵破甲的敌人时追加魔法伤害，并缩短穿阵冷却。",
         "锁定7.5格内的敌人，闪至其背后造成105/170/235（+85%攻击力）点物理伤害。若命中时目标仍受到自己绯翼穿阵的破甲效果，追加50/85/120点魔法伤害，绯翼穿阵剩余冷却缩短3秒。",
         24, 62, -7, 4, 3, 8, "heavy", "vex.charge",
         [dict(type="blink_strike", key="physical", target="enemy", amount=105, perRank=65, adRatio=.85),
          dmg(50, 35, condition=status("armor_break", True), requireHit=True),
          dict(type="cooldown", target="self", key="q", recipient="self", seconds=3, requireHit=True,
               oncePerCast=True, condition=status("armor_break", True))],
         targetRange=7.5, input="aimed")
    return h


def illusioner():
    h = base("illusioner", "幻术师", "以镜面和假身扰乱敌人的射手。用第三支箭或退步时的闪光致盲，再射出破镜之箭。大阵能锁住追兵，给自己留下拉弓的空隙。",
             "BOW", "折光弦月", "bow", "#AB8CF0", "mirror",
             ("illusioner.prepare_blindness", "arrow.shoot", "arrow.hit_player", "illusioner.cast_spell"),
             dict(health=655, attack_damage=61, ability_power=0, armor=23, magic_resist=28,
                  attack_speed=.87, move_speed=.099, attack_range=8.7, health_regen=1.4),
             dict(health=32, attack_damage=4.15, armor=1.05, magic_resist=.9, attack_speed=.024,
                  health_regen=.03, mana=5), mana=110, regen=4.5)
    trait(h, "虚实三弦", "每第三次普攻命中令目标致盲，并追加魔法伤害。",
          "每第3次普攻命中额外造成12/20/28/36（+15%攻击力）点魔法伤害，并致盲目标0.4秒。",
          0, [dmg(12, 8, ad=.15), buff("blind", 8)], attackEvery=3)
    cast(h, "q", "穿镜矢", "射出贯穿敌阵的箭矢，击中致盲目标时镜片碎裂，追加伤害。",
         "射出一支飞行10格的镜矢，至多命中3名敌人。每人受到50/68/86/104/122（+72%攻击力）点物理伤害。若目标已被致盲，再造成24/33/42/51/60（+25%攻击力）点魔法伤害。",
         12, 7.5, -.5, 4, 2, 5, "light", "arrow.shoot",
         [dmg(50, 18, ad=.72, kind="physical"), dmg(24, 9, ad=.25, condition=status("blind"))],
         region(.45, anchor="projectile", originHeight=1.1, speed=1, duration=11,
                projectile=dict(blockByActors=True, blockByWalls=True, hitPlayers=True, hitMobs=True,
                                penetration=2, falloff=1)), input="aimed")
    cast(h, "w", "镜中替身", "留下一道向前奔跑的假身，本体短暂隐身并加速。",
         "在原地留下拥有150点生命的假身，朝指定方向奔跑至多15格，最多存在3秒。自身隐身1.3秒，普攻或施法提前现身。同时获得20/24/28/32/36%加速，持续1.5秒。",
         18, 17, -1, 2, 2, 6, "utility", "illusioner.mirror_move",
         [dict(type="summon", target="self", key="minecraft:skeleton", count=1, duration=60, oncePerCast=True,
               summon=dict(behavior="decoy", health=150, damage=0, range=8, intervalTicks=20, atCaster=True,
                           appearance="owner_costume", rushTicks=60, fireImmune=True)),
          buff("invisible", 26, target="self"), buff("haste", 30, .2, "self", perRank=.04)],
         input="aimed", move=1, origin="body")
    cast(h, "e", "逆光退幕", "后撤并向前掷出镜片，使敌人致盲、减速。",
         "后撤至多3.2格，闪光使出手处前方5格、100°扇形内的敌人受到38/51/64/77/90（+40%攻击力）点魔法伤害，致盲0.8秒并减速30%，持续1.3秒。",
         16, 14, -.75, 3, 3, 6, "control", "illusioner.cast_spell",
         [dmg(38, 13, ad=.4), buff("blind", 16), buff("slow", 26, .3),
          dict(type="recoil", target="self", amount=3.2 / 4.8, verticalLift=.12)],
         region(1, shape="cone", length=5, angle=100, originHeight=1), input="aimed", move=1)
    cast(h, "r", "千面囚廊", "布下镜阵，镜壁碎裂时禁锢敌人，靠近中心承受更高伤害。",
         "在9格内指定半径3.6格的区域。0.6秒后镜阵破裂，造成135/205/275（+95%攻击力）点物理伤害并禁锢敌人1秒。越靠近中心伤害越高，最多提高30%。",
         32, 68, -7, 12, 4, 9, "heavy", "illusioner.cast_spell",
         [dmg(135, 70, ad=.95, kind="physical", centerDamageBonus=.3), buff("root", 20)],
         region(3.6, 12, 9), input="aimed", move=.6)
    return h


def witch():
    h = base("witch", "女巫", "投掷药剂的战地医师。以毒雾拖慢追兵，趁毒性未散将其推开并封住法术。救治残血队友可获得更高收益，持久团战则靠药池守住阵地。",
             "BREWING_STAND", "蔷薇蒸馏杖", "blaze_rod", "#94D64B", "brew",
             ("witch.drink", "witch.throw", "splash_potion.break", "splash_potion.throw"),
             dict(health=735, attack_damage=50, ability_power=45, armor=25, magic_resist=30,
                  attack_speed=.75, move_speed=.1, attack_range=7, health_regen=1.55),
             dict(health=37, attack_damage=2.5, ability_power=5.3, armor=1.2, magic_resist=1.1,
                  attack_speed=.012, health_regen=.04, mana=6), mana=130, regen=5)
    trait(h, "余滴回炼", "技能伤敌或实际治疗队友时回收法力，缩短愈合药剂的冷却。",
          "技能造成伤害或实际治疗友方英雄时，自己回复6/8/10/12点法力，并使蔷薇露剩余冷却缩短0.75秒。每次施法至多一次，冷却3秒。",
          3, [dict(type="resource", target="self", amount=6, perRank=2),
              dict(type="cooldown", target="self", key="w", seconds=.75)], trigger="support_hit")
    cast(h, "q", "青萤蚀瓶", "毒瓶在地面破裂，减速敌人并施加持续毒伤。",
         "指定8.5格内的落点，0.35秒后对周围2.2格内的敌人造成42/56/70/84/98（+40%法强）点魔法伤害，减速30%，持续1.25秒。同时施加1层毒伤，每秒造成7/10/13/16/19（+5%法强）点魔法伤害，持续3秒。",
         14, 8, -.5, 7, 2, 6, "normal", "splash_potion.break",
         [dmg(42, 14, ap=.4), buff("slow", 25, .3), buff("poison", 60, 7, perRank=3, apRatio=.05)],
         region(2.2, 7, 8.5), input="aimed")
    cast(h, "w", "蔷薇露", "投掷急救药剂，治疗自己和友军。失血越多，治疗量越高。",
         "指定8格内的落点，0.2秒后为周围2.8格内的自己和友军回复54/72/90/108/126（+36%法强，+目标已损生命的5%）点生命。",
         21, 12, -.75, 4, 2, 6, "utility", "splash_potion.break",
         [dict(type="heal", target="ally", amount=54, perRank=18, apRatio=.36, scaling={"targetMissingHealth":.05}),
          dict(type="heal", target="self", amount=54, perRank=18, apRatio=.36, scaling={"targetMissingHealth":.05},
               condition=dict(type="own_area", key="w"))],
         region(2.8, 4, 8, outline="#F3A0BC"), input="aimed")
    cast(h, "e", "噤声爆沫", "炸开近身敌人。若他们沾有自己的毒药，还会被沉默。",
         "炸开周围3.2格内的敌人，造成46/60/74/88/102（+34%法强）点魔法伤害并向外击退。命中沾有自己毒伤的敌人时额外沉默0.85秒。",
         16, 14, -.75, 3, 3, 6, "control", "splash_potion.break",
         [dmg(46, 14, ap=.34), buff("silence", 17, condition=status("poison", True)),
          dict(type="knockback", target="enemy", amount=.52, radial=True, verticalLift=.18)],
         region(3.2), origin="body")
    cast(h, "r", "双生坩埚", "炼成持续翻涌的药池，敌人被灼伤并减速，自己与友军得到治疗。",
         "在9格内指定半径3.8格的区域，0.5秒后生成持续4秒的药池。每秒涌动一次，共4次。每次对池内敌人造成42/62/82（+19%法强）点魔法伤害并减速22%，持续1秒。池内的自己和友军每次回复36/52/68（+15%法强）点生命。",
         36, 76, -8, 10, 4, 9, "heavy", "splash_potion.break",
         [dmg(42, 20, ap=.19), buff("slow", 20, .22),
          dict(type="heal", target="ally", amount=36, perRank=16, apRatio=.15),
          dict(type="heal", target="self", amount=36, perRank=16, apRatio=.15, condition=dict(type="own_area", key="r"))],
         region(3.8, 10, 9, duration=90, every=20, hit="repeat"), input="aimed", move=.6)
    return h


if __name__ == "__main__":
    for author in (evoker, vex, illusioner, witch):
        row = author()
        assert tuple(row["skills"]) == SLOTS
        path = PROF / (row["id"] + ".json")
        path.write_text(json.dumps(row, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
