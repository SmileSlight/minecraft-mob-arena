"""Second roster page: void mason, ghast, guardian and iron golem.

Geometry in a field, link or projectile is driven by its gameplay cue. The
small local models only articulate release and contact inside those leases.
"""
import math

from vfx_scene_primitives import Mesh, STAGES, layer


PALETTES = {
    'enderman': ('#C83BFF', '#A855FF', '#E58CFF'),
    'ghast': ('#FF5A1F', '#E6F0FF', '#B8E8FF'),
    'guardian': ('#FF8A2B', '#25D8E8', '#5EFFC4'),
    'iron_golem': ('#FFB838', '#DCE8F0', '#FF4D5E'),
}


def source(name, mesh, motion='still', **opts):
    return layer(name, mesh, motion, 'actor', sourceSocket=True, **opts)


def cue(name, mesh, motion='still', **opts):
    return layer(name, mesh, motion, 'unit', **opts)


def contact_chips(colors, count=5, width=.065, height=.13):
    m = Mesh(colors[0])
    for i in range(count):
        a = i * 2.4
        x, z = math.cos(a)*(.09+.038*i), math.sin(a)*(.09+.038*i)
        m.shard(x,.09+.06*(i%3),z,width,height*(.75+.18*(i%3)),width*.68,
                colors[i%len(colors)], rotation=(31+i*9,i*53,-35+i*14))
    return m


def assign(scenes, hero, key, socket, role, pattern, meaning, *, wind, release, impact,
           field=(), flight=(), particles=(), cast=9, hit=9, tail=8, ult=False):
    current = scenes['skills'][hero][key]
    attack, control, benefit = PALETTES[hero]
    stages = {s: [] for s in STAGES}
    stages.update(windup=wind, warning=current['stages']['warning'], cast=release,
                  impact=impact, field=list(field), projectile=list(flight))
    current.update(stages=stages, features=[meaning], visual={
        'groundFx': {'socket':socket,'attack':attack,'control':control,'benefit':benefit,
                     'role':role,'pattern':pattern,'budget':48 if ult else 24},
        'castTicks':cast, 'impactTicks':hit, 'fieldTailTicks':tail, 'tailHold':.24, 'layered':True,
        'particles': {stage: {'type':kind,'count':n} for stage,kind,n in particles}})


def rift(length, width, paired=False):
    m = Mesh('#836398')
    for sign in ((-1,1) if paired else (1,)):
        path = [(-width*sign,-length*.48,-.055),(-.2*width*sign,-length*.22,-.02),
                (-.48*width*sign,-length*.05,0),(.36*width*sign,length*.12,0),
                (.18*width*sign,length*.23,.018),(width*sign,length*.51,.05)]
        m.tube(path[1:5], .031, '#9279A9', 'solid')
        m.line(path, .039, '#B57AD9', 'energy', .7)
        m.line(path[1:5], .014, '#E7CFF4', 'energy', .88)
        m.shard(-.35*width*sign,-.10*length,.012,.07,.19,.04,rotation=(9,8,sign*-27))
    return m


def stone():
    # A hand-sized coursed brick with a bevelled silhouette and one broken corner.
    m = Mesh('#72627E')
    for y,x,w in ((-.10,-.016,.48),(.035,.014,.51),(.135,-.022,.415)):
        m.box(x,y,0,w,.119 if y<.12 else .065,.375 if y<.12 else .31,
              '#76697D' if y<0 else '#88788D',rotation=(0,3,0))
    m.shard(.18,.10,-.105,.15,.18,.17,'#AC99AA',rotation=(36,19,22))
    for sign in (-1,1):
        z = sign*.194
        m.line([(-.23,-.06,z),(-.105,-.065,z),(-.055,.035,z),(.08,.032,z),(.14,.105,z)],
               .025,'#B981DF','energy',.79)
    return m


def stone_grip():
    m = Mesh('#917D9C')
    for side in (-1,1):
        m.tube([(side*.32,.20,-.04),(side*.24,.055,.01),(side*.16,.005,.05)],
               .035,'#9D88A9','solid')
        m.line([(side*.36,.29,-.05),(side*.27,.13,0),(side*.15,.045,.07)],
               .022,'#D3A5EB','energy',.76)
    return m


