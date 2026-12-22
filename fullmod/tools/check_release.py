"""Validate the Fabric JAR and its launcher bundle without starting Minecraft."""
import argparse
import gzip
import json
from pathlib import Path
import re
from zipfile import BadZipFile, ZipFile


ROOT = Path(__file__).resolve().parents[1]
DATA = "data/mobarena/mobarena"
ASSETS = "assets/mobarena"
STAGES = {"windup", "warning", "cast", "projectile", "field", "impact"}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def entries(archive):
    files = [entry.filename for entry in archive.infolist() if not entry.is_dir()]
    require(len(files) == len(set(files)), f"Duplicate entries in {archive.filename}")
    return set(files)


def check_sources(archive, names, version):
    build = (ROOT / "build.gradle").read_text(encoding="utf-8")
    configured = re.search(r"""(?m)^version\s*=\s*['"]([^'"]+)['"]""", build)
    require(configured and configured[1] == version, f"JAR version {version} differs from build.gradle")
    checked = 0
    for root in (ROOT / "src/main/resources", ROOT / "src/client/resources"):
        for path in root.rglob("*"):
            if not path.is_file():
                continue
            relative = path.relative_to(root).as_posix()
            expected = path.read_bytes()
            if relative == "fabric.mod.json":
                expected = expected.replace(b"${modVersion}", version.encode("ascii"))
            require(relative in names and archive.read(relative) == expected,
                    f"Stale or missing resource: {relative}")
            checked += 1
    return checked


def check_classes(archive, names, metadata):
    classes = {name for name in names if name.endswith(".class")}
    for name in classes:
        header = archive.read(name)[:8]
        require(header[:4] == b"\xca\xfe\xba\xbe" and int.from_bytes(header[6:8], "big") == 65,
                f"Expected Java 21 classfile: {name}")
    for side in ("main", "client"):
        require(metadata["entrypoints"].get(side), f"Missing {side} entrypoint")
        for entry in metadata["entrypoints"][side]:
            target = entry.replace(".", "/") + ".class"
            require(target in classes, f"Missing entrypoint: {target}")
    mixins = set()
    for config in metadata["mixins"]:
        path = config if isinstance(config, str) else config["config"]
        rule = json.loads(archive.read(path))
        prefix = rule["package"].replace(".", "/")
        for side in ("mixins", "client", "server"):
            for entry in rule.get(side, []):
                target = prefix + "/" + entry.replace(".", "/") + ".class"
                require(target in classes, f"Missing registered mixin: {target}")
                require(target not in mixins, f"Duplicate mixin: {target}")
                mixins.add(target)
    require(mixins, "No mixins registered")
    return len(classes), len(mixins)


def check_catalog(archive, names):
    catalog = json.loads(archive.read(f"{DATA}/catalog/default.json"))
    for key, folder in (("professions", "professions"), ("buffs", "statuses"),
                        ("models", "models"), ("visuals", "visuals")):
        prefix = f"{DATA}/{folder}/"
        records = catalog[key]
        files = {name for name in names if name.startswith(prefix) and name.endswith(".json")}
        require(files == {prefix + identifier + ".json" for identifier in records},
                f"Catalog ID set differs: {folder}")
        for identifier, record in records.items():
            path = f"{prefix}{identifier}.json"
            require(json.loads(archive.read(path)) == record, f"Catalog differs from {path}")
    scenes = json.loads(archive.read(f"{ASSETS}/native_skill_scenes.json"))
    heroes = catalog["professions"]
    require(heroes and heroes.keys() == scenes["skills"].keys(), "Hero and scene rosters differ")
    skills = 0
    for hero, definition in heroes.items():
        require(definition["id"] == hero, f"Unexpected hero ID: {hero}")
        effects = scenes["skills"][hero]
        require(effects.keys() == definition["skills"].keys(), f"Scene IDs differ: {hero}")
        slots = []
        for key, skill in definition["skills"].items():
            skills += 1
            effect = effects[key]
            active = skill.get("trigger") == "cast"
            if active or not effect.get("hidden"):
                require(effect["stages"].keys() == STAGES, f"Incomplete scene: {hero}/{key}")
            if active:
                slots.append(skill["slot"])
                icon = f"{ASSETS}/items/skill_icon/{hero}/{key}.json"
                require(icon in names, f"Missing skill icon: {icon}")
        require(sorted(slots) == [1, 2, 3, 4], f"Invalid active skill slots: {hero}")
    return len(heroes), skills, len(catalog["buffs"])


def check_action_profiles(archive, names):
    """Check that every active slot has a timed action in the packaged client."""
    catalog = json.loads(archive.read(f"{DATA}/catalog/default.json"))
    for status in catalog["buffs"]:
        require(f"{ASSETS}/textures/gui/sprites/status/{status}.png" in names,
                f"Missing status icon: {status}")
    count = 0
    for hero, definition in catalog["professions"].items():
        actions = json.loads(archive.read(f"{ASSETS}/action_profiles/{hero}.json"))
        require("attack" in actions or {"attack_1", "attack_2"} <= actions.keys(),
                f"Missing attack action: {hero}")
        for skill, row in definition["skills"].items():
            if row.get("trigger") == "cast":
                require(skill in actions, f"Missing active action: {hero}/{skill}")
        for key, action in actions.items():
            require(0 < action["contactMs"] <= action["logicFreeAtMs"] <= action["durationMs"],
                    f"Invalid timing: {hero}/{key}")
        count += len(actions)
    return count


