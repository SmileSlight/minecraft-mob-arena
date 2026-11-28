#!/usr/bin/env python3
"""Reconcile v8 skill routing without running any historical artwork generator.

Only the two routing manifests, skill selectors/flat aliases and kit GUI
fallbacks are authored. PNGs, weapon/outfit models and cast meshes are read-only.
build() is an in-memory composition API; normal invocation writes its outputs.
Run after v8_skill_icons, or pass that author's Path -> bytes outputs as an
existing_outputs overlay so its dedicated flat models are retained in memory.
"""

import argparse
from copy import deepcopy
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/mobarena'
CATALOG = ROOT / 'src/main/resources/data/mobarena/mobarena/catalog/default.json'
REPORT = Path(__file__).with_name('v8_catalog_bindings_report.json')
ROLES = {1: 'q', 2: 'w', 3: 'e', 4: 'r'}
V8_ICON_HEROES = {'chicken_jockey','guardian','skeleton_horse_rider','spider_jockey','stray'}
PROFILES = {'punch','claw','slash','great_slash','thrust','bow','crossbow','throw','cast','breath',
            'backflip','shield_charge','levitate','slam','uppercut','roar','guard','pull','spin',
            'roll','burrow','plant','sweep','sneeze','sleep','blink','wingbeat','channel'}


def current_status_ids(status_ids, catalog):
    """Filter the active legacy index; historical retirement lists are separate."""
    return [key for key in status_ids if key in catalog['buffs']]


def _profiles(spec):
    return dict(pair.split('=') for pair in spec.split())


# These are semantic clips, not a slot-based fallback. IDs stay stable when a
# skill moves slot, notably Phantom W=bank/E=dive and mounted Rider W/E.
ACTION_PROFILES = {
    'skeleton': _profiles('shaft=throw shove=backflip draw=bow palisade=plant'),
    'zombie': _profiles('lunge=claw rend=slam ironhide=guard carrion=channel'),
    'creeper': _profiles('spark=channel leap=guard defuse=guard overload=roar'),
    'ender_dragon': _profiles('breath=breath landed_jaws=thrust sweep=sweep seam=wingbeat glide=levitate cloud=channel'),
    'wither': _profiles('skull=throw chorus_skull=throw brand=cast ward=guard storm=levitate'),
    'elder_guardian': _profiles('ray=channel reef=plant warding_tide=guard sanctum=channel'),
    'warden': _profiles('tap=slam listen=cast pursue=guard sonic=channel'),
    'stray': _profiles('fletch=bow iceblind=plant snowshoe=breath thaw=sweep'),
    'wither_skeleton': _profiles('edge=great_slash sidestep=guard scabbard=great_slash sentence=slam'),
    'drowned': _profiles('tines=throw riptide=shield_charge shore=sweep surge=channel'),
    'zombified_piglin': _profiles('sword=slash rally=roar drag=pull warrant=channel'),
    'spider': _profiles('pounce=claw spool=pull molt=backflip snare=plant'),
    'cave_spider': _profiles('pinch=thrust burrow=burrow sac=throw mine=plant'),
    'silverfish': _profiles('gnaw=claw sidetrack=plant masonry=slam fault=slam'),
    'bee': _profiles('dust=throw wingbeat=wingbeat flower=plant sting=thrust'),
    'magma_cube': _profiles('splash=slam spring=levitate vent=breath caldera=plant'),
    'blaze': _profiles('salvo=throw updraft=breath stoke=guard furnace=breath'),
    'guardian': _profiles('thread=channel flick=guard scale=sweep prism=channel'),
    'piglin_brute': _profiles('axe=great_slash stamp=slam stride=guard fervor=roar'),
    'phantom': _profiles('climb=blink bank=wingbeat dive=thrust flyby=sweep'),
    'iron_golem': _profiles('uppercut=uppercut poppy=guard repair=slam watch=pull'),
    'panda': _profiles('roll=roll nap=sleep sneeze=sneeze grove=plant'),
    'enderman': _profiles('ambush=blink borrow=pull hurl=throw afterimage=blink return_image=blink court=channel frenzy_step=blink'),
    'piglin': _profiles('bolt=crossbow barter=guard warrant=throw payout=channel bargain_bolt=crossbow bargain_ward=guard bargain_pearl=blink'),
    'ghast': _profiles('tear=breath feint=breath updraft=guard salvo=channel'),
    'slime': _profiles('bank_shot=throw body_slam=slam springboard=plant quiver=levitate'),
    'ravager': _profiles('uppercut=sweep poppy=roar repair=guard watch=shield_charge'),
    'chicken_jockey': _profiles('lunge=claw rend=plant ironhide=wingbeat carrion=plant'),
    'spider_jockey': _profiles('shaft=bow shove=plant draw=blink palisade=pull'),
    'skeleton_horse_rider': _profiles('edge=sweep scabbard=guard sidestep=shield_charge sentence=thrust'),
    'charged_creeper': _profiles('spark=channel leap=shield_charge defuse=guard overload=roar'),
    'killer_rabbit': _profiles('roll=claw nap=claw sneeze=backflip grove=slam'),
    'mutant_zombie': _profiles('lunge=slam rend=throw ironhide=channel carrion=slam'),
    'pillager': _profiles('powder_bolt=crossbow smokescreen=throw quick_slide=roll curtain_salvo=channel'),
}

