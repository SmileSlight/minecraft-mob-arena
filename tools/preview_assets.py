"""Export the same item meshes and pixels used by the game into the offline editor."""
import argparse
import base64
import hashlib
import io
import json
from pathlib import Path
import re
import struct
import xml.etree.ElementTree as ET
from zipfile import ZIP_STORED, ZipFile, ZipInfo

import build_skill_pack
from weapon_art import FALLBACKS, PHASES
from object_status_rules import impact_rules


ROOT = Path(__file__).resolve().parents[1]
CORE = ROOT / "mob-core/src/main/resources"
VANILLA = ROOT / "art/preview-vanilla-1.21.4.json"
WEAPON_ANIMATIONS = ROOT / "art/weapon-animation-profiles.json"
CLIENT_SHA1 = "a7e5a6024bfd3cd614625aa05629adf760020304"
WING_MOTION = {"bee", "phantom", "ender_dragon", "guardian", "elder_guardian", "spider",
               "cave_spider", "silverfish", "magma_cube", "slime", "wither", "blaze"}
TERRAIN = ("prismarine", "dark_prismarine", "obsidian", "packed_ice")
GROUPS = ("outfit", "weapon", "basic_projectile", "cast", "status", "aim")


def resource(value):
    return value if ":" in value else "minecraft:" + value


def asset_path(key, kind, suffix):
    namespace, path = resource(key).split(":", 1)
    return f"assets/{namespace}/{kind}/{path}{suffix}"


def normalize_model(model):
    out = dict(model)
    if "parent" in out:
        out["parent"] = resource(out["parent"])
    out["textures"] = {key: value if value.startswith("#") else resource(value)
                       for key, value in out.get("textures", {}).items()}
    return out


