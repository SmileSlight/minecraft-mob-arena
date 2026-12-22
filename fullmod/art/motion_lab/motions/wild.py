"""Quadruped and leporid studies. Coordinates use model pixels, +Y down, -Z forward."""
from math import acos, asin, atan2, cos, degrees, hypot, pi, radians, sin, tau

_SIDES = ((-1, 'right'), (1, 'left'))


def _smooth(t, start, end):
    u = max(0., min(1., (t - start) / (end - start)))
    return u*u*(3 - 2*u)


def _beat(t, start, apex, end):
    return _smooth(t, start, apex) * (1 - _smooth(t, apex, end))


def _hold(t, start, apex, release, end):
    return _smooth(t, start, apex) * (1 - _smooth(t, release, end))


def _jump(t, a, b):
    x = (t - a) / (b - a)
    return max(0., 4*x*(1-x))


def _mat(rot):
    x, y, z = map(radians, rot[:3])
    a, b, c, d, e, f = cos(x), sin(x), cos(y), sin(y), cos(z), sin(z)
    return ((e*c, e*d*b-f*a, e*d*a+f*b), (f*c, f*d*b+e*a, f*d*a-e*b), (-d, c*b, c*a))


def _angles(m):
    return [degrees(atan2(m[2][1], m[2][2])), degrees(asin(max(-1., min(1., -m[2][0])))),
            degrees(atan2(m[1][0], m[0][0]))]


def _inv(m):
    return tuple(zip(*m))


def _dot(v, w):
    return v[0]*w[0]+v[1]*w[1]+v[2]*w[2]


def _mul(a, b):
    cols = _inv(b)
    return tuple(tuple(_dot(row, col) for col in cols) for row in a)


def _apply(m, v):
    return [_dot(r, v) for r in m]


def _add(*vs):
    return [sum(c) for c in zip(*vs)]


def _sub(a, b):
    return [x-y for x, y in zip(a, b)]


def _toward(a, b, w):
    return [x+w*(y-x) for x, y in zip(a, b)]


def _trunk(rotation, pivot, shift):
    # Source rig origins can be above the shoulders. Rotate about the mass
    # between the two hip girdles instead, so a lean does not pull the feet.
    return list(rotation) + _add(shift, _sub(pivot, _apply(_mat(rotation), pivot)))


def _support(bone, row):
    return max((_dot(row, p) for box in bone['boxes'] for p in box['v']), default=0.)


