"""Heavy repeating crossbow. Angles in degrees, positions in model pixels (+Y down).
The receiver and the sliding fore-grip are a closed chain shared by both arms.
Projectiles detach at the release transform, not at the next recoil pose.
"""
from math import sin,cos,pi,tau
from functools import lru_cache
from motions.archery import (angles,rot,compose,inv,apply,add,sub,mul,mix,
                             ramp,window,chain,limited,length)
from motions.skeleton_gaits import _legs,_step
from motions.skeleton_reactions import _world,_place
from motions import pillager_fx,pillager_kit,pillager_drum
from weapons import _bone,_block,_taper,pose as strings

SHOTS={
    'attack':((.225,'scatter'),),'hip':((.2,'scatter'),),'last':((.35,'last'),),
    'barrage':((.25,'scatter'),(1.,'scatter'),(1.75,'scatter'),(2.5,'last')),
    'slide_attack':((.825,'scatter'),),'q':((.425,'q'),),
    'r':((1.65,'shell'),(2.45,'shell'),(3.3,'shell'),(4.3,'finale')),
    'fire':((.125,'shell'),),'finale':((.325,'finale'),)
}
GAITS={
    # contact, footprint, heel rise, lean, pelvic swing, weight transfer
    'walk':(.63,3.2,1.65,6.,8.,.78),'move':(.42,3.65,3.12,13.,12.,.61),
    'sprint':(.33,3.8,3.7,22.,16.,.42),'side':(.49,1.86,2.4,11.,5.,.72)
}
HIDE=[0,0,0,0,0,0,.001,.001,.001]

