"""Minecraft 1.21.11 cuboid weapons and server-paced six-frame attack poses."""
import copy
import json
import math
from collections import defaultdict
from pathlib import Path

from cast_model_art import box, SWATCHES
from skill_hud import png

PROFILES_PATH = Path(__file__).resolve().parents[1] / "art/weapon-animation-profiles.json"
ATTACK_FRAMES = 6
FRAME_FRACTIONS = (0, .16, .32, .48, .68, .84)


def animation_profiles():
    value = json.loads(PROFILES_PATH.read_text(encoding="utf8"))
    if value["frames"] != ATTACK_FRAMES or tuple(value["frameFractions"]) != FRAME_FRACTIONS:
        raise ValueError("Weapon frame contract differs from runtime/preview")
    return value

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

    if hero in ("skeleton", "stray"):
        # Rib and frost bows have separate limbs, a string and an arrow rest.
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
        if hero=="skeleton":
            part(1.1,0,0,3,2.5,3,0)
            part(2.6,0,0,.55,1.15,1.5,3)
    elif hero == "blaze":
        grip()
        part(0,2.4,0,2.1,12.5,2.1,0)
        part(0,7.2,0,5.4,2,5.4,1)
        part(0,10.2,0,3.3,4.7,3.3,3)
        for i in range(4):
            angle = math.tau*i/4
            x, z = math.cos(angle)*3.5, math.sin(angle)*3.5
            part(x,9.6,z,1.35,7.2,1.35,0)
            part(x,13.4,z,1.45,1.3,1.45,3)
        part(0,13.9,0,2.4,3.2,2.4,3,22.5)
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
            # A panda paw, not a bamboo club: black knuckles and a broad soft palm.
            for x in [-2.5,0,2.5]:
                part(x,3.4,.6,2,3.4,2.3,1)
                part(x,4.3,2,1.5,1.3,1.8,1)
            part(0,1.2,3.2,4.6,3.3,1.3,1)
            part(-3.4,.7,1.4,1.8,3.2,2.3,1,-22.5)
    elif hero in ("wither","wither_skeleton","zombified_piglin","phantom","enderman"):
        grip()
        if hero=="wither":
            part(0,2,0,2,11,2,1)
            part(0,5.8,0,8.4,1.5,2.1,0)
            for x, y in [(-3.5,7.5),(0,10),(3.5,7.5)]:
                part(x,y,0,3.2,3.4,3.1,0)
                part(x,y-1.9,.4,2.7,1,2.1,1)
                for side in [-1,1]:
                    part(x+side*.8,y+.2,1.64,.65,.7,.26,3)
        elif hero=="phantom":
            for side in [-1,1]:
                part(side*3.0,2.7,0,6.8,2.1,1.6,1,side*22.5)
                part(side*4.7,4.1,0,5.2,2.6,1.1,0,side*45)
                part(side*6.6,6.4,0,1.2,4,1,3)
        elif hero=="enderman":
            part(0,2,0,2.5,13,2.8,0)
            part(0,7.4,0,4.1,2.5,3.1,3)
            part(0,10.2,.3,4.5,4.1,3.7,0)
            for x in [-1.5,0,1.5]:
                part(x,13.1,.7,1.15,4.5,1.4,0)
                part(x,15.1,1.3,1.05,1.7,1.1,1,22.5,"x")
        elif hero == "wither_skeleton":
            # Studio-board greatblade: the original grip and pose origin remain
            # fixed; its long, stepped black blade surrounds a two-sided ember
            # channel.  Model extents remain inside vanilla's [-16, 32] range.
            part(0, .2, 0, 7.8, 1.35, 2.8, 1)
            for sign in (-1, 1):
                part(sign * 3.5, .85, 0, 1.3, 2.3, 2.5, 0, sign * -22.5)
            part(0, 11.4, 0, 3.6, 21.0, 1.92, 0)
            for sign in (-1, 1):
                part(sign * 1.72, 11.4, 0, .53, 20.8, 2.02, 1)
                for i in range(7):
                    part(sign * 2.11, 2.25 + i * 2.8, 0, 1.16, 1.28, 2.1, 0)
                    part(sign * 2.32, 2.38 + i * 2.8, 0, .61, .5, 2.18, 1)
                part(0, 11.3, sign * 1.02, 1.0, 19.7, .23, 3)
                for i in range(9):
                    part(.11 if i % 2 else -.08, 2.5 + i * 2.08, sign * 1.17,
                         .46, 1.03, .13, 3)
            part(0, 22.2, 0, 2.4, 1.7, 1.85, 0)
            part(0, 23.0, 0, 1.16, 1.6, 1.54, 1)
            part(0, 21.9, 1.01, .58, 1.52, .24, 3)
            part(0, 21.9, -1.01, .58, 1.52, .24, 3)
        else:
            part(0,0,0,7,1.6,2.5,1,22.5 if hero=="zombified_piglin" else 0)
            blade(5.3,9.5,4)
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
            # Blade faces +X in hold space; the old negative-X edge pointed
            # inward/left while the short counterweight faced the strike.
            part(2.7,5,0,5.3,5.7,2.45,0,-22.5)
            part(5.1,4.6,0,1.3,7,2.8,1,-22.5)
            part(-2.15,5.8,0,3.5,2.6,2,3)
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
PHASES = ("idle", "attack", "charged", "charged_attack") + tuple(
    f"{family}_{frame}" for family in ("attack", "charged_attack") for frame in range(ATTACK_FRAMES))


