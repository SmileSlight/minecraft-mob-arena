"""Check Pillager motion tracks before or after Blender baking.

    python -B fullmod/art/motion_lab/verify_pillager_clearance.py --raw --only attack,r --detail
    python -B fullmod/art/motion_lab/verify_pillager_clearance.py --rate 2 --check

Depths are in model pixels, frame numbers start at one as in the viewer, and
box IDs start at zero. Measure the original poses, not the reviewer's edits.
"""
import argparse
from itertools import product
import json
import math
from pathlib import Path

import numpy as np

from verify_skeleton_clearance import collision, frame_ranges, world


ROOT = Path(__file__).resolve().parents[3] / 'target/motionlab/pillager-v1'
SIDES = ('right', 'left')
ARMS = {s: [s+'_'+k for k in ('hand', 'forearm', 'arm')] for s in SIDES}
LEGS = {s: [s+'_'+k for k in ('leg', 'shin', 'foot')] for s in SIDES}
UPPER = ARMS['right'] + ARMS['left']
LOWER = LEGS['right'] + LEGS['left']
CORE = ['body', 'hips', 'head']
REQUIRED = set(UPPER + LOWER + CORE + ['weapon'])
ARMOR = ['hat', 'pauldron_right', 'pauldron_left', 'ammunition_band',
         'finale_cartridge', 'smoke_tin', 'powder_pouch', 'coat_left', 'coat_right']


def checks(weapons):
    """Adjacent joint seams and cloth are not rigid limb contacts."""
    yield from product(weapons, CORE + UPPER + LOWER)
    yield from product(ARMS['right'], ARMS['left'])
    yield from product(LEGS['right'], LEGS['left'])
    yield from product(UPPER, LOWER + ['head', 'hips'])
    for side in SIDES:
        hand, forearm, arm = ARMS[side]
        _, shin, foot = LEGS[side]
        yield hand, arm
        yield hand, 'body'
        yield forearm, 'body'
        # Check the elbow end of the sleeve, excluding its shoulder socket.
        yield arm, 'body'
        yield from product([shin, foot], CORE)


def part(box):
    """Classify the crossbow in bind space (+Y downrange, +Z down)."""
    x, y, z = np.mean(box['v'], axis=0)
    if abs(x) > 2:
        return 'limb'
    if y < -1.5:
        return 'stock'
    if z < -3.2:
        return 'chamber'
    if z >= -.7 and abs(y) < 1.1:
        return 'grip'
    if z >= -.7 and y > 4:
        return 'foregrip'
    return 'rail'


def sleeve(geometry, bone):
    """Crop the shoulder socket from the adjacent sleeve/body check only."""
    v = geometry[0].copy()
    for i, box in enumerate(bone['boxes']):
        y = np.asarray(box['v'])[:, 1]
        if y.min() >= 2:
            continue
        if y.max() <= 2:
            # Collapse trim attached entirely to the shoulder socket.
            v[:, i] = v[:, i, :1]
            continue
        edge = np.argmax(np.abs(y[[1, 2, 4]] - y[0]))
        start = np.flatnonzero(y < 2)
        end = start ^ (1 << edge)
        if np.any(y[end] < 2):
            continue  # Leave slanted accessories intact.
        f = (2 - y[start]) / (y[end] - y[start])
        v[:, i, start] += f[None, :, None] * (v[:, i, end] - v[:, i, start])
    return v, v.min(axis=2), v.max(axis=2)


def check_grips(bones, clip):
    """Measure the two wrist sockets along the weapon rail, including recoil."""
    key = clip['id']
    normal = ('idle','ready','walk','move','sprint','strafe_l','strafe_r',
              'attack','q','last','hip','e','slide_attack')
    if key not in normal + ('aim','track','fire','finale','r'):
        return  # Loading the drum, throwing smoke and working the pawl all release the grip.
    points = {'right_hand': [0,0,0], 'left_hand': [0,0,0],
              'lever': [.75,4.95,1.27], 'weapon': [0,0,0]}
    probes = {name: dict(bone, boxes=[{'v': [points[name]]*8}] if name in points else [])
              for name, bone in bones.items()}
    probes['weapon']['boxes'][0]['v'][1] = [0,1,0]
    g = dict(world(probes, clip))
    frames = slice(round(1.35*clip['fps']), round(5.*clip['fps'])+1) if key == 'r' else slice(None)
    palm, trigger, grip, rear = (g[n][0][frames,0,0] for n in ('left_hand','right_hand','lever','weapon'))
    axis = g['weapon'][0][frames,0,1]-rear
    if np.linalg.norm(palm-grip, axis=1).max() > .03:
        raise ValueError(f'{key}: support hand lost the foregrip')
    gap = ((palm-trigger)*axis).sum(axis=1)
    if key in normal:
        # Includes the 1.09 px rearward pump stroke.
        if gap.min() < 5.90 or gap.max() < 7.0 or gap.max() > 7.10:
            raise ValueError(f'{key}: ordinary shooting grip outside mid-rail')
    elif gap.min() < 9.55 or gap.max() > 9.67:
        raise ValueError(f'{key}: bombard grip outside front rail')


