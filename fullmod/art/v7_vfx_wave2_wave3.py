"""Native, y-up v7 VFX for the second and third monster waves.

The sixteen original VFX/form JPEGs were inspected directly.  Meshes here are
effect bodies, material fragments and short-lived form afterimages, never new
combat actors, colliders, world blocks, or client-estimated status counters.
Runtime fitting, heading, travel, channel/charge progress and target endpoints
come from ClientRegions.Sample.  Empty stages deliberately mean no such phase.
"""

import json
import math
from pathlib import Path

from vfx_scene_primitives import MATERIALS, MOTIONS, STAGES, Mesh, layer, scene


HEROES = {
    'bee': 'docs/art-concepts-v7-monsters/skill-vfx/08-bee-monster-vfx.jpg',
    'guardian': 'docs/art-concepts-v7-monsters/skill-vfx/16-guardian-monster-vfx.jpg',
    'phantom': 'docs/art-concepts-v7-monsters/skill-vfx/22-phantom-monster-vfx.jpg',
    'chicken_jockey': 'docs/art-concepts-v7-monsters/skill-vfx/12-chicken-jockey-monster-vfx.jpg',
    'cave_spider': 'docs/art-concepts-v7-monsters/skill-vfx/10-cave-spider-monster-vfx.jpg',
    'killer_rabbit': 'docs/art-concepts-v7-monsters/skill-vfx/18-killer-rabbit-monster-vfx.jpg',
    'silverfish': 'docs/art-concepts-v7-monsters/skill-vfx/26-silverfish-monster-vfx.jpg',
    'spider': 'docs/art-concepts-v7-monsters/skill-vfx/29-spider-monster-vfx.jpg',
}
SKILLS = {
    'bee': {'nectar', 'dust', 'wingbeat', 'flower', 'sting', 'nectar_return'},
    'guardian': {'quill', 'thread', 'flick', 'scale', 'prism'},
    'phantom': {'nightfall', 'climb', 'dive', 'bank', 'flyby'},
    'chicken_jockey': {'frenzy', 'lunge', 'rend', 'ironhide', 'carrion'},
    'cave_spider': {'poison', 'pinch', 'burrow', 'sac', 'mine'},
    'killer_rabbit': {'belly', 'roll', 'nap', 'sneeze', 'grove'},
    'silverfish': {'hide', 'gnaw', 'sidetrack', 'masonry', 'fault'},
    'spider': {'feet', 'pounce', 'spool', 'molt', 'snare', 'ambush_hit_v6'},
}
DIFFERENTIATING_FEATURES = {
    'bee': ('flat gold hexagonal comb plates', 'red poppies/yellow dandelions/blue orchids',
            'black-gold barbed needle and emerald droplets', 'four veined platinum wing traces'),
    'guardian': ('square cyan focus gates with orange laser', 'exactly twelve coral-orange thorns',
                 'exactly six orbiting cyan-gold diamond prism plates', 'three-section tail foam'),
    'phantom': ('swept midnight membrane and ivory bone-rib traces', 'sky-cyan wingtip ribbons',
                'lavender sleep spiral with ivory crescents and four-point stars', 'emerald hunting eye'),
    'chicken_jockey': ('three white-gold peck crescents', 'voxel white feathers and red sparks',
                       'single rider/chicken spectral afterimage with two chicken feet', 'mint-white escape wake'),
    'cave_spider': ('three-section cyan chitin traces with exactly eight legs', 'glass emerald venom sacs',
                    'dark teal nest with green veins', 'four impact-only poison gates; private marks unchanged'),
    'killer_rabbit': ('paired blood-stained steel claw cuts', 'hollow gold-white diamond parry',
                      'scarlet white-edged execution fan', 'white fur fragments and earned-kill healing cubes'),
    'silverfish': ('seven tapering silver stone-mimic segments', 'three tail feelers and dark iron jaws',
                   'jagged silver-purple fault with blue resource cubes', 'low brick fragments without world mutation'),
    'spider': ('charcoal-brown chitin with eight hooked legs', 'silver silk tether and scarlet binding ring',
               'hollow cracked grey exuvia', 'narrow rectangular silk corridor without green venom'),
}

GOLD, IVORY, GREEN = '#F5C84F', '#FFF4D5', '#64E88B'
CYAN, ORANGE, RED = '#4BE3ED', '#FF922D', '#EF3744'
NAVY, LAVENDER, SILK = '#202C59', '#9E76D2', '#E5E7E2'


def _entry(hero, features, **stages):
    return scene(HEROES[hero], [*DIFFERENTIATING_FEATURES[hero], *features], **stages)


def _plus(x=0, y=.55, z=0, size=.1, color=GREEN):
    return Mesh(color, 'energy').box(x, y, z, size * 3, size, size).box(x, y, z, size, size * 3, size)


def _cloud(color, count=15, radius=.75, height=.6, size=.05, material='solid', alpha=1, seed=0):
    mesh = Mesh(color, material, alpha)
    for i in range(count):
        a = i * 2.399963 + seed
        r = radius * (.25 + .75 * ((i * 7 + seed) % 17) / 16)
        mesh.box(math.cos(a) * r, .09 + height * ((i * 5 + 3) % 13) / 12,
                 math.sin(a) * r, size, size * (1 + i % 2), size,
                 rotation=(i * 11 % 60, i * 17 % 90, i * 7 % 60))
    return mesh


def _pixel_arc(color, radius=.8, start=-140, end=140, y=.05, thickness=.06,
               count=22, axis='y', center=(0, 0, 0), material='energy'):
    mesh = Mesh(color, material)
    for i in range(count):
        a = math.radians(start + (end - start) * i / (count - 1))
        p = (math.cos(a) * radius, y, math.sin(a) * radius)
        if axis == 'z':
            p = (p[0], p[2], y)
        elif axis == 'x':
            p = (y, p[0], p[2])
        mesh.box(*(p[k] + center[k] for k in range(3)), thickness,
                 thickness, thickness, rotation=(0, 0, 0))
    return mesh


def _diamond(color=GOLD, rim=IVORY, center=(0, 1, .45), size=.6, filled=False):
    x, y, z = center
    mesh = Mesh(color, 'energy')
    mesh.line([(x, y + size, z), (x + size * .65, y, z), (x, y - size, z),
               (x - size * .65, y, z), (x, y + size, z)], .042)
    mesh.line([(x, y + size * .78, z + .01), (x + size * .49, y, z + .01),
               (x, y - size * .78, z + .01), (x - size * .49, y, z + .01),
               (x, y + size * .78, z + .01)], .018, rim)
    if filled:
        mesh.shard(x, y, z, size * 1.12, size * 1.8, .065, CYAN, 'glass', .55)
    return mesh


def _comb(radius=.86, cells=12, color=GOLD):
    """Horizontal hexagonal plate wreath; it never encloses a body."""
    mesh = Mesh(color, 'energy')
    for i in range(cells):
        a = math.tau * i / cells
        x, z = math.cos(a) * radius, math.sin(a) * radius
        mesh.ring(.13, width=.017, center=(x, .07, z), segments=6)
        mesh.ring(.105, width=.055, center=(x, .065, z), segments=6,
                  material='glass', alpha=.24)
    return mesh


def _boundary(color=GOLD, shape='sphere', angle=70):
    mesh = Mesh(color, 'rune')
    if shape in {'line', 'box'}:
        mesh.line([(-.98, .045, 0), (-.98, .045, 1), (.98, .045, 1),
                   (.98, .045, 0), (-.98, .045, 0)], .018)
    elif shape == 'cone':
        half = math.radians(angle / 2)
        mesh.line([(math.sin(-half), .04, math.cos(half)), (0, .04, 0),
                   (math.sin(half), .04, math.cos(half))], .018)
        points = [(math.sin(-half + 2 * half * i / 18), .04,
                   math.cos(-half + 2 * half * i / 18)) for i in range(19)]
        mesh.line(points, .018)
    else:
        mesh.ring(.97, y=.045, width=.018, segments=32)
    return mesh


def _trail(color, edge=IVORY, width=.6, height=.5, length=1.6):
    mesh = Mesh(color, 'energy')
    for side in (-1, 1):
        points = [(side * width * (.7 + .18 * math.sin(i)), height + .06 * math.sin(i),
                   .15 - length * i / 7) for i in range(8)]
        mesh.line(points, .055).line([(x, y + .025, z) for x, y, z in points], .018, edge)
    return mesh


def _feathers(count=10, radius=.7, color=IVORY):
    mesh = Mesh(color, 'solid')
    for i in range(count):
        a = i * 2.399963
        x, z = math.cos(a) * radius, math.sin(a) * radius
        y = .2 + (i % 4) * .19
        mesh.line([(x - .06, y - .13, z), (x, y, z), (x + .05, y + .15, z)], .022)
        mesh.shard(x, y, z, .075, .25, .028, rotation=(20, i * 37, -25 + i % 3 * 25))
    return mesh


