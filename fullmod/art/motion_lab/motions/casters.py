"""Performance curves for the six hand-to-hand and ritual casters.

Pose rows are keyed at load, contact and follow-through.  All lengths are in
model pixels.  Feet, sight lines and prop tips have independent constraints.
"""
from math import acos, atan2, cos, degrees, hypot, pi, radians, sin, sqrt, tau


# Centre of mass (sink, side, drive), spine (pitch, yaw, roll), gaze in world
# space. Arms: elevation, outward yaw, lateral spread, elbow bend, prop pitch.
# Elevation -90 is straight ahead. The staff is in the right hand.
def _key(t, weight, gaze, right, left):
    return t, weight + gaze + right + left


_READY = {
    'zombie': _key(0, (1.2, -.3, .1, 21, 10, -7), (3, -7, 8), (-54, 3, 15, 23, 0), (-79, -8, 9, 8, 0)),
    'husk': _key(0, (1.5, .35, -.35, 16, -27, 5), (6, -6, -6), (-64, 0, 15, 31, 0), (1, 8, 20, 57, 0)),
    'evoker': _key(0, (.42, -.15, 0, -3, 15, 2), (-8, -3, 0), (-9, 1, 16, 67, -89), (-15, -26, 17, 64, 0)),
    'witch': _key(0, (.95, .47, .2, 7, 26, 6), (-1, 6, -6), (4, 10, 19, 59, -73), (-21, -21, 6, 92, -91)),
    'enderman': _key(0, (.67, -.33, -.22, 10, -16, 1), (0, 5, 7), (6, -4, 9, 11, 0), (13, 9, 15, 16, 0)),
    'zombie_villager': _key(0, (1.32, .35, .4, 17, -11, 4), (0, 5, -7), (-32, 5, 14, 47, -94), (-13, -28, 9, 83, -80)),
}

