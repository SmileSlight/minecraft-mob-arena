"""Pack Minecraft 1.21.11 item models and synchronize MobCore's built-in icon index."""
import argparse
import hashlib
import json
from pathlib import Path
import struct
from zipfile import ZipFile, ZipInfo, ZIP_STORED

from skill_hud import make_hud
from combat_hud_art import add_combat_hud
from progression_art import add_progression_art
from skill_presentation import add_skill_assets
from cast_model_art import add_cast_models
from outfit_art import add_outfits
from hero_roster_art import add_roster_gui
from weapon_art import add_weapons

ROOT = Path(__file__).resolve().parents[1]
CORE = ROOT / "mob-core/src/main/resources"
SOURCE = ROOT / "skill-pack"
TARGET = ROOT / "target/MobArena-SkillIcons-1.21.11.zip"
MINECRAFT = "1.21.11"
RESOURCE_FORMAT = (75, 0)
CLIENT_SHA1 = "ba2df812c2d12e0219c489c4cd9a5e1f0760f5bd"
ASSET_INDEX_SHA1S = {
    "c2f7123ffb5aabbe7bc878c19e5ea13419374783",
    "68e5c7db2acb8fc85d17a95db8ec6a6faf55e5fc",
}
NAMESPACE = "assets/mobarena"
TEXTURE_PATH = "textures/item/skill"


