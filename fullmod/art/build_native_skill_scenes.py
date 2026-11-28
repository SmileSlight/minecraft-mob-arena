"""Compile and audit the explicit per-skill native scenes without starting Minecraft."""

import argparse
import hashlib
import json
import math
from collections import Counter
from pathlib import Path

import vfx_scenes_01_11
import vfx_scenes_12_22
import vfx_scenes_23_33
import v7_vfx_scene_registry
import v8_skill_scenes
import v9_skill_scenes
import bee_sting_scene
from vfx_scene_primitives import MATERIALS, MOTIONS, STAGES
from vfx_shared_scenes import shields, status


ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / 'fullmod/src/main/resources'
CATALOG = RES / 'data/mobarena/mobarena/catalog/default.json'
OUTPUT = RES / 'assets/mobarena/native_skill_scenes.json'
REPORT = ROOT / 'fullmod/art/native_skill_scenes_report.json'
COVERAGE = ROOT / 'docs/skill-vfx-coverage.zh-CN.md'
AUTHORS = (vfx_scenes_01_11, vfx_scenes_12_22, vfx_scenes_23_33)
REFERENCE_ROOTS = (ROOT / 'docs/art-concepts/skill-vfx', ROOT / 'docs/art-concepts-v7-monsters/skill-vfx',
                   ROOT / v8_skill_scenes.V8_REF, ROOT / 'docs/design-bundles/bee-sting/art-concepts-v8-updates')
SPACES = {'unit', 'actor', 'target', 'fit', 'field', 'ground', 'path', 'link', 'terrain'}
KINDS = {'box', 'shard', 'spike', 'sphere', 'ring', 'arc', 'line', 'tube'}
MAX_LAYER_FACES = 1536
MAX_STAGE_FACES = 2048

OBJECTS = {
    'tear': {'hero': 'ghast', 'skill': 'tear', 'stage': 'projectile'},
    'feint': {'hero': 'ghast', 'skill': 'feint', 'stage': 'projectile'},
    'salvo': {'hero': 'ghast', 'skill': 'salvo', 'stage': 'projectile'},
    'bank': {'hero': 'slime', 'skill': 'bank_shot', 'stage': 'projectile'},
    'blob': {'hero': 'slime', 'skill': 'molt', 'stage': 'field'},
    'hop_blob': {'hero': 'slime', 'skill': 'molt', 'stage': 'field'},
    'pad': {'hero': 'slime', 'skill': 'springboard', 'stage': 'field'},
}

# Repeated semantic names intentionally share a contact effect, with species-specific overrides.
VISUALS = {
    'bone_sparks': ('skeleton', 'notch'), 'bone_flight': ('skeleton', 'shaft'),
    'bone_splinter_glint_060': ('skeleton', 'draw'), 'fuse_spark': ('creeper', 'spark'),
    'powder_blast': ('creeper', 'overload'), 'blaze_hit': ('blaze', 'cage'),
    'drowned_hit': ('drowned', 'drowned_tide_v6'), 'ocean_ring': ('elder_guardian', 'spines'),
    'prism_ray': ('elder_guardian', 'ray'), 'ender_mark': ('ender_dragon', 'breath'),
    'ender_ring': ('ender_dragon', 'sweep'), 'enderman_cargo_060': ('enderman', 'hurl'),
    'enderman_offense_060': ('enderman', 'afterimage'), 'rot_bite': ('zombie', 'lunge'),
    'horde_call': ('zombie', 'ironhide'), 'piglin_bolt_060': ('piglin', 'bolt'),
    'piglin_warrant_060': ('piglin', 'warrant'), 'piglin_purse_060': ('piglin', 'payout'),
    'silverfish_hit': ('silverfish', 'sidetrack'), 'sculk_wave': ('warden', 'tap'),
    'sonic_trace': ('warden', 'sonic'), 'black_bloom': ('wither', 'skull'),
    'crown_chord': ('wither', 'ward'),
    'pillager_scatter_hit': ('pillager', 'magazine'),
    'pillager_finale_blast': ('pillager', 'magazine'),
}
VISUAL_OVERRIDES = {
    'fuse_spark': {'charged_creeper': 'defuse'},
    'powder_blast': {'charged_creeper': 'overload'},
    'bone_sparks': {'skeleton_horse_rider': 'sidestep'},
}
# These keys are dispatched by PillagerRuntime / the weapon contact pipeline rather than effect arrays.
RUNTIME_VISUALS = {
    'pillager_scatter_hit': {'hero': 'pillager', 'skill': 'magazine', 'stage': 'impact', 'empowered': False},
    'pillager_finale_blast': {'hero': 'pillager', 'skill': 'magazine', 'stage': 'impact', 'empowered': True},
}


