"""Articulated props for the Blender review rigs. All lengths are model pixels.

Held item meshes come from the mod's own weapon kit. Detach the baked strings
and arrows so a continuous draw can replace their old discrete item states.
"""
from functools import lru_cache
from itertools import product
import json
import math
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/mobarena"
BOWS = {"skeleton", "stray", "bogged", "illusioner", "parched", "spider_jockey"}
CROSSBOWS = {"pillager", "piglin"}
STAFF = {"evoker", "zombie_villager", "witch"}
TINT = {
    "skeleton": "#caeeff", "stray": "#6df4ff", "bogged": "#c5fa67",
    "illusioner": "#6eedf5", "parched": "#ffb849", "spider_jockey": "#e39cff",
    "pillager": "#e75032", "piglin": "#ffbf49",
}
SURFACE = {
    "gold_block": "#feb836", "polished_blackstone": "#544659",
    "dark_oak_planks": "#592f29", "yellow_terracotta": "#aa5a23",
    "bone_block_side": "#fce9b6", "brown_wool": "#724335",
    "magma": "#ec5728", "prismarine": "#268b87", "oxidized_copper": "#63c9b2",
    "weathered_copper": "#497676", "sea_lantern": "#c0fff4", "blackstone": "#211d2c",
}


def _bone(bones, name, parent="weapon", offset=(0, 0, 0)):
    if name in bones:
        raise ValueError(f"duplicate prop {name} on {parent}")
    bones[name] = {"parent": parent, "offset": list(offset), "rotation": [0, 0, 0], "boxes": []}
    return bones[name]["boxes"]


def _block(parts, color, x, y, z, w, h, d):
    corners = [[x+i*w/2, y+j*h/2, z+k*d/2] for i,j,k in product((-1, 1), repeat=3)]
    parts.append({"v": corners, "c": [color]*6})


def _taper(parts, color, a, b, w, end):
    """Tapered, bevel-friendly segment. The major axis maintains consistent winding."""
    dim = max(range(3), key=lambda i: abs(b[i]-a[i]))
    if a[dim] > b[dim]:
        a,b,w,end = b,a,end,w
    corners = []
    for signs in product((-1,1), repeat=3):
        p, width = (a,w) if signs[dim]<0 else (b,end)
        corners.append([x if i==dim else x+signs[i]*width*.5 for i,x in enumerate(p)])
    parts.append({"v":corners, "c":[color]*6})


@lru_cache(maxsize=None)
def _color(texture, uv):
    path = ASSETS / "textures" / (texture.removeprefix("mobarena:")+".png")
    if texture.startswith("mobarena:item/weapon_surface/"):
        return SURFACE[path.stem]
    with Image.open(path) as tex:
        w,h = tex.width, min(tex.width, tex.height)
        u,v,x,y = uv
        # Atlas coordinates use the item's 16-unit UV convention.
        bounds = (round(min(u,x)*w/16), round(min(v,y)*h/16),
                  round(max(u,x)*w/16), round(max(v,y)*h/16))
        crop = tex.convert("RGBA").crop(bounds)
        color = crop.resize((1,1), Image.Resampling.BOX).getpixel((0,0))
    return "#%02x%02x%02x" % color[:3]


def _item(parts, e, textures, transform):
    f = e["faces"]["north"]
    color = _color(textures[f["texture"][1:]], tuple(f["uv"]))
    corners = []
    for xyz in product(*zip(e["from"], e["to"])):
        p = list(xyz)
        if rot := e.get("rotation"):
            axis = "xyz".index(rot["axis"])
            i,j = (axis+1)%3,(axis+2)%3
            origin = rot["origin"]
            angle = math.radians(rot["angle"])
            x,y = p[i]-origin[i],p[j]-origin[j]
            p[i] = origin[i]+x*math.cos(angle)-y*math.sin(angle)
            p[j] = origin[j]+x*math.sin(angle)+y*math.cos(angle)
        corners.append([round(t,5) for t in transform(*p)])
    parts.append({"v":corners, "c":[color]*6})


