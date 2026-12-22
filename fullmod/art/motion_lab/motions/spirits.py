"""Pose library for the four floating casters. Game-space units, +Y down, -Z ahead."""

from math import cos, sin, tau


def _ease(a, b, t):
    f = min(1., max(0., (t-a)/(b-a)))
    return f*f*(3-2*f)


def _arc(t, start, crest, end):
    return _ease(start, crest, t) * (1-_ease(crest, end, t))


def _hold(t, start, crest, release, end):
    return _ease(start, crest, t) * (1-_ease(release, end, t))


def _rhythm(action, t):
    """Full cycles for locomotion, a short slice of breathing beneath one-shot actions."""
    moving = int(action == 'move')
    casting = action not in ('idle', 'move')
    phase = tau*t if not casting else .6*sin(tau*t)
    return moving, casting, phase


def _wither(action, t, bones):
    move, casting, p = _rhythm(action, t)
    bow = _arc(t, 0, .265, .42) * casting
    strike = _arc(t, .24, .42, .63) * casting
    recoil = _arc(t, .425, .555, .90) * casting
    float_back = _arc(t, .62, .80, 1) * casting
    bite = action == 'attack'
    skull = action == 'q'
    void = action == 'w'
    ward = action == 'e'
    choir = action == 'r'

    # Basic spit flicks the chin, Q loads the neck behind both guards. W's flanking
    # skulls look at the vortex. E brings the bony pauldrons between skull and arrow.
    spit = bite*.58 + skull
    channel = choir * _hold(t, .21, .42, .805, .99)
    hum = channel * sin((t-.42)*tau*6)
    opened = void * _arc(t, .025, .27, .47)
    implosion = void * _arc(t, .27, .42, .73)
    gate = ward * _hold(t, .16, .42, .615, .945)
    armor = ward * bow
    spread = 5.3*channel + .48*hum + 2.75*opened - .6*implosion
    pitch = (1.4*sin(p+.3) + 13*move - 9*bow*spit + 8*strike*spit - 5*recoil*spit
             + 11*implosion - 5*opened - 7*channel + 4*choir*bow + 7*gate)
    yaw = 3.2*sin(p) + (7*bow-4*strike)*bite + 12*opened - 4*implosion
    roll = (2+move*2)*sin(p-.6) + 4*bow*skull - 3*recoil*skull + 2.4*hum
    lift = (1.1+move*.55)*sin(p) + 5*channel + .52*hum - 1.8*bow*choir + 1.5*opened
    pose = {
        'body': [pitch, yaw, roll, .42*sin(p-.2), -2.8-lift + .8*gate,
                 (1.5*bow-2.2*strike+1.1*recoil)*spit + 1.1*implosion - .85*gate],
        'head': [-.74*pitch + 13*bow*spit - 8*strike*spit - 18*channel + 3*hum
                 + 10*implosion + 8*gate, -.74*yaw, -.6*roll,
                 0, -.95*channel - .55*bow*spit, (1.4*bow-2.65*strike+.62*recoil)*spit - 1.1*channel],
        'jaw': [2 + sin(2*p) + spit*(31*strike+9*bow) + 14*opened + 26*channel + 4*hum, 0, 0],
        'tabard_front': [10*move + 4*sin(p-.95) - 8*gate + 7*recoil, 0, 2*sin(p-1.35)],
        'tabard_back': [18*move + 5*sin(p-1.2) + 7*gate + 14*channel, 0, 4*sin(p-1.55)]
    }
    flare = 1 + .045*sin(2*p) + .52*channel + .16*hum + .42*implosion + .30*gate + .16*bow
    pose['star_core'] = [0, 8*sin(p), 13*channel, 0, 0, -.5*gate, flare, flare, flare]

    for side, name in ((-1, 'right'), (1, 'left')):
        # Offset look cycles keep all three faces from reading as one rigid plate.
        glance = sin(p + side*1.25)
        lag = (1 if side == 1 else .68) * (bow - recoil)
        pose['head_'+name] = [
            -.58*pitch + 3.7*glance - 11*channel + 4*hum*side + 9*implosion - 3*gate,
            -.5*yaw + side*(6*glance + 14*channel + 31*implosion - 14*opened + 8*skull*bow + 11*gate),
            -.62*roll + side*(3*sin(p+.25) + 6*opened + 7*channel - 7*gate),
            side*(.62 + spread + .5*glance + .8*skull*bow),
            -.84 + .5*glance - 3.4*channel - .6*hum*side - 1.4*gate - .62*opened,
            .6*move + lag*spit - 1.4*implosion - 1.1*channel + .8*gate]
        pose['jaw_'+name] = [2.5 + 1.9*glance + 7*opened + 12*implosion + 23*channel + 4*side*hum, 0, 0]
        pose['mantle_'+name] = [3*sin(p+.6) - 15*gate, side*(25*gate-9*armor),
                                side*(9*channel - 12*armor - 15*gate + 2.5*glance),
                                side*(1.1*channel+1.45*armor-1.1*gate), -1.1*gate, -4.1*gate]
        pose['chain_'+name] = [6*sin(p-.91)+8*move + (9*recoil - 6*float_back)*spit - 10*gate,
                               5*glance, side*(-4 - 10*channel - 5*opened) - 3*sin(p-.72)]
        pose['pendant_'+name] = [8*sin(p-1.7) + 10*float_back, 6*glance, 3.5*glance]
    for i in range(7):
        lag = t-.026*i
        lash = casting * (_arc(lag, .23, .405, .575) - .74*_arc(lag, .44, .625, .83))
        pose[f'tail_{i}'] = [
            1.8*sin(p-.41*i) + (8-.76*i)*move + 5*channel + 6*lash,
            2.1*sin(p-.55*i), (3.1+.33*i)*sin(p-.55*i-.6) - 3*lash + 1.8*hum]
    return pose


