"""Pixel textures and Java 1.21.4 item definitions for skill ranks and cooldowns."""
import struct
import zlib

DIGITS = (
    ("111", "101", "101", "101", "111"), ("010", "110", "010", "010", "111"),
    ("111", "001", "111", "100", "111"), ("111", "001", "111", "001", "111"),
    ("101", "101", "111", "001", "001"), ("111", "100", "111", "001", "111"),
    ("111", "100", "111", "101", "111"), ("111", "001", "010", "010", "010"),
    ("111", "101", "111", "101", "111"), ("111", "101", "111", "001", "111"),
)
SIZE = 32


def canvas(color=(0, 0, 0, 0)):
    return [bytearray(color * SIZE) for _ in range(SIZE)]


def rect(rows, left, top, width, height, color):
    for y in range(top, top + height):
        rows[y][left * 4 : (left + width) * 4] = bytes(color) * width


def png(rows):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))
    raw = b"".join(b"\0" + row for row in rows)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]) // 4, len(rows), 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")


def rank_marks(count):
    rows = canvas()
    for i in range(3):
        x = 17 + i * 5
        rect(rows, x, 1, 5, 5, (109, 112, 110, 255))
        rect(rows, x + 1, 2, 3, 3, (252, 196, 54, 255) if i < count else (10, 13, 13, 255))
    return png(rows)


def panel():
    rows = canvas((74, 82, 87, 255))
    rect(rows, 1, 1, 30, 30, (26, 30, 35, 255))
    rect(rows, 2, 2, 28, 28, (35, 40, 46, 255))
    return png(rows)


def digit_texture(digit, places, power):
    rows = canvas()
    scale = min(4, 29 // (4 * places - 1))
    width = (4 * places - 1) * scale
    x0 = (SIZE - width) // 2 + (places - 1 - power) * 4 * scale
    y0 = 7 + (22 - 5 * scale) // 2
    for dy, row in enumerate(DIGITS[digit]):
        for dx, cell in enumerate(row):
            if cell == "1":
                rect(rows, x0 + dx * scale, y0 + dy * scale, scale, scale, (255, 241, 203, 255))
    return png(rows)


def dispatch(index, choices):
    return {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": index,
            "entries": [{"threshold": threshold, "model": model} for threshold, model in choices],
            "fallback": choices[0][1]}


def sheet_model(texture, marks=None):
    layers = {"layer0": texture}
    if marks:
        layers["layer1"] = marks
    return {"parent": "minecraft:item/generated", "textures": layers}


def make_hud(entries, encode):
    root = "assets/mobarena/"
    def texture(path, data):
        entries[root + "textures/item/" + path + ".png"] = data
        return "mobarena:item/" + path
    def model(path, data):
        entries[root + "models/item/" + path + ".json"] = encode(data)
        return {"type": "minecraft:model", "model": "mobarena:item/" + path}
    def item(path, data):
        entries[root + "items/" + path + ".json"] = encode({"model": data})

    marks = [texture(f"hud/pips_{i}", rank_marks(i)) for i in range(4)]
    def ranked(path, image):
        # Vanilla generated-item layers keep the squares crisp on the face of the card.
        return dispatch(0, [(i, model(f"{path}/rank_{i}", sheet_model(image, overlay))) for i, overlay in enumerate(marks)])
    clock_face = ranked("hud/clock_face", texture("hud/clock_face", panel()))
    item("hud/skill", ranked("hud/skill", "minecraft:item/book"))
    layouts = []
    for places in range(1, 6):
        layers = [clock_face]
        for power in range(places):
            variants = []
            for digit in range(10):
                path = f"hud/digits/{places}_{power}_{digit}"
                ref = texture(path, digit_texture(digit, places, power))
                # The thin face sits in front of the generated card instead of sharing its depth.
                face = {"uv": [0, 0, 16, 16], "texture": "#glyph"}
                # Keep explicit geometry: the builtin/generated baker replaces it.
                data = {"parent": "mobarena:item/hud/glyph_display", "textures": {"glyph": ref, "particle": ref},
                        "elements": [{"from": [0, 0, 8.6], "to": [16, 16, 8.7],
                                      "faces": {"south": face}}, {"from": [0, 0, 7.3], "to": [16, 16, 7.4],
                                      "faces": {"north": face}}]}
                variants.append((digit, model(path, data)))
            layers.append(dispatch(2 + power, variants))
        layouts.append((10 ** (places - 1), {"type": "minecraft:composite", "models": layers}))
    # Match vanilla generated-item transforms in hand, dropped and in item frames.
    entries[root + "models/item/hud/glyph_display.json"] = encode({
        "gui_light": "front", "display": {
            "ground": {"rotation": [0,0,0], "translation": [0,2,0], "scale": [.5,.5,.5]},
            "head": {"rotation": [0,180,0], "translation": [0,13,7], "scale": [1,1,1]},
            "thirdperson_righthand": {"rotation": [0,0,0], "translation": [0,3,1], "scale": [.55,.55,.55]},
            "firstperson_righthand": {"rotation": [0,-90,25], "translation": [1.13,3.2,1.13], "scale": [.68,.68,.68]},
            "fixed": {"rotation": [0,180,0], "translation": [0,0,0], "scale": [1,1,1]}}})
    item("hud/cooldown", dispatch(1, layouts))
    return ranked
