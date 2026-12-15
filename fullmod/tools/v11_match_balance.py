"""Tune the live profession resources and their built-in fallback for 5v5.

Run after the existing hero authors. Values are absolute so a second run cannot
compound a modifier. The Fabric reload path reads professions/*.json first.
"""
import argparse
import json
from pathlib import Path

DATA = Path(__file__).resolve().parents[1] / "src/main/resources/data/mobarena/mobarena"

# Basic reach between the edges of two combat circles. Keep the longest poke
# on the archers, with a shorter band for mages and the scatter crossbow.
RANGED_REACH = {
    "pillager": 7.0, "elder_guardian": 7.25, "blaze": 7.5, "guardian": 7.75,
    "ghast": 8.0, "wither": 8.0, "piglin": 8.25, "spider_jockey": 8.5,
    "skeleton": 9.0, "stray": 9.5,
}
FINALE_REACH = 8.5
SKELETON_STRIDE_DISTANCE = 5.5

# Per-level growth. Preserve base damage, ammunition mechanics, resource curves,
# passive thresholds and attack periods that have bespoke timing animations.
#                         HP       AD    AP   armor   MR
GROWTH = {
    "bee":                 (35,    2.4,  5.2,  1.25, 1.10),
    "blaze":               (33,    2.5,  6.0,  1.00, 1.05),
    "cave_spider":         (39,    3.8,  4.6,  1.45, 1.20),
    "charged_creeper":     (55,    2.9,  4.0,  2.00, 1.45),
    "creeper":             (51,    3.0,  5.0,  1.85, 1.40),
    "drowned":             (43,    3.0,  4.6,  1.55, 1.35),
    "elder_guardian":      (47,    2.1,  4.2,  1.75, 1.45),
    "ender_dragon":        (45,    3.2,  5.4,  1.55, 1.40),
    "enderman":            (37,    4.4,  0.0,  1.30, 1.15),
    "ghast":               (31,    2.5,  6.2,  0.95, 1.05),
    "guardian":            (36,    2.8,  5.4,  1.20, 1.10),
    "iron_golem":          (54,    3.2,  0.0,  2.10, 1.60),
    "killer_rabbit":       (38,    4.3,  0.0,  1.35, 1.15),
    "magma_cube":          (53,    3.5,  3.6,  1.90, 1.45),
    "mutant_zombie":       (55,    3.2,  0.0,  2.05, 1.45),
    "panda":               (48,    3.9,  2.2,  1.80, 1.30),
    "phantom":             (36,    4.4,  0.0,  1.25, 1.15),
    "piglin":              (33,    4.3,  0.0,  1.10, 0.90),
    "piglin_brute":        (48,    4.5,  0.0,  1.70, 1.30),
    "pillager":            (34,    4.1,  2.0,  1.20, 0.95),
    "ravager":             (53,    3.4,  0.0,  2.00, 1.60),
    "silverfish":          (42,    3.2,  3.4,  1.55, 1.40),
    "skeleton":            (32,    4.5,  0.0,  1.10, 0.90),
    "skeleton_horse_rider": (47,   4.2,  0.0,  1.65, 1.30),
    "slime":               (54,    2.8,  3.8,  1.95, 1.50),
    "spider":              (38,    4.3,  0.0,  1.35, 1.20),
    "spider_jockey":       (33,    4.0,  0.0,  1.15, 0.90),
    "stray":               (31,    4.0,  2.8,  1.00, 0.90),
    "warden":              (52,    3.4,  3.5,  2.00, 1.65),
    "wither":              (40,    2.7,  5.0,  1.45, 1.40),
    "wither_skeleton":     (46,    4.5,  0.0,  1.65, 1.35),
    "zombie":              (50,    3.6,  0.0,  2.00, 1.25),
    "zombified_piglin":    (47,    4.1,  0.0,  1.70, 1.30),
}

# Set early durability separately from late-game growth. This keeps ranged
# zoning and multiple area control effects from also winning short trades.
BASE_HP = {
    "bee": 680, "cave_spider": 715, "elder_guardian": 1090, "ender_dragon": 1120,
    "ghast": 740, "iron_golem": 1330, "killer_rabbit": 700, "mutant_zombie": 1380,
    "ravager": 1320, "silverfish": 775, "warden": 1350, "wither": 970,
}

