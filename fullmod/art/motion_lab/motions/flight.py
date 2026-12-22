"""Flight studies. Timings are normalized around the release marker at 42 percent.

All pivot offsets and travel are in the rig's native pixels. A positive pitch dips
the nose, and positive roll dips the left wing. No actor position is modified.
"""
from math import acos, atan2, cos, degrees, hypot, pi, radians, sin, tau

_SIDES = (('right', -1), ('left', 1))


def _rise(t, a, b):
    t = max(0., min(1., (t-a)/(b-a)))
    return t*t*(3-2*t)


def _hold(t, a, b, c, d):
    return _rise(t, a, b) * (1-_rise(t, c, d))


def _beats(action, t):
    if action in ('idle', 'move'):
        return 0., 0., 0., 0.
    return (_hold(t, 0, .235, .255, .422),   # preload
            _hold(t, .235, .42, .445, .635),  # release
            _hold(t, .425, .60, .635, .935),  # follow through
            _hold(t, .655, .817, .835, 1))    # damped return


def _pivot(x, y, z, pitch, yaw, roll, dx=0., dy=0., dz=0.):
    """Rotate a mesh around its actual mass, not an exported head-height origin."""
    a, b, c = radians(pitch), radians(yaw), radians(roll)
    u, v = y*cos(a)-z*sin(a), y*sin(a)+z*cos(a)
    w, h = x*cos(b)+v*sin(b), -x*sin(b)+v*cos(b)
    return [pitch, yaw, roll, dx+x-w*cos(c)+u*sin(c),
            dy+y-w*sin(c)-u*cos(c), dz+z-h]