# Each cast has its own path. The 0.42 key is retimed to the combat event by
# the director. Other authored times are fractions of the complete gesture.
_LINES = {
'zombie': {
    # Catch with the reaching hand and rake down across the target.
    'attack': (
        _key(.22,(1.8,.7,-.8,13,35,-10),(-5,4,4),(-88,44,17,46,0),(-83,-12,5,14,0)),
        _key(.42,(1.25,-.6,1.25,25,-14,4),(4,-8,-2),(-87,-17,5,5,0),(-42,18,23,24,0)),
        _key(.59,(1.82,-.65,.79,32,-32,12),(9,-9,-7),(-48,-42,4,27,0),(7,21,26,30,0))),
    # Clutch, bite past the wrists, twist free, swallow.
    'q': (
        _key(.19,(1.86,.2,-.74,5,21,5),(-24,16,-14),(-77,29,27,34,0),(-62,39,27,21,0)),
        _key(.32,(1.53,-.2,.25,22,5,1),(-16,4,-7),(-90,2,10,6,0),(-82,0,10,15,0)),
        _key(.42,(2.26,-.3,1.65,44,-5,-6),(26,-6,13),(-64,4,17,24,0),(-59,1,18,33,0)),
        _key(.57,(1.93,-.67,.76,30,-29,-8),(11,-32,18),(-44,6,21,54,0),(-31,6,21,70,0)),
        _key(.71,(1.1,-.44,-.35,8,-16,-7),(-17,-25,16),(-36,16,20,48,0),(-42,9,27,49,0))),
    # Strike the ground then haul the grave claws up.
    'w': (
        _key(.21,(.87,-.35,-.95,8,28,-5),(-9,7,-7),(-142,15,25,28,0),(-86,31,18,13,0)),
        _key(.42,(3.85,-.53,1.05,62,-18,9),(41,-5,5),(-12,2,12,3,0),(-76,15,32,24,0)),
        _key(.51,(3.62,-.7,.7,60,-21,11),(37,-8,4),(-15,-4,14,10,0),(-53,15,41,28,0)),
        _key(.68,(1.06,-.34,-.62,7,4,-7),(4,-3,0),(-54,3,16,83,0),(-36,4,16,70,0))),
    # Compress at the mouth, then burst from the sternum.
    'e': (
        _key(.12,(1.15,.36,.08,22,5,-3),(10,0,5),(-61,33,33,24,0),(-81,31,22,18,0)),
        _key(.29,(2.9,0,.83,43,0,0),(23,3,2),(-45,-23,5,93,0),(-47,-22,6,90,0)),
        _key(.42,(.58,0,-.5,-17,0,0),(-43,1,0),(-30,65,63,14,0),(-30,65,63,14,0)),
        _key(.59,(.81,.1,-.36,-11,-5,0),(-30,-11,-4),(-18,68,74,19,0),(-14,65,71,11,0)),
        _key(.79,(1.69,-.47,.26,27,8,-5),(2,-4,3),(-44,3,21,30,0),(-48,4,23,30,0))),
    'r': (
        _key(.15,(2.6,-.4,-.35,34,10,5),(21,9,4),(-38,8,20,55,0),(-32,16,18,66,0)),
        _key(.30,(.46,.1,-.85,-13,6,-3),(-36,4,-2),(-158,15,15,21,0),(-145,19,16,25,0)),
        _key(.42,(2.6,0,1.84,36,1,0),(10,0,0),(-86,1,16,7,0),(-77,3,15,5,0)),
        _key(.56,(2.96,.25,1.37,44,-2,3),(19,0,3),(-47,-2,23,6,0),(-41,2,19,11,0)),
        _key(.75,(1.93,.13,.5,19,-8,1),(2,-6,4),(-69,20,22,17,0),(-61,16,30,26,0))),
},
'husk': {
    # A left-handed hook from a bladed stance.
    'attack': (
        _key(.21,(2.16,-.48,-.82,25,-44,7),(14,-8,-6),(-58,5,16,27,0),(23,38,39,62,0)),
        _key(.42,(1.34,.81,1.41,16,16,-12),(-3,5,4),(-9,24,29,35,0),(-71,-12,12,26,0)),
        _key(.59,(1.01,.78,.83,11,33,-10),(-7,18,1),(-8,27,20,26,0),(-109,-28,6,32,0))),
    'q': (
        _key(.22,(1.8,.4,-.7,10,18,-12),(3,4,5),(-76,62,21,39,0),(-67,11,24,21,0)),
        _key(.42,(1.79,-.65,1.3,24,-21,7),(4,-9,5),(-82,-15,9,6,0),(-21,9,13,59,0)),
        _key(.61,(2.13,-.58,.8,29,-53,14),(16,-25,3),(-42,-39,4,51,0),(5,17,14,74,0)),
        _key(.74,(1.04,-.18,-.5,4,-27,7),(-6,-10,3),(-21,-24,17,93,0),(-20,-19,9,70,0))),
    'w': (
        _key(.22,(.92,-.4,-.52,7,-18,5),(-2,5,1),(-87,4,16,11,0),(-124,12,22,17,0)),
        _key(.42,(3.82,.77,1.73,59,25,-9),(34,3,-8),(-27,14,35,19,0),(-15,-5,9,6,0)),
        _key(.57,(3.34,.15,1.45,52,8,-2),(27,3,0),(-19,21,37,14,0),(-17,18,29,16,0)),
        _key(.74,(2.36,-.35,.85,35,-21,5),(12,-3,0),(-33,33,27,32,0),(-20,30,41,28,0))),
    'e': (
        _key(.24,(2.33,.52,-.53,24,36,-4),(6,21,-7),(-51,-35,2,74,0),(-57,-21,5,45,0)),
        _key(.42,(1.07,-.6,.38,11,-36,9),(-6,-21,-1),(-79,50,28,13,0),(-64,43,29,18,0)),
        _key(.61,(1.74,-.75,.2,23,-55,13),(3,-31,-5),(-19,68,56,32,0),(-62,-15,22,36,0))),
    'r': (
        _key(.18,(3.24,-.57,.2,46,-15,-7),(29,-6,5),(-23,-15,9,68,0),(-42,-25,6,75,0)),
        _key(.33,(1.74,.37,-.44,6,14,-5),(-5,15,4),(-82,37,26,46,0),(-103,28,32,28,0)),
        _key(.42,(.7,.35,0,-9,26,-11),(-28,14,7),(-109,47,25,26,0),(-143,31,12,20,0)),
        _key(.62,(1.04,-.23,.13,3,-15,3),(-14,-16,0),(-69,65,51,22,0),(-71,64,44,18,0)),
        _key(.78,(1.83,-.63,.48,21,-42,10),(5,-22,-6),(-75,14,13,22,0),(-9,27,23,38,0))),
},
'evoker': {
    'attack': (
        _key(.22,(.9,.35,-.38,-4,35,6),(-7,3,1),(5,13,17,75,-105),(-48,-2,17,48,0)),
        _key(.42,(.87,-.4,.65,7,-19,-3),(0,-6,-2),(-76,-5,4,14,-6),(-25,28,34,19,0)),
        _key(.55,(1.08,-.35,.58,11,-29,-5),(1,-9,-4),(-76,-6,7,13,6),(-12,27,33,12,0))),
    'q': (
        _key(.22,(1.11,.23,-.58,9,21,5),(24,2,3),(-48,4,12,72,-116),(-35,-27,4,86,0)),
        _key(.42,(1.83,-.37,1.1,21,-12,-2),(12,-6,2),(-43,4,7,31,22),(-67,-8,13,13,0)),
        _key(.63,(1.1,-.17,.35,3,-3,1),(-11,1,-3),(-88,2,10,21,-22),(-64,10,26,28,0))),
    'w': (
        _key(.24,(1.4,.11,0,18,4,1),(21,16,-3),(-30,-11,17,61,-74),(-28,-34,12,93,0)),
        _key(.42,(.51,-.16,-.34,-7,-4,1),(-26,-18,-4),(-78,42,24,48,-84),(-103,39,19,42,0)),
        _key(.56,(.43,.22,-.05,-8,8,1),(-22,26,6),(-101,47,27,29,-79),(-117,43,23,18,0)),
        _key(.74,(.77,.36,.46,6,19,-4),(1,8,0),(-54,27,17,28,-32),(-84,0,9,10,0))),
    'e': (
        _key(.23,(.57,0,-.18,-13,8,-4),(-23,8,-4),(-95,44,33,17,-43),(-79,57,46,17,0)),
        _key(.42,(2.09,0,.8,29,0,0),(12,-5,0),(-66,-10,8,30,-79),(-59,-23,5,42,0)),
        _key(.64,(1.53,.3,.21,10,-14,7),(6,-5,-3),(-55,36,18,16,-37),(-72,31,21,24,0))),
    'r': (
        _key(.15,(1.91,-.43,.32,24,-18,-7),(32,9,6),(-15,1,16,52,-80),(-42,-28,13,71,0)),
        _key(.3,(.56,-.13,-.52,-6,-9,-6),(-20,3,0),(-100,16,18,37,-90),(-73,11,17,56,0)),
        _key(.42,(.32,.11,-.46,-15,7,3),(-44,9,0),(-158,13,4,11,-104),(-105,29,14,21,0)),
        _key(.55,(.35,.18,-.55,-12,13,1),(-33,7,1),(-149,12,7,22,-95),(-113,54,19,15,0)),
        _key(.72,(1.91,-.15,.78,21,-18,-4),(11,-5,3),(-60,-3,18,25,8),(-66,-14,7,13,0))),
},
'witch': {
    'attack': (
        _key(.19,(1.26,.66,-.5,4,35,12),(-9,17,-11),(-14,18,26,72,-96),(-4,9,12,79,-73)),
        _key(.42,(.88,-.51,.84,13,-24,-6),(7,-4,3),(-77,-2,14,10,-9),(-15,23,31,43,-78)),
        _key(.57,(1.18,-.44,.66,17,-32,-9),(6,-9,1),(-73,-5,6,17,-23),(3,20,27,61,-67))),
    # Left-handed toss; the vial separates from the grip at release.
    'q': (
        _key(.15,(1.9,-.37,.22,14,-3,-5),(19,-6,2),(-53,5,8,23,-61),(-40,-9,10,87,-104)),
        _key(.29,(1.26,-.55,-.74,-12,-37,-9),(-9,-5,0),(-51,19,24,27,-44),(-141,8,19,74,-105)),
        _key(.42,(1.16,.64,1.42,12,26,11),(-7,0,-7),(-4,30,32,52,-71),(-113,-11,6,6,-41)),
        _key(.59,(2.04,.7,1.43,35,47,16),(9,15,-9),(28,24,29,46,-85),(-56,-35,6,9,0))),
    'w': (
        _key(.24,(1.63,.38,-.12,14,-8,5),(12,-2,-3),(-38,13,22,44,-43),(-31,-14,6,97,-72)),
        _key(.42,(.66,-.26,.18,-4,8,2),(-13,9,5),(-82,19,15,37,-66),(-82,15,16,25,-94)),
        _key(.64,(.81,.42,.38,3,31,8),(-12,21,-4),(-55,31,17,50,-41),(-101,16,12,13,-77))),
    # Tip, shake, inspect the flask. No throwing motion here.
    'e': (
        _key(.15,(1.31,-.2,.15,13,19,-3),(24,-1,-11),(-21,8,19,47,-83),(-35,-17,5,94,-97)),
        _key(.27,(1.13,.1,.24,6,13,-2),(15,-6,9),(-14,14,16,51,-92),(-62,-17,8,74,-128)),
        _key(.42,(1.71,.55,.35,20,30,4),(31,9,-3),(-22,9,17,44,-69),(-15,-17,11,95,-45)),
        _key(.57,(.87,.19,.03,3,25,2),(7,11,-12),(-20,7,18,63,-98),(-60,-17,14,88,-120)),
        _key(.74,(1.14,.11,.1,7,17,4),(12,-7,9),(-11,12,17,57,-90),(-52,-17,10,78,-99))),
    'r': (
        _key(.18,(2.18,.08,.66,21,-7,-6),(22,-4,-3),(-53,8,16,13,20),(-44,-9,10,62,-4)),
        _key(.31,(1.23,-.68,.04,5,-27,-8),(-3,-16,7),(-73,21,18,24,-16),(-76,24,16,15,-74)),
        _key(.42,(.37,-.16,-.69,-16,15,1),(-24,5,-3),(-108,31,14,36,-106),(-112,21,14,31,-113)),
        _key(.62,(.86,.5,-.27,-2,37,9),(-7,19,-8),(-89,38,14,24,-58),(-71,33,18,32,-83)),
        _key(.76,(1.58,.21,.52,20,14,7),(11,8,-8),(-55,10,9,28,10),(-60,-16,4,24,-6))),
},
'enderman': {
    'attack': (
        _key(.27,(1.13,.13,-.7,7,49,-6),(-3,14,15),(23,9,31,43,0),(-34,14,24,58,0)),
        _key(.42,(1.9,-.72,1.87,29,-35,12),(11,-11,-7),(-77,-4,7,6,0),(42,43,35,11,0)),
        _key(.58,(1.35,-.26,.87,17,-53,4),(5,-22,10),(-68,-27,4,13,0),(13,62,38,14,0))),
    'q': (
        _key(.19,(2.77,.88,-.43,41,52,-9),(13,12,7),(48,21,24,96,0),(-59,-11,18,8,0)),
        _key(.314,(1.69,.44,.4,-3,22,-14),(-14,-2,16),(-147,15,22,43,0),(14,16,24,12,0)),
        _key(.42,(2.42,-.76,1.75,53,-29,8),(26,-17,0),(-52,4,10,6,0),(54,21,33,23,0)),
        _key(.61,(2.86,-.66,1.24,44,-52,13),(14,-26,-4),(-19,11,19,42,0),(36,38,45,8,0))),
    'w': (
        _key(.18,(2.84,.3,.35,37,-6,-2),(33,-5,-4),(-25,6,12,7,0),(-24,7,11,9,0)),
        _key(.32,(2.61,0,.55,46,0,0),(37,0,0),(-30,-9,2,15,0),(-30,-9,2,15,0)),
        _key(.42,(1.41,0,-.1,16,0,0),(18,0,0),(-46,-12,2,42,0),(-46,-12,2,42,0)),
        _key(.64,(.53,0,-.69,-9,0,0),(0,0,1),(-52,-9,2,82,0),(-52,-9,2,82,0)),
        _key(.76,(1.3,0,.86,23,0,0),(2,0,0),(-91,-11,1,5,0),(-91,-11,1,5,0))),
    'e': (
        _key(.26,(2.74,.89,-.66,37,43,14),(15,11,-12),(-68,-17,10,35,0),(-59,-24,5,52,0)),
        _key(.42,(.41,-.33,-.04,-13,14,1),(-24,6,0),(37,7,10,7,0),(41,9,10,6,0)),
        _key(.57,(2.27,-.83,1.14,38,-41,-11),(21,-13,13),(-51,24,17,9,0),(46,24,16,13,0)),
        _key(.76,(1.13,-.59,.28,17,-58,-4),(3,-27,13),(-29,34,28,17,0),(18,25,21,21,0))),
    'r': (
        _key(.27,(3.12,0,.47,55,0,0),(32,0,-7),(-18,-23,5,113,0),(-18,-23,5,113,0)),
        _key(.42,(.33,0,-.18,-16,0,0),(-34,0,0),(-95,61,18,17,0),(-95,61,18,17,0)),
        _key(.63,(.42,0,-.29,-7,0,0),(-20,21,7),(-70,66,22,24,0),(-70,66,22,24,0)),
        _key(.8,(1.46,-.35,.52,26,-6,1),(13,-6,-4),(-24,48,28,22,0),(-25,42,35,24,0))),
},
'zombie_villager': {
    'attack': (
        _key(.2,(1.45,.42,-.32,7,12,5),(-4,11,6),(-21,11,16,70,-88),(-37,-5,8,58,-75)),
        _key(.42,(1.66,-.65,.91,22,-25,-9),(12,-7,2),(-73,6,14,16,-7),(-15,17,20,54,-80)),
        _key(.6,(1.23,-.54,.32,13,-32,-11),(7,-13,4),(-59,16,20,27,-28),(-7,25,29,47,-82))),
    'q': (
        _key(.22,(1.72,.26,-.51,12,17,4),(6,8,4),(-111,17,19,26,-100),(-59,-8,8,27,-67)),
        _key(.42,(2.03,-.64,1.43,29,-21,-6),(7,-11,0),(-64,7,14,17,11),(-16,17,12,74,-74)),
        _key(.57,(2.26,-.56,1.37,36,-29,-7),(19,-8,4),(-53,13,15,15,18),(4,2,23,66,-92))),
    'w': (
        _key(.24,(2.01,-.52,-.17,22,-37,-11),(23,-9,-2),(-38,4,5,46,-89),(37,19,18,28,-70)),
        _key(.42,(1.09,.63,1.03,11,23,9),(-11,4,-6),(-21,17,25,45,-84),(-84,-6,7,19,-96)),
        _key(.6,(.94,.45,.76,7,32,11),(-17,17,-7),(-9,9,26,55,-77),(-114,-6,10,18,-132))),
    'e': (
        _key(.24,(2.14,.5,-.35,25,22,7),(16,9,-4),(-9,-8,9,66,-79),(-19,-18,12,82,-80)),
        _key(.42,(1.24,0,1.21,10,0,0),(-6,0,0),(-86,3,13,5,-74),(-86,4,11,7,-68)),
        _key(.6,(1.77,-.2,.29,23,-18,-5),(14,-12,3),(-65,29,16,16,-82),(-69,37,14,14,-73))),
    'r': (
        _key(.18,(1.97,.38,.36,17,18,4),(14,8,-7),(-47,9,13,29,-20),(-49,-13,11,41,-86)),
        _key(.33,(.69,-.22,-.4,-11,4,-5),(-29,-6,1),(-122,13,7,19,-87),(-89,17,16,32,-64)),
        _key(.42,(3.02,-.72,1.03,39,-22,-7),(20,-11,6),(-32,7,9,19,35),(-58,28,34,31,-53)),
        _key(.57,(2.76,-.72,.89,37,-29,-6),(20,-14,4),(-39,13,9,19,30),(-59,23,11,25,-71)),
        _key(.76,(.76,-.22,.07,7,12,4),(-11,9,-3),(-86,29,19,34,-70),(-83,27,18,36,-94))),
},
}


