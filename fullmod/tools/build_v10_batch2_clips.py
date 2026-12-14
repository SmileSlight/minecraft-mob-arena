"""Batch 2 animation curves, in the same model-pixel and millisecond space as the rig.

The planted leg poses are confined to L4. L3 keeps the locomotion solver in
charge of the stride. A contact marker is an artistic cue, never a damage event.
"""
from __future__ import annotations

import json
from pathlib import Path

from build_v10_batch1_clips import save_clip


CATALOG = Path(__file__).resolve().parents[1] / "src/main/resources/data/mobarena/mobarena/catalog/default.json"
HEROES = json.loads(CATALOG.read_text(encoding="utf-8"))["professions"]
SIDES = (("r", "right", -1), ("l", "left", 1))
ZERO = (0, 0, 0)


def frame(t, rotation=ZERO, easing="EASE_IN_OUT", *, pos=None, scale=None):
    value = {"timeMs": round(t), "rot": list(rotation), "easing": easing}
    if pos is not None:
        value["pos"] = list(pos)
    if scale is not None:
        value["scale"] = list(scale)
    return value


def event(time, kind, detail=""):
    return {"timeMs": round(time), "type": kind, "payload": detail}


def times(hero, action):
    if action.startswith("attack"):
        # The attack controller rescales this cycle once per swing and
        # synchronizes the damage edge to 34% of the authored period.
        return 1000, 340
    presentation = HEROES[hero]["skills"][action]["presentation"]
    profile = presentation["frameProfile"]
    windup = profile.get("windupMs", 50 * profile.get("windupTicks", 0))
    active = profile.get("activeMs", 50 * profile.get("activeTicks", 1))
    cancel = profile.get("cancelableMs", 50 * profile.get("cancelableTicks", 0))
    legacy = 50 * presentation.get("castRecovery", 0) + cancel
    recovery = profile.get("animRecoveryMs", presentation.get("animRecoveryMs", legacy))
    # Instant applications may still show an arm extension after their logical
    # activation. A charged slam, however, is already wound up on release.
    earliest = 85 if profile.get("windupSource") == "charge" else 135
    return max(580, windup + active + recovery), max(earliest, windup)


class Take:
    """Three motion beats with independent contact offsets per articulated joint."""

    def __init__(self, hero, name, layer=3):
        self.hero, self.name, self.layer = hero, name, layer
        self.duration, self.contact = times(hero, name)
        self.tracks = {}
        self.events = []

    def track(self, bone, *keys):
        self.tracks[bone] = [frame(0), *keys, frame(self.duration)]
        return self

    def beat(self, bone, prepare, strike, relax, *, lead=0, hold=0):
        # Power starts in the pelvis and progresses out to the striking hand.
        hit = max(58, self.contact - lead)
        start = max(26, hit - min(135, round(hit * .41)))
        recover = min(self.duration - 55, hit + max(85, hold))
        self.track(bone, frame(start, prepare), frame(hit, strike, "SNAP_OUT"),
                   frame(recover, relax, "EASE_OUT"))
        return self

    def torso(self, wind, hit, finish):
        def split(angles, share):
            return tuple(round(x * share, 2) for x in angles)
        # Distribute the angle across the two joints instead of bending twice.
        for name, share, lead in (("spine", .42, 35), ("chest", .58, 18)):
            self.beat(name, split(wind, share), split(hit, share), split(finish, share), lead=lead)
        self.beat("head", *[(-a[0] * .42, -a[1] * .62, -a[2] * .38) for a in (wind, hit, finish)])
        return self

    def arm(self, side, upper, elbow, wrist=None):
        self.beat("upper_arm_" + side, *upper, lead=12)
        self.beat("forearm_" + side, *[(angle, 0, 0) for angle in elbow])
        if wrist:
            self.beat("hand_" + side, *wrist, hold=130)
        return self

    def paired(self, upper, elbow, wrist=None):
        for side, _, sign in SIDES:
            def mirror(angle):
                return (angle[0], -sign * angle[1], -sign * angle[2])
            self.arm(side, list(map(mirror, upper)), elbow,
                     list(map(mirror, wrist)) if wrist else None)
        return self

    def plant(self, sink=1.75, turn=12, lead="r"):
        t = self.contact
        early = max(22, t * .55 - 30)
        self.track("pelvis",
                   frame(early, (-3, -turn, 0), pos=(0, sink * .68, .42)),
                   frame(t, (5, turn * .72, 0), "SNAP_OUT", pos=(0, sink, -.82)),
                   frame(t + 105, (2, turn * .38, 0), "EASE_OUT", pos=(0, sink * .8, -.65)))
        for side, _, sign in SIDES:
            weight = 1 if side == lead else -1
            self.beat("thigh_" + side, (-16 + weight * 12, 0, -sign * 7),
                      (-17 - weight * 14, 0, -sign * 11), (-10 - weight * 11, 0, -sign * 8), lead=25)
            self.beat("shin_" + side, (23 - weight * 6, 0, 0), (32 + weight * 10, 0, 0),
                      (24 + weight * 7, 0, 0), lead=15)
            self.beat("foot_" + side, (-6, 0, 0), (-14 + weight * 3, 0, 0), (-6, 0, 0))
        return self

    def trail(self, core, rim, width):
        self.events += [
            event(max(0, self.contact - 83), "TRAIL_ON", f"core=#{core};rim=#{rim};width={width}"),
            event(self.contact + 110, "TRAIL_OFF"),
        ]
        return self

    def save(self, socket=None, dust=False):
        if socket:
            self.events.append(event(self.contact, "SOCKET_VFX", "socket=" + socket))
        if dust:
            self.events.append(event(self.contact, "DUST_PUFF"))
        mask = "UPPER_BODY" if self.layer == 3 else "FULL_BODY"
        save_clip(self.hero, self.name, self.duration, self.layer, mask, self.tracks,
                  sorted(self.events, key=lambda e: e["timeMs"]))