def _bee(action, t, bones):
    pre, hit, through, settle = _beats(action, t)
    run = action == 'move'
    wind = _hold(t, .04, .31, .54, .94) if action not in ('idle', 'move') else 0
    beats = dict(idle=7, move=5, attack=2, q=3, w=4, e=3, r=4)[action]
    f = tau*t
    stroke = beats*f
    # Two pairs of figure-eight wings, uncoupled a fraction of a stroke.
    pitch = 2*sin(f-.4) + 12*run
    yaw, roll = 4*sin(f), 3*sin(f+.5)
    x, y, z = .44*sin(f), -.81*cos(2*f)+.19*sin(stroke-.8), .26*cos(f)
    curl = -8 + 5*sin(2*f-.8) + 11*run
    spread, trail, needle, fan = 0., 28*run, 0., 0.
    face = -pitch*.68
    if action == 'attack':
        # Fire a barb by curling the abdomen under the thorax.
        pitch += 6*pre - 22*hit + 4*through
        curl += 9*pre - 63*hit - 19*through + 5*settle
        needle = hit
        y -= 1.4*pre + 3.9*hit + 1.3*through
        z += .8*pre - 1.6*hit + 1.15*through
        spread += 13*hit
        face += 14*hit
    elif action == 'q':
        # Sweep the stingers in a fan rather than repeating the basic shot.
        yaw += -32*pre + 11*hit + 32*through - 5*settle
        roll += -16*pre + 12*hit + 14*through
        pitch -= 10*pre + 16*hit
        curl -= 32*pre + 55*hit + 27*through
        needle = _hold(t, .27, .404, .52, .68)
        spread = 19*wind
        fan = 16*hit
        face += 15*wind
        x += 1.6*pre - 1.5*through
        y -= 4*wind
    elif action == 'w':
        # Lead with the forehead. Cup both wing pairs over the ally on arrival.
        pitch += 25*pre - 13*hit - 7*through + 4*settle
        roll -= 14*pre - 5*through
        z -= 1.7*pre + 5.6*hit + 2.9*through
        y += -2.7*pre + 1.7*hit - .8*through
        curl += 21*pre - 19*hit
        spread = -17*pre + 27*hit + 17*through
        trail = 31*pre - 13*hit
        fan = 27*hit + 10*through
        face += -12*pre + 19*hit
    elif action == 'e':
        # Tilt down and shake pollen off the hind legs, then rise.
        pitch += -10*pre + 19*hit + 10*through
        face += 8*wind
        curl -= 15*pre - 20*hit
        roll += 8*wind*sin(3*f)
        y += -1.9*pre + .9*hit - 1.1*through
        fan = 35*wind
        spread = 14*hit
        trail = 11*pre - 26*hit + 10*through
    elif action == 'r':
        # Turn tail-first, brace at full extension, withdraw and counter-bank.
        turn = _hold(t, .016, .366, .54, .914)
        yaw += 173*turn + 8*pre + 7*hit - 7*through
        pitch += 13*pre - 8*hit + 11*through
        roll += 24*pre - 26*through + 5*settle
        z += 1.1*pre - 4.3*hit + 3.1*through + 1.2*settle
        y += -2.2*pre + .9*hit - 2.6*through
        curl += 20*pre + 10*hit - 22*through
        needle = 1.55*hit + .32*through
        spread, fan = -19*pre + 24*hit, 12*wind
        face += -14*pre + 5*hit

    p = {'body': _pivot(0, 14.7, 0, pitch, yaw, roll, x, y, z),
         'head': [face+2*cos(f), -2*sin(f)-14*pre+6*through, -.46*roll],
         'royal_crest': [3*sin(f-.37)+9*through, 0, -roll*.12],
         'abdomen': [curl, -5*sin(f-.5)+7*pre-7*through, -roll*.24],
         'stinger_base': [-27*needle if action != 'r' else -3*needle, 0, 0],
         # Extend from the socket, keeping the old barb-tip travel.
         'stinger': [0, 0, 0, 0, 0, 0, 1, 1, 1+(.26+.86/2.921)*needle]}
    for side, s in _SIDES:
        for rear in (False, True):
            phase = stroke - (.63 if rear else 0) + .045*s
            drag = sin(phase-.52)
            amp = (24 if rear else 31) + 4*run + 4*wind
            # Both pairs pivot inside separate faces of the thorax. The
            # source atlas places the rear pair over empty space at Z=2.275.
            key = ('wing_rear_' if rear else 'wing_')+side
            ox, oy, oz = bones[key]['offset']
            x0, y0, z0 = (2.32, 12.55, .34) if rear else (2.40, 12.35, -.68)
            p[key] = [
                (9 if rear else 13)*cos(phase) + 4*sin(2*phase) - .26*pitch,
                s*(10*sin(2*phase+.2)+4*run + (7 if rear else -7)*wind),
                s*(12 + amp*drag + spread*.75) - .29*roll,
                s*x0-ox, y0-oy, z0-oz]
        p['antenna_'+side] = [8*sin(2*f+.3*s)-10*wind, 0, s*(5*cos(f)+4*hit)]
        p['antenna_hook_'+side] = [9*cos(2*f+.3*s), 0, s*6*sin(f)]
        p['mandible_'+side] = [0, s*(5*cos(2*f)+15*hit), 0]
        p['needle_sheath_'+side] = [0, s*(13*needle-5*pre), 0]
        p['barb_guard_'+side] = [0, s*7*needle, s*14*needle]
        p['pollen_bell_'+side] = [9*cos(2*f-.3*s)+fan*sin(4*f), 0, -s*fan*.55]
        for i in range(3):
            key = f'leg_{side}_{i}'
            ox,oy,oz = bones[key]['offset']
            if i < 2:
                ax,ay,az = (s*2.14, 16.69, -1.24 if i == 0 else .35)
            else:
                # This costume hangs its pollen baskets from the fourth
                # abdominal plate. Follow that plate as the queen curls up.
                u,v,w = s*2.80, 2.38, 4.59
                _,_,_,dx,dy,dz = _pivot(u,v,w,*p['abdomen'])
                bx,by,bz = bones['abdomen']['offset']
                ax,ay,az = bx+u-dx, by+v-dy, bz+w-dz
            p[key] = [
                4+i*4+trail+5*sin(2*f-i*.63+s*.18) + (fan*.42 if i == 2 else 0),
                0, -s*(6+3*cos(f+i)+fan*(.6+i*.24)+8*needle), ax-ox, ay-oy, az-oz]
    return p