def _smooth(t):
    t = max(0., min(1., t))
    return t*t*(3.-2.*t)


def _pose(hero, action, t):
    ready = _READY[hero][1]
    if action in ('idle','move'):
        return list(ready)
    keys = (_READY[hero], *_LINES[hero][action], (1., ready))
    i = next(i for i in range(1,len(keys)) if t <= keys[i][0])
    ta, a = keys[i-1]
    tb, b = keys[i]
    u = (t-ta)/(tb-ta)
    # Shape-preserving Hermite tangents. A passing wrist should not stop at
    # every key; a turning weapon must never overshoot its extreme.
    def tangent(k, j):
        if not 0 < k < len(keys)-1:
            return 0.
        t0, p = keys[k-1]
        t1, q = keys[k]
        t2, r = keys[k+1]
        l, h = (q[j]-p[j])/(t1-t0), (r[j]-q[j])/(t2-t1)
        return 0. if l*h <= 0 else 2*l*h/(l+h)
    return [x+(y-x)*_smooth(u)+(tb-ta)*u*(1-u)*((1-u)*tangent(i-1,j)-u*tangent(i,j))
            for j,(x,y) in enumerate(zip(a,b))]


# Foot separation, stagger, stride length, clearance, upper body swing.
_STRIDE = {
    'zombie': (.71,.85,6.4,2.1,14),
    'husk': (.9,-1.8,7.6,2.4,26),
    'enderman': (.53,-.73,8.2,1.85,31),
    'evoker': (.42,.95,5.3,1.4,8),
    'witch': (.49,1.13,6.25,2.51,14),
    'zombie_villager': (.76,-.75,5.9,1.71,11),
}


