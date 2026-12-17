"""Author five free-standing v14 beasts and the colossus armour from geometry.

Run from fullmod with py -B art/v14_wild.py, optionally passing hero IDs.
All dimensions are in the rig's model pixels. The front of every rig is -Z.
"""
import argparse
import json
import math
import random

from PIL import Image

from hero_costumes import (ASSETS, DENSITY, pack_faceted_bones, render_passes,
                           surface_properties, visual_bounds)


SIDES = ((1, 'left'), (-1, 'right'))
TEXTURE = ASSETS / 'textures/entity/costume'
SHAPES = ASSETS / 'costume_expansion'
STYLES = ('hoglin', 'zoglin', 'camel_husk', 'zombie_horse', 'giant', 'endermite')
# Ink, shadow, midtone, lit hide, mail, plate, edging, polished edge,
# ivory, cloth, soft shadow, gemstone, bloom, white-hot core, ornament.
MATERIALS = 'ink deep hide fur iron plate trim glint bone cloth fold gem glow core crest'.split()
PALETTES = {
    'hoglin': '251920 51262a 963e2b c45f32 362930 674444 c87a36 f7b957 ffe6b0 a92526 661e27 e95722 ff941e fffab9 45212b',
    'zoglin': '201421 392732 737849 989555 312936 6a4f50 a79c63 e0c38f e8d6a5 bd3147 5e172c 901632 ff2643 ffcc74 423344',
    'camel_husk': '23192c 764337 b97c4a e3aa62 243143 23626c d2963e f9d76d ffdfa3 148689 144452 29a594 4affda fffbc9 b83c32',
    'zombie_horse': '131726 23303b 345857 749275 241d39 473864 a4b0a4 e2eaca d2d5ae 542f70 301c46 2dad83 41ffad d4ffe1 1b2c43',
    'giant': '121e2e 223749 355868 708c94 21374d 466479 cf8a34 ffdb78 d4e1cf 1b6b81 193a56 1aa7bd 4aeeff e0ffff 738da8',
    'endermite': '160f2b 28153e 452064 773594 261840 512578 983eca ce74fb d7bdff 982468 511958 d0279c ff54c3 fff5ee 7548c8',
}


def vec(a, b, weight=1):
    return tuple(x + weight * y for x, y in zip(a, b))


def norm(v):
    n = math.hypot(*v)
    return tuple(x / n for x in v)


def cross(a, b):
    return (a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0])


def rounded(p):
    return [round(x, 4) for x in p]


class Rig:
    """Each piece has its own six UV islands and belongs to exactly one bone."""
    def __init__(self, style):
        self.style = style
        self.bones = {}

    def joint(self, name, parent=None, offset=(0, 0, 0)):
        assert name not in self.bones and (not parent or parent in self.bones)
        self.bones[name] = dict(parent=parent, offset=rounded(offset), rotation=[0, 0, 0], boxes=[])
        return name

    def piece(self, bone, mat, points):
        # Compute an integer-sized texture net from the actual lengths of the shaped edges.
        # Center the UV carrier at the real piece center for the humanoid elbow/wrist split.
        pts = [rounded(p) for p in points]
        assert mat in MATERIALS and len(set(map(tuple, pts))) == 8
        # A reversed corner order would invert the lighting on the entire cuboid.
        dx, dy, dz = (vec(pts[i], pts[0], -1) for i in (4, 2, 1))
        assert sum(x*y for x, y in zip(cross(dx, dy), dz)) > 0, (self.style, bone, mat)
        center = [sum(axis) / 8 for axis in zip(*pts)]
        size = [max(1, math.ceil(max(math.dist(pts[i], pts[i ^ bit]) for i in range(8)) - .001))
                for bit in (4, 2, 1)]
        slot = self.bones[bone]
        slot.setdefault('corners', {})[str(len(slot['boxes']))] = pts
        slot['boxes'].append([mat, *rounded(vec(center, size, -.5)), *size])

    def taper(self, bone, mat, a, b, width, depth=None, end=None, end_depth=None):
        """A square or flattened spar along the indicated axis, with optional tip taper."""
        depth = width if depth is None else depth
        end = width if end is None else end
        end_depth = end * depth / width if end_depth is None else end_depth
        axis = norm(vec(b, a, -1))
        ref = (0, 0, 1) if abs(axis[2]) < .86 else (0, 1, 0)
        side = norm(cross(axis, ref))
        outward = cross(side, axis)
        self.piece(bone, mat, [vec(vec(p, side, sx*w*.5), outward, sz*d*.5)
                               for sx in (-1, 1) for p, w, d in ((a, width, depth), (b, end, end_depth))
                               for sz in (-1, 1)])

    def path(self, bone, materials, nodes, flat=1):
        """Connected rods. Slight overlaps at bends keep the animated silhouette closed."""
        for i, (a, b) in enumerate(zip(nodes, nodes[1:])):
            mat = materials if isinstance(materials, str) else materials[i]
            axis = norm(vec(b[:3], a[:3], -1))
            self.taper(bone, mat, vec(a[:3], axis, -.075 if i else 0),
                       vec(b[:3], axis, .075 if i+2 < len(nodes) else 0), a[3], a[3]*flat, b[3])

    def ring(self, bone, mat, pos, rx, ry, thickness, plane='xy', count=10):
        def pt(i):
            a = math.tau * i / count
            p = dict(x=0, y=0, z=0)
            p[plane[0]], p[plane[1]] = rx * math.cos(a), ry * math.sin(a)
            return vec(pos, tuple(p.values()))
        self.path(bone, mat, [(*pt(i), thickness) for i in range(count+1)])

    def loft(self, bone, mats, rings, vertical=False, bevel=.32):
        """Solid octagonal cross sections. Rings specify x, y, z, width, height (or depth)."""
        for i, (a, b) in enumerate(zip(rings, rings[1:])):
            mat = mats if isinstance(mats, str) else mats[i]
            assert b[1 if vertical else 2] > a[1 if vertical else 2]
            # Three adjacent closed strips share the chamfer seam.
            profile = [(-1, 1-bevel), (-1+bevel, 1), (1-bevel, 1), (1, 1-bevel)]
            for j in range(3):
                corners = []
                for dx, dy in profile[j:j+2]:
                    for top in (-1, 1):
                        for back in (-1, 1):
                            x, y, z, w, h = a if (top if vertical else back) < 0 else b
                            if vertical:
                                corners.append((x+dx*w/2, y, z+dy*h/2*back))
                            else:
                                corners.append((x+dx*w/2, y+dy*h/2*top, z))
                self.piece(bone, mat, corners)

    def band(self, bone, mat, pos, size, bevel=.32):
        x, y, z = pos
        w, h, d = size
        self.loft(bone, mat, [(x, y-h/2, z, w, d), (x, y+h/2, z, w, d)], True, bevel)

    def gem(self, bone, pos, size, mat='glow'):
        x, y, z = pos
        w, h, d = size
        self.loft(bone, mat, [(x, y-h/2, z, w*.10, d*.2), (x, y, z, w, d),
                              (x, y+h/2, z, w*.10, d*.2)], True, .58)