def piglin():
    hero = "piglin"
    # A three-point brace: butt against the right shoulder, low left elbow,
    # cheek on the stock. Heavy bolts have more lift and a slower reset.
    for index, name in enumerate(("attack", "bolt", "bargain_bolt", "payout")):
        clip = Take(hero, name)
        recoil = (7, 12, 18, 10)[index]
        clip.torso((8, -10, 3), (-recoil, -13, 1), (2, -6, -1))
        clip.arm("r", [(-58, -12, 8), (-63 - recoil, -10, 10), (-57, -12, 6)],
                 (-31, -24, -27), [(0, 5, 0), (-7, 6, 0), (2, 2, 5)])
        clip.arm("l", [(-62, 32, -8), (-68 - recoil, 29, -7), (-57, 36, -10)],
                 (-26, -18, -35), [(2, 0, -18), (0, 0, -24), (4, 0, -12)])
        for _, side, sign in SIDES:
            clip.beat("ear_" + side, (4, 0, 3 * sign), (-16, 0, 14 * sign), (9, 0, -5 * sign))
        if name == "payout":
            # Each chamber discharges from the held pose, with a little less
            # climb once the hunter has settled into the burst.
            for bone, pitch, yaw, roll in (("upper_arm_r", -65, -11, 9), ("upper_arm_l", -69, 29, -7)):
                clip.track(bone, frame(160, (pitch + 6, yaw, roll)),
                           *[frame(clip.contact + i * 58, (pitch - kick, yaw, roll), "EASE_OUT")
                             for i, kick in enumerate((12, 1, 10, 0, 8, 0, 7, 0))])
            clip.events.extend(event(clip.contact + i * 116, "MUZZLE_FLASH", "socket=WeaponTip")
                               for i in range(1, 4))
        clip.save("WeaponTip")

    clip = Take(hero, "barter")
    clip.torso((2, -6, 0), (8, 15, 3), (-4, 4, -3))
    clip.arm("l", [(-13, 2, -22), (-38, 26, -10), (-74, 16, -28)], (-22, -98, -39),
             [(0, 15, 0), (8, -18, -43), (-17, 24, -67)])
    clip.beat("pendant", (0, 0, -8), (15, 0, 24), (-9, 0, -12))
    clip.save("LeftHandSocket")
    clip = Take(hero, "warrant")
    clip.torso((2, 8, 0), (10, -23, 5), (5, -20, 3))
    clip.arm("l", [(-42, 20, -19), (-96, 15, -9), (-87, 16, -4)], (-72, -4, -9),
             [(8, 0, -9), (-17, 0, -42), (12, 0, -21)])
    clip.arm("r", [(-47, -8, 9), (-32, -18, 16), (-36, -12, 15)], (-22, -38, -29))
    clip.save("LeftHandSocket")
    clip = Take(hero, "bargain_ward")
    clip.torso((6, 10, 0), (-8, 17, 3), (3, 8, 0))
    clip.arm("l", [(-65, 25, -27), (-78, 44, -42), (-72, 38, -38)], (-47, -62, -52),
             [(5, 0, -12), (5, 0, -78), (0, 0, -63)])
    clip.arm("r", [(-35, 5, 11), (-45, -14, 20), (-32, -18, 12)], (-28, -20, -25))
    clip.save("LeftHandSocket")
    clip = Take(hero, "bargain_pearl", 4)
    clip.torso((8, -22, 7), (32, 27, -12), (16, 8, -6)).plant(1.4, 19, "l")
    clip.arm("l", [(-59, -18, -26), (-118, 20, -15), (-93, 43, -31)], (-58, -7, -20))
    clip.arm("r", [(-12, -9, 22), (39, -26, 15), (15, -9, 8)], (-36, -22, -36))
    clip.save("LeftHandSocket")


