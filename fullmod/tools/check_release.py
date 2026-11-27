#!/usr/bin/env python3
"""Audit the mapped JAR and launcher bundle without running Minecraft or unit tests."""

import argparse
import hashlib
from io import BytesIO
import json
from pathlib import Path
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]
NATIVE_SCENES = "assets/mobarena/native_skill_scenes.json"
CATALOG = "data/mobarena/mobarena/catalog/default.json"
SCENE_STAGES = ("windup", "warning", "cast", "projectile", "field", "impact")
SHIELDS = {"universal", "magic", "black", "physical", "spell", "projectile"}
OBJECTS = {"tear", "feint", "salvo", "bank", "blob", "hop_blob", "pad"}
V7_MONSTERS = {
    "creeper": 3, "ender_dragon": 4, "wither": 5, "elder_guardian": 6,
    "bee": 8, "blaze": 9, "cave_spider": 10, "charged_creeper": 11, "chicken_jockey": 12,
    "ghast": 15, "guardian": 16, "killer_rabbit": 18, "magma_cube": 19, "panda": 21,
    "phantom": 22, "ravager": 25, "silverfish": 26, "slime": 28, "spider": 29,
}
V7_HEROES = set(V7_MONSTERS) | {"pillager"}
V7_RUNTIME_VISUALS = {
    "pillager_scatter_hit": {"hero": "pillager", "skill": "magazine", "stage": "impact", "empowered": False,
                            "sourceClass": "dev/mobarena/fullmod/server/PillagerRuntime.class", "dispatch": "visual:pillager_scatter_hit"},
    "pillager_finale_blast": {"hero": "pillager", "skill": "magazine", "stage": "impact", "empowered": True,
                             "sourceClass": "dev/mobarena/fullmod/server/PillagerRuntime.class", "dispatch": "visual:pillager_finale_blast"},
}


def v7_reference(hero, category):
    if hero == "pillager":
        return f"docs/art-concepts/{category}/34-pillager-{'vfx' if category == 'skill-vfx' else 'icons'}.jpg"
    suffix = "vfx" if category == "skill-vfx" else "icons"
    return f"docs/art-concepts-v7-monsters/{category}/{V7_MONSTERS[hero]:02d}-{hero.replace('_', '-')}-monster-{suffix}.jpg"


def digest(data):
    return hashlib.sha256(data).hexdigest()


def canonical(value):
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":"), allow_nan=False).encode("utf-8")


def objects(value):
    if isinstance(value, dict):
        yield value
        for child in value.values():
            yield from objects(child)
    elif isinstance(value, list):
        for child in value:
            yield from objects(child)


def scene_metrics(scene, label):
    if scene.get("hidden") is True:
        if scene.get("stages"):
            raise ValueError(f"Hidden status exposes visible geometry: {label}")
        return {}, 0
    stages = scene.get("stages", {})
    if set(stages) != set(SCENE_STAGES):
        raise ValueError(f"Missing or unknown native scene stage: {label}")
    result, max_layer = {}, 0
    for stage in SCENE_STAGES:
        layers = stages[stage]
        if not isinstance(layers, list) or len(layers) > 12:
            raise ValueError(f"Invalid native layer list: {label}.{stage}")
        layer_ids, part_count, stage_faces = set(), 0, 0
        for layer in layers:
            identity = layer.get("id")
            mesh = layer.get("mesh", [])
            if not identity or identity in layer_ids or not isinstance(mesh, list) or not 1 <= len(mesh) <= 256:
                raise ValueError(f"Invalid layer identity or mesh: {label}.{stage}")
            layer_ids.add(identity)
            layer_faces = 0
            for part in mesh:
                kind = part.get("kind")
                if kind in {"box", "shard", "spike"}:
                    faces = {"box": 6, "shard": 8, "spike": 4}[kind]
                elif kind in {"ring", "arc"}:
                    faces = part.get("segments", 24)
                elif kind == "sphere":
                    faces = part.get("segments", 12) * part.get("rings", 6)
                elif kind in {"line", "tube"}:
                    faces = (len(part.get("points", [])) - 1) * (4 if kind == "tube" else 2)
                else:
                    raise ValueError(f"Unknown native primitive: {label}.{stage}.{identity}.{kind}")
                if type(faces) is not int or faces <= 0:
                    raise ValueError(f"Invalid native primitive face count: {label}.{stage}.{identity}")
                layer_faces += faces
            if layer_faces > 1536:
                raise ValueError(f"Native layer face budget exceeded: {label}.{stage}.{identity}")
            max_layer = max(max_layer, layer_faces)
            part_count += len(mesh)
            stage_faces += layer_faces
        if stage_faces > 2048:
            raise ValueError(f"Native stage face budget exceeded: {label}.{stage}")
        result[stage] = {"layers": len(layers), "parts": part_count, "faces": stage_faces}
    return result, max_layer


