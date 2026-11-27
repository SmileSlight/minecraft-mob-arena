"""v7 wave-four effects and the Pillager's server-driven artillery scenes.

All detail is authored native colored/material geometry: stepped cuboids,
surface chips, cracks, liquid inclusions and short traces, not image textures.
Absolute projectile geometry is in metres. Area geometry is normalized to the
authoritative region; terrain detail decorates confirmed cells only.
"""

import copy
import math

from vfx_scene_primitives import Mesh, layer, scene


HEROES = {
    'magma_cube': 'docs/art-concepts-v7-monsters/skill-vfx/19-magma-cube-monster-vfx.jpg',
    'panda': 'docs/art-concepts-v7-monsters/skill-vfx/21-panda-monster-vfx.jpg',
    'slime': 'docs/art-concepts-v7-monsters/skill-vfx/28-slime-monster-vfx.jpg',
    'pillager': 'docs/art-concepts/skill-vfx/34-pillager-vfx.jpg',
}

SKILLS = {
    'magma_cube': {'hearth', 'splash', 'spring', 'vent', 'caldera'},
    'panda': {'belly', 'roll', 'nap', 'sneeze', 'grove', 'tai_chi_strike'},
    'slime': {'molt', 'bank_shot', 'body_slam', 'springboard', 'quiver'},
    'pillager': {'magazine', 'powder_bolt', 'smokescreen', 'quick_slide', 'curtain_salvo'},
}

COAL, BASALT, ASH = '#252222', '#403834', '#766B5E'
LAVA, HOT, CINDER = '#D76B24', '#F5BE46', '#823923'
JADE, LEAF, GOLD = '#438B58', '#82AC60', '#C7A366'
IVORY, INK = '#E2E1CE', '#292F2C'
GEL, DEEP, LIME = '#68B74F', '#247846', '#B0D875'
IRON, STEEL, BRASS, RED = '#424141', '#BDC0B6', '#C79C4C', '#AE3631'


def _entry(hero, skill, features, *, windup=(), warning=(), cast=(), projectile=(), field=(), impact=()):
    return scene(HEROES[hero], [f'v7 {hero}.{skill}: {text}' for text in features],
                 windup=list(windup), warning=list(warning), cast=list(cast),
                 projectile=list(projectile), field=list(field), impact=list(impact))


def _ring(radius=.8, y=.04, color=GOLD, count=24, width=.045, start=0, end=360, axis='y'):
    """Square linked beadwork with sparse pale surface facets, no filled disc."""
    mesh = Mesh(color)
    closed = end - start >= 359.9
    for i in range(count):
        a = math.radians(start + (end - start) * i / (count if closed else count - 1))
        x, z = math.sin(a) * radius, math.cos(a) * radius
        if axis == 'z':
            mesh.box(x, z, y, width, width * .8, width * .8, rotation=(0, 0, -math.degrees(a)))
        else:
            mesh.box(x, y, z, width, width * .7, width, rotation=(0, math.degrees(a), 0))
    return mesh


def _sparks(color=HOT, count=14, radius=.7, y=.08, size=.035):
    mesh = Mesh(color)
    for i in range(count):
        a = i * 2.399963
        r = radius * (.45 + .55 * ((i * 7) % 13) / 12)
        mesh.box(math.sin(a) * r, y + (i % 4) * .09, math.cos(a) * r,
                 size, size * (1 + i % 3), size * .8,
                 '#E4C37A' if i % 5 == 0 else color, rotation=(i * 11, i * 23, i * 7))
    return mesh


def _basalt(count=14, radius=.8):
    mesh = Mesh(BASALT)
    for i in range(count):
        a = i * 2.399963
        r = radius * (.55 + .45 * (i % 5) / 4)
        x, y, z = math.cos(a) * r, .09 + i % 4 * .085, math.sin(a) * r
        s = .075 + i % 3 * .025
        mesh.box(x, y, z, s * 1.2, s, s, rotation=(i * 13, i * 19, i * 7))
        mesh.box(x - s * .18, y + s * .48, z, s * .44, .009, s * .66, ASH)
        if i % 3 == 0:
            mesh.line([(x - s * .3, y + s * .53, z - s * .3),
                       (x + s * .06, y + s * .53, z), (x - s * .1, y + s * .53, z + s * .3)],
                      .008, CINDER, 'energy', .7)
    return mesh


def _lava_splash(radius=.8, count=18):
    mesh = _ring(radius, color=LAVA, count=28, width=.055)
    for i in range(count):
        a = math.tau * i / count
        x, z = math.sin(a) * radius, math.cos(a) * radius
        h = .14 + (i % 4) * .07
        mesh.box(x, h * .5 + .07, z, .055, h, .05, HOT if i % 3 == 0 else LAVA)
        mesh.box(x * 1.12, h + .12, z * 1.12, .045, .05, .045, HOT)
    return mesh


def _flame():
    mesh = Mesh(LAVA)
    for x, z, h in ((-.15, 0, .28), (0, -.05, .5), (.14, .03, .32), (0, .14, .24)):
        mesh.box(x, h * .5, z, .15, h, .14)
        mesh.box(x, h * .36, z - .065, .065, h * .5, .018, HOT, 'energy', .8)
    return mesh


