"""Kinematic previews for the two four-footed bombers and two sprung cubes.

Coordinates and rotations are in the character's modelling space. Positive lift
points up; forward reach points towards -Z. All silhouettes return to rest.
"""

from math import asin, atan2, cos, degrees, pi, radians, sin, sqrt, tau


def smooth(x):
    x = min(1., max(0., x))
    return x*x*(3-2*x)


def beat(t, start, high, end):
    """Ease in, settle, then ease back to neutral."""
    return smooth((t-start)/(high-start))*smooth((end-t)/(end-high))


def arc(t, a, b):
    """Ballistic flight between a push-off and a foot strike."""
    u = (t-a)/(b-a)
    return max(0., 4*u*(1-u))


def sub(a, b):
    return [x-y for x, y in zip(a, b)]


def add(a, b):
    return [x+y for x, y in zip(a, b)]


def scale(a, s):
    return [x*s for x in a]


def dot(a, b):
    return sum(x*y for x, y in zip(a, b))


def unit(v):
    return scale(v, 1 / max(1e-6, sqrt(dot(v, v))))


def rotate(m, v):
    return [dot(row, v) for row in m]


def local(parent, child):
    return [[dot(row, col) for col in zip(*child)] for row in zip(*parent)]


def rot(x, y, z):
    a, b, c = map(radians, (x, y, z))
    s, t, u, i, j, k = sin(a), sin(b), sin(c), cos(a), cos(b), cos(c)
    return [[k*j, k*t*s-u*i, k*t*i+u*s],
            [u*j, u*t*s+k*i, u*t*i-k*s], [-t, j*s, j*i]]


def angles(m):
    return [degrees(atan2(m[2][1], m[2][2])),
            degrees(asin(max(-1., min(1., -m[2][0])))),
            degrees(atan2(m[1][0], m[0][0]))]


def align(a, b):
    """Shortest-arc rest-to-pose swing, without twisting a broad paw."""
    (i, j, k), (l, m, n) = unit(a), unit(b)
    x, y, z = j*n-k*m, k*l-i*n, i*m-j*l
    d = 1/max(1e-5, 1+i*l+j*m+k*n)
    return [[1-d*(y*y+z*z), d*x*y-z, d*x*z+y],
            [d*x*y+z, 1-d*(x*x+z*z), d*y*z-x],
            [d*x*z-y, d*y*z+x, 1-d*(x*x+y*y)]]


def feet(out, bones, charged, torso, shift, stride, t, tuck, lead, lift):
    """Two-link IK for all four feet. Opposite diagonal pairs leave in turn."""
    # Charge trails are modelled in standing rest space. Invert torso banking
    # at that joint, then carry the two forks with the front paws.
    if charged:
        inv = list(zip(*torso))
        out['storm_arc_lower'] = angles(inv) + rotate(inv,scale(shift,-1))
    for side, sign in (('right', -1), ('left', 1)):
        for end, fore in (('front', -1), ('rear', 1)):
            key = ('%s_%s_leg' % (side, 'hind' if fore > 0 else end)
                   if charged else 'leg_%s_%s' % (end, side))
            knee, pad = key+'_knee', key+'_pad'
            if pad not in bones:
                continue
            hip, thigh, calf = (bones[k]['offset'] for k in (key, knee, pad))
            anchor = add(add(hip, thigh), calf)
            phase = (t + (.5 if sign*fore == 1 else 0) + .04*fore) % 1
            # Weight bearing occupies 58% of a stride. Ease only in flight.
            f = min(1, phase/.42)
            swing = sin(pi*f)**2
            dx = 1-2*smooth(f)+2*max(0, (phase-.42)/.58)
            ankle = add(anchor, [sign*(.28*stride*swing+.8*tuck),
                                 -2.4*stride*swing-tuck*(2.9+.3*fore),
                                 1.7*stride*dx + fore*(.7*tuck + .8*lead) + lift])
            if charged and fore < 0:
                flare = sin(6*t*tau)*.18*(stride+lead)
                delta = sub(ankle, anchor)
                out['storm_arc_lower_'+side] = [0,sign*flare*10,0,
                                               delta[0]+sign*(flare+.68*lead),delta[1],delta[2]]
            target = sub(ankle, add(rotate(torso, hip), shift))
            axis = unit(target)
            # Bias compression outwards and away from the opposite pair.
            pole = [sign*.92, -.15, fore*.45]
            pole = unit(sub(pole, scale(axis, dot(pole, axis))))
            a, b = sqrt(dot(thigh, thigh)), sqrt(dot(calf, calf))
            length = max(.01, sqrt(dot(target, target)))
            reach = max(1., length/(a+b))
            along = (length*length + (a*a-b*b)*reach**2)/(2*length)
            bend = sqrt(max(0, (a*reach)**2-along**2))
            upper = add(scale(axis, along), scale(pole, bend))
            upper_m = align(thigh, upper)
            lower_m = align(calf, sub(target, upper))
            out[key] = angles(local(torso, upper_m))
            out[knee] = angles(local(upper_m, lower_m)) + scale(thigh, reach-1)
            paw = rot(fore*(16*stride*swing + 29*tuck), -sign*8*tuck, sign*7*tuck)
            out[pad] = angles(local(lower_m, paw)) + scale(calf, reach-1)


