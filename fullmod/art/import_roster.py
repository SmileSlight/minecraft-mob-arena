"""Import the released 1.21.11 artwork without rebuilding or changing the editor."""
import hashlib
import json
from pathlib import Path
import sys
import argparse
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[2]
DEST = ROOT / "fullmod/src/main/resources"
ARCHIVE = ROOT / "playtest/bundle-paper-1.21.11/MobArena-SkillIcons-1.21.11.zip"
sys.path.insert(0, str(ROOT / "tools"))
from cast_motifs import DEFAULT_BINDINGS
from skill_hud import canvas, png


def write(path, value):
    target = DEST / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes((json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n").encode("utf-8"))


def item(model):
    return {"hand_animation_on_swap": False, "model": {"type": "minecraft:model", "model": model}}


def kit_skills(definition):
    by_slot = {int(skill.get("slot", 0)): key for key, skill in definition["skills"].items()
               if skill.get("trigger") != "variant"}
    return {label: by_slot[slot] for slot, label in enumerate(("passive", "q", "w", "e", "r"))}


def kit_skill_item(hero, skill):
    choice = {"type": "minecraft:select", "property": "minecraft:display_context", "cases": [
        {"when": ["firstperson_lefthand", "firstperson_righthand", "thirdperson_lefthand", "thirdperson_righthand"],
         "model": item(f"mobarena:item/weapon/{hero}/idle")["model"]}],
        "fallback": item(f"mobarena:item/skill/{hero}/{skill}")["model"]}
    return {"hand_animation_on_swap": False, "model": choice}


def status_icon_art(status_id, definition):
    rgb = bytes.fromhex(definition.get("color", "#D8C080").lstrip("#"))
    mechanic = definition.get("mechanic", definition.get("kind", "buff"))
    patterns = {
        "chain": ("01100110", "10011001", "10011001", "01100110", "01100110", "10011001", "10011001", "01100110"),
        "control": ("10000001", "01000010", "00100100", "00011000", "00011000", "00100100", "01000010", "10000001"),
        "dot": ("00011000", "00111100", "00111100", "01111110", "01111110", "11111111", "11111111", "01111110"),
        "mark": ("01011010", "01011010", "01011010", "01011010", "01011010", "01011010", "00011000", "00011000"),
        "rift": ("00000110", "00001100", "10011000", "00111101", "00001100", "00011000", "00110001", "01100000"),
        "shield": ("11111111", "10000001", "10111101", "10111101", "10111101", "01011010", "00100100", "00011000"),
        "up": ("00011000", "00111100", "01111110", "11111111", "00011000", "00011000", "00011000", "00011000"),
        "down": ("00011000", "00011000", "00011000", "00011000", "11111111", "01111110", "00111100", "00011000"),
    }
    if status_id == "enderman_offended_060":
        motif = "rift"
    elif mechanic in ("root", "grounded", "grab", "tether"):
        motif = "chain"
    elif mechanic in ("silence", "sleep", "stun", "suppression", "fear", "charm"):
        motif = "control"
    elif mechanic in ("poison", "wither", "ignite", "dot") or any(token in status_id for token in ("poison", "wither", "ignite")):
        motif = "dot"
    elif mechanic == "mark" or "notch" in status_id or "echo" in status_id:
        motif = "mark"
    elif mechanic == "shield" or "guard" in status_id or "carapace" in status_id:
        motif = "shield"
    else:
        motif = "down" if definition.get("kind") == "debuff" else "up"
    rows = [bytearray((16, 24, 28, 255) * 16) for _ in range(16)]
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                rows[y][x*4:x*4+4] = bytes(v // 2 for v in rgb) + bytes([255])
    for y, bits in enumerate(patterns[motif]):
        for x, cell in enumerate(bits):
            if cell == "1":
                rows[y+4][(x+4)*4:(x+5)*4] = bytes(min(255, v+35) for v in rgb) + bytes([255])
    target = DEST / f"assets/mobarena/textures/item/status_icon/{status_id}.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(png(rows))
    write(f"assets/mobarena/models/item/status_icon/{status_id}.json", {
        "parent": "minecraft:item/generated", "textures": {"layer0": f"mobarena:item/status_icon/{status_id}"}})
    write(f"assets/mobarena/items/status_icon/{status_id}.json", item(f"mobarena:item/status_icon/{status_id}"))


def status_art(status_id, definition):
    color = definition.get("color", "#D8C080").lstrip("#")
    rgb = bytes.fromhex(color)
    rows = canvas()
    for y in range(32):
        for x in range(32):
            shift = 12 if (x + y) % 5 == 0 else -8 if (x * 3 + y) % 7 == 0 else 0
            rows[y][x * 4:x * 4 + 4] = bytes(max(0, min(255, v + shift)) for v in rgb) + bytes([255])
    texture = DEST / f"assets/mobarena/textures/item/statusfx/{status_id}.png"
    texture.parent.mkdir(parents=True, exist_ok=True)
    texture.write_bytes(png(rows))
    pieces = []

    def box(x, y, z, w, h, d, angle=0):
        part = {"from": [x-w/2, y-h/2, z-d/2], "to": [x+w/2, y+h/2, z+d/2], "shade": False,
                "faces": {face: {"texture": "#ink"} for face in ("up", "down", "east", "west", "north", "south")}}
        if angle:
            part["rotation"] = {"origin": [x, y, z], "axis": "z", "angle": angle}
        pieces.append(part)

    mechanic = definition.get("mechanic", definition.get("kind", "buff"))
    if status_id == "enderman_offended_060":
        box(9.4, 11.2, 8, 1.9, 7, 1, -22.5)
        box(7.5, 8.4, 8, 3.8, 1.7, 1)
        box(6.5, 5.3, 8, 1.7, 6.8, 1, -22.5)
        box(3.1, 8.6, 8.3, 1.25, 2.7, .8, -22.5)
        box(12.9, 6.6, 8.3, 1.1, 2.25, .8, -22.5)
    elif mechanic in ("root", "grounded", "grab", "tether") or status_id == "root":
        for x in (2, 14):
            box(x, 4, 8, 1, 7, 1)
            box(8, .8, x, 12, 1, 1)
    elif mechanic in ("silence", "sleep", "stun", "suppression", "fear", "charm"):
        box(8, 20, 8, 10, 1, 1)
        box(8, 20, 8, 1, 10, 1)
        for x in (4, 12):
            box(x, 20, 8, 1.2, 5, 1.2)
    elif mechanic in ("poison", "wither", "ignite", "dot") or any(token in status_id for token in ("poison", "wither", "ignite")):
        for i, x in enumerate((3, 8, 13)):
            box(x, 8+i*2, 8, 2, 5, 2)
            box(x, 11+i*2, 8, 3, 1, 3)
    elif mechanic == "mark" or "notch" in status_id or "echo" in status_id:
        for x in (3, 8, 13):
            box(x, 8, 8, 1.3, 6, 1.3)
            box(x, 11.8, 8, .7, 2, .7)
    elif mechanic == "shield" or "guard" in status_id or "carapace" in status_id:
        for x in (2, 8, 14):
            box(x, 8, 8, 4, 8, .8)
            box(x, 13, 8, 5, 1, 1)
    else:
        for x, z in ((3, 3), (13, 3), (13, 13), (3, 13)):
            box(x, 8, z, 2, 3, 2)
            box(x, 10, z, 3, .7, 3)
        box(8, 8, 3, 8, .7, .7)
        box(8, 8, 13, 8, .7, .7)
    write(f"assets/mobarena/models/item/statusfx/{status_id}.json",
          {"textures": {"ink": f"mobarena:item/statusfx/{status_id}", "particle": "#ink"}, "elements": pieces})
    write(f"assets/mobarena/items/fx/status/{status_id}.json", item(f"mobarena:item/statusfx/{status_id}"))


def main():
    roster = json.loads((ROOT / "mob-core/src/main/resources/professions.json").read_text(encoding="utf-8"))
    imported = 0
    with ZipFile(ARCHIVE) as release:
        for name in release.namelist():
            if not name.startswith("assets/mobarena/") or name.endswith("/"):
                continue
            accepted = name.startswith("assets/mobarena/models/item/") or name.startswith("assets/mobarena/textures/item/")
            accepted |= name.startswith("assets/mobarena/textures/gui/roster/")
            accepted |= name.startswith("assets/mobarena/items/basic_projectile/")
            accepted |= name.startswith("assets/mobarena/items/outfit/")
            if not accepted:
                continue
            target = DEST / name
            # 0.2.0 has hand-authored nocking, recoil and costume assets. They remain authoritative.
            if target.exists():
                continue
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(release.read(name))
            imported += 1
        existing = json.loads((DEST / "assets/minecraft/atlases/items.json").read_text())
        released = json.loads(release.read("assets/minecraft/atlases/items.json"))
        sources = {source["sprite"]: source for source in released["sources"]}
        sources.update({source["sprite"]: source for source in existing["sources"]})
        write("assets/minecraft/atlases/items.json", {"sources": list(sources.values())})
        for hero, definition in roster["professions"].items():
            portrait = json.loads(release.read(f"assets/mobarena/items/roster/portrait/{hero}.json"))
            portrait["hand_animation_on_swap"] = False
            write(f"assets/mobarena/items/portrait/{hero}.json", portrait)
            idle = f"mobarena:item/weapon/{hero}/idle"
            write(f"assets/mobarena/items/kit/{hero}/basic.json", item(idle))
            for frame in ["idle", "charged"] + [f"{prefix}attack_{i}" for prefix in ("", "charged_") for i in range(6)]:
                write(f"assets/mobarena/items/weapon/{hero}/{frame}.json", item(f"mobarena:item/weapon/{hero}/{frame}"))
            for skill_id in definition["skills"]:
                flat = DEST / f"assets/mobarena/models/item/skill/{hero}/{skill_id}.json"
                if not flat.exists():
                    write(f"assets/mobarena/models/item/skill/{hero}/{skill_id}.json", {
                        "parent": "minecraft:item/generated", "textures": {"layer0": f"mobarena:item/skill/{hero}/{skill_id}"}})
                write(f"assets/mobarena/items/skill_icon/{hero}/{skill_id}.json", item(f"mobarena:item/skill/{hero}/{skill_id}"))
            for label, skill_id in kit_skills(definition).items():
                write(f"assets/mobarena/items/kit/{hero}/{label}.json", kit_skill_item(hero, skill_id))
            for skill_id, motif in DEFAULT_BINDINGS.get(hero, {}).items():
                write(f"assets/mobarena/items/fx/cast/{hero}/{skill_id}.json", item(f"mobarena:item/cast/{hero}/{motif}"))
        for name, model in {"tear": "ghast/fireball", "feint": "ghast/fireball", "salvo": "ghast/fireball",
                            "bank": "slime/glob", "blob": "slime/pickup", "hop_blob": "slime/pickup",
                            "pad": "slime/springpad"}.items():
            write(f"assets/mobarena/items/fx/object/{name}.json", item(f"mobarena:item/cast/{model}"))
    profiles = json.loads((ROOT / "art/weapon-animation-profiles.json").read_text(encoding="utf-8"))["profiles"]
    cast_models = json.loads((ROOT / "mob-core/src/main/resources/cast-models.json").read_text(encoding="utf-8"))
    cast_profiles = {motif: profile for hero in cast_models.values() for motif, profile in hero["profiles"].items()}
    status_dir = DEST / "data/mobarena/mobarena/statuses"
    for status_id in roster["buffs"]:
        definition = json.loads((status_dir / (status_id + ".json")).read_text(encoding="utf-8"))
        status_art(status_id, definition)
        status_icon_art(status_id, definition)
    write("assets/mobarena/arena_art.json", {"version": 1, "archiveSha256": hashlib.sha256(ARCHIVE.read_bytes()).hexdigest(),
                                           "castBindings": DEFAULT_BINDINGS, "castProfiles": cast_profiles, "weapons": profiles,
                                           "statusIds": list(roster["buffs"]),
                                           "skillSlots": {hero: kit_skills(definition)
                                               for hero,definition in roster["professions"].items()}})
    print(f"Imported {imported} artwork files; {len(roster['professions'])} hero kits; "
          f"{sum(len(hero['skills']) for hero in roster['professions'].values())} skill icons.")


def check():
    atlas = json.loads((DEST / "assets/minecraft/atlases/items.json").read_text())
    sprites = {source.get("sprite", source.get("resource")) for source in atlas["sources"]}
    errors = []
    models = list((DEST / "assets/mobarena/models").rglob("*.json"))
    selectors = list((DEST / "assets/mobarena/items").rglob("*.json"))
    roster = json.loads((ROOT / "mob-core/src/main/resources/professions.json").read_text(encoding="utf-8"))

    def selector(reference, expected=None):
        target = DEST / f"assets/mobarena/items/{reference}.json"
        if not target.is_file():
            errors.append(f"Roster bindings: missing item selector {reference}")
        elif expected is not None and json.loads(target.read_text(encoding="utf-8")) != expected:
            errors.append(f"Roster bindings: incorrect item selector {reference}")

    for hero, definition in roster["professions"].items():
        selector(f"portrait/{hero}")
        selector(f"kit/{hero}/basic")
        for label, skill in kit_skills(definition).items():
            selector(f"kit/{hero}/{label}", kit_skill_item(hero, skill))
        for frame in ["idle", "charged"] + [f"{prefix}attack_{i}" for prefix in ("", "charged_") for i in range(6)]:
            selector(f"weapon/{hero}/{frame}")
        for part in ("body", "left", "right"):
            selector(f"outfit/{hero}/{part}")
        if definition.get("weapon", {}).get("mode") == "ranged":
            for variant in ("normal", "charged"):
                selector(f"basic_projectile/{hero}/{variant}")
        for skill in definition["skills"]:
            reference = f"mobarena:item/skill/{hero}/{skill}"
            selector(f"skill_icon/{hero}/{skill}", item(reference))
            flat = DEST / f"assets/mobarena/models/item/skill/{hero}/{skill}.json"
            if flat.is_file():
                flat_model = json.loads(flat.read_text(encoding="utf-8"))
                if flat_model != {"parent": "minecraft:item/generated", "textures": {"layer0": reference}}:
                    errors.append(f"Roster bindings: incorrect 2D model for {hero}/{skill}")
    for status in roster["buffs"]:
        selector(f"fx/status/{status}")
        selector(f"status_icon/{status}")
    for hero, bindings in DEFAULT_BINDINGS.items():
        for skill in bindings:
            selector(f"fx/cast/{hero}/{skill}")
    for source in atlas["sources"]:
        resource = source.get("resource", "")
        if resource.startswith("mobarena:") and not (DEST / ("assets/mobarena/textures/" + resource.split(":",1)[1] + ".png")).is_file():
            errors.append(f"Item atlas: missing source texture {resource}")

    def model(reference, source):
        if reference.startswith("mobarena:"):
            target = DEST / ("assets/mobarena/models/" + reference.split(":", 1)[1] + ".json")
            if not target.is_file():
                errors.append(f"{source}: missing model {reference}")

    def walk(value, source):
        if isinstance(value, dict):
            for key, entry in value.items():
                if key == "model" and isinstance(entry, str):
                    model(entry, source)
                else:
                    walk(entry, source)
        elif isinstance(value, list):
            for item in value:
                walk(item, source)

    for path in models + selectors:
        value = json.loads(path.read_text(encoding="utf-8"))
        walk(value, str(path.relative_to(DEST)))
        if "parent" in value:
            model(value["parent"], str(path.relative_to(DEST)))
        for reference in value.get("textures", {}).values():
            if reference.startswith("mobarena:") and reference not in sprites:
                target = DEST / ("assets/mobarena/textures/" + reference.split(":", 1)[1] + ".png")
                if not target.is_file():
                    errors.append(f"{path.relative_to(DEST)}: missing texture {reference}")
    if errors:
        raise SystemExit("\n".join(errors))
    print(f"Checked {len(models)} models and {len(selectors)} item selectors; local references complete.")
    print(f"Roster artwork coverage: {len(roster['professions'])} heroes, "
          f"{sum(len(hero['skills']) for hero in roster['professions'].values())} skill icons, {len(roster['buffs'])} status symbols/icons.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Read-only local resource reference verification")
    options = parser.parse_args()
    check() if options.check else main()