def bake(rig):
    mesh, islands = pack_faceted_bones(rig.bones)
    bounds = visual_bounds(mesh['bones'])
    mesh['visualBounds'] = bounds
    mesh['previewScale'] = round(min(1, 28/max(b-a for a,b in zip(*bounds))), 5)
    if rig.style != 'giant':
        mesh['rig'] = 'monster'
        emission = {bone: {'glow', 'core'} for bone in rig.bones}
        mesh['renderPasses'] = render_passes(rig.bones, surface_properties(rig.bones, bone_emissive=emission))
    palette = {k: tuple(bytes.fromhex(c)) for k, c in zip(MATERIALS, PALETTES[rig.style].split(), strict=True)}
    size = (mesh['width']*DENSITY, mesh['height']*DENSITY)
    texture = Image.new('RGB', size, palette['ink'])
    lights = Image.new('RGBA', size)
    pix, lit = texture.load(), lights.load()
    rng = random.Random(STYLES.index(rig.style)+319)
    for u, v, w, h, d, material in islands:
        color = palette[material]
        seed = rng.randrange(87)
        metal = material in ('plate', 'iron', 'glint', 'trim', 'crest')
        emissive = material in ('core', 'glow')
        # Each face receives independent highlights and a thin painted bevel.
        for face, (ox, oy, width, height) in enumerate(((d, d, w, h), (d+w, d, d, h),
                 (d, 0, w, d), (0, d, d, h), (d*2+w, d, w, h), (d+w, 0, w, d))):
            width *= DENSITY
            height *= DENSITY
            for y in range(height):
                for x in range(width):
                    edge = min(x, y, width-x-1, height-y-1)
                    relief = (1, -3, 9, 0, -1, -10)[face] + rng.randint(-4, 4)
                    relief += ((seed + 13*(x//3) + 7*(y//3)) % 11) - 5
                    if emissive:
                        relief = 5 if edge else -9
                    elif metal:
                        line = (x+y//2+seed) % 21
                        relief += (15 if line < 3 else 4 if line < 8 else -5)
                        if edge == 0:
                            relief += 21 if y == 0 or x == 0 else -19
                        if (x*3-y+seed) % 47 == 0 and ((x//7+y//3+seed) % 3 == 0):
                            relief += 19
                    elif material == 'bone':
                        relief += (x+seed+y//5) % 7 - 3
                    elif material in ('fold','cloth'):
                        relief += 7 if (x+y) % 4 == 0 else -2
                        if rig.style == 'camel_husk':
                            k = abs(x%14-7) + abs(y%14-7)
                            relief += 23 if k == 6 else -9 if k == 4 else 0
                    elif material in ('hide','fur'):
                        strand = (x + y//4 + seed) % 7
                        relief += 7 if strand == 0 else -5 if strand == 3 else 0
                        if rig.style in ('zombie_horse','zoglin') and (x//5+3*(y//5)+seed)%13 == 2:
                            relief -= 19
                    if not emissive:
                        relief += round(10*(.5-y/height))
                    rgb = tuple(min(255, max(0, q+relief)) for q in color)
                    at = ((u+ox)*DENSITY+x, (v+oy)*DENSITY+y)
                    pix[at] = rgb
                    if emissive:
                        lit[at] = (*rgb, 255)
    return mesh, texture, lights


def quadruped_legs(r, kind):
    """Paired limbs hinge at separate shoulders and hocks, hooves end on y=24."""
    boar = kind in ('hoglin','zoglin')
    camel = kind == 'camel_husk'
    for sign, side in SIDES:
        for front in (True, False):
            label = side + ('_front' if front else '_hind')
            if boar:
                x, y, z = sign * (5.55 if front else 4.7), 10.8, -6 if front else 9.3
                radius, knee_y = (5.5 if front else 4.8), 6.55
            else:
                x, y, z = sign * (3.45 if front else 3.6), 8.2, -6 if front else 8.5
                radius, knee_y = (3.45 if front else 4.1), 7.5
            upper = r.joint(label+'_leg', 'body', (x, y, z))
            kz = .3 if front else 1.4
            knee = r.joint(label+'_knee', upper, (0, knee_y, kz))
            length = 24-y-knee_y
            r.loft(upper, ['fur','hide','deep'], [
                (0,-4,0,radius*.66,radius*.86), (0,0,0,radius,radius*1.31),
                (0,knee_y*.57,(-.4 if front else -1.05),radius*.84,radius*.93),
                (0,knee_y+.46,kz,radius*.58,radius*.64)], True)
            w = radius*.62
            r.loft(knee, ['deep','hide','ink'], [(0,-1.12,0,w*.94,w*.98),
                    (0,.75,0,w*1.13,w*1.04), (0,length-2.35,-kz*.7,w*.73,w*.78),
                    (0,length-1.42,-kz*.62,w*.9,w*.9)], True)
            if boar or front:
                r.loft(upper, ['trim','iron','plate'], [(0,.65,0,radius*1.1,radius*1.32),
                       (0,1.25,0,radius*1.12,radius*1.32), (0,2.5,-.26,radius*1.06,radius*1.27),
                       (0,3.13,-.48,radius*.98,radius*1.2)], True)
                r.band(upper, 'glint', (sign*radius*.53,1.8,-.35), (.44,1.1,1.2))
            r.band(knee, 'iron', (0,length-3.02,-kz*.65), (w,w*.78,w*1.04))
            r.band(knee, 'trim', (0,length-2.48,-kz*.65), (w*1.08,.40,w*1.14))
            hoof_w = w*(1.34 if camel else 1.15)
            z0 = -kz*.65-.35
            r.loft(knee, ['deep' if camel else 'iron', 'trim' if camel else 'ink'],
                   [(0,length-2.17,z0+.33,w*.84,w*.88), (0,length-.49,z0,hoof_w,w*1.36),
                    (0,length,z0-.08,hoof_w*1.06,w*1.45)], True)
            if boar or camel:
                for split in (-1,1):
                    r.taper(knee,'bone' if boar else 'deep', (split*w*.225,length-.8,z0-w*.43),
                            (split*w*.31,length-.38,z0-w*.87), w*.56,.9,w*.42,.59)
            elif kind == 'zombie_horse':
                for s in (-1,1):
                    r.path(knee, ['gem','glow'], [(s*w*.43,length-.46,z0,.84),
                           (s*w*.54,length-1.85,z0+.96,.59), (s*w*.47,length-3.6,z0+2,.06)])
                r.band(knee, 'glow', (0,length-.35,z0-.05), (hoof_w*1.09,.26,w*1.49))


def boar(style):
    """Copperback breaks a line with wide upturned tusks; Rotmaw drags a broken chain."""
    r = Rig(style)
    rot = style == 'zoglin'
    b = r.joint('body')
    r.loft(b, ['deep','hide','hide','fur','hide','deep'], [(0,9,-10,10,9),
           (0,8,-6.4,15.4,14.9), (0,8.3,-2,15.2,14.25), (0,9.35,2,13.1,12.65),
           (0,9.1,6.2,12,10.8), (0,9.4,11.3,12.9,11.8), (0,9.8,15.3,7.3,7.3)])
    neck = r.joint('neck', b, (0,8.8,-7.7))
    r.loft(neck, ['hide','deep','iron','trim'], [(0,1.9,-7.5,9,8.5), (0,.4,-5,13.5,12),
           (0,-.2,-2.1,15,13), (0,-.2,-.7,15.8,13.6), (0,-.15,0,15.9,13.7)])
    head = r.joint('head', neck, (0,.86,-5.5))
    r.loft(head, ['fur','hide','hide','deep'], [(0,2.4,-8,6.5,4.45), (0,1,-4.25,9.1,7.2),
           (0,0,-2,12.3,10.85), (0,-.25,1.35,13.2,10.95), (0,.1,4,9.75,8.8)])
    r.loft(head, ['iron','deep'], [(0,2.68,-9.2,6.55,3.15), (0,2.7,-8.4,7.38,4.30),
           (0,2.44,-7.1,7.53,4.48)])
    jaw = r.joint('jaw', head, (0,3.1,-1.7))
    r.loft(jaw, ['deep','hide'], [(0,2.6,-6.66,5.8,1.05),(0,2.32,-4.7,8.4,2.8),(0,.6,3,9.3,3.7)])
    ring = r.joint('nose_ring', head, (0,3.64 if rot else 4,-9.05))
    r.ring(ring, 'iron' if rot else 'glint', (0,1.03,0), 1.43,1.43,.5)
    if rot:
        # Broken link sweeps back under the muzzle when Rotmaw lands head-first.
        r.ring(ring,'plate',(0,2.49,.58),.84,.44,.38,'zy',8)
        r.path(ring,'trim',[(0,2.54,.99,.43),(-.24,2.85,1.93,.38),(-.28,2.98,2.88,.17)])
    # An eye-shaped rivet on the helmet is readable from the overhead view.
    r.loft(head, ['trim','plate','iron'], [(0,-.86,-6.73,1.7,1.16),
           (0,-3.33,-4.25,6.24,1.37), (0,-5.4,-1.55,9.8,1.48), (0,-5.63,2.72,8.4,1.46)])
    r.gem(head,(0,-5.9,-1.93),(3.42,2.3,3.62),'trim')
    r.gem(head,(0,-6.55,-2.21),(1.93,1.57,2.43))
    for s, side in SIDES:
        r.taper(head,'ink',(s*1.32,1.97,-9.23),(s*1.75,3.34,-9.32),1.19,.39,.74)
        # Eye runs from the frontal ridge onto the cheek. Recessed black orbital with a hot center.
        r.taper(head,'ink',(s*2.28,-1.08,-5.71),(s*5.43,-2.22,-3.67),2.02,1.72,1.52)
        r.taper(head,'glow',(s*2.48,-1.12,-6.01),(s*5.21,-1.98,-4.28),1.0,1.52,.62)
        r.taper(head,'core',(s*3.03,-1.05,-6.3),(s*3.46,-1.16,-6.13),.64,1.23,.51)
        r.path(head, ['trim','plate'], [(s*.94,-1.79,-6.03,1.06),
               (s*4.75,-3.47,-3.92,1.9), (s*6.25,-3.04,.82,1.25)])
        r.taper(head,'deep',(s*4.35,-3.4,2.3),(s*8.87,-6.9,4.95),3.13,1.96,.54)
        r.taper(head,'cloth',(s*5.34,-3.94,1.97),(s*8.24,-6.45,4.07),1.45,.86,.28)
        # One buried side of Rotmaw's skull is exposed. The right tusk broke off at the rim.
        if rot and s < 0:
            r.path(head,['bone','trim','bone'], [(s*.72,-5.67,-3.11,1.49),
                   (s*4.82,-4.88,-2.54,2.57), (s*5.88,-2.8,-3.13,2.04), (s*5.4,2.29,-2.88,1.32)])
            for i in range(4):
                r.taper(head,'bone',(s*(3.5+i*.62),.3,-6.9+i*1.35),(s*(3.9+i*.58),3.89-i*.23,-7+i*1.38),1.16,.94,.45)
        r.loft(jaw, ['iron','trim'], [(s*4.17,1.8,-4.67,2.7,2.82),
               (s*4.67,1.4,-3.02,3.25,3.45), (s*4.21,1.1,-1.92,3.7,3.67)])
        short = rot and s < 0
        tip = [(s*4.48,2.22,-3.78,3.06),(s*7.36,1.62,-5.66,2.62),
               (s*8.89,-.35,-6.54,1.98),(s*9.42,-3.29,-6.4,1.23),(s*8.64,-6.42,-5.87,.10)]
        if short:
            tip = tip[:3]
            tip[-1] = (s*8.65,.27,-6.5,1.32)
        r.path(jaw, ['trim','bone','bone','bone'],tip)
        r.taper(jaw,'glint',(s*5.36,1.99,-4.36),(s*6.13,1.87,-4.92),3.17,3.1,3.09)
        r.taper(jaw,'bone',(s*2.64,2.14,-6.13),(s*3.22,.14,-6.64),1.12,.99,.14)
        # Large layered shoulder plates, split cloth streamers and raised rivets.
        r.loft(b,['trim','plate','iron'], [(s*5,5.66,-9.66,5.12,6.78),
               (s*5.83,5.44,-8.65,6.78,8.73),(s*6.6,5.52,-5,6.42,10.15),
               (s*6.53,5.5,-2.65,5.9,8.25)])
        for i in range(3):
            z = -7.29+i*2.08
            r.taper(b,'glint',(s*7.68,1.38,z),(s*9.84,5.55,z-.44),.63,.68,.82)
            r.band(b,'trim',(s*9.59,5.45,z-.48),(.76,1.31,1.25))
            r.taper(b, 'bone' if rot else 'crest', (s*6.75,2.51,z),
                    (s*(8.43+.21*i),-2-i*1.04,z+2.27),2.69,2.28,.18)
        banner = r.joint('banner_'+side,b,(s*6.84,6.8,.77))
        if rot:
            for j in range(3):
                z=-1.64+1.61*j
                r.path(banner,['fold','gem'],[(0,.11,z,1.91),(s*.41,3.53,z+.69,1.63),
                       (s*.68,8.23-j*1.16,z+2.15,.2)],.55)
            r.gem(banner,(s*.68,1.64,-.06),(1.86,3.27,2.76),'iron')
            r.gem(banner,(s*1.31,1.64,-.06),(.92,2.05,1.79),'glow')
            for i in range(5):
                z = 2.25+i*1.64
                r.path(b, ['bone','trim'], [(s*1.8,3.1,z,1.19),
                       (s*6.46,6.44,z+.34,1.12), (s*6.54,11.13,z+.76,.63)])
                r.taper(b,'gem',(s*1.3,2.8,z+.66),(s*6.34,6.65,z+1.06),.61,.84,.64)
            r.taper(b,'bone',(s*4.81,5.75,10.82),(s*6.96,4.92,13.49),1.97,1.61,.28)
        else:
            r.loft(banner,['fold','cloth','trim'], [(0,0,0,1.18,4.93),
                   (s*.17,1,0,1.15,5.13),(s*.17,6.63,1,.95,4.58),(s*.09,7.2,1.28,.86,4.52)],True)
            r.gem(banner,(s*.59,3.34,.26),(.83,5,3.36),'glint')
            r.gem(banner,(s*.8,3.34,.26),(.76,3.35,1.98),'gem')
            r.taper(b,'iron',(s*1.46,3,5.11),(s*6.47,7.76,6.53),2,1.74,2.72)
            r.ring(b,'glint',(s*6.58,8.48,6.76),1.35,1.35,.45,'zy',8)
    # Paired sweep of bristles down the spine. Raised vertebrae on the undead.
    for i in range(11):
        z = -10.34+2.18*i
        y = 1.1+max(0,i-4)*.54
        h = (5.0 if rot else 6.7) * (1-(i-2)**2/105)
        if rot:
            r.band(b,'bone',(0,y,z),(2.93,1.89,1.89))
            r.path(b,['gem','glow'],[(0,y,z,1.85),(.32*(-1)**i,y-h*.48,z+1.48,1.43),
                   (.61*(-1)**i,y-h*.83,z+2.63,.17)])
        else:
            r.taper(b,'crest',(0,y+1.12,z),(0,y-h,z+4.78),4.24,3.37,.12)
            for s in (-1, 1):
                r.taper(b,'cloth',(s*1.65,y+1.03,z),(s*2.61,y-h*.69,z+3.96),1.64,1.86,.2)
    tail = r.joint('tail_0',b,(0,8.93,14.52))
    r.path(tail,['deep','hide','deep','crest'],[(0,0,0,1.72),(0,-1.2,2.23,1.51),
           (0,-.43,3.91,1.14),(0,2.88,4.35,1.3),(0,5.15,5.26,.13)])
    quadruped_legs(r,style)
    return r


def steed(style):
    """The caravan carries a bell shrine. The horse is empty plate over a cold green flame."""
    r = Rig(style)
    camel = style == 'camel_husk'
    b = r.joint('body')
    r.loft(b,['deep','fur','hide','hide','fur','deep'],[(0,8.43,-10.5,5.77,7.24),
        (0,8.04,-8,9.59,10.4),(0,8.35,-4.3,10.9,11.8), (0,8.34,1.7,10.6,11.35),
        (0,7.9,5.9,9.8,9.42),(0,7.77,9.46,10.95,10.13),(0,8.09,13.65,7.7,7.93)])
    quadruped_legs(r,style)
    n = r.joint('neck',b,(0,6.67,-7.22))
    if camel:
        for z, h, size in [(-1.88, -5.4,8.76), (6.36, -3.94,8.32)]:
            r.loft(b,['glint','cloth','plate','hide'],[(0,h,z,.89,1.93),
                   (0,h+1.32,z,4.7,4.02),(0,h+5.15,z,8.37,size),
                   (0,h+5.78,z,8.67,size+.36),(0,5.3,z,10.24,size+.7)],True)
            r.band(b,'trim',(0,h+1.46,z),(4.85,.5,4.2))
            r.gem(b,(0,h,z),(1.61,2.88,1.59))
        r.loft(n,['plate','fur','hide','deep'],[(0,-11.92,-6.12,4.3,4.31),
              (0,-8.6,-6.42,4.9,4.51),(0,-4.21,-5.82,5.02,5.6),
              (0,.55,-4.33,6.5,6.48),(0,3.76,-.78,7.7,6.87)],True)
        r.loft(n,['glint','cloth','trim','fold'],[(0,-8.08,-6.32,5.54,5.09),
              (0,-7.38,-6.35,5.73,5.33),(0,-5.33,-6.09,6.44,6.07),
              (0,-4.8,-5.97,6.34,6.42),(0,-4.48,-5.79,5.9,6.26)],True)
        # Copper bells hang from the throat and from two independent shoulder capes.
        for j in (-1,0,1):
            x,z=j*2.24,-9.66+.49*abs(j)
            y=-1.3-.9*abs(j)
            r.taper(n,'trim',(x,-5.49,z+.72),(x,y-.32,z),.38)
            r.loft(n,['glint','trim'], [(x,y-1.62,z,.73,.83),(x,y-.43,z,1.29,1.37),
                   (x,y,z,1.69,1.74)], True)
            r.gem(n,(x,y+.08,z),(.99,1.67,1.12))
        head=r.joint('head',n,(0,-11.47,-6.68))
    else:
        r.loft(n,['fur','hide','hide','deep'], [(0,-10.65,-5.78,4.31,4.43),
              (0,-8.76,-5.57,5.52,5.44),(0,-5.29,-3.62,6.5,7.91),
              (0,.4,-.94,7.31,9.73),(0,4.18,.22,7.81,8.26)],True)
        # An open seam through the breastplate and mane echoes the luminous fetlocks.
        for i in range(7):
            y,z=-10.2+1.43*i,-3.65+1.12*i
            r.taper(n, 'fold', (0,y,z-1), (0,y-4.78,z+3.92), 4.57,3.03,.27)
            r.taper(n, 'gem' if i%2 else 'glow',(0,y-.7,z-.21),(0,y-5.24,z+5.36),2.36,2.19,.09)
        for i in range(3):
            y,z=-5.36+2.61*i,-3.98+1.28*i
            r.loft(n,['plate','trim'],[(0,y-1.13,z,7.57,8.78),
                   (0,y+.72,z+.87,8.18,9.86),(0,y+1.1,z+1,8.23,9.81)], True)
        head=r.joint('head',n,(0,-9.16,-5.84))
    # A split, square lip for the camel; long beveled skull and bit for the horse.
    snout=2.34 if camel else 4.28
    r.loft(head,['fur' if camel else 'bone','fur','hide','deep'],
           [(0,snout,-8.73,4.28,3.09),(0,snout-.38,-6.19,4.88,4.02),
            (0,.22,-2.69,6.47,6.3),(0,.03,.72,7.1,6.62),(0,.13,3.41,5.46,4.89)])
    jaw=r.joint('jaw',head,(0,1.42,-.5))
    r.loft(jaw,['deep','hide'],[(0,snout+.74,-8.14,3.87,1.02),(0,snout+.5,-6.72,4.33,1.75),
           (0,1.02,.54,5.63,2.45)])
    r.loft(head,['trim','iron','glint'],[(0,snout-.36,-7.44,5.11,4.14),
           (0,snout-.39,-7.07,5.37,4.34),(0,snout-.58,-6.12,5.36,4.72),
           (0,snout-.76,-5.84,5.26,4.93)])
    bit=r.joint('nose_ring',head,(0,snout-.21,-6.95))
    for s,side in SIDES:
        r.taper(head,'ink',(s*.97,snout-.67,-8.77),(s*1.36,snout+.44,-8.77),.88,.34,.65)
        r.taper(head,'ink',(s*1.95,-.22,-4.1),(s*3.63,-1.09,-.74),1.25,1.51,1.76)
        r.taper(head,'glow',(s*2.29,-.34,-4.28),(s*3.78,-.96,-1.57),.67,.88,.9)
        r.taper(head,'core',(s*2.8,-.42,-3.49),(s*3.2,-.67,-2.91),.83,.94,.61)
        r.taper(head,'glint',(s*1.26,-1.22,-4.62),(s*3.78,-2.11,.14),.63,.81,1.12)
        r.taper(head,'deep',(s*1.75,-2.09,1.05),(s*4.64 if camel else s*3.21,-5.77 if camel else -7.7,1.86),2.42,1.68,.25)
        r.taper(head,'fur' if camel else 'cloth',(s*2.12,-2.82,.45),
                (s*4.16 if camel else s*2.95,-5.14 if camel else -6.51,1.27),1.44,.75,.12)
        r.ring(bit,'glint',(s*2.6,.91,.16),.93,.93,.34,'zy',8)
        r.path(head,['iron','trim'],[(s*2.65,snout,-6.53,.58),
                 (s*3.62,.83,-.36,.72),(s*3.13,-2.68,.79,.77)])
        r.path(n, ['iron','glint','iron'], [(s*2.38,-8.88,-5.17,.61),(s*3.68,-5.78,-5.47,.47),
                  (s*4.6,-1.47,-3.29,.48),(s*5,1.17,.25,.69)])
        banner=r.joint('banner_'+side,b,(s*5.43,5.69,-.11))
        if camel:
            r.taper(head,'crest',(s*.53,snout-.32,-8.81),(s*.52,snout+1.22,-8.82),.29,.25)
            r.loft(banner,['trim','cloth','glint','fold'],[(0,-1.94,0,1.65,11.5),
                    (s*.19,-.88,0,1.74,11.71),(s*.51,6.18,1,1.16,10.8),
                    (s*.6,6.63,1.27,1.04,10.62),(s*.71,7.48,1.49,.94,9.14)],True)
            # Brass-mounted merchant's casket with enamel clasp and five tassels.
            r.loft(banner,['deep','trim','hide'], [(s*1.59,-1.41,.06,3.14,7.76),
                    (s*1.67,-.52,.11,3.32,8.34),(s*1.72,.18,.19,3.44,8.56),
                    (s*1.94,4.53,.44,2.87,7.83)], True)
            for k in (-1,1):
                r.band(banner,'iron',(s*1.65,1.5,k*2.89+.19),(3.8,6.12,.7))
                r.band(banner,'glint',(s*3.6,1.66,k*2.89+.19),(.39,1,1))
            r.gem(banner,(s*3.44,1.72,.18),(.67,4.96,4.78),'glint')
            r.gem(banner,(s*3.74,1.72,.18),(.63,3.35,3.22),'gem')
            r.gem(banner,(s*3.97,1.72,.18),(.42,1.76,1.79))
            for j in range(5):
                z = -2.6+j*2.06
                r.taper(banner,'crest' if j%2 else 'trim',(s*.72,6.84,z),(s*.94,9.36-.42*(j%2),z+.66),1.01,.82,.36)
        else:
            r.taper(head,'bone',(s*.27,-3.16,-3.28),(s*1.96,snout-1.5,-7.35),2.31,1.34,.78)
            for i in range(4):
                r.taper(head,'bone',(s*2.21,3.57-.26*i,-7.18+.74*i),
                        (s*2.19,5.75-.45*i,-7.38+.86*i),.58,.7,.3)
            for i in range(5):
                z=-4+i*1.84
                r.path(b,['bone','trim','bone'],[(s*1.18,1.84,z,1.32),
                      (s*5.28,4.4,z+.38,1.14), (s*5.81,8.65,z+.05,1.04),(s*4.29,12.79,z-.89,.5)])
            for j in range(3):
                r.path(banner,['fold','cloth','gem'],[(0,-2,j*2.58-2.28,2.85),(s*.66,1,1.3+j*2.67,2.81),
                       (s*.99,3.66+j*.94,6.41+j*2.32,2.15),(s*1.17,4.86+j*1.74,10.64+j*1.59,.17)],.44)
            r.loft(b,['trim','plate','iron'], [(s*3.98,3.79,-7.84,4.33,4.84),
                   (s*4.23,4.87,-7.14,4.89,6.85),(s*4.33,7.22,-6.48,5.16,7.23),
                   (s*4.6,9.86,-6.18,4.06,5.19)], True)
            r.gem(b,(s*6.67,6.74,-6.98),(1.85,4.46,3.08))
    if camel:
        r.band(head,'cloth',(0,-2.95,-.88),(7.37,1.98,6.55))
        r.band(head,'trim',(0,-2.23,-.93),(7.63,.53,6.81))
        r.gem(head,(0,-2.82,-4.04),(2.73,3.68,1.87),'glint')
        r.gem(head,(0,-2.82,-4.84),(1.5,2.48,1.33))
        r.path(head,['crest','cloth'],[(0,-2.87,0,1.84),(0,-5.98,.49,1.9),(0,-7.31,3.73,.21)],.67)
    else:
        r.path(head,['iron','plate','trim'],[(0,-2.02,-2.92,3.12),
               (0,-4.56,-3.65,2.46),(0,-6.53,-4.81,1.59),(0,-8.14,-6.51,.13)])
        r.gem(head,(0,-2.61,-3.9),(1.93,3.3,1.3))
        r.loft(b,['trim','plate','iron'],[(0,1.59,8.19,6.04,4.97),(0,2.49,8.6,8.57,6.62),
               (0,5.59,9.96,11.28,7.79),(0,8.91,10.27,11.56,7.39)],True)
        r.gem(b,(0,1.43,8.27),(3.7,2.31,5.23))
    tail=r.joint('tail_0',b,(0,6.63,12.44))
    if camel:
        r.path(tail,['deep','fur','deep'],[(0,0,0,1.5),(0,1.18,2.12,1.41),
               (0,7.87,3.07,1.19),(0,11.41,4.13,.24)])
        r.band(tail,'trim',(0,7.36,3.02),(1.83,.92,1.9))
    else:
        for s in (-1,0,1):
            r.path(tail,['fold','cloth','gem','glow'],[(s*.81,0,0,2.63),
                   (s*1.69,.64,2.28,2.89),(s*1.42,3.61,4.69,2.43),
                   (s*1.78,6.37+abs(s)*1.7,6.25,1.89),(s*1.45,7.15+abs(s)*2.71,9.36,.12)])
    return r


def construct(style):
    if style in ('hoglin','zoglin'):
        return boar(style)
    if style in ('zombie_horse','camel_husk'):
        return steed(style)
    if style == 'giant':
        return giant()
    if style == 'endermite':
        return mite()
    raise ValueError(style)


def publish(style):
    r = construct(style)
    mesh, image, mask = bake(r)
    assert abs(mesh['visualBounds'][1][1]-24) < .1
    assert max(image.size) <= 2048
    if style != 'giant':
        keys = [(name, index) for group in mesh['renderPasses']
                for name, rows in group['boxes'].items() for index in rows]
        assert len(keys) == len(set(keys)) == sum(len(v['boxes']) for v in r.bones.values())
    for node in mesh['bones'].values():
        for u,v,x,y,z,w,h,d in node['boxes']:
            assert min(u,v,w,h,d)>0 and u+2*(w+d) <= mesh['width'] and v+h+d <= mesh['height']
    SHAPES.mkdir(parents=True, exist_ok=True)
    TEXTURE.mkdir(parents=True, exist_ok=True)
    (SHAPES / f'{style}.json').write_text(json.dumps(mesh,separators=(',',':'))+'\n',encoding='utf-8')
    image.save(TEXTURE / f'{style}.png')
    if style == 'giant':
        assert mask.getbbox()
        mask.save(TEXTURE / 'giant_emissive.png')
    print(style, len(mesh['bones']), sum(len(n['boxes']) for n in r.bones.values()), image.size)


def giant():
    """Colossus of the tide forge. Knuckle plates and heel guards follow the distal joints."""
    r = Rig('giant')
    b = r.joint('body')
    h = r.joint('head')
    r.joint('hat',h)
    r.loft(b,['iron','hide','deep','iron','fold'],[(0,-.29,0,8.43,4.91),
           (0,1.5,0,11.33,6.65),(0,4.45,0,10.09,6.34),
           (0,7.28,0,7.34,4.97),(0,9.68,0,8.42,5.49),(0,12.03,0,7.83,5.16)],True)
    r.band(b,'trim',(0,9.58,0),(9.29,1.22,6.01))
    r.band(b,'iron',(0,9.53,0),(9.48,.57,6.28))
    r.gem(b,(0,9.78,-3.12),(3.53,3.08,1.17),'glint')
    r.gem(b,(0,9.78,-3.53),(2.32,2.08,.98),'gem')
    # Overlapping plates lead the eye from the collar to the heartstone.
    for i in range(3):
        y = 4.46+i*1.34
        w = 9.9-i*1.12
        r.loft(b,['plate','iron','trim'],[(0,y-.83,0,w+.18,6.72-i*.34),
               (0,y,0,w+.41,6.95-i*.34),(0,y+.62,0,w-.58,6.74-i*.34),
               (0,y+.89,0,w-1.12,6.48-i*.34)],True)
    r.band(b,'crest',(0,2.36,-.1),(11.45,3.13,6.65))
    r.gem(b,(0,3.55,-3.74),(7.15,7.22,2.79),'iron')
    r.gem(b,(0,3.48,-4.27),(5.55,6.32,2.51),'trim')
    r.gem(b,(0,3.42,-4.9),(3.74,4.81,1.88),'gem')
    r.gem(b,(0,3.19,-5.45),(2.48,3.84,1.36))
    r.gem(b,(0,2.93,-5.94),(1.28,1.97,.73),'core')
    r.loft(h,['plate','hide','deep','ink'],[(0,-8.16,.4,5.05,5.2),
           (0,-6.58,.3,7.75,6.93),(0,-3.11,.12,7.57,7.09),
           (0,-.74,.16,5.54,5.91),(0,.39,0,4.86,4.56)],True)
    r.band(h,'iron',(0,-4.62,-2),(7.33,1.99,3.89))
    r.band(h,'plate',(0,-7.26,.15),(8.25,2.61,7.72))
    r.band(h,'trim',(0,-6.17,.04),(8.57,.78,8.05))
    r.loft(h,['trim','crest','trim'],[(0,-8.64,-3.87,1.74,1.19),
           (0,-8.93,-2.59,2.25,1.53),(0,-8.57,3.9,2.29,1.56),
           (0,-7.64,4.36,1.82,1.57)])
    r.gem(h,(0,-5.78,3.98),(3.47,4.82,1.33),'iron')
    r.gem(h,(0,-5.75,4.43),(1.95,3.22,1.08),'glow')
    # High central prow with a split ivory tip, black visor and inset blue lens.
    r.loft(h,['glint','trim','plate'],[(0,-10.75,-3.38,.32,.45),
           (0,-8.02,-3.44,2.92,2.29),(0,-5.31,-3.41,2.3,2.5),
           (0,-2.31,-3.56,.76,2.1)],True)
    r.gem(h,(0,-6.91,-4.65),(1.45,2.93,.91))
    r.taper(h,'iron',(0,-2.43,-3.67),(0,.82,-3.39),2.53,1.78,.84)
    r.taper(h,'trim',(0,-2.34,-4.35),(0,.68,-3.99),.82,.63,.16)
    for s,side in SIDES:
        r.taper(h,'glow',(s*.53,-4.16,-4.17),(s*3.29,-4.87,-3.93),.99,.75,.64)
        r.taper(h,'core',(s*1.1,-4.21,-4.41),(s*1.88,-4.42,-4.32),.69,.52,.83)
        r.taper(h,'trim',(s*.32,-4.95,-4.08),(s*3.85,-6.12,-3.28),.89,1.09,1.34)
        r.path(h,['crest','plate','trim'],[(s*3.75,-5.39,-2.53,1.66),
               (s*3.39,-3.25,-3.62,1.83), (s*1.68,-1.96,-3.69,1.64),(s*1.31,-.35,-3.82,.4)])
        r.taper(h,'glint',(s*3.67,-3.86,.35),(s*2.83,-1.05,-1.81),1.71,1.73,1.04)
        for j in range(3):
            r.path(h,['trim' if j%2==0 else 'iron','glint' if j%2==0 else 'crest'],
                   [(s*3.12,-5.08+j*.78,-.61+j*1.31,2.03),
                    (s*(5.03+.18*j),-6.53+j*.8,.94+j*1.32,1.42),
                    (s*(5.73-.5*j),-9.94+j*1.84,2.24+j*1.46,.13)],.6)
        r.taper(h,'plate',(s*2.59,-2.67,-3.14),(s*1.74,.34,-3.35),1.69,1.06,.38)
        r.path(b,['trim','glint'],[(s*5.37,.12,-2.31,1.3),
               (s*3.65,1.88,-3.64,1.41),(s*.89,3.87,-4.47,.64)])
        r.path(b,'glow',[(s*5.1,1.88,-3.06,.72),(s*3.44,3.33,-3.71,.54),(s*1.91,4.32,-3.83,.32)])
        # Layered back turbines cast bright silhouettes even in the top-down view.
        r.loft(b,['trim','iron','plate'],[(s*2.35,-1.57,3.49,2.51,2.06),
               (s*2.27,-.99,3.57,3.24,2.42),(s*2.05,3.67,3.78,3.09,2.65),
               (s*1.63,6.6,2.76,2.17,2.21)],True)
        for i in range(4):
            r.taper(b,'glow',(s*1.08,i*.98,4.96),(s*3.36,i*.98-.21,4.97),.31,.53,.43)
        r.path(b,['glint','cloth','fold'],[(s*2.97,7.95,-.42,2.36),
               (s*4.01,10.35,-1.83,2.58),(s*4.5,14.56,-1.78,2.35),
               (s*5.41,16.42,.73,.17)],.41)

        arm = r.joint(side+'_arm',None,(5*s,2,0))
        # The humerus, forearm and fist are separate masses, centered either side of
        # the engine's 5.75 and 9.3 model-pixel joint partition thresholds.
        r.loft(arm,['hide','deep','iron'],[(s*.64,-1.52,0,3.34,3.31),
               (s*1.28,1.42,0,4.38,5.3),(s*1.23,5.12,.23,3.58,4.3),
               (s*.97,6.39,.22,3.14,3.91)],True)
        r.loft(arm,['trim','crest','plate','iron','trim'],[(s*2.97,-4.64,.42,1.86,2.95),
               (s*2.47,-3.67,.43,4.83,6.06),(s*2.33,-2.22,.19,6.68,7.67),
               (s*2.32,.66,.13,7.14,8.35),(s*2.14,1.65,.09,6.85,7.72),
               (s*2.1,2.19,0,6.95,7.78)],True)
        r.path(arm,['iron','trim'],[(s*2.61,-3.73,-1.32,2.41),
               (s*3.06,-2.35,-3.08,2.77),(s*3.12,1.35,-3.81,1.83)],.58)
        r.gem(arm,(s*3.08,-.45,-3.99),(1.59,3.47,1.12))
        for i in range(2):
            r.taper(arm,'glint',(s*2.13,1.41,-3.36+i*6.75),
                    (s*5.52,-1.04,-1.23+i*2.44),.68,.63,.74)
        r.gem(arm,(s*5.58,-.43,0),(1.52,4.97,4.83),'trim')
        r.gem(arm,(s*6.04,-.36,0),(1.21,3.44,3.22))
        r.band(arm,'glint',(s*1.22,4.34,.09),(4.44,.72,4.94))
        r.band(arm,'deep',(s*.97,5.44,.18),(4.03,2.36,4.51))
        r.band(arm,'deep',(s*.63,6.29,.18),(3.92,2.81,4.14))
        r.loft(arm,['plate','glint','iron','trim'],[(s*1.06,5.38,.1,3.45,4.26),
               (s*1.56,6.56,-.18,5.91,5.79),(s*1.66,7.21,-.38,6.11,5.94),
               (s*1.84,9.24,-.57,6.51,6.44),(s*1.95,10.24,-.73,6.77,6.72)],True)
        r.band(arm,'glow',(s*1.79,8.52,-.53),(6.62,.44,6.45))
        r.loft(arm,['deep','plate','iron'],[(s*1.99,9.45,-.6,5.46,5.12),
               (s*2.17,10.27,-.72,6.57,6.26),(s*2.36,12.85,-1.02,6.6,6.4),
               (s*2.35,14.0,-1.19,5.94,5.81)],True)
        # Four stone knuckles, each tipped with a bright gilt chisel.
        for i in range(4):
            z=-3.53+1.67*i
            r.taper(arm,'iron',(s*4.37,10.86,z),(s*4.84,13.71,z-.16),1.97,1.5,2.49)
            r.taper(arm,'trim',(s*4.78,13.19,z-.16),(s*4.12,14.67,z-.27),2.24,1.49,2.8)
            r.taper(arm,'glint',(s*4.21,14.47,z-.32),(s*1.69,14.48,z-.31),.74,1.39,.92)
        r.taper(arm,'plate',(s*.36,11.13,-3.23),(s*2.45,13.08,-4.9),2.72,1.89,1.91)
        r.gem(arm,(s*3.02,11.89,-4.5),(2.42,2.86,1.05))
        leg = r.joint(side+'_leg',None,(s*1.9,12,0))
        r.loft(leg,['fold','deep','iron'],[(s*.24,-.85,0,4.31,4.81),
                (s*.33,1.26,.08,4.38,5.03),(s*.47,4.8,.18,3.86,4.67),
                (s*.49,6.6,.11,3.25,3.74)],True)
        r.band(leg,'trim',(s*.41,3.26,.1),(4.21,.54,5.08))
        r.loft(leg,['plate','crest','iron'],[(s*.49,5.39,-.01,3.22,4.13),
               (s*.56,6.29,-.17,4.69,5.68),(s*.55,8.91,0,4.32,4.91),
               (s*.56,10.68,-.24,3.85,4.29)],True)
        r.gem(leg,(s*.52,6.84,-2.9),(4.27,4.44,1.91),'trim')
        r.gem(leg,(s*.52,6.89,-3.51),(2.91,3.06,1.01),'iron')
        r.gem(leg,(s*.52,6.93,-3.94),(1.68,1.78,.74))
        r.loft(leg,['plate','trim','iron'],[(s*.56,9.67,-.52,4.11,4.54),
               (s*.56,10.98,-1.06,4.7,6.93),(s*.56,11.48,-1.21,4.83,7.74),
               (s*.56,12,-1.21,4.86,7.76)],True)
    return r


def mite():
    """A ten-legged burrower carrying a crest of seven shard housings and a three-way sting."""
    r=Rig('endermite')
    r.joint('body')
    spine=[(0,16.49,-6.09,9.62,7.44),
           (0,15.68,-2.96,11.51,8.71),
           (0,15.41,.16,12.82,9.92),
           (0,15.48,3.06,12.54,9.28),
           (0,15.96,5.92,10.53,8.02),
           (0,16.19,8.72,8.35,6.41),
           (0,15.48,11.35,5.82,5.52)]
    for i,(x,y,z,w,h) in enumerate(spine):
        parent='segment_'+str(i-1) if i else 'body'
        seg=r.joint('segment_'+str(i),parent,vec((x,y,z), spine[i-1] if i else (0,0,0),-1))
        r.loft(seg,['ink','deep','iron'],[(0,0,-2.48,w*.57,h*.62), (0,0,-1.3,w*.89,h*.86),
               (0,0,.83,w*.88,h*.87),(0,0,2.49,w*.62,h*.68)])
        r.loft(seg,['trim','plate','hide'],[(0,-.38,-1.86,w*.77,h*.74),
                (0,-.42,-1.09,w,h),(0,-.1,.99,w*.95,h*.87),(0,-.16,1.93,w*.73,h*.68)])
        crest=r.joint('crest_'+str(i),seg,(0,-.37*h,0))
        altitude=5.86-abs(2-i)*.69
        r.loft(crest,['glint','crest','iron'],[(0,-altitude,3.08,.15,.19),
            (0,-altitude*.63,1.57,2.35,1.72),(0,-1.61,.16,3.61,2.41),(0,.28,-.32,4.37,2.98)],True)
        r.taper(crest,'glow',(0,-1.17,-1.61),(0,-altitude+.19,2.86),.93,.51,.14)
        for s,_ in SIDES:
            r.taper(seg,'crest',(s*1.18,-h*.49,-.88),(s*w*.36,-h*.43,.65),.63,.83,1.49)
            r.taper(seg,'glow',(s*w*.38,-h*.44,-.82),(s*w*.48,-h*.31,.11),.52,.86,.51)
            r.taper(seg,'trim',(s*w*.46,-h*.24,-.27),(s*w*.57,-h*.11,2.42),1.62,2.19,.27)
            r.taper(seg,'gem',(s*w*.49,-h*.18,-.6),(s*w*.48,h*.12,.52),.69,.58,.44)
    for s,side in SIDES:
        for i,j in enumerate((0,1,2,4,5)):
            _,y,z,w,h=spine[j]
            shift=(i-2)*1.29
            hip=r.joint('leg_'+side+'_'+str(i),'segment_'+str(j),(s*w*.39,1.28,.06))
            r.path(hip,['iron','crest'],[(0,0,0,1.89),(s*2.1,-.53,shift*.54,1.72),
                   (s*3.52,-1.59,shift,1.16)])
            knee=r.joint('knee_'+side+'_'+str(i),hip,(s*3.52,-1.59,shift))
            height=24-(y+1.28-1.59)
            r.gem(knee,(0,.11,0),(2.53,3.78,2.64),'trim')
            r.gem(knee,(s*.77,.21,-.57),(1.59,2.07,1.38))
            r.path(knee,['plate','iron','glint'], [(0,0,0,1.82),
                    (s*1.57,height*.41,shift*.3,1.2),(s*1.97,height-1.86,shift*.49,.87),
                    (s*1.49,height-.03,shift*.54,.13)],1.16)
    head=r.joint('head','segment_0',(0,.18,-2.59))
    r.loft(head,['hide','plate','deep'],[(0,.58,-5.61,4.61,4.07),
             (0,-.17,-3.46,8.74,6.38),(0,-.13,-.49,9.94,7.74),(0,-.05,2.51,7.34,6.41)])
    r.loft(head,['glint','crest','iron'],[(0,-.87,-6.61,.66,1.73),
          (0,-2.73,-4.61,3.12,1.48),(0,-4.26,-1.14,5.04,1.48),(0,-3.57,1.74,3.85,1.41)])
    r.gem(head,(0,-3.01,-4.96),(2.36,3.8,2.08),'gem')
    r.gem(head,(0,-3.27,-5.71),(1.37,2.69,1.28),'glow')
    for s,side in SIDES:
        r.taper(head,'ink',(s*.56,.17,-5.84),(s*4.37,-1.47,-3.49),2.31,1.98,2.52)
        r.taper(head,'glow',(s*.97,.28,-6.33),(s*4.39,-1.52,-4.02),.84,1.64,1.15)
        r.gem(head,(s*2.15,-.27,-5.96),(.81,1.64,.81),'core')
        for j in range(2):
            r.gem(head,(s*(4.21+.38*j),.48+j*.25,-3.64+j*1.56),(.95,1.47,.98))
        r.taper(head,'trim',(s*1.1,-.74,-6.15),(s*4.03,-2.47,-3.96),.72,.74,1.15)
        antenna=r.joint('antenna_'+side,head,(s*3.27,-2.54,-1.71))
        r.path(antenna,['iron','trim','glint'],[(0,0,0,1.73),(s*1.26,-2.53,-1.27,1.03),
               (s*3.64,-4.58,-1.09,.68),(s*4.42,-6.57,-3.32,.11)])
        r.gem(antenna,(s*3.76,-5.18,-1.76),(1.24,1.74,1.42))
        jaw=r.joint('jaw_'+side,head,(s*3.23,1.65,-2.53))
        r.loft(jaw,['crest','plate'],[(0,-.07,-2.38,2.7,2.69),
               (s*1.22,.08,-1.08,3.47,3.31),(s*.73,.27,.82,2.51,2.43)])
        r.path(jaw,['plate','trim','glint','bone'],[(0,0,0,2.45),
                  (s*2.06,.72,-3.18,2.87),(s*1.42,.37,-5.38,2.08),
                  (-s*.26,-.08,-6.53,1.55),(-s*2.13,-.71,-6.84,.14)],.8)
        r.path(jaw,['gem','glow'],[(s*1.89,-.71,-2.77,1.21),
               (s*1.51,-.71,-5.28,.85),(-s*.31,-.69,-6.63,.17)])
        r.taper(jaw,'bone',(s*.91,.24,-4.86),(-s*.88,-.51,-4.46),1.23,1.17,.06)
        r.taper(head,'crest',(s*1.22,1.13,-4.59),(s*.63,3.25,-6.49),1.38,1.16,.08)
    for s,label in ((-1,'right'),(0,'center'),(1,'left')):
        tail=r.joint('tail_'+label,'segment_6',(s*1.25,-.54,1.47))
        r.path(tail,['iron','trim','crest','glint'],[(0,0,0,1.91),
               (s*1.85,-1.32,2.28,1.75), (s*2.39,-2.34,3.21,1.19),
               (s*2.55,-4.14,4.77,1.59),(s*3.7,-7.58+abs(s)*1.55,5.15,.09)])
        r.gem(tail,(s*2.53,-4.4,4.09),(1.16,2.4,1.24))
    return r


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('styles', nargs='*', metavar='hero')
    for key in parser.parse_args().styles or STYLES:
        publish(key)
