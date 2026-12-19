"""Check Fabric hero base stats against docs/heroes/reference.json.

Supply the original 16.24.1 ZIP to verify the reference statistics as well.
Only an explicit --write with that archive updates the reference and hero
base stats. After applying changes, run sync_catalog.py --write.
"""
from collections import Counter, defaultdict
from pathlib import Path
import argparse
import json
import re
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
PROF = ROOT / 'src/main/resources/data/mobarena/mobarena/professions'
ROLES = ROOT / 'src/main/java/dev/mobarena/fullmod/match/HeroRoles.java'
REPORT = ROOT.parent / 'docs/heroes/reference.json'
TAGS = dict(zip('战士 射手 刺客 坦克 辅助 法师'.split(), 'Fighter Marksman Assassin Tank Support Mage'.split()))

# Personal distance in blocks, HP offset, damage offset, attack tempo offset, durability growth.
# An additional 0.55–0.80 on each body is handled in ArenaGeometry, never in these numbers.
KITS = {
    'skeleton': (8.25, 5, 2, .035, 0), 'stray': (8, 10, 0, -.005, -1),
    'spider_jockey': (7.45, 35, 1, .02, 1), 'pillager': (6.5, 45, 1, 0, 1),
    'bogged': (7.7, 0, -2, .015, -1), 'parched': (8.8, -10, 3, -.035, -2),
    'piglin': (7.6, 20, 1, .03, 1), 'illusioner': (7.9, -5, -1, -.01, 0),
    'zombie': (2.15, 56, -2, -.015, 4), 'mutant_zombie': (2.6, 52, -2, -.025, 4),
    'iron_golem': (2.95, 45, 0, -.045, 4), 'ravager': (3, 25, -1, -.035, 2),
    'warden': (2.85, 42, 3, -.05, 5), 'giant': (3.15, 68, 1, -.065, 6),
    'wither_skeleton': (2.7, -20, 3, .005, -1), 'skeleton_horse_rider': (2.95, 8, 1, -.02, 0),
    'drowned': (2.8, 62, 6, .005, 2), 'zombified_piglin': (2.35, 10, 1, .03, 2),
    'piglin_brute': (2.45, 42, 4, -.025, 3), 'vindicator': (2.55, 5, 3, .03, 0),
    'ender_dragon': (3.1, 100, 4, -.025, 5), 'wither': (7.25, 50, -3, .005, 2),
    'blaze': (7.5, 12, -1, .01, 0), 'ghast': (7.8, -12, -6, -.04, -1),
    'evoker': (7.4, -8, -3, -.02, -1), 'breeze': (7, -5, 0, .015, -1),
    'spider': (2.15, 22, 4, .03, 1), 'cave_spider': (1.95, 5, -2, .06, 0),
    'silverfish': (2.05, 20, -3, .065, 1), 'bee': (6.5, 5, 0, .04, 0),
    'endermite': (1.9, 10, 0, .055, -1), 'vex': (2.35, -8, 3, .02, -2),
    'guardian': (7.15, 30, -2, .05, 2), 'elder_guardian': (6.55, 95, -1, -.015, 4),
    'shulker': (6.3, 87, 3, -.05, 4), 'witch': (7.1, 10, 0, .005, 0),
    'zombie_villager': (6.75, 48, 2, -.02, 3), 'zombie_nautilus': (6.95, 30, -2, .005, 1),
    'creeper': (2.35, -20, -4, .02, -1), 'charged_creeper': (2.25, -8, -4, .015, 1),
    'slime': (2.4, 5, -6, -.015, 3), 'magma_cube': (2.3, 10, -3, -.02, 2),
    'panda': (2.25, 23, 0, -.01, 2), 'killer_rabbit': (1.95, -12, 4, .055, -1),
    'enderman': (2.55, 0, 5, .005, 0), 'phantom': (2.25, -8, 3, .015, -1),
    'creaking': (2.65, 18, 0, -.035, 1), 'husk': (2.2, 35, -2, -.01, 3),
    'hoglin': (2.55, 18, 2, -.005, 2), 'zoglin': (2.4, -8, 1, .035, 1),
    'camel_husk': (2.85, 5, -5, -.025, 1), 'zombie_horse': (2.5, -18, 0, .04, -1),
}

# Local arena HP budget, attack cadence and per-level coefficients relative to cohort medians.
WEIGHTS = {
    '战士': (1.16, 1.11, .45, 1.10), '坦克': (1.26, .99, .49, .88),
    '刺客': (1.08, 1.18, .38, 1.13), '法师': (1.11, 1.08, .36, .88),
    '射手': (1.04, 1.27, .335, 1.22), '辅助': (1.15, 1.09, .418, .86)
}


def band(values):
    values = sorted(values)
    return [values[round((len(values)-1)*p)] for p in (.1,.5,.9)]


