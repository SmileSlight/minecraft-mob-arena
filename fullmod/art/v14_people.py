"""Original articulated armour for the eight upright v14 recruits.

Run from fullmod with 'py -B art/v14_people.py'. Each style owns its bind mesh,
painted atlas and matching emissive pass. No reference images are required.
The six carrier joints are split at runtime by MultiJointHumanoidRig. The
quiver, cape and detached armour flaps deliberately keep their own pivots.
"""
from __future__ import annotations

import argparse
from itertools import product
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image

from costume_shapes import SIDES, Shape
from hero_costumes import ASSETS, DENSITY, faces, pack_bones, visual_bounds

# Ground fabric / enamel / raised trim / secondary fabric / face / iris /
# recess / leather / magical enamel / bone / highlight / patina.
SWATCHES = {
    "evoker":          "163f38 285455 c99448 3e9281 708782 ffc33c 101d25 603c28 f98a1c f5e3bd fff5b0 338978",
    "illusioner":      "292052 4f4295 e2ac54 9166d8 8492ac 89fbff 130f2f 553050 37d4fc e4e6fe edffff 248fb7",
    "witch":           "372343 372047 d5a14d 9e2d63 839b6a c2ff56 180f27 613943 f23994 e8d6ab feffe0 54bd8d",
    "bogged":          "324b2b 3d6641 abc060 728a3a d1ceb0 fc8cff 151b22 614134 c649f2 f2e9be fff4fa 54b274",
    "parched":         "88361f 9c6134 f8c151 c87833 dabc80 fff486 2f1c23 643326 f66b22 ffdf9f fffcdf 32bdbd",
    "vindicator":      "77162b 455365 b3cbda d03540 879299 ff5923 161827 51332b fb3027 e4dbc2 fffff0 6387a1",
    "husk":            "ad4d2b 677255 c98543 b69b68 966046 ffa544 2f201e 5f3526 ff6f1b e8c58b fef4b0 42ac94",
    "zombie_villager": "165456 337779 e6b55d a13039 729453 95ff9a 10282b 784830 42e2a9 f6e5ae fff2d4 36ab9a",
}
C, P, T, S, M, E, D, L, A, B, H, X = range(12)
HEAD, BODY = "head", "body"
UNIT = np.array(list(product((-.5, .5), repeat=3)))
ANGLES = math.pi / 180


def matrix(x=0, y=0, z=0):
    """X, then Y, then Z, just like ModelPart."""
    a, b, c = (n * ANGLES for n in (x, y, z))
    i, j, k = math.cos(a), math.cos(b), math.cos(c)
    l, m, n = math.sin(a), math.sin(b), math.sin(c)
    return np.array([[j*k, l*m*k-i*n, i*m*k+l*n],
                     [j*n, l*m*n+i*k, i*m*n-l*k],
                     [-m,  l*j,       i*j]])


class Costume(Shape):
    def __init__(self, style):
        super().__init__((96, 60))
        self.style = style
        self.bone(HEAD)
        self.bone(BODY)
        for s, side in SIDES:
            self.bone(side + "_arm", offset=(s * 5, 2, 0))
            self.bone(side + "_leg", offset=(s * 1.9, 12, 0))

    def _volume(self, bone, material, points, uv):
        # UVs on a texel grid keep the atlas filter from leaking across edges.
        dims = np.maximum(2, np.rint(np.array(uv) * DENSITY)) / DENSITY
        center = points.mean(axis=0)
        bucket = self.bones[bone]
        idx = str(len(bucket["boxes"]))
        self.center(bone, material, *center, *dims)
        bucket.setdefault("corners", {})[idx] = points.round(4).tolist()

    def block(self, bone, material, x, y, z, w, h, d, *, rot=(0, 0, 0), top=1, base=1, lean=(0, 0)):
        """Faceted volume with different cross-sections at top and bottom."""
        pts = UNIT * (w, h, d)
        for j, mul in enumerate((top, base)):
            mask = UNIT[:, 1] == (-.5 if not j else .5)
            pts[mask, 0] *= mul
            pts[mask, 2] *= mul
            if not j:
                pts[mask, 0] += lean[0]
                pts[mask, 2] += lean[1]
        self._volume(bone, material, pts @ matrix(*rot).T + (x, y, z), (w, h, d))

    def link(self, bone, material, start, end, width, depth=None, tip=1):
        """Taper along a segment, using the front plane for the wide face."""
        axis = np.subtract(end, start)
        span = np.linalg.norm(axis)
        axis = axis / span
        right = np.cross(axis, [0, 0, 1] if abs(axis[2]) < .98 else [0, 1, 0])
        right /= np.linalg.norm(right)
        depth = width if depth is None else depth
        pts = UNIT * (width, span, depth)
        pts[UNIT[:, 1] > 0] *= (tip, 1, tip)
        pts = pts @ np.stack((right, axis, np.cross(right, axis))) + np.add(start, end) / 2
        self._volume(bone, material, pts, (width, span, depth))

    def disc(self, bone, material, pos, radius, height, *, inner=.03, top=1, count=8,
             rot=(0, 0, 0), shift=(0, 0), stretch=1):
        """Annular crown, brim or coin made from watertight tapered sectors."""
        r = matrix(*rot)
        for i in range(count):
            a = (i + UNIT[:, 0]) * (2 * math.pi / count)
            high = UNIT[:, 1] < 0
            d = np.where(UNIT[:, 2] < 0, radius, inner) * np.where(high, top, 1)
            pts = np.stack((np.sin(a)*d + shift[0]*high, UNIT[:, 1] * height,
                            -np.cos(a)*d*stretch + shift[1]*high), axis=1)
            self._volume(bone, material, pts @ r.T + pos,
                         (radius * 2 * math.sin(math.pi / count), height, radius-inner))

    def jewel(self, bone, x, y, z, scale=1, color=A, edge=T, back=False):
        f = 1 if back else -1
        for i, (c, w, h) in enumerate(((D, 1.73, 1.73), (edge, 1.51, 1.51), (color, 1.04, 1.04))):
            self.block(bone, c, x, y, z+f*i*.17*scale, w*scale, h*scale, .37*scale, rot=(0, 0, 45))
        self.block(bone, H, x-.1*scale, y-.14*scale, z+f*.54*scale,
                   .38*scale, .42*scale, .12*scale, rot=(0, 0, 45))


