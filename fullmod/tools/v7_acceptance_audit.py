"""Read-only v7 source/resource closure audit; NEVER an in-game acceptance test.

Only the requested report below the repository's target/ directory is written.
No author recipes, resource generators, Minecraft processes or simulations run.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
from pathlib import Path
import re
import subprocess
import sys


ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "fullmod/src/main/resources"
DATA = RES / "data/mobarena/mobarena"
ASSETS = RES / "assets/mobarena"
HEROES = (
    "skeleton", "zombie", "creeper", "ender_dragon", "wither", "elder_guardian",
    "warden", "bee", "blaze", "cave_spider", "charged_creeper", "chicken_jockey",
    "drowned", "enderman", "ghast", "guardian", "iron_golem", "killer_rabbit",
    "magma_cube", "mutant_zombie", "panda", "phantom", "piglin", "piglin_brute",
    "ravager", "silverfish", "skeleton_horse_rider", "slime", "spider",
    "spider_jockey", "stray", "wither_skeleton", "zombified_piglin", "pillager",
)
WAVES = {
    "P2": ("ender_dragon", "blaze", "charged_creeper", "ravager"),
    "P3": ("creeper", "wither", "elder_guardian", "ghast"),
    "P4": ("bee", "guardian", "phantom", "chicken_jockey"),
    "P5": ("cave_spider", "killer_rabbit", "silverfish", "spider"),
    "P6": ("magma_cube", "panda", "slime"),
}
MONSTERS = frozenset(hero for heroes in WAVES.values() for hero in heroes)
STAGES = {"windup", "warning", "cast", "projectile", "field", "impact"}
CANONICAL_ADAPTERS = {
    "humanoid_agile_65", "humanoid_heavy_65", "humanoid_heavy_80", "mounted_duo",
    "quadruped_beast", "floating_hover", "arthropod_creeping", "elastic_cube_gel",
}
HOVER_HEIGHTS = {"ender_dragon": .75, "wither": .50, "elder_guardian": .40, "bee": .45,
                 "blaze": .40, "ghast": .80, "guardian": .45, "phantom": .65}


def digest(value):
    raw = json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":"), allow_nan=False)
    return hashlib.sha256(raw.encode("utf-8")).hexdigest()


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def nodes(value):
    if isinstance(value, dict):
        yield value
        for child in value.values():
            yield from nodes(child)
    elif isinstance(value, list):
        for child in value:
            yield from nodes(child)


def without_cosmetics(value):
    """Keep geometry/timing; omit labels and colors to flag exact recolor clones."""
    if isinstance(value, dict):
        return {key: without_cosmetics(child) for key, child in value.items()
                if key not in {"color", "id", "features", "reference", "material"}}
    if isinstance(value, list):
        return [without_cosmetics(child) for child in value]
    return value


def spatial_stages(scene):
    """Ignore recoloring, layer names and clock-only changes when comparing legacy geometry."""
    return {stage: [{key: without_cosmetics(layer.get(key)) for key in ("space", "offset", "scale", "mesh")}
                    for layer in layers]
            for stage, layers in scene.get("stages", {}).items()}


def audit():
    failures, observations, heroes = [], [], []

    def check(valid, message):
        if not valid:
            failures.append(message)

    catalog = read(DATA / "catalog/default.json")
    professions, statuses = catalog["professions"], catalog["buffs"]
    scenes = read(ASSETS / "native_skill_scenes.json")
    meshes = read(ASSETS / "costume_meshes.json")
    actions = read(ASSETS / "v7_action_profiles.json")
    baseline = None
    baseline_result = subprocess.run(
        ["git", "show", "HEAD:fullmod/src/main/resources/assets/mobarena/native_skill_scenes.json"],
        cwd=ROOT, capture_output=True, check=False)
    if baseline_result.returncode == 0:
        baseline = json.loads(baseline_result.stdout)
    else:
        observations.append({"baselineComparison": "not_available", "reason": "HEAD native scenes unavailable"})
    check(set(professions) == set(HEROES), "Catalog must contain the 34 stable hero IDs")
    check(set(scenes["skills"]) == set(professions), "Native scene hero IDs differ from catalog")
    check(set(scenes["statuses"]) == set(statuses), "Native status scene IDs differ from catalog")
    check(actions.get("visualOnly") is True and len(actions.get("adapters", [])) == 7,
          "Action manifest must declare seven visual-only adapters")
    check(set(actions.get("heroes", {})) == set(professions), "Action manifest hero IDs differ from catalog")
    check(len(actions.get("touchpoints", [])) == 5, "Action manifest must declare five touchpoints")
    check(set(scenes["shields"]) == {"universal", "physical", "magic", "black", "spell", "projectile"},
          "Six shield visual IDs are incomplete")
    model_shapes = {}
    scene_shapes = {}
    for number, hero in enumerate(HEROES, 1):
        definition = professions.get(hero)
        if definition is None:
            continue
        separate_path = DATA / f"professions/{hero}.json"
        check(separate_path.is_file(), f"Missing profession resource: {hero}")
        if separate_path.is_file():
            check(read(separate_path) == definition, f"Independent profession differs from catalog: {hero}")
        radii = definition.get("combatRadii", {})
        check(set(radii) >= {"hit", "selection", "push"}, f"Missing three radii: {hero}")
        for key in ("hit", "selection", "push"):
            value = radii.get(key)
            check(isinstance(value, (int, float)) and not isinstance(value, bool)
                  and math.isfinite(value) and .05 <= value <= 4, f"Invalid radius: {hero}/{key}")
        presentation = definition.get("presentation", {})
        hurt = presentation.get("hurtProfile", "")
        feedback = presentation.get("feedback", {})
        action = actions.get("heroes", {}).get(hero, {})
        requested_rig = presentation.get("rigAdapter", hurt)
        actual_rig = actions.get("aliases", {}).get(requested_rig, requested_rig)
        if actual_rig not in actions.get("adapters", []):
            actual_rig = action.get("rigAdapter")
        check(actual_rig == action.get("rigAdapter"), f"Action fallback differs from runtime catalog adapter: {hero}")
        hit_radius = radii.get("hit")
        expected_tier = round(hit_radius * 100) if isinstance(hit_radius, (int, float)) and math.isfinite(hit_radius) else None
        check(action.get("radiusTier") == expected_tier, f"Action radius tier differs: {hero}")
        check(hurt in CANONICAL_ADAPTERS, f"Missing/noncanonical hurt adapter: {hero}/{hurt}")
        check(feedback.get("archetype") in {"heavy", "assassin", "shooter", "explosive", "tidal", "elastic"},
              f"Missing/noncanonical feedback archetype: {hero}")
        if hero in HOVER_HEIGHTS:
            hover = presentation.get("hover", {})
            check(hover.get("enabled") is True and hover.get("height") == HOVER_HEIGHTS[hero],
                  f"Missing/stale v7 authored hover height: {hero}")
            if hero == "ender_dragon":
                check(hover.get("disabledBuff") == "dragon_grounded", "Dragon hover lacks real grounded-state gate")
        skills = definition["skills"]
        hero_scenes = scenes["skills"].get(hero, {})
        check(set(hero_scenes) == set(skills), f"Native skill IDs differ: {hero}")
        for skill, rule in skills.items():
            if int(rule.get("slot", 0)) > 0:
                check(rule.get("maxRank") == 5, f"Active/alternate rank cap differs from five: {hero}/{skill}")
            scene = hero_scenes.get(skill, {})
            check(set(scene.get("stages", {})) == STAGES, f"Missing six explicit stages: {hero}/{skill}")
            reference = scene.get("reference", "")
            reference_path = (ROOT / reference).resolve()
            check(reference_path.is_relative_to(ROOT / "docs") and reference_path.is_file(),
                  f"Missing/unsafe scene reference: {hero}/{skill}/{reference}")
            if hero in MONSTERS:
                expected_reference = f"docs/art-concepts-v7-monsters/skill-vfx/{number:02d}-{hero.replace('_', '-')}-monster-vfx.jpg"
                check(reference == expected_reference, f"Monster scene references a different hero/edition board: {hero}/{skill}")
                old_scene = baseline.get("skills", {}).get(hero, {}).get(skill) if baseline else None
                if old_scene is not None and old_scene.get("reference", "").startswith("docs/art-concepts/skill-vfx/"):
                    check(digest(spatial_stages(scene)) != digest(spatial_stages(old_scene)),
                          f"Monster scene differs from HEAD only in cosmetics/clock metadata: {hero}/{skill}")
            elif hero == "pillager":
                check(reference == "docs/art-concepts/skill-vfx/34-pillager-vfx.jpg",
                      f"Pillager scene references a different hero/edition board: {skill}")
            if scene:
                shape_hash = digest(without_cosmetics(scene.get("stages", {})))
                scene_shapes.setdefault(shape_hash, []).append(f"{hero}/{skill}")
        styles = (hero, "ender_dragon_grounded") if hero == "ender_dragon" else (hero,)
        anatomy = {}
        for style in styles:
            mesh = meshes.get(style, {})
            # Skeleton owns a separate independent archer mesh in the retained v6 path.
            if style != "skeleton":
                check(bool(mesh.get("bones")), f"Missing baked costume bones: {style}")
            for folder in ("textures/entity/costume", "textures/gui/costume_portrait"):
                check((ASSETS / folder / f"{style}.png").is_file(), f"Missing visual resource: {folder}/{style}")
            bones = mesh.get("bones", {})
            if hero in MONSTERS:
                check(mesh.get("rig") == "monster", f"Monster hero still uses humanoid rig: {style}")
                bounds = mesh.get("visualBounds")
                valid_bounds = (isinstance(bounds, list) and len(bounds) == 2
                                and all(isinstance(row, list) and len(row) == 3 for row in bounds)
                                and all(isinstance(value, (int, float)) and math.isfinite(value)
                                        for row in bounds for value in row)
                                and all(low < high for low, high in zip(*bounds)))
                check(valid_bounds, f"Missing/malformed monster render bounds: {style}")
                visited = set()
                for name, bone in bones.items():
                    check(bone.get("parent") is None or bone.get("parent") in visited,
                          f"Missing/out-of-order bone parent: {style}/{name}")
                    visited.add(name)
                shape = {name: {"parent": bone.get("parent"), "offset": bone.get("offset"),
                                "rotation": bone.get("rotation"),
                                "boxes": [row[2:8] for row in bone.get("boxes", [])]}
                         for name, bone in bones.items()}
                model_shapes.setdefault(digest(shape), []).append(style)
            anatomy[style] = {"rig": mesh.get("rig", "humanoid"), "bones": len(bones),
                              "boxes": sum(len(b.get("boxes", [])) for b in bones.values())}
        heroes.append({"number": number, "id": hero, "radii": radii, "hurtProfile": hurt,
                       "rigAdapter": actual_rig,
                       "feedbackArchetype": feedback.get("archetype"), "skills": list(skills),
                       "stats": definition.get("stats", {}), "anatomy": anatomy})
    for status, definition in statuses.items():
        path = DATA / f"statuses/{status}.json"
        check(path.is_file() and read(path) == definition, f"Independent status differs/missing: {status}")
    archer = ASSETS / "skeleton_archer.json"
    check(archer.is_file() and bool(read(archer).get("bones")), "Missing skeleton's dedicated archer mesh")
    for style in ("skeleton_horse_mount", "spider_mount", "chicken_mount"):
        check(bool(meshes.get(style, {}).get("bones")), f"Missing retained mount bones: {style}")
        check((ASSETS / "textures/entity/costume" / f"{style}.png").is_file(), f"Missing retained mount texture: {style}")
    expected_hero_shields = {(hero, effect.get("shieldType", "universal"))
                            for hero in MONSTERS | {"pillager"} if hero in professions
                            for rule in professions[hero]["skills"].values()
                            for effect in nodes(rule) if effect.get("type") == "shield"}
    authored_hero_shields = {(hero, kind) for hero, definitions in scenes.get("heroShields", {}).items()
                            for kind in definitions}
    check(expected_hero_shields == authored_hero_shields,
          f"Monster/Pillager shield-type lease closure: missing={sorted(expected_hero_shields-authored_hero_shields)}, "
          f"extra={sorted(authored_hero_shields-expected_hero_shields)}")
    for hero, kind in authored_hero_shields:
        shield_scene = scenes["heroShields"][hero][kind]
        check(bool(shield_scene.get("stages", {}).get("field")), f"Hero shield lacks persistent lease geometry: {hero}/{kind}")
    for duplicates in model_shapes.values():
        # Two poses of the same dragon may share anatomy; independent heroes may not.
        check(len({style.removesuffix("_grounded") for style in duplicates}) == 1,
              f"Exact monster mesh geometry reused across heroes: {duplicates}")
    duplicate_scenes = [entries for entries in scene_shapes.values()
                        if len({entry.split("/", 1)[0] for entry in entries}) > 1]
    observations.append({"exactSceneGeometryReuseIgnoringColor": duplicate_scenes,
                         "meaning": "Review shared/automatic effects manually; geometry uniqueness is not fidelity proof"})
    anatomy_tests = {
        "blaze": (r"rod_\d+_\d+", {f"rod_{layer}_{index}" for layer in range(3) for index in range(4)}),
        "ghast": (r"tentacle_\d+", {f"tentacle_{index}" for index in range(9)}),
        "silverfish": (r"segment_\d+", {f"segment_{index}" for index in range(7)}),
        "magma_cube": (r"layer_\d+", {f"layer_{index}" for index in range(5)}),
        "cave_spider": (r"leg_(left|right)_\d+", {f"leg_{side}_{index}" for side in ("left", "right") for index in range(4)}),
        "spider": (r"leg_(left|right)_\d+", {f"leg_{side}_{index}" for side in ("left", "right") for index in range(4)}),
    }
    for hero, (pattern, expected) in anatomy_tests.items():
        names = meshes.get(hero, {}).get("bones", {})
        actual = {name for name in names if re.fullmatch(pattern, name)}
        check(actual == expected, f"Native anatomy mismatch: {hero}, missing={sorted(expected-actual)}, extra={sorted(actual-expected)}")
    source_hooks = {
        "geometry": "fullmod/src/main/java/dev/mobarena/fullmod/server/ArenaGeometry.java",
        "feedbackContract": "fullmod/src/main/java/dev/mobarena/fullmod/FeedbackPackets.java",
        "feedbackConfig": "fullmod/src/main/java/dev/mobarena/fullmod/data/FeedbackProfile.java",
        "feedbackAuthority": "fullmod/src/main/java/dev/mobarena/fullmod/server/ArenaHitFeedback.java",
        "pillagerAuthority": "fullmod/src/main/java/dev/mobarena/fullmod/server/PillagerRuntime.java",
        "pillagerInput": "fullmod/src/client/java/dev/mobarena/fullmod/client/PillagerClient.java",
        "monsterAnimation": "fullmod/src/client/java/dev/mobarena/fullmod/client/MonsterCostumePose.java",
        "actionAdapter": "fullmod/src/client/java/dev/mobarena/fullmod/client/FeedbackActionAdapters.java",
        "localFeedback": "fullmod/src/client/java/dev/mobarena/fullmod/client/ClientHitFeedback.java",
        "feedbackGeometry": "fullmod/src/client/java/dev/mobarena/fullmod/visual/GpuHitFeedback.java",
    }
    for name, relative in source_hooks.items():
        check((ROOT / relative).is_file(), f"Missing runtime source hook: {name}/{relative}")
    source_hashes = {relative: hashlib.sha256((ROOT / relative).read_bytes()).hexdigest()
                     for relative in source_hooks.values() if (ROOT / relative).is_file()}
    return {
        "schema": 1,
        "label": "STATIC SOURCE/RESOURCE CLOSURE — NOT IN-GAME",
        "runtimeAcceptance": "NOT_PERFORMED_BY_THIS_TOOL",
        "imageFidelityAcceptance": "NOT_PERFORMED_BY_THIS_TOOL",
        "multiplayerPrivacyAcceptance": "NOT_PERFORMED_BY_THIS_TOOL",
        "performanceAcceptance": "NOT_MEASURED_BY_THIS_TOOL",
        "publication": "NOT_EVALUATED_BY_THIS_TOOL",
        "counts": {"heroes": len(professions), "skills": sum(len(h["skills"]) for h in professions.values()),
                   "statuses": len(statuses), "monsterHeroes": len(MONSTERS),
                   "heroShieldScenes": len(authored_hero_shields)},
        "catalogSha256": hashlib.sha256((DATA / "catalog/default.json").read_bytes()).hexdigest(),
        "baselineNativeScenesSha256": hashlib.sha256(baseline_result.stdout).hexdigest() if baseline is not None else None,
        "sourceSha256": source_hashes,
        "passed": not failures,
        "failures": failures,
        "observations": observations,
        "heroes": heroes,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--report", type=Path, default=ROOT / "target/v7-acceptance-static.json")
    args = parser.parse_args()
    destination = args.report.resolve()
    if not destination.is_relative_to((ROOT / "target").resolve()):
        parser.error("Report destination must remain below this repository's target/ directory")
    try:
        report = audit()
    except Exception as error:
        # A broken resource must overwrite an earlier PASS, never leave stale success on disk.
        report = {"schema": 1, "label": "STATIC SOURCE/RESOURCE CLOSURE — NOT IN-GAME",
                  "runtimeAcceptance": "NOT_PERFORMED_BY_THIS_TOOL",
                  "imageFidelityAcceptance": "NOT_PERFORMED_BY_THIS_TOOL",
                  "multiplayerPrivacyAcceptance": "NOT_PERFORMED_BY_THIS_TOOL",
                  "performanceAcceptance": "NOT_MEASURED_BY_THIS_TOOL",
                  "publication": "NOT_EVALUATED_BY_THIS_TOOL", "counts": {}, "passed": False,
                  "failures": [f"Audit could not complete: {type(error).__name__}: {error}"]}
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(report["label"])
    print(json.dumps({"passed": report["passed"], "counts": report["counts"],
                      "failureCount": len(report["failures"]), "report": str(destination)}, ensure_ascii=False))
    for failure in report["failures"]:
        print("FAIL: " + failure)
    return 0 if report["passed"] else 1


if __name__ == "__main__":
    sys.exit(main())