def _leg(p, bones, hero, end, side, stride, lift, spread, free=None, blend=0.):
    """Plant a paw in stage space. The front elbows and rear knees face opposite ways."""
    bear = hero == 'panda'
    k = end+'_'+side if bear else side+'_'+end
    upper = k+'_leg'
    joint = k+('_elbow' if bear else '_knee')
    paw = k+'_paw'
    shoulder = bones[upper]['offset']
    body = p['body']
    r = _mat(body)
    inv = _inv(r)
    shoulder_world = _add(body[3:6], _apply(r, shoulder))
    # The ravager has a single rigid greave. Its distal edge is the contact point.
    if joint not in bones:
        length = _support(bones[upper], (0, 1, 0))
        end0 = [0, length, 0]
        a = end0
        b = [0, 0, 0]
    else:
        a = bones[joint]['offset']
        b = bones[paw]['offset'] if bear else [0, _support(bones[joint], (0, 1, 0)), -.7]
    aim = _add(shoulder, a, b, [spread, -lift, stride])
    x, y, z = _apply(inv, _sub(aim, shoulder_world))
    theta = atan2(z, hypot(x, y))
    roll = degrees(atan2(-x, y))
    if joint in bones:
        la, lb = hypot(*a), hypot(*b)
        reach = max(abs(la-lb)+.02, hypot(x,y,z))
        # A soft stop near extension avoids snapping through a straight knee.
        room = la+lb-reach
        reach = la+lb-(room if room>.52 else .52/(2-room/.52))
        sign = 1 if end == 'front' else -1
        bend = acos((reach*reach - la*la - lb*lb) / (2*la*lb))
        first = theta + sign * atan2(lb*sin(bend), la + lb*cos(bend))
        offset = atan2(a[2], a[1])
        rot = [degrees(first-offset), 0., roll]
        knee = [degrees(-sign*bend+offset-atan2(b[2], b[1])), 0., 0.]
        leg = _mat(rot)
        calf = _mul(leg, _mat(knee))
        sole = bones[paw] if bear else bones[joint]
        local_toe = _add(_apply(leg, a), _apply(calf, b))
        sole_axis = (0,1,0) if bear else _mul(r, calf)[1]
        shoe = _angles(_inv(_mul(r, calf))) if bear else None
        if free:
            knee = _toward(knee, [free[1], 0., 0.], blend)
            if bear:
                shoe = _toward(shoe, [free[3], 0., 0.], blend)
        p[joint] = knee
        if bear:
            p[paw] = shoe
    else:
        rot = [degrees(theta), 0., roll]
        sole = bones[upper]
        sole_axis = _mul(r, _mat(rot))[1]
        local_toe = _apply(_mat(rot), a)
    # Correct for hoof/toe thickness as it rocks from heel to toe.
    if not bear:
        foot = b if joint in bones else a
        aim[1] += _dot(sole_axis, foot) - _support(sole, sole_axis)
    correction = _apply(inv, _sub(aim, _add(shoulder_world, _apply(r, local_toe))))
    if free:
        rot = _toward(rot, [free[0], free[4], free[2]], blend)
        correction = _toward(correction, [0, 0, 0], blend)
    if blend:
        limb = _mul(r, _mat(rot))
        base_height = shoulder_world[1]+_dot(r[1], correction)
        if joint in bones:
            base_height += _dot(limb[1], a)
            limb = _mul(limb, _mat(knee))
            if bear:
                base_height += _dot(limb[1], b)
                limb = _mul(limb, _mat(shoe))
        depth = base_height+_support(sole,limb[1])+bones['body']['offset'][1]
        if depth>0 and (not bear or blend<1):
            correction = _sub(correction, _apply(inv, (0,min(2.2,depth),0)))
    p[upper] = rot + correction


def _stride(phase, stance, reach, height):
    phase %= 1.
    if phase < stance:
        return reach*(phase/stance-.5), 0.
    swing = (phase-stance)/(1-stance)
    return reach*(.5-_smooth(swing,0.,1.)), height*sin(pi*swing)**2


def _floor_support(p, bones):
    """For both kinds of roll, follow the hull of the posed back, shoulders and toes."""
    transforms = {}
    floor = -1000.
    for name, bone in bones.items():
        if name == 'root':
            transforms[name] = (_mat([0., 0., 0.]), (0., 0., 0.))
            continue
        prev, parent_pos = transforms[bone['parent']]
        changes = p.get(name, (0.,0.,0.))
        translate = changes[3:6] if len(changes) > 3 else (0.,0.,0.)
        rotation = _mul(prev, _mul(_mat(bone['rotation']), _mat(changes)))
        pos = _add(parent_pos, _apply(prev, _add(bone['offset'], translate)))
        transforms[name] = (rotation, pos)
        if bone['boxes']:
            floor = max(floor, pos[1]+_support(bone,rotation[1]))
    p['body'][4] -= floor


