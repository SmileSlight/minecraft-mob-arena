"""V9 targeted rule changes for the first review group.

This module only returns an independently updated in-memory catalog.  It does
not generate resources, start a build/game, or calculate asset fingerprints.
Stable main IDs, five ranks and their unlock metadata come from the v8 input.
"""

from copy import deepcopy


HERO_IDS = ("skeleton", "warden", "wither", "elder_guardian", "stray", "zombie",
            "creeper", "charged_creeper")

# These are explicit, coordinator-owned runtime contracts, not visual guesses.
RUNTIME_REQUIREMENTS = (
    "shieldType=damage_block blocks exactly one committed independent damage hit, without capacity",
    "projectile converging volleys share the selected endpoint and use three real head origins",
    "terrain wallShape/wallWidth/wallHeight/atCenter/contactBuffs use registered live wall cells",
    "summon.fireImmune prevents sunlight ignition and fire damage, without general invulnerability",
)


def _effect(kind, target="self", **fields):
    return dict(type=kind, target=target, **fields)


def _describe(skill, name, summary, detail):
    skill.update(name=name, summary=summary, description=detail)


def _skeleton(hero, statuses):
    hero["description"] = "凭七步游射与折返骨镖牵制的脆皮弓手；原地反击架势抵挡一次来袭伤害，反击命中可缩短自身冷却。"
    old = hero["skills"]
    w = {key: deepcopy(old["shove"][key]) for key in
         ("slot", "maxRank", "requiredLevel", "levelStep", "presentation") if key in old["shove"]}
    w.update(trigger="cast", cooldown=9, cost=10, interval=20, input="instant_buff",
             effects=[_effect("shield", amount=0, duration=25, shieldType="damage_block",
                              shieldMode="timed", stackPolicy="replace", stacks=1,
                              shieldKey="skeleton_counter_v9")])
    _describe(w, "折骨反制", "原地架弓抵挡一次伤害，向近处攻击者反击；命中缩短本技能冷却。",
              "原地进入1.25秒反击架势，不发生位移。抵挡下一次独立的物理、魔法或真实伤害；"
              "成功格挡后，向8格内的攻击者反击，造成52/70/88/106/124（+35%攻击力）点物理伤害。"
              "反击实际命中时，返还「折骨反制」35%的剩余冷却。每次架势最多格挡及反击一次；冷却9秒，消耗10能量。")
    old["shove"] = w
    old.pop("return_shot_v8", None)
    statuses.pop("skeleton_return_shot_v8", None)
    reaction = {key: deepcopy(w[key]) for key in ("maxRank", "requiredLevel", "levelStep") if key in w}
    reaction.update(trigger="shield_absorbed", triggerSource="skeleton_counter_v9", slot=0,
                    learnedRankSlot=2, cooldown=0, cost=0, interval=20, hostileTrigger=True,
                    condition=dict(type="distance_at_most", subject="target", value=8),
                    effects=[_effect("damage", "enemy", key="physical", amount=52, perRank=18, adRatio=.35),
                             _effect("cooldown", key="shove", percent=.35, requireHit=True)])
    _describe(reaction, "折骨反斩", "成功格挡后反击攻击者，命中返还反击架势的剩余冷却。",
              "成功格挡后反击8格内攻击者，造成52/70/88/106/124（+35%攻击力）点物理伤害；"
              "伤害实际命中后返还「折骨反制」35%的剩余冷却，阶数随该技能成长。")
    old["skeleton_counter_v9"] = reaction


def _warden(hero):
    r = hero["skills"]["sonic"]
    r["area"].update(shape="cone", angle=55, length=12, radius=1.25)
    r["area"].pop("width", None)
    _describe(r, "贯岩音爆", "沿满层声纹目标方向蓄音，向前方锥形区域释放贯岩音爆。",
              "锁定满3层声纹目标的方向，高韧性蓄音1.5秒，仅硬控制可以打断。"
              "向前方12格、55度锥形区域释放贯穿岩壁的音爆，消耗命中目标的声纹，"
              "造成185/235/285/335/385（+55%法术强度）点真实伤害，并恐惧1.6秒。冷却18秒，消耗20能量。")


