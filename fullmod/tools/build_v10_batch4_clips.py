"""Author the six airborne hero rigs' additive motions and per-action tracks.

Angles use the ModelPart axes in degrees. Offsets are model pixels (+Y down).
The renderer retains wingbeats, hover, hero forms and status-dependent poses.
These tracks add weight transfer and secondary motion around those base poses.
"""

import json
import math
from pathlib import Path
import struct

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena"
SIDES = (("left", 1), ("right", -1))
MODES = ("idle", "ready", "move")
ZERO = (0, 0, 0)


def bone_names():
    meshes = json.loads((ASSETS / "costume_meshes.json").read_text(encoding="utf-8"))
    bones = {name: set(mesh["bones"]) for name, mesh in meshes.items()}
    for hero in ("bee", "blaze", "wither", "ghast", "phantom"):
        path = ASSETS / "costume_extensions" / f"{hero}.json"
        bones[hero].update(json.loads(path.read_text(encoding="utf-8"))["bones"])
    # Dragon forms use a baked triangle skin with a different joint table.
    with (ASSETS / "ender_dragon_shyvana.bin").open("rb") as stream:
        _, _, count = struct.unpack(">4sHH", stream.read(8))
        dragon = set()
        for _ in range(count):
            size = stream.read(1)[0]
            dragon.add(stream.read(size).decode("utf-8"))
            _, _, _, _, triangles = struct.unpack(">hfffi", stream.read(18))
            stream.seek(triangles * 61, 1)
        bones["ender_dragon"] = bones["ender_dragon_grounded"] = dragon
    return bones


def frame(time, rotation=ZERO, offset=None, scale=None, ease="EASE_IN_OUT"):
    def vector(values):
        return [round(value, 3) for value in values]
    key = {"timeMs": round(time), "rot": vector(rotation), "easing": ease}
    if offset is not None:
        key["pos"] = vector(offset)
    if scale is not None:
        key["scale"] = vector(scale)
    return key


class Motion:
    def __init__(self, hero, action, duration, release=0, layer=4):
        self.hero = hero
        self.action = action
        self.duration = duration
        self.release = release
        self.layer = layer
        self.bones = {}
        self.notifies = []

    def track(self, name, *frames):
        if name not in JOINTS[self.hero]:
            raise ValueError(f"Unknown {self.hero} joint {name}")
        if name in self.bones:
            raise ValueError(f"Repeated {name} track in {self.hero}/{self.action}")
        keys = list(frames)
        if keys[0]["timeMs"] > 0:
            keys.insert(0, frame(0))
        if keys[-1]["timeMs"] < self.duration:
            keys.append(frame(self.duration))
        if any(a["timeMs"] >= b["timeMs"] for a, b in zip(keys, keys[1:])):
            raise ValueError(f"Invalid key order in {self.hero}/{self.action}/{name}")
        self.bones[name] = keys

    def stroke(self, name, gather, strike, follow=ZERO, *, delay=0, drift=None, stretch=None):
        """Wind up, snap and coast. Fractions of long skills never slow the strike itself."""
        release = self.release + delay
        load = max(12, release - min(85, release * .44))
        coast = min(self.duration - 35, release + min(150, (self.duration - release) * .43))
        positions = drift or (None, None, None)
        scales = stretch or (None, None, None)
        self.track(name, frame(load, gather, positions[0], scales[0], "EASE_IN_OUT"),
                   frame(release, strike, positions[1], scales[1], "SNAP_OUT"),
                   frame(coast, follow, positions[2], scales[2], "EASE_OUT"))

    def wave(self, name, base, delta, phase=0, *, drift=ZERO, size=0):
        """A seamless oscillation with a separate phase per nested joint."""
        times = [0.0, 1.0]
        for count in range(-2, 5):
            extremum = .25 + count * .5 - phase
            if .006 < extremum < .994:
                times.append(extremum)
        points = []
        for t in sorted(times):
            value = math.sin((t + phase) * math.tau)
            rot = [a + value * b for a, b in zip(base, delta)]
            pos = [value * x for x in drift] if drift != ZERO else None
            scale = (1 + value * size,) * 3 if size else None
            points.append(frame(t * self.duration, rot, pos, scale))
        self.track(name, *points)

    def notify(self, time, kind, payload=""):
        self.notifies.append({"timeMs": time, "type": kind, "payload": payload})

    def save(self):
        if self.action in CREATED.setdefault(self.hero, set()):
            raise ValueError(f"Duplicate clip {self.hero}/{self.action}")
        for name, track in self.bones.items():
            if not track or track[0]["timeMs"] != 0 or track[-1]["timeMs"] != self.duration:
                raise ValueError(f"Invalid timeline {self.hero}/{self.action}/{name}")
            if self.layer == 1 and any(track[0].get(k) != track[-1].get(k) for k in ("rot", "pos", "scale")):
                raise ValueError(f"Open loop {self.hero}/{self.action}/{name}")
        CREATED[self.hero].add(self.action)
        data = {"id": f"{self.hero}/{self.action}", "durationMs": self.duration,
                "layer": self.layer, "mask": "FULL_BODY", "loop": self.layer == 1,
                "notifies": self.notifies, "bones": self.bones}
        path = ASSETS / "animations" / self.hero / f"{self.action}.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        # One keyframe per line keeps frame changes easy to review in Git.
        content = json.dumps({k: v for k, v in data.items() if k != "bones"}, indent=2)[:-2]
        tracks = []
        for name, keys in self.bones.items():
            rows = ",\n".join("      " + json.dumps(key) for key in keys)
            tracks.append(f'    "{name}": [\n{rows}\n    ]')
        path.write_text(content + ',\n  "bones": {\n' + ",\n".join(tracks) + "\n  }\n}\n",
                        encoding="utf-8")


