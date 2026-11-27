#!/usr/bin/env python3
"""Compose Design v8 from its six scoped authors; write only when explicitly requested."""
import argparse
from copy import deepcopy
import json
from pathlib import Path
import re

from roster_v5 import DATA, write
from v6_progression_and_mobility import RANK_SERIES, fifth_value
from v7_base_stats import native_speed
import v8_cast_timings
import v8_roles_a, v8_roles_b, v8_roles_c, v8_roles_d, v8_roles_e, v8_roles_f

ROOT = Path(__file__).resolve().parents[2]
REFERENCE = ROOT / "docs/design-bundles/v8/mobarena-v8-handoff-package/mobarena-v8-complete-data.json"
AUTHORS = (v8_roles_a, v8_roles_b, v8_roles_c, v8_roles_d, v8_roles_e, v8_roles_f)


def compose(source):
    catalog = deepcopy(source)
    reference = json.loads(REFERENCE.read_text(encoding="utf-8"))
    expected = {h["id"] for h in reference["heroes"]}
    if set(catalog["professions"]) != expected:
        raise ValueError("Design v8 requires the existing 34 stable hero IDs")
    for author in AUTHORS:
        updated = author.update(catalog)
        # One author returns a detached copy; others preserve the traditional in-place API.
        if isinstance(updated, dict) and "professions" in updated:
            catalog = updated
    definitions = {
        "cc_immune": "持续期间免疫新施加的控制和强制位移，不移除已有控制；需要技能明确带有净化，才能解除已生效的控制。",
        "magic_immune": "持续期间免疫魔法伤害和新施加的负面状态，不移除已有状态。压制仍可生效，已有压制也无法被魔免解除。",
        "invulnerable": "持续期间免疫伤害和新施加的负面状态，包括压制；不移除已有状态或标记。",
        "invisible": "自己与友军可见半透明身形，敌人无法看见或选为攻击目标；范围伤害和非指向弹道仍可命中。普攻或施法会结束隐身。",
    }
    for key, description in definitions.items():
        catalog["buffs"][key]["description"] = description
    for row in reference["heroes"]:
        hero = catalog["professions"][row["id"]]
        base = row["base_stats_lv1"]
        movement = re.search(r"\d+(?:\.\d+)?", str(base["move_speed"]))
        reach = re.search(r"\d+(?:\.\d+)?", str(base["attack_range_edge_blocks"]))
        if not movement or not reach:
            raise ValueError(f"Missing base-stat conversion for {row['id']}")
        hero["stats"].update(health=base["hp"], armor=base["armor"], magic_resist=base["magic_resist"],
                             move_speed=native_speed(movement[0]), attack_range=float(reach[0]))
        radii = row["radii_blocks"]
        hero["combatRadii"] = dict(hit=radii["gameplay"], push=radii["pathing"], selection=radii["selection"])
        for skill in hero["skills"].values():
            if skill.get("trigger") in ("cast", "variant") or skill.get("learnedRankSlot"):
                skill["maxRank"] = 5
            if skill.get("maxRank") == 5:
                for field in ("description", "summary"):
                    if field in skill:
                        skill[field] = RANK_SERIES.sub(fifth_value, skill[field])
    v8_cast_timings.apply(catalog["professions"])
    catalog["designVersion"] = 8
    return catalog


def overview(before, catalog):
    rows = []
    for hero_id, hero in catalog["professions"].items():
        old = before["professions"][hero_id]["skills"]
        rows.append(dict(id=hero_id, name=hero["name"], skills=len(hero["skills"]),
                         manual=[key for key, s in hero["skills"].items() if s.get("trigger") in ("cast", "variant")],
                         added=sorted(set(hero["skills"]) - set(old)), removed=sorted(set(old) - set(hero["skills"]))))
    return dict(designVersion=8, heroes=len(rows), skills=sum(r["skills"] for r in rows),
                statuses=len(catalog["buffs"]), rows=rows, hashAudits="NOT_RUN_BY_USER_REQUEST")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="Write the composed catalog and standalone records")
    parser.add_argument("--report", type=Path)
    parser.add_argument("--snapshot", type=Path, help="Write a review snapshot outside production resources")
    args = parser.parse_args()
    path = DATA / "catalog/default.json"
    before = json.loads(path.read_text(encoding="utf-8"))
    catalog = compose(before)
    report = overview(before, catalog)
    if args.write:
        write(path, catalog, True)
        for key, row in catalog["professions"].items(): write(DATA / f"professions/{key}.json", row)
        for key, row in catalog["buffs"].items(): write(DATA / f"statuses/{key}.json", row)
        # Resource reload reads standalone records, so retired statuses cannot remain as stale overrides.
        status_root = (DATA / "statuses").resolve()
        for key in set(before["buffs"]) - set(catalog["buffs"]):
            retired = (status_root / f"{key}.json").resolve()
            if retired.parent != status_root:
                raise ValueError("Retired status path escaped authored resources")
            retired.unlink(missing_ok=True)
    if args.report: write(args.report, report)
    if args.snapshot:
        if args.snapshot.resolve().is_relative_to(DATA.resolve()):
            raise ValueError("Review snapshots must not bypass the production --write gate")
        write(args.snapshot, catalog)
    print(f"Design v8: {report['heroes']} heroes, {report['skills']} skills, {report['statuses']} statuses; "
          + ("production records written" if args.write else "in-memory composition only"))


if __name__ == "__main__":
    main()
