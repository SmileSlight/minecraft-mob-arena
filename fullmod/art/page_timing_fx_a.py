"""First-page visual author for bees, blazes, cave spiders and charged creepers."""

import math

from page_timing_fx_a_silk import apply_cave_charged, apply_cave_charged_status
from vfx_scene_primitives import Mesh, layer


BEE = {'attack': '#CF994D', 'control': '#94A474', 'benefit': '#A6D397'}
BLAZE = {'attack': '#D5803E', 'control': '#8DBDCE', 'benefit': '#D5BC75'}


def _release(key, mesh, motion, role, **options):
    return layer(key, mesh, motion, 'actor', role=role, sourceSocket=True, **options)


def _basket(opened):
    """The bee's paired brushes and wet pollen pressed against the hind legs."""
    m = Mesh('#9F7950')
    for side in (-1, 1):
        x = side * (.115 if opened else .078)
        for j in range(3):
            base = (x, -.032 + .025*j, -.09)
            tip = (x + side*(.06 + .013*j), -.082 + .026*j, .064)
            m.tube([base, (x+side*.033, -.06+.018*j, -.024), tip], .012)
        m.sphere(.05, (x+side*.027, -.032, -.012), '#C29A47',
                 'solid', .98, segments=7, rings=3)
        m.line([(x, -.035, -.043), (x+side*.052, -.027, .005),
                (x+side*.071, -.042, .06)], .014, '#D6BD70', alpha=.88)
    return m


def _pollen_drift(count, *, wet=False):
    m = Mesh('#CEAE65', 'glass', .70)
    for i in range(count):
        a = i*2.399963 + .34
        r = .16+.67*((i*7+2)%13)/12
        x,z = r*math.sin(a),r*math.cos(a)
        h = .045+.14*(i%3)
        m.sphere(.026 if wet else .017, (x,h,z), '#DBC681' if i%3 else '#B6BF79',
                 'glass', .60, segments=6, rings=3)
        if i%2 == 0:
            m.line([(x-.065,z*.07+h+.028,z-.045),(x-.032,h+.026,z-.025),(x,h,z)],.009,
                   '#D3BB7D', alpha=.61)
    return m


def _nectar_filaments(spread):
    m = Mesh('#A6C588','energy',.68)
    for side in (-1,1):
        m.line([(side*.11,.045,-.05),(side*.23*spread,.15,.08),
                (side*.17*spread,.26,.16),(side*.06,.29,.20)], .017)
        m.sphere(.044, (side*.11,.05,-.045), '#AE9456','solid',.93,segments=6,rings=3)
        m.line([(side*.23*spread,.15,.08),(side*.17*spread,.26,.16)], .0065, '#D7CA9D')
    return m


def _landing():
    """A single wax lip has thickness; the seamless ground shader supplies the comb."""
    m = Mesh('#AD894D')
    for side in (-1,1):
        toe = [(side*.10,.043,.15),(side*.32,.07,.24),
               (side*.48,.066,.12),(side*.57,.038,-.08)]
        m.tube(toe,.015,'#C2A76B','solid',.93)
        m.line(toe,.029,'#CDB87E','energy',.62)
        m.line(toe[1:3],.009,'#D5CFA6','energy',.76)
    return m


