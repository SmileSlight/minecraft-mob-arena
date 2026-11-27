#!/usr/bin/env python3
"""Check v7 source-table calibration, authored profiles and Pillager resource closure."""

import argparse
from copy import deepcopy
import json
from pathlib import Path
import re

from roster_v5 import DATA, ROOT
from v7_base_stats import BASE, native_speed
from v7_combat_radii import RADII
from v7_feedback import HEROES, update as update_feedback
from v7_hover import HEIGHTS
from v7_pillager import update as update_pillager


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def require(condition, message):
    if not condition:
        raise ValueError(message)


def source_table(catalog):
    source = ROOT.parent / "docs/hero-v7-monster-overhaul.zh-CN.md"
    rows = [line for line in source.read_text(encoding="utf-8").splitlines()
            if re.match(r"\| \d{2} \|", line)]
    require(len(rows) == 34, "v7 source table must contain the 34 numbered rows")
    for hero_id, line in zip(BASE, rows, strict=True):
        row = [re.sub(r"[*`]", "", value).strip() for value in line.split("|")[1:-1]]
        health, armor, resist, tier, attack_range = BASE[hero_id]
        armor_source, resist_source = map(int, row[8].split("/"))
        expected = (int(row[7]), armor_source, resist_source,
                    int(re.search(r"\d+", row[9])[0]), float(row[10].split("/")[0]))
        require((health, armor, resist, tier, attack_range) == expected, f"v7 base table differs: {hero_id}")
        radii = tuple(float(row[index].split("/")[1].strip()) for index in (4, 6, 5))
        require(RADII[hero_id] == radii, f"v7 radius table differs: {hero_id}")
        hero = catalog["professions"][hero_id]
        values = hero["stats"]
        require(tuple(values[key] for key in ("health", "armor", "magic_resist", "move_speed", "attack_range"))
                == (health, armor, resist, native_speed(tier), attack_range), f"stale base stats: {hero_id}")
        require(tuple(hero["combatRadii"][key] for key in ("hit", "selection", "push")) == radii,
                f"stale combat radii: {hero_id}")