def _blaze(action, t, bones):
    move, casting, p = _rhythm(action, t)
    prep = casting * _arc(t, 0, .29, .425)
    spark = casting * _arc(t, .25, .42, .61)
    coast = casting * _arc(t, .42, .57, .93)
    bolt = action == 'q'
    shot = bolt + .62*(action == 'attack')
    steam = action == 'w'
    forge = action == 'e'
    furnace = action == 'r'
    vent = steam * _arc(t, .265, .425, .85)
    guard = forge * _hold(t, .18, .42, .54, .91)
    shell = furnace * _hold(t, .155, .395, .86, 1)
    # Four pressure releases, timed to 0.50 s intervals after the initial emission.
    fire = 0
    if furnace:
        for i in range(4):
            time = .42 + i*.58*.5/(2.32-.50)
            fire += _arc(t, time-.066, time, time+.090)
    aim = 10*move + 3*sin(p) + shot*(11*spark-5*prep-6*coast) + 8*guard + 10*shell - 6*fire
    lean = (2+3*move)*sin(p-.5) + 6*bolt*(prep-spark) + 3.7*guard
    pedal = .7*sin(p-.2) + 1.3*guard + 3.2*vent - 1.9*steam*prep + 2*shell
    pose = {
        'body': [aim, 3*sin(p), lean, .5*sin(p), -2.5-pedal, shot*(prep-1.55*spark+1.15*coast) + fire],
        'head': [-.91*aim + 5*prep - 7*vent + 9*guard - 6*fire, 4*sin(p+.5) + 13*bolt*prep,
                 -.72*lean, 0, -.4*sin(p-.3)-1.2*shell - .9*vent, -.6*spark],
    }
    surge = 1 + .075*sin(2*p) + .47*prep + .38*guard + .45*shell + .45*fire + .24*spark
    pose['core'] = [0, 12*sin(p), 5*guard, 0, .38*sin(p)-1.6*guard-2.1*shell,
                    -3.2*shot*spark-3.3*guard, surge, surge, surge]
    pose['crown_fire'] = [0, 0, 0, 0, -.36*fire, 0, 1, 1+.085*sin(3*p)+.35*shell+.25*vent, 1]
    spin = (tau*t*(1+move) if not casting else 1.25*prep - 1.55*spark - .64*coast)
    if furnace:
        spin = tau * (2*_ease(.05, .92, t) + .4*prep)
    # The atlas calls this whole helix rod_0_0. Its pivot is at the axis of the
    # furnace, unlike the other eleven independently suspended peripheral rods.
    cone = 1 + .19*vent - .085*prep + .27*shell + .065*fire
    pose['rod_0_0'] = [0, 57.29578*spin, 0, 0, -1.85*vent - 2.6*shell, 0, cone, 1, cone]
    for level in range(3):
        for index in range(4):
            name = f'rod_{level}_{index}'
            if name == 'rod_0_0':
                continue
            x, y, z = bones[name]['offset']
            phase = index*tau/4 + level*1.12
            theta = spin*(1 if level != 1 else -1)
            # The radial tracks splay in a pressure wave from the upper ring down.
            wave = _arc(t-.035*level, .22, .405, .79)*steam
            dilation = 1 + .06*sin(p+phase) - .085*prep + .53*wave + (.34+.13*level)*shell
            xx = (x*cos(theta)+z*sin(theta))*dilation
            zz = (z*cos(theta)-x*sin(theta))*dilation
            dy = .68*sin(p + phase) + .48*sin(2*p-.72*level) - level*.37*move
            dy += (level-1)*(2.6*wave + 1.1*shell) - 1.9*shell - 1.25*fire
            # Pull one bank into a forward casting cage; re-open it on recall.
            if forge:
                xx += (.81*x-xx)*guard
                zz += (-7.4+.42*z-zz)*guard
                dy += (13-y+(level-1)*2.6)*guard
            if shot:
                zz -= shot*spark*(1.3+level*.6)
                xx *= 1-.21*shot*spark
            lean_rod = .85*sin(phase+p) + 21*wave + 17*shell + 8*fire
            pose[name] = [7*sin(2*p+phase) + 12*guard, 10*sin(p+phase),
                          5*sin(p+phase)+lean_rod, xx-x, dy, zz-z]
            if level:
                pose[f'fin_{level}_{index}'] = [0, 8*sin(p+phase), 32*wave + 23*shell + 8*guard]
    return pose


