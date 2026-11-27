"""Map the v7 section-2 base-stat table onto native Minecraft attributes.

Only base health, armor, magic resistance, edge attack range and move speed are
authored here. Level growth, progression, skill coefficients and costs retain
the v6 rule pipeline. The documented existing conversion in docs/hero-skills.md
(Garen -> Zombie) is 340 source movement units -> native attribute 0.10.
"""

from decimal import Decimal, ROUND_HALF_UP


# Stable ID: health, armor, magic resistance, movement tier, edge attack range.
BASE = {
    "skeleton": (660, 24, 28, 335, 12),
    "zombie": (1120, 38, 32, 335, 2.8),
    "creeper": (980, 32, 34, 340, 2.5),
    "ender_dragon": (1320, 36, 38, 340, 3.8),
    "wither": (1240, 34, 38, 335, 11.5),
    "elder_guardian": (1280, 40, 36, 330, 10.5),
    "warden": (1580, 44, 38, 325, 3.7),
    "bee": (640, 22, 30, 345, 2.5),
    "blaze": (840, 28, 34, 335, 10.5),
    "cave_spider": (650, 24, 30, 350, 2.3),
    "charged_creeper": (1020, 34, 36, 340, 2.5),
    "chicken_jockey": (680, 24, 28, 350, 2.6),
    "drowned": (1040, 36, 34, 335, 3.6),
    "enderman": (720, 26, 32, 350, 3.4),
    "ghast": (880, 24, 36, 330, 11.5),
    "guardian": (820, 30, 34, 335, 11),
    "iron_golem": (1520, 44, 36, 325, 3.8),
    "killer_rabbit": (640, 24, 28, 355, 2.6),
    "magma_cube": (1260, 40, 34, 330, 2.6),
    "mutant_zombie": (1620, 42, 34, 325, 3),
    "panda": (1160, 38, 34, 335, 2.9),
    "phantom": (700, 24, 30, 350, 3.1),
    "piglin": (680, 26, 28, 340, 11),
    "piglin_brute": (1080, 36, 32, 345, 3.2),
    "ravager": (1540, 44, 36, 330, 3.8),
    "silverfish": (660, 28, 32, 345, 2.1),
    "skeleton_horse_rider": (1020, 34, 32, 355, 3.5),
    "slime": (1100, 34, 34, 335, 2.5),
    "spider": (740, 26, 30, 350, 2.7),
    "spider_jockey": (760, 28, 30, 340, 12),
    "stray": (660, 24, 28, 335, 13),
    "wither_skeleton": (980, 34, 32, 345, 3.3),
    "zombified_piglin": (1040, 36, 32, 345, 3),
    "pillager": (720, 28, 28, 340, 8.5),
}


def native_speed(tier):
    return float((Decimal(tier) / Decimal(340) * Decimal(".10")).quantize(Decimal(".000001"), rounding=ROUND_HALF_UP))


def update(catalog):
    heroes = catalog["professions"]
    if set(heroes) != set(BASE):
        raise ValueError("v7 base-stat mapping requires the authored 34 stable hero IDs")
    for hero_id, hero in heroes.items():
        health, armor, resist, speed_tier, attack_range = BASE[hero_id]
        hero["stats"].update(health=health, armor=armor, magic_resist=resist,
                             move_speed=native_speed(speed_tier), attack_range=attack_range)
    # The v7 table distinguishes the dragon's 340 circling and 325 grounded tiers.
    grounded = catalog["buffs"]["dragon_grounded"]
    grounded["stats"]["move_speed"] = round(native_speed(325) - native_speed(340), 6)
