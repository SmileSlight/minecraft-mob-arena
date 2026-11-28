"""Cave silk and charged carapace scenes. Called after the first-page base author."""
import math
from vfx_scene_primitives import Mesh, layer


_CAVE_FX = dict(attack='#76C56C', control='#AA87CB', benefit='#B6D596')
_CHARGED_FX = dict(attack='#76C7D0', control='#A195D7', benefit='#ACD5B8')


def _cfx_ground(palette, socket, role, pattern, ultimate=False):
    return dict(palette, socket=socket, role=role, pattern=pattern, budget=48 if ultimate else 24)


def _cfx_fangs(closed):
    m = Mesh('#61757B')
    spread = .10 if closed else .26
    for side in (-1, 1):
        root = (side*.20,.05,-.09)
        joint = (side*spread,.07,.15)
        tip = (side*spread*.47,-.11,.33 if closed else .20)
        m.tube([root,joint],.036,'#50636B').tube([joint,tip],.026,'#A0AD99')
        m.line([root,joint,tip],.016,'#7ACB6B','energy',.82)
        m.line([tip,(tip[0],-.16,tip[2]+.035)],.012,'#B9D899','energy',.82)
    return m


def _cfx_drop(size, burst=False):
    # The venom's meniscus and the torn silk pouch have different materials.
    m = Mesh('#78B36B','glass',.45)
    for side in (-1,1):
        m.tube([(side*.20*size,.56*size,0),(side*.65*size,.22*size,.16*size),
                (side*.49*size,-.36*size,.05*size),(0,-.57*size,0)],
               size*.075,'#A4BDA8','solid',.82)
    m.sphere(size*.48,(0,0,0),'#69A96D','glass',.46,segments=8,rings=4)
    m.line([(-.18*size,.32*size,.33*size),(-.27*size,.12*size,.38*size),
            (-.24*size,-.10*size,.41*size)],size*.067,'#B8D7A4','energy',.82)
    if burst:
        m.line([(0,-.09,0),(.10,.08,.05),(.16,.10,.09)],.017,'#86B876','energy',.64)
    return m


def _cfx_tarsi(boosted):
    m=Mesh('#90AD97')
    for side in (-1,1):
        for row in range(3 if boosted else 2):
            z=.33-.33*row
            pad=(side*(.65 if boosted else .49),.046,z-.18)
            mid=(side*.48,.13,z-.035)
            m.tube([(side*.29,.14,z+.065),mid,pad],.016,'#859A8E','solid',.80)
            if boosted:
                m.line([pad,(side*.74,.047,z-.40),(side*.69,.043,z-.72)],.023,'#9FCD8D','energy',.77)
                m.line([pad,(side*.72,.050,z-.41)],.009,'#D1D8AE','energy',.93)
            else:
                m.line([mid,pad,(pad[0],.045,z-.30)],.012,'#94BAA4','energy',.55)
    return m


def _cfx_silk_charge():
    # Twin spinneret spigots and their single converging filament.
    m=Mesh('#A2B7A3')
    for sign in (-1,1):
        m.tube([(sign*.14,.02,-.10),(sign*.16,-.06,-.19),(sign*.09,-.11,-.28)],.025)
        m.line([(sign*.09,-.11,-.28),(sign*.05,-.20,-.39),(0,-.23,-.49)],
               .014,'#93C38F','energy',.8)
    return m


def _cfx_stain(count, contact=False):
    m=Mesh('#7F9E88','solid',.64)
    for i in range(count):
        a=i*math.tau/count+.19*math.sin(i*2.1)
        x,z=math.sin(a),math.cos(a)
        reach=.60+.22*math.sin(i*2.3+.4)
        p=[(x*.09,.043,z*.09),(x*.36+z*.065,.048,z*.36-x*.065),
           (x*reach,.04,z*reach)]
        m.line(p,.011,'#839E8B','solid',.82)
        m.line(p[1:],.017,'#92CB79','energy',.73)
        if i%2==0:
            m.shard(x*reach,.068,z*reach,.042,.073,.037,'#A3C784','glass',.78)
    if contact:
        for x in (-.10,.10):
            m.line([(x,.22,.01),(x*.67,.08,.04)],.024,'#C0D7A0','energy',.90)
    return m


