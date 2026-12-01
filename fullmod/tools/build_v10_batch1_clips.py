#!/usr/bin/env python3
"""
Generates v10 multi-joint millisecond skeletal AnimationClips (L3 / L4) for all 6 Batch-1 heroes:
  01. skeleton         (attack, shaft, shove, skeleton_counter_v9, draw, palisade)
  02. zombie           (attack_1, attack_2, lunge, rend, ironhide, carrion)
  03. drowned          (attack_1, attack_2, tines, riptide, shore, surge)
  04. zombified_piglin (attack_1, attack_2, sword, rally, drag, warrant)
  05. enderman         (attack_1, attack_2, ambush, frenzy_step, borrow, hurl, afterimage, return_image, court)
  06. pillager         (attack, attack_finale, powder_bolt, smokescreen, quick_slide, curtain_salvo)
"""
from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ANIM_DIR = ROOT / "src/main/resources/assets/mobarena/animations"


def kf(t: int, rot: tuple[float, float, float] = (0, 0, 0),
       pos: tuple[float, float, float] | None = None, easing: str = "EASE_OUT") -> dict:
    node: dict = {"timeMs": int(t)}
    if pos is not None:
        node["pos"] = [round(pos[0], 2), round(pos[1], 2), round(pos[2], 2)]
    node["rot"] = [round(rot[0], 2), round(rot[1], 2), round(rot[2], 2)]
    node["easing"] = easing
    return node


def rest_bookends(dur: int, track: list[dict], with_pos: bool = False) -> list[dict]:
    zero = kf(0, (0, 0, 0), (0, 0, 0) if with_pos else None, "LINEAR")
    end = kf(dur, (0, 0, 0), (0, 0, 0) if with_pos else None, "EASE_OUT")
    return [zero] + track + [end]


def save_clip(hero: str, name: str, dur: int, layer: int, mask: str,
              bones: dict[str, list[dict]], notifies: list[dict] | None = None, loop: bool = False) -> None:
    clip = {
        "id": f"{hero}/{name}",
        "durationMs": int(dur),
        "layer": int(layer),
        "mask": mask,
        "loop": bool(loop),
        "notifies": notifies or [],
        "bones": bones,
    }
    out_path = ANIM_DIR / hero / f"{name}.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(clip, indent=2) + "\n", encoding="utf-8")


