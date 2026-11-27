"""Reference-authored skill scenes for the middle eleven v6 heroes."""

import copy
import math

from vfx_scene_primitives import Mesh, layer, scene


HEROES = {'chicken_jockey', 'drowned', 'enderman', 'ghast', 'guardian', 'iron_golem',
          'killer_rabbit', 'magma_cube', 'mutant_zombie', 'panda', 'phantom'}

REFERENCES = {
    'chicken_jockey': '12-chicken-jockey', 'drowned': '13-drowned', 'enderman': '14-enderman',
    'ghast': '15-ghast', 'guardian': '16-guardian', 'iron_golem': '17-iron-golem',
    'killer_rabbit': '18-killer-rabbit', 'magma_cube': '19-magma-cube',
    'mutant_zombie': '20-mutant-zombie', 'panda': '21-panda', 'phantom': '22-phantom',
}

SKILLS = {
    'chicken_jockey': {'frenzy', 'lunge', 'rend', 'ironhide', 'carrion'},
    'drowned': {'shoal', 'tines', 'riptide', 'shore', 'surge', 'drowned_tide_v6'},
    'enderman': {'gaze', 'ambush', 'borrow', 'hurl', 'afterimage', 'return_image', 'court', 'frenzy_step', 'rift_return'},
    'ghast': {'return_to_sender', 'tear', 'feint', 'updraft', 'salvo', 'cry_guard'},
    'guardian': {'quill', 'thread', 'flick', 'scale', 'prism'},
    'iron_golem': {'cracks', 'uppercut', 'poppy', 'repair', 'watch'},
    'killer_rabbit': {'belly', 'roll', 'nap', 'sneeze', 'grove'},
    'magma_cube': {'hearth', 'splash', 'spring', 'vent', 'caldera'},
    'mutant_zombie': {'frenzy', 'lunge', 'rend', 'ironhide', 'carrion'},
    'panda': {'belly', 'roll', 'nap', 'sneeze', 'grove', 'tai_chi_strike'},
    'phantom': {'nightfall', 'climb', 'dive', 'bank', 'flyby'},
}

WHITE = '#FFF8E6'
GOLD = '#FFD777'
RED = '#F54844'
SEA = '#42D8D1'
TEAL = '#207D82'
VIOLET = '#B54AFF'
OBSIDIAN = '#241C37'
JADE = '#63D990'
CHARCOAL = '#29282C'


def _entry(hero, skill, rule, features, *, cast, impact, windup=None, warning=None, projectile=None, field=None):
    # A preparation silhouette is derived from this skill, never a hero-wide impact chip.
    if windup is None:
        windup = []
        for original in cast[:2]:
            item = copy.deepcopy(original)
            item.update(id=skill + '_prepare_' + item['id'], space='actor', motion='pulse', alpha=.55,
                        scale=[v * .46 for v in item['scale']], offset=[0, 1.05, 0])
            windup.append(item)
    area = rule.get('area', {})
    if field is None:
        field = copy.deepcopy(cast) if area else []
    if warning is None:
        warning = []
        if area.get('delay', 0) > 0:
            for original in field[:2]:
                item = copy.deepcopy(original)
                item.update(id=skill + '_warning_' + item['id'], motion='pulse', alpha=.35)
                item['scale'][1] *= .18
                warning.append(item)
    return scene('docs/art-concepts/skill-vfx/' + REFERENCES[hero] + '-vfx.jpg',
                 [skill + ': ' + feature for feature in features], windup=windup, warning=warning,
                 cast=cast, projectile=projectile or [], field=field, impact=impact)


def _voxel_arc(radius, color, start=-125, end=125, y=0, width=.1, count=24, axis='y', center=(0, 0, 0)):
    mesh = Mesh(color)
    for i in range(count):
        angle = math.radians(start + (end - start) * i / max(1, count - 1))
        x, z = math.sin(angle) * radius, math.cos(angle) * radius
        if axis == 'z':
            mesh.box(center[0] + x, center[1] + z, center[2] + y, width, width, width * .7,
                     rotation=(0, 0, -math.degrees(angle)))
        else:
            mesh.box(center[0] + x, center[1] + y, center[2] + z, width, width * .7, width,
                     rotation=(0, math.degrees(angle), 0))
    arc_center = (center[0], center[1], center[2] + y) if axis == 'z' else (center[0], center[1] + y, center[2])
    mesh.arc(radius, start, end, width=width * .36, color=color, axis=axis, center=arc_center, alpha=.8)
    return mesh


def _ground_glyph(name, center=(0, .035, 0), scale=1, color=WHITE, width=.025):
    mesh = Mesh(color, 'rune').glyph(name, scale=scale, width=width)
    for part in mesh.parts:
        if 'points' in part:
            part['points'] = [[x + center[0], z + center[1], y + center[2]] for x, y, z in part['points']]
        if 'center' in part:
            x, y, z = part['center']
            part['center'] = [x + center[0], z + center[1], y + center[2]]
            if part.get('axis') == 'z':
                part['axis'] = 'y'
    return mesh


def _cube_frame(color=VIOLET, size=.72):
    mesh = Mesh(color, 'energy')
    for x in (-size, size):
        for y in (-size, size):
            mesh.line([(x, y, -size), (x, y, size)], .024)
    for z in (-size, size):
        for x in (-size, size):
            mesh.line([(x, -size, z), (x, size, z)], .024)
        for y in (-size, size):
            mesh.line([(-size, y, z), (size, y, z)], .024)
    return mesh


def _poppy_flower(color=RED):
    mesh = Mesh(color)
    mesh.box(0, -.2, 0, .045, .42, .04, JADE)
    for x, y in ((-.15, .09), (.15, .09), (0, .23), (0, -.04)):
        mesh.box(x, y, .025, .19, .17, .045, color, 'glass', .85)
    mesh.box(0, .09, .055, .08, .075, .035, GOLD, 'energy')
    return mesh


def _blood_grooves():
    mesh = Mesh('#A31C33', 'energy')
    for x, shift in ((-.25, -.1), (0, .08), (.25, -.05)):
        points = [(x - .04, .025, -.55 + shift), (x + .07, .04, -.16 + shift),
                  (x - .015, .04, .23 + shift), (x + .03, .02, .58 + shift)]
        mesh.line(points, .07).line(points, .018, '#FF7584')
        mesh.shard(x + .07, .07, .31 + shift, .06, .17, .055, RED, 'glass', .7)
    mesh.ring(.78, width=.017, color='#F46F7C', alpha=.45)
    return mesh


def _hot_tear(false=False):
    mesh = Mesh('#F4F6F2' if false else '#FF9137', 'glass' if false else 'solid', .65 if false else 1)
    mesh.sphere(.2, segments=8, rings=4)
    mesh.shard(0, .02, -.22, .24, .6, .22, '#DDE6EE' if false else '#F13E28', rotation=(90, 0, 0))
    mesh.box(0, 0, .045, .16, .16, .24, WHITE, 'energy', .8)
    for x in (-.12, .12):
        mesh.shard(x, .09, -.13, .11, .28, .08, '#C6D7ED' if false else '#FFD14E', rotation=(70, 0, -25))
    return mesh


def _ghast(skill, rule):
    if skill == 'return_to_sender':
        pearl = Mesh('#E4D3F5', 'glass', .65).shard(0, .2, 0, .23, .6, .2).ring(.34, width=.024, color=VIOLET, axis='z')
        return _entry('ghast', skill, rule, ['white tear mana-return crystal', 'magenta ricochet spiral closes on the returned fireball'],
                      cast=[layer('returned_tear_mana', pearl, 'rise', 'actor', offset=(0, .8, 0)),
                            layer('returned_tear_orbit', Mesh('#CE93FF', 'energy').helix(.45, .5, 1.3, segments=22), 'coil', 'actor')],
                      impact=[layer('returned_fireball_white_flash', Mesh(WHITE, 'energy').spokes(8, .08, .65, width=.03), 'shatter', 'unit'),
                              layer('returned_tear_crystal', pearl, 'rise', 'unit')])
    if skill == 'cry_guard':
        cage = _cube_frame('#B079F3', .66)
        facets = Mesh('#D5A1FF', 'glass', .65)
        for x in (-.66, .66):
            for y in (-.62, .62):
                for z in (-.66, .66):
                    facets.shard(x, y, z, .09, .2, .09)
        return _entry('ghast', skill, rule, ['hollow amethyst cube shield flashes on a real close-range hurt proc', 'purple crystal corner facets, never a solid obscuring cube'],
                      cast=[layer('cry_guard_hollow_cube', cage, 'pulse', 'actor', offset=(0, .95, 0)),
                            layer('cry_guard_crystal_corners', facets, 'grow', 'actor', offset=(0, .95, 0))],
                      impact=[layer('cry_guard_purple_deflection', facets, 'shatter', 'unit'),
                              layer('cry_guard_cube_echo', cage, 'grow', 'unit')], field=[])
    if skill in {'tear', 'feint'}:
        false = skill == 'feint'
        tear = _hot_tear(false)
        trail = Mesh('#D6DBE5' if false else CHARCOAL, 'smoke', .35).debris(11, .21, -.1, size=.12)
        for i in range(5):
            trail.box((i % 2 - .5) * .14, .06, -.35 - i * .17, .14 + i * .025, .12, .12,
                      '#E6E7ED' if false else '#383131', 'smoke', .45 - i * .045)
        if false:
            flash = Mesh('#F5F8FF', 'glass', .75).debris(20, .8, .14, size=.11)
            flash.spokes(8, .08, .75, y=.45, color=WHITE, width=.03)
            mark = Mesh('#CAC7DB', 'rune').glyph('eye', scale=.5)
            mark.line([(-.45, -.35, .02), (.45, .35, .02)], .055, WHITE)
            return _entry('ghast', skill, rule, ['flickering ghost-white false tear and pearly vapor tail', 'reflected decoy bursts into silver cuboid blinding flash shards'],
                          windup=[layer('false_tear_charge', tear, 'flicker', 'actor', offset=(0, 1.25, .5))],
                          cast=[layer('false_tear_launch', tear, 'recoil', 'actor', offset=(0, 1.25, .5)),
                                layer('false_tear_decoy_wisp', Mesh('#DDDCE5', 'smoke', .28).helix(.4, 1.4, 1.2, segments=24, width=.11), 'billow', 'actor')],
                          projectile=[layer('false_tear_body', tear, 'flicker', 'unit'), layer('false_tear_vapor_tail', trail, 'billow', 'unit')],
                          impact=[layer('false_tear_silver_flash', flash, 'shatter', 'unit'),
                                  layer('false_tear_blind_eye', mark, 'grow', 'unit', offset=(0, .7, 0))], field=[])
        blast = Mesh('#FF923C', 'energy').spokes(9, .13, .82, width=.055)
        for i in range(10):
            angle = i * math.tau / 10
            blast.spike(math.cos(angle) * .45, .1, math.sin(angle) * .45, .45 + i % 3 * .12, .09, '#FFC965')
        blast.ring(.82, width=.035, color='#F05A2E')
        return _entry('ghast', skill, rule, ['white-core orange-red faceted tear fireball', 'charcoal voxel smoke wake and orange ignition blast'],
                      windup=[layer('tear_fire_charge', tear, 'pulse', 'actor', offset=(0, 1.2, .45))],
                      cast=[layer('tear_fire_launch', tear, 'recoil', 'actor', offset=(0, 1.2, .45))],
                      projectile=[layer('tear_fireball', tear, 'spin', 'unit', speed=.55), layer('tear_charcoal_tail', trail, 'billow', 'unit')],
                      impact=[layer('tear_orange_blast', blast, 'shatter', 'unit', scale=(2.6, 1, 2.6)),
                              layer('tear_white_core_flash', Mesh(WHITE, 'energy').sphere(.2, segments=8, rings=4), 'grow', 'unit'),
                              layer('tear_ignition_glyph', Mesh('#FFBC59', 'rune').glyph('flame', scale=.4), 'rise', 'unit')], field=[])
    if skill == 'updraft':
        smoke = Mesh('#D9DBE2', 'smoke', .35).helix(.53, 1.8, 2.3, segments=36, width=.13, center=(0, 1, 0))
        smoke.helix(.7, 1.6, 1.8, color='#FFFFFF', width=.075, center=(0, .9, 0), alpha=.25)
        curls = Mesh('#F4EFF7', 'energy').ring(.78, y=.22, width=.024).ring(.62, y=.85, width=.02).ring(.4, y=1.55, width=.018)
        return _entry('ghast', skill, rule, ['hollow ascending pale-white smoke helix', 'silver defensive rim and wispy physical-intangibility fade'],
                      windup=[layer('updraft_smoke_coil_prepare', smoke, 'coil', 'actor', alpha=.45)],
                      cast=[layer('updraft_white_smoke_column', smoke, 'rise', 'actor'), layer('updraft_silver_rims', curls, 'grow', 'actor')],
                      field=[layer('updraft_lingering_vapor', smoke, 'billow', 'actor', alpha=.6)],
                      impact=[layer('updraft_smoke_release', Mesh('#DDE2E8', 'smoke', .25).debris(12, .65, .5, size=.15), 'rise', 'unit'),
                              layer('updraft_silver_flash', curls, 'ripple', 'unit')])
    if skill == 'salvo':
        fear = Mesh('#D84853', 'energy').ring(3.65, width=.07, alpha=.65)
        for i in range(16):
            angle = i * math.tau / 16
            fear.arc(.32, -90, 90, width=.032, center=(math.cos(angle) * 3.65, .06, math.sin(angle) * 3.65))
        pit = Mesh('#292426')
        for i in range(20):
            angle = i * math.tau / 20
            pit.box(math.cos(angle) * .77, -.015, math.sin(angle) * .77, .17, .075, .16, rotation=(0, i * 18, 0))
        flames = Mesh('#FF8338', 'energy')
        for i in range(9):
            angle = i * 2.399963
            reach = .25 + i % 3 * .17
            flames.shard(math.cos(angle) * reach, .25, math.sin(angle) * reach, .1, .48 + i % 2 * .22, .09, '#FFD063')
        flames.ring(.66, width=.022, color='#E75130').ring(.9, width=.02, color='#FF9250', alpha=.45)
        hot = _hot_tear()
        return _entry('ghast', skill, rule, ['four-metre scalloped crimson defensive fear wave at channel start', 'each actual soul-fire landing leaves a black crater, voxel flame tongues and orange ignition ripples'],
                      windup=[layer('salvo_three_tear_charge', hot, 'pulse', 'actor', scale=(1.3, 1.3, 1.3), offset=(0, 1.35, .6)),
                              layer('salvo_charge_smoke', Mesh(CHARCOAL, 'smoke', .4).helix(.52, 1.5, 1.5, center=(0, 1.1, 0), width=.09, segments=28), 'coil', 'actor')],
                      warning=[layer('salvo_fear_warning', fear, 'pulse', 'actor', alpha=.45)],
                      cast=[layer('salvo_close_fear_wave', fear, 'ripple', 'actor'),
                            layer('salvo_fire_launch', hot, 'recoil', 'actor', offset=(0, 1.35, .6), scale=(1.3, 1.3, 1.3))],
                      projectile=[layer('salvo_soul_fireball', hot, 'spin', 'unit', scale=(1.3, 1.3, 1.3)),
                                  layer('salvo_charcoal_wake', Mesh(CHARCOAL, 'smoke', .4).debris(10, .25, .08, size=.15), 'billow', 'unit', offset=(0, 0, -.4))],
                      field=[layer('salvo_channel_ember', hot, 'pulse', 'actor', offset=(0, 1.35, .6))],
                      impact=[layer('salvo_actual_impact_crater', pit, 'grow', 'unit', scale=(2.2, 1, 2.2)),
                              layer('salvo_actual_crater_flames', flames, 'flicker', 'unit', scale=(2.2, 1, 2.2)),
                              layer('salvo_impact_charcoal_burst', Mesh(CHARCOAL, 'smoke', .45).debris(16, .75, .12, size=.12), 'shatter', 'unit')])
    raise KeyError(skill)