def _fangs(color, edge=IVORY, size=.65):
    mesh = Mesh(color, 'solid')
    for side in (-1, 1):
        mesh.line([(side * size * .75, .65, .05), (side * size * .6, .4, .25),
                   (side * size * .12, .22, .5)], .095)
        mesh.line([(side * size * .75, .66, .07), (side * size * .6, .41, .27),
                   (side * size * .12, .23, .52)], .026, edge, 'energy')
        mesh.shard(side * size * .18, .26, .5, .085, .3, .06, rotation=(65, 0, side * 25))
    return mesh


def _venom_sac(radius=.28, center=(0, .35, 0)):
    x, y, z = center
    mesh = Mesh('#138F73', 'glass', .6)
    # Three block cross-sections make an angular liquid-filled sac, not a shield bubble.
    for j, reach in enumerate((.68, 1, .68)):
        mesh.box(x, y + (j - 1) * radius * .52, z, radius * 2 * reach,
                 radius * .57, radius * 1.65 * reach)
    mesh.box(x, y, z, radius * .78, radius * 1.2, radius * .7, '#75F27D', 'energy', .8)
    mesh.line([(x - radius * .55, y - radius * .45, z + radius * .8),
               (x - radius * .55, y + radius * .45, z + radius * .8),
               (x + radius * .35, y + radius * .65, z + radius * .65)], .018, '#BBFFC1')
    mesh.shard(x, y - radius * 1.15, z, .065, radius * .5, .065, '#47EA82', 'glass', .8)
    return mesh


def _eight_leg_trace(cave=False, shell=False):
    body = '#284D63' if cave else '#443A35'
    edge = CYAN if cave else SILK
    mesh = Mesh('#D6D8D0' if shell else body, 'glass' if shell or cave else 'solid', .38 if cave or shell else .6)
    # Head/thorax/abdomen remain three distinct sections, all eight legs articulated.
    for z, w, h, d in ((.42, .38, .26, .3), (.05, .5, .3, .38), (-.43, .65, .42, .57)):
        if shell:
            mesh.arc(w * .5, -10, 170, width=.035, axis='z', center=(0, .38, z), segments=12)
            mesh.line([(-w * .5, .35, z - d * .5), (-w * .5, .35, z + d * .5)], .025)
            mesh.line([(w * .5, .35, z - d * .5), (w * .5, .35, z + d * .5)], .025)
        else:
            mesh.box(0, .38, z, w, h, d)
    for side in (-1, 1):
        for i in range(4):
            z = .31 - i * .2
            points = [(side * .2, .43, z), (side * (.6 + .06 * (i % 2)), .6, z + .25 - i * .15),
                      (side * (.83 + .06 * (i % 2)), .08, z + .36 - i * .2)]
            mesh.line(points, .045, edge if shell else body)
            mesh.box(*points[1], .075, .065, .075, '#7D8178' if shell else '#56615D')
    if shell:
        mesh.line([(-.13, .63, -.65), (.08, .56, -.43), (-.04, .55, -.2)], .025, '#8A8D85')
    elif cave:
        mesh.box(0, .43, -.47, .4, .21, .34, GREEN, 'glass', .45)
    return mesh


def _bee(skill, rule):
    pollen = _cloud('#F4CE45', 28, .83, .65, .055)
    pollen.extend(_cloud('#FFECA2', 17, .72, .75, .024, 'energy', seed=3))
    heal = _plus().extend(_cloud(GOLD, 10, .4, .6, .035))
    if skill in {'nectar', 'nectar_return'}:
        return _entry('bee', ['confirmed support proc' if skill == 'nectar' else 'confirmed kill-only nectar refund'],
            cast=[layer('v7-nectar-flat-comb-return' if skill == 'nectar_return' else 'v7-nectar-haste-flat-comb',
                        _comb(.62, 8 if skill == 'nectar_return' else 6), 'ripple', 'actor'),
                  layer('v7-nectar-golden-pollen-uplift', pollen, 'rise', 'actor', scale=(.6, .7, .6))],
            impact=[layer('v7-nectar-earned-heal-glitter', heal, 'rise', 'unit')])
    if skill == 'dust':
        haze = _cloud('#DBC054', 12, .76, .43, .14, 'smoke', .26)
        return _entry('bee', ['delayed aimed pollen cloud', 'gold particulate core and soft matte pollen haze'],
            windup=[layer('v7-dust-leg-pollen-clumps', pollen, 'pulse', 'actor', scale=(.35, .4, .35), offset=(0, .6, -.2))],
            warning=[layer('v7-dust-public-delayed-boundary', _boundary(), 'pulse', 'ground')],
            cast=[layer('v7-dust-solid-gold-pollen-release', pollen, 'shatter', 'fit'),
                  layer('v7-dust-soft-pollen-haze', haze, 'billow', 'fit')],
            field=[layer('v7-dust-real-region-gold-specks', pollen, 'rise', 'fit')],
            impact=[layer('v7-dust-renewal-green-gold-plus', heal, 'grow', 'unit')])
    if skill == 'wingbeat':
        wings = Mesh('#F1ECCF', 'glass', .3)
        for side in (-1, 1):
            for z in (-.15, .17):
                points = [(side * .18, .8, z), (side * .9, 1.28, z - .16),
                          (side * 1.05, 1.08, z - .44), (side * .18, .8, z)]
                wings.line(points, .027, IVORY)
                wings.line([points[0], points[2]], .012, GOLD)
        return _entry('bee', ['four platinum veined wing imprints', 'two gold-white S wakes follow each actual recast'],
            warning=[layer('v7-wingbeat-real-landing-support-boundary', _boundary(), 'pulse', 'fit')],
            cast=[layer('v7-wingbeat-four-veined-wings', wings, 'flutter', 'actor'),
                  layer('v7-wingbeat-paired-gold-white-wakes', _trail(GOLD), 'wave', 'actor')],
            field=[layer('v7-wingbeat-flat-landing-honeycomb', _comb(), 'ripple', 'fit')],
            impact=[layer('v7-wingbeat-ally-flat-comb-contact', _comb(.48, 6), 'grow', 'unit')])
    if skill == 'flower':
        flowers, leaves = Mesh('#477D35'), Mesh('#629642')
        for i in range(15):
            a, r = i * 2.399963, .16 + .66 * ((i * 7) % 15) / 14
            x, z, h = math.cos(a) * r, math.sin(a) * r, .24 + .055 * (i % 3)
            flowers.box(x, h * .5, z, .02, h, .02)
            flower_color = ('#C92B2B', '#F6D23E', '#428ACC')[i % 3]
            for dx, dz in ((-.04, 0), (.04, 0), (0, -.04), (0, .04)):
                flowers.box(x + dx, h, z + dz, .063, .065, .063, flower_color)
            flowers.box(x, h + .03, z, .032, .035, .032, '#422E22' if i % 3 == 0 else GOLD)
            leaves.box(x + .025, h * .5, z, .075, .023, .036, rotation=(0, i * 27, 20))
        pluses = Mesh()
        for i in range(7):
            a = math.tau * i / 7
            pluses.extend(_plus(math.cos(a) * .6, .5 + i % 3 * .15, math.sin(a) * .6, .026,
                                GREEN if i % 2 else GOLD))
        return _entry('bee', ['voxel flower garden with green-gold healing crosses', 'actual linear-falloff aura lease'],
            cast=[layer('v7-flower-poppy-dandelion-orchid-garden', flowers, 'rise', 'fit'),
                  layer('v7-flower-flat-comb-boundary', _comb(.92, 16), 'grow', 'fit')],
            field=[layer('v7-flower-persistent-three-species-meadow', flowers, 'flutter', 'fit', speed=.2),
                   layer('v7-flower-green-leaves', leaves, 'flutter', 'fit', speed=.4),
                   layer('v7-flower-seven-green-gold-healing-crosses', pluses, 'rise', 'fit'),
                   layer('v7-flower-golden-pollen-rain', pollen, 'fall', 'fit', scale=(1, .5, 1))],
            impact=[layer('v7-flower-real-renewal-contact', heal, 'rise', 'unit')])
    if skill == 'sting':
        angle = rule.get('area', {}).get('angle', 70)
        needles, droplets = Mesh('#282B25'), Mesh('#51E288', 'glass', .75)
        for i in range(9):
            a = math.radians(-angle * .43 + angle * .86 * i / 8)
            x, z = math.sin(a), math.cos(a)
            needles.line([(x * .16, .08, z * .16), (x * .91, .08, z * .91)], .035, '#252923', 'solid')
            needles.line([(x * .28, .1, z * .28), (x * .88, .1, z * .88)], .012, GOLD, 'energy')
            # Two side barbs on each long black-gold needle.
            for side in (-1, 1):
                needles.line([(x * .66, .08, z * .66), (x * .58 + side * .035, .08, z * .58)], .022)
            droplets.shard(x * .76, .17 + i % 3 * .13, z * .76, .04, .16, .04, rotation=(25, i * 25, 0))
        return _entry('bee', ['barbed needle cone and emerald venom droplets', 'five-metre horizontal nest-guard comb wave'],
            windup=[layer('v7-sting-retractile-black-gold-tail-charge', _fangs('#302D22', GOLD, .35), 'grow', 'actor', offset=(0, .3, -.5))],
            warning=[layer('v7-sting-actual-cone-warning', _boundary(GOLD, 'cone', angle), 'pulse', 'fit',
                           offset=(0, -float(rule.get('area', {}).get('originHeight', 0)), 0))],
            cast=[layer('v7-sting-nine-barbed-black-gold-needles', needles, 'grow', 'fit'),
                  layer('v7-sting-emerald-liquid-spray', droplets, 'shatter', 'fit'),
                  layer('v7-sting-five-metre-flat-honeycomb-wave', _comb(.9, 18), 'ripple', 'actor', scale=(5, 1, 5))],
            impact=[layer('v7-sting-venom-drop-contact', _venom_sac(.1, (0, .4, 0)), 'shatter', 'unit'),
                    layer('v7-sting-white-gold-protection-flash', _comb(.45, 6), 'grow', 'unit')])
    raise KeyError(('bee', skill))