def bomber(charged, action, t, bones):
    """A powder cask counterweighted by its tail, or a hard electric ram."""
    out = {}
    idle, run = action == 'idle', action == 'move'
    cycle = t if idle or run else 0.
    wave = cycle*tau
    breath = sin(wave)
    squash = recoil = burst = power = launch = air = sail = drift = spin = 0.
    pitch, yaw, roll = (5 if charged else 7) + breath*1.8, 0., 0.
    nod, look, bank = -pitch*.72, 0., 0.
    if idle:
        sniff = beat(t, .13, .32, .58)-.56*beat(t, .59, .72, .9)
        look, nod, bank = 18*sniff, nod+5*sniff, -4*sniff
        roll, yaw = 1.4*breath, 3*sniff
        power = .22*beat(t, .32, .48, .73)
    elif run:
        pitch += 8+3*sin(2*wave)
        yaw = -6*breath
        roll = 3*cos(wave)
        nod, look = -pitch*.84 - 3*cos(2*wave), -yaw*.6
        squash = .38*cos(2*wave+.4)
    else:
        wind, strike, echo = beat(t, 0, .27, .414), beat(t, .26, .42, .675), beat(t, .416, .64, 1)
        ring = beat(t, .62, .78, .96)
        power = wind*.55 + strike*.9 + echo*.36
        if action == 'attack':
            # Twist to one side, then meet the target with the squared brow.
            sway = 1 if charged else -1
            pitch += -11*wind + (26 if charged else 22)*strike - 7*echo
            yaw, roll = sway*(17*wind-9*strike), sway*(5*wind-4*strike)
            nod += 8*wind - 13*strike + 4*echo
            squash, drift = .83*wind+.48*strike, wind-1.2*strike
            burst = strike
        elif not charged and action == 'q':
            # The powder pack rolls up the back and pitches over the head.
            pitch += -18*wind+14*strike-6*echo
            yaw, roll = 17*wind-19*strike+4*echo, 8*wind-6*strike
            nod += -13*wind+20*strike-11*echo
            look, bank, squash = -yaw*.72, -roll, .8*wind-.24*strike
            launch = beat(t, .16, .38, .57)
        elif charged and action == 'q':
            pitch += 10*wind + 18*strike - 12*echo
            yaw, roll = -21*wind+8*strike, 4*wind-3*strike
            look, nod = -yaw, -15*wind-8*strike+7*echo
            squash, burst = 1.05*wind+.5*echo, strike+ring*.5
            power += .65*beat(t, .1, .33, .48)
        elif not charged and action == 'w':
            air = arc(t, .33, .81)
            land = beat(t, .735, .82, 1)
            squash = 1.35*wind-.42*air+1.05*land
            pitch += 18*wind-15*strike+10*echo+9*land
            nod += -14*wind+8*strike+7*echo
            sail, burst, drift = 10*air, strike+land, -3.4*air
            recoil = 1.1*land
        elif charged and action == 'w':
            air = arc(t, .24, .62)
            squash = .94*beat(t, 0, .22, .35) + .95*echo
            pitch += 55*air-9*echo
            nod -= 36*air
            roll, bank = -13*air, 8*air
            drift, sail, burst = -6*air, 4*air, strike
        elif not charged and action == 'e':
            charge = beat(t, .12, .46, .73)
            squash = .9*wind-.6*strike+.92*echo-.28*ring
            burst = 1.7*charge
            pitch += 12*wind-12*charge+8*echo
            nod -= 11*charge
            power += charge
        elif charged and action == 'e':
            # Curl towards the capacitor before the magnetic snap.
            pitch += -13*wind+17*strike-9*echo
            yaw, look = 28*wind-16*strike+6*echo, -17*wind+7*strike
            squash = -.28*wind+1.1*strike-.16*echo
            burst, power = wind+echo, 1.55*strike+.85*ring
        elif not charged and action == 'r':
            # Detonate, then turn backwards once around the centre of mass.
            air = arc(t, .42, .878)
            land = beat(t, .81, .88, 1)
            spin = -360*smooth((t-.42)/.458)
            pitch += 17*wind-7*strike+9*land
            nod += -5*wind+12*air-7*land
            squash = 1.14*wind-.05*strike+.85*land
            drift, sail = -3*wind+6*air, 15*air
            burst, power = 1.9*strike+.5*land, 1.8*strike+wind
        elif charged and action == 'r':
            air = arc(t,.28,.835)
            thunder = sum(beat(t,x-.08,x,x+.09) for x in (.42,.58,.74))
            pitch += 16*wind-13*air+6*thunder
            yaw, look = -23*wind+30*air-12*thunder, 16*wind-19*air
            nod += -30*air+9*thunder
            sail, squash = air*(4.4-.8*thunder), wind+.72*beat(t,.76,.84,1)
            power, burst = thunder+air, .5*air+.6*thunder

    # Rotate about the hips rather than the neck. Legs follow the contact plane.
    fulcrum = [0, 15.55, .715]
    torso = rot(pitch, yaw, roll)
    shift = add(sub(fulcrum, rotate(torso, fulcrum)),
                [.08*roll, 1.04+.18*breath+1.47*squash, 0])
    out['body'] = [pitch, yaw, roll] + shift
    out['head'] = [nod, look, bank, 0, .24*squash, -.36*power]
    expansion = 1 + .09*burst + .032*squash + .006*breath
    # Keep the spin axis over the hips, not at ground level.
    rotation = radians(spin)
    height = 1 + .027*burst - .032*squash
    out['root'] = [spin,0,0,0,-sail+14*(height*cos(rotation)-1) if spin else -sail,
                   drift+14*height*sin(rotation),expansion,height,expansion]
    feet(out,bones,charged,torso,shift,float(run),cycle,air,burst,-.1*power)
    wag = sin(wave-.55)-sin(-.55)
    out['tail_0'] = [11+9*breath+29*air-12*power, 12*wag-1.4*yaw, roll]
    out['brush'] = [10*wag-21*air+13*power, -8*breath-yaw*.5, 3*roll]
    for side, sign in (('right',-1),('left',1)):
        out['brow_plate_'+side] = [5*power, 0, sign*(8*power+4*breath)]
        out['brow_tip_'+side] = [-7*power, 0, -sign*7*power]
    out['face_embers'] = [0,0,0,0,0,-.18*power,1+.02*burst,1+.06*burst,1]
    if charged:
        out['capacitor_cup'] = [-12*power+8*recoil, 0, roll*.6]
        out['capacitor_crystal'] = [0, 17*power+8*breath, 0, 0, -1.4*power, 0,
                                   1+.18*power,1+.15*power,1+.18*power]
        for index,key in enumerate(('storm_arc_upper','storm_arc_middle')):
            flutter = sin((5+index)*wave)*.09+power*(.18+.08*sin(t*6*tau+index))
            size = 1 + .87*flutter
            out[key] = [0, (1 if index%2 else -1)*48*flutter, 0, 0, -.15*power, 0,
                        size, 1+.1*flutter, size]
    else:
        out['powder_tank'] = [-22*launch+12*power-9*air, -yaw*.46, -roll, 0, -2.2*launch, 0]
        out['fuse'] = [-pitch*.47-16*launch+25*recoil, -yaw*.35, 8*breath-13*power]
        flicker = .14*sin(5*wave)+.19*power
        out['fuse_flame'] = [0,0,-6*wag,0,0,0,1+flicker,1+2*flicker,1+flicker]
        out['fuse_smoke'] = [-nod*.32, 0, -8*breath, 0,-.6*power,.45*power]
        for i in range(6):
            scale_smoke = 1+.26*sin(2*wave-.85*i)+.1*power
            out['fuse_smoke_'+str(i)] = [0,0,0,.23*sin(wave-.52*i),-.18*sin(2*wave-i),.08*i*power,
                                         scale_smoke,scale_smoke,scale_smoke]
    return out