def brute():
    hero = "piglin_brute"
    for name, direction in (("attack_1", 1), ("attack_2", -1), ("axe", 0)):
        clip = Take(hero, name, 4 if name == "axe" else 3)
        if direction:
            clip.torso((4, -30 * direction, -6), (17, 29 * direction, 8), (10, 37 * direction, 4))
            clip.arm("r", [(-101, 45 * direction, 36), (-74, -39 * direction, 11),
                           (-52, -53 * direction, 4)], (-43, -11, -18),
                     [(8, 0, 25), (-13, 0, -14), (15, 0, -28)])
            clip.arm("l", [(-27, 14, -22), (10, 32, -36), (-6, 12, -19)], (-51, -32, -45))
        else:
            clip.torso((-16, -11, -7), (29, 11, 12), (19, 17, 7)).plant(2.15, 9)
            clip.arm("r", [(-157, 18, 20), (-64, -19, 7), (-35, -24, 6)], (-25, -4, -13),
                     [(24, 5, 17), (-16, 0, -4), (-24, 4, 5)])
            clip.arm("l", [(-123, 36, -12), (-65, 42, -7), (-37, 16, -19)], (-58, -13, -29))
        clip.trail("FFF6B3", "EF6721", 1.08 if direction else 1.39).save(dust=not direction)
    clip = Take(hero, "stamp", 4)
    clip.torso((-7, -11, 6), (21, 15, -6), (13, 7, -2)).plant(2.65, 8, "l")
    clip.track("thigh_l", frame(85, (-73, 0, -13)), frame(150, (-8, 0, -9), "SNAP_OUT"),
               frame(285, (-21, 0, -8)))
    clip.track("shin_l", frame(90, (85, 0, 0)), frame(152, (14, 0, 0), "SNAP_OUT"),
               frame(300, (38, 0, 0)))
    clip.paired([(-25, 14, 45), (14, -9, 63), (5, 0, 36)], (-51, -21, -35)).save(dust=True)
    clip = Take(hero, "stride")
    clip.torso((0, -6, 2), (28, 14, -9), (17, 0, -3))
    clip.arm("r", [(-25, 12, 10), (52, 6, 18), (38, 14, 12)], (-28, -12, -21))
    clip.arm("l", [(-43, 26, -19), (-91, 17, -5), (-63, 8, -13)], (-38, -54, -72)).save(dust=True)
    clip = Take(hero, "fervor", 4)
    clip.torso((22, 0, -4), (-26, 5, 0), (-12, 0, 0)).plant(1.7, 0)
    clip.paired([(-61, -29, 5), (-122, 31, 71), (-90, 35, 77)], (-91, -21, -31))
    clip.beat("head", (16, 0, 0), (-28, 0, 0), (-18, 0, 0), hold=255)
    clip.beat("cape_root", (1, 0, 0), (22, 0, -4), (13, 0, 2)).save("ChestSocket", dust=True)