def _guardian(skill, rule):
    vamp = Mesh('#D04D9F', 'rune').ring(.72, width=.026).ring(.53, width=.018, color=VIOLET)
    vamp.extend(_ground_glyph('fang', scale=.42, color='#E680C6'))
    if skill == 'quill':
        needles = Mesh('#ECA24B')
        for i in range(12):
            angle = i * math.tau / 12
            needles.shard(math.sin(angle) * .66, .55 + i % 2 * .2, math.cos(angle) * .66,
                          .095, .5, .095, rotation=(45, i * 30, 0))
        return _entry('guardian', skill, rule, ['orange sea-crystal thorn retaliation ring', 'jade prism fragments sparkle on a genuine close-hit thorn proc'],
                      cast=[layer('quill_orange_thorns', needles, 'grow', 'actor'),
                            layer('quill_cyan_shell_ripple', Mesh(SEA, 'energy').ring(.72, width=.025), 'ripple', 'actor')],
                      impact=[layer('quill_reflected_crystals', Mesh('#F9C076').debris(10, .6, .18, size=.065), 'shatter', 'unit'),
                              layer('quill_hit_prism', Mesh(SEA, 'rune').glyph('crystal', scale=.3), 'grow', 'unit')])
    if skill == 'thread':
        beam = Mesh('#FB853D', 'energy').line([(0, 0, -1), (0, 0, 1)], .048)
        beam.line([(0, 0, -1), (0, 0, 1)], .018, '#FD4EB5')
        focus = Mesh(SEA, 'energy')
        for i, z in enumerate((-1, -.7, -.35, .05, .5)):
            focus.ring(.23 - i * .033, width=.022, color=SEA if i % 2 == 0 else '#87F2DF', axis='z', center=(0, 0, z))
        lens = Mesh('#FFD089', 'energy').ring(.32, width=.04, axis='z').ring(.15, width=.022, color='#ED57B9', axis='z')
        target = Mesh('#FD9961', 'rune').glyph('eye', scale=.4)
        target.glyph('crystal', scale=.57, color='#CC74EA').line([(-.35, -.4, .02), (.35, .4, .02)], .025, VIOLET)
        return _entry('guardian', skill, rule, ['cyan focus rings converge into an orange-magenta real target-linked laser', 'laser endpoint burn spot, crimson-violet spell-vamp ring and fractured resistance emblem'],
                      windup=[layer('thread_lens_charge', lens, 'pulse', 'actor', offset=(0, 1.4, .42)),
                              layer('thread_prepare_focus', focus, 'pulse', 'link', alpha=.45)],
                      warning=[layer('thread_target_lock', Mesh('#E5A16A', 'rune').glyph('target', scale=.4), 'pulse', 'target', offset=(0, .4, 0))],
                      cast=[layer('thread_convergent_focus', focus, 'pulse', 'link'), layer('thread_laser_core', beam, 'flicker', 'link'),
                            layer('thread_spell_vamp_floor', vamp, 'spin', 'actor', speed=.4)],
                      field=[layer('thread_live_laser_core', beam, 'flicker', 'link'), layer('thread_live_focusing_rings', focus, 'pulse', 'link'),
                             layer('thread_vamp_channel_ring', vamp, 'spin', 'actor', speed=.4)],
                      impact=[layer('thread_burning_endpoint', lens, 'grow', 'target'),
                              layer('thread_resist_eye_mark', target, 'grow', 'target', offset=(0, 1.0, 0))])
    if skill == 'flick':
        tail = Mesh(SEA, 'glass', .65).line([(-.5, .15, .8), (-.18, .2, .35), (.32, .18, -.1), (.12, .11, -.6), (-.2, .06, -1.2)], .09)
        tail.line([(-.5, .16, .8), (-.18, .21, .35), (.32, .19, -.1), (.12, .12, -.6), (-.2, .07, -1.2)], .025, WHITE)
        return _entry('guardian', skill, rule, ['folded-back teal tail wash with foamy white core', 'thin white defensive wake, not a forward attack fan'],
                      cast=[layer('tail_retreat_water_ribbon', tail, 'wave', 'actor'),
                            layer('tail_retreat_white_rim', Mesh(WHITE, 'energy').arc(.67, 90, 270, width=.024), 'ripple', 'actor')],
                      impact=[layer('tail_retreat_foam_spray', Mesh(WHITE, 'glass', .5).debris(10, .6, .1, size=.05), 'rise', 'unit')])
    if skill == 'scale':
        spikes = Mesh('#FFAB48')
        for i in range(18):
            angle = i * math.tau / 18
            spikes.shard(math.sin(angle) * .78, .18, math.cos(angle) * .78, .07, .45, .07,
                         rotation=(45, i * 20, 0))
        gate = Mesh(GOLD, 'energy').ring(.68, width=.03, axis='z').glyph('crystal', scale=.73, color='#FFE8A4')
        return _entry('guardian', skill, rule, ['orange sea-crystal spikes burst outward', 'gold prismatic one-spell-block gate accents the live purple magic shield'],
                      cast=[layer('scale_orange_crystal_burst', spikes, 'shatter', 'field'),
                            layer('scale_spell_block_prism', gate, 'grow', 'actor', offset=(0, 1.05, .55)),
                            layer('scale_purple_shell_wave', Mesh(VIOLET, 'energy').ring(.85, width=.025), 'ripple', 'actor')],
                      field=[layer('scale_sea_crystal_ripple', spikes, 'shatter', 'field')],
                      impact=[layer('scale_weakening_crystal', Mesh('#B18ECC', 'rune').glyph('crystal', scale=.45), 'grow', 'unit'),
                              layer('scale_deflected_gold_fragments', Mesh(GOLD, 'glass', .75).debris(12, .75, .12, size=.055), 'shatter', 'unit')])
    if skill == 'prism':
        tiles = Mesh(SEA, 'glass', .3)
        crystals = Mesh('#5EE3D8', 'glass', .7)
        for i in range(14):
            z = (i + .5) / 14
            tiles.box(0, .035, z, 1.75, .03, .068, SEA if i % 2 == 0 else '#F89953', 'glass', .35)
            if i % 2 == 0:
                crystals.shard((.6 if i % 4 == 0 else -.6), .26 + i % 3 * .08, z, .1, .38, .028,
                               SEA if i % 4 == 0 else '#FFC078', rotation=(15, i * 13, -25))
        refractions = Mesh('#FFC570', 'energy').line([(-.92, .055, 0), (-.92, .055, 1)], .02)
        refractions.line([(.92, .055, 0), (.92, .055, 1)], .02, SEA)
        refractions.line([((-.68 if i % 2 == 0 else .68), .075, i / 10) for i in range(11)], .024, '#ED66B8')
        return _entry('guardian', skill, rule, ['fourteen-metre alternating cyan-orange rectangular refraction corridor', 'floating cut prisms and zigzag magenta refracted core stay aligned to the actual dragged endpoints'],
                      cast=[layer('prism_corridor_tiles', tiles, 'grow', 'field', forward=True),
                            layer('prism_refracted_core', refractions, 'flicker', 'field', forward=True),
                            layer('prism_vamp_floor', vamp, 'spin', 'actor', speed=.4)],
                      field=[layer('prism_alternating_floor', tiles, 'pulse', 'field', forward=True),
                             layer('prism_zigzag_light', refractions, 'flicker', 'field', forward=True),
                             layer('prism_floating_crystal_shards', crystals, 'rise', 'field', forward=True)],
                      impact=[layer('prism_fractured_resistance', Mesh(VIOLET, 'rune').glyph('crystal', scale=.52).debris(8, .55, .15, '#FF9759', size=.055), 'shatter', 'unit'),
                              layer('prism_orange_cyan_flash', _star_mesh('#FFAD69', 6).extend(_star_mesh(SEA, 6, .55)), 'shatter', 'unit')])
    raise KeyError(skill)


