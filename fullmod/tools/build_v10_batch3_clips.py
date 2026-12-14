"""Batch 3 mounted and terrestrial motion. The clock is milliseconds.

Each animal uses the joint names of its baked costume. Rider tracks and mount_
tracks live in one clip so a delayed release or cancellation affects both bodies.
The ground gait is an additive articulation over distance-driven locomotion.
"""
from __future__ import annotations

import json
from functools import lru_cache
from math import cos, pi, radians, sin, tau
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1] / "src/main/resources"
ASSETS = ROOT / "assets/mobarena"
CATALOG = json.loads((ROOT / "data/mobarena/mobarena/catalog/default.json").read_text(encoding="utf-8"))
HORSE = "skeleton_horse_rider"
JOCKEY = "spider_jockey"
SPIDER = "cave_spider"
MINER = "silverfish"
PANDA = "panda"
RABBIT = "killer_rabbit"
MOUNTS = {HORSE: "skeleton_horse_mount", JOCKEY: "spider_mount"}
SIDES = (("right", -1), ("left", 1))
ZERO = (0, 0, 0)


@lru_cache
def rig_bones(hero):
    style = MOUNTS.get(hero, hero)
    mesh = ASSETS / "costume_extensions" / f"{style}.json"
    bones = set(json.loads(mesh.read_text(encoding="utf-8"))["bones"])
    if hero in MOUNTS:
        return {"mount_" + bone for bone in bones} | {
            "spine", "chest", "head", "upper_arm_r", "upper_arm_l",
            "forearm_r", "forearm_l", "hand_r", "hand_l"
        }
    return bones


def vec(values):
    return [round(x, 3) for x in values]


def pose(x=0, y=0, z=0, *, pos=None, scale=None):
    result = {"rot": vec((x, y, z))}
    if pos is not None:
        result["pos"] = vec(pos)
    if scale is not None:
        result["scale"] = vec(scale)
    return result


def frame(t, transform, ease="EASE_IN_OUT"):
    if not isinstance(transform, dict):
        transform = pose(*transform)
    return {"timeMs": round(t), **transform, "easing": ease}


class Motion:
    def __init__(self, hero, name, duration=None, contact=None, *, loop=False, layer=4):
        self.hero, self.name = hero, name
        if duration is None:
            skill = CATALOG["professions"][hero]["skills"][name]
            p = skill["presentation"]
            timing = p["frameProfile"]
            windup = timing.get("windupMs", timing["windupTicks"] * 50)
            active = timing.get("activeMs", timing["activeTicks"] * 50)
            recovery = timing.get("animRecoveryMs", (p["castRecovery"] + timing["cancelableTicks"]) * 50)
            duration = max(580, windup + active + recovery)
            contact = contact or windup or 95
        self.duration, self.contact = duration, contact
        self.layer, self.loop = layer, loop
        self.bones = {}
        self.notifies = []

    def keys(self, bone, *keys):
        points = [frame(0, ZERO), *(frame(*point) for point in keys), frame(self.duration, ZERO, "EASE_OUT")]
        self.bones[bone] = points

    def beat(self, bone, prepare, strike, follow, *, delay=0, hold=0):
        """Core leads, then the distal bones strike and settle independently."""
        contact = self.contact + delay
        pull = contact - min(105, max(40, contact * .32))
        coast = contact + min(140, (self.duration - contact) * .32) + hold
        self.keys(bone, (pull, prepare, "EASE_IN_OUT"), (contact, strike, "SNAP_OUT"),
                  (coast, follow, "EASE_OUT"))

    def cycle(self, bone, sample, *, phase=0, steps=8):
        self.bones[bone] = [
            frame(i * self.duration / steps, sample(tau * i / steps + phase))
            for i in range(steps + 1)
        ]

    def cue(self, kind, payload="", offset=0):
        self.notifies.append({"timeMs": self.contact + offset, "type": kind, "payload": payload})

    def save(self):
        unknown = self.bones.keys() - rig_bones(self.hero)
        if unknown:
            raise ValueError(f"{self.hero}/{self.name}: detached animation tracks {unknown}")
        for bone, keys in self.bones.items():
            if any(left["timeMs"] >= right["timeMs"] for left, right in zip(keys, keys[1:])):
                raise ValueError(f"{self.hero}/{self.name}: keys out of order on {bone}")
        if any(not 0 <= cue["timeMs"] < self.duration for cue in self.notifies):
            raise ValueError(f"{self.hero}/{self.name}: notification outside clip")
        folder = ASSETS / "animations" / self.hero
        folder.mkdir(parents=True, exist_ok=True)
        doc = {"id": f"{self.hero}/{self.name}", "durationMs": self.duration,
               "layer": self.layer, "mask": "FULL_BODY", "loop": self.loop,
               "notifies": self.notifies, "bones": self.bones}
        (folder / f"{self.name}.json").write_text(json.dumps(doc, indent=2) + "\n", encoding="utf-8")


def baseline(hero, name, ms):
    return Motion(hero, name, ms, 0, loop=True, layer=1)


class Charge(Motion):
    """Windup is independently interruptible. End in a loaded pose and let
    the release clip own the strike, all effects, and the eventual recovery.
    """
    def __init__(self, hero, skill):
        charge = CATALOG["professions"][hero]["skills"][skill]["charge"]
        super().__init__(hero, skill + "_charge", charge["maxTicks"] * 50, layer=4)

    def hold(self, bone, sample, *, lag=0):
        frames = []
        for tick in (0, .13, .25, .37, .48, .58, .67, .75, .82, .88, .93, .97, 1):
            t = max(0, (tick - lag) / (1 - lag))
            load = 1 - (1 - t) ** 1.55
            pulse = sin(tau * (t + 2 * t * t)) * t
            frames.append(frame(tick * self.duration, sample(load, pulse)))
        self.bones[bone] = frames


def saddle_pose(height, pitch, bob=0):
    """Mount body pivots at the origin. Rotate it about the saddle contact
    point so that an angled launch does not pull it out from under the rider.
    The independent vertical offset is limited to saddle compression.
    """
    angle = radians(pitch)
    return pose(pitch, pos=(0, height * (1 - cos(angle)) + bob, -height * sin(angle)))


