"""Build Batch 1 from the current gameplay catalogue, without touching the published rigs."""
from __future__ import annotations
import argparse
import importlib
import json
import math
from pathlib import Path
import shutil
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from batch1.roster import AUTHORS, HEROES, LAB, OUT
from compose import ASSETS, DATA, quat
import geometry

FPS = 40
MAIN = ('idle', 'move', 'attack', 'q', 'w', 'e', 'r')
DEFAULT = (0, 0, 0, 0, 0, 0, 1, 1, 1)
VARIANTS = {
    'hurl': '抱起影砖后', 'return_image': '隐遁后', 'frenzy_step': '展开夜庭后',
    'bargain_bolt': '易物后可选', 'bargain_ward': '易物后可选', 'bargain_pearl': '易物后可选',
}


def save(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix('.pending')
    temp.write_text(json.dumps(obj, default=lambda v: v.tolist(), ensure_ascii=False, allow_nan=False, separators=(',', ':')), 'utf8')
    temp.replace(path)


def poses_for(mod, hero, bones, spec):
    key = spec['id']
    count = round(spec['duration'] * FPS)
    assert count > 1
    duration = count / FPS
    frames = [mod.sample(hero, key, i/FPS, duration, bones) for i in range(count+1)]
    active = set().union(*(f.keys() for f in frames))
    if active - bones.keys():
        raise ValueError((hero, key, 'missing joints', active - bones.keys()))
    tracks = {}
    for bone in bones:
        if bone not in active:
            continue
        track = tracks[bone] = []
        for pose in frames:
            values = tuple(pose.get(bone, DEFAULT))
            if len(values) not in (3, 6, 9) or not all(map(math.isfinite, values)):
                raise ValueError((hero, key, bone, len(track), values))
            v = values + DEFAULT[len(values):]
            q = quat(*v[:3])
            if track and sum(x*y for x,y in zip(q, track[-1][3:7])) < 0:
                q = [-x for x in q]
            track.append([round(x, 6) for x in (*v[3:6], *q, *v[6:])])
        # A hidden missile may be parked at the origin. Interpolate its scale
        # there only after it has reached the real launch / arrival transform.
        hide = [max(map(abs, f[7:])) <= .00101 for f in track]
        for i, hidden in enumerate(hide):
            if not hidden:
                continue
            if spec.get("loop") and i in (0, count):
                continue
            left = i > 0 and not hide[i-1]
            right = i < count and not hide[i+1]
            if left != right:
                near = track[i-1 if left else i+1]
                track[i][:7] = near[:7]
        for prev, curr in zip(track, track[1:]):
            if sum(x*y for x,y in zip(prev[3:7],curr[3:7])) < 0:
                curr[3:7] = [-v for v in curr[3:7]]
    contact = spec.get('contact', -1)
    marks = [dict(frame=round(t*FPS)+1, label=label) for t, label in spec.get('marks', [])]
    return dict(id=key, name=spec['name'], group=spec['group'], cue=spec['cue'],
                fps=FPS, frames=count+1, loop=bool(spec.get('loop', False)), marks=marks,
                contact=round(contact*FPS) if contact>=0 else -1,
                skill=spec.get('skill', ''), skillId=spec.get('skillId') or key, tracks=tracks)


def describe(data):
    hero = data['id']
    h = DATA[hero]
    profiles = json.loads((ASSETS/'action_profiles'/(hero+'.json')).read_text('utf8'))
    skills = h['skills']
    slots = {MAIN[s['slot']+2]: k for k,s in skills.items() if s['trigger']=='cast'}
    def entry(k):
        return dict(id=k, **{f:skills[k][f].strip() for f in ('name','summary','description')})
    data['passive'] = entry(h['passiveId'])
    mode = '远程' if h['weapon']['mode']=='ranged' else '近战'
    data['basic'] = f"{h['weapon']['name']} · {mode} · 基础射程 {h['stats']['attack_range']:g} 格"
    for index,c in enumerate(data['clips']):
        ref = c.get('skill') or c['id']
        if index in range(3,7):
            ref = MAIN[index]
            sid = slots[ref]
        elif c['skillId'] in skills and c['skillId'] not in ('q','w','e','r'):
            sid = c['skillId']
        elif ref == 'passive':
            sid = h['passiveId']
        else:
            sid = slots.get(ref, ref)
        c['skillId'] = sid
        if sid in skills:
            c['effect'] = entry(sid)
            if index in range(3,7):
                c['effect']['variants'] = [
                    dict(entry(k),when=VARIANTS.get(k,'变招'))
                    for k,s in skills.items() if s.get('slot')==index-2 and k!=sid]
        meta = profiles.get(sid, profiles.get('attack_1', {}) if sid=='attack' else {})
        c['logicContact'] = meta.get('contactMs',0)
        c['logicDuration'] = meta.get('durationMs',0)
    return data


def validate(data):
    hero, clips, bones = data['id'], data['clips'], data['bones']
    assert [c['id'] for c in clips[:7]] == list(MAIN), hero
    assert len(set(c['id'] for c in clips)) == len(clips)
    assert all(c.get('effect',{}).get('description') for c in clips[3:7])
    seen = {None}
    for bone,v in bones.items():
        assert v['parent'] in seen, (bone,v['parent'])
        seen.add(bone)
        assert len(bone.encode()) < 63
        for box in v['boxes']:
            assert len(box['v'])==8 and len(box['c'])==6
    for c in clips:
        n = c['frames']
        assert n > 1 and c['fps']==FPS and -1<=c['contact']<n, (hero,c['id'],c['contact'],n)
        for mark in c['marks']:
            assert 1<=mark['frame']<=n, (hero,c['id'],mark,n)
        if c['loop']:
            for name,track in c['tracks'].items():
                a,b = track[0],track[-1]
                if max(abs(a[i]-b[i]) for i in (0,1,2,7,8,9))>.0003 or abs(sum(u*v for u,v in zip(a[3:7],b[3:7])))<.99999:
                    raise ValueError((hero, c['id'], name, 'loop seam', a, b))
        assert len(c['tracks'])>1
        for k,seq in c['tracks'].items():
            assert k in bones and len(seq)==n and all(len(x)==10 for x in seq)
    print(hero,len(bones),'joints',len(clips),'actions',sum(c['frames'] for c in clips),'frames',flush=True)


def author(hero):
    mod = importlib.import_module('batch1.'+AUTHORS[hero])
    if hero=='skeleton':
        data = mod.payload()
    else:
        bones = geometry.build(hero)['bones']
        mod.equip(hero,bones)
        bones = geometry._ordered(bones)
        clips = [poses_for(mod, hero, bones, row) for row in mod.clips(hero)]
        data = dict(id=hero, name=DATA[hero]['name'], bones=bones, clips=clips)
    describe(data)
    validate(data)
    save(OUT/'raw'/(hero+'.json'),data)


def bake(hero):
    import blend
    blend.OUT = OUT
    for name in ('blend','final'):
        (OUT/name).mkdir(exist_ok=True,parents=True)
    blend.build(hero)


def check(hero):
    # Parent verify.py is a CLI with a fixed 53/1 editor count. Reuse its
    # entire armature and vertex checker without invoking that CLI driver.
    import bpy
    script = LAB/'verify.py'
    source, sep, _ = script.read_text('utf8').partition('\nstart_time=time.time()')
    if not sep:
        raise RuntimeError('Check upstream verify.py CLI boundary')
    ns = {'__file__': str(script), '__name__': 'batch1.rig_check'}
    exec(compile(source,str(script),'exec'), ns)
    ns.update(BASE=OUT,solo=True)
    metrics = ns['check'](OUT/'blend'/(hero+'.blend'))
    metrics['blender'] = bpy.app.version_string
    assert metrics['time_frames']==metrics['evaluated_frames']
    save(OUT/'qa'/('bake_'+hero+'.json'),metrics)
    print('Verified',hero,metrics['actions'],metrics['time_frames'],metrics['worst_vertex'],flush=True)


def web(hero):
    from batch1 import viewer
    dest = OUT/'review'/hero
    dest.mkdir(parents=True,exist_ok=True)
    viewer.publish(hero,dest)
    shutil.copyfile(OUT/'blend'/(hero+'.blend'),dest/(hero+'.blend'))


if __name__=='__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('step',choices=('author','bake','check','web'))
    parser.add_argument('heroes',nargs='*')
    args = parser.parse_args()
    for hero in (args.heroes or HEROES):
        if hero not in AUTHORS:
            raise SystemExit('Out of batch: '+hero)
        globals()[args.step](hero)
