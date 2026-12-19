#!/usr/bin/env python3
"""Crop the five supplied v8 skill-icon boards into 256px flat GUI sprites.

The five cells on each inspected board are passive/Q/W/E/R. Catalog IDs and
slots decide aliases; removed records are not generated. This author touches
only skill textures and their flat skill_icon GUI models/selectors. It never
authors a kit/held-item model, a 3D skill model, or a source-image digest.
"""

import argparse
from io import BytesIO
import json
from pathlib import Path

from PIL import Image, ImageColor, ImageDraw

from status_icons import V8_DESIGNS, draw_sprite


FULLMOD = Path(__file__).resolve().parents[1]
REPOSITORY = FULLMOD.parent
ASSETS = FULLMOD / "src/main/resources/assets/mobarena"
CATALOG = FULLMOD / "src/main/resources/data/mobarena/mobarena/catalog/default.json"
SHEETS = (REPOSITORY / "docs/design-bundles/v8/mobarena-v8-handoff-package"
          / "images/v8-skill-rework")
REPORT = REPOSITORY / "target/art/v8_skill_icons_report.json"
SIZE = 256
# These encompass all four corner gems and the complete ornamental frame,
# including the slightly wider Chicken/Guardian frames. No sheet labels occur.
CENTERS = ((276, 189), (640, 189), (1004, 189), (458, 529), (822, 529))
RADIUS = 166
BOARDS = {
    "chicken_jockey": ("12-chicken-jockey-v8-icons.jpg",
                       ("frenzy", "lunge", "rend", "ironhide", "carrion")),
    "guardian": ("16-guardian-v8-icons.jpg",
                 ("quill", "thread", "flick", "scale", "prism")),
    # Stable slots take precedence over dictionary order: scabbard is W,
    # sidestep is E, despite the legacy definition's opposite insertion order.
    "skeleton_horse_rider": ("27-skeleton-horse-rider-v8-icons.jpg",
                             ("soot", "edge", "scabbard", "sidestep", "sentence")),
    "spider_jockey": ("30-spider-jockey-v8-icons.jpg",
                      ("notch", "shaft", "shove", "draw", "palisade")),
    "stray": ("31-stray-v8-icons.jpg",
              ("rime", "fletch", "iceblind", "snowshoe", "thaw")),
}