def analyze(archive):
    with ZipFile(archive) as z:
        index = json.loads(z.read('Riot/champion.json'))
        if index['version'] != '16.24.1':
            raise ValueError('Expected the 16.24.1 reference archive')
        groups = defaultdict(list)
        flags = Counter()
        ranges = defaultdict(list)
        for name, row in index['data'].items():
            data = json.loads(z.read('Riot/'+name+'.json'))
            if data['version'] != index['version']:
                raise ValueError(f'{name}: reference version differs from the archive index')
            hero = data['data'][name]
            root = next(thing for key,thing in json.loads(z.read('CD16.24/'+name+'.json')).items()
                        if key.lower() == f'characters/{name}/characterrecords/root'.lower())
            tag = hero['tags'][0]
            stats = dict(hero['stats'])
            # The supplied primary export uses zero for *every* AD growth field.
            if not stats['attackdamageperlevel']:
                flags['zeroADGrowth'] += 1
                stats['attackdamageperlevel'] = root.get('damagePerLevelModifiable',{}).get('baseValue')
                if stats['attackdamageperlevel'] is not None: flags['recoveredADGrowth'] += 1
            if stats['attackrange'] != root['attackRangeModifiable']['baseValue']:
                raise ValueError(f'{name}: reference attack ranges disagree')
            groups[tag].append(stats)
            for spell in hero['spells']:
                flags['spells'] += 1
                reach = spell['range'][0] if spell.get('range') else 0
                if 100 <= reach <= 1800:
                    ranges[tag].append(reach)
                else:
                    flags['excludedRange'] += 1
        summary = {}
        for tag, rows in sorted(groups.items()):
            summary[tag] = dict(n=len(rows), spellSample=len(ranges[tag]), spellRange=band(ranges[tag]))
            for key in ('hp','hpperlevel','attackrange','attackdamage','attackdamageperlevel','attackspeed',
                        'attackspeedperlevel','armor','spellblock','movespeed'):
                summary[tag][key] = band([s[key] for s in rows if s[key] is not None])
        return dict(source=index['version'], heroes=len(index['data']), counts=dict(flags),
                    percentiles=[10,50,90], byPrimaryTag=summary)


def apply(archive, write):
    if write and archive is None:
        raise ValueError('--write requires the original 16.24.1 ZIP')
    report = analyze(archive) if archive else json.loads(REPORT.read_text('utf8'))
    if archive and not write and report != json.loads(REPORT.read_text('utf8')):
        raise ValueError('Reference statistics differ from docs/heroes/reference.json')
    roles = dict(re.findall(r'entry\("(\w+)", new Profile\("([战射刺坦辅法].)·', ROLES.read_text('utf8')))
    professions = {f.stem for f in PROF.glob('*.json')}
    if not KITS.keys() == roles.keys() == professions:
        diff = (KITS.keys() ^ roles.keys()) | (KITS.keys() ^ professions)
        raise ValueError(f'Hero IDs differ between balance data, roles and professions: {sorted(diff)}')
    stale = []
    for key,(distance,hp,ad,tempo,durability) in KITS.items():
        file = PROF/(key+'.json')
        hero = json.loads(file.read_text('utf8'))
        role = roles[key]
        ref = report['byPrimaryTag'][TAGS[role]]
        def mid(name): return ref[name][1]
        life,speed,hp_step,damage_step = WEIGHTS[role]
        stats,growth = hero['stats'],hero['growth']
        original = (stats.copy(), growth.copy(), hero['weapon'].get('range'))
        stats['attack_range'] = distance
        if 'range' in hero['weapon']: hero['weapon']['range'] = distance
        stats['health'] = 5*round((life*mid('hp')+hp)/5)
        stats['attack_damage'] = round(mid('attackdamage')+ad)
        growth['health'] = round(mid('hpperlevel')*hp_step+durability)
        growth['attack_damage'] = round(mid('attackdamageperlevel')*damage_step+ad*.06,2)
        if key != 'pillager':  # magazine, final shot, reload and haste have their own clock
            stats['attack_speed'] = round(mid('attackspeed')*speed+tempo,3)
            growth['attack_speed'] = round(stats['attack_speed']*mid('attackspeedperlevel')*.01,4)
        if original != (stats, growth, hero['weapon'].get('range')):
            stale.append(key)
            if write:
                updated = json.dumps(hero,indent=2,ensure_ascii=False,allow_nan=False)+'\n'
                file.write_text(updated,encoding='utf8',newline='\n')
    if write:
        REPORT.parent.mkdir(parents=True,exist_ok=True)
        REPORT.write_text(json.dumps(report,indent=2)+'\n',encoding='utf8',newline='\n')
    elif stale:
        raise ValueError('Base statistics differ for: '+', '.join(stale))
    print(report['heroes'], 'source heroes', report['counts'], 'checked', len(KITS), 'Fabric heroes')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('archive', type=Path, nargs='?', help='original 16.24.1 ZIP for reference analysis')
    parser.add_argument('--write', action='store_true', help='update reference.json and hero base stats from the ZIP')
    args = parser.parse_args()
    if args.write and not args.archive:
        parser.error('--write requires the original 16.24.1 ZIP')
    apply(args.archive,args.write)
