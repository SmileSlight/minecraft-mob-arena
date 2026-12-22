"""Refresh only the six reworked professions' native scene metadata.

SixHeroVisuals owns runtime geometry. The stage meshes here are small material
samples for scene previewers. Live per-skill accents, timing and hit feedback
are read by NativeSkillScenes and PageCombatFeedback.
"""
import json
from pathlib import Path

RES = Path(__file__).resolve().parents[1] / 'src/main/resources'
DATA = RES / 'data/mobarena/mobarena'
SCENES = RES / 'assets/mobarena/native_skill_scenes.json'
THEMES = {
    'stray': ('#66CBF4', '#E6FEFF', '#8CFAFF', 'fracture', 'weapon', 'snow'),
    'bogged': ('#92BF31', '#BF84F6', '#DBFF73', 'weave', 'weapon', 'spore'),
    'parched': ('#F9972D', '#FFF2A3', '#FFC560', 'ember', 'weapon', 'flame'),
    'illusioner': ('#B486FF', '#BAFBFF', '#F1C6FF', 'hex', 'weapon', 'electric'),
    'creeper': ('#4CD88F', '#CAFF9B', '#79DCC4', 'weave', 'core', 'soul'),
    'charged_creeper': ('#50A8FF', '#E6FAFF', '#72E8FF', 'current', 'claw', 'electric'),
}
CONTROL = {'icicle_hail', 'permafrost_chain', 'mire_flask', 'vitrified_rain', 'mirror_sentinel',
           'terrify_hiss', 'phosphor_reap', 'sky_splitter', 'stormbringer_leap'}
BENEFIT = {'frost_overcharge', 'bog_ambush', 'piercing_barrage', 'mirage_strut', 'magic_box_call',
           'gunpowder_siphon', 'thundering_smash'}
TAIL = {'icicle_hail': 11, 'mire_flask': 11, 'vitrified_rain': 11, 'phosphor_reap': 8}
CAST = {'bog_ambush': 15, 'frost_overcharge': 15, 'magic_box_call': 15, 'piercing_barrage': 15,
        'pierce_lance': 7, 'ricochet_slug': 7, 'pierce_prism': 7}


def make_scene(hero, key, definition, stages):
    color, control, benefit, pattern, socket, particle = THEMES[hero]
    role = 'control' if key in CONTROL else 'benefit' if key in BENEFIT else 'attack'
    if key in {'mirage_strut', 'bog_ambush'}:
        socket = 'feet'
    layers = {phase: [] for phase in stages}
    particles = {}
    area = definition.get('area', {})
    active = definition.get('trigger') == 'cast'
    phases = {'impact': ('shatter', 3)}
    if active:
        phases.update(windup=('grow', 2), cast=('recoil', 3))
        if area:
            phases['field'] = ('pulse', 2)
        if area.get('delay'):
            phases['warning'] = ('rise', 1)
        if area.get('shape') == 'line':
            phases['projectile'] = ('still', 2)
        if key in TAIL:
            particles['residue'] = dict(type=particle, count=2)
    for phase, (motion, n) in phases.items():
        particles[phase] = dict(type=particle, count=n)
        bits = []
        for i in range(3):
            bits.append(dict(kind='shard', material='glass' if i != 1 else 'energy',
                             color=(color, control, benefit)[i], center=[(i - 1) * .14, .17, 0],
                             rotation=[35 if phase == 'projectile' else 0, 0, (1 - i) * 36],
                             size=[.061, .24 if i == 1 else .18, .061]))
        layers[phase].append(dict(id=f'v20-{hero}-{key}-{phase}', space='unit', mesh=bits, motion=motion))
    return dict(stages=layers, visual=dict(layered=True, castTicks=CAST.get(key, 11), impactTicks=9,
                fieldTailTicks=TAIL.get(key, 0), tailHold=.12, particles=particles,
                groundFx=dict(attack=color, control=control, benefit=benefit, pattern=pattern, socket=socket,
                              role=role, budget=24)))


def main():
    scenes = json.loads(SCENES.read_text(encoding='utf8'))
    for hero in THEMES:
        skills = json.loads((DATA / 'professions' / f'{hero}.json').read_text(encoding='utf8'))['skills']
        scenes['skills'][hero] = {key: make_scene(hero, key, spec, scenes['stages']) for key, spec in skills.items()}
    for path in (DATA / 'statuses').glob('*_v20.json'):
        if path.stem.startswith(('stray_', 'bogged_', 'parched_', 'illusion_', 'creeper_', 'volicreeper_')):
            scenes['statuses'][path.stem] = dict(placement='body', stages={phase: [] for phase in scenes['stages']})
    SCENES.write_text(json.dumps(scenes, ensure_ascii=False, sort_keys=True, separators=(',', ':')), encoding='utf8')


if __name__ == '__main__':
    main()