# Stable effect index, effect type, rank-one value, gain per additional rank.
# Repeated effects are authored per pulse. Dual-target heals share a single line.
SKILLS = {
    "bee": [("dust", 2, "heal", 55, 16), ("wingbeat", 1, "shield", 62, 20),
            ("flower", 0, "heal", 14, 5)],
    "blaze": [("salvo", 1, "damage", 26, 9), ("furnace", 2, "damage", 80, 23)],
    "cave_spider": [("pinch", 0, "damage", 57, 17), ("mine", 1, "damage", 30, 11)],
    "charged_creeper": [("spark", 0, "damage", 62, 18), ("spark", 2, "chain_damage", 46, 15)],
    "creeper": [("spark", 0, "damage", 73, 22), ("defuse", 0, "shield", 105, 24)],
    "drowned": [("shore", 3, "heal", 56, 17), ("shore", 4, "heal", 56, 17),
                ("surge", 0, "chain_damage", 58, 18)],
    "elder_guardian": [("ray", 0, "damage", 39, 12), ("sanctum", 3, "heal", 54, 16)],
    "ender_dragon": [("breath", 0, "damage", 34, 10), ("landed_jaws", 0, "damage", 115, 26),
                     ("cloud", 0, "damage", 60, 19)],
    "enderman": [("ambush", 0, "blink_strike", 58, 18), ("frenzy_step", 0, "blink_strike", 25, 9)],
    "ghast": [("tear", 0, "object", 72, 22), ("salvo", 0, "object", 54, 17)],
    "guardian": [("scale", 0, "damage", 47, 14), ("prism", 1, "damage", 120, 33)],
    "iron_golem": [("poppy", 0, "shield", 85, 26), ("uppercut", 0, "damage", 65, 19)],
    "killer_rabbit": [("roll", 0, "damage", 51, 14), ("grove", 0, "execute", 100, 29)],
    "magma_cube": [("splash", 1, "damage", 52, 15), ("vent", 0, "damage", 55, 17)],
    "mutant_zombie": [("rend", 0, "damage", 65, 19), ("carrion", 0, "damage", 93, 27)],
    "panda": [("roll", 0, "damage", 56, 17), ("nap", 0, "shield", 46, 14)],
    "phantom": [("dive", 1, "damage", 66, 20), ("dive", 0, "damage", 79, 25)],
    "piglin": [("bolt", 0, "damage", 60, 19), ("bolt", 1, "damage", 39, 12)],
    "piglin_brute": [("axe", 0, "break_shield", 105, 30), ("axe", 1, "damage", 69, 21)],
    "pillager": [("powder_bolt", 0, "damage", 45, 14)],
    "ravager": [("uppercut", 0, "damage", 65, 19), ("watch", 0, "damage", 68, 21)],
    "silverfish": [("gnaw", 0, "damage", 47, 16), ("gnaw", 1, "damage", 38, 11)],
    "skeleton": [("shaft", 0, "damage", 50, 16), ("palisade", 0, "damage", 115, 34)],
    "skeleton_horse_rider": [("edge", 0, "damage", 73, 23), ("scabbard", 0, "damage", 65, 21)],
    "slime": [("body_slam", 0, "damage", 77, 24)],
    "spider": [("pounce", 0, "damage", 76, 23)],
    "spider_jockey": [("shaft", 0, "damage", 46, 15), ("shove", 0, "damage", 54, 18)],
    "stray": [("fletch", 0, "damage", 60, 17), ("fletch", 1, "damage", 44, 12)],
    "warden": [("tap", 0, "damage", 70, 20), ("sonic", 0, "damage", 165, 45)],
    "wither": [("skull", 0, "damage", 66, 20), ("chorus_skull", 0, "chain_damage", 48, 15)],
    "wither_skeleton": [("edge", 0, "damage", 76, 22), ("scabbard", 0, "damage", 55, 17)],
    "zombie": [("lunge", 1, "damage", 70, 23), ("ironhide", 0, "shield", 111, 24)],
    "zombified_piglin": [("sword", 2, "damage", 60, 20), ("sword", 0, "damage", 65, 20)],
}

# Item scaling is especially sensitive to repeated hits and high-health builds.
# Each coefficient is also visible in the detailed tooltip.
RATIOS = [
    ("blaze", "furnace", 2, "apRatio", 0.40, "法术强度"),
    ("cave_spider", "mine", 1, "apRatio", 0.14, "法术强度"),
    ("drowned", "surge", 0, "apRatio", 0.32, "法术强度"),
    ("elder_guardian", "ray", 0, "apRatio", 0.25, "法术强度"),
    ("ender_dragon", "cloud", 0, "apRatio", 0.32, "法术强度"),
    ("iron_golem", "watch", 1, "ownerMissingHealth", 0.035, "自身已损生命值"),
    ("panda", "nap", 2, "ownerMissingHealth", 0.17, "自身已损生命值"),
    ("warden", "sonic", 0, "apRatio", 0.40, "法术强度"),
    ("wither", "chorus_skull", 0, "apRatio", 0.28, "法术强度"),
]

