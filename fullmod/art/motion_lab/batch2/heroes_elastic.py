"""Wave 5 (Elastic Cubes & Mechanism Box): 3 heroes.

- 46 slime (20 clips): Constant-volume squash-and-stretch, inner core lag, gel palms, springboard, 5-way split
- 47 magma_cube (21 clips): Rigid 5-plate vertical accordion separation (distinct from slime!), basalt fists,
  3-hop chain, lava fissure vent, caldera eruption, and 3-mini-cube split passive/respawn
- 48 shulker (20 clips): Crisp 0->90 deg mechanical lid spin/lift, side guards, homing bullet, anti-grav, gravity well
"""
from __future__ import annotations

from math import cos, degrees, pi, sin, sqrt, tau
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
    add_beam,
    add_burst,
    add_flash,
    add_minion_cube,
    add_orb,
    add_ring,
    arc,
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
# 46 SLIME (史莱姆) — 20 clips
# ===========================================================================
SL_STATES = [
    ("idle", "待机与弹性", "凝胶脉动 · 眨眼晃核", 2.8, "恒容果冻呼吸脉动，内部内核与碎石气泡带惯性滞后并偶有眨眼。", -1, "0.7 舒展|1.7 眨眼"),
    ("move", "弹跳步态", "弹性大跳", 0.85, "起跳前压扁蓄能、升空纵拉、最高点圆润、落地重压回弹。", -1, "0.12 蓄压|0.42 最高点|0.72 落地回弹"),
    ("attack", "凝胶掌与被动", "普攻 · 右凝胶掌拍", 0.78, "拧身甩出拉长弹性右凝胶掌，内核随惯性前冲。", 0.32, "0.14 蓄拧|0.32 凝胶掌击|0.58 回弹"),
    ("q", "弹跳技能", "双充弹性斥掌", 0.88, "双臂聚拢凝胶核再同步弹掌推开，击退敌人并掉落回血遗胶。", 0.36, "0.16 聚胶|0.36 双掌斥退|0.66 回弹"),
    ("w", "弹跳技能", "粘液吸聚重压", 1.25, "深压弹弓般跃向高空重砸落地，凝胶骤然外张又猛吸聚拢敌军！", 0.52, "0.18 蓄弹|0.52 重压落地吸聚|0.94 回弹"),
    ("e", "弹跳技能", "奇趣弹床", 1.05, "双凝胶掌用力向下按出弹性蹦床，随即借反作用力轻快弹起。", 0.44, "0.18 蓄势|0.44 铺设弹床|0.78 弹起"),
    ("r", "弹跳技能", "五裂大坠击", 1.50, "腾跃至极高点重砸轰裂，向外炸裂飞出五团分裂凝胶气泡！", 0.62, "0.20 极限蓄压|0.62 主砸五裂|1.14 胶团落定"),
    ("ready", "待机与弹性", "蓄弹戒备", 2.0, "微微压扁鼓大凝胶掌，随时弹射出击。", -1, "0.5 压蓄|1.5 回弹"),
    ("inspect", "待机与弹性", "摇晃内核气泡", 2.4, "左右愉悦晃动果冻躯体，内部气泡与小石子跟着叮当晃荡。", 1.10, "0.52 左晃|1.10 右晃|1.95 回稳"),
    ("walk", "弹跳步态", "小幅怯跳", 1.15, "减速时的轻柔低空小跳，每次落地都像软糖轻拍。", -1, "0.16 轻压|0.58 小跳|0.94 落稳"),
    ("sprint", "弹跳步态", "连环疾弹", 0.62, "高速追击时前倾拉长的弹弓式疾弹，落地即刻再起跳。", -1, "0.08 急压|0.34 前弹"),
    ("attack2", "凝胶掌与被动", "普攻 · 左凝胶掌反拍", 0.78, "左凝胶掌反手拍击，衔接右掌形成黏弹连拍。", 0.32, "0.14 左蓄|0.32 左掌拍击|0.58 回弹"),
    ("crit", "凝胶掌与被动", "暴击 · 双掌拉伸重拍", 0.96, "双臂像扎克橡胶臂大幅拉伸再合拍震地。", 0.42, "0.18 拉臂|0.42 双掌合拍|0.76 回弹"),
    ("passive_molt", "凝胶掌与被动", "活性遗胶 · 掉落拾回", 1.05, "受震掉出一团弹跳遗胶，随即欢快张掌吞回回血加速！", 0.44, "0.18 掉胶|0.48 吸回遗胶|0.84 膨弹"),
    ("hurt", "反应与个性", "受击 · 果冻剧震", 0.62, "受击瞬间剧烈压扁横向摊开，紧接着余震晃回方体。", 0.14, "0.14 剧烈压扁|0.38 余震回弹"),
    ("stun", "反应与个性", "眩晕 · 软塌摇晃", 1.75, "果冻失去弹性软塌在原地，双瞳乱转左右摇晃。", 0.26, "0.24 软塌|1.28 回弹"),
    ("death", "反应与个性", "阵亡 · 融塌成滩", 1.90, "剧烈晃动两下后彻底失去张力，压扁融化成一滩凝胶。", 1.18, "0.38 失压|1.18 融塌成滩|1.72 静止"),
    ("respawn", "反应与个性", "复生 · 凝胶重聚弹起", 1.85, "接续阵亡末帧，地面凝胶向中心吸聚咕咚一声弹回方体。", 1.02, "0.40 吸聚|1.02 咕咚弹起|1.64 回稳"),
    ("recall", "反应与个性", "回城 · 弹床连蹦", 3.00, "脚下铺开奇趣弹床欢快连续高蹦旋转回城！", 1.50, "0.55 铺床|1.50 高蹦旋转|2.55 落稳"),
    ("taunt", "反应与个性", "挑衅 · 拉脸扮鬼脸", 2.20, "双凝胶掌向两侧拉宽果冻脸做鬼脸并弹跳嘲讽。", 1.00, "0.45 拉脸|1.00 弹跳鬼脸|1.82 回弹"),
]
SL_LOOPS = {"idle", "ready", "walk", "move", "sprint"}
SL_SKILLS = {"passive_molt": "molt"}


def _sl_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_jade", "#d8ffbd", "#6ee852cc", radius=3.0, parent="root")
    add_burst(bones, "fx_burst", "#dcffc4", "#58d442cc", radius=4.8, parent="root")
    add_orb(bones, "fx_gel_drop", "#96ff6e", "#46b834cc", radius=2.6, parent="root")
    add_ring(bones, "fx_springboard", "#a6ff78cc", "#3ca832cc", radius=10.5, segs=8, thick=1.3, height=0.8, parent="root")


