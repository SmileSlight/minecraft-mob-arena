"""First-page skill art for the bee, blaze, cave spider and charged creeper."""

from copy import deepcopy
import math

import v7_vfx_scene_registry as original
from vfx_scene_primitives import Mesh, layer, scene


HEROES = {'bee', 'blaze', 'cave_spider', 'charged_creeper'}
STRIDE = 'cave_spider_stride_v9'
WEB_STRIDE = 'cave_spider_web_stride_v9'


# The named layers below come from the original art sheets. Fields, the cast
# gesture and confirmed contacts have different origins and lifetimes.
RESTORE = {
    'bee': {
        'nectar': {
            'cast': ('nectar-haste-flat-comb', 'nectar-golden-pollen-uplift'),
            'impact': ('nectar-earned-heal-glitter',),
        },
        'dust': {
            'windup': ('dust-leg-pollen-clumps',),
            'field': ('dust-real-region-gold-specks', 'dust-soft-pollen-haze'),
            'impact': ('dust-renewal-green-gold-plus',),
        },
        'wingbeat': {
            'cast': ('wingbeat-four-veined-wings', 'wingbeat-paired-gold-white-wakes'),
            'field': ('wingbeat-flat-landing-honeycomb',),
            'impact': ('wingbeat-ally-flat-comb-contact',),
        },
        'flower': {
            'field': ('flower-seven-green-gold-healing-crosses', 'flower-golden-pollen-rain'),
            'impact': ('flower-real-renewal-contact',),
        },
        'sting': {
            'windup': ('sting-retractile-black-gold-tail-charge',),
            'cast': ('sting-five-metre-flat-honeycomb-wave',),
            'field': ('sting-nine-barbed-black-gold-needles', 'sting-emerald-liquid-spray'),
            'impact': ('sting-venom-drop-contact', 'sting-white-gold-protection-flash'),
        },
    },
    'blaze': {
        'cage': {
            'cast': ('blaze-cage-solar-nucleus', 'blaze-cage-heat-steam'),
        },
        'salvo': {
            'cast': ('blaze-triplet-solar-mouth-charge',),
            'impact': ('blaze-triplet-ignition-splinters',),
        },
        'updraft': {
            'cast': ('blaze-updraft-hot-corkscrew', 'blaze-updraft-cool-white-vapor'),
            'field': ('blaze-updraft-fading-coolant',),
            'impact': ('blaze-updraft-white-air-dissipation',),
        },
        'stoke': {
            'cast': ('blaze-rod-guard-three-tier-rod-vortex', 'blaze-rod-guard-open-gold-heat-weave'),
            'impact': ('blaze-rod-guard-white-hot-deflection',),
        },
        'furnace': {
            'windup': ('blaze-open-core-exposed-sun',),
            'cast': ('blaze-open-core-twelve-flared-vanes',),
            'field': ('blaze-open-core-sustained-cone-fire', 'blaze-open-core-exposed-white-heart',
                      'blaze-open-core-black-smoke'),
            'impact': ('blaze-open-core-white-incandescent-hit',),
        },
    },
    'cave_spider': {
        'poison': {
            'cast': ('poison-cyan-chitin-green-fang-glint',),
            'impact': ('poison-single-venom-drop',),
        },
        'pinch': {
            'windup': ('pinch-green-venom-jaw-charge',),
            'cast': ('pinch-drooling-green-chitin-fangs',),
            'impact': ('pinch-paired-fang-contact', 'pinch-single-venom-drop'),
        },
        'sac': {
            'warning': ('sac-falling-angular-glass-payload',),
            'field': ('sac-emerald-liquid-rupture',),
            'impact': ('sac-two-drop-contact',),
        },
        'mine': {
            'impact': ('mine-single-venom-drop',),
        },
    },
    'charged_creeper': {
        'fuse': {'cast': ('charged_creeper-fuse-organic-surface-fractures',)},
        'anger_hurt': {'cast': ('charged_creeper-anger_hurt-organic-surface-fractures',)},
        'spark': {
            'windup': ('detonation-core-charge',),
            'field': ('detonation-three-temperature-core', 'detonation-low-pressure-front'),
            'impact': ('detonation-local-white-rupture',),
        },
        'leap': {
            'field': ('thunder-lance-lingering-step-arcs',),
            'impact': ('thunder-lance-static-split',),
        },
        'defuse': {
            'cast': ('thunder-shield-obsidian-cyan-double-face', 'thunder-shield-two-rear-vent-plumes'),
            'impact': ('thunder-shield-pressure-dissipation',),
        },
        'overload': {
            'windup': ('overload-surface-stress-crystal',),
            'field': ('overload-four-arm-lingering-seams', 'judgement-vertical-afterbolt'),
            'impact': ('overload-true-damage-contact',),
        },
    },
}


