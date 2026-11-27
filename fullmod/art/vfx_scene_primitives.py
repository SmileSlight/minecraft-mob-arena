"""Authoring primitives for native-frame skill scenes, not Minecraft item models."""

import copy
import math


STAGES = ('windup', 'warning', 'cast', 'projectile', 'field', 'impact')
MOTIONS = {'still', 'spin', 'pulse', 'grow', 'rise', 'shatter', 'orbit', 'sweep',
           'wave', 'fall', 'flicker', 'billow', 'coil', 'ripple', 'flutter', 'recoil'}
MATERIALS = {'solid', 'glass', 'energy', 'smoke', 'rune'}


class Mesh:
    def __init__(self, color='#FFFFFF', material='solid', alpha=1):
        self.parts = []
        self.color, self.material, self.alpha = color, material, alpha

    def add(self, kind, color=None, material=None, alpha=None, **values):
        self.parts.append({'kind': kind, 'color': color or self.color,
                           'material': material or self.material,
                           'alpha': self.alpha if alpha is None else alpha, **values})
        return self

    def box(self, x, y, z, w, h, d, color=None, material=None, alpha=None, rotation=(0, 0, 0)):
        return self.add('box', color, material, alpha, center=[x, y, z], size=[w, h, d], rotation=list(rotation))

    def shard(self, x, y, z, w=.2, h=.5, d=.2, color=None, material=None, alpha=None, rotation=(0, 0, 0)):
        return self.add('shard', color, material, alpha, center=[x, y, z], size=[w, h, d], rotation=list(rotation))

    def spike(self, x, y, z, height=.5, width=.15, color=None, material=None, alpha=None, rotation=(0, 0, 0)):
        return self.add('spike', color, material, alpha, center=[x, y, z], size=[width, height, width], rotation=list(rotation))

    def sphere(self, radius=.5, center=(0, 0, 0), color=None, material=None, alpha=None, segments=12, rings=6):
        return self.add('sphere', color, material, alpha, center=list(center), radius=radius, segments=segments, rings=rings)

    def ring(self, radius=.8, y=0, width=.025, color=None, material='energy', alpha=None,
             axis='y', segments=32, center=None):
        return self.add('ring', color, material, alpha, center=list(center or (0, y, 0)),
                        radius=radius, width=width, axis=axis, segments=segments)

    def arc(self, radius=.8, start=-120, end=120, y=0, width=.05, color=None, material='energy',
            alpha=None, axis='y', segments=24, center=None):
        return self.add('arc', color, material, alpha, center=list(center or (0, y, 0)), radius=radius,
                        width=width, start=start, end=end, axis=axis, segments=segments)

    def line(self, points, width=.025, color=None, material='energy', alpha=None):
        return self.add('line', color, material, alpha, points=[list(p) for p in points], width=width)

    def tube(self, points, width=.04, color=None, material=None, alpha=None):
        return self.add('tube', color, material, alpha, points=[list(p) for p in points], width=width)

    def helix(self, radius=.4, height=1, turns=2, color=None, material='energy', alpha=None,
              center=(0, 0, 0), width=.025, segments=40, axis='y'):
        points = []
        for i in range(segments + 1):
            t, angle = i / segments, math.tau * turns * i / segments
            p = (math.cos(angle) * radius, (t - .5) * height, math.sin(angle) * radius)
            if axis == 'z':
                p = (p[0], p[2], p[1])
            elif axis == 'x':
                p = (p[1], p[0], p[2])
            points.append(tuple(p[k] + center[k] for k in range(3)))
        return self.line(points, width, color, material, alpha)

    def debris(self, count=12, radius=.8, y=.1, color=None, size=.06, material=None, alpha=None, seed=0):
        for i in range(count):
            angle = i * 2.399963 + seed * .71
            reach = radius * (.35 + .65 * ((i * 7 + seed * 3) % 17) / 16)
            self.box(math.cos(angle) * reach, y + .22 * ((i * 3) % 5), math.sin(angle) * reach,
                     size * (1 + i % 3 * .3), size, size * .8, color, material, alpha,
                     (i * 19 % 90, i * 31 % 90, i * 13 % 90))
        return self

    def spokes(self, count=8, inner=.2, outer=.85, y=0, color=None, width=.025, material='energy', alpha=None):
        for i in range(count):
            angle = math.tau * i / count
            self.line([(math.cos(angle) * inner, y, math.sin(angle) * inner),
                       (math.cos(angle) * outer, y, math.sin(angle) * outer)], width, color, material, alpha)
        return self

    def glyph(self, name, center=(0, 0, 0), scale=1, color=None, width=.035, material='rune', alpha=None):
        # Symbols are strokes in the local XY plane; placements and animation belong to their layer.
        patterns = {
            'bone': [[(-.55, -.1), (.55, .1)], [(-.55, -.1), (-.7, .12), (-.57, .26)],
                     [(-.55, -.1), (-.5, -.35)], [(.55, .1), (.7, -.12), (.6, -.27)], [(.55, .1), (.5, .35)]],
            'sword': [[(0, -.6), (0, .6), (-.13, .4), (0, .6), (.13, .4)], [(-.3, -.2), (.3, -.2)]],
            'wave': [[(-.55, -.1), (-.35, .15), (-.15, -.25), (.05, .35), (.25, -.3), (.45, .15), (.6, -.1)]],
            'sound': [[(-.5, -.2), (-.5, .2)], [(-.25, -.4), (-.25, .4)], [(0, -.6), (0, .6)],
                      [(.25, -.4), (.25, .4)], [(.5, -.2), (.5, .2)]],
            'target': [[(-.6, 0), (-.25, 0)], [(.25, 0), (.6, 0)], [(0, -.6), (0, -.25)], [(0, .25), (0, .6)]],
            'snowflake': [[(-.55, 0), (.55, 0)], [(-.3, -.48), (.3, .48)], [(-.3, .48), (.3, -.48)]],
            'heart': [[(0, -.45), (-.55, .08), (-.5, .35), (-.2, .48), (0, .26), (.2, .48), (.5, .35), (.55, .08), (0, -.45)]],
            'eye': [[(-.65, 0), (-.3, .32), (.3, .32), (.65, 0), (.3, -.32), (-.3, -.32), (-.65, 0)], [(0, -.2), (0, .2)]],
            'flame': [[(0, -.5), (-.38, -.15), (-.28, .22), (-.1, .05), (.08, .65), (.33, .25), (.42, -.1), (0, -.5)]],
            'lightning': [[(.1, .65), (-.35, .08), (.05, .08), (-.12, -.65), (.38, -.02), (0, -.02), (.1, .65)]],
            'feather': [[(-.3, -.6), (.3, .6)], [(-.18, -.35), (-.48, -.1)], [(-.05, -.1), (-.4, .15)],
                        [(.08, .15), (-.22, .42)], [(.1, .18), (.42, .02)]],
            'web': [[(-.6, 0), (.6, 0)], [(0, -.6), (0, .6)], [(-.43, -.43), (.43, .43)], [(-.43, .43), (.43, -.43)],
                    [(-.38, 0), (-.27, .27), (0, .38), (.27, .27), (.38, 0), (.27, -.27), (0, -.38), (-.27, -.27), (-.38, 0)]],
            'lock': [[(-.3, -.4), (-.3, .08), (.3, .08), (.3, -.4), (-.3, -.4)],
                     [(-.2, .08), (-.2, .38), (0, .5), (.2, .38), (.2, .08)], [(0, -.08), (0, -.25)]],
            'crown': [[(-.55, -.25), (-.55, .3), (-.25, 0), (0, .5), (.25, 0), (.55, .3), (.55, -.25), (-.55, -.25)]],
            'crystal': [[(0, .65), (-.4, 0), (0, -.65), (.4, 0), (0, .65)], [(-.4, 0), (.4, 0)], [(0, -.65), (0, .65)]],
            'fang': [[(-.3, .45), (-.2, -.5), (0, -.15), (.2, -.5), (.3, .45)]],
            'skull': [[(-.45, -.1), (-.5, .3), (-.25, .52), (.25, .52), (.5, .3), (.45, -.1), (.25, -.4), (-.25, -.4), (-.45, -.1)],
                      [(-.3, .14), (-.1, .14)], [(.1, .14), (.3, .14)], [(-.15, -.2), (.15, -.2)]],
            'coin': [[(-.15, .32), (.2, .32), (.25, .05), (-.2, -.05), (-.2, -.32), (.2, -.32)], [(0, -.5), (0, .5)]],
            'anchor': [[(0, .45), (0, -.5)], [(-.5, -.12), (-.3, -.4), (0, -.5), (.3, -.4), (.5, -.12)], [(-.25, .2), (.25, .2)]],
            'arrow': [[(0, -.55), (0, .55)], [(-.25, .25), (0, .55), (.25, .25)]],
            'leaf': [[(0, -.5), (-.38, -.1), (-.28, .4), (.3, .48), (.4, -.1), (0, -.5)], [(0, -.5), (.3, .48)]],
            'yin': [[(-.1, -.5), (.22, -.25), (-.22, .25), (.1, .5)]],
            'rune': [[(-.4, -.5), (-.4, .5), (.4, .1), (-.4, -.15), (.4, -.5)]],
        }
        if name not in patterns:
            raise ValueError(f'Unknown VFX glyph {name}')
        for path in patterns[name]:
            self.line([(center[0] + x * scale, center[1] + y * scale, center[2]) for x, y in path],
                      width, color, material, alpha)
        if name in {'coin', 'target', 'yin', 'snowflake'}:
            self.ring(.6 * scale, width=width, color=color, material=material, alpha=alpha, axis='z', center=center)
        return self

    def extend(self, other):
        self.parts.extend(copy.deepcopy(other.parts))
        return self

    def clone(self):
        return copy.deepcopy(self)


def layer(name, mesh, motion='still', space='fit', speed=1, scale=(1, 1, 1), offset=(0, 0, 0),
          alpha=1, delay=0, duration=None, **options):
    if motion not in MOTIONS:
        raise ValueError(f'Unknown VFX motion {motion}')
    if duration is None:
        duration = 1 - delay
    return {'id': name, 'mesh': mesh.parts, 'motion': motion, 'space': space, 'speed': speed,
            'scale': list(scale), 'offset': list(offset), 'alpha': alpha, 'delay': delay, 'duration': duration, **options}


def scene(reference, features, **stages):
    unexpected = stages.keys() - set(STAGES)
    if unexpected:
        raise ValueError(f'Unknown VFX stages {unexpected}')
    return {'reference': reference, 'features': list(features), 'stages': {key: stages.get(key, []) for key in STAGES}}
