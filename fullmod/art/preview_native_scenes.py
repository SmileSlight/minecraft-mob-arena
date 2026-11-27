"""Offline native-scene geometry contact sheets; never a Minecraft capture.

The primitive compiler and layer transforms mirror NativeSkillScenes.java. World
range fitting, live actor/target positions, terrain queries, GPU refraction and
fragment shaders are intentionally not simulated. Every cell is independently
fitted in author space. Conditional branches receive separate synthetic rows.
"""

import argparse
import hashlib
import itertools
import json
import math
from pathlib import Path
import re

from PIL import Image, ImageDraw, ImageFont


HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
DEFAULT_INPUT = ROOT / 'fullmod/src/main/resources/assets/mobarena/native_skill_scenes.json'
DEFAULT_OUTPUT = HERE / 'previews/native-scenes'
STAGES = ('windup', 'warning', 'cast', 'projectile', 'field', 'impact')
MAX_LAYER_FACES = 1536
BACKGROUND = (19, 26, 32, 255)
CAMERA = (7, 5.5, 8)


def add(a, b):
    return tuple(a[i] + b[i] for i in range(3))


def sub(a, b):
    return tuple(a[i] - b[i] for i in range(3))


def mul(a, b):
    if isinstance(b, (int, float)):
        return tuple(value * b for value in a)
    return tuple(a[i] * b[i] for i in range(3))


def dot(a, b):
    return sum(a[i] * b[i] for i in range(3))


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def normal(a):
    length = math.sqrt(dot(a, a))
    return mul(a, 1 / length) if length > 1e-9 else (0, 0, 0)


def rotate(point, angles):
    x, y, z = (math.radians(v) for v in angles)
    px, py, pz = point[0], point[1] * math.cos(x) - point[2] * math.sin(x), point[1] * math.sin(x) + point[2] * math.cos(x)
    qx, qz = px * math.cos(y) + pz * math.sin(y), -px * math.sin(y) + pz * math.cos(y)
    return (qx * math.cos(z) - py * math.sin(z), qx * math.sin(z) + py * math.cos(z), qz)


EYE = normal(CAMERA)
RIGHT = normal((EYE[2], 0, -EYE[0]))
UP = normal(cross(EYE, RIGHT))


def rgba(part, shade=1):
    raw = part.get('color', '#FFFFFF')
    if not re.fullmatch(r'#[0-9a-fA-F]{6}', raw):
        raw = '#FFFFFF'
    rgb = tuple(int(raw[i:i + 2], 16) for i in (1, 3, 5))
    return tuple(max(0, min(255, int(value * shade))) for value in rgb) + (
        max(0, min(255, int(part.get('alpha', 1) * 255))),)


def plane(angle, radius, axis):
    a, b = math.cos(angle) * radius, math.sin(angle) * radius
    return (a, b, 0) if axis == 'z' else (0, a, b) if axis == 'x' else (a, 0, b)


def sphere_point(x, y, columns, rows, radius):
    a, b = x * math.tau / columns, y * math.pi / rows - math.pi / 2
    return (math.cos(a) * math.cos(b) * radius, math.sin(b) * radius, math.sin(a) * math.cos(b) * radius)


