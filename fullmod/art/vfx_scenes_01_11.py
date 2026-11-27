"""Per-skill native-frame VFX authored against the first eleven v6 sheets."""

import math

from vfx_scene_primitives import Mesh, layer, scene


HEROES = {
    'skeleton': '01-skeleton',
    'zombie': '02-zombie',
    'creeper': '03-creeper',
    'ender_dragon': '04-ender-dragon',
    'wither': '05-wither',
    'elder_guardian': '06-elder-guardian',
    'warden': '07-warden',
    'bee': '08-bee',
    'blaze': '09-blaze',
    'cave_spider': '10-cave-spider',
    'charged_creeper': '11-charged-creeper',
}

IVORY = '#E9E5CE'
GOLD = '#EBC968'
CYAN = '#86F2F5'
MAGENTA = '#ED5BE6'
PURPLE = '#954AE8'
GREEN = '#7ADA61'
ORANGE = '#F6A33D'
WHITE = '#F1FFF4'


def _scene(hero, features, **stages):
    return scene(f'docs/art-concepts/skill-vfx/{HEROES[hero]}-vfx.jpg', features, **stages)


def _floor(rule):
    return (0, -float((rule.get('area') or {}).get('originHeight', 0)), 0)


def _circle(color, radius=1, width=.022, y=.025):
    return Mesh(color, 'energy').ring(radius, y=y, width=width)


def _ground_symbol(name, x=0, z=0, scale=.25, color=WHITE, y=.035):
    mesh = Mesh(color, 'rune').glyph(name, scale=scale)
    for part in mesh.parts:
        if 'points' in part:
            part['points'] = [[px + x, pz + y, py + z] for px, py, pz in part['points']]
        if 'center' in part:
            px, py, pz = part['center']
            part['center'] = [px + x, pz + y, py + z]
        if part.get('axis') == 'z':
            part['axis'] = 'y'
    return mesh


def _bone(color=IVORY, length=1, y=0, z=0):
    mesh = Mesh(color)
    mesh.box(0, y, z, length * .82, .105, .1)
    for side in (-1, 1):
        mesh.box(side * length * .46, y + .055, z, length * .16, .16, .15,
                 rotation=(0, 0, side * 22))
        mesh.box(side * length * .46, y - .055, z, length * .16, .16, .15,
                 rotation=(0, 0, -side * 22))
    return mesh


def _bone_arrows(count=5):
    mesh = Mesh(GOLD, 'energy')
    for i in range(count):
        a = math.tau * i / count
        x, z = math.cos(a) * .82, math.sin(a) * .82
        mesh.box(x, 1.05, z, .04, .035, .65, rotation=(0, -math.degrees(a), 0))
        mesh.shard(x, 1.05, z + .25, .15, .04, .21, rotation=(90, 0, 0))
        mesh.box(x, 1.05, z - .29, .14, .035, .12, IVORY, rotation=(0, 25, 0))
    return mesh


def _feathers(color=IVORY, count=4):
    mesh = Mesh(color, 'energy')
    for i in range(count):
        x = (i - (count - 1) / 2) * .3
        points = [(x, .38, .25), (x * 1.3, .55, -.3), (x * 1.65, .3, -.85),
                  (x * 1.8, .08, -1.4)]
        mesh.tube(points, .045)
        for n in (1, 2):
            px, py, pz = points[n]
            mesh.line([(px - .18, py, pz + .12), (px, py, pz), (px + .18, py, pz + .12)], .018)
    return mesh


def _knuckle_claw(color='#859780', count=3, size=1):
    mesh = Mesh(color)
    mesh.box(0, .32 * size, 0, .62 * size, .18 * size, .3 * size)
    for i in range(count):
        x = (i - (count - 1) / 2) * .2 * size
        mesh.box(x, .48 * size, .18 * size, .12 * size, .34 * size, .12 * size,
                 rotation=(18, 0, 0))
        mesh.shard(x, .68 * size, .29 * size, .09 * size, .26 * size, .12 * size,
                   IVORY, rotation=(60, 0, 0))
    return mesh


def _cracks(color, arms=7, radius=1, y=.025, seed=0):
    mesh = Mesh(color, 'energy')
    for i in range(arms):
        a = math.tau * i / arms + seed * .19
        points = []
        for n in range(5):
            r = radius * n / 4
            aa = a + (.16 if n % 2 else -.12)
            points.append((math.cos(aa) * r, y, math.sin(aa) * r))
        mesh.line(points, .028)
        mesh.line([points[2], (points[2][0] + math.sin(a) * .2, y,
                              points[2][2] - math.cos(a) * .2)], .018)
    return mesh


def _faceted_shell(color, radius=.9, center_y=1.0, alpha=.38):
    mesh = Mesh(color, 'glass', alpha)
    for y, r in ((center_y - .65, radius * .62), (center_y, radius), (center_y + .65, radius * .62)):
        mesh.ring(r, y=y, width=.033, color=color, material='glass', segments=6)
    for i in range(6):
        a = math.tau * i / 6
        x, z = math.cos(a), math.sin(a)
        mesh.line([(x * radius * .62, center_y - .65, z * radius * .62),
                   (x * radius, center_y, z * radius),
                   (x * radius * .62, center_y + .65, z * radius * .62)], .024,
                  material='glass')
        mesh.shard(x * radius * .82, center_y, z * radius * .82, .35, .65, .09,
                   rotation=(0, -math.degrees(a), 0), material='glass', alpha=alpha * .6)
    return mesh


def _spark_cloud(color, count=16, radius=.9, height=.5, seed=0):
    mesh = Mesh(color, 'energy')
    for i in range(count):
        a = i * 2.399963 + seed
        r = radius * (.3 + .7 * ((i * 7) % 13) / 12)
        mesh.box(math.cos(a) * r, .07 + height * ((i * 3) % 11) / 10,
                 math.sin(a) * r, .045 + .02 * (i % 3), .045 + .02 * (i % 3), .045,
                 rotation=(i * 13, i * 31, i * 17))
    return mesh


def _three_core_blast(outer=GREEN, middle=ORANGE):
    return (Mesh(WHITE, 'energy').sphere(.24, (0, .45, 0), segments=8, rings=4)
            .sphere(.5, (0, .45, 0), middle, 'energy', .58, segments=10, rings=4)
            .sphere(.82, (0, .45, 0), outer, 'glass', .24, segments=12, rings=5))


def _cross_mesh(color, smoke=False, arrows=False):
    mesh = Mesh(color, 'energy')
    for i in range(4):
        a = math.pi * i / 2
        ux, uz, sx, sz = math.cos(a), math.sin(a), -math.sin(a), math.cos(a)
        path = [(ux * t + sx * (.018 if n % 2 else -.018), .06,
                 uz * t + sz * (.018 if n % 2 else -.018))
                for n, t in enumerate((0, .2, .4, .6, .8, 1))]
        mesh.tube(path, .07, WHITE)
        mesh.line([(px + sx * .13, py, pz + sz * .13) for px, py, pz in path], .035)
        mesh.line([(px - sx * .13, py, pz - sz * .13) for px, py, pz in path], .035)
        if arrows:
            mesh.line([(ux * .88 + sx * .13, .12, uz * .88 + sz * .13),
                       (ux * .7, .12, uz * .7),
                       (ux * .88 - sx * .13, .12, uz * .88 - sz * .13)], .04)
        if smoke:
            for j in range(4):
                mesh.box(ux * .78, .2 + j * .35, uz * .78, .17 + .055 * j, .24, .17 + .055 * j,
                         '#D6E4D2', 'smoke', .35 - .06 * j, rotation=(0, j * 23, 0))
    return mesh


def _cross_outline(rule, color):
    area=rule.get('area') or {}
    half=float(area.get('radius',.9))/float(area.get('length',5))
    points=[(-half,-1),(half,-1),(half,-half),(1,-half),(1,half),(half,half),
            (half,1),(-half,1),(-half,half),(-1,half),(-1,-half),(-half,-half),(-half,-1)]
    return Mesh(color,'rune').line([(x,.035,z) for x,z in points],.025)


def _cross_arrows(color):
    mesh=Mesh(color,'energy')
    for i in range(4):
        a=math.pi*i/2
        ux,uz,sx,sz=math.cos(a),math.sin(a),-math.sin(a),math.cos(a)
        mesh.line([(ux*.87+sx*.11,.12,uz*.87+sz*.11),
                   (ux*.68,.12,uz*.68),
                   (ux*.87-sx*.11,.12,uz*.87-sz*.11)],.035)
    return mesh


def _crystal_shards(color=PURPLE, count=12, radius=.8):
    mesh = Mesh(color, 'glass', .72)
    for i in range(count):
        a = math.tau * i / count
        mesh.shard(math.cos(a) * radius, .12 + .12 * (i % 4), math.sin(a) * radius,
                   .085, .23 + .1 * (i % 3), .09, rotation=(15 * (i % 2), math.degrees(a), 25))
    return mesh


def _soul_skull(blue=False):
    body, glow = ('#394C79', '#72D7FF') if blue else ('#2C2436', '#AB6EF0')
    mesh = Mesh(body)
    mesh.box(0, .02, 0, .42, .34, .36).box(0, -.19, .045, .3, .14, .25)
    mesh.box(-.11, .035, .19, .11, .075, .03, glow, 'energy')
    mesh.box(.11, .035, .19, .11, .075, .03, glow, 'energy')
    for x in (-.11, 0, .11):
        mesh.box(x, -.15, .18, .052, .1, .08, '#B9BCC6')
    for x in (-.16, .16):
        mesh.spike(x, .25, -.08, .22, .085, glow, 'energy')
    return mesh


def _jagged_link(color=CYAN, branches=2, y=0):
    points = [(0, y, -1), (-.12, y + .03, -.7), (.1, y - .05, -.45),
              (-.18, y + .03, -.12), (.12, y + .07, .2), (-.06, y - .02, .55), (0, y, 1)]
    mesh = Mesh(color, 'energy').tube(points, .025)
    for i in range(branches):
        n = 2 + i * 2
        x, yy, z = points[n]
        side = -1 if i % 2 else 1
        mesh.line([(x, yy, z), (x + side * .28, yy + .18, z + .15),
                   (x + side * .38, yy + .12, z + .33)], .018)
    return mesh


def _spiral_ground(color, turns=2.4, radius=1):
    mesh = Mesh(color, 'energy')
    for side in (0, math.pi):
        points = []
        for i in range(37):
            t = i / 36
            a = t * math.tau * turns + side
            points.append((math.cos(a) * radius * t, .04, math.sin(a) * radius * t))
        mesh.line(points, .025)
    return mesh


def _honeycomb(color=GOLD, center_y=1.1, count=7):
    mesh = Mesh(color, 'glass', .58)
    places = [(0, center_y, .66)]
    places.extend((math.cos(i * math.pi / 3) * .43, center_y + math.sin(i * math.pi / 3) * .43, .62)
                  for i in range(count - 1))
    for center in places:
        mesh.ring(.25, width=.022, axis='z', segments=6, center=center)
    return mesh


def _plus(x, y, z, color=GREEN, size=.15):
    return (Mesh(color, 'energy').box(x, y, z, size, size * 3, size)
            .box(x, y, z, size * 3, size, size))