def golem():
    hero = "iron_golem"
    for side, _, sign in SIDES:
        clip = Take(hero, "attack_1" if side == "r" else "attack_2")
        clip.torso((-3, sign * 23, 4 * sign), (13, -sign * 22, -7 * sign), (8, -sign * 16, 0))
        clip.arm(side, [(-11, sign * 13, -sign * 28), (-87, -sign * 18, -sign * 13),
                        (-103, -sign * 21, -sign * 6)], (-81, -3, -12))
        clip.arm("l" if side == "r" else "r", [(-42, 0, sign * 21), (26, 0, sign * 24),
                                               (11, 0, sign * 18)], (-40, -14, -23))
        clip.save("RightHandSocket" if sign < 0 else "LeftHandSocket")
    clip = Take(hero, "uppercut", 4)
    clip.torso((24, -13, -4), (-16, 17, 8), (-10, 23, 7)).plant(2.1, 14)
    clip.arm("r", [(6, -8, 29), (-114, -13, 12), (-147, -14, 9)], (-24, -17, -24))
    clip.arm("l", [(-65, 22, -11), (20, 7, -39), (-13, 12, -27)], (-37, -25, -21))
    clip.save("RightHandSocket", dust=True)
    clip = Take(hero, "poppy")
    clip.torso((8, 0, 0), (-6, 0, 0), (0, 0, 0))
    clip.paired([(-29, -4, 17), (-63, -29, 12), (-55, -26, 8)], (-47, -42, -38),
                [(0, 0, 0), (13, 0, -60), (5, 0, -57)])
    clip.track("poppy", frame(85, (10, 0, -14), scale=(1.5, 1.5, 1.5)),
               frame(275, (-6, 0, 24), scale=(1.27, 1.27, 1.27))).save("ChestSocket")
    clip = Take(hero, "repair", 4)
    clip.torso((-18, 0, 0), (34, 0, 0), (25, 0, 0)).plant(3.1, 0)
    clip.paired([(-139, 13, 31), (-24, -12, 23), (-21, -8, 19)], (-36, -8, -13))
    clip.save("GroundSocket", dust=True)
    clip = Take(hero, "watch", 4)
    clip.torso((-10, 0, 0), (18, 0, 0), (14, 0, 0)).plant(1.9, 0)
    for side, _, sign in SIDES:
        clip.track("upper_arm_" + side, frame(240, (-61, sign * -34, -sign * 48)),
                   frame(350, (-75, sign * 16, -sign * 11), "SNAP_OUT", scale=(1.23, 1.17, 1.23)),
                   frame(665, (-68, sign * 21, -sign * 8), scale=(1.18, 1.12, 1.18)))
        clip.track("forearm_" + side, frame(224, (-38, 0, 0)), frame(355, (-11, sign * 26, 0), "SNAP_OUT"),
                   frame(695, (-24, sign * 43, 0)))
        clip.beat("hand_" + side, (14, 0, -sign * 31), (-14, 0, sign * 36), (-18, 0, sign * 44), hold=350)
    clip.save("ChestSocket")


def mutant_charge(release):
    # The windup ends on the loaded pose. Only the release clip may emit
    # contact effects. Use its preparation key as the shared handover pose.
    tracks = {}

    def load(bone, *keys):
        strike = release.tracks[bone]
        loaded = strike[1]
        tracks[bone] = [frame(0), *keys, dict(loaded, timeMs=2000)]
        strike[0] = dict(loaded, timeMs=0)

    load("pelvis", frame(218, (5, 0, 0), pos=(0, 2.8, -.25)),
         frame(704, (-4, 0, 0), pos=(0, 1.6, .44)), frame(1520, (-3, 0, 0), pos=(0, 1.95, .38)))
    load("spine", frame(192, (9, 0, 0)), frame(683, (-5, 0, 0)), frame(1440, (-8, 0, 0)))
    load("chest", frame(228, (12, 0, 0)), frame(742, (-11, 0, 0)), frame(1460, (-10, 0, 0)))
    load("head", frame(204, (-11, 0, 0)), frame(690, (12, 0, 0)), frame(1380, (7, 0, 0)))
    for side, _, sign in SIDES:
        delay = 24 if sign > 0 else 0
        load("upper_arm_" + side, frame(180 + delay, (-32, -sign*11, -sign*39)),
             frame(586 + delay, (-119, sign*16, -sign*35)),
             frame(981 + delay, (-141, sign*22, -sign*30)),
             frame(1550 + delay, (-144, sign*19, -sign*28)))
        load("forearm_" + side, frame(285 + delay, (-58, 0, 0)), frame(710 + delay, (-48, 0, 0)),
             frame(1240 + delay, (-37, 0, 0)), frame(1610 + delay, (-39, 0, 0)))
        load("thigh_" + side, frame(174, (-31 - sign*6, 0, -sign*11)),
             frame(658, (-20-sign*9, 0, -sign*8)))
        load("shin_" + side, frame(182, (46, 0, 0)), frame(678, (28, 0, 0)))
        load("foot_" + side, frame(193, (-13, 0, 0)), frame(710, (-9, 0, 0)))
    save_clip(release.hero, "lunge_charge", 2000, release.layer, "FULL_BODY", tracks)


