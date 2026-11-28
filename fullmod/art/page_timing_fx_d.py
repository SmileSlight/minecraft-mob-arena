"""Second roster page: rabbit, magma cube, mutant zombie and panda cast geometry."""

from math import cos, sin, tau

from v8_skill_scenes import build as build_v8
from vfx_scene_primitives import Mesh, STAGES, layer


IVORY, AMBER, BLOOD = '#F5E9D0', '#D6A05D', '#AA4A55'
LAVA, BASALT, ASH = '#EBA152', '#71615A', '#ACA198'
LOAM, SHALE, MOSS = '#A78864', '#756F69', '#A6BD89'
JADE, GOLD, BAMBOO = '#97CAA3', '#D8C28E', '#758652'


def ribbon(mesh, points, width, fringe, light):
    """Translucent outer edge and narrow luminous crest follow the same stroke."""
    mesh.line(points, width, fringe, 'glass', .20)
    mesh.line(points, width * .36, light, 'energy', .70)
    return mesh


def flake(mesh, x, y, z, length, width, color, rotation):
    return mesh.shard(x, y, z, width, length, width * .43, color, 'solid', .88, rotation)


def step(name, mesh, space='field', motion='still', **options):
    return layer(name, mesh, motion, space, **options)


def socket(name, mesh, motion='still', **options):
    return step(name, mesh, 'actor', motion, sourceSocket=True, **options)


def clefts(count, color, rim, inner=.14, outer=.91):
    mesh = Mesh()
    for i in range(count):
        a = i * tau / count
        radius = outer * (1 - .09 * (i % 3))
        points = [(r * cos(t), .043, r * sin(t)) for r, t in
                  ((inner, a), (radius * .55, a + .12), (radius * .73, a - .06), (radius, a + .05))]
        ribbon(mesh, points, .044, color, rim)
        x, y, z = points[-2]
        flake(mesh, x, y + .026, z, .20, .064, color, (63, 360 * i / count, 17))
    return mesh


def leaves(count, spread, color=JADE):
    mesh = Mesh()
    for i in range(count):
        a = i * 2.39996
        r = spread * (.44 + .09 * (i % 6))
        x, y, z = r * cos(a), .08 + .084 * (i % 4), r * sin(a)
        flake(mesh, x, y, z, .17, .056, BAMBOO, (43, 41 * i % 360, 32))
        mesh.line([(x, y, z), (x + .035, y + .076, z + .023)], .013, color, 'energy', .63)
    return mesh


def claws(pairs, bite=False):
    mesh = Mesh()
    for s in (-1, 1):
        for i in range(pairs):
            x = s * (.10 + i * .063)
            if bite:
                pts = [(x, .14, -.12), (x * 1.2, .19, .06), (x, .045, .26), (x * .46, -.073, .33)]
            else:
                pts = [(x * 1.7, -.10, -.20), (x * 1.4, .055, .04),
                       (x * .9, .089, .31), (x * .3, .063, .52)]
            ribbon(mesh, pts, .064, BLOOD, IVORY)
            mesh.spike(pts[1][0], pts[1][1], pts[1][2], .19 if bite else .15, .064,
                       '#C9B59A', 'solid', .92, (140 if bite else 65, 0, s * 14))
    return mesh


