"""Per-skill native VFX constructions from reference sheets 23 through 33."""

import math

from vfx_scene_primitives import Mesh, layer, scene


HEROES = frozenset({
    'piglin', 'piglin_brute', 'ravager', 'silverfish',
    'skeleton_horse_rider', 'slime', 'spider', 'spider_jockey',
    'stray', 'wither_skeleton', 'zombified_piglin',
})


def _reference(number, name):
    return f'docs/art-concepts/skill-vfx/{number:02d}-{name}-vfx.jpg'


def _circle(radius=1, y=.04, count=32):
    return [(math.sin(math.tau * i / count) * radius, y,
             math.cos(math.tau * i / count) * radius) for i in range(count + 1)]


def _saw(radius, color, teeth=16, y=.05, depth=.11, width=.035):
    points = []
    for i in range(teeth * 2 + 1):
        angle = math.tau * i / (teeth * 2)
        reach = radius - (depth if i % 2 else 0)
        points.append((math.sin(angle) * reach, y, math.cos(angle) * reach))
    return Mesh(color, 'energy').line(points, width)


def _fan(color, angle=80, y=.04, outer=1, width=.04):
    half = math.radians(angle / 2)
    points = [(math.sin(-half + 2 * half * i / 24) * outer, y,
               math.cos(-half + 2 * half * i / 24) * outer) for i in range(25)]
    return Mesh(color, 'energy').line([(0, y, 0), points[0]], width).line(points, width).line([points[-1], (0, y, 0)], width)


def _fan_angle(rule, default):
    area = rule.get('area', {})
    return area.get('angle', area.get('angleDegrees', default))


def _inner_radius(rule, default):
    area = rule.get('area', {})
    radius = area.get('radius', 1)
    return area.get('innerRadius', radius * default) / max(.01, radius)


def _gold_ingot(x=0, y=0, z=0, size=1):
    return (Mesh('#C08316').box(x, y, z, .58 * size, .17 * size, .3 * size)
            .box(x, y + .13 * size, z, .49 * size, .12 * size, .25 * size, '#F1C849')
            .box(x, y + .21 * size, z, .4 * size, .035 * size, .19 * size, '#FFF2AF', 'energy')
            .line([(x - .2 * size, y + .14 * size, z - .13 * size),
                   (x + .2 * size, y + .14 * size, z - .13 * size)], .018 * size, '#FFF7CB'))


def _arrow(color, edge, length=1.15, width=.09, tail='#EAE8DE'):
    return (Mesh(color).box(0, 0, -.05, width, width, length)
            .shard(0, 0, length * .53, width * 3.8, width * 3.1, length * .32,
                   edge, rotation=(90, 0, 0))
            .box(-width * 1.5, 0, -length * .43, width * 2.5, width * .65, length * .26,
                 tail, rotation=(0, 24, 0))
            .box(width * 1.5, 0, -length * .43, width * 2.5, width * .65, length * .26,
                 tail, rotation=(0, -24, 0))
            .line([(0, width * .6, -length * .47), (0, width * .6, length * .53)],
                  .015, edge, 'energy'))


def _broken_plates(color='#C4EDFF', rim='#F5FDFF'):
    mesh = Mesh(color, 'glass', .74)
    for i, (x, y, z, rotation) in enumerate([
            (-.45, .7, .04, (8, -18, 35)), (.32, .98, .12, (-12, 20, -25)),
            (-.13, .35, -.14, (20, -8, 70)), (.52, .43, .02, (0, 35, -40)),
            (.05, 1.3, -.05, (16, 10, 12))]):
        mesh.shard(x, y, z, .26, .48, .055, rotation=rotation)
        mesh.line([(x - .08, y - .12, z), (x, y, z + .02), (x + .08, y + .1, z)], .024, rim)
    return mesh


def _cylinder_shell(color, edge, radius=.8, height=1.65, sides=12):
    mesh = Mesh(color, 'glass', .26)
    for i in range(sides):
        a = math.tau * i / sides
        x, z = math.sin(a) * radius, math.cos(a) * radius
        mesh.box(x, height / 2, z, radius * .55, height, .035,
                 rotation=(0, math.degrees(a), 0))
    return mesh.ring(radius, .1, .04, edge).ring(radius, height, .035, edge)


def _short_chain(color='#EFC34E', length=1.35, links=8):
    mesh = Mesh(color, 'solid')
    for i in range(links):
        mesh.ring(.09, width=.028, material='solid', axis='x' if i % 2 else 'y',
                  center=(0, 0, i * length / max(1, links - 1)), segments=8)
    return mesh


def _web_disc(radius=1, color='#E5EEEE', anchors=False):
    mesh = Mesh(color, 'energy', .75)
    for ring in (.25, .52, .76, 1):
        mesh.line(_circle(radius * ring, .035, 8), .015)
    mesh.spokes(8, 0, radius, .037, width=.018)
    if anchors:
        for i in range(8):
            a = i * math.tau / 8
            mesh.box(math.sin(a) * radius, .07, math.cos(a) * radius, .06, .08, .06, '#B3263F')
    return mesh


def _web_corridor(color='#DDEAF0', eyes=True, heavy=False):
    mesh = Mesh(color, 'energy', .75)
    width = .024 if heavy else .016
    mesh.line([(-1, .045, 0), (-1, .045, 1)], width)
    mesh.line([(1, .045, 0), (1, .045, 1)], width)
    for i in range(13):
        z = i / 12
        mesh.line([(-1, .045, z), (1, .045, z)], width)
        if i < 12:
            mesh.line([(-1, .045, z), (1, .045, z + 1 / 12)], width)
            mesh.line([(1, .045, z), (-1, .045, z + 1 / 12)], width)
        if heavy:
            mesh.box(0, .016, z, 1.92, .035, .045, '#B7C9D0', 'glass', .2)
    if eyes:
        for i in range(5):
            for side in (-1, 1):
                z = .04 + i * .23
                mesh.box(side * .9, .12, z, .13, .1, .025, '#54222E')
                mesh.box(side * .9, .15, z, .072, .065, .021, '#FF3A59', 'energy')
    return mesh


def _wind_ribbon(color, distance=2.6, height=.2, backwards=False):
    sign = -1 if backwards else 1
    mesh = Mesh(color, 'energy', .85)
    for side in (-1, 1):
        mesh.line([(side * (.18 + .16 * math.sin(math.pi * i / 20)),
                    height + .3 * math.sin(math.pi * i / 20),
                    sign * distance * i / 20) for i in range(21)], .045)
    return mesh


def _hooves(long=True):
    mesh = Mesh('#DDFDFF', 'energy')
    for row in range(8 if long else 4):
        z = .055 + row * (.12 if long else .23)
        for side in (-1, 1):
            x = .6 * side
            mesh.line([(x - .19, .045, z + .012), (x - .19, .045, z - .012),
                       (x, .045, z - .025), (x + .19, .045, z - .012),
                       (x + .19, .045, z + .012)], .022)
            mesh.box(x, .035, z, .3, .018, .019, '#8ECAD9', 'glass', .3)
    return mesh


def _fracture_line(color, smoke=False):
    mesh = Mesh(color, 'energy')
    points = [((-.22 if i % 2 else .22), .035, i / 16) for i in range(17)]
    mesh.line(points, .08)
    for i in range(8):
        z = .06 + i * .125
        mesh.line([(0, .028, z), ((-1 if i % 2 else 1), .028, z + .045)], .033)
        if smoke:
            mesh.box((-.17 if i % 2 else .17), .2 + .06 * (i % 3), z,
                     .35, .45, .05, '#50426D', 'smoke', .23)
    return mesh


