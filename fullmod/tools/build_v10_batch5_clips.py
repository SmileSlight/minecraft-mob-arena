"""Author the gel, basalt, fuse and reef families in millisecond local joint space.

Move loops add contact detail to the terrain-aware stride/hop already evaluated by
MonsterCostumePose. Cast tracks intentionally leave the core hop and unit travel
to the server. Positive Y is down, and negative Z is the direction of attack.
"""
from __future__ import annotations

import json
from functools import lru_cache
from math import cos, sin, tau

from build_v10_batch5_rigs import ASSETS, HEROES, SIDES, legs


def frame(time, rotation=None, pos=None, scale=None, easing="EASE_IN_OUT"):
    key = {"timeMs": round(time), "easing": easing}
    for name, values in (("rot", rotation), ("pos", pos), ("scale", scale)):
        if values is not None:
            key[name] = [round(v, 4) for v in values]
    return key


def wave(duration, make_pose, delay=0, beats=1):
    """Loop offset limbs without discontinuities, including during reverse travel."""
    return [frame(duration * step / (8 * beats),
                  **make_pose(sin(tau * (step / 8 - delay)), cos(tau * (step / 8 - delay))))
            for step in range(8 * beats + 1)]


def stroke(duration, *interior):
    return [frame(0), *interior, frame(duration, easing="EASE_OUT")]


@lru_cache(maxsize=len(HEROES))
def joint_names(hero):
    model = ASSETS / "costume_extensions" / (hero + ".json")
    return frozenset(json.loads(model.read_text(encoding="utf-8"))["bones"])


def emit(hero, name, duration, tracks, layer=4):
    loop = layer == 1
    bones = joint_names(hero)
    for bone, keys in tracks.items():
        if bone not in bones:
            raise ValueError(f"{hero}/{name} requires missing joint {bone}")
        times = [key["timeMs"] for key in keys]
        if times != sorted(set(times)) or times[0] != 0 or times[-1] != duration:
            raise ValueError(f"Invalid keyframe order {hero}/{name}/{bone}: {times}")
    clip = dict(id=f"{hero}/{name}", durationMs=duration, layer=layer, mask="FULL_BODY", loop=loop)
    out = ASSETS / "animations" / hero / (name + ".json")
    out.parent.mkdir(parents=True, exist_ok=True)
    # One readable line per track keeps the mechanical export small and diffable.
    lines = [f'  "{key}": {json.dumps(value)},' for key, value in clip.items()]
    rows = [f'    "{key}": {json.dumps(value, separators=(",", ":"))}' for key, value in tracks.items()]
    out.write_text("{\n" + "\n".join(lines) + '\n  "bones": {\n' +
                   ",\n".join(rows) + "\n  }\n}\n", encoding="utf-8")


def gel_loops():
    for name, duration, lift, spread in (("idle", 2480, .38, 0), ("ready", 1160, .61, .67),
                                         ("move", 780, 1.04, .23)):
        tracks = {}
        for side, sign in SIDES:
            tracks["gel_arm_" + side] = wave(duration, lambda a, b: dict(
                rotation=(5 * a - 12 * spread, sign * 6 * b, -sign * (3 * a + 7 * spread)),
                pos=(sign * spread, -spread - lift * a, -.73 * spread + .4 * b)), sign * .08)
            tracks["gel_palm_" + side] = wave(duration, lambda a, b: dict(
                rotation=(-8 * a, sign * (4 * a + 9 * spread), 7 * b),
                scale=(1 + .04 * a, 1 - .07 * a, 1 + .03 * a)), .16 + sign * .05)
            tracks["seed_" + side] = wave(duration, lambda a, b: dict(
                pos=(.1 * b, .17 * a, .15 * b), scale=(1 + .14 * a, 1 - .08 * a, 1)), .24)
            # Rare short blinks in the long idle. In combat the eyes stay narrowed.
            if name == "idle":
                tracks["pupil_" + side] = stroke(duration, frame(1370), frame(1440, scale=(1, .12, 1)),
                                                frame(1505), frame(1610))
            else:
                tracks["pupil_" + side] = wave(duration, lambda a, b: dict(
                    rotation=(0, 0, -sign * 3), scale=(1, .86 + .08 * a, 1)))
        tracks["mouth"] = wave(duration, lambda a, b: dict(scale=(1 + .09 * b, 1 + .12 * a, 1)))
        emit("slime", name, duration, tracks, 1)


