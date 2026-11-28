"""First-page skill art for the powder, tide, prism and dragon families.

The renderer owns floor projection and the server owns positions, targets and
lifetimes. Geometry here is local to the socket, region or confirmed contact.
"""

import math

from vfx_scene_primitives import Mesh, layer


# Socket, floor material and the primary meaning of a confirmed effect.
PROFILES = {
    'creeper': {
        'spark': ('core', 'ember', 'attack'), 'leap': ('feet', 'ember', 'benefit'),
        'defuse': ('core', 'hex', 'benefit'), 'overload': ('core', 'fracture', 'attack'),
    },
    'drowned': {
        'tines': ('weapon', 'current', 'control'), 'riptide': ('weapon', 'current', 'control'),
        'shore': ('feet', 'ripple', 'control'), 'surge': ('weapon', 'current', 'attack'),
    },
    'elder_guardian': {
        'ray': ('eye', 'hex', 'attack'), 'reef': ('eye', 'hex', 'control'),
        'warding_tide': ('core', 'ripple', 'benefit'), 'sanctum': ('eye', 'current', 'control'),
    },
    'ender_dragon': {
        'breath': ('mouth', 'fracture', 'attack'), 'landed_jaws': ('mouth', 'fracture', 'attack'),
        'sweep': ('wing', 'current', 'benefit'), 'seam': ('wing', 'fracture', 'attack'),
        'glide': ('body', 'ripple', 'benefit'), 'cloud': ('claw', 'fracture', 'attack'),
    },
}

PALETTES = {
    'creeper': ('#E7AF69', '#ACBE62', '#DED398'),
    'drowned': ('#DAB77F', '#68C7D1', '#B8D69D'),
    'elder_guardian': ('#DDA55F', '#5ABFBB', '#B9D498'),
    'ender_dragon': ('#C393D6', '#9E85C9', '#C4D5A2'),
}


def _socket(name, mesh, motion='still', **options):
    return layer(name, mesh, motion, 'actor', sourceSocket=True, **options)


def _original(stages, stage, identity):
    # Fail during authoring if a retained signature moves or is retired.
    return next(item for item in stages[stage] if item['id'] == identity)


def _accent(points, rim, core, width):
    m = Mesh(rim, 'energy', .55)
    m.tube(points, width)
    m.line(points, width * .32, core, alpha=.86)
    return m


def _powder():
    mesh = Mesh('#78644D')
    for i, (x, z, y) in enumerate([(.08,.15,.10),(-.16,.06,.13),(.14,-.14,.03),
                                  (.02,-.12,.22),(-.08,-.18,.07),(.18,.02,.16)]):
        mesh.shard(x, y, z, .035, .085, .043, rotation=(i*11, i*38, 24))
        mesh.line([(x,y,z),(x*.58,y*.77,z*.65)], .012, '#D6A05E', alpha=.73)
    return mesh


def _fuse():
    points = [(-.075,-.06,-.12),(.02,-.015,-.08),(-.03,.04,.035),(.035,.11,.12)]
    mesh = _accent(points, '#CE8247', '#E5C894', .043)
    mesh.tube([(x-.016,y-.013,z) for x,y,z in points], .016, '#897356', 'solid')
    mesh.shard(.036,.115,.12,.054,.075,.047,'#DCC07B','glass',.85)
    return mesh


def _cross(rule):
    area = rule['area']
    half = area['width'] / (2 * area['length'])
    mesh = Mesh('#997454', 'solid', .88)
    for axis in range(4):
        a = math.pi * axis / 2
        def arm(r, y, side):
            return (math.cos(a)*r-math.sin(a)*side, y, math.sin(a)*r+math.cos(a)*side)
        for side in (-1, 1):
            ridge = [arm(r, y, half*side*w) for r,y,w in
                     ((.03,.04,.22),(.30,.10,.45),(.48,.035,.37),(.76,.11,.63),(.98,.045,.73))]
            mesh.tube(ridge, .012)
            mesh.extend(_accent([(x,y+.021,z) for x,y,z in ridge], '#D08D44', '#E4CB93', .017))
            x,y,z = ridge[2]
            mesh.shard(x,y+.05,z,.031,.14,.047,'#A68C70',rotation=(12,axis*90,side*24))
    return mesh