def dragon_idle():
    for grounded in (False, True):
        hero = "ender_dragon_grounded" if grounded else "ender_dragon"
        for mode, period in zip(MODES, (3230, 1970, 1480)):
            run, ready = mode == "move", mode == "ready"
            motion = Motion(hero, mode, period, layer=1)
            motion.wave("neck_base", (6 if ready else 0, 0, 0), (1.3, 2.4, 0), -.1)
            motion.wave("neck_upper", (-3 if ready else 0, 0, 0), (-.9, 2.6, 1), -.18)
            motion.wave("head", (2 if ready else 0, 0, 0), (-1, -3, -.8), -.26)
            motion.wave("jaw", (6 if ready else 2, 0, 0), (1.8, 0, 0), -.33)
            for i in range(6):
                motion.wave(f"tail_{i}", (0, 0, 0), (1.5, 1.8 + i * .42, .6), -i * .08)
            for side, sign in SIDES:
                if grounded:
                    motion.wave(f"wing_elbow_{side}", (0, 6 * ready * sign, 0), (1, 1.7 * sign, 0), -.07)
                    motion.wave(f"wingtip_{side}", ZERO, (0, 2.1 * sign, 2.8 * sign), -.2)
                    motion.wave(f"{side}_front_ankle", ZERO, (1.4 * run, sign * 1.1, 0), -.2 * sign)
                else:
                    motion.wave(f"wing_elbow_{side}", (0, -sign * (6 + run * 7), 0),
                                (1.4, 2.3 * sign, 0), -.11)
                    motion.wave(f"wingtip_{side}", (0, -sign * 5, 0), (2, 3.1 * sign, 0), -.27)
                    for leg, offset in (("front", 0), ("hind", -.2)):
                        motion.wave(f"{side}_{leg}_knee", (6 * ready, 0, 0),
                                    (4.5, 1.6 * sign, 2.2 * sign), offset - .07 * sign)
                        motion.wave(f"{side}_{leg}_ankle", (10 * run, 0, 0),
                                    (-6.2, 0, -1.9 * sign), offset - .14 - .07 * sign)
            motion.save()


def dragon_sail(motion, fold, sweep, follow):
    for side, sign in SIDES:
        for index, (part, leverage) in enumerate((("wing", 1), ("wing_elbow", .62),
                                                    ("wing_wrist", .41), ("wingtip", .32))):
            pitch = (index - 1.5) * 2
            def stroke(values):
                yaw, roll = values
                return (pitch, sign * leverage * yaw, sign * leverage * roll)
            motion.stroke(f"{part}_{side}", stroke(fold), stroke(sweep), stroke(follow), delay=index * 24)


