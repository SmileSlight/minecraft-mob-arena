"""Convert measured Blender height/UV layers into a compact block-column and navigation map."""
import argparse
import gzip
import json
from pathlib import Path
import struct

from PIL import Image
import numpy as np
from scipy import ndimage as nd
from scipy.spatial import cKDTree
from anchors import layout

MODULE=Path(__file__).resolve().parents[2]
MAPS=MODULE/'src/main/resources/data/mobarena/maps'
Z,X=np.mgrid[-112:113,-112:113]
ACROSS=(X+Z)/np.sqrt(2)
ALONG=(Z-X)/np.sqrt(2)
EDGE=np.maximum(np.abs(X),np.abs(Z))
ROCK,DECK,PIER,CHAIN,ABYSS,BEACON,GUARD,WATER,PATH,FOREST,ARCH=range(11)
PALETTE={'tuff':'62675b','polished_tuff':'606762','tuff_bricks':'647064','mossy_stone_bricks':'737968',
         'deepslate_tiles':'36363b','gray_concrete':'373a3e','cyan_terracotta':'565b5b','gray_terracotta':'3b2a24',
         'green_terracotta':'4c532a','green_concrete':'495b24','moss_block':'5b762a','green_wool':'556e1c',
         'dark_prismarine':'315954','warped_planks':'28766a','waxed_oxidized_copper':'52917c','blue_terracotta':'4b3d5c',
         'brown_terracotta':'4d3324','spruce_planks':'785632','dark_oak_planks':'422b14','spruce_wood':'3e3020',
         'mud_bricks':'89674e','dripstone_block':'866b5c','polished_deepslate':'3b393e','packed_mud':'8e6b50',
         'polished_andesite':'868686','stone_bricks':'7a797a','light_gray_concrete':'7d7d73','clay':'a1a6bb',
         'polished_diorite':'c1c1c3','calcite':'dedede','light_blue_terracotta':'716c89','light_blue_concrete':'82affb',
         'dark_oak_wood':'362313','polished_blackstone':'36313a','deepslate_bricks':'46454a','purple_terracotta':'754555'}


def mean(a):
    n=a.shape[0]//225
    return a.reshape(225,n,225,n,*a.shape[2:]).mean(axis=(1,3))


def disk(point,r):
    return (X-point[0])**2+(Z-point[1])**2<=r*r


def distance(path):
    near=np.full(X.shape,1e10)
    for (x,z),(x1,z1) in zip(path,path[1:]):
        a,b=x1-x,z1-z
        t=np.clip(((X-x)*a+(Z-z)*b)/(a*a+b*b),0,1)
        near=np.minimum(near,(X-x-t*a)**2+(Z-z-t*b)**2)
    return np.sqrt(near)


def islands(mask,minimum):
    labels,n=nd.label(mask,np.ones((3,3)))
    counts=np.bincount(labels.ravel())
    return (labels>0)&(counts[labels]>=minimum)


def anchors(plan):
    roads=np.minimum.reduce([distance(route) for route in plan['routes'] if route])
    safe=roads < (6.2 if plan['key']=='abyss' else 4.5)
    merchant=np.zeros_like(safe)
    shopwall=merchant.copy()
    for side,base in enumerate(plan['bases']):
        for k,r in [('nexus',7.5),('fountain',7.6),('shop',5.1)]:
            safe|=disk(base[k],r)
        for cell in base['guards']:safe|=disk(cell,4)
        sign=1-2*side
        sx,sz=base['shop']
        dx,dz=(X-sx)*sign,(Z-sz)*sign
        merchant|=(abs(dx)<=3)&(dz>=0)&(dz<=3)
        shopwall|=((abs(dx)==2)&(dz==1))|((abs(dx)<=2)&(dz==3))
    for _,kind,_,x,z in plan['camps']:
        safe|=disk((x,z),5.8 if kind in ('baron','dragon') else 3.6)
    return roads,safe,merchant,shopwall