def gel_strike(name, duration, gather, hit, reach, spread, rise, rebound):
    # The forearm starts first. Fingertips and the suspended seed lag the palm,
    # making the hit read even with the camera nearly directly above the mantle.
    tracks = {}
    for side, sign in SIDES:
        strength = .28 if name == "attack" and sign > 0 else 1
        delay = 24 if sign > 0 else 0
        draw = gather + delay
        peak = hit + delay
        back = peak + rebound
        tracks["gel_arm_" + side] = stroke(duration,
            frame(draw, (-16, -sign * 14, sign * 7), (-sign * .7, -.6, 1.1), easing="EASE_IN"),
            frame(peak, (12 * strength, sign * 16, -sign * 13), (sign * spread, rise, -reach * .38 * strength),
                  (1.07, .89, 1 + .27 * strength), "SNAP_OUT"),
            frame(back, (4, sign * 6, -sign * 6), (.34 * sign, .48, -.28 * reach * strength), easing="EASE_OUT"))
        tracks["gel_palm_" + side] = stroke(duration,
            frame(draw + 17, (23, sign * 14, -sign * 5), scale=(1.16, .84, .78)),
            frame(peak + 19, (-15, -sign * 13, 9 * sign), (0, .14, -reach * .34 * strength),
                  (1.28, 1.1, 1.08 + .38 * strength), "SNAP_OUT"),
            frame(back + 12, (6, -sign * 6, 7 * sign), scale=(.89, 1.18, .94), easing="OVERSHOOT"))
        tracks["seed_" + side] = stroke(duration, frame(draw + 25, pos=(0, .25, .35)),
            frame(peak + 48, pos=(0, -.26, -.56), scale=(1.55, 1.18, 1.25), easing="SNAP_OUT"),
            frame(back + 45, pos=(0, .17, .16), scale=(.74, .81, .83)))
        for finger in range(3):
            tracks[f"digit_{side}_{finger}"] = stroke(duration,
                frame(draw + 9, (31, 0, 0)),
                frame(peak + 25 + 8 * finger, (-22, (1 - finger) * 18, 0), scale=(1, 1, 1.4),
                      easing="SNAP_OUT"),
                frame(back + 37, (14, 0, 0), easing="EASE_OUT"))
    if name == "attack":
        tracks["shell"] = stroke(duration, frame(116, (0, -7, -3), scale=(1.08, .94, .96)),
            frame(210, (3, 10, 3), pos=(0, 0, -.71), scale=(.98, 1.03, 1.08), easing="SNAP_OUT"),
            frame(350, (-2, 3, 1), scale=(1.03, .98, 1)))
    elif name == "bank_shot":
        tracks["bubbles"] = stroke(duration, frame(82, scale=(.82, .86, .81)),
            frame(156, (0, 31, 0), scale=(1.11, 1.09, 1.08), easing="SNAP_OUT"),
            frame(360, (0, 64, 0), scale=(1.05, 1, 1.05)))
        tracks["face"] = stroke(duration, frame(120, (-4, 0, 0), pos=(0, -.42, 0)),
                               frame(238, (3, 0, 0), pos=(0, .35, 0)))
    elif name == "springboard":
        tracks["mouth"] = stroke(duration, frame(216, scale=(.76, 1.52, 1.18)),
            frame(300, pos=(0, -.15, -.72), scale=(1.44, .42, 1), easing="SNAP_OUT"),
            frame(444, scale=(.9, 1.24, 1)))
        tracks["bubbles"] = stroke(duration, frame(218, pos=(0, -.54, .68)),
                                   frame(332, pos=(0, .43, -.93), easing="SNAP_OUT"))
    else:
        # A rising central mass gives way to the settling edge, independent of
        # the legacy take-off, landing and post-split scales on the body bone.
        tracks["pebbles"] = stroke(duration, frame(gather, pos=(0, -.92, -.18)),
            frame(hit - 50, pos=(0, .8, 0)), frame(hit + 40, pos=(0, -1.3, .2), easing="SNAP_OUT"),
            frame(hit + 201, pos=(0, .44, .1)))
        tracks["core"] = stroke(duration, frame(gather, (0, -5, -2), pos=(0, .48, 0)),
            frame(hit - 93, (-7, 3, 1), pos=(0, -1.04, 0)),
            frame(hit + 16, (5, 0, 0), pos=(0, .96, -.26), scale=(1.13, .84, 1.08), easing="SNAP_OUT"),
            frame(hit + 159, (0, 0, 1), scale=(.96, 1.08, .97)))
        if name == "quiver":
            tracks["bubbles"] = stroke(duration, frame(235, (0, -18, -5), scale=(.7, .73, .71)),
                frame(482, (0, 12, 4), scale=(1, 1.05, 1)),
                frame(632, (0, 34, 12), scale=(1.27, .69, 1.26), easing="SNAP_OUT"),
                frame(865, (0, 53, 7), scale=(.88, 1.12, .85)))
    emit("slime", name, duration, tracks, 3 if name in ("attack", "bank_shot") else 4)


