#!/usr/bin/env python3
"""Author five independent 256px Pillager status icons from approved boards.

Only the five Pillager status namespaces are owned here. Omen/armour use the
original VFX symbols inside the original riveted frame; smoke, cannon and
finale use their distinct original skill cells. No generic status is copied.
"""

import argparse
import hashlib
from io import BytesIO
import json
from pathlib import Path

from PIL import Image, ImageDraw, ImageOps


FULLMOD = Path(__file__).resolve().parents[1]
ASSETS = FULLMOD / "src/main/resources/assets/mobarena"
CONCEPTS = FULLMOD.parent / "docs/art-concepts"
SIZE = 256
STATUSES = ("pillager_omen", "pillager_smoke_blind", "pillager_hard_plate",
            "pillager_curtain_salvo", "pillager_finale_stride")
SOURCES = {
    "icons": (CONCEPTS / "skill-icons/34-pillager-icons.jpg", "fd53c8e7e9dda049b4d704aa767f3478eda18de00ab8d2337b5bf1085cfc007c"),
    "vfx": (CONCEPTS / "skill-vfx/34-pillager-vfx.jpg", "447d9c9770fbcee44b8eab448f4eeae97ca13e9cf4a154cc402f83f7c31e4154"),
}
DESIGNS = {
    "pillager_omen": ("vfx", (1063, 360, 1238, 551), "Ominous flag and crimson diamond mark", True),
    "pillager_smoke_blind": ("icons", (850, 34, 1158, 342), "Black powder canister inside dense charcoal smoke", False),
    "pillager_hard_plate": ("vfx", (860, 48, 1030, 267), "Amber forged armour ring and reinforced centre", True),
    "pillager_curtain_salvo": ("icons", (485, 374, 793, 682), "Four crimson rockets over the wide cannon fan", False),
    "pillager_finale_stride": ("icons", (850, 374, 1158, 682), "Single finale rocket, gold burst and speed streaks", False),
}


def encoded(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def build():
    sheets = {}
    for key, (path, expected) in SOURCES.items():
        raw = path.read_bytes()
        if hashlib.sha256(raw).hexdigest() != expected:
            raise ValueError(f"Original Pillager status source changed: {path.name}")
        with Image.open(BytesIO(raw)) as image:
            if image.size != (1280, 720):
                raise ValueError(f"Unexpected Pillager source dimensions: {path.name}")
            sheets[key] = image.convert("RGB")
    outputs, records, signatures = {}, [], set()
    for status in STATUSES:
        source, crop, meaning, framed = DESIGNS[status]
        picture = sheets[source].crop(crop)
        if status == "pillager_omen":
            # The original neighbouring ground aura enters the empty lower-left
            # background. Exclude that unrelated fragment; preserve the flag.
            ImageDraw.Draw(picture).rectangle((0, 158, 41, 191), fill=(19, 21, 24))
        if framed:
            # Preserve the original captain's dark iron / bronze / red-rivet
            # border. Only its interior is replaced by the distinct VFX symbol.
            frame = sheets["icons"].crop((120, 34, 428, 342))
            ImageDraw.Draw(frame).rectangle((31, 31, 277, 277), fill=(19, 21, 24))
            symbol = ImageOps.contain(picture, (244, 244), Image.Resampling.LANCZOS)
            frame.paste(symbol, ((308-symbol.width)//2, (308-symbol.height)//2))
            picture = frame
        picture = picture.resize((SIZE, SIZE), Image.Resampling.LANCZOS)
        signature = hashlib.sha256(picture.tobytes()).hexdigest()
        if signature in signatures:
            raise ValueError(f"Duplicate Pillager status artwork: {status}")
        signatures.add(signature)
        stream = BytesIO()
        picture.save(stream, "PNG")
        data = stream.getvalue()
        gui = ASSETS / f"textures/gui/sprites/status/{status}.png"
        item_texture = ASSETS / f"textures/item/status_icon/{status}.png"
        outputs[gui] = data
        outputs[item_texture] = data
        outputs[ASSETS / f"models/item/status_icon/{status}.json"] = encoded({
            "parent": "minecraft:item/generated", "textures": {"layer0": f"mobarena:item/status_icon/{status}"}})
        outputs[ASSETS / f"items/status_icon/{status}.json"] = encoded({
            "hand_animation_on_swap": False, "model": {"type": "minecraft:model", "model": f"mobarena:item/status_icon/{status}"}})
        records.append({"status": status, "source": SOURCES[source][0].relative_to(FULLMOD.parent).as_posix(),
                        "sourceSHA256": SOURCES[source][1], "cropLTRB": list(crop), "rivetedFrame": framed,
                        "meaning": meaning, "size": [SIZE, SIZE], "pixelSHA256": signature,
                        "outputSHA256": hashlib.sha256(data).hexdigest(),
                        "guiSprite": f"status/{status}", "itemSelector": f"status_icon/{status}",
                        "excludedNeighbourBackground": [0, 158, 41, 191] if status == "pillager_omen" else None})
    outputs[ASSETS / "pillager_status_icons.json"] = encoded({
        "version": 1, "author": "art/v7_pillager_status_icons.py", "sourcePolicy": "Pinned original boards; five distinct symbols; no generic fallback",
        "statuses": records})
    return outputs


def apply(check=False, bind=False):
    outputs = build()
    for path, data in outputs.items():
        if check:
            if not path.is_file() or path.read_bytes() != data:
                raise ValueError(f"Missing/stale Pillager status artwork: {path.relative_to(FULLMOD)}")
        elif not path.is_file() or path.read_bytes() != data:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    if bind:
        path = ASSETS / "arena_art.json"
        art = json.loads(path.read_text(encoding="utf-8"))
        if check:
            if not set(STATUSES) <= set(art.get("statusIds", [])):
                raise ValueError("Pillager status IDs are absent from arena_art")
        else:
            art["statusIds"] = list(dict.fromkeys([*art.get("statusIds", []), *STATUSES]))
            path.write_bytes(encoded(art))
    return outputs


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--bind", action="store_true")
    args = parser.parse_args()
    apply(args.check, args.bind)
    print(f"Verified {len(STATUSES)} distinct {SIZE}px Pillager status icons and both GUI/item routes.")


if __name__ == "__main__":
    main()