def body(g, *, armor=P, trousers=C, coat=False, slim=False, stocky=False, bone=False):
    """Separate shoulder, cuff, fingers and boots; leave the weapon socket clear."""
    width = 8.15 if stocky else 6.65 if slim else 7.5
    limb = 3.85 if stocky else 2.55 if slim else 3.28
    b = g.block
    b(BODY, D, 0, .45, 0, 3, 2.3, 2.8)
    b(BODY, armor, 0, 3.62, .05, width, 7.6, 4.2, base=.85, top=1.03)
    b(BODY, C if not bone else D, 0, 9.3, 0, width-.2, 5.85, 4.18, top=.84)
    b(BODY, D, 0, 10.1, 0, width+.4, 1.76, 4.64)
    b(BODY, L, 0, 10.05, 0, width+.55, 1.37, 4.77)
    b(BODY, T, 0, 10.05, -2.44, 1.94, 1.57, .58)
    b(BODY, D, 0, 10.05, -2.71, 1.44, 1.09, .28)
    b(BODY, T, .56, 10.05, -2.91, 1.26, .26, .23)
    for s, side in SIDES:
        arm, leg = side+"_arm", side+"_leg"
        u = s * (.62 if stocky else .39)
        for k in range(3):
            b(BODY, T, s*(1.6+.79*k), 10.05, -2.44, .3, .3, .14, rot=(0, 0, 45))
        b(BODY, L, 3.2*s, 10.09, .45, 1.57, 2.7, 2.94, base=.94)
        b(BODY, T, 3.2*s, 9.5, .45, 1.67, .4, 3, base=.98)
        if bone:
            for offset in (-.55, .55):
                b(arm, M, u+offset, 3.08, 0, 1, 6.73, 1.58, rot=(0, 0, offset*3))
            b(arm, M, u, 7.91, 0, 1.62, 4.94, 1.62, top=1.16)
        else:
            b(arm, armor, u, 2.32, 0, limb, 7.9, 3.55, top=1.14, base=.95)
            b(arm, C, u, 7.9, 0, limb, 4.4, 3.35, base=.92)
        b(arm, D, u, 5.77, .12, limb*.94, 1.29, 3.27)
        b(arm, L, u, 8.02, 0, limb+.23, 3.93, 3.57, base=.88)
        b(arm, P, u, 7.9, -1.6, limb-.1, 3.5, .81, base=.74)
        for y in (6.58, 9.2):
            b(arm, T, u, y, 0, limb+.33, .42, 3.95, base=.98)
        b(arm, X, u, 7.93, -2.05, 1, 1, .27, rot=(0, 0, 45))
        b(arm, D, u*.4, 10.59, .29, 2.74, 2.48, 2.8, base=.95)
        for i in range(3):
            b(arm, M if bone else L, u*.4+(i-1)*.91, 10.94, -1.05, .82, 1.77, 1.13,
              base=.79, rot=(-7, 0, (i-1)*-3))
        b(arm, M if bone else L, u*.4-s*1.26, 10.27, -.71, .85, 1.68, 1.17, rot=(-34, 0, 0))
        thigh = 2.98 if slim else 3.53
        b(leg, trousers, 0, 2.97, 0, thigh, 6.67, 3.78, base=.8)
        b(leg, M if bone else D, 0, 7.98, .08, thigh*.67, 4.94, 2.7)
        b(leg, L, 0, 8.19, 0, thigh*.93, 4.86, 3.42, base=.82)
        b(leg, P, 0, 7.99, -1.42, thigh*.91, 4.04, 1.36, base=.58)
        b(leg, D, 0, 11.02, -.57, thigh*1.03, 1.94, 4.53)
        b(leg, L, 0, 10.79, -.64, thigh, 1.49, 4.79, top=.88)
        b(leg, P, 0, 10.91, -2.11, thigh+.08, .95, 2.04, top=.84)
        b(leg, T, 0, 10.88, -3.09, thigh*.67, .29, .22)
        for y in (6.51, 9.54):
            b(leg, T if y < 7 else L, 0, y, -.15, thigh*.93, .43, 3.95)
        b(leg, T, 0, 5.57, -1.84, 1.42, 1.42, .48, rot=(0, 0, 45))
        if coat:
            # Split hem keeps each side on its own thigh while walking.
            b(leg, C, 0, 2.13, .1, 3.73, 5.4, 4.23, base=1.12, top=.92)
            b(leg, S, s*1.23, 2.87, -2.14, .63, 5.66, .26, rot=(0, 0, -s*3))
            b(leg, T, 0, 4.58, -2.2, 3.79, .31, .22)
            b(leg, T, s*1.98, 2.47, -1.51, .26, 4.47, .49, rot=(0, 0, -s*5))


def face(g, *, nose=True, skull=False, mask=False):
    b = g.block
    surface = B if mask else M
    # For circular hats stop the temple volumes below the brim.
    cap = g.style in ("witch", "zombie_villager")
    if cap:
        b(HEAD, surface, 0, -2.96, .33, 6.7, 5.23, 6.31, base=.88)
        b(HEAD, D, 0, -5.68, 0, 5.39, 2.18, 5.07, top=.62)
    else:
        b(HEAD, surface, 0, -4.1, .41, 6.82, 7.47, 6.54, base=.88, top=1.04)
    b(HEAD, D, 0, -3.77, -2.92, 6.26, 2, .79)
    b(HEAD, surface, 0, -5.05 if cap else -5.86, -3.11, 6.78, .97 if cap else 2.5, 1.01, top=1.05)
    for s, _ in SIDES:
        b(HEAD, surface, s*2.36, -2.3, -2.91, 1.88, 1.45, 1.13, rot=(0, 0, s*-13), base=.63)
        b(HEAD, D, s*1.67, -3.82, -3.22, 2.47, 1.53, .6, rot=(0, 0, -s*10))
        b(HEAD, E, s*1.59, -3.86, -3.55, 1.54, .71, .18, rot=(0, 0, -s*12))
        b(HEAD, H, s*1.46, -3.87, -3.68, .46, .76, .11, rot=(0, 0, s*4))
        b(HEAD, T if mask else (M if skull else D), s*1.61, -4.58, -3.51, 3.22, .66, .74, rot=(0, 0, -s*14))
        if not skull:
            b(HEAD, surface, s*3.43, -3.19, .08, .87, 2.01, 1.24, rot=(0, 0, 11*s), base=.66)
            b(HEAD, T, s*3.52, -2.05, -.18, .51, .59, .45, rot=(0, 0, 45))
    if nose:
        b(HEAD, M, 0, -3.26, -3.89, 1.2, 3.7, 1.44, top=.64, rot=(-16, 0, 0))
        b(HEAD, P if mask else L, 0, -1.78, -4.42, 1.42, .96, 1.56, base=.8, rot=(-15, 0, 0))
    if skull:
        b(HEAD, D, 0, -2.71, -3.12, 1.02, 1.34, .82, top=.14)
        b(HEAD, D, 0, -1.36, -2.83, 4.91, 1.4, 1.02)
        for i in range(-2, 3):
            b(HEAD, B, i*.81, -1.65, -3.32, .73, .81, .63, base=.78)
            b(HEAD, M, i*.82, -.79, -3.26, .67, .56, .61, top=.77)
    else:
        b(HEAD, D, 0, -1.02, -3, 3.43, .68, .64)
    b(HEAD, surface, 0, -.52, -2.41, 4.6, .97, 1.96, base=.7)