def _piglin(skill, rule):
    ref = _reference(23, 'piglin')
    gold, bright, black, red = '#DCAC32', '#FFF0A5', '#292830', '#FF503D'
    if skill in {'nugget', 'credit_return'}:
        coins = Mesh(gold, 'solid')
        for i in range(7):
            a = math.tau * i / 7
            coins.extend(_gold_ingot(math.sin(a) * .6, .3 + (i % 3) * .15, math.cos(a) * .6, .2))
        return scene(ref, ['blackstone money-pouch gold-grain flow',
                           'seven rising pixel nuggets', 'kill credit' if skill == 'credit_return' else 'attack income'],
                     cast=[layer('pouch-gold-flow', Mesh(gold, 'energy').arc(.72, -165, 140, .07, .035),
                                 'spin', 'actor', speed=.8)],
                     impact=[layer('earned-pixel-gold', coins, 'rise', 'unit', duration=.7),
                             layer('credit-coin-spark', Mesh(bright).glyph('coin', (0, .65, 0), .32),
                                   'pulse', 'unit')])
    if skill == 'bolt':
        sparks = Mesh(red, 'energy').line([(0, 0, -.48), (.1, .06, -.74), (-.06, -.025, -.94)], .028)
        sparks.box(.09, .03, -.72, .06, .04, .06).box(-.06, -.04, -.95, .045, .035, .045)
        return scene(ref, ['slender blackstone bolt', 'red armor-piercing ember tail', 'splintered armor at impact'],
                     cast=[layer('blackstone-bowstring-flare', Mesh(red).arc(.38, -80, 80, width=.045, axis='z'),
                                 'recoil', 'actor', offset=(0, 1.25, .5))],
                     projectile=[layer('blackstone-piercer', _arrow(black, '#CABFB1', .95, .065, '#644A48'), 'still', 'unit'),
                                 layer('red-piercing-embers', sparks, 'flicker', 'unit')],
                     impact=[layer('cracked-armor', _broken_plates('#8A8580', gold), 'shatter', 'unit'),
                             layer('red-penetration-cross', Mesh(red).line([(-.35, -.35, 0), (.35, .35, 0)], .045)
                                   .line([(-.35, .35, 0), (.35, -.35, 0)], .045), 'grow', 'unit')])
    if skill == 'bargain_bolt':
        arrow = _arrow('#BC8219', bright, 1.28, .13, gold)
        arrow.box(0, 0, .48, .45, .07, .3, '#F4CA45').shard(0, 0, .7, .55, .12, .38, bright, rotation=(90, 0, 0))
        return scene(ref, ['wide pure-gold voxel heavy arrow', 'disarm gold burst', 'amber slow ripple'],
                     cast=[layer('forged-heavy-arrow-flash', Mesh(bright).spokes(8, .15, .48, width=.03),
                                 'grow', 'actor', offset=(0, 1.2, .5))],
                     projectile=[layer('bargained-heavy-gold-arrow', arrow, 'still', 'unit'),
                                 layer('forging-gold-tail', Mesh(gold).helix(.16, .85, .65, axis='z', center=(0, 0, -.4)),
                                       'spin', 'unit')],
                     impact=[layer('disarm-golden-burst', Mesh(bright).spokes(10, .15, .8, .25, width=.065),
                                   'shatter', 'unit'),
                             layer('slow-amber-wave', Mesh(gold).ring(.75, .045, .045), 'ripple', 'unit'),
                             layer('broken-weapon-splinters', Mesh(gold).shard(-.25, .5, 0, .12, .5, .09, rotation=(0, 0, 35))
                                   .shard(.25, .55, 0, .12, .45, .09, rotation=(0, 0, -35)), 'shatter', 'unit')])
    if skill == 'barter':
        choices = Mesh(gold, 'rune').glyph('arrow', (-.65, 1.45, .05), .2)
        choices.glyph('crystal', (0, 1.75, .05), .23, '#EFF9FF').glyph('yin', (.65, 1.45, .05), .22, '#52D4C3')
        ingots = Mesh(gold)
        for i in range(5):
            a = math.tau * i / 5
            ingots.extend(_gold_ingot(math.sin(a) * .66, 1.15, math.cos(a) * .66, .46))
        return scene(ref, ['rotating Minecraft gold ingots', 'three-choice barter window', 'bright rim and pouch spill'],
                     cast=[layer('barter-gold-ingots', ingots, 'orbit', 'actor', speed=.7, duration=1),
                           layer('barter-selection-emblems', choices, 'pulse', 'actor'),
                           layer('barter-trade-circle', Mesh(gold).ring(.86, .12, .04)
                                 .ring(.66, .12, .02, bright), 'spin', 'actor')],
                     impact=[layer('barter-confirmation-ingot', _gold_ingot(0, .75, 0, .6), 'rise', 'unit')])
    if skill == 'bargain_ward':
        shell = _cylinder_shell('#F4D060', '#FFF5CE', .77, 1.65, 10)
        shell.arc(.77, 0, 180, width=.025, axis='z', center=(0, 1.5, 0), color=bright)
        return scene(ref, ['gold-white anti-fire shield dome', 'cleansing white stars', 'not an orange physical shield'],
                     cast=[layer('bartered-gold-white-dome', shell, 'grow', 'actor'),
                           layer('anti-fire-inscription', Mesh(bright).glyph('flame', (0, 1, .8), .35), 'pulse', 'actor'),
                           layer('cleanse-white-stars', Mesh('#FFFFED').spokes(6, .1, .72, 1.1, width=.025),
                                 'rise', 'actor')],
                     impact=[layer('white-gold-shield-confirm', Mesh(bright).ring(.82, .08, .04), 'ripple', 'unit')])
    if skill == 'bargain_pearl':
        pearl = Mesh('#2A807D', 'glass', .65).sphere(.19, segments=8, rings=4)
        pearl.ring(.23, width=.028, axis='z', color='#9DFBCA')
        return scene(ref, ['cyan-purple pearl fold arc', 'faceted ender-pearl bead', 'departure and safe-landing flare'],
                     cast=[layer('barter-pearl-fold', _wind_ribbon('#6AEBC8', 1.7, .95), 'sweep', 'actor'),
                           layer('bartered-pearl-bead', pearl, 'rise', 'actor', offset=(0, 1.15, .6))],
                     impact=[layer('pearl-landing-sigil', Mesh('#9070D2').ring(.65, .05, .045)
                                   .arc(.48, -75, 160, .11, .035, '#64E5C7'), 'spin', 'unit'),
                             layer('pearl-fold-fragments', Mesh('#80F5CD').debris(8, .55, .3, size=.07),
                                   'rise', 'unit')])
    if skill == 'warrant':
        target = Mesh(bright, 'rune').glyph('crown', (0, 2.35, 0), .47)
        target.glyph('coin', (0, 2.95, 0), .23, gold).glyph('heart', (.5, 2.5, 0), .3, '#FF91B5')
        return scene(ref, ['wanted gold crown and coin above the actual target', 'pink charm heart', 'no invented target beam'],
                     cast=[layer('issuing-golden-warrant', Mesh(gold).glyph('coin', (0, 1.25, .65), .35),
                                 'recoil', 'actor')],
                     impact=[layer('wanted-crown-and-charm', target, 'rise', 'unit'),
                             layer('wanted-target-blackstone-ring', Mesh(black).ring(.6, .04, .065)
                                   .ring(.65, .05, .02, gold), 'pulse', 'unit')])
    if skill == 'payout':
        column = Mesh(gold, 'energy', .45).box(0, 2.55, 0, .34, 5.1, .34)
        column.box(0, 2.55, 0, .1, 5.1, .1, '#FFFCE0', 'energy', .95)
        column.extend(_gold_ingot(0, 3.25, 0, .64)).extend(_gold_ingot(0, 4.15, 0, .45))
        crown = Mesh(bright).glyph('crystal', (0, 1.7, .55), .65).glyph('coin', (0, 1.7, .56), .22)
        return scene(ref, ['one actual-impact golden liquidation column', 'blackstone target circle',
                           'coin-rain core', 'golden diamond spell-block marker; hit count is not faked'],
                     windup=[layer('payout-collected-gold', Mesh(gold).helix(.54, 1, 1.7, center=(0, 1.2, 0)),
                                   'coil', 'actor')],
                     cast=[layer('liquidation-spell-block-diamond', crown, 'pulse', 'actor'),
                           layer('liquidation-spending-coins', _gold_ingot(0, 1.3, .6, .7), 'recoil', 'actor')],
                     impact=[layer('one-liquidation-column', column, 'fall', 'unit', duration=.62),
                             layer('blackstone-liquidation-ring', Mesh(black).ring(.72, .055, .085)
                                   .ring(.62, .055, .025, gold), 'grow', 'unit'),
                             layer('liquidation-gold-shrapnel', Mesh(bright).debris(16, .85, .18, size=.075),
                                   'shatter', 'unit')])
    raise KeyError(f'piglin.{skill}')


def _piglin_brute(skill, rule):
    ref = _reference(24, 'piglin-brute')
    red, gold, amber, black = '#E94D31', '#E3B63E', '#FFBD62', '#30262B'
    if skill in {'breach', 'anger_hit', 'anger_hurt', 'full_anger', 'axe_return'}:
        flames = Mesh(red, 'energy')
        for i in range(10):
            a = i * math.tau / 10
            flames.shard(math.sin(a) * .67, .32, math.cos(a) * .67, .1, .48, .13,
                         '#FFC256' if i % 2 else red, rotation=(0, i * 36, 15))
        if skill == 'axe_return':
            cast = [layer('kill-return-gold-axe-coil', Mesh(gold).glyph('sword', (0, 1.4, .5), .44)
                          .arc(.67, -150, 130, .07, .035), 'spin', 'actor')]
        else:
            cast = [layer('boiling-anger-flame-ring', flames, 'rise', 'actor'),
                    layer('anger-ember-ring', _saw(.78, gold, 12), 'spin', 'actor')]
        return scene(ref, ['boiling red-gold anger foot ring', 'shield-breaking fragments', f'explicit {skill} response'],
                     cast=cast,
                     impact=[layer('breach-broken-shield', _broken_plates('#C2E6EC', gold), 'shatter', 'unit'),
                             layer('breach-hot-splinters', Mesh(red).debris(10, .62, .28, size=.06), 'shatter', 'unit')])
    if skill == 'axe':
        angle = _fan_angle(rule, 75)
        slash = _fan(red, angle, .35, width=.055)
        slash.extend(_fan(gold, angle, .48, .92, .025))
        for i in range(7):
            a = math.radians(-angle / 2 + angle * i / 6)
            slash.shard(math.sin(a) * .92, .4, math.cos(a) * .92, .04, .5, .07,
                        '#FFD579', 'energy', .8, rotation=(0, math.degrees(a), -25))
        axe = Mesh(gold).box(0, 0, 0, .08, .8, .08, '#5B4033')
        axe.shard(-.16, .2, 0, .4, .38, .12).shard(.16, .2, 0, .4, .38, .12)
        return scene(ref, ['red-gold molten fan-shaped axe wave', 'cyan-white shield split at the true hit',
                           'red-gold armor fragments; one wave per confirmed recast'],
                     windup=[layer('heavy-axe-charge', axe, 'recoil', 'actor', offset=(0, 1.25, .7))],
                     warning=[layer('axe-fan-warning', _fan(amber, angle), 'pulse', 'fit')],
                     cast=[layer('molten-heavy-axe-wave', slash, 'sweep', 'fit'),
                           layer('axe-hot-edged-smoke', _fan(black, angle, .18, .86, .08), 'billow', 'fit', alpha=.45)],
                     impact=[layer('axe-shield-riven-plates', _broken_plates('#BDDFE6', '#F4FBFF'), 'shatter', 'unit'),
                             layer('axe-red-gold-shield-shards', Mesh(gold).debris(14, .85, .22, size=.09)
                                   .glyph('crystal', (0, 2.2, 0), .34, red), 'shatter', 'unit')])
    if skill == 'stamp':
        warning = Mesh(amber).line([(-1, .035, -.2), (1, .035, -.2), (1, .035, .2),
                                   (.2, .035, .2), (.2, .035, 1), (-.2, .035, 1),
                                   (-.2, .035, .2), (-1, .035, .2), (-1, .035, -.2)], .025)
        warning.line([(-.2, .035, -.2), (-.2, .035, -1), (.2, .035, -1), (.2, .035, -.2)], .025)
        groove = Mesh(black).box(0, .018, 0, 2, .035, .4).box(0, .018, 0, .4, .035, 2)
        groove.box(0, .04, 0, 1.96, .045, .12, red, 'energy')
        groove.box(0, .04, 0, .12, .045, 1.96, red, 'energy')
        links = Mesh(amber)
        for i in range(7):
            p = -.9 + i * .3
            links.ring(.055, .065, .016, axis='y', center=(p, .065, .16), segments=8)
            links.ring(.055, .065, .016, axis='y', center=(.16, .065, p), segments=8)
        return scene(ref, ['blackstone red-amber plus-shaped trench', 'chain-pattern cripple cracks', 'raised molten cross edges'],
                     warning=[layer('double-stomp-cross-warning', warning, 'pulse', 'fit')],
                     cast=[layer('cross-stomp-shock', Mesh(amber).spokes(4, .1, .55, .15, width=.055), 'grow', 'actor')],
                     field=[layer('blackstone-molten-cross-trench', groove, 'flicker', 'fit'),
                            layer('stomp-cripple-chain-edges', links, 'pulse', 'fit')],
                     impact=[layer('stomp-rising-embers', Mesh(red).debris(12, .8, .15, size=.065), 'rise', 'unit')])
    if skill == 'stride':
        return scene(ref, ['thick amber-orange physical shield cylinder', 'white cleansing stars', 'short red-gold charge ribbon'],
                     cast=[layer('brute-charge-physical-cylinder', _cylinder_shell('#D08231', amber), 'grow', 'actor'),
                           layer('brute-charge-purify-stars', Mesh('#FFF7DF').spokes(6, .1, .7, 1.1, width=.035),
                                 'rise', 'actor'),
                           layer('brute-charge-ribbon', _wind_ribbon(gold, 2.4, .18), 'sweep', 'actor')],
                     impact=[layer('brute-charge-heavy-dust', Mesh('#79615A', 'smoke', .3).debris(10, .65, .1, size=.2),
                                   'billow', 'unit')])
    if skill == 'fervor':
        flames = Mesh(red, 'energy')
        for i in range(12):
            a = i * math.tau / 12
            flames.shard(math.sin(a) * .74, .78 + (i % 3) * .16, math.cos(a) * .74,
                         .14, 1.2, .17, gold if i % 3 == 0 else red, rotation=(0, i * 30, 15))
        shell = _cylinder_shell('#752B27', '#B481D3', .85, 1.95, 10)
        shell.ring(.91, .08, .032, gold).ring(.89, 1.9, .027, '#D9ACF0')
        return scene(ref, ['fourfold red-gold berserker flame shell', 'purple-gold magic-immunity rim', 'crimson vampiric vortex'],
                     cast=[layer('berserker-fourfold-armor-shell', shell, 'pulse', 'actor'),
                           layer('berserker-red-gold-fire', flames, 'rise', 'actor'),
                           layer('berserker-vampiric-coil', Mesh('#BE3347').helix(.9, 1.45, 1.4, center=(0, 1, 0), width=.05),
                                 'spin', 'actor')],
                     field=[layer('warcry-radial-red-gold-wave', _saw(.96, red, 20, width=.065)
                                  .ring(.88, .05, .022, amber), 'ripple', 'fit')],
                     impact=[layer('warcry-gold-red-shock', Mesh(amber).spokes(12, .2, .75, .25, width=.05),
                                   'shatter', 'unit')])
    raise KeyError(f'piglin_brute.{skill}')


