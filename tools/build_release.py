"""Build a version-isolated development candidate from compiled plugins and generated packs."""
import argparse
import hashlib
import io
import json
import os
import posixpath
import re
import xml.etree.ElementTree as ET
import tempfile
from pathlib import Path
from urllib.parse import quote, unquote, urlsplit
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

import build_datapack
import build_roster_guide
import build_skill_pack

ROOT = Path(__file__).resolve().parents[1]
VERSION = ET.parse(ROOT / "pom.xml").getroot().findtext("{*}version")
DOWNLOAD = f"https://github.com/SmileSlight/minecraft-mob-arena/blob/v{VERSION}/"
MINECRAFT = build_skill_pack.MINECRAFT
CANDIDATE = f"{VERSION}-paper-{MINECRAFT}"
OUT = ROOT / "target" / f"release-{CANDIDATE}"
PLAYTEST = ROOT / "playtest" / f"bundle-paper-{MINECRAFT}"
CORE = ROOT / "mob-core/src/main/resources"
LINK = re.compile(r"(\]\()([^\s)]+)(\))")
MODULES = {"mob-platform-paper": "MobPlatform", "mob-core": "MobCore", "mob-shop": "MobShop", "mob-wardrobe": "MobWardrobe"}


def check(condition, message):
    if not condition:
        raise ValueError(message)


def plugin_assets():
    assets = {}
    for module, name in MODULES.items():
        filename = f"{name}-{VERSION}.jar"
        binary = (ROOT / module / "target" / filename).read_bytes()
        with ZipFile(io.BytesIO(binary)) as jar:
            check(jar.testzip() is None, f"Invalid plugin JAR: {filename}")
            info = jar.read("plugin.yml").decode()
            check(re.search(r"(?m)^version:\s*['\"]?" + re.escape(VERSION) + r"['\"]?\s*$", info),
                  f"Wrong version: {filename}")
            check(f"name: {name}" in info.splitlines(), f"Wrong plugin: {filename}")
            check(f"api-version: '{MINECRAFT}'" in info.splitlines(), f"Wrong Paper API target: {filename}")
            if name in {"MobCore", "MobWardrobe"}:
                check("depend: [MobPlatform, ProtocolLib]" in info.splitlines(), f"Missing platform dependency: {filename}")
            if name != "MobPlatform":
                check(not any(entry.startswith(("dev/mobarena/combat/api/", "dev/mobarena/combat/engine/"))
                              for entry in jar.namelist()), f"Duplicated platform classes: {filename}")
            if name == "MobPlatform":
                check("depend: [ProtocolLib]" in info.splitlines(), "Platform must depend on ProtocolLib")
                check("dev/mobarena/combat/api/actor/CombatActor.class" in jar.namelist(), "Platform must embed the shared API")
                check("dev/mobarena/combat/engine/damage/DamagePipeline.class" in jar.namelist(), "Platform must embed the engine")
            resources = ROOT / module / "src/main/resources"
            for source in resources.rglob("*"):
                if source.is_file() and not source.name.startswith("."):
                    entry = source.relative_to(resources).as_posix()
                    check(jar.read(entry) == source.read_bytes(), f"Stale {filename} resource: {entry}")
        assets[filename] = binary
    return assets


def checked_packs():
    resource = build_skill_pack.TARGET
    data = build_datapack.OUTPUT
    packs = {p.name: p.read_bytes() for p in (resource, data)}
    with ZipFile(io.BytesIO(packs[data.name])) as archive:
        check(archive.testzip() is None, "Corrupt gameplay pack")
        build_datapack.validate_metadata(archive.read("pack.mcmeta"))
        expected = build_datapack.sources()
        check(len(archive.namelist()) == len(expected) and set(archive.namelist()) == set(expected),
              "Gameplay pack path mismatch. Rebuild tools/build_datapack.py")
        for name, content in expected.items():
            check(archive.read(name) == content, f"Stale gameplay pack entry: {name}")
    with ZipFile(io.BytesIO(packs[resource.name])) as archive:
        check(archive.testzip() is None, "Corrupt skill icon pack")
        build_skill_pack.validate_metadata(archive.read("pack.mcmeta"))
        skills, weapons, expected = build_skill_pack.sources()
        check((CORE / "hand-weapons.txt").read_text().splitlines() == weapons, "Stale hand model index")
        check(set((CORE / "skill-icons.txt").read_text().splitlines()) == set(skills), "Stale skill icon index")
        check(len(archive.namelist()) == len(expected) and set(archive.namelist()) == set(expected),
              "Client pack path mismatch. Rebuild tools/build_skill_pack.py")
        for name, content in expected.items():
            check(archive.read(name) == content, f"Stale client pack entry: {name}")
    return packs


