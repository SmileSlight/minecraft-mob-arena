"""The spring viaduct. Bridge-local coordinates s (along) and d (across) follow the GLB."""
from math import cos, sin, pi, sqrt, ceil, floor
from random import Random

import numpy as np
from scipy import ndimage as nd


ROOT2 = sqrt(2)
INK, DARK, JOINT = 'polished_blackstone_bricks', 'deepslate_bricks', 'polished_deepslate'
STONE, CAP, CARVED = 'tuff_bricks', 'polished_tuff', 'chiseled_tuff_bricks'
MOSS, SNOW = 'mossy_stone_bricks', 'calcite'
BRASS, PATINA, TEAL = 'waxed_cut_copper', 'waxed_weathered_cut_copper', 'dark_prismarine'
LIGHT, PEARL = 'ochre_froglight', 'sea_lantern'


def _pier(s):
    """Projected centre lines of the four spans and the wider base terraces."""
    return min(abs(s-c) for c in (15, 45, 70, 95, 125))


def _arches(col, s, d, v):
    # The ribs spring from paired deep foundations. Keep daylight between them.
    gap = _pier(s)
    outer = d > 21.5
    if abs(s-70) < 7 and d > 16:
        gap = min(gap, abs(s-70)*.5)
    top = -4 if outer else -5
    col[top+20:20] = STONE
    col[top+20] = JOINT
    if outer:
        col[18] = DARK
        col[19] = CAP
    if d < 15:
        return
    depth = min(20, int(5+((max(0, 14-gap)/10)**2)*8))
    if gap < 3.6:
        depth = 20
    base = 20-depth
    if gap > 6 and outer:
        return
    col[base:top+20] = DARK if d > 20 else STONE
    col[base:base+1] = JOINT
    if depth > 9:
        col[base+1:base+2] = CAP
    if gap < 4:
        col[3:5] = col[11:12] = JOINT
        if 1.8 < gap < 3:
            col[5:11] = 'polished_basalt'
        if outer and gap < 1.2:
            col[6:10] = INK
            col[8] = PATINA if v > .2 else PEARL


def _balustrade(col, s, d, inward, v):
    # Raised curbs, recesses, pairs of tooth-like corbels. Avoid a flat, continuous wall.
    outer = d > 21.4
    merlon = (s+1.5) % 6.0 < 2.6
    lip = inward < 1.45 or outer
    cap = 2 + int(lip and merlon) + int(d > 22 and abs(s-70) < 5)
    col[20:20+cap] = DARK if lip else STONE
    if lip:
        col[20] = JOINT if v > .13 else MOSS
        if merlon:
            col[21] = CARVED if v > .25 else STONE
        col[19+cap] = CAP if v > .18 else 'stone_bricks'
    else:
        col[21] = (MOSS if v < .24 else STONE) if d < 20 else TEAL
        if 16.5 < d < 17.6:
            col[21] = PATINA
        if 18 < d < 20 and abs((s+1.5) % 15-1.5) < 1:
            col[21] = BRASS
    if inward < 1.05 and 10 < d < 16 and (s+.5) % 7 < 1.2:
        col[20:22] = [INK, LIGHT]
        col[22] = CARVED


def _turret(col, u, v, side):
    """Octagonal open belfry in the recess at each GLB drum."""
    r = max(abs(u), abs(v), .74*(abs(u)+abs(v)))
    if r > 4.6:
        return
    col[20:23] = DARK
    col[22] = CAP
    if r > 3.8:
        if min(abs(u), abs(v)) < 1.1:
            col[22:25] = [JOINT, CARVED, PATINA]
        return
    col[22:25] = [MOSS if v > 0 else STONE, JOINT, CARVED]
    col[25:29] = 'air'
    # Copper corner straps and an open chamber with a luminous centre.
    if max(abs(u), abs(v)) < .95:
        col[24:30] = [TEAL, BRASS, PEARL, PEARL, LIGHT, BRASS]
    if min(abs(u), abs(v)) >= 1.6 and r < 3.5:
        col[24:30] = [CAP, 'polished_basalt', 'polished_basalt', JOINT, PATINA, BRASS]
    if v < -2.2 and abs(u) < .84:
        col[22:25] = [side, side, BRASS]
    if r < 3.9:
        col[29] = TEAL
    if r < 3.1:
        col[30] = PATINA
    if r < 1.75:
        col[31] = TEAL
    if r < .94:
        col[32] = BRASS