def _phantom(action, t):
    pre, hit, through, settle = _beats(action, t)
    run = action == 'move'
    f = tau*t
    stroke = (2 if action == 'idle' else 1)*f
    pitch, yaw, roll = 2*sin(stroke-.5)+8*run, 5*sin(f), 5*sin(f-.4)
    x, y, z = .52*sin(f), 1.07*sin(stroke-1.3), .43*cos(stroke)
    stroke_gain, up, tuck, sweep, bite = (14 if run else 21), 0., 0., 0., 0.
    if action == 'attack':
        # Right leading edge makes contact first. The left wing counters the roll.
        pitch += -6*pre + 14*hit - 8*through
        roll += -16*pre + 27*hit + 11*through
        yaw += -15*pre + 12*hit + 19*through
        z += 1.5*pre - 3.2*hit - 2*through
        sweep = 23*hit + 9*through
        up, bite = -16*pre - 9*hit - 5*through, 17*hit
        y -= 2*hit
    elif action == 'q':
        pitch += 16*pre - 21*hit - 8*through
        z += .9*pre - 5*hit - 3*through
        y += .45*pre - 3.5*hit - 2.4*through
        roll += 17*pre - 11*through + 4*settle
        tuck, up = 24*pre + 33*hit, -21*pre + 18*hit
    elif action == 'w':
        pitch += 32*pre + 13*hit - 21*through + 5*settle
        roll -= 14*pre - 8*through
        z -= 1.4*pre + 5*hit + 2*through
        y += -2.6*pre + 1.8*hit - 1.5*through
        up, tuck = -22*pre - 10*hit - 16*through, 25*pre - 12*hit
        bite = 21*hit - 8*through
    elif action == 'e':
        # Hovering star-dust release. Outer wings breathe in alternate waves.
        pitch += -16*pre + 4*hit + 7*through
        yaw += 12*pre - 14*through
        y -= 1.9*pre + 2.4*hit
        up = -28*pre + 16*hit - 9*through
        sweep = 14*pre - 13*through
        tuck = 8*pre - 14*hit
        bite = 19*hit
    elif action == 'r':
        # Move to the start, roll into the chosen line and flatten for the pass.
        x += -4.2*pre + .48*hit + 4*through
        z += 1.9*pre - 4*hit - 4.85*through
        pitch += -9*pre + 9*hit - 9*through
        roll += -34*pre + 4*hit + 25*through
        yaw += 21*pre - 23*hit - 9*through + 8*settle
        y -= 1.9*pre + .9*hit + 1.7*through
        up, tuck = -19*pre - 9*through, 17*pre - 11*hit + 15*through
        sweep = 11*pre - 15*through

    p = {'body': _pivot(0, 16.35, 0, pitch, yaw, roll, x, y, z),
         'head': [-.53*pitch + bite + 2*cos(f), -.57*yaw, -.68*roll]}
    for side, s in _SIDES:
        wave = stroke+s*.09
        flex = sin(wave-.93)-sin(wave)
        p['wing_'+side] = [5*cos(wave), -s*(5*cos(wave)+tuck)+sweep,
                            s*(stroke_gain*sin(wave)-6+up)-.23*roll]
        p['wingtip_'+side] = [3*sin(wave), -s*(.55*tuck+4*cos(wave-.4)),
                               s*(flex*17+.28*up+3)+.12*roll]
        p['falx_'+side] = [12*sin(wave-1.14), s*(7*pre - 24*hit), 0]
        p['pinion_'+side] = [9*sin(wave-1.65), s*(3+19*hit-5*pre), 0]
    for i in range(4):
        a,b,c,_ = _beats(action, t-.052*i*(1-_rise(t, .70, 1.)))
        p['tail_'+str(i)] = [6*sin(stroke-.73*i-.6)+7*a-10*b+6*c,
                             (7+2*i)*sin(f-.7*i)-.13*yaw, -.07*roll]
    return p