def basalt_loops():
    for name, duration, step, guard in (("idle", 2900, .27, 0), ("ready", 1380, .47, 1),
                                        ("move", 970, .72, .24)):
        tracks = {}
        for i in range(4):
            tracks[f"seam_{i}"] = wave(duration, lambda a, b: dict(
                pos=(0, a * .115, 0), scale=(1 + .018 * b, 1 + .12 * a, 1 + .018 * b)), i * .14)
        for side, sign in SIDES:
            tracks["cuff_" + side] = wave(duration, lambda a, b: dict(
                rotation=(-6 * guard + a * 5, sign * (guard * 10 + b * 4), b * 3),
                pos=(.3 * sign * guard, -1.2 * guard - step * b, -1.2 * guard + .36 * a)), sign * .13)
            tracks["basalt_fist_" + side] = wave(duration, lambda a, b: dict(
                rotation=(-7 * a, sign * 4 * b, -sign * (6 * a + 14 * guard))), .13 + sign * .13)
            tracks["lens_" + side] = wave(duration, lambda a, b: dict(
                rotation=(0, 0, sign * (a * 1.1 - guard * 2.1)), pos=(0, -.06 * b, -.04 * guard)))
        emit("magma_cube", name, duration, tracks, 1)


def basalt_strike(name, duration, load, hit, reach, lift, twist):
    tracks = {}
    for side, sign in SIDES:
        lead = sign < 0
        strength = .19 if name == "attack" and not lead else 1
        delay = 0 if lead else 22
        tracks["cuff_" + side] = stroke(duration,
            frame(load + delay, (-26, -sign * 14, -10 * sign), pos=(.45 * sign, -.95, .81)),
            frame(hit + delay, (lift * 2, 19 * sign, sign * twist * .64),
                  (.55 * sign, lift, -reach * strength * .54), easing="SNAP_OUT"),
            frame(hit + 134 + delay, (4, 7 * sign, 0), (.3 * sign, lift * .46, -.24 * reach * strength)))
        tracks["basalt_fist_" + side] = stroke(duration,
            frame(load + 10, (18, -sign * 9, 11 * sign), pos=(0, .41, .63)),
            frame(hit + delay + 21, (-6, sign * -14, sign * 23),
                  (0, .35 * lift, -.46 * reach * strength), (1.16, 1.1, 1.21), "SNAP_OUT"),
            frame(hit + 165, (5, -7 * sign, 4 * sign), pos=(0, .45, -.32), easing="EASE_OUT"))
        tracks["lens_" + side] = stroke(duration,
            frame(load, (0, 0, -sign * 4), scale=(1, .88, 1)),
            frame(hit + 13, (0, 0, sign * 3), pos=(0, -.12, -.19), scale=(1.04, 1.12, 1), easing="SNAP_OUT"))
    for i in range(5):
        delay = (4 - i if name == "splash" else i) * 16
        reach_factor = i * .25
        tracks[f"layer_{i}"] = stroke(duration,
            frame(load + delay, (0, -twist * reach_factor * .55, 0)),
            frame(hit + delay, (reach_factor * 3, twist * reach_factor, 0),
                  (0, -reach_factor * (.82 if name == "caldera" else .25), -.09 * reach_factor * reach),
                  easing="SNAP_OUT"),
            frame(hit + delay + 139, (0, -twist * reach_factor * .2, 0), easing="EASE_OUT"))
        if i < 4:
            tracks[f"seam_{i}"] = stroke(duration, frame(load + delay, scale=(.98, .83, .98)),
                frame(hit + delay + 28, scale=(1.065, 1.34, 1.07), easing="SNAP_OUT"),
                frame(hit + delay + 179, scale=(1.01, .92, 1.02)))
    if name == "vent":
        tracks["core"] = stroke(duration, frame(158, pos=(0, 0, -.31)),
            frame(218, pos=(0, 0, -1.22), scale=(1.07, 1, 1.26), easing="SNAP_OUT"),
            frame(437, pos=(0, 0, -.57), scale=(1.04, 1, 1.14)))
    if name == "spring":
        tracks["layer_0"] = stroke(duration, frame(68, scale=(1.07, .92, 1.07)),
            frame(223, scale=(.93, 1.08, .93)), frame(385, scale=(1.1, .88, 1.11), easing="SNAP_OUT"),
            frame(487, scale=(.97, 1.025, .97)))
    emit("magma_cube", name, duration, tracks, 3 if name in ("attack", "vent") else 4)