def _skeleton(skill, rule):
    if skill == 'shaft':
        boomerang = _bone(length=.74).extend(_bone(length=.48, y=.12, z=.025))
        return _scene('skeleton', ['ivory_voxel_boomerang', 'real_out_and_back_path', 'cyan_return_wake',
                                   'bone_powder', 'bone_notch'],
            windup=[layer('bow_bone_nock', _bone(length=.36, y=1.25, z=.5), space='actor', motion='pulse')],
            cast=[layer('release_fletching', _feathers(count=2), space='actor', motion='recoil', duration=.65)],
            projectile=[layer('spinning_bone_boomerang', boomerang, space='unit', motion='spin', speed=3.4),
                        layer('return_u_wake', Mesh('#C5F7F7', 'energy', .6).tube(
                            [(-.21, 0, -.7), (-.38, .025, -.35), (0, 0, .08), (.38, -.025, -.35), (.21, 0, -.7)], .022),
                              space='unit', motion='wave', speed=1.8)],
            field=[layer('bone_projectile_wake', _circle('#BFE6EE', .32), space='unit', motion='pulse', alpha=.35)],
            impact=[layer('bone_powder_splinters', Mesh(IVORY).debris(13, .58, .13, size=.055, seed=1),
                          space='unit', motion='shatter'),
                    layer('piercing_bone_ring', _circle('#C4F1F4', .45, .035), space='unit', motion='grow')])
    if skill == 'shove':
        return _scene('skeleton', ['curved_white_wind_feathers', 'backward_recoil', 'soft_control_cleanse'],
            windup=[layer('bowstring_recoil_curve', Mesh(IVORY, 'energy').arc(.62, 20, 160, y=.7, axis='z'),
                          space='actor', motion='pulse')],
            cast=[layer('four_curved_recoil_feathers', _feathers(), space='actor', motion='recoil'),
                  layer('recoil_tread', _circle('#DAEAF0', .68), space='actor', motion='grow')],
            impact=[layer('landing_feather_ends', _feathers(count=2), space='unit', motion='flutter', scale=(.55,.55,.55)),
                    layer('landing_bone_dust', Mesh(IVORY).debris(7, .5, .04, size=.04), space='unit', motion='shatter')])
    if skill == 'draw':
        return _scene('skeleton', ['gold_rotating_bone_arrows', 'skeleton_draw', 'rapid_fire_window'],
            windup=[layer('charged_arrow_heads', _bone_arrows(3), space='actor', motion='grow', scale=(.65,.8,.65))],
            cast=[layer('gold_arrow_cluster_orbit', _bone_arrows(), space='actor', motion='orbit', speed=1.8),
                  layer('draw_gold_stride', _circle(GOLD, .72), space='actor', motion='ripple')],
            field=[layer('draw_persistent_gold_arrows', _bone_arrows(), space='actor', motion='orbit', speed=1.2)],
            impact=[layer('arrow_charge_release', _bone_arrows(3), space='unit', motion='shatter', scale=(.5,.5,.5))])
    if skill == 'palisade':
        outer = float((rule.get('area') or {}).get('radius', 3.4))
        inner = float((rule.get('area') or {}).get('innerRadius', 2)) / outer
        core = float((rule.get('area') or {}).get('centerRadius', .65)) / outer
        circles = _circle(IVORY).ring(inner, y=.03, width=.021).ring(core, y=.03, width=.021)
        stakes = Mesh(IVORY)
        for radius, count in ((.97, 18), (inner, 12), (core, 5)):
            for i in range(count):
                a = math.tau * i / count
                h = .72 + .33 * (i % 3)
                stakes.spike(math.cos(a) * radius, h / 2, math.sin(a) * radius, h, .045,
                             rotation=(0, i * 23, 7 if i % 2 else -7))
                stakes.box(math.cos(a) * radius, .18, math.sin(a) * radius, .05, .3, .045)
        return _scene('skeleton', ['outer_3_4_inner_2_center_0_65', 'rising_jagged_bone_stakes', 'rubble', 'bone_notch'],
            windup=[layer('palisade_bone_seal', _ground_symbol('bone', scale=.65, color=IVORY),
                          space='actor', motion='spin', speed=.4)],
            warning=[layer('three_hit_zone_bone_circles', circles, space='field', motion='pulse'),
                     layer('buried_bone_fractures', _cracks('#8D9795', 9), space='field', alpha=.4)],
            cast=[layer('palisade_breaks_ground', stakes, space='field', motion='rise'),
                  layer('three_zone_bone_flash', circles, space='field', motion='ripple')],
            field=[layer('jagged_inner_outer_stakes', stakes, space='field', motion='still'),
                   layer('palisade_warning_boundary', circles, space='field', alpha=.55)],
            impact=[layer('palisade_rubble', Mesh('#8F978A').debris(18, .7, .13, size=.09),
                          space='unit', motion='shatter'),
                    layer('bone_mark_stamp', Mesh('#EC7681', 'energy').glyph('bone', scale=.4, color=IVORY)
                          .spike(0, .4, 0, .46, .085, '#D75563', 'energy'), space='unit', motion='grow')])
    if skill in {'notch', 'kill_return', 'draw_impact'}:
        if skill == 'notch':
            return _scene('skeleton', ['gold_stride_ring', 'upward_wind_arrows', 'skeleton_stride_040'],
                cast=[layer('seven_step_gold_stride', _circle(GOLD, .7).extend(_ground_symbol('arrow', scale=.24, color=GOLD)),
                            space='actor', motion='spin', speed=.8),
                      layer('stride_wind_arrows', Mesh(GOLD, 'energy').glyph('arrow', center=(0,.55,0), scale=.3),
                            space='actor', motion='rise')],
                impact=[layer('ranged_bone_contact', _bone(length=.28), space='unit', motion='shatter'),
                        layer('range_reward_gold_spark', _spark_cloud(GOLD, 7, .35, .3), space='unit', motion='rise')])
        if skill == 'kill_return':
            return _scene('skeleton', ['bone_boomerang_cooldown_return', 'gold_energy_recovery'],
                cast=[layer('bone_return_seal', _ground_symbol('bone', scale=.48, color=GOLD), space='actor', motion='spin'),
                      layer('recovered_arrow_charge', _bone_arrows(3), space='actor', motion='rise', scale=(.65,.65,.65))],
                impact=[layer('recovery_gold_updraft', _spark_cloud(GOLD, 9, .45, .6), space='unit', motion='rise')])
        return _scene('skeleton', ['rapid_fire_extra_bone_arrow', 'skeleton_draw'],
            cast=[layer('gold_bonus_bone_arrow', _bone(GOLD, .42), space='actor', offset=(0,1.15,.6), motion='sweep')],
            impact=[layer('gold_double_bone_splinter', _bone(GOLD, .4).extend(_bone(IVORY, .24, .14)),
                          space='unit', motion='shatter'),
                    layer('draw_hit_flash', _spark_cloud(GOLD, 6, .3, .3), space='unit', motion='flicker')])
    raise KeyError(('skeleton', skill))


def _zombie(skill, rule):
    if skill == 'frenzy':
        return _scene('zombie', ['dark_green_crimson_lifesteal', 'low_health_sustain', 'zombie_resilience_v6'],
            cast=[layer('low_health_blood_vortex', _spiral_ground('#345F45', radius=.68), space='actor', motion='spin'),
                  layer('blood_recovery_cubes', _spark_cloud('#BA4E52', 9, .5, .7), space='actor', motion='rise')],
            impact=[layer('lifesteal_bite_heart', Mesh('#BA4E52', 'energy').glyph('heart', scale=.3),
                          space='unit', motion='pulse'),
                    layer('rot_blood_specks', _spark_cloud('#75945B', 7, .3, .4), space='unit', motion='shatter')])
    if skill == 'lunge':
        rubble = Mesh('#89705A').debris(10, .68, .1, size=.12, seed=2)
        for i in range(6):
            rubble.box((i - 2.5) * .14, .28 + (i % 3) * .11, .15 - i * .08,
                       .08, .48, .09, '#8F704B', rotation=(i * 17, i * 23, 20 + i * 31))
        slash = Mesh('#A4B18A', 'energy')
        for i in range(3):
            slash.arc(.58 + i * .15, -135, 20, y=.32 + .15 * i, axis='z', width=.04)
        return _scene('zombie', ['green_gray_claw_bite', 'splintered_wood_slats', 'broken_stone_bricks', 'zombie_scent'],
            windup=[layer('jaw_claw_windup', _knuckle_claw(size=.6), space='actor', offset=(0,.5,.3), motion='recoil')],
            cast=[layer('three_claw_bite_arcs', slash, space='field', motion='sweep'),
                  layer('demolition_jaw', _knuckle_claw(), space='actor', offset=(0,.35,.5), motion='sweep')],
            impact=[layer('door_board_and_stone_break', rubble, space='unit', motion='shatter'),
                    layer('gray_green_bite_contact', Mesh('#678251', 'smoke', .35).sphere(.38, (0,.2,0), segments=8, rings=3),
                          space='unit', motion='billow')])
    if skill == 'rend':
        claws = Mesh('#839184')
        for i in range(5):
            a = math.tau * i / 5
            x, z = math.cos(a) * .62, math.sin(a) * .62
            claws.box(x, .17, z, .18, .33, .19, rotation=(0,-math.degrees(a),0))
            for n in range(3):
                claws.shard(x + math.sin(a) * (n - 1) * .09, .5, z - math.cos(a) * (n - 1) * .09,
                            .07, .42, .075, IVORY, rotation=(25, -math.degrees(a), 0))
        return _scene('zombie', ['earth_grave_claws', 'gray_green_inward_grab', 'bloody_health_cost'],
            windup=[layer('grave_blood_price', Mesh('#A7484D', 'energy').glyph('heart', center=(0,1,0), scale=.25),
                          space='actor', motion='recoil')],
            warning=[layer('grave_dirt_crack_circle', _circle('#78936A').extend(_cracks('#514F42', 5)),
                           space='field', motion='pulse')],
            cast=[layer('rising_five_grave_claws', claws, space='field', motion='rise'),
                  layer('grave_inward_grab_spokes', Mesh('#8B9F72', 'energy').spokes(5, .12, .72, width=.04),
                        space='field', motion='recoil')],
            field=[layer('earth_gripping_fingers', claws, space='field', motion='recoil', speed=.55)],
            impact=[layer('grave_dirt_chunks', Mesh('#5D5344').debris(12, .6, .08, size=.11), space='unit', motion='shatter'),
                    layer('grave_blood_pulse', _circle('#A85755', .42), space='unit', motion='grow')])
    if skill == 'ironhide':
        armor = _faceted_shell('#C58438', radius=.93, alpha=.48)
        chains = Mesh('#292C2D')
        for j in (-1, 1):
            for i in range(8):
                a = math.tau * i / 8
                chains.ring(.095, width=.034, axis='z', segments=6,
                            center=(math.cos(a) * .91, .8 + j * .28, math.sin(a) * .91))
        return _scene('zombie', ['rust_orange_physical_armor', 'dark_iron_chains', 'conditional_white_outer_shield', 'zombie_march'],
            windup=[layer('rust_armor_latches', chains, space='actor', motion='recoil')],
            cast=[layer('rusty_heavy_physical_shell', armor, space='actor', motion='grow'),
                  layer('iron_chain_bindings', chains, space='actor', motion='coil', speed=.55),
                  layer('rust_iron_sparks', _spark_cloud('#C48A4C', 12, .8, 1.1), space='actor', motion='rise')],
            field=[layer('march_rusty_armor_edges', armor, space='actor', motion='pulse', speed=.5),
                   layer('march_chains', chains, space='actor', motion='still')],
            impact=[layer('rust_shell_contact_chips', Mesh('#C58438').debris(9,.48,.1,size=.08), space='unit', motion='shatter')])
    if skill == 'carrion':
        tide = Mesh('#456047', 'smoke', .35)
        for row in range(3):
            for col in range(5):
                tide.box((col - 2) * .3, .25 + row * .3, -.9 + row * .45, .26, .3, .42,
                         '#476A4F' if (col + row) % 2 else '#69755E', alpha=.4 - row * .06,
                         rotation=(row * 8, col * 5, 0))
        warning = Mesh('#859970', 'rune').line([(-1,.03,-1),(1,.03,-1),(1,.03,1),(-1,.03,1),(-1,.03,-1)], .025)
        arrows = Mesh('#708863', 'energy')
        for z in (-.7, 0, .7):
            arrows.line([(-.25,.05,z-.15),(0,.05,z),(.25,.05,z-.15)], .025)
        scent = Mesh('#768D51', 'smoke', .42).glyph('skull', scale=.38)
        return _scene('zombie', ['rectangular_rolling_corpse_tide', 'green_gray_decay_cloud', 'summon_entry_graves', 'zombie_scent'],
            windup=[layer('corpse_tide_dark_heart', Mesh('#48633D','energy').glyph('heart',center=(0,1,0),scale=.45),
                          space='actor',motion='pulse'),
                    layer('carrion_earth_rattle', Mesh('#696457').debris(9,.6,.07,size=.08), space='actor',motion='rise')],
            warning=[layer('corpse_tide_rectangular_lane', warning, space='field', motion='pulse'),
                     layer('corpse_tide_forward_chevrons', arrows, space='field', motion='wave')],
            cast=[layer('three_rows_corpse_tide', tide, space='field', motion='wave', speed=1.4),
                  layer('corpse_tide_ground_fracture', Mesh('#303C2E','energy').line([(0,.02,-1),(-.15,.02,-.5),(.12,.02,0),(0,.02,1)], .09),
                        space='field', motion='grow')],
            field=[layer('decay_lane_tide', tide, space='field', motion='wave', speed=1.2)],
            impact=[layer('scent_toxic_skull_stamp', scent, space='unit', motion='billow'),
                    layer('tide_rot_fragments', Mesh('#6A7359').debris(11,.58,.2,size=.11), space='unit', motion='shatter')])
    if skill == 'rot_resilience':
        return _scene('zombie', ['low_health_rotten_resilience', 'zombie_resilience_v6', 'crimson_green_lifesteal_ring'],
            cast=[layer('resilience_rot_ring', _circle('#3E7549',.72).ring(.56,y=.04,width=.035,color='#AC4D55'),
                        space='actor',motion='pulse'),
                  layer('rot_resilience_chain_link', Mesh('#607F57','energy').glyph('lock',center=(0,.75,0),scale=.25),
                        space='actor',motion='rise')],
            impact=[layer('resilient_rot_blood', _spark_cloud('#8CA762',7,.33,.5),space='unit',motion='rise')])
    raise KeyError(('zombie', skill))


