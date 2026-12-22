"""Triage intersections in the first animation batch (Python 3.11, NumPy, SciPy).

    python -B fullmod/art/motion_lab/batch1/verify_clearance.py stray bogged
    python -B fullmod/art/motion_lab/batch1/verify_clearance.py giant --only attack,r --rate 2 --check

Default input is batch1/raw. --final reads Blender output. Per-hero reports in
batch1/qa use 1-based viewer frames and model pixels. This is a priority list
for pose review, not a guarantee of clearance for cloth or secondary details.
"""
import argparse
from concurrent.futures import ProcessPoolExecutor
from itertools import combinations, product
import json
import math
import os
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from batch1.roster import HEROES, OUT
from verify_skeleton_clearance import frame_ranges, sat, world


SIDES = ('right', 'left')
ARMS = [[s+'_'+part for part in ('hand', 'forearm', 'arm')] for s in SIDES]
LEGS = [[s+'_'+part for part in ('leg', 'shin', 'foot', 'boot')] for s in SIDES]
TORSO = ['head', 'body', 'hips', 'core', 'ribcage', 'mandible']
HANDS = {'right_hand', 'left_hand'}
PROPS = {'weapon', 'sun_left', 'bow_upper', 'bow_lower', 'ratchet', 'staff',
         'blowgun', 'trident', 'javelin', 'spear', 'blade', 'axe', 'shadow_brick'}
STAGE = 24.
TWO_HAND = {
    'wither_skeleton': {'w', 'parry', 'counter', 'w_miss', 'r', 'crit', 'execute', 'inspect', 'recall'},
    'vindicator': {'q', 'w', 'r', 'crit', 'execute', 'inspect', 'recall', 'cancel'},
}


def checks(hero, bones):
    """Pick opposing chains, avoiding shared joints, costume trim and emitters."""
    names = {n for n, b in bones.items() if b['boxes'] and not n.startswith('fx_')}
    props = PROPS & names
    # Some rigs split off the balance, pans, axe ornaments or pistol hammers.
    # Follow their parents rather than treating projectiles as rigid geometry.
    for n in bones:
        if n in names and bones[n]['parent'] in props and not n.startswith(
                ('arrow', 'bolt_', 'bow_string', 'projectile', 'dart', 'bottle')):
            props.add(n)
    all_arms, all_legs = sum(ARMS, []), sum(LEGS, [])
    floor = set(TORSO + all_legs + all_arms) | props
    pairs = set()

    def cross(first, second):
        pairs.update((a, b) for a, b in product(first, second) if a in names and b in names)

    if hero in ('creeper', 'charged_creeper'):
        # The two quadrupeds use different foot naming conventions.
        pads = sorted(n for n in names if n.endswith('_pad') and 'leg' in n)
        knees = [n[:-3] + 'knee' for n in pads]
        floor.update(pads + knees + [n[:-4] for n in pads])
        cross(pads + knees, TORSO)
        for i, j in combinations(range(len(pads)), 2):
            cross([pads[i], knees[i]], [pads[j], knees[j]])
    elif hero == 'blaze':
        rods = sorted(n for n in names if n.startswith('rod_'))
        floor.update(rods + ['gate_left', 'gate_right'])
        cross(rods, ['head', 'core'])
    elif hero == 'breeze':
        arms = ['arm_left', 'wrist_left', 'arm_right', 'wrist_right']
        floor.update(arms)
        cross(arms, ['head', 'core'])
        cross(arms[:2], arms[2:])
    else:
        cross(ARMS[0], ARMS[1])
        cross(LEGS[0][1:], LEGS[1][1:])
        cross(all_arms, all_legs + ['head', 'hips'])
        for hand, forearm, arm in ARMS:
            cross([hand, forearm], ['body'])
            cross([hand], [arm])
        for prop in props:
            joint = bones[prop]['parent']
            while joint and joint not in HANDS:
                joint = bones[joint]['parent']
            # The primary palm follows its own rigid socket. A supporting hand
            # is checked separately below, including contact with blade tips.
            targets = set(TORSO + all_legs + all_arms) - {joint}
            cross([prop], targets)
        cross(['weapon'], ['sun_left'])
    selected = floor & names
    if 'head' not in selected or not pairs:
        raise ValueError('unrecognized or incomplete skeleton')
    return selected, sorted(pairs), props