def rabbit():
    heel = Mesh()
    for s in (-1, 1):
        pts = [(s*.10, .04, .045), (s*.19, .07, .18), (s*.27, .19, .4), (s*.31, .13, .65)]
        ribbon(heel, pts, .080, '#AEC0BE', IVORY)
        flake(heel, s*.23, .12, .36, .13, .04, '#D6CBB9', (62, 0, s*20))
    tread = Mesh()
    for i in range(3):
        for s in (-1, 1):
            x = s*(.15+i*.074)
            ribbon(tread, [(x, .042, -.55+i*.26), (x+s*.03, .045, -.33+i*.26),
                           (x+s*.08, .047, -.14+i*.26)], .041, BLOOD, IVORY)
    execution = Mesh()
    for s in (-1, 1):
        pts = [(s*.08,.11,.1), (s*.22,.12,.41), (s*.39,.09,.73), (s*.48,.07,.84)]
        ribbon(execution, pts, .060, BLOOD, IVORY)
        execution.arc(.93, (93 if s < 0 else 58), (122 if s < 0 else 87),
                      y=.065, width=.023, color=IVORY, alpha=.65, segments=9)
        for i in (1,2):
            x,y,z=pts[i]
            flake(execution,x,y,z,.18,.047,'#B6A997',(64,s*24,12))
    return {
        'belly': dict(cast=[socket('rabbit-kill-soft-fur-and-restored-stride',heel,'rise',
                                  scale=(.62,.68,.65),role='benefit')],
                      impact=[step('rabbit-kill-healing-footfall',heel,'actor','rise',
                                   scale=(.54,.48,.54),role='benefit')]),
        'roll': dict(windup=[socket('rabbit-springing-claw-tips',claws(1),'recoil')],
                     cast=[socket('rabbit-forepaws-twin-slashes',claws(2),'recoil')],
                     field=[step('rabbit-paired-landing-rakes',tread)],
                     impact=[step('rabbit-fresh-claw-cuts',claws(2),'unit','shatter')]),
        'nap': dict(windup=[socket('rabbit-incisors-part',claws(1,True),'pulse',scale=(.72,.72,.72))],
                    cast=[socket('rabbit-incisors-close',claws(1,True),'recoil')],
                    impact=[step('rabbit-paired-bite-marks',claws(1,True),'unit','shatter',role='control')]),
        'sneeze': dict(cast=[socket('rabbit-backstep-hind-paw-scrape',heel,'recoil',role='benefit')],
                       impact=[step('rabbit-dust-on-own-landing',heel,'actor','shatter',
                                    scale=(.6,.45,.6),role='benefit')]),
        'grove': dict(windup=[socket('rabbit-crossed-claw-edges',claws(1),'pulse')],
                      cast=[socket('rabbit-crosscut-from-paws',claws(2),'recoil')],
                      field=[step('rabbit-ivory-execution-fan',execution)],
                      impact=[step('rabbit-split-white-execution-seam',claws(2),'unit','shatter',
                                   scale=(1.18,1.1,1.18))]),
    }


def seams():
    mesh = Mesh()
    for s in (-1,1):
        for i in range(3):
            y = -.20 + i*.18
            pts = [(s*.40,y,-.24), (s*.48,y+.031,0), (s*.42,y-.018,.19), (s*.30,y+.02,.29)]
            ribbon(mesh,pts,.077,'#DA6D39','#FFC779')
            flake(mesh,s*.45,y+.025,.03,.18,.052,BASALT,(54,s*15,27))
    return mesh


def vent_river():
    mesh = Mesh()
    for i in range(3):
        x = (i-1)*.38
        pts = [(x*.36,.09,0), (x+.08,.08,.22), (x-.09,.16,.52),
               (x+.06,.10,.78), (x*.66,.06,.99)]
        ribbon(mesh,pts,.12,'#BE603E','#F5BA66')
        for j in (1,3):
            a,y,z = pts[j]
            flake(mesh,a,y-.02,z,.18,.082,BASALT,(76,i*12,22))
    return mesh


def caldera(inner):
    mesh = Mesh()
    # All geometry stays outside the arena's safe central disc, even at the
    # inner side of a segment or the widest point of a crust fragment.
    for i in range(12):
        a=i*tau/12
        r=.88 if i%2 else .73
        flake(mesh,r*cos(a),.065,r*sin(a),.14,.075,BASALT,(62,i*27,14))
        mesh.arc(r,i*30+3,i*30+23,.053,.032,LAVA,'glass',.40,segments=6)
        mesh.arc(inner+.045,i*30+5,i*30+28,.047,.016,'#F2B666','energy',.64,segments=6)
    return mesh