def _creeper(skill, rule):
    if skill == 'spark':
        return _scene('creeper', ['white_core_orange_middle_green_outer_blast', 'charge_expands_radius', 'charcoal_cubes'],
            windup=[layer('powder_white_hot_core', _three_core_blast(), space='actor',motion='pulse',scale=(.5,.5,.5)),
                    layer('powder_fuse_sparks', _spark_cloud(ORANGE,10,.6,.9),space='actor',motion='rise')],
            warning=[layer('powder_expanding_warning_ring', _circle('#AED966').ring(.82,y=.03,width=.012),
                           space='field',motion='pulse')],
            cast=[layer('powder_three_color_concentric_blast',_three_core_blast(),space='field',motion='grow'),
                  layer('powder_green_blast_front',_circle(GREEN,.92,.04,y=.16),space='field',motion='ripple')],
            field=[layer('powder_green_expanding_shock',_circle(GREEN,.92,.05),space='field',motion='grow')],
            impact=[layer('powder_charcoal_scatter',Mesh('#414B34').debris(17,.72,.12,size=.075),space='unit',motion='shatter'),
                    layer('powder_hot_contact',_spark_cloud('#FCDE98',10,.48,.3),space='unit',motion='flicker')])
    if skill == 'leap':
        plume = Mesh('#FFECCD','smoke',.55)
        for i in range(7):
            plume.box((.08 if i%2 else -.08), .08 + math.sin(i/6*math.pi)*.45,-i*.22,
                      .18+i*.04,.17+i*.025,.22,rotation=(0,i*9,0),alpha=.6-i*.065)
        return _scene('creeper',['orange_white_propulsion_plume','two_step_gas_leap','haste'],
            windup=[layer('propulsion_fuse_tip',Mesh(ORANGE,'energy').glyph('flame',center=(0,.2,-.2),scale=.2),space='actor',motion='flicker')],
            cast=[layer('gas_jump_white_arc_plume',plume,space='actor',motion='recoil'),
                  layer('gas_jump_orange_inner_jet',Mesh(ORANGE,'energy').tube([(0,.2,0),(0,.4,-.55),(0,.2,-1.4)],.095),
                        space='actor',motion='recoil')],
            impact=[layer('gas_jump_landing_white_ring',_circle(WHITE,.62,.045),space='unit',motion='ripple'),
                    layer('gas_jump_ember_dust',_spark_cloud(ORANGE,9,.4,.25),space='unit',motion='shatter')])
    if skill == 'defuse':
        wall = Mesh('#D8F9DA','glass',.45).arc(.9,-62,62,y=1,axis='y',width=.11)
        for i in range(7):
            a = math.radians(-60+i*20)
            wall.box(math.sin(a)*.9,1,math.cos(a)*.9,.2,1.1,.085,
                     WHITE if i%2 else '#9FDB92',rotation=(0,math.degrees(a),0),alpha=.33)
        return _scene('creeper',['white_green_blast_shield','upright_projectile_barrier','charged_fuse_060','deflected_arrow_sparks'],
            windup=[layer('blast_shell_core_lock',_faceted_shell('#B6E895',.68,1,.3),space='actor',motion='recoil')],
            cast=[layer('white_green_bomb_shell',_faceted_shell(WHITE,.93,1,.43),space='actor',motion='grow'),
                  layer('green_anti_arrow_front',wall,space='actor',motion='grow'),
                  layer('green_pressure_release',_spark_cloud('#BDF9AE',15,.9,1.25),space='actor',motion='shatter')],
            field=[layer('blast_proof_front_arc',wall,space='actor',motion='pulse',speed=.6)],
            impact=[layer('arrow_deflection_green_white_shards',Mesh(WHITE,'energy').debris(12,.52,.15,color=GREEN,size=.075),
                          space='unit',motion='shatter')])
    if skill == 'overload':
        return _scene('creeper',['symmetric_white_green_cross_fissure','smoke_pillars','inward_high_pressure_arrows','charged_fuse_060'],
            windup=[layer('overload_fuse_core_emblem',Mesh(WHITE,'energy').glyph('flame',center=(0,1.25,0),scale=.45,color=GREEN)
                          .ring(.46,width=.03,axis='z',center=(0,1.25,0),color=ORANGE),space='actor',motion='pulse'),
                    layer('overload_smoldering_core',_three_core_blast(),space='actor',motion='grow',scale=(.65,.65,.65))],
            warning=[layer('powder_symmetric_cross_warning',_cross_outline(rule,'#BFE684'),space='field',motion='pulse'),
                     layer('powder_cross_dark_trench',_cross_mesh('#36422E'),space='field',alpha=.25),
                     layer('powder_high_pressure_pull_warning',_cross_arrows(GREEN),space='field',motion='pulse',
                           whenConsumedBuff='charged_fuse_060')],
            cast=[layer('powder_white_green_cross_impact',_cross_mesh(GREEN,smoke=True),space='field',motion='grow'),
                  layer('powder_cross_center_blast',_three_core_blast(),space='actor',motion='grow',scale=(1.2,1.2,1.2)),
                  layer('powder_cross_conditional_inward_force',_cross_arrows(GREEN),space='field',motion='recoil',
                        whenConsumedBuff='charged_fuse_060')],
            field=[layer('powder_cross_lit_trench',_cross_mesh(GREEN,smoke=True),space='field',motion='billow'),
                   layer('powder_cross_high_pressure_inward_arrows',_cross_arrows(GREEN),space='field',motion='pulse',
                         whenConsumedBuff='charged_fuse_060')],
            impact=[layer('powder_cross_rock_ejecta',Mesh('#566346').debris(18,.75,.12,size=.12),space='unit',motion='shatter'),
                    layer('powder_cross_green_force',_circle('#CCFF99',.62,.055),space='unit',motion='grow')])
    if skill in {'fuse','anger_hit','anger_hurt','detonation_refund'}:
        if skill == 'detonation_refund':
            return _scene('creeper',['kill_overload_cooldown_refund','green_fuse_recovered'],
                cast=[layer('fuse_refund_four_sparks',_ground_symbol('flame',scale=.45,color=ORANGE),space='actor',motion='spin'),
                      layer('fuse_refund_green_charge',_spark_cloud(GREEN,12,.65,.9),space='actor',motion='rise')],
                impact=[layer('detonation_refund_echo',_circle(ORANGE,.4,.035),space='unit',motion='recoil')])
        color = ORANGE if skill == 'anger_hurt' else '#F5CB66'
        return _scene('creeper',['orange_rage_ring','rising_fuse_sparks',f'passive_{skill}'],
            cast=[layer('powder_rage_arc',Mesh(color,'energy').arc(.72,0,285,y=.045,width=.035),space='actor',motion='spin'),
                  layer('powder_rage_fuse_embers',_spark_cloud(color,8,.45,.8),space='actor',motion='rise')],
            impact=[layer('powder_anger_contact',_spark_cloud('#AADD76',7,.28,.3),space='unit',motion='shatter')])
    raise KeyError(('creeper',skill))


def _ender_dragon(skill, rule):
    if skill == 'crystal':
        shell = _faceted_shell(PURPLE,.95,1.05,.44)
        runes = _circle('#B668F0',.86).extend(_ground_symbol('crystal',scale=.42,color=MAGENTA))
        return _scene('ender_dragon',['faceted_hollow_purple_crystal_shell','end_crystal_runes','magic_shield'],
            cast=[layer('dragon_magic_crystal_shell',shell,space='actor',motion='grow'),
                  layer('dragon_end_rune_base',runes,space='actor',motion='spin',speed=.45),
                  layer('dragon_crystal_scale_fragments',_crystal_shards('#BB91FA',9,.8),space='actor',motion='rise')],
            field=[layer('dragon_hollow_crystal_facets',shell,space='actor',motion='pulse',speed=.4)],
            impact=[layer('dragon_crystal_ward_contact',_crystal_shards(MAGENTA,8,.45),space='unit',motion='shatter')])
    if skill == 'breath':
        pool = Mesh('#592179','smoke',.4)
        for i in range(13):
            a = i*2.399963
            r = .18 + .68*((i*3)%11)/10
            pool.box(math.cos(a)*r,.12+(i%3)*.14,math.sin(a)*r,.24,.19,.24,
                     '#752B9E' if i%2 else '#492260',rotation=(0,i*27,0),alpha=.32)
        column = Mesh('#D340D9','energy').tube([(0,0,-1),(.05,.12,-.6),(-.025,.06,-.2),(0,0,.2),(0,0,1)],.105)
        sheath = Mesh('#A545D3','glass',.3).tube([(0,0,-1),(0,0,1)],.23)
        return _scene('ender_dragon',['slanted_magenta_breath_column','purple_breath_pool','dark_purple_voxel_embers','dragon_crack'],
            windup=[layer('dragon_breath_mouth_charge',Mesh(MAGENTA,'energy').sphere(.2,(0,1.4,.48),segments=8,rings=4)
                          .ring(.35,width=.025,axis='z',center=(0,1.4,.48)),space='actor',motion='pulse')],
            warning=[layer('dragon_breath_pool_warning',_circle('#C87AD9').extend(_ground_symbol('crystal',scale=.26,color=MAGENTA)),
                           space='field',motion='pulse')],
            cast=[layer('dragon_breath_slanted_hot_column',column,space='link',motion='flicker'),
                  layer('dragon_breath_column_sheath',sheath,space='link',motion='pulse')],
            field=[layer('dragon_breath_sustained_column',column,space='link',motion='flicker',speed=1.4),
                   layer('dragon_breath_purple_pool',pool,space='field',motion='billow',speed=.6),
                   layer('dragon_breath_boiling_ripples',_circle(MAGENTA,.8,.025).ring(.48,y=.04,width=.016),
                         space='field',motion='ripple'),
                   layer('dragon_breath_rising_embers',_spark_cloud('#AE64E1',17,.85,.75),space='field',motion='rise')],
            impact=[layer('dragon_breath_contact_crystal',_crystal_shards(MAGENTA,8,.42),space='unit',motion='shatter'),
                    layer('dragon_crack_diamond_stamp',Mesh(MAGENTA,'rune').glyph('crystal',scale=.32),space='unit',motion='grow')])
    if skill == 'landed_jaws':
        jaws = Mesh(WHITE,'energy')
        jaws.arc(.65,-155,-20,y=.18,axis='z',width=.055,color='#EEE9FF')
        jaws.arc(.9,25,165,y=.27,axis='z',width=.065,color='#CE9AEF')
        for x in (-.42,-.16,.16,.42):
            jaws.shard(x,.36,.14,.11,.42,.09,IVORY,rotation=(0,0,24 if x>0 else -24))
            jaws.shard(x,-.2,.16,.09,.28,.08,MAGENTA,rotation=(180,0,0))
        return _scene('ender_dragon',['white_purple_crossed_jaw_blades','dragon_fang_slashes','dragon_crack_mr_break'],
            windup=[layer('dragon_jaw_fang_charge',Mesh('#C891F0','energy').glyph('fang',center=(0,1,.3),scale=.36),
                          space='actor',motion='recoil')],
            cast=[layer('landed_dragon_interlocking_jaws',jaws,space='actor',offset=(0,1,.7),motion='sweep'),
                  layer('landed_dragon_front_fang_wave',Mesh(MAGENTA,'energy').arc(.85,47.5,132.5,y=.15,width=.04),
                        space='field',motion='grow')],
            impact=[layer('dragon_jaw_crystal_split',_crystal_shards('#F0C4FF',12,.54),space='unit',motion='shatter'),
                    layer('dragon_jaw_white_bite',Mesh(WHITE,'energy').glyph('fang',scale=.3),space='unit',motion='recoil')])
    if skill == 'sweep':
        wings = Mesh('#A959D3','energy')
        for side in (-1,1):
            wings.tube([(side*.25,1.1,.2),(side*.72,1.4,-.3),(side*1.4,1.1,-.8),(side*1.7,.4,-1.5)],.055)
            for i in range(3):
                wings.line([(side*(.7+i*.25),1.3-i*.18,-.35-i*.24),
                            (side*(1.0+i*.3),.75-i*.13,-.9-i*.24)],.024,color='#ED9AEF')
        return _scene('ender_dragon',['paired_violet_wing_air_tracks','cc_immune_sweep','glide_cooldown_return'],
            windup=[layer('dragon_wing_air_charge',_circle('#C883EC',.8),space='actor',motion='recoil')],
            cast=[layer('dragon_sweep_wing_air_ribbons',wings,space='actor',motion='recoil'),
                  layer('dragon_sweep_crystal_feathers',_crystal_shards('#C988EC',8,.65),space='actor',motion='shatter')],
            impact=[layer('dragon_sweep_landing_air',_circle('#E2AAFF',.62,.035),space='unit',motion='ripple')])
    if skill == 'seam':
        scallops = Mesh('#BF6DEB','energy')
        for i in range(12):
            a=math.tau*i/12
            scallops.arc(.14,0,180,width=.035,center=(math.cos(a)*.84,.13,math.sin(a)*.84),
                         segments=9,color='#CC86F1')
        return _scene('ender_dragon',['scalloped_crystal_shock_ring','360_degree_heavy_wing_shock','floating_amethyst_shards'],
            windup=[layer('dragon_wingfold_crystal_charge',_faceted_shell('#AA4CCA',.8,1,.3),space='actor',motion='recoil')],
            cast=[layer('dragon_scalloped_shock_ring',scallops,space='field',motion='ripple'),
                  layer('dragon_wing_shock_crystals',_crystal_shards(PURPLE,20,.8),space='field',motion='shatter')],
            field=[layer('dragon_shock_scallop_echo',scallops,space='field',motion='grow',alpha=.48)],
            impact=[layer('dragon_wing_shock_amethyst',_crystal_shards('#C082EA',10,.55),space='unit',motion='shatter'),
                    layer('dragon_wing_weaken_ring',_circle('#B568DA',.38),space='unit',motion='grow')])
    if skill == 'glide':
        runes = _circle('#C382EE',.72).extend(_ground_symbol('crystal',scale=.4,color=MAGENTA))
        return _scene('ender_dragon',['dual_form_crystal_transition','white_transition_shield','dragon_grounded','dragon_crystal_ready_v6'],
            windup=[layer('dragon_form_fold_runes',runes,space='actor',motion='recoil')],
            cast=[layer('dragon_transition_crystal_facets',_crystal_shards(PURPLE,12,.88),space='actor',motion='coil'),
                  layer('dragon_transition_white_shell',_faceted_shell(WHITE,.95,1.05,.32),space='actor',motion='grow'),
                  layer('dragon_transition_split_crystal',Mesh(MAGENTA,'energy').glyph('crystal',center=(0,1.4,0),scale=.42),
                        space='actor',motion='spin')],
            field=[layer('dragon_form_end_rune',runes,space='actor',motion='spin',speed=.3)],
            impact=[layer('dragon_form_crystal_ripple',_circle('#E5BEFF',.6,.035),space='unit',motion='ripple')])
    if skill == 'cloud':
        crack_points=[(0,.025,-1),(-.16,.025,-.82),(.13,.025,-.61),(-.12,.025,-.37),
                      (.17,.025,-.13),(-.14,.025,.1),(.12,.025,.32),(-.08,.025,.58),(.14,.025,.8),(0,.025,1)]
        trench=Mesh('#CE4ADA','energy').tube(crack_points,.08).line(crack_points,.025,WHITE)
        warning=Mesh('#B87AE0','rune').line([(-1,.035,-1),(1,.035,-1),(1,.035,1),(-1,.035,1),(-1,.035,-1)],.025)
        wall=Mesh('#873BBC','glass',.38)
        for i in range(11):
            z=-.91+i*.182
            h=2.5+.35*(i%3)/2
            wall.box(.13 if i%2 else -.13,h/2+.05,z,.48,h,.17,alpha=.28,rotation=(0,(-1)**i*12,0))
            wall.shard(.04,h*.55,z,.18,h*.9,.095,MAGENTA,'energy',.62,rotation=(0,0,(-1)**i*8))
            wall.line([(0,.07,z),(.11,h*.42,z+.045),(-.08,h*.72,z+.02),(0,h,z)],.018,color='#FC83EF')
        obsidian=Mesh('#2C203C')
        for i in range(16):
            obsidian.box((.6 if i%2 else -.6),.45+(i%5)*.43,-.9+i*.12,.22,.16+(i%3)*.08,.055,
                         rotation=(i*17,i*29,i*11))
        return _scene('ender_dragon',['13_block_drag_crack','vertical_3m_purple_red_plasma_wall','floating_black_obsidian_blocks','exposed'],
            windup=[layer('end_rift_crystal_charge',Mesh(MAGENTA,'energy').glyph('crystal',center=(0,1.2,0),scale=.55),
                          space='actor',motion='pulse')],
            warning=[layer('rift_width_1_4_length_13_warning',warning,space='field',motion='pulse'),
                     layer('rift_jagged_trench_warning',trench,space='field',motion='flicker')],
            cast=[layer('rift_vertical_plasma_wall_erupt',wall,space='field',motion='rise'),
                  layer('rift_obsidian_ejecta',obsidian,space='field',motion='rise'),
                  layer('rift_hot_floor_crack',trench,space='field',motion='flicker')],
            field=[layer('rift_3m_vertical_plasma_panels',wall,space='field',motion='flicker',speed=.75),
                   layer('rift_suspended_obsidian',obsidian,space='field',motion='wave',speed=.35),
                   layer('rift_continuous_magenta_trench',trench,space='field',motion='pulse',speed=.6)],
            impact=[layer('rift_purple_red_crystal_burn',_crystal_shards(MAGENTA,10,.45),space='unit',motion='shatter'),
                    layer('rift_exposed_white_flash',Mesh('#F9D0FA','energy').glyph('crystal',scale=.3),space='unit',motion='grow')])
    if skill == 'crystal_followup':
        broken=Mesh(MAGENTA,'rune').glyph('crystal',scale=.4)
        broken.line([(-.2,.4,.03),(.05,.1,.03),(-.1,-.08,.03),(.18,-.35,.03)],.032,WHITE)
        return _scene('ender_dragon',['empowered_cracked_magenta_crystal','dragon_crack','dragon_crystal_ready_v6'],
            cast=[layer('dragon_ready_crystal_consumed',Mesh('#DF92F6','energy').glyph('crystal',center=(0,1.2,.3),scale=.34),
                        space='actor',motion='shatter')],
            impact=[layer('dragon_crack_diamond_fracture',broken,space='unit',motion='pulse'),
                    layer('dragon_crystal_bonus_splinters',_crystal_shards('#F080E8',8,.38),space='unit',motion='shatter')])
    raise KeyError(('ender_dragon',skill))


