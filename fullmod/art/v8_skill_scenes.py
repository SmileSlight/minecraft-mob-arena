"""Design-v8 stage overlay. Rules own time/shape; old authors supply concrete meshes.

No I/O, generated resources, synthetic projectiles or guessed summon leases.
Every accepted ID is explicit, including automatic helpers and form variants.
"""

from copy import deepcopy
import math

import vfx_scenes_01_11
import vfx_scenes_12_22
import vfx_scenes_23_33
import v7_vfx_scene_registry
from vfx_scene_primitives import Mesh, layer, scene, STAGES


SKILLS = {hero: frozenset(ids.split()) for hero, ids in {
    'skeleton': 'notch shaft shove draw palisade return_shot_v8 draw_impact',
    'zombie': 'frenzy lunge rend ironhide carrion rot_resilience',
    'creeper': 'fuse spark leap defuse overload anger_hurt',
    'ender_dragon': 'crystal breath landed_jaws sweep seam glide cloud crystal_followup',
    'wither': 'armor skull chorus_skull brand ward storm',
    'elder_guardian': 'spines ray reef warding_tide sanctum',
    'warden': 'vibration tap listen pursue sonic',
    'stray': 'rime fletch iceblind snowshoe thaw frost_third_hit',
    'wither_skeleton': 'soot edge sidestep scabbard sentence parry_counter',
    'drowned': 'shoal tines riptide shore surge drowned_tide_v6',
    'zombified_piglin': 'feud sword rally drag warrant feud_return feud_pursuit',
    'spider': 'feet pounce spool molt snare ambush_hit_v6',
    'cave_spider': 'poison pinch burrow sac mine',
    'silverfish': 'hide gnaw sidetrack masonry fault',
    'bee': 'nectar dust wingbeat flower sting nectar_return',
    'magma_cube': 'hearth splash spring vent caldera',
    'blaze': 'cage salvo updraft stoke furnace heat_indicator_v6',
    'guardian': 'quill thread flick scale prism',
    'piglin_brute': 'breach axe stamp stride fervor anger_hurt full_anger',
    'phantom': 'nightfall climb dive bank flyby',
    'iron_golem': 'cracks uppercut poppy repair watch',
    'panda': 'belly roll nap sneeze grove tai_chi_strike',
    'enderman': 'gaze ambush borrow hurl afterimage return_image court frenzy_step rift_return',
    'piglin': 'nugget bolt barter warrant payout bargain_bolt bargain_ward bargain_pearl credit_return',
    'ghast': 'return_to_sender tear feint updraft salvo',
    'slime': 'molt bank_shot body_slam springboard quiver',
    'ravager': 'cracks uppercut poppy repair watch',
    'chicken_jockey': 'frenzy lunge rend ironhide carrion',
    'spider_jockey': 'notch shaft shove draw palisade wall_ride_v6',
    'skeleton_horse_rider': 'soot edge sidestep scabbard sentence',
    'charged_creeper': 'fuse spark leap defuse overload anger_hit anger_hurt',
    'killer_rabbit': 'belly roll nap sneeze grove',
    'mutant_zombie': 'frenzy lunge rend ironhide carrion',
    'pillager': 'magazine powder_bolt smokescreen quick_slide curtain_salvo',
}.items()}
HEROES = frozenset(SKILLS)
ALIASES = {('skeleton', 'return_shot_v8'): 'draw_impact',
           ('zombified_piglin', 'feud_pursuit'): 'feud_return',
           ('ghast', 'feint'): 'tear',
           # Each actual volley lease carries one skull, not another triplet.
           ('wither', 'chorus_skull'): 'skull'}
V8_REF = 'docs/design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/'
REFERENCES = {'skeleton': V8_REF+'01-skeleton-v8-skill-forms.jpg',
              'chicken_jockey': V8_REF+'12-chicken-jockey-v8-skill-forms.jpg',
              'skeleton_horse_rider': V8_REF+'27-skeleton-horse-rider-v8-skill-forms.jpg',
              'guardian': V8_REF+'16-guardian-v8-icons.jpg',
              'spider_jockey': V8_REF+'30-spider-jockey-v8-icons.jpg',
              'stray': V8_REF+'31-stray-v8-icons.jpg'}