def mounted_locomotion(hero):
    for ready in (False, True):
        m = baseline(hero, "ready" if ready else "idle", 1720 if ready else 3060)
        m.cycle("chest", lambda t: (4 * ready + 1.7 * sin(t), -4 * ready, .8 * cos(t)))
        m.cycle("head", lambda t: (-3 * ready - 1.4 * sin(t), (2 if ready else 7) * cos(t), 0))
        if hero == HORSE:
            m.cycle("upper_arm_r", lambda t: (-15 - 24 * ready + 3 * sin(t), -8, 11))
            m.cycle("forearm_r", lambda t: (-18 - 9 * ready + 2 * sin(t), 4, -5))
            m.cycle("upper_arm_l", lambda t: (-22 - 6 * ready + sin(t), 14, -12))
            m.cycle("mount_neck", lambda t: (-5 * ready + 3 * sin(t), 3 * cos(t), 0))
            m.cycle("mount_horse_jaw", lambda t: (3 + 3 * cos(t), 0, 0))
            m.cycle("mount_tail_base", lambda t: (-6 * ready, 8 * sin(t), 3 * cos(t)))
            for side, sign in SIDES:
                m.cycle(f"mount_horse_ear_{side}", lambda t: (-6 * ready + 6 * sin(t), 0, sign * 4 * cos(t)),
                        phase=sign * .6)
        else:
            m.cycle("upper_arm_l", lambda t: (-22 - 34 * ready + 1.6 * sin(t), 9 + ready * 9, -11))
            m.cycle("forearm_r", lambda t: (-21 - 26 * ready, 6, 2 * sin(t)))
            m.cycle("mount_head", lambda t: (-6 * ready + 3 * sin(t), 5 * cos(t), 0))
            m.cycle("mount_spinneret", lambda t: (5 * sin(t), 3 * cos(t), 0))
            for side, sign in SIDES:
                m.cycle(f"mount_mandible_{side}", lambda t: (2 * sin(t), sign * (4 + 6 * ready + 4 * cos(t)), 0))
        m.save()
    m = baseline(hero, "move", 680 if hero == HORSE else 540)
    m.cycle("chest", lambda t: (4 + 2 * cos(2 * t), 2 * sin(t), 2.5 * cos(t)))
    m.cycle("head", lambda t: (-3 - 1.5 * cos(2 * t), -1.5 * sin(t), -1.8 * cos(t)))
    m.cycle("forearm_l", lambda t: (-14 + 5 * cos(t), 5, -6))
    if hero == HORSE:
        m.cycle("mount_neck", lambda t: (4 * sin(2 * t), 1.5 * cos(t), 0))
        m.cycle("mount_tail_base", lambda t: (-12 + 4 * cos(t), 10 * sin(t), 2 * cos(t)))
        for side, sign in SIDES:
            for end in ("front", "hind"):
                phase = (pi if sign < 0 else 0) + (pi if end == "hind" else 0)
                flex = 37 if end == "front" else -28
                m.cycle(f"mount_{side}_{end}_knee", lambda t: (flex * max(0, cos(t)), 0, 0), phase=phase)
                m.cycle(f"mount_{side}_{end}_hoof", lambda t: (-.58 * flex * max(0, cos(t - .52)), 0, 0),
                        phase=phase)
    else:
        m.cycle("mount_spinneret", lambda t: (7 * sin(2 * t), 6 * cos(t), 0))
        for side, sign in SIDES:
            for i in range(4):
                m.cycle(f"mount_spider_knee_{side}_{i}", lambda t: (0, 4 * sin(t), -sign * 14 * max(0, cos(t))),
                        phase=i * 1.42 + (pi if sign < 0 else 0))
    m.save()


