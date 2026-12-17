"""Build the five arcane costumes. Run with py -B art/v14_magic.py.

All forms are authored in bone-local, Y-down model pixels. The material nets are
painted directly at atlas density, without external meshes or texture sources.
"""

import json
from math import ceil, cos, dist, pi, sin, sqrt, tau

from PIL import Image, ImageColor

from hero_costumes import (
    ASSETS, DENSITY, costume_faces, monster_metadata, pack_bones, render_passes,
    surface_properties,
)


SIDES = ((1, "left"), (-1, "right"))
ORIGIN = (0, 0, 0)


def add(a, b, scale=1):
    return tuple(i + j * scale for i, j in zip(a, b))


def norm(v):
    d = sqrt(sum(x*x for x in v))
    return tuple(x / d for x in v)


def cross(a, b):
    return (a[1]*b[2] - a[2]*b[1], a[2]*b[0] - a[0]*b[2], a[0]*b[1] - a[1]*b[0])


class Costume:
    def __init__(self, name, colors, *, human=False, translucent=None):
        self.name = name
        self.colors = {key: ImageColor.getrgb("#" + color) for key, color in colors.items()}
        self.human = human
        self.alpha = translucent or {}
        self.bones = {}
        self.joint("body", None, ORIGIN)
        if human:
            self.joint("head", None, ORIGIN)
            self.joint("hat", "head", ORIGIN)
            for side, label in SIDES:
                self.joint(label + "_arm", None, (side*5, 2, 0))
                self.joint(label + "_leg", None, (side*1.9, 12, 0))

    def joint(self, name, parent, pivot):
        if name in self.bones or (parent and parent not in self.bones):
            raise ValueError((parent, name))
        self.bones[name] = dict(parent=parent, offset=pivot, rotation=ORIGIN, boxes=[])
        return name

    def shape(self, joint, material, vertices):
        # Preserving the true centre in the UV proxy box lets the articulated
        # humanoid baker partition shoulders, elbows and wrists correctly.
        b = self.bones[joint]
        v = [[round(x, 4) for x in pt] for pt in vertices]
        centre = [sum(axis)/8 for axis in zip(*v)]
        size = [max(1, ceil(max(dist(v[i], v[i | axis]) for i in range(8))))
                for axis in (4, 2, 1)]
        xyz = [round(c - s/2, 4) for c, s in zip(centre, size)]
        b.setdefault("corners", {})[str(len(b["boxes"]))] = v
        b["boxes"].append([material, *xyz, *size])

    def beam(self, joint, material, start, end, width, depth, tip=1, axis=(0, 0, 1)):
        """Taper along local Y, with the broad face normal constrained by axis."""
        y = norm(add(end, start, -1))
        if abs(sum(i*j for i, j in zip(y, axis))) > .985:
            axis = (0, 1, 0) if abs(y[1]) < .9 else (1, 0, 0)
        x = norm(cross(y, axis))
        z = cross(x, y)
        tw, td = tip if isinstance(tip, tuple) else (tip, tip)
        self.shape(joint, material, [
            add(add(p, x, sx*w*.5), z, sz*d*.5)
            for sx in (-1, 1)
            for p, w, d in ((start, width, depth), (end, width*tw, depth*td))
            for sz in (-1, 1)
        ])

    def block(self, joint, material, x, y, z, w, h, d, tip=1):
        self.beam(joint, material, (x, y-h/2, z), (x, y+h/2, z), w, d, tip)

    def gem(self, joint, material, x, y, z, w, h, d):
        for sign in (-1, 1):
            self.beam(joint, material, (x, y, z), (x, y+sign*h/2, z), w, d, .085)

    def ring(self, joint, material, y, radius, thickness, height, *, sides=8, ratio=1, phase=0):
        """A regular prismatic collar with flush bevels at the segment joins."""
        for i in range(sides):
            # +X runs tangentially, +Z radially.
            self.shape(joint, material, [
                (r * scale * sin(a), y+dy, r * scale * cos(a))
                for a in (phase+(i-.5)*tau/sides, phase+(i+.5)*tau/sides)
                for dy, scale in ((-height/2, 1), (height/2, ratio))
                for r in (radius-thickness*.5, radius+thickness*.5)
            ])

    def save(self):
        mesh, _ = pack_bones(self.bones)
        monster_metadata(mesh)
        luminous = [k for k in self.colors if k.startswith("lit")]
        properties = surface_properties(self.bones, self.alpha,
                                        bone_emissive={k:luminous for k in self.bones})
        if self.human:
            del mesh["rig"]
        else:
            mesh["renderPasses"] = render_passes(self.bones, properties)

        directory = ASSETS / "costume_expansion"
        directory.mkdir(exist_ok=True)
        atlas = Image.new("RGBA", (mesh["width"]*DENSITY, mesh["height"]*DENSITY))
        glow = Image.new("RGBA", atlas.size) if self.human else None
        for name, bone in mesh["bones"].items():
            for index, row in enumerate(bone["boxes"]):
                material = self.bones[name]["boxes"][index][0]
                alpha, lit = properties[name][index]
                color = self.colors[material]
                for face, (_, u, v, w, h, _, _) in enumerate(costume_faces(bone, index, row)):
                    rect = ((row[0]+u)*DENSITY, (row[1]+v)*DENSITY, w*DENSITY, h*DENSITY)
                    self.paint(atlas, rect, color, alpha, material, index*31 + face*17, lit)
                    if lit and glow is not None:
                        x, y, w, h = rect
                        glow.paste(atlas.crop((x, y, x+w, y+h)), (x, y))
        path = ASSETS / "textures/entity/costume"
        atlas.save(path / (self.name + ".png"))
        if glow is not None:
            glow.save(path / (self.name + "_emissive.png"))
        (directory / (self.name + ".json")).write_text(
            json.dumps(mesh, separators=(",", ":")) + "\n", encoding="utf8")
        print(self.name, len(self.bones), sum(len(b["boxes"]) for b in self.bones.values()),
              mesh["visualBounds"], atlas.size)

    def paint(self, atlas, rect, rgb, alpha, material, seed, lit):
        ox, oy, w, h = rect
        pixels = atlas.load()
        for y in range(h):
            for x in range(w):
                u, v = (x+.5)/w, (y+.5)/h
                edge = min(x, y, w-x-1, h-y-1)
                noise = ((x*13 + seed) ^ (y*21 + x//3)) % 11 - 5
                if lit:
                    tone = 21 * (1 - abs(u*2-1)) - 13*v
                elif material.startswith("wood"):
                    grain = (x + round(1.3*sin(.25*y+seed)) + seed) % 8
                    tone = (-29, -12, 13, 10, 5, -1, -4, 6)[grain] + noise
                elif material.startswith("mist"):
                    tone = 12*sin(11*u + v*7 + seed) + 17*sin(4*u - 8*v)
                elif material.startswith("pearl"):
                    tone = 10*sin(v*18+u*5) + 8*cos(u*8+seed) + 5*sin(.9*(x+y))
                elif material.startswith("cloth"):
                    tone = 3 * ((x-y)%3 - 1) + 8*sin(10*u + 2*v + seed)
                else:
                    tone = 18*cos(4.6*u + .9*v + seed) + noise
                if not lit:
                    tone += 12 - 19*v
                    if not edge:
                        tone += 15 if x == 0 or y == 0 else -21
                pixels[ox+x, oy+y] = tuple(max(0, min(255, round(c+tone))) for c in rgb) + (alpha,)


def shulker():
    """A two-part reliquary. The eye is suspended between floating amethyst petals."""
    m = Costume("shulker", dict(ink="1d1434", metal="41245f", violet="693999",
                                pearl="9561ce", rim="ddb8ff", gold="da9347",
                                lit_amber="ffcf58", lit_iris="fff4bb", lit_rune="d489ff"))
    lid = m.joint("lid", "body", (0, 7, 0))
    shell = m.joint("shell", "body", (0, 18, 0))
    head = m.joint("head", "body", (0, 12, -.65))
    # The two collars are cones with their brighter rims facing inwards.
    for part, side in ((lid, -1), (shell, 1)):
        m.block(part, "metal", 0, 0, 0, 10, 4.1, 10, 1.13 if side < 0 else .91)
        m.ring(part, "ink", -2.15*side, 6.25, 2.65, .92)
        m.ring(part, "gold", -2.45*side, 7.38, .65, .37)
        m.ring(part, "violet", 0, 6.18, 2.65, 3.92, ratio=1.12 if side < 0 else .85)
        for i in range(8):
            a = i*tau/8
            def pt(r, dy):
                return (sin(a)*r, side*dy, -cos(a)*r)
            normal = pt(1, 0)
            m.beam(part, "pearl", pt(7.45, -1.78), pt(5.83, 2.55), 5.6, 1.24,
                   (.72, .88), normal)
            m.beam(part, "metal", pt(7.97, -1.72), pt(6.7, 1.73), 3.2, .64,
                   (.09, .62), normal)
            m.beam(part, "lit_rune", pt(8.35, -1.68), pt(7.44, .47), 1.14, .33,
                   (.13, .45), normal)
            m.beam(part, "rim", pt(5.95, 2.44), pt(3, 3.19), 3.75, .67,
                   (.4, .48), (0, 1, 0))
    # Top-down silhouette: an eight-pointed compass with a garnet in the middle.
    m.ring(lid, "gold", -3.21, 2.57, .71, .75)
    m.gem(lid, "pearl", 0, -3.52, 0, 4.17, 3.25, 4.17)
    m.gem(lid, "lit_amber", 0, -4.42, 0, 2.93, 2.14, 2.93)
    for i in range(4):
        a = (i+.5)*tau/4
        start = (sin(a)*3, -3.18, cos(a)*3)
        end = (sin(a)*7.1, -4.6, cos(a)*7.1)
        m.beam(lid, "gold", start, end, 1.52, 1.13, .09, (0, 1, 0))
        m.beam(lid, "rim", add(start, (0, -.56, 0)), end, .55, .36, .1, (0, 1, 0))
    m.ring(shell, "metal", 3.27, 3.88, 2.49, .83, ratio=.84)
    m.block(shell, "gold", 0, 3.71, 0, 5.25, .53, 5.25)
    m.block(head, "ink", 0, 0, 0, 8.3, 5, 7.4, (.94, 1))
    m.block(head, "gold", 0, .05, -3.85, 7.65, 3.76, 1.25, (.9, 1))
    m.block(head, "ink", 0, .05, -4.43, 7.05, 2.87, .49)
    m.gem(head, "lit_amber", 0, .04, -4.72, 5.65, 3.5, .89)
    m.block(head, "ink", 0, .02, -5.16, 1.38, 2.19, .35)
    m.block(head, "lit_iris", -.24, -.4, -5.34, .54, .87, .29)
    for sign, side in SIDES:
        g = m.joint("guard_" + side, "body", (sign*6.43, 12.55, 0))
        m.beam(g, "metal", (0, -2.85, .45), (sign*1.32, 3.6, -.6), 1.91, 5.31, .73)
        m.gem(g, "gold", sign*1.04, -.01, -2.6, 2.46, 5.62, 1.68)
        m.gem(g, "lit_rune", sign*1.12, -.03, -3.28, 1.48, 3.89, .94)
        m.beam(g, "pearl", (sign*1.37, -.01, .48), (sign*4.15, -4.79, 1.21),
               2.5, 2.61, .13)
    return m


def breeze():
    """Copper wind-diviner carrying three independent coils of slipstream."""
    m = Costume("breeze", dict(metal="263951", copper="bd6a45", sun="ffd38e",
                               azure="4383a9", mist="88c7da", pearl="ceeff5",
                               lit_air="91fffd", lit_eye="ffffe9", lit_wave="76e9f8"),
                translucent={"mist":170, "lit_wave":200})
    head = m.joint("head", "body", (0, .75, -.76))
    m.block(head, "metal", 0, -.95, 0, 6.4, 5.47, 5.85, .83)
    m.block(head, "azure", 0, -3.43, .4, 5.2, 2.31, 4.5, 1.28)
    m.block(head, "copper", 0, .79, -2.45, 3.8, 2.42, 1.54, .47)
    m.gem(head, "lit_air", 0, .87, -3.22, 1.23, 2.32, .85)
    for sign, side in SIDES:
        # Mask facets sweep into a crest whose tips point opposite the gaze.
        m.beam(head, "lit_eye", (sign*.39, -.65, -3.06), (sign*2.56, -1.21, -3),
               .79, .52, (.58, .91))
        m.beam(head, "sun", (0, -1.23, -3.27), (sign*3.81, -2.64, -2.86), .72, .63, .78)
        m.beam(head, "pearl", (sign*1.38, -2.53, -2.24), (sign*4.20, -5.12, .37), 2.65, 2.94, .43)
        m.beam(head, "mist", (sign*3.47, -4.67, .12), (sign*4.75, -6.35, 5),
               1.55, 1.14, .18, (0, 1, 0))
        m.beam(head, "copper", (sign*2.25, .22, -1.65), (sign*4.17, -2.4, .86), 2.55, 2.4, .55)
        m.beam(head, "lit_air", (sign*3.2, -.23, -2.66), (sign*5.51, -2.78, .47),
               .44, 1.18, .15)
        m.beam(head, "pearl", (sign*2.25, -.19, .96), (sign*5.02, -1.81, 6.12), 2.15, 1.95, .15, (0, 1, 0))
        arm = m.joint("arm_"+side, "body", (sign*5.48, 5.95, -.74))
        m.beam(arm, "copper", (-sign*.61, -.87, .25), (sign*1.82, .51, .52), 2.8, 3.7, .93)
        m.beam(arm, "sun", (-sign*.74, -.92, -1.18), (sign*2.51, .95, -1.17), .59, .68, .41)
        m.beam(arm, "mist", (sign*1.51, .82, .1), (sign*2.35, 4.1, -.72), 1.45, 1.57, 1.45)
        m.beam(arm, "metal", (sign*2.29, 3.52, .09), (sign*1.34, 5.14, -2.62), 2.55, 2.36, .82)
        m.beam(arm, "copper", (sign*2.79, 3.27, .13), (sign*1.91, 5.07, -2.58), 2.48, 2.05, .81)
        m.beam(arm, "lit_air", (sign*1.42, 4.98, -2.76), (sign*.44, 6.10, -6.45), 1.86, .79, .08, (0, 1, 0))
    m.beam(head, "pearl", (0, -3.37, -1.5), (0, -7.43, 2.45), 3.92, 3.1, .32)
    m.beam(head, "lit_air", (0, -3.81, -2.83), (0, -7.59, 2.69), 1.23, 1.14, .17)
    core = m.joint("core", "body", (0, 7.38, 0))
    m.ring(core, "copper", -3.05, 3.94, 1.71, 1.25, ratio=.84)
    m.ring(core, "sun", -3.73, 4.28, .75, .41)
    m.gem(core, "lit_eye", 0, -.2, 0, 3.83, 7.22, 3.81)
    m.gem(core, "mist", 0, -.3, 0, 5.66, 9.67, 5.64)
    # Open spiral seams reveal the energy core. Both lips taper to fine blades.
    for n, (y, radius, pitch) in enumerate(((8.3, 5.53, 4.0), (13.24, 4.92, -3.77), (18.61, 3.17, 5.44))):
        ring = m.joint("vortex_"+str(n), "body", (0, y, 0))
        for j in range(2):
            for i in range(12):
                def flow(t):
                    a = n + j*pi + t*4.24
                    r = radius*(1.21-.39*t)
                    return (r*sin(a), (t-.5)*pitch, r*cos(a))
                p, q = flow(i/12), flow((i+1)/12)
                scale = lambda t: .13 + .87*sin(pi*t/12)
                thickness = 2.54 * scale(i)
                m.beam(ring, "mist" if j else "azure", p, q, thickness, .95,
                       (scale(i+1)/scale(i), .98), norm((p[0], 0, p[2])))
                m.beam(ring, "pearl" if j else "lit_wave", add(p,(0,-thickness*.46,0)),
                       add(q,(0,-1.17*scale(i+1),0)), .32, 1.04, .94, norm((p[0], 0, p[2])))
            m.gem(ring, "sun", *flow(.41), .92, 1.8, .92)
    # Keep the combat "body" socket level with the chest, not down by the tail.
    m.gem("body", "copper", 0, 8.02, -3.62, 2.53, 4.21, 1.21)
    m.gem("body", "lit_air", 0, 7.97, -4.22, 1.36, 2.84, .76)
    m.gem("vortex_2", "lit_wave", 0, .49, 0, 1.58, 6.41, 1.57)
    return m


def creaking():
    """A lightning-split elder, with exposed sap and a broken antler on one side."""
    m = Costume("creaking", dict(wood_char="2c272e", wood_dark="58463e", wood="94877b",
                                 wood_pale="c8bfb0", wood_tip="e9e0c5", moss="6b7150",
                                 lit_ember="ff6a19", lit_gold="ffe38b", coal="431f1a"),
                human=True)
    h = "head"
    m.block(h, "wood_char", 0, -3.74, .26, 6.08, 7.46, 5.81, (.68, .78))
    m.block(h, "coal", 0, -3.45, -2.35, 4.82, 4.53, 1, .69)
    m.gem(h, "lit_ember", 0, -4.47, -3.03, .89, 4.21, .64)
    m.gem(h, "lit_gold", 0, -4.3, -3.36, .47, 2.18, .33)
    for sign, side in SIDES:
        # The high and low forks are intentionally asymmetric.
        high = sign == 1
        m.beam(h, "wood_pale", (sign*1.33, -6.81, -2.41), (sign*3.38, -3.38, -2.82),
               2.54, 1.72, (.49, .63))
        m.beam(h, "wood", (sign*3.26, -4.8, -1.26), (sign*1.27, -.18, -2.34),
               2.14, 3, (.39, .44))
        m.beam(h, "wood_tip", (sign*2.58, -2.85, -3.01), (sign*.93, -.19, -3.21),
               .78, .88, .19)
        m.beam(h, "lit_ember", (sign*.55, -2.94, -2.98), (sign*2.57, -3.84, -3.08),
               1.06, .63, .67)
        m.beam(h, "lit_gold", (sign*.72, -3.09, -3.35), (sign*1.51, -3.43, -3.46),
               .48, .29, .88)
        for i in range(3):
            m.beam(h, ["wood","wood_pale","wood_tip"][i],
                   (sign*(.41 + .93*i), -1.02, 1.29),
                   (sign*(.75 + 1.0*i), -8.75 + i*.54, 2.02-.26*i),
                   1.72, 1.43, (.78, 1.43))
        root = (2.31*sign, -6.01, -.04)
        knee = (4.11*sign, -8.52, .78)
        tine = (6.42*sign, -9.58, 1.13)
        m.beam(h, "wood", root, knee, 2.07, 2, .68)
        m.beam(h, "wood_pale", knee, tine, 1.46, 1.32, .66)
        m.beam(h, "wood_tip", tine, (sign*6.76, -12.38 if high else -10.14, .83),
               1, 1.03, .24 if high else .92)
        m.beam(h, "wood_tip", knee, (sign*3.53, -11.53 if high else -11.1, 1.38),
               1.03, 1.15, .33)
        m.beam(h, "moss", (3.26*sign, -7.24, .59), (4.93*sign, -6.1, 2.65),
               .79, .91, .32)
        m.gem(h, "lit_ember", sign*5, -8.8, 0, .7, 1.6, .75)
    m.beam(h, "wood_tip", (0, -5.69, -1.24), (.67, -9.6, -.61), 2.32, 2.32, (.26, .49))
    m.beam(h, "wood_dark", (.32, -6.28, 1.79), (-1.47, -10.23, 3.81), 1.01, .84, .27)
    m.block("body", "wood_char", 0, 3.76, 0, 8.22, 7.72, 4.68, (.63, .83))
    m.block("body", "wood_dark", 0, 9.48, 0, 4.66, 5.73, 3.37, (1.44, 1.21))
    for z in (1, -1):
        m.gem("body", "coal", 0, 3.92, z*2.43, 4, 6.7, 1.85)
        m.gem("body", "lit_ember", 0, 3.92, z*2.81, 2.91, 5.37, 1.78)
        m.gem("body", "lit_gold", 0, 4.04, z*3.25, 1.43, 3.21, 1.27)
        # The heart sits between broken ribs visible from either team camera.
        for sign, _ in SIDES:
            for i in range(3):
                m.beam("body", "wood_pale" if i%2 == 0 else "wood",
                       (sign*(3.84-i*.31), .5+i*1.84, z*1.6),
                       (sign*(1.04+sin(i*1.62)*.68), 2.99+i*1.72, z*2.89),
                       1.41, 1.47, (.6, .58))
            m.beam("body", "wood", (sign*1.84, 7.82, z*1.27), (sign*3.44, 12.64, z*1.98),
                   1.73, 1.53, .62)
            m.beam("body", "lit_ember", (sign*1.84, 7.83, z*1.87),
                   (sign*.82, 10.55, z*1.98), .34, .21, .27)
    for s, side in SIDES:
        arm, leg = side+"_arm", side+"_leg"
        m.beam(arm, "wood_dark", (0,-1.43,0), (s*.46,6.54,.34), 3.48, 3.58, .69)
        m.beam(arm, "wood_pale", (s*.61,6.11,.31), (s*.41,10.04,-.47), 3.21, 3.42, .77)
        m.beam(arm, "wood_dark", (s*.39,9.31,-.46), (s*.31,11.33,-1.11), 2.84, 2.34, .94)
        m.beam(arm, "wood_pale", (s*.19,1.71,-.67), (s*2.83,-2.43,.46), 3.81, 3.64, .42)
        m.beam(arm, "wood", (s*1.06,2.51,1.24), (s*3.18,-3.45 if s == 1 else -1.43,2.48),
               2.18, 2.36, .29)
        m.beam(arm, "lit_ember", (s*2.44,-.25,-.99), (s*1.84,5.8,-.73), .41, .51, .37)
        m.gem(arm, "moss", s*2.06, .78, 1.59, 1.79, 3.4, 1.89)
        m.gem(arm, "lit_gold", s*.41, 7.8, -1.72, 1.33, 2.82, .61)
        for i in range(3):
            m.beam(arm, "wood_tip" if i == 1 else "wood", (s*(i-.69),10.46,-1.12),
                   (s*(i*1.33-1.06),13.33 + .94*(i==1),-1.59), 1, 1.62, (.32,.41))
        m.block(leg, "wood_char", 0, 2.87, 0, 3.01, 6.74, 3.51, (.78,.91))
        m.beam(leg, "wood", (s*.74,-.14,.24), (s*1.41,4.81,.01), 2.04, 3.71, .48)
        m.beam(leg, "wood_dark", (0, 5.46, .04), (.36*s, 10.74, -.02), 2.66, 3.01, 1.17)
        m.beam(leg, "wood_pale", (0, 5.65, -1.13), (s*.69,10.53,-1.73), 2.91, 1.03, .48)
        m.block(leg, "wood", s*.32, 11.08, -.37, 3.26, 1.83, 3.96)
        for i in range(3):
            m.beam(leg, "wood_tip" if i == 2 else "wood_dark",
                   (s*(i-.68),10.76,-.89), (s*(i*1.52-1.04),11.63,-3.88+.3*i),
                   1.63, 1.53, .36, (0,1,0))
    return m


def vex():
    """Glass-wing fencer with paired scythe pinions and a red silk gorget."""
    m = Costume("vex", dict(steel="527caa", ink="1a2946", silver="bbdbed",
                           cloth="345080", cloth_red="ac2549", frost="88c2d6",
                           pearl="d3f4ff", lit_rune="54e6ff", lit_rose="ff5467",
                           lit_eye="ffdbbe"), human=True)
    h = "head"
    m.block(h, "ink", 0, -3.93, 0, 6.6, 7.37, 6.18, (.72, .9))
    m.block(h, "cloth", 0, -6.06, .7, 6.61, 3.77, 6.06, 1.06)
    m.block(h, "steel", 0, -7.15, 1.54, 5.87, 2.15, 4.97)
    m.gem(h, "lit_rune", 0, -5.56, -3.47, 1.16, 3.07, .95)
    for s, label in SIDES:
        m.beam(h, "steel", (s*.33, -5.47, -3.04), (s*3.29, -6.89, -2.43), 1.61, 1.32, 1.38)
        m.beam(h, "pearl", (s*.33, -4.7, -3.63), (s*3.62, -6.46, -3.28), .33, .47, 1.82)
        m.beam(h, "lit_rose", (s*.41, -2.95, -3.23), (s*2.47,-3.96,-3.13), 1.16, .57, (.68,.82))
        m.gem(h, "lit_eye", s*1.2, -3.27, -3.54, .63, 1.07, .25)
        m.beam(h, "frost", (s*2.86, -6.04, -1.33), (s*2.66, -1.32, -2.1), 1.81, 2.86, .52)
        m.beam(h, "silver", (s*2.86, -5.79, -.79), (s*5.55, -9.39, 2.9), 2.53, 1.81, .2)
        m.beam(h, "lit_rune", (s*3.37, -6.54, -1.28), (s*5.61, -9.39, 2.88), .84, 1.03, .14)
        m.beam(h, "steel", (s*2.72, -4.09, .19), (s*5.32,-6.47,4.42), 1.47, 2.02, .16)
        m.beam(h, "cloth", (s*1.49, -6.78, 2.1), (s*1.72, -.27, 3.29), 3.49, 2.72, .67)
        m.beam(h, "lit_rune", (s*1.19, -6.67, 3.53), (s*.21, -2.61, 4.42), .48, .36, .49)
    m.block("body", "ink", 0, 3.73, 0, 7.51, 7.97, 4.51, (.71,.84))
    m.block("body", "cloth", 0, 9.58, 0, 5.42, 5.31, 3.48, (1.34,1.13))
    m.block("body", "cloth_red", 0, .08, -.41, 8.49, 2.07, 6.37, (.92, .97))
    m.gem("body", "lit_rose", 0, 2.76, -2.73, 1.83, 3.93, 1.03)
    m.gem("body", "lit_rune", 0, 3.48, 2.64, 2.19, 4.33, .89)
    for s, side in SIDES:
        arm, leg = side+"_arm", side+"_leg"
        m.beam("body", "frost", (s*3.12, 1.36,-2.14), (s*.66, 5.33,-1.85), 2.23, 1.46, .4)
        m.beam("body", "silver", (s*2.25, 7.02,-1.64), (s*3.8, 13.83,-2.51), 1.11, .89, .4)
        m.beam("body", "cloth_red", (s*.66, .77, 2.81), (s*2.18, 6.35, 7.3), 2.55, .94, .91)
        m.beam("body", "cloth_red", (s*2.18, 6.13, 7.19), (s*4.47, 11+2.26*s, 9.28), 2.29, .88, .11)
        m.block(arm, "cloth", 0, 2.51, 0, 2.66, 7.56, 2.73)
        m.beam(arm, "steel", (0,.7,0), (s*2.65,-2.75,.26), 3.91, 4.14, (.16,.31))
        m.beam(arm, "pearl", (s*.43,.27,-1.9), (s*2.67,-2.78,.09), 1.12, 1.37, .25)
        m.block(arm, "steel", 0, 7.83, 0, 3.04, 4.74, 3.02, .81)
        m.gem(arm, "lit_rune", s*1.31, 7.73, 0, .77, 2.7, 1.22)
        m.block(arm, "cloth_red", 0, 9.1, 0, 2.79, .83, 2.86)
        m.block(arm, "ink", 0, 10.53, 0, 2.41, 2.58, 2.51)
        m.block(leg, "cloth", 0, 2.93, 0, 2.97, 6.64, 3.42, .77)
        m.block(leg, "ink", 0, 7.9, 0, 2.68, 5.75, 2.76, .71)
        m.beam(leg, "steel", (0, 5.34, -1.44), (0, 9.58,-1.06), 2.49, 1.06, .43)
        m.beam(leg, "frost", (0, 10.19, -.17), (s*.15, 11.94, -2.36), 2.1, 2.63, .19)
        wing = m.joint("wing_"+side, "body", (2.17*s, 2.55, 1.54))
        tip = m.joint("wingtip_"+side, wing, (10*s, -7, 4))
        m.beam(wing, "steel", (0,0,0), (s*10.13,-7.16,4.03), 2.18, 1.7, .62)
        m.beam(wing, "lit_rune", (s*1.39,-.81,-.27), (s*9.99,-7.46,3.58), .78, .87, .44)
        m.beam(tip, "pearl", (0,0,0), (s*5.97,-4.39,1.18), 1.46, 1.57, .1)
        # Translucency is simulated with staggered openwork, keeping the armour
        # render path opaque and making individual feathers legible at distance.
        for k in range(5):
            joint = tip if k < 2 else wing
            origin = ((10*s,-7,4) if k < 2 else ORIGIN)
            p = add((s*(9.66-1.74*k), -6.54+1.19*k, 3.78-.59*k), origin, -1)
            q = add((s*(15.78-1.91*k), -8.14+3.39*k, 5.26+.52*k), origin, -1)
            m.beam(joint, ["pearl","frost","silver","frost","steel"][k], p, q, 2.26, 1.17, (.09,.3))
            m.beam(joint, "lit_rune", add(p,(0,0,.66)), q, .49, .32, .16)
    return m


def zombie_nautilus():
    """Tidal astrolabe. Twin pearl spirals wrap a flooded, coral-bound shell."""
    m = Costume("zombie_nautilus", dict(ink="172b44", ocean="225675", jade="2d8e98",
                                        pearl="e6ddcc", pearl_blue="90b8c0", ivory="fff1d6",
                                        coral="db614f", lit_red="ff9372", lit_wave="6af8ff",
                                        lit_eye="ffdf7b", mist="5abeca", brass="b67f46"),
                translucent={"mist":174})
    shell = m.joint("spiral", "body", (0, 10.22, 2.25))
    head = m.joint("head", "body", (0, 13.71, -5.24))

    # Hollow chamber lining and outer flutes. Model X is the shell's long axis.
    for i in range(18):
        a = i*tau/18
        b = (i+1)*tau/18
        def wall(lo, hi, width, material):
            m.shape(shell, material, [
                (x, r*sin(t), r*cos(t))
                for x in (-width/2, width/2)
                for t in (a, b) for r in (lo,hi)
            ])
        wall(.15, 6.3, 9.3, "ocean")
        wall(5.94, 7.19, 8.43, "pearl_blue")
        wall(7.07, 7.83, 6.8, "coral" if i % 3 == 2 else "pearl")
        m.beam(shell, "ivory", (-3.66, 7.74*sin(a), 7.74*cos(a)),
               (3.66, 7.74*sin(a), 7.74*cos(a)), .45, .68, axis=(0,sin(a),cos(a)))
        if i in (0, 11, 13, 15, 17):
            # Claws of coral along the crown read well at steep camera angles.
            p = (0, 7.46*sin(a), 7.46*cos(a))
            q = (0, 10.27*sin(a+.32), 10.27*cos(a+.32))
            m.beam(shell, "coral", p, q, 2.43, 2.58, .19)
            m.beam(shell, "lit_red", add(p,(0,-.26,.88)), q, .88, 1.24, .12)
    for s, side in SIDES:
        # Each lateral volute terminates in a luminous pearl with a brass bezel.
        def spiral(t):
            radius = 1.48 + 5.76*t
            angle = 3.27 + 3.92*pi*t
            return (s*(5.79-.98*t), sin(angle)*radius, cos(angle)*radius)
        for i in range(35):
            p, q = spiral(i/35), spiral((i+1)/35)
            color = "coral" if i%5 == 1 else ("ivory" if i%2 else "pearl")
            m.beam(shell, color, p, q, 1.08+1.25*i/35, 1.64, 1.03, (1,0,0))
            m.beam(shell, "lit_wave" if i%5 != 1 else "brass",
                   add(p,(s*.96,0,0)), add(q,(s*.96,0,0)), .29, .39, 1.03, (1,0,0))
        m.gem(shell, "brass", s*5.62, 0, 0, 2.27, 3.38, 3.18)
        m.gem(shell, "lit_eye", s*6.64, 0, .07, 1.42, 2.16, 2.23)
        fin = m.joint("wing_"+side, "body", (s*3.52, 14.4, 1.1))
        for k in range(3):
            base = (0, k*.27, k*1.92)
            tip = (s*(6.59-1.15*k), -.68 + .83*k, 4.39+1.86*k)
            m.beam(fin, "mist", base, tip, 2.86, .88, (.09,.38), (0,1,0))
            m.beam(fin, "lit_wave", add(base,(0,-.46,0)), tip, .47, .55, .14, (0,1,0))
        m.beam(head, "ocean", (s*1.88, -.31, -.84), (s*4.65, -2.44, -2.68), 1.91, 2.12, 1.37)
        m.gem(head, "brass", s*4.35, -2.47, -3.47, 3.77, 3.92, 2.97)
        m.gem(head, "lit_eye", s*4.35, -2.47, -4.27, 2.62, 2.9, 2.36)
        m.block(head, "ink", s*4.35, -2.43, -5.29, .64, 1.61, .42)
        m.beam(head, "coral", (s*1.65,-3,-1.22), (s*4.77,-4.55,-2.9), .87, .91, .8)
        m.beam(head, "lit_red", (s*4.25,-4.34,-2.58), (s*6.01,-6.39,-4.18), .79, .92, .15)
        m.beam(head, "coral", (s*4.47,-4.37,-2.73), (s*6.29,-4.2,-3.31), .69, .74, .32)
    m.block(head, "jade", 0, -.29, .22, 8.05, 5.4, 6.12, (.84,.86))
    m.block(head, "pearl", 0, -2.33, -.31, 5.38, 2.36, 5.44, (1.24,1.19))
    m.gem(head, "lit_wave", 0, -2.5, -3.36, 2.21, 3.15, 1.78)
    m.gem(head, "ink", 0, .16, -2.72, 4.34, 4.11, 2.45)
    m.gem(head, "lit_red", 0, .16, -3.34, 2.24, 2.28, 1.71)
    # Six independently animated, three-jointed tentacles frame the siphon.
    for i in range(6):
        r = i-2.5
        root = m.joint("tentacle_"+str(i), "head", (1.07*r, 1.39, -1.76))
        p = (.69*r, 1.45 + .38*abs(r), -3.15+.34*abs(r))
        q = (.56*r, .78-.29*abs(r), -2.48)
        mid = m.joint(root+"_mid", root, p)
        tip = m.joint(root+"_tip", mid, q)
        m.beam(root, "ocean", ORIGIN, p, 1.76, 1.81, .87, (0,1,0))
        m.beam(mid, "jade", ORIGIN, q, 1.49, 1.54, .71, (0,1,0))
        m.beam(mid, "lit_wave", (.12*r,.68,-.19), add(q,(0,.43,0)), .78, .37, .47, (0,1,0))
        m.beam(tip, "coral", ORIGIN, (-.18*r, -.35-.71*abs(r), -1.61), 1.22, 1.23, .23)
    return m


if __name__ == "__main__":
    for author in (shulker, breeze, creaking, vex, zombie_nautilus):
        author().save()