def _json(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def _relative(path):
    return path.relative_to(REPOSITORY).as_posix()


def _asset(key):
    return key.replace(":", "/")


def _cell_for(skill_id, skill, primary):
    if skill_id in primary:
        cell = primary.index(skill_id)
        if int(skill.get("slot", 0)) != cell:
            raise ValueError(f"Stable v8 skill changed slot: {skill_id}")
        return cell, "dedicated passive/Q/W/E/R board cell"
    slot = int(skill.get("slot", 0))
    if not 0 <= slot <= 4:
        raise ValueError(f"Unmapped v8 icon slot: {skill_id}/{slot}")
    if slot:
        return slot, "same-slot variant shares its primary skill cell"
    return 0, "internal automatic record shares its passive cell"


def build(catalog=None):
    """Return PNG/flat GUI JSON/report bytes without writing any artifacts.

    Pass the newly authored catalog directly when composing author outputs;
    otherwise this reads the current generated catalog. All sprites derive
    from supplied board pixels through crop and downsample only.
    """
    if catalog is None:
        catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    roster = catalog["professions"]
    outputs, sources, crops, icons = {}, [], [], []
    for hero, (filename, primary) in BOARDS.items():
        if hero not in catalog['professions']:
            continue
        skills = roster[hero]["skills"]
        if not set(primary) <= set(skills):
            raise ValueError(f"Missing v8 stable primary icon IDs: {hero}")
        if roster[hero].get("passiveId") != primary[0]:
            raise ValueError(f"Unmapped v8 passive: {hero}")
        source = SHEETS / filename
        pictures = []
        with Image.open(source) as sheet:
            if sheet.size != (1280, 720) or sheet.mode != "RGB":
                raise ValueError(f"Unexpected approved v8 icon board format: {source}")
            for cell, (x, y) in enumerate(CENTERS):
                box = (x - RADIUS, y - RADIUS, x + RADIUS, y + RADIUS)
                if min(box) < 0 or box[2] > sheet.width or box[3] > sheet.height:
                    raise ValueError(f"Out-of-board v8 crop: {hero}/{cell}")
                picture = sheet.crop(box).resize((SIZE, SIZE), Image.Resampling.LANCZOS)
                stream = BytesIO()
                picture.save(stream, format="PNG")
                pictures.append(stream.getvalue())
                crops.append({"hero": hero, "cell": cell, "slot": cell,
                              "primarySkill": primary[cell], "source": _relative(source),
                              "cropLTRB": list(box), "outputSize": [SIZE, SIZE],
                              "resampling": "LANCZOS downsample only",
                              "frame": "complete frame and four corner gems"})
        sources.append({"hero": hero, "path": _relative(source), "size": [1280, 720],
                        "cellCount": 5, "sourceUnmodified": True})
        for skill_id, skill in skills.items():
            cell, reason = _cell_for(skill_id, skill, primary)
            suffix = f"{_asset(hero)}/{_asset(skill_id)}"
            texture = f"mobarena:item/skill/{suffix}"
            png_path = ASSETS / "textures/item/skill" / (suffix + ".png")
            model_path = ASSETS / "models/item/skill" / (suffix + ".json")
            selector_path = ASSETS / "items/skill_icon" / (suffix + ".json")
            outputs[png_path] = pictures[cell]
            # A dedicated GUI model prevents inherited legacy cross-hero
            # aliases from bypassing the newly cropped source cell. Held kit
            # routing stays under its existing separate author and namespace.
            outputs[model_path] = _json({"parent": "minecraft:item/generated",
                                         "textures": {"layer0": texture}})
            outputs[selector_path] = _json({"hand_animation_on_swap": False,
                "model": {"type": "minecraft:model", "model": texture}})
            icons.append({"hero": hero, "skill": skill_id, "slot": skill.get("slot", 0),
                          "trigger": skill.get("trigger", "cast"), "sourceCell": cell,
                          "baseSkill": primary[cell], "mapping": reason,
                          "output": _relative(png_path), "model": _relative(model_path),
                          "selector": _relative(selector_path)})
    status_icons = []
    new_statuses = {key for key in catalog["buffs"] if "_v8" in key}
    if new_statuses - set(V8_DESIGNS):
        raise ValueError(f"Unmapped new v8 status glyphs: {new_statuses - set(V8_DESIGNS)}")
    seen_status_pixels = set()
    for key, design in V8_DESIGNS.items():
        if key not in catalog["buffs"]:
            continue
        rule = catalog["buffs"][key]
        sprite = draw_sprite(design, ImageColor.getrgb(rule["color"]))
        if sprite.tobytes() in seen_status_pixels:
            raise ValueError(f"Duplicate new v8 status glyph: {key}")
        seen_status_pixels.add(sprite.tobytes())
        stream = BytesIO()
        sprite.save(stream, format="PNG")
        path = ASSETS / "textures/gui/sprites/status" / (key + ".png")
        outputs[path] = stream.getvalue()
        status_icons.append({"status": key, "name": rule["name"], "glyph": design,
                             "output": _relative(path), "outputSize": [20, 20]})
    report = {"version": 1, "author": "fullmod/art/v8_skill_icons.py",
              "contract": "Original v8 crops; 256px flat GUI sprites; held kit routing untouched",
              "verification": "Inspected source boards, crop geometry and catalog slot mapping; not in-game",
              "authorOrder": "After legacy v6/v7 skill icon authors and after the v8 catalog",
              "outputSize": [SIZE, SIZE], "sourceBoardCount": len(sources),
              "sourceCellCount": len(crops), "iconCount": len(icons),
              "sources": sources, "crops": crops, "icons": icons,
              "newStatusIconCount": len(status_icons), "newStatusIcons": status_icons}
    outputs[REPORT] = _json(report)
    return outputs, report


def preview(directory, outputs, report):
    """Write only a target/ review tree, with a labeled contact sheet."""
    directory = Path(directory).resolve()
    target = (REPOSITORY / "target").resolve()
    if directory != target and target not in directory.parents:
        raise ValueError("Preview output must stay under this repository's target directory")
    directory.mkdir(parents=True, exist_ok=True)
    for path, data in outputs.items():
        if path == REPORT:
            continue
        dest = directory / path.relative_to(REPOSITORY)
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)
    margin, label = 12, 28
    contact = Image.new("RGB", (5 * (SIZE + margin) + margin,
                                5 * (SIZE + label + margin) + margin), "#111820")
    draw = ImageDraw.Draw(contact)
    for row, (hero, (_, primary)) in enumerate(BOARDS.items()):
        for col, skill_id in enumerate(primary):
            path = ASSETS / "textures/item/skill" / hero / (skill_id + ".png")
            with Image.open(BytesIO(outputs[path])) as picture:
                x = margin + col * (SIZE + margin)
                y = margin + row * (SIZE + label + margin)
                contact.paste(picture, (x, y))
                draw.text((x, y + SIZE + 3), f"{hero}/{skill_id}", fill="#E5EEF6")
    draw.text((margin, contact.height - margin), "SOURCE CROPS / NOT IN-GAME", fill="#E5EEF6", anchor="ls")
    contact.save(directory / "contact-sheet.png")
    statuses = report["newStatusIcons"]
    if statuses:
        status_contact = Image.new("RGB", (1000, ((len(statuses) + 2) // 3) * 100 + 16), "#111820")
        status_draw = ImageDraw.Draw(status_contact)
        for index, status in enumerate(statuses):
            x, y = 12 + (index % 3) * 332, 12 + (index // 3) * 100
            path = REPOSITORY / status["output"]
            with Image.open(BytesIO(outputs[path])) as sprite:
                status_contact.paste(sprite.resize((60, 60), Image.Resampling.NEAREST), (x, y))
            key = status["status"]
            # Wrap long stable IDs in this review-only contact sheet.
            status_draw.text((x + 68, y + 4), key[:30], fill="#E5EEF6")
            status_draw.text((x + 68, y + 20), key[30:], fill="#E5EEF6")
            status_draw.text((x + 68, y + 40), status["glyph"], fill="#B9C8D8")
        status_contact.save(directory / "new-status-contact-sheet.png")
    (directory / "crop-report.json").write_bytes(_json(report))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--catalog", type=Path, default=CATALOG)
    parser.add_argument("--preview-dir", type=Path,
                        help="Write a review tree under target/ instead of production outputs")
    args = parser.parse_args()
    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    outputs, report = build(catalog)
    if args.preview_dir:
        preview(args.preview_dir, outputs, report)
    else:
        for path, data in outputs.items():
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    print(f"Authored {report['iconCount']} flat GUI icons from {report['sourceCellCount']} cells on {report['sourceBoardCount']} boards, "
          f"plus {report['newStatusIconCount']} new status glyphs.")


if __name__ == "__main__":
    main()