def _panda(action, t, bones):
    # Feet cycle in a lateral sequence. There are two separate weight transfers per gait.
    p = {}
    move = action == 'move'
    v = tau*t if action in ('idle','move') else 0.
    breathe = sin(v)
    step = cos(2*v) if move else 0.
    coil = _beat(t,0,.24,.42)
    hit = _beat(t,.25,.42,.68)
    settle = _beat(t,.45,.62,.98)
    x = (.32 if not move else 1.05)*breathe
    y = 1.15 + .42*step + .35*breathe
    z = 0.
    pitch, yaw, bank = -.65*breathe, 2.2*breathe, -1.7*breathe
    face, turn, tilt, jaw = -1+1.6*breathe, 4*sin(v), 2*cos(v), 2+1.5*breathe
    spin = tuck = 0.
    if action in ('attack','e'):
        # Jab with a travelling step, or a full cross off the opposite planted hind foot.
        cross = action == 'e'
        direction = -1 if cross else 1
        x += direction*(1.45*coil - 1.2*hit)
        z += 2.4*coil-(3.6 if cross else 2.2)*hit
        y += .9*coil - .9*hit + .5*settle
        pitch += -3*coil - (12 if cross else 7)*hit + 2*settle
        yaw += direction*((16 if cross else 9)*coil-(20 if cross else 11)*hit)
        bank += direction*(-7*coil-11*hit)
        face += 5*coil + 8*hit
        turn -= .77*yaw
        jaw += 13*hit
    elif action=='q':
        spin = _smooth(t,.25,.82)
        tuck = _hold(t,.02,.29,.73,.93)
        pitch += 360*spin
        y += 1.6*coil+.8*_beat(t,.75,.86,1.)
        z += 2*coil-2.6*_beat(t,.28,.68,1.)
        face += 47*tuck
        jaw += 5*coil
    elif action=='w':
        # Hip first, then shoulder, then a free kick while the belly is exposed.
        spin = _hold(t,.1,.42,.7,.97)
        tuck = _hold(t,.04,.20,.81,.99)
        bank += -9*coil + 174*spin + 8*spin*sin(5*pi*t)
        x += -2*coil+4*spin
        pitch += 3*spin
        face += 22*spin
        turn += -16*spin
        jaw += 19*spin
    elif action=='r':
        # Simultaneous forepaw slam, then lift the head through the growing bamboo.
        rise = _beat(t,0,.235,.42)
        pitch += -22*rise+6*hit-3*settle
        y += -2.8*rise+1.95*hit
        z += 1.8*rise-1.8*hit
        face += -12*rise+7*hit-16*settle
        jaw += 12*rise+22*settle
    p['body'] = _trunk([pitch,yaw,bank], [0,0,1], [x,y,z])
    p['head']=[face,turn,tilt]
    p['jaw']=[jaw,0,0]
    effort = (hit+.5*coil) if action not in ('idle','move') else 0.
    p['tail']=[5*breathe+20*effort, 12*sin(v-.5)+12*effort, 0]
    p['taiji_medallion']=[4*sin(2*v-.65)+6*effort, 0, -6*breathe]
    for side, name in _SIDES:
        p['ear_'+name]=[-4*sin(v-.45*side)-18*effort, 0, side*4*cos(v)]
        for end in ['front','hind']:
            front = end=='front'
            stride, lift = _stride(t + (.20 if front else 0)+(.5 if side==1 else 0),.64,10,3) if move else (0.,0.)
            free, w = None, 0.
            if action in ('q','w'):
                w = tuck
                paw = 18*sin(7*pi*t+side+(1 if front else 0)) if action=='w' else 0.
                free = [44+paw if front else -41+paw, -53 if front else 70, -12*side, -8, 0]
            elif action in ('attack','e') and front and side==direction:
                w = _hold(t,0,.23,.54,.93)
                free = [29*coil-81*hit-28*settle,-94*coil-10*hit-36*settle,
                        -side*(34*coil+9*hit), 16*coil+6*hit,side*(18*hit-10*coil)]
            elif action=='r' and front:
                w = _beat(t,0,.25,.42)
                free = [-20,-52,-side*34,-14,-side*18]
            _leg(p,bones,'panda',end,name,stride,lift,0,free,w)
    if action in ('q','w') and tuck:
        _floor_support(p,bones)
    if action=='q' and spin == 1:
        p['body'][0] -= 360
    return p

