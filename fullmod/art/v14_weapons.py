"""Original equipment for the nineteen additions to the arena.

All coordinates are in model pixels relative to the grip (8,8,8). Shared
bodies never move inside the palm; skeletal motion drives the grip. Draw
strings, nocked bolts, weapon edges and casting mechanisms are separate,
lightweight item layers selected by BowCycle. All materials are procedural.
"""
from __future__ import annotations

import json
import math
import random
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources'
ART = ROOT / 'assets/mobarena'
PROFESSIONS = ROOT / 'data/mobarena/mobarena/professions'

# Weapon family selects a pose from player_actions.json. The projectile's
# speed comes from the authoritative kit on every integration pass.
PROFILES = {
    'bogged': ('bow', 'arrow', '荧紫孢囊舒开，箭簇发亮'),
    'parched': ('bow', 'arrow', '日冕弓梢，赤昼金羽'),
    'illusioner': ('bow', 'arrow', '对称镜棱与青色晶矢'),
    'vex': ('sword', 'none', '幽翼护手，猩红裂刃'),
    'vindicator': ('axe', 'none', '血石斧芯，冰钢外锷'),
    'shulker': ('eye_staff', 'prismarine', '浮甲分离，螺芯增辉'),
    'breeze': ('fire_staff', 'prismarine', '铜叶风轮，青白旋刃'),
    'zombie_nautilus': ('eye_staff', 'prismarine', '螺钿水珠与珊瑚尖刺'),
    'witch': ('skull_staff', 'fireball', '晶瓶翻沸，魔药逸散'),
    'zombie_villager': ('skull_staff', 'prismarine', '秤盘倾斜，翠玉结晶'),
    'evoker': ('skull_staff', 'prismarine', '符牙张开，琥珀裂光'),
    'hoglin': ('ram', 'none', '獠牙冲顶'),
    'zoglin': ('ram', 'none', '腐牙横扫'),
    'giant': ('heavy_fist', 'none', '石拳蓄力'),
    'husk': ('claw', 'none', '沙爪扫击'),
    'endermite': ('mandible', 'none', '双颚咬合'),
    'creaking': ('long_arm', 'none', '木爪裂地'),
    'camel_husk': ('fist', 'none', '驼蹄扬沙'),
    'zombie_horse': ('ram', 'none', '磷火踏击'),
}
BARE = frozenset(('hoglin','zoglin','giant','husk','endermite','creaking','camel_husk','zombie_horse'))


def weapon_info(hero: str, profession: dict) -> dict:
    family, missile, effect = PROFILES[hero]
    weapon = profession['weapon']
    assert weapon['mode'] == ('melee' if missile == 'none' else 'ranged'), hero
    assert bool(weapon.get('unarmed', False)) == (hero in BARE), hero
    proj = {'kind': missile}
    if missile != 'none':
        path = f'mobarena:basic_projectile/{hero}/'
        proj.update(model=path + 'normal', chargedModel=path + 'charged',
                    speed=weapon['projectileSpeed'], radius=.14 if family == 'bow' else .19)
    return dict(name=weapon['name'], family=family, empoweredFamily=family,
                textures=[] if hero in BARE else [f'mobarena:item/weapon/{hero}'],
                basicIcon=True, empoweredFeature=effect, projectile=proj)

