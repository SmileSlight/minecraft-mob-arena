"""Orthographic depth sampling of Blender triangle corners with wrapping UVs."""
import argparse
from pathlib import Path
import json
import numpy as np
from numba import njit
from PIL import Image


def mesh(work, key):
    path = work/key
    triangles = np.load(path/'mesh.npy')
    xyz = triangles[:,:9].reshape(-1,3,3)
    x,y,z = xyz.transpose(2,0,1).copy()
    if key=='rift':
        # The source has blue in the north-east. Rotate the entire map 180 degrees.
        xyz[:,:,0] = (1256-x)/144
        xyz[:,:,1] = (y+9)/144
        xyz[:,:,2] = (-498-z)/144
    else:
        # Deck is offset from the authoring origin and the original bridge runs north/south.
        across = (x+.0096)*330
        along = z*396
        xyz[:,:,0],xyz[:,:,2] = across-along,across+along
        xyz[:,:,1] = (y-.01225)*494
    return triangles, json.loads((path/'materials.json').read_text('utf8'))


@njit(cache=True)
def draw(tris, img, mid, tex, bg, height, ids, n, ceiling):
    scale=n/225
    for t in tris:
        ax,ay,az,bx,by,bz,cx,cy,cz,au,av,bu,bv,cu,cv,_,_=t
        if min(ay,by,cy)>ceiling: continue
        det=(bx-ax)*(cz-az)-(cx-ax)*(bz-az)
        if abs(det)<1e-10:continue
        x0=max(0,int((min(ax,bx,cx)+112.5)*scale))
        x1=min(n,int((max(ax,bx,cx)+112.5)*scale+1))
        z0=max(0,int((min(az,bz,cz)+112.5)*scale))
        z1=min(n,int((max(az,bz,cz)+112.5)*scale+1))
        for r in range(z0,z1):
            dz=(r+.5)/scale-112.5-az
            for col in range(x0,x1):
                dx=(col+.5)/scale-112.5-ax
                b=(dx*(cz-az)-dz*(cx-ax))/det
                c=((bx-ax)*dz-(bz-az)*dx)/det
                a=1-b-c
                if min(a,b,c)<-1e-6:continue
                h=a*ay+b*by+c*cy
                if h<height[r,col] or h>ceiling:continue
                u=(a*au+b*bu+c*cu)%1
                v=(a*av+b*bv+c*cv)%1
                p=tex[int(v*tex.shape[0])%tex.shape[0],int(u*tex.shape[1])%tex.shape[1]]
                alpha=p[3]/255.
                if alpha<.22:continue
                for k in range(3):
                    img[r,col,k]=p[k]*alpha+(1-alpha)*img[r,col,k]
                height[r,col]=h
                ids[r,col]=mid


def render(work,key,n,tri,materials,skip=(),ceiling=999):
    img=np.zeros((n,n,3),np.uint8)
    height=np.full((n,n),-1000,np.float32)
    ids=np.full((n,n),255,np.uint8)
    for i,m in enumerate(materials):
        if i in skip:continue
        if 'color' in m:
            tex=np.array(Image.open(work/key/m['color']).convert('RGBA'))
        else:tex=np.full((1,1,4),255,np.uint8)
        if m['factor']!=[1,1,1,1]:
            tex[:,:,:3]=(tex[:,:,:3]*np.power(m['factor'][:3],1/2.2)).clip(0,255)
        draw(tri[tri[:,15]==i],img,i,tex,0,height,ids,n,ceiling)
    return img,height,ids


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('work',type=Path)
    parser.add_argument('--scale',type=int,default=12)
    args=parser.parse_args()
    for key in ['rift','abyss']:
        data,mats=mesh(args.work,key)
        skip=([0,12,13,14,15,16,17,18,19,20,21,22] if key=='rift' else [7,8,10,14,23,24,27,28,29,31])
        for layer,omit in [('top',skip),('base',skip+([23,24,25,26,27,28,29,30,31,11] if key=='rift' else [4,5,6,9,11,12,13,15,16,17,18,19,20,25,26,32,33,34,35,36,37]))]:
            img,height,ids=render(args.work,key,225*args.scale,data,mats,omit)
            path=args.work/key
            np.savez(path/(layer+'.npz'),rgb=img,y=height,mat=ids)
            Image.fromarray(img).resize((900,900),Image.Resampling.LANCZOS).save(path/(layer+'.png'))
            Image.fromarray(((height+2)*23).clip(0,255).astype('uint8')).resize((675,675)).save(path/(layer+'_h.png'))
            print(key,layer, np.percentile(height,[10,25,50,75,90]),flush=True)