def court_faults():
    # Three connected planes of buckled masonry cross the stationary court.
    m = Mesh('#927D9D')
    for a in (.29, 2.40, 4.58):
        dx,dz = math.cos(a),math.sin(a)
        path = [(dx*t+dz*j,.025+.04*(i%2),dz*t-dx*j)
                for i,(t,j) in enumerate(((.04,0),(.23,.055),(.39,-.035),(.62,.045),(.87,-.025)))]
        m.tube(path,.014,'#9371AB','solid')
        m.line([(x,y+.010,z) for x,y,z in path],.011,'#BF89ED','energy',.68)
        x,y,z=path[-2]
        m.shard(x,y+.07,z,.065,.23,.055,'#B69AB9',rotation=(18,math.degrees(a),-21))
    return m


def enderman(scenes):
    hero='enderman'
    approach=rift(.56,.22)
    slash=rift(1.12,.46)
    grit=contact_chips(('#9880A3','#C8ADD2','#795B91'))
    assign(scenes,hero,'ambush','claw','attack','fracture',
           'The claw pulls a diagonal seam shut; a single deeper cut tears across the actual marked victim.',
           wind=[source('crooked-claw-intake',approach,'pulse')],
           release=[source('one-handed-void-incision',slash,'sweep',speed=.69)],
           impact=[cue('rear-cut-residual-flint',grit,'shatter'),cue('rear-cut-lit-seam',rift(.74,.33),'recoil')],
           particles=[('cast','dragon_breath',2),('impact','spore',4)])
    assign(scenes,hero,'borrow','claw','benefit','fracture',
           'Violet fingers contract over channelled stone; the actual carry lease displays the finished brick.',
           wind=[source('two-reaching-grip-fingers',stone_grip(),'grow')],
           release=[source('mortar-drawn-between-palms',grit,'rise',scale=(.8,.7,.8))],
           impact=[cue('removed-wall-mortar-sift',grit,'fall')],
           particles=[('cast','ash',3),('impact','ash',3)],tail=0)
    assign(scenes,hero,'hurl','claw','control','fracture',
           'A mortared violet brick tumbles with the real projectile; the seams break open at confirmed impact.',
           wind=[source('tucked-elbow-brick-grip',stone_grip(),'recoil')],
           release=[source('mason-fingers-unclasp',stone_grip(),'shatter')],
           flight=[cue('engraved-flight-brick',stone(),'spin',axis='x',speed=.65,scale=(1.15,1.15,1.15))],
           impact=[cue('split-ashlar-and-mortar',contact_chips(('#827086','#AB96AE','#C8ADCD'),7,.13,.23),'shatter'),
                   cue('fracture-opening-on-contact',rift(.43,.18),'grow',duration=.67)],
           particles=[('cast','ash',2),('projectile','spore',1),('impact','ash',6)])

    # Both images belong to the server. All post-input graphics below are
    # momentary, world-fixed folds; they cannot trail a concealed actor.
    for key,reverse in [('afterimage',False),('return_image',True)]:
        direction=-1 if reverse else 1
        assign(scenes,hero,key,'body','benefit','weave',
               'An anchored fold draws in at the original image.' if reverse else
               'A stationary split sheds tiny glass slivers beside the costume echo left at the origin.',
               wind=[cue('anchor-thread-braces' if reverse else 'cloth-seam-pinches',rift(.34,.13,True),
                         'pulse',offset=(0,.42,0))],
               release=[cue('anchor-fold-closing' if reverse else 'departure-fold-opens',rift(.87,.19,True),
                            'recoil' if reverse else 'shatter',rotation=(0,0,direction*24),offset=(0,.48,0))],
               impact=[cue('seal-tucks-in' if reverse else 'echo-edge-flakes',rift(.31,.14) if reverse else grit,
                           'recoil' if reverse else 'fall')],particles=[],cast=7,hit=7,tail=0)
    assign(scenes,hero,'court','feet','control','fracture',
           'Bent void masonry propagates through three connected fault lines inside the stationary marked court.',
           wind=[source('foundation-splinter-underfoot',rift(.43,.18,True),'grow')],
           release=[source('split-foundation-cornerstones',grit,'shatter',scale=(1.35,1,1.35))],
           field=[layer('three-joined-court-faults',court_faults(),'pulse','field',speed=.32)],
           impact=[cue('mark-drawn-into-crack',rift(.62,.17,True),'recoil')],
           particles=[('cast','spore',5),('impact','dragon_breath',2)],cast=11,hit=9,ult=True)
    assign(scenes,hero,'frenzy_step','claw','attack','weave',
           'Paired crossing rakes accelerate out of the court step and close like shears on its marked victim.',
           wind=[source('court-claw-double-tension',rift(.54,.18,True),'recoil')],
           release=[source('crossing-court-shears',rift(.95,.47,True),'sweep',speed=1.15)],
           impact=[cue('paired-terminal-blade-folds',rift(.78,.36,True),'shatter')],
           particles=[('cast','spore',2),('impact','dragon_breath',4)],cast=7,hit=8)
    carry=scenes['statuses']['enderman_cargo_060']
    carry['stages']['field']=[layer('carried-coursed-void-brick',stone(),'still','actor',offset=(.28,1.05,.38),
                                    scale=(1.15,1.15,1.15))]