def _sl_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p: dict = {}
    init_fx(bones, p)
    is_loop = cid in SL_LOOPS
    phase = tau * u if is_loop else 0.0
    ripple = sin(phase)
    squash = 0.035 * ripple
    lift = yaw = reach = frown = split = push = spread = fall_d = 0.0
    cross = 0
    blink = pulse(u, 0.56, 0.60, 0.65) if cid == "idle" else 0.0
    twist = 0.08 * sin(2.0 * phase)

    if cid == "idle":
        yaw, spread = 4.5 * ripple, 0.12 * ripple
    elif cid == "ready":
        squash, spread, frown = 0.14 + 0.04 * ripple, 0.35, 0.35
    elif cid == "inspect":
        m = window(u, 0.14, 0.30, 0.68, 0.86)
        twist, yaw = 0.55 * sin(tau * 2.0 * u) * m, 18.0 * sin(tau * 2.0 * u) * m
    elif cid in ("walk", "move", "sprint"):
        amp = 0.58 if cid == "walk" else 1.28 if cid == "sprint" else 1.0
        jump = arc(u, 0.18, 0.80) * amp
        lift = 6.6 * jump
        squash += (0.22 * pulse(u, 0, 0.13, 0.21) - 0.19 * pulse(u, 0.12, 0.26, 0.47)
                   + 0.25 * pulse(u, 0.76, 0.84, 0.97)) * min(1.15, amp)
        push = 0.52 * jump
        twist += 0.5 * sin(phase) * jump
    elif cid in ("attack", "attack2", "crit"):
        wind, hit, echo = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.42, 0.64), pulse(u, 0.44, 0.62, 0.92)
        pwr = 1.35 if cid == "crit" else 1.0
        cross = -1 if cid == "attack2" else 0 if cid == "crit" else 1
        squash = (0.15 * wind - 0.08 * hit + 0.12 * echo) * pwr
        yaw = (1 if cross >= 0 else -1) * (19.0 * wind - 22.0 * hit + 7.0 * echo)
        reach = (hit - 0.35 * wind) * pwr
        push, frown, twist = hit * pwr, hit, -0.32 * wind + 0.44 * hit
        if cid == "crit" and 0.34 <= u <= 0.68:
            fx_emit(p, "fx_burst", (0, -7.0, -14.0), (0, u * 220, 0), 1.1 * pulse(u, 0.34, 0.44, 0.68))
    elif cid == "passive_molt":
        sh = pulse(u, 0.10, 0.26, 0.46)
        eat = pulse(u, 0.48, 0.66, 0.92)
        squash = 0.24 * sh - 0.18 * eat + 0.14 * pulse(u, 0.72, 0.84, 0.98)
        spread = 0.6 * eat
        if 0.16 <= u <= 0.78:
            gx = 9.0 * sin(pi * clamp((u - 0.16) / 0.62))
            gy = -2.2 - 3.6 * arc(u, 0.16, 0.46)
            fx_emit(p, "fx_gel_drop", (gx, gy, -5.0), (0, u * 220, 0), 0.95 * window(u, 0.16, 0.24, 0.68, 0.78))
    elif cid == "q":
        wind, hit, echo = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.42, 0.64), pulse(u, 0.44, 0.64, 0.92)
        squash = 0.24 * wind - 0.21 * hit + 0.16 * echo
        reach = 1.2 * hit - 0.6 * wind
        spread, push, frown = 0.76 * wind + 0.18 * echo, 1.0 * hit, hit
        lift = 1.5 * arc(u, 0.30, 0.58)
        if 0.34 <= u <= 0.84:
            fx_emit(p, "fx_flash_jade", (0, -7.0, -14.0), (0, u * 240, 0), 1.05 * pulse(u, 0.34, 0.44, 0.64))
            fx_emit(p, "fx_gel_drop", (7.5 * ramp(u, 0.34, 0.72), -2.2 - 3.0 * arc(u, 0.34, 0.66), -11.0),
                    (0, u * 180, 0), 0.85 * window(u, 0.34, 0.42, 0.74, 0.84))
    elif cid == "w":
        wind, hit, echo = pulse(u, 0, 0.20, 0.34), pulse(u, 0.36, 0.46, 0.66), pulse(u, 0.52, 0.68, 0.92)
        lift = 9.2 * arc(u, 0.12, 0.44)
        squash = 0.22 * pulse(u, 0, 0.09, 0.15) - 0.25 * pulse(u, 0.10, 0.27, 0.42) + 0.38 * hit - 0.26 * echo
        spread, push, reach, frown = 1.05 * wind + 0.8 * hit - 0.9 * echo, 0.75 * wind, 0.65 * hit + 0.9 * echo, 0.85 * hit
        blink = pulse(u, 0.38, 0.44, 0.50)
        if 0.40 <= u <= 0.84:
            fx_emit(p, "fx_burst", (0, -3.5, 0), (0, u * 220, 0), 1.25 * pulse(u, 0.40, 0.50, 0.84))
    elif cid == "e":
        wind, hit, echo = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.44, 0.66), pulse(u, 0.46, 0.66, 0.92)
        squash = -0.16 * wind + 0.32 * hit - 0.18 * echo
        lift = 5.4 * arc(u, 0.46, 0.88)
        spread, reach, push = 0.6 * wind + 0.7 * echo, 0.65 * hit, 1.1 * hit
        if 0.32 <= u <= 0.94:
            fx_emit(p, "fx_springboard", (0, -0.45, -10.0), (0, u * 90, 0), 1.05 * window(u, 0.32, 0.44, 0.80, 0.94))
    elif cid == "r":
        wind, hit, echo = pulse(u, 0, 0.18, 0.32), pulse(u, 0.35, 0.46, 0.64), pulse(u, 0.50, 0.68, 0.92)
        lift = 13.5 * arc(u, 0.08, 0.44) + 2.0 * arc(u, 0.54, 0.76)
        squash = 0.27 * pulse(u, 0, 0.08, 0.14) - 0.31 * pulse(u, 0.08, 0.25, 0.40) + 0.44 * hit - 0.22 * echo
        split = arc(u, 0.44, 0.92)
        spread, frown, yaw = -0.32 * wind + 0.85 * hit + 0.65 * split, hit - 0.6 * wind, -22.0 * wind + 10.0 * hit
        blink = pulse(u, 0.38, 0.44, 0.52)
        if 0.42 <= u <= 0.88:
            fx_emit(p, "fx_burst", (0, -3.5, 0), (0, u * 240, 0), 1.35 * pulse(u, 0.42, 0.52, 0.74))
    elif cid == "hurt":
        snap = pulse(u, 0, 0.20, 0.56)
        squash = 0.34 * snap - 0.12 * pulse(u, 0.40, 0.62, 0.96)
        frown = snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 3.0 * u) * env
        squash, twist, yaw = 0.22 * env, 0.48 * sw, 18.0 * sw
    elif cid == "death":
        fall_d = death_progress(u)
        squash = 0.68 * fall_d
        frown = fall_d
        blink = fall_d
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        squash = 0.68 * fall_d - 0.24 * pulse(u, 0.54, 0.72, 0.94)
        lift = 4.2 * arc(u, 0.56, 0.90)
        frown = fall_d
        blink = fall_d
    elif cid == "recall":
        lift = 7.2 * (arc(u, 0.18, 0.48) + arc(u, 0.50, 0.82))
        yaw = 360.0 * smooth(clamp((u - 0.18) / 0.64))
        if 0.12 <= u <= 0.92:
            fx_emit(p, "fx_springboard", (0, -0.45, 0), (0, u * 180, 0), 1.0 * window(u, 0.12, 0.24, 0.80, 0.92))
    elif cid == "taunt":
        rv = window(u, 0.14, 0.30, 0.68, 0.88)
        spread = 1.15 * rv
        squash = 0.18 * sin(tau * 3.0 * u) * rv
        lift = 3.2 * abs(sin(tau * 2.0 * u)) * rv
        frown = -0.8 * rv
    else:
        raise ValueError(cid)

    height = clamp(1.0 - squash, 0.28, 1.48)
    depth = 1.0 / sqrt(height)
    p["body"] = [0, yaw, 0, 0, 10.8 * (1.0 - height) - lift, -2.3 * push, depth, height, depth]
    inertia = (1.0 - height) * 3.1
    p["core"] = [inertia * 8.0, -0.46 * yaw, twist * 9.0, twist, 0.22 * ripple + inertia, -0.35 * reach,
                 max(0.4, 1.0 - squash * 0.21), max(0.4, 1.0 + squash * 0.22), max(0.4, 1.0 - squash * 0.21)]
    p["face"] = [0, -3.0 * ripple, 0, 0, -0.24 * ripple, -0.25 * push]
    p["mouth"] = [0, 0, 0, 0, 0.2 * ripple, 0, max(0.3, 1.0 + 0.35 * push), max(0.2, 1.0 - 0.32 * frown), 1.0]
    p["pebbles"] = [0, -0.5 * yaw, 0, -0.55 * twist, -0.32 * inertia, 0.28 * push]
    p["bubbles"] = [0, 6.0 * ripple, 3.0 * twist, 0, -0.62 * ripple - 0.88 * inertia, 0.36 * push]
    for i in range(5):
        ang = i * tau / 5.0
        p[f"bubble_{i}"] = [0, 0, 0, 9.2 * split * sin(ang), -(7.0 + i % 3) * split, -9.2 * split * cos(ang),
                            1.0 + split, 1.0 + split, 1.0 + split]
    for sign, side in ((-1, "right"), (1, "left")):
        r = reach * (-0.2 if (cross == 1 and sign == 1) or (cross == -1 and sign == -1) else 1.0)
        sw = twist * sign
        p["pupil_" + side] = [0, 0, 0, 0.24 * ripple, -0.15 * push, -0.09 * push, 1.0, max(0.12, 1.0 - 0.88 * blink), 1.0]
        p["gel_arm_" + side] = [frown * 32.0 + 11.0 * sw + 4.0 * ripple, -sign * (35.0 * spread - 13.0 * r), sign * 9.0 * frown,
                                sign * 0.54 * spread, 0.36 * ripple - max(frown, 0.0) * 0.85, -0.55 * r,
                                max(0.3, 1.0 + 0.34 * spread), max(0.3, 1.0 + 0.08 * r), max(0.3, 1.0 + 0.98 * r)]
        p["gel_palm_" + side] = [-20.0 * frown, sign * (13.0 * spread - 21.0 * r), sign * (28.0 * r - 16.0 * spread),
                                 0, 0, -0.51 * r, max(0.3, 1.0 + 0.36 * r), max(0.3, 1.0 + 0.39 * r), max(0.3, 1.0 - 0.28 * r)]
        p["seed_" + side] = [0, 0, 0, 0, 0, -0.28 * r, max(0.3, 1.0 + 0.5 * r), max(0.3, 1.0 + 0.5 * r), max(0.3, 1.0 + 0.5 * r)]
        for j in range(3):
            p[f"digit_{side}_{j}"] = [18.0 * r - 12.0 * spread, -sign * (j - 1) * 19.0 * (spread + r), 0]
    return {k: v for k, v in p.items() if k in bones}