def _stride_legs(boosted):
    silk = Mesh('#416653', 'solid')
    shine = Mesh('#B3FF77' if boosted else '#7EB98E', 'energy', .92 if boosted else .62)
    for side in (-1, 1):
        for leg in range(3 if boosted else 2):
            z = .38 - .32 * leg
            tip = (side * (.86 if boosted else .66), .07, z - .24)
            knee = (side * .58, .21, z - .03)
            silk.tube([(side * .31, .22, z + .08), knee, tip], .023)
            shine.line([knee, tip, (tip[0] * 1.1, .065, tip[2] - (.48 if boosted else .15))],
                       .024 if boosted else .014)
            if boosted:
                shine.shard(*knee, .075, .09, .075, '#F2FFC0')
    # The base movement lease remains active underneath the web bonus. Draw
    # just one stance even when both server statuses are present.
    visible = {} if boosted else {'whenBuff': WEB_STRIDE, 'minStacks': 0, 'maxStacks': 0}
    return [layer('stride-chitin-ankle-fibres', silk, 'wave', 'actor', **visible),
            layer('stride-net-luminous-tarsi' if boosted else 'stride-muted-silk-tips',
                  shine, 'flutter', 'actor', speed=1.35 if boosted else .7, **visible)]


def stride_status(key):
    boosted = key == WEB_STRIDE
    if key not in {STRIDE, WEB_STRIDE}:
        raise KeyError(key)
    result = scene('docs/art-concepts/skill-vfx/10-cave-spider-vfx.jpg',
                   ['Ground stride ankle silk' if not boosted else 'Bright threaded tarsi during actual friendly web haste'],
                   field=_stride_legs(boosted))
    result['placement'] = 'ground'
    if boosted:
        result['visual'] = {'particles': {'field': {'type': 'slime', 'count': 2}}}
    return result


def _orb_web():
    # One asymmetric orb per advancing front. X/Z fit its radius; heights are
    # metres of relief. The renderer clips the strands against real supports.
    web = Mesh('#A3ADA0')
    spokes = []
    hub = (.041, .075, -.034)
    for i in range(11):
        angle = math.tau * i / 11 + .083 * math.sin(i * 2.71)
        reach = .90 + .084 * math.cos(i * 1.81)
        tip = (math.sin(angle) * reach, .042 + .031 * (i % 3), math.cos(angle) * reach)
        bend = angle + .14 * math.sin(i * 1.43 + .9)
        waist = (.41 * math.sin(bend), .060 + .028 * math.cos(i * 1.79), .41 * math.cos(bend))
        spokes.append((hub, waist, tip))
        web.tube([hub, waist, tip], .006 + .002 * (i % 3), '#9FAE9C' if i % 3 else '#BCD0B2')

    def knot(turn, sector):
        # Each capture thread attaches to a point on the actual kinked warp,
        # including the transition between revolutions of the same spiral.
        spoke = spokes[sector % len(spokes)]
        radius = .105 + .154 * (turn + sector / len(spokes))
        radius += .022 * math.sin(math.tau * sector / len(spokes) * 2 + radius * 5)
        inner = radius <= .46
        p, q = spoke[:2] if inner else spoke[1:]
        t = radius / .46 if inner else (radius - .46) / .54
        return tuple(a + (b - a) * t for a, b in zip(p, q))

    for turn in range(5):
        for i in range(len(spokes)):
            start, end = knot(turn, i), knot(turn, i + 1)
            # The middle of every span bows inward and hangs lower than
            # both tied ends. Uneven tension breaks perfect compass circles.
            slack = .055 + .055 * (.5 + .5 * math.sin(i * 2.4 + turn * 1.7))
            points = [start]
            for t in (.34, .67):
                s = math.sin(t * math.pi)
                x, y, z = (a + (b - a) * t for a, b in zip(start, end))
                points.append((x * (1 - s * slack), max(.014, y - s * .029), z * (1 - s * slack)))
            points.append(end)
            wet = (i + 3 * turn) % 9 == 0
            web.line(points, .0057 if wet else .0038 + .001 * ((i + turn) % 3),
                     '#AAD87C' if wet else ('#9BB0A0', '#A9B5A3', '#8FA294')[(i + turn) % 3],
                     'energy' if wet else 'solid', .88 if wet else .78)
            if wet:
                x, y, z = start
                web.shard(x, y + .025, z, .017, .079, .017, '#9AC864', 'glass', .94)
    return layer('mine-anchored-orb-web-and-venom-dew', web, space='terrain',
                 terrain='cave_web', webSurface=True, noTail=True)