def _trident():
    mesh = Mesh('#688D87')
    mesh.tube([(0,-.46,0),(0,.05,0),(0,.44,0)], .032, '#78795F')
    for side in (-1, 0, 1):
        points = [(0,.085,0),(side*.135,.16,0),(side*.16,.31,0),(side*.125,.46+(.075 if not side else 0),0)]
        mesh.tube(points,.03,'#77AEA8')
        mesh.line([(x-.014,y,z+.017) for x,y,z in points],.014,'#C2DAD0')
    return mesh


def _water_blades():
    mesh = Mesh('#68ABAF', 'glass', .55)
    for side in (-1, 1):
        ridge = [(side*.055,.025,.15),(side*.155,.065,.02),(side*.275,.045,-.32),(side*.31,-.02,-.65)]
        mesh.tube(ridge,.047)
        mesh.line([(x,y+.023,z) for x,y,z in ridge],.016,'#B6D5D0')
        mesh.shard(side*.23,.04,-.27,.045,.12,.05,'#88B1A7','solid',.75,(62,0,side*25))
    return mesh


def _foam(color='#96CFD0'):
    mesh = Mesh(color, 'glass', .58)
    for i in range(5):
        a = i*2.40
        points = [(math.cos(a)*r,h,math.sin(a)*r) for r,h in ((.025,.025),(.12,.16),(.24,.21),(.31,.15))]
        mesh.tube(points,.019)
        mesh.line(points[1:],.009,'#CCD7BE',alpha=.74)
    return mesh


def _ward_scales():
    mesh = Mesh('#74958A')
    for side in (-1, 1):
        for i in range(3):
            x, y, z = side*(.20+i*.086), .28+i*.19, .16-i*.105
            mesh.shard(x,y,z,.092,.21,.032,rotation=(12,side*20,side*28))
            mesh.line([(x-side*.04,y+.012,z+.02),(x,y+.103,z+.016),
                       (x+side*.04,y+.015,z+.02)],.014,'#C3D5A3')
    return mesh


def _creeper(k, rule, stages):
    if k == 'spark':
        stages['windup'] = [_socket('braided-fuse-heating-at-charge', _fuse(), 'pulse')]
        stages['cast'] = [_socket('powder-primer-rupture', _powder(), 'shatter')]
        stages['field'] = [layer('hot-granules-inside-blast', _powder(), 'shatter', 'field',
                                 scale=(2.3,1,2.3))]
        stages['impact'] = [layer('powder-grit-at-confirmed-contact', _powder(), 'shatter', 'unit')]
    elif k == 'leap':
        # Haste trails on the creature; the 0.1-block resource heartbeat is private.
        vents = _original(stages, 'cast', 'igniting-paired-fuse-vents')
        stages['windup'] = []
        stages['cast'] = [vents]
        stages['field'] = [layer('low-fuse-stitches-behind-feet', _fuse(), 'flutter', 'actor',
                                 offset=(0,.24,-.34),noTail=True)]
        stages['warning'] = [layer('sputtering-before-ignition', _fuse(), 'pulse','actor',
                                   offset=(0,.26,-.33),role='benefit')]
        stages['impact'] = [layer('recovered-primer-spark',_fuse(),'shatter','unit',
                                  scale=(.48,.48,.48),role='benefit')]
    elif k == 'defuse':
        shell = _original(stages, 'cast', 'v8-v7-pressure-shell-complete-organic-capsule')
        shell['role'] = 'benefit'
        stages['windup'] = [_socket('sealed-primer-warms', _fuse(), 'pulse',role='benefit')]
        stages['cast'] = [shell]
        stages['impact'] = [layer('primer-seals-on-shield-entry',_fuse(),'grow','unit',role='benefit')]
    elif k == 'overload':
        stages['cast'] = [_socket('overload-igniter-splits',_fuse(),'shatter')]
        stages['field'] = [layer('four-radial-powder-trains', _cross(rule),space='field')]
        stages['impact'] = [layer('overload-lifted-carbon', _powder(), 'shatter', 'unit')]
        primer = Mesh('#D8BC7B','energy',.68)
        for side in (-1,1):
            primer.line([(side*.27,.03,.11),(side*.14,.12,.045),(side*.035,.16,-.03)],.023)
        stages['impact'].append(layer('consumed-primer-armour-shear',primer,'shatter','unit',
                                      whenConsumedBuff='creeper_high_pressure_v8',role='control'))


