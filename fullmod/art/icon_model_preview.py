"""Project the native cuboid icons for author review, without starting Minecraft."""
import json
import math
from pathlib import Path
import struct
import sys
import zlib

from icons_3d import ART, HERE, DISPLAY, rotate

sys.path.insert(0, str(HERE.parents[1] / "tools"))
from skill_hud import DIGITS, png

FONT = {
    "A": "01110 10001 10001 11111 10001 10001 10001", "B": "11110 10001 10001 11110 10001 10001 11110",
    "C": "01111 10000 10000 10000 10000 10000 01111", "D": "11110 10001 10001 10001 10001 10001 11110",
    "E": "11111 10000 10000 11110 10000 10000 11111", "F": "11111 10000 10000 11110 10000 10000 10000",
    "G": "01111 10000 10000 10111 10001 10001 01110", "H": "10001 10001 10001 11111 10001 10001 10001",
    "I": "11111 00100 00100 00100 00100 00100 11111", "J": "00111 00010 00010 00010 10010 10010 01100",
    "K": "10001 10010 10100 11000 10100 10010 10001", "L": "10000 10000 10000 10000 10000 10000 11111",
    "M": "10001 11011 10101 10101 10001 10001 10001", "N": "10001 11001 10101 10011 10001 10001 10001",
    "O": "01110 10001 10001 10001 10001 10001 01110", "P": "11110 10001 10001 11110 10000 10000 10000",
    "Q": "01110 10001 10001 10001 10101 10010 01101", "R": "11110 10001 10001 11110 10100 10010 10001",
    "S": "01111 10000 10000 01110 00001 00001 11110", "T": "11111 00100 00100 00100 00100 00100 00100",
    "U": "10001 10001 10001 10001 10001 10001 01110", "V": "10001 10001 10001 10001 10001 01010 00100",
    "W": "10001 10001 10001 10101 10101 11011 10001", "X": "10001 10001 01010 00100 01010 10001 10001",
    "Y": "10001 10001 01010 00100 00100 00100 00100", "Z": "11111 00001 00010 00100 01000 10000 11111",
    "_": "00000 00000 00000 00000 00000 00000 11111", "/": "00001 00010 00010 00100 01000 01000 10000",
    "-": "00000 00000 00000 11111 00000 00000 00000", " ": "00000 00000 00000 00000 00000 00000 00000"}


def texture(path):
    raw = path.read_bytes()
    cursor = 8
    encoded = bytearray()
    while cursor < len(raw):
        length = struct.unpack_from(">I", raw, cursor)[0]
        tag = raw[cursor + 4:cursor + 8]
        data = raw[cursor + 8:cursor + 8 + length]
        if tag == b"IHDR":
            width, height, depth, kind, _, _, interlace = struct.unpack(">IIBBBBB", data)
        if tag == b"IDAT":
            encoded.extend(data)
        cursor += 12 + length
    if depth != 8 or kind not in (2, 6) or interlace:
        raise ValueError(f"Preview needs a noninterlaced RGB/RGBA palette texture: {path}")
    channels = 4 if kind == 6 else 3
    pixels = zlib.decompress(encoded)
    stride = width * channels
    result, prior = [], bytearray(stride)

    def paeth(a, b, c):
        p = a + b - c
        distances = (abs(p - a), abs(p - b), abs(p - c))
        return (a, b, c)[distances.index(min(distances))]

    for y in range(height):
        filtering = pixels[y * (stride + 1)]
        row = bytearray(pixels[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride):
            a, b, c = row[i - channels] if i >= channels else 0, prior[i], prior[i - channels] if i >= channels else 0
            prediction = (0, a, b, (a + b) // 2, paeth(a, b, c))[filtering]
            row[i] = (row[i] + prediction) & 255
        result.append(row)
        prior = row
    return width, height, channels, result


TEXTURES = {}


def face_color(model, face):
    ref = face["texture"]
    while ref.startswith("#"):
        ref = model["textures"][ref[1:]]
    if not ref.startswith("mobarena:"):
        raise ValueError(f"Preview unexpectedly uses an external texture {ref}")
    if ref not in TEXTURES:
        TEXTURES[ref] = texture(ART / "textures" / (ref.split(":", 1)[1] + ".png"))
    image = TEXTURES[ref]
    width, height, channels, rows = image
    uv = face.get("uv", [0, 0, 16, 16])
    x0, x1 = max(0, int(min(uv[0], uv[2]) * width / 16)), min(width, math.ceil(max(uv[0], uv[2]) * width / 16))
    y0, y1 = max(0, int(min(uv[1], uv[3]) * height / 16)), min(height, math.ceil(max(uv[1], uv[3]) * height / 16))
    samples = [rows[y][x * channels:x * channels + 3] for y in range(y0, y1) for x in range(x0, x1)]
    if not samples:
        samples = [rows[min(height - 1, y0)][min(width - 1, x0) * channels:min(width - 1, x0) * channels + 3]]
    return [sum(pixel[i] for pixel in samples) / len(samples) for i in range(3)]


def corners(element, face):
    x0, y0, z0 = element["from"]
    x1, y1, z1 = element["to"]
    return {
        "south": [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)],
        "north": [(x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)],
        "east": [(x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)],
        "west": [(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)],
        "up": [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)],
        "down": [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)]}[face]