def _guardian_thorns():
    mesh = Mesh(ORANGE, 'solid')
    for i in range(12):
        a = math.tau * i / 12
        x, z = math.sin(a), math.cos(a)
        mesh.spike(x * .65, .8 + (i % 3 - 1) * .25, z * .65, .48, .14,
                   rotation=(75, math.degrees(a), 0))
        mesh.spike(x * .79, .8 + (i % 3 - 1) * .25, z * .79, .24, .065,
                   '#FFE6A0', 'energy', rotation=(75, math.degrees(a), 0))
    return mesh


def _guardian_prisms():
    mesh = Mesh(CYAN, 'glass', .55)
    for i in range(6):
        a = math.tau * i / 6
        x, z = math.sin(a) * 1.02, math.cos(a) * 1.02
        mesh.extend(_diamond(GOLD, '#A7FFFF', (x, 1 + .13 * (i % 2), z), .32, filled=True))
    return mesh


def _guardian(skill, rule):
    thorns, prisms = _guardian_thorns(), _guardian_prisms()
    hit = _cloud(ORANGE, 16, .6, .65, .055, 'energy').extend(_cloud(CYAN, 9, .5, .55, .04, 'glass', .65))
    if skill == 'quill':
        return _entry('guardian', ['close-hit thorn retaliation proc only'],
            cast=[layer('v7-quill-twelve-coral-thorns-retaliation', thorns, 'grow', 'actor')],
            impact=[layer('v7-quill-coral-cyan-crystal-contact', hit, 'shatter', 'unit'),
                    layer('v7-quill-reveal-red-diamond', _diamond(RED, GOLD, (0, 1.45, 0), .22), 'pulse', 'unit')])
    if skill == 'thread':
        gates = Mesh(CYAN, 'glass', .6)
        for i in range(5):
            z, r = -.82 + i * .32, .34 - i * .025
            gates.line([(-r, -r, z), (-r, r, z), (r, r, z), (r, -r, z), (-r, -r, z)], .038)
            gates.line([(-r * .83, -r * .83, z + .012), (-r * .83, r * .83, z + .012),
                        (r * .83, r * .83, z + .012), (r * .83, -r * .83, z + .012)], .012, '#B4FFFF')
        beam = Mesh(ORANGE, 'energy').line([(0, 0, -1), (0, 0, 1)], .072)
        beam.line([(0, .005, -1), (0, .005, 1)], .024, '#FFF4BD')
        return _entry('guardian', ['five square cyan focus gates with incandescent orange core',
                                  'true actor-eye to locked-target channel; interruptions end the lease'],
            windup=[layer('v7-thread-square-focus-charge', gates, 'pulse', 'link', alpha=.45)],
            warning=[layer('v7-thread-confirmed-target-reticle', _diamond(ORANGE, CYAN, (0, 0, 0), .3), 'pulse', 'target')],
            cast=[layer('v7-thread-five-square-focus-gates', gates, 'pulse', 'link'),
                  layer('v7-thread-orange-white-laser', beam, 'flicker', 'link')],
            field=[layer('v7-thread-channel-orange-white-core', beam, 'flicker', 'link'),
                   layer('v7-thread-channel-cyan-square-gates', gates, 'pulse', 'link')],
            impact=[layer('v7-thread-orange-laser-endpoint', hit, 'shatter', 'target')])
    if skill == 'flick':
        foam = Mesh(CYAN, 'glass', .5)
        for i in range(3):
            foam.extend(_pixel_arc('#A1F3F2' if i % 2 else CYAN, .46 + .13 * i, -130, 100,
                                   thickness=.045, count=18, axis='z', center=(0, .55, -.2 - i * .19)))
        return _entry('guardian', ['three-section retreating tail wash with white foam crest'],
            cast=[layer('v7-flick-three-section-crescent-tailwash', foam, 'recoil', 'actor'),
                  layer('v7-flick-cyan-white-retreat-wake', _trail(CYAN, '#DDFDF5', .35, .25, 1.6), 'wave', 'actor')],
            impact=[layer('v7-flick-white-foam-spray', _cloud('#DBFFFF', 15, .5, .45, .045, 'glass', .6), 'rise', 'unit')])
    if skill == 'scale':
        return _entry('guardian', ['twelve fully extended orange thorns and exactly six independent diamond plates',
                                  'cyan-gold counter-prisms replace the spherical purple bubble'],
            cast=[layer('v7-scale-exact-twelve-coral-thorns', thorns, 'grow', 'actor'),
                  layer('v7-scale-exact-six-cyan-gold-prism-plates', prisms, 'orbit', 'actor', speed=.55),
                  layer('v7-scale-actual-three-metre-shock-ring', _boundary(CYAN), 'ripple', 'fit')],
            impact=[layer('v7-scale-coral-prism-knockback-contact', hit, 'shatter', 'unit')])
    if skill == 'prism':
        floor, crystals = Mesh('#273E40', 'solid'), Mesh(CYAN, 'glass', .66)
        beams = Mesh(ORANGE, 'energy')
        for side in (-1, 1):
            beams.line([(side * .54, .17, 0), (side * .54, .17, 1)], .048)
            beams.line([(side * .54, .18, 0), (side * .54, .18, 1)], .014, '#FFF5CD')
            for i in range(6):
                z = (i + .5) / 6
                floor.box(side * .76, .04, z, .32, .09, .13)
                crystals.shard(side * .78, .24 + i % 2 * .12, z, .19, .48, .03,
                               ORANGE if i % 2 else CYAN, rotation=(0, 0, side * 18))
        return _entry('guardian', ['paired orange rails with cyan-orange crystal banks', 'corridor fits true drag start/end width and length'],
            cast=[layer('v7-prism-stone-crystal-corridor-banks', floor, 'grow', 'fit', forward=True),
                  layer('v7-prism-double-orange-white-rails', beams, 'flicker', 'fit', forward=True),
                  layer('v7-prism-cut-cyan-orange-crystal-columns', crystals, 'rise', 'fit', forward=True)],
            field=[layer('v7-prism-refraction-corridor-rails', beams, 'flicker', 'fit', forward=True)],
            impact=[layer('v7-prism-orange-cyan-resistance-fracture', hit, 'shatter', 'unit')])
    raise KeyError(('guardian', skill))


def _phantom_wings():
    mesh = Mesh(NAVY, 'glass', .35)
    for side in (-1, 1):
        outline = [(side * .12, .78, .4), (side * 1.12, .88, -.18),
                   (side * .7, .76, -.48), (side * .8, .75, -.66), (side * .16, .72, -.38)]
        mesh.line(outline, .075)
        mesh.line(outline[:2], .025, '#D1D1BE', 'solid')
        for i in range(3):
            mesh.line([(side * .15, .78, .3 - i * .15), (side * (.65 + i * .15), .78, -.4 - i * .08)],
                      .018, '#D1D1BE', 'solid')
    return mesh