def json_bytes(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def validate_metadata(raw):
    pack = json.loads(raw).get("pack", {})
    if (pack.get("min_format") not in (75, [75, 0])
            or pack.get("max_format") not in (75, [75, 0])
            or "pack_format" in pack or "supported_formats" in pack):
        raise ValueError("Minecraft 1.21.11 resource packs require min_format/max_format 75")


def validate_assets(entries, client_jar=None, asset_index=None):
    """Check generated references; optional official inputs also check native resources."""
    native = set()
    if asset_index is not None and client_jar is None:
        raise ValueError("--asset-index requires --client-jar")
    if client_jar is not None:
        binary = Path(client_jar).read_bytes()
        if hashlib.sha1(binary).hexdigest() != CLIENT_SHA1:
            raise ValueError("Expected the official unmodified Minecraft Java 1.21.11 client JAR")
        with ZipFile(client_jar) as client:
            version = json.loads(client.read("version.json"))
            if (version.get("id") != MINECRAFT or version.get("protocol_version") != 774
                    or version.get("java_version") != 21 or version.get("pack_version") != {
                        "resource_major": 75, "resource_minor": 0, "data_major": 94, "data_minor": 1}):
                raise ValueError("Official client version metadata does not match the pinned pack target")
            native.update(client.namelist())
    if asset_index is not None:
        raw = Path(asset_index).read_bytes()
        if hashlib.sha1(raw).hexdigest() not in ASSET_INDEX_SHA1S:
            raise ValueError("Expected the official Minecraft 1.21.11 asset index 29")
        native.update("assets/" + key for key in json.loads(raw)["objects"])
    referenced, external = set(), set()
    atlas_path = "assets/minecraft/atlases/items.json"
    aliases = {entry["sprite"]: entry["resource"] for entry in json.loads(entries[atlas_path])["sources"]}

    def reference(identifier, folder, suffix, source):
        if identifier.startswith("#"):
            return
        if folder == "textures" and suffix == ".png":
            identifier = aliases.get(identifier, identifier)
        namespace, path = identifier.split(":", 1) if ":" in identifier else ("minecraft", identifier)
        if folder == "models" and namespace == "minecraft" and path in ("builtin/generated", "builtin/entity"):
            return
        name = "/".join(filter(None, ("assets", namespace, folder, path + suffix)))
        referenced.add(name)
        if name in entries:
            return
        if namespace == "minecraft":
            external.add(name)
            if client_jar is None or name in native:
                return
            if "/font/" in name and asset_index is None:
                raise ValueError(f"{source}: {identifier} is an external vanilla font; also pass --asset-index")
        raise ValueError(f"{source}: missing resource reference {name}")

    def walk(value, source):
        if isinstance(value, list):
            for child in value:
                walk(child, source)
        elif isinstance(value, dict):
            for key, child in value.items():
                if key in ("parent", "base", "model") and isinstance(child, str):
                    reference(child, "models", ".json", source)
                elif key == "textures" and isinstance(child, dict):
                    for texture in child.values():
                        if isinstance(texture, str):
                            if source.startswith("assets/mobarena/models/item/") and texture.startswith("minecraft:block/"):
                                raise ValueError(f"{source}: import {texture} into the item atlas under a separate sprite ID")
                            reference(texture, "textures", ".png", source)
                elif key == "file" and value.get("type") == "bitmap":
                    if value["ascent"] > value.get("height", 8):
                        raise ValueError(f"{source}: bitmap ascent exceeds glyph height: {child}")
                    reference(child, "textures", "", source)
                elif key == "hex_file" and value.get("type") == "unihex":
                    reference(child, "", "", source)
                elif key == "id" and value.get("type") == "reference":
                    reference(child, "font", ".json", source)
                walk(child, source)

    for name, raw in entries.items():
        if name.endswith(".json") and any(part in name for part in ("/items/", "/models/", "/font/")):
            walk(json.loads(raw), name)
        if client_jar is not None and name.startswith("assets/minecraft/") and name not in native:
            raise ValueError(f"Override no longer exists in Minecraft 1.21.11: {name}")
    if any("/shaders/" in name for name in entries):
        raise ValueError("The vanilla HUD pipeline is preserved; shader overrides require a separate audited migration")
    return {"references": len(referenced), "native_references": len(external),
            "native_verified": client_jar is not None}


def sources():
    roster = json.loads((CORE / "professions.json").read_text(encoding="utf-8"))["professions"]
    keys = sorted(f"{hero}/{skill}" for hero, kit in roster.items() for skill in kit["skills"])
    directory = SOURCE / NAMESPACE / TEXTURE_PATH
    actual = {file.relative_to(directory).with_suffix("").as_posix() for file in directory.rglob("*.png")}
    if set(keys) != actual:
        raise ValueError(f"Texture/catalog mismatch: missing {set(keys)-actual}, extra {actual-set(keys)}")

    entries = {"pack.mcmeta": (SOURCE / "pack.mcmeta").read_bytes()}
    validate_metadata(entries["pack.mcmeta"])
    add_combat_hud(entries, json_bytes)
    add_progression_art(entries, json_bytes)
    ranked = make_hud(entries, json_bytes)
    for key in keys:
        image = (directory / f"{key}.png").read_bytes()
        if image[:8] != b"\x89PNG\r\n\x1a\n" or struct.unpack(">II", image[16:24]) != (32, 32):
            raise ValueError(f"{key}: expected 32x32 PNG")
        reference = f"mobarena:item/skill/{key}"
        entries[f"{NAMESPACE}/{TEXTURE_PATH}/{key}.png"] = image
        entries[f"{NAMESPACE}/items/skill/{key}.json"] = json_bytes({"model": ranked("skill/" + key, reference)})
    # The first seven professions predate the configurable weapon field.
    defaults = {"bow", "rotten_flesh", "gunpowder", "dragon_breath", "wither_skeleton_skull",
                "prismarine_shard", "echo_shard", "iron_sword"}
    weapons = sorted(defaults | {kit["weapon"]["model"] for kit in roster.values() if "weapon" in kit})
    add_skill_assets(entries, json_bytes, weapons, roster)
    add_cast_models(entries, json_bytes, CORE, roster)
    add_outfits(entries, json_bytes, roster)
    add_roster_gui(entries, json_bytes, roster)
    weapons = sorted(set(weapons) | add_weapons(entries, json_bytes, CORE, roster))
    entries["pack.png"] = entries[f"{NAMESPACE}/{TEXTURE_PATH}/wither/storm.png"]
    validate_assets(entries)
    return keys, weapons, entries


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Validate sources in memory without writing packs or indexes")
    parser.add_argument("--client-jar", type=Path, help="Also verify native references against the official 1.21.11 client")
    parser.add_argument("--asset-index", type=Path, help="Official 1.21.11 asset index 29, including externally downloaded fonts")
    args = parser.parse_args()
    keys, weapons, entries = sources()
    summary = validate_assets(entries, args.client_jar, args.asset_index)
    if args.check:
        print(f"{len(keys)} skills, {len(entries)} resource entries; Minecraft {MINECRAFT} format 75.0 validated (no files written)")
        print(json.dumps(summary, sort_keys=True))
        return
    TARGET.parent.mkdir(exist_ok=True)
    staging = TARGET.with_suffix(".tmp")
    try:
        with ZipFile(staging, "w") as pack:
            for name, content in sorted(entries.items()):
                # Fixed metadata and stored entries keep server.properties SHA-1 reproducible.
                member = ZipInfo(name)
                member.create_system = 3
                member.external_attr = 0o100644 << 16
                pack.writestr(member, content, compress_type=ZIP_STORED)
        staging.replace(TARGET)
    finally:
        staging.unlink(missing_ok=True)
    for name, values in (("skill-icons.txt", keys), ("hand-weapons.txt", weapons)):
        index = CORE / name
        content = ("\n".join(values) + "\n").encode("utf-8")
        if not index.exists() or index.read_bytes() != content:
            index.write_bytes(content)
    print(f"{len(keys)} skills, {TARGET.name}")
    print("resource-pack-sha1=" + hashlib.sha1(TARGET.read_bytes()).hexdigest())


if __name__ == "__main__":
    main()