# Ink, leather/wood, enamel, metal, metal rim, core, illuminated edge, bloom.
PALETTE = {
    'bogged': '201d32 53422e 496c38 89b567 d5de8a 9245c8 ed85ff f9e4ff',
    'parched': '30222d 723528 c34e22 d58a31 ffce5e ff6430 ffe498 fffde3',
    'illusioner': '171531 3b2472 8357bb c68b49 f8d687 228dc6 55edff e8feff',
    'vex': '1e2037 383757 395c82 6398ba c3eeff 93274b ff344b ffd7cd',
    'vindicator': '171a28 653235 88334a 516277 b2d4e9 b41c37 ff4548 fff2ed',
    'shulker': '231435 49245d 7948a1 a778cf f1b0fb c77019 ffc749 fffada',
    'breeze': '142b44 3e536b 548cb8 ad6846 f1be74 2ebacf 69f8ff e7ffff',
    'zombie_nautilus': '122743 1b5570 4487a1 d0c7ab f7fcf7 d43b39 ff7970 ffede5',
    'witch': '221334 422654 632b7c 40855f a0ef8c ce417f ff8bbb ffe9fa',
    'zombie_villager': '1a2628 563b32 3f715c b77c3c f6c978 058e73 32ecae dcffdf',
    'evoker': '0a2022 164742 227963 c2ae81 fff3d1 a15618 ffaa32 fff3b1',
}
INK, STOCK, COAT, METAL, RIM, CORE, LIGHT, GLINT = range(8)
WAND = {'witch', 'zombie_villager', 'evoker'}
ORBS = {'shulker', 'zombie_nautilus', 'breeze'}


def export_texture(hero):
    from PIL import Image
    from PIL.ImageColor import getrgb
    atlas = Image.new('RGB', (64, 64))
    rng = random.Random(hero)
    for i, color in enumerate(PALETTE[hero].split()):
        base = getrgb('#' + color)
        for side in (0, 1):
            for y in range(16):
                for x in range(16):
                    u, v = x / 15, y / 15
                    border = min(x, 15-x, y, 15-y)
                    if i <= STOCK:
                        # Wrapped hide / carved grain with irregular cross seams.
                        seam = (x*.35 + y + math.sin(x*.6 + y*.25)) % 6
                        k = .78 if seam < 1 else 1.12 if seam < 2 else 1
                    elif i <= RIM:
                        # Metal blade grind and a broad white reflection.
                        k = .84 + (.35 if (x + 2*y) % 30 in range(8, 17) else 0) + .18*u
                    else:
                        # Crystal facets catch diagonally opposite corners.
                        k = .87 + .26 * (u > v) + .18*(u+v < 1) + .10*(abs(u-v) < .15)
                    if border == 0:
                        k *= 1.23 if y == 0 or x == 0 else .60
                    elif border == 1:
                        k *= 1.09
                    k = (k + rng.uniform(-.045, .045)) * (.83 if side else 1)
                    atlas.putpixel(((i%4)*16+x, (i//4 + 2*side)*16+y),
                                   tuple(round(min(255, c*k + (15 if i>=LIGHT else 0))) for c in base))
    path = ART / 'textures/item/weapon' / f'{hero}.png'
    path.parent.mkdir(parents=True, exist_ok=True)
    atlas.save(path)


def write(base, name, data):
    path = ART / base / f'{name}.json'
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(',', ':'), ensure_ascii=False)+'\n', encoding='utf8')


def context(yaw, pitch, tilt, pos, scale):
    return {'rotation': [pitch,yaw,tilt], 'translation': pos, 'scale': [scale]*3}


def display(hero):
    # Native ItemInHandLayer and our articulated wrist both apply the same basis:
    # +X is forward after yaw +90, Y remains perpendicular to the forearm.
    # The item renderer negates the yaw and roll for left-hand descriptors.
    bow = PROFILES[hero][0]=='bow'
    yaw = 90 if bow or hero == 'vindicator' else 26 if hero in WAND | ORBS else 53
    scale = .88 if bow else .93 if hero in WAND else 1.04 if hero=='vex' else .85
    hand = (.62, -.75, 1, -.8) if bow else (.58, .15, 1, -.45) if hero in WAND else (
        .68, .55, 1.5, -.65) if hero in ORBS else (.66, .5, 1.1, -.6)
    out = {}
    for side,s in [('righthand',1),('lefthand',-1)]:
        out['thirdperson_'+side] = context(yaw*s, 0, 0, [0,0,0], scale)
        out['firstperson_'+side] = context((79 if bow else yaw-17)*s, 0 if bow else 4,
                                           (-9 if bow else -16)*s, list(hand[1:]), hand[0])
    out['gui'] = context(-30, 22, -13, [0, -1 if hero in WAND else 0, 0], .6)
    out['ground'] = context(0, 0, 85, [0, 2, 0], .53)
    out['fixed'] = context(0, 0, 0, [0, 0, 0], .68)
    return out