def _iron_golem(skill, rule):
    if skill == 'cracks':
        hexagon = Mesh('#E4E6DE', 'energy')
        vertices = [(math.cos(i * math.tau / 6) * .82, .025, math.sin(i * math.tau / 6) * .82) for i in range(7)]
        hexagon.line(vertices, .035).ring(.6, width=.018, color='#F1D99B')
        for i in range(6):
            angle = i * math.tau / 6
            x, z = math.cos(angle) * .65, math.sin(angle) * .65
            hexagon.line([(x * .68, .035, z * .68), (x, .06, z), (x * 1.18, .035, z * 1.18)], .027)
        return _entry('iron_golem', skill, rule, ['silver hexagonal iron-grain dual-resistance seal', 'white-hot cracks accent the low-health metallic trait without changing collision'],
                      cast=[layer('iron_crack_hex_seal', hexagon, 'pulse', 'actor'),
                            layer('iron_crack_white_sparks', Mesh('#F9F1CB', 'energy').debris(8, .6, .08, size=.045), 'rise', 'actor')],
                      impact=[layer('iron_crack_defense_flash', hexagon, 'grow', 'unit')])
    if skill == 'uppercut':
        fan = _voxel_arc(.92, GOLD, -40, 40, y=.32, width=.085, count=17)
        fan.arc(.83, -40, 40, y=.34, width=.035, color=WHITE)
        fan.line([(0, .1, 0), (-.6, .2, .72)], .018).line([(0, .1, 0), (.6, .2, .72)], .018)
        rise = _voxel_arc(.7, WHITE, -80, 80, width=.075, count=19, axis='z', center=(0, .38, 0))
        arrow = Mesh(GOLD, 'rune').glyph('arrow', scale=.55).debris(12, .7, .1, '#8F9387', size=.1)
        return _entry('iron_golem', skill, rule, ['heavy gold-white rising uppercut fan matches the eighty-degree cone', 'upward launch arrow, metal armor-break sparks and lifted rock cubes'],
                      warning=[layer('uppercut_cone_warning', fan, 'pulse', 'field', alpha=.35)],
                      cast=[layer('uppercut_lifting_fan', fan, 'rise', 'field'),
                            layer('uppercut_white_air_crescent', rise, 'sweep', 'actor', offset=(0, .4, .5))],
                      field=[layer('uppercut_gold_lift_wave', fan, 'rise', 'field')],
                      impact=[layer('uppercut_airborne_arrow', arrow, 'rise', 'unit', offset=(0, .6, 0)),
                              layer('uppercut_armor_crack_sparks', Mesh(GOLD, 'energy').glyph('crystal', scale=.42).debris(8, .65, .15, size=.055), 'shatter', 'unit')])
    if skill == 'poppy':
        wall = Mesh('#AAB2A9', 'glass', .35)
        for i in range(13):
            angle = math.radians(-65 + i * 130 / 12)
            wall.box(math.sin(angle) * 1.12, .9, math.cos(angle) * 1.12, .18, 1.25, .055,
                     '#ABAE9F' if i % 2 == 0 else '#DA7B77', 'glass', .32, rotation=(0, math.degrees(angle), 0))
            wall.line([(math.sin(angle) * 1.12, .26, math.cos(angle) * 1.12),
                       (math.sin(angle) * 1.12, 1.54, math.cos(angle) * 1.12)], .019, '#F7D6AC')
        petals = Mesh('#F06965', 'glass', .8)
        for i in range(12):
            angle = i * math.tau / 12
            petals.shard(math.cos(angle) * .82, .3 + i % 3 * .25, math.sin(angle) * .82,
                         .07, .16, .055, rotation=(15, i * 29, 25))
        return _entry('iron_golem', skill, rule, ['forged iron scarlet curved projectile-intercept wall', 'red poppy pixel petals drift onto actual allied white shields'],
                      cast=[layer('poppy_forged_arrow_wall', wall, 'grow', 'actor'),
                            layer('poppy_oath_flower', _poppy_flower(), 'rise', 'actor', offset=(.45, 1.05, .35)),
                            layer('poppy_allied_petals', petals, 'flutter', 'field')],
                      field=[layer('poppy_white_gold_oath_circle', Mesh(GOLD, 'energy').ring(.94, width=.018).ring(.72, width=.012, color=WHITE), 'ripple', 'field')],
                      impact=[layer('poppy_ally_flower', _poppy_flower(), 'rise', 'unit', offset=(0, .7, 0)),
                              layer('poppy_deflect_metal_splinters', Mesh('#E1C99B').debris(10, .62, .2, size=.055), 'shatter', 'unit'),
                              layer('poppy_healing_petals', petals, 'flutter', 'unit')])
    if skill == 'repair':
        pit = Mesh('#6D7065')
        for i in range(20):
            angle = i * math.tau / 20
            pit.box(math.cos(angle) * .86, -.025, math.sin(angle) * .86, .14, .075, .16, rotation=(0, i * 18, 0))
        grain = _fractures('#ECD791', 6)
        grain.ring(.76, y=.035, width=.024, color=WHITE).ring(.94, width=.02, color=GOLD)
        repair = Mesh('#A4F6A1', 'energy').debris(12, .7, .2, size=.075)
        repair.extend(_ground_glyph('heart', scale=.43, color='#EAFFF1'))
        return _entry('iron_golem', skill, rule, ['circular forge shock pit with gold hot iron-grain fractures', 'green-white repair cubes rise after the real self-heal and cleanse'],
                      cast=[layer('repair_forge_shockpit', pit, 'grow', 'field'), layer('repair_white_gold_iron_grain', grain, 'ripple', 'field'),
                            layer('repair_green_restoration_cubes', repair, 'rise', 'actor')],
                      field=[layer('repair_iron_ground_grain', grain, 'pulse', 'field'), layer('repair_crater_rim', pit, 'still', 'field')],
                      impact=[layer('repair_forge_sparks', Mesh(GOLD, 'energy').debris(14, .8, .12, size=.05), 'shatter', 'unit'),
                              layer('repair_heal_cube_flash', repair, 'rise', 'unit')])
    if skill == 'watch':
        left = Mesh('#D6DBD0').box(-.67, .9, 0, .18, 1.1, .3)
        left.box(-.42, .37, 0, .58, .16, .3).box(-.42, 1.43, 0, .58, .16, .3)
        left.line([(-.56, .44, .17), (-.56, 1.34, .17), (-.15, 1.34, .17)], .035, '#FFF0B9')
        right = Mesh('#D6DBD0').box(.67, .9, 0, .18, 1.1, .3)
        right.box(.42, .37, 0, .58, .16, .3).box(.42, 1.43, 0, .58, .16, .3)
        right.line([(.56, 1.34, .17), (.56, .44, .17), (.15, .44, .17)], .035, '#FFF0B9')
        circle = Mesh('#FFF3CD', 'energy').ring(.85, width=.027)
        return _entry('iron_golem', skill, rule, ['opposed white-hot forged iron clamp brackets at the actual locked victim', 'a target lock circle and pulsing suppression crossbar, not independent mount actors'],
                      warning=[layer('watch_target_lock_circle', circle, 'pulse', 'field', alpha=.45)],
                      cast=[layer('watch_left_clamp', left, 'pulse', 'target', offset=(0, -.9, 0)),
                            layer('watch_right_clamp', right, 'pulse', 'target', offset=(0, -.9, 0))],
                      field=[layer('watch_left_locking_bracket', left, 'pulse', 'target', offset=(0, -.9, 0)),
                             layer('watch_right_locking_bracket', right, 'pulse', 'target', offset=(0, -.9, 0)),
                             layer('watch_lock_ground_circle', circle, 'pulse', 'field')],
                      impact=[layer('watch_suppression_lock', Mesh('#F5D18B', 'rune').glyph('lock', scale=.38), 'grow', 'unit', offset=(0, 1.1, 0)),
                              layer('watch_crushed_armor_sparks', Mesh(GOLD, 'energy').debris(10, .6, .25, size=.05), 'shatter', 'unit')])
    raise KeyError(skill)


def _killer_rabbit(skill, rule):
    if skill == 'belly':
        wind = _voxel_arc(.8, WHITE, -180, 180, width=.045, count=20)
        wind.arc(.6, -150, 160, width=.06, color='#DD374F')
        return _entry('killer_rabbit', skill, rule, ['scarlet-white kill-reset speed cyclone', 'green healing cubes mark the earned kill reset rather than a generic attack stack'],
                      cast=[layer('rabbit_kill_reset_cyclone', wind, 'spin', 'actor', speed=1.3),
                            layer('rabbit_kill_healing_cubes', Mesh('#8CF2A2', 'energy').debris(10, .65, .15, size=.07), 'rise', 'actor')],
                      impact=[layer('rabbit_kill_red_white_flash', wind, 'ripple', 'unit')])
    if skill == 'roll':
        ribbons = Mesh(WHITE, 'energy')
        for side in (-1, 1):
            points = [(side * .25, .16, 0), (side * .42, .48, .7), (side * .32, .57, 1.5), (side * .2, .12, 2.6)]
            ribbons.line(points, .065, '#D82845').line(points, .025, WHITE)
        grooves = _blood_grooves()
        return _entry('killer_rabbit', skill, rule, ['two white pounce ribbons edged in scarlet', 'landing tears three glowing blood grooves and a jagged fang wound mark'],
                      warning=[layer('rabbit_pounce_landing_warning', Mesh('#F78B91', 'energy').ring(.9, width=.024), 'pulse', 'field', alpha=.4)],
                      cast=[layer('rabbit_double_pounce_ribbons', ribbons, 'wave', 'actor')],
                      field=[layer('rabbit_landing_blood_grooves', grooves, 'pulse', 'field')],
                      impact=[layer('rabbit_wound_fangs', Mesh('#F86173', 'rune').glyph('fang', scale=.47), 'grow', 'unit', offset=(0, .85, 0)),
                              layer('rabbit_landing_red_shards', Mesh('#A72035', 'glass', .75).debris(11, .65, .1, size=.05), 'shatter', 'unit')])
    if skill == 'nap':
        bite = Mesh('#E8374E', 'energy').glyph('fang', scale=.9, width=.055)
        bite.arc(.64, -140, -40, width=.08, color=WHITE, axis='z').arc(.64, 40, 140, width=.08, color=WHITE, axis='z')
        heart = Mesh('#F27A88', 'rune').glyph('heart', scale=.44)
        heart.line([(-.14, .4, .03), (.12, .14, .03), (-.08, -.12, .03), (.12, -.44, .03)], .055, '#A6223D')
        return _entry('killer_rabbit', skill, rule, ['opposed white-edged crimson throat fangs', 'consumed wound bursts into blood grooves and a split-heart grievous-wound emblem'],
                      cast=[layer('rabbit_throat_fang_crush', bite, 'pulse', 'unit', offset=(0, 1.0, 0)),
                            layer('rabbit_throat_blood_ground', _blood_grooves(), 'grow', 'unit')],
                      impact=[layer('rabbit_grievous_split_heart', heart, 'grow', 'unit', offset=(0, 1.1, 0)),
                              layer('rabbit_wound_consumed_shards', Mesh('#C41E3D', 'glass', .75).debris(13, .65, .1, size=.06), 'shatter', 'unit')])
    if skill == 'sneeze':
        guard = Mesh('#FFF1AE', 'energy').glyph('crystal', scale=.82, width=.04).ring(.55, width=.024, axis='z')
        retreat = _voxel_arc(.83, '#ADEEE1', 90, 270, width=.05, count=18)
        return _entry('killer_rabbit', skill, rule, ['brief gold-white diamond spell-block window', 'cyan-white retreat wind crescent curves behind the rabbit'],
                      cast=[layer('rabbit_instant_spell_guard', guard, 'grow', 'actor', offset=(0, 1.1, .55)),
                            layer('rabbit_retreat_clean_wind', retreat, 'sweep', 'actor')],
                      impact=[layer('rabbit_guard_gold_fragments', Mesh(GOLD, 'glass', .7).debris(10, .65, .18, size=.055), 'shatter', 'unit'),
                              layer('rabbit_retreat_white_sparks', _star_mesh(WHITE, 6), 'rise', 'unit')])
    if skill == 'grove':
        wave = _voxel_arc(.94, '#ED2844', -32.5, 32.5, y=.32, width=.12, count=20)
        wave.arc(.82, -32.5, 32.5, y=.34, width=.04, color=WHITE)
        for x in (-.18, .18):
            wave.shard(x, .18, .68, .1, .53, .1, WHITE, rotation=(70, 0, 0))
        broken = Mesh('#CECFEA', 'glass', .35).glyph('crystal', scale=.65, width=.028)
        broken.line([(-.48, .4, .03), (.48, -.4, .03)], .07, RED).debris(14, .72, .12, '#C82A43', size=.06)
        return _entry('killer_rabbit', skill, rule, ['sixty-five-degree scarlet execution fan with two white cutting fangs', 'true-damage hit splinters a translucent shield emblem and dark-red sparks'],
                      cast=[layer('rabbit_execute_twin_fang_fan', wave, 'grow', 'field')],
                      field=[layer('rabbit_execute_scarlet_wave', wave, 'grow', 'field')],
                      impact=[layer('rabbit_execute_broken_shield', broken, 'shatter', 'unit', offset=(0, .7, 0)),
                              layer('rabbit_execute_dark_red_stars', _star_mesh('#AE1533', 10, .8), 'shatter', 'unit')])
    raise KeyError(skill)