def transform(point, element):
    p = list(point)
    if "rotation" in element:
        r = element["rotation"]
        p = rotate(p, r["axis"], r["angle"], r["origin"], r.get("rescale", False))
    p = [(p[i] - 8) * DISPLAY["gui"]["scale"][i] for i in range(3)]
    for axis, degrees in zip("xyz", DISPLAY["gui"]["rotation"]):
        p = rotate(p, axis, degrees)
    return p


def polygon(rows, points, color):
    height, width = len(rows), len(rows[0]) // 4
    pixel = bytes(color) + bytes([255])
    bottom = min(height - 1, math.ceil(max(p[1] for p in points)))
    for y in range(max(0, math.floor(min(p[1] for p in points))), bottom + 1):
        scan = y + .5
        intersections = []
        for index, a in enumerate(points):
            b = points[(index + 1) % len(points)]
            if min(a[1], b[1]) <= scan < max(a[1], b[1]):
                intersections.append(a[0] + (scan - a[1]) * (b[0] - a[0]) / (b[1] - a[1]))
        intersections.sort()
        for index in range(0, len(intersections) - 1, 2):
            left = max(0, math.ceil(intersections[index]))
            right = min(width, math.ceil(intersections[index + 1]))
            if right > left:
                rows[y][left * 4:right * 4] = pixel * (right - left)


def text(rows, value, x, y):
    for character in value.upper():
        pattern = DIGITS[int(character)] if character.isdigit() else FONT.get(character, FONT[" "]).split()
        for yy, line in enumerate(pattern):
            for xx, cell in enumerate(line):
                if cell == "1":
                    rows[y + yy][(x + xx) * 4:(x + xx + 1) * 4] = bytes((185, 203, 201, 255))
        x += len(pattern[0]) + 1


def icon(rows, record, x, y, size=128):
    model = json.loads((ART / "models" / (record["model"].split(":", 1)[1] + ".json")).read_text())
    faces = []
    light = (-.35, .55, .76)
    for element in model["elements"]:
        for name, face in element["faces"].items():
            points = [transform(p, element) for p in corners(element, name)]
            a, b = ([points[1][i] - points[0][i] for i in range(3)], [points[2][i] - points[0][i] for i in range(3)])
            normal = [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]
            length = math.sqrt(sum(v * v for v in normal))
            if normal[2] <= 0 or length <= .000001:
                continue
            shade = .36 + .64 * max(0, sum(normal[i] / length * light[i] for i in range(3)))
            color = [max(0, min(255, round(v * shade))) for v in face_color(model, face)]
            faces.append((sum(p[2] for p in points) / 4, points, color))
    for _, points, color in sorted(faces, key=lambda entry: entry[0]):
        polygon(rows, [(x + size / 2 + p[0] * size * 7.4 / 128,
                        y + size * 66 / 128 - p[1] * size * 7.4 / 128) for p in points], color)


def sheet(records, columns, path, label_hero=False):
    width, height = columns * 128, math.ceil(len(records) / columns) * 154
    rows = [bytearray((23, 31, 35, 255) * width) for _ in range(height)]
    for index, record in enumerate(records):
        x, y = (index % columns) * 128, (index // columns) * 154
        icon(rows, record, x, y)
        label = record["hero"] if label_hero else record["skill"]
        text(rows, label[:20], x + 6, y + (135 if label_hero else 139))
        if label_hero:
            text(rows, record["skill"][:20], x + 6, y + 145)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(png(rows))


def main():
    records = json.loads((HERE / "icons-3d-manifest.json").read_text(encoding="utf-8"))["icons"]
    target = HERE / "previews"
    sheet(records, 10, target / "icons-3d.png", label_hero=True)
    for hero in sorted({r["hero"] for r in records}):
        selection = [r for r in records if r["hero"] == hero]
        sheet(selection, len(selection), target / "icons-3d" / (hero + ".png"))
    width, height = 12 * 32, math.ceil(len(records) / 12) * 36
    small = [bytearray((23, 31, 35, 255) * width) for _ in range(height)]
    for index, record in enumerate(records):
        x, y = index % 12 * 32 + 4, index // 12 * 36
        icon(small, record, x, y, size=24)
        text(small, str(index), x, y + 27)
    (target / "icons-3d-24px.png").write_bytes(png(small))
    print(f"Rendered {len(records)} native geometric thumbnails and 26 hero sheets; software projection only.")


if __name__ == "__main__":
    main()