def equip(b):
    # Seat the pivots inside the pauldrons and taper the long cuffs.
    for side,sign in [('right',-1),('left',1)]:
        b[side+'_arm']['offset']=[6.35*sign,-8,-1.43]
        # Padded shoulder gussets bridge the protracting arm sockets and chest.
        chest=b['chest']['boxes']
        _taper(chest,'#493636',(3.46*sign,-8.38,-.69),(6.52*sign,-8.1,-1.83),3.29,2.15)
        _taper(chest,'#792f2b',(3.78*sign,-8.95,-1.93),(6.28*sign,-8.7,-2.65),.66,.35)
        _block(chest,'#c19665',4.43*sign,-8.91,-2.43,.36,.36,.28)
        for part,girth,ratio in [('arm',.81,1.105),('forearm',.72,1.21),('hand',.81,1.)]:
            for box in b[side+'_'+part]['boxes']:
                box['v']=[(x*girth,y*ratio,z*girth) for x,y,z in box['v']]
        # Boot leather and laces follow the foot around the ankle.
        shin=b[side+'_shin']['boxes']
        for box in shin[2:]:box['v']=[(x,y-4,z) for x,y,z in box['v']]
        b[side+'_foot']['boxes'].extend(shin[2:])
        del shin[2:]
        boot=b[side+'_foot']['boxes'][3]
        boot['v']=[(x,max(y,-1.88),z) for x,y,z in boot['v']]
        thigh=b[side+'_leg']['boxes'][0]
        thigh['v']=[(x*.93,y,z) for x,y,z in thigh['v']]
        b[side+'_forearm']['offset'][1]=5.91
        b[side+'_hand']['offset'][1]=4.93
    parts=b['weapon']['boxes']
    # A raised shoulder stock leaves room under the rail for the wrist.
    for i in (3,4):
        parts[i]['v']=[(x*.79,y*.78,z*.44-2.05) for x,y,z in parts[i]['v']]
    for i in (31,32,33,34,35):
        parts[i]['v']=[(x,y,z+.36) for x,y,z in parts[i]['v']]
    # The metal rails end at the breech. The stock sits above the wrist.
    parts[5]['v']=[(x,max(y,-.46),min(z,-1.33)) for x,y,z in parts[5]['v']]
    parts[15]['v']=[(x,y,min(z,-1.7)) for x,y,z in parts[15]['v']]
    for i in (7,9,10,12,28):
        parts[i]['v']=[(x,max(.51,y) if i!=28 else min(2.31,y),z-.15) for x,y,z in parts[i]['v']]
    for i in (0,1,2):
        parts[i]['v']=[(x,y*.7,z*.86) for x,y,z in parts[i]['v']]
    # A shallower recurve keeps the tips in front of the supporting arm.
    # Lengthen the forward rail. Nothing behind the support hand moves.
    for part in parts[5:27]:
        part['v']=[(x,y+3.2*ramp(y,6.6,7.8),z) for x,y,z in part['v']]
    for part in parts[62:]:
        part['v']=[(.92*x,12.0+(y-8.8)*.57,z) for x,y,z in part['v']]
    for s in ('right','left'):
        cord=b['bow_string_'+s]
        x,y,z=cord['offset']
        cord['offset']=[x*.92,12.0+(y-8.8)*.57,z]
        for box in cord['boxes']:
            box['v']=[(.92*x,y,z) for x,y,z in box['v']]
    pillager_drum.equip(b)
    lever=_bone(b,'lever')
    lever.extend(parts[31:36])
    del parts[31:36]
    _block(lever,'#c0894f',0,5.8,.54,1.7,1.72,.32)
    for side in (-1,1):
        _block(lever,'#e2b778',side*.83,5.8,.16,.12,1.86,.96)
    pillager_kit.equip(b)
    for part in b['arrow']['boxes']:
        part['v']=[(x,y+3.2*ramp(y,4,8),z) for x,y,z in part['v']]
    pillager_drum.equip_darts(b)
    shell=_bone(b,'bolt_heavy')
    _block(shell,'#52312b',0,6.95,0,.57,13.9,.57)
    _block(shell,'#d33629',0,11.45,0,1.14,4.1,1.14)
    for sign in (-1,1):
        _taper(shell,'#e24a31',(sign*.91,7.54,0),(sign*.42,10.31,0),.46,.35)
        _taper(shell,'#ffc060',(0,7.54,sign*.9),(0,10.31,sign*.45),.39,.31)
    for y in (9.65,11.75,13.35):
        _block(shell,'#f8b34b',0,y,0,1.28,.32,1.28)
    _taper(shell,'#ffe7a1',(0,13.55,0),(0,16.,0),1.52,.05)
    tin=_bone(b,'smoke_ball','root')
    _block(tin,'#393139',0,0,0,1.9,2.75,1.9)
    for y in (-1.12,1.12):_block(tin,'#cfa05a',0,y,0,2.15,.37,2.15)
    _block(tin,'#8d4428',0,-1.67,0,1.03,.72,1.03)
    _block(tin,'#f8682d',0,-2.1,0,.41,.44,.41)
    _block(tin,'#bb4030',0,0,0,2,1,2)
    pillager_fx.equip(b)
    _release.cache_clear()