def vegetation(mask,plan):
    groups,n=nd.label(mask,np.ones((3,3)))
    out=np.zeros_like(groups)
    patches=[]
    for i in range(1,n+1):
        z,x=np.where(groups==i)
        if len(x)<5:continue
        idx=((x-x.mean())**2+(z-z.mean())**2).argmin()
        patches.append([int(x[idx]-112),int(z[idx]-112),int(np.ptp(x)//2+1),int(np.ptp(z)//2+1)])
        out[z,x]=len(patches)
    plan['brushes']=patches
    return out


def rift(h,mat,plan,roads,safe):
    # Trees and rock faces are solid. Thin foliage cards form vision patches and never a wall.
    foliage=mean(mat==23)>.08
    s=mean(np.where((mat==23)|(mat==24),0,h.clip(0,10)))
    s=nd.gaussian_filter(s,.42)
    ridge=nd.binary_closing(s>1.12,iterations=1)
    ridge=islands(ridge,6)
    river=distance(plan['river'])
    for end in [(-36,-27),(36,27)]:
        safe|=(river<4.3)&disk(end,8)
    # Perimeter remains solid even at authoring holes beyond the original model.
    rim=(EDGE>=111)|((EDGE>=100)&(mean(h<-2)>.6))|((abs(X)+abs(Z)>196)&(X*Z>0))
    ridge=(ridge|rim)&~safe
    # Open the short passage behind the north parapet to wide units.
    ridge[(abs(X+5)<=2)&(Z>=-106)&(Z<-98)]=False
    ridge|=EDGE>=111
    brush=nd.binary_closing(foliage,iterations=1)&~ridge
    brush&=(roads>3.2)&(EDGE<106)
    surface=np.rint(s*.90).clip(2,8)
    surface[rim]=np.maximum(3,surface[rim])
    surface[~ridge]=0
    form=np.where(roads<5.6,PATH,ROCK)
    form[(river<7.5)&(roads>4)]=WATER
    form[ridge&((s>3.35)|(EDGE>102))]=FOREST
    return surface,np.full_like(X,-2),form,brush,(EDGE<111)


def abyss(h,mat,plan,roads,safe):
    across,along=abs(ACROSS),abs(ALONG)
    # Keep open air under the arches and chains. Compress the remote mountain range
    # vertically into a cool, distant valley so a match fits in the reserved airspace.
    depth=mean(np.where(h<-20,h,-155))
    valley=(-17+np.clip((depth+156.)*.075,-1.5,6.)).round()
    surface=valley.copy()
    bottom=surface-2
    form=np.full_like(X,ABYSS)
    deck=(across<=23.5)&(along<=136)
    support=(mean(mat==16)>.28)&~deck
    surface[support]=-8
    bottom[support]=-13
    form[support]=ARCH
    surface[deck]=0
    bottom[deck]=-4
    form[deck]=DECK
    # A broad flat path at the centre. The broken edge is always backed by a physical parapet.
    width=nd.gaussian_filter(mean(np.isin(mat,[2,3,0,4,5,6,9,17,18,19,20,26])),.45)
    edge=deck&((across>=16.2)|((across>10)&(width>.46))|(along>132))
    y=mean(h.clip(0,26))
    surface[edge]=np.rint(y[edge]*.7).clip(2,11)
    form[edge]=GUARD
    pier=(mean(mat==25)>.24)|((mean(mat==4)>.2)&(across>14))
    surface[pier]=np.rint(y[pier]*.28+5).clip(6,15)
    bottom[pier]=-20
    form[pier]=PIER
    lights=(mean(np.isin(mat,[5,6,9]))>.18)&(across>10)
    form[lights]=BEACON
    surface[lights]=np.rint(y[lights]*.62).clip(3,8)
    bottom[lights]=-5
    chain=(mean(mat==11)>.035)&~pier&~deck
    ch=mean(np.where(mat==11,h,0))/np.maximum(1e-6,mean(mat==11))
    surface[chain]=(ch[chain]*.42+1).round().clip(3,14)
    bottom[chain]=surface[chain]-1
    form[chain]=CHAIN
    # Adjacent rails and distant cliffs never participate in movement or ground targeting.
    inside=deck&(along<=133)&(across<=20)
    edge=deck&~inside&(surface<=0)
    surface[edge]=3
    form[edge]=GUARD
    surface[safe]=0
    bottom[safe]=-4
    form[safe]=DECK
    # The GLB's foliage cards are nearly vertical, so project their footprints along the bridge.
    brush=np.zeros_like(deck)
    for a,l,rx,rz in [(8,10,2.9,7),(7,41,2.8,5.5),(-8,28,2.8,5.5)]:
        for sign in [-1,1]:
            brush|=((ACROSS-sign*a)/rx)**2+((ALONG-sign*l)/rz)**2<=1
    return surface,bottom,form,brush&(surface==0),inside


def bake(work,key):
    plan=layout(key)
    path=work/key
    top=np.load(path/'top.npz')
    h,mat=top['y'],top['mat']
    roads,safe,merchant,shopwall=anchors(plan)
    surface,bottom,form,brush,inside=(rift if key=='rift' else abyss)(h,mat,plan,roads,safe)
    surface[merchant]=0
    bottom[merchant]=-2
    brush=vegetation(brush&~merchant,plan)
    wall=(surface!=0)|~inside|shopwall
    # A top projection occasionally leaves a tile isolated inside a mountain. Seal such pockets.
    regions,_=nd.label(~wall)
    pockets=(~wall)&(regions!=regions[112,112])
    surface[pockets]=3
    wall[pockets]=True
    form[pockets]=GUARD if key=='abyss' else FOREST
    painted=~merchant
    painted[0,:2]=False
    if key=='abyss':
        surface[0,:2]=-18
        bottom[0,:2]=-20
    else:surface[0,:2]=4
    assert not np.any(wall&safe&~shopwall),np.argwhere(wall&safe&~shopwall)[:3]
    assert np.all((bottom>=-20)&(bottom<surface)&(surface<=15))
    palette=np.array([list(bytes.fromhex(v)) for v in PALETTE.values()])
    choice=cKDTree(palette).query((mean(top['rgb'])*1.22).clip(0,255))[1]
    plan['palette']=list(PALETTE)
    flags=wall*1+inside*2+painted*4
    raw=np.stack([surface,bottom,flags,brush,choice,form],axis=2).astype('int16').astype('uint8').tobytes()
    header=json.dumps(plan,separators=(',',':')).encode('utf8')
    MAPS.mkdir(parents=True,exist_ok=True)
    (MAPS/(key+'.vox.gz')).write_bytes(gzip.compress(b'MAP1'+struct.pack('>I',len(header))+header+raw,mtime=0))
    np.savez(path/'grid.npz',height=surface,form=form,bottom=bottom,brush=brush,wall=wall,inside=inside,merchant=merchant)
    preview=np.array(Image.fromarray((top['rgb']*1.4).clip(0,255).astype('uint8')).resize((225,225)))
    preview[wall]=[42,44,51]
    preview[brush!=0]=[54,180,62]
    preview[roads<1.5]=[230,191,149]
    for _,_,_,x,z in plan['camps']:preview[disk((x,z),2)]=[215,92,156]
    Image.fromarray(preview).resize((900,900),Image.Resampling.NEAREST).save(path/'grid.png')
    print(key,'walkable',np.sum(~wall),'brush',len(plan['brushes']),'blocks',int((surface-bottom).sum()),flush=True)


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('work',type=Path)
    args=parser.parse_args()
    for key in ['rift','abyss']:bake(args.work,key)