def _feathers(count=5, radius=.75, color=WHITE, y=.4):
    mesh = Mesh(color)
    for i in range(count):
        angle = i * math.tau / count
        x, z = math.sin(angle) * radius, math.cos(angle) * radius
        mesh.shard(x, y + (i % 2) * .18, z, .14, .55, .06, rotation=(15, i * 31, -35))
        mesh.line([(x - .13, y - .2, z), (x + .13, y + .22, z)], .018, GOLD)
    return mesh


def _star_mesh(color, count=8, radius=.75, y=.2):
    mesh = Mesh(color, 'energy')
    for i in range(count):
        angle = i * math.tau / count
        x, z = math.sin(angle) * radius, math.cos(angle) * radius
        mesh.line([(x - .055, y + i % 3 * .12, z), (x + .055, y + i % 3 * .12, z)], .025)
        mesh.line([(x, y - .06 + i % 3 * .12, z), (x, y + .06 + i % 3 * .12, z)], .025)
    return mesh


def _trident(color=SEA, shaft='#866945'):
    mesh = Mesh(color)
    mesh.box(0, 0, -.15, .09, .09, .9, shaft)
    mesh.box(0, 0, .45, .55, .08, .1, '#50A89D')
    for x, reach in ((-.24, .26), (0, .39), (.24, .26)):
        mesh.box(x, 0, .45 + reach * .5, .07, .08, reach)
        mesh.shard(x, 0, .45 + reach, .11, .18, .11, rotation=(90, 0, 0))
    return mesh


def _water_pool():
    mesh = Mesh(SEA, 'glass', .35)
    mesh.ring(.55, width=.42, material='glass', alpha=.3)
    for radius in (.38, .66, .93):
        mesh.ring(radius, y=.035, width=.018, color=WHITE, alpha=.65)
    mesh.extend(_ground_glyph('anchor', center=(0, .08, 0), scale=.48, color=SEA))
    for i in range(16):
        angle = i * math.tau / 16
        mesh.box(math.cos(angle) * .92, .035, math.sin(angle) * .92, .08, .06, .08, WHITE, 'solid', .65)
    return mesh


def _portal():
    mesh = _voxel_arc(.65, OBSIDIAN, -180, 180, width=.18, count=24, axis='z')
    mesh.ring(.47, width=.045, color=VIOLET, axis='z', center=(0, 0, 0), alpha=.9)
    mesh.arc(.52, -155, 150, width=.1, color='#6F28A6', axis='z', alpha=.45)
    return mesh


def _fractures(color, count=7, axis='z'):
    mesh = Mesh(color, 'energy')
    for i in range(count):
        x = -.85 + 1.7 * i / max(1, count - 1)
        points = [(x, .025, -.7), (x + .12, .04, -.3), (x - .08, .045, .12), (x + .18, .03, .55)]
        if axis == 'x':
            points = [(z, y, x) for x, y, z in points]
        mesh.line(points, .022)
    return mesh


def _chicken_jockey(skill, rule):
    if skill == 'frenzy':
        wind = Mesh(GOLD, 'energy').ring(.8, width=.035).ring(.58, width=.02, color=WHITE)
        flags = _feathers(5, .76)
        return _entry('chicken_jockey', skill, rule,
                      ['five white feathers orbit a gold-white ground wind ring', 'quarry crown is scarlet with gold crosshair'],
                      cast=[layer('five_feather_wind', wind, 'ripple', 'actor'), layer('flock_feathers', flags, 'orbit', 'actor', speed=.85)],
                      impact=[layer('quarry_crown', Mesh(RED, 'rune').glyph('target').glyph('crown', scale=.62, color=GOLD),
                                    'grow', 'unit', offset=(0, 1.1, 0)), layer('feather_flash', _feathers(3, .45), 'flutter', 'unit')])
    if skill == 'lunge':
        slashes = [_voxel_arc(.48 + i * .2, GOLD if i != 1 else WHITE, -100, 75, y=.15 + i * .07, width=.085, count=15)
                   for i in range(3)]
        cast = [layer('peck_crescent_' + str(i), mesh, 'sweep', 'unit', speed=1.2, delay=i * .09) for i, mesh in enumerate(slashes)]
        cast.append(layer('peck_white_feathers', _feathers(6, .8, y=.4), 'flutter', 'unit'))
        return _entry('chicken_jockey', skill, rule,
                      ['three overlapping gold-white peck crescents', 'white feathers and scarlet quarry sparks'], cast=cast,
                      warning=[layer('peck_warning', Mesh(GOLD, 'rune').arc(.9, -100, 70, width=.035), 'pulse', 'field')],
                      impact=[layer('peck_quarry_burst', _star_mesh(RED, 9), 'shatter', 'unit'),
                              layer('peck_crown', Mesh(GOLD, 'rune').glyph('crown', scale=.55).glyph('target', scale=.3, color=RED),
                                    'grow', 'unit', offset=(0, .65, 0))])
    if skill == 'rend':
        summon = Mesh(GOLD, 'rune').ring(.82, width=.035).spokes(5, .45, .75, color=WHITE)
        feather_mark = _feathers(5, .55, y=.75)
        return _entry('chicken_jockey', skill, rule,
                      ['five feather summon sockets rather than a humanoid placeholder', 'small gold-white feather gates for the flock'],
                      cast=[layer('flock_call_sigils', summon, 'spin', 'actor', speed=.6),
                            layer('call_five_feathers', feather_mark, 'rise', 'actor')],
                      impact=[layer('summon_gate', Mesh(WHITE, 'energy').ring(.45, width=.025).glyph('feather', scale=.5), 'grow', 'unit'),
                              layer('summon_gold_stars', _star_mesh(GOLD, 5, .45), 'rise', 'unit')])
    if skill == 'ironhide':
        cleanse = _voxel_arc(.85, '#B2FFE5', -135, 120, width=.055, count=20)
        return _entry('chicken_jockey', skill, rule,
                      ['rotating white-gold feather explosion', 'pale cyan wind circle and jade-white cleansing escape ribbon'],
                      cast=[layer('dismount_feather_cloud', _feathers(13, .75, y=.7), 'shatter', 'actor'),
                            layer('dismount_cyan_wind', Mesh('#91DDE7', 'energy').ring(.9, width=.025), 'ripple', 'actor'),
                            layer('dismount_cleanse_arc', cleanse, 'sweep', 'actor')],
                      impact=[layer('dismount_lingering_feathers', _feathers(6, .65), 'flutter', 'unit'),
                              layer('cleanse_departure', Mesh('#AEFFE4', 'energy').arc(.7, -160, 40, width=.07), 'grow', 'unit')])
    if skill == 'carrion':
        ring = _voxel_arc(.83, GOLD, -180, 180, width=.055, count=28)
        ring.ring(.5, width=.025, color=WHITE).ring(.7, width=.015, color=GOLD)
        ticks = Mesh(RED, 'rune')
        for i in range(12):
            angle = i * math.tau / 12
            ticks.box(math.cos(angle) * .98, .02, math.sin(angle) * .98, .09, .025, .05, material='energy', rotation=(0, -i * 30, 0))
        return _entry('chicken_jockey', skill, rule,
                      ['three-metre gold-white cyclone with red outer warning ticks', 'airborne feathers, dust and expanding slow ripples'],
                      warning=[layer('flock_red_warning_ticks', ticks, 'pulse', 'field'), layer('flock_inner_warning', ring, 'grow', 'field', alpha=.45)],
                      cast=[layer('flock_release_wind', ring, 'ripple', 'field'), layer('flock_release_feathers', _feathers(15, .85), 'shatter', 'field')],
                      field=[layer('flock_gold_cyclone', ring, 'spin', 'field', speed=.7), layer('flock_white_feather_rain', _feathers(15, .9, y=.8), 'flutter', 'field'),
                             layer('flock_dust', Mesh('#B8A48B', 'smoke', .3).debris(14, .9, .04, size=.09), 'billow', 'field')],
                      impact=[layer('flock_impact_feathers', _feathers(8, .75), 'shatter', 'unit'), layer('flock_slow_rings', ring, 'ripple', 'unit')])
    raise KeyError(skill)


def _drowned(skill, rule):
    if skill == 'shoal':
        bubbles = Mesh('#A9EFFF', 'glass', .65)
        for i in range(7):
            angle = i * math.tau / 7
            bubbles.sphere(.05 + i % 3 * .015, (math.cos(angle) * .55, .2 + i * .12, math.sin(angle) * .55), segments=6, rings=3)
        return _entry('drowned', skill, rule, ['patrol tide acceleration ring', 'blue-white mana bubbles rise from the shoal'],
                      cast=[layer('shoal_water_rings', Mesh(SEA, 'energy').ring(.75, width=.02).ring(.55, width=.015, color=WHITE), 'ripple', 'actor'),
                            layer('shoal_mana_bubbles', bubbles, 'rise', 'actor')],
                      impact=[layer('shoal_anchor_flash', Mesh(SEA, 'rune').glyph('anchor', scale=.4), 'grow', 'unit'),
                              layer('shoal_mana_return', bubbles, 'rise', 'unit')])
    if skill == 'tines':
        spear = _trident()
        wake = Mesh(SEA, 'energy').helix(.19, 1.45, 1.6, axis='z', segments=28, width=.035)
        pool = _water_pool()
        return _entry('drowned', skill, rule,
                      ['bronze sea-crystal trident with a spiral turquoise water wake', 'ground insertion opens a foamy inward-pulling anchor tide pool'],
                      cast=[layer('anchor_trident_release', spear, 'recoil', 'actor', offset=(0, 1.15, 0)), layer('anchor_trident_spiral', wake, 'coil', 'unit')],
                      projectile=[layer('anchor_trident_body', spear, 'still', 'unit'), layer('anchor_trident_wake', wake, 'coil', 'unit')],
                      warning=[layer('anchor_insertion_warning', Mesh(SEA, 'rune').ring(.9, width=.02).extend(_ground_glyph('anchor', scale=.55, color=SEA)), 'pulse', 'field'),
                               layer('anchor_falling_trident', spear, 'fall', 'unit', offset=(0, 1.4, 0), scale=(1, 1, 1))],
                      field=[layer('anchor_shallow_tide', pool, 'ripple', 'field')],
                      impact=[layer('trident_foam_burst', Mesh(WHITE, 'glass', .75).debris(16, .8, .12, size=.065), 'shatter', 'unit'),
                              layer('trident_pull_ripple', pool, 'ripple', 'unit')])
    if skill == 'riptide':
        drill = Mesh(SEA, 'glass', .5).helix(.38, 1.8, 2.4, axis='z', segments=36, width=.055)
        drill.helix(.29, 1.75, 2.4, color=WHITE, axis='z', segments=36, width=.028)
        return _entry('drowned', skill, rule, ['rotating cyan-white water drill on the dash path', 'white foam recoil crescent'],
                      cast=[layer('riptide_drill', drill, 'spin', 'actor', offset=(0, .65, 0)),
                            layer('riptide_foam_fan', _voxel_arc(.7, WHITE, -90, 90, width=.065, count=18), 'sweep', 'actor')],
                      warning=[layer('riptide_landing_marker', Mesh(SEA, 'energy').ring(.9, width=.025), 'pulse', 'field')],
                      field=[layer('riptide_landing_spiral', drill, 'coil', 'unit', offset=(0, .35, 0))],
                      impact=[layer('riptide_splash_crown', Mesh(SEA, 'glass', .7).spokes(9, .2, .85, width=.06).debris(12, .7, .12, WHITE, size=.06), 'shatter', 'unit')])
    if skill == 'shore':
        foam = _voxel_arc(.9, WHITE, -180, 180, width=.08, count=30)
        foam.ring(.6, width=.045, color=SEA).ring(.78, width=.025, color='#87F6E8')
        return _entry('drowned', skill, rule,
                      ['outward foam-white repulsion wave', 'obsidian cyan lock-rune anti-control dome supplied by the actual shield state'],
                      cast=[layer('shore_repulsion_foam', foam, 'ripple', 'field'),
                            layer('shore_healing_anchor', Mesh('#B8F5E0', 'rune').glyph('anchor', scale=.42).glyph('heart', scale=.3, color=WHITE), 'rise', 'actor')],
                      impact=[layer('shore_foam_spray', Mesh(WHITE, 'glass', .6).debris(20, .8, .08, size=.065), 'shatter', 'unit'),
                              layer('shore_cleanse_lock', Mesh(SEA, 'rune').glyph('lock', scale=.45), 'grow', 'unit')])
    if skill == 'surge':
        bolt = Mesh(GOLD, 'energy').line([(-.25, 2, -.4), (.15, 1.6, -.2), (-.12, 1.2, 0), (.16, .85, .16), (-.06, .2, .3)], .075)
        bolt.line([(-.25, 2, -.4), (.15, 1.6, -.2), (-.12, 1.2, 0), (.16, .85, .16), (-.06, .2, .3)], .025, WHITE)
        nodes = Mesh(SEA, 'rune')
        for x, z in ((-.65, -.5), (.2, .05), (.65, .6)):
            nodes.ring(.13, width=.025, color=GOLD, axis='z', center=(x, .6, z)).spike(x, .55, z, .22, .11)
        branches = Mesh(SEA, 'energy').line([(-.65, .6, -.5), (-.38, .72, -.32), (-.2, .5, -.1), (.2, .6, .05)], .035)
        branches.line([(.2, .6, .05), (.33, .82, .28), (.55, .52, .4), (.65, .6, .6)], .035, GOLD)
        return _entry('drowned', skill, rule, ['cyan-gold lightning jumps between three spark nodes', 'purple-turquoise resource-loss droplet'],
                      cast=[layer('surge_chain_nodes', nodes, 'flicker', 'unit'), layer('surge_chain_branches', branches, 'flicker', 'unit')],
                      projectile=[layer('surge_trident_flash', _trident(), 'spin', 'unit'), layer('surge_chain_trail', branches, 'flicker', 'unit')],
                      impact=[layer('surge_downward_lightning', bolt, 'fall', 'unit'), layer('surge_electric_stars', _star_mesh(GOLD, 10), 'shatter', 'unit'),
                              layer('surge_drained_droplet', Mesh(VIOLET, 'rune').glyph('crystal', scale=.36).shard(0, -.28, 0, .12, .23, .1, SEA),
                                    'rise', 'unit', offset=(0, .8, 0))])
    if skill == 'drowned_tide_v6':
        pool = _water_pool()
        return _entry('drowned', skill, rule, ['four-second turquoise shallow tide pool', 'foamy edge, sea-crystal anchor and inward concentric ripples'],
                      cast=[layer('linked_tide_anchor', pool, 'ripple', 'field')],
                      field=[layer('linked_tide_surface', pool, 'ripple', 'field'),
                             layer('linked_tide_bubbles', Mesh('#A1EFFF', 'glass', .55).debris(8, .7, .08, size=.04), 'rise', 'field')],
                      impact=[layer('linked_tide_splash', Mesh(SEA, 'glass', .6).spokes(8, .1, .65, width=.045), 'ripple', 'unit')])
    raise KeyError(skill)