def check_kit(bones, clip):
    """Check the actual left-hand/pawl contacts, lock and detached throw."""
    key = clip['id']
    if key not in ('deploy','stow','cancel','to_run','r'):
        return
    # A point at each pivot follows the same parent transforms and scale as
    # the meshes. Use the baked channels, independent of the generator IK.
    probes = {name: dict(bone, boxes=[{'v': [[0,0,0]]*8}]
                         if name in ('left_hand','sleeve_bolt') else [])
              for name, bone in bones.items()}
    pivots = dict(world(probes, clip))
    hand, pin = (pivots[name][0][:,0,0] for name in ('left_hand','sleeve_bolt'))
    distance = np.linalg.norm(hand-pin, axis=-1)
    fps = clip['fps']
    sleeve = np.asarray(clip['tracks']['sleeve'])
    lock = np.asarray(clip['tracks']['sleeve_bolt'])
    tip = np.asarray(clip['tracks']['sleeve_tip'])

    def require(condition, event):
        if not condition:
            raise ValueError(f'{key}: {event}')
    f = lambda seconds: round(seconds*fps)
    if key != 'stow':
        require(distance[f(.35):f(1.025)+1].max() < .03, 'left palm lost the kit')
        require(sleeve[f(.575),1] > 3 and abs(sleeve[f(.8),1]) < .01, 'kit must slide into place')
        require(lock[f(.975),1] < -1.8 and tip[f(1.1),1] > 3., 'pawl must extend barrel')
    if key != 'deploy':
        s = len(hand)-1-f(1.7)
        require(distance[s+f(.325):s+f(.85)+1].max() < .03, 'left palm lost the unlatching grip')
        require(sleeve[s+f(.7),1] > 3 and lock[s+f(.425),1] < -1.8, 'kit must unlock and slide off')
        require(distance[s+f(1.22)] > 9 and sleeve[s+f(1.38),7] > .99, 'kit must fly before disappearing')
    if key == 'r':
        fitted = sleeve[f(1.35):f(5.)]
        require(np.max(np.abs(fitted[:,:3])) < .001 and fitted[:,7:].min() > .99,
                'kit slipped during salvo')


