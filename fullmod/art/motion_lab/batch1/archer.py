"""A surgical pass on the approved solo archer. Positions are in model pixels."""
import json
from math import cos, exp, pi, sin
from pathlib import Path

from compose import quat
from motions import skeleton_solo as bow
from motions.archery import add, angles, apply, compose, inv, mix, mul, ramp, sub, window
from motions.skeleton_reactions import _world
from skeleton_studio import check_nocks, check_states


SOURCE = Path(__file__).resolve().parents[4] / "target/motionlab/skeleton-v2/raw/skeleton.json"


def _marks(clip, *points):
    # Authored event indices are zero-based. Only the viewer labels start at one.
    clip["marks"] = [dict(frame=f + 1, label=label) for f, label in points]


def _write(clip, frames):
    """Replace only channels explicitly authored here, preserving the other raw tracks."""
    assert len(frames) == clip["frames"]
    for key in frames[0]:
        track = []
        for frame in frames:
            values = list(frame[key])
            values.extend([0, 0, 0, 0, 0, 0, 1, 1, 1][len(values):])
            q = quat(*values[:3])
            if track and sum(a*b for a, b in zip(track[-1][3:7], q)) < 0:
                q = [-v for v in q]
            track.append([round(v, 6) for v in (*values[3:6], *q, *values[6:])])
        clip["tracks"][key] = track


def _throw(clip, bones):
    """Meet the returning grip, stop the spin, yield at elbow then recover the wrist."""
    release, turn, catch = 21, 36, 51
    frames, palms = [], []
    for f in range(clip["frames"]):
        p = bow.pose("q", f / (clip["frames"] - 1))
        # Keep the throwing arm outside the chest until the elbow opens.
        reach = window(f, 41, 49, 51, 55)
        absorb = window(f, 51, 55, 56, 63)
        p["hand"] = add(p["hand"], (-.65*reach - 1.25*absorb, -.8*reach + .35*absorb,
                                     -2.6*reach + 1.25*absorb))
        # Eye line leads the returning blade. The body and bow continue their old recovery.
        p["look"] -= 14*window(f, 34, 48, 52, 62)
        # Counter the shoulder roll through the throw, tipping the chin
        # inward as the raised bow-side pauldron passes beneath the jaw.
        p["tilt"] += 10*window(f, 0, 5, 16, 20) - 18*window(f, 18, 25, 35, 43)
        p["nod"] += 10*window(f, 17, 24, 35, 42) + 7*absorb
        pose = bow.rig(p, bones)
        pose["head"].extend([0, -.68*window(f, 0, 5, 36, 43), 0])
        snap = window(f, 17, 22, 23, 32)
        set_wrist = window(f, 6, 14, 16, 21)
        pose["right_hand"] = [7 - 18*set_wrist + 20*snap + 13*reach - 16*absorb,
                              26*set_wrist - 32*snap - 33*reach + 19*absorb,
                              9*snap + 11*reach - 13*absorb]
        w = _world(bones, pose)
        palms.append(sub(w["right_hand"][0], w["root"][0]))
        frames.append({k: pose[k] for k in ("right_arm", "right_forearm", "right_hand", "head")})

    for f, pose in enumerate(frames):
        # Half-turn of the wrist hands the weapon off to a free spinning plane.
        # The grip, not a blade tip, must coincide with the palm at both contacts.
        u = max(0., min(1., (f-release)/(catch-release)))
        pos = palms[f]
        if release < f < catch:
            pos = add(mix(palms[release], palms[catch], u),
                      (-3.6*sin(2*pi*u), -1.65*sin(pi*u), -24*sin(pi*u)))
        from_hand = window(f, 1, 7, 11, release)
        brake = window(f, catch, 55, 56, 63)
        spin = 1440*(u - .32*sin(2*pi*u)/(2*pi))
        size = .001 + .999*window(f, 1, 7, 56, 63)
        pose[bow.DART] = [8*sin(2*pi*u) - 9*brake, 180 + 65*from_hand + spin + 28*brake,
                          32*cos(pi*u) + 22*brake, *pos, size, size, size]
    _write(clip, frames)
    clip["cue"] = "侧身引镖，右腕甩出。视线先追到回程，掌心迎住镖柄，折肘卸力再收腕。演示台压缩了飞行距离和时间。"
    _marks(clip, (3, "取镖"), (12, "引肩"), (release, "甩腕脱手"), (turn, "折返"),
           (48, "迎镖"), (catch, "接镖"), (55, "屈肘卸力"))