def _enderman(skill, rule):
    if skill == 'gaze':
        mark = Mesh(VIOLET, 'rune').glyph('crystal', scale=.52).glyph('target', scale=.25, color='#F3B7FF')
        return _entry('enderman', skill, rule, ['sharp magenta diamond rift shard above a marked target', 'small purple resource-return spiral'],
                      cast=[layer('rift_mark_diamond', mark, 'pulse', 'unit', offset=(0, 1.2, 0)),
                            layer('rift_return_ring', Mesh(VIOLET, 'energy').ring(.6, width=.02), 'ripple', 'actor')],
                      impact=[layer('rift_shard_cut', Mesh('#E076FF').shard(0, .1, 0, .2, .65, .15).debris(6, .45, .12, size=.045), 'shatter', 'unit'),
                              layer('rift_mark_flash', mark, 'grow', 'unit', offset=(0, .7, 0))])
    if skill in {'ambush', 'frenzy_step'}:
        cross = Mesh(OBSIDIAN).tube([(-.65, -.45, 0), (.65, .45, 0)], .075).tube([(-.65, .45, 0), (.65, -.45, 0)], .075)
        cross.line([(-.65, -.45, .06), (.65, .45, .06)], .025, VIOLET).line([(-.65, .45, .06), (.65, -.45, .06)], .025, '#E687FF')
        if skill == 'frenzy_step':
            cross.glyph('crystal', scale=.23, color='#F1B3FF').debris(8, .75, .1, VIOLET, size=.05)
        return _entry('enderman', skill, rule,
                      ['black-purple X-shaped rear strike', 'night-court empowered cast adds a rift crystal core' if skill == 'frenzy_step' else 'blink closes on an existing rift shard'],
                      cast=[layer('backstab_x_' + skill, cross, 'sweep', 'unit', offset=(0, 1, 0)),
                            layer('backstab_exit_ring', Mesh(VIOLET, 'energy').ring(.55, width=.05), 'grow', 'actor')],
                      impact=[layer('backstab_splitting_x', cross, 'shatter', 'unit'),
                              layer('backstab_void_stars', _star_mesh('#D872FF', 8), 'shatter', 'unit')])
    if skill in {'borrow', 'hurl'}:
        brick = Mesh(OBSIDIAN).box(0, 0, 0, .65, .58, .65)
        brick.box(0, .23, 0, .5, .15, .52, '#3A2950').glyph('rune', center=(0, 0, .335), scale=.38, color=VIOLET, width=.028)
        brick.glyph('target', center=(0, 0, -.335), scale=.33, color='#E77CFF', width=.023)
        wake = Mesh('#70229D', 'smoke', .4).debris(14, .48, .1, size=.12)
        wake.line([(0, 0, -.35), (.05, .06, -.7), (-.08, .02, -1.1)], .1, VIOLET, 'energy', .5)
        if skill == 'borrow':
            return _entry('enderman', skill, rule, ['rune-cut obsidian cargo brick levitates above the palm', 'purple lifting portal and detached stone grains'],
                          cast=[layer('borrow_levitating_brick', brick, 'orbit', 'actor', offset=(.3, 1.1, .2), scale=(.75, .75, .75)),
                                layer('borrow_lift_runes', Mesh(VIOLET, 'rune').ring(.55, width=.025).glyph('rune', scale=.3), 'rise', 'actor')],
                          impact=[layer('borrow_loose_stone', Mesh('#73556F').debris(10, .55, .15, size=.08), 'shatter', 'unit'),
                                  layer('borrow_purple_sigils', Mesh(VIOLET, 'rune').glyph('rune', scale=.4), 'rise', 'unit')])
        return _entry('enderman', skill, rule, ['tumbling obsidian shadow brick with glowing magenta runes', 'dark-purple wake explodes into gold-purple stun stars'],
                      cast=[layer('hurl_brick_departure', brick, 'recoil', 'actor', offset=(0, 1.15, 0))],
                      projectile=[layer('hurl_tumbling_rune_brick', brick, 'spin', 'unit', speed=1.4), layer('hurl_void_wake', wake, 'billow', 'unit')],
                      field=[layer('hurl_rune_brick', brick, 'spin', 'unit', speed=1.4), layer('hurl_brick_smoke', wake, 'billow', 'unit')],
                      impact=[layer('hurl_gold_stun_stars', _star_mesh(GOLD, 11, .8), 'shatter', 'unit'),
                              layer('hurl_obsidian_explosion', Mesh(VIOLET).debris(18, .85, .1, size=.07), 'shatter', 'unit')])
    if skill in {'afterimage', 'return_image'}:
        portal = _portal()
        pearl = Mesh(VIOLET, 'glass', .6).sphere(.19, segments=8, rings=4).ring(.26, width=.025, color='#E487FF', axis='z')
        path = Mesh(VIOLET, 'energy')
        for i in range(13):
            path.box(0, 0, -1 + i / 6, .045, .045, .055)
        return _entry('enderman', skill, rule,
                      ['pulsing purple anchor pearl and dotted magenta blink link', 'obsidian portal ring closes in a cleansing return' if skill == 'return_image' else 'open void portal remains at departure'],
                      cast=[layer('blink_portal_' + skill, portal, 'grow', 'actor', offset=(0, 1, 0)),
                            layer('blink_anchor_pearl', pearl, 'pulse', 'actor', offset=(0, 1, 0)),
                            layer('blink_dotted_link', path, 'wave', 'link', alpha=.7)],
                      impact=[layer('blink_arrival_portal', portal, 'grow', 'unit', offset=(0, .8, 0)),
                              layer('blink_arrival_shards', Mesh('#C568FF', 'glass', .65).debris(13, .75, .15, size=.055), 'shatter', 'unit')])
    if skill == 'court':
        floor = Mesh(OBSIDIAN)
        for i in range(24):
            angle = math.tau * i / 24
            floor.box(math.cos(angle) * .88, -.015, math.sin(angle) * .88, .16, .04, .15, rotation=(0, -i * 15, 0))
        sigils = Mesh(VIOLET, 'rune').ring(.88, width=.018).ring(.63, width=.018).spokes(8, .27, .88, width=.016)
        for i in range(8):
            angle = math.tau * i / 8
            sigils.extend(_ground_glyph('crystal', (math.cos(angle) * .67, .025, math.sin(angle) * .67), .075, '#E36AFF', .013))
        cracks = _fractures('#AB39F1', 8).debris(15, .83, .25, '#C45CFA', size=.05, material='glass', alpha=.75)
        return _entry('enderman', skill, rule, ['seven-metre obsidian-purple court with concentric geometric seals', 'magenta fissures and rising square crystal particles'],
                      cast=[layer('court_opening_seal', sigils, 'grow', 'field'), layer('court_void_floor', floor, 'rise', 'field')],
                      warning=[layer('court_warning_polygon', sigils, 'pulse', 'field', alpha=.45)],
                      field=[layer('court_obsidian_paving', floor, 'still', 'field'), layer('court_geometric_sigils', sigils, 'spin', 'field', speed=.1),
                             layer('court_rift_cracks_and_crystals', cracks, 'rise', 'field')],
                      impact=[layer('court_judgment_crystal', Mesh('#DF6AFF', 'rune').glyph('crystal', scale=.5), 'grow', 'unit'),
                              layer('court_void_explosion', _star_mesh(VIOLET, 12), 'shatter', 'unit')])
    if skill == 'rift_return':
        return _entry('enderman', skill, rule, ['kill-linked rift harvesting closes a magenta shard', 'purple return particles spiral towards the caster'],
                      cast=[layer('rift_harvest_ring', Mesh(VIOLET, 'energy').helix(.5, .7, 1.5, segments=24), 'coil', 'actor')],
                      impact=[layer('rift_harvest_diamond', Mesh('#EB9CFF', 'rune').glyph('crystal', scale=.42), 'grow', 'unit'),
                              layer('rift_harvest_fragments', Mesh(VIOLET, 'glass', .7).debris(10, .6, .1, size=.04), 'rise', 'unit')])
    raise KeyError(skill)