def _bull(hero, action, t, bones):
    """Heavy armoured ram, live tusker and feral tusker have different leads."""
    p = {}
    ram = hero == 'ravager'
    feral = hero == 'zoglin'
    move = action == 'move'
    v = tau*t if action in ('idle', 'move') else 0.
    sway = sin(v)
    breath = sin(v*2 if move else v)
    load = _beat(t,0.,.23,.42)
    hit = _beat(t,.254,.42,.64)
    follow = _beat(t,.4,.57,.88)
    recover = _beat(t,.58,.73,.995)
    cast = action not in ('idle','move')
    stressed = load+hit+follow if cast else 0.
    pitch = (-.8 if ram else -1.4)*breath
    roll = (-1.65 if ram else -2.3)*sway
    yaw = 2*sway
    x,y,z = .5*sway, (1.4 if ram else 1.02)+(.53 if move else .32)*breath, 0.
    neck = 1+2.4*breath
    nod = 2*sin(v-.55) + (7 if feral else 0)
    turn = 4*sway
    tilt = 1.8*sin(v-.64)
    jaw = (7 if feral else 1.8) + 1.6*breath
    jut = 0.
    gait = 1. if move else 0.
    phase = t if move else 0.
    leap = rear = stamp = 0.
    if move:
        # Keep the gaze stable as the shoulders alternately take weight.
        y += .65*cos(v*2) if ram else .3*cos(v*2)
        turn = -1.1*yaw
        neck = -1.45*pitch
        if feral:
            roll += 1.7*sin(v*2)
            nod += 2.8*sin(v*3)
            tilt += 4*sin(v)
    if action=='attack':
        if ram:
            pitch += -3*load+4*hit
            yaw += 9*load-7*hit
            nod += 6*load-12*hit
            turn += 17*load-19*hit-9*follow
            tilt += 12*load-8*hit
            jut = -1.25*load+2*hit
        elif feral:
            # Snap immediately, then wrench the prey sideways.
            jaw += 33*load - 4*hit+11*recover
            turn += -14*load+6*hit+25*follow
            neck += 4*load+8*hit-11*follow
            roll += 4*hit+7*follow
            jut = 1.6*hit
        else:
            neck += 8*load-10*hit
            turn += 8*load-15*hit
            yaw += 6*load-7*hit
            jaw += 22*load
            jut = -.8*load+1.5*hit
        y += .55*load+.63*hit
        z += 1.75*load - 2.6*hit
    elif action=='q':
        if ram:
            # Horn scoop. Lift the forequarters as the neck drives the uppercut.
            pitch += 5*load - 12*hit - 4*follow
            y += 1.45*load-1.95*hit+.85*recover
            neck += 13*load-18*hit-7*follow
            nod += 7*load-19*hit
            jaw += 10*hit
            rear = _beat(t,.27,.45,.68)
        else:
            clamp = _beat(t,.03,.295,.42)
            yank = _beat(t,.395,.55,.87)
            jaw += (38 if feral else 32)*clamp + 9*recover - (5*hit if feral else 0)
            yaw += (-10 if feral else 7)*load + (13 if feral else -7)*yank
            turn += (-22 if feral else 12)*load + (21 if feral else -13)*yank
            tilt += (-12 if feral else 7)*load + (19 if feral else -9)*yank
            neck += -9*load+8*hit-14*yank
            pitch += -4*load+4*hit
            y += 1.2*hit
            jut = -1*load+1.6*hit
            stamp = hit
        z += 2.3*load-3.4*hit
    elif action=='w':
        if ram or feral:
            # Growl starts at the ribcage. A delayed, damped jaw tremor follows the head.
            howl = _hold(t,.28,.42,.61,.95)
            shake = sin((28 if feral else 19)*pi*t)*howl
            neck += (12 if ram else 6)*load - (21 if ram else 14)*howl
            nod += 8*load-14*howl+2*shake
            tilt += (13 if feral else 4)*sin(t*4*pi)*howl
            jaw += 29*howl+3*shake
            pitch += 4*load-6*howl
            y += 1.25*load-.7*howl+.22*shake
            z += -1.8*load+1.3*howl
            turn += (14 if feral else 6)*howl*sin(5*pi*t)
            stamp = howl
        else:
            # A shallower scoop than the ram followed by a toss over the left shoulder.
            arc = _beat(t,.34,.52,.82)
            rear = _beat(t,.28,.49,.71)
            pitch += 6*load-15*rear
            neck += 4.5*load-24*arc
            nod += 10*load-17*arc
            yaw += 6*load-10*arc
            turn += 11*load-27*arc
            tilt += -17*arc
            jaw += 12*load
            y += 1.15*load-2.2*rear+1.45*recover
            z += 1.25*load-2.2*hit+1.85*follow
    elif action=='e' and feral:
        # First of the two possible pounces. Land forefeet at the contact, hind feet follow.
        crouch = _beat(t,0,.115,.205)
        leap = _jump(t,.15,.423)
        pitch += 3*crouch-9*_beat(t,.12,.205,.29)+9*_beat(t,.27,.37,.47)
        jaw += 24*leap + 9*follow
        roll += 5.8*leap
        neck += -9*leap+10*hit
        y += 2*crouch-6.5*leap+1.25*_beat(t,.40,.49,.69)
        z += 1.6*crouch-3.4*hit+1.15*recover
        stamp = follow
    elif action=='e' or action=='r' and ram:
        wide = action=='r'
        gait = _hold(t,.17,.37,.70,.94)
        phase = 2.8*t if wide else 1.77*t+.15
        pitch += 2.9*load+4*gait
        neck += (-11 if wide else -6)*load+6*gait
        nod += (-10 if wide else -6)*load+(1 if wide else 4)*gait
        yaw += (10*load-10*hit+5*follow) if wide else 3*load
        turn -= .75*yaw
        jaw += 14*load if wide else 7*hit
        z += 2*load-3.2*hit-2*follow
        y += 1.1*load+.7*gait*cos(phase*2*tau)
        jut = 1.4*gait
    elif action=='r' and feral:
        # Bite, heave and pump through six short convulsions while the blood cloud is up.
        cloud = _hold(t,.29,.42,.79,.99)
        pulse = cloud*sin(12*pi*(t-.42)/.58)
        neck += 1.5*load-16*cloud+3*pulse
        nod += 4*load-13*cloud
        turn += 14*cloud*sin(4*pi*t)
        roll += 6*cloud*sin(6*pi*t)
        jaw += 24*cloud+5*pulse
        y += 2*load-.85*cloud+.4*pulse
        pitch += 6*load-5*cloud
        stamp = cloud
    elif action=='r':
        # Forelegs rise together. The downward chop sends out the shockwave.
        rear = _beat(t,.02,.229,.42)
        pitch += -21*rear+5*hit
        neck += -17*rear+5*hit
        nod += -15*rear+7*hit
        y += -3.4*rear+2.2*hit+.72*recover
        z += 1.9*rear-3.1*hit
        jaw += 25*rear+12*follow
        stamp = hit+follow
    p['body'] = _trunk([pitch,yaw,roll],[0,7.7,2.8],[x,y,z])
    p['neck'] = [neck, .22*turn, .2*tilt, 0, 0, -jut]
    p['head'] = [nod, .78*turn, tilt]
    p['jaw'] = [jaw,0,0]
    p['nose_ring'] = [-.65*(nod+neck)+7*sin(v-.4)+4*stressed*sin(8*pi*t),0,-.7*tilt]
    if not ram:
        p['tail_0'] = [10*sin(2*v-.42)+16*stressed, 18*sin(v-.8)+18*stressed*sin(4*pi*t), 0]
    for sign,side in _SIDES:
        p['banner_'+side] = [6*sin(2*v-sign*.35)+8*stressed*sin(7*pi*t),0,-sign*(3+6*gait+4*stressed)]
        if ram:
            p['brow_'+side] = [4*stressed,0,-sign*(4*sway+12*stressed)]
        for end in ('front','hind'):
            front = end=='front'
            lead = .5 if sign==1 else 0.
            pace = .46 if ram else .5
            if feral: pace = .37
            if cast: pace, lead = .37, .12*int(sign==1)
            stride,lift = _stride(phase+lead+(pace if front else 0.), .43 if cast else .58,
                                  13 if cast else 10 if ram else 11, 3.7 if ram else 4.1)
            off = sign * stamp * (1.4 if front else .7)
            airborne = rear if front else 0.
            flex = [-34., -25., -14.*sign, 0.,0.]
            if action=='e' and feral:
                airborne = _hold(t,.11,.21,.35,.465)
                flex = [-53. if front else 42.,-9. if front else 17.,-10.*sign,0.,0.]
            _leg(p,bones,hero,end,side,gait*stride,gait*lift,off,flex,airborne)
    return p