def _magma(skill, rule):
    splash = _lava_splash()
    if skill == 'hearth':
        # Linked passive is a genuine server proc, not an inferred landing.
        plates = Mesh(BASALT)
        for i in range(4):
            a = i * math.pi / 2
            for row in range(3):
                x, z = math.sin(a) * .88, math.cos(a) * .88
                plates.box(x, .34 + row * .21, z, .4, .13, .065,
                           rotation=(0, math.degrees(a), (row - 1) * 7))
                plates.box(x, .35 + row * .21, z, .28, .018, .075, CINDER,
                           material='energy', alpha=.65, rotation=(0, math.degrees(a), 0))
        return _entry('magma_cube', skill, ['landing proc molten voxel crown and droplets',
                      'four open basalt lamella guards leave the eight-layer body readable'],
                      cast=[layer('hearth_live_landing_splash', splash, 'shatter', 'field'),
                            layer('hearth_open_basalt_guards', plates, 'grow', 'actor')],
                      field=[layer('hearth_actual_ignition_drips', _sparks(LAVA, 15, .84), 'fall', 'field')],
                      impact=[layer('hearth_contact_embers', _flame(), 'rise', 'unit', scale=(.5, .5, .5))])
    if skill == 'splash':
        pressure = _ring(.97, color=LAVA, count=32, width=.052)
        pressure.extend(_ring(.69, color=HOT, count=24, width=.035))
        fractures = Mesh(CINDER, 'energy', .75)
        for i in range(8):
            a = math.tau * i / 8
            fractures.line([(math.sin(a) * .3, .03, math.cos(a) * .3),
                            (math.sin(a + .11) * .61, .03, math.cos(a + .11) * .61),
                            (math.sin(a) * .94, .03, math.cos(a) * .94)], .015)
        return _entry('magma_cube', skill, ['charge-fitted pressure beads, exposed hot cracks and chipped basalt',
                      'stun appearance is not predicted from ignite proximity'],
                      windup=[layer('splash_compressed_hot_seams', _ring(.73, color=HOT), 'pulse', 'actor'),
                              layer('splash_weight_basalt_chips', _basalt(8, .7), 'rise', 'actor')],
                      warning=[layer('splash_authority_charge_extent', _ring(.98, color=LAVA, count=32, width=.026),
                                     'pulse', 'field', boundary=True, alpha=.6)],
                      cast=[layer('splash_concentric_pressure', pressure, 'ripple', 'field'),
                            layer('splash_broken_plate_upthrow', _basalt(18), 'shatter', 'field')],
                      field=[layer('splash_ground_heat_fractures', fractures, 'flicker', 'field')],
                      impact=[layer('splash_confirmed_contact_basalt', _basalt(8, .45), 'shatter', 'unit'),
                              layer('splash_confirmed_contact_embers', _sparks(HOT, 10, .45), 'rise', 'unit')])
    if skill == 'spring':
        coils = Mesh(LAVA)
        for i in range(6):
            coils.extend(_ring(.5 + .08 * math.sin(i * .7), y=.15 + i * .34,
                               color=HOT if i % 2 else LAVA, count=20, width=.052))
        core = Mesh(CINDER, 'glass', .55).box(0, 1, 0, .15, 1.8, .15)
        for i in range(8):
            core.box(.04 * math.sin(i * 2), .2 + i * .23, .02, .08, .18, .07, HOT, 'energy', .8)
        return _entry('magma_cube', skill, ['six vertically stepped square-bead spring rings around the stretched lava core',
                      'landing ring follows actual collision-limited travel; no speculative second recast'],
                      windup=[layer('spring_coiled_pressure', coils, 'pulse', 'actor', scale=(1, .32, 1))],
                      warning=[layer('spring_confirmed_landing_extent', _ring(.98, color=LAVA, count=28, width=.026),
                                     'pulse', 'field', boundary=True, alpha=.55)],
                      cast=[layer('spring_accordion_heat_rings', coils, 'wave', 'actor'),
                            layer('spring_exposed_vertical_core', core, 'flicker', 'actor')],
                      field=[layer('spring_landing_lava_crown', splash, 'ripple', 'field')],
                      impact=[layer('spring_landing_basalt_chips', _basalt(10, .65), 'shatter', 'unit')])
    if skill == 'vent':
        flow = Mesh(LAVA)
        rocks = Mesh(BASALT)
        for i in range(17):
            z = (i + .5) / 17
            for j in (-1, 0, 1):
                x = j * (.24 + (i % 3) * .065) + .045 * math.sin(i * 2 + j)
                h = .09 + ((i + j) % 4) * .055
                flow.box(x, .11 + h * .5, z, .2, h, .075, HOT if j == 0 and i % 3 else LAVA)
                if (i + j) % 5 == 0:
                    flow.box(x, .3 + h, z, .05, .06, .03, HOT)
            if i % 2 == 0:
                side = -1 if i % 4 == 0 else 1
                rocks.box(side * .66, .15 + (i % 3) * .08, z, .15, .13, .055,
                          rotation=(i * 11, i * 17, i * 9))
                rocks.line([(side * .64, .22, z - .02), (side * .66, .24, z + .02)], .012, CINDER)
        rail = Mesh(CINDER, 'rune', .8).line([(-.97, .03, 0), (-.97, .03, 1),
                    (.97, .03, 1), (.97, .03, 0)], .015)
        return _entry('magma_cube', skill, ['mid-jaw forward cuboid lava torrent with a narrow hot center',
                      'individual dark basalt chunks break the molten silhouette'],
                      windup=[layer('vent_jaw_heat_ignition', _flame(), 'flicker', 'actor', offset=(0, .8, .65), scale=(.6, .6, .6))],
                      warning=[layer('vent_true_straight_extent', rail, 'pulse', 'field', forward=True, boundary=True)],
                      cast=[layer('vent_jaw_molten_torrent', flow, 'wave', 'field', forward=True),
                            layer('vent_torrent_basalt_chunks', rocks, 'shatter', 'field', forward=True)],
                      field=[layer('vent_stream_staggered_voxels', flow, 'flicker', 'field', forward=True)],
                      impact=[layer('vent_confirmed_contact_cinders', _sparks(LAVA, 12, .48), 'shatter', 'unit')])
    if skill == 'caldera':
        area = rule.get('area', {})
        inner = min(.94, max(.04, float(area.get('innerRadius', 1.8)) / max(.01, float(area.get('radius', 4)))))
        rim, lava, bubbles = Mesh(BASALT), Mesh(LAVA, 'glass', .78), Mesh(HOT, 'glass', .75)
        # Tile centers and corners are outside the safe central hole.
        for i in range(32):
            a = i * math.tau / 32
            for j in range(3):
                r = inner + (1 - inner) * (.2 + j * .3)
                w = min(.065, (1 - inner) * .18)
                lava.box(math.sin(a) * r, .035 + j * .005, math.cos(a) * r,
                         w, .028, w, HOT if (i + j) % 5 == 0 else LAVA)
            r = 1.015
            rim.box(math.sin(a) * r, .045, math.cos(a) * r, .09, .105, .075,
                    ASH if i % 5 == 0 else BASALT, rotation=(0, math.degrees(a), 0))
            if i % 4 == 0:
                r = inner + (1 - inner) * .55
                bubbles.box(math.sin(a) * r, .12, math.cos(a) * r, .04, .055, .04)
                bubbles.box(math.sin(a) * r, .22, math.cos(a) * r, .023, .025, .023, LAVA)
        boundary = Mesh(HOT, 'rune', .65).ring(inner + .012, width=.012, segments=40).ring(.988, width=.012, segments=40)
        return _entry('magma_cube', skill, ['true hollow caldera preserves innerRadius divided by radius',
                      'three broken lava tile bands, boiling droplets and chipped basalt rim'],
                      windup=[layer('caldera_small_ignition_emblem', _flame(), 'flicker', 'actor', scale=(.5, .5, .5))],
                      warning=[layer('caldera_safe_hole_and_outer_limit', boundary, 'pulse', 'field', boundary=True)],
                      cast=[layer('caldera_basalt_crater_opening', rim, 'rise', 'field'),
                            layer('caldera_annular_lava_opening', lava, 'flicker', 'field')],
                      field=[layer('caldera_chipped_crater_rim', rim, 'still', 'field'),
                             layer('caldera_only_damaging_annulus', lava, 'flicker', 'field', boundary=True),
                             layer('caldera_inner_outer_crust_cracks', boundary, 'flicker', 'field', boundary=True),
                             layer('caldera_annular_hot_bubbles', bubbles, 'rise', 'field')],
                      impact=[layer('caldera_confirmed_burn_contact', _sparks(LAVA, 12, .46), 'rise', 'unit')])
    raise KeyError(f'magma_cube.{skill}')


