"""Generate high-clarity 64x64 anti-aliased overhead status badges for world-space combat clarity.

Outputs to textures/vfx/status_badge/*.png so every combat debuff/buff above HP bars is
instantly recognizable at a glance (no ambiguous dull monochrome arrows).
"""
import argparse, math
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src/main/resources/assets/mobarena/textures/vfx/status_badge"

def hex_rgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i+2], 16) for i in (0, 2, 4))

def rgba(h, a=255):
    r, g, b = hex_rgb(h) if isinstance(h, str) else h
    return (r, g, b, a)

def new_canvas():
    # Draw at 128x128 and downsample with Lanczos to 64x64 for crisp anti-aliased silhouettes.
    img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    return img, ImageDraw.Draw(img)

def bg(d, c_top, c_bot, border):
    d.rounded_rectangle((6, 6, 122, 122), radius=22, fill=rgba(c_bot, 235), outline=rgba(border, 255), width=6)
    d.rounded_rectangle((12, 12, 116, 66), radius=16, fill=rgba(c_top, 110))

def star_pts(cx, cy, r_out, r_in, n=5, rot=-90):
    pts = []
    for i in range(n * 2):
        ang = math.radians(rot + i * 180 / n)
        r = r_out if i % 2 == 0 else r_in
        pts.append((cx + math.cos(ang) * r, cy + math.sin(ang) * r))
    return pts