def dragon():
    hero = "ender_dragon"
    dragon_idle()
    for grounded in (False, True):
        motion = Motion(hero, "landed_attack" if grounded else "attack", 780, 265)
        motion.stroke("neck_base", (-8, -7, -5), (13, 4, 3), (9, 1, 0))
        motion.stroke("neck_upper", (-5, 4, 0), (-6, -2, 0), (2, 0, 0), delay=16)
        motion.stroke("head", (-6, 8, 2), (10, -3, -4), (4, -2, 0), delay=27)
        motion.stroke("jaw", (32, 0, 0), (1, 0, 0), (4, 0, 0), delay=30)
        motion.stroke("right_front_leg", (-27, 15, -13), (18, -19, 12), (16, -5, 4))
        motion.stroke("right_front_knee", (-16, 0, 0), (19, 0, 0), (6, 0, 0), delay=19)
        motion.stroke("right_front_ankle", (18, -14, 0), (-29, 17, -5), (-8, 5, 0), delay=32)
        motion.stroke("body", (-2, -4, 0), (2, 4, 0), (0, 3, 0),
                      drift=((0, -.36, .73), (0, -.19, -1.48), (0, 0, -.76)))
        if not grounded:
            dragon_sail(motion, (5, -9), (-9, 14), (1, 4))
        motion.save()

    # Channel the breath through a flexed cervical chain. Pulse the jaw on each sustained exhale.
    breath = Motion(hero, "breath", 2260, 200, 3)
    breath.track("neck_base", frame(120, (-13, 0, 0)), frame(200, (12, 0, 0), ease="SNAP_OUT"),
                 frame(660, (10, 3, 0)), frame(1130, (8, -4, 0)), frame(2010, (12, 1, 0)))
    breath.track("neck_upper", frame(160, (-7, 0, 0)), frame(225, (-6, 0, 0), ease="SNAP_OUT"),
                 frame(730, (-3, -4, 0)), frame(1280, (-2, 3, 0)), frame(2010, (-5, 0, 0)))
    breath.track("head", frame(140, (-9, 0, 0)), frame(245, (12, 0, 0), ease="EASE_OUT"),
                 frame(740, (9, 1, 0)), frame(1380, (12, -2, 0)), frame(2010, (8, 0, 0)))
    breath.track("jaw", frame(120, (15, 0, 0)), frame(201, (45, 0, 0), ease="SNAP_OUT"),
                 *[frame(t, (32 if i % 2 == 0 else 43, 0, 0))
                   for i, t in enumerate((390, 500, 872, 1000, 1372, 1500, 1872, 2000))])
    for side, sign in SIDES:
        breath.track("wing_elbow_" + side, frame(140, (0, -8 * sign, -6 * sign)),
                     frame(260, (0, 7 * sign, 9 * sign)), frame(1680, (0, 1 * sign, 6 * sign)))
        breath.track(side + "_front_leg", frame(180, (-19, 0, 6 * sign)), frame(1500, (-9, 0, 2 * sign)))
    breath.save()

    bite = Motion(hero, "landed_jaws", 750, 250)
    bite.stroke("body", (0, -5, 0), (1, 6, 0), (0, 2, 0),
                drift=((0, -.53, 1.2), (0, -.24, -2.9), (0, -.1, -1.4)))
    bite.stroke("neck_base", (-14, -7, 0), (21, 0, 0), (14, 8, 0))
    bite.stroke("neck_upper", (-11, 3, 0), (-8, 0, -3), (-6, 5, 0), delay=17)
    bite.stroke("head", (-14, -8, 5), (17, 3, -8), (10, 8, -4), delay=27)
    bite.track("jaw", frame(165, (48, 0, 0)), frame(210, (61, 0, 0)),
               frame(261, (1, 0, 0), ease="SNAP_OUT"), frame(353, (8, 0, 0), ease="OVERSHOOT"))
    for side, sign in SIDES:
        bite.stroke(side + "_front_leg", (-24, 0, sign * 5), (9, 0, 0), (4, 0, 0))
        bite.stroke(side + "_front_knee", (19, 0, 0), (-11, 0, 0), (-4, 0, 0), delay=23)
    dragon_sail(bite, (-4, 4), (20, -13), (7, -6))
    bite.save()

    sweep = Motion(hero, "sweep", 600, 109)
    sweep.stroke("body", (-4, -2, -4), (8, 2, 7), (3, 0, 4),
                 drift=((0, -.5, 0), (0, .12, -1.6), (0, -.64, -.46)))
    sweep.stroke("neck_base", (5, 0, 0), (-9, 0, 0), (-4, 0, 0))
    dragon_sail(sweep, (6, -24), (-27, 21), (-19, 8))
    for side, sign in SIDES:
        sweep.stroke(side + "_hind_leg", (-15, 0, -6 * sign), (27, 0, 0), (17, 0, 0))
        sweep.stroke(side + "_hind_knee", (12, 0, 0), (-16, 0, 0), (-9, 0, 0), delay=34)
    for i in range(6):
        sweep.stroke(f"tail_{i}", (3, -3, 0), (-5, 6, 0), (-1.5, 3, 0), delay=i * 23)
    sweep.save()

    gust = Motion(hero, "seam", 750, 250)
    dragon_sail(gust, (32, -41), (50, 24), (13, -13))
    gust.stroke("neck_base", (5, 0, 0), (-16, 0, 0), (-4, 0, 0))
    gust.stroke("jaw", (5, 0, 0), (38, 0, 0), (17, 0, 0), delay=21)
    gust.stroke("body", (0, 0, 0), (-3, 0, 0), (0, 0, 0),
                drift=((0, 0, .3), (0, -1.1, -.6), (0, -.2, -.45)))
    gust.notify(274, "DUST_PUFF")
    gust.save()

    takeoff = Motion(hero, "glide", 580, 121)
    dragon_sail(takeoff, (-4, -32), (28, 25), (12, -12))
    takeoff.stroke("body", (4, 0, 0), (-9, 0, 0), (-2, 0, 0),
                   drift=((0, 0, 0), (0, -2.9, -.39), (0, -2, 0)))
    takeoff.stroke("neck_upper", (4, 0, 0), (-8, 0, 0), (6, 0, 0), delay=15)
    for side, sign in SIDES:
        takeoff.stroke(side + "_front_leg", (6, 0, 0), (-24, 0, sign * 7), (-11, 0, 0))
        takeoff.stroke(side + "_hind_leg", (-7, 0, 0), (16, 0, 0), (12, 0, 0), delay=32)
    takeoff.save()

    # The fissure telegraph starts immediately and deals its first hit after ten ticks.
    impact = Motion(hero, "cloud", 700, 500)
    impact.stroke("neck_base", (-12, 0, 0), (24, 0, 0), (11, 0, 0))
    impact.stroke("head", (-8, 0, 0), (13, 0, 0), (3, 0, 0), delay=28)
    impact.track("jaw", frame(122, (23, 0, 0)), frame(404, (11, 0, 0)),
                 frame(500, (49, 0, 0), ease="SNAP_OUT"), frame(612, (37, 0, 0)))
    impact.stroke("body", (-3, 0, 0), (3, 0, 0), (1, 0, 0),
                  drift=((0, -3.4, 1), (0, -.42, -1.4), (0, -1.7, -.71)))
    dragon_sail(impact, (12, -26), (34, 19), (18, -3))
    for i in range(6):
        impact.stroke(f"tail_{i}", (2, 0, 0), (-4, 0, 0), (1, 0, 0), delay=24 * i)
    impact.notify(503, "DUST_PUFF")
    impact.save()


