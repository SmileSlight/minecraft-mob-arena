"""Authored control curves: light one-handed arbalest and two-grip bearded axe.
Targets are measured in shoulder space. Projectiles keep their release frame.
"""
from functools import lru_cache
from math import sin,cos,pi,tau
from types import SimpleNamespace
from motions.archery import (add,sub,mul,apply,angles,compose,inv,length,mix,ramp,
                             rot,window,limited,chain,unit,cross,dot)
from motions.skeleton_gaits import _legs
from motions.skeleton_reactions import _place,_world
from weapons import pose as string_pose

FIRE={
    'attack':(.15,),'attack_alt':(.2,),'step_shot':(.45,),'crit':(.275,),
    'q':(.325,),'gold':(.65,),'ricochet':(.85,),'r':(.25,.4,.55,.70,.85),
    'short_salvo':(.25,.4)
}
LOOP={'idle','ready','walk','move','sprint','strafe','seethe','rush'}
GAITS={'walk':(.635,3.,1.4),'move':(.435,3.34,2.81),'sprint':(.345,3.57,2.84),
       'rush':(.33,3.53,3.01),'strafe':(.52,1.56,2.46)}
IMPACTS={'attack':(.325,),'attack_alt':(.4,),'crit':(.475,),'q':(.475,),
         'rupture':(.5,),'breach':(.425,),'step_cut':(.525,),'flurry':(.275,.625,.975)}
ZERO=(0.,0.,0.)
ROOT=(0.,24.,0.)
HIDE=[0,0,0,0,0,0,.001,.001,.001]

