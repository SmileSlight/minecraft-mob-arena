"""Shared bind-space vertices of the client's independently stored parts.

Only shared positions receive more than one influence. The two skins have
the same topology. No spatial weld is performed on neighbouring details.
"""
from collections import defaultdict
from itertools import product
import numpy as np
from dragon_review.blender_skin import _geometry


def attach(bones):
    world = {None: np.zeros(3)}
    cells = defaultdict(list)
    owners = []
    offsets = tuple(product((-1,0,1), repeat=3))
    for key,b in bones.items():
        origin = world[key] = world[b['parent']] + b['offset']
        if not b.get('triangles'):
            continue
        v, triangles, _, _ = _geometry(b)
        points = v+origin
        ids = []
        # The max rounding error in the original 32-bit offsets is ~2e-6.
        for x,y,z in points:
            i,j,k = int(x*10000),int(y*10000),int(z*10000)
            for di,dj,dk in offsets:
                entry = cells.get((i+di,j+dj,k+dk))
                if not entry:
                    continue
                idx = next((n for a,c,d,n in entry if max(abs(x-a),abs(y-c),abs(z-d)) < .00001),None)
                if idx is not None:
                    break
            else:
                idx = len(owners)
                owners.append(set())
                cells[i,j,k].append((x,y,z,idx))
            owners[idx].add(key)
            ids.append(idx)
        b['jointCorners'] = [ids[int(v)] for v in triangles.flat]
    common = {idx:i for i,idx in enumerate(j for j,g in enumerate(owners) if len(g)>1)}
    for b in bones.values():
        if 'jointCorners' in b:
            b['jointCorners'] = [[i,common[n]] for i,n in enumerate(b['jointCorners']) if n in common]


def weights(bones):
    # Indices must match the exact ordering of the baked Blender mesh.
    cursor = 0
    groups = defaultdict(dict)
    for key,b in bones.items():
        vertices, triangles, _, _ = _geometry(b)
        corners = triangles.ravel()
        for index,joint in b.get('jointCorners', ()):
            groups[joint][cursor+int(corners[index])] = key
        cursor += len(vertices)
    mapping = {}
    for group in groups.values():
        names = set(group.values())
        assert len(names)>1
        mix = {name:1./len(names) for name in sorted(names)}
        for i in group:
            mapping[i] = mix
    return mapping
