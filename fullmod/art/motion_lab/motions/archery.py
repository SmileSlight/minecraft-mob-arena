"""Two-bone archery controls, measured from each costume's own bind skeleton.

All goals below are in model pixels, relative to the shoulder line. The string,
arrow and both arms share a single grip transform. Hands need no baked offsets.
"""
from math import asin, atan2, cos, degrees, sin, sqrt, radians, pi

X, Y, Z = (1, 0, 0), (0, 1, 0), (0, 0, 1)
ZERO = (0, 0, 0)
# Rest stance: shoulder yaw, lean, bow cant, crouch, step span, hand height, sway.
STYLE = {
    "skeleton":  (19,  4, -21, .82, 3.65, 4.2, .88),
    "stray":     (26,  8, -34, 1.1, 3.45, 3.4, .68),
    "bogged":    (29, 14, -26, 1.6, 3.0,  5.2, 1.21),
    "parched":   (36,  2, -12, .92, 4.15, 2.8, .56),
    "pillager":  (23,  8,  10, 1.2, 3.40, 3.5, .98),
    "illusioner":(14, -3, -46, .72, 3.00, 2.5, 1.10),
}


def add(a,b): return a[0]+b[0], a[1]+b[1], a[2]+b[2]
def sub(a,b): return a[0]-b[0], a[1]-b[1], a[2]-b[2]
def mul(a,s): return a[0]*s, a[1]*s, a[2]*s
def dot(a,b): return a[0]*b[0]+a[1]*b[1]+a[2]*b[2]
def length(a): return sqrt(dot(a,a))
def unit(a): return mul(a, 1/max(length(a),1.e-9))
def mix(a,b,s): return add(a,mul(sub(b,a),s))
def cross(a,b):
    return a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]


# Matrices are stored as basis columns.
def apply(m,v): return add(add(mul(m[0],v[0]),mul(m[1],v[1])),mul(m[2],v[2]))
def inv(m): return tuple(zip(*m))
def compose(m,n): return tuple(apply(m,c) for c in n)


def rot(x=0,y=0,z=0):
    a,b,c = radians(x),radians(y),radians(z)
    u,v,w = sin(a),sin(b),sin(c)
    d,e,f = cos(a),cos(b),cos(c)
    return ((e*f,e*w,-v), (u*v*f-d*w, u*v*w+d*f, u*e), (d*v*f+u*w,d*v*w-u*f,d*e))


def angles(m):
    y = asin(max(-1,min(1,-m[0][2])))
    if abs(m[0][2]) > .99999999:
        return [degrees(atan2(-m[2][1],m[1][1])),degrees(y),0]
    return [degrees(atan2(m[1][2],m[2][2])),degrees(y),degrees(atan2(m[0][1],m[0][0]))]


def ramp(t,lo,hi):
    u = max(0,min(1,(t-lo)/(hi-lo)))
    return u*u*(3-2*u)


def window(t,a,b,c,d):
    return ramp(t,a,b) * (1-ramp(t,c,d))


def limited(goal, origin, r):
    x = sub(goal,origin)
    return goal if dot(x,x) <= r*r else add(origin,mul(unit(x),r))


def chain(out,names,span,delta,pole,tip,knee=False):
    # Law of cosines. Solve flexion in one plane; orient upper bone and
    # compensate at the wrist, keeping the weapon independent of elbow roll.
    a,b = span
    axis = unit(delta)
    side = unit(cross(axis,pole))
    bend = cross(side,axis)
    dist = max(abs(a-b)+.08,min(length(delta),a+b-.03))
    p = (dist*dist + a*a - b*b)/(2*dist)
    h = sqrt(max(0,a*a-p*p))
    upper = mul(add(mul(axis,p),mul(bend,h)),1/a)
    lower = mul(sub(mul(axis,dist-p),mul(bend,h)),1/b)
    if knee:
        side = mul(side,-1)
    m = side, upper, cross(side,upper)
    n = side, lower, cross(side,lower)
    out[names[0]] = angles(m)
    out[names[1]] = [degrees(atan2(dot(m[2],lower),dot(upper,lower))),0,0]
    out[names[2]] = angles(compose(inv(n),tip)) if tip else [7,0,0]


