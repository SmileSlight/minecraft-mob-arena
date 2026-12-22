"""Detachable bombard conversion. Controls are in the shoulder frame.
+Y advances along the bore. A sliding handle drives the support hand IK.
"""
from math import pi, sin
from motions.archery import add, sub, mul, rot, inv, compose, mix, apply, ramp, window, limited
from motions.skeleton_reactions import _place, _turn
from weapons import _bone, _block, _taper

SOCKET = (0,12.56,-3.72)
HANDLE = (3.24,2.52,3.57)
CENTRE = (0,2.38,0)
RELEASE = .85
HIDDEN = [0,0,0,0,0,0,.001,.001,.001]

def equip(b):
    tube = _bone(b, 'sleeve', 'weapon', SOCKET)
    crown = _bone(b, 'sleeve_tip', 'sleeve')
    handle = _bone(b, 'sleeve_bolt', 'sleeve', HANDLE)
    for s in (-1,1):
        _block(tube,'#42373c',s*1.13,2.04,0,.49,4.08,2.02)
        _block(tube,'#70524a',0,2.04,s*1.02,2.28,4.08,.46)
        _block(tube,'#deb474',s*1.22,1.96,-1.04,.37,4.1,.31)
        _block(tube,'#bc3727',s*1.4,2.02,0,.13,3.88,.32)
        for y in (.25,3.78):
            _block(tube,'#ce965b',s*1.43,y,0,.26,.52,2.62)
            _block(tube,'#a67b48',0,y,s*1.29,2.86,.52,.24)
        for y in (.87,1.46,2.05,2.64,3.23):
            _block(tube,'#261d23',s*1.4,y,-.58,.12,.26,.58)
        _block(crown,'#55434a',s*.82,2.2,0,.29,4.3,1.43)
        _block(crown,'#42373c',0,2.2,s*.77,1.54,4.3,.29)
        _block(crown,'#fd8e3f',s*.98,2.35,0,.08,3.6,.17)
        _block(crown,'#da9b57',s*1.05,4.26,0,.29,.56,2.22)
        _block(crown,'#9c6944',0,4.26,s*1.04,2.22,.56,.29)
        _taper(crown,'#e9c07d',(s*1.19,4.01,0),(s*1.44,5.04,-.42),.52,.08)
    _block(crown,'#191821',0,4.31,0,1.57,.18,1.57)
    _block(crown,'#f88841',0,4.45,0,.59,.05,.59)
    # The bronze rail is fixed to the receiver. A separate pawl runs along it.
    _block(tube,'#976641',1.59,1.78,.85,.38,3.24,.41)
    _taper(handle,'#e1b676',(-1.69,0,-2.69),(0,0,0),.43,.47)
    _block(handle,'#56262a',0,0,0,.73,1.64,.75)
    for s in (-1,1):
        _block(handle,'#e3a855',0,s*.84,0,.85,.22,.86)

def phase(key,t,duration):
    if key in ('aim','fire','finale','track'):return 'locked',0.
    if key in ('r','stow','cancel','to_run') and t>=duration-1.700001:
        return 'unmount',t-(duration-1.7)
    if key in ('r','cancel','to_run','deploy'):
        if t<=1.35:return 'mount',t
        return 'locked',0.
    return 'off',0.

def rig(b,out,key,t,duration,grip,barrel,s1,support):
    """Draw the folded kit, push it onto the bore and rack its side lever."""
    stage,u=phase(key,t,duration)
    out['sleeve']=HIDDEN
    out['sleeve_tip']=out['sleeve_bolt']=[0,0,0,0,0,0]
    if stage=='off':return support
    receiver=(add(grip,apply(barrel,(0,.32,-.48))),barrel)
    axis=barrel
    anchor=add(receiver[0],apply(axis,SOCKET))
    extend=1.
    pull=0.
    visible=1.
    if stage=='mount':
        visible=ramp(u,.18,.33)
        extend=ramp(u,.86,1.08)
        pull=window(u,.815,.975,.997,1.095)
        take=ramp(u,.265,.58)
        seat=1-ramp(u,.58,.80)
        axis=_turn(rot(-112,-58,20),barrel,take)
        latch=sub(HANDLE,(0,1.93*pull,0))
        dock=add(anchor,apply(axis,(0,3.36*seat,0)))
        grasp=add(dock,apply(axis,latch))
        hand=mix((9.58,7.81,-4.36),grasp,take)
        hand=add(hand,mul((1.75,-1.3,-.62),sin(pi*take)))
        hand=limited(hand,s1,10.74)
        if u<.8:anchor=sub(hand,apply(axis,latch))
        hold=window(u,0,.245,1.03,1.32)
        support=mix(support,hand,hold)
        support=add(support,(0,2.38*(1-hold)*hold*4,0))
    if stage=='unmount':
        extend=1-ramp(u,.37,.59)
        pull=window(u,.315,.416,.456,.60)
        latch=sub(HANDLE,(0,1.93*pull,0))
        withdraw=ramp(u,.48,.70)
        dock=add(anchor,apply(axis,(0,3.36*withdraw,0)))
        toss=ramp(u,.69,1.)
        hand=mix(add(dock,apply(axis,latch)),(15.28,1.48,-3.76),toss)
        hand=limited(hand,s1,10.74)
        axis=compose(axis,rot(-42*toss,0,-36*toss))
        if u>.48:anchor=sub(hand,apply(axis,latch))
        hold=window(u,.045,.314,.937,1.256)
        support=mix(support,hand,hold)
        support=add(support,(0,2.42*(1-hold)*hold*4,0))
    out['sleeve_tip']=[0,0,0,0,3.4*extend,0]
    # Fold the handle against the jacket when the supporting palm leaves it.
    fold=1.
    if stage=='mount':fold=ramp(u,1.09,1.3)
    if stage=='unmount':fold=1-ramp(u,.04,.26)
    out['sleeve_bolt']=[0,0,0,-1.16*fold,-1.93*pull,-2.02*fold,
                        1-.7*fold,1,1-.7*fold]
    if visible:
        del out['sleeve']
        _place(b,out,receiver,'sleeve',anchor,axis)
        if visible<1:out['sleeve']+=3*[visible]
    return support

def discard(b,out,origin,receiver,dt):
    """Rotate about the free sleeve centre. Clear the stance then hit the floor."""
    if dt>=.80:
        out['sleeve']=HIDDEN
        return
    base,initial=origin
    centre=add(base,apply(initial,CENTRE))
    v=min(1.,dt/.54)
    bounce=ramp(dt,.54,.76)
    air=add(centre,(10.7*v+2.21*bounce,
                    (22.32-centre[1])*v*v-10*v*(1-v)-1.35*sin(pi*bounce),
                    1.6*v+.4*bounce))
    turn=compose(rot(430*dt,0,-204*dt),initial)
    turn=_turn(turn,compose(rot(-90,17+20*bounce),rot(y=180)),ramp(dt,.38,.54))
    scale=max(.001,1-ramp(dt,.65,.7999))
    _place(b,out,receiver,'sleeve',sub(air,apply(turn,mul(CENTRE,scale))),turn)
    out['sleeve']=out['sleeve'][:6]+[scale]*3
