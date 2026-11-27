"""Six shield motherboards, recipient status scenes, and source-private stack motifs."""

import math

from vfx_scene_primitives import Mesh, layer, scene


REFERENCE = 'docs/art-concepts/skill-vfx/00-shared-shields-and-auras-vfx.jpg'


def shields():
    result = {}
    white = Mesh('#EAF4FF', 'glass', .33)
    folds = Mesh('#FFFFFF', 'glass', .65)
    for y, radius, count in ((-.55, .7, 12), (-.2, .76, 12), (.15, .7, 12), (.45, .55, 10), (.68, .29, 8)):
        for i in range(count):
            a = math.tau * i / count
            if y < .45 and math.sin(a) > .72:
                continue
            white.box(math.cos(a) * radius, y, math.sin(a) * radius, .26, .22, .24)
            folds.box(math.cos(a) * radius, y + .105, math.sin(a) * radius,
                      .275, .026, .255, alpha=.55)
    result['universal'] = scene(REFERENCE, ['folded white translucent shell', 'white foot rune'],
                               field=[layer('white-glass-shell', white, 'pulse'),
                                      layer('white-folds', folds, 'still'),
                                      layer('white-foot-ring', Mesh('#FFFFFF').ring(.76, y=-.74), 'spin')])

    plates = Mesh('#DA781C', 'solid')
    edges = Mesh('#FFD65E', 'energy')
    for i in range(6):
        a = i * math.tau / 6
        x, z = math.cos(a) * .69, math.sin(a) * .69
        plates.box(x, 0, z, .36, 1.1, .13, rotation=(0, 90 - i * 60, 0))
        for y in (-.48, .48):
            plates.box(x, y, z, .47, .13, .19, '#FFAD2E', rotation=(0, 90 - i * 60, 0))
        edges.box(x, .04, z, .42, .035, .23, rotation=(0, 90 - i * 60, 0))
        for side in (-1, 1):
            plates.box(x + math.sin(a) * side * .18, .63, z - math.cos(a) * side * .18,
                       .15, .2, .15, '#F5A127')
    result['physical'] = scene(REFERENCE, ['six amber heavy armor plates', 'gold seams and sparks'],
                              field=[layer('orange-hex-plates', plates), layer('amber-live-seams', edges, 'flicker')])

    crystals = Mesh('#AB56E7', 'glass', .67)
    magic_runes = Mesh('#EBBCFF', 'rune', .8)
    for y, radius, count in ((-.55, .63, 10), (-.16, .76, 12), (.22, .64, 10), (.55, .43, 8), (.73, .13, 4)):
        for i in range(count):
            a = i * math.tau / count
            if y < .55 and math.sin(a) > .74:
                continue
            crystals.box(math.cos(a) * radius, y, math.sin(a) * radius, .25, .25, .25,
                         '#DC87FF' if i % 3 == 0 else '#A53AEA')
    for i in range(7):
        a = math.tau * i / 7
        x, z = math.cos(a) * .99, math.sin(a) * .99
        y = -.05 + (i % 3) * .28
        magic_runes.box(x, y, z, .22, .07, .07).box(x, y, z, .07, .22, .07)
    result['magic'] = scene(REFERENCE, ['purple faceted crystal dome', 'lilac floating runes'],
                           field=[layer('purple-crystal-dome', crystals, 'pulse'),
                                  layer('purple-rune-circuit', magic_runes.ring(.69, y=-.62), 'spin', speed=.35)])

    obsidian = Mesh('#131424', 'solid')
    locks = Mesh('#61E4F3', 'rune')
    for i in range(10):
        a = i * math.tau / 10
        points = []
        for step, (y, radius) in enumerate(((-.56, .68), (-.21, .76), (.14, .65), (.47, .47), (.7, .21))):
            x, z = math.cos(a) * radius, math.sin(a) * radius
            if y < .47 and math.sin(a) > .74:
                continue
            obsidian.box(x, y, z, .28, .27, .28, '#151821' if step % 2 else '#262833')
            points.extend([(x * 1.06, y - .14, z * 1.06), (x * 1.06, y + .14, z * 1.06)])
        if len(points) > 1:
            locks.line(points, .014)
    locks.ring(.75, y=-.63, width=.018)
    result['black'] = scene(REFERENCE, ['hollow obsidian heavy dome', 'cyan lock seams'],
                           field=[layer('black-obsidian-vault', obsidian), layer('cyan-control-locks', locks, 'flicker')])

    barrier = Mesh('#A8F5FF', 'glass', .75)
    for i in range(18):
        a = math.radians(55 + i * 250 / 17)
        barrier.box(math.cos(a) * .69, math.sin(a) * .73, .48, .18, .18, .14,
                    '#E7FFFF' if i % 3 == 0 else '#88E2F1', rotation=(0, 0, math.degrees(a)))
    barrier.arc(.7, 55, 305, width=.04, axis='z', center=(0, 0, .5), color='#FFFFFF')
    result['projectile'] = scene(REFERENCE, ['vertical cyan-white blocking arc', 'open center and bright edge'],
                                field=[layer('arrow-blocking-plane', barrier, 'pulse')])

    diamond = Mesh('#FFF0A3', 'rune')
    for i in range(16):
        t = i / 4
        x, y = ((t * .7, .7 - t * .7) if i < 4 else
                ((8 - i) / 4 * .7, -(i - 4) / 4 * .7) if i < 8 else
                (-(i - 8) / 4 * .7, -.7 + (i - 8) / 4 * .7) if i < 12 else
                (-(16 - i) / 4 * .7, (i - 12) / 4 * .7))
        diamond.box(x, y, 0, .19, .19, .12, '#FFDA63', 'solid')
        diamond.box(x * .88, y * .88, .075, .095, .095, .04, '#FFFFFF', 'energy')
    orbit = Mesh('#FFD36A', 'energy')
    orbit.ring(.39, width=.022, axis='z', center=(.52, -.03, .13))
    orbit.ring(.48, width=.015, axis='z', center=(.62, -.02, .15))
    orbit.shard(.5, 0, .14, .29, .38, .25, '#E7A4FF', material='glass')
    orbit.box(.5, 0, .14, .25, .25, .25, '#B846ED', 'glass', .72)
    result['spell'] = scene(REFERENCE, ['gold-white diamond counter seal', 'small orbiting purple prism'],
                           field=[layer('single-spell-diamond', diamond, 'pulse', offset=(0, 0, .65)),
                                  layer('spell-counter-orbit', orbit, 'spin', speed=.25, offset=(0, 0, .65), axis='z')])
    for name, definition in result.items():
        definition['placement'] = 'body'
        definition['facing'] = name in {'projectile', 'spell'}
        for item in definition['stages']['field']:
            item['space'] = 'unit'
    return result