def wither():
    hero = "wither"
    for mode, period in zip(MODES, (3150, 2080, 1440)):
        motion = Motion(hero, mode, period, layer=1)
        lean = {"idle": 0, "ready": 2, "move": 5}[mode]
        motion.wave("body", (lean, 0, 0), (.65, 0, .95), drift=(0, .52, 0))
        motion.wave("star_core", ZERO, (0, 3.7, 0), -.06, size=.06)
        motion.wave("jaw", (3, 0, 0), (2, 0, 0), .05)
        for side, sign in SIDES:
            # Yaw and shoulder spread are already synchronized with the three projectile origins.
            motion.wave("head_" + side, (-lean, 0, 0), (1.6, 0, 2.3 * sign), sign * .12)
            motion.wave("jaw_" + side, (4, 0, 0), (3, 0, 0), sign * .12 - .09)
            motion.wave("chain_" + side, (lean * 2, 0, 0), (7, 0, sign * 3), -.1 * sign)
            motion.wave("pendant_" + side, (lean, 0, 0), (9, 2, sign * 5), -.1 * sign - .12)
            motion.wave("shoulder_spur_" + side, ZERO, (3.2, 0, sign * 2), -.1 * sign)
        for index in range(7):
            motion.wave(f"tail_{index}", (lean * .35, 0, 0),
                        (1.8, 1.9, .4 + index * .35), -.085 * index)
        motion.save()

    for action, duration, release, main_angle, secondary_angle in (
            ("attack", 700, 238, 22, 6), ("skull", 750, 150, 35, 9),
            ("chorus_skull", 750, 150, 37, 33), ("brand", 850, 250, 17, 23)):
        motion = Motion(hero, action, duration, release, 3)
        motion.stroke("head", (4, 0, 0), (-9, 0, 0), (-4, 0, 0),
                      drift=((0, -.16, .42), (0, .1, -.47), (0, .1, .05)))
        motion.stroke("jaw", (main_angle * .46, 0, 0), (main_angle, 0, 0), (5, 0, 0), delay=14)
        motion.stroke("star_core", ZERO, (0, 12, 0), (0, 3, 0),
                      stretch=((.89,) * 3, (1.22,) * 3, (1.04,) * 3))
        for side, sign in SIDES:
            delay = 0 if action == "chorus_skull" else (42 if sign > 0 else 17)
            aim = 12 if action == "brand" else 0
            motion.stroke("head_" + side, (3, 0, 3 * sign), (-6, sign * aim, -6 * sign),
                          (-2, sign * aim / 3, sign * 2), delay=delay)
            motion.stroke("jaw_" + side, (4, 0, 0), (secondary_angle, 0, 0), (5, 0, 0), delay=delay + 14)
            if action == "brand":
                motion.stroke("mantle_" + side, (0, 0, -6 * sign), (-4, 0, 11 * sign), (0, 0, 3 * sign))
        motion.save()

    ward = Motion(hero, "ward", 580, 104)
    ward.stroke("star_core", (0, 12, 0), (0, -12, 0), ZERO,
                stretch=((.91,) * 3, (1.27,) * 3, (1.15,) * 3))
    for side, sign in SIDES:
        ward.stroke("mantle_" + side, (2, 0, -7 * sign), (-4, 18 * sign, 9 * sign), (-3, 9 * sign, 4 * sign))
        ward.stroke("shoulder_spur_" + side, (7, 0, -4 * sign), (-8, 0, -17 * sign), ZERO, delay=26)
        ward.stroke("chain_" + side, (-7, 0, sign * 5), (15, 0, -sign * 27), (11, 0, -sign * 14), delay=44)
        ward.stroke("pendant_" + side, (9, 0, 0), (-17, 0, -sign * 12), (4, 0, sign * 4), delay=66)
    ward.save()

    storm = Motion(hero, "storm", 6700)
    # The head spread and torso lift come from the server-owned chorus buff. The bone
    # timeline only articulates the chant and the release, so they never add twice.
    for suffix, lag, angle in (("", 0, 33), ("_left", 55, 27), ("_right", 98, 31)):
        storm.track("jaw" + suffix,
                    *[frame(time + lag, (amount, 0, 0)) for time, amount in
                      ((210, angle), (960, 7), (1480, angle), (2240, 9), (2870, angle),
                       (3490, 5), (4040, angle), (4880, 9), (5410, angle), (5680, 8))],
                    frame(6000, (44, 0, 0), ease="SNAP_OUT"), frame(6280, (15, 0, 0)))
    storm.track("star_core", frame(235, ZERO, scale=(1.16,) * 3),
                frame(4930, (0, 9, 0), scale=(1.09,) * 3), frame(5840, ZERO, scale=(.84,) * 3),
                frame(6000, ZERO, scale=(1.4,) * 3, ease="SNAP_OUT"), frame(6170, ZERO, scale=(1.1,) * 3))
    for side, sign in SIDES:
        storm.track("chain_" + side, frame(380, (14, 0, -23 * sign)), frame(5300, (3, 0, -9 * sign)),
                    frame(5880, (-6, 0, -4 * sign)), frame(6040, (22, 0, -42 * sign), ease="SNAP_OUT"))
        storm.track("shoulder_spur_" + side, frame(260, (0, -8 * sign, -16 * sign)),
                    frame(5440, (0, 0, -9 * sign)), frame(6000, (0, 11 * sign, -21 * sign)))
    storm.save()


