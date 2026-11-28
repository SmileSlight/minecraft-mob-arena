"""Build the v6 3D skill meshes from the project's skill boards and combat catalog."""
import argparse
from copy import deepcopy
import json
import math
import struct
import zlib
from pathlib import Path


RES = Path(__file__).resolve().parents[1] / 'src/main/resources'
ASSETS = RES / 'assets/mobarena'
CATALOG = RES / 'data/mobarena/mobarena/professions'
STATUSES = RES / 'data/mobarena/mobarena/statuses'

# Each row provides the two materials and the silhouettes of Q, W, E and R.
HEROES = {
    'skeleton': ('c6c6b9', 'e9edeb', 'bone leap fletch palisade'),
    'zombie': ('65784c', 'b65a42', 'fang grave carapace wave'),
    'creeper': ('52732c', 'b8e055', 'mine engine shell cross'),
    'ender_dragon': ('382847', 'c594f0', 'shard wings claws fissure'),
    'wither': ('3d3a46', 'b783cf', 'skull spiral shell storm'),
    'elder_guardian': ('ba9575', '60b9a8', 'beam wall shell spiral'),
    'warden': ('144e4d', '62d6ce', 'fist sonar tether beam'),
    'bee': ('9d6826', 'f8d36c', 'pollen wings honey needle'),
    'blaze': ('a04828', 'ffbd63', 'cinder engine furnace storm'),
    'cave_spider': ('265949', 'b0dd94', 'fang tunnel sac web'),
    'charged_creeper': ('286b95', '9feff4', 'lightning engine shell cross'),
    'chicken_jockey': ('916d42', 'fce9a6', 'claws wings fletch frenzy'),
    'drowned': ('326c68', '9fe9d8', 'trident wave tide lightning'),
    'enderman': ('46324d', 'd695ed', 'slash seam decoy court'),
    'ghast': ('9f665d', 'f5d4b9', 'tear decoy cinder vortex'),
    'guardian': ('467d71', '6de7dc', 'beam wave shell prism'),
    'iron_golem': ('8c7c62', 'ecce86', 'fist orbit carapace hand'),
    'killer_rabbit': ('a89788', 'f6e1d7', 'fang tunnel gust claws'),
    'magma_cube': ('a43824', 'ffb553', 'cinder gel engine caldera'),
    'mutant_zombie': ('4a632f', 'a6c173', 'fist rubble carapace crater'),
    'panda': ('4f6a4b', 'ebecdb', 'yin mist bamboo thicket'),
    'phantom': ('435883', 'a4d4c1', 'wings gust mist dive'),
    'piglin': ('925b3a', 'ffcf7e', 'bolt coin warrant hoard'),
    'piglin_brute': ('825638', 'ffb857', 'axe cross carapace furnace'),
    'ravager': ('746257', 'd5bc9e', 'fang horn carapace crater'),
    'silverfish': ('657368', 'b2c9aa', 'fang strata rubble fissure'),
    'skeleton_horse_rider': ('888275', 'dee6e3', 'lance spur fletch lance'),
    'slime': ('56833e', 'b6ef84', 'gel mine spring orbit'),
    'spider': ('553b37', 'e08678', 'claws web sac web'),
    'spider_jockey': ('78554d', 'dcc0a4', 'bone leap shell web'),
    'stray': ('426f8e', '9de4ee', 'ice prism gust tundra'),
    'wither_skeleton': ('573b42', 'e98c91', 'slash parry horn execution'),
    'zombified_piglin': ('905047', 'edbe86', 'slash rally chain camp'),
    # Explicit compatibility assets for the v7 hero when native GPU scenes are unavailable.
    'pillager': ('433b38', 'ed674a', 'bolt mist leap lightning'),
}

VARIANTS = {
    'chorus_skull': 'lightning', 'chorus_break': 'skull', 'landed_jaws': 'fang',
    'seam': 'seam', 'landed': 'claws', 'hurl': 'shard', 'gilded': 'coin',
    'drowned_tide_v6': 'tide', 'bargain_bolt': 'bolt', 'bargain_ward': 'shield_gate',
    'bargain_pearl': 'seam', 'frenzy_step': 'seam', 'return_image': 'decoy',
    'ambush_hit_v6': 'fang', 'parry_counter': 'execution',
    'magazine': 'bolt', 'powder_bolt': 'bolt', 'smokescreen': 'mist',
    'quick_slide': 'leap', 'curtain_salvo': 'lightning',
}

SHIELDS = {
    'universal': ('a0a9a4', 'eef5ef', None),
    'magic': ('633d8d', 'ce9aff', None),
    'black': ('282632', '6c6575', '51dbd6'),
    'physical': ('854827', 'ffb166', None),
    'spell': ('997243', 'f3d698', None),
    'projectile': ('447d96', 'c1edf5', None),
}