def _venom_threads():
    threads = Mesh('#97CF6F', 'energy', .76)
    for i in range(6):
        angle = math.tau * i / 6
        x, z = math.sin(angle), math.cos(angle)
        threads.tube([(x * .15, .055, z * .15), (x * .52 + z * .035, .087, z * .52),
                      (x * .84, .06, z * .84)], .011)
        threads.shard(x * .52, .10, z * .52, .055, .12, .055, '#D6EF8A', 'glass', .88)
    return threads


def _charge_leads():
    leads = Mesh('#8ADFE8', 'energy', .85)
    for side in (-1, 1):
        p = [(side * .21, .87, .32), (side * .44, .73, .31),
             (side * .34, .64, .36), (side * .49, .43, .28)]
        leads.tube(p, .023)
        leads.line(p[1:], .009, '#EDFFF8')
    return leads


def apply_status(key, rule, value, legacy):
    if key not in {'blaze_rods', 'blaze_hot_v6', 'blaze_open', 'charged_fuse_060', 'charged_static_v6'}:
        return
    layers = value['stages']['field']
    if key == 'blaze_rods':
        # The original furnace art has three staggered tiers of four rods.
        art = original.build('blaze', 'stoke', {})['stages']
        layers[:] = deepcopy(art['field'])
        value['reference'] = 'docs/art-concepts-v7-monsters/skill-vfx/09-blaze-monster-vfx.jpg'
        value['features'] = ['Twelve circling guard rods carry the heat weave until the reduction expires']
        accent = 'flame'
    elif key in {'blaze_hot_v6', 'blaze_open'}:
        # A warm glint through the furnace seams differs from a blown-open,
        # white core so the heat threshold and R vulnerability can coexist.
        open_core = key == 'blaze_open'
        gap = .28 if open_core else .13
        core = Mesh('#FFF1AD' if open_core else '#FFAD4F', 'energy')
        for side in (-1, 1):
            core.line([(side * gap, .68, .37), (side * (gap - .07), .91, .40),
                       (side * gap, 1.19, .37)], .034 if open_core else .022)
        if open_core:
            core.shard(0, .91, .35, .24, .49, .18, '#FFF3DD')
            core.box(-.32, 1.12, .31, .12, .21, .10, '#514540', 'solid', rotation=(5, 20, -22))
            core.box(.32, 1.12, .31, .12, .21, .10, '#514540', 'solid', rotation=(5, -20, 22))
        else:
            core.box(0, .94, .36, .07, .17, .05, '#C3854E', 'solid')
        layers[:] = [layer('exposed-furnace-heart' if open_core else 'heat-threshold-brazier-seams',
                           core, 'pulse', 'actor')]
        value['reference'] = 'docs/art-concepts-v7-monsters/skill-vfx/09-blaze-monster-vfx.jpg'
        value['features'] = ['Furnace chest aperture reflects the active heat or exposure lease']
        accent = 'flame'
    elif key == 'charged_fuse_060':
        layers.append(layer('high-pressure-branching-electrode-fuse', _charge_leads(), 'flicker', 'actor'))
        accent = 'electric'
    else:
        # The static vulnerability belongs to its actual recipient, which
        # can be a small mob. Keep this ion bridge compact around body center.
        arc = Mesh('#BCFAFE', 'energy').line([(-.33, -.16, .24), (-.10, -.02, .40),
                                              (-.18, .08, .37), (.13, .20, .29)], .025)
        arc.shard(-.33, -.16, .24, .06, .10, .06, '#84ABAA', 'solid')
        layers.append(layer('static-recipient-ion-bridge', arc, 'flicker', 'unit', speed=.75))
        accent = 'electric'
    value['visual'] = {'particles': {'field': {'type': accent, 'count': 1}}}


