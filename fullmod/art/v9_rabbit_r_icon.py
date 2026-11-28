#!/usr/bin/env python3
"""Author only Rabbit R's v9 flat icon from the supplied jaw/slash artwork.

Default is in-memory. --write updates exactly the grove PNG; --preview writes
only target/ review artifacts. No whole-roster artwork or digest operation.
Run after any legacy Rabbit board-crop author that also writes this texture.
"""

import argparse
from io import BytesIO
import json
from pathlib import Path

from PIL import Image


ROOT = Path(__file__).resolve().parents[1]
REPOSITORY = ROOT.parent
IMAGES = (REPOSITORY / 'docs/design-bundles/v8/mobarena-v8-handoff-package'
          / 'images/v7-monsters-19')
FRAME_SOURCE = IMAGES / 'skill-icons/18-killer-rabbit-monster-icons.jpg'
GLYPH_SOURCE = IMAGES / 'skill-vfx/18-killer-rabbit-monster-vfx.jpg'
OUTPUT = ROOT / 'src/main/resources/assets/mobarena/textures/item/skill/killer_rabbit/grove.png'
FRAME_BOX = (656, 363, 988, 695)
GLYPH_BOX = (160, 20, 496, 356)
INNER_BOX = (40, 40, 292, 292)


def build():
    """Return the one PNG and source/crop report without writing anything."""
    with Image.open(FRAME_SOURCE) as source:
        if source.size != (1280, 720) or source.mode != 'RGB':
            raise ValueError('Unexpected Rabbit icon board format')
        frame = source.crop(FRAME_BOX)
    with Image.open(GLYPH_SOURCE) as source:
        if source.size != (1280, 720) or source.mode != 'RGB':
            raise ValueError('Unexpected Rabbit VFX board format')
        glyph = source.crop(GLYPH_BOX)
    # Replace every old inner pixel, including the golden shield. The original
    # R border/corner gems remain. The W bite icon is neither read nor copied.
    size = (INNER_BOX[2] - INNER_BOX[0], INNER_BOX[3] - INNER_BOX[1])
    frame.paste(glyph.resize(size, Image.Resampling.LANCZOS), INNER_BOX[:2])
    icon = frame.resize((256, 256), Image.Resampling.LANCZOS)
    buffer = BytesIO()
    icon.save(buffer, format='PNG')
    report = {'kind': 'SOURCE_ART_CROP_NOT_IN_GAME', 'hero': 'killer_rabbit', 'skill': 'grove',
              'slot': 4, 'frameSource': FRAME_SOURCE.relative_to(REPOSITORY).as_posix(),
              'glyphSource': GLYPH_SOURCE.relative_to(REPOSITORY).as_posix(),
              'frameCropLTRB': list(FRAME_BOX), 'glyphCropLTRB': list(GLYPH_BOX),
              'replaceInnerLTRB': list(INNER_BOX), 'outputSize': [256, 256],
              'output': OUTPUT.relative_to(REPOSITORY).as_posix(),
              'glyph': 'Open rabbit jaw with red-white execution slash; no shield; distinct from W',
              'resampling': 'LANCZOS, original square aspect preserved',
              'productionPngCount': 1, 'hashChecksPerformed': False}
    return buffer.getvalue(), report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--write', action='store_true')
    parser.add_argument('--preview', type=Path, help='Optional review directory under target/')
    args = parser.parse_args()
    png, report = build()
    if args.preview:
        target = (REPOSITORY / 'target').resolve()
        directory = args.preview.resolve()
        if not directory.is_relative_to(target):
            parser.error('--preview must remain under this repository target/')
        directory.mkdir(parents=True, exist_ok=True)
        (directory / 'rabbit-r-after.png').write_bytes(png)
        (directory / 'rabbit-r-crop.json').write_text(
            json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    if args.write:
        OUTPUT.write_bytes(png)
    print('Rabbit R: one PNG ' + ('written' if args.write else 'built in memory') + '; no other icons generated')


if __name__ == '__main__':
    main()