def _wither(hero):
    normal = hero["skills"]["skull"]
    chorus = hero["skills"]["chorus_skull"]
    for skill in (normal, chorus):
        skill["area"].update(shape="sphere", anchor="projectile",
                             radius=.28, speed=.7, duration=21, range=14, every=1)
        skill["area"].pop("originHeight", None)
        skill["area"].pop("width", None)
        skill["area"].pop("length", None)
    _describe(normal, "凋亡黑颅", "沿窄长弹道发射穿透魂颅；合唱期间三首朝同一落点齐射。",
              "沿最远14格、弹道直径0.56格的直线发射黑颅，造成72/94/116/138/160（+45%法术强度）点魔法伤害，"
              "并附加3秒凋零。可再穿透2名敌人，每次穿透后伤害保留70%。三首合唱期间改为三头不同始点、同一落点的会聚齐射。")
    normal["area"]["projectile"]["originPreset"] = "wither_center"
    chorus["area"]["projectile"].update(volleyCount=3, volleyPattern="converge", originPreset="wither_heads")
    chorus["area"]["projectile"].pop("volleyOrigins", None)
    _describe(chorus, "三首魂颅", "三头分别射出魂颅，三条窄长弹道在所选落点会聚。",
              "三首从各自头部同时射出一颗魂颅，三条直径0.56格的窄长弹道朝14格内同一落点会聚。"
              "每颗魂颅命中后可在最多3名敌人间连锁，分别造成72/94/116/138/160（+45%法术强度）点魔法伤害，并附加3秒凋零。")
    ward = hero["skills"]["ward"]
    _describe(ward, "焦黑骨盾", "唤起大型骷髅骨盾护身，获得白盾与一次法术格挡。",
              "大型焦黑骷髅骨盾环绕护身，获得95/120/145/170/195（+25%法术强度）点白盾，"
              "并获得1次法术格挡，持续3秒。骨盾外观不增加碰撞或拦截范围。")
    storm = hero["skills"]["storm"]
    _describe(storm, "三首葬魂曲", "合唱时副首外浮、躯体升高修长，魂颅会聚；结束时震爆周围。",
              "进入6秒三首合唱，法术强度提高55点并免疫减速；左右副首向外悬浮，整体升高、躯体略微拉长。"
              "Q切换为三首朝同一落点射出的会聚魂颅。持续结束时震爆周围4格，造成110/145/180/215/250"
              "（+55%法术强度）点魔法伤害并击退。外观变化不扩大竞技判定。")


def _elder(hero):
    w = hero["skills"]["reef"]
    for key in ("travel", "charge", "channel", "startBuff", "consumeBuff"):
        w.pop(key, None)
    w.update(input="aimed", targetRange=10, requireInitialTarget=True,
             area=dict(shape="sphere", anchor="lock", lockedTargetOnly=True, radius=.1,
                       range=10, duration=1, every=1, hit="once", outline="#77DFCB"),
             effects=[_effect("terrain", key="prismarine", duration=80, wallShape="square",
                              wallWidth=5, wallHeight=2, atCenter=True,
                              contactBuffs=[dict(key="attack_slow", amount=.5, duration=24),
                                            dict(key="silence", duration=8)])])
    _describe(w, "神殿围礁", "以敌方目标为中心升起海晶围墙；接触墙体的敌人降低攻速并短暂沉默。",
              "锁定10格内敌人，以其施放时脚底为中心升起占地5×5格、高2格的海晶围墙，持续4秒。"
              "围墙可拆，阻挡敌我通行与弹道；只在有效墙格接触处施加效果，内场不会凭空触发。"
              "敌人接触墙体时攻速降低50%，持续1.2秒，持续接触会刷新；每面围墙对每名敌人仅首次接触沉默0.4秒。")


def _stray(hero):
    q = hero["skills"]["fletch"]
    q["area"]["radius"] = .25
    q["summary"] = "以更窄的单发寒箭穿过怪物，只伤英雄；射中疾跑者追加魔伤与残废。"
    if not q["description"].startswith("寒箭弹道直径0.5格。"):
        q["description"] = "寒箭弹道直径0.5格。" + q["description"]
    wall = hero["skills"]["iceblind"]
    for effect in wall["effects"]:
        if effect.get("type") == "terrain":
            effect.update(wallShape="line", wallWidth=4, wallHeight=3)
    _describe(wall, "冰镜", "前方升起4格宽、3格高的冰墙，并获得一次法术格挡。",
              "在前方3格升起4格宽、3格高的可拆冰墙，持续4秒，阻挡通行与弹道。"
              "自身获得一次法术格挡，持续3秒；不提供容量护盾。")


def _zombie(hero):
    r = hero["skills"]["carrion"]
    for effect in r["effects"]:
        if effect.get("type") == "summon":
            effect.setdefault("summon", {})["fireImmune"] = True
    _describe(r, "尸潮过境", "蓄势后释放尸潮，并召唤两名防火的重装僵尸。",
              "高韧性蓄势1秒，仅硬控制可打断，随后沿长6.5格、宽1.6格轰出尸潮，造成135/175/215/255/295"
              "（+75%攻击力）点物理伤害并减速35%。召唤2名重装僵尸，持续9秒，各有150生命，每秒造成28伤害。"
              "召唤尸免疫日晒点燃与火焰伤害，但仍可被其他伤害击杀；该技能没有连续跳砸。")


def update(catalog):
    """Return only the authorized v9 A changes; keep the supplied catalog intact."""
    result = deepcopy(catalog)
    heroes, statuses = result["professions"], result["buffs"]
    _skeleton(heroes["skeleton"], statuses)
    for key, author in (("warden", _warden), ("wither", _wither), ("elder_guardian", _elder),
                        ("stray", _stray), ("zombie", _zombie)):
        author(heroes[key])
    # Neither powder user's gameplay causes a neutral repeating flash.  The
    # charged passive's empty-scan public field is corrected by the VFX owner;
    # do not delete its real periodic damage to hide the cosmetic defect.
    return result