def _yin(radius=.75):
    """Flat black/white stepped tile seal, not a protective sphere."""
    mesh = Mesh(INK)
    step = radius / 5.6
    for ix in range(-5, 6):
        for iz in range(-5, 6):
            x, z = ix * step, iz * step
            if x * x + z * z > radius * radius:
                continue
            white = x > .18 * math.sin(z / radius * math.pi)
            if (x * x + (z - radius * .43) ** 2) < (radius * .105) ** 2:
                white = False
            if (x * x + (z + radius * .43) ** 2) < (radius * .105) ** 2:
                white = True
            mesh.box(x, .025, z, step * .94, .024, step * .94, IVORY if white else INK,
                     material='solid', alpha=.82)
    mesh.extend(_ring(radius * 1.12, color=GOLD, count=32, width=.025))
    for i in range(8):
        a = i * math.pi / 4
        for j in range(3):
            r = radius * 1.23 + j * .045
            if (i + j) % 3:
                mesh.box(math.sin(a) * r, .035, math.cos(a) * r, .08, .015, .018,
                         GOLD, rotation=(0, math.degrees(a), 0))
    return mesh


def _leaves(count=12, radius=.8, fan=False):
    mesh = Mesh(LEAF, 'solid', .9)
    for i in range(count):
        a = i * 2.399963
        z = .2 + (i % 8) * .1 if fan else math.cos(a) * radius
        x = math.sin(a) * radius * (z * .65 if fan else 1)
        y = .18 + (i % 5) * .12
        mesh.shard(x, y, z, .035, .16, .023, rotation=(35, i * 23, -45))
        mesh.line([(x - .035, y - .05, z), (x + .035, y + .05, z)], .009, '#B8C98D', 'solid')
    return mesh


def _taichi_arc(radius=.7):
    mesh = _ring(radius, y=.45, color=IVORY, count=20, width=.068, start=-120, end=90)
    mesh.extend(_ring(radius - .1, y=.47, color=INK, count=20, width=.08, start=60, end=270))
    return mesh


def _bamboo_cell():
    # Decorations in block local coords. They never substitute for a wall blueprint.
    mesh = Mesh('#7C9E49', 'solid', .85)
    for side in (-.503, .503):
        for x in (-.31, .08, .34):
            mesh.line([(x, -.48, side), (x + .016, .46, side)], .016, '#567944', 'solid')
        for y in (-.32, .12, .39):
            mesh.line([(-.46, y, side), (-.12, y + .012, side), (.46, y, side)], .018)
        mesh.line([(-.24, .02, side), (-.09, .19, side), (.08, .22, side)], .014, '#C1CC8A', 'solid')
    for x in (-.503, .503):
        for z in (-.3, .18):
            mesh.line([(x, -.48, z), (x, .47, z + .013)], .014, '#597E42', 'solid')
        for y in (-.32, .12, .39):
            mesh.line([(x, y, -.47), (x, y + .008, .47)], .016)
    return mesh