def _rabbit(action,t,bones):
    p = {}
    move = action=='move'
    v = tau*t if action in ('idle','move') else 0.
    crouch = air = reach = recoil = sweep = cut = 0.
    pitch,turn,bank = sin(v),1.8*sin(v),.7*sin(v)
    x,y,z = 0.,.09*sin(v),0.
    head,nod,jaw = 2*sin(v),-4*sin(v),2+1.8*sin(3*v)
    if move:
        crouch = _beat(t,0,.125,.24)
        air = _jump(t,.19,.75)
        reach = _beat(t,.24,.50,.78)
        recoil = _beat(t,.69,.80,1.)
        pitch += -13*_beat(t,.11,.27,.47)+14*_beat(t,.46,.67,.79)
        y += .7*crouch-3.6*air+.75*recoil
        z += .7*crouch-.9*reach
        nod -= .72*pitch
    elif action!='idle':
        leap = action in ('q','e')
        crouch = _beat(t,0,.13,.235) if action=='q' else _beat(t,0,.22,.39)
        reach = _beat(t,.22,.42,.61)
        recoil = _beat(t,.39,.57,.91)
        if action=='q':
            air = _jump(t,.15,.42)
            pitch += -18*_beat(t,.1,.225,.31)+16*_beat(t,.28,.38,.48)
            y += .7*crouch-4.2*air+.78*_beat(t,.4,.48,.7)
            z += .9*crouch-2.35*reach
            nod += -10*air+8*reach
            jaw += 19*air
        elif action=='e':
            air = _jump(t,.36,.79)
            pitch += -23*reach+21*_beat(t,.555,.704,.82)
            turn += 20*air
            bank -= 18*air
            y += .78*crouch-6.65*air+.75*_beat(t,.77,.85,.98)
            x -= 2*air
            z += .8*crouch-2.5*_beat(t,.41,.705,.99)
            nod -= .77*pitch
        else:
            sweep = _beat(t,.13,.265,.43) if action in ('r','w') else .25*crouch
            cross = action=='w'
            finish = action=='r'
            cut = _beat(t,.29,.42,.65)
            strength = 1.35 if finish else .84 if cross else .51
            pitch += -13*crouch-15*reach+6*recoil
            turn += strength*(24*sweep-22*reach+7*recoil)
            bank += strength*(-13*sweep + 12*cut)
            x += strength*(.65*sweep-.9*cut)
            z += .75*crouch-(2.4 if finish else 1.3)*reach
            y += .4*crouch-(1.3 if finish else .7)*reach+.36*recoil
            jaw += 20*reach
            head += -.65*turn
            nod += -pitch*.62
        if leap:
            jaw += 6*reach
    p['body'] = _trunk([pitch,turn,bank],[0,0,0],[x,y,z])
    p['head'] = [nod,head,-.53*bank]
    p['jaw'] = [jaw,0,0]
    p['tail'] = [10*sin(v-.6)+23*air,9*sin(v),0]
    for sign,side in _SIDES:
        # Ears point up (-Y), so negative X trails behind the nape.
        twitch = _beat(t,.32+.17*sign,.38+.17*sign,.55+.17*sign) if action=='idle' else 0.
        trail = 22*crouch+39*air+26*reach-16*recoil
        p['ear_'+side] = [-5+6*sin(v+.71*sign)-trail-16*twitch,5*sign*sin(v),sign*(12*twitch+7*reach)]
        p['ear_tip_'+side] = [-8*sin(v-.65*sign)-.36*trail+11*recoil,0,sign*6*twitch]
        p['scarf_tail_'+side] = [6*sin(2*v-sign)-25*air-13*reach,sign*15*reach,sign*8*air]
        p['hind_hock_'+side] = [-18*crouch+20*air+9*reach,0,0]
        for end in ('front','hind'):
            front = end=='front'
            leg = end+'_leg_'+side
            paw = end+'_paw_'+side
            upper = bones[leg]
            toe = bones[paw]
            base = _mat(upper['rotation'])
            r = _mat(p['body'])
            parent_r = _mul(r,base)
            top = _add(p['body'][3:6], _apply(r,upper['offset']))
            rest = _add(upper['offset'], _apply(base,toe['offset']))
            target = _apply(_inv(parent_r), _sub(rest, top))
            # Plant or reach, keeping the claws horizontal on weight-bearing frames.
            v0 = toe['offset']
            a = max(-36., min(36.,degrees(atan2(target[2],target[1]) - atan2(v0[2],v0[1]))))
            w = air
            flex = (-56+31*recoil if front else 54-53*recoil)
            spread, twist = -9*sign,0.
            if front and action in ('attack','w','r'):
                lead = action=='w' or sign==-1
                w = _hold(t,.04,.24,.56 if lead else .46,.88)
                flex = (15*crouch-88*cut-20*recoil) if lead else -27*cut
                spread = -sign*(35*sweep+21*cut-10*recoil)
                twist = sign*(-34*sweep+16*cut)
            if front and action=='q':
                w = max(air,_beat(t,.28,.394,.56))
                flex = -74*air-34*reach
                spread = -sign*20*reach
            p[leg] = [a+(flex-a)*w, twist*w,spread*w]
            total = _mul(parent_r,_mat(p[leg]))
            paw_world = _add(top, _apply(total,v0))
            # Small shoulder slide is absorbed within the fur on crouches.
            corr = _apply(_inv(r),_sub(rest,paw_world))
            p[leg] += [(1-w)*max(-.7,min(.7,e)) for e in corr]
            p[paw] = _toward(_angles(_inv(total)), [16 if front else -10,0.,0.],w)
    # Limit only penetration on the takeoff and landing frames. A hop must leave the floor.
    before = p['body'][4]
    _floor_support(p,bones)
    p['body'][4] = min(before, p['body'][4])
    return p


def sample(hero, action, t, bones):
    if hero=='panda':
        return _panda(action,t,bones)
    if hero=='killer_rabbit':
        return _rabbit(action,t,bones)
    return _bull(hero, action, t, bones)


# Preview lengths leave time to read the pose and the recoil independently of game cooldowns.
def duration(hero, action):
    return {
        'panda': (3.2, 1.18, .84, 1.55, 2.2, 1.04, 1.50),
        'ravager': (3.45, 1.06, .95, 1.18, 1.40, 1.12, 1.82),
        'hoglin': (2.8, .84, .72, .82, 1.13, 1.06, 1.40),
        'zoglin': (2.1, .73, .63, .79, 1.00, 1.12, 1.70),
        'killer_rabbit': (1.76, .59, .58, .74, .86, .97, 1.06)
    }[hero][('idle','move','attack','q','w','e','r').index(action)]