def tails(g, fabric, trim, *, length=15, split=.2):
    """Swinging pennants pivot from the shoulder blades behind the legs."""
    for s, side in SIDES:
        bone = g.bone('ornament_'+side, BODY, (s*2.04, .8, 2.66), (11, 0, -s*5))
        g.block(bone, fabric, 0, length/2, 0, 4.26, length, .68, base=.93,
                lean=(-s*split, 0))
        g.block(bone, trim, s*1.81, length/2, .38, .35, length, .16)
        g.block(bone, trim, 0, length-.42, .39, 4, .52, .17)
        g.block(bone, trim, 0, length+1.02, 0, 3.99, 2.18, .54, base=.12)
        g.jewel(bone, 0, length-2.48, .41, .85, back=True)


def shoulders(g, shell, trim, *, size=1, rows=2):
    for s, side in SIDES:
        arm = side + "_arm"
        for i in range(rows):
            y = (i * 1.19)-.3
            x = (.58+.11*i)*s
            w = size * (4.92 - i*.23)
            g.block(arm, shell, x, y, 0, w, 2.02, w*1.09, top=.79, rot=(0, 0, -6*s))
            g.block(arm, trim, x+.06*s, y+.81, -.02, w+.21, .39, w*1.14, rot=(0, 0, -6*s))
        g.jewel(arm, .7*s, -.08, -2.62*size, .73)


def quiver(g, wood, shaft, feather):
    b = g.block
    q = g.bone("quiver", BODY, (-1.9, 3.18, 3.87), (8, -4, -28))
    b(q, wood, 0, 0, 0, 3.85, 9.52, 2.8, base=.78)
    for v in (-4.31, -3.28, 3.84):
        b(q, T, 0, v, 0, 4.01 if v < 0 else 3.41, .56, 2.94)
    for i in range(4):
        x, y, z = .82*(i-1.5), -8.23 + .44 * (i % 3), .67*(1-2*(i%2))
        b(q, shaft, x, (y-4)/2, z, .23, -y-4, .23)
        for s, _ in SIDES:
            b(q, feather, x+s*.24, y+.92, z, .38, 1.75, .32, base=.27, rot=(0, 0, s*9))
    g.jewel(q, 0, -.58, 1.34, 1.05, back=True)


def vial(g, bone, x, y, z, color, r=1):
    b = g.block
    b(bone, color, x, y, z, 1.47*r, 1.55*r, 1.47*r, base=.81, rot=(0, 30, 0))
    b(bone, X, x, y-.91*r, z, 1.47*r, .46*r, 1.47*r, top=.46, rot=(0, 30, 0))
    b(bone, H, x-.13*r, y-.09*r, z-.86*r, .24*r, .69*r, .18*r)
    b(bone, T, x, y-1.22*r, z, 1.08*r, .39*r, 1.08*r)
    b(bone, L, x, y-1.55*r, z, .77*r, .41*r, .77*r)


def evoker(g):
    """Fang hierophant. Four interlocking antlers; an ivory-bound codex."""
    body(g, armor=C, coat=True)
    face(g, mask=True)
    b, link = g.block, g.link
    tails(g, C, B, length=15)
    shoulders(g, P, T)
    b(HEAD, P, 0, -6.92, .44, 7.38, 3.42, 7.12, top=.83)
    b(HEAD, T, 0, -5.63, .34, 7.6, .61, 7.67)
    b(HEAD, P, 0, -2.86, 3.56, 6.87, 5.16, 1.23, base=.69)
    g.jewel(HEAD, 0, -4, 4.13, .92, back=True)
    b(HEAD, B, 0, -6.77, -3.7, 2.73, 4.27, .77, top=.08)
    g.jewel(HEAD, 0, -6.11, -4.03, .86)
    for s, side in SIDES:
        link(HEAD, T, (s*2.56, -8.73, .12), (0, -8.73, -2.81), .37)
        link(HEAD, T, (s*2.56, -8.73, .12), (0, -8.73, 3.1), .37)
        link(HEAD, B, (s*2.46, -5.26, 4.11), (s*1.08, -.84, 4.14), .72, .51, tip=.16)
        for i, z in enumerate((-2, 1.65)):
            a = (s*3.38, -5.52, z)
            j = (s*(5.38-i*.36), -7.31, z-.34)
            k = (s*(5.15-i*1.32), -10.56+i*.88, z+.62)
            link(HEAD, T, a, j, 1.77, 1.83, tip=.9)
            link(HEAD, B, j, k, 1.65, 1.05, tip=.06)
        link(HEAD, B, (s*2.88, -2.5, -3.62), (s*1.39, .4, -4.29), .75, .93, tip=.12)
        # Serrated ivory fans on both shoulders
        for i in range(3):
            x = (i*.79+.29)*s
            link(side+"_arm", B, (x, -.28, .57), (x*1.55, -3.11-i*.43, 1.77),
                 1.24, 1.72, tip=.05)
            b(BODY, S, (2.87-.53*i)*s, 3.72, -2.32, .48, 8, .39, rot=(0, 0, 13*s))
        link(BODY, B, (s*3.23, .53, -2.62), (s*.57, 5.88, -2.77), 1.13, .5, tip=.21)
        for i in range(4):
            b(BODY, T, s*(.87+.41*i), 8.7-.3*i, -2.49, .35, .54, .35, rot=(0, 0, 45))
    g.jewel(BODY, 0, 3.15, -2.72, 1.3)
    book = g.bone("codex", BODY, (0, 4.81, 4.89), (10, 0, 0))
    b(book, L, 0, 0, 0, 5.31, 7.2, 1.67)
    b(book, B, 0, 0, .31, 5.57, 6.89, 1.29)
    b(book, P, 0, 0, 1, 5.92, 7.56, .43)
    for s, _ in SIDES:
        b(book, T, s*2.7, 0, 1.29, .46, 7.65, .39)
        b(book, T, 0, 3.54*s, 1.29, 5.9, .46, .39)
        link(book, B, (1.6*s, 1.04, 1.37), (1.16*s, -2.18, 1.37), 1.13, .43, tip=.08)
    g.jewel(book, 0, .3, 1.61, 1.07, back=True)