def _panda(skill, rule):
    yin, leaves = _yin(), _leaves()
    if skill == 'belly':
        # One force accent per actual proc. Resource HUD owns the current 0..3 count.
        return _entry('panda', skill, ['one earned force accent around a small planar yin-yang seal',
                      'current three-stack resource is not fabricated by an effect loop'],
                      cast=[layer('belly_earned_force_seal', yin, 'pulse', 'actor', scale=(.65, 1, .65)),
                            layer('belly_single_amber_force_spark', _sparks(GOLD, 5, .42), 'rise', 'actor')],
                      impact=[layer('belly_actual_hurt_force_chips', _sparks(GOLD, 7, .4), 'shatter', 'unit')])
    if skill == 'tai_chi_strike':
        return _entry('panda', skill, ['automatic consumed-three-force counterattack has twin black-white voxel crescents',
                      'bronze contact chips accompany the confirmed heavy punch'],
                      windup=[layer('taichi_strike_drawn_back_crescent', _taichi_arc(.5), 'recoil', 'actor', offset=(0, .2, .3))],
                      cast=[layer('taichi_strike_counterpunch_crescents', _taichi_arc(), 'sweep', 'actor', offset=(0, .2, .6)),
                            layer('taichi_strike_bamboo_leaf_wake', leaves, 'flutter', 'actor')],
                      impact=[layer('taichi_strike_ground_yin_echo', yin, 'grow', 'unit', scale=(.65, 1, .65)),
                              layer('taichi_strike_confirmed_bronze_chips', _sparks(GOLD, 12, .6), 'shatter', 'unit')])
    if skill == 'roll':
        ribbons = Mesh(IVORY)
        for i in range(26):
            a = i * math.tau / 25
            z = -.5 + i / 25
            ribbons.box(math.sin(a) * .54, .65 + math.cos(a) * .5, z, .06, .055, .1)
            ribbons.box(-math.sin(a) * .6, .65 - math.cos(a) * .54, z, .07, .065, .09, INK)
        path = Mesh(IVORY, 'solid', .7)
        for i in range(14):
            z = (i + .5) / 14
            path.box(math.sin(i * .8) * .2, .07, z, .09, .025, .045, INK if i % 2 else IVORY)
        return _entry('panda', skill, ['counterwound square black-white rolling wakes leave the actual bear unobscured',
                      'bamboo leaves and dry floor chips follow the true charged travel path'],
                      windup=[layer('roll_ground_charge_yin', yin, 'spin', 'actor', speed=.4)],
                      warning=[layer('roll_actual_path_trace', path, 'pulse', 'path', forward=True, alpha=.5)],
                      cast=[layer('roll_black_white_bear_wakes', ribbons, 'spin', 'actor', axis='x'),
                            layer('roll_bamboo_leaves', leaves, 'flutter', 'actor')],
                      field=[layer('roll_ground_black_white_path', path, 'wave', 'path', forward=True)],
                      impact=[layer('roll_confirmed_contact_leaf_chips', _leaves(8, .55), 'shatter', 'unit'),
                              layer('roll_confirmed_contact_white_arc', _taichi_arc(.45), 'shatter', 'unit')])
    if skill == 'nap':
        rings = _ring(.96, color=GOLD, count=36, width=.035)
        rings.extend(_ring(.79, y=.055, color=JADE, count=28, width=.025))
        return _entry('panda', skill, ['v7 prone defense is an open horizontal yin-yang bagua ground seal',
                      'gold-jade reactive wave rings and leaves; absolutely no sphere or dome'],
                      windup=[layer('nap_flat_prepare_yin', yin, 'grow', 'actor')],
                      warning=[layer('nap_channel_ground_extent', _ring(.98, color=GOLD, count=32, width=.022),
                                     'pulse', 'field', boundary=True, alpha=.5)],
                      cast=[layer('nap_open_planar_bagua', yin, 'pulse', 'actor'),
                            layer('nap_low_jade_leaf_scatter', leaves, 'flutter', 'actor')],
                      field=[layer('nap_prone_yin_ground_only', yin, 'spin', 'actor', speed=.15),
                             layer('nap_horizontal_gold_jade_shield_wave', rings, 'ripple', 'field'),
                             layer('nap_prone_low_bamboo_leaves', leaves, 'flutter', 'actor')],
                      impact=[layer('nap_confirmed_retaliation_wave', rings, 'ripple', 'unit'),
                              layer('nap_confirmed_retaliation_chips', _sparks(GOLD, 9, .6), 'shatter', 'unit')])
    if skill == 'sneeze':
        wind = Mesh(IVORY, 'solid', .8)
        for i in range(22):
            z = .16 + .8 * i / 21
            x = math.sin(i * .68) * z * .47
            wind.box(x, .14 + .05 * math.sin(i), z, .035 + i * .0012, .045, .038)
            if i % 2 == 0:
                wind.box(-x * .85, .18, z, .032, .035, .028, '#A2B99A')
        for r in (.42, .68, .94):
            wind.extend(_ring(r, .16, IVORY, count=13, width=.035, start=-42.5, end=42.5))
        return _entry('panda', skill, ['85-degree white-jade voxel sneeze fan with flying bamboo leaf veins',
                      'rearward recoil accent stays on actor; no guessed disarm badge'],
                      windup=[layer('sneeze_short_inhale_voxels', _sparks(IVORY, 5, .22), 'recoil', 'actor', offset=(0, 1, .5))],
                      cast=[layer('sneeze_white_jade_air_fan', wind, 'wave', 'field'),
                            layer('sneeze_bamboo_leaf_fan', _leaves(14, .7, True), 'flutter', 'field'),
                            layer('sneeze_actor_recoil_heel', _ring(.65, color=IVORY, count=12, start=100, end=260), 'recoil', 'actor')],
                      field=[layer('sneeze_forward_residual_air', wind, 'wave', 'field')],
                      impact=[layer('sneeze_confirmed_gold_leaf_contact', _sparks(GOLD, 10, .5), 'shatter', 'unit')])
    if skill == 'grove':
        cell = _bamboo_cell()
        floor = _ring(.72, color=JADE, count=32, width=.025)
        floor.extend(_ring(.4, color=LEAF, count=24, width=.02))
        floor.line([(-.24, .035, -.22), (.19, .035, -.12), (-.1, .035, .12), (.2, .035, .28)], .014, '#92C896', 'energy', .6)
        return _entry('panda', skill, ['jointed bamboo veins decorate only terrain_scene_v1 successful bamboo CELLs',
                      'independent green inner combat field never invents planned physical walls'],
                      windup=[layer('grove_prepare_bamboo_leaves', leaves, 'rise', 'actor')],
                      warning=[layer('grove_real_area_footing', _ring(.98, color=JADE, count=32, width=.022),
                                     'pulse', 'field', boundary=True, alpha=.6)],
                      cast=[layer('grove_confirmed_cell_joint_seams', cell, 'flicker', 'terrain', terrain='bamboo_block'),
                            layer('grove_inner_jade_wave_opening', floor, 'grow', 'field')],
                      field=[layer('grove_confirmed_cell_bamboo_veins', cell, 'flicker', 'terrain', terrain='bamboo_block'),
                             layer('grove_true_independent_inner_life_field', floor, 'pulse', 'field'),
                             layer('grove_inner_loose_leaf_motes', _leaves(8, .6), 'flutter', 'field')],
                      impact=[layer('grove_confirmed_jade_contact_leaves', _leaves(8, .5), 'shatter', 'unit')])
    raise KeyError(f'panda.{skill}')


def _gel_lump(size=.42, faceted=False):
    mesh = Mesh(GEL, 'glass', .5)
    mesh.box(0, size * .36, 0, size, size * .64, size * .9)
    mesh.box(0, size * .73, 0, size * .75, size * .2, size * .68, '#8FCA69', 'glass', .6)
    mesh.box(0, size * .34, 0, size * .47, size * .43, size * .4, DEEP, 'solid', .85)
    for i in range(10):
        a = i * 2.399963
        mesh.box(math.sin(a) * size * .33, size * (.18 + (i % 4) * .14), math.cos(a) * size * .42,
                 size * .055, size * .065, size * .03, LIME, 'glass', .85)
    mesh.box(-size * .29, size * .55, -size * .46, size * .13, size * .14, .012, '#D2E4B9', 'solid', .75)
    if faceted:
        for y in (.12, .3, .5):
            mesh.line([(-size * .42, y, -size * .46), (size * .42, y, -size * .46)], .009, '#A1C980', 'glass', .6)
    return mesh


def _gel_crown(radius=.82, count=16):
    mesh = _ring(radius, color=GEL, count=32, width=.045)
    mesh.extend(_ring(radius * .68, y=.055, color=DEEP, count=24, width=.032))
    for i in range(count):
        a = math.tau * i / count
        r, h = radius * (.76 + (i % 3) * .08), .13 + i % 4 * .075
        x, z = math.sin(a) * r, math.cos(a) * r
        mesh.box(x, h * .5 + .06, z, .045, h, .045, GEL, 'glass', .65)
        mesh.box(x * 1.09, h + .16, z * 1.09, .055, .065, .05, LIME, 'glass', .7,
                 rotation=(i * 13, i * 17, i * 7))
    return mesh