def prepare(bones, selected, props):
    """Keep all weapon geometry and major anatomical volumes, without FX trees."""
    needed = set()
    for n in selected:
        while n and n not in needed:
            needed.add(n)
            n = bones[n]['parent']
    rig, indices, affine = {}, {}, {}
    for name, bone in bones.items():
        if name not in needed:
            continue
        rig[name] = dict(bone, boxes=[])
        if name not in selected:
            continue
        boxes = bone['boxes']
        v = np.asarray([b['v'] for b in boxes], float)
        ids = np.arange(len(v))
        if name not in props and len(v) > 6:
            # Large detailed meshes can have hundreds of buttons, rivets, etc.
            # Use the six largest blocks plus each local-axis extreme, including
            # the precise lower boot and the nose, for the fast review pass.
            volume = np.prod(np.ptp(v, axis=1), axis=1)
            ids = np.unique(np.r_[np.argsort(volume)[-6:], v.min(1).argmin(0), v.max(1).argmax(0)])
        corners = v[ids]
        edges = corners[:, [4, 2, 1]] - corners[:, :1]
        expected = corners[:, :1] + np.array(list(product((0., 1.), repeat=3))) @ edges
        affine[name] = np.max(np.abs(expected-corners), axis=(1, 2)) < 1e-6
        indices[name] = ids
        rig[name]['boxes'] = [boxes[i] for i in ids]
    return rig, indices, affine


def box_depth(a, b):
    """Exact 15-axis SAT for parallelepipeds, including inherited nonuniform scale."""
    ea = (a[:, [4, 2, 1]] - a[:, :1]) * .5
    eb = (b[:, [4, 2, 1]] - b[:, :1]) * .5
    center = (a[:, 0] + a[:, 7] - b[:, 0] - b[:, 7]) * .5
    axes = np.concatenate((np.cross(ea, ea[:, [1, 2, 0]]), np.cross(eb, eb[:, [1, 2, 0]]),
                           np.cross(ea[:, :, None], eb[:, None]).reshape(len(a), 9, 3)), axis=1)
    lengths = np.linalg.norm(axes, axis=-1)
    span = np.abs(axes @ ea.transpose(0, 2, 1)).sum(2) + np.abs(axes @ eb.transpose(0, 2, 1)).sum(2)
    delta = span - np.abs(np.einsum('ijk,ik->ij', axes, center))
    return np.divide(delta, lengths, out=np.full_like(delta, np.inf), where=lengths > 1e-9).min(1)


def overlaps(ga, gb, aa, ab, eps):
    """Broad phase on whole bones, then exact SAT on surviving box pairs."""
    a, al, ah, amin, amax, va = ga
    b, bl, bh, bmin, bmax, vb = gb
    active = va & vb & np.all((amax > bmin + eps) & (bmax > amin + eps), axis=1)
    if not np.any(active):
        return
    times = np.flatnonzero(active)
    possible = np.all((ah[times, :, None] > bl[times, None] + eps) &
                      (bh[times, None] > al[times, :, None] + eps), axis=-1)
    t, i, j = possible.nonzero()
    t = times[t]
    regular = aa[i] & ab[j]
    for mask, test, size in ((regular, box_depth, 4096), (~regular, sat, 192)):
        choices = np.flatnonzero(mask)
        for start in range(0, len(choices), size):
            idx = choices[start:start+size]
            depth = test(a[t[idx], i[idx]], b[t[idx], j[idx]])
            good = depth > eps
            if np.any(good):
                yield t[idx[good]], i[idx[good]], j[idx[good]], depth[good]