def stable(value):
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(',', ':'), allow_nan=False)


def sha(value):
    return hashlib.sha256(value).hexdigest()


def walk(value):
    if isinstance(value, dict):
        yield value
        for child in value.values():
            yield from walk(child)
    elif isinstance(value, list):
        for child in value:
            yield from walk(child)


def finite(value, where):
    if isinstance(value, dict):
        for key, child in value.items():
            finite(child, f'{where}.{key}')
    elif isinstance(value, list):
        for index, child in enumerate(value):
            finite(child, f'{where}[{index}]')
    elif isinstance(value, (int, float)) and not isinstance(value, bool):
        if not math.isfinite(value) or abs(value) > 10000:
            raise ValueError(f'{where}: nonfinite or unbounded number {value}')


def structure(value):
    """Mirror NativeSceneSchema's complete-resource node/depth limits before publishing."""
    nodes = depth = 0
    pending = [(value, 0)]
    while pending:
        item, level = pending.pop()
        nodes += 1
        depth = max(depth, level)
        if item is None or nodes > 500000 or level > 24:
            raise ValueError('Native scene resource exceeds runtime structure limits')
        if isinstance(item, (dict, list)):
            if len(item) > 4096:
                raise ValueError('Native scene collection exceeds runtime structure limits')
            pending.extend((child, level + 1) for child in (item.values() if isinstance(item, dict) else item))
    return nodes, depth


def vector(value, where, positive=False):
    if not isinstance(value, list) or len(value) != 3:
        raise ValueError(f'{where}: expected three coordinates')
    for number in value:
        if not isinstance(number, (int, float)) or isinstance(number, bool) or not math.isfinite(number) or abs(number) > 64:
            raise ValueError(f'{where}: invalid coordinate {number}')
        if positive and number <= 0:
            raise ValueError(f'{where}: size must be positive')


def rotation(value, where):
    """Match NativeSceneSchema's degree bound, separately from world-space vectors."""
    if not isinstance(value, (list, tuple)) or len(value) != 3:
        raise ValueError(f'{where}: expected three degree angles')
    for number in value:
        if not isinstance(number, (int, float)) or isinstance(number, bool) or not math.isfinite(number) or abs(number) > 720:
            raise ValueError(f'{where}: degree angle exceeds runtime bounds: {number}')


def faces(part):
    kind = part['kind']
    if kind == 'box':
        return 6
    if kind == 'shard':
        return 8
    if kind == 'spike':
        return 4
    if kind in {'ring', 'arc'}:
        return part.get('segments', 24)
    if kind == 'sphere':
        return part.get('segments', 12) * part.get('rings', 6)
    return (len(part['points']) - 1) * (4 if kind == 'tube' else 2)


