"""Choreography for the four buoyant casters. Local axes follow the costume meshes."""

from math import atan2, cos, radians, sin, tau


def duration(hero, action):
    if action == 'idle':
        return {'guardian': 3.2, 'elder_guardian': 4.6, 'shulker': 3.6, 'zombie_nautilus': 4.2}[hero]
    if action == 'move':
        return {'guardian': 1.05, 'elder_guardian': 1.75, 'shulker': 1.24, 'zombie_nautilus': 1.42}[hero]
    return {('elder_guardian', 'r'): 3.05, ('zombie_nautilus', 'w'): 2.7}.get((hero, action))


def _ease(t, start, end):
    x = min(1., max(0., (t - start) / (end - start)))
    return x * x * (3 - 2 * x)


def _wave(t, start, peak, end):
    return _ease(t, start, peak) - _ease(t, peak, end)


def _hold(t, start, enter, leave, end):
    return _ease(t, start, enter) - _ease(t, leave, end)


def _buoy(pivot, pitch, yaw, roll, x, y, z):
    """Rotate about the buoyancy centre, not the remote pivot of the source mesh."""
    a, b, c = map(radians, (pitch, yaw, roll))
    px, py, pz = pivot
    ry, rz = py * cos(a) - pz * sin(a), py * sin(a) + pz * cos(a)
    rx, rz = px * cos(b) + rz * sin(b), rz * cos(b) - px * sin(b)
    rx, ry = rx * cos(c) - ry * sin(c), rx * sin(c) + ry * cos(c)
    return [pitch, yaw, roll, x + px - rx, y + py - ry, z + pz - rz]