def stance(key,t,duration):
    """Author the weight, sight line and receiver in one continuous control space."""
    u=t/duration
    if u>=1 and key in ('idle','move','walk','sprint','strafe_l','strafe_r','aim','track','ready'):u=0.
    p=tau*u
    s,c=sin(p),cos(p)
    W=lambda a,b,c,d:window(t,a,b,c,d)
    R=lambda a,b:ramp(t,a,b)
    # Turn, lean, bank, pelvis, stance. Right hand is on the trigger.
    turn,lean,roll,hip,down,shift,drift,spread,step=29.,7.,0.,10.,1.26,0.,0.,1.06,1.9
    yaw,nod,tilt=-3.,4.,0.
    grip=(-4.15,4.7,-6.46)
    pitch,heading,cant=-68.,-46.,12.
    kick=braced=kneel=throw=reload=load=pump=fall=spin=travel=jerk=look=0.
    hand=None
    gait=None
    if key in ('idle','ready'):
        if key=='idle':
            look=window(u,.07,.26,.33,.54)-.8*window(u,.56,.73,.81,.98)
            body=window(u,.14,.32,.36,.58)-.8*window(u,.62,.8,.85,1)
            breath=sin(2*p)
            yaw+=26*look
            turn+=6*body
            heading+=6*body
            shift+=.58*s
            nod+=2*breath-3*look
            roll+=2*s
            lean+=1.35*breath
            down+=.17*breath
            grip=add(grip,(.15*s,-.3*breath,.17*s))
            cant+=3*s
            pitch+=2*breath
        else:
            turn,lean,hip,step=35+1.8*s,10+1.2*s,15,2.5
            shift,down=.4*s,1.96+.2*s
            pitch,heading,cant=-82+1.8*s,-16+3*s,5+2*s
            grip=(-3.85,3.65-.2*s,-6.27)
            yaw,nod=4*sin(2*p),6+s
    elif key in GAITS or key.startswith('strafe'):
        direction={'strafe_l':1,'strafe_r':-1}.get(key,0)
        kind='side' if direction else key
        ct,rad,lift,lean,arc,weight=GAITS[kind]
        phase=(u+(.5 if direction<0 else 0))%1
        a=tau*(phase-ct*.5+.25)
        sway,bounce=sin(a),-cos(2*a)
        hip=arc*cos(a)-direction*10
        turn=(31 if direction else 24)-(4 if direction else 7.6)*cos(a-.21)
        lean+=2.1*sin(2*a-.38)
        shift=weight*sway
        roll=3.3*sin(a-.28)+direction*6
        down={'walk':1.2-.31*bounce,'move':1.58+.55*bounce,'sprint':1.65+.74*bounce,'side':2.41+.48*bounce}[kind]
        drift=.18*sin(2*a)
        yaw,nod,tilt=-direction*8+3*sin(a-.7),3+2*sin(2*a-.83),.24*roll
        grip=(-4.35+.35*cos(a), (3.55 if direction else 4.32)+.6*sin(2*a-.98),-6.55+.4*cos(a-.62))
        heading=(-19 if direction else -47)+5.8*cos(a-.37)
        pitch=(-82 if direction else -67)+3.4*sin(2*a-.8)
        cant=(7 if direction else 15)+5*sway
        gait=(kind,direction,phase,ct,rad,lift)
        jerk=sin(a-.96)
    elif key in ('r','deploy','aim','track','fire','finale','stow','cancel'):
        stage,clock=pillager_kit.phase(key,t,duration)
        maintenance=0.
        kneel=1.
        if stage=='mount':
            kneel=.24*ramp(clock,0,.54)+.76*ramp(clock,1,1.35)
            maintenance=window(clock,0,.42,1.016,1.35)
        elif stage=='unmount':
            kneel=1-.76*ramp(clock,0,.32)-.24*ramp(clock,.75,1.27)
            maintenance=window(clock,0,.311,.83,1.23)
        scan=24*sin(p)**3 if key=='track' else 0.
        if key=='r':
            scan=-17*W(1.36,1.586,1.758,2.275)+9*W(1.84,2.334,2.57,3.12)+19*W(2.62,3.162,3.45,4.17)-6*W(3.53,4.165,4.53,5)
        braced=kneel
        step+=2.1*kneel
        down+=3.94*kneel
        hip+=kneel*14+scan*.34
        shift+=.78*kneel
        drift-=.55*kneel
        turn+=13*kneel+scan*.94
        lean+=7*kneel
        roll-=4*kneel
        yaw+=3*kneel+scan
        nod+=3*kneel
        tilt-=5*kneel
        grip=mix(grip,(-3.2,4.12,-6.82),kneel)
        pitch-=22*kneel
        heading=heading*(1-kneel)
        cant*=1-kneel
        if maintenance:
            grip=mix(grip,(-6.5,4.6,-6.4),maintenance)
            pitch+=(-87-pitch)*maintenance
            heading+=(-75-heading)*maintenance
            cant+=(58-cant)*maintenance
            turn+=(10-turn)*maintenance
            yaw-=26*maintenance
            nod+=16*maintenance
        if key=='aim':
            grip=add(grip,(0,-.18*s,0))
            lean+=1.4*s
            pitch+=1.1*s
        if scan:
            grip=apply(rot(y=scan),grip)
            heading+=scan
        if key in ('r','finale'):
            crush=W(3.62,4.18,4.3,4.45) if key=='r' else W(0,.24,.325,.46)
            lean+=4*crush
            nod+=3*crush
            roll-=3.5*crush
        if key in ('r','stow','cancel'):
            load=W(duration-.465,duration-.33,duration-.28,duration-.06)
            pump=load
    elif key in ('attack','hip','last','barrage','q','slide_attack','e','reload','inspect','taunt'):
        for at,mode in SHOTS.get(key,()):
            dt=t-at
            hipfire=key=='hip' or (key=='barrage' and at==1.)
            big=mode in ('last','q')
            start=min(at, .39 if big else .215)
            end=.495 if not big or key=='barrage' else (.88 if key=='q' else .8)
            aim=window(dt,-start,-.035,.105,end)
            settle=window(dt,-start,-.08,.14,end+.025)
            braced+=aim
            turn+=(6 if hipfire else 12)*aim
            hip+=8*settle
            down+=(1.3 if big else .67)*settle
            step+=(1.05 if big else .55)*settle
            lean+=(6 if big else 3.5)*settle
            shift+=(.56 if not hipfire else -.68)*settle
            roll+=(-11 if hipfire else -3)*aim
            nod+=4*aim
            yaw+=3*aim
            tilt+=(-6 if hipfire else -4)*aim
            grip=mix(grip,(-3.6,5.25,-6.52) if hipfire else (-3.2,4.12,-6.82),aim)
            heading*=1-aim
            pitch-=22*aim
            cant+=((26 if hipfire else 0)-12)*aim
            if mode!='last':pump+=window(dt,.155,.275,.31,.465)
        if key in ('e','slide_attack'):
            slide=W(0,.22,.45,.8 if key=='slide_attack' else 1.1)
            down+=3.94*slide
            hip+=16*slide
            turn+=8*slide
            step+=3.36*slide
            shift+=.65*slide
            roll-=10*slide
            lean+=(15*W(0,.125,.16,.34)-13*W(.17,.32,.41,.67))
            travel=-6*W(.125,.49,.525,duration)
            grip=mix(grip,(-4.2,3.95,-6.39),slide)
            heading+=14*slide
            pitch-=10*slide
            cant+=6*slide
            pump+=W(.165,.39,.415,.58)
            yaw-=12*W(0,.142,.255,.42)
            jerk=slide
        if key in ('reload','barrage','inspect','taunt'):
            sample=t-2.5 if key=='barrage' else t*1.9/duration
            load=window(sample,.175,.49,1.22,1.78)
            reload=window(sample,.35,.675,.99,1.28)
            pump+=window(sample,1.245,1.41,1.49,1.745)
            down-=.34*load
            turn-=12*load
            yaw+=16*load
            nod+=25*load
            roll+=5*load
            grip=mix(grip,(-4.48,5.48,-6.9),load)
            pitch-=15*load
            heading+=3*load
            cant+=9*load
            if key=='taunt':
                nod-=39*reload
                yaw-=30*reload
                tilt+=15*reload
                lean-=12*reload
                shift+=.95*load
            if key=='inspect':
                yaw+=13*reload*sin(2*p)
                tilt-=12*reload
    elif key=='w':
        throw=W(.025,.265,.82,1.175)
        wind=W(.04,.3,.31,.5)
        toss=W(.31,.5,.525,.97)
        turn-=25*wind-23*toss
        hip-=12*wind-14*toss
        yaw-=12*wind+15*toss
        roll+=6*wind-8*toss
        lean-=8*wind-12*toss
        nod+=5*wind-6*toss
        down+=.8*wind+.52*toss
        shift+=.9*toss
        step+=1.3*toss
        grip=mix(grip,(-7.82,5.38,-5.14),throw)
        heading+=47*throw
        pitch+=6*throw
        cant-=15*throw
        hand=mix((12.65,8.6,-5.4),(15.12,-4.38,1.76),wind)
        hand=mix(hand,(8.8,-2.65,-13.6),toss)
        hand=add(hand,mul((1.4,1.8,-2.9),W(.055,.155,.185,.28)))
        yaw-=20*W(.62,1.1,1.34,2.25)
    elif key in ('hurt','stun'):
        j=W(0,.1,.13,.45) if key=='hurt' else W(0,.225,1.32,1.9)
        jerk=j
        lean+=(-15 if key=='hurt' else 14)*j
        turn-=9*j
        shift-=.76*j
        roll+=(9 if key=='hurt' else 9*cos(2*p))*j
        nod+=(-16 if key=='hurt' else 23)*j
        tilt+=(14 if key=='hurt' else 16*sin(2*p))*j
        down+=1.42*j
        pitch+=10*j
        grip=add(grip,(0,.54*j,-.4*j))
    elif key in ('death','revive'):
        moment=t if key=='death' else 1.975*(1-u**1.33)
        collapse=ramp(moment,0,.52)
        fall=ramp(moment,.38,1.325)-.048*window(moment,1.325,1.415,1.425,1.65)
        down+=collapse*4.25
        turn-=13*collapse
        lean+=14*collapse
        nod+=28*collapse
        roll-=10*collapse
        tilt-=14*collapse
        shift-=.89*collapse
        step+=1.85*collapse
        grip=add(grip,(0,-1.25*collapse,-.35*collapse))
        if key=='revive':nod-=16*W(.1,.55,.88,1.625)
    elif key=='recall':
        look=W(0,.415,.88,1.34)
        spin=180*W(.46,1.525,2.33,3.44)
        yaw+=52*look-42*W(2,2.4,2.67,3.35)
        lean+=14*W(1.56,1.978,2.05,2.32)
        nod+=18*W(1.5,1.95,2.1,2.39)
        cadence=sin(spin*pi/90)
        down+=abs(cadence)*.5
        shift+=cadence
        turn+=8*cadence
        pitch-=10*W(.45,1,2.77,3.6)
    for at,mode in SHOTS.get(key,()):
        dt=t-at
        power={'scatter':1,'last':1.5,'q':1.36,'shell':1.22,'finale':1.96}[mode]
        kick+=window(dt,.025,.1,.11,.30 if power<1.45 else .43)*power
        jerk+=window(dt,.035,.135,.16,.42 if power<1.45 else .49)*power
    lean+=-6.6*kick+1.6*jerk
    turn-=2.9*kick
    roll+=3.2*kick
    nod-=3*jerk
    grip=add(grip,(-.24*kick,-.02*kick,-.065*kick))
    pitch-=8.4*kick-1.6*jerk
    cant+=2*kick
    return dict(hip=hip,lean=lean,turn=turn,roll=roll,shift=shift,down=down,drift=drift,
                nod=nod,yaw=yaw,tilt=tilt,spin=spin,travel=travel,kneel=kneel,gait=gait,
                slide=slide if key in ('e','slide_attack') else 0,spread=spread,step=step,
                pitch=pitch,heading=heading,cant=cant,braced=braced,pump=pump,grip=grip,
                throw=throw,hand=hand,reload=reload,load=load,kick=kick,jerk=jerk,fall=fall)