def _wither(skill, rule):
    if skill == 'armor':
        bones=Mesh('#8C8A97')
        for i in range(8):
            a=math.tau*i/8
            bones.box(math.cos(a)*.83,.95,math.sin(a)*.83,.17,.75,.12,
                      rotation=(0,-math.degrees(a),-15 if i%2 else 15))
            bones.spike(math.cos(a)*.87,1.46,math.sin(a)*.87,.38,.1,IVORY)
        return _scene('wither',['anti_projectile_physical_bone_armor','amber_physical_shell','gray_violet_bone_ribs'],
            cast=[layer('wither_physical_amber_membrane',_faceted_shell('#C9975B',.95,1,.28),space='actor',motion='grow'),
                  layer('wither_armor_bone_ribs',bones,space='actor',motion='rise'),
                  layer('wither_armor_bone_ash',Mesh('#9D96AB','smoke',.35).debris(10,.8,.15,size=.06),space='actor',motion='rise')],
            field=[layer('wither_antirange_bone_ribs',bones,space='actor',motion='pulse',speed=.35)],
            impact=[layer('wither_armor_dull_bone_contact',Mesh('#B3A6BC').debris(9,.42,.1,size=.075),space='unit',motion='shatter')])
    if skill == 'skull':
        smoke=Mesh('#392541','smoke',.42)
        for i in range(6):
            smoke.box((i%2-.5)*.1,.04,-.22-i*.18,.22+i*.035,.18+i*.025,.22,
                      alpha=.44-i*.06,rotation=(i*12,i*23,i*7))
        return _scene('wither',['black_purple_voxel_skull','dark_smoke_projectile_wake','wither','mr_break'],
            windup=[layer('wither_black_skull_nock',_soul_skull(),space='actor',offset=(0,1.5,.4),motion='pulse',scale=(.65,.65,.65))],
            cast=[layer('wither_main_head_release',Mesh('#AE78E1','energy').glyph('skull',center=(0,1.45,.45),scale=.26),
                        space='actor',motion='shatter')],
            projectile=[layer('wither_black_smoking_skull',_soul_skull(),space='unit',motion='wave',speed=.45),
                        layer('wither_black_skull_smoke_wake',smoke,space='unit',motion='billow')],
            field=[layer('wither_skull_dark_wake',smoke,space='unit',motion='billow',alpha=.5)],
            impact=[layer('wither_skull_bone_shards',Mesh('#726376').debris(12,.54,.08,size=.09),space='unit',motion='shatter'),
                    layer('wither_curse_skull_flash',Mesh('#965ACB','energy').glyph('skull',scale=.36),space='unit',motion='grow')])
    if skill == 'chorus_skull':
        fire=Mesh('#6FBCFF','energy').helix(.2,.65,1.5,center=(0,.08,-.12),width=.023,axis='z',segments=25)
        return _scene('wither',['blue_soul_fire_secondary_skull','jagged_blue_white_chain_bolts','three_target_bounce','wither_chorus_050'],
            windup=[layer('side_head_soul_charge',_soul_skull(True),space='actor',offset=(.65,1.4,.3),motion='pulse',scale=(.65,.65,.65))],
            cast=[layer('chorus_blue_soul_skull_release',_soul_skull(True).extend(fire),space='actor',offset=(0,1.35,.5),motion='sweep')],
            projectile=[layer('chorus_soul_fire_magic_skull',_soul_skull(True),space='unit',motion='wave'),
                        layer('chorus_skull_soul_flame',fire,space='unit',motion='coil')],
            impact=[layer('chorus_bounce_soul_fire_crown',
                          Mesh('#88D6FF','energy').glyph('skull',scale=.32).ring(.42,width=.03,axis='z'),
                          space='unit',motion='pulse'),
                    layer('chorus_electric_blue_bone_fragments',Mesh('#93CAF7').debris(10,.46,.13,size=.07),space='unit',motion='shatter'),
                    layer('chorus_confirmed_hit_local_chain_sparks',_jagged_link('#C1EFFF',3),space='unit',motion='flicker',
                          scale=(.7,.7,.4))])
    if skill == 'brand':
        ribbons=Mesh('#BE6EC8','energy')
        for side in (-1,1):
            ribbons.tube([(0,0,1),(side*.3,.18,.5),(side*.24,-.05,-.1),(side*.12,.08,-.65),(0,0,-1)],.045)
        rose=Mesh('#513451').glyph('heart',scale=.38,color='#7B4689')
        rose.shard(0,.24,0,.35,.35,.14,'#825893').line([(0,-.32,0),(0,-.65,0)],.025,color='#5D7B50')
        return _scene('wither',['inward_magenta_soul_ribbons','wither_rose_heart_mark','low_health_soul_drain','spellvamp'],
            windup=[layer('wither_soul_drain_heart',Mesh('#BC6DCF','energy').glyph('heart',center=(0,1.15,0),scale=.32),
                          space='actor',motion='pulse')],
            cast=[layer('wither_soul_ribbons_inward',ribbons,space='link',motion='recoil'),
                  layer('wither_drain_inward_helix',Mesh('#C176D2','energy').helix(.2,.8,1.5,axis='z',width=.02),
                        space='link',motion='coil',alpha=.45)],
            impact=[layer('wither_rose_heart_corrosion',rose,space='unit',motion='fall'),
                    layer('wither_soul_recovered_cubes',_spark_cloud('#D291DA',10,.46,.55),space='unit',motion='rise')])
    if skill == 'ward':
        bones=Mesh('#B3B0C0')
        for i in range(8):
            a=math.tau*i/8
            bones.box(math.cos(a)*.84,.9,math.sin(a)*.84,.15,.65,.1,
                      rotation=(0,-math.degrees(a),i%2*20-10))
        runes=Mesh('#A6DFFF','rune')
        for x in (-.55,0,.55):
            runes.glyph('rune',center=(x,1.15,.82),scale=.22,width=.025)
        return _scene('wither',['gray_purple_bone_shield','blue_white_spell_block_runes','gold_white_spell_prism','spellvamp'],
            windup=[layer('wither_ward_bone_invocation',_ground_symbol('bone',scale=.52,color='#ABBCE1'),space='actor',motion='spin')],
            cast=[layer('wither_gray_violet_bone_shell',_faceted_shell('#B1A1C7',.94,1,.33),space='actor',motion='grow'),
                  layer('wither_ward_bone_planks',bones,space='actor',motion='rise'),
                  layer('wither_blue_block_runes',runes,space='actor',motion='pulse'),
                  layer('wither_single_spell_prism',Mesh('#FFF1C2','glass',.65).glyph('crystal',center=(0,1.4,.98),scale=.38),
                        space='actor',motion='spin',speed=.5)],
            field=[layer('wither_ward_blue_rune_surface',runes,space='actor',motion='pulse',speed=.45)],
            impact=[layer('wither_ward_blue_rune_break',runes,space='unit',motion='shatter',offset=(0,-.8,-.5),scale=(.6,.6,.6)),
                    layer('wither_spell_block_gold_white',Mesh('#FFF1C2','energy').debris(8,.46,.1,size=.075),space='unit',motion='shatter')])
    if skill == 'chorus_break':
        burst=Mesh('#B4DDF2')
        for i in range(16):
            a=math.tau*i/16
            burst.box(math.cos(a)*.78,.25+(i%3)*.16,math.sin(a)*.78,.09,.4,.075,
                      '#8B5FB6' if i%2 else '#C4E5F7',rotation=(20,math.degrees(a),45))
        return _scene('wither',['violet_ice_blue_bone_burst','chorus_ending_shock','weaken'],
            windup=[layer('wither_chorus_cracked_crown',Mesh('#8F68BF','energy').glyph('crown',center=(0,1.5,0),scale=.4),
                          space='actor',motion='recoil')],
            cast=[layer('wither_last_note_bone_burst',burst,space='field',motion='shatter'),
                  layer('wither_last_note_violet_ice_ring',_circle('#AE89D8').ring(.74,y=.22,width=.035,color='#BDEBFF'),
                        space='field',motion='ripple')],
            field=[layer('chorus_break_fading_ash',Mesh('#5A4766','smoke',.2).debris(16,.85,.18,size=.05),space='field',motion='rise')],
            impact=[layer('wither_terminal_bone_contact',burst,space='unit',motion='shatter',scale=(.55,.55,.55))])
    if skill == 'storm':
        runes=_circle('#88C8E9').ring(.73,y=.03,width=.021,color='#A58DC6').ring(.42,y=.03,width=.018,color='#94C9E5')
        for i in range(8):
            a=math.tau*i/8
            runes.extend(_ground_symbol('rune',math.cos(a)*.86,math.sin(a)*.86,.12,'#B2A0D4'))
        pillars=Mesh('#80C8F4','energy')
        for i in range(3):
            a=math.tau*i/3
            x,z=math.cos(a)*.75,math.sin(a)*.75
            pillars.helix(.12,1.55,1.8,center=(x,.83,z),width=.045,segments=27)
            pillars.box(x,.55,z,.17,.9,.17,'#A6DCFF','glass',.22)
            pillars.spike(x,1.2,z,.85,.22,'#89CFFE','energy',.55)
        return _scene('wither',['concentric_undead_runes','three_soul_fire_pillars','dark_ash','wither_chorus_050','summon_portals'],
            windup=[layer('wither_song_concentric_runes',runes,space='actor',motion='spin',speed=.35),
                    layer('wither_song_three_notes',Mesh('#B2CFF1','energy').glyph('sound',center=(0,1.3,0),scale=.43),
                          space='actor',motion='pulse')],
            cast=[layer('wither_three_soul_fire_columns',pillars,space='actor',motion='rise'),
                  layer('wither_song_undead_rune_rings',runes,space='actor',motion='ripple'),
                  layer('wither_song_black_ash',Mesh('#484251','smoke',.5).debris(18,.9,.1,size=.055),space='actor',motion='rise')],
            field=[layer('wither_chorus_three_soul_pillars',pillars,space='actor',motion='flicker',speed=.65),
                   layer('wither_chorus_concentric_undead_runes',runes,space='actor',motion='spin',speed=.25),
                   layer('wither_chorus_dark_carbon_ash',Mesh('#514858','smoke',.4).debris(12,.85,.18,size=.05),space='actor',motion='rise')],
            impact=[layer('wither_song_soul_bone_particles',Mesh('#9CCFEE').debris(10,.5,.15,size=.075),space='unit',motion='shatter'),
                    layer('wither_chorus_soul_portal',_ground_symbol('skull',scale=.48,color='#9F85C8'),space='unit',motion='grow')])
    raise KeyError(('wither',skill))


