"""Skeleton archer: alternating foot plants in a character-relative preview.

Body space uses model pixels (+Y down, -Z forward). During support, feet move
linearly against the treadmill. The returning heel keeps its velocity at both
ends so switching support never visibly clips the stride.
"""
from math import cos, sin, tau

from motions.archery import (add, angles, apply, chain, compose, inv, unit, cross,
                             rot, sub, window)
from weapons import pose as weapon_pose

DURATIONS = dict(walk=1.10, move=.725, sprint=.575, strafe_left=.80, strafe_right=.80)

# Fraction of stride spent planted, half-length of a footprint trail, heel
# height, torso pitch, pelvic turn, chest swing and lateral weight transfer.
_PROFILES = {
    "walk":   (.61,  3.2,  1.75,  6.0,  9.,  8., .83),
    "move":   (.39,  3.6,  3.5, 15.0, 14., 13., .49),
    "sprint": (.315, 3.65, 3.78, 23.0, 19., 19., .32),
    "side":   (.46,  1.90, 2.75, 11.0,  6.,  6., .58),
}


def _swing(u):
    return u*u*u*(10 + u*(6*u-15))


def _step(kind, phase, contact, radius, lift):
    # Swing early with the toe down, unwind the heel before the lead foot
    # touches down. Lateral steps keep a flatter foot ready to change heading.
    u = max(0., (phase-contact)/(1-contact))
    travel = radius * (2*(phase-_swing(u))/contact - 1)
    early = window(u, 0, .34, .345, .75)
    late = window(u, .43, .76, .73, 1.)
    if kind == 'side':
        pitch = 12*early - 5*late
        height = lift * sin(.5*tau*u)**2
    else:
        spring = {'walk':.43, 'move':.87, 'sprint':1.}[kind]
        pitch = spring*(68*early-15*late)
        height = lift*(early+.62*late)
    return travel, height, pitch, u


def _legs(result, bones, hips, pelvis, kind, direction, t, contact, radius, lift):
    for side, sign in (('left',1),('right',-1)):
        leg, shin, foot = (side+s for s in ('_leg','_shin','_foot'))
        joint = bones[leg]['offset']
        spans = bones[shin]['offset'][1], bones[foot]['offset'][1]
        phase = (t if sign == 1 else t+.5) % 1.
        d, height, pitch, u = _step(kind, phase, contact, radius, lift)
        if direction:
            # One boot leads; the rear boot recovers close to the body.
            # A little fore/aft stagger preserves space for the greaves.
            x = sign*4.39 - direction*d
            z = -sign*1.18 - .77*sin(.5*tau*u)**2
            yaw = -sign*13 - direction*10
            pole = (.39*sign+.22*direction,0,-1.)
        else:
            x = joint[0]+sign*(.11+.45*sin(.5*tau*u)**2)
            z = d
            yaw = -sign*(8 if kind=='walk' else 5)
            pole = (sign*.20,0,-1.)
        toe = rot(pitch,yaw)
        # Keep the rotating toe above the floor, including the first part
        # of the swing while the ankle is still close to support height.
        sole = max(apply(toe,v)[1] for b in bones[foot]['boxes'] for v in b['v'])
        ankle = x, 12-sole-height, z
        reach = sub(ankle,add(apply(hips,joint),pelvis))
        chain(result,(leg,shin,foot),spans,reach,pole,toe,True)
        result[leg] = angles(compose(inv(hips),rot(*result[leg])))


def _arms(result, bones, chest, kind, phase, bounce, direction):
    # A relaxed bent elbow carries the bow. Its arc lags behind the torso;
    # the unburdened right arm counterbalances the forward leg more freely.
    brisk = {'walk':.42,'move':.86,'sprint':1.18,'side':.54}[kind]
    for side,sign in (('left', 1), ('right',-1)):
        upper, fore, hand = (side+s for s in ('_arm','_forearm','_hand'))
        spans = bones[fore]['offset'][1],bones[hand]['offset'][1]
        a = -sign*cos(phase-.23)
        grip = sign==1
        if direction:
            if grip:
                goal = (4.22-.57*direction+.56*a, 3.20+.41*bounce, -5.78-1.08*a)
            else:
                # Keep the free hand outside the ribs on both lateral steps.
                goal = (-.90+.72*a, 3.15-.59*bounce, -5.66-.92*a)
        elif grip:
            goal = (2.89+.88*brisk, 6.3-2.43*brisk-1.33*brisk*a+.24*bounce,
                    -3.16-3.08*brisk*a)
        else:
            goal = (-1.34+(.86+.77*brisk)*a,
                    7.42-3.87*brisk-3.26*brisk*a+.21*bounce,
                    -2.86-4.72*brisk*a)
        pole = (sign*.73,1.,1.12)
        if grip:
            # Keep the tips to the outside of the knee even when sidestepping.
            angle = -53-13*brisk*a-4*bounce
            if direction:
                angle = -76 - 4*a
            tip = rot(angle, 7+3*sin(phase-.6), -6+3*a-19*(direction<0))
        else:
            tip = None
        chain(result,(upper,fore,hand),spans,goal,pole,tip)
        elbow = rot(*result[upper])
        if grip:
            # Keep the limb perpendicular to the forearm. Turn the string
            # outward around the bow's long axis to clear the wrist and head.
            wrist = compose(elbow,rot(*result[fore]))
            axis = wrist[1]
            across = unit(cross(axis,tip[2]))
            tip = compose((across,axis,cross(across,axis)),rot(z=45))
            result[hand] = angles(compose(inv(wrist),tip))
        result[upper] = angles(compose(inv(chest),elbow))


def sample(hero, action, t, bones):
    direction = {'strafe_left':1,'strafe_right':-1}.get(action,0)
    kind = 'side' if direction else action
    contact, radius, lift, angle, hip_arc, chest_arc, weight = _PROFILES[kind]
    t %= 1.
    p = tau*(t - .5*contact + .25)    # left foot contacting near zero
    bounce = -cos(2*p)
    # Hips drop as a foot accepts weight. Vertical spring is strongest in
    # full flight, with the shoulders arriving a fraction of a beat later.
    down = {'walk':1.05-.34*bounce, 'move':1.52+.61*bounce,
            'sprint':1.51+.81*bounce, 'side':2.34+.48*bounce}[kind]
    pelvis = (weight*sin(p), down, .18*sin(2*p))
    hips = rot(0,hip_arc*cos(p)-direction*12,-2.3*sin(p))
    yaw = 4 - chest_arc*cos(p-.17)
    if direction:
        yaw += 16-direction*7
    pitch = angle + 1.75*sin(2*p-.4)
    roll = 3.13*sin(p-.22) + direction*5.2
    chest = rot(pitch,yaw,roll)
    gaze = rot(2+1.15*sin(2*p-.91),-direction*5+1.73*sin(p-.9),roll*.24)
    result = {
        'hips': [*angles(hips),*pelvis],
        'chest': angles(compose(inv(hips),chest)),
        'head': angles(compose(inv(chest),gaze)),
        'quiver': [2.25*sin(2*p-1.3), 1.2*cos(p), -2.54*sin(p-.75)],
    }
    _legs(result,bones,hips,pelvis,kind,direction,t,contact,radius,lift)
    _arms(result,bones,chest,kind,p,bounce,direction)
    result.update(weapon_pose(hero,0.,-1,bones))
    return result