def _common(h,key,t,d):
    u=t/d
    p=tau*u
    w=lambda a,b,c,e:window(t,a,b,c,e)
    # Body headings, weight and both palm goals.
    a=SimpleNamespace(hip=4.,down=1.58 if h else 1.98,shift=0.,drift=0.,lean=8 if h else 12,
         turn=12. if h else -6.,roll=0.,nod=4 if h else 7,yaw=-3 if h else 3,tilt=0.,
         spin=0.,travel=0.,stance=1.54 if h else 1.91,step=1.43 if h else 1.82,
         gait=None,ear=0.,coat=0.,late=0.,brace=0.,press=0.,scoop=0.,foot=0.,toe=0.,
         fall=0.,knee=0.,rack=0.,mark=0.,reach=0.,t=t)
    if h:
        a.grip=(-5.88,5.21,-6.23)
        a.free=(7.44,8.16,-3.79)
        a.pitch,a.heading,a.bank=-63.,-35.,11.
    else:
        a.grip=(-9.14,3.64,-7.58)
        a.free=(8.05,7.76,-4.97)
        a.pitch,a.heading,a.bank=-112.,32.,-17.
    if key=='idle':
        breath=sin(2*p)
        sniff=window(u,.05,.18,.25,.44)-.88*window(u,.46,.64,.77,.97)
        a.yaw+=sniff*(31 if h else 20)
        a.turn+=sniff*(6 if h else 5)
        a.nod+=2*breath-(6 if h else 2)*sniff
        a.tilt+=3.2*sin(p)
        a.roll+=2.4*sin(p)
        a.lean+=1.86*breath
        a.shift+=.61*sin(p)
        a.down+=.24*breath
        a.ear+=sniff*(14 if h else 9)+4*sin(3*p)
        a.pitch+=3*breath
        a.heading+=5*sniff
        a.grip=add(a.grip,(0,-.45*breath,.22*sin(p)))
        a.free=add(a.free,(.26*sniff,-.62*breath,.36*sin(p)))
    if key in ('ready','seethe'):
        mad=key=='seethe'
        a.lean+=4+sin(p)*(5 if mad else 1.62)
        a.turn+=14 if h else -9
        a.down+=.9+sin(p)*.33
        a.nod+=(11 if mad else 5)*sin(p)+3*sin(2*p)
        a.ear=-14+7*sin(2*p)
        a.coat=13 if mad else 5
        a.shift=.63*sin(p)
        a.free=(8.52,4.12+sin(p)*1.31,-7.4) if mad else (5.57,3.86+.47*sin(p),-7.49)
        a.grip=(-4.36,4.71+.21*sin(p),-6.2) if h else (-7.76,5.36+.65*sin(p),-8.19)
        a.pitch=-86+1.6*sin(p) if h else -51+6*sin(p)
        a.heading=-9 if h else 9
        a.bank=4 if h else -22
        a.brace=1 if h else 0
    if key in GAITS:
        side=key=='strafe'
        mad=key=='rush'
        fast=key in ('sprint','rush')
        contact,radius,lift=GAITS[key]
        phase=tau*(u-contact*.5+.25)
        stride=sin(phase)
        weight=cos(phase-.19)
        bounce=sin(phase*2-.68)
        a.gait=('side' if side else 'sprint' if mad else key,(1 if h else -1) if side else 0,
                u,contact,radius,lift)
        a.down+=(.34 if key=='walk' else .52 if h else .63)*bounce
        a.down+=.65 if side else .34 if fast else .11
        a.lean+=(16 if mad else 12 if fast else 4 if key=='move' else 0)+2*sin(phase*2)
        a.hip=(15 if fast else 9)*weight
        a.turn+=(4 if side else 8 if h else 12)*(-weight)
        a.roll=3.7*stride+(5 if side else 0)
        a.shift=.5*stride
        a.drift=.21*bounce
        a.nod+=2.9*bounce+(4.1*sin(2*phase+.5) if mad else 0)
        a.ear=-10+(12 if h else 8)*sin(2*phase+.16)
        a.coat=(26 if fast else 17 if key=='move' else 8)+5*sin(phase*2-.61)
        if h:
            a.free=(7.84+.57*stride,6.73+1.26*stride,-3.54+4.72*weight)
            a.grip=(-5.95+.34*weight,4.58+.66*bounce,-6.56-.65*weight)
            a.heading=(-13 if side else -35)+5*stride
            a.pitch=(-83 if side else -69 if fast else -62)+4*bounce
            a.bank+=7*stride
            a.brace=1 if side else 0
        else:
            a.free=(8.18-.61*weight,6.03+1.21*stride,-4.76+5.24*weight)
            a.grip=(-8.6+.96*weight,5.1+.72*bounce,-6.82-1.05*weight)
            a.pitch=(-51 if fast else -85 if side else -121)+7*stride
            a.heading=21+8*weight
            a.bank=-25+9*bounce
    if key in ('hurt','stun'):
        stun=key=='stun'
        j=w(0,.25,1.38,d) if stun else w(0,.125,.15,d-.08)
        a.lean+=(18 if stun else -17)*j
        a.turn-=11*j
        a.roll+=(11*cos(p) if stun else 7)*j
        a.nod+=(13 if stun else -14)*j
        a.yaw-=(17*sin(p) if stun else 10)*j
        a.down+=1.67*j
        a.shift-=(1.1*cos(p) if stun else .81)*j
        a.grip=add(a.grip,(0,j,0))
        a.free=add(a.free,(0,.65*j,0))
        a.pitch+=(16 if h else 66)*j
        a.ear=23*j
        a.late=j
    if key in ('death','revive'):
        time=t if key=='death' else 2*(1-u**1.28)
        a.t=time
        a.knee=ramp(time,.06,.61)
        a.fall=ramp(time,.44,1.125)-.062*window(time,1.125,1.23,1.245,1.51)
        a.down+=(4.61 if h else 3.52)*a.knee
        a.turn-=14*a.knee
        a.roll+=8*a.knee
        a.nod+=(27 if h else -13)*a.knee
        a.lean+=(17 if h else -18)*a.knee
        a.ear=19*a.knee
        a.grip=mix(a.grip,(-7.6,4.2,-6) if h else (-10,6.89,-4.1),a.knee)
        a.free=mix(a.free,(8.4,6.85,-5.6) if h else (11,6.8,-2.9),a.knee)
        a.pitch+=(-8 if h else 87)*a.knee
        a.heading+=(27 if h else 12)*a.knee
        a.toe=51*a.knee
    if key=='recall':
        salute=w(.05,.53,1.98,2.88)
        a.spin=360*ramp(t,.91,2.59)
        a.lean-=13*salute
        a.nod-=21*salute
        a.yaw-=21*salute
        a.roll+=7*salute
        a.coat=23*w(.76,1.48,2.24,2.85)
        a.grip=mix(a.grip,(-7.4,4.7,-5.65) if h else (-10.2,-3.44,-7.),salute)
        a.free=mix(a.free,(8.95,-3.41,-8.7) if h else (3.7,3.65,-6.3),salute)
        a.ear=11*salute
    return a