def phantom():
    hero = "phantom"
    for mode, period in zip(MODES, (2580, 1710, 1150)):
        motion = Motion(hero, mode, period, layer=1)
        run = mode == "move"
        ready = mode == "ready"
        motion.wave("body", (4 * run, 0, 0), (1.5, 0, 2.1), drift=(0, .35, 0))
        motion.wave("head", (7 * ready - 3 * run, 0, 0), (-1.3, 3.1, 0), -.12)
        for side, sign in SIDES:
            motion.wave("wing_" + side, (0, -sign * (run * 12 + ready * 4), 0), (1, 0, 4 * sign))
            motion.wave("wingtip_" + side, (0, -sign * run * 5, 0), (2, -sign * 4, sign * 5), -.14)
            motion.wave("falx_" + side, (0, sign * 9 * ready, 0), (8, 5 * sign, 0), -.23)
            motion.wave("pinion_" + side, (0, 6 * sign * ready, 0), (6, 4 * sign, 0), -.31)
        for i in range(4):
            motion.wave(f"tail_{i}", (-3 * run, 0, 0), (3, 1, 1), -.1 - i * .12)
        motion.save()

    for index, bank in enumerate((-1, 1), 1):
        rake = Motion(hero, f"attack_{index}", 650, 221)
        rake.stroke("body", (-4, -9 * bank, -8 * bank), (5, 14 * bank, 12 * bank),
                    (1, 7 * bank, 4 * bank), drift=((0, -.51, .71), (0, .23, -1), (0, 0, -.31)))
        rake.stroke("head", (-11, 6 * bank, 0), (9, -8 * bank, 0), (5, -4 * bank, 0))
        for side, sign in SIDES:
            slicing = bank == sign
            rake.stroke("wing_" + side, (0, -18 * sign, -19 * sign),
                        (0, (34 if slicing else -15) * sign, 21 * sign), (0, 9 * sign, 4 * sign))
            rake.stroke("wingtip_" + side, (0, -20 * sign, 6 * sign),
                        (0, (27 if slicing else -8) * sign, 9 * sign), (0, 7 * sign, 0), delay=23)
            rake.stroke("falx_" + side, (13, 0, 0), (-22, sign * 24, 0), (-5, sign * 7, 0), delay=40)
        rake.save()

    for name, duration, impulse, pitch, roll, draw, spread in (
            ("climb", 650, 131, -9, 6, -28, 12),
            ("dive", 750, 106, 13, -8, -33, -25),
            ("flyby", 900, 162, 6, 17, -18, -37)):
        motion = Motion(hero, name, duration, impulse)
        if name == "dive":
            motion.track("body", frame(62, (-8, 0, 8), (0, -.6, .1)),
                         frame(111, (18, 0, -8), (0, .35, -1.05), ease="SNAP_OUT"),
                         frame(328, (16, 0, -3), (0, .5, -.5)), frame(403, (4, 0, -1), (0, .94, -.08)),
                         frame(512, (-6, 0, 2), (0, -.44, .27)))
            motion.notify(405, "DUST_PUFF")
        else:
            motion.stroke("body", (-pitch * .6, 0, -roll), (pitch, 0, roll), (pitch * .44, 0, roll * -.36),
                          drift=((0, -.6, .1), (0, -1 if name == "climb" else .35, -1.05), (0, -.27, -.46)))
        motion.stroke("head", (6, 0, 0), (-pitch * .63, 0, -roll * .6), (-2, 0, 0), delay=15)
        for side, sign in SIDES:
            motion.stroke("wing_" + side, (0, draw * sign, -18 * sign),
                          (0, spread * sign, 13 * sign), (0, spread * .61 * sign, 4 * sign))
            motion.stroke("wingtip_" + side, (0, draw * sign * .6, -11 * sign),
                          (0, spread * sign * .7, 15 * sign), (0, -6 * sign, 5 * sign), delay=34)
            motion.stroke("falx_" + side, (-3, 0, 0), (18, -12 * sign, 3), (6, 0, 0), delay=57)
            motion.stroke("pinion_" + side, (3, 0, 0), (-21, 18 * sign, 0), (6, 0, 0), delay=74)
        for i in range(4):
            motion.stroke(f"tail_{i}", (pitch * .54, 0, 0), (-pitch * .57, roll * .25, 0),
                          (-3, roll * -.26, 0), delay=i * 27)
        motion.save()

    dust = Motion(hero, "bank", 1100, 550)
    dust.track("body", frame(115, (-6, 0, 0), (0, -.8, 0)), frame(490, (-7, 0, -6), (0, -1.68, 0)),
               frame(571, (4, 0, 6), (0, -.25, -.3), ease="SNAP_OUT"), frame(810, (-2, 0, 1)))
    dust.stroke("head", (9, 0, 0), (-5, 0, 0), (3, 0, 0))
    for side, sign in SIDES:
        for part, delay, strength in (("wing", 0, 1), ("wingtip", 34, .67), ("falx", 58, .36)):
            dust.track(f"{part}_{side}",
                       *[frame(t + delay, (0, -sign * 4, value * sign * strength),
                               ease="EASE_IN_OUT" if value < 0 else "SNAP_OUT")
                         for t, value in ((90, -21), (153, 16), (259, -25), (325, 20),
                                          (473, -38), (550, 36), (745, -11), (892, 4))])
    dust.save()