def _magma_cube(skill, rule):
    if skill == 'hearth':
        droplets = Mesh('#F99029')
        for i in range(18):
            angle = i * math.tau / 18
            droplets.box(math.cos(angle) * .82, .24 + i % 3 * .1, math.sin(angle) * .82,
                         .055, .11 + i % 2 * .055, .05, '#FFC13D' if i % 3 == 0 else '#E66327')
        droplets.ring(.92, width=.022, color='#FFD653')
        return _entry('magma_cube', skill, rule, ['two-point-eight-metre orange molten droplet splash ring on a real landing proc', 'amber physical-shield spark shell and flame-core ignition emblem'],
                      cast=[layer('hearth_landing_molten_droplets', droplets, 'shatter', 'field'),
                            layer('hearth_amber_shell_flash', Mesh('#FFA82E', 'energy').ring(.72, y=.7, width=.035, axis='z'), 'grow', 'actor')],
                      field=[layer('hearth_landing_ignition_rim', droplets, 'fall', 'field')],
                      impact=[layer('hearth_flame_core', Mesh('#FFC943', 'rune').glyph('flame', scale=.4), 'rise', 'unit', offset=(0, .75, 0)),
                              layer('hearth_amber_block_sparks', Mesh('#FFB934', 'energy').debris(10, .55, .1, size=.055), 'shatter', 'unit')])
    if skill == 'splash':
        pressure = Mesh('#FFC845', 'energy').ring(.94, width=.045).ring(.67, width=.035, color='#FF772C').ring(.35, width=.025)
        pressure.extend(_fractures('#F9A72D', 7))
        slabs = Mesh('#44332B').debris(18, .82, .09, size=.12)
        slabs.debris(8, .64, .12, '#FF962C', size=.065, material='energy')
        return _entry('magma_cube', skill, rule, ['charge-scaled concentric yellow-orange pressure rings', 'basalt plate splinters and orange hot fractures mark the heavy landing'],
                      windup=[layer('splash_charge_pressure', Mesh('#FFD14D', 'energy').ring(.66, width=.03).ring(.45, width=.02), 'pulse', 'actor'),
                              layer('splash_charge_heat_helix', Mesh('#F38A2F', 'energy').helix(.55, 1, 1.2, width=.03, segments=24, center=(0, .7, 0)), 'coil', 'actor')],
                      warning=[layer('splash_actual_charge_warning', pressure, 'pulse', 'field', alpha=.4)],
                      cast=[layer('splash_heavy_pressure_ring', pressure, 'ripple', 'field'), layer('splash_basalt_plate_burst', slabs, 'shatter', 'field')],
                      field=[layer('splash_actual_radius_fractures', pressure, 'pulse', 'field')],
                      impact=[layer('splash_hot_stun_flash', _star_mesh('#FFCF58', 9), 'shatter', 'unit'),
                              layer('splash_upthrown_basalt', slabs, 'rise', 'unit', scale=(.7, .7, .7))])
    if skill == 'spring':
        rings = Mesh('#FFC337', 'energy')
        for i, y in enumerate((.18, .55, .96, 1.38, 1.73)):
            rings.ring(.48 + (2 - abs(2 - i)) * .075, y=y, width=.03, color='#FFCE36' if i % 2 == 0 else '#FF7B22')
        core = Mesh('#FFD94B', 'energy').helix(.31, 1.6, 2.8, segments=36, width=.05, center=(0, .9, 0))
        landing = Mesh('#FF9B27', 'energy').ring(.86, width=.035).ring(.6, width=.02, color='#FFD03E')
        return _entry('magma_cube', skill, rule, ['vertically stacked yellow-orange spring oscillation rings', 'hot inner helix stretches upward, then a separate true landing ring bursts'],
                      windup=[layer('spring_coiled_core', core, 'pulse', 'actor', scale=(1, .5, 1))],
                      warning=[layer('spring_landing_warning', landing, 'pulse', 'field', alpha=.45)],
                      cast=[layer('spring_vertical_segment_rings', rings, 'rise', 'actor'), layer('spring_stretching_core', core, 'coil', 'actor')],
                      field=[layer('spring_landing_heat_shock', landing, 'ripple', 'field')],
                      impact=[layer('spring_landing_lava_blocks', Mesh('#FF9C2D').debris(14, .75, .1, size=.07), 'shatter', 'unit'),
                              layer('spring_landing_gold_ripple', landing, 'ripple', 'unit')])
    if skill == 'vent':
        flow = Mesh('#F97724', 'glass', .6)
        flow.box(0, .06, .5, 1.62, .05, 1, '#F97925', 'glass', .55)
        flow.box(0, .085, .5, .6, .04, 1, '#FFD24B', 'energy', .8)
        banks = Mesh('#51362A')
        flames = Mesh('#FFBE39', 'energy')
        for i in range(12):
            z = (i + .5) / 12
            side = -1 if i % 2 == 0 else 1
            banks.box(side * .82, .1, z, .16, .15, .045, rotation=(0, i * 17, 0))
            flames.shard(side * .38, .27 + i % 3 * .06, z, .06, .34, .022, '#FFC236' if i % 3 == 0 else '#F66C22')
        hotline = Mesh('#FFDA61', 'energy').line([(0, .12, 0), (.18, .18, .24), (-.16, .15, .52), (.11, .2, .77), (0, .13, 1)], .034)
        return _entry('magma_cube', skill, rule, ['seven-metre yellow-core orange molten stream follows the real line area', 'charred basalt banks, voxel flame tongues and rising heat sparks'],
                      warning=[layer('vent_straight_heat_warning', Mesh('#FFB939', 'rune').line([(-.9, .025, 0), (-.9, .025, 1), (.9, .025, 1), (.9, .025, 0)], .02), 'pulse', 'field', forward=True, alpha=.45)],
                      cast=[layer('vent_molten_forward_flow', flow, 'wave', 'field', forward=True), layer('vent_yellow_hot_core', hotline, 'flicker', 'field', forward=True)],
                      field=[layer('vent_lava_surface', flow, 'wave', 'field', forward=True), layer('vent_basalt_flow_banks', banks, 'still', 'field', forward=True),
                             layer('vent_voxel_flame_tongues', flames, 'flicker', 'field', forward=True)],
                      impact=[layer('vent_orange_heat_burst', Mesh('#FFAF39', 'energy').spokes(8, .1, .65, width=.045), 'shatter', 'unit'),
                              layer('vent_ignite_core', Mesh('#FFCF4E', 'rune').glyph('flame', scale=.38), 'rise', 'unit')])
    if skill == 'caldera':
        area = rule.get('area', {})
        outer = max(.01, float(area.get('radius', 4)))
        inner = min(.95, max(.02, float(area.get('innerRadius', 1.8)) / outer))
        lava = Mesh('#F07627', 'glass', .45)
        span = 1 - inner
        # Ring width is radial half-thickness, so these bands never fill the safe center.
        for i in range(8):
            lava.ring(inner + (i + .5) * span / 8, y=.025, width=span / 16,
                      color='#FAAD32' if i % 2 == 0 else '#F17025', material='glass', alpha=.45)
        boundaries = Mesh('#FFD74D', 'energy').ring(inner + .012, y=.05, width=.012)
        boundaries.ring(.988, y=.05, width=.012, color='#FFAE38')
        rim = Mesh('#4F362C')
        for i in range(24):
            angle = i * math.tau / 24
            rim.box(math.cos(angle) * 1.015, .045, math.sin(angle) * 1.015, .1, .12, .08, rotation=(0, -i * 15, 0))
        fissures = Mesh('#FFC943', 'energy')
        bubbles = Mesh('#FCA934', 'glass', .65)
        for i in range(10):
            angle = i * math.tau / 10
            points = [(math.cos(angle) * (inner + .04), .055, math.sin(angle) * (inner + .04)),
                      (math.cos(angle + .09) * (inner + span * .52), .055, math.sin(angle + .09) * (inner + span * .52)),
                      (math.cos(angle - .04) * .97, .055, math.sin(angle - .04) * .97)]
            fissures.line(points, .012, '#FFD249' if i % 2 == 0 else '#F95A27')
            if i < 7:
                r = inner + .12 + (span - .24) * (i % 3) / 2
                bubbles.sphere(.028 + i % 2 * .009, (math.cos(angle) * r, .12 + i % 3 * .06, math.sin(angle) * r), segments=6, rings=3)
        return _entry('magma_cube', skill, rule, ['true hollow volcano annulus uses configured innerRadius divided by outer radius', 'boiling orange lava bands, bursting hot bubbles, basalt lip and radiating fissures leave the center empty'],
                      warning=[layer('caldera_hollow_inner_outer_warning', boundaries, 'flicker', 'field', alpha=.45)],
                      cast=[layer('caldera_annular_lava_opening', lava, 'wave', 'field'), layer('caldera_basal_rim_rise', rim, 'rise', 'field')],
                      field=[layer('caldera_empty_center_lava_annulus', lava, 'wave', 'field'), layer('caldera_precise_boundaries', boundaries, 'flicker', 'field'),
                             layer('caldera_basalt_crater_lip', rim, 'still', 'field'), layer('caldera_hot_annular_fissures', fissures, 'flicker', 'field'),
                             layer('caldera_boiling_lava_bubbles', bubbles, 'rise', 'field')],
                      impact=[layer('caldera_burn_vulnerability', Mesh('#E6403B', 'rune').glyph('crystal', scale=.4).glyph('flame', scale=.24, color='#FFD053'), 'grow', 'unit', offset=(0, .9, 0)),
                              layer('caldera_hot_block_burst', Mesh('#FF9B2A').debris(12, .6, .12, size=.055), 'shatter', 'unit')])
    raise KeyError(skill)