def _hunter(a,key,t,d):
    w=lambda lo,up,stop,hi:window(t,lo,up,stop,hi)
    shots=FIRE.get(key,())
    salvo=key in ('r','short_salvo','lost')
    coin=key in ('gold','w','ward','e','pearl','ricochet','weigh')
    if coin:
        reach=w(0,.175,.205,.4)
        cast=w(.165,.37,.445,.855)
        if key=='weigh':cast=w(.16,.58,1.39,1.91)
        a.free=mix(a.free,(4.43,6.95,-5.19),reach)
        goal=dict(w=(8.31,-2.11,-8.37),e=(6.47,1.6,-12.46),pearl=(5.43,2.66,-12.52),
                  ward=(2.08,3.76,-5.28),gold=(3.92,4.73,-8.5),
                  weigh=(7.58,2.73,-8.7),ricochet=(6.47,1.6,-12.46))[key]
        a.free=mix(a.free,goal,cast)
        a.lean+=(4*reach-5*cast)
        a.yaw-=9*reach+(23 if key in ('w','weigh') else 4)*cast
        a.nod+=12*reach-7*cast
        a.tilt-=6*cast
        a.roll+=5*reach-6*cast
        a.turn-=(1 if key=='gold' else 11)*cast
        a.ear+=13*cast
        away=w(0,.16,.5,.86) if key not in ('gold','ricochet') else w(0,.16,.25,.48)
        a.heading+=35*away
        a.grip=mix(a.grip,(-8.16,5.51,-5.32),away)
        a.bank-=16*away
        if key=='weigh':
            a.free=add(a.free,(0,-1.61*w(.66,.818,.835,.985)+1.37*w(1.23,1.41,1.47,1.62),0))
            a.nod-=22*w(.78,1.,1.12,1.34)
        if key=='ward':
            a.down+=1.18*w(.2,.4,.47,.71)
            a.free=add(a.free,(3.87*w(.45,.63,.7,.95),0,0))
            a.step+=2.5*w(.49,.93,1.12,1.57)
            a.foot=2.4*w(.53,.72,.76,.89)
            a.shift=.83*cast
        if key=='pearl':
            a.travel=-11*w(.41,.52,.985,1.6)
            a.lean+=18*w(.29,.45,.52,.84)
            a.down+=2.35*w(.43,.573,.61,1.)
            a.step+=1.36*cast
            a.coat=9*cast
    if shots or salvo:
        at=shots[0] if shots else .25
        finish=shots[-1] if shots else at
        hip=key=='attack_alt'
        heavy=key in ('gold','q','crit')
        begin={'gold':.25,'ricochet':.44,'step_shot':.15}.get(key,0.)
        focus=w(begin,at-.025,finish+.07,min(d,finish+(.45 if salvo else .37)))
        brace=w(begin,at-.065,finish+.14,min(d,finish+.43))
        advance=w(0,.32,.55,.98) if key=='step_shot' else 0
        a.foot=2.1*w(.02,.17,.2,.33)+1.61*w(.6,.73,.77,.975) if advance else a.foot
        a.turn+=(16 if salvo or key in ('gold','q') else -14)*focus
        a.hip+=(-12 if not salvo else 16)*focus
        a.down+=(1.62 if heavy or salvo else .83)*brace
        a.shift-=.7*focus
        a.lean+=(6 if salvo else 4)*focus
        a.step+=1.15*focus+2*advance
        a.roll+=(-11 if hip else -5)*focus
        a.nod+=5*focus
        a.yaw+=3*focus
        a.ear-=16*focus
        a.grip=mix(a.grip,(-3.51,4.36,-6.61) if salvo or key in ('q','gold') else
                   (-5.29,5.12,-8.74) if hip else (-5.25,3.84,-8.84),focus)
        a.pitch+=(-90-a.pitch)*focus
        a.heading*=1-focus
        a.bank+=((16 if hip else 0)-a.bank)*focus
        a.brace=brace if salvo or key in ('q','gold') else 0
        a.reach=.98*focus
        if key=='gold':
            a.press=w(.235,.415,.443,.55)
            a.brace*=ramp(t,.42,.60)
        if key=='short_salvo':a.free=mix(a.free,(4.52,6.95,-5.21),w(.64,.84,.87,d))
        if key=='lost':
            a.yaw+=31*w(.20,.364,.49,.78)
            a.nod+=9*w(.26,.47,.57,.94)
            a.pitch+=17*w(.22,.48,.53,.86)
        if not salvo and key not in ('gold','q'):
            a.free=add(a.free,(.81*focus,-2.66*focus,2.41*focus))
        for i,shot in enumerate(shots):
            dt=t-shot
            kick=window(dt,0,.052 if salvo else .08,.06 if salvo else .085,.145 if salvo else .253)
            jolt=window(dt,.022,.083,.085,.174 if salvo else .31)
            force=(1.65 if i==2 else .72) if salvo else (1.56 if heavy else 1.)
            kick*=force
            a.lean-=4*kick
            a.turn-=1.67*kick
            a.pitch-=8.24*kick
            a.grip=add(a.grip,(0,-.18*kick,.48*kick))
            a.ear+=16*jolt
            a.nod-=3.25*jolt
            a.late+=jolt