MARKS = {
    'bone_notch': ('bone', '#F6EEE1', '#BB3D51'),
    'dragon_crack': ('crystal', '#DB7FF1', '#8D387E'),
    'sculk_echo': ('sound', '#5EE2E0', '#193E4D'),
    'zombie_scent': ('skull', '#A1BC68', '#485D3A'),
    'enderman_offended_060': ('crystal', '#CF95F3', '#F2DEFF'),
    'piglin_wanted_060': ('coin', '#FFCC55', '#F3F0C8'),
    'zombified_piglin_grudge': ('sword', '#FFCF64', '#C9414A'),
    'chicken_quarry_v6': ('target', '#FFE3A7', '#B6533C'),
    'wither_blight': ('skull', '#9C70C4', '#393047'),
    'charged_static_v6': ('lightning', '#7CEFFF', '#EDF9FF'),
    'killer_rabbit_laceration_v6': ('fang', '#F3E1CF', '#C82E4B'),
}

VISIBLE_FORMS = {'wither_chorus_050', 'charged_fuse_060', 'piglin_brute_fury', 'piglin_trade_060', 'ethereal'}


def ground_glyph(name, scale=1, color='#FFFFFF', width=.025):
    result = Mesh(color, 'rune').glyph(name, scale=scale, width=width)
    for part in result.parts:
        if 'points' in part:
            part['points'] = [[x, z + .035, y] for x, y, z in part['points']]
        if 'center' in part:
            x, y, z = part['center']
            part['center'] = [x, z + .035, y]
            if part.get('axis') == 'z':
                part['axis'] = 'y'
    return result