def _ravager(skill, rule):
    ref = _reference(25, 'ravager')
    bone, red, iron, orange = '#E6E0CA', '#BC293A', '#737F82', '#FFAC55'
    if skill in {'cracks', 'momentum_attack', 'momentum_skill'}:
        return scene(ref, ['amber-white layered momentum foot ring', 'horn impact fracture', f'explicit {skill} momentum cue'],
                     cast=[layer('running-momentum-circles', Mesh(orange).arc(.76, -165, 105, .08, .04)
                                 .arc(.59, 15, 260, .13, .025, '#F7F4D3'), 'spin', 'actor'),
                           layer('momentum-forward-chevrons', Mesh(bone).glyph('arrow', (0, .55, .7), .26),
                                 'rise', 'actor')],
                     impact=[layer('charged-horn-fracture', Mesh(orange).spokes(7, .1, .65, .25, width=.05)
                                   .debris(9, .6, .12, '#7B7770', .1), 'shatter', 'unit'),
                             layer('momentum-white-shield-glint', Mesh('#FCF9E9').arc(.66, -160, 170, 1.2, .025),
                                   'pulse', 'unit')])
    if skill == 'uppercut':
        horns = Mesh(bone, 'energy')
        for side in (-1, 1):
            horns.tube([(side * .18, .12, .05), (side * .35, .18, .23),
                        (side * .55, .45, .51), (side * .43, .8, .73),
                        (side * .27, 1.15, .87)], .11)
            horns.line([(side * .2, .12, .05), (side * .39, .28, .3),
                        (side * .56, .59, .6), (side * .32, 1.12, .85)], .038, red)
            horns.spike(side * .27, 1.18, .87, .27, .075)
        return scene(ref, ['paired upward-curved bone-white red horns', 'uppercut launch arcs', 'earth chips rather than sword streaks'],
                     warning=[layer('dual-horn-cone-warning', _fan(red, _fan_angle(rule, 80)), 'pulse', 'fit')],
                     cast=[layer('paired-horn-uppercut-wave', horns, 'rise', 'fit')],
                     impact=[layer('horn-launched-stone-chips', Mesh('#878578').debris(12, .7, .12, size=.11), 'rise', 'unit'),
                             layer('horn-armor-split-flash', Mesh(bone).line([(-.32, .1, 0), (0, .7, 0), (.32, .1, 0)], .055),
                                   'grow', 'unit')])
    if skill == 'poppy':
        mouth = Mesh('#36262B', 'smoke', .45).sphere(.53, (0, 1.2, .5), segments=8, rings=4)
        mouth.glyph('sound', (0, 1.25, .6), .55, red, .06)
        crown = Mesh(red, 'rune').glyph('crown', (0, 2.25, 0), .43)
        for x in (-.26, 0, .26):
            crown.spike(x, 2.75, 0, .3, .07, '#272229')
        return scene(ref, ['jagged red-black roar rings', 'layered sonic shock rather than fire', 'dark serrated fear crown'],
                     cast=[layer('ravager-roar-source', mouth, 'grow', 'actor')],
                     field=[layer('roar-red-serrated-shock', _saw(.95, red, 22, width=.055), 'ripple', 'fit'),
                            layer('roar-black-pressure-ring', _saw(.8, '#30262F', 18, .18, .1, .075), 'grow', 'fit'),
                            layer('roar-outer-bone-echo', Mesh(bone).ring(.98, .3, .016, alpha=.5), 'ripple', 'fit', delay=.2)],
                     impact=[layer('ravager-fear-crown', crown, 'rise', 'unit')])
    if skill == 'repair':
        board = Mesh(iron).box(0, .95, .78, 1.45, 1.4, .1)
        for x in (-.56, -.28, 0, .28, .56):
            board.box(x, .95, .85, .055, 1.3, .035, '#A8ACA6')
        board.box(0, .3, .85, 1.4, .08, .035, '#E6CB9B')
        arrows = Mesh('#A59680').shard(-.4, 1.5, .94, .1, .36, .08, rotation=(0, 0, 40))
        arrows.shard(.42, .6, .94, .1, .3, .08, rotation=(0, 0, -38))
        return scene(ref, ['thick iron-grey projectile-block face', 'two broken arrow stubs', 'orange-white unstoppable dust lane'],
                     cast=[layer('heavy-hoof-arrow-barrier', board, 'recoil', 'actor'),
                           layer('blocked-arrow-stubs', arrows, 'shatter', 'actor'),
                           layer('unstoppable-heavy-hoof-trail', _wind_ribbon(orange, 2.7, .15)
                                 .extend(_wind_ribbon('#FFF5DC', 2.5, .3)), 'sweep', 'actor')],
                     impact=[layer('heavy-hoof-charge-dust', Mesh('#7B7970', 'smoke', .32).debris(12, .8, .2, size=.23),
                                   'billow', 'unit')])
    if skill == 'watch':
        lane = Mesh('#383631').box(-.62, .025, .5, .26, .035, 1)
        lane.box(.62, .025, .5, .26, .035, 1)
        for side in (-1, 1):
            lane.line([(side * .65, .07, 0), (side * .6, .07, .22), (side * .72, .07, .48),
                       (side * .59, .07, .74), (side * .65, .07, 1)], .065, orange)
        stones = Mesh('#857F70')
        for i in range(12):
            a = math.tau * i / 12
            stones.box(math.sin(a) * .8, .12, math.cos(a) * .8, .18, .2, .22,
                       rotation=(i % 3 * 15, i * 30, 12))
        return scene(ref, ['orange iron-fire twin rut charge lane', 'actual configured lane length, no fake fourteen-block extension',
                           'fractured cobblestone terminal crater', 'gold stun stars'],
                     windup=[layer('siege-charge-gathering-horn-heat', Mesh(orange).helix(.67, .8, 1.5, center=(0, .65, 0)),
                                   'coil', 'actor'),
                             layer('siege-charge-shoulder-dust', Mesh('#B1A08A', 'smoke', .25).debris(8, .75, .15, size=.22),
                                   'billow', 'actor')],
                     warning=[layer('siege-charge-twin-lane-warning', Mesh(orange).line([(-1, .045, 0), (-1, .045, 1)], .025)
                                    .line([(1, .045, 0), (1, .045, 1)], .025), 'pulse', 'fit', forward=True)],
                     cast=[layer('siege-charge-front-horn-flash', Mesh(bone).arc(.6, -70, 70, .4, .065), 'sweep', 'actor')],
                     field=[layer('siege-charge-cobblestone-ruts', lane, 'flicker', 'fit', forward=True)],
                     impact=[layer('terminal-cobblestone-crater', stones, 'shatter', 'unit', scale=(2.2, 1, 2.2)),
                             layer('terminal-orange-fractures', _saw(.88, orange, 12)
                                   .spokes(8, .22, .85, .035, width=.045), 'grow', 'unit', scale=(2.7, 1, 2.7)),
                             layer('terminal-stun-gold-stars', Mesh('#FFE89E').spokes(5, .1, .33, 2.3, width=.035),
                                   'spin', 'unit')])
    raise KeyError(f'ravager.{skill}')