def blaze():
    hero = "blaze"
    for mode, period in zip(MODES, (2900, 1620, 1220)):
        motion = Motion(hero, mode, period, layer=1)
        lean = {"idle": 0, "ready": 2, "move": 5}[mode]
        motion.wave("head", (lean, 0, 0), (1.1, 2.5, .6), -.12)
        motion.wave("core", ZERO, (0, 6, 0), size=.06)
        for ring in (1, 2):
            for i in range(4):
                phase = .25 * i - .11 * ring
                motion.wave(f"rod_{ring}_{i}", (0, 0, lean * .7), (1, 0, 3.8), phase, drift=(0, .34, 0))
                motion.wave(f"fin_{ring}_{i}", (0, 0, -lean * 1.7), (-6, 0, 7), phase - .12)
        motion.save()

    attack = Motion(hero, "attack", 720, 245, 3)
    attack.stroke("head", (6, 3, -2), (-8, -3, 2), (-3, 0, 0))
    attack.stroke("core", (0, -10, 0), (0, 17, 0), (0, 6, 0),
                  drift=((0, 0, -.64), (0, 0, 1.2), (0, 0, .3)),
                  stretch=((.86,) * 3, (1.24,) * 3, (1.04,) * 3))
    for i in range(4):
        attack.stroke(f"rod_1_{i}", (4, -9, -7), (-5, 11, 17), (-1, 5, 8), delay=9 * i)
        attack.stroke(f"fin_1_{i}", (0, 0, 11), (0, -6, -22), (0, 0, -8), delay=20 + 9 * i)
    attack.save()

    # Sixteenth tick closes the line, with pulses at ticks 1, 8 and 15.
    volley = Motion(hero, "salvo", 950, 50)
    volley.track("core", *[frame(t + off, (0, yaw, 0), (0, 0, z), (size,) * 3, ease)
                           for t in (50, 400, 750)
                           for off, yaw, z, size, ease in ((-37, -7, -.31, .92, "EASE_IN"),
                                                         (0, 10, .87, 1.23, "SNAP_OUT"),
                                                         (106, 4, .27, 1.07, "EASE_OUT"))])
    volley.track("head", *[frame(t + off, (angle, 0, 0))
                           for t in (50, 400, 750) for off, angle in ((-32, 3), (19, -6), (111, -1))])
    for ring, release in enumerate((50, 400, 750)):
        for i in range(4):
            volley.stroke(f"rod_{ring}_{i}", (0, -5, -4), (0, 7, 11), (0, 2, 3),
                          delay=release - 50 + 7 * i,
                          drift=((0, .43, 0), (0, -1.6, -.44), (0, -.43, 0)))
    volley.save()

    for action, closing in (("updraft", False), ("stoke", True)):
        motion = Motion(hero, action, 580, 117 if closing else 100)
        motion.stroke("head", (4, 0, 0), (-5 if closing else -13, 0, 0), (-3, 0, 0))
        motion.stroke("core", (0, 7, 0), (0, -17, 0), (0, -5, 0),
                      stretch=((1.11,) * 3, ((.71 if closing else 1.35),) * 3, (1.03,) * 3))
        for ring in range(3):
            for i in range(4):
                delay = 12 * i + 31 * ring
                offset = (ring - 1) * (1.7 if not closing else -1.65)
                roll = -19 if closing else 20
                motion.stroke(f"rod_{ring}_{i}", (0, 4, -roll * .36), (0, -8, roll), (0, -4, roll * .46),
                              delay=delay, drift=((0, -offset * .3, 0), (0, offset, 0), (0, offset * .4, 0)))
                if ring:
                    motion.stroke(f"fin_{ring}_{i}", (0, 0, 3), (0, 0, -roll), (0, 0, -roll * .3),
                                  delay=30 + delay)
        motion.save()

    furnace = Motion(hero, "furnace", 3350)
    pulses = (750, 1500, 2250, 3000)
    furnace.track("core", *[frame(t + off, (0, angle, 0), (0, 0, thrust), (size,) * 3, ease)
                            for t in pulses
                            for off, angle, thrust, size, ease in ((-151, -13, -.8, .84, "EASE_IN_OUT"),
                                                                 (0, 20, .72, 1.42, "SNAP_OUT"),
                                                                 (190, 10, .24, 1.17, "EASE_OUT"))])
    furnace.track("head", *[frame(t + off, (angle, 0, 0)) for t in pulses
                            for off, angle in ((-176, 2.5), (36, -9), (172, -3.5))])
    for ring in (1, 2):
        for i in range(4):
            delay = 25 * (ring - 1) + 8 * i
            furnace.track(f"rod_{ring}_{i}", frame(375, (6, 0, 11)),
                          *[frame(t + delay + off, (0, 0, angle), (0, (ring * 2 - 3) * gap, 0), ease=ease)
                            for t in pulses
                            for off, angle, gap, ease in ((-99, 5, .2, "EASE_IN_OUT"),
                                                          (12, 23, 1.7, "SNAP_OUT"),
                                                          (186, 13, .81, "EASE_OUT"))])
            furnace.track(f"fin_{ring}_{i}", frame(600, (0, 0, -8)),
                          *[frame(t + delay + off, (angle, 0, -angle))
                            for t in pulses for off, angle in ((50, 24), (202, 7))])
    furnace.save()