def check_motion(archive, names):
    """Verify the packaged roster has a pose library and render geometry for each form."""
    catalog = json.loads(archive.read(f"{DATA}/catalog/default.json"))
    heroes = set(catalog["professions"])
    forms = heroes | {"ender_dragon_grounded"}
    for ext, expected in (("mtn", forms), ("geo", heroes - {"ender_dragon"})):
        files = {name for name in names if name.startswith(f"{ASSETS}/motion/") and name.endswith("." + ext)}
        require(files == {f"{ASSETS}/motion/{hero}.{ext}" for hero in expected},
                f"Roster and motion {ext} files differ")
    count = 0
    for hero in sorted(forms):
        raw = gzip.decompress(archive.read(f"{ASSETS}/motion/{hero}.mtn"))
        prefix = b"MTN1" + bytes([len(hero)]) + hero.encode("ascii")
        require(raw.startswith(prefix), f"Wrong motion library: {hero}")
        n = len(prefix)
        joints = int.from_bytes(raw[n:n+2], "big")
        clips = int.from_bytes(raw[n+2:n+4], "big")
        require(joints and clips, f"Empty motion library: {hero}")
        count += clips
        if hero in ("ender_dragon", "ender_dragon_grounded"):
            require(archive.getinfo(f"{ASSETS}/ender_dragon_shyvana.bin").file_size > 0, "Missing dragon mesh")
        else:
            geo = gzip.decompress(archive.read(f"{ASSETS}/motion/{hero}.geo"))
            require(geo.startswith(b"MOG1" + raw[n:n+2]), f"Motion geometry and joints differ: {hero}")
    return len(forms), count


def check_maps(archive):
    paths = ["MAP-CREDITS.txt", "data/mobarena/maps/rift_v6.vox.gz"]
    for key in ("rift", "abyss"):
        paths.extend([f"data/mobarena/maps/{key}.blocks.gz", f"data/mobarena/maps/{key}.vox.gz",
                      f"{ASSETS}/textures/gui/maps/{key}.png"])
    for path in paths:
        require(archive.getinfo(path).file_size > 0, f"Empty map resource: {path}")


def audit(jar, pack, *, check_workspace=True):
    with ZipFile(jar) as archive:
        names = entries(archive)
        metadata = json.loads(archive.read("fabric.mod.json"))
        version = metadata["version"]
        require(metadata["id"] == "mobarena" and jar.name == f"mobarena-{version}.jar",
                "Expected the versioned release JAR")
        resources = check_sources(archive, names, version) if check_workspace else None
        classes, mixins = check_classes(archive, names, metadata)
        heroes, skills, statuses = check_catalog(archive, names)
        actions = check_action_profiles(archive, names)
        forms, clips = check_motion(archive, names)
        check_maps(archive)
    with ZipFile(pack) as bundle:
        files = entries(bundle)
        index = json.loads(bundle.read("modrinth.index.json"))
        require(index["game"] == "minecraft" and index["versionId"] == version,
                "Launcher target or version differs from the JAR")
        for key, expected in (("minecraft", metadata["depends"]["minecraft"]),
                              ("fabric-loader", metadata["depends"]["fabricloader"].removeprefix(">="))):
            require(index["dependencies"][key] == expected, f"Launcher dependency differs: {key}")
        require(any(item["path"].startswith("mods/fabric-api-") for item in index["files"]),
                "Launcher bundle lacks Fabric API")
        embedded = "overrides/mods/" + jar.name
        require({path for path in files if path.startswith("overrides/mods/mobarena-")} == {embedded},
                "Expected one matching MobArena mod in the launcher bundle")
        require(bundle.read(embedded) == jar.read_bytes(), "Launcher bundle contains a different JAR")
    return {
        "version": version, "minecraft": metadata["depends"]["minecraft"],
        "jar": jar.name, "mrpack": pack.name, "embedded_jar_identical": True,
        "motion_forms": forms, "motion_clips": clips,
        "heroes": heroes, "skill_records": skills, "action_profiles": actions, "statuses": statuses, "maps": ["rift", "abyss"],
        "source_resources_verified": resources, "java_classes_verified": classes,
        "registered_mixins_present": mixins, "runtime_validation": "not_performed",
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path, nargs="?")
    parser.add_argument("mrpack", type=Path, nargs="?")
    parser.add_argument("--artifacts-only", action="store_true",
                        help="Skip comparisons with the working tree when inspecting an older release")
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()
    if args.jar is None and args.mrpack is None:
        jars = list((ROOT / "dist").glob("mobarena-*.jar"))
        packs = list((ROOT / "dist").glob("MobArena-Fabric-*.mrpack"))
        if len(jars) != 1 or len(packs) != 1:
            parser.error("Provide JAR and MRPACK paths or keep exactly one release pair in fullmod/dist")
        args.jar, args.mrpack = jars[0], packs[0]
    elif args.mrpack is None:
        parser.error("Provide both the JAR and MRPACK paths")
    try:
        result = audit(args.jar, args.mrpack, check_workspace=not args.artifacts_only)
    except (OSError, BadZipFile, KeyError, ValueError) as error:
        parser.error(str(error))
    text = json.dumps(result, indent=2, ensure_ascii=False) + "\n"
    if args.report:
        if args.report.resolve() in (args.jar.resolve(), args.mrpack.resolve()):
            parser.error("Choose a separate report file")
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(text, encoding="utf-8")
    print(text, end="")


if __name__ == "__main__":
    main()
