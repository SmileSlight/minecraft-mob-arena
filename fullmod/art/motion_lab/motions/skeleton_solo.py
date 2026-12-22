"""Solo skeletal marksman. All rig goals in model pixels, +Y down and -Z forward."""
from math import pi, sin, cos, exp, radians
from motions.archery import (add, sub, mul, mix, rot, inv, compose, angles, apply,
                             limited, chain, ramp, window, length, unit, dot, cross, Y)
import weapons

DURATIONS = dict(idle=7.2, ready=2.4, scan=4.8, attack=1.25, attack2=1.05, crit=1.65,
                 draw_in=.65, aim=1.8, release=.75, q=1.6, w=1.5, guard=1.5,
                 counter=1.05, e=.95, r=2.675, rapid=1.55)
# Seconds. The visualized cast and the rates in the server are separate.
SHOTS = {'attack':.475,'attack2':.375,'crit':.725,'release':.10,
         'counter':.4,'r':.4}
RAPID = (.325,.75,1.175)
DART = 'bone_blade'
NOCK = -1.51
BRACE_TIME = .05
CLEAR_TIME = .075
HIDDEN = [0,0,0,0,-12,0,.001,.001,.001]

def equip(bones):
    from motions.skeleton_bow import refine
    refine(bones)
    # Keep the cuff and thumb below the cutout where the shaft rests.
    for side in ('left','right'):
        for box in bones[side+'_hand']['boxes']:
            box['v']=[(x*.85,y*.98,z*(.55 if z<0 else .84)) for x,y,z in box['v']]
        for box in bones[side+'_forearm']['boxes']:
            box['v']=[(x*.85,y*(.76 if side=='left' and y>0 else 1),z*.80)
                      for x,y,z in box['v']]
    # The wrist turns freely in a slim socket inside the glove.
    weapons._block(bones['left_forearm']['boxes'],'#493d34',0,3.18,0,.94,1.16,.94)
    # Low-profile fletching passes through the shelf between the leather
    # cuff and the offset bone riser.
    for box in bones['arrow']['boxes']:
        box['v']=[(x,y,z*.68 if y<2.1 else z) for x,y,z in box['v']]
    parts=weapons._bone(bones,DART,'root')
    weapons._block(parts,'#845130',0,0,0,1.6,.74,1.05)
    for s in (-1,1):
        weapons._taper(parts,'#ffe7b6',(.56*s,0,0),(2.64*s,0,.75),1.08,.84)
        weapons._taper(parts,'#d8cfb9',(2.6*s,0,.75),(4.3*s,0,2.8),.88,.08)
        weapons._taper(parts,'#70dbff',(1.1*s,-.36,0),(3.95*s,-.36,2.46),.32,.04)
    # Bone-tipped broadheads. One staggered volley, recycled only while hidden.
    rain=weapons._bone(bones,'rain_arrow','root')
    for i,(x,z) in enumerate(((-5,1),(-2,-2),(2,2),(5,-1),(0,0),(-3,4),(3,-4))):
        h=7.1+.6*(i%3)
        weapons._block(rain,'#cab59a',x,-h*.5,z,.22,h,.22)
        weapons._block(rain,'#85dfff',x,-h+.55,z,.83,1.6,.20)
        weapons._block(rain,'#ccefff',x,-h+.55,z,.19,1.6,.82)
        weapons._taper(rain,'#ede6ce',(x,-1.8,z),(x,0,z),1.02,.035)
    # A small, separate lower jaw for the exertion and curiosity poses.
    head=bones['head']['boxes']
    if len(head)!=21:raise ValueError('Review jaw binding on changed skull')
    jaw=weapons._bone(bones,'jaw','head',(0,-1.65,-1.15))
    for box in head[13:]:
        box['v']=[sub(v,bones['jaw']['offset']) for v in box['v']]
        jaw.append(box)
    del head[13:]