def _leg(out, bones, side, sign, x, y, z, yaw, lift):
    # Solve the thigh and shin analytically in the hip's vertical plane.
    # The body is free to turn around the planted ankle. Only the swing
    # foot gets a positive clearance or toe roll.
    thigh, shin, foot = [side+'_'+s for s in ('leg','shin','foot')]
    a, b = bones[shin]['offset'][1], bones[foot]['offset'][1]
    lx = bones[thigh]['offset'][0]
    sy, cy = sin(radians(yaw)), cos(radians(yaw))
    dx, dz = x*cy-z*sy-lx, x*sy+z*cy
    dy = a+b-y-lift
    r = hypot(dx,dy)
    d = max(abs(a-b)+.001,min(a+b-.001,hypot(r,dz)))
    hip = degrees(atan2(dz,r)-acos((d*d+a*a-b*b)/(2*d*a)))
    bend = degrees(acos((d*d-a*a-b*b)/(2*a*b)))
    roll = -degrees(atan2(dx,dy))
    out[thigh] = [hip,0,roll]
    out[shin] = [bend,0,0]
    out[foot] = [-hip-bend+lift*5, -yaw-sign*6, -roll]


def _body(hero, action, t, bones):
    state = _pose(hero,action,t)
    down, sway, drive, bend, twist, bank, tilt, look, cant = state[:9]
    spread, stagger, stride, clearance, swing = _STRIDE[hero]
    running = action == 'move'
    w = tau*t
    step, bounce = sin(w),sin(2*w)
    if action == 'idle':
        # Offset the shoulders and head by a fraction of the breath cycle.
        down += .17*sin(w)
        sway += .17*sin(w)
        bend += (2.8 if hero in ('zombie','husk') else 1.36)*sin(w)
        twist += 2.8*(1-cos(w))
        tilt += 2.1*sin(w)
        look += 4.5*(1-cos(w))
        if hero == 'enderman':
            look += 17*sin(w)**10*(1 if t < .5 else -1)
            cant += 10*sin(w)**6
    elif running:
        down = 1.23 + .28*bounce + (.29*step if hero == 'zombie' else 0)
        bend += 7+3*bounce
        twist = .4*twist + 11*cos(w)
        sway = -.51*step
        bank = bank*.4 - 4*step
        tilt += 1.75*bounce
        look = 2.5*step
        cant = 1.7*sin(w)
        drive = .12*bounce
    hipturn = -.62*twist if running else .24*twist
    out = {
        'hips':[0,hipturn,0,sway,down,-drive],
        'chest':[bend,twist-hipturn,bank],
        'head':[tilt-bend,look-twist,cant-bank],
    }
    for side, sign, k in [('right',-1,9),('left',1,14)]:
        x = bones[side+'_leg']['offset'][0] + sign*spread - sway
        z = drive-sign*stagger
        lift = 0.
        if running:
            # Half cycle stance passes under the body's centre of mass,
            # followed by a quicker recovery with a bent knee.
            phase = (t+(.5 if sign == 1 else 0))%1
            z = drive+stride*(phase*2-.5 if phase<.5 else .5-_smooth(2*phase-1))
            if phase >= .5:
                lift = clearance*sin(tau*(phase-.5))**2
                if hero == 'zombie' and side == 'left':
                    lift *= .43
        _leg(out,bones,side,sign,x,down,z,hipturn,lift)
        elevation, yaw, roll, elbow, prop = state[k:k+5]
        if running:
            elevation = elevation*.72 - sign*swing*cos(w)
            elbow += 9 + 8*sign*step
            prop += 7*sign*step
            roll += 3*bounce
        elif action == 'idle':
            elevation += 2.1*sin(w) + .85*sign*(1-cos(w))
            elbow += 1.9*(1-cos(w))
            prop += 2.25*sin(w)
        out[side+'_arm'] = [elevation-bend,-sign*yaw,-sign*roll]
        out[side+'_forearm'] = [-elbow,0,0]
        out[side+'_hand'] = [0,0,0]
        if hero in ('witch','evoker','zombie_villager') and (sign==-1 or 'bottle' in bones):
            # Keep the tip of the long rod clear of the casting hand.
            out[side+'_hand'] = [prop-elevation+elbow,-sign*(.55*roll+4),0]
        elif hero in ('husk','zombie','enderman'):
            tension = _smooth((t-.24)/.18)*(1-_smooth((t-.56)/.3)) if action not in ('idle','move') else 0
            out[side+'_hand'] = [8-18*tension,-sign*3,sign*(3+7*tension)]
            if hero=='zombie':
                for n in range(4):
                    out[side+'_finger_'+str(n)] = [(-9-n*2)*(1+2*tension),0,sign*(n-1)*2]
                out[side+'_thumb'] = [12*tension,0,-sign*9*tension]
    return out


