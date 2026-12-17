"""Paint the 19 new kits at 256px, and render their matching mesh portraits.

Run with py -B art/v14_icons.py --skills, --portraits, or both after mesh baking.
Add --preview ../docs/acceptance/v14/icons.png for the Chinese contact sheet.
Only the optional contact sheet requires a locally installed Chinese font.
"""
import argparse
from functools import lru_cache
from io import BytesIO
import json
from math import cos, sin, hypot, pi, radians
from pathlib import Path
from random import Random

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont


ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/mobarena'
OUT = ASSETS / 'textures'
SLOTS = ('basic', 'passive', 'q', 'w', 'e', 'r')
# Sorcery, accent, carapace, frame inlay. Keep the palette recognizable in a row.
HEROES = {
    'shulker': 'ce75ff ffc657 9777ea cb9cf9',
    'endermite': 'f653dc 9d71ff 7457ba bc79df',
    'breeze': '46f6fa ffaf5c 84bce0 9eeffc',
    'creaking': 'ffae32 d8eab7 988779 b8a48a',
    'evoker': '6af3ad ffc048 ecdec7 75c6a2',
    'vex': '7bdcff ff3f65 8da6f1 8cbdec',
    'illusioner': 'b27eff 67f6ef f8bc58 ad8fe7',
    'witch': 'acff45 ff5bcd a272ca aed572',
    'bogged': 'b6fa4d ed76ec 7fbc63 98af68',
    'parched': 'ffbc34 ff6337 f2d88d e5ab53',
    'vindicator': 'ff4248 d3f5ff 93a7c3 c0c4d7',
    'husk': 'f8a446 e94c36 77bcac e9b974',
    'hoglin': 'ff8e32 ffe4b5 c66845 f2a755',
    'zoglin': 'c3eb48 ff344a 86a566 c5bc73',
    'giant': '85cfed ffb74a b2bac8 bdced7',
    'zombie_villager': '35f4ae ffd367 6cbaa7 f5c463',
    'camel_husk': 'ffd858 29e4cd da835a e8c876',
    'zombie_horse': '50f7b0 a885ff a1c7bf 7cc3b7',
    'zombie_nautilus': '4cbdff ff8065 caffef 86cce3',
}
U = 2
SIZE = 128 * U
INK = (4, 6, 15)
WHITE = (255, 251, 230)
GOLD = (255, 188, 77)
RED = (246, 47, 58)
MINT = (40, 255, 157)


def rgb(code):
    return tuple(bytes.fromhex(code))


def mix(a, b, t):
    return tuple(round(x * (1 - t) + y * t) for x, y in zip(a, b))


def tint(c, t):
    return mix(INK, c, t) if t < 1 else mix(c, WHITE, min(1, t - 1))


def xy(p):
    return tuple(round(x * U) for x in p)


def axis(a, b, x, y):
    """A point in the local frame that starts at a and points towards b."""
    dx, dy = b[0] - a[0], b[1] - a[1]
    d = hypot(dx, dy) or 1
    return a[0] + (x * dx - y * dy) / d, a[1] + (x * dy + y * dx) / d


def polar(x, y, r, deg):
    return x + r * cos(radians(deg)), y + r * sin(radians(deg))


@lru_cache(maxsize=256)
def halo(r, c):
    img = Image.new('RGBA', (2 * r, 2 * r))
    draw = ImageDraw.Draw(img)
    for i in range(r, 0, -1):
        draw.ellipse((r-i, r-i, r+i-1, r+i-1), c + (int(240 * (1 - i / r) ** 2.3),))
    return img