def draw_badge(key):
    img, d = new_canvas()
    if key == "slow":
        # Icy blue snowflake + downward frost chevrons (unmistakably "减速"!)
        bg(d, "#1d5b85", "#0c2238", "#58d4ff")
        # Crisp bright snowflake top-center
        cx, cy = 64, 48
        for a in range(0, 180, 60):
            rad = math.radians(a)
            dx, dy = math.cos(rad) * 26, math.sin(rad) * 26
            d.line((cx - dx, cy - dy, cx + dx, cy + dy), fill=rgba("#d6f8ff"), width=7)
        d.ellipse((cx-9, cy-9, cx+9, cy+9), fill=rgba("#78e6ff"), outline=rgba("#ffffff"), width=3)
        # Bold twin downward chevrons below
        for y0 in (72, 90):
            d.line((32, y0, 64, y0 + 20, 96, y0), fill=rgba("#52d8ff"), width=10, joint="curve")
            d.line((36, y0, 64, y0 + 17, 92, y0), fill=rgba("#eefcff"), width=4, joint="curve")
    elif key == "stun":
        # Bright golden spinning stun stars + orbit halo ("眩晕")
        bg(d, "#735412", "#291b06", "#ffd84d")
        d.arc((20, 34, 108, 94), 0, 360, fill=rgba("#ffae24", 210), width=6)
        d.polygon(star_pts(64, 52, 30, 13, 5), fill=rgba("#fff078"), outline=rgba("#ffffff"))
        d.polygon(star_pts(32, 84, 14, 6, 4, 0), fill=rgba("#ffd24c"))
        d.polygon(star_pts(96, 84, 14, 6, 4, 0), fill=rgba("#ffd24c"))
    elif key == "root":
        # Thorny emerald-amber root cage locking feet ("禁锢")
        bg(d, "#3a5c1a", "#17260b", "#8cf04e")
        # Boot silhouette locked by bright glowing vines
        d.polygon([(46, 30), (74, 30), (76, 72), (98, 78), (98, 96), (40, 96)], fill=rgba("#4b5848"), outline=rgba("#b4f88a"))
        for y in (48, 68, 86):
            d.line((24, y - 6, 64, y + 6, 104, y - 4), fill=rgba("#9cff54"), width=9, joint="curve")
            d.line((26, y - 6, 64, y + 5, 102, y - 4), fill=rgba("#eaffd4"), width=3, joint="curve")
    elif key == "tether":
        # Glowing amber-crimson chain links ("束缚/锁链")
        bg(d, "#6b281c", "#290d08", "#ff8c42")
        d.rounded_rectangle((22, 42, 68, 86), radius=18, outline=rgba("#ffb85c"), width=9)
        d.rounded_rectangle((60, 42, 106, 86), radius=18, outline=rgba("#ffe094"), width=9)
        d.line((46, 64, 82, 64), fill=rgba("#ffffff"), width=8)
    elif key == "grounded":
        # Wing with bold crimson prohibition slash ("缚地/禁止位移")
        bg(d, "#66202c", "#260a10", "#ff5c72")
        d.polygon([(26, 88), (44, 48), (96, 28), (82, 58), (62, 66), (80, 74), (48, 94)], fill=rgba("#cbd8e8"), outline=rgba("#ffffff"))
        d.line((24, 24, 104, 104), fill=rgba("#ff2e48"), width=13)
        d.line((24, 24, 104, 104), fill=rgba("#ffd6dc"), width=4)
    elif key == "silence":
        # Violet sound wave / speech bubble slashed out ("沉默")
        bg(d, "#4a247a", "#1c0b33", "#c878ff")
        d.ellipse((24, 28, 104, 92), fill=rgba("#8648d4"), outline=rgba("#e2b8ff"), width=5)
        d.polygon([(40, 86), (32, 106), (60, 90)], fill=rgba("#8648d4"))
        d.line((30, 30, 98, 98), fill=rgba("#ff3d68"), width=12)
        d.line((98, 30, 30, 98), fill=rgba("#ff3d68"), width=12)
        d.line((30, 30, 98, 98), fill=rgba("#ffd8e2"), width=4)
        d.line((98, 30, 30, 98), fill=rgba("#ffd8e2"), width=4)
    elif key == "fear":
        # Haunting glowing neon-violet screaming specter skull ("恐惧")
        bg(d, "#3f1c66", "#140824", "#d96bff")
        d.ellipse((28, 20, 100, 88), fill=rgba("#eed4ff"), outline=rgba("#b24eff"), width=5)
        d.rectangle((44, 78, 84, 104), fill=rgba("#eed4ff"))
        # Hollow frightened eyes + screaming mouth
        d.ellipse((40, 42, 58, 60), fill=rgba("#24083c"))
        d.ellipse((70, 42, 88, 60), fill=rgba("#24083c"))
        d.ellipse((46, 48, 53, 55), fill=rgba("#ff4cff"))
        d.ellipse((76, 48, 83, 55), fill=rgba("#ff4cff"))
        d.ellipse((52, 68, 76, 98), fill=rgba("#24083c"))
    elif key == "sleep":
        # Dreamy deep-indigo crescent moon + crisp glowing "Z z" ("催眠/入眠")
        bg(d, "#253478", "#0d1333", "#8cb8ff")
        d.ellipse((22, 26, 86, 90), fill=rgba("#ffd86b"))
        d.ellipse((40, 22, 96, 78), fill=rgba("#172052"))
        # Bold Z
        d.line((62, 48, 100, 48, 62, 88, 102, 88), fill=rgba("#b8e4ff"), width=10, joint="curve")
        d.line((64, 48, 98, 48, 64, 88, 100, 88), fill=rgba("#ffffff"), width=4, joint="curve")
        d.line((86, 22, 108, 22, 86, 40, 108, 40), fill=rgba("#98c8ff"), width=6, joint="curve")
    elif key in ("blind", "nightfall_nearsight_v23"):
        # Slashed glowing eye ("致盲 / 黑夜迷雾")
        bg(d, "#322254", "#110b22", "#9e7aff")
        d.polygon([(18, 64), (44, 38), (84, 38), (110, 64), (84, 90), (44, 90)], fill=rgba("#d6d0ff"), outline=rgba("#8c6eff"))
        d.ellipse((48, 48, 80, 80), fill=rgba("#4b2085"))
        d.ellipse((58, 58, 70, 70), fill=rgba("#ff4c70"))
        d.line((24, 100, 104, 24), fill=rgba("#ff3858"), width=12)
        d.line((24, 100, 104, 24), fill=rgba("#ffe0e6"), width=4)
    elif key == "taunt":
        # Blazing crimson-orange furious crossed blades / anger mark ("嘲讽")
        bg(d, "#782414", "#2e0a05", "#ff6832")
        d.line((26, 28, 100, 100), fill=rgba("#ffe082"), width=12)
        d.line((100, 28, 26, 100), fill=rgba("#ffe082"), width=12)
        d.line((26, 28, 100, 100), fill=rgba("#ffffff"), width=4)
        d.line((100, 28, 26, 100), fill=rgba("#ffffff"), width=4)
        d.ellipse((48, 48, 80, 80), fill=rgba("#ff381c"), outline=rgba("#fff0a8"), width=5)
    elif key == "charm":
        # Radiant pink-magenta heart ("魅惑")
        bg(d, "#7a1d52", "#2e081f", "#ff66be")
        d.ellipse((24, 28, 66, 70), fill=rgba("#ff5eb8"))
        d.ellipse((62, 28, 104, 70), fill=rgba("#ff5eb8"))
        d.polygon([(26, 56), (102, 56), (64, 104)], fill=rgba("#ff5eb8"))
        d.ellipse((34, 38, 48, 52), fill=rgba("#ffd6ee"))
    elif key == "airborne":
        # Vivid sky-cyan twin upward launch arrows ("击飞")
        bg(d, "#1c5a7a", "#0a2233", "#68e8ff")
        d.polygon([(64, 18), (100, 56), (78, 56), (78, 106), (50, 106), (50, 56), (28, 56)],
                  fill=rgba("#70f0ff"), outline=rgba("#ffffff"))
    elif key == "disarm":
        # Broken sword with slash ("缴械")
        bg(d, "#663a18", "#261408", "#ff9e44")
        d.line((28, 98, 58, 68), fill=rgba("#d8e4f0"), width=12)
        d.line((72, 54, 100, 26), fill=rgba("#d8e4f0"), width=12)
        d.line((34, 74, 56, 96), fill=rgba("#ffb84d"), width=8)
        d.line((44, 38, 88, 82), fill=rgba("#ff3848"), width=10)
    elif key == "suppression":
        # Heavy crimson lock chain ("压制")
        bg(d, "#781428", "#2b050d", "#ff3b5c")
        d.arc((36, 20, 92, 76), 180, 360, fill=rgba("#ffd2d8"), width=10)
        d.rounded_rectangle((28, 52, 100, 104), radius=12, fill=rgba("#ff3b5c"), outline=rgba("#ffe0e6"), width=5)
        d.ellipse((55, 68, 73, 86), fill=rgba("#2b050d"))
    elif key == "poison":
        # Vivid neon-green toxic venom droplet + bubbles ("中毒")
        bg(d, "#1b6628", "#08260e", "#52ff68")
        d.polygon([(64, 18), (94, 62), (96, 82), (82, 102), (46, 102), (32, 82), (34, 62)],
                  fill=rgba("#48f058"), outline=rgba("#d8ffcf"))
        d.ellipse((46, 66, 60, 80), fill=rgba("#d8ffcf"))
        d.ellipse((68, 76, 78, 86), fill=rgba("#b4ff9c"))
    elif key == "ignite":
        # Blazing fiery flame ("引燃")
        bg(d, "#803010", "#300e04", "#ff8428")
        d.polygon([(64, 16), (92, 52), (98, 80), (80, 106), (48, 106), (30, 80), (36, 54), (48, 66)],
                  fill=rgba("#ff6418"), outline=rgba("#ffd458"))
        d.polygon([(64, 46), (80, 78), (64, 100), (48, 78)], fill=rgba("#fff28c"))
    elif key == "wither":
        # Dark wither skull with eerie violet eyes ("凋零")
        bg(d, "#3a2554", "#120a1f", "#9e6cff")
        d.rounded_rectangle((28, 24, 100, 84), radius=16, fill=rgba("#3b3446"), outline=rgba("#c8a8ff"), width=5)
        d.rectangle((42, 76, 86, 102), fill=rgba("#3b3446"), outline=rgba("#c8a8ff"), width=4)
        d.rectangle((38, 46, 56, 62), fill=rgba("#d69eff"))
        d.rectangle((72, 46, 90, 62), fill=rgba("#d69eff"))
        d.line((54, 84, 54, 100), fill=rgba("#120a1f"), width=4)
        d.line((64, 84, 64, 100), fill=rgba("#120a1f"), width=4)
        d.line((74, 84, 74, 100), fill=rgba("#120a1f"), width=4)
    elif key == "armor_break":
        # Cracked bright-orange armor shield ("破甲")
        bg(d, "#6e3b14", "#291406", "#ffa438")
        d.polygon([(26, 28), (60, 20), (54, 60), (62, 74), (56, 106), (30, 82)], fill=rgba("#ffb84d"), outline=rgba("#fff0c4"))
        d.polygon([(102, 28), (68, 20), (74, 60), (66, 74), (72, 106), (98, 82)], fill=rgba("#e08828"), outline=rgba("#fff0c4"))
    elif key == "mr_break":
        # Shattered violet arcane crystal ("破魔")
        bg(d, "#482475", "#190a2e", "#b87aff")
        d.polygon([(60, 18), (24, 64), (56, 108), (58, 66)], fill=rgba("#cc96ff"), outline=rgba("#ffffff"))
        d.polygon([(70, 18), (104, 64), (72, 108), (70, 66)], fill=rgba("#9252e0"), outline=rgba("#ffffff"))
    elif key == "grievous":
        # Split bleeding heart ("重伤/减疗")
        bg(d, "#6e1624", "#29060c", "#ff445c")
        d.ellipse((24, 30, 64, 70), fill=rgba("#ff3850"))
        d.ellipse((64, 30, 104, 70), fill=rgba("#cc2038"))
        d.polygon([(26, 56), (102, 56), (64, 104)], fill=rgba("#e62842"))
        d.line((64, 24, 54, 56, 72, 72, 60, 106), fill=rgba("#1c0408"), width=8)
    elif key in ("exposed", "mark", "phantom_blood_mark_v23", "zombified_piglin_grudge", "piglin_wanted_060"):
        # High-contrast crimson/gold target crosshairs ("易伤/猎印/通缉")
        c_hi = "#ffbe3b" if "piglin" in key else ("#7c98ff" if "phantom" in key else "#ff4c5e")
        c_bg = "#593b0e" if "piglin" in key else ("#202c66" if "phantom" in key else "#661822")
        bg(d, c_bg, "#1a0a10", c_hi)
        d.ellipse((28, 28, 100, 100), outline=rgba(c_hi), width=8)
        d.ellipse((52, 52, 76, 76), fill=rgba("#ffffff"))
        for x0, y0, x1, y1 in [(64, 14, 64, 42), (64, 86, 64, 114), (14, 64, 42, 64), (86, 64, 114, 64)]:
            d.line((x0, y0, x1, y1), fill=rgba("#ffffff"), width=7)
    elif key == "weaken":
        # Downward dull-violet broken attack arrow ("虚弱")
        bg(d, "#4a2c54", "#1a0e20", "#cc82e8")
        d.polygon([(50, 22), (78, 22), (78, 70), (100, 70), (64, 108), (28, 70), (50, 70)],
                  fill=rgba("#d692f0"), outline=rgba("#ffffff"))
    elif key in ("haste", "attack_haste"):
        # Bright golden-cyan wind sprint / attack boost ("加速/攻速")
        col = "#4cf6ff" if key == "haste" else "#ffd84c"
        bg(d, "#1a5466" if key == "haste" else "#6b4e12", "#0a2029", col)
        d.polygon([(26, 86), (48, 36), (102, 26), (82, 58), (98, 66), (54, 96)], fill=rgba(col), outline=rgba("#ffffff"))
    elif key in ("cc_immune", "invulnerable"):
        # Radiant golden unstoppable shield-crown ("免疫控制/无敌")
        bg(d, "#785a14", "#2b1f05", "#ffe066")
        d.polygon([(26, 30), (64, 18), (102, 30), (96, 82), (64, 108), (32, 82)],
                  fill=rgba("#ffd84d"), outline=rgba("#ffffff"))
        d.polygon(star_pts(64, 60, 22, 10, 5), fill=rgba("#ffffff"))
    elif key == "silverfish_resource_drain_v8":
        # Teal-slate mana drain vortex ("蚀灵枯竭")
        bg(d, "#1c4a5c", "#0a1f28", "#62d8ff")
        d.ellipse((28, 28, 100, 100), outline=rgba("#70e4ff"), width=8)
        d.polygon([(64, 98), (44, 62), (84, 62)], fill=rgba("#b8f4ff"))
        d.rectangle((56, 30, 72, 66), fill=rgba("#b8f4ff"))
    else:
        bg(d, "#3a4c66", "#161d29", "#d8e6f8")
        d.polygon(star_pts(64, 64, 34, 16, 4, 0), fill=rgba("#f4f8ff"))

    return img.resize((64, 64), Image.Resampling.LANCZOS)

BADGES = [
    "slow", "stun", "root", "tether", "grounded", "silence", "fear", "sleep",
    "blind", "nightfall_nearsight_v23", "taunt", "charm", "airborne", "disarm",
    "suppression", "poison", "ignite", "wither", "armor_break", "mr_break",
    "grievous", "exposed", "mark", "phantom_blood_mark_v23",
    "zombified_piglin_grudge", "piglin_wanted_060", "weaken", "haste",
    "attack_haste", "cc_immune", "invulnerable", "silverfish_resource_drain_v8",
]

if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--write", action="store_true")
    args = p.parse_args()
    OUT.mkdir(parents=True, exist_ok=True)
    for k in BADGES:
        im = draw_badge(k)
        im.save(OUT / f"{k}.png")
    print(f"Generated {len(BADGES)} crisp 64x64 overhead status badges in {OUT}")