def _elder_guardian(skill, rule):
    if skill == 'spines':
        spines=Mesh('#7FB5A5')
        for i in range(12):
            a=math.tau*i/12
            x,z=math.cos(a)*.7,math.sin(a)*.7
            spines.shard(x,.95,z,.14,.62,.14,rotation=(40,math.degrees(a),0))
            spines.spike(x*1.23,1.25,z*1.23,.34,.1,'#F59E3D','energy',rotation=(45,math.degrees(a),0))
        return _scene('elder_guardian',['orange_tipped_prismarine_spines','reactive_spine_ring','reef_spines','weaken'],
            cast=[layer('elder_prismarine_spines_extend',spines,space='actor',motion='grow'),
                  layer('elder_spine_orange_reaction_ring',_circle('#F9B456',.88,.04,y=.3),space='actor',motion='ripple')],
            impact=[layer('elder_spine_orange_thorns',Mesh('#F0AE67').spike(-.2,.12,0,.38,.085)
                          .spike(.2,.12,0,.38,.085).spike(0,.32,.08,.32,.07),space='unit',motion='shatter'),
                    layer('elder_reactive_cold_crystal',_crystal_shards('#9BD4C5',7,.35),space='unit',motion='shatter')])
    if skill == 'ray':
        core=Mesh('#FFC57D','energy').tube([(0,0,-1),(0,0,1)],.045)
        sheath=Mesh('#6EEAD6','glass',.36).tube([(0,0,-1),(0,0,1)],.13)
        reticle=Mesh('#F2C781','rune').glyph('target',scale=.55,color='#D6F4DF')
        reticle.ring(.37,width=.025,axis='z',color='#F4B963').ring(.58,width=.016,axis='z',color='#72DDCF')
        return _scene('elder_guardian',['locked_turquoise_ray_sheath','orange_gold_focused_ray_core','terminal_eye_lock_reticle','disarm'],
            windup=[layer('elder_eye_focus_charge',Mesh('#FFC781','energy').glyph('eye',center=(0,1.3,.4),scale=.38),
                          space='actor',motion='pulse')],
            warning=[layer('elder_eye_locked_target_reticle',reticle,space='target',motion='pulse'),
                     layer('elder_focus_thin_turquoise_sight',Mesh('#77DCC5','energy').line([(0,0,-1),(0,0,1)],.018),
                           space='link',alpha=.5)],
            cast=[layer('elder_ray_hot_orange_gold_core',core,space='link',motion='pulse'),
                  layer('elder_ray_turquoise_outer_sheath',sheath,space='link',motion='flicker')],
            field=[layer('elder_locked_ray_sustained_core',core,space='link',motion='pulse',speed=.8),
                   layer('elder_locked_ray_sustained_sheath',sheath,space='link',motion='wave',speed=.6),
                   layer('elder_terminal_concentric_eye_lock',reticle,space='target',motion='spin',speed=.25)],
            impact=[layer('elder_ray_disarm_eye_sparks',_spark_cloud('#EDC477',9,.44,.35),space='unit',motion='shatter'),
                    layer('elder_ray_hit_concentric_reticle',reticle,space='target',motion='grow',scale=(.55,.55,.55))])
    if skill == 'reef':
        wall=Mesh('#B6D9C9','rune',.65)
        seams=Mesh('#91F4E9','energy')
        for face in (-1,1):
            wall.line([(-.49,-.49,face*.504),(.49,-.49,face*.504),(.49,.49,face*.504),
                       (-.49,.49,face*.504),(-.49,-.49,face*.504)],.017)
            wall.box(0,0,face*.506,.17,.17,.007,'#B7FFF2','energy')
            seams.line([(-.49,0,face*.507),(.49,0,face*.507)],.014)
            seams.line([(0,-.49,face*.507),(0,.49,face*.507)],.014)
        splashes=Mesh('#87DFE7','glass',.56)
        for i in range(4):
            splashes.shard(-.39+i*.26,-.45,.59,.12,.21,.085,rotation=(15,i*15,0))
        return _scene('elder_guardian',['white_green_prismarine_brick_wall','three_by_two_actual_cover_cells','cold_lamp_seams','wave_splashes'],
            windup=[layer('elder_reef_tide_blueprint',Mesh('#96E4D6','rune').glyph('rune',center=(0,.8,.6),scale=.33),
                          space='actor',motion='rise')],
            cast=[layer('elder_actual_reef_cell_rune_edges',wall,space='terrain',terrain='prismarine',motion='pulse'),
                  layer('elder_reef_cell_cold_seam_light',seams,space='terrain',terrain='prismarine',motion='flicker'),
                  layer('elder_reef_cell_wave_splash_blocks',splashes,space='terrain',terrain='prismarine',motion='rise')],
            field=[layer('elder_actual_cover_cell_cold_seams',seams,space='terrain',terrain='prismarine',motion='pulse',speed=.5),
                   layer('elder_actual_cover_cell_foot_water',splashes,space='terrain',terrain='prismarine',motion='wave',speed=.6)],
            impact=[layer('elder_reef_prismarine_chips',Mesh('#8EC6B7').debris(12,.56,.15,size=.11),space='unit',motion='shatter'),
                    layer('elder_reef_cold_flash',_circle('#CCFFEA',.5,.035),space='unit',motion='grow')])
    if skill == 'warding_tide':
        tide=Mesh('#D3FFEF','energy').ring(1,y=.045,width=.035).ring(.72,y=.12,width=.02,color='#7EDCCB')
        locks=Mesh('#6EF0E3','rune')
        for i in range(6):
            a=math.tau*i/6
            locks.extend(_ground_symbol('lock',math.cos(a)*.8,math.sin(a)*.8,.1,'#74DDD0'))
        dual=_faceted_shell('#27323B',.86,1,.48).extend(_faceted_shell(WHITE,1.0,1,.25))
        dual.glyph('lock',center=(0,1.15,.91),scale=.25,color='#62E3DC')
        return _scene('elder_guardian',['outer_wave_white_inner_cyan_lock_black_shields','team_tide_steadfast','reef_steadfast','soft_control_cleanse'],
            windup=[layer('elder_tide_protection_charge',_ground_symbol('wave',scale=.65,color='#AEEFD9'),space='actor',motion='pulse')],
            cast=[layer('elder_white_tide_wave',tide,space='field',motion='ripple'),
                  layer('elder_ally_lock_tide_seals',locks,space='field',motion='grow'),
                  layer('elder_self_white_tide_shell',_faceted_shell(WHITE,.88,1,.3),space='actor',motion='grow')],
            field=[layer('elder_steadfast_tide_white_wave',tide,space='field',motion='ripple',speed=.5)],
            impact=[layer('elder_ally_white_black_dual_ward',dual,space='unit',motion='grow',scale=(.72,.72,.72)),
                    layer('elder_tide_cleanse_bubbles',_spark_cloud('#B6F6E4',11,.52,.8),space='unit',motion='rise')])
    if skill == 'sanctum':
        whirl=_spiral_ground('#6FCFCB',turns=2.6)
        fear=_circle('#AD88D8',.95,.025).ring(.75,y=.055,width=.018,color='#826AC1')
        healing=Mesh('#9AF4AE','glass',.52)
        for i in range(14):
            a=i*2.399963
            r=.12+.73*((i*5)%13)/12
            healing.box(math.cos(a)*r,.18+(i%5)*.22,math.sin(a)*r,.06,.065,.06,
                        '#93E9B1' if i%2 else '#CAF4A6',rotation=(0,i*11,0))
        return _scene('elder_guardian',['spiral_turquoise_vortex','inward_water_streams','purple_fear_ripples','green_healing_bubbles','fear'],
            windup=[layer('elder_deep_eye_invocation',Mesh('#8FDCD5','rune').glyph('eye',center=(0,1.2,0),scale=.4),
                          space='actor',motion='pulse')],
            warning=[layer('elder_deep_vortex_warning',_circle('#8EDBD5').extend(_ground_symbol('eye',scale=.27,color='#AECDEE')),
                           space='field',motion='pulse')],
            cast=[layer('elder_deep_vortex_opens',whirl,space='field',motion='spin',speed=.85),
                  layer('elder_deep_fear_edge',fear,space='field',motion='ripple')],
            field=[layer('elder_deep_inward_spiral_tides',whirl,space='field',motion='spin',speed=.75),
                   layer('elder_deep_purple_fear_ripples',fear,space='field',motion='ripple'),
                   layer('elder_deep_green_heal_bubbles',healing,space='field',motion='rise'),
                   layer('elder_deep_funnel_water',Mesh('#58BAAA','glass',.26).helix(.64,1.1,2,center=(0,.5,0),width=.045,segments=36),
                         space='field',motion='coil',speed=.6)],
            impact=[layer('elder_deep_heal_or_fear_tide',_circle('#87E0DA',.5,.035),space='unit',motion='ripple'),
                    layer('elder_deep_green_bubble_burst',_spark_cloud('#AEF8BD',9,.4,.5),space='unit',motion='rise')])
    if skill == 'spine_guard':
        return _scene('elder_guardian',['passive_prismarine_magic_guard','violet_crystal_shield','reef_spines'],
            cast=[layer('elder_passive_violet_reef_shell',_faceted_shell('#AA8BD9',.9,1,.32),space='actor',motion='grow'),
                  layer('elder_passive_prismarine_guard_edges',_crystal_shards('#9DD8C3',10,.84),space='actor',motion='rise')],
            impact=[layer('elder_magic_guard_prismarine_chips',_crystal_shards('#D0AFE9',8,.44),space='unit',motion='shatter')])
    raise KeyError(('elder_guardian',skill))


def _warden(skill, rule):
    if skill == 'vibration':
        radar=_circle('#55D3CA',.95,.018).ring(.65,y=.03,width=.014).ring(.35,y=.035,width=.012)
        mark=Mesh('#8DE3E0','energy').glyph('sound',scale=.36)
        return _scene('warden',['sculk_radar_ripples','stacked_tuning_fork_sound_mark','sculk_echo','quiet_footing_counterplay'],
            cast=[layer('warden_vibration_scanning_radar',radar,space='field',motion='ripple',alpha=.5)],
            field=[layer('warden_vibration_quiet_radar',radar,space='field',motion='ripple',speed=.6,alpha=.35)],
            impact=[layer('warden_vibration_sound_stack_mark',mark,space='unit',motion='pulse'),
                    layer('warden_vibration_soul_dust',_spark_cloud('#62CBCB',6,.25,.35),space='unit',motion='rise')])
    if skill == 'tap':
        fractures=_cracks('#68CFC5',9)
        return _scene('warden',['radial_sculk_ground_cracks','heavy_soul_claw_impact','silence','sculk_echo'],
            windup=[layer('warden_tap_gathering_soul',Mesh('#91E4D7','energy').glyph('sound',center=(0,.5,0),scale=.42),
                          space='actor',motion='recoil')],
            cast=[layer('warden_tap_radial_cracks',fractures,space='field',motion='grow'),
                  layer('warden_tap_low_soul_shock',_circle('#96EFDD',.94,.04,y=.1),space='field',motion='ripple'),
                  layer('warden_tap_deepslate_ejecta',Mesh('#354849').debris(15,.82,.08,size=.075),space='field',motion='shatter')],
            field=[layer('warden_tap_soul_crack_afterglow',fractures,space='field',motion='pulse',alpha=.5)],
            impact=[layer('warden_tap_silence_sound_stamp',Mesh('#9FDFD9','rune').glyph('sound',scale=.34),space='unit',motion='grow'),
                    layer('warden_tap_deepslate_chunks',Mesh('#596166').debris(9,.42,.15,size=.09),space='unit',motion='shatter')])
    if skill == 'listen':
        pool=Mesh('#182C31','glass',.44)
        for i in range(12):
            a=i*2.399963
            r=.25+.57*((i*5)%11)/10
            pool.box(math.cos(a)*r,.04,math.sin(a)*r,.3,.07,.28,
                     '#1E4247' if i%2 else '#22353C',rotation=(0,i*19,0))
        radar=_circle('#72E0D5',.92,.019).ring(.6,y=.045,width=.015).ring(.28,y=.04,width=.018)
        shield=Mesh('#77E1D4','glass',.4)
        for i in range(7):
            a=math.radians(-60+i*20)
            shield.box(math.sin(a)*.82,1.05,math.cos(a)*.82,.23,.95,.075,rotation=(0,math.degrees(a),0))
            shield.ring(.18,width=.024,axis='z',segments=6,center=(math.sin(a)*.83,1.05,math.cos(a)*.83))
        return _scene('warden',['black_blue_sculk_pool','cyan_radar_ripples','translucent_cyan_hexagonal_projectile_wall','blind','sculk_echo'],
            windup=[layer('warden_listen_sound_invocation',Mesh('#68D4CB','energy').glyph('sound',center=(0,1.1,0),scale=.34),
                          space='actor',motion='pulse')],
            cast=[layer('warden_listen_sculk_pool_opens',pool,space='field',motion='grow'),
                  layer('warden_listen_self_hex_barrier',shield,space='actor',motion='grow')],
            field=[layer('warden_listen_black_blue_sculk',pool,space='field',motion='pulse',speed=.45),
                   layer('warden_listen_cyan_radar_ripples',radar,space='field',motion='ripple'),
                   layer('warden_listen_sculk_vein_cracks',_cracks('#4EB7B4',7,.85),space='field',motion='flicker',alpha=.55)],
            impact=[layer('warden_listen_sound_stamp',Mesh('#67D1CC','energy').glyph('sound',scale=.32),space='unit',motion='pulse'),
                    layer('warden_listen_soul_echo_specks',_spark_cloud('#A7DDD4',8,.35,.4),space='unit',motion='rise')])
    if skill == 'pursue':
        link=_jagged_link('#7AEBDE',3)
        ticks=Mesh('#CCFFEF','energy')
        for i in range(9):
            z=-.85+i*.21
            h=.1+.07*(i%3)
            ticks.line([(-h,0,z),(h,0,z)],.022)
            ticks.line([(0,-h,z),(0,h,z)],.014)
        return _scene('warden',['jagged_graduated_sound_tether','echo_scale_ticks','inward_sound_pull','sculk_echo','fear'],
            windup=[layer('warden_echo_hunt_tuning_fork',Mesh('#7DDFD4','energy').glyph('sound',center=(0,1.15,.3),scale=.3),
                          space='actor',motion='pulse')],
            cast=[layer('warden_jagged_echo_tether',link,space='link',motion='recoil'),
                  layer('warden_tether_graduated_sound_ticks',ticks,space='link',motion='wave')],
            field=[layer('warden_echo_tether_short_hold',link,space='link',motion='pulse')],
            impact=[layer('warden_echo_target_pull_ring',Mesh('#85EBE5','energy').ring(.45,width=.034,axis='z'),
                          space='unit',motion='recoil'),
                    layer('warden_echo_target_sound_bars',Mesh('#BDFFE9','rune').glyph('sound',scale=.33),space='unit',motion='grow')])
    if skill == 'sonic':
        rings=Mesh('#66DFD6','energy')
        for i in range(9):
            z=-.95+i*.235
            r=.22+.073*i
            rings.ring(r,width=.023+i*.002,axis='z',segments=12,center=(0,0,z),color='#BCFFF1' if i%3==0 else '#72DCD0')
        wave=Mesh('#A4F8DE','energy')
        pts=[((.12 if i%2 else -.12),.08*math.sin(i*1.8),-1+i/8*2) for i in range(9)]
        wave.line(pts,.026).line([(x,-y,z) for x,y,z in pts],.018,color='#4DA79F')
        warning=Mesh('#4CAAA2','rune').line([(-1,.025,-1),(1,.025,-1),(1,.025,1),(-1,.025,1),(-1,.025,-1)],.02)
        return _scene('warden',['progressively_enlarging_3d_sound_rings','12_block_sonic_line','deepslate_dust','soul_waveform','true_damage','fear'],
            windup=[layer('warden_chest_soul_charge',Mesh('#9CF1DE','energy').ring(.38,width=.055,axis='z',center=(0,1.2,.3))
                          .glyph('sound',center=(0,1.2,.3),scale=.44),space='actor',motion='pulse'),
                    layer('warden_sonic_inward_sound',Mesh('#6FD9CF','energy').helix(.32,.5,1.7,center=(0,1.2,.3),axis='z',width=.018),
                          space='actor',motion='coil')],
            warning=[layer('warden_sonic_12m_lane_warning',warning,space='field',offset=_floor(rule),motion='pulse'),
                     layer('warden_sonic_faint_sound_direction',wave,space='field',alpha=.25)],
            cast=[layer('warden_sonic_nine_enlarging_rings',rings,space='field',motion='wave',speed=1.6),
                  layer('warden_sonic_soul_waveform',wave,space='field',motion='flicker'),
                  layer('warden_sonic_slate_ground_dust',Mesh('#4D5E62','smoke',.4).debris(18,.9,.12,size=.055),
                        space='field',offset=_floor(rule),motion='shatter')],
            field=[layer('warden_sonic_through_rock_ring_train',rings,space='field',motion='wave',speed=1.5),
                   layer('warden_sonic_soul_current',wave,space='field',motion='flicker')],
            impact=[layer('warden_true_damage_sound_ring',Mesh('#B9FFF1','energy').ring(.65,width=.04,axis='z')
                          .ring(.38,width=.025,axis='z'),space='unit',motion='grow'),
                    layer('warden_sonic_deepslate_powder',Mesh('#708284').debris(12,.52,.1,size=.055),space='unit',motion='shatter')])
    raise KeyError(('warden',skill))


def _cone_outline(angle, color, inner=0):
    points=[(math.sin(math.radians(-angle/2+angle*i/24)),.035,
             math.cos(math.radians(-angle/2+angle*i/24))) for i in range(25)]
    mesh=Mesh(color,'rune').line([(0,.035,0),*points,(0,.035,0)],.025)
    if inner:
        mesh.line([(x*inner,y,z*inner) for x,y,z in points],.015)
    return mesh