def _evade(clip, bones):
    """Plant the rear foot before the front one, then step out of the brake."""
    frames = []
    for f in range(clip["frames"]):
        p = bow.pose("e", f / (clip["frames"] - 1))
        # Preserve the armature above the hips. Transfer root lift into the hip
        # height so that both ankles can be solved against different ground contacts.
        takeoff = ramp(f, 6, 14)
        lift = -2.95*takeoff*(1-ramp(f, 15, 22))
        p["down"] += p["lift"]-lift
        p["lift"] = lift
        # Settle over the rear heel rather than driving the shin through the floor.
        p["down"] += .2*window(f, 21, 25, 26, 32)
        p["shift"] -= 1.45*window(f, 16, 22, 23, 28)
        p["drift"] += .95*window(f, 15, 21, 23, 29) + 1.15*window(f, 21, 25, 27, 33)
        p["lean"] += 5*window(f, 21, 25, 26, 32)
        p["tail"] -= 10*window(f, 22, 26, 27, 34)
        # Rear leg extends while the lead knee stays folded through the flight.
        # After the brake, pick up each foot in turn instead of sliding the soles.
        back = ramp(f, 6, 19) * (1-ramp(f, 26, 34))
        front = ramp(f, 15, 25) * (1-ramp(f, 32, 38))
        p["leg_r"] = (-2.85 - .65*back,
                      3.2*window(f, 6, 12, 14, 22) + 1.3*window(f, 26, 30, 30, 34),
                      2 + 5.1*back)
        p["leg_l"] = (2.85 + .82*window(f, 6, 19, 32, 38),
                      2.4*window(f, 8, 14, 20, 26) + .7*window(f, 32, 35, 35, 38),
                      -2 - 1.1*window(f, 6, 14, 16, 24) + 3.05*front)
        frames.append(bow.rig(p, bones))
    _write(clip, frames)
    clip["cue"] = "蹬地后仰，后脚先撑住，前膝随落地再压低。步幅按演示台缩短。强化后的普攻见「滑步后 · 快速连射」。"
    _marks(clip, (3, "屈膝"), (6, "蹬地"), (14, "收膝跃退"), (22, "后脚着地"),
           (26, "前脚制动"), (31, "换重心"))


def _shafts(bones):
    # The old cluster is now a rig pivot. It is already stowed at .001 in every
    # other clip. Reuse the exact shafts, feathers and bone heads from that mesh.
    old = bones["rain_arrow"]
    boxes = old["boxes"]
    assert len(boxes) == 28
    old["boxes"] = []
    for i in range(7):
        parts = boxes[4*i:4*i+4]
        tip = parts[-1]["v"]
        x, _, z = (sum(v[k] for v in tip)/8 for k in range(3))
        for part in parts:
            part["v"] = [[a-x, b, c-z] for a, b, c in part["v"]]
        name = f"fx_rain_arrow_{i+1}"
        bones[name] = dict(parent="rain_arrow", offset=[0, 0, 0], rotation=[0, 0, 0], boxes=parts)
        yield name, x, z