def charged_geometry(hero):
    parts = geometry(hero)

    def part(x, y, z, w, h, d, surface=3, tilt=0, axis="z"):
        element = box(8+x, 8+y, 8+z, w, h, d, surface, (axis, tilt) if tilt else None)
        if surface == 3:
            element["_accent"] = True
        parts.append(element)

    def ring(radius, y, count=4, surface=3):
        for i in range(count):
            angle = math.tau*i/count
            part(math.cos(angle)*radius,y,math.sin(angle)*radius,1.15,2.5,1.15,surface)

    if hero in ("skeleton", "stray"):
        for sign in [-1,1]:
            part(4.6,sign*5.7,0,1.65,5.2,1.5,1,sign*-22.5)
            part(5.9,sign*7.9,0,1.1,2.8,1.1,3,sign*22.5)
        part(1.5,0,1.9,3.4,2.3,1.2,3)
    elif hero == "zombie":
        for x in [-2.35,0,2.35]:
            part(x,7.2,2.15,1.15,3.7,1.15,1,22.5,"x")
        part(3.6,-1.3,0,1.4,3.1,3.2,0)
        part(-3.6,-.8,0,1.4,2.4,3.2,0)
    elif hero == "creeper":
        for side in [-1,1]:
            part(side*4.8,5.4,0,2.1,3.8,2.1,1,-side*22.5)
            part(side*5.1,7.9,0,1.2,2.2,1.2,3)
        ring(2.3,9.5,3)
    elif hero == "ender_dragon":
        for side in [-1,1]:
            part(side*5.7,1.5,-1.2,6.2,1.1,3,0,side*22.5)
            part(side*7.2,3,-1.8,4.1,1.1,2.2,1,side*45)
            part(side*4.2,4.5,1.7,1.2,3.6,1.2,3,-side*22.5)
        part(0,2.1,3.8,3.7,1.2,1.1,3)
    elif hero == "wither":
        for side in [-1,1]:
            part(side*5.1,7.7,0,2.6,3,2.8,0)
            part(side*3.4,2.5,0,5.5,1.2,1.7,1,-side*22.5)
            part(side*3.7,4.1,0,4.8,1,1.5,1,-side*22.5)
        part(0,11.9,0,2.2,2.1,2.2,3)
    elif hero in ("guardian", "elder_guardian"):
        n = 4 if hero == "guardian" else 5
        for i in range(n):
            angle = math.tau*i/n
            part(math.cos(angle)*5.1,4.6,math.sin(angle)*5.1,1.45,4.3,1.45,1)
        ring(2.1,8.8,3)
        part(0,3.4,7.7 if hero == "guardian" else 4.1,2.3,2.3,1.6,3)
    elif hero == "warden":
        for side in [-1,1]:
            part(side*4.6,5,0,1.35,4.7,1.3,1,-side*22.5)
        for y,w in [(0,4),(1.5,5),(3,4)]:
            part(0,y,3.8,w,.65,.75,3)
    elif hero == "wither_skeleton":
        for side in (-1, 1):
            # This is the same orange material as the continuous base channel,
            # rather than the old shared theme's pink animated atlas quadrant.
            part(0, 11.3, side * 1.22, 1.37, 19.8, .19, 3)
            parts[-1].pop("_accent", None)
            for y in (3.0, 8.0, 13.0, 18.0):
                part(side * 2.42, y, 0, 1.33, 1.94, 2.24, 1)
            part(side * 4.0, .85, 0, 1.15, 2.8, 2.51, 3, -side * 22.5)
            parts[-1].pop("_accent", None)
    elif hero == "zombified_piglin":
        for y in [2.7,5.3,7.9]:
            part(-2.3,y,0,1.3,1.8,1.6,1,-22.5)
        for side in [-1,1]:
            part(side*4.1,.7,0,1.6,3.2,2,3,-side*22.5)
    elif hero == "drowned":
        for side in [-1,1]:
            part(side*3.8,8.3,0,1.4,4.1,1.35,3)
        ring(2.9,-.6,4,1)
    elif hero in ("spider", "cave_spider", "silverfish"):
        for side in [-1,1]:
            if hero == "cave_spider":
                part(side*3.8,1.1,-1.8,2.6,3.4,2.6,3)
                part(side*4.1,8.4,1.3,1.3,3.3,1.2,1,side*22.5)
            elif hero == "silverfish":
                part(side*3.8,1.3,-.2,2.7,3.1,3,0,-side*22.5)
                part(side*2.3,7.7,1.5,1.25,2.2,1.3,1)
            else:
                part(side*5.7,5.3,0,1.15,4,1.1,1,side*22.5)
                part(side*4.6,-.9,-1,1.15,5.4,.7,3,-side*22.5)
    elif hero == "bee":
        for side in [-1,1]:
            part(side*1.8,6.3,.3,1.35,2.8,1.1,1,-side*22.5)
            part(side*2.1,8.1,.3,1,1.7,1,3,-side*22.5)
        ring(3.3,-1,6,1)
    elif hero == "magma_cube":
        for side in [-1,1]:
            part(side*4.3,3,0,1.5,5,4,0)
            part(side*4.4,5.8,0,1.4,1.8,3.9,3)
        part(0,7.6,0,4.3,1.4,4.2,3)
    elif hero == "blaze":
        for i in range(4):
            angle = math.tau*i/4 + math.pi/4
            part(math.cos(angle)*5,10.7,math.sin(angle)*5,1.3,6.4,1.3,0)
        ring(3.7,15.3,4)
        part(0,16.4,0,2,4,2,3,22.5)
    elif hero == "piglin_brute":
        part(6.3,5,0,2.1,8.2,2.8,1,-22.5)
        part(-3.8,5.5,0,3.7,4.5,2.7,0,22.5)
        ring(2.4,-.8,4,3)
    elif hero == "phantom":
        for side in [-1,1]:
            part(side*7.8,5.4,0,4.4,1.5,2,0,side*45)
            part(side*9.3,7.6,0,1.1,3.2,1.1,1,-side*22.5)
    elif hero == "iron_golem":
        for x in [-3,0,3]:
            part(x,4.5,2.8,2.4,2.6,2.2,0)
            part(x,5.9,3,1.1,.75,1.1,3)
        part(0,-2.4,-3.2,6.8,2,1.7,1)
    elif hero == "panda":
        part(0,3.2,3.9,6.7,3.8,1.6,1)
        part(3.6,1.4,1.4,1.7,3.1,2.1,1,22.5)
        for x in [-2.1,0,2.1]:
            part(x,5.4,2.6,1.65,1.5,1.7,1)
    elif hero == "enderman":
        ring(3.3,7.6,4,3)
        for x in [-1.5,0,1.5]:
            part(x+.7,16.5,1.8,1.05,2.1,1,0,22.5,"x")
    elif hero == "piglin":
        for side in [-1,1]:
            part(side*4.5,2.7,3.4,8,1.5,1.7,1,side*-22.5,"y")
            part(side*4.4,2.6,.2,7.7,.6,.65,3,side*22.5,"y")
        part(0,3.6,-1.5,4.1,3.1,4.2,1)
    elif hero == "ghast":
        part(0,8.2,0,4.6,4.9,3.8,0)
        for side in [-1,1]:
            part(side*1.2,8.8,2.05,.6,.7,.35,2)
            part(side*1.2,7.4,2.06,.55,1.8,.4,3)
            part(side*3.9,2.3,0,1.3,6.6,1.2,1,-side*22.5)
    elif hero == "slime":
        part(0,5.6,1.4,6.9,3.4,5.8,1)
        for x,z in [(-3.7,2),(3.6,1.2),(-2.6,-1.4)]:
            part(x,3,z,2.1,2.3,2.1,3)
    else:
        raise ValueError(f"No empowered weapon designed for {hero}")
    return parts


