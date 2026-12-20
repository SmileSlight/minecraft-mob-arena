"""Repaint the v19 reworked skills with v14's flat, 256px HUD art pipeline.

Run the last step after v14_icons or the older contact-sheet importers:
  py -B art/v19_skill_icons.py --out ../target/icon-check --preview ../target/icons.png
  py -B art/v19_skill_icons.py --write
The output directory is relative to the invocation; all images are deterministic.
"""

import argparse
from pathlib import Path

from PIL import Image

from v14_icons import HEROES, INK, WHITE, OUT, Panel, polar, rgb, tint, xy

# The original landscape kits have square bezel studs, the newer ones use
# v14's cut corners. Keep the same metals, emissions and borders in each row.
PALETTES = {
    'ender_dragon': 'bd39ff f663ff 71538a 735889',
    'creeper': 'adff33 ff7a1a d23212 a1a45a',
    'charged_creeper': '28c6ff 89ffff 696cea 6b91ae',
    'stray': '50cfff 9effff 4795d9 71b4e2',
}
REWORKS = {
    'ender_dragon': ('seam', 'cloud', 'perch_cataclysm'),
    'creeper': ('spark', 'overload'),
    'charged_creeper': ('spark', 'overload'),
    'stray': ('snowshoe', 'thaw'),
    'illusioner': ('q', 'e', 'r'),
    'bogged': ('q', 'e', 'r'),
    'parched': ('passive', 'w', 'e', 'r'),
}