def _drowned(k, rule, stages):
    if k == 'tines':
        stages['cast'] = [_socket('water-peels-from-thrown-shaft',_water_blades(),'recoil')]
        # The descending single spear is drawn at the server-selected ground point throughout the actual warning.
        stages['warning'] = [layer('descending-anchor-trident',_trident(),'fall','unit',
                                   rotation=(172,0,8),offset=(0,.43,0))]
        stages['field'] = [layer('embedded-trident',_trident(),space='unit',rotation=(172,0,8),offset=(0,.40,0))]
        stages['impact'] = [layer('inward-breaking-anchor-foam',_foam(),'shatter','unit')]
    elif k == 'riptide':
        stages['cast'] = [_socket('riptide-split-bow-wave',_water_blades(),'recoil')]
        stages['field'] = [layer('low-heel-wake',_water_blades(),space='actor',offset=(0,.17,-.1),noTail=True)]
        stages['impact'] = [layer('grazing-spray',_foam(),'shatter','unit')]
    elif k == 'shore':
        stages['windup'] = []
        stages['cast'] = [_socket('outgoing-tide-spout',_foam(),'shatter',role='control',duration=.43),
                          layer('returning-nacre-plates',_ward_scales(),'rise','actor',
                                offset=(0,.25,0),delay=.22,role='benefit')]
        stages['field'] = [layer('low-first-surge',_foam(),'grow','field',scale=(1.6,.65,1.6),role='control')]
        # Impact cue locations can be enemies or allies. No friendly shield is drawn on a pushed enemy.
        stages['impact'] = [layer('shore-water-contact',_foam(),'shatter','unit')]
    elif k == 'surge':
        stages['windup'] = [_socket('electric-prongs-draw-charge',_arc(),'pulse',scale=(.85,.85,.25))]
        # Successive targets receive actual impact cues. No invented secondary branch targets.
        stream = _accent([(0,0,-1),(.016,.015,-.38),(-.02,.025,.28),(0,0,1)],
                         '#73AFBA','#B9D6C9',.040)
        stages['cast'] = [layer('energized-trident-channel',stream,space='link',sourceSocket=True),
                          layer('split-spark-through-tidal-chain',_arc(),'pulse','link',sourceSocket=True)]
        arc = _arc()
        stages['impact'] = [layer('lightning-tip-on-confirmed-chain-target',arc,'shatter','unit',
                                  rotation=(90,0,0),scale=(1,1,.48)),
                            layer('conductive-droplet-fan',_foam(),'shatter','unit',delay=.13)]


def _arc():
    points = [(0,0,-1),(.025,.04,-.67),(-.073,.02,-.43),(.065,-.02,-.17),
              (.01,.035,.20),(.065,.045,.43),(-.035,.04,.74),(0,0,1)]
    m = _accent(points,'#8FC2C4','#D9CE9B',.024)
    m.line([points[4],(.12,.10,.31),(.16,.09,.37)],.012,'#DAC497',alpha=.7)
    return m


def _iris():
    mesh = Mesh('#829D93')
    for i in range(4):
        a = math.pi/2*i+math.pi/4
        x,y = math.cos(a),math.sin(a)
        mesh.shard(x*.095,y*.095,0,.047,.14,.031,rotation=(0,0,i*90+52))
        mesh.line([(x*.091,y*.091,.025),(x*.035,y*.035,.07)],.017,'#DBC080')
    mesh.sphere(.044,(0,0,.055),'#D8BE86','glass',.88,segments=8,rings=3)
    return mesh


def _currents():
    mesh = Mesh('#59999F','glass',.59)
    for i in range(3):
        pts=[]
        for j in range(9):
            t=j/8
            a=i*math.tau/3 + t*1.42
            r=.91-.80*t
            pts.append((math.sin(a)*r,.055+.11*t,math.cos(a)*r))
        mesh.tube(pts,.033)
        mesh.line(pts,.012,'#93C8C0',alpha=.81)
    return mesh