def illusioner(g):
    """Prismatic stage archer with an eye fan and twin broken half-masks."""
    body(g, slim=True, coat=True)
    b, link = g.block, g.link
    tails(g, P, T, length=11.46)
    shoulders(g, S, T, size=.94)
    face(g, nose=False, mask=True)
    b(HEAD, P, 0, -6.6, .04, 7.94, 3.38, 7.7, top=.77)
    b(HEAD, T, 0, -5.57, 0, 8.13, .45, 7.93)
    b(HEAD, C, 0, -3.41, 3.42, 7.36, 5.84, 1.41)
    b(HEAD, P, 0, -6.83, 3.38, 7.41, 3.03, 1.21, top=.8)
    b(HEAD, P, 0, -8.24, 0, 6.86, .62, 6.67, top=.87)
    b(HEAD, T, 0, -8.63, .16, 1.79, .35, 1.79, rot=(0, 45, 0))
    b(HEAD, A, 0, -8.94, .16, 1.21, .34, 1.21, top=.67, rot=(0, 45, 0))
    g.jewel(HEAD, 0, -4.26, 4.21, .79, back=True)
    for s, _ in SIDES:
        link(HEAD, T, (s*3.71, -2.31, 4.27), (0, -4.24, 4.27), .45)
        link(HEAD, S, (s*3.18, -8.58, -1.91), (0, -8.58, .18), .64)
        b(HEAD, S, s*3.59, -4.2, .68, 1.07, 5.88, 5.72, base=.87)
        b(HEAD, C, 2.47*s, -2.22, -3.46, 1.91, 2.44, .68, base=.16, rot=(0, 0, 11*s))
        link(HEAD, T, (.2*s, -3.07, -3.78), (3.76*s, -3.52, -3.78), .39, .35)
        link(HEAD, B, (2.92*s, -3.67, -3.66), (4.61*s, -5.44, -3.65), 1.12, .46, tip=.17)
        for i in range(3):
            u = (s*(2.73+.54*i), -5.46, 1.42+i*.86)
            v = (s*(4.32+1.13*i), -10.76+1.53*i, 1.18+i*1.59)
            link(HEAD, C, u, v, 1.62, .64, tip=.23)
            link(HEAD, T, np.add(u, (0, 0, -.35)), np.add(v, (0, 0, -.34)), .34, .28, tip=.67)
            g.jewel(HEAD, v[0]*.93, v[1]+.75, v[2]-.47, .55, color=A)
        for j in range(4):
            b(BODY, P if j%2 else S, s*(2.73-j*.53), 1.57+j*1.77, -2.46, 1.9, 1.92, .44, rot=(0, 0, 45))
    g.jewel(HEAD, 0, -6.42, -4.02, 1.2)
    b(HEAD, C, 0, -1.54, -3.51, 3.6, 2.75, .68, base=.32)
    b(HEAD, T, 0, -2.48, -3.93, 3.02, .35, .4, base=.56)
    g.jewel(BODY, 0, 2.54, -2.88, 1.39)
    quiver(g, S, T, A)


def witch(g):
    """Hanging vials, a bent travelling hat with a rose and a pair of braids."""
    b, link = g.block, g.link
    body(g, slim=True, coat=True, armor=C)
    shoulders(g, C, S, size=.89)
    face(g)
    tails(g, S, T, length=16.17)
    b(HEAD, P, 0, -3.41, 3.07, 7.35, 5.97, 1.64, base=.94)
    for i in range(-3, 4):
        b(HEAD, S if i%2 else C, i, -2.44, 3.86, 1.2, 5.43-.54*abs(i), .82, base=.23)
    brim = g.bone("brim", HEAD, (0, -5.91, .27), (3, -5, 3))
    g.disc(brim, D, (0, .26, 0), 7.37, .55, count=12, stretch=.86)
    g.disc(brim, T, (0, -.01, 0), 7.48, .28, count=12, stretch=.86)
    g.disc(brim, P, (0, -.44, 0), 7.54, .79, top=.64, count=12, stretch=.86)
    g.disc(brim, S, (0, -1.56, 0), 4.84, 1.78, top=.78, stretch=.88)
    g.disc(brim, C, (0, -3.8, 0), 3.79, 3.16, shift=(1.23, .31), top=.51, stretch=.88)
    g.disc(brim, P, (1.23, -6.34, .31), 1.98, 2.07, shift=(2.06, .64), top=.42)
    link(brim, C, (3.16, -7.26, .94), (5.47, -6.08, 1.31), 1.6, 1.8, tip=.1)
    g.jewel(brim, 0, -1.7, -3.94, 1.18, color=E)
    for i in range(6):
        th = i*math.pi/3
        b(brim, A if i%2 else S, 3.61+math.sin(th)*.86, -1.67+math.cos(th)*.86, -2.82,
          .91, 1.5, .98, rot=(0, 0, -i*60))
    g.jewel(brim, 3.61, -1.67, -3.42, .62, color=E)
    for s, _ in SIDES:
        b(HEAD, P, 3.65*s, -3.11, .18, 1.33, 4.47, 5.98, base=.84)
        for i in range(5):
            b(HEAD, P if i%2 else S, (3.54+.16*(-1)**i)*s, -2.34+i*.85, -2.51-i*.18,
              1.21, 1.41, 1.26, rot=(0, 0, 30*s*(-1)**i))
        b(HEAD, T, 3.58*s, 1.91, -3.34, 1.23, .46, 1.32)
        b(BODY, S, s*1.63, 4.15, -2.29, 1.52, 8.21, .38, rot=(0, 0, s*18))
    g.jewel(BODY, 0, 4.41, -2.74, 1.38, color=E)
    for i, c in enumerate((A, X, E, A)):
        vial(g, BODY, (i-1.5)*1.97, 9.59, -3.23, c, .94)
    # At top-down distance the flask remains visible between the skirts.
    pack = g.bone("flask", BODY, (0, 5.81, 5.24), (7, 0, -14))
    g.disc(pack, D, (0, .12, 0), 3.26, 3.45, top=1.12)
    g.disc(pack, T, (0, -1.64, 0), 3.74, .54)
    g.disc(pack, A, (0, -2.02, 0), 3.35, .33, top=.93)
    g.disc(pack, T, (0, 1.85, 0), 3.29, .34)
    g.jewel(pack, 0, 0, 3.59, 1, color=A, back=True)
    for x, y in ((-1.4, -2.62), (.3, -2.85), (1.52, -2.45)):
        b(pack, E, x, y, .4, .92, .92, .91, rot=(13, 24, 42))