# ===========================================================================
# 47 MAGMA CUBE (岩浆怪) — 21 clips
# ===========================================================================
MC_STATES = [
    ("idle", "待机与熔核", "刚性岩层 · 熔缝呼吸", 3.0, "五层刚性玄武岩板微微开合露出发红熔岩内核，严禁软泥形变。", -1, "0.75 岩缝微张|2.25 沉稳合拢"),
    ("move", "手风琴跃行", "刚性手风琴跃", 0.92, "起跳瞬间五层岩板如手风琴垂直拉分层，落地逐层咔嗒压实。", -1, "0.12 压层蓄力|0.44 最高点五层分离|0.78 逐层落定"),
    ("attack", "熔核拳与裂生", "普攻 · 右熔核重砸", 0.84, "拧转五层岩板挥出刚硬右玄武岩拳重砸。", 0.35, "0.14 蓄拧|0.35 熔核拳砸击|0.62 合层"),
    ("q", "熔岩技能", "玄武重砸", 1.15, "蓄势拉开五层玄武岩板，双岩拳轰然重砸前方震晕敌人。", 0.46, "0.18 蓄跃|0.46 玄武重砸|0.86 余震"),
    ("w", "熔岩技能", "熔岩弹射", 1.85, "扎克橡筋弹弓式深压蓄力，化作炽热熔岩陨石高弧飞跃重砸击飞。", 0.78, "0.24 压层蓄力|0.56 陨石高跃|0.84 落地击飞"),
    ("e", "熔岩技能", "赤流火脉", 1.05, "顶层岩板掀开如熔炉阀口，向前轰射炽热熔岩火线引燃减速。", 0.42, "0.18 掀顶蓄压|0.42 喷射赤流火脉|0.78 闭炉"),
    ("r", "熔岩技能", "熔渊连震", 1.55, "化为失控滚烫弹簧连续三次腾空手风琴重砸，每跳溅开熔渊炎池。", 0.56, "0.20 一跳重砸|0.78 二跳重砸|1.24 三跳喷发"),
    ("ready", "待机与熔核", "岩拳临战", 2.2, "熔核炙亮、双玄武岩拳前架戒备。", -1, "0.55 蓄热|1.65 稳层"),
    ("inspect", "待机与熔核", "开层泄热", 2.5, "逐层错位旋转展示灼热岩浆缝，随后清脆合拢。", 1.15, "0.55 旋层泄热|1.35 火星四溅|2.05 合拢"),
    ("walk", "手风琴跃行", "沉重短跃", 1.25, "减速时低幅刚性短跳，岩板分层紧凑厚重。", -1, "0.16 蓄压|0.56 短跃|0.96 压实"),
    ("sprint", "手风琴跃行", "熔岩疾跃", 0.68, "高速连跃时前倾大跨度分层推进，熔核耀眼。", -1, "0.08 压层|0.36 疾跃"),
    ("attack2", "熔核拳与裂生", "普攻 · 左熔核勾砸", 0.84, "左玄武岩拳反向重砸，刚猛连贯。", 0.35, "0.14 左拧|0.35 左拳重砸|0.62 回正"),
    ("crit", "熔核拳与裂生", "暴击 · 双岩拳崩地", 1.02, "双玄武岩拳高举过顶齐砸地面，震裂炽焰。", 0.44, "0.18 举拳|0.44 双拳崩地|0.78 回稳"),
    ("passive_hearth", "熔核拳与裂生", "熔核裂生 · 三小块重组", 1.65, "被动致死分裂演示：分裂出三只活跃小熔核环绕弹跳后汇聚重生！", 0.72, "0.26 裂生三小熔核|0.82 三核环跃|1.35 汇聚重燃"),
    ("hurt", "反应与个性", "受击 · 岩层错位", 0.64, "受击时上层岩板惯性后滑错位，随即咔嗒归位。", 0.14, "0.14 岩板错位|0.40 咔嗒归位"),
    ("stun", "反应与个性", "眩晕 · 散层晃动", 1.80, "五层岩板松脱左右错位晃动，双晶眼闪烁。", 0.28, "0.25 散层|1.32 归整"),
    ("death", "反应与个性", "阵亡 · 碎裂三小块", 1.95, "熔核骤熄、五层岩板轰然压碎散开，露出三只休眠小熔核。", 1.18, "0.38 裂解|1.18 岩板崩塌|1.76 静止"),
    ("respawn", "反应与个性", "复生 · 三核重铸岩身", 1.90, "接续阵亡末帧，三只小熔核炽亮升腾重铸五层玄武岩身！", 1.05, "0.42 三核汇聚|1.05 岩层重铸|1.68 稳立"),
    ("recall", "反应与个性", "回城 · 熔炉旋升", 3.05, "五层岩板逆向螺旋悬浮开启露出耀眼熔核，炽光回城。", 1.52, "0.60 旋层|1.52 熔炉全开|2.55 合拢"),
    ("taunt", "反应与个性", "挑衅 · 双拳擂岩喷火", 2.25, "双岩拳交替重捶胸板，顶层掀起喷出一股熔焰示威。", 1.05, "0.46 擂胸|1.05 掀顶喷焰|1.88 闭层"),
    ("w_single", "熔岩技能", "三连跃 · 单跳循环", 0.78, "单独拆解单次手风琴熔岩弹跃的空中分层细节。", -1, "0.12 蓄压|0.40 悬空分层|0.68 落地引燃"),
]
MC_LOOPS = {"idle", "ready", "walk", "move", "sprint", "w_single"}
MC_SKILLS = {"w_single": "w", "passive_hearth": "hearth"}


