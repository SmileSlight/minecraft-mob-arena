"""Paint the material atlas for each native humanoid costume."""

import argparse
import hashlib
from io import BytesIO
import json
from pathlib import Path
import random

from PIL import Image, ImageColor


FULLMOD = Path(__file__).resolve().parents[1]
ASSETS = FULLMOD / "src/main/resources/assets/mobarena"
CATALOG = FULLMOD / "src/main/resources/data/mobarena/mobarena/catalog/default.json"
TILE_WIDTH, TILE_HEIGHT = 48, 24


def atlas(palette):
    image = Image.new("RGB", (4 * TILE_WIDTH, 2 * TILE_HEIGHT))
    seed = int.from_bytes(hashlib.sha256("".join(palette).encode("ascii")).digest()[:4], "big")
    rng = random.Random(seed)
    for material, code in enumerate(palette):
        rgb = ImageColor.getrgb("#" + code)
        left = material % 4 * TILE_WIDTH
        top = material // 4 * TILE_HEIGHT
        # Broad clusters under a fine low-contrast grain, with brighter fault lines on plate and trim.
        clusters = [[rng.randrange(-8, 9) for _ in range(TILE_WIDTH // 4)] for _ in range(TILE_HEIGHT // 4)]
        for y in range(TILE_HEIGHT):
            for x in range(TILE_WIDTH):
                grain = clusters[y // 4][x // 4] + rng.randrange(-2, 3)
                if material in (1, 2) and (x + y * 3) % 23 == 0:
                    grain += 8
                if material in (3, 5):
                    grain //= 2
                image.putpixel((left + x, top + y), tuple(max(0, min(255, c + grain)) for c in rgb))
    stream = BytesIO()
    image.save(stream, "PNG")
    return stream.getvalue()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    designs = json.loads((ASSETS / "humanoid_costumes.json").read_text(encoding="utf-8"))
    roster = json.loads(CATALOG.read_text(encoding="utf-8"))["professions"]
    if set(designs) != set(roster) | {"ender_dragon_grounded"}:
        raise ValueError("Costume designs must cover the complete roster and the grounded dragon")
    output = ASSETS / "textures/entity/costume"
    if not args.check:
        output.mkdir(parents=True, exist_ok=True)
    for style, design in designs.items():
        if len(design["palette"]) != 8:
            raise ValueError(f"{style} requires exactly eight material tiles")
        path = output / (style + ".png")
        texture = atlas(design["palette"])
        if args.check:
            if not path.is_file() or path.read_bytes() != texture:
                raise ValueError(f"Costume atlas is missing or stale: {path}")
        else:
            path.write_bytes(texture)
    print(f"{len(roster)} heroes and {len(designs)} costume atlases verified")


if __name__ == "__main__":
    main()