def _brute(a,key,t,d):
    w=lambda lo,up,stop,hi:window(t,lo,up,stop,hi)
    if key in IMPACTS:
        double=key in ('q','rupture')
        chop=key in ('attack_alt','crit','breach') or double
        run=key=='step_cut'
        at=IMPACTS[key][0]
        prep=w(.16 if run else 0,at-.175 if at>.35 else .12,at-.14,at-.01)
        close=IMPACTS[key][-1]
        stay=w(.17 if run else 0,at-.19 if at>.32 else .09,close+.19,d-.06)
        load=w(0,.24,.68,d-.09) if double else 0
        if run:
            a.step+=1.97*w(0,.326,.64,1.16)
            a.foot=2.4*(w(0,.16,.18,.31)+w(.68,.87,.89,1.16))
        a.shift-=.88*prep
        a.down+=(1.48 if double else .67)*stay
        a.turn+=17*prep
        a.lean-=(13 if chop else 6)*prep
        a.roll-=9*prep
        a.nod-=7*prep
        a.ear-=16*stay
        a.hip+=14*prep
        a.coat=8*stay
        a.brace=load
        if double:
            a.turn+=(14+16*ramp(t,at-.17,at))*load
            a.grip=mix(a.grip,(-3.56,2.43,-9.11),load)
            a.pitch+=(-97-a.pitch)*load
            a.heading+=(44-a.heading)*load
            a.bank+=(-19-a.bank)*load
        elif key=='flurry':
            a.grip=mix(a.grip,(-9.4,4,-7),stay)
            a.heading+=31*stay
            a.pitch+=69*stay
            a.bank-=36*stay
        else:
            a.grip=mix(a.grip,(-10.,-.48,-6.51) if chop else (-10.51,3.58,-5.38),prep)
            a.heading+=32*prep
            a.pitch+=(-2 if chop else 83)*prep
            a.bank-=(14 if chop else 53)*prep
        for i,hit in enumerate(IMPACTS[key]):
            dt=t-hit
            rapid=key=='flurry'
            downstroke=chop or (rapid and i==2)
            wind=.155 if rapid else .22 if downstroke else .18
            end=.194 if rapid else min(.53,d-hit)
            strike=window(dt,-wind,0,.08 if double else .032,end)
            follow=window(dt,.032,.146,.198,min(.53,d-hit)) if not rapid else window(dt,.02,.086,.094,.18)
            a.turn-=(27 if double else 22)*strike+8*follow
            a.hip-=13*strike
            a.lean+=(14 if double else 9)*strike+6*follow
            a.roll+=7*strike
            a.nod+=8*strike
            a.shift+=.76*strike
            a.down+=(.81 if double else 1.53 if downstroke else .7)*strike
            a.step+=1.03*strike
            a.ear+=22*follow
            a.late+=follow
            a.coat+=17*strike
            a.free=mix(a.free,(9.11,5.8,-2.54),strike)
            goal=(-2.6,4.45,-10.34) if double else (-4.72,4.36,-10.27)
            a.grip=mix(a.grip,goal,strike)
            a.reach+=.84*strike
            a.grip=add(a.grip,(1.12*follow,.63*follow,0))
            a.pitch+=((-35 if double else -19 if downstroke else -10)-a.pitch)*strike+(17 if downstroke else 7)*follow
            a.heading+=((30 if double else -12 if downstroke else -14)-a.heading)*strike-(4 if double else 15 if downstroke else 27)*follow
            a.bank+=((-21 if downstroke else -76)-a.bank)*strike
            if key=='crit':
                a.lean-=6.5*prep
                a.nod+=6*strike
                a.turn-=7*strike
                a.pitch+=8*strike
                a.heading-=9*strike
                a.grip=add(a.grip,(1.36*strike,-1.36*prep,.48*prep))
                a.free=add(a.free,(2.41*strike,-2.69*prep,.18*prep))
            if key=='breach':
                a.lean+=7*prep
                a.pitch+=22*prep
                a.bank-=26*strike
                a.free=add(a.free,(-2.31*prep,-3.27*prep,-1.92*prep))
                a.grip=add(a.grip,(1.74*strike,-.11*prep,0))
    if key=='w':
        guard=w(0,.25,.65,1.19)
        up=w(.015,.28,.341,.5)
        hit=w(.347,.5,.566,.98)
        a.turn-=14*guard
        a.hip-=7*up
        a.roll-=11*up-6*hit
        a.lean+=13*hit-13*up
        a.nod+=14*hit-8*up
        a.down+=2.43*hit-.36*up
        a.shift+=1.1*up
        a.grip=mix(a.grip,(-8.01,6.15,-10.36),guard)
        a.pitch+=102*guard
        a.heading-=104*guard
        a.bank+=32*guard
        a.free=mix(a.free,(9.04,4.76,-6.72),guard)
        a.foot=-5.47*up
        a.ear+=21*w(.4,.575,.61,1.2)
        a.coat+=15*hit
    if key in ('e','brace'):
        at=.575 if key=='e' else .425
        shrug=w(0,.142,.151,.29)
        tackle=w(.105,.225,at-.053,at+.232)
        shock=w(at-.155,at,at+.06,d-.075)
        a.travel=-(10.3 if key=='e' else 4.7)*w(.16,at,at+.24,d)
        a.down+=1.75*tackle+1.12*shock
        a.turn+=19*shrug+12*tackle-26*shock
        a.hip+=9*tackle-12*shock
        a.roll-=11*tackle
        a.nod+=9*tackle-5*shock
        a.shift-=.84*tackle
        a.step+=1.88*tackle
        a.lean+=18*tackle-8*shrug
        a.ear-=17*tackle
        a.coat+=28*tackle
        a.free=mix(a.free,(12.43,2.31,-5.07),shrug)
        a.free=mix(a.free,(6.86,5.11,-6.88),tackle)
        a.grip=mix(a.grip,(-10.97,4.76,-5.64),tackle)
        a.pitch+=76*tackle
        a.heading+=33*tackle
        a.grip=mix(a.grip,(-4.94,4.92,-9.24),shock)
        a.pitch+=(-14-a.pitch)*shock
        a.heading+=(-21-a.heading)*shock
        a.bank-=24*shock
        a.foot=2.14*w(.154,(at+.15)/2,(at+.15)/2+.017,at)
        a.toe=48*tackle
    if key=='r':
        tuck=w(.05,.345,.42,.637)
        thump=w(.29,.575,.613,.835)
        roar=w(.36,.768,1.165,d-.06)
        tremor=sin((t-.725)*tau*6)*roar
        a.down+=1.77*tuck+1.1*roar
        a.nod+=17*tuck-32*roar+2*tremor
        a.turn-=15*tuck
        a.lean+=14*tuck-16*roar
        a.roll+=9*roar
        a.ear=22*thump-16*roar+7*tremor
        a.grip=mix(a.grip,(-8.61,4.72,-7.31),tuck)
        a.grip=mix(a.grip,(-12.9,-1.07+.34*tremor,-8.71),roar)
        a.free=mix(a.free,(12.02,3.1,-6.47),tuck)
        a.free=mix(a.free,(2.86,3.98,-6.69),thump)
        a.free=mix(a.free,(13.18,1.63,-5.56),roar*(1-thump))
        a.heading+=13*tuck
        a.pitch+=22*roar
        a.coat+=18*roar
    if key=='inspect':
        raise_axe=w(.14,.692,1.712,2.4)
        turn=w(.73,1.025,1.23,1.69)
        a.yaw+=27*raise_axe
        a.nod-=14*raise_axe
        a.tilt+=14*turn
        a.grip=mix(a.grip,(-6.48,4.23,-8.79),raise_axe)
        a.pitch+=53*raise_axe
        a.heading-=35*raise_axe
        a.bank+=49*turn

