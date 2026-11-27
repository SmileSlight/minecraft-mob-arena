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
GRID = (360, 640, 920)
SIZE = 128
BOARDS = {
    "01-skeleton": ("skeleton", ("notch", "shaft", "shove", "draw", "palisade", "kill_return")),
    "02-zombie": ("zombie", ("frenzy", "lunge", "rend", "ironhide", "carrion")),
    "03-creeper": ("creeper", ("fuse", "spark", "leap", "defuse", "overload", None, None, "detonation_refund")),
    "04a-ender-dragon-soaring": ("ender_dragon", ("crystal", "breath", "sweep", "glide", "cloud")),
    "04b-ender-dragon-grounded": ("ender_dragon", (None, "landed_jaws", "seam", None, None)),
    "05-wither": ("wither", ("armor", "skull", "chorus_skull", "brand", "ward", "chorus_break", "storm")),
    "06-elder-guardian": ("elder_guardian", ("spines", "ray", "reef", "warding_tide", "sanctum", None)),
    "07-warden": ("warden", ("vibration", "tap", "listen", "pursue", "sonic")),
    "08-bee": ("bee", ("nectar", "dust", "wingbeat", "flower", "sting")),
    "09-blaze": ("blaze", ("cage", "salvo", "updraft", "stoke", "furnace")),
    "10-cave-spider": ("cave_spider", ("poison", "pinch", "burrow", "sac", "mine")),
    "11-charged-creeper": ("charged_creeper", ("fuse", "spark", "leap", "defuse", "overload")),
    "12-chicken-jockey": ("chicken_jockey", ("frenzy", "lunge", "rend", "ironhide", "carrion")),
    "13-drowned": ("drowned", ("shoal", "tines", "riptide", "shore", "surge")),
    "14-enderman": ("enderman", ("gaze", "ambush", "frenzy_step", "borrow", "hurl", "afterimage", "return_image", "court", None)),
    "15-ghast": ("ghast", ("return_to_sender", "tear", "feint", "updraft", "salvo", None)),
    "16-guardian": ("guardian", ("quill", "thread", "flick", "scale", "prism")),
    "17-iron-golem": ("iron_golem", ("cracks", "uppercut", "poppy", "repair", "watch")),
    "18-killer-rabbit": ("killer_rabbit", ("belly", "roll", "nap", "sneeze", "grove")),
    "19-magma-cube": ("magma_cube", ("hearth", "splash", "spring", "vent", "caldera")),
    "20-mutant-zombie": ("mutant_zombie", ("frenzy", "lunge", "rend", "ironhide", "carrion")),
    "21-panda": ("panda", ("belly", "roll", "nap", "sneeze", "grove")),
    "22-phantom": ("phantom", ("nightfall", "climb", "dive", "bank", "flyby")),
    "23-piglin": ("piglin", ("nugget", "bolt", "bargain_bolt", "barter", "bargain_ward", "warrant", "bargain_pearl", "payout", None)),
    "24-piglin-brute": ("piglin_brute", ("breach", "axe", "stamp", "stride", "fervor", None, None, None, None)),
    "25-ravager": ("ravager", ("cracks", "uppercut", "poppy", "repair", "watch")),
    "26-silverfish": ("silverfish", ("hide", "gnaw", "sidetrack", "masonry", "fault")),
    "27-skeleton-horse-rider": ("skeleton_horse_rider", ("soot", "edge", "scabbard", "sidestep", "sentence")),
    "28-slime": ("slime", ("molt", "bank_shot", "body_slam", "springboard", "quiver")),
    "29-spider": ("spider", ("feet", "pounce", "spool", "molt", "snare")),
    "30-spider-jockey": ("spider_jockey", ("notch", "shaft", "shove", "draw", "palisade")),
    "31-stray": ("stray", ("rime", "fletch", "iceblind", "snowshoe", "thaw")),
    "32-wither-skeleton": ("wither_skeleton", ("soot", "edge", "sidestep", "scabbard", "sentence")),
    "33-zombified-piglin": ("zombified_piglin", ("feud", "sword", "rally", "drag", "warrant")),
}
CONCEPT_SPRITES = {(hero, skill) for hero, skills in BOARDS.values() for skill in skills if skill}


def build():
    from PIL import Image

    for board, (hero, skills) in BOARDS.items():
        with Image.open(SHEETS / (board + "-icons.jpg")) as sheet:
            if sheet.size != (1280, 720):
                raise ValueError(f"Unexpected icon board dimensions: {board}")
            if len(skills) == 9:
                cells = [(x, y) for y in (116, 360, 604) for x in GRID]
                radius = 109
            elif len(skills) == 8:
                cells = [(x, y) for y in (198, 518) for x in FOUR]
                radius = 128
            elif len(skills) == 7:
                cells = [(x, 198) for x in FOUR] + [(x, 518) for x in (340, 640, 940)]
                radius = 128
            else:
                cells = [(x, 189) for x in THREE] + [(x, 529) for x in (THREE if len(skills) == 6 else TWO)]
                radius = 147
            for skill, (x, y) in zip(skills, cells, strict=True):
                if skill is None:
                    continue
                # Include the decorative frame and keep the square icon independent of the board.
                picture = sheet.crop((x - radius, y - radius, x + radius, y + radius)).resize((SIZE, SIZE), Image.Resampling.LANCZOS)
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