class Panel:
    def __init__(self, hero, slot):
        self.a, self.b, self.m, self.f = map(rgb, HEROES[hero].split())
        self.rng = Random(f'{hero}:{slot}')
        self.canvas = Image.new('RGB', (SIZE, SIZE), INK)
        self.draw = ImageDraw.Draw(self.canvas)
        self.slot = slot
        self.hero = hero
        self.backdrop()

    def polygon(self, pts, c, edge=None, width=1):
        self.draw.polygon([xy(p) for p in pts], fill=c, outline=edge, width=max(1, round(width*U)))

    def line(self, pts, c, w=1):
        self.draw.line([xy(p) for p in pts], fill=c, width=max(1, round(w*U)), joint='curve')

    def oval(self, x, y, rx, ry, c, edge=None, width=1):
        self.draw.ellipse(xy((x-rx,y-ry)) + xy((x+rx,y+ry)), fill=c, outline=edge, width=max(1,round(width*U)))

    def glow(self, x, y, r, c):
        s = round(U*r)
        im = halo(s, c)
        self.canvas.paste(im,(round(x*U)-s,round(y*U)-s),im)

    def gleam(self, x, y, r, c):
        self.glow(x,y,r*2,c)
        for f,k in ((1,c),(.63,WHITE)):
            d = r*f
            self.polygon([(x-d,y),(x-d*.12,y-d*.11),(x,y-d*1.2),(x+d*.12,y-d*.11),
                          (x+d,y),(x+d*.12,y+d*.11),(x,y+d*1.25),(x-d*.12,y+d*.11)],k)

    def burst(self, x, y, c, count=20, radius=48, angle=0, spread=360):
        for _ in range(count):
            a = self.rng.uniform(angle-spread/2, angle+spread/2)
            r = self.rng.uniform(radius*.38,radius)
            w = self.rng.uniform(.3,2.4)
            self.polygon([polar(x,y,r*.36,a),polar(x,y,r*.85,a+w),polar(x,y,r,a)],
                         tint(c,self.rng.uniform(.38,1.45)))
            if self.rng.randrange(4)==0:
                self.gleam(*polar(x,y,r*.9,a), w+1,c)

    def backdrop(self):
        a,b = self.a,self.b
        self.glow(64,63,92,tint(a,.57))
        self.glow(84,36,47,tint(b,.4))
        self.glow(36,91,50,tint(b,.46))
        for i in range(42):
            deg = self.rng.random()*360
            r = self.rng.uniform(24,71)
            c = tint(self.rng.choice((a,b)),self.rng.uniform(.07,.24))
            self.polygon([polar(64,64,r,deg), polar(64,64,r*.72,deg+3),
                          polar(64,64,r*.45,deg-10),polar(64,64,r*.8,deg-3)],c)
        for i in range(81):
            x,y = self.rng.randrange(11,117),self.rng.randrange(11,117)
            self.oval(x,y,.55,.55,tint(self.rng.choice((a,b)),self.rng.uniform(.12,.95)))
        for i in range(7):
            self.gleam(self.rng.uniform(19,109), self.rng.uniform(19,109), self.rng.uniform(1.7,4), self.rng.choice((a,b)))

    def ribbon(self, pts, w, c, dark=True, peak=.48):
        """A cut-glass curved slash with lit edge, belly and tapered glint."""
        pts = list(pts)
        pos, neg, glint = [], [], []
        for i,p in enumerate(pts):
            a,b = pts[max(0,i-1)],pts[min(i+1,len(pts)-1)]
            t = i/(len(pts)-1)
            k = w * sin(pi/2 * (t/peak if t < peak else (1-t)/(1-peak))) ** .85
            d = hypot(p[0]-a[0],p[1]-a[1])
            pos.append(axis(a,b,d,k*.6))
            neg.append(axis(a,b,d,-k*.45))
            glint.append(axis(a,b,d,-k*.28))
        if dark:
            self.line(pos,INK,2.5)
            self.line(neg,INK,2.5)
        self.polygon(pos+neg[::-1],tint(c,.55))
        self.polygon(pts+neg[::-1],c)
        self.polygon(glint+neg[::-1],tint(c,1.7))
        self.line(glint,WHITE,.6)

    def arc(self, x, y, rx, ry, start, end, w, c, tilt=0, dark=False):
        angle = radians(tilt)
        def pos(i):
            dx,dy = polar(0,0,1,start+(end-start)*i/42)
            return (x+rx*dx*cos(angle)-ry*dy*sin(angle),y+rx*dx*sin(angle)+ry*dy*cos(angle))
        self.ribbon([pos(i) for i in range(43)],w,c,dark)

    def slash(self, a, mid, b, w, c, dark=True, peak=.48):
        def point(i):
            t=i/28
            return tuple((1-t)**2*a[j]+2*t*(1-t)*mid[j]+t**2*b[j] for j in (0,1))
        self.ribbon([point(i) for i in range(29)],w,c,dark,peak)

    def ring(self, x, y, rx, ry, c, strength=2):
        for w,f in ((strength+3,.36),(strength,1.05),(.7,1.82)):
            self.oval(x,y,rx+w*.42,ry+w*.42,None,tint(c,f),w)

    def jewel(self, x,y, r, c, stretch=1.26):
        h=r*stretch
        p=[(x,y-h),(x+r,y),(x,y+h),(x-r,y)]
        self.polygon(p,INK,INK,2)
        for i,f in enumerate((.76,.44,1,1.6)):
            self.polygon([p[i],p[(i+1)%4],(x-.14*r,y-.13*h)],tint(c,f))
        self.polygon(p,None,tint(c,1.45),.75)
        self.line([(x-r*.53,y),(x,y-h*.7),(x+r*.44,y)],tint(c,1.8),.9)
        self.gleam(x-r*.54,y-h*.41,r*.41,c)

    def orb(self,x,y,r,c,metal=False):
        self.glow(x,y,2.4*r,c)
        self.oval(x,y,r+1.75,r+1.75,INK)
        for i in range(14):
            t=i/15
            self.oval(x-r*t*.26,y-r*t*.38,r*(1-t),r*(1-t),tint(c,.32+1.48*t))
        self.arc(x,y,r*.88,r*.88,10,148,r*.14,c)
        self.arc(x,y,r*.92,r*.92,194,293,r*.12,tint(c,1.6))
        if not metal:
            self.oval(x+r*.26,y+r*.3,r*.37,r*.15,tint(c,.81))
        self.gleam(x-r*.48,y-r*.47,r*.63,c)

    def plate(self, pts, c, light=(.3,.5,.76,1.46), seam=1.6):
        x=sum(p[0] for p in pts)/len(pts)
        y=sum(p[1] for p in pts)/len(pts)
        self.line(pts+[pts[0]],INK,seam*2.2)
        for i,p in enumerate(pts):
            q=pts[(i+1)%len(pts)]
            v=light[i%len(light)]
            self.polygon([p,q,(x,y)], tint(c,v))
            self.line([p,q],tint(c,min(v+.37,1.92)),seam*.65)

    def spike(self,origin,tip,w,c):
        side = axis(origin,tip,w*.14,w)
        back = axis(origin,tip,0,-w*.88)
        ridge = axis(origin,tip,-w*.52,0)
        self.plate([origin,side,tip,back,ridge],c,(.25,.64,1.34,.77,.45),min(1.45,w/4))
        self.line([origin,tip],tint(c,1.55),w*.12)

    def shard_field(self,x,y,c,count=11):
        for _ in range(count):
            a=self.rng.uniform(0,360)
            d=self.rng.uniform(26,39)
            p=polar(x,y,d,a)
            self.spike(p,polar(*p,self.rng.uniform(5,14),a+18),self.rng.uniform(1.9,4),c)

    def beam(self,start,end,c,w=10):
        for factor,f in ((1.9,.17),(1.27,.44),(.89,1),(.28,1.78)):
            self.line([start,end],tint(c,f),w*factor)
        self.gleam(*end,w*1.2,c)

    def outlined(self,pts,c,w):
        self.line(pts,INK,w+3)
        self.line(pts,tint(c,.5),w)
        self.line(pts,c,w*.58)
        self.line(pts,tint(c,1.58),w*.18)

    def spiral(self,x,y,r,c,turns=1.8,sy=.8):
        pts=[]
        for i in range(95):
            t=i/94
            u,v=polar(0,0,r*(1-t*.9),t*turns*360-70)
            pts.append((x+u,y+v*sy))
        self.ribbon(pts,r*.17,c)
        self.gleam(x,y,r*.31,c)

    def frame(self):
        gold = self.f
        for i in range(14):
            shade=(.02,.53,1.48,1.01,.23,.49,.31,.36,.39,.36,.29,.14,.68,.05)[i]
            self.draw.rectangle(xy((i,i,127.5-i,127.5-i)),outline=tint(gold,shade),width=U)
        for s in range(4):
            for x in range(13,115):
                for _ in range(2):
                    y=self.rng.randrange(5,11)
                    coords=((x,y),(128-x,128-y),(y,128-x),(128-y,x))[s]
                    self.line([coords,(coords[0]+(s<2)*1.3,coords[1]+(s>1)*1.3)],
                              tint(gold,self.rng.random()*.36+.18),.7)
        for side in (-1,1):
            for j in (-1,1):
                x,y=64+side*53,64+j*53
                for i,col in enumerate((INK,tint(gold,.58),tint(gold,1.55),tint(gold,.93),tint(gold,.55),INK)):
                    h=10-i
                    self.polygon([(x+u*h,y+v*h)for u,v in ((-.66,-1),(.66,-1),(1,-.66),(1,.66),
                                  (.66,1),(-.66,1),(-1,.66),(-1,-.66))],col)
                self.jewel(x,y,3.6,self.b if self.slot!='r' else self.a,1.1)
        if self.slot=='r':
            for s in (-1,1):
                y=64+s*56
                self.plate([(45,y),(64,y+s*6),(83,y),(64,y-s*8)],gold,(.37,.85,.62,1.36),1)
                self.jewel(64,y,5.2,self.b,1.15)

    def finish(self):
        # Small additive bloom on the lit edges. Keep outlines dark for the HUD.
        lit = self.canvas.point(lambda v: max(0, min(255, (v-148)*2)))
        self.canvas = ImageChops.add(self.canvas,lit.filter(ImageFilter.GaussianBlur(5)).point(lambda v:v*.51))
        self.canvas = ImageChops.add(self.canvas,lit.filter(ImageFilter.GaussianBlur(13)).point(lambda v:v*.28))
        self.draw = ImageDraw.Draw(self.canvas)
        self.frame()
        noise = Image.new('L',(128,128))
        noise.putdata([self.rng.randrange(104,153) for _ in range(128**2)])
        noise = noise.resize((SIZE,SIZE), Image.Resampling.NEAREST).convert('RGB')
        grain = ImageChops.add(self.canvas,noise,offset=-128)
        return Image.blend(self.canvas,grain,.42)


    def shield(self,x,y,r,c,cracked=False):
        def edge(r):
            return [(x+i*r,y+j*r) for i,j in ((0,-1.1),(.91,-.75),(.77,.36),(.42,.81),
                    (0,1.1),(-.42,.81),(-.77,.36),(-.91,-.75))]
        self.plate(edge(r),self.f,(1.2,.77,.45,.43,.89,1.16,1.32,1.7),2)
        self.plate(edge(r*.8),c,(.58,.29,.37,.52,.75,.87,1.1,.88))
        self.polygon(edge(.68*r),None,tint(c,1.6),1)
        if cracked:
            cut=[(x+r*.45,y-r*1.22),(x-.26*r,y),(x+.11*r,y-.03*r),(x-.39*r,y+1.2*r)]
            self.line(cut,INK,r*.35)
            self.line(cut,self.a,r*.14)
            self.line(cut,WHITE,1.5)
            self.burst(x,y,self.a,12,r*.86)
        else:
            self.jewel(x,y,r*.42,self.b,1.44)

    def eye(self,x,y,r,c,blink=False):
        for k,v in ((1,INK),(.9,c),(.8,tint(c,.31))):
            self.polygon([(x-r*k,y),(x-r*.45*k,y-.52*r*k),(x+r*.23*k,y-.6*r*k),
                          (x+r*k,y),(x+r*.45*k,y+.5*r*k),(x-r*.33*k,y+.61*r*k)],v)
        self.orb(x,y,r*.41,c)
        self.polygon([(x,y-r*.38),(x-r*.11,y-.1*r),(x,y+r*.41),(x+r*.1,y)],INK)
        self.gleam(x+r*.13,y-r*.16,r*.24,c)
        if blink:
            self.slash((x-r*.88,y+r*.9),(x-.21*r,y+r*.22),(x+r*.92,y-r*.95),r*.31,self.b)

    def arrow(self,x,y,deg,size,c,trail=True):
        base=polar(x,y,-size,deg)
        tip=(x,y)
        if trail:
            self.burst(x-size*.26,y+size*.24,c,12,size*.8,deg+180,42)
            self.beam(base,tip,c,size*.073)
        self.outlined([base,tip],self.m,size*.045)
        for s in [-1,1]:
            self.plate([axis(tip,base,size*u,size*v*s) for u,v in
                        [(0,0),(.38,.17),(.31,.055),(.48,0)]],c,(1.26,.55,.3,.97),1)
            self.polygon([axis(base,tip,size*u,size*v*s) for u,v in
                         [(.03,0),(-.025,.09),(.14,.085),(.25,0)]],tint(self.b,.9))
        self.gleam(*axis(tip,base,size*.26,0),size*.115,c)

    def bow(self):
        self.arrow(95,30,-44,87,self.a,False)
        self.line([(18,44),(34,94),(87,112)],WHITE,1)
        self.slash((18,44),(79,30),(87,112),12,self.m)
        self.slash((16,39),(79,45),(93,116),5,self.a,False)
        for x,y in ((21,41),(67,62),(89,111)):
            self.jewel(x,y,6,self.b)
        self.outlined([(57,54),(73,72)],self.f,5)
        self.jewel(67,63,5,self.a)

    def staff(self,c):
        self.outlined([(28,107),(80,48)],self.f,7)
        for i in range(5):
            x,y=35+i*6,100-i*7
            self.line([(x-3,y-2),(x+3,y+2)],WHITE,1.2)
        self.slash((49,32),(33,99),(101,72),12,self.m)
        self.orb(77,49,18,c)
        self.arc(77,49,35,31,62,247,4,self.a)
        self.jewel(53,72,9,self.b)
        self.spike((45,72),(25,56),5,c)
        self.spike((53,82),(66,105),5,c)

    def fang(self,x,y,r,angle,c):
        def p(u,v):
            a=radians(angle)
            return x+r*(u*cos(a)-v*sin(a)),y+r*(u*sin(a)+v*cos(a))
        self.polygon([p(u,v) for u,v in [(-.5,.25),(-.37,-.2),(-.17,-.67),(.66,-1),
                                (.26,-.46),(.33,.2),(0,.35)]],INK,INK,1.8)
        self.plate([p(-.45,.12),p(-.19,-.62),p(.66,-1),p(.14,-.43),p(.24,.18)],c,(1.32,1.79,.66,.32,.56),1)
        self.plate([p(-.52,-.11),p(.33,-.05),p(.3,.28),p(-.49,.21)],self.f,(1.13,.39,.58,.83),1.1)
        self.line([p(-.25,.1),p(-.14,-.39),p(.54,-.92)],tint(c,1.78),.9)

    def rip(self,deg,c,n=3):
        for i in range(n):
            y=(i-(n-1)/2)*16
            def p(u,v):return axis((64,64),polar(64,64,1,deg),u,v)
            self.slash(p(-52,y+22),p(-17,y-19),p(52,y+3),10,c)
            self.gleam(*p(27,y-3),5,c)

    def quake(self,x,y,c):
        self.burst(x,y,c,30,56,-90,138)
        self.arc(x,y,52,18,-32,208,7,c)
        for i in range(6):
            d=(i-2.5)*17
            self.line([(x,y),(x+d*.5,y+10),(x+d*.53-5,y+12),(x+d,y+25-abs(d)*.22)],c,2)
        for s in (-1,1):
            for i in range(3):
                self.spike((x+s*(23+i*8),y+1-i*5),(x+s*(29+i*9),y-16-i*6),6,self.m)

    def droplet(self,x,y,r,c):
        self.oval(x,y+r*.29,r*.75,r*.76,tint(c,.65),INK,1)
        self.polygon([(x-r*.72,y+.12*r),(x-r*.23,y-.59*r),(x,y-r*1.14),
                      (x+r*.69,y+.05*r)],tint(c,.73))
        self.oval(x,y+r*.32,r*.6,r*.6,c)
        self.arc(x,y+r*.31,r*.55,r*.54,10,140,r*.15,tint(c,1.6))
        self.slash((x,y-r*.89),(x-.61*r,y-.12*r),(x-.45*r,y+r*.45),r*.18,WHITE,False)
        self.gleam(x-r*.39,y-.07*r,r*.43,c)

    def vial(self,x,y,r,c,tilt=-22):
        def p(u,v):return axis((x,y),polar(x,y,1,tilt),u*r,v*r)
        def section(points,col,line=None):self.polygon([p(u,v) for u,v in points],col,line,1.7)
        section([(-.32,-1.1),(.32,-1.1),(.32,-.48),(.82,-.12),(.82,.56),(.36,1),(-.36,1),
                (-.82,.56),(-.82,-.12),(-.32,-.48)],tint(self.m,.33),tint(self.f,1.59))
        section([(-.69,.03),(-.27,.18),(.66,-.05),(.68,.5),(.33,.86),(-.34,.86),(-.68,.51)],c)
        section([(-.67,.42),(.4,.52),(.61,.4),(.25,.79),(-.31,.78)],tint(c,.58))
        self.plate([p(-.36,-1.45),p(.36,-1.45),p(.25,-.95),p(-.26,-.95)],GOLD)
        self.outlined([p(-.44,-1.03),p(.44,-1.03)],self.f,r*.18)
        self.line([p(-.51,.42),p(-.51,.08),p(-.21,-.21)],WHITE,2)
        self.gleam(*p(-.52,.12),r*.33,c)
        for u,v in ((-.14,.59),(.28,.16),(.06,.35),(-.09,-.24)):
            self.oval(*p(u,v),r*.075,r*.075,tint(c,1.61))

    def heal(self,x,y,r,c):
        self.glow(x,y,2*r,c)
        for i,t in [(1,.4),(.87,.98),(.62,1.71)]:
            s = r*i
            pts=[(-.34,-1),(.34,-1),(.34,-.34),(1,-.34),(1,.34),(.34,.34),
                 (.34,1),(-.34,1),(-.34,.34),(-1,.34),(-1,-.34),(-.34,-.34)]
            self.polygon([(x+s*u,y+s*v) for u,v in pts],tint(c,t))
        self.gleam(x-r*.3,y-r*.41,r*.56,c)

    def wing(self,x,y,s,c,scale=1):
        for i in range(5):
            p=(x,y+3*i)
            self.slash(p,(x+s*scale*(25-i),y+scale*(-12+i*9)),
                       (x+s*scale*(41-5*i),y+scale*(-42+16*i)),(11-i)*scale,c,True,.45)
        self.slash((x,y+13),(x+s*9,y-6),(x+s*scale*35,y-12),4,self.b)

    def spirit(self,x,y,r,c,horns=False):
        self.glow(x,y,r*1.9,c)
        for s in (-1,1):
            self.plate([(x,y-r),(x+s*r*.78,y-r*.48),(x+s*r*.82,y+r*.13),
                        (x+s*r*.48,y+r*.46),(x,y+r*.91)],c,(1.1,.48,.39,.26,.7),1)
            if horns:
                self.slash((x+s*r*.55,y-r*.32),(x+s*1.2*r,y-r*.54),
                           (x+s*r*1.03,y-1.36*r),r*.3,c)
            self.polygon([(x+s*r*.75,y-r*.35),(x+s*r*.65,y+.18*r),
                          (x+s*r*.09,y+.06*r)],INK)
            self.line([(x+s*r*.51,y-r*.11),(x+s*r*.16,y+.035*r)],self.b,r*.13)
            self.gleam(x+s*r*.41,y-.03*r,r*.18,self.b)
            self.spike((x+s*.31*r,y+.4*r),(x+s*r*.16,y+.91*r),.1*r,self.f)

    def longblade(self,x,y,deg,r,c):
        h=(x,y)
        p=lambda u,v:polar(*polar(x,y,u*r,deg),v*r,deg+90)
        self.outlined([h,p(-.29,0)],self.f,r*.12)
        self.plate([p(0,-.09),p(.6,-.14),p(1,0),p(.73,.11),p(.11,.08)],c,(.47,1.2,.68,.43,1.2))
        self.line([p(.08,0),p(.98,0)],WHITE,2)
        self.slash(p(.12,-.27),p(-.13,0),p(.12,.27),r*.12,self.b)
        self.jewel(x,y,r*.095,self.b)
        self.gleam(*p(.76,-.07),r*.13,c)

    def axe(self,x,y,r,c,angle):
        def p(a,b):return axis((x,y),polar(x,y,1,angle),r*a,r*b)
        self.outlined([p(0,-.62),p(0,1.39)],self.f,r*.13)
        for s in (-1,1):
            self.plate([p(0,-.37),p(.71*s,-.76),p(1.04*s,-.48),p(.93*s,.16),
                        p(.57*s,.52),p(.56*s,.08),p(0,-.11)],self.m,(1.45,.76,.43,.9,.55,.33,.7))
            self.slash(p(.73*s,-.79),p(1.37*s,-.32),p(.48*s,.58),r*.19,c)
            self.line([p(.39*s,-.25),p(.77*s,-.37),p(.72*s,-.08)],c,1.8)
        self.jewel(x,y,r*.24,c)
        self.gleam(*p(-.86,-.57),r*.3,c)

    def fist(self,x,y,r,c):
        def p(u,v):return axis((x,y),polar(x,y,1,-27),r*u,r*v)
        self.plate([p(-.76,-.48),p(.8,-.42),p(.77,.38),p(.37,.78),p(-.61,.8)],c)
        for i in range(4):
            dx=-.85+i*.46
            dy=-.8+abs(1.25-i)*.13
            self.plate([p(dx,dy),p(dx+.36,dy-.08),p(dx+.43,dy+.51),p(dx+.3,dy+.64),
                        p(dx-.03,dy+.55)],c,(1.51,.63,.24,.72,1.11))
        self.plate([p(-.95,-.14),p(-.08,-.16),p(-.04,.21),p(-.49,.27),p(-.68,.63)],c,(1.45,.55,.41,.82,.74))
        self.outlined([p(-.68,.85),p(.48,.85)],self.f,r*.18)
        self.jewel(*p(-.13,.85),r*.2,self.b)
        self.gleam(*p(-.38,-.8),r*.43,self.a)

    def hoof(self,x,y,r,c,deg=-33):
        def p(u,v):return axis((x,y),polar(x,y,1,deg),r*u,r*v)
        self.plate([p(-.46,-1.16),p(.46,-1.16),p(.31,-.41),p(.54,.35),p(-.52,.35)],self.m)
        self.plate([p(-.53,-.24),p(.49,-.24),p(.89,.66),p(.31,1),p(-.74,.83)],c,(1.34,.58,.37,.53,1))
        self.outlined([p(-.69,.69),p(.31,.83),p(.81,.55)],self.f,r*.14)
        self.jewel(*p(.17,-.2),r*.16,self.b)
        self.gleam(*p(.43,.77),r*.39,c)

    def storm(self,x,y,r,c):
        for i in range(5):
            v = r*(.4+i*.16)
            self.arc(x+(i-2)*2, y+r*(.72-i*.38),v,v*.4,177,513,r*.16,c,-15,i%2==0)
        self.gleam(x+r*.53,y-r*.73,r*.31,self.b)

    def speed(self,c,deg=-33,n=15):
        for i in range(n):
            a=polar(64,64,self.rng.uniform(-39,39),deg+90)
            low=polar(*a,-self.rng.uniform(34,65),deg)
            high=polar(*a,self.rng.uniform(7,54),deg)
            self.polygon([low,polar(*low,self.rng.uniform(.5,3),deg+90),high],tint(c,self.rng.uniform(.45,1.46)))

    def draw_kit(self):
        slot = self.slot
        a,b,m = self.a,self.b,self.m
        getattr(self, self.hero)(slot, a,b,m)
        return self.finish()


    def shulker(self,s,a,b,m):
        if s=='basic':
            self.speed(a)
            self.orb(70,56,24,b)
            self.arc(70,56,45,22,-20,250,6,a,-32,True)
            self.jewel(37,88,8,a)
        if s=='passive':
            self.shard_field(62,60,a)
            self.plate([(29,42),(64,28),(99,42),(63,59)],m,(.8,1.2,.7,1.5))
            for v in (-1,1):
                for y in (44,69):
                    self.plate([(64,y+15),(64+v*34,y),(64+v*33,y+24),(64,y+37)],m,
                               (1.15,.32,.21,.65) if v>0 else (1.43,.85,.65,.52))
            self.line([(32,68),(63,82),(96,68)],b,3)
            self.jewel(64,77,10,b)
        if s=='q':
            self.speed(m)
            self.burst(78,47,a,22,72,135,55)
            self.slash((18,106),(68,78),(61,40),11,a)
            self.orb(75,48,22,b)
            self.spiral(75,48,39,a,2)
        if s=='w':
            self.burst(64,86,b,20,65,-90,86)
            for y in [41,103]:
                self.plate([(31,y-16),(64,y-28),(97,y-16),(97,y-2),(64,y+7),(31,y-2)],m,(1.38,1.08,.6,.45,1.1,.61))
            self.oval(64,84,27,7,b)
            self.beam((64,84),(64,49),b,9)
            self.spike((64,56),(64,31),17,b)
            self.jewel(64,93,8,a)
        if s=='e':
            self.ring(64,75,43,25,a)
            self.shield(34,59,19,m)
            self.shield(94,59,19,m)
            self.shield(64,67,33,a)
            self.gleam(42,51,11,b)
        if s=='r':
            self.glow(64,64,53,b)
            self.spiral(64,64,51,a,1.8)
            self.orb(64,64,19,m)
            self.oval(64,64,16,16,INK,b,2)
            self.arc(64,64,46,8,12,338,6,b,-22)
            for i in [30,120,210,300]:
                self.spike(polar(64,64,44,i),polar(64,64,21,i),6,a)
                self.jewel(*polar(64,64,46,i),5,b)

    def endermite(self,s,a,b,m):
        if s=='basic':
            self.burst(64,71,a)
            for x,z in [(30,1),(98,-1)]:
                self.slash((x,31),(x-12*z,82),(64-4*z,87),17,b)
                for y in [49,61,73]:self.spike((x+z*(y-42)*.34,y),(x+z*24,y-2),5,a)
            self.gleam(64,83,12,a)
        if s=='passive':
            self.shield(58,64,36,m,True)
            self.droplet(83,81,18,a)
        if s=='q':
            self.speed(b,90)
            self.arc(64,61,44,35,170,368,15,b,0,True)
            self.arc(64,61,44,35,-9,188,13,a,0,True)
            for i in range(-2,3):
                x,dy=64+17*i,3*i*i
                self.spike((x,31+dy),(x+3,62-abs(i-1)*4),7,a)
                self.spike((x+4,91-dy),(x+1,63+abs(i+1)*4),7,b)
            self.gleam(61,61,13,a)
        if s=='w':
            self.speed(a)
            self.arc(64,61,27,47,-169,166,9,b,27,True)
            self.eye(63,60,28,a,True)
        if s=='e':
            self.ring(65,67,33,33,m)
            self.rip(-41,a)
            self.burst(86,51,b,15,30)
        if s=='r':
            self.spirit(54,57,33,b,True)
            self.longblade(88,85,-136,58,a)
            self.arc(64,64,43,38,190,430,7,a,-14)

    def breeze(self,s,a,b,m):
        if s=='basic':
            self.speed(a)
            self.orb(78,50,16,a)
            for j in (0,1):
                self.arc(60+j*14,65-j*13,22,35,-170,152,5,m if j else a,-44)
        if s=='passive':
            self.spiral(64,64,43,a,2.4,1)
            self.droplet(64,61,18,m)
            self.jewel(92,75,7,b)
        if s=='q':
            self.speed(a,-34)
            for i in (0,1,2):
                self.slash((25-i*5,29+i*18),(143-i*28,4+i*25),(96-i*16,99+i*4),14-i*3,a if i!=1 else m)
            self.gleam(90,39,14,b)
        if s=='w':
            self.burst(64,70,m)
            self.ring(64,70,42,23,a)
            self.arc(64,65,36,14,-30,212,6,b)
            self.slash((56,75),(96,56),(31,22),14,a)
            self.spike((49,32),(21,25),10,a)
        if s=='e':
            self.speed(m,-35)
            self.wing(65,64,-1,a,.95)
            self.spike((38,78),(108,34),11,a)
            self.arc(66,68,42,17,-45,218,6,b,-30)
        if s=='r':
            self.shard_field(64,60,b)
            self.storm(62,70,40,a)
            self.eye(65,39,21,b)

    def creaking(self,s,a,b,m):
        def branch(x,y,d,r):
            end=polar(x,y,r,d)
            self.outlined([(x,y),polar(x,y,r*.63,d+12),end],m,r*.23)
            for turn in [-31,37]:
                self.spike(polar(x,y,r*.46,d+13),polar(x,y,r*.78,d+turn),.08*r,b)
        if s=='basic':
            self.fist(55,71,29,m)
            for i in range(3):
                self.slash((30+i*15,67-i*8),(32+i*20,22-i*4),(63+i*20,44-i*6),9,b)
            self.jewel(54,70,9,a)
        if s=='passive':
            self.spirit(64,68,41,m)
            self.eye(62,61,30,a)
            self.heal(84,84,12,b)
        if s=='q':
            self.speed(m)
            for i in range(3):branch(29+i*9,93+i*4,-71+i*19,70)
            self.slash((50,104),(36,59),(88,31),6,a)
        if s=='w':
            for i in range(6):
                branch(*polar(64,63,23,i*60),i*60,24)
            self.shield(64,64,31,m)
            self.jewel(64,64,13,a)
        if s=='e':
            self.speed(a,-20)
            branch(23,72,-21,82)
            for i in [0,1]:
                self.slash((35,25+i*25),(108,29+i*19),(74,85+i*22),9,b)
            self.gleam(86,55,11,a)
        if s=='r':
            for x in (27,89):
                branch(x,95,-87,70)
            self.spirit(63,66,35,m,True)
            self.plate([(41,52),(61,40),(86,47),(78,78),(62,89),(46,80)],m)
            for x,y in [(53,66),(64,58),(74,68)]:self.jewel(x,y,6,a,.78)
            self.burst(64,78,a,8,36,90,48)

    def evoker(self,s,a,b,m):
        if s=='basic':
            self.staff(a)
            for j in range(2):self.fang(57+34*j,61,31,-22+40*j,m)
        if s=='passive':
            self.ring(64,64,37,37,a)
            self.shield(64,64,26,m,True)
            for i in range(3):self.jewel(*polar(64,64,36,-90+i*120),6,b)
        if s=='q':
            self.speed(a)
            self.beam((25,96),(103,48),a)
            for i in range(4):self.fang(27+i*21,97-i*14,25+i*3,12,m)
        if s=='w':
            self.ring(64,88,39,14,b)
            for x,y,i in [(43,49,-1),(80,68,1)]:
                self.wing(x,y,i,a,.73)
                self.spirit(x,y,21,(99,213,255),True)
        if s=='e':
            self.ring(64,72,40,24,a)
            for deg in [-145,-75,-21,19,89,152]:
                self.fang(*polar(64,64,31,deg),21,deg-88,m)
            self.jewel(64,64,10,b)
        if s=='r':
            self.burst(64,62,a)
            self.ring(64,64,41,37,b)
            for deg in range(30,390,60):
                self.fang(*polar(64,64,35,deg),26,deg-104,m)
            self.glow(64,64,29,a)
            self.gleam(64,64,15,b)

    def vex(self,s,a,b,m):
        if s=='basic':
            self.wing(56,59,-1,a,.94)
            self.longblade(43,83,-47,78,b)
        if s=='passive':
            self.rip(-58,b,3)
            self.droplet(64,65,23,a)
        if s=='q':
            self.speed(a,-36)
            self.beam((17,96),(78,48),a,14)
            self.longblade(46,80,-38,79,b)
        if s=='w':
            self.speed(m,-19)
            for x,y,i in [(58,62,-1),(70,62,1)]:self.wing(x,y,i,a)
            self.spirit(64,71,22,a)
        if s=='e':
            self.arc(64,86,42,51,169,366,6,m)
            for deg in [-132,-90,-48]:
                self.longblade(*polar(64,94,14,deg),deg,52,a)
        if s=='r':
            self.shard_field(65,63,b)
            self.spirit(72,56,29,a)
            self.longblade(37,86,-40,71,b)
            self.arc(63,62,45,40,-53,160,7,b,16)

    def illusioner(self,s,a,b,m):
        if s=='basic':self.bow()
        if s=='passive':
            self.arc(64,65,45,42,142,363,6,m)
            self.eye(64,66,36,a,True)
            for x in (40,64,88):self.jewel(x,33+abs(x-64)*.3,5.8,b)
        if s=='q':
            self.jewel(59,63,33,a,1.23)
            self.arrow(107,29,-40,95,b)
        if s=='w':
            for x,y,c in [(39,57,b),(88,62,a)]:
                self.spirit(x,y,27,c)
                self.arc(x,y+10,21,37,35,230,4,c)
            self.slash((41,106),(85,90),(67,21),4,m)
        if s=='e':
            self.speed(m,151)
            self.eye(37,84,16,a)
            for i in [-77,-43,-12]:
                self.arrow(*polar(35,88,73,i),i,47,b)
        if s=='r':
            self.burst(64,67,b)
            self.ring(64,75,40,21,m)
            for i in range(5):
                x,y=polar(64,69,35,i*72-90)
                self.jewel(x,66+(y-66)*.76,11,a,1.72)
            self.eye(64,62,19,b)


    def witch(self,s,a,b,m):
        if s=='basic':
            self.staff(b)
            self.vial(80,52,21,a,27)
        if s=='passive':
            self.arc(64,62,45,38,135,413,7,a,23)
            self.arc(64,62,43,33,287,517,7,b,9)
            self.droplet(64,55,25,(70,163,255))
            self.heal(82,82,10,a)
        if s=='q':
            self.speed(a,32)
            self.vial(61,62,31,a,-39)
            for x,y,r in [(37,26,6),(94,47,7),(79,84,4),(54,94,8)]:
                self.orb(x,y,r,a)
        if s=='w':
            self.ring(64,84,41,17,b)
            self.vial(62,69,32,b,20)
            self.heal(69,78,14,WHITE)
            self.heal(37,43,7,b)
        if s=='e':
            self.burst(64,62,b,34)
            self.arc(64,60,45,19,143,390,6,a,32)
            self.spirit(64,64,25,m,True)
            self.arc(64,66,45,19,-37,168,6,a,32)
        if s=='r':
            self.vial(38,41,16,a,-128)
            self.vial(90,41,16,b,128)
            self.droplet(53,58,10,a)
            self.droplet(77,58,11,b)
            for i in range(3):
                self.arc(64,83,40-i*10,18-i*4,8,181,5,a)
                self.arc(64,83,40-i*10,18-i*4,189,357,5,b)
            self.gleam(64,78,12,b)

    def mushroom(self,x,y,r,c):
        self.slash((x-r*.06,y+r*.73),(x+r*.11,y+r*.27),(x-r*.1,y-r*.42),r*.52,self.m)
        self.oval(x,y+r*.08,r*.92,r*.29,INK,tint(c,.4),1)
        self.oval(x,y+r*.06,r*.81,r*.22,tint(c,.74))
        self.plate([(x-r,y+r*.06),(x-r*.77,y-r*.39),(x-r*.24,y-r*.8),
                    (x+r*.44,y-r*.68),(x+r*.89,y-r*.27),(x+r,y),
                    (x+r*.22,y-r*.11)],c,(1.1,1.32,1.08,.55,.34,.43,.74),1)
        for u,v in [(0,-.43),(-.52,-.23),(.44,-.32)]:
            self.oval(x+u*r,y+v*r,.13*r,.08*r,tint(self.b,1.75))
        self.gleam(x-r*.4,y-r*.65,r*.32,c)

    def bogged(self,s,a,b,m):
        if s=='basic':
            self.bow()
            self.mushroom(49,33,15,b)
        if s=='passive':
            self.arrow(93,27,-47,74,a)
            self.droplet(78,79,17,b)
            self.droplet(58,92,9,a)
        if s=='q':
            self.speed(b)
            for i in range(3):self.arc(36+i*21,91-i*21,10,24,76,370,4,b,-44)
            self.arrow(103,23,-45,98,a)
        if s=='w':
            self.oval(64,84,45,16,tint(a,.48))
            self.ring(64,84,45,16,a)
            self.mushroom(41,75,17,a)
            self.mushroom(67,57,31,b)
            self.mushroom(86,83,17,a)
        if s=='e':
            self.speed(m,-49)
            self.arc(67,66,36,38,-16,169,7,b,43)
            for i in [-78,-49,-17]:
                self.arrow(*polar(33,93,75,i),i,59,a)
        if s=='r':
            self.burst(64,71,a,35)
            self.quake(64,82,a)
            self.mushroom(64,56,37,b)
            for x,y,r in [(27,44,6),(87,30,5),(93,64,7),(45,67,7)]:
                self.orb(x,y,r,a)

    def sun(self,x,y,r,c,black=False):
        self.glow(x,y,2*r,c)
        for i in range(12):
            k=i*30
            self.spike(polar(x,y,r*.69,k),polar(x,y,r*(1.62 if i%2 else 1.3),k),r*.15,c)
        self.orb(x,y,r,c)
        if black:
            self.oval(x+r*.23,y-r*.13,r*.92,r*.92,INK)
            self.gleam(x-r*.74,y-r*.42,r*.53,c)

    def parched(self,s,a,b,m):
        if s=='basic':
            self.sun(69,64,25,b,True)
            self.bow()
        if s=='passive':
            self.sun(52,56,23,a)
            for i in range(2):
                y=55+16*i
                self.plate([(42,y),(73,y+13),(102,y-3),(73,y+32)],b,(1.52,1.34,.41,.71))
        if s=='q':
            self.sun(74,51,24,b)
            self.speed(a,-45)
            self.arrow(108,24,-44,113,a)
        if s=='w':
            self.shield(76,54,30,m,True)
            for deg in [-70,-42,-14]:self.arrow(*polar(30,99,61,deg),deg,50,b)
        if s=='e':
            self.burst(64,55,a)
            self.shield(64,64,37,m)
            self.sun(64,61,21,a)
        if s=='r':
            self.sun(64,62,31,a,True)
            self.beam((16,86),(107,42),b,9)
            self.arrow(110,40,-26,99,m)

    def vindicator(self,s,a,b,m):
        if s=='basic':
            self.speed(m)
            self.axe(72,52,37,b,38)
        if s=='passive':
            self.shield(64,63,37,m,True)
            self.slash((23,91),(89,51),(90,16),10,a)
            self.shard_field(58,57,b,7)
        if s=='q':
            self.axe(53,54,30,a,-46)
            self.arc(58,65,48,36,200,464,12,a,30,True)
            self.arc(62,68,42,24,261,420,5,b,33)
        if s=='w':
            self.quake(65,81,a)
            self.axe(63,60,29,b,157)
        if s=='e':
            self.burst(64,62,a,30)
            self.spirit(64,61,32,m)
            for j in (0,1):
                self.arc(60,57,45-j*8,41-j*6,1,144,5,a)
        if s=='r':
            self.burst(64,61,a,35)
            self.beam((64,23),(64,103),a,15)
            self.axe(64,62,36,a,180)
            self.spike((64,69),(64,108),12,b)

    def husk(self,s,a,b,m):
        if s=='basic':
            self.speed(a,-46)
            self.fist(65,67,35,self.f)
        if s=='passive':
            self.droplet(65,64,35,b)
            self.rip(-28,a,2)
        if s=='q':
            self.arc(69,62,35,40,176,473,9,a,28)
            self.fang(42,83,39,3,m)
            self.droplet(78,59,23,b)
            self.heal(82,93,9,a)
        if s=='w':
            self.spiral(64,83,44,a,2.3,.47)
            for i in range(5):
                d=i*72
                x,y=polar(64,64,35,d)
                self.spike((x,79+(y-64)*.47),(x*.56+29,33+(y-64)*.27),6,self.f)
            self.jewel(64,51,11,m)
        if s=='e':
            self.speed(a,-24)
            self.eye(64,64,36,a,True)
            self.arc(62,68,42,43,110,274,6,m,-18)
        if s=='r':
            self.storm(64,71,42,a)
            self.spirit(62,49,25,self.f)
            self.burst(64,86,b,10,34,18,193)

    def hoglin(self,s,a,b,m):
        if s=='basic':
            self.slash((25,58),(40,94),(98,84),17,m)
            self.fang(66,80,51,-4,b)
        if s=='passive':
            self.shield(64,61,33,m,True)
            for i in (-1,1):self.fang(64+17*i,88,31,45*i,b)
        if s=='q':
            self.speed(a,-90)
            for i in (-1,1):
                self.fang(64+16*i,84,49,14*i-29,b)
            self.arc(55,57,39,38,50,210,8,a,-12)
        if s=='w':
            self.quake(64,80,a)
            self.shield(64,51,25,b,True)
            self.gleam(64,80,15,a)
        if s=='e':
            self.speed(a,-12)
            self.spirit(65,61,29,m)
            self.fang(57,74,27,23,b)
            self.fang(86,82,28,5,b)
            self.gleam(82,58,12,a)
        if s=='r':
            self.burst(64,82,a,31,68,-90,90)
            self.quake(64,77,a)
            for i in range(3):self.fang(42+i*21,83-i*7,37+i*6,-24,b)

    def zoglin(self,s,a,b,m):
        if s=='basic':
            self.spirit(63,53,23,m,True)
            self.fang(71,76,36,4,a)
            self.fang(40,80,33,-66,a)
            self.droplet(61,91,11,b)
        if s=='passive':
            self.burst(64,61,b)
            self.droplet(64,60,31,b)
            self.heal(63,68,16,a)
        if s=='q':
            self.fang(33,61,38,34,m)
            self.fang(66,62,37,55,a)
            self.arc(61,55,42,29,-33,209,14,b,-13)
        if s=='w':
            self.ring(63,61,41,41,m)
            self.spirit(63,53,22,a,True)
            for j in range(3):self.arc(66,55,20+j*11,17+j*11,16,150,6,b)
        if s=='e':
            self.quake(64,81,b)
            self.speed(m,63)
            self.hoof(65,54,28,a)
        if s=='r':
            self.spiral(64,64,45,b,2.5,1)
            for d in range(0,360,90):
                self.droplet(*polar(64,64,32,d+25),11,b)
            self.spirit(64,63,17,a,True)

    def giant(self,s,a,b,m):
        if s=='basic':
            self.burst(64,64,b,30)
            self.fist(64,64,37,a)
        if s=='passive':
            self.shard_field(64,64,m)
            self.shield(64,64,29,a)
            for i in [-1,1]:
                self.plate([(64+i*10,56),(64+35*i,41),(64+i*24,77),(64+i*14,88)],m)
        if s=='q':
            self.quake(62,84,b)
            self.fist(62,54,33,m)
            self.arc(62,57,43,39,-140,20,5,a,47)
        if s=='w':
            self.burst(64,60,a,24)
            self.spirit(64,45,25,m)
            for i in (-1,1):self.fist(64+i*22,77,21,a)
            self.gleam(64,79,13,b)
        if s=='e':
            self.quake(64,81,a)
            self.plate([(29,22),(64,20),(73,57),(97,64),(98,76),(44,75)],m,(1.12,.74,1.28,.59,.26,.37))
            self.plate([(31,48),(74,41),(84,52),(47,62)],a)
            self.outlined([(44,75),(94,75)],self.f,4)
            self.jewel(63,51,8,b)
            self.gleam(91,73,12,b)
        if s=='r':
            self.quake(64,86,b)
            for i in [-2,-1,0,1,2]:
                self.spike((64+i*12,79-abs(i)*5),(64+i*20,21+abs(i)*12),10,a)
            self.beam((64,87),(65,30),b,6)

    def zombie_villager(self,s,a,b,m):
        if s=='basic':
            self.staff(b)
            self.jewel(76,49,22,a)
        if s=='passive':
            self.plate([(28,26),(97,40),(93,96),(30,89)],self.f)
            self.jewel(64,60,25,a)
            self.slash((28,93),(69,70),(104,28),9,b)
            self.droplet(85,83,13,(66,193,255))
        if s=='q':
            self.speed(b)
            self.beam((19,93),(90,48),a)
            self.plate([(57,28),(100,32),(93,71),(52,65)],b)
            self.jewel(76,50,15,a)
        if s=='w':
            self.ring(64,86,44,19,a)
            self.vial(61,69,31,a,-24)
            self.heal(89,43,13,b)
        if s=='e':
            self.burst(64,61,a)
            self.shield(49,66,31,m)
            for i in (0,1):
                self.arc(54,65,38+i*12,36,-84,78,8,a if i else b)
        if s=='r':
            self.ring(64,89,43,16,a)
            for i in range(3):
                w=35-i*7
                self.plate([(64-w,94-i*9),(64+w,94-i*9),(64+w-6,83-i*9),(64-w+6,83-i*9)],self.f)
            self.jewel(64,47,21,a)
            for i in (-1,1):self.jewel(64+i*34,58,8,b)
            self.gleam(66,70,13,a)


    def camel_husk(self,s,a,b,m):
        if s=='basic':
            self.speed(a,53)
            self.hoof(62,62,37,self.f,-39)
        if s=='passive':
            self.arc(64,66,44,33,12,146,6,b)
            self.arc(61,63,43,30,222,357,4,b)
            self.orb(64,83,12,b)
            self.plate([(26,82),(40,63),(44,39),(64,29),(84,39),(88,63),(102,82)],a,(1.5,1.6,1,.8,.55,.37,.64))
            self.outlined([(28,83),(100,83)],self.f,6)
            self.jewel(64,32,9,b)
        if s=='q':
            self.speed(a,-11)
            self.hoof(47,64,27,self.f,-57)
            self.hoof(72,57,27,b,-66)
            self.arc(64,54,42,28,-16,138,6,a)
        if s=='w':
            self.ring(64,88,45,17,b)
            for i in (-1,1):
                self.outlined([(64+i*27,52),(64+i*27,84)],self.f,4)
            self.plate([(19,60),(64,26),(109,60),(64,52)],a,(1.56,.65,.39,.78))
            self.shield(64,74,21,b)
            self.jewel(64,31,6,a)
        if s=='e':
            self.arc(66,55,41,37,31,284,9,a,18)
            self.hoof(67,59,27,m,-124)
            self.burst(89,48,b,15,31,0,170)
        if s=='r':
            self.quake(64,85,a)
            self.burst(64,87,a,20,72,-90,65)
            self.hoof(54,48,23,self.f,-22)
            self.shield(79,68,22,b)

    def zombie_horse(self,s,a,b,m):
        if s=='basic':
            for i in range(4):
                self.slash((16+i*17,24),(18+i*23,36),(52+i*12,91),10,a if i%2 else b,False)
            self.hoof(64,64,28,m)
        if s=='passive':
            self.arc(64,60,40,33,154,444,9,b,-31,True)
            self.hoof(52,62,25,a)
            self.heal(81,78,18,a)
        if s=='q':
            self.quake(64,77,a)
            for i in (-1,1):
                self.slash((55+i*27,22),(64+i*18,59),(64+i*31,86),10,a)
            self.hoof(62,52,23,b,-19)
        if s=='w':
            self.speed(b,-29)
            self.shield(78,54,26,m,True)
            self.spike((35,89),(101,37),13,a)
            self.gleam(76,56,14,a)
        if s=='e':
            self.speed(a)
            self.wing(63,68,-1,b)
            self.hoof(72,62,23,a,-126)
            self.arc(71,56,37,33,-84,140,5,a)
        if s=='r':
            self.spiral(63,71,48,b,2)
            for i in (-1,1):
                self.spirit(64+i*28,68,18,m,True)
            self.spirit(64,52,27,a,True)
            self.arc(64,64,46,25,-16,205,6,a)

    def zombie_nautilus(self,s,a,b,m):
        if s=='basic':
            self.orb(65,66,30,a)
            self.spiral(65,65,29,m,2,1)
            self.arc(65,66,41,40,120,333,6,b,30)
        if s=='passive':
            for i in (0,1,2):
                self.arc(64,64,24+9*i,27+9*i,10,196,5-i,a,-35)
            self.droplet(62,55,22,a)
            for j in [-1,1]:
                self.outlined([(64+j*21,91),(64+j*32,62),(64+j*28,46)],b,4)
                self.outlined([(64+j*32,62),(64+j*41,58),(64+j*42,48)],b,3)
        if s=='q':
            self.speed(a)
            self.slash((26,109),(45,36),(91,36),15,m)
            self.slash((24,105),(73,82),(91,36),18,a)
            self.orb(87,39,17,a)
            self.gleam(90,37,12,b)
        if s=='w':
            self.ring(64,86,41,17,a)
            for j in range(7):
                self.spike((64,84),polar(64,71,42,194+j*26),11,b)
            self.orb(64,64,22,m)
            self.heal(64,64,13,MINT)
            self.arc(64,71,36,21,-6,186,9,m)
        if s=='e':
            for i in range(4):
                self.slash((18+i*8,92+i*4),(32+i*13,12+i*6),(79+i*10,22+i*10),13,m if i%2 else a)
            self.spiral(86,52,19,a,1.5,1)
            self.gleam(57,62,12,b)
        if s=='r':
            self.burst(64,64,a)
            self.spiral(64,64,47,a,2.3,.97)
            self.arc(64,64,39,11,11,284,4,m,28)
            self.eye(64,64,22,b)
            for i in [0,74,167,203,290]:
                self.orb(*polar(64,64,39,i),5,m)