def _breeze(action, t, bones):
    move, casting, p = _rhythm(action, t)
    load = _arc(t, .008, .26, .42) * casting
    snap = _arc(t, .24, .42, .625) * casting
    chase = _arc(t, .42, .57, .84) * casting
    flick = _arc(t, .62, .76, .94) * (action == 'q')
    basic = action == 'attack'
    blade = action == 'q'
    shield = action == 'w'
    dash = action == 'e'
    storm = action == 'r'
    windwall = shield * _hold(t, .25, .42, .65, .94)
    slip = dash * _hold(t, .225, .418, .55, .845)
    cyclone = storm * _hold(t, .27, .42, .69, .966)
    swing = blade + .48*basic
    twist = swing*(34*load-30*snap-19*chase+18*flick) + slip*21 - 17*storm*load
    roll = 4.2*sin(p-.23) + swing*(-8*load+9*snap) - 19*slip + dash*12*chase
    pitch = 15*move + 1.8*sin(2*p) + swing*(10*snap-5*load) + 29*slip - 12*windwall - 8*cyclone
    pose = {
        'body': [pitch, 6*sin(p)+twist, roll, .75*sin(p) - 1.1*slip,
                 -2.65-.87*sin(p)-1.7*windwall-2.9*cyclone+1.65*load,
                 3.3*windwall-4.9*slip-1.6*swing*snap+1.1*load],
        'head': [-.76*pitch - 9*cyclone + 6*load, -twist*.82 + 3*sin(p+.31), -.7*roll, 0,
                 -.18*sin(p-.13)-.85*cyclone, -.65*slip],
        'core': [0, 12*sin(p)-.43*twist, 0, 0, .22*sin(p-.5), -1.05*basic*snap]
    }
    # Hook the returning blade with the other hand. For Windwall the palms
    # start crossed, sweep forward, then open to the sides during the back-hop.
    for side, name in ((-1, 'right'), (1, 'left')):
        lead = side == -1
        reach = (snap + .45*chase)*(.92 if lead else -.16)*swing
        catch = (0 if lead else flick)
        cock = swing*load
        hands = (shield+storm)*load
        pitch_arm = (-22+6*sin(p+side) + 39*move + 56*slip - (82 if basic else 55)*reach
                     + (45 if lead else -33)*cock - 53*catch - 60*hands
                     - 44*shield*snap + 21*shield*chase - 104*cyclone)
        yaw_arm = side*(11+3*sin(p-.6) + 18*hands + 20*windwall - 7*reach + 21*catch - 26*cyclone)
        spread = 22 + 7*sin(p+side*.42) + 12*move + 9*slip + 29*reach
        spread += (16 if lead else -24)*cock - 28*hands + 51*shield*chase - 54*cyclone
        pose['arm_'+name] = [pitch_arm, yaw_arm, -side*spread, side*(.42*slip + 1.3*windwall + .82*cyclone),
                             .44*sin(p+side)-1.5*cyclone, -1.9*reach + .75*slip]
    # Counter-rotating bands taper upwind, trail a dash, and flatten into a
    # pressure disk for the wall. The raised hands pull them skyward in R.
    for i in range(3):
        phase = p - .69*i
        spin = (360*t*(1+move) if not casting else
                61*load - 87*snap - 39*chase + 35*flick)
        if storm or dash:
            spin = 360*_ease(.02, .91, t) + 23*load
        yaw = spin * (-1 if i == 1 else 1) + 7*sin(phase)
        w = 1 + .06*sin(phase) + .31*windwall - .19*slip + .19*i*cyclone - .13*load
        height = 1 - .23*windwall + .22*cyclone + .085*sin(phase-.7)
        pose[f'vortex_{i}'] = [
            3.5*sin(phase) + 7*windwall - 5*cyclone, yaw, 5*cos(phase) + 4*slip,
            (.25+.32*i)*sin(phase-.4) + .83*i*slip,
            .57*sin(phase) + .69*(i-1)*cyclone - .84*i*windwall - .9*i*slip,
            (i+.35)*(.83*move + 1.12*slip) - (1.5-i*.4)*windwall, w, height, w]
    return pose


