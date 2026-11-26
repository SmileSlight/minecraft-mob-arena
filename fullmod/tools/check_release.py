#!/usr/bin/env python3
"""Audit the mapped JAR and launcher bundle without running Minecraft or unit tests."""

import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]


def digest(data):
    return hashlib.sha256(data).hexdigest()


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
        catalog = json.loads(archive.read("data/mobarena/mobarena/catalog/default.json"))
        for hero, definition in catalog["professions"].items():
            if definition.get("id") != hero:
                raise ValueError(f"Inconsistent hero identity: {hero}")
            packaged = json.loads(archive.read(f"data/mobarena/mobarena/professions/{hero}.json"))
            if definition != packaged:
                raise ValueError(f"Catalog and individual record differ: {hero}")
        art_manifest = json.loads((ROOT / "art/roster_v5_art_manifest.json").read_text(encoding="utf-8"))
        for relative, expected in art_manifest["files"].items():
            resource = (ROOT / relative).resolve().relative_to(ROOT / "src/main/resources").as_posix()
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