def _silverfish(skill, rule):
    ref = _reference(26, 'silverfish')
    stone, silver, violet, cyan = '#7E878B', '#D1DAD7', '#9674D6', '#67DDD8'
    if skill == 'hide':
        bricks = Mesh(stone, 'glass', .28)
        for row in range(3):
            for i in range(8):
                a = math.tau * (i + row * .5) / 8
                bricks.box(math.sin(a) * .6, .2 + row * .36, math.cos(a) * .6,
                           .37, .3, .06, rotation=(0, math.degrees(a), 0))
        return scene(ref, ['transparent stone-brick camouflage shell', 'silver moss foot waves', 'cyan energy mote recovery'],
                     cast=[layer('stone-pattern-invisibility-bricks', bricks, 'flutter', 'actor'),
                           layer('wall-energy-moss-wave', Mesh(silver).ring(.66, .055, .023)
                                 .arc(.53, -120, 120, .08, .025, cyan), 'spin', 'actor')],
                     impact=[layer('stone-hide-energy-motes', Mesh(cyan).debris(8, .55, .2, size=.045), 'rise', 'unit')])
    if skill == 'gnaw':
        flakes = Mesh(stone)
        for i in range(16):
            a = math.tau * i / 16
            flakes.box(math.sin(a) * .77, .11 + (i % 4) * .08, math.cos(a) * .77,
                       .13, .04, .16, silver if i % 3 == 0 else stone, rotation=(i * 17, i * 23, i * 11))
        resources = Mesh(violet, 'glass', .68)
        for i in range(9):
            a = i * math.tau / 9
            resources.box(math.sin(a) * .68, .4 + (i % 3) * .12, math.cos(a) * .68,
                          .09, .09, .09, cyan if i % 2 else violet)
        return scene(ref, ['silver-grey jagged rock-jaw shock', 'violet-cyan resource cubes pulling inward', 'thin raised brick flakes'],
                     windup=[layer('gnaw-charging-silver-jaw-ring', _saw(.9, silver, 14), 'pulse', 'fit'),
                             layer('gnaw-charging-resource-coil', Mesh(violet).helix(.55, .6, 1.4, center=(0, .5, 0)),
                                   'coil', 'actor')],
                     cast=[layer('stone-jaw-outer-bite-wave', _saw(.98, silver, 18, .05, .13, .035), 'grow', 'fit'),
                           layer('stone-jaw-inner-resource-wave', _saw(.73, violet, 15, .12, .12, .024), 'ripple', 'fit'),
                           layer('gnaw-lifted-stone-brick-flakes', flakes, 'rise', 'fit')],
                     impact=[layer('inward-extracted-resource-cubes', resources, 'recoil', 'unit'),
                             layer('resource-drain-crystal-mark', Mesh(violet).glyph('crystal', (0, 2.3, 0), .3)
                                   .line([(-.16, 2.24, 0), (.18, 2.36, 0)], .05, cyan), 'pulse', 'unit')])
    if skill == 'sidetrack':
        trail = _wind_ribbon(cyan, 2.3, .18)
        trail.line([(-.1, .045, 0), (.12, .045, .55), (-.15, .045, 1.15), (.06, .045, 2.3)], .055, silver)
        return scene(ref, ['short cyan-silver rock-crack dash', 'stone dust source', 'two summoning fissure mouths, no fake minion models'],
                     cast=[layer('silverfish-crack-traverse', trail, 'sweep', 'actor'),
                           layer('silverfish-dash-stone-dust', Mesh(stone, 'smoke', .25).debris(9, .62, .1, size=.13),
                                 'billow', 'actor'),
                           layer('twin-silverfish-summoning-seams', Mesh(silver).arc(.2, -170, 170, .06, .025, center=(-.38, .06, .48))
                                 .arc(.2, -170, 170, .06, .025, center=(.38, .06, .48)), 'grow', 'actor')],
                     impact=[layer('crack-traverse-energy-flash', Mesh(cyan).spokes(6, .05, .36, .1, width=.025), 'grow', 'unit')])
    if skill == 'masonry':
        bricks = Mesh(stone)
        for i in range(12):
            a = math.tau * i / 12
            bricks.box(math.sin(a) * .78, .14, math.cos(a) * .78, .23, .13, .28,
                       silver if i % 3 == 0 else stone, rotation=(-24, math.degrees(a), 0))
        return scene(ref, ['circular bricks tilted toward the center', 'updraft from the lifted-brick pit', 'silver shield response'],
                     warning=[layer('lifted-brick-circular-warning', Mesh(silver).ring(.98, .035, .02)
                                    .spokes(8, .35, .95, .035, width=.018), 'pulse', 'fit')],
                     cast=[layer('masonry-pit-stone-upturn', bricks, 'rise', 'fit'),
                           layer('masonry-center-pull-spiral', Mesh(cyan).helix(.46, 1.2, 1.7, center=(0, .6, 0), width=.026),
                                 'coil', 'fit')],
                     field=[layer('masonry-upturned-brick-rim', bricks, 'still', 'fit', duration=.55)],
                     impact=[layer('masonry-launch-white-silver-flash', Mesh(silver).line([(0, .08, 0), (0, 1.2, 0)], .06)
                                   .arc(.54, -130, 130, .08, .028), 'rise', 'unit')])
    if skill == 'fault':
        shards = Mesh(stone)
        clouds = Mesh('#70518F', 'smoke', .28)
        resources = Mesh(cyan, 'energy')
        for i in range(12):
            z = i / 11
            side = -1 if i % 2 else 1
            shards.box(side * .75, .09 + i % 3 * .035, z, .4, .18, .032,
                       silver if i % 3 == 0 else stone, rotation=(0, 0, side * 18))
            clouds.box(side * .12, .28 + i % 3 * .16, z, .6, .68, .075)
            resources.box(side * .32, .63 + i % 2 * .1, z, .1, .1, .02,
                          violet if i % 3 else cyan)
        return scene(ref, ['jagged twelve-block silver-violet dragged fault line', 'thick violet-blue drain mist',
                           'raised stone plates and extracted resource crystals; fitted to the actual server region'],
                     warning=[layer('dragged-fault-line-warning', _fracture_line(violet), 'pulse', 'fit', forward=True)],
                     cast=[layer('fault-release-stone-dust', Mesh(silver).debris(8, .6, .15, size=.1), 'rise', 'actor')],
                     field=[layer('fault-silver-violet-ground-cracks', _fracture_line(violet), 'flicker', 'fit', forward=True),
                            layer('fault-upturned-stone-slabs', shards, 'rise', 'fit', forward=True),
                            layer('fault-resource-drain-mist', clouds, 'billow', 'fit', forward=True),
                            layer('fault-lifted-blue-resource-cubes', resources, 'rise', 'fit', forward=True)],
                     impact=[layer('fault-resource-exhaustion-crystal', Mesh(violet).glyph('crystal', (0, 2.2, 0), .4)
                                   .line([(-.2, 2.1, 0), (.25, 2.27, 0)], .07, cyan), 'shatter', 'unit')])
    raise KeyError(f'silverfish.{skill}')


def _skeleton_horse_rider(skill, rule):
    ref = _reference(27, 'skeleton-horse-rider')
    white, cyan, blue, charcoal = '#ECFDFF', '#9AEAF0', '#39758D', '#252C44'
    if skill == 'soot':
        speed = Mesh(white, 'energy').arc(.76, -155, 150, .055, .033)
        speed.arc(.6, -40, 255, .12, .026, blue)
        for i in range(4):
            a = math.tau * i / 4
            speed.glyph('arrow', (math.sin(a) * .6, .48, math.cos(a) * .6), .17, cyan)
        return scene(ref, ['ice-white ghost-blue speed-inertia vortex', 'rising speed chevrons', 'ice-bone broken-armor mark'],
                     cast=[layer('thunder-hoof-inertia-vortex', speed, 'spin', 'actor', speed=1.1)],
                     impact=[layer('inertia-bone-frost-shock', _saw(.62, cyan, 12), 'ripple', 'unit'),
                             layer('inertia-ice-bone-shield-split', _broken_plates('#DFECE7', blue), 'shatter', 'unit')])
    if skill == 'edge':
        inner = _inner_radius(rule, 1.5 / 3.6)
        blades = Mesh(white, 'energy')
        for i in range(18):
            a = math.tau * i / 18
            blades.shard(math.sin(a) * .92, .25, math.cos(a) * .92, .11, .36, .055,
                         '#C4DFDC' if i % 3 else white, rotation=(80, math.degrees(a), 50))
        blades.ring(.99, .12, .035, white).ring(inner, .12, .018, cyan)
        return scene(ref, ['hollow 360-degree ice-white bone-blade sweep', 'distinct inner safe ring', 'moving-charge spear radius from rule'],
                     windup=[layer('mounted-spear-charging-ring', Mesh(cyan).ring(.94, .06, .02)
                                   .ring(inner, .06, .015, blue), 'pulse', 'fit')],
                     warning=[layer('mounted-spear-annular-warning', Mesh(white).ring(.99, .04, .022)
                                    .ring(inner, .04, .022), 'pulse', 'fit')],
                     cast=[layer('mounted-bone-spear-annular-blades', blades, 'spin', 'fit', speed=1.4),
                           layer('spear-rotation-cyan-wind', Mesh(cyan).arc(.85, -165, 15, .32, .05)
                                 .arc(.72, 25, 170, .2, .025, blue), 'sweep', 'fit')],
                     impact=[layer('spear-armor-break-frost-flakes', Mesh(white).shard(-.24, .6, 0, .14, .4, .08,
                                                                                  rotation=(0, 0, 30))
                                   .shard(.2, .7, 0, .12, .38, .08, cyan, rotation=(0, 0, -30)),
                                   'shatter', 'unit')])
    if skill == 'scabbard':
        landing = _saw(.98, cyan, 12, width=.027).ring(.99, .04, .018, white)
        return scene(ref, ['actual mounted dash rig', 'white shielding hoof flash', 'cyan ice-bone landing shock',
                           'circular authoritative landing region, not a fabricated rectangular lane'],
                     warning=[layer('bone-horse-landing-warning', Mesh(cyan).ring(.99, .035, .02)
                                    .spokes(8, .8, .98, .035, width=.015), 'pulse', 'fit')],
                     cast=[layer('bone-horse-dash-wind', _wind_ribbon(cyan, 2.8, .3), 'sweep', 'actor'),
                           layer('bone-horse-white-shield-flash', Mesh(white).arc(.8, -160, 160, 1.0, .032),
                                 'grow', 'actor')],
                     field=[layer('mounted-circular-landing-bone-shock', landing, 'grow', 'fit'),
                            layer('mounted-landing-luminous-hoofprints', _hooves(False), 'flicker', 'unit')],
                     impact=[layer('mounted-charge-hoof-frost-ring', _saw(.75, cyan, 12, width=.028), 'ripple', 'unit'),
                             layer('mounted-charge-bone-frost-chips', Mesh(white).debris(10, .65, .12, size=.07),
                                   'shatter', 'unit')])
    if skill == 'sidestep':
        mist = Mesh('#7BA2B4', 'smoke', .28)
        for i in range(8):
            a = math.tau * i / 8
            mist.sphere(.22, (math.sin(a) * .46, .3 + (i % 3) * .14, math.cos(a) * .46),
                        segments=8, rings=4)
        saddle = Mesh(cyan, 'glass', .46).box(0, .6, .25, .52, .12, .5)
        saddle.arc(.27, -130, 130, width=.02, axis='z', center=(0, .68, .47), color=white)
        return scene(ref, ['cyan empty-saddle ghost mist, no substitute horse geometry', 'cleansing fast dismounted wind ribbon',
                           'actual decoy destruction frost effect'],
                     cast=[layer('dismount-empty-saddle-echo', saddle, 'flutter', 'actor'),
                           layer('dismount-ghost-saddle-mist', mist, 'billow', 'actor'),
                           layer('dismount-cleanse-foot-wind', _wind_ribbon(white, 2.25, .25, True), 'sweep', 'actor')],
                     impact=[layer('ghost-decoy-bone-frost-dissolve', Mesh(cyan).debris(10, .65, .25, size=.065),
                                   'shatter', 'unit'),
                             layer('ghost-decoy-frost-slow-ripple', Mesh(cyan).ring(.7, .045, .04), 'ripple', 'unit')])
    if skill == 'sentence':
        spear = Mesh('#CAFCFF', 'energy').spike(0, 1.1, .8, 2.3, .7, rotation=(90, 0, 0))
        spear.spike(0, 1.1, .88, 2.65, .26, white, rotation=(90, 0, 0))
        lightning = Mesh(cyan, 'energy')
        for side in (-1, 1):
            lightning.line([(0, 1.1, -.3), (side * .4, 1.45, .1), (side * .18, 1.34, .28),
                            (side * .7, 1.58, .56), (side * .34, 1.4, .87), (0, 1.1, 1.8)], .04)
            lightning.line([(side * .3, .07, 0), (side * .6, .07, .23),
                            (side * .45, .07, .42), (side * .95, .07, .68),
                            (side * .7, .07, 1)], .032, blue)
        track = Mesh(charcoal).box(-.61, .018, .5, .4, .035, 1).box(.61, .018, .5, .4, .035, 1)
        track.line([(-.8, .04, 0), (-.62, .04, .2), (-.75, .04, .5), (-.62, .04, .8), (-.8, .04, 1)], .04, blue)
        track.line([(.8, .04, 0), (.62, .04, .2), (.75, .04, .5), (.62, .04, .8), (.8, .04, 1)], .04, blue)
        return scene(ref, ['horizontal white-cyan thunder-lance cone', 'stepped fork lightning',
                           'fifteen-block midnight-blue charred hoof road fitted to actual route', 'white true-damage shield fracture'],
                     windup=[layer('mounted-lance-thunder-windup', Mesh(cyan).helix(.52, .95, 2, axis='z', center=(0, 1.1, .55)),
                                   'coil', 'actor')],
                     warning=[layer('thunder-route-border-warning', Mesh(cyan).line([(-1, .04, 0), (-1, .04, 1)], .018)
                                    .line([(1, .04, 0), (1, .04, 1)], .018), 'pulse', 'fit', forward=True)],
                     cast=[layer('mounted-horizontal-thunder-lance', spear, 'sweep', 'actor'),
                           layer('mounted-lance-branch-lightning', lightning, 'flicker', 'actor')],
                     field=[layer('thunder-hoof-midnight-charred-road', track, 'still', 'fit', forward=True),
                            layer('thunder-hoof-luminous-prints', _hooves(), 'flicker', 'fit', forward=True),
                            layer('thunder-hoof-route-fork-arcs', _fracture_line(cyan), 'flicker', 'fit', forward=True)],
                     impact=[layer('thunder-lance-white-shield-fracture', _broken_plates('#F4FAEF', white), 'shatter', 'unit'),
                             layer('thunder-lance-true-hit-white-burst', Mesh(white).spokes(10, .08, .72, .3, width=.04),
                                   'grow', 'unit'),
                             layer('terminal-thunder-hoof-frost-wave', _saw(.78, cyan, 12), 'ripple', 'unit')])
    raise KeyError(f'skeleton_horse_rider.{skill}')


