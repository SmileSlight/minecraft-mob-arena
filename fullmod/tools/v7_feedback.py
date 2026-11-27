"""Author v7 presentation feedback for the 34 stable heroes; never alter game rules.

The six archetypes and seven morphological adapters follow sections 3--5 of
docs/hero-v7-combat-feel-and-hitfeedback.zh-CN.md. Split heavy IDs disambiguate
the source's humanoid_heavy_65_80 alias. Section 5's individual entry wins when
its hurt profile differs from the section 3 overview (zombified piglin).
"""

# archetype, hurt adaptation, material sound, ordinary-attack stop, skill stop,
# skill shake duration, palette. Milliseconds are presentation time only.
HEROES = {
    "skeleton": ("shooter", "humanoid_agile_65", "entity.skeleton.hurt", 5, 65, 100, "#D9D1BD"),
    "zombie": ("heavy", "humanoid_heavy_65", "block.chain.hit", 20, 70, 140, "#ACBF71"),
    "creeper": ("explosive", "quadruped_beast", "block.moss.hit", 20, 85, 180, "#C6E46C"),
    "ender_dragon": ("explosive", "floating_hover", "block.amethyst_block.hit", 30, 70, 130, "#BA88E8"),
    "wither": ("explosive", "floating_hover", "entity.wither.hurt", 15, 80, 170, "#9D91AD"),
    "elder_guardian": ("tidal", "floating_hover", "entity.elder_guardian.hurt", 15, 65, 120, "#83D5D1"),
    "warden": ("heavy", "humanoid_heavy_80", "block.deepslate.hit", 35, 85, 180, "#63C9C1"),
    "bee": ("elastic", "floating_hover", "entity.bee.hurt", 5, 55, 100, "#EDD372"),
    "blaze": ("explosive", "floating_hover", "entity.blaze.hurt", 15, 75, 150, "#F3B34D"),
    "cave_spider": ("assassin", "arthropod_creeping", "entity.spider.hurt", 15, 60, 100, "#71C1AE"),
    "charged_creeper": ("explosive", "quadruped_beast", "block.amethyst_block.hit", 20, 85, 180, "#9BE9F1"),
    "chicken_jockey": ("assassin", "mounted_duo", "entity.chicken.hurt", 15, 45, 110, "#E4E5C9"),
    "drowned": ("tidal", "humanoid_agile_65", "entity.drowned.hurt", 15, 65, 120, "#80C9C3"),
    "enderman": ("assassin", "humanoid_agile_65", "block.amethyst_block.hit", 15, 60, 100, "#BD8ADB"),
    "ghast": ("explosive", "floating_hover", "entity.ghast.hurt", 15, 80, 170, "#E8DEDE"),
    "guardian": ("tidal", "floating_hover", "block.amethyst_block.hit", 10, 65, 120, "#90D2CA"),
    "iron_golem": ("heavy", "humanoid_heavy_80", "entity.iron_golem.hurt", 35, 75, 160, "#D9D3B8"),
    "killer_rabbit": ("assassin", "quadruped_beast", "entity.rabbit.hurt", 10, 60, 100, "#E0C6BA"),
    "magma_cube": ("heavy", "elastic_cube_gel", "block.basalt.hit", 30, 75, 160, "#EF9B55"),
    "mutant_zombie": ("heavy", "humanoid_heavy_80", "entity.zombie.hurt", 35, 85, 180, "#A8BD82"),
    "panda": ("heavy", "quadruped_beast", "entity.panda.hurt", 25, 75, 150, "#D9DDC9"),
    "phantom": ("assassin", "floating_hover", "entity.phantom.hurt", 15, 65, 130, "#9DBDDA"),
    "piglin": ("shooter", "humanoid_agile_65", "entity.piglin.hurt", 10, 60, 100, "#E3B470"),
    "piglin_brute": ("assassin", "humanoid_heavy_65", "block.netherite_block.hit", 15, 70, 140, "#D9A75C"),
    "ravager": ("heavy", "quadruped_beast", "entity.ravager.hurt", 35, 85, 180, "#BCB19C"),
    "silverfish": ("assassin", "arthropod_creeping", "block.gravel.hit", 10, 55, 100, "#B8BFBC"),
    "skeleton_horse_rider": ("assassin", "mounted_duo", "entity.skeleton_horse.hurt", 15, 70, 140, "#CED8DA"),
    "slime": ("elastic", "elastic_cube_gel", "entity.slime.hurt", 25, 65, 120, "#A2DA78"),
    "spider": ("assassin", "arthropod_creeping", "entity.spider.hurt", 10, 60, 100, "#AC7B79"),
    "spider_jockey": ("shooter", "mounted_duo", "entity.spider.hurt", 10, 65, 110, "#AABDC1"),
    "stray": ("shooter", "humanoid_agile_65", "block.glass.hit", 10, 60, 120, "#A9E6F2"),
    "wither_skeleton": ("assassin", "humanoid_agile_65", "entity.wither_skeleton.hurt", 15, 65, 120, "#B7A6A6"),
    "zombified_piglin": ("assassin", "humanoid_heavy_65", "block.chain.hit", 15, 55, 100, "#D7B972"),
    "pillager": ("shooter", "humanoid_agile_65", "item.crossbow.loading_middle", 25, 70, 120, "#ED674A"),
}

