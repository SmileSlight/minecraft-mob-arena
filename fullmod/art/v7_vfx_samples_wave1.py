"""V7 monster-native skill meshes: the four samples and the first monster wave.

Authored from the original, unmodified v7 VFX and skill-form JPEGs. Coordinates
are metres, Y-up. Fitted footprints deliberately remain in the server area frame;
projectiles and one-target contacts stay in unit/link space. End-of-lease smoke,
ash and broken fragments provide dissipation within the six runtime stages.
"""

import copy
import math

from vfx_scene_primitives import Mesh, layer, scene


HEROES = {hero: f'docs/art-concepts-v7-monsters/skill-vfx/{stem}-monster-vfx.jpg'
          for hero, stem in {
              'creeper': '03-creeper', 'ender_dragon': '04-ender-dragon',
              'wither': '05-wither', 'elder_guardian': '06-elder-guardian',
              'blaze': '09-blaze', 'charged_creeper': '11-charged-creeper',
              'ghast': '15-ghast', 'ravager': '25-ravager',
          }.items()}

SKILLS = {
    'creeper': {'fuse', 'spark', 'leap', 'defuse', 'overload', 'anger_hit', 'anger_hurt', 'detonation_refund'},
    'ender_dragon': {'crystal', 'breath', 'landed_jaws', 'sweep', 'seam', 'glide', 'cloud', 'crystal_followup'},
    'wither': {'armor', 'skull', 'chorus_skull', 'brand', 'ward', 'chorus_break', 'storm'},
    'elder_guardian': {'spines', 'ray', 'reef', 'warding_tide', 'sanctum', 'spine_guard'},
    'blaze': {'cage', 'salvo', 'updraft', 'stoke', 'furnace', 'heat_indicator_v6'},
    'charged_creeper': {'fuse', 'spark', 'leap', 'defuse', 'overload', 'anger_hit', 'anger_hurt'},
    'ghast': {'return_to_sender', 'tear', 'feint', 'updraft', 'salvo', 'cry_guard'},
    'ravager': {'cracks', 'uppercut', 'poppy', 'repair', 'watch', 'momentum_attack', 'momentum_skill'},
}

WHITE, IVORY = '#FFFFED', '#DDD5BC'
OBSIDIAN, MAGENTA, AMETHYST = '#302438', '#F1A4FF', '#9B43D5'
CHAR, ASH, BLUE = '#29292C', '#777576', '#7FD3FF'
GOLD, FIRE, RED = '#FFD56B', '#F07A20', '#B72E3E'
CYAN, TEAL, MOSS = '#99F5FF', '#4BBCAE', '#92CE43'


def _entry(hero, features, **stages):
    return scene(HEROES[hero], features, **stages)


def _floor(rule):
    return (0, -float((rule.get('area') or {}).get('originHeight', 0)), 0)


def _blocks_arc(color, radius=.9, y=.06, start=0, end=360, count=24,
                axis='y', center=(0, 0, 0), size=.09, material='energy', alpha=1):
    """Separated voxel teeth, visibly different from an unbroken shader annulus."""
    mesh = Mesh(color, material, alpha)
    for i in range(count):
        a = math.radians(start + (end - start) * i / max(1, count - (end - start != 360)))
        x, yy, z = math.sin(a) * radius, y, math.cos(a) * radius
        if axis == 'z':
            x, yy, z = x, z, y
        mesh.box(x + center[0], yy + center[1], z + center[2], size, size, size,
                 rotation=(0, math.degrees(a), 0))
    return mesh


def _chips(color, count=12, radius=.8, y=.2, size=.08, material='solid', alpha=1):
    return Mesh(color, material, alpha).debris(count, radius, y, size=size)


def _shards(color, count=12, radius=.8, y=.2, size=.1):
    mesh = Mesh(color, 'glass', .75)
    for i in range(count):
        a = i * 2.399963
        r = radius * (.5 + .5 * (i % 5) / 4)
        mesh.shard(math.sin(a) * r, y + .13 * (i % 3), math.cos(a) * r,
                   size, size * (2 + i % 3), size, rotation=(i * 17, i * 31, 25))
    return mesh


def _fan(rule, color, y=.04):
    half = math.radians(float((rule.get('area') or {}).get('angle', 80)) / 2)
    points = [(math.sin(-half + 2 * half * i / 24), y,
               math.cos(-half + 2 * half * i / 24)) for i in range(25)]
    return Mesh(color, 'rune').line([(0, y, 0)] + points + [(0, y, 0)], .018)


def _lane(color):
    return Mesh(color, 'rune').line([(-1, .04, -1), (-1, .04, 1), (1, .04, 1),
                                     (1, .04, -1), (-1, .04, -1)], .021)


def _cross(rule, color, smoke=False):
    area = rule.get('area') or {}
    half = float(area.get('radius', .9)) / max(.01, float(area.get('length', 5)))
    mesh = Mesh(color, 'energy')
    for i in range(4):
        a = math.pi * i / 2
        u, v, sx, sz = math.sin(a), math.cos(a), math.cos(a), -math.sin(a)
        for j in range(7):
            t = j / 7
            mesh.box(u * t, .05, v * t, half * .52, .075, half * .52,
                     WHITE if j % 3 == 0 else color)
        mesh.line([(u * t, .07, v * t) for t in (0, .25, .5, .75, .99)], half * .25)
        for side in (-1, 1):
            mesh.line([(u * .92 + sx * half * side, .04, v * .92 + sz * half * side),
                       (u * .68, .04, v * .68)], .025)
        if smoke:
            for j in range(3):
                mesh.box(u * .77, .4 + j * .42, v * .77, .08 + j * .025, .3,
                         .08 + j * .025, '#D4D3C6', 'smoke', .45 - j * .1)
    return mesh


def _cross_border(rule, color):
    area = rule.get('area') or {}
    r = float(area.get('radius', .9)) / max(.01, float(area.get('length', 5)))
    xy = [(-r, -1), (r, -1), (r, -r), (1, -r), (1, r), (r, r), (r, 1),
          (-r, 1), (-r, r), (-1, r), (-1, -r), (-r, -r), (-r, -1)]
    return Mesh(color, 'rune').line([(x, .035, z) for x, z in xy], .018)


def _lightning(color=CYAN, vertical=False):
    points = [(0, 0, -1), (-.13, .025, -.72), (.1, -.035, -.4), (-.1, .02, -.05),
              (.12, -.02, .27), (-.07, .035, .62), (0, 0, 1)]
    if vertical:
        points = [(x, (z + 1) * 2.8, y) for x, y, z in points]
    mesh = Mesh(color, 'energy').tube(points, .055 if vertical else .035)
    mesh.line(points, .014, WHITE)
    for i in (1, 3, 5):
        x, y, z = points[i]
        mesh.line([(x, y, z), (x + (-1) ** i * .27, y + .18, z + .1),
                   (x + (-1) ** i * .19, y + .31, z + .2)], .015)
    return mesh


def _pressure_shell():
    mesh = Mesh('#D7F4A4', 'glass', .17).sphere(1.08, (0, 1.1, 0), segments=12, rings=6)
    for y, r in ((.3, .7), (1.1, 1.08), (1.9, .7)):
        mesh.extend(_blocks_arc('#E5FFC2', r, y, count=20, size=.045, alpha=.68))
    mesh.ring(1.08, width=.019, axis='z', center=(0, 1.1, 0), color=WHITE, alpha=.5)
    return mesh


