"""Design 9 material scenes, authored independently of gameplay leases.

Regions/objects choose the real footprint and flight.  This overlay never
replays a path, invents a summon, or turns a one-tick hit into lasting damage.
Small release fragments accompany the action; substantial world materials
belong to the actual region and have a bounded cosmetic terminal hold/fade.
"""

from copy import deepcopy
import math

import v8_skill_scenes as v8
import v9_page_one_a
import v9_page_one_b
from vfx_scene_primitives import Mesh, STAGES, layer, scene


SKILLS = dict(v8.SKILLS)
SKILLS.pop('chicken_jockey')  # Retired selection keeps saved progress outside the active catalog.
SKILLS['skeleton'] = frozenset((v8.SKILLS['skeleton'] - {'return_shot_v8'}) | {'skeleton_counter_v9'})
SKILLS['slime'] = frozenset(v8.SKILLS['slime'] | {'quiver_fragment'})
HEROES = frozenset(SKILLS)
WEB = {'spider': ('#84363D', '#D69A98'),
       'spider_jockey': ('#695079', '#C6A1D5'),
       'cave_spider': ('#34573A', '#83AA7D')}

# Exact public-review mapping.  These are source routes, not runtime/GPU claims.
FEEDBACK_MAP = {
    'dragon-grounded-skeleton-R': ('ender_dragon.landed_jaws', 'ender_dragon.seam', 'skeleton.palisade'),
    'zombified-QW': ('zombified_piglin.sword', 'zombified_piglin.rally'),
    'zombie-QWR': ('zombie.lunge', 'zombie.rend', 'zombie.carrion'),
    'wither-skeleton-QWER': ('wither_skeleton.edge', 'wither_skeleton.sidestep', 'wither_skeleton.scabbard', 'wither_skeleton.sentence'),
    'silverfish-QWER': ('silverfish.gnaw', 'silverfish.sidetrack', 'silverfish.masonry', 'silverfish.fault'),
    'stray-QWER': ('stray.fletch', 'stray.iceblind', 'stray.snowshoe', 'stray.thaw'),
    'spider-jockey-web': ('spider_jockey.shaft', 'spider_jockey.shove', 'spider_jockey.draw', 'spider_jockey.palisade'),
    'spider-QWER': ('spider.pounce', 'spider.spool', 'spider.molt', 'spider.snare'),
    'horse-ravager-QWE': ('skeleton_horse_rider.edge', 'skeleton_horse_rider.scabbard', 'skeleton_horse_rider.sidestep', 'ravager.uppercut', 'ravager.poppy', 'ravager.repair'),
    'brute-QWER-piglin-WER': ('piglin_brute.axe', 'piglin_brute.stamp', 'piglin_brute.stride', 'piglin_brute.fervor', 'piglin.barter', 'piglin.warrant', 'piglin.payout'),
    'phantom-QWE-panda-E': ('phantom.climb', 'phantom.bank', 'phantom.dive', 'panda.sneeze'),
    'magma-QWER': ('magma_cube.splash', 'magma_cube.spring', 'magma_cube.vent', 'magma_cube.caldera'),
    'rabbit-R': ('killer_rabbit.grove',),
    'golem-QWER': ('iron_golem.uppercut', 'iron_golem.poppy', 'iron_golem.repair', 'iron_golem.watch'),
    'guardian-WER': ('guardian.flick', 'guardian.scale', 'guardian.prism'),
    'ghast-bee-QWER': ('ghast.tear', 'ghast.feint', 'ghast.updraft', 'ghast.salvo', 'bee.dust', 'bee.wingbeat', 'bee.flower', 'bee.sting'),
    'enderman-QE': ('enderman.ambush', 'enderman.afterimage', 'enderman.return_image'),
    'elder-QWER': ('elder_guardian.ray', 'elder_guardian.reef', 'elder_guardian.warding_tide', 'elder_guardian.sanctum'),
    'blaze-QWER': ('blaze.salvo', 'blaze.updraft', 'blaze.stoke', 'blaze.furnace'),
    'drowned-R': ('drowned.surge',),
    'cave-QWE': ('cave_spider.pinch', 'cave_spider.burrow', 'cave_spider.sac', 'cave_spider.mine'),
    'creeper-QWER': ('creeper.spark', 'creeper.leap', 'creeper.defuse', 'creeper.overload'),
    'charged-QWER-static': ('charged_creeper.spark', 'charged_creeper.leap', 'charged_creeper.defuse', 'charged_creeper.overload', 'charged_creeper.anger_hit'),
    'wither-E-warden-E': ('wither.ward', 'warden.pursue'),
    'slime-real-landings': ('slime.bank_shot', 'slime.body_slam', 'slime.springboard', 'slime.quiver'),
    'mutant-real-selected-slams': ('mutant_zombie.carrion',),
}