def horse_skills():
    # Narrow lance stop, broad two-stage sweep, double hoof slam, thrown lance,
    # then the forward-set full gallop. The rider remains seated throughout.
    m = Motion(HORSE, "attack", 810, 275, layer=3)
    m.beat("spine", (-5, -15, 2), (10, 13, -5), (8, 15, -4), delay=-26)
    m.beat("chest", (-4, -13, 3), (8, 12, -3), (4, 10, -3), delay=-12)
    m.beat("head", (0, 19, 0), (-8, -18, 0), (-6, -13, 0))
    m.beat("upper_arm_r", (-52, 25, 24), (-91, -18, 12), (-70, -28, 9))
    m.beat("forearm_r", (-59, -14, 3), (-8, 0, 1), (-20, 0, 0), delay=8)
    m.beat("hand_r", (4, 5, -8), (10, -6, 4), (15, -6, 4), delay=15)
    m.beat("upper_arm_l", (-37, 24, -11), (-33, 18, -19), (-40, 12, -16))
    m.beat("mount_head", (-4, -5, 0), (7, 7, 0), (4, 5, 0))
    m.cue("TRAIL_ON", "core=#D4F5FF;rim=#528CDC;width=0.47", -70)
    m.cue("TRAIL_OFF", offset=105)
    m.save()

    m = Motion(HORSE, "edge")
    m.beat("spine", (-6, -29, 0), (8, 34, 7), (4, 24, 5), delay=-28)
    m.beat("chest", (-3, -32, 3), (3, 37, 5), (4, 43, 3), delay=-16)
    m.beat("head", (-6, 35, 0), (-3, -40, 0), (1, -32, 0))
    m.beat("upper_arm_r", (-79, 58, 22), (-90, -46, -8), (-76, -70, -13))
    m.beat("forearm_r", (-35, 15, 5), (-13, -7, 3), (-33, -9, 0), delay=12)
    m.beat("hand_r", (18, 27, -41), (0, -20, -48), (8, -32, -50), delay=22)
    m.beat("upper_arm_l", (-41, -11, -28), (-24, 16, -35), (-31, 20, -24))
    m.beat("mount_neck", (-8, 6, 0), (5, -8, 0), (1, -10, 0))
    m.beat("mount_tail_base", (0, -14, 0), (-10, 10, 0), (-8, 21, 0), delay=35)
    m.cue("TRAIL_ON", "core=#F4F9FF;rim=#57A1DB;width=1.14", -86)
    m.cue("TRAIL_OFF", offset=153)
    m.save()

    m = Motion(HORSE, "sidestep")
    m.beat("mount_body", saddle_pose(10, -10, -.28), saddle_pose(10, 3, .24), saddle_pose(10, -1))
    m.beat("mount_neck", (-13, 0, 0), (16, 0, 0), (7, 0, 0))
    m.beat("mount_horse_jaw", (15, 0, 0), (4, 0, 0), (8, 0, 0))
    m.beat("spine", pose(7, pos=(0, -.28, 0)), pose(18, pos=(0, .24, 0)), pose(9))
    m.beat("head", (-7, 0, 0), (12, 0, 0), (-4, 0, 0))
    m.beat("upper_arm_r", (-114, 14, 25), (-58, -8, 16), (-44, -10, 6))
    for side, sign in SIDES:
        m.beat(f"mount_{side}_front_leg", (-55 + sign * 8, 0, sign * 6), (11, 0, 0), (-3, 0, 0))
        m.beat(f"mount_{side}_front_knee", (65, 0, 0), (3, 0, 0), (12, 0, 0), delay=11)
        m.beat(f"mount_{side}_front_hoof", (-37, 0, 0), (-12, 0, 0), (-4, 0, 0), delay=16)
    m.cue("DUST_PUFF", offset=12)
    m.save()

    m = Motion(HORSE, "scabbard", layer=3)
    m.beat("spine", (-7, -14, 2), (12, 17, 1), (11, 19, -2), delay=-23)
    m.beat("chest", (-6, -20, 5), (9, 21, -4), (9, 25, -6), delay=-12)
    m.beat("upper_arm_r", (-158, 21, 19), (-97, -19, 4), (-48, -26, 1))
    m.beat("forearm_r", (-46, 0, -12), (-2, 1, 0), (-11, -5, 0), delay=9)
    m.beat("hand_r", (7, 5, -19), (34, 0, 6), (41, -12, 9), delay=19)
    m.beat("upper_arm_l", (-52, 30, -16), (-26, 25, -11), (-31, 22, -11))
    m.beat("mount_neck", (1, -4, 0), (7, 9, 0), (4, 8, 0))
    m.cue("SOCKET_VFX", "socket=RightHandSocket")
    m.save()

    m = Motion(HORSE, "sentence", contact=97)
    m.beat("spine", (6, -2, 0), (18, -4, 0), (16, -3, 0), hold=155)
    m.beat("head", (-4, 0, 0), (-15, 0, 0), (-14, 0, 0), hold=155)
    m.beat("upper_arm_r", (-54, 18, 15), (-84, 8, 10), (-81, 10, 9), hold=165)
    m.beat("forearm_r", (-39, 2, 0), (-7, 0, 0), (-12, 1, 0), hold=165)
    m.beat("mount_neck", (4, 0, 0), (19, 0, 0), (16, 0, 0), hold=154)
    m.beat("mount_head", (-3, 0, 0), (-11, 0, 0), (-9, 0, 0), hold=154)
    m.beat("mount_tail_base", (-3, 0, 0), (-27, 4, 0), (-22, -6, 0), hold=165)
    for side, sign in SIDES:
        lag = 33 if sign > 0 else 0
        for end, flip in (("front", 1), ("hind", -1)):
            m.keys(f"mount_{side}_{end}_leg", (96 + lag, (-23 * flip, 0, 0)), (203 + lag, (22 * flip, 0, 0)),
                   (313 + lag, (-22 * flip, 0, 0)), (428 + lag, (17 * flip, 0, 0)))
            m.keys(f"mount_{side}_{end}_knee", (71 + lag, (30 * flip, 0, 0)), (175 + lag, ZERO),
                   (296 + lag, (34 * flip, 0, 0)), (421 + lag, ZERO))
    m.cue("DUST_PUFF")
    m.cue("DUST_PUFF", offset=248)
    m.save()


def jockey_skills():
    # Draw across the breastbone. The left hand keeps the bow raised while
    # the right elbow opens after the string slips, before the wrist relaxes.
    for skill, full_draw in (("attack", False), ("shaft", True)):
        m = Motion(JOCKEY, skill, 650, 221, layer=3) if not full_draw else Motion(JOCKEY, skill, layer=3)
        pull = 13 if full_draw else 0
        m.beat("spine", (4, -10, 2), (1, -14, -3), (-3, -10, -1), delay=-23)
        m.beat("chest", (2, -16, 3), (-3, -19, -2), (-6, -13, 1), delay=-14)
        m.beat("head", (-2, 26, 0), (-2, 30, 1), (-1, 23, 1))
        m.beat("upper_arm_l", (-85, 24, -12), (-89 - pull / 2, 28, -9), (-81, 26, -14))
        m.beat("forearm_l", (-11, 0, 0), (-5, 0, 0), (-9, 3, 0))
        m.beat("hand_l", (2, 0, -11), (-6, 2, -9), (-3, 3, -16))
        m.beat("upper_arm_r", (-83, -31 - pull, 24), (-81, -51, 20), (-58, -41, 24))
        m.beat("forearm_r", (-91 - pull, -8, 4), (-77, -8, 8), (-43, -13, 3), delay=12)
        m.beat("hand_r", (-4, 5, 13), (16, -8, -8), (22, -11, -3), delay=16)
        m.beat("mount_head", (-3, 0, -1), (4 + pull / 3, 0, 0), (2, 0, 1))
        for side, sign in SIDES:
            m.beat(f"mount_mandible_{side}", (2, sign * 6, 0), (-5, sign * 16, 0), (-1, sign * 12, 0))
            if full_draw:
                m.beat(f"mount_spider_knee_{side}_0", (0, 0, -sign * 14), (0, 0, sign * 5), ZERO)
        m.cue("SOCKET_VFX", "socket=LeftHandSocket")
        m.save()
    for skill, load, lunge in (("shove", 14, 7), ("draw", 6, 17), ("palisade", 21, 11)):
        m = Motion(JOCKEY, skill)
        leap = skill == "draw"
        m.beat("spine", (9 if leap else -7, -6, 0), (16 if leap else 10, 6, 0), (7, 8, 0))
        m.beat("chest", (8 if leap else -3, -10, -4), (9, 6, 4), (5, 7, 2))
        m.beat("head", (-7, 8, 0), (-9, -6, 0), (-7, -4, 0))
        m.beat("upper_arm_l", (-46 - load * 3, 12, -17), (-68 - lunge, 27, -27), (-55, 9, -30))
        m.beat("upper_arm_r", (-34 - load * 3, -12, 24), (-48 - lunge, -16, 21), (-38, -14, 28))
        m.beat("forearm_l", (-31, 0, 0), (-16, 2, 0), (-26, 8, 0))
        m.beat("forearm_r", (-44, 6, 0), (-20, 1, -3), (-23, -7, 0))
        m.beat("mount_spinneret", (load + 12, 0, 0), (-23, 0, 0), (-7, 0, 0), delay=8)
        m.beat("mount_head", (-load * .6, 0, 0), (lunge, 0, 0), (lunge * .6, 0, 0))
        m.beat("mount_body", saddle_pose(12.4, -load * .42, .22 if leap else -.21),
               saddle_pose(12.4, -6 if leap else 4, -.25 if leap else .23), saddle_pose(12.4, 3))
        for side, sign in SIDES:
            for i in range(4):
                reach = (1 - i * .56) if leap else (1 - i * .25)
                m.beat(f"mount_spider_leg_{side}_{i}", (-load * 1.6 * reach, 0, -sign * 9),
                       ((-37 if leap else 25) * reach, -sign * 8, sign * 10), (7 * reach, 0, sign * 4),
                       delay=i * 9)
                m.beat(f"mount_spider_knee_{side}_{i}", (0, 0, sign * 16),
                       (0, -sign * 8, -sign * 14), (0, 0, -sign * 6), delay=12 + i * 9)
        if leap:
            m.cue("DUST_PUFF", offset=280)
        if skill == "palisade":
            m.cue("SOCKET_VFX", "socket=LeftHandSocket")
        m.save()