class Spell(Panel):
    def frame(self):
        if self.hero not in PALETTES:
            super().frame()
            return
        # Thin, set-in metal rails with a dark margin on all four sides.
        metal = self.f
        edge = self.a if self.hero != 'stray' else WHITE
        for t in range(21):
            col = (.02, .03, .04, .06, .1, .14, .21, .15, .08, .05,
                   .63, 1.0, .61, .48, .53, .52, .43, .35, .13, .03, .04)[t]
            self.draw.rectangle(xy((t, t, 127.5-t, 127.5-t)), outline=tint(metal, col), width=2)
        for i in range(300):
            x, y = self.rng.randrange(20, 109), self.rng.randrange(12, 18)
            c = tint(metal, self.rng.uniform(.28, .8))
            x, y = self.rng.choice(((x, y), (x, 127-y), (y, x), (127-y, x)))
            self.draw.rectangle(xy((x, y, x+.75, y+.75)), c)
        for x in (14, 113.5):
            for y in (14, 113.5):
                for r, c in ((9, INK), (8, tint(metal, .8)), (7, tint(metal, .22)),
                             (6, tint(metal, .6)), (4.5, INK), (3.3, edge), (2, tint(edge, 1.55))):
                    self.draw.rectangle(xy((x-r, y-r, x+r, y+r)), c)
                self.line([(x-3, y+2), (x-3, y-3), (x+2, y-3)], WHITE, .7)

    def tower(self, x, y):
        a, b, m = self.a, self.b, self.m
        self.glow(x, y-18, 37, a)
        self.glow(x, y+18, 30, tint(a, .67))
        self.polygon([(x-10, y), (x+10, y), (x+12, y+35), (x, y+40), (x-12, y+35)], INK, tint(a, .9), 1)
        for i in range(4):
            v, w = y+8*i, 8+i*.55
            for s in (-1, 1):
                self.plate([(x, v+5), (x+s*w, v), (x+s*(w+.5), v+8),
                            (x, v+13)], m, (.75, .43, .18, .34) if s > 0 else (.36, .22, .1, .33), .5)
            self.line([(x, v+5), (x, v+13)], tint(m, .85))
        self.plate([(x-11, y), (x, y-5), (x+11, y), (x, y+5)], a)
        self.jewel(x, y-16, 11, b, 1.33)
        self.jewel(x, y-16, 5.6, a)
        self.gleam(x, y-16, 9, b)

    def dragon_head(self):
        for s in (-1, 1):
            def side(*pts):
                return [(64+s*x, y) for x, y in pts]
            self.spike((64+s*8, 57), (64+s*14, 37), 4, self.m)
            self.plate(side((0, 48), (10, 54), (14, 50), (11, 63), (5, 74), (0, 72)),
                       self.m, (.94, .76, .37, .27, .51, .22), 1)
            self.polygon(side((1, 62), (12, 54), (7, 63)), INK)
            self.line(side((3, 61), (10, 57)), self.b, 2)
            self.gleam(64+6*s, 59, 4, self.a)
            self.spike((64+5*s, 68), (64+s*4, 76), 1.7, WHITE)
        self.jewel(64, 51, 3, self.a)
        self.plate([(59, 70), (61, 65), (67, 65), (69, 70), (64, 72)], self.m, (.5, .86, .27, .6, .4), .5)

    def ender_dragon(self):
        a, b, m = self.a, self.b, self.m
        if self.slot == 'perch_cataclysm':
            self.burst(64, 78, a, 44, 67)
            self.glow(64, 83, 39, b)
            self.ring(64, 87, 43, 15, a, 2.5)
            for x in (34, 94):
                self.beam((x, 40), (64, 77), b, 2.6)
                self.tower(x, 56)
            self.dragon_head()
            self.gleam(64, 80, 13, b)
            for d in (18, 31, 44):
                self.arc(64, 79, d, .55*d, 0, 180, 5, a)
        if self.slot == 'cloud':
            # The vector cast is a continuous wall, not a vertical strike.
            self.burst(64, 66, a, 30, 58, -115, 150)
            for i in range(9):
                x, y = 28+9*i, 93-3*i
                h = (28, 46, 35, 42, 59, 40, 46, 30, 33)[i]
                self.spike((x, y), (x-7, y-h*.53), 9, m)
                self.slash((x, y), (x-16, y-.42*h), (x+4, y-h), 10, a, False, .24)
                self.slash((x, y), (x-4, y-.27*h), (x+9, y-h*.68), 5, b, False, .29)
            self.beam((24, 95), (105, 67), b, 5)
            for x in (30, 52, 74, 96):
                self.spike((x, 110-.29*x), (x+3, 97-.29*x), 6, m)
        if self.slot == 'seam':
            self.quake(64, 83, a)
            for s in (-1, 1):
                # A tucked, three-fingered bat wing thrust into the ground.
                root, joint, tip = (64+s*3, 73), (64+s*15, 40), (64+s*42, 32)
                self.polygon([root, joint, tip, (64+s*31, 45), (64+s*42, 53),
                              (64+s*30, 57), (64+s*37, 74), (64+s*23, 65),
                              (64+s*16, 82)], tint(m, .37), a, .75)
                self.slash(root, (64+s*6, 50), joint, 5, a)
                self.spike(joint, (64+s*17, 30), 3, m)
                for x, y in ((42, 32), (42, 53), (37, 74), (16, 82)):
                    self.slash(joint, (64+s*(x+18)/2, y-12), (64+s*x, y), 3.8, m)
            self.jewel(64, 64, 8, b)
            self.gleam(64, 80, 15, b)
            self.arc(64, 75, 44, 17, 5, 175, 6, a)

    def creeper(self):
        a, b, m = self.a, self.b, self.m
        if self.slot == 'spark':
            self.burst(60, 62, a, 21, 49)
            self.arc(63, 76, 44, 19, 131, 383, 5, a, -25)
            for x, y in ((42, 58), (60, 66), (78, 59)):
                self.plate([(x-10, y-17), (x+9, y-18), (x+12, y+23),
                            (x-8, y+23)], m, (1.13, .61, .88, 1.37), 1.4)
                self.oval(x, y-17, 9, 5, tint(m, .65), tint(b, 1.5), 1)
                self.oval(x, y-17, 4, 2, INK)
            self.outlined([(60, 48), (57, 38), (67, 28), (79, 34)], self.f, 3)
            self.gleam(79, 34, 13, b)
            for y in (57, 76):
                self.plate([(31, y), (90, y-3), (91, y+4), (33, y+7)], self.f, (1.7, .45, .55, .7), .8)
            self.droplet(79, 85, 12, a)
            self.arc(62, 77, 43, 19, -38, 139, 4, a, -25)
        if self.slot == 'overload':
            self.burst(64, 90, a, 33, 64, -90, 170)
            self.ring(64, 93, 42, 10, b)
            self.polygon([(31, 95), (54, 81), (51, 65), (44, 53), (84, 53),
                          (77, 65), (74, 81), (97, 95)], b, tint(m, .9), 2)
            self.beam((64, 91), (64, 55), b, 11)
            for x, y, r in ((42, 53, 18), (86, 53, 18), (64, 41, 20),
                            (54, 49, 15), (77, 48, 14), (64, 55, 13)):
                self.oval(x, y, r, r, tint(m, .62), tint(b, .74), 1)
                self.arc(x, y, r*.9, r*.9, 14, 207, 6, b)
                self.glow(x, y+6, r*1.3, b)
            self.burst(64, 59, b, 14, 31, -95, 125)
            self.glow(64, 62, 24, b)
            self.gleam(64, 62, 14, b)
            self.arc(64, 71, 38, 11, -10, 191, 5, a)
            self.gleam(64, 89, 11, b)
            self.arc(64, 88, 43, 14, 10, 174, 5, b)

    def lightning(self, x, y, x2, y2, c, w):
        pts = [(x, y)]
        for i, t in enumerate((.24, .31, .48, .62, .69, .84)):
            pts.append((x+(x2-x)*t + (-1)**i * self.rng.uniform(1, 6), y+(y2-y)*t))
        for i in (1, 4):
            px, py = pts[i]
            k = -1 if i==1 else 1
            self.line([(px,py), (px+5*k,py+6), (px+9*k,py+5), (px+14*k,py+12)], c)
        self.line(pts+[(x2, y2)], tint(c,.65), w)
        self.line(pts+[(x2, y2)], c, .65*w)
        self.line(pts+[(x2, y2)], WHITE, .24*w)

    def charged_creeper(self):
        a, b = self.a, self.b
        if self.slot == 'spark':
            self.burst(52, 73, a)
            self.arc(53, 74, 29, 25, 0, 290, 3, a)
            for x, y in ((36, 36), (88, 34), (94, 83)):
                self.lightning(51, 72, x, y, a, 4)
                self.orb(x, y, 7, b)
            self.orb(51, 72, 18, a)
            self.lightning(40, 84, 65, 56, b, 4)
        if self.slot == 'overload':
            self.burst(64, 77, a, 28, 56)
            self.ring(64, 84, 40, 15, a)
            for x, y, r in ((38, 45, 12), (50, 38, 13), (68, 34, 14), (83, 41, 13), (96, 48, 10)):
                self.oval(x, y, r, r, tint(a, .29), a, 1.5)
                self.glow(x, y-6, r*1.1, tint(a, .8))
            self.arc(64, 43, 41, 13, -37, 196, 6, b)
            for x in (38, 64, 90):
                self.lightning(x, 48, x, 91 if x == 64 else 78, a, 7 if x == 64 else 4)
                self.gleam(x, 91 if x == 64 else 78, 10, b)
            self.arc(64, 76, 42, 18, -32, 165, 4, a, -23)

    def stray(self):
        a, b, m = self.a, self.b, self.m
        if self.slot == 'snowshoe':
            # Ice under a sliding boot, followed by narrow skids.
            self.speed(m, -31)
            for x in (31, 49, 67, 85):
                y = 115-x*.49
                self.spike((x, y), (x-7, y-14), 5, m)
                self.spike((x+5, y), (x+3, y-11), 3, a)
            self.plate([(27, 45), (51, 27), (71, 48), (91, 40), (99, 53),
                        (52, 80)], m, (.7, .4, 1.1, .7, .22, .49))
            self.plate([(31, 49), (58, 34), (62, 39), (37, 55)], a)
            self.slash((36, 91), (72, 68), (104, 54), 5, b)
            self.slash((21, 102), (59, 95), (104, 64), 5, a)
            self.gleam(94, 57, 9, b)
        if self.slot == 'thaw':
            self.burst(63, 62, b, 27, 47)
            for j in range(3):
                y = 44+17*j
                self.arc(64, y, 41-5*j, 19, 150, 438, 6, a, -14)
                self.arc(64, y+4, 38-5*j, 21, -42, 163, 5, b, -14)
            for x, y, r in ((37, 59, 10), (79, 37, 12), (76, 86, 13)):
                self.glow(x, y, r*1.5, a)
                for i in range(6):
                    self.outlined([(x, y), polar(x, y, r, 60*i+27)], b, 2)
                self.gleam(x, y, r*.54, b)

    def illusioner(self):
        a, b, m = self.a, self.b, self.m
        if self.slot == 'q':
            self.burst(64, 38, a, 28, 52)
            self.eye(64, 35, 19, m)
            for dx, angle in ((-4, -47), (4, -133), (0, -90)):
                self.arrow(64+dx, 42, angle, 57 if dx else 67, a if dx else b)
            self.gleam(64, 40, 15, b)
        if self.slot == 'e':
            self.speed(a)
            self.arc(63, 65, 45, 30, 103, 327, 7, b, -42)
            self.spirit(80, 49, 26, a)
            # A heart left behind at the origin of the blink.
            c = rgb('f75fc6')
            self.glow(44, 81, 40, c)
            self.plate([(44, 99), (23, 77), (30, 65), (40, 66), (44, 72),
                        (52, 65), (62, 68), (64, 79)], c, (.88, 1.26, 1.48, .89, 1.35, .67, .44, .53))
            self.gleam(33, 72, 9, c)
            self.arc(63, 65, 45, 30, -51, 95, 4, a, -42)
        if self.slot == 'r':
            self.ring(64, 64, 40, 36, m)
            self.burst(64, 59, b, 32)
            for x, y in ((64, 36), (35, 81), (93, 81)):
                self.spirit(x, y, 20, a)
            self.eye(64, 65, 17, b, True)

    def bogged(self):
        a, b, m = self.a, self.b, self.m
        if self.slot == 'q':
            self.speed(m, -44)
            self.arrow(62, 66, -44, 49, b)
            for i in (-79, -44, -9):
                self.arrow(*polar(57, 70, 53, i), i, 49, a)
            self.gleam(57, 70, 10, b)
        if self.slot == 'e':
            self.burst(64, 66, a, 28, 53)
            self.shard_field(64, 66, m)
            self.droplet(64, 58, 24, a)
            self.slash((32, 54), (67, 64), (95, 44), 7, b)
            self.slash((49, 29), (71, 67), (61, 94), 5, b)
            self.gleam(63, 61, 12, b)
            self.heal(84, 84, 13, a)
        if self.slot == 'r':
            self.arc(64, 79, 42, 57, 158, 383, 5, a)
            self.oval(64, 86, 44, 16, tint(m, .52))
            self.ring(64, 86, 44, 16, a)
            self.eye(64, 48, 26, b, True)
            for x, y, c in ((34, 78, m), (45, 70, a), (73, 72, m), (92, 79, a), (57, 80, a)):
                self.glow(x, y, 20, c)
                self.arc(x, y, 13, 9, 112, 351, 4, c, -11)
            self.slash((26, 80), (56, 95), (99, 71), 6, a, False)

    def parched(self):
        a, b, m = self.a, self.b, self.m
        if self.slot == 'passive':
            self.sun(64, 64, 21, b)
            self.ring(64, 64, 34, 34, a)
            for angle in range(0, 360, 90):
                self.outlined([polar(64, 64, 46, angle), polar(64, 64, 23, angle)], m, 4)
            self.gleam(64, 64, 8, a)
        if self.slot == 'w':
            self.sun(32, 38, 13, a)
            for y in (34, 53, 71):
                self.beam((30, y-14), (61, y), a, 2)
                self.beam((61, y), (97, 89), b, 3)
            self.oval(61, 54, 11, 31, tint(m, .5), m, 2)
            self.arc(61, 54, 9, 30, 43, 251, 6, a)
            self.arc(61, 54, 11, 30, 228, 400, 3, WHITE)
            self.gleam(58, 45, 8, a)
            self.ring(94, 91, 14, 6, b)
            self.gleam(97, 89, 14, b)
        if self.slot == 'e':
            self.spiral(78, 88, 32, a, 2, .44)
            self.burst(77, 84, b, 22, 40, -90, 175)
            self.slash((81, 82), (63, 7), (23, 56), 11, b)
            self.plate([(18, 65), (25, 34), (32, 43), (48, 49)], a)
            self.sun(41, 40, 10, a)
        if self.slot == 'r':
            self.sun(64, 62, 30, b, True)
            for i in range(-1, 2):
                self.beam((21+7*i, 86+16*i), (107+7*i, 42+16*i), a if i else b, 6)
                self.arrow(101+7*i, 45+16*i, -27, 57, m, False)

    def render(self):
        getattr(self, self.hero)()
        return self.finish()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    dest = parser.add_mutually_exclusive_group(required=True)
    dest.add_argument('--out', type=Path, help='isolated skill icon folder')
    dest.add_argument('--write', action='store_true', help='install into the mod')
    parser.add_argument('--preview', type=Path, help='contact sheet of changed icons')
    args = parser.parse_args()
    root = OUT / 'item/skill' if args.write else args.out
    sheet = Image.new('RGB', (4*260, len(REWORKS)*260), INK) if args.preview else None
    HEROES.update(PALETTES)
    for row, (hero, ids) in enumerate(REWORKS.items()):
        folder = root / hero
        folder.mkdir(exist_ok=True, parents=True)
        for col, skill in enumerate(ids):
            icon = Spell(hero, skill).render()
            icon.save(folder / f'{skill}.png')
            if sheet is not None:
                sheet.paste(icon, (col*260+2, row*260+2))
    if sheet is not None:
        args.preview.parent.mkdir(parents=True, exist_ok=True)
        sheet.save(args.preview)


if __name__ == '__main__':
    main()