def jelly(action, t):
    """Constant-volume bounce. The denser centre overshoots the mantle."""
    wind, hit = beat(t,0,.247,.402), beat(t,.275,.42,.63)
    echo, settle = beat(t,.425,.58,.82), beat(t,.63,.77,1)
    phase = tau*t if action in ('idle','move') else 0.
    ripple = sin(phase)
    squash = .035*ripple
    lift = yaw = reach = cross = frown = split = 0.
    push = 0.
    spread = 0.
    blink = beat(t,.57,.605,.648) if action=='idle' else 0.
    twist = .08*sin(2*phase)
    if action=='idle':
        yaw = 5*ripple
        spread = .12*ripple
    elif action=='move':
        jump = arc(t,.187,.805)
        lift = 6.6*jump
        squash += .22*beat(t,0,.13,.205)-.19*beat(t,.125,.26,.47)
        squash += .07*beat(t,.245,.48,.64)-.14*beat(t,.502,.705,.818)
        squash += .26*beat(t,.764,.832,.97)
        push = .49*jump
        twist += .55*sin(phase)*jump
    elif action=='attack':
        squash = .14*wind-.07*hit+.12*echo-.04*settle
        yaw = 19*wind-21*hit+7*echo
        reach, cross, push = hit-.34*wind, 1, hit
        frown, twist = hit, -.32*wind+.42*hit
    elif action=='q':
        # Gather two balls of gel, then open both palms on the same frame.
        squash = .23*wind-.20*hit+.17*echo-.07*settle
        reach = 1.13*hit-.6*wind+.35*settle
        spread, push, frown = .74*wind+.18*echo, .95*hit, hit
        lift = 1.4*arc(t,.31,.57)
    elif action=='w':
        # Suction is communicated by a fast reversal of the spread.
        lift = 8.8*arc(t,.115,.42)
        squash = (.21*beat(t,0,.09,.136)-.25*beat(t,.09,.27,.404)
                  +.37*beat(t,.36,.438,.55)-.28*echo+.07*settle)
        spread, push = 1.03*wind+.77*hit-.9*echo, .75*wind
        reach, frown = .62*hit+.89*echo, .85*hit
        blink = beat(t,.377,.431,.48)
    elif action=='e':
        # The hands press a trampoline into place and lift on its rebound.
        squash = -.16*wind+.32*hit-.18*echo+.15*settle
        spread, reach = .6*wind+.7*echo, .64*hit
        push = 1.15*hit-.18*echo
        frown = -1.25*wind+1.19*hit-.65*echo+.5*settle
        twist = -.28*wind+.2*echo
    elif action=='r':
        lift = 13*arc(t,.092,.42) + 1.8*arc(t,.536,.73)
        squash = (.27*beat(t,0,.076,.135)-.31*beat(t,.08,.246,.387)
                  +.43*beat(t,.35,.443,.55)-.22*echo+.13*settle)
        split = arc(t,.435,.91)
        spread, frown = -.33*wind+.82*hit+.64*split, hit-.62*wind
        yaw = -23*wind+10*hit-7*echo
        blink = beat(t,.37,.437,.51)
        push, twist = .64*wind+.3*hit, .54*wind-.28*split

    height = 1-squash
    depth = 1/sqrt(height)
    out = {'body': [0,yaw,0,0,10.8*squash-lift,-2.34*push,depth,height,depth]}
    inertia = squash*3.25
    out['core'] = [inertia*8,-.46*yaw,twist*9,twist,.23*ripple+inertia,-.36*reach,
                   1-squash*.21,1+squash*.22,1-squash*.21]
    out['face'] = [0,-3*ripple,0,0,-.24*ripple,-.26*push]
    out['mouth'] = [0,0,0,0,.2*ripple,0,1+.35*push,1-.32*frown,1]
    out['pebbles'] = [0,-.5*yaw,0,-.55*twist,-.32*inertia,.28*push]
    out['bubbles'] = [0,6*ripple,3*twist,0,-.62*ripple-.88*inertia,.36*push]
    for i in range(5):
        angle = i*tau/5
        out['bubble_'+str(i)] = [0,0,0,9*split*sin(angle),-(7+i%3)*split,
                                  -9*split*cos(angle),1+split,1+split,1+split]
    for sign,side in ((-1,'right'),(1,'left')):
        r = reach * (-.2 if cross and sign == 1 else 1.)
        swing = twist*sign
        out['pupil_'+side] = [0,0,0,.24*ripple,-.15*push,-.09*push,1,1-.88*blink,1]
        out['gel_arm_'+side] = [frown*33+11*swing+4*ripple,-sign*(35*spread-13*r),sign*9*frown,
                                 sign*.54*spread,.36*ripple-max(frown,0)*.87,-.55*r,1+.34*spread,1+.08*r,1+.98*r]
        out['gel_palm_'+side] = [-20*frown,sign*(13*spread-21*r),sign*(28*r-16*spread),
                                  0,0,-.51*r,1+.36*r,1+.39*r,1-.28*r]
        out['seed_'+side] = [0,0,0,0,0,-.28*r,1+.5*r,1+.5*r,1+.5*r]
        for j in range(3):
            out['digit_'+side+'_'+str(j)] = [18*r-12*spread,-sign*(j-1)*19*(spread+r),0]
    return out