def _points(rule, count=18, *, inset=.9):
    """Material sites inside the actual normalized footprint, never a new radius."""
    area = rule.get('area', {})
    shape = area.get('shape', 'sphere')
    for i in range(count):
        a = i * 2.399963
        r = inset * (.34 + .66 * ((i * 7) % 17) / 16)
        if shape in {'line', 'box', 'ellipse', 'line_fan'}:
            z = -.92 + 1.84 * i / max(1, count - 1)
            x = math.sin(i * 2.1) * .82
            if shape == 'ellipse': x *= math.sqrt(max(0, 1 - z*z))
        elif shape == 'cross':
            x, z = (math.sin(a)*r, math.cos(a)*r)
            if i % 2: x *= .13
            else: z *= .13
        elif shape == 'cone':
            half = math.radians(area.get('angle', 80) / 2) * .9
            a = -half + 2*half*(i % 7)/6
            x, z = math.sin(a)*r, math.cos(a)*r
        else:
            if shape == 'ring':
                r = max(r, min(.93, area.get('innerRadius', 0) / max(.01, area.get('radius', 1)) + .08))
            x, z = math.sin(a)*r, math.cos(a)*r
        yield x, z


def _chips(color, count=10, *, metal=False):
    m = Mesh(color)
    for i in range(count):
        a = i*2.399963; r = .12 + .045*(i % 4)
        m.shard(math.sin(a)*r, .08+(i % 3)*.06, math.cos(a)*r,
                .06, .13+(i % 2)*.1, .045, rotation=(i*23, i*47, i*17))
        if metal and i % 3 == 0:
            m.box(math.sin(a)*r, .1, math.cos(a)*r, .025, .05, .1, '#D0C7AF')
    return m


def _bone():
    m = Mesh('#D5D1BC').box(0, 0, 0, .09, .095, .65)
    for sign in (-1, 1):
        m.box(sign*.1, 0, -.25, .24, .1, .12, rotation=(0, sign*32, 0))
        m.box(sign*.11, 0, .25, .26, .1, .13, rotation=(0, -sign*28, 0))
        m.box(sign*.135, .01, .34, .1, .12, .095, '#EEE9D4')
    m.box(0, -.035, 0, .046, .025, .47, '#928C78')
    return m


def _stakes(rule):
    m = Mesh('#CBC5AF')
    # Physical ivory pillars, a taller central bone, and a genuine walkable gap.
    for i in range(18):
        a = math.tau*i/18; x,z = math.sin(a)*.87, math.cos(a)*.87
        h = 1.25 + .32*(i % 3)
        m.box(x, .06, z, .12, .12, .12, '#4C483F')
        m.box(x, h*.45, z, .072, h*.9, .075)
        m.box(x, h*.3, z, .1, .13, .1, '#A39A84')
        m.box(x, h*.74, z, .105, .11, .1, '#E7E0C8')
        m.spike(x, h, z, .42, .075, '#E7E1CC', rotation=(8*math.sin(a),0,-8*math.cos(a)))
        m.box(x+.024, h*.42, z+.043, .014, h*.65, .01, '#F0EBD9')
    if rule.get('area', {}).get('centerRadius', 0) > 0:
        m.box(0, .12, 0, .22, .24, .22, '#4C483F')
        m.box(0, 1.05, 0, .13, 1.9, .14)
        for y in (.4, 1.35, 1.75): m.box(0, y, 0, .18, .15, .18, '#E9E0C5')
        m.spike(0, 2.2, 0, .55, .14, '#F0E7CF')
    return m


def _fractures(rule, color='#777D78', *, metal=False, ember=False):
    m = Mesh(color)
    for i,(x,z) in enumerate(_points(rule, 21)):
        h = .09 + .055*(i % 4)
        m.box(x, h*.35, z, .17, h, .13, rotation=(0, i*31, -12+i%4*8))
        m.shard(x+.03, h+.05, z, .08, .22+(i%3)*.07, .07,
                '#B5B7A8' if metal else '#9FA293', rotation=(12, (i*41)%360, 22))
        m.tube([(x-.07,.018,z-.04),(x,.024,z),(x+.12,.018,z+.08)], .012,
               '#D4B16A' if ember else '#373A36', 'energy' if ember else 'solid', .8)
    return m


def _blades(rule, color='#9C9588', *, ivory=False):
    m = Mesh(color)
    for i,(x,z) in enumerate(_points(rule, 13)):
        m.shard(x, .18+(i%3)*.08, z, .055, .34+(i%2)*.16, .045,
                '#DAD6C3' if ivory else color, rotation=(30, i*37, 65))
        m.box(x+.02, .08, z, .045, .08, .12, '#645C4E')
    return m


def _jaws(rule):
    m = Mesh('#5E4D68')
    # A paired physical fang rake follows the real forward bite cone.
    for i in range(9):
        a = math.radians(-34+i*8.5); r = .65+.028*(i%2)
        x,z = math.sin(a)*r, math.cos(a)*r
        m.spike(x, .42, z, .52, .09, '#CBC4B3', rotation=(165,0,-math.degrees(a)*.4))
        m.spike(x, .07, z, .24, .075, '#AFA494', rotation=(-12,0,math.degrees(a)*.4))
        m.box(x,.3,z,.11,.09,.07,'#302A36',rotation=(0,-math.degrees(a),0))
    return m


