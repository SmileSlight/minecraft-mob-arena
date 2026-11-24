"""Build the vanilla 1.21.4 gameplay pack and per-entry MobCore registries."""
import hashlib
import json
import re
import tempfile
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_STORED
from object_status_rules import impact_rules

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "datapack"
ROSTER = ROOT / "mob-core/src/main/resources/professions.json"
OUTPUT = ROOT / "target/MobArena-Gameplay-1.21.4.zip"


def sources():
    entries = {}
    for path in sorted(SOURCE.rglob("*")):
        if not path.is_file() or path.name.startswith("."):
            continue
        name = path.relative_to(SOURCE).as_posix()
        data = path.read_bytes()
        if name != "pack.mcmeta":
            if not re.fullmatch(r"data/[a-z0-9_.-]+/[a-z0-9_./-]+", name):
                raise ValueError(f"Invalid data pack path: {name}")
            if path.suffix == ".mcfunction":
                if name.split("/")[2] != "function":
                    raise ValueError(f"Expected singular function directory: {name}")
            elif path.suffix == ".json":
                json.loads(data)
            else:
                raise ValueError(f"Unexpected pack resource: {name}")
        entries[name] = data
    if json.loads(entries["pack.mcmeta"])["pack"]["pack_format"] != 61:
        raise ValueError("Minecraft 1.21.4 requires data pack format 61")
    roster = json.loads(ROSTER.read_bytes())
    impact_rules(ROOT, roster["buffs"])
    for group in ("professions", "buffs", "visuals", "models"):
        for key, definition in roster[group].items():
            if not re.fullmatch(r"[a-z0-9][a-z0-9_-]{0,47}", key):
                raise ValueError(f"Invalid {group} identifier: {key}")
            name = f"data/mobarena/mobarena/{group}/{key}.json"
            if name in entries:
                raise ValueError(f"Registry entry also exists in hand-written source: {name}")
            entries[name] = (json.dumps(definition, ensure_ascii=False, indent=2) + "\n").encode()
    return entries


def main():
    entries = sources()
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=OUTPUT.parent, suffix=".zip", delete=False) as staging:
        temp_path = Path(staging.name)
    try:
        with ZipFile(temp_path, "w") as archive:
            for name, data in sorted(entries.items()):
                entry = ZipInfo(name)
                entry.create_system = 3
                entry.external_attr = 0o100644 << 16
                archive.writestr(entry, data, compress_type=ZIP_STORED)
        temp_path.replace(OUTPUT)
    finally:
        temp_path.unlink(missing_ok=True)
    count = sum(name.endswith(".mcfunction") for name in entries)
    print(f"{OUTPUT.name}: {count} functions, sha256={hashlib.sha256(OUTPUT.read_bytes()).hexdigest()}")


if __name__ == "__main__":
    main()