SOUNDS = {
    "heavy": ("entity.player.attack.sweep", "block.anvil.hit", "entity.generic.big_fall"),
    "assassin": ("entity.player.attack.sweep", "entity.player.attack.crit", "item.trident.return"),
    "shooter": ("entity.arrow.shoot", "entity.arrow.hit_player", "block.note_block.chime"),
    "explosive": ("entity.blaze.shoot", "entity.generic.explode", "entity.generic.extinguish_fire"),
    "tidal": ("entity.guardian.attack", "entity.generic.splash", "block.bubble_column.whirlpool_ambient"),
    "elastic": ("entity.slime.jump", "entity.slime.attack", "block.note_block.chime"),
}

# The ordinary 34-hero table's notable confirmed-hit peaks, keyed by stable IDs.
PEAKS = {
    "creeper": {"overload": (110, 240)}, "charged_creeper": {"overload": (120, 250)},
    "warden": {"sonic": (110, 220), "pursue": (60, 100)},
    "mutant_zombie": {"rend": (85, 180), "carrion": (100, 220)},
    "ender_dragon": {"landed_jaws": (70, 120), "seam": (65, 130)},
    "wither": {"chorus_break": (80, 170)}, "bee": {"sting": (75, 130)},
    "cave_spider": {"pinch": (60, 100)}, "magma_cube": {"splash": (75, 160)},
    "iron_golem": {"uppercut": (75, 160)}, "ravager": {"watch": (110, 240)},
    "skeleton_horse_rider": {"sentence": (90, 180)},
    "phantom": {"flyby": (95, 180)}, "stray": {"thaw": (80, 160)},
    "slime": {"bank_shot": (65, 120)}, "piglin": {"payout": (85, 150)},
    "enderman": {"hurl": (75, 130)}, "pillager": {"powder_bolt": (70, 120)},
}


def feedback(archetype, stop, shake, color):
    cast, transient, sub = SOUNDS[archetype]
    amplitude = .12 if archetype in ("heavy", "explosive") else .025 if archetype == "tidal" else .06
    return dict(archetype=archetype, hitstopMs=stop,
                cameraShake=dict(amplitude=amplitude, decay=14, frequency=34, durationMs=shake, falloffBlocks=16),
                groundAnchor=dict(type="shockwave_ring", color=color, radiusScale=1, decalDurationMs=500),
                hitFlash=dict(color="#FFFFFF", durationMs=60, scaleBump=.04),
                benefitReturnVfx=dict(enabled=True, color="#75E5A0", audioCue="minecraft:block.note_block.chime"),
                shieldOverride=dict(absorbFlashOnly=True, breakHitstopMs=55, parryHitstopMs=65,
                                    parrySound="minecraft:item.shield.block"),
                soundLayers=dict(cast="minecraft:" + cast, transient="minecraft:" + transient,
                                 sub="minecraft:" + sub, pitchVariance=[.92, 1.08]))


def update(catalog):
    heroes = catalog["professions"]
    if set(heroes) != set(HEROES):
        raise ValueError("v7 feedback requires the authored 34 stable hero IDs")
    for hero_id, hero in heroes.items():
        archetype, hurt, material, basic_stop, skill_stop, shake, color = HEROES[hero_id]
        presentation = hero.setdefault("presentation", {})
        presentation.update(hurtProfile=hurt, hurtMaterialSound="minecraft:" + material,
                            feedback=feedback(archetype, skill_stop, shake, color))
        # The shared parser merges these small overrides with the hero profile.
        weapon_feedback = dict(hitstopMs=basic_stop,
                               cameraShake=dict(amplitude=.025 if basic_stop >= 20 else .01, durationMs=70),
                               groundAnchor=dict(type="dust", radiusScale=.5, decalDurationMs=200))
        hero["weapon"].setdefault("presentation", {})["feedback"] = weapon_feedback
        for skill_id, skill in hero["skills"].items():
            if skill.get("trigger") not in ("cast", "variant"):
                continue
            stop, duration = PEAKS.get(hero_id, {}).get(skill_id, (skill_stop, shake))
            profile = dict(hitstopMs=stop, cameraShake=dict(durationMs=duration))
            # Repeated channel ticks retain their pulse; they do not stack long frame holds.
            if skill.get("channel", {}).get("intervalTicks", 0) > 0:
                profile["hitstopMs"] = 0
                profile["cameraShake"].update(amplitude=.025, durationMs=70)
            skill.setdefault("presentation", {})["feedback"] = profile