def ribs(g):
    for i in range(5):
        y = 1.6+i*1.23
        for s, _ in SIDES:
            x = s*(3.36-.13*i)
            g.link(BODY, M, (.32*s, y, -2.36), (x, y-.38, -1.75), .76, .74)
            g.link(BODY, M, (x, y-.38, -1.75), (x, y-.27, 1.48), .64, .73)
    g.block(BODY, B, 0, 4.13, -2.18, .82, 6.66, .77, base=.56)


def fungus(g, bone, point, scale, tilt, cap, spots=True):
    """A four-step under-cap and six radial vents."""
    x, y, z = point
    rot = matrix(0, 0, tilt)
    b = g.block
    b(bone, M, x, y, z, 1.16*scale, 2.54*scale, 1.16*scale, base=.8, rot=(0, 0, tilt))
    for dy, c, w, h, t in ((-1.01, X, 3.87, .57, 1.17), (-1.82, cap, 4.92, 1.08, .62),
                             (-2.47, cap, 2.95, .54, .42)):
        pos = rot @ (0, dy*scale, 0) + point
        g.disc(bone, c, pos, w*.5*scale, h*scale, top=t, count=6, rot=(0, 0, tilt))
    if spots:
        for j in range(5):
            a = j * 2*math.pi/5
            pos = rot @ (np.array([1.37*math.cos(a), -2.26, 1.37*math.sin(a)])*scale) + point
            b(bone, E, *pos, .66*scale, .46*scale, .66*scale, rot=(0, 0, tilt))


def bogged(g):
    """The marsh hunter grows spores on its hood, arrowheads and bow shoulder."""
    body(g, armor=D, bone=True, slim=True)
    ribs(g)
    face(g, nose=False, skull=True)
    b, link = g.block, g.link
    quiver(g, C, B, A)
    b(HEAD, P, 0, -6.66, .29, 7.94, 3.49, 7.81, top=.86)
    b(HEAD, S, 0, -5.5, -.05, 8.13, .95, 7.77)
    b(HEAD, C, 0, -3.08, 3.41, 6.89, 5.46, 1.63)
    for i in range(-3, 4):
        length = (4.2, 6.2, 5.3)[i % 3]
        link(HEAD, S if i%2 else P, (i, -5.64, 4.11),
             (i+.23, -5.64+length, 4.65), 1.71, 1.15, tip=.14)
        b(HEAD, E if i%3 == 0 else X, i, -4.73+i%3, 4.73, .38, .41, .47, rot=(0,0,45))
    for s, side in SIDES:
        b(HEAD, C, 3.56*s, -3.38, .12, 1.43, 5.11, 6.64, base=.76)
        for i in range(4):
            length = 2.55 + .78 * ((i + s + 2) % 3)
            link(HEAD, S if i%2 else P, (s*(3.61+.2*i), -5.82, -2.53+i*1.5),
                 (s*(4.41+.12*i), -5.82+length, -2.21+i*1.5), 1.44, 1.18, tip=.11)
        for i in range(3):
            b(HEAD, S if i%2 else P, s*(.75+1.23*i), -5.71-(i%2)*.38, -3.84,
              1.62, 2.26-i*.21, 1.38, base=.35, rot=(0, 0, s*20))
        # Split moss tassels move with the original cloth anchors.
        for i in range(3):
            strand = g.bone(f"hip_kelp_{s}_{i}", BODY, (s*(3.17+.46*i), 8.46, -1.61+1.83*i),
                            (i*12-9, 0, -s*13))
            b(strand, S if i%2 else P, 0, 2.57, 0, 1.43, 6.3+i, .78, base=.14)
            b(strand, E, 0, 1.4, -.38, .45, .52, .22, rot=(0, 0, 45))
        arm = side+'_arm'
        b(arm, C, .45*s, .4, 0, 3.99, 2.85, 4.55, top=.82)
        for i in range(5):
            link(arm, S if i%2 else P, (s*(i*.6-.88), -.59, -1.83),
                 (s*(i*.79-1.15), 2.28+(i%3)*.83, -2.5), 1.26, .69, tip=.08)
        b(arm, A, s*.44, 8.3, -2.09, .46, 1.82, .32, rot=(0, 0, 35*s))
    fungus(g, HEAD, (-1.97, -8.54, -.81), 1.23, -18, P)
    fungus(g, HEAD, (2.13, -8.03, -.16), .89, 18, A)
    fungus(g, HEAD, (.51, -8.46, 2.35), .56, 12, S, False)
    fungus(g, "left_arm", (1.7, -.85, .14), .91, 31, P)
    fungus(g, "right_arm", (-1.33, -1, .21), .59, -34, A, False)
    g.jewel(BODY, 0, 3.21, -2.44, .85, color=A, edge=S)
    link(BODY, L, (-2.68, 0, -2.41), (3.16, 7.1, -2.66), .72, .51)
    for i in range(4):
        b(BODY, A if i%2 else E, -2.4+i*1.53, .84+i*1.79, -2.83, .5, .5, .41, rot=(0, 0, 45))