def basalt(action,t):
    """Five heavy plates compress in sequence and shear around the core."""
    wind, hit = beat(t,0,.24,.411), beat(t,.272,.42,.66)
    echo, ring = beat(t,.42,.59,.813), beat(t,.64,.78,1)
    wave = t*tau if action in ('move','idle') else 0.
    lift = load = gap = twist = lean = lunge = thrust = hammer = heat = 0.
    delayed = sin(wave)
    if action == 'idle':
        heat = .35*delayed
        twist = delayed*3.5
        gap = .048*(1-cos(wave))
    elif action == 'move':
        lift = 4.9*arc(t,.19,.77)
        gap = (.55*beat(t,.125,.282,.49)+.33*beat(t,.41,.65,.80))
        load = .78*beat(t,0,.132,.226)+.84*beat(t,.704,.81,.96)
        twist,lean = 6*delayed,.48*lift
    elif action == 'attack':
        twist = 23*wind-20*hit+6*echo
        gap, load = .28*wind+.14*echo,.4*wind+.54*hit
        thrust, lunge = hit-.33*wind, hit
        lean = 4.6*hit-2.7*wind
        heat = .85*hit
    elif action == 'q':
        # Rear edge lifts, paired basalt knuckles drive down onto the floor.
        lift = 3.1*arc(t,.158,.42)
        twist = -8*wind+7*hit
        gap, load = .85*wind+.27*echo, 1.18*hit+.28*ring
        hammer, heat = -1.25*wind+1.17*hit-.38*echo, hit+.5*echo
        thrust, lunge = .87*hit, .83*hit
        lean = -4*wind+7.2*hit-1.4*echo
    elif action == 'w':
        # Show all three available hops. The first landing is the hit marker.
        for i,(a,b) in enumerate(((.105,.42),(.466,.68),(.722,.91))):
            air = arc(t,a,b)
            lift += (7.8-i*.83)*air
            gap += .68*air
            load += beat(t,b-.044,b+.009,b+.09)
            twist += (1-2*(i%2))*12*air
            lean += 2.7*air
            hammer -= .65*air
            heat += .84*air
        load += .84*beat(t,0,.065,.15)
    elif action == 'e':
        vent = beat(t,.225,.42,.87)
        gap, load = .83*vent, .6*wind+.45*ring
        twist = -12*wind+8*hit+4*echo
        lean = 2*wind-3.24*hit-2*echo
        heat = 1.5*vent
        thrust, hammer = -.43*vent, -.84*wind+.64*hit
        lunge = -.6*vent
    elif action == 'r':
        eruption = beat(t,.29,.452,.81)
        gap, load = 1.28*eruption+.35*ring, 1.09*wind+.55*beat(t,.65,.76,.91)
        twist = -20*wind+33*eruption-11*ring
        lean = 3*wind-2*hit
        heat, hammer = 1.74*eruption+.52*ring, .76*wind-1.42*eruption+.61*ring
        lift, lunge = 2.25*arc(t,.35,.737), -.2*wind

    out = {'body':[0,0,0,0,-lift,-2.05*lunge]}
    stack = 1-.206*load
    width = 1/sqrt(stack)
    for i in range(5):
        a = i/4
        # Top plate lags on recoil, bottom one stays flat and planted.
        trail = sin(2*wave-a)-sin(-a)
        open_y = gap*(2.34*i+(.36*trail if i else 0))
        if action == 'e' and i >= 3:
            open_y += 2.9*gap
        y = (1-stack)*(5.71*i+4.2871)-open_y
        out['layer_'+str(i)] = [a*lean*.8,twist*a,trail*a*.92,0,y,-a*lean,width,stack,width]
        if i < 4:
            out['seam_'+str(i)] = [0,twist*.13,0,0,-.52*gap,0,1+.043*heat,1+.43*gap,1+.043*heat]
    height = stack + .325*gap
    out['core'] = [0,twist*.64,0,0,-13.4*(height-1),-lean*.5-.56*heat,
                   1+.14*heat,height,1+.14*heat]
    for sign,side in ((-1,'right'),(1,'left')):
        p = thrust * (-.31 if action=='attack' and sign==1 else 1)
        out['cuff_'+side] = [48*hammer,sign*(13*p-18*gap),-sign*13*hammer,
                               sign*.93*gap,.8*hammer,-.45*p,1+.1*heat,1,1+.8*p]
        out['basalt_fist_'+side] = [-15*hammer+7*delayed,0,sign*26*p,0,0,-.74*p,
                                     1+.22*p,1+.2*p,1-.08*p]
        out['lens_'+side] = [0,0,sign*(8*heat+3*delayed),0,0,-.22*heat,1,1-.18*heat,1]
    return out


def sample(hero, action, t, bones):
    if action not in ('idle', 'move') and t in (0,1):
        action, t = 'idle', 0
    if hero == 'slime':
        out = jelly(action,t)
    elif hero == 'magma_cube':
        out = basalt(action,t)
    else:
        out = bomber(hero=='charged_creeper',action,t,bones)
    return {k:v for k,v in out.items() if k in bones}