def compile_part(part):
    """Emit the same ordered quad/degenerate-quad faces as the Java compiler."""
    result = []
    material = part.get('material', 'solid')
    center, size, angles = part.get('center', (0, 0, 0)), part.get('size', (1, 1, 1)), part.get('rotation', (0, 0, 0))

    def face(points, shade=1):
        if not all(len(p) == 3 and all(math.isfinite(v) for v in p) for p in points):
            raise ValueError(f'Non-finite primitive {part}')
        result.append((tuple(points), rgba(part, shade), material))

    kind = part['kind']
    if kind == 'box':
        points = [add(rotate(tuple(size[axis] * (.5 if i & (1 << axis) else -.5) for axis in range(3)), angles), center)
                  for i in range(8)]
        faces = ((0, 4, 6, 2), (1, 3, 7, 5), (0, 1, 5, 4), (2, 6, 7, 3), (0, 2, 3, 1), (4, 5, 7, 6))
        for indices, shade in zip(faces, (.69, .82, .55, 1, .76, .88)):
            face([points[i] for i in indices], shade)
    elif kind in ('shard', 'spike'):
        diamond = kind == 'shard'
        ring = ((-size[0] * .5, 0, 0), (0, 0, size[2] * .5), (size[0] * .5, 0, 0), (0, 0, -size[2] * .5))
        top, bottom = add(rotate((0, size[1] * .5, 0), angles), center), add(rotate((0, -size[1] * .5, 0), angles), center)
        for i in range(4):
            a = add(rotate(add(ring[i], (0, 0 if diamond else -size[1] * .5, 0)), angles), center)
            b = add(rotate(add(ring[(i + 1) % 4], (0, 0 if diamond else -size[1] * .5, 0)), angles), center)
            face((a, b, top, top), .7 + .1 * i)
            if diamond:
                face((b, a, bottom, bottom), .55 + .08 * i)
    elif kind in ('ring', 'arc'):
        count = max(3, min(64, int(part.get('segments', 24))))
        radius, width = part.get('radius', .5), part.get('width', .03)
        start, end = math.radians(part.get('start', 0)), math.radians(part.get('end', 360))
        axis = part.get('axis', 'y')
        for i in range(count):
            a, b = start + (end - start) * i / count, start + (end - start) * (i + 1) / count
            face([add(plane(angle, r, axis), center) for angle, r in
                  ((a, radius - width), (a, radius + width), (b, radius + width), (b, radius - width))])
    elif kind == 'sphere':
        columns, rows = max(4, min(24, int(part.get('segments', 12)))), max(3, min(12, int(part.get('rings', 6))))
        radius = part.get('radius', .5)
        for y in range(rows):
            for x in range(columns):
                face([add(sphere_point(xx, yy, columns, rows, radius), center) for xx, yy in
                      ((x, y), (x + 1, y), (x + 1, y + 1), (x, y + 1))], .72 + .28 * (y + 1) / rows)
    elif kind in ('line', 'tube'):
        points, width = part.get('points', []), part.get('width', .025)
        for a, b in zip(points[:127], points[1:128]):
            delta = sub(b, a)
            if dot(delta, delta) < 1e-9:
                continue
            side = mul(normal(cross(delta, (1, 0, 0) if abs(normal(delta)[1]) > .8 else (0, 1, 0))), width)
            up = mul(cross(normal(delta), normal(side)), width)
            face((sub(a, side), add(a, side), add(b, side), sub(b, side)))
            face((sub(a, up), add(a, up), add(b, up), sub(b, up)))
            if kind == 'tube':
                face((sub(add(a, side), up), add(add(a, side), up), add(add(b, side), up), sub(add(b, side), up)), .8)
                face((add(sub(a, side), up), sub(sub(a, side), up), sub(sub(b, side), up), add(sub(b, side), up)), .6)
    else:
        raise ValueError(f'Unsupported Java primitive {kind}')
    return result


def compile_mesh(mesh, cache):
    key = id(mesh)
    if key not in cache:
        faces = []
        for part in mesh:
            if len(faces) >= MAX_LAYER_FACES:
                break
            faces.extend(compile_part(part))
        cache[key] = faces[:MAX_LAYER_FACES]
    return cache[key]


def contexts(scene):
    keys, consumed, empowered = {}, {''}, {False}
    for layers in scene.get('stages', {}).values():
        for item in layers:
            if item.get('whenBuff'):
                key = item.get('subject', 'self') + ':' + item['whenBuff']
                keys.setdefault(key, {0}).add(max(1, math.ceil(item.get('minStacks', 1))))
                if item.get('maxStacks', 128) < 128:
                    keys[key].add(int(item['maxStacks']))
            if item.get('whenConsumedBuff'):
                consumed.add(item['whenConsumedBuff'])
            if 'whenEmpowered' in item:
                empowered = {False, True}
    ordered = sorted(keys)
    output = []
    combinations = itertools.product(*(sorted(keys[key]) for key in ordered), sorted(consumed), sorted(empowered))
    for combo in combinations:
        values = dict(zip(ordered, combo[:-2]))
        label = ', '.join([f'{key}={value}' for key, value in values.items()]
                          + ([f'consumed={combo[-2] or "off"}'] if len(consumed) > 1 else [])
                          + ([f'empowered={str(combo[-1]).lower()}'] if len(empowered) > 1 else []))
        output.append({'buffs': values, 'consumed': combo[-2], 'empowered': combo[-1], 'label': label or 'unconditional'})
    if len(output) > 32:
        raise ValueError(f'Too many conditional author contexts: {len(output)}')
    return output


