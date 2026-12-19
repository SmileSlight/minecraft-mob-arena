"""Register Anvil terrain to the combat lattice, then remesh the ridges with Blender relief."""
import gzip
import json
import struct
import numpy as np
from scipy import ndimage as nd
from PIL import Image
from anchors import layout
from voxelize import (MAPS, PALETTE, EDGE, X, Z, PATH, ROCK, WATER, FOREST,
                      anchors, disk, distance, islands, mean, vegetation)


def connect(wall, safe, shopwall):
    """Only retain ground covered by a 3-wide route from centre, including side bays."""
    kernel = np.ones((3, 3), bool)
    for _ in range(12):
        centres = nd.binary_erosion(~wall, kernel)
        groups, _ = nd.label(centres)
        assert centres[112,112]
        reach = groups == groups[112,112]
        missing = safe & ~shopwall & ~nd.binary_dilation(reach, kernel)
        if not missing.any():
            wall = ~nd.binary_dilation(reach, kernel)
            break
        # Join a cut-off camp by the shortest link, never wrap around an outside corner.
        clearance, idx = nd.distance_transform_edt(~reach, return_indices=True)
        for i in np.unique(groups[missing]):
            if not i: continue
            z,x = np.unravel_index(np.where(groups==i, clearance, np.inf).argmin(),wall.shape)
            ez,ex = idx[:,z,x]
            wall[distance([(x-112,z-112),(ex-112,ez-112)]) < 2.8] = False
        wall |= shopwall
    else:
        raise ValueError('no wide entry to a camp')
    assert not (wall & safe & ~shopwall).any()
    assert nd.label(~wall)[1] == nd.label(nd.binary_erosion(~wall, kernel))[1] == 1
    return wall