def _slime(skill, rule):
    if skill == 'molt':
        return _entry('slime', skill, ['faceless stepped translucent recoverable gel lump with forest-green inclusion and bubbles',
                      'only an actual blob or hop_blob object owns the persistent pickup mesh'],
                      cast=[layer('molt_actual_shed_gel_droplets', _sparks(GEL, 7, .34, size=.045), 'shatter', 'actor')],
                      field=[layer('molt_real_pickup_faceless_gel_object', _gel_lump(), 'pulse', 'unit')],
                      impact=[layer('molt_confirmed_pickup_gel_motes', _sparks(LIME, 8, .4), 'rise', 'unit'),
                              layer('molt_pickup_small_elastic_echo', _ring(.36, color=GEL, count=20, width=.025), 'ripple', 'unit')])
    if skill == 'bank_shot':
        ball = _gel_lump(.48, True)
        # Projectile-local height is centered on the real object position.
        for part in ball.parts:
            if 'center' in part:
                part['center'][1] -= .2
            if 'points' in part:
                part['points'] = [[x, y - .2, z] for x, y, z in part['points']]
        trail = Mesh(GEL, 'glass', .38).box(0, -.02, -.35, .2, .18, .18)
        trail.box(0, -.04, -.54, .1, .095, .14, LIME, 'glass', .3)
        return _entry('slime', skill, ['faceless faceted emerald projectile with short cubic viscous wake',
                      'wall redirect uses actual object tangent; direct hits never fake a root rune'],
                      windup=[layer('bank_shot_compressed_gel_drop', _gel_lump(.22), 'pulse', 'actor', offset=(0, .85, .5))],
                      cast=[layer('bank_shot_elastic_release_arc', _ring(.33, color=GEL, count=16, start=-130, end=130, axis='z'),
                                  'recoil', 'actor', offset=(0, 1, .5))],
                      projectile=[layer('bank_shot_actual_faceless_gel_ball', ball, 'pulse', 'unit'),
                                  layer('bank_shot_short_viscous_tail', trail, 'wave', 'unit')],
                      impact=[layer('bank_shot_confirmed_gel_refraction_chips', _sparks(LIME, 15, .58, size=.045), 'shatter', 'unit'),
                              layer('bank_shot_confirmed_elastic_contact', _ring(.45, color=GEL, count=24, width=.035), 'ripple', 'unit')])
    if skill == 'body_slam':
        return _entry('slime', skill, ['targeted landing with glassy cubic droplets and stepped gel crown',
                      'pickup persistence belongs solely to server blob objects'],
                      windup=[layer('body_slam_small_compressed_gel_seams', _ring(.55, color=GEL, count=20), 'pulse', 'actor')],
                      warning=[layer('body_slam_actual_landing_boundary', _ring(.98, color=GEL, count=32, width=.025),
                                     'pulse', 'field', boundary=True, alpha=.65)],
                      cast=[layer('body_slam_takeoff_elastic_chips', _sparks(GEL, 8, .6, size=.04), 'rise', 'actor')],
                      field=[layer('body_slam_landing_gel_crown', _gel_crown(), 'ripple', 'field')],
                      impact=[layer('body_slam_confirmed_liquid_contact', _sparks(LIME, 12, .62, size=.045), 'shatter', 'unit')])
    if skill == 'springboard':
        pad = Mesh(DEEP, 'glass', .75).box(0, .055, 0, 1.42, .11, 1.42)
        pad.box(0, .13, 0, 1.27, .06, 1.27, GEL, 'glass', .7)
        for i in range(7):
            v = -.54 + i * .18
            pad.line([(-.61, .165, v), (.61, .165, v)], .009, '#8DCB6D', 'glass', .65)
            pad.line([(v, .165, -.61), (v, .165, .61)], .009, '#8DCB6D', 'glass', .65)
        arrows = Mesh(LIME, 'solid', .95)
        for j in range(3):
            z = -.3 + j * .25
            for k in range(7):
                x = (k - 3) * .06
                arrows.box(x, .18, z + (3 - abs(k - 3)) * .045, .065, .018, .065)
        boundary = Mesh(GEL, 'rune', .65).line([(-.75, .03, -.75), (.75, .03, -.75),
                    (.75, .03, .75), (-.75, .03, .75), (-.75, .03, -.75)], .022)
        return _entry('slime', skill, ['actual public square jump pad has a double gel slab and surface grid',
                      'three flat chevrons point along the pad instead of invented airborne objects'],
                      windup=[layer('springboard_prepare_square_footing', boundary, 'grow', 'actor', scale=(.45, 1, .45))],
                      warning=[layer('springboard_actual_target_outline', boundary, 'pulse', 'field', boundary=True)],
                      cast=[layer('springboard_creation_elastic_beads', _ring(.7, color=GEL, count=24, width=.03), 'grow', 'field')],
                      field=[layer('springboard_server_public_gel_pad', pad, 'recoil', 'field'),
                             layer('springboard_three_flat_launch_chevrons', arrows, 'pulse', 'field')],
                      impact=[layer('springboard_actual_launch_echo', _ring(.57, color=LIME, count=24, width=.035), 'ripple', 'unit')])
    if skill == 'quiver':
        return _entry('slime', skill, ['one elastic crown per authoritative recast and live quake pulse',
                      'large faceted droplets complement the stretched body; blob objects remain independent'],
                      windup=[layer('quiver_compressed_ground_beads', _ring(.6, color=GEL, count=24), 'pulse', 'actor')],
                      warning=[layer('quiver_current_recast_boundary', _ring(.98, color=GEL, count=32, width=.024),
                                     'pulse', 'field', boundary=True, alpha=.65)],
                      cast=[layer('quiver_takeoff_loose_droplets', _sparks(GEL, 12, .64, size=.05), 'rise', 'actor')],
                      field=[layer('quiver_current_quake_gel_crown', _gel_crown(.94, 20), 'ripple', 'field'),
                             layer('quiver_current_quake_inner_beads', _ring(.35, y=.075, color=LIME, count=20, width=.025), 'ripple', 'field')],
                      impact=[layer('quiver_confirmed_contact_gel_splinters', _sparks(LIME, 15, .64, size=.045), 'shatter', 'unit')])
    raise KeyError(f'slime.{skill}')


def _steel_arrow():
    mesh = Mesh(IRON).box(0, 0, -.08, .048, .048, .66)
    mesh.box(0, .023, -.08, .022, .012, .61, STEEL)
    mesh.shard(0, 0, .32, .16, .27, .12, STEEL, rotation=(90, 0, 0))
    for sign in (-1, 1):
        mesh.box(sign * .075, 0, -.3, .13, .02, .18, '#9B9F95', rotation=(0, sign * -22, 0))
    mesh.box(0, -.023, -.39, .05, .018, .055, '#656962')
    return mesh


def _rocket(heavy=False):
    s = 1.3 if heavy else 1
    mesh = Mesh(RED)
    mesh.box(0, 0, 0, .19 * s, .19 * s, .58 * s)
    mesh.box(0, .084 * s, -.02 * s, .11 * s, .025 * s, .5 * s, '#C45440')
    for z in (-.2, -.02, .16):
        mesh.box(0, 0, z * s, .204 * s, .204 * s, .046 * s, BRASS)
        mesh.box(-.07 * s, .108 * s, z * s, .05 * s, .012 * s, .045 * s, '#DBC480')
    mesh.shard(0, 0, .4 * s, .26 * s, .31 * s, .24 * s, '#B93932', rotation=(90, 0, 0))
    for sign in (-1, 1):
        mesh.box(sign * .12 * s, -.04 * s, -.28 * s, .1 * s, .035 * s, .2 * s,
                 IRON, rotation=(0, sign * -22, 0))
    mesh.box(0, 0, -.35 * s, .11 * s, .11 * s, .1 * s, '#6B4A2D')
    for i in range(6):
        mesh.box(.035 * math.sin(i * 2), .03 * math.cos(i), (-.43 - i * .09) * s,
                 (.085 - i * .009) * s, (.08 - i * .008) * s, .075 * s,
                 HOT if i < 2 else BRASS, 'energy' if i < 2 else 'solid', .9 - i * .09)
    return mesh