# The second particle type is emitted at the affected location, allowing
# e.g. smoke at the target after a flame release.
PARTICLES = {
    'bee': {'nectar': ('wax', 'spore'), 'dust': ('wax', 'wax'), 'wingbeat': ('wax', 'honey'),
            'flower': ('spore', 'wax'), 'sting': ('honey', 'wax')},
    'blaze': {'cage': ('cloud', 'smoke'), 'salvo': ('flame', 'smoke'), 'updraft': ('cloud', 'cloud'),
              'stoke': ('flame', 'flame'), 'furnace': ('flame', 'flame')},
    'cave_spider': {'poison': ('spore', 'slime'), 'pinch': ('slime', 'slime'), 'burrow': ('spore', 'spore'),
                    'sac': ('slime', 'spore'), 'mine': ('spore', 'slime')},
    'charged_creeper': {'fuse': ('electric', 'electric'), 'anger_hit': ('electric', 'electric'),
                        'anger_hurt': ('electric', 'smoke'), 'spark': ('electric', 'electric'),
                        'leap': ('electric', 'electric'), 'defuse': ('electric', 'cloud'),
                        'overload': ('smoke', 'electric')},
}


def apply(hero, skill, rule, value, legacy):
    if value.get('hidden') or value.get('impactOnly'):
        return
    stages = value['stages']
    choices = RESTORE[hero].get(skill, {})
    if choices:
        art = original.build(hero, skill, rule)['stages']
        by_name = {item['id'].removeprefix('v7-'): item for items in art.values() for item in items}
        for destination, names in choices.items():
            for name in names:
                item = deepcopy(by_name[name])
                # v7 interpreted air bursts as a full geometric replay during
                # release. Only actual server field samples receive fitted art.
                if destination == 'field' and item['space'] == 'fit':
                    item['space'] = 'field'
                stages[destination].append(item)

    if hero == 'bee' and skill == 'flower':
        # Bring back the three meadow species on the more volumetric v9 petals.
        petals = [part for part in stages['field'][0]['mesh']
                  if part['kind'] == 'shard' and part['color'] in {'#DDC795', '#C5C5A0'}]
        for index, petal in enumerate(petals):
            petal['color'] = ('#D65444', '#F2C74B', '#6EAEE8')[index // 4 % 3]
    if hero == 'bee' and skill in {'dust', 'flower'}:
        release = Mesh('#FFE39A', 'energy').debris(8, .28, .07, size=.041, seed=2)
        stages['cast'].append(layer('nectar-on-pollen-baskets', release, 'flutter', 'actor', offset=(0, .54, .1)))
    elif hero == 'blaze' and skill == 'salvo':
        # Each flash follows its authoritative pulse inside the 3-hit channel.
        stages['field'].extend(deepcopy(legacy['stages']['field']))
    elif hero == 'blaze' and skill == 'stoke':
        for item in stages['cast']:
            if item['id'].startswith('v7-blaze-rod-guard'):
                item.update(whenBuff='blaze_rods', minStacks=0, maxStacks=0)
    elif hero == 'cave_spider' and skill == 'burrow':
        stages['cast'].extend(_stride_legs(False))
    elif hero == 'cave_spider' and skill == 'sac':
        sac = Mesh('#C8EF86', 'energy').shard(0, 0, 0, .22, .27, .19)
        sac.sphere(.18, (0, 0, 0), '#53895A', 'glass', .38, segments=8, rings=4)
        stages['cast'].append(layer('venom-sac-liquid-core', sac, 'recoil', 'actor', offset=(0, .52, .44)))
        stages['field'].append(layer('venom-sac-seeping-silk', _venom_threads(), 'pulse', 'field'))
    elif hero == 'cave_spider' and skill == 'mine':
        stages['cast'].append(layer('spun-venom-at-spinnerets', _venom_threads(), 'grow', 'actor',
                                    scale=(.5, .85, .6), offset=(0, .32, .23)))
        stages['field'] = [_orb_web()]
        value['visual']['fieldTailTicks'] = 0
    elif hero == 'charged_creeper' and skill in {'spark', 'leap', 'overload'}:
        stages['cast'].append(layer('discharging-chest-leads', _charge_leads(), 'flicker', 'actor'))

    cast, contact = PARTICLES[hero][skill]
    count = 2 if not rule.get('slot') else 4
    particles = {'cast': dict(type=cast, count=count), 'impact': dict(type=contact, count=count)}
    if stages['field']:
        particles['field'] = dict(type=contact, count=1 if (hero, skill) == ('cave_spider', 'mine') else 2)
    if value['visual']['fieldTailTicks']:
        particles['residue'] = dict(type=contact, count=2)
    value['visual']['particles'] = particles