def _fish(elder, action, t, bones):
    swim = action == 'move'
    resting = action == 'idle'
    cycle = tau * t if resting or swim else 0.
    # The young guardian steers with its tail. The larger fish pivots from the pectoral fins.
    size = 1.62 if elder else 1.
    wave = sin(cycle)
    surge = sin(cycle * 2 - .35)
    pitch = (-1.5 if elder else -3.) + (2.2 * surge if swim else 1.7 * wave)
    yaw = (6 if swim else 2.7) * wave
    roll = (7.5 if swim else 2.2) * sin(cycle - .8)
    x = (.7 if swim else .22) * wave
    y = -2.8 + (.45 * surge if swim else .86 * sin(cycle - .55))
    z = -.62 * surge if swim else .35 * sin(cycle * 2)
    sweep = 15.5 if swim else 7.5
    fin = (16 * sin(2 * cycle - .7) if swim else 9 * sin(cycle - .4))
    spikes = (.77 if swim else 1.) + .055 * wave
    eye_x = .18 * wave
    eye_y = .15 * sin(2 * cycle)
    acuity = 1.
    twist = 0.
    glare = 0.
    crest = 0.
    tail_arc = tail_kick = side = ripple = snap = 0.
    if resting:
        eye_x += .84 * _hold(t, .13, .18, .27, .39) - .6 * _hold(t, .56, .62, .79, .91)
        acuity -= .55 * _wave(t, .69, .72, .76)
    elif not swim:
        gather = _wave(t, 0, .30, .43)
        strike = _wave(t, .29, .42, .61)
        recoil = _wave(t, .41, .54, .87)
        settle = _wave(t, .56, .77, 1.)
        if action == 'attack':
            # Sight down the ray first, then brake the backward recoil with the caudal fin.
            pitch += (7 if elder else 5) * gather - 7 * strike + 2.8 * settle
            yaw += (-6 if elder else 8) * gather + 2 * settle
            roll += (9 if elder else -8) * gather + 3 * recoil
            z += .84 * gather - 1.3 * strike + (1.35 if elder else 1.85) * recoil - .27 * settle
            y -= .56 * gather + .38 * recoil
            acuity += .38 * gather - .56 * strike
            glare = .75 * gather + strike
            spikes += -.22 * gather + .36 * strike
            tail_arc = 10 * gather - 14 * recoil + 4 * settle
            tail_kick = (9 if elder else -11) * gather + 6 * settle
            fin += 14 * strike - 16 * recoil
            crest = gather + .25 * strike
        elif not elder and action == 'q':
            # Four ticks of the tether. An accelerating focus pull closes on the last bind.
            hold = _hold(t, .02, .29, .919, 1.)
            hits = (.42, .586, .751, .917)
            pulse = sum(_wave(t, h - .061, h, h + .082) for h in hits)
            lock = _wave(t, .79, .917, 1.)
            pitch += 3. * hold - 2.1 * pulse
            yaw += 7 * gather
            roll += 12 * gather - 6 * hold + 3.5 * pulse
            z += -1.35 * hold + .78 * pulse + .45 * lock
            y -= 1.2 * hold + .22 * sin(2 * tau * t) * hold
            glare = hold + .35 * pulse
            twist = 19 * hold - 18 * pulse
            acuity += -.28 * hold - .28 * pulse + .33 * lock
            spikes += -.19 * gather + .31 * pulse + .23 * lock
            tail_kick = 15 * hold * sin(2 * tau * t)
            tail_arc = 9 * hold - 7 * pulse
            fin += 15 * pulse + 8 * hold
        elif not elder and action == 'w':
            # Flash forwards before folding fins and driving the body backwards.
            jump = _wave(t, .397, .635, 1.)
            pitch += 14 * gather - 17 * jump + 7 * settle
            roll += -8 * gather + 11 * jump
            y += .9 * gather - 3.55 * jump
            z += -1.85 * gather + 6.6 * jump
            glare = strike + .72 * gather
            acuity += .58 * strike - .61 * recoil
            spikes += -.30 * gather + .55 * strike - .29 * jump
            fin += 27 * gather - 30 * jump + 15 * settle
            tail_arc = 24 * jump - 12 * settle
            tail_kick = -16 * jump
        elif not elder and action == 'e':
            # Mantle compression, twelve spines extended radially, spring-back.
            burst = _wave(t, .33, .44, .83)
            pitch += 9 * gather - 7 * burst
            roll += -24 * gather + 17 * burst - 5 * settle
            y += .81 * gather - 4.22 * burst
            spikes += -.53 * gather + .97 * burst - .18 * settle
            acuity -= .57 * burst
            ripple = .36 * burst
            tail_arc = -15 * gather + 19 * burst
            tail_kick = 12 * gather - 13 * burst
            fin += 32 * burst - 18 * gather
        elif not elder and action == 'r':
            # The side fins bank opposite the optical prism's three refractions.
            beam = _hold(t, .09, .38, .74, .98)
            mirror = _wave(t, .435, .525, .65) - _wave(t, .58, .69, .86) + .5 * _wave(t, .75, .827, .97)
            pitch += -14 * gather + 4 * beam + 3 * mirror
            yaw += -12 * gather + 9 * mirror
            roll += -33 * gather + 17 * beam - 24 * mirror
            x += .72 * mirror
            y -= 3.1 * beam - .42 * recoil
            z += 1.4 * gather - 2.6 * strike + .85 * beam
            acuity += .6 * gather - .49 * beam
            glare = beam + .33 * strike
            eye_x -= 1.14 * mirror
            twist = 47 * gather - 38 * mirror
            spikes += .47 * beam - .3 * gather
            fin += 26 * beam
            side = 17 * mirror
            tail_kick = -18 * mirror + 12 * gather
            tail_arc = -12 * gather + 18 * recoil
        elif elder and action == 'q':
            # Rearward wind-up, forceful beam, then open the fan at the beam's end.
            fan = _wave(t, .43, .626, .95)
            pitch += -13 * gather + 5 * strike - 4 * recoil
            roll += 13 * gather - 5 * recoil
            z += 2 * gather - 1.85 * strike + 1.08 * recoil
            y -= .91 * gather + .83 * fan
            spikes += -.32 * gather + .24 * strike + .4 * fan
            fin += -23 * gather + 36 * fan
            glare = gather + .8 * strike
            acuity += .29 * gather - .7 * strike
            crest = gather + .7 * fan
            tail_arc = -13 * gather + 13 * fan
        elif elder and action == 'w':
            # Drop the eye to the seabed, then raise the four corners of the reef.
            lift = _wave(t, .29, .49, .91)
            pitch += 14 * gather - 11 * lift + 5 * settle
            y += .87 * gather - 3.22 * lift
            z += -.77 * gather + .68 * lift
            eye_y += .44 * gather - .4 * lift
            spikes += -.31 * gather + .34 * lift
            fin += 25 * gather - 32 * lift
            tail_arc = -13 * gather + 19 * lift
            crest = 1.28 * lift
            glare = lift * .65
            snap = strike
        elif elder and action == 'e':
            # Sweep protection to both flanks.
            spread = _hold(t, .27, .45, .66, .99)
            pitch += 6 * gather - 5 * spread
            roll += -9 * gather + 10 * recoil
            yaw += -15 * gather + 14 * recoil
            y -= 1.28 * spread
            fin += -20 * gather + 38 * spread
            side = -16 * gather + 13 * recoil
            spikes += .36 * spread
            acuity += .31 * spread
            eye_x += 1.12 * (gather - recoil)
            crest = .85 * spread
            tail_kick = 11 * gather - 12 * recoil
        elif elder and action == 'r':
            # Rotate around a fixed gaze. The current takes three inward breaths.
            channel = _hold(t, 0, .35, .875, 1.)
            pulse = sum(_wave(t, h - .105, h, h + .114) for h in (.42, .652, .884))
            whirl = tau * (t - .42) / .464
            x += .94 * channel * sin(whirl)
            y -= channel * 2.27 + pulse * 1.05
            z += .63 * channel * cos(whirl) - 1.22 * pulse
            pitch += 7 * channel * sin(whirl) - 6 * pulse
            roll += 24 * channel * cos(whirl)
            yaw += 11 * channel * sin(whirl)
            eye_x -= .93 * channel * sin(whirl)
            eye_y -= .42 * channel * cos(whirl)
            crest = channel - .63 * pulse
            glare = .9 * channel
            spikes += .47 * channel - .65 * pulse
            ripple = .23 * channel
            acuity += .28 * channel - .72 * pulse
            twist = -35 * channel * cos(whirl)
            tail_kick = -16 * channel * sin(whirl - .32)
            tail_arc = 12 * channel - 9 * pulse
            side = 20 * channel * sin(whirl)
            fin += 26 * pulse - 8 * channel

    center = (0, -2.38, 0) if elder else (0, 15.55, -.7)
    pose = {'body': _buoy(center, pitch, yaw, roll, x * size, y * size, z * size)}
    pose['iris'] = [0, 0, twist - roll * .54, eye_x, eye_y, -.24 * glare,
                    max(.24, acuity), .91 + .06 * glare, 1.]
    pose['eye' if elder else 'head'] = [0, 0, 0, 0, 0, -.22 * glare]
    if elder:
        for s, name in ((-1, 'right'), (1, 'left')):
            pose['brow_' + name] = [0, 0, -s * 5.3 * glare, 0, .37 * glare, -.34 * glare]
            pose['fin_' + name] = [6 * wave, -s * 6 * surge, -s * fin + side]
            pose['weed_' + name] = [12 * sin(cycle - 1) + .4 * tail_arc, 0, -.5 * roll + 6 * surge]
        pose['weed_front'] = [11 * wave - .65 * pitch, -.29 * yaw, -1.4 * sin(cycle - .5)]
        for i in range(3):
            pose[f'diadem_{i}'] = [0, 0, (i - 1) * 19 * crest, 0, -(1.5 - .41 * abs(i - 1)) * crest, 0]
    for s, name in ((-1, 'right'), (1, 'left')):
        pose['sail_' + name] = [-.4 * fin, s * (10 * surge - .4 * fin), -s * fin * (.36 if elder else 1) + .56 * side]

    # The elder's tail segments point along local Y; the guardian's along local Z.
    # Arrival of the stroke is delayed at each joint. Fin flex lags the last segment.
    for i in range(4):
        a = cycle - .76 * i
        shake = (sweep * (.86 + i * .13) * sin(a + .68) + tail_kick * (1. - .22 * i))
        arc = 2.7 * sin(a - .44) + tail_arc * (.68 - .16 * i)
        # Both tails are longer than the clearance below the shell. Counter-pitch
        # from the first vertebra to keep the fin clear when the eye recoils.
        if i == 0:
            arc += (0 if elder else 10.) + max(0., -pitch) * .71
        if i < 3:
            pose['tail_' + str(i)] = ([arc + (22 if i == 0 else 0), .1 * shake, -shake] if elder else
                                      [arc, shake, 2 * sin(a)])
        elif elder:
            for s, name in ((-1, 'right'), (1, 'left')):
                pose['tail_fin_' + name] = [s * shake * .78, arc, s * (6 * surge - .32 * fin)]
        else:
            pose['tail_fin'] = [arc, .66 * shake, 6 * sin(a)]
    for i in range(12):
        bone = f'spike_{i:02}'
        if bone not in bones:
            continue
        ox, oy, oz = bones[bone]['offset']
        bearing = atan2(oy - center[1], ox)
        cresting = ripple * sin(bearing - 2 * tau * t) + (.29 * snap if i < 8 else 0.)
        local = max(.38, spikes + cresting)
        pose[bone] = [3 * sin(cycle - oz * .1) * (1 - local), 0, 9 * cresting, 0, 0, 0,
                      1 + .11 * (local - 1), local, 1 + .11 * (local - 1)]
    return pose


