"""Check Fabric stats, growth, resources, weapon ranges, radii, roles and signatures.

hero_balance.csv is the independent design baseline. Edit its affected rows
alongside intentional changes to professions or HeroRoles. The signature column
lists skill_id=effect_type pairs separated by semicolons. Range and regeneration
are configured values, before form, item or match-specific modifiers. The optional
external 16.24.1 archive only verifies or refreshes reference.json, never playable data.
"""
from collections import Counter, defaultdict
from pathlib import Path
import argparse
import csv
import json
import re
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
PROF = ROOT / 'src/main/resources/data/mobarena/mobarena/professions'
ROLES = ROOT / 'src/main/java/dev/mobarena/fullmod/match/HeroRoles.java'
SIGNATURES = ROOT / 'src/main/java/dev/mobarena/fullmod/server/V19SignatureMechanics.java'
REPORT = ROOT.parent / 'docs/heroes/reference.json'
BASELINE = Path(__file__).with_suffix('.csv')
MODULES = {
    'MarksmanRework': {'illusioner', 'bogged', 'parched'},
    'DragonRework': {'ender_dragon'},
    'CreeperRework': {'creeper', 'charged_creeper'},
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


def signature_types(rows):
    # Check both the declaration and the runtime dispatch. An unregistered effect
    # must not disappear silently from both sides of the per-hero comparison.
    source = SIGNATURES.read_text('utf8')
    registry = re.search(r'EFFECT_TYPES\s*=\s*Set\.of\((.*?)\)\s*;', source, re.S)
    if registry is None:
        raise ValueError('Cannot locate V19SignatureMechanics.EFFECT_TYPES')
    registered = set(re.findall(r'"(\w+)"', registry.group(1)))
    declared = set()
    routes = {}
    for row in rows:
        for binding in filter(None, row['signature'].split(';')):
            _, effect = binding.split('=')
            declared.add(effect)
            # Both Spider and Illusioner use the original shared decoy handler.
            for module, ids in MODULES.items():
                if row['hero_id'] in ids and effect != 'swap_decoy':
                    routes[effect] = module
    dispatch = dict(re.findall(r'case\s+"(\w+)"\s*->\s*(?:(\w+)\.)?', source))
    missing = declared - dispatch.keys()
    if declared != registered or missing:
        raise ValueError(f'Signature registration differs: {sorted(declared ^ registered)}; '
                         f'missing cases: {sorted(missing)}')
    for effect, module in routes.items():
        if dispatch[effect] != module:
            raise ValueError(f'{effect}: expected dispatch to {module}, got {dispatch[effect]!r}')
    return registered


def check_frost(hero, errors):
    # Frost is a regular buff, not a signature effect. E applies it along its path.
    for skill, stacks in (('fletch', 2), ('snowshoe', 1), ('thaw', 1)):
        data = hero['skills'][skill]
        scope = data.get('motionEffect', {}) if skill == 'snowshoe' else data
        applied = [effect.get('stacks', 1) for effect in scope.get('effects', [])
                   if effect['type'] == 'buff' and effect.get('key') == 'stray_frost_v19'
                   and effect.get('target') == 'enemy']
        if applied != [stacks]:
            errors.append(f'stray.{skill}: expected one frost effect with {stacks} stacks, got {applied}')


def check_heroes():
    with BASELINE.open(encoding='utf-8-sig', newline='') as stream:
        rows = list(csv.DictReader(stream))
    baseline = {row['hero_id']: row for row in rows}
    if not baseline or len(rows) != len(baseline):
        raise ValueError('Empty or duplicated hero IDs in hero_balance.csv')
    signatures = signature_types(rows)
    profiles = re.findall(
        r'entry\("([a-z_0-9]+)",\s*new Profile\("([^"]+)",\s*"[^"]+",\s*([^)]+)\)\)',
        ROLES.read_text('utf8'))
    roles = {key: (role, '/'.join(re.findall(r'"(\w+)"', lanes))) for key, role, lanes in profiles}
    professions = {f.stem for f in PROF.glob('*.json')}
    if len(roles) != len(profiles):
        raise ValueError('Duplicate IDs in HeroRoles')
    if not baseline.keys() == roles.keys() == professions:
        diff = (baseline.keys() ^ roles.keys()) | (baseline.keys() ^ professions)
        raise ValueError(f'Hero IDs differ between balance data, roles and professions: {sorted(diff)}')

    errors = []
    for key, row in baseline.items():
        hero = json.loads((PROF / f'{key}.json').read_text('utf8'))
        if key == 'stray':
            check_frost(hero, errors)
        role, lanes = roles[key]
        actual = dict(hero_id=hero['id'], name=hero['name'], role=role, lanes=lanes,
                      mode=hero['weapon']['mode'], projectileSpeed=hero['weapon'].get('projectileSpeed'))
        actual['signature'] = ';'.join(sorted(
            f"{skill_id}={effect['type']}" for skill_id, skill in hero['skills'].items()
            for effect in skill['effects'] if effect['type'] in signatures)) or None
        for category in ('stats', 'growth', 'resource', 'combatRadii'):
            actual.update({f'{category}.{field}': value for field, value in hero[category].items()})
        if hero['weapon'].get('range') != hero['stats']['attack_range']:
            errors.append(f'{key}: weapon.range differs from stats.attack_range')
        for field in sorted(row.keys() | actual.keys()):
            expected = row.get(field) or None
            value = actual.get(field)
            if expected is not None and isinstance(value, (int, float)):
                expected = float(expected)
            if value != expected:
                errors.append(f'{key}.{field}: {value!r} (expected {expected!r})')
    if errors:
        raise ValueError('Fabric balance differs from the design baseline:\n' + '\n'.join(errors))
    return len(baseline)


def apply(archive, write):
    if write and archive is None:
        raise ValueError('--write requires the original 16.24.1 ZIP')
    count = check_heroes()
    report = analyze(archive) if archive else json.loads(REPORT.read_text('utf8'))
    if write:
        REPORT.write_text(json.dumps(report, indent=2) + '\n', encoding='utf8', newline='\n')
    elif archive and report != json.loads(REPORT.read_text('utf8')):
        raise ValueError('Reference statistics differ from docs/heroes/reference.json')
    print(report['heroes'], 'source heroes', report['counts'], 'checked', count, 'Fabric heroes')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('archive', type=Path, nargs='?', help='original 16.24.1 ZIP for reference analysis')
    parser.add_argument('--write', action='store_true', help='update only the external statistics in reference.json')
    args = parser.parse_args()
    if args.write and not args.archive:
        parser.error('--write requires the original 16.24.1 ZIP')
    apply(args.archive,args.write)