def _powder_arrow():
    mesh = _steel_arrow()
    mesh.box(0, 0, -.05, .14, .12, .38, '#34302A')
    for i in range(6):
        z = -.23 + i * .065
        mesh.box(0, .065, z, .15, .018, .026, '#9E8760', rotation=(0, 0, 12))
        mesh.box(.075, 0, z + .01, .018, .13, .024, '#6D6049')
    mesh.line([(.02, .08, -.22), (.07, .14, -.29), (.02, .17, -.39)], .015, '#B7A47A', 'solid')
    mesh.box(.02, .17, -.4, .035, .035, .035, HOT, 'energy', .85)
    return mesh


def _gunburst(finale=False):
    mesh = Mesh(RED)
    count = 16 if finale else 12
    for i in range(count):
        a = i * math.tau / count
        h = .12 + i % 4 * .11
        reach = .45 + i % 3 * .11
        points = [(math.sin(a) * .08, .1, math.cos(a) * .08),
                  (math.sin(a) * reach, .13 + h, math.cos(a) * reach)]
        mesh.line(points, .026 if finale else .019, BRASS if i % 3 else RED, 'energy', .8)
        mesh.box(points[1][0], points[1][1], points[1][2], .045, .055, .04,
                 HOT if i % 4 == 0 else RED, rotation=(i * 7, i * 19, i * 11))
    mesh.extend(_sparks(BRASS, 12 if finale else 8, .55, .1, .027))
    mesh.extend(_ring(.58 if finale else .44, color=RED, count=24, width=.03))
    return mesh


def _muzzle():
    mesh = _ring(.25, .01, BRASS, count=20, width=.036, axis='z')
    mesh.extend(_ring(.34, .09, RED, count=24, width=.03, axis='z'))
    mesh.extend(_ring(.2, -.06, '#D4C9A3', count=16, width=.024, axis='z'))
    return mesh


def _smoke_canister():
    mesh = Mesh(IRON).box(0, 0, 0, .19, .31, .19)
    mesh.box(0, .17, 0, .21, .035, .21, '#77766B')
    mesh.box(0, -.16, 0, .21, .035, .21, '#34332E')
    mesh.box(0, .045, -.1, .12, .08, .012, '#665548')
    mesh.line([(0, .19, 0), (.06, .24, .02), (.09, .28, -.02)], .014, '#B4A37C', 'solid')
    mesh.box(.09, .28, -.02, .025, .03, .025, RED, 'energy', .65)
    return mesh


def _smoke_volume():
    # A cylindrical volume made of independently billowing loose cubes, never a wall.
    mesh = Mesh('#363735', 'smoke', .42)
    for ring in range(3):
        for i in range(16):
            a = i * math.tau / 16 + ring * .23
            r = (.32, .58, .78)[ring]
            h = .3 + ((i * 3 + ring) % 5) * .26
            s = .22 + ((i + ring) % 3) * .07
            mesh.box(math.sin(a) * r, h, math.cos(a) * r, s, s * 1.4, s,
                     '#42423D' if i % 4 == 0 else '#303331', 'smoke', .28 + (i % 3) * .07,
                     rotation=(i * 7, i * 13, ring * 9))
    return mesh