def _citadel(col, u, v, side):
    """Four long-range landmarks at the great cable anchors, each with a recessed lantern."""
    r = max(abs(u)*.86, abs(v), .66*(abs(u)+abs(v)))
    if r > 9.7:
        return
    rib = min(abs(u), abs(v)) < 1.0 or abs(abs(u)-abs(v)) < 1.1
    col[:21] = DARK
    col[2:5] = JOINT
    col[13:15] = TEAL
    col[19:22] = [JOINT, STONE, CAP]
    if r < 8.6:
        col[4:20] = 'polished_basalt' if rib else STONE
        col[11:14] = [JOINT, TEAL, JOINT]
    if r < 7.4:
        col[21:28] = [DARK, CARVED, JOINT, STONE, STONE, STONE, JOINT]
        col[28:30] = [TEAL, PATINA]
        if rib:
            col[21:32] = [CAP, JOINT, DARK, DARK, DARK, DARK, DARK, INK, CARVED, BRASS, TEAL]
        elif r > 6.6:
            col[24:27] = [INK, side, LIGHT]
    if r < 5.9:
        col[30] = CAP
    if r < 3.8:
        col[31] = TEAL
    if r < 2.6:
        col[32] = PATINA
    if r < 1.65:
        col[33] = LIGHT
    if r < .9:
        col[34] = BRASS


def _gate(col, s, d, side):
    # Terminate each spawn plaza with a closed portal recessed behind the flanking spires.
    if d > 14:
        return
    if d < 5 and s >= 132:
        arch = 7+int(sqrt(25-d*d))
        col[20:20+arch] = 'stripped_dark_oak_wood' if d > .75 else INK
        col[21] = col[25] = JOINT
        if d < 1.9:
            col[23:25] = [BRASS, LIGHT]
        col[20+arch:22+arch] = [PATINA, CARVED]
    elif 5 <= d <= 10 and s >= 130:
        height = 14 if d < 8 else 12
        col[20:20+height] = STONE
        col[20:23] = [JOINT, DARK, CAP]
        if 6 < d < 7.8:
            col[23:height+19] = side
            col[27] = LIGHT
        col[18+height:21+height] = [CARVED, TEAL, BRASS]
    elif d >= 10 and s >= 130:
        col[20:29] = STONE
        col[26:29] = [TEAL, CAP, CARVED]


def _lantern(col, u, v, height, side):
    r = max(abs(u), abs(v), .78*(abs(u)+abs(v)))
    if r > 2.9:
        return
    col[20:23] = [JOINT, STONE, CAP]
    if r < 2.1:
        col[22:24] = [TEAL, CARVED]
    if r < 1.38:
        col[23:height+18] = 'polished_basalt'
        col[height+17:height+21] = [BRASS, side, PEARL, BRASS]
    if r < .95:
        col[height+18] = col[height+19] = LIGHT
        col[height+21] = TEAL


