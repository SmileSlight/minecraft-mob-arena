"""Terraced jungle, pine woods, ruined wardstones and gatehouses on the Blender ridge footprint."""
import math
from random import Random
import numpy as np
from scipy import ndimage as nd
from voxelize import X, Z

TILES = ('dark_prismarine', 'red_nether_bricks')
LIGHT = ('sea_lantern', 'ochre_froglight')


def build(a, g, plan, work):
    walls = g['wall'] & ~g['merchant']
    d = nd.distance_transform_edt(walls)
    rim = np.maximum(abs(X), abs(Z))
    source = np.load(work / 'rift/top.npz')
    mat = source['mat']
    scale = mat.shape[0] // 225
    trees = (mat == 25).reshape(225, scale, 225, scale).mean(axis=(1, 3))
    trees = np.maximum(trees * .52, g['canopy'] * .65 + g['trunk'] * 1.5)
    rng = Random(72041)
    seed = np.random.default_rng(117)
    def field(width):
        n = nd.gaussian_filter(seed.normal(size=walls.shape), width)
        return n / n.std()
    strata, moss, cracks = field(2.2), field(3.4), field(.65)
    mass = g['height'] * .41 + 1.05 * np.minimum(4, d - .7)
    mass += .68 * strata + .3 * cracks + .37
    heights = np.rint(.54 * mass + .46 * g['height']).clip(2, 8).astype(int)
    # Avoid a solid box at the edge. Behind the treeline, the cliffs rise towards the horizon.
    heights += np.where((rim > 104) & (X * Z > 0), np.minimum(3, (rim - 102) // 3), 0)
    pits = np.minimum.reduce([np.hypot(X-x,Z-z) for _,k,_,x,z in plan['camps'] if k in ('baron','dragon')])
    rampart = ((X * Z < 0) & (np.abs(X + Z) < 67)
               & ((np.abs(Z-X) >= 113) | (rim >= 100)))
    mountain = (rim >= 103) & ~rampart
    # Continuous vertical bedding with a dark foot and occasional bright weathered seams.
    for iz, ix in zip(*np.where(walls)):
        x, z = ix - 112, iz - 112
        col = a[iz, ix]
        h = heights[iz, ix]
        col[18:20] = 'cobbled_deepslate'
        texture = cracks[iz, ix]
        green = moss[iz, ix]
        if pits[iz, ix] < 13.3:
            h = max(h, min(7, round(2.4 + d[iz, ix] + strata[iz, ix] * .6)))
            kind = 0 if x < 0 else 1
            col[20:20+h] = ('polished_basalt', 'tuff_bricks')[kind]
            col[20] = 'polished_blackstone_bricks'
            if texture > .65:
                col[21:20+h] = ('blackstone', 'polished_deepslate')[kind]
                if texture > 1.1:
                    col[20+h] = ('amethyst_block', 'waxed_exposed_cut_copper')[kind]
            elif texture < -.9:
                col[21] = ('pearlescent_froglight', 'ochre_froglight')[kind]
                col[20+h-1] = 'chiseled_deepslate'
            else:
                col[20+h-1] = 'deepslate_tiles' if kind == 0 else 'mossy_stone_bricks'
            continue
        if rampart[iz, ix]:
            # Corner bastions and a parapet with embrasures follow the actual, broken fort line.
            s = min(abs(x),abs(z)) if rim[iz, ix] > 96 else abs(x+z)//2
            h = 4 + int(d[iz,ix] > 1.5) + int(s % 4 < 2)
            red = int(x > z)
            col[20:20+h] = 'stone_bricks' if texture > 0 else 'tuff_bricks'
            col[20] = 'deepslate_bricks'
            col[22] = 'polished_tuff'
            col[20+h-1] = 'polished_andesite'
            if s % 8 <= 1:
                col[21:20+h-1] = 'polished_deepslate'
                col[20+h-1] = TILES[red]
            elif green > .8:
                col[21] = 'mossy_stone_bricks'
            continue
        col[20:20+h] = 'tuff' if texture < .5 else 'stone'
        col[20] = ('mossy_cobblestone' if green > .24 else 'cobbled_deepslate')
        if h >= 4 and texture < -.25:
            col[21:20+h-2] = 'andesite' if texture < -.95 else 'cobblestone'
        if green > -.65 or trees[iz, ix] > .2:
            col[20+h-1] = 'moss_block'
            if h >= 3 and texture > -.35:
                col[20+h-2] = 'mossy_cobblestone' if green > 0 else 'mossy_stone_bricks'
        elif texture < 0:
            col[20+h-1] = 'andesite'
        if d[iz,ix] < 2 and green > .65 and texture > .05:
            col[20+h] = 'azalea_leaves' if green < 1.8 else 'flowering_azalea_leaves'

    # Transfer the old relief block by block wherever the author placed masonry.
    # The surface of ridges remains exposed between the new roots and buttresses.
    masonry = g['masonry']
    for i, block in enumerate(g['masonry_names']):
        if i == 0: continue
        for y in range(masonry.shape[2]):
            mask = (masonry[:,:,y] == i) & walls & (pits>12) & (heights > y)
            a[mask,20+y] = str(block)

    def allowed(x,z):
        return -112 <= x <= 112 and -112 <= z <= 112 and walls[z+112,x+112]

    def set_at(x,y,z,block,empty=False):
        if not allowed(x,z) or y > 14 or y < 0:
            return
        if not empty or a[z+112,x+112,y+20] == 'air':
            a[z+112,x+112,y+20] = block

    reserved = np.zeros_like(walls)
    def bastion(cx,cz,radius,high,red,ruin=False):
        for x in range(cx-radius,cx+radius+1):
            for z in range(cz-radius,cz+radius+1):
                dx, dz = abs(x-cx), abs(z-cz)
                ring = max(dx,dz)
                if not allowed(x,z) or dx+dz > radius*1.55: continue
                reserved[z+112,x+112] = True
                col = a[z+112,x+112]
                col[20:] = 'air'
                edge = ring == radius or dx+dz >= radius*1.45
                axis = min(dx,dz) == 0
                h = high - (int(rng.random()*3) if ruin else 0)
                col[20:20+h] = 'tuff_bricks' if (x+2*z)%3 else 'stone_bricks'
                col[20:22] = 'deepslate_bricks'
                col[22] = 'polished_tuff'
                col[20+h-1] = 'chiseled_tuff_bricks'
                if edge:
                    if axis:
                        col[23:20+h-2] = 'polished_blackstone_bricks'
                        col[20+h-3] = LIGHT[red]
                    col[20+h-2] = 'polished_andesite'
                    if not axis:
                        col[20+h] = 'deepslate_bricks' if ruin else TILES[red]
                        if min(dx,dz)==1 and not ruin:
                            col[20+h+1] = 'chiseled_stone_bricks'
                elif h > 7 and ring < 2 and not ruin:
                    col[20+h] = 'polished_deepslate'
                    if ring == 0:
                        set_at(x,h+1,z,LIGHT[red])
                        set_at(x,h+2,z,TILES[red])
    for sign in [1,-1]:
        for bx,bz,r,h in [(-106,65,4,11),(-66,106,4,11),(-108,91,3,12),(-91,108,3,12),
                          (-109,109,3,12),(-77,44,2,7),(-44,77,2,7),(-62,50,2,6),(-50,62,2,6)]:
            bastion(bx*sign,bz*sign,r,h,int(sign<0))
        # Ruined masonry on the wooded ends of the river and dragon pit lookouts.
        for bx,bz,r,h in [(-105,-52,3,10),(-106,-13,3,9),(-45,-107,3,9),
                          (-75,-51,2,6),(-41,-53,2,8),(-104,-100,5,12)]:
            bastion(bx*sign,bz*sign,r,h,int(sign<0),True)

    # Ancient lantern stones mark intersections. Narrow ridges have short, split obelisks.
    for sign in [1,-1]:
        for bx,bz in [(-18,-3),(-3,-16),(-29,10),(-52,18),(-43,-13),(-64,-26),(-77,13),
                      (-56,35),(-31,53),(-14,37),(-19,77),(-76,-16),(-12,-55),(-35,-75)]:
            cx,cz=sign*bx,sign*bz
            choices = [(dx*dx+dz*dz - d[cz+112+dz,cx+112+dx],cx+dx,cz+dz)
                       for dx in range(-3,4) for dz in range(-3,4) if allowed(cx+dx,cz+dz)]
            if not choices:continue
            _,cx,cz=min(choices)
            h = 4 if abs(cx)+abs(cz)<28 else 5
            for dx,dz in [(0,0),(1,0),(-1,0),(0,1),(0,-1)]:
                x,z=cx+dx,cz+dz
                if not allowed(x,z):continue
                reserved[z+112,x+112]=True
                col=a[z+112,x+112]
                col[20:]='air'
                col[20:20+h-1]='tuff_bricks'
                col[20]='deepslate_bricks'
                col[20+h-2]='mossy_stone_bricks' if rng.random()<.45 else 'polished_tuff'
                if dx==dz==0:
                    col[20+h-2:20+h+2]=['chiseled_tuff_bricks','dark_prismarine','ochre_froglight','polished_deepslate']

    # Prefer measured tree canopies and ridge interiors. Spacing varies with local soil depth.
    ranked = (trees*2 + np.minimum(4,d)*.55 + g['height']*.29 + seed.random(walls.shape)*1.4)
    suitable = walls & ~rampart & (pits>12) & (d>=1.4) & ~nd.binary_dilation(reserved,iterations=1)
    free = suitable.copy()
    for i in np.argsort(-ranked.ravel(), kind='stable'):
        iz,ix=divmod(i,225)
        if not free[iz,ix]: continue
        cx,cz=ix-112,iz-112
        col=a[iz,ix]
        level=int(np.flatnonzero(col!='air')[-1])-19
        height=min(15-level, rng.randint(6,10) if d[iz,ix]>2 else rng.randint(4,7))
        if height < 4: continue
        pine = rng.random() < (.83 if mountain[iz,ix] else .61)
        leaves='spruce_leaves' if pine else rng.choice(['oak_leaves','birch_leaves','azalea_leaves'])
        trunk='spruce_log' if pine else 'oak_log'
        tip=level+height-1
        for y in range(level-1, tip):
            set_at(cx,y,cz,trunk)
        def leaf(dx,y,dz):
            if abs(cx+dx)>112 or abs(cz+dz)>112 or reserved[iz+dz,ix+dx]:return
            set_at(cx+dx,y,cz+dz,leaves,True)
        # Distinct tiered skirts, solid trunk joints, air below and between branches.
        for j in range(height-1):
            y=tip-j
            if pine:
                r=0 if j==0 else min(3, (j+2)//2) if j%2 else max(0,(j-2)//2)
            else:
                if j > min(4,height-2):break
                r=1 if j==0 or j==min(4,height-2) else (3 if height>6 else 2)
            for dx in range(-r,r+1):
                for dz in range(-r,r+1):
                    if dx*dx+dz*dz>r*r+.65:continue
                    if max(abs(dx),abs(dz))>=2 and dx and dz and rng.random()<.18:continue
                    leaf(dx,y,dz)
        gap = rng.uniform(3.7,5.7) if mountain[iz,ix] else rng.uniform(4.2,6.8)
        free[(X-cx)**2+(Z-cz)**2 < gap*gap] = False
