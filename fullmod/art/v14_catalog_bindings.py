"""Bind the 19 extension kits to flat HUD art, their own equipment and physical FX.

Run after the profession and weapon authors. Only this cohort is generated here.
--check compares the authored resources and checks all of their external inputs.
The normal renderer uses native_skill_scenes and the articulated costume meshes.
These additional item meshes cover machines without the native shader path.
"""
from __future__ import annotations

import argparse
import json
import math
from pathlib import Path

import v6_skill_effects as fx
from v14_weapons import weapon_info

ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/mobarena'
PROFESSIONS = ASSETS.parents[1] / 'data/mobarena/mobarena/professions'
SLOTS = ('passive', 'q', 'w', 'e', 'r')
HANDS = ('firstperson_lefthand', 'firstperson_righthand', 'thirdperson_lefthand', 'thirdperson_righthand')

# Lacquer, edge, inlay and the five skill silhouettes. Slot order never relies
# on a profession's object iteration order.
STYLES = {
    'shulker':         ('633982', 'ce75ff', 'ffc657', 'shell pearl lift carapace well'),
    'endermite':       ('462054', 'f653dc', '9d71ff', 'shard jaws seam claws ambush'),
    'breeze':          ('346b8e', '46f6fa', 'ffaf5c', 'spiral sickle gust wings gale'),
    'creaking':        ('705748', 'f8aa32', 'e3edcf', 'heart root thicket horn grove'),
    'evoker':          ('285b4d', '6af3ad', 'ffc048', 'shard teeth wings snare jawcourt'),
    'vex':             ('3e579c', '7bdcff', 'ff3f65', 'fang rapier parry slash ambush'),
    'illusioner':      ('4e337a', 'b27eff', '67f6ef', 'prism mirrors decoy fletch gallery'),
    'witch':           ('506236', 'acff45', 'ff5bcd', 'tear venom remedy mist kettle'),
    'bogged':          ('496438', 'b6fa4d', 'ed76ec', 'spore barb marsh gust canopy'),
    'parched':         ('873c28', 'ffbc34', 'ff6337', 'storm sundart fan engine eclipse'),
    'vindicator':      ('682833', 'ff494b', 'd3f5ff', 'shard crescent fissure carapace cleave'),
    'husk':            ('8b4e27', 'f8a446', '77bcac', 'fang claws quicksand gust dunes'),
    'hoglin':          ('8a4330', 'ff8e32', 'ffe4b5', 'fang tusks crater horn rift'),
    'zoglin':          ('526331', 'c3eb48', 'ff344a', 'shard jaws rally rubble hemorrhage'),
    'giant':           ('526074', '85cfed', 'ffb74a', 'carapace fist sonar strata avalanche'),
    'zombie_villager': ('177664', '35f4ae', 'ffd367', 'coin seal remedy warrant accord'),
    'camel_husk':      ('a45e2d', 'ffd858', '29e4cd', 'honey spur shade wave oasis'),
    'zombie_horse':    ('357367', '50f7b0', 'a885ff', 'shard hoof lance frenzy riders'),
    'zombie_nautilus': ('2e6790', '4cbdff', 'ff8065', 'pearl jet foam wave maelstrom'),
}


def read(path):
    return json.loads(path.read_text(encoding='utf-8'))