# Variant image/clip fallbacks are explicit and always remain in the same hero.
# A dedicated existing variant icon and cast selector take precedence.
VARIANTS = {
    'ender_dragon': {'landed_jaws':'breath', 'seam':'sweep'},
    'wither': {'chorus_skull':'skull'},
    'enderman': {'hurl':'borrow', 'return_image':'afterimage', 'frenzy_step':'ambush'},
    'piglin': {'bargain_bolt':'bolt', 'bargain_ward':'barter', 'bargain_pearl':'warrant'},
}

# helper -> (icon skill, fallback cast skill, actual clip). This is deliberately
# independent of slot=0 and learnedRankSlot. A new helper must be reviewed here.
HELPERS = {
    'skeleton': {'return_shot_v8':('shove','draw','bow'), 'draw_impact':('draw','draw','bow')},
    'zombie': {'rot_resilience':('frenzy','ironhide','guard')},
    'creeper': {'anger_hurt':('fuse','defuse','guard')},
    'ender_dragon': {'crystal_followup':('crystal','glide','cast')},
    'stray': {'frost_third_hit':('rime','fletch','bow')},
    'wither_skeleton': {'parry_counter':('sidestep','edge','great_slash')},
    'drowned': {'drowned_tide_v6':('tines','shore','cast')},
    'zombified_piglin': {'feud_return':('feud','rally','guard'), 'feud_pursuit':('feud','rally','guard')},
    'spider': {'ambush_hit_v6':('molt','pounce','claw')},
    'blaze': {'heat_indicator_v6':('cage','stoke','guard')},
    'piglin_brute': {'anger_hurt':('breach','stride','guard'), 'full_anger':('breach','fervor','roar')},
    'panda': {'tai_chi_strike':('belly','roll','uppercut')},
    'enderman': {'rift_return':('gaze','court','guard')},
    'piglin': {'credit_return':('nugget','barter','guard')},
    'spider_jockey': {'wall_ride_v6':('notch','draw','blink')},
    'charged_creeper': {'anger_hit':('fuse','spark','channel'), 'anger_hurt':('fuse','defuse','guard')},
}

# Reuse a correct existing same-hero mesh where an old skill ID used a retired
# mechanic. No mesh geometry is regenerated by this author.
CAST_SOURCES = {
    'chicken_jockey': {'ironhide':'lunge'},  # Feather rush, not the old zombie-horde rise.
    'iron_golem': {'poppy':'repair', 'repair':'uppercut'},
}


def _json(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + '\n').encode('utf-8')


def _asset(value):
    result = value.replace(':', '/')
    if not result or any(part in ('', '.', '..') for part in result.split('/')):
        raise ValueError(f'Invalid asset key: {value!r}')
    return result


def _item(model):
    return {'hand_animation_on_swap':False, 'model':{'type':'minecraft:model', 'model':model}}