# Rotations and translations are sampled at FRAME_FRACTIONS, not interpolated by a texture clock.
# The equipped item's first/third-person pose changes; no per-cuboid display entities are created.
MOTIONS = {
    "bow": [(0,0,0,0,0,0),(-8,-5,-8,.2,.3,-1.9),(-4,0,-4,0,0,-.1),(12,4,7,-.3,.1,1.2),(5,2,3,-.1,0,.45),(1,0,1,.02,.03,-.1)],
    "claw": [(2,0,8,.2,.1,0),(10,-8,24,1.4,.4,-1.8),(-8,10,-28,-1.3,-.3,1.8),(-2,4,-18,-.8,-.2,1),(2,2,-6,-.2,0,.3),(1,0,2,.05,.02,-.1)],
    "rake": [(0,-5,6,.2,.1,0),(8,-18,36,1.8,.6,-1.4),(-12,20,-34,-1.9,-.2,1.7),(-4,12,-20,-1.1,-.1,1),(1,4,-7,-.3,0,.3),(1,0,2,.05,.03,-.1)],
    "fist": [(2,0,3,0,0,0),(14,-3,10,.2,.2,-2.1),(-7,1,-5,-.2,-.15,2.8),(-3,0,-3,-.1,-.05,1.6),(1,0,-1,0,0,.5),(1,0,1,0,.03,-.1)],
    "ram": [(2,0,1,0,0,0),(18,-2,6,.1,.4,-1.6),(-16,2,-4,-.1,-.5,2.1),(-8,1,-2,0,-.2,1.2),(-2,0,0,0,0,.4),(1,0,1,0,.03,-.1)],
    "sword": [(0,0,6,.1,0,0),(-12,-8,53,1.1,1.3,-1.3),(16,8,-49,-1.3,-.6,1.5),(10,4,-31,-.7,-.5,.9),(3,1,-9,-.2,-.1,.3),(1,0,2,.03,.03,-.1)],
    "axe": [(0,0,4,.1,0,0),(-31,-5,42,.7,1.8,-1.4),(28,6,-31,-.8,-1,1.8),(15,3,-19,-.4,-.6,1.1),(5,1,-5,-.1,-.2,.35),(1,0,2,.02,.03,-.1)],
    "spear": [(0,0,2,0,0,0),(-5,-4,7,.2,.2,-2.2),(4,1,-3,-.1,-.1,3),(2,0,-2,0,0,1.8),(0,0,-1,0,0,.55),(1,0,1,0,.03,-.1)],
    "mandible": [(2,0,3,0,0,0),(-9,-6,9,.3,.3,-1.2),(10,4,-5,-.2,-.2,1.7),(4,2,-3,-.1,-.1,1),(1,0,-1,0,0,.3),(1,0,1,0,.03,-.1)],
    "sting": [(0,-2,3,0,0,0),(-8,-5,12,.3,.2,-1.8),(5,2,-6,-.2,-.1,2.8),(3,1,-3,-.1,0,1.6),(1,0,-1,0,0,.45),(1,0,1,0,.03,-.1)],
    "fire_staff": [(2,0,2,0,0,0),(-22,-6,10,.2,.7,-1.1),(17,3,-8,-.1,-.2,1.6),(9,2,-4,-.05,-.1,.9),(3,0,-1,0,0,.25),(1,0,1,0,.03,-.1)],
    "eye_staff": [(0,-3,2,0,0,0),(-9,-18,8,.2,.3,-1.2),(8,12,-5,-.15,-.1,1.5),(4,6,-3,-.1,0,.8),(1,2,-1,0,0,.25),(1,0,1,0,.03,-.1)],
    "skull_staff": [(1,-2,3,0,0,0),(-16,-12,15,.3,.6,-1.2),(14,8,-9,-.2,-.25,1.7),(8,4,-5,-.1,-.1,.95),(2,1,-2,0,0,.3),(1,0,1,0,.03,-.1)],
    "tear_staff": [(1,0,3,0,0,0),(-14,9,13,-.2,.65,-1.2),(16,-8,-9,.2,-.3,1.8),(8,-4,-5,.1,-.1,1),(2,-1,-2,0,0,.3),(1,0,1,0,.03,-.1)],
    "crossbow": [(0,0,1,0,0,0),(-4,-5,4,.1,.1,-.75),(10,3,-3,-.15,.2,1.1),(5,1,-2,-.05,.1,.6),(1,0,-1,0,0,.2),(1,0,1,0,.03,-.1)],
    "wing_blade": [(0,-4,5,.2,.1,0),(-9,-14,34,1.4,.7,-1.1),(11,17,-38,-1.7,-.35,1.3),(5,9,-23,-1,-.2,.8),(1,3,-7,-.3,0,.25),(1,0,2,.03,.03,-.1)],
    "long_arm": [(1,0,2,0,0,0),(9,-4,9,.2,.2,-1.5),(-4,2,-4,-.2,-.1,3.3),(-2,1,-2,-.1,0,1.8),(1,0,-1,0,0,.5),(1,0,1,0,.03,-.1)],
    "squash_fist": [(2,0,2,0,0,0),(16,-4,10,.2,.25,-1.7),(-9,2,-6,-.2,-.2,2.7),(-3,1,-3,-.1,-.05,1.5),(1,0,-1,0,0,.45),(1,0,1,0,.03,-.1)]
}
POWERED_MOTIONS = {"wing_claw": "rake", "chorus_staff": "skull_staff", "sonic_fist": "fist",
                   "venom_bite": "mandible", "heavy_fist": "fist", "panda_combo": "fist"}