def mutant():
    hero = "mutant_zombie"
    for side, _, sign in SIDES:
        clip = Take(hero, "attack_1" if side == "r" else "attack_2")
        clip.torso((-12, sign * 26, 6 * sign), (24, -sign * 21, -9 * sign), (18, -sign * 33, -6 * sign))
        clip.arm(side, [(-134, -sign * 29, -sign * 35), (-55, sign * 34, -sign * 8),
                        (-29, sign * 45, sign * 8)], (-34, -6, -22),
                 [(-15, 0, 12), (22, 0, -26), (23, 0, -40)])
        clip.arm("r" if side == "l" else "l", [(-43, 0, sign * 39), (21, 0, sign * 35),
                                               (14, 0, sign * 23)], (-47, -19, -29))
        clip.save("RightHandSocket" if side == "r" else "LeftHandSocket")
    # Charged slam starts on release. Commit immediately and let the shoulders
    # settle afterwards, without inserting another charge in the animation.
    clip = Take(hero, "lunge", 4)
    clip.torso((-21, 0, 0), (36, 0, 0), (26, 0, 0)).plant(3.1, 0)
    clip.paired([(-148, -21, 29), (-26, -16, 14), (-23, -12, 27)], (-34, -9, -16))
    mutant_charge(clip)
    clip.save("GroundSocket", dust=True)
    clip = Take(hero, "rend", 4)
    clip.plant(1.4, 17)
    clip.track("spine", frame(140, (19, -8, 1)), frame(285, (-13, -16, 4)),
               frame(387, (12, 14, -8), "SNAP_OUT"), frame(570, (11, 12, -4)))
    clip.track("chest", frame(160, (14, -14, 7)), frame(325, (-24, -13, 5)),
               frame(410, (17, 18, -6), "SNAP_OUT"), frame(590, (12, 9, -4)))
    clip.track("upper_arm_r", frame(150, (-32, 8, 13)), frame(320, (-164, 28, 34)),
               frame(428, (-84, -17, 9), "SNAP_OUT"), frame(583, (-31, -36, 7)))
    clip.track("forearm_r", frame(137, (-21, 0, 0)), frame(303, (-50, 0, 0)),
               frame(428, (-9, 0, 0), "SNAP_OUT"), frame(555, (-16, 0, 0)))
    for i in range(4):
        clip.track(f"mutant_finger_right_{i}", frame(96, (9, 0, -5+i*3)),
                   frame(171, (-28-i*4, 0, 0)), frame(390, (-25-i*3, 0, 0)),
                   frame(421+i*5, (11, 0, -7+i*4), "SNAP_OUT"), frame(572, (5, 0, 0)))
    clip.arm("l", [(-101, 22, -21), (27, 9, -59), (19, 3, -27)], (-32, -27, -34))
    clip.events.append(event(420, "SOCKET_VFX", "socket=RightHandSocket"))
    clip.save()
    clip = Take(hero, "ironhide", 4)
    clip.duration = 2000
    clip.track("pelvis", frame(180, (3, 0, 0), pos=(0, 2.3, 0)),
               frame(1510, (5, 0, 0), pos=(0, 2.5, 0)), frame(1780, (-6, 0, 0)))
    clip.track("chest", frame(195, (21, 0, 0)), frame(612, (14, 0, 0)),
               frame(1040, (22, 0, 0)), frame(1500, (13, 0, 0)), frame(1790, (-16, 0, 0)))
    for side, _, sign in SIDES:
        clip.track("upper_arm_" + side, frame(237, (-62, sign * 27, -sign * 16)),
                   frame(1500, (-69, sign * 29, -sign * 14)), frame(1770, (-42, -sign * 12, -sign * 58)))
        clip.track("forearm_" + side, frame(254, (-74, 0, 0)), frame(1510, (-85, 0, 0)),
                   frame(1785, (-12, 0, 0)))
        clip.track("shin_" + side, frame(175, (40, 0, 0)), frame(1490, (42, 0, 0)))
        clip.track("thigh_" + side, frame(175, (-20, 0, -sign * 11)), frame(1490, (-21, 0, -sign * 12)))
    clip.save()
    clip = Take(hero, "carrion", 4)
    # Each hop gets its own cast cue. Compress, tuck, then extend to the floor.
    clip.track("pelvis", frame(65, (5, 0, 0), pos=(0, 1.7, 0)), frame(167, (-9, 0, 0), pos=(0, -.85, 0)),
               frame(321, (9, 0, 0), "SNAP_OUT", pos=(0, 3.1, -.63)), frame(472, (3, 0, 0), pos=(0, 1.5, 0)))
    clip.track("chest", frame(148, (-17, 0, 0)), frame(322, (26, 0, 0), "SNAP_OUT"), frame(459, (17, 0, 0)))
    for side, _, sign in SIDES:
        clip.track("upper_arm_" + side, frame(143, (-149, 0, -sign * 35)),
                   frame(310, (-29, sign * 14, -sign * 12), "SNAP_OUT"), frame(429, (-17, 0, -sign * 24)))
        clip.track("forearm_" + side, frame(133, (-51, 0, 0)), frame(329, (-8, 0, 0)))
        clip.track("thigh_" + side, frame(166, (-59, 0, -sign * 18)), frame(322, (-22, 0, -sign * 9)))
        clip.track("shin_" + side, frame(180, (81, 0, 0)), frame(327, (46, 0, 0)))
    clip.events.append(event(321, "DUST_PUFF"))
    clip.save()