def furnace_tear(salvo=False):
    m = Mesh('#986754')
    # A transparent hot teardrop in an open ceramic casing. The shell's
    # exterior radius is .255 before the existing artistic 1.5 multiplier.
    for i in range(5):
        a=math.tau*i/5
        x,y=math.cos(a),math.sin(a)
        path=[(x*.054,y*.054,-.30),(x*.207,y*.207,-.095),
              (x*.230,y*.230,.07),(x*.12,y*.12,.18),(x*.048,y*.048,.205)]
        m.tube(path,.025,'#B7795B' if i%2 else '#875A51')
        m.line(path[1:4],.012,'#EF9D70','energy',.78)
    m.shard(0,0,-.035,.265,.27,.50,'#F39B6F','glass',.82)
    m.shard(0,0,.024,.14,.155,.40,'#FFD79B','energy',.83)
    if salvo:
        m.tube([(-.15,.095,-.11),(0,.19,-.23),(.15,.095,-.11)],.032,'#D08A60')
    return m


def hot_jowls():
    m=Mesh('#BD8B7B')
    for s in (-1,1):
        p=[(s*.22,.14,-.07),(s*.115,.10,.03),(s*.07,-.025,.19),(0,-.035,.22)]
        m.tube(p,.033)
        m.line(p[1:],.024,'#F9B082','energy',.82)
    return m


def draft(exhale=True):
    m=Mesh('#B3AFBC','smoke',.38)
    for s in (-1,1):
        points=[(s*.11,-.03,-.06),(s*.21,-.11,.095),(s*.31,-.07,.22),
                (s*.34,.035,.34),(s*.26,.115,.40)]
        if not exhale: points=[(x,-y,-z) for x,y,z in points]
        m.tube(points,.043)
        m.line(points[1:],.018,'#DAE6D9','energy',.59)
    return m


def burst(smoke):
    m=Mesh('#967A85' if smoke else '#CA8766')
    for i in range(6):
        a=i*2.39996
        x,z=math.cos(a),math.sin(a)
        m.shard(x*.16,.09+(i%3)*.035,z*.16,.07,.135,.06,
                '#B2A6AF' if smoke else '#BD795B',rotation=(i*30,i*51,27))
        path=[(x*.12,.10,z*.12),(x*.27,.21,z*.25),(x*.35,.29,z*.39),
              (x*(.35 if smoke else .46),.48 if smoke else .31,z*.43)]
        m.tube(path,.041 if smoke else .028,'#AA97A5' if smoke else '#FAA067',
               'smoke' if smoke else 'energy',.59 if smoke else .79)
        if i%2==0:
            m.line(path[1:3],.014,'#E3BECF' if smoke else '#FFDE98','energy',.69)
    return m


