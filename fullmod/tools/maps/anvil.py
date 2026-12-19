"""Read just the terrain sections of a supplied 1.16.1 Anvil map. No entities or world scripts."""
import argparse
import io
import json
import zlib
from pathlib import Path
from zipfile import ZipFile
import nbtlib
import numpy as np


def terrain(file, work):
    work.mkdir(exist_ok=True,parents=True)
    blocks = {'air':0}
    volume = np.zeros((1024,1024,96),np.uint16)
    indices = np.arange(4096)
    with ZipFile(file) as archive:
        for rx in (-1,0):
            for rz in (-1,0):
                region = archive.read(f'region/r.{rx}.{rz}.mca')
                for chunk in range(1024):
                    start = int.from_bytes(region[chunk*4:chunk*4+3],'big')*4096
                    if not start: continue
                    size = int.from_bytes(region[start:start+4],'big')
                    if region[start+4]!=2:raise ValueError('Expected zlib section')
                    data = zlib.decompress(region[start+5:start+4+size])
                    node = nbtlib.File.parse(io.BytesIO(data))['Level']
                    x,z = 512+int(node['xPos'])*16,512+int(node['zPos'])*16
                    for section in node.get('Sections',[]):
                        y=int(section['Y'])*16
                        if 'BlockStates' not in section or y<0 or y>=96:continue
                        palette=[]
                        for cell in section['Palette']:
                            name=str(cell['Name']).removeprefix('minecraft:')
                            palette.append(blocks.setdefault(name,len(blocks)))
                        bits = max(4,(len(palette)-1).bit_length())
                        stride = 64//bits
                        longs = np.asarray(section['BlockStates'],dtype=np.int64)
                        if len(longs) == bits*64 and 64 % bits != 0:
                            # Untouched 1.14/1.15 chunks still pack values across word boundaries.
                            raw = np.unpackbits(longs.astype('<i8').view(np.uint8),bitorder='little')
                            ids = raw.reshape(4096,bits) @ (1 << np.arange(bits))
                        else:
                            ids = (longs[indices//stride] >> ((indices%stride)*bits)) & ((1<<bits)-1)
                        volume[z:z+16,x:x+16,y:y+16]=np.asarray(palette,np.uint16)[ids].reshape(16,16,16).transpose(1,2,0)
    np.save(work/'blocks.npy', volume)
    (work/'names.json').write_text(json.dumps(list(blocks)),encoding='utf8')


if __name__=='__main__':
    args = argparse.ArgumentParser()
    args.add_argument('archive', type=Path)
    args.add_argument('output', type=Path)
    p=args.parse_args()
    terrain(p.archive,p.output)