def cave_spider():
    for ready in (False, True):
        m = baseline(SPIDER, "ready" if ready else "idle", 1460 if ready else 2830)
        m.cycle("abdomen", lambda t: (4 * ready + 2 * sin(t), 1.5 * cos(t), 0))
        m.cycle("venom_sac", lambda t: pose(scale=(1 + .04 * cos(t), 1 + .065 * cos(t), 1)))
        m.cycle("spinnerets", lambda t: (5 * cos(t), 4 * sin(t), 0))
        for side, sign in SIDES:
            m.cycle(f"palp_{side}", lambda t: (-5 * ready + 4 * sin(t), sign * 7 * cos(2 * t), 0),
                    phase=sign * 1.3)
            m.cycle(f"fang_tip_{side}", lambda t: (-4 * ready + 4 * sin(t), sign * 3 * cos(t), 0))
            m.cycle(f"knee_{side}_0", lambda t: (0, sign * 3 * cos(t), -sign * (5 * ready + 2 * sin(t))))
        m.save()
    m = baseline(SPIDER, "move", 522)
    m.cycle("abdomen", lambda t: (3 * sin(2 * t), 4 * cos(t), 1.6 * sin(t)))
    m.cycle("spinnerets", lambda t: (-7 + 3 * cos(2 * t), -6 * cos(t - .5), 0))
    for side, sign in SIDES:
        for i in range(4):
            phase = i * 1.28 + (pi if sign > 0 else 0)
            m.cycle(f"knee_{side}_{i}", lambda t: (0, sign * 4 * sin(t), -sign * 8 * max(0, cos(t))),
                    phase=phase)
            m.cycle(f"claw_{side}_{i}", lambda t: (6 * sin(t), 0, sign * 15 * max(0, cos(t - .6))),
                    phase=phase)
    m.save()

    for skill in ("attack", "pinch"):
        bite = skill == "pinch"
        m = Motion(SPIDER, skill) if bite else Motion(SPIDER, skill, 665, 226, layer=3)
        reach = 2.6 if bite else 1.25
        m.beat("body", pose(-4, pos=(0, .45, .9)), pose(3, pos=(0, -.3, -reach)), pose(4, pos=(0, .1, -.55)))
        m.beat("head", (-17, 0, -4), (13, 0, 4), (6, 0, 3), delay=10)
        m.beat("abdomen", (-7, 0, 0), (8, 0, 0), (1, 0, 0))
        if bite:
            m.beat("venom_sac", pose(scale=(1.11, 1.09, 1.04)), pose(scale=(.86, .83, .98)),
                   pose(scale=(.94, .91, 1)), delay=-24)
        for side, sign in SIDES:
            m.beat(f"jaw_{side}", (-14, sign * (26 + bite * 12), 0), (8, -sign * 9, 0), (4, -sign * 6, 0))
            m.beat(f"fang_base_{side}", (-8, sign * 9, 0), (24, -sign * 4, 0), (15, -sign * 6, 0), delay=8)
            m.beat(f"fang_tip_{side}", (-12, 0, 0), (22, 0, sign * 8), (11, 0, sign * 6), delay=18)
            m.beat(f"leg_{side}_0", (-26, sign * 14, 0), (14, -sign * 12, 0), (6, -sign * 8, 0))
            m.beat(f"knee_{side}_0", (0, 0, sign * 22), (0, 0, -sign * 16), (0, 0, -sign * 6))
            m.beat(f"palp_{side}", (8, sign * 13, 0), (-11, -sign * 8, 0), (2, 0, 0), delay=25)
        if bite:
            m.cue("SOCKET_VFX", "socket=MouthSocket")
        m.save()

    m = Motion(SPIDER, "burrow", layer=3)
    m.beat("body", pose(pos=(0, .7, 0)), pose(3, pos=(0, -.5, -.8)), pose(1))
    m.beat("abdomen", (-7, 0, 0), (13, 0, 0), (6, 0, 0))
    m.beat("venom_sac", pose(scale=(.92, .87, .97)), pose(scale=(1.09, 1.13, 1.04)), pose())
    for side, sign in SIDES:
        for i in range(4):
            lag = i * 27 + (36 if sign < 0 else 0)
            m.keys(f"knee_{side}_{i}", (55 + lag, (0, 0, sign * 13)), (124 + lag, (0, 0, -sign * 20)),
                   (193 + lag, (0, 0, sign * 12)), (266 + lag, (0, 0, -sign * 13)))
            m.keys(f"claw_{side}_{i}", (80 + lag, (-14, 0, -sign * 17)), (158 + lag, (15, 0, sign * 19)),
                   (232 + lag, (-10, 0, -sign * 12)), (308 + lag, (9, 0, sign * 11)))
    m.save()

    for skill in ("sac", "mine"):
        web = skill == "mine"
        m = Motion(SPIDER, skill)
        m.beat("body", pose(-5, pos=(0, .65, .6)), pose(7, pos=(0, -.7, -.5)), pose(4))
        m.beat("head", (-4, 0, 0), (-11, 0, 0), (-6, 0, 0))
        m.beat("abdomen", (16 if web else 25, 0, 0), (-11, 0, 0), (5, 0, 0), delay=-24)
        m.beat("venom_sac", pose(scale=(1.12, 1.15, 1.04)), pose(scale=(.85, .8, .92)),
               pose(scale=(.94, .95, 1)), delay=-16)
        m.beat("spinnerets", (22, 0, 0), (-31, 0, 0), (-16, 0, 0), hold=103 if web else 0)
        for side, sign in SIDES:
            m.beat(f"spinneret_{sign}", (-4, -sign * 8, 0), (-11, sign * (34 if web else 15), 0),
                   (-6, sign * 16 if web else 0, 0), hold=110 if web else 0)
            for i in range(4):
                lag = (3 - i) * (47 if web else 17)
                m.beat(f"leg_{side}_{i}", (-12, sign * 6, -sign * 8), (14, -sign * 10, sign * 11),
                       (4, -sign * 4, sign * 3), delay=lag)
                m.beat(f"knee_{side}_{i}", (0, 0, sign * 14), (0, 0, -sign * 15),
                       (0, 0, -sign * 6), delay=lag + 15)
        m.save()


