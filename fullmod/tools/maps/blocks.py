"""Create permanent, multilayer Minecraft buildings and vegetation from the two GLB footprints."""
from pathlib import Path
import argparse
import struct
import gzip
import json
import numpy as np
from scipy import ndimage as nd
from anchors import layout
from voxelize import MAPS
import classic
import bridge
import paving
import woodland
import tactical


def bake(work, key, source):
    plan = layout(key)
    grid = np.load(classic.bake(work,source) if key=='rift' else work / key / 'grid.npz')
    a = np.full((225,225,35), 'air', dtype=object)
    paving.build(a, grid, plan)
    if key == 'rift':
        woodland.build(a, grid, plan, work)
    else:
        bridge.build(a, grid, plan)
    # A diagonal branch clipped to the exact navigation footprint can leave a free leaf.
    # Keep only structures joined to the ground through a chain of faces.
    if key == 'rift':
        # These two marker columns are placed by BasinPalette, never use them to support trees.
        a[0,:2,20:] = 'air'
    labels, count = nd.label(a != 'air')
    sizes = np.bincount(labels.ravel())
    if key == 'rift':
        keep = labels[112,112,19]
        assert keep and sizes[keep] > 100000
        a[labels != keep] = 'air'
    else:
        supported = np.unique(labels[:,:,0])
        assert labels[112,112,19] in supported and labels[112,112,19] != 0
        a[~np.isin(labels, supported)] = 'air'
    walk = ~grid['wall']
    assert (a[walk,19] != 'air').all() and (a[walk,20:] == 'air').all()
    wall = grid['wall'] & grid['inside'] & ~grid['merchant']
    assert (a[wall,20:22] != 'air').all(), np.sum(a[wall,20:22]=='air')
    if key == 'rift':
        assert (a[:,:,:18] == 'air').all()
        tactical.build(a, grid, plan)
    palette = ['air'] + sorted(set(a.flat) - {'air'})
    ids = {name:i for i,name in enumerate(palette)}
    assert len(palette) <= 256
    data = np.fromiter((ids[v] for v in a.flat), np.uint8, count=a.size).reshape(a.shape)
    meta = json.dumps(dict(key=key, palette=palette),separators=(',',':')).encode('utf8')
    MAPS.mkdir(parents=True, exist_ok=True)
    raw = b'BLK1' + struct.pack('>I',len(meta)) + meta + data.tobytes()
    (MAPS/(key+'.blocks.gz')).write_bytes(gzip.compress(raw,mtime=0))
    print(key, 'materials', len(palette)-1, 'blocks', np.count_nonzero(data),
          'air gaps', np.sum((data[:,:,:-1]==0)&(data[:,:,1:]!=0)),
          'above 6', np.count_nonzero(data[:,:,26:]), 'isolated segments before pruning', count)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('work', type=Path)
    parser.add_argument('--maps', nargs='+', default=['rift','abyss'], choices=['rift','abyss'])
    parser.add_argument('--source',type=Path,help='Directory produced by anvil.py')
    args = parser.parse_args()
    if 'rift' in args.maps and not args.source:
        parser.error('The three-lane build needs --source')
    for name in args.maps:
        bake(args.work, name, args.source)