OBJECTS = {
    'tear': ('ghast', 'tear'), 'feint': ('ghast', 'decoy'), 'salvo': ('ghast', 'cinder'),
    'pad': ('slime', 'spring'), 'blob': ('slime', 'gel'), 'hop_blob': ('slime', 'gel'),
    'magma_blob': ('magma_cube', 'gel'), 'bank': ('elder_guardian', 'prism'),
    'scrap': ('iron_golem', 'rubble'), 'pearl': ('enderman', 'shard'),
}

VISUALS = {
    'bone_sparks': ('skeleton', 'shard'), 'bone_flight': ('skeleton', 'bone'),
    'bone_splinter_glint_060': ('skeleton', 'fletch'), 'fuse_spark': ('creeper', 'engine'),
    'powder_blast': ('creeper', 'mine'), 'blaze_furnace': ('blaze', 'furnace'),
    'tide_splash': ('drowned', 'wave'), 'drowned_hit': ('drowned', 'trident'), 'ocean_ring': ('elder_guardian', 'tide'),
    'prism_ray': ('elder_guardian', 'prism'), 'ender_mark': ('ender_dragon', 'shard'),
    'ender_ring': ('ender_dragon', 'spiral'), 'enderman_cargo_060': ('enderman', 'shard'),
    'enderman_offense_060': ('enderman', 'seam'), 'rot_bite': ('zombie', 'fang'),
    'horde_call': ('zombie', 'grave'), 'piglin_bolt_060': ('piglin', 'bolt'),
    'piglin_warrant_060': ('piglin', 'warrant'), 'piglin_purse_060': ('piglin', 'coin'),
    'silverfish_hit': ('silverfish', 'strata'), 'sculk_wave': ('warden', 'sonar'),
    'sonic_trace': ('warden', 'beam'), 'black_bloom': ('wither', 'storm'), 'crown_chord': ('wither', 'spiral'),
}

RUNTIME_VISUALS = {'pillager_scatter_hit': ('pillager', 'bolt'),
                   'pillager_finale_blast': ('pillager', 'lightning')}

ORBIT = {'orbit', 'spiral', 'furnace', 'storm', 'yin', 'coin', 'hoard', 'chain'}
RISE = {'palisade', 'grave', 'wall', 'tide', 'court', 'prism', 'rubble', 'bamboo', 'thicket',
        'strata', 'spring', 'tundra', 'caldera', 'camp'}
THRUST = {'bolt', 'needle', 'lance', 'beam', 'trident', 'hand', 'horn', 'spur', 'tether'}
SHELL = {'shell', 'carapace', 'parry', 'honey', 'warrant', 'sac', 'shield_gate'}
RUPTURE = {'cross', 'fissure', 'seam', 'crater', 'mine', 'sonar', 'vortex', 'web', 'rally'}
WINGS = {'wings', 'gust', 'dive', 'mist', 'wave', 'leap', 'fletch', 'frenzy'}


class Model:
    def __init__(self):
        self.elements = []

    def box(self, x, y, z, w, h, d, swatch=2, angle=0, axis='y'):
        # Arguments describe a centered box in model units, with y=0 at its base.
        if abs(angle) == 90 and axis == 'y':
            w, d, angle = d, w, 0
        assert angle in (-45, -22.5, 0, 22.5, 45)
        low = [x - w / 2 + 8, y + 8, z - d / 2 + 8]
        high = [low[0] + w, low[1] + h, low[2] + d]
        assert all(-16 <= n <= 32 for n in low + high)
        uv = [swatch * 2 + .15, .4, swatch * 2 + 1.85, 15.6]
        face = {'texture': '#mat', 'uv': uv}
        part = {'from': [round(n, 3) for n in low], 'to': [round(n, 3) for n in high],
                'faces': dict.fromkeys(('north', 'south', 'east', 'west', 'up', 'down'), face)}
        if angle:
            part['rotation'] = {'angle': angle, 'axis': axis, 'origin': [x + 8, y + 8, z + 8]}
        self.elements.append(part)

    def bounded(self):
        points = []
        for item in self.elements:
            rot = item.get('rotation')
            for mask in range(8):
                point = [item['to' if mask & 1 << i else 'from'][i] for i in range(3)]
                if rot:
                    angle = math.radians(rot['angle'])
                    u, v = {'x': (1, 2), 'y': (2, 0), 'z': (0, 1)}[rot['axis']]
                    a, b = point[u] - rot['origin'][u], point[v] - rot['origin'][v]
                    point[u] = rot['origin'][u] + a * math.cos(angle) - b * math.sin(angle)
                    point[v] = rot['origin'][v] + a * math.sin(angle) + b * math.cos(angle)
                points.append(point)
        return [round((edge(point[i] for point in points) - 8) / 16, 4)
                for edge in (min, max) for i in range(3)]