def transform_layer(item, stage, context, progress, age_ticks):
    if 'whenEmpowered' in item and item['whenEmpowered'] != context.get('empowered', False):
        return None, 'condition'
    consumed = item.get('whenConsumedBuff', '')
    if consumed and consumed != context['consumed']:
        return None, 'condition'
    if item.get('whenBuff'):
        count = context['buffs'].get(item.get('subject', 'self') + ':' + item['whenBuff'], 0)
        if count < item.get('minStacks', 1) or count > item.get('maxStacks', 128):
            return None, 'condition'
    start, duration = item.get('delay', 0), item.get('duration', 1)
    if duration <= 0 or progress < start or progress >= start + duration:
        return None, 'timing'
    p = max(0, min(1, (progress - start) / duration))
    scale, origin = tuple(item.get('scale', (1, 1, 1))), tuple(item.get('offset', (0, 0, 0)))
    stable_scale, stable_origin = scale, origin
    motion, space = item.get('motion', 'still'), item.get('space', 'fit')
    time, turn, roll = age_ticks * .05 * item.get('speed', 1), 0, 0
    alpha = item.get('alpha', 1)
    if motion in ('spin', 'orbit', 'coil'):
        turn = time * (1.8 if motion == 'coil' else 1.1)
    elif motion == 'pulse':
        scale = mul(scale, .94 + .06 * math.sin(time * 6))
    elif motion == 'grow':
        scale = mul(scale, .1 + .9 * min(1, p * 3))
    elif motion == 'rise':
        origin = add(origin, (0, (1 - math.exp(-p * 7)) * .18, 0))
    elif motion == 'shatter':
        scale, alpha = mul(scale, .4 + p * 1.2), alpha * (1 - p)
    elif motion == 'sweep':
        turn = (p - .5) * math.pi * 1.5
    elif motion == 'wave':
        origin = add(origin, (0, math.sin(time * 5) * .06, 0))
    elif motion == 'fall':
        origin = add(origin, (0, (1 - p) * 1.8, 0))
    elif motion == 'flicker':
        alpha *= .7 + .3 * math.sin(time * 17 + item.get('_index', 0))
    elif motion == 'billow':
        scale, origin = mul(scale, .8 + .2 * math.sin(time * 2.6)), add(origin, (0, p * .2, 0))
    elif motion == 'ripple':
        reach = .4 + (time * .7 % 1) * .8
        scale = mul(scale, (reach, 1, reach))
    elif motion == 'flutter':
        roll = math.sin(time * 8) * .15
    elif motion == 'recoil':
        origin = add(origin, (0, 0, -math.sin(p * math.pi) * .18))
    elif motion != 'still':
        raise ValueError(f'Unsupported Java motion {motion}')
    if space == 'link':
        scale, origin = (scale[0], scale[1], stable_scale[2]), stable_origin
    if space == 'terrain':
        scale, origin, turn, roll = stable_scale, stable_origin, 0, 0
        alpha *= .82 + .18 * math.sin(time * 3)
    if (stage == 'warning' or item.get('boundary')) and space in ('fit', 'field', 'ground', 'path'):
        scale, origin, turn, roll = stable_scale, stable_origin, 0, 0
        alpha *= .84 + .16 * math.sin(time * 4)
    axis = item.get('axis', 'z' if space == 'link' else 'y')
    spin = (math.degrees(turn), 0, math.degrees(roll)) if axis == 'x' else (0, 0, math.degrees(turn + roll)) if axis == 'z' else (0, math.degrees(turn), math.degrees(roll))
    angles = add(tuple(item.get('rotation', (0, 0, 0))), spin)

    def transform(point):
        value = rotate(mul(point, scale), angles)
        if item.get('billboard'):
            value = add(add(mul(RIGHT, value[0]), mul(UP, value[1])), mul(EYE, value[2]))
        return add(value, origin)

    return (transform, alpha), None


