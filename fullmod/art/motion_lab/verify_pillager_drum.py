"""Verify the exported repeater, independent of the animation generator.

    python -B fullmod/art/motion_lab/verify_pillager_drum.py
    python -B fullmod/art/motion_lab/verify_pillager_drum.py --raw

An optional positional path selects another raw or Blender-baked pillager.json.
"""
import argparse
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3] / 'target/motionlab/pillager-v1'
CELLS = tuple(f'chamber_{i}' for i in range(1, 5))
SALVOS = {'barrage': (.25, 1., 1.75, 2.5), 'r': (1.65, 2.45, 3.30, 4.30)}


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def inspect(clip):
    key, fps, n = clip['id'], clip['fps'], clip['frames']
    tracks = clip['tracks']
    for bone in ('drum', *CELLS, 'arrow', 'bolt_heavy', 'bolt_left', 'bolt_right'):
        seq = tracks.get(bone, ())
        require(len(seq) == n and all(len(row) == 10 and all(map(math.isfinite, row)) for row in seq),
                f'{key}: invalid or missing {bone} samples')

    def check(i, condition, detail):
        require(condition, f'{key} frame {i % n + 1}: {detail}')

    def angle(i):
        x, y, z, w = tracks['drum'][i][3:7]
        check(i, abs(x)+abs(z) < .005 and abs(y*y+w*w-1) < .005, 'drum tilted off bore')
        return math.degrees(2*math.atan2(y, w))

    def state(i, spent):
        error = math.remainder(angle(i)-90*spent, 360)
        check(i, abs(error) < .1, f'drum {error:.3f}° out of alignment')
        for j, name in enumerate(CELLS):
            scale = tracks[name][i][7:]
            check(i, max(scale) < .01 if j < spent else min(scale) > .99,
                  f'{name} should be {"spent" if j < spent else "loaded"}')

    def loaded(i, name):
        for bone in ('arrow', 'bolt_heavy'):
            pose = tracks[bone][i]
            if name == bone:
                check(i, min(pose[7:]) > .64 and math.dist(pose[:3], (0, -.7, -3.722)) < .03,
                      f'{bone} missing from rail')
            else:
                check(i, max(pose[7:]) < .01, f'{bone} visible on empty or occupied rail')

    # Compare actual exported coordinates, including Blender round-trip.
    # Transform the lateral axes with the centre bolt's rotation so that
    # recoil and the slanted hip shot cannot mask crossed trajectories.
    for side, sign in (('bolt_left', 1), ('bolt_right', -1)):
        def separation(i):
            a, dart = tracks['arrow'][i], tracks[side][i]
            x, y, z, w = a[3:7]
            lateral = (1-2*(y*y+z*z), 2*(x*y+w*z), 2*(x*z-w*y))
            return sign*sum(axis*(d-c) for axis, d, c in zip(lateral, dart, a))

        if key in ('attack', 'hip', 'barrage', 'slide_attack'):
            for j in (SALVOS['barrage'][:3] if key == 'barrage' else (clip['contact']/fps,)):
                contact = round(j*fps)
                for i in range(contact-round(.1*fps), contact+1):
                    dart = tracks[side][i]
                    check(i, min(dart[7:])>.99 and abs(separation(i)-1.26)<.02
                          and abs(dart[1]-tracks['arrow'][i][1]-11.65)<.02,
                          f'{side} not seated before release')
                spread = [separation(contact+k) for k in range(7)]
                check(contact, all(a < b for a,b in zip(spread,spread[1:])) and spread[-1]>4,
                      f'{side} crossed or did not spread: {spread}')
        if key in ('idle','move','ready','walk','inspect','sprint','strafe_l','strafe_r'):
            for i, dart in enumerate(tracks[side]):
                check(i, min(dart[7:])>.99 and abs(separation(i)-1.26)<.02, f'{side} missing')
        for i, dart in enumerate(tracks[side]):
            if tracks['bolt_heavy'][i][7]>.05 or key in ('aim','track','fire','finale'):
                check(i,max(dart[7:])<.01,f'{side} visible beside a rocket or inside the sleeve')
    initial = {'last': 3, 'finale': 3, 'reload': 4, 'stow': 4}.get(key, 0)
    final = {'attack': 1, 'hip': 1, 'slide_attack': 1, 'fire': 1,
             'last': 4, 'finale': 4}.get(key, 0)
    state(0, initial)
    state(-1, final)
    loaded(0, None if initial == 4 else 'bolt_heavy' if initial == 3 or key == 'q' else 'arrow')
    loaded(-1, None if final == 4 else 'arrow')
    if key in SALVOS:
        shots = [round(t*fps) for t in SALVOS[key]]
    elif initial == 3 or final == 1:
        shots = [clip['contact']]
    else:
        shots = []
    for spent, shot in enumerate(shots, initial):
        state(shot, spent)
        state(shot+round(.375*fps), spent+1)
        for i in range(shot-round(.1*fps), shot):
            loaded(i, 'bolt_heavy' if spent == 3 else 'arrow')
        if spent == 3:
            loaded(shot+round(.375*fps), None)
        seq = tracks[CELLS[spent]][shot:shot+round(.2*fps)]
        check(shot, sum(.03 < s[7] < .97 for s in seq) >= 3 and seq[-1][1]-seq[0][1] > .9,
              'cartridge must visibly retract, not pop off')
    turns = [math.remainder(angle(i)-angle(i-1), 360) for i in range(1, n)]
    require(abs(sum(turns)-90*len(shots)) < .1 and min(turns) >= -2.5 and max(turns) < 19,
            f'{key}: drum should smoothly advance once per shot')
    if key in SALVOS or initial == 4:
        start = shots[-1]+round(.375*fps) if shots else 0
        refills = [next((i for i in range(start, n) if tracks[name][i][7] > .5), n) for name in CELLS]
        require(all(a < b for a, b in zip(refills, refills[1:])), f'{key}: cartridges must refill in order')