def _load(hero, name):
    return json.loads((ASSETS/"models/item/weapon"/hero/(name+".json")).read_text("utf8"))


def _arrow(bones, hero, length=13):
    dart = _bone(bones, "arrow")
    glow = TINT[hero]
    _block(dart,"#79472a",0,length*.44,0,.24,length*.88,.24)
    _block(dart,"#ffdc94",0,length*.76,0,.33,.56,.33)
    _block(dart,"#eee2bb",0,1.12,0,.13,1.92,.92)
    _block(dart,glow,0,.85,0,1.1,1.44,.17)
    _taper(dart,"#526480",(0,length-2.64,0),(0,length-1.74,0),.25,1.08)
    _taper(dart,glow,(0,length-1.75,0),(0,length,0),1.08,.024)


def _bow(bones, hero, main):
    frost = hero=="stray"
    model = _load("skeleton" if frost else hero, "idle" if hero in
                  ("skeleton","stray","spider_jockey") else "body")
    marrow = hero in ("skeleton","stray","spider_jockey")
    length = 10.8 if marrow else 10.38
    sides = {-1: _bone(bones,"bow_upper"), 1: _bone(bones,"bow_lower")}
    for i,e in enumerate(model["elements"]):
        if marrow and (i in (16,27) or i>=29):
            continue  # Static string and the spider jockey's old attached arrow.
        height = (e["from"][1]+e["to"][1])/2 - 8
        target = main if abs(height)<2.5 else sides[1 if height<0 else -1]
        if marrow:
            # The marrow bow faces the item's -Z axis. Preserve the vertical
            # axis but shorten its rest brace so it can be drawn a full 8 px.
            def convert(x,y,z):
                dz = z-7.35
                return 8-x, -dz + min(1,abs(y-8)/10.8)*2.65, 8-y
        else:
            def convert(x,y,z):
                return 8-z, (x-8)*.7142857, 8-y
        _item(target,e,model["textures"],convert)
    for s,side in ((-1,"top"),(1,"bottom")):
        limb = sides[s]
        if frost:
            for p,h in ((.92,4.3),(.87,6.42),(-.64,8.15)):
                _taper(limb,"#4598bf",(0,p,s*h),(0,p+1.42,s*(h+1.72)),1.26,.59)
                _taper(limb,"#c1ffff",(0,p+1.42,s*(h+1.72)),(0,p+1.52,s*(h+2.58)),.6,.025)
        if hero=="spider_jockey":
            for a,b in ((4,6.42),(6.42,8.52)):
                _taper(limb,"#a749c1",(0,.22,s*a),(0,1.92,s*b),1.0,.1)
        _block(limb,TINT[hero],0,-2,s*length,.63,.65,.58)
        thread = _bone(bones,"bow_string_"+side,offset=(0,-2,s*length))
        _block(thread,"#f3ebce" if hero=="skeleton" else TINT[hero],0,0,-s*length/2,
               .105,.105,length)
    _arrow(bones,hero)