def _bee(skill, rule):
    if skill == 'nectar':
        return _scene('bee',['golden_honey_haste_ring','pollen_updraft','support_resource_recovery','haste'],
            cast=[layer('bee_nectar_golden_haste_ring',_circle(GOLD,.72).extend(_ground_symbol('leaf',scale=.28,color='#C9E792')),
                        space='actor',motion='spin',speed=.7),
                  layer('bee_nectar_pollen_sparks',_spark_cloud('#FCE8A0',12,.6,.8),space='actor',motion='rise')],
            impact=[layer('bee_support_nectar_bloom',_plus(0,.2,0,'#BCECAD',.075),space='unit',motion='grow'),
                    layer('bee_nectar_honey_sparks',_spark_cloud(GOLD,7,.3,.45),space='unit',motion='rise')])
    if skill == 'dust':
        pollen=Mesh('#F5D96F','smoke',.42)
        for i in range(10):
            a=i*2.399963
            r=.1+.67*((i*5)%9)/8
            pollen.box(math.cos(a)*r,.18+(i%3)*.19,math.sin(a)*r,.24,.18,.24,
                       '#EFD17A' if i%2 else '#FCEAAF',rotation=(0,i*27,0),alpha=.4-(i%3)*.045)
        return _scene('bee',['fluffy_gold_voxel_pollen_cloud','ally_green_heal_sparks','enemy_pollen_slow','renewal'],
            windup=[layer('bee_pollen_handful',_spark_cloud('#FDEAA8',8,.26,.32),space='actor',offset=(0,1,.4),motion='pulse')],
            warning=[layer('bee_pollen_warning_honey_disc',_circle('#DDBE68').extend(_ground_symbol('leaf',scale=.27,color='#D7DB91')),
                           space='field',motion='pulse')],
            cast=[layer('bee_golden_pollen_cloud_release',pollen,space='field',motion='billow'),
                  layer('bee_pollen_glitter',_spark_cloud('#FFE69F',19,.85,.75),space='field',motion='rise')],
            field=[layer('bee_soft_pollen_haze',pollen,space='field',motion='billow',speed=.6)],
            impact=[layer('bee_pollen_heal_green_gold_sparks',_spark_cloud('#DAEA9E',10,.42,.5),space='unit',motion='rise'),
                    layer('bee_pollen_leaf_stamp',Mesh('#CEDE8B','rune').glyph('leaf',scale=.28),space='unit',motion='grow')])
    if skill == 'wingbeat':
        wind=Mesh('#FFF4C3','energy')
        for side in (-1,1):
            wind.tube([(side*.15,.25,.25),(side*.54,.55,-.3),(side*.9,.25,-.85),(side*1.12,.1,-1.3)],.04)
            wind.line([(side*.2,.22,.2),(side*.58,.43,-.3),(side*.93,.14,-1.0)],.018,color='#EDD281')
        return _scene('bee',['paired_gold_white_wind_ribbons','pollen_wing_particles','honeycomb_ally_shield'],
            windup=[layer('bee_wingbeat_gold_wings_charge',Mesh(GOLD,'energy').arc(.58,0,160,y=.7,axis='z',width=.025),
                          space='actor',motion='pulse')],
            warning=[layer('bee_wingbeat_support_warning',_circle('#EDD99A'),space='field',motion='pulse')],
            cast=[layer('bee_two_gold_white_wind_trails',wind,space='actor',motion='recoil'),
                  layer('bee_wingbeat_honey_shield',_honeycomb('#FDECC4'),space='actor',motion='grow'),
                  layer('bee_wingbeat_gold_pollen_dust',_spark_cloud(GOLD,14,.8,.6),space='field',motion='rise')],
            field=[layer('bee_wingbeat_ally_shield_wave',_circle('#FFE5A0'),space='field',motion='ripple')],
            impact=[layer('bee_ally_honeycomb_protection',_honeycomb('#FFF0CD',.5,7),space='unit',motion='grow',scale=(.65,.65,.65)),
                    layer('bee_ally_white_pollen_sparks',_spark_cloud('#F6F0BA',9,.4,.6),space='unit',motion='rise')])
    if skill == 'flower':
        flowers=Mesh('#4C8E46')
        leaves=Mesh('#669944')
        for i in range(13):
            a=i*2.399963
            r=.12+.72*((i*5)%13)/12
            x,z=math.cos(a)*r,math.sin(a)*r
            h=.22+.1*(i%3)
            color=('#D65252','#F4DB58','#6FAADE')[i%3]
            flowers.box(x,h/2,z,.018,h,.018)
            for px,pz in ((-.035,0),(.035,0),(0,-.035),(0,.035)):
                flowers.box(x+px,h,z+pz,.039,.045,.039,color)
            flowers.box(x,h+.013,z,.03,.03,.03,'#F2D685' if i%3!=1 else '#D59C34')
            leaves.box(x+.018,h*.44,z,.046,.018,.018,rotation=(0,i*23,18))
        pluses=Mesh()
        for i in range(7):
            a=math.tau*i/7
            pluses.extend(_plus(math.cos(a)*.56,.38+(i%3)*.22,math.sin(a)*.56,
                               '#D8E995' if i%2 else '#A4EA9D',.022))
        honey=_circle('#DFBC5A').ring(.78,y=.03,width=.012,color='#C3D796')
        return _scene('bee',['red_poppy_yellow_dandelion_blue_orchid_meadow','honey_gold_garden_ring','green_gold_healing_plus_signs','renewal','linear_falloff_aura'],
            windup=[layer('bee_flower_seed_glyph',_ground_symbol('leaf',scale=.5,color='#B9D980'),space='actor',motion='pulse')],
            cast=[layer('bee_flower_honey_boundary',honey,space='field',motion='ripple'),
                  layer('bee_flower_garden_grows',flowers,space='field',motion='rise'),
                  layer('bee_flower_green_leaves',leaves,space='field',motion='flutter')],
            field=[layer('bee_honey_ring_support_boundary',honey,space='field',motion='pulse',speed=.4),
                   layer('bee_green_gold_healing_pluses',pluses,space='field',motion='rise'),
                   layer('bee_poppy_dandelion_orchid_garden',flowers,space='field',motion='flutter',speed=.25),
                   layer('bee_garden_leaf_breeze',leaves,space='field',motion='flutter',speed=.45),
                   layer('bee_garden_pollen_specks',_spark_cloud('#EFD89A',16,.88,.7),space='field',motion='rise',alpha=.5)],
            impact=[layer('bee_garden_renewal_plus',_plus(0,.2,0,'#ACE89D',.055),space='unit',motion='grow'),
                    layer('bee_garden_honey_petals',_spark_cloud('#F2DB88',8,.38,.45),space='unit',motion='flutter')])
    if skill == 'sting':
        needles=Mesh('#292C28')
        glints=Mesh('#F5D565','energy')
        for i in range(9):
            a=math.radians(-35+i*8.75)
            r=.45+.13*(i%3)
            x,z=math.sin(a)*r,math.cos(a)*r
            needles.spike(x,.12,z,.72,.022,rotation=(90,math.degrees(a),0))
            glints.line([(x,.1,z),(math.sin(a)*.98,.1,math.cos(a)*.98)],.018)
        droplets=Mesh('#77D970','glass',.62)
        for i in range(10):
            a=math.radians(-32+i*7)
            droplets.shard(math.sin(a)*.73,.2+(i%3)*.12,math.cos(a)*.73,.026,.16,.026,
                           rotation=(12,i*23,0))
        wave=Mesh('#F5E7BB','energy').ring(1,y=.1,width=.035,segments=36)
        for i in range(9):
            a=math.tau*i/9
            wave.ring(.15,width=.02,axis='y',segments=6,center=(math.cos(a)*.86,.05,math.sin(a)*.86))
        return _scene('bee',['black_gold_needle_cone','green_poison_droplets','five_block_honeycomb_team_protection_ripple','poison','grievous','bee_spent'],
            windup=[layer('bee_sting_black_gold_needle_charge',Mesh('#E6C864','energy').glyph('fang',center=(0,1,.5),scale=.4),
                          space='actor',motion='pulse')],
            warning=[layer('bee_sting_70_degree_warning',_cone_outline(70,'#E4CB7A'),space='field',offset=_floor(rule),motion='pulse')],
            cast=[layer('bee_sting_black_fanged_needle_cone',needles,space='field',motion='grow'),
                  layer('bee_sting_gold_edge_glints',glints,space='field',motion='sweep'),
                  layer('bee_sting_emerald_poison_splash',droplets,space='field',motion='shatter'),
                  layer('bee_nest_guard_5m_honeycomb_wave',wave,space='actor',motion='ripple',scale=(5,1,5)),
                  layer('bee_nest_guard_white_honeycomb',_honeycomb('#FFF0CB'),space='actor',motion='grow')],
            field=[layer('bee_sting_gold_front_fade',glints,space='field',motion='flicker')],
            impact=[layer('bee_sting_poison_drops',Mesh('#8DDB71','energy').debris(9,.42,.1,size=.065),space='unit',motion='shatter'),
                    layer('bee_sting_grievous_fang_stamp',Mesh('#D48865','rune').glyph('fang',scale=.32),space='unit',motion='grow')])
    if skill == 'nectar_return':
        return _scene('bee',['kill_nectar_recovery','white_gold_honeycomb_guard','honey_resource_refund'],
            cast=[layer('bee_nectar_return_honey_shield',_honeycomb('#FFF0C6'),space='actor',motion='grow'),
                  layer('bee_nectar_return_gold_ring',_circle(GOLD,.7),space='actor',motion='ripple')],
            impact=[layer('bee_nectar_return_gold_bloom',_spark_cloud('#F1D486',12,.5,.55),space='unit',motion='rise')])
    raise KeyError(('bee',skill))