def _rotate(v, angles, inverse=False):
    v=list(v)
    for i in ((2,1,0) if inverse else (0,1,2)):
        if not angles[i]:
            continue
        c,s=cos(radians(angles[i])),sin(radians(angles[i]))
        if inverse:
            s=-s
        j,k=(i+1)%3,(i+2)%3
        v[j],v[k]=c*v[j]-s*v[k],s*v[j]+c*v[k]
    return v


def _frame(bones, out, name, pt=None):
    """Convert a local origin to world, or a world point to bone space."""
    chain=[]
    while name:
        node=bones[name]
        pose=out.get(name,(0,0,0))
        offset=node['offset']
        if len(pose)>3:
            offset=[a+b for a,b in zip(offset,pose[3:6])]
        chain.append((pose,node['rotation'],offset))
        name=node['parent']
    if pt is None:
        pt=[0,0,0]
        for rot,rest,offset in chain:
            pt=[a+b for a,b in zip(_rotate(_rotate(pt,rot),rest),offset)]
    else:
        for rot,rest,offset in reversed(chain):
            pt=_rotate(_rotate([a-b for a,b in zip(pt,offset)],rest,True),rot,True)
    return pt


def _prop(hero, action, t, bones, out):
    # A missile continues on a ballistic path, independent of arm recovery.
    if 'bottle' in bones and ((hero=='witch' and action=='q') or (hero=='zombie_villager' and action=='w')):
        if t>.42:
            u=min(1,(t-.42)/.33)
            origin=_frame(bones,_body(hero,action,.42,bones),'bottle')
            end=[origin[0]-2*u,origin[1]+3*u-18*u*(1-u),origin[2]-14*u]
            shift=_frame(bones,out,bones['bottle']['parent'],end)
            shift=[a-b for a,b in zip(shift,bones['bottle']['offset'])]
            size=1-.999*(_smooth((u-.7)/.3)-_smooth((t-.86)/.14))
            if t>.75:
                shift=[v*(1-_smooth((t-.75)/.11)) for v in shift]
            out['bottle']=[168*u*(1-_smooth((t-.75)/.11)),0,0,*shift,size,size,size]
    if 'shadow_brick' in bones:
        size=.001
        target=[0,22,-6]
        if action=='w':
            k=max(.32,min(.76,t))
            grasp=_body(hero,action,k,bones) if k!=t else out
            palms=[_frame(bones,grasp,s+'_hand') for s in ('left','right')]
            target=[(u+v)/2 for u,v in zip(*palms)]
            target[2]-=1.25
            if t>.76:
                u=(t-.76)/.24
                target[2]-=14*u
                target[1]-=7*u*(1-u)
            size+=.999*_smooth((t-.2)/.13)*(1-_smooth((t-.83)/.09))
            present=_smooth(t/.19)*(1-_smooth((t-.92)/.08))
            target=[r+(s-r)*present for r,s in zip((0,22,-6),target)]
        local=_frame(bones,out,bones['shadow_brick']['parent'],target)
        shift=[a-b for a,b in zip(local,bones['shadow_brick']['offset'])]
        out['shadow_brick']=[0,0,0,*shift,size,size,size]