def build_skeleton() -> None:
    h = "skeleton"
    # L3 Basic Attack: Varus/Ashe left-hand bow brace + right-hand quiver draw & crisp release recoil
    save_clip(h, "attack", 560, 3, "UPPER_BODY", {
        "spine": rest_bookends(560, [kf(175, (3, -12, 0), easing="EASE_IN"), kf(255, (-4, -15, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(560, [kf(182, (2, -18, 0), easing="EASE_IN"), kf(262, (-5, -22, 0), easing="SNAP_OUT")]),
        "head": rest_bookends(560, [kf(182, (0, 24, 0), easing="EASE_IN"), kf(262, (-3, 28, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(560, [kf(175, (-88, 22, -6), easing="EASE_OUT"), kf(265, (-93, 24, -8), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(560, [kf(175, (-10, 6, 0), easing="EASE_OUT"), kf(265, (-6, 6, 0), easing="SNAP_OUT")]),
        "hand_l": rest_bookends(560, [kf(175, (0, 0, -10), easing="EASE_OUT"), kf(265, (-4, 0, -12), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(560, [
            kf(85, (-112, -26, 20), easing="EASE_IN"),
            kf(190, (-86, -34, 16), easing="EASE_OUT"),
            kf(265, (-70, -48, 28), easing="SNAP_OUT"),
        ]),
        "forearm_r": rest_bookends(560, [
            kf(85, (-72, 0, 0), easing="EASE_IN"),
            kf(190, (-108, -12, 0), easing="EASE_OUT"),
            kf(265, (-46, -18, 0), easing="SNAP_OUT"),
        ]),
    }, notifies=[
        {"timeMs": 195, "type": "MUZZLE_FLASH", "payload": "socket=LeftHandSocket"},
        {"timeMs": 202, "type": "SOCKET_VFX", "payload": "socket=RightHandSocket"},
    ])

    # Q (shaft): Right hand whips out curved bone boomerang from jaw release position!
    save_clip(h, "shaft", 620, 3, "UPPER_BODY", {
        "spine": rest_bookends(620, [kf(180, (4, -24, 0), easing="EASE_IN"), kf(310, (8, 28, 4), easing="SNAP_OUT")]),
        "chest": rest_bookends(620, [kf(195, (4, -30, 0), easing="EASE_IN"), kf(325, (10, 34, 5), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(620, [kf(200, (-56, 30, -24)), kf(340, (-34, -18, -32), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(620, [kf(200, (-42, 0, 0)), kf(340, (-52, 0, 0))]),
        "upper_arm_r": rest_bookends(620, [
            kf(190, (-84, 52, 24), easing="EASE_IN"),
            kf(315, (-88, -68, -14), easing="SNAP_OUT"),
            kf(430, (-72, -78, -8), easing="OVERSHOOT"),
        ]),
        "forearm_r": rest_bookends(620, [
            kf(190, (-86, 0, 0), easing="EASE_IN"),
            kf(315, (-12, 0, 0), easing="SNAP_OUT"),
        ]),
    }, notifies=[
        {"timeMs": 265, "type": "SOCKET_VFX", "payload": "socket=RightHandSocket"},
        {"timeMs": 280, "type": "SOUND_CUE", "payload": "sound=whoosh"},
    ])

    # W (shove): Cross-brace bone bow horizontally in front of chest to summon 6-ribbed soul shield!
    save_clip(h, "shove", 640, 3, "UPPER_BODY", {
        "spine": rest_bookends(640, [kf(120, (-6, 0, 0), easing="SNAP_OUT"), kf(440, (-4, 0, 0))]),
        "chest": rest_bookends(640, [kf(130, (-8, -8, 0), easing="SNAP_OUT"), kf(440, (-6, -6, 0))]),
        "upper_arm_l": rest_bookends(640, [kf(125, (-95, 36, -42), easing="SNAP_OUT"), kf(450, (-92, 34, -38))]),
        "forearm_l": rest_bookends(640, [kf(125, (-28, 0, 0), easing="SNAP_OUT"), kf(450, (-26, 0, 0))]),
        "hand_l": rest_bookends(640, [kf(125, (0, 0, -68), easing="SNAP_OUT"), kf(450, (0, 0, -65))]),
        "upper_arm_r": rest_bookends(640, [kf(135, (-88, -36, 22), easing="SNAP_OUT"), kf(450, (-85, -34, 18))]),
        "forearm_r": rest_bookends(640, [kf(135, (-54, 0, 0), easing="SNAP_OUT"), kf(450, (-52, 0, 0))]),
    }, notifies=[{"timeMs": 120, "type": "MUZZLE_FLASH", "payload": "socket=LeftHandSocket"}])

    # W Counter (skeleton_counter_v9): Instant snap counter-arrow shot!
    save_clip(h, "skeleton_counter_v9", 480, 3, "UPPER_BODY", {
        "chest": rest_bookends(480, [kf(90, (-4, -22, 0), easing="SNAP_OUT"), kf(220, (-8, -26, 0))]),
        "upper_arm_l": rest_bookends(480, [kf(90, (-94, 24, -8), easing="SNAP_OUT"), kf(260, (-90, 22, -6))]),
        "upper_arm_r": rest_bookends(480, [kf(85, (-88, -36, 16), easing="EASE_IN"), kf(165, (-68, -52, 32), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(480, [kf(85, (-110, 0, 0), easing="EASE_IN"), kf(165, (-38, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[{"timeMs": 115, "type": "MUZZLE_FLASH", "payload": "socket=LeftHandSocket"}])

    # E (draw): Rapid-fire soul-flame ignition on bow & quiver
    save_clip(h, "draw", 520, 3, "UPPER_BODY", {
        "chest": rest_bookends(520, [kf(150, (-10, -14, 0), easing="SNAP_OUT"), kf(320, (-4, -18, 0))]),
        "upper_arm_l": rest_bookends(520, [kf(160, (-108, 18, -14), easing="SNAP_OUT"), kf(340, (-90, 22, -8))]),
        "forearm_l": rest_bookends(520, [kf(160, (-18, 0, 0)), kf(340, (-12, 0, 0))]),
        "upper_arm_r": rest_bookends(520, [kf(150, (-128, -28, 22), easing="SNAP_OUT"), kf(330, (-84, -34, 16))]),
        "forearm_r": rest_bookends(520, [kf(150, (-88, 0, 0)), kf(330, (-98, 0, 0))]),
    }, notifies=[{"timeMs": 155, "type": "SOCKET_VFX", "payload": "socket=BackSocket"}])

    # R (palisade): Deep ranger stomp & downward ground-command slam erupting bone prison!
    save_clip(h, "palisade", 880, 4, "FULL_BODY", {
        "pelvis": rest_bookends(880, [
            kf(280, (-8, -18, 0), (0, 1.8, 0.6), "EASE_IN"),
            kf(560, (14, 20, 0), (0, 3.2, -1.2), "SNAP_OUT"),
        ], True),
        "spine": rest_bookends(880, [kf(295, (-12, -16, 0), easing="EASE_IN"), kf(575, (22, 18, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(880, [kf(310, (-14, -20, 0), easing="EASE_IN"), kf(590, (20, 24, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(880, [kf(300, (-62, 28, -26)), kf(580, (-35, -18, -34), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(880, [
            kf(310, (-148, 18, 22), easing="EASE_IN"),
            kf(585, (-46, -24, 14), easing="SNAP_OUT"),
        ]),
        "forearm_r": rest_bookends(880, [kf(310, (-34, 0, 0)), kf(585, (-14, 0, 0), easing="SNAP_OUT")]),
        "thigh_r": rest_bookends(880, [kf(280, (18, 0, 8)), kf(560, (-38, 0, 10), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(880, [kf(280, (32, 0, 0)), kf(560, (48, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(880, [kf(280, (-28, 0, -8)), kf(560, (24, 0, -10), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(880, [kf(280, (38, 0, 0)), kf(560, (28, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 570, "type": "DUST_PUFF", "payload": ""},
        {"timeMs": 580, "type": "SOCKET_VFX", "payload": "socket=RightHandSocket"},
    ])


def build_zombie() -> None:
    h = "zombie"
    # Slow heavy predator claw rakes (0.625 AS -> weighty windup + ferocious diagonal tear + follow-through)
    save_clip(h, "attack_1", 920, 4, "FULL_BODY", {
        "pelvis": rest_bookends(920, [
            kf(280, (6, -26, -4), (0, 2.0, 0.8), "EASE_IN"),
            kf(460, (16, 28, 5), (0, 2.8, -1.6), "SNAP_OUT"),
            kf(630, (12, 32, 4), (0, 2.2, -1.3), "OVERSHOOT"),
        ], True),
        "spine": rest_bookends(920, [kf(295, (-8, -28, -5), easing="EASE_IN"), kf(475, (22, 30, 6), easing="SNAP_OUT")]),
        "chest": rest_bookends(920, [kf(310, (-10, -32, -6), easing="EASE_IN"), kf(490, (18, 36, 6), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(920, [
            kf(310, (-132, 42, 36), easing="EASE_IN"),
            kf(485, (-42, -56, -22), easing="SNAP_OUT"),
            kf(640, (-34, -64, -18), easing="OVERSHOOT"),
        ]),
        "forearm_r": rest_bookends(920, [kf(310, (-64, 0, 0), easing="EASE_IN"), kf(485, (-22, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(920, [kf(300, (-42, 24, -34)), kf(485, (28, -22, -38), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(920, [kf(300, (-58, 0, 0)), kf(485, (-46, 0, 0))]),
        "thigh_r": rest_bookends(920, [kf(280, (20, 0, 10)), kf(460, (-34, 0, 12), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(920, [kf(280, (28, 0, 0)), kf(460, (44, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(920, [kf(280, (-22, 0, -10)), kf(460, (26, 0, -12), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(920, [kf(280, (36, 0, 0)), kf(460, (26, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 320, "type": "TRAIL_ON", "payload": "core=#8CFF4A;rim=#B81822;width=0.95"},
        {"timeMs": 360, "type": "SOUND_CUE", "payload": "sound=whoosh"},
        {"timeMs": 555, "type": "TRAIL_OFF", "payload": ""},
    ])

    save_clip(h, "attack_2", 920, 4, "FULL_BODY", {
        "pelvis": rest_bookends(920, [
            kf(280, (6, 26, 4), (0, 2.0, 0.8), "EASE_IN"),
            kf(460, (16, -28, -5), (0, 2.8, -1.6), "SNAP_OUT"),
            kf(630, (12, -32, -4), (0, 2.2, -1.3), "OVERSHOOT"),
        ], True),
        "spine": rest_bookends(920, [kf(295, (-8, 28, 5), easing="EASE_IN"), kf(475, (22, -30, -6), easing="SNAP_OUT")]),
        "chest": rest_bookends(920, [kf(310, (-10, 32, 6), easing="EASE_IN"), kf(490, (18, -36, -6), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(920, [
            kf(310, (-132, -42, -36), easing="EASE_IN"),
            kf(485, (-42, 56, 22), easing="SNAP_OUT"),
            kf(640, (-34, 64, 18), easing="OVERSHOOT"),
        ]),
        "forearm_l": rest_bookends(920, [kf(310, (-64, 0, 0), easing="EASE_IN"), kf(485, (-22, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(920, [kf(300, (-42, -24, 34)), kf(485, (28, 22, 38), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(920, [kf(300, (-58, 0, 0)), kf(485, (-46, 0, 0))]),
        "thigh_l": rest_bookends(920, [kf(280, (20, 0, -10)), kf(460, (-34, 0, -12), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(920, [kf(280, (28, 0, 0)), kf(460, (44, 0, 0), easing="SNAP_OUT")]),
        "thigh_r": rest_bookends(920, [kf(280, (-22, 0, 10)), kf(460, (26, 0, 12), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(920, [kf(280, (36, 0, 0)), kf(460, (26, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 360, "type": "SOUND_CUE", "payload": "sound=whoosh"},
        {"timeMs": 470, "type": "SOCKET_VFX", "payload": "socket=LeftHandSocket"},
    ])

    # Q (lunge): Wide predator windup -> ferocious X-claw cross-rip!
    save_clip(h, "lunge", 680, 4, "FULL_BODY", {
        "pelvis": rest_bookends(680, [kf(170, (-8, 0, 0), (0, 2.2, 0.8), "EASE_IN"), kf(340, (20, 0, 0), (0, 3.2, -2.0), "SNAP_OUT")], True),
        "spine": rest_bookends(680, [kf(185, (-14, 0, 0), easing="EASE_IN"), kf(355, (28, 0, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(680, [kf(195, (-16, 0, 0), easing="EASE_IN"), kf(365, (24, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(680, [kf(190, (-118, 48, 44), easing="EASE_IN"), kf(360, (-58, -48, -18), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(680, [kf(190, (-54, 0, 0)), kf(360, (-28, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(680, [kf(190, (-118, -48, -44), easing="EASE_IN"), kf(360, (-58, 48, 18), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(680, [kf(190, (-54, 0, 0)), kf(360, (-28, 0, 0), easing="SNAP_OUT")]),
        "thigh_r": rest_bookends(680, [kf(170, (-18, 0, 12)), kf(340, (-42, 0, 14), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(680, [kf(170, (34, 0, 0)), kf(340, (54, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(680, [kf(170, (16, 0, -12)), kf(340, (30, 0, -14), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(680, [kf(170, (28, 0, 0)), kf(340, (28, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 205, "type": "TRAIL_ON", "payload": "core=#8CFF4A;rim=#D92B38;width=1.05"},
        {"timeMs": 420, "type": "TRAIL_OFF", "payload": ""},
        {"timeMs": 345, "type": "DUST_PUFF", "payload": ""},
    ])

    # W (rend): Slash wrist blood sacrifice -> violent palm slam to erupt giant grave claw!
    save_clip(h, "rend", 720, 3, "UPPER_BODY", {
        "spine": rest_bookends(720, [kf(160, (8, 12, 0)), kf(310, (-14, -16, 0), easing="EASE_IN"), kf(450, (28, 14, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(720, [kf(170, (10, 16, 0)), kf(325, (-16, -22, 0), easing="EASE_IN"), kf(465, (26, 20, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(720, [
            kf(160, (-74, -26, 12)),
            kf(320, (-142, 18, 24), easing="EASE_IN"),
            kf(460, (-42, -16, 10), easing="SNAP_OUT"),
        ]),
        "forearm_r": rest_bookends(720, [kf(160, (-68, 0, 0)), kf(320, (-42, 0, 0)), kf(460, (-18, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(720, [kf(160, (-82, 42, -16), easing="SNAP_OUT"), kf(460, (-28, -18, -32))]),
        "forearm_l": rest_bookends(720, [kf(160, (-78, 0, 0), easing="SNAP_OUT"), kf(460, (-48, 0, 0))]),
    }, notifies=[{"timeMs": 455, "type": "SOCKET_VFX", "payload": "socket=RightHandSocket"}])

    # E (ironhide): Chest-pounding undead iron-bone armor roar!
    save_clip(h, "ironhide", 560, 3, "UPPER_BODY", {
        "spine": rest_bookends(560, [kf(150, (10, 0, 0), easing="SNAP_OUT"), kf(310, (-14, 0, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(560, [kf(155, (12, 0, 0), easing="SNAP_OUT"), kf(320, (-18, 0, 0), easing="SNAP_OUT")]),
        "head": rest_bookends(560, [kf(155, (14, 0, 0)), kf(320, (-24, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(560, [kf(155, (-78, -48, 18), easing="SNAP_OUT"), kf(325, (-38, 32, 48), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(560, [kf(155, (-95, 0, 0), easing="SNAP_OUT"), kf(325, (-42, 0, 0))]),
        "upper_arm_l": rest_bookends(560, [kf(155, (-78, 48, -18), easing="SNAP_OUT"), kf(325, (-38, -32, -48), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(560, [kf(155, (-95, 0, 0), easing="SNAP_OUT"), kf(325, (-42, 0, 0))]),
    })

    # R (carrion): Deep ground-hugging 1.0s roar charge -> double-claw earth-heaving horde wave!
    save_clip(h, "carrion", 1320, 4, "FULL_BODY", {
        "pelvis": rest_bookends(1320, [
            kf(320, (18, 0, 0), (0, 5.2, 1.2), "EASE_OUT"),
            kf(920, (22, 0, 0), (0, 5.8, 1.5), "EASE_IN"),
            kf(1060, (-10, 0, 0), (0, 1.8, -1.8), "SNAP_OUT"),
        ], True),
        "spine": rest_bookends(1320, [kf(340, (28, 0, 0)), kf(930, (32, 0, 0), easing="EASE_IN"), kf(1075, (-16, 0, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(1320, [kf(360, (22, 0, 0)), kf(940, (26, 0, 0), easing="EASE_IN"), kf(1090, (-18, 0, 0), easing="SNAP_OUT")]),
        "head": rest_bookends(1320, [kf(360, (-28, 0, 0)), kf(940, (-34, 0, 0)), kf(1090, (-12, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(1320, [kf(360, (-52, -16, 28)), kf(940, (-48, -12, 32), easing="EASE_IN"), kf(1085, (-118, 18, 36), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(1320, [kf(360, (-36, 0, 0)), kf(940, (-42, 0, 0)), kf(1085, (-24, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(1320, [kf(360, (-52, 16, -28)), kf(940, (-48, 12, -32), easing="EASE_IN"), kf(1085, (-118, -18, -36), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(1320, [kf(360, (-36, 0, 0)), kf(940, (-42, 0, 0)), kf(1085, (-24, 0, 0), easing="SNAP_OUT")]),
        "thigh_r": rest_bookends(1320, [kf(320, (-56, 0, 18)), kf(920, (-60, 0, 20)), kf(1060, (-22, 0, 12), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(1320, [kf(320, (74, 0, 0)), kf(920, (78, 0, 0)), kf(1060, (32, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(1320, [kf(320, (-48, 0, -18)), kf(920, (-52, 0, -20)), kf(1060, (18, 0, -12), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(1320, [kf(320, (68, 0, 0)), kf(920, (72, 0, 0)), kf(1060, (28, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 980, "type": "DUST_PUFF", "payload": ""},
        {"timeMs": 1060, "type": "SOUND_CUE", "payload": "sound=whoosh"},
    ])


def build_drowned() -> None:
    h = "drowned"
    # Long-reach Pantheon trident thrust & sweeping wave slash
    save_clip(h, "attack_1", 680, 4, "FULL_BODY", {
        "pelvis": rest_bookends(680, [kf(190, (4, -28, 0), (0, 1.8, 1.0), "EASE_IN"), kf(330, (12, 30, 0), (0, 2.6, -2.2), "SNAP_OUT")], True),
        "spine": rest_bookends(680, [kf(205, (6, -26, 0), easing="EASE_IN"), kf(345, (14, 28, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(680, [kf(215, (6, -30, 0), easing="EASE_IN"), kf(355, (12, 34, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(680, [kf(210, (28, 16, 24), easing="EASE_IN"), kf(350, (-88, -14, 8), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(680, [kf(210, (-62, 0, 0), easing="EASE_IN"), kf(350, (-8, 0, 0), easing="SNAP_OUT")]),
        "hand_r": rest_bookends(680, [kf(210, (-22, 0, 0)), kf(350, (-72, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(680, [kf(210, (-64, 22, -24)), kf(350, (32, -26, -34), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(680, [kf(210, (-48, 0, 0)), kf(350, (-38, 0, 0))]),
        "thigh_r": rest_bookends(680, [kf(190, (22, 0, 8)), kf(330, (-40, 0, 10), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(680, [kf(190, (28, 0, 0)), kf(330, (52, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(680, [kf(190, (-26, 0, -8)), kf(330, (32, 0, -10), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(680, [kf(190, (38, 0, 0)), kf(330, (24, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 225, "type": "TRAIL_ON", "payload": "core=#E6FFFF;rim=#1CE8FF;width=1.05"},
        {"timeMs": 265, "type": "SOUND_CUE", "payload": "sound=whoosh"},
        {"timeMs": 430, "type": "TRAIL_OFF", "payload": ""},
    ])

    save_clip(h, "attack_2", 680, 4, "FULL_BODY", {
        "pelvis": rest_bookends(680, [kf(190, (6, 26, 0), (0, 1.8, 0.6), "EASE_IN"), kf(340, (12, -30, 0), (0, 2.4, -1.5), "SNAP_OUT")], True),
        "spine": rest_bookends(680, [kf(205, (6, 28, 0), easing="EASE_IN"), kf(355, (14, -32, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(680, [kf(215, (8, 32, 0), easing="EASE_IN"), kf(365, (14, -36, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(680, [kf(210, (-78, -52, 22), easing="EASE_IN"), kf(360, (-74, 58, 18), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(680, [kf(210, (-42, 0, 0)), kf(360, (-18, 0, 0), easing="SNAP_OUT")]),
        "hand_r": rest_bookends(680, [kf(210, (-48, 0, 32)), kf(360, (-56, 0, -34), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(680, [kf(210, (-48, -18, -28)), kf(360, (24, 24, -32))]),
        "thigh_r": rest_bookends(680, [kf(190, (-22, 0, 8)), kf(340, (24, 0, 10), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(680, [kf(190, (34, 0, 0)), kf(340, (26, 0, 0))]),
        "thigh_l": rest_bookends(680, [kf(190, (20, 0, -8)), kf(340, (-34, 0, -10), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(680, [kf(190, (26, 0, 0)), kf(340, (46, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 220, "type": "TRAIL_ON", "payload": "core=#E6FFFF;rim=#1CE8FF;width=1.12"},
        {"timeMs": 265, "type": "SOUND_CUE", "payload": "sound=whoosh"},
        {"timeMs": 445, "type": "TRAIL_OFF", "payload": ""},
    ])

    # Q (tines): Over-shoulder Pantheon javelin cock -> explosive trident hurl!
    save_clip(h, "tines", 720, 4, "FULL_BODY", {
        "pelvis": rest_bookends(720, [kf(240, (-10, -34, 0), (0, 1.8, 1.2), "EASE_IN"), kf(390, (18, 34, 0), (0, 2.8, -2.0), "SNAP_OUT")], True),
        "spine": rest_bookends(720, [kf(255, (-14, -32, 0), easing="EASE_IN"), kf(405, (22, 32, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(720, [kf(265, (-16, -36, 0), easing="EASE_IN"), kf(415, (20, 38, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(720, [kf(265, (-162, 24, 22), easing="EASE_IN"), kf(410, (-68, -28, 12), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(720, [kf(265, (-54, 0, 0), easing="EASE_IN"), kf(410, (-10, 0, 0), easing="SNAP_OUT")]),
        "hand_r": rest_bookends(720, [kf(265, (-28, 0, 0)), kf(410, (-68, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(720, [kf(265, (-78, 22, -18)), kf(410, (36, -24, -32), easing="SNAP_OUT")]),
        "thigh_r": rest_bookends(720, [kf(240, (26, 0, 8)), kf(390, (-38, 0, 10), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(720, [kf(240, (32, 0, 0)), kf(390, (48, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(720, [kf(240, (-30, 0, -8)), kf(390, (28, 0, -10), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(720, [kf(240, (40, 0, 0)), kf(390, (26, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 270, "type": "TRAIL_ON", "payload": "core=#E6FFFF;rim=#1CE8FF;width=1.0"},
        {"timeMs": 450, "type": "TRAIL_OFF", "payload": ""},
    ])

    # W (riptide): Horizontal corkscrew torpedo spin forward with trident leading!
    save_clip(h, "riptide", 620, 4, "FULL_BODY", {
        "pelvis": rest_bookends(620, [
            kf(80, (68, 0, 0), (0, -1.5, -1.0), "EASE_IN"),
            kf(260, (76, 0, 180), (0, -2.2, -2.0), "LINEAR"),
            kf(450, (72, 0, 360), (0, -1.2, -1.0), "EASE_OUT"),
        ], True),
        "upper_arm_r": rest_bookends(620, [kf(90, (-168, -10, 8)), kf(450, (-165, -10, 8))]),
        "forearm_r": rest_bookends(620, [kf(90, (-12, 0, 0)), kf(450, (-12, 0, 0))]),
        "hand_r": rest_bookends(620, [kf(90, (-18, 0, 0)), kf(450, (-18, 0, 0))]),
        "upper_arm_l": rest_bookends(620, [kf(90, (-152, 18, -12)), kf(450, (-150, 18, -12))]),
        "thigh_r": rest_bookends(620, [kf(90, (14, 0, 6)), kf(450, (14, 0, 6))]),
        "thigh_l": rest_bookends(620, [kf(90, (14, 0, -6)), kf(450, (14, 0, -6))]),
    }, notifies=[
        {"timeMs": 80, "type": "TRAIL_ON", "payload": "core=#E6FFFF;rim=#1CE8FF;width=1.25"},
        {"timeMs": 490, "type": "TRAIL_OFF", "payload": ""},
    ])

    # E (shore): Butt-spike ground slam shockwave & black-water sanctum!
    save_clip(h, "shore", 580, 4, "FULL_BODY", {
        "pelvis": rest_bookends(580, [kf(120, (-6, 0, 0), (0, -0.8, 0), "EASE_IN"), kf(240, (12, 0, 0), (0, 2.8, 0), "SNAP_OUT")], True),
        "chest": rest_bookends(580, [kf(125, (-10, 0, 0)), kf(250, (14, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(580, [kf(120, (-126, -12, 14), easing="EASE_IN"), kf(245, (-54, -8, 12), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(580, [kf(120, (-42, 0, 0)), kf(245, (-32, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(580, [kf(120, (-82, 24, -26)), kf(245, (-36, -24, -42), easing="SNAP_OUT")]),
        "thigh_r": rest_bookends(580, [kf(240, (-28, 0, 12), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(580, [kf(240, (42, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(580, [kf(240, (20, 0, -12), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(580, [kf(240, (32, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[{"timeMs": 240, "type": "DUST_PUFF", "payload": ""}])

    # R (surge): Skyward raised storm-calling trident channel!
    save_clip(h, "surge", 1500, 3, "UPPER_BODY", {
        "spine": rest_bookends(1500, [kf(220, (-12, -8, 0), easing="SNAP_OUT"), kf(1280, (-10, -6, 0))]),
        "chest": rest_bookends(1500, [kf(235, (-16, -12, 0), easing="SNAP_OUT"), kf(1280, (-14, -10, 0))]),
        "head": rest_bookends(1500, [kf(235, (-26, 8, 0), easing="SNAP_OUT"), kf(1280, (-22, 6, 0))]),
        "upper_arm_r": rest_bookends(1500, [kf(230, (-166, -8, 12), easing="SNAP_OUT"), kf(750, (-172, -6, 10)), kf(1280, (-164, -8, 12))]),
        "forearm_r": rest_bookends(1500, [kf(230, (-10, 0, 0)), kf(1280, (-8, 0, 0))]),
        "upper_arm_l": rest_bookends(1500, [kf(230, (-74, 28, -32)), kf(750, (-86, 22, -26)), kf(1280, (-72, 28, -32))]),
    }, notifies=[{"timeMs": 250, "type": "MUZZLE_FLASH", "payload": "socket=WeaponTip"}])


def build_zombified_piglin() -> None:
    h = "zombified_piglin"
    # Heavy Darius-style golden broadsword cleaves
    save_clip(h, "attack_1", 760, 4, "FULL_BODY", {
        "pelvis": rest_bookends(760, [kf(220, (6, -28, 0), (0, 2.0, 0.8), "EASE_IN"), kf(390, (14, 30, 0), (0, 2.6, -1.6), "SNAP_OUT")], True),
        "spine": rest_bookends(760, [kf(235, (-6, -30, 0), easing="EASE_IN"), kf(405, (18, 32, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(760, [kf(250, (-8, -34, 0), easing="EASE_IN"), kf(420, (16, 36, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(760, [kf(245, (-128, 44, 32), easing="EASE_IN"), kf(415, (-46, -58, -18), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(760, [kf(245, (-56, 0, 0), easing="EASE_IN"), kf(415, (-18, 0, 0), easing="SNAP_OUT")]),
        "hand_r": rest_bookends(760, [kf(245, (-16, 0, 0)), kf(415, (28, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(760, [kf(240, (-52, 24, -28)), kf(415, (26, -24, -34), easing="SNAP_OUT")]),
        "thigh_r": rest_bookends(760, [kf(220, (20, 0, 8)), kf(390, (-34, 0, 10), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(760, [kf(220, (28, 0, 0)), kf(390, (46, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(760, [kf(220, (-22, 0, -8)), kf(390, (26, 0, -10), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(760, [kf(220, (34, 0, 0)), kf(390, (24, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 255, "type": "TRAIL_ON", "payload": "core=#FFE6A8;rim=#E83238;width=1.08"},
        {"timeMs": 295, "type": "SOUND_CUE", "payload": "sound=whoosh"},
        {"timeMs": 485, "type": "TRAIL_OFF", "payload": ""},
    ])

    save_clip(h, "attack_2", 760, 4, "FULL_BODY", {
        "pelvis": rest_bookends(760, [kf(220, (8, 28, 0), (0, 2.0, 0.5), "EASE_IN"), kf(390, (12, -32, 0), (0, 2.4, -1.4), "SNAP_OUT")], True),
        "spine": rest_bookends(760, [kf(235, (8, 30, 0), easing="EASE_IN"), kf(405, (14, -34, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(760, [kf(250, (8, 34, 0), easing="EASE_IN"), kf(420, (12, -38, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(760, [kf(245, (-68, -58, -16), easing="EASE_IN"), kf(415, (-78, 56, 26), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(760, [kf(245, (-46, 0, 0)), kf(415, (-20, 0, 0), easing="SNAP_OUT")]),
        "hand_r": rest_bookends(760, [kf(245, (18, 0, 28)), kf(415, (22, 0, -28), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(760, [kf(240, (-42, -18, -28)), kf(415, (22, 22, -32))]),
        "thigh_r": rest_bookends(760, [kf(220, (-22, 0, 8)), kf(390, (24, 0, 10), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(760, [kf(220, (34, 0, 0)), kf(390, (24, 0, 0))]),
        "thigh_l": rest_bookends(760, [kf(220, (20, 0, -8)), kf(390, (-34, 0, -10), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(760, [kf(220, (26, 0, 0)), kf(390, (46, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 255, "type": "TRAIL_ON", "payload": "core=#FFE6A8;rim=#F5B82E;width=1.08"},
        {"timeMs": 295, "type": "SOUND_CUE", "payload": "sound=whoosh"},
        {"timeMs": 485, "type": "TRAIL_OFF", "payload": ""},
    ])

    # Q (sword): Wide 80-deg molten gold debt-collection cleave!
    save_clip(h, "sword", 720, 4, "FULL_BODY", {
        "pelvis": rest_bookends(720, [kf(210, (6, -36, 0), (0, 2.2, 0.9), "EASE_IN"), kf(375, (16, 38, 0), (0, 2.9, -1.8), "SNAP_OUT")], True),
        "spine": rest_bookends(720, [kf(225, (-8, -36, 0), easing="EASE_IN"), kf(390, (20, 38, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(720, [kf(240, (-10, -42, 0), easing="EASE_IN"), kf(405, (18, 44, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(720, [kf(235, (-104, 62, 34), easing="EASE_IN"), kf(400, (-68, -68, -22), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(720, [kf(235, (-52, 0, 0)), kf(400, (-14, 0, 0), easing="SNAP_OUT")]),
        "hand_r": rest_bookends(720, [kf(235, (-10, 0, 24)), kf(400, (32, 0, -24), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(720, [kf(235, (-64, 32, -26)), kf(400, (34, -28, -38), easing="SNAP_OUT")]),
        "thigh_r": rest_bookends(720, [kf(210, (24, 0, 10)), kf(375, (-38, 0, 12), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(720, [kf(210, (30, 0, 0)), kf(375, (48, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(720, [kf(210, (-26, 0, -10)), kf(375, (28, 0, -12), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(720, [kf(210, (38, 0, 0)), kf(375, (26, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 240, "type": "TRAIL_ON", "payload": "core=#FFE6A8;rim=#E83238;width=1.28"},
        {"timeMs": 275, "type": "SOUND_CUE", "payload": "sound=whoosh"},
        {"timeMs": 475, "type": "TRAIL_OFF", "payload": ""},
    ])

    # W (rally): Wide-arm crimson-eye taunt warcry!
    save_clip(h, "rally", 580, 3, "UPPER_BODY", {
        "spine": rest_bookends(580, [kf(120, (12, 0, 0)), kf(260, (-18, 0, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(580, [kf(130, (14, 0, 0)), kf(275, (-22, 0, 0), easing="SNAP_OUT")]),
        "head": rest_bookends(580, [kf(130, (16, 0, 0)), kf(275, (-26, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(580, [kf(125, (-72, -38, 16)), kf(275, (-44, 34, 58), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(580, [kf(125, (-78, 0, 0)), kf(275, (-28, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(580, [kf(125, (-72, 38, -16)), kf(275, (-44, -34, -58), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(580, [kf(125, (-78, 0, 0)), kf(275, (-28, 0, 0), easing="SNAP_OUT")]),
    })

    # E (drag): LEFT ARM whips out golden chain -> violently yanks bound target right to 1.2m front (ready for right-hand Q cleave!)
    save_clip(h, "drag", 760, 4, "FULL_BODY", {
        "pelvis": rest_bookends(760, [
            kf(150, (6, 28, 0), (0, 1.8, 0.6), "EASE_IN"),
            kf(290, (12, -32, 0), (0, 2.4, -1.4), "SNAP_OUT"),
            kf(540, (-8, 24, 0), (0, 2.8, 1.2), "SNAP_OUT"),
        ], True),
        "spine": rest_bookends(760, [kf(160, (6, 30, 0)), kf(305, (14, -34, 0), easing="SNAP_OUT"), kf(555, (-10, 28, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(760, [kf(170, (6, 34, 0)), kf(315, (14, -38, 0), easing="SNAP_OUT"), kf(565, (-12, 32, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(760, [
            kf(165, (-48, -56, -34), easing="EASE_IN"),
            kf(305, (-92, 18, -8), easing="SNAP_OUT"),
            kf(560, (18, -32, -36), easing="SNAP_OUT"),
        ]),
        "forearm_l": rest_bookends(760, [kf(165, (-68, 0, 0)), kf(305, (-8, 0, 0), easing="SNAP_OUT"), kf(560, (-86, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(760, [kf(305, (32, 18, 28)), kf(560, (-96, 48, 30), easing="EASE_OUT")]),
        "forearm_r": rest_bookends(760, [kf(305, (-28, 0, 0)), kf(560, (-52, 0, 0), easing="EASE_OUT")]),
        "thigh_r": rest_bookends(760, [kf(290, (22, 0, 10)), kf(540, (-28, 0, 12), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(760, [kf(290, (28, 0, 0)), kf(540, (44, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(760, [kf(290, (-34, 0, -10)), kf(540, (24, 0, -12), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(760, [kf(290, (46, 0, 0)), kf(540, (28, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[
        {"timeMs": 285, "type": "SOCKET_VFX", "payload": "socket=LeftHandSocket"},
        {"timeMs": 520, "type": "DUST_PUFF", "payload": ""},
    ])

    # R (warrant): Looping 360-deg upper-body whirlwind cleave while L1 legs run freely!
    save_clip(h, "warrant", 560, 3, "UPPER_BODY", {
        "spine": [
            kf(0, (10, 0, 0), easing="LINEAR"),
            kf(280, (10, -180, 0), easing="LINEAR"),
            kf(560, (10, -360, 0), easing="LINEAR"),
        ],
        "chest": [
            kf(0, (8, 0, 0), easing="LINEAR"),
            kf(280, (8, 0, 0), easing="LINEAR"),
            kf(560, (8, 0, 0), easing="LINEAR"),
        ],
        "upper_arm_r": [
            kf(0, (-86, -12, 74), easing="LINEAR"),
            kf(280, (-86, -12, 74), easing="LINEAR"),
            kf(560, (-86, -12, 74), easing="LINEAR"),
        ],
        "forearm_r": [kf(0, (-8, 0, 0), easing="LINEAR"), kf(560, (-8, 0, 0), easing="LINEAR")],
        "hand_r": [kf(0, (68, 0, 0), easing="LINEAR"), kf(560, (68, 0, 0), easing="LINEAR")],
        "upper_arm_l": [kf(0, (-74, 24, -62), easing="LINEAR"), kf(560, (-74, 24, -62), easing="LINEAR")],
        "forearm_l": [kf(0, (-34, 0, 0), easing="LINEAR"), kf(560, (-34, 0, 0), easing="LINEAR")],
    }, notifies=[
        {"timeMs": 10, "type": "TRAIL_ON", "payload": "core=#FFE6A8;rim=#E83238;width=1.35"},
    ], loop=True)


def build_enderman() -> None:
    h = "enderman"
    # Razor-fast Zed void rift claw slashes
    save_clip(h, "attack_1", 560, 3, "UPPER_BODY", {
        "spine": rest_bookends(560, [kf(150, (8, -26, 0), easing="EASE_IN"), kf(270, (16, 30, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(560, [kf(160, (8, -32, 0), easing="EASE_IN"), kf(280, (14, 36, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(560, [kf(155, (-112, 46, 32), easing="EASE_IN"), kf(275, (-52, -56, -18), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(560, [kf(155, (-58, 0, 0)), kf(275, (-18, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(560, [kf(155, (28, 16, -28)), kf(275, (42, -22, -34))]),
    }, notifies=[
        {"timeMs": 165, "type": "TRAIL_ON", "payload": "core=#F7B8FF;rim=#D038FF;width=0.92"},
        {"timeMs": 340, "type": "TRAIL_OFF", "payload": ""},
    ])

    save_clip(h, "attack_2", 560, 3, "UPPER_BODY", {
        "spine": rest_bookends(560, [kf(150, (8, 26, 0), easing="EASE_IN"), kf(270, (16, -30, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(560, [kf(160, (8, 32, 0), easing="EASE_IN"), kf(280, (14, -36, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(560, [kf(155, (-112, -46, -32), easing="EASE_IN"), kf(275, (-52, 56, 18), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(560, [kf(155, (-58, 0, 0)), kf(275, (-18, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(560, [kf(155, (28, -16, 28)), kf(275, (42, 22, 34))]),
    }, notifies=[{"timeMs": 270, "type": "SOCKET_VFX", "payload": "socket=LeftHandSocket"}])

    # Q (ambush & frenzy_step): Dimensional rift collapse -> twin X-claw backstab slash!
    for q_name, dur in (("ambush", 580), ("frenzy_step", 460)):
        t1, t2 = int(dur * 0.26), int(dur * 0.52)
        save_clip(h, q_name, dur, 4, "FULL_BODY", {
            "pelvis": rest_bookends(dur, [kf(t1, (-8, 0, 0), (0, 2.4, 0.8), "EASE_IN"), kf(t2, (22, 0, 0), (0, 3.2, -1.8), "SNAP_OUT")], True),
            "spine": rest_bookends(dur, [kf(t1 + 10, (-10, 0, 0)), kf(t2 + 10, (24, 0, 0), easing="SNAP_OUT")]),
            "chest": rest_bookends(dur, [kf(t1 + 18, (-12, 0, 0)), kf(t2 + 18, (20, 0, 0), easing="SNAP_OUT")]),
            "upper_arm_r": rest_bookends(dur, [kf(t1 + 15, (-124, 48, 38), easing="EASE_IN"), kf(t2 + 15, (-54, -52, -22), easing="SNAP_OUT")]),
            "forearm_r": rest_bookends(dur, [kf(t1 + 15, (-56, 0, 0)), kf(t2 + 15, (-22, 0, 0), easing="SNAP_OUT")]),
            "upper_arm_l": rest_bookends(dur, [kf(t1 + 15, (-124, -48, -38), easing="EASE_IN"), kf(t2 + 15, (-54, 52, 22), easing="SNAP_OUT")]),
            "forearm_l": rest_bookends(dur, [kf(t1 + 15, (-56, 0, 0)), kf(t2 + 15, (-22, 0, 0), easing="SNAP_OUT")]),
            "thigh_r": rest_bookends(dur, [kf(t1, (-24, 0, 10)), kf(t2, (-44, 0, 12), easing="SNAP_OUT")]),
            "shin_r": rest_bookends(dur, [kf(t1, (42, 0, 0)), kf(t2, (56, 0, 0), easing="SNAP_OUT")]),
            "thigh_l": rest_bookends(dur, [kf(t1, (18, 0, -10)), kf(t2, (32, 0, -12), easing="SNAP_OUT")]),
            "shin_l": rest_bookends(dur, [kf(t1, (32, 0, 0)), kf(t2, (28, 0, 0), easing="SNAP_OUT")]),
        }, notifies=[
            {"timeMs": t1 + 10, "type": "TRAIL_ON", "payload": "core=#F7B8FF;rim=#D038FF;width=1.05"},
            {"timeMs": min(dur - 40, t2 + 95), "type": "TRAIL_OFF", "payload": ""},
        ])

    # W1 (borrow): Rip obsidian shadow block up from earth & hoist overhead into chest cradle!
    save_clip(h, "borrow", 560, 3, "UPPER_BODY", {
        "spine": rest_bookends(560, [kf(150, (28, 0, 0), easing="EASE_IN"), kf(340, (-12, 0, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(560, [kf(160, (24, 0, 0), easing="EASE_IN"), kf(350, (-10, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(560, [kf(155, (-38, -16, 12), easing="EASE_IN"), kf(345, (-136, -18, 12), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(560, [kf(155, (-22, 0, 0)), kf(345, (-42, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(560, [kf(155, (-38, 16, -12), easing="EASE_IN"), kf(345, (-136, 18, -12), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(560, [kf(155, (-22, 0, 0)), kf(345, (-42, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[{"timeMs": 170, "type": "DUST_PUFF", "payload": ""}])

    # W2 (hurl): Two-handed overhead windup -> violent obsidian block hurl!
    save_clip(h, "hurl", 580, 3, "UPPER_BODY", {
        "spine": rest_bookends(580, [kf(170, (-18, 0, 0), easing="EASE_IN"), kf(315, (24, 0, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(580, [kf(180, (-20, 0, 0), easing="EASE_IN"), kf(325, (22, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(580, [kf(175, (-148, -14, 14), easing="EASE_IN"), kf(320, (-66, -18, 10), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(580, [kf(175, (-48, 0, 0)), kf(320, (-12, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(580, [kf(175, (-148, 14, -14), easing="EASE_IN"), kf(320, (-66, 18, -10), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(580, [kf(175, (-48, 0, 0)), kf(320, (-12, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[{"timeMs": 300, "type": "SOCKET_VFX", "payload": "socket=RightHandSocket"}])

    # E1 (afterimage) & E2 (return_image): Void blink dart & snap return
    for e_name in ("afterimage", "return_image"):
        save_clip(h, e_name, 480, 4, "FULL_BODY", {
            "pelvis": rest_bookends(480, [kf(120, (18, 0, 0), (0, 2.8, -1.4), "SNAP_OUT")], True),
            "spine": rest_bookends(480, [kf(130, (24, 0, 0), easing="SNAP_OUT")]),
            "upper_arm_r": rest_bookends(480, [kf(130, (44, 18, 28), easing="SNAP_OUT")]),
            "forearm_r": rest_bookends(480, [kf(130, (-48, 0, 0))]),
            "upper_arm_l": rest_bookends(480, [kf(130, (44, -18, -28), easing="SNAP_OUT")]),
            "forearm_l": rest_bookends(480, [kf(130, (-48, 0, 0))]),
            "thigh_r": rest_bookends(480, [kf(120, (-42, 0, 10), easing="SNAP_OUT")]),
            "shin_r": rest_bookends(480, [kf(120, (58, 0, 0), easing="SNAP_OUT")]),
            "thigh_l": rest_bookends(480, [kf(120, (28, 0, -10), easing="SNAP_OUT")]),
            "shin_l": rest_bookends(480, [kf(120, (34, 0, 0), easing="SNAP_OUT")]),
        })

    # R (court): Outstretched void-tearing domain expansion!
    save_clip(h, "court", 680, 4, "FULL_BODY", {
        "pelvis": rest_bookends(680, [kf(160, (12, 0, 0), (0, 2.4, 0), "EASE_IN"), kf(340, (-12, 0, 0), (0, 0.8, 0), "SNAP_OUT")], True),
        "spine": rest_bookends(680, [kf(170, (16, 0, 0)), kf(350, (-18, 0, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(680, [kf(180, (18, 0, 0)), kf(360, (-22, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(680, [kf(175, (-86, -48, 12), easing="EASE_IN"), kf(355, (-58, 28, 72), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(680, [kf(175, (-72, 0, 0)), kf(355, (-18, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(680, [kf(175, (-86, 48, -12), easing="EASE_IN"), kf(355, (-58, -28, -72), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(680, [kf(175, (-72, 0, 0)), kf(355, (-18, 0, 0), easing="SNAP_OUT")]),
        "thigh_r": rest_bookends(680, [kf(340, (-16, 0, 14), easing="SNAP_OUT")]),
        "shin_r": rest_bookends(680, [kf(340, (28, 0, 0), easing="SNAP_OUT")]),
        "thigh_l": rest_bookends(680, [kf(340, (-16, 0, -14), easing="SNAP_OUT")]),
        "shin_l": rest_bookends(680, [kf(340, (28, 0, 0), easing="SNAP_OUT")]),
    })


def build_pillager() -> None:
    h = "pillager"
    # Shots 1-3: Crisp tactical shouldered 3-bolt scatter fire
    save_clip(h, "attack", 540, 3, "UPPER_BODY", {
        "spine": rest_bookends(540, [kf(110, (4, -8, 0), easing="EASE_IN"), kf(195, (-8, -12, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(540, [kf(115, (4, -14, 0), easing="EASE_IN"), kf(205, (-10, -18, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(540, [kf(115, (-84, -10, 6), easing="EASE_OUT"), kf(205, (-98, -10, 8), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(540, [kf(115, (-18, 0, 0)), kf(205, (-26, 0, 0), easing="SNAP_OUT")]),
        "hand_r": rest_bookends(540, [kf(115, (-8, 0, 0)), kf(205, (-18, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(540, [kf(115, (-82, 34, -6), easing="EASE_OUT"), kf(205, (-94, 34, -8), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(540, [kf(115, (-22, 0, 0)), kf(205, (-28, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[{"timeMs": 140, "type": "MUZZLE_FLASH", "payload": "socket=WeaponTip"}])

    # Shot 4: Heavy 4th-chamber crimson crit slug with dramatic Graves/Jhin recoil kickback!
    save_clip(h, "attack_finale", 680, 3, "UPPER_BODY", {
        "spine": rest_bookends(680, [kf(120, (6, -10, 0), easing="EASE_IN"), kf(215, (-18, -20, -4), easing="SNAP_OUT")]),
        "chest": rest_bookends(680, [kf(125, (6, -16, 0), easing="EASE_IN"), kf(225, (-22, -24, -4), easing="SNAP_OUT")]),
        "head": rest_bookends(680, [kf(125, (2, 12, 0)), kf(225, (-14, 18, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(680, [kf(125, (-86, -10, 6), easing="EASE_IN"), kf(220, (-122, -14, 14), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(680, [kf(125, (-18, 0, 0)), kf(220, (-34, 0, 0), easing="SNAP_OUT")]),
        "hand_r": rest_bookends(680, [kf(125, (-8, 0, 0)), kf(220, (-28, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(680, [kf(125, (-84, 34, -6), easing="EASE_IN"), kf(220, (-116, 32, -12), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(680, [kf(125, (-22, 0, 0)), kf(220, (-36, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[{"timeMs": 145, "type": "MUZZLE_FLASH", "payload": "socket=WeaponTip"}])

    # Q (powder_bolt): Braced heavy black-powder penetrating slug shot
    save_clip(h, "powder_bolt", 620, 3, "UPPER_BODY", {
        "spine": rest_bookends(620, [kf(145, (5, -12, 0), easing="EASE_IN"), kf(245, (-14, -18, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(620, [kf(150, (5, -18, 0), easing="EASE_IN"), kf(255, (-16, -22, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(620, [kf(150, (-86, -10, 6), easing="EASE_IN"), kf(250, (-112, -12, 12), easing="SNAP_OUT")]),
        "forearm_r": rest_bookends(620, [kf(150, (-18, 0, 0)), kf(250, (-30, 0, 0), easing="SNAP_OUT")]),
        "upper_arm_l": rest_bookends(620, [kf(150, (-84, 34, -6), easing="EASE_IN"), kf(250, (-108, 34, -10), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(620, [kf(150, (-20, 0, 0)), kf(250, (-32, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[{"timeMs": 175, "type": "MUZZLE_FLASH", "payload": "socket=WeaponTip"}])

    # W (smokescreen): Right hand cradles crossbow steady, left hand unhooks & lobs brass smoke canister in high arc!
    save_clip(h, "smokescreen", 620, 3, "UPPER_BODY", {
        "spine": rest_bookends(620, [kf(150, (6, 20, 0), easing="EASE_IN"), kf(300, (-8, -24, 0), easing="SNAP_OUT")]),
        "chest": rest_bookends(620, [kf(160, (6, 24, 0), easing="EASE_IN"), kf(310, (-10, -28, 0), easing="SNAP_OUT")]),
        "upper_arm_r": rest_bookends(620, [kf(160, (-56, -18, 16)), kf(310, (-62, -14, 14))]),
        "forearm_r": rest_bookends(620, [kf(160, (-42, 0, 0)), kf(310, (-38, 0, 0))]),
        "upper_arm_l": rest_bookends(620, [kf(155, (28, -24, -22), easing="EASE_IN"), kf(305, (-124, 18, -12), easing="SNAP_OUT")]),
        "forearm_l": rest_bookends(620, [kf(155, (-54, 0, 0)), kf(305, (-16, 0, 0), easing="SNAP_OUT")]),
    }, notifies=[{"timeMs": 285, "type": "SOCKET_VFX", "payload": "socket=LeftHandSocket"}])

    # E (quick_slide): TRUE LOW-PROFILE TACTICAL GROUND SLIDE (Fig 6-2 & 6-4)!
    # Hips drop flush to turf (+8.2px down), torso reclines 55 deg back (-55 deg rx),
    # right leg extends straight forward along ground, left leg tucks underneath, left hand slaps cylinder reload,
    # then pops crisply back up into shouldered combat aim!
    save_clip(h, "quick_slide", 620, 4, "FULL_BODY", {
        "pelvis": rest_bookends(620, [
            kf(95, (-52, -10, 6), (0, 8.0, -1.2), "SNAP_OUT"),
            kf(365, (-55, -8, 8), (0, 8.4, -2.2), "LINEAR"),
            kf(510, (12, -14, 0), (0, 2.4, -0.6), "EASE_OUT"),
        ], True),
        "spine": rest_bookends(620, [
            kf(100, (14, 8, -4), easing="SNAP_OUT"),
            kf(365, (16, 6, -4), easing="LINEAR"),
            kf(515, (8, -10, 0), easing="EASE_OUT"),
        ]),
        "chest": rest_bookends(620, [
            kf(105, (18, 10, 0), easing="SNAP_OUT"),
            kf(365, (20, 12, 0), easing="LINEAR"),
            kf(520, (4, -18, 0), easing="EASE_OUT"),
        ]),
        "head": rest_bookends(620, [
            kf(105, (26, -8, 0), easing="SNAP_OUT"),
            kf(365, (28, -8, 0), easing="LINEAR"),
            kf(520, (0, 16, 0), easing="EASE_OUT"),
        ]),
        # Right leg extended straight out in front skimming the ground (compensating pelvis -55 deg -> net ~ -85 deg horizontal!)
        "thigh_r": rest_bookends(620, [
            kf(95, (-32, -6, 6), easing="SNAP_OUT"),
            kf(365, (-34, -6, 6), easing="LINEAR"),
            kf(510, (-28, 0, 8), easing="EASE_OUT"),
        ]),
        "shin_r": rest_bookends(620, [
            kf(95, (8, 0, 0), easing="SNAP_OUT"),
            kf(365, (6, 0, 0), easing="LINEAR"),
            kf(510, (42, 0, 0), easing="EASE_OUT"),
        ]),
        "foot_r": rest_bookends(620, [kf(95, (-18, 0, 0)), kf(365, (-18, 0, 0)), kf(510, (-12, 0, 0))]),
        # Left leg folded deeply underneath sliding hip!
        "thigh_l": rest_bookends(620, [
            kf(95, (16, 18, -22), easing="SNAP_OUT"),
            kf(365, (18, 18, -24), easing="LINEAR"),
            kf(510, (24, 0, -8), easing="EASE_OUT"),
        ]),
        "shin_l": rest_bookends(620, [
            kf(95, (86, 0, 0), easing="SNAP_OUT"),
            kf(365, (88, 0, 0), easing="LINEAR"),
            kf(510, (32, 0, 0), easing="EASE_OUT"),
        ]),
        # Crossbow held forward while left hand slaps revolving ammo drum at t=230ms, popping up to shouldered aim at t=515ms!
        "upper_arm_r": rest_bookends(620, [
            kf(100, (-48, -14, 12), easing="SNAP_OUT"),
            kf(365, (-52, -12, 10), easing="LINEAR"),
            kf(515, (-88, -10, 6), easing="SNAP_OUT"),
        ]),
        "forearm_r": rest_bookends(620, [kf(100, (-26, 0, 0)), kf(365, (-24, 0, 0)), kf(515, (-18, 0, 0))]),
        "upper_arm_l": rest_bookends(620, [
            kf(110, (-34, 12, -26)),
            kf(235, (-68, 46, -8), easing="SNAP_OUT"),
            kf(365, (-54, 38, -10)),
            kf(515, (-86, 34, -6), easing="SNAP_OUT"),
        ]),
        "forearm_l": rest_bookends(620, [
            kf(110, (-62, 0, 0)),
            kf(235, (-34, 0, 0), easing="SNAP_OUT"),
            kf(515, (-22, 0, 0)),
        ]),
    }, notifies=[
        {"timeMs": 95, "type": "DUST_PUFF", "payload": ""},
        {"timeMs": 225, "type": "DUST_PUFF", "payload": ""},
        {"timeMs": 240, "type": "MUZZLE_FLASH", "payload": "socket=LeftHandSocket"},
        {"timeMs": 355, "type": "DUST_PUFF", "payload": ""},
    ])

    # R (curtain_salvo): Braced behind deployed 4-barrel mortar cannon — heavy breech recoil on each shell fired!
    save_clip(h, "curtain_salvo", 480, 3, "UPPER_BODY", {
        "spine": rest_bookends(480, [kf(80, (-12, 0, 0), easing="SNAP_OUT"), kf(260, (6, 0, 0))]),
        "chest": rest_bookends(480, [kf(85, (-16, 0, 0), easing="SNAP_OUT"), kf(265, (8, 0, 0))]),
        "upper_arm_r": rest_bookends(480, [kf(85, (-64, -14, 12), easing="SNAP_OUT"), kf(265, (-46, -12, 8))]),
        "forearm_r": rest_bookends(480, [kf(85, (-38, 0, 0), easing="SNAP_OUT"), kf(265, (-28, 0, 0))]),
        "upper_arm_l": rest_bookends(480, [kf(85, (-64, 14, -12), easing="SNAP_OUT"), kf(265, (-46, 12, -8))]),
        "forearm_l": rest_bookends(480, [kf(85, (-38, 0, 0), easing="SNAP_OUT"), kf(265, (-28, 0, 0))]),
    })


def main() -> None:
    build_skeleton()
    build_zombie()
    build_drowned()
    build_zombified_piglin()
    build_enderman()
    build_pillager()
    total = sum(len(list((ANIM_DIR / h).glob("*.json"))) for h in (
        "skeleton", "zombie", "drowned", "zombified_piglin", "enderman", "pillager"))
    print(f"Generated {total} Batch-1 skeletal animation clips under {ANIM_DIR}.")


if __name__ == "__main__":
    main()