def audit_native_scenes(archive, names, catalog):
    if NATIVE_SCENES not in names:
        if catalog.get("designVersion", 0) >= 7 or "pillager" in catalog.get("professions", {}):
            raise ValueError("v7 archive is missing its required native skill scene manifest")
        return {"present": False, "audit": "not_applicable_to_legacy_archive"}
    scene_raw = archive.read(NATIVE_SCENES)
    scenes = json.loads(scene_raw)
    report_path = ROOT / "art/native_skill_scenes_report.json"
    report_raw = report_path.read_bytes()
    report = json.loads(report_raw)
    if type(scenes.get("schema")) is not int or scenes["schema"] != 1 or scenes.get("units") != "meters":
        raise ValueError("Unsupported native scene manifest schema or units")
    if type(report.get("schema")) is not int or report["schema"] != 1:
        raise ValueError("Unsupported native scene report schema")
    if scenes.get("stages") != list(SCENE_STAGES):
        raise ValueError("Native manifest stage order differs from geometry hash order")
    if scenes.get("budgets") != {"layerFaces": 1536, "nearSceneFaces": 2048, "frameFaces": 8192}:
        raise ValueError("Native manifest and renderer face budgets differ")
    if report.get("catalogSha256") != digest(archive.read(CATALOG)) or report.get("sceneSha256") != digest(scene_raw):
        raise ValueError("Native report catalog/scene SHA256 differs from the JAR")
    heroes, statuses = catalog["professions"], catalog["buffs"]
    is_v7 = catalog.get("designVersion", 0) >= 7 or "pillager" in heroes
    expected_heroes, expected_skills, expected_statuses = (34, 210, 92) if is_v7 else (33, 205, 87)
    skills = scenes.get("skills", {})
    if len(heroes) != expected_heroes or set(skills) != set(heroes):
        raise ValueError(f"Native manifest does not cover the JAR's exact {expected_heroes} hero IDs")
    if len(statuses) != expected_statuses or set(scenes.get("statuses", {})) != set(statuses):
        raise ValueError(f"Native manifest does not cover the JAR's exact {expected_statuses} status IDs")
    if set(scenes.get("shields", {})) != SHIELDS or set(scenes.get("objects", {})) != OBJECTS:
        raise ValueError("Native manifest must contain the six shield and seven object IDs")
    rows = {}
    for row in report.get("skills", []):
        identity = (row.get("hero"), row.get("skill"))
        if identity in rows:
            raise ValueError(f"Duplicate native report skill: {identity}")
        rows[identity] = row
    expected_ids = {(hero, skill) for hero, definition in heroes.items() for skill in definition["skills"]}
    if len(expected_ids) != expected_skills or set(rows) != expected_ids:
        raise ValueError(f"Native report does not cover the JAR's exact {expected_skills} skill IDs")
    hashes, references, max_layer, max_stage = set(), set(), 0, 0
    sources = {"object": {}, "visual": {}}
    for hero, definition in sorted(heroes.items()):
        if set(skills[hero]) != set(definition["skills"]):
            raise ValueError(f"Native skill IDs differ from JAR catalog: {hero}")
        for skill, rule in definition["skills"].items():
            scene, row = skills[hero][skill], rows[(hero, skill)]
            if is_v7 and hero in V7_HEROES:
                if scene.get("reference") != v7_reference(hero, "skill-vfx") or row.get("edition") != "v7":
                    raise ValueError(f"v7 skill does not reference its exact original hero board: {hero}.{skill}")
            metrics, layer_faces = scene_metrics(scene, f"{hero}.{skill}")
            if not metrics["cast"]["layers"] or not metrics["impact"]["layers"]:
                raise ValueError(f"Missing native cast/contact scene: {hero}.{skill}")
            if rule.get("area", {}).get("delay", 0) > 0 and not metrics["warning"]["layers"]:
                raise ValueError(f"Missing public warning for delayed skill: {hero}.{skill}")
            geometry = [[layer["mesh"] for layer in scene["stages"][stage]] for stage in SCENE_STAGES]
            geometry_hash = digest(canonical(geometry))
            if row.get("geometrySha256") != geometry_hash or row.get("stages") != metrics:
                raise ValueError(f"Native report geometry SHA/metrics are stale: {hero}.{skill}")
            expected = {"heroName": definition.get("name", hero), "skillName": rule.get("name", skill),
                        "slot": rule.get("slot", 0), "trigger": rule.get("trigger", ""),
                        "reference": scene.get("reference"), "features": scene.get("features")}
            if any(row.get(key) != value for key, value in expected.items()):
                raise ValueError(f"Native report catalog/scene metadata is stale: {hero}.{skill}")
            hashes.add(geometry_hash)
            references.add(scene["reference"])
            max_layer = max(max_layer, layer_faces)
            max_stage = max(max_stage, *(metric["faces"] for metric in metrics.values()))
            for effect in objects(rule):
                group = sources.get(effect.get("type"))
                if group is not None:
                    group.setdefault(effect["key"], []).append([hero, skill])
    for group in ("statuses", "shields"):
        for identity, scene in scenes[group].items():
            scene_metrics(scene, f"{group}.{identity}")
            if is_v7 and not scene.get("hidden"):
                references.add(scene["reference"])
    hero_shield_count = 0
    if is_v7:
        if not V7_HEROES <= set(heroes):
            raise ValueError("v7 native scenes require nineteen stable monster IDs and Pillager")
        expected_shields = {(hero, effect.get("shieldType", "universal"))
                            for hero in V7_HEROES for rule in heroes[hero]["skills"].values()
                            for effect in objects(rule) if effect.get("type") == "shield"}
        authored_shields = {(hero, kind) for hero, definitions in scenes.get("heroShields", {}).items()
                            for kind in definitions}
        if expected_shields != authored_shields:
            raise ValueError(f"Actual v7 source hero/type shield leases differ from visual overrides: "
                             f"missing={sorted(expected_shields-authored_shields)}, extra={sorted(authored_shields-expected_shields)}")
        for hero, kind in sorted(authored_shields):
            scene = scenes["heroShields"][hero][kind]
            metrics, _ = scene_metrics(scene, f"heroShields.{hero}.{kind}")
            if kind not in SHIELDS or not metrics["field"]["layers"] or scene.get("reference") != v7_reference(hero, "skill-vfx"):
                raise ValueError(f"Invalid source hero/type shield lease scene: {hero}.{kind}")
            references.add(scene["reference"])
        hero_shield_count = len(authored_shields)
        extra_counts = {"heroShieldScenes": hero_shield_count, "v7Heroes": len(V7_HEROES),
                        "v7SkillRecords": sum(hero in V7_HEROES for hero, _ in expected_ids),
                        "sceneBytes": len(scene_raw)}
        if any(type(report.get(key)) is not int or report[key] != value for key, value in extra_counts.items()):
            raise ValueError("v7 report hero/shield/source counts or scene length differ from the JAR")
        if len(scene_raw) > 8 * 1024 * 1024 or report.get("v7AuthorCheck") != "strict_original_reference_and_changed_authored_stages":
            raise ValueError("v7 report author contract or native 8 MiB file budget differs")
        if report.get("runtimeVisualSources") != V7_RUNTIME_VISUALS:
            raise ValueError("v7 native report lacks the exact explicit runtime semantic visual provenance")
        for key, source in V7_RUNTIME_VISUALS.items():
            if key not in catalog.get("visuals", {}) or source["sourceClass"] not in names:
                raise ValueError(f"v7 runtime semantic visual lacks its catalog ID or actual dispatcher class: {key}")
            if source["dispatch"].encode("utf-8") not in archive.read(source["sourceClass"]):
                raise ValueError(f"Packaged runtime does not contain its declared semantic visual dispatch: {key}")
            binding = {field: source[field] for field in ("hero", "skill", "stage", "empowered")}
            if scenes.get("visuals", {}).get(key) != binding:
                raise ValueError(f"v7 runtime semantic visual has a different native binding: {key}")
            sources["visual"].setdefault(key, []).append([source["hero"], source["skill"]])
    for source_type, group, report_key in (("object", "objects", "objectSources"), ("visual", "visuals", "visualSources")):
        if set(scenes.get(group, {})) != set(sources[source_type]) or report.get(report_key) != sources[source_type]:
            raise ValueError(f"Native {group} bindings/source coverage differ from the JAR catalog")
        for identity, binding in scenes[group].items():
            for entry in (binding, *binding.get("byHero", {}).values()):
                profile = skills.get(entry.get("hero"), {}).get(entry.get("skill"), {})
                if not profile.get("stages", {}).get(entry.get("stage")):
                    raise ValueError(f"Native binding references a missing/empty stage: {group}.{identity}")
    counts = {"heroes": len(heroes), "skillRecords": len(expected_ids), "statuses": len(statuses),
              "hiddenStatuses": sum(scene.get("hidden") is True for scene in scenes["statuses"].values()),
              "shields": len(SHIELDS), "objects": len(OBJECTS), "semanticVisuals": len(scenes["visuals"]),
              "uniqueSkillGeometries": len(hashes), "maxLayerFaces": max_layer, "maxStageFaces": max_stage}
    if any(type(report.get(key)) is not int or report[key] != value for key, value in counts.items()):
        raise ValueError("Native report counts or geometry budgets differ from the JAR manifest")
    if set(report.get("referenceSha256", {})) != references:
        raise ValueError("Native report reference hash coverage differs from the skill scenes")
    reference_roots = [(ROOT.parent / "docs/art-concepts/skill-vfx").resolve(strict=True)]
    if is_v7:
        reference_roots.append((ROOT.parent / "docs/art-concepts-v7-monsters/skill-vfx").resolve(strict=True))
    for relative, expected in report["referenceSha256"].items():
        path = (ROOT.parent / relative).resolve(strict=True)
        if not any(path.is_relative_to(root) for root in reference_roots) or not path.is_file() or digest(path.read_bytes()) != expected:
            raise ValueError(f"Native VFX reference SHA256 differs from report: {relative}")
    boundaries = {"audit": "source_geometry_and_reference_coverage_only", "runtimeValidation": "not_performed",
                  "imageFidelityAcceptance": "requires_in_game_reference_comparison"}
    if any(report.get(key) != value for key, value in boundaries.items()):
        raise ValueError("Native report must not claim runtime or image-fidelity acceptance")
    required_classes = {
        "visual/NativeSkillScenes", "client/ClientStatusCounts", "client/HeroResourceBars", "client/HeroResourceLabels",
        "SceneStatusPackets", "SceneStatusPackets$Counts", "SceneStatusPackets$Target", "SceneStatusPackets$PrivateMarks",
        "SceneStatusPackets$Terrain", "client/ClientTerrain", "server/HeroResourceView", "server/StatusCountSync",
    }
    if (ROOT / "src/client/java/dev/mobarena/fullmod/visual/NativeSceneSchema.java").is_file():
        required_classes.add("visual/NativeSceneSchema")
    if is_v7:
        required_classes.update({"FeedbackPackets", "FeedbackPackets$Event", "data/FeedbackProfile", "server/ArenaHitFeedback",
                                 "server/PillagerRuntime", "server/PillagerMagazine", "client/PillagerClient",
                                 "client/ClientHitFeedback", "visual/GpuHitFeedback", "client/FeedbackActionAdapters",
                                 "client/MonsterCostumePose", "server/ArenaGeometry", "client/ClientArenaGeometry",
                                 "client/CameraOcclusion", "client/mixin/CameraOcclusionMixin",
                                 "client/mixin/CameraSectionOcclusionMixin"})
    for name in required_classes:
        if f"dev/mobarena/fullmod/{name}.class" not in names:
            raise ValueError(f"Missing native-scene runtime class: {name}")
    return {"present": True, "schema": 1, **counts, "hero_shield_scenes": hero_shield_count,
            "catalog_sha256": report["catalogSha256"], "scene_sha256": report["sceneSha256"],
            "report_sha256": digest(report_raw), "reference_hashes_verified": len(references),
            "runtime_classes_present": sorted(required_classes), **boundaries}