def _shulker(action, t):
    # Lid, cup and guards are rigid pieces. Fold the head before the two shells close.
    # Negative 'open_by' retracts the head while the floor of the shell stays level.
    phase = tau * t if action in ('idle', 'move') else 0
    float_up = 2.45 + .72 * sin(phase)
    slide = .32 * sin(phase * 2)
    open_by = 1.08 + .45 * sin(phase - .5)
    pitch = 1.7 * sin(phase - .6)
    turn = 0.
    roll = 2.7 * sin(phase - .2)
    wind = 4.5 * sin(phase)
    swing = 5. + 6. * sin(phase - .4)
    head_yaw = 4 * sin(phase - .7)
    tilt = 0.
    peek = .85
    guards_out = 0.
    if action == 'idle':
        head_yaw += 21 * _wave(t, .12, .29, .49) - 15 * _wave(t, .53, .71, .86)
        open_by -= 2.25 * _wave(t, .77, .84, .96)
        tilt = 3.4 * _wave(t, .22, .41, .58)
    elif action == 'move':
        # Two alternating push-offs using the guards as paddles, letting the lid trail.
        stroke = sin(2 * phase)
        open_by += -.72 + .77 * stroke
        tilt = 6 * sin(2 * phase - .9)
        swing += -21 + 9 * stroke
        pitch += 8 + 4 * stroke
        turn += 6 * sin(phase - .4)
        roll += 8 * sin(phase)
        float_up += .68 * sin(2 * phase - 1.2)
        slide += -.74 * sin(2 * phase - .33)
        wind += 8 * sin(phase - .95)
        head_yaw -= turn * .53
    else:
        ready = _wave(t, 0, .285, .42)
        shoot = _wave(t, .27, .42, .62)
        after = _wave(t, .42, .555, .825)
        ease = _wave(t, .56, .75, 1)
        if action == 'attack':
            open_by += -.85 * ready + 2.1 * shoot - .93 * after
            swing += 17 * shoot - 9 * after
            wind += -7 * ready + 12 * shoot
            pitch += 5 * ready - 8 * after + 3 * ease
            tilt += -6 * shoot
            peek += -.65 * ready + 1.64 * shoot - 1.34 * after
            slide += .5 * ready - .93 * shoot + 1.54 * after
        elif action == 'q':
            # Screw back the lid to load a star, ratchet forward, then settle the cup.
            open_by += -.71 * ready + 3.1 * shoot + .72 * after
            wind += -26 * ready + 51 * shoot + 16 * after - 9 * ease
            turn -= .21 * wind
            head_yaw -= .8 * turn
            roll += -13 * ready + 8 * shoot
            tilt = -9 * shoot + 5 * ease
            peek += 2.05 * shoot - 1.05 * after
            swing += 21 * shoot
            slide += .88 * ready - 2.15 * shoot + 1.32 * after
            float_up += 1.55 * ready + .62 * after
        elif action == 'w':
            # The target rises as the upper shell lifts. The base catches up later.
            lift = _wave(t, .265, .505, .925)
            open_by += -1.85 * ready + 4.1 * shoot + 1.2 * after
            float_up += -.94 * ready + 4.67 * lift
            wind += -13 * ready + 14 * lift
            pitch += 9 * ready - 16 * lift + 5 * ease
            peek += 1.21 * lift
            guards_out += 1.27 * lift
            swing += -17 * ready + 44 * lift
            tilt -= 8 * shoot
        elif action == 'e':
            # Fold in, brace, then throw the lateral plates out to cover the team.
            shield = _hold(t, .255, .46, .63, .96)
            open_by += -1.65 * ready + .38 * shield - .5 * ease
            peek -= 1.41 * shield
            float_up += 1.24 * shield
            swing += -14 * ready + 55 * shield
            guards_out += 2.36 * shield
            roll += -6 * ready + 5 * after
            wind += 7 * ready - 12 * after
        elif action == 'r':
            # Opposed rotations gather mass. Collapse all plates simultaneously.
            mass = _wave(t, 0, .305, .425)
            slam = _hold(t, .32, .42, .535, .76)
            bounce = _wave(t, .52, .68, .99)
            open_by += 4.8 * mass - 3.05 * slam + 1.21 * bounce
            wind += -48 * mass + 7 * bounce
            turn += 17 * mass
            roll += 10 * mass - 6 * bounce
            pitch += -7 * mass + 4 * slam
            peek += .4 * mass - 3.55 * slam
            guards_out += 2.46 * mass - .61 * slam
            swing += 47 * mass - 13 * slam
            float_up += 3.8 * mass - 1.77 * slam + 1.5 * bounce
    aperture = min(1., max(.26, (5.9 + 1.39 * open_by) / 6.4))
    return {
        'body': _buoy((0, 12.5, 0), pitch, turn, roll, 0, -float_up, slide),
        'lid': [tilt, wind, -.28 * roll, 0, -open_by, -.12 * peek],
        'shell': [0, -.45 * wind, 0, 0, .39 * open_by, .12 * peek],
        'head': [-pitch * .63, head_yaw, -.54 * roll, 0, -.3 * open_by, -peek, 1, aperture, 1],
        'guard_left': [tilt, -swing * .38, -swing - .5 * roll, guards_out, 0, -.15 * peek],
        'guard_right': [tilt, swing * .38, swing - .5 * roll, -guards_out, 0, -.15 * peek],
    }