def ghast(scenes):
    hero='ghast'
    # The real and decoy fireball are intentionally indistinguishable until
    # contact, including the anticipation pose, accents, release, and trail.
    for key in ('tear','feint'):
        fake=key=='feint'
        assign(scenes,hero,key,'mouth','attack','ember',
               'The identical ceramic tear opens into a blind ash plume.' if fake else
               'Heat gathers between the lips, followed by a real ceramic tear and a fiery shattering core.',
               wind=[source('two-hot-lip-seals',hot_jowls(),'pulse')],
               release=[source('expelled-hot-breath',hot_jowls(),'recoil',speed=1.12)],
               flight=[cue('ceramic-tear-on-authoritative-flight',furnace_tear(),'spin',axis='z',speed=.36,scale=(1.5,1.5,1.5))],
               impact=[cue('blinding-ash-opens' if fake else 'ember-shell-opens',burst(fake),'billow' if fake else 'shatter')],
               particles=[('cast','smoke',2),('projectile','flame',1),('impact','smoke' if fake else 'flame',6)])
    assign(scenes,hero,'updraft','body','benefit','current',
           'Two opalescent ribbons slip past the flanks and separate into cool mist; the ethereal body remains open.',
           wind=[source('mantle-draws-in',draft(False),'recoil',scale=(1.25,1.25,1.25))],
           release=[source('exhaled-ectoplasm-skirts',draft(),'billow',scale=(2,2,2))],
           impact=[cue('trailing-ectoplasm-curls',draft(),'flutter',alpha=.72)],
           particles=[('cast','cloud',5),('impact','bubble_pop',2)],cast=11,tail=0)
    m=Mesh('#CDB5AD','smoke',.5)
    for s in (-1,1):
        p=[(s*.11,.13,-.05),(s*.34,.17,-.22),(s*.56,.10,-.31),(s*.80,.08,-.22)]
        m.tube(p,.034).line(p[1:],.013,'#F2BD9D','energy',.64)
    assign(scenes,hero,'salvo','mouth','attack','ember',
           'The jaw compresses before each real artillery tear; paired exhaust folds roll outward on the repulse lease.',
           wind=[source('bombardment-mouth-valves',hot_jowls(),'pulse',scale=(1.45,1.3,1))],
           release=[source('compressed-mouth-exhaust',draft(),'shatter',scale=(1.5,1.4,1.7))],
           flight=[cue('jacketed-salvo-tear',furnace_tear(True),'spin',axis='z',speed=.52,scale=(1.5,1.5,1.5))],
           field=[layer('repeating-paired-backwash',m,'wave','field',speed=.74)],
           impact=[cue('bombardment-fire-and-spall',burst(False),'shatter',scale=(1.28,1.1,1.28))],
           particles=[('cast','flame',3),('projectile','smoke',1),('impact','flame',6)],cast=11,hit=11,ult=True)


def optics(spread=.22):
    # Six individual diamond lenses open around the flat forward-facing eye.
    m=Mesh('#82B7A9','glass',.78)
    for i in range(6):
        a=math.tau*i/6
        x,y=math.cos(a)*spread,math.sin(a)*spread
        m.shard(x,y,0,.078,.144,.057,rotation=(0,0,math.degrees(a)-90))
        m.line([(x*.83,y*.83,.024),(x,y,.044),(x*1.14,y*1.14,.018)],
               .014,'#B4ECDA','energy',.83)
    return m


def ray(prism):
    # A link has unit-space width; a ricochet scales width and signed Z to
    # the authoritative segment. Extents at both ends stay exactly -1/+1.
    m=Mesh('#66A5A3','glass',.64)
    extent=.19 if prism else .065
    for side in (-1,1):
        thread=[(side*extent*.2,0,-1),(side*extent,.035,-.55),
                (side*extent*.5,-.025,.04),(side*extent,.024,.55),(side*extent*.2,0,1)]
        m.tube(thread,.019 if prism else .013)
        m.line(thread,.012,'#99E7DA','energy',.68)
    m.tube([(0,0,-1),(0,0,1)],.049 if prism else .028,
           '#65DACB' if prism else '#64DADB','energy',.76)
    m.line([(0,.014,-1),(0,.014,1)],.019 if prism else .012,
           '#EDD997' if prism else '#C4EEE9','energy',.87)
    return m


def quills(normalized=False):
    m=Mesh('#CA8D5C')
    for i in range(10 if normalized else 5):
        a=math.tau*i/(10 if normalized else 5)
        x,z=math.cos(a),math.sin(a)
        d=(.80 if normalized else .29)+.027*(i%3)
        path=[(x*d*.33,.12,z*d*.33),(x*d*.56,.18,z*d*.56),
              (x*d*.78,.23,z*d*.78),(x*d,.22,z*d)]
        m.tube(path[:3],.027 if normalized else .032,'#BC855D')
        m.line(path,.021,'#ECB16D','energy',.78)
        m.shard(x*d*.79,.225,z*d*.79,.054,.19,.06,'#E0AB79',
                rotation=(65,90-math.degrees(a),0))
    return m