def sigil(name):
    """A layered, two-material volume. Y is the growth axis; +Z faces the target."""
    m = fx.Model()
    box = m.box
    if name in {'pearl', 'heart', 'spore', 'seal'}:
        # A floating heart with a split casing and opposed sides.
        box(0, -2, 0, 4, 4, 4, 5, 45)
        for side in (-1, 1):
            box(0, side * 3.6 - .45, 0, 5.4, .9, 5.4, 3, 45)
            box(side * 3.4, -1.55, 0, 1.1, 3.1, 3.1, 2, -22.5 * side, 'z')
            box(side * 3.8, -.3, 0, .9, .6, 3.75, 4)
        if name == 'spore':
            box(0, 3.6, 0, 7, 1.2, 7, 5, 22.5)
        if name == 'seal':
            fx.band(m, 5.3, -.34, .68, .6, 4)
        return m, 'coil', 'charge'
    if name in {'venom', 'remedy', 'kettle'}:
        for i, radius in enumerate((2, 3.2, 3.7, 3.2, 1.6, 1, 1.5)):
            box(0, -3.9 + i * 1.12, 0, radius * 1.65, 1.12, radius * 1.65,
                (1, 2, 5 if name == 'venom' else 4, 3, 2, 4, 1)[i], 45)
        for side in (-1, 1):
            box(side * 3.45, .7, 1, .85, 1.25, .85, 5, 22.5)
            box(side * 4.66, 2.6, -.5, .62, .62, .62, 4, 45)
        if name == 'remedy':
            box(0, -2.5, 3.62, .63, 3.7, .68, 5)
            box(0, -1, 3.65, 3.8, .65, .62, 5)
        if name == 'kettle':
            fx.band(m, 6.25, -1.4, .72, .85, 5)
        return m, 'pulse', 'brace'
    if name in {'gale', 'gale_ring', 'well', 'dunes', 'quicksand', 'maelstrom', 'hemorrhage'}:
        # Tangential vanes form a tapered vortex without a closed sidewall.
        height = {'gale': 6.3, 'dunes': 4.7, 'quicksand': 1.4, 'well': 3.25}.get(name, 2.6)
        for row in range(3):
            outward = 2 - row if name in {'well', 'maelstrom'} else row
            for i in range(8):
                angle = i * 45 + row * 22.5
                turn = (90 - angle) % 180 - 90
                w, d = 2.65 + outward * .62, .62
                if abs(turn) > 45:
                    w, d, turn = d, w, turn - math.copysign(90, turn)
                a = math.radians(angle)
                radius = 3.2 + outward * 1.52
                box(math.sin(a) * radius, height * row / 3, math.cos(a) * radius,
                    w, .66, d, 5 if i % 3 == 0 else row + 2, turn)
        return m, 'orbit', 'charge'
    if name in {'teeth', 'root', 'rift', 'avalanche'}:
        for row in range(4):
            z = row * 3.4 - 5.5
            size = 1.4 + .45 * row
            box(0, .02, z, size * 1.8, .5, 3.2, 1, 22.5)
            for side in (-1, 1):
                x = side * size
                box(x, .23, z, 1.15, size * 1.3, 1.6, 2, side * 22.5, 'z')
                box(x * .65, size * 1.2, z, .8, 1.52, .87, 4 if name == 'teeth' else 5,
                    side * 45, 'z')
                if name == 'root':
                    box(x * 1.4, 0, z, 1.2, 2.1, .85, 3, -side * 45, 'z')
        return m, 'rise', 'reach'
    if name in {'lift', 'grove', 'snare', 'jawcourt', 'gallery', 'canopy',
                'marsh', 'shade', 'accord', 'oasis', 'hoof', 'riders', 'foam'}:
        for i in range(8):
            a = i * math.pi / 4
            x, z = math.sin(a) * 6.1, math.cos(a) * 6.1
            grow = 1.05 + (3 * i % 5) * .52
            if name in {'grove', 'gallery', 'canopy', 'riders'}:
                grow += 2.25
            box(x, 0, z, 2.2, .4, 2.2, 1, 45)
            if name in {'canopy', 'marsh'}:
                box(x, .32, z, .64, grow, .64, 3)
                box(x, grow, z, 3.1, .95, 3.1, 5, 22.5)
                box(x, grow + .93, z, 1.88, .55, 1.88, 4, 22.5)
            elif name in {'snare', 'jawcourt', 'grove'}:
                axis = 'z' if abs(x) > abs(z) else 'x'
                sign = math.copysign(1, x if axis == 'z' else -z)
                box(x, .32, z, 1.6, grow, 1.6, 2, sign * 22.5, axis)
                box(x * .83, grow, z * .83, 1.1, 2.4, 1.1, 5, sign * 45, axis)
            elif name == 'hoof':
                box(x, .35, z, 1.84, 1.08, .95, 5, 22.5)
                for s in (-1, 1):
                    box(x + s * .68, .35, z - .9, .43, 1.09, 1.28, 4)
            else:
                box(x, .35, z, 1.55, grow, 1.55, 2, 45)
                box(x, grow + .14, z, 1.72, 1.72, 1.72, 5, 45, 'z')
                box(x, grow + .87, z, 2.25, .27, 2.25, 4, 22.5)
        if name in {'lift', 'gallery', 'accord'}:
            box(0, 0, 0, 5.7, 1.2, 5.7, 2, 45)
            box(0, 1.42, 0, 2.75, 2.75, 2.75, 5, 45, 'z')
        return m, 'rise', 'brace'
    if name in {'jaws', 'tusks', 'ambush', 'sickle', 'crescent', 'cleave'}:
        for side in (-1, 1):
            box(side * 4.6, -.63, -1, 2.65, 2, 7, 2, side * 22.5)
            box(side * 4.2, .42, 3, 2.2, 1.8, 5.2, 4, -side * 22.5)
            box(side * 2.83, 1.36, 5.4, 1.15, 1.25, 2.9, 5, -side * 45)
            if name in {'tusks', 'ambush'}:
                box(side * 1.48, .32, 1.4, 1.25, 1.25, 6.5, 3, -side * 22.5)
        if name in {'crescent', 'cleave', 'sickle'}:
            box(0, 1.5, 5.95, 4.7, .94, 1.56, 4)
            if name != 'sickle':
                box(0, -.46, 0, 1.84, 1.52, 14, 1)
                box(0, .68, 3.2, 7.25, 1.55, 1.9, 3)
        return m, 'thrust' if name == 'ambush' else 'pulse', 'swing'
    if name in {'rapier', 'mirrors', 'barb', 'sundart', 'fan', 'eclipse', 'jet'}:
        count = 3 if name in {'mirrors', 'fan'} else 1
        for i in range(count):
            x = i * 4.5 - (count - 1) * 2.25
            box(x, -.43, -1, 1, .86, 12.4, 2)
            box(x, -.58, 5, 2.6, 1.17, 2.6, 4, 45)
            for side in (-1, 1):
                box(x + side * .86, -.45, -4.4, .75, 1.25, 3.24, 5, side * 22.5)
                if name in {'barb', 'eclipse', 'jet'}:
                    box(x + side * 1.32, -.54, 2.36, .85, 1.1, 4.2, 5, -side * 22.5)
        if name == 'rapier':
            box(0, -.4, -2.56, 6.25, 1.3, 1.12, 5)
        if name in {'sundart', 'eclipse'}:
            for n in range(8):
                a = math.pi * n / 4
                box(math.sin(a) * 2.75, math.cos(a) * 2.75 - .44, -1, .9, .9, 1.15, 4, 45, 'z')
        return m, 'thrust', 'reach'
    # Shared techniques (wings, blast, horn, etc.) reuse the project's abstract primitives.
    m = fx.model(name)
    p = fx.profile(name, '', 'ffffff', m, 0)
    return m, p['motion'], p['form']