def projection(point):
    return (dot(point, RIGHT), -dot(point, UP), dot(point, EYE))


def font(size=14):
    for path in ('/System/Library/Fonts/Menlo.ttc', '/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf', 'DejaVuSansMono.ttf'):
        try:
            return ImageFont.truetype(path, size)
        except OSError:
            continue
    return ImageFont.load_default(size=size)


def lines(text, maximum):
    words, current, output = text.replace('_', '_ ').split(), '', []
    for word in words:
        if current and len(current) + len(word) + 1 > maximum:
            output.append(current); current = ''
        current = (current + ' ' + word).strip()
    if current:
        output.append(current)
    return output or ['']


def composite_polygon(image, points, color):
    left, top = max(0, math.floor(min(p[0] for p in points))), max(0, math.floor(min(p[1] for p in points)))
    right, bottom = min(image.width, math.ceil(max(p[0] for p in points)) + 1), min(image.height, math.ceil(max(p[1] for p in points)) + 1)
    if right <= left or bottom <= top or color[3] < 2:
        return
    patch = Image.new('RGBA', (right - left, bottom - top))
    ImageDraw.Draw(patch).polygon([(x - left, y - top) for x, y in points], fill=color)
    image.alpha_composite(patch, (left, top))


def render_cell(layers, stage, context, progress, age_ticks, size, supersample, cache):
    stats = {'sourceLayers': len(layers), 'activeLayers': [], 'conditionHidden': [], 'timingHidden': [], 'faces': 0, 'authorAnchors': []}
    faces = []
    for index, layer in enumerate(layers):
        item = dict(layer, _index=index)
        mapping, reason = transform_layer(item, stage, context, progress, age_ticks)
        identifier = item.get('id', f'layer-{index}')
        if mapping is None:
            stats[reason + 'Hidden'].append(identifier)
            continue
        transform, alpha = mapping
        stats['activeLayers'].append(identifier)
        if item.get('space') in ('link', 'terrain', 'target', 'path'):
            stats['authorAnchors'].append(item['space'])
        for points, color, material in compile_mesh(layer.get('mesh', []), cache):
            actual = [projection(transform(point)) for point in points]
            effective = color[:3] + (max(0, min(255, int(color[3] * alpha))),)
            if effective[3] >= 2:
                faces.append((sum(p[2] for p in actual) / 4, actual, effective, material))
    stats['faces'] = len(faces)
    canvas = Image.new('RGBA', (size * supersample, (size - 20) * supersample), BACKGROUND)
    draw = ImageDraw.Draw(canvas)
    if not faces:
        message = 'NO CONFIGURED LAYERS' if not layers else 'NO ACTIVE LAYERS AT p=.5'
        draw.text((9 * supersample, 45 * supersample), message, font=font(10 * supersample), fill=(112, 128, 140, 255))
    else:
        points = [p for _, geometry, _, _ in faces for p in geometry]
        x0, x1 = min(p[0] for p in points), max(p[0] for p in points)
        y0, y1 = min(p[1] for p in points), max(p[1] for p in points)
        scale = min((canvas.width - 26 * supersample) / max(.25, x1 - x0),
                    (canvas.height - 30 * supersample) / max(.25, y1 - y0))
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2

        def screen(point):
            return ((point[0] - cx) * scale + canvas.width / 2, (point[1] - cy) * scale + canvas.height / 2)

        # The grid is an author-space orientation aid, not a sampled Minecraft floor.
        for i in range(-2, 3):
            for a, b in [((i * .5, 0, -1), (i * .5, 0, 1)), ((-1, 0, i * .5), (1, 0, i * .5))]:
                draw.line([screen(projection(a)), screen(projection(b))], fill=(35, 48, 58, 255), width=supersample)
        for _, geometry, color, material in sorted(faces, key=lambda face: face[0]):
            # JSON alpha and the Java primitive shades are preserved. GPU mask,
            # bloom and scene refraction are deliberately absent from this review.
            composite_polygon(canvas, [screen(point) for point in geometry], color)
        origin = screen(projection((0, 0, 0)))
        for endpoint, color in [((.25, 0, 0), '#D37777'), ((0, .25, 0), '#73A890'), ((0, 0, .25), '#739DD0')]:
            draw.line([origin, screen(projection(endpoint))], fill=color, width=supersample)
    canvas = canvas.resize((size, size - 20), Image.Resampling.LANCZOS)
    draw = ImageDraw.Draw(canvas)
    draw.text((5, canvas.height - 15), 'SOFTWARE / NOT IN-GAME', font=font(9), fill=(91, 107, 120, 255))
    return canvas, stats