def parched(g):
    """An antique desert sun dial crowns the dry archer."""
    body(g, armor=D, bone=True, slim=True)
    ribs(g)
    face(g, nose=False, skull=True)
    b, link = g.block, g.link
    quiver(g, C, T, X)
    shoulders(g, P, T, size=.87, rows=1)
    b(HEAD, T, 0, -6.45, .23, 7.67, 3.21, 7.69, top=.78)
    b(HEAD, C, 0, -2.94, 3.64, 6.84, 5.61, 1.39, base=1.14)
    for i in range(-2, 3):
        b(HEAD, T if not i%2 else S, 1.2*i, -3.21, 4.38, .43, 4.15, .33)
    for i in range(3):
        b(BODY, C if i!=1 else T, 0, .52+i*.58, .2, 8.32-i*.25, 1.37, 5.55-i*.13,
          rot=(0, 0, (-1)**i*6))
    for i in range(3):
        b(HEAD, C if i % 2 else S, 0, -6.31-i*.72, .2, 8.19-.47*i, 1.45, 7.8-.36*i,
          rot=(0, 0, -7+i*8), top=.88)
    for s, side in SIDES:
        b(HEAD, C, s*3.66, -3.26, .63, 1.29, 6.23, 5.94, base=.83)
        link(HEAD, T, (s*3.16, -5.84, -3.46), (s*4.35, .76, -2.89), 1.31, .92, tip=.46)
        for i in range(4):
            b(HEAD, X if i%2 else P, s*(3.48+i*.18), -4.81+1.06*i, -3.72+.05*i,
              1.11-.076*i, .45, .44, rot=(0, 0, s*4))
        # A rising fan of sun rays can be read from above.
        for i in range(4):
            a = (.2+i*.32)*s
            u = (4.16*math.sin(a), -5.92-3.2*math.cos(a), .71)
            v = (7.02*math.sin(a), -5.92-5.47*math.cos(a), 1.22)
            link(HEAD, T, u, v, 1.28, 1.04, tip=.1)
            link(HEAD, A, np.add(u, (0, 0, -.51)), np.add(v, (0, 0, -.14)), .42, .24, tip=.1)
        for i in range(4):
            b(side+"_leg", M, 0, i*1.06+.47, .05, 3.16-i*.14, 1.03, 3.96, rot=(0, 0, s*8))
        scarf = g.bone(f"scarf_0_{s}", BODY, (s*2.63, 1.84, 2.48), (21+s*7, s*18, s*-11))
        b(scarf, C, 0, 6.53, 0, 2.7, 13.6, .64, base=.48)
        b(scarf, T, 0, 8.53, .29, 1.52, .64, .18)
        b(scarf, X, 0, 9.31, .29, 1.37, .43, .18)
    g.disc(HEAD, T, (0, -7.13, -3.98), 1.77, .49, rot=(90, 0, 0))
    g.disc(HEAD, A, (0, -7.13, -4.25), 1.29, .41, rot=(90, 0, 0))
    g.jewel(HEAD, 0, -7.13, -4.58, .78, color=E)
    b(HEAD, T, 0, -3.05, -3.7, 1.41, 3.5, .97, base=.17, rot=(-23, 0, 0))
    g.jewel(BODY, 0, 2.18, -2.78, 1.19, color=X)


def vindicator(g):
    """Iron wolf captain. Braided beard, comb helm, one heavy axe-side guard."""
    body(g, stocky=True)
    shoulders(g, P, T, size=1.17)
    tails(g, C, T, length=12.76)
    face(g)
    b, link = g.block, g.link
    b(HEAD, P, 0, -6.41, .36, 7.94, 3.48, 7.78, top=.84)
    b(HEAD, T, 0, -5.15, .08, 8.31, .75, 8.31, top=.97)
    b(HEAD, D, 0, -8.01, .3, 2.14, .77, 7.19)
    for i in range(3):
        b(HEAD, P, 0, -3.97+i*1.45, 3.89-i*.13, 7.14-i*.28, 1.86, 1.09, top=.96)
        for s, _ in SIDES:
            b(HEAD, T, s*(2.72-.14*i), -3.73+i*1.45, 4.46-i*.13, .48, .42, .31)
            b(HEAD, S, s*(1.61+i*.48), -7.94, .34, .21, .68, 6.73)
    for i in range(9):
        b(HEAD, C if i%2 else S, 0, -8.45-.76*math.sin(i*.41), -3.01+i*.92, 1.43,
          2.1+math.sin(i*.43), 1.06, top=.6, lean=(0, 1.28))
    for s, side in SIDES:
        b(HEAD, P, 3.51*s, -3.21, .41, 1.38, 5.16, 5.83, base=.77)
        b(HEAD, T, 3.44*s, -3.48, -2.81, 1.08, 4.13, 1.01, base=.52, rot=(0, 0, -s*13))
        for i in range(3):
            b(HEAD, T, s*(1.13+i*.99), -5.27, -4.08, .45, .46, .41, rot=(0, 0, 45))
            b(HEAD, L if i!=2 else D, s*(.55+.79*i), -.46-i*.33, -3.57, 1.19, 3.33, 1.65,
              base=.74, rot=(0, 0, -s*6))
        link(HEAD, D, (s*.65, -1.14, -4.37), (s*2.92, -.09, -4.12), .92, .67, tip=.45)
        for i in range(3):
            b(HEAD, T if i == 1 else L, s*1.64, .88+.71*i, -3.65,
              1.16, .98, 1.02, rot=(0, 0, 20*(-1)**i))
        arm = side + "_arm"
        for i in range(5):
            b(arm, B if i%2 else M, s*(i*.86-1.03), -.56, -.84, 1.2, 3.46+i%2, 3.69, base=.39,
              rot=(-24, 0, 9*s))
        for i in range(3):
            b(arm, T, s*2.47, 6.97+i*.87, 0, 1.28, .53, 1.33, rot=(0, 0, 8*s))
        for i in range(3):
            b(BODY, X if i==0 else P, 1.91*s, 2.87+i*1.37, -2.19,
              3.91-i*.24, 1.44, 1.32, rot=(0, 0, -s*14))
        link(BODY, T, (s*3.37, 4.23, -2.92), (s*.32, 6.06, -2.92), .5, .48)
        link(BODY, L, (s*3.66, 1.08, -2.89), (-s*2.93, 7.37, -3.05), .89, .48)
    g.jewel(HEAD, 0, -5.79, -4.11, .88, color=S)
    g.jewel(BODY, 0, 4.46, -3.39, 1.2, color=S)
    for i in range(3):
        b("left_arm", T, 2.49, -1.91, 1.57*i-1.53, 1.24, 3.61-i*.24, 1.33, top=.08, lean=(1.4, 0))
    standard = g.bone("standard", BODY, (0, 4.33, 4.02), (9, 0, 0))
    b(standard, D, 0, 1.2, 0, 5.04, 7.2, .73, base=.77)
    b(standard, S, 0, 1.1, .42, 4.62, 6.9, .49, base=.77)
    for s, _ in SIDES:
        link(standard, T, (s*1.84, -1.71, .85), (-s*1.15, 3.71, .85), .57, .34)
    g.jewel(standard, 0, 1, .96, .77, color=E, back=True)