def _cfx_fuse(charged):
    m=Mesh('#73868C')
    for side in (-1,1):
        tip=(side*.13,.12,.12)
        p=[(side*.28,-.21,-.11),(side*.31,-.01,-.01),(side*.19,.025,.065),tip]
        m.tube(p[:2],.032,'#667779','solid',.90)
        m.line(p,.027,'#6EAEC1','energy',.76)
        m.line([p[2],tip,(side*.025,.18,.18)],.010,'#CCD7D8','energy',.92)
    if charged:
        m.line([(-.19,.025,.065),(-.06,.14,.11),(.02,.10,.12),(.19,.025,.065)],
               .019,'#A4CECF','energy',.78)
    return m


def _cfx_arc(m, points, width=.026, core=True):
    m.line(points,width,'#69B4C7','energy',.71)
    if core:
        m.line(points,width*.34,'#C6D6D8','energy',.94)


def _cfx_radial():
    # Six irregular streamers trace the source's blast; no speculative chain to nearby entities.
    m=Mesh('#8CA8A8')
    for i in range(6):
        a=i*math.tau/6+.10*math.sin(i*1.7)
        x,z=math.sin(a),math.cos(a)
        p=[(x*.08,.23,z*.08),(x*.31,.15,z*.31),(x*.39+z*.13,.10,z*.39-x*.13),
           (x*.67-z*.06,.063,z*.67+x*.06),(x*.96,.049,z*.96)]
        _cfx_arc(m,p,.027)
        m.line([p[2],(x*.47+z*.23,.080,z*.47-x*.23),(x*.59+z*.23,.045,z*.59-x*.23)],
               .012,'#93BECA','energy',.65)
        if i%2==0:
            m.shard(x*.65,.077,z*.65,.065,.12,.047,'#718183','solid',.89,rotation=(12,i*43,17))
    return m


def _cfx_lane():
    # Z=-1..+1 is the real, forward 4.5 block line sample; only small local bends in X.
    m=Mesh('#A3CACD')
    main=[(-.02,.13,-.99),(.13,.12,-.70),(-.10,.15,-.39),(.19,.12,-.16),
          (-.12,.10,.18),(.11,.08,.43),(-.08,.066,.73),(0,.049,.99)]
    _cfx_arc(m,main,.034)
    for i,side in ((1,-1),(3,1),(5,-1)):
        x,y,z=main[i]
        m.line([main[i],(x+.31*side,y-.03,z+.12),(x+.40*side,.045,z+.26)],
               .016,'#77B5C6','energy',.70)
        m.shard(x+.40*side,.070,z+.24,.058,.092,.034,'#879B9E','solid',.81)
    return m


def _cfx_vent():
    # Opposed cheek-height pressure vents lift from the shell; healing green marks the defensive release.
    m=Mesh('#768187')
    for sign in (-1,1):
        seam=[(sign*.15,-.19,.09),(sign*.28,-.03,.02),(sign*.30,.12,-.05)]
        m.tube(seam,.033,'#758189','solid',.94)
        m.line(seam,.018,'#B4CFBA','energy',.82)
        m.line([seam[-1],(sign*.41,.19,-.13),(sign*.48,.24,-.28)],.035,'#A2C9BD','glass',.53)
        m.line([seam[-1],(sign*.39,.21,-.18),(sign*.39,.27,-.37)],.011,'#D0D3BF','energy',.69)
    return m


def _cfx_cross(active):
    # The renderer rotates BOTH axes with the authoritative diagonal-cross heading.
    # Write the four arms in fitted local X/Z; hand-rotating the mesh would create a plus in world space.
    m=Mesh('#82999F')
    for x,z in ((1,0),(-1,0),(0,1),(0,-1)):
        def point(along, across, y):
            return (x*along+z*across,y,z*along-x*across)
        path=[point(.025,0,.057),point(.28,.036,.053),point(.49,-.047,.08),
              point(.61,.059,.052),point(.79,-.025,.058),point(.99,0,.046)]
        if active:
            _cfx_arc(m,path,.026)
            m.line([path[2],point(.58,-.11,.10),point(.65,-.13,.046)],
                   .015,'#A0BFC9','energy',.68)
            m.shard(*point(.77,0,.095),.038,.16,.04,'#779199','solid',.86)
        else:
            m.line(path,.011,'#80ACB6','rune',.41)
            m.line(path[-2:],.015,'#AFCBCC','energy',.55)
    return m


def _cfx_contact(role_color):
    m=Mesh('#94A79D','glass',.53)
    for x,y,z in ((-.083,.035,.02),(.057,.077,-.031),(.024,.11,.058)):
        m.shard(x,y,z,.031,.065,.026)
        m.line([(x*.72,y*.69,z*.77),(x,y,z)],.009,role_color,'energy',.65)
    return m


