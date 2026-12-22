"""Saddle-space motion, constrained hoof contacts and independent spider steps."""
from math import sin, cos, atan2, acos, hypot, pi, degrees
from . import archery


def _smooth(t):
    x = min(1., max(0., t))
    return x * x * (3. - 2. * x)


def _pulse(t, a, peak, b):
    return _smooth((t - a) / (peak - a)) * _smooth((b - t) / (b - peak))


def _stride(q, camel, fore):
    # During stance the foot travels straight back at ground speed. A cubic
    # return arc provides toe-off, swing clearance and heel strike.
    q %= 1
    stance = .56 if camel else .38
    reach = 4.7 if camel else 5.45
    if q < stance:
        return (2 * q / stance - 1) * reach, 0.
    u = (q - stance) / (1 - stance)
    lift = sin(pi * u)**2
    return (1 - 2 * _smooth(u)) * reach, lift * (5.6 if fore else 4.5)


def _ik(y, z, length, bend, knee_bias):
    """Solve knee angle and upper rotation from a hoof target in the sagittal plane."""
    a, b = length
    c = max(-.94, min(1, (y * y + z * z - a * a - b * b) / (2 * a * b)))
    k = bend * acos(c)
    angle = atan2(z, y) - atan2(b * sin(k), a + b * cos(k))
    return degrees(angle - knee_bias), degrees(k + knee_bias)


# Barrel pitch, rise, travel, neck and jaw, extra front lift, strike reach, hoof clearance.
# Negative reach means a forward kick. Root stays in preview space.
def _intent(hero, action, t):
    prep = _pulse(t, 0, .245, .42)
    drive = _pulse(t, .245, .42, .73)
    land = _pulse(t, .42, .505, .78)
    settle = _pulse(t, .52, .73, 1)
    rear = _pulse(t, 0, .255, .427)
    hold = _smooth(t/.31) * _smooth((1 - t)/.33)
    tuck = _pulse(t, .06, .31, .53)
    kick = _pulse(t, .22, .42, .67)
    jump = _pulse(t, .12, .28, .42)
    spring = _pulse(t, .02, .12, .22)
    if action in ('move', 'idle'):
        return [0]*8
    if hero == 'camel_husk':
        if action == 'attack':
            return [-6*prep + 9*drive, -.9*prep - 1.5*land, 1.8*prep - 3.5*drive,
                    -21*prep + 24*drive, 14*prep + 7*drive, 4*prep, -6*drive, 2*drive]
        if action == 'q':
            return [4*prep - 9*drive + 6*land, -2*prep + 2.8*drive - 2*land,
                    3*prep - 6*drive, 29*hold - 10*settle, 23*drive,
                    4*tuck, -7*drive, 4*tuck]
        if action == 'w':
            return [8*prep - 6*drive, -5*prep + 1.5*drive - .9*settle, -1*drive,
                    28*prep - 19*drive, 9*drive, .2*drive, 2*prep, 0]
        if action == 'e':
            return [-23*rear - 10*kick, 2*rear - 2*settle, 3*rear - 1.5*kick,
                    -14*rear + 9*kick, 18*rear, 9*rear + 3*kick, -11*kick, 0]
        # Jump apex leads the sand impact by a fraction of the action.
        return [-17*jump + 8*drive, 10*jump - 2.3*spring - 3*land,
                1.4*spring - 4*drive, -17*jump + 16*land, 21*jump,
                7*jump, -4*jump, 6*jump]
    if hero == 'zombie_horse':
        if action == 'attack':
            return [-12*prep + 6*drive, .7*prep - 1.2*land, 2*prep - 2*drive,
                    -15*prep + 14*drive, 19*drive, 6*prep + 4*drive, -10*drive, .2*drive]
        if action == 'q':
            return [-27*rear + 8*drive, 2.1*rear - 2.6*land, 4*rear - 1.5*drive,
                    -11*rear + 21*drive, 25*rear, 12*rear, -4*rear, .2*rear]
        if action == 'w':
            return [6*prep - 4*drive + 7*land, -2*prep + 1.2*drive - 2*land,
                    3.5*prep - 6*drive, 31*hold - 15*settle, 26*drive,
                    3*tuck, -6*drive, 4*tuck]
        if action == 'e':
            return [-16*drive + 3*settle, -1.1*prep + .8*drive, 2.1*drive,
                    18*prep - 22*drive, 38*drive + 9*settle, 7*drive, 1*drive, 0]
        return [-28*hold + 10*land, 1.15*hold + 3.3*drive - 1.1*settle, 3*hold,
                -8*hold + 17*land, 33*hold, 10*hold, -5*drive, 5*drive]
    if action == 'attack':
        return [-4*prep + 3*drive, -.45*prep - .48*land, 1.5*prep - 2.1*drive,
                -8*prep + 13*drive, 0, 1.7*prep, -3*drive, 0]
    if action == 'q':
        return [3*drive, -1*prep - .55*drive, 1*prep - 1.3*drive,
                17*drive, 0, 2*tuck, -1.3*drive, 0]
    if action == 'w':
        return [-3*prep + 5*drive, -.6*prep - .8*drive, .6*prep - 1.4*drive,
                20*drive, 0, 0, 0, 0]
    if action == 'e':
        return [-31*rear + 6*drive, 2.1*rear - 1.75*land, 4*rear - 1.3*drive,
                -9*rear + 18*drive, 0, 11*rear, -3*rear, .35*rear]
    return [4*prep - 7*drive + 4*land, -1.1*prep + 1.5*drive - 1.75*land,
            2.4*prep - 5*drive, 24*hold, 0, 2.8*tuck, -4*drive, 3*tuck]