def inspect(bones, clip, args):
    if args.check and not args.ground_only:
        check_grips(bones, clip)
        check_kit(bones, clip)
    geometry = dict(world(bones, clip, args.rate))
    missing = REQUIRED - geometry.keys()
    if missing:
        raise ValueError(f'Missing geometry {sorted(missing)}')
    weapons = ['weapon'] + [n for n in geometry if n in ('drum', 'lever', 'sleeve', 'sleeve_bolt', 'sleeve_tip') or n.startswith('chamber_')]
    parts = [part(box) for box in bones['weapon']['boxes']]
    # Palms wrap the grip and touch the adjoining lower rail. Check the
    # remaining sections against the hands, including the chamber and stock.
    grip = {'right_hand': 'grip', 'left_hand': 'foregrip'}
    pairs = [] if args.ground_only else list(checks(weapons))
    if args.armor and not args.ground_only:
        pairs += list(product(weapons + ['left_hand', 'right_hand'],
                              [n for n in ARMOR if n in geometry]))
    totals = set()
    lines = []
    # The boots, greaves, knees and coat hems must stay above the authoring
    # floor even when the viewer offsets an entire model to fit its first pose.
    for name in LOWER + ['coat_left', 'coat_right', 'sleeve', 'sleeve_tip', 'sleeve_bolt']:
        if name not in geometry:
            continue
        depths = geometry[name][2][:, :, 1] - 24
        if name.startswith('sleeve'):
            # Ignore the collapsed carry volume in non-ultimate clips.
            size = (geometry[name][2] - geometry[name][1]).max(axis=(1,2))
            depths[size < .02] = 0
        frames = np.flatnonzero(depths.max(1) > args.eps)
        if len(frames):
            totals.update(frames)
            sample, box = np.unravel_index(depths.argmax(), depths.shape)
            depth = depths[sample, box]
            line = (f'hit {name}/floor x{len(frames)} max={depth:.3f}'
                    f'@{1 + sample / args.rate:g} [{box}]')
            if args.detail:
                line += ' ' + frame_ranges(frames, args.rate)
            lines.append((False, -depth, line))
    for a, b in pairs:
        if a in ('lever', 'sleeve_bolt') and b == 'left_hand' and not args.contacts:
            continue
        g = geometry[a]
        indices = None
        if a == 'weapon' and b in grip and not args.contacts:
            indices = np.flatnonzero([p != grip[b] for p in parts])
            g = tuple(item[:, indices] for item in g)
        if a in ('left_arm', 'right_arm') and b == 'body':
            g = sleeve(g, bones[a])
        groups = {}
        for depth, sample, i, j in collision(g, geometry[b], args.eps):
            if not np.any(g[2][sample, i] > g[1][sample, i]):
                continue
            if a.startswith('sleeve') and np.max(g[2][sample] - g[1][sample]) < .02:
                continue  # Hidden telescoping barrel.
            if indices is not None:
                i = indices[i]
            kind = 'armor' if b in ARMOR else 'hit'
            if ((a == 'weapon' and parts[i] == grip.get(b)) or
                    (a == 'weapon' and b == 'left_hand' and parts[i] == 'rail' and depth <= .25) or
                    (a in ('lever', 'sleeve_bolt') and b == 'left_hand')):
                if not args.contacts:
                    continue
                kind = 'hold'
            if kind == 'hit':
                totals.add(sample)
            groups.setdefault(kind, []).append((depth, sample, i, j))
        for kind, hits in groups.items():
            depth, sample, i, j = max(hits)
            frame_set = {h[1] for h in hits}
            section = '.' + parts[i] if a == 'weapon' else ''
            out = (f'{kind} {a}{section}/{b} x{len(frame_set)} '
                   f'max={depth:.3f}@{1 + sample / args.rate:g} [{i},{j}]')
            if args.detail:
                out += ' ' + frame_ranges(frame_set, args.rate)
            lines.append((kind != 'hit', -depth, out))
    print(clip['id'], f'{len(totals)} affected samples' if totals else 'clear', flush=True)
    for _, _, line in sorted(lines)[:args.top]:
        print(' ', line)
    return bool(totals)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group()
    source.add_argument('src', nargs='?', type=Path)
    source.add_argument('--raw', action='store_true', help='Use pre-bake tracks')
    parser.add_argument('--only', help='Comma-separated clip IDs')
    parser.add_argument('--eps', type=float, default=.15, help='Ignore overlaps up to this many model pixels')
    parser.add_argument('--rate', type=int, default=1, help='Samples per frame interval')
    parser.add_argument('--top', type=int, help='Show only the deepest N contacts per clip')
    parser.add_argument('--detail', action='store_true', help='Include all affected frame ranges')
    parser.add_argument('--contacts', action='store_true', help='Include intentional grip contacts')
    parser.add_argument('--armor', action='store_true', help='Report decorative contacts separately')
    parser.add_argument('--ground-only', action='store_true', help='Check only legs and coat against the floor')
    parser.add_argument('--check', action='store_true', help='Exit 1 on unexpected contacts')
    args = parser.parse_args()
    if args.rate < 1 or not math.isfinite(args.eps) or args.eps < 0:
        parser.error('--rate must be positive and --eps must be finite and nonnegative')
    path = args.src or ROOT / ('raw' if args.raw else 'final') / 'pillager.json'
    try:
        data = json.loads(path.read_text('utf8'))
        if data['id'] != 'pillager' or not data['clips']:
            raise ValueError('Expected Pillager animation tracks')
        clips = {c['id']: c for c in data['clips']}
        names = dict.fromkeys(c.strip() for c in args.only.split(',')) if args.only else clips
        if names.keys() - clips.keys():
            raise ValueError(f'Unknown clip IDs: {sorted(names.keys() - clips.keys())}')
        failed = sum(inspect(data['bones'], clips[n], args) for n in names)
    except (OSError, ValueError, KeyError) as error:
        parser.error(str(error))
    print(f'{len(names) - failed}/{len(names)} clips clear at {args.eps:g} px tolerance')
    return int(args.check and failed > 0)


if __name__ == '__main__':
    raise SystemExit(main())