def body(b,key,t,duration):
    # Blend authored targets before solving both hands and planting the feet.
    stride=0
    if key=='to_run':
        if t<=2.76:return body(b,'cancel',t,3.5)
        phase=((t-duration)%.75)/.75
        if t>=3.4:return body(b,'move',phase*.75,.75)
        stride=ramp(t,2.76,3.4)
        v=stance('cancel',t,3.5)
        run=stance('move',phase*.75,.75)
        for name,x in v.items():
            if isinstance(x,(float,int)):v[name]=x+(run[name]-x)*stride
        v['grip']=mix(v['grip'],run['grip'],stride)
        v['down']-=2.12*stride*(1-stride)*v['kneel']
    else:
        v=stance(key,t,duration)
    hips=rot(y=v['hip'])
    chest=rot(v['lean'],v['turn'],v['roll'])
    pelvis=(v['shift'],v['down'],v['drift'])
    gaze=rot(v['nod'],v['yaw'],v['tilt'])
    out={'root':[0,v['spin'],0,0,0,v['travel']],
         'hips':[*angles(hips),*pelvis],
         'chest':angles(compose(inv(hips),chest)),
         'head':angles(compose(inv(chest),gaze))}
    k=v['kneel']
    if v['gait']:
        _legs(out,b,hips,pelvis,*v['gait'])
    else:
        for side,sign in (('right',-1),('left',1)):
            leg,shin,foot=(side+x for x in ('_leg','_shin','_foot'))
            joint=b[leg]['offset']
            raise_toe=(55*k+40*v.get('slide',0) if sign==-1 else 0)
            lift=0
            if key=='recall':
                lift=1.68*max(sign*sin(v['spin']*pi/45),0)
            x=joint[0]+sign*v['spread']
            z=-sign*v['step']+(4.15*k if sign==-1 else 0)
            if stride:
                d,h,angle,u=_step('move',(phase+(sign<0)*.5)%1,*GAITS['move'][:3])
                x+=stride*(joint[0]+sign*(.11+.45*sin(pi*u)**2)-x)
                z+=stride*(d-z)
                lift=h*stride
                raise_toe+=(angle-raise_toe)*stride
            tip=rot(raise_toe,-sign*(12-7*stride))
            sole=max(apply(tip,x)[1] for box in b[foot]['boxes'] for x in box['v'])
            goal=(x,12-sole-lift,z)
            pole=mix((sign*.43,0,-1),(sign*.2,1,-.37),k if sign==-1 else 0)
            if stride:pole=mix(pole,(.2*sign,0,-1),stride)
            chain(out,(leg,shin,foot),(6,4),sub(goal,add(apply(hips,joint),pelvis)),pole,tip,True)
            out[leg]=angles(compose(inv(hips),rot(*out[leg])))
    # Anchor both hands in shoulder space. Elbows swing outward under load.
    barrel=compose(rot(v['pitch'],v['heading']),rot(y=v['cant']))
    reach=.91*v['braced']
    # Drive the sliding grip and the support palm together along the rail.
    # The kit is latched at quarter kneel. Reach farther as the barrel
    # extends, rolling the left shoulder forward rather than stretching it.
    extension=ramp(k,.25,1)
    protract=.64*v['braced']+1.50*extension
    s0=apply(chest,(-6.35,0,-1.43-reach))
    s1=apply(chest,(6.35,0,-1.43-protract))
    # 7.04 px from the trigger in normal use, 9.61 px with the bombard.
    # Retract before reaching around the magazine for a fresh cartridge.
    lever=1.77*(1-v['load'])+2.57*extension-1.09*v['pump']
    hook=apply(barrel,(.75,5.27+lever,.79))
    grip=limited(v['grip'],s0,10.72)
    target=grip
    for _ in range(12):
        target=limited(limited(target,sub(s1,hook),10.75),s0,10.75)
    grip=mix(target,grip,v['throw'])
    support=add(grip,hook)
    if v['hand']:
        support=mix(support,v['hand'],v['throw'])
    if v['reload']:
        # Approach the accessible side of the cartridge block, never reach through it.
        support=mix(support,add(grip,apply(barrel,(3.2,2.35,-2.))),v['reload'])
    support=pillager_kit.rig(b,out,key,t,duration,grip,barrel,s1,support)
    for side,origin,goal,sign in [('right',s0,grip,-1),('left',s1,support,1)]:
        arm,fore,hand=(side+x for x in ('_arm','_forearm','_hand'))
        pole=(sign*1.16,1.44,.78)
        if sign==-1:pole=(-1.32,1.34+.1*v['braced'],-.37)
        chain(out,(arm,fore,hand),(5.91,4.93),sub(goal,origin),pole,barrel if sign==-1 else None)
        out[arm]=angles(compose(inv(chest),rot(*out[arm])))
    out['left_arm']+=[0,0,-protract]
    out['right_arm']+=[0,0,-reach]
    out['weapon']=[0,0,0,0,.32,-.48]
    out['lever']=[0,0,0,0,lever,0]
    out['banner_pole']=[-v['lean']*.26-3*v['jerk'],0,-v['roll']*.3]
    out['ominous_banner']=[v['lean']*.91+6*v['jerk']+5*k,-v['turn']*.23+4*v['jerk'],v['roll']*.7]
    for side,sign in [('left',1),('right',-1)]:
        out['coat_'+side]=[-4*v['jerk']-4*k,0,-2*sign*v['kick']]
        out['brow_'+str(sign)]=[0,0,sign*(v['braced']*5-v['reload']*9)]
    if key in ('death','revive'):
        f=v['fall']
        out['root']=[0,0,-86*f,12*f,0,0]
        w=_world(b,out)
        contact=max(o[1]-24+apply(m,pt)[1] for bone,(o,m) in w.items()
                    if bone and bone not in ('arrow','sleeve','smoke_ball')
                    and not bone.startswith(('fx_','bolt_','sleeve_')) for box in b[bone]['boxes'] for pt in box['v'])
        out['root'][4]=-contact
    return out

