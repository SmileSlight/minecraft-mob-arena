"""Weapon choreography for the tide guard, duelists, executioners and bounty hunter.

A pose is directed in *stage* coordinates: shoulder centre, +X to the hero's
left, +Y down, reach positive toward the target. This lets the planted feet
and point of a blade take independent paths while the spine twists between.
"""
from math import acos, asin, atan2, cos, degrees, pi, radians, sin, sqrt

ZERO = (0., 0., 0.)
TAU = pi * 2


def _add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def _sub(a, b):
    return tuple(x - y for x, y in zip(a, b))


def _mul(a, n):
    return tuple(x * n for x in a)


def _lerp(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def _dot(a, b):
    return a[0]*b[0] + a[1]*b[1] + a[2]*b[2]


def _length(a):
    return sqrt(_dot(a, a))


def _unit(a):
    return _mul(a, 1/max(1e-7, _length(a)))


def _cross(a, b):
    x, y, z = a
    u, v, w = b
    return y*w - z*v, z*u - x*w, x*v - y*u


def _transpose(a):
    return tuple(zip(*a))


def _apply(m, v):
    return tuple(_dot(r, v) for r in m)


def _compose(a, b):
    columns = _transpose(b)
    return tuple(tuple(_dot(r, c) for c in columns) for r in a)


def _xyz(x, y, z):
    x, y, z = radians(x), radians(y), radians(z)
    cx, cy, cz = cos(x), cos(y), cos(z)
    sx, sy, sz = sin(x), sin(y), sin(z)
    return ((cy*cz, cz*sy*sx - sz*cx, cz*sy*cx + sz*sx),
            (cy*sz, sz*sy*sx + cz*cx, sz*sy*cx - cz*sx),
            (-sy, cy*sx, cy*cx))


def _angles(m):
    h = sqrt(m[0][0]**2 + m[1][0]**2)
    if h < 1e-6:
        return [degrees(atan2(-m[1][2], m[1][1])), degrees(atan2(-m[2][0], h)), 0.]
    return [degrees(atan2(m[2][1], m[2][2])), degrees(atan2(-m[2][0], h)),
            degrees(atan2(m[1][0], m[0][0]))]


def _blade(pitch, yaw, roll):
    # Roll turns the cutting edge around the shaft without steering its tip.
    return _compose(_xyz(0, yaw, 0), _compose(_xyz(pitch, 0, 0), _xyz(0, 0, roll)))


def _point(x, y, reach):
    return x, y, -reach


def _ease(a, b, t):
    f = min(1., max(0., (t-a)/(b-a)))
    return f*f*(3-2*f)


def _pulse(t, a, b, c):
    return _ease(a, b, t) * (1 - _ease(b, c, t))


def _track(seq, t):
    """Nonuniform monotone cubic in each channel. No overshoot on a planted hold."""
    if t <= seq[0][0]:
        return seq[0][1:]
    if t >= seq[-1][0]:
        return seq[-1][1:]
    i = 0
    while seq[i+1][0] < t:
        i += 1
    a, b = seq[i], seq[i+1]
    prev, after = seq[max(i-1, 0)], seq[min(i+2, len(seq)-1)]
    dt = b[0] - a[0]
    u = (t-a[0])/dt
    smooth = u*u*(3-2*u)
    result = []
    for j in range(1, len(a)):
        y, z = a[j], b[j]
        d = (z-y)/dt
        left = (y-prev[j])/max(1e-8, a[0]-prev[0])
        right = (after[j]-z)/max(1e-8, after[0]-b[0])
        m = 2*left*d/(left+d) if left*d > 0 else 0
        n = 2*right*d/(right+d) if right*d > 0 else 0
        result.append(y+(z-y)*smooth + dt*u*(1-u)*((1-u)*m-u*n))
    return result


def _offset(bones, key, default):
    return bones.get(key, {}).get("offset", default)


# Guide the bend plane around the shoulder on wide, crossing paths. Keeping
# the same pole through these cuts would flip the elbow on a straight arm.
_POLES = {
    ('drowned','q','right'): (-1.42,.2,.96),
    ('wither_skeleton','q','left'): (1.08,.9,1.4),
    ('wither_skeleton','w','left'): (1.42,.44,.96),
    ('wither_skeleton','e','left'): (.65,.9,1.4),
    ('zombified_piglin','q','left'): (1.42,.2,1.4),
    ('zombified_piglin','e','right'): (-.35,.44,2),
    ('piglin_brute','q','left'): (.65,.44,1.4),
    ('piglin_brute','e','right'): (-.65,.9,1.4),
    ('vindicator','q','left'): (.35,.2,1.4),
    ('vindicator','w','left'): (.65,.9,0),
    ('vindicator','r','left'): (.65,.9,-.58),
}


def _support(grip, offset, chest, bones, strength):
    # Constrain the grip to the intersection of both arms' reach spheres.
    target = grip
    for _ in range(4):
        for side, sign in (('left', 1), ('right', -1)):
            shoulder = _apply(chest, (_offset(bones, side+'_arm', (5*sign,0,0))[0],0,0))
            origin = shoulder if sign == -1 else _sub(shoulder,offset)
            span = _length(_offset(bones,side+'_forearm',(0,5,0))) + _length(_offset(bones,side+'_hand',(0,5,0))) - .03
            line = _sub(target,origin)
            if _length(line) > span:
                target = _add(origin,_mul(_unit(line),span))
    return _lerp(grip,target,strength)


def _arm(out, bones, side, chest, target, orientation, hero, action, t):
    # The elbow follows an outward pole. Negative X is flexion, leaving
    # the wrist free to drive the blade tangent independently of the elbow.
    sign = -1 if side == 'right' else 1
    arm, lower, hand = (side + suffix for suffix in ('_arm', '_forearm', '_hand'))
    offset = _offset(bones, arm, (5*sign, -10, 0))
    centre = _offset(bones, 'right_arm', (-5, -10, 0))
    shoulder = _apply(chest, _sub(offset, (0, centre[1], centre[2])))
    a = max(.5, _length(_offset(bones, lower, (0, 5, 0))))
    b = max(.5, _length(_offset(bones, hand, (0, 4, 0))))
    line = _sub(target, shoulder)
    dist = min(a+b-.022, max(abs(a-b)+.05, _length(line)))
    f = _unit(line)
    pole = (sign * 1.42, 1.12, .96)
    guide = _POLES.get((hero,action,side))
    if guide is not None:
        pole = _lerp(pole,guide,_ease(.01,.22,t)*(1-_ease(.75,.99,t)))
    lateral = _cross(f, pole)
    if _length(lateral) < .045:
        lateral = _cross(f, (0., 0., 1.))
    axis = _unit(lateral)
    h = (dist*dist + a*a - b*b)/(2*dist)
    elbow = _add(_mul(f, h), _mul(_cross(axis, f), sqrt(max(0., a*a-h*h))))
    upper = _unit(elbow)
    world = _transpose((axis, upper, _cross(axis, upper)))
    bend = -degrees(acos(min(1., max(-1., (dist*dist-a*a-b*b)/(2*a*b)))))
    out[arm] = _angles(_compose(_transpose(chest), world))
    out[lower] = [bend, 0., 0.]
    if orientation is not None:
        fore = _compose(world, _xyz(bend, 0, 0))
        out[hand] = _angles(_compose(_transpose(fore), orientation))
    else:
        out[hand] = [-5., 0., -4.*sign]
    return _add(shoulder, _mul(f, dist))


# Positions are in model pixels. Body = lean, yaw, bank, sink, lateral, reach, gaze.
# Weapon = grip (x, down, reach), blade (pitch, yaw, edge roll). Free hand = x, down, reach.
# A final channel optionally transfers the second hand onto the shaft.
def _k(t, body, grip, free, support=0.):
    return (t, *body, *grip, *free, support)


# Each stance also determines width, right foot advance, running stride, ankle lift.
_STANCE = {
    'drowned': ((10, 17, -3, 1.16, -.25, -.4, 2), (-8, 5, 3, -58, 17, 3), (5, 4, 6), 1.05, -1.7, 3.6, 2.35),
    'wither_skeleton': ((3, -18, 1, .78, -.3, 0, 4), (-6, 6, 7, 9, -17, -27), (6.5, 6.8, .4), .7, 2.1, 4.15, 2.65),
    'zombified_piglin': ((21, 12, -9, 1.7, .6, -.5, 10), (-9, 7, 1, 16, 32, -26), (4.7, 6.3, 5), 1.24, -1.5, 3.95, 2.2),
    'piglin': ((9, 19, 4, 1.24, -.15, -.4, 1), (-3, 4.3, 5, -68, -28, -7), (4, 5, 7), .84, -1.55, 3.9, 2.4),
    'piglin_brute': ((14, 9, -5, 1.75, 0, -.3, 2), (-8.5, 6.6, 2.8, -21, 30, -5), (6, 4.7, 6.1), 1.7, -1.7, 3.45, 2.1),
    'vindicator': ((10, 24, -3, 1.15, .22, -.3, 5), (-6.5, 3.4, 4.5, -62, 19, 4), (4.7, 5, 5.3), 1.2, -1.8, 4.1, 2.55),
}

# Per-hero choreography. The anticipation, edge crossing, overshoot, and deceleration
# are distinct keys to preserve a long readable recovery after the contact event.
_KEYS = {
    'drowned': {
        # Low hand to horizontal, rear leg drives the trident point straight through.
        'attack': [
            _k(.21,(1,44,-6,1.85,-1,-1.55,-4), (-9,4,-3,-19,8,2), (2,1,10)),
            _k(.33,(8,20,-3,1.42,-.6,-.4,0), (-7,3,3,-6,-12,0), (3,2,8)),
            _k(.42,(21,-24,3,1.45,.05,1.96,5), (-3,1,11.6,1,-6,4), (8,4,-2)),
            _k(.51,(24,-30,4,1.96,.3,2.15,6), (-2,1.8,11.8,5,-3,9), (8,5,-4)),
            _k(.69,(15,-9,-2,1.57,-.65,.9,3), (-6,5,6,13,2,8), (8,6,1)),
        ],
        'q': [
            _k(.17,(0,42,-8,1.7,-.9,-1,-7), (-9,-2,-4,-40,2,3), (3,2,9)),
            _k(.29,(-15,59,-11,2,-1.2,-2,-11), (-7,-6,-9,-10,-5,-4), (2,-1,12)),
            _k(.36,(4,26,1,1,-.4,.1,-6), (-7,-7,-1,-7,-3,-3), (4,1,8)),
            _k(.42,(18,-21,10,1.5,.6,2,0), (-3,-3,10,-2,-4,0), (8,5,-3)),
            _k(.54,(34,-45,13,2.4,1.1,2.4,8), (1.2,5,10,14,-17,-18), (7,7,-5)),
            _k(.77,(16,-8,-1,1.55,.3,.2,4), (-7,7,4,-23,2,10), (5,5,4)),
        ],
        'w': [
            _k(.18,(28,39,-14,3.8,-1.3,-1.7,4), (-7,4,2,6,5,20), (4,2,10)),
            _k(.31,(38,18,-18,2.65,-.5,1,-2), (-6,2,6,-6,-8,25), (7,6,2)),
            _k(.42,(48,-17,-14,1.4,.25,3.4,-9), (-3,0,10,-1,-5,14), (10,4,-5)),
            _k(.5,(42,-32,-3,1.6,.6,3.9,-7), (-1,-1,11,-6,0,8), (9,6,-6)),
            _k(.66,(27,-14,8,3.25,.5,1.65,9), (-7,4,8,12,12,-13), (8,6,3)),
        ],
        'e': [
            _k(.2,(20,-4,1,2.45,.1,-.85,12), (-4,3,7,-68,-27,-9), (1,2,7)),
            _k(.31,(24,-10,4,2.92,-.1,-1.2,17), (-3,1,8,-60,-30,10), (-1,0,7)),
            _k(.42,(-8,16,-5,.63,.6,.1,-10), (-12,.2,1,-41,59,0), (9,-1.6,7.4)),
            _k(.55,(-11,20,-7,.88,.78,.22,-7), (-12,-2,-.3,-49,69,-15), (11,-2,5)),
            _k(.72,(0,19,-6,1.1,.2,0,-3), (-10,1,2,-67,45,-10), (7,1,7)),
        ],
        'r': [
            _k(.18,(23,24,-8,3,-.5,-1.2,12), (-6,6,4,-74,28,0), (2,3,9)),
            _k(.31,(-2,9,5,1.7,-1,-.6,-20), (-7,-2,5,-80,12,0), (6,-2,7)),
            _k(.42,(-16,-8,11,.42,-.4,0,-35), (-6,-9,2,-90,0,0), (11,1,1)),
            _k(.53,(-13,-9,12,.61,-.1,.1,-31), (-6,-9.2,3,-91,2,0), (10,-1,4)),
            _k(.68,(23,-20,8,2.3,.3,1.35,7), (-4,1,11,-33,-9,4), (9,4,1)),
            _k(.78,(27,-13,6,2.66,0,1,12), (-5,4,10,-15,-12,1), (7,6,0)),
        ],
    },
    'wither_skeleton': {
        'attack': [
            _k(.20,(4,26,-3,1.55,-1,-1,0), (-10,0,.2,-42,67,-52), (4,3,8)),
            _k(.32,(9,8,1,1.2,-.6,.35,1), (-10,1,6,-20,43,-48), (6,4,6)),
            _k(.42,(16,-34,7,1.2,.38,2,5), (-1,3,11,1,-10,-57), (8,6,-2)),
            _k(.55,(18,-52,10,2,.95,2.1,9), (4,6,9,18,-65,-45), (7,7,-6)),
            _k(.76,(6,-16,1,1.23,0,0,1), (-3.8,7,7,18,-30,-32), (7,7,0)),
        ],
        # Ring cut: low-to-high draw followed by the hips turning through 360°.
        'q': [
            _k(.2,(14,24,-9,2.95,-1,-1,4), (-9,6,0,14,55,-87), (4,2,7)),
            _k(.32,(6,33,-6,1.5,-.4,-.6,0), (-12,4,1,7,78,-92), (1,3,7)),
            _k(.42,(13,-16,3,1.6,.6,.8,0), (-6,2,10,-4,12,-90), (9,4,1)),
            _k(.54,(11,-40,5,1.9,.34,0,0), (3,1,8,-8,-45,-92), (7,3,-7)),
            _k(.65,(8,-29,6,1.14,-.2,0,0), (-4,1,12,-9,-9,-91), (8,4,0)),
            _k(.77,(21,-38,11,2.83,.8,.4,10), (3,6,9,12,-53,-62), (8,6,-1)),
        ],
        'w': [
            _k(.18,(-3,7,-6,1.35,.65,-1.9,-4), (-6,1,7,-57,-18,-20), (4,1,6)),
            _k(.29,(1,17,-8,2,.48,-2.1,0), (-6,1,6,-23,-70,-17), (5,-2,8)),
            _k(.42,(8,20,-8,2.45,.85,-2.65,3), (-6,3,5,-26,-68,-10), (4,0,6)),
            _k(.54,(5,-18,0,.95,-.2,.65,1), (-1,0,11,-16,-4,59), (9,3,-4)),
            _k(.66,(9,-8,-7,1,-1,1.26,-4), (-11,-3,6,-34,65,51), (6,5,-2)),
        ],
        'e': [
            _k(.21,(27,13,-5,3.3,-.2,-2,4), (-7,5,0,2,-7,-83), (1,3,9)),
            _k(.32,(28,-21,-7,2,-.8,1,3), (-4,4,7,-1,-3,-75), (9,5,0)),
            _k(.42,(34,-46,-9,1.25,-1,3.4,-3), (-2,1,13,-5,-2,-74), (7,4,-10)),
            _k(.52,(29,-53,-8,2,-1,3.8,0), (-1,1,13,-7,-2,-78), (7,5,-8)),
            _k(.71,(20,-36,-3,3.2,-1.5,1.8,4), (-7,3,9,-6,26,-41), (9,5,0)),
        ],
        'r': [
            _k(.16,(-7,-8,-8,.75,-.2,-.3,-13), (-5,-1,6,-82,-5,8), (2,1,7)),
            _k(.31,(-16,8,-10,.61,.1,-1,-20), (-6,-8,3,-128,13,0), (3,1,10)),
            _k(.42,(12,-22,8,1.42,-.4,1.7,-3), (-4,-2,11,-5,-12,0), (9,3,-1)),
            _k(.56,(16,-31,7,1.85,-.5,1.8,2), (-4,-1,11,0,-11,-1), (8,3,-3)),
            _k(.75,(1,-13,-5,1,-.1,.2,0), (-7,0,7,-81,-18,-15), (4,4,5)),
        ],
    },
    'zombified_piglin': {
        'attack': [
            _k(.15,(17,22,-14,2.2,-.8,-.8,8), (-9,4,-1,4,47,-4), (4,3,7)),
            _k(.29,(6,35,-12,1,-1,-1,-3), (-10,-4,-1,-89,35,-13), (4,2,8)),
            _k(.42,(29,-26,9,2.2,.7,1.67,8), (-3,3,10,2,-9,-21), (9,4,-1)),
            _k(.52,(35,-37,13,2.8,1,2,19), (-2,7.6,8,32,-24,-28), (8,6,-3)),
            _k(.75,(29,-3,-4,2,.8,.75,13), (-7,8,4,25,18,-28), (6,7,1)),
        ],
        'q': [
            _k(.21,(27,50,-18,2.92,-1,-1.4,5), (-11,5,-3,9,87,-86), (1,1,9)),
            _k(.33,(14,23,-8,1.42,-.6,.6,-4), (-12,2,2,-7,65,-83), (6,2,5)),
            _k(.42,(24,-29,5,2,.55,1.9,6), (-2,4,12,4,-6,-86), (7,2,-5)),
            _k(.55,(31,-64,15,3.1,1.45,2.25,17), (6,5,7,11,-91,-96), (3,5,-10)),
            _k(.72,(27,-28,10,2.77,.3,.6,13), (-1,8,8,26,-43,-74), (8,7,1)),
        ],
        'w': [
            _k(.17,(36,26,-11,3.2,-.6,-1,22), (-7,6,4,-11,-9,-16), (4,4,7)),
            _k(.31,(43,6,-4,3.96,0,-1.1,26), (-4,3,7,-20,-31,-22), (1,2,7)),
            _k(.42,(-17,-5,7,.65,.4,0,-40), (-12,2,2,-39,76,3), (12,-1,2)),
            _k(.52,(-11,-12,9,.8,.6,.25,-29), (-13,2,0,-31,90,-15), (13,1,-1)),
            _k(.69,(0,9,-5,1.1,-.4,0,-21), (-11,4,-1,-12,69,-16), (9,5,3)),
        ],
        'e': [
            _k(.21,(18,-33,9,2,.9,-1.55,7), (-9,2,6,-35,14,-10), (8,1,-3)),
            _k(.36,(23,16,-3,1.5,.4,1.15,0), (-10,4,-2,-12,61,14), (4,-1,10)),
            _k(.42,(33,48,-14,1.9,1.05,2.55,1), (-6,3,-9,6,87,36), (1,0,13)),
            _k(.53,(29,39,-10,2.7,.8,2,4), (-8,2,-7,-22,74,30), (2,1,12)),
            _k(.66,(-8,-30,12,1.4,-1.05,-1.8,-12), (-8,-2,6,-65,-12,-10), (9,3,-3)),
            _k(.79,(2,-18,8,2,-.55,-1.4,-2), (-9,0,6,-56,0,-17), (8,5,-2)),
        ],
        'r': [
            _k(.17,(34,44,-10,3.2,-1,-1,12), (-11,3,-2,-36,52,-81), (3,2,7)),
            _k(.32,(18,27,-6,1.52,-.35,.1,4), (-13,2,-1,-11,91,-96), (5,1,6)),
            _k(.42,(14,-19,8,1.1,.5,.4,-6), (-9,1,8,-7,34,-94), (10,3,-3)),
            _k(.57,(9,-8,5,1.44,.4,0,-3), (-13,0,5,-14,66,-89), (10,4,-3)),
            _k(.7,(21,-16,-7,2.2,-.6,0,7), (-12,5,7,9,57,-79), (9,6,-1)),
            _k(.81,(36,-54,13,3.4,1,1.6,14), (4,5,9,17,-81,-71), (5,5,-8)),
        ],
    },
    'piglin': {
        'attack': [
            _k(.23,(11,26,6,1.72,.6,-.5,-4), (-3,1,5,-91,-5,2), (3,2,7),1),
            _k(.42,(15,23,5,1.82,.5,.2,1), (-2,.5,6,-90,-3,3), (3,2,7),1),
            _k(.48,(9,27,7,1.55,.3,-.8,-4), (-3,-1,4,-101,-3,7), (3,2,6),1),
            _k(.62,(10,24,8,1.61,.3,-.5,-1), (-3.4,1,4,-89,-9,4), (2,2,6),1),
            _k(.79,(12,21,6,1.66,.4,-.6,4), (-4,4,5,-66,-23,-5), (1,3,6),.4),
        ],
        'q': [
            _k(.15,(20,-5,4,2.04,0,-.4,19), (-3,5,6,-62,-39,-27), (0,4,7),.32),
            _k(.29,(16,36,13,3.6,.72,-.4,-6), (-2,.25,5,-93,-8,19), (3,2,7),1),
            _k(.42,(21,31,11,3.64,.75,.8,0), (-1.7,.2,5,-88,-3,19), (4,1,9),1),
            _k(.49,(8,37,15,3.55,.5,-.7,-5), (-2.6,-1,3,-105,3,22), (3,1,8),1),
            _k(.7,(13,34,8,3.12,.38,-.66,0), (-3,1,5,-83,-7,13), (3,2,8),1),
        ],
        'w': [
            _k(.2,(24,-13,9,1.9,.3,-.8,25), (-8,6,3,-43,27,11), (5,8,1)),
            _k(.34,(9,4,2,1.42,-.2,-.4,10), (-8,6,3,-47,22,6), (4,4,7)),
            _k(.42,(1,23,-5,1,.6,.8,1), (-9,5,1,-55,30,6), (2,.5,11)),
            _k(.58,(3,22,-3,1.18,.6,.65,3), (-9,5,1,-49,26,2), (2,1,10)),
            _k(.76,(16,4,0,1.46,.3,0,17), (-6,4,6,-66,-9,-17), (2,3,7)),
        ],
        'e': [
            _k(.16,(13,-16,13,2,.55,-1,11), (-8,4,3,-66,11,16), (9,6,0)),
            _k(.32,(24,2,8,2.6,.4,.4,7), (-8,6,1,-52,26,4), (7,7,5)),
            _k(.42,(3,32,-7,.95,.3,1.5,-14), (-8,5,-2,-45,35,-8), (3,-3,10)),
            _k(.53,(-5,39,-8,.91,.15,1.35,-23), (-8,4,-2,-61,36,-5), (4,-6,10)),
            _k(.73,(4,29,-3,1.28,-.15,.37,-5), (-6,2,4,-83,5,0), (7,2,7)),
        ],
        'r': [
            _k(.19,(22,-8,-2,2.56,0,-.7,19), (-3,4,6,-65,-38,-34), (-1,4,6)),
            _k(.34,(12,31,6,2.22,.48,.12,-5), (-2,0,5,-95,-9,4), (2,1,8),1),
            _k(.42,(18,27,8,2.44,.6,.6,0), (-2,.6,5,-90,-4,8), (3,2,8),1),
            _k(.71,(21,26,6,2.67,.72,.86,0), (-2,.7,5,-89,-3,8), (3,3,7),1),
            _k(.83,(9,37,6,1.68,.5,-.4,-3), (-3,0,3,-95,0,5), (3,3,7),1),
        ],
    },
    'piglin_brute': {
        'attack': [
            _k(.24,(21,34,-14,2.35,-.7,-1.5,2), (-11,2,-2,-50,74,-33), (2,1,9)),
            _k(.36,(16,6,-6,1.52,-.25,.6,0), (-9,0,7,-27,26,-36), (6,4,5)),
            _k(.42,(23,-25,5,2,.3,1.44,5), (-3,3,10,8,-9,-41), (7,4,-3)),
            _k(.56,(32,-38,10,3.35,.85,1.92,12), (-1,6.8,8,18,-38,-39), (8,6,-6)),
            _k(.76,(21,-17,-1,2,.37,.8,9), (-6,8,5,22,-13,-18), (6,7,1)),
        ],
        'q': [
            _k(.14,(15,19,-10,2,-.65,-.3,4), (-9,0,1,-71,33,-5), (3,2,8)),
            _k(.28,(-12,39,-14,1,-1.1,-2,-12), (-7,-8,-1,-127,15,0), (2,-1,9)),
            _k(.36,(6,9,2,1.4,-.2,.56,-3), (-6,-6,6,-68,-8,-9), (6,4,4)),
            _k(.42,(29,-18,6,2.8,.46,2.5,7), (-3,3,11,9,-9,-5), (8,4,-3)),
            _k(.54,(42,-26,9,3.6,.6,2.8,17), (-2,5,9,19,-15,-5), (7,5,-6)),
            _k(.76,(27,-8,0,2.8,.2,.5,10), (-6,6,7,16,5,-2), (7,7,-1)),
        ],
        'w': [
            _k(.17,(19,8,7,2.1,.94,-.66,14), (-10,3,2,-37,45,-9), (9,3,5)),
            _k(.29,(-9,-18,11,.98,2.15,-1.1,11), (-11,-2,1,-55,61,-11), (12,0,-1)),
            _k(.42,(29,16,-8,3.68,-1.33,2,26), (-10,6,4,10,52,-6), (6,6,6)),
            _k(.49,(35,20,-10,4,-1.2,2.23,31), (-11,5.5,2,17,64,-15), (7,7,5)),
            _k(.69,(15,18,-4,1.9,-.4,1,11), (-10,5,1,-13,42,-4), (7,4,6)),
        ],
        'e': [
            _k(.21,(33,26,-13,3.89,-.5,-2,7), (-9,4,-3,-16,76,-27), (2,3,8)),
            _k(.33,(39,38,-11,2,-.23,.75,4), (-7,5,-7,-4,94,-23), (2,2,11)),
            _k(.42,(47,48,-5,1.55,.55,3.46,-4), (-6,4,-9,9,105,-23), (1,2,11)),
            _k(.55,(44,34,3,3.44,.63,3.86,5), (-8,5,-5,15,75,-10), (2,5,11)),
            _k(.69,(28,-17,9,3.1,.46,2,7), (-9,5,6,10,29,-15), (8,6,3)),
        ],
        'r': [
            _k(.19,(20,-18,3,2.6,.5,-.5,12), (-4,3,8,-43,-43,-43), (3,2,7)),
            _k(.31,(34,-11,0,3.55,.13,-1.15,21), (-4,3,7,-17,-62,-47), (0,3,7)),
            _k(.42,(-15,14,-10,.83,-.87,-.3,-27), (-10,-6,1,-84,46,-15), (11,-3,4)),
            _k(.58,(-18,18,-11,.97,-.66,0,-39), (-9,-8,1,-105,43,-4), (12,0,2)),
            _k(.74,(0,9,-8,1.24,-.5,.25,-12), (-12,-2,2,-67,61,-14), (10,3,5)),
        ],
    },
    'vindicator': {
        'attack': [
            _k(.2,(1,41,-10,1.3,-1,-1.66,-9), (-9,-3,-.5,-77,20,-7), (3,3,8)),
            _k(.32,(11,15,-1,1.24,-.6,.3,-1), (-8,-3,7,-43,10,-16), (8,3,4)),
            _k(.42,(21,-23,5,2.12,.3,2.14,7), (-4,2,11,5,-13,-14), (9,5,-3)),
            _k(.56,(28,-37,7,2.76,.83,2,16), (-2,6.4,9,25,-27,-18), (6,6,-6)),
            _k(.77,(14,10,-4,1.7,.2,0,8), (-8,6,6,2,14,-8), (6,5,4)),
        ],
        'q': [
            _k(.19,(19,39,-13,2.47,-1,-1.1,5), (-9,1,-4,-21,99,-75), (2,2,9)),
            _k(.32,(7,21,-7,1.1,-.5,.7,-2), (-13,1,4,-10,69,-86), (6,2,5)),
            _k(.42,(20,-23,3,2.21,.45,2.3,5), (-4,4,11,6,-2,-82), (8,4,-4)),
            _k(.54,(24,-60,11,2.68,1,2.1,9), (5,5,9,12,-80,-91), (4,3,-9)),
            _k(.76,(18,-4,3,1.65,.23,.3,7), (-4,7,7,18,-23,-58), (6,5,1)),
        ],
        'w': [
            _k(.18,(15,8,-4,1.9,-.4,-.45,9), (-2,1,7,-68,-9,0), (2,1,7),1),
            _k(.29,(-14,5,-7,.65,-.51,-1,-14), (-2,-7,5,-122,-8,0), (1,-4,5),1),
            _k(.36,(6,-1,-1,1.4,.1,.6,-4), (-1,-4,8,-50,-6,0), (1,-4,8),1),
            _k(.42,(34,-12,6,2.98,.63,2.65,14), (-1,3,10,11,-3,0), (1,2,9),1),
            _k(.52,(43,-11,5,3.68,.6,2.86,24), (-1,5.8,8,23,-4,0), (1,6,9),1),
            _k(.73,(30,7,3,2.32,.3,1.34,12), (-2,6,8,23,-1,1), (2,6,7),1),
        ],
        'e': [
            _k(.19,(26,14,-5,1.84,-.7,-.75,10), (-8,4,3,-53,33,-4), (4,2,5)),
            _k(.32,(8,38,-13,1.1,-.53,-1,0), (-10,1,1,-67,49,-15), (2,-1,6)),
            _k(.42,(18,28,-7,1.44,.24,1.53,-14), (-9,4,-2,-48,67,-9), (3,-3,11)),
            _k(.56,(14,35,-8,1.52,.64,1.78,-19), (-10,6,-4,-28,83,-14), (1,-1,12)),
            _k(.73,(10,22,3,1.23,.2,0,0), (-8,3,4,-61,11,-5), (3,1,6)),
        ],
        'r': [
            _k(.16,(24,12,-11,3,-.3,-.75,14), (-5,5,7,-38,-22,-9), (1,5,6),1),
            _k(.27,(-22,30,-12,1,-.88,-2,-16), (-5,-8,3,-140,7,8), (2,-3,7),1),
            _k(.34,(-14,22,-5,.55,-.5,.47,-6), (-3,-8,5,-111,5,7), (1,-3,6),1),
            _k(.42,(32,-22,7,2.81,.3,2.43,10), (-2,2,10,6,-10,-10), (2,2,7),1),
            _k(.48,(47,-34,13,4.27,.7,3,20), (1,5,9,18,-23,-8), (3,6,7),1),
            _k(.61,(43,-31,10,3.83,.64,2.85,16), (0,4.9,9,17,-14,-4), (3,6,7),1),
            _k(.77,(27,-10,1,2.42,.22,.8,6), (-4,5,7,9,-6,-1), (4,6,6),.84),
        ],
    },
}

# Plant windows and intended reach of the leading foot. Right is -1.
_PLANT = {
    'drowned':         ((1,2.6),(1,3.7),(-1,4.6),(1,.8),(1,1.7)),
    'wither_skeleton': ((-1,2.3),(1,.3),(1,-3),(-1,3.9),(-1,2.76)),
    'zombified_piglin':((1,2.4),(1,3.2),(-1,.4),(1,3.1),(-1,.25)),
    'piglin':          ((1,.3),(1,1.3),(-1,.6),(1,1.7),(1,1.65)),
    'piglin_brute':    ((1,2.3),(1,3.75),(-1,4.65),(1,4.25),(-1,.8)),
    'vindicator':      ((1,2.3),(1,3.4),(1,3.72),(1,1.6),(1,4.4)),
}


def _foot_path(hero, action, t, sign):
    width, right, stride, lift = _STANCE[hero][3:]
    if action == 'move':
        phase = (t + (.5 if sign == 1 else 0)) % 1
        # Forward heel strike, nearly uniform motion in stance, then a loaded
        # toe-off and a faster airborne return that leads into the next step.
        x = _track(((0,1,0,0),(.08,.79,0,0),(.42,-.74,0,0),(.53,-1,.23,13),
                    (.68,-.46,1,17),(.84,.61,.56,-6),(.96,.98,.1,-3),(1,1,0,0)), phase)
        weight = .75 if hero == 'zombified_piglin' and sign == -1 else 1
        return width*.6, x[0]*stride*weight, lift*x[1]*weight, x[2]
    front = -sign * right
    if action != 'idle':
        lead, step = _PLANT[hero][('attack','q','w','e','r').index(action)]
        stamp = (hero,action) == ('piglin_brute','w')
        if sign == lead:
            landing = .42 if stamp else .39
            f = _ease(.1, landing, t) * (1-_ease(.68,.98,t))
            front += step*f
            width += f*min(abs(step)*.17, .56)
            air = _pulse(t, .1, .285 if stamp else .24, landing)
            height = (6.8 if stamp else min(1.85, abs(step)*.47)) * air
            height += min(1.25,abs(step)*.35)*_pulse(t,.67,.81,.98)
            return width, front, height, -10*air
        else:
            push = max(step,0)*_pulse(t,.25,.47,.76)
            return width, front + push*.3, push*.17, push*2.6
    return width, front, 0, 0


def _stance(out, bones, hero, action, t, body):
    lean, turn, bank, sink, shift, drive, gaze = body
    waist = _xyz(0, turn*.27, bank*.21)
    chest = _xyz(lean, turn, bank)
    # Both ankles constrain the height of the pelvis; a long lunge may lower it
    # but cannot stretch a shin to make the recovery foot touch the stage.
    legs = []
    for side, sign in (('right', -1),('left',1)):
        top = _offset(bones, side+'_leg', (1.9*sign,0,0))
        a = _offset(bones,side+'_shin',(0,6,0))[1]
        b = _offset(bones,side+'_foot',(0,4,0))[1]
        width, front, lift, toe = _foot_path(hero, action, t, sign)
        anchor = _apply(waist, top)
        dx = top[0]+width*sign-shift-anchor[0]
        dz = drive-front-anchor[2]
        y = a+b-lift-anchor[1]
        sink = max(sink, y-sqrt(max(.01,(a+b-.04)**2-dx*dx-dz*dz)))
        legs.append((side,sign,dx,y,dz,a,b,toe))
    for side,sign,dx,y,dz,a,b,toe in legs:
        dy = y-sink
        radius = min(a+b-.02,max(abs(a-b)+.01,sqrt(dx*dx+dy*dy+dz*dz)))
        bank_leg = degrees(atan2(-dx,dy))
        bend = degrees(acos(min(1,max(-1,(radius*radius-a*a-b*b)/(2*a*b)))))
        inner = degrees(acos(min(1,max(-1,(radius*radius+a*a-b*b)/(2*radius*a)))))
        angle = degrees(asin(min(1,max(-1,dz/radius))))-inner
        thigh = _xyz(angle,0,bank_leg)
        shin = _xyz(angle+bend,0,bank_leg)
        foot = _xyz(toe,-sign*7,0)
        out[side+'_leg'] = _angles(_compose(_transpose(waist),thigh))
        out[side+'_shin'] = [bend,0,0]
        out[side+'_foot'] = _angles(_compose(_transpose(shin),foot))
    out['hips'] = [0,turn*.27,bank*.21,shift,sink,-drive]
    out['chest'] = _angles(_compose(_transpose(waist),chest))
    aim = _xyz(gaze,turn*.19,bank*.25)
    out['head'] = _angles(_compose(_transpose(chest),aim))
    return chest


def _secondaries(out, hero, action, t, bones, body):
    moving = action == 'move'
    acting = action not in ('move','idle')
    pulse = _pulse(t,.26,.48,.82) if acting else 0.
    sway = sin(TAU*t)
    flap = sin(TAU*(2*t-.18))
    if hero in ('piglin_brute','zombified_piglin','piglin'):
        for side, s in (('right',-1), ('left',1)):
            out['ear_'+side] = [flap*(9 if moving else 2)+pulse*23, s*(2*sway-8*pulse),
                                s*((6 if moving else 2)*flap-13*pulse)]
    for key in ('ornament_right','ornament_left','standard','cape_root'):
        if key in bones:
            out[key] = [body[0]*.18+(19 if moving else 0)+pulse*17+3*flap,
                        -.15*body[1],3*sway-body[2]*.36]
    if hero == 'drowned':
        for key in bones:
            if not key.startswith(('face_kelp_', 'back_kelp_')):
                continue
            try:
                col, row = [int(n) for n in key.split('_')[-2:]]
            except ValueError:
                continue
            drift = sin(TAU*t-.5*row+.4*col)
            weight = (row+1)*.08
            out[key] = [3*drift,0,0,.45*weight*drift,0,weight*(.55*drift+1.1*moving+1.7*pulse)]


def _armament(out, hero, action, t, bones):
    if hero == 'drowned' and action == 'q':
        # Locked to the hand up to release. It darts clear, vanishes in the spray,
        # then winds back into his palm along the return arc.
        travel = _track(((0,0,1),(.42,0,1),(.52,14,1),(.56,19,.001),
                         (.69,15,.001),(.74,9,.85),(.85,0,1),(1,0,1)), t)
        out['weapon'] = [0,0,0,0,0,-travel[0],travel[1],travel[1],travel[1]]
    if hero != 'piglin':
        return
    volley = (.42, .56, .70) if action=='r' else (.42,) if action in ('attack','q') else ()
    recent = max((s for s in volley if t >= s),default=None)
    last = recent == volley[-1] if volley else False
    flight, draw = 0., 1.
    if recent is not None:
        age = t-recent
        if age < .068:
            flight = 285*age
        elif age < (.29 if last else .10):
            flight = -1
        draw = 1-_ease(0,.032,age)+_ease(.038,.243 if last else .135,age)
    if 'weapon' in bones:
        from weapons import pose as bow_pose
        out.update(bow_pose(hero, draw, flight, bones))
    if 'coin' in bones:
        f = _ease(.24,.35,t)*(1-_ease(.68,.75,t)) if action in ('w','e') else 0.
        s = max(.001,f)
        toss = min(1,max(0,(t-.42)/.33)) if action=='e' and f > 0 else 0.
        out['coin'] = [toss*700,0,0,-3*toss,-1-11*4*toss*(1-toss),-16*toss,s,s,s]


def sample(hero, action, t, bones):
    t = min(1., max(0., t))
    body, grip, free = _STANCE[hero][:3]
    support = 1. if hero == 'piglin' else 0.
    out = {}
    if action in ('move','idle'):
        breath = sin(TAU*t)
        sway = sin(TAU*t*2)
        if action == 'idle':
            body = _add(body,(1.6*breath,.8*sway,-.6*breath,.14*breath,.09*sway,0.,-1.2*breath))
            grip = _add(grip,(0.,.32*breath,.24*sway,2.4*breath,1.3*sway,0.))
            free = _add(free,(.22*sway,-.3*breath,0.))
        else:
            step = cos(TAU*t)
            rush = (1-cos(2*TAU*t-.95))*.5
            body = (body[0]+8+3*sway,body[1]*.5+14*step,body[2]*.65+4*breath,
                    1.02+.96*rush,-.68*breath,.45,body[6]*.46+2*sway)
            if hero == 'piglin':
                grip = _add(grip,(-.65*step,.53*sway,-.76*step,4*sway,7*step,5*breath))
            else:
                grip = _add(grip,(0,.85*sway,-3.9*step,9*step,4*step,-8*step))
                free = (6.7,5.36+.6*sway,1.8+7.05*step)
    else:
        seq = [_k(0,body,grip,free,support), *_KEYS[hero][action], _k(1,body,grip,free,support)]
        values = _track(seq,t)
        body, grip, free, support = values[:7],values[7:13],values[13:16],values[16]
        if hero == 'piglin' and action == 'r':
            recoil = sum(_pulse(t,s,s+.033,s+.121) for s in (.42,.56,.70))
            grip = _add(grip,(0,-1.5*recoil,-1.6*recoil,-10*recoil,2*recoil,1*recoil))
            body = _add(body,(-6*recoil,2*recoil,1*recoil,0,0,-.5*recoil,-4*recoil))
    if (hero,action) in (('zombified_piglin','r'),('wither_skeleton','q')):
        angle, = _track(((0,0),(.27,26),(.34,22),(.42,0),(.52,-104),
                         (.62,-235),(.74,-340),(.82,-360),(1,-360)), t)
        out['root'] = [0,0 if angle <= -360 else angle,0]
    chest = _stance(out,bones,hero,action,t,body)
    blade = _blade(*grip[3:])
    goal = _point(*free)
    anchor = (0,5,0) if hero=='piglin' else (0,0,-3.1)
    position = _point(*grip[:3])
    handle = _apply(blade,anchor)
    if support:
        position = _support(position, handle, chest, bones, support)
    right = _arm(out,bones,'right',chest,position,blade,hero,action,t)
    left = _lerp(goal,_add(right,handle),support)
    _arm(out,bones,'left',chest,left,_xyz(0,0,0) if hero=='piglin' else None,hero,action,t)
    _armament(out,hero,action,t,bones)
    _secondaries(out,hero,action,t,bones,body)
    return {k:list(v) for k,v in out.items() if k in bones}