def defaults():
    return dict(turn=27,lean=5,roll=-2,hip=14,shift=0,down=.9,drift=0,lift=0,
        look=-4,nod=6,tilt=-2,grip=(7.25,4.7,-6.65),hand=(-7.15,6.45,-3.65),
        pitch=-65,heading=3,cant=17,draw=0,hook=0,aim=0,arrow=False,
        nock=(-1,1,-5.75),string=0,carry=0,follow=0,elbow=0,
        leg_l=(2.85,0,-2),leg_r=(-2.85,0,2),jaw=0,tail=0,drag=0)

def blend(p,weight,**targets):
    for k,b in targets.items():
        a=p[k]
        p[k]=mix(a,b,weight) if isinstance(a,tuple) else a+(b-a)*weight

def pose(action,t):
    p=defaults()
    ph=2*pi*t
    if action=='idle':
        # Two different breath lengths, one quick glance followed by shoulders.
        rise=sin(2*ph-.24*sin(ph))
        look=window(t,.34,.398,.54,.69)
        follow=window(t,.38,.476,.56,.74)
        shift=window(t,.16,.35,.64,.89)
        p.update(turn=27+2.5*rise-10*follow, hip=14+4*shift, shift=.72*shift,
                 down=.9+.21*rise+.16*shift,roll=-2+3*shift,nod=6-2.1*rise-8*look,
                 look=-4-36*look+3*sin(ph),tilt=-2+6*look,lean=5+1.8*rise,
                 grip=(7.25+.65*shift,4.7+.34*rise-.9*follow,-6.65-.25*rise),
                 hand=(-7.15-.54*follow,6.45+.61*sin(2*ph),-3.65-.5*shift),
                 cant=17+3.2*rise+6*follow,heading=3-9*follow,
                 jaw=6*window(t,.45,.51,.55,.62),tail=2.5*sin(2*ph))
    elif action=='scan':
        check=window(t,.04,.25,.48,.65)
        curious=window(t,.24,.32,.44,.52)
        alert=window(t,.59,.685,.80,.965)
        blend(p,check,turn=34,look=-14,nod=21,tilt=-12,pitch=-89,heading=-22,
              cant=12,down=1.3,nock=(-.7,1.0,-6.3),hook=1,carry=1)
        arc=sin(pi*check)
        p['pitch']-=(9-6*ramp(check,.55,.8))*arc
        p['grip']=add(p['grip'],(0,-.5*arc,-4.7*arc))
        p['hand']=add(p['hand'],(-1.9*arc,0,-2.3*arc))
        blend(p,check,draw=.15,string=.15)
        blend(p,curious,draw=.28,string=.28,jaw=11,tilt=9)
        blend(p,alert,nod=-8,look=39,hip=24,turn=36,roll=5,grip=(8,2.8,-7.6),
              pitch=-69,cant=12,hand=(-6,2,-5.7),shift=-.65)
    elif action=='ready':
        a=sin(ph); b=sin(2*ph)
        p.update(turn=44+1.5*a,hip=21,down=1.64+.19*a,shift=.28*b,drift=.27*a,
                 lean=9+a,look=1.8*b,nod=6-2*a,hook=1,draw=.27+.033*a,arrow=True,
                 nock=(-1.4+.15*a,1.56+.27*a,-5.65-.14*b),carry=1,string=.27+.033*a,
                 cant=14+1.8*a,pitch=-87+1.5*a,heading=-9)
    elif action=='q':
        # Sweep the throwing shoulder back, unwind hips first, pass bow outside the arc.
        wind=window(t,0,.16,.20,.36)
        throw=window(t,.16,.325,.37,.565)
        end=window(t,.33,.46,.50,.68)
        catch=window(t,.60,.78,.81,.97)
        free=window(t,.04,.22,.82,1)
        p.update(hip=14+22*wind-40*throw-23*end,turn=27+28*wind-62*throw-52*end-24*catch,
                 shift=-.9*wind-.65*throw+.74*end,down=.9+1.36*wind+1.14*throw+1.1*end+.89*catch,
                 drift=.85*wind-.95*throw+.64*catch,lean=5-9*wind+16*throw+12*end-5*catch,
                 nod=6-7*wind+3*throw,tilt=-2-10*wind+13*end,look=-4-10*wind+9*end,
                 roll=-2+9*wind-14*end,tail=16*throw-11*end,jaw=14*throw)
        blend(p,free,grip=(11.7,3.1,-4.2))
        blend(p,wind,hand=(-10.1,-4.7,3.5))
        # Keep the backswing outboard until the blade clears the shoulder.
        sweep=window(t,0,.08,.10,.175)
        p['hand']=add(p['hand'],(-2.2*sweep,0,-2.65*sweep))
        blend(p,throw,hand=(-1.9,-1.2,-11.4))
        arc=1.8*sin(pi*throw)
        p['hand']=add(p['hand'],(-arc,0,-arc))
        blend(p,end,hand=(1.7,4.6,-7.2))
        blend(p,catch,hand=(-8.65,1.15,-6.85))
    elif action in ('w','guard','counter'):
        ready=1 if action!='w' else window(t,0,.174,.774,1)
        beat=sin(ph) if action=='guard' else 0
        blend(p,ready,turn=20,hip=6,lean=11,down=3+.15*beat,shift=-.7,drift=.5,look=0,nod=6,
              roll=4,tilt=3,cant=51+1.2*beat,pitch=-86,heading=-40,nock=(-.4,.6+.08*beat,-6.2),
              hook=1,draw=.28,string=.28,carry=1,aim=.16)
        if action=='counter':
            hit=window(t,0,.09,.11,.25)
            blend(p,hit,drift=1.72,down=3.76,lean=5,roll=-1,jaw=14)
            blend(p,ramp(t,.5,1),**defaults())
        else:
            return p
    elif action=='e':
        # Root travel is compressed for the turntable. The lead foot brakes last.
        load=window(t,0,.145,.17,.31)
        spring=window(t,.14,.36,.45,.68)
        land=window(t,.425,.626,.7,1)
        lean=window(t,.03,.30,.71,1)
        glide=window(t,.14,.54,.66,1)
        p.update(shift=-.55*load+.8*land,hip=14+15*lean,turn=27+17*lean,look=-4+4*lean,
                 down=.9+2.6*load-.25*spring+3.1*land, lift=-2.05*spring,
                 lean=5+22*load-16*spring+17*land,nod=6+6*load-7*spring+8*land,
                 drift=-1*load+4.5*glide, roll=-2+10*spring-6*land,tail=22*spring-19*land,
                 leg_l=(2.85+.82*lean,1.8*spring,-2-1.3*spring+2.7*land),
                 leg_r=(-2.85-.45*lean,3.7*spring,2+5.2*glide),jaw=7*load)
        blend(p,lean,grip=(9.1,3.4,-8.6),hand=(-9.85,1.1,3.15),pitch=-76,cant=9,heading=2)
        blend(p,land,grip=(8.25,3.4,-9.2))
        # Recover the free hand outside the ribs before reaching for the next shot.
        blend(p,window(t,.39,.66,.75,1),hand=(-7.25,3.5,-4.05))
    if action not in (*SHOTS,'rapid','aim','draw_in'):return p

    # Move the wrist to a point in front of the breastplate, then pivot
    # around it to push the grip forward. At release keep the grip extended
    # while the string snaps back and the fingers finish past the shoulder.
    sec=t*DURATIONS[action]
    ult=action=='r'
    low=action in ('attack2','rapid')
    heavy=action=='crit'
    counter=action=='counter'
    raised=action in ('aim','release')
    shots=RAPID if action=='rapid' else (SHOTS.get(action,DURATIONS[action]),)
    first,last=shots[0],shots[-1]
    start=.107 if counter else 0
    elapsed=first-start
    up=1 if raised else ramp(sec,start,first-.055)
    settle=0 if action in ('aim','draw_in') else ramp(sec,last+(.32 if ult else .125),DURATIONS[action])
    aim=up*(1-settle)
    latest=max((x for x in shots if x<=sec+1e-7),default=None)
    dt=max(0,sec-latest) if latest is not None else -1.
    between=latest is not None and latest<last
    contact=1 if raised or counter else ramp(sec,start+.015,start+elapsed*.49)
    push=1 if raised else ramp(sec,start+.35*elapsed,first-.044)
    if heavy:
        contact=ramp(sec,.22,.434)
        push=ramp(sec,.398,first-.048)
    if counter:
        push=.28+.72*push
    draw=push
    fired=latest is not None and action not in ('aim','draw_in')
    follow=0
    if fired:
        draw=1-min(1,dt/BRACE_TIME)**1.5
        if dt>BRACE_TIME:
            age=dt-BRACE_TIME
            draw=-.058*sin(age*114)*exp(-24*age)
        follow=ramp(dt,0,.15)
        if between:
            # Feed the next shaft with both hands. The string and fingers
            # meet again at brace height before the new draw starts.
            follow*=1-ramp(dt,.15,.25)
            push=1-ramp(dt,CLEAR_TIME,.251)+ramp(dt,.258,.38)
            draw+=ramp(dt,.258,.38)
    pull=0 if not fired else window(dt,CLEAR_TIME,.151,.17,.34 if between else min(.46,DURATIONS[action]-last))
    power=1.16 if heavy or ult else .72 if between else 1.
    prep=0 if counter or raised else window(sec,0,first*.26,first*.31,first*.72)
    base=(1 if raised else ramp(sec,start,start+.78*elapsed))*(1-settle)
    pitch=-123 if ult else -90
    cant=35 if low else 6 if heavy else -5
    if action=='aim':
        pitch+=.55*sin(ph)
        cant+=1.2*sin(ph)
    blend(p,prep,down=2.1,turn=28,drift=.87,lean=13,roll=-8)
    blend(p,base,hip=27 if not low else 19,down=3.42 if low else 2.66 if heavy or ult else 1.55,
          shift=-.55 if low else .44,drift=-.5 if low else .14,
          lean=-12 if ult else 12 if low else 5,turn=72 if not low else 76,
          roll=-12 if low else 3,look=0,nod=-26 if ult else 1,tilt=-9 if low else 0)
    blend(p,aim,pitch=pitch,heading=-5,cant=cant,aim=1,
          nock=(-.5,-.5,-5.65) if low else (-.5,-.9,-5.5))
    carry=1 if raised or counter else ramp(sec,0,.49*first)
    p.update(draw=draw,string=push,hook=contact*(1-settle),carry=carry*(1-settle),
             follow=follow,arrow=contact>=.99999 and (not counter or sec>=.2)
             and (not fired or dt<1e-6 or (between and dt>=.258)))
    # Lift the lower limb clear of the steps and the leading knee.
    lift=sin(pi*carry)*(1-settle)
    p['grip']=add(p['grip'],(0,-1.65*lift,-4.7*lift))
    p['hand']=add(p['hand'],(-3.0*lift,0,-3.2*lift))
    p['pitch']-=11*lift+(14 if low else 17)*sin(pi*settle)
    if not counter and not raised:
        swivel=window(sec,0,.4*first,.51*first,.85*first)
        blend(p,swivel,pitch=-87,heading=-19,cant=12,nock=(-.85,.55,-7.2),turn=43)
    if counter:
        p['pitch']-=8.6*window(sec,.008,.085,.22,.33)
        p['nock']=add(p['nock'],(0,0,-.68*window(sec,.008,.084,.18,.3)))
    if low:
        # Near extension, a tiny change in grip height can flip the IK
        # bend plane. Roll through the draw instead of snapping at full reach.
        p['elbow']=ramp(sec,.28*first,.65*first)*(1-settle)
    if between:
        feed=window(dt,CLEAR_TIME,.216,.285,.383)
        blend(p,feed,cant=7,heading=-8,pitch=-96,turn=55,nock=(-.65,.12,-6))
    if heavy:
        fetch=window(sec,0,.186,.20,.431)
        blend(p,fetch,hand=(-6.1,-4.25,3.25),turn=38,tilt=7,nod=-4)
        p['hand']=add(p['hand'],(-2.9*sin(pi*fetch),-.65*sin(pi*fetch),-2.35*sin(pi*fetch)))
    p['turn']+=7*pull*power
    p['roll']+=3.5*pull
    p['lean']-=6*pull*power
    p['tail']+=12*pull*power
    p['jaw']+=8*pull
    p['cant']+=6*pull
    p['pitch']-=4*pull
    p['drift']+=.54*pull
    if ult:
        watch=window(sec,.4+CLEAR_TIME,.9,1.95,2.55)
        blend(p,watch,nod=-17,look=4,turn=32,lean=-3,grip=(7.75,3.24,-8.15),
              hand=(-7,3.5,-3.6),pitch=-68,cant=18,down=1.15,aim=.18,hook=0,carry=0)
    return p