def _blaze(skill, rule):
    if skill == 'cage':
        steam=Mesh('#F4E8D8','smoke',.52)
        for i in range(12):
            a=math.tau*i/12
            steam.box(math.cos(a)*.62,.4+(i%4)*.28,math.sin(a)*.62,.22,.3,.22,
                      '#FFEED1' if i%2 else '#EFB1A6',rotation=(0,i*25,0))
        return _scene('blaze',['red_white_overheat_steam_emblem','forced_heat_vent','self_true_damage'],
            cast=[layer('blaze_overheat_red_white_rupture',Mesh('#FC7465','energy').glyph('flame',center=(0,1.4,0),scale=.54)
                        .ring(.57,width=.04,axis='z',center=(0,1.4,0),color='#FFEAE0'),space='actor',motion='shatter'),
                  layer('blaze_overheat_vent_steam_blocks',steam,space='actor',motion='rise'),
                  layer('blaze_overheat_red_floor_flash',_circle('#ED8274',.92,.04),space='actor',motion='ripple')],
            impact=[layer('blaze_self_overheat_white_sparks',_spark_cloud('#FFDFD4',13,.52,.7),space='unit',motion='shatter'),
                    layer('blaze_self_overheat_red_flame',Mesh('#F67A68','rune').glyph('flame',scale=.3),space='unit',motion='grow')])
    if skill == 'salvo':
        waves=[]
        for index,z in enumerate((-.72,0,.72)):
            wave=Mesh('#F5A12E','energy')
            points=[]
            for i in range(11):
                x=-.9+i*.18
                y=.15+math.sin(i/10*math.pi)*(.6+index*.1)
                points.append((x,y,z))
                wave.shard(x,y*.55,z,.1,y,.085,'#FBCB58' if i%2 else '#E57D25',rotation=(0,0,(i-5)*7))
            wave.tube(points,.032,'#FFF0A9')
            wave.line([(x,y*.45,z-.08) for x,y,_ in points],.035,color='#F7B133')
            waves.append(wave)
        floor=Mesh('#3F352B').box(0,.025,0,1.85,.035,2)
        seams=Mesh('#DB7228','energy').line([(-.5,.046,-1),(-.2,.046,-.4),(-.35,.046,.2),(0,.046,1)],.026)
        return _scene('blaze',['three_staggered_orange_yellow_fire_waves','nine_block_charred_lane','hot_floor_seams','ignite'],
            windup=[layer('blaze_three_wave_charge',Mesh('#FCD368','energy').glyph('flame',center=(0,1.35,.4),scale=.35),
                          space='actor',motion='pulse')],
            warning=[layer('blaze_charred_fire_lane_warning',Mesh('#D8A752','rune').line([(-1,.035,-1),(1,.035,-1),(1,.035,1),(-1,.035,1),(-1,.035,-1)],.025),
                           space='field',offset=_floor(rule),motion='pulse')],
            cast=[layer('blaze_fire_wave_first',waves[0],space='field',motion='wave',delay=0,duration=.5),
                  layer('blaze_fire_wave_second',waves[1],space='field',motion='wave',delay=.22,duration=.55),
                  layer('blaze_fire_wave_third',waves[2],space='field',motion='wave',delay=.44,duration=.56)],
            field=[layer('blaze_staggered_first_wave',waves[0],space='field',motion='wave',speed=1.6),
                   layer('blaze_staggered_second_wave',waves[1],space='field',motion='wave',speed=1.35,delay=.12),
                   layer('blaze_staggered_third_wave',waves[2],space='field',motion='wave',speed=1.1,delay=.24),
                   layer('blaze_three_wave_charred_floor',floor,space='field',offset=_floor(rule),alpha=.24),
                   layer('blaze_three_wave_hot_seams',seams,space='field',offset=_floor(rule),motion='flicker'),
                   layer('blaze_fire_lane_embers',_spark_cloud('#F6B642',15,.85,.4),space='field',offset=_floor(rule),motion='rise')],
            impact=[layer('blaze_fire_wave_hot_embers',_spark_cloud('#FFD984',12,.44,.48),space='unit',motion='shatter'),
                    layer('blaze_ignite_flame_stamp',Mesh('#F4AA43','rune').glyph('flame',scale=.32),space='unit',motion='grow')])
    if skill == 'updraft':
        spiral=Mesh('#F3AE43','energy').helix(.5,1.55,2.2,center=(0,.8,0),width=.042,segments=40)
        steam=Mesh('#A8DFEB','smoke',.4)
        for i in range(10):
            a=math.tau*i/10
            r=.58+.08*(i%3)
            steam.box(math.cos(a)*r,1.15+(i%4)*.25,math.sin(a)*r,.17,.24,.17,
                      '#DAF5F7' if i%2 else '#9ACFD8',rotation=(0,i*23,0))
        return _scene('blaze',['rising_orange_heat_helix','pale_blue_cooling_steam','active_heat_vent','white_thin_guard'],
            windup=[layer('blaze_thermal_lift_ground_charge',_circle('#F6B456',.6,.035),space='actor',motion='pulse')],
            cast=[layer('blaze_orange_updraft_helix',spiral,space='actor',motion='coil'),
                  layer('blaze_cooling_blue_steam_release',steam,space='actor',motion='rise'),
                  layer('blaze_lift_white_guard',_faceted_shell('#F1F0D7',.7,1,.22),space='actor',motion='grow')],
            field=[layer('blaze_thermal_helix_afterglow',spiral,space='actor',motion='rise',alpha=.35)],
            impact=[layer('blaze_cooling_steam_burst',_spark_cloud('#C5E7EA',10,.5,.5),space='unit',motion='rise'),
                    layer('blaze_heat_vent_ring',_circle('#BCE0E4',.5,.025),space='unit',motion='ripple')])
    if skill == 'stoke':
        rods=Mesh('#F5B844')
        for i in range(4):
            a=math.tau*i/4
            x,z=math.cos(a)*.64,math.sin(a)*.64
            rods.box(x,1.02,z,.13,1.06,.13,rotation=(i%2*16-8,-math.degrees(a),12 if i%2 else -12))
            rods.box(x,1.02,z,.15,.18,.15,'#FFF0A1','energy')
            rods.box(x,1.55,z,.15,.1,.15,'#DB7E2C')
        return _scene('blaze',['purple_hollow_magic_sphere','four_orange_floating_rods','blaze_rods','soft_control_cleanse'],
            windup=[layer('blaze_rod_return_charge',rods,space='actor',motion='recoil',scale=(1.25,1,1.25))],
            cast=[layer('blaze_four_guard_rods_orbit',rods,space='actor',motion='orbit',speed=.75),
                  layer('blaze_hollow_violet_magic_shield',_faceted_shell('#A075DF',.94,1.05,.35),space='actor',motion='grow'),
                  layer('blaze_rod_gold_latch_sparks',_spark_cloud('#F5D77F',11,.8,1),space='actor',motion='shatter')],
            field=[layer('blaze_four_orange_rod_guard',rods,space='actor',motion='orbit',speed=.45),
                   layer('blaze_rod_purple_hollow_shell',_faceted_shell('#AA85E6',.94,1.05,.24),space='actor',motion='pulse',speed=.4)],
            impact=[layer('blaze_magic_guard_violet_spark',_crystal_shards('#B897E5',8,.45),space='unit',motion='shatter'),
                    layer('blaze_rod_white_hot_contact',_spark_cloud('#FADFA6',7,.3,.35),space='unit',motion='flicker')])
    if skill == 'furnace':
        flames=Mesh('#ED912A','energy')
        white_core=Mesh('#FFF1BD','energy')
        char=Mesh('#423124')
        hot_seams=Mesh('#F7A131','energy')
        for row,r in enumerate((.24,.48,.71,.94)):
            for i in range(7):
                a=math.radians(-37.5+i*12.5)
                x,z=math.sin(a)*r,math.cos(a)*r
                h=.4+row*.18+(i%2)*.22
                flames.shard(x,h*.45,z,.035,h,.045,'#FFCD61' if row<2 else '#E7812C',
                             rotation=(-18,math.degrees(a),i%3*8-8))
                char.box(x,.025,z,.06,.025,.08,rotation=(0,math.degrees(a),0))
                if row<3:
                    white_core.tube([(x,.1,z),(x*.94,.3+h*.35,z*.97),(x*.91,h*.8,z*.9)],.016,
                                    '#FFF2C6' if row<2 else '#FED176')
        for side in (-1,1):
            a=math.radians(side*37.5)
            hot_seams.line([(0,.04,0),(math.sin(a)*.32,.04,math.cos(a)*.32),
                            (math.sin(a)*.6,.04,math.cos(a)*.6),(math.sin(a),.04,math.cos(a))],.022)
        return _scene('blaze',['white_hot_to_orange_nine_block_75_degree_fire_fan','scorched_brick_floor','molten_boundary_seams','blaze_core','ignite_mr_break'],
            windup=[layer('blaze_chest_furnace_white_hot_core',Mesh('#FFF2C1','energy').sphere(.24,(0,1.25,.3),segments=8,rings=4)
                          .ring(.36,width=.03,axis='z',center=(0,1.25,.3),color='#F6C36A'),space='actor',motion='pulse'),
                    layer('blaze_chest_furnace_gold_charge',_spark_cloud('#F6B557',12,.45,1),space='actor',motion='rise')],
            warning=[layer('blaze_75_degree_fire_fan_warning',_cone_outline(75,'#ECB563',.55),space='field',offset=_floor(rule),motion='pulse')],
            cast=[layer('blaze_furnace_white_hot_inner_flames',white_core,space='field',motion='flicker'),
                  layer('blaze_furnace_orange_fire_fan',flames,space='field',motion='billow'),
                  layer('blaze_furnace_boundary_magma',hot_seams,space='field',offset=_floor(rule),motion='grow')],
            field=[layer('blaze_furnace_hot_edge_fissures',hot_seams,space='field',offset=_floor(rule),motion='flicker'),
                   layer('blaze_sustained_white_hot_fire_fan',white_core,space='field',motion='flicker',speed=1.3),
                   layer('blaze_sustained_molten_orange_fan',flames,space='field',motion='billow',speed=.85),
                   layer('blaze_furnace_scorched_bricks',char,space='field',offset=_floor(rule),alpha=.34),
                   layer('blaze_furnace_sooty_embers',_spark_cloud('#EAA545',16,.78,.55),space='field',offset=_floor(rule),motion='rise',alpha=.6)],
            impact=[layer('blaze_furnace_orange_ember_contact',_spark_cloud('#F7D392',14,.52,.5),space='unit',motion='shatter'),
                    layer('blaze_furnace_white_burn_mark',Mesh('#FFDA8D','rune').glyph('flame',scale=.38),space='unit',motion='grow')])
    if skill == 'heat_indicator_v6':
        gold=_circle('#F2C350',.75).extend(_ground_symbol('flame',scale=.35,color='#E6AA3B'))
        return _scene('blaze',['gold_heat_sweet_spot_rune','fifty_to_eighty_nine_heat','blaze_hot_v6'],
            cast=[layer('blaze_gold_hot_zone_floor_rune',gold,space='actor',motion='pulse'),
                  layer('blaze_hot_zone_gold_embers',_spark_cloud('#F7D476',10,.56,.7),space='actor',motion='rise')],
            field=[layer('blaze_hot_sweet_spot_gold_ring',gold,space='actor',motion='spin',speed=.35)],
            impact=[layer('blaze_hot_zone_bonus_flame',Mesh('#FBD979','energy').glyph('flame',scale=.24),space='unit',motion='grow')])
    raise KeyError(('blaze',skill))


def _cave_spider(skill, rule):
    if skill == 'poison':
        return _scene('cave_spider',['emerald_poison_droplet','four_poison_stack_counter','break_passive','grievous','poison'],
            cast=[layer('cave_spider_venom_fang_glint',Mesh('#77C580','energy').glyph('fang',center=(0,.8,.45),scale=.28),
                        space='actor',motion='sweep')],
            impact=[layer('cave_spider_poison_contact_drop',Mesh('#86DF78','glass',.65).shard(0,.08,0,.12,.3,.12),
                          space='unit',motion='fall'),
                    layer('cave_spider_poison_contact_spark',_spark_cloud('#61BA71',8,.32,.3),space='unit',motion='shatter')])
    if skill == 'pinch':
        fangs=Mesh('#9FE98B','energy')
        for side in (-1,1):
            fangs.shard(side*.28,.14,0,.12,.77,.1,rotation=(0,0,side*35))
            fangs.line([(side*.5,.43,0),(side*.12,-.15,0)],.04,color='#E1FBD1')
        poison_flashes=[]
        for i in range(4):
            a=math.tau*i/4
            flash=Mesh('#9AE88A','energy').ring(.12,width=.024,axis='z',center=(math.cos(a)*.42,math.sin(a)*.42,0))
            flash.spike(math.cos(a)*.42,math.sin(a)*.42,0,.23,.06,rotation=(0,0,i*90))
            poison_flashes.append(layer(f'cave_poison_detonation_stack_{i+1}',flash,space='unit',motion='shatter',
                                        delay=i*.12,duration=.6,whenBuff='poison',minStacks=i+1,subject='target'))
        return _scene('cave_spider',['crossed_green_fangs','one_to_four_conditioned_poison_flashes','life_cost_bite','spellvamp','poison'],
            windup=[layer('cave_bite_blood_price',Mesh('#A95D6D','rune').glyph('heart',center=(0,.9,.35),scale=.25),
                          space='actor',motion='recoil')],
            cast=[layer('cave_crossed_venom_fangs',fangs,space='actor',offset=(0,.9,.55),motion='sweep'),
                  layer('cave_bite_green_venom_shock',_circle('#84CE77',.86,.03),space='field',motion='ripple')],
            impact=[layer('cave_bite_fang_cross_impact',fangs,space='unit',motion='recoil',scale=(.65,.65,.65)),
                    *poison_flashes])
    if skill == 'burrow':
        trail=Mesh('#5F9FAC','glass',.32)
        for i in range(6):
            z=-.2-i*.22
            trail.ring(.28+i*.03,width=.02,axis='z',segments=4,center=(0,.62,z))
            trail.line([(-.27,.4,z),(-.27,.85,z)],.018,color='#344B6B')
        return _scene('cave_spider',['blue_black_hollow_invulnerable_trail','cyan_voxel_tunnel_afterimages','invulnerable','haste'],
            windup=[layer('cave_burrow_dark_gap',Mesh('#233E49','glass',.45).ring(.46,width=.08,axis='z',segments=4,center=(0,.65,.28)),
                          space='actor',motion='recoil')],
            cast=[layer('cave_invulnerable_hollow_cube_trail',trail,space='actor',motion='recoil'),
                  layer('cave_blue_black_burrow_stream',Mesh('#2D415C','smoke',.35).tube([(0,.6,.2),(0,.6,-.5),(0,.35,-1.5)],.08),
                        space='actor',motion='recoil')],
            impact=[layer('cave_gap_exit_cyan_cube_ring',Mesh('#6FBDCA','energy').ring(.44,width=.03,axis='z',segments=4),
                          space='unit',motion='grow'),
                    layer('cave_gap_exit_dark_specks',Mesh('#284659').debris(8,.35,.08,size=.045),space='unit',motion='shatter')])
    if skill == 'sac':
        sac=Mesh('#7DE383','glass',.44).sphere(.28,(0,.3,0),segments=8,rings=4)
        sac.line([(-.13,.2,.13),(0,.48,.07),(.13,.2,.13)],.025,color='#CAFFAA')
        dotted_arc=Mesh('#91D6AE','rune',.58)
        for i in range(19):
            t=i/18
            dotted_arc.box(0,math.sin(math.pi*t)*.9,-1+2*t,.027,.035,.04,
                          alpha=.28+.35*t)
        drops=Mesh('#85D885','glass',.62)
        for i in range(12):
            a=math.tau*i/12
            drops.shard(math.cos(a)*.72,.2+(i%3)*.16,math.sin(a)*.72,.042,.22,.042,
                        rotation=(25,i*30,0))
        return _scene('cave_spider',['translucent_emerald_poison_sac','delayed_dotted_arc_warning','target_falling_sac','teal_poison_splash','poison'],
            windup=[layer('cave_poison_sac_charge',Mesh('#85E584','glass',.42).sphere(.19,(0,1.1,.4),segments=8,rings=4),
                          space='actor',motion='pulse')],
            warning=[layer('cave_sac_dotted_throw_arc_warning',dotted_arc,space='link',motion='still'),
                     layer('cave_sac_delayed_falling_warning',sac,space='unit',motion='fall'),
                     layer('cave_sac_green_detonation_boundary',_circle('#69BB8F').extend(_ground_symbol('fang',scale=.22,color='#89C985')),
                           space='field',motion='pulse')],
            cast=[layer('cave_sac_poison_liquid_splash',drops,space='field',motion='shatter'),
                  layer('cave_sac_teal_poison_mist',Mesh('#489273','smoke',.32).debris(13,.8,.15,size=.14),space='field',motion='billow')],
            field=[layer('cave_sac_delayed_poison_ripple',_circle('#8DE196',.88,.035),space='field',motion='ripple')],
            impact=[layer('cave_sac_two_stack_poison_drops',Mesh('#92DE81','glass',.68).shard(-.15,.1,0,.12,.28,.12)
                          .shard(.15,.1,0,.12,.28,.12),space='unit',motion='fall'),
                    layer('cave_sac_contact_venom',_spark_cloud('#79CE89',9,.4,.35),space='unit',motion='shatter')])
    if skill == 'mine':
        web=Mesh('#3D7D79','rune')
        web.ring(.95,y=.025,width=.023,segments=12).ring(.63,y=.03,width=.018,segments=12)
        web.spokes(12,.1,.95,y=.03,width=.016)
        veins=_cracks('#84DD77',9,.92,seed=3)
        bubbles=Mesh('#83D883','glass',.5)
        for i in range(12):
            a=i*2.399963
            r=.22+.58*((i*7)%11)/10
            bubbles.box(math.cos(a)*r,.14+(i%4)*.17,math.sin(a)*r,.055,.065,.055,rotation=(0,i*29,0))
        return _scene('cave_spider',['dark_teal_web_nest','bright_green_toxic_veins','pulsing_poison_ripples','rising_poison_bubbles','summon_entry_webs','poison'],
            windup=[layer('cave_nest_venom_invocation',_ground_symbol('web',scale=.5,color='#66A38C'),space='actor',motion='pulse')],
            warning=[layer('cave_nest_web_boundary_warning',web,space='field',motion='pulse'),
                     layer('cave_nest_buried_poison_veins',veins,space='field',alpha=.35)],
            cast=[layer('cave_dark_teal_web_nest_opens',web,space='field',motion='grow'),
                  layer('cave_luminous_green_toxic_veins',veins,space='field',motion='flicker'),
                  layer('cave_nest_poison_bubbles',bubbles,space='field',motion='rise')],
            field=[layer('cave_nest_dark_teal_web_matrix',web,space='field',motion='pulse',speed=.45),
                   layer('cave_nest_green_poison_veins',veins,space='field',motion='flicker',speed=.5),
                   layer('cave_nest_poison_wave_ripples',_circle('#70C57B',.86,.025),space='field',motion='ripple'),
                   layer('cave_nest_lifted_venom_bubbles',bubbles,space='field',motion='rise')],
            impact=[layer('cave_nest_four_layer_poison_contact',_spark_cloud('#95E98D',12,.46,.45),space='unit',motion='shatter'),
                    layer('cave_nest_broken_passive_mark',Mesh('#B85C94','rune').line(
                          [(-.34,.4,0),(.34,.4,0),(.3,-.1,0),(0,-.44,0),(-.3,-.1,0),(-.34,.4,0)],.03)
                          .line([(-.31,.33,.03),(.06,.12,.03),(-.12,-.08,.03),(.29,-.28,.03)],.035,color='#E77BA7'),
                          space='unit',motion='grow',
                          whenBuff='poison',minStacks=4,subject='target')])
    raise KeyError(('cave_spider',skill))


