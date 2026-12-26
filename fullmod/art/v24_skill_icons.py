"""Paint bespoke 256px HUD skill icons for the 0.24.0 redesigned hero skills.

  py -3.11 -B art/v24_skill_icons.py --out ../target/v24-icons --preview ../target/v24-icons.png
  py -3.11 -B art/v24_skill_icons.py --write
  py -3.11 -B art/v24_skill_icons.py --check

Preserves v14 cut-corner frames for v14 heroes and classic set-in metal rail
frames for pre-v14 heroes so each hero's 6-slot hotbar stays visually cohesive.
"""
import argparse
from io import BytesIO
import json
from math import cos, radians, sin
from pathlib import Path

from PIL import Image, ImageDraw

from v14_icons import (
    ASSETS, GOLD, HEROES, INK, MINT, OUT, RED, WHITE,
    Panel, axis, overview_font, polar, rgb, tint, xy,
)
from v19_skill_icons import Spell

# Pre-v14 heroes use set-in square metal bezels matching their original hotbar rows.
CLASSIC_PALETTES = {
    'drowned': '36e6d8 ff5068 4a8d96 5cb2b0',
    'guardian': '42f0c8 ff9352 57a89c 79c4b7',
    'blaze': 'ff9428 ffe45c c95724 e59b43',
    'ghast': 'b2ecff ff6b84 d2dfe8 9ab7c9',
    'bee': 'ffd43b ff4760 d68d28 e7b94c',
    'iron_golem': 'ffcf54 7ce8ff b8c4cc d5b878',
    'cave_spider': 'b55cff 5ef272 6f5899 9a7cc4',
    'silverfish': '88d6ff c88cff 8d99a6 9bb4c4',
    'spider_jockey': 'd492ff 7af5c4 8e7ba3 b39cd0',
    'skeleton_horse_rider': '70f0ff b796ff 97b4c2 96c8d8',
    'elder_guardian': '74e8ff ffd270 9db8c7 9fc4d4',
    'mutant_zombie': '96c854 ff6248 5a6e42 829960',
    'piglin_brute': 'ffb838 ff5232 9c6b36 c4944e',
    'magma_cube': 'ff7a22 ffe45c 6e3222 a85234',
    'zombie': '76e058 d4ff78 4a6b48 6e926a',
    'wither_skeleton': 'ff7832 c494ff 524a5e 7a7088',
    'wither': '5ce0ff b870ff 382c4a 6a528a',
    'phantom': '6894ff b8dcff 3a4b78 586fa3',
}

# Skills whose 0.23.0/0.24.0 mechanics changed dramatically and warrant new HUD silhouettes.
REWORKS = {
    'drowned': ('tines', 'riptide', 'shore', 'surge'),
    'shulker': ('passive', 'q', 'w', 'e', 'r'),
    'guardian': ('flick', 'scale', 'prism'),
    'blaze': ('cage', 'updraft', 'stoke', 'furnace'),
    'ghast': ('feint', 'updraft', 'salvo'),
    'bee': ('nectar', 'dust', 'wingbeat', 'sting'),
    'witch': ('q', 'w', 'e', 'r'),
    'evoker': ('q', 'w', 'e'),
    'vex': ('w', 'e', 'r'),
    'husk': ('w', 'e', 'r'),
    'giant': ('q', 'w', 'e', 'r'),
    'iron_golem': ('poppy', 'repair', 'watch'),
    'zombie_villager': ('w', 'r'),
    'cave_spider': ('pinch', 'burrow', 'sac', 'mine'),
    'silverfish': ('hide', 'gnaw', 'fault'),
    'spider_jockey': ('shaft', 'shove'),
    'zombie_nautilus': ('passive', 'w', 'e', 'r'),
    'breeze': ('q', 'w'),
    'zoglin': ('q', 'w', 'e', 'r'),
    'zombie_horse': ('q', 'w', 'e', 'r'),
    'skeleton_horse_rider': ('edge', 'scabbard', 'sidestep'),
    'elder_guardian': ('warding_tide',),
    'mutant_zombie': ('rend', 'carrion'),
    'vindicator': ('e', 'r'),
    'piglin_brute': ('axe', 'fervor'),
    'magma_cube': ('spring', 'caldera'),
    'zombie': ('rend',),
    'wither_skeleton': ('sidestep',),
    'wither': ('skull', 'brand', 'ward', 'storm'),
    'phantom': ('climb', 'bank', 'flyby'),
}