def _equine(hero, action, t, bones, out):
    cav = hero == 'skeleton_horse_rider'
    camel = hero == 'camel_husk'
    prefix = 'm_' if cav else ''
    run = action == 'move'
    phase = 2*pi*t if action in ('idle', 'move') else 0.
    f = sin(phase)
    g = sin(phase*2)
    wind = _pulse(t, .07, .49, .92) if action not in ('move','idle') else 0
    pitch, rise, travel, neck, jaw, lift, reach, tuck = _intent(hero, action, t)
    # Trot, gallop and the charging forms have different contacts, even at
    # the same normalized preview duration.
    sprint = action == ('q' if camel else 'r' if cav else 'w')
    pace = 1. if run else (_pulse(t, .045, .405, .85) if sprint else 0.)
    beat = t if run else 1.85*t
    step = sin(2*pi*beat)
    oscillation = sin(4*pi*beat) if camel else step
    pitch += pace*(1.7 if camel else 4.3)*oscillation + .4*f
    roll = (4.5 if camel else 2)*pace*step
    rise += .15*f + pace*(1.5*oscillation - .4)
    yaw = (9*sin(2*pi*t)*wind if action=='q' and cav else 0)
    axis = 12*1.26 if cav else 8.2
    chain = 'mount' if cav else 'body'
    orient = archery.rot(pitch, yaw, roll)
    # The unridden models have an off-centre body origin. Rotate them about
    # the hip line to make the front end load and rear up correctly.
    pivot = (0,0 if cav else axis,0)
    shift = archery.sub(pivot, archery.apply(orient,pivot))
    trans = archery.add(shift,(.4*pace*step,-rise + .45,travel))
    out[chain] = [pitch,yaw,roll,*trans]
    out[prefix+'neck'] = [neck + 1.7*f - 8*pace*oscillation, 4*f+3*g+4*wind, 2.8*f]
    out[prefix+'head'] = [-.58*neck + 2*g + 6*pace*step + 6*wind,
                           -3*g + (8 if camel else -6)*wind, -2*f]
    tail = 'm_tail_base' if cav else 'tail_0'
    out[tail] = [14*pace+13*wind+3*g, 7*f, 13*f+4*g+8*pace*sin(phase+.6)]
    if cav:
        out['m_horse_jaw'] = [-6*pace-13*wind-3*g, 0, 0]
    else:
        out['jaw'] = [-jaw-2.5*f,0,0]
        out['nose_ring'] = [jaw*.6 + 7*g - 12*pace*step,0,0]
    for side, sign in (('left',1),('right',-1)):
        if not cav:
            out['banner_'+side] = [17*pace+16*wind+4*g,0,sign*(4+7*wind)-roll]
        else:
            out['m_horse_ear_'+side] = [sign*8*g + 12*wind, -sign*11*f, 0]
        for end in ('front','hind'):
            front = end == 'front'
            stem = prefix+side+'_'+end+'_'
            leg = bones[stem+'leg']['offset']
            knee = bones[stem+'knee']['offset']
            stride, clear = _stride(beat+(.5 if sign<0 else 0)+(.075 if front else 0) if camel
                                    else beat+(.1 if sign<0 else 0)+(.47 if front else 0), camel, front)
            # Forefeet may fold up; one leading hoof delivers a stronger strike.
            power = .51 if not camel and not cav and action in ('attack','e') and sign<0 else 1
            clear = clear*pace + (power*lift if front else tuck)
            stride = stride*pace + (power*reach if front else 0.)
            # Compute the hoof goal in world space, then undo the barrel tilt.
            point = (leg[0], leg[1] - (12*1.26 if cav else 0), leg[2])
            outer = archery.add(archery.apply(orient,point),trans)
            low = bones[stem+"hoof"]["offset"][1] if cav else (8.1 if camel else 8.15)
            ground = (12-1.85)*1.26 if cav else 24
            # When leaping the hind hooves leave the ground, too.
            air = max(0,rise-.85) if not (front and pitch < -9) else 0
            high = hypot(knee[1],knee[2])
            depth = leg[2] + stride + (travel*.72 if sprint else travel*.72*_smooth(air/2))
            dy, dz = ground-clear-air-outer[1], depth-outer[2]
            thigh, bend = _ik(dy,dz,(high,low),1 if front else -1,atan2(knee[2],knee[1]))
            out[stem+'leg'] = [thigh-pitch,0,0]
            out[stem+'knee'] = [bend,0,0]
            if cav:
                out[stem+'hoof'] = [-thigh-bend+min(19,clear*3),0,0]
    return pitch,roll,pace,wind,f,g


