"""Build the six v20 kits from their canonical profession and status IDs.

  py -B art/v20_skill_icons.py --out ../target/icons --preview ../target/icons.png
  py -B art/v20_skill_icons.py --write
  py -B art/v20_skill_icons.py --check

Run after the legacy v14/v19 boards. Only touches these kits, preserving the
equipped weapon display cases authored by the item-model pipeline.
"""
import argparse
from io import BytesIO
import json
from pathlib import Path

from PIL import Image, ImageColor, ImageDraw

from status_icons import SIX_DESIGNS, draw_sprite
from v14_icons import ASSETS, HEROES, SLOTS, GOLD, INK, WHITE, axis, overview_font, polar, rgb, tint
from v19_skill_icons import PALETTES, Spell

KITS = {
    'stray': 'frost_blight pierce_lance frost_overcharge icicle_hail permafrost_chain',
    'bogged': 'bog_venom bog_ambush mire_flask toxic_expunge piercing_barrage',
    'parched': 'solar_tap ricochet_slug mirage_strut vitrified_rain solar_barrage',
    'illusioner': 'martial_poise pierce_prism mirror_sentinel phantom_rend magic_box_call',
    'creeper': 'harmless_effigy terrify_hiss gunpowder_siphon phosphor_reap creeper_crowstorm',
    'charged_creeper': 'relentless_storm thundering_smash frenzied_maul sky_splitter stormbringer_leap',
}