def warden():
    hero = "warden"
    for side, _, sign in SIDES:
        clip = Take(hero, "attack_1" if side == "r" else "attack_2")
        clip.torso((11, sign * 26, sign * 4), (16, -sign * 24, -sign * 7), (13, -sign * 17, -sign * 3))
        clip.arm(side, [(-62, -sign * 29, -sign * 39), (-80, sign * 21, -sign * 12),
                        (-47, sign * 33, -sign * 7)], (-63, -9, -17))
        clip.arm("l" if side == "r" else "r", [(-31, 0, sign * 32), (24, 0, sign * 24),
                                               (14, 0, sign * 15)], (-40, -12, -18))
        clip.save("RightHandSocket" if side == "r" else "LeftHandSocket")
    clip = Take(hero, "tap", 4)
    clip.torso((-11, 2, -5), (27, -11, 6), (22, -3, 5)).plant(2.7, 7)
    clip.arm("r", [(-125, -9, 38), (-21, -14, 15), (-29, -13, 18)], (-35, -8, -14))
    clip.arm("l", [(-42, -18, -52), (15, 12, -53), (-11, 6, -32)], (-15, -14, -18))
    clip.save("GroundSocket", dust=True)
    clip = Take(hero, "listen")
    clip.torso((5, 11, 4), (10, -13, -7), (6, -4, -2))
    clip.track("head", frame(138, (14, 22, 15)), frame(245, (24, -22, -13)),
               frame(355, (17, -29, -11)), frame(520, (11, -3, 4)))
    clip.paired([(-17, 8, 14), (-44, 8, 51), (-27, 6, 35)], (-22, -32, -21))
    for _, side, sign in SIDES:
        clip.track("feeler_" + side + "_1",
                   *[frame(120 + i * 58, (sign * a, 0, sign * b))
                     for i, (a, b) in enumerate(((3, 3), (-4, -4), (5, 3), (-5, 0), (3, 3), (-2, -1)))])
    clip.save("HeadSocket")
    clip = Take(hero, "pursue", 4)
    clip.torso((16, -9, 0), (-16, 9, 3), (-12, 5, 1)).plant(1.7, 8, "l")
    clip.paired([(-90, 0, 38), (-61, -24, 13), (-35, -23, 12)], (-8, -67, -90))
    clip.track("insignia", frame(160, (0, 0, 18), scale=(1.16, 1.16, 1.16)),
               frame(250, (0, 0, 43), scale=(.81, .81, .81)), frame(365, (0, 0, 16)))
    clip.save("ChestSocket")
    clip = Take(hero, "sonic", 4)
    clip.track("pelvis", frame(365, (2, 0, 0), pos=(0, 1.5, 0)), frame(1380, (1, 0, 0), pos=(0, 2, 0)),
               frame(1500, (-8, 0, 0), "SNAP_OUT", pos=(0, .8, .8)), frame(1850, (3, 0, 0)))
    clip.track("chest", frame(462, (9, 0, 0)), frame(1376, (-12, 0, 0)),
               frame(1500, (-22, 0, 0), "SNAP_OUT"), frame(1778, (14, 0, 0)))
    clip.track("head", frame(460, (29, 0, 0)), frame(1376, (10, 0, 0)),
               frame(1490, (-21, 0, 0), "SNAP_OUT"), frame(1790, (9, 0, 0)))
    clip.track("insignia", frame(453, (0, 0, 12), scale=(1.13, 1.13, 1.13)),
               frame(1400, (0, 0, 117), scale=(1.37, 1.37, 1.37)),
               frame(1500, (0, 0, 135), "SNAP_OUT", scale=(1.61, 1.61, 1.61)),
               frame(1680, (0, 0, 85), scale=(.88, .88, .88)))
    for i in range(6):
        clip.track(f"resonator_{i}", frame(448+i*33, (-15, 0, -9)),
                   frame(1300+i*18, (-11, 0, -17), scale=(1, 1.2, 1)),
                   frame(1500, (13, 0, 8), "SNAP_OUT", scale=(1, 1.07, 1)),
                   frame(1690, (4, 0, 2)))
    for side, long_side, sign in SIDES:
        clip.track("upper_arm_" + side, frame(450, (-48, sign * 24, -sign * 10)),
                   frame(1370, (9, 0, -sign * 49)), frame(1500, (44, 0, -sign * 78), "SNAP_OUT"),
                   frame(1770, (19, 0, -sign * 29)))
        clip.track("forearm_" + side, frame(590, (-78, 0, 0)), frame(1450, (-17, 0, 0)),
                   frame(1570, (-6, 0, 0)))
        clip.track("thigh_" + side, frame(330, (-15, 0, -sign * 8)), frame(1520, (-22, 0, -sign * 13)))
        clip.track("shin_" + side, frame(340, (35, 0, 0)), frame(1540, (40, 0, 0)))
        for i in range(4):
            for suffix in ("", "_inner"):
                bone = f"rib_{long_side}_{i}{suffix}"
                clip.track(bone, frame(480 + 73 * i, pos=(sign * .12, 0, 0)),
                           frame(1340 + 33 * i, pos=(sign * .63, 0, -.45)),
                           frame(1510, easing="SNAP_OUT", pos=(sign * .82, 0, -.55)),
                           frame(1780, pos=(sign * .18, 0, 0)))
    clip.save("ChestSocket")


