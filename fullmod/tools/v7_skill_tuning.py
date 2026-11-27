"""Apply only explicit mechanical changes in the approved v7 monster brief.

Source: docs/hero-v7-monster-overhaul.zh-CN.md, samples A--D, ghast and slime R.
Run after v6_progression_and_mobility: these authored distances supersede its
general 30% increase.  Existing skill IDs, five-rank growth, unrelated effects,
presentation, and descriptive sentences remain intact.
"""


def _effect(skill, kind, key=None):
    matches = [row for row in skill["effects"]
               if row["type"] == kind and (key is None or row.get("key") == key)]
    if len(matches) != 1:
        raise ValueError(f"Expected one {kind}/{key} effect in {skill.get('name', '')}")
    return matches[0]


def _set(row, key, value, path, changes):
    if row.get(key) != value:
        changes.append({"path": path + "." + key, "before": row.get(key), "after": value})
        row[key] = value


def _copy_edits(row, replacements, path, changes):
    """Replace exact obsolete fragments without rewriting custom prose."""
    for field in ("description", "summary"):
        before = row.get(field)
        if not isinstance(before, str):
            continue
        after = before
        for old, new in replacements:
            after = after.replace(old, new)
        _set(row, field, after, path, changes)


def update(catalog):
    """Mutate a generated catalog in place and return the precise change list.

    This deliberately is not a broad v7 migration.  For example, ravager R's
    authored area.length is 14 / 1.8: its existing charge multiplier already
    gives the specified fourteen-block maximum.  Changing that base to 14
    would incorrectly extend the fully charged run to 25.2 blocks.
    """
    changes = []
    heroes, statuses = catalog["professions"], catalog["buffs"]
    dragon = heroes["ender_dragon"]["skills"]

    # v7 sample A: grounded bulk and slightly broader native dragon attacks.
    grounded = statuses["dragon_grounded"]
    _set(grounded["stats"], "armor", 18, "buffs.dragon_grounded.stats", changes)
    _set(grounded["stats"], "magic_resist", 14, "buffs.dragon_grounded.stats", changes)
    _copy_edits(grounded, (("16点护甲和12点魔抗", "18点护甲和14点魔抗"),
                           ("+16护甲、+12魔抗", "+18护甲、+14魔抗")),
                "buffs.dragon_grounded", changes)
    _set(dragon["breath"]["area"], "radius", 3.0, "professions.ender_dragon.skills.breath.area", changes)
    _copy_edits(dragon["breath"], (("半径2.8格", "半径3.0格"),),
                "professions.ender_dragon.skills.breath", changes)
    _set(dragon["landed_jaws"]["area"], "length", 4.0,
         "professions.ender_dragon.skills.landed_jaws.area", changes)
    _set(_effect(dragon["landed_jaws"], "buff", "mr_break"), "amount", 18,
         "professions.ender_dragon.skills.landed_jaws.effects.mr_break", changes)
    _copy_edits(dragon["landed_jaws"], (("长3.6格", "长4.0格"), ("削减16点魔抗", "削减18点魔抗")),
                "professions.ender_dragon.skills.landed_jaws", changes)

    # Runtime dash impulses integrate to amount*4.8 blocks; explicit v7
    # distances opt out of the generic v6 movementRangeScale=1.3.
    _set(dragon["sweep"], "movementRangeScale", 1.0,
         "professions.ender_dragon.skills.sweep", changes)
    _set(_effect(dragon["sweep"], "dash"), "amount", 4.5 / 4.8,
         "professions.ender_dragon.skills.sweep.effects.dash", changes)
    _copy_edits(dragon["sweep"], (("最多5.2格", "最多4.5格"), ("最多4格", "最多4.5格")),
                "professions.ender_dragon.skills.sweep", changes)
    # Its existing two-second E cooldown refund is already the v7 rule.
    _set(dragon["seam"]["area"], "radius", 4.2,
         "professions.ender_dragon.skills.seam.area", changes)
    _copy_edits(dragon["seam"], (("半径4格", "半径4.2格"),),
                "professions.ender_dragon.skills.seam", changes)
    _set(_effect(dragon["glide"], "shield"), "amount", 95,
         "professions.ender_dragon.skills.glide.effects.shield", changes)
    _copy_edits(dragon["glide"], (("90点白盾", "95点白盾"),
                                ("16点护甲和12点魔抗", "18点护甲和14点魔抗")),
                "professions.ender_dragon.skills.glide", changes)
    _set(dragon["cloud"]["startBuff"], "duration", 10,
         "professions.ender_dragon.skills.cloud.startBuff", changes)
    _copy_edits(dragon["cloud"], (("0.45秒免控", "0.5秒免控"),),
                "professions.ender_dragon.skills.cloud", changes)
    # R already has the specified 13-block rift and persistent burning field.

    # v7 sample B: replace the mismatched purple magic shield with a white
    # heatwave shield, preserving its authored capacity and three-second life.
    rods = statuses["blaze_rods"]
    _set(rods["stats"], "armor", 16, "buffs.blaze_rods.stats", changes)
    _set(rods["stats"], "magic_resist", 12, "buffs.blaze_rods.stats", changes)
    _copy_edits(rods, (("炉棒围拢，短暂提高护甲。", "炉棒围拢，短暂提高16点护甲和12点魔抗。"),
                      ("炉棒环绕自身并提高护甲。", "炉棒环绕自身，提高16点护甲和12点魔抗。")),
                "buffs.blaze_rods", changes)
    stoke = heroes["blaze"]["skills"]["stoke"]
    heatwave = [row for row in stoke["effects"] if row["type"] == "shield"
                and (row.get("shieldType") == "magic" or row.get("shieldKey") == "blaze_heatwave_v7")]
    if len(heatwave) != 1:
        raise ValueError("Expected the single authored blaze E heatwave shield")
    _set(heatwave[0], "shieldType", "universal", "professions.blaze.skills.stoke.effects.heatwave", changes)
    # Two universal shields from one skill otherwise share a replace group.
    # A distinct key lets the existing rank-scaling 2s shield coexist with the
    # converted 130-capacity 3s shield without flattening either rank or life.
    _set(heatwave[0], "shieldKey", "blaze_heatwave_v7", "professions.blaze.skills.stoke.effects.heatwave", changes)
    _copy_edits(stoke, (("获得16点护甲持续3秒", "获得16点护甲和12点魔抗持续3秒"),
                        ("130点魔法紫盾", "130点热浪白盾"),
                        ("双盾与护甲", "热浪白盾、护甲与魔抗")),
                "professions.blaze.skills.stoke", changes)

    # v7 sample C: line travel resolves area.length directly, so author both
    # the visible/damaging line and its documented travel distance together.
    leap = heroes["charged_creeper"]["skills"]["leap"]
    _set(leap, "movementRangeScale", 1.0, "professions.charged_creeper.skills.leap", changes)
    _set(leap["travel"], "distance", 4.5, "professions.charged_creeper.skills.leap.travel", changes)
    _set(leap["area"], "length", 4.5, "professions.charged_creeper.skills.leap.area", changes)
    _copy_edits(leap, (("最多5.85格", "最多4.5格"),), "professions.charged_creeper.skills.leap", changes)

    # v7 sample D: native horns reach 3.8 blocks and the arrow-block dash is
    # four blocks.  The existing two projectile charges and 14-block R stay.
    ravager = heroes["ravager"]["skills"]
    _set(ravager["uppercut"]["area"], "length", 3.8,
         "professions.ravager.skills.uppercut.area", changes)
    _copy_edits(ravager["uppercut"], (("长3.6格", "长3.8格"), ("横挑3.6格", "横挑3.8格")),
                "professions.ravager.skills.uppercut", changes)
    _set(ravager["repair"], "movementRangeScale", 1.0,
         "professions.ravager.skills.repair", changes)
    _copy_edits(ravager["repair"], (("最多5.2格", "最多4格"),),
                "professions.ravager.skills.repair", changes)

    # v7 ghast, line 295: the opening cry fears AND repels nearby enemies.
    # The brief specifies the displacement, not its impulse magnitude.  Use
    # the existing light knockback convention, .8, as the implementation value.
    salvo = heroes["ghast"]["skills"]["salvo"]
    repels = [row for row in salvo["effects"] if row["type"] == "knockback" and row.get("firstPulse")]
    if not repels:
        repel = dict(type="knockback", target="enemy", amount=.8, firstPulse=True, radial=True)
        salvo["effects"].append(repel)
        changes.append({"path": "professions.ghast.skills.salvo.effects.first_pulse_knockback",
                        "before": None, "after": dict(repel)})
    elif len(repels) != 1:
        raise ValueError("Expected at most one ghast opening-cry knockback")
    else:
        for key, value in dict(target="enemy", amount=.8, radial=True).items():
            _set(repels[0], key, value, "professions.ghast.skills.salvo.effects.first_pulse_knockback", changes)
    _copy_edits(salvo, (("施加0.8秒恐惧。", "施加0.8秒恐惧并向外震退。"),
                       ("先恐惧贴身敌人", "先恐惧并震退贴身敌人")),
                "professions.ghast.skills.salvo", changes)

    # v7 slime, lines 604 and 615: two contestable blobs per jump.  The hop
    # already emits one at the initial pulse; the ordinary blob should emit
    # once, not at each of the three otherwise unchanged damage pulses.
    quiver = heroes["slime"]["skills"]["quiver"]
    _set(_effect(quiver, "object", "blob"), "oncePerCast", True,
         "professions.slime.skills.quiver.effects.blob", changes)
    _copy_edits(quiver, (("散出的胶团可回复", "每段散出2团可争抢胶团，每团可回复"),
                         ("同时散落胶团。", "同时散落2团可争抢胶团。")),
                "professions.slime.skills.quiver", changes)
    return changes