def issue(clip, a, b, depths, boxes, rate, serious, props):
    times = np.flatnonzero(depths > 0)
    peak = int(depths.argmax())
    d = float(depths[peak])
    impact = (a in props and b == 'floor' and clip.get('contact', -1) >= 0 and
              abs(peak/rate-clip['contact']) <= .25*clip.get('fps', 40) and
              len(times) <= .35*rate*clip.get('fps', 40))
    # A short downward strike is an artistic review point unless it buries
    # a large part of the weapon. Long or deep ground clips still escalate.
    threshold = max(3., serious) if impact else serious
    return dict(clip=clip['id'], pair=[a, b], frame=1 + peak/rate,
                depth=round(d, 4), boxes=boxes, ranges=frame_ranges(times, rate),
                impact=impact, level='severe' if d >= threshold else 'review')


def support(clip, hero, bone, box, sample, rate):
    """Return a mask for authored support-hand contacts on specific surfaces."""
    key = clip['id']
    if key in TWO_HAND.get(hero, ()) and bone == 'weapon':
        # duel._forge creates the sword grip, wrap and crossguard before all
        # blade facets (19+). The axe builds haft and wraps before the head.
        return box < (19 if hero == 'wither_skeleton' else 11)
    if hero == 'witch' and key == 'w' and bone == 'crown':
        t = sample / (rate * clip['fps'])
        return (box <= 3) & (t >= .11) & (t <= .53)
    if hero == 'zombie_villager' and key == 'r' and bone in ('weapon', 'crown'):
        t = sample / (rate * clip['fps'])
        return (box <= 1) & (((t >= .15) & (t <= .88)) | ((t >= .90) & (t <= 1.63)))
    # Grip surfaces on the javelin, reed, repeating bow and great axe. Exclude
    # neither the head of the axe nor the ice spear's cutting edge.
    if bone == 'weapon':
        if hero == 'stray':
            return np.isin(box, [0, 1, 2, 3, 4, 5, 11, 13])
        if hero == 'bogged':
            return np.isin(box, [0, 1, 2, 3, 14, 15, 16, 17])
        if hero == 'piglin':
            return (box == 4) | (box == 5)
        if hero == 'piglin_brute':
            return (box >= 6) & (box <= 12)
    return np.zeros_like(box, dtype=bool)


def inspect(clip, setup, rate, eps, serious, hero=None):
    rig, ids, affine, pairs, props = setup
    geometry = {}
    for n, (v, lo, hi) in world(rig, clip, rate):
        low, high = lo.min(1), hi.max(1)
        visible = np.max(high-low, axis=1) > .06
        geometry[n] = v, lo, hi, low, high, visible
        penetration = np.where(visible, high[:, 1]-STAGE, 0)
        if penetration.max() > eps:
            peak = penetration.argmax()
            index = int(ids[n][hi[peak, :, 1].argmax()])
            yield issue(clip, n, 'floor', np.where(penetration > eps, penetration, 0),
                        [index, None], rate, serious, props)
    for a, b in pairs:
        depths = None
        max_depth = 0.
        for t, i, j, d in overlaps(geometry[a], geometry[b], affine[a], affine[b], eps):
            if a in props and b in HANDS:
                keep = ~support(clip, hero, a, ids[a][i], t, rate)
                if not np.any(keep):
                    continue
                t, i, j, d = t[keep], i[keep], j[keep], d[keep]
            if depths is None:
                depths = np.zeros(len(geometry[a][0]))
            np.maximum.at(depths, t, d)
            p = d.argmax()
            if d[p] > max_depth:
                max_depth = d[p]
                boxes = [int(ids[a][i[p]]), int(ids[b][j[p]])]
        if depths is not None:
            yield issue(clip, a, b, depths, boxes, rate, serious, props)