def _pillager(skill, rule):
    muzzle = _muzzle()
    if skill == 'magazine':
        return _entry('pillager', skill, ['one steel arrow per actual server pellet region; authority provides the three-pellet 24-degree spread',
                      'server EMP flag selects the single red-gold fourth-round rocket and its confirmed blast',
                      'the actual four-slot magazine count belongs to HeroResourceView rather than a looping scene'],
                      windup=[layer('magazine_small_crossbow_ready_trace', _ring(.13, color=STEEL, count=12, width=.018, axis='z'),
                                    'pulse', 'actor', offset=(0, 1.1, .7))],
                      cast=[layer('magazine_steel_muzzle_recoil', _sparks(STEEL, 5, .16, size=.018), 'recoil', 'actor',
                                  offset=(0, 1.1, .8), whenEmpowered=False),
                            layer('magazine_finale_muzzle_red_gold', muzzle, 'recoil', 'actor',
                                  offset=(0, 1.1, .8), whenEmpowered=True)],
                      projectile=[layer('magazine_one_authority_steel_pellet', _steel_arrow(), 'still', 'unit', whenEmpowered=False),
                                  layer('magazine_fourth_red_gold_rocket', _rocket(), 'still', 'unit', whenEmpowered=True)],
                      impact=[layer('magazine_confirmed_steel_contact', _sparks(STEEL, 8, .24, size=.022), 'shatter', 'unit', whenEmpowered=False),
                              layer('magazine_confirmed_finale_blast', _gunburst(True), 'shatter', 'unit', whenEmpowered=True)])
    if skill == 'powder_bolt':
        rail = Mesh('#574932', 'solid', .85)
        hotrail = Mesh(CINDER, 'energy', .75)
        for i in range(24):
            z = (i + .5) / 24
            x = .12 * math.sin(i * .9)
            rail.box(x, .025, z, .09, .025, .03, COAL)
            rail.box(x + .09, .03, z, .025, .018, .016, '#8C7951')
            hotrail.box(x, .1 + (i % 4) * .02, z, .04, .1 + (i % 3) * .07, .026,
                        HOT if i % 5 == 0 else LAVA)
        rail.line([(0, .04, 0), (.1, .04, .25), (-.08, .04, .5), (.1, .04, .75), (0, .04, 1)],
                  .012, '#B08A4E', 'solid')
        warning = Mesh(RED, 'rune', .6).line([(-.95, .025, 0), (-.95, .025, 1),
                    (.95, .025, 1), (.95, .025, 0)], .014)
        return _entry('pillager', skill, ['bound black-powder bolt has cuboid rope wraps, wick and one ember',
                      'separate server DRAGGED trail uses the actual collision-limited normalized forward line',
                      'rail flame and endpoint star occur only on the authoritative delayed detonation'],
                      windup=[layer('powder_bolt_bound_round_prepare', _powder_arrow(), 'recoil', 'actor', offset=(0, 1.1, .6), scale=(.65, .65, .65))],
                      warning=[layer('powder_bolt_actual_shortened_rail_warning', warning, 'pulse', 'field', forward=True, pitch=True, boundary=True),
                               layer('powder_bolt_slow_burning_ground_wick', rail, 'flicker', 'field', forward=True, pitch=True)],
                      cast=[layer('powder_bolt_small_ignition_muzzle', muzzle, 'recoil', 'actor', offset=(0, 1.1, .8), scale=(.6, .6, .6))],
                      projectile=[layer('powder_bolt_real_bound_projectile', _powder_arrow(), 'still', 'unit')],
                      field=[layer('powder_bolt_confirmed_delayed_rail_flame', hotrail, 'flicker', 'field', forward=True, pitch=True)],
                      impact=[layer('powder_bolt_confirmed_endpoint_powder_star', _gunburst(), 'shatter', 'unit')])
    if skill == 'smokescreen':
        edge = _ring(.97, color='#6A3530', count=32, width=.028)
        return _entry('pillager', skill, ['dark iron wick canister and a true radius-three cylindrical billowing smoke volume',
                      'sparse dark-red edge embers; the smoke is not solid terrain and invents no omen target'],
                      windup=[layer('smokescreen_canister_in_hand', _smoke_canister(), 'recoil', 'actor', offset=(0, 1.05, .45))],
                      warning=[layer('smokescreen_ground_radius_warning', edge, 'pulse', 'field', boundary=True, alpha=.65),
                               layer('smokescreen_armed_ground_canister', _smoke_canister(), 'pulse', 'unit', offset=(0, .19, 0))],
                      cast=[layer('smokescreen_canister_release', _smoke_canister(), 'recoil', 'actor', offset=(0, 1.1, .5))],
                      field=[layer('smokescreen_actual_cylindrical_voxel_smoke', _smoke_volume(), 'billow', 'field'),
                             layer('smokescreen_low_dark_red_boundary_embers', edge, 'flicker', 'field', boundary=True),
                             layer('smokescreen_sparse_omen_embers', _sparks('#8C3D31', 12, .72, size=.02), 'rise', 'field')],
                      impact=[layer('smokescreen_confirmed_powder_contact_chips', _sparks('#8B7160', 10, .4, size=.028), 'shatter', 'unit')])
    if skill == 'quick_slide':
        streak = Mesh('#514840', 'smoke', .45)
        for i in range(16):
            z = -.75 + i * .09
            streak.box(.18 * math.sin(i * .5), .055, z, .11, .065, .08,
                       '#866E4B' if i % 4 == 0 else '#524B43')
        armor = Mesh(BRASS)
        for sign in (-1, 1):
            for j in range(3):
                armor.box(sign * (.46 + j * .035), .73 + j * .2, -.05, .055, .12, .18,
                          '#927241' if j % 2 else BRASS, rotation=(0, 0, sign * -15))
                armor.line([(sign * .49, .72 + j * .2, -.14),
                            (sign * .6, .8 + j * .2, .05)], .014, '#DFC282', 'energy', .75)
        reload_arc = _ring(.32, .05, BRASS, count=16, width=.025, start=-120, end=170, axis='z')
        reload_arc.box(.25, -.18, .05, .07, .12, .035, BRASS, rotation=(0, 0, 35))
        return _entry('pillager', skill, ['low carbon-amber dust streak and separate brass lamella armor accents',
                      'small reload cycle accent never fakes ammunition count or a guaranteed finale round'],
                      windup=[layer('quick_slide_coiled_reload_accent', reload_arc, 'pulse', 'actor', offset=(0, .95, .4))],
                      cast=[layer('quick_slide_low_tactical_dust_streak', streak, 'recoil', 'actor'),
                            layer('quick_slide_brass_hard_plate_streaks', armor, 'grow', 'actor'),
                            layer('quick_slide_small_reload_cycle', reload_arc, 'spin', 'actor', axis='z', offset=(0, 1, .4))],
                      field=[layer('quick_slide_confirmed_armor_lamellae', armor, 'flicker', 'actor', whenBuff='pillager_hard_plate')],
                      impact=[layer('quick_slide_floor_dust_contact', _sparks('#8B7E68', 7, .45, size=.035), 'shatter', 'unit')])
    if skill == 'curtain_salvo':
        angle = float(rule.get('area', {}).get('angle', 55)) * .5
        cone = Mesh('#7F3430', 'rune', .75)
        left = (math.sin(math.radians(-angle)), .025, math.cos(math.radians(-angle)))
        right = (math.sin(math.radians(angle)), .025, math.cos(math.radians(angle)))
        cone.line([(0, .025, 0), left], .009).line([(0, .025, 0), right], .009)
        for i in range(27):
            a = math.radians(-angle + angle * 2 * i / 26)
            cone.box(math.sin(a) * .99, .025, math.cos(a) * .99, .012, .013, .012, RED)
        for r in (.35, .64):
            cone.arc(r, 90 - angle, 90 + angle, y=.025, width=.003, color='#6D3B30', segments=20, material='rune', alpha=.5)
        return _entry('pillager', skill, ['manual artillery keeps the authoritative 55-degree eighteen-metre firing sector',
                      'only actual missile regions show one cannon projectile; server finale flag selects the fourth shell',
                      'white-brass-red concentric voxel muzzle and confirmed impact stars, no scheduled client volley'],
                      windup=[layer('curtain_salvo_folded_muzzle_prepare', muzzle, 'grow', 'actor', offset=(0, 1.05, .95), scale=(.8, .8, .8))],
                      warning=[layer('curtain_salvo_true_manual_firing_sector', cone, 'pulse', 'field', boundary=True)],
                      cast=[layer('curtain_salvo_concentric_cannon_muzzle', muzzle, 'pulse', 'actor', offset=(0, 1.05, 1.05)),
                            layer('curtain_salvo_cannon_ignition_sparks', _sparks(BRASS, 8, .22, size=.025), 'recoil', 'actor', offset=(0, 1.05, 1.1))],
                      projectile=[layer('curtain_salvo_manual_normal_shell', _rocket(True), 'still', 'unit', whenEmpowered=False),
                                  layer('curtain_salvo_manual_finale_shell', _rocket(True), 'still', 'unit', scale=(1.25, 1.25, 1.25), whenEmpowered=True),
                                  layer('curtain_salvo_finale_tail_sparks', _sparks(BRASS, 7, .2, size=.025), 'shatter', 'unit', offset=(0, 0, -.7), whenEmpowered=True)],
                      field=[layer('curtain_salvo_live_manual_fire_sector', cone, 'pulse', 'field', boundary=True),
                             layer('curtain_salvo_live_stance_concentric_muzzle', muzzle, 'pulse', 'actor', offset=(0, 1.05, 1.05))],
                      impact=[layer('curtain_salvo_confirmed_normal_shell_blast', _gunburst(), 'shatter', 'unit', whenEmpowered=False),
                              layer('curtain_salvo_confirmed_finale_shell_star', _gunburst(True), 'shatter', 'unit', scale=(1.35, 1.35, 1.35), whenEmpowered=True)])
    raise KeyError(f'pillager.{skill}')


def build(hero, skill, rule):
    if hero not in HEROES:
        return None
    return {'magma_cube': _magma, 'panda': _panda, 'slime': _slime, 'pillager': _pillager}[hero](skill, rule)