def _ice(rule, *, blizzard=False):
    m = Mesh('#6D9DB2', 'glass', .8)
    for i,(x,z) in enumerate(_points(rule, 22 if blizzard else 17)):
        h = .16+(i%4)*.12
        m.shard(x, h*.4, z, .09 if not blizzard else .045, h, .07,
                '#A8D7E4', alpha=.8, rotation=(i%3*17,i*29, i%2*24-12))
        m.tube([(x-.035,.04,z),(x,.13,z+.02),(x+.045,.06,z+.045)], .008, '#D7EDF1', 'solid', .85)
        if blizzard:
            m.shard(x, .4+(i%3)*.18, z, .025, .12, .045, '#D8EAF1', 'solid', .8, (45,i*17,60))
    return m


def _silk(hero, rule, *, projectile=False):
    dark, light = WEB[hero]
    m = Mesh(dark)
    area = rule.get('area', {})
    strip = area.get('shape') in {'line', 'box'}
    if projectile:
        for i in range(7):
            a=math.tau*i/7
            m.tube([(0,.0,-.23),(math.sin(a)*.16,.06+math.cos(a)*.13,0),
                    (math.sin(a)*.09,.03+math.cos(a)*.07,.23)], .013, light)
        return m
    if strip:
        # Tensioned longitudinal strands and stacked sagging cross-webs.
        for x in (-.88,-.43,0,.43,.88):
            m.tube([(x,.035,-1),(x+.035,.065,-.4),(x-.025,.04,.3),(x,.035,1)], .009, light)
        for j in range(6):
            z=-.96+j*.38
            for y in (.035,.28,.52):
                m.tube([(-.9,y+.04,z),(0,y-.025,z+.14),(.9,y+.04,z)], .01)
            m.tube([(-.85,.04,z),(-.3,.33,z+.08),(0,.52,z),(.35,.3,z+.08),(.85,.04,z)], .009, light)
    else:
        spokes=14
        for i in range(spokes):
            a=math.tau*i/spokes; x,z=math.sin(a),math.cos(a)
            m.tube([(x*.05,.055,z*.05),(x*.44,.035,z*.44),(x*.92,.06,z*.92)], .009, light)
        for j,r in enumerate((.2,.38,.58,.77,.92)):
            # Curved, sagging fibres, not a flat glowing annulus.
            pts=[]
            for k in range(spokes*2+1):
                a=math.tau*k/(spokes*2); rr=r*(1-.06*(k%2))
                pts.append((math.sin(a)*rr,.045+.023*(k%2),math.cos(a)*rr))
            m.tube(pts,.009 if j%2 else .007,dark if j%2 else light)
        for i in range(5):
            a=i*2.3999; r=.3+.11*(i%3)
            m.box(math.sin(a)*r,.073,math.cos(a)*r,.028,.04,.028,light)
    return m


def _water(rule, *, prism=False):
    m=Mesh('#78B8B8','glass',.56)
    for i,(x,z) in enumerate(_points(rule,18)):
        m.shard(x,.14+(i%3)*.08,z,.07,.34+(i%3)*.11,.07,'#91D3D2',rotation=(35,i*29,22))
        m.tube([(x-.08,.045,z-.04),(x,.1,z),(x+.09,.06,z+.07)],.014,'#BDDAD7','solid',.65)
        if prism and i%3==0:m.box(x,.16,z,.13,.22,.13,'#547A76','solid')
    return m


def _fire(rule, *, powder=False, electric=False):
    m=Mesh('#4C4439' if powder else '#493B35')
    for i,(x,z) in enumerate(_points(rule,21)):
        m.box(x,.035,z,.07,.065,.09,'#2D2E2A' if powder else '#6B4C3C',rotation=(i*17,i*31,0))
        m.shard(x,.13+(i%3)*.07,z,.035,.22+(i%4)*.09,.04,
                '#B6E0E7' if electric else '#DCA05F','energy',.8,rotation=(i%3*12,i*23,19))
        if i%3==0:m.box(x+.035,.08,z+.03,.045,.035,.065,'#C1BBA8' if powder else '#BA6B32')
    return m


def _lightning(rule, *, local=False):
    m=Mesh('#77B5C6','energy',.72)
    for i,(x,z) in enumerate(_points(rule,9)):
        pts=[(x*.12,.1,z*.12),(x*.36+.055,.18,z*.32),(x*.56-.035,.09,z*.6),(x,.12,z)]
        m.tube(pts,.018,'#68A5BB','energy',.6)
        m.tube(pts,.006,'#E4ECE7','solid',.95)
    if local: m.extend(_chips('#596269',5))
    return m