def _elder(k, rule, stages):
    if k == 'ray':
        stages['windup'] = [_socket('single-eye-four-iris-leaves',_iris(),'pulse')]
        stages['cast'] = [_socket('prism-lens-opens',_iris(),'recoil')]
        beam = _accent([(0,0,-1),(0,0,1)],'#D4A35B','#E2CE9A',.046)
        stages['field'] = [layer('live-beam-from-single-eye',beam,space='link',sourceSocket=True)]
        stages['impact'] = [layer('scattered-lens-afterimage',_iris(),'shatter','unit',role='control')]
    elif k == 'reef':
        stages['windup'] = [_socket('temple-eye-facets',_iris(),'pulse',role='control')]
        stages['cast'] = [_socket('temple-lens-closes',_iris(),'recoil',role='control')]
        # Preserve the material trim on the authoritative, independently destroyable 5x5 wall cells.
        stages['field'] = [item for item in stages['field'] if item['space']=='terrain']
        stages['impact'] = [layer('reef-contact-salt-spray',_foam(),'shatter','unit',role='control')]
    elif k == 'warding_tide':
        stages['windup'] = []
        stages['cast'] = [layer('prism-plates-open-at-flanks',_ward_scales(),'grow','actor',
                                offset=(0,.4,0),role='benefit')]
        stages['field'] = [layer('cleansing-water-arms',_currents(),'grow','field',alpha=.54,role='benefit')]
        stages['impact'] = [layer('cleanse-prism-opens',_ward_scales(),'rise','unit',
                                  scale=(.65,.65,.65),role='benefit')]
    elif k == 'sanctum':
        stages['windup'] = [_socket('vortex-focus-at-eye',_iris(),'pulse')]
        stages['cast'] = [_socket('eye-lens-releases-current',_iris(),'recoil')]
        stages['field'] = [layer('tide-pulls-into-abyss',_currents(),'wave','field',role='control')]
        # Gentle surf in the centre follows the offensive surge. Healing cues don't pick a fake target.
        foam = _foam('#A6C7A7')
        stages['field'].append(layer('sheltered-sanctum-spring',foam,'billow','field',
                                     delay=.09,scale=(.85,1.25,.85),role='benefit'))
        stages['impact'] = [layer('tide-eye-contact',_foam(),'shatter','unit')]


def _wing():
    mesh = Mesh('#858299','glass',.43)
    for side in (-1,1):
        for n in range(2):
            ridge=[(side*.12,.04,.12),(side*(.54+n*.06),.12,.03),
                   (side*(.89+n*.15),.16,-.23),(side*(1.25+n*.19),.06,-.57-n*.23)]
            mesh.tube(ridge,.04-n*.013)
            mesh.line(ridge,.014,'#CEC3D7',alpha=.68)
    return mesh


def _crack():
    mesh = Mesh('#736879')
    for i in range(7):
        a=i*math.tau/7
        pts=[(math.cos(a+d)*r,h,math.sin(a+d)*r) for r,h,d in
             ((.11,.04,0),(.32,.09,.12),(.45,.04,-.09),(.67,.1,.06),(.93,.04,-.05))]
        mesh.tube(pts,.013)
        mesh.line([(x,y+.014,z) for x,y,z in pts],.009,'#B393C5',alpha=.79)
        x,y,z=pts[2]
        mesh.shard(x,y+.055,z,.036,.14,.047,'#A094AD',rotation=(26,i*41,18))
    return mesh


def _breath():
    mesh = _accent([(0,0,-1),(.02,.01,-.51),(-.02,0,.30),(0,0,1)],
                   '#A375BF','#CFB8D9',.075)
    for side in (-1,1):
        pts=[(0,0,-1),(side*.05,.015,-.64),(side*.11,-.04,-.22),
             (side*.075,.08,.42),(side*.12,.03,.75),(0,0,1)]
        mesh.tube(pts,.032,'#966AB0','glass',.54)
    return mesh