def _charged_creeper(skill, rule):
    if skill == 'fuse':
        plasma=_circle('#7CE4ED',.8,.027).ring(.68,y=.06,width=.018,color='#B7F6FF')
        for i in range(6):
            a=math.tau*i/6
            x,z=math.cos(a)*.76,math.sin(a)*.76
            plasma.line([(x,.07,z),(x*.9,.23,z*.9),(x*1.04,.4,z*1.04)],.021)
        return _scene('charged_creeper',['cyan_plasma_rage_ring','high_rage_static_arcs','white_cyan_fuse_embers','haste'],
            cast=[layer('charged_rage_plasma_floor',plasma,space='actor',motion='spin',speed=.8),
                  layer('charged_rage_electric_sparks',_spark_cloud('#AFEFFF',10,.5,.8),space='actor',motion='rise')],
            impact=[layer('charged_fuse_small_electric_contact',_spark_cloud('#D7FAFF',8,.32,.4),space='unit',motion='flicker')])
    if skill == 'spark':
        cage=Mesh('#7AE4F0','energy')
        for axis in ('x','y','z'):
            cage.ring(.8,width=.035,axis=axis,segments=12,center=(0,.45,0),color='#A9F3FA' if axis=='y' else '#64C7E2')
        for i in range(8):
            a=math.tau*i/8
            x,z=math.cos(a)*.73,math.sin(a)*.73
            cage.line([(x,.16,z),(x*.74,.44,z*.74),(x*.91,.68,z*.91)],.025,color='#E2FDFF')
        burst=Mesh('#A7F3FA','energy')
        for i in range(12):
            a=math.tau*i/12
            burst.line([(math.cos(a)*.2,.1,math.sin(a)*.2),(math.cos(a+.12)*.56,.27,math.sin(a+.12)*.56),
                        (math.cos(a)*.94,.12,math.sin(a)*.94)],.026)
        return _scene('charged_creeper',['cold_white_blue_electric_blast','branched_cyan_arcs','charge_expands_electric_cage','charged_static_v6'],
            windup=[layer('charged_spark_cyan_electric_cage',cage,space='actor',motion='pulse',scale=(.55,.65,.55)),
                    layer('charged_spark_lightning_core',Mesh('#D9FCFF','energy').glyph('lightning',center=(0,1.15,0),scale=.36),
                          space='actor',motion='flicker')],
            warning=[layer('charged_spark_electric_warning_ring',_circle('#83DCEC').ring(.82,y=.03,width=.016,color='#F0FAFF'),
                           space='field',motion='pulse')],
            cast=[layer('charged_spark_white_blue_cage_break',cage,space='field',motion='grow'),
                  layer('charged_spark_radial_branched_bolts',burst,space='field',motion='flicker'),
                  layer('charged_spark_electric_cube_sparks',_spark_cloud('#E2F9FF',18,.86,.5),space='field',motion='shatter')],
            field=[layer('charged_spark_radial_arc_aftershock',burst,space='field',motion='pulse',speed=1.2)],
            impact=[layer('charged_spark_actual_hit_chain_node',Mesh('#C1F8FF','energy').glyph('lightning',scale=.38)
                          .ring(.44,width=.033,axis='z'),space='unit',motion='flicker'),
                    layer('charged_spark_local_forked_chain_discharge',_jagged_link('#DBFCFF',3),space='unit',motion='shatter',
                          scale=(.7,.7,.42),whenBuff='charged_static_v6',subject='target')])
    if skill == 'leap':
        lance=Mesh('#6FE2F2','energy')
        path=[(0,.95,-1),(-.17,.95,-.8),(-.17,1.08,-.6),(.14,1.08,-.4),(.14,.94,-.15),
              (-.1,.94,.1),(-.1,1.04,.32),(.08,1.04,.54),(.08,.95,.77),(0,.95,1)]
        lance.tube(path,.065).line(path,.024,'#E3FBFF')
        for i in range(7):
            z=-.88+i*.29
            lance.box(-.04 if i%2 else .04,.97,z,.2,.12,.13,'#ACF2FC','energy',.63)
        lance.shard(0,.97,.96,.18,.45,.11,'#D9FBFF','energy',rotation=(90,0,0))
        trails=Mesh('#83CBEC','energy')
        for side in (-1,1):
            trails.line([(side*.25,.83,-1),(side*.36,.95,-.63),(side*.18,.78,-.2),
                         (side*.36,.9,.38),(side*.24,.8,1)],.022)
        return _scene('charged_creeper',['horizontal_stepped_cyan_lightning_lance','real_straight_piercing_dash_lane','blue_white_step_trail','charged_static_v6'],
            windup=[layer('charged_leap_lance_charge',Mesh('#BCEFFF','energy').glyph('lightning',center=(0,1.15,.4),scale=.4),
                          space='actor',motion='pulse')],
            warning=[layer('charged_leap_1_4_width_warning',Mesh('#8DDBEC','rune').line([(-1,.035,-1),(1,.035,-1),(1,.035,1),(-1,.035,1),(-1,.035,-1)],.024),
                           space='field',motion='pulse')],
            cast=[layer('charged_horizontal_stepped_lightning_lance',lance,space='field',motion='flicker'),
                  layer('charged_lance_twin_blue_wake',trails,space='field',motion='wave')],
            field=[layer('charged_leap_piercing_lance_current',lance,space='field',motion='flicker',speed=1.5),
                   layer('charged_leap_step_trails',trails,space='field',motion='wave',speed=1.2)],
            impact=[layer('charged_pierce_cracked_lightning_stamp',Mesh('#99EAF2','rune').glyph('lightning',scale=.32)
                          .line([(-.3,.2,.02),(.3,-.1,.02)],.023,color='#EDFBFF'),space='unit',motion='grow'),
                    layer('charged_pierce_lightning_chip_sparks',_spark_cloud('#B9F2F7',10,.4,.4),space='unit',motion='shatter')])
    if skill == 'defuse':
        black=_faceted_shell('#263039',.84,1,.55)
        black.glyph('lock',center=(0,1.08,.85),scale=.26,color='#68E0DE',width=.03)
        black.glyph('lightning',center=(-.5,1.08,.68),scale=.18,color='#7EE5EA',width=.025)
        outer=Mesh('#9AF3FC','glass',.48)
        for y,r in ((.38,.76),(1.05,.98),(1.72,.76)):
            outer.arc(r,-150,150,y=y,width=.037,color='#ACF8FE',segments=24)
        for i in range(7):
            a=math.radians(-60+i*20)
            outer.box(math.sin(a)*.94,1.05,math.cos(a)*.94,.25,1.1,.08,
                      rotation=(0,math.degrees(a),0),alpha=.22)
        steam=Mesh('#C0E8F4','smoke',.52)
        for i in range(9):
            steam.box((-.35 if i%2 else .35),1.35+(i//2)*.22,-.5-i*.07,.18+i*.012,.22,.19,
                      '#E8FBFF' if i%2 else '#A6CEE4',rotation=(0,i*21,0),alpha=.52-(i//2)*.07)
        return _scene('charged_creeper',['black_cyan_lock_inner_shell','bright_cyan_outer_projectile_dome','blue_white_back_vent_steam','white_shield','charged_fuse_060'],
            windup=[layer('charged_black_shield_lock_charge',Mesh('#7CEBE7','energy').glyph('lock',center=(0,1.1,.4),scale=.35),
                          space='actor',motion='pulse')],
            cast=[layer('charged_inner_black_lock_armor',black,space='actor',motion='grow'),
                  layer('charged_outer_cyan_projectile_dome',outer,space='actor',motion='grow'),
                  layer('charged_back_blue_white_vent_steam',steam,space='actor',motion='rise'),
                  layer('charged_universal_white_thin_membrane',_faceted_shell(WHITE,1.06,1,.15),space='actor',motion='pulse'),
                  layer('charged_shield_arrow_break_sparks',_spark_cloud('#CCFAFF',14,.9,1.1),space='actor',motion='shatter')],
            field=[layer('charged_defuse_black_cyan_lock_shell',black,space='actor',motion='pulse',speed=.45),
                   layer('charged_defuse_cyan_anti_arrow_shell',outer,space='actor',motion='pulse',speed=.6)],
            impact=[layer('charged_shield_white_blue_deflection',Mesh('#E2FAFF','energy').debris(13,.58,.15,size=.075),space='unit',motion='shatter'),
                    layer('charged_shield_cyan_reflection_ring',Mesh('#9BF0F5','energy').ring(.48,width=.037,axis='z'),space='unit',motion='grow')])
    if skill == 'overload':
        column=Mesh('#E3FDFF','energy')
        points=[(0,6.5,0),(-.027,5.5,.014),(.036,4.6,-.015),(.036,3.7,-.015),
                (-.024,2.8,.018),(-.024,1.9,.018),(.016,.9,-.012),(0,.08,0)]
        column.tube(points,.1,'#EAFFFF').line(points,.025,'#FFFFFF')
        for i in range(6):
            column.box(.012 if i%2 else -.012,1+i*.85,0,.08,.82,.08,'#85DCEC','glass',.32)
        side_arcs=Mesh('#8ADFF2','energy')
        for side in (-1,1):
            side_arcs.line([(side*.12,4.8,0),(side*.2,3.7,.03),(side*.12,2.6,-.025),
                            (side*.22,1.5,.025),(side*.09,.2,0)],.025)
        return _scene('charged_creeper',['vertical_white_cyan_lightning_pillar','symmetric_3d_cross_lightning_fissure','raised_rock_ejecta','conditional_inward_cyan_arrows','true_damage'],
            windup=[layer('charged_judgment_sky_lightning_charge',Mesh('#BDF9FF','energy').glyph('lightning',center=(0,2.2,0),scale=.65),
                          space='actor',motion='flicker'),
                    layer('charged_judgment_rage_core',_circle('#86E4F5',.85,.042),space='actor',motion='pulse')],
            warning=[layer('charged_judgment_symmetric_cross_warning',_cross_outline(rule,'#9AE8F3'),space='field',motion='pulse'),
                     layer('charged_judgment_electric_trench_warning',_cross_mesh('#62B8D3'),space='field',motion='flicker',alpha=.5),
                     layer('charged_judgment_high_pressure_arrow_warning',_cross_arrows('#AEF8FF'),space='field',motion='pulse',
                           whenBuff='charged_fuse_060',subject='self')],
            cast=[layer('charged_judgment_vertical_white_cyan_pillar',column,space='field',motion='flicker'),
                  layer('charged_judgment_pillar_branch_arcs',side_arcs,space='field',motion='flicker'),
                  layer('charged_judgment_white_cyan_cross_crack',_cross_mesh('#A5F4FB'),space='field',motion='grow'),
                  layer('charged_judgment_raised_black_rock',Mesh('#344653').debris(20,.82,.16,size=.08),space='field',motion='shatter'),
                  layer('charged_judgment_conditional_inward_arrows',_cross_arrows('#C3FEFF'),space='field',motion='recoil',
                        whenBuff='charged_fuse_060',subject='self')],
            field=[layer('charged_judgment_lingering_lightning_column',column,space='field',motion='flicker',speed=1.3),
                   layer('charged_judgment_lit_cross_fissures',_cross_mesh('#9BF2FA'),space='field',motion='flicker'),
                   layer('charged_judgment_high_pressure_inward_arrows',_cross_arrows('#BAFAFF'),space='field',motion='pulse',
                         whenBuff='charged_fuse_060',subject='self')],
            impact=[layer('charged_judgment_true_damage_white_burst',_spark_cloud('#EBFFFF',16,.6,.5),space='unit',motion='shatter'),
                    layer('charged_judgment_cracked_lightning_mark',Mesh('#84EAF6','rune').glyph('lightning',scale=.45)
                          .line([(-.35,.2,.03),(.33,-.05,.03)],.033,color=WHITE),space='unit',motion='grow')])
    if skill == 'anger_hit':
        return _scene('charged_creeper',['high_rage_actual_target_static_arc','charged_static_v6','cracked_cyan_lightning_mark'],
            cast=[layer('charged_static_actual_target_link',_jagged_link('#BFF8FF',2),space='link',motion='flicker'),
                  layer('charged_high_rage_plasma_echo',_circle('#80DBEA',.7),space='actor',motion='pulse')],
            field=[layer('charged_static_rage_radius',_circle('#82D9EB',.95,.018),space='field',motion='pulse',alpha=.22)],
            impact=[layer('charged_static_cracked_lightning_target',Mesh('#B8F5FF','energy').glyph('lightning',scale=.33)
                          .line([(-.29,.16,.025),(.27,-.05,.025)],.022,color=WHITE),space='unit',motion='flicker'),
                    layer('charged_static_contact_cyan_specks',_spark_cloud('#A2E9F0',8,.32,.4),space='unit',motion='shatter')])
    if skill == 'anger_hurt':
        return _scene('charged_creeper',['hurt_rage_electric_recovery','cyan_anger_arc','rising_blue_white_sparks'],
            cast=[layer('charged_hurt_rage_cyan_arc',Mesh('#9BE8F2','energy').arc(.76,0,280,y=.06,width=.035),
                        space='actor',motion='spin'),
                  layer('charged_hurt_rage_conductor_sparks',_spark_cloud('#CDF8FF',10,.58,.8),space='actor',motion='rise')],
            impact=[layer('charged_hurt_electric_contact',Mesh('#B5F3FA','energy').glyph('lightning',scale=.22),space='unit',motion='grow')])
    raise KeyError(('charged_creeper',skill))


_BUILDERS = {
    'skeleton': _skeleton,
    'zombie': _zombie,
    'creeper': _creeper,
    'ender_dragon': _ender_dragon,
    'wither': _wither,
    'elder_guardian': _elder_guardian,
    'warden': _warden,
    'bee': _bee,
    'blaze': _blaze,
    'cave_spider': _cave_spider,
    'charged_creeper': _charged_creeper,
}


def build(hero, skill, rule):
    """Reject absent IDs rather than silently borrowing another slot's visual."""
    return _BUILDERS[hero](skill, rule)
