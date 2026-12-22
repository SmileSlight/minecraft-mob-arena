"""Arthropod motion studies. Distances are rig pixels, positive Y is down."""

from math import atan2, cos, degrees, hypot, radians, sin, sqrt, tau


def _pulse(t, start, peak, end):
    """A compact asymmetric pulse with soft tangents at all three keys."""
    if t <= start or t >= end:
        return 0.
    u = (t-start)/(peak-start) if t < peak else (end-t)/(end-peak)
    return u*u*(3-2*u)


def _add(a, b):
    return tuple(i+j for i, j in zip(a, b))


def _sub(a, b):
    return tuple(i-j for i, j in zip(a, b))


def _mul(a, k):
    return tuple(i*k for i in a)


def _dot(a, b):
    return sum(i*j for i, j in zip(a, b))


def _unit(a):
    return _mul(a, 1/max(1e-8, hypot(*a)))


def _cross(a, b):
    x, y, z = a
    u, v, w = b
    return y*w-z*v, z*u-x*w, x*v-y*u


def _matrix(euler):
    x, y, z = (radians(i) for i in euler)
    a, b, c, d, e, f = cos(x), sin(x), cos(y), sin(y), cos(z), sin(z)
    return ((c*e, d*b*e-a*f, d*a*e+b*f),
            (c*f, d*b*f+a*e, d*a*f-b*e),
            (-d, c*b, c*a))


def _angles(m):
    a, b, c = m
    return [degrees(atan2(c[1], c[2])),
            degrees(atan2(-c[0], hypot(a[0], b[0]))),
            degrees(atan2(b[0], a[0]))]


def _turn(m, v):
    return tuple(_dot(row, v) for row in m)


def _inverse(m):
    return tuple(zip(*m))


def _relative(parent, child):
    return _inverse([_turn(_inverse(parent), col) for col in _inverse(child)])


def _shortest(a, b):
    """Minimal twist rotation from a rest bone vector to its posed vector."""
    a, b = _unit(a), _unit(b)
    x, y, z = _cross(a, b)
    k = 1/max(1e-7, 1+_dot(a, b))
    return ((1-k*(y*y+z*z), k*x*y-z, k*x*z+y),
            (k*x*y+z, 1-k*(x*x+z*z), k*y*z-x),
            (k*x*z-y, k*y*z+x, 1-k*(x*x+y*y)))


def _ik(upper, lower, target):
    """Solve a two-link limb in parent space using its own rest bend plane."""
    a, b = hypot(*upper), hypot(*lower)
    d = min(a+b-.06, max(abs(a-b)+.06, hypot(*target)))
    axis = _unit(target)
    reach = (d*d+a*a-b*b)/(2*d)
    height = sqrt(max(0, a*a-reach*reach))
    rest_axis = _unit(_add(upper, lower))
    pole = _sub(upper, _mul(rest_axis, _dot(upper, rest_axis)))
    pole = _unit(_sub(pole, _mul(axis, _dot(pole, axis))))
    elbow = _add(_mul(axis, reach), _mul(pole, height))
    shoulder = _shortest(upper, elbow)
    shin = _turn(_inverse(shoulder), _sub(_mul(axis, d), elbow))
    return _angles(shoulder), _angles(_shortest(lower, shin))


def _stride(phase):
    # 60% tripod support, 40% airborne return. Zero vertical velocity at touchdown.
    u = phase % 1
    if u < .6:
        return u/.6-.5, 0.
    p = (u-.6)/.4
    return .5-p*p*(3-2*p), sin(.5*tau*p)**2


def _foot(bones, key):
    """Find the terminal pad even on mites that have no authored claw pivot."""
    if 'claw_'+key in bones:
        return bones['claw_'+key]['offset']
    toe = max(bones['knee_'+key]['boxes'], key=lambda box: max(p[1] for p in box['v']))
    points = sorted(toe['v'], key=lambda p: -p[1])[:4]
    return tuple(sum(p[j] for p in points)/4 for j in range(3))


def _plant(out, bones, key, rotation, shift, step):
    """Keep the stance foot planted as the trunk loads, turns and recoils."""
    hip = bones['leg_'+key]['offset']
    a = bones['knee_'+key]['offset']
    b = _foot(bones, key)
    target = _sub(_turn(_inverse(rotation),
                        _sub(_add(_add(hip, _add(a, b)), step), shift)), hip)
    out['leg_'+key], out['knee_'+key] = _ik(a, b, target)