def audit_v7_monster_icons(archive, names, catalog):
    """Verify original SHA pins, exact crop pixels and existing GUI routing in the mapped JAR."""
    if catalog.get("designVersion", 0) < 7 and "pillager" not in catalog["professions"]:
        return {"present": False, "audit": "not_applicable_to_legacy_archive"}
    from PIL import Image

    report_path = ROOT / "art/v7_monster_skill_icons_report.json"
    report_raw = report_path.read_bytes()
    report = json.loads(report_raw)
    if report.get("version") != 1 or report.get("author") != "fullmod/art/v7_monster_skill_icons.py":
        raise ValueError("Unsupported v7 monster icon author report")
    if "not in-game" not in report.get("verification", "") or report.get("outputSize") != [256, 256]:
        raise ValueError("v7 icon report must declare the actual 256px crop and static verification boundary")
    original_manifest = json.loads((ROOT.parent / "docs/design-bundles/v7/manifest.json").read_bytes())
    original_pins = {row["path"]: row["sha256"] for row in original_manifest["files"]}
    sources = {}
    for row in report.get("sources", []):
        hero = row.get("hero")
        if hero not in V7_MONSTERS or hero in sources:
            raise ValueError(f"Unexpected/duplicate v7 icon source: {hero}")
        relative = v7_reference(hero, "skill-icons")
        source = (ROOT.parent / relative).resolve(strict=True)
        raw = source.read_bytes()
        expected = original_pins.get(relative)
        if (row.get("path") != relative or expected is None or row.get("sha256") != expected
                or digest(raw) != expected or row.get("size") != [1280, 720] or row.get("originalUnmodified") is not True):
            raise ValueError(f"v7 icon source differs from original archive SHA/metadata: {hero}")
        with Image.open(BytesIO(raw)) as picture:
            if picture.format != "JPEG" or picture.size != (1280, 720) or picture.mode != "RGB":
                raise ValueError(f"v7 icon source is not the original 1280x720 RGB JPEG: {hero}")
        sources[hero] = (relative, raw, expected)
    if set(sources) != set(V7_MONSTERS):
        raise ValueError("v7 monster icon report does not cover all nineteen exact source boards")
    if report.get("sourceSHA256") != {relative: expected for relative, _, expected in sources.values()}:
        raise ValueError("v7 monster icon source hash index is stale")
    heroes = catalog["professions"]
    grids = {}
    for hero in V7_MONSTERS:
        definition = heroes[hero]
        by_slot = {rule.get("slot"): skill for skill, rule in definition["skills"].items()
                   if rule.get("trigger") == "cast" and rule.get("slot") in (1, 2, 3, 4)}
        if set(by_slot) != {1, 2, 3, 4}:
            raise ValueError(f"v7 icon canonical slot mapping is incomplete: {hero}")
        grids[hero] = [definition["passiveId"], *(by_slot[slot] for slot in (1, 2, 3, 4))]
    grids["ender_dragon"] = ["crystal", "breath", "landed_jaws", "sweep", "glide", "cloud"]
    grids["wither"] = ["armor", "skull", "chorus_skull", "brand", "ward", "storm"]
    crops = {}
    for row in report.get("sourceCropManifest", []):
        hero, skill = row.get("hero"), row.get("baseSkill")
        key = (hero, skill)
        if hero not in sources or key in crops or skill not in grids[hero]:
            raise ValueError(f"Unknown/duplicate v7 source crop: {key}")
        cell = grids[hero].index(skill)
        count = len(grids[hero])
        centers = [(x, 189) for x in (276, 640, 1004)] + [(x, 529) for x in ((276, 640, 1004) if count == 6 else (458, 822))]
        x, y = centers[cell]
        box = [x - 166, y - 166, x + 166, y + 166]
        relative, source_raw, expected_source = sources[hero]
        if (row.get("cell") != cell or row.get("source") != relative or row.get("sourceSHA256") != expected_source
                or row.get("cropLTRB") != box or row.get("cropSize") != [332, 332] or row.get("outputSize") != [256, 256]
                or row.get("resampling") != "LANCZOS downsample only"):
            raise ValueError(f"v7 original crop coordinates or source metadata differ: {hero}.{skill}")
        with Image.open(BytesIO(source_raw)) as source:
            image = source.crop(box).resize((256, 256), Image.Resampling.LANCZOS)
            encoded = BytesIO()
            image.save(encoded, format="PNG")
            crops[key] = encoded.getvalue()
    expected_crops = {(hero, skill) for hero, grid in grids.items() for skill in grid}
    if set(crops) != expected_crops:
        raise ValueError("v7 icon report crop coverage differs from the exact nineteen-board cell mapping")
    shared = {("ender_dragon", "seam"): "sweep", ("wither", "chorus_break"): "ward"}
    records = {}
    runtime_textures = set()

    def textures(model, visited=None):
        visited = set() if visited is None else visited
        if not isinstance(model, str) or not model.startswith("mobarena:") or model in visited:
            return []
        visited.add(model)
        resource = "assets/mobarena/models/" + model.removeprefix("mobarena:") + ".json"
        if resource not in names:
            raise ValueError(f"Missing v7 icon runtime model: {model}")
        data = json.loads(archive.read(resource))
        found = sorted({value for value in data.get("textures", {}).values()
                        if isinstance(value, str) and value.startswith("mobarena:item/skill/")})
        return found or textures(data.get("parent", ""), visited)

    for row in report.get("icons", []):
        hero, skill = row.get("hero"), row.get("skill")
        key = (hero, skill)
        if hero not in V7_MONSTERS or skill not in heroes[hero]["skills"] or key in records:
            raise ValueError(f"Unknown/duplicate v7 output icon: {key}")
        rule = heroes[hero]["skills"][skill]
        base = skill if skill in grids[hero] else shared.get(key)
        if base is None and int(rule.get("slot", 0)) == 0:
            base = heroes[hero]["passiveId"]
        if base is None:
            raise ValueError(f"v7 active/alternate lacks an approved icon source cell: {hero}.{skill}")
        resource = f"assets/mobarena/textures/item/skill/{hero}/{skill}.png"
        relative = "fullmod/src/main/resources/" + resource
        expected_raw = crops[(hero, base)]
        if (row.get("baseSkill") != base or row.get("sourceCell") != grids[hero].index(base)
                or row.get("output") != relative or row.get("outputSHA256") != digest(expected_raw)
                or row.get("outputSize") != [256, 256] or row.get("slot") != rule.get("slot")
                or row.get("trigger") != rule.get("trigger", "cast") or row.get("hidden") != rule.get("hidden", False)
                or resource not in names or archive.read(resource) != expected_raw):
            raise ValueError(f"v7 icon differs from exact original crop/report/catalog: {hero}.{skill}")
        selector = f"assets/mobarena/items/skill_icon/{hero}/{skill}.json"
        expected_selector = "fullmod/src/main/resources/" + selector if selector in names else None
        if row.get("existingSelector") != expected_selector:
            raise ValueError(f"v7 icon selector existence/metadata differs: {hero}.{skill}")
        actual_textures = []
        if selector in names:
            model = json.loads(archive.read(selector)).get("model", {}).get("model")
            actual_textures = textures(model)
            if not actual_textures:
                raise ValueError(f"v7 displayed icon has no packaged flat sprite: {hero}.{skill}")
        elif skill in grids[hero] or int(rule.get("slot", 0)) > 0:
            raise ValueError(f"Missing v7 displayed skill selector: {hero}.{skill}")
        if row.get("existingRuntimeTextures") != actual_textures:
            raise ValueError(f"v7 icon runtime texture aliases differ from report: {hero}.{skill}")
        runtime_textures.update(actual_textures)
        records[key] = row
    expected_records = {(hero, skill) for hero in V7_MONSTERS for skill in heroes[hero]["skills"]}
    if set(records) != expected_records:
        raise ValueError("v7 monster icon output IDs do not match the JAR catalog")
    legacy_proc_aliases = {("charged_creeper", "anger_hit"): ("creeper", "fuse"),
                          ("charged_creeper", "anger_hurt"): ("creeper", "fuse")}
    for identity, row in records.items():
        hero, skill = identity
        expected_png = crops[(hero, row["baseSkill"])]
        for texture in row["existingRuntimeTextures"]:
            target = tuple(texture.removeprefix("mobarena:item/skill/").split("/"))
            if target not in records:
                raise ValueError(f"v7 runtime icon alias escapes the authored monster set: {texture}")
            if target == legacy_proc_aliases.get(identity):
                continue
            resource = "assets/mobarena/textures/item/skill/" + "/".join(target) + ".png"
            if target[0] != hero or archive.read(resource) != expected_png:
                raise ValueError(f"v7 displayed skill routes to a different original crop: {hero}.{skill} -> {texture}")
    for texture in runtime_textures:
        texture_path = texture.removeprefix("mobarena:item/skill/")
        if tuple(texture_path.split("/")) not in records:
            raise ValueError(f"v7 runtime icon alias escapes the authored monster set: {texture}")
    counts = {"sourceBoardCount": len(sources), "sourceCellCount": len(crops), "outputCount": len(records)}
    if any(type(report.get(key)) is not int or report[key] != value for key, value in counts.items()):
        raise ValueError("v7 monster icon report counts are stale")
    return {"present": True, "source_boards": len(sources), "source_crops": len(crops),
            "png_outputs_verified": len(records), "runtime_texture_aliases_verified": len(runtime_textures),
            "report_sha256": digest(report_raw), "source_archive_pins_verified": True,
            "audit": "original_source_SHA_and_exact_crop_pixels_only", "runtime_validation": "not_performed"}