# The release transform is constant over the subsequent projectile flight.
@lru_cache(maxsize=64)
def _release(key,at,duration,bone):
    b=_release.rig
    return _world(b,body(b,key,at,duration))[bone]

def sample(b,key,t,duration):
    _release.rig=b
    out=body(b,key,t,duration)
    stage,clock=pillager_kit.phase(key,t,duration)
    if stage=='unmount' and clock>pillager_kit.RELEASE:
        origin=_release(key,duration-1.7+pillager_kit.RELEASE,duration,'sleeve')
        pillager_kit.discard(b,out,origin,_world(b,out)['weapon'],clock-pillager_kit.RELEASE)
    shots=SHOTS.get(key,())
    out['smoke_ball']=HIDE
    if key=='w' and .05<=t<=.85:
        w=_world(b,out)
        tip=w['left_hand'][0]
        if t>.5:
            u=(t-.5)/.35
            a=_release(key,.5,duration,'left_hand')[0]
            tip=add(mix(a,(8,17,-19),u),(0,-7.4*sin(pi*u),0))
        size=max(.001,window(t,.06,.21,.825,.85))
        out['smoke_ball']=[-38+max(t-.5,0)*860,15,21,*sub(tip,(0,24,0)),size,size,size]
    age=next(((t-at,at,mode) for at,mode in reversed(shots) if t>=at-.02501),None)
    draw=1.
    empty=key=='reload' and t<1.4
    if age:
        dt,at,mode=age
        draw=1-ramp(dt,0,.05)+ramp(dt,.135,.355)
        if key=='barrage' and at==2.5 or key=='last':
            draw=1-ramp(dt,0,.05)+ramp(dt,duration-at-.53,duration-at-.14)
            empty=.125<dt<duration-at-.16
    out.update(strings('pillager',draw,-1 if empty else 0,b))
    pillager_drum.apply_mag(b,out,key,t,duration,shots)
    if age and 0<=dt<=(.32501 if mode=='q' else .20001):
        p,m=_release(key,at,duration,'weapon')
        ref=_world(b,out)['weapon']
        heavy=mode in ('last','q','finale')
        reach=(32 if mode=='q' else 29 if mode=='finale' else 22)
        bolts=[(0,'bolt_heavy' if heavy else 'arrow')]
        if mode=='scatter':bolts.extend(pillager_drum.DARTS)
        u=dt/(.325 if mode=='q' else .2)
        for sign,bone in bolts:
            # Keep the head together for the first rail-width of travel.
            # Positive local Z rotation tilts +Y toward -X in this rig.
            splay=ramp(reach*u,1.,6.) if sign else 0.
            aim=compose(m,rot(z=-sign*12*splay))
            base=(0,-.7,-3.722)
            if sign:base=add(base,pillager_drum.socket(sign))
            start=add(p,apply(m,base))
            # Keep the nocked arrow/rocket at the rail on the contact frame.
            # The launcher then sends that same mesh through its bore.
            eject=ramp(dt,0,.055) if mode in ('shell','finale') else 0.
            pos=add(start,apply(aim,(0,reach*u+18.95*eject,0)))
            if mode=='q':pos=mix(pos,(0,6,-32),u**2)
            _place(b,out,ref,bone,pos,aim)
            scale=max(.001,1-ramp(u,.72,1))
            width=scale*(1+eject*(.48 if heavy else .35))
            shaft={'shell':.68,'finale':.73}.get(mode,1.)
            out[bone]=out[bone][:6]+[width,scale*(shaft+(.51-shaft)*eject),width]
        if heavy and dt>=0:out['arrow']=HIDE
    pillager_fx.apply_fx(b,out,key,t,shots)
    return out