def validate_scene(value, where, buffs):
    finite(value, where)
    visual = value.get('visual', {})
    if not isinstance(visual, dict) or set(visual) - {'castTicks', 'impactTicks', 'fieldTailTicks', 'tailHold', 'particles', 'layered', 'groundFx'}:
        raise ValueError(f'{where}: unknown visual lifetime fields')
    roles = {'attack', 'control', 'benefit'}
    ground = visual.get('groundFx')
    if ground is not None:
        if (not isinstance(ground, dict) or ground.get('role') not in roles
                or ground.get('socket') not in {'mouth','eye','tail','claw','weapon','core','feet','body','wing'}
                or ground.get('pattern') not in {'ripple','hex','fracture','weave','current','ember'}
                or ground.get('budget') not in {24, 48}):
            raise ValueError(f'{where}: invalid ground effect role, origin, pattern or particle budget')
        for role in roles:
            color = ground.get(role)
            if not isinstance(color, str) or len(color) != 7 or color[0] != '#' or any(c not in '0123456789abcdefABCDEF' for c in color[1:]):
                raise ValueError(f'{where}: invalid {role} ground effect color')
    if 'layered' in visual and not isinstance(visual['layered'], bool):
        raise ValueError(f'{where}: layered must be a boolean')
    for key, maximum in (('castTicks',80), ('impactTicks',80), ('fieldTailTicks',40)):
        if key in visual and (not isinstance(visual[key], int) or not 0 <= visual[key] <= maximum):
            raise ValueError(f'{where}: invalid cosmetic {key}')
    if not 0 <= visual.get('tailHold',.35) <= .8:
        raise ValueError(f'{where}: invalid cosmetic hold fraction')
    for stage, accent in visual.get('particles', {}).items():
        if stage not in {'cast','impact','projectile','field','residue'} or not isinstance(accent,dict) or accent.get('type') not in {
                'ash','smoke','flame','electric','snow','splash','crit','spore','soul','cloud',
                'wax','honey','slime','dragon_breath','bubble_pop'}:
            raise ValueError(f'{where}: invalid bounded particle accent')
        if not isinstance(accent.get('count'),int) or not 0 <= accent['count'] <= 12:
            raise ValueError(f'{where}: particle accent exceeds per-event budget')
    if value.get('hidden'):
        if value.get('stages'):
            raise ValueError(f'{where}: concealed/form status may not have visible layers')
        return {stage: {'layers': 0, 'parts': 0, 'faces': 0} for stage in STAGES}
    reference = ROOT / value.get('reference', '')
    if not reference.is_file() or not any(reference.resolve().is_relative_to(root.resolve()) for root in REFERENCE_ROOTS):
        raise ValueError(f'{where}: missing or unsafe reference {reference}')
    if not value.get('features') or any(not isinstance(text, str) or not text for text in value['features']):
        raise ValueError(f'{where}: missing scene intent')
    if set(value.get('stages', {})) != set(STAGES):
        raise ValueError(f'{where}: stages must explicitly enumerate {STAGES}')
    result = {}
    for stage, layers in value['stages'].items():
        if not isinstance(layers, list) or len(layers) > 12:
            raise ValueError(f'{where}.{stage}: invalid layer count')
        identities = set()
        primitive_count = face_count = 0
        for item in layers:
            name = item.get('id', '')
            if item.get('role', 'attack') not in roles or not isinstance(item.get('sourceSocket', False), bool):
                raise ValueError(f'{where}.{name}: invalid semantic layer role or source socket flag')
            if not name or name in identities:
                raise ValueError(f'{where}.{stage}: missing/duplicate layer ID {name}')
            identities.add(name)
            if item.get('motion') not in MOTIONS or item.get('space') not in SPACES:
                raise ValueError(f'{where}.{name}: unsupported motion or coordinate space')
            if item.get('axis', 'y') not in {'x', 'y', 'z'}:
                raise ValueError(f'{where}.{name}: unsupported spin axis')
            if 'whenEmpowered' in item and not isinstance(item['whenEmpowered'], bool):
                raise ValueError(f'{where}.{name}: whenEmpowered must be a server-flag boolean')
            if item.get('whenBuff') and item['whenBuff'] not in buffs:
                raise ValueError(f'{where}.{name}: unknown exact status ID {item["whenBuff"]}')
            if item.get('whenConsumedBuff') and item['whenConsumedBuff'] not in buffs:
                raise ValueError(f'{where}.{name}: unknown consumed status ID {item["whenConsumedBuff"]}')
            vector(item.get('scale', []), f'{where}.{name}.scale', positive=True)
            vector(item.get('offset', []), f'{where}.{name}.offset')
            if 'rotation' in item:
                rotation(item['rotation'], f'{where}.{name}.rotation')
            if not 0 <= item.get('alpha', -1) <= 1 or item.get('speed', 0) < 0:
                raise ValueError(f'{where}.{name}: invalid alpha/speed')
            if not 0 <= item.get('delay', -1) < 1 or not 0 < item.get('duration', -1) <= 1.001:
                raise ValueError(f'{where}.{name}: invalid normalized timing')
            if item['delay'] + item['duration'] > 1.001:
                raise ValueError(f'{where}.{name}: stage timing exceeds lease')
            mesh = item.get('mesh', [])
            if not mesh or len(mesh) > 256:
                raise ValueError(f'{where}.{name}: missing/oversized primitive list')
            layer_faces = 0
            for part_index, part in enumerate(mesh):
                if part.get('kind') not in KINDS or part.get('material') not in MATERIALS:
                    raise ValueError(f'{where}.{name}: unsupported primitive/material')
                color = part.get('color', '')
                if len(color) != 7 or color[0] != '#' or any(c not in '0123456789abcdefABCDEF' for c in color[1:]):
                    raise ValueError(f'{where}.{name}: invalid RGB color')
                if not 0 <= part.get('alpha', -1) <= 1:
                    raise ValueError(f'{where}.{name}: invalid primitive alpha')
                if 'rotation' in part:
                    rotation(part['rotation'], f'{where}.{name}.mesh[{part_index}].rotation')
                if part['kind'] in {'box', 'shard', 'spike'}:
                    vector(part.get('size', []), f'{where}.{name}.size', positive=True)
                    vector(part.get('center', []), f'{where}.{name}.center')
                if part['kind'] in {'sphere', 'ring', 'arc'}:
                    if not 0 < part.get('radius', 0) <= 64:
                        raise ValueError(f'{where}.{name}: invalid radius')
                    vector(part.get('center', []), f'{where}.{name}.center')
                    count = part.get('segments', 24 if part['kind'] != 'sphere' else 12)
                    low, high = (4, 24) if part['kind'] == 'sphere' else (3, 64)
                    if not isinstance(count, int) or not low <= count <= high:
                        raise ValueError(f'{where}.{name}: segment count exceeds native budget')
                    if part['kind'] == 'sphere' and not 3 <= part.get('rings', 6) <= 12:
                        raise ValueError(f'{where}.{name}: invalid sphere rings')
                if part['kind'] in {'ring', 'arc'} and not 0 < part.get('width', 0) <= part['radius']:
                    raise ValueError(f'{where}.{name}: annulus would invert its inner radius')
                if part['kind'] in {'line', 'tube'}:
                    if not 2 <= len(part.get('points', [])) <= 128 or not 0 < part.get('width', 0) <= 4:
                        raise ValueError(f'{where}.{name}: invalid polyline')
                    for point in part['points']:
                        vector(point, f'{where}.{name}.point')
                layer_faces += faces(part)
            if layer_faces > MAX_LAYER_FACES:
                raise ValueError(f'{where}.{name}: {layer_faces} faces exceed {MAX_LAYER_FACES}')
            face_count += layer_faces
            primitive_count += len(mesh)
        if face_count > MAX_STAGE_FACES:
            raise ValueError(f'{where}.{stage}: {face_count} faces exceed {MAX_STAGE_FACES}')
        result[stage] = {'layers': len(layers), 'parts': primitive_count, 'faces': face_count}
    return result


