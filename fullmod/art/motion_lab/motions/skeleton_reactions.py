"""Secondary states for the Bone Archer. All constraints are in model space."""
from math import sin, pi, sqrt

from compose import quat
from .archery import (ZERO, add, angles, apply, chain, compose, inv, mix,
                      ramp, rot, sub, window, unit, cross, Y)

DURATIONS = {"hit": .60, "death": 1.85, "respawn": 1.90, "recall": 3.80, "taunt": 3.20}


def _turn(a, b, k):
    """Interpolate orientations without wrapping Euler axes."""
    if k <= 0:
        return a
    if k >= 1:
        return b
    q, r = quat(*angles(a)), quat(*angles(b))
    if sum(x*y for x, y in zip(q, r)) < 0:
        r = [-x for x in r]
    v = [x + k*(y-x) for x, y in zip(q, r)]
    n = sqrt(sum(x*x for x in v))
    x, y, z, w = (x/n for x in v)
    return ((1-2*(y*y+z*z), 2*(x*y+w*z), 2*(x*z-w*y)),
            (2*(x*y-w*z), 1-2*(x*x+z*z), 2*(y*z+w*x)),
            (2*(x*z+w*y), 2*(y*z-w*x), 1-2*(x*x+y*y)))


def _world(bones, pose):
    mats = {None: (ZERO, rot())}
    for key, bone in bones.items():
        parent, axes = mats[bone["parent"]]
        delta = pose.get(key, ZERO)
        local = add(bone["offset"], delta[3:6] if len(delta) >= 6 else ZERO)
        direction = compose(rot(*bone["rotation"]), rot(*delta[:3]))
        mats[key] = add(parent, apply(axes, local)), compose(axes, direction)
    return mats


def _place(bones, pose, parent, name, point, rotation):
    origin, axes = parent
    a = compose(inv(rot(*bones[name]["rotation"])), compose(inv(axes), rotation))
    p = sub(apply(inv(axes), sub(point, origin)), bones[name]["offset"])
    pose[name] = [*angles(a), *p, *pose.get(name, [])[6:]]


def _stand(bones, rest, w, pelvis, chest, look, left, bow, right, palm, lift=0):
    """Feet stay at their measured rest contacts. The torso leads the wrists."""
    p = dict(rest)
    initial = _world(bones, rest)
    pelvis_pos = add(initial["hips"][0], add(pelvis, (0, -lift, 0)))
    pelvis_rot = compose(initial["hips"][1], rot(y=(chest[1]-20)*.22*w))
    _place(bones, p, initial["root"], "hips", pelvis_pos, pelvis_rot)
    torso = _turn(initial["chest"][1], rot(*chest), w)
    p["chest"] = angles(compose(inv(pelvis_rot), torso))
    head = _turn(initial["head"][1], rot(*look), w)
    p["head"] = angles(compose(inv(torso), head))
    # Anchor the arm targets to the moving upper chest, not to the ground.
    prev = add(initial["chest"][0], apply(initial["chest"][1], (0, -8, 0)))
    for side, sign, wrist, tip in (("left_", 1, left, bow), ("right_", -1, right, palm)):
        names = [side+k for k in ("leg", "shin", "foot")]
        hip = add(pelvis_pos, apply(pelvis_rot, bones[names[0]]["offset"]))
        pos, foot = initial[names[-1]]
        target = add(pos, (0, -lift, 0))
        leg = [bones[n]["offset"][1] for n in names[1:]]
        chain(p, names, leg, sub(target, hip), (sign*.34, 0, -1), foot, True)
        p[names[0]] = angles(compose(inv(pelvis_rot), rot(*p[names[0]])))

        names = [side+k for k in ("arm", "forearm", "hand")]
        arm = [bones[n]["offset"][1] for n in names[1:]]
        pos, before = initial[names[-1]]
        goal = mix(sub(pos, prev), wrist, w)
        origin = apply(torso, (sign*5, 0, 0))
        pole = (sign*1.1, .84, .64)
        chain(p, names, arm, sub(goal, origin), pole, _turn(before, tip, w))
        p[names[0]] = angles(compose(inv(torso), rot(*p[names[0]])))
        # The relaxed stance may use slightly different elbow poles.
        for n in names:
            p[n] = angles(_turn(rot(*rest.get(n, ZERO)[:3]), rot(*p[n]), min(1, w*1.55)))
    # The free-carry grip follows the forearm, with the bow always transverse.
    across = unit(cross(Y, rot(*p["left_hand"])[2]))
    p["left_hand"] = angles(compose((across, Y, cross(across, Y)), rot(z=-45)))
    return p


