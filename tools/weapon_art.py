"""Minecraft 1.21.4 cuboid weapon models and animated surface atlases for the arena roster."""
import json
import math
from collections import defaultdict

from cast_model_art import box
from skill_hud import png

# Positions are in model pixels. Body, edge, leather and emissive-looking inlays use
# separate atlas quadrants so that an attack can illuminate a bevel without recoloring the grip.
def geometry(hero):
    parts = []

    def part(x, y, z, w, h, d, surface=0, tilt=0, axis="z"):
        parts.append(box(8+x, 8+y, 8+z, w, h, d, surface, (axis, tilt) if tilt else None))

    def grip():
        part(0, -4, 0, 2.4, 8, 2.4, 2)
        for y in [-7, -5, -3]:
            part(0, y, 0, 2.8, .65, 2.8, 1)

    def arms(count, radius, y, w, h, surface, z=0):
        for i in range(count):
            angle = math.tau*i/count
            part(radius*math.cos(angle), y, z+radius*math.sin(angle), w,h,w,surface)

    def blade(y, length, width, tilt=0):
        part(0,y,0,width,length,1.7,0,tilt)
        part(width*.41,y,.04,.75,length,1.85,1,tilt)
        part(-width*.24,y,.94,.48,length*.82,.25,3,tilt)

    if hero in ("skeleton", "stray", "blaze"):
        # Rib bow, antler bow and a brazier bow, each with its own limb profile.
        part(0,0,0,2.2,5,2.4,2)
        for sign in [-1,1]:
            part(1.2,sign*4.6,0,2.65,5.5,2.4,0,sign*-22.5)
            part(2.5,sign*7.6,0,1.9,3.2,1.9,1)
            part(1.7,sign*9.3,0,1.5,3.1,1.45,1,sign*22.5)
            part(.2,sign*9.8,0,2,1.1,1.3,2)
            part(-1.7,sign*5.2,0,.45,10.5,.52,3,sign*-22.5)
            if hero == "stray":
                part(3.95,sign*6,0,1.4,4,1.4,3,sign*-45)
                part(5.05,sign*7,0,1.2,2,1.2,1)
            if hero == "blaze":
                part(3.6,sign*3.8,0,2,5.3,2,1)
                part(5,sign*6,0,1.2,3.8,1.2,3)
        if hero=="skeleton":
            part(1.1,0,0,3,2.5,3,0)
            part(2.6,0,0,.55,1.15,1.5,3)
        if hero=="blaze":part(1.8,0,0,3.3,3.3,3.3,3,45)
    elif hero in ("zombie","ender_dragon","warden","iron_golem","magma_cube","slime","panda"):
        # A wearable gauntlet. The knuckles face forward rather than resting in the palm.
        part(0,-2,0,5.4,4.8,5.7,2)
        part(0,1.5,0,6.4,4.2,6.0,0)
        if hero in ("zombie","ender_dragon"):
            for x in [-2.35,0,2.35]:
                part(x,3.5,.6,1.8,3,2.1,0)
                part(x,5.4,1.45,1.25,3.25,1.25,1,22.5,"x")
            if hero=="ender_dragon":
                for side in [-1,1]:
                    part(side*3.8,2,-1,1.5,6.0,2,1,-side*22.5)
                    part(side*3.3,-.15,-2,1.2,3,3.3,3)
        elif hero=="warden":
            for side in [-1,1]:
                part(side*3.45,3,0,1.85,5.7,1.85,1,-side*22.5)
            part(0,2,3.15,3.8,1.3,.6,3)
            part(0,.1,3.2,2.5,.7,.65,3)
        elif hero=="iron_golem":
            part(0,2.2,0,8,4,6.4,1)
            for x in [-2.7,0,2.7]:part(x,3,3.4,1.7,2.6,1.5,0)
            part(-2.8,.3,2.8,.8,6,.7,3,-22.5)
        elif hero=="magma_cube":
            for i in range(3):
                part(0,2+i*2.05,0,6.6-i*.6,1.4,6.5-i*.6,1)
                part(0,3+i*2.05,0,5.2-i*.6,.65,5.1-i*.6,3)
        elif hero=="slime":
            part(0,4.2,.3,5.5,3.1,5.6,1)
            part(-1,5,3.3,1.3,1,.45,3)
            part(2.7,1.1,1,2.1,2,3,1)
        else:
            for x in [-2.5,0,2.5]:
                part(x,3.5,1,2,3.7,2.3,1)
                part(x,4.4,2.3,1.45,1.3,1.6,0)
            part(-3.4,-1,1.8,2,8,2,3,-22.5)
    elif hero in ("wither","wither_skeleton","zombified_piglin","phantom","enderman"):
        grip()
        if hero=="wither":
            part(0,1.2,0,6.5,2.2,2.5,1,-22.5)
            for x,h in [(-2.2,6),(0,9),(2.2,6)]:
                part(x,h/2+2,0,1.4,h,1.7,0)
                part(x,h+2,0,1,2,1.3,3,22.5)
        elif hero=="phantom":
            for side in [-1,1]:
                part(side*3.0,2.7,0,6.8,2.1,1.6,1,side*22.5)
                part(side*4.7,4.1,0,5.2,2.6,1.1,0,side*45)
                part(side*6.6,6.4,0,1.2,4,1,3)
        elif hero=="enderman":
            part(0,0,0,4,3.1,4,3,45)
            for i in range(4):
                part(.45*i,2+i*2.5,0,2.9-i*.35,2.3,1.7,0)
                part(.45*i,2.7+i*2.5,.9,2-i*.35,.45,.3,3)
        else:
            part(0,0,0,7,1.6,2.5,1,22.5 if hero=="zombified_piglin" else 0)
            blade(5.3,9.5,3 if hero=="wither_skeleton" else 4)
            part(.4,10.9,0,2,2.8,1.4,1,-22.5)
            if hero=="zombified_piglin":part(-3,-2,0,1.15,4.4,1.6,1,-22.5)
    elif hero in ("elder_guardian","guardian","ghast","creeper"):
        grip()
        size=5 if hero=="guardian" else 4
        part(0,3.5,0,size,6,size,0,45)
        part(0,3.4,2.5,2.6,2.8,1.1,3)
        n={"guardian":4,"elder_guardian":5,"creeper":3,"ghast":6}[hero]
        arms(n,3.6,2.5,1.65,5.5,1)
        if hero=="guardian":
            part(0,3.2,4.4,2.7,2.7,5.2,1)
            part(0,3.2,7.2,1.8,1.8,1,3)
        elif hero=="elder_guardian":
            arms(3,2.2,7,1.2,4.2,3)
        elif hero=="ghast":
            part(0,7.5,0,2.6,2.7,2.6,1,45)
            part(0,9.3,0,1.3,1.75,1.3,3)
        else:
            part(0,7,0,3.5,2,3.5,2)
            part(.9,9,0,1,3.7,1,3,-22.5)
    elif hero in ("spider","cave_spider","silverfish","bee"):
        part(0,-3,0,3.4,5,3.3,2)
        part(0,.6,0,5,3.3,3.8,0)
        if hero=="bee":
            part(0,4.6,.2,2.4,6,2.4,1)
            part(0,8.6,.2,1.25,3.4,1.25,3)
            for side in [-1,1]:part(side*3.2,1,-.5,1.6,4.7,.9,1,side*-45)
        else:
            span=2.1 if hero=="silverfish" else 3.6
            for side in [-1,1]:
                part(side*span,3.3,0,2.3,5.2,2.2,0,side*-22.5)
                part(side*(span+.5),6.6,.4,1.55,3.4,1.55,1,side*22.5)
                if hero=="cave_spider":part(side*span,4.5,1.1,.85,3.4,.7,3)
                if hero=="silverfish":part(side*1.1,4.5,1.2,1.15,3.2,1.2,1)
    elif hero in ("piglin_brute","piglin","drowned"):
        grip()
        if hero=="piglin_brute":
            part(0,3,0,2.4,7,2.4,2)
            part(-2.7,5,0,5.3,5.7,2.45,0,22.5)
            part(-5.1,4.6,0,1.3,7,2.8,1,22.5)
            part(2.15,5.8,0,3.5,2.6,2,3)
        elif hero=="drowned":
            part(0,3,0,1.7,13,1.7,0)
            part(0,9.8,0,1.05,3,1.05,3)
            for side in [-1,1]:
                part(side*2.6,5.3,0,1.35,6.6,1.35,1)
                part(side*1.3,2.6,0,2.9,1.15,1.55,0)
        else:
            part(0,1,0,2.8,3,12,0)
            part(0,1.2,5,3.8,3.7,2.7,1)
            for side in [-1,1]:
                part(side*3.5,1.3,2.7,6.5,1.6,2,1,side*-22.5,"y")
                part(side*3.6,1.6,-.6,6.7,.6,.65,3,side*22.5,"y")
    else:
        raise ValueError(f"No weapon designed for {hero}")
    return parts

