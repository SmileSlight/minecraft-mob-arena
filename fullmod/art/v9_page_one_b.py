"""First roster page. Keep the material silhouettes and add their signature light and spray."""

from copy import deepcopy
import math

from vfx_scene_primitives import Mesh, layer, scene


# Layer names are exact, so removing one from the source scene cannot silently
# substitute a lookalike or reintroduce a retired ability's visual.
RESTORE = {
    'creeper': {
        'fuse': {'cast': ['v8-v7-creeper-fuse-organic-surface-fractures']},
        'anger_hurt': {'cast': ['v8-v7-creeper-anger_hurt-organic-surface-fractures']},
        'spark': {'windup': ['v8-v7-detonation-core-charge'],
                  'field': ['v8-v7-detonation-low-pressure-front'],
                  'impact': ['v8-v7-detonation-local-white-rupture']},
        'leap': {},
        'defuse': {'windup': ['v8-v7-pressure-shell-fuse-surge'],
                   'cast': ['v8-v7-pressure-shell-complete-organic-capsule']},
        'overload': {'field': ['v8-v7-overload-four-arm-lingering-seams'],
                     'impact': ['v8-v7-overload-true-damage-contact']},
    },
    'drowned': {
        'shoal': {},  # Passive terrain scan is private.
        'tines': {'warning': ['v8-anchor_falling_trident'], 'cast': ['v8-anchor_trident_release'],
                  'field': ['v8-anchor_shallow_tide'], 'impact': ['v8-trident_foam_burst']},
        'riptide': {'cast': ['v8-riptide_drill'], 'field': ['v8-riptide_landing_spiral'],
                    'impact': ['v8-riptide_splash_crown']},
        'shore': {'cast': ['v8-shore_healing_anchor'], 'field': ['v8-shore_repulsion_foam'],
                  'impact': ['v8-shore_cleanse_lock']},
        'surge': {'windup': ['v8-surge_prepare_surge_chain_branches'],
                  'impact': ['v8-surge_downward_lightning', 'v8-surge_electric_stars']},
        'drowned_tide_v6': {'field': ['v8-linked_tide_surface', 'v8-linked_tide_bubbles']},
    },
    'elder_guardian': {
        'spines': {'cast': ['v8-v7-elder-spines-twelve-coral-spines']},
        'ray': {'windup': ['v8-v7-elder-ray-three-eye-focus-rings'],
                'field': ['v8-v7-elder-ray-running-actual-target-core', 'v8-v7-elder-ray-running-square-focus-sheath'],
                'impact': ['v8-v7-elder-ray-hot-orange-disarm-sparks']},
        'reef': {'windup': ['v8-v7-elder-reef-sea-rune-blueprint'],
                 'field': ['v8-v7-elder-reef-server-cell-temple-seams', 'v8-v7-elder-reef-server-cell-cold-lamp']},
        'warding_tide': {'cast': ['v8-v7-elder-tide-self-open-double-ward'],
                         'field': ['v8-v7-elder-tide-radial-cleansing-wake'],
                         'impact': ['v8-v7-elder-tide-cleanse-water-release']},
        'sanctum': {'windup': ['v8-v7-elder-tide-eye-invocation'],
                    'field': ['v8-v7-elder-tide-eye-inward-four-water-arms', 'v8-v7-elder-tide-eye-green-healing-bubbles']},
    },
    'ender_dragon': {
        'crystal': {'cast': ['v8-v7-dragon-crystal-free-amethyst-scales']},
        'breath': {'windup': ['v8-v7-dragon-breath-mouth-crystal-charge'],
                   'field': ['v8-v7-dragon-breath-linked-voxel-stream', 'v8-v7-dragon-breath-boiling-purple-pool',
                             'v8-v7-dragon-breath-torn-crystal-pool-rim']},
        'landed_jaws': {'cast': ['v8-v7-dragon-jaws-black-ivory-interlocking-bite'],
                        'impact': ['v8-v7-dragon-jaws-white-fang-incision']},
        'sweep': {'cast': ['v8-v7-dragon-air-sweep-bilateral-wing-wakes', 'v8-v7-dragon-air-sweep-shed-crystal-scale']},
        'seam': {'windup': ['v8-v7-dragon-nest-shock-gathered-wing-spars'],
                 'field': ['v8-v7-dragon-nest-shock-crystal-echo']},
        'glide': {},
        'cloud': {'field': ['v8-v7-dragon-rift-three-metre-plasma-curtain', 'v8-v7-dragon-rift-continuous-white-magenta-floor']},
        'crystal_followup': {'cast': ['v8-v7-dragon-ready-scale-consumed'],
                             'impact': ['v8-v7-dragon-followup-cracked-diamond']},
    },
}
HEROES = frozenset(RESTORE)