def _slime(skill, rule):
    ref = _reference(28, 'slime')
    green, emerald, pale, gold = '#6DD978', '#249D65', '#CCFFB2', '#FFDE70'
    if skill == 'molt':
        blob = Mesh(emerald, 'glass', .46).box(0, .15, 0, .45, .28, .4)
        blob.box(.08, .32, -.03, .28, .12, .26, green, 'glass', .6)
        blob.box(-.12, .3, -.13, .055, .04, .04, pale, 'energy')
        return scene(ref, ['faceless emerald dropped-gel lump', 'bubble-green recovery ring', 'gold tenacity sparks'],
                     cast=[layer('sloughed-recoverable-gel-drop', blob, 'recoil', 'actor')],
                     field=[layer('gel-pickup-ground-lump', blob, 'pulse', 'unit')],
                     impact=[layer('gel-recovery-bubble-wave', Mesh(green).ring(.58, .04, .035)
                                   .sphere(.065, (-.3, .3, .3), segments=8, rings=4)
                                   .sphere(.045, (.3, .5, -.2), segments=8, rings=4), 'rise', 'unit'),
                             layer('gel-tenacity-gold-sparkles', Mesh(gold).spokes(5, .06, .27, .85, width=.022),
                                   'spin', 'unit')])
    if skill == 'bank_shot':
        cube = Mesh(emerald, 'glass', .46).box(0, 0, 0, .43, .43, .43)
        cube.box(0, 0, 0, .27, .29, .27, green, 'glass', .75)
        cube.box(-.14, .14, -.2, .095, .06, .03, pale, 'energy')
        cube.box(.14, -.08, -.2, .045, .04, .025, '#8EFFB0', 'energy')
        droplets = Mesh(green, 'glass', .72)
        for i in range(10):
            a = math.tau * i / 10
            droplets.shard(math.sin(a) * .43, .36 + i % 3 * .13, math.cos(a) * .43,
                           .12, .24, .12, rotation=(20, i * 36, -25))
        return scene(ref, ['faceless translucent emerald cubic gel ball', 'gold-green refracted charge bloom',
                           'gel binding crystal; wall bounce is driven by the actual projectile cue'],
                     cast=[layer('gel-ball-launch-compression', Mesh(green).arc(.36, -160, 160, width=.045, axis='z'),
                                 'recoil', 'actor', offset=(0, 1.1, .5))],
                     projectile=[layer('emerald-faceless-gel-ball', cube, 'pulse', 'unit'),
                                 layer('gel-ball-viscous-short-tail', Mesh(green, 'glass', .4).box(0, 0, -.35, .22, .21, .25)
                                       .box(0, 0, -.57, .13, .12, .18), 'wave', 'unit')],
                     impact=[layer('gel-ball-binding-explosion', droplets, 'shatter', 'unit'),
                             layer('gold-green-gel-refraction', Mesh(gold).ring(.48, .2, .028)
                                   .ring(.63, .1, .022, green), 'grow', 'unit'),
                             layer('gel-binding-crystal', Mesh(emerald).glyph('lock', (0, 1.8, 0), .35, green),
                                   'pulse', 'unit')])
    if skill == 'body_slam':
        splashes = Mesh(green, 'glass', .58)
        for i in range(14):
            a = math.tau * i / 14
            splashes.shard(math.sin(a) * .83, .36 + i % 3 * .18, math.cos(a) * .83,
                           .13, .32 + i % 3 * .12, .12, pale if i % 5 == 0 else green,
                           rotation=(0, math.degrees(a), 30))
        return scene(ref, ['concentric jelly-green elastic landing rings', 'high translucent gel droplet cubes', 'recoverable landing blob'],
                     warning=[layer('gel-body-slam-target-warning', Mesh(green).ring(.98, .035, .025), 'pulse', 'fit')],
                     cast=[layer('gel-body-slam-compression', Mesh(green, 'glass', .5).box(0, .22, 0, .74, .34, .68),
                                 'recoil', 'actor')],
                     field=[layer('body-slam-jelly-rings', Mesh(green).ring(.99, .045, .04)
                                  .ring(.67, .08, .023, pale).ring(.34, .12, .024, emerald), 'ripple', 'fit'),
                            layer('body-slam-high-gel-droplets', splashes, 'rise', 'fit')],
                     impact=[layer('body-slam-dropped-gel-blob', Mesh(emerald, 'glass', .55).box(0, .15, 0, .4, .28, .34)
                                   .box(0, .31, 0, .23, .08, .22, green), 'pulse', 'unit')])
    if skill == 'springboard':
        pad = Mesh(emerald, 'glass', .57).box(0, .05, 0, 1.48, .1, 1.48)
        pad.box(0, .12, 0, 1.28, .06, 1.28, green, 'glass', .55)
        for side in (-1, 1):
            pad.line([(side * .58, .17, -.55), (side * .58, .17, .55)], .034, pale)
        arrows = Mesh(pale, 'energy')
        for x in (-.38, 0, .38):
            arrows.line([(x, .25, 0), (x, .72, 0)], .028)
            arrows.line([(x - .12, .56, 0), (x, .72, 0), (x + .12, .56, 0)], .03)
        return scene(ref, ['fluorescent-green square public jump pad', 'three upward launch arrows', 'two gel layers with elastic recoil'],
                     warning=[layer('gel-pad-ground-warning', Mesh(green).line([(-.8, .035, -.8), (.8, .035, -.8),
                                                                             (.8, .035, .8), (-.8, .035, .8),
                                                                             (-.8, .035, -.8)], .025), 'pulse', 'fit')],
                     cast=[layer('public-jump-pad-creation-wave', Mesh(pale).ring(.75, .05, .03), 'grow', 'actor')],
                     field=[layer('fluorescent-public-gel-pad', pad, 'recoil', 'fit'),
                            layer('public-pad-upward-arrows', arrows, 'rise', 'fit')],
                     impact=[layer('gel-pad-bounce-elastic-ring', Mesh(green).ring(.65, .1, .05)
                                   .ring(.45, .23, .035, pale), 'ripple', 'unit')])
    if skill == 'quiver':
        drops = Mesh(green, 'glass', .6)
        for i in range(18):
            a = math.tau * i / 18
            drops.box(math.sin(a) * .82, .2 + i % 4 * .2, math.cos(a) * .82,
                      .12, .14 + i % 3 * .06, .1, pale if i % 5 == 0 else green,
                      rotation=(i * 17, i * 20, i * 13))
        return scene(ref, ['three-recast elastic quake-jelly motif', 'concentric green shock rings',
                           'large translucent airborne droplets; no speculative extra recast'],
                     warning=[layer('quake-jelly-radius-warning', Mesh(green).ring(.99, .035, .022), 'pulse', 'fit')],
                     cast=[layer('quake-jelly-local-compression-flash', Mesh(green, 'glass', .52).box(0, .2, 0, .9, .3, .78),
                                 'recoil', 'actor')],
                     field=[layer('quake-jelly-concentric-elastic-shock', Mesh(green).ring(.98, .05, .05)
                                  .ring(.72, .14, .04, pale).ring(.45, .23, .025, emerald), 'ripple', 'fit'),
                            layer('quake-jelly-scattered-gel-droplets', drops, 'rise', 'fit')],
                     impact=[layer('quake-jelly-droppable-gel', Mesh(emerald, 'glass', .6).box(0, .12, 0, .28, .23, .24)
                                   .box(.3, .12, -.12, .18, .2, .18, green), 'shatter', 'unit')])
    raise KeyError(f'slime.{skill}')