def frame_number(phase):
    if phase in ("idle", "charged"):
        return None
    if phase in ("attack", "charged_attack"):
        return 2
    number = int(phase.rsplit("_",1)[1])
    if number not in range(ATTACK_FRAMES):
        raise ValueError(f"Unknown weapon frame {phase}")
    return number


def display_poses(profile, phase):
    frame = frame_number(phase)
    charged = phase.startswith("charged")
    family = profile["empoweredFamily"] if charged else profile["family"]
    motion = MOTIONS[POWERED_MOTIONS.get(family, family)]
    angles = motion[frame][:3] if frame is not None else (0,0,0)
    offset = motion[frame][3:] if frame is not None else (0,0,0)
    weight = 1.13 if charged and frame is not None else 1
    scale = [1,1,1]
    if family == "squash_fist" and frame is not None:
        squash = (1,.78,1.16,1.08,.97,1)[frame]
        scale = [1/math.sqrt(squash),squash,1/math.sqrt(squash)]
    if family == "long_arm" and charged and frame in (2,3):
        scale[1] = 1.1
    poses = {}
    for hand, sign in [("righthand",1), ("lefthand",-1)]:
        for view, base_scale, damping in [("firstperson",.78,1),("thirdperson",.73,.76)]:
            rotation = [4,-24*sign,-18*sign] if view == "firstperson" else [0,-12*sign,-10*sign]
            translation = [1*sign,2,-1] if view == "firstperson" else [0,3,1]
            poses[f"{view}_{hand}"] = {
                "rotation": [round(base + angles[i]*weight*damping*(sign if i > 0 else 1),3)
                             for i,base in enumerate(rotation)],
                "translation": [round(base + offset[i]*weight*damping*(sign if i == 0 else 1),3)
                                for i,base in enumerate(translation)],
                "scale": [round(base_scale*factor,4) for factor in scale]}
    poses["gui"] = {"rotation":[21,-35,-17], "scale":[.78]*3}
    poses["ground"] = {"rotation":[0,0,0], "translation":[0,2,0], "scale":[.45]*3}
    poses["fixed"] = {"rotation":[0,0,0], "scale":[.7]*3}
    return poses