def paint_portrait(hero):
    from hero_costumes import portrait
    texture = (OUT/'entity/costume'/f'{hero}.png').read_bytes()
    mesh = json.loads((ASSETS/'costume_expansion'/f'{hero}.json').read_text(encoding='utf-8'))
    whole = hero in {'shulker','endermite','zombie_nautilus'}
    data = portrait(texture, mesh['bones'], whole=whole)
    with Image.open(BytesIO(data)) as image:
        assert image.size == (192,192) and image.mode == 'RGBA'
    for folder in ('item/portrait','gui/costume_portrait'):
        (OUT/folder/f'{hero}.png').write_bytes(data)


def path(hero, slot):
    folder = OUT/'item'
    return folder/'basic'/f'{hero}.png' if slot == 'basic' else folder/'skill'/hero/f'{slot}.png'


@lru_cache(maxsize=8)
def overview_font(size, bold=False):
    for name in ('Noto Sans SC Bold (TrueType).otf' if bold else 'Noto Sans SC (TrueType).otf',
                 'NotoSansCJK-Bold.ttc' if bold else 'NotoSansCJK-Regular.ttc',
                 'msyhbd.ttc' if bold else 'msyh.ttc', 'PingFang.ttc'):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    raise SystemExit('Install Noto Sans SC or Microsoft YaHei to preview the Chinese skill names.')