def _creeper(skill, rule, charged=False):
    hero = 'charged_creeper' if charged else 'creeper'
    color = CYAN if charged else MOSS
    if skill in {'fuse', 'anger_hit', 'anger_hurt', 'detonation_refund'}:
        circuit = Mesh(color, 'energy')
        for side in (-1, 1):
            circuit.line([(side * .42, .14, .3), (side * .5, .48, .16),
                          (side * .27, .75, .29), (side * .39, 1.1, .2)], .026)
        if charged:
            circuit.extend(_lightning().clone())
        else:
            circuit.box(-.3, 1.65, -.1, .045, .16, .045, FIRE)
            circuit.extend(_chips(GOLD, 7, .48, 1.65, .035, 'energy'))
        mark = Mesh(color, 'rune').glyph('lightning' if charged else 'flame', (0, .55, 0), .23)
        cast = [layer(f'v7-{hero}-{skill}-organic-surface-fractures', circuit, 'flicker', 'actor'),
                layer(f'v7-{hero}-{skill}-rage-foot-teeth', _blocks_arc(FIRE if not charged else '#55B8D2',
                      .65, .05, count=16, size=.045), 'spin', 'actor', speed=.45)]
        if charged and skill == 'anger_hit':
            cast.append(layer('v7-charged-confirmed-static-target-arc', _lightning(), 'flicker', 'link'))
        if skill == 'detonation_refund':
            cast.append(layer('v7-powder-refund-inward-embers', _chips(GOLD, 8, .5, .5, .055, 'energy'), 'recoil', 'actor'))
        return _entry(hero, ['organic fissures, tiny fuse embers and four-foot pressure, no humanoid weapon',
                             f'explicit {skill} proc', 'actual static target link' if charged else 'warm TNT powder chemistry'],
                      cast=cast, impact=[layer(f'v7-{hero}-{skill}-contact-stamp', mark, 'pulse', 'unit'),
                      layer(f'v7-{hero}-{skill}-dissipating-grit', _chips(CHAR, 6, .4, .2, .045), 'shatter', 'unit', delay=.5)])
    if skill == 'spark':
        core = Mesh(WHITE, 'energy').sphere(.22, (0, .4, 0), segments=8, rings=4)
        core.sphere(.5, (0, .4, 0), '#74C8E9' if charged else FIRE, 'energy', .52, segments=10, rings=4)
        shards = _shards('#7DDDE9' if charged else '#A7CF4B', 14, .8, .2, .12)
        if charged:
            # Electric detonation is a branching open discharge, not the powder
            # hero's concentric orange blast recoloured blue.
            core = Mesh(CYAN, 'energy')
            for i in range(6):
                a = math.tau * i / 6
                x, z = math.sin(a), math.cos(a)
                points = [(0, .4, 0), (x * .2, .45, z * .2),
                          (x * .36 - z * .1, .52, z * .36 + x * .1),
                          (x * .58 + z * .06, .37, z * .58 - x * .06),
                          (x * .8, .5, z * .8)]
                core.tube(points, .04).line(points, .015, WHITE)
                core.box(x * .78, .5, z * .78, .12, .12, .12, '#C8FFFF')
                core.line([points[2], (x * .46 - z * .22, .75, z * .46 + x * .22)], .02)
            core.shard(0, .42, 0, .24, .5, .24, WHITE)
            shards = Mesh('#32494D').debris(12, .78, .2, size=.1)
            shards.extend(_chips('#BAFFFF', 12, .72, .45, .055, 'energy'))
        return _entry(hero, ['white-hot core inside charcoal splinters and cold plasma' if charged else
                             'TNT orange-white nucleus inside torn moss-green powder rind',
                             'server-fitted charge radius; no fabricated chain recipients'],
            windup=[layer('v7-detonation-contracting-rind', _blocks_arc(color, .66, .15, count=20), 'recoil', 'actor'),
                    layer('v7-detonation-core-charge', core, 'pulse', 'actor')],
            warning=[layer('v7-detonation-exact-radius-warning', Mesh(color, 'rune').ring(.99, .035, .022), 'pulse', 'fit')],
            cast=[layer('v7-detonation-three-temperature-core', core, 'grow', 'fit'),
                  layer('v7-detonation-charred-organic-rind', shards, 'shatter', 'fit')],
            field=[layer('v7-detonation-low-pressure-front', _blocks_arc(color, .96, .15, count=24, size=.055), 'ripple', 'fit')],
            impact=[layer('v7-detonation-local-white-rupture', _chips(WHITE, 12, .5, .35, .065, 'energy'), 'shatter', 'unit'),
                    layer('v7-detonation-fading-charcoal', _chips(CHAR, 9, .6, .3, .13, 'smoke', .3), 'billow', 'unit', delay=.4)])
    if skill == 'leap':
        trail = Mesh(color, 'energy')
        if charged:
            trail.extend(_lightning())
            for x in (-.52, .52):
                trail.line([(x, .1, -1), (x * .7, .18, -.5), (x, .1, 0), (x * .7, .14, .5), (x, .1, 1)], .04)
            return _entry(hero, ['horizontal stepped high-voltage body lance', 'exact dash lane and real contact static'],
                windup=[layer('v7-thunder-lance-compressed-foot-arcs', _lightning(), 'recoil', 'actor', scale=(.5, .5, .5))],
                warning=[layer('v7-thunder-lance-server-lane', _lane(CYAN), 'pulse', 'fit')],
                cast=[layer('v7-thunder-body-horizontal-plasma', trail, 'sweep', 'fit')],
                field=[layer('v7-thunder-lance-lingering-step-arcs', trail, 'flicker', 'fit', alpha=.45)],
                impact=[layer('v7-thunder-lance-static-split', _lightning(), 'shatter', 'unit', scale=(.3, .3, .35))])
        smoke = Mesh('#E0DDD0', 'smoke', .4)
        for side in (-1, 1):
            points = [(side * .24, .2, .2), (side * .32, .28, -.3), (side * .42, .65, -.9),
                      (side * .4, .85, -1.45)]
            trail.tube(points, .075, FIRE).line(points, .025, WHITE)
            for i in range(5):
                smoke.box(side * (.28 + i * .035), .22 + i * .14, -.25 - i * .29,
                          .2 + i * .035, .16, .18 + i * .04)
        return _entry(hero, ['paired tail-abdomen powder jets with arcing warm-white smoke', 'four-foot landing pressure'],
            windup=[layer('v7-powder-jump-two-nozzle-ignition', _chips(FIRE, 8, .32, .12, .06, 'energy'), 'pulse', 'actor')],
            cast=[layer('v7-powder-jump-paired-orange-jet', trail, 'recoil', 'actor'),
                  layer('v7-powder-jump-paired-white-exhaust', smoke, 'billow', 'actor')],
            impact=[layer('v7-powder-jump-foot-pressure', _blocks_arc(IVORY, .7, .08, count=18, size=.06), 'ripple', 'unit'),
                    layer('v7-powder-jump-falling-ash', _chips(ASH, 9, .6, .25, .08), 'fall', 'unit', delay=.35)])
    if skill == 'defuse':
        if not charged:
            return _entry(hero, ['360-degree transparent white-green close pressure sphere, the sole closed pressure shell',
                                 'burning TNT fuse, soft-control dust shed and air seams'],
                windup=[layer('v7-pressure-shell-fuse-surge', _chips(GOLD, 8, .5, 1.6, .05, 'energy'), 'rise', 'actor')],
                cast=[layer('v7-pressure-shell-complete-organic-capsule', _pressure_shell(), 'grow', 'actor')],
                field=[layer('v7-pressure-shell-breathing-air-seams', _pressure_shell(), 'pulse', 'actor', speed=.35)],
                impact=[layer('v7-pressure-shell-white-green-air-break', _shards('#EBFFD5', 12, .7, .5, .14), 'shatter', 'unit'),
                        layer('v7-pressure-shell-expelled-soft-control-dust', _chips(IVORY, 8, .65, .3, .08, 'smoke', .3), 'rise', 'unit')])
        lattice = Mesh('#273B3D', 'solid')
        for x, y in ((0, .95), (-.33, .95), (.33, .95), (-.16, 1.25), (.16, 1.25), (-.16, .65), (.16, .65)):
            lattice.ring(.19, width=.037, axis='z', segments=6, center=(x, y, .82), material='solid')
        lattice.extend(_blocks_arc(CYAN, .66, 0, count=28, axis='z', center=(0, .95, .85), size=.05))
        steam = Mesh('#DEF9FF', 'smoke', .55)
        for side in (-1, 1):
            for i in range(6):
                steam.box(side * (.24 + i * .09), 1.5 + i * .2, -.2 - i * .1,
                          .09 + i * .027, .16, .09 + i * .027, CYAN if i < 2 else '#F4FFFF', alpha=.55 - i * .06)
        return _entry(hero, ['front open obsidian hexagonal lattice and electric-cyan outer ring',
                             'two backwards copper-tower pressure plumes; organic body remains visible'],
            windup=[layer('v7-thunder-shield-tightening-ground-arcs', _lightning(), 'recoil', 'actor')],
            cast=[layer('v7-thunder-shield-obsidian-cyan-double-face', lattice, 'grow', 'actor'),
                  layer('v7-thunder-shield-two-rear-vent-plumes', steam, 'rise', 'actor')],
            field=[layer('v7-thunder-shield-open-hexagonal-face', lattice, 'flicker', 'actor', speed=.5)],
            impact=[layer('v7-thunder-shield-black-lattice-deflection', _shards('#344A4A', 7, .5, .4, .12), 'shatter', 'unit'),
                    layer('v7-thunder-shield-pressure-dissipation', steam, 'billow', 'unit', alpha=.4, delay=.35)])
    if skill == 'overload':
        rock = _chips('#313638' if charged else '#39372E', 20, .84, .12, .11)
        cast = [layer('v7-overload-four-arm-pressure-trenches', _cross(rule, color, not charged), 'grow', 'field'),
                layer('v7-overload-ground-fracture-ejecta', rock, 'shatter', 'field')]
        fields = [layer('v7-overload-four-arm-lingering-seams', _cross(rule, color, not charged), 'flicker', 'field', speed=.6)]
        if charged:
            cast.append(layer('v7-judgement-vertical-stepped-white-thunderbolt', _lightning(vertical=True), 'flicker', 'unit'))
            fields.append(layer('v7-judgement-vertical-afterbolt', _lightning(vertical=True), 'flicker', 'unit', alpha=.45))
        return _entry(hero, ['exact plus-shaped four trenches with thin return-pressure arrows',
                             'vertical white-cyan thunderbolt and basalt chips' if charged else 'warm-white powder pillars and moss-lit organic fragments'],
            windup=[layer('v7-overload-surface-stress-crystal', Mesh(color, 'rune').glyph('lightning' if charged else 'crystal',
                          (0, 1.1, .4), .45), 'pulse', 'actor')],
            warning=[layer('v7-overload-true-cross-boundary', _cross_border(rule, color), 'pulse', 'field')],
            cast=cast, field=fields,
            impact=[layer('v7-overload-true-damage-contact', _chips(WHITE, 14, .5, .5, .08, 'energy'), 'shatter', 'unit'),
                    layer('v7-overload-fading-ground-char', rock, 'fall', 'unit', delay=.5)])
    return None


def _dragon_shield(color=AMETHYST):
    mesh = Mesh(color, 'glass', .3)
    for y, r in ((.25, .62), (1.05, 1.02), (1.85, .62)):
        mesh.ring(r, y, .03, segments=6)
    for i in range(6):
        a = math.tau * i / 6
        mesh.line([(math.sin(a) * .62, .25, math.cos(a) * .62),
                   (math.sin(a) * 1.02, 1.05, math.cos(a) * 1.02),
                   (math.sin(a) * .62, 1.85, math.cos(a) * .62)], .025)
    return mesh