def band(m, radius, y, height, thickness, material, count=8):
    for i in range(count):
        angle = math.tau * (i + .5) / count
        m.box(radius * math.cos(angle), y, radius * math.sin(angle), .64 * radius,
              height, thickness, material, (45 - i * 45) % 180 - 90 if count == 8 else 0)


def model(motif, variant=0):
    m = Model()
    box = m.box
    if motif == 'bone':
        box(0, -1, -2, 4, 2, 5, 2)
        for side in (-1, 1):
            box(side * 3, -.8, -.4, 4.4, 1.6, 2.4, 3, side * -45)
            box(side * 5.4, -.6, 2, 2.4, 1.2, 3, 4, side * -22.5)
            box(side * 6.1, -.45, 3.5, 1.5, .9, 1.6, 2)
    elif motif in THRUST:
        shaft = 2 if motif in {'beam', 'tether'} else 1
        box(0, -shaft / 2, -.4, shaft, shaft, 14, 3)
        box(0, -.85, 6.6, 2.6 if motif in {'trident', 'lance', 'hand'} else 1.6, 1.7, 3, 4)
        for side in (-1, 1):
            if motif in {'trident', 'beam', 'tether', 'hand'}:
                box(side * 2.4, -.6, 2.4, 1.1, 1.2, 8, 2)
                box(side * 2.4, -.9, 6.5, 1.35, 1.8, 3.5, 4)
            else:
                box(side * 1.15, -.5, -5.7, 1.9, 1, 3.8, 1, side * 22.5)
        if motif == 'beam':
            for z, radius in ((-5.25, 2.15), (-.3, 2.78), (4.65, 3.42)):
                for i in range(8):
                    angle = (i + .5) * math.pi / 4
                    turn = (i * 45 + 45) % 180 - 90
                    width, height = (1.47, .38) if abs(turn) != 90 else (.38, 1.47)
                    box(math.cos(angle) * radius, math.sin(angle) * radius, z, width, height, .64, 4,
                        0 if abs(turn) == 90 else turn, 'z')
        elif motif in {'tether', 'horn', 'spur'}:
            for z in (-5.0, -.5, 4):
                box(0, -.75, z, 6 if motif == 'beam' else 3.2, 1.5, .6, 4)
    elif motif in {'fang', 'claws', 'slash', 'axe', 'execution'}:
        for i in range(3):
            x, z = (i - 1) * 4.5, 3.2 - abs(i - 1) * 1.3
            height = 2 if motif in {'slash', 'claws'} else 4
            box(x, -1, z, 3, height, 5.8, 2, (i - 1) * 22.5)
            box(x, height - 1, z + 1.8, 1.5, 1.4, 3.0, 4, (i - 1) * 22.5)
        if motif in {'axe', 'execution'}:
            box(0, -1.5, -3.8, 1.7, 1.5, 11.5, 1)
            box(0, -1.0, 3.7, 14, 1.8, 1.2, 3)
    elif motif in {'skull', 'fist', 'tear', 'gel', 'pollen', 'cinder', 'shard', 'ice', 'lightning', 'engine'}:
        if motif == 'skull':
            box(0, -2.8, 0, 7, 5.6, 5, 1)
            box(0, 2.2, 0, 7.8, 1.2, 5.8, 2)
            box(0, -4.2, 1, 5.4, 1.7, 4.2, 3)
            for sides in (-1, 1):
                box(sides * 1.95, -.7, 2.55, 1.75, 1.35, .5, 4)
                box(sides * 1.3, -3.2, 3.1, .65, .85, .5, 4)
        elif motif == 'lightning':
            for i in range(5):
                box((-1) ** i * 1.25, -.9 + i * .4, i * 3 - 6, 3, 1.1, 4.4, 3 + i % 2, (-1) ** i * 45)
        elif motif == 'tear':
            for i, width in enumerate((2, 4, 6.5, 5, 2)):
                box(0, i * 1.3 - 3, i * -.33, width, 1.3, width * .86, 2 + i % 3)
        elif motif == 'gel':
            for i, width in enumerate((4.5, 6.35, 8.2, 7.3, 5.65)):
                box(i * .16, i * 1.03 - 2.55, 0, width, 1.04, width * .93, min(4, 1 + i))
            for i in range(5):
                angle = i * math.tau / 5
                x,z = math.cos(angle) * 5.25, math.sin(angle) * 5.25
                box(x, -.82 + i * .42, z, .96 + i * .11, .52 + i * .14, 1.23, 3 + i % 2, 22.5)
        elif motif == 'fist':
            box(0, -1.92, -3.12, 4.7, 3.84, 6.24, 1)
            box(0, -2.21, 2.06, 7.5, 4.6, 5.86, 2)
            for i in range(4):
                box((i - 1.5) * 1.62, .16, 5.42, 1.28, 1.82, 2.42, 4)
            box(-3.82, -1.42, 3.12, 1.65, 2.52, 2.6, 3, 22.5)
        else:
            radius = 3
            box(0, -radius, 0, radius * 2, radius * 1.65, radius * 2, 1, 22.5)
            box(0, radius * .65, 0, radius * 1.65, 1.5, radius * 1.65, 3, 22.5)
            for i in range(4):
                angle = i * math.pi / 2
                tall = 3.4 if motif in {'ice', 'engine', 'shard'} else 1.8
                box(math.sin(angle) * radius, -1, math.cos(angle) * radius, 1.8, tall, 2.15, 4,
                    22.5 if i % 2 else -22.5, 'z')
    elif motif in SHELL:
        # Separate the plates so the costume always remains readable through the gaps.
        height = 5 if motif == 'carapace' else 3.6
        for side in (-1, 1):
            box(side * 6, -height / 2, 0, .8, height, 5.5, 2)
            box(side * 4.9, 0, 4.5, 2.2, 1.1, 1, 4, side * 45)
            box(side * 4.9, -2, -4.5, 2.2, 1.1, 1, 3, side * -45)
        band(m, 5.6, -height / 2, .55, .7, 3)
        band(m, 5.6, height / 2, .55, .6, 4)
        if motif == 'honey':
            for y in (-1, 1):
                box(0, y, 5.6, 2.2, 1.1, .6, 3, 45, 'z')
    elif motif in ORBIT:
        count = 5 if motif in {'storm', 'hoard'} else 4
        for i in range(count):
            angle = math.tau * i / count
            x, z = math.cos(angle) * 5.6, math.sin(angle) * 5.6
            height = 4.5 if motif in {'furnace', 'storm'} else 1.65
            box(x, -height / 2 + (i % 2) * 1.3, z, 2.8, height, 2.8, 1 + i % 2, 22.5)
            box(x, height / 2 + (i % 2) * 1.3, z, 1.75, 1.05, 1.75, 4, 45)
        if motif in {'yin', 'coil', 'hoard', 'furnace'}:
            band(m, 3.7, -.15, .3, .48, 2)
    elif motif in WINGS:
        for side in (-1, 1):
            for i in range(4):
                z = -2.4 + i * .95 if motif in {'dive', 'fletch'} else i * 1.2
                box(side * (1.4 + i * 1.55), -.38 + i * .27, z, 2.05, .68, 5 - i * .58,
                    min(4, 1 + i), side * 22.5)
        if motif in {'waves', 'mist', 'gust', 'wave'}:
            box(0, -.55, -1.65, 11, .35, 1, 2)
    elif motif in RISE:
        if motif == 'wall':
            for i in range(-2, 3):
                box(i * 3.05, -2.5, 0, 2.82, 6 - abs(i) * .7, .65, 2)
                box(i * 3.05, 3.5 - abs(i) * .7, 0, 2.9, .48, .82, 4)
                for y in (-1.5, .65):
                    box(i * 3.05, y, -.47, 2.6, .42, .35, 3, 22.5, 'z')
        elif motif in {'grave', 'bamboo', 'thicket', 'rubble', 'strata', 'palisade', 'tundra', 'camp', 'caldera', 'court', 'prism'}:
            for i in range(8):
                angle = i * math.pi / 4
                x, z = math.sin(angle) * 6.15, math.cos(angle) * 6.15
                height = 1.5 + (i * 3 % 5) * .64
                if motif in {'bamboo', 'thicket', 'palisade'}:
                    height += 1.65
                width = 1.3 if motif in {'bamboo', 'thicket', 'prism', 'tundra'} else 2.2
                box(x, 0, z, width + .65, .65, width + .65, 1, 22.5)
                box(x, .48, z, width, height, width, 2 + i % 2, 22.5 if i % 2 else 0)
                box(x, .48 + height, z, width * .63, .85, width * .63, 4, 45)
            if motif in {'grave', 'palisade', 'camp', 'prism', 'caldera', 'strata'}:
                box(0, 0, 0, 3.7, 3.65, 3.7, 1, 45)
                box(0, 3.65, 0, 1.55, 1.75, 1.55, 4, 45)
        else:
            band(m, 5.6, 0, .62, 1.3, 2)
            box(0, 0, 0, 7, 1.1, 7, 1, 45)
            band(m, 3.4, 1.1, .4, .38, 4)
    elif motif in RUPTURE:
        if motif in {'cross', 'fissure', 'seam'}:
            for d in (-1, 1):
                for i in range(1, 5):
                    box((i % 2) * .5 * d, 0, d * (i * 1.6), 1.2 + i * .3, .25, 2.4, 2 + i % 3, (-1)**i * 22.5)
                    if motif == 'cross':
                        box(d * (i * 1.6), 0, (i % 2) * .5 * d, 2.4, .25, 1.2 + i * .3, 2 + i % 3, (-1)**i * 22.5)
        else:
            band(m, 6.1, 0, .35, .85, 3)
            band(m, 3.6, .07, .3, .7, 2)
            for i in range(8):
                radians = i * math.pi / 4
                radius = 5.9 if motif in {'crater', 'sonar', 'rally'} else 3.6
                box(math.sin(radians) * radius, .23, math.cos(radians) * radius,
                    1.1 if motif == 'web' else 1.55, .8, 3.55 if motif == 'web' else 1.9, 4,
                    (i * 45 + 45) % 180 - 90)
            if motif == 'mine':
                box(0, .4, 0, 4.4, 2.1, 4.4, 1, 45)
                box(0, 2.5, 0, 1.8, .58, 1.8, 4, 45)
    elif motif in {'decoy', 'tunnel'}:
        for side in (-1, 1):
            box(side * 4, -.8, 1.8, 1.2, 4, 1.2, 2)
            box(side * 3, 1.4, 0, 2.6, 2, 2, 3, side * 22.5)
        box(0, 3, 0, 4.6, 2.6, 3.1, 3)
        box(0, 3.8, 1.5, 1,.6,.53,4)
    else:
        raise ValueError(f'Unknown skill motif {motif}')
    if variant:
        # Alternate forms retain their silhouette and add a recognizable offset accent.
        side = -1 if variant % 2 else 1
        box(side * (3.2 + variant % 4), 1.1, -2, .85, 1.1 + variant % 3, 2, 4, side * 22.5)
    return m