def _spider(skill, rule):
    ref = _reference(29, 'spider')
    silver, red, dark, pale = '#D2DFE3', '#B12A43', '#2B2832', '#F4FFFF'
    if skill in {'feet', 'ambush_hit_v6'}:
        eyes = Mesh(red, 'energy')
        for i in range(4):
            x = (i - 1.5) * .14
            eyes.box(x, .85 + (.06 if i in (1, 2) else 0), .35, .07, .06, .025)
        return scene(ref, ['dark-red ambush foot ring', 'silvery climbing silk traces' if skill == 'feet' else 'revealed four-eye strike',
                           'not a poison-stack motif'],
                     cast=[layer('spider-ambush-shadow-ring', Mesh(dark).arc(.75, -150, 165, .04, .05)
                                 .arc(.62, -70, 220, .065, .025, red), 'spin', 'actor'),
                           layer('spider-ambush-multiple-eyes', eyes, 'flicker', 'actor')],
                     impact=[layer('ambush-crossed-dark-claws', Mesh(red).line([(-.4, .2, 0), (0, .6, 0), (.4, .35, 0)], .07)
                                   .line([(-.4, .65, .03), (0, .25, .03), (.4, .5, .03)], .055, dark), 'sweep', 'unit')])
    if skill == 'pounce':
        claws = Mesh(red, 'energy')
        for side in (-1, 1):
            claws.line([(side * .6, .18, .1), (side * .48, .5, .33),
                        (side * .34, .66, .66), (side * .1, .43, .98)], .065)
            claws.line([(side * .68, .13, .05), (side * .57, .44, .3),
                        (side * .43, .57, .6), (side * .18, .33, .94)], .08, dark)
        return scene(ref, ['paired black-dark-red pounce claw arcs', 'vampiric red sweep', 'impact cripple rather than poison'],
                     warning=[layer('pounce-ground-landing-warning', Mesh(red).ring(.97, .035, .025), 'pulse', 'fit')],
                     cast=[layer('pounce-two-dark-red-claws', claws, 'sweep', 'actor'),
                           layer('pounce-vampiric-return-trace', Mesh(red).helix(.43, .72, .65, center=(0, .7, 0)),
                                 'coil', 'actor')],
                     impact=[layer('pounce-cripple-silk-cracks', Mesh(silver).line([(-.45, .07, 0), (-.12, .07, .14),
                                                                              (.08, .07, -.1), (.45, .07, 0)], .025)
                                   .glyph('fang', (0, 1.8, 0), .31, red), 'grow', 'unit')])
    if skill == 'spool':
        hook = Mesh(pale, 'energy').line([(0, 0, -.68), (0, 0, .57), (.15, .05, .65),
                                         (.26, .04, .5), (.13, .04, .37)], .045)
        hook.line([(-.08, -.025, -.62), (-.03, -.025, -.14), (.04, -.025, .27)], .012, silver)
        target = Mesh(red).ring(.42, width=.04, axis='z', center=(0, .85, 0))
        target.extend(Mesh(silver).helix(.3, .72, 1.8, center=(0, .82, 0), width=.025))
        return scene(ref, ['taut silver-white silk line with hook tip', 'red target-ring grip', 'coiled pullback binding threads'],
                     cast=[layer('silk-spool-launch', Mesh(silver).helix(.21, .35, 1.5, axis='z', center=(0, 1.1, .5)),
                                 'recoil', 'actor')],
                     projectile=[layer('taut-silver-silk-hook', hook, 'still', 'unit')],
                     impact=[layer('silk-hook-red-grip-and-binding', target, 'coil', 'unit'),
                             layer('silk-mark-multiple-red-eyes', Mesh(red).glyph('eye', (0, 2.15, 0), .28)
                                   .glyph('eye', (-.32, 2.22, 0), .12).glyph('eye', (.32, 2.22, 0), .12),
                                   'rise', 'unit')])
    if skill == 'molt':
        webshell = Mesh(silver, 'energy', .5)
        for side in (-1, 1):
            webshell.arc(.55, 0, 180, width=.022, axis='z', center=(side * .14, .5, 0))
        webshell.arc(.7, -180, 180, .07, .025).glyph('web', (0, .58, .03), .45)
        fog = Mesh(dark, 'smoke', .32).sphere(.45, (0, .52, 0), segments=8, rings=4)
        fog.sphere(.28, (-.32, .26, .12), segments=8, rings=4).sphere(.26, (.32, .32, -.1), segments=8, rings=4)
        return scene(ref, ['dark silver-silk molted-shell smoke dome', 'silk dissolving at the true departure', 'backward pale jump ribbon'],
                     cast=[layer('molted-shell-silver-thread-dome', webshell, 'flutter', 'actor'),
                           layer('molted-shell-stealth-smoke', fog, 'billow', 'actor'),
                           layer('molted-shell-retreat-wind', _wind_ribbon(pale, 2.5, .42, True), 'sweep', 'actor')],
                     impact=[layer('molted-shell-vanishing-threadlets', Mesh(silver).debris(8, .5, .3, size=.05),
                                   'shatter', 'unit')])
    if skill == 'snare':
        ripples = Mesh(red, 'energy')
        for i in range(5):
            z = .1 + i * .2
            ripples.line([(-.82, .075, z), (-.35, .08, z + .03), (0, .075, z - .02),
                          (.35, .08, z + .03), (.82, .075, z)], .022)
        return scene(ref, ['dense crossed silver-white twelve-block web corridor', 'red anchored corners and silk cripple ripples',
                           'multi-eyed reveal glyph at hit targets'],
                     warning=[layer('snare-corridor-silk-warning', Mesh(silver).line([(-1, .035, 0), (-1, .035, 1),
                                                                                 (1, .035, 1), (1, .035, 0),
                                                                                 (-1, .035, 0)], .022),
                                    'pulse', 'fit', forward=True)],
                     cast=[layer('snare-unfurl-silver-thread-source', Mesh(silver).spokes(8, .08, .65, .1, width=.028),
                                 'grow', 'actor')],
                     field=[layer('snare-dense-silver-web-corridor', _web_corridor(), 'flutter', 'fit', forward=True),
                            layer('snare-cripple-anchor-ripples', ripples, 'wave', 'fit', forward=True)],
                     impact=[layer('snare-tangled-silver-thread-cage', Mesh(silver).helix(.34, 1.05, 2, center=(0, .75, 0), width=.02),
                                   'coil', 'unit'),
                             layer('snare-red-eye-mark', Mesh(red).glyph('eye', (0, 2.15, 0), .33), 'pulse', 'unit')])
    raise KeyError(f'spider.{skill}')


def _spider_jockey(skill, rule):
    ref = _reference(30, 'spider-jockey')
    silver, white, red, orange, violet = '#CAD6DD', '#F4FFFF', '#E43B54', '#FFA85B', '#714B95'
    if skill in {'notch', 'wall_ride_v6'}:
        target = Mesh(red).glyph('target', (0, 1.1, 0), .4).glyph('web', (0, 1.1, .02), .33)
        target.spokes(6, .15, .5, .2, '#F4BD6A', .025)
        return scene(ref, ['crimson spider-web target crosshair', 'gold-orange bonus-hit sparks',
                           'dark-purple crimson energy foot ring' if skill == 'notch' else 'silver wall-climb silk trace'],
                     cast=[layer('cohunt-red-purple-energy-ring', Mesh(violet).arc(.69, -160, 150, .08, .03)
                                 .arc(.53, -30, 240, .14, .021, red), 'spin', 'actor')],
                     impact=[layer('cohunt-web-crosshair-and-hit-sparks', target, 'grow', 'unit')])
    if skill == 'shaft':
        arrow = _arrow('#BABDB2', white, 1.05, .068, silver)
        u = Mesh(white, 'energy', .8).line([(-.45, 0, -.48), (-.43, .03, -.84),
                                          (-.22, .05, -1.06), (0, .06, -1.16),
                                          (.22, .05, -1.06), (.43, .03, -.84), (.45, 0, -.48)], .035)
        for x in (-.23, 0, .23):
            u.line([(x, .03, -.6), (x * .6, .03, -1.04)], .012)
        return scene(ref, ['white bone arrow', 'silver-white U-shaped returning-web ribbon',
                           'actual out-and-back path, tight binding silk on hit'],
                     cast=[layer('cohunt-bow-silver-silk-draw', Mesh(silver).arc(.34, -90, 90, width=.03, axis='z'),
                                 'recoil', 'actor', offset=(0, 1.35, .5))],
                     projectile=[layer('cohunt-returning-bone-arrow', arrow, 'still', 'unit'),
                                 layer('cohunt-u-shaped-silver-web-tail', u, 'wave', 'unit')],
                     impact=[layer('cohunt-fold-arrow-binding-silk', Mesh(white).helix(.31, .95, 2, center=(0, .75, 0), width=.027),
                                   'coil', 'unit'),
                             layer('cohunt-fold-arrow-red-target', Mesh(red).glyph('target', (0, 1.2, 0), .27),
                                   'pulse', 'unit')])
    if skill == 'shove':
        seams = Mesh(silver, 'energy')
        for side in (-1, 1):
            seams.arc(.23, -155, 155, .1, .026, center=(side * .4, .1, .65))
            seams.glyph('web', (side * .4, .45, .65), .2)
        return scene(ref, ['twin guardian-spider summoning silk portals', 'low white web spray', 'red protective intercept target'],
                     cast=[layer('guardian-spider-twin-silk-mouths', seams, 'grow', 'actor'),
                           layer('guardian-spider-web-spray', Mesh(white).line([(-.15, .6, .15), (-.55, .2, .75)], .025)
                                 .line([(.15, .6, .15), (.55, .2, .75)], .025), 'sweep', 'actor')],
                     impact=[layer('guardian-spider-slow-binding-mark', Mesh(red).glyph('web', (0, 1.8, 0), .27)
                                   .arc(.4, -160, 160, .06, .023, silver), 'coil', 'unit')])
    if skill == 'draw':
        arc = Mesh(red, 'energy').line([(0, .15 + 1.75 * math.sin(math.pi * i / 24),
                                        3.4 * i / 24) for i in range(25)], .055)
        arc.line([(.18, .2 + 1.7 * math.sin(math.pi * i / 24), 3.4 * i / 24) for i in range(25)], .022, white)
        shell = _cylinder_shell('#C3813D', orange, .72, 1.55, 6)
        return scene(ref, ['high crimson-silver arcing spider leap ribbon', 'hollow amber-orange six-facet physical carapace',
                           'small white sticky web at the actual takeoff point'],
                     cast=[layer('spider-leap-crimson-silver-air-arc', arc, 'sweep', 'actor'),
                           layer('spider-leap-hexagonal-physical-carapace', shell, 'pulse', 'actor'),
                           layer('spider-leap-takeoff-sticky-web', _web_disc(.8, white, True), 'grow', 'actor')],
                     field=[layer('spider-leap-short-takeoff-web-pad', _web_disc(.97, silver, True), 'flutter', 'fit')],
                     impact=[layer('spider-leap-landing-silk-spray', Mesh(silver).spokes(8, .08, .54, .05, width=.023),
                                   'grow', 'unit')])
    if skill == 'palisade':
        arrow_mesh = Mesh(red, 'energy')
        for side in (-1, 0, 1):
            arrow = _arrow('#BF304A', '#FF9A89', .8, .07, '#D2CAC3')
            # These are release-arrow accents, not extra authoritative projectiles.
            for part in arrow.parts:
                if 'center' in part:
                    part['center'][0] += side * .31
                    part['center'][1] += 1.15
                    part['center'][2] += .6
                if 'points' in part:
                    part['points'] = [[x + side * .31, y + 1.15, z + .6] for x, y, z in part['points']]
            arrow_mesh.extend(arrow)
        waves = Mesh(red, 'energy')
        for i in range(6):
            z = .05 + i * .18
            waves.line([(-.9, .085, z), (-.45, .085, z + .018), (0, .085, z),
                        (.45, .085, z + .018), (.9, .085, z)], .022)
        return scene(ref, ['thick twelve-by-one-point-eight silver-white web corridor', 'pulsating red spider-eye anchors',
                           'three crimson bone-arrow release accents', 'slow ripples and true recurring field ticks'],
                     warning=[layer('cohunt-wide-web-warning', Mesh(red).line([(-1, .038, 0), (-1, .038, 1),
                                                                             (1, .038, 1), (1, .038, 0),
                                                                             (-1, .038, 0)], .023),
                                    'pulse', 'fit', forward=True)],
                     cast=[layer('cohunt-three-crimson-bone-arrows', arrow_mesh, 'sweep', 'actor'),
                           layer('cohunt-heavy-web-spray-source', Mesh(white).spokes(9, .08, .6, .25, width=.03),
                                 'grow', 'actor')],
                     field=[layer('cohunt-heavy-silver-web-corridor', _web_corridor(white, True, True),
                                  'flutter', 'fit', forward=True),
                            layer('cohunt-red-strong-slow-waves', waves, 'wave', 'fit', forward=True)],
                     impact=[layer('cohunt-trapped-target-crosshair', Mesh(red).glyph('target', (0, 1.1, 0), .42)
                                   .glyph('web', (0, 1.1, .015), .36, white), 'pulse', 'unit'),
                             layer('cohunt-crimson-bone-tick-sparks', Mesh('#FC907C').debris(7, .5, .45, size=.045),
                                   'shatter', 'unit')])
    raise KeyError(f'spider_jockey.{skill}')