def fuse_loops(hero, charged):
    for name, duration, flex in (("idle", 2120, .27), ("ready", 1060, .62), ("move", 720, 1)):
        tracks = {}
        force = 1.18 if charged else 1
        for _, sign, front, leg in legs(charged):
            delay = .5 if (sign > 0) == front else 0
            bend = -1 if front else 1
            # The upper leg already follows ground travel. Fold during recovery
            # while counter-rotating the claw pad as it reaches the floor.
            amplitude = 21 if name == "move" else 7 if name == "ready" else 2
            tracks[leg + "_knee"] = wave(duration, lambda a, b: dict(
                rotation=(bend * amplitude * (.36 + .64 * a), 0, sign * flex * 3),
                pos=(0, -.23 * max(0, a) * flex, 0)), delay)
            tracks[leg + "_pad"] = wave(duration, lambda a, b: dict(
                rotation=(-bend * amplitude * (.32 + .47 * a), 0, -sign * 2 * flex)), delay + .085)
        for side, sign in SIDES:
            tracks["brow_plate_" + side] = wave(duration, lambda a, b: dict(
                rotation=(3 * a + 11 * flex, -sign * (5 * b + 3 * flex), 4 * sign * a)), .18 * sign)
        tracks["brush"] = wave(duration, lambda a, b: dict(
            rotation=(a * 5, (8 + 12 * flex) * b, 4 * a)), .17)
        tracks["sternum_clasp"] = wave(duration, lambda a, b: dict(
            scale=(1 + .1 * a, 1 + .10 * a, 1), pos=(0, 0, -.08 * (a + 1))), beats=2)
        pack = "capacitor_cup" if charged else "powder_tank"
        tracks[pack] = wave(duration, lambda a, b: dict(
            rotation=(2.4 * a * flex, 1.5 * b * force, 2.3 * b * flex),
            pos=(0, .2 * flex * b, 0)), .11)
        if charged:
            tracks["capacitor_crystal"] = wave(duration, lambda a, b: dict(
                rotation=(0, 8 * b, 1.4 * a), scale=(1 + .04 * b, 1 + .055 * a, 1 + .04 * b)), beats=2)
        else:
            tracks["fuse"] = wave(duration, lambda a, b: dict(
                rotation=(flex * 4 * a, 0, -3 * b * flex)), .21)
        emit(hero, name, duration, tracks, 1)


def fuse_charge(hero, charged):
    # BeginCast holds up to 40 legacy ticks. No impact or recoil in this clip:
    # the server can interrupt, discharge early or release at the cap.
    times = (0, 280, 540, 780, 1000, 1200, 1380, 1540, 1680, 1800, 1900, 2000)
    def build(input_pose):
        return [frame(t, **input_pose(t / 2000, (-1 if i % 2 == 0 else 1) * t / 2000))
                for i, t in enumerate(times)]
    tracks = {
        "body": build(lambda u, beat: dict(
            scale=(1 + .084 * u + .012 * beat, 1 - .029 * u, 1 + .073 * u + .01 * beat),
            pos=(0, .68 * u, 0))),
        "head": build(lambda u, beat: dict(
            rotation=(-7 * u + beat, 1.2 * beat, -.82 * beat), pos=(0, .32 * u, .49 * u))),
        "sternum_clasp": build(lambda u, beat: dict(
            scale=(1 + .34 * u + .065 * beat, 1 + .3 * u + .07 * beat, 1 + .37 * u),
            pos=(0, 0, -.31 * u))),
        "brush": build(lambda u, beat: dict(rotation=(-20 * u, 8 * beat, 0))),
    }
    for _, sign, front, leg in legs(charged):
        direction = -1 if front else 1
        tracks[leg + "_knee"] = build(lambda u, beat: dict(
            rotation=(direction * (12 * u + beat), 0, sign * 5 * u)))
        tracks[leg + "_pad"] = build(lambda u, beat: dict(
            rotation=(-direction * (11 * u + beat), 0, -sign * 5 * u)))
    for side, sign in SIDES:
        tracks["brow_plate_" + side] = build(lambda u, beat: dict(
            rotation=(-12 * u + 2 * beat, -sign * 11 * u, sign * 6 * u)))
        tracks["brow_tip_" + side] = build(lambda u, beat: dict(
            rotation=(13 * u, sign * 8 * u, 0), scale=(1, 1, 1 + .23 * u)))
    if charged:
        tracks["capacitor_cup"] = build(lambda u, beat: dict(
            rotation=(-11 * u, 3 * beat, 0), pos=(0, -.33 * u, .27 * u)))
        tracks["capacitor_crystal"] = build(lambda u, beat: dict(
            rotation=(0, 74 * u * u, 0), scale=(1 + .09 * u, 1 + .22 * u + .05 * beat, 1 + .09 * u)))
        for i, band in enumerate(("upper", "middle", "lower")):
            direction = 1 if i == 1 else -1
            tracks["storm_arc_" + band] = build(lambda u, beat: dict(
                rotation=(0, direction * (14 * u + 31 * u * u), 0),
                scale=(1 - .07 * u + .04 * beat, 1, 1 - .07 * u + .04 * beat)))
    else:
        tracks["powder_tank"] = build(lambda u, beat: dict(
            rotation=(-8 * u + beat, 0, 1.7 * beat), pos=(0, -.41 * u, .3 * u)))
        tracks["fuse"] = build(lambda u, beat: dict(rotation=(12 * u, 0, 6 * beat)))
    emit(hero, "spark_charge", times[-1], tracks)


