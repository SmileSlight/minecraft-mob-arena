"""Bake game-facing albedo, shaft shadows and contact detail onto the measured voxel caps."""
import argparse
from pathlib import Path
import numpy as np
from PIL import Image,ImageFilter
from scipy import ndimage as nd
from anchors import layout
from voxelize import MODULE,ABYSS,PIER,CHAIN,BEACON,ACROSS,ALONG

ROOT=MODULE/'src/main/resources/assets/mobarena/textures'


def enlarge(src,n):
    return np.asarray(Image.fromarray(src.astype(np.float32)).resize((n,n),Image.Resampling.BILINEAR))


def sockets(img,plan,scale):
    # Bands cut into the paving, preserving the underlying UV tile pattern and leaving the
    # moving/destructible object itself entirely in the server's hands.
    for team,b in enumerate(plan['bases']):
        tone=[52,183,211] if not team else [226,89,73]
        brass=[206,171,107]
        details=[(b['nexus'],5.3),(b['fountain'],6.45)]+[(p,2.9) for p in b['guards']]
        for lane in plan['lanes']:
            details += [(b['inhibitor'][lane],3.45)]+[(p,3.1) for p in b['tower'][lane]]
        for (dx,dz),r in details:
            cx,cz=(dx+112.5)*scale,(dz+112.5)*scale
            x0,x1=max(0,int(cx-scale*(r+2))),int(cx+scale*(r+2))
            z0,z1=max(0,int(cz-scale*(r+2))),int(cz+scale*(r+2))
            section=img[z0:z1,x0:x1,:]
            z,x=np.indices(section.shape[:2],np.float32)
            x,z=(x+x0+.5-cx)/scale,(z+z0+.5-cz)/scale
            d=np.hypot(x,z)
            a=np.arctan2(x,z)
            cut=(np.cos(a*12)>.97)
            section*=1-.24*np.exp(-((d-r)/.45)**2)[:,:,None]
            stone=section.mean(axis=2)*.34+np.cos(a*8)*2+np.cos(d*6)*3
            plinth=stone[:,:,None]+[52,61,65]
            section[d<r]=plinth[d<r]
            for radius,width,color,alpha in [(r,.13,[42,45,52],.9),(r-.19,.075,brass,.83),(r-.52,.11,tone,.80),
                                              (r-.81,.045,brass,.5),(r*.48,.08,[31,40,44],.8)]:
                stroke=(np.abs(d-radius)<width)&(~cut if color==tone else True)
                section[stroke]=section[stroke]*(1-alpha)+np.array(color)*alpha
            section[(d>r-.68)&(d<r-.29)&(np.cos(a*8)>.986)]=brass
            section+=np.exp(-((d-r+.55)/.4)**2)[:,:,None]*np.array(tone)*.145


def bake(work,key):
    path=work/key
    grid=np.load(path/'grid.npz')
    top=np.load(path/'top.npz')
    rgb=top['rgb'].astype('float32')
    ids=top['mat']
    h=grid['height'].astype('float32')
    form=grid['form']
    n=len(rgb)
    scale=n//225
    def mask(a):return np.repeat(np.repeat(a,scale,axis=0),scale,axis=1)
    if key=='rift':
        luma=rgb.mean(axis=2)
        # Empty outer faces become mossy cliff tops. Dynamic props were excluded at raster time.
        rgb[ids==255]=[41,62,60]
        rgb*=1.38
        rgb+=np.array([3,9,13])
        rgb[ids==7]=rgb[ids==7]*[.73,1.18,1.27]+[0,4,9]
        rgb[ids==23]=rgb[ids==23]*[.78,1.31,.97]
        rgb[ids==1]=rgb[ids==1]*[.90,1.04,.97]
        rgb[ids==10]*=1.08
    else:
        # Spring bridge: tint the compressed mountains with distance fog, leaving the
        # fire baskets, chain links, eroded stone and original timber walkway distinct.
        far=mask(form==ABYSS)
        rgb[far]=rgb[far]*[.23,.35,.41]+[10,23,37]
        rgb[ids==1]=rgb[ids==1]*[.80,.93,1.06]+[6,9,8]
        rgb[ids==30]=rgb[ids==30]*[1.17,1.19,1.18]+[12,15,21]
        rgb[ids==25]=rgb[ids==25]*[.72,.83,.90]+[7,9,16]
        rgb[ids==4]*=[1.06,1.09,1.13]
        chain=mask(form==CHAIN)
        rgb[chain]=rgb[chain]*[.37,.33,.27]+[58,51,40]
        beacon=mask(form==BEACON)
        rgb[beacon]=rgb[beacon]*[1.14,.91,.73]+[42,26,8]
        for side in (-1,1):
            t=nd.gaussian_filter(((grid['brush']>0)&(np.sign(ACROSS)==side)).astype('float32'),.7)
            rgb*=1+enlarge(t,n)[:,:,None]*np.array([-.52,-.23,-.50])
        # Thin bronze edging follows the central path even where a carved surface slopes.
        x=(np.arange(n,dtype=np.float32)+.5)/scale-112.5
        width=np.abs(x[:,None]+x[None,:])*.707107
        run=np.abs(x[:,None]-x[None,:])*.707107
        band=(abs(width-3.25)<.065)&(run<116)&(np.mod(run,3.5)<3.3)
        rgb[band]=rgb[band]*.45+np.array([199,160,93])*.55
    # Compute directional sunlight, then soften it in world space. Downwards discontinuities
    # receive contact shading without changing the physical walkable height of a single cell.
    shade=np.zeros_like(h)
    for travel in range(1,10):
        source=nd.shift(h,(round(.78*travel),-round(.51*travel)),order=0,mode='nearest')
        shade=np.maximum(shade,np.clip((source-h-travel*1.27)/1.35,0,1))
    ao=nd.gaussian_filter(np.clip((nd.maximum_filter(h,3)-h)*.43,0,1),.7)
    shadow=nd.gaussian_filter(shade,.74)
    normal=np.clip((nd.shift(h,(1,-1),order=0)-h)/2,-1,1)
    light=(1.05-.19*shadow-.20*ao-.04*normal).clip(.62,1.15)
    rgb*=enlarge(light,n)[:,:,None]
    sockets(rgb,layout(key),scale)
    final=Image.fromarray(rgb.clip(0,255).astype('uint8'))
    # Use a shared colour table within each surface. This keeps both client textures in
    # a normal distributable Fabric jar and avoids the wire cost of sending map textures.
    dest=ROOT/'maps'
    preview=ROOT/'gui/maps'
    for d in (dest,preview):d.mkdir(exist_ok=True,parents=True)
    base=final.resize((1024,1024),Image.Resampling.LANCZOS)
    small=base.filter(ImageFilter.UnsharpMask(radius=1.7,percent=80,threshold=3))
    small.save(preview/(key+'.png'))
    (preview/(key+'.png.mcmeta')).write_text('{"texture":{"blur":true}}\n',encoding='utf8')
    palette=base.quantize(colors=256)
    big=final.resize((4096,4096),Image.Resampling.LANCZOS).quantize(palette=palette,dither=Image.Dither.NONE)
    big.save(dest/(key+'.png'),compress_level=6)
    print(key, (dest/(key+'.png')).stat().st_size,flush=True)


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('work',type=Path)
    args=parser.parse_args()
    for key in ['rift','abyss']:bake(args.work,key)
