"""Small, seekable powder effects for the four-chamber crossbow review rig.

Weapon space fires down +Y. Impact and slide effects stay in stage space
(root, +Y down). Times are seconds, positions are in the rig's model pixels.
"""
from math import cos, sin, tau

from motions.archery import ramp, window
from weapons import _block, _bone, _taper


_HIDDEN = (0, 0, 0, 0, 0, 0, .001, .001, .001)
_POWER = {'scatter': .84, 'last': 1.14, 'q': 1., 'shell': 1.08, 'finale': 1.44}


def _plume(parts, shade, rim):
    """A faceted puff with two offset lobes and a thin, lit edge."""
    _taper(parts, shade, (0, -.56, 0), (.04, .03, .04), .53, 1.12)
    _taper(parts, shade, (.04, .03, .04), (-.08, .50, 0), 1.12, .58)
    _taper(parts, rim, (.19, -.26, .04), (.84, -.29, .11), .72, .34)
    _taper(parts, rim, (-.09, .1, -.19), (-.62, .03, -.46), .61, .23)


def equip(bones):
    for suffix, flame, edge in (('gold', '#ffc65c', '#fa812c7c'),
                                ('red', '#ffa830', '#d5251ec4')):
        p = _bone(bones, 'fx_flash_' + suffix)
        _taper(p, '#fff6ce', (0, -.18, 0), (0, 2.85, 0), 1.04, .07)
        _taper(p, edge, (0, .02, 0), (0, 4.47, 0), 1.43, .035)
        # Needle jets at the vents, rather than a flat billboard.
        for i in range(4):
            a = i*tau/4 + .54
            x, z = cos(a), sin(a)
            _taper(p, flame, (.25*x, .18, .25*z), (1.32*x, 2.2-.26*i, 1.32*z), .36, .025)
            if suffix == 'red':
                _taper(p, '#b32227', (.40*x, .13, .40*z), (1.85*x, 1.14, 1.85*z), .24, .03)
    for i in range(4):
        p = _bone(bones, f'fx_cinder_{i}')
        _taper(p, '#f5712a99', (0, -1.45, 0), (0, 0, 0), .03, .19)
        _block(p, '#ffdd78', 0, .07, 0, .2, .39, .2)
    for i in range(2):
        _plume(_bone(bones, f'fx_wisp_{i}'), '#85756a68', '#c9b29951')

    p = _bone(bones, 'fx_burst', 'root')
    for i in range(7):
        a = i*tau/7
        tip = (cos(a)*3.4, sin(a)*2.85, (i%3-1)*1.82)
        _taper(p, '#f56f2bd6', (0, 0, 0), tip, .87, .05)
        _taper(p, '#ffe08a', (0, 0, 0), tuple(x*.78 for x in tip), .94, .025)
    for i in range(5):
        p = _bone(bones, f'fx_grit_{i}', 'root')
        _taper(p, '#5f493c', (0, -.33, 0), (0, .28, 0), .44, .27)
        _block(p, '#b28d64', .4, .45, .14, .16, .22, .18)
        _block(p, '#836454', -.32, .59, .01, .22, .12, .23)
    for i in range(8):
        shade = ('#211e29b0', '#2e2531ac', '#3730399d')[i%3]
        _plume(_bone(bones, f'fx_soot_{i}', 'root'), shade, '#6053617a')


def _emit(pose, name, at, spin, size, shape=(1, 1, 1)):
    # Keep a hidden sample at either end of a burst in the right location.
    # Otherwise a fractional frame could interpolate a spark across the body.
    pose['fx_' + name] = [*spin, *at, *(max(.001, size*s) for s in shape)]