def _arachnid(small, action, t, bones):
    # Independent channels for thorax, head, abdomen and each of eight feet.
    out = {}
    moving = action == 'move'
    wave = tau*t if action in ('idle', 'move') else 0
    breath = sin(wave*(2 if moving else 1))
    pre = _pulse(t, 0, .245, .405)
    hit = _pulse(t, .265, .42, .675)
    trail = _pulse(t, .405, .615, .975)
    heft = .78 if small else 1.
    pitch = 1.25*breath
    yaw = 1.5*sin(wave)
    roll = 1.7*sin(wave)
    x, y, z = .18*sin(wave), -.32*breath, .22*sin(2*wave)
    nod, look, tilt = -2*breath, 5*sin(wave), 2*sin(2*wave)
    curl, fan, pump = 4*breath, 2*sin(wave), .025*breath
    open_jaw, clamp, reach, sweep = .09*sin(2*wave), 0., 0., 0.
    spring = spread = fold = rear = recoil = sneak = 0.
    if moving:
        y -= .24*sin(2*wave)
        pitch += 4.5
        curl += 3*sin(2*wave-.8)
        look *= -.3
        open_jaw += .2
    elif action == 'attack':
        # Lean onto the inner four feet, fan the palps, then bite on frame 42%.
        pitch += -7*pre+8*hit-3*trail
        yaw += (10 if small else -7)*(pre-.65*hit)
        z += 1.25*pre-2.75*hit+.35*trail
        y += -.6*pre+.5*hit
        nod += -13*pre+10*hit
        curl += -12*pre+14*hit
        reach = .55*pre+.25*hit
        open_jaw, clamp = pre+.18*trail, hit
    elif not small and action == 'q':
        # Hind-leg compression, free-flight extension, staggered landing.
        load = _pulse(t, 0, .12, .235)
        spring = _pulse(t, .135, .275, .437)
        pitch += 8*load-16*spring+13*hit-5*trail
        y += 1.95*load-5.7*spring+1.6*hit-.52*trail
        z += 1.2*load-2.3*spring-3.3*hit
        nod += -12*load+10*spring-4*hit
        curl += -12*load+18*spring-13*hit+6*trail
        reach, fold, spread = spring+.32*hit, load, .7*hit
        open_jaw, clamp = spring, hit
    elif not small and action == 'w':
        # Cast silk between the two leading legs, seize, then winch backwards.
        recoil = _pulse(t, .445, .68, .95)
        z += 1.25*pre-1.9*hit+1.65*recoil
        pitch += -6*pre+8*hit-12*recoil
        nod += 10*pre-9*hit
        y += -.45*pre+.65*hit-.8*recoil
        curl += 24*pre+12*hit-8*recoil
        pump += .17*pre-.15*hit
        open_jaw, clamp = .6*pre, .55*recoil
        reach, spread = 1.15*hit+.52*pre, .24*pre
    elif not small and action == 'e':
        # Shear the abdominal shell left while the thorax recoils right.
        spring = _pulse(t, .235, .42, .61)
        yaw += -14*pre+24*hit-7*trail
        roll += -9*pre+15*hit-4*trail
        pitch += 8*pre-13*hit+5*trail
        x += 1.25*pre-2.3*hit
        z += -1.3*pre+3.75*hit+1.9*trail
        y += 1.25*pre-3*spring+.8*trail
        curl += 15*pre-20*hit
        fan += 18*pre-25*hit
        fold, reach, sweep = .7*hit, .8*pre, hit
        pump += .16*pre-.19*hit
    elif not small and action == 'r':
        # Spread all legs simultaneously. The web crown settles after the pads.
        pitch += -14*pre+7*hit-3*trail
        y += -2.25*pre+1.95*hit-.8*trail
        z += .65*pre-.75*hit
        curl += 29*pre+4*hit+9*trail
        nod += -5*pre+11*hit
        pump += .17*pre-.09*hit
        reach, fold, spread = 1.06*pre, .85*pre, 1.45*hit+.6*trail
        open_jaw, clamp = pre, hit
    elif small and action == 'q':
        back = _pulse(t, .43, .54, .645)
        second = _pulse(t, .515, .69, .95)
        spring = _pulse(t, .12, .283, .423)+.6*back
        pitch += -13*spring+10*hit+9*second
        yaw += -12*pre+11*hit-13*second
        roll += 8*hit-8*second
        z += 1.1*pre-2.6*hit-3*second
        y += 1.3*pre-3.1*spring+.78*(hit+second)
        curl += 17*spring-9*(hit+second)
        sweep, reach = hit-second, .92*spring
        open_jaw, clamp = pre+back, hit+second
    elif small and action == 'w':
        sneak = _pulse(t, .08, .5, .98)
        y += 1.6*sneak
        yaw += -13*pre+18*hit-9*trail
        x += 1.2*pre-1.55*hit+.64*trail
        z += .85*pre-1.6*hit
        curl += -12*sneak
        spread, fold, pump = .7*sneak, .1*pre, -.14*sneak
        look -= yaw*.85
    elif small and action == 'e':
        # Raise the venom gland against a firmly splayed rear pair, snap it down.
        rear = pre+.35*hit
        pitch += 15*pre-9*hit+4*trail
        y -= 1.05*pre-.55*hit
        yaw += -9*pre+9*hit
        curl += 25*pre-25*hit+9*trail
        fan += 17*pre-15*hit
        spread, pump = .6*hit, .28*pre-.19*hit+.06*trail
        nod -= pitch
    elif small and action == 'r':
        # Nurturing contractions run from the sac into a double foreleg stamp.
        after = _pulse(t, .535, .72, .98)
        swell = _pulse(t, .42, .57, .745)
        pitch += -14*pre+10*hit-7*swell+8*after
        y += -1.75*pre+1.3*hit-1.15*swell+.85*after
        reach = pre+.76*swell
        curl += 25*pre-12*hit+15*swell-9*after
        pump += .28*pre-.18*hit+.21*swell-.14*after
        spread, fold = hit+.8*after, .35*pre
        open_jaw, clamp = pre+swell, hit+after
    shift = _mul((x, y, z), heft)
    m = _matrix((pitch, yaw, roll))
    out['body'] = [pitch, yaw, roll, *shift]
    out['head'] = [nod, look, tilt]
    out['abdomen'] = [curl, fan, -roll*.65, 0, 0, 0, 1+pump*.72, 1+pump, 1-.26*pump]
    out['spinnerets'] = [-curl*.42, -fan*.4, roll*.55]
    if small:
        out['venom_sac'] = [0, 0, 0, 0, 0, 0, 1+.68*pump, 1+.86*pump, 1+.55*pump]
    for side, sign in [('left', 1), ('right', -1)]:
        twitch = sin(3*wave+sign*.4)
        out['spinneret_'+str(sign)] = [-7*open_jaw, sign*42*pump, 0]
        out['jaw_'+side] = [-20*open_jaw+9*clamp, sign*(-24*open_jaw+22*clamp), 0]
        out['palp_'+side] = [8*twitch+19*open_jaw, -7*sign*twitch, sign*14*(reach-clamp)]
        for i in range(4):
            key = f'{side}_{i}'
            front = (1., .35, 0., 0.)[i]
            back = (0., 0., .3, 1.)[i]
            bias = (i-1.5)/1.5
            dx = sign*(1.8*spread-1.52*fold-1.6*spring+front*sweep*1.5*sign)
            lift = front*(4.3*reach+2.9*recoil)+back*3.6*rear+spring*4.25
            dz = front*(-3.25*reach+2.3*recoil)+bias*(1.6*spread+1.3*spring)
            dz += shift[2]*spring
            if moving or sneak:
                p = t if moving else 2*t
                drift, step = _stride(p+(.5 if sign < 0 else 0)+i*.46)
                mix = 1 if moving else sneak
                lift += mix*2.75*step
                dz += mix*4.55*drift
                dx += sign*step*mix*.78
            elif action == 'idle' and i == 0:
                # Tap one palp-side foot, then the other, rather than mirroring.
                probe = _pulse(t, .05, .17, .26) if sign > 0 else _pulse(t, .54, .68, .82)
                lift += 1.4*probe
                dz -= 1.35*probe
            _plant(out, bones, key, m, shift, _mul((dx, -lift, dz), heft))
            out['claw_'+key] = [-7*lift, sign*4*lift, 0.]
    return out