def rgb(hex_color):
    return tuple(bytes.fromhex(hex_color))


def png(first, second, glow=None):
    base, light = rgb(first), rgb(second)
    interpolated = lambda t: tuple(round(a * (1 - t) + b * t) for a, b in zip(base, light))
    swatches = [tuple(round(x * .46) for x in base), base, interpolated(.35), interpolated(.72), light,
                rgb(glow) if glow else interpolated(.92), base, light]
    data = bytearray()
    for y in range(32):
        data.append(0)
        for x in range(64):
            color = swatches[x // 8]
            value = (4 if y % 8 == 0 else -2 if y % 8 == 7 else 0) + (x * 5 + y * 11) % 7 - 3
            data.extend(max(0, min(255, c + value)) for c in color)
    def chunk(kind, contents):
        return struct.pack('>I', len(contents)) + kind + contents + struct.pack('>I', zlib.crc32(kind + contents))
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 64, 32, 8, 2, 0, 0, 0)) \
        + chunk(b'IDAT', zlib.compress(data)) + chunk(b'IEND', b'')


def profile(motif, selector, color, mesh, slot):
    motion = ('rise' if motif in RISE else 'orbit' if motif in ORBIT else 'wing' if motif in WINGS
              else 'thrust' if motif in THRUST else 'shatter' if motif in RUPTURE else 'coil' if motif == 'bone' else 'pulse')
    form = ('spread' if motif in WINGS else 'brace' if motif in SHELL | RISE else 'reach' if motif in THRUST
            else 'charge' if motif in ORBIT | RUPTURE else 'swing')
    return {'selector': selector, 'motion': motion, 'motif': motif, 'color': '#' + color.upper(), 'bounds': mesh.bounded(),
            'grounded': motif in RISE | RUPTURE, 'form': form, 'weight': .84 if slot == 4 else .60}