def frame_geometry(hero, phase):
    charged = phase.startswith("charged")
    pieces = charged_geometry(hero) if charged else geometry(hero)
    frame = frame_number(phase)
    if frame is None:
        return pieces
    if hero in ("skeleton", "stray"):
        draw = (0,1.3,.1,0,0,0)[frame]
        for piece in pieces:
            low,high = piece["from"],piece["to"]
            if high[0]-low[0] < .6 and high[1]-low[1] > 8:
                for key in ("from","to"):
                    piece[key][2] -= draw
                if "rotation" in piece:
                    piece["rotation"]["origin"][2] -= draw
    elif hero in ("spider", "cave_spider", "silverfish"):
        spread = (.1,1.25,-.45,-.15,.1,0)[frame]
        for piece in pieces:
            low,high = piece["from"],piece["to"]
            centre = (low[0]+high[0])/2-8
            if abs(centre) > 1.3 and (low[1]+high[1])/2 > 10:
                delta = spread*(1 if centre > 0 else -1)
                for key in ("from","to"):
                    piece[key][0] += delta
                if "rotation" in piece:
                    piece["rotation"]["origin"][0] += delta
    elif hero == "blaze":
        angle = math.tau*frame/ATTACK_FRAMES*(2 if charged else 1)
        c,s = math.cos(angle),math.sin(angle)
        for piece in pieces:
            low,high = piece["from"],piece["to"]
            x,z = (low[0]+high[0])/2-8,(low[2]+high[2])/2-8
            if x*x+z*z > 3.2**2 and (low[1]+high[1])/2 > 14:
                delta = (c*x-s*z-x,s*x+c*z-z)
                for key in ("from","to"):
                    piece[key][0] += delta[0]
                    piece[key][2] += delta[1]
                if "rotation" in piece:
                    piece["rotation"]["origin"][0] += delta[0]
                    piece["rotation"]["origin"][2] += delta[1]
    return pieces