def guardian(scenes):
    hero='guardian'
    splash=contact_chips(('#7EC5C3','#A6DCD3','#849E99'),5,.055,.12)
    assign(scenes,hero,'thread','eye','attack','current',
           'The eyelid lenses converge into a thin, sustained filament linking the actual single eye and locked target.',
           wind=[source('thread-iris-closes',optics(.19),'recoil')],
           release=[source('single-eye-aperture',optics(.14),'pulse')],
           field=[layer('one-ocular-filament-to-live-target',ray(False),'still','link',sourceSocket=True,noTail=True)],
           impact=[cue('crackling-water-contact',splash,'shatter')],
           particles=[('cast','bubble_pop',3),('impact','electric',2)],tail=0)
    assign(scenes,hero,'flick','eye','benefit','current',
           'Six green optical plates open like an aperture and remain focused around the eye for its real status.',
           wind=[source('six-lenses-unfurl',optics(.15),'grow')],
           release=[source('eye-lens-turn-and-seat',optics(.24),'spin',axis='z',speed=1.3)],
           impact=[cue('focus-glints-settle',optics(.125),'pulse',alpha=.65)],
           particles=[('cast','bubble_pop',4)],cast=8,hit=7,tail=0)
    assign(scenes,hero,'scale','body','control','ripple',
           'Amber barbs raise along the fish and unseat as one outward fan across the actual repulse radius.',
           wind=[source('body-quills-cock',quills(),'recoil')],
           release=[source('bronze-spines-uncurl',quills(),'grow')],
           field=[layer('physical-radial-quill-fan',quills(True),'grow','field')],
           impact=[cue('quill-tip-flecks',contact_chips(('#BC8359','#F2B677','#A5C6AF')),'shatter')],
           particles=[('cast','splash',4),('impact','crit',3)])
    assign(scenes,hero,'prism','eye','attack','current',
           'A faceted eye splits the spectrum within each confirmed reflection segment, with a brief watery contact spray.',
           wind=[source('compound-iris-intake',optics(.25),'spin',axis='z',speed=.86)],
           release=[source('ocular-prism-emission',optics(.30),'recoil')],
           field=[layer('single-server-reflection-segment',ray(True),'still','field',pitch=True)],
           impact=[cue('refracted-mineral-spall',splash,'shatter',scale=(1.5,1.5,1.5))],
           particles=[('cast','splash',4),('impact','electric',3)],cast=10,hit=9,ult=True)
    focus=scenes['statuses']['guardian_focus_v8']
    focus['stages']['field']=[layer('six-live-focus-lenses',optics(.24),'pulse','actor',
                                     offset=(0,1.15,.35),speed=.56)]


def gauntlet(right=True):
    s=1 if right else -1
    m=Mesh('#A1A6A3')
    m.shard(s*.045,-.045,-.035,.32,.37,.35,'#A9ADA7',rotation=(-18,0,s*11))
    path=[(-s*.12,-.13,-.11),(s*.10,-.10,-.06),(s*.16,.04,.12),
          (s*.12,.13,.17)]
    m.tube(path,.042,'#7A847B')
    for i in range(3):
        x=s*(i-1)*.083
        m.shard(x,.13,.105,.10,.102,.14,'#CCC7AA',rotation=(22,0,s*6))
    m.line(path[1:],.022,'#E2BD85','energy',.76)
    return m


def hammer_trail():
    m=Mesh('#AEA48D')
    # A curved uppercut runs upward inside the cone, not around a flat disc.
    for side in (-1,0,1):
        path=[(side*.075,-.35,.12),(side*.16,-.11,.33),(side*.25,.10,.56),
              (side*.31,.43,.70),(side*.31,.74,.71)]
        m.tube(path[1:4],.025,'#C2B79B','solid')
        m.line(path,.038 if side==0 else .023,'#EEB976','energy',.71)
        if side!=0:
            m.shard(side*.20,.03,.48,.053,.19,.08,rotation=(-31,0,-side*20))
    return m