def fuse_strike(hero, name, duration, prepare, hit, stance, thrust, surge):
    charged = hero == "charged_creeper"
    tracks = {}
    settle = hit + min(178, (duration - hit) * .56)
    for side, sign in SIDES:
        tracks["brow_plate_" + side] = stroke(duration,
            frame(prepare, (-15, -sign * 12, sign * 8)),
            frame(hit, (23, sign * 9, -sign * 6), pos=(0, .14, -.37), easing="SNAP_OUT"),
            frame(settle, (-5, sign * 4, 0)))
        tracks["brow_tip_" + side] = stroke(duration,
            frame(prepare + 11, (13, sign * 7, 0)),
            frame(hit + 17, (-16, -sign * 9, 0), scale=(1.03, 1.1, 1 + surge * .45), easing="SNAP_OUT"))
    for _, sign, front, leg in legs(charged):
        bend = -1 if front else 1
        delay = 0 if front else 18
        tracks[leg + "_knee"] = stroke(duration,
            frame(prepare + delay, (bend * stance, -sign * 4, sign * 6)),
            frame(hit + delay, (-bend * stance * .38, sign * 4, -sign * 5), easing="SNAP_OUT"),
            frame(settle + delay, (bend * stance * .45, 0, sign * 1.5)))
        tracks[leg + "_pad"] = stroke(duration,
            frame(prepare + delay, (-bend * stance * .78, sign * 4, -sign * 6)),
            frame(hit + delay + 16, (bend * stance * .42, 0, sign * 3), easing="SNAP_OUT"))
    tracks["head"] = stroke(duration,
        frame(prepare, (-5 * surge, 0, 0), (0, .28 * surge, thrust * .21)),
        frame(hit, (6 * surge, 0, 0), (0, -.32 * surge, -thrust), easing="SNAP_OUT"),
        frame(settle, (-2, 0, 0), (0, .17, thrust * .09)))
    pack = "capacitor_cup" if charged else "powder_tank"
    tracks[pack] = stroke(duration, frame(prepare, (-11 * surge, 0, 0), (0, -.3, .37 * surge)),
        frame(hit + 30, (12 * surge, 0, 2), (0, .28, -.25), easing="SNAP_OUT"),
        frame(settle, (-3, 0, -1)))
    tracks["brush"] = stroke(duration, frame(prepare, (-15 * surge, 11, 0)),
        frame(hit + 41, (8 * surge, -22, 0), easing="SNAP_OUT"), frame(settle + 56, (2, 8, 0)))
    if charged:
        tracks["capacitor_crystal"] = stroke(duration,
            frame(prepare, (0, -19, 0), scale=(1.09, 1.09 + surge * .1, 1.09)),
            frame(hit + 12, (0, 31, 0), scale=(.85, .8, .85), easing="SNAP_OUT"),
            frame(settle, (0, 12, 0), scale=(1.06, 1.06, 1.06)))
        for index, band in enumerate(("upper", "middle", "lower")):
            tracks["storm_arc_" + band] = stroke(duration,
                frame(prepare, (0, -6 * index, 0), scale=(.94, 1, .94)),
                frame(hit + 27 * index, (0, 14 * (index + 1), 0), scale=(1.18, 1, 1.18), easing="SNAP_OUT"),
                frame(settle + 26, (0, 8, 0), scale=(1.04, 1, 1.04)))
    else:
        tracks["fuse"] = stroke(duration, frame(prepare, (7, 0, 8)),
            frame(hit + 22, (-12 * surge, 0, -12), easing="SNAP_OUT"),
            frame(settle + 45, (3, 0, 5)))
    if name in ("overload", "spark", "defuse"):
        pulse = 1.13 + surge * .23
        tracks["sternum_clasp"] = stroke(duration,
            frame(prepare * .56, scale=(1.15, 1.15, 1.08)),
            frame(prepare, scale=(pulse, pulse, 1.33)),
            frame(hit + 12, scale=(.81, .81, .95), easing="SNAP_OUT"),
            frame(settle, scale=(1.12, 1.12, 1.05)))
        tracks["body"] = stroke(duration,
            frame(prepare, pos=(0, .24 * surge, 0), scale=(1 + surge * .045, .988, 1 + surge * .04)),
            frame(hit + 16, pos=(0, -.53 * surge, -.26), scale=(.979, 1.015, .979), easing="SNAP_OUT"),
            frame(settle + 42, scale=(1.014, .994, 1.014)))
    elif name == "leap" and charged:
        # A narrow silhouette along the dash line. Cancel the lean as the feet land.
        tracks["body"] = stroke(duration, frame(68, pos=(0, -.45, 0), scale=(.94, 1, 1.04)),
            frame(185, pos=(0, -1.14, -.68), scale=(.88, 1, 1.13)),
            frame(327, pos=(0, .22, 0), scale=(1.06, .989, 1.01), easing="SNAP_OUT"))
    emit(hero, name, duration, tracks, 3 if name in ("attack", "defuse") else 4)


