#!/usr/bin/env python3
"""Extract 256px skill sprites from the nineteen immutable v7 monster boards.

Run this after any historical v6_skill_icons author.  This recipe only writes
the nineteen creature texture directories and its own source/crop report.  It
does not alter item-model routing, the other fourteen heroes, or Pillager.
"""

import argparse
import hashlib
from io import BytesIO
import json
from pathlib import Path

from PIL import Image

from v6_skill_icons import BOARDS as V6_BOARDS, THREE, TWO


FULLMOD = Path(__file__).resolve().parents[1]
REPOSITORY = FULLMOD.parent
ASSETS = FULLMOD / "src/main/resources/assets/mobarena"
TEXTURES = ASSETS / "textures/item/skill"
SHEETS = REPOSITORY / "docs/art-concepts-v7-monsters/skill-icons"
CATALOG = FULLMOD / "src/main/resources/data/mobarena/mobarena/catalog/default.json"
REPORT = REPOSITORY / "target/art/v7_monster_skill_icons_report.json"
SIZE = 256
RADIUS = 166

# The v6 slot/ID convention is retained; each source here is the v7 monster
# board, whose rivets need a wider crop than the old 147px v6 radius.
BOARDS = {
    "creeper": "03-creeper",
    "ender_dragon": "04-ender-dragon",
    "wither": "05-wither",
    "elder_guardian": "06-elder-guardian",
    "bee": "08-bee",
    "blaze": "09-blaze",
    "cave_spider": "10-cave-spider",
    "charged_creeper": "11-charged-creeper",
    "chicken_jockey": "12-chicken-jockey",
    "ghast": "15-ghast",
    "guardian": "16-guardian",
    "killer_rabbit": "18-killer-rabbit",
    "magma_cube": "19-magma-cube",
    "panda": "21-panda",
    "phantom": "22-phantom",
    "ravager": "25-ravager",
    "silverfish": "26-silverfish",
    "slime": "28-slime",
    "spider": "29-spider",
}

# Pins identify the original archived bytes, so neither --check nor an author
# run silently accepts a revised/corrupted reference as the approved source.
SOURCE_SHA256 = {
    "creeper": "54f27bdec35b233093d3c43a6a2aaa75cb08de2fdcd230d49840d75b18912418",
    "ender_dragon": "ea7174d81f8037e696dcecc467b4c59225a9f5db4474137ef171cd644f602c1d",
    "wither": "3b278da0554f96983f17a34ea9b049fce2ff86dd1d01c03030c159e2cd923ab5",
    "elder_guardian": "074bd8e5fcbc786c2246375f859e44a7021e520e01ef55c4ebf10d530293813e",
    "bee": "7c2046fed16c5f0161882d09b362d8c4a631b98a707fa04e5a52e33ff95dc59d",
    "blaze": "94f35990827cf467a0a7bd722acead4c15f46ccacbc4696796b4b190012b52f3",
    "cave_spider": "5f6d548506dddcac843c2256769f7b99ebe6dd42cdb0470562d7665f287bd9ce",
    "charged_creeper": "65f27b4afcfffcf449eb57fc750eb661353adc806df5861ed2b5cc5f25dfa0a1",
    "chicken_jockey": "ef52aa41b2ba2eaf7732cd5030fe20e6bc956429137be2846e5bdeaf96911944",
    "ghast": "c215fbaff4064a70291762565d33748aae634eb4b8b78fbe2eb45d0ea1c9f3fd",
    "guardian": "a93d13cf9f886477c8d0ee9e167e2f0d8bd9a42d5ed560d74a428e740e8e657a",
    "killer_rabbit": "696cadcfc1d60137024b7756e719d80ea87cfed7e4b40cde189d278156ea283c",
    "magma_cube": "d5060700ffbbacb2f5bf0ec7f771d69ad5c37fca214516567ea148e0516333e2",
    "panda": "03ab0b1928ed46ba54e7e5f949c87e0f2b53ef42209c6837c3a74fd082e9f934",
    "phantom": "9f55f903021f6f0a3787c2d3619fccef97e0eaf6187a7c639f46c01632a2c64f",
    "ravager": "cd8de315c4e99c1132ea1ba5e9b5c1eb6377ee18e977fe15b0b3ca8cf183dfe9",
    "silverfish": "eba6e675fe119ef7009b2ccfaf92e17154557d7c40c89f984f79f66551bd56cb",
    "slime": "74ed85c8ffad6b9979edc1d9f6ead5cfd82dde9b6cbbefb84777c9ff54ff074a",
    "spider": "574ff8c838e0d50e9c49d7b19f9f14bd28e057613bd81c520ff0790496637bef",
}