def magma(rules):
    caldera_area=rules['caldera']['area']
    safe=caldera_area['innerRadius']/caldera_area['radius']
    vents=vent_river()
    spring = Mesh()
    for i in range(7):
        a=i*tau/7
        pts=[(.44*cos(a),.042,.44*sin(a)),(.66*cos(a+.08),.28,.66*sin(a+.08)),
             (.86*cos(a+.12),.12,.86*sin(a+.12))]
        ribbon(spring,pts,.066,LAVA,'#F2C27D')
        flake(spring,pts[1][0],.24,pts[1][2],.11,.044,BASALT,(40,i*39,12))
    return {
        'hearth': dict(cast=[socket('magma-landing-crust-closes',seams(),'pulse',role='benefit',
                                   scale=(.70,.56,.70))],
                      field=[step('magma-hearth-glowing-splashes',spring,scale=(.9,.63,.9))],
                      impact=[step('magma-hearth-contact-warm-slag',spring,'unit','shatter',
                                   scale=(.37,.38,.37))]),
        'splash': dict(windup=[socket('magma-compressed-plate-seams',seams(),'pulse')],
                       cast=[socket('magma-falling-plate-lips',seams(),'recoil')],
                       field=[step('magma-slam-pressure-faults',clefts(8,BASALT,LAVA))],
                       impact=[step('magma-local-basalt-spall',clefts(4,BASALT,AMBER),'unit','shatter')]),
        'spring': dict(windup=[socket('magma-separated-spring-laminae',seams(),'rise')],
                       cast=[socket('magma-spring-core-exhale',seams(),'recoil')],
                       field=[step('magma-landing-splash-crown',spring)],
                       impact=[step('magma-hearth-contact-cinders',clefts(3,BASALT,LAVA),'unit','shatter')]),
        'vent': dict(windup=[socket('magma-hot-mouth-plates',seams(),'pulse',scale=(.40,.38,.52))],
                     cast=[socket('magma-mouth-stream-ignition',vents,'recoil',scale=(.36,.7,.52))],
                     field=[step('magma-low-lava-braids',vents,forward=True)],
                     impact=[step('magma-tarred-cinders',clefts(4,BASALT,LAVA),'unit','shatter',role='control')]),
        'caldera': dict(cast=[socket('magma-caldera-seeder',seams(),'rise')],
                        field=[step('magma-caldera-broken-annular-crust',caldera(safe))],
                        impact=[step('magma-caldera-ember-spray',spring,'unit','shatter',scale=(.63,.8,.63))]),
    }


def knuckles():
    mesh=Mesh()
    for i in range(3):
        x=(i-1)*.098
        flake(mesh,x,.045,.15,.20,.080,LOAM,(58,0,24))
        ribbon(mesh,[(x,-.08,-.17),(x+.025,.013,.04),(x,.054,.20)],.043,SHALE,'#DDC9A4')
    return mesh


def boulder():
    mesh=Mesh()
    mesh.shard(0,0,0,.80,.72,.72,'#787669','solid',.96,(60,27,18))
    mesh.shard(-.099,.03,.03,.53,.66,.55,'#656760','solid',1,(32,-25,-22))
    mesh.shard(.13,.07,-.04,.50,.59,.62,'#898474','solid',.95,(21,33,38))
    ribbon(mesh,[(-.20,.15,.16),(-.12,.23,.13),(.02,.26,.14),(.15,.20,.11)],.030,LOAM,AMBER)
    return mesh


def mutant():
    sinews=Mesh()
    for s in (-1,1):
        pts=[(s*.2,-.25,-.07),(s*.37,-.05,.04),(s*.29,.13,.16),(s*.13,.28,.18)]
        ribbon(sinews,pts,.069,'#776875','#AB8AA0')
        flake(sinews,s*.28,.07,.14,.16,.051,'#9F978B',(34,12,s*15))
    healing=Mesh()
    for i in range(5):
        a=tau*i/5
        pts=[(.30*cos(a),-.20,.30*sin(a)),(.38*cos(a+.25),.04,.38*sin(a+.25)),
             (.23*cos(a+.34),.24,.23*sin(a+.34))]
        ribbon(healing,pts,.055,MOSS,'#D0D8AB')
    fall = step('mutant-deep-slate-descends-to-mark',boulder(),'unit','fall',
                offset=(0,.17,0),delay=.16,duration=.84)
    return {
        'frenzy': dict(cast=[socket('mutant-health-spend-tensed-fibres',sinews,'recoil',
                                   scale=(.82,.75,.82),role='benefit')],
                       impact=[step('mutant-self-frenzy-second-pulse',sinews,'actor','rise',
                                    offset=(0,1.18,0),scale=(.68,.72,.68),role='benefit')]),
        'lunge': dict(windup=[socket('mutant-knuckles-load',knuckles(),'pulse')],
                      cast=[socket('mutant-both-forearms-drive',knuckles(),'recoil')],
                      field=[step('mutant-bruiser-floor-clefts',clefts(7,SHALE,AMBER))],
                      impact=[step('mutant-blunt-contact-splinters',clefts(3,LOAM,IVORY),'unit','shatter')]),
        'rend': dict(windup=[socket('mutant-gripped-deepslate',boulder(),'recoil',duration=.37)],
                     warning=[fall],cast=[socket('mutant-open-grip-grit',knuckles(),'recoil',duration=.48)],
                     field=[step('mutant-boulder-crush-fractures',clefts(7,SHALE,AMBER))],
                     impact=[step('mutant-stun-stone-splinters',clefts(4,SHALE,'#CEB4DC'),'unit','shatter',role='control')]),
        'ironhide': dict(windup=[socket('mutant-contracting-fascia',sinews,'pulse',role='benefit')],
                         cast=[socket('mutant-finished-regeneration',healing,'rise',role='benefit')],
                         impact=[step('mutant-finished-healing-breath',healing,'actor','rise',role='benefit',
                                      offset=(0,1.12,0),scale=(.65,.7,.65))]),
        'carrion': dict(windup=[socket('mutant-jump-braced-calluses',knuckles(),'recoil')],
                        cast=[socket('mutant-rising-clods',knuckles(),'shatter')],
                        field=[step('mutant-single-landing-fissures',clefts(10,SHALE,AMBER))],
                        impact=[step('mutant-fear-violet-splinters',clefts(5,LOAM,'#BCA3CE'),'unit','shatter',role='control')]),
    }


