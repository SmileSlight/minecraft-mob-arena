"""Four-legged stance and flight for the triangle-mesh costume.

The shoulder and hock offsets and the ground-facing side of each claw come
directly from the client rig. Coordinates are Y down, negative Z forward.
"""
from base64 import b64decode
from functools import lru_cache
from math import acos, asin, atan2, cos, degrees, hypot, pi, radians, sin, sqrt, tau
from struct import iter_unpack

from motions.flight import _hold, _rise, _SIDES


@lru_cache(maxsize=4)
def _sole(mesh):
    return tuple({(face[j+1], face[j+2])
                  for face in iter_unpack('>15fB', b64decode(mesh))
                  for j in (0, 5, 10)})


def _rotation(x, y=0., z=0.):
    a, b, c = map(radians, (x, y, z))
    sa, ca, sb, cb, sc, cc = sin(a), cos(a), sin(b), cos(b), sin(c), cos(c)
    return ((cc*cb, cc*sb*sa-sc*ca, cc*sb*ca+sc*sa),
            (sc*cb, sc*sb*sa+cc*ca, sc*sb*ca-cc*sa),
            (-sb, cb*sa, cb*ca))


def _relative(parent, child):
    # Invert the parent's rotation for a local ModelPart pose, Z Y X order.
    def entry(i, j):
        return sum(parent[k][i]*child[k][j] for k in range(3))
    return [degrees(atan2(entry(2, 1), entry(2, 2))),
            degrees(asin(max(-1., min(1., -entry(2, 0))))),
            degrees(atan2(entry(1, 0), entry(0, 0)))]


def _step(cid, phase, amp, fore, side):
    if not amp:
        return 0., 0., 0.
    # Walking uses four sequential contacts; a run pushes off diagonally.
    lead = .23 if cid == 'walk' else .05 if cid == 'sprint_prowl' else .12
    t = (phase + (.5 if side < 0 else 0.) + (0. if fore else .5 + lead)) % 1.
    stance = .68 if cid == 'walk' else .5 if cid == 'sprint_prowl' else .60
    s = max(0., (t-stance)/(1.-stance))
    arch = sin(pi*s)**2
    turn = 1 if cid == 'turn_l' else -1 if cid == 'turn_r' else 0
    length = (9. if fore else 7.5)*amp*(1.-.32*turn*side)
    travel = length*(t - stance*.5 - _rise(s, 0., 1.))
    # Toe peels off last on push and then lifts clear of the next contact.
    return travel, arch*amp*(1.55 if fore else 1.13), 8.*arch*sin(2*pi*s)


def _plant(leg, bones, body, matrix, fore, sign, cid, u, jump, fall, step, approach=False):
    hip = bones[leg+'leg']['offset']
    dx, dy, dz = bones[leg+'knee']['offset']
    ex, ey, ez = bones[leg+'ankle']['offset']
    hx, hy, hz = (body[i+3] + sum(matrix[i][k]*hip[k] for k in range(3))
                  for i in range(3))
    travel, lift, curl = step
    if cid == 'taunt' and fore:
        stamp = _hold(u, .03, .16, .19, .26) * (1. if sign > 0 else .35)
        lift += 2.35*stamp
        travel -= 1.5*stamp
    if not fore and cid in ('attack', 'q', 'crit_rend', 'passive_followup'):
        # Replant the rear claws under the lunge, a beat apart.
        step_t = _hold(u+.018*sign, .23, .42, .44, .70)
        travel -= 2.45*step_t
        lift += .50*sin(pi*step_t)**2
    # Jump altitude comes from the root. Pull up the forelegs first.
    lift += (2.1 if fore else .9)*jump
    travel += (-2.7 if fore else 2.4)*jump
    curl -= (6. if fore else 3.)*jump
    # Allow the feet to pivot with a sweeping tail-strike or turn. During
    # lunges the torso is free to travel over the stationary support polygon.
    yaw = body[1]
    angle = radians(yaw)
    foot = angle * (.66 if cid == 'attack2' else 1. if cid.startswith('turn_') else 0.)
    fx = hip[0] + dx + ex + sign*((.15 if fore else .9) + .45*lift + 3.*fall)
    fz = hip[2] + dz + ez + travel + 8.
    x = fx*cos(foot) + fz*sin(foot) - hx
    z = fz*cos(foot) - fx*sin(foot) - 8. - hz
    x, z = x*cos(angle)-z*sin(angle), z*cos(angle)+x*sin(angle)
    sole = _sole(bones[leg+'ankle']['triangles'])
    ca, sa = cos(radians(curl)), sin(radians(curl))
    y = -hy - max(v*ca-w*sa for v, w in sole) - .035 - lift

    # Solve the two YZ bone offsets in an outward-tilted plane. The short
    # hind hock cannot bend as far as the elbow; lower into a broader stance
    # as the dragon crouches. Shorten the reach smoothly near extension.
    a, b, lateral = hypot(dy, dz), hypot(ey, ez), dx+ex
    envelope = a*a + b*b + lateral*lateral
    inner = envelope + 2*a*b*cos(radians(107. if fore else 77.))
    outer = envelope + 2*a*b*cos(radians(13.))
    # During an airborne approach, solve toward a reachable plane until the
    # real ground is in reach. Keep the knee flexed and the paw under its hip.
    if approach:
        ready = 13.9 if fore else 11.65
        reach = max(0., y-ready)
        if reach:
            y = ready + reach/(1.+reach)
    x = sign*max(sign*x, sqrt(max(0., inner-y*y-z*z)))
    x = sign*min(abs(x), sqrt(max(0., outer-y*y-1.)))
    limit = sqrt(max(.01, outer-y*y-x*x))
    edge = .89 if cid in ('idle', 'inspect', 'ready', 'recall', 'r_altar_loop', 'taunt') else .75
    if abs(z) > edge*limit:
        excess = abs(z) - edge*limit
        z = (1 if z >= 0. else -1)*(edge*limit + excess/(1.+excess/((1.-edge)*limit)))
    bend = -acos(max(-1., min(1., (x*x+y*y+z*z-envelope)/(2*a*b))))
    planar = sqrt(max(0., x*x+y*y-lateral*lateral))
    roll = degrees(atan2(y, x)-atan2(planar, lateral))
    alpha = atan2(z, planar) - atan2(b*sin(bend), a+b*cos(bend))
    upper = degrees(alpha-atan2(dz, dy))
    knee = degrees(bend + atan2(dz, dy) - atan2(ez, ey))
    # Rotate the plane about world Y, then cancel the body lean at the hip
    # and the remaining incline at the ankle to plant the full sole.
    aligned = tuple((cos(angle)*i-sin(angle)*k, j, sin(angle)*i+cos(angle)*k)
                    for i, j, k in zip(*matrix))
    shoulder = _relative(tuple(zip(*aligned)), _rotation(upper, 0., roll))
    ankle = _relative(_rotation(upper+knee, 0., roll),
                      _rotation(curl, degrees(foot)-yaw))
    return shoulder, [knee, 0., 0.], ankle