def rig(p,bones):
    out={}
    hip=rot(y=p['hip'])
    frame=compose(rot(p['lean'],0,p['roll']),rot(y=p['turn']))
    delta=(p['shift'],p['down'],p['drift'])
    out['root']=[0,0,0,0,p['lift'],0]
    out['hips']=[0,p['hip'],0,*delta]
    out['chest']=angles(compose(inv(hip),frame))
    out['head']=angles(compose(inv(frame),rot(p['nod'],p['look'],p['tilt'])))
    out['quiver']=[p['tail']*.48,0,p['tail']*.6]
    out['jaw']=[p['jaw'],0,0]
    def spans(keys):return tuple(bones[k]['offset'][1] for k in keys[1:])
    for side,s in (('left',1),('right',-1)):
        names=tuple(side+'_'+k for k in ('leg','shin','foot'))
        x,rise,z=p['leg_'+side[0]]
        foot=(x,sum(spans(names))-rise,z)
        goal=sub(foot,add(apply(hip,bones[names[0]]['offset']),delta))
        chain(out,names,spans(names),goal,(s*.47,0,-1),rot(6*rise,-10 if s==1 else 30,0),True)
        out[names[0]]=angles(compose(inv(hip),rot(*out[names[0]])))

    # Shoulder targets are defined relative to the midpoint of both shoulder pivots.
    def arms(side):return tuple(side+'_'+k for k in ('arm','forearm','hand'))
    left,right=arms('left'),arms('right')
    holder=apply(frame,(5,0,0))
    helper=apply(frame,(-5,0,0))
    bow=compose(rot(p['pitch'],p['heading']),rot(y=p['cant']))
    # Solve the pivot from a chest-relative nock instead of dragging the
    # drawing hand through the armour when the torso turns under the bow.
    anchor=apply(frame,p['nock'])
    brace=bones['bow_string_top']['offset'][1]
    offset=apply(bow,(0,brace-(10+brace)*p['string'],NOCK))
    goal=mix(p['grip'],sub(anchor,offset),p['carry'])
    grip=limited(goal,holder,sum(spans(left))-.08)
    # During free carry align the long bow axis to the forearm-normal plane.
    # Blend to the aiming frame when the draw hand reaches the nock.
    lead=mix((1.25,.78,.75),(1.5,.4,.35),p['aim'])
    # Solve the elbow circle against the plane through the hand, normal to
    # the long limb of the bow. Never rotate the string away from its nock.
    g=sub(grip,holder)
    axis=unit(g)
    z=bow[2]
    along=dot(axis,z)
    normal=sub(z,mul(axis,along))
    if length(normal)>.08:
        d=length(g)
        a,b=spans(left)
        h=(a*a-b*b+d*d)/(2*d)
        radius=max(.01,a*a-h*h)**.5
        c=max(-.98,min(.98,(d-h)*along/(length(normal)*radius)))
        normal=unit(normal)
        outward=cross(axis,normal)
        desired=add(mul(normal,c),mul(outward,(1-c*c)**.5))
        strength=p['carry']*ramp(dot(outward,lead),.06,.63)
        lead=mix(lead,desired,strength)
        if p['elbow']:
            roll=radians(50-83*p['string'])
            lead=mix(lead,add(mul(normal,sin(roll)),mul(outward,cos(roll))),p['elbow'])
    chain(out,left,spans(left),g,lead,bow)
    wrist=compose(rot(*out[left[0]]),rot(*out[left[1]]))
    free=1-p['carry']
    if free>0:
        axis=unit(mix(bow[1],wrist[1],free))
        across=unit(cross(axis,bow[2]))
        bow=compose((across,axis,cross(across,axis)),rot(z=-45*free))
        out[left[2]]=angles(compose(inv(wrist),bow))
    contact=add(grip,offset)
    trail=apply(frame,(-5.65,-1.75,-5.8))
    target=mix(p['hand'],mix(contact,trail,p['follow']),p['hook'])
    target=add(target,apply(frame,(-1.1*sin(pi*p['hook']),0,0)))
    pole=mix((-1.05,1.0,.94),apply(frame,(-1.14,.37,-1.25)),min(1,p['hook']*2))
    pole=add(pole,mul(apply(frame,(-.24,0,-.44)),sin(pi*p['hook'])))
    chain(out,right,spans(right),sub(target,helper),pole,None)
    for arm in (left,right):
        out[arm[0]]=angles(compose(inv(frame),rot(*out[arm[0]])))
    out.update(weapons.pose('skeleton',p['draw'],0 if p['arrow'] else -1,bones,nock=NOCK))
    return out