def _body(h,key,t,d,b):
    a=_common(h,key,t,d)
    (_hunter if h else _brute)(a,key,t,d)
    hips=rot(y=a.hip)
    chest=rot(a.lean,a.turn,a.roll)
    pelvis=(a.shift,a.down,a.drift)
    out={'root':[0,a.spin,0,0,0,a.travel],
         'hips':[*angles(hips),*pelvis],'chest':angles(compose(inv(hips),chest)),
         'head':angles(compose(inv(chest),rot(a.nod,a.yaw,a.tilt)))}
    for sign,s in ((-1,'right'),(1,'left')):
        out[s+'_pauldron']=[.12*a.ear+2*a.late,0,sign*(2.72*a.late+.11*a.ear)]
        out['ear_'+s]=[.56*a.ear,sign*(.28*a.ear-3*a.late),sign*(-a.ear*.71+6*a.late)+.18*a.yaw]
    if h:
        out['trade_purse']=[-a.lean*.44,0,a.roll*.4]
        out['back_quiver']=[a.lean*.16,0,-a.roll*.58]
    else:
        for n in ('cape_root','cape_right_sheet','cape_left_sheet'):
            out[n]=[max(-5,a.coat-.67*a.lean),0.,0.]
    if a.gait:
        _legs(out,b,hips,pelvis,*a.gait)
    else:
        for side,sign in (('right',-1),('left',1)):
            leg,shin,foot=(side+x for x in ('_leg','_shin','_foot'))
            joint=b[leg]['offset']
            toe=a.toe if sign<0 else 0.
            lift=max(a.foot*sign,0)
            if key=='recall':lift=1.82*max(0,sign*sin(a.spin*pi/90))
            pos=joint[0]+sign*a.stance,-sign*a.step+(3.84*a.knee if sign<0 else 0)
            if sign<0 and key=='w' and not h:pos=pos[0],pos[1]-lift*.81
            tip=rot(toe,-sign*12)
            floor=max(apply(tip,v)[1] for box in b[foot]['boxes'] for v in box['v'])
            goal=(pos[0],12-floor-lift,pos[1])
            delta=sub(goal,add(apply(hips,joint),pelvis))
            pole=mix((sign*.43,0,-1),(sign*.25,1,-.49),a.knee if sign<0 else 0)
            chain(out,(leg,shin,foot),(6.,4.),delta,pole,tip,True)
            out[leg]=angles(compose(inv(hips),rot(*out[leg])))
    barrel=compose(rot(a.pitch,a.heading),rot(y=a.bank)) if h else compose(rot(a.pitch),compose(rot(y=a.heading),rot(z=a.bank)))
    protract=(1.82*a.brace if not h else 0.)
    s0=apply(chest,(b['right_arm']['offset'][0],0,-1.1-a.reach-protract))
    s1=apply(chest,(b['left_arm']['offset'][0],0,-1.1-protract))
    hook=apply(barrel,(.72,4.27,.82) if h else (0,0,4.04))
    grip=limited(a.grip,s0,10.59)
    if a.brace:
        solve=grip
        for _ in range(9):solve=limited(limited(solve,sub(s1,hook),10.59),s0,10.59)
        grip=mix(grip,solve,a.brace)
    palm=mix(a.free,add(grip,hook),a.brace)
    if a.press:palm=mix(palm,add(grip,apply(barrel,(2.52,2.47,-2.9))),a.press)
    for side,origin,goal,sign in (('right',s0,grip,-1),('left',s1,palm,1)):
        arm,fore,hand=(side+x for x in ('_arm','_forearm','_hand'))
        pole=(sign*1.52,1.46,.62)
        if sign<0:pole=(-1.46,1.28,-.1) if h else (-1.24-.76*a.brace,1.86,.18)
        chain(out,(arm,fore,hand),(5.7,4.98),sub(goal,origin),pole,barrel if sign<0 else None)
        if sign<0 and not h:
            # Keep the single-grip haft transverse to the wrist, even at the
            # end of a wide swing. Both grips take over on the shield breaker.
            lower=compose(rot(*out[arm]),rot(*out[fore]))
            z=unit(sub(barrel[2],mul(lower[1],dot(lower[1],barrel[2])*.96*(1-a.brace))))
            x=unit(cross(barrel[1],z))
            end=x,cross(z,x),z
            out[hand]=angles(compose(inv(lower),end))
        out[arm]=angles(compose(inv(chest),rot(*out[arm])))
    out['right_arm']+=[0,0,-a.reach-protract]
    out['left_arm']+=[0,0,-protract]
    out['weapon']=[0,0,0]
    if key in ('death','revive'):
        f=a.fall
        out['root']=[-16*f if h else 84*f,0,46*f if h else 5*f,-7*f,0,8*f if not h else 0]
        w=_world(b,out)
        bottom=max(o[1]+apply(m,v)[1] for n,(o,m) in w.items()
                if n and not n.startswith('fx_') and n not in ('coin','arrow')
                for box in b[n]['boxes'] for v in box['v'])
        out['root'][4]=24-bottom
    return out,a