FAMILIES = {
    'skeleton': ('bone','#DDD9C7'), 'skeleton_horse_rider': ('bone','#B8DDE8'),
    'wither_skeleton': ('sword','#817787'), 'zombie': ('claw','#9DA779'),
    'mutant_zombie': ('stone','#A99F85'), 'creeper': ('powder','#A8BD79'),
    'ender_dragon': ('crystal','#B584DE'), 'wither': ('skull','#918A9B'),
    'elder_guardian': ('water','#7DBEBE'), 'guardian': ('crystal','#70C8CB'),
    'warden': ('sound','#72C8BF'), 'bee': ('flower','#E8CB74'),
    'blaze': ('fire','#E99C40'), 'cave_spider': ('web','#789CB7'),
    'charged_creeper': ('electric','#8ACDDC'), 'chicken_jockey': ('feather','#E6D9B8'),
    'drowned': ('water','#75BFB2'), 'enderman': ('shadow','#AA83CE'),
    'ghast': ('fire','#E5B185'), 'iron_golem': ('stone','#ADB5A0'),
    'killer_rabbit': ('claw','#D8D6CF'), 'magma_cube': ('fire','#DA833D'),
    'panda': ('flower','#8FAD7A'), 'phantom': ('feather','#8794B2'),
    'piglin': ('coin','#D6B16A'), 'piglin_brute': ('sword','#CAA06A'),
    'ravager': ('stone','#99998F'), 'silverfish': ('stone','#9EABB1'),
    'slime': ('gel','#80BC69'), 'spider': ('web','#D1CFBF'),
    'spider_jockey': ('web','#D0C9BA'), 'stray': ('ice','#A3D8E9'),
    'zombified_piglin': ('sword','#C59376'), 'pillager': ('powder','#BA9B74'),
}
MOBILITY = {'dash','blink','blink_strike','recoil'}
DAMAGE = {'damage','chain_damage','execute','blink_strike'}


def walk(value):
    if isinstance(value, dict):
        yield value
        for child in value.values():
            yield from walk(child)
    elif isinstance(value, list):
        for child in value:
            yield from walk(child)


def _legacy(hero, skill, rule):
    skill = ALIASES.get((hero, skill), skill)
    if hero in v7_vfx_scene_registry.HEROES:
        return v7_vfx_scene_registry.build(hero, skill, rule)
    for author in (vfx_scenes_01_11, vfx_scenes_12_22, vfx_scenes_23_33):
        if hero in author.HEROES:
            return author.build(hero, skill, rule)
    raise KeyError(f'No v8 material author for {hero}.{skill}')