def _flowers(rule, *, bamboo=False):
    m=Mesh('#7E9466')
    for i,(x,z) in enumerate(_points(rule,15)):
        h=.15+(i%3)*.1
        m.tube([(x,0,z),(x+.015,h,z)],.015,'#5D7955')
        for sign in (-1,1):
            m.shard(x+sign*.035,h*.6,z,.035,.13,.025,'#A4AE75',rotation=(0,i*19,sign*50))
        if not bamboo:
            for k in range(4):
                a=math.tau*k/4
                m.shard(x+math.sin(a)*.045,h,z+math.cos(a)*.045,.045,.07,.04,
                        '#DDC795' if i%2 else '#C5C5A0',rotation=(65,k*90,0))
            m.box(x,h+.025,z,.045,.045,.045,'#C2A552')
    return m


def _gel(rule, *, pad=False):
    m=Mesh('#78A66D','glass',.6)
    for i,(x,z) in enumerate(_points(rule,13)):
        m.sphere(.09+(i%3)*.025,(x,.08,z),'#91BA79','glass',.5,segments=6,rings=3)
    if pad:
        m.sphere(.5,(0,.025,0),'#8DBD76','glass',.55,segments=10,rings=3)
        for x in (-.24,.24): m.box(x,.07,0,.11,.09,.11,'#C6D593','solid')
    return m


def _gel_fragment():
    m=Mesh('#80AD70','glass',.58).sphere(.32,(0,.17,0),segments=10,rings=5)
    m.sphere(.2,(0,.15,.025),'#A8C686','solid',.7,segments=8,rings=4)
    for x in (-.095,.095):m.box(x,.2,.287,.055,.055,.02,'#536E46')
    return m


def _feathers(rule):
    m=Mesh('#9196AC')
    for i,(x,z) in enumerate(_points(rule,15)):
        m.shard(x,.12+(i%3)*.08,z,.065,.29,.024,rotation=(65,i*43,35))
        m.tube([(x-.03,.08,z-.06),(x,.13,z),(x+.03,.18,z+.065)],.008,'#C5C5C3')
    return m


def _void(rule, *, sculk=False):
    m=Mesh('#242C2D' if sculk else '#332B3B')
    for i,(x,z) in enumerate(_points(rule,17)):
        m.shard(x,.11+(i%3)*.06,z,.09,.24+(i%3)*.06,.06,rotation=(20,(i*53)%360,25))
        if i%2==0:m.box(x+.025,.12,z,.025,.13,.025,'#84B9B2' if sculk else '#AA8BBD','energy',.7)
    return m


def _fireball():
    # Shared Q/W/R silhouette; W is intentionally indistinguishable before contact.
    m=Mesh('#DBB689','energy',.7).sphere(.255,(0,0,0),segments=10,rings=5)
    m.sphere(.19,(0,0,.055),'#F0D4AA','solid',.75,segments=8,rings=4)
    # Broken cinder plates expose the hot core instead of hiding it inside an opaque brown ball.
    for i in range(12):
        a=math.tau*i/12; y=((i%3)-1)*.12
        m.shard(math.sin(a)*.255,y,math.cos(a)*.255,.14,.22,.09,'#71635B','solid',1,(i*11,i*30,35))
        m.tube([(math.sin(a)*.27,y-.06,math.cos(a)*.27),
                (math.sin(a+.12)*.28,y+.06,math.cos(a+.12)*.28)],.012,'#E3A65F','energy',.8)
    return m


def _skull():
    m=Mesh('#4D474D').box(0,.025,0,.3,.27,.27).box(0,-.13,.075,.22,.08,.19)
    for sign in (-1,1):
        m.box(sign*.083,.04,.143,.062,.06,.014,'#171A1B')
        m.box(sign*.083,.055,.153,.022,.018,.01,'#90ACA6','energy',.8)
    for x in (-.07,0,.07):m.box(x,-.145,.18,.035,.035,.022,'#B0A897')
    return m


def _material(hero, skill, rule):
    if hero=='skeleton':return _stakes(rule) if skill=='palisade' else _bone()
    if hero=='ender_dragon':
        if skill=='landed_jaws':return _jaws(rule)
        return _void(rule)
    if hero in WEB:return _silk(hero,rule)
    if hero=='stray':return _ice(rule,blizzard=skill=='snowshoe')
    if hero=='wither':return _void(rule)
    if hero=='warden':return _void(rule,sculk=True)
    if hero in {'zombie','mutant_zombie'}:
        return _fractures(rule,'#72755E') if skill in {'rend','carrion'} else _blades(rule,'#AAA990',ivory=True)
    if hero=='silverfish':return _fractures(rule,'#8A8F92')
    if hero in {'iron_golem','ravager'}:return _fractures(rule,'#8C9290',metal=hero=='iron_golem')
    if hero in {'wither_skeleton','skeleton_horse_rider','piglin_brute','zombified_piglin'}:
        return _blades(rule,{'piglin_brute':'#C2A16B','zombified_piglin':'#A38D78',
                             'skeleton_horse_rider':'#C2C9C4','wither_skeleton':'#6F6672'}[hero],ivory=hero=='skeleton_horse_rider')
    if hero=='piglin':return _blades(rule,'#C7AA6C')
    if hero in {'elder_guardian','guardian','drowned'}:return _water(rule,prism=hero!='drowned')
    if hero in {'blaze','magma_cube','creeper','charged_creeper'}:
        return _fire(rule,powder=hero in {'creeper','charged_creeper'},electric=hero=='charged_creeper')
    if hero=='ghast':return _fire(rule)
    if hero in {'bee','panda'}:return _flowers(rule,bamboo=hero=='panda')
    if hero=='killer_rabbit':return _blades(rule,'#C1BAAE',ivory=True)
    if hero in {'phantom','chicken_jockey'}:return _feathers(rule)
    if hero=='slime':return _gel(rule,pad=skill=='springboard')
    if hero=='enderman':return _void(rule)
    if hero=='pillager':return _fire(rule,powder=True)
    raise KeyError(f'No Design 9 concrete material author for {hero}.{skill}')