def documentation_files():
    entries = {
        ROOT / "README.md": "README.md",
        ROOT / "AGENTS.md": "AGENTS.md",
        ROOT / "mob-core/CONTRACT.md": "docs/CONTRACT.md",
        ROOT / "mob-core/SKILL-RULES.md": "docs/SKILL-RULES.md",
        CORE / "editor.html": "editor.html",
        CORE / "professions.json": "examples/professions.json",
        CORE / "config.yml": "examples/MobCore/config.yml",
        ROOT / "mob-shop/src/main/resources/config.yml": "examples/MobShop/config.yml",
        ROOT / "mob-wardrobe/src/main/resources/config.yml": "examples/MobWardrobe/config.yml",
        ROOT / "art/README.md": "art/README.md",
        ROOT / "art/skill-texture-sources.json": "art/skill-texture-sources.json",
        ROOT / "art/weapon-animation-profiles.json": "art/weapon-animation-profiles.json",
    }
    for path in sorted((ROOT / "docs").rglob("*")):
        if path.is_file() and path.suffix in {".md", ".png", ".jpg", ".jpeg"}:
            entries[path] = path.relative_to(ROOT).as_posix()
    for path in sorted((ROOT / "mob-wardrobe/src/main/resources/models").glob("*.yml")):
        entries[path] = "examples/MobWardrobe/models/" + path.name
    return entries


def adjust_links(source, destination, locations):
    def replace(match):
        url = urlsplit(match[2])
        if url.scheme or url.netloc or not url.path:
            return match[0]
        linked = (source.parent / unquote(url.path)).resolve()
        if linked in locations:
            relative = posixpath.relpath(locations[linked], posixpath.dirname(destination) or ".")
            target = quote(relative, safe="/-._~")
        else:
            check(linked.exists() and linked.is_relative_to(ROOT), f"Missing link in {source}: {match[2]}")
            target = DOWNLOAD + quote(linked.relative_to(ROOT).as_posix(), safe="/-._~")
        if url.query:
            target += "?" + url.query
        if url.fragment:
            target += "#" + url.fragment
        return match[1] + target + match[3]

    return LINK.sub(replace, source.read_text(encoding="utf-8")).encode()


def standalone(source):
    # A single downloaded Markdown file can still open the related versioned docs.
    return adjust_links(source, source.name, {})


def zip_bytes(members):
    output = io.BytesIO()
    with ZipFile(output, "w") as archive:
        for path, data in sorted(members.items()):
            entry = ZipInfo(path)
            entry.create_system = 3
            entry.external_attr = 0o100644 << 16
            archive.writestr(entry, data, compress_type=ZIP_DEFLATED, compresslevel=9)
    binary = output.getvalue()
    with ZipFile(io.BytesIO(binary)) as archive:
        check(archive.testzip() is None, "Installation ZIP failed CRC check")
        files = set(archive.namelist())
        for path, data in members.items():
            check(archive.read(path) == data, f"Missing or changed release member: {path}")
            if path.endswith(".md"):
                for _, link, _ in LINK.findall(data.decode()):
                    url = urlsplit(link)
                    if url.scheme or url.netloc or not url.path:
                        continue
                    target = posixpath.normpath(posixpath.join(posixpath.dirname(path), unquote(url.path)))
                    check(target in files, f"Broken installation guide link {path}: {link}")
    return binary


