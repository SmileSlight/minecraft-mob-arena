"""Pack Minecraft 1.21.4 item models and synchronize MobCore's built-in icon index."""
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
TARGET = ROOT / "target/MobArena-SkillIcons-1.21.4.zip"
NAMESPACE = "assets/mobarena"
TEXTURE_PATH = "textures/item/skill"


def json_bytes(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def sources():
    roster = json.loads((CORE / "professions.json").read_text(encoding="utf-8"))["professions"]
    keys = sorted(f"{hero}/{skill}" for hero, kit in roster.items() for skill in kit["skills"])
    directory = SOURCE / NAMESPACE / TEXTURE_PATH
    actual = {file.relative_to(directory).with_suffix("").as_posix() for file in directory.rglob("*.png")}
    if set(keys) != actual:
        raise ValueError(f"Texture/catalog mismatch: missing {set(keys)-actual}, extra {actual-set(keys)}")

    entries = {"pack.mcmeta": (SOURCE / "pack.mcmeta").read_bytes()}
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
    return keys, weapons, entries


def main():
    keys, weapons, entries = sources()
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