def status(key, rule):
    kind, mechanic = rule.get('kind', ''), rule.get('mechanic', '')
    if mechanic in {'invisible', 'camouflage'} or kind == 'form' and key not in VISIBLE_FORMS:
        return {'hidden': True, 'reason': 'concealment, posture, or a world-anchored form already owned by its actor/field'}
    color = rule.get('color', '#C6D5D9')
    placement = 'head' if kind == 'mark' or mechanic in {'fear', 'stun', 'sleep', 'charm', 'taunt', 'silence'} else 'body'
    details = [f'persistent {key} follows recipient', 'expires with authoritative state lease']

    if key in VISIBLE_FORMS:
        if key == 'charged_fuse_060':
            core = Mesh('#6CE3F2', 'glass', .55).box(0, 0, .48, .31, .35, .12)
            core.glyph('lightning', center=(0, .04, .56), scale=.35, color='#E0FDFF')
            mesh = [layer('high-pressure-chest-core', core, 'pulse', space='unit'),
                    layer('high-pressure-cyan-fuse-orbit', Mesh('#A4F7FE').ring(.53, y=-.35, width=.022), 'spin', space='unit')]
        elif key == 'wither_chorus_050':
            heads = Mesh('#A6DFFE', 'rune')
            for i, x in enumerate((-.63, 0, .63)):
                heads.glyph('skull', center=(x, .48 if i == 1 else .26, .16), scale=.3, width=.016)
                heads.spike(x, .04, .15, .29, .16, '#4B86CC', material='smoke', alpha=.45)
            mesh = [layer('three-soul-flames-and-skull-seals', heads, 'wave', space='unit'),
                    layer('three-soul-chorus-score', Mesh('#C1DDFF').ring(.63, y=-.4, width=.02).spokes(3, .3, .62, y=-.4),
                          'spin', space='unit', speed=.4)]
        elif key == 'piglin_brute_fury':
            flame = Mesh('#E45527', 'smoke', .35)
            for i in range(12):
                a = i * math.tau / 12
                flame.spike(math.cos(a) * .57, -.3 + (i % 3) * .12, math.sin(a) * .57, .68, .16)
            mesh = [layer('brute-fourfold-ember-vault', flame, 'flicker', space='unit'),
                    layer('brute-red-gold-battle-circuits', Mesh('#FFD570').ring(.64, y=-.55, width=.03)
                          .ring(.54, y=-.25, width=.018), 'spin', space='unit', speed=.35)]
        elif key == 'piglin_trade_060':
            ingots = Mesh('#F5C644', 'solid')
            for i in range(5):
                a = i * math.tau / 5
                x, z = math.cos(a) * .67, math.sin(a) * .67
                ingots.box(x, -.15, z, .22, .1, .12).box(x, -.07, z, .17, .045, .09, '#FFF0A4')
            mesh = [layer('trade-window-five-gold-ingots', ingots, 'orbit', space='unit', speed=.5),
                    layer('trade-window-gold-seal', Mesh('#FFE18B').ring(.69, y=-.25, width=.02), 'pulse', space='unit')]
        else:
            vapor = Mesh('#E3F5FC', 'smoke', .28)
            for i in range(7):
                a = i * math.tau / 7
                vapor.spike(math.cos(a) * .43, (i % 2 - .5) * .35, math.sin(a) * .43, .9, .2)
            mesh = [layer('ethereal-white-vapor-column', vapor, 'billow', space='unit'),
                    layer('ethereal-spectral-current', Mesh('#A4D9EA').helix(.46, 1.2, 1.6, width=.015), 'coil', space='unit')]
        definition = scene(REFERENCE, details + ['non-concealing visible form aura'], field=mesh)
        definition['placement'] = 'body'
        return definition

    if key in {'poison', 'sculk_echo', 'chicken_flock_v6'}:
        total = {'poison': 4, 'sculk_echo': 3, 'chicken_flock_v6': 5}[key]
        motif = {'poison': 'fang', 'sculk_echo': 'sound', 'chicken_flock_v6': 'feather'}[key]
        tint = {'poison': '#63DD74', 'sculk_echo': '#6EDED9', 'chicken_flock_v6': '#FFF0BD'}[key]
        stages = []
        for i in range(total):
            x = (i - (total - 1) * .5) * .22
            emblem = Mesh(tint, 'rune').glyph(motif, center=(x, 0, 0), scale=.19, width=.014)
            if key == 'poison':
                emblem.shard(x, -.14, 0, .1, .17, .06, '#20A958', material='glass')
            stages.append(layer(key + '-tier-' + str(i + 1), emblem, 'pulse', space='unit', billboard=True,
                                whenBuff=key, minStacks=i + 1))
        if key == 'chicken_flock_v6':
            stages.append(layer('chicken-flock-gold-wind', Mesh('#F5D77A').arc(.7, 0, 290, width=.02), 'spin', space='unit'))
        definition = scene(REFERENCE, details + ['one lit motif per authoritative stack'], field=stages)
        definition['placement'] = 'head' if key != 'chicken_flock_v6' else 'ground'
        return definition

    if key in {'break_passive', 'guardian_prism_sear_v6', 'spider_ambush_v6', 'wither'}:
        if key == 'break_passive':
            glyph = Mesh('#D65B9C', 'glass', .6)
            for i, (x, y, turn) in enumerate(((-.22, .14, -24), (.16, .2, 26), (-.06, -.23, 15))):
                glyph.shard(x, y, 0, .22, .4, .07, rotation=(0, 0, turn))
            glyph.line([(-.17, .4, .05), (.04, .13, .05), (-.09, -.03, .05), (.15, -.37, .05)], .022, '#EAA9E1')
            mesh = [layer('broken-passive-crimson-violet-shield', glyph, 'pulse', space='unit', billboard=True)]
            placement = 'head'
        elif key == 'guardian_prism_sear_v6':
            glyph = Mesh('#A262D8', 'glass', .55).shard(0, 0, 0, .43, .62, .13)
            glyph.line([(-.12, .3, .09), (.05, .08, .09), (-.08, -.09, .09), (.16, -.3, .09)], .022, '#EAC8FF')
            mesh = [layer('prism-seared-purple-crack', glyph, 'pulse', space='unit', billboard=True)]
            placement = 'head'
        elif key == 'spider_ambush_v6':
            mesh = [layer('spider-ambush-black-red-floor-sigil', Mesh('#612534').ring(.63, width=.035)
                          .spokes(8, .3, .66, width=.024, color='#A34B50'), 'pulse', space='unit')]
            placement = 'ground'
        else:
            heart = Mesh('#806477', 'rune').glyph('heart', scale=.36, width=.02)
            heart.line([(0, .36, .02), (-.11, .03, .02), (.13, -.14, .02), (-.09, -.43, .02)], .022, '#C191A5')
            mesh = [layer('wither-rose-fallen-ash-heart', heart, 'pulse', space='unit', billboard=True),
                    layer('wither-heart-ash', Mesh('#594F57', 'smoke', .3).debris(5, .3, -.25, size=.045), 'fall', space='unit')]
            placement = 'head'
        definition = scene(REFERENCE, details + ['dedicated status silhouette'], field=mesh)
        definition['placement'] = placement
        return definition

    if key in MARKS:
        glyph, color, accent = MARKS[key]
        mark = Mesh(color, 'rune').glyph(glyph, scale=.65, width=.025)
        if key == 'sculk_echo':
            mark.line([(-.36, -.25, 0), (-.36, -.52, 0), (0, -.65, 0), (.36, -.52, 0), (.36, -.25, 0)], .022)
        elif key == 'bone_notch':
            for i in range(6):
                a = i * math.tau / 6
                mark.spike(math.cos(a) * .32, math.sin(a) * .32, -.03, .35, .065, accent,
                           rotation=(0, 0, 90 - i * 60))
        elif key == 'dragon_crack':
            mark.line([(-.15, .4, .04), (.12, .16, .04), (-.07, -.09, .04), (.16, -.4, .04)], .024, accent)
        elif key == 'piglin_wanted_060':
            mark.glyph('crown', center=(0, .35, .025), scale=.43, color='#FFF0A6', width=.018)
        elif key == 'zombified_piglin_grudge':
            mark.glyph('sword', center=(-.2, 0, .025), scale=.53, color='#DD4B4F', width=.027)
            mark.glyph('sword', center=(.2, 0, .025), scale=.53, color='#FFCF64', width=.027)
        else:
            mark.ring(.48, width=.014, axis='z', color=accent)
        fog = Mesh(accent, 'smoke', .25).debris(5, radius=.35, y=-.3, size=.07)
        definition = scene(REFERENCE, details + [f'dedicated {glyph} emblem'],
                           field=[layer(key + '-symbol', mark, 'pulse', space='unit', billboard=True),
                                  layer(key + '-motif-wisps', fog, 'billow', space='unit')])
        definition['placement'] = 'head'
        return definition

    if key == 'dragon_crystal_ready_v6':
        crystals = Mesh('#D77CEC', 'glass', .68)
        for i in range(3):
            a = i * math.tau / 3
            crystals.shard(math.cos(a) * .55, .08, math.sin(a) * .55, .19, .4, .19)
        seal = Mesh('#F1B6FA', 'rune').glyph('crystal', center=(0, .02, .48), scale=.3, width=.015)
        definition = scene(REFERENCE, details + ['three reserved magenta crystal fragments, not an active shield'],
                           field=[layer('reserved-dragon-crystal-fragments', crystals, 'orbit', space='unit', speed=.4),
                                  layer('reserved-dragon-crystal-chest-seal', seal, 'pulse', space='unit')])
    elif key == 'reef_spines':
        spines = Mesh('#5EB3A0', 'solid')
        tips = Mesh('#EC9C58', 'energy')
        for i in range(10):
            a = i * math.tau / 10
            x, z = math.cos(a) * .58, math.sin(a) * .58
            spines.spike(x, -.05, z, .55, .17, rotation=(0, 0, 12))
            tips.spike(x, .23, z, .16, .08)
        definition = scene(REFERENCE, details + ['prismarine body spines with orange tips, armor buff not a shield'],
                           field=[layer('guardian-ten-prismarine-spines', spines, 'still', space='unit'),
                                  layer('guardian-orange-spine-tips', tips, 'flicker', space='unit')])
    elif key == 'zombie_march':
        chains = Mesh('#7A5143', 'solid', .7)
        for side in (-1, 1):
            for i in range(4):
                chains.ring(.09, width=.021, axis='z', center=(side * .33, -.39 + i * .16, .35), segments=8)
        chains.glyph('skull', center=(0, -.1, .51), scale=.26, color='#D9A55E', width=.016)
        definition = scene(REFERENCE, details + ['rust ankle chains and horde skull, no decorative fake shield'],
                           field=[layer('zombie-march-rust-chains', chains, 'wave', space='unit')])
    elif key == 'ravager_momentum_v6':
        charge = []
        for i in range(4):
            tusk = Mesh('#DFC9A0', 'solid').shard((i - 1.5) * .22, .11, .45, .12, .29, .13)
            tusk.box((i - 1.5) * .22, .025, .45, .15, .035, .19, '#C49861', 'rune')
            charge.append(layer('ravager-charge-tusk-' + str(i + 1), tusk, 'still', space='unit',
                                whenBuff=key, minStacks=i + 1))
        charge.append(layer('ravager-full-momentum-tusk-arc', Mesh('#F1D29A').arc(.64, 25, 155, width=.025),
                            'flicker', space='unit', whenBuff=key, minStacks=4))
        definition = scene(REFERENCE, details + ['one grounded ivory tusk per momentum tier'], field=charge)
        placement = 'ground'
    elif key == 'skeleton_draw':
        arrows = Mesh('#F4D884', 'energy')
        for i in range(8):
            a = i * math.tau / 8
            x, z = math.cos(a) * .65, math.sin(a) * .65
            arrows.tube([(x, -.2, z), (x, .38, z)], .018, '#F9E8B8')
            arrows.spike(x, .45, z, .18, .1, '#FFF3CF')
        definition = scene(REFERENCE, details + ['golden revolving bone arrow constellation'],
                           field=[layer('golden-bone-arrow-constellation', arrows, 'orbit', space='unit', speed=.65),
                                  layer('golden-quiver-halo', Mesh('#FFE5A8').ring(.67, y=-.22), 'pulse', space='unit')])
    elif key in {'skeleton_stride_040', 'haste', 'echo_stride'}:
        halo = Mesh('#E8CB74' if key.startswith('skeleton') else color).ring(.65, width=.03)
        arrows = Mesh(color, 'energy')
        for i in range(4):
            a = i * math.tau / 4
            arrows.glyph('arrow', center=(math.cos(a) * .43, .26, math.sin(a) * .43), scale=.22, width=.012)
        definition = scene(REFERENCE, details + ['foot speed circuit and upward chevrons'],
                           field=[layer('speed-foot-circuit', halo, 'spin', space='unit'),
                                  layer('speed-upward-chevrons', arrows, 'rise', space='unit')])
        placement = 'ground'
    elif key in {'panda_tai_chi_v6'}:
        yin = Mesh('#E7ECE2', 'rune').ring(.7, width=.025).extend(ground_glyph('yin', scale=.65, color='#E7ECE2'))
        yang = Mesh('#283D32', 'solid').sphere(.11, center=(.22, 0, .2), segments=8, rings=4)
        definition = scene(REFERENCE, details + ['black-white tai chi polarity'],
                           field=[layer('white-tai-chi-current', yin, 'spin', space='unit', whenBuff=key, minStacks=3),
                                  layer('tai-chi-first-stroke', Mesh('#E7ECE2').arc(.56, 0, 105, width=.025), 'spin',
                                        space='unit', whenBuff=key, minStacks=1, maxStacks=2),
                                  layer('tai-chi-second-stroke', Mesh('#A6C9A9').arc(.56, 180, 285, width=.025), 'spin',
                                        space='unit', whenBuff=key, minStacks=2, maxStacks=2),
                                  layer('black-tai-chi-seed', yang, 'orbit', space='unit', whenBuff=key, minStacks=3)])
        placement = 'ground'
    elif key == 'blaze_hot_v6':
        furnace = Mesh('#F0B853', 'energy').ring(.66, width=.035).spokes(8, .33, .63, width=.018)
        furnace.extend(ground_glyph('flame', scale=.28, color='#FFDD8A'))
        definition = scene(REFERENCE, details + ['gold furnace foot seal in high-heat sweet spot'],
                           field=[layer('high-heat-gold-furnace-floor', furnace, 'flicker', space='unit', rotation=(0, 0, 0))])
        placement = 'ground'
    elif key == 'blaze_rods':
        rods = Mesh('#FBC251', 'solid')
        for i in range(4):
            a = i * math.tau / 4
            rods.box(math.cos(a) * .54, 0, math.sin(a) * .54, .12, .7, .12)
            rods.box(math.cos(a) * .54, .25, math.sin(a) * .54, .135, .1, .135, '#FFEC95', 'energy')
        definition = scene(REFERENCE, details + ['exactly four floating furnace rods'],
                           field=[layer('four-gold-heat-rods', rods, 'orbit', space='unit')])
    elif mechanic == 'ignite':
        embers = Mesh('#FFD28B', 'energy')
        heat = Mesh('#F46F27', 'smoke', .48)
        for i in range(6):
            a = i * math.tau / 6
            embers.box(math.cos(a) * .46, -.1, math.sin(a) * .46, .065, .62, .065,
                       '#FFCF65' if i % 2 else '#FFF4BD')
            heat.spike(math.cos(a) * .35, .18, math.sin(a) * .35, .55, .15)
        definition = scene(REFERENCE, details + ['gold rods and orange heat wisps'],
                           field=[layer('heat-golden-columns', embers, 'orbit', space='unit'),
                                  layer('heat-flame-veil', heat, 'flicker', space='unit')])
    elif key == 'renewal':
        pollen = Mesh('#C5E8A2', 'energy')
        for i in range(7):
            a = i * math.tau / 7
            x, z = math.cos(a) * .45, math.sin(a) * .45
            pollen.box(x, -.15 + (i % 3) * .16, z, .14, .035, .035)
            pollen.box(x, -.15 + (i % 3) * .16, z, .035, .14, .035, '#F9D67D')
        definition = scene(REFERENCE, details + ['green gold healing pollen crosses'],
                           field=[layer('renewal-pollen-plus-signs', pollen, 'rise', space='unit')])
    elif key == 'mutant_zombie_regeneration_v6':
        rot = Mesh('#79B474', 'smoke', .35).helix(.48, .9, 1.8, width=.034)
        definition = scene(REFERENCE, details + ['green rot regeneration vortex'],
                           field=[layer('mutant-rotting-recovery-spiral', rot, 'spin', space='unit'),
                                  layer('mutant-rotting-recovery-flecks', Mesh('#B4E793').debris(7, .5, -.3, size=.06), 'rise', space='unit')])
    elif key == 'slime_gel_tenacity_v6':
        shell = Mesh(color, 'glass', .23).sphere(.55, segments=10, rings=5)
        bubbles = Mesh('#DAF8B7', 'glass', .6).debris(7, radius=.48, y=-.25, size=.06)
        definition = scene(REFERENCE, details + ['translucent recovery bubbles and gold resilience edge'],
                           field=[layer('recovery-gel-shell', shell, 'pulse', space='unit'),
                                  layer('recovery-floating-bubbles', bubbles, 'rise', space='unit'),
                                  layer('resilience-gold-edge', Mesh('#EAD57C').ring(.55, y=-.48), 'spin', space='unit')])
    elif key in {'zombie_resilience_v6', 'mutant_zombie_frenzy_v6', 'frenzy', 'lifesteal', 'spellvamp'}:
        blood = Mesh('#AD3947', 'energy').helix(.5, .7, turns=1.5, width=.025)
        flesh = Mesh(color, 'smoke', .35).debris(8, radius=.5, y=-.25, size=.075)
        definition = scene(REFERENCE, details + ['red life-drain helix and ecological recovery flecks'],
                           field=[layer('blood-return-helix', blood, 'spin', space='unit'),
                                  layer('recovery-flecks', flesh, 'rise', space='unit')])
    elif mechanic in {'root', 'grounded', 'grab', 'suppression', 'tether'}:
        bindings = Mesh(color, 'rune').ring(.56, width=.035).spokes(6, .3, .6, width=.02)
        bindings.helix(.34, .65, turns=2, width=.018)
        definition = scene(REFERENCE, details + ['visible ankle bindings and restraint helix'],
                           field=[layer('restraint-ankle-seal', bindings, 'still', space='unit')])
        placement = 'ground'
    elif mechanic in {'fear', 'stun', 'sleep', 'charm', 'taunt', 'silence', 'blind'}:
        glyph = {'fear': 'skull', 'stun': 'lightning', 'sleep': 'eye', 'charm': 'heart',
                 'taunt': 'target', 'silence': 'lock', 'blind': 'eye'}[mechanic]
        emblem = Mesh(color, 'rune').glyph(glyph, scale=.55, width=.026)
        definition = scene(REFERENCE, details + [f'control-specific {glyph} emblem'],
                           field=[layer('control-emblem', emblem, 'pulse', space='unit', billboard=True)])
        placement = 'head'
    else:
        glyph = {'armor_break': 'crystal', 'mr_break': 'crystal', 'grievous': 'fang', 'poison': 'skull',
                 'wither': 'skull', 'resource_drain': 'crystal', 'disarm': 'sword', 'cc_immune': 'lock',
                 'magic_immune': 'crystal', 'attack_haste': 'arrow', 'attack_slow': 'arrow',
                 'damage_boost': 'sword', 'weaken': 'rune', 'exposed': 'target'}.get(mechanic, 'rune')
        symbol = Mesh(color, 'rune').glyph(glyph, scale=.34, width=.02)
        circuit = Mesh(color, 'energy', .45).ring(.5, y=-.45, width=.018).spokes(4, .35, .48, y=-.45, width=.013)
        definition = scene(REFERENCE, details + [f'shared same-name {glyph} buff/debuff circuit'],
                           field=[layer('status-symbol', symbol, 'pulse', space='unit', billboard=True),
                                  layer('status-foot-circuit', circuit, 'spin', space='unit', speed=.25)])
    definition['placement'] = placement
    return definition