def coords(values):
    return [round(x+8,4) for x in values]


class Model:
    def __init__(self, hero):
        self.hero = hero
        self.elements = []

    def box(self, mat, x, y, z, w, h, d, angle=0, axis='z'):
        assert min(w,h,d)>0
        center = (x,y,z)
        half = (w/2,h/2,d/2)
        elem = {'from': coords(c-e for c,e in zip(center,half)),
                'to': coords(c+e for c,e in zip(center,half)), 'faces': {}}
        assert min(elem['from'])>=-16 and max(elem['to'])<=32
        if angle:
            assert abs(angle) in (22.5,45)
            elem['rotation'] = {'axis':axis,'angle':angle,'origin':coords(center)}
        if mat >= LIGHT:
            elem.update(shade=False, light_emission=13 if mat==LIGHT else 15)
        for face in ('north','south','east','west','up','down'):
            u,v = (mat%4)*4, (mat//4)*4 + (8 if face in ('down','west') else 0)
            elem['faces'][face] = {'uv':[u,v,u+4,v+4], 'texture':'#surface'}
        self.elements.append(elem)

    def save(self, name, missile=False):
        tex = f'mobarena:item/weapon/{self.hero}'
        model = {'textures': {'particle':tex, 'surface':tex},
                 'ambientocclusion':False, 'elements': self.elements}
        if not missile:
            model['display'] = display(self.hero)
        assert 0<len(self.elements)<=64
        write('models/item', name, model)
        return {'type':'minecraft:model', 'model':f'mobarena:item/{name}'}


def item(name, *layers):
    if not layers:
        selector = {'type':'minecraft:empty'}
    elif len(layers)==1:
        selector = layers[0]
    else:
        selector = {'type':'minecraft:composite','models':list(layers)}
    write('items', name, {'hand_animation_on_swap':False,'model':selector})


def shaft(model, head):
    b = model.box
    b(STOCK,0,head/2-3,0,1.34,head+6,1.34)
    b(INK,0,0,0,1.72,4.65,1.72)
    for y in (-2.25,-.9,.55,2.1):
        b(METAL if abs(y)>2 else COAT,0,y,0,1.89,.39,1.89)
    b(METAL,0,-5.9,0,2,1.56,2)
    b(CORE,0,-6.8,0,1.47,1.47,1.47,45)
    b(COAT,0,head-2.4,0,1.8,3,1.8)
    b(RIM,0,head-3.58,0,1.96,.42,1.96)
    b(METAL,0,head-.64,0,2.1,.8,2.1)


def bow_body(model):
    b = model.box
    hero = model.hero
    b(STOCK,0,0,0,1.34,5.2,1.42)
    for y in (-2.25,-1.1,1.1,2.25):
        b(METAL if abs(y)>2 else INK,0,y,0,1.6,.43,1.6)
    for s in (-1,1):
        # Recurved limb, overlapping ferrules, offset nocking tip and sight.
        b(INK,.55,s*3.9,0,1.92,3.98,1.75,-22.5*s)
        b(COAT,.76,s*3.95,0,1.5,3.9,1.86,-22.5*s)
        b(METAL,1.14,s*5.78,0,2.0,1.6,1.94)
        b(STOCK,.0,s*7.52,0,1.9,4.82,1.5,45*s)
        b(RIM,-.08,s*7.59,0,.72,4.74,1.62,45*s)
        b(METAL,-1.76,s*9.34,0,1.48,2.1,1.38,45*s)
        b(CORE,-2.44,s*10.05,0,1.15,1.15,1.46,45)
        b(COAT,-2.8,s*10.38,0,1.56,.67,.92)
        if hero=='bogged':
            # Moss shelf and a pair of bracket fungi on each limb.
            b(COAT,.52,s*8.4,0,1.5,2.27,1.42,45*s)
            for i in range(2):
                x,y = (2.6,s*5.15) if not i else (2,s*7.63)
                b(RIM,x,y,0,1.85,.62,1.1,22.5*s)
                b(CORE,x+.77,y+s*.23,0,1.2,1.84,1.91,22.5*s)
                b(COAT,x+.17,y,0,.6,2.34,2.26,22.5*s)
            b(COAT,-.36,4.62*s,0,1.1,1.93,1.6,22.5*s)
        elif hero=='parched':
            # Bladed crescent, swept sun rays.
            b(COAT,2.35,6.18*s,0,1.48,4.96,1.26,22.5*s)
            b(RIM,3.16,5.93*s,0,.47,5.23,1.1,22.5*s)
            b(METAL,2.57,8.42*s,0,.87,4.48,.99,-22.5*s)
            b(RIM,3.66,7.21*s,0,.68,3.46,.85,-22.5*s)
            b(CORE,1.7,5.2*s,0,1.8,1.8,2.04,45)
        else:
            # Hollow lozenge sights and floating mirror splinters.
            for sx in (-1,1):
                b(METAL,2.05+sx*.84,5.87*s,0,.53,2.96,1.21,22.5*s*sx)
                b(RIM,2.05+sx*.84,3.37*s,0,.49,2.9,1.12,-22.5*s*sx)
            b(COAT,2.04,4.59*s,0,1.66,1.66,1.49,45)
            b(CORE,.15,9.27*s,0,1.6,1.6,1.08,45)
            b(RIM,1.37,10.52*s,0,.89,.89,.82,45)


def bow_action(model, frame, charged):
    b = model.box
    hero = model.hero
    nock = -2.8 - (0,1.15,2.86,4.87,-.32,.1,0)[frame]
    # Split into one 45-degree run and one 22.5-degree/straight run.
    # Every joint and both limb tips stay joined even at full draw.
    for s in (-1,1):
        x = nock
        y = 0.
        run = abs(nock+2.8)
        tilt = 1 if nock< -2.8 else -1
        for a in (45,22.5,0):
            tangent = math.tan(math.radians(a))
            if a==45:
                dy=max(0,(run-10.38*math.tan(math.pi/8))/(1-math.tan(math.pi/8)))
            elif a==22.5:
                dy=min(10.38-y,run/tangent)
            else:
                dy=10.38-y
            dx=dy*tangent
            if dy>.0001:
                b(GLINT if charged else RIM,x+tilt*dx/2,(y+dy/2)*s,0,.20,
                  math.hypot(dx,dy)+.055,.22,-tilt*s*a)
            x+=tilt*dx
            y+=dy
            run-=dx
        assert abs(x+2.8)<.005 and abs(y-10.38)<.005
        t = (0,.28,.62,1,.43,.1,.03)[frame]
        if hero=='bogged':
            b(LIGHT,3.47,5.37*s,0,.75+t*.25,1.23,2.09,22.5*s)
        elif hero=='parched':
            b(LIGHT,1.7,5.2*s,0,1.17,1.17,2.2,45)
        else:
            b(LIGHT,2.04,4.59*s,0,1,1,1.73,45)
        if charged or frame in (1,2,3,4):
            b(GLINT if charged else LIGHT,3.9+.48*t,5.15*s,0,.73,.73,.56,45)
    if 0<=frame<=3:
        b(METAL,nock,0,.47,.51,.58,1.25)
        b(RIM,nock+6.5,0,.95,13,.37,.35)
        b(COAT,nock+1.76,0,.95,2.64,1.06,.32)
        b(METAL,nock+1.76,0,.95,2.4,.31,1.06)
        b(CORE,nock+12.7,0,.95,1.88,1.36,1.07,45)
        b(GLINT if charged else LIGHT,nock+13.55,0,.95,1.56,.6,.63)


def wand_body(model):
    h,b = model.hero,model.box
    shaft(model,9.2)
    b(INK,0,9.4,0,3.3,1.3,2.2)
    if h=='evoker':
        for s in (-1,1):
            b(COAT,2.2*s,10.18,0,1.45,4.4,1.58,-45*s)
            b(RIM,3.5*s,12.58,0,1.55,3.46,1.24,22.5*s)
            b(METAL,2.67*s,14.15,0,.8,1.77,1.1,45*s)
            b(COAT,1.3*s,8.73,0,1.58,3.44,1.84,45*s)
        b(METAL,0,9.51,0,1.88,1.88,2.58,45)
        b(CORE,0,9.51,0,1.03,1.03,2.75,45)
    elif h=='witch':
        b(METAL,0,10,0,3.55,.72,3.56)
        b(COAT,0,10.48,0,4.04,.61,4.06)
        b(INK,0,13.06,0,2.73,1.32,2.75)
        b(RIM,0,13.79,0,3.17,.74,3.16)
        b(STOCK,0,14.49,0,1.94,.71,1.98)
        for s in (-1,1):
            b(METAL,2.15*s,11.75,0,.54,2.34,2.89)
            b(RIM,1.57*s,12.78,0,1.8,.43,2.54,45*s)
            b(METAL,2.0*s,9.2,0,.82,4.85,1.39,-45*s)
            b(RIM,3.72*s,11.16,0,.66,2.1,1,22.5*s)
            b(COAT,1.26*s,6.9,0,1.27,2.04,1.73,-22.5*s)
    else:
        # Merchant's balance. Pin, opposed emerald, hanging lead counterweights.
        b(COAT,0,11.28,0,1.42,4.5,1.52)
        b(RIM,0,13.51,0,2.29,2.29,1.33,45)
        b(CORE,0,13.51,0,1.56,1.56,1.57,45)
        b(METAL,0,11.24,0,1.86,1.86,1.8,45)
        for s in (-1,1):
            b(COAT,1.35*s,9.55,0,1.04,2.64,1.58,-45*s)
            b(RIM,1.56*s,7.82,0,.51,1.8,.53,22.5*s)


def wand_action(model, frame, charged):
    h,b = model.hero,model.box
    t = (.34,1,.78,.36,.12,.025,0)[frame]
    bright = GLINT if charged else LIGHT
    if h=='evoker':
        y=12.05+t
        b(CORE,0,y,0,2.13,2.13,1.83,45)
        b(bright,0,y,0,1.33,1.33,1.98,45)
        for s in (-1,1):
            b(METAL,s*(1.47+.43*t),11.42,0,.83,2.48,.96,22.5*s)
            b(RIM,s*(1.24+.4*t),12.41,0,.43,1.32,.76,45*s)
            b(bright,s*(.72+.58*t),14.6+.4*t,0,.72,.72,.63,45)
    elif h=='witch':
        b(CORE,0,11.53+t*.27,0,3.74,1.56+t*.48,3.21)
        b(bright,0,10.99,0,3.81,.51,3.31)
        b(GLINT,-.86,11.84+t*.22,0,.51,.5,3.32)
        for i in range(3):
            phase=(t+i*.31)%1
            size=.51+.29*phase
            b(bright,(i-1)*1.58,14.77+1.53*phase,.2,size,size,size,45)
    else:
        b(bright,0,13.51,0,1.02,1.02,1.66,45)
        b(bright,0,11.24,0,.86,.86,2.06,45)
        for s in (-1,1):
            lift=s*(1.4*t-.33)
            # Segmented offset balance arms keep the pan below its support.
            b(RIM,s*1.71,11.24+lift*.5,0,3.68,.62,1.16)
            b(METAL,s*3.51,11.24+lift*.58,0,.84,1.28,1.24)
            b(RIM,s*4,11.24+lift,0,1.5,.53,.88)
            for q in (-1,1):
                b(METAL,s*4+.5*q,9.61+lift,0,.22,3.03,.32,22.5*q)
            b(RIM,s*4,8.23+lift,0,3.28,.48,1.79)
            b(METAL,s*4,7.78+lift,0,2.19,.48,1.27)
            b(bright,s*4,8.98+lift,0,1.07,1.07,1.25,45)


def blade_body(model):
    b=model.box
    if model.hero=='vindicator':
        shaft(model,10.2)
        b(INK,0,10,0,3.42,5.5,2.81)
        # Swept axe edge is on the forward side of the shaft. Rising pick and lock pin aft.
        b(METAL,-2.51,10.82,0,3.11,2.84,2.11,-22.5)
        b(RIM,-4,11.41,0,1.21,1.78,1.64,-22.5)
        b(COAT,1.63,10.5,0,3.96,4.17,2.41)
        b(INK,3.66,9.83,0,3.68,5.81,2.23,-22.5)
        b(METAL,5.06,9.44,0,3.52,6.82,1.94,-22.5)
        b(RIM,5.48,12.97,0,2.8,3.25,1.41,22.5)
        b(RIM,3.12,5.64,0,2.01,3.45,1.43,-45)
        b(RIM,6.52,9.21,0,1.41,5.84,1.14,-22.5)
        b(COAT,4.36,10.15,0,.96,4.76,2.42,-22.5)
        b(METAL,0,13.12,0,2.09,1.78,2.16)
        b(RIM,0,10,0,2.72,2.72,3.1,45)
        b(CORE,0,10,0,1.86,1.86,3.24,45)
        for i in range(3):
            b(RIM,2.2+i*.57,11.42-i*.67,0,.59,.58,2.56,45)
    else:
        # Spectral sword with a split lower edge and a bat-wing guard.
        b(INK,0,.2,0,1.36,6.88,1.24)
        for y in (-2.3,-.9,.5,1.9):
            b(METAL,0,y,0,1.58,.53,1.44)
        b(LIGHT,0,-3.31,0,1.4,1.4,1.16,45)
        b(METAL,0,7.75,0,2.47,9.1,1.02)
        b(COAT,0,8.12,0,1.17,9.91,1.15)
        b(RIM,0,12.84,0,1.81,1.81,1.03,45)
        b(CORE,0,13.54,0,.61,1.75,.77)
        for s in (-1,1):
            b(RIM,1.16*s,8.04,0,.46,8.11,1.11)
            b(COAT,1.9*s,3.31,0,3.27,1.25,1.77,22.5*s)
            b(METAL,3.18*s,4.41,0,.85,2.88,1.46,-22.5*s)
            b(RIM,3.93*s,5.99,0,.41,1.93,1,-22.5*s)
            b(COAT,2.02*s,4.68,0,.8,2.12,1.11,-22.5*s)
        b(METAL,0,3.42,0,2.37,2.37,2.06,45)
        b(CORE,0,3.42,0,1.61,1.61,2.28,45)


def blade_action(model, frame, charged):
    h,b=model.hero,model.box
    t=(.19,.82,1,.51,.19,.05,0)[frame]
    bright=GLINT if charged else LIGHT
    if h=='vindicator':
        b(bright,0,10,0,1+t*.36,1+t*.36,3.36,45)
        if charged or frame>=0:
            b(bright,6.54,9.43,0,.48,1.3+t*4.2,1.45,-22.5)
            for i in range(3):
                b(bright,4.48+.52*i,8.64+.82*i,0,.28,.33,2.49,45)
    else:
        b(bright,0,3.42,0,1+t*.26,1+t*.26,2.4,45)
        b(CORE,0,8.25,0,.6,8.73,1.32)
        b(bright,0,5+t*3.28,0,.38,1.45+t*6.41,1.39)
        if charged or frame>=0:
            for s in (-1,1):
                b(bright,3.62*s,5.12,0,.4,.63+2.18*t,1.58,-22.5*s)


def focus_body(model):
    h,b=model.hero,model.box
    # First-person living focus. In third person the body rig already holds
    # its own resonator, so there is no additional floating humanoid weapon.
    b(INK,0,-1.9,0,1.59,5,1.61)
    b(METAL,0,-4.23,0,2.03,.73,2.04)
    b(RIM,0,.61,0,2.21,.65,2.2)
    if h=='shulker':
        b(COAT,0,1.76,0,6.82,1.86,5.73)
        b(STOCK,0,2.69,0,5.63,.92,5)
        b(RIM,0,1.71,0,7.11,.46,5.89)
        for s in (-1,1):
            b(METAL,2.63*s,2.72,0,1.67,1.67,5.91,45)
            b(INK,2.63*s,2.72,0,1.05,1.05,6,45)
            b(LIGHT,2.63*s,2.72,0,.54,.54,6.14,45)
    elif h=='breeze':
        for s in (-1,1):
            b(COAT,2.35*s,2.43,0,1.11,5.29,1.22,-45*s)
            b(RIM,4.09*s,4.74,0,.72,2.09,1.49)
            b(METAL,4.43*s,5.81,0,.64,2.26,1.14,-22.5*s)
        b(RIM,0,1.68,0,1.99,1.99,1.55,45)
    else:
        # Radial nacre scales build the Nautilus' chambered shell.
        for i in range(12):
            theta=math.tau*i/12
            radius=2.23+i*.117
            b(METAL if i%2 else RIM,math.cos(theta)*radius,4.46+math.sin(theta)*radius,0,
              1.85,1.91,2.76,45 if i%2 else 0)
        b(COAT,0,4.58,0,4.18,4.18,2.03,45)
        for s in (-1,1):
            b(CORE,s*2.59,1.53,0,.92,4.14,1.56,22.5*s)
            b(LIGHT,s*3.63,-.12,0,.56,1.61,1.02,45*s)


def focus_action(model,frame,charged):
    h,b=model.hero,model.box
    t=(.36,1,.85,.45,.14,.04,0)[frame]
    bright=GLINT if charged else LIGHT
    if h=='shulker':
        y=5.8+t*2.26
        b(COAT,0,y,0,6.83,1.51,5.74)
        b(METAL,0,y+.94,0,5.8,.66,4.45)
        b(RIM,0,y-.67,0,7,.39,5.85)
        b(INK,0,y-.98,0,4.97,.44,4.32)
        b(CORE,0,3.97+.98*t,0,2.76,1.76+t*.8,2.91)
        b(bright,0,4.14+t*.93,0,1.22+t*.44,1.22+t*.44,3.13,45)
    elif h=='breeze':
        for i in range(4):
            a=i*math.pi/2+t*1.3
            x,y=math.cos(a),math.sin(a)
            b(METAL,x*2.72,5.28+y*2.72,0,1.26,1.26,1.29,45)
            b(bright,x*2.05-y*.86,5.28+y*2.05+x*.86,0,1.25,1.25,1.48,45)
        b(CORE,0,5.28,0,2.31,2.31,2,45)
        b(GLINT,0,5.28,0,1.28+t*.33,1.28+t*.33,2.27,45)
    else:
        b(CORE,.11,4.55,0,2.11,2.15,2.86,45)
        b(bright,.11,4.55,0,1.57,1.57,3.27,45)
        for i in range(3):
            a=i*math.tau/3+t*1.02
            b(GLINT,2.8*math.cos(a),4.55+2.8*math.sin(a),0,.6,.6,2.98,45)


def projectile(model,charged):
    # SkeletonVisuals rotates the positive Z axis into the server's flight ray.
    h,b=model.hero,model.box
    glow=GLINT if charged else LIGHT
    if PROFILES[h][0]=='bow':
        b(STOCK,0,0,-.14,.62,.62,12.81)
        b(glow,0,0,-.16,.75,.75,9.98)
        b(METAL,0,0,4.73,1.6,1.6,1.5,45)
        b(glow,0,0,6.17,.95,.95,1.96,45)
        for s in (-1,1):
            b(CORE,s*.71,0,-5.16,.85,.46,3,22.5*s,'y')
            b(RIM,0,s*.71,-5.16,.46,.85,3,-22.5*s,'x')
            if h=='illusioner':
                b(COAT,s*1.63,0,4.95,1.22,1.22,1.57,45)
            elif h=='parched':
                b(RIM,s*1.06,0,4.61,.66,1.06,3.7,-22.5*s,'y')
            else:
                b(CORE,s*1.29,0,4.61,1.14,1.59,1.42,45)
                b(glow,s*1.62,0,4.79,.84,.84,1.13,45)
    elif h=='evoker':
        b(COAT,0,0,-1,2.68,2.68,2.69,45)
        for s in (-1,1):
            b(RIM,1.55*s,0,1.14,1.15,1.53,3.48,-22.5*s,'y')
        b(glow,0,0,1.81,.98,.98,4.39,45)
    elif h=='witch':
        b(CORE,0,0,0,3.85,3.84,3.91,45)
        b(glow,0,0,.26,4.12,4.14,1.34,45)
        b(METAL,0,0,-2.46,2.63,2.63,1.19,45)
        b(RIM,0,0,-3,1.96,1.96,.63,45)
    elif h=='zombie_villager':
        b(RIM,0,0,0,3.61,3.61,2.71,45)
        b(COAT,0,0,0,2.86,2.86,3.47,45)
        b(glow,0,0,0,2.04,2.04,4.3,45)
    elif h=='shulker':
        b(CORE,0,0,0,2.76,2.76,3.82,45)
        b(glow,0,0,.86,1.71,1.69,4.45,45)
        for s in (-1,1):
            b(COAT,0,s*1.85,-.17,3.19,1.22,3.36)
            b(RIM,s*1.89,0,-1.04,1.14,2.54,2.9)
    elif h=='breeze':
        b(glow,0,0,0,2.62,2.62,4.52,45)
        for s in (-1,1):
            b(COAT,s*1.81,0,-.71,1.68,.88,3.44,-45*s,'y')
            b(RIM,0,s*1.58,-.62,.83,1.54,3.68,45*s,'x')
    elif h=='zombie_nautilus':
        b(COAT,0,0,.43,3.82,3.82,3.7,45)
        b(RIM,0,0,.53,3.84,3.84,2.78)
        b(glow,0,0,.42,2.18,2.18,5.1,45)
        for i in range(4):
            b(CORE,math.cos(i*1.57)*2.1,math.sin(i*1.57)*2.1,-1.9+i*.61,1.17,1.16,1.21,45)
    if charged:
        for s in (-1,1):
            b(LIGHT,2.21*s,0,-2.98,.42,.43,3.38,-22.5*s,'y')


def build(hero):
    family, missile, _ = PROFILES[hero]
    path = f'weapon/{hero}/'
    if hero in BARE:
        # If a kit item is held for a frame, it must not reveal the selected spell.
        for variant in ('idle','charged'):
            item(path+variant)
        return
    export_texture(hero)
    if hero in WAND:
        body,overlay=wand_body,wand_action
    elif hero in ORBS:
        body,overlay=focus_body,focus_action
    elif family=='bow':
        body,overlay=bow_body,bow_action
    else:
        body,overlay=blade_body,blade_action
    frame=Model(hero)
    body(frame)
    base=frame.save(path+'body')
    for charged in (False, True):
        for i in range(-1,6):
            name = ('charged' if charged else 'idle') if i<0 else ('charged_' if charged else '')+f'attack_{i}'
            frame=Model(hero)
            overlay(frame,i,charged)
            item(path+name,base,frame.save(path+name))
        if missile!='none':
            label = 'charged' if charged else 'normal'
            name = f'basic_projectile/{hero}/{label}'
            frame=Model(hero)
            projectile(frame,charged)
            item(name,frame.save(name,missile=True))


if __name__=='__main__':
    for key in PROFILES:
        build(key)
    print(f'Built {len(PROFILES)-len(BARE)} grip sets and {len(BARE)} empty-hand selectors.')