def ghast():
    hero = "ghast"
    for mode, period in zip(MODES, (3750, 2390, 1650)):
        motion = Motion(hero, mode, period, layer=1)
        speed = {"idle": 0, "ready": .36, "move": 1}[mode]
        motion.wave("body", (2 * speed, 0, 0), (.83, .52, 1.4), drift=(0, .73, 0))
        motion.wave("mouth", ZERO, (.7, 0, 0), -.06, size=.035)
        for side, sign in SIDES:
            motion.wave("gill_" + side, ZERO, (0, sign * 5, 0), -.12)
            motion.wave("tear_" + side, (6 * speed, 0, 0), (3, 0, 4), sign * .06)
            motion.wave("teardrop_" + side, (3 * speed, 0, 0), (4, 0, 4), sign * .06 - .18, size=.06)
        for i in range(9):
            lag = -.09 * (i // 3) - .05 * (i % 3)
            motion.wave(f"tentacle_{i}", (10 * speed, 0, 0), (3, 0, -3), lag)
            motion.wave(f"tentacle_{i}_mid", (5 * speed, 0, 0), (4, 0, 3), lag - .14)
            motion.wave(f"tentacle_{i}_tip", (3 * speed, 0, 0), (5, 0, 5), lag - .27)
        motion.save()

    for name, duration, release, angle, size in (
            ("attack", 720, 245, 5, 1.1), ("tear", 700, 200, 9, 1.23), ("feint", 580, 150, -8, 1.18)):
        shot = Motion(hero, name, duration, release)
        shot.stroke("body", (angle * .58, 0, 0), (-angle, 0, 0), (-angle * .42, 0, 0),
                    drift=((0, .1, -.37), (0, -.9, 1.6), (0, -.4, .46)))
        shot.stroke("mouth", ZERO, ZERO, ZERO,
                    stretch=((.86, .66, 1), (size, size * 1.31, 1), (1, 1.1, 1)))
        # Tuck the resting frown back behind the glowing throat while the jaw opens.
        shot.stroke("mouth_cover", ZERO, ZERO, ZERO,
                    drift=((0, .82, .2), (0, 2.9, 1.37), (0, 1.92, .86)),
                    stretch=((1, .85, 1), (.93, .09, 1), (.98, .28, 1)))
        for side, sign in SIDES:
            shot.stroke("lid_" + side, (10, 0, 0), (51, 0, 0), (22, 0, 0))
            shot.stroke("gill_" + side, (0, sign * -6, 0), (0, sign * 17, 0), (0, sign * 7, 0))
            shot.stroke("tear_" + side, (6, 0, -sign * 3), (-16, 0, -sign * 7), (-6, 0, 0), delay=21)
            shot.stroke("teardrop_" + side, (3, 0, 0), (-14, 0, -sign * 5), (8, 0, 0), delay=61)
        for i in range(9):
            sign = i % 3 - 1
            shot.stroke(f"tentacle_{i}", (8, 0, 4 * sign), (-16, 0, -9 * sign),
                        (-8, 0, -4 * sign), delay=(i // 3) * 19)
            shot.stroke(f"tentacle_{i}_tip", (4, 0, 0), (-11, 0, -6 * sign), (5, 0, 0),
                        delay=84 + (i // 3) * 19)
        shot.save()

    smoke = Motion(hero, "updraft", 580, 105)
    smoke.stroke("body", (2, 0, 2), (-3, 0, -5), (-1, 0, -1),
                 drift=((0, .4, 0), (0, -2.2, 0), (0, -1, 0)),
                 stretch=((1.02, .97, 1.02), (.93, 1.11, .93), (.97, 1.04, .97)))
    for i in range(9):
        sign = i % 3 - 1
        for segment, lag in (("", 0), ("_mid", 47), ("_tip", 92)):
            smoke.stroke(f"tentacle_{i}" + segment, (-2, 0, -5 * sign),
                         (13, 0, 10 * sign), (6, 0, 5 * sign), delay=lag + 14 * (i // 3))
    smoke.save()

    salvo = Motion(hero, "salvo", 3450)
    # The first outcry pushes nearby enemies away. The bombardment follows once per second.
    beats = (115, 1000, 2000, 3000)
    salvo.track("body", *[frame(t + off, (angle, 0, 0), (0, y, z), ease=ease)
                          for t in beats for off, angle, y, z, ease in ((-91, 4, .5, -.75, "EASE_IN_OUT"),
                                                                       (0, -9, -1.1, 1.92, "SNAP_OUT"),
                                                                       (219, -3, -.32, .58, "EASE_OUT"))])
    salvo.track("mouth", *[frame(t + off, scale=(1 + (size - 1) * .58, size, 1), ease=ease)
                           for t in beats for off, size, ease in ((-84, .8, "EASE_IN_OUT"),
                                                                (0, 1.54, "SNAP_OUT"), (264, 1.1, "EASE_OUT"))])
    salvo.track("mouth_cover", *[frame(t + off, offset=(0, opening * 3, opening),
                                      scale=(1, 1 - .86 * opening, 1))
                                 for t in beats for off, opening in ((-81, .27), (0, 1), (258, .73))])
    for i in range(9):
        x, z = i % 3 - 1, i // 3 - 1
        for segment, lag, amp in (("", 0, 1), ("_mid", 51, .67), ("_tip", 97, .43)):
            salvo.track(f"tentacle_{i}" + segment,
                        *[frame(t + off + lag + 14 * (z + 1),
                                (angle * (1 - z * .57) * amp, 0, angle * x * amp), ease=ease)
                          for t in beats for off, angle, ease in ((-81, 4, "EASE_IN_OUT"),
                                                               (15, -16, "SNAP_OUT"), (241, -5, "EASE_OUT"))])
    for side, sign in SIDES:
        salvo.track("lid_" + side, *[frame(t + off, (angle, 0, 0))
                                    for t in beats for off, angle in ((-89, 8), (0, 58), (233, 31))])
        salvo.track("teardrop_" + side, *[frame(t + off, (angle, 0, angle * sign), scale=(size,) * 3)
                                          for t in beats for off, angle, size in ((55, -13, 1.43), (280, 2, 1))])
    salvo.save()


def bee():
    hero = "bee"
    for mode, period in zip(MODES, (2200, 1480, 1080)):
        motion = Motion(hero, mode, period, layer=1)
        speed = {"idle": 0, "ready": .5, "move": 1}[mode]
        motion.wave("abdomen", (9 * speed, 0, 0), (4, 1.8, 0), -.1)
        motion.wave("head", (3 * speed, 0, 0), (-2, 3, -2), -.19)
        motion.wave("royal_crest", ZERO, (3, 0, -1.5), -.27)
        motion.wave("stinger_base", (7 * speed, 0, 0), (-6, 1.5, 0), -.26)
        for side, sign in SIDES:
            motion.wave("antenna_" + side, (8 * speed, 0, 0), (5, 6 * sign, 0), sign * .13)
            motion.wave("antenna_hook_" + side, (7 * speed, 0, 0), (11, -4 * sign, 0), sign * .13 - .13)
            motion.wave("pollen_bell_" + side, (12 * speed, 0, 0), (8, 0, 6 * sign), -.3 - sign * .09)
            motion.wave("barb_guard_" + side, (0, sign * 5 * speed, 0), (4, sign * 2, 0), -.27)
            for i in range(3):
                motion.wave(f"leg_{side}_{i}", (14 * speed, 0, -5 * sign), (6, 0, 2 * sign), -.12 * i + sign * .09)
        motion.save()

    attack = Motion(hero, "attack", 690, 235)
    attack.stroke("abdomen", (17, 0, 0), (-14, 0, 0), (-8, 0, 0))
    attack.stroke("head", (12, 0, 0), (-14, 0, 0), (-5, 0, 0))
    attack.stroke("stinger_base", (11, 0, 0), (-9, 0, 0), (-2, 0, 0),
                  drift=((0, 0, -.61), (0, 0, 1.04), (0, 0, .31)))
    for side, sign in SIDES:
        attack.stroke("wing_" + side, (0, -9 * sign, -12 * sign),
                      (0, 12 * sign, 20 * sign), (0, sign * 6, 5 * sign))
        attack.stroke("barb_guard_" + side, (0, 6 * sign, 0), (0, 23 * sign, 0), (0, 8 * sign, 0))
        attack.stroke(f"leg_{side}_2", (-8, 0, -7 * sign), (18, 0, -21 * sign), (9, 0, 0))
    attack.save()

    dust = Motion(hero, "dust", 580, 150)
    dust.stroke("abdomen", (17, 0, 0), (-13, 0, 0), (-7, 0, 0))
    dust.stroke("head", (-7, 0, 0), (14, 0, 0), (5, 0, 0))
    for side, sign in SIDES:
        dust.stroke("wing_" + side, (0, -19 * sign, -23 * sign), (0, 33 * sign, 24 * sign),
                    (0, 9 * sign, 8 * sign))
        dust.stroke("wing_rear_" + side, (0, -11 * sign, -15 * sign), (0, 15 * sign, 19 * sign),
                    (0, 7 * sign, 4 * sign), delay=31)
        dust.stroke(f"leg_{side}_2", (24, 0, -7 * sign), (-34, 0, -26 * sign), (-12, 0, -8 * sign))
        dust.track("pollen_bell_" + side, frame(89, (27, 0, 0)), frame(171, (-39, 0, -17 * sign)),
                   frame(219, (18, 0, -7 * sign)), frame(305, (-13, 0, 3 * sign)), frame(450, (6, 0, 0)))
        dust.stroke("pollen_" + side, ZERO, (-17, 0, 0), (6, 0, 0),
                    stretch=((1.12,) * 3, (.77,) * 3, (.9,) * 3))
    dust.save()

    dart = Motion(hero, "wingbeat", 580, 117)
    dart.track("body", frame(42, (-3, 0, -4), (0, .24, 0)), frame(116, (6, 0, 5), (0, -.31, -.76)),
               frame(280, (5, 0, 1), (0, -.61, -.48)), frame(410, (-3, 0, 0), (0, -.2, .2)))
    dart.stroke("abdomen", (-8, 0, 0), (24, 0, 0), (17, 0, 0))
    for side, sign in SIDES:
        dart.track("wing_" + side, frame(64, (0, 6 * sign, -28 * sign)),
                   frame(121, (0, -21 * sign, 32 * sign), ease="SNAP_OUT"),
                   frame(249, (0, -27 * sign, -5 * sign)), frame(359, (0, 8 * sign, 23 * sign)))
        dart.stroke("antenna_" + side, (-11, 0, 0), (26, 0, -8 * sign), (11, 0, 0), delay=25)
        for i in range(3):
            dart.stroke(f"leg_{side}_{i}", (-5, 0, 0), (32, 0, -6 * sign), (19, 0, 0), delay=i * 18)
    dart.save()

    garden = Motion(hero, "flower", 650, 200)
    garden.stroke("head", (-9, 0, 0), (17, 0, 0), (8, 0, 0))
    garden.stroke("royal_crest", (12, 0, 0), (-18, 0, 0), (4, 0, 0), delay=40)
    garden.stroke("abdomen", (13, 0, 0), (-17, 0, 0), (-9, 0, 0),
                  drift=((0, -.49, 0), (0, .9, 0), (0, .37, 0)))
    for side, sign in SIDES:
        garden.stroke("antenna_" + side, (8, 0, -3 * sign), (-21, 0, 13 * sign), (-11, 0, 7 * sign))
        garden.stroke("pollen_bell_" + side, (-11, 0, 0), (18, 0, -21 * sign), (7, 0, -6 * sign),
                      delay=36, stretch=((.88,) * 3, (1.37,) * 3, (1.1,) * 3))
        for i in range(3):
            garden.stroke(f"leg_{side}_{i}", (8, 0, 7 * sign), (-16, 0, -25 * sign), (-8, 0, -9 * sign),
                          delay=18 * i)
    garden.save()

    # PlayerActions owns the original turn, needle deployment, detachment and cancel window.
    # Only articulate the clasps, legs and crown around the same 250 ms hit frame.
    sting = Motion(hero, "sting", 900, 250)
    sting.track("royal_crest", frame(155, (7, 0, 0)), frame(263, (-16, 0, 0), ease="SNAP_OUT"),
                frame(416, (4, 0, 0)), frame(605, (-2, 0, 0)))
    for side, sign in SIDES:
        sting.track("barb_guard_" + side, frame(179, (4, -6 * sign, 0)),
                    frame(248, (-4, 26 * sign, 0), ease="SNAP_OUT"), frame(395, (0, 21 * sign, 0)),
                    frame(575, (0, 7 * sign, 0)))
        sting.stroke("clasp_" + side, (0, -8 * sign, 0), (0, 18 * sign, 0), (0, 6 * sign, 0))
        sting.stroke("pollen_bell_" + side, (-22, 0, 0), (24, 0, -13 * sign), (8, 0, 0), delay=59)
        for i in range(3):
            sting.stroke(f"leg_{side}_{i}", (11, 0, 5 * sign), (-18, 0, -19 * sign),
                         (-6, 0, -8 * sign), delay=i * 17)
    sting.save()


def verify_coverage():
    catalog = ASSETS.parents[1] / "data/mobarena/mobarena/catalog/default.json"
    professions = json.loads(catalog.read_text(encoding="utf-8"))["professions"]
    for hero, actions in CREATED.items():
        expected = set(MODES)
        if hero != "ender_dragon_grounded":
            expected.update(key for key, skill in professions[hero]["skills"].items() if skill.get("slot", 0) > 0)
            expected.update(("attack_1", "attack_2") if hero == "phantom" else ("attack",))
        if hero == "ender_dragon":
            expected.add("landed_attack")
        if expected != actions:
            raise ValueError(f"Clip/roster mismatch {hero} {sorted(expected ^ actions)}")


if __name__ == "__main__":
    JOINTS = bone_names()
    CREATED = {}
    dragon()
    wither()
    phantom()
    blaze()
    ghast()
    bee()
    verify_coverage()