def apply_cave_charged(hero, skill, rule, value):
    if hero not in ('cave_spider','charged_creeper') or value.get('hidden'):
        return
    s=value['stages']
    visual=value.setdefault('visual',{})
    active=rule.get('slot',0)>0
    if active:
        ultimate=rule['slot']==4
        visual.update(castTicks=10 if ultimate else 7, impactTicks=11 if ultimate else 8, tailHold=.07)
        if visual.get('fieldTailTicks',0)>0:
            visual['fieldTailTicks']=11 if ultimate else 8
    if hero=='cave_spider':
        palette=_CAVE_FX
        role='benefit' if skill=='burrow' else 'control' if skill=='sac' else 'attack'
        socket={'burrow':'feet','sac':'tail','mine':'tail'}.get(skill,'mouth')
        visual['groundFx']=_cfx_ground(palette,socket,role,'weave',skill=='mine')
        if skill in ('pinch','poison'):
            if skill=='pinch':
                s['windup']=[layer('cave-open-chelicerae',_cfx_fangs(False),'grow','actor',sourceSocket=True)]
                s['field']=[layer('cave-fanged-venom-rills',_cfx_stain(5),'still','field')]
            s['cast']=[layer('cave-paired-fang-snap',_cfx_fangs(True),'recoil','actor',sourceSocket=True,
                             scale=(.68,.68,.68) if skill=='poison' else (1,1,1))]
            s['impact']=[layer('cave-paired-puncture-and-venom',_cfx_stain(3,True),'shatter','unit',
                               scale=(.43,.74,.43))]
        elif skill=='burrow':
            s['cast']=[layer('cave-normal-stride-footfall',_cfx_tarsi(False),'recoil','actor',
                             role='benefit',whenBuff='cave_spider_web_stride_v9',minStacks=0,maxStacks=0),
                       layer('cave-live-net-stride-footfall',_cfx_tarsi(True),'recoil','actor',
                             role='benefit',whenBuff='cave_spider_web_stride_v9')]
            s['impact']=[layer('cave-confirmed-stride-foot-contact',_cfx_contact('#ACCF94'),'shatter','unit',role='benefit')]
        elif skill=='sac':
            s['cast']=[layer('cave-spinneret-venom-capsule',_cfx_drop(.30),'recoil','actor',sourceSocket=True)]
            s['warning']=[v for v in s['warning'] if v.get('boundary')]
            s['warning'].append(layer('cave-falling-silk-capsule',_cfx_drop(.38),'fall','unit'))
            s['field']=[layer('cave-ruptured-tied-silk-ground',_cfx_stain(7),'still','field')]
            s['impact']=[layer('cave-ruptured-drop-on-contact',_cfx_drop(.21,True),'shatter','unit')]
        elif skill=='mine':
            s['windup']=[layer('cave-spinnerets-draw-silk',_cfx_silk_charge(),'grow','actor',sourceSocket=True)]
            s['cast']=[layer('cave-spinnerets-release-warp',_cfx_silk_charge(),'recoil','actor',sourceSocket=True)]
            # The reviewed asymmetric orb has its own authoritative advancing cell/height clip.
            # Neighbouring wet filaments brighten in succession as the presented web advances.
            for web in s['field']:
                if web.get('terrain')=='cave_web' and web.get('webSurface'):
                    wet=[p for p in web['mesh'] if p['kind']=='line' and p['material']=='energy']
                    for i,part in enumerate(wet):
                        part['width']=.0065 + .0008*(i%3)
                        part['color']=('#A6C98C','#8FC97C','#B1D39B')[i%3]
            s['impact']=[layer('cave-pulse-venom-beads',_cfx_drop(.22,True),'shatter','unit')]
            blind=Mesh('#A88ABC','energy',.67)
            for side in (-1,1):
                blind.line([(side*.17,.09,0),(side*.08,.054,.018),(0,.057,.025)],.016)
            s['impact'].append(layer('cave-four-stack-blinding-silk',blind,'recoil','unit',role='control',
                                     whenBuff='poison',minStacks=4,subject='target',delay=.14))
        return
    role='benefit' if skill=='defuse' else 'attack'
    socket='feet' if skill=='overload' else 'core'
    visual['groundFx']=_cfx_ground(_CHARGED_FX,socket,role,'fracture' if skill=='overload' else 'current',skill=='overload')
    if skill=='spark':
        s['windup']=[layer('charged-capacitor-building',_cfx_fuse(True),'pulse','actor',sourceSocket=True)]
        s['cast']=[layer('charged-capacitor-breakdown',_cfx_fuse(True),'shatter','actor',sourceSocket=True)]
        s['field']=[layer('charged-ground-branch-corona',_cfx_radial(),space='field')]
    elif skill=='leap':
        s['cast']=[layer('charged-piercer-source-ferrule',_cfx_fuse(False),'recoil','actor',sourceSocket=True)]
        s['field']=[layer('charged-stepped-lance-channel',_cfx_lane(),space='field')]
    elif skill=='defuse':
        s['windup']=[layer('charged-open-pressure-valves',_cfx_vent(),'grow','actor',sourceSocket=True,role='benefit')]
        s['cast']=[layer('charged-soft-green-pressure-exhaust',_cfx_vent(),'rise','actor',sourceSocket=True,role='benefit')]
        s['impact']=[layer('charged-confirmed-pressure-motes',_cfx_contact('#B9D1B3'),'shatter','unit',role='benefit')]
    elif skill=='overload':
        s['windup']=[layer('charged-four-ground-contacts',_cfx_fuse(True),'grow','actor',sourceSocket=True)]
        s['cast']=[layer('charged-grounding-electrodes',_cfx_fuse(False),'recoil','actor',sourceSocket=True)]
        s['warning']=[v for v in s['warning'] if v.get('boundary')]
        s['warning'].append(layer('charged-four-awakening-conductors',_cfx_cross(False),space='field'))
        s['warning'].append(layer('charged-four-contact-focus',_cfx_cross(True),space='field',
                                  delay=.90,alpha=.62))
        s['warning'].append(layer('charged-live-fuse-at-junction',_cfx_fuse(True),'pulse','actor',role='control',
                                  whenBuff='charged_fuse_060',sourceSocket=True,delay=.75))
        s['field']=[layer('charged-cross-white-hot-tracks',_cfx_cross(True),space='field')]
        # Keep the strike height in metres; the cross only scales the four ground arms.
        bolt=Mesh('#D2D8D6','energy')
        _cfx_arc(bolt,[(.10,2.10,.06),(-.12,1.40,.13),(.13,1.01,-.03),(-.045,.58,.035),(0,.06,0)],.052)
        s['field'].append(layer('charged-sky-arc-to-junction',bolt,space='unit',noTail=True))
    elif skill in ('fuse','anger_hurt'):
        s['cast']=[layer('charged-shell-rage-conductor',_cfx_fuse(False),'pulse','actor',sourceSocket=True)]
        s['impact']=[layer('charged-confirmed-rage-motes',_cfx_contact('#9BBFCC'),'shatter','unit')]
    if skill in ('spark','leap','overload','anger_hit'):
        strike=Mesh('#8CBEC8')
        _cfx_arc(strike,[(.07,.66,.13),(-.12,.45,.09),(.04,.34,.16),(-.04,.11,.07),(0,0,0)],.029)
        strike.shard(.025,.053,0,.065,.10,.059,'#ABB9BC','solid',.81)
        s['impact']=[layer('charged-confirmed-contact-split',strike,'shatter','unit')]


def apply_cave_charged_status(key, rule, value):
    s=value.get('stages',{})
    if 'field' not in s:
        return
    if key in ('cave_spider_stride_v9','cave_spider_web_stride_v9'):
        boosted=key.endswith('_web_stride_v9')
        gate={} if boosted else dict(whenBuff='cave_spider_web_stride_v9',minStacks=0,maxStacks=0)
        s['field']=[layer('cave-web-tarsal-trails' if boosted else 'cave-quiet-padded-stride',_cfx_tarsi(boosted),
                          'still','actor',role='benefit',**gate)]
    elif key=='charged_fuse_060':
        # Charged high-pressure state is a real lease independent of E's protection.
        s['field']=[layer('charged-high-pressure-split-fuse',_cfx_fuse(True),'pulse','actor',offset=(0,1.03,.18))]
    elif key=='charged_static_v6':
        m=Mesh('#81BAC4')
        _cfx_arc(m,[(-.105,-.105,.023),(-.025,-.009,.042),(-.05,.028,.02),(.085,.125,.032)],.022)
        s['field']=[layer('charged-grounded-recipient-static',m,'pulse','unit',role='control')]