def header(image, title, progress, age_ticks):
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, image.width, 86), fill=(31, 44, 53, 255))
    draw.text((16, 10), 'SOFTWARE GEOMETRY / AUTHOR SPACE / NOT IN-GAME', font=font(18), fill=(237, 198, 119, 255))
    draw.text((16, 36), title, font=font(15), fill=(224, 230, 234, 255))
    draw.text((16, 58), f'p={progress:.2f}; age={age_ticks:g}t; per-cell AUTOFIT; no world ranges, actor positions, GPU shaders or collision.',
              font=font(10), fill=(163, 178, 189, 255))


def hero_sheet(hero, scenes, destination, args):
    tile, gutter = args.tile_size, 180
    rows = [(skill, scene, context) for skill, scene in scenes.items() for context in contexts(scene)]
    image = Image.new('RGBA', (gutter + tile * len(STAGES), 114 + len(rows) * tile + 30), BACKGROUND)
    header(image, hero + ' / all configured skill stages', args.progress, args.age_ticks)
    draw = ImageDraw.Draw(image)
    for column, stage in enumerate(STAGES):
        draw.text((gutter + column * tile + 8, 93), stage.upper(), font=font(12), fill=(202, 218, 228, 255))
    records, cache = {}, {}
    for index, (skill, scene, context) in enumerate(rows):
        y = 114 + index * tile
        draw.rectangle((0, y, image.width, y + tile), fill=(20, 29, 37, 255) if index % 2 else (24, 34, 41, 255))
        for line_index, value in enumerate(lines(skill, 21)):
            draw.text((9, y + 9 + line_index * 17), value, font=font(12), fill=(229, 232, 226, 255))
        for line_index, value in enumerate(lines(context['label'], 23)[:6]):
            draw.text((9, y + 55 + line_index * 13), value, font=font(9), fill=(156, 172, 182, 255))
        record = records.setdefault(skill, {'contexts': [], 'stages': {stage: {'sourceLayers': len(scene.get('stages', {}).get(stage, [])), 'samples': []} for stage in STAGES}})
        record['contexts'].append(context)
        for column, stage in enumerate(STAGES):
            tile_image, stats = render_cell(scene.get('stages', {}).get(stage, []), stage, context, args.progress,
                                            args.age_ticks, tile, args.supersample, cache)
            image.alpha_composite(tile_image, (gutter + column * tile, y))
            draw.text((gutter + column * tile + 5, y + tile - 16), f'{len(stats["activeLayers"])}/{stats["sourceLayers"]} layers / {stats["faces"]} quads',
                      font=font(9), fill=(163, 179, 191, 255))
            record['stages'][stage]['samples'].append(stats)
    draw.text((12, image.height - 22), 'Synthetic conditional rows are explicit; live range fitting, terrain cells and target links are not reproduced.',
              font=font(10), fill=(172, 183, 190, 255))
    image.convert('RGB').save(destination, optimize=True)
    return {'hero': hero, 'file': destination.name, 'width': image.width, 'height': image.height,
            'skillCount': len(scenes), 'rowCount': len(rows), 'skills': records}