def _crossbow(bones, hero, main):
    if hero=="pillager":
        data = _load(hero, "loaded_shape")
        # Retain the four-chamber assembly, replace the string and the three
        # fixed bolts at the end of the loaded model with articulated parts.
        for e in data["elements"][:-15]:
            if e["faces"]["north"]["texture"] != "#string":
                _item(main,e,data["textures"],lambda x,y,z: ((x-8)*.64,(z-5.6)*.64,(6.16-y)*.64))
        span,forward,top = 11.17*.64, (13.68-5.6)*.64, (6.16-10.21)*.64
    else:
        _block(main,"#5c3232",0,2,-1.4,2.24,12,1.75)
        _block(main,"#312435",0,.2,-.3,1.62,1.9,3.42)
        _block(main,"#3d2b34",0,5,-.72,2.46,3.71,1.36)
        for y in (-3.7,-1,2,5.42,7.8):
            _block(main,"#c9842a",0,y,-1.42,2.53,.45,2.28)
        for s in (-1,1):
            _block(main,"#41394a",s*.86,2.12,-2.52,.52,11.6,.85)
            _block(main,"#ffd764",s*.86,2.12,-2.98,.16,11.32,.19)
            _taper(main,"#262436",(s*.54,7.25,-1.64),(s*4.6,6.72,-1.64),2.15,1.28)
            _taper(main,"#cf7527",(s*4.6,6.72,-1.64),(s*7,4,-1.64),1.29,.65)
            _taper(main,"#ffd95e",(s*.54,7.25,-2.69),(s*4.59,6.72,-2.31),.35,.19)
            _block(main,"#ffcf4d",s*7,4,-1.64,1,.7,1.45)
        _block(main,"#f0ad38",0,8.13,-1.37,2.88,.65,2.6)
        _block(main,"#1f1523",0,8.51,-1.37,1.92,.14,1.66)
        coin = _bone(bones,"coin","left_hand")
        _block(coin,"#cf7d19",0,0,0,1.82,.36,2.36)
        _block(coin,"#ffe569",0,0,0,2.36,.32,1.82)
        _block(coin,"#fff8a4",0,0,0,.84,.44,.82)
        span,forward,top = 7,4,-1.64
    for s,side in ((-1,"right"),(1,"left")):
        thread = _bone(bones,"bow_string_"+side,offset=(s*span,forward,top))
        _block(thread,"#ffdc9e",-s*span*.5,0,0,span,.106,.106)
    _arrow(bones,hero,12)


def pose(hero, draw, flight, bones, *, nock=-.7):
    """String endpoints follow the recurve tips, with no gap at the nock.

    draw 0..1. flight <0 hides the arrow, 0 nocks it and positive values
    move it forward from the rest string. Angular input uses local XYZ degrees.
    """
    out = {}
    hide = .001 if flight<0 else 1
    draw = max(-.06,min(1,draw))
    if hero in BOWS:
        brace = bones['bow_string_top']['offset'][1] if 'bow_string_top' in bones else -2
        y,z = brace-(10+brace)*draw,nock
        for s,side,name in ((-1,"top","bow_upper"),(1,"bottom","bow_lower")):
            key = "bow_string_"+side
            if key not in bones:
                continue
            _,y0,z0 = bones[key]["offset"]
            angle = s*11*draw
            cs,sn = math.cos(math.radians(angle)),math.sin(math.radians(angle))
            y1,z1 = cs*y0-sn*z0, sn*y0+cs*z0
            dy,dz = y-y1,z-z1
            rx = math.degrees(math.atan2(s*dy,-s*dz))
            out[name] = [angle,0,0]
            out[key] = [rx,0,0,0,y1-y0,z1-z0,1,1,math.hypot(dy,dz)/abs(z0)]
    elif hero in CROSSBOWS:
        y,z = -2.7,-2.85
        for s,side in ((-1,"right"),(1,"left")):
            key = "bow_string_"+side
            if key not in bones:
                continue
            x0,y0,z0 = bones[key]["offset"]
            y = y0-(y0+.7)*draw
            z = z0-1.13
            # String plane sits above the stock, just beneath the bolt.
            rz = math.degrees(math.atan2(-s*(y-y0),abs(x0)))
            ry = math.degrees(math.atan2(-s*1.13,math.hypot(x0,y-y0)))
            out[key] = [0,ry,rz,0,0,0,math.hypot(x0,y-y0,1.13)/abs(x0),1,1]
    else:
        return out
    if "arrow" in bones:
        out["arrow"] = [0,0,0,0,y+max(0,flight),z,hide,hide,hide]
    return out

def _lance(parts):
    _block(parts,"#452f37",0,0,-3,1.12,1.1,20)
    for p in (-11,-10.45,-8,-2,1.9,5.3,6.27):
        _block(parts,"#c79e60",0,0,p,1.47,1.47,.38)
    _taper(parts,"#898793",(0,0,-10.4),(0,0,-13),1.75,3.5)
    _taper(parts,"#eadbc3",(0,0,-13),(0,0,-20),3.5,.12)
    for s in (-1,1):
        _taper(parts,"#37313e",(s*1.68,0,-13),(s*.05,0,-19.84),.48,.06)
        _taper(parts,"#6fe8f3",(0,1.69*s,-13),(0,.07*s,-19.3),.53,.04)
        _taper(parts,"#b2a593",(0,s*.63,-12),(0,s*2.32,-9.34),1.3,.06)
    _block(parts,"#5cadb8",0,0,6.8,1.22,1.26,.56)


