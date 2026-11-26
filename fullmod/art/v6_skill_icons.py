#!/usr/bin/env python3
"""Extract square game sprites from the supplied v6 design boards."""

import argparse
from io import BytesIO
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SHEETS = ROOT.parent / "docs/art-concepts/skill-icons"
TEXTURES = ROOT / "src/main/resources/assets/mobarena/textures/item/skill"
THREE = (276, 640, 1004)
TWO = (458, 822)
FOUR = (190, 490, 790, 1090)
BOARDS = {
    "01-skeleton": ("skeleton", ("notch", "shaft", "shove", "draw", "palisade", "kill_return")),
    "02-zombie": ("zombie", ("frenzy", "lunge", "rend", "ironhide", "carrion")),
    "03-creeper": ("creeper", ("fuse", "spark", "leap", "defuse", "overload", None, None, "detonation_refund")),
    "04a-ender-dragon-soaring": ("ender_dragon", ("crystal", "breath", "sweep", "glide", "cloud")),
    "04b-ender-dragon-grounded": ("ender_dragon", (None, "landed_jaws", "seam", None, None)),
    "18-killer-rabbit": ("killer_rabbit", ("belly", "roll", "nap", "sneeze", "grove")),
    "27-skeleton-horse-rider": ("skeleton_horse_rider", ("soot", "edge", "scabbard", "sidestep", "sentence")),
    "30-spider-jockey": ("spider_jockey", ("notch", "shaft", "shove", "draw", "palisade")),
}
CONCEPT_SPRITES = {(hero, skill) for hero, skills in BOARDS.values() for skill in skills if skill}


def build():
    from PIL import Image

    for board, (hero, skills) in BOARDS.items():
        with Image.open(SHEETS / (board + "-icons.jpg")) as sheet:
            if sheet.size != (1280, 720):
                raise ValueError(f"Unexpected icon board dimensions: {board}")
            if len(skills) == 8:
                cells = [(x, y) for y in (198, 518) for x in FOUR]
                radius = 128
            else:
                cells = [(x, 189) for x in THREE] + [(x, 529) for x in (THREE if len(skills) == 6 else TWO)]
                radius = 147
            for skill, (x, y) in zip(skills, cells, strict=True):
                if skill is None:
                    continue
                # Include the decorative frame and keep the square icon independent of the board.
                picture = sheet.crop((x - radius, y - radius, x + radius, y + radius)).resize((32, 32), Image.Resampling.LANCZOS)
                data = BytesIO()
                picture.save(data, format="PNG")
                yield TEXTURES / hero / (skill + ".png"), data.getvalue()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    count = 0
    for path, data in build():
        if args.check:
            if not path.exists() or path.read_bytes() != data:
                raise ValueError(f"Stale or missing skill sprite: {path.name}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
        count += 1
    print(f"Validated {count} standalone v6 skill sprites from {len(BOARDS)} design boards.")


if __name__ == "__main__":
    main()