def _hit(b, rest, t):
    snap = window(t, 0, .145, .155, .39)
    dip = window(t, .09, .34, .38, .84)
    recover = window(t, .34, .64, .68, 1)
    w = window(t, 0, .175, .44, 1)
    return _stand(b, rest, w, (-.54*snap, .48*snap+1.44*dip, .78*snap-.23*recover),
                  (4-16*snap+14*dip, 19-25*snap+9*recover, -9*snap-6*dip),
                  (-19*snap+14*dip, -16*snap+7*recover, -13*snap),
                  (8.25, 3.4-2*snap+1.15*dip, -5.8+1.3*snap),
                  compose(rot(-60-23*snap, -6), rot(y=14+3*snap)),
                  (-4.2+.55*snap, 4.45-1.55*snap, -6.55), rot(-87, -20, -7))


def _recall(b, rest, t):
    # Raise the bow outside the cheek while the open palm mirrors its lift.
    gather = window(t, .09, .33, .43, .63)
    rise = window(t, .41, .665, .735, .85)
    land = window(t, .775, .859, .875, .997)
    w = window(t, 0, .216, .843, 1)
    lift = rise*(3.3 + .28*sin(t*12*pi))
    foot = (.25*gather, 2.83*gather-.26*rise+2.16*land, .42*gather)
    left = mix((7.2, 2.6, -7.65), (3.4, -6.65, -6.7), rise)
    palm = mix((-4, 4, -5.85), (-3.35, -5.85, -7.55), rise)
    bow = compose(rot(-83-34*rise, 0), rot(y=5-8*rise))
    return _stand(b, rest, w, foot, (7+22*gather-18*rise+14*land, 6, 0),
                  (28*gather-29*rise+14*land, 1, 2*gather),
                  left, bow, palm, rot(-93-38*rise, -23, 0), lift)


def _taunt(b, rest, t):
    # Catch the skull on the palm. Its pivot is at the neck, below its centre.
    w = window(t, 0, .18, .84, 1)
    free = window(t, .20, .34, .68, .83)
    toss = ramp(t, .34, .66)
    apex = 4*toss*(1-toss)
    squat = window(t, .21, .30, .31, .41)+window(t, .58, .675, .68, .8)
    hand = mix((-5.35, -3.8, -2.9), (-10.9, -2.4+1.8*squat, -4.2), free)
    p = _stand(b, rest, w, (.51*free, .86*squat+.16*w, 0),
               (1+6*squat, 4, -6*free), (0, -12, 0), (7.65, 3.55, -5.35),
               compose(rot(-48, -9), rot(y=19)), hand, rot(-94, -5, 0))
    if free:
        m = _world(b, p)
        neck, face = m["head"]
        anchor = add(m["right_hand"][0], (.35, -5.8, -.1))
        c = (0, -3.67, 0)
        spin = rot(-15*free, -12+360*toss, -11*free)
        centre = mix(add(neck, apply(face, c)), anchor, free)
        point = sub(add(centre, (0, -8.4*apex, -1.8*apex)), apply(spin, c))
        _place(b, p, m["chest"], "head", point, spin)
    return p


# Bone landing marks. A tilted arm keeps its pauldron; a dropped bow
# separates from the palm but both strings and limbs stay with the grip.
_LAND = {
    "hips": (0, 2.5, (23, 13, 0), .05),
    "chest": (0, 2.5, (23, 13, 0), .05),
    "body": (0, -7.1, (88, 1, 0), .12),
    "head": (-1.8, -13.1, (12, -19, -13), .19),
    "quiver": (-7.5, 2.0, (83, -8, 0), .16),
    "left_arm": (6.7, -6.1, (86, 14, 0), .08),
    "right_arm": (-6, -7.4, (92, -32, 0), .08),
    "left_forearm": (8, -1, (93, -9, 0), .13),
    "right_forearm": (-9.8, -3, (83, -11, 0), .17),
    "left_leg": (2.25, 4, (90, 30, 0), .01),
    "right_leg": (-2.25, 4, (90, -15, 0), .02),
    "left_shin": (5.45, 9.9, (89, -5, 0), .04),
    "right_shin": (-4.5, 10, (96, 9, 0), .06),
    "left_foot": (5.2, 16.4, (4, -74, 0), .02),
    "right_foot": (-3.4, 16.5, (18, 52, 0), .04),
    "left_hand": (7, 4.7, (53, 14, -8), .11),
    "right_hand": (-12.1, 2.5, (60, -76, -6), .18),
    "weapon": (16, -.9, (0, 9, 90), .03),
}


