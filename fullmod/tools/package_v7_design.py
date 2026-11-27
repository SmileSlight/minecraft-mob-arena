#!/usr/bin/env python3
"""Archive the v7 design snapshot without changing gameplay or original assets."""

from __future__ import annotations

import argparse
import hashlib
import io
import json
import re
import struct
import sys
import zipfile
import zlib
from pathlib import Path
from urllib.parse import unquote, urlsplit


ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "docs/design-bundles/v7"
STAMP = (1980, 1, 1, 0, 0, 0)
DOCUMENTS = {
    "docs/hero-34-pillager-design.zh-CN.md": (
        17309,
        "920fd87a7f2da5126441011201f8f54df043ae694bf03285f18bae9dba748528",
    ),
    "docs/hero-v7-combat-feel-and-hitfeedback.zh-CN.md": (
        40258,
        "a59b042a739814264a6a5128af9289153064b3036f1969c5e103129be19a350e",
    ),
    "docs/hero-v7-monster-overhaul.zh-CN.md": (
        82301,
        "42b014e4edb9cf602045612c680805bdf8cfbb508672118384687cee23daad0d",
    ),
}
HEROES = (
    "03-creeper", "04-ender-dragon", "05-wither", "06-elder-guardian",
    "08-bee", "09-blaze", "10-cave-spider", "11-charged-creeper",
    "12-chicken-jockey", "15-ghast", "16-guardian", "18-killer-rabbit",
    "19-magma-cube", "21-panda", "22-phantom", "25-ravager",
    "26-silverfish", "28-slime", "29-spider",
)
PILLAGER = (
    "docs/art-concepts/armor-3views/34-pillager-3view.jpg",
    "docs/art-concepts/skill-forms/34-pillager-skill-forms.jpg",
    "docs/art-concepts/skill-icons/34-pillager-icons.jpg",
    "docs/art-concepts/skill-vfx/34-pillager-vfx.jpg",
)
DIAGRAMS = {
    "docs/image/combat-feedback-architecture.png": (2079, 960),
    "docs/image/combat-feedback-sequence.png": (917, 943),
}
PUML = tuple(path.removesuffix(".png") + ".puml" for path in DIAGRAMS)
BATCHES = (
    ("01-specs-pillager-combat.zip", "Specifications, Pillager and combat feedback",
     tuple(DOCUMENTS) + PILLAGER + tuple(DIAGRAMS) + PUML),
    ("02-monster-models.zip", "Monster three-view concepts",
     tuple(f"docs/art-concepts-v7-monsters/models-3views/{hero}-monster-3view.jpg" for hero in HEROES)),
    ("03-monster-skill-forms.zip", "Monster skill transformation concepts",
     tuple(f"docs/art-concepts-v7-monsters/skill-forms/{hero}-monster-skill-forms.jpg" for hero in HEROES)),
    ("04-monster-skill-icons.zip", "Monster skill icon sheets",
     tuple(f"docs/art-concepts-v7-monsters/skill-icons/{hero}-monster-icons.jpg" for hero in HEROES)),
    ("05-monster-skill-vfx.zip", "Monster skill effect concepts",
     tuple(f"docs/art-concepts-v7-monsters/skill-vfx/{hero}-monster-vfx.jpg" for hero in HEROES)),
)
EXPECTED_FILES = 87
EXPECTED_BYTES = 13187378
IMAGE_LINK = re.compile(r"!?\[[^\]]*\]\(([^)\n]+)\)")


def require(condition: bool, message: str) -> None:
    if not condition:
        raise ValueError(message)


def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def encode_json(value: object) -> bytes:
    return (json.dumps(value, ensure_ascii=True, indent=2) + "\n").encode("utf-8")


def jpeg_metadata(data: bytes, name: str) -> dict:
    require(data.startswith(b"\xff\xd8") and data.endswith(b"\xff\xd9"),
            f"Incomplete JPEG markers: {name}")
    offset = 2
    while offset < len(data) - 2:
        require(data[offset] == 0xff, f"Invalid JPEG header: {name}")
        while offset < len(data) and data[offset] == 0xff:
            offset += 1
        require(offset < len(data), f"Truncated JPEG marker: {name}")
        marker = data[offset]
        offset += 1
        if marker in (0xd9, 0xda):
            break
        if marker == 0x01 or 0xd0 <= marker <= 0xd8:
            continue
        require(offset + 2 <= len(data), f"Truncated JPEG segment: {name}")
        length = int.from_bytes(data[offset:offset + 2], "big")
        require(length >= 2 and offset + length <= len(data), f"Invalid JPEG segment: {name}")
        if marker in (0xc0, 0xc1, 0xc2, 0xc3, 0xc5, 0xc6, 0xc7,
                      0xc9, 0xca, 0xcb, 0xcd, 0xce, 0xcf):
            require(length >= 8, f"Truncated JPEG frame: {name}")
            height, width = struct.unpack_from(">HH", data, offset + 3)
            channels = data[offset + 7]
            require((width, height, channels) == (1280, 720, 3), f"Unexpected JPEG dimensions: {name}")
            return {"format": "JPEG", "width": width, "height": height, "channels": channels}
        offset += length
    raise ValueError(f"Missing JPEG frame: {name}")