GRID_SKILLS = {}
for _, (hero, skills) in V6_BOARDS.items():
    if hero in BOARDS and hero not in GRID_SKILLS:
        GRID_SKILLS[hero] = tuple(skill for skill in skills if skill)[:5]
# Dragon's new six cells are passive,Q1,Q2,W(both forms),E,R.  The approved
# wither board has a shared E1/E2 cell, not the former seven-cell arrangement.
GRID_SKILLS["ender_dragon"] = ("crystal", "breath", "landed_jaws", "sweep", "glide", "cloud")
GRID_SKILLS["wither"] = ("armor", "skull", "chorus_skull", "brand", "ward", "storm")
SHARED_CELL = {"ender_dragon": {"seam": "sweep"}, "wither": {"chorus_break": "ward"}}


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def relative(path):
    return path.relative_to(REPOSITORY).as_posix()


def encoded_json(value):
    return (json.dumps(value, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def cells(hero):
    count = len(GRID_SKILLS[hero])
    return [(x, 189) for x in THREE] + [(x, 529) for x in (THREE if count == 6 else TWO)]


def resolved_textures(model, visited=None):
    """Read existing GUI models without rewriting their ownership or aliases."""
    visited = set() if visited is None else visited
    if model in visited or not model.startswith("mobarena:"):
        return []
    visited.add(model)
    path = ASSETS / "models" / (model.removeprefix("mobarena:") + ".json")
    if not path.is_file():
        raise ValueError(f"Missing referenced skill model: {model}")
    data = json.loads(path.read_text(encoding="utf-8"))
    textures = [value for value in data.get("textures", {}).values()
                if isinstance(value, str) and value.startswith("mobarena:item/skill/")]
    if textures:
        return sorted(set(textures))
    return resolved_textures(data.get("parent", ""), visited)


def build():
    """Return deterministic PNG/report bytes; this function performs no writes."""
    roster = json.loads(CATALOG.read_text(encoding="utf-8"))["professions"]
    if len(BOARDS) != 19 or set(BOARDS) != set(SOURCE_SHA256) or set(BOARDS) != set(GRID_SKILLS):
        raise ValueError("The v7 monster icon author must cover exactly nineteen approved boards")
    outputs, manifest, sources, records = {}, [], [], []
    for hero, board in BOARDS.items():
        source = SHEETS / f"{board}-monster-icons.jpg"
        raw = source.read_bytes()
        digest = sha256(raw)
        if digest != SOURCE_SHA256[hero]:
            raise ValueError(f"Original v7 reference SHA mismatch: {source.name}")
        definition = roster[hero]
        skills = definition["skills"]
        grid = GRID_SKILLS[hero]
        if not set(grid) <= set(skills):
            raise ValueError(f"Stale v7 slot mapping: {hero}")
        sources.append({"hero": hero, "path": relative(source), "sha256": digest,
                        "size": [1280, 720], "cells": len(grid), "originalUnmodified": True})
        pictures = {}
        with Image.open(BytesIO(raw)) as sheet:
            if sheet.size != (1280, 720) or sheet.mode != "RGB":
                raise ValueError(f"Unexpected original board format: {source.name}")
            for index, (base_skill, (x, y)) in enumerate(zip(grid, cells(hero), strict=True)):
                crop = (x - RADIUS, y - RADIUS, x + RADIUS, y + RADIUS)
                if min(crop) < 0 or crop[2] > sheet.width or crop[3] > sheet.height:
                    raise ValueError(f"Out-of-source crop: {hero}/{base_skill}")
                picture = sheet.crop(crop).resize((SIZE, SIZE), Image.Resampling.LANCZOS)
                stream = BytesIO()
                picture.save(stream, format="PNG")
                pictures[base_skill] = stream.getvalue()
                manifest.append({"hero": hero, "cell": index, "baseSkill": base_skill,
                                 "source": relative(source), "sourceSHA256": digest,
                                 "cropLTRB": list(crop), "cropSize": [2 * RADIUS, 2 * RADIUS],
                                 "outputSize": [SIZE, SIZE], "resampling": "LANCZOS downsample only",
                                 "frame": "complete riveted frame with margin; no board text"})
        passive = definition["passiveId"]
        if passive not in grid:
            raise ValueError(f"Missing monster passive crop: {hero}/{passive}")
        for skill, data in skills.items():
            if skill in pictures:
                base_skill, reason = skill, "dedicated approved source cell"
            elif skill in SHARED_CELL.get(hero, {}):
                base_skill, reason = SHARED_CELL[hero][skill], "approved source cell shared by same-slot forms"
            elif int(data.get("slot", 0)) == 0:
                base_skill, reason = passive, "internal passive proc shares its hero passive source cell"
            else:
                raise ValueError(f"Missing explicit skill/form crop: {hero}/{skill}")
            path = TEXTURES / hero / f"{skill}.png"
            png = pictures[base_skill]
            outputs[path] = png
            selector = ASSETS / "items/skill_icon" / hero / f"{skill}.json"
            runtime_textures = []
            if selector.is_file():
                item = json.loads(selector.read_text(encoding="utf-8"))
                node = item.get("model", {})
                if not isinstance(node, dict) or not isinstance(node.get("model"), str):
                    raise ValueError(f"Unsupported existing skill selector: {hero}/{skill}")
                runtime_textures = resolved_textures(node["model"])
                if not runtime_textures:
                    raise ValueError(f"No existing flat skill texture: {hero}/{skill}")
            elif skill in grid or int(data.get("slot", 0)) > 0:
                raise ValueError(f"Displayed skill lacks an existing selector: {hero}/{skill}")
            records.append({"hero": hero, "skill": skill, "slot": data.get("slot"),
                            "trigger": data.get("trigger", "cast"), "hidden": data.get("hidden", False),
                            "baseSkill": base_skill, "mapping": reason,
                            "output": relative(path), "outputSHA256": sha256(png),
                            "sourceCell": grid.index(base_skill), "outputSize": [SIZE, SIZE],
                            "existingSelector": relative(selector) if selector.is_file() else None,
                            "selectorPolicy": "existing selector retained" if selector.is_file()
                                              else "internal proc PNG authored; no new GUI model",
                            "existingRuntimeTextures": runtime_textures})
    # Check closure against the PNGs this author actually produces.  Historical
    # cross-hero aliases (charged anger -> creeper fuse) are recorded, not edited.
    prefix = "mobarena:item/skill/"
    for record in records:
        for texture in record["existingRuntimeTextures"]:
            target = TEXTURES / (texture.removeprefix(prefix) + ".png")
            if target not in outputs:
                raise ValueError(f"Runtime skill reference leaves v7 monster PNG set: {texture}")
    report = {
        "version": 1, "author": "fullmod/art/v7_monster_skill_icons.py",
        "contract": "Original v7 monster skill-icon crops; flat PNGs only; no item-model rewrites",
        "verification": "Source SHA, crop geometry, complete catalog IDs and existing selector closure; not in-game",
        "authorOrder": "Run after v6_skill_icons.py; run --check after any historical art regeneration",
        "outputSize": [SIZE, SIZE], "sourceBoardCount": len(sources),
        "sourceCellCount": len(manifest), "outputCount": len(records),
        "sourceSHA256": {row["path"]: row["sha256"] for row in sources},
        "sources": sources, "sourceCropManifest": manifest, "icons": records,
    }
    outputs[REPORT] = encoded_json(report)
    return outputs, report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Read-only comparison of the shipped PNG files")
    args = parser.parse_args()
    outputs, report = build()
    for path, data in outputs.items():
        if args.check:
            if path != REPORT and (not path.is_file() or path.read_bytes() != data):
                raise ValueError(f"Missing or stale v7 monster icon artifact: {relative(path)}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    print(f"Verified {report['outputCount']} skill/passive/form PNGs, "
          f"{report['sourceCellCount']} original crops and {report['sourceBoardCount']} pinned v7 boards.")


if __name__ == "__main__":
    main()