def build(catalog=None, *, fingerprints=True):
    """Compose in memory. Source review can omit fingerprints without publishing."""
    if catalog is None:
        catalog = json.loads(CATALOG.read_text(encoding='utf-8'))
    fingerprint = sha if fingerprints else lambda value: None
    v8 = catalog.get('designVersion', 0) >= 8
    v9 = catalog.get('designVersion', 0) >= 9
    overlay = v9_skill_scenes if v9 else v8_skill_scenes
    heroes, buffs = catalog['professions'], catalog['buffs']
    owners = {}
    for author in AUTHORS:
        for hero in author.HEROES:
            if hero in owners:
                raise ValueError(f'Duplicate author for {hero}')
            owners[hero] = author
    legacy_owners = owners.copy()
    for hero in v7_vfx_scene_registry.HEROES:
        owners[hero] = v7_vfx_scene_registry
    expected_heroes = overlay.HEROES if v8 else set(owners)
    if set(heroes) != set(expected_heroes):
        raise ValueError(f'Explicit active native-scene authors differ from catalog: {set(expected_heroes) ^ set(heroes)}')
    output = {'schema': 1, 'units': 'meters', 'stages': list(STAGES),
              'budgets': {'layerFaces': MAX_LAYER_FACES, 'nearSceneFaces': MAX_STAGE_FACES, 'frameFaces': 8192},
              'skills': {}, 'statuses': {}, 'shields': shields(), 'heroShields': v7_vfx_scene_registry.shield_overrides(),
              'objects': OBJECTS, 'visuals': {}}
    if v8:
        output['shields'] = overlay.shared_shields(output['shields'])
        output['heroShields'] = overlay.shield_overrides(heroes, output['heroShields'], output['shields'])
    rows = []
    reference_hashes = {}
    object_sources = {}
    visual_sources = {}
    geometry_identities = set()
    for hero, definition in sorted(heroes.items()):
        author = overlay if v8 else owners[hero]
        output['skills'][hero] = {skill: author.build(hero, skill, rule)
                                 for skill, rule in definition['skills'].items()}
    for key, rule in buffs.items():
        output['statuses'][key] = v7_vfx_scene_registry.status(key, rule) or status(key, rule)
        if v8:
            output['statuses'][key] = overlay.status(key, rule, output['statuses'][key])
        if rule.get('privateMark') or rule.get('kind') in {'mark', 'debuff'} and rule.get('maxStacks', 1) > 1:
            output['statuses'][key]['casterOnlyStacks'] = True
    if v9:
        import page_timing_fx_a, page_timing_fx_b, page_timing_fx_c, page_timing_fx_d
        for author in (page_timing_fx_a, page_timing_fx_b, page_timing_fx_c, page_timing_fx_d):
            author.apply(output, catalog)
    for hero, definition in sorted(heroes.items()):
        for skill, rule in definition['skills'].items():
            value = output['skills'][hero][skill]
            if not v8 and hero in v7_vfx_scene_registry.HEROES and hero in legacy_owners:
                legacy = legacy_owners[hero].build(hero, skill, rule)
                if stable(value['stages']) == stable(legacy['stages']):
                    raise ValueError(f'{hero}.{skill}: v7 requires authored stage geometry, not a reference-only replacement')
            if rule.get('area', {}).get('shape') == 'ring':
                for stage in ('warning', 'field'):
                    for item in value['stages'][stage]:
                        if item['space'] in {'fit', 'field', 'ground', 'path'} and any(
                                part['kind'] in {'ring', 'arc'} for part in item['mesh']):
                            item['boundary'] = True
            stats = validate_scene(value, f'{hero}.{skill}', buffs)
            impact_only = v9 and value.get('impactOnly') is True and rule.get('slot',0) == 0 and rule.get('trigger') not in {'cast','variant'}
            if not value.get('hidden') and (not value['stages']['impact'] or not value['stages']['cast'] and not impact_only):
                raise ValueError(f'{hero}.{skill}: explicit cast and contact stages are required')
            if rule.get('area', {}).get('delay', 0) > 0 and not value['stages']['warning']:
                raise ValueError(f'{hero}.{skill}: delayed damage needs a public warning')
            output['skills'][hero][skill] = value
            ref = value['reference']
            reference_hashes[ref] = fingerprint((ROOT / ref).read_bytes())
            geometry = [[item['mesh'] for item in value['stages'].get(stage, [])] for stage in STAGES]
            geometry_identities.add(stable(geometry))
            rows.append({'hero': hero, 'heroName': definition.get('name', hero), 'skill': skill,
                         'skillName': rule.get('name', skill), 'slot': rule.get('slot', 0),
                         'trigger': rule.get('trigger', ''), 'reference': ref, 'features': value['features'],
                         'author': overlay.__name__ if v8 else v7_vfx_scene_registry.author_name(hero) if hero in v7_vfx_scene_registry.HEROES else owners[hero].__name__,
                         'edition': 'v9' if v9 else 'v8' if v8 else 'v7' if hero in v7_vfx_scene_registry.HEROES else 'v6',
                         'stages': stats, 'geometrySha256': fingerprint(stable(geometry).encode())})
            for effect in walk(rule):
                if effect.get('type') == 'object':
                    object_sources.setdefault(effect['key'], []).append([hero, skill])
                if effect.get('type') == 'visual':
                    visual_sources.setdefault(effect['key'], []).append([hero, skill])
        try:
            (overlay if v8 else owners[hero]).build(hero, '__unknown_skill__', {})
        except KeyError:
            pass
        else:
            raise ValueError(f'{hero}: unknown skills silently fall back')
    if not v8 and sum(len(value) for value in output['skills'].values()) != 210:
        raise ValueError('Expected all 210 current records, including automatic and alternate skills')
    runtime_visuals = {key: dict(binding) for key, binding in RUNTIME_VISUALS.items()}
    if v8:
        runtime_visuals['pillager_scatter_hit']['skill'] = 'powder_bolt'
        runtime_visuals['pillager_finale_blast']['skill'] = 'curtain_salvo'
    for key, binding in runtime_visuals.items():
        if key not in catalog.get('visuals', {}):
            raise ValueError(f'Runtime semantic visual is missing from catalog: {key}')
        visual_sources.setdefault(key, []).append([binding['hero'], binding['skill']])
    object_bindings = {key: value for key, value in OBJECTS.items() if not v8 or key in object_sources}
    if v8:
        object_bindings = overlay.object_bindings(heroes, object_bindings)
    visual_bindings = {key: value for key, value in VISUALS.items() if not v8 or key in visual_sources}
    output['objects'] = object_bindings
    if set(object_sources) != set(object_bindings) or set(visual_sources) != set(visual_bindings):
        raise ValueError(f'Unbound object/visual keys: objects={set(object_sources) ^ set(OBJECTS)}, visuals={set(visual_sources) ^ set(VISUALS)}')
    for key, (hero, skill) in visual_bindings.items():
        binding = runtime_visuals.get(key, {'hero': hero, 'skill': skill, 'stage': 'impact'}).copy()
        if key in VISUAL_OVERRIDES:
            binding['byHero'] = {actor: {'hero': actor, 'skill': alternate, 'stage': 'impact'}
                                 for actor, alternate in VISUAL_OVERRIDES[key].items()}
        output['visuals'][key] = binding
    for key in buffs:
        validate_scene(output['statuses'][key], f'status.{key}', buffs)
        if not output['statuses'][key].get('hidden'):
            ref = output['statuses'][key]['reference']
            reference_hashes[ref] = fingerprint((ROOT / ref).read_bytes())
    for key, value in output['shields'].items():
        validate_scene(value, f'shield.{key}', buffs)
        ref = value['reference']
        reference_hashes[ref] = fingerprint((ROOT / ref).read_bytes())
    actual_shields = {(hero, effect.get('shieldType', 'universal'))
                      for hero in (heroes if v8 else v7_vfx_scene_registry.HEROES) for rule in heroes[hero]['skills'].values()
                      for effect in walk(rule) if effect.get('type') == 'shield'}
    authored_shields = {(hero, kind) for hero, scenes in output['heroShields'].items() for kind in scenes}
    if actual_shields != authored_shields:
        raise ValueError(f'v7 actual shield source types differ from authored leases: {actual_shields ^ authored_shields}')
    for hero, scenes in output['heroShields'].items():
        for kind, value in scenes.items():
            if kind not in output['shields']:
                raise ValueError(f'{hero}: unknown shield type {kind}')
            validate_scene(value, f'heroShield.{hero}.{kind}', buffs)
            if not value['stages']['field']:
                raise ValueError(f'heroShield.{hero}.{kind}: a real shield lease requires field geometry')
            ref = value['reference']
            reference_hashes[ref] = fingerprint((ROOT / ref).read_bytes())
    for group in ('objects', 'visuals'):
        for key, binding in output[group].items():
            for entry in [binding, *binding.get('byHero', {}).values()]:
                profile = output['skills'][entry['hero']][entry['skill']]
                if not profile['stages'][entry['stage']]:
                    raise ValueError(f'{group}.{key}: bound stage is empty')
    node_count, depth = structure(output)
    scene_bytes = (stable(output) + '\n').encode('utf-8')
    if len(scene_bytes) > 8 * 1024 * 1024:
        raise ValueError('Native scene output exceeds the runtime 8 MiB load limit')
    report = {'schema': 1, 'audit': 'source_geometry_and_reference_coverage_only',
              'designVersion': catalog.get('designVersion', 7), 'fingerprintsComputed': fingerprints,
              'heroes': len(heroes), 'skillRecords': len(rows), 'statuses': len(buffs),
              'v7Heroes': len(v7_vfx_scene_registry.HEROES), 'v7SkillRecords': sum(row['edition'] == 'v7' for row in rows),
              'v7AuthorCheck': 'strict_original_reference_and_changed_authored_stages',
              'sceneBytes': len(scene_bytes),
              'structureNodes': node_count, 'structureDepth': depth,
              'hiddenStatuses': sum(value.get('hidden', False) for value in output['statuses'].values()),
              'privateStackStatuses': sum(value.get('casterOnlyStacks', False) for value in output['statuses'].values()),
              'shields': len(output['shields']), 'objects': len(object_bindings), 'semanticVisuals': len(visual_bindings),
              'heroShieldScenes': len(authored_shields),
              'uniqueSkillGeometries': len(geometry_identities),
              'maxLayerFaces': max(faces_total(item) for value in output['skills'].values() for scene_value in value.values()
                                   for layers in scene_value['stages'].values() for item in layers),
              'maxStageFaces': max(stats['faces'] for row in rows for stats in row['stages'].values()),
              'catalogSha256': fingerprint(stable(catalog).encode()) if v8 else fingerprint(CATALOG.read_bytes()), 'referenceSha256': reference_hashes,
              'objectSources': object_sources, 'visualSources': visual_sources,
              'runtimeVisualSources': {key: {**binding,
                  'sourceClass': 'dev/mobarena/fullmod/server/PillagerRuntime.class',
                  'dispatch': 'visual:' + key} for key, binding in runtime_visuals.items()},
              'skills': rows,
              'runtimeValidation': 'not_performed', 'imageFidelityAcceptance': 'requires_in_game_reference_comparison'}
    report['sceneSha256'] = fingerprint(scene_bytes)
    return output, report, coverage(report)