def _stray(skill, rule):
    ref = _reference(31, 'stray')
    ice, cyan, blue, red = '#ECFAFF', '#84DDEF', '#448AD2', '#CB4058'
    if skill in {'rime', 'frost_refund', 'frost_third_hit'}:
        snow = Mesh(ice, 'energy').glyph('snowflake', (0, 2.15, 0), .32)
        if skill == 'frost_refund':
            snow.glyph('arrow', (.35, 2.15, 0), .21, cyan)
        return scene(ref, ['cyan-blue snowflake recovery and haste foot ring', 'six-branch frost marker', f'explicit {skill} cue'],
                     cast=[layer('stray-frost-recovery-circle', Mesh(cyan).arc(.68, -165, 165, .08, .028)
                                 .arc(.5, -45, 240, .12, .022, ice), 'spin', 'actor'),
                           layer('stray-rising-frost-motes', Mesh(ice).debris(6, .45, .2, size=.035), 'rise', 'actor')],
                     impact=[layer('stray-six-branch-snowflake-mark', snow, 'pulse', 'unit'),
                             layer('third-hit-cold-ice-chip-flare', Mesh(cyan).shard(-.18, .4, 0, .12, .4, .07,
                                                                               rotation=(0, 0, 25))
                                   .shard(.18, .45, 0, .12, .4, .07, ice, rotation=(0, 0, -25)), 'shatter', 'unit')])
    if skill == 'fletch':
        arrow = _arrow('#4EA2BD', ice, 1.17, .07, '#A2D7E3')
        arrow.shard(0, 0, .58, .24, .23, .44, cyan, 'glass', .6, rotation=(90, 0, 0))
        tail = Mesh(cyan, 'energy').line([(0, .02, -.52), (0, .02, -1.45)], .038)
        for i in range(6):
            tail.shard((-.08 if i % 2 else .08), .03, -.6 - i * .12, .045, .09, .05,
                       ice, rotation=(i * 20, i * 30, 35))
        return scene(ref, ['crystal-clear ice-cyan bone arrow', 'straight cold crystal-chip light trail',
                           'blue cripple ice shards; target filtering remains authoritative'],
                     cast=[layer('frost-bow-release-glint', Mesh(ice).arc(.33, -90, 90, width=.035, axis='z'),
                                 'recoil', 'actor', offset=(0, 1.25, .55))],
                     projectile=[layer('stray-penetrating-ice-bone-arrow', arrow, 'still', 'unit'),
                                 layer('stray-straight-frost-chip-stream', tail, 'flicker', 'unit')],
                     impact=[layer('stray-cripple-ice-prism-burst', Mesh(cyan, 'glass', .6)
                                   .shard(-.3, .65, 0, .2, .7, .14, rotation=(0, 0, 25))
                                   .shard(.24, .7, .12, .18, .65, .15, ice, rotation=(0, 0, -25))
                                   .shard(0, .35, -.22, .18, .6, .16, rotation=(20, 0, 0)), 'shatter', 'unit'),
                             layer('stray-frost-hit-snowflake', Mesh(ice).glyph('snowflake', (0, 1.9, 0), .25),
                                   'pulse', 'unit')])
    if skill == 'iceblind':
        edges = Mesh(ice, 'glass', .58)
        frost = Mesh(cyan, 'energy', .46)
        # Author one block's seams; the server supplies every successful cell and its lease.
        for axis in range(3):
            plane = [index for index in range(3) if index != axis]
            for a in (-.502, .502):
                for b in (-.502, .502):
                    start, end = [0, 0, 0], [0, 0, 0]
                    start[axis], end[axis] = -.502, .502
                    start[plane[0]] = end[plane[0]] = a
                    start[plane[1]] = end[plane[1]] = b
                    edges.line([start, end], .012, cyan if axis == 1 else ice)
            for side in (-.504, .504):
                for begin, end in (((-.2, 0), (.2, 0)), ((-.1, -.173), (.1, .173)),
                                   ((-.1, .173), (.1, -.173))):
                    points = []
                    for u, v in (begin, end):
                        point = [0, 0, 0]
                        point[axis], point[plane[0]], point[plane[1]] = side, u, v
                        points.append(point)
                    frost.line(points, .01, ice)
        prism = Mesh(cyan, 'glass', .34).shard(0, 1.15, .5, .9, 1.55, .14)
        prism.glyph('crystal', (0, 1.15, .59), .75, ice)
        prism.line([(.62, 1.45, .65), (.3, 1.26, .63), (.5, 1.1, .62), (.15, .9, .61)], .04, '#B677D3')
        return scene(ref, ['glass seams and six-face ice flowers on exact server-owned packed-ice cells',
                           'floating faceted ice-diamond spell-block prism',
                           'purple incoming spell reflection accent, not persistent damage immunity'],
                     cast=[layer('ice-mirror-floating-spell-block-prism', prism, 'grow', 'actor')],
                     field=[layer('stray-packed-ice-cell-glass-seams', edges, 'still', 'terrain', terrain='packed_ice'),
                            layer('stray-packed-ice-cell-six-face-frost', frost, 'still', 'terrain', terrain='packed_ice')],
                     impact=[layer('ice-mirror-shattered-purple-spell', Mesh('#B987DD').debris(8, .45, .65, size=.045),
                                   'shatter', 'unit'),
                             layer('ice-mirror-cyan-prism-flash', Mesh(ice).glyph('crystal', (0, .8, 0), .43),
                                   'pulse', 'unit')])
    if skill == 'snowshoe':
        ribbon = _wind_ribbon(cyan, 2.6, .4, True)
        ribbon.arc(.58, -120, 80, .2, .026, ice)
        snow = Mesh(ice, 'solid')
        for i in range(9):
            snow.box((i % 3 - 1) * .23, .12 + i % 4 * .15, -i * .19,
                     .055, .018, .055, rotation=(i * 15, 45, 0))
        return scene(ref, ['snowy cold-wind backward step arc', 'white snow flakes', 'gentle slow-fall silk-white ribbons'],
                     cast=[layer('snow-step-backward-cold-wind', ribbon, 'sweep', 'actor'),
                           layer('snow-step-suspended-flakes', snow, 'flutter', 'actor')],
                     impact=[layer('snow-step-cleansing-frost-circle', Mesh(ice).arc(.55, -160, 160, .055, .025),
                                   'ripple', 'unit')])
    if skill == 'thaw':
        inner = _inner_radius(rule, 1.8 / 3.8)
        spikes = Mesh(blue, 'glass', .62)
        cracks = Mesh(cyan, 'energy')
        for i in range(24):
            a = math.tau * i / 24
            spikes.spike(math.sin(a) * .94, .12 + (i % 3) * .12, math.cos(a) * .94,
                         .45 + (i % 3) * .2, .12, ice if i % 4 == 0 else cyan,
                         rotation=(10, math.degrees(a), 10))
            if i % 2 == 0:
                spikes.spike(math.sin(a) * inner, .14, math.cos(a) * inner, .38, .085,
                             '#D7F8F3', rotation=(-10, math.degrees(a), -10))
            cracks.line([(math.sin(a) * inner, .03, math.cos(a) * inner),
                         (math.sin(a + .025) * .73, .03, math.cos(a + .025) * .73),
                         (math.sin(a) * .96, .03, math.cos(a) * .96)], .017)
        return scene(ref, ['hollow double ice-tomb ring with true inner safe radius', 'jagged cyan-blue grave ice spikes',
                           'frost cracks only within the annulus', 'scarlet frost-cracked grievous-wound glyph'],
                     warning=[layer('frozen-tomb-double-ring-warning', Mesh(blue).ring(.99, .045, .025)
                                    .ring(inner, .045, .025, ice), 'pulse', 'fit')],
                     cast=[layer('frozen-tomb-release-snowflake', Mesh(ice).glyph('snowflake', (0, 1.3, .5), .44),
                                 'rise', 'actor')],
                     field=[layer('frozen-tomb-hollow-spike-annulus', spikes, 'rise', 'fit'),
                            layer('frozen-tomb-annular-frost-ground-cracks', cracks, 'flicker', 'fit'),
                            layer('frozen-tomb-cold-boundary-rings', Mesh(cyan).ring(.98, .05, .028)
                                  .ring(inner, .05, .028, ice), 'ripple', 'fit')],
                     impact=[layer('frozen-tomb-frost-cracked-red-wound', Mesh(red).glyph('snowflake', (0, 2.3, 0), .37)
                                   .line([(-.2, 2.1, .02), (.04, 2.28, .02), (-.06, 2.37, .02), (.23, 2.54, .02)],
                                         .045, ice), 'pulse', 'unit'),
                             layer('frozen-tomb-ice-shatter', Mesh(ice).debris(10, .6, .24, size=.08), 'shatter', 'unit')])
    raise KeyError(f'stray.{skill}')