def shield_sheet(shields, destination, args, title='Six shared shields / field stage / synthetic attachment origin'):
    tile = args.tile_size * 2
    image = Image.new('RGBA', (tile * 3, 110 + tile * math.ceil(len(shields) / 3) + 25), BACKGROUND)
    header(image, title, args.progress, args.age_ticks)
    records, cache = {}, {}
    for index, (name, scene) in enumerate(sorted(shields.items())):
        x, y = index % 3 * tile, 104 + index // 3 * tile
        context = contexts(scene)[0]
        content, stats = render_cell(scene.get('stages', {}).get('field', []), 'field', context, args.progress,
                                     args.age_ticks, tile, args.supersample, cache)
        image.alpha_composite(content, (x, y))
        draw = ImageDraw.Draw(image)
        draw.text((x + 12, y + tile - 18), f'{name.upper()} / {len(stats["activeLayers"])} layers', font=font(14), fill=(225, 233, 237, 255))
        records[name] = stats
    image.convert('RGB').save(destination, optimize=True)
    return {'file': destination.name, 'width': image.width, 'height': image.height, 'shieldCount': len(shields), 'shields': records}


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def relative(path):
    try:
        return str(path.relative_to(ROOT))
    except ValueError:
        return str(path)


def source_shields(source):
    return {hero + ' / ' + kind: value for hero, scenes in source.get('heroShields', {}).items()
            for kind, value in scenes.items()}