def _fuse_jets():
    # The pressure vents remain behind the moving abdomen during the haste lease.
    mesh = Mesh('#F2913C', 'energy', .72)
    for side in (-1, 1):
        points = [(side*.19, .53, -.28), (side*.24, .48, -.52),
                  (side*.27, .44, -.79), (side*.31, .48, -1.03)]
        mesh.tube(points, .046).line(points[:3], .02, '#FFECB0')
        mesh.shard(side*.28, .51, -.91, .04, .16, .055, '#CD7135', rotation=(66, 0, 0))
    return mesh


def _arc_link():
    mesh = Mesh('#64DBD1', 'energy', .77)
    bolt = [(0, 0, -1), (.05, .04, -.6), (-.04, .01, -.33), (.02, .08, -.18),
            (-.035, .03, .25), (.05, .08, .31), (0, 0, .76), (0, 0, 1)]
    mesh.tube(bolt, .029).line(bolt, .013, '#FFF0B5')
    mesh.line([bolt[3], (.13, .1, -.09), (.16, .08, .02)], .014, '#F9DD9A')
    return mesh


def _scale_light():
    # Individual lit scale edges fold inward. No enclosing shield on form change.
    mesh = Mesh('#B282D6', 'energy', .66)
    for side in (-1, 1):
        for j in range(3):
            x, y, z = side*(.31+j*.16), .78+j*.18, -.05-j*.13
            points = [(x, y-.12, z-.09), (x+side*.08, y+.04, z),
                      (x, y+.21, z+.07), (x-side*.08, y+.04, z)]
            mesh.line(points, .024, '#DDACF1' if j == 1 else '#AF72CE')
    return mesh


def _fang_light(rule):
    mesh = Mesh('#C091E4', 'energy', .78)
    half = math.radians(rule['area']['angle']/2)
    for side in (-1, 1):
        for row in range(2):
            points = []
            for j in range(7):
                t = j/6
                a = side*half*(.88-.84*t)
                r = .44+.31*t+row*.08
                points.append((math.sin(a)*r, .23+row*.11+.15*math.sin(t*math.pi), math.cos(a)*r))
            mesh.line(points, .018 if row else .029, '#EEE2FE' if row else '#A35ACE')
    return mesh


def _wing_gust():
    mesh = Mesh('#B489D9', 'energy', .54)
    for side in (-1, 1):
        for j in range(3):
            radial = .30+j*.23
            points = [(side*.10, .20, -.12), (side*radial*.48, .38, -.18-j*.07),
                      (side*radial*.9, .17, -.15-j*.11), (side*(radial+.14), .07, .04)]
            mesh.line(points, .021, '#C99AE1' if j%2 else '#8F62B7')
    return mesh


def apply(hero, skill, rule, value, legacy):
    if value.get('hidden'):
        return

    stages = value['stages']
    for stage, names in RESTORE[hero][skill].items():
        old = {item['id']: item for item in legacy['stages'][stage]}
        if stage == 'windup' and not old and not rule.get('presentation', {}).get('castWindup') and not rule.get('charge') and not rule.get('channel'):
            continue
        for name in names:
            item = deepcopy(old[name])
            # Stage particles, the solid silhouette, and the luminous trim share the same lease.
            if item['space'] == 'terrain':
                item['noTail'] = True
            if name.endswith('inward-four-water-arms'):
                # The old spiral was recessed below grass in a flat arena.
                item['offset'][1] += .25
            if name == 'v8-riptide_drill':
                item['axis'] = 'z'
            if hero == 'ender_dragon' and skill == 'breath' and (stage == 'windup' or item['space'] == 'link'):
                item['fromDragonMouth'] = True
                if stage == 'windup':
                    # The old charge geometry was baked 1.45 blocks above the avatar's feet.
                    item['offset'] = [0, 0, 0]
                    for shard in item['mesh']:
                        shard['center'][1] = round(shard['center'][1] - 1.45, 4)
            stages[stage].append(item)

    if hero == 'creeper' and skill == 'leap':
        stages['cast'].append(layer('igniting-paired-fuse-vents', _fuse_jets(), 'recoil', 'actor', duration=.3))
    if hero == 'drowned' and skill == 'surge':
        stages['cast'].append(layer('storm-lit-current-inside-tidal-chain', _arc_link(), 'flicker', 'link'))
    if hero == 'ender_dragon':
        if skill == 'breath':
            for item in stages['cast']:
                if item['space'] == 'actor':
                    item['fromDragonMouth'] = True
                    item['offset'] = [0, 0, 0]
        if skill in {'crystal', 'glide'}:
            stages['cast'].append(layer('amethyst-inside-folding-scales', _scale_light(), 'flutter', 'actor'))
        if skill == 'landed_jaws':
            stages['field'].append(layer('opposing-incisions-inside-bite-cone', _fang_light(rule), 'grow', 'field'))
        if skill == 'seam':
            stages['field'].append(layer('grounded-wing-pressure-fronts', _wing_gust(), 'ripple', 'field'))

    cast, impact, field = {
        'creeper': ('flame', 'smoke', 'flame'),
        'drowned': ('splash', 'bubble_pop', 'splash'),
        'elder_guardian': ('bubble_pop', 'splash', 'bubble_pop'),
        'ender_dragon': ('dragon_breath', 'dragon_breath', 'dragon_breath'),
    }[hero]
    if hero == 'drowned' and skill == 'surge':
        cast = impact = 'electric'
    if hero == 'ender_dragon' and skill in {'glide', 'sweep', 'seam'}:
        field = 'cloud'
    particles = {'cast': {'type': cast, 'count': 4}, 'impact': {'type': impact, 'count': 5}}
    if stages['field']:
        particles['field'] = {'type': field, 'count': 3}
    if value['visual']['fieldTailTicks'] > 0:
        particles['residue'] = {'type': 'ash' if hero in {'creeper', 'ender_dragon'} else 'bubble_pop', 'count': 2}
    value['visual']['particles'] = particles