def husk(g):
    """Bronze shrine guardian with a green-oxidized scarab and bare claws."""
    body(g, armor=M, trousers=C)
    face(g, nose=False, skull=True)
    b, link = g.block, g.link
    b(HEAD, D, 0, -6.39, .24, 7.56, 3.1, 7.48)
    for i in range(3):
        b(HEAD, S if i%2 else P, 0, -4.01+1.23*i, 3.47, 6.97, 1.55, 1.28,
          rot=(0, 0, 4+2*i))
        b(HEAD, C, 1.47-i, -9.05, .17, .84, .72, 6.52, rot=(0, -23, 0))
    for i in range(4):
        b(HEAD, S if i != 1 else B, 0, -5.73-i*.87, .14,
          8.08-i*.35, 1.41, 7.99-.25*i, top=.9, rot=(0, 0, 8-4*i))
    for i in range(3):
        b(BODY, S if i!=1 else M, 0, 1.6+i*1.24, .01, 8.27-.16*i, 1.35, 4.54,
          rot=(0, 0, -9))
    b(HEAD, T, 0, -6.57, -4, 1.09, 3.38, 1.01, rot=(0, 0, 7), top=.7)
    g.jewel(HEAD, .22, -6.83, -4.52, 1.03, color=X)
    link(BODY, C, (-3.38, .37, -2.66), (3.16, 7.21, -2.47), 2.89, .56)
    link(BODY, T, (-3.41, 1.84, -2.91), (1.53, 7.24, -2.82), .49, .41)
    link(HEAD, C, (-3.16, -2.51, -4.04), (3.19, -.21, -4.04), 1.23, .68)
    for s, side in SIDES:
        b(HEAD, T, s*3.77, -3.36, .18, .89, 5.97, 6.01, base=.7)
        for i in range(3):
            b(HEAD, X, s*3.76, -4.11+i*1.14, -2.36, .94, .57, 1.32)
        arm = side + "_arm"
        for i in range(3):
            b(arm, X if i==1 else T, s*.56, -.58+i*.99, .04, 4.51-.38*i, 1.25, 4.67,
              rot=(0, 0, -s*12), top=.8)
        for i in range(4):
            b(arm, S if i % 2 else B, s*.41, 2.33+i*.96, .08, 3.78-.07*i, .92, 3.97, rot=(0, 0, s*10))
        for i in range(3):
            x = (i-1)*.88+s*.17
            link(arm, T, (x, 11, -1.52), (x, 12.98, -1.56), .74, .97, tip=.69)
            link(arm, B, (x, 12.84, -1.56), (x, 13.49, -2.72), .55, .61, tip=.11)
        for i in range(2):
            strip = g.bone(f"ragged_skirt_{side}_{i}", BODY, (s*(2.16+i), 10.45, -2.57+i*.81),
                           (-22+i*6, 0, -s*(15+i*11)))
            b(strip, C if i==0 else S, 0, 3.1, 0, 1.93, 7.82-i*1.1, .41, base=.21)
            b(strip, T, 0, 3.99, -.25, 1.12, .38, .23)
        # Stylised metal wings in relief, wrapping around the back.
        for i in range(5):
            link(BODY, X if i % 2 else T, (s*1.06, 2.16+i*.89, 3.62),
                 (s*(5.75-i*.48), 1.6*i-.25, 3.39), 1.54, .92, tip=.23)
    g.disc(BODY, P, (0, 3.93, 2.79), 2.46, 1.8, rot=(90, 0, 0))
    g.jewel(BODY, 0, 3.93, 3.91, 1.74, color=A, back=True)
    g.jewel(BODY, 0, 3.51, -3.16, 1.13, color=X)


def zombie_villager(g):
    """The caravan doctor carries an emerald ledger and a field dispensary."""
    body(g, armor=C, coat=True)
    face(g)
    b, link = g.block, g.link
    g.disc(HEAD, S, (0, -6.97, .14), 4.73, 3.6, top=.75, count=10, stretch=.91)
    g.disc(HEAD, T, (0, -5.57, .14), 4.87, .7, count=10, stretch=.91)
    g.disc(HEAD, C, (0, -8.83, .14), 3.66, .51, count=10, stretch=.91)
    b(HEAD, H, 0, -9.18, .17, 4.68, .34, 1.13)
    b(HEAD, H, 0, -9.19, .18, 1.13, .4, 4.68)
    g.jewel(HEAD, 0, -6.41, -4.07, .83, color=A)
    b(HEAD, L, 0, -3.86, 3.48, 6.41, .78, .49)
    b(HEAD, T, 0, -3.84, 3.81, 1.52, 1.17, .31)
    b(HEAD, P, 0, -3.83, 3.99, 1.05, .72, .22)
    link(HEAD, T, (2.26, -9.02, .08), (4.7, -7.33, .17), .41)
    link(HEAD, T, (4.7, -7.47, .17), (4.71, -4.09, .27), .28)
    b(HEAD, S, 4.7, -3.82, .29, 1.13, 2.18, 1.11, top=.25)
    for s, side in SIDES:
        g.disc(HEAD, T, (s*1.81, -3.71, -3.95), 1.33, .41, inner=1.02, rot=(90, 0, 0))
        link(HEAD, T, (3.08*s, -3.88, -3.91), (3.71*s, -3.36, -.11), .32)
        b(HEAD, M, 2.09*s, -1.34, -3.46, 1.13, .55, .56, rot=(0, 0, s*17))
        b(HEAD, B, 1.09*s, -.91, -3.41, .39, .53, .43)
        arm = side + "_arm"
        b(arm, B, .44*s, .63, 0, 3.97, 4.97, 4.48, top=.89)
        b(arm, S, .51*s, 2.71, 0, 4.09, .61, 4.61)
        b(arm, D, 2.42*s, .24, 0, .47, 2.11, 2.11, rot=(45, 0, 0))
        b(arm, A, 2.59*s, .25, 0, .48, 1.47, 1.47, rot=(45, 0, 0))
        link(BODY, B, (s*2.29, .01, -2.42), (s*.78, 7.01, -2.54), 1.64, .42)
        link(BODY, T, (s*3.1, .04, -2.66), (s*1.66, 7.11, -2.74), .42, .26)
    # The green merchant's necklace and bandolier remain visible in attacks.
    g.jewel(BODY, 0, 5.42, -3.17, 1.28, color=A)
    for i, c in enumerate((A, E, S)):
        vial(g, BODY, -2.14+1.8*i, 9.96, -3.26, c, .92)
    bag = g.bone("medicine_case", BODY, (0, 5.36, 3.21), (4, 0, 0))
    b(bag, L, 0, 0, 1.05, 7.63, 8.5, 4.07, top=.91)
    b(bag, P, 0, -1.92, 1.43, 7.71, 3.62, 4.48)
    b(bag, T, 0, -.28, 1.48, 7.77, .37, 4.73)
    for s, _ in SIDES:
        b(bag, D, s*2.5, .25, 3.64, .81, 8.4, .45)
        b(bag, T, s*2.5, .78, 3.82, 1.17, 1.48, .41)
        b(bag, L, s*2.5, .81, 4.03, .7, .9, .25)
        b(bag, S, s*2.58, -4.31, 1.59, .77, 2.66, 2.65)
    b(bag, B, 0, -4.31, 1.6, 8.96, 2.36, 2.36, rot=(13, 0, 0))
    g.jewel(bag, 0, -.45, 3.97, 1.44, color=A, back=True)