def verify(data):
    bones = data['bones']
    require(bones['drum']['parent'] == 'weapon', 'drum must follow weapon')
    radius = max(math.hypot(x, z) for box in bones['drum']['boxes'] for x, _, z in box['v'])
    require(radius < 1.3, 'oversized magazine')
    for j, name in enumerate(CELLS):
        cell = bones.get(name, {})
        require(cell.get('parent') == 'drum' and cell.get('boxes'), f'{name} is not an independent cartridge')
        x, _, z = cell['offset']
        a = j*math.pi/2
        bore = (x*math.cos(a)+z*math.sin(a), z*math.cos(a)-x*math.sin(a)+bones['drum']['offset'][2])
        require(math.dist(bore, (0, -3.722)) < .03, f'{name} does not index onto the rail')
    for name in ('bolt_left', 'bolt_right'):
        points = [p for box in bones[name]['boxes'] for p in box['v']]
        require(bones[name]['parent']=='weapon' and 4 < max(p[1] for p in points)-min(p[1] for p in points) < 6,
                f'{name} expected a short dart attached to the head')
    table = {c['id']: c for c in data['clips']}
    required = set('attack hip slide_attack last barrage reload r deploy aim track fire finale stow cancel to_run q'.split())
    require(required <= table.keys(), f'missing clips {sorted(required-table.keys())}')
    for clip in table.values():
        inspect(clip)
    print(f'Pillager: {len(table)} clips, drum radius {radius:.3f}, 4 independent cells. '
          'Split heads, outward flight, indexing, spent chambers, fourth rockets and refill passed.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group()
    source.add_argument('src', nargs='?', type=Path)
    source.add_argument('--raw', action='store_true', help='Check source tracks before Blender bake')
    args = parser.parse_args()
    path = args.src or ROOT / ('raw' if args.raw else 'final') / 'pillager.json'
    verify(json.loads(path.read_text('utf8')))