def throw_blade(out,t,bones):
    from motions.skeleton_reactions import _world
    # Form in the throwing palm, spin about its own centre on a wide return arc.
    world=_world(bones,out)
    pos=world['right_hand'][0]
    spin=ramp(t,.325,.8)
    if .325<t<.8:
        u=(t-.325)/.475
        # Match both the release and catch to the moving hand, in root space.
        def hand(f):return _world(bones,rig(pose('q',f),bones))['right_hand'][0]
        pos=add(mix(hand(.325),hand(.8),u),(-8*sin(2*pi*u),-3.35*sin(pi*u),-22*sin(pi*u)))
    pos=sub(pos,world['root'][0])
    s=.001+.999*window(t,.018,.104,.84,.955)
    out[DART]=[12*sin(spin*2*pi),180+65*window(t,.02,.103,.177,.27)+1440*spin,32*cos(pi*spin),*pos,s,s,s]

def loose(out,action,t,bones):
    from motions.skeleton_reactions import _world
    sec=t*DURATIONS[action]
    last=max((f for f in (RAPID if action=='rapid' else [SHOTS[action]]) if f<=sec+1e-7),default=None)
    if last is None or not 0<sec-last<.171:return
    # Arrow follows string through the brace, then travels on its own world ray.
    base=rig(pose(action,last/DURATIONS[action]),bones)
    start,axes=_world(bones,base)['arrow']
    wp,axis=_world(bones,out)['weapon']
    dt=sec-last
    travel=10+bones['bow_string_top']['offset'][1]
    distance=travel*(dt/BRACE_TIME)**1.5 if dt<BRACE_TIME else travel+(dt-BRACE_TIME)*207
    dest=add(start,mul(axes[1],distance))
    local=apply(inv(axis),sub(dest,wp))
    size=1-ramp(dt,.132,.171)*.999
    out['arrow']=[*angles(compose(inv(axis),axes)),*local,size,size,size]

def sample(hero,action,t,bones):
    from motions import skeleton_gaits, skeleton_reactions
    if action in skeleton_reactions.DURATIONS:
        out=skeleton_reactions.sample(hero,action,t,bones,rig(defaults(),bones))
    elif action in skeleton_gaits.DURATIONS:
        out=skeleton_gaits.sample(hero,action,t,bones)
    else:
        out=rig(pose(action,t),bones)
        if action=='q':throw_blade(out,t,bones)
        elif action in SHOTS or action=='rapid':loose(out,action,t,bones)
    out.setdefault(DART,HIDDEN[:])
    out['rain_arrow']=HIDDEN[:]
    if action=='r':
        # First wave starts at the release marker and lands nine frames later. The stage uses a compressed range.
        sec=t*DURATIONS[action]
        wave=min(3,max(0,int((sec-.275)/.6)))
        age=sec-(.625+.6*wave)
        if -.225<age<.225:
            fall=min(0,age)*128
            progress=window(age,-.225,-.174,.12,.225)
            size=.001+.999*progress
            out['rain_arrow']=[-12,-7+wave*5,0,0,fall-.91,-10-3.4*wave-.21*fall,
                               size,size,size]
    return out