def ring_piece(motif):
    m = Model()
    box = m.box
    if motif == 'caldera':
        for i, width in enumerate((5.4, 4.8, 3.1, 1.5)):
            box(0, i * .95, 0, width, 1.06, width * .72, 1 + i, 22.5 if i % 2 else 0)
        box(1.6, .63, .9, 1.52, .4, 2.0, 4, 22.5)
    elif motif == 'tundra':
        for i, (x, z, h) in enumerate(((0, -.25, 4.7), (1.6, .8, 2.45), (-1.75, .65, 3.05))):
            box(x, 0, z, 1.85, h, 1.65, 2 + i, (i - 1) * 22.5, 'z')
            box(x, h, z, 1.15, .74, .98, 4, 22.5)
    else:
        box(0, 0, 0, 6.4, .24, 2.2, 1, 22.5)
        box(0, .16, 0, 6, .33, 1.15, 3, 22.5)
        box(0, .43, .28, 4.1, .31, .53, 4, 22.5)
    return m


def shield(name):
    m = Model()
    box = m.box
    if name == 'universal':
        # Two open rings with folded white edges and no sheet of solid faces in front of the player.
        for i in range(8):
            angle = i * math.pi / 4
            x, z = math.cos(angle) * 7, math.sin(angle) * 7
            for y, shrink, lean in ((-6, .8, -22.5), (2.8, .83, 22.5)):
                box(x * shrink, y, z * shrink, 1.03, 3.3, 1.03, 4, lean, 'z' if i % 4 < 2 else 'x')
            box(x, -3, z, .52, 6, .52, 2)
        band(m, 6, -6, .24, .45, 3)
        band(m, 6, 5.55, .24, .45, 4)
    elif name == 'physical':
        for i in range(6):
            angle = i * math.tau / 6
            x, z = math.cos(angle) * 6.8, math.sin(angle) * 6.8
            rotation = (-45, 0, 45)[i % 3]
            box(x, -3.25, z, 2.55, 6.55, 1.03, 1, rotation)
            box(x, -2.4, z, 3.1, 4.8, 1.38, 2, rotation)
            box(x, -1.95, z, 2.75, 3.9, 1.95, 3, rotation)
            box(x, .95, z, 2.0, .44, 2.23, 4, rotation)
    elif name == 'magic':
        for i in range(8):
            angle = i * math.pi / 4
            x, z = math.cos(angle) * 6.6, math.sin(angle) * 6.6
            y = -.85 + (i % 2) * 3.25
            box(x, y - 2.3, z, 1.65, 4.6, 1.65, 2, 22.5)
            box(x, y - .92, z, 2.0, 1.84, 2.0, 4, 45)
        band(m, 6.6, -4.25, .35, .53, 3)
    elif name == 'black':
        for i in range(4):
            angle = (i + .5) * math.tau / 4
            x, z = math.cos(angle) * 7.2, math.sin(angle) * 7.2
            box(x, -5.8, z, 3.0, 11, 3.0, 0, 45)
            box(x, -2.0, z, 3.25, 3.7, 3.25, 1, 45)
            box(x, -1.05, z, 3.48, .39, 3.48, 5, 45)
            box(x, .13, z, 2.55, 1.12, 2.55, 5, 45)
        band(m, 6.3, -5.9, .36, .64, 5)
        band(m, 6.3, 5, .48, .69, 2)
    elif name == 'spell':
        # A gold-white cutout diamond leaves the hit return and the protected entity visible.
        for side in (-1, 1):
            for quadrant in (-1, 1):
                for step in range(4):
                    x = side * (1 + step * 1.13)
                    y = quadrant * (5.2 - step * 1.25)
                    box(x, y, 3.3, 1.16, 1.16, .64, 4 if step % 2 else 3)
            box(side * 5.3, .7, 3.3, 1.2, 1.2, .74, 4, 45, 'z')
        box(0, 6, 3.3, 1.32, 1.32, .9, 4, 45, 'z')
        box(0, -6, 3.3, 1.16, 1.16, .76, 3, 45, 'z')
        band(m, 5.3, -4.3, .23, .46, 2)
    elif name == 'projectile':
        # A tapered vertical arc marks the blocking plane without filling the aim point.
        for i in range(11):
            angle = math.radians(55 + i * 25)
            x, y = 5.75 * math.cos(angle), 5.25 * math.sin(angle)
            box(x, y, 2.2, 1.45, 1.45, .75, 3 if i % 2 else 4, 22.5 * ((i % 3) - 1), 'z')
            box(x * .84, y * .86, 2.7, 1.12, 1.08, .52, 2 if i % 2 else 4)
        box(5.6, -.73, 2.8, .7, .73, .5, 4, 45, 'z')
        box(-5.6, -.73, 2.8, .7, .73, .5, 4, 45, 'z')
    else:
        raise ValueError(f'Unknown shield {name}')
    return m


