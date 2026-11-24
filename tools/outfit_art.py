"""Original mob-arena costumes. Geometry coordinates below are pixels above feet; +Z is the face."""
import math
from skill_hud import canvas, png

# Body, secondary fabric, inset shadow, rim, eyes and small accent.
COLORS = {
    "skeleton": "d4cbb0 968774 3a393c f6e7c3 57d9ca 745942",
    "stray": "a6bac0 47717b 263c53 d3eff1 99eeff 729197",
    "wither_skeleton": "4e4d55 292b36 191a24 989091 e37944 827264",
    "zombie": "72924b 356a70 273447 9fba66 c4e083 4e4c76",
    "drowned": "638f83 31565c 233c47 acceaa 9ff3d4 aa935a",
    "piglin": "d08e78 754936 493d38 e9ba91 f8c864 b98147",
    "zombified_piglin": "b98f79 778555 4d4140 d8bf9e b9df84 847963",
    "piglin_brute": "be7e66 454243 242d33 e8b879 efb54e a1753d",
    "enderman": "44404e 292c38 1c1e27 75637d e78bff a67aca",
    "iron_golem": "c2c0ac a4a899 555a55 e6dfc5 d76c52 627c4c",
    "warden": "255251 324d50 142e37 b2b597 67e3cb 768d7e",
    "creeper": "719951 4c7548 283f37 a0bc65 d1e187 566f46",
    "panda": "deded5 484950 262b33 f5eedb eace80 83877e",
    "phantom": "394874 4b618f 252f4b 99abd3 95ed79 7995a5",
    "ender_dragon": "45404f 63516f 252634 9681a1 e88afd 806795",
    "spider": "574b48 453f40 292e35 96775f e5604d 8c6551",
    "cave_spider": "35595b 3f6662 223e45 86a992 f06b59 729990",
    "bee": "cda344 493f42 312e35 f4d981 b6e1e1 8b7254",
    "blaze": "d7a746 aa7536 503b38 f9d778 ffed9f d46b37",
    "guardian": "65998e 46776d 304c52 a9bf8a f6cf79 d38a52",
    "elder_guardian": "9eaba3 7a8783 4c6063 d9d4b6 d67c63 b89f73",
    "ghast": "ded8d1 b6aeb3 5c5866 f4eee0 954951 b4a1ac",
    "slime": "75ba69 56a269 346b59 b5dc91 f1e39f 8cd697",
    "magma_cube": "654041 402e34 251e2a c78a54 ffca57 ef7244",
    "silverfish": "949993 68716c 39424b c6c8b4 dbce81 798582",
    "wither": "545461 383b48 252633 9c98a1 91d5d0 827e7c",
}
FACES = ("east", "west", "up", "down", "north", "south")
PARTS = ("body", "left", "right")


