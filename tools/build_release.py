"""Build and verify the complete distribution from the compiled plugins and generated packs."""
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
OUT = ROOT / "target" / f"release-{VERSION}"
CORE = ROOT / "mob-core/src/main/resources"
LINK = re.compile(r"(\]\()([^\s)]+)(\))")
MODULES = {"mob-core": "MobCore", "mob-shop": "MobShop", "mob-wardrobe": "MobWardrobe"}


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
            check(f"version: {VERSION}" in info.splitlines(), f"Wrong version: {filename}")
            check(f"name: {name}" in info.splitlines(), f"Wrong plugin: {filename}")
            resources = ROOT / module / "src/main/resources"
            for source in resources.rglob("*"):
                if source.is_file() and not source.name.startswith("."):
                    entry = source.relative_to(resources).as_posix()
                    check(jar.read(entry) == source.read_bytes(), f"Stale {filename} resource: {entry}")
        assets[filename] = binary
    return assets


def checked_packs():
    resource = ROOT / "target/MobArena-SkillIcons-1.21.4.zip"
    data = ROOT / "target/MobArena-Gameplay-1.21.4.zip"
    packs = {p.name: p.read_bytes() for p in (resource, data)}
    with ZipFile(io.BytesIO(packs[data.name])) as archive:
        expected = build_datapack.sources()
        check(len(archive.namelist()) == len(expected) and set(archive.namelist()) == set(expected),
              "Gameplay pack path mismatch. Rebuild tools/build_datapack.py")
        for name, content in expected.items():
            check(archive.read(name) == content, f"Stale gameplay pack entry: {name}")
    with ZipFile(io.BytesIO(packs[resource.name])) as archive:
        check(archive.testzip() is None, "Corrupt skill icon pack")
        check(json.loads(archive.read("pack.mcmeta"))["pack"]["pack_format"] == 46, "Wrong resource pack format")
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
    bundle = f"MobArena-{VERSION}.zip"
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


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Validate in memory without replacing local artifacts")
    parser.add_argument("--source-ref", default=f"v{VERSION}",
                        help="GitHub source ref for guide links; use a branch or commit for development candidates")
    args = parser.parse_args()
    DOWNLOAD = "https://github.com/SmileSlight/minecraft-mob-arena/blob/" + quote(args.source_ref, safe="/-._~") + "/"
    assets = assemble()
    if not args.check:
        OUT.mkdir(exist_ok=True, parents=True)
        with tempfile.TemporaryDirectory(dir=OUT.parent) as temp:
            for name, data in assets.items():
                (Path(temp) / name).write_bytes(data)
            for name in assets:
                os.replace(Path(temp) / name, OUT / name)
    print("\n".join(f"{name} {len(data):,} bytes" for name, data in sorted(assets.items())))