def _hand_weapon(hero, parts):
    if hero=="skeleton_horse_rider":
        _lance(parts)
        return
    if hero in STAFF or hero in ("vex","vindicator"):
        documents = [_load(hero,layer) for layer in ("body","idle")]
        scale = .68 if hero=="vex" else .9
        grip = 8
    else:
        documents = [_load(hero,"shape")]
        scale = {"wither_skeleton":.70, "drowned":1.02, "piglin_brute":.96,
                 "zombified_piglin":.88}[hero]
        grip = 4
    textures = _load(hero,"idle")["textures"].copy()
    for model in documents:
        textures.update(model.get("textures",{}))
        for e in model["elements"]:
            # The source item's +X faces the cutting edge, its +Y points up
            # the haft, and +Z is its thickness. Preserve right-handedness.
            _item(parts,e,textures,lambda x,y,z: ((8-z)*scale,(x-8)*scale,(grip-y)*scale))
    if hero=="piglin_brute":
        # Obsidian cheek plates, punched gold rivet and a sharp inset edge.
        _block(parts,"#3c2838",0,.87,-8.42,3.04,1.65,3.42)
        _block(parts,"#fcea8b",0,.87,-8.42,3.34,.94,1.54)
        _taper(parts,"#f2ae2d",(0,2.5,-10),(0,4.43,-11.2),1.13,.34)
    if hero=="drowned":
        for s in (-1,1):
            _taper(parts,"#88ebdb",(0,2.66*s,-12.7),(0,2.48*s,-14.44),1.37,.025)
        _taper(parts,"#b4fff1",(0,0,-15.53),(0,0,-16.9),1.04,.035)
        _block(parts,"#ffce89",0,0,-6.02,2.06,2.06,.46)


def _bottle(bones, hero):
    bottle = _bone(bones,"bottle","left_hand")
    fluid,glint = ("#ba198e","#ff91e6") if hero=="witch" else ("#148a64","#70f1b9")
    _block(bottle,fluid,0,0,.18,2.22,2.19,1.94)
    _block(bottle,glint,0,0,-.49,2.29,2.25,.34)
    _block(bottle,"#c7f5f9",.75,-.51,.22,.31,1.25,2.02)
    _block(bottle,"#9bced4",0,0,-1.06,1.27,1.22,.66)
    _block(bottle,"#d6f2dc",0,0,-1.36,1.48,1.42,.37)
    _block(bottle,"#bc7748",0,0,-1.77,1.06,1.06,.55)


def equip(hero, bones):
    """Bind visible props only. The hand sockets already include grip offsets."""
    if hero=="enderman":
        brick = _bone(bones,"shadow_brick","root")
        _block(brick,"#22132f",0,0,0,5,5,5)
        for s in (-1,1):
            _block(brick,"#4e266d",0,0,s*2.5,4.23,4.31,.08)
            _block(brick,"#9c46c1",0,0,s*2.54,3.3,.65,.09)
            _block(brick,"#fecafa",0,0,s*2.58,.51,1.64,.10)
            _block(brick,"#623080",s*2.48,0,0,.12,.74,4.94)
        return
    if hero in BOWS:
        _bow(bones,hero,_bone(bones,"weapon","left_hand"))
    elif hero in CROSSBOWS:
        _crossbow(bones,hero,_bone(bones,"weapon","right_hand"))
    elif hero in STAFF or hero in ("piglin_brute","wither_skeleton","zombified_piglin",
                                  "drowned","skeleton_horse_rider","vindicator","vex"):
        _hand_weapon(hero,_bone(bones,"weapon","right_hand"))
        if hero in ("witch","zombie_villager"):
            _bottle(bones,hero)