def audit(jar, pack):
    raw = jar.read_bytes()
    with ZipFile(jar) as archive:
        bad = archive.testzip()
        if bad:
            raise ValueError(f"Corrupt JAR entry: {bad}")
        names = set(archive.namelist())
        metadata = json.loads(archive.read("fabric.mod.json"))
        if metadata["id"] != "mobarena" or jar.name != f"mobarena-{metadata['version']}.jar":
            raise ValueError("Expected the mapped, versioned MobArena release JAR")
        resources = 0
        for source in (ROOT / "src/main/resources", ROOT / "src/client/resources"):
            for path in sorted(source.rglob("*")):
                if not path.is_file():
                    continue
                relative = path.relative_to(source).as_posix()
                if relative == NATIVE_SCENES and NATIVE_SCENES not in names:
                    continue
                expected = path.read_bytes()
                if relative == "fabric.mod.json":
                    expected = expected.replace(b"${modVersion}", metadata["version"].encode("ascii"))
                if relative not in names or archive.read(relative) != expected:
                    raise ValueError(f"Stale or missing source resource: {relative}")
                resources += 1
        classes = [name for name in names if name.endswith(".class")]
        for name in classes:
            header = archive.read(name)[:8]
            if header[:4] != b"\xca\xfe\xba\xbe" or int.from_bytes(header[6:8], "big") != 65:
                raise ValueError(f"Expected Java 21 classfile: {name}")
        mixins = []
        for config in metadata.get("mixins", []):
            path = config if isinstance(config, str) else config["config"]
            rule = json.loads(archive.read(path))
            prefix = rule.get("package", "").replace(".", "/")
            for side in ("mixins", "client", "server"):
                for entry in rule.get(side, []):
                    target = prefix + "/" + entry.replace(".", "/") + ".class"
                    if target not in names:
                        raise ValueError(f"Missing registered Mixin: {target}")
                    mixins.append(target)
        if len(mixins) != len(set(mixins)):
            raise ValueError("A Mixin is registered more than once")
        catalog = json.loads(archive.read(CATALOG))
        for hero, definition in catalog["professions"].items():
            if definition.get("id") != hero:
                raise ValueError(f"Inconsistent hero identity: {hero}")
            packaged = json.loads(archive.read(f"data/mobarena/mobarena/professions/{hero}.json"))
            if definition != packaged:
                raise ValueError(f"Catalog and individual record differ: {hero}")
        for status, definition in catalog["buffs"].items():
            packaged = json.loads(archive.read(f"data/mobarena/mobarena/statuses/{status}.json"))
            if definition != packaged:
                raise ValueError(f"Catalog and individual status record differ: {status}")
        native_scenes = audit_native_scenes(archive, names, catalog)
        v7_monster_icons = audit_v7_monster_icons(archive, names, catalog)
        art_manifest = json.loads((ROOT / "art/roster_v5_art_manifest.json").read_text(encoding="utf-8"))
        art_resources = (ROOT / "src/main/resources").resolve(strict=True)
        for relative, expected in art_manifest["files"].items():
            source = (ROOT / relative.replace("\\", "/")).resolve(strict=True)
            if not source.is_file():
                raise ValueError(f"Artwork manifest entry is not a file: {relative}")
            resource = source.relative_to(art_resources).as_posix()
            if digest(archive.read(resource)) != expected:
                raise ValueError(f"Derived artwork differs from manifest: {resource}")
    with ZipFile(pack) as bundle:
        bad = bundle.testzip()
        if bad:
            raise ValueError(f"Corrupt MRPACK entry: {bad}")
        index = json.loads(bundle.read("modrinth.index.json"))
        if index["versionId"] != metadata["version"]:
            raise ValueError("Launcher version and JAR version differ")
        if bundle.read("overrides/mods/" + jar.name) != raw:
            raise ValueError("Launcher bundle contains a different JAR")
        if index["dependencies"]["minecraft"] != metadata["depends"]["minecraft"]:
            raise ValueError("Launcher and JAR target different Minecraft versions")
    return {
        "version": metadata["version"],
        "minecraft": metadata["depends"]["minecraft"],
        "java_class_major": 65,
        "heroes": len(catalog["professions"]),
        "skill_records": sum(len(hero["skills"]) for hero in catalog["professions"].values()),
        "statuses": len(catalog["buffs"]),
        "source_resources_verified": resources,
        "java_classes_verified": len(classes),
        "registered_mixins_present": len(mixins),
        "derived_art_outputs_verified": len(art_manifest["files"]),
        "native_skill_scenes": native_scenes,
        "v7_monster_skill_icons": v7_monster_icons,
        "jar": {"file": jar.name, "bytes": len(raw), "sha256": digest(raw)},
        "mrpack": {"file": pack.name, "bytes": pack.stat().st_size, "sha256": digest(pack.read_bytes())},
        "embedded_jar_identical": True,
        "runtime_validation": "not_performed",
        "unit_tests": "not_run",
        "publication": "not_evaluated_by_static_audit",
        "publication_note": "Artifact validation snapshot only; check Git refs, the pull request and the release for publication status.",
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("mrpack", type=Path)
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()
    result = json.dumps(audit(args.jar, args.mrpack), indent=2, ensure_ascii=False) + "\n"
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(result, encoding="utf-8")
    print(result, end="")


if __name__ == "__main__":
    main()