def ravager():
    hero = "ravager"
    for name, yaw in (("attack_1", -19), ("attack_2", 19), ("uppercut", 0)):
        clip = Take(hero, name, 4)
        clip.beat("neck", (15, yaw, 0), (-17, -yaw * .65, 2), (-11, -yaw * .7, 2), lead=23)
        lift = -32 if not yaw else -18
        clip.beat("head", (13, yaw * .4, yaw * .25), (lift, -yaw * .5, -yaw * .3),
                  (lift * .7, -yaw * .6, -yaw * .15))
        clip.beat("jaw", (1, 0, 0), (23, 0, 0), (8, 0, 0))
        clip.beat("nose_ring", (-18, 0, 0), (26, 0, 0), (-14, 0, 0), hold=132)
        if not yaw:
            clip.track("body", frame(148, (6, 0, 0), pos=(0, 1.18, .55)),
                       frame(250, (-7, 0, 0), "SNAP_OUT", pos=(0, -.75, -.38)),
                       frame(372, (3, 0, 0), pos=(0, .56, 0)))
            for _, side, sign in SIDES:
                clip.beat(side + "_front_leg", (-11, 0, -sign * 4), (26, 0, -sign * 8), (11, 0, -sign * 3))
        clip.save(dust=not yaw)
    clip = Take(hero, "poppy", 4)
    clip.beat("neck", (12, 0, 0), (-19, 0, 0), (-12, 0, 0), lead=28)
    clip.beat("head", (8, 8, 4), (-20, 0, 0), (-16, -9, -4))
    clip.track("jaw", frame(162, (8, 0, 0)), frame(246, (40, 0, 0), "SNAP_OUT"),
               frame(351, (31, 0, 0)), frame(420, (37, 0, 0)))
    clip.beat("nose_ring", (5, 0, 0), (31, 0, 0), (-14, 0, 0))
    clip.beat("tail_0", (-9, 17, 0), (-41, -13, 0), (-19, -21, 0)).save(dust=True)
    for name, charge in (("repair", 13), ("watch", 19)):
        clip = Take(hero, name, 4)
        # Leave leg rotations free so the four-foot stride follows travel.
        end = clip.duration - 275
        clip.track("neck", frame(86, (-8, 0, 0)), frame(153, (charge, 0, 0), "SNAP_OUT"),
                   frame(end, (charge - 2, 0, 0)), frame(end + 103, (-9, 0, 0)))
        clip.track("head", frame(112, (-14, 0, 0)), frame(160, (12, 0, 0), "SNAP_OUT"),
                   frame(end, (8, 0, 0)), frame(end + 98, (-16, 0, 0)))
        clip.track("body", frame(144, (2, 0, 0), pos=(0, .82, 0)),
                   frame(end, (2, 0, 0), pos=(0, .54, 0)), frame(end + 138, (0, 0, 0), pos=(0, 1.2, 0)))
        clip.track("jaw", frame(150, (9, 0, 0)), frame(end, (18, 0, 0)))
        for _, side, sign in SIDES:
            clip.track("banner_" + side, frame(155, (16, sign * 5, 0)),
                       frame(end, (28, sign * 6, 0)), frame(end + 156, (-12, 0, 0)))
        clip.track("tail_0", frame(176, (-41, 0, 0)), frame(end, (-52, 13, 0)))
        clip.save(dust=True)


