#!/usr/bin/env python3
"""Apply the current playtest feedback to v8+ defaults. No writes without --write."""
import argparse
from copy import deepcopy
import json
from pathlib import Path
from roster_v5 import DATA, write
from v6_progression_and_mobility import RANK_SERIES, fifth_value
import v9_roles_a, v9_roles_b, v9_roles_c
import v8_cast_timings
import v9_copy_cleanup
import v9_bee_sting
import v9_charged_cross
import page_frame_profiles


def apply_reviewed_copy(catalog):
    # UI, class resources and the offline guide consume the same finished rows.
    reviewed = json.loads(Path(__file__).with_name('v9_reviewed_copy.zh-CN.json').read_text(encoding='utf-8'))
    for hero_id, copy in reviewed['professions'].items():
        hero = catalog['professions'][hero_id]
        if 'description' in copy:
            hero['description'] = copy['description']
        for skill_id, fields in copy.get('skills', {}).items():
            if not fields.keys() <= {'summary', 'description'}:
                raise ValueError(f'Unexpected copy field for {hero_id}/{skill_id}')
            hero['skills'][skill_id].update(fields)
    for status_id, fields in reviewed['buffs'].items():
        catalog['buffs'][status_id]['description'] = fields['description']


def compose(source):
    if source.get('designVersion',0) < 8:
        raise ValueError('Build v8 defaults first; do not import old Paper/v6 rules into v9')
    catalog=deepcopy(source)
    for author in (v9_roles_a,v9_roles_b,v9_roles_c):
        updated=author.update(catalog)
        if updated is not None: catalog=updated
    catalog['professions'].pop('chicken_jockey',None)
    for hero_id,hero in catalog['professions'].items():
        if hero_id in {'iron_golem','panda','magma_cube'}:
            hero['weapon']['unarmed']=True
        for skill in hero['skills'].values():
            if skill.get('trigger') in {'cast','variant'} or skill.get('learnedRankSlot'):
                skill['maxRank']=5
            if skill.get('maxRank')==5:
                for field in ('description','summary'):
                    if field in skill: skill[field]=RANK_SERIES.sub(fifth_value,skill[field])
    v8_cast_timings.apply(catalog['professions'])
    catalog=v9_copy_cleanup.update(catalog)
    apply_reviewed_copy(catalog)
    for hero_id in ('creeper', 'charged_creeper'):
        spark = catalog['professions'][hero_id]['skills']['spark']
        spark['charge'].update(autoRelease=True, cooldownOnCancel=True)
        note = '蓄满自动引爆。蓄力时按 Esc 或普攻会熄灭引信并立即进入冷却。'
        if note not in spark['description']:
            spark['description'] += note
    v9_bee_sting.update(catalog)
    v9_charged_cross.apply(catalog)
    page_frame_profiles.apply(catalog)
    catalog['designVersion']=9
    return catalog


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--write',action='store_true')
    parser.add_argument('--snapshot',type=Path)
    args=parser.parse_args()
    current=json.loads((DATA/'catalog/default.json').read_text(encoding='utf-8'))
    catalog=compose(current)
    if args.write:
        write(DATA/'catalog/default.json',catalog,True)
        for key,row in catalog['professions'].items(): write(DATA/f'professions/{key}.json',row)
        for key,row in catalog['buffs'].items(): write(DATA/f'statuses/{key}.json',row)
        for category,before,after in [('professions',current['professions'],catalog['professions']),
                                      ('statuses',current['buffs'],catalog['buffs'])]:
            parent=(DATA/category).resolve()
            for key in set(before)-set(after):
                retired=(parent/f'{key}.json').resolve()
                if retired.parent!=parent: raise ValueError('Retired resource escaped source folder')
                retired.unlink(missing_ok=True)
    if args.snapshot:
        if args.snapshot.resolve().is_relative_to(DATA.resolve()):
            raise ValueError('Snapshot cannot bypass production --write gate')
        write(args.snapshot,catalog)
    print(f"v9: {len(catalog['professions'])} heroes / "
          f"{sum(len(h['skills']) for h in catalog['professions'].values())} skills / "
          f"{len(catalog['buffs'])} statuses; " + ('written' if args.write else 'in memory'))


if __name__=='__main__': main()