def _ride_legs(out, spider, weight):
    """Thighs splay around the saddle. Shins counter-fold above the stirrups."""
    for side, sign in (('left',1),('right',-1)):
        theta = -73 + 3*weight
        splay = 54 if spider else 63
        out[side+'_leg'] = [theta, -sign*splay, 0]
        out[side+'_shin'] = [-theta - 3.2, 0, 0]
        out[side+'_foot'] = [3.2, sign*(splay-9), 0]


def _lancer(action, t, bones, out, motion):
    pitch,roll,pace,wind,f,g = motion
    active = action not in ('move','idle')
    prep = _pulse(t, 0, .235, .42) if active else 0.
    thrust = _pulse(t, .23, .42, .755) if active else 0.
    recover = _pulse(t, .48, .705, 1) if active else 0.
    broad = _smooth(t/.3)*_smooth((1-t)/.38) if active else 0.
    # Control the lance point independently of the armpit. The wrist remains
    # locked to its local grip even during the wide cross-body cut.
    lean = 6 + .8*f + 12*pace - .57*pitch
    yaw = 7 + 2*f
    tilt = -2 - roll*.7
    x,y,z = -8., 4.6+.28*f, -4.3 - .25*g
    elevation, aim = -40 + 4*g + 25*pace, 7
    release = 0
    if action == 'attack':
        yaw += 19*prep - 32*thrust + 5*recover
        lean += -6*prep + 10*thrust
        x -= prep
        y -= 1.5*thrust
        z += 5.8*prep - 7.8*thrust
        elevation += 50*thrust + 8*recover
        aim += 6*prep - 8*thrust
    elif action in ('q','r'):
        charge = action == 'r'
        arc = _smooth((t-.26)/.32)
        yaw += (43 if charge else 59)*(1-2*arc)*broad
        tilt += (12*arc-6)*broad
        lean += (11 if charge else -1)*broad
        # Lateral sweep clears the skull and the horse's crest.
        x += (6.7*arc-3)*broad
        y -= (6.8 if charge else 7.2)*broad
        z += (1.4 if charge else 2)*prep - 6.5*thrust
        aim += ((77 if charge else 106)*(1-2*arc)-7)*broad
        elevation += (29 if charge else 35)*broad + 9*recover
    elif action == 'w':
        lean += -16*prep + 18*thrust
        yaw += 39*prep - 36*thrust
        tilt += 8*prep - 4*thrust
        x += 2.5*thrust
        y -= 9*prep + 5*thrust
        z += 8*prep - 8*thrust
        elevation += 32*prep + 39*thrust
        aim += 7*prep - 7*thrust
        release = min(1,max(0,(t-.42)/.16))
    elif action == 'e':
        elevation += -33*prep + 29*thrust
        y -= 5.9*prep
        z += 2*prep - 1.8*thrust
        lean += -6*prep + 10*thrust
        tilt += 7*prep - 3*thrust

    weight = .31*pace*(1+f) + .48*prep
    out['hips'] = [0,0,0,0,-weight,0]
    _ride_legs(out,False,weight)
    out['chest'] = [lean,yaw,tilt]
    out['head'] = [-.64*lean-.35*pitch+5,-.8*yaw, -tilt*.65]
    if 'rider_mantle' in bones:
        out['rider_mantle'] = [27+17*pace+9*wind+5*g, -yaw*.2, -tilt*.3]
    frame = archery.rot(lean,yaw,tilt)
    axis = archery.rot(elevation,aim,0)
    for side, sign in (('right',-1),('left',1)):
        names = tuple(side+'_'+node for node in ('arm','forearm','hand'))
        shoulder = archery.apply(frame,bones[names[0]]['offset'])
        grip = (x,y-8,z) if sign<0 else (3.4,-3+weight,-7.3+prep+1.3*thrust)
        delta = archery.sub(grip,shoulder)
        span = tuple(bones[name]['offset'][1] for name in names[1:])
        archery.chain(out,names,span,delta,(sign,1,.28),axis if sign<0 else None)
        out[names[0]]=archery.angles(archery.compose(archery.inv(frame),archery.rot(*out[names[0]])))
    if action == 'w':
        # After release the shaft leaves the grip. Keep its scale positive
        # while hidden so inverse bind transforms stay defined in Blender.
        size = 1-.997*_smooth((t-.49)/.085)*_smooth((.86-t)/.13)
        out['weapon'] = [0,0,0,0,0,-release*19*_smooth((.705-t)/.095),size,size,size]