def _projectile(hero, skill, rule, previous):
    if hero=='ghast' and skill in {'tear','feint','salvo'}:
        return [layer('v9-true-ghast-object-150-percent',_fireball(),space='unit',scale=(1.5,1.5,1.5))]
    if hero=='wither':return [layer('v9-one-real-narrow-soul-skull',_skull(),space='unit')]
    if hero=='skeleton':return [layer('v9-physical-returning-bone',_bone(),space='unit')]
    if hero in WEB:
        return [layer('v9-'+hero+'-tensioned-silk-projectile',_silk(hero,rule,projectile=True),space='unit')]
    # Keep an actual metal arrow/trident/brick rather than manufacture another flight.
    good=[]
    for item in deepcopy(previous):
        item['mesh']=[p for p in item['mesh'] if p['kind'] not in {'ring','arc'}]
        if not item['mesh']:continue
        item.update(motion='still',delay=0,duration=1)
        item['id']='v9-real-flight-'+item['id']
        good.append(item)
    return good[:2] or [layer('v9-one-authoritative-object',_material(hero,skill,rule),space='unit',scale=(.45,.45,.45))]


def _terrain_layers(hero, skill, rule):
    effects=[e for e in v8.walk(rule.get('effects',[])) if e.get('type')=='terrain']
    result=[]
    for e in effects:
        key=e['key']
        if key=='packed_ice':
            skin=Mesh('#9CBECF','glass',.48).box(0,0,0,1.012,1.012,1.012)
            for x in (-.34,.13):skin.tube([(x,-.46,.509),(x+.11,.05,.509),(x-.05,.46,.509)],.012,'#D8E8E8','solid',.8)
            mist=Mesh('#C0D3DA','smoke',.19)
            for x in (-.35,.28):mist.shard(x,-.15,.53,.24,.58,.22,rotation=(0,0,25))
            result += [layer('v9-live-4x3-ice-cells-fissured-skin',skin,space='terrain',terrain=key,noTail=True),
                       layer('v9-live-ice-cell-surface-frost-mist',mist,space='terrain',terrain=key,motion='billow',noTail=True)]
        elif key=='prismarine':
            skin=Mesh('#6C9D91').box(0,0,0,1.01,1.01,1.01,alpha=.6)
            for y in (-.28,.22):skin.box(0,y,.508,.84,.055,.015,'#B3C9B4')
            result.append(layer('v9-live-square-reef-wall-cell-joints',skin,space='terrain',terrain=key,noTail=True))
        else:
            result.append(layer('v9-live-'+key+'-material',_flowers(rule,bamboo=True),space='terrain',terrain=key,noTail=True))
    return result


def _beam(rule, color='#87C6C3'):
    m=Mesh('#577E7D','glass',.7)
    # A structured prism conduit, not an expanding circle. X/Z are fitted per real segment.
    for x in (-.38,.38):
        m.tube([(x,.06,-1),(x,.06,1)],.055,color,'glass',.65)
    m.tube([(0,.09,-1),(0,.09,1)],.035,'#D2E3D7','solid',.85)
    for z in (-.82,-.34,.14,.62):m.shard(0,.13,z,.13,.2,.12,color,rotation=(65,45,0))
    return m