def _ghast(action, t, bones):
    move, casting, p = _rhythm(action, t)
    bomb = action == 'q'
    zone = action == 'w'
    repel = action == 'e'
    salvo = action == 'r'
    basic = action == 'attack'
    load = casting * _arc(t, 0, .27, .418)
    howl = zone * _hold(t, .20, .42, .57, .89)
    ghost = repel * _arc(t, .285, .42, .82)
    evade = repel * _arc(t, .36, .575, .963)
    brace = salvo * _hold(t, .055, .332, .84, .988)
    # First volley at 350 ms; subsequent shots at 1100 and 1850 ms. The
    # preview retimes post-contact [350,2400] ms to [.42,1] linearly.
    times = [.42 + .58*i*.75/2.05 for i in range(3 if salvo else 1)]
    strength = .53*basic + bomb + .87*salvo
    muzzle = sum(_arc(t, q-.09, q, q+.093) for q in times)*strength
    kick = sum(_arc(t, q, q+.059, q+.151) for q in times)*strength
    inhale = sum(_arc(t, q-.125, q-.041, q+.02) for q in times)*strength
    jaw = min(1, .38*inhale + muzzle + .66*kick + howl + ghost + .20*brace)
    # The giant shell pitches around the base of the face instead of its centre.
    # Move the pivot back under the centre of buoyancy as the top rocks.
    tilt = (1.65*sin(p) + 8.5*move - 7*load*(bomb+basic) + 4*muzzle - 7*kick
            + 7*howl - 8*evade - 5*brace + 4*repel*load)
    bank = (1.7+1.9*move)*sin(p-.84) + 9*evade - 4.2*zone*load + 2.4*howl
    swell = 1 + .012*sin(p+.27) + .045*inhale + .044*howl + .085*ghost - .028*kick
    pose = {
        'body': [tilt, 2.7*sin(p+.61)+7*zone*load-6*evade, bank,
                 .73*sin(p-.56)-.148*bank-2.2*evade,
                 -4.6-1.5*sin(p)+2.3*load-2.1*howl-3.1*evade-2.6*brace,
                 .15*tilt-1.7*muzzle+3.9*kick+4.4*evade-1.65*howl,
                 swell, 1-.28*(swell-1), swell],
        'mouth': [0, 0, 0, 0, -.38*jaw, -.23*jaw, 1+.13*jaw, 1+.25*jaw, 1],
        # Mask slides under the mouth instead of opening through the front plate.
        'mouth_cover': [0, 0, 0, 0, .45*jaw, 0, 1, 1-.965*jaw, 1],
        'chain_left': [6*sin(p-1.27)+10*move-12*kick, 7*sin(p), -5*sin(p-.62)-10*ghost]
    }
    wake = min(1., .92*jaw + .64*howl + .34*load + .33*brace)
    for side, name in ((-1, 'right'), (1, 'left')):
        blink = _arc(t, .54, .587, .652) if not casting else 0
        eye = (.23 + .085*sin(p+side*.29))*(1-blink) + .68*wake
        pose['lid_'+name] = [0, 0, -4*side*wake, 0, -.42*eye, 0, 1, 1-.80*eye, 1]
        pose['gill_'+name] = [0, 0, side*(4 + 2.2*sin(p-.44) + 17*howl + 10*inhale + 14*ghost),
                              side*(.21*inhale+.22*howl), 0, 0]
        pose['tear_'+name] = [2.4*sin(p-.54), 0, 4*side*sin(p-.78), 0,
                             .35*sin(p-.55)+1.5*howl, -.21*howl, 1, 1+.55*howl, 1]
        pose['teardrop_'+name] = [1.85*sin(p-.88), 0, 0, 0, .32*sin(p-1.25), 0]

    # Nine independent, three-link pendulums. Front and rear rows catch the
    # pressure wave at different times and momentum reaches the tips last.
    for i in range(9):
        across, aft = i % 3 - 1, i // 3 - 1
        phase = p - .72*aft + .93*across + .29*sin(i*3.5)
        for j, tag in enumerate(('', '_mid', '_tip')):
            d = t - .029*j - .013*(aft+1)
            whip = sum(_arc(d, q-.019, q+.023, q+.065)-.68*_arc(d, q+.066, q+.10, q+.137)
                       for q in times)*strength * (1-_ease(.92, 1, t))
            billow = repel*_arc(d, .262, .421, .794)
            shelter = zone*_arc(d, .14, .345, .745)
            wave = phase - .68*j
            delay = (1, .76, .61)[j]
            flex = (6 + 2*j)*sin(wave) + (8-3*j)*move
            flex += delay*(8*brace + aft*(7*load + 25*billow - 11*shelter + 5*brace)
                           - 14*evade - 11*whip)
            roll = (4.7+2*j)*cos(wave-.37) - across*delay*(8*load + 19*billow + 9*brace)
            roll += across*delay*(11*shelter - 3*whip) - 6*evade
            pose[f'tentacle_{i}{tag}'] = [flex, 3.7*sin(wave+.81), roll]
        haze = 1+.12*sin(phase-1.1) + .41*ghost + .24*howl
        pose[f'tentacle_{i}_smoke'] = [0, 11*sin(phase), 0, 0, .3*sin(phase), 0, haze, haze, haze]
    return pose


_CASTERS = {'wither': _wither, 'blaze': _blaze, 'breeze': _breeze, 'ghast': _ghast}


def sample(hero, action, t, bones):
    """Return channels that exist on this costume, including optional ornaments."""
    return {k: v for k, v in _CASTERS[hero](action, t, bones).items() if k in bones}