def _nautilus(action, t):
    moving = action == 'move'
    phase = tau * t if moving or action == 'idle' else 0
    wave = sin(phase)
    pitch, yaw, roll = 2.8 * wave, 3 * wave, 3.5 * sin(phase - .7)
    side = .42 * wave
    depth = .54 * sin(phase - .38)
    lift = 2.86 + 1.02 * wave
    hinge = 3.92 * sin(phase - 1.21)
    bank = 13 * sin(2 * phase - .62)
    aim = 0.
    extend = 0.
    flare = 0.
    coil = 0.
    suction = 0.
    if moving:
        # Jet-propelled mantle surges. Slow inhale, quick exhale, coast.
        jet = _wave(t, .14, .35, .81)
        pitch += 7 * wave - 11 * jet
        depth += 1.08 * wave - 1.82 * jet
        lift += .9 * jet
        hinge += 9 * sin(phase - .95)
        bank += 19 * sin(phase - .36)
        extend += -.45 + .84 * jet
        flare -= .43 * jet
        coil += .44 * sin(phase - .7)
    elif action != 'idle':
        prime = _wave(t, 0, .296, .425)
        strike = _wave(t, .271, .42, .618)
        follow = _wave(t, .42, .567, .83)
        settle = _wave(t, .55, .77, 1.)
        if action == 'attack':
            coil += .7 * prime - .42 * strike + .35 * follow
            extend += -.82 * prime + 1.12 * strike - .6 * follow
            flare += -.32 * prime + .57 * strike
            pitch += 6 * prime - 8 * follow
            depth += .6 * prime - .83 * strike + 1.29 * follow
            hinge += -6 * strike + 8 * follow
            bank += 15 * strike - 9 * follow
        elif action == 'q':
            # A pair of inner arms shoots straight. Their tips curl inward on retrieval.
            haul = _wave(t, .47, .693, 1.)
            yaw += -17 * prime + 13 * haul
            roll += -13 * prime + 16 * haul
            pitch += 9 * prime - 4 * strike - 14 * haul
            depth += 1.62 * prime - 2.45 * strike - 1.14 * follow + 2.16 * haul
            lift += 1.86 * haul
            extend += -1.31 * prime + 1.61 * strike + .62 * follow - .77 * haul
            flare += -.33 * prime + .87 * strike
            coil += .93 * prime - .66 * strike + .9 * haul
            bank += 29 * strike - 13 * haul
            hinge += 16 * prime - 7 * strike + 15 * haul
            aim -= yaw * .84
        elif action == 'w':
            # Present the shell as a cradle. Soft, overlapping tendril strokes follow the five heals.
            hold = _hold(t, .05, .36, .895, 1.)
            pulse = sum(_wave(t, h - .06, h, h + .094) for h in (.42, .5375, .655, .7725, .89))
            swell = (t - .42) * tau / .47
            roll += 11 * sin(swell) * hold
            yaw += 7 * cos(swell) * hold
            side += 1.24 * hold * sin(swell)
            pitch += -6 * hold - 4 * pulse
            lift += 2 * hold + .76 * pulse
            bank += 21 * hold - 18 * pulse
            hinge += 11 * hold - 8 * pulse
            extend += .63 * hold
            coil += .73 * hold - .62 * pulse
            flare += .8 * hold + .26 * pulse
        elif action == 'e':
            # Open from the middle outwards into the forced-current cone.
            pitch += 14 * prime - 14 * follow + 4 * settle
            depth += 1.07 * prime - 1.76 * strike + 3.41 * follow - .45 * settle
            lift += 1.45 * follow
            bank += -22 * prime + 37 * strike - 14 * follow
            hinge += 9 * prime - 18 * follow
            coil += 1.35 * prime - .69 * strike + .52 * follow
            flare += -.6 * prime + 1.51 * strike + .87 * follow
            extend += -1.23 * prime + 1.58 * strike - 1.17 * follow
        elif action == 'r':
            suction = _hold(t, .305, .45, .58, .91)
            pitch += -15 * prime + 9 * strike + 5 * suction
            yaw += -28 * prime + 22 * suction
            roll += 16 * prime - 23 * suction + 6 * settle
            side += -2.1 * prime + 1.94 * suction
            lift += 3.16 * prime + 1.73 * suction
            depth += 1.17 * prime - 2.27 * strike + 1.12 * suction
            # The broad face of this spiral is parallel to the sagittal plane.
            hinge += -32 * prime + 33 * suction
            aim += 11 * prime - 9 * suction
            bank += 28 * prime - 29 * suction
            flare += 1.42 * prime - .5 * suction
            extend += .9 * prime + .93 * strike - 1.4 * suction
            coil += -.57 * prime + 1.03 * suction
    pose = {
        'body': _buoy((0, 11.6, 0), pitch, yaw, roll, side, -lift, depth),
        'head': [-.61 * pitch + 4.8 * extend, aim, -.35 * roll, 0, .28 * coil, -extend],
        'spiral': [hinge, -.22 * yaw, -.28 * roll, 0, 0, .2 * extend],
    }
    for sign, name in ((-1, 'right'), (1, 'left')):
        pose['wing_' + name] = [.34 * bank, sign * (.63 * bank + 4 * wave), sign * bank - .58 * roll]
    for i in range(6):
        span = (i - 2.5) / 2.5
        fore = phase + .67 * i
        if action == 'w':
            fore += 2 * tau * _ease(t, .045, .986)
        cast = _wave(t, .29, .42, .67) if action == 'q' and i in (2, 3) else 0.
        # Extend by aligning the middle joints. Leave the outer pairs as counterweights.
        curl = -23 * cast
        drift = 12 if moving else 8
        lag = sin(fore - .88)
        sweep = sin(fore - 1.64)
        # Tendrils point along -Z, +X rotation pitches the tips down.
        pose[f'tentacle_{i}'] = [
            drift * sin(fore) + 14 * coil + curl - 5 * flare,
            -.45 * yaw - 20 * span * flare + 3.6 * lag,
            -9 * span * coil + 12 * suction]
        pose[f'tentacle_{i}_mid'] = [
            (drift + 3) * lag - 27 * coil - .6 * curl,
            -13 * span * flare + 9 * span * suction + 4 * sweep,
            -7 * roll / 12 + 8 * sin(fore - .54)]
        pose[f'tentacle_{i}_tip'] = [
            16 * sweep - 33 * coil - 29 * cast,
            -12 * span * flare + 6 * lag + 14 * span * suction,
            -10 * span * coil + 12 * lag]
    return pose


def sample(hero, action, t, bones):
    if action not in ('idle', 'move') and t in (0, 1):
        action, t = 'idle', 0.
    if action in ('idle', 'move'):
        t %= 1.
    if hero == 'shulker':
        pose = _shulker(action, t)
    elif hero == 'zombie_nautilus':
        pose = _nautilus(action, t)
    else:
        pose = _fish(hero == 'elder_guardian', action, t, bones)
    return {k: v for k, v in pose.items() if k in bones}
