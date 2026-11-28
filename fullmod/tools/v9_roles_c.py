"""Scoped v9 playtest changes; transforms an in-memory v8 catalog only.

No filesystem operations, asset generation, builds, or production-data writes.
Stable IDs, five-rank progression and unrelated numbers remain intact.
Runtime contracts below are explicit integration work, never player copy.
"""

from copy import deepcopy


HEROES = ("guardian", "silverfish", "spider", "enderman", "spider_jockey", "cave_spider")
STRIDE = "cave_spider_stride_v9"
WEB_STRIDE = "cave_spider_web_stride_v9"

RUNTIME_REQUIREMENTS = {
    "guardian.prism": "self-origin beam; shared enemy-priority, wall-aware ricochet solver and identical preview; at most three redirects",
    "silverfish.fault": "target-centered 12 x 1.5 ground ellipse; all enemies in the ellipse, not just the locked target",
    "spider.molt/enderman.afterimage": "summon.appearance=owner_costume captures the complete currently equipped hero costume",
    "cave_spider.burrow": "V9RoleCRuntime.tick(now,onOwnWeb) reads only live own sac/mine ground regions",
    "cave_spider.mine": "area.advance moves the real field and visual sample 3 blocks over 50 ticks, then closes the lease",
}

# Root owns these changes, which intentionally are not emitted as skill rules.
EXTERNAL_CHANGES = {
    "ghast": "costume body scale x0.8; visual-only basic/Q/W/R projectiles x1.5; no combat radius or damage changes",
    "chicken_jockey": "remove from selectable roster with safe old-save migration; do not erase stored progress",
}


def _copy(catalog, hero, key):
    skill = deepcopy(catalog["professions"][hero]["skills"][key])
    catalog["professions"][hero]["skills"][key] = skill
    return skill


def _text(skill, summary, description):
    skill["summary"] = summary
    skill["description"] = description


def _stride_status(name, description, strength, duration):
    return dict(name=name, description=description, kind="buff", mechanic="haste",
                duration=duration, interval=20, maxStacks=1, strength=strength,
                stats={}, color="#638E59", icon="SPIDER_EYE", priority=45, tenacity=False)


def _costume_decoy(catalog, hero, key):
    skill = _copy(catalog, hero, key)
    for effect in skill.get("effects", []):
        spec = effect.get("summon", {})
        if effect.get("type") == "summon" and spec.get("behavior") == "decoy":
            spec["appearance"] = "owner_costume"
    if hero == "spider":
        _text(skill, "留下当前完整时装的假身，后跃并潜行。",
              "原地留下一具穿戴当前完整英雄时装的脆弱假身，生命45、持续5秒。"
              "本体向后跃3.4格并潜行2秒；现身准备被动伏击。假身可受击，不提供护盾或净化。")
    else:
        _text(skill, "留下当前完整时装的假身，前闪隐身，并可返回原处。",
              "原地留下一具穿戴当前完整英雄时装的假身，生命40、持续3.5秒。"
              "本体向前最多闪烁7格并隐身1.2秒；成功离开后2.5秒内可再次按E返回32格内的原锚点。")


def _guardian(catalog):
    skill = _copy(catalog, "guardian", "prism")
    skill.pop("drag", None)
    skill["input"] = "aimed"
    skill["area"] = dict(shape="line", anchor="fixed", length=14, width=1.4,
                         radius=.7, height=3, delay=0, duration=1, every=1,
                         hit="once", maxTargets=16, outline="#7CD5B4",
                         ricochet=dict(maxBounces=3, totalLength=14,
                                       enemyPriority=True, originHeight=1.0))
    _text(skill, "从自身射出反射法术，优先朝敌人折射，预览显示估计路径。",
          "从自身射出宽1.4格的光束，最多折射3次，总光程不超过14格；"
          "折射优先选择合法可见的敌人，并受真实墙面阻挡和反射限制。"
          "造成105/135/165/195/225（+60%法术强度）点魔法伤害并削减18点魔抗，"
          "同时获得25%法术吸血3秒。每名敌人每次施法仅受伤一次。"
          "按住技能显示按当前单位位置和墙体估计的完整路径，释放时重新以实际场景判定。")


def _silverfish(catalog):
    skill = _copy(catalog, "silverfish", "fault")
    skill.pop("drag", None)
    skill["input"] = "aimed"
    skill["area"] = dict(shape="ellipse", anchor="lock", range=8,
                         length=12, width=1.5, radius=.75, height=3,
                         delay=0, duration=1, every=1, hit="once", outline="#A9A7CA")
    _text(skill, "以选中敌人为中心震裂长椭圆断层，抽干区域内敌人的资源。",
          "选中8格内敌人，以其脚下为中心沿施法方向展开全长12格、全宽1.5格的长椭圆断层。"
          "区域内敌人受到92/118/144/170/196（+50%法术强度）点魔法伤害、30%减速，"
          "并在3.5秒内每秒流失12点职业资源。以脚底中心判定范围，不只影响选中的敌人；"
          "没有职业资源的单位不受资源流失影响。")