def png_metadata(data: bytes, name: str) -> dict:
    require(data.startswith(b"\x89PNG\r\n\x1a\n"), f"Invalid PNG signature: {name}")
    offset = 8
    dimensions = None
    ended = False
    while offset < len(data):
        require(offset + 12 <= len(data), f"Truncated PNG chunk: {name}")
        length = int.from_bytes(data[offset:offset + 4], "big")
        chunk = data[offset + 4:offset + 8]
        end = offset + 12 + length
        require(end <= len(data), f"Invalid PNG chunk size: {name}")
        content = data[offset + 8:offset + 8 + length]
        crc = int.from_bytes(data[offset + 8 + length:end], "big")
        require(zlib.crc32(chunk + content) & 0xffffffff == crc, f"PNG CRC mismatch: {name}")
        if offset == 8:
            require(chunk == b"IHDR" and length == 13, f"Invalid PNG IHDR: {name}")
            dimensions = struct.unpack_from(">II", content)
        if chunk == b"IEND":
            require(length == 0 and end == len(data), f"Invalid PNG end: {name}")
            ended = True
        offset = end
    require(ended and dimensions == DIAGRAMS[name], f"Unexpected PNG dimensions or end: {name}")
    return {"format": "PNG", "width": dimensions[0], "height": dimensions[1]}


def sources() -> tuple[dict[str, bytes], dict]:
    names = [name for _, _, paths in BATCHES for name in paths]
    require(len(names) == EXPECTED_FILES and len(set(names)) == EXPECTED_FILES,
            "The source batches must contain exactly 87 distinct files")
    data = {}
    for name in sorted(names):
        path = ROOT / name
        require(not path.is_symlink() and path.is_file(), f"Missing source or symlink: {name}")
        require(path.resolve().is_relative_to(ROOT), f"Source escapes the repository: {name}")
        data[name] = path.read_bytes()
    require(sum(map(len, data.values())) == EXPECTED_BYTES, "Source snapshot byte count changed")
    for name, (size, digest) in DOCUMENTS.items():
        require(len(data[name]) == size and sha(data[name]) == digest,
                f"Original document differs from the archived snapshot: {name}")

    linked = set()
    image_links = 0
    absolute_indexes = 0
    for name in DOCUMENTS:
        text = data[name].decode("utf-8")
        absolute_indexes += len(re.findall(r"`(/Users/[^`]+)`", text))
        for match in IMAGE_LINK.finditer(text):
            raw = match.group(1).strip().strip("<>")
            require(not urlsplit(raw).scheme and not raw.startswith("/"),
                    f"External or absolute inline reference: {name}")
            parsed = urlsplit(raw)
            if not parsed.path:
                continue
            target = (ROOT / name).parent / unquote(parsed.path)
            target = target.resolve()
            require(target.is_relative_to(ROOT), f"Reference escapes the repository: {name}")
            relative = target.relative_to(ROOT).as_posix()
            require(relative in data, f"Reference is not present in the snapshot: {relative}")
            linked.add(relative)
            image_links += 1
    images = {name for name in names if name.endswith((".jpg", ".png"))}
    require(linked == images and len(images) == 82 and image_links == 82,
            "The 82 original inline image references must resolve to all 82 images")
    require(absolute_indexes == 83, "Historical absolute-path index count changed")
    for name in PUML:
        require(not re.search(r"^\s*!(?:include|import)\b", data[name].decode("utf-8"), re.MULTILINE),
                f"External PlantUML dependency: {name}")
    return data, {
        "inlineImageReferences": image_links,
        "missingReferences": 0,
        "externalReferences": 0,
        "historicalAbsoluteIndexes": absolute_indexes,
        "historicalAbsoluteIndexesUsedForLookup": False,
        "diagramSources": list(PUML),
        "imageValidation": "JPEG file headers and terminal markers; PNG dimensions and all chunk CRCs",
        "runtimeValidation": "not_performed",
        "imageFidelityAcceptance": "not_performed; original reference assets only",
    }


def archive(paths: tuple[str, ...], data: dict[str, bytes]) -> bytes:
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", compression=zipfile.ZIP_STORED, allowZip64=False) as output:
        for name in sorted(paths):
            entry = zipfile.ZipInfo(name, STAMP)
            entry.create_system = 3
            entry.compress_type = zipfile.ZIP_STORED
            entry.external_attr = 0o100644 << 16
            output.writestr(entry, data[name])
    return buffer.getvalue()


