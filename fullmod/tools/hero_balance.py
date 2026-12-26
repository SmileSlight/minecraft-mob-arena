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
REWORK = SIGNATURES.with_name('SixHeroReworkMechanics.java')
ENGINE_V2 = SIGNATURES.with_name('EngineV2Mechanics.java')
MODULES = {
    'FrostVenomRework': {'stray', 'bogged'},
    'SunPrismRework': {'illusioner', 'parched'},
    'TerrorStormRework': {'creeper', 'charged_creeper'},
}
V2_MODULES = {
    'EngineV2SpatialAnchors': {'shulker', 'guardian', 'blaze', 'creaking', 'wither', 'skeleton', 'piglin'},
    'EngineV2ArtilleryPlanes': {'ghast', 'silverfish', 'vex', 'phantom', 'warden'},
    'EngineV2SquadsBiomes': {'evoker', 'zombie', 'cave_spider', 'drowned', 'husk', 'bee', 'witch'},
    'EngineV2PhysicsBailout': {
        'spider_jockey', 'giant', 'breeze', 'elder_guardian', 'iron_golem',
        'zombie_villager', 'zombie_horse', 'mutant_zombie', 'zoglin', 'killer_rabbit',
        'vindicator', 'skeleton_horse_rider', 'zombie_nautilus', 'piglin_brute',
        'zombified_piglin', 'wither_skeleton', 'magma_cube', 'slime', 'hoglin', 'camel_husk',
    },
}


PASSIVE_ENGINE_EFFECTS = {'split_rebirth'}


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


def registered_types(path):
    registry = re.search(r'EFFECT_TYPES\s*=\s*Set\.of\((.*?)\)\s*;', path.read_text('utf8'), re.S)
    if registry is None:
        raise ValueError(f'Cannot locate {path.stem}.EFFECT_TYPES')
    return set(re.findall(r'"(\w+)"', registry.group(1)))


def switch_routes(source, suffix=r'(?:(\w+)\.)?'):
    # Java switch expressions may group several hero IDs or effect types in one case.
    for labels, module in re.findall(r'case\s+("\w+"(?:\s*,\s*"\w+")*)\s*->\s*' + suffix, source):
        for label in re.findall(r'"(\w+)"', labels):
            yield label, module


def signature_types(rows):
    # The three registries are disjoint. A data-only entry without a live dispatcher is an error.
    original = registered_types(SIGNATURES)
    revised = registered_types(REWORK)
    v2 = registered_types(ENGINE_V2)
    if (original & revised) or (original & v2) or (revised & v2):
        raise ValueError(f'Duplicate effect types across registries')
    legacy = dict(switch_routes(SIGNATURES.read_text('utf8')))
    routers = dict(switch_routes(REWORK.read_text('utf8'), r'(\w+)\.executeEffect\('))
    v2_routers = dict(switch_routes(ENGINE_V2.read_text('utf8'), r'(\w+)\.executeEffect\('))
    handlers = {}
    for module, heroes in MODULES.items():
        for hero in heroes:
            if routers.get(hero) != module:
                raise ValueError(f'{hero}: missing dispatch to {module}.executeEffect')
        source = REWORK.with_name(module + '.java').read_text('utf8')
        handlers[module] = {effect for effect, _ in switch_routes(source)}
    v2_handlers = {}
    for module, heroes in V2_MODULES.items():
        for hero in heroes:
            if v2_routers.get(hero) != module:
                raise ValueError(f'{hero}: missing Engine V2 dispatch to {module}.executeEffect')
        source = ENGINE_V2.with_name(module + '.java').read_text('utf8')
        v2_handlers[module] = {effect for effect, _ in switch_routes(source)}
    declared = set()
    for row in rows:
        hero = row['hero_id']
        for binding in filter(None, row['signature'].split(';')):
            _, effect = binding.split('=')
            declared.add(effect)
            if effect in v2:
                module = v2_routers.get(hero)
                if not module or effect not in v2_handlers[module]:
                    raise ValueError(f'{hero}: {effect} missing from {module} or Engine V2 registry')
            elif hero in routers and effect in revised:
                module = routers[hero]
                if effect not in handlers[module]:
                    raise ValueError(f'{hero}: {effect} missing from {module}')
            elif effect in original and effect in legacy:
                if hero == 'ender_dragon' and legacy[effect] != 'DragonRework':
                    raise ValueError(f'{effect}: missing DragonRework dispatch')
            else:
                raise ValueError(f'{hero}: {effect} missing from any active signature registry or switch')
    if (declared | PASSIVE_ENGINE_EFFECTS) != original | revised | v2:
        raise ValueError(f'Signature registration differs: {sorted((declared | PASSIVE_ENGINE_EFFECTS) ^ (original | revised | v2))}')
    return declared


def check_passive_marks(hero, errors):
    expected = {
        'stray': ('frost_blight', 'stray_blight_v20', 3, 120),
        'bogged': ('bog_venom', 'bogged_venom_v20', 5, 110),
        'illusioner': ('martial_poise', 'illusion_spear_v20', 20, 90),
        'charged_creeper': ('relentless_storm', 'volicreeper_storm_v20', 5, 110),
    }
    if hero['id'] not in expected:
        return
    skill, key, cap, duration = expected[hero['id']]
    passive = hero['skills'].get(skill, {})
    status = json.loads((PROF.parent / 'statuses' / f'{key}.json').read_text('utf8'))
    target = 'self' if hero['id'] == 'charged_creeper' else 'target'
    marks = [e.get('duration') for e in passive.get('effects', [])
             if e['type'] == 'buff' and e.get('key') == key and e.get('target') == target]
    if (passive.get('trigger') != 'attack' or not passive.get('hostileTrigger')
            or marks != [duration] or status.get('maxStacks') != cap or status.get('duration') != duration):
        errors.append(f'{skill}: expected an attack mark {key} with {cap} stacks for {duration} ticks')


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
        check_passive_marks(hero, errors)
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