def assemble():
    jars = plugin_assets()
    packs = checked_packs()
    guide = build_roster_guide.OUTPUT
    check(guide.read_text(encoding="utf-8") == build_roster_guide.render(),
          "Stale combined player guide. Run python3 tools/build_roster_guide.py")
    sources = documentation_files()
    locations = sources | {ROOT / "target" / name: name for name in packs}
    for module, name in MODULES.items():
        filename = f"{name}-{VERSION}.jar"
        locations[ROOT / module / "target" / filename] = "plugins/" + filename
    members = {"plugins/" + name: data for name, data in jars.items()} | packs
    for source, name in sources.items():
        members[name] = adjust_links(source, name, locations) if name.endswith(".md") else source.read_bytes()
    bundle = f"MobArena-{CANDIDATE}.zip"
    assets = jars | packs | {
        bundle: zip_bytes(members),
        "editor.html": members["editor.html"],
        "professions.json": members["examples/professions.json"],
        "hero-skills.md": members["docs/roster-guide.md"],
        "skill-design-brief.zh-CN.md": standalone(ROOT / "docs/skill-design-brief.zh-CN.md"),
        "datapack.md": standalone(ROOT / "docs/datapack.md"),
        "skill-icons.png": members["docs/images/skill-icons.png"],
    }
    hashes = "".join(f"{hashlib.sha256(assets[k]).hexdigest()}  {k}\n" for k in sorted(assets))
    assets["SHA256SUMS.txt"] = hashes.encode()
    return assets


def playtest_assets(assets, source_ref):
    names = [f"{name}-{VERSION}.jar" for name in MODULES.values()]
    names += [build_skill_pack.TARGET.name, build_datapack.OUTPUT.name]
    names.append(f"MobArena-{CANDIDATE}.zip")
    exported = {name: assets[name] for name in names}
    manifest = {
        "candidate": CANDIDATE,
        "development_candidate": True,
        "source_ref": source_ref,
        "source_ref_is_mutable": re.fullmatch(r"[0-9a-fA-F]{40}", source_ref) is None,
        "minecraft": MINECRAFT,
        "paper": MINECRAFT,
        "java": 21,
        "protocollib": {
            "maven_version": "5.5.0-dev-20261124",
            "plugin_version": "5.5.0-SNAPSHOT",
            "sha256": "89aa87c43b771fe0e7b469a601ee06f615394ec6aab90864555e59481a88c28b",
            "bundled": False,
            "provenance": "docs/dependencies-1.21.11.zh-CN.md",
        },
        "validation": {
            "plugin_resources": "byte-matched to source resources",
            "shared_classes": "API and Engine embedded in MobPlatform only",
            "packs": "metadata, CRC and generated entries matched to source",
            "automated_tests": "not executed by exporter; see docs/handoff-basic-v3.zh-CN.md",
            "paper_startup": "not verified by exporter",
            "minecraft_client": "not verified by exporter",
        },
        "files": {name: {"bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()}
                  for name, data in sorted(exported.items())},
    }
    for key, filename in (("resource_pack", build_skill_pack.TARGET.name),
                          ("data_pack", build_datapack.OUTPUT.name)):
        with ZipFile(io.BytesIO(exported[filename])) as archive:
            manifest[key] = json.loads(archive.read("pack.mcmeta"))["pack"]
    exported["manifest.json"] = (json.dumps(manifest, ensure_ascii=True, indent=2, sort_keys=True) + "\n").encode()
    exported["SHA256SUMS.txt"] = "".join(
        f"{hashlib.sha256(data).hexdigest()}  {name}\n" for name, data in sorted(exported.items())).encode()
    return exported


def write_assets(destination, assets):
    destination.mkdir(exist_ok=True, parents=True)
    with tempfile.TemporaryDirectory(dir=destination.parent) as temp:
        for name, data in assets.items():
            (Path(temp) / name).write_bytes(data)
        for name in assets:
            os.replace(Path(temp) / name, destination / name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Validate in memory without replacing local artifacts")
    parser.add_argument("--source-ref", default="main",
                        help="GitHub source ref for guide links; use a branch or commit for development candidates")
    parser.add_argument("--export-playtest", action="store_true",
                        help="Export four plugins, two packs, the installation ZIP and checksums into a tracked bundle")
    args = parser.parse_args()
    DOWNLOAD = "https://github.com/SmileSlight/minecraft-mob-arena/blob/" + quote(args.source_ref, safe="/-._~") + "/"
    assets = assemble()
    if not args.check:
        write_assets(OUT, assets)
    if args.export_playtest:
        exported = playtest_assets(assets, args.source_ref)
        if args.check:
            for name, data in exported.items():
                check((PLAYTEST / name).is_file() and (PLAYTEST / name).read_bytes() == data,
                      f"Missing or stale playtest candidate: {name}; rebuild with --export-playtest")
        else:
            write_assets(PLAYTEST, exported)
        print(f"{'Checked' if args.check else 'Exported'} playtest candidate: {PLAYTEST.relative_to(ROOT)}")
    print("\n".join(f"{name} {len(data):,} bytes" for name, data in sorted(assets.items())))
