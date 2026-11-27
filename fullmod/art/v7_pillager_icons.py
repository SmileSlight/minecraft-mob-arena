#!/usr/bin/env python3
"""Extract the six Pillager icons from the project's archived concept board."""

import argparse
from io import BytesIO
from pathlib import Path

from PIL import Image


FULLMOD = Path(__file__).resolve().parents[1]
SHEET = FULLMOD.parent / "docs/art-concepts/skill-icons/34-pillager-icons.jpg"
TEXTURES = FULLMOD / "src/main/resources/assets/mobarena/textures/item/skill/pillager"
SKILLS = ("magazine", "powder_bolt", "smokescreen", "quick_slide", "curtain_salvo", "finale_round")


def build():
    with Image.open(SHEET) as sheet:
        if sheet.size != (1280, 720):
            raise ValueError(f"Unexpected Pillager icon board dimensions: {sheet.size}")
        centers = [(x, y) for y in (188, 528) for x in (274, 639, 1004)]
        for skill, (x, y) in zip(SKILLS, centers, strict=True):
            radius = 154
            icon = sheet.crop((x - radius, y - radius, x + radius, y + radius))
            pixels = BytesIO()
            icon.resize((128, 128), Image.Resampling.LANCZOS).save(pixels, format="PNG")
            yield TEXTURES / f"{skill}.png", pixels.getvalue()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    for path, data in build():
        if args.check:
            if not path.exists() or path.read_bytes() != data:
                raise ValueError(f"Stale or missing Pillager icon: {path.name}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    print(f"Verified {len(SKILLS)} Pillager icons from {SHEET.name}.")


if __name__ == "__main__":
    main()
