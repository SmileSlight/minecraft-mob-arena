"""Read the project's runtime costume in its native bind space.
The review root is an editor helper at Y=24. ModelPart's first node is
already at the ground plane, so this origin is subtracted exactly once.
"""
from base64 import b64encode
from functools import lru_cache
from pathlib import Path
from struct import unpack

ASSETS=Path(__file__).resolve().parents[3]/'src/main/resources/assets/mobarena'
SOURCE=ASSETS/'ender_dragon_shyvana.bin'
RIGS=('ender_dragon','ender_dragon_grounded')
TRI_BYTES=61

def bind(hero):
    if hero not in RIGS:raise ValueError(hero)
    bones={'root':dict(parent=None,offset=[0,24,0],rotation=[0]*3,boxes=[])}
    keys=[]
    with SOURCE.open('rb') as f:
        tag,version,n=unpack('>4sHH',f.read(8))
        if tag!=b'SHYV' or version!=1:raise ValueError('Unknown project costume version')
        for i in range(n):
            name=f.read(f.read(1)[0]).decode('utf8')
            p,x,y,z,count=unpack('>h3fi',f.read(18))
            if not (-1<=p<i and count>=0 and name not in bones):raise ValueError(name)
            if p<0:y-=24
            node=bones[name]=dict(parent='root' if p<0 else keys[p],offset=[x,y,z],rotation=[0]*3,boxes=[])
            if count:
                raw=f.read(TRI_BYTES*count)
                if len(raw)!=TRI_BYTES*count:raise ValueError('Truncated dragon mesh')
                node['triangles']=b64encode(raw).decode('ascii')
            keys.append(name)
        if f.read(1):raise ValueError('Unexpected client costume tail')
    from dragon_review.seams import attach
    attach(bones)
    return bones

@lru_cache(maxsize=2)
def atlas(hero):
    if hero not in RIGS:raise ValueError(hero)
    png=(ASSETS/'textures/entity/costume'/f'{hero}.png').read_bytes()
    return 'data:image/png;base64,'+b64encode(png).decode('ascii')