def tai_chi():
    mesh=Mesh()
    mesh.arc(.69,-86,82,.052,.034,GOLD,'glass',.65,segments=18)
    mesh.arc(.69,94,262,.052,.034,JADE,'glass',.65,segments=18)
    for s in (-1,1):
        mesh.arc(.345,90 if s>0 else -90,270 if s>0 else 90,
                 width=.028,color=IVORY if s>0 else JADE,alpha=.68,segments=14,center=(0,.055,s*.345))
        mesh.shard(0,.050,s*.345,.110,.019,.087,'#BEBD99' if s>0 else BAMBOO,'solid',.86)
    return mesh


def panda_wake():
    mesh=Mesh()
    for s in (-1,1):
        pts=[(s*.21,.06,0),(s*.70,.07,.31),(s*.57,.065,.53),(s*.80,.05,.78),(s*.63,.05,.98)]
        ribbon(mesh,pts,.085,JADE,IVORY)
        for i in (1,3):
            x,y,z=pts[i]
            flake(mesh,x,y,z,.14,.041,BAMBOO,(68,s*23,15))
    return mesh


def breath():
    mesh=Mesh()
    for i in range(-2,3):
        x=i*.27
        pts=[(x*.03,.0,.02),(x*.30,.04,.26),(x*.57,.10,.54),(x,.02,.80)]
        ribbon(mesh,pts,.060,'#B2C7BB',IVORY)
        if i:
            flake(mesh,x*.72,.12,.63,.11,.037,BAMBOO,(75,i*7,14))
    return mesh


def panda(rules):
    old=build_v8('panda','grove',rules['grove'])
    veins=next(item for item in old['stages']['field'] if item.get('terrain')=='bamboo_block')
    veins.update(noTail=True,role='benefit')
    awake=tai_chi()
    return {
        'belly': dict(cast=[socket('panda-received-blow-bamboo-breath',leaves(2,.2),'flutter',
                                  scale=(.8,.9,.8),role='benefit')],
                      impact=[step('panda-inner-force-settles',leaves(2,.16),'actor','rise',
                                   offset=(0,.70,0),role='benefit')]),
        'tai_chi_strike': dict(cast=[socket('panda-empowered-palm-leaves',leaves(4,.23),'recoil')],
                               impact=[step('panda-confirmed-palm-pressure',awake,'unit','shatter',
                                            scale=(.5,.65,.5)),
                                       step('panda-palm-contact-bamboo-chaff',leaves(5,.45),'unit','shatter')]),
        'roll': dict(windup=[socket('panda-paw-gathers-bamboo',leaves(5,.38),'pulse')],
                     cast=[socket('panda-leading-shoulder-leaves',leaves(4,.42),'flutter')],
                     field=[step('panda-twin-rolling-fur-wakes',panda_wake(),'path',forward=True)],
                     impact=[step('panda-roll-bamboo-splinters',leaves(6,.55),'unit','shatter')]),
        'nap': dict(windup=[socket('panda-crouching-taiji',awake,'pulse',role='benefit')],
                    cast=[socket('panda-prone-palm-press',leaves(4,.40),'flutter',role='benefit')],
                    field=[step('panda-ground-taiji',awake,role='benefit'),
                           step('panda-jade-breath-through-leaves',leaves(6,.76),motion='wave',role='benefit')],
                    impact=[step('panda-soft-contact-flurry',leaves(4,.41),'unit','shatter',role='control')]),
        'sneeze': dict(windup=[socket('panda-leaf-lifts-at-nose',leaves(2,.13),'rise')],
                       cast=[socket('panda-muzzle-gust',breath(),'recoil',scale=(.48,.65,.65))],
                       field=[step('panda-leaves-in-expanding-sneeze',breath())],
                       impact=[step('panda-contact-leaf-and-gold',leaves(5,.46,GOLD),'unit','shatter',role='control')]),
        'grove': dict(windup=[socket('panda-ready-bamboo-slivers',leaves(3,.20),'rise')],
                      cast=[socket('panda-sows-bamboo-seeds',leaves(5,.34),'flutter')],
                      field=[veins,step('panda-interior-loose-bamboo-leaves',leaves(10,.90),'field','wave')],
                      impact=[step('panda-grove-jade-contact',leaves(5,.52),'unit','shatter')]),
    }