def sample(hero, action, t, bones):
    import weapons
    t = min(1,max(0,float(t)))
    out = {}
    def rest(b, default): return bones.get(b,{}).get('offset',default)
    crossbow = hero == 'pillager'
    turn,lean,cant,down,stride,height,sway = STYLE[hero]
    cycle = action in ('idle','move')
    running = action == 'move'
    phase = 2*pi*t if cycle else 0
    breath = sin(phase)*sway
    sway2 = sin(phase*2)*sway
    hipturn = 6
    shift = 0
    drift = 0
    lift = 0
    roll = 0
    right_step = left_step = 0
    stance = 1.4
    spread = .48
    nod, glance = 0,0
    aiming = draw = recoil = 0
    attach = 0
    fingers = 0
    flight = -1
    receiver = (-2.05, height, -4.6) if crossbow else (5.9, height, -5.7)
    hand = (-5.2,5.4,-4.4)
    heading = 4 if crossbow else -12
    pitch = -86 if crossbow else -66
    # Aim points use the visible palm positions, in front of the cuirass.
    if action == 'idle':
        down += .16*breath
        turn += 1.6*breath
        lean += .88*breath
        nod -= 1.75*breath
        glance += 4.2*breath - 1.1*sway2
        receiver = add(receiver,(.14*sway2,-.27*breath,.21*breath))
        hand = add(hand,(.28*breath,.17*sway2,.14*breath))
        cant += 2.6*breath
    elif running:
        hipturn = 9*cos(phase)
        turn = (15 if crossbow else 8) - 12*cos(phase)
        roll = 3.4*sin(phase)
        shift = .38*sin(phase)
        down += .95 - .48*cos(phase*2)
        lean += 10
        nod += 1.9*sin(phase*2-.45)
        stance = stride*cos(phase)
        right_step = 3.1*max(0,sin(phase))**1.7
        left_step = 3.1*max(0,-sin(phase))**1.7
        if crossbow:
            receiver = (-1.6, 1.2+.7*sway2,-4.75)
            pitch,cant = -95+3*breath,17+6*breath
        else:
            receiver = (6.8, 3+.76*sway2,-5.25+2*cos(phase))
            hand = (-6.5, 3.65-2*cos(phase), -3.6-4.7*cos(phase))
            cant -= 12
            pitch += 13*cos(phase)
    else:
        # Weight shifts ahead of the hands. A little arm lag remains as the
        # hips settle; none of the following windows change the strike marker.
        set_up = window(t,0,.20,.27,.47)
        base = window(t,.005,.32,.63,.97)
        lead = window(t,.05,.38,.58,.92)
        snap = window(t,.24,.42,.49,.84)
        kick = window(t,.42,.50,.52,.72)
        relax = window(t,.62,.78,.80,1)
        shift = -.56*set_up + .42*lead - .25*kick
        down += .75*set_up + .32*base + .28*relax
        hipturn += 9*base
        spread += .52*base
        lean += 4*set_up - 2*lead - 4*kick + 2*relax
        roll = -3*set_up + 3*kick
        nod = 5*set_up - 7*lead + 2*kick
        if crossbow:
            # Both hands remain on the stock except to throw smoke or rack
            # the repeating crossbow. The stock always fires along local +Y.
            heavy = action == 'q'
            cannon = action == 'r'
            push = kick
            if cannon:
                push = sum(window(t,u,u+.038,u+.046,u+.127)*s
                           for u,s in ((.42,.7),(.546,.75),(.672,.8),(.798,1.35)))
                base = window(t,0,.30,.85,1)
                lead = window(t,.07,.30,.85,.99)
                down += 3.65*base
                stance += 2.42*base
                spread += .7*base
                turn += 8*lead
                lean += 5*base
            aiming = lead
            if action in ('attack','q','r'):
                recoil = push * (1.33 if heavy else 1)
                receiver = mix(receiver,(-1.45,-.92,-4.1),lead)
                receiver = add(receiver,(0,-.34*recoil,1.43*recoil))
                cant = cant*(1-lead)-6*set_up+4*recoil
                pitch -= 4*lead + (18 if heavy else 10)*recoil + 9*set_up
                heading = 4*(1-lead)+(6*sin(12*(t-.42))*lead if cannon else 0)
                lean -= 6*recoil
                drift = 1.02*recoil
                down += (1.45 if heavy else 0)*base
                draw = lead
                starts = [.42,.546,.672,.798] if cannon else [.42]
                last = max((u for u in starts if u<=t),default=None)
                if last is not None:
                    draw *= 1-window(t,last,last+.04,last+.055,last+.113)
                flight = (0 if last is None else (t-last)*122 if t-last < .074 else -1)
                if t<.06: flight=-1
            elif action == 'w':
                # Toss a canister over the left shoulder; drop the muzzle.
                attach = window(t,0,.16,.63,.91)
                turn += 26*lead - 39*set_up
                receiver = add(receiver,(-3.8*lead,1.2*lead,.8*lead))
                hand = mix((3,3,-6.4),(10.6,-6.7,1.2),set_up)
                hand = add(hand,(2,-2,-4.8*window(t,.01,.11,.13,.22)))
                hand = mix(hand,(2.4,-3.6,-11.2),snap)
                hand = add(hand,(-2.8*kick,4.9*kick,0))
                pitch += 26*lead
                roll += 9*lead
            else:
                # Low forward slide. The support hand pulls back to the rack.
                down += 4.24*lead
                lean -= 21*lead
                drift -= 2.3*lead
                stance += 4.3*lead
                left_step += .52*lead
                right_step += .85*lead
                shift -= 1.35*lead
                cant += 40*lead
                receiver = mix(receiver,(-2.37,-.4,-4.55),lead)
                draw = window(t,.19,.46,.58,.79)
                pitch += 14*lead
        elif action == 'attack' or (action == 'q' and hero != 'skeleton') or (action == 'r' and hero in ('skeleton','parched')):
            sniper = hero=='parched' and action=='q'
            volley = hero=='skeleton' and action=='r'
            triple = hero=='parched' and action=='r'
            if triple:
                base = window(t,0,.26,.817,.994)
                hipturn = 6+12*base
            # Stagger feet, clear the chest with a side-on stance, raise both
            # hands together, and draw under the cheek before the release.
            aiming = window(t,.04,.371,.82 if triple else .54,.99)
            attach = window(t,.024,.227,.42,.478)
            draw = ramp(t,.169,.355)
            recoil = 0
            for u in ((.42,.596,.772) if triple else (.42,)):
                if t >= u:
                    dt = t-u
                    reload = triple and u<.7
                    draw = 1-ramp(dt,0,.037)+(ramp(dt,.073,.156) if reload else 0)
                    flight = (dt*128 if dt<.114 else -1)
                    if reload and dt>.092: flight=0
                    attach = 1-ramp(dt,0,.061)+(ramp(dt,.066,.137) if reload else 0)
                    fingers = window(dt,0,.037,.062,.148 if reload else .22)
                    recoil = window(dt,0,.046,.058,.158 if reload else .22)
            if t<.42 and t>.135:
                flight = 0
            power = (1.36 if sniper or volley else 1) * (.83 if hero=='illusioner' else 1)
            recoil *= power
            turn = turn*(1-aiming) + 67*aiming - 3*recoil
            lean += 3.1*base - 4.4*recoil
            stance += 1.28*base
            down += .78*base
            receiver = mix(receiver,(.3,1.1,-5.4),window(t,0,.20,.22,.40))
            pitch -= 12*set_up
            cant -= 14*set_up
            # Aim in the actual draw plane rather than rotating a static bow.
            desired = -90
            aimed_cant = {'skeleton':-2,'stray':9,'parched':1,'bogged':-14,'illusioner':-8}[hero]
            if sniper:
                down += 3.94*base
                stance += 2.75*base
                spread -= .4*base
                right_step += .7*base
                lean += 7.2*base
                nod += 4.8*lead
            elif volley:
                down += .9*set_up
                lean -= 17*lead
                desired = -129
                nod -= 20*lead
            elif action == 'q' and hero=='stray':
                down += 1.6*base
                aimed_cant = -57
                roll -= 11*lead
                shift -= 1.45*lead
            elif action == 'q' and hero=='bogged':
                lean += 4*lead
                roll += 16*lead
                aimed_cant = 42
                stance += 1.1*base
            elif action == 'q' and hero=='illusioner':
                aimed_cant = -72
                lean -= 12*base
                shift += 1.46*lead
                nod += 4*lead
            elif triple:
                stance += .80*base
                desired -= 7*aiming
                down += 1.54*base
                glance += 6*sin(17*(t-.42))*aiming
            heading = heading*(1-aiming) + glance
            cant += (aimed_cant-cant)*aiming + 6.8*recoil
            pitch += (desired-pitch)*aiming - 3.4*recoil
            axis = apply(rot(pitch,heading),Y)
            goal = add((-1.28,-1.04,-3.34),mul(axis,9.44))
            receiver = mix(receiver,goal,aiming)
            receiver = add(receiver,(0,.38*recoil,.47*recoil))
            hand = mix(hand,(-2.4,-1.42,-3.4),window(t,.13,.34,.806 if triple else .52,.995 if triple else .79))
            hand = add(hand,(-2.0*fingers,.35*fingers,2.45*fingers))
        else:
            # Non-projectile actions use an unoccupied draw hand.
            turn += 9*lead
            if hero == 'skeleton':
                if action == 'q':
                    # Wind the bone blade behind the shoulder then pronate.
                    turn += 32*set_up-59*snap
                    hand = mix(hand,(-9.7,-4.4,2.1),set_up)
                    hand = mix(hand,(-1.1,-1.45,-10.7),snap)
                    hand = add(hand,(4.5*kick,3.2*kick,1.5*kick))
                    receiver = add(receiver,(2.2*lead,0,4.8*lead))
                    roll += 9*set_up-11*lead
                    lean += 11*snap
                elif action == 'w':
                    turn -= 21*lead
                    receiver = mix(receiver,(1.2,-1.2,-7.8),lead)
                    cant += (51-cant)*lead
                    pitch -= 24*lead
                    hand = mix(hand,(-2.2,1.2,-6.9),lead)
                    down += 2.32*base
                    drift += 1.08*kick
                    lean -= 8*kick
                else:
                    down += 2.7*base
                    drift += 3*snap
                    lean += 19*lead
                    right_step += 2.4*lead
                    stance += 3.2*lead
                    turn += 19*lead
                    hand = mix(hand,(-7,1,5),lead)
                    receiver = mix(receiver,(.45,.67,-8.5),lead)
                    pitch -= 22*lead
                    cant -= 35*lead
            elif hero == 'stray':
                if action == 'w':
                    down += 2.37*set_up
                    turn -= 38*lead
                    hand = mix(hand,(-4,6.3,-6),set_up)
                    hand = mix(hand,(-1,-6,-9),snap)
                    lean += 12*set_up-10*snap
                    receiver = mix(receiver,(9,2,.9),lead)
                    cant += 26*base
                elif action == 'e':
                    down += 5.56*base
                    drift -= 2.6*lead
                    shift -= 1.8*lead
                    roll -= 25*lead
                    lean -= 28*lead
                    stance += 4.75*lead
                    right_step += 1.7*lead
                    hand = mix(hand,(-9,7.4,1),lead)
                    receiver = mix(receiver,(8,1,-5),lead)
                    cant -= 39*lead
                else:
                    turn += 26*set_up-39*snap
                    receiver = mix(receiver,(5,-8,-7),lead)
                    hand = mix(hand,(-8,-7,-4.5),lead)
                    pitch -= 36*lead
                    cant += 54*snap
                    nod -= 26*lead
                    down -= .46*lead
            elif hero == 'bogged':
                if action == 'w':
                    # Plant the mushroom under the leading arm.
                    turn -= 47*lead
                    lean += 34*lead
                    roll -= 15*lead
                    down += 4.7*lead
                    hand = mix(hand,(-5.6,8.3,-6.1),lead)
                    receiver = mix(receiver,(11.45,-2.35,-2.9),lead)
                    cant -= 42*lead
                elif action == 'e':
                    turn -= 16*snap
                    hand = mix(hand,(-8,-.9,-7),set_up)
                    hand = mix(hand,(-1,.35,-4.7),snap)
                    receiver = mix(receiver,(3,-.51,-5.4),snap)
                    lean -= 16*snap
                    shift -= 1.8*snap
                    roll += 9*snap
                else:
                    turn += 27*set_up-58*snap
                    down += 2*set_up
                    lean -= 19*snap
                    hand = mix(hand,(-8,5,2),set_up)
                    hand = mix(hand,(-1.2,-7,-8),snap)
                    receiver = mix(receiver,(8,-3.2,-8),snap)
                    cant += 56*lead
                    nod -= 12*snap
            elif hero == 'parched':
                if action == 'w':
                    hand = mix(hand,(-1,-3,-7),lead)
                    receiver = mix(receiver,(1.1,-1,-8),lead)
                    turn -= 25*base
                    pitch -= 23*lead
                    cant += 15*lead
                    lean += 9*lead
                    glance -= 9*lead
                else:
                    launch = window(t,.15,.37,.47,.68)
                    lift -= 3.84*launch
                    drift += 3.15*lead
                    down += 2.36*set_up + 2.9*window(t,.54,.69,.70,.93)
                    stance += 1.66*lead
                    left_step += 2.5*launch
                    right_step += 4.6*launch
                    turn += 26*lead
                    lean += 13*lead
                    hand = mix(hand,(-5,2.5,7),lead)
                    cant -= 44*lead
                    receiver = mix(receiver,(3,1,-9),lead)
            else:
                # Mirror feints: arms open in opposite directions, then fold
                # inward with the turn or fan high to direct the reflections.
                if action == 'w':
                    turn += 58*lead
                    hipturn += 21*lead
                    shift -= 3.4*lead
                    roll -= 16*lead
                    hand = mix(hand,(-4.9,-3.1,-5.8),lead)
                    receiver = mix(receiver,(3.5,0,-7),lead)
                    cant -= 49*lead
                    glance -= 30*lead
                elif action == 'e':
                    turn -= 64*snap
                    drift -= 3.5*lead
                    down += 2.9*set_up
                    lean += 24*lead
                    hand = mix(hand,(-1,-1,-9.1),snap)
                    receiver = mix(receiver,(11.8,-1.2,-1.8),lead)
                    left_step += 1.8*lead
                    right_step += 2.5*lead
                    lift -= 1.2*lead
                    cant -= 42*lead
                else:
                    turn -= 21*lead
                    lean -= 11*lead
                    nod -= 22*lead
                    down += 1.18*set_up - .38*lead
                    hand = mix(hand,(-12,-6.2,-3),lead)
                    receiver = mix(receiver,(12,-6.2,-3),lead)
                    pitch -= 37*lead
                    cant += 69*lead

    # Torso rotation about a waist pivot. The head tracks independently.
    hips = rot(y=hipturn)
    frame = rot(lean,turn,roll)
    out['root'] = [0,0,0,0,lift,0]
    out['hips'] = [0,hipturn,0,shift,down,drift]
    out['chest'] = angles(compose(inv(hips),frame))
    out['head'] = angles(compose(inv(frame),rot(nod+3,glance+.12*turn,roll*.45)))
    # Feet plant at a fixed ankle height. The positive knee bend points the
    # shin back toward the sole during the swing, never out to the side.
    for side,sign,rise in [('left',1,left_step),('right',-1,right_step)]:
        key = side+'_leg'
        hip = rest(key,(2*sign,0,0))
        spans = (rest(side+'_shin',(0,6,0))[1],rest(side+'_foot',(0,4,0))[1])
        foot = (hip[0]+sign*spread, sum(spans)-rise, -sign*stance)
        goal = sub(foot,add(apply(hips,hip),(shift,down,drift)))
        pole = (sign*.34,0,-1)
        plant = 0
        if hero == 'parched' and action == 'q':
            # The rear knee comes to earth as the toes roll under the boot.
            plant = base if side == 'right' else 0
            pole = mix(pole,(0,1,-.45) if plant else (.18,0,-1),base)
        tip = rot(14*rise+48*plant,sign*-12,0)
        chain(out,(key,side+'_shin',side+'_foot'),spans,goal,pole,tip,True)
        out[key] = angles(compose(inv(hips),rot(*out[key])))

    # The opposing hands are not independent paths: constrain the grip to
    # the overlap of the two shoulder spheres whenever the string is held.
    holder,helper = ('right','left') if crossbow else ('left','right')
    def arm(side):
        local = rest(side+'_arm',(5 if side=='left' else -5,-8,0))
        s = apply(frame,(local[0],local[1]+8,local[2]))
        span = rest(side+'_forearm',(0,5,0))[1],rest(side+'_hand',(0,5,0))[1]
        return s,span
    s0,l0 = arm(holder)
    s1,l1 = arm(helper)
    weapon = compose(rot(pitch,heading),rot(y=cant))
    local = (0,5-3.2*draw if action=='e' else 5,0) if crossbow else (0,-2-8*min(1,draw+fingers),-.7)
    hook = apply(weapon,local)
    contact = 1-attach if crossbow else attach
    grip = limited(receiver,s0,sum(l0)-.11)
    if contact>0:
        m = grip
        for _ in range(8):
            m = limited(m,sub(s1,hook),sum(l1)-.12)
            m = limited(m,s0,sum(l0)-.1)
        grip = mix(grip,m,contact)
    support = mix(hand,add(grip,hook),contact)
    for side,origin,span,goal in ((holder,s0,l0,grip),(helper,s1,l1,support)):
        main = side==holder
        sign = 1 if side=='left' else -1
        pole = (.83*sign,1,.51)
        if not crossbow:
            pole = mix(pole,(1.28,.55,.28),aiming) if main else mix(pole,(-1.18,-.24,1.1),aiming)
        names=side+'_arm',side+'_forearm',side+'_hand'
        chain(out,names,span,sub(goal,origin),pole,weapon if main else None)
        out[names[0]]=angles(compose(inv(frame),rot(*out[names[0]])))
    out.update(weapons.pose(hero,draw,flight,bones))
    # Flexible cloth trails the torso. Bind decorations are rigid unless
    # their own bone exists, so no scales or offsets need to be guessed.
    for b in bones:
        if b.startswith(('scarf_','hip_kelp_','tattered_cloth','cloak_','cape_')):
            out[b] = [-(lean-STYLE[hero][1])*.58 + 6*breath-14*recoil, (turn-STYLE[hero][0])*.15, 2*sway2]
    return out