def _spider_fields(catalog):
    skill = _copy(catalog, "spider", "snare")
    skill.pop("drag", None)
    skill["input"] = "instant_area"
    # Preserve the old twelve-block full span, now centered on the caster.
    skill["area"] = dict(shape="sphere", anchor="fixed", radius=6, height=3,
                         delay=11, duration=12, every=1, hit="once", outline="#9B3B42",
                         previewPattern="radial_web")
    _text(skill, "以自身为中心向外放射血红蛛网，缠绕并残废敌人。",
          "从自身向周围放射半径6格的蛛网，0.55秒后造成95/120/145/170/195"
          "（+50%攻击力）点物理伤害、缠绕0.8秒，并残废35%持续1.6秒。"
          "残废会降低移动速度并阻止主动位移，可由明确移除残废的净化解除。")
    skill = _copy(catalog, "spider_jockey", "palisade")
    skill.pop("drag", None)
    skill["input"] = "aimed"
    skill["area"] = dict(shape="box", anchor="fixed", radius=.9, length=12,
                         width=1.8, height=2.4, delay=0, duration=60,
                         every=20, hit="repeat", outline="#9B79B7", previewPattern="stacked_web")
    _text(skill, "从自身向前铺展叠网长带，巨蛛与骑手持续围猎。",
          "从自身沿选定方向铺展12格、宽1.8格的多层蛛网长带，方向在释放时固定。"
          "网带持续3秒，每秒造成40/52/64/76/88（+25%攻击力）点物理伤害并减速45%。")


def _cave_spider(catalog):
    catalog["buffs"][STRIDE] = _stride_status("潜网疾行", "移速提高25%；踏上自己仍有效的毒网时提高至50%。", .25, 24)
    catalog["buffs"][WEB_STRIDE] = _stride_status("毒网疾行", "潜网疾行期间踏在自己的毒网中，移速提高至50%；离网后恢复基础加速。", .50, 2)
    skill = _copy(catalog, "cave_spider", "pinch")
    skill.pop("healthCost", None)
    skill.pop("healthCostPercent", None)
    _text(skill, "挥颚撕咬并引爆已有毒伤，不再消耗生命。",
          "撕咬周围2.4格，造成48/62/76/90/104（+35%攻击力）点物理伤害。"
          "目标每有一层毒伤，追加16/21/26/31/36（+6%法术强度）点魔法伤害，最多四次；随后叠加一层毒伤。"
          "叠至四层后抑制被动2秒，并施加50%重伤3秒。"
          "消耗8点能量，不消耗生命。")
    skill = _copy(catalog, "cave_spider", "burrow")
    for key in ("travel", "movementRangeScale", "startBuff", "healthCost", "healthCostPercent", "drag", "recast", "charges"):
        skill.pop(key, None)
    skill["input"] = "instant_buff"
    skill["name"] = "潜网疾行"
    skill["effects"] = [dict(type="buff", target="self", key=STRIDE, amount=.25, duration=24)]
    _text(skill, "短暂加速，在自己铺设的毒网中移动更快。",
          "1.2秒内移速提高25%；踏在自己仍有效的E或R毒网中时，加速提高至50%。"
          "离开毒网后恢复25%加速。此技能不位移，也不提供无敌、护盾或净化。")
    skill = _copy(catalog, "cave_spider", "sac")
    area = skill["area"]
    area.update(delay=10, duration=60, hit="once")
    _text(skill, "毒囊爆裂后留下自己的毒网，可供潜网疾行加速。",
          "向9格内半径2格区域投出毒囊，0.5秒后爆裂并留下2.5秒毒网。"
          "每名进入的敌人仅受到一次55/72/89/106/123（+36%法术强度）点魔法伤害、两层毒伤与45%减速1.3秒。"
          "叠至四层后抑制被动2秒，并施加50%重伤3秒。"
          "自己在毒网内开启潜网疾行时移速更高。")
    skill = _copy(catalog, "cave_spider", "mine")
    skill.pop("drag", None)
    skill["input"] = "aimed"
    skill["area"] = dict(shape="sphere", anchor="fixed", radius=3.4, height=3,
                         delay=0, duration=50, every=16, hit="repeat", outline="#466D3E",
                         advance=dict(distance=3, ticks=50))
    _text(skill, "从自身铺出缓慢前进的毒网，持续侵蚀敌人并供自己加速。",
          "从自身沿选定方向铺出半径3.4格的毒网，2.5秒内缓慢前进3格，到达距离后消失。"
          "每0.8秒造成42/56/70/84/98（+22%法术强度）点魔法伤害并刷新已有毒伤；"
          "四层毒伤目标额外受到45/60/75/90/105（+20%法术强度）点魔法伤害并致盲0.6秒。"
          "自己在毒网内开启潜网疾行时移速更高。")


def update(catalog):
    """Apply this feedback group without changing other heroes or shared buffs."""
    _guardian(catalog)
    _silverfish(catalog)
    _costume_decoy(catalog, "spider", "molt")
    _costume_decoy(catalog, "enderman", "afterimage")
    _spider_fields(catalog)
    _cave_spider(catalog)
    return catalog
