"""Apply the v7 design table's hit, selection and unit push radii in blocks."""

RADII = {
    "skeleton": (.65, .95, .35),
    "zombie": (.65, 1.05, .35),
    "creeper": (.65, .95, .35),
    "ender_dragon": (.80, 1.65, .50),
    "wither": (.80, 1.45, .50),
    "elder_guardian": (.80, 1.45, .50),
    "warden": (.80, 1.35, .50),
    "bee": (.55, .85, .35),
    "blaze": (.65, 1.10, .35),
    "cave_spider": (.55, .80, .35),
    "charged_creeper": (.65, 1.00, .35),
    "chicken_jockey": (.55, .95, .35),
    "drowned": (.65, 1.00, .35),
    "enderman": (.65, 1.15, .35),
    "ghast": (.80, 1.55, .50),
    "guardian": (.65, 1.10, .35),
    "iron_golem": (.80, 1.35, .50),
    "killer_rabbit": (.55, .75, .35),
    "magma_cube": (.80, 1.25, .50),
    "mutant_zombie": (.80, 1.40, .50),
    "panda": (.80, 1.20, .50),
    "phantom": (.65, 1.20, .35),
    "piglin": (.65, .95, .35),
    "piglin_brute": (.65, 1.05, .35),
    "ravager": (.80, 1.45, .50),
    "silverfish": (.55, .75, .35),
    "skeleton_horse_rider": (.80, 1.35, .50),
    "slime": (.65, 1.15, .35),
    "spider": (.65, 1.15, .35),
    "spider_jockey": (.80, 1.35, .50),
    "stray": (.65, .95, .35),
    "wither_skeleton": (.65, 1.05, .35),
    "zombified_piglin": (.65, 1.00, .35),
    "pillager": (.65, 1.00, .35),
}


def update(catalog):
    for hero_id, hero in catalog["professions"].items():
        hit, selection, push = RADII[hero_id]
        hero["combatRadii"] = dict(hit=hit, selection=selection, push=push)