def _field(hero, skill, rule):
    terrain=_terrain_layers(hero,skill,rule)
    if terrain:return terrain
    if hero in {'guardian','elder_guardian'} and skill in {'thread','ray'}:
        return [layer('v9-live-selected-target-prism-conduit',_beam(rule),space='link')]
    if hero=='guardian' and skill=='prism':
        return [layer('v9-real-server-ricochet-segment-conduit',_beam(rule),space='field')]
    if hero=='wither' and skill=='storm':
        return [layer('v9-chorus-terminal-obsidian-bone-ash',_void(rule),space='field',offset=(0,.05,0))]
    if hero=='ender_dragon' and skill=='seam':
        return [layer('v9-grounded-wing-strike-black-scale-fractures',_fractures(rule,'#514B59'),space='field'),
                layer('v9-grounded-wing-strike-amethyst-splinters',_void(rule),space='field',alpha=.72)]
    if hero=='charged_creeper':
        return [layer('v9-real-discharge-charcoal-and-sparks',_material(hero,skill,rule),space='field'),
                layer('v9-live-discharge-branching-white-core-bolts',_lightning(rule),space='field',motion='flicker')]
    if hero=='skeleton_horse_rider' and skill=='sentence' and rule.get('area',{}).get('shape')=='line_fan':
        area=rule['area']; half=math.radians(area.get('endAngle',110)/2)
        m=Mesh('#9EA8A8')
        for i in range(11):
            a=-half+2*half*i/10
            m.shard(math.sin(a)*.8,.14,math.cos(a)*.8,.035,.34,.025,rotation=(35,i*17,25))
        return [layer('v9-true-charge-trampled-bone-stone-strip',_fractures(rule,'#7A807D'),space='field'),
                layer('v9-true-distance-terminal-physical-fan',m,space='field',terminalFan=True)]
    return [layer('v9-'+hero+'-'+skill+'-substantial-material',_material(hero,skill,rule),space='field')]


def _legacy(hero, skill, rule, previous):
    if previous is not None:return deepcopy(previous)
    if hero=='skeleton' and skill=='skeleton_counter_v9':
        return v8.build(hero,'draw_impact',rule)
    if hero=='slime' and skill=='quiver_fragment':
        return v8.build(hero,'quiver',rule)
    return v8.build(hero,skill,rule)


def _warning(rule, color):
    area=rule.get('area',{});shape=area.get('shape','')
    if shape not in {'ellipse','line_fan'}:return v8._warning(rule,color)
    mesh=Mesh(color,'rune',.46)
    if shape=='ellipse':
        mesh.tube([(math.sin(math.tau*i/40),.025,math.cos(math.tau*i/40)) for i in range(41)],.009)
    else:
        mesh.tube([(-1,.025,-1),(-1,.025,1),(1,.025,1),(1,.025,-1),(-1,.025,-1)],.009)
    return mesh