def _moons():
    mesh = Mesh(IVORY, 'solid')
    for i in range(6):
        a = math.tau * i / 6
        x, z, y = math.cos(a) * .62, math.sin(a) * .62, .45 + i % 3 * .2
        mesh.extend(_pixel_arc(IVORY, .11, -55, 210, thickness=.028, count=10,
                               axis='z', center=(x, y, z), material='solid'))
        mesh.arc(.105, -55, 210, width=.026, color=IVORY, material='solid',
                 axis='z', center=(x, y, z), segments=12)
        mesh.extend(_plus(x * .75, y + .2, z * .75, .016, '#F9DFA4'))
    return mesh


def _phantom(skill, rule):
    wings = _phantom_wings()
    wake = _trail('#376BAF', '#8BE7FF', .8, .78, 2.1)
    if skill == 'nightfall':
        eye = _diamond('#76FF3E', '#C7FF93', (0, 1.6, 0), .35)
        eye.glyph('eye', (0, 1.6, .025), .28, '#72FB3A').box(0, 1.6, .035, .045, .16, .035, '#0C3224')
        return _entry('phantom', ['earned low-health prey hunt proc with green night-eye'],
            cast=[layer('v7-nightfall-emerald-night-eye', eye, 'pulse', 'unit'),
                  layer('v7-nightfall-midnight-energy-floor', _pixel_arc('#3675BC', .7, -180, 180), 'ripple', 'actor')],
            impact=[layer('v7-nightfall-confirmed-prey-eye', eye, 'grow', 'unit')])
    if skill == 'climb':
        return _entry('phantom', ['swept delta membrane/bone trace with cyan wingtip flow', 'small real landing region, no invented dive damage'],
            warning=[layer('v7-climb-actual-small-landing-boundary', _boundary('#70B8DE'), 'pulse', 'fit', alpha=.5)],
            cast=[layer('v7-climb-swept-delta-bonewing-trace', wings, 'recoil', 'actor'),
                  layer('v7-climb-sky-cyan-wingtip-ribbons', wake, 'wave', 'actor')],
            field=[layer('v7-climb-small-landing-airwave', _pixel_arc(CYAN, .9, -180, 180), 'ripple', 'fit')],
            impact=[layer('v7-climb-sky-blue-air-chips', _cloud(CYAN, 14, .5, .5, .035, 'energy'), 'rise', 'unit')])
    if skill == 'dive':
        descent = Mesh('#3A4DA2', 'energy')
        for side in (-1, 0, 1):
            p = [(side * .45, 2.1, -.9), (side * .3, 1.3, -.45), (side * .12, .15, 0)]
            descent.line(p, .08 if side else .1).line(p, .022, '#9CEFFF')
        return _entry('phantom', ['slanted three-wing diving streaks and indigo circular ground strike'],
            warning=[layer('v7-dive-actual-aimed-circle-warning', _boundary('#9E8FE9'), 'pulse', 'fit')],
            cast=[layer('v7-dive-indigo-cyan-descending-wingstreaks', descent, 'fall', 'unit'),
                  layer('v7-dive-midnight-landing-crest', _pixel_arc(NAVY, .9, -180, 180, thickness=.075), 'ripple', 'fit')],
            impact=[layer('v7-dive-lavender-cyan-wing-fragments', _cloud('#845BD2', 20, .65, .55, .045, 'energy')
                          .extend(_cloud(CYAN, 9, .6, .6, .035)), 'shatter', 'unit')])
    if skill == 'bank':
        spiral = Mesh('#8061C7', 'energy')
        for side in (0, math.pi):
            spiral.line([(math.cos(i * .26 + side) * (.12 + .73 * i / 34), .05 + i % 3 * .008,
                          math.sin(i * .26 + side) * (.12 + .73 * i / 34)) for i in range(35)], .025)
        dust = _cloud(LAVENDER, 22, .85, .62, .08, 'smoke', .32)
        moons = _moons()
        return _entry('phantom', ['double lavender sleep-dust spiral', 'silver-gold voxel crescents and four-corner stars'],
            warning=[layer('v7-bank-public-sleep-boundary', _boundary(LAVENDER), 'pulse', 'fit')],
            cast=[layer('v7-bank-upraised-bonewing-brake-trace', wings, 'flutter', 'actor', rotation=(0, 0, 12)),
                  layer('v7-bank-lavender-stardust-downpour', dust, 'fall', 'fit')],
            field=[layer('v7-bank-double-lavender-ground-spiral', spiral, 'spin', 'fit', speed=.2),
                   layer('v7-bank-silver-gold-crescents-fourpoint-stars', moons, 'flutter', 'fit', speed=.4),
                   layer('v7-bank-drifting-sleep-mist', dust, 'billow', 'fit')],
            impact=[layer('v7-bank-sleep-moon-star-contact', moons, 'rise', 'unit', scale=(.6, .6, .6))])
    if skill == 'flyby':
        arrows, track = Mesh('#6CEC6F', 'energy'), Mesh(NAVY, 'glass', .26)
        track.box(0, .025, .5, 1.8, .025, 1)
        for i in range(8):
            z = (i + .5) / 8
            arrows.line([(-.78, .09, z - .05), (0, .12, z + .04), (.78, .09, z - .05)], .027)
        air = Mesh(CYAN, 'energy')
        for side in (-1, 1):
            air.line([(side * .65, .7, 0), (side * .5, .84, .3), (side * .7, .74, .65), (side * .6, .8, 1)], .027)
        dream = _cloud('#AE5EDE', 15, .6, .65, .055, 'glass', .75).extend(_cloud(CYAN, 10, .65, .55, .035))
        return _entry('phantom', ['midnight/emerald formation lane follows dragged endpoints', 'sleep-only magenta-cyan dream break stays contact-gated'],
            cast=[layer('v7-flyby-midnight-airstrike-lane', track, 'grow', 'fit', forward=True),
                  layer('v7-flyby-emerald-formation-chevrons', arrows, 'wave', 'fit', forward=True)],
            field=[layer('v7-flyby-cyan-wingtip-flight-rails', air, 'wave', 'fit', forward=True),
                   layer('v7-flyby-real-line-formation-chevrons', arrows, 'flicker', 'fit', forward=True)],
            impact=[layer('v7-flyby-indigo-wing-contact', _cloud('#537DD0', 12, .5, .6, .04), 'shatter', 'unit'),
                    layer('v7-flyby-sleep-confirmed-dreambreak', dream, 'shatter', 'unit', whenBuff='sleep', subject='target')])
    raise KeyError(('phantom', skill))


def _spectral_chicken_rider():
    """One joined two-footed chicken/rider imprint, never independent units."""
    mesh = Mesh('#FFE7A3', 'glass', .27)
    mesh.box(0, .55, -.14, .68, .64, .72).box(0, .92, .27, .39, .46, .4)
    mesh.box(0, 1.2, .3, .11, .18, .25, '#D44738').shard(0, .9, .54, .17, .28, .17, GOLD, rotation=(90, 0, 0))
    for side in (-1, 1):
        mesh.line([(side * .22, .35, .03), (side * .22, .1, .12), (side * .3, .07, .3)], .055, GOLD)
        mesh.line([(side * .3, .65, -.08), (side * .72, .83, -.24), (side * .61, .4, -.4)], .045, IVORY)
    mesh.box(0, 1.08, -.12, .35, .48, .27).box(0, 1.48, -.09, .38, .37, .34)
    mesh.box(0, 1.68, -.09, .42, .07, .38, '#987C4C')
    return mesh