def _arachnid(action,t,bones,out):
    loop = action in ('move','idle')
    moving = action == 'move'
    beat = 2*pi*t if loop else 0.
    f,g = sin(beat),sin(beat*2)
    set_up = 0 if loop else _pulse(t,0,.23,.42)
    lead = 0 if loop else _pulse(t,.23,.42,.74)
    recover = 0 if loop else _pulse(t,.44,.61,.97)
    jump = _pulse(t,.21,.48,.715) if action=='e' else 0.
    volley = sum(_pulse(t,s-.08,s,s+.09) for s in (.42,.625,.797)) if action=='r' else 0.
    pitch = .9*f
    yaw = 0
    rise = .3*f
    shift = 0
    roll = .9*g
    flare = 0
    if moving:
        pitch += 3.8*g
        yaw = 4.5*f
        roll += 2.7*f
        rise += .45*g
    elif action == 'e':
        rise = -1.6*set_up+8.3*jump-1.85*_pulse(t,.625,.765,.955)
        shift = 1.2*set_up-4*jump
        pitch += 5*set_up-19*_pulse(t,.20,.328,.45)+15*_pulse(t,.49,.66,.8)
        flare = 18*jump-11*set_up
    elif action == 'w':
        pitch += -7*set_up+8*lead
        rise += -.95*lead
        yaw = -9*set_up + 11*lead
        roll += 7*lead
        flare = 29*lead
    elif action == 'r':
        pitch += 5*set_up-9*lead+5*volley
        rise += -1.1*set_up+1.6*lead-.7*volley
        flare = 22*_smooth(t/.32)*_smooth((1-t)/.21)+6*volley
    elif not loop:
        pitch += 5*set_up - 5*lead
        rise += -.85*set_up + .4*lead
        shift += 1.35*lead
        if action == 'q':
            roll += 6*set_up - 9*lead + 4*recover
            yaw = -11*set_up + 9*lead
            flare = 14*lead
    out['mount'] = [pitch,yaw,roll,0,-rise,shift]
    out['m_head'] = [-pitch*.7+8*lead,2*f-yaw*.6,-roll*.5]
    out['m_spinneret'] = [8*g-28*lead-12*volley,4*f,0]
    for side, sign in (('left',1),('right',-1)):
        for mandible in ('mandible_', 'outer_mandible_'):
            for hook in ('','_hook'):
                name = 'm_'+mandible+side+hook
                if name in bones:
                    out[name] = [0,0,sign*(3+2*f+18*lead+12*volley)]
        for row in range(4):
            # All eight feet have distinct travel phases and two distal links.
            # Fold into the body during flight, then open ahead of the landing.
            step = beat+pi*(row+(sign<0)) + row*.16
            swing = sin(step) if moving else .0
            lift = max(0,cos(step))**1.45 if moving else .0
            claw = (3-row)/3
            brace = sign*roll - (1-2*row/3)*pitch
            fan = (1-2*row/3)*flare
            fold = 13*jump - 3*min(0,rise)
            out[f'm_spider_leg_{side}_{row}'] = [
                4*swing, sign*(13*swing + fan), sign*(-12*lift + fold*.4 - brace*.5)]
            out[f'm_spider_knee_{side}_{row}'] = [
                0,0,sign*(9*lift + 19*jump - claw*.45*flare)]
            out[f'm_spider_ankle_{side}_{row}'] = [
                -5*swing,0,sign*(12*lift + 23*jump + claw*.21*flare)]

    # Borrow the fitted bow draw so both hands meet the actual string on the
    # spider's rig. All locomotion and the rider's seat are unique to this hero.
    bow_action = {'q':'attack','w':'w','e':'idle','r':'r'}.get(action,action)
    bow_phase = t if action!='e' else 0
    arm = archery.sample('skeleton',bow_action,bow_phase,bones)
    for name,value in arm.items():
        if name not in ('root','hips') and not name.endswith(('_leg','_shin','_foot')):
            out[name] = list(value)
    out['chest'][1] += arm['hips'][1] - .64*yaw
    out['chest'][0] += 6 + 13*jump - pitch*.55 - 6*volley
    out['chest'][2] -= .55*roll
    out['head'][0] += -4 - 9*jump
    weight = .38*set_up + .65*jump + (.25+.25*g if moving else 0)
    out['hips'] = [0,0,0,0,-weight,0]
    _ride_legs(out,True,weight)
    if 'rider_mantle' in bones:
        out['rider_mantle'] = [12+15*jump+11*lead+7*g, -yaw*.4, 0]


def sample(hero, action, t, bones):
    t = min(1,max(0,t))
    out = {}
    if hero == 'spider_jockey':
        _arachnid(action,t,bones,out)
    else:
        gait = _equine(hero,action,t,bones,out)
        if hero == 'skeleton_horse_rider':
            _lancer(action,t,bones,out,gait)
    return out