def _grove(a, wall, rng, s, d, y, pink):
    """A leaning trunk with asymmetric branch fans. Never encroach on playable columns."""
    x, z = round((d-s)/ROOT2)+112, round((s+d)/ROOT2)+112
    trunk = 'dark_oak_wood' if pink else 'spruce_wood'
    def put(i, j, h, block):
        if not (0 <= i < 225 and 0 <= j < 225 and wall[j,i] and -20 <= h <= 14):
            return
        if a[j,i,h+20] == 'air' or a[j,i,h+20].endswith('_leaves'):
            a[j,i,h+20] = block
    n = rng.choice([4,5,6])
    for k in range(n+1):
        put(x,z,y+k,trunk)
    phase = rng.random()*2*pi
    for b in range(5):
        angle = phase+b*2.4
        reach = rng.randint(2,3) if b else 0
        h = y+n-(b % 3 if b else -1)
        for t in range(1,5):
            i, j = x+round(cos(angle)*reach*t/4), z+round(sin(angle)*reach*t/4)
            put(i,j,h-2+t//2,trunk)
        r = rng.choice([2,2,3])
        for dz in range(-r,r+1):
            for dx in range(-r,r+1):
                for dy in range(-2,3):
                    if dx*dx+dz*dz+dy*dy*2.1 > r*r+rng.uniform(-1.7,1.7):
                        continue
                    if pink:
                        leaf = 'cherry_leaves' if dy >= 0 or rng.random() > .28 else 'flowering_azalea_leaves'
                    else:
                        leaf = 'azalea_leaves' if dy > -1 else 'dark_oak_leaves'
                    put(i+dx,j+dz,h+dy,leaf)


def _cable(a, wall, p0, p1, sag):
    # Connect consecutive voxels across the full cable, including descending segments.
    count = ceil(3*max(abs(p0[0]-p1[0]), abs(p0[1]-p1[1])))
    prev = None
    for i in range(count+1):
        t = i/count
        s,d,h = (a0+t*(a1-a0) for a0,a1 in zip(p0,p1))
        y = round(h-4*sag*t*(1-t))
        x,z = round((d-s)/ROOT2)+112, round((s+d)/ROOT2)+112
        if prev is not None:
            px,pz,py = prev
            # Fill the elbow where both diagonal axes (or height) change in one sample.
            for cx,cz,cy in ((x,pz,py),(x,z,py),(x,z,y)):
                if wall[cz,cx] and a[cz,cx,20+cy] == 'air':
                    a[cz,cx,20+cy] = INK
        prev = x,z,y
        if i == count//2:
            for k,block in enumerate((BRASS,TEAL,LIGHT,BRASS)):
                if a[z,x,20+y-k] in ('air', INK):
                    a[z,x,20+y-k] = block


def build(a, grid, plan):
    """Fill the nonplayable columns of the bridge in Z/X/Y order."""
    assert plan['key'] == 'abyss'
    rng = Random(60231)
    wall, form, heights = grid['wall'], grid['form'], grid['height']
    inward = nd.distance_transform_edt(wall)
    # Independent terrace/bridge builders share only the immutable wall footprint.
    solid = wall & ~grid['merchant']
    for z,x in zip(*np.where(solid)):
        col = a[z,x]
        s,d = (z-x)/ROOT2, (x+z-224)/ROOT2
        along, across = abs(s),abs(d)
        v = rng.random()
        side = 'prismarine_bricks' if s > 0 else 'red_nether_bricks'
        if form[z,x] in (2,3,4,10) and (across > 23.5 or along > 136):
            # Valley follows the original mountain height field. Keep pools between outcrops.
            rock = sin(s*.18+d*.07)+sin(d*.24-s*.05)+.54*cos(s*.5)*sin(d*.6)
            step = max(0., min(1., (across-28)/36))
            h = min(-11,int(heights[z,x])) if form[z,x] == 4 else -17
            h = max(-18, h+int(1.5*rock + step*(9+3*rock)))
            col[max(0,h+17):h+21] = 'cobbled_deepslate' if h < -10 else 'tuff'
            if h <= -17:
                col[h+20:4] = TEAL
                col[3] = 'warped_planks' if v < .15 else TEAL
            elif rock > .25:
                col[h+20] = 'moss_block' if v < .83 else MOSS
            else:
                col[h+20] = 'tuff' if v > .4 else 'andesite'
            if form[z,x] == 10:
                col[7:13] = DARK
                col[11:13] = [JOINT,CAP]
            if form[z,x] == 2:
                col[:22] = DARK
                col[18:22] = [JOINT, CAP, TEAL, STONE]
            if across < 54 and 57 < along < 84:
                _citadel(col, along-70, across-42, side)
            continue
        _arches(col, along, across, v)
        _balustrade(col, along, across, inward[z,x], v)
        if along > 129:
            _gate(col, along, across, side)
        if along < 55:
            _turret(col, min((along-15,along-45), key=abs), across-18.4, side)
        if 63 < along < 71 and across < 15:
            _lantern(col, along-67, across-12.1, 6, side)
        if along > 75:
            u = min((along-c for c in (80,95,110,125)), key=abs)
            _lantern(col, u, across-20.7, 9 if abs(along-95) < 4 else 7, side)
    # Side chains and their pendant lights, followed by the gardens on the parapets.
    for i in (-1,1):
        _cable(a,solid,(-15,i*18.4,10),(15,i*18.4,10),4)
        for j in (-1,1):
            _cable(a,solid,(j*15,i*18.4,10),(j*45,i*18.4,10),4)
            _cable(a,solid,(j*45,i*18.4,10),(j*70,i*42,13),6)
            for s,d in ((4,16.8),(25,19),(36,17),(54,17),(74,19),(89,18),(101,20),(117,18),(129,16)):
                _grove(a, solid, rng, j*s, i*d, 2, s == 4 or (s+(i*j > 0)) % 3 == 0)
            for s,d in ((0,34),(17,37),(37,44),(60,36),(79,34),(91,43),(110,33),(56,49),(12,53)):
                x, z = round((d*i-s*j)/ROOT2)+112, round((s*j+d*i)/ROOT2)+112
                occupied = np.flatnonzero(a[z,x] != 'air')
                if len(occupied) and occupied[-1] <= 20:
                    _grove(a,solid,rng,j*s,i*d,int(occupied[-1])-19,s in (17,56))

    # Clipping branches to the playable corridor can strand individual leaf tips.
    groups, _ = nd.label((a != 'air') & solid[:,:,None])
    sizes = np.bincount(groups.ravel())
    a[(groups != 0) & (sizes[groups] < 64)] = 'air'