def verify(task):
    hero, args = task
    stage = 'final' if args.final else 'raw'
    report = OUT/'qa'/f'clearance_{hero}.json'
    try:
        data = json.loads((OUT/stage/(hero+'.json')).read_text('utf8'))
        if data['id'] != hero or not data['clips']:
            raise ValueError('wrong hero or missing clips')
        selected, pairs, props = checks(hero, data['bones'])
        setup = *prepare(data['bones'], selected, props), pairs, props
        clips = {c['id']: c for c in data['clips']}
        if args.only:
            clips = {n: clips[n] for n in args.only.split(',')}
        serious = args.severe
        issues = [hit for c in clips.values() for hit in inspect(c, setup, args.rate, args.eps, serious, hero)]
        issues.sort(key=lambda h: (h['level'] != 'severe', -h['depth']))
        severe = sum(h['level'] == 'severe' for h in issues)
        result = dict(hero=hero, stage=stage, rate=args.rate, eps=args.eps, severe_px=serious,
                      samples=sum((c['frames']-1)*args.rate+1 for c in clips.values()),
                      clips=list(clips), bones=sorted(selected), pair_count=len(pairs),
                      severe=severe, review=len(issues)-severe, issues=issues)
        lines = [f"{hero} {len(clips)} clips, {severe} severe, {len(issues)-severe} review"]
        for h in issues[:args.top]:
            lines.append(f"  {h['level']} {h['clip']}@{h['frame']:g} {'/'.join(h['pair'])} {h['depth']:.3f}px")
        status = int(bool(args.check and severe))
    except (OSError, ValueError, KeyError, TypeError, IndexError) as error:
        result = dict(hero=hero, stage=stage, error=str(error))
        lines, status = [f'{hero} ERROR {error}'], 2
    report.parent.mkdir(parents=True, exist_ok=True)
    temp = report.with_suffix(f'.{os.getpid()}.tmp')
    temp.write_text(json.dumps(result, indent=2, ensure_ascii=False), 'utf8')
    temp.replace(report)
    return status, '\n'.join(lines)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('heroes', nargs='*', help='Default: available first-batch files')
    parser.add_argument('--only', help='Comma-separated clip IDs')
    parser.add_argument('--final', action='store_true', help='Use Blender readback tracks')
    parser.add_argument('--eps', type=float, default=.45, help='Report penetrations over this many pixels')
    parser.add_argument('--severe', type=float, default=1.25, help='Flag large penetrations at this depth')
    parser.add_argument('--rate', type=int, default=1, help='Samples per frame interval')
    parser.add_argument('--top', type=int, default=5, help='Max lines per hero on stdout')
    parser.add_argument('--jobs', type=int, default=3, help='Concurrent hero checks')
    parser.add_argument('--check', action='store_true', help='Return 1 on severe penetration')
    args = parser.parse_args()
    if args.jobs < 1 or args.rate < 1 or args.top < 0 or not 0 <= args.eps < args.severe < math.inf:
        parser.error('Expected positive jobs/rate, nonnegative top and 0 <= eps < severe')
    directory = OUT/('final' if args.final else 'raw')
    heroes = list(dict.fromkeys(args.heroes)) or [n for n in HEROES if (directory/(n+'.json')).is_file()]
    if not heroes or set(heroes) - set(HEROES):
        parser.error(f'No available tracks or invalid first-batch IDs: {sorted(set(heroes) - set(HEROES))}')
    tasks = [(h, args) for h in heroes]
    status = 0
    if len(tasks) == 1 or args.jobs == 1:
        for task in tasks:
            code, text = verify(task)
            print(text, flush=True)
            status = max(status, code)
    else:
        with ProcessPoolExecutor(max_workers=min(args.jobs, len(tasks))) as pool:
            for code, text in pool.map(verify, tasks):
                print(text, flush=True)
                status = max(status, code)
    return status


if __name__ == '__main__':
    raise SystemExit(main())