def _chicken_jockey(skill, rule):
    feathers = _feathers(12)
    if skill == 'frenzy':
        return _entry('chicken_jockey', ['actual owned flock status proc; never guessed nearby chicken counts'],
            cast=[layer('v7-frenzy-five-slot-status-feather-wake', _feathers(5, .5), 'flutter', 'actor'),
                  layer('v7-frenzy-gold-speed-ripple', _pixel_arc(GOLD, .65, -180, 180), 'ripple', 'actor')],
            impact=[layer('v7-frenzy-earned-flock-feather-contact', _feathers(4, .3), 'rise', 'unit')])
    if skill == 'lunge':
        crescents = []
        for i in range(3):
            mesh = _pixel_arc(IVORY, .58 + i * .14, -65, 90, thickness=.06, count=18,
                              axis='z', center=(0, .8 + i * .04, .2 + i * .16))
            mesh.arc(.53 + i * .14, -65, 90, width=.035, color=GOLD, axis='z',
                     center=(0, .8 + i * .04, .2 + i * .16), segments=18)
            crescents.append(layer(f'v7-lunge-peck-crescent-{i + 1}', mesh, 'sweep', 'actor', delay=i * .17, duration=.6))
        return _entry('chicken_jockey', ['three staggered white-gold rider-and-beak slashes; one real lunge'],
            warning=[layer('v7-lunge-real-landing-circle', _boundary(GOLD), 'pulse', 'fit')],
            cast=[*crescents, layer('v7-lunge-flapping-white-feathers', feathers, 'flutter', 'actor')],
            impact=[layer('v7-lunge-three-peck-red-contact-sparks', _cloud(RED, 11, .5, .6, .045, 'energy'), 'shatter', 'unit'),
                    layer('v7-lunge-white-feather-contact', _feathers(5, .4), 'flutter', 'unit')])
    if skill == 'rend':
        swirl = _pixel_arc(GOLD, .75, -150, 150, thickness=.045)
        swirl.extend(_pixel_arc(IVORY, .48, -80, 240, thickness=.05))
        return _entry('chicken_jockey', ['owned summon entry feather vortex; real summons provide the chickens'],
            cast=[layer('v7-rend-white-gold-flock-entry-swirl', swirl, 'spin', 'actor'),
                  layer('v7-rend-white-feather-summon-plume', feathers, 'rise', 'actor')],
            impact=[layer('v7-rend-golden-flock-entry-flash', _cloud(GOLD, 12, .6, .35, .04), 'rise', 'unit')])
    if skill == 'ironhide':
        return _entry('chicken_jockey', ['single spectral rider/chicken afterimage at escape source', 'mint-white cleanse escape ribbons; no mount actor split'],
            cast=[layer('v7-ironhide-single-spectral-human-chicken-imprint', _spectral_chicken_rider(), 'shatter', 'unit'),
                  layer('v7-ironhide-white-feather-explosion', feathers, 'shatter', 'actor'),
                  layer('v7-ironhide-mint-white-escape-S-wake', _trail('#7AEBB9', '#F6FFF0', .4, .55, 2.1), 'recoil', 'actor')],
            impact=[layer('v7-ironhide-soft-cleanse-feather-wind', _feathers(7, .45, '#EEFFF1'), 'flutter', 'unit')])
    if skill == 'carrion':
        spiral = Mesh(IVORY, 'energy')
        spiral.line([(math.cos(i * .31) * (.12 + .75 * i / 29), .09,
                      math.sin(i * .31) * (.12 + .75 * i / 29)) for i in range(30)], .055)
        spiral.line([(math.cos(i * .31) * (.12 + .75 * i / 29), .11,
                      math.sin(i * .31) * (.12 + .75 * i / 29)) for i in range(30)], .02, GOLD)
        return _entry('chicken_jockey', ['delayed aimed white-gold battle-flock spiral', 'red warning ticks and white feather storm'],
            warning=[layer('v7-carrion-actual-flock-warning', _boundary(RED), 'pulse', 'fit')],
            cast=[layer('v7-carrion-white-gold-storm-spiral', spiral, 'spin', 'fit'),
                  layer('v7-carrion-rising-white-feather-storm', feathers, 'flutter', 'fit')],
            impact=[layer('v7-carrion-red-gold-flock-hit', _cloud(RED, 12, .5, .6, .045).extend(_cloud(GOLD, 8, .5, .5, .035)), 'shatter', 'unit')])
    raise KeyError(('chicken_jockey', skill))


def _poison_contact_layers(prefix, four=False):
    layers = [layer(prefix + '-single-venom-drop', _venom_sac(.105, (0, .43, 0)), 'shatter', 'unit')]
    if four:
        # These are short contact flashes from confirmed hit counts, not live/private marks.
        for i in range(4):
            flash = Mesh('#8BFA76', 'energy').line([(-.18, .15, 0), (.18, .5 + i * .05, 0)], .025)
            flash.extend(_plus(0, .45, 0, .025, GREEN))
            layers.append(layer(f'{prefix}-confirmed-poison-contact-{i + 1}', flash, 'shatter', 'unit',
                                delay=i * .12, duration=.55, whenBuff='poison', minStacks=i + 1, subject='target'))
    return layers


def _cave_spider(skill, rule):
    fangs = _fangs('#3C9775', '#B1FC70')
    drops = _cloud('#68EF83', 19, .75, .58, .06, 'glass', .68)
    if skill == 'poison':
        return _entry('cave_spider', ['poison application is a contact droplet; persistent four-stack display remains private'],
            cast=[layer('v7-poison-cyan-chitin-green-fang-glint', fangs, 'recoil', 'actor', scale=(.5, .5, .5))],
            impact=_poison_contact_layers('v7-poison'))
    if skill == 'pinch':
        return _entry('cave_spider', ['paired fluorescent-green chitinous fangs', 'one-to-four poison flashes use actual target hit snapshot'],
            windup=[layer('v7-pinch-green-venom-jaw-charge', _venom_sac(.14, (0, .6, .3)), 'pulse', 'actor')],
            cast=[layer('v7-pinch-drooling-green-chitin-fangs', fangs, 'sweep', 'actor'),
                  layer('v7-pinch-actual-radius-green-toxin-pulse', _boundary('#64D87C'), 'ripple', 'fit')],
            impact=[layer('v7-pinch-paired-fang-contact', fangs, 'recoil', 'unit', scale=(.7, .7, .7)),
                    *_poison_contact_layers('v7-pinch', True)])
    if skill == 'burrow':
        cubes = Mesh('#366383', 'glass', .3)
        for i in range(6):
            z = -.2 - i * .23
            cubes.line([(-.3, .2, z), (-.3, .65, z), (.3, .65, z), (.3, .2, z)], .025, CYAN if i % 2 else '#344A7C')
        return _entry('cave_spider', ['low three-section eight-leg chitin imprint', 'hollow cyan invulnerability fragments with indigo rear-body dissolution'],
            cast=[layer('v7-burrow-three-section-eight-leg-chitin-trace', _eight_leg_trace(True), 'shatter', 'actor'),
                  layer('v7-burrow-six-hollow-cyan-shadow-afterframes', cubes, 'recoil', 'actor'),
                  layer('v7-burrow-indigo-rear-voxel-dissolution', _cloud('#293F6E', 14, .45, .35, .07, 'smoke', .3),
                        'shatter', 'actor', offset=(0, 0, -.7))],
            impact=[layer('v7-burrow-gap-exit-cyan-shards', _cloud(CYAN, 13, .5, .4, .04, 'energy'), 'shatter', 'unit')])
    if skill == 'sac':
        arc = Mesh('#67CBA5', 'rune', .6)
        for i in range(16):
            t = i / 15
            arc.box(0, math.sin(math.pi * t) * .7, t, .025, .03, .025)
        return _entry('cave_spider', ['angular transparent emerald liquid sac', 'dotted throw guide uses actual source-target link'],
            windup=[layer('v7-sac-glass-emerald-abdomen-venom', _venom_sac(.2, (0, .6, -.35)), 'pulse', 'actor')],
            warning=[layer('v7-sac-real-source-target-dotted-throw', arc, 'still', 'link', forward=True),
                     layer('v7-sac-falling-angular-glass-payload', _venom_sac(.28), 'fall', 'unit'),
                     layer('v7-sac-actual-delayed-poison-boundary', _boundary('#58C18D'), 'pulse', 'fit')],
            cast=[layer('v7-sac-emerald-liquid-rupture', drops, 'shatter', 'fit')],
            impact=[layer('v7-sac-two-drop-contact', _venom_sac(.12, (-.16, .4, 0)).extend(_venom_sac(.12, (.16, .45, 0))), 'fall', 'unit'),
                    layer('v7-sac-glowing-liquid-splash', drops, 'shatter', 'unit', scale=(.65, .65, .65))])
    if skill == 'mine':
        web, veins = Mesh('#24575C', 'solid'), Mesh('#6BED68', 'energy')
        for r in (.4, .68, .92):
            web.ring(r, y=.05, width=.02, segments=12)
        for i in range(12):
            a = math.tau * i / 12
            x, z = math.sin(a), math.cos(a)
            web.line([(x * .22, .05, z * .22), (x * .7, .05, z * .7), (x * .92, .25, z * .92)], .03)
            veins.line([(x * .2, .035, z * .2), (x * .52 + .05, .035, z * .52), (x * .9, .035, z * .9)], .013)
        return _entry('cave_spider', ['dark teal raised nest silk and luminous green ground veins', 'real repeat-region lease and summon entry only'],
            warning=[layer('v7-mine-actual-nest-warning', _boundary('#5AAB8D'), 'pulse', 'fit')],
            cast=[layer('v7-mine-dark-teal-nest-opens', web, 'grow', 'fit'), layer('v7-mine-green-toxic-veins', veins, 'flicker', 'fit')],
            field=[layer('v7-mine-dark-teal-web-nest', web, 'pulse', 'fit', speed=.4),
                   layer('v7-mine-glowing-green-venom-veins', veins, 'flicker', 'fit'),
                   layer('v7-mine-glass-venom-bubbles', drops, 'rise', 'fit')],
            impact=_poison_contact_layers('v7-mine', True))
    raise KeyError(('cave_spider', skill))