def texture_meta(image, animation=None):
    if image[:8] != b"\x89PNG\r\n\x1a\n" or image[12:16] != b"IHDR":
        raise ValueError("Preview texture is not a PNG")
    width, height = struct.unpack_from(">II", image, 16)
    if not width or not height:
        raise ValueError("Preview texture has no pixels")
    info = {"width": width, "height": height, "frames": 1}
    if animation is not None:
        info["animation"] = animation
        fw = animation.get("width", width)
        fh = animation.get("height", fw)
        if fw <= 0 or fh <= 0 or width % fw or height % fh:
            raise ValueError("Animated preview texture has invalid frame dimensions")
        info.update(frameWidth=fw, frameHeight=fh, frames=width // fw * (height // fh))
    return info


def texture_value(image):
    return "data:image/png;base64," + base64.b64encode(image).decode("ascii")


def pack_hashes(entries):
    output = io.BytesIO()
    with ZipFile(output, "w") as archive:
        for path, content in sorted(entries.items()):
            member = ZipInfo(path)
            member.create_system = 3
            member.external_attr = 0o100644 << 16
            archive.writestr(member, content, compress_type=ZIP_STORED)
    binary = output.getvalue()
    return {"resourcePackSha1": hashlib.sha1(binary).hexdigest(),
            "resourcePackSha256": hashlib.sha256(binary).hexdigest()}


def catalog():
    return json.loads((CORE / "professions.json").read_text(encoding="utf-8"))


def block_names(data):
    names = {"minecraft:" + name for name in (*TERRAIN, "stone")}
    for model in data.get("models", {}).values():
        for part in model.get("parts", {}).values():
            names.update(resource(voxel["block"]) for voxel in part.get("voxels", []) if voxel.get("block"))
    return sorted(names)


def particle_names(data):
    found = {"DUST", "DUST_COLOR_TRANSITION"}

    def visit(value):
        if isinstance(value, dict):
            for key, child in value.items():
                if key == "particle" and isinstance(child, str) and child:
                    found.add(child.split(":")[-1].upper())
                visit(child)
        elif isinstance(value, list):
            for child in value:
                visit(child)

    visit(data)
    # Public native effects and data-pack-created objects also participate in skill previews.
    for path in (CORE.parent / "java/dev/mobarena/core").glob("*.java"):
        found.update(re.findall(r"\bParticle\.([A-Z][A-Z_0-9]+)\b", path.read_text(encoding="utf-8")))
    for path in (ROOT / "datapack").rglob("*.mcfunction"):
        for key in re.findall(r"\bparticle\s+(?:minecraft:)?([a-z_0-9]+)", path.read_text(encoding="utf-8")):
            found.add(key.upper())
    return sorted(found)


def import_vanilla(client):
    """Cache a small verified subset once; normal builds never require the client JAR."""
    if hashlib.sha1(client.read_bytes()).hexdigest() != CLIENT_SHA1:
        raise ValueError("Expected the official unmodified Minecraft Java 1.21.4 client JAR")
    out = {"version": 1, "minecraft": "1.21.4", "clientSha1": CLIENT_SHA1,
           "models": {}, "textures": {}, "textureMeta": {}, "blocks": {}, "particles": {},
           "sourceEntries": {}}
    data = catalog()

    with ZipFile(client) as archive:
        available = set(archive.namelist())

        def read(path):
            content = archive.read(path)
            out["sourceEntries"][path] = hashlib.sha256(content).hexdigest()
            return content

        def texture(key):
            key = resource(key)
            if key in out["textures"]:
                return
            path = asset_path(key, "textures", ".png")
            image = read(path)
            metadata = path + ".mcmeta"
            animation = json.loads(read(metadata)).get("animation") if metadata in available else None
            out["textures"][key] = texture_value(image)
            out["textureMeta"][key] = texture_meta(image, animation)

        def model(key):
            key = resource(key)
            if key in out["models"] or key.startswith("minecraft:builtin/"):
                return
            path = asset_path(key, "models", ".json")
            item = normalize_model(json.loads(read(path)))
            out["models"][key] = item
            if "parent" in item:
                model(item["parent"])
            for ref in item.get("textures", {}).values():
                if not ref.startswith("#"):
                    texture(ref)

        for block in block_names(data):
            key = block.replace(":", ":block/", 1)
            path = asset_path(key, "models", ".json")
            if path not in available:
                out["blocks"][block] = {"supported": False, "reason": "No model in verified client subset"}
                continue
            model(key)
            out["blocks"][block] = {"supported": True, "model": key}

        for name in particle_names(data):
            key = name.lower()
            path = f"assets/minecraft/particles/{key}.json"
            if path not in available:
                out["particles"][name] = {"supported": False, "textures": [],
                                           "reason": "No matching native particle definition"}
                continue
            definition = json.loads(read(path))
            frames = [resource(ref) for ref in definition.get("textures", [])]
            for ref in frames:
                # Particle definitions address the particle atlas without the directory prefix.
                texture(ref.replace(":", ":particle/", 1))
            out["particles"][name] = {"supported": bool(frames),
                                       "textures": [ref.replace(":", ":particle/", 1) for ref in frames],
                                       "definition": path}
            if not frames:
                out["particles"][name]["reason"] = "Native particle uses dynamic or special rendering"

        # Bukkit ITEM_SLIME uses the item atlas instead of an ordinary native particle sprite.
        if "ITEM_SLIME" in out["particles"]:
            texture("minecraft:item/slime_ball")
            out["particles"]["ITEM_SLIME"] = {"supported": True, "approximation": True,
                "textures": ["minecraft:item/slime_ball"],
                "reason": "Original item pixels; native item-particle clipping and motion are not reproduced"}

    VANILLA.write_text(json.dumps(out, sort_keys=True, ensure_ascii=True, separators=(",", ":")) + "\n",
                       encoding="utf-8")
    return out


def resolve_model(models, key, trail=()):
    if key in trail:
        raise ValueError("Preview model parent cycle: " + key)
    item = models[key]
    parent = item.get("parent")
    base = resolve_model(models, parent, (*trail, key)) if parent in models else {}
    out = {**base, **item}
    out["textures"] = {**base.get("textures", {}), **item.get("textures", {})}
    out["display"] = {**base.get("display", {}), **item.get("display", {})}
    return out


def validate(data):
    # Shared shape templates deliberately leave their material variables unbound.
    renderable = set(data["aim"].values()) | set(data["statuses"].values())
    renderable.update(block["model"] for block in data["blocks"].values() if block["supported"])
    for rig in data["costumes"].values():
        renderable.update(rig["parts"].values())
    for weapon in data["weapons"].values():
        renderable.update(weapon["states"].values())
        renderable.update(weapon.get("projectileModels", {}).values())
        animation = weapon.get("animation", {})
        fractions = animation.get("frameFractions", [])
        if len(fractions) != animation.get("frames") or not fractions or fractions[0] != 0 \
                or any(not isinstance(value, (int, float)) or not 0 <= value < 1 for value in fractions) \
                or any(a >= b for a, b in zip(fractions, fractions[1:])):
            raise ValueError("Invalid weapon animation frame fractions")
        offset = animation.get("sampleOffset", .5)
        if not isinstance(offset, (int, float)) or not 0 <= offset < 1:
            raise ValueError("Invalid weapon animation sample offset")
        for prefix in ("attack", "charged_attack"):
            for frame in range(len(fractions)):
                if prefix + "_" + str(frame) not in weapon["states"]:
                    raise ValueError("Missing weapon animation frame: " + prefix + "_" + str(frame))
    for theme in data["casts"].values():
        renderable.update(binding["model"] for group in ("skills", "objects") for binding in theme[group].values())
    for key in renderable:
        if key not in data["models"]:
            raise ValueError("Missing preview model: " + key)
        item = resolve_model(data["models"], key)
        for element in item.get("elements", []):
            for face in element.get("faces", {}).values():
                ref = face["texture"]
                seen = set()
                while ref.startswith("#"):
                    if ref in seen or ref[1:] not in item["textures"]:
                        raise ValueError(f"Unresolved preview material {key}: {ref}")
                    seen.add(ref)
                    ref = item["textures"][ref[1:]]
                if ref not in data["textures"]:
                    raise ValueError(f"Missing preview pixels {key}: {ref}")
    for rig in data["costumes"].values():
        for model in rig["parts"].values():
            if model not in data["models"]:
                raise ValueError("Missing costume preview model: " + model)
    for weapon in data["weapons"].values():
        for model in weapon["states"].values():
            if model not in data["models"]:
                raise ValueError("Missing weapon preview model: " + model)
    for theme in data["casts"].values():
        for binding in (*theme["skills"].values(), *theme["objects"].values()):
            if binding["model"] not in data["models"]:
                raise ValueError("Missing cast preview model: " + binding["model"])


def sources(entries=None):
    if entries is None:
        _, _, entries = build_skill_pack.sources()
    if not VANILLA.exists():
        raise ValueError("Missing committed preview subset: art/preview-vanilla-1.21.4.json")
    vanilla = json.loads(VANILLA.read_text(encoding="utf-8"))
    if vanilla.get("minecraft") != "1.21.4" or vanilla.get("clientSha1") != CLIENT_SHA1:
        raise ValueError("Preview subset has unverified Minecraft provenance")
    for key, encoded in vanilla["textures"].items():
        image = base64.b64decode(encoded.removeprefix("data:image/png;base64,"), validate=True)
        if hashlib.sha256(image).hexdigest() != vanilla["sourceEntries"].get(asset_path(key, "textures", ".png")):
            raise ValueError("Preview pixels differ from their recorded vanilla source: " + key)
        info = texture_meta(image, vanilla["textureMeta"][key].get("animation"))
        if info != vanilla["textureMeta"][key]:
            raise ValueError("Preview pixel dimensions differ from their metadata: " + key)
    data = {"version": 1, "minecraft": "1.21.4", "models": dict(vanilla["models"]),
            "textures": dict(vanilla["textures"]), "textureMeta": dict(vanilla["textureMeta"]),
            "blocks": dict(vanilla["blocks"]), "particles": dict(vanilla["particles"]),
            "costumes": {}, "weapons": {}, "casts": {}, "aim": {}, "aims": {}, "status": {}, "statuses": {}, "items": {},
            "provenance": {"packGenerator": "tools/build_skill_pack.py::sources",
                           "pluginVersion": ET.parse(ROOT / "pom.xml").getroot().findtext("{*}version"),
                           "vanillaClientSha1": CLIENT_SHA1, "vanillaSubset": VANILLA.relative_to(ROOT).as_posix()}}
    selected = {}
    animation_path = "assets/mobarena/weapon_animations.json"
    animation_data = json.loads(entries[animation_path])
    if animation_data != json.loads(WEAPON_ANIMATIONS.read_text(encoding="utf-8")):
        raise ValueError("Client weapon animation metadata differs from the author profile")
    selected[animation_path] = entries[animation_path]
    if animation_data.get("version") != 1:
        raise ValueError("Unsupported weapon animation profile version")
    for path, content in sorted(entries.items()):
        match = re.fullmatch(r"assets/mobarena/models/(item/(?:" + "|".join(GROUPS) + r")/.+)\.json", path)
        if match:
            data["models"]["mobarena:" + match[1]] = normalize_model(json.loads(content))
            selected[path] = content
        match = re.fullmatch(r"assets/mobarena/textures/(item/(?:" + "|".join(GROUPS) + r")/.+)\.png", path)
        if match:
            key = "mobarena:" + match[1]
            metadata = json.loads(entries[path + ".mcmeta"]).get("animation") if path + ".mcmeta" in entries else None
            data["textures"][key] = texture_value(content)
            data["textureMeta"][key] = texture_meta(content, metadata)
            selected[path] = content
            if path + ".mcmeta" in entries:
                selected[path + ".mcmeta"] = entries[path + ".mcmeta"]
    data["impacts"] = impact_rules(ROOT, catalog()["buffs"])
    theme_data = json.loads((CORE / "cast-models.json").read_text(encoding="utf-8"))
    for hero, kit in catalog()["professions"].items():
        data["costumes"][hero] = {
            "parts": {part: f"mobarena:item/outfit/{hero}/{part}" for part in ("body", "left", "right")}
                     | {"bounds": "mobarena:item/outfit/bounds"},
            "translation": [0, .9, 0], "scale": [1, 1, 1], "itemRotation": [0, 180, 0],
            "motion": {"axis": "z" if hero in WING_MOTION else "x", "periodTicks": 48,
                       "poseSteps": 4, "degreesPerStep": 1.6, "sampleTicks": 3}}
        data["weapons"][hero] = {"carrier": kit.get("weapon", {}).get("model", FALLBACKS.get(hero, "iron_sword")),
            "states": {phase: f"mobarena:item/weapon/{hero}/{phase}" for phase in PHASES},
            "hand": "thirdperson_righthand"}
        profile = animation_data["profiles"].get(hero)
        if profile is None:
            raise ValueError("Missing weapon animation profile: " + hero)
        data["weapons"][hero]["animation"] = {
            "version": animation_data["version"], "frames": animation_data["frames"],
            "frameFractions": animation_data["frameFractions"],
            "sampleOffset": animation_data.get("sampleOffset", .5), **profile}
        projectile = profile.get("projectile", {})
        projectile_models = {}
        for phase, key in (("normal", "model"), ("charged", "chargedModel")):
            if not projectile.get(key):
                continue
            item = resource(projectile[key])
            path = asset_path(item, "items", ".json")
            definition = json.loads(entries[path])
            model = definition.get("model", {})
            if model.get("type") != "minecraft:model" or not model.get("model"):
                raise ValueError("Unsupported basic projectile item graph: " + item)
            projectile_models[phase] = resource(model["model"])
            data["items"][item] = definition
            selected[path] = entries[path]
        data["weapons"][hero]["projectileModels"] = projectile_models
        theme = theme_data[hero]
        data["casts"][hero] = {
            group: {key: {"shape": shape, "model": f"mobarena:item/cast/{hero}/{shape}",
                          "profile": theme.get("profiles", {}).get(shape, {})}
                    for key, shape in theme[group].items()} if group == "skills" else {
                        key: {"shape": key, "model": f"mobarena:item/cast/{hero}/{key}"}
                        for key in theme.get(group, {})}
            for group in ("skills", "objects")}
    for key in data["models"]:
        if key.startswith("mobarena:item/aim/"):
            data["aim"][key.rsplit("/", 1)[-1]] = key
    data["aims"] = dict(data["aim"])
    data["status"] = {"item": "mobarena:status/orbit", "itemRotation": [0, 180, 0],
                      "layers": {name: {"model": "mobarena:item/status/" + name, "flag": 1 << index}
                                 for index, name in enumerate(("timed", "decaying", "charges", "aura"))}}
    data["statuses"] = {name: layer["model"] for name, layer in data["status"]["layers"].items()}
    status_path = "assets/mobarena/items/status/orbit.json"
    data["items"]["mobarena:status/orbit"] = json.loads(entries[status_path])
    selected[status_path] = entries[status_path]
    digest = hashlib.sha256()
    for path, content in sorted(selected.items()):
        digest.update(path.encode("utf-8") + b"\0" + content + b"\0")
    data["provenance"]["packAssetsSha256"] = digest.hexdigest()
    data["provenance"].update(pack_hashes(entries))
    validate(data)
    return data


def summary(data):
    return {"models": len(data["models"]), "textures": len(data["textures"]),
            "costumes": len(data["costumes"]), "weaponStates": sum(len(w["states"]) for w in data["weapons"].values()),
            "weaponCycles": len(data["weapons"]) * 2,
            "basicProjectiles": sum(len(w.get("projectileModels", {})) for w in data["weapons"].values()),
            "castSkills": sum(len(c["skills"]) for c in data["casts"].values()),
            "blocks": len(data["blocks"]), "particles": len(data["particles"])}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--import-vanilla", type=Path, help="Regenerate the committed subset from a verified local 1.21.4 client")
    parser.add_argument("--output", type=Path, help="Write the embedded data to a scratch JSON file")
    args = parser.parse_args()
    if args.import_vanilla:
        import_vanilla(args.import_vanilla)
    result = sources()
    if args.output:
        args.output.write_text(json.dumps(result, ensure_ascii=True, separators=(",", ":")), encoding="utf-8")
    print(json.dumps(summary(result), sort_keys=True))