def _fire(pose, age, mode):
    power = _POWER[mode]
    muzzle = 20.4 if mode in ('shell', 'finale') else 13.2
    finisher = mode in ('last', 'finale')
    primary = 'flash_red' if finisher else 'flash_gold'
    if age < .18:
        pulse = window(age, -.018, .025, .035, .15 if finisher else .12)
        _emit(pose, primary, (0, muzzle, -3.72), (0, age*160, 0), power*pulse)
    for i in range(4):
        u = max(0., age) / (.195+.023*i)
        a = i*tau/4 + (.41 if finisher else .12)
        spread = power*(2.7+.27*i)*u
        xyz = cos(a)*spread, muzzle+(7.8-.55*i)*u, -3.72+sin(a)*spread+.88*u*u
        size = window(age, .002*i, .04, .07, .195+.023*i)
        _emit(pose, f'cinder_{i}', xyz, (sin(a)*26+u*10, 0, -cos(a)*25),
              size*power, (1, 1.5-u, 1))
    for i in range(2):
        u = max(0., age)/.30
        side = i*2-1
        xyz = side*(.23+1.27*u), muzzle+.27+(2.56-i*.8)*u, -3.72-1.72*u
        size = power*window(age, .02+.03*i, .135+.02*i, .158, .27)
        _emit(pose, f'wisp_{i}', xyz, (34, side*59*u, side*24), size, (1.1, 1.71, 1.3))


def _blast(pose, age, smoke):
    x, y, z = (8, -7, -19) if smoke else (0, -18, -32)
    if age < .23:
        flare = window(age, -.012, .047, .055, .19)
        _emit(pose, 'burst', (x, y, z), (14, 32, age*34), flare*(.88 if smoke else 1.64))
    for i in range(5):
        a = i*tau/5+.2
        u = max(0., age)/(.34+i*.044)
        p = (x+cos(a)*6.6*u, y-(3+i%3)*u+7.5*u*u, z+sin(a)*5.74*u)
        _emit(pose, f'grit_{i}', p, (u*203, 40*i, u*127), window(u, 0, .1, .56, 1))
    for i in range(8):
        # The front stays low. Lift the distant edge in a slower second wave.
        a = i*tau/8+.23
        age_i = age - (i%3)*(.055 if smoke else .023)
        spread = 1-(1-ramp(age_i, 0, .71 if smoke else .38))**2
        if smoke:
            u = max(0., age_i) / (1.76+.12*(i%3))
            radius = spread*(4.55+i%2)+2.1*u
            h = 1.43*spread+sin(a)*1.86*spread-2.32*u*u
            size = (4.9+.58*(i%3))*window(age_i, .01, .29, 1.13+.04*i, 1.76+.12*(i%3))
        else:
            u = max(0., age_i)/.53
            radius = spread*3.7
            h = sin(a)*radius-1.42*u
            size = 2.56*window(age_i, .025, .13, .185, .46+.066*(i%2))
        p = (x+cos(a)*radius, y+h, z+sin(a)*radius)
        _emit(pose, f'soot_{i}', p, (17*i-14*u, 38*i+63*u, 6*sin(5*u+i)),
              size, (1.18, .84, .99))


def _skid(pose, t):
    for i in range(5):
        u = (t-.125-.049*i)/.27
        side = 1 if i%2 else -1
        p = (side*(3.25+2.8*u), -.43-4.32*u*(1-u), 2-1.62*i+3.1*u)
        _emit(pose, f'grit_{i}', p, (73+13*u, 19*side, 0),
              .71*window(u, 0, .16, .32, 1), (1, 2.74-1.8*u, 1))


def apply_fx(bones, pose, key, t, shots):
    """Sample each event independently so backwards scrubbing is deterministic."""
    for name in bones:
        if name.startswith('fx_'):
            pose[name] = _HIDDEN
    for at, mode in shots:
        if -.026 <= t-at < .29:
            _fire(pose, t-at, mode)
    if key == 'w' and .82 <= t < 3.02:
        _blast(pose, t-.85, True)
    elif key == 'q' and 1.32 <= t < 1.95:
        _blast(pose, t-1.35, False)
    elif key in ('e', 'slide_attack') and .095 <= t < .64:
        _skid(pose, t)