def _fly(cid, u, fore, sign, beat, bank, jump, fall):
    phase = beat - (.30 if fore else .95) + .10*sign
    # Follow each wingbeat through shoulder, hock and finally the claws.
    stream = {'glide_slow': .25, 'move': .57, 'sprint_dive': 1.}.get(cid, 0.)
    if cid == 'w':
        stream = _hold(u, .14, .36, .61, .89)
    brace = _hold(u, .10, .26, .32, .55) if cid in ('attack', 'attack2', 'crit_plasma', 'q', 'r') else 0.
    shock = _hold(u, 0., .20, .25, .70) if cid == 'hurt' else 0.
    swing = (1.-.55*stream)*(1.-fall)
    upper = (-16. if fore else 22.) + 6.*swing*sin(phase)
    knee = (21. if fore else -13.) + 8.*swing*sin(phase-.55)
    claw = (-9. if fore else 10.) + 6.*swing*sin(phase-1.)
    upper += (-10. if fore else 17.)*stream + (-8. if fore else 5.)*(brace+shock)
    knee += (17. if fore else -8.)*stream + (12. if fore else -8.)*(brace+shock)
    # Flare all four sets of talons forward on the aerial landing strike.
    upper -= (19. if fore else 36.)*jump
    knee += (-11. if fore else 18.)*jump
    claw -= 13.*jump
    spread = -sign*(3.5 + 1.8*swing*sin(phase-.2) + 10.*jump) - .14*bank
    return ([upper*(1.-fall)+17.*fall, sign*2.*swing*sin(phase), spread-sign*14.*fall],
            [knee*(1.-fall)-24.*fall, 0., 0.],
            [claw*(1.-fall)+17.*fall, 0., sign*3.*swing*sin(phase-.8)])


def apply(p, bones, cid, u, ground, walk_amp, walk_u, jump, fall_d, beat, landing=0.):
    """Replace the old block rig's four limb tracks in place."""
    body = p['body']
    matrix = _rotation(*body[:3])
    if not ground and cid not in ('idle', 'ready', 'move', 'glide_slow', 'sprint_dive', 'bank_l', 'bank_r', 'r_sweep_hold'):
        # One-shot tracks in the shared sampler have no wingbeat clock.
        beat = tau*u
    for side, sign in _SIDES:
        for kind in ('front', 'hind'):
            fore = kind == 'front'
            leg = f'{side}_{kind}_'
            if ground:
                step = _step(cid, walk_u, walk_amp, fore, sign)
                tracks = _plant(leg, bones, body, matrix, fore, sign, cid, u, jump, fall_d, step)
            else:
                tracks = _fly(cid, u, fore, sign, beat, body[2], jump, fall_d)
                if landing > 0.:
                    # Air E extends the claws during the dive. Its jump value
                    # must not raise the paws again on the contact frame.
                    contact = _plant(leg, bones, body, matrix, fore, sign, cid, u,
                                     0., fall_d, (0., 3.*landing*(1.-landing), 0.), approach=True)
                    tracks = [[x + (y-x)*(1.-(1.-landing)**2) for x, y in zip(flight, rest)]
                              for flight, rest in zip(tracks, contact)]
            p[leg+'leg'], p[leg+'knee'], p[leg+'ankle'] = tracks