# The original descriptions omitted the per-hit numbers for these attacks.
DETAILED_TEXT = {
    ("magma_cube", "splash"): (
        "向前重砸，每道震波造成{values}（+45%攻击力）点物理伤害并击退敌人。"
        "灼烧中的敌人还会眩晕0.65秒。命中后，敌人脚下会在0.5至1秒后再爆发一道同范围震波。"),
    ("mutant_zombie", "carrion"): (
        "连续跳砸三次，每次落地造成{values}（+70%攻击力）点物理伤害，"
        "使敌人减速35%，持续1.2秒，并施加0.85秒恐惧。每跳后可按技能键重选落点，也可以移动准星衔接下一跳。"),
}


def sequence(first, step):
    return "/".join(f"{first + step * rank:g}" for rank in range(5))


def replace_number(skill, before, after):
    text = skill["description"]
    if before not in text and after not in text:
        raise ValueError(f"Missing {before!r} in {skill['name']}")
    skill["description"] = text.replace(before, after)


def tune_reach(heroes):
    for key, reach in RANGED_REACH.items():
        hero = heroes[key]
        if hero["weapon"]["mode"] != "ranged":
            raise ValueError(f"Unexpected weapon mode for {key}")
        hero["stats"]["attack_range"] = reach

    # The magazine switches the actual range on the fourth shot. Leave the
    # deployed ultimate's separate targeting cone and projectile reach alone.
    pillager = heroes["pillager"]
    magazine = pillager["pillager"]["magazine"]
    trait = pillager["skills"]["magazine"]
    scatter = RANGED_REACH["pillager"]
    replace_number(trait, f"射程{magazine['scatterRange']:g}格", f"射程{scatter:g}格")
    replace_number(trait, f"射程增至{magazine['finaleRange']:g}格", f"射程增至{FINALE_REACH:g}格")
    magazine.update(scatterRange=scatter, finaleRange=FINALE_REACH)

    # Stride checks center distance. Preserve its trigger near the same
    # fraction of an ordinary hero's maximum center-to-center spacing.
    notch = heroes["skeleton"]["skills"]["notch"]
    condition = notch["condition"]
    if condition["type"] != "distance_at_least" or condition["subject"] != "target":
        raise ValueError("Unexpected skeleton/notch condition")
    replace_number(notch, f"至少{condition['value']:g}格", f"至少{SKELETON_STRIDE_DISTANCE:g}格")
    condition["value"] = SKELETON_STRIDE_DISTANCE


def tune(heroes):
    tune_reach(heroes)
    for key, (health, attack, power, armor, resist) in GROWTH.items():
        hero = heroes[key]
        if key in BASE_HP:
            hero["stats"]["health"] = BASE_HP[key]
        growth = hero["growth"]
        growth.update(health=health, attack_damage=attack, armor=armor, magic_resist=resist)
        if power or "ability_power" in growth:
            growth["ability_power"] = power

    for key, adjustments in SKILLS.items():
        for skill_id, index, effect_type, first, step in adjustments:
            skill = heroes[key]["skills"][skill_id]
            effect = skill["effects"][index]
            if effect["type"] != effect_type:
                raise ValueError(f"Unexpected effect in {key}/{skill_id} at {index}")
            values = sequence(first, step)
            if (key, skill_id) in DETAILED_TEXT:
                skill["description"] = DETAILED_TEXT[key, skill_id].format(values=values)
            else:
                before = sequence(effect["amount"], effect["perRank"])
                replace_number(skill, before, values)
            effect.update(amount=first, perRank=step)

    for key, skill_id, index, field, value, unit in RATIOS:
        skill = heroes[key]["skills"][skill_id]
        effect = skill["effects"][index]
        target = effect["scaling"] if field == "ownerMissingHealth" else effect
        replace_number(skill, f"{target[field] * 100:g}%{unit}", f"{value * 100:g}%{unit}")
        target[field] = value


def write_file(path, data):
    text = json.dumps(data, indent=2, ensure_ascii=False, allow_nan=False) + "\n"
    if path.read_text(encoding="utf-8") != text:
        path.write_text(text, encoding="utf-8", newline="\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="publish to profession files and built-in catalog")
    args = parser.parse_args()
    catalog_path = DATA / "catalog/default.json"
    catalog = json.loads(catalog_path.read_text(encoding="utf-8"))
    heroes = catalog["professions"]
    paths = {key: DATA / "professions" / f"{key}.json" for key in GROWTH}
    for key, path in paths.items():
        heroes[key] = json.loads(path.read_text(encoding="utf-8"))
    tune(heroes)
    if args.write:
        for key, path in paths.items():
            write_file(path, heroes[key])
        write_file(catalog_path, catalog)
    print(f"{len(GROWTH)} heroes, {len(RANGED_REACH)} ranged basics, {sum(map(len, SKILLS.values()))} effect adjustments, "
          f"{len(RATIOS)} scaling changes ({'written' if args.write else 'in memory'})")


if __name__ == "__main__":
    main()