def _vex(action, t):
    pre, hit, through, settle = _beats(action,t)
    f = tau*t
    run = action == 'move'
    stroke = (4 if action == 'idle' else 2 if run else 1)*f
    pitch, turn, bank = -10-28*run + 3*cos(f), -9 + 3*sin(f), 4*sin(f-.3)
    lift, surge, side = -.9*cos(f)+.31*sin(stroke), -.25*sin(f), .6*sin(f)
    arm, sweep, twist, elbow, grip = -20., 4., 22., -31., 9.
    guard, off, wing, tuck, knee = -11+36*run, -24., 0., 0., 22*run
    if action == 'attack':
        turn += 39*pre-3*hit-43*through+9*settle
        pitch += 12*pre-13*hit+3*through
        arm += -94*pre-34*hit+9*through
        sweep += 33*pre-8*hit-36*through
        twist += 41*pre-8*hit-10*through
        elbow += -27*pre+27*hit+19*through
        grip += 35*pre+55*hit-14*through
        guard += 33*hit
        surge += 1.3*pre-3.2*hit-1.7*through
        wing += -12*pre+16*hit
    elif action == 'q':
        pitch += 9*pre-36*hit-19*through
        arm += 37*pre-22*hit+7*through
        elbow += -45*pre+25*hit+21*through
        twist -= 18*hit
        turn += 25*pre-4*hit
        grip += 72*hit+51*through
        guard += 53*hit+30*through
        surge += 2.6*pre-7*hit-4*through
        lift -= 2*pre
        tuck, knee = 42*hit+25*through, 30*hit+18*through
    elif action == 'w':
        # Fold the arms across the chest, then open into the phase shift.
        arm -= 30*pre+23*hit
        elbow -= 31*pre
        sweep -= 22*pre
        twist += -30*pre+42*hit+23*through
        guard -= 47*pre+37*hit
        off += 27*pre-46*hit-19*through
        lift -= 3.1*hit+1.2*through
        pitch += 15*hit
        wing, tuck = 28*pre-23*hit, 32*pre-14*hit
    elif action == 'e':
        # Two crossing cuts. The wrist leads the second one on the return.
        back = _hold(t, .57, .705, .722, .935)
        pitch += 7*pre-14*hit+3*back
        turn += 39*pre-13*hit-36*through+39*back
        bank += -13*pre+14*hit-21*back
        arm -= 96*pre+48*hit+88*through-18*back
        twist += 39*pre-25*hit-15*through+31*back
        sweep += 35*pre-8*hit-29*through+11*back
        elbow += 26*hit+14*back
        grip += 63*hit+58*back
        guard -= 48*pre-53*hit+54*back
        wing += 19*hit-9*through+13*back
        surge -= 3*hit+2*through
        lift += -2*pre+1*hit-1.5*through
    elif action == 'r':
        pitch += 12*pre-31*hit-9*through
        turn += 58*pre-10*hit-53*through
        bank += -19*pre+24*hit+9*through-9*settle
        arm += -121*pre-16*hit+37*through
        twist += 22*pre-21*hit+8*through
        elbow += -28*pre+30*hit+22*through
        sweep -= 8*hit+47*through
        grip += 65*hit+12*through
        wing, tuck = -21*pre+16*hit, 43*hit+22*through
        guard += 58*hit+25*through
        side += 3.2*pre-3.1*hit-2*through
        surge += 1.9*pre-7*hit-3*through
        lift -= 3.6*pre+2.1*through
        knee += 19*hit
    p = {'root':[0,0,0,side,lift,surge],
         'hips':[pitch*.52,turn*.25,bank*.62],
         'chest':[pitch*.48,turn*.75,bank*.38],
         'head':[-.77*pitch+5,-.78*turn,-.71*bank],
         'right_arm':[arm+4*sin(f),sweep,twist],
         'right_forearm':[elbow,3*sin(f),-5], 'right_hand':[grip,18-7*hit,-7],
         'left_arm':[guard+5*cos(f),10,off], 'left_forearm':[-23-14*pre,0,6],
         'left_hand':[-11,0,3]}
    for name,s in _SIDES:
        d = stroke + s*.08
        p['wing_'+name] = [6*cos(d),-s*(16+26*sin(d)+tuck),s*(11+11*cos(d)+wing)]
        p['wingtip_'+name] = [4*sin(d),-s*17*sin(d-.84),s*13*cos(d-.84)]
        p[name+'_leg'] = [5+knee+s*(13+7*sin(f))-13*pre, -s*6, -s*(10+5*pre)]
        p[name+'_shin'] = [24+11*cos(f-s*.9)+s*7+18*pre+5*through,0,0]
    return p