def _wither_skeleton(skill, rule):
    ref = _reference(32, 'wither-skeleton')
    black, ash, red, gold, white = '#27242B', '#797A78', '#C3433D', '#D8AE51', '#FFFDF0'
    if skill in {'soot', 'execution_refund'}:
        decay = Mesh(ash, 'smoke', .26).ring(.72, .12, .08)
        decay.arc(.6, -155, 120, .07, .026, red)
        mark = Mesh(black).glyph('sword', (0, 2.2, 0), .37)
        mark.line([(0, 1.98, .018), (0, 2.57, .018)], .038, red)
        return scene(ref, ['ash-black crimson decay foot ring', 'charred red wither blade mark',
                           'gold full-cooldown-return sparks' if skill == 'execution_refund' else 'wither and grievous wound application'],
                     cast=[layer('wither-decay-foot-ring', decay, 'rise', 'actor'),
                           layer('wither-kill-return-gold-sparks', Mesh(gold).spokes(7, .12, .68, .18, width=.025),
                                 'spin', 'actor')],
                     impact=[layer('wither-charred-red-blade-mark', mark, 'pulse', 'unit')])
    if skill == 'edge':
        inner = _inner_radius(rule, 1.5 / 3.5)
        trench = Mesh(black).ring(.97, .035, .055, material='solid')
        trench.ring(inner, .035, .038, material='solid')
        trench.arc(.9, -170, 15, .045, .028, red).arc(.75, 10, 160, .045, .024, gold)
        trench.ring(inner + .06, .045, .018, red)
        blade = Mesh(gold, 'energy').arc(.94, -150, 15, .21, .07)
        blade.arc(.78, 20, 160, .18, .065, red).arc(.88, -160, 25, .22, .13, black)
        return scene(ref, ['hollow coal-black ember-red annular sword trench', 'blood-cost moonwheel paired sweeping crescents',
                           'inner safe area stays empty; armor fracture at hit'],
                     warning=[layer('moonwheel-hollow-ring-warning', Mesh(red).ring(.99, .035, .02)
                                    .ring(inner, .035, .02), 'pulse', 'fit')],
                     cast=[layer('moonwheel-black-gold-red-blade-sweep', blade, 'spin', 'fit', speed=1.3),
                           layer('moonwheel-paid-blood-bead', Mesh(red, 'glass', .7).sphere(.07, (0, .65, .3),
                                                                                       segments=8, rings=4),
                                 'rise', 'actor')],
                     field=[layer('moonwheel-charred-hollow-sword-groove', trench, 'flicker', 'fit')],
                     impact=[layer('moonwheel-armor-ember-split', Mesh(ash).shard(-.27, .45, 0, .12, .48, .08,
                                                                             rotation=(0, 0, 32))
                                   .shard(.27, .45, 0, .12, .48, .08, red, rotation=(0, 0, -32)), 'shatter', 'unit')])
    if skill == 'sidestep':
        guard = Mesh('#594B3C', 'glass', .4).arc(.72, -140, 140, width=.09, axis='z', center=(0, 1, .64))
        guard.arc(.74, -140, 140, width=.028, axis='z', center=(0, 1, .66), color='#F2B360')
        guard.box(0, 1.03, .7, 1.1, .085, .085, ash, 'solid')
        guard.box(-.48, 1.03, .7, .075, .32, .09, gold, 'solid')
        return scene(ref, ['coal-grey amber physical parry arc', 'horizontal stone sword guard',
                           'counter crescent is only emitted by parry_counter, not fabricated on empty parry'],
                     cast=[layer('coal-sword-brief-physical-guard', guard, 'recoil', 'actor'),
                           layer('parry-step-charcoal-wind', _wind_ribbon(ash, 1.6, .3, True), 'sweep', 'actor')],
                     impact=[layer('parry-contact-amber-crisp-sparks', Mesh('#FFCC7C').spokes(7, .07, .5, .55, width=.03),
                                   'shatter', 'unit')])
    if skill == 'parry_counter':
        angle = _fan_angle(rule, 80)
        moon = _fan(black, angle, .38, width=.12)
        moon.extend(_fan(gold, angle, .38, .98, .035)).extend(_fan(red, angle, .27, .92, .04))
        return scene(ref, ['confirmed parry-only giant black-gold counter crescent', 'hot red-gold cutting edge',
                           'forward cone counter shape and slow hit'],
                     cast=[layer('confirmed-parry-black-gold-counter-crescent', moon, 'sweep', 'fit')],
                     impact=[layer('counter-crescent-gold-hit-sparks', Mesh(gold).spokes(8, .1, .64, .3, width=.035),
                                   'shatter', 'unit'),
                             layer('counter-crescent-slow-ash-ripple', Mesh(ash).ring(.6, .07, .025), 'ripple', 'unit')])
    if skill == 'scabbard':
        thrust = Mesh(black, 'energy').line([(0, .9, -.1), (0, .9, 2.45)], .14)
        thrust.line([(0, .95, -.1), (0, .95, 2.7)], .03, gold)
        thrust.line([(-.1, .8, 0), (0, .82, .55), (.1, .85, 1.12), (0, .9, 2.4)], .028, red)
        return scene(ref, ['straight coal-black ember blade thrust', 'thin red-gold puncture edge', 'local sweep after dash'],
                     warning=[layer('ember-blade-landing-warning', Mesh(red).ring(.98, .035, .023)
                                    .arc(.88, -120, 120, .045, .015, gold), 'pulse', 'fit')],
                     cast=[layer('ember-blade-straight-dash-thrust', thrust, 'sweep', 'actor')],
                     field=[layer('ember-blade-landing-sweep', Mesh(red).arc(.95, -125, 125, .07, .03)
                                  .arc(.78, -100, 100, .12, .045, black), 'sweep', 'fit')],
                     impact=[layer('ember-blade-wither-cooldown-cut', Mesh(red).glyph('sword', (0, 1.55, 0), .36)
                                   .line([(-.32, .4, 0), (.32, .75, 0)], .045, gold), 'grow', 'unit')])
    if skill == 'sentence':
        sword = Mesh(black).box(0, 2.6, 0, .56, 2.8, .16)
        sword.shard(0, 1.05, 0, .56, .85, .16, rotation=(180, 0, 0))
        sword.box(0, 4.04, 0, 1.24, .18, .24, '#8B672F').box(0, 4.47, 0, .16, .7, .17, black)
        sword.box(0, 2.55, .1, .06, 2.85, .025, red, 'energy')
        sword.line([(-.28, 1.2, .1), (-.28, 3.93, .1)], .035, gold)
        sword.line([(.28, 1.2, .1), (.28, 3.93, .1)], .035, gold)
        return scene(ref, ['vertical skyfall giant coal-black red-gold judgement sword', 'white true-damage execution burst',
                           'one confirmed sword impact, no invented execution success', 'white shield-ring fracture'],
                     warning=[layer('judgement-locked-target-warning', Mesh(red).ring(.95, .05, .035)
                                    .glyph('sword', (0, 2.1, 0), .27, gold), 'pulse', 'fit')],
                     cast=[layer('judgement-source-ash-gold-sigil', Mesh(gold).glyph('sword', (0, 1.65, .5), .38),
                                 'rise', 'actor')],
                     impact=[layer('judgement-giant-coal-gold-skyfall-sword', sword, 'fall', 'unit', duration=.85),
                             layer('judgement-shattered-white-shield', _broken_plates('#F3F4E4', white),
                                   'shatter', 'unit'),
                             layer('judgement-pure-white-true-damage-ring', Mesh(white).ring(.85, .1, .055)
                                   .spokes(12, .08, .86, .15, width=.04), 'grow', 'unit'),
                             layer('judgement-charred-red-ground-split', _saw(.74, red, 12, width=.04), 'ripple', 'unit')])
    raise KeyError(f'wither_skeleton.{skill}')


def _zombified_piglin(skill, rule):
    ref = _reference(33, 'zombified-piglin')
    gold, red, dark, white = '#D8A836', '#C73546', '#493533', '#FFFBEB'
    if skill in {'feud', 'feud_return'}:
        swords = Mesh(gold).glyph('sword', (-.15, 2.2, 0), .43)
        swords.glyph('sword', (.15, 2.2, .015), .43, '#FFD775')
        swords.line([(-.35, 1.95, .025), (.35, 2.6, .025)], .043, red)
        return scene(ref, ['crossed bright red-gold vendetta swords above the actual aggressor', 'gold-red attack-speed and haste foot vortex',
                           'kill repayment sparks' if skill == 'feud_return' else 'damage-triggered vendetta mark'],
                     cast=[layer('vendetta-gold-red-attack-speed-vortex', Mesh(gold).arc(.7, -160, 150, .06, .04)
                                 .arc(.52, -30, 240, .11, .025, red), 'spin', 'actor')],
                     impact=[layer('vendetta-crossed-gold-sword-mark', swords, 'pulse', 'unit'),
                             layer('vendetta-return-gold-sparks', Mesh('#FFE295').spokes(6, .12, .54, .22, width=.025),
                                   'shatter', 'unit')])
    if skill == 'sword':
        angle = _fan_angle(rule, 80)
        cross = _fan(gold, angle, .22, width=.065)
        cross.extend(_fan(red, angle, .42, .94, .055))
        cross.line([(-.58, .12, .75), (.52, .6, .75)], .042, '#FFD574')
        cross.line([(-.52, .6, .68), (.58, .12, .68)], .04, red)
        return scene(ref, ['crossed blood-gold fan slash light', 'two-recast debt-sword motif, one cast per real stage',
                           'marked-target armor break sparks'],
                     cast=[layer('debt-sword-crossed-blood-gold-fan', cross, 'sweep', 'fit')],
                     impact=[layer('debt-sword-armor-debt-shatter', Mesh(gold).shard(-.25, .6, 0, .14, .4, .08,
                                                                               rotation=(0, 0, 35))
                                   .shard(.25, .6, 0, .14, .4, .08, red, rotation=(0, 0, -35)), 'shatter', 'unit')])
    if skill == 'rally':
        shell = _cylinder_shell('#FAF7E7', white, .78, 1.65, 10)
        return scene(ref, ['crimson-hot-gold taunt shock rings', 'single central plain-white shield shell',
                           'self shield only, no invented ally shielding'],
                     cast=[layer('red-eye-rally-central-white-shell', shell, 'grow', 'actor'),
                           layer('red-eye-rally-taunt-source', Mesh(red).glyph('sound', (0, 1.2, .7), .42, width=.04),
                                 'grow', 'actor')],
                     field=[layer('red-eye-rally-gold-red-taunt-ring', _saw(.98, red, 18, width=.04)
                                  .ring(.8, .13, .023, gold), 'ripple', 'fit')],
                     impact=[layer('taunted-vendetta-gold-blade', Mesh(gold).glyph('sword', (0, 2.2, 0), .38)
                                   .glyph('eye', (0, 2.6, 0), .21, red), 'pulse', 'unit')])
    if skill == 'drag':
        hook = _short_chain(gold)
        hook.line([(0, 0, 1.35), (.19, .06, 1.47), (.27, .07, 1.29), (.15, .07, 1.17)], .065, '#F5D777')
        grip = _short_chain(gold, .65, 5)
        grip.ring(.42, width=.048, axis='z', center=(0, .85, 0), color=red)
        grip.line([(0, .8, 0), (.19, .94, 0), (.3, .75, 0), (.18, .65, 0)], .055, '#FFD571')
        return scene(ref, ['short molten-gold chain launch and hook', 'crimson actual-target grip ring',
                           'amber cripple sparks; no fabricated ten-block endpoint'],
                     cast=[layer('molten-gold-chain-launch', hook, 'sweep', 'actor', offset=(0, 1.05, .3))],
                     impact=[layer('molten-chain-actual-target-hook-ring', grip, 'recoil', 'unit'),
                             layer('chain-cripple-amber-sparks', Mesh('#FFC269').spokes(8, .08, .58, .5, width=.032),
                                   'shatter', 'unit')])
    if skill == 'warrant':
        edge = Mesh(gold, 'energy').ring(.96, .045, .035)
        edge.ring(.77, .04, .023, red)
        for i in range(12):
            a = math.tau * i / 12
            edge.line([(math.sin(a) * .82, .035, math.cos(a) * .82),
                       (math.sin(a + .08) * .95, .06, math.cos(a + .08) * .95)], .048,
                      red if i % 2 else gold)
        chains = Mesh(gold, 'solid')
        for i in range(10):
            a = math.tau * i / 10
            chains.ring(.035, width=.012, axis='z', center=(math.sin(a) * .87, .27, math.cos(a) * .87), segments=8)
        return scene(ref, ['dark-gold crimson four-block personal vendetta battle circle', 'alternating blade cuts at the rim',
                           'rising chain sparks and nether embers', 'true guard summon cue only, no independent fake bodies'],
                     cast=[layer('vendetta-guard-summon-gold-sword-flare', Mesh(gold).glyph('sword', (-.45, .9, .3), .25)
                                 .glyph('sword', (.45, .9, .3), .25), 'rise', 'actor')],
                     field=[layer('vendetta-battle-circle-cutting-rim', edge, 'spin', 'fit', speed=.65),
                            layer('vendetta-battle-circle-rising-chain-sparks', chains, 'rise', 'fit'),
                            layer('vendetta-battle-circle-nether-embers', Mesh(red).debris(12, .86, .15, size=.025),
                                  'flicker', 'fit')],
                     impact=[layer('vendetta-battle-circle-blood-gold-hit', Mesh(gold).line([(-.3, .25, 0), (.3, .65, 0)], .055)
                                   .line([(-.3, .65, .015), (.3, .25, .015)], .05, red), 'sweep', 'unit'),
                             layer('vendetta-battle-circle-renewed-sword-mark', Mesh(gold).glyph('sword', (0, 2.1, 0), .27),
                                   'pulse', 'unit')])
    raise KeyError(f'zombified_piglin.{skill}')


_BUILDERS = {
    'piglin': _piglin,
    'piglin_brute': _piglin_brute,
    'ravager': _ravager,
    'silverfish': _silverfish,
    'skeleton_horse_rider': _skeleton_horse_rider,
    'slime': _slime,
    'spider': _spider,
    'spider_jockey': _spider_jockey,
    'stray': _stray,
    'wither_skeleton': _wither_skeleton,
    'zombified_piglin': _zombified_piglin,
}


def build(hero, skill, rule):
    if hero not in _BUILDERS:
        raise KeyError(f'Unknown reference hero {hero}')
    return _BUILDERS[hero](skill, rule)