RECIPES = {f.__name__: f for f in (evoker, illusioner, witch, bogged, parched, vindicator, husk, zombie_villager)}


def paint(mesh, pieces, style):
    """Bake shaped highlights and trim directly onto the cube nets at 4× density."""
    colors = np.array([list(bytes.fromhex(h)) for h in SWATCHES[style].split()], dtype=np.float32)
    height, width = mesh["height"]*DENSITY, mesh["width"]*DENSITY
    mat = np.full((height, width), D, dtype=np.int32)
    light = np.full_like(mat, .68, dtype=np.float32)
    glint = np.zeros_like(light)
    for u, v, w, h, d, c in pieces:
        # Paint the gutter too so pixel rounding never samples another material.
        x0, y0 = u*DENSITY-1, v*DENSITY-1
        x1, y1 = int((u+2*(w+d))*DENSITY)+1, int((v+h+d)*DENSITY)+1
        mat[y0:y1, x0:x1] = c
        for _, ox, oy, dx, dy, _, illumination in faces(0, 0, 0, w, h, d):
            x0, y0 = int((u+ox)*DENSITY), int((v+oy)*DENSITY)
            x1, y1 = x0+int(dx*DENSITY), y0+int(dy*DENSITY)
            light[y0:y1, x0:x1] = illumination**.48
            if x1-x0 >= 3 and y1-y0 >= 3:
                glint[y0:y1, x0] = .1
                glint[y0:y1, x1-1] = -.07
                glint[y1-1, x0:x1] = -.14
                glint[y0, x0:x1] = .21
            if x1-x0 >= 8 and y1-y0 >= 6:
                glint[y0+1, x0+1:x1-1] = -.13
                if c in (S, C, L, B):
                    glint[y1-3, x0+1:x1-1:3] = .26
    y, x = np.indices(mat.shape, dtype=np.int32)
    rng = np.random.default_rng(300 + list(SWATCHES).index(style))
    fleck = rng.standard_normal(mat.shape).astype(np.float32)
    chips = rng.standard_normal((height//4, width//4)).astype(np.float32)[y//4, x//4]
    gleam = np.mod(x*2-y, 29)
    metal = (mat == T) | (mat == P)
    glaze = (mat == A) | (mat == E) | (mat == X)
    weave = (mat == S) | (mat == C)
    stripe = np.maximum(0, 1.0-abs(gleam-14)/4.0)
    light += glint + .039*fleck + .049*chips
    light += metal*(.24*stripe - .084 + .077*np.sin(.36*y))
    light += glaze*(.18*stripe + .09*np.cos(.31*x+.27*y))
    light += weave*(.08*((x+y)%4 == 1) - .055*((x-y)%5 == 0) + .039*np.cos(.79*x))
    light += (mat == L)*(.094*np.cos(.8*y+.17*x) - .06*(chips < -.82))
    light += ((mat == M) | (mat == B))*(.035*np.sin(.46*x+.24*y) + .022*chips)
    rgb = colors[mat] * light[:, :, None]
    rgb += (metal*stripe*19 + glint*23)[:, :, None]
    # A separate pass only for jewels/irises, leaving the silhouette dark.
    em = np.zeros((height, width, 4), dtype=np.uint8)
    lit = (mat == A) | (mat == E)
    rgb = np.clip(rgb, 0, 255).astype(np.uint8)
    em[lit, :3] = rgb[lit]
    em[mat == A, 3] = 135
    em[mat == E, 3] = 234
    return Image.fromarray(rgb), Image.fromarray(em)


def bake(style):
    g = Costume(style)
    RECIPES[style](g)
    mesh, pieces = pack_bones(g.bones)
    bounds = visual_bounds(mesh["bones"])
    mesh["visualBounds"] = bounds
    mesh["previewScale"] = round(min(1, 28/max(b-a for a, b in zip(*bounds))), 5)
    for name, bone in mesh["bones"].items():
        # Degenerate corners can yield non-finite normals or flipped facets in-game.
        for points in bone["corners"].values():
            p = np.array(points)
            for i in range(8):
                frame = np.stack([p[i | bit] - p[i & ~bit] for bit in (4, 2, 1)])
                if np.linalg.det(frame) <= 0:
                    raise ValueError(f"{style}/{name}: folded surface")
    rgb, glow = paint(mesh, pieces, style)
    return mesh, rgb, glow


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("styles", nargs="*")
    parser.add_argument("--output", type=Path, default=ASSETS)
    args = parser.parse_args()
    models = args.output / "costume_expansion"
    textures = args.output / "textures/entity/costume"
    models.mkdir(exist_ok=True, parents=True)
    textures.mkdir(exist_ok=True, parents=True)
    for style in args.styles or RECIPES:
        m, base, glow = bake(style)
        (models / (style+".json")).write_text(json.dumps(m, separators=(",", ":"))+"\n", encoding="utf-8")
        base.save(textures / (style+".png"))
        glow.save(textures / (style+"_emissive.png"))
        count = sum(len(row["boxes"]) for row in m["bones"].values())
        print(style, count, base.size, m["visualBounds"])


if __name__ == "__main__":
    main()