def _dragon_feet(p, bones, action, t, pitch, dy, surge, jump):
    """Analytic planar leg IK, including the imported bones' nonzero Z offsets."""
    for side, s in _SIDES:
        for fore in (True, False):
            name = side + ('_front_' if fore else '_hind_')
            upper,knee,ankle = (bones[name+k] for k in ('leg','knee','ankle'))
            _,y,z = upper['offset']
            a = radians(pitch)
            hip_y = 14+dy+(y-14)*cos(a)-(z-3)*sin(a)
            hip_z = 3+surge+(y-14)*sin(a)+(z-3)*cos(a)
            phase = (t+(.5 if s<0 else 0)+(.25 if fore else 0)) % 1.
            # Four independent footfalls. The support phase translates at a
            # constant speed; only the returning paw clears the floor.
            walk = action=='move'
            swing = max(0,(phase-.60)/.40) if walk else 0
            lift = sin(pi*swing)**2
            track = 10*(phase-.3-_rise(swing,0,1)) if walk else 0.
            Y = 31.55-hip_y-3.15*lift
            Z = z-hip_z+track+(-1.65 if fore else 1.85)
            if jump:
                Y -= jump*(5 if fore else 3)
                Z += jump*(5 if fore else 6)
            _,u,v = knee['offset']
            _,l,w = ankle['offset']
            a1,a2 = hypot(u,v),hypot(l,w)
            b = acos(max(-1,min(1,(Y*Y+Z*Z-a1*a1-a2*a2)/(2*a1*a2)))) * (1 if fore else -1)
            alpha = atan2(Z,Y) - atan2(a2*sin(b),a1+a2*cos(b))
            thigh = degrees(alpha-atan2(v,u))-pitch
            bend = degrees(b+atan2(v,u)-atan2(w,l))
            p[name+'leg'] = [thigh-upper['rotation'][0],0,0]
            p[name+'knee'] = [bend-knee['rotation'][0],0,0]
            p[name+'ankle'] = [-(pitch+thigh+bend)-ankle['rotation'][0]+19*lift+13*jump,0,0]
            for i in range(3):
                p[name+'toe_'+str(i)] = [12*lift+13*jump, (i-1)*(5*lift+3*jump),0]