def faces_total(item):
    return sum(faces(part) for part in item['mesh'])


def coverage(report):
    lines = ['# 逐技能 VFX 静态覆盖', '',
             '由 `python3 fullmod/art/build_native_skill_scenes.py` 生成；`--check` 只读比对。', '',
             f'{report["heroes"]} 英雄、{report["skillRecords"]} 条技能记录、{report["statuses"]} 状态、{report["shields"]} 类真实防护外观、{report["objects"]} 类真实对象、{report["semanticVisuals"]} 个语义特效键。',
             (f'Design v{report.get("designVersion",8)} 全{report["heroes"]}位使用按真实新规则裁定阶段的overlay；具象材质主效、实际区域/弹体与独立视觉寿命分开，取消的护盾、分身、召唤及多余位移外观移除。'
              if report.get('designVersion',7)>=8 else
              f'其中19位怪物重制与第34英雄掠夺者共{report["v7Heroes"]}位、{report["v7SkillRecords"]}条技能使用v7作者场景；严格核对原图路径与独立阶段构造，未变更英雄保留v6作者。'),
             f'{report["heroShieldScenes"]}份怪物专属护盾租约场景读取真实护盾来源英雄，友方受盾者也保留来源轮廓；六类共享母板保留兼容回退。',
             f'完整阶段几何摘要有 {report["uniqueSkillGeometries"]} 组，单层最多 {report["maxLayerFaces"]} 面，单阶段最多 {report["maxStageFaces"]} 面。', '',
             '本报告仅证明源码构造、精确 ID、阶段、参考资产与预算闭合，不证明 Minecraft Shader、多人可读性、帧率或图片逐像素还原。',
             '自动记录可以显式复用本技能阶段；未知技能必须拒绝，不能按槽位回退为通用碎片。', '',
             '阶段缩写：前=windup，警=warning，放=cast，弹=projectile，域=field，击=impact。数值是原生四边形面数，不是世界实体数。']
    current = None
    for row in report['skills']:
        if row['hero'] != current:
            current = row['hero']
            lines += ['', f'## {row["heroName"]} `{current}`', '',
                      f'[四维参考板]({row["reference"].removeprefix("docs/")})', '',
                      '| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |',
                      '| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |']
        values = ' | '.join(str(row['stages'][stage]['faces']) for stage in STAGES)
        lines.append(f'| {row["skillName"]} `{row["skill"]}` | {row["slot"]} / {row["trigger"]} | {values} |')
    lines += ['', '## 运行时边界', '',
              '- 持续区域读取 `ClientRegions.Sample` 的实际中心、目标、朝向、年龄、蓄力倍率、拖线长度和引导时序。',
              '- 掠夺者每支散矢、礼炮和架炮弹读取独立真实弹道租约；Q火药轨只使用实际撞墙/终点裁定后的起终点与长度，按实际3/12tick引信切换预警和燃爆。终章几何只接受服务端强化旗标。',
              '- 弹体、拾取胶块和弹垫读取 `ClientObjects.Sample` 的实际运动段，不创建虚构命中或伤害。',
              '- 命中独立保留每个确认落点；条件特效读取服务端确认的目标和层数，不猜附近敌人。',
              '- 敌方叠层标记只读取服务端发给施加者本人的 PrivateMarks；其他视角不显示圈环或计数，受术者自己的 Debuff UI 保留真实层数与时间。',
              '- 环形区域的预警与持续边界不随装饰脉冲缩放；真实地形单元在绘制前复核仍存在。',
              '- 隐身、伪装和形态状态不添加泄露位置的环；护盾与 Buff 租约结束、换职、重载和换世界必须清理。',
              '- 实机及多人验收仍须另行安排，不接受 EULA、不启动游戏、不把历史 beta.8 截图计入本批。', '']
    return '\n'.join(lines)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='audit and compare outputs without writing')
    parser.add_argument('--skip-fingerprints', action='store_true',
                        help='generate normally without computing catalog, geometry or reference fingerprints')
    args = parser.parse_args()
    output, report, markdown = build(fingerprints=not args.skip_fingerprints)
    products = {OUTPUT: stable(output) + '\n', REPORT: json.dumps(report, ensure_ascii=False, indent=2, allow_nan=False) + '\n', COVERAGE: markdown}
    tile = RES / 'assets/mobarena/textures/effect/honeycomb_tile.png'
    tile_bytes = bee_sting_scene.honeycomb_tile()
    if args.check:
        stale = [str(path.relative_to(ROOT)) for path, value in products.items()
                 if not path.is_file() or path.read_text(encoding='utf-8') != value]
        if not tile.is_file() or tile.read_bytes() != tile_bytes:
            stale.append(str(tile.relative_to(ROOT)))
        if stale:
            raise SystemExit('Missing/stale native VFX outputs: ' + ', '.join(stale))
    else:
        tile.parent.mkdir(parents=True, exist_ok=True)
        tile.write_bytes(tile_bytes)
        for path, value in products.items():
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(value, encoding='utf-8', newline='\n')
    print(f'Native VFX: {report["heroes"]} heroes, {report["skillRecords"]} skills, {report["statuses"]} statuses, '
          f'{report["shields"]} shields; max {report["maxLayerFaces"]} faces/layer, {report["maxStageFaces"]} faces/stage; '
          f'{report["uniqueSkillGeometries"]} explicit full-stage geometries; game acceptance NOT performed.')


if __name__ == '__main__':
    main()
