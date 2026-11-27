"""Strict v7 native-scene ownership; legacy recipes remain intact for unchanged heroes."""

import v7_vfx_samples_wave1
import v7_vfx_wave2_wave3
import v7_vfx_wave4_pillager


AUTHORS = (v7_vfx_samples_wave1, v7_vfx_wave2_wave3, v7_vfx_wave4_pillager)
EXPECTED_HEROES = {
    'creeper', 'ender_dragon', 'wither', 'elder_guardian', 'bee', 'blaze',
    'cave_spider', 'charged_creeper', 'chicken_jockey', 'ghast', 'guardian',
    'killer_rabbit', 'magma_cube', 'panda', 'phantom', 'ravager', 'silverfish',
    'slime', 'spider', 'pillager',
}
OWNERS = {}
HEROES = {}
for author in AUTHORS:
    for hero, reference in author.HEROES.items():
        if hero in OWNERS:
            raise ValueError(f'Duplicate v7 VFX author: {hero}')
        OWNERS[hero] = author
        HEROES[hero] = reference
if HEROES.keys() != EXPECTED_HEROES:
    raise ValueError(f'v7 VFX authors differ from nineteen monsters and Pillager: {HEROES.keys() ^ EXPECTED_HEROES}')


def build(hero, skill, rule):
    if hero not in OWNERS:
        raise KeyError(f'No v7 VFX author for {hero}')
    value = OWNERS[hero].build(hero, skill, rule)
    if value is None:
        raise KeyError(f'No explicit v7 VFX skill {hero}.{skill}')
    if value.get('reference') != HEROES[hero]:
        raise ValueError(f'{hero}.{skill}: v7 original reference must be {HEROES[hero]}')
    return value


def author_name(hero):
    return OWNERS[hero].__name__


def status(key, rule):
    values = [value for author in AUTHORS if hasattr(author, 'status')
              for value in [author.status(key, rule)] if value is not None]
    if len(values) > 1:
        raise ValueError(f'Duplicate v7 status author: {key}')
    return values[0] if values else None


def shield_overrides():
    result = {}
    for author in AUTHORS:
        if not hasattr(author, 'shield_overrides'):
            continue
        for hero, scenes in author.shield_overrides().items():
            if hero not in HEROES or hero in result:
                raise ValueError(f'Invalid/duplicate v7 shield author: {hero}')
            for kind, value in scenes.items():
                if value.get('reference') != HEROES[hero]:
                    raise ValueError(f'{hero}.{kind}: shield must cite its original v7 sheet')
            result[hero] = scenes
    return result