def _dragon(k, rule, stages):
    if k == 'breath':
        plume = Mesh('#AD83C4','glass',.72)
        for side in (-1,1):
            plume.shard(side*.05,.015,.04,.05,.11,.055,rotation=(65,side*12,0))
        stages['windup'] = [_socket('violet-throat-condensate',plume,'pulse',fromDragonMouth=True)]
        stages['cast'] = [_socket('dragon-mouth-condensate-releases',plume,'recoil',fromDragonMouth=True)]
        stages['field'] = [layer('living-breath-from-jaw-to-ground',_breath(),'wave','link',
                                 fromDragonMouth=True,sourceSocket=True),
                           layer('fractured-amethyst-pool',_crack(),space='field')]
        stages['impact'] = [layer('brittle-violet-scale',plume,'shatter','unit')]
    elif k == 'landed_jaws':
        # Teeth at the moving mouth remain small; the paired incisions describe the real forward cone.
        teeth = Mesh('#CCC4AE')
        for side in (-1,1):
            for i in range(3):
                teeth.spike(side*(.095+i*.047),.065-i*.014,.14-i*.13,.13-i*.014,.043,
                            rotation=(166,0,side*15))
        stages['windup'] = [_socket('ivory-jaw-opens',teeth,'recoil',fromDragonMouth=True)]
        stages['cast'] = [_socket('ivory-jaw-closes',teeth,'grow',fromDragonMouth=True)]
        stages['field'] = [_original(stages,'field','opposing-incisions-inside-bite-cone')]
        stages['impact'] = [_original(stages,'impact','v8-v7-dragon-jaws-white-fang-incision')]
    elif k == 'sweep':
        stages['cast'] = [layer('bilateral-wingtip-vortices',_wing(),'recoil','actor',offset=(0,1.2,0)),
                          _original(stages,'cast','v8-v7-dragon-air-sweep-shed-crystal-scale')]
        stages['impact'] = [layer('wing-air-slips-through',_wing(),'shatter','unit',
                                  scale=(.32,.5,.32),role='benefit')]
    elif k == 'seam':
        stages['windup'] = [_original(stages,'windup','v8-v7-dragon-nest-shock-gathered-wing-spars')]
        stages['cast'] = [layer('folded-wing-downwash',_wing(),'recoil','actor',offset=(0,.62,0))]
        stages['field'] = [layer('wing-slam-raised-rock-faults',_crack(),space='field'),
                           _original(stages,'field','grounded-wing-pressure-fronts')]
        stages['impact'] = [layer('loose-rock-at-wing-contact',_crack(),'shatter','unit',scale=(.40,.7,.40))]
    elif k == 'glide':
        scales = _original(stages,'cast','amethyst-inside-folding-scales')
        stages['cast'] = [scales,layer('wing-pressure-on-form-change',_wing(),'flutter','actor',
                                      offset=(0,.90,0),alpha=.43)]
        stages['impact'] = [layer('settling-amethyst-afterimage',_iris(),'shatter','unit',role='benefit')]
    elif k == 'cloud':
        ridge = Mesh('#87788F')
        for side in (-1,1):
            pts=[(side*(.16+.09*(i%3)),.035+.047*(i%2),-1+i/5) for i in range(11)]
            ridge.tube(pts,.017)
            ridge.line([(x,y+.02,z) for x,y,z in pts],.012,'#BD9DCF')
            for i in (2,5,8):
                x,y,z=pts[i]
                ridge.shard(x,y+.11,z,.06,.26,.028,'#AA93B1',rotation=(15,0,side*24))
        stages['cast'] = [_socket('amethyst-cleavage-at-claw',_crack(),'shatter',scale=(.34,.5,.34))]
        stages['field'] = [layer('floor-split-under-plasma-curtain',ridge,space='field'),
                           _original(stages,'field','v8-v7-dragon-rift-three-metre-plasma-curtain'),
                           _original(stages,'field','v8-v7-dragon-rift-continuous-white-magenta-floor')]
        stages['impact'] = [layer('rift-amethyst-fragments',ridge,'shatter','unit',scale=(.52,1,.36))]


AUTHORS = {'creeper': _creeper, 'drowned': _drowned, 'elder_guardian': _elder, 'ender_dragon': _dragon}


def _style(hero, socket, pattern, role, budget=24):
    attack, control, benefit = PALETTES[hero]
    return dict(socket=socket, pattern=pattern, role=role, attack=attack, control=control,
                benefit=benefit, budget=budget)


def _actual_contact(value, layers, ticks, particles=None):
    value['impactOnly'] = True
    value['stages'].update(windup=[], warning=[], cast=[], impact=layers)
    value['visual'].update(castTicks=1, impactTicks=ticks, fieldTailTicks=0, tailHold=.10,
                           particles=particles or {})


def _crystal_slivers():
    m = Mesh('#927A9C')
    for x, y, z, angle in ((-.085,.045,.025,24), (.032,.085,-.02,-18), (.105,-.04,.035,-36)):
        m.shard(x, y, z, .05, .18, .032, rotation=(12,0,angle))
        m.line([(x-.018,y+.065,z+.018), (x,y+.02,z+.020), (x+.016,y-.05,z+.016)],
               .012, '#C7A7D3', alpha=.84)
    return m


def _tide_surface():
    # Two low, continuous strands ebb across the actual four-second linked region.
    mesh = Mesh('#80B7B4','glass',.46)
    for j, side in enumerate((-1, 1)):
        points = [(-.76,.051,-.20*side),(-.53,.070,-.15*side),(-.30,.077,.06*side),
                  (.05,.054,.18*side),(.34,.065,.26*side),(.61,.049,.19*side),(.80,.046,.07*side)]
        mesh.tube(points,.018+j*.004)
        mesh.line(points[2:6],.009,'#A9D4C8',alpha=.73)
    mesh.shard(-.24,.061,.19,.036,.069,.05,'#72988E','solid',.8,(42,7,22))
    return mesh