FALLBACKS = {"skeleton": "bow", "zombie": "rotten_flesh", "creeper": "gunpowder",
             "ender_dragon": "dragon_breath", "wither": "wither_skeleton_skull",
             "elder_guardian": "prismarine_shard", "warden": "echo_shard"}
PHASES = ("idle", "attack", "charged", "charged_attack")


def weapon_selector(hero):
    variants = {state: {"type": "minecraft:model", "model": f"mobarena:item/weapon/{hero}/{state}"}
                for state in PHASES}
    return {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 1,
            "cases": [{"when": state, "model": variants[state]} for state in PHASES[1:]],
            "fallback": variants["idle"]}


def surface(colors, state):
    palette = [tuple(bytes.fromhex(color)) for color in colors]
    frames = 1 if state == "idle" else 8
    out = []
    for frame in range(frames):
        for y in range(32):
            row = bytearray()
            for x in range(32):
                u, v = x % 16, y % 16
                grain = (u + v // 5 + v // 8) % 8
                if y < 16:
                    index = (1, 2, 2, 2, 2, 2, 2, 3)[grain] if x < 16 else (2 if grain < 2 else 3)
                elif x < 16:
                    index = (4, 4, 1, 0, 4, 2)[(u + v // 2) % 6]
                else:
                    index = 3 if (2*u-v) % 12 < 2 else 5
                base = palette[index]
                mix = 0
                if frames > 1 and (x >= 16 or y < 16):
                    band = (u - v // 2 - frame*2) % 16
                    if "attack" in state:
                        mix = .9 if band < 4 else .16
                    if "charged" in state:
                        mix = max(mix, (.32 + .52*(1+math.cos(band*math.pi/8))/2)
                                  * (1 if x >= 16 else .55))
                glow = palette[5] if "charged" in state else (255, 248, 218)
                row.extend((*[round(a*(1-mix)+b*mix) for a,b in zip(base,glow)],255))
            out.append(row)
    return png(out)


def add_weapons(entries, encode, core, roster):
    themes = json.loads((core / "cast-models.json").read_text(encoding="utf8"))
    native = json.loads((core.parents[3] / "art/weapon-vanilla-models-1.21.4.json").read_text(encoding="utf8"))
    by_carrier = defaultdict(list)
    index = set()
    for hero, theme in themes.items():
        carrier = roster[hero].get("weapon", {}).get("model", FALLBACKS.get(hero, "iron_sword"))
        by_carrier[carrier].append({"when": f"mobarena:weapon/{hero}", "model": weapon_selector(hero)})
        index.add(f"{hero}/{carrier}")
        prefix = "assets/mobarena/"
        shape = f"item/weapon/{hero}/shape"
        poses = {}
        for hand, sign in [("righthand",1), ("lefthand",-1)]:
            poses["firstperson_"+hand] = {"rotation":[4,-24*sign,-18*sign], "translation":[1,2,-1], "scale":[.78]*3}
            poses["thirdperson_"+hand] = {"rotation":[0,-12*sign,-10*sign], "translation":[0,3,1], "scale":[.73]*3}
        poses["gui"] = {"rotation":[21,-35,-17], "scale":[.78]*3}
        entries[prefix+"models/"+shape+".json"] = encode({"ambientocclusion":False,"display":poses,
                                                            "elements":geometry(hero)})
        for state in PHASES:
            tex = f"item/weapon/{hero}/{state}"
            entries[prefix+"models/"+tex+".json"] = encode({"parent":"mobarena:"+shape,
                    "textures":{"ink":"mobarena:"+tex,"particle":"mobarena:"+tex}})
            pngpath = prefix+"textures/"+tex+".png"
            entries[pngpath] = surface(theme["colors"], state)
            if state != "idle":
                entries[pngpath+".mcmeta"] = encode({"animation":{"frametime":3 if state=="charged" else 1}})
    for item, cases in by_carrier.items():
        path=f"assets/minecraft/items/{item}.json"
        # Cast objects may use the same vanilla item; retain their dispatch and vanilla fallback.
        original = json.loads(entries[path]) if path in entries else native.get(item, {
            "model":{"type":"minecraft:model","model":"minecraft:item/"+item}})
        original["model"] = {"type":"minecraft:select","property":"minecraft:custom_model_data",
                             "cases":cases,"fallback":original["model"]}
        entries[path] = encode(original)
    return index