def assets(catalog):
    root = ROOT / "src/main/resources/assets/mobarena"
    missing, visited = set(), set()

    def resource(kind, identifier):
        if not isinstance(identifier, str) or not identifier.startswith("mobarena:"):
            return
        path = root / kind / (identifier.split(":", 1)[1] + (".png" if kind == "textures" else ".json"))
        if path in visited:
            return
        visited.add(path)
        if not path.is_file():
            missing.add(str(path.relative_to(ROOT)))
        elif kind != "textures":
            walk(read(path))

    def walk(value):
        if isinstance(value, list):
            for child in value:
                walk(child)
        elif isinstance(value, dict):
            for key, child in value.items():
                if key in ("parent", "model") and isinstance(child, str):
                    resource("models", child)
                elif key == "texture" and isinstance(child, str):
                    resource("textures", child)
                elif key == "textures" and isinstance(child, dict):
                    for texture in child.values():
                        resource("textures", texture)
                walk(child)

    items = ["kit/pillager/basic", "pillager_crossbow"]
    items += [f"skill_icon/pillager/{skill}" for skill in catalog["professions"]["pillager"]["skills"]]
    items += [f"weapon/pillager/{state}" for state in ("idle", "loaded", "empty", "charged", "finale", "cannon", "cannon_finale")]
    items += [f"weapon/pillager/{state}attack_{frame}" for state in ("", "charged_", "cannon_", "cannon_finale_") for frame in range(6)]
    for item in items:
        resource("items", "mobarena:" + item)
    art = read(root / "arena_art.json")
    require("pillager" in art["weapons"], "Missing arena_art.weapons.pillager")
    require(art["skillSlots"].get("pillager") == dict(passive="magazine", q="powder_bolt", w="smokescreen",
                                                    e="quick_slide", r="curtain_salvo"), "Missing/stale Pillager skill-slot binding")
    if missing:
        raise ValueError("Missing Pillager item/model/texture resources:\n" + "\n".join(sorted(missing)))
    print(f"Pillager item reference closure: {len(visited)} authored items/models/textures")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--assets", action="store_true", help="also require the dedicated Pillager item/model/texture graph")
    args = parser.parse_args()
    catalog = read(DATA / "catalog/default.json")
    require(catalog.get("designVersion") == 7, "Catalog designVersion must identify the v7 author pipeline")
    require(set(catalog["professions"]) == set(BASE) == set(HEROES), "Stable hero ID set differs from v7")
    source_table(catalog)
    for hero_id, height in HEIGHTS.items():
        hover = catalog["professions"][hero_id]["presentation"]["hover"]
        require(hover.get("enabled") and hover["height"] == height, f"Stale v7 hover offset: {hero_id}")
    require(catalog["professions"]["ender_dragon"]["presentation"]["hover"].get("disabledBuff") == "dragon_grounded",
            "The dragon's grounded form must disable hover")
    expected = deepcopy(catalog)
    update_pillager(expected)
    update_feedback(expected)
    # Base stats are authored by the later total-table mapping, not the candidate recipe.
    expected["professions"]["pillager"]["stats"] = catalog["professions"]["pillager"]["stats"]
    require(expected == catalog, "Stale v7 Pillager or feedback author output; run tools/roster_v6.py")
    meta = read(ROOT / "tools/v7_pillager.author.json")
    for relative in meta["sourceDocuments"] + list(meta["referenceBoards"].values()):
        require((ROOT.parent / relative).is_file(), f"Missing author reference: {relative}")
    hero = catalog["professions"]["pillager"]
    require(hero["weapon"]["model"] == meta["ids"]["weaponModel"], "Pillager weapon stable ID differs")
    require(hero["skins"] == [meta["ids"]["skin"]], "Pillager skin stable ID differs")
    passive = hero["skills"][hero["passiveId"]]
    levels = [passive["requiredLevel"] + rank * passive["levelStep"] for rank in range(passive["maxRank"])]
    require(levels == meta["rankMapping"]["passiveLevels"], "Pillager passive thresholds differ")
    rules, skills = hero["pillager"], hero["skills"]
    def fifth(effect):
        return effect["amount"] + 4 * effect.get("perRank", 0)
    require(meta["rankMapping"]["fifthRank"] == dict(
        omenDamage=rules["finale"]["omenDamage"] + 4 * rules["finale"]["omenDamagePerRank"],
        powderFirstDamage=fifth(skills["powder_bolt"]["effects"][0]),
        powderBlastDamage=fifth(skills["powder_bolt"]["powderTrail"]["damage"]),
        smokeImpactDamage=fifth(skills["smokescreen"]["smokeImpact"]),
        slideNextShotBonus=round(rules["magazine"]["slideBoost"] + 4 * rules["magazine"]["slideBoostPerRank"], 6),
        salvoShotDamage=fifth(skills["curtain_salvo"]["salvo"]["shotDamage"]),
        salvoFinalDamage=fifth(skills["curtain_salvo"]["salvo"]["finalDamage"])), "Pillager fifth-rank author metadata differs")
    require(hero["skills"]["quick_slide"].get("movementRangeScale", 1) == 1, "Pillager slide inherited v6 range scaling")
    require(hero["weapon"]["presentation"]["animation"]["keyframes"], "Missing dedicated Pillager attack poses")
    require(rules["slide"]["distance"] == meta["confirmedRules"]["slideDistance"], "Pillager slide distance differs")
    require(skills["curtain_salvo"]["salvo"]["shotPeriodTicks"] == meta["confirmedRules"]["salvoMinimumShotPeriodTicks"],
            "Pillager manual shot gate differs")
    for key, value in catalog["professions"].items():
        require(read(DATA / f"professions/{key}.json") == value, f"Stale standalone hero: {key}")
    for key in meta["ids"]["statuses"]:
        require(read(DATA / f"statuses/{key}.json") == catalog["buffs"][key], f"Stale status: {key}")
    for key in meta["ids"]["visuals"]:
        require(read(DATA / f"visuals/{key}.json") == catalog["visuals"][key], f"Stale visual: {key}")
    if args.assets:
        assets(catalog)
    print("v7 author check OK: 34 source-table heroes, 6 feedback archetypes, stable Pillager IDs/ranks/references")
    print("Static author/reference evidence only; gameplay and image fidelity are not verified.")


if __name__ == "__main__":
    main()
