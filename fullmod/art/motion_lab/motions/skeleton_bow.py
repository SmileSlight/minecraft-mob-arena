"""A slim bone recurve for the solo rig, in the palm's local model pixels."""
from itertools import product
from math import cos, radians, sin

from weapons import _block

_SHELF = -1.10


def _section(side, z, y, angle, width, depth, x=0):
    # Tilt the section normal along the bend so the distal edge stays thin
    # even where the curve doubles back towards the string.
    a = radians(angle)
    return [(x + i * width / 2, y + j * cos(a) * depth / 2,
             side * (z - j * sin(a) * depth / 2))
            for i, j in product((-1, 1), repeat=2)]


def _limb(parts, side):
    # Stations start inside the grip socket. The upper root is offset around
    # the arrow shelf, returning to the bow's centreline above the rest.
    offset = _SHELF if side < 0 else 0
    sections = [
        (1.94, .31,   0, .86, .89, offset),
        (2.59, .57,  27, .91, .91, offset),
        (3.08, .88,  32, .91, .89, .64 * offset),
        (3.87, 1.34, 27, .86, .84),
        (4.83, 1.71, 14, .82, .78),
        (5.93, 1.88,  2, .78, .74),
        (6.78, 1.84, -9, .75, .72),
        (7.02, 1.79,-13, .75, .70),
        (7.18, 1.75,-15, .73, .68),
        (7.45, 1.67,-19, .71, .66),
        (8.24, 1.34,-28, .67, .63),
        (9.06,  .48,-50, .61, .58),
        (9.72, -.56,-61, .55, .53),
        (10.14,-1.51,-69, .50, .49),
        (10.38,-2.22,-71,.48, .44),
        (10.59,-2.75,-63,.45, .41),
        (10.8,-3.10,-54, .41, .37),
    ]
    rings = [_section(side, *s) for s in sections]
    # Adjacent segments share a complete ring, including at the bindings.
    # Their vertex order follows the same X/Y/Z winding on both limbs.
    binding = {0: '#775034', 1: '#dca457', 6: '#573a2a', 7: '#e4ba77',
               8: '#573a2a', 13: '#815633', 14: '#dcb16c', 15: '#9ad8ee'}
    for index, (a, b) in enumerate(zip(rings, rings[1:])):
        ends = (a, b) if side > 0 else (b, a)
        tone = '#ddc8a3' if index < 6 else '#f2e2c2'
        faces = [tone, tone, '#ae8964', '#fff0cf', tone, tone]
        if index in binding:
            faces = [binding[index]] * 6
        parts.append({'v': [end[i] for i in range(4) for end in ends], 'c': faces})
    _block(parts, '#c5edff', 0, -3.10, side * 10.8, .49, .46, .46)


def refine(bones):
    """Replace only the bow mesh. Flex, string and arrow tracks remain intact."""
    for k in ('bow_string_top','bow_string_bottom'):
        bones[k]['offset'][1]=-3.1
    grip = bones['weapon']['boxes']
    grip.clear()
    _block(grip, '#4c3125', 0, 0, .42, 1.08, 1.19, 2.82)
    # The arrow travels at X=0, Z=-1.51. Route the upper riser outside its
    # shaft and keep both moving roots seated through the full 11° flex.
    _block(grip, '#72472a', -.37, .02, -.69, 1.30, .83, .57)
    for side, bone in ((-1, 'bow_upper'), (1, 'bow_lower')):
        x = _SHELF if side < 0 else 0
        _block(grip, '#593d2e', x, .14, side * 1.48, .94, 1.12, 1.79)
        _block(grip, '#c49858', x, .16, side * 2.12, 1.03, 1.2, .20)
        parts = bones[bone]['boxes']
        parts.clear()
        _limb(parts, side)