def _carapace(mite, action, t, bones):
    # Guide each dorsal joint along a travelling wave. Reconstruct local angles
    # from adjacent tangents, so the rings stay connected through steep turns.
    out = {}
    moving = action == 'move'
    wave = tau*t if action in ('idle', 'move') else 0
    pre = _pulse(t, 0, .25, .415)
    hit = _pulse(t, .27, .42, .67)
    trail = _pulse(t, .42, .62, .985)
    gape = pinch = dig = tuck = spray = leap = 0.
    head = [2*sin(wave), 6*sin(wave), 3*sin(2*wave)]
    if action == 'attack':
        gape, pinch = pre, hit
        head = [-13*pre+9*hit, (7 if mite else -8)*(pre-hit), 6*hit]
    elif action == 'q':
        gape, pinch = pre+.27*trail, hit
        head = [-16*pre+9*hit, 19*pre-13*hit+5*trail, -10*pre+8*hit]
        spray = .72*pre
    elif action == 'w' and mite:
        leap = _pulse(t, .185, .39, .685)
        gape, pinch, tuck = pre+.35*trail, hit, leap
        head = [-17*pre+18*hit, 11*hit-9*trail, 6*hit]
    elif action == 'w':
        dig = _pulse(t, .17, .45, .845)
        gape, pinch = .65*pre, dig
        head = [12*dig-16*trail, 9*dig*sin(3*tau*t), 10*dig*cos(3*tau*t)]
    elif action == 'e' and mite:
        spray = pre+hit
        head = [-8*pre+11*hit-14*trail, -6*pre, 0]
        gape, pinch = .3*pre+.92*hit, trail
    elif action == 'e':
        dig = pre
        gape, pinch, spray = hit, trail, hit
        head = [7*pre-25*hit-5*trail, -4*pre, 0]
    elif action == 'r' and mite:
        leap = _pulse(t, .22, .375, .58)
        tuck = pre+leap*.6
        spray, gape, pinch = hit, pre, hit
        head = [-14*pre+8*hit, -25*pre+24*hit-6*trail, 12*hit]
    elif action == 'r':
        spray, gape, pinch = pre+.52*hit, pre, hit
        head = [-14*pre+7*hit, 0, -5*trail]
    out['head'] = head

    def displacement(i):
        # Poses specified as offsets of the *world* centreline from rest.
        rear = i/6.
        nose = 1-rear
        ripple = sin(wave-i*.86)
        x = (.77 if moving else .34)*ripple
        y = (.26 if moving else .15)*sin(2*wave-i*.93)
        z = (.18 if moving else .06)*cos(wave-i*1.3)
        roll = (4.8 if moving else 2.7)*sin(wave-i*.8)
        if action in ('idle', 'move'):
            return (x, y, z), roll
        # Attack wave reaches the tail last, while the jaw already settles.
        lag = i*.031
        p = _pulse(t-lag, 0., .235, .415)
        s = _pulse(t-lag, .27, .42, .645)
        r = _pulse(t-lag, .42, .63, .806)
        z += nose*(1.1*p-2.12*s+.35*r)
        if action == 'attack':
            x += (.72 if mite else -.62)*(p-s)
            y += nose*(-1.35*p+(.66 if mite else -.29)*s-.45*r)
            roll += 7*(p-s)
        elif action == 'q':
            # Coil, slice across the target, then release in a decreasing S.
            x += (2.1 if mite else 2.8)*cos(i*.54)*(p-s+.37*r)
            y -= (1.35*p+.65*s)*nose
            roll += (15 if mite else 10)*(p-s)+4*r
            z += (.63*p-1.33*s)*(1-rear*.7)
        elif action == 'w' and mite:
            # The head springs first. Tarsi fold toward the host in flight.
            y += .97*p-4.5*leap*(1-.43*rear)-1.7*s
            z += -1.9*leap
            x += 1.55*sin(i*.65-1)*leap
            roll += 13*s
        elif action == 'w':
            y += -1.15*p+1.26*s-1.1*r
            z += -1.4*dig+2.2*r
            x += 1.76*dig*sin(i*1.03-2*tau*t)
            roll += 14*dig*cos(i*1.04-2*tau*t)
        elif action == 'e' and mite:
            # Rear segments push against the ground. Fire, then kick back.
            y += -2.1*p*nose+.37*s-1.2*r
            z += nose*(1.28*r-.5*s)
            roll -= 7*p-5*r
        elif action == 'e':
            # Wedge under the ground and lever it upward. Legs 3-5 anchor.
            y += nose*nose*(.74*p-4.3*s+.38*r)
            z += nose*(-.76*p+.68*s)
            roll += nose*7*s
        elif action == 'r' and mite:
            # Hook around the target instead of spinning the entire rig.
            x += 3.12*(pre-hit)*cos(i*.5)+.74*r
            y += 1.35*pre-2.28*leap-1.38*s
            z += 2*nose*pre-1.55*hit
            roll += -17*p+24*s-9*r
        elif action == 'r':
            # A hard head strike after a rear-to-front upheaval, then a
            # smaller reverse travelling pulse as each plate settles.
            raise_at = .289-i*.031
            lift = _pulse(t, raise_at-.137, raise_at, raise_at+.15)
            y += -(3.5+nose*.64)*lift+(.94-1.54*nose)*s-1.9*r
            x += (.76*s-.7*r)*cos(.65*i)
            z += 1.3*p-1.24*s
            roll += 7*(lift-r)
        return (x, y, z), roll

    offsets = [bones[f'segment_{i}']['offset'] for i in range(7)]
    shifts, roll = zip(*(displacement(i) for i in range(7)))
    rest, current, frames = [offsets[0]], [_add(offsets[0], shifts[0])], []
    for i in range(1, 7):
        rest.append(_add(rest[-1], offsets[i]))
        # Preserve distances between ring centres even during a lunge.
        aim = _sub(_add(rest[i], shifts[i]), current[-1])
        current.append(_add(current[-1], _mul(_unit(aim), hypot(*offsets[i]))))
    for i in range(7):
        d = _sub(current[min(6, i+1)], current[max(0, i-1)])
        d0 = _sub(rest[min(6, i+1)], rest[max(0, i-1)])
        frames.append(_matrix((degrees(atan2(d0[1], d0[2])-atan2(d[1], d[2])),
                               degrees(atan2(d[0], d[2])), roll[i])))
        key = f'segment_{i}'
        if i == 0:
            out[key] = [*_angles(frames[i]), *shifts[i]]
        else:
            offset = _turn(_inverse(frames[i-1]), _sub(current[i], current[i-1]))
            out[key] = [*_angles(_relative(frames[i-1], frames[i])), *_sub(offset, offsets[i])]
        flare = _pulse(t-i*.031, .2, .42, .71) if action not in ('move', 'idle') else 0
        out[f'crest_{i}'] = [2.5*sin(wave-.71*i)+14*flare+9*spray-9*tuck, 0., 0.]
    for side, sign in [('left', 1), ('right', -1)]:
        out['jaw_'+side] = [-15*gape+8*pinch, sign*(-24*gape+15*pinch), -9*sign*gape]
        out['antenna_'+side] = [10*sin(2*wave+sign*.6)-20*dig+11*gape,
                               sign*(13*sin(wave)+21*tuck-19*spray), 5*sign*sin(3*wave)]
        out['tail_'+side] = [6*sin(wave-1)-8*dig+13*spray, sign*(7*sin(2*wave)+22*spray), 0]
        for j, i in enumerate((0, 1, 2, 4, 5)):
            key = f'{side}_{j}'
            lead = (1-j/4)**2
            step = lift = side_step = 0.
            if moving:
                # Left and right sides overlap, with rear legs initiating each wave.
                displacement_z, swing = _stride(t+i*.215+(.5 if sign < 0 else 0))
                step = 2.95*displacement_z
                lift = (2.2 if mite else 1.52)*swing
                side_step = .58*swing
            elif action == 'idle':
                probe = _pulse(t, .09, .19, .3) if sign > 0 else _pulse(t, .61, .72, .89)
                lift = lead*probe
                step = -.65*lift
            else:
                dx, dy, dz = _sub(current[i], rest[i])
                # Front feet paw the earth and follow the mandibles. Rear legs
                # remain braced unless the entire animal is airborne.
                paw = max(0, sin(3*tau*t+sign*1.57))**2
                lift = max(0., -.85*dy)*lead+.88*lead*pre+dig*paw*1.86+leap*(3.2+1.3*lead)
                step = dz*(.68*lead+.32*leap)+lead*dig*2.1*cos(3*tau*t+sign*1.57)
                side_step = sign*dx*.43+spray*.66-tuck*1.33
            _plant(out, bones, key, frames[i], _sub(current[i], rest[i]), (sign*side_step, -lift, step))
    out['tail_center'] = [9*sin(wave-1.3)+23*spray-14*tuck, 8*cos(wave), 0]
    return out


def sample(hero, action, t, bones):
    if action not in ('idle', 'move') and (t <= 0 or t >= 1):
        action, t = 'idle', 0.
    if hero in ('spider', 'cave_spider'):
        return _arachnid(hero == 'cave_spider', action, t, bones)
    return _carapace(hero == 'endermite', action, t, bones)