def miner():
    # Yaw on the linked segments accumulates. A travelling S curve keeps the
    # tip of the tail near the centre line while its own fins fan outward.
    for name, length, amp in (("idle", 2680, .95), ("ready", 1610, 1.55), ("move", 610, 3.8)):
        m = baseline(MINER, name, length)
        for i in range(7):
            m.cycle(f"segment_{i}", lambda t: (.32 * amp * cos(t), amp * sin(t), .4 * amp * cos(t)),
                    phase=-i * 1.37)
            m.cycle(f"crest_{i}", lambda t: ((-9 if name == "ready" else -3) + 2.3 * amp * cos(t), 0, 0),
                    phase=-i * .85)
        for side, sign in SIDES:
            m.cycle(f"antenna_{side}", lambda t: (7 * sin(t), sign * 8 * cos(2 * t), sign * 4 * sin(t)),
                    phase=sign * .77)
            m.cycle(f"jaw_{side}", lambda t: (0, sign * (11 * (name == "ready") + 3 * cos(t)), 0))
            m.cycle(f"tail_{side}", lambda t: (-amp * cos(t), sign * (6 + 2 * amp * sin(t)), 0))
            if name == "move":
                for i in range(5):
                    m.cycle(f"knee_{side}_{i}", lambda t: (0, 5 * sin(t), sign * 12 * max(0, cos(t))),
                            phase=i * 1.27 + (pi if sign < 0 else 0))
        m.save()

    for skill in ("attack", "gnaw"):
        charged = skill == "gnaw"
        m = Motion(MINER, skill) if charged else Motion(MINER, skill, 715, 243, layer=3)
        m.beat("body", pose(pos=(0, -.4, 1)), pose(pos=(0, .1, -3 if charged else -1.5)),
               pose(pos=(0, 0, -.85)))
        m.beat("head", (-18, 6, 0), (16, -4, 0), (11, -6, 0), delay=6)
        for side, sign in SIDES:
            m.beat(f"jaw_{side}", (-13, sign * (40 if charged else 22), 0), (8, -sign * 13, 0),
                   (5, -sign * 8, 0), delay=10)
            m.beat(f"antenna_{side}", (21, sign * 11, 0), (-16, -sign * 7, 0), (-8, -sign * 6, 0), delay=24)
            m.beat(f"leg_{side}_0", (-19, sign * 7, 0), (13, -sign * 14, 0), (5, -sign * 6, 0))
        for i in range(7):
            m.beat(f"crest_{i}", (4, 0, 0), (-28 if charged else -13, 0, 0), (-6, 0, 0), delay=i * 19)
        if charged:
            m.cue("DUST_PUFF", offset=42)
        m.save()

    m = Motion(MINER, "sidetrack")
    m.keys("head", (78, (-8, -23, -5)), (155, (4, -9, 0)), (239, (-6, 23, 5)), (338, (4, 9, 0)))
    for side, sign in SIDES:
        lag = 150 if sign > 0 else 0
        m.beat(f"jaw_{side}", (0, sign * 12, 0), (0, sign * 25, 0), (0, sign * 7, 0), delay=lag)
        m.beat(f"antenna_{side}", (-9, 0, 0), (12, sign * 26, 0), (4, sign * 9, 0), delay=lag + 5)
        m.beat(f"tail_{side}", (0, -sign * 8, 0), (-19, sign * 31, 0), (-10, sign * 14, 0), delay=lag + 30)
        for i in range(3):
            m.beat(f"knee_{side}_{i}", (0, 0, -sign * 7), (0, 0, sign * 13), (0, 0, sign * 5),
                   delay=lag + 17 * i)
    m.save()

    for skill in ("masonry", "fault"):
        quake = skill == "fault"
        m = Motion(MINER, skill)
        m.beat("body", pose(pos=(0, -2.25 if quake else -1.25, .5)),
               pose(pos=(0, 1.5 if quake else .7, -1.2)), pose(pos=(0, .35, 0)))
        m.beat("head", (-27, 0, 0), (19, 0, 0), (6, 0, 0))
        for i in range(7):
            lag = i * (51 if quake else 24)
            # Here consecutive pairs counter-rotate to arch and settle in place.
            flip = 1 if i % 2 == 0 else -1
            m.beat(f"segment_{i}", (-2.2 * flip, 0, 0), (3.5 * flip, 0, 0),
                   (1.1 * flip, 0, 0), delay=lag)
            m.beat(f"crest_{i}", (-22, 0, 0), (10, 0, 0), (-13, 0, 0), delay=lag + 9)
        for side, sign in SIDES:
            for i in range(5):
                m.beat(f"leg_{side}_{i}", (-13, 0, -sign * 19), (8, 0, sign * 11),
                       (3, 0, sign * 6), delay=i * (50 if quake else 23))
        m.beat("tail_center", (-32, 0, 0), (12, 0, 0), (-15, 0, 0), delay=310 if quake else 155)
        m.cue("DUST_PUFF")
        if quake:
            m.cue("DUST_PUFF", offset=318)
        m.save()