def _bee(key, value):
    s, v = value['stages'], value['visual']
    socket, role, pattern = {'nectar': ('claw','benefit','current'),
                             'dust': ('claw','attack','hex'),
                             'wingbeat': ('wing','benefit','hex'),
                             'flower': ('claw','benefit','weave')}[key]
    v['groundFx'] = dict(BEE, socket=socket, role=role, pattern=pattern, budget=24)
    v.update(castTicks=10, impactTicks=9, fieldTailTicks=10 if s['field'] else 0, tailHold=.12)
    if key == 'nectar':
        s['cast'] = [_release('nectar-wicks-up-the-pollen-comb', _nectar_filaments(.94), 'rise', role)]
        s['impact'] = [layer('nectar-drop-splits-on-recipient', _nectar_filaments(.7), 'shatter','unit',role=role)]
    elif key == 'dust':
        s['windup'] = [_release('dust-brushes-compress', _basket(False), 'pulse', role)]
        s['cast'] = [_release('dust-brushes-flick-open', _basket(True), 'recoil', role)]
        s['field'] = [layer('dust-gold-anthers-and-wind-trails', _pollen_drift(13), 'flutter','field', role='attack'),
                      layer('dust-sap-lifts-after-the-first-flash', _nectar_filaments(1.4), 'rise','unit',
                            role='benefit', delay=.22, alpha=.78)]
        # HIT can be received from an enemy. Real healing is identified by its recipient receipt.
        s['impact'] = [layer('dust-contact-wax-pollen', _pollen_drift(5), 'shatter','unit',scale=(.49,.7,.49))]
    elif key == 'wingbeat':
        # Retain the reference's four iridescent wing membranes, with tapered streaks trailing behind.
        s['cast'] = [_release('wingbeat-wax-at-the-wing-hinge', _nectar_filaments(.69),'recoil',role),
                     *[i for i in s['cast'] if i['id'].startswith('v7-wingbeat-')]]
        s['field'] = [layer('wingbeat-wax-landing-ledges',_landing(),'grow','field',role='benefit')]
        s['impact'] = [layer('wingbeat-warm-wax-at-guard', _nectar_filaments(.75),'rise','unit',role=role)]
    else:
        s['windup'] = [_release('flower-gather-seeds',_basket(False),'grow',role)]
        s['cast'] = [_release('flower-lift-from-the-pollen-comb',_basket(True),'recoil',role)]
        # The stems/petals are the established red, yellow and blue meadow.
        flowers = s['field'][0]
        s['field'] = [flowers, layer('flower-gold-pollen-tips', _pollen_drift(12, wet=True),'wave','field',
                                     role='control', alpha=.82)]
        s['impact'] = [layer('flower-real-petal-contact',_pollen_drift(4,wet=True),'shatter','unit',
                             scale=(.46,.72,.46))]
    v['particles'] = {'cast': {'type':'wax','count':2}, 'impact':{'type':'spore','count':2}}
    if s['field']:
        v['particles'].update(field={'type':'spore','count':1}, residue={'type':'wax','count':1})


def _furnace_valve(opened):
    m = Mesh('#A88958')
    for i in range(4):
        a = math.pi*.5*i+.23
        c,t = math.cos(a),math.sin(a)
        near, far = (.115,.21) if opened else (.066,.15)
        path = [(far*c,far*t,-.15),(near*c,near*t,-.025),(near*c,near*t,.09)]
        m.tube(path, .022, '#927754')
        m.line(path[1:], .028, '#D28D44','energy',.81)
        m.line([(near*c*.89,near*t*.89,-.015),(near*c*.89,near*t*.89,.10)],
               .007,'#D7C999','energy',.81)
    return m


def _embers():
    m = Mesh('#97806C')
    for i in range(5):
        a = i*2.4+.3
        x,z=.19*math.sin(a),.14*math.cos(a)
        p=[(x,.031+i*.017,z),(x+.018,.075+i*.022,z-.028),(x-.026,.11+i*.025,z-.07)]
        m.shard(x,p[0][1],z,.035,.057,.030,rotation=(21,i*36,29))
        m.line(p,.010,'#D69B60','energy',.81)
    return m


def _vent():
    m = Mesh('#A3BFCA','glass',.45)
    for i in range(4):
        a = math.pi*.5*i+.38
        x,z=math.sin(a),math.cos(a)
        p=[(x*.09,.022,z*.09),(x*.38+z*.07,.13,z*.38-x*.07),
           (x*.70+z*.11,.19,z*.70-x*.11),(x*.92+z*.06,.11,z*.92-x*.06)]
        m.tube(p[:2],.018,'#A29277','solid',.84)
        m.line(p,.037,'#97BBC8','glass',.48)
        m.line(p[1:3],.014,'#BFCCD1','energy',.54)
    return m


def _flame_front(cone):
    """Ribbons form a thin hot interior, copper midtone and transparent outer flame."""
    m = Mesh('#C88648')
    for i,offset in enumerate((-.82,-.41,0,.41,.82) if cone else (-.53,.02,.49)):
        p=[]
        for j in range(8):
            t=j/7
            z=.045+.93*t if cone else -.97+1.91*t
            x=offset*t*math.sin(math.radians(36)) if cone else offset*(.3+.62*t)
            z*=math.cos(offset*math.radians(34)) if cone else 1
            p.append((x+.021*math.sin(t*11+i*1.7),.045+.045*math.sin(t*10+i)**2,z))
        m.line(p,.034 if cone else .048,'#C17B3F','energy',.72)
        m.line(p[1:6],.012,'#D5B384','energy',.85)
        m.line([(x+.025,y+.048,z) for x,y,z in p[3:]],.018,'#C18A60','glass',.43)
        x,y,z=p[-2]
        m.shard(x,y+.027,z,.029,.083,.033,'#AB7956','solid',.88,rotation=(28,i*19,11))
    return m


