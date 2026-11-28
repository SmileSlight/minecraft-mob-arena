"""Author the four horizontally clippable rows used by LivingHealthBars."""
from pathlib import Path

from PIL import Image, ImageDraw


def atlas():
    image = Image.new("RGB", (128, 64))
    draw = ImageDraw.Draw(image)
    for row, (highlight, shadow) in enumerate((
        ((131, 238, 111), (56, 161, 64)),
        ((98, 202, 255), (36, 126, 199)),
        ((252, 103, 75), (193, 51, 42)),
        ((13, 16, 18), (6, 9, 12)),
    )):
        y = 16 * row
        draw.rectangle((0, y, 127, y + 15), fill=(65, 73, 78))
        draw.rectangle((1, y + 1, 126, y + 14), fill=(5, 7, 9))
        for line in range(12):
            color = tuple(round(a + (b - a) * line / 11) for a, b in zip(highlight, shadow))
            draw.line((2, y + 2 + line, 125, y + 2 + line), fill=color)
        if row == 3:
            continue
        for tick in range(1, 20):
            x = 2 + round(tick * 124 / 20)
            bottom = 11 if tick % 5 == 0 else 7
            draw.line((x, y + 2, x, y + bottom), fill=(24, 31, 35))
    return image


if __name__ == "__main__":
    destination = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena/textures/gui/overhead_health.png"
    atlas().save(destination)
