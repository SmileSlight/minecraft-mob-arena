"""Bounded visual-only v7 anatomy manifest. Does not author combat rules or damage."""
from __future__ import annotations
import argparse
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / 'src/main/resources/assets/mobarena/v7_action_profiles.json'
# Hero33 follows its individual feedback row (heavy65), which takes priority over the overview table.
GROUPS = {
    'humanoid_agile_65': 'skeleton drowned enderman piglin stray wither_skeleton pillager'.split(),
    'humanoid_heavy_65_80': 'zombie warden iron_golem mutant_zombie piglin_brute zombified_piglin'.split(),
    'mounted_duo': 'chicken_jockey skeleton_horse_rider spider_jockey'.split(),
    'quadruped_beast': 'creeper charged_creeper killer_rabbit panda ravager'.split(),
    'floating_hover': 'ender_dragon wither elder_guardian bee blaze ghast guardian phantom'.split(),
    'arthropod_creeping': 'cave_spider silverfish spider'.split(),
    'elastic_cube_gel': 'magma_cube slime'.split(),
}
SMALL = set('bee cave_spider chicken_jockey killer_rabbit silverfish'.split())
LARGE = set('ender_dragon wither elder_guardian warden ghast iron_golem magma_cube mutant_zombie panda ravager skeleton_horse_rider spider_jockey'.split())
DEGREES = dict(humanoid_agile_65=10, humanoid_heavy_65_80=5, mounted_duo=4,
               quadruped_beast=8, floating_hover=8, arthropod_creeping=7, elastic_cube_gel=0)
ALIASES = {'humanoid_heavy_65': 'humanoid_heavy_65_80', 'humanoid_heavy_80': 'humanoid_heavy_65_80',
           'hover': 'floating_hover', 'gel': 'elastic_cube_gel'}

def manifest():
    heroes = {}
    for adapter, names in GROUPS.items():
        for name in names:
            assert name not in heroes
            radius = 55 if name in SMALL else 80 if name in LARGE else 65
            degrees = DEGREES[adapter]
            if radius == 80 and adapter in ('humanoid_heavy_65_80', 'quadruped_beast', 'floating_hover'):
                degrees = 2
            heroes[name] = {'rigAdapter': adapter, 'hurtProfile': adapter, 'radiusTier': radius,
                            'hurtDegrees': degrees, 'recoilTicks': 3}
    assert len(heroes) == 34
    return {'version': 1, 'visualOnly': True, 'adapters': list(GROUPS), 'aliases': ALIASES,
            'touchpoints': ['basic_release', 'skill_release', 'confirmed_hit', 'receive_basic', 'receive_skill'],
            'bounds': {'hurtDegrees': [0, 14], 'recoilTicks': [2, 4], 'rootOffsetBlocks': 0.18,
                       'maxActors': 1024, 'maxFileBytes': 65536},
            'heroes': dict(sorted(heroes.items()))}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    content = (json.dumps(manifest(), ensure_ascii=False, indent=2) + '\n').encode('utf-8')
    assert len(content) < 65536
    if args.check:
        if not OUTPUT.exists() or OUTPUT.read_bytes() != content:
            raise SystemExit(f'v7 action manifest differs: {OUTPUT}')
        catalog = json.loads((ROOT / 'src/main/resources/data/mobarena/mobarena/catalog/default.json').read_text(encoding='utf-8'))
        authored = set(manifest()['heroes'])
        actual = set(catalog['professions']) if isinstance(catalog['professions'], dict) else {row['id'] for row in catalog['professions']}
        if authored != actual:
            raise SystemExit(f'v7 action coverage differs: missing={actual-authored}, extra={authored-actual}')
        rows = catalog['professions']
        if not isinstance(rows, dict):
            rows = {row['id']: row for row in rows}
        for hero, profile in manifest()['heroes'].items():
            presentation = rows[hero].get('presentation', {})
            requested = presentation.get('rigAdapter', presentation.get('hurtProfile', profile['rigAdapter']))
            canonical = ALIASES.get(requested, requested)
            if requested in ('small_55', 'std_65', 'behemoth_80'):
                canonical = profile['rigAdapter']
            if canonical != profile['rigAdapter']:
                raise SystemExit(f'v7 anatomy differs: {hero} catalog={canonical}, manifest={profile["rigAdapter"]}')
        print(f'v7 action profiles verified: {len(authored)} heroes, {len(GROUPS)} canonical adapters, five touchpoints; catalog anatomy matches')
    else:
        OUTPUT.parent.mkdir(parents=True, exist_ok=True)
        OUTPUT.write_bytes(content)
        print(f'Wrote {OUTPUT}')

if __name__ == '__main__':
    main()