def _mutant_zombie(skill, rule):
    if skill == 'frenzy':
        trait = Mesh('#E2685B', 'energy').ring(.81, width=.03).arc(.66, -140, 140, width=.04, color='#82D277')
        trait.extend(_ground_glyph('rune', scale=.5, color='#C0D888'))
        return _entry('mutant_zombie', skill, rule, ['crimson-jade tenacity and regeneration floor seal', 'soft green recovery blocks pulse after the actual health-spending trait trigger'],
                      cast=[layer('mutant_health_cost_tenacity_ring', trait, 'pulse', 'actor'),
                            layer('mutant_slow_regeneration_blocks', Mesh('#9BC87D', 'energy').debris(9, .65, .2, size=.065), 'rise', 'actor')],
                      impact=[layer('mutant_frenzy_dual_tone_flash', trait, 'grow', 'unit')])
    if skill == 'lunge':
        shock = _voxel_arc(.91, '#DBC06C', -180, 180, y=.1, width=.08, count=28)
        shock.ring(.65, width=.025, color='#FFF0AB').extend(_fractures('#D4B366', 7))
        ruins = Mesh('#8B7456').debris(13, .8, .1, size=.14)
        ruins.debris(10, .65, .2, '#777A69', size=.11, seed=4)
        charge = Mesh('#DEBC60', 'energy').arc(.62, -70, 170, y=.9, width=.065, axis='z').arc(.75, -160, 90, y=.9, width=.05, axis='z')
        return _entry('mutant_zombie', skill, rule, ['charge-scaled heavy ochre quake ring', 'smashed wood-and-stone cover fragments and white-gold ascending launch shock'],
                      windup=[layer('mutant_giant_arm_charge', charge, 'pulse', 'actor', offset=(0, 1.0, 0)),
                              layer('mutant_ground_pressure_charge', Mesh('#DFC172', 'energy').ring(.85, width=.028), 'pulse', 'actor')],
                      cast=[layer('mutant_heavy_smash_ring', shock, 'ripple', 'field'), layer('mutant_destroyed_cover_splinters', ruins, 'shatter', 'field')],
                      field=[layer('mutant_charge_scaled_quake', shock, 'ripple', 'field')],
                      impact=[layer('mutant_smash_airborne_arrow', Mesh('#FFE3A0', 'rune').glyph('arrow', scale=.45), 'rise', 'unit', offset=(0, .75, 0)),
                              layer('mutant_smash_dust', Mesh('#A2987B', 'smoke', .3).debris(12, .8, .12, size=.14), 'billow', 'unit')])
    if skill == 'rend':
        rock = Mesh('#484F4A').box(0, 0, 0, .8, .73, .75)
        for x, y, z in ((-.26, .1, -.25), (.24, -.18, .21), (.2, .23, -.2), (-.2, -.22, .16)):
            rock.box(x, y, z, .46, .35, .42, '#5B6056', rotation=(9, 15, 5))
        for x, z in ((-.2, -.15), (.21, .15), (-.05, .22)):
            rock.box(x, .39, z, .25, .065, .24, '#819A62')
        flight = Mesh('#E7BE6A', 'energy').line([(0, math.sin(math.pi * i / 16) * 2.5, -1 + i / 8) for i in range(17)], .022)
        crater = Mesh('#747764').debris(18, .85, .06, size=.13)
        crater.ring(.87, width=.04, color='#E0BE70').ring(.65, width=.022, color='#FFE1A0')
        return _entry('mutant_zombie', skill, rule, ['tumbling moss-topped deepslate boulder', 'ochre high-throw parabola joins the actual caster and landing target, then a dust quake and gold stun stars erupt'],
                      windup=[layer('mutant_raised_boulder', rock, 'rise', 'actor', offset=(.2, 1.65, .1))],
                      warning=[layer('mutant_boulder_landing_warning', Mesh('#E1BC68', 'energy').ring(.93, width=.027), 'pulse', 'field', alpha=.45),
                               layer('mutant_high_throw_parabola', flight, 'still', 'link', alpha=.6)],
                      cast=[layer('mutant_boulder_throw', rock, 'recoil', 'actor', offset=(.2, 1.65, .1)),
                            layer('mutant_boulder_arc', flight, 'still', 'link', alpha=.5)],
                      projectile=[layer('mutant_tumbling_moss_boulder', rock, 'spin', 'unit', speed=.75)],
                      field=[layer('mutant_boulder_descending', rock, 'fall', 'unit', offset=(0, 2.0, 0)), layer('mutant_boulder_landing_quake', crater, 'ripple', 'field')],
                      impact=[layer('mutant_boulder_stun_stars', _star_mesh('#FFCE6B', 11), 'shatter', 'unit'),
                              layer('mutant_boulder_deepslate_burst', crater, 'shatter', 'unit'),
                              layer('mutant_boulder_dust_front', Mesh('#AEA88A', 'smoke', .35).ring(.8, width=.12, material='smoke'), 'ripple', 'unit')])
    if skill == 'ironhide':
        vortex = Mesh('#6EB467', 'smoke', .3).helix(.65, 1.8, 2.4, segments=38, width=.12, center=(0, 1, 0))
        vortex.helix(.46, 1.55, 2, width=.065, segments=32, center=(0, .9, 0), color='#B5E997', material='energy', alpha=.55)
        growth = Mesh('#B9E8A0', 'energy').debris(12, .58, .25, size=.07)
        return _entry('mutant_zombie', skill, rule, ['hollow jade corpse-gas healing tornado', 'green-white square regeneration motes rise through the open core'],
                      windup=[layer('mutant_regeneration_prepare_vortex', vortex, 'coil', 'actor', alpha=.55)],
                      cast=[layer('mutant_hollow_regeneration_tornado', vortex, 'coil', 'actor'),
                            layer('mutant_regeneration_floor', Mesh('#79CA79', 'rune').ring(.82, width=.028).extend(_ground_glyph('heart', scale=.35, color='#C8F9AF')), 'pulse', 'actor')],
                      field=[layer('mutant_regeneration_channel_vortex', vortex, 'coil', 'actor')],
                      impact=[layer('mutant_finished_regeneration_motes', growth, 'rise', 'unit'),
                              layer('mutant_finished_healing_ripple', Mesh('#AFF0A1', 'energy').ring(.78, width=.035), 'ripple', 'unit')])
    if skill == 'carrion':
        pits = Mesh('#716D55')
        fractures = Mesh('#E0B95A', 'energy')
        for i in range(3):
            z = .17 + i * .33
            for side in (-1, 1):
                pits.box(side * .78, .03, z, .2, .12, .21, '#69705C', rotation=(0, i * 11, 0))
                pits.spike(side * .76, .14, z + .07, .42 + i * .08, .18, '#8A8870')
            pits.box(0, -.025, z, 1.6, .06, .24, '#524E3E')
            fractures.line([(-.76, .055, z - .08), (-.26, .08, z), (.14, .07, z - .03), (.78, .06, z + .08)], .032)
        links = Mesh('#F2D17E', 'energy')
        for start, end in ((.17, .5), (.5, .83)):
            links.line([(0, .18 + math.sin(math.pi * j / 12) * .75, start + (end - start) * j / 12) for j in range(13)], .025)
        warning = Mesh('#D6BD6C', 'energy').line([(-.92, .025, 0), (-.92, .025, 1), (.92, .025, 1), (.92, .025, 0)], .02)
        fear = Mesh('#A579C5', 'rune').glyph('skull', scale=.42).ring(.54, width=.027, axis='z')
        return _entry('mutant_zombie', skill, rule, ['three advancing rectangular rock-spike quake trenches', 'two gold jumping parabolas connect the line-shaped craters and violet fear waves break over victims'],
                      warning=[layer('mutant_triple_quake_rectangle_warning', warning, 'pulse', 'field', forward=True, alpha=.45),
                               layer('mutant_triple_quake_crack_warning', fractures, 'pulse', 'field', forward=True, alpha=.4)],
                      cast=[layer('mutant_three_crater_smash', pits, 'rise', 'field', forward=True),
                            layer('mutant_two_gold_rebound_arcs', links, 'wave', 'field', forward=True)],
                      field=[layer('mutant_three_quake_pits', pits, 'still', 'field', forward=True),
                             layer('mutant_advancing_hot_fractures', fractures, 'flicker', 'field', forward=True),
                             layer('mutant_rebound_arc_links', links, 'wave', 'field', forward=True)],
                      impact=[layer('mutant_violet_fear_shock', fear, 'ripple', 'unit', offset=(0, .8, 0)),
                              layer('mutant_quake_ochre_debris', Mesh('#D5B575').debris(16, .8, .13, size=.09), 'shatter', 'unit')])
    raise KeyError(skill)


def _yin_ground():
    mesh = Mesh(WHITE, 'energy')
    mesh.arc(.4, -180, 0, width=.4, color=WHITE, alpha=.75)
    mesh.arc(.4, 0, 180, width=.4, color='#2A3134', alpha=.85)
    mesh.ring(.8, y=.025, width=.022, color='#D6D5BB')
    mesh.ring(.2, width=.2, color=WHITE, center=(0, .012, -.4), alpha=.8)
    mesh.ring(.2, width=.2, color='#2A3134', center=(0, .012, .4), alpha=.85)
    mesh.ring(.045, width=.045, color='#242B2D', center=(0, .03, -.4))
    mesh.ring(.045, width=.045, color=WHITE, center=(0, .03, .4))
    return mesh


def _panda(skill, rule):
    yin = _yin_ground()
    if skill == 'belly':
        sparks = Mesh('#E8B663', 'energy')
        for i in range(3):
            angle = i * math.tau / 3
            sparks.ring(.09, y=.065, width=.025, center=(math.cos(angle) * .93, .065, math.sin(angle) * .93))
        return _entry('panda', skill, rule, ['pixel black-white yin-yang floor seal for stored taichi force', 'three amber force nodes accent the actual physical-shield passive proc'],
                      cast=[layer('panda_taichi_force_ground', yin, 'spin', 'actor', speed=.25),
                            layer('panda_three_amber_force_nodes', sparks, 'pulse', 'actor')],
                      impact=[layer('panda_force_amber_sparks', Mesh('#EAB05B', 'energy').debris(9, .65, .12, size=.045), 'shatter', 'unit')])
    if skill == 'tai_chi_strike':
        punch = _voxel_arc(.73, WHITE, -110, 90, y=.4, width=.08, count=18)
        punch.extend(_voxel_arc(.61, '#252D30', 70, 270, y=.42, width=.08, count=18))
        return _entry('panda', skill, rule, ['paired black-white taichi counterpunch crescents', 'earned amber heavy-strike shards and a yin-yang impact seal replace the basic swing'],
                      cast=[layer('panda_taichi_counterpunch', punch, 'sweep', 'actor', offset=(0, .4, .5))],
                      impact=[layer('panda_counterpunch_yin_seal', yin, 'ripple', 'unit'),
                              layer('panda_counterpunch_amber_burst', Mesh('#E8B35E', 'energy').debris(12, .72, .18, size=.055), 'shatter', 'unit')])
    if skill == 'roll':
        black = Mesh('#253134', 'energy').helix(.36, 1.8, 1.3, axis='z', segments=30, width=.075, center=(0, .45, -.6))
        white = Mesh(WHITE, 'energy').helix(.36, 1.8, 1.3, axis='z', segments=30, width=.05, center=(0, .45, -.6))
        for part in white.parts:
            part['points'] = [[-x, .9 - y, z] for x, y, z in part['points']]
        path = Mesh(WHITE, 'energy').line([(-.45, .1, 0), (.15, .3, .25), (-.3, .12, .55), (.4, .24, .85), (.1, .08, 1)], .04)
        path.line([(.45, .1, 0), (-.15, .3, .25), (.3, .12, .55), (-.4, .24, .85), (-.1, .08, 1)], .065, '#263034')
        return _entry('panda', skill, rule, ['interwoven black-white rolling airflow ribbons, not a model sphere', 'charged ground path spirals into a gold-white launch ring'],
                      windup=[layer('panda_roll_charge_yin', yin, 'spin', 'actor', speed=.65)],
                      cast=[layer('panda_roll_black_ribbon', black, 'coil', 'actor'), layer('panda_roll_white_ribbon', white, 'coil', 'actor')],
                      field=[layer('panda_roll_taichi_path', path, 'wave', 'field', forward=True)],
                      impact=[layer('panda_roll_landing_gold_ring', Mesh(GOLD, 'energy').ring(.73, width=.045).ring(.53, width=.025, color=WHITE), 'ripple', 'unit'),
                              layer('panda_roll_black_white_splinters', Mesh(WHITE).debris(8, .65, .18, size=.065).debris(8, .7, .12, '#293234', size=.07, seed=5), 'shatter', 'unit')])
    if skill == 'nap':
        dome = Mesh('#FFF0C5', 'glass', .1).sphere(.85, center=(0, .6, 0), segments=12, rings=6)
        dome.arc(.88, -90, 90, width=.022, color=WHITE, axis='z', center=(0, .4, 0))
        dome.arc(.88, -90, 90, width=.022, color=GOLD, axis='x', center=(0, .4, 0))
        dome.ring(.82, y=.35, width=.025, color=WHITE).ring(.57, y=1.06, width=.018, color=GOLD)
        shock = Mesh('#EFD083', 'energy').ring(.91, width=.047).ring(.69, width=.028, color=WHITE)
        shock.spokes(12, .62, .93, width=.023)
        taunt = Mesh('#DD7757', 'rune').glyph('crystal', scale=.43).glyph('target', scale=.25, color=GOLD)
        return _entry('panda', skill, rule, ['gold-white spherical defensive stance dome over a rotating yin-yang ground seal', 'completed stance sends a gold reactive shock ring and red-gold taunt emblem'],
                      windup=[layer('panda_prone_prepare_yin', yin, 'spin', 'actor', speed=.25)],
                      warning=[layer('panda_prone_channel_warning', Mesh(GOLD, 'energy').ring(.85, width=.025), 'pulse', 'field', alpha=.3)],
                      cast=[layer('panda_defensive_stance_dome', dome, 'grow', 'actor'), layer('panda_prone_yin_ground', yin, 'spin', 'actor', speed=.2)],
                      field=[layer('panda_live_defensive_dome', dome, 'pulse', 'actor'), layer('panda_live_prone_yin_seal', yin, 'spin', 'actor', speed=.2)],
                      impact=[layer('panda_gold_retaliation_wave', shock, 'ripple', 'unit', scale=(3.2, 1, 3.2)),
                              layer('panda_red_gold_taunt', taunt, 'grow', 'unit', offset=(0, 1.1, 0))])
    if skill == 'sneeze':
        wind = Mesh('#F1F4D8', 'glass', .55)
        for i, radius in enumerate((.28, .5, .74, .96)):
            wind.arc(radius, -42.5, 42.5, y=.4 + i * .12, width=.045 + i * .008, color=WHITE if i % 2 == 0 else '#D6E5D4')
        wind.line([(0, .62, 0), (-.18, .72, .25), (.18, .62, .53), (-.2, .9, .74), (0, .75, 1)], .055, '#F2F7DA', 'smoke', .5)
        leaves = Mesh('#86BD61', 'glass', .8)
        for i in range(13):
            z = .18 + i / 16
            x = math.sin(i * 2.399963) * z * .62
            leaves.shard(x, .35 + i % 3 * .2, z, .045, .16, .03, rotation=(35, i * 17, -50))
        return _entry('panda', skill, rule, ['broad eighty-five-degree white-jade spiral sneeze fan', 'green bamboo-leaf pixels and gold disarm sparks follow the actual fan, with a separate recoil arc'],
                      cast=[layer('panda_white_jade_sneeze_fan', wind, 'wave', 'field'), layer('panda_sneeze_bamboo_leaf_scatter', leaves, 'flutter', 'field'),
                            layer('panda_sneeze_recoil_arc', Mesh('#D3EFE1', 'energy').arc(.74, 90, 270, width=.045), 'ripple', 'actor')],
                      field=[layer('panda_forward_sneeze_wind', wind, 'wave', 'field'), layer('panda_forward_bamboo_leaves', leaves, 'flutter', 'field')],
                      impact=[layer('panda_disarm_gold_stars', _star_mesh(GOLD, 8), 'shatter', 'unit'),
                              layer('panda_disarm_crossed_blade', Mesh('#DAC274', 'rune').glyph('sword', scale=.33).line([(-.3, .3, .04), (.3, -.3, .04)], .035, '#C65A51'), 'grow', 'unit', offset=(0, .95, 0))])
    if skill == 'grove':
        stalks = Mesh('#69A354', 'energy', .7)
        leaves = Mesh('#8DCA63', 'glass', .8)
        # These seams decorate one confirmed world-axis block, never a planned enclosure.
        for x in (-.502, .502):
            for z in (-.502, .502):
                stalks.line([(x, -.49, z), (x, .49, z)], .014, '#739B4F')
        for axis in ('x', 'z'):
            for side in (-.503, .503):
                for y in (-.35, .08, .39):
                    points = [(-.48, y, side), (-.19, y + .025, side), (.17, y - .018, side), (.48, y, side)]
                    if axis == 'x':
                        points = [(z, y, x) for x, y, z in points]
                    stalks.line(points, .018, '#94B660')
                for y, shift in ((-.22, -.11), (.24, .09)):
                    points = [(shift - .12, y - .1, side), (shift, y, side), (shift + .09, y + .14, side)]
                    vein = [(shift, y, side), (shift + .14, y + .04, side), (shift + .09, y + .14, side)]
                    if axis == 'x':
                        points = [(z, y, x) for x, y, z in points]
                        vein = [(z, y, x) for x, y, z in vein]
                    leaves.line(points, .019).line(vein, .014, '#D6ED98')
        footing = Mesh('#8DDA74', 'energy').ring(.96, width=.025)
        for i in range(24):
            angle = i * math.tau / 24
            x, z = math.cos(angle) * .96, math.sin(angle) * .96
            footing.box(x, .02, z, .07, .03, .07)
        vamp = Mesh('#94CF75', 'energy').ring(.72, width=.026).ring(.43, width=.018, color='#D6ED98')
        vamp.extend(_star_mesh('#AEDE8E', 10, .74, .08)).extend(_ground_glyph('fang', scale=.32, color='#DFECC4'))
        return _entry('panda', skill, rule, ['jade-gold vine seams and leaf veins decorate only confirmed one-metre bamboo blocks', 'jade impact and life-steal star circles light the interior without rotating or inventing physical walls'],
                      warning=[layer('panda_bamboo_footing_warning', footing, 'pulse', 'field', alpha=.45)],
                      cast=[layer('panda_bamboo_wall_rise', stalks, 'flicker', 'terrain', terrain='bamboo_block'),
                            layer('panda_bamboo_new_leaves', leaves, 'flicker', 'terrain', terrain='bamboo_block')],
                      field=[layer('panda_bamboo_enclosure_stalks', stalks, 'flicker', 'terrain', terrain='bamboo_block'),
                             layer('panda_bamboo_enclosure_leaves', leaves, 'flicker', 'terrain', terrain='bamboo_block'),
                             layer('panda_jade_life_steal_stars', vamp, 'pulse', 'field')],
                      impact=[layer('panda_bamboo_ground_shock', Mesh('#A8D78B', 'energy').ring(.76, width=.035), 'ripple', 'unit'),
                              layer('panda_bamboo_leaf_impact', leaves, 'shatter', 'unit', scale=(.7, .7, .7))])
    raise KeyError(skill)