def outputs() -> tuple[dict[str, bytes], dict]:
    data, validation = sources()
    files = []
    batches = []
    result = {}
    for batch, (name, title, paths) in enumerate(BATCHES, 1):
        payload = archive(paths, data)
        result[name] = payload
        batches.append({
            "batch": batch, "archive": name, "title": title,
            "sourceFiles": len(paths), "sourceBytes": sum(len(data[path]) for path in paths),
            "archiveBytes": len(payload), "sha256": sha(payload), "paths": sorted(paths),
        })
        for path in sorted(paths):
            row = {"batch": batch, "path": path, "bytes": len(data[path]), "sha256": sha(data[path])}
            if path.endswith(".jpg"):
                row["image"] = jpeg_metadata(data[path], path)
            elif path.endswith(".png"):
                row["image"] = png_metadata(data[path], path)
            files.append(row)
    files.sort(key=lambda row: row["path"])
    manifest = {
        "schema": 1,
        "snapshot": "mobarena-v7-design-20261127",
        "purpose": "Reference archive and future implementation TODO; not a playable v7 release",
        "layout": "ZIP members use repository-relative paths; extract from the repository root",
        "sourceSet": {"files": EXPECTED_FILES, "bytes": EXPECTED_BYTES, "inventorySha256": sha(encode_json(files))},
        "originalDocuments": [{"path": path, "bytes": size, "sha256": digest}
                              for path, (size, digest) in sorted(DOCUMENTS.items())],
        "reproducibility": {"zipTimestamp": list(STAMP), "compression": "ZIP_STORED",
                            "createSystem": "Unix", "permissions": "100644", "entryOrder": "sorted repository-relative paths"},
        "validation": validation,
        "batches": batches,
        "files": files,
    }
    result["manifest.json"] = encode_json(manifest)
    result["SHA256SUMS"] = "".join(f"{sha(payload)}  {name}\n" for name, payload in sorted(result.items())).encode("ascii")
    return result, manifest


def verify_zip(name: str, payload: bytes, paths: tuple[str, ...]) -> None:
    with zipfile.ZipFile(io.BytesIO(payload)) as archive_file:
        require(archive_file.namelist() == sorted(paths), f"ZIP member inventory differs: {name}")
        require(archive_file.testzip() is None, f"ZIP CRC failure: {name}")
        for member in archive_file.infolist():
            require(member.date_time == STAMP and member.compress_type == zipfile.ZIP_STORED
                    and member.create_system == 3 and member.external_attr == 0o100644 << 16
                    and not member.extra and not member.is_dir(), f"ZIP metadata differs: {name}")
            original = (ROOT / member.filename).read_bytes()
            require(archive_file.read(member) == original, f"ZIP embedded source differs: {member.filename}")


def check(expected: dict[str, bytes]) -> None:
    require(OUTPUT.is_dir(), "The v7 design archive directory is missing")
    require({path.name for path in OUTPUT.glob("*.zip")} == {name for name, _, _ in BATCHES},
            "The v7 directory must contain exactly the five declared ZIP files")
    for name, payload in expected.items():
        path = OUTPUT / name
        require(path.is_file() and not path.is_symlink(), f"Missing archive output: {name}")
        require(path.read_bytes() == payload, f"Archive output differs from the source snapshot: {name}")
    for name, _, paths in BATCHES:
        verify_zip(name, (OUTPUT / name).read_bytes(), paths)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Verify sources and existing archives without writing anything")
    arguments = parser.parse_args()
    try:
        expected, manifest = outputs()
        require(not OUTPUT.is_symlink() and OUTPUT.resolve().is_relative_to(ROOT), "Unsafe archive output directory")
        if not arguments.check:
            OUTPUT.mkdir(parents=True, exist_ok=True)
            for name, payload in expected.items():
                destination = OUTPUT / name
                require(not destination.is_symlink(), f"Unsafe archive output: {name}")
                if not destination.is_file() or destination.read_bytes() != payload:
                    destination.write_bytes(payload)
        check(expected)
    except (OSError, ValueError, zipfile.BadZipFile, UnicodeError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1
    print(f"{'CHECK' if arguments.check else 'EXPORT'} OK: 87 files / {EXPECTED_BYTES} bytes / 5 batches / 80 JPEG + 2 PNG + 2 PUML")
    for batch in manifest["batches"]:
        print(f"{batch['sha256']}  {batch['archive']}  ({batch['archiveBytes']} bytes)")
    print(f"{sha(expected['manifest.json'])}  manifest.json")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