def _signature(hero, family=None):
    """Small species-specific release/contact meshes, never a fake area lease."""
    default, color = FAMILIES[hero]
    family = family or default
    mesh = Mesh(color)
    if family in {'bone','sword','arrow'}:
        mesh.tube([(0,0,-.34),(0,0,.34)], .045)
        mesh.spike(0,0,.46,.29,.12,rotation=(90,0,0))
        for sign in (-1,1):
            mesh.box(sign*.1,0,-.26,.2,.035,.1,rotation=(0,sign*28,0))
            if family=='bone':mesh.box(sign*.085,0,.29,.14,.1,.12)
    elif family=='skull':
        mesh.box(0,.05,0,.35,.3,.3).box(0,-.13,-.08,.25,.09,.2)
        for sign in (-1,1):mesh.box(sign*.09,.07,.157,.065,.06,.02,'#24222B')
    elif family in {'crystal','ice','stone'}:
        for i in range(5):
            angle=i*2.3999
            mesh.shard(math.sin(angle)*.22,.1+.05*(i%2),math.cos(angle)*.22,
                       .1,.28+.07*(i%3),.1,material='glass' if family!='stone' else 'solid',rotation=(15*i,32*i,12))
    elif family=='web':
        for i in range(7):
            a=math.tau*i/7
            mesh.tube([(0,.02,0),(math.sin(a)*.34,.04,math.cos(a)*.34)],.016)
        for r in (.14,.29):
            mesh.tube([(math.sin(math.tau*i/7)*r,.035,math.cos(math.tau*i/7)*r) for i in range(8)],.012)
    elif family in {'feather','flower'}:
        for i in range(5):
            a=math.tau*i/5
            mesh.shard(math.sin(a)*.22,.08,math.cos(a)*.22,.09,.34,.075,
                       rotation=(30,math.degrees(a),28))
        if family=='flower':mesh.sphere(.09,(0,.1,0),segments=6,rings=3)
    elif family=='claw':
        for i in range(3):mesh.tube([((i-1)*.13,-.12,-.22),((i-1)*.14,.16,.05),((i-1)*.11,.05,.29)],.04)
    elif family=='sound':
        for i in range(3):mesh.arc(.15+i*.1,-65,65,width=.024,axis='z',center=(0,.12,i*.08),segments=9)
    elif family in {'fire','electric','water'}:
        for i in range(3):
            mesh.tube([((i-1)*.15,0,-.35),((i-1)*.08+.06,.1,.0),((i-1)*.13,.04,.37)],
                      .035,color if i else '#E8E5D4','energy',.8)
        if family=='fire':mesh.spike(0,.1,0,.4,.15,material='energy')
    elif family=='gel':
        mesh.sphere(.25,(0,.08,0),material='glass',alpha=.34,segments=8,rings=4)
        mesh.box(0,.07,0,.16,.15,.16,'#D5D788')
    elif family=='coin':
        for x in (-.18,.0,.18):mesh.sphere(.09,(x,.11,0),segments=6,rings=3)
    elif family in {'shadow','powder'}:
        for i in range(5):mesh.box((i%3-1)*.12,.04+(i%2)*.12,(i//3-.5)*.17,.09,.12,.09,
                                 material='smoke' if family=='shadow' else 'solid',alpha=.6 if family=='shadow' else 1)
    else:
        raise KeyError(f'Unknown v8 material family {family}')
    return mesh


def _warning(rule, color):
    area=rule.get('area',{});shape=area.get('shape','sphere')
    mesh=Mesh(color,'rune',.68)
    if shape in {'line','box'}:
        mesh.line([(-1,.025,-1),(-1,.025,1),(1,.025,1),(1,.025,-1),(-1,.025,-1)],.014)
    elif shape=='cone':
        half=math.radians(area.get('angle',80)/2)
        mesh.line([(0,.025,0)]+[(math.sin(-half+2*half*i/20),.025,math.cos(-half+2*half*i/20))
                              for i in range(21)]+[(0,.025,0)],.014)
    elif shape=='cross':
        r=area.get('radius',.9)/max(.01,area.get('length',5))
        p=[(-r,-1),(r,-1),(r,-r),(1,-r),(1,r),(r,r),(r,1),(-r,1),(-r,r),(-1,r),(-1,-r),(-r,-r),(-r,-1)]
        mesh.line([(x,.025,z) for x,z in p],.014)
    else:
        mesh.ring(1,y=.025,width=.012,segments=36)
        if shape=='ring':
            for key in ('innerRadius','centerRadius'):
                if area.get(key,0)>0:mesh.ring(area[key]/max(.01,area['radius']),y=.025,width=.012,segments=28)
    return mesh


def _facts(rule):
    effects=list(walk(rule.get('effects',[])))
    kinds={e.get('type') for e in effects}
    return dict(effects=effects,kinds=kinds,move=bool(rule.get('travel')) or bool(kinds&MOBILITY),
                shield='shield' in kinds,summon='summon' in kinds,terrain='terrain' in kinds,
                cleanse='cleanse' in kinds,resource=any(e.get('type')=='resource' and e.get('target')=='enemy' for e in effects),
                buffs={e.get('key') for e in effects if e.get('type') in {'buff','summon_buff'}})


def _clean(items, facts, rule):
    result=[]
    for original in items:
        item=deepcopy(original);name=item['id'].lower()
        if not facts['shield'] and any(word in name for word in ('shield','white-shell','white_shell','physical_shell','aegis','pressure-shell')):continue
        if not facts['summon'] and any(word in name for word in ('summon','decoy','dummy','hatchling','hatchlings','reinforcement')):continue
        if not facts['move'] and any(word in name for word in ('blink','dash','jump','leap-trace','leap_trace','landing-feet','teleport')):continue
        if not facts['cleanse'] and any(word in name for word in ('cleanse','soft-control-dust','soft_control_dust')):continue
        if not facts['resource'] and 'drained_droplet' in name:continue
        if not facts['terrain'] and item['space']=='terrain':continue
        if item.get('whenBuff') and item['whenBuff'] not in facts['buffs']:continue
        if item.get('whenConsumedBuff') and item['whenConsumedBuff']!=rule.get('consumeBuff'):continue
        item['id']='v8-'+item['id'];item['delay']=0;item['duration']=1
        result.append(item)
    return result


def _cue(hero, skill, *, family=None, space='actor', scale=.65, y=1.05, motion='recoil'):
    return layer('v8-'+skill+'-release',_signature(hero,family),space=space,motion=motion,
                 scale=(scale,scale,scale),offset=(0,y,.35),duration=1)


def _custom(hero, skill, rule, stages):
    key=(hero,skill);color=FAMILIES[hero][1]
    if key in {('creeper','leap'),('blaze','updraft'),('ghast','updraft'),
               ('piglin_brute','stride'),('skeleton_horse_rider','scabbard'),('ender_dragon','glide'),
               ('guardian','flick'),('chicken_jockey','ironhide'),('charged_creeper','defuse')}:
        family={('chicken_jockey','ironhide'):'feather',('blaze','updraft'):'fire',
                ('ghast','updraft'):'shadow',('creeper','leap'):'powder',
                ('skeleton_horse_rider','scabbard'):'bone',('ender_dragon','glide'):'crystal'}.get(key)
        stages['cast']=[_cue(hero,skill,family=family,motion='flutter' if family=='feather' else 'rise')]
        stages['projectile']=[]
        stages['impact']=[layer('v8-'+skill+'-local-fragments',_signature(hero,family),space='unit',motion='shatter',scale=(.5,.5,.5))]
        stages['field']=([_cue(hero,skill,family=family,scale=.7,y=.35,motion='billow')]
                         if rule.get('area') else [])
    if key==('skeleton_horse_rider','sidestep'):
        shield=Mesh('#5A646B').box(-.36,.95,.7,.54,1.05,.1).box(.36,.95,.7,.54,1.05,.1)
        shield.box(-.36,.95,.77,.35,.78,.025,'#8ACEDC','energy',.5).box(.36,.95,.77,.35,.78,.025,'#8ACEDC','energy',.5)
        stages['cast']=[layer('v8-front-only-mounted-shield-charge',shield,space='actor')]
        stages['field']=[layer('v8-front-only-shield-during-real-charge',shield,space='actor')]
    if key in {('stray','snowshoe'),('guardian','scale')}:
        wind=Mesh(color,'energy',.62)
        radial=rule.get('area',{}).get('shape')!='cone'
        half=math.pi if radial else math.radians(rule.get('area',{}).get('angle',80)/2)
        for i in range(12 if radial else 7):
            a=math.tau*i/12 if radial else -half+2*half*i/6
            wind.tube([(0,.1,0),(math.sin(a)*.5,.17,math.cos(a)*.5),
                       (math.sin(a)*.96,.1,math.cos(a)*.96)],.018)
            wind.shard(math.sin(a)*.75,.13,math.cos(a)*.75,.024,.13,.024,rotation=(25,math.degrees(a),0))
        stages['field']=[layer('v8-'+skill+'-stationary-authoritative-footprint',wind,space='field',motion='wave')]
        stages['projectile']=[]
        if key==('guardian','scale'):
            stages['cast']=[item for item in stages['cast'] if 'plate' not in item['id']]
            if not stages['cast']:stages['cast']=[_cue(hero,skill)]
    if key in {('spider','spool'),('spider_jockey','shaft')}:
        stages['projectile']=[layer('v8-'+skill+'-one-real-flight',_signature(hero,'web' if skill=='spool' else 'arrow'),space='unit',motion='still')]
    if key in {('spider_jockey','draw'),('spider_jockey','palisade')}:
        web=Mesh('#C9C7B8')
        for i in range(9):
            z=-1+i/4
            web.tube([(-.92,.04,z),(0,.17,z+.12),(.92,.04,z)],.018)
        for x in (-.85,0,.85):web.tube([(x,.05,-1),(x,.08,1)],.016)
        stages['field']=[layer('v8-real-region-silver-web',web,space='field',motion='still')]
        stages['projectile']=[]
    if key==('blaze','salvo'):
        area=rule['area'];duration=max(1,area.get('duration',1)-area.get('delay',0));every=max(1,area.get('every',duration))
        flame=Mesh('#DF8432','energy',.75)
        for i in range(7):
            z=-.9+i*.3
            flame.spike(0,.26,z,.5,.22).box(-.62,.13,z,.24,.26,.2,'#EBC870').box(.62,.13,z,.24,.26,.2,'#EBC870')
        stages['field']=[]
        for tick in range(0,duration,every):
            start=tick/duration
            stages['field'].append(layer(f'v8-three-real-fire-pulses-{tick}',flame,space='field',motion='flicker',
                                         delay=start,duration=min(.22,1-start)))
        stages['projectile']=[]
    if key in {('warden','pursue'),('zombified_piglin','drag')}:
        tether=Mesh(color,'energy').tube([(0,0,-1),(.035,.015,-.3),(-.035,-.015,.3),(0,0,1)],.028)
        stages['cast']=[layer('v8-confirmed-target-pull-link',tether,space='link',motion='still')]
    if key==('skeleton','return_shot_v8'):
        stages['cast']=[_cue(hero,skill,family='arrow',scale=.55)]
        stages['impact']=[layer('v8-confirmed-return-shot-bone-hit',_signature(hero,'arrow'),space='unit',motion='shatter')]
    if key==('enderman','borrow'):
        brick=Mesh('#32273D').box(0,0,0,.598,.483,.598)
        brick.box(0,.04,.306,.32,.08,.018,'#AF8CD2','energy',.55)
        stages['cast']=[layer('v8-confirmed-cargo-brick-115-percent',brick,space='actor',offset=(.28,1.05,.38))]
    if key==('enderman','hurl'):
        for item in stages['projectile']:
            item['scale']=[value*1.15 for value in item['scale']]
    if hero=='ghast' and skill in {'tear','feint','salvo'}:
        stages['cast']=[layer('v8-mouth-release-embers-not-a-second-ball',_signature(hero,'fire'),
                              space='actor',motion='recoil',scale=(.65,.65,.65),offset=(0,1.5,.65))]
    return stages


def build(hero, skill, rule, legacy_scene=None):
    if hero not in SKILLS or skill not in SKILLS[hero]:
        raise KeyError(f'No explicit Design-v8 native scene for {hero}.{skill}')
    legacy=deepcopy(legacy_scene) if legacy_scene is not None else _legacy(hero,skill,rule)
    facts=_facts(rule);area=rule.get('area') or {};anchor=area.get('anchor','')
    moving_region=anchor in {'projectile','path'}
    real_projectile=moving_region or bool(rule.get('salvo'))
    objects={e.get('key') for e in facts['effects'] if e.get('type')=='object'}
    object_flight=bool(objects&{'tear','feint','salvo','bank'})
    hidden=rule.get('trigger') in {'pulse','sneak'} and not area and not objects and not facts['kinds']&DAMAGE
    if hidden:
        return {'reference':REFERENCES.get(hero,legacy['reference']),
                'features':['v8 internal helper; no public visual lease'], 'hidden':True, 'stages':{}}
    old={stage:_clean(legacy['stages'].get(stage,[]),facts,rule) for stage in STAGES}
    stages={stage:[] for stage in STAGES}
    if rule.get('presentation',{}).get('castWindup',0)>0 or rule.get('charge') or rule.get('channel'):
        stages['windup']=old['windup'] or [_cue(hero,skill,scale=.45,motion='pulse')]
    if area.get('delay',0)>0:
        stages['warning']=[layer('v8-authoritative-'+area.get('shape','sphere')+'-warning',
                                 _warning(rule,area.get('outline',FAMILIES[hero][1])),space='field',boundary=True,
                                 offset=(0,-float(area.get('originHeight',0)),0))]
        # Keep actual buried fractures or a falling target marker during the
        # authoritative delay, never borrow an independent projectile cycle.
        stages['warning'] += [item for item in old['warning']
                              if any(word in item['id'] for word in ('fracture','falling_trident','rattle'))][:2]
    if rule.get('powderTrail'):
        stages['warning']=old['warning']
    stages['cast']=[item for item in old['cast'] if item['space']=='actor'][:2] or [_cue(hero,skill)]
    if real_projectile or object_flight:
        stages['projectile']=old['projectile'] or [layer('v8-one-real-projectile',_signature(hero),space='unit')]
    if (area and not moving_region) or objects&{'blob','hop_blob','pad'} or rule.get('powderTrail'):
        stages['field']=old['field'] or [item for item in old['cast'] if item['space'] not in {'actor','link','target'}]
        if not stages['field']:
            stages['field']=[layer('v8-'+skill+'-actual-region-material',_signature(hero),space='field',motion='still')]
    stages['impact']=old['impact'] or [layer('v8-'+skill+'-confirmed-contact',_signature(hero),space='unit',motion='shatter')]
    stages=_custom(hero,skill,rule,stages)
    features=[f'Design v8 {hero}.{skill}: concrete species material; no legacy mechanic inheritance',
              'windup=CUE_WINDUP; release=CUE_CAST; region/object leases own flight/field; contact requires impact cue',
              f'authoritative footprint={area.get("shape","none")}/{anchor or "none"}; no guessed movement or summons']
    return scene(REFERENCES.get(hero,legacy['reference']),features,**stages)


def shared_shields(existing):
    result=deepcopy(existing)
    blade=Mesh('#47414A').box(.48,.1,.38,.1,1.2,.13,rotation=(0,0,-18))
    blade.tube([(.26,-.35,.44),(.58,.45,.44)],.024,'#C8A86E','energy',.65)
    result['physical_block']=scene('docs/art-concepts/skill-vfx/32-wither-skeleton-vfx.jpg',
        ['v8 one physical parry, not a capacity health shell'],
        field=[layer('v8-one-physical-parry-coal-blade',blade,space='unit')])
    return result


def object_bindings(heroes, existing):
    result=deepcopy(existing)
    # A pad's radius is its real stationary footprint. Fireball object.radius
    # is an explosion radius and must never enlarge the travelling ball.
    for definition in heroes.values():
        for rule in definition['skills'].values():
            for effect in walk(rule.get('effects',[])):
                if effect.get('type')=='object' and effect.get('key')=='pad':
                    result['pad']['radius']=float(effect.get('object',{}).get('radius',1))
    return result


def shield_overrides(heroes, existing, shared):
    """Only real shield-producing heroes/types remain; no cancelled old lease."""
    result={}
    for hero,definition in heroes.items():
        kinds={effect.get('shieldType','universal') for rule in definition['skills'].values()
               for effect in walk(rule) if effect.get('type')=='shield'}
        for kind in sorted(kinds):
            value=deepcopy(existing.get(hero,{}).get(kind) or shared[kind])
            result.setdefault(hero,{})[kind]=value
    return result


def status(key, rule, legacy_scene):
    if key == 'enderman_cargo_060':
        brick=Mesh('#32273D').box(0,0,0,.598,.483,.598)
        brick.box(0,.04,.306,.32,.08,.018,'#AF8CD2','energy',.55)
        return scene(legacy_scene['reference'],['v8 real carry status; shadow brick visual scale 1.15'],
                     field=[layer('v8-real-carry-brick-115-percent',brick,space='actor',offset=(.28,1.05,.38))])
    if key=='chicken_jockey_v8_feather_rush':
        return scene(REFERENCES['chicken_jockey'],['v8 actual recipient feather rush; no fake rider'],
                     field=[layer('v8-recipient-white-gold-feathers',_signature('chicken_jockey'),
                                  space='actor',motion='flutter',offset=(0,.5,-.25),scale=(1.1,1.1,1.1))])
    if key=='guardian_focus_v8':
        return scene(REFERENCES['guardian'],['v8 actual focus lease; eye prism, no retreat or shield'],
                     field=[layer('v8-focused-eye-prisms',_signature('guardian'),space='actor',motion='pulse',offset=(0,1.15,.25),scale=(.55,.55,.55))])
    if key=='skeleton_return_shot_v8':
        return scene(REFERENCES['skeleton'],['v8 one empowered return arrow; ends with the real status'],
                     field=[layer('v8-return-arrow-ready',_signature('skeleton','arrow'),space='actor',offset=(.3,1.1,.3),scale=(.6,.6,.6))])
    if key=='ravager_projectile_guard_v8':
        brow=Mesh('#555B5D').box(0,1.15,.63,.96,.15,.12)
        for sign in (-1,1):brow.spike(sign*.48,1.12,.66,.38,.1,'#B6AE96',rotation=(0,0,sign*45))
        return scene(legacy_scene['reference'],['v8 real front projectile guard; no full health shell'],
                     field=[layer('v8-front-iron-brow-only',brow,space='actor')])
    return legacy_scene