def material_geometry(pieces):
    result = copy.deepcopy(pieces)
    for element in result:
        accent = element.pop("_accent", False)
        for face in element["faces"].values():
            if accent:
                continue
            surface = SWATCHES.index(tuple(face["uv"]))
            face["texture"] = f"#surface_{surface}"
            face["uv"] = [0,0,16,16]
    return result


def weapon_selector(hero):
    variants = {state: {"type": "minecraft:model", "model": f"mobarena:item/weapon/{hero}/{state}"}
                for state in PHASES}
    return {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 1,
            "cases": [{"when": state, "model": variants[state]} for state in PHASES[1:]],
            "fallback": variants["idle"]}


def surface(colors, state):
    palette = [tuple(bytes.fromhex(color)) for color in colors]
    phase = frame_number(state) or 0
    out = []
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
            if state != "idle" and (x >= 16 or y < 16):
                band = (u - v // 2 - phase*2) % 16
                if "attack" in state:
                    mix = .9 if band < 4 else .16
                if "charged" in state:
                    mix = max(mix, (.32 + .52*(1+math.cos(band*math.pi/8))/2)
                              * (1 if x >= 16 else .55))
            glow = palette[5] if "charged" in state else (255, 248, 218)
            row.extend((*[round(a*(1-mix)+b*mix) for a,b in zip(base,glow)],255))
        out.append(row)
    return png(out)


def projectile_geometry(hero, charged=False):
    parts = []

    def part(x, y, z, w, h, d, surface=0, tilt=0, axis="z"):
        parts.append(box(8+x,8+y,8+z,w,h,d,surface,(axis,tilt) if tilt else None))

    if hero in ("skeleton", "stray", "piglin"):
        part(0,0,-.6,.9,.9,10,2)
        part(0,0,4.1,2.9,1.3,2.8,1,45,"y")
        part(0,0,5.5,.8,.8,1.9,0)
        part(0,0,-5.1,3.4,.7,3.2,1)
        part(0,0,-5.1,.7,3.4,3.2,1)
        if hero == "piglin":
            part(0,0,3.5,2.5,2.5,1.3,0)
        if charged:
            for side in [-1,1]:
                part(side*1.35,0,3.5,1,1.6,3.2,3)
                part(0,side*1.35,3.5,1.6,1,3.2,1)
    elif hero == "wither":
        part(0,.5,0,5.2,4.8,5,0)
        part(0,-2.1,.8,4.4,1.4,3.4,1)
        for side in [-1,1]:
            part(side*1.25,.9,2.61,1.1,.9,.4,3)
            if charged:
                part(side*3.6,-.1,-.3,2.3,2.6,2.5,0)
                part(side*3.6,.35,1.04,.8,.6,.3,3)
        if charged:
            part(0,3.1,-.2,1.5,2.2,1.6,1)
    elif hero in ("blaze", "ghast"):
        size = 4.5 if hero == "blaze" else 5.2
        part(0,0,0,size,size,size,3)
        part(0,0,0,size+1.1,size*.62,size*.66,0)
        part(0,0,0,size*.66,size+1.1,size*.62,1)
        for side in [-1,1]:
            part(side*2.1,.5,-1.7,1.4,2.8,1.5,1,-side*22.5)
            part(side*1.3,2.3,-1.2,1,2.5,1.1,3,side*22.5)
        if hero == "ghast":
            part(0,.2,2.25,4,3.5,1.1,0)
            for side in [-1,1]:
                part(side*.95,.7,2.86,.7,.7,.35,2)
                part(side*.95,-.45,2.86,.55,1.6,.35,3)
        if charged:
            for side in [-1,1]:
                part(side*3.1,1,-2.7,1.8,3.6,1.7,3,-side*22.5)
                part(side*1.7,-1.8,-3.1,1.5,2.5,1.5,1,side*22.5)
            part(0,1.1,-3.8,2.5,2.4,3.5,3)
    elif hero in ("guardian", "elder_guardian"):
        part(0,0,0,3.8,3.8,4.5,0,45,"z")
        part(0,0,2.8,1.7,1.7,3.4,3)
        part(0,0,-2.1,2.7,2.7,1.2,1,45,"z")
        for side in [-1,1]:
            part(side*2.4,0,-.1,1.1,1.7,3.4,1)
            part(0,side*2.4,-.1,1.7,1.1,3.4,1)
        if hero == "elder_guardian" or charged:
            for side in [-1,1]:
                part(side*1.7,side*1.7,-1,1.2,1.2,3,3)
        if charged:
            part(0,0,-3.6,3.1,3.1,1.6,3,45,"z")
    else:
        raise ValueError(f"No projectile designed for {hero}")
    return parts


def textures(profile, accent):
    materials = {f"surface_{i}": "mobarena:item/weapon_surface/"+name for i,name in enumerate(profile["textures"])}
    return materials | {"ink":"mobarena:"+accent,"particle":materials["surface_0"]}


def add_projectiles(entries, encode, prefix, profiles):
    for hero, profile in profiles.items():
        if profile["projectile"]["kind"] == "none":
            continue
        for state in ("normal", "charged"):
            path = f"item/basic_projectile/{hero}/{state}"
            accent = f"item/weapon/{hero}/{'charged' if state == 'charged' else 'idle'}"
            entries[prefix+"models/"+path+".json"] = encode({
                "ambientocclusion":False,
                "textures":textures(profile,accent),
                "display":{"ground":{"scale":[.52]*3},"fixed":{"scale":[.52]*3},
                           "gui":{"rotation":[25,-30,0],"scale":[.8]*3}},
                "elements":material_geometry(projectile_geometry(hero,state == "charged"))})
            entries[prefix+f"items/basic_projectile/{hero}/{state}.json"] = encode({
                "model":{"type":"minecraft:model","model":"mobarena:"+path}})


def add_weapons(entries, encode, core, roster):
    themes = json.loads((core / "cast-models.json").read_text(encoding="utf8"))
    manifest = animation_profiles()
    profiles = manifest["profiles"]
    if set(profiles) != set(themes):
        raise ValueError("Weapon art profile/catalog mismatch")
    native = json.loads((core.parents[3] / "art/weapon-vanilla-models-1.21.11.json").read_text(encoding="utf8"))
    # Item models must use a single atlas. Import only our weapon surfaces into
    # the item atlas under distinct sprite IDs, leaving vanilla block sprites alone.
    surfaces = sorted({name for profile in profiles.values() for name in profile["textures"]})
    entries["assets/minecraft/atlases/items.json"] = encode({"sources": [
        {"type": "minecraft:single", "resource": "minecraft:block/" + name,
         "sprite": "mobarena:item/weapon_surface/" + name} for name in surfaces
    ]})
    by_carrier = defaultdict(list)
    index = set()
    prefix = "assets/mobarena/"
    entries[prefix+"weapon_animations.json"] = encode(manifest)
    for hero, theme in themes.items():
        profile = profiles[hero]
        carrier = roster[hero].get("weapon", {}).get("model", FALLBACKS.get(hero, "iron_sword"))
        by_carrier[carrier].append({"when": f"mobarena:weapon/{hero}", "model": weapon_selector(hero)})
        index.add(f"{hero}/{carrier}")
        shape = f"item/weapon/{hero}/shape"
        entries[prefix+"models/"+shape+".json"] = encode({"ambientocclusion":False,
            "display":display_poses(profile,"idle"),"elements":material_geometry(geometry(hero))})
        entries[prefix+"models/"+shape.replace("/shape","/charged_shape")+".json"] = encode({
            "ambientocclusion":False,"display":display_poses(profile,"charged"),
            "elements":material_geometry(charged_geometry(hero))})
        for state in PHASES:
            tex = f"item/weapon/{hero}/{state}"
            parent = shape.replace("/shape","/charged_shape") if state.startswith("charged") else shape
            frame = frame_number(state)
            model = {"parent":"mobarena:"+parent,"display":display_poses(profile,state),
                     "textures":textures(profile,tex)}
            if hero in ("skeleton", "stray", "spider", "cave_spider", "silverfish", "blaze") and frame is not None:
                model["elements"] = material_geometry(frame_geometry(hero,state))
            entries[prefix+"models/"+tex+".json"] = encode(model)
            pngpath = prefix+"textures/"+tex+".png"
            entries[pngpath] = surface(theme["colors"], state)
    add_projectiles(entries,encode,prefix,profiles)
    for item, cases in by_carrier.items():
        path=f"assets/minecraft/items/{item}.json"
        # Cast objects may use the same vanilla item; retain their dispatch and vanilla fallback.
        original = json.loads(entries[path]) if path in entries else native.get(item, {
            "model":{"type":"minecraft:model","model":"minecraft:item/"+item}})
        original["model"] = {"type":"minecraft:select","property":"minecraft:custom_model_data",
                             "cases":cases,"fallback":original["model"]}
        entries[path] = encode(original)
    return index