def panda():
    for ready in (False, True):
        m = baseline(PANDA, "ready" if ready else "idle", 2150 if ready else 3540)
        m.cycle("body", lambda t: pose(1.3 * sin(t), 0, .75 * cos(t), pos=(0, .34 * sin(t), 0)))
        m.cycle("head", lambda t: (5 * ready - 1.8 * sin(t), (3 if ready else 7) * cos(t), -1.4 * cos(t)))
        m.cycle("jaw", lambda t: (3 + 2.4 * sin(t), 0, 0))
        m.cycle("tail", lambda t: (4 * sin(t), 6 * sin(2 * t), 0))
        m.cycle("taiji_medallion", lambda t: (3.5 * sin(t - .6), 0, 2 * cos(t - .4)))
        for side, sign in SIDES:
            m.cycle(f"ear_{side}", lambda t: (3 * cos(t), sign * 4 * cos(2 * t), 0), phase=sign * .8)
            m.cycle(f"front_{side}_elbow", lambda t: (4 * ready + 1.7 * sin(t), 0, sign * -3 * ready))
            m.cycle(f"front_{side}_paw", lambda t: (-3 * ready - 1.7 * sin(t), 0, sign * 3 * ready))
        m.save()
    m = baseline(PANDA, "move", 857)
    m.cycle("body", lambda t: pose(1.45 * cos(2 * t), 0, 2.2 * sin(t), pos=(.34 * sin(t), -.33 * sin(2 * t), 0)))
    m.cycle("head", lambda t: (-1.6 * cos(2 * t), 2.3 * sin(t), -2.4 * sin(t)))
    m.cycle("taiji_medallion", lambda t: (-4 + 6 * cos(2 * t - .8), -3 * cos(t), 6 * sin(t - .6)))
    m.cycle("tail", lambda t: (5 * sin(2 * t), 11 * sin(t), 0))
    for side, sign in SIDES:
        for end in ("front", "hind"):
            phase = (pi if sign > 0 else 0) + (pi if end == "hind" else 0)
            flex = 14 if end == "front" else -13
            m.cycle(f"{end}_{side}_elbow", lambda t: (flex * max(0, cos(t)), 0, -sign * 1.3 * sin(t)), phase=phase)
            m.cycle(f"{end}_{side}_paw", lambda t: (-flex * max(0, cos(t - .55)), 0, 0), phase=phase)
    m.save()

    # Weight shifts to the left shoulder before the open right paw sweeps in.
    m = Motion(PANDA, "attack", 916, 311)
    m.beat("body", pose(-5, -11, 5, pos=(.85, -.7, .4)), pose(3, 11, -2, pos=(0, 0, -1.25)),
           pose(3, 14, -3, pos=(0, .1, -.75)), delay=-33)
    m.beat("head", (2, 12, -4), (-6, -11, 3), (-4, -14, 2), delay=-14)
    m.beat("front_right_leg", (-31, 20, 24), (-71, -16, 5), (-51, -29, -6))
    m.beat("front_right_elbow", (-22, 5, 9), (-6, -7, -4), (-18, -9, -7), delay=10)
    m.beat("front_right_paw", (12, 17, -10), (25, -11, 12), (31, -18, 20), delay=23)
    m.beat("front_left_leg", (4, -6, -5), (-8, 3, -5), (-6, 6, -3))
    m.beat("front_left_elbow", (-6, 0, 0), (12, 0, 0), (7, 0, 0))
    m.beat("taiji_medallion", (-6, 5, 9), (7, -3, -11), (2, -4, -13), delay=43)
    m.save()

    # The charge controller turns the root and tucks the upper legs. These
    # clips animate the bent elbows, paw pads, cloth and loose fittings only.
    for skill in ("roll", "nap"):
        rolling = skill == "roll"
        m = Motion(PANDA, skill)
        m.beat("tail", (4, 0, 0), (-35 if rolling else -16, 0, 0), (-21, 0, 0), hold=134)
        m.beat("bamboo_sash", pose(), pose(scale=(1.03, 1.025, 1.025)), pose(), hold=112)
        m.beat("taiji_medallion", pose(-2), pose(-11, 0, 13, scale=(1.13, 1.13, 1)),
               pose(-8, 0, -6, scale=(1.05, 1.05, 1)), hold=116)
        if not rolling:
            m.beat("jaw", (4, 0, 0), (19, 0, 0), (7, 0, 0), hold=125)
            m.beat("muzzle", pose(), pose(pos=(0, -.35, -.25)), pose(pos=(0, -.19, -.15)), hold=111)
        for side, sign in SIDES:
            m.beat(f"ear_{side}", (3, 0, 0), (-19, sign * 6, sign * 11), (-14, 0, sign * 4), hold=104)
            for end, direction in (("front", 1), ("hind", -1)):
                bend = direction * (24 if rolling else 16)
                m.beat(f"{end}_{side}_elbow", (bend * .35, 0, 0), (bend, 0, sign * 8), (bend * .7, 0, sign * 5),
                       hold=132)
                m.beat(f"{end}_{side}_paw", (-bend * .2, 0, 0), (-bend * .7, 0, sign * 9),
                       (-bend * .4, 0, sign * 6), delay=15, hold=129)
        m.save()

    m = Motion(PANDA, "sneeze")
    m.beat("body", pose(-7, pos=(0, -.9, 1)), pose(4, pos=(0, .2, -.8)), pose(2), delay=-17)
    m.beat("head", (-24, -3, 3), (18, 2, -3), (11, 1, -1))
    m.keys("jaw", (95, (7, 0, 0)), (189, (12, 0, 0)), (250, (29, 0, 0), "SNAP_OUT"),
           (336, (21, 0, 0)), (445, (3, 0, 0)))
    m.beat("muzzle", pose(pos=(0, -.56, .3)), pose(pos=(0, -.2, -.6)), pose(pos=(0, 0, -.2)))
    m.beat("taiji_medallion", (-6, 0, 0), (13, 0, 4), (-5, 0, 2), delay=46)
    for side, sign in SIDES:
        m.beat(f"ear_{side}", (-9, 0, sign * 7), (22, 0, -sign * 9), (-11, 0, sign * 3), delay=23)
        m.beat(f"front_{side}_elbow", (-8, 0, 0), (12, 0, 0), (6, 0, 0))
    m.cue("SOCKET_VFX", "socket=MouthSocket")
    m.save()

    m = Motion(PANDA, "grove")
    m.beat("body", pose(-15, pos=(0, -2, 1)), pose(4, pos=(0, .5, -.75)), pose(2, pos=(0, .25, 0)))
    m.beat("head", (-7, 0, 0), (14, 0, 0), (3, 0, 0), delay=28)
    m.beat("taiji_medallion", pose(-12), pose(16, scale=(1.15, 1.15, 1)), pose(-6), delay=36)
    m.beat("tail", (8, 0, 0), (-24, 0, 0), (-9, 0, 0), delay=25)
    for side, sign in SIDES:
        lag = 8 * sign
        m.beat(f"front_{side}_leg", (-61, sign * 12, -sign * 15), (-8, 0, -sign * 6), (-4, 0, -sign * 3), delay=lag)
        m.beat(f"front_{side}_elbow", (-19, 0, 0), (14, 0, 0), (8, 0, 0), delay=lag + 9)
        m.beat(f"front_{side}_paw", (27, 0, 0), (-12, 0, sign * 6), (-8, 0, sign * 3), delay=lag + 13)
        m.beat(f"hind_{side}_leg", (16, 0, 0), (-4, 0, 0), (-2, 0, 0))
    m.cue("DUST_PUFF", offset=12)
    m.save()