def _auxiliary(skills, statuses):
    for key, size, ticks in (('fuse', .60, 7), ('anger_hurt', .84, 9)):
        value = skills['creeper'][key]
        # The server confirms a positive resource delta and the costume exposes the live wick as its core.
        material = _fuse()
        if key == 'anger_hurt':
            material.line([(.018,.05,0),(-.05,.14,.025),(-.10,.17,.052)],
                          .013,'#DBB376',alpha=.83)
        wick = _socket('live-wick-'+key, material, 'shatter', scale=(size,size,size), role='benefit')
        _actual_contact(value, [wick], ticks)
        value['visual']['groundFx'] = _style('creeper','core','ember','benefit')

    # shoal is a private, interval-driven terrain check. Its existing hidden record stays silent.
    tide = skills['drowned']['drowned_tide_v6']
    _actual_contact(tide, [layer('tidal-region-water-contact',_foam(),'shatter','unit',scale=(.44,.44,.44))], 9)
    tide['stages']['field'] = [layer('running-reef-water-filaments',_tide_surface(),'wave','field')]
    tide['visual'].update(fieldTailTicks=7, groundFx=_style('drowned','feet','current','benefit'),
                          particles={'field': {'type':'bubble_pop','count':1}})

    spines = skills['elder_guardian']['spines']
    shell = _original(spines['stages'],'cast','v8-v7-elder-spines-twelve-coral-spines')
    # A damage confirmation carries both the guardian (actor) and the attacker's contact point (unit).
    barb = Mesh('#A2896D').spike(0,.005,0,.23,.054,rotation=(28,0,-33))
    barb.line([(-.035,-.08,.03),(0,.005,.02),(.048,.12,0)],.017,'#DCB87C')
    _actual_contact(spines,[shell,layer('prism-barb-reaches-attacker',barb,'shatter','unit')],11,
                    {'impact': {'type':'bubble_pop','count':2}})
    spines['visual']['groundFx'] = _style('elder_guardian','body','hex','attack')

    # The static trait has no event; the change-of-form and ready buff carry all visible feedback.
    crystal = skills['ender_dragon']['crystal']
    crystal['stages'] = {}
    crystal['hidden'] = True
    crystal.pop('visual', None)
    follow = skills['ender_dragon']['crystal_followup']
    burst = layer('split-amethyst-at-confirmed-hit',_crystal_slivers(),'shatter','unit')
    _actual_contact(follow,[burst],11,{'impact': {'type':'dragon_breath','count':2}})
    follow['visual']['groundFx'] = _style('ender_dragon','body','fracture','attack')

    # Status attachments are separately leased: only a real 4s reserve or 3s mark is visible.
    if statuses is not None:
        ready = statuses['dragon_crystal_ready_v6']
        ready['stages']['field'] = [
            _original(ready['stages'],'field','reserved-dragon-crystal-fragments'),
            _original(ready['stages'],'field','amethyst-scale-backs'),
        ]
        ready['visual']['particles'] = {}
        mark = statuses['dragon_crack']
        mark['stages']['field'] = [layer('split-crystal-over-marked-target',_crystal_slivers(),
                                         'pulse','unit',billboard=True,scale=(1.4,1.4,1.4))]
        mark['visual']['particles'] = {}


def apply(scenes, catalog):
    skills = scenes.get('skills', scenes)
    for hero, profiles in PROFILES.items():
        for key, (socket, pattern, role) in profiles.items():
            rule = catalog['professions'][hero]['skills'][key]
            value = skills[hero][key]
            stages = value['stages']
            AUTHORS[hero](key, rule, stages)
            visual = value['visual']
            visual['groundFx'] = _style(hero, socket, pattern, role, 48 if rule['slot']==4 else 24)
            visual.update(castTicks=14 if rule['slot']==4 else 12,impactTicks=11,
                          fieldTailTicks=min(visual['fieldTailTicks'],10),tailHold=.12)
            # A real terrain cell or a following actor never leaves a second fake field behind.
            if key in {'reef','riptide','leap'}:
                visual['fieldTailTicks'] = 0
            for stage in list(visual['particles']):
                active = visual['fieldTailTicks'] if stage == 'residue' else stages[stage]
                if not active:
                    del visual['particles'][stage]
    _auxiliary(skills, scenes.get('statuses'))