def _rain(f, i, x, z):
    if f in (0, 107):
        return [0, 0, 0]
    # Four pulses, always 24 frames apart. Land near to far within each wave.
    wave = min(3, max(0, (f-15)//24))
    age = f - (25 + 24*wave + (1, 2, 0, 1, 0, -1, 3)[i])
    fall = 6 if not wave else 8
    if age <= -fall or age >= 9:
        return [0, 0, 0, 0, -12, -20, .001, .001, .001]
    progress = 1 + min(0., age/fall)
    drop = 31*(1 - .65*progress - .35*progress*progress)
    size = .001 + .999*window(age, -fall, 2-fall, 5, 9)*(1-ramp(f, 101, 105))
    # Each shaft rotates around its embedded tip, not around its centre.
    rebound = 6*sin(age*1.92)*exp(-.44*age) if age > 0 else 0.
    sx = x*(1.12 + .07*wave) + .55*sin(i*3 + wave)
    sz = -20.75 - wave*3.7 + z*.92 + .35*cos(i*2 + wave)
    return [-7 - i % 3 + rebound, 4*wave-6, sx*.9 - rebound*.45,
            sx + .015*sx*drop, -.09-drop, sz + .13*drop, size, size, size]


def _volley(clip, bones):
    shafts = list(_shafts(bones))
    frames = []
    for f in range(clip["frames"]):
        t = f / (clip["frames"] - 1)
        p = bow.pose("r", t)
        # Widen the base before the back arches. Both hands stay on the old
        # grip/nock plane. The upper body recoils only after the arrow clears.
        brace = window(f, 1, 12, 21, 30)
        peak = window(f, 7, 13, 14, 18)
        punch = window(f, 13, 16, 17, 20)
        recoil = window(f, 18, 22, 23, 36)
        p["leg_l"] = (2.85 + .44*brace, 1.55*window(f, 1, 6, 7, 12)
                      + .9*window(f, 21, 25, 25, 30), -2 - 2.3*brace)
        p["down"] += .62*brace - .55*punch + .56*recoil
        p["drift"] += .8*peak - .65*punch + 1.18*recoil
        p["tail"] += 9*peak - 18*punch + 12*recoil
        p["lean"] -= 4*peak + 5*recoil
        p["pitch"] -= 14*window(f, 22, 26, 32, 40)
        p["nod"] += 16*window(f, 31, 52, 66, 102)
        p["look"] -= 6*window(f, 34, 49, 55, 73)
        p["jaw"] += 8*recoil
        # Damp the limb oscillation using the existing limb/string constraints.
        if 19 <= f <= 31:
            p["draw"] += .091*sin((f-18)*1.66)*exp(-.27*(f-19))
        pose = bow.rig(p, bones)
        # Anchor the guide arrow to the actual release, not the old stance.
        if f == clip["contact"]:
            start, axes = _world(bones, pose)["arrow"]
        elif clip["contact"] < f <= clip["contact"] + 6:
            dt = (f - clip["contact"])/clip["fps"]
            travel = 10 + bones["bow_string_top"]["offset"][1]
            distance = (travel*(dt/bow.BRACE_TIME)**1.5 if dt < bow.BRACE_TIME else
                        travel + (dt-bow.BRACE_TIME)*207)
            target = add(start, mul(axes[1], distance))
            pos, axis = _world(bones, pose)["weapon"]
            size = 1 - .999*ramp(dt, .132, .171)
            pose["arrow"] = [*angles(compose(inv(axis), axes)), *apply(inv(axis), sub(target, pos)),
                             size, size, size]
        pose["rain_arrow"] = bow.HIDDEN[:] if f < 10 or f >= 106 else [0, 0, 0]
        for i, (key, x, z) in enumerate(shafts):
            pose[key] = _rain(f, i, x, z)
        frames.append(pose)
    check_nocks("r", frames, bones)
    _write(clip, frames)
    clip["cue"] = "跨步扎稳，仰身满弓，前送放箭后肩背回震。四轮骨箭每隔 0.6 秒推进，箭尖先后扎地，箭尾回颤。演示台压缩了距离。"
    _marks(clip, (4, "跨步"), (13, "满弓"), (16, "仰射"), (22, "回震"),
           (25, "第一轮"), (49, "第二轮"), (73, "第三轮"), (97, "第四轮"))


def payload():
    data = json.loads(SOURCE.read_text("utf8"))
    clips = {c["id"]: c for c in data["clips"]}
    assert data["id"] == "skeleton" and len(clips) == 26
    for key, length, refine in (("q", 65, _throw), ("e", 39, _evade), ("r", 108, _volley)):
        clip = clips[key]
        assert clip["fps"] == 40 and clip["frames"] == length
        refine(clip, data["bones"])
    check_states(data["clips"])
    return data