def check(args, source):
    manifest_path = args.output / 'preview-manifest.json'
    manifest = json.loads(manifest_path.read_text())
    if manifest['sourceSha256'] != digest(args.input):
        raise ValueError('Source JSON changed; rerun the export before checking previews')
    if manifest.get('rendererSha256') != digest(Path(__file__).resolve()):
        raise ValueError('Preview renderer changed; rerun the export before checking previews')
    assert manifest['heroCount'] == len(source['skills'])
    assert manifest['skillCount'] == sum(map(len, source['skills'].values()))
    assert manifest['shieldCount'] == len(source['shields'])
    assert len(manifest['heroes']) == len(source['skills'])
    names = set()
    for record in manifest['heroes']:
        names.add(record['file'])
        assert set(record['skills']) == set(source['skills'][record['hero']])
        for skill, sample in record['skills'].items():
            assert set(sample['stages']) == set(STAGES)
            for stage in STAGES:
                assert sample['stages'][stage]['sourceLayers'] == len(source['skills'][record['hero']][skill]['stages'][stage])
    names.add(manifest['sharedShields']['file'])
    styles = source_shields(source)
    if styles:
        names.add(manifest['sourceShields']['file'])
        assert set(manifest['sourceShields']['shields']) == set(styles)
        assert manifest['sourceShieldCount'] == len(styles)
    assert len(names) == len(source['skills']) + 1 + bool(styles)
    assert set(manifest['sharedShields']['shields']) == set(source['shields'])
    for name in names:
        path = args.output / name
        assert digest(path) == manifest['files'][name]['sha256'], name
        with Image.open(path) as image:
            image.verify()
    expected = {name: data['sha256'] for name, data in manifest['files'].items()}
    expected['preview-manifest.json'] = digest(manifest_path)
    sums = dict((line.split('  ', 1)[1], line.split('  ', 1)[0]) for line in (args.output / 'SHA256SUMS.txt').read_text().splitlines())
    assert sums == expected
    print(f'CHECK OK: {manifest["heroCount"]} heroes, {manifest["skillCount"]} skills x 6 stages, {manifest["shieldCount"]} shields, {len(styles)} source shield forms, {len(names)} PNG files')
    print('SOURCE SHA256 ' + manifest['sourceSha256'])
    print('MANIFEST SHA256 ' + digest(manifest_path))
    print('SHA256SUMS SHA256 ' + digest(args.output / 'SHA256SUMS.txt'))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--input', type=Path, default=DEFAULT_INPUT)
    parser.add_argument('--output', type=Path, default=DEFAULT_OUTPUT)
    parser.add_argument('--tile-size', type=int, default=192)
    parser.add_argument('--supersample', type=int, default=2)
    parser.add_argument('--progress', type=float, default=.5)
    parser.add_argument('--age-ticks', type=float, default=10)
    parser.add_argument('--check', action='store_true', help='Verify source coverage, PNG integrity and persisted SHA256 entries')
    args = parser.parse_args()
    args.input, args.output = args.input.resolve(), args.output.resolve()
    if args.tile_size < 128 or args.supersample not in (1, 2, 3) or not 0 <= args.progress < 1 or args.age_ticks < 0:
        parser.error('tile-size >=128, supersample 1..3, progress 0..<1 and nonnegative age-ticks are required')
    source_bytes = args.input.read_bytes()
    source = json.loads(source_bytes)
    if source.get('schema') != 1 or set(source.get('stages', [])) != set(STAGES):
        raise ValueError('Unsupported native scene schema/stages')
    if args.check:
        check(args, source)
        return
    args.output.mkdir(parents=True, exist_ok=True)
    manifest = {'schema': 1, 'kind': 'software-author-space-preview', 'notInGame': True,
                'source': relative(args.input), 'sourceSha256': hashlib.sha256(source_bytes).hexdigest(),
                'renderer': relative(Path(__file__).resolve()), 'rendererSha256': digest(Path(__file__).resolve()),
                'progress': args.progress, 'ageTicks': args.age_ticks,
                'heroCount': len(source['skills']), 'skillCount': sum(map(len, source['skills'].values())),
                'shieldCount': len(source['shields']), 'stageCount': 6, 'heroes': [], 'files': {},
                'limitations': ['SOFTWARE / AUTHOR SPACE / NOT IN-GAME', 'Per-cell orthographic auto-fit; not comparable world ranges',
                                'No Minecraft, GPU shader, bloom, refraction, depth-buffer or multiplayer proof',
                                'No live actor/target origins or terrain-cell queries; normalized author coordinates are retained',
                                'Warning boundaries retain authored extent; link z and origin remain stable',
                                'Synthetic buff/consumed/empowered conditions use separate rows; inactive time windows are labeled']}
    for index, (hero, scenes) in enumerate(source['skills'].items(), 1):
        reference = next(iter(scenes.values())).get('reference', '')
        match = re.search(r'skill-vfx/(\d\d)-', reference)
        number = int(match.group(1)) if match else index
        path = args.output / f'{number:02d}-{hero}.png'
        record = hero_sheet(hero, scenes, path, args)
        manifest['heroes'].append(record)
        manifest['files'][path.name] = {'sha256': digest(path), 'bytes': path.stat().st_size}
        print(f'RENDERED {path.name}: {len(scenes)} skills, {record["rowCount"]} condition rows', flush=True)
    path = args.output / '00-shared-shields.png'
    manifest['sharedShields'] = shield_sheet(source['shields'], path, args)
    manifest['files'][path.name] = {'sha256': digest(path), 'bytes': path.stat().st_size}
    styles = source_shields(source)
    if styles:
        path = args.output / '00-hero-shield-leases.png'
        manifest['sourceShieldCount'] = len(styles)
        manifest['sourceShields'] = shield_sheet(styles, path, args,
                                                'Actual shield source heroes / real lease forms / synthetic origins')
        manifest['files'][path.name] = {'sha256': digest(path), 'bytes': path.stat().st_size}
    if digest(args.input) != manifest['sourceSha256']:
        raise ValueError('Source changed during export; rerun to produce a single-source preview set')
    manifest_path = args.output / 'preview-manifest.json'
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=True) + '\n')
    sums = dict((name, data['sha256']) for name, data in manifest['files'].items())
    sums[manifest_path.name] = digest(manifest_path)
    (args.output / 'SHA256SUMS.txt').write_text(''.join(f'{sha}  {name}\n' for name, sha in sorted(sums.items())))
    check(args, source)


if __name__ == '__main__':
    main()