def _phantom(skill, rule):
    navy = '#203669'
    cyan = '#73C9EB'
    green = '#6BDEAF'
    if skill == 'nightfall':
        eye = Mesh(green, 'rune').glyph('crystal', scale=.57, width=.027).glyph('eye', scale=.38, color='#C2FFE0')
        aura = Mesh(navy, 'energy').ring(.83, width=.035).ring(.63, width=.025, color=cyan)
        aura.extend(_ground_glyph('eye', scale=.35, color=green))
        return _entry('phantom', skill, rule, ['glowing green diamond night-hunt eye over low-health prey', 'night-blue acceleration and energy-return floor ring'],
                      cast=[layer('phantom_low_health_hunt_eye', eye, 'pulse', 'unit', offset=(0, 1.1, 0)),
                            layer('phantom_night_energy_floor', aura, 'ripple', 'actor')],
                      impact=[layer('phantom_hunt_eye_reveal', eye, 'grow', 'unit', offset=(0, 1.1, 0)),
                              layer('phantom_energy_blue_stars', _star_mesh(cyan, 6), 'rise', 'unit')])
    if skill == 'climb':
        ribbons = Mesh(cyan, 'energy')
        for side in (-1, 1):
            points = [(side * .15, .6, .2), (side * .55, .67, -.35), (side * .78, .72, -.85), (side * .58, .88, -1.6)]
            ribbons.line(points, .065, '#446CC2').line(points, .027, '#B8E8FF')
        landing = Mesh(cyan, 'energy').ring(.91, width=.025).arc(.74, -100, 100, width=.02, color=navy)
        return _entry('phantom', skill, rule, ['paired indigo-skyblue high-speed gliding ribbons', 'the small actual landing circle is distinct from a damaging dive zone'],
                      cast=[layer('phantom_glide_double_ribbons', ribbons, 'wave', 'actor'),
                            layer('phantom_glide_tail_stars', _star_mesh('#A6DEEE', 6, .6, .6), 'flutter', 'actor')],
                      warning=[layer('phantom_glide_landing_warning', landing, 'pulse', 'field', alpha=.35)],
                      field=[layer('phantom_glide_landing_ripple', landing, 'ripple', 'field')],
                      impact=[layer('phantom_glide_blue_release', ribbons, 'shatter', 'unit', scale=(.5, .5, .5))])
    if skill == 'dive':
        ring = _voxel_arc(.9, navy, -180, 180, width=.07, count=24)
        ring.ring(.76, y=.03, width=.025, color='#C7EEFF').spokes(8, .52, .91, width=.018, color=cyan)
        descent = Mesh('#3B579B', 'energy').line([(-.38, 2.65, -1.35), (-.2, 1.6, -.7), (0, .08, 0)], .1)
        descent.line([(.38, 2.65, -1.35), (.2, 1.6, -.7), (0, .08, 0)], .1)
        descent.line([(0, 2.55, -1.35), (0, 1.5, -.7), (0, .09, 0)], .025, WHITE)
        return _entry('phantom', skill, rule, ['slanted deep-blue white-edged descending impact streaks', 'dark wing-dive landing ring and green hunt-mark shards'],
                      warning=[layer('phantom_dive_ground_warning', ring, 'pulse', 'field', alpha=.4)],
                      cast=[layer('phantom_dive_slanted_descent', descent, 'fall', 'unit'), layer('phantom_dive_landing_ring', ring, 'ripple', 'field')],
                      field=[layer('phantom_dive_actual_ring', ring, 'ripple', 'field')],
                      impact=[layer('phantom_dive_crystal_shock', Mesh(cyan, 'glass', .7).debris(14, .75, .12, size=.06), 'shatter', 'unit'),
                              layer('phantom_dive_hunt_diamond', Mesh(green, 'rune').glyph('crystal', scale=.42), 'grow', 'unit', offset=(0, .8, 0))])
    if skill == 'bank':
        floor = Mesh('#8A74B6', 'glass', .25).ring(.58, width=.38, material='glass', alpha=.23)
        floor.helix(.79, .06, 2.8, color='#C4B4E8', width=.018, segments=40, center=(0, .035, 0))
        mist = Mesh('#A99ACB', 'smoke', .25).debris(14, .79, .13, size=.14)
        moons = Mesh('#E0DCC2', 'energy')
        for i in range(5):
            angle = i * math.tau / 5
            moons.extend(_voxel_arc(.1, '#E8DEA6' if i % 2 == 0 else '#D5DBE8', -50, 230, width=.018, count=9,
                                    axis='z', center=(math.cos(angle) * .63, .65 + i % 2 * .25, math.sin(angle) * .63)))
        stars = _star_mesh('#F4DE99', 10, .85, .42)
        return _entry('phantom', skill, rule, ['swirling indigo-lavender sleep-dust pool', 'slow silver-gold voxel crescents and four-corner stars drift above pale violet fog'],
                      warning=[layer('phantom_sleep_pool_warning', Mesh('#BAA5DF', 'energy').ring(.93, width=.018), 'pulse', 'field', alpha=.4),
                               layer('phantom_sleep_moon_warning', moons, 'pulse', 'field', alpha=.4)],
                      cast=[layer('phantom_sleep_dust_release', stars, 'flutter', 'field'), layer('phantom_sleep_lavender_pool', floor, 'grow', 'field')],
                      field=[layer('phantom_sleep_spiral_floor', floor, 'spin', 'field', speed=.13), layer('phantom_sleep_lavender_mist', mist, 'billow', 'field'),
                             layer('phantom_sleep_silver_gold_moons', moons, 'flutter', 'field', speed=.3), layer('phantom_sleep_four_corner_stars', stars, 'rise', 'field')],
                      impact=[layer('phantom_sleep_moon_particles', moons, 'flutter', 'unit'),
                              layer('phantom_sleep_star_drift', stars, 'rise', 'unit')])
    if skill == 'flyby':
        track = Mesh(navy, 'glass', .35).box(0, .035, .5, 1.7, .035, 1, navy, 'glass', .28)
        arrows = Mesh(green, 'energy')
        for i in range(7):
            z = .11 + i * .13
            arrows.line([(-.82, .08, z - .045), (0, .11, z + .04), (.82, .08, z - .045)], .025)
            arrows.line([(-.75, .06, z - .055), (0, .07, z + .02), (.75, .06, z - .055)], .017, '#6D92C9')
        trails = Mesh(cyan, 'energy').line([(-.52, .58, 0), (-.38, .72, .3), (-.56, .63, .64), (-.45, .8, 1)], .025)
        trails.line([(.52, .58, 0), (.38, .72, .3), (.56, .63, .64), (.45, .8, 1)], .025, '#55A68E')
        shattered = Mesh('#E47ADF', 'glass', .85)
        for i in range(12):
            angle = i * math.tau / 12
            shattered.shard(math.cos(angle) * .58, .3 + i % 3 * .16, math.sin(angle) * .58,
                            .105, .48, .09, '#DF70D8' if i % 2 == 0 else '#8AF3E7', rotation=(30, i * 30, -35))
        shattered.extend(_star_mesh('#B6F1F2', 6, .4, .55))
        return _entry('phantom', skill, rule, ['fourteen-metre midnight-blue neon-green V-arrow airstrike lane follows dragged start and end', 'paired airborne wing trails and magenta-cyan shattered dream critical crystals'],
                      cast=[layer('phantom_airstrike_navy_lane', track, 'grow', 'field', forward=True),
                            layer('phantom_airstrike_green_chevrons', arrows, 'wave', 'field', forward=True)],
                      field=[layer('phantom_live_airstrike_floor', track, 'pulse', 'field', forward=True),
                             layer('phantom_live_airstrike_v_arrows', arrows, 'wave', 'field', forward=True),
                             layer('phantom_formation_double_air_trail', trails, 'wave', 'field', forward=True)],
                      impact=[layer('phantom_dreambreak_magenta_cyan_crystals', shattered, 'shatter', 'unit'),
                              layer('phantom_dreambreak_white_flash', Mesh('#E6FDFF', 'energy').ring(.52, y=.28, width=.035, axis='z'), 'grow', 'unit')])
    raise KeyError(skill)


def build(hero, skill, rule):
    if hero not in HEROES:
        raise KeyError(hero)
    if skill not in SKILLS[hero]:
        raise KeyError((hero, skill))
    authors = {
        'chicken_jockey': _chicken_jockey, 'drowned': _drowned, 'enderman': _enderman,
        'ghast': _ghast, 'guardian': _guardian, 'iron_golem': _iron_golem,
        'killer_rabbit': _killer_rabbit, 'magma_cube': _magma_cube,
        'mutant_zombie': _mutant_zombie, 'panda': _panda, 'phantom': _phantom,
    }
    return authors[hero](skill, rule)