def rabbit():
    for ready in (False, True):
        m = baseline(RABBIT, "ready" if ready else "idle", 1240 if ready else 2190)
        m.cycle("body", lambda t: pose(2 * ready + 1.4 * sin(t), pos=(0, .24 * sin(t), 0)))
        m.cycle("head", lambda t: (-5 * ready - 2 * sin(t), (3 if ready else 9) * cos(t), 2 * sin(t)))
        m.cycle("jaw", lambda t: (3 + 3 * cos(2 * t), 0, 0))
        m.cycle("tail", lambda t: (-8 * ready + 5 * sin(2 * t), 5 * cos(t), 0))
        for side, sign in SIDES:
            m.cycle(f"ear_{side}", lambda t: (-18 * ready + 7 * sin(t), 8 * cos(t), sign * 6 * sin(2 * t)),
                    phase=sign * .6)
            m.cycle(f"ear_tip_{side}", lambda t: (7 * cos(t), 0, sign * 9 * sin(2 * t)), phase=sign * .6 - .4)
            m.cycle(f"scarf_tail_{side}", lambda t: (-5 + 6 * sin(t), sign * 4 * sin(t), sign * 3 * cos(t)))
        m.save()

    m = baseline(RABBIT, "move", 514)
    m.cycle("body", lambda t: pose(-6 * sin(t), pos=(0, -.73 + 1.05 * cos(t), -.25 * sin(t))))
    m.cycle("head", lambda t: (4 * sin(t - .25), 0, 0))
    m.cycle("tail", lambda t: (-9 + 14 * sin(t - .7), 0, 0))
    for side, sign in SIDES:
        m.cycle(f"ear_{side}", lambda t: (-34 + 13 * cos(t), 0, sign * 4 * sin(t)))
        m.cycle(f"ear_tip_{side}", lambda t: (-12 + 18 * cos(t - .7), 0, sign * 4 * cos(t)))
        m.cycle(f"scarf_tail_{side}", lambda t: (-18 + 12 * sin(t - 1), sign * 6 * sin(t), 0))
        m.cycle(f"hind_hock_{side}", lambda t: (24 * sin(t - .4), 0, 0))
        m.cycle(f"hind_paw_{side}", lambda t: (-16 * sin(t - .8), 0, 0))
        m.cycle(f"front_paw_{side}", lambda t: (17 * sin(t - .45), 0, 0))
    m.save()

    for skill in ("attack", "nap", "grove"):
        # All three bites share an incisor snap. W plants both claws to draw
        # blood, R stretches the full silhouette into a targeted pounce.
        pounce = skill == "grove"
        reach = {"attack": .8, "nap": 1.15, "grove": 1.95}[skill]
        m = Motion(RABBIT, skill, 601, 204, layer=3) if skill == "attack" else Motion(RABBIT, skill)
        m.beat("body", pose(7, pos=(0, .46, .54)), pose(-5, pos=(0, -.6 * reach, -reach)),
               pose(5, pos=(0, .15, -.5 * reach)), delay=-24)
        m.beat("head", (-13, 0, -4), (12, 0, 5), (7, -4, 2))
        m.beat("jaw", (20 + 9 * reach, 0, 0), (-3, 0, 0), (4, 0, 0), delay=13)
        m.beat("tail", (-9, 0, 0), (14, 0, 0), (7, 0, 0))
        for side, sign in SIDES:
            m.beat(f"ear_{side}", (10, 0, sign * 7), (-27 * reach, 0, -sign * 6), (-15, 0, 0), delay=7)
            m.beat(f"ear_tip_{side}", (13, 0, 0), (-17 * reach, 0, 0), (12, 0, 0), delay=38)
            m.beat(f"front_leg_{side}", (-12, sign * 6, 0), (-29 * reach, -sign * 6, 0),
                   (-17, -sign * 9, 0), delay=sign * 9)
            m.beat(f"front_paw_{side}", (-12, 0, 0), (32, 0, sign * 6), (14, 0, sign * 12), delay=13)
            m.beat(f"scarf_tail_{side}", (5, 0, 0), (-18 * reach, sign * 17, 0), (-9, sign * 11, 0), delay=27)
            if pounce:
                m.beat(f"hind_leg_{side}", (-23, 0, 0), (43, 0, -sign * 9), (15, 0, 0))
                m.beat(f"hind_hock_{side}", (22, 0, 0), (-20, 0, 0), (12, 0, 0), delay=23)
                m.beat(f"hind_paw_{side}", (7, 0, 0), (31, 0, 0), (-16, 0, 0), delay=32)
            if skill == "nap":
                for i in range(3):
                    m.beat(f"steel_claw_{side}_{i}", (-8, 0, 0), (17, (i - 1) * 8, 0), (8, 0, 0), delay=17)
        if pounce:
            m.cue("DUST_PUFF", offset=125)
        m.save()

    m = Motion(RABBIT, "roll")
    m.keys("body", (67, pose(-7, -9, -7, pos=(0, -.55, -.7))), (132, pose(3, 13, 8)),
           (199, pose(-6, 9, 6, pos=(0, -.52, -.71))), (274, pose(3, -14, -8)), (365, pose(2, -5, -2)))
    m.keys("head", (62, (0, 12, 4)), (142, (7, -13, -7)), (207, (0, -12, -4)), (283, (8, 13, 7)))
    for side, sign in SIDES:
        lag = 132 if sign > 0 else 0
        m.beat(f"front_leg_{side}", (-36, sign * 22, -sign * 29), (-73, -sign * 12, sign * 7),
               (-28, -sign * 23, sign * 13), delay=lag)
        m.beat(f"front_paw_{side}", (-18, 0, 0), (33, -sign * 9, sign * 14), (18, 0, sign * 9), delay=lag + 14)
        m.beat(f"ear_{side}", (-9, 0, 0), (-41, 0, sign * 6), (-31, 0, 0), delay=lag)
        m.beat(f"ear_tip_{side}", (6, 0, 0), (-21, 0, -sign * 4), (11, 0, 0), delay=lag + 36)
        m.beat(f"scarf_tail_{side}", (-10, 0, 0), (-29, sign * 18, 0), (-12, sign * 12, 0), delay=lag + 18)
        for i in range(3):
            m.beat(f"steel_claw_{side}_{i}", (-11, 0, 0), (19, (i - 1) * 11, 0), (5, 0, 0), delay=lag + 19)
    m.save()

    # Backflip angle follows actual dash progress. The feet fold during the
    # rotation then extend ahead of the head and scarf, ready to land.
    m = Motion(RABBIT, "sneeze")
    m.keys("head", (65, (-14, 0, 0)), (185, (12, 0, 0)), (322, (-9, 0, 0)), (405, (5, 0, 0)))
    m.keys("tail", (91, (-29, 0, 0)), (225, (16, 0, 0)), (357, (-14, 0, 0)))
    for side, sign in SIDES:
        m.keys(f"ear_{side}", (85, (19, 0, sign * 8)), (188, (-39, 0, -sign * 8)), (321, (-21, 0, 0)),
               (403, (11, 0, 0)))
        m.keys(f"ear_tip_{side}", (113, (26, 0, sign * 5)), (234, (-24, 0, 0)), (364, (18, 0, 0)))
        m.keys(f"front_leg_{side}", (78, (-41, 0, -sign * 12)), (202, (25, 0, sign * 6)),
               (310, (-23, 0, 0)), (382, (-3, 0, 0)))
        m.keys(f"hind_leg_{side}", (91, (28, 0, 0)), (192, (-32, 0, 0)), (320, (9, 0, -sign * 12)))
        m.keys(f"hind_hock_{side}", (114, (-23, 0, 0)), (222, (28, 0, 0)), (344, (-12, 0, 0)))
        m.keys(f"hind_paw_{side}", (109, (21, 0, 0)), (239, (-24, 0, 0)), (349, (13, 0, 0)))
        m.beat(f"scarf_tail_{side}", (18, 0, 0), (-25, sign * 9, 0), (6, -sign * 9, 0), delay=73)
    m.cue("DUST_PUFF", offset=265)
    m.save()