def fish_loops(hero, elder):
    for name, duration, power in (("idle", 2860, .34), ("ready", 1670, .52), ("move", 1020, 1)):
        tracks = {}
        duration += 330 if elder else 0
        for segment in range(3):
            # Elder tail links point down in bind space, regular links face +Z.
            angle = (5.5 + 4.5 * segment) * power
            tracks[f"tail_{segment}"] = wave(duration, lambda a, b: dict(
                rotation=(2.9 * b, 0, -angle * a) if elder else (3 * b, angle * a, 0)), .11 * segment)
        for side, sign in SIDES:
            tracks["sail_" + side] = wave(duration, lambda a, b: dict(
                rotation=(b * 7 * power, -sign * (16 * a * power + 3), sign * 14 * b * power)), .24 * sign)
            if elder:
                tracks["tail_fin_" + side] = wave(duration, lambda a, b: dict(
                    rotation=(4 * a, sign * 6 * b, sign * 5 * power * a)), .38)
                tracks["weed_" + side] = wave(duration, lambda a, b: dict(
                    rotation=(5 * b + 8 * power, 0, 4 * a)), .26)
        if not elder:
            tracks["tail_fin"] = wave(duration, lambda a, b: dict(
                rotation=(3 * a, 12 * b * power, 9 * a * power)), .34)
        gaze = .61 if elder else .38
        if name == "idle":
            tracks["iris"] = stroke(duration, frame(420, pos=(gaze, 0, -.06)),
                frame(860, pos=(gaze, .16, -.06)), frame(1150, pos=(-gaze, -.18, -.08)),
                frame(1950, pos=(-gaze, 0, -.05)), frame(2030, scale=(.28, .98, 1)), frame(2140))
        else:
            tracks["iris"] = wave(duration, lambda a, b: dict(
                pos=(a * .09, b * .09, -.08), scale=(.78 + .11 * b, 1, 1)))
        for i in range(12):
            radius = .08 if name == "move" else .14 if name == "ready" else .045
            baseline = .91 if name == "move" else 1.08 if name == "ready" else 1
            tracks[f"thorn_{i:02}"] = wave(duration, lambda a, b: dict(
                scale=(1, baseline + a * radius, 1)), (i % 4) * .13)
        emit(hero, name, duration, tracks, 1)