def _mc_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_red", "#fff0b5", "#ff5218cc", radius=3.4, parent="root")
    add_burst(bones, "fx_burst", "#ffeba8", "#f04512cc", radius=5.6, parent="root")
    add_ring(bones, "fx_lava_wave", "#ff7722cc", "#942214cc", radius=13.0, segs=10, thick=1.3, height=0.6, parent="root")
    add_beam(bones, "fx_lava_vent", "#ffdf78", "#e84014cc", length=24.0, width=2.8, parent="root")
    add_ring(bones, "fx_caldera", "#ff5a18cc", "#4a1c18cc", radius=15.0, segs=10, thick=1.6, height=1.2, parent="root")
    for i in range(3):
        add_minion_cube(bones, f"fx_mini_{i}", "#3d1e1c", "#ff9e2c", size=4.6, parent="root")


def _mc_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p: dict = {}
    init_fx(bones, p)
    is_loop = cid in MC_LOOPS
    wave = tau * u if is_loop else 0.0
    delayed = sin(wave)
    lift = load = gap = twist = lean = lunge = thrust = hammer = heat = fall_d = 0.0
    attack_side = 0

    if cid == "idle":
        heat, twist, gap = 0.35 * delayed, 3.5 * delayed, 0.05 * (1.0 - cos(wave))
    elif cid == "ready":
        heat, gap, load = 0.75, 0.16, 0.12
    elif cid == "inspect":
        m = window(u, 0.14, 0.30, 0.68, 0.86)
        gap, twist, heat = 0.65 * m, 42.0 * sin(tau * u) * m, 1.0 * m
    elif cid in ("walk", "move", "sprint", "w_single"):
        amp = 0.60 if cid == "walk" else 1.32 if cid == "sprint" else 1.18 if cid == "w_single" else 1.0
        lift = 5.2 * amp * arc(u, 0.18, 0.78)
        gap = (0.58 * pulse(u, 0.12, 0.28, 0.50) + 0.34 * pulse(u, 0.42, 0.65, 0.80)) * amp
        load = (0.78 * pulse(u, 0, 0.13, 0.23) + 0.84 * pulse(u, 0.70, 0.82, 0.96)) * min(1.15, amp)
        twist, lean, heat = 6.0 * delayed, 0.48 * lift, 0.7 * arc(u, 0.18, 0.78)
    elif cid in ("attack", "attack2", "crit"):
        wind, hit, echo = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.42, 0.66), pulse(u, 0.44, 0.62, 0.92)
        attack_side = -1 if cid == "attack2" else 0 if cid == "crit" else 1
        pwr = 1.35 if cid == "crit" else 1.0
        twist = (1 if attack_side >= 0 else -1) * (23.0 * wind - 20.0 * hit + 6.0 * echo)
        gap, load = 0.30 * wind + 0.14 * echo, (0.42 * wind + 0.58 * hit) * pwr
        thrust, lunge, lean, heat = (hit - 0.33 * wind) * pwr, hit * pwr, 5.0 * hit - 2.8 * wind, 1.0 * hit * pwr
        if cid == "crit":
            hammer = -1.1 * wind + 1.15 * hit
            if 0.34 <= u <= 0.72:
                fx_emit(p, "fx_burst", (0, -4.0, -13.0), (0, u * 220, 0), 1.15 * pulse(u, 0.34, 0.46, 0.72))
    elif cid == "passive_hearth":
        sh = window(u, 0.12, 0.28, 0.72, 0.88)
        load, gap, heat = 1.1 * sh, 0.9 * pulse(u, 0.72, 0.84, 0.98), 1.4 * sh
        for i in range(3):
            ang = i * tau / 3.0 + u * 4.5
            rad = 10.5 * sh
            hop = 4.2 * abs(sin(tau * 3.0 * u + i)) * sh
            fx_emit(p, f"fx_mini_{i}", (cos(ang) * rad, -hop, sin(ang) * rad), (0, degrees(-ang), 0), sh)
    elif cid == "q":
        wind, hit, echo = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.44, 0.68), pulse(u, 0.46, 0.66, 0.92)
        lift = 3.4 * arc(u, 0.14, 0.44)
        twist, gap, load = -8.0 * wind + 7.0 * hit, 0.88 * wind + 0.28 * echo, 1.2 * hit
        hammer, heat, thrust, lunge = -1.28 * wind + 1.22 * hit - 0.38 * echo, hit + 0.6 * echo, 0.9 * hit, 0.85 * hit
        lean = -4.0 * wind + 7.5 * hit
        if 0.38 <= u <= 0.86:
            fx_emit(p, "fx_lava_wave", (0, -0.45, -10.0), (0, u * 140, 0), 1.15 * window(u, 0.38, 0.48, 0.74, 0.86))
            fx_emit(p, "fx_burst", (0, -3.5, -10.0), (0, u * 240, 0), 1.15 * pulse(u, 0.38, 0.48, 0.68))
    elif cid == "w":
        # 熔岩弹射：扎克橡筋蓄力压扁 -> 超高陨石弹射抛物线 -> 轰然重砸击飞
        charge = window(u, 0.04, 0.16, 0.30, 0.40)
        flight = arc(u, 0.36, 0.74)
        slam = pulse(u, 0.70, 0.78, 0.94)
        load = 1.45 * charge + 1.35 * slam
        lift = 13.5 * flight
        gap = 1.25 * flight + 0.35 * slam
        lean = -6.0 * charge + 14.0 * flight + 5.0 * slam
        twist = -18.0 * charge + 28.0 * flight
        hammer = 0.85 * charge - 1.35 * flight + 1.2 * slam
        heat = 1.1 * charge + 1.55 * flight + 1.4 * slam
        lunge = 1.8 * flight + 0.8 * slam
        if 0.68 <= u <= 0.94:
            fx_emit(p, "fx_lava_wave", (0, -0.45, -4.0), (0, u * 180, 0), 1.25 * slam)
            fx_emit(p, "fx_burst", (0, -6.0, -4.0), (0, u * 300, 0), 1.35 * slam)
    elif cid == "e":
        wind, hit = pulse(u, 0, 0.22, 0.38), pulse(u, 0.24, 0.42, 0.70)
        vent = pulse(u, 0.22, 0.42, 0.86)
        gap, load, heat = 0.90 * vent, 0.6 * wind + 0.45 * pulse(u, 0.68, 0.80, 0.98), 1.55 * vent
        twist, lean, thrust, hammer = -12.0 * wind + 8.0 * hit, 2.0 * wind - 3.5 * hit, -0.42 * vent, -0.85 * wind + 0.65 * hit
        if 0.30 <= u <= 0.84:
            fx_emit(p, "fx_lava_vent", (0, -10.5, -7.0), (0, 0, 0), 1.15 * window(u, 0.30, 0.42, 0.70, 0.84))
    elif cid == "r":
        # 熔渊连震：扎克动感弹球式三连腾空重砸 + 火山熔岩环爆裂
        for i, (a, b) in enumerate(((0.08, 0.36), (0.38, 0.64), (0.66, 0.92))):
            air = arc(u, a, b)
            lift += (9.6 - i * 0.7) * air
            gap += 1.05 * air
            hit_i = pulse(u, b - 0.04, b + 0.01, b + 0.09)
            load += 1.15 * hit_i
            twist += (1 - 2 * (i % 2)) * 22.0 * air
            lean += 4.5 * air
            hammer -= 0.95 * air
            heat += 1.35 * air + 0.7 * hit_i
            if b - 0.04 <= u <= b + 0.12:
                fx_emit(p, "fx_caldera", (0, -0.45, 0), (0, i * 60 + u * 200, 0), (1.0 + 0.15 * i) * hit_i)
                fx_emit(p, "fx_burst", (0, -6.0, 0), (0, u * 300, 0), 1.2 * hit_i)
        load += 0.90 * pulse(u, 0, 0.06, 0.12)
    elif cid == "hurt":
        snap = pulse(u, 0, 0.20, 0.56)
        lean, twist, gap = -7.0 * snap, 18.0 * snap, 0.45 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 2.5 * u) * env
        gap, twist, lean = 0.45 * env, 24.0 * sw, 5.0 * sw
    elif cid == "death":
        fall_d = death_progress(u)
        load, twist = 1.65 * fall_d, 28.0 * fall_d
        for i in range(3):
            ang = i * tau / 3.0 + 0.4
            fx_emit(p, f"fx_mini_{i}", (cos(ang) * 9.5 * fall_d, 0.0, sin(ang) * 9.5 * fall_d), (0, degrees(-ang), 0), fall_d)
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        load, twist, heat = 1.65 * fall_d, 28.0 * fall_d, 1.2 * pulse(u, 0.35, 0.65, 0.92)
        for i in range(3):
            ang = i * tau / 3.0 + 0.4
            fx_emit(p, f"fx_mini_{i}", (cos(ang) * 9.5 * fall_d, -2.5 * arc(u, 0.30, 0.78), sin(ang) * 9.5 * fall_d), (0, degrees(-ang), 0), fall_d)
    elif cid == "recall":
        rv = window(u, 0.14, 0.34, 0.70, 0.90)
        gap, lift, heat = 1.1 * rv, 4.5 * rv, 1.4 * rv
        twist = 360.0 * smooth(clamp((u - 0.18) / 0.60))
        if 0.16 <= u <= 0.92:
            fx_emit(p, "fx_caldera", (0, -0.45, 0), (0, u * 220, 0), 1.0 * window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        rv = window(u, 0.14, 0.30, 0.68, 0.88)
        hammer = 0.85 * sin(tau * 4.0 * u) * rv
        gap, heat = 0.85 * rv, 1.5 * rv
        if 0.38 <= u <= 0.76:
            fx_emit(p, "fx_flash_red", (0, -18.0, 0), (0, u * 300, 0), 1.15 * pulse(u, 0.38, 0.54, 0.76))
    else:
        raise ValueError(cid)

    p["body"] = [0, 0, 0, 0, -lift, -2.0 * lunge]
    stack = clamp(1.0 - 0.206 * load, 0.52, 1.2)
    width = 1.0 / sqrt(stack)
    for i in range(5):
        a = i / 4.0
        trail = sin(2.0 * wave - a) - sin(-a)
        open_y = gap * (2.34 * i + (0.36 * trail if i else 0.0))
        if cid == "e" and i >= 3:
            open_y += 2.9 * gap
        y = (1.0 - stack) * (5.71 * i + 4.287) - open_y
        p[f"layer_{i}"] = [a * lean * 0.8, twist * a, trail * a * 0.9, 0, y, -a * lean, width, stack, width]
        if i < 4:
            p[f"seam_{i}"] = [0, twist * 0.13, 0, 0, -0.52 * gap, 0, 1.0 + 0.043 * heat, 1.0 + 0.43 * gap, 1.0 + 0.043 * heat]
    height_c = stack + 0.325 * gap
    p["core"] = [0, twist * 0.64, 0, 0, -13.4 * (height_c - 1.0), -lean * 0.5 - 0.56 * heat,
                 1.0 + 0.14 * heat, height_c, 1.0 + 0.14 * heat]
    for sign, side in ((-1, "right"), (1, "left")):
        pw = thrust * (-0.31 if (attack_side == 1 and sign == 1) or (attack_side == -1 and sign == -1) else 1.0)
        p["cuff_" + side] = [48.0 * hammer, sign * (13.0 * pw - 18.0 * gap), -sign * 13.0 * hammer,
                             sign * 0.93 * gap, 0.8 * hammer, -0.45 * pw, 1.0 + 0.1 * heat, 1.0, max(0.4, 1.0 + 0.8 * pw)]
        p["basalt_fist_" + side] = [-15.0 * hammer + 7.0 * delayed, 0, sign * 26.0 * pw, 0, 0, -0.74 * pw,
                                    max(0.4, 1.0 + 0.22 * pw), max(0.4, 1.0 + 0.2 * pw), max(0.4, 1.0 - 0.08 * pw)]
        p["lens_" + side] = [0, 0, sign * (8.0 * heat + 3.0 * delayed), 0, 0, -0.22 * heat, 1.0, max(0.4, 1.0 - 0.18 * heat), 1.0]
    return {k: v for k, v in p.items() if k in bones}


# ===========================================================================
# 48 SHULKER (潜影贝) — 20 clips
# ===========================================================================
SH_STATES = [
    ("idle", "待机与窥视", "精密甲壳 · 轻旋窥视", 3.4, "上壳微旋轻启露出内核头颅左右窥探，随后干脆闭合一拍。", -1, "0.9 左窥|2.4 右窥合瓣"),
    ("move", "甲壳机动", "双护甲划浮", 1.20, "左右侧护甲如机械双桨交替拍推，上壳延迟轻晃随行。", -1, "0.0 划推|0.60 回翼"),
    ("attack", "空螺芯与合瓣", "普攻 · 空螺芯射星", 0.82, "上壳旋开、头颅探前吐出制导星螺弹，随即收壳稳姿。", 0.34, "0.14 旋启|0.34 射出星螺|0.60 回合"),
    ("q", "机械技能", "指令：追踪弹", 0.98, "奥莉安娜式指令操控离体紫晶壳核飞抵目标位，并从壳核射出拐弯追踪弹。", 0.40, "0.16 旋盖指令|0.40 壳核飞出悬停|0.74 射出追踪弹"),
    ("w", "机械技能", "指令：失重场", 1.25, "远程指令紫晶壳核展开反重力失重场，令场内敌军垂直漂浮后重摔落地。", 0.52, "0.20 蓄压指令|0.52 远程壳核起失重场|0.96 落定"),
    ("e", "机械技能", "指令：折跃盒", 0.95, "指令紫晶壳核飞附友军展开护盾并化作次元折跃盒，友军可一键瞬移归位。", 0.38, "0.14 旋盖开盒|0.38 壳核飞附套盾|0.76 折跃共鸣"),
    ("r", "机械技能", "指令：空间折叠", 1.50, "上下甲壳反向 90° 旋张引动远端紫晶壳核展开次元奇点，将敌军折叠拽聚中心。", 0.62, "0.26 90°反旋指令|0.62 壳核奇点折叠|1.14 空间回弹"),
    ("ready", "待机与窥视", "半开戒备", 2.2, "上壳保持精准 30° 悬启角，空螺芯锁定正前。", -1, "0.55 悬启|1.65 稳浮"),
    ("inspect", "待机与窥视", "90°精密自检", 2.6, "上壳精准旋升至 90° 检视侧甲与核心，咔嗒回正。", 1.20, "0.55 旋升90°|1.35 侧甲舒展|2.15 咔嗒合回"),
    ("walk", "甲壳机动", "精密慢浮", 1.55, "减速时缓慢贴地悬浮平移，双护甲轻柔扇动。", -1, "0.0 缓升|0.78 缓降"),
    ("sprint", "甲壳机动", "闭合疾浮", 0.82, "高速转移时收紧上壳呈流线紫盒疾速滑浮。", -1, "0.0 疾滑|0.41 拍推"),
    ("attack2", "空螺芯与合瓣", "普攻 · 旋盖连射", 0.82, "上壳顺势反旋连发第二枚星螺弹，机械感十足。", 0.34, "0.14 反旋|0.34 连射|0.60 回位"),
    ("crit", "空螺芯与合瓣", "暴击 · 90°全开重星", 1.00, "上壳全开 90° 暴露完整核心，射出高亮追踪大星弹。", 0.42, "0.18 全开90°|0.42 重星发射|0.76 合瓣"),
    ("passive_shell", "空螺芯与合瓣", "合瓣 · 严丝合缝盾", 1.00, "受击瞬间缩头严密合拢上下甲瓣，弹出紫金护盾环。", 0.40, "0.16 严密合瓣|0.40 护盾闪亮|0.78 复启"),
    ("hurt", "反应与个性", "受击 · 惊缩闭合", 0.62, "受击瞬间像贝壳惊缩猛合上壳，随即探头回瞪。", 0.14, "0.14 惊缩合瓣|0.40 探头"),
    ("stun", "反应与个性", "眩晕 · 错盖晃动", 1.80, "上壳与下壳错位卡滞来回轻撞，内核头晕目眩。", 0.28, "0.25 错盖|1.32 校准"),
    ("death", "反应与个性", "阵亡 · 碎甲敞落", 1.95, "上壳大幅倾斜脱落停在旁侧，核心头颅萎缩熄灭。", 1.18, "0.40 失衡|1.18 敞落静止|1.76 静止"),
    ("respawn", "反应与个性", "复生 · 磁吸重拼合", 1.90, "接续阵亡末帧，上下甲壳与侧甲磁吸归位旋升复原！", 1.05, "0.42 磁吸归位|1.05 旋升复原|1.68 悬稳"),
    ("recall", "反应与个性", "回城 · 魔方旋合", 3.10, "上下甲壳如魔方高速反向旋转升空，伴随重力环归返终界。", 1.55, "0.60 反旋|1.55 魔方升空|2.60 落稳"),
    ("taunt", "反应与个性", "挑衅 · 躲猫猫戏弄", 2.25, "快速开合上壳三次探头左右鬼祟偷瞄戏弄对手！", 1.05, "0.42 一窥|1.05 二窥|1.68 三窥合瓣"),
]
SH_LOOPS = {"idle", "ready", "walk", "move", "sprint"}
SH_SKILLS = {"passive_shell": "passive"}


def _sh_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_void", "#fff8dc", "#c46effcc", radius=3.0, parent="body")
    add_burst(bones, "fx_burst", "#fff2d0", "#a654f0cc", radius=4.8, parent="body")
    add_orb(bones, "fx_bullet", "#fffbe0", "#d4a8ffdd", radius=2.4, parent="body")
    add_ring(bones, "fx_antigrav", "#f5e4ffcc", "#9d5cf2cc", radius=11.5, segs=8, thick=1.1, height=0.5, parent="root")
    add_ring(bones, "fx_grav_well", "#c684ffcc", "#4f1e8acc", radius=14.0, segs=10, thick=1.4, height=0.6, parent="root")


def _sh_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p: dict = {}
    init_fx(bones, p)
    is_loop = cid in SH_LOOPS
    phase = tau * u if is_loop else 0.0
    float_up = 2.45 + 0.70 * sin(phase)
    slide = 0.30 * sin(2.0 * phase)
    open_by = 1.10 + 0.44 * sin(phase - 0.5)
    pitch, turn, roll = 1.7 * sin(phase - 0.6), 0.0, 2.6 * sin(phase - 0.2)
    wind, swing, head_yaw, tilt, peek, guards_out = 4.5 * sin(phase), 5.0 + 6.0 * sin(phase - 0.4), 4.0 * sin(phase - 0.7), 0.0, 0.85, 0.0

    if cid == "idle":
        head_yaw += 21.0 * pulse(u, 0.12, 0.29, 0.49) - 15.0 * pulse(u, 0.53, 0.71, 0.86)
        open_by -= 2.2 * pulse(u, 0.77, 0.84, 0.96)
        tilt = 3.4 * pulse(u, 0.22, 0.41, 0.58)
    elif cid == "ready":
        open_by, wind, peek = 2.6, 30.0, 1.4
    elif cid == "inspect":
        m = window(u, 0.14, 0.34, 0.68, 0.88)
        open_by, wind, guards_out, swing = 1.1 + 4.4 * m, 90.0 * m, 1.8 * m, 38.0 * m
    elif cid in ("walk", "move", "sprint"):
        mk = 0.55 if cid == "walk" else 1.32 if cid == "sprint" else 1.0
        st = sin(2.0 * phase)
        open_by += (-1.2 if cid == "sprint" else -0.7 + 0.75 * st)
        tilt, swing, pitch = 6.0 * mk * sin(2.0 * phase - 0.9), swing + (-21.0 + 9.0 * st) * mk, pitch + (8.0 + 4.0 * st) * mk
        turn += 6.0 * mk * sin(phase - 0.4)
        roll += 8.0 * mk * sin(phase)
    elif cid in ("attack", "attack2", "crit"):
        big = cid == "crit"
        ready, shoot, after = pulse(u, 0, 0.28, 0.42), pulse(u, 0.27, 0.42, 0.64), pulse(u, 0.44, 0.60, 0.88)
        open_by += -0.8 * ready + (4.2 if big else 2.2) * shoot - 0.9 * after
        wind += (-28.0 if big else -8.0) * ready + (90.0 if cid == "crit" else 56.0 if cid == "q" else -32.0 if cid == "attack2" else 22.0) * shoot
        peek += (2.1 if big else 1.6) * shoot - 1.1 * after
        swing += 22.0 * shoot
        slide += 0.9 * ready - 2.1 * shoot + 1.4 * after
        if 0.36 <= u <= 0.86:
            ft = (u - 0.36) / 0.50
            fx_emit(p, "fx_bullet", (sin(tau * ft) * 2.5, 11.0 - 2.5 * sin(pi * ft), -8.0 - 22.0 * ft),
                    (ft * 320, ft * 240, 0), (1.15 if big else 0.78) * window(u, 0.36, 0.42, 0.78, 0.86))
    elif cid == "q":
        # 指令：追踪弹（发条指令核心飞抵目标位悬停并放出拐弯追踪弹）
        ready, shoot, hold = pulse(u, 0, 0.24, 0.38), pulse(u, 0.24, 0.40, 0.64), window(u, 0.32, 0.48, 0.80, 0.94)
        open_by += -0.9 * ready + 3.6 * shoot + 1.4 * hold
        wind += -32.0 * ready + 52.0 * shoot
        peek += 2.0 * shoot
        guards_out = 1.6 * shoot
        swing += 28.0 * shoot
        slide += 0.8 * ready - 1.8 * shoot
        if 0.30 <= u <= 0.92:
            fly = smooth(clamp((u - 0.30) / 0.28))
            fx_emit(p, "fx_bullet", (0, 11.0 - 2.0 * sin(pi * fly), -8.0 - 15.0 * fly),
                    (u * 240, u * 360, 0), 1.2 * window(u, 0.30, 0.38, 0.82, 0.92))
            if 0.58 <= u <= 0.90:
                fx_emit(p, "fx_flash_void", (sin((u - 0.58) * 18.0) * 3.5, 10.0, -23.0 - 6.0 * ramp(u, 0.58, 0.88)),
                        (0, u * 380, 0), 0.95 * pulse(u, 0.58, 0.72, 0.90))
    elif cid == "w":
        # 指令：失重场（指令远端紫晶壳核展开反重力失重场）
        ready, shoot, lift = pulse(u, 0, 0.24, 0.38), pulse(u, 0.26, 0.44, 0.66), window(u, 0.28, 0.48, 0.80, 0.94)
        open_by += -1.6 * ready + 4.4 * shoot + 1.8 * lift
        float_up += -0.8 * ready + 3.8 * lift
        wind += -18.0 * ready + 56.0 * lift
        pitch += 8.0 * ready - 14.0 * lift
        guards_out, swing = 1.8 * lift, 48.0 * lift
        if 0.26 <= u <= 0.94:
            ak = window(u, 0.26, 0.40, 0.80, 0.94)
            fx_emit(p, "fx_bullet", (0, 10.5 - 3.0 * lift, -16.0), (0, u * 360, 0), 1.15 * ak)
            fx_emit(p, "fx_antigrav", (0, -2.5 - 7.5 * ramp(u, 0.30, 0.88), -16.0), (0, u * 260, 0), 1.25 * ak)
    elif cid == "e":
        # 指令：折跃盒（指令紫晶壳核飞附友军并张开次元折跃环）
        ready, send = pulse(u, 0, 0.20, 0.34), window(u, 0.20, 0.38, 0.74, 0.94)
        open_by += -1.0 * ready + 3.8 * send
        peek += 1.6 * send
        wind += -24.0 * ready + 45.0 * send
        float_up += 2.2 * send
        swing, guards_out = 52.0 * send, 2.4 * send
        if 0.22 <= u <= 0.92:
            fly = smooth(clamp((u - 0.22) / 0.26))
            fx_emit(p, "fx_bullet", (0, 11.0, -6.0 - 13.0 * fly), (0, u * 320, 0), 1.15 * send)
            fx_emit(p, "fx_flash_void", (0, 11.0, -6.0 - 13.0 * fly), (0, -u * 340, 0), 1.25 * pulse(u, 0.36, 0.56, 0.88))
            fx_emit(p, "fx_antigrav", (0, -0.45, -19.0), (0, u * 240, 0), 1.05 * window(u, 0.40, 0.52, 0.80, 0.92))
    elif cid == "passive_shell":
        ready, shield = pulse(u, 0, 0.22, 0.36), window(u, 0.20, 0.38, 0.68, 0.94)
        open_by = -1.2 * shield
        peek = -1.4 * shield
        float_up += 1.4 * shield
        swing, guards_out = 58.0 * shield, 2.4 * shield
        if 0.24 <= u <= 0.88:
            fx_emit(p, "fx_flash_void", (0, 12.0, 0), (0, u * 280, 0), 1.2 * shield)
    elif cid == "r":
        # 指令：空间折叠（90°反旋指令远端紫晶壳核展开奇点骤缩爆发）
        mass, slam, bounce = pulse(u, 0, 0.28, 0.42), window(u, 0.34, 0.46, 0.64, 0.84), pulse(u, 0.58, 0.74, 0.98)
        open_by += 5.4 * mass - 3.4 * slam + 1.2 * bounce
        wind += -90.0 * mass + 14.0 * bounce
        turn += 24.0 * mass
        peek += 0.6 * mass - 3.2 * slam
        guards_out, swing = 2.6 * mass - 0.8 * slam, 50.0 * mass - 16.0 * slam
        float_up += 4.2 * mass - 1.8 * slam + 1.5 * bounce
        if 0.22 <= u <= 0.94:
            wk = window(u, 0.22, 0.36, 0.80, 0.94)
            pull = 1.45 - 0.95 * smooth(clamp((u - 0.36) / 0.22))
            fx_emit(p, "fx_bullet", (0, 11.0, -16.0), (u * 360, -u * 360, 0), 1.3 * wk)
            fx_emit(p, "fx_grav_well", (0, -0.45, -16.0), (0, -u * 420, 0), max(0.35, pull) * wk)
            fx_emit(p, "fx_burst", (0, 10.0, -16.0), (0, u * 300, 0), 1.35 * pulse(u, 0.50, 0.60, 0.80))
    elif cid == "hurt":
        snap = pulse(u, 0, 0.20, 0.56)
        open_by, peek, slide = -1.6 * snap, -1.6 * snap, 2.8 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 3.0 * u) * env
        wind, tilt, roll = 32.0 * sw, 14.0 * sw, 14.0 * sw
    elif cid == "death":
        d = death_progress(u)
        float_up = 2.45 * (1.0 - d)
        open_by = 1.1 + 3.2 * d
        tilt, wind, guards_out = 52.0 * d, 48.0 * d, 2.2 * d
        peek = -2.2 * d
    elif cid == "respawn":
        d = respawn_progress(u)
        float_up = 2.45 * (1.0 - d)
        open_by = 1.1 + 3.2 * d
        tilt, wind, guards_out = 52.0 * d, 48.0 * d, 2.2 * d
        peek = -2.2 * d
    elif cid == "recall":
        rv = window(u, 0.14, 0.34, 0.70, 0.90)
        float_up += 5.0 * rv
        open_by += 3.6 * rv
        wind = 360.0 * smooth(clamp((u - 0.16) / 0.64))
        if 0.16 <= u <= 0.92:
            fx_emit(p, "fx_grav_well", (0, -0.45, 0), (0, u * 260, 0), 1.0 * window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        p1, p2, p3 = pulse(u, 0.10, 0.20, 0.30), pulse(u, 0.36, 0.48, 0.60), pulse(u, 0.64, 0.76, 0.90)
        open_by = -1.0 + 4.4 * max(p1, p2, p3)
        head_yaw = 32.0 * p1 - 32.0 * p2 + 24.0 * p3
        wind = 45.0 * (p1 - p2 + p3)
    else:
        raise ValueError(cid)

    aperture = clamp((5.9 + 1.39 * open_by) / 6.4, 0.26, 1.0)
    p["body"] = _buoy((0, 12.5, 0), pitch, turn, roll, 0, -float_up, slide)
    p["lid"] = [tilt, wind, -0.28 * roll, 0, -open_by, -0.12 * peek]
    p["shell"] = [0, -0.45 * wind, 0, 0, 0.39 * open_by, 0.12 * peek]
    p["head"] = [-pitch * 0.63, head_yaw, -0.54 * roll, 0, -0.3 * open_by, -peek, 1.0, aperture, 1.0]
    p["guard_left"] = [tilt, -swing * 0.38, -swing - 0.5 * roll, guards_out, 0, -0.15 * peek]
    p["guard_right"] = [tilt, swing * 0.38, swing - 0.5 * roll, -guards_out, 0, -0.15 * peek]
    return p


# ===========================================================================
# Module interface for pipeline.py
# ===========================================================================
def viewing_order(rig_id: str) -> list[str]:
    if rig_id == "slime":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint",
            "attack", "attack2", "crit", "passive_molt",
            "q", "w", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "magma_cube":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint",
            "attack", "attack2", "crit", "passive_hearth",
            "q", "w", "w_single", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    return [
        "idle", "ready", "inspect", "walk", "move", "sprint",
        "attack", "attack2", "crit", "passive_shell",
        "q", "w", "e", "r",
        "hurt", "stun", "death", "respawn", "recall", "taunt",
    ]


def chains(rig_id: str) -> list[list[str]]:
    if rig_id == "magma_cube":
        return [["death", "respawn"], ["w", "w_single"]]
    return [["death", "respawn"]]


def build_rig(rig_id: str) -> dict:
    if rig_id == "slime":
        return build_studio_payload(
            rig_id, SL_STATES, SL_LOOPS,
            _seam_wrap(lambda b: _sl_pose(b, "idle", 0, SL_STATES[0][3], 0), _sl_pose, SL_LOOPS),
            equip_fn=_sl_equip, skill_map=SL_SKILLS,
        )
    if rig_id == "magma_cube":
        return build_studio_payload(
            rig_id, MC_STATES, MC_LOOPS,
            _seam_wrap(lambda b: _mc_pose(b, "idle", 0, MC_STATES[0][3], 0), _mc_pose, MC_LOOPS),
            equip_fn=_mc_equip, skill_map=MC_SKILLS,
        )
    if rig_id == "shulker":
        return build_studio_payload(
            rig_id, SH_STATES, SH_LOOPS,
            _seam_wrap(lambda b: _sh_pose(b, "idle", 0, SH_STATES[0][3], 0), _sh_pose, SH_LOOPS),
            equip_fn=_sh_equip, skill_map=SH_SKILLS,
        )
    raise ValueError(rig_id)