def atlas(hero):
    palette = [tuple(bytes.fromhex(s)) for s in COLORS[hero].split()]
    rows = canvas()
    for y in range(32):
        for x in range(32):
            swatch = x // 8 + 4*(y // 16)
            u, v = x % 8, y % 16
            if swatch < 6:
                rgb = palette[swatch]
                # Panel seam and hand-cut highlights read at a few on-screen pixels.
                delta = -11 if u == 0 or v in (0, 15) else 8 if u == 1 and v < 12 else 0
                if (u*7 + v*3 + v//4) % 23 == 0:
                    delta += 10
            else:
                rgb = palette[3 if swatch == 6 else 4]
                delta = 4 if (u + v) % 5 == 0 else -9
            rgba = tuple(max(0, min(255, c + delta)) for c in rgb) + (176 if swatch == 7 else 255,)
            rows[y][4*x:4*x+4] = bytes(rgba)
    return png(rows)


class Body:
    def __init__(self):
        self.parts = {name: [] for name in PARTS}

    def box(self, x, y, z, w, h, d, ink, part="body", tilt=None):
        # NONE item displays rotate their item 180 degrees. Face +Z in game at Minecraft yaw zero.
        lo = [8-x-w/2, 8+y-14.4-h/2, 8-z-d/2]
        hi = [lo[0]+w, lo[1]+h, lo[2]+d]
        sx, sy = (ink % 4)*4, (ink//4)*8
        shape = {"from": [round(k, 3) for k in lo], "to": [round(k, 3) for k in hi],
                 "faces": {f: {"texture":"#surface", "uv":[sx, sy, sx+4, sy+8]} for f in FACES}}
        if tilt:
            axis, angle = tilt
            shape["rotation"] = {"axis":axis, "angle":-angle if axis in ("x","z") else angle,
                                 "origin":[round((a+b)/2,3) for a,b in zip(lo,hi)]}
        self.parts[part].append(shape)

    def eyes(self, x, y, z, w=1.8, h=1.05, ink=4):
        for side in (-1, 1):
            self.box(side*x, y, z, w, h, .42, ink)


def humanoid(hero, g):
    b = g.box
    skeletal = hero in ("skeleton", "stray", "wither_skeleton")
    pig = "piglin" in hero
    ender = hero == "enderman"
    heavy = hero in ("warden", "iron_golem")
    shoulder = 6.6 if heavy else 4.9
    # Two separate hips leave the central player's waist readable.
    for s, limb in ((-1,"left"),(1,"right")):
        b(s*2.2, 5.5, -.3, 2.3 if skeletal or ender else 3.9, 10, 2.8 if ender else 3.6, 2 if ender else 1, limb)
        b(s*2.2, 1.25, .7, 3.3 if skeletal or ender else 4.3, 2, 4.1, 1, limb)
        b(s*shoulder, 14.3, .05, 3 if not heavy else 4.2, 9.2 if not ender else 11, 3.1 if not heavy else 4.5, 0, limb)
        b(s*shoulder, 18.4, -.15, 3.8 if not heavy else 5.5, 3.2, 4.4, 1 if not skeletal else 3, limb)
        b(s*shoulder, 10, .5, 2.7 if not heavy else 4.5, 2.2, 3.1, 0, limb)
    if skeletal:
        b(0, 14.4, -1.1, 2.1, 9.7, 2.1, 1)
        for y in (12.2,15.5,18.1):
            b(0,y,0,8.2,1.25,3.9,0)
        b(0,10.75,0,6.5,1.8,3.4,1)
    else:
        b(0,15.3,0,8.6 if not heavy else 10.4,9.4,5.7 if heavy else 4.5,1 if not ender else 0)
        b(0,11.25,0,8.2,1.6,4.9,2)
        b(0,11.3,2.6,2.3,1.5,.65,3)
    hw = 9.8 if heavy else 8 if not ender else 7.6
    b(0,23.35,0,hw,7.6,6.7,0)
    b(0,20.3,.4,hw*.76,1.7,5.9,0)
    g.eyes(2.15,23.4,3.45,2.45 if ender else 1.85,.85 if ender else 1.35,2 if skeletal else 4)
    if skeletal:
        b(0,22.0,3.5,1.25,1.25,.5,2)
        for x in (-1.7,0,1.7):
            b(x,20.6,3.42,.72,1,.46,2)
        if hero=="stray":
            b(0,27.3,-.25,9.3,1.85,8.2,1)
            b(0,19.7,1.5,8.8,2.45,5.5,1)
            b(-2.8,16.8,2.1,2.5,4.7,1.6,5)
        if hero=="wither_skeleton":
            b(3.4,26.9,-.9,2,2.25,2.35,2)
            b(-2,17.5,2.2,2.2,1.1,.6,4)
    elif pig:
        b(0,21.85,4,4.9,2.6,2.45,0)
        for s in (-1,1):
            b(s*4.85,24,.05,2.45,3.0,2.3,0,tilt=("z",s*22.5))
            b(s*1.4,22.0,5.3,.74,.72,.42,2)
            b(s*2.25,21.15,4.72,.72,1.85,.8,3)
        if hero=="piglin_brute":
            b(0,16.6,2.55,2.1,7.5,.8,5,tilt=("z",-45))
            b(3.3,18.1,2.65,2.2,2,1,4)
        if hero=="zombified_piglin":
            b(2.7,25.3,3.43,2.3,2.6,.45,1)
            b(-2.1,22.9,3.45,2.4,2.1,.55,3)
    elif hero=="iron_golem":
        b(0,21.4,4.05,1.95,3.7,2.15,1)
        for i in range(4):
            b(2.7-i*.57,18.5-i*1.25,2.96,.94,1.8,.46,5)
    elif hero=="warden":
        b(0,23,3.5,7.3,3,.7,2)
        b(0,20.7,3.58,3.65,.85,.6,5)
        for s in (-1,1):
            b(s*5.2,25.4,0,1.3,6.6,1.35,5,tilt=("z",-s*22.5))
            b(s*6.4,27.7,-.1,2.6,1.3,1.1,4)
            for y in (14.7,16.8,18.7):
                b(s*2.3,y,3.0,2.8,.9,.7,3,tilt=("z",s*22.5))
        b(0,16.85,3.3,1.25,2.55,.9,4)
    elif hero=="drowned":
        for i in range(4):
            b(-3+i*.8,26.7-i*.9,3.42,1.35,2.2,.52,5)
        b(0,18.7,2.5,6.9,1.15,.62,3)
    elif hero=="enderman":
        b(0,20.5,3.37,3,.35,.5,1)
    else:
        b(0,21.25,3.48,2.7,.62,.42,2)
        b(-2.2,18.4,2.59,2.15,2.4,.65,3)


def arachnid(hero,g):
    b=g.box
    b(0,17,-4,8.7,6.2,9.4,0)
    b(0,15.9,2.25,6.4,4.8,4.9,1)
    b(0,16.8,6.7,6.7,4.7,4.6,0)
    for s,limb in ((-1,"left"),(1,"right")):
        for i in range(4):
            z=-5+i*3.1
            b(s*(5.4+.26*i),15.3,z,6.9,1.22,1.38,1,limb,("z",s*22.5))
            b(s*(8.85+.26*i),12.8,z,1.35,4.9,1.36,0,limb,("z",-s*22.5))
        b(s*1.7,14.6,8.7,1.05,2.5,1.3,3)
        b(s*2.6,17.9,9.15,.85,.8,.5,4)
    g.eyes(1.25,16.85,9.17,1.4,1.25)
    for z in (-6.7,-3.7):
        b(0,20.17,z,3.25,.4,1,5 if hero=="cave_spider" else 2)


def quadruped(hero,g):
    b=g.box
    panda=hero=="panda"
    for s,limb in ((-1,"left"),(1,"right")):
        for z in (-3.15,3.15):
            b(s*3.1,4.7,z,3.7 if panda else 3.6,8.45,4.45,1 if panda else 0,limb)
    if panda:
        b(0,12.6,-.65,10.4,9.7,13,0)
        b(0,12.95,2.7,10.6,10.0,3.5,1)
        b(0,18.9,5.65,9,7.8,6.7,0)
        for s in (-1,1):
            b(s*3.8,22.85,4.3,2.65,2.7,2.7,1)
            b(s*2.35,19.12,9.05,2.8,2.8,.65,1,tilt=("z",s*22.5))
        b(0,17.1,9.6,3.1,1.8,1.95,3)
        b(0,17.3,10.6,1.55,.85,.55,2)
        g.eyes(2.4,19.25,9.46,.74,.74,3)
    else:
        b(0,14,0,6.9,12,5.3,0)
        b(0,23.2,0,9.4,8.7,8.5,0)
        g.eyes(2.4,24.4,4.38,2.5,2.5,2)
        b(0,21.7,4.38,3.0,2.5,.53,2)
        for s in (-1,1):b(s*1.6,20.75,4.38,1.4,2.2,.53,2)
        b(0,15.3,2.82,1.15,4.35,.42,3)


def winged(hero,g):
    b=g.box
    dragon=hero=="ender_dragon"
    b(0,16,-.7,7.5,5.6,12,0)
    b(0,17.4,6.1,4.25,3.25,5.8,1)
    b(0,19.0,9.9,5.8,4.3,5.5,0)
    b(0,17.8,12.6,4.65,2.35,2.7,1)
    g.eyes(1.9,19.4,12.8,1.25,.85)
    for s,limb in ((-1,"left"),(1,"right")):
        b(s*6.3,17.2,0,7.1,1.25,6.7,1,limb,("z",s*22.5))
        b(s*11.8,18.4,-1.65,7.4,.85,6.8,5,limb,("y",s*22.5))
        b(s*15.5,18.4,-4.9,5.0,.72,4.4,1,limb,("y",s*45))
        b(s*6.8,17.7,3.1,8.1,1.15,1.15,3,limb,("z",s*22.5))
        if dragon:
            b(s*2.15,21.7,8.9,1.05,3.35,1.2,3,tilt=("x",-22.5))
            for z in (-3.2,2.2): b(s*2.6,12.3,z,1.8,3.5,2.05,1)
    for i in range(4):
        b(0,15.6-i*.62,-7.3-i*2.35,max(.85,3.7-i*.8),max(.75,2.7-i*.6),3.25,0)
        if dragon:b(0,19.55-i*.57,-3.5-i*3.5,1.15,1.8,1.45,3)


def guardian(hero,g):
    b=g.box
    b(0,15.8,0,10,9.4,9.6,0)
    b(0,17.2,5.0,6.45,4.15,1.04,3)
    b(.6,17.2,5.75,2.7,2.65,.65,4)
    for s,limb in ((-1,"left"),(1,"right")):
        for y in (12.4,19.8):
            b(s*5.65,y,.6,4.55,1.3,1.45,5,limb,("z",s*22.5))
        b(s*4.65,15.6,-3.8,2.4,1.4,3.15,1,limb,("y",s*45))
    for i in range(3): b(0,15.2,-6.4-i*2.2,4.3-i,3.7-i*.75,3.65,1)
    b(0,15.6,-12.6,1.5,5.0,3.8,5)


def cube(hero,g):
    b=g.box
    if hero=="ghast":
        b(0,18.7,0,13.6,11.6,12.7,0)
        g.eyes(2.85,19.65,6.5,3.1,1.1,2)
        for s,limb in ((-1,"left"),(1,"right")):
            b(s*2.9,17.7,6.45,1.0,2.8,.6,5)
            for j in range(3):
                b(s*(2.6+(j%2)*2.5),10.3,3.7-j*3.6,1.9,6.2+j*.7,1.95,1,limb,("z",s*22.5))
        b(0,16.1,6.51,2.7,1.6,.65,2)
    elif hero=="magma_cube":
        for j in range(5):
            b(0,4+j*3.7,0,10.5+int(j in (1,3)),2.85,9.6,0 if j%2 else 1)
            if j in (1,2,3): b(0,5.75+j*3.7,0,7.5,1.25,7.05,5)
        for s,limb in ((-1,"left"),(1,"right")):
            b(s*2.8,15.05,4.92,2.4,1.6,.65,4,limb)
    else:
        b(0,12.6,0,8.5,8.7,8.5,1); b(0,13,0,12.7,13.0,12.5,7)
        for s,limb in ((-1,"left"),(1,"right")):
            b(s*2.8,14.4,6.5,2.05,2.2,.65,2,limb)
        b(.8,10.55,6.45,1.65,1.3,.64,2)
        b(-4.3,17.0,6.4,1.5,1.1,.32,3)


def orbital(hero,g):
    b=g.box
    if hero=="wither":
        b(0,13.8,0,2.4,11.5,2.7,0)
        for y in (12,15,18): b(0,y,0,9.1,1.0,2.3,1)
        b(0,20,0,14,1.95,2.8,0)
        b(0,24,0,6.6,6.0,5.45,0);g.eyes(1.67,24.1,2.84,1.5,1.05)
        for s,limb in ((-1,"left"),(1,"right")):
            b(s*6.5,21.7,1.4,4.9,4.6,4.2,1,limb)
            for offset in (-1.2,1.2):b(s*6.5+offset,21.85,3.62,1.05,.68,.45,3,limb)
            b(s*6.5,20.25,3.62,1.0,.55,.46,2,limb)
    else:
        b(0,21.6,0,6.7,6.75,6.45,0);g.eyes(1.7,21.8,3.36,1.45,1.05,2)
        b(0,15.4,0,2.8,4.7,2.85,4)
        for i in range(8):
            theta=i*math.tau/8;x=math.sin(theta)*5.9;z=math.cos(theta)*5.9
            b(x,12.8+2.7*(i%2),z,1.65,5.0,1.7,5 if i%3==0 else 0,"left" if i<4 else "right")
            b(x,15.05+2.7*(i%2),z,1.7,.85,1.75,3,"left" if i<4 else "right")


def insect(hero,g):
    b=g.box
    if hero=="bee":
        b(0,16.7,0,9.1,7,10.8,0);g.eyes(2.65,16.85,5.52,2.45,2.9,2)
        for z in (-3.3,-.5):b(0,16.75,z,9.2,7.15,1.5,1)
        b(0,16.3,-6.2,1.35,1.25,2.7,2)
        for s,limb in ((-1,"left"),(1,"right")):
            b(s*5.1,21.45,-1.35,6.2,.75,5.05,7,limb,("z",s*22.5))
            b(s*2.8,20.7,4.35,.8,2.75,.85,2,tilt=("x",22.5))
            for z in (-2.6,1.35):b(s*2.8,12.35,z,.78,2.25,1.05,1)
    else:
        for i in range(6):
            z=7.5-3*i;w=(3.8,5.6,7.8,6.9,4.8,2.7)[i]
            b(0,11.2+i%2*.5,z,w,3.4+i%3*.6,3.6,0 if i%2 else 5)
            for s,limb in ((-1,"left"),(1,"right")):
                b(s*(.5*w+.8),10.85,z,2.25,.7,.8,1,limb,("y",s*22.5))
        g.eyes(1.12,11.9,9.4,.86,.76)


def open_waist(elements):
    """Leave a narrow horizontal aperture in wide shells for the targeting brackets."""
    parts = []
    for item in elements:
        low, high = item["from"], item["to"]
        if ("rotation" in item or high[1] <= 7.45 or low[1] >= 8.55 or
                (low[0] >= 3.5 and high[0] <= 12.5 and low[2] >= 3.5 and high[2] <= 12.5)):
            parts.append(item)
            continue
        if low[1] < 7.45:
            parts.append({**item, "to": [high[0], 7.45, high[2]]})
        if high[1] > 8.55:
            parts.append({**item, "from": [low[0], 8.55, low[2]]})
    return parts


def targeting_frame():
    # World-axis-aligned display: .6 x 1.8 x .6 standing; exact current Bukkit box in other poses.
    g=Body();b=g.box
    for s in (-1,1):
        for t in (-1,1):
            for y in (.22,14.4,28.58):
                b(s*4.0,y,t*4.62,1.62,.36,.36,3)
                b(s*4.62,y,t*4.0,.36,.36,1.62,3)
            for y in (1.0,27.8): b(s*4.62,y,t*4.62,.36,1.65,.36,3)
    return g.parts["body"]


def add_outfits(entries, encode, roster):
    root="assets/mobarena/"
    forms = [(humanoid,"skeleton stray wither_skeleton zombie drowned piglin zombified_piglin piglin_brute enderman iron_golem warden"),
             (quadruped,"creeper panda"),(winged,"phantom ender_dragon"),(guardian,"guardian elder_guardian"),
             (cube,"ghast magma_cube slime"),(orbital,"blaze wither"),(insect,"bee silverfish"),
             (arachnid,"spider cave_spider")]
    if set(roster) != set(COLORS):
        raise ValueError("Stock wardrobe palette does not match the hero roster")
    def model(path, texture, elements):
        for e in elements:
            if any(v < -16 or v > 32 for v in e["from"]+e["to"]):
                raise ValueError("Costume part outside vanilla bounds: "+path)
        entries[root+"models/item/outfit/"+path+".json"]=encode({
            "textures":{"surface":"mobarena:item/outfit/"+texture, "particle":"#surface"}, "elements":elements})
        entries[root+"items/outfit/"+path+".json"]=encode({"model":{
            "type":"minecraft:model","model":"mobarena:item/outfit/"+path}})
    for recipe,heroes in forms:
        for hero in heroes.split():
            g=Body();recipe(hero,g)
            entries[root+"textures/item/outfit/"+hero+".png"]=atlas(hero)
            for group,parts in g.parts.items():
                if not parts: raise ValueError("Empty outfit part: "+hero+"/"+group)
                model(hero+"/"+group,hero,open_waist(parts))
    model("bounds","skeleton",targeting_frame())