def physical(texture, mesh):
    assert 0 < len(mesh.elements) <= 64
    return {'ambientocclusion': False, 'textures': {'mat': 'mobarena:item/' + texture, 'particle': '#mat'},
            'elements': mesh.elements}


def model(path):
    return {'type': 'minecraft:model', 'model': 'mobarena:item/' + path}


def item(reference):
    return {'hand_animation_on_swap': False, 'model': reference}


def flat(texture):
    return {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mobarena:item/' + texture}}


def outfit(part, family):
    """Legacy item renderer only. The native articulated rig always takes precedence."""
    m = fx.Model()
    if part == 'body':
        m.box(0, -2.8, 0, 8.6, 11.6, 4.8, 1)
        m.box(0, 9, 0, 7.85, 7.25, 7.65, 2)
        m.box(0, 10.25, -3.8, 7.1, 2.15, .65, 0)
        m.box(0, 6.6, -2.5, 7.65, 1.4, .77, 3)
        m.box(0, 3, -2.52, 2, 2, .82, 5, 45, 'z')
        for side in (-1, 1):
            m.box(1.88 * side, 10.95, -4.25, 1.5, .61, .41, 5)
            m.box(2.1 * side, -14.25, 0, 3.9, 11.5, 4.25, 0)
            m.box(2.1 * side, -14.2, -.55, 4.04, 3.55, 5.51, 2)
            m.box(2.1 * side, -10.7, -.24, 4.09, .42, 4.9, 4)
            if family in {'ram', 'mandible', 'claw'}:
                m.box(3.12 * side, 8.96, -4.46, 1.45, 3.6, 1.38, 5, 22.5, 'x')
            elif family in {'bow', 'sword', 'axe'}:
                m.box(3.45 * side, 14.2, .28, 2.6, 3.9, 1.22, 3, -side * 22.5, 'z')
            else:
                m.box(3.62 * side, 8.55, .1, 1.71, 5.81, 3.7, 3)
    else:
        sign = -1 if part == 'left' else 1
        m.box(6.5 * sign, -2.66, 0, 3.91, 11.2, 4.3, 1)
        m.box(6.55 * sign, 6.2, 0, 4.65, 3.34, 5.05, 2)
        m.box(6.55 * sign, 6.3, -.05, 4.81, .75, 5.26, 4)
        m.box(6.55 * sign, -.12, .11, 4.54, 2.6, 4.84, 3)
        m.box(6.55 * sign, .46, -2.3, 1.29, 1.29, .72, 5, 45, 'z')
    return m


def generate(check):
    art = read(ASSETS / 'arena_art.json')
    v6 = read(ASSETS / 'v6_skill_effects.json')
    outputs = {}

    def put(relative, value):
        path = ASSETS / relative
        if isinstance(value, bytes):
            outputs[path] = value
        else:
            fmt = {'indent': 2} if relative == 'arena_art.json' else {'separators': (',', ':')}
            outputs[path] = (json.dumps(value, ensure_ascii=False, **fmt) + '\n').encode()

    def volume(path, texture, mesh):
        put(f'items/{path}.json', item(model(path)))
        put(f'models/item/{path}.json', physical(texture, mesh))

    for hero, (base, accent, glow, motifs) in STYLES.items():
        data = read(PROFESSIONS / (hero + '.json'))
        weapon = weapon_info(hero, data)
        assert weapon['basicIcon']
        art['weapons'][hero] = weapon
        art['skillSlots'][hero] = {slot: slot for slot in SLOTS}
        art['castBindings'][hero] = {}
        v6['skills'][hero] = {}
        texture = f'fx/v6/{hero}'
        put(f'textures/item/{texture}.png', fx.png(base, accent, glow))
        for part in ('body', 'left', 'right'):
            volume(f'outfit/{hero}/{part}', texture, outfit(part, weapon['family']))
        put(f'items/portrait/{hero}.json', item(model(f'roster/portrait/{hero}')))
        put(f'models/item/roster/portrait/{hero}.json', flat(f'portrait/{hero}'))
        chip = fx.Model()
        chip.box(0, -.56, 0, 1.81, 1.12, 3.39, 3, 22.5, 'x')
        chip.box(0, .16, .65, 1.27, .58, 1.81, 5, 22.5, 'x')
        volume(f'{texture}/chip', texture, chip)
        hit = data.get('attackVisual')
        if hit == f'{hero}_hit':
            v6['visuals'][hit] = fx.profile('shard', f'{texture}/chip', accent, chip, 0)
        summon = any(effect['type'] == 'summon' for skill in data['skills'].values() for effect in skill['effects'])
        if summon:
            volume(f'{texture}/summon', texture, fx.model('rally'))
            if hero not in v6['summons']:
                v6['summons'].append(hero)
        elif hero in v6['summons']:
            v6['summons'].remove(hero)
        # Every held slot routes through the same authored idle composite, even
        # on clients where a display-context mixin is unavailable.
        hand = {'type': 'minecraft:empty'} if data['weapon'].get('unarmed') else read(
            ASSETS / f'items/weapon/{hero}/idle.json')['model']

        def kit(slot, icon):
            put(f'models/item/{icon}.json', flat(icon))
            put(f'items/kit/{hero}/{slot}.json', item({
                'type': 'minecraft:select', 'property': 'minecraft:display_context',
                'cases': [{'when': HANDS, 'model': hand}], 'fallback': model(icon)}))

        kit('basic', f'basic/{hero}')
        for index, (slot, motif) in enumerate(zip(SLOTS, motifs.split(), strict=True)):
            skill = data['skills'][slot]
            assert skill['slot'] == index, (hero, slot)
            icon = f'skill/{hero}/{slot}'
            kit(slot, icon)
            put(f'items/skill_icon/{hero}/{slot}.json', item(model(icon)))
            mesh, motion, form = sigil(motif)
            path = f'{texture}/{slot}'
            area = skill.get('area', {})
            profile = fx.profile(motif, path, accent, mesh, index)
            profile.update(motion=motion, form=form, grounded=(area.get('anchor') == 'ground'
                           or motion in {'rise', 'shatter'} or area.get('shape') == 'sphere'
                           and area.get('anchor') not in {'projectile', 'path'} and area.get('radius', 0) > 1))
            if skill.get('travel', {}).get('finishRadius', 0) > 0:
                profile['terminal'] = path + '_finish'
                volume(profile['terminal'], texture, fx.model('crater'))
            volume(path, texture, mesh)
            put(f'items/fx/cast/{hero}/{slot}.json', item(model(path)))
            v6['skills'][hero][slot] = profile
            binding = f'{hero}_{slot}'
            art['castBindings'][hero][slot] = binding
            art['castProfiles'][binding] = {k: profile[k] for k in ('motion', 'grounded', 'bounds')}

        if check:
            textures = [f'item/basic/{hero}', f'item/portrait/{hero}', f'gui/costume_portrait/{hero}']
            textures += [f'item/skill/{hero}/{s}' for s in SLOTS]
            for tex in textures:
                assert (ASSETS / f'textures/{tex}.png').is_file(), tex
    put('arena_art.json', art)
    put('v6_skill_effects.json', v6)
    changed = [p for p, raw in outputs.items() if not p.is_file() or p.read_bytes() != raw]
    if check and changed:
        raise SystemExit('Rebuild the art bindings: ' + ', '.join(str(p.relative_to(ASSETS)) for p in changed[:10]))
    for path in changed:
        path.parent.mkdir(exist_ok=True, parents=True)
        path.write_bytes(outputs[path])
    print(f'{len(STYLES)} kits, {len(STYLES)*len(SLOTS)} spells, {len(outputs)} resources; {len(changed)} changed')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    generate(parser.parse_args().check)