def _slim_rods(items):
    for item in items:
        for part in item['mesh']:
            if part['kind']=='box' and part['material']=='solid':
                part['color'] = '#856943'
                part['size'][0] *= .74
                part['size'][2] *= .74
            if part['material']=='glass':
                part['alpha'] = min(.50, part['alpha'])


def _blaze(key, value):
    s,v = value['stages'],value['visual']
    socket,role,pattern={'cage':('core','attack','ember'), 'salvo':('mouth','attack','ember'),
                         'updraft':('core','control','current'), 'stoke':('core','benefit','current'),
                         'furnace':('core','attack','ember')}[key]
    v['groundFx']=dict(BLAZE,socket=socket,role=role,pattern=pattern,budget=48 if key=='furnace' else 24)
    v.update(castTicks=11,impactTicks=9,fieldTailTicks=10 if s['field'] else 0,tailHold=.12)
    s['windup']=[_release(key+'-heating-bronze-lamellae',_furnace_valve(False),'grow',role)]
    s['impact']=[layer(key+'-fractured-glowing-furnace-scale',_embers(),'shatter','unit',role=role)]
    if key=='cage':
        # A self-burn vents heat only when the real overheat passive fires.
        s['cast']=[_release('cage-overpressure-valve-opens',_furnace_valve(True),'recoil',role),
                   _release('cage-luminous-scale-release',_embers(),'shatter',role)]
    elif key=='salvo':
        s['cast']=[_release('salvo-open-mouth-and-hot-nozzle',_furnace_valve(True),'recoil',role)]
        # All three intervals come from the skill's authoritative area below.
        s['field'] = [layer('salvo-fire-front-'+str(index), _flame_front(False), 'still','field',
                            delay=i['delay'],duration=i['duration'],role=role)
                      for index,i in enumerate(s['field']) if i['id'].startswith('v8-three-real-fire-pulses-')]
    elif key=='updraft':
        s['cast']=[_release('updraft-pressure-shutters',_furnace_valve(True),'recoil',role)]
        s['field']=[layer('updraft-cool-vapour-corkscrews',_vent(),'grow','field',role=role)]
        s['impact']=[layer('updraft-condensed-steam-splits',_vent(),'shatter','unit',scale=(.38,.6,.38),role=role)]
    elif key=='stoke':
        rods=[i for i in s['cast'] if i['id'].startswith('v7-blaze-rod-guard-')]
        _slim_rods(rods)
        s['cast']=[_release('stoke-brass-inner-latch',_furnace_valve(False),'recoil',role),*rods]
    else:
        s['cast']=[_release('furnace-hinged-core-opens',_furnace_valve(True),'recoil',role),
                   *[i for i in s['cast'] if i['id'].endswith('twelve-flared-vanes')]]
        s['field']=[layer('furnace-fanned-braids-of-fire',_flame_front(True),'flicker','field',role=role)]
    particle = 'cloud' if key=='updraft' else 'flame'
    v['particles']={'cast':{'type':particle,'count':2},'impact':{'type':particle,'count':2}}
    if s['field']:
        v['particles'].update(field={'type':particle,'count':1},residue={'type':'smoke','count':1})


def apply(output, catalog):
    for hero in ('bee','blaze','cave_spider','charged_creeper'):
        for key, value in output['skills'][hero].items():
            if value.get('hidden') or (hero,key)==('bee','sting'):
                continue
            rule=catalog['professions'][hero]['skills'][key]
            if hero=='bee':
                _bee(key,value)
            elif hero=='blaze':
                _blaze(key,value)
            else:
                apply_cave_charged(hero,key,rule,value)
    for key,value in output['statuses'].items():
        if key=='blaze_rods':
            _slim_rods(value['stages']['field'])
        else:
            apply_cave_charged_status(key,catalog['buffs'][key],value)