def _dragon(skill, rule):
    h = 'ender_dragon'
    if skill in {'crystal', 'glide', 'crystal_followup'}:
        shards = _shards(AMETHYST, 12, .9, .3, .15)
        emblem = Mesh(MAGENTA, 'energy').shard(0, 1.2, .45, .42, .85, .22)
        emblem.line([(-.2, 1.45, .58), (.06, 1.21, .58), (-.07, 1.06, .58), (.16, .82, .58)], .025, WHITE)
        if skill == 'crystal_followup':
            return _entry(h, ['real crystal-ready consumption; fractured solid amethyst scale and white cleavage plane'],
                cast=[layer('v7-dragon-ready-scale-consumed', emblem, 'shatter', 'actor')],
                impact=[layer('v7-dragon-followup-real-amethyst-fracture', shards, 'shatter', 'unit'),
                        layer('v7-dragon-followup-cracked-diamond', emblem, 'pulse', 'unit', scale=(.5, .5, .5))])
        return _entry(h, ['six-facet amethyst crystal ward with free floating scale fragments',
                         'white transition facets and folding wingbone traces' if skill == 'glide' else 'low-health crystal nest shield'],
            windup=[layer('v7-dragon-crystal-nest-tightening', _blocks_arc(MAGENTA, .8, .08, count=18, size=.06), 'recoil', 'actor')],
            cast=[layer(f'v7-dragon-{skill}-faceted-ward', _dragon_shield(WHITE if skill == 'glide' else AMETHYST), 'grow', 'actor'),
                  layer(f'v7-dragon-{skill}-free-amethyst-scales', shards, 'orbit', 'actor'),
                  layer(f'v7-dragon-{skill}-fractured-focus', emblem, 'pulse', 'actor')],
            field=[layer(f'v7-dragon-{skill}-nested-hexagonal-facets', _dragon_shield(), 'pulse', 'actor', speed=.3)],
            impact=[layer(f'v7-dragon-{skill}-scale-dissipation', shards, 'fall', 'unit')])
    if skill == 'breath':
        stream = Mesh(MAGENTA, 'energy')
        for i in range(15):
            z = -1 + 2 * i / 14
            stream.box((i % 3 - 1) * .045, (i % 2 - .5) * .07, z,
                       .15 + .04 * (i % 3), .17, .1, WHITE if i % 5 == 0 else MAGENTA)
        pool = Mesh('#632877', 'smoke', .42)
        for i in range(16):
            a = i * 2.399963
            r = .2 + .7 * (i % 5) / 4
            pool.box(math.sin(a) * r, .1 + (i % 3) * .1, math.cos(a) * r, .22, .18, .22,
                     '#7D299C' if i % 2 else '#492456', rotation=(0, i * 23, 0))
        return _entry(h, ['slanted mouth-to-actual-target stream of magenta white voxel breath',
                         'boiling obsidian-rimmed amethyst pool and rising crystal soot'],
            windup=[layer('v7-dragon-breath-mouth-crystal-charge', _shards(MAGENTA, 6, .18, 1.45, .075), 'recoil', 'actor', offset=(0, 0, .5))],
            warning=[layer('v7-dragon-breath-exact-pool-warning', _blocks_arc(MAGENTA, .99, .035, count=32, size=.035), 'pulse', 'field')],
            cast=[layer('v7-dragon-breath-mouthed-voxel-stream', stream, 'flicker', 'link')],
            field=[layer('v7-dragon-breath-linked-voxel-stream', stream, 'flicker', 'link', speed=1.5),
                   layer('v7-dragon-breath-boiling-purple-pool', pool, 'billow', 'field', speed=.6),
                   layer('v7-dragon-breath-torn-crystal-pool-rim', _blocks_arc(AMETHYST, .94, .08, count=26, size=.1), 'ripple', 'field'),
                   layer('v7-dragon-breath-rising-crystal-embers', _shards(MAGENTA, 10, .82, .2, .055), 'rise', 'field')],
            impact=[layer('v7-dragon-breath-local-crystal-burn', _shards(MAGENTA, 10, .4, .25, .08), 'shatter', 'unit'),
                    layer('v7-dragon-breath-late-purple-soot', _chips('#4B3559', 8, .5, .3, .13, 'smoke', .25), 'rise', 'unit', delay=.45)])
    if skill == 'landed_jaws':
        bite = Mesh(OBSIDIAN)
        for side in (-1, 1):
            bite.arc(.6, -85, 85, width=.09, axis='z', center=(0, side * .12, .65), color=OBSIDIAN, material='solid')
            for i in range(5):
                x = (i - 2) * .19
                bite.spike(x, side * (.21 + .05 * abs(i - 2)), .75, .27, .1,
                           MAGENTA if i % 2 else IVORY, rotation=(180 if side > 0 else 0, 0, 0))
        return _entry(h, ['interlocking obsidian jaw crescents with ivory-amethyst fangs', 'forward configured bite cone'],
            windup=[layer('v7-dragon-jaws-split-fang-charge', Mesh(MAGENTA).glyph('fang', (0, .9, .5), .35), 'recoil', 'actor')],
            warning=[layer('v7-dragon-jaws-configured-cone', _fan(rule, MAGENTA), 'pulse', 'fit', offset=_floor(rule))],
            cast=[layer('v7-dragon-jaws-black-ivory-interlocking-bite', bite, 'recoil', 'actor', offset=(0, .9, 0))],
            impact=[layer('v7-dragon-jaws-puncture-amethyst', _shards(AMETHYST, 9, .5, .3, .13), 'shatter', 'unit'),
                    layer('v7-dragon-jaws-white-fang-incision', Mesh(WHITE).glyph('fang', (0, .5, 0), .3), 'grow', 'unit')])
    if skill in {'sweep', 'seam'}:
        wing = Mesh('#8A3EB1', 'glass', .36)
        for side in (-1, 1):
            for i in range(4):
                wing.tube([(side * .2, 1.1, .25), (side * (.65 + i * .2), 1.3 - i * .18, -.1),
                           (side * (1 + i * .23), .9 - i * .15, -.8 - i * .15)], .045, OBSIDIAN, 'solid')
                wing.line([(side * .65, 1.25, -.15), (side * (1 + i * .23), .9 - i * .15, -.8 - i * .15)], .027, MAGENTA)
        scallop = Mesh(AMETHYST, 'glass', .7)
        for i in range(20):
            a = i * math.tau / 20
            scallop.shard(math.sin(a) * .86, .18 + (i % 2) * .12, math.cos(a) * .86,
                          .14, .4 + (i % 3) * .08, .1, rotation=(20, math.degrees(a), 25))
        if skill == 'sweep':
            return _entry(h, ['paired obsidian wingbone and violet membrane air tracks', 'actor-attached dash wake follows actual dragon'],
                windup=[layer('v7-dragon-air-sweep-folded-wing-spars', wing, 'recoil', 'actor', scale=(.65, .9, .65))],
                cast=[layer('v7-dragon-air-sweep-bilateral-wing-wakes', wing, 'sweep', 'actor'),
                      layer('v7-dragon-air-sweep-shed-crystal-scale', _shards(AMETHYST, 8, .7, .3), 'shatter', 'actor')],
                impact=[layer('v7-dragon-air-sweep-white-air-front', _blocks_arc('#DBC4F0', .7, .1, count=20, size=.045), 'ripple', 'unit')])
        return _entry(h, ['360-degree scalloped standing crystal shock from grounded heavy wings', 'no line or forward-only field'],
            windup=[layer('v7-dragon-nest-shock-gathered-wing-spars', wing, 'recoil', 'actor')],
            warning=[layer('v7-dragon-nest-shock-actual-radius', Mesh(MAGENTA).ring(.99, .035, .02), 'pulse', 'fit')],
            cast=[layer('v7-dragon-nest-shock-scalloped-amethyst-rim', scallop, 'ripple', 'fit'),
                  layer('v7-dragon-nest-shock-obsidian-flecks', _chips(OBSIDIAN, 14, .85, .12, .08), 'shatter', 'fit')],
            field=[layer('v7-dragon-nest-shock-crystal-echo', scallop, 'grow', 'fit', alpha=.4)],
            impact=[layer('v7-dragon-nest-shock-amethyst-contact', _shards(MAGENTA, 8, .5, .3), 'shatter', 'unit')])
    if skill == 'cloud':
        trench = Mesh(MAGENTA, 'energy')
        wall = Mesh(AMETHYST, 'glass', .43)
        edges = Mesh(OBSIDIAN)
        for i in range(13):
            z = -1 + i / 6
            x = -.14 if i % 2 else .14
            wall.box(x, 1.15 + i % 3 * .1, z, .32, 2.3 + i % 3 * .2, .1)
            wall.line([(x, .08, z), (-x, 1.1, z), (x, 2.5, z)], .025, MAGENTA, alpha=.9)
            for side in (-1, 1):
                edges.box(side * .78, .1 + i % 3 * .13, z, .28, .15 + i % 4 * .13, .12,
                          rotation=(i * 9, i * 17, i * 5))
        trench.line([((-.13 if i % 2 else .13), .045, -1 + i / 6) for i in range(13)], .075)
        return _entry(h, ['drag-configured long obsidian canyon; width and length fit server area independently',
                         'vertical three-metre amethyst plasma curtain, floating black stone cornices'],
            windup=[layer('v7-dragon-rift-fracture-invocation', _shards(MAGENTA, 8, .5, 1, .12), 'recoil', 'actor')],
            warning=[layer('v7-dragon-rift-exact-width-length-warning', _lane(MAGENTA), 'pulse', 'field'),
                     layer('v7-dragon-rift-opening-zigzag', trench, 'flicker', 'field')],
            cast=[layer('v7-dragon-rift-tall-crystal-curtain-eruption', wall, 'rise', 'field'),
                  layer('v7-dragon-rift-black-stone-lips', edges, 'shatter', 'field')],
            field=[layer('v7-dragon-rift-three-metre-plasma-curtain', wall, 'flicker', 'field', speed=.65),
                   layer('v7-dragon-rift-suspended-obsidian-cornices', edges, 'wave', 'field', speed=.25),
                   layer('v7-dragon-rift-continuous-white-magenta-floor', trench, 'pulse', 'field')],
            impact=[layer('v7-dragon-rift-contact-plasma-chips', _shards(MAGENTA, 10, .45, .3, .09), 'shatter', 'unit'),
                    layer('v7-dragon-rift-exhausted-black-ash', _chips(OBSIDIAN, 9, .5, .3, .09, 'smoke', .3), 'fall', 'unit', delay=.45)])
    return None


