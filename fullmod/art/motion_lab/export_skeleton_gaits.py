"""Retarget the approved Skeleton review cycles to MultiJointHumanoidRig.

Run after skeleton_studio.py's Blender pass. The mod uses the existing textured
character and held item. No preview mesh or motion-lab UI ships in this file.
"""
from __future__ import annotations

import argparse
import json
from math import radians, pi, isfinite
from pathlib import Path
from struct import pack

from motions.archery import (ZERO, add, sub, mul, angles, apply, compose, inv,
                             length, rot, unit, chain, cross)

LAB = Path(__file__).resolve().parent
SOURCE = LAB.parents[2] / 'target/motionlab/skeleton-v2/final/skeleton.json'
DEST = LAB.parents[1] / 'src/client/resources/assets/mobarena/animations/skeleton.gaits'
GAITS = ('walk', 'move', 'sprint')
BONES = ('root', 'pelvis', 'spine', 'chest', 'head', 'quiver',
         'upper_arm_l', 'forearm_l', 'hand_l', 'upper_arm_r', 'forearm_r', 'hand_r',
         'thigh_l', 'shin_l', 'foot_l', 'thigh_r', 'shin_r', 'foot_r')
PRECISION = 8192


def orientation(row):
    x, y, z, w = row[3:7]
    s = 2 / (x*x + y*y + z*z + w*w)
    return ((1-s*(y*y+z*z), s*(x*y+w*z), s*(x*z-w*y)),
            (s*(x*y-w*z), 1-s*(x*x+z*z), s*(y*z+w*x)),
            (s*(x*z+w*y), s*(y*z-w*x), 1-s*(x*x+y*y)))


def retarget(bones, tracks, frame):
    def sample(name):
        track = tracks[name]
        return track[frame if len(track) > 1 else 0]

    def matrix(name):
        return orientation(sample(name))

    # The source chest pivots 2 px above the hip. The game spine pivots
    # 4 px above the hip, with the chest a further 8 px above that.
    chest = matrix('chest')
    quiver = rot(*bones['quiver']['rotation'])
    delta = {key: ZERO for key in BONES}
    delta['pelvis'] = sample('hips')[:3]
    delta['spine'] = add((0, 2, 0), mul(chest[1], -2))
    rotations = {
        'root': ZERO, 'pelvis': angles(matrix('hips')), 'spine': angles(chest),
        'chest': ZERO, 'head': angles(matrix('head')),
        'quiver': sub(angles(compose(quiver, matrix('quiver'))), bones['quiver']['rotation']),
    }
    for side, suffix, sign in (('left', '_l', 1), ('right', '_r', -1)):
        upper = matrix(side + '_arm')
        lower = compose(upper, matrix(side + '_forearm'))
        shoulder = bones[side + '_arm']['offset']
        elbow = bones[side + '_forearm']['offset']
        palm = bones[side + '_hand']['offset']
        delta['upper_arm'+suffix] = sub(shoulder, (5*sign, -8, 0))
        # Re-solve the authored wrist path on 6+4 px arms instead of
        # stretching the short review upper arm and detaching the glove.
        grip = add(apply(upper, elbow), apply(lower, palm))
        names = ('upper_arm'+suffix, 'forearm'+suffix, 'hand'+suffix)
        chain(rotations, names, (6, 4), grip, upper[1], None)
        arm = rot(*rotations[names[0]])
        wrist = compose(arm, rot(*rotations[names[1]]))
        assert length(sub(grip, add(mul(arm[1], 6), mul(wrist[1], 4)))) < 1.e-4
        if side == 'left':
            # The held-item layer rotates X by -90 and Y by 180. The mirrored
            # left-hand item display adds a -4 degree roll. Cancel that tilt,
            # preserving the authored bow axis perpendicular to the forearm.
            axis = wrist[1]
            tip = compose(lower, matrix('left_hand'))[2]
            across = unit(cross(axis, tip))
            basis = compose((across, axis, cross(across, axis)), rot(z=45))
            hand = compose(inv(wrist), compose(basis, rot(y=-4)))
            rotations[names[2]] = angles(hand)
            stave = compose(hand, compose(rot(-90), compose(rot(y=180), rot(z=-4))))[1]
            assert abs(stave[1]) < 1e-5
        else:
            rotations[names[2]] = angles(matrix('right_hand'))

        # Match the old heel and toe in world space. The boot's pivot sits
        # 0.5 px lower on the game rig, so offset it along the posed boot Y.
        upper = matrix(side + '_leg')
        lower = compose(upper, matrix(side + '_shin'))
        boot = compose(lower, matrix(side + '_foot'))
        delta['thigh'+suffix] = sub(bones[side + '_leg']['offset'], (1.9*sign, 0, 0))
        ankle = add(apply(upper, bones[side + '_shin']['offset']),
                    apply(lower, bones[side + '_foot']['offset']))
        goal = add(ankle, mul(boot[1], .5))
        names = ('thigh'+suffix, 'shin'+suffix, 'foot'+suffix)
        chain(rotations, names, (6, 4.5), goal, upper[1], boot, knee=True)
        thigh = rot(*rotations[names[0]])
        calf = compose(thigh, rot(*rotations[names[1]]))
        assert length(sub(goal, add(mul(thigh[1], 6), mul(calf[1], 4.5)))) < 1.e-4
    return [value for key in BONES for value in (*delta[key], *map(radians, rotations[key]))]


def export(source, dest):
    data = json.loads(source.read_text('utf-8'))
    if data['id'] != 'skeleton':
        raise ValueError('Expected the Skeleton studio export')
    clips = {c['id']: c for c in data['clips']}
    payload = bytearray(b'SKG1')
    payload.extend(pack('>B', len(BONES)))
    for key in BONES:
        payload.extend(pack('>H', len(key)))
        payload.extend(key.encode('ascii'))
    for gait in GAITS:
        clip = clips[gait]
        rows = [retarget(data['bones'], clip['tracks'], i) for i in range(clip['frames'])]
        # All Euler channels must be continuous across the loop; no +/-pi
        # discontinuities may be sent to the game's linear layer blender.
        assert clip['loop'] and max(abs(a-b) for a,b in zip(rows[0], rows[-1])) < .001
        for a, b in zip(rows, rows[1:]):
            for k, (old, new) in enumerate(zip(a, b)):
                if k%6 >= 3 and abs(new-old) >= pi:
                    raise ValueError(f'{gait}: {BONES[k//6]} wraps through pi')
        payload.extend(pack('>H', len(rows)-1))
        for row in rows[:-1]:
            if not all(isfinite(value) for value in row):
                raise ValueError(f'{gait}: non-finite pose')
            payload.extend(pack('>' + 'h'*len(row), *(round(value*PRECISION) for value in row)))
        print(f'{gait}: {len(rows)-1} cyclic poses')
    dest.parent.mkdir(exist_ok=True, parents=True)
    dest.write_bytes(payload)
    print(f'{dest}: {len(payload)} bytes')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--source', type=Path, default=SOURCE)
    parser.add_argument('--output', type=Path, default=DEST)
    args = parser.parse_args()
    export(args.source, args.output)