def _slots(hero, definition):
    skills = definition['skills']
    passive = definition.get('passiveId')
    if passive not in skills:
        raise ValueError(f'Missing primary passive: {hero}/{passive}')
    result = {'passive':passive}
    for key, skill in skills.items():
        slot = skill.get('slot')
        if skill.get('trigger', 'cast') != 'cast' or slot not in ROLES:
            continue
        role = ROLES[slot]
        if role in result:
            raise ValueError(f'Duplicate base cast slot: {hero}/{role}')
        result[role] = key
    if set(result) != {'passive','q','w','e','r'}:
        raise ValueError(f'Incomplete primary skill slots: {hero}/{result}')
    return result


def _model_refs(node):
    if isinstance(node, dict):
        if node.get('type') == 'minecraft:model' and isinstance(node.get('model'),str):
            yield node['model']
        for value in node.values():
            yield from _model_refs(value)
    elif isinstance(node,list):
        for value in node:
            yield from _model_refs(value)


def build(catalog=None, existing_outputs=None):
    """Return (Path -> JSON bytes, report), without writing any file.

    existing_outputs may contain the pending v8_skill_icons output mapping.
    Those bytes are read as current resources; unrelated overlay assets are
    never copied into this author's output set.
    """
    overlay = {Path(path).resolve():value for path,value in (existing_outputs or {}).items()}

    def exists(path):
        return path.resolve() in overlay or path.is_file()

    def read(path):
        data = overlay.get(path.resolve())
        if data is None:
            data = path.read_bytes()
        return deepcopy(data) if isinstance(data,dict) else json.loads(data)

    def model_path(reference):
        namespace, key = reference.split(':',1) if ':' in reference else ('minecraft',reference)
        return ROOT / 'src/main/resources/assets' / namespace / 'models' / (key+'.json')

    def flat(reference, seen=()):
        if reference in seen or len(seen)>16:
            raise ValueError(f'Cyclic/long skill icon model chain: {reference}')
        node = read(model_path(reference))
        if node.get('elements'):
            return False
        parent = node.get('parent','')
        if parent in ('minecraft:item/generated','minecraft:item/handheld'):
            return True
        return parent.startswith('mobarena:') and flat(parent,seen+(reference,))

    if catalog is None:
        catalog = read(CATALOG)
    if catalog.get('designVersion',0)<8:
        raise ValueError('Generate the v8 catalog before reconciling v8 bindings')
    roster = catalog['professions']
    profiles, helpers = deepcopy(ACTION_PROFILES), deepcopy(HELPERS)
    if catalog.get('designVersion',0)>=9:
        profiles.pop('chicken_jockey',None)
        profiles['skeleton']['shove']='guard'
        profiles['cave_spider']['burrow']='guard'
        profiles['slime'].update(bank_shot='guard',quiver='slam')
        profiles['guardian']['prism']='cast'
        helpers['skeleton']['skeleton_counter_v9']=('shove','shove','great_slash')
        helpers['slime']={'quiver_fragment':('quiver','quiver','slam')}
    if set(roster) != set(profiles):
        raise ValueError('This author requires exactly the 34 reviewed v8 hero IDs')
    art = read(ASSETS/'arena_art.json')
    actions = read(ASSETS/'player_actions.json')
    old_bindings = deepcopy(art['castBindings'])
    old_actions = deepcopy(actions['skills'])
    old_weapons = deepcopy(art['weapons'])
    old_basic = deepcopy(actions['basic'])
    previous_meta = deepcopy(art.get('rosterV8',{}))
    source_casts = deepcopy(previous_meta.get('sourceCasts',{}))
    for hero, aliases in CAST_SOURCES.items():
        for source in aliases.values():
            identity = f'{hero}/{source}'
            if identity not in source_casts:
                source_casts[identity] = {'motif':old_bindings[hero][source],
                    'selector':read(ASSETS/f'items/fx/cast/{_asset(hero)}/{_asset(source)}.json')}
    outputs, routes, changed_actions, retired = {}, [], [], []
    slots = {hero:_slots(hero,definition) for hero,definition in roster.items()}
    art['skillSlots'] = slots
    # Legacy status selectors are optional; never keep a retired definition in
    # this active index. Historical retiredBindingsRemoved remains unchanged.
    art['statusIds'] = current_status_ids(art.get('statusIds',[]),catalog)
    art['castBindings'] = {}
    actions['skills'] = {}

    def put(path,value):
        outputs[path] = _json(value)

    def icon_ref(hero,skill):
        reference = f'mobarena:item/skill/{_asset(hero)}/{_asset(skill)}'
        if not exists(model_path(reference)) or not flat(reference):
            raise ValueError(f'Missing flat same-hero icon: {hero}/{skill}')
        return reference

    for hero, definition in roster.items():
        skills = definition['skills']
        bindings, clips = {}, {}
        retired.extend(f'{hero}/{key}' for key in set(old_bindings.get(hero,{}))|set(old_actions.get(hero,{})) if key not in skills)
        for key, skill in skills.items():
            manual = skill.get('trigger','cast') in ('cast','variant')
            helper = not manual and key != definition['passiveId']
            fallback = VARIANTS.get(hero,{}).get(key,key)
            if helper:
                route = helpers.get(hero,{}).get(key)
                if route is None:
                    raise ValueError(f'Unmapped v8 helper (no slot fallback is allowed): {hero}/{key}')
                image_source, cast_source, profile = route
                for source in (image_source,cast_source):
                    if source not in skills:
                        raise ValueError(f'Retired/cross-hero helper source: {hero}/{key} -> {source}')
                image = icon_ref(hero,image_source)
                own_model = ASSETS/f'models/item/skill/{_asset(hero)}/{_asset(key)}.json'
                gui = f'mobarena:item/skill/{_asset(hero)}/{_asset(key)}'
                dedicated = read(own_model) if hero in V8_ICON_HEROES and exists(own_model) else {}
                keep_flat = dedicated.get('parent')=='minecraft:item/generated' and dedicated.get('textures',{}).get('layer0')==gui
                selector = ASSETS/f'items/skill_icon/{_asset(hero)}/{_asset(key)}.json'
                if not keep_flat:
                    put(own_model,{'parent':image})
                    put(selector,_item(gui))
                elif not exists(selector):
                    put(selector,_item(gui))
                clips[key] = {'profile':profile, 'duration':8 if profile=='guard' else 18 if profile=='bow' else 12,
                              'power':.35 if profile=='guard' else 1}
            else:
                if manual and key not in ACTION_PROFILES[hero]:
                    raise ValueError(f'Unmapped v8 manual action: {hero}/{key}')
                own = f'mobarena:item/skill/{_asset(hero)}/{_asset(key)}'
                image_source = key if exists(model_path(own)) and flat(own) else fallback
                image = icon_ref(hero,image_source)
                gui = own
                if image_source != key:
                    put(model_path(own),{'parent':image})
                selector = ASSETS/f'items/skill_icon/{_asset(hero)}/{_asset(key)}.json'
                if not exists(selector) or image_source != key:
                    put(selector,_item(gui))
                cast_source = CAST_SOURCES.get(hero,{}).get(key,key)
                if cast_source not in old_bindings.get(hero,{}):
                    cast_source = fallback
                if cast_source not in skills:
                    raise ValueError(f'Retired manual cast source: {hero}/{key} -> {cast_source}')
                clip = deepcopy(old_actions.get(hero,{}).get(key,old_actions.get(hero,{}).get(fallback,{})))
                if not clip:
                    if manual:
                        clip = {'profile':profiles[hero][key],'duration':18,'power':1}
                    else:
                        raise ValueError(f'Missing primary passive action: {hero}/{key}')
                wanted = profiles[hero][key] if manual else clip.get('profile','guard')
                if clip.get('profile') != wanted:
                    changed_actions.append({'hero':hero,'skill':key,'before':clip.get('profile'),'after':wanted})
                    clip.pop('keyframes',None)
                    clip['profile'] = wanted
                clips[key] = clip
            if clips[key].get('profile') not in PROFILES:
                raise ValueError(f'Unknown action profile: {hero}/{key}')
            canonical = source_casts.get(f'{hero}/{cast_source}') if key in CAST_SOURCES.get(hero,{}) else None
            motif = canonical['motif'] if canonical else old_bindings.get(hero,{}).get(cast_source)
            if not motif or motif not in art['castProfiles']:
                raise ValueError(f'Missing explicit same-hero cast binding: {hero}/{key} -> {cast_source}')
            cast_selector = ASSETS/f'items/fx/cast/{_asset(hero)}/{_asset(cast_source)}.json'
            if not exists(cast_selector):
                raise ValueError(f'Missing fallback cast selector: {hero}/{cast_source}')
            selected = deepcopy(canonical['selector']) if canonical else read(cast_selector)
            references = list(_model_refs(selected))
            if not references or any(reference.startswith('mobarena:') and not exists(model_path(reference)) for reference in references):
                raise ValueError(f'Missing fallback cast mesh: {hero}/{cast_source}')
            bindings[key] = motif
            if helper or cast_source != key or not exists(ASSETS/f'items/fx/cast/{_asset(hero)}/{_asset(key)}.json'):
                put(ASSETS/f'items/fx/cast/{_asset(hero)}/{_asset(key)}.json',selected)
            routes.append({'hero':hero,'skill':key,'helper':helper,'icon':f'{hero}/{image_source}',
                           'cast':f'{hero}/{cast_source}','action':clips[key]['profile']})
        art['castBindings'][hero] = bindings
        actions['skills'][hero] = clips
        for role, skill_id in slots[hero].items():
            path = ASSETS/f'items/kit/{_asset(hero)}/{role}.json'
            if not exists(path):
                raise ValueError(f'Missing established held kit: {hero}/{role}')
            kit = read(path)
            model = kit.get('model',{})
            if model.get('type') != 'minecraft:select' or model.get('property') != 'minecraft:display_context':
                raise ValueError(f'Unexpected kit routing (held case must be preserved): {hero}/{role}')
            # Preserve every authored hand case, including Pillager's loaded model.
            model['fallback'] = _item(f'mobarena:item/skill/{_asset(hero)}/{_asset(skill_id)}')['model']
            if definition.get('weapon',{}).get('unarmed',False):
                for case in model.get('cases',[]):
                    case['model']={'type':'minecraft:empty'}
            kit['hand_animation_on_swap'] = False
            put(path,kit)
    if art['weapons'] != old_weapons or actions['basic'] != old_basic:
        raise ValueError('Weapon/basic routing changed outside v8 skill scope')
    for hero,definition in roster.items():
        if set(art['castBindings'][hero]) != set(definition['skills']) or set(actions['skills'][hero]) != set(definition['skills']):
            raise ValueError(f'Incomplete current skill collection: {hero}')
    icon_sources = {f"{row['hero']}/{row['skill']}":row['icon'] for row in routes}
    if 'rosterV5' in art:
        art['rosterV5'].update(iconSources=icon_sources,heroes=len(roster),skills=len(routes))
        art['rosterV5'].pop('rulesSha256',None)
    retired = sorted(set(retired)|set(previous_meta.get('retiredBindingsRemoved',[])))
    art['rosterV8'] = {'author':'art/v8_catalog_bindings.py','heroes':len(roster),'skills':len(routes),
                       'iconPolicy':'Preserve dedicated flat icons; explicit same-hero helper aliases',
                       'retiredBindingsRemoved':retired,'sourceCasts':source_casts}
    report = {'kind':'CATALOG_BINDING_SOURCE_NOT_IN_GAME','author':'art/v8_catalog_bindings.py',
              'heroes':len(roster),'skills':len(routes),'helpers':sum(row['helper'] for row in routes),
              'slots':slots,'routes':routes,'changedActions':changed_actions,'retiredBindingsRemoved':sorted(retired),
              'pngsWritten':False,'weaponsWritten':False,'outfitsWritten':False,'castMeshesWritten':False,
              'hashChecksPerformed':False}
    put(ASSETS/'arena_art.json',art)
    put(ASSETS/'player_actions.json',actions)
    put(REPORT,report)
    return outputs,report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--catalog',type=Path,default=CATALOG)
    parser.add_argument('--dry-run',action='store_true',help='Build mappings in memory without writing files')
    args = parser.parse_args()
    catalog = json.loads(args.catalog.read_text(encoding='utf-8'))
    outputs,report = build(catalog)
    if not args.dry_run:
        for path,data in outputs.items():
            path.parent.mkdir(parents=True,exist_ok=True)
            path.write_bytes(data)
    print(f"v8 bindings: {report['heroes']} heroes / {report['skills']} skills / {report['helpers']} explicit helpers; "
          + ('in memory only' if args.dry_run else f'{len(outputs)} JSON outputs written'))


if __name__ == '__main__':
    main()