def status(key, rule):
    """Pillager status silhouettes; visibility and lease remain server owned."""
    if key not in {'pillager_omen', 'pillager_hard_plate', 'pillager_finale_stride',
                   'pillager_smoke_blind', 'pillager_curtain_salvo'}:
        return None
    if key in {'pillager_smoke_blind', 'pillager_curtain_salvo'}:
        return {'reference': HEROES['pillager'], 'hidden': True,
                'reason': 'vision is owned by the actual smoke field; the aiming posture is owned by the actor form'}
    if key == 'pillager_omen':
        banner = Mesh('#2B2A29')
        banner.box(0, .025, 0, .32, .4, .025)
        banner.box(0, .245, 0, .43, .035, .045, '#73624A')
        for sign in (-1, 1):
            banner.box(sign * .185, .245, 0, .045, .06, .05, '#A88B61')
            banner.box(sign * .156, -.01, .018, .018, .36, .018, '#75302D')
            banner.box(sign * .11, -.207, 0, .045, .09, .024, '#75302D', rotation=(0, 0, sign * -12))
        for i in range(12):
            a = i * math.tau / 12
            # Squared diamond rather than a universal circular target badge.
            x, y = math.sin(a), math.cos(a)
            divisor = max(abs(x) + abs(y), .01)
            banner.box(x / divisor * .135, y / divisor * .19 + .02, .025,
                       .034, .038, .014, RED)
        banner.box(0, .025, .036, .028, .115, .015, '#BD5442')
        banner.box(0, .025, .037, .08, .026, .016, '#BD5442')
        value = _entry('pillager', key, ['caster-private charcoal crimson ominous flag with a voxel lozenge',
                       'shown only for the actual private mark lease'],
                       field=[layer('pillager_omen_private_flag_lozenge', banner, 'flutter', 'unit', billboard=True)])
        value['placement'] = 'head'
        value['casterOnlyStacks'] = True
        return value
    if key == 'pillager_hard_plate':
        first = _ring(.59, y=.12, color=BRASS, count=24, width=.023, start=-150, end=150)
        second = _ring(.63, y=-.12, color='#A67C3D', count=24, width=.023, start=30, end=330)
        for sign in (-1, 1):
            first.box(sign * .52, .22, .2, .07, .16, .12, '#A48048', rotation=(0, 0, sign * 12))
            second.box(sign * .56, -.2, -.16, .07, .16, .12, BRASS, rotation=(0, 0, sign * -12))
        value = _entry('pillager', key, ['one or two open amber brass armor bands follow actual armor stacks',
                       'this is an armor buff, not invented shield capacity'],
                       field=[layer('pillager_hard_plate_first_actual_stack', first, 'flicker', 'unit',
                                    whenBuff=key, minStacks=1),
                              layer('pillager_hard_plate_second_actual_stack', second, 'flicker', 'unit',
                                    whenBuff=key, minStacks=2)])
        value['placement'] = 'body'
        return value
    stride = _ring(.62, color=BRASS, count=28, width=.025)
    stride.extend(_ring(.76, y=.025, color=RED, count=32, width=.018))
    for i in range(8):
        a = i * math.tau / 8
        x, z = math.sin(a) * .46, math.cos(a) * .46
        stride.box(x, .035, z, .07, .018, .018, RED, rotation=(0, math.degrees(a) + 35, 0))
    value = _entry('pillager', key, ['short grounded red-gold finale haste beadwork',
                   'duration follows the actual finale_stride state rather than a guessed impact'],
                   field=[layer('pillager_finale_stride_ground_ring', stride, 'spin', 'unit', speed=.45),
                          layer('pillager_finale_stride_sparse_sparks', _sparks(BRASS, 7, .6, size=.02), 'rise', 'unit')])
    value['placement'] = 'ground'
    return value


def shield_overrides():
    """Species shields rendered only by real shield capacity/expiry packets."""
    plates = Mesh()
    plates.parts = copy.deepcopy(_magma('hearth', {})['stages']['cast'][1]['mesh'])
    for part in plates.parts:
        part['center'][1] -= .65
    magma_physical = _entry('magma_cube', 'physical_shield',
                           ['actual physical capacity appears as four open chipped basalt lamella guards',
                            'no enclosing sphere and no synthetic shield capacity'],
                           field=[layer('magma_actual_physical_basalt_lamellae', plates, 'flicker', 'unit')])
    magma_physical['placement'] = 'body'
    spring_rings = _ring(.88, color='#D9CBA8', count=28, width=.032)
    spring_rings.extend(_ring(.76, y=.14, color=HOT, count=24, width=.025))
    magma_universal = _entry('magma_cube', 'universal_shield',
                            ['actual landing shield uses two open horizontal white-hot basalt spring traces'],
                            field=[layer('magma_actual_universal_spring_traces', spring_rings, 'pulse', 'unit')])
    magma_universal['placement'] = 'ground'
    panda = {}
    for kind, color in (('physical', GOLD), ('universal', IVORY)):
        rings = _ring(.99, color=color, count=36, width=.035)
        rings.extend(_ring(.87, y=.055, color=JADE, count=28, width=.022))
        value = _entry('panda', kind + '_shield',
                       ['actual shield lease uses a completely flat yin-bagua ground stamp and horizontal reaction rings',
                        'the prone war-bear remains visible above the ground plane'],
                       field=[layer('panda_actual_' + kind + '_yin_ground', _yin(), 'pulse', 'unit'),
                              layer('panda_actual_' + kind + '_horizontal_rings', rings, 'ripple', 'unit')])
        value['placement'] = 'ground'
        panda[kind] = value
    corners = Mesh(GEL, 'glass', .56)
    for x in (-.64, .64):
        for z in (-.64, .64):
            corners.box(x, -.04, z, .026, .93, .026)
            corners.box(x * .85, .43, z, .22, .025, .035, '#B7D78C', 'glass', .75)
            corners.box(x, .43, z * .85, .035, .025, .22, '#B7D78C', 'glass', .75)
            corners.box(x * .85, -.51, z, .22, .025, .035, DEEP, 'glass', .65)
            corners.box(x, -.51, z * .85, .035, .025, .22, DEEP, 'glass', .65)
            corners.box(x, .16, z, .045, .055, .045, LIME, 'glass', .7)
    slime_universal = _entry('slime', 'universal_shield',
                             ['actual springboard capacity shows open cubic gel corner brackets and liquid inclusions',
                              'no extra pickup object and no sphere'],
                             field=[layer('slime_actual_universal_open_gel_corners', corners, 'pulse', 'unit')])
    slime_universal['placement'] = 'body'
    return {'magma_cube': {'physical': magma_physical, 'universal': magma_universal},
            'panda': panda, 'slime': {'universal': slime_universal}}