class Rework(Spell):
    def lance(self, start, end, w):
        a, b, m = self.a, self.b, self.m
        self.outlined([start, end], m, .55*w)
        for offset in (4, 9, 14, 37, 40, 43):
            self.line([axis(start, end, offset, i*.37*w) for i in (-1, 1)], b, 1.6)
        for i in (-1, 1):
            self.plate([axis(end, start, x*w, y*i*w) for x, y in
                        ((0, 0), (3.5, .91), (2.9, .44), (4.4, .38), (3.7, 0))],
                       a, (1.62, .74, .45, 1, .36) if i == 1 else (.7, .48, .22, .57, .9), 1)
        self.line([axis(end, start, 4*w, 0), end], WHITE, 1.6)
        self.jewel(*axis(end, start, 3.3*w, 0), .4*w, b)
        self.gleam(*axis(end, start, 1.5*w, 0), .8*w, a)

    def stray(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'basic':
            self.arc(62, 66, 41, 22, 105, 348, 5, a, -38)
            self.lance((28, 101), (103, 25), 15)
            self.arc(62, 66, 41, 22, 3, 126, 3, b, -38)
        elif s == 'passive':
            self.burst(64, 79, a, 28, 56)
            for x, y in ((24, 44), (104, 44), (64, 22)):
                self.spike((64+(x-64)*.24, 82), (x, y), 12, a if x != 64 else b)
            self.arc(64, 79, 35, 16, -16, 195, 6, a)
            self.jewel(64, 84, 12, m)
            self.gleam(64, 83, 12, b)
        elif s == 'q':
            self.speed(a, -28)
            for x, y, r in ((45, 73, 29), (72, 57, 37)):
                self.arc(x, y, 12, r, 80, 278, 5, a, -29)
            self.beam((16, 89), (108, 39), a, 17)
            self.lance((20, 87), (110, 37), 10)
            for x, y, r in ((45, 73, 29), (72, 57, 37)):
                self.arc(x, y, 12, r, -86, 90, 4, b, -29)
        elif s == 'w':
            self.shard_field(64, 64, m, 15)
            self.glow(64, 64, 50, a)
            self.jewel(64, 64, 23, a, 1.8)
            self.jewel(64, 64, 12, b, 1.7)
            for angle in (-25, 24):
                self.arc(64, 64, 43, 13, -12, 185, 6, b, angle, True)
            self.gleam(64, 59, 11, WHITE)
        elif s == 'e':
            self.ring(63, 87, 42, 13, a)
            for x, y, h in ((36, 66, 33), (74, 58, 36), (82, 90, 52), (48, 94, 54)):
                self.beam((x+19, y-h-10), (x, y), m, 7)
                self.spike((x+12, y-h*.63), (x, y), 8, b)
                self.gleam(x, y, 7, a)
        else:
            self.burst(64, 64, a, 32)
            for angle in (0, 60, 120, 180, 240, 300):
                for i in range(3):
                    x, y = polar(64, 64, 14+i*10, angle)
                    self.arc(x, y, 10, 5 if i != 1 else 2, 0, 385, 4, b, angle, True)
                self.spike(polar(64, 64, 36, angle), polar(64, 64, 48, angle), 5, a)
            self.jewel(64, 64, 15, m)
            self.jewel(64, 64, 8, b)
            self.gleam(64, 64, 8, b)

    def bogged(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'basic':
            root, tip = (31, 97), (89, 39)
            self.beam(root, tip, a, 20)
            self.outlined([root, tip], m, 15)
            for t in (1, 7, 23, 47, 51, 76, 81):
                self.outlined([axis(root, tip, t, i*9) for i in (-1, 1)], GOLD, 3)
            self.oval(89, 39, 9, 9, INK, a, 2)
            self.droplet(95, 54, 6, a)
            self.arrow(108, 20, -45, 31, b, False)
            self.mushroom(40, 59, 15, b)
        elif s == 'passive':
            self.glow(64, 64, 45, b)
            self.mushroom(64, 63, 35, a)
            self.droplet(64, 77, 15, b)
            for i in range(-2, 3):
                self.orb(*polar(64, 68, 42, -90+i*36), 4, b)
        elif s == 'q':
            for y in (56, 72, 88):
                self.slash((21, y+8), (60, y+16), (103, y-7), 9, m)
            self.eye(64, 61, 39, a, True)
        elif s == 'w':
            self.arc(64, 76, 41, 24, 90, 367, 6, b, 24)
            self.vial(65, 66, 32, a)
            self.mushroom(87, 45, 16, b)
            self.mushroom(39, 79, 14, b)
            self.droplet(80, 87, 9, a)
        elif s == 'e':
            self.burst(64, 64, b, 32, 53)
            for i in range(5):
                d = i*72-90
                self.spike(polar(64, 64, 18, d), polar(64, 64, 44, d), 9, a)
                self.droplet(*polar(64, 64, 35, d+38), 8, b)
            self.orb(64, 64, 18, b)
            self.gleam(64, 64, 15, a)
        else:
            self.speed(m, -32)
            for j in (-1, 1, 0):
                x, y = 104 - 13*abs(j), 45+j*23
                self.beam((x-84, y+49), (x, y), a, 10)
                self.arrow(x, y, -30, 55, b if j else a, False)
                self.gleam(x-6, y+4, 7, a)

    def pistol(self, x, y, sign):
        a, b, m = self.a, self.b, self.m
        def part(points, c):
            self.plate([(x+sign*u, y+v) for u, v in points], c, (.6, 1.44, .89, .34))
        part(((0, 0), (10, 6), (3, 21), (-17, 28), (-18, 16), (-5, 10)), rgb('bd6234'))
        self.ring(x+12*sign, y+9, 7, 6, m)
        part(((-6, -4), (28, -37), (38, -27), (3, 10), (-7, 10)), m)
        part(((3, -2), (31, -28), (34, -25), (6, 2)), b)
        part(((23, -36), (29, -42), (43, -28), (37, -22)), a)
        part(((-10, -2), (-13, -13), (-5, -16), (-2, -3)), m)
        self.orb(x, y+2, 6, a)
        self.gleam(x+35*sign, y-35, 10, b)

    def parched(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'basic':
            self.sun(64, 45, 18, b)
            self.pistol(52, 69, -1)
            self.pistol(75, 74, 1)
        elif s == 'passive':
            self.slash((27, 77), (35, 7), (96, 44), 6, a)
            for x, y, c in ((47, 76, b), (81, 49, a)):
                self.oval(x, y, 20, 20, INK)
                self.ring(x, y, 18, 18, c, 3)
                self.orb(x, y, 6, c)
                for i in range(4):
                    self.outlined([polar(x, y, r, 90*i) for r in (10, 25)], c, 3)
        elif s == 'q':
            self.burst(62, 87, a, 26, 50)
            self.slash((20, 45), (36, 51), (62, 87), 12, b)
            self.beam((62, 87), (89, 36), a, 16)
            self.orb(89, 36, 13, m, True)
            self.gleam(62, 87, 17, a)
            self.arc(62, 87, 39, 12, -10, 190, 5, b)
        elif s == 'w':
            self.speed(b, -17)
            self.wing(59, 55, -1, a, .77)
            self.plate([(48, 39), (75, 34), (74, 66), (99, 72), (107, 83),
                        (77, 89), (47, 86), (43, 74), (54, 67)], m, (.7, .6, .33, .8, .43, .21))
            self.outlined([(47, 45), (75, 40)], a, 5)
            self.jewel(60, 66, 11, b)
            self.slash((17, 90), (51, 105), (110, 86), 7, a)
        elif s == 'e':
            self.sun(68, 40, 20, b)
            self.arc(64, 86, 42, 14, 0, 360, 4, a)
            for i in range(5):
                x, y = 26+i*17, 91-4*i if i%2 else 81-2*i
                self.beam((x+13, y-40), (x, y), b, 7)
                self.jewel(x, y, 6, a, 1.68)
                self.gleam(x-2, y+9, 5, m)
        else:
            self.burst(64, 99, b, 48, 80, -90, 88)
            for i in range(-3, 4):
                end = polar(64, 99, 70+(i%2)*4, i*13-90)
                self.beam((64, 99), end, b if i%2 else a, 9)
                self.orb(*end, 5, m, True)
            self.sun(64, 88, 16, a)

    def illusioner(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'basic':
            self.arc(64, 64, 41, 41, 33, 358, 5, b)
            for i in range(4):
                angle = 90*i-32
                self.plate([polar(64, 64, r, angle+offset) for r, offset in
                            ((6, -38), (34, -21), (45, 28), (28, 6), (10, 52))],
                           a if i%2 else b, (.47, 1.35, .88, .49, .28))
            self.jewel(64, 64, 12, m)
        elif s == 'passive':
            self.slash((24, 96), (85, 99), (97, 30), 7, b)
            for x, y, c in ((48, 69, a), (77, 44, b)):
                self.glow(x, y, 29, c)
                self.plate([(x-12, y-7), (x-7, y-20), (x+10, y-16),
                            (x+11, y-4), (x, y+9), (x-9, y+6)], c)
                self.plate([(x-10, y+10), (x-1, y+13), (x-6, y+23), (x-16, y+20)], c)
                self.jewel(x, y-6, 5, m)
        elif s == 'q':
            self.speed(a, -34)
            self.shard_field(64, 64, b)
            self.beam((18, 96), (106, 30), a, 16)
            self.plate([(103, 33), (72, 75), (33, 86), (54, 58)], b, (.42, .72, 1.28, 1.6))
            self.plate([(103, 33), (71, 64), (34, 85), (62, 55)], a)
            self.gleam(74, 53, 11, WHITE)
        elif s == 'w':
            for side in (-1, 1):
                self.wing(64+side*8, 66, side, a)
            self.jewel(64, 67, 20, m, 1.8)
            self.eye(64, 64, 29, b)
            self.ring(64, 31, 14, 5, b)
        elif s == 'e':
            self.burst(64, 64, a, 42, 60)
            self.spiral(64, 64, 36, a)
            for i in range(6):
                d = 60*i+20
                self.spike(polar(64, 64, 20, d-14), polar(64, 64, 49, d), 7, a if i%2 else b)
            self.gleam(64, 64, 20, b)
        else:
            self.burst(64, 68, b, 30, 51, -90, 130)
            self.polygon([(31, 65), (65, 51), (97, 65), (64, 81)], INK, m, 2)
            self.spirit(64, 42, 20, b)
            for side in (-1, 1):
                self.slash((64, 76), (64+side*18, 47), (64+side*36, 37), 6, a, False)
                self.plate([(64, 76), (64+side*33, 65), (64+side*30, 94), (64, 106)],
                           a, (.76, .32, .48, .16) if side == 1 else (.4, .14, .22, .29))
                self.line([(64, 76), (64+side*33, 65), (64+side*30, 94), (64, 106)], m, 2)
            self.jewel(64, 85, 8, b)

    def mask(self, x, y, r, c):
        def points(*coords):
            return [(x+r*u, y+r*v) for u, v in coords]
        self.glow(x, y, 2*r, c)
        self.plate(points((-1, -.81), (.8, -1), (1, .76), (0, 1), (-.91, .79)),
                   c, (1.04, .54, .25, .44, .71))
        self.polygon(points((-.23, -.10), (.23, -.10), (.23, .1), (.56, .1),
                            (.56, .67), (.25, .67), (.25, .42), (-.25, .42),
                            (-.25, .67), (-.56, .67), (-.56, .1), (-.23, .1)), INK)
        for i in (-1, 1):
            self.polygon(points((.16*i, -.49), (.73*i, -.59), (.73*i, -.09), (.16*i, -.09)), INK)
            self.gleam(x+.45*i*r, y-.31*r, r*.24, self.b)

    def creeper(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'basic':
            self.burst(76, 48, a, 31, 44)
            for i, c in ((-1, m), (1, b), (0, a)):
                self.slash((20+11*i, 104), (40-22*i, 60), (80, 46), 14, c)
            self.orb(80, 46, 17, a)
            self.gleam(78, 43, 13, b)
        elif s == 'passive':
            self.outlined([(64, 48), (64, 107)], m, 7)
            self.outlined([(23, 60), (105, 67)], m, 6)
            for i in range(-4, 5):
                self.spike((64+3*i, 58), (64+7*i, 94-abs(i)*3), 5, m)
            self.outlined([(50, 73), (80, 76)], a, 4)
            self.mask(64, 45, 21, a)
        elif s == 'q':
            for side in (-1, 1):
                for i in (1, 2, 3):
                    self.arc(64, 64, 20+8*i, 20+7*i, -50, 50, 5, a if i%2 else b, 90+side*90)
            self.mask(64, 53, 22, a)
            self.slash((53, 57), (65, 119), (76, 57), 16, a)
            self.oval(64, 76, 7, 13, INK)
        elif s == 'w':
            for angle in (-90, 30, 150):
                p = polar(64, 66, 37, angle)
                self.slash(p, polar(64, 66, 32, angle+48), (64, 66), 10, a)
                self.spirit(*p, 11, m)
            self.heal(64, 66, 18, b)
        elif s == 'e':
            self.burst(64, 64, a, 25)
            self.slash((20, 88), (47, 57), (75, 37), 8, m)
            self.slash((35, 32), (114, 25), (94, 102), 22, a)
            self.slash((46, 26), (120, 24), (96, 94), 6, b, False)
            self.jewel(70, 40, 10, m)
            self.gleam(73, 39, 9, b)
        else:
            self.burst(64, 65, b, 41, 54)
            for i in range(6):
                p = polar(64, 64, 45, i*60)
                self.slash(p, polar(64, 64, 54, i*60+84), (64, 64), 13, a if i%2 else m)
                self.gleam(*p, 6, b)
            self.mask(64, 64, 18, a)

    def charged_creeper(self):
        s, a, b, m = self.slot, self.a, self.b, self.m
        if s == 'basic':
            for i in (-1, 0, 1):
                self.lightning(79+17*i, 27, 44+18*i, 99, a, 4)
            self.rip(-46, b)
        elif s == 'passive':
            points = [(27, 83), (49, 33), (79, 92), (100, 42)]
            for start, end in zip(points, points[1:]):
                self.lightning(*start, *end, a, 9)
            for x, y in points:
                self.orb(x, y, 9, b)
        elif s == 'q':
            self.speed(a, -22)
            for y in (31, 50, 71):
                self.lightning(20, y+29, 82, y, m, 4)
            self.mask(66, 65, 22, a)
            self.slash((63, 21), (94, 40), (103, 54), 11, b)
            self.slash((103, 54), (94, 78), (83, 97), 11, b)
            self.gleam(100, 55, 13, a)
        elif s == 'w':
            self.ring(64, 64, 35, 34, m, 4)
            self.lightning(43, 45, 82, 80, a, 8)
            self.lightning(82, 45, 43, 80, a, 8)
            for i in (-1, 1):
                self.fang(64+i*21, 36, 25, 151+i*16, b)
                self.fang(64+i*19, 94, 21, -30-i*14, b)
            self.gleam(64, 64, 11, a)
        elif s == 'e':
            self.ring(64, 91, 42, 12, a, 3)
            for x in (43, 83):
                self.lightning(x, 24, 64, 83, a, 4)
            self.shield(64, 72, 28, m)
            self.polygon([(68, 20), (42, 62), (59, 61), (52, 92), (88, 48),
                          (69, 48), (85, 20)], b, INK, 2)
            self.gleam(61, 54, 10, WHITE)
        else:
            self.quake(64, 83, a)
            for x in (27, 46, 84, 101):
                self.lightning(x, 19, 64+(x-64)*.6, 85, a, 6)
            self.mask(64, 51, 26, a)
            self.gleam(64, 83, 16, b)
            self.arc(64, 86, 41, 13, 2, 179, 4, b)


def read(path):
    return json.loads(path.read_text(encoding='utf-8'))


def build():
    data = ASSETS.parents[1] / 'data/mobarena/mobarena'
    rows, output = [], {}

    def item(name, image, selector=None):
        path = f'item/{name}'
        output[f'textures/{path}.png'] = image
        output[f'models/{path}.json'] = {
            'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mobarena:' + path}}
        if selector:
            output[f'items/{selector}.json'] = {
                'hand_animation_on_swap': False,
                'model': {'type': 'minecraft:model', 'model': 'mobarena:' + path}}

    HEROES.update(PALETTES)
    HEROES['creeper'] = '8bf631 4bffbe c8a350 8baf63'
    for hero, keys in KITS.items():
        profession = read(data / f'professions/{hero}.json')
        skills = profession['skills']
        if sorted(skills, key=lambda k: skills[k]['slot']) != keys.split():
            raise ValueError(f'Art and skill IDs disagree for {hero}')
        cells = []
        for slot, key in zip(SLOTS, ['basic'] + keys.split(), strict=True):
            image = Rework(hero, slot).render()
            if slot == 'basic':
                name = profession['weapon']['name']
                item(f'basic/{hero}', image)
            else:
                name = skills[key]['name']
                model = f'skill/{hero}/{key}'
                item(model, image, f'skill_icon/{hero}/{key}')
                # Keep the same weapon in hand for all six slots.
                kit_path = f'items/kit/{hero}/{slot}.json'
                kit = read(ASSETS / kit_path)
                kit['model']['fallback']['model'] = 'mobarena:item/' + model
                output[kit_path] = kit
            cells.append((name, image))
        rows.append((profession['name'], cells))

    for key, design in SIX_DESIGNS.items():
        spec = read(data / f'statuses/{key}.json')
        image = draw_sprite(design, ImageColor.getrgb(spec['color']))
        output[f'textures/gui/sprites/status/{key}.png'] = image
        item(f'status_icon/{key}', image, f'status_icon/{key}')
    return rows, output


def preview(rows, output, path):
    sheet = Image.new('RGB', (1080, 1310), rgb('091421'))
    draw = ImageDraw.Draw(sheet)
    for i, label in enumerate(('普攻', '被动', 'Q', 'W', 'E', 'R')):
        draw.text((170+i*165, 38), label, GOLD, overview_font(20, True), anchor='mm')
    for j, (hero, cells) in enumerate(rows):
        top = 60 + 190*j
        draw.text((45, top+78), '\n'.join(hero), GOLD, overview_font(19, True), anchor='mm')
        for i, (name, image) in enumerate(cells):
            x = 170+i*165
            sheet.paste(image.resize((152, 152), Image.Resampling.LANCZOS), (x-76, top))
            draw.text((x, top+166), name.split(' · ')[0], WHITE, overview_font(15), anchor='mm')
    for i, key in enumerate(SIX_DESIGNS):
        image = output[f'textures/gui/sprites/status/{key}.png']
        sheet.paste(image.resize((40, 40), Image.Resampling.NEAREST), (72+i*69, 1230))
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
    for relative, value in output.items():
        path = root / relative
        if isinstance(value, dict):
            if path.is_file() and read(path) == value:
                continue
            content = (json.dumps(value, indent=2) + '\n').encode('utf-8')
        else:
            buffer = BytesIO()
            value.save(buffer, format='PNG')
            content = buffer.getvalue()
            if path.is_file() and path.read_bytes() == content:
                continue
        if args.check:
            raise ValueError(f'Missing or outdated asset {relative}')
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(content)
    if args.preview:
        preview(rows, output, args.preview)
    print(f'{len(rows)*6} kit icons, {len(SIX_DESIGNS)} status icons, {len(output)} total assets')


if __name__ == '__main__':
    main()