def _claws(count=2, color=IVORY, blood=RED):
    mesh = Mesh(color, 'solid')
    for i in range(count):
        x = (i - (count - 1) / 2) * .25
        points = [(x - .3, .22, -.22), (x - .09, .5, .05), (x + .22, .72, .3)]
        mesh.line(points, .075).line([(a, b - .04, c) for a, b, c in points], .027, blood, 'energy')
    return mesh


def _killer_rabbit(skill, rule):
    claws = _claws()
    if skill == 'belly':
        heal = _cloud('#7DEAA0', 10, .45, .8, .065, 'glass', .7)
        heal.extend(_plus(0, .6, 0, .045))
        return _entry('killer_rabbit', ['earned-kill white/scarlet reset vortex and green healing cubes'],
            cast=[layer('v7-belly-kill-reset-white-scarlet-wind', _pixel_arc(IVORY, .7, -160, 160)
                        .extend(_pixel_arc(RED, .5, 20, 300)), 'spin', 'actor'),
                  layer('v7-belly-earned-kill-heal-cubes', heal, 'rise', 'actor')],
            impact=[layer('v7-belly-kill-return-green-flash', heal, 'grow', 'unit')])
    if skill == 'roll':
        return _entry('killer_rabbit', ['white fur ballistic leap trail', 'paired blood-stained steel claw contact'],
            warning=[layer('v7-roll-real-leap-landing-circle', _boundary('#E8DBCF'), 'pulse', 'fit')],
            cast=[layer('v7-roll-white-fur-leap-wakes', _trail('#D8E5E2', '#F9FFF1', .32, .35, 1.5), 'wave', 'actor'),
                  layer('v7-roll-bloodsteel-paired-claws', claws, 'sweep', 'actor')],
            impact=[layer('v7-roll-landing-claw-laceration', claws, 'shatter', 'unit'),
                    layer('v7-roll-fur-and-blood-chips', _cloud(IVORY, 12, .6, .35, .04).extend(_cloud(RED, 9, .45, .4, .03)), 'shatter', 'unit')])
    if skill == 'nap':
        return _entry('killer_rabbit', ['targeted twin steel throat bite', 'consumed laceration accent reads exact consumed-buff lease'],
            cast=[layer('v7-nap-steel-blood-fang-lunge', _fangs('#DADCD7', RED, .45), 'recoil', 'actor')],
            impact=[layer('v7-nap-confirmed-throat-bite', _fangs('#DDDCD5', RED, .45), 'recoil', 'unit'),
                    layer('v7-nap-consumed-laceration-red-cut', _claws(3, RED, IVORY), 'shatter', 'unit',
                          whenConsumedBuff='killer_rabbit_laceration_v6')])
    if skill == 'sneeze':
        return _entry('killer_rabbit', ['hollow gold-white geometric diamond spell parry', 'white cyan backward flip ribbon'],
            cast=[layer('v7-sneeze-hollow-gold-white-diamond-parry', _diamond(GOLD, IVORY, (0, .8, .55), .55), 'grow', 'actor'),
                  layer('v7-sneeze-white-cyan-backflip-arc', _pixel_arc('#DDF7FA', .65, -80, 100, thickness=.055,
                        axis='x', center=(0, .5, -.35)), 'recoil', 'actor')],
            impact=[layer('v7-sneeze-gold-diamond-parry-flash', _diamond(GOLD, IVORY, (0, .65, 0), .3), 'shatter', 'unit')])
    if skill == 'grove':
        angle = rule.get('area', {}).get('angle', 65)
        fan = Mesh(RED, 'energy')
        for i in range(17):
            a = math.radians(-angle / 2 + angle * i / 16)
            p = [(math.sin(a) * .18, .4, math.cos(a) * .18),
                 (math.sin(a) * .95, .4 + .1 * math.sin(i), math.cos(a) * .95)]
            fan.line(p, .036).line([(x, y + .02, z) for x, y, z in p], .012, '#FFF6E8')
        return _entry('killer_rabbit', ['scarlet white-edged execution fan fits real 65-degree cone', 'hit contact does not invent a successful kill'],
            cast=[layer('v7-grove-scarlet-white-execution-fan', fan, 'grow', 'fit'),
                  layer('v7-grove-twin-bloodsteel-claw-cuts', claws, 'sweep', 'actor')],
            impact=[layer('v7-grove-white-true-damage-claw-flash', _claws(3, '#FFFDF1', RED), 'shatter', 'unit'),
                    layer('v7-grove-scarlet-execution-fragments', _cloud(RED, 18, .7, .65, .045, 'energy'), 'shatter', 'unit')])
    raise KeyError(('killer_rabbit', skill))


def _silver_segments():
    mesh = Mesh('#9DABA7', 'glass', .34)
    for i in range(7):
        z, w, h = .55 - i * .2, .48 - i * .044, .3 - i * .022
        mesh.box(0, h * .5 + .06, z, w, h, .17)
        mesh.line([(-w * .5, h + .06, z), (0, h + .08, z), (w * .5, h + .06, z)], .016, '#DCE0D4')
        mesh.box(w * .2, h + .07, z, w * .35, .06, .07, '#6A785B', 'solid', .65)
    for side in (-1, 1):
        mesh.line([(side * .12, .13, .6), (side * .24, .14, .75), (side * .12, .11, .9)], .045, '#374342', 'solid')
    for i in (-1, 0, 1):
        mesh.line([(i * .045, .12, -.68), (i * .2, .1, -.98)], .016, '#D4D9D3')
    return mesh


def _stone_rim():
    mesh = Mesh('#687477')
    for i in range(20):
        a = math.tau * i / 20
        mesh.box(math.sin(a) * .85, .06 + i % 3 * .035, math.cos(a) * .85, .16, .13, .15,
                 '#85908C' if i % 3 else '#626D60', rotation=(0, i * 18, 0))
    return mesh


def _silverfish(skill, rule):
    stones = _cloud('#88928B', 18, .78, .45, .1)
    resource = _cloud('#5EBFE9', 9, .55, .8, .07, 'glass', .7).extend(_cloud('#8A61D3', 10, .65, .7, .065, 'energy'))
    if skill == 'hide':
        return _entry('silverfish', ['seven tapering half-transparent stone-mimic segments', 'low stone camouflage fragments do not create or scan terrain'],
            cast=[layer('v7-hide-seven-segment-stone-mimic-trace', _silver_segments(), 'shatter', 'actor'),
                  layer('v7-hide-silver-stone-camouflage-fragments', stones, 'rise', 'actor', scale=(.6, .45, .6))],
            impact=[layer('v7-hide-cyan-energy-return-fragments', _cloud('#A4E2EB', 10, .4, .35, .035), 'rise', 'unit')])
    if skill == 'gnaw':
        return _entry('silverfish', ['dark iron rock-cutting mandibles', 'charge-scaled stone jaw ring and blue-purple drain cubes'],
            windup=[layer('v7-gnaw-charge-low-mandibles', _fangs('#536263', '#D1E1DD', .45), 'pulse', 'actor'),
                    layer('v7-gnaw-charge-radius-rim', _boundary('#B2BEAF'), 'pulse', 'fit')],
            cast=[layer('v7-gnaw-charge-fitted-rock-jaw-circle', _stone_rim(), 'shatter', 'fit'),
                  layer('v7-gnaw-heavy-iron-mandibles', _fangs('#465255', '#D9E9E0', .65), 'sweep', 'actor')],
            impact=[layer('v7-gnaw-actual-resource-drain-cubes', resource, 'rise', 'unit'),
                    layer('v7-gnaw-silver-stone-splinters', stones, 'shatter', 'unit', scale=(.65, .65, .65))])
    if skill == 'sidetrack':
        return _entry('silverfish', ['seven low stone-mimic plates with three trailing feelers', 'silver-cyan immunity dash; summons remain actual actors'],
            cast=[layer('v7-sidetrack-seven-segment-low-mimic', _silver_segments(), 'shatter', 'actor'),
                  layer('v7-sidetrack-silver-cyan-fragment-wake', _trail('#8CADA9', '#91E9FF', .28, .14, 1.7), 'recoil', 'actor'),
                  layer('v7-sidetrack-stone-gap-entry-chips', stones, 'shatter', 'actor', scale=(.5, .5, .5))],
            impact=[layer('v7-sidetrack-cyan-stone-entry-sparks', _cloud('#91E1E8', 12, .45, .4, .045), 'shatter', 'unit')])
    if skill == 'masonry':
        vortex = Mesh('#A2D8DF', 'energy').helix(.65, .12, 1.6, width=.025, center=(0, .08, 0), segments=30)
        return _entry('silverfish', ['loose silver bricks rise toward a cyan inward vortex', 'visual debris only; no real block or collider mutation'],
            warning=[layer('v7-masonry-actual-delayed-circle', _boundary('#ADB5A6'), 'pulse', 'fit')],
            cast=[layer('v7-masonry-raised-loose-brick-rim', _stone_rim(), 'rise', 'fit'),
                  layer('v7-masonry-cyan-inward-vortex', vortex, 'spin', 'fit')],
            impact=[layer('v7-masonry-raised-brick-splinters', stones, 'rise', 'unit'),
                    layer('v7-masonry-airborne-cyan-upstroke', Mesh('#C3F4F2').glyph('arrow', (0, .85, 0), .35), 'rise', 'unit')])
    if skill == 'fault':
        crack, banks = Mesh('#A778ED', 'energy'), Mesh('#78827D')
        points = [((.14 if i % 2 else -.14), .045, i / 16) for i in range(17)]
        crack.line(points, .06).line([(x, y + .015, z) for x, y, z in points], .02, '#E5D9FF')
        for side in (-1, 1):
            for i in range(12):
                z = (i + .5) / 12
                banks.box(side * (.4 + (i % 3) * .09), .08 + i % 3 * .045, z, .31, .16, .072,
                          '#69736C' if i % 3 else '#929B96', rotation=(0, 0, side * (8 + i % 3 * 5)))
        vapour = _cloud('#7664B1', 18, .7, .75, .11, 'smoke', .32)
        return _entry('silverfish', ['jagged silver-purple linear stone fault', 'blue-purple drain blocks and low violet vapour; actual dragged rectangle'],
            warning=[layer('v7-fault-public-actual-dragged-rectangle', _boundary('#B69BD8', 'line'), 'pulse', 'fit', forward=True)],
            cast=[layer('v7-fault-silver-stone-fracture-banks', banks, 'rise', 'fit', forward=True),
                  layer('v7-fault-zigzag-purple-white-fissure', crack, 'flicker', 'fit', forward=True)],
            field=[layer('v7-fault-real-line-purple-fissure', crack, 'flicker', 'fit', forward=True),
                   layer('v7-fault-blue-purple-drain-vapour', vapour, 'billow', 'fit', forward=True)],
            impact=[layer('v7-fault-resource-drain-cube-burst', resource, 'rise', 'unit')])
    raise KeyError(('silverfish', skill))


