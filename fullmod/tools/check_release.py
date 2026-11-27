#!/usr/bin/env python3
"""Audit the mapped JAR and launcher bundle without running Minecraft or unit tests."""

import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]
NATIVE_SCENES = "assets/mobarena/native_skill_scenes.json"
CATALOG = "data/mobarena/mobarena/catalog/default.json"
SCENE_STAGES = ("windup", "warning", "cast", "projectile", "field", "impact")
SHIELDS = {"universal", "magic", "black", "physical", "spell", "projectile"}
OBJECTS = {"tear", "feint", "salvo", "bank", "blob", "hop_blob", "pad"}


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
    skills = scenes.get("skills", {})
    if len(heroes) != 33 or set(skills) != set(heroes):
        raise ValueError("Native manifest does not cover the JAR's exact 33 hero IDs")
    if len(statuses) != 87 or set(scenes.get("statuses", {})) != set(statuses):
        raise ValueError("Native manifest does not cover the JAR's exact 87 status IDs")
    if set(scenes.get("shields", {})) != SHIELDS or set(scenes.get("objects", {})) != OBJECTS:
        raise ValueError("Native manifest must contain the six shield and seven object IDs")
    rows = {}
    for row in report.get("skills", []):
        identity = (row.get("hero"), row.get("skill"))
        if identity in rows:
            raise ValueError(f"Duplicate native report skill: {identity}")
        rows[identity] = row
    expected_ids = {(hero, skill) for hero, definition in heroes.items() for skill in definition["skills"]}
    if len(expected_ids) != 205 or set(rows) != expected_ids:
        raise ValueError("Native report does not cover the JAR's exact 205 skill IDs")
    hashes, references, max_layer, max_stage = set(), set(), 0, 0
    sources = {"object": {}, "visual": {}}
    for hero, definition in sorted(heroes.items()):
        if set(skills[hero]) != set(definition["skills"]):
            raise ValueError(f"Native skill IDs differ from JAR catalog: {hero}")
        for skill, rule in definition["skills"].items():
            scene, row = skills[hero][skill], rows[(hero, skill)]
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
    reference_root = (ROOT.parent / "docs/art-concepts/skill-vfx").resolve(strict=True)
    for relative, expected in report["referenceSha256"].items():
        path = (ROOT.parent / relative).resolve(strict=True)
        if not path.is_relative_to(reference_root) or not path.is_file() or digest(path.read_bytes()) != expected:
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
    for name in required_classes:
        if f"dev/mobarena/fullmod/{name}.class" not in names:
            raise ValueError(f"Missing native-scene runtime class: {name}")
    return {"present": True, "schema": 1, **counts,
            "catalog_sha256": report["catalogSha256"], "scene_sha256": report["sceneSha256"],
            "report_sha256": digest(report_raw), "reference_hashes_verified": len(references),
            "runtime_classes_present": sorted(required_classes), **boundaries}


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
        native_scenes = audit_native_scenes(archive, names, catalog)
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