def bake(work, source):
    old = np.load(source/'blocks.npy', mmap_mode='r')
    names = json.loads((source/'names.json').read_text())
    # Rotate once, around the crossing. +X east, +Z south, blue in the south-west.
    raw = old[512+69+np.rint(X/.8).astype(int),512+87-np.rint(Z/.8).astype(int),:28]
    def mask(*types):
        return np.array([n in types for n in names])[raw]
    plan = layout('rift')
    roads,safe,merchant,shopwall = anchors(plan)
    leaves = mask('oak_leaves','dark_oak_leaves','spruce_leaves','birch_leaves')
    logs = mask('spruce_log','oak_log','dark_oak_log','oak_wood','spruce_wood','dark_oak_wood')
    canopy = leaves[:,:,11:].any(2)
    trunk = logs[:,:,11:16].any(2)
    path = mask('grass_path','brown_concrete_powder','coarse_dirt')[:,:,10:12].any(2)
    grass = mask('tall_grass','large_fern')[:,:,10:13].any(2)
    water = mask('cyan_stained_glass','water')[:,:,8:11].any(2)
    channel = distance(plan['river'])
    river = nd.binary_closing(water, iterations=2) & (channel<22)
    river |= channel<4.5
    # Convert named architectural variants only; no world scripts, containers, light updates or fluids.
    forms = {
        'stone':'stone', 'cyan_terracotta':'cyan_terracotta', 'stone_slab':'andesite',
        'mossy_stone_bricks':'mossy_stone_bricks','stone_bricks':'stone_bricks',
        'stone_brick_stairs':'stone_bricks','polished_andesite_stairs':'polished_andesite',
        'mossy_cobblestone':'mossy_cobblestone','cobblestone_wall':'cobblestone',
        'stone_brick_wall':'tuff_bricks','andesite_wall':'andesite',
        'cracked_stone_bricks':'cracked_stone_bricks','smooth_stone_slab':'smooth_stone',
        'grass_block':'moss_block','dirt':'rooted_dirt'
    }
    palette = ['air'] + sorted(set(forms.values()))
    masonry = np.array([palette.index(forms.get(n,'air')) for n in names],np.uint8)[raw[:,:,11:19]]
    stone = masonry > 0
    relief = np.max(np.where(stone,np.arange(1,9),0),axis=2)
    original = (relief>=2) | trunk | (leaves[:,:,11:14].sum(2)>=2)
    ridge = islands(nd.binary_closing(original), 5)
    # Keep the old crossing, reed beds and camp openings. The GLB contributes the
    # height profile along ridges and restores missing cliff faces at the map cut.
    top = np.load(work/'rift/top.npz')
    glb = mean(np.where(np.isin(top['mat'],[23,24]),0,top['y'].clip(0,11)))
    rim = (EDGE>=111) | ((EDGE>100)&((raw[:,:,9]==0)|(glb>1.3))) | ((X*Z>0)&(abs(X)+abs(Z)>193))
    # Restore the thin crenellated walls at the two base gates that would otherwise
    # disappear at 4:5 sampling. Leave the jungle access stairs on both sides open.
    parapet = (X*Z<0) & (abs(X+Z)<57) & (abs(abs(Z-X)-115)<=2)
    parapet &= (abs(X+Z)<23) | (abs(X+Z)>33)
    ridge |= rim | parapet
    for _,kind,_,x,z in plan['camps']:
        if kind=='scuttle':
            safe |= disk((x,z),8) & (channel<4.2)
        elif kind in ('dragon','baron'):
            safe |= disk((x,z),7)
            safe |= distance([(x,z),(-42,-33) if x<0 else (42,35)])<3.5
        else:
            safe |= disk((x,z),4.2)
    safe |= channel<3.5
    targets = nd.binary_erosion(safe & ~shopwall, np.ones((3,3)))
    safe |= ((path | grass) & (EDGE<98) & (relief<2))
    wall = connect((ridge & ~safe) | shopwall, targets, shopwall)
    wall[merchant] = shopwall[merchant]
    assert nd.label(~wall)[1] == nd.label(nd.binary_erosion(~wall, np.ones((3,3))))[1] == 1
    for _,_,_,x,z in plan['camps']:
        assert not wall[disk((x,z),3.5)].any()
    height = np.rint(.74*relief+.26*glb+np.where(rim,2,.0)).clip(2,8)
    height[~wall | merchant] = 0
    height[0,:2] = 4
    bottom = np.full_like(X,-2)
    brush = vegetation(nd.binary_closing(grass) & ~wall & ~merchant & (roads>3.3),plan)
    assert 10<=len(plan['brushes'])<128
    form = np.where((roads<5.6)|path,PATH,ROCK)
    form[river & (roads>4)] = WATER
    form[wall & (canopy | (height>4))] = FOREST
    material = np.where(wall,'tuff',np.where(form==WATER,'dark_prismarine',
                          np.where(form==PATH,'stone_bricks','moss_block')))
    choice = np.zeros_like(X)
    for i,name in enumerate(PALETTE):
        choice[material==name] = i
    painted = ~merchant
    painted[0,:2]=False
    inside = EDGE<111
    plan['palette']=list(PALETTE)
    flags=wall*1+inside*2+painted*4
    raw=np.stack([height,bottom,flags,brush,choice,form],axis=2).astype('int16').astype('uint8').tobytes()
    header=json.dumps(plan,separators=(',',':')).encode('utf8')
    MAPS.mkdir(parents=True,exist_ok=True)
    (MAPS/'rift.vox.gz').write_bytes(gzip.compress(b'MAP1'+struct.pack('>I',len(header))+header+raw,mtime=0))
    out=source.parent/'rift'
    out.mkdir(exist_ok=True,parents=True)
    np.savez(out/'grid.npz',height=height,form=form,bottom=bottom,brush=brush,wall=wall,inside=inside,
             merchant=merchant,river=river,path=path,canopy=canopy,trunk=trunk,masonry=masonry,masonry_names=palette)
    rgb=np.full((*wall.shape,3),[77,123,64],np.uint8)
    rgb[path]=[175,146,90]
    rgb[river]=[45,138,174]
    rgb[roads<3.8]=[221,193,143]
    rgb[wall]=[49,49,54]
    rgb[wall & canopy]=[29,54,38]
    rgb[brush>0]=[150,234,24]
    for _,kind,_,x,z in plan['camps']:
        rgb[disk((x,z),1.9)]=[230,105,182]
    for base in plan['bases']:
        for cell in [*base['guards'],*base['inhibitor'],base['nexus'],*[p for lane in base['tower'] for p in lane]]:
            rgb[disk(cell,1.8)]=[254,43,46]
    Image.fromarray(rgb).resize((900,900),Image.Resampling.NEAREST).save(out/'grid.png')
    print('walkable',np.sum(~wall),'brush',len(plan['brushes']),'camps',plan['camps'])
    return out/'grid.npz'