def charges():
    # Rider couches the lance while the horse collects its neck. Do not
    # override the footfall or start a gallop until the server releases it.
    m = Charge(HORSE, "sentence")
    m.hold("spine", lambda a, p: (10 * a + p, -5 * a, 0))
    m.hold("chest", lambda a, p: (5 * a, -4 * a, -2 * a + p))
    m.hold("head", lambda a, p: (-13 * a - p, 8 * a, 0))
    m.hold("upper_arm_r", lambda a, p: (-65 * a - 2 * p, 15 * a, 12 * a))
    m.hold("forearm_r", lambda a, p: (-29 * a + 2 * p, 4 * a, -3 * a), lag=.05)
    m.hold("hand_r", lambda a, p: (8 * a, -4 * a + p, -10 * a), lag=.09)
    m.hold("upper_arm_l", lambda a, p: (-38 * a + p, 21 * a, -8 * a))
    m.hold("forearm_l", lambda a, p: (-17 * a, 8 * a, 0))
    m.hold("mount_neck", lambda a, p: (13 * a + 1.5 * p, 0, 0))
    m.hold("mount_head", lambda a, p: (-8 * a - p, 0, 0))
    m.hold("mount_horse_jaw", lambda a, p: (12 * a + 4 * p, 0, 0), lag=.06)
    m.hold("mount_tail_base", lambda a, p: (-16 * a, 6 * p, 0))
    for side, sign in SIDES:
        m.hold(f"mount_horse_ear_{side}", lambda a, p: (-18 * a, sign * 4 * p, sign * 6 * a))
    m.save()

    # Body curl is driven by the charge controller. Fold the lower limbs
    # progressively and let the sash medallion settle against the chest.
    m = Charge(PANDA, "roll")
    m.hold("tail", lambda a, p: (-29 * a - 2 * p, 0, 0))
    m.hold("bamboo_sash", lambda a, p: pose(scale=(1 + .026 * a, 1 + .012 * a + .006 * p, 1 + .02 * a)))
    m.hold("taiji_medallion", lambda a, p: pose(-10 * a + 2 * p, 0, 9 * a,
                                                scale=(1 + .09 * a, 1 + .09 * a, 1)))
    for side, sign in SIDES:
        m.hold(f"ear_{side}", lambda a, p: (-15 * a, sign * 5 * a, sign * (9 * a + 2 * p)))
        for end, direction in (("front", 1), ("hind", -1)):
            m.hold(f"{end}_{side}_elbow", lambda a, p: (direction * (22 * a + p), 0, sign * 7 * a))
            m.hold(f"{end}_{side}_paw", lambda a, p: (-direction * (14 * a + 2 * p), 0, sign * 7 * a),
                   lag=.06)
    m.save()

    # Chitin flares from the back towards the jaws in a tightening wave.
    # Counter-rotate neighbours so all seven links stay close to the ground.
    m = Charge(MINER, "gnaw")
    m.hold("body", lambda a, p: pose(pos=(0, -.35 * a - .09 * p, .95 * a)))
    m.hold("head", lambda a, p: (-16 * a + p, 0, 1.6 * p))
    for i in range(7):
        flip = 1 if i % 2 == 0 else -1
        lag = (6 - i) * .045
        m.hold(f"crest_{i}", lambda a, p: (-23 * a - 4 * p, 0, 0), lag=lag)
        m.hold(f"segment_{i}", lambda a, p: (-1.6 * flip * a, flip * (2.2 * a + .6 * p), 0), lag=lag)
    for side, sign in SIDES:
        m.hold(f"jaw_{side}", lambda a, p: (-12 * a, sign * (36 * a + 3 * p), 0))
        m.hold(f"antenna_{side}", lambda a, p: (18 * a + 3 * p, sign * (12 * a + 4 * p), 0))
        m.hold(f"leg_{side}_0", lambda a, p: (-16 * a, sign * 6 * a, sign * 3 * p))
        m.hold(f"tail_{side}", lambda a, p: (-9 * a, sign * (15 * a + 2 * p), 0))
    m.save()


def main():
    for mounted in MOUNTS:
        mounted_locomotion(mounted)
    horse_skills()
    jockey_skills()
    cave_spider()
    miner()
    panda()
    rabbit()
    charges()


if __name__ == "__main__":
    main()