def poppy(opening):
    m=Mesh('#76915F')
    top=.30 if opening else .19
    m.tube([(0,-.16,-.03),(-.015,.045,0),(0,top,0)],.028)
    m.shard(-.065,.01,.015,.12,.07,.07,'#A3B981',rotation=(0,0,-34))
    for i in range(4):
        a=math.tau*(i+.15)/4
        r=.085 if opening else .033
        x,z=math.cos(a)*r,math.sin(a)*r
        m.shard(x,top+.03,z,.13,.11,.08,'#CE7966' if i%2 else '#CB6958',
                rotation=(30 if opening else 12,-math.degrees(a),0))
        m.line([(x*.36,top+.028,z*.36),(x,top+.067,z)],.013,'#E7BC85','energy',.78)
    return m


def shield_plate(side):
    m=Mesh('#A9B4A2')
    # The two barriers read as worn forearm guards. A space between the
    # plates lets the protected hero and actual projectile contact show.
    x=side*.39
    m.shard(x,.86,.08,.24,.54,.15,rotation=(12,side*12,side*-18))
    edge=[(x-side*.045,.61,.15),(x+side*.09,.77,.15),(x+side*.05,1.07,.13),
          (x-side*.08,1.09,.13)]
    m.tube(edge,.028,'#89917F')
    m.line(edge,.018,'#BCDFA2','energy',.81)
    m.shard(x+side*.045,.96,.165,.09,.11,.04,'#C78670',rotation=(8,0,side*25))
    return m


def rivet_vines():
    m=Mesh('#7E956F')
    for s in (-1,1):
        p=[(s*.24,-.18,-.06),(s*.15,-.07,.01),(s*.19,.03,.09),
           (s*.11,.14,.08),(s*.07,.22,.06)]
        m.tube(p,.025)
        m.line(p[1:],.010,'#BBE190','energy',.81)
        m.shard(s*.17,.065,.10,.09,.12,.045,'#B1BE91',rotation=(20,0,-s*34))
        m.shard(s*.076,.21,.075,.077,.07,.09,'#D4BE94')
    return m


def forge_fracture():
    m=Mesh('#AA9B81')
    for a in (.2,1.75,3.5,5.05):
        x,z=math.cos(a),math.sin(a)
        p=[(.1*x,.04,.1*z),(.29*x+.035*z,.105,.29*z-.035*x),
           (.52*x-.04*z,.07,.52*z+.04*x),(.78*x,.025,.78*z)]
        m.tube(p,.016,'#9A9484')
        m.line(p[:3],.018,'#DCA664','energy',.76)
        m.shard(p[2][0],.084,p[2][2],.08,.16,.13,rotation=(17,math.degrees(a),-16))
    return m


def iron_golem(scenes):
    hero='iron_golem'
    metal=contact_chips(('#C4C5AF','#B09D82','#8B988E'),6,.081,.16)
    assign(scenes,hero,'uppercut','claw','attack','fracture',
           'An iron fist compresses before the delayed cone; warm knuckle planes sweep up into the confirmed knock-up.',
           wind=[source('compressed-iron-knuckles',gauntlet(),'recoil')],
           release=[source('knuckle-plate-lifts',gauntlet(),'rise')],
           field=[layer('rising-knuckle-crescent',hammer_trail(),'grow','field')],
           impact=[cue('iron-scale-knockup-spall',metal,'shatter')],
           particles=[('cast','crit',3),('impact','crit',5)],cast=10,hit=10)
    assign(scenes,hero,'poppy','claw','benefit','weave',
           'A folded poppy opens in the palm; actual shield recipients wear iron guard plates and a living flower.',
           wind=[source('poppy-bud-under-hand',poppy(False),'grow')],
           release=[source('palm-poppy-in-bloom',poppy(True),'rise')],
           impact=[cue('recipient-budding-leaves',rivet_vines(),'grow',role='benefit')],
           particles=[('cast','wax',4),('impact','spore',3)],cast=11,hit=9,tail=0)
    assign(scenes,hero,'repair','claw','attack','fracture',
           'A hard ground punch fractures the floor; warm replacement rivets and green tendrils return to the caster afterward.',
           wind=[source('ground-hammer-draws-back',gauntlet(False),'recoil')],
           release=[source('heavy-ground-hammer',gauntlet(False),'recoil',duration=.48),
                    source('caster-only-repair-rivets',rivet_vines(),'rise',delay=.42,role='benefit')],
           field=[layer('impact-buckled-ground-plates',forge_fracture(),'grow','field')],
           impact=[cue('hammer-contact-metal-spall',metal,'shatter')],
           particles=[('cast','crit',3),('impact','ash',4)],cast=12,hit=10)
    vise=Mesh().extend(shield_plate(-1)).extend(shield_plate(1))
    vise.line([(-.36,.77,.13),(-.27,.71,.19),(-.18,.69,.20)],.025,'#B2D0C9','energy',.8)
    vise.line([(.36,.77,.13),(.27,.71,.19),(.18,.69,.20)],.025,'#B2D0C9','energy',.8)
    assign(scenes,hero,'watch','claw','control','hex',
           'Two open forearms clamp on the single restrained victim; each pressure pulse releases flecks of iron.',
           wind=[source('forearm-vise-cocks',gauntlet(),'recoil')],
           release=[source('cast-iron-vise-closes',gauntlet(False),'grow')],
           field=[layer('paired-forearms-on-locked-target',vise,'pulse','target',
                        offset=(0,-.62,0),speed=.92,noTail=True)],
           impact=[cue('suppression-pressure-rivets',metal,'shatter',scale=(.72,.74,.72))],
           particles=[('cast','crit',3),('impact','crit',2)],cast=10,hit=8,tail=0,ult=True)

    shields=scenes['heroShields'][hero]
    shields['projectile']['features']=['Two independent projectile interceptions wear open riveted iron forearm plates.']
    shields['projectile']['stages']['field']=[cue('left-projectile-bracer',shield_plate(-1)),
                                             cue('right-projectile-bracer',shield_plate(1))]
    shields['universal']['features']=['A blooming poppy and green rivet vines mark the actual shield recipient.']
    shields['universal']['stages']['field']=[cue('shoulder-poppy',poppy(True),'flutter',offset=(-.28,1.15,.15)),
                                            cue('living-rivet-vines',rivet_vines(),'pulse',offset=(-.28,.99,.14))]