@lru_cache(maxsize=64)
def _origin(key,t,d,node):
    b=_origin.rig
    return _world(b,_body(True,key,t,d,b)[0])[node]

def animate(hero,key,t,d,b):
    h=hero=='piglin'
    if h and getattr(_origin,'rig',None) is not b:
        _origin.rig=b
        _origin.cache_clear()
    t=0 if key in LOOP and t>=d-1e-8 else t
    out,a=_body(h,key,t,d,b)
    out.update({n:HIDE for n in b if n.startswith('fx_')})
    w=None
    def anchor(n):
        nonlocal w
        if w is None:w=_world(b,out)
        return w[n]
    def emit(n,p,m,scale=1.,shape=(1.,1.,1.)):
        if scale<=.001:return
        _place(b,out,anchor(b[n]['parent']),n,p,m)
        out[n]=out[n][:6]+[max(.001,v*scale) for v in shape]
    W=lambda lo,up,stop,hi:window(t,lo,up,stop,hi)
    if h:
        out['coin']=HIDE
        shots=FIRE.get(key,())
        salvo=key in ('r','short_salvo')
        index=sum(s<=t+1e-7 for s in shots)-1
        dt=max(0,t-shots[index]) if index>=0 else None
        draw=1.
        if dt is not None:
            draw=1-ramp(dt,0,.05)+ramp(dt,.065 if salvo else .105,.136 if salvo else .329)
        out.update(string_pose('piglin',draw,0,b))
        y=5.62-6.32*draw
        out['ratchet']=[0,0,0,0,y,-3.23]
        gold=key=='gold'
        boost=W(.31,.425,.64,.702) if gold else 0
        if salvo:boost=W(.07,.18,shots[-1],shots[-1]+.11)
        feed=1 if dt is None else ramp(dt,.079,.145) if salvo else ramp(dt,.195,.35)
        out['arrow']=[0,0,0,0,y,-3.56]+[max(.001,feed*(1-boost))]*3
        if boost and feed:
            name='fx_gilt_'+str(min(4,index+1))
            origin,axis=anchor('weapon')
            emit(name,add(origin,apply(axis,(0,y,-3.56))),axis,boost*feed,(1.5 if gold else 1,1,1.5 if gold else 1))
        for i,shot in enumerate(shots):
            age=t-shot
            life=.21 if salvo else .18 if key=='ricochet' else .24
            if not -.00001<=age<=life:continue
            weapon,axis=_origin(key,shot,d,'weapon')
            start=add(weapon,apply(axis,(0,-.7,-3.56)))
            u=max(0,age/life)
            end=add(start,apply(axis,(0,35*u,0)))
            if key=='ricochet':
                end=mix(start,(.16,4.3,-24.),u)
            name='fx_gilt_'+str(i) if salvo or gold else 'fx_black_bolt'
            width=1.51 if gold else 1.26 if key in ('q','crit') else 1.
            emit(name,end,axis,1-ramp(u,.72,1.),(width,1,width))
        if key in ('e','w','ward','gold','pearl','ricochet','weigh','recall'):
            size=1.
            name='coin'
            p,r=anchor('left_hand')
            p=add(p,(0,-1.32,-.72))
            face=rot(-56,25,16)
            if key=='w':
                size=W(.12,.235,.79,1.03)
                p=add(p,(0,-3.55*W(.315,.491,.64,.801),0))
                face=rot(-72,480*t,17)
                for i in range(3):
                    phase=t*5+tau*i/3
                    emit('fx_chip_'+str(i),add(p,(cos(phase)*2.5,1.3,sin(phase)*2.5)),rot(-51,90*i+t*300,17),W(.32,.525,.71,.925))
            if key in ('e','ricochet'):
                size=W(.085,.228,1.2,1.466) if key=='e' else W(.085,.228,.992,1.06)
                if t>=.375:
                    start=add(_origin(key,.375,d,'left_hand')[0],(0,-1.32,-.72))
                    u=min(1,(t-.375)/.30)
                    p=add(mix(start,(.16,4.3,-24.),u),(0,-4.7*sin(pi*u),0))
                    face=rot(-56+522*u,25+78*u+max(0,t-.675)*212,16)
                    size*=1+.62*u
                if key=='ricochet':
                    u=ramp(t,1.01,1.28)
                    emit('fx_gilt_1',(-19*u,4.3+3*u,-24-15*u),rot(-84,52),W(1.01,1.065,1.21,1.285))
            if key=='gold':
                size=W(.115,.21,.345,.456)
            if key=='ward':
                size=W(.115,.21,.35,.458)
            if key=='pearl':
                name='fx_pearl'
                size=W(.145,.26,.893,.95)
                if t>.425:
                    start=add(_origin(key,.425,d,'left_hand')[0],(0,-1.32,-.72))
                    p=mix(start,(1.42,16.,-2.78),ramp(t,.425,.637))
            if key=='weigh':
                size=W(.133,.31,1.64,1.887)
                u=ramp(t,.825,1.35)
                p=add(p,(0,-6*sin(pi*u),0))
                face=rot(-56+720*u,25,16)
            if key=='recall':size=W(.12,.46,2.19,2.76)
            emit(name,p,face,size)
        if key=='nugget':
            purse=anchor('trade_purse')[0]
            for i in range(4):
                u=ramp(t,.14+.072*i,.78+.072*i)
                point=add(mix((3*i-5.,7.,-19.),purse,u),(0,-6*sin(pi*u),0))
                emit('fx_chip_'+str(i),point,rot(720*u,27*i),sin(pi*u)**.5)
        if key in ('death','revive'):
            for i in range(6):
                time=a.t-.4-.072*i
                u=max(0,min(1,time/.76))
                start=_origin('death',.4+.072*i,2.,'trade_purse')[0]
                bounce=sin(pi*ramp(time,.76,1.))
                point=add(mix(start,(3+i*1.48,23.77,-11.+(i%3)*2.29),u),(0,-7*sin(pi*u)-bounce,0))
                emit('fx_chip_'+str(i),point,rot(360*u,65*i,0),ramp(time,0,.19))
    if key=='ward' and h or key=='r' and not h:
        size=W(.401,.607,1.04,1.52) if h else W(.53,.76,1.25,1.7)
        radius=(8+4.5*size) if h else (9+5.12*size)
        for i in range(6):
            ph=tau*i/6+1.32*t
            point=(radius*sin(ph),13+1.07*sin(2*ph+t),-radius*cos(ph))
            emit('fx_guard_'+str(i),point,rot(0,-ph*180/pi,6),size,(1,1.45,1))
    if not h and key=='w':
        emit('fx_fault',(0,23.61,-11.53),rot(),W(.485,.806,1.013,1.291))
    if not h and key=='rupture':
        emit('fx_seal',(0,7.,-21),rot(),W(.52,.69,1.021,1.35))
    if not h and key in ('breach','rupture','q','crit','e','brace','flurry','r','rush','seethe','hurt') or h and key=='pearl':
        active=key in ('rush','seethe')
        at=0 if active else (.925 if h else
            {'r':.575,'e':.575,'brace':.425,'hurt':.125}.get(key,IMPACTS.get(key,(0,))[0]))
        for i in range(6):
            age=t-at
            if key=='flurry':age=t-IMPACTS[key][i//2]
            span=.405 if key in ('hurt','flurry') else .54
            u=(t/d+i/6)%1 if active else max(0,min(1,age/span))
            ph=tau*i/6
            if active:
                p=((-1 if i%2 else 1)*(7.46+i*.53),9-9*u,-2+9*u)
            elif key in ('e','brace','r') or h:
                p=((2+11*u)*sin(ph),16-4*sin(pi*u),(-2.78 if h else a.travel)-(2+11*u)*cos(ph))
            else:
                p=(8*cos(ph)*u,9+7*sin(ph)*u+4*u*u,-8 if key=='hurt' else -18-6*u)
            emit('fx_chip_'+str(i),p,rot(290*u,52*i,11+110*u),sin(pi*u)**.5*(.48 if active else 1.))
    return out