def sample(hero,action,t,bones):
    t=max(0.,min(1.,t))
    out=_body(hero,action,t,bones)
    breath=sin(tau*t)
    moving=action=='move'
    lift=(2.4*breath if action=='idle' else 8*sin(tau*2*t) if moving else
          14*sin((t-.4)*pi*4)*sin(pi*t)**2)
    sway=(1-cos(tau*t)) if action=='idle' else 4*breath
    for side,sign in (('right',-1),('left',1)):
        if hero=='husk':
            for j in (0,1):
                out['ragged_skirt_'+side+'_'+str(j)]=[-.5*lift-11*(moving and max(0,sign*cos(tau*t))),0,sign*sway]
        elif hero in ('evoker','witch','enderman'):
            out['ornament_'+side]=[(5 if moving else 0)+lift*.55,sign*.8*sway,sign*.24*lift]
    if hero=='evoker':
        out['codex']=[lift*.44,0,sway]
    if hero=='witch':
        out['brim']=[lift*.29,sway*.32,sway*.36]
        out['flask']=[lift*.5,sway,-lift*.37]
    if hero=='zombie_villager':
        out['medicine_case']=[lift*.5,sway*.32,sway*.86]
    if hero=='enderman' and action in ('q','e'):
        w=sin(pi*max(0,min(1,(t-(.29 if action=='q' else .31))/.18)))**2
        out['root']=[0,0,0,0,-1.5*w,0,1-.68*w,1+.12*w,1-.56*w]
    _prop(hero,action,t,bones,out)
    return {k:v for k,v in out.items() if k in bones}