def _silk_web(radius=.6, y=.05, color=SILK):
    mesh = Mesh(color, 'solid')
    for r in (radius * .32, radius * .65, radius):
        mesh.ring(r, y=y, width=.013, segments=8, material='solid')
    mesh.spokes(8, .025, radius, y=y, width=.016, material='solid')
    return mesh


def _spider(skill, rule):
    fangs = _fangs('#2F2925', RED)
    if skill == 'feet':
        hooks = Mesh('#8C9086', 'solid')
        for side in (-1, 1):
            for i in range(4):
                hooks.line([(side * .35, .18 + i * .22, .06), (side * .48, .25 + i * .22, .03),
                            (side * .42, .31 + i * .22, .03)], .027)
        return _entry('spider', ['eight hooked wall-claw imprints and silver attachment silk', 'no phantom wall geometry or poison tint'],
            cast=[layer('v7-feet-eight-hooked-claw-wall-imprints', hooks, 'rise', 'actor'),
                  layer('v7-feet-silver-wall-silk-trace', Mesh(SILK).line([(-.2, .2, -.15), (0, .7, -.1), (.2, 1.2, -.1)], .018), 'rise', 'actor')],
            impact=[layer('v7-feet-black-red-ambush-fang-glint', fangs, 'pulse', 'unit', scale=(.35, .35, .35))])
    if skill == 'pounce':
        return _entry('spider', ['charcoal eight-leg leap imprint and twin blood-tip black fangs', 'actual circular landing strike'],
            warning=[layer('v7-pounce-real-landing-warning', _boundary(RED), 'pulse', 'fit')],
            cast=[layer('v7-pounce-eight-hooked-leg-leap-trace', _eight_leg_trace(), 'shatter', 'actor'),
                  layer('v7-pounce-black-red-fang-slashes', fangs, 'sweep', 'actor')],
            impact=[layer('v7-pounce-twin-black-red-fang-contact', fangs, 'shatter', 'unit'),
                    layer('v7-pounce-landing-grey-silk-web', _silk_web(.6), 'grow', 'unit')])
    if skill == 'spool':
        silk = Mesh(SILK, 'solid')
        for side in (-1, 0, 1):
            silk.line([(side * .08, 0, -1), (side * .045, .018, 0), (side * .12, 0, 1)], .02)
        # The runtime fits link -1..1 between actor eye and confirmed target.
        ring = Mesh(RED, 'energy').ring(.36, width=.035, axis='z', center=(0, .4, 0), segments=24)
        ring.ring(.42, width=.018, color=SILK, axis='z', center=(0, .4, 0), segments=24)
        return _entry('spider', ['three taut silver-white silk filaments join real source and target', 'scarlet binding ring at the actual captured target'],
            cast=[layer('v7-spool-confirmed-target-silver-silk-link', silk, 'still', 'link')],
            field=[layer('v7-spool-real-target-silk-tether', silk, 'pulse', 'link')],
            impact=[layer('v7-spool-target-scarlet-silver-binding-ring', ring, 'grow', 'unit'),
                    layer('v7-spool-silver-sticky-filaments', _silk_web(.42, .35), 'recoil', 'unit')])
    if skill == 'molt':
        shell = _eight_leg_trace(shell=True)
        return _entry('spider', ['hollow split grey-white three-section exuvia with exactly eight empty legs',
                                'charcoal-silver retreat mist; actual server decoy owns its lifetime'],
            cast=[layer('v7-molt-hollow-cracked-eight-leg-exuvia', shell, 'shatter', 'unit'),
                  layer('v7-molt-silver-charcoal-stealth-wake', _trail('#545654', SILK, .5, .45, 1.8), 'recoil', 'actor'),
                  layer('v7-molt-dissolving-silk-dust', _cloud('#AAAFA8', 14, .6, .45, .04, 'smoke', .3), 'shatter', 'actor')],
            impact=[layer('v7-molt-soft-cleanse-silver-silk-flash', _silk_web(.48), 'ripple', 'unit')])
    if skill == 'snare':
        frame, web = Mesh('#39332F'), Mesh(SILK, 'solid')
        for side in (-1, 1):
            frame.line([(side * .94, .06, 0), (side * .94, .06, 1)], .065)
            web.line([(side * .92, .45, 0), (side * .92, .45, 1)], .016)
            for i in range(7):
                z = i / 6
                frame.box(side * .94, .19, z, .095, .38, .035)
                frame.box(side * .94, .4, z, .12, .08, .04, '#B5383D')
                if i < 6:
                    web.line([(side * .92, .42, z), (side * .92, .19, z + .083),
                              (side * .92, .42, z + 1 / 6)], .014)
        for i in range(12):
            z = i / 11
            web.line([(-.92, .045, z), (0, .055, min(1, z + .045)), (.92, .045, z)], .014)
        web.line([(-.92, .05, 0), (.92, .05, 1)], .016).line([(.92, .05, 0), (-.92, .05, 1)], .016)
        return _entry('spider', ['narrow rectangular charcoal frame and drooping silver silk rails',
                                'real twelve-metre dragged corridor, never a square wall blueprint'],
            warning=[layer('v7-snare-actual-delayed-rectangle-warning', _boundary(RED, 'line'), 'pulse', 'fit', forward=True)],
            cast=[layer('v7-snare-charcoal-red-rail-frame', frame, 'grow', 'fit', forward=True),
                  layer('v7-snare-rectangular-silver-silk-matrix', web, 'grow', 'fit', forward=True)],
            field=[layer('v7-snare-persistent-charcoal-red-rail-frame', frame, 'still', 'fit', forward=True),
                   layer('v7-snare-real-region-silver-web-matrix', web, 'pulse', 'fit', forward=True)],
            impact=[layer('v7-snare-scarlet-grounded-fang-flash', fangs, 'shatter', 'unit'),
                    layer('v7-snare-silver-binding-web-contact', _silk_web(.5), 'grow', 'unit')])
    if skill == 'ambush_hit_v6':
        return _entry('spider', ['confirmed post-camouflage ambush hit; exact consumed status provenance'],
            cast=[layer('v7-ambush-consumed-dark-fang-slash', fangs, 'sweep', 'actor')],
            impact=[layer('v7-ambush-confirmed-black-red-chitin-cut', fangs, 'shatter', 'unit'),
                    layer('v7-ambush-consumed-silver-silk-fragments', _cloud(SILK, 10, .4, .4, .035), 'shatter', 'unit',
                          whenConsumedBuff='spider_ambush_v6')])
    raise KeyError(('spider', skill))