def same_baked_rotation_origins(left, right):
    def normalize(value):
        result = dict(value)
        result['elements'] = []
        for element in value.get('elements', []):
            part = dict(element)
            if 'rotation' in part and 'origin' in part['rotation']:
                part['rotation'] = dict(part['rotation'])
                # Minecraft bakes rotation origins as Vector3f; ignore only identical float32 encodings.
                part['rotation']['origin'] = [struct.unpack('<f', struct.pack('<f', number))[0]
                                              for number in part['rotation']['origin']]
            result['elements'].append(part)
        return result
    return normalize(left) == normalize(right)


def prune_retired_statuses(manifest, catalog, retired_ids):
    """Only remove reviewed retired private statuses from this legacy index."""
    result = deepcopy(manifest)
    retired = set(retired_ids) - set(catalog['buffs'])
    result['statuses'] = {key: value for key, value in result.get('statuses', {}).items()
                          if key not in retired}
    return result


def generate(check):
    catalog = {path.stem: json.loads(path.read_text(encoding='utf-8')) for path in sorted(CATALOG.glob('*.json'))}
    if catalog.keys() != HEROES.keys():
        raise SystemExit(f'Hero motifs must cover catalog exactly: {sorted(catalog.keys() ^ HEROES.keys())}')
    bad = []
    generated = set()
    baked_equivalences = 0
    def emit(relative, data):
        nonlocal baked_equivalences
        dest = ASSETS / relative
        generated.add(dest)
        model_data = data if isinstance(data, dict) and relative.startswith('models/item/fx/v6/') else None
        if not isinstance(data, bytes):
            data = (json.dumps(data, ensure_ascii=False, separators=(',', ':')) + '\n').encode()
        if dest.exists():
            previous = dest.read_bytes()
            if previous == data:
                return
            if model_data is not None:
                try:
                    if same_baked_rotation_origins(json.loads(previous), model_data):
                        baked_equivalences += 1
                        return
                except (ValueError, TypeError, KeyError, OverflowError, struct.error):
                    pass
        if check:
            bad.append(relative)
        else:
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes(data)

    def item(selector, texture, mesh):
        assert 1 <= len(mesh.elements) <= 64
        emit(f'items/{selector}.json', {'model': {'type': 'minecraft:model', 'model': f'mobarena:item/{selector}'}})
        emit(f'models/item/{selector}.json', {'ambientocclusion': False,
             'textures': {'mat': f'mobarena:item/{texture}', 'particle': '#mat'}, 'elements': mesh.elements})

    skills = {}
    for hero, (base, accent, motifs) in HEROES.items():
        motif_list = motifs.split()
        texture = f'fx/v6/{hero}'
        emit(f'textures/item/{texture}.png', png(base, accent))
        # Shared for this hero's actual registered impacts, rather than a full second cast model.
        chip = Model()
        chip.box(0, -.62, 0, 2.2, 1.24, 3.25, 2, 22.5, 'x')
        chip.box(0, .32, .75, 1.35, .48, 1.85, 4)
        item(f'fx/v6/{hero}/chip', texture, chip)
        authored = {}
        for i, (skill, rule) in enumerate(catalog[hero]['skills'].items()):
            slot = rule.get('slot', 0)
            motif = VARIANTS.get(skill, motif_list[max(1, min(4, slot)) - 1])
            # Recalls, alternate-slot casts and automatic reactions use an accent in their mesh.
            alt = i + 1 if rule.get('trigger', '') != 'cast' else 0
            ring = rule.get('area', {}).get('shape') == 'ring' and motif != 'palisade'
            mesh = ring_piece(motif) if ring else model(motif, alt)
            selector = f'fx/v6/{hero}/{skill}'
            item(selector, texture, mesh)
            authored[skill] = profile(motif, selector, accent, mesh, slot)
            if ring:
                authored[skill]['ringPiece'] = True
            if rule.get('travel', {}).get('finishRadius', 0) > 0:
                terminal = selector + '_finish'
                item(terminal, texture, model('crater'))
                authored[skill]['terminal'] = terminal
        skills[hero] = authored

    for name, (base, accent, glow) in SHIELDS.items():
        path = f'fx/v6/shield/{name}'
        emit(f'textures/item/{path}.png', png(base, accent, glow))
        item(path, path, shield(name))

    for name, (owner, motif) in OBJECTS.items():
        item(f'fx/v6/object/{name}', f'fx/v6/{owner}', model(motif))

    summons = []
    for hero, profession in catalog.items():
        if any(effect.get('type') == 'summon' for rule in profession['skills'].values() for effect in rule.get('effects', [])):
            item(f'fx/v6/{hero}/summon', f'fx/v6/{hero}', model('fletch' if hero == 'chicken_jockey' else 'rally'))
            summons.append(hero)

    statuses = {}
    controls = {'root': 'shell', 'grounded': 'strata', 'sleep': 'mist', 'stun': 'orbit', 'airborne': 'wings',
                'grab': 'carapace', 'suppression': 'court', 'tether': 'ring', 'blind': 'mist', 'silence': 'honey',
                'fear': 'skull', 'taunt': 'horn', 'charm': 'orbit', 'slow': 'tide', 'disarm': 'parry',
                'ignite': 'cinder', 'poison': 'gel', 'wither': 'shard', 'armor_break': 'fissure', 'mr_break': 'shard'}
    for path in sorted(STATUSES.glob('*.json')):
        rule = json.loads(path.read_text(encoding='utf-8'))
        key, kind = path.stem, rule.get('kind')
        mechanic = rule.get('mechanic')
        if kind == 'form' or mechanic in {'invisible', 'camouflage'} or key == 'enderman_offended_060':
            continue
        motif = controls.get(mechanic, 'shard' if kind == 'mark' else 'orbit' if kind == 'buff' else 'slash')
        if motif == 'ring':
            motif = 'tide'
        placement = ('head' if kind == 'mark' or mechanic in {'stun', 'sleep', 'charm', 'fear'} else
                     'ground' if mechanic in {'grounded', 'slow'} else 'body')
        accent = rule.get('color', '#BDC5C9').removeprefix('#')
        base = ''.join(f'{round(channel * .6):02x}' for channel in rgb(accent))
        selector = f'fx/v6/status/{key}'
        emit(f'textures/item/{selector}.png', png(base, accent))
        item(selector, selector, model(motif))
        statuses[key] = placement

    explicit = {}
    def visual(key, owner, motif):
        selector = f'fx/v6/visual/{key}'
        mesh = model(motif)
        item(selector, f'fx/v6/{owner}', mesh)
        explicit[key] = profile(motif, selector, HEROES[owner][1], mesh, 0)

    for hero, profession in catalog.items():
        for rule in profession['skills'].values():
            for effect in rule.get('effects', []):
                if effect.get('type') != 'visual':
                    continue
                key = effect['key']
                if key in explicit:
                    continue
                owner, motif = VISUALS.get(key, (hero, 'shard'))
                visual(key, owner, motif)
    for key, (owner, motif) in RUNTIME_VISUALS.items():
        if not (STATUSES.parent / 'visuals' / f'{key}.json').is_file():
            raise ValueError(f'Missing runtime visual definition: {key}')
        visual(key, owner, motif)

    emit('v6_skill_effects.json', {'skills': skills, 'objects': list(OBJECTS), 'shields': list(SHIELDS),
          'visuals': explicit, 'summons': summons, 'statuses': statuses})
    # These three namespaces are wholly derived from the recipe. Drop variants retired from the catalog.
    for directory, extension in (('items/fx/v6', '.json'), ('models/item/fx/v6', '.json'), ('textures/item/fx/v6', '.png')):
        root = ASSETS / directory
        for stale in sorted(set(root.rglob(f'*{extension}')) - generated):
            if check:
                bad.append(str(stale.relative_to(ASSETS)))
            elif stale.resolve().is_relative_to(root.resolve()):
                stale.unlink()
    if bad:
        raise SystemExit(f'{len(bad)} missing/stale derived files: {bad[:8]}')
    print(f'{len(skills)} heroes, {sum(map(len, skills.values()))} skill meshes and styles, '
          f'{len(HEROES)} impact meshes, {len(SHIELDS)} shield meshes, {len(OBJECTS)} object meshes, '
          f'{len(explicit)} explicit effect cues, {len(summons)} summon cues, {len(statuses)} state meshes')
    if baked_equivalences:
        print(f'{baked_equivalences} model rotation origins verified with identical baked float32 values; existing JSON preserved')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='check generated files without writing')
    parser.add_argument('--prune-retired-statuses', action='store_true',
                        help='Only prune audited retired private status entries; generate no meshes')
    args = parser.parse_args()
    if args.prune_retired_statuses:
        if args.check:
            parser.error('--prune-retired-statuses cannot be combined with --check')
        import sys
        sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'tools'))
        from v9_copy_cleanup import RETIRED_PRIVATE_STATUSES
        current = json.loads((STATUSES.parent / 'catalog/default.json').read_text(encoding='utf-8'))
        path = ASSETS / 'v6_skill_effects.json'
        previous = json.loads(path.read_text(encoding='utf-8'))
        updated = prune_retired_statuses(previous, current, RETIRED_PRIVATE_STATUSES)
        if updated != previous:
            path.write_text(json.dumps(updated, ensure_ascii=False, separators=(',', ':')) + '\n',
                            encoding='utf-8')
        print(f"Pruned {len(previous.get('statuses', {})) - len(updated['statuses'])} retired status entries; no meshes generated")
    else:
        generate(args.check)