STATUS_KEYS = frozenset({'creeper_burning_run_v8', 'creeper_high_pressure_v8', 'dragon_crystal_ready_v6', 'dragon_crack'})


def apply_status(key, rule, value, legacy):
    if key not in STATUS_KEYS:
        return value

    if key == 'creeper_burning_run_v8':
        shell = Mesh('#35392C')
        for side in (-1, 1):
            shell.shard(side*.195, .56, -.26, .15, .20, .12, rotation=(28, 0, side*15))
        value = scene('docs/art-concepts/skill-vfx/03-creeper-vfx.jpg',
                      ['Paired charred vents and live powder jets follow the active haste buff'],
                      field=[layer('powder-burn-charred-vent-edges', shell, space='actor'),
                             layer('paired-live-abdomen-fuse-vents', _fuse_jets(), 'flicker', 'actor', speed=.65)])
    if key == 'creeper_high_pressure_v8':
        # This public form is a consumable R enhancement, distinct from the concurrent capacity shield.
        casings = Mesh('#4D5035')
        fuse = Mesh('#E0B75E', 'energy', .84)
        for side in (-1, 1):
            x = side*.44
            casings.box(x, .96, .12, .095, .42, .12, rotation=(6, 0, side*14))
            points = [(x-side*.04, .76, .19), (x+side*.04, .91, .20),
                      (x-side*.03, 1.01, .21), (x+side*.07, 1.17, .18)]
            fuse.tube(points, .029).line(points[1:], .012, '#FFF0AD')
        value = scene('docs/art-concepts/skill-vfx/03-creeper-vfx.jpg',
                      ['Primed golden fuses last until the enhanced cross is spent or high pressure expires'],
                      field=[layer('primed-powder-dark-fuse-casings', casings, space='actor'),
                             layer('paired-primer-fuse-seams', fuse, 'pulse', 'actor')])
    if key == 'dragon_crystal_ready_v6':
        # Restore the older gently orbiting glass shards above the wider thorax.
        value = deepcopy(legacy)
        for item in value['stages']['field']:
            if item['id'] == 'reserved-dragon-crystal-fragments':
                item['offset'] = [0, .85, .38]
                item['scale'] = [1.35, 1, 1.35]
        chips = Mesh('#6B4877')
        for side in (-1, 1):
            chips.shard(side*.58, .6, .28, .11, .18, .075, rotation=(14, 0, side*23))
        value['stages']['field'].append(layer('amethyst-scale-backs', chips, space='unit'))
    if key == 'dragon_crack':
        crest = Mesh('#5D476D').shard(0, 0, 0, .18, .3, .075, rotation=(0, 0, 7))
        value['stages']['field'].insert(0, layer('broken-amethyst-under-mark', crest, space='unit', billboard=True))
    value['visual'] = {'layered': True, 'particles': {'field': {
        'type': 'flame' if key.startswith('creeper_') else 'dragon_breath', 'count': 1}}}
    return value
