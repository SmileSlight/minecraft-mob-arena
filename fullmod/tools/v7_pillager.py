"""Author the stable v7 Pillager catalog, five skill ranks and source-owned states."""

from copy import deepcopy
import json
from pathlib import Path

from roster_v5 import effect
from v6_second_batch import buff, damage


OMEN = "pillager_omen"
SMOKE = "pillager_smoke_blind"
ARMOR = "pillager_hard_plate"
AIMING = "pillager_curtain_salvo"
FINALE = "pillager_finale_stride"
ACTIONS = Path(__file__).with_name("v7_pillager_actions.json")


def active(slot, name, summary, description, cooldown, effects, **options):
    return dict(slot=slot, name=name, summary=summary, description=description, trigger="cast",
                input="aimed", maxRank=5, requiredLevel=3 if slot == 4 else 1,
                levelStep=3 if slot == 4 else 2, cooldown=cooldown, cost=0, interval=20,
                effects=effects, **options)


def update(catalog):
    """Add hero 34 after v6 mobility tuning, preserving the previous 33 stable IDs."""
    actions = json.loads(ACTIONS.read_text(encoding="utf-8"))
    basic = deepcopy(actions["basic"])
    empowered = deepcopy(actions["empowered"])
    basic.pop("duration", None)
    empowered.pop("duration", None)
    heroes = catalog["professions"]
    heroes["pillager"] = {
        "id": "pillager",
        "name": "掠夺者",
        "description": "灾厄阵营的四膛弩手。贴近敌人时用散矢封走位，用终章礼炮追击残血，也能架弩远射。",
        "icon": "CROSSBOW",
        "hidden": False,
        "skins": ["pillager"],
        "stats": dict(health=720, attack_damage=62.4, ability_power=28, armor=12, magic_resist=14,
                      attack_speed=4 / 3, attack_range=8.5, move_speed=.106, health_regen=1.4,
                      crit_chance=0, crit_multiplier=1.5),
        "growth": dict(health=29.75, attack_damage=4.2, ability_power=4.2, armor=.85, magic_resist=.8),
        "resource": dict(type="none", max=0, regen=0, initial=0),
        "progression": deepcopy(heroes["stray"]["progression"]),
        "combatRadii": dict(hit=.65, selection=1, push=.35),
        "passiveId": "magazine",
        "presentation": dict(appearance=dict(model="pillager"), hurtProfile="humanoid_agile_65",
                             feedback=dict(archetype="shooter")),
        "attackVisual": "pillager_scatter_hit",
        "weapon": dict(name="四膛灾厄连弩", model="pillager_crossbow", mode="ranged", damageType="physical",
                       presentation=dict(animation=basic, empoweredAnimation=empowered),
                       projectileSpeed=3, projectile=dict(blockByActors=True, blockByWalls=True,
                                                         hitPlayers=True, hitMobs=True, penetration=0, falloff=1)),
        "sounds": {"windup": "minecraft:item.crossbow.loading_start", "release": "minecraft:item.crossbow.shoot",
                   "hit": "minecraft:entity.arrow.hit_player", "cast": "minecraft:entity.pillager.ambient",
                   "kill": "minecraft:entity.pillager.death", "cancel": "minecraft:block.tripwire.click_off"},
        "pillager": {
            "magazine": dict(capacity=4, shotPeriodTicks=15, reloadTicks=40, idleRefillTicks=140,
                             scatterRange=8.5, finaleRange=11, slideBoost=.15, slideBoostPerRank=.01),
            "attackSpeedConversion": dict(adPerBonus=.4, finaleHastePerBonus=.2),
            "scatter": dict(pellets=3, angleDegrees=24, firstHitRatio=1, additionalHitRatio=.45),
            "finale": dict(attackRatio=1.5, missingHealthRatio=.14, blastRadius=2.2, splashRatio=.6,
                           projectile=dict(blockByActors=False, blockByWalls=True, hitPlayers=True, hitMobs=True),
                           haste=.25, hasteTicks=36, omen=OMEN, omenDamage=35, omenDamagePerRank=13,
                           omenHasteExtraTicks=16, hasteStatus=FINALE),
            "slide": dict(armorStatus=ARMOR, armorTicks=80, heroHitCooldownRefund=1,
                          distance=3.4, durationTicks=6, arc=.08),
        },
        "skills": {
            "magazine": dict(
                name="四膛弹仓", summary="四发固定弹仓：前三发散射，终章必暴击并加速。额外攻速转为攻击力。",
                description="连弩每0.75秒可射一发。前三发向24度扇区射出3支钢矢，射程8.5格。"
                            "对同一目标第一支造成100%攻击力的物理伤害，后续每支追加45%，合计最多190%。"
                            "\n第4发射程11格，穿过沿途敌人，必定暴击，造成150%攻击力与14%目标已损生命的物理伤害。"
                            "弹道终点爆炸，半径2.2格，溅射伤害为60%。击发后加速25%，持续1.8秒。"
                            "带「不祥之兆」的目标额外承受35/48/61/74/87点物理伤害，终章加速延长0.8秒。"
                            "\n空仓换弹2秒，期间可以移动和施法。未满弹且脱战7秒时补满。"
                            "每10%额外攻速转化为4%额外攻击力与2个百分点终章加速。被动在1/5/9/13/17级自动成长。",
                trigger="trait", input="aimed", slot=0, maxRank=5, requiredLevel=1, levelStep=4,
                cooldown=0, cost=0, interval=20, effects=[]),
            "powder_bolt": active(
                1, "爆裂礼花矢", "射出穿透礼花矢并引爆火药轨。撞墙会提前引爆，敌方临时掩体也会被拆毁。",
                "沿10格直线射出宽1.3格的礼花矢，穿透时造成48/64/80/96/112（+45%攻击力）点物理伤害。"
                "\n落地或飞到终点0.6秒后，沿火药轨和终点半径2格发生爆炸，造成78/104/130/156/182（+65%攻击力）点物理伤害。"
                "撞到实心墙或敌方临时掩体时，引爆延迟降为0.15秒，并拆毁撞到的敌方临时掩体。换弹期间可用。",
                7, [damage("physical", 48, 16, ad=.45)],
                area=dict(shape="sphere", anchor="projectile", originHeight=1.22, radius=.65, length=10, speed=1.25,
                          duration=9, every=1, hit="once", outline="#ED674A",
                          projectile=dict(blockByActors=False, blockByWalls=True, hitPlayers=True,
                                          hitMobs=True, penetration=16, falloff=1)),
                powderTrail=dict(length=10, delayTicks=12, wallDelayTicks=3, blastRadius=2,
                                 damage=damage("physical", 78, 26, ad=.65))),
            "smokescreen": active(
                2, "黑火药烟幕筒", "在目标区域留下减速烟幕，限制区内敌人的视野并留下标记。",
                "在10格内选地，0.35秒后引爆半径3格的烟幕筒，造成40/54/68/82/96（+35%法术强度）点魔法伤害。"
                "\n烟幕持续3秒。烟幕内的敌人无法看清烟幕外的单位，移速降低35%。"
                "被烟幕覆盖会刷新「不祥之兆」，离开后仍可保留4.5秒。",
                13, [buff(SMOKE, duration=5, target="enemy"), buff("slow", .35, 5, target="enemy"),
                     buff(OMEN, duration=90, target="enemy")],
                area=dict(shape="sphere", anchor="ground", range=10, radius=3, delay=7, duration=67,
                          every=3, hit="repeat", outline="#A94C43"),
                smokeImpact=damage("magic", 40, 14, ap=.35)),
            "quick_slide": active(
                3, "滑步装填", "向瞄准方向滑步并叠加护甲。按弹仓余量补弹或强化下一发。",
                "向瞄准方向滑行最多3.4格。获得10点护甲，持续4秒，最多叠两层。受击或普攻命中敌方英雄可刷新持续时间。"
                "\n余弹2或3发时补一发铁矢。空仓时中止换弹并装入1发铁矢和1发礼炮弹。"
                "满仓或只剩礼炮弹时，下一发提高15%/16%/17%/18%/19%射击伤害。"
                "普攻命中敌方英雄缩短此技能冷却1秒，每次齐射触发一次。",
                11, [effect("dash", amount=3.4 / 4.8), buff(ARMOR, duration=80)]),
            "curtain_salvo": active(
                4, "灾厄礼炮齐射", "架起连弩，在扇形射界内手动发射四发礼炮。最后一发必暴击。",
                "原地架炮最多6秒。鼠标手动瞄准，左键每次发射一发，最多4发。再按大招键收炮，硬控可以打断。"
                "炮弹飞出最多18格，射界55度，命中首个敌方英雄或到达终点时爆炸。收炮后补满常态弹仓。"
                "\n前3发的爆炸半径为2.2格，造成75/98/121/144/167（+42%攻击力）点物理伤害，"
                "减速65%持续0.8秒，并施加4.5秒「不祥之兆」。"
                "\n最后一发的爆炸半径为3格。终章暴击伤害为150/195/240/285/330（+80%攻击力）点物理伤害，"
                "另加20%目标已损生命物理伤害。已带「不祥之兆」的敌人还会眩晕0.6秒。",
                22, [],
                area=dict(shape="cone", anchor="fixed", length=18, angle=55, radius=.9, duration=120,
                          every=1, hit="once", outline="#E66550"),
                salvo=dict(rounds=4, durationTicks=120, shotPeriodTicks=1, collisionRadius=.9, speed=2.2,
                           radius=2.2, finaleRadius=3, aimingStatus=AIMING,
                           projectile=dict(blockByActors=True, blockByWalls=True, hitPlayers=True, hitMobs=False,
                                           passThroughExcluded=True),
                           shotDamage=damage("physical", 75, 23, ad=.42),
                           finalDamage=damage("physical", 150, 45, ad=.80, scaling=dict(targetMissingHealth=.20)),
                           onShot=[buff("slow", .65, 16, target="enemy"), buff(OMEN, duration=90, target="enemy")],
                           finalOmenStunTicks=12)),
        },
    }
    catalog["buffs"].update({
        OMEN: dict(name="不祥之兆", description="只向实际施加者显示印记与显形信息。其终章礼炮会追加伤害或眩晕。", kind="mark",
                   mechanic="mark", duration=90, maxStacks=1, independentStacks=True, privateMark=True,
                   stats={}, color="#E7745C", icon="RED_BANNER", priority=45, tenacity=False, interval=20),
        SMOKE: dict(name="烟幕遮蔽", description="烟幕内可看见烟幕中的单位。离开后恢复正常视野。", kind="debuff",
                    mechanic="none", duration=5, maxStacks=1, stats={}, color="#AC8D84", icon="FIRE_CHARGE",
                    priority=42, tenacity=False, interval=20),
        ARMOR: dict(name="劫掠硬甲", description="每层提供10点护甲，最多两层。受击或普攻命中敌方英雄会刷新。",
                    kind="buff", mechanic="none", duration=80, maxStacks=2, stats=dict(armor=10),
                    color="#DCB478", icon="IRON_CHESTPLATE", priority=34, tenacity=False, interval=20),
        AIMING: dict(name="礼炮架势", description="移动锁定。左键逐发射击，再按大招键可以收炮。", kind="form",
                     mechanic="none", duration=120, maxStacks=1, stats={}, color="#D76D50", icon="CROSSBOW",
                     priority=48, tenacity=False, interval=20),
        FINALE: dict(name="狂欢加速", description="射出终章礼炮后短暂加速。", kind="buff", mechanic="haste",
                     duration=36, maxStacks=1, stats={}, color="#E89558", icon="FIREWORK_ROCKET",
                     priority=32, tenacity=False, interval=20),
    })
    catalog["visuals"].update({
        "pillager_scatter_hit": dict(name="灾厄散矢", particle="dust", color="#D4DDE0", sound="",
                                      pattern="burst", count=8, size=.4, duration=5),
        "pillager_finale_blast": dict(name="终章猩金星爆", particle="dust", color="#ED674A", sound="",
                                      pattern="ring", count=16, size=.65, duration=8),
    })