def build(hero, skill, rule, legacy_scene=None):
    if hero not in SKILLS or skill not in SKILLS[hero]:
        raise KeyError(f'No explicit Design 9 native scene for {hero}.{skill}')
    old=_legacy(hero,skill,rule,legacy_scene)
    if old.get('hidden'):return old
    if (hero,skill)==('warden','vibration'):
        return {'reference':old['reference'],'features':['Design 9 internal hearing scan has no public field; confirmed source-private sculk marks own their real presentation'],
                'hidden':True,'stages':{}}
    if (hero,skill)==('charged_creeper','anger_hit'):
        value=scene(old['reference'],['Design 9 charged passive: confirmed-hit lightning only; empty scans have no public field'],
                    impact=[layer('v9-confirmed-static-contact-only',_lightning(rule,local=True),space='unit',scale=(.55,.55,.55))])
        value['impactOnly']=True
        value['visual']=dict(castTicks=1,impactTicks=12,fieldTailTicks=0,particles={'impact':dict(type='electric',count=4)})
        return value
    stages={s:[] for s in STAGES}
    area=rule.get('area') or {}; anchor=area.get('anchor','')
    moving=anchor in {'path','projectile'}
    facts=v8._facts(rule)
    objects={e.get('key') for e in facts['effects'] if e.get('type')=='object'}
    # Real warning boundaries remain subdued. They are not the released primary effect.
    if area.get('delay',0)>0:
        stages['warning']=[layer('v9-real-'+area.get('shape','sphere')+'-delayed-boundary',
            _warning(rule,area.get('outline',v8.FAMILIES[hero][1])),space='field',boundary=True,
            offset=(0,-float(area.get('originHeight',0)),0))]
    if old['stages']['windup']:
        stages['windup']=[layer('v9-'+hero+'-'+skill+'-physical-anticipation',
            _chips(v8.FAMILIES[hero][1],5),space='actor',offset=(0,1.1,.32),scale=(.48,.48,.48),motion='rise')]
    release=_bone() if hero=='skeleton' else _chips(v8.FAMILIES[hero][1],8,metal=hero in {'piglin','piglin_brute','iron_golem'})
    stages['cast']=[layer('v9-'+hero+'-'+skill+'-release-material',release,space='actor',
                          offset=(0,1.05,.4),scale=(.5,.5,.5),motion='recoil')]
    if moving or old['stages']['projectile'] or objects&{'tear','feint','salvo','bank'}:
        stages['projectile']=_projectile(hero,skill,rule,old['stages']['projectile'])
    if (area and not moving) or objects&{'blob','hop_blob','pad'} or facts['terrain'] or rule.get('powderTrail'):
        stages['field']=_field(hero,skill,rule)
    impact=_chips(v8.FAMILIES[hero][1],12,metal=hero in {'piglin','piglin_brute','iron_golem'})
    stages['impact']=[layer('v9-'+hero+'-'+skill+'-confirmed-material-chips',impact,space='unit',motion='shatter')]
    if hero in WEB:
        stages['cast']=[layer('v9-'+hero+'-silk-sheds-no-duplicate-decoy',_silk(hero,rule,projectile=True),
                              space='actor',offset=(0,.5,.3),scale=(.65,.65,.65),motion='flutter')]
        stages['impact']=[layer('v9-'+hero+'-contact-tensioned-fibres',_silk(hero,rule,projectile=True),space='unit',motion='shatter')]
    if hero=='enderman' and skill in {'afterimage','return_image'}:
        # Owner-costume actor packet owns the complete decoy. No fake vanilla silhouette here.
        stages['projectile']=[]; stages['field']=[]
    if hero=='skeleton' and skill=='shove':
        brace=Mesh('#BFBBA5').tube([(-.42,.66,.4),(-.55,1.12,.43),(-.25,1.5,.43),(.2,1.5,.43),(.52,1.1,.43),(.38,.66,.4)],.065)
        brace.box(0,1.13,.45,.56,.09,.1,'#DDD7C0')
        stages['cast']=[layer('v9-stationary-one-hit-bone-bow-brace',brace,space='actor')]
        stages['projectile']=[]; stages['field']=[]
    if hero=='skeleton' and skill=='skeleton_counter_v9':
        stages['cast']=[layer('v9-real-block-counter-bone-contact-link',_bone(),space='link',scale=(.7,.7,.7))]
    if hero=='stray' and skill=='snowshoe':
        stages['impact']=[layer('v9-blizzard-chipped-ice-and-snow-contact',_ice(rule,blizzard=True),space='unit',scale=(.35,.6,.35),motion='shatter')]
    if hero=='drowned' and skill=='surge':
        stages['cast']=[layer('v9-real-tidal-chain-water-conduit',_beam(rule,'#A0CFC2'),space='link')]
        stages['impact']=[layer('v9-actual-chained-target-water-splinters',_water(rule),space='unit',scale=(.45,.7,.45),motion='shatter')]
    if hero=='ghast' and skill in {'tear','feint','salvo'}:
        stages['cast']=[layer('v9-ghast-mouth-embers-no-second-projectile',_chips('#B0A18E',5),space='actor',offset=(0,1.25,.65),motion='recoil')]
    if hero=='slime' and skill=='springboard':
        stages['field']=[layer('v9-real-live-directional-spring-pad',_gel(rule,pad=True),space='field')]
    if hero=='slime' and skill=='quiver_fragment':
        stages['projectile']=[layer('v9-server-actual-five-split-gel-flight',_gel_fragment(),space='unit')]
    # A real following buff is drawn by its status/armor lease, never a fake outer field.
    if hero=='creeper' and skill=='leap':
        stages['field']=[layer('v9-live-fuse-carbon-grains',_chips('#5F6253',5),space='actor',offset=(0,1.2,0),scale=(.55,.55,.55))]
    if hero=='warden' and skill=='pursue':
        stages['cast']=[layer('v9-real-dread-pull-sculk-fibres',_beam(rule,'#7FADA4'),space='link',scale=(.22,.22,1))]
    if hero=='pillager' and skill=='curtain_salvo':
        # Actual shot regions/weapon timings, not one giant persistent fan of fake bullets.
        stages['field']=[layer('v9-active-salvo-muzzle-charcoal',_chips('#8B7058',6),space='actor',offset=(.3,1.15,.7),scale=(.5,.5,.5),noTail=True)]
    duration=max(1,area.get('duration',1)-area.get('delay',0))
    tail=0 if moving or facts['terrain'] or not stages['field'] else (18 if duration<=2 else 8)
    if hero=='skeleton' and skill=='palisade':tail=26
    if hero=='creeper' and skill=='leap':tail=0
    accent={'stray':'snow','creeper':'smoke','charged_creeper':'electric','blaze':'flame','magma_cube':'flame',
            'drowned':'splash','guardian':'splash','elder_guardian':'splash','bee':'spore','panda':'cloud',
            'wither':'ash','wither_skeleton':'ash','enderman':'ash','warden':'soul','ghast':'smoke',
            'pillager':'smoke'}.get(hero,'crit')
    particles={'cast':dict(type=accent,count=2),'impact':dict(type=accent,count=5)}
    if hero=='stray' and skill=='iceblind':particles['field']=dict(type='cloud',count=2)
    if tail:particles['residue']=dict(type=accent,count=3)
    value=scene(old['reference'],[
        f'Design 9 concrete material route {hero}.{skill}; primary is bone/stone/metal/ice/silk/water, never a spinning annulus',
        'WINDUP/CAST use actual cues; flight and field use current real server object/region samples',
        'bounded visual terminal hold/fade does not extend damage, control, projectile or terrain leases',
        f'actual footprint={area.get("shape","none")}/{anchor or "none"}; duration={duration}; particles are bounded accents only'],**stages)
    value['visual']=dict(castTicks=16 if rule.get('slot',0)>0 else 10,impactTicks=14,
                         fieldTailTicks=tail,tailHold=.35,particles=particles)
    for author in (v9_page_one_a, v9_page_one_b):
        if hero in author.HEROES:
            author.apply(hero, skill, rule, value, old)
            value['visual']['layered'] = True
            value['features'].append('First-page review: material geometry, signature light and bounded vanilla particles share the actual skill events.')
            break
    return value


