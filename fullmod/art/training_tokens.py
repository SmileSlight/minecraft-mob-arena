"""Render inventory controls in the framed palette of the hero hotbar."""
import json
from pathlib import Path

from PIL import Image, ImageDraw


ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena"


def draw_token(name, bright, shadow):
    image = Image.new("RGBA", (24, 24))
    draw = ImageDraw.Draw(image)
    draw.polygon([(5, 0), (18, 0), (23, 5), (23, 18), (18, 23),
                  (5, 23), (0, 18), (0, 5)], fill="#372f27", outline="#a98e60", width=1)
    draw.rounded_rectangle((2, 2, 21, 21), radius=3, fill="#172326", outline=shadow)
    if name.startswith("auto_aim_"):
        draw.ellipse((5, 5, 18, 18), outline=bright, width=2)
        for x1, y1, x2, y2 in [(11, 3, 12, 7), (11, 16, 12, 20), (3, 11, 7, 12), (16, 11, 20, 12)]:
            draw.rectangle((x1, y1, x2, y2), fill=bright)
        if name == "auto_aim_on":
            draw.polygon([(12, 8), (15, 12), (12, 15), (8, 12)], fill="#fff0be")
        else:
            draw.line((6, 17, 17, 6), fill=shadow, width=2)
    elif name == "cooldown_normal":
        draw.line([(6, 6), (17, 6), (13, 11), (13, 12), (17, 17), (6, 17),
                   (10, 12), (10, 11), (6, 6)], fill=bright, width=2)
        draw.line((9, 8, 14, 8), fill=shadow)
        draw.line((9, 15, 14, 15), fill=bright)
    elif name == "cooldown_free":
        draw.line([(3, 12), (5, 9), (8, 9), (15, 15), (18, 15), (20, 12),
                   (18, 9), (15, 9), (8, 15), (5, 15), (3, 12)], fill=bright, width=2)
    elif name == "level_max":
        draw.polygon([(5, 10), (9, 12), (12, 5), (15, 12), (19, 9),
                      (17, 16), (7, 16)], fill=bright)
        draw.line((7, 18, 17, 18), fill=bright, width=2)
    else:
        draw.line([(5, 8), (5, 14), (7, 16), (10, 16), (12, 14), (12, 8),
                   (10, 6), (7, 6), (5, 8)], fill=bright, width=2)
        draw.line((16, 7, 16, 15), fill=bright, width=2)
        draw.polygon([(13, 13), (20, 13), (16, 18)], fill=bright)
    return image


def write_json(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes((json.dumps(content, indent=2) + "\n").encode("utf-8"))


if __name__ == "__main__":
    for name, bright, shadow in [
        ("cooldown_normal", "#edce86", "#8a7550"), ("cooldown_free", "#9ce5d6", "#446d70"),
        ("level_max", "#ffe395", "#a17f45"), ("level_zero", "#b4d7f4", "#59738b"),
        ("auto_aim_off", "#9aa4a0", "#5d6865"), ("auto_aim_on", "#80dac0", "#3f7367"),
    ]:
        group = "controls" if name.startswith("auto_aim_") else "training"
        ref = f"mobarena:item/{group}/{name}"
        texture = ASSETS / f"textures/item/{group}/{name}.png"
        texture.parent.mkdir(parents=True, exist_ok=True)
        draw_token(name, bright, shadow).save(texture)
        write_json(ASSETS / f"models/item/{group}/{name}.json",
                   {"parent": "minecraft:item/generated", "textures": {"layer0": ref}})
        write_json(ASSETS / f"items/{group}/{name}.json",
                   {"hand_animation_on_swap": False, "model": {"type": "minecraft:model", "model": ref}})