def _bounds(b, source):
    """Precompute the contact hull in each loose piece's local coordinates."""
    result = {k: [] for k in _LAND}
    for name, bone in b.items():
        if name in ("arrow", "bone_blade", "rain_arrow"):
            continue
        owner = name
        while owner is not None and owner not in result:
            owner = b[owner]["parent"]
        if owner is None:
            continue
        base, m = source[owner]
        pos, direction = source[name]
        offset = apply(inv(m), sub(pos, base))
        local = compose(inv(m), direction)
        for box in bone["boxes"]:
            result[owner].extend(add(offset, apply(local, v)) for v in box["v"])
    return result


def _scatter(b, rest, t, reverse):
    recoil = window(t, 0, .12, .14, .33)
    fall = ramp(t, .10, .36)
    w = ramp(t, 0, .15)
    p = _stand(b, rest, w, (-.78*recoil, .62*recoil+2.88*fall, .79*recoil),
               (5-24*recoil+35*fall, 16-23*recoil+9*fall, -14*recoil-10*fall),
               (-32*recoil+38*fall, -15*recoil, -14*recoil+9*fall),
               (9.1, 1.5-3*recoil, -6.2), compose(rot(-50, -10), rot(y=10)),
               (-7.4, 4.6-5*recoil, -6+2.2*recoil), rot(-62, 5, -14))
    if t <= .36:
        return p
    before = _world(b, p)
    after = before.copy()
    verts = _bounds(b, before)
    for key, (x, z, euler, delay) in _LAND.items():
        start = .36+delay
        u = max(0., min(1., (t-start)/.34))
        slide = ramp(u, 0, 1)
        bounce = min(1., max(0., (t-start-.34)/.105))
        height = (1.95 if key == "head" else .79)*4*bounce*(1-bounce)
        if reverse:
            height = 4*u*(1-u)*3.2
        pos, axes = before[key]
        spin = _turn(axes, rot(*euler), slide)
        v = inv(spin)[1]
        ground = 24. - max((a*v[0]+y*v[1]+c*v[2] for a, y, c in verts[key]), default=0.)
        # Ease into the fall, then let gravity accelerate contact.
        y = min(ground, pos[1]+u*u*(ground-pos[1])-4*u*(1-u)*1.2) - height
        dest = mix(pos, (x, y, z), slide)
        # Slip the string forward off the wrist before the bow spins out.
        arc = 4*u*(1-u)
        if key == "weapon":
            dest = add(dest, (5*arc, 0, -20*arc*(1-u)**2))
        elif key == "left_hand":
            # Scatter wide of the shoulder as the arm rolls onto the floor.
            dest = add(dest, (4*arc, 0, 0))
        after[key] = (dest[0], y, dest[2]), spin
    for name in _LAND:
        _place(b, p, after[b[name]["parent"]], name, *after[name])
    return p


def sample(hero, action, t, bones, rest):
    if t <= 0 and action != "respawn" or t >= 1 and action != "death":
        return dict(rest)
    if action == "hit":
        p = _hit(bones, rest, t)
        gape = 18*window(t, .04, .165, .22, .39)+5*window(t, .34, .43, .45, .54)
    elif action == "recall":
        p = _recall(bones, rest, t)
        gape = 10*window(t, .44, .66, .75, .85)
    elif action == "taunt":
        p = _taunt(bones, rest, t)
        # The loose jaw chatters even after the head has left the spine.
        gape = window(t, .1, .21, .86, .97)*(4+17*sin(9*pi*t)**2)
    elif action in ("death", "respawn"):
        reverse = action == "respawn"
        age = 1-t if reverse else t
        gape = 15*ramp(age, .015, .18) + 10*window(age, .075, .125, .15, .245)
        # Keep the dropped jaw in the ground contact hull.
        return _scatter(bones, dict(rest, jaw=[gape, 0, 0]) if "jaw" in bones else rest, age, reverse)
    else:
        raise ValueError(action)
    if "jaw" in bones:
        p["jaw"] = [gape, 0, 0]
    return p