def movement():
    # Small offsets on top of L1. Each pair encodes the relaxed and alert
    # poses; the moving variant follows the actual stride in the renderer.
    poses = {
        "piglin": {"ear_left": ((5, 0, -4), (-8, 0, 6)), "ear_right": ((0, 0, 4), (-6, 0, -6)),
                   "trade_purse": ((-3, 0, -3), (-11, 2, 5)),
                   "pendant": ((0, 0, 4), (7, 0, -6)), "head": ((2, 4, -1), (0, -4, -3))},
        "piglin_brute": {"cape_root": ((3, 0, 0), (9, 0, 0)), "chest": ((0, -3, 1), (4, -6, 2)),
                         "hand_r": ((4, 0, 2), (-7, 0, -7)), "head": ((1, 4, 0), (4, 6, -3))},
        "iron_golem": {"poppy": ((3, 0, 5), (-5, 0, -5)), "head": ((1, -2, 0), (5, 3, 0)),
                       "forearm_l": ((-2, 0, 2), (-7, 0, 4)), "forearm_r": ((-2, 0, -2), (-9, 0, -3))},
        "mutant_zombie": {"spine": ((3, 0, 0), (6, 0, 0)), "head": ((-1, 4, 4), (-4, -2, -3)),
                          "upper_arm_r": ((2, 0, 3), (-6, -3, 6)), "upper_arm_l": ((-2, 0, -3), (-3, 2, -5))},
        "warden": {"insignia": ((0, 0, 5), (0, 0, 16)), "head": ((3, 6, 5), (8, -4, -6)),
                   "horn_base_left": ((0, 1, 2), (-4, 0, -3)), "horn_base_right": ((2, 0, -2), (-3, 0, 3))},
        "ravager": {"jaw": ((2, 0, 0), (7, 0, 0)), "tail_0": ((-4, 6, 0), (-15, -9, 0)),
                    "neck": ((1, 2, 0), (5, -3, 0)), "nose_ring": ((4, 0, 2), (-6, 0, -3))},
    }
    for hero, traits in poses.items():
        for state, duration in (("idle", 2630), ("ready", 1640), ("move", 740)):
            tracks = {}
            for index, (bone, (relaxed, alert)) in enumerate(traits.items()):
                base = relaxed if state == "idle" else alert
                lean = .65 if state == "move" else 1
                first = tuple(round(v * lean, 2) for v in base)
                second = tuple(round(v * (-.66 if state == "move" else .2), 2) for v in base)
                tracks[bone] = [frame(0, first), frame(duration * (.41 + .045 * index), second),
                                frame(duration, first)]
            save_clip(hero, state, duration, 1, "FULL_BODY", tracks, loop=True)


if __name__ == "__main__":
    piglin()
    brute()
    golem()
    mutant()
    warden()
    ravager()
    movement()