def shared_shields(existing):
    result=v8.shared_shields(existing)
    bow=Mesh('#D3CDB6').tube([(-.42,-.55,.4),(-.57,0,.43),(-.28,.6,.43),(.25,.6,.43),(.55,0,.43),(.4,-.55,.4)],.065)
    bow.box(0,.08,.45,.56,.08,.1,'#E1DAC2')
    result['damage_block']=scene(v8.REFERENCES['skeleton'],['Design 9 real one-hit damage block; no capacity or collision shell'],
        field=[layer('v9-live-damage-block-bone-bow-brace',bow,space='unit')])
    return result


def shield_overrides(heroes, existing, shared):
    result=v8.shield_overrides(heroes,existing,shared)
    # These leases already carry the source hero's luminous protection. Let a
    # few wax flakes, sparks or bubbles follow the same recipient and expiry.
    for hero, accent in {'bee':'wax', 'charged_creeper':'electric', 'creeper':'smoke',
                         'drowned':'bubble_pop', 'elder_guardian':'splash'}.items():
        for shield in result.get(hero, {}).values():
            shield['visual'] = {'particles': {'field': {'type': accent, 'count': 1}}}
    if 'wither' in result:
        ribs=Mesh('#514C50')
        for sign in (-1,1):
            for i in range(4):
                ribs.tube([(sign*.19,-.65+i*.4,.49),(sign*.67,-.52+i*.4,.47),
                           (sign*.85,-.28+i*.4,.24)],.085,'#7D766F')
        ribs.box(0,.02,.56,.2,1.95,.13,'#A09A89')
        ribs.box(0,.8,.55,.65,.37,.22,'#6B6362')
        for x in (-.17,.17):ribs.box(x,.84,.674,.1,.1,.025,'#1E2322')
        for kind in result['wither']:
            result['wither'][kind]=scene('docs/art-concepts/skill-vfx/05-wither-vfx.jpg',
                ['Design 9 larger physical rib-and-skull shield visual; no collision/range change'],
                field=[layer('v9-large-wither-rib-skull-shield',ribs,space='unit')])
    return result


def object_bindings(heroes, existing):
    return v8.object_bindings(heroes,existing)


def status(key, rule, legacy_scene):
    old=v8.status(key,rule,legacy_scene)
    if key=='fear':
        skull=_skull()
        # An actual recipient fear lease: a small tangible death mask above its head.
        skull.box(-.19,.22,0,.065,.35,.06,'#718E87',rotation=(0,0,25))
        skull.box(.19,.22,0,.065,.35,.06,'#718E87',rotation=(0,0,-25))
        value=scene('docs/art-concepts/skill-vfx/07-warden-vfx.jpg',
            ['Design 9 recipient fear: physical sculk death mask, follows real shared fear status only'],
            field=[layer('v9-real-fear-sculk-death-mask',skull,space='unit',offset=(0,.1,0),scale=(1.25,1.25,1.25),motion='wave',billboard=True)])
        value['placement']='head'
        return value
    if key=='wither_chorus_050':
        return scene('docs/art-concepts/skill-vfx/05-wither-vfx.jpg',
            ['Design 9 chorus ash only; actual three heads belong to the costume action rig'],
            field=[layer('v9-chorus-coal-ash-no-duplicate-heads',_chips('#77736A',8),space='actor',offset=(0,1.7,0),scale=(1.5,.7,1.1),motion='flutter')])
    if key in {'cave_spider_stride_v9','cave_spider_web_stride_v9'}:
        return v9_page_one_a.stride_status(key)
    if key=='slime_bank_shot_knockback_v9':
        return scene('docs/art-concepts/skill-vfx/28-slime-vfx.jpg',
            ['Design 9 real empowered-basic knockback state: tangible gel coating, no extra flying ball'],
            field=[layer('v9-real-slime-knockback-gel-coating',_gel({}),space='actor',offset=(0,.6,.25),scale=(.55,.7,.5),motion='wave')])
    # Keep other real status identities, but no perpetual spinning light annuli.
    result=deepcopy(old)
    if key in v9_page_one_b.STATUS_KEYS:
        return v9_page_one_b.apply_status(key,rule,result,old)
    if result.get('hidden'):return result
    for stage,items in result['stages'].items():
        for item in items:
            if item.get('motion') in {'spin','orbit','ripple','coil'}:item['motion']='still'
            item['mesh']=[p for p in item['mesh'] if p['kind'] not in {'ring','arc'}]
        result['stages'][stage]=[item for item in items if item['mesh']]
    v9_page_one_a.apply_status(key,rule,result,old)
    return result