def overview(heroes, target):
    tile, row, header, margin = 144, 151, 139, 28
    w = 7*tile + 2*margin
    sheet = Image.new('RGB', (w,header+row*len(heroes)+margin), rgb('0a131d'))
    draw = ImageDraw.Draw(sheet)
    gold, ink = rgb('ecce91'), rgb('b1c8dd')
    draw.text((41, 30),'英雄技能图鉴', fill=WHITE, font=overview_font(37, True))
    draw.text((w-41, 52), f'MOB ARENA     /     {len(heroes):02d} 位英雄     ·     {len(heroes)*6} 枚图标',
              fill=gold, font=overview_font(20, True), anchor='rm')
    draw.line((margin, 90, w-margin, 90), fill=rgb('816b4a'))
    for col, text in enumerate(('英雄','普攻','被动','Q','W','E','R')):
        draw.text((margin+tile*(col+.5), 113), text, fill=gold, font=overview_font(21, True), anchor='mm')
    for i, hero in enumerate(heroes):
        y = header + i*row
        bg = '111f2d' if i%2 else '0e1a27'
        draw.rectangle((margin,y,w-margin,y+row-1), fill=rgb(bg))
        draw.line((margin,y,w-margin,y), fill=rgb('273547'))
        accent = rgb(HEROES[hero].split()[-1])
        draw.rectangle((margin,y+10,margin+3,y+row-10), fill=accent)
        info = ROOT/'src/main/resources/data/mobarena/mobarena/professions'/f'{hero}.json'
        data = json.loads(info.read_text(encoding='utf-8'))
        labels = [data['name'],data['weapon']['name']] + [data['skills'][s]['name'] for s in SLOTS[1:]]
        files = [OUT/'gui/costume_portrait'/f'{hero}.png'] + [path(hero,s) for s in SLOTS]
        for j,(file,label) in enumerate(zip(files,labels,strict=True)):
            x = margin + tile*j + tile//2
            with Image.open(file) as image:
                dim = 111 if j==0 else 102
                icon = image.convert('RGBA').resize((dim,dim),Image.Resampling.LANCZOS)
            sheet.paste(icon,(x-dim//2,y+63-dim//2),icon)
            draw.text((x,y+129),label,font=overview_font(19 if j==0 else 17,j==0),
                      fill=accent if j==0 else ink,anchor='mm')
    target.parent.mkdir(parents=True,exist_ok=True)
    sheet.save(target)


def main():
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--heroes',nargs='+',choices=list(HEROES))
    cli.add_argument('--skills',action='store_true')
    cli.add_argument('--portraits',action='store_true')
    cli.add_argument('--preview',type=Path)
    args=cli.parse_args()
    for hero in args.heroes or HEROES:
        if args.skills:
            for slot in SLOTS:
                file = path(hero,slot)
                file.parent.mkdir(parents=True,exist_ok=True)
                Panel(hero,slot).draw_kit().save(file)
        if args.portraits:
            paint_portrait(hero)
    if args.preview:
        overview(args.heroes or HEROES,args.preview)


if __name__=='__main__':
    main()