def fish_strike(hero, name, duration, prepare, hit, flare, constrict, pull, sweep):
    elder = hero == "elder_guardian"
    anchor = "eye" if elder else "head"
    settle = hit + min(202, (duration - hit) * .55)
    tracks = {
        "iris": stroke(duration,
            frame(prepare, pos=(0, 0, -.09), scale=(constrict, .93, 1)),
            frame(hit, pos=(0, 0, -.19), scale=(1.35, 1.03, 1.04), easing="SNAP_OUT"),
            frame(settle, pos=(0, 0, -.04), scale=(.88, 1, 1))),
        anchor: stroke(duration,
            frame(prepare, pos=(0, -.15, -.28 * pull), scale=(1.05, 1.04, 1.1)),
            frame(hit + 14, pos=(0, .11, .18 * pull), scale=(.97, .9, .96), easing="SNAP_OUT"),
            frame(settle, scale=(1.02, 1.03, 1))),
    }
    for i in range(12):
        # Each tip retracts into the preceding segment then telescopes in waves.
        phase = (i % 4) * (18 if name in ("reef", "scale", "sanctum") else 7)
        tracks[f"thorn_{i:02}"] = stroke(duration,
            frame(prepare + phase // 3, scale=(1.07, .74, 1.07)),
            frame(hit + phase, scale=(.96, 1 + flare, .96), easing="SNAP_OUT"),
            frame(settle + phase, scale=(1.04, .94, 1.04), easing="EASE_OUT"))
    for i in range(3):
        lag = i * 34
        angle = sweep * (.56 + i * .24)
        def tail(t, yaw, pitch, easing="EASE_IN_OUT"):
            return frame(t, (pitch, 0, -yaw) if elder else (pitch, yaw, 0), easing=easing)
        tracks[f"tail_{i}"] = stroke(duration, tail(prepare + lag, -angle, -5),
            tail(hit + lag, angle * .8, 7, "SNAP_OUT"), tail(settle + lag, -angle * .25, -2))
    for side, sign in SIDES:
        tracks["sail_" + side] = stroke(duration,
            frame(prepare, (7, sign * 12, sign * -12)),
            frame(hit + 36, (-14, sign * -32 * flare, sign * 24), easing="SNAP_OUT"),
            frame(settle + 31, (8, sign * 6, sign * -4)))
        if elder:
            tracks["brow_" + side] = stroke(duration, frame(prepare, (0, 0, -sign * 5)),
                frame(hit + 26, (0, 0, sign * 3), pos=(0, -.45, 0), easing="SNAP_OUT"))
            tracks["fin_" + side] = stroke(duration, frame(prepare, (0, -sign * 7, sign * 12)),
                frame(hit + 17, (12, sign * 19, -sign * 13), easing="SNAP_OUT"))
    if elder:
        for i in range(3):
            lag = abs(i - 1) * 26
            tracks[f"diadem_{i}"] = stroke(duration, frame(prepare, (-12, 0, 0)),
                frame(hit + lag, (12, 0, 11 * (i-1)), scale=(1, 1 + .18 * flare, 1), easing="SNAP_OUT"),
                frame(settle + lag, (3, 0, 0)))
        tracks["weed_front"] = stroke(duration, frame(prepare, (-6, 0, -3)),
            frame(hit + 64, (12 * pull, 0, 6)), frame(settle + 52, (-5, 0, -2)))
    if name in ("prism", "sanctum", "scale", "warding_tide"):
        tracks["body"] = stroke(duration, frame(prepare, (0, -4, -sweep * .29), (0, -.45 * pull, 0)),
            frame(hit + 28, (0, 5, sweep * .34), (0, -.8 * pull, .44), easing="SNAP_OUT"),
            frame(settle + 60, (0, -1, -2), (0, .3, 0)))
    if name in ("ray", "thread"):
        # These are interruptible, two-second channels. Keep the lens aligned
        # over each 10-tick pulse without moving the unit or the aiming axis.
        aperture = []
        for t in range(500, 2000, 500):
            aperture.extend([
                frame(t - 95, pos=(0, 0, -.09), scale=(constrict, .96, 1)),
                frame(t, pos=(0, 0, -.22), scale=(1.33, 1.04, 1.1), easing="SNAP_OUT"),
                frame(t + 101, pos=(0, 0, -.12), scale=(.82, 1, 1.02)),
            ])
        tracks["iris"] = stroke(duration, *aperture, frame(1810, scale=(.75, 1, 1)))
        for side, sign in SIDES:
            # Fins brace against the recoil. The older swimmer spreads the
            # entire crown, the smaller tilts its fins back to track in motion.
            tilt = 26 if elder else -24
            tracks["sail_" + side] = stroke(duration,
                frame(280, (-8, -sign * 10, 0)),
                frame(496, (14, sign * tilt, sign * 17), easing="SNAP_OUT"),
                frame(819, (7, sign * tilt * .84, sign * 9)),
                frame(987, (16, sign * tilt, sign * 15), easing="SNAP_OUT"),
                frame(1350, (8, sign * tilt * .91, sign * 10)),
                frame(1495, (18, sign * tilt, sign * 17), easing="SNAP_OUT"),
                frame(1790, (6, sign * tilt * .76, sign * 8)))
        if elder:
            for i in range(3):
                offset = (i - 1) * 11
                tracks[f"diadem_{i}"] = stroke(duration,
                    frame(340, (-9, 0, -offset)),
                    frame(518, (13, 0, offset), scale=(1, 1.08, 1), easing="SNAP_OUT"),
                    frame(976, (7, 0, offset * .75)), frame(1500, (15, 0, offset)),
                    frame(1760, (8, 0, offset * .5)))
    elif name == "warding_tide":
        for side, sign in SIDES:
            # Cup the two great stone fins inward and cast the shield out.
            tracks["fin_" + side] = stroke(duration, frame(62, (7, sign * 22, -sign * 12)),
                frame(140, (21, sign * 33, -sign * 18), (0, -.65, -.28), easing="SNAP_OUT"),
                frame(254, (6, -sign * 17, sign * 15), easing="EASE_OUT"),
                frame(390, (2, sign * 5, 0)))
    elif name == "flick":
        # A rapid double iris adjustment, distinct from a projectile strike.
        tracks["iris"] = stroke(duration, frame(51, scale=(.18, 1, 1)),
            frame(104, scale=(1.45, 1, 1.03), easing="SNAP_OUT"),
            frame(196, scale=(.35, 1, 1)), frame(276, scale=(1.25, 1, 1.03), easing="SNAP_OUT"),
            frame(415, scale=(.84, 1, 1)))
    emit(hero, name, duration, tracks, 3 if name in ("attack", "ray", "thread", "flick") else 4)


def main():
    gel_loops()
    # duration, gather, hit, reach, lateral spread, hand Y and recovery lag.
    gel_strike("attack", 610, 118, 194, 6.4, -.68, -.83, 139)
    gel_strike("bank_shot", 580, 59, 121, 1.9, 1.6, -1.4, 166)
    gel_strike("body_slam", 800, 120, 490, 2.8, 1.25, 2.75, 142)
    gel_strike("springboard", 850, 211, 295, 4.4, -.91, .96, 176)
    gel_strike("quiver", 1050, 244, 590, 2.65, 2.37, 2.56, 216)
    basalt_loops()
    # Hand reach, vertical release and torsion distinguish the direct punch,
    # the hammer blow, the vault, the furnace vents and the erupting crown.
    basalt_strike("attack", 730, 133, 224, 6.35, -.84, 13)
    basalt_strike("splash", 600, 44, 108, 3.44, 3.4, -8)
    basalt_strike("spring", 600, 49, 161, 1.55, -2.52, 5)
    basalt_strike("vent", 700, 117, 180, 2.72, .22, -5)
    basalt_strike("caldera", 1350, 487, 575, 4.15, 4.13, 18)
    for hero in HEROES[2:4]:
        charged = hero == "charged_creeper"
        fuse_loops(hero, charged)
        fuse_charge(hero, charged)
        # Regular powder expands slowly. The electric version narrows during
        # the dash, locks its forelegs, then opens its staggered arc bands.
        fuse_strike(hero, "attack", 620, 112, 187, 13, .97, .68)
        if charged:
            fuse_strike(hero, "spark", 600, 46, 108, 22, .23, 1.19)
            fuse_strike(hero, "leap", 600, 43, 124, 26, 1.6, .93)
            fuse_strike(hero, "defuse", 580, 69, 143, 12, -.23, .91)
            fuse_strike(hero, "overload", 2900, 1880, 1995, 28, .56, 1.65)
        else:
            fuse_strike(hero, "spark", 1000, 308, 404, 23, .65, 1.09)
            fuse_strike(hero, "leap", 580, 52, 95, 18, .68, .58)
            fuse_strike(hero, "defuse", 580, 68, 138, 16, -.51, .88)
            fuse_strike(hero, "overload", 1800, 889, 992, 26, .37, 1.45)
    for hero in HEROES[4:]:
        elder = hero == "elder_guardian"
        fish_loops(hero, elder)
        # Spine extension, iris aperture, recoil, tail sweep.
        fish_strike(hero, "attack", 660, 107, 192, .24, .69, .71, -10 if elder else 14)
        if elder:
            fish_strike(hero, "ray", 2000, 365, 497, .28, .27, 1.22, 12)
            fish_strike(hero, "reef", 800, 212, 291, .56, .73, .73, -16)
            fish_strike(hero, "warding_tide", 580, 55, 129, .32, .84, -.57, 13)
            fish_strike(hero, "sanctum", 1350, 473, 597, .68, .39, 1.49, -23)
        else:
            fish_strike(hero, "thread", 2000, 354, 497, .36, .38, .92, -16)
            fish_strike(hero, "flick", 580, 49, 102, .24, .21, .78, 9)
            fish_strike(hero, "scale", 750, 174, 243, 1.16, .72, .75, 26)
            fish_strike(hero, "prism", 800, 163, 245, .52, .32, 1.19, -28)


if __name__ == "__main__":
    main()