def _blaze_rods(flared=False):
    """Twelve slim crystallised rods: three genuinely staggered orbit tiers."""
    mesh = Mesh(CHAR)
    for tier, (r, y, phase) in enumerate(((.86, 1.6, .15), (.7, 1.0, .78), (.48, .42, .36))):
        for i in range(4):
            a = math.tau * i / 4 + phase
            x, z = math.sin(a) * r, math.cos(a) * r
            tilt = 48 if flared else 12 + (i % 2) * 14
            mesh.box(x, y + (i % 2) * .07, z, .075, .64, .075, CHAR,
                     rotation=(tilt, math.degrees(a), (-1) ** i * 12))
            mesh.shard(x, y + .01, z, .066, .48, .066, GOLD, 'energy',
                       rotation=(tilt, math.degrees(a), (-1) ** i * 12))
    return mesh


def _fire_wave(fan=False, angle=75):
    mesh = Mesh(FIRE, 'energy')
    for i in range(15):
        t = .12 + .85 * (i % 5) / 4
        if fan:
            a = math.radians((-angle / 2) + angle * (i // 5) / 2)
            x, z = math.sin(a) * t, math.cos(a) * t
        else:
            x, z = (i // 5 - 1) * .65, -.85 + t * 1.7
        h = .25 + (i % 3) * .25
        mesh.shard(x, h / 2 + .04, z, .12 if fan else .27, h, .12,
                   GOLD if i % 3 else WHITE, rotation=(25, i * 17, 12))
        mesh.box(x, .05, z, .16 if fan else .28, .09, .13, FIRE, alpha=.7)
    # Curled voxel crests, distinct from a generic line of flame spikes.
    for k in range(3):
        a = math.radians(-angle / 2 + angle * k / 2) if fan else 0
        for j in range(8):
            t = j / 7
            curl = math.sin(t * math.pi * 1.2)
            r = .3 + t * .62
            x = math.sin(a) * r if fan else -.52 + k * .52 + curl * .2
            z = math.cos(a) * r if fan else -.65 + k * .56 + t * .17
            mesh.box(x, .12 + t * .8, z, .08 if fan else .13, .12, .08,
                     WHITE if j in (2, 3) else GOLD if j < 5 else FIRE,
                     rotation=(0, math.degrees(a), j * 7))
    return mesh


def _blaze(skill, rule):
    h = 'blaze'
    core = Mesh(WHITE, 'energy').shard(0, 1.0, 0, .46, .68, .46)
    core.extend(_chips(GOLD, 10, .35, .7, .055, 'energy'))
    slag = _chips(CHAR, 14, .7, .3, .12)
    if skill in {'cage', 'heat_indicator_v6'}:
        steam = Mesh('#F9E7D3', 'smoke', .4)
        for i in range(9):
            a = i * 2.399963
            steam.box(math.sin(a) * .5, 1 + i * .11, math.cos(a) * .5,
                      .12 + i * .01, .17, .12 + i * .01, '#FFF8E9' if i % 2 else '#EF8B63')
        return _entry(h, ['charcoal volcanic fragments around exposed white-gold solar nucleus',
                         'red-white forced overheat steam' if skill == 'cage' else '50-89 sweet-spot accelerated three-tier gold rods'],
            cast=[layer(f'v7-blaze-{skill}-solar-nucleus', core, 'pulse', 'actor'),
                  layer(f'v7-blaze-{skill}-three-staggered-rod-tiers', _blaze_rods(), 'orbit', 'actor', speed=2 if skill == 'heat_indicator_v6' else 1.1),
                  layer(f'v7-blaze-{skill}-volcanic-slag', slag, 'shatter' if skill == 'cage' else 'orbit', 'actor', speed=.5)],
            field=[layer(f'v7-blaze-{skill}-heat-steam', steam, 'rise', 'actor', alpha=.9 if skill == 'cage' else .3)],
            impact=[layer(f'v7-blaze-{skill}-cooling-charcoal', _chips(ASH, 8, .6, .2, .07, 'smoke', .3), 'fall', 'unit')])
    if skill == 'salvo':
        waves = _fire_wave()
        soot = _chips(CHAR, 15, .75, .5, .09, 'smoke', .35)
        return _entry(h, ['three runtime pulses of upright orange-white voxel flame curls',
                         'one real 9-metre line per server pulse, not three fake parallel damage lanes'],
            windup=[layer('v7-blaze-triplet-solar-mouth-charge', core, 'pulse', 'actor')],
            warning=[layer('v7-blaze-triplet-exact-narrow-line', _lane(GOLD), 'pulse', 'fit', offset=_floor(rule))],
            cast=[layer('v7-blaze-triplet-three-curl-flame-front', waves, 'wave', 'fit')],
            field=[layer('v7-blaze-triplet-repeated-flame-front', waves, 'flicker', 'fit'),
                   layer('v7-blaze-triplet-black-carbon-wake', soot, 'billow', 'fit')],
            impact=[layer('v7-blaze-triplet-ignition-splinters', _chips(GOLD, 12, .5, .3, .065, 'energy'), 'shatter', 'unit'),
                    layer('v7-blaze-triplet-extinguished-soot', soot, 'rise', 'unit', delay=.45, scale=(.55, .55, .55))])
    if skill == 'updraft':
        exhaust = Mesh('#DEF2FA', 'smoke', .5)
        for i in range(12):
            a = i * 2.399963
            exhaust.box(math.sin(a) * (.2 + i % 3 * .12), .05 + i * .14,
                        math.cos(a) * (.2 + i % 3 * .12), .15, .19, .15,
                        '#FFFFFF' if i % 2 else '#C3DCE9', alpha=.3 + .03 * (i % 4))
        ribbons = Mesh(FIRE, 'energy').helix(.42, 1.6, 1.8, center=(0, .9, 0), segments=24, width=.045)
        return _entry(h, ['alternating orange updraft flame and cooling blue-white exhaust cubes', 'loose basalt fragments ascend around an open core'],
            windup=[layer('v7-blaze-updraft-tail-rod-compression', _blaze_rods(), 'recoil', 'actor')],
            cast=[layer('v7-blaze-updraft-hot-corkscrew', ribbons, 'rise', 'actor'),
                  layer('v7-blaze-updraft-cool-white-vapor', exhaust, 'rise', 'actor'),
                  layer('v7-blaze-updraft-open-slag', slag, 'orbit', 'actor', speed=.5)],
            field=[layer('v7-blaze-updraft-fading-coolant', exhaust, 'billow', 'actor', alpha=.6)],
            impact=[layer('v7-blaze-updraft-white-air-dissipation', _chips('#F7FFFF', 10, .6, .35, .09, 'smoke', .3), 'rise', 'unit')])
    if skill == 'stoke':
        heat = Mesh('#FFE9AA', 'glass', .26)
        for i, (y, r) in enumerate(((.25, .48), (.65, .8), (1.1, .85), (1.5, .64), (1.85, .31))):
            heat.extend(_blocks_arc(GOLD if i % 2 else WHITE, r, y, count=16, size=.055,
                                    material='glass', alpha=.45))
            heat.arc(r, i * 37, 220 + i * 37, y, .055, FIRE, alpha=.35)
        return _entry(h, ['twelve inward tilted obsidian-gold rods, open white-gold amber heat weave',
                         'carbon ember belt; no violet material and no closed boiler shell'],
            windup=[layer('v7-blaze-rod-guard-inward-rod-gather', _blaze_rods(), 'recoil', 'actor')],
            cast=[layer('v7-blaze-rod-guard-three-tier-rod-vortex', _blaze_rods(), 'orbit', 'actor', speed=2.4),
                  layer('v7-blaze-rod-guard-open-gold-heat-weave', heat, 'spin', 'actor', speed=1.4),
                  layer('v7-blaze-rod-guard-carbon-ember-belt', _blocks_arc(CHAR, .85, .2, count=20, size=.09, material='solid'), 'orbit', 'actor')],
            field=[layer('v7-blaze-rod-guard-running-heat-weave', heat, 'pulse', 'actor'),
                   layer('v7-blaze-rod-guard-running-slim-rods', _blaze_rods(), 'orbit', 'actor', speed=2)],
            impact=[layer('v7-blaze-rod-guard-white-hot-deflection', _shards(GOLD, 10, .55, .5), 'shatter', 'unit'),
                    layer('v7-blaze-rod-guard-cooled-black-embers', slag, 'fall', 'unit', delay=.5)])
    if skill == 'furnace':
        fan = _fire_wave(True, float((rule.get('area') or {}).get('angle', 75)))
        return _entry(h, ['basalt slag flies apart to reveal white solar core; twelve asymmetric rods flare like turbine vanes',
                         'server 75-degree cone of voxel nether flames and charcoal exhaust'],
            windup=[layer('v7-blaze-open-core-slag-tension', slag, 'recoil', 'actor'),
                    layer('v7-blaze-open-core-exposed-sun', core, 'pulse', 'actor')],
            warning=[layer('v7-blaze-open-core-real-cone-warning', _fan(rule, GOLD), 'pulse', 'fit', offset=_floor(rule))],
            cast=[layer('v7-blaze-open-core-fractured-basalt', slag, 'shatter', 'actor'),
                  layer('v7-blaze-open-core-twelve-flared-vanes', _blaze_rods(True), 'orbit', 'actor', speed=1.5),
                  layer('v7-blaze-open-core-forward-white-gold-fire', fan, 'wave', 'fit')],
            field=[layer('v7-blaze-open-core-sustained-cone-fire', fan, 'flicker', 'fit'),
                   layer('v7-blaze-open-core-exposed-white-heart', core, 'pulse', 'actor'),
                   layer('v7-blaze-open-core-black-smoke', _chips(CHAR, 15, .72, .5, .1, 'smoke', .4), 'billow', 'fit')],
            impact=[layer('v7-blaze-open-core-white-incandescent-hit', _shards(WHITE, 8, .5, .3, .1), 'shatter', 'unit'),
                    layer('v7-blaze-open-core-cooling-lava-slag', slag, 'fall', 'unit', delay=.5)])
    return None


def _skull(blue=False):
    bone = '#4F535A' if blue else '#343236'
    mesh = Mesh(bone).box(0, .08, 0, .52, .42, .4).box(0, -.2, .03, .35, .17, .3)
    mesh.box(-.13, .08, .21, .12, .1, .022, BLUE if blue else '#0F1014', 'energy' if blue else 'solid')
    mesh.box(.13, .08, .21, .12, .1, .022, BLUE if blue else '#0F1014', 'energy' if blue else 'solid')
    mesh.box(0, -.04, .22, .07, .1, .025, '#111216')
    for x in (-.13, 0, .13):
        mesh.box(x, -.19, .2, .06, .13, .045, '#A0A1A0')
    return mesh


def _bone_plaques():
    mesh = Mesh('#38383B')
    for i in range(6):
        a = i * math.tau / 6
        x, y, z = math.sin(a) * 1.05, .95 + math.sin(a) * .23, math.cos(a) * 1.05
        mesh.shard(x, y, z, .46, .82, .1, rotation=(0, math.degrees(a), 8))
        mesh.box(x, y + .1, z + .065, .23, .22, .08, '#72716A', rotation=(0, math.degrees(a), 0))
        for side in (-1, 1):
            mesh.box(x + side * .055, y + .12, z + .12, .044, .055, .025, BLUE, 'energy')
        mesh.box(x, y - .09, z + .09, .17, .13, .07, '#8C887B')
    mesh.arc(1.05, 10, 330, .95, .015, BLUE, alpha=.3)
    return mesh


def _wither(skill, rule):
    h = 'wither'
    if skill in {'armor', 'ward'}:
        plaques = _bone_plaques()
        return _entry(h, ['six physical charcoal skull-relief bone plaques orbit on a tilted 360-degree track',
                         'thin grey-ice-blue soul threads, empty gaps, no sphere',
                         'amber physical ward accents' if skill == 'armor' else 'single spell-block blue square rune'],
            windup=[layer(f'v7-wither-{skill}-bone-plaque-invocation', _blocks_arc(BLUE, .8, .14, count=12, size=.04), 'recoil', 'actor')],
            cast=[layer(f'v7-wither-{skill}-six-charred-skull-plaques', plaques, 'orbit', 'actor', speed=.55),
                  layer(f'v7-wither-{skill}-loose-soul-ash', _chips(ASH, 12, .85, .3, .06, 'smoke', .3), 'rise', 'actor')],
            field=[layer(f'v7-wither-{skill}-six-physical-bone-shields', plaques, 'orbit', 'actor', speed=.4),
                   layer(f'v7-wither-{skill}-typed-ward-seal', Mesh('#D3A66B' if skill == 'armor' else BLUE).glyph('rune', (0, 1.2, 1.12), .23), 'pulse', 'actor')],
            impact=[layer(f'v7-wither-{skill}-bone-relief-break', _chips('#8B877A', 12, .55, .4, .07), 'shatter', 'unit'),
                    layer(f'v7-wither-{skill}-soul-ash-dissipation', _chips(ASH, 8, .55, .4, .08, 'smoke', .25), 'rise', 'unit', delay=.4)])
    if skill in {'skull', 'chorus_skull'}:
        blue = skill == 'chorus_skull'
        skull = _skull(blue)
        wake = Mesh(BLUE if blue else CHAR, 'energy' if blue else 'smoke', .55)
        for i in range(10):
            wake.box((i % 3 - 1) * .08, (i % 2 - .5) * .09, -.25 - i * .1,
                     .11 + i * .01, .12, .12, alpha=.65 - .045 * i)
        if blue:
            wake.extend(_lightning(BLUE))
        return _entry(h, ['sculpted solid black skull with open eye sockets' if not blue else 'cold-blue side-head skull with jagged soul fire',
                         'real projectile centre and real confirmed bounce contact, no invented remote heads'],
            windup=[layer(f'v7-wither-{skill}-head-mouth-nock', skull, 'pulse', 'actor', offset=(.65 if blue else 0, 1.5, .4), scale=(.65, .65, .65))],
            cast=[layer(f'v7-wither-{skill}-mouth-soot-release', wake, 'recoil', 'actor', offset=(0, 1.5, .4), scale=(.5, .5, .5))],
            projectile=[layer(f'v7-wither-{skill}-sculpted-skull', skull, 'wave', 'unit', speed=.4),
                        layer(f'v7-wither-{skill}-charcoal-or-soul-tail', wake, 'flicker' if blue else 'billow', 'unit')],
            impact=[layer(f'v7-wither-{skill}-broken-cranial-plates', _chips('#757779' if blue else '#484348', 12, .55, .3, .08), 'shatter', 'unit'),
                    layer(f'v7-wither-{skill}-curse-contact', Mesh(BLUE if blue else '#857B97').glyph('skull', (0, .6, 0), .28), 'pulse', 'unit'),
                    layer(f'v7-wither-{skill}-tail-dissipation', wake, 'rise', 'unit', delay=.5, scale=(.5, .5, .5))])
    if skill == 'brand':
        threads = Mesh('#B36C9B', 'energy')
        for side in (-1, 1):
            threads.line([(0, 0, 1), (side * .25, .1, .55), (side * .12, -.04, -.15), (0, 0, -1)], .045)
        rose = Mesh('#332A37').glyph('heart', (0, .9, 0), .42)
        rose.shard(0, .92, .02, .38, .5, .08, '#6C4269').line([(0, .6, 0), (0, .25, 0)], .035, '#4B5B47')
        return _entry(h, ['black wither-rose and muted rose-violet soul ribbons flowing inward', 'confirmed low-health target soul drain'],
            windup=[layer('v7-wither-whisper-charred-rose', rose, 'pulse', 'actor')],
            cast=[layer('v7-wither-whisper-inward-twin-soul-streams', threads, 'recoil', 'link')],
            impact=[layer('v7-wither-whisper-black-heart-fracture', rose, 'shatter', 'unit'),
                    layer('v7-wither-whisper-recovered-blue-soul-beads', _shards(BLUE, 8, .4, .3, .075), 'rise', 'unit')])
    if skill == 'chorus_break':
        plates = _bone_plaques()
        return _entry(h, ['six orbiting skull plaques burst apart at final chorus note', 'outward grey-blue bone shock, ending chorus'],
            windup=[layer('v7-wither-final-note-plaque-tension', plates, 'recoil', 'actor')],
            cast=[layer('v7-wither-final-note-six-bone-plaques-break', plates, 'shatter', 'actor'),
                  layer('v7-wither-final-note-exact-radial-pressure', _blocks_arc(BLUE, .95, .2, count=24, size=.08), 'ripple', 'fit')],
            field=[layer('v7-wither-final-note-ashen-echo', _chips(ASH, 12, .8, .3, .08, 'smoke', .25), 'rise', 'fit')],
            impact=[layer('v7-wither-final-note-soul-splinters', _shards(BLUE, 10, .5, .2, .08), 'shatter', 'unit')])
    if skill == 'storm':
        notes = Mesh(BLUE, 'energy')
        smoke = Mesh(CHAR, 'smoke', .4)
        for i in range(3):
            a = math.tau * i / 3
            x, z = math.sin(a) * .78, math.cos(a) * .78
            notes.shard(x, .8, z, .18, 1.15, .18)
            notes.line([(x, .05, z), (x + .09, .55, z), (x - .06, .9, z), (x, 1.5, z)], .04)
            smoke.box(x, .16, z, .28, .2, .28)
        sigil = Mesh('#6A86BD', 'rune').ring(.95, .03, .024, segments=8).ring(.6, .04, .02, segments=8)
        for i in range(8):
            a = math.tau * i / 8
            sigil.box(math.sin(a) * .8, .04, math.cos(a) * .8, .1, .02, .1, BLUE, 'rune', rotation=(0, 45, 0))
        return _entry(h, ['three distinct blue soul-fire notes and octagonal necropolis floor sigils',
                         'detached side-head soul channels are supplied by monster form animation; no fake summoned bodies'],
            windup=[layer('v7-wither-chorus-octagonal-undead-sigil', sigil, 'spin', 'actor', speed=.25),
                    layer('v7-wither-chorus-three-blue-notes-charge', notes, 'pulse', 'actor')],
            cast=[layer('v7-wither-chorus-three-soul-fire-notes', notes, 'rise', 'actor'),
                  layer('v7-wither-chorus-charcoal-tornado-tail', smoke, 'billow', 'actor')],
            field=[layer('v7-wither-chorus-running-necropolis-sigil', sigil, 'spin', 'actor', speed=.3),
                   layer('v7-wither-chorus-running-three-blue-notes', notes, 'flicker', 'actor'),
                   layer('v7-wither-chorus-dark-soul-ash', _chips(CHAR, 14, .9, .2, .07, 'smoke', .4), 'rise', 'actor')],
            impact=[layer('v7-wither-chorus-note-dissipation', _shards(BLUE, 10, .5, .3, .07), 'fall', 'unit')])
    return None


def _tide_cage():
    cage = Mesh('#C4F9E7', 'glass', .24)
    for y, r in ((.2, .62), (1.0, 1.05), (1.8, .62)):
        cage.ring(r, y, .035, segments=6)
        cage.ring(r * .84, y, .032, '#243E41', 'solid', .8, segments=6)
    for i in range(6):
        a = math.tau * i / 6
        cage.line([(math.sin(a) * .62, .2, math.cos(a) * .62),
                   (math.sin(a) * 1.05, 1, math.cos(a) * 1.05),
                   (math.sin(a) * .62, 1.8, math.cos(a) * .62)], .025, '#A6EFD9')
    return cage


def _elder(skill, rule):
    h = 'elder_guardian'
    if skill in {'spines', 'spine_guard'}:
        spines = Mesh('#3A6864')
        for i in range(12):
            a = math.tau * i / 12
            x, z = math.sin(a) * .75, math.cos(a) * .75
            spines.shard(x, .9 + i % 3 * .13, z, .14, .56, .14,
                         rotation=(40, math.degrees(a), 10))
            spines.spike(x * 1.17, 1.15 + i % 3 * .13, z * 1.17, .3, .085, FIRE, 'energy',
                         rotation=(45, math.degrees(a), 0))
        return _entry(h, ['twelve dark sea-stone spines with brilliant coral-orange tips',
                         'open ancient sea-white and black-teal six-sided ward' if skill == 'spine_guard' else 'reactive outward spine thrust'],
            cast=[layer(f'v7-elder-{skill}-twelve-coral-spines', spines, 'grow', 'actor'),
                  layer(f'v7-elder-{skill}-water-bubble-cubes', _chips('#A9F5E2', 10, .75, .3, .055, 'glass', .55), 'rise', 'actor')],
            field=[layer(f'v7-elder-{skill}-open-sea-ward', _tide_cage(), 'pulse', 'actor', alpha=.8 if skill == 'spine_guard' else .3)],
            impact=[layer(f'v7-elder-{skill}-orange-thorn-retaliation', _shards(FIRE, 6, .4, .3, .08), 'shatter', 'unit')])
    if skill == 'ray':
        focus = Mesh(TEAL, 'solid')
        for r in (.2, .38, .55):
            focus.ring(r, width=.035, axis='z', center=(0, 0, 0), segments=8)
        core = Mesh(GOLD, 'energy').tube([(0, 0, -1), (0, 0, 1)], .065)
        core.line([(0, 0, -1), (0, 0, 1)], .02, WHITE)
        sheath = Mesh(TEAL, 'glass', .5).tube([(0, 0, -1), (0, 0, 1)], .14)
        for i in range(9):
            sheath.box(0, 0, -.9 + i * .225, .2, .2, .04, CYAN, 'energy', .6, rotation=(0, 0, 45))
        return _entry(h, ['orange-white death-ray inside a turquoise square crystal sheath',
                         'three ancient octagonal eye focus rings and actual tracked target'],
            windup=[layer('v7-elder-ray-three-eye-focus-rings', focus, 'pulse', 'actor', offset=(0, 1.3, .65))],
            warning=[layer('v7-elder-ray-target-octagonal-lock', focus, 'pulse', 'target'),
                     layer('v7-elder-ray-thin-tracked-sight', Mesh(TEAL).line([(0, 0, -1), (0, 0, 1)], .016), 'still', 'link', alpha=.4)],
            cast=[layer('v7-elder-ray-white-orange-core', core, 'flicker', 'link'),
                  layer('v7-elder-ray-cyan-crystal-sheath', sheath, 'pulse', 'link')],
            field=[layer('v7-elder-ray-running-actual-target-core', core, 'flicker', 'link'),
                   layer('v7-elder-ray-running-square-focus-sheath', sheath, 'pulse', 'link'),
                   layer('v7-elder-ray-terminal-octagonal-focus', focus, 'spin', 'target', speed=.25)],
            impact=[layer('v7-elder-ray-hot-orange-disarm-sparks', _chips(GOLD, 12, .45, .3, .06, 'energy'), 'shatter', 'unit'),
                    layer('v7-elder-ray-sea-crystal-residue', _shards(TEAL, 8, .4, .2, .07), 'fall', 'unit', delay=.45)])
    if skill == 'reef':
        seams = Mesh('#9CE4D3', 'rune', .65)
        lamps = Mesh(CYAN, 'energy')
        # Geometry is one cell overlay: the server owns every actual temporary block.
        for axis in range(3):
            other = [i for i in range(3) if i != axis]
            for a in (-.5, .5):
                for b in (-.5, .5):
                    p, q = [0, 0, 0], [0, 0, 0]
                    p[axis], q[axis] = -.502, .502
                    p[other[0]] = q[other[0]] = a
                    p[other[1]] = q[other[1]] = b
                    seams.line([p, q], .014)
        for side in (-1, 1):
            seams.line([(-.5, 0, side * .505), (.5, 0, side * .505)], .015)
            lamps.box(0, 0, side * .51, .19, .19, .008, rotation=(0, 0, 45))
        return _entry(h, ['sea-white prismarine temple brick seams and turquoise diamond lamp insets',
                         'overlay only exact server prismarine terrain cells; no fabricated permanent wall'],
            windup=[layer('v7-elder-reef-sea-rune-blueprint', Mesh(TEAL).glyph('rune', (0, .8, .65), .32), 'rise', 'actor')],
            cast=[layer('v7-elder-reef-actual-brick-cell-seams', seams, 'pulse', 'terrain', terrain='prismarine'),
                  layer('v7-elder-reef-actual-cell-diamond-lamps', lamps, 'grow', 'terrain', terrain='prismarine')],
            field=[layer('v7-elder-reef-server-cell-temple-seams', seams, 'still', 'terrain', terrain='prismarine'),
                   layer('v7-elder-reef-server-cell-cold-lamp', lamps, 'pulse', 'terrain', terrain='prismarine', speed=.4)],
            impact=[layer('v7-elder-reef-chipped-weathered-sea-stone', _chips('#ACBBA7', 10, .5, .2, .09), 'shatter', 'unit'),
                    layer('v7-elder-reef-cold-water-cubes', _chips(CYAN, 8, .5, .15, .065, 'glass', .5), 'rise', 'unit')])
    if skill == 'warding_tide':
        return _entry(h, ['wave-white open six-sided tide dome above a black-teal hexagonal inner rim',
                         'radial ally cleanse pulse, individual dual wards only at real affected units'],
            windup=[layer('v7-elder-tide-source-white-wave', Mesh('#D6FFE9').glyph('wave', (0, .7, .5), .4), 'pulse', 'actor')],
            cast=[layer('v7-elder-tide-team-actual-radius-wave', _blocks_arc('#BEF7E5', .98, .06, count=30, size=.05), 'ripple', 'fit'),
                  layer('v7-elder-tide-self-open-double-ward', _tide_cage(), 'grow', 'actor')],
            field=[layer('v7-elder-tide-radial-cleansing-wake', Mesh(TEAL).ring(.95, .06, .02, segments=6), 'ripple', 'fit', alpha=.5)],
            impact=[layer('v7-elder-tide-real-ally-white-black-hex-ward', _tide_cage(), 'grow', 'unit'),
                    layer('v7-elder-tide-cleanse-water-release', _chips('#A6EBD8', 12, .6, .2, .065, 'glass', .5), 'rise', 'unit')])
    if skill == 'sanctum':
        spiral = Mesh(TEAL, 'energy')
        for k in range(4):
            points = []
            for i in range(29):
                t = i / 28
                a = k * math.pi / 2 + t * math.tau * 1.2
                r = .08 + .9 * t
                points.append((math.sin(a) * r, -.18 * (1 - t), math.cos(a) * r))
            spiral.line(points, .035, CYAN if k % 2 else TEAL)
        bubbles = Mesh('#7EE7AB', 'glass', .65)
        for i in range(10):
            a = math.tau * i / 10
            bubbles.sphere(.06, (math.sin(a) * .8, .25 + i % 3 * .15, math.cos(a) * .8), segments=6, rings=3)
        return _entry(h, ['four inward turquoise sea-whirlpool arms with a recessed central eye',
                         'green healing bubbles around actual four-metre footprint; deep-teal fear pressure'],
            windup=[layer('v7-elder-tide-eye-invocation', Mesh(TEAL).glyph('eye', (0, 1, .4), .4), 'pulse', 'actor')],
            warning=[layer('v7-elder-tide-eye-exact-ground-circle', Mesh(CYAN).ring(.99, .035, .025), 'pulse', 'field')],
            cast=[layer('v7-elder-tide-eye-opening-four-spirals', spiral, 'spin', 'field', speed=.55)],
            field=[layer('v7-elder-tide-eye-inward-four-water-arms', spiral, 'spin', 'field', speed=.7),
                   layer('v7-elder-tide-eye-green-healing-bubbles', bubbles, 'rise', 'field'),
                   layer('v7-elder-tide-eye-dark-outer-pressure', _blocks_arc('#285B63', .97, .08, count=24, size=.055), 'ripple', 'field')],
            impact=[layer('v7-elder-tide-eye-local-water-pull', _shards(TEAL, 10, .5, .2, .08), 'recoil', 'unit'),
                    layer('v7-elder-tide-eye-heal-bead-dissipation', bubbles, 'rise', 'unit', delay=.5, scale=(.5, .5, .5))])
    return None


def _soul_fire(false=False):
    mesh = Mesh('#EAEFF3' if false else FIRE, 'glass' if false else 'energy', .6 if false else 1)
    mesh.shard(0, 0, .12, .45, .6, .45, rotation=(90, 0, 0))
    mesh.box(0, 0, .17, .26, .26, .28, WHITE, 'energy')
    for i in range(8):
        a = math.tau * i / 8
        mesh.shard(math.sin(a) * .18, math.cos(a) * .18, -.12,
                   .12, .5, .12, '#FFFFFF' if false else '#E85127', rotation=(90, 0, i * 45))
    return mesh


def _ghast(skill, rule):
    h = 'ghast'
    if skill == 'return_to_sender':
        tear = Mesh('#DFEFF0', 'glass', .7).shard(0, 1.05, .2, .22, .55, .16)
        tear.extend(_blocks_arc('#BACED3', .45, .2, count=12, axis='z', center=(0, 1.05, 0), size=.035))
        return _entry(h, ['alabaster tear shard with silver-white returning vapor crescent', 'actual mana-return proc only'],
            cast=[layer('v7-ghast-returned-tear-alabaster-shard', tear, 'rise', 'actor')],
            impact=[layer('v7-ghast-returned-tear-silver-beads', _chips('#EEF8FF', 10, .5, .4, .05, 'energy'), 'recoil', 'unit'),
                    layer('v7-ghast-returned-tear-late-vapor', _chips('#C9D4D9', 8, .5, .5, .09, 'smoke', .25), 'rise', 'unit', delay=.5)])
    if skill == 'cry_guard':
        dome = Mesh('#A768CD', 'glass', .2)
        for i in range(5):
            a = math.pi * i / 8
            dome.extend(_blocks_arc('#C887E9', .92 * math.cos(a), .2 + .92 * math.sin(a),
                                    count=max(8, 24 - i * 4), size=.07, material='glass', alpha=.6))
        return _entry(h, ['hollow violet ribbed crying ward dome with visible interior', 'pale-red scalloped proximity alarm'],
            cast=[layer('v7-ghast-cry-guard-ribbed-violet-dome', dome, 'grow', 'actor'),
                  layer('v7-ghast-cry-guard-nearby-red-alarm', _blocks_arc('#D68D9B', 1.1, .05, count=24, size=.05), 'ripple', 'actor')],
            field=[layer('v7-ghast-cry-guard-open-alabaster-visible-ribs', dome, 'pulse', 'actor', speed=.45)],
            impact=[layer('v7-ghast-cry-guard-violet-rib-break', _shards('#BD83DF', 10, .6, .3, .1), 'shatter', 'unit')])
    if skill in {'tear', 'feint', 'salvo'}:
        false = skill == 'feint'
        fire = _soul_fire(false)
        wake = Mesh('#DDE5E9' if false else CHAR, 'smoke', .4)
        for i in range(9):
            wake.box((i % 2 - .5) * .12, (i % 3 - 1) * .05, -.25 - i * .13,
                     .16 + i * .01, .13 + i * .01, .15, alpha=.5 - i * .035)
        crater = Mesh('#302B2C')
        for i in range(18):
            a = i * math.tau / 18
            crater.box(math.sin(a) * .76, .045, math.cos(a) * .76, .17, .1, .17, rotation=(0, i * 20, 0))
        flames = Mesh(FIRE, 'energy')
        for i in range(9):
            a = i * 2.399963
            flames.shard(math.sin(a) * .42, .3, math.cos(a) * .42, .13, .5 + i % 3 * .1, .13, GOLD if i % 3 else WHITE)
        radius = 2.2 if skill == 'salvo' else 2.6
        for effect in rule.get('effects', []):
            if effect.get('type') == 'object':
                radius = float((effect.get('object') or {}).get('radius', radius))
        warning = []
        casts = [layer(f'v7-ghast-{skill}-actual-mouth-launch', fire, 'recoil', 'actor', offset=(0, 1.5, .65))]
        if skill == 'salvo':
            warning.append(layer('v7-ghast-salvo-real-nearby-fear-radius', _blocks_arc('#D38495', .99, .1, count=32, size=.045), 'pulse', 'fit'))
            casts.append(layer('v7-ghast-salvo-first-pulse-scalloped-fear', _blocks_arc('#C96779', .99, .1, count=32, size=.065), 'ripple', 'fit'))
        if false:
            hits = [layer('v7-ghast-false-tear-silver-blinding-shatter', _chips('#F5FDFF', 22, .8, .35, .1, 'glass', .75), 'shatter', 'unit'),
                    layer('v7-ghast-false-tear-split-eye-stamp', Mesh('#B5C9D1').glyph('eye', (0, .8, 0), .38)
                          .line([(-.35, .55, .02), (.35, 1.05, .02)], .035, WHITE), 'grow', 'unit')]
        else:
            hits = [layer(f'v7-ghast-{skill}-real-black-impact-crater', crater, 'shatter', 'unit', scale=(radius, 1, radius)),
                    layer(f'v7-ghast-{skill}-orange-white-crater-flames', flames, 'flicker', 'unit', scale=(radius, 1, radius)),
                    layer(f'v7-ghast-{skill}-late-charcoal-dissipation', wake, 'billow', 'unit', delay=.5)]
        return _entry(h, ['ghost-white false tear and silver cuboid blindness' if false else 'white-core orange-red soul-fire comet with charcoal voxel tail',
                         'one real fireball per server shot; actual collision crater radius', 'alabaster ghost vapor and soul-fire chemistry'],
            windup=[layer(f'v7-ghast-{skill}-mouth-charge', fire, 'flicker' if false else 'pulse', 'actor', offset=(0, 1.5, .6))],
            warning=warning, cast=casts,
            projectile=[layer(f'v7-ghast-{skill}-voxel-soul-projectile', fire, 'flicker' if false else 'spin', 'unit', speed=.4),
                        layer(f'v7-ghast-{skill}-white-or-carbon-wake', wake, 'billow', 'unit')],
            field=[layer('v7-ghast-salvo-channel-mouth-ember', fire, 'pulse', 'actor', offset=(0, 1.5, .6))] if skill == 'salvo' else [],
            impact=hits)
    if skill == 'updraft':
        spiral = Mesh('#D5E0E5', 'smoke', .35)
        for phase in (0, math.pi):
            for i in range(15):
                t = i / 14
                a = phase + t * math.tau * 1.5
                spiral.box(math.sin(a) * .7, .1 + t * 2.1, math.cos(a) * .7,
                           .14 + i % 3 * .04, .12, .14 + i % 3 * .04, '#EDF5F7' if i % 2 else '#BAC9D0', alpha=.22 + i % 3 * .08)
        spiral.helix(.7, 2.1, 1.5, '#E8F1F7', 'smoke', .25,
                     center=(0, 1.15, 0), width=.045, segments=30)
        spiral.helix(.56, 2.0, 1.5, '#B8CED6', 'smoke', .25,
                     center=(0, 1.15, 0), width=.032, segments=30)
        return _entry(h, ['two rising open silver-white voxel smoke helices',
                         'ghost body remains supplied by live monster form; physical-intangibility vapor never a solid substitute body'],
            windup=[layer('v7-ghast-ethereal-gathered-white-smoke', spiral, 'coil', 'actor', alpha=.5)],
            cast=[layer('v7-ghast-ethereal-rising-silver-helix', spiral, 'rise', 'actor'),
                  layer('v7-ghast-ethereal-alabaster-smoke-fragments', _chips('#F2F5F5', 10, .6, .7, .1, 'smoke', .3), 'rise', 'actor')],
            field=[layer('v7-ghast-ethereal-running-white-vapor', spiral, 'billow', 'actor')],
            impact=[layer('v7-ghast-ethereal-dissolved-silver-cubes', _chips('#DCE6EC', 14, .8, .5, .12, 'smoke', .3), 'rise', 'unit', delay=.2)])
    return None


def _horn_traces():
    horns = Mesh(IVORY, 'solid')
    for side in (-1, 1):
        points = [(side * .18, .12, .1), (side * .46, .18, .3), (side * .58, .45, .5),
                  (side * .45, .78, .7), (side * .23, 1.08, .82)]
        horns.tube(points, .1).line(points, .035, FIRE, 'energy')
        horns.spike(side * .23, 1.1, .82, .2, .09, GOLD, 'energy')
        horns.box(side * .47, .28, .37, .2, .11, .17, '#56585A', rotation=(0, side * 20, 20))
    return horns


def _roar_teeth(radius, color, y=.2):
    points = []
    for i in range(49):
        a = i * math.tau / 48
        r = radius * (.87 if i % 2 else 1)
        points.append((math.sin(a) * r, y, math.cos(a) * r))
    return Mesh(color, 'energy').tube(points, .035)


def _ravager(skill, rule):
    h = 'ravager'
    if skill in {'cracks', 'momentum_attack', 'momentum_skill'}:
        tracks = Mesh('#605A4E')
        for side in (-1, 1):
            for z in (-.5, 0, .5):
                tracks.box(side * .38, .04, z, .22, .045, .16, rotation=(0, side * 15, 0))
                tracks.line([(side * .38, .075, z - .06), (side * .38, .075, z + .06)], .025, FIRE)
        return _entry(h, ['four-foot heavy cobblestone momentum prints with thin amber iron-fire',
                         f'explicit {skill} resource proc; ivory horn ring and white shield fragments'],
            cast=[layer(f'v7-ravager-{skill}-heavy-hoof-momentum-prints', tracks, 'sweep', 'actor'),
                  layer(f'v7-ravager-{skill}-ivory-horn-turn', _horn_traces(), 'recoil', 'actor', scale=(.5, .5, .5))],
            impact=[layer(f'v7-ravager-{skill}-actual-armor-fracture', _chips('#77776C', 10, .55, .2, .1), 'shatter', 'unit'),
                    layer(f'v7-ravager-{skill}-white-guard-splinters', _shards('#FAF1D9', 7, .5, .5, .08), 'grow', 'unit')])
    if skill == 'uppercut':
        return _entry(h, ['two upward ivory war-horn crescents with iron binding segments and red-amber cutting rims',
                         'actual configured forward cone, upwards stone launch'],
            windup=[layer('v7-ravager-twin-horn-low-iron-brace', _horn_traces(), 'recoil', 'actor', offset=(0, .4, 0))],
            warning=[layer('v7-ravager-twin-horn-actual-cone', _fan(rule, FIRE), 'pulse', 'fit', offset=_floor(rule))],
            cast=[layer('v7-ravager-twin-horn-ivory-iron-uppercut', _horn_traces(), 'rise', 'fit')],
            impact=[layer('v7-ravager-twin-horn-launching-rock', _chips('#868273', 14, .6, .2, .12), 'rise', 'unit'),
                    layer('v7-ravager-twin-horn-ivory-red-crescent', Mesh(IVORY).arc(.55, -80, 130, .4, .06, axis='z')
                          .arc(.45, -80, 130, .4, .025, RED, axis='z'), 'sweep', 'unit')])
    if skill == 'poppy':
        return _entry(h, ['three concentric jagged red-black vocal pressure waves, no fire', 'red-black fear crown and coarse grey stone dust'],
            cast=[layer('v7-ravager-roar-black-open-throat-pressure', Mesh(CHAR, 'smoke', .35).glyph('sound', (0, 1.1, .7), .55, RED, .065), 'grow', 'actor')],
            field=[layer('v7-ravager-roar-red-serrated-pressure', _roar_teeth(.98, RED), 'ripple', 'fit'),
                   layer('v7-ravager-roar-charcoal-serrated-front', _roar_teeth(.8, CHAR, .3), 'grow', 'fit'),
                   layer('v7-ravager-roar-ivory-distant-echo', _roar_teeth(.94, IVORY, .14), 'ripple', 'fit', alpha=.4, delay=.2)],
            impact=[layer('v7-ravager-roar-crimson-fear-crown', Mesh(RED).glyph('crown', (0, 2.15, 0), .38)
                          .spike(-.22, 2.65, 0, .22, .07, CHAR).spike(.22, 2.65, 0, .22, .07, CHAR), 'rise', 'unit')])
    if skill == 'repair':
        brow = Mesh('#5E6260')
        for i in range(7):
            brow.box((i - 3) * .19, .95 + .035 * (3 - abs(i - 3)), .82, .18, .82, .12,
                     '#767B76' if i % 2 else '#555A57')
            brow.box((i - 3) * .19, 1.32, .89, .06, .06, .035, '#B0A78C')
        brow.extend(_horn_traces())
        dust = Mesh('#B8AA8E', 'smoke', .35)
        for side in (-1, 1):
            for i in range(6):
                dust.box(side * .45, .1 + i % 2 * .12, -.1 - i * .3, .25, .18, .22, alpha=.45 - i * .05)
        return _entry(h, ['riveted iron brow and paired ivory horns form physical arrow brace',
                         'four heavy hooves throw coarse tan dust backwards during actual short charge'],
            windup=[layer('v7-ravager-heavy-hoof-iron-brow-lower', brow, 'recoil', 'actor')],
            cast=[layer('v7-ravager-heavy-hoof-iron-brow-arrow-guard', brow, 'sweep', 'actor'),
                  layer('v7-ravager-heavy-hoof-four-foot-charge-dust', dust, 'billow', 'actor')],
            impact=[layer('v7-ravager-heavy-hoof-iron-contact-sparks', _chips(GOLD, 10, .5, .5, .045, 'energy'), 'shatter', 'unit'),
                    layer('v7-ravager-heavy-hoof-settling-dust', dust, 'fall', 'unit', delay=.4)])
    if skill == 'watch':
        ruts = Mesh('#393833')
        for side in (-1, 1):
            for i in range(11):
                z = -1 + i * .2
                ruts.box(side * .63, .025, z, .29, .05, .17, '#49463F' if i % 2 else '#353630')
                ruts.line([(side * .63, .07, z - .07), (side * .56, .07, z), (side * .63, .07, z + .07)], .035, FIRE)
        terminal = Mesh('#726F65')
        for i in range(16):
            a = i * math.tau / 16
            terminal.box(math.sin(a) * .82, .1, math.cos(a) * .82, .21, .22, .21, rotation=(i * 7, i * 22.5, i * 9))
        radius = float((rule.get('travel') or {}).get('finishRadius', 3.8))
        return _entry(h, ['paired orange iron-fire ruts along actual server charge corridor',
                         'four-foot siege horn flare and coarse cobblestone terminal crater', 'configured terminal radius, gold stun stars'],
            windup=[layer('v7-ravager-siege-amber-iron-horn-charge', _horn_traces(), 'pulse', 'actor'),
                    layer('v7-ravager-siege-precharge-stone-dust', _chips('#AB9E85', 8, .7, .2, .15, 'smoke', .3), 'billow', 'actor')],
            warning=[layer('v7-ravager-siege-server-owned-corridor', _lane(FIRE), 'pulse', 'fit')],
            cast=[layer('v7-ravager-siege-ivory-amber-horn-flare', _horn_traces(), 'sweep', 'actor')],
            field=[layer('v7-ravager-siege-paired-cobblestone-ruts', ruts, 'flicker', 'fit'),
                   layer('v7-ravager-siege-heavy-foot-dust-trail', _chips('#A5987E', 14, .8, .2, .13, 'smoke', .28), 'billow', 'fit')],
            impact=[layer('v7-ravager-siege-configured-terminal-cobblestone', terminal, 'shatter', 'unit', scale=(radius, 1, radius)),
                    layer('v7-ravager-siege-terminal-amber-ground-fracture', _roar_teeth(.95, FIRE, .05), 'ripple', 'unit', scale=(radius, 1, radius)),
                    layer('v7-ravager-siege-confirmed-gold-stun-stars', Mesh(GOLD).spokes(5, .1, .3, 2.4, width=.035), 'spin', 'unit')])
    return None


_BUILDERS = {'ender_dragon': _dragon, 'blaze': _blaze, 'wither': _wither,
             'elder_guardian': _elder, 'ghast': _ghast, 'ravager': _ravager,
             'creeper': _creeper}


def build(hero, skill, rule):
    """Unknown IDs are rejected so the registry can detect missing authoring."""
    if hero not in SKILLS or skill not in SKILLS[hero]:
        return None
    if hero == 'charged_creeper':
        return _creeper(skill, rule, charged=True)
    return _BUILDERS[hero](skill, rule)


def shield_overrides():
    """Species shields rendered for the *actual* shield attachment lease.

    Types below are the direct shield effects in the current combat catalog,
    including the zero-capacity one/two-stack projectile and spell blocks.
    No capacity, duration, recipient, or new shield kind is authored here.
    Ground placement plus unit space means the meshes' native feet-up Y values
    are never added a second time to the attachment's body-centre origin.
    """
    result = {hero: {} for hero in HEROES}

    def attach(hero, kind, fields, description):
        fields = copy.deepcopy(fields)
        for item in fields:
            item['id'] = f'v7-attached-{hero}-{kind}-' + item['id']
            item['space'] = 'unit'
            item['delay'], item['duration'] = 0, 1
        value = _entry(hero, [description, 'live shield lease only; ground attachment frame with native Y-up coordinates'],
                       field=fields)
        value['placement'] = 'ground'
        value['facing'] = kind in {'projectile', 'spell'}
        result[hero][kind] = value

    def field(hero, skill):
        return build(hero, skill, {})['stages']['field']

    for kind in ('universal', 'projectile'):
        attach('creeper', kind, field('creeper', 'defuse'),
               'complete transparent white-green high-pressure air capsule around the organic powder beast')
    for kind in ('universal', 'black', 'projectile'):
        attach('charged_creeper', kind, field('charged_creeper', 'defuse'),
               'open obsidian six-sided arrow lattice and stepped electric-cyan outer rim; no sphere')
    attach('ender_dragon', 'magic', field('ender_dragon', 'crystal'),
           'hollow amethyst crystal-nest facets for the real low-health magic ward')
    attach('ender_dragon', 'universal',
           [layer('white-crystal-form-transition-facets', _dragon_shield(WHITE), 'pulse', 'unit', speed=.35),
            layer('free-amethyst-transition-scales', _shards(AMETHYST, 8, .9, .3, .09), 'orbit', 'unit', speed=.3)],
           'open white crystal transition guard and free amethyst scales')
    attach('blaze', 'universal', field('blaze', 'stoke'),
           'twelve slim obsidian-gold rods and an open white-gold amber heat weave; no violet bubble')
    for kind in ('physical', 'universal', 'spell'):
        attach('wither', kind, field('wither', 'armor' if kind == 'physical' else 'ward'),
               'six solid charcoal skull-relief bone plaques on a tilted soul-thread orbit; no enclosing sphere')
    for kind in ('universal', 'magic', 'black'):
        attach('elder_guardian', kind,
               [layer('ancient-sea-white-black-teal-six-sided-tide-ward', _tide_cage(), 'pulse', 'unit', speed=.4)],
               'wave-white open hexagonal outer tide ward and black-teal ancient inner rim')
    attach('ghast', 'universal', field('ghast', 'updraft'),
           'open silver-white ghost-vapor helices around the real alabaster cube beast')
    attach('ghast', 'magic', field('ghast', 'cry_guard'),
           'open violet crying-ward ribs matching the v7 proximity-guard VFX sheet')
    brace = build('ravager', 'repair', {})['stages']['cast'][:1]
    brace[0]['motion'] = 'still'
    attach('ravager', 'projectile', brace,
           'riveted iron brow and ivory war-horn brace, actual two-arrow block lease')
    horn_guard = Mesh(IVORY, 'glass', .65).helix(.92, 1.2, 2.3, center=(0, .85, 0),
                                               width=.045, segments=32)
    horn_guard.helix(.84, 1.2, 2.3, FIRE, 'energy', .5, center=(0, .85, 0),
                     width=.025, segments=32)
    attach('ravager', 'universal', [layer('ivory-amber-momentum-spiral-guard', horn_guard, 'orbit', 'unit', speed=.35)],
           'stacked ivory and amber iron-fire momentum guard spirals; coarse beast-native geometry')
    return result
