"""Wave 4 (Hover / Aquatic / Multi-Head): 5 heroes.

- 41 ghast (23 clips): 9x3-link tentacles, crying eyes vs fiery maw, Xerath 3-shot salvo + brace/cancel
- 42 guardian (21 clips): 12 telescoping spines, tracking iris, Karma 4-tick beam, Vel'Koz 3-bounce prism
- 43 elder_guardian (20 clips): colossal slow leviathan, Yorick 5x5 reef prison pillars, Orianna whirlpool
- 44 wither (22 clips): 3 independent heads, 7-segment spine tail, chorus volley + bone barrier + choir ascension
- 45 zombie_nautilus (20 clips): jet-propulsion cephalopod, 6x3 tentacles, Nautilus anchor & chain, pearl cradle
"""
from __future__ import annotations

from math import atan2, cos, degrees, pi, sin, tau
from pathlib import Path
import sys

BATCH2_DIR = Path(__file__).resolve().parent
MOTION_LAB_DIR = BATCH2_DIR.parent
for p in (str(BATCH2_DIR), str(MOTION_LAB_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

from motions.aquatic import _buoy
from weapons import _block, _bone, _taper

from common import (
    HIDE,
    add_anchor_prop,
    add_beam,
    add_burst,
    add_flash,
    add_orb,
    add_pillar,
    add_ring,
    blend_poses,
    build_studio_payload,
    clamp,
    death_progress,
    envelope_seam,
    fx_emit,
    init_fx,
    pulse,
    ramp,
    respawn_progress,
    smooth,
    window,
)


def _seam_wrap(idle_fn, pose_fn, loops: set[str]):
    def sampler(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
        idle0 = idle_fn(bones)
        pose = pose_fn(bones, cid, sec, dur, u)
        if cid in loops:
            return pose
        if cid == "death":
            return blend_poses(idle0, pose, ramp(u, 0.0, 0.08)) if u < 0.08 else pose
        if cid == "respawn":
            return blend_poses(pose, idle0, ramp(u, 0.90, 1.0)) if u > 0.90 else pose
        return blend_poses(idle0, pose, min(ramp(u, 0.0, 0.07), 1.0 - ramp(u, 0.92, 1.0)))
    return sampler


# ===========================================================================
# 41 GHAST (恶魂) — 23 clips
# ===========================================================================
GH_STATES = [
    ("idle", "待机与冥泣", "闭目冥泣 · 九须飘荡", 3.4, "九根三节触须独立波浪摇曳，闭眼垂泪偶有轻眨。", -1, "0.85 轻浮|2.0 眨眼垂泪"),
    ("move", "浮空与虚化", "冥雾飘移", 1.25, "前倾浮移，九根触须在身下拖曳成流线浪带。", -1, "0.0 推波|0.625 回摆"),
    ("attack", "普攻与余烬", "普攻 · 哭魂泪弹", 0.80, "鳃片微张、倏然睁眼张口吐出炽热泪晶火球。", 0.34, "0.14 吸气睁眼|0.34 吐弹后坐|0.60 闭目"),
    ("q", "技能与长恸", "悲鸣火球", 1.15, "深吸鼓胀躯干睁开血瞳吐出重型魂火球，可二段提前引爆。", 0.48, "0.22 深吸鼓胀|0.48 喷吐火球|0.86 九须回荡"),
    ("w", "技能与长恸", "哭魂丧钟", 1.35, "昂首高啼降下悬浮幽魂冥钟，钟声震荡减速并可引爆二段脉冲。", 0.56, "0.24 昂首高啼|0.56 降下丧钟|1.04 钟波回荡"),
    ("e", "技能与长恸", "幽雾退散", 1.05, "向前喷吐凄厉泪雾减速敌阵，同时借反冲力虚化飘移脱身。", 0.42, "0.16 聚雾|0.42 泪雾反冲后飘|0.82 凝实"),
    ("r", "技能与长恸", "泣天仪式", 2.45, "泽拉斯奥术仪式式高悬升空、九须张锚成环，仰天连轰高空魂火陨弹。", 0.65, "0.28 升空张锚|0.65 第一陨弹|1.28 第二陨弹|1.92 第三陨弹"),
    ("ready", "待机与冥泣", "赤瞳临战", 2.4, "微睁赤瞳嘴唇半张，九须张开进入炮台警戒状态。", -1, "0.6 鼓胀|1.8 呼气"),
    ("inspect", "待机与冥泣", "垂泪轻叹", 2.8, "缓缓俯身摇晃九须拭去泪痕，发出低沉幽叹。", 1.25, "0.60 垂泪|1.25 幽叹|2.30 回浮"),
    ("glide_slow", "浮空与虚化", "缓浮游弋", 1.65, "减速时缓慢起伏飘荡，触须舒缓摆动。", -1, "0.0 缓升|0.82 缓落"),
    ("sprint", "浮空与虚化", "幽烟疾飘", 0.85, "高速转移时大幅前倾、九须几乎水平拖曳在后。", -1, "0.0 疾飘|0.425 回波"),
    ("attack2", "普攻与余烬", "普攻 · 侧摆连吐", 0.80, "微侧躯干快速连吐泪火弹，走位压制流畅。", 0.34, "0.14 侧吸|0.34 连吐|0.60 回正"),
    ("crit", "普攻与余烬", "暴击 · 炽泪爆弹", 1.05, "鳃裂全张吸足冥火，射出高亮暴击泪弹。", 0.44, "0.18 满吸|0.44 暴击吐弹|0.80 稳浮"),
    ("passive_ember", "普攻与余烬", "冥泣余烬 · 引燃共鸣", 1.05, "命中引燃目标时红瞳炽亮、九须共鸣回蓝破魔抗。", 0.44, "0.18 共鸣|0.44 余烬爆发|0.82 回稳"),
    ("q_reflect_stun", "技能与长恸", "泣弹反噬 · 拍回受创", 1.25, "敌人将泣弹拍回命中自身时的猛烈震退与眩晕反噬。", 0.34, "0.14 惊睁|0.34 拍回爆震|0.96 晃神"),
    ("r_brace", "技能与长恸", "三声长恸 · 架炮蓄瞄", 1.20, "三声长恸架炮锁定期间的稳悬蓄瞄循环态。", -1, "0.0 九须张锚|0.60 呼吸稳瞄"),
    ("r_cancel", "技能与长恸", "三声长恸 · 提前收炮", 0.95, "主动解除架炮姿态，闭目泄气回落常态浮空。", 0.36, "0.16 泄气|0.40 收须|0.80 回归"),
    ("hurt", "反应与个性", "受击 · 惊睁后仰", 0.65, "受击惊睁赤瞳向后急退，触须剧烈向前甩出。", 0.14, "0.14 受击|0.40 稳浮"),
    ("stun", "反应与个性", "眩晕 · 缩须摇晃", 1.80, "受控晕眩九须紊乱蜷缩，巨颅摇摆。", 0.28, "0.25 失衡|1.32 回神"),
    ("death", "反应与个性", "阵亡 · 干瘪坠落", 2.00, "哀嚎一声后躯体泄气收缩，九须瘫软坠落地面。", 1.22, "0.40 泄气|1.22 坠地瘫软|1.80 静止"),
    ("respawn", "反应与个性", "复生 · 冥雾充盈升空", 1.95, "接续阵亡末帧，重新吸满幽魂雾气鼓胀升空。", 1.05, "0.42 充盈|1.05 升空展须|1.72 悬稳"),
    ("recall", "反应与个性", "回城 · 泪泉升华", 3.10, "闭目垂泪旋转缓缓升高，在魂阵微光中归返下界。", 1.55, "0.60 垂泪|1.55 升华旋转|2.60 回稳"),
    ("taunt", "反应与个性", "挑衅 · 骤睁鬼脸咆哮", 2.30, "先楚楚可怜闭眼哭泣，陡然暴睁血瞳张开血盆大口恐吓！", 1.10, "0.45 假意垂泪|1.10 骤睁吓唬|1.92 闭目"),
]
GH_LOOPS = {"idle", "ready", "glide_slow", "move", "sprint", "r_brace"}
GH_SKILLS = {"q_reflect_stun": "q", "r_brace": "r", "r_cancel": "r", "passive_ember": "return_to_sender"}


def _gh_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_red", "#ffe8b8", "#ff4a28cc", radius=4.2, parent="body")
    add_burst(bones, "fx_burst", "#ffefc4", "#f04422cc", radius=6.4, parent="body")
    add_orb(bones, "fx_tear_ball", "#ffefc2", "#f54926dd", radius=4.0, parent="body")
    add_ring(bones, "fx_wail_ring", "#cce4ffcc", "#6e98d8cc", radius=15.0, segs=10, thick=1.3, height=0.6, parent="root")


def _gh_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p_dict: dict = {}
    init_fx(bones, p_dict)
    is_loop = cid in GH_LOOPS
    p = tau * u if is_loop else 0.6 * sin(tau * u)
    move = 1.0 if cid == "move" else 1.45 if cid == "sprint" else 0.55 if cid == "glide_slow" else 0.0
    tilt = 1.6 * sin(p) + 8.5 * move
    yaw = 2.6 * sin(p + 0.6)
    bank = (1.7 + 1.8 * move) * sin(p - 0.84)
    x, y, z = 0.7 * sin(p - 0.56), -4.6 - 1.4 * sin(p), 0.0
    swell = 1.0 + 0.012 * sin(p + 0.27)
    jaw = 0.0
    wake = 0.0
    inhale = muzzle = kick = howl = ghost = evade = brace = fall_d = 0.0
    times: list[float] = []
    strength = 0.0

    if cid == "idle":
        pass
    elif cid == "ready":
        wake, jaw, brace = 0.72, 0.32, 0.25
    elif cid == "inspect":
        m = window(u, 0.14, 0.34, 0.68, 0.88)
        tilt += 10.0 * m
        howl = 0.45 * m
    elif cid in ("glide_slow", "move", "sprint"):
        pass
    elif cid in ("attack", "attack2", "crit", "q"):
        big = cid in ("q", "crit")
        times = [0.42]
        strength = 1.0 if big else 0.60
        load = pulse(u, 0, 0.26, 0.40)
        inhale = pulse(u, 0.16, 0.32, 0.42) * strength
        muzzle = pulse(u, 0.34, 0.42, 0.56) * strength
        kick = pulse(u, 0.40, 0.50, 0.74) * strength
        tilt += -7.0 * load * strength + 5.0 * muzzle - 8.5 * kick
        bank += (12.0 if cid == "attack2" else 0.0) * (load + muzzle)
        z += -1.8 * muzzle + 4.4 * kick
        y += 2.2 * load * strength
        swell += 0.06 * inhale - 0.03 * kick
        jaw = clamp(0.45 * inhale + muzzle + 0.7 * kick)
        wake = clamp(0.95 * jaw + 0.4 * load)
        if 0.38 <= u <= 0.86:
            ft = (u - 0.38) / 0.48
            fx_emit(p_dict, "fx_tear_ball", (0, -2.0 + 4.0 * ft, -16.0 - 26.0 * ft), (ft * 260, ft * 180, 0),
                    (1.15 if big else 0.75) * window(u, 0.38, 0.44, 0.78, 0.86))
            fx_emit(p_dict, "fx_flash_red", (0, -2.0, -14.0), (0, u * 280, 0), (1.15 if big else 0.8) * pulse(u, 0.38, 0.44, 0.58))
    elif cid == "passive_ember":
        ev = window(u, 0.16, 0.36, 0.72, 0.90)
        wake, jaw, howl = ev, 0.65 * ev, 0.5 * ev
        swell += 0.05 * ev
        if 0.22 <= u <= 0.84:
            fx_emit(p_dict, "fx_flash_red", (0, -2.0, -14.0), (0, u * 300, 0), 1.15 * ev)
    elif cid == "q_reflect_stun":
        hit = pulse(u, 0.16, 0.28, 0.60)
        sw = sin(tau * 3.0 * u) * window(u, 0.24, 0.40, 0.78, 0.96)
        tilt += -18.0 * hit
        bank += 16.0 * sw
        z += 6.5 * hit
        wake = clamp(hit + 0.7 * abs(sw))
        jaw = hit
        if 0.22 <= u <= 0.56:
            fx_emit(p_dict, "fx_burst", (0, -2.0, -14.0), (0, u * 280, 0), 1.25 * pulse(u, 0.22, 0.30, 0.56))
    elif cid == "w":
        # 哭魂丧钟：昂首高啼召唤高空冥钟坠落震荡
        load = pulse(u, 0, 0.24, 0.40)
        howl = window(u, 0.22, 0.40, 0.68, 0.94)
        toll = pulse(u, 0.44, 0.54, 0.78)
        tilt += -12.0 * load + 6.0 * toll
        y += -2.8 * load - 1.6 * howl + 1.8 * toll
        z += -1.5 * howl + 1.4 * toll
        swell += 0.06 * howl
        jaw, wake = howl, clamp(0.92 * howl + 0.35 * load)
        if 0.26 <= u <= 0.94:
            drop = smooth(clamp((u - 0.26) / 0.24))
            fx_emit(p_dict, "fx_wail_ring", (0, -14.0 + 13.5 * drop, -18.0), (0, u * 180, 0),
                    (0.75 + 0.55 * toll) * window(u, 0.26, 0.36, 0.80, 0.94))
            if 0.46 <= u <= 0.78:
                fx_emit(p_dict, "fx_burst", (0, -2.0, -18.0), (0, u * 260, 0), 1.15 * toll)
    elif cid == "e":
        load = pulse(u, 0, 0.22, 0.36)
        ghost = pulse(u, 0.26, 0.42, 0.84)
        evade = pulse(u, 0.34, 0.56, 0.95)
        tilt += 4.0 * load - 9.0 * evade
        bank += 10.0 * evade
        x -= 2.4 * evade
        y -= 3.4 * evade
        z += 4.8 * evade
        swell += 0.10 * ghost
        jaw, wake = ghost, clamp(ghost + 0.4 * load)
        if 0.30 <= u <= 0.78:
            fx_emit(p_dict, "fx_wail_ring", (0, -0.5, 0), (0, u * 220, 0), 1.05 * pulse(u, 0.30, 0.44, 0.78))
    elif cid == "r":
        # 泣天仪式：泽拉斯奥术仪式高悬升空、九须张锚仰射高空魂火陨弹
        brace = window(u, 0.06, 0.22, 0.86, 0.98)
        times = [0.27, 0.52, 0.78]
        strength = 1.05
        inhale = sum(pulse(u, q - 0.10, q - 0.04, q + 0.02) for q in times)
        muzzle = sum(pulse(u, q - 0.07, q, q + 0.08) for q in times)
        kick = sum(pulse(u, q, q + 0.05, q + 0.14) for q in times)
        tilt += -18.0 * brace + 6.0 * muzzle - 9.0 * kick
        y -= 7.5 * brace - 2.6 * kick
        z += -1.2 * muzzle + 3.2 * kick
        swell += 0.07 * inhale - 0.04 * kick
        jaw = clamp(0.32 * brace + 0.45 * inhale + muzzle + 0.65 * kick)
        wake = clamp(0.90 * brace + muzzle)
        for q_t in times:
            if q_t <= u <= q_t + 0.22:
                ft = (u - q_t) / 0.22
                fx_emit(p_dict, "fx_tear_ball", (0, -4.0 - 22.0 * ft, -12.0 - 14.0 * ft), (ft * 340, ft * 220, 0),
                        1.18 * window(ft, 0.0, 0.14, 0.78, 1.0))
                fx_emit(p_dict, "fx_flash_red", (0, -6.0, -12.0), (0, u * 360, 0), 1.2 * pulse(ft, 0.0, 0.2, 0.55))
        if 0.16 <= u <= 0.94:
            fx_emit(p_dict, "fx_wail_ring", (0, -0.5, 0), (0, u * 220, 0), 1.05 * brace)
    elif cid == "r_brace":
        brace, wake, jaw = 1.15, 0.92, 0.40 + 0.12 * sin(2.0 * p)
        tilt -= 14.0
        y -= 7.2
        fx_emit(p_dict, "fx_flash_red", (0, -5.0, -12.0), (0, u * 360, 0), 0.62 + 0.22 * sin(2.0 * p))
        fx_emit(p_dict, "fx_wail_ring", (0, -0.5, 0), (0, u * 360, 0), 0.92)
    elif cid == "r_cancel":
        b = 1.0 - ramp(u, 0.12, 0.78)
        brace, wake, jaw = 0.8 * b, 0.7 * b, 0.25 * b
        y -= 2.2 * b
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        tilt, z, wake, jaw = -14.0 * snap, 4.2 * snap, snap, 0.8 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 2.5 * u) * env
        bank, yaw, wake = 16.0 * sw, 14.0 * sw, 0.5 * env
    elif cid == "death":
        fall_d = death_progress(u)
        y += 12.5 * fall_d
        tilt += 18.0 * fall_d
        swell = max(0.72, 1.0 - 0.24 * fall_d)
        jaw = 0.9 * pulse(u, 0, 0.30, 0.65)
        wake = pulse(u, 0, 0.26, 0.58)
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        y += 12.5 * fall_d
        tilt += 18.0 * fall_d
        swell = max(0.72, 1.0 - 0.24 * fall_d)
    elif cid == "recall":
        rv = window(u, 0.14, 0.34, 0.70, 0.90)
        y -= 5.5 * rv
        yaw += 360.0 * smooth(clamp((u - 0.18) / 0.60))
        howl = 0.6 * rv
        if 0.16 <= u <= 0.92:
            fx_emit(p_dict, "fx_wail_ring", (0, -0.5, 0), (0, u * 200, 0), 1.0 * window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        cry = window(u, 0.06, 0.22, 0.42, 0.52)
        boo = window(u, 0.46, 0.54, 0.78, 0.92)
        tilt += 10.0 * cry - 12.0 * boo
        swell += 0.12 * boo
        jaw, wake = boo, boo
    else:
        raise ValueError(cid)

    p_dict["body"] = [tilt, yaw, bank, x - 0.14 * bank, y, z + 0.15 * tilt, swell, 1.0 - 0.28 * (swell - 1.0), swell]
    p_dict["mouth"] = [0, 0, 0, 0, -0.38 * jaw, -0.23 * jaw, 1.0 + 0.13 * jaw, 1.0 + 0.25 * jaw, 1.0]
    p_dict["mouth_cover"] = [0, 0, 0, 0, 0.45 * jaw, 0, 1.0, max(0.035, 1.0 - 0.965 * jaw), 1.0]
    if "chain_left" in bones:
        p_dict["chain_left"] = [6.0 * sin(p - 1.27) + 10.0 * move - 12.0 * kick, 7.0 * sin(p), -5.0 * sin(p - 0.62) - 10.0 * ghost]
    for side, name in ((-1, "right"), (1, "left")):
        blink = pulse(u, 0.54, 0.59, 0.65) if cid == "idle" else 0.0
        eye = (0.22 + 0.08 * sin(p + side * 0.29)) * (1.0 - blink) + 0.68 * wake
        p_dict["lid_" + name] = [0, 0, -4.0 * side * wake, 0, -0.42 * eye, 0, 1.0, max(0.15, 1.0 - 0.80 * eye), 1.0]
        p_dict["gill_" + name] = [0, 0, side * (4.0 + 2.2 * sin(p - 0.44) + 17.0 * howl + 10.0 * inhale + 14.0 * ghost),
                                  side * (0.21 * inhale + 0.22 * howl), 0, 0]
        if "tear_" + name in bones:
            p_dict["tear_" + name] = [2.4 * sin(p - 0.54), 0, 4.0 * side * sin(p - 0.78), 0,
                                      0.35 * sin(p - 0.55) + 1.5 * howl, -0.21 * howl, 1.0, 1.0 + 0.55 * howl, 1.0]
        if "teardrop_" + name in bones:
            p_dict["teardrop_" + name] = [1.85 * sin(p - 0.88), 0, 0, 0, 0.32 * sin(p - 1.25), 0]
    for i in range(9):
        across, aft = i % 3 - 1, i // 3 - 1
        ph = p - 0.72 * aft + 0.93 * across + 0.29 * sin(i * 3.5)
        for j, tag in enumerate(("", "_mid", "_tip")):
            d = u - 0.028 * j - 0.012 * (aft + 1)
            whip = sum(pulse(d, q_t - 0.02, q_t + 0.02, q_t + 0.07) for q_t in times) * strength * (1.0 - ramp(u, 0.90, 1.0))
            wave = ph - 0.68 * j
            delay = (1.0, 0.76, 0.61)[j]
            flex = (6.0 + 2.0 * j) * sin(wave) * (1.0 - fall_d) + (10.0 - 3.0 * j) * move
            flex += delay * (14.0 * brace + aft * (22.0 * ghost - 10.0 * howl + 14.0 * brace) - 14.0 * evade - 12.0 * whip + 28.0 * fall_d)
            roll = (4.6 + 2.0 * j) * cos(wave - 0.37) * (1.0 - fall_d) - across * delay * (18.0 * ghost + 20.0 * brace)
            p_dict[f"tentacle_{i}{tag}"] = [flex, 3.6 * sin(wave + 0.8), roll]
        if f"tentacle_{i}_smoke" in bones:
            haze = 1.0 + 0.12 * sin(ph - 1.1) + 0.42 * ghost + 0.24 * howl
            p_dict[f"tentacle_{i}_smoke"] = [0, 11.0 * sin(ph), 0, 0, 0.3 * sin(ph), 0, haze, haze, haze]
    return {k: v for k, v in p_dict.items() if k in bones}


# ===========================================================================
# 42 GUARDIAN & 43 ELDER GUARDIAN (守卫者 & 远古守卫者)
# ===========================================================================
def _fish_states(elder: bool) -> tuple[list[tuple], set[str], dict[str, str]]:
    if not elder:
        st = [
            ("idle", "待机与警戒", "深海悬游 · 棱瞳扫视", 3.2, "十二根海晶尖刺随呼吸微缩微张，巨眼灵动扫视周围。", -1, "0.7 左扫|2.1 右扫眨瞳"),
            ("move", "游动与机动", "尾鳍推进", 1.05, "三节鱼尾与尾鳍依次波浪摆动推进，尖刺向后收流减阻。", -1, "0.0 尾左摆|0.525 尾右摆"),
            ("attack", "普攻与逆刺", "普攻 · 棱晶射器", 0.78, "瞳孔骤缩聚焦射出高能棱晶射线，尾鳍急摆抵消后坐。", 0.32, "0.14 聚瞳|0.32 射出光束|0.58 回稳"),
            ("q", "棱光技能", "锁定射线", 1.90, "锁定一名敌人或海晶棱镜持续照射 2 秒，第 4 段命中将其禁锢。", 0.65, "0.24 锁定|0.65 一轮|1.00 二轮|1.35 三轮|1.68 末轮禁锢"),
            ("w", "棱光技能", "海晶棱镜", 0.96, "悬稳聚瞳向前投射一颗悬浮海晶折射棱镜，可折射延长全部射线技能。", 0.38, "0.14 收刺聚瞳|0.38 投射棱镜|0.76 悬浮定标"),
            ("e", "棱光技能", "棱光切割", 0.92, "维克托式向量拖拽虹膜与尾鳍横向扫切海底光痕，延迟沿线炸裂。", 0.38, "0.16 侧转定轴|0.38 向量扫切|0.72 延迟爆裂"),
            ("r", "棱光技能", "深海聚变光束", 1.35, "维克兹式锚定扫射超粗聚变主光束，命中海晶棱镜时分叉聚焦折射。", 0.50, "0.20 十二刺锚定|0.50 主光束扫射|0.86 棱镜折射"),
            ("ready", "待机与警戒", "棱晶锁定姿", 2.2, "微缩虹膜全刺微扬，进入精准炮击警戒态。", -1, "0.55 聚瞳|1.65 稳浮"),
            ("inspect", "待机与警戒", "伸缩试刺", 2.5, "十二根尖刺沿环形依次如海浪般伸缩舒展。", 1.15, "0.55 波浪伸刺|1.35 瞳孔微旋|2.10 回稳"),
            ("glide_slow", "游动与机动", "潜流慢游", 1.55, "减速时缓慢优雅摆尾悬游，尖刺半伸戒备。", -1, "0.0 左缓摆|0.78 右缓摆"),
            ("sprint", "游动与机动", "高速巡游", 0.72, "高速追击时十二刺全数收回流线贴体，尾鳍高频推进。", -1, "0.0 急推|0.36 换向"),
            ("attack2", "普攻与逆刺", "普攻 · 侧身连射", 0.78, "侧倾身躯连发射线，移动风筝手感轻快。", 0.32, "0.14 侧倾|0.32 射光|0.58 回平"),
            ("crit", "普攻与逆刺", "暴击 · 穿晶死光", 0.96, "延长聚瞳压低后坐射出粗束暴击激光。", 0.42, "0.18 深聚|0.42 暴击穿光|0.74 卸力"),
            ("passive_quill", "普攻与逆刺", "海晶逆刺 · 反击", 0.88, "近敌来袭瞬间全身尖刺爆弹反击并削减魔抗。", 0.36, "0.14 受击缩壳|0.36 逆刺爆弹|0.68 回稳"),
            ("q_channel", "棱光技能", "棱光锁定 · 移动引导", 1.10, "四轮引导期间可边移动边锁定的持续射线循环姿。", -1, "0.0 持续引导|0.55 能量脉动"),
            ("hurt", "反应与个性", "受击", 0.60, "受创侧翻摆尾稳姿，十二尖刺应激微张。", 0.14, "0.14 受击|0.38 回稳"),
            ("stun", "反应与个性", "眩晕", 1.75, "受控失衡虹膜乱转、鱼尾无力拍打。", 0.26, "0.24 失衡|1.28 回神"),
            ("death", "反应与个性", "阵亡 · 翻肚沉底", 1.90, "尖刺尽数收回，躯壳翻肚缓缓沉落海底。", 1.15, "0.38 翻腹|1.15 沉底|1.72 静止"),
            ("respawn", "反应与个性", "复生 · 棱晶重聚上浮", 1.85, "接续阵亡末帧，尾鳍猛拍翻正上浮绽开尖刺。", 1.00, "0.40 拍尾|1.00 翻正上浮|1.64 悬稳"),
            ("recall", "反应与个性", "回城 · 棱镜悬阵", 3.00, "旋转悬升展开尖刺与棱光环，在深海微光中归返。", 1.50, "0.60 起旋|1.50 棱光成环|2.50 稳浮"),
            ("taunt", "反应与个性", "挑衅 · 虹膜瞪视炸刺", 2.20, "贴近镜头高速旋转虹膜并节奏性连炸两次尖刺示威。", 1.00, "0.45 瞪视|1.00 连炸尖刺|1.82 回稳"),
        ]
        return st, {"idle", "ready", "glide_slow", "move", "sprint", "q_channel"}, {"q_channel": "q", "passive_quill": "quill"}
    # elder_guardian (43)
    st = [
        ("idle", "待机与威压", "深海古神 · 庄严漂浮", 4.2, "巨型古神级缓慢深沉漂浮，海草冠饰与双尾鳍悠然舒展。", -1, "1.0 缓升|2.8 古眼巡视"),
        ("move", "古神巡游", "胸鳍沉稳推进", 1.65, "以宽厚胸鳍沉稳划水推进，极具深海巨兽质量感。", -1, "0.0 左鳍划水|0.825 右鳍划水"),
        ("attack", "普攻与荆棘", "普攻 · 远古棘眼重射", 1.05, "沉重慢速蓄瞳射出粗厚远古死光，伴随威严微后坐。", 0.44, "0.20 沉稳蓄瞳|0.44 棘眼重射|0.78 回稳"),
        ("q", "古神技能", "疲劳死光", 1.35, "后仰蓄力轰出贯穿直线并在末端扇形扩散的苍白死光，施加挖掘疲劳与缴械。", 0.56, "0.24 蓄能|0.56 疲劳死光爆发|1.02 扇形扩散"),
        ("w", "古神技能", "神殿礁牢", 1.30, "古眼俯视海底再猛然昂首，四周破底升起海晶神殿方墙围困敌军。", 0.52, "0.20 俯视海底|0.52 升起神殿礁牢|0.96 威压"),
        ("e", "古神技能", "深渊凝滞", 1.00, "双胸鳍与冠饰盛大展开，张开令敌方弹道与位移减速的高压子弹时间水域。", 0.42, "0.16 聚压|0.42 凝滞结界展开|0.78 稳浮"),
        ("r", "古神技能", "沧溟漩眼", 2.15, "古瞳死锁中心旋转引动深海漩涡，连续三轮强力将敌军拽向中心。", 0.80, "0.32 聚漩|0.80 一轮拽引|1.30 二轮|1.78 三轮爆发"),
        ("ready", "待机与威压", "古瞳锁敌", 2.8, "双眉沉压、冠饰微扬，威严凝视前方战场。", -1, "0.7 压眉|2.1 吐息"),
        ("inspect", "待机与威压", "古海环视", 3.2, "缓慢转瞳环视神殿领地，海草与双尾鳍优雅飘荡。", 1.45, "0.70 左瞰|1.75 右瞰|2.65 回正"),
        ("glide_slow", "古神巡游", "深渊静浮", 2.10, "近乎凝滞的庄严静浮巡游，突显远古神殿主宰气场。", -1, "0.0 静浮|1.05 缓沉"),
        ("sprint", "古神巡游", "潮汐压进", 1.15, "加速压阵时双鳍大弧度发力推进，尖刺斜收破浪。", -1, "0.0 破浪|0.575 续推"),
        ("attack2", "普攻与荆棘", "普攻 · 侧鳍聚射", 1.05, "微倾巨躯由侧面角度稳重发炮。", 0.44, "0.20 侧蓄|0.44 重射|0.78 回正"),
        ("crit", "普攻与荆棘", "暴击 · 远古裁决光", 1.25, "眉甲大皱冠饰高升，轰出高威古神激光。", 0.52, "0.22 冠升蓄能|0.52 裁决重射|0.94 卸力"),
        ("passive_spines", "普攻与荆棘", "古海荆棘 · 棘甲压制", 1.05, "受击瞬间十二根巨刺与冠饰齐张震慑攻击者。", 0.42, "0.18 蓄壳|0.42 荆棘反压|0.82 回稳"),
        ("hurt", "反应与个性", "受击 · 沉稳抗震", 0.72, "庞大身躯受击仅轻微沉晃，眉骨紧锁威严不减。", 0.16, "0.16 受震|0.44 回稳"),
        ("stun", "反应与个性", "眩晕 · 巨躯缓晃", 1.95, "受控时缓慢左右倾晃，冠饰低垂。", 0.30, "0.26 失衡|1.42 回神"),
        ("death", "反应与个性", "阵亡 · 古神沉渊", 2.25, "双鳍垂落、冠饰熄灭，巨躯庄严翻倾沉入海底。", 1.38, "0.48 倾侧|1.38 沉渊落定|2.02 静止"),
        ("respawn", "反应与个性", "复生 · 神殿苏醒", 2.15, "接续阵亡末帧，古眼重新亮起，胸鳍拍潮威严升起。", 1.15, "0.48 苏醒|1.15 拍潮升起|1.88 悬稳"),
        ("recall", "反应与个性", "回城 · 神殿潮旋", 3.30, "催动深海漩流环绕巨躯，双鳍展抱归返古神殿。", 1.65, "0.65 召潮|1.65 神殿潮旋|2.75 稳浮"),
        ("taunt", "反应与个性", "挑衅 · 远古凝视恐吓", 2.50, "古瞳骤然前逼放大，伴随冠饰暴涨发出深海低鸣威慑！", 1.15, "0.50 冠饰暴涨|1.15 古瞳凝视|2.05 回稳"),
    ]
    return st, {"idle", "ready", "glide_slow", "move", "sprint"}, {"passive_spines": "spines"}


def _fish_equip(elder: bool, bones: dict) -> None:
    if not elder:
        add_flash(bones, "fx_flash_main", "#e6ffff", "#4ce6e0cc", radius=3.2, parent="body")
        add_burst(bones, "fx_burst", "#fff2c2", "#ff8442cc", radius=4.8, parent="body")
        add_beam(bones, "fx_beam", "#fff6d6", "#ff6c38cc", length=28.0, width=1.6, parent="head")
        add_beam(bones, "fx_beam_b", "#d9ffff", "#3ee6d8cc", length=22.0, width=1.3, parent="head")
        add_ring(bones, "fx_shockwave", "#84fff2bb", "#2b9e96cc", radius=12.0, segs=10, thick=1.1, height=0.5, parent="body")
    else:
        add_flash(bones, "fx_flash_main", "#e2fff8", "#6ed4d4cc", radius=4.4, parent="body")
        add_burst(bones, "fx_burst", "#f0fff8", "#74d4c8cc", radius=6.4, parent="body")
        add_beam(bones, "fx_beam", "#e4ffff", "#78c8d8cc", length=34.0, width=2.4, parent="eye")
        add_ring(bones, "fx_vortex", "#9cf2ffbb", "#3e8aa8cc", radius=18.0, segs=10, thick=1.5, height=0.6, parent="root")
        for i in range(4):
            add_pillar(bones, f"fx_reef_{i}", "#4a7878", "#96e0d4", width=3.2, height=15.0, parent="root")


def _fish_pose(elder: bool, bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p: dict = {}
    init_fx(bones, p)
    is_loop = cid in ("idle", "ready", "glide_slow", "move", "sprint", "q_channel")
    swim = cid in ("glide_slow", "move", "sprint")
    swim_k = 0.55 if cid == "glide_slow" else 1.38 if cid == "sprint" else 1.0 if cid == "move" else 0.0
    cycle = tau * u if is_loop else 0.0
    size = 1.62 if elder else 1.0
    wave = sin(cycle)
    surge = sin(2.0 * cycle - 0.35)
    pitch = (-1.5 if elder else -3.0) + (2.2 * surge * swim_k if swim else 1.6 * wave)
    yaw = (6.0 * swim_k if swim else 2.6) * wave
    roll = (7.2 * swim_k if swim else 2.2) * sin(cycle - 0.8)
    x = (0.68 * swim_k if swim else 0.22) * wave
    y = -2.8 + (0.44 * surge * swim_k if swim else 0.85 * sin(cycle - 0.55))
    z = -0.60 * surge * swim_k if swim else 0.34 * sin(2.0 * cycle)
    sweep = (15.5 * max(0.6, swim_k)) if swim else 7.5
    fin = (16.0 * swim_k * sin(2.0 * cycle - 0.7)) if swim else 9.0 * sin(cycle - 0.4)
    spikes = (0.72 if cid == "sprint" else 0.80 if swim else 1.0) + 0.055 * wave
    eye_x, eye_y, acuity, twist, glare, crest = 0.18 * wave, 0.14 * sin(2.0 * cycle), 1.0, 0.0, 0.0, 0.0
    tail_arc = tail_kick = side = ripple = snap = fall_d = 0.0

    if cid == "idle":
        eye_x += 0.82 * window(u, 0.12, 0.18, 0.28, 0.40) - 0.60 * window(u, 0.56, 0.62, 0.78, 0.90)
        acuity -= 0.52 * pulse(u, 0.68, 0.72, 0.76)
    elif cid == "ready":
        acuity, glare, spikes = 0.72, 0.55, 1.15
    elif cid == "inspect":
        m = window(u, 0.12, 0.30, 0.70, 0.88)
        ripple, eye_x, crest = 0.45 * m, 0.9 * sin(tau * u) * m, 0.6 * m
    elif swim:
        pass
    elif cid in ("attack", "attack2", "crit"):
        big = cid == "crit"
        gather, strike, recoil = pulse(u, 0, 0.28, 0.42), pulse(u, 0.28, 0.42, 0.64), pulse(u, 0.42, 0.56, 0.90)
        pitch += (7.0 if elder else 5.0) * gather - 7.5 * strike
        yaw += (10.0 if cid == "attack2" else -6.0 if elder else 8.0) * gather
        roll += (12.0 if cid == "attack2" else 9.0 if elder else -8.0) * gather
        z += 0.9 * gather - 1.4 * strike + 1.9 * recoil
        acuity += 0.38 * gather - 0.58 * strike
        glare = (0.8 * gather + strike) * (1.25 if big else 1.0)
        spikes += -0.22 * gather + 0.40 * strike
        tail_arc = 10.0 * gather - 15.0 * recoil
        crest = gather + 0.4 * strike
        if 0.34 <= u <= 0.66:
            fx_emit(p, "fx_beam", (0, 0, -4.0), (0, 0, 0), (1.15 if big else 0.78) * pulse(u, 0.34, 0.44, 0.66))
    elif cid in ("passive_quill", "passive_spines"):
        gather, burst = pulse(u, 0, 0.22, 0.36), pulse(u, 0.26, 0.42, 0.82)
        spikes += -0.45 * gather + 0.95 * burst
        ripple, crest = 0.4 * burst, 0.9 * burst
        if 0.30 <= u <= 0.78:
            fx_emit(p, "fx_flash_main", (0, 15.0 if not elder else -2.0, 0), (0, u * 260, 0), 1.1 * burst)
    elif not elder and cid in ("q", "q_channel"):
        if cid == "q":
            hold = window(u, 0.04, 0.24, 0.88, 0.98)
            hits = (0.34, 0.52, 0.70, 0.88)
            pul = sum(pulse(u, h - 0.06, h, h + 0.08) for h in hits)
            pitch += 3.0 * hold - 2.2 * pul
            z += -1.3 * hold + 0.8 * pul
            glare, twist = hold + 0.35 * pul, 19.0 * hold - 18.0 * pul
            spikes += 0.32 * pul
            if 0.20 <= u <= 0.94:
                fx_emit(p, "fx_beam", (0, 0, -4.0), (0, 0, 0), (0.85 + 0.45 * pul) * hold)
        else:
            glare, spikes, twist = 0.95, 1.18 + 0.15 * sin(2.0 * cycle), 14.0 * sin(cycle)
            fx_emit(p, "fx_beam", (0, 0, -4.0), (0, 0, 0), 0.95 + 0.2 * sin(2.0 * cycle))
    elif not elder and cid == "w":
        # 海晶棱镜：原地稳浮收刺聚瞳，向前投射悬浮折射棱镜（不再后撤）
        gather, cast_p = pulse(u, 0, 0.24, 0.38), window(u, 0.26, 0.42, 0.78, 0.96)
        pitch += 10.0 * gather - 6.0 * cast_p
        y += 0.8 * gather - 1.8 * cast_p
        z += 1.4 * gather - 2.0 * pulse(u, 0.26, 0.38, 0.62)
        glare = pulse(u, 0.22, 0.38, 0.62) + 0.65 * gather
        twist = 42.0 * cast_p
        spikes += -0.40 * gather + 0.65 * cast_p
        if 0.28 <= u <= 0.94:
            dist = smooth(clamp((u - 0.28) / 0.24))
            fx_emit(p, "fx_flash_main", (0, 15.0 - 2.0 * dist, -6.0 - 14.0 * dist), (0, u * 320, 0),
                    1.25 * window(u, 0.28, 0.38, 0.82, 0.94))
            fx_emit(p, "fx_shockwave", (0, 14.0, -6.0 - 14.0 * dist), (0, -u * 220, 0),
                    0.72 * dist * window(u, 0.34, 0.48, 0.82, 0.94))
    elif not elder and cid == "e":
        # 棱光切割：维克托式横向向量拖拽扫切，随后沿线延迟炸裂
        gather = pulse(u, 0, 0.22, 0.36)
        sweep_t = smooth(clamp((u - 0.24) / 0.36))
        sweep_on = window(u, 0.20, 0.32, 0.62, 0.86)
        det = pulse(u, 0.64, 0.74, 0.94)
        yaw += (-26.0 + 52.0 * sweep_t) * sweep_on
        roll += (-16.0 + 32.0 * sweep_t) * sweep_on
        pitch += 7.0 * gather + 4.0 * sweep_on - 5.0 * det
        eye_x += (-1.0 + 2.0 * sweep_t) * sweep_on
        glare = 0.85 * sweep_on + det
        spikes += -0.35 * gather + 0.48 * sweep_on + 0.60 * det
        if 0.26 <= u <= 0.72:
            fx_emit(p, "fx_beam_b", (-9.0 + 18.0 * sweep_t, 0, -12.0), (0, 26.0 - 52.0 * sweep_t, 0),
                    1.05 * window(u, 0.26, 0.34, 0.60, 0.72))
        if 0.64 <= u <= 0.94:
            fx_emit(p, "fx_burst", (0, 14.0, -16.0), (0, u * 300, 0), 1.3 * det)
    elif not elder and cid == "r":
        # 深海聚变光束：维克兹式锚定宽幅扫射 + 折射分支光束
        gather, beam = pulse(u, 0, 0.24, 0.38), window(u, 0.14, 0.34, 0.82, 0.96)
        pan = sin(pi * clamp((u - 0.26) / 0.62) * 2.0 - pi * 0.5)
        pitch += -12.0 * gather + 5.0 * beam
        yaw += 24.0 * pan * beam
        roll += -26.0 * gather - 18.0 * pan * beam
        eye_x += 0.95 * pan * beam
        twist = 48.0 * gather + 115.0 * beam
        glare, spikes = 1.25 * beam + 0.4 * gather, spikes + 0.68 * beam - 0.3 * gather
        if 0.30 <= u <= 0.94:
            fx_emit(p, "fx_beam", (0, 0, -4.0), (0, 20.0 * pan, 0), 1.45 * beam, (1.4, 1.4, 1.15))
            fx_emit(p, "fx_beam_b", (0, 0, -18.0), (0, -34.0 * pan + 18.0, 0), 1.1 * beam)
    elif elder and cid == "q":
        gather, strike, fan_p = pulse(u, 0, 0.28, 0.42), pulse(u, 0.30, 0.44, 0.68), pulse(u, 0.44, 0.64, 0.94)
        pitch += -13.0 * gather + 6.0 * strike
        roll += 13.0 * gather
        z += 2.0 * gather - 2.0 * strike
        spikes += -0.32 * gather + 0.25 * strike + 0.45 * fan_p
        glare, crest = gather + 0.9 * strike, gather + 0.8 * fan_p
        if 0.34 <= u <= 0.86:
            fx_emit(p, "fx_beam", (0, 0, -6.0), (0, 0, 0), 1.35 * window(u, 0.34, 0.44, 0.72, 0.86))
    elif elder and cid == "w":
        gather, lift = pulse(u, 0, 0.26, 0.40), pulse(u, 0.28, 0.48, 0.92)
        pitch += 15.0 * gather - 12.0 * lift
        y += 0.9 * gather - 3.4 * lift
        crest, glare = 1.35 * lift, 0.7 * lift
        if 0.34 <= u <= 0.94:
            rk = window(u, 0.34, 0.48, 0.80, 0.94)
            for i in range(4):
                ang = i * tau / 4.0 + 0.78
                fx_emit(p, f"fx_reef_{i}", (cos(ang) * 18.0, 0.0, -14.0 + sin(ang) * 18.0),
                        (0, degrees(ang), 0), rk, (1.0, max(0.05, rk), 1.0))
    elif elder and cid == "e":
        # 深渊凝滞：子弹时间深海结界，胸鳍盛大展开并推开缓流光穹
        gather, spread = pulse(u, 0, 0.24, 0.38), window(u, 0.24, 0.42, 0.72, 0.96)
        pitch += 7.0 * gather - 7.0 * spread
        y -= 2.2 * spread
        fin += -22.0 * gather + 44.0 * spread
        crest, spikes, glare = 1.25 * spread, spikes + 0.45 * spread, 0.85 * spread
        if 0.28 <= u <= 0.92:
            fx_emit(p, "fx_vortex", (0, -0.5, -10.0), (0, u * 110, 0), 1.18 * spread)
            fx_emit(p, "fx_flash_main", (0, -3.5, 0), (0, u * 180, 0), 1.2 * spread)
    elif elder and cid == "r":
        ch = window(u, 0.04, 0.28, 0.86, 0.98)
        pul = sum(pulse(u, h - 0.10, h, h + 0.11) for h in (0.38, 0.62, 0.84))
        wh = tau * (u - 0.36) / 0.48
        x += 0.95 * ch * sin(wh)
        y -= ch * 2.3 + pul * 1.1
        z += 0.65 * ch * cos(wh) - 1.2 * pul
        roll += 24.0 * ch * cos(wh)
        yaw += 12.0 * ch * sin(wh)
        glare, crest, ripple = 0.95 * ch, ch, 0.25 * ch
        if 0.24 <= u <= 0.94:
            fx_emit(p, "fx_vortex", (0, -0.5, -14.0), (0, u * 360, 0), ch * (0.85 + 0.3 * pul))
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        roll, z, spikes = 18.0 * snap, 3.6 * snap, spikes + 0.45 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 2.5 * u) * env
        roll, yaw, twist = 18.0 * sw, 14.0 * sw, 45.0 * sw
    elif cid == "death":
        fall_d = death_progress(u)
        roll, y, spikes = 175.0 * fall_d, 11.0 * fall_d, max(0.38, 1.0 - 0.60 * fall_d)
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        roll, y, spikes = 175.0 * fall_d, 11.0 * fall_d, max(0.38, 1.0 - 0.60 * fall_d)
    elif cid == "recall":
        rv = window(u, 0.14, 0.34, 0.70, 0.90)
        y -= 4.5 * rv
        yaw += 360.0 * smooth(clamp((u - 0.18) / 0.60))
        glare, crest = rv, rv
        if 0.18 <= u <= 0.90:
            rk = "fx_vortex" if elder else "fx_shockwave"
            fx_emit(p, rk, (0, -0.5 if elder else 15.0, 0), (0, u * 240, 0), 1.05 * window(u, 0.18, 0.32, 0.78, 0.90))
    elif cid == "taunt":
        rv = window(u, 0.12, 0.30, 0.66, 0.88)
        z -= 3.5 * rv
        glare, crest = 1.2 * rv, 1.2 * rv
        spikes += 0.6 * abs(sin(tau * 3.0 * u)) * rv
        twist = 90.0 * sin(tau * 2.0 * u) * rv
    else:
        raise ValueError(f"{'elder_' if elder else ''}guardian/{cid}")

    center = (0, -2.38, 0) if elder else (0, 15.55, -0.7)
    p["body"] = _buoy(center, pitch, yaw, roll, x * size, y * size, z * size)
    p["iris"] = [0, 0, twist - roll * 0.54, eye_x, eye_y, -0.24 * glare, max(0.24, acuity), 0.91 + 0.06 * glare, 1.0]
    p["eye" if elder else "head"] = [0, 0, 0, 0, 0, -0.22 * glare]
    if elder:
        for s, name in ((-1, "right"), (1, "left")):
            p["brow_" + name] = [0, 0, -s * 5.3 * glare, 0, 0.37 * glare, -0.34 * glare]
            p["fin_" + name] = [6.0 * wave, -s * 6.0 * surge, -s * fin + side]
            p["weed_" + name] = [12.0 * sin(cycle - 1.0) + 0.4 * tail_arc, 0, -0.5 * roll + 6.0 * surge]
        p["weed_front"] = [11.0 * wave - 0.65 * pitch, -0.29 * yaw, -1.4 * sin(cycle - 0.5)]
        for i in range(3):
            if f"diadem_{i}" in bones:
                p[f"diadem_{i}"] = [0, 0, (i - 1) * 19.0 * crest, 0, -(1.5 - 0.41 * abs(i - 1)) * crest, 0]
    for s, name in ((-1, "right"), (1, "left")):
        if "sail_" + name in bones:
            p["sail_" + name] = [-0.4 * fin, s * (10.0 * surge - 0.4 * fin), -s * fin * (0.36 if elder else 1.0) + 0.56 * side]
    for i in range(4):
        a = cycle - 0.76 * i
        shake = (sweep * (0.86 + i * 0.13) * sin(a + 0.68) * (1.0 - fall_d) + tail_kick * (1.0 - 0.22 * i))
        arc_t = 2.7 * sin(a - 0.44) + tail_arc * (0.68 - 0.16 * i)
        if i == 0:
            arc_t += (0.0 if elder else 10.0) + max(0.0, -pitch) * 0.71
        if i < 3:
            p[f"tail_{i}"] = ([arc_t + (22.0 if i == 0 else 0.0), 0.1 * shake, -shake] if elder else [arc_t, shake, 2.0 * sin(a)])
        elif elder:
            for s, name in ((-1, "right"), (1, "left")):
                p["tail_fin_" + name] = [s * shake * 0.78, arc_t, s * (6.0 * surge - 0.32 * fin)]
        else:
            p["tail_fin"] = [arc_t, 0.66 * shake, 6.0 * sin(a)]
    for i in range(12):
        bone = f"spike_{i:02}"
        if bone not in bones:
            continue
        ox, oy, oz = bones[bone]["offset"]
        bearing = atan2(oy - center[1], ox)
        cresting = ripple * sin(bearing - 2.0 * tau * u) + (0.29 * snap if i < 8 else 0.0)
        local = max(0.38, spikes + cresting)
        p[bone] = [3.0 * sin(cycle - oz * 0.1) * (1.0 - local), 0, 9.0 * cresting, 0, 0, 0,
                   1.0 + 0.11 * (local - 1.0), local, 1.0 + 0.11 * (local - 1.0)]
    return {k: v for k, v in p.items() if k in bones}


# ===========================================================================
# 44 WITHER (凋零) — 22 clips
# ===========================================================================
WI_STATES = [
    ("idle", "待机与冥威", "三首独立巡视 · 星核脉动", 3.4, "中、左、右三颗头颅以错相独立扫视，七节脊骨尾轻柔起伏。", -1, "0.85 左首侧视|2.1 右首回望"),
    ("move", "悬浮与升华", "恶魔悬浮推进", 1.15, "前倾 13° 悬浮推进，战袍与锁链向后飘荡、脊骨尾随行。", -1, "0.0 前倾推浮|0.575 尾波回荡"),
    ("attack", "普攻与蚀魂", "普攻 · 中首凋骨射", 0.80, "中央头颅微微回缩蓄力，张颌向前甩射黑色凋零之颅。", 0.34, "0.14 蓄颌|0.34 射出黑颅|0.60 回稳"),
    ("q", "三首技能", "破障蓝颅", 0.96, "中首深仰蓄能、星核闪亮，轰出可二段提前引爆的高爆蓝色黑颅。", 0.40, "0.18 蓄颈聚核|0.40 发射蓝颅|0.72 后坐回稳"),
    ("w", "三首技能", "摄魂渊眼", 1.25, "左右副首齐向中央凝望，星核骤缩再爆发聚拢沉默暗影渊眼。", 0.50, "0.22 三首聚焦|0.50 渊眼塌缩沉默|0.94 平息"),
    ("e", "三首技能", "白骨护铠", 0.95, "双肩骨甲猛然向前合拢护住胸核，展开旋转白骨风暴护盾。", 0.38, "0.16 骨甲合拢|0.38 白骨护铠展开|0.76 回展"),
    ("r", "三首技能", "凋零升华", 2.05, "斯维因恶魔升华式悬升，左右副首大张外展开启黑日领域持续汲魂。", 0.68, "0.24 蓄势悬升|0.68 黑日领域展开|1.52 汲魂脉动"),
    ("ready", "待机与冥威", "三首临战", 2.4, "三首同时锁紧正前、星核剧烈鼓动，准备施放黑颅。", -1, "0.6 聚威|1.8 吐息"),
    ("inspect", "待机与冥威", "三首低语", 2.8, "左右两副首向中央主首偏转仿佛窃窃低语，脊骨轻摇。", 1.25, "0.60 左首低语|1.40 右首应和|2.30 回正"),
    ("glide_slow", "悬浮与升华", "冥王缓浮", 1.65, "减速时缓慢庄严漂浮，三首缓慢扫视全场。", -1, "0.0 缓升|0.82 缓沉"),
    ("sprint", "悬浮与升华", "葬魂疾掠", 0.78, "高速追击时大幅前倾、锁链与七节尾脊笔直后曳。", -1, "0.0 疾浮|0.39 续推"),
    ("attack2", "普攻与蚀魂", "普攻 · 侧首交替射", 0.80, "左右副首错开半拍探前吐弹，彰显三首独立控制。", 0.34, "0.14 左首蓄|0.34 副首连射|0.60 回稳"),
    ("crit", "普攻与蚀魂", "暴击 · 蓝焰重颅", 1.00, "中首与星核同步暴亮，轰出破甲重型蓝焰凋零颅。", 0.42, "0.18 蓝核蓄能|0.42 蓝颅暴击|0.76 卸力"),
    ("passive_armor", "普攻与蚀魂", "凋零蚀魂 · 汲魂回血", 1.05, "附近凋零伤害触发时星核猛亮，黑雾回流回复生命。", 0.44, "0.18 蚀魂共鸣|0.44 汲魂回血|0.82 平息"),
    ("q_chorus", "三首技能", "三首齐射 · 合唱形态", 1.05, "葬魂曲期间的强化 Q：三颗头颅同步外展再向一点齐射三枚黑颅！", 0.42, "0.18 三首同步蓄颌|0.42 三颅齐射会聚|0.78 后坐"),
    ("r_choir_loop", "三首技能", "三首合唱 · 持续威压", 1.40, "葬魂曲开启期间三首张开悬浮合唱、星核炽亮循环态。", -1, "0.0 三首合唱|0.70 魂浪脉动"),
    ("hurt", "反应与个性", "受击 · 三首震颤", 0.65, "受击时主首后仰，两副首惊怒侧望锁向伤源。", 0.14, "0.14 受击|0.40 稳浮"),
    ("stun", "反应与个性", "眩晕 · 三首失序", 1.85, "三颗头颅各自反向晃动失衡，锁链与尾脊紊乱摆动。", 0.28, "0.25 失衡|1.34 回神"),
    ("death", "反应与个性", "阵亡 · 星核熄灭崩落", 2.10, "星核收缩熄灭，三首无力垂落、骨躯向后仰坠地面。", 1.28, "0.42 熄核|1.28 骨躯崩落|1.88 静止"),
    ("respawn", "反应与个性", "复生 · 下界之星重燃", 2.00, "接续阵亡末帧，星核骤燃重新托起三首与骨躯升空。", 1.10, "0.44 星核重燃|1.10 三首复升|1.78 悬稳"),
    ("recall", "反应与个性", "回城 · 冥王升座", 3.20, "三首合鸣旋升、焦骨护环绕身，在暗影星芒中归返。", 1.60, "0.62 召环|1.60 三首升座|2.68 稳浮"),
    ("taunt", "反应与个性", "挑衅 · 三首齐笑咆哮", 2.35, "三颗头颅依次张颌齐声狂笑，星核剧烈明灭示威。", 1.10, "0.48 副首起笑|1.10 三首齐哮|1.95 收威"),
]
WI_LOOPS = {"idle", "ready", "glide_slow", "move", "sprint", "r_choir_loop"}
WI_SKILLS = {"q_chorus": "chorus_skull", "r_choir_loop": "r", "passive_armor": "armor"}


def _wi_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_void", "#e8d6ff", "#7838f0cc", radius=3.6, parent="body")
    add_burst(bones, "fx_burst", "#f2e0ff", "#5c2cc4cc", radius=5.6, parent="body")
    add_orb(bones, "fx_skull_c", "#2d2838", "#7cf0ffdd", radius=2.6, parent="body")
    add_orb(bones, "fx_skull_l", "#282433", "#a278ffdd", radius=2.2, parent="body")
    add_orb(bones, "fx_skull_r", "#282433", "#a278ffdd", radius=2.2, parent="body")
    add_ring(bones, "fx_vortex", "#8d58f2bb", "#2b164ecc", radius=13.5, segs=10, thick=1.3, height=0.6, parent="root")
    add_ring(bones, "fx_bone_shield", "#e8e4d8cc", "#86a8c4cc", radius=10.5, segs=8, thick=1.2, height=1.2, parent="body")


def _wi_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p_dict: dict = {}
    init_fx(bones, p_dict)
    is_loop = cid in WI_LOOPS
    p = tau * u if is_loop else 0.6 * sin(tau * u)
    move = 1.0 if cid == "move" else 1.45 if cid == "sprint" else 0.55 if cid == "glide_slow" else 0.0
    bow = strike = recoil = spit = channel = hum = opened = implosion = gate = armor = fall_d = 0.0
    chorus_fire = False

    if cid == "idle":
        pass
    elif cid == "ready":
        channel, spread_bias = 0.28, 0.0
    elif cid == "inspect":
        m = window(u, 0.14, 0.34, 0.70, 0.88)
        implosion = 0.65 * m
    elif cid in ("glide_slow", "move", "sprint"):
        pass
    elif cid in ("attack", "attack2", "crit", "q", "q_chorus"):
        chorus_fire = cid == "q_chorus"
        big = cid in ("q", "crit", "q_chorus")
        bow, strike, recoil = pulse(u, 0, 0.26, 0.42), pulse(u, 0.24, 0.42, 0.64), pulse(u, 0.42, 0.58, 0.90)
        spit = 1.25 if big else 0.72
        if chorus_fire:
            channel = 0.75 * window(u, 0.06, 0.24, 0.72, 0.94)
        if 0.36 <= u <= 0.84:
            ft = (u - 0.36) / 0.48
            sz = (1.15 if big else 0.8) * window(u, 0.36, 0.42, 0.76, 0.84)
            fx_emit(p_dict, "fx_skull_c", (0, -2.0, -10.0 - 24.0 * ft), (0, ft * 300, 0), sz)
            if chorus_fire:
                fx_emit(p_dict, "fx_skull_l", (9.0 * (1.0 - 0.75 * ft), -1.0, -9.0 - 24.0 * ft), (0, ft * 300, 0), sz)
                fx_emit(p_dict, "fx_skull_r", (-9.0 * (1.0 - 0.75 * ft), -1.0, -9.0 - 24.0 * ft), (0, -ft * 300, 0), sz)
            if cid == "attack2":
                fx_emit(p_dict, "fx_skull_l", (7.0, -1.0, -10.0 - 22.0 * ft), (0, ft * 260, 0), sz * 0.9)
    elif cid == "passive_armor":
        ev = window(u, 0.14, 0.36, 0.72, 0.90)
        channel = 0.45 * ev
        if 0.20 <= u <= 0.84:
            fx_emit(p_dict, "fx_flash_void", (0, 2.0, -2.0), (0, u * 300, 0), 1.2 * ev)
    elif cid == "w":
        opened = pulse(u, 0.04, 0.26, 0.46)
        implosion = pulse(u, 0.28, 0.44, 0.76)
        if 0.32 <= u <= 0.90:
            fx_emit(p_dict, "fx_vortex", (0, -0.5, -18.0), (0, u * 320, 0), 1.15 * window(u, 0.32, 0.46, 0.76, 0.90))
            fx_emit(p_dict, "fx_burst", (0, 2.0, -18.0), (0, u * 240, 0), 1.1 * pulse(u, 0.36, 0.46, 0.68))
    elif cid == "e":
        bow = pulse(u, 0, 0.24, 0.40)
        gate = window(u, 0.16, 0.38, 0.68, 0.94)
        armor = bow
        if 0.22 <= u <= 0.90:
            fx_emit(p_dict, "fx_bone_shield", (0, 4.0, 0), (0, u * 240, 0), 1.05 * gate)
    elif cid == "r":
        bow = pulse(u, 0, 0.24, 0.38)
        channel = window(u, 0.20, 0.38, 0.82, 0.96)
        hum = channel * sin((u - 0.38) * tau * 5.0)
        if 0.26 <= u <= 0.94:
            fx_emit(p_dict, "fx_vortex", (0, -0.5, 0), (0, u * 360, 0), 1.25 * channel)
            fx_emit(p_dict, "fx_flash_void", (0, 2.0, 0), (0, -u * 360, 0), 1.35 * channel)
    elif cid == "r_choir_loop":
        channel = 0.92
        hum = 0.45 * sin(2.0 * p)
        fx_emit(p_dict, "fx_vortex", (0, -0.5, 0), (0, u * 360, 0), 1.15)
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        bow, recoil = snap, snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        hum = 1.6 * sin(tau * 3.0 * u) * env
    elif cid == "death":
        fall_d = death_progress(u)
    elif cid == "respawn":
        fall_d = respawn_progress(u)
    elif cid == "recall":
        rv = window(u, 0.14, 0.34, 0.72, 0.90)
        channel = 0.8 * rv
        if 0.16 <= u <= 0.92:
            fx_emit(p_dict, "fx_bone_shield", (0, 4.0, 0), (0, u * 360, 0), 1.05 * rv)
    elif cid == "taunt":
        rv = window(u, 0.14, 0.32, 0.68, 0.88)
        channel, hum = 0.85 * rv, 0.8 * sin(tau * 5.0 * u) * rv
    else:
        raise ValueError(cid)

    spread = 7.4 * channel + 0.56 * hum + 2.7 * opened - 0.6 * implosion
    pitch = (1.4 * sin(p + 0.3) + 13.0 * move - 9.0 * bow * spit + 8.0 * strike * spit - 5.0 * recoil * spit
             + 11.0 * implosion - 5.0 * opened - 9.0 * channel + 7.0 * gate - 74.0 * fall_d)
    yaw = 3.2 * sin(p) + 12.0 * opened - 4.0 * implosion + (360.0 * smooth(clamp((u - 0.18) / 0.60)) if cid == "recall" else 0.0)
    roll = (2.0 + move * 2.0) * sin(p - 0.6) + 2.4 * hum + 16.0 * fall_d
    lift = (1.1 + move * 0.5) * sin(p) + 7.2 * channel + 0.6 * hum + 1.5 * opened - 12.0 * fall_d
    p_dict["body"] = [pitch, yaw, roll, 0.42 * sin(p - 0.2), -2.8 - lift + 0.8 * gate,
                      (1.5 * bow - 2.2 * strike + 1.1 * recoil) * spit + 1.1 * implosion - 0.85 * gate]
    p_dict["head"] = [-0.74 * pitch + 13.0 * bow * spit - 8.0 * strike * spit - 18.0 * channel + 3.0 * hum + 10.0 * implosion + 8.0 * gate,
                      -0.74 * yaw, -0.6 * roll,
                      0, -0.95 * channel - 0.55 * bow * spit, (1.4 * bow - 2.6 * strike + 0.6 * recoil) * spit - 1.1 * channel]
    p_dict["jaw"] = [2.0 + sin(2.0 * p) + spit * (31.0 * strike + 9.0 * bow) + 14.0 * opened + 26.0 * channel + 4.0 * hum, 0, 0]
    if "tabard_front" in bones:
        p_dict["tabard_front"] = [10.0 * move + 4.0 * sin(p - 0.95) - 8.0 * gate + 7.0 * recoil, 0, 2.0 * sin(p - 1.35)]
    if "tabard_back" in bones:
        p_dict["tabard_back"] = [18.0 * move + 5.0 * sin(p - 1.2) + 7.0 * gate + 14.0 * channel, 0, 4.0 * sin(p - 1.55)]
    flare = max(0.25, 1.0 + 0.045 * sin(2.0 * p) + 0.52 * channel + 0.16 * hum + 0.42 * implosion + 0.30 * gate - 0.72 * fall_d)
    p_dict["star_core"] = [0, 8.0 * sin(p), 13.0 * channel, 0, 0, -0.5 * gate, flare, flare, flare]
    for side, name in ((-1, "right"), (1, "left")):
        glance = sin(p + side * 1.25)
        lag = (1.0 if side == 1 else 0.68) * (bow - recoil)
        p_dict["head_" + name] = [
            -0.58 * pitch + 3.7 * glance - 11.0 * channel + 4.0 * hum * side + 9.0 * implosion - 3.0 * gate,
            -0.5 * yaw + side * (6.0 * glance + 14.0 * channel + 31.0 * implosion - 14.0 * opened + 11.0 * gate),
            -0.62 * roll + side * (3.0 * sin(p + 0.25) + 6.0 * opened + 7.0 * channel - 7.0 * gate),
            side * (0.62 + spread + 0.5 * glance),
            -0.84 + 0.5 * glance - 3.4 * channel - 0.6 * hum * side - 1.4 * gate - 0.62 * opened,
            0.6 * move + lag * spit - 1.4 * implosion - 1.1 * channel + 0.8 * gate,
        ]
        p_dict["jaw_" + name] = [2.5 + 1.9 * glance + 7.0 * opened + 12.0 * implosion + 24.0 * channel + (28.0 * strike if chorus_fire else 0.0), 0, 0]
        p_dict["mantle_" + name] = [3.0 * sin(p + 0.6) - 15.0 * gate, side * (25.0 * gate - 9.0 * armor),
                                    side * (9.0 * channel - 12.0 * armor - 15.0 * gate + 2.5 * glance),
                                    side * (1.1 * channel + 1.45 * armor - 1.1 * gate), -1.1 * gate, -4.1 * gate]
        if "chain_" + name in bones:
            p_dict["chain_" + name] = [6.0 * sin(p - 0.91) + 8.0 * move - 10.0 * gate, 5.0 * glance, side * (-4.0 - 10.0 * channel)]
    for i in range(7):
        if f"tail_{i}" in bones:
            p_dict[f"tail_{i}"] = [
                1.8 * sin(p - 0.41 * i) * (1.0 - fall_d) + (8.0 - 0.76 * i) * move + 5.0 * channel,
                2.1 * sin(p - 0.55 * i), (3.1 + 0.33 * i) * sin(p - 0.55 * i - 0.6) + 1.8 * hum,
            ]
    return {k: v for k, v in p_dict.items() if k in bones}


# ===========================================================================
# 45 ZOMBIE NAUTILUS (僵尸鹦鹉螺) — 20 clips
# ===========================================================================
ZN_STATES = [
    ("idle", "待机与浮游", "深海悬螺 · 触须舒卷", 3.6, "巨型螺旋壳随洋流轻摇，六条三节触须独立波浪舒卷。", -1, "0.9 吸流|2.4 吐流轻浮"),
    ("move", "喷水与游动", "喷水脉冲滑行", 1.35, "头足类典型的慢吸快喷喷水推进循环，双鳍辅以滑翔。", -1, "0.22 吸流蓄压|0.48 喷水滑行"),
    ("attack", "普攻与重锚", "普攻 · 镇海重锚右挥", 0.85, "旋壳发力带动触须挥舞锈蚀重锚横扫近身敌人并当场禁锢。", 0.36, "0.16 旋壳引锚|0.36 重锚横扫|0.62 回锚"),
    ("q", "深海技能", "疏通钩锚", 1.18, "诺提勒斯式笔直射出深海巨锚，勾中敌人双向拉近、勾中墙体高速拉近并返冷。", 0.48, "0.20 旋壳蓄力|0.48 投出巨锚|0.82 回拽拉近"),
    ("w", "深海技能", "旋壳碾压", 1.65, "拉莫斯动力冲刺式缩首收须入壳，化身高速前滚旋转螺轮撞飞强敌。", 0.62, "0.16 缩首入壳|0.62 旋壳滚压|1.28 撞停展须"),
    ("e", "深海技能", "暗流涌动", 1.00, "震荡深海水压，由内向外连续引爆三圈暗流水环减速周围敌人。", 0.42, "0.16 蓄压收壳|0.42 三圈水环爆发|0.76 回稳"),
    ("r", "深海技能", "深海潜流", 1.45, "重锚砸地放出地底追踪高压潜流，沿途击飞并抵达主目标脚下剧烈喷发。", 0.62, "0.24 举锚蓄力|0.62 砸地放出潜流|1.10 喷发收势"),
    ("ready", "待机与浮游", "蓄压临战", 2.4, "内侧双须微扣、侧鳍张开，随时甩出夺命铁锚。", -1, "0.6 蓄压|1.8 吐流"),
    ("inspect", "待机与浮游", "旋壳展须", 2.8, "缓缓侧转欣赏螺旋螺壳，六条触须如花瓣层层展开。", 1.25, "0.60 侧壳|1.25 展须|2.30 收须"),
    ("glide_slow", "喷水与游动", "暗流慢漂", 1.80, "减速时缓慢随流飘浮，触须轻柔垂曳。", -1, "0.0 缓升|0.90 缓沉"),
    ("sprint", "喷水与游动", "高频喷流疾进", 0.90, "高速追击时触须并拢呈流线锥形，高频喷射前冲。", -1, "0.0 急吸|0.45 强喷"),
    ("attack2", "普攻与重锚", "普攻 · 镇海重锚反挥", 0.85, "反向拧转螺壳由左侧抡出重锚横劈，重量感十足。", 0.36, "0.16 左蓄|0.36 反挥重锚|0.62 回稳"),
    ("crit", "普攻与重锚", "暴击 · 巨锚砸地", 1.05, "高举深海重锚倾力下砸，震开青翠水浪冲击。", 0.44, "0.18 高举重锚|0.44 巨锚砸地|0.80 卸力"),
    ("passive_echo", "普攻与重锚", "镇海重锚 · 禁锢震荡", 1.05, "重锚命中瞬间震出镇海禁锢水环，死死钉住猎物。", 0.44, "0.18 沉锚|0.44 镇海禁锢|0.82 回稳"),
    ("hurt", "反应与个性", "受击 · 缩头护壳", 0.65, "受击瞬间头部缩入硬壳、双鳍收护，随即探出回击。", 0.14, "0.14 缩壳|0.40 探须"),
    ("stun", "反应与个性", "眩晕 · 螺壳倾晃", 1.85, "受控失衡螺壳大幅左右晃动，六须缠乱。", 0.28, "0.25 失衡|1.34 回神"),
    ("death", "反应与个性", "阵亡 · 壳沉海底", 2.00, "头部缩回螺壳、触须软垂，螺旋壳侧倾沉底静止。", 1.22, "0.40 缩壳|1.22 侧沉海底|1.80 静止"),
    ("respawn", "反应与个性", "复生 · 喷流浮起", 1.95, "接续阵亡末帧，强力喷水扶正螺壳舒展触须上浮。", 1.05, "0.42 喷水扶正|1.05 舒须上浮|1.72 悬稳"),
    ("recall", "反应与个性", "回城 · 珠母漩歌", 3.15, "围绕珍珠光环优雅旋升，六须拨水奏响深海回潮。", 1.55, "0.60 起旋|1.55 珠母旋升|2.65 稳浮"),
    ("taunt", "反应与个性", "挑衅 · 甩锚展须", 2.30, "高傲展平双鳍、亮出深海重锚与六条张牙舞爪的触须。", 1.05, "0.48 展鳍|1.05 亮锚示威|1.90 收须"),
]
ZN_LOOPS = {"idle", "ready", "glide_slow", "move", "sprint"}
ZN_SKILLS = {"passive_echo": "passive"}


def _zn_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_main", "#d9fff5", "#4ae0c8cc", radius=3.0, parent="body")
    add_burst(bones, "fx_burst", "#e4fffa", "#3cd4bccc", radius=4.8, parent="body")
    add_anchor_prop(bones, "fx_anchor", iron="#38545c", trim="#72f0dc", parent="body")
    add_beam(bones, "fx_chain", "#b8fff2", "#4aa8a8bb", length=22.0, width=0.85, parent="body")
    add_beam(bones, "fx_jet", "#e0ffff", "#4ccce8bb", length=24.0, width=2.8, parent="body")
    add_ring(bones, "fx_pearl", "#ffe8f6cc", "#72f0d4cc", radius=12.0, segs=10, thick=1.1, height=0.5, parent="root")
    add_ring(bones, "fx_vortex", "#5ee4ffcc", "#226c94cc", radius=14.0, segs=10, thick=1.3, height=0.6, parent="root")


def _zn_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p: dict = {}
    init_fx(bones, p)
    is_loop = cid in ZN_LOOPS
    moving = cid in ("glide_slow", "move", "sprint")
    move_k = 0.55 if cid == "glide_slow" else 1.38 if cid == "sprint" else 1.0 if cid == "move" else 0.0
    phase = tau * u if is_loop else 0.0
    wave = sin(phase)
    pitch, yaw, roll = 2.8 * wave, 3.0 * wave, 3.5 * sin(phase - 0.7)
    side, depth, lift = 0.42 * wave, 0.54 * sin(phase - 0.38), 2.86 + 1.0 * wave
    hinge, bank = 3.9 * sin(phase - 1.2), 13.0 * sin(2.0 * phase - 0.6)
    aim = extend = flare = coil = suction = fall_d = 0.0

    if cid == "idle":
        pass
    elif cid == "ready":
        coil, flare = 0.45, 0.25
    elif cid == "inspect":
        m = window(u, 0.14, 0.32, 0.68, 0.88)
        yaw, hinge, flare = 24.0 * sin(tau * u) * m, 18.0 * m, 0.9 * m
    elif moving:
        jet = pulse(u, 0.14, 0.35, 0.81) * move_k
        pitch += 7.0 * wave * move_k - 11.0 * jet
        depth += 1.08 * wave * move_k - 1.9 * jet
        lift += 0.9 * jet
        hinge += 9.0 * sin(phase - 0.95) * move_k
        bank += 19.0 * sin(phase - 0.36) * move_k
        extend += -0.45 * move_k + 0.88 * jet
        flare -= 0.45 * jet
    elif cid in ("attack", "attack2", "crit", "passive_echo"):
        # 近战镇海重锚挥砍 / 暴击重锚下砸
        big = cid in ("crit", "passive_echo")
        sgn = -1.0 if cid == "attack2" else 1.0
        prime, strike, fol = pulse(u, 0, 0.28, 0.42), pulse(u, 0.27, 0.42, 0.64), pulse(u, 0.42, 0.58, 0.88)
        arc_s = smooth(clamp((u - 0.22) / 0.34))
        coil += 0.85 * prime - 0.5 * strike + 0.35 * fol
        extend += (-0.65 * prime + 1.15 * strike - 0.4 * fol) * (1.2 if big else 1.0)
        flare += -0.32 * prime + 0.85 * strike
        pitch += (-14.0 * prime + 16.0 * strike if big else 7.0 * prime - 6.0 * fol)
        yaw += sgn * (-26.0 * prime + 34.0 * strike)
        roll += sgn * (-14.0 * prime + 18.0 * strike)
        depth += 1.4 * prime - 2.6 * strike + 1.4 * fol
        bank += 20.0 * strike - 10.0 * fol
        if 0.14 <= u <= 0.78:
            ak = window(u, 0.14, 0.24, 0.64, 0.78)
            if big:
                ay = 18.0 * prime - 10.0 * strike
                fx_emit(p, "fx_anchor", (0, 8.0 - ay, -12.0 - 4.0 * strike), (-35.0 + 95.0 * arc_s, 0, 0), 1.18 * ak)
            else:
                sw_ang = sgn * (68.0 - 136.0 * arc_s)
                fx_emit(p, "fx_anchor", (sin(sw_ang * pi / 180.0) * 14.0, 11.0, -cos(sw_ang * pi / 180.0) * 14.0),
                        (18.0, sw_ang, sgn * 45.0), 1.05 * ak)
        if 0.34 <= u <= 0.74:
            fx_emit(p, "fx_flash_main", (0, 10.0, -15.0), (0, u * 260, 0), (1.25 if big else 0.88) * pulse(u, 0.34, 0.44, 0.74))
            if cid == "passive_echo":
                fx_emit(p, "fx_vortex", (0, -0.45, -12.0), (0, u * 180, 0), 0.95 * pulse(u, 0.34, 0.48, 0.78))
    elif cid == "q":
        prime, strike, fol, haul = pulse(u, 0, 0.28, 0.42), pulse(u, 0.28, 0.42, 0.62), pulse(u, 0.42, 0.56, 0.76), pulse(u, 0.48, 0.70, 0.98)
        yaw += -18.0 * prime + 14.0 * haul
        roll += -14.0 * prime + 16.0 * haul
        pitch += 9.0 * prime - 4.0 * strike - 14.0 * haul
        depth += 1.6 * prime - 2.5 * strike + 2.2 * haul
        lift += 1.9 * haul
        extend += -1.3 * prime + 1.7 * strike - 0.8 * haul
        flare += -0.35 * prime + 0.9 * strike
        coil += 0.95 * prime - 0.65 * strike + 0.95 * haul
        bank += 30.0 * strike - 14.0 * haul
        hinge += 16.0 * prime - 7.0 * strike + 16.0 * haul
        if 0.34 <= u <= 0.90:
            dist = 24.0 * sin(pi * clamp((u - 0.34) / 0.56))
            ak = window(u, 0.34, 0.40, 0.84, 0.90)
            fx_emit(p, "fx_anchor", (0, 12.0, -8.0 - dist), (0, 0, dist * 12.0), ak)
            fx_emit(p, "fx_chain", (0, 12.0, -6.0), (0, 0, 0), ak, (1.0, 1.0, max(0.05, dist / 22.0)))
    elif cid == "w":
        # 旋壳碾压：拉莫斯动力冲刺缩首入壳 + 720°高速前滚撞击
        tuck_in = window(u, 0.06, 0.18, 0.78, 0.92)
        roll_prog = smooth(clamp((u - 0.14) / 0.68))
        crash = pulse(u, 0.74, 0.82, 0.96)
        pitch += 720.0 * roll_prog
        lift += -1.6 * tuck_in + 2.2 * crash
        depth += -4.2 * sin(pi * clamp((u - 0.14) / 0.68)) + 2.2 * crash
        extend = -2.4 * tuck_in
        coil = 1.65 * tuck_in
        flare = -0.75 * tuck_in + 1.1 * crash
        bank = -36.0 * tuck_in + 28.0 * crash
        if 0.16 <= u <= 0.90:
            fx_emit(p, "fx_vortex", (0, -0.45, 0), (0, u * 420, 0), 1.12 * tuck_in)
        if 0.74 <= u <= 0.94:
            fx_emit(p, "fx_burst", (0, 8.0, -10.0), (0, u * 300, 0), 1.35 * crash)
    elif cid == "e":
        # 暗流涌动：三圈连续由内向外爆发的深海水压冲击环
        prime = pulse(u, 0, 0.22, 0.34)
        w1 = pulse(u, 0.26, 0.36, 0.50)
        w2 = pulse(u, 0.44, 0.54, 0.68)
        w3 = pulse(u, 0.62, 0.72, 0.88)
        pul = w1 + w2 + w3
        pitch += 12.0 * prime - 8.0 * pul
        lift += -1.4 * prime + 2.4 * pul
        bank += -22.0 * prime + 36.0 * pul
        coil += 1.35 * prime - 0.65 * pul
        flare += -0.6 * prime + 1.5 * pul
        extend += -1.0 * prime + 1.2 * pul
        if 0.28 <= u <= 0.90:
            grow = 0.55 + 0.95 * ramp(u, 0.28, 0.86)
            fx_emit(p, "fx_vortex", (0, -0.45, 0), (0, u * 260, 0), grow * window(u, 0.28, 0.36, 0.78, 0.90))
            fx_emit(p, "fx_pearl", (0, -0.45, 0), (0, -u * 220, 0), (0.65 + 0.55 * pul) * window(u, 0.28, 0.36, 0.78, 0.90))
    elif cid == "r":
        # 深海潜流：诺提勒斯巨锚砸地引出追踪地底潜流喷发
        prime = pulse(u, 0, 0.24, 0.38)
        slam = pulse(u, 0.28, 0.42, 0.64)
        surge = window(u, 0.40, 0.52, 0.84, 0.96)
        pitch += -20.0 * prime + 22.0 * slam
        lift += 4.2 * prime - 2.6 * slam + 1.8 * surge
        hinge += -32.0 * prime + 28.0 * slam
        bank += 30.0 * prime - 26.0 * slam
        flare += 1.25 * prime + 0.9 * slam
        if 0.14 <= u <= 0.70:
            ay = 20.0 * prime - 12.0 * slam
            fx_emit(p, "fx_anchor", (0, 6.0 - ay, -12.0), (-25.0 + 85.0 * smooth(clamp((u - 0.22) / 0.22)), 0, 0),
                    1.25 * window(u, 0.14, 0.22, 0.58, 0.70))
        if 0.40 <= u <= 0.94:
            ft = clamp((u - 0.40) / 0.46)
            fx_emit(p, "fx_vortex", (0, -0.45, -10.0 - 20.0 * ft), (0, u * 400, 0), (0.9 + 0.55 * ft) * surge)
            if 0.72 <= u <= 0.94:
                fx_emit(p, "fx_burst", (0, 8.0, -30.0), (0, u * 320, 0), 1.45 * pulse(u, 0.72, 0.82, 0.94))
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        depth, extend, coil, bank = 3.2 * snap, -1.6 * snap, 1.4 * snap, -26.0 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 2.5 * u) * env
        roll, yaw, hinge = 20.0 * sw, 16.0 * sw, 18.0 * sw
    elif cid == "death":
        fall_d = death_progress(u)
        roll, lift, extend, coil = 82.0 * fall_d, -10.0 * fall_d, -2.0 * fall_d, 1.2 * fall_d
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        roll, lift, extend, coil = 82.0 * fall_d, -10.0 * fall_d, -2.0 * fall_d, 1.2 * fall_d
    elif cid == "recall":
        rv = window(u, 0.14, 0.34, 0.70, 0.90)
        lift += 4.8 * rv
        yaw += 360.0 * smooth(clamp((u - 0.18) / 0.60))
        if 0.16 <= u <= 0.92:
            fx_emit(p, "fx_pearl", (0, -0.45, 0), (0, u * 240, 0), 1.05 * window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        rv = window(u, 0.14, 0.32, 0.66, 0.88)
        flare, bank, hinge = 1.4 * rv, 34.0 * rv, -20.0 * rv
        if 0.30 <= u <= 0.76:
            fx_emit(p, "fx_anchor", (0, 12.0, -14.0), (0, 20.0 * sin(tau * 3.0 * u), 0), pulse(u, 0.30, 0.48, 0.76))
    else:
        raise ValueError(cid)

    p["body"] = _buoy((0, 11.6, 0), pitch, yaw, roll, side, -lift, depth)
    p["head"] = [-0.61 * pitch + 4.8 * extend, aim, -0.35 * roll, 0, 0.28 * coil, -extend]
    p["spiral"] = [hinge, -0.22 * yaw, -0.28 * roll, 0, 0, 0.2 * extend]
    for sign, name in ((-1, "right"), (1, "left")):
        p["wing_" + name] = [0.34 * bank, sign * (0.63 * bank + 4.0 * wave), sign * bank - 0.58 * roll]
    for i in range(6):
        span = (i - 2.5) / 2.5
        fore = phase + 0.67 * i
        if cid == "w":
            fore += 2.0 * tau * ramp(u, 0.05, 0.96)
        cast = pulse(u, 0.28, 0.42, 0.66) if (cid == "q" and i in (2, 3)) else 0.0
        curl = -24.0 * cast
        drift = (12.0 if moving else 8.0) * (1.0 - fall_d)
        lag = sin(fore - 0.88)
        sweep_t = sin(fore - 1.64)
        p[f"tentacle_{i}"] = [drift * sin(fore) + 14.0 * coil + curl - 5.0 * flare, -0.45 * yaw - 20.0 * span * flare + 3.6 * lag, -9.0 * span * coil + 12.0 * suction]
        p[f"tentacle_{i}_mid"] = [(drift + 3.0) * lag - 27.0 * coil - 0.6 * curl, -13.0 * span * flare + 9.0 * span * suction + 4.0 * sweep_t, -7.0 * roll / 12.0 + 8.0 * sin(fore - 0.54)]
        p[f"tentacle_{i}_tip"] = [16.0 * sweep_t - 33.0 * coil - 29.0 * cast, -12.0 * span * flare + 6.0 * lag + 14.0 * span * suction, -10.0 * span * coil + 12.0 * lag]
    return {k: v for k, v in p.items() if k in bones}


# ===========================================================================
# Module interface for pipeline.py
# ===========================================================================
def viewing_order(rig_id: str) -> list[str]:
    if rig_id == "ghast":
        return [
            "idle", "ready", "inspect", "glide_slow", "move", "sprint",
            "attack", "attack2", "crit", "passive_ember",
            "q", "q_reflect_stun", "w", "e", "r", "r_brace", "r_cancel",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "guardian":
        return [
            "idle", "ready", "inspect", "glide_slow", "move", "sprint",
            "attack", "attack2", "crit", "passive_quill",
            "q", "q_channel", "w", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "elder_guardian":
        return [
            "idle", "ready", "inspect", "glide_slow", "move", "sprint",
            "attack", "attack2", "crit", "passive_spines",
            "q", "w", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "wither":
        return [
            "idle", "ready", "inspect", "glide_slow", "move", "sprint",
            "attack", "attack2", "crit", "passive_armor",
            "q", "q_chorus", "w", "e", "r", "r_choir_loop",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    return [
        "idle", "ready", "inspect", "glide_slow", "move", "sprint",
        "attack", "attack2", "crit", "passive_echo",
        "q", "w", "e", "r",
        "hurt", "stun", "death", "respawn", "recall", "taunt",
    ]


def chains(rig_id: str) -> list[list[str]]:
    if rig_id == "ghast":
        return [["death", "respawn"], ["r_brace", "r"], ["r_brace", "r_cancel"]]
    if rig_id == "wither":
        return [["death", "respawn"], ["r", "r_choir_loop"]]
    if rig_id == "guardian":
        return [["death", "respawn"], ["q", "q_channel"]]
    return [["death", "respawn"]]


def build_rig(rig_id: str) -> dict:
    if rig_id == "ghast":
        return build_studio_payload(
            rig_id, GH_STATES, GH_LOOPS,
            _seam_wrap(lambda b: _gh_pose(b, "idle", 0, GH_STATES[0][3], 0), _gh_pose, GH_LOOPS),
            equip_fn=_gh_equip, skill_map=GH_SKILLS,
        )
    if rig_id in ("guardian", "elder_guardian"):
        elder = rig_id == "elder_guardian"
        st, loops, sk = _fish_states(elder)
        return build_studio_payload(
            rig_id, st, loops,
            _seam_wrap(lambda b: _fish_pose(elder, b, "idle", 0, st[0][3], 0),
                       lambda b, c, s, d, u: _fish_pose(elder, b, c, s, d, u), loops),
            equip_fn=lambda b: _fish_equip(elder, b), skill_map=sk,
        )
    if rig_id == "wither":
        return build_studio_payload(
            rig_id, WI_STATES, WI_LOOPS,
            _seam_wrap(lambda b: _wi_pose(b, "idle", 0, WI_STATES[0][3], 0), _wi_pose, WI_LOOPS),
            equip_fn=_wi_equip, skill_map=WI_SKILLS,
        )
    if rig_id == "zombie_nautilus":
        return build_studio_payload(
            rig_id, ZN_STATES, ZN_LOOPS,
            _seam_wrap(lambda b: _zn_pose(b, "idle", 0, ZN_STATES[0][3], 0), _zn_pose, ZN_LOOPS),
            equip_fn=_zn_equip, skill_map=ZN_SKILLS,
        )
    raise ValueError(rig_id)
