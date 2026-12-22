"""Indexed four-cell repeater. The drum rotates around local +Y (bore axis).

Cell one starts under the rail. Every shot consumes the cartridge aligned with
the nock, then the escapement advances to the next cell. The dark flutes and
their brass rims remain visible even when a cartridge has been spent.
"""
from motions.archery import apply, ramp, rot
from motions.pillager_kit import phase
from weapons import _bone, _block, _taper

RADIUS = .76
AXIS = (0, 1.48, -3.722 - RADIUS)

# A split head on one shaft. Both side darts have their own socket pivot,
# so each leaves the rail with exactly the transform it had while nocked.
DARTS = ((-1, 'bolt_right'), (1, 'bolt_left'))
SOCKET = (1.26, 11.65, -.24)


def equip_darts(b):
    for sign, name in DARTS:
        dart = _bone(b, name)
        # Straight shank and swept stabilisers. The inner vane seats against
        # the long bolt; after separation each dart retains its own tail.
        _taper(dart, '#59342b', (0, -2.28, 0), (0, 1.03, 0), .24, .43)
        _taper(dart, '#f0b251', (-1.10*sign, -2.14, .19), (0, -.35, -.04), .26, .29)
        _taper(dart, '#95462e', (.52*sign, -2.14, .06), (0, -.43, 0), .19, .24)
        _block(dart, '#edb466', 0, -2.11, 0, .34, .27, .34)
        _block(dart, '#f0b251', 0, -.24, 0, .55, .39, .55)
        _block(dart, '#ffdc94', 0, .89, 0, .61, .27, .61)
        # Three distinct, staggered points. The centre blade leads the pair.
        _taper(dart, '#536078', (0, 1.02, 0), (0, 1.83, 0), .44, .94)
        _taper(dart, '#e75032', (0, 1.82, 0), (.10*sign, 3.19, 0), .94, .035)
        _taper(dart, '#ffbb6c', (0, 1.84, -.455), (.10*sign, 3.19, 0), .15, .025)


def socket(sign):
    return (sign*SOCKET[0], SOCKET[1], SOCKET[2])


def equip(b):
    # Remove the fixed painted cartridges and their oversized top cover.
    del b['weapon']['boxes'][36:62]
    drum = _bone(b, 'drum', 'weapon', AXIS)
    _block(drum, '#382e38', 0, 0, 0, .87, 2.82, .87)
    _block(drum, '#ba7941', 0, -1.46, 0, .64, .15, .64)
    _block(drum, '#f5ca84', 0, -1.57, 0, .29, .09, .29)
    for i in range(4):
        basis = rot(y=-90*i)
        # A scalloped reel with open windows. Each empty slot exposes a
        # recessed black channel and an unlit primer on its rear face.
        cell = []
        _block(cell, '#191721', 0, 0, .57, .83, 2.57, .39)
        for sign in (-1, 1):
            _block(cell, '#58424a', sign*.39, 0, .83, .1, 2.46, .49)
            _block(cell, '#a56847', 0, sign*1.23, RADIUS, .84, .26, .74)
            _block(cell, '#201920', 0, sign*1.364, RADIUS, .63, .04, .55)
        # This asymmetrical scarlet index makes a quarter turn readable even
        # in profile. It is part of the rim, not a fifth cartridge.
        if i == 3:
            _block(cell, '#ec462b', 0, -.96, 1.083, .84, .25, .095)
        for part in cell:
            part['v'] = [apply(basis, v) for v in part['v']]
            drum.append(part)
        core = _bone(b, 'chamber_'+str(i+1), 'drum', apply(basis, (0, 0, RADIUS)))
        _block(core, '#de3925' if i == 3 else '#eabb72', 0, 0, 0, .61, 2.21, .68)
        _block(core, '#ffb636' if i == 3 else '#fff0ba', 0, -.61, .01, .64, .33, .71)
        _block(core, '#ff8b24' if i == 3 else '#e9ae59', 0, -1.29, 0, .46, .43, .42)
        for part in core:
            part['v'] = [apply(basis, v) for v in part['v']]


def _sleeve(key, t, duration):
    stage, clock = phase(key, t, duration)
    if stage == 'mount':
        return ramp(clock, .50, .76)
    if stage == 'unmount':
        return 1-ramp(clock, .48, .73)
    return float(stage == 'locked')


def apply_mag(b, out, key, t, duration, shots):
    """Stage the nocked bolt before the flight pass takes ownership of it."""
    # Isolated clips preview the same state as their entry into a full salvo.
    initial = 3 if key in ('last', 'finale') else 4 if key in ('reload', 'stow') else 0
    angle = 90*initial
    fullness = [float(i >= initial) for i in range(4)]
    fired, feed = initial, 1.
    for at, mode in shots:
        if t < at:
            break
        dt = t-at
        if mode == 'q':
            # The independent long rocket does not consume a repeater cell.
            feed = ramp(dt, .33, .49)
            continue
        fullness[fired] = 1-ramp(dt, 0, .145)
        angle += 94*ramp(dt, .055, .27)-4*ramp(dt, .27, .35)
        fired += 1
        feed = ramp(dt, .21, .365)
    if fired == 4 and key in ('barrage', 'reload', 'r', 'stow'):
        # Match the support hand's loading stroke, then rack the first bolt.
        if key in ('barrage', 'reload'):
            sample = t-(duration-1.9)
            refill, feed = sample-.57, ramp(sample, 1.24, 1.53)
        else:
            sample = t-(duration-1.7)
            refill, feed = sample-1.04, ramp(sample, 1.28, 1.51)
        for i in range(4):
            fullness[i] = max(fullness[i], ramp(refill, i*.082, i*.082+.17))
    elif fired == 4:
        feed = 0.

    out['drum'] = [0, angle, 0]
    for i, level in enumerate(fullness):
        size = max(.001, level)
        # The bright primer and the exposed cartridge retract down the tube.
        out['chamber_'+str(i+1)] = [0, 0, 0, 0, 1.055*(1-level), 0, size, size, size]

    heavy = fired == 3 or (key == 'q' and t < shots[0][0])
    fitted = _sleeve(key, t, duration)
    # Grow forward out of the selected chamber. The string settles against
    # the nock as the final few centimeters of the feed stroke complete.
    for name, active, short in (('arrow', not heavy, .68), ('bolt_heavy', heavy, .73)):
        amount = max(.001, feed if active else 0.)
        out[name] = [0, 0, 0, 0, -.7+1.36*(1-amount), AXIS[2]+RADIUS,
                     amount, max(.001, amount*(1-(1-short)*fitted)), amount]

    # The siege sleeve houses a single shell. Fold in the fork before it
    # enters the bore and feed it back with the first ordinary cartridge.
    arrow = out['arrow']
    opened = 1-ramp(fitted, 0., .62)
    size = max(.001, arrow[6]*opened)
    for sign, name in DARTS:
        x, y, z = socket(sign)
        out[name] = [0, 0, 0, x*size, arrow[4]+y*arrow[7], arrow[5]+z*size,
                     size, size, size]
