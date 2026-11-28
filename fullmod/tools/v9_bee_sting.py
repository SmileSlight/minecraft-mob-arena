"""Apply the approved 08 bee/sting combat and presentation sheet after reviewed copy."""


def update(catalog):
    skill = catalog["professions"]["bee"]["skills"]["sting"]
    skill.update(
        cooldown=18, cost=20, healthCost=50,
        summary="甩尾将面前的敌人击退并叠加毒伤，同时为周围队友撑起白盾。",
        description=("锁定朝向并蓄势0.25秒，期间可被硬控打断。出针时才消耗50点生命和20点法力，并进入冷却。\n"
                     "对正前方3.8格、70°扇形内的敌人造成85/110/135/160/185（+45%法术强度）"
                     "魔法伤害，强力击退并施加2层毒伤，持续2.5秒。\n"
                     "为5格内的队友提供125/160/195/230/265（+38%法术强度）白盾，持续3秒。"
                     "自身失针3秒。出针0.15秒后可用振翅提前脱离后摇，0.3秒后可自由衔接移动、普攻或技能。"),
        area={"shape": "cone", "anchor": "fixed", "radius": 1, "length": 3.8, "angle": 70,
              "originHeight": .55, "duration": 1, "hit": "once", "outline": "#FFD447"},
        effects=[
            {"type": "damage", "target": "enemy", "key": "magic", "amount": 85, "perRank": 25, "apRatio": .45},
            {"type": "knockback", "target": "enemy", "amount": 1.10, "verticalLift": .24},
            {"type": "buff", "target": "enemy", "key": "poison", "stacks": 2, "duration": 50},
            {"type": "shield", "target": "self", "amount": 125, "perRank": 35, "apRatio": .38,
             "duration": 60, "shieldType": "universal", "shieldMode": "timed", "stackPolicy": "replace",
             "allyRadius": 5},
            {"type": "buff", "target": "self", "key": "bee_stingless", "duration": 60},
        ],
        sounds={"windup": "", "release": ""},
    )
    skill.setdefault("clientFx", {})["fov"] = 0
    frames = [(0,0,0,0,0), (4,165,22,.14,0), (5,180,-18,.06,-.25),
              (8,180,-8,.08,-.10), (13,360,0,.02,0), (18,360,0,0,0)]
    skill["presentation"].update(
        castWindup=5, castRecovery=13, castAim="accept",
        animation={"duration": 18, "angleUnit": "degrees",
                   "keyframes": [{"time": tick/18, "root": {"yaw": yaw, "pitch": pitch, "y": y, "z": z}}
                                 for tick, yaw, pitch, y, z in frames]},
        feedback={"hitstopMs": 75,
                  "cameraShake": {"amplitude": .16, "decay": 16, "frequency": 42,
                                  "durationMs": 140, "falloffBlocks": 14},
                  "groundAnchor": {"type": "none"},
                  "knockback": {"horizontal": 1.10, "verticalLift": .24, "wallSlamBonus": True},
                  "benefitReturnVfx": {"enabled": False},
                  "soundLayers": {"pitchVariance": [.95,1.05]}},
    )
    catalog["buffs"]["bee_stingless"] = {
        "name": "失针", "description": "尾针已经脱落，将在3秒后长出。失针期间无法再次使出舍命护巢针。",
        "kind": "form", "mechanic": "none", "strength": 0, "maxStacks": 1, "duration": 60, "stats": {},
        "visual": "", "color": "#D5AB56", "icon": "HONEYCOMB", "priority": 55, "tenacity": False, "interval": 20,
    }
    return catalog