def _dragon(action, t, bones, ground):
    pre, hit, through, settle = _beats(action,t)
    run = action=='move'
    f = tau*t
    beat = (2 if action=='idle' else 1)*f
    breath, reach, open_jaw, rake, jump = 0.,0.,0.,0.,0.
    bank, yaw, surge, side = 0.,0.,0.,0.
    stroke, fold, spring, flare = 0.,0.,0.,0.
    if ground:
        pitch, heave = .65*sin(f), 1.28+.29*cos(f)
        if run:
            pitch, heave = 1.5*sin(2*f),1.65+.36*cos(2*f)
            yaw = 1.1*sin(f)
        elif action in ('attack','q'):
            # Lash the flexible neck sideways. For Q the jaws start wide and
            # scissor shut earlier, while the spine follows the victim down.
            q = action=='q'
            reach = (-12 if q else -8)*pre + (21 if q else 14)*hit + 8*through
            open_jaw = (28 if q else 16)*pre + 9*_hold(t,.16,.29,.36,.44) - 3*hit
            pitch += -2*pre+4*hit
            heave += 1.2*hit
            rake = (23 if q else 9)*(pre-through)
            surge += 1.7*pre-3.2*hit
            flare = .22*hit
        elif action=='w':
            pitch += -2*pre+3.2*hit
            heave += .4*pre+2.4*hit
            reach = -9*pre + 16*hit
            open_jaw = 12*hit
            stroke = -17*pre + 57*hit + 22*through
            flare = .65*pre + 1*hit + .38*through
        elif action=='e':
            jump = _hold(t,.27,.51,.66,.96)
            pitch += 3*pre-8*jump
            heave += 2.5*pre
            reach = 7*pre-8*hit
            stroke = -16*pre+46*hit-8*through
            open_jaw = 13*hit
            flare = _hold(t,.08,.29,.62,.94)
        elif action=='r':
            # The altar roar expands the chest before the neck straightens.
            breath = _hold(t,.04,.28,.59,.87)
            open_jaw = 28*_hold(t,.26,.423,.66,.95)+2*through*sin(5*f)
            reach = 13*pre-25*hit-20*through+5*settle
            pitch += 2.5*pre-2*hit
            heave += 1.1*pre - .28*through
            flare = .65*breath
            stroke = 18*hit + 11*through
    else:
        # Body accelerates on the power stroke. Primaries trail the shoulder
        # and extend on the downstroke, then fold behind the elbow on recovery.
        pitch = 2.55*sin(beat-.62)+5*run
        heave = 2.1*sin(beat-1.14)
        bank, yaw = 3.1*sin(f), 1.8*cos(f)
        side = 1.3*sin(f-.72)
        stroke = (17 if run else 22)*sin(beat)
        fold = 6+4*cos(beat)+4*run
        spring = 10*(sin(beat-.91)-sin(beat))
        if action=='attack':
            pitch += -4*pre+7*hit-3*through
            reach = -13*pre+18*hit+4*through
            open_jaw = 12*pre+19*hit+8*through
            rake = 6*pre-3*through
            surge += 3*pre-5*hit+1*through
            stroke -= 12*pre+6*through
        elif action=='q':
            breath = _hold(t,.015,.26,.47,.67)
            reach = -21*pre+20*hit-6*through
            open_jaw = 10*pre+29*hit+13*through
            pitch += -6*pre+7*hit-2*through
            surge += 3*pre-5*hit+4*through
            stroke += -10*pre+8*hit
            fold += 4*pre-4*hit
        elif action=='w':
            bank += 12*pre-19*hit+8*through
            pitch += -4*pre+6*hit
            surge += 3*pre-12*hit-9*through
            fold += 12*pre-3*hit
            stroke += -20*pre - 9*hit + 7*through
            rake = 10*pre-8*hit
            side += 3*pre-3*through
        elif action=='e':
            # Feet extend before contact. The folded wings brake the descent.
            jump = _hold(t,.22,.409,.55,.88)
            pitch += 16*pre+6*hit-8*through
            heave += -6*pre+4.7*hit+3*through
            stroke += -8*pre-25*hit+20*through
            surge -= 8*hit+4*through
            fold += 12*pre
            reach = 7*pre-5*hit
            open_jaw = 15*hit
        elif action=='r':
            breath = _hold(t,.04,.28,.69,.91)
            # Sweep the head through the designated burn line. Keep the mouth
            # open well after first contact, so the beam has a moving origin.
            open_jaw = 28*_hold(t,.21,.41,.70,.93)+2*sin(4*f)*through
            reach = -14*pre+21*hit+18*through
            rake = 19*pre+12*hit-19*through-8*settle
            bank += -12*pre+13*through
            pitch += -6*pre+8*hit+5*through
            side += -4*pre+5*through
            surge += 4*pre-6*hit-9*through
            heave -= 5*pre+3*through
            stroke -= 11*pre+5*hit

    p = {'body':_pivot(0,14,3,pitch,yaw,bank,side,heave,surge),
         'ribcage':[0,0,0,0,0,0,1+.015*sin(f)+.08*breath,1+.021*sin(f)+.09*breath,1],
         'heart_core':[0,0,0,0,0,0,1+.11*breath,1+.14*breath,1],
         'neck_base':[reach*.55+2.1*sin(f-.58),rake*.34+2.9*sin(f),-bank*.18],
         'neck_upper':[reach*.42+2.3*sin(f-1.1),rake*.35+2*sin(f-.63),-bank*.24],
         'head':[6+.12*reach-.54*pitch+1.5*cos(f),rake*.31+2*sin(f-1.2),-bank*.33],
         'jaw':[open_jaw-3+1.3*sin(2*f),0,0]}
    if ground:
        p['root'] = [0,0,0,0,-10*jump,-2*jump]
        _dragon_feet(p,bones,action,t,pitch,heave,surge,jump)

    for name,s in _SIDES:
        wing = 'wing_'+name
        if ground:
            p[wing] = [1.5*sin(f),s*3*flare,s*(2*sin(f)+stroke),0,0,0,1+.34*flare,1,1]
            p['wing_elbow_'+name] = [0,0,s*(2*sin(f-.6)-.21*stroke)]
            p['wing_wrist_'+name] = [0,0,s*(2*cos(f)-.11*stroke)]
            p['wingtip_'+name] = [0,0,s*(1.9*sin(f-1)-.20*stroke),0,0,0,1+.38*flare,1,1]
            continue
        p[wing] = [3*cos(beat), -s*fold*.3, s*stroke-.17*bank]
        p['wing_elbow_'+name] = [0,-s*fold*.23,s*spring*.46]
        p['wing_wrist_'+name] = [0,-s*fold*.17,s*spring*.59]
        p['wingtip_'+name] = [2*sin(beat-.8),-s*fold*.30,s*(spring*.72-6*cos(beat-.44))]
        for i,kind in enumerate(('front','hind')):
            leg = name+'_'+kind+'_'
            pulse = sin(beat-.68*i+s*.32)
            tuck = 6*pulse + 7*run + 8*pre
            p[leg+'leg'] = [tuck-(56 if not i else 39)*jump,s*1.3*pulse,-s*(4+2*pulse+6*jump)]
            p[leg+'knee'] = [-.87*tuck + (66 if not i else 59)*jump,0,0]
            p[leg+'ankle'] = [5*sin(beat-.9-i)+7*run-21*jump,0,0]
            for j in range(3):
                p[leg+'toe_'+str(j)] = [8+5*sin(beat-.3*j-i)-19*jump,(j-1)*(3+6*jump),0]
    for i in range(6):
        u = t-.04*i*(1-_rise(t,.69,1.))
        a,b,c,_ = _beats(action,u)
        p['tail_'+str(i)] = [(2 if ground else 3.4)*sin(beat-.68*i)+2+2*a-3*b+2*c,
                             (4+i*.88)*sin(f-.56*i)-.16*rake+2*a-2*c, -.08*bank]
    return p


def sample(hero, action, t, bones):
    if hero == 'bee':
        pose = _bee(action,t,bones)
    elif hero == 'phantom':
        pose = _phantom(action,t)
    elif hero == 'vex':
        pose = _vex(action,t)
    elif hero in ('ender_dragon','ender_dragon_grounded'):
        pose = _dragon(action,t,bones,hero.endswith('_grounded'))
    else:
        raise ValueError(hero)
    return {k:v for k,v in pose.items() if k in bones}