_BUILDERS = {'bee': _bee, 'guardian': _guardian, 'phantom': _phantom,
             'chicken_jockey': _chicken_jockey, 'cave_spider': _cave_spider,
             'killer_rabbit': _killer_rabbit, 'silverfish': _silverfish, 'spider': _spider}


def build(hero, skill, rule):
    if hero not in HEROES:
        return None
    if skill not in SKILLS[hero]:
        raise KeyError((hero, skill))
    return _BUILDERS[hero](skill, rule)


def shield_overrides():
    """Recipient hero shield skins driven by each actual attached shield lease.

    Guardian's two concurrent E shields deliberately split the twelve thorns
    and six plates: consuming the one-spell block removes its six plates while
    the remaining magic-capacity lease can retain the extended coral thorns.
    Source-owned team shields require server provenance; never infer a caster
    from proximity when selecting these skins.
    """
    def attached(hero, features, layers, facing=False):
        value = _entry(hero, ['attached to the actual shield owner and real shield expiry', *features], field=layers)
        value['placement'], value['facing'] = 'ground', facing
        return value

    stone = Mesh('#B6C1BB', 'glass', .4)
    for i in range(14):
        a = math.tau * i / 14
        stone.box(math.cos(a) * .64, .27, math.sin(a) * .64, .18, .29, .09,
                  rotation=(0, 90 - math.degrees(a), 0))
        stone.line([(math.cos(a) * .65, .13, math.sin(a) * .65),
                    (math.cos(a) * .65, .4, math.sin(a) * .65)], .013, '#D8EEEB')
    foam = Mesh('#D2FCF5', 'glass', .5)
    foam.arc(.58, -150, 150, width=.045, axis='z', center=(0, .62, .22), segments=22)
    foam.arc(.7, 20, 155, width=.025, axis='z', center=(0, .6, .2), color=CYAN, segments=16)
    return {
        'bee': {'universal': attached('bee', ['horizontal gold honeycomb plates; open air above'],
            [layer('v7-bee-universal-lease-flat-comb-wreath', _comb(.72, 12), 'pulse', 'unit'),
             layer('v7-bee-universal-lease-gold-ground-ripple', Mesh(IVORY).ring(.62, y=.055, width=.016), 'ripple', 'unit')])},
        'guardian': {
            'universal': attached('guardian', ['white cyan open tailwash crescent'],
                [layer('v7-guardian-universal-lease-water-crest', foam, 'pulse', 'unit')], facing=True),
            'magic': attached('guardian', ['twelve extended coral thorns represent the magic-capacity lease'],
                [layer('v7-guardian-magic-lease-exact-twelve-coral-thorns', _guardian_thorns(), 'pulse', 'unit')]),
            'spell': attached('guardian', ['exactly six cyan-gold orbiting prism plates represent the one-spell lease'],
                [layer('v7-guardian-spell-lease-exact-six-prisms', _guardian_prisms(), 'orbit', 'unit', speed=.55)]),
        },
        'killer_rabbit': {'spell': attached('killer_rabbit', ['hollow golden ivory geometric parry diamond'],
            [layer('v7-rabbit-spell-lease-hollow-gold-white-diamond', _diamond(GOLD, IVORY, (0, .8, .55), .55),
                   'pulse', 'unit')], facing=True)},
        'silverfish': {'universal': attached('silverfish', ['low silver translucent stone-mimic plates'],
            [layer('v7-silverfish-universal-lease-silver-brick-plates', stone, 'pulse', 'unit')])},
        'spider': {'universal': attached('spider', ['open silver ground silk with no green venom'],
            [layer('v7-spider-universal-lease-low-silver-silk-weave', _silk_web(.72, .1), 'pulse', 'unit'),
             layer('v7-spider-universal-lease-white-chitin-rim', Mesh('#D0D1C8').arc(.78, -140, 140, .09, .025),
                   'still', 'unit')])},
    }


def check():
    """Read-only structural/shape audit, independent of generated manifests."""
    import build_native_skill_scenes as audit

    root = Path(__file__).resolve().parents[2]
    catalog = json.loads((root / 'fullmod/src/main/resources/data/mobarena/mobarena/catalog/default.json').read_text(encoding='utf-8'))
    summary, fingerprints = {}, set()
    for hero, reference in HEROES.items():
        rules = catalog['professions'][hero]['skills']
        assert set(rules) == SKILLS[hero], (hero, 'skill coverage drift', set(rules) ^ SKILLS[hero])
        assert (root / reference).is_file(), reference
        maximum = 0
        for skill, rule in rules.items():
            value = build(hero, skill, rule)
            audit.finite(value, f'{hero}.{skill}')
            audit.validate_scene(value, f'{hero}.{skill}', catalog['buffs'])
            assert value['reference'] == reference and set(value['stages']) == set(STAGES)
            assert value['stages']['cast'] and value['stages']['impact'], (hero, skill, 'contact stages')
            if rule.get('area', {}).get('delay', 0):
                assert value['stages']['warning'], (hero, skill, 'public delayed warning')
            geometry = json.dumps({stage: [item['mesh'] for item in layers]
                                   for stage, layers in value['stages'].items()}, sort_keys=True)
            assert geometry not in fingerprints, (hero, skill, 'duplicate scene')
            fingerprints.add(geometry)
            for stage, layers in value['stages'].items():
                assert len(layers) <= 12
                assert len({item['id'] for item in layers}) == len(layers)
                total = 0
                for item in layers:
                    assert item['motion'] in MOTIONS and item['space'] in audit.SPACES
                    assert 0 <= item['delay'] < 1 and 0 < item['duration'] <= 1
                    assert item['delay'] + item['duration'] <= 1.001
                    audit.vector(item['scale'], item['id'], positive=True)
                    audit.vector(item['offset'], item['id'])
                    assert 0 < len(item['mesh']) <= 256
                    for key in ('whenBuff', 'whenConsumedBuff'):
                        if key in item:
                            assert item[key] in catalog['buffs'], (hero, skill, item[key])
                    for part in item['mesh']:
                        assert part['kind'] in audit.KINDS and part['material'] in MATERIALS
                        assert 0 <= part['alpha'] <= 1
                        if part['kind'] in {'box', 'shard', 'spike'}:
                            audit.vector(part['center'], item['id'])
                            audit.vector(part['size'], item['id'], positive=True)
                        elif part['kind'] in {'line', 'tube'}:
                            assert 2 <= len(part['points']) <= 128 and 0 < part['width'] <= 4
                            for point in part['points']:
                                audit.vector(point, item['id'])
                        else:
                            assert 0 < part['width'] <= part['radius']
                            assert 3 <= part['segments'] <= 64
                    faces = sum(audit.faces(part) for part in item['mesh'])
                    assert faces <= 1536, (hero, skill, stage, item['id'], faces)
                    total += faces
                assert total <= 2048, (hero, skill, stage, total)
                maximum = max(maximum, total)
            try:
                build(hero, '__unknown_skill__', {})
            except KeyError:
                pass
            else:
                raise AssertionError((hero, 'unknown skill accepted'))
        summary[hero] = {'skills': len(rules), 'maximumStageFaces': maximum,
                         'features': list(DIFFERENTIATING_FEATURES[hero])}
    assert build('__unknown_hero__', 'dust', {}) is None
    # Exact distinguishing shape counts, with no spherical shield substitutions.
    assert len(_guardian_thorns().parts) == 24  # 12 bodies, 12 short emissive tips.
    assert sum(p['kind'] == 'shard' for p in _guardian_prisms().parts) == 6
    assert len([p for p in _eight_leg_trace(True).parts if p['kind'] == 'line']) == 8
    assert len([p for p in _silver_segments().parts if p['kind'] == 'box']) == 14
    overrides = shield_overrides()
    for hero in HEROES:
        actual_types = {effect.get('shieldType', 'universal')
                        for rule in catalog['professions'][hero]['skills'].values()
                        for effect in rule.get('effects', []) if effect.get('type') == 'shield'}
        assert set(overrides.get(hero, {})) == actual_types, (hero, 'actual shield type coverage')
        summary[hero]['shieldTypes'] = sorted(actual_types)
        for kind, value in overrides.get(hero, {}).items():
            audit.validate_scene(value, f'heroShields.{hero}.{kind}', catalog['buffs'])
            assert value['placement'] == 'ground'
            assert all(item['space'] == 'unit' for item in value['stages']['field'])
    return summary


if __name__ == '__main__':
    print(json.dumps(check(), indent=2))