# Socket, semantic color role, ground treatment, cast/impact/residue particles.
# A missing hit accent is intentional for a retreat and an uninterrupted self-heal.
PROFILES={
    'killer_rabbit': (rabbit, ('#E3CCAB','#BD7894','#9FBAB2'), {
        'belly':('feet','benefit','current','spore',None,None),
        'roll':('claw','attack','fracture','cloud','crit','cloud'),
        'nap':('mouth','attack','weave','crit','crit',None),
        'sneeze':('feet','benefit','current','cloud',None,None),
        'grove':('claw','attack','fracture','crit','crit','ash')}),
    'magma_cube': (magma, ('#E6A05A','#BF8197','#AABA8B'), {
        'hearth':('feet','attack','ember','flame',None,'ash'),
        'splash':('core','attack','fracture','ash','flame','ash'),
        'spring':('core','attack','ember','flame','ash','ash'),
        'vent':('mouth','attack','current','flame','flame','ash'),
        'caldera':('core','attack','ember','ash','flame','ash')}),
    'mutant_zombie': (mutant, ('#D2AB7D','#BB98C4','#B8CE9D'), {
        'frenzy':('body','benefit','weave','spore',None,None),
        'lunge':('claw','attack','fracture','ash','crit','ash'),
        'rend':('claw','control','fracture','ash','crit','ash'),
        'ironhide':('core','benefit','weave','spore',None,None),
        'carrion':('feet','attack','fracture','cloud','ash','ash')}),
    'panda': (panda, ('#DBCFB2','#9FADCC','#A2C9A2'), {
        'belly':('body','benefit','weave','spore',None,None),
        'tai_chi_strike':('claw','attack','ripple','cloud','crit',None),
        'roll':('body','attack','current','cloud','crit','cloud'),
        'nap':('feet','benefit','weave','spore','spore','cloud'),
        'sneeze':('mouth','control','current','cloud','cloud','cloud'),
        'grove':('claw','attack','weave','spore','crit','spore')}),
}


def apply(scenes, catalog):
    """Keep the authoritative delay overlay. All new art owns only its cosmetic lifetime."""
    for hero,(author,palette,profiles) in PROFILES.items():
        rules=catalog['professions'][hero]['skills']
        entries=author(rules) if hero in ('panda','magma_cube') else author()
        for skill,stages in entries.items():
            value=scenes['skills'][hero][skill]
            old=value['stages']
            cue,role,pattern,cast_particle,impact_particle,residue=profiles[skill]
            next_stages={stage:stages.get(stage,[]) for stage in STAGES}
            if rules[skill].get('area',{}).get('delay',0):
                boundary=[item for item in old['warning'] if item.get('boundary')]
                next_stages['warning']=[*boundary,*next_stages['warning']]
            value['stages']=next_stages
            big=rules[skill]['slot']==4
            passive=rules[skill]['slot']==0
            particles={'cast':{'type':cast_particle,'count':1 if passive else 4 if big else 2}}
            if impact_particle:
                particles['impact']={'type':impact_particle,'count':6 if big else 3}
            if residue:
                particles['residue']={'type':residue,'count':3 if big else 2}
            visual=value.setdefault('visual',{})
            visual.update(layered=True,castTicks=6 if passive else 12 if big else 9,impactTicks=12 if big else 9,
                          fieldTailTicks=(11 if big else 8) if next_stages['field'] else 0,
                          tailHold=.06,particles=particles,
                          groundFx={'socket':cue,'attack':palette[0],'control':palette[1],
                                    'benefit':palette[2],'role':role,'pattern':pattern,'budget':48 if big else 24})
            value['features']=[f'{hero}.{skill} | '+', '.join(item['id'] for item in next_stages['cast']),
                               'Actor sockets, server footprint, confirmed contact and visual residue have separate leases.']