class V24Icon(Spell):
    def frame(self):
        if self.hero not in CLASSIC_PALETTES:
            Panel.frame(self)
            return
        metal = self.f
        edge = self.a
        for t in range(21):
            col = (.02, .03, .04, .06, .1, .14, .21, .15, .08, .05,
                   .63, 1.0, .61, .48, .53, .52, .43, .35, .13, .03, .04)[t]
            self.draw.rectangle(xy((t, t, 127.5 - t, 127.5 - t)), outline=tint(metal, col), width=2)
        for _ in range(260):
            x, y = self.rng.randrange(20, 109), self.rng.randrange(12, 18)
            c = tint(metal, self.rng.uniform(.28, .8))
            x, y = self.rng.choice(((x, y), (x, 127 - y), (y, x), (127 - y, x)))
            self.draw.rectangle(xy((x, y, x + .75, y + .75)), c)
        for x in (14, 113.5):
            for y in (14, 113.5):
                for r, c in ((9, INK), (8, tint(metal, .8)), (7, tint(metal, .22)),
                             (6, tint(metal, .6)), (4.5, INK), (3.3, edge), (2, tint(edge, 1.55))):
                    self.draw.rectangle(xy((x - r, y - r, x + r, y + r)), c)
                self.line([(x - 3, y + 2), (x - 3, y - 3), (x + 2, y - 3)], WHITE, .7)

    def hex_poly(self, x, y, r, deg=0):
        return [polar(x, y, r, deg + i * 60) for i in range(6)]

    def cube(self, x, y, r, c, top_c=None):
        top_c = top_c or tint(c, 1.35)
        top = [(x, y - r), (x + r * .88, y - r * .46), (x, y + r * .04), (x - r * .88, y - r * .46)]
        left = [(x - r * .88, y - r * .46), (x, y + r * .04), (x, y + r), (x - r * .88, y + r * .48)]
        right = [(x + r * .88, y - r * .46), (x + r * .88, y + r * .48), (x, y + r), (x, y + r * .04)]
        self.plate(left, tint(c, .68), (.5, .8, .4, .6), 1.2)
        self.plate(right, tint(c, .45), (.4, .65, .3, .55), 1.2)
        self.plate(top, top_c, (1.1, .95, 1.35, 1.2), 1.2)
        self.line([(x, y + r * .04), (x, y + r)], INK, 1.6)

    def bell(self, x, y, r, c):
        self.glow(x, y, r * 1.6, c)
        self.outlined([(x, y - r * 1.15), (x, y - r * .72)], self.f, 4)
        self.plate([
            (x - r * .36, y - r * .72), (x + r * .36, y - r * .72),
            (x + r * .58, y - r * .1), (x + r * .92, y + r * .55),
            (x - r * .92, y + r * .55), (x - r * .58, y - r * .1),
        ], c, (.9, 1.3, .55, .4, .75, 1.1), 1.5)
        self.oval(x, y + r * .56, r * .9, r * .22, tint(c, .32), tint(c, 1.3), 1.5)
        self.orb(x, y + r * .68, r * .24, self.b)
        self.gleam(x - r * .22, y - r * .25, r * .34, WHITE)

    def anchor(self, x, y, r, c):
        self.ring(x, y - r * .86, r * .22, r * .22, self.f, 2.5)
        self.outlined([(x, y - r * .66), (x, y + r * .75)], c, r * .24)
        self.outlined([(x - r * .52, y - r * .36), (x + r * .52, y - r * .36)], self.f, r * .18)
        self.slash((x - r * .85, y + r * .16), (x - r * .46, y + r * .92), (x, y + r * .78), r * .24, c)
        self.slash((x + r * .85, y + r * .16), (x + r * .46, y + r * .92), (x, y + r * .78), r * .24, c)
        for s in (-1, 1):
            self.spike((x + s * r * .76, y + r * .24), (x + s * r * .96, y - r * .04), r * .2, self.b)
        self.gleam(x, y + r * .76, r * .3, self.a)

    def drowned(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'tines':
            # Pyke-inspired charged bone harpoon skewer with taut chain
            self.glow(64, 64, 46, a)
            self.beam((22, 102), (96, 30), a, 12)
            for i in range(5):
                p = axis((20, 104), (96, 30), 10 + i * 11, 0)
                self.oval(p[0], p[1], 5.5, 3.2, tint(m, .45), a, 1.4)
            self.outlined([(40, 86), (92, 34)], m, 6)
            self.spike((78, 48), (108, 18), 14, a)
            for side in (-1, 1):
                self.spike(axis((92, 34), (40, 86), 14, side * 5),
                           axis((92, 34), (40, 86), 27, side * 19), 7, b)
            self.gleam(98, 28, 13, WHITE)
        elif s == 'riptide':
            # Abyssal shark-fin stealth dive rippling across dark water
            self.ring(64, 82, 46, 15, a, 3)
            self.ring(64, 86, 31, 10, b, 2)
            self.slash((18, 86), (62, 66), (108, 82), 11, a)
            self.plate([(42, 82), (55, 36), (72, 26), (70, 56), (92, 80)],
                       m, (1.25, .8, .5, .4, .9), 1.6)
            self.slash((54, 40), (70, 26), (72, 58), 5.5, a)
            self.eye(74, 62, 11, b)
            self.gleam(70, 29, 9, WHITE)
        elif s == 'shore':
            # Phantom undertow dash leaving a spectral decoy wake
            self.glow(36, 78, 30, b)
            self.glow(92, 46, 34, a)
            self.slash((26, 86), (60, 52), (98, 42), 14, a)
            self.slash((30, 96), (68, 68), (102, 54), 7, b)
            self.spirit(38, 76, 17, tint(a, .75))
            self.arrow(102, 36, -34, 42, a, False)
            self.gleam(94, 40, 12, WHITE)
        else:  # surge
            # Death from Below: blazing crimson-aqua X-cross execute over abyssal water
            self.ring(64, 84, 44, 15, a, 3)
            self.burst(64, 64, b, 26, 56)
            self.beam((24, 26), (104, 102), b, 13)
            self.beam((104, 26), (24, 102), b, 13)
            self.slash((22, 24), (62, 66), (106, 104), 11, a)
            self.slash((106, 24), (66, 66), (22, 104), 11, a)
            self.jewel(64, 64, 13, b, 1.15)
            self.gleam(64, 64, 16, WHITE)

    def shulker(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'passive':
            # Floating Orianna Shell Core orbited by twin rune rings
            self.glow(64, 64, 44, a)
            self.arc(64, 64, 44, 18, -35, 200, 5.5, b, -24)
            self.arc(64, 64, 44, 18, 145, 380, 5.5, a, 24)
            self.cube(64, 64, 23, m, a)
            self.jewel(64, 64, 9, b)
            self.gleam(64, 54, 11, WHITE)
        elif s == 'q':
            # Command: Attack — sweeping trajectory hurling the Shell Core forward
            self.slash((22, 96), (52, 46), (92, 38), 11, a)
            self.slash((26, 102), (62, 58), (94, 44), 5, b)
            self.cube(88, 42, 19, m, a)
            self.burst(88, 42, b, 14, 34)
            self.gleam(88, 38, 12, WHITE)
        elif s == 'w':
            # Command: Dissonance — levitation pulse ring + upward wind chevrons
            self.ring(64, 78, 44, 16, a, 3)
            self.ring(64, 78, 28, 10, b, 2)
            self.cube(64, 78, 15, m, a)
            for y in (52, 36):
                self.slash((36, y + 12), (64, y - 6), (92, y + 12), 7, b if y == 36 else a)
            self.gleam(64, 34, 11, WHITE)
        elif s == 'e':
            # Command: Protect & Spatial Blink — shield prism linked to teleport cube
            self.beam((36, 86), (92, 42), a, 7)
            self.shield(40, 80, 22, m)
            self.cube(88, 44, 17, a, b)
            self.arc(88, 44, 26, 26, 20, 260, 4.5, b, -20)
            self.gleam(88, 40, 10, WHITE)
        else:  # r
            # Command: Shockwave — imploding purple-gold gravity singularity
            self.glow(64, 64, 52, a)
            self.spiral(64, 64, 45, a, 2.2, .9)
            for deg in range(0, 360, 60):
                p1 = polar(64, 64, 48, deg)
                p2 = polar(64, 64, 22, deg + 18)
                self.slash(p1, polar(64, 64, 36, deg + 10), p2, 6, b)
            self.cube(64, 64, 15, m, b)
            self.gleam(64, 64, 16, WHITE)

    def guardian(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'flick':
            # Refracting emerald prism splitting a laser into twin rays
            self.beam((18, 66), (58, 64), a, 8)
            self.beam((64, 64), (108, 34), b, 7)
            self.beam((64, 64), (108, 94), a, 7)
            self.jewel(60, 64, 23, a, 1.32)
            self.jewel(60, 64, 11, b, 1.32)
            self.gleam(60, 64, 12, WHITE)
        elif s == 'scale':
            # Viktor-style diagonal plasma vector slice scorching a ground line
            self.burst(64, 64, b, 20, 48)
            self.beam((20, 98), (106, 28), a, 13)
            self.slash((18, 96), (64, 62), (108, 28), 9, b)
            for t in (.22, .5, .78):
                px = 22 + (104 - 22) * t
                py = 96 + (30 - 96) * t
                self.spike((px, py), (px - 10, py - 24), 7, b)
            self.gleam(104, 30, 14, WHITE)
        else:  # prism
            # Vel'Koz wide prismatic fusion disintegration beam
            self.glow(30, 88, 32, a)
            self.beam((26, 92), (108, 26), a, 22)
            self.beam((26, 92), (108, 26), b, 11)
            for offset in (-12, 12):
                p1 = axis((26, 92), (108, 26), 14, offset)
                p2 = axis((26, 92), (108, 26), 94, offset * 1.4)
                self.line([p1, p2], WHITE, 2)
            self.eye(34, 84, 21, a)
            self.gleam(104, 30, 15, WHITE)

    def blaze(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'cage':
            # Ring of orbiting blazing golden rods around an overheated core
            self.glow(64, 64, 46, a)
            self.ring(64, 64, 38, 22, a, 3)
            for deg in (0, 60, 120, 180, 240, 300):
                cx, cy = polar(64, 64, 36, deg)
                self.plate([(cx - 4, cy - 13), (cx + 4, cy - 13), (cx + 4, cy + 13), (cx - 4, cy + 13)],
                           b if deg % 120 == 0 else a, (1.4, .9, .5, 1.1), 1.2)
            self.orb(64, 64, 14, b)
            self.gleam(64, 64, 12, WHITE)
        elif s == 'updraft':
            # Staked flame tripwire fence burning between two obsidian-gold stakes
            self.beam((28, 72), (100, 56), a, 12)
            self.beam((28, 52), (100, 38), b, 8)
            for x, y in ((28, 86), (100, 72)):
                self.plate([(x - 6, y - 42), (x + 6, y - 42), (x + 8, y + 10), (x - 8, y + 10)],
                           m, (1.2, .7, .4, .9), 1.4)
                self.orb(x, y - 44, 8, b)
            self.gleam(64, 54, 13, WHITE)
        elif s == 'stoke':
            # Ember siphon pulling flame arcs inward into an overheated blaze core
            self.spiral(64, 64, 44, a, 2.0, .88)
            for deg in (30, 150, 270):
                p1 = polar(64, 64, 47, deg)
                p2 = polar(64, 64, 16, deg + 25)
                self.slash(p1, polar(64, 64, 34, deg + 12), p2, 8, b)
            self.orb(64, 64, 17, b)
            self.gleam(64, 64, 13, WHITE)
        else:  # furnace
            # Molten inferno carpet erupting with flame geysers
            self.quake(64, 84, a)
            for x, h in ((34, 44), (52, 60), (74, 58), (94, 42)):
                self.slash((x, 90), (x - 10, 90 - h * .55), (x + 4, 90 - h), 11, a)
                self.slash((x, 90), (x + 4, 90 - h * .4), (x + 2, 90 - h * .75), 5, b)
            self.ring(64, 90, 44, 13, b, 2.5)
            self.gleam(64, 44, 14, WHITE)

    def ghast(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'feint':
            # Spectral resonance bell tolling ghost shockwaves
            for r in (44, 34):
                self.arc(64, 72, r, r * .46, -15, 195, 5, a)
            self.bell(64, 60, 28, m)
            self.gleam(64, 80, 12, b)
        elif s == 'updraft':
            # Tear-mist cone spray + backward floating recoil trail
            self.polygon([(36, 76), (104, 32), (104, 88)], tint(a, .42), a, 2)
            self.slash((38, 76), (72, 54), (102, 42), 10, a)
            self.slash((38, 76), (72, 68), (102, 78), 7, b)
            self.arrow(24, 92, 145, 36, a, False)
            self.gleam(68, 56, 12, WHITE)
        else:  # salvo
            # Xerath arcane artillery targeting reticle + descending plasma mortar
            self.ring(64, 76, 42, 22, b, 3)
            self.ring(64, 76, 22, 11, a, 2)
            for deg in (0, 90, 180, 270):
                self.outlined([polar(64, 76, 28, deg), polar(64, 76, 48, deg)], b, 3.5)
            self.beam((64, 18), (64, 74), a, 12)
            self.orb(64, 50, 14, b)
            self.gleam(64, 76, 15, WHITE)

    def bee(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'nectar':
            # 6-petal golden wildflower collecting amber nectar
            self.glow(64, 64, 44, a)
            for deg in range(0, 360, 60):
                px, py = polar(64, 64, 24, deg)
                self.oval(px, py, 14, 14, tint(a, 1.1), INK, 1.6)
                self.oval(px, py, 9, 9, tint(b if deg % 120 == 0 else a, 1.35))
            self.orb(64, 64, 15, b)
            self.gleam(64, 64, 11, WHITE)
        elif s == 'dust':
            # Bard cosmic binding beam linking twin targets with amber tether
            self.beam((24, 88), (104, 40), a, 11)
            self.arc(64, 64, 34, 14, 0, 360, 4.5, b, -31)
            self.orb(32, 83, 14, a)
            self.orb(96, 45, 14, b)
            self.gleam(64, 64, 13, WHITE)
        elif s == 'wingbeat':
            # Stationary golden Caretaker honey hive shrine
            self.ring(64, 92, 42, 13, a, 2.5)
            self.plate(self.hex_poly(64, 62, 30, 30), a, (1.3, 1.0, .6, .45, .8, 1.1), 1.8)
            for dx, dy in ((-11, -6), (11, -6), (0, 12)):
                self.polygon(self.hex_poly(64 + dx, 62 + dy, 9, 30), tint(m, .45), b, 1.4)
            self.droplet(64, 86, 10, a)
            self.gleam(64, 42, 11, WHITE)
        else:  # sting
            # Renata wide crimson-gold Hostile Takeover berserk pollen wave
            self.burst(64, 64, b, 30, 56)
            for y, col in ((40, b), (64, a), (88, b)):
                self.slash((18, y + 10), (64, y - 16), (110, y + 10), 12, col)
            for x, y in ((34, 48), (64, 36), (94, 48), (48, 82), (82, 82)):
                self.orb(x, y, 6, b)
            self.gleam(64, 62, 15, WHITE)

    def witch(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'q':
            # Toxic Acid Flask splashing venom
            self.ring(64, 92, 40, 12, a, 2.5)
            self.vial(64, 60, 29, a, -18)
            self.droplet(92, 82, 10, a)
            self.droplet(36, 86, 8, a)
        elif s == 'w':
            # Glacier Frost Flask shattering ice crystals
            frost = rgb('6be8ff')
            self.shard_field(64, 64, frost, 12)
            self.vial(64, 62, 28, frost, 18)
            self.jewel(92, 44, 11, frost)
            self.gleam(64, 52, 11, WHITE)
        elif s == 'e':
            # Crimson Blood-Rose Flask with thorns
            rose = rgb('ff4286')
            self.arc(64, 66, 40, 22, -30, 210, 6, rose, -18)
            self.vial(64, 62, 28, rose, -12)
            self.heal(92, 44, 11, rose)
        else:  # r
            # Bubbling obsidian cauldron erupting tri-color alchemy vapor
            self.glow(64, 42, 42, a)
            self.glow(52, 40, 28, b)
            for x, y, r, c in ((46, 38, 10, a), (64, 30, 13, b), (82, 40, 9, rgb('6be8ff'))):
                self.orb(x, y, r, c)
            self.oval(64, 74, 34, 28, tint(m, .25), tint(m, 1.2), 2.4)
            self.oval(64, 58, 30, 11, a, self.f, 2)
            self.arc(64, 58, 26, 8, 10, 175, 4, b)
            self.gleam(64, 56, 12, WHITE)

    def evoker(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'q':
            # Summoned amethyst-emerald sand/blade soldier holding halberd
            self.ring(64, 94, 38, 12, a, 2.5)
            self.plate([(48, 46), (64, 28), (80, 46), (76, 88), (52, 88)],
                       m, (1.1, 1.35, .6, .4, .85), 1.6)
            self.longblade(84, 74, -68, 52, a)
            self.jewel(64, 52, 9, b)
            self.gleam(64, 42, 10, WHITE)
        elif s == 'w':
            # Soldier dash command spearhead + speed trail
            self.beam((22, 88), (100, 38), a, 12)
            self.slash((20, 74), (62, 54), (104, 42), 11, b)
            self.arrow(102, 36, -33, 52, a, False)
            self.gleam(94, 42, 13, WHITE)
        else:  # e
            # Converging iron crocodile fang jaws clamping inward
            self.glow(64, 64, 42, a)
            for side in (-1, 1):
                for dy in (-22, 0, 22):
                    self.fang(64 + side * 30, 64 + dy, 22, 90 * side, m if dy == 0 else a)
            self.slash((64, 22), (56, 64), (64, 106), 7, b)
            self.gleam(64, 64, 14, WHITE)

    def vex(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'w':
            # Kayn Shadow Step: spectral ribbon phasing straight through a stone wall
            self.plate([(52, 22), (76, 22), (76, 106), (52, 106)], m, (.6, .9, .35, .5), 1.6)
            self.slash((18, 86), (64, 54), (110, 40), 13, a)
            self.slash((22, 94), (68, 66), (110, 50), 6, b)
            self.gleam(64, 58, 14, WHITE)
        elif s == 'e':
            # Inverted phantom sword perch radiating threat ring
            self.ring(64, 90, 42, 13, b, 2.5)
            self.longblade(64, 30, 90, 62, a)
            self.arc(64, 56, 36, 16, 15, 170, 5, b)
            self.gleam(64, 88, 12, WHITE)
        else:  # r
            # Kayn Umbral Trespass: glowing scythe mark hovering above target
            self.glow(64, 64, 46, b)
            self.ring(64, 72, 36, 20, b, 3)
            self.slash((28, 36), (66, 22), (98, 66), 14, b)
            self.slash((36, 38), (68, 28), (92, 62), 6, a)
            self.outlined([(46, 98), (74, 32)], m, 6)
            self.eye(64, 74, 16, b)
            self.gleam(74, 36, 12, WHITE)

    def husk(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'w':
            # Swirling golden quicksand vortex pulling victims downward
            self.spiral(64, 68, 46, a, 2.5, .62)
            self.ring(64, 70, 42, 18, b, 2.5)
            self.arrow(64, 82, 90, 34, b, False)
            self.gleam(64, 72, 12, WHITE)
        elif s == 'e':
            # Desert sand pool erupting grasping sand spikes
            self.ring(64, 84, 44, 15, a, 3)
            for x, h in ((36, 34), (56, 52), (76, 48), (94, 30)):
                self.spike((x, 86), (x + (x - 64) * .12, 86 - h), 10, a if x < 70 else b)
            self.gleam(64, 62, 11, WHITE)
        else:  # r
            # Towering desert sandstorm cyclone
            self.burst(64, 56, a, 28, 56)
            for i, (rx, y) in enumerate(((46, 34), (36, 52), (26, 70), (16, 88))):
                self.arc(64, y, rx, rx * .34, -20, 210, 7 - i * .8, b if i % 2 else a)
            self.gleam(64, 44, 14, WHITE)

    def giant(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'q':
            # Jagged granite ridge wall rising across the lane
            self.quake(64, 90, a)
            for x, w, h in ((32, 15, 42), (56, 18, 60), (80, 17, 52), (100, 13, 36)):
                self.plate([(x - w, 92), (x - w * .6, 92 - h), (x + w * .3, 92 - h * .9), (x + w, 92)],
                           m, (1.2, .85, .5, .4), 1.5)
            self.gleam(58, 38, 12, b)
        elif s == 'w':
            # Braum Unbreakable: towering obsidian-iron fortress shield deflecting sparks
            self.glow(64, 64, 44, a)
            self.shield(64, 64, 37, m)
            self.slash((20, 44), (42, 64), (20, 84), 6, b)
            self.slash((108, 44), (86, 64), (108, 84), 6, b)
            self.gleam(64, 64, 13, WHITE)
        elif s == 'e':
            # Titan Clap: twin stone fists slamming inward with seismic shockwave
            self.burst(64, 64, b, 24, 52)
            self.fist(38, 66, 22, m)
            self.fist(90, 66, 22, m)
            self.beam((64, 24), (64, 104), a, 10)
            self.gleam(64, 64, 16, WHITE)
        else:  # r
            # Mountain Quake: 3 concentric seismic shock rings shattering walls
            self.quake(64, 82, a)
            for r, col in ((46, a), (32, b), (18, WHITE)):
                self.ring(64, 80, r, r * .42, col, 3)
            self.fist(64, 48, 22, m)
            self.gleam(64, 78, 15, WHITE)

    def iron_golem(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'poppy':
            # Poppy Steadfast Presence: golden anti-dash dome barrier
            self.glow(64, 64, 46, a)
            self.ring(64, 64, 42, 42, a, 3.5)
            self.shield(64, 64, 24, m)
            self.arc(64, 64, 42, 42, 200, 340, 7, b)
            self.gleam(64, 30, 12, WHITE)
        elif s == 'repair':
            # Heavy Iron Shoulder Charge slamming forward
            self.beam((22, 86), (98, 44), a, 16)
            self.shield(78, 56, 26, m)
            self.slash((20, 74), (60, 56), (104, 42), 10, a)
            self.slash((26, 94), (66, 76), (102, 62), 6, b)
            self.gleam(94, 46, 14, WHITE)
        else:  # watch
            # Galio Hero's Entrance: skyward golden landing beacon + impact crater
            self.quake(64, 88, a)
            self.beam((64, 18), (64, 86), a, 18)
            self.beam((64, 18), (64, 86), b, 7)
            self.ring(64, 88, 44, 15, a, 3)
            self.wing(64, 52, -1, a, .75)
            self.wing(64, 52, 1, a, .75)
            self.gleam(64, 84, 15, WHITE)

    def zombie_villager(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'w':
            # Renata Bailout golden-apple life halo + emerald revive cross
            self.glow(64, 64, 48, b)
            self.ring(64, 64, 40, 40, b, 3.5)
            self.arc(64, 64, 38, 16, -25, 205, 6, a, -20)
            self.heal(64, 64, 24, a)
            self.gleam(64, 42, 12, WHITE)
        else:  # r
            # Village warning bell tolling golden shockwaves
            for r in (46, 35):
                self.ring(64, 72, r, r * .48, a, 2.5)
            self.bell(64, 60, 29, b)
            self.gleam(64, 82, 13, WHITE)

    def cave_spider(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'pinch':
            # Cassiopeia Twin Fang striking side-by-side
            self.glow(64, 64, 42, b)
            self.fang(44, 64, 34, -18, b)
            self.fang(84, 64, 34, 18, a)
            self.droplet(48, 92, 9, b)
            self.droplet(80, 92, 9, b)
        elif s == 'burrow':
            # Cassiopeia Miasma bubbling toxic purple-green acid pool
            self.ring(64, 82, 45, 17, a, 3)
            self.ring(64, 82, 30, 11, b, 2.5)
            for x, y, r, c in ((42, 74, 9, b), (64, 66, 13, a), (86, 76, 8, b), (56, 46, 7, b)):
                self.orb(x, y, r, c)
            self.gleam(64, 66, 12, WHITE)
        elif s == 'sac':
            # Camille wall-to-wall glowing silk tripwire grapple
            self.plate([(18, 24), (32, 24), (32, 104), (18, 104)], m, (.9, .6, .4, .7), 1.4)
            self.plate([(96, 24), (110, 24), (110, 104), (96, 104)], m, (.6, .9, .4, .7), 1.4)
            self.beam((30, 44), (98, 84), a, 8)
            self.beam((30, 84), (98, 44), b, 6)
            self.jewel(64, 64, 11, b)
            self.gleam(64, 64, 13, WHITE)
        else:  # mine
            # Cassiopeia Petrifying Gaze cone + fierce serpent eye
            self.polygon([(64, 56), (18, 102), (110, 102)], tint(a, .45), b, 2)
            self.burst(64, 72, b, 22, 48, 90, 90)
            self.eye(64, 48, 30, b)
            self.gleam(64, 48, 12, WHITE)

    def silverfish(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'hide':
            # Rek'Sai subterranean tremor-sense sonar rings
            for r in (44, 31, 18):
                self.ring(64, 68, r, r * .55, a if r != 31 else b, 2.8)
            self.orb(64, 68, 9, b)
            self.gleam(64, 68, 11, WHITE)
        elif s == 'gnaw':
            # Unburrow erupting stone spikes + upward knockup arc
            self.quake(64, 86, a)
            self.spike((64, 92), (64, 24), 16, m)
            self.spike((44, 92), (32, 46), 11, a)
            self.spike((84, 92), (96, 46), 11, a)
            self.arc(64, 46, 36, 18, 195, 345, 6, b)
            self.gleam(64, 30, 12, WHITE)
        else:  # fault
            # Glowing void fissure canyon splitting the ground
            self.glow(64, 64, 48, b)
            self.beam((26, 102), (102, 26), b, 18)
            self.beam((26, 102), (102, 26), a, 8)
            self.line([(26, 102), (52, 74), (60, 68), (76, 52), (102, 26)], INK, 6)
            self.line([(26, 102), (52, 74), (60, 68), (76, 52), (102, 26)], WHITE, 2.2)
            self.gleam(64, 64, 15, WHITE)

    def spider_jockey(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'shaft':
            # Akshan Heroic Swing: curved taut grapple arc firing an arrow mid-swing
            self.outlined([(64, 22), (88, 72)], WHITE, 3)
            self.jewel(64, 24, 8, b)
            self.arc(64, 38, 42, 42, 25, 160, 9, a)
            self.arrow(98, 46, -24, 48, b, True)
            self.gleam(64, 24, 11, WHITE)
        else:  # shove
            # Wall-perched sniper crosshair perched on a rampart ledge
            self.plate([(22, 84), (106, 84), (106, 104), (22, 104)], m, (.9, .6, .4, .7), 1.5)
            self.ring(64, 52, 28, 28, b, 3)
            for deg in (0, 90, 180, 270):
                self.outlined([polar(64, 52, 16, deg), polar(64, 52, 34, deg)], a, 3)
            self.orb(64, 52, 7, b)
            self.gleam(64, 52, 11, WHITE)

    def zombie_nautilus(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'passive':
            # Heavy abyssal ship anchor with glowing barnacle core
            self.glow(64, 64, 44, a)
            self.anchor(64, 64, 36, m)
        elif s == 'w':
            # Rammus Powerball: tucked spinning spiked shell rolling forward
            self.glow(64, 64, 46, a)
            self.arc(64, 64, 44, 44, -20, 240, 8, a)
            self.arc(64, 64, 34, 34, 140, 390, 6, b)
            self.spiral(64, 64, 28, m, 2.2, 1.0)
            for deg in range(0, 360, 45):
                self.spike(polar(64, 64, 26, deg), polar(64, 64, 40, deg + 12), 6, b)
            self.gleam(64, 64, 12, WHITE)
        elif s == 'e':
            # Riptide: 3 expanding concentric abyssal water rings
            self.glow(64, 72, 46, a)
            for r, col in ((46, a), (32, b), (18, a)):
                self.ring(64, 72, r, r * .48, col, 3.4)
            for x in (34, 64, 94):
                self.droplet(x, 42 + abs(x - 64) * .3, 9, b if x == 64 else a)
            self.gleam(64, 72, 12, WHITE)
        else:  # r
            # Depth Charge: chained anchor slamming down to erupt abyssal geysers
            self.quake(64, 88, a)
            self.ring(64, 88, 44, 14, b, 3)
            self.anchor(64, 54, 28, a)
            self.gleam(64, 86, 14, WHITE)

    def breeze(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'q':
            # Tristana Rocket Jump: high parabolic gale leap arc + upward wind burst
            self.burst(34, 92, a, 18, 36)
            self.slash((26, 94), (56, 22), (102, 54), 13, a)
            self.slash((32, 96), (62, 34), (98, 58), 6, b)
            self.arrow(102, 54, 26, 36, b, False)
            self.gleam(60, 32, 12, WHITE)
        else:  # w
            # Yasuo Wind Wall: tall swirling cyan gale curtain deflecting projectiles
            self.glow(64, 64, 48, a)
            for i in range(4):
                x = 46 + i * 12
                self.slash((x, 104), (x - 10, 64), (x + 6, 24), 8, a if i % 2 == 0 else WHITE)
            self.arrow(32, 54, 8, 28, b, False)
            self.slash((42, 42), (32, 56), (44, 74), 6, b)
            self.gleam(64, 62, 14, WHITE)

    def zoglin(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'q':
            # Bone Pounce: ferocious leaping jaw bite + fracture burst
            self.slash((22, 92), (56, 36), (92, 54), 12, b)
            self.fang(46, 56, 26, 20, a)
            self.fang(82, 56, 26, -20, b)
            self.ring(84, 82, 24, 10, b, 2.8)
            self.gleam(82, 62, 12, WHITE)
        elif s == 'w':
            # Briar Blood Frenzy: fierce crimson slash marks + berserk fangs
            self.glow(64, 64, 46, b)
            self.rip(-32, b, 3)
            self.fang(42, 86, 22, -26, a)
            self.fang(86, 86, 22, 26, a)
            self.gleam(64, 64, 13, WHITE)
        elif s == 'e':
            # Briar Chilling Scream: four-hoof braced knockback soundwave arcs
            self.glow(40, 64, 34, a)
            for r in (22, 34, 46):
                self.arc(38, 64, r, r * .92, -62, 62, 7, b if r == 46 else a)
            self.hoof(36, 70, 20, m, -15)
            self.gleam(48, 64, 12, WHITE)
        else:  # r
            # Tryndamere Undying Rage: crimson aura ring + blazing berserk eyes
            self.burst(64, 64, b, 30, 56)
            self.ring(64, 64, 42, 42, b, 4)
            self.eye(45, 58, 17, b)
            self.eye(83, 58, 17, b)
            self.arc(64, 80, 32, 16, 15, 165, 6, a)
            self.gleam(64, 42, 14, WHITE)

    def zombie_horse(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'q':
            # Thresh spectral lasso chain + curved hook
            self.glow(84, 44, 34, a)
            self.slash((20, 96), (54, 72), (82, 46), 7, m)
            self.arc(82, 46, 22, 22, -135, 95, 9, a)
            self.spike((96, 30), (108, 22), 9, b)
            self.gleam(88, 38, 12, WHITE)
        elif s == 'w':
            # Thresh Dark Passage ghostly soul lantern
            self.glow(64, 66, 46, a)
            self.ring(64, 92, 40, 12, a, 2.5)
            self.ring(64, 30, 10, 10, self.f, 2.5)
            self.plate([(46, 42), (82, 42), (86, 84), (42, 84)], m, (.6, 1.1, .45, .75), 1.6)
            self.orb(64, 64, 16, a)
            self.gleam(64, 62, 12, WHITE)
        elif s == 'e':
            # Bridle Charge: armored spectral charge parting enemies left and right
            self.beam((22, 88), (104, 40), a, 14)
            self.slash((54, 64), (72, 34), (96, 24), 8, b)
            self.slash((54, 64), (82, 80), (102, 96), 8, b)
            self.hoof(44, 74, 19, m, -30)
            self.gleam(94, 44, 13, WHITE)
        else:  # r
            # Kled Chaaaaaaaarge!! spectral cavalry highway chevrons
            self.beam((20, 94), (104, 34), a, 16)
            for i in range(3):
                cx, cy = 36 + i * 24, 82 - i * 17
                self.slash((cx - 14, cy - 12), (cx + 12, cy - 8), (cx + 6, cy + 16), 8, b if i == 2 else a)
            self.hoof(34, 84, 17, m, -36)
            self.gleam(98, 38, 14, WHITE)

    def skeleton_horse_rider(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'edge':
            # Hecarim Rampage: 360-degree spinning spectral halberd whirlwind
            self.glow(64, 64, 46, a)
            self.arc(64, 64, 42, 24, -15, 295, 10, a, -18)
            self.arc(64, 64, 34, 20, 165, 455, 6, b, -18)
            self.axe(64, 60, 26, a, -32)
            self.gleam(86, 46, 12, WHITE)
        elif s == 'scabbard':
            # Hecarim Spirit of Dread / Lightning Cavalry aura ring
            self.glow(64, 64, 46, a)
            self.ring(64, 74, 44, 18, a, 3)
            self.ring(64, 74, 30, 12, b, 2)
            for x in (34, 64, 94):
                self.lightning(x, 22, x, 74, a if x == 64 else b, 6 if x == 64 else 4)
            self.gleam(64, 72, 13, WHITE)
        else:  # sidestep
            # Hecarim Devastating Charge: ramping warhorse velocity streaks + knockback hoof impact
            self.glow(64, 64, 46, a)
            self.slash((18, 86), (58, 56), (106, 38), 14, a)
            self.slash((22, 98), (64, 72), (104, 58), 8, b)
            self.hoof(84, 54, 23, m, -26)
            self.burst(92, 48, b, 16, 34)
            self.gleam(90, 48, 14, WHITE)

    def elder_guardian(self):
        # Warding Tide: geodesic bullet-time stasis dome with luminous clock hands
        a, b, m = self.a, self.b, self.m
        self.glow(64, 64, 48, a)
        self.ring(64, 64, 42, 42, a, 3.5)
        self.arc(64, 64, 42, 20, 0, 360, 4, m, 0)
        self.arc(64, 64, 20, 42, 0, 360, 4, m, 0)
        self.outlined([(64, 64), (64, 34)], b, 4.5)
        self.outlined([(64, 64), (88, 72)], b, 4.0)
        self.orb(64, 64, 9, b)
        self.gleam(64, 64, 12, WHITE)

    def mutant_zombie(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'rend':
            # Live Throw: decayed claw grabbing an enemy and hurling them on a parabolic smash arc
            self.slash((30, 82), (56, 24), (96, 74), 12, b)
            self.slash((34, 86), (60, 34), (92, 76), 5, a)
            self.fist(34, 82, 21, m)
            self.ring(92, 82, 22, 9, b, 3)
            self.orb(92, 74, 11, b)
            self.gleam(92, 74, 13, WHITE)
        else:  # carrion
            # Sion Unstoppable Rush: blazing crimson-olive juggernaut charge corridor + horned impact
            self.glow(64, 64, 48, b)
            self.beam((18, 96), (104, 32), b, 18)
            self.beam((18, 96), (104, 32), a, 8)
            for i in range(3):
                cx, cy = 36 + i * 24, 82 - i * 18
                self.slash((cx - 14, cy - 12), (cx + 12, cy - 8), (cx + 8, cy + 16), 9, b if i == 2 else a)
            self.burst(98, 36, b, 18, 38)
            self.gleam(96, 38, 15, WHITE)

    def vindicator(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'e':
            # Darius Apprehend: sweeping crescent hook-axe pulling enemies inward
            self.glow(64, 64, 44, b)
            self.arc(64, 64, 42, 34, -55, 85, 11, a)
            self.arc(64, 64, 32, 26, -45, 75, 6, b)
            self.axe(62, 64, 28, m, 24)
            self.arrow(42, 68, 180, 34, b, False)
            self.gleam(82, 44, 12, WHITE)
        else:  # r
            # Darius Noxian Guillotine: towering descending crimson executioner axe + true-dmg shatter
            self.burst(64, 78, b, 28, 54)
            self.beam((64, 18), (64, 96), b, 14)
            self.axe(64, 54, 36, b, -45)
            self.ring(64, 86, 40, 13, a, 3)
            self.gleam(64, 74, 16, WHITE)

    def piglin_brute(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'axe':
            # Shield-Shatter Golden Cleave: golden battleaxe splitting a cracked shield in half
            self.shield(58, 68, 28, m)
            self.line([(46, 44), (62, 66), (52, 74), (70, 96)], INK, 7)
            self.line([(46, 44), (62, 66), (52, 74), (70, 96)], WHITE, 2.5)
            self.slash((22, 34), (64, 62), (106, 90), 13, a)
            self.axe(80, 52, 28, a, 32)
            self.gleam(64, 64, 15, WHITE)
        else:  # fervor
            # Olaf Ragnarok: blazing golden-crimson unstoppable war roar shattering shackles
            self.burst(64, 64, b, 30, 56)
            self.ring(64, 64, 42, 42, a, 4)
            self.slash((24, 42), (46, 64), (24, 86), 9, b)
            self.slash((104, 42), (82, 64), (104, 86), 9, b)
            self.jewel(64, 64, 16, a, 1.25)
            self.gleam(64, 52, 16, WHITE)

    def magma_cube(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'spring':
            # Zac Elastic Slingshot: blazing magma meteor arc vaulting over terrain
            self.burst(30, 90, a, 16, 32)
            self.slash((26, 90), (62, 20), (100, 68), 14, a)
            self.slash((32, 92), (66, 32), (96, 70), 6, b)
            self.cube(96, 70, 17, m, a)
            self.ring(96, 86, 22, 8, b, 2.5)
            self.gleam(96, 66, 13, WHITE)
        else:  # caldera
            # Zac Let's Bounce: triple bouncing molten magma shockwaves
            self.quake(64, 88, a)
            self.slash((24, 80), (42, 34), (64, 78), 10, a)
            self.slash((64, 78), (84, 30), (104, 78), 10, b)
            self.ring(64, 86, 44, 14, b, 3)
            self.cube(64, 56, 16, m, b)
            self.gleam(64, 52, 14, WHITE)

    def zombie(self):
        # Yorick Dark Procession: circular necrotic ring of bone hands trapping foes
        a, b, m = self.a, self.b, self.m
        self.glow(64, 72, 44, a)
        self.ring(64, 80, 42, 17, a, 3.2)
        for deg in (20, 75, 130, 200, 260, 320):
            px, py = polar(64, 78, 36, deg)
            self.spike((px, py), (px, py - 26), 9, m if deg % 2 == 0 else a)
        self.orb(64, 78, 10, b)
        self.gleam(64, 56, 12, WHITE)

    def wither_skeleton(self):
        # Fiora Riposte: parrying obsidian sword deflecting impact & firing ember beam
        a, b, m = self.a, self.b, self.m
        self.glow(64, 64, 46, a)
        self.shield(42, 68, 25, m)
        self.beam((44, 66), (108, 42), a, 13)
        self.beam((44, 66), (108, 42), b, 6)
        self.longblade(46, 86, -42, 54, a)
        self.gleam(98, 46, 14, WHITE)

    def wither(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'skull':
            # High-explosive electric-blue Wither Skull shattering a crystalline barrier
            self.glow(68, 60, 48, a)
            self.beam((18, 92), (82, 46), a, 16)
            self.beam((18, 92), (82, 46), WHITE, 6)
            self.plate([(86, 24), (104, 24), (104, 102), (86, 102)], m, (.5, .8, .3, .5), 1.4)
            self.plate([(48, 36), (84, 36), (88, 68), (78, 86), (54, 86), (44, 68)], a, (.7, 1.0, .4, .6), 1.5)
            self.orb(57, 57, 6, WHITE)
            self.orb(75, 57, 6, WHITE)
            self.gleam(86, 48, 16, WHITE)
        elif s == 'brand':
            # Collapsing abyssal Soul Eye pulling wisps inward and extracting soul shards
            self.glow(64, 64, 48, b)
            self.ring(64, 64, 44, 28, b, 3.6)
            self.ring(64, 64, 28, 16, a, 2.6)
            self.plate([(24, 64), (48, 42), (80, 42), (104, 64), (80, 86), (48, 86)], m, (.6, .9, .3, .5), 1.5)
            self.orb(64, 64, 15, b)
            self.orb(64, 64, 7, WHITE)
            for deg in (30, 150, 210, 330):
                px, py = polar(64, 64, 44, deg)
                self.spike((px, py), (64, 64), 6, a)
        elif s == 'ward':
            # Orbiting Bone Rib-Cage Armor Shield deflecting arrows with violet fire
            self.glow(64, 64, 46, b)
            self.shield(64, 66, 36, m)
            self.ring(64, 64, 44, 22, a, 3.0)
            for dy in (-14, 0, 14):
                self.slash((36, 64 + dy), (64, 56 + dy), (92, 64 + dy), 7, WHITE)
            self.gleam(64, 44, 12, a)
        else:
            # Soul Eclipse & Black Sun Supernova: pitch-black solar eclipse ringed by blazing violet corona
            self.glow(64, 64, 52, b)
            for deg in range(0, 360, 45):
                px, py = polar(64, 64, 48, deg)
                self.spike((64, 64), (px, py), 9, b if deg % 90 == 0 else a)
            self.ring(64, 64, 34, 34, a, 4.2)
            self.orb(64, 64, 24, INK)
            self.ring(64, 64, 25, 25, WHITE, 2.8)
            self.gleam(82, 46, 13, WHITE)

    def phantom(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'bank':
            # Nightmare Star-Mist: dreamy crescent moon + glowing indigo sleep mist & stars
            self.glow(64, 64, 48, a)
            self.ring(64, 84, 40, 14, a, 3.2)
            self.orb(54, 52, 24, b)
            self.orb(64, 44, 20, m)
            self.gleam(88, 38, 12, WHITE)
            self.gleam(36, 78, 9, a)
            self.gleam(86, 72, 10, b)
        elif s == 'flyby':
            # 2-Stage Nocturne Nightfall Raid: pitch-dark eclipse veil split by a piercing wing-blade streak
            self.glow(64, 64, 50, a)
            self.orb(64, 52, 28, INK)
            self.ring(64, 52, 29, 29, a, 3.5)
            self.slash((18, 96), (64, 62), (110, 28), 16, a)
            self.slash((24, 98), (68, 66), (108, 34), 7, WHITE)
            self.wing(90, 42, 1, b, .72)
            self.gleam(98, 34, 15, WHITE)
        else:
            # Dusk Glide: spectral wing-slash gliding cleanly across a wall
            self.plate([(54, 26), (72, 26), (72, 102), (54, 102)], m, (.6, .9, .4, .6), 1.4)
            self.slash((18, 86), (62, 52), (108, 36), 14, a)
            self.slash((22, 94), (66, 64), (106, 48), 7, b)
            self.wing(86, 44, 1, a, .75)
            self.gleam(94, 40, 14, WHITE)

    def render(self):
        getattr(self, self.hero)()
        return self.finish()


def build():
    data = ASSETS.parents[1] / 'data/mobarena/mobarena'
    HEROES.update(CLASSIC_PALETTES)
    rows, output = [], {}
    for hero, skill_ids in REWORKS.items():
        prof = json.loads((data / f'professions/{hero}.json').read_text(encoding='utf-8'))
        skills = prof['skills']
        cells = []
        for skill_id in skill_ids:
            if skill_id not in skills:
                raise ValueError(f'Unknown skill {hero}/{skill_id} not in profession JSON')
            image = V24Icon(hero, skill_id).render()
            output[f'textures/item/skill/{hero}/{skill_id}.png'] = image
            cells.append((skills[skill_id]['name'], image))
        rows.append((prof['name'], cells))
    return rows, output


def preview(rows, path):
    cols = max(len(cells) for _, cells in rows)
    w = 130 + cols * 168
    h = 40 + len(rows) * 184
    sheet = Image.new('RGB', (w, h), rgb('091421'))
    draw = ImageDraw.Draw(sheet)
    for j, (hero_name, cells) in enumerate(rows):
        top = 24 + j * 184
        draw.text((64, top + 76), hero_name, GOLD, overview_font(17, True), anchor='mm')
        for i, (skill_name, image) in enumerate(cells):
            x = 210 + i * 168
            sheet.paste(image.resize((148, 148), Image.Resampling.LANCZOS), (x - 74, top))
            draw.text((x, top + 162), skill_name, WHITE, overview_font(14), anchor='mm')
    path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(path)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    dest = parser.add_mutually_exclusive_group(required=True)
    dest.add_argument('--out', type=Path, help='isolated assets root')
    dest.add_argument('--write', action='store_true')
    dest.add_argument('--check', action='store_true')
    parser.add_argument('--preview', type=Path)
    args = parser.parse_args()
    rows, output = build()
    root = args.out or ASSETS
    updated = 0
    for relative, image in output.items():
        path = root / relative
        buf = BytesIO()
        image.save(buf, format='PNG')
        content = buf.getvalue()
        if path.is_file() and path.read_bytes() == content:
            continue
        if args.check:
            raise ValueError(f'Missing or outdated v24 skill icon: {relative}')
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(content)
        updated += 1
    if args.preview:
        preview(rows, args.preview)
    print(f'{len(rows)} heroes, {len(output)} v24 skill icons ({updated} written)')


if __name__ == '__main__':
    main()