def passives(scenes):
    # These traits have no discrete skill release. Preserve their true event/HUD
    # presentations and make an accidental passive cast or impact draw nothing.
    for hero, key, reason in (
        ('enderman', 'gaze', 'The real target mark lease owns its cut-glass sign. Actual energy gains use benefit feedback.'),
        ('enderman', 'rift_return', 'Cooldown return trails are emitted by successful reductions on the actual beneficiary.'),
        ('ghast', 'return_to_sender', 'The first qualifying object impact emits resource return feedback for the actual positive mana delta.'),
        ('iron_golem', 'cracks', 'The four crack thresholds follow the server golem_damage_stage HUD, including recovery and passive break.'),
    ):
        value = scenes['skills'][hero][key]
        value.update(hidden=True, reason=reason, features=[reason], stages={})
        value.pop('visual', None)

    # This belongs to the real marked target, and is retired by the actual
    # status expiration/cleanse. A tiny cut crystal leaves the nameplate clear.
    mark = Mesh('#956CB0').shard(0,0,0,.055,.18,.039,rotation=(0,0,-21))
    mark.line([(-.081,-.12,.018),(-.034,-.018,.021),(.009,-.032,.024),(.079,.137,.017)],
              .018,'#D1AFE8','energy',.8)
    stamp = scenes['statuses']['enderman_offended_060']
    stamp.update(features=['One narrow violet cleft on the confirmed target for the real mark lease.'])
    stamp['stages']['field']=[cue('confirmed-rift-mark',mark,billboard=True)]

    # Damage from quill already emits CUE_IMPACT at the actual assailant.
    barb=Mesh('#BA875D').tube([(0,-.075,-.11),(.025,-.025,-.04),(.051,.078,.10)],
                             .029,'#C29776')
    barb.shard(.052,.087,.115,.083,.21,.07,'#DEAE76',rotation=(51,12,-18))
    barb.line([(.011,-.06,-.095),(.034,.008,-.005),(.071,.15,.178)],
              .017,'#EFBD8B','energy',.82)
    trait=scenes['skills']['guardian']['quill']
    stages={stage:[] for stage in STAGES}
    stages['impact']=[cue('confirmed-counter-quill-tip',barb,'shatter')]
    trait.update(impactOnly=True,features=['One short bronze quill splinter at the confirmed attacker on retaliation.'],
                 stages=stages,visual={'impactTicks':7, 'layered':True,
                                       'particles':{'impact':{'type':'bubble_pop','count':2}}})


def apply(scenes, catalog):
    for design in (enderman, ghast, guardian, iron_golem):
        design(scenes)
    passives(scenes)
    return scenes
