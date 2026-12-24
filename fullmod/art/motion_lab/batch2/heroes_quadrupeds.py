"""Wave 2 (Quadruped Beasts): 7 heroes.

27 camel_husk, 28 hoglin, 29 zoglin, 30 killer_rabbit, 31 panda, 32 ravager, 34 zombie_horse.
Every species uses authentic quadruped / leporid / ursine biomechanics (lateral pace vs trot vs
3-beat gallop, 2-link hoof/paw IK, hull-clamped rolling/supine poses, telescoping siege neck),
never generic humanoid rigs.
"""
from __future__ import annotations

from math import acos, atan2, cos, degrees, hypot, pi, sin, tau
from pathlib import Path
import sys

BATCH2_DIR = Path(__file__).resolve().parent
MOTION_LAB_DIR = BATCH2_DIR.parent
for p in (str(BATCH2_DIR), str(MOTION_LAB_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

from motions import archery
from motions.riders import _ik as equine_ik
from motions.wild import (
    _SIDES,
    _add,
    _angles,
    _apply,
    _floor_support,
    _inv,
    _leg,
    _mat,
    _mul,
    _stride as quad_stride,
    _sub,
    _toward,
    _trunk,
)
from weapons import _block, _bone, _taper

from common import (
    HIDE,
    add_burst,
    add_flash,
    add_pillar,
    add_ring,
    add_slash,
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
# SHARED EQUINE / CAMEL ENGINE (27 camel_husk & 34 zombie_horse)
# ===========================================================================
def _eq_stride(q: float, camel: bool, mode: str, fore: bool) -> tuple[float, float]:
    q %= 1.0
    if mode == "walk":
        stance, reach, h = (0.68 if camel else 0.66), (4.0 if camel else 4.2), (3.4 if fore else 2.8)
    elif mode == "sprint":
        stance, reach, h = (0.38 if camel else 0.30), (6.4 if camel else 6.8), (6.6 if fore else 5.4)
    else:
        stance, reach, h = (0.56 if camel else 0.40), (4.8 if camel else 5.4), (5.2 if fore else 4.2)
    if q < stance:
        return (2.0 * q / stance - 1.0) * reach, 0.0
    u = (q - stance) / (1.0 - stance)
    return (1.0 - 2.0 * smooth(u)) * reach, (sin(pi * u) ** 2) * h


def _apply_unridden_equine(
    out: dict,
    bones: dict,
    camel: bool,
    pitch: float,
    yaw: float,
    roll: float,
    side_x: float,
    rise: float,
    travel: float,
    neck: float,
    head_nod: float,
    head_yaw: float,
    jaw: float,
    front_lift: float,
    front_reach: float,
    hind_lift: float,
    hind_reach: float,
    pace: float,
    gait_mode: str,
    beat: float,
    wind: float,
    phase: float,
    fall_d: float = 0.0,
    paw_r: float = 0.0,
    rear_kick: float = 0.0,
) -> None:
    f, g = sin(phase), sin(2.0 * phase)
    step = sin(tau * beat)
    osc = sin(2.0 * tau * beat) if camel else step
    pitch += pace * (1.8 if camel else 4.1) * osc + 0.35 * f
    roll += (4.2 if camel else 2.0) * pace * step
    rise += 0.14 * f + pace * (1.35 * osc - 0.35)
    orient = archery.rot(pitch, yaw, roll)
    pivot = (0.0, 8.2, 0.0)
    shift = archery.sub(pivot, archery.apply(orient, pivot))
    trans = archery.add(shift, (side_x + 0.35 * pace * step, -rise + 0.45, travel))
    out["body"] = [pitch, yaw, roll, *trans]
    out["neck"] = [neck + 1.6 * f - 7.5 * pace * osc, 3.5 * f + head_yaw * 0.45 + 3.0 * wind, 2.5 * f]
    out["head"] = [-0.56 * neck + head_nod + 5.5 * pace * step + 5.0 * wind, head_yaw * 0.55 - 2.5 * g, -2.0 * f]
    out["jaw"] = [-max(0.0, jaw) - 2.0 * max(0.0, f), 0.0, 0.0]
    out["nose_ring"] = [max(0.0, jaw) * 0.55 + 6.5 * g - 11.0 * pace * step, 0.0, 0.0]
    out["tail_0"] = [14.0 * pace + 13.0 * wind + 3.0 * g, 7.0 * f, 12.0 * f + 7.5 * pace * sin(phase + 0.6)]
    for side, sign in (("left", 1), ("right", -1)):
        out["banner_" + side] = [16.0 * pace + 15.0 * wind + 4.0 * g, 0.0, sign * (4.0 + 7.0 * wind) - roll]
        for end in ("front", "hind"):
            front = end == "front"
            stem = f"{side}_{end}_"
            if fall_d > 0.0:
                out[stem + "leg"] = [(-44.0 if front else 38.0) * fall_d, 0.0, sign * 16.0 * fall_d]
                out[stem + "knee"] = [(66.0 if front else -58.0) * fall_d, 0.0, 0.0]
                continue
            leg = bones[stem + "leg"]["offset"]
            knee = bones[stem + "knee"]["offset"]
            if camel:
                ph_off = (0.5 if sign < 0 else 0.0) + (0.075 if front else 0.0)
            elif gait_mode == "walk":
                ph_off = (0.25 if sign > 0 else 0.75) if front else (0.0 if sign > 0 else 0.50)
            elif gait_mode == "sprint":
                ph_off = (0.48 if sign > 0 else 0.62) if front else (0.0 if sign > 0 else 0.14)
            else:
                ph_off = (0.0 if sign > 0 else 0.50) if front else (0.50 if sign > 0 else 0.0)
            stride, clear = _eq_stride(beat + ph_off, camel, gait_mode, front)
            extra_c = (4.8 * paw_r) if (front and sign < 0) else 0.0
            extra_s = (-4.0 * paw_r) if (front and sign < 0) else 0.0
            rk_c = (9.5 * rear_kick) if not front else 0.0
            rk_s = (11.5 * rear_kick) if not front else 0.0
            clear = clear * min(1.0, pace) + (front_lift if front else hind_lift) + extra_c + rk_c
            stride = stride * min(1.0, pace) + (front_reach if front else hind_reach) + extra_s + rk_s
            outer = archery.add(archery.apply(orient, leg), trans)
            low = 8.1 if camel else 8.15
            ground = 24.0
            air = max(0.0, rise - 0.85) if not (front and pitch < -9.0) else 0.0
            high = hypot(knee[1], knee[2])
            depth = leg[2] + stride + travel * 0.68 * smooth(air / 2.0)
            dy, dz = ground - clear - air - outer[1], depth - outer[2]
            thigh, bend = equine_ik(dy, dz, (high, low), 1 if front else -1, atan2(knee[2], knee[1]))
            out[stem + "leg"] = [thigh - pitch, 0.0, 0.0]
            out[stem + "knee"] = [bend, 0.0, 0.0]


# ---------------------------------------------------------------------------
# 27 CAMEL HUSK (骆驼尸壳) — 22 clips
# ---------------------------------------------------------------------------
CH_STATES = [
    ("idle", "待机与警戒", "沙海守望 · 驼铃轻晃", 3.6, "长颈悠然摆动，双旗与鼻环随沙风起伏。", -1, "0.9 仰首|2.4 轻晃驼铃"),
    ("move", "步态与转向", "同侧踱步", 0.96, "骆驼特有的同侧前后腿同步踱步，躯干左右轻摇。", -1, "0.0 左侧同出|0.48 右侧同出"),
    ("attack", "普攻与被动", "普攻 · 沙海驼蹄", 0.88, "沉颈借重后前蹄猛踏，鼻环与双旗随惯性甩出。", 0.36, "0.14 蓄蹄|0.36 驼蹄重踏|0.64 回稳"),
    ("q", "技能与变招", "平沙长冲", 1.15, "低首迈开长腿沿直线高速长冲跃进 8 格，可载后座乘客一同冲刺。", 0.42, "0.18 沉肩蓄势|0.42 平沙长冲|0.86 制动"),
    ("w", "技能与变招", "风沙行帐", 1.15, "扬起风沙护罩为自身与后座乘客提供护盾并解除减速，震开贴身敌人。", 0.42, "0.18 伏背护驾|0.42 风沙行帐展开|0.85 稳立"),
    ("e", "技能与变招", "旋身扬蹄", 1.20, "重心前移猛然扬起双后蹄扇形蹬踏，降攻速并禁锢贴身追兵。", 0.48, "0.20 压前蓄力|0.48 旋身双蹄蹬踏|0.88 落蹄"),
    ("r", "技能与变招", "王陵沙舟", 1.55, "开启行军沙暴并二段载客腾空跃向目标区域重砸，击飞大片敌军。", 0.68, "0.22 蓄蹲|0.42 腾空最高点|0.68 沙舟重砸|1.18 回稳"),
    ("ready", "待机与警戒", "临战戒备", 2.4, "压低重心张开鼻翼，随时准备踏沙拦截。", -1, "0.6 沉肩|1.8 吐息"),
    ("inspect", "待机与警戒", "抖沙响铃", 2.7, "左右剧烈甩颈抖落肩背浮沙，驼铃清脆回响。", 1.25, "0.60 低首|1.25 甩颈抖沙|2.20 回正"),
    ("walk", "步态与转向", "沙漠缓行", 1.45, "减速时的沉稳长步踱行，落蹄厚重不滑。", -1, "0.0 左同侧缓步|0.725 右同侧缓步"),
    ("sprint", "步态与转向", "长腿沙驰", 0.72, "高速冲刺时长颈前伸压低风阻，步幅拉至极限。", -1, "0.0 左跃|0.36 右跃"),
    ("turn_l", "步态与转向", "左转绕沙", 0.96, "向左侧倾身踱步切弯，颈部领先看向内弯。", -1, "0.0 左倾|0.48 过弯"),
    ("turn_r", "步态与转向", "右转绕沙", 0.96, "向右侧倾身踱步切弯，旗帜向外扬起。", -1, "0.0 右倾|0.48 过弯"),
    ("attack2", "普攻与被动", "普攻 · 甩首重顶", 0.88, "横摆长颈以巨颅侧撞，与前蹄重踏交替输出。", 0.36, "0.14 引颈|0.36 侧颅重顶|0.66 回稳"),
    ("crit", "普攻与被动", "暴击 · 双蹄踏尘", 1.05, "前躯微扬双前蹄齐落重踏，震开金色沙环。", 0.46, "0.18 扬前蹄|0.46 双蹄震地|0.80 卸力"),
    ("passive_bell", "普攻与被动", "驼铃回响 · 护盾", 1.05, "受击瞬间颈铃震颤绽开沙盾环，护佑残血友军。", 0.42, "0.16 铃震|0.42 沙盾绽放|0.80 平息"),
    ("w_solo", "技能与变招", "行帐 · 落单强盾", 1.05, "落单施放时俯身聚沙自围，凝成厚重沙海自保护盾。", 0.44, "0.18 聚沙|0.44 凝成强盾|0.82 回稳"),
    ("hurt", "反应与个性", "受击", 0.65, "受击仰首后退半步，四蹄迅速扎稳沙地。", 0.14, "0.14 受击|0.38 稳蹄"),
    ("stun", "反应与个性", "眩晕", 1.80, "受控时长颈垂落大幅摇摆，双膝微颤。", 0.28, "0.25 失衡|1.30 回神"),
    ("death", "反应与个性", "阵亡 · 跪沙倒伏", 2.00, "前膝先跪入沙中，躯干沉重侧倾倒地。", 1.20, "0.42 前跪|1.20 侧倒|1.78 静止"),
    ("respawn", "反应与个性", "复生 · 踏沙起身", 1.90, "接续阵亡末帧，撑起长腿甩去浮沙重新挺立。", 1.05, "0.42 撑腿|1.05 起身抖沙|1.68 稳立"),
    ("recall", "反应与个性", "回城 · 沙幕归乡", 3.10, "四蹄安详伏地卧沙，风沙环绕驼峰聚能后昂首起身。", 1.55, "0.60 卧沙|1.55 沙幕护体|2.55 挺立"),
    ("taunt", "反应与个性", "挑衅 · 昂首吐沙", 2.30, "高昂长颈张颌发出沙哑低吼，并重踏一蹄扬起沙尘。", 1.05, "0.48 昂首|1.05 吐沙踏蹄|1.90 收势"),
]
CH_LOOPS = {"idle", "ready", "walk", "move", "sprint", "turn_l", "turn_r"}
CH_SKILLS = {"w_solo": "w", "passive_bell": "passive"}


def _ch_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_main", "#fff1c7", "#d89c4acc", radius=3.0, parent="root")
    add_burst(bones, "fx_burst", "#ffefc2", "#c98b3bcc", radius=5.0, parent="root")
    add_ring(bones, "fx_sand_ring", "#e2b568cc", "#9e6b2ecc", radius=13.0, segs=10, thick=1.3, height=0.6, parent="root")
    add_ring(bones, "fx_sand_shield", "#f7dc94bb", "#c28c3ecc", radius=10.0, segs=8, thick=1.0, height=0.5, parent="root")
    # Sand tent canopy over saddle for W
    tent = _bone(bones, "fx_sand_tent", "root")
    _taper(tent, "#d9a85caa", (0, -24, 0), (0, -31, 0), 12.0, 2.0)
    _block(tent, "#f6d78acc", 0, -24.5, 0, 12.5, 1.0, 14.0)


def _ch_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    out: dict = {}
    init_fx(bones, out)
    is_loop = cid in CH_LOOPS
    phase = tau * u if is_loop else 0.0
    pitch = yaw = roll = side_x = rise = travel = 0.0
    neck = head_nod = head_yaw = jaw = 0.0
    f_lift = f_reach = h_lift = h_reach = 0.0
    pace = wind = fall_d = paw_r = rear_kick = 0.0
    gait_mode = "move"
    beat = u

    if cid == "idle":
        head_yaw = 10.0 * sin(phase)
    elif cid == "ready":
        pitch, rise, neck = 3.0, -1.2, 8.0
    elif cid == "inspect":
        sh = window(u, 0.20, 0.34, 0.68, 0.84)
        neck = 12.0 * sh
        head_yaw = 28.0 * sin(tau * 4.0 * u) * sh
        roll = 6.0 * sin(tau * 4.0 * u) * sh
        wind = sh
    elif cid == "walk":
        pace, gait_mode = 0.72, "walk"
    elif cid == "move":
        pace, gait_mode = 1.0, "move"
    elif cid == "sprint":
        pace, gait_mode, neck = 1.32, "sprint", 18.0
    elif cid in ("turn_l", "turn_r"):
        s = 1.0 if cid == "turn_l" else -1.0
        pace, roll, yaw, head_yaw = 1.02, s * 11.0, s * 9.0, s * 18.0
    elif cid == "attack":
        pre, hit, land = pulse(u, 0, 0.24, 0.40), pulse(u, 0.24, 0.41, 0.70), pulse(u, 0.40, 0.50, 0.78)
        pitch = -7.0 * pre + 10.0 * hit
        rise = -0.9 * pre - 1.6 * land
        travel = 1.8 * pre - 3.6 * hit
        neck = -20.0 * pre + 24.0 * hit
        jaw = 14.0 * pre + 8.0 * hit
        f_lift, f_reach, h_lift = 4.5 * pre, -6.5 * hit, 1.5 * hit
        wind = hit
        if 0.36 <= u <= 0.60:
            fx_emit(out, "fx_flash_main", (0, -2.5, -10.0), (0, u * 180, 0), 0.9 * pulse(u, 0.36, 0.44, 0.60))
    elif cid == "attack2":
        pre, hit = pulse(u, 0, 0.24, 0.40), pulse(u, 0.24, 0.42, 0.74)
        yaw = -14.0 * pre + 18.0 * hit
        head_yaw = -26.0 * pre + 34.0 * hit
        neck = 12.0 * hit
        jaw = 18.0 * hit
        travel = 1.4 * pre - 2.6 * hit
        wind = hit
    elif cid == "crit":
        rear = pulse(u, 0.04, 0.26, 0.44)
        slam = pulse(u, 0.38, 0.48, 0.78)
        pitch = -16.0 * rear + 10.0 * slam
        rise = 2.0 * rear - 2.4 * slam
        f_lift = 9.5 * rear
        neck = -18.0 * rear + 22.0 * slam
        jaw = 24.0 * rear + 12.0 * slam
        wind = rear + slam
        if 0.42 <= u <= 0.78:
            fx_emit(out, "fx_sand_ring", (0, -0.4, -7.0), (0, u * 120, 0), 0.85 * pulse(u, 0.42, 0.50, 0.78))
    elif cid == "passive_bell":
        ring_p = pulse(u, 0.12, 0.40, 0.82)
        pitch = -8.0 * ring_p
        neck = -14.0 * ring_p
        head_yaw = 14.0 * sin(tau * 3.0 * u) * ring_p
        wind = ring_p
        if 0.24 <= u <= 0.84:
            fx_emit(out, "fx_sand_shield", (0, -14.0, 0.0), (0, u * 180, 0), 1.05 * pulse(u, 0.24, 0.44, 0.84))
    elif cid == "q":
        pre, drv, land = pulse(u, 0, 0.20, 0.36), window(u, 0.16, 0.30, 0.66, 0.86), pulse(u, 0.62, 0.74, 0.94)
        pace = 1.25 * drv
        gait_mode = "sprint"
        beat = u * 1.9
        pitch = 4.0 * pre - 8.5 * drv + 6.0 * land
        rise = -2.0 * pre + 2.4 * drv - 1.8 * land
        travel = 3.0 * pre - 6.4 * drv
        neck = 28.0 * drv - 10.0 * land
        jaw = 22.0 * drv
        wind = drv
        if 0.28 <= u <= 0.76:
            fx_emit(out, "fx_flash_main", (0, -10.0, -15.0), (0, u * 260, 0), 1.15 * drv)
    elif cid in ("w", "w_solo"):
        solo = cid == "w_solo"
        dip = pulse(u, 0.04, 0.24, 0.44)
        lift = window(u, 0.32, 0.48, 0.76, 0.94)
        pitch = 9.0 * dip - 6.0 * lift
        rise = -5.2 * dip + 1.6 * lift
        neck = 28.0 * dip - 18.0 * lift
        jaw = 12.0 * lift
        wind = lift
        if 0.30 <= u <= 0.90:
            sk = window(u, 0.30, 0.44, 0.76, 0.90)
            if solo:
                fx_emit(out, "fx_sand_shield", (0, -14.0, 0.0), (0, u * 220, 0), 1.25 * sk)
            else:
                fx_emit(out, "fx_sand_tent", (0, 0.0, 1.0), (0, 0, 0), 1.05 * sk)
    elif cid == "e":
        # Authentic turn & double rear-hoof kick!
        pre = pulse(u, 0.02, 0.24, 0.44)
        kick = pulse(u, 0.26, 0.44, 0.74)
        pitch = 20.0 * kick - 8.0 * pre
        yaw = 24.0 * kick
        rise = 1.6 * kick - 1.4 * pre
        travel = -2.0 * kick
        neck = 18.0 * kick - 12.0 * pre
        jaw = 20.0 * kick
        rear_kick = kick
        wind = kick
        if 0.36 <= u <= 0.74:
            fx_emit(out, "fx_burst", (0, -10.0, 16.0), (0, u * 180, 0), 1.05 * pulse(u, 0.36, 0.46, 0.74))
    elif cid == "r":
        crouch = pulse(u, 0.0, 0.14, 0.26)
        jump = arc(u, 0.16, 0.46)
        slam = pulse(u, 0.42, 0.50, 0.80)
        pitch = 8.0 * crouch - 18.0 * jump + 11.0 * slam
        rise = -2.8 * crouch + 11.2 * jump - 3.2 * slam
        travel = 1.8 * crouch - 4.4 * jump - 2.0 * slam
        neck = 14.0 * crouch - 18.0 * jump + 22.0 * slam
        jaw = 26.0 * jump + 16.0 * slam
        f_lift = 7.5 * jump
        h_lift = 6.5 * jump
        wind = jump + slam
        if 0.42 <= u <= 0.90:
            rk = window(u, 0.42, 0.50, 0.74, 0.90)
            grow = 0.5 + 0.85 * ramp(u, 0.42, 0.76)
            fx_emit(out, "fx_sand_ring", (0, -0.45, -2.0), (0, u * 140, 0), rk * grow, (1.1, 0.5, 1.1))
            fx_emit(out, "fx_burst", (0, -5.0, -3.0), (0, u * 200, 0), 1.3 * pulse(u, 0.42, 0.50, 0.68))
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        pitch, roll, travel, neck = -11.0 * snap, 8.0 * snap, 2.8 * snap, -18.0 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 2.5 * u) * env
        pitch, roll, rise, neck, head_yaw = 9.0 * env, 9.0 * sw, -2.0 * env, 24.0 * env, 18.0 * sw
    elif cid == "death":
        fall_d = death_progress(u)
        pitch, roll, rise, side_x, neck = 14.0 * fall_d, 86.0 * fall_d, -9.0 * fall_d, 5.0 * fall_d, 26.0 * fall_d
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        pitch, roll, rise, side_x, neck = 14.0 * fall_d, 86.0 * fall_d, -9.0 * fall_d, 5.0 * fall_d, 26.0 * fall_d
    elif cid == "recall":
        sit = window(u, 0.16, 0.36, 0.70, 0.90)
        rise = -6.8 * sit
        neck = -12.0 * sit
        wind = sit
        if 0.16 <= u <= 0.92:
            fx_emit(out, "fx_sand_ring", (0, -0.4, 0), (0, u * 200, 0), 0.95 * window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        rear = window(u, 0.14, 0.30, 0.62, 0.84)
        pitch, rise, neck, jaw = -12.0 * rear, 1.2 * rear, -22.0 * rear, 28.0 * rear
        paw_r = pulse(u, 0.34, 0.48, 0.70)
        wind = rear
    else:
        raise ValueError(cid)

    _apply_unridden_equine(
        out, bones, True, pitch, yaw, roll, side_x, rise, travel,
        neck, head_nod, head_yaw, jaw, f_lift, f_reach, h_lift, h_reach,
        pace, gait_mode, beat, wind, phase, fall_d=fall_d, paw_r=paw_r, rear_kick=rear_kick,
    )
    return out


# ---------------------------------------------------------------------------
# 34 ZOMBIE HORSE (僵尸马) — 22 clips
# ---------------------------------------------------------------------------
ZH_STATES = [
    ("idle", "待机与警戒", "磷火巡立 · 甩尾刨蹄", 3.6, "幽冥战马呼吸起伏，偶有前蹄轻刨扬起磷火微尘。", -1, "0.9 昂首|2.4 刨蹄"),
    ("move", "步态与转向", "轻捷快步", 0.88, "对角蹄轻盈快步，旗帜与颈骨节奏分明。", -1, "0.0 左前右后|0.44 右前左后"),
    ("attack", "普攻与被动", "普攻 · 磷火铁蹄", 0.84, "扬起左前蹄带磷火猛然蹬踏，同时低首咬向猎物。", 0.35, "0.14 扬蹄|0.35 蹬踏|0.62 回稳"),
    ("q", "技能与变招", "冥火套索", 1.05, "锤石死亡判决式甩颈抛射青焰缰绳套住敌人并持续拖拽拉近。", 0.44, "0.18 扬颈甩索|0.44 套索命中拖拽|0.80 回稳"),
    ("w", "技能与变招", "幽冥鬼鞍", 1.15, "锤石魂引之灯式原地轻扬前蹄向前抛出悬浮青焰鬼鞍，供友军一键拉回。", 0.42, "0.16 轻扬蓄抛|0.42 抛出鬼鞍灯笼|0.86 落蹄"),
    ("e", "技能与变招", "断缰铁蹄", 0.95, "铁蹄踏焰沿直线高速冲锋 5.5 格，撞开敌阵并削减双抗。", 0.36, "0.14 压颈蓄势|0.36 铁蹄破阵冲|0.76 制动"),
    ("r", "技能与变招", "冥途军令", 1.40, "克烈冲啊式吹响号角铺开青焰冥途大道，不可阻挡高速奔袭引领全队突击。", 0.58, "0.22 仰首号令|0.58 冥途大道冲锋|1.08 稳蹄"),
    ("ready", "待机与警戒", "磷火戒备", 2.4, "压低肩背目视前方，磷火铁蹄随时待命冲阵。", -1, "0.6 沉肩|1.8 吐息"),
    ("inspect", "待机与警戒", "扬首长嘶", 2.6, "仰起马首左右甩动鬃旗，发出清越的幽冥嘶鸣。", 1.15, "0.55 仰首|1.15 嘶鸣|2.10 回正"),
    ("walk", "步态与转向", "四拍缓步", 1.42, "减速时四蹄依序迈出，步态优雅且重心稳定。", -1, "0.0 左后|0.36 左前|0.71 右后|1.06 右前"),
    ("sprint", "步态与转向", "幽冥奔袭", 0.66, "三拍全速奔袭带悬空相，马颈伸直如离弦幽影。", -1, "0.0 蹬地腾空|0.33 前蹄接重"),
    ("turn_l", "步态与转向", "左倾压弯", 0.88, "向左侧倾身快步切弯，磷火旗帜向外飘扬。", -1, "0.0 左倾|0.44 过弯"),
    ("turn_r", "步态与转向", "右倾压弯", 0.88, "向右侧倾身快步切弯，视线锁住内弯目标。", -1, "0.0 右倾|0.44 过弯"),
    ("attack2", "普攻与被动", "普攻 · 低首追咬", 0.84, "前探颈颅张颌迅猛追咬，与前蹄蹬踏交替衔接。", 0.34, "0.14 伸颈|0.34 咬合|0.62 收颈"),
    ("crit", "普攻与被动", "暴击 · 磷火重踏", 1.05, "高扬双前蹄同时砸地，迸发青绿磷火冲击。", 0.45, "0.18 双蹄扬起|0.45 磷火暴击|0.80 回稳"),
    ("passive_chase", "普攻与被动", "踏骨长驱 · 追咬回血", 1.05, "追咬减速猎物时幽绿灵火回流躯干恢复生命与能量。", 0.44, "0.18 突进|0.44 噬魂回能|0.82 回稳"),
    ("hurt", "反应与个性", "受击", 0.62, "受击时扬颈后撤半步，双蹄扎地卸去冲力。", 0.14, "0.14 受击|0.38 稳蹄"),
    ("stun", "反应与个性", "眩晕", 1.80, "受控失衡低头晃颈，前后腿微微发软。", 0.28, "0.25 失衡|1.30 回神"),
    ("death", "反应与个性", "阵亡 · 跪倒散火", 1.95, "前腿跪折后重重侧倒，鼻环与旗帜垂落地面。", 1.18, "0.40 跪折|1.18 侧倒|1.76 静止"),
    ("respawn", "反应与个性", "复生 · 磷火重燃", 1.90, "接续阵亡末帧，青焰重燃撑蹄跃起回归待机。", 1.05, "0.42 撑起|1.05 跃立|1.68 稳立"),
    ("recall", "反应与个性", "回城 · 幽冥召骑", 3.10, "高扬前蹄踏出青焰阵纹，在幽冥旋转光环中归返。", 1.60, "0.60 踏阵|1.60 扬蹄聚魂|2.60 落蹄"),
    ("taunt", "反应与个性", "挑衅 · 人立踏焰", 2.30, "高高人立前蹄虚踏两下并甩头嘶鸣挑衅。", 1.05, "0.48 人立|1.05 双踏嘶鸣|1.90 落蹄"),
]
ZH_LOOPS = {"idle", "ready", "walk", "move", "sprint", "turn_l", "turn_r"}
ZH_SKILLS = {"passive_chase": "passive"}


def _zh_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_jade", "#d8ffe8", "#3ce68bcc", radius=3.0, parent="root")
    add_burst(bones, "fx_burst", "#dcffee", "#2cd684cc", radius=4.8, parent="root")
    add_ring(bones, "fx_ghost_hoof", "#66ffb2cc", "#269e6acc", radius=11.5, segs=10, thick=1.1, height=0.5, parent="root")
    add_ring(bones, "fx_shockwave", "#a6ffddbb", "#3ca882cc", radius=13.0, segs=10, thick=1.2, height=0.5, parent="root")


def _zh_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    out: dict = {}
    init_fx(bones, out)
    is_loop = cid in ZH_LOOPS
    phase = tau * u if is_loop else 0.0
    pitch = yaw = roll = side_x = rise = travel = 0.0
    neck = head_nod = head_yaw = jaw = 0.0
    f_lift = f_reach = h_lift = h_reach = 0.0
    pace = wind = fall_d = paw_r = 0.0
    gait_mode = "move"
    beat = u

    if cid == "idle":
        paw_r = pulse(u, 0.58, 0.70, 0.85)
        head_yaw = 8.0 * sin(phase) - 7.0 * paw_r
    elif cid == "ready":
        pitch, rise, neck = 3.5, -0.8, 10.0
    elif cid == "inspect":
        n = window(u, 0.16, 0.34, 0.66, 0.86)
        pitch, neck, jaw = -12.0 * n, -22.0 * n, 30.0 * n
        head_yaw = 14.0 * sin(tau * 2.0 * u) * n
        wind = n
    elif cid == "walk":
        pace, gait_mode = 0.72, "walk"
    elif cid == "move":
        pace, gait_mode = 1.0, "move"
    elif cid == "sprint":
        pace, gait_mode, neck = 1.32, "sprint", 18.0
    elif cid in ("turn_l", "turn_r"):
        s = 1.0 if cid == "turn_l" else -1.0
        pace, roll, yaw, head_yaw = 1.05, s * 13.0, s * 10.0, s * 18.0
    elif cid == "attack":
        pre, hit, land = pulse(u, 0, 0.24, 0.40), pulse(u, 0.24, 0.42, 0.72), pulse(u, 0.40, 0.52, 0.80)
        pitch, rise, travel = -13.0 * pre + 7.0 * hit, 0.8 * pre - 1.3 * land, 2.0 * pre - 2.4 * hit
        neck, jaw = -15.0 * pre + 16.0 * hit, 20.0 * hit
        f_lift, f_reach = 7.0 * pre + 4.0 * hit, -10.0 * hit
        wind = hit
        if 0.34 <= u <= 0.62:
            fx_emit(out, "fx_flash_jade", (0, -3.5, -11.0), (0, u * 200, 0), 0.95 * pulse(u, 0.34, 0.44, 0.62))
    elif cid in ("attack2", "passive_chase"):
        pre, hit = pulse(u, 0, 0.22, 0.38), pulse(u, 0.24, 0.42, 0.74)
        pitch = 4.0 * hit
        travel = 1.6 * pre - 3.8 * hit
        neck = -8.0 * pre + 24.0 * hit
        jaw = 28.0 * pre + 10.0 * hit
        wind = hit
        if cid == "passive_chase" and 0.34 <= u <= 0.78:
            fx_emit(out, "fx_ghost_hoof", (0, -10.0, -4.0), (0, u * 240, 0), 0.82 * pulse(u, 0.34, 0.50, 0.78))
    elif cid == "crit":
        rear = pulse(u, 0.04, 0.26, 0.44)
        slam = pulse(u, 0.38, 0.48, 0.78)
        pitch, rise = -24.0 * rear + 9.0 * slam, 2.6 * rear - 2.6 * slam
        f_lift = 12.0 * rear
        neck, jaw = -14.0 * rear + 22.0 * slam, 26.0 * rear
        wind = rear + slam
        if 0.40 <= u <= 0.78:
            fx_emit(out, "fx_ghost_hoof", (0, -0.4, -7.0), (0, u * 160, 0), 0.95 * pulse(u, 0.40, 0.50, 0.78))
    elif cid == "q":
        # 冥火套索（锤石钩子）：甩颈挥射青焰套索随后拉拽回撤
        whip = pulse(u, 0.04, 0.26, 0.42)
        hook = pulse(u, 0.28, 0.44, 0.68)
        drag = pulse(u, 0.50, 0.70, 0.94)
        pitch = -14.0 * whip + 8.0 * hook - 10.0 * drag
        yaw = -16.0 * whip + 20.0 * hook - 12.0 * drag
        travel = -1.6 * hook + 3.4 * drag
        neck, jaw = -18.0 * whip + 22.0 * hook - 16.0 * drag, 26.0 * hook
        f_lift = 7.5 * whip
        wind = hook + drag
        if 0.30 <= u <= 0.88:
            ext = sin(pi * clamp((u - 0.30) / 0.58))
            fx_emit(out, "fx_flash_jade", (0, -11.0, -8.0 - 16.0 * ext), (0, u * 320, 0), 1.1 * window(u, 0.30, 0.38, 0.78, 0.88))
            fx_emit(out, "fx_ghost_hoof", (0, -0.4, -8.0 - 14.0 * ext), (0, u * 200, 0), 0.75 * ext)
    elif cid == "w":
        # 幽冥鬼鞍（锤石灯笼）：原地轻扬前蹄抛出悬浮鬼鞍（无突进位移）
        pre = pulse(u, 0, 0.20, 0.36)
        toss = pulse(u, 0.22, 0.40, 0.72)
        pitch = 6.0 * pre - 18.0 * toss
        rise = -1.0 * pre + 1.8 * toss
        neck, jaw = 12.0 * pre - 22.0 * toss, 24.0 * toss
        f_lift = 7.5 * toss
        wind = toss
        if 0.30 <= u <= 0.94:
            ft = smooth(clamp((u - 0.30) / 0.26))
            lk = window(u, 0.30, 0.40, 0.80, 0.94)
            fx_emit(out, "fx_flash_jade", (0, -12.0 - 6.0 * sin(pi * ft), -6.0 - 15.0 * ft), (0, u * 280, 0), 1.15 * lk)
            if u >= 0.48:
                fx_emit(out, "fx_ghost_hoof", (0, -0.4, -21.0), (0, u * 220, 0), 1.05 * window(u, 0.48, 0.58, 0.82, 0.94))
    elif cid == "e":
        # 断缰铁蹄：高速直线冲锋撞开敌人削双抗
        pre, drv, land = pulse(u, 0, 0.18, 0.32), window(u, 0.14, 0.28, 0.68, 0.86), pulse(u, 0.64, 0.76, 0.94)
        pace, gait_mode, beat = 1.32 * drv, "sprint", u * 2.0
        pitch = 6.0 * pre - 5.0 * drv + 7.0 * land
        rise = -1.8 * pre + 1.4 * drv - 1.8 * land
        travel = 3.0 * pre - 6.4 * drv
        neck, jaw = 28.0 * drv - 12.0 * land, 24.0 * drv
        wind = drv
        if 0.24 <= u <= 0.80:
            fx_emit(out, "fx_shockwave", (0, -0.4, -10.0), (0, u * 220, 0), 1.15 * drv)
    elif cid == "r":
        # 冥途军令（克烈冲锋）：昂首号令转高速不可阻挡冥途大道奔袭
        rear = pulse(u, 0.04, 0.22, 0.38)
        drv = window(u, 0.26, 0.40, 0.80, 0.94)
        pace, gait_mode, beat = 1.42 * drv, "sprint", u * 2.6
        pitch = -28.0 * rear + 6.0 * drv
        rise = 3.4 * rear + 1.2 * drv
        travel = 2.0 * rear - 7.0 * drv
        neck, jaw = -18.0 * rear + 28.0 * drv, 38.0 * rear + 22.0 * drv
        f_lift = 11.5 * rear
        wind = rear + drv
        if 0.26 <= u <= 0.92:
            sk = window(u, 0.26, 0.38, 0.78, 0.92)
            fx_emit(out, "fx_ghost_hoof", (0, -0.45, -6.0), (0, -u * 260, 0), 1.25 * sk)
            fx_emit(out, "fx_shockwave", (0, -0.45, -16.0), (0, u * 240, 0), 1.2 * sk)
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        pitch, roll, travel, neck = -12.0 * snap, 9.0 * snap, 2.6 * snap, -18.0 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 2.5 * u) * env
        pitch, roll, rise, neck, head_yaw = 9.0 * env, 10.0 * sw, -1.8 * env, 22.0 * env, 18.0 * sw
    elif cid == "death":
        fall_d = death_progress(u)
        pitch, roll, rise, side_x, neck = 15.0 * fall_d, 85.0 * fall_d, -8.8 * fall_d, 4.8 * fall_d, 25.0 * fall_d
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        pitch, roll, rise, side_x, neck = 15.0 * fall_d, 85.0 * fall_d, -8.8 * fall_d, 4.8 * fall_d, 25.0 * fall_d
    elif cid == "recall":
        rear = window(u, 0.18, 0.40, 0.70, 0.90)
        pitch, rise, f_lift, neck, jaw = -24.0 * rear, 2.4 * rear, 10.0 * rear, -16.0 * rear, 28.0 * rear
        wind = rear
        if 0.16 <= u <= 0.92:
            fx_emit(out, "fx_ghost_hoof", (0, -0.4, 0), (0, u * 240, 0), 1.0 * window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        rear = window(u, 0.12, 0.30, 0.64, 0.86)
        pitch, rise, f_lift, neck, jaw = -28.0 * rear, 2.6 * rear, 11.0 * rear + 3.0 * sin(tau * 4.0 * u) * rear, -14.0 * rear, 30.0 * rear
        wind = rear
    else:
        raise ValueError(cid)

    _apply_unridden_equine(
        out, bones, False, pitch, yaw, roll, side_x, rise, travel,
        neck, head_nod, head_yaw, jaw, f_lift, f_reach, h_lift, h_reach,
        pace, gait_mode, beat, wind, phase, fall_d=fall_d, paw_r=paw_r,
    )
    return out


# ===========================================================================
# SHARED BULL / BOAR / RAVAGER ENGINE (28 hoglin, 29 zoglin, 32 ravager)
# ===========================================================================
def _bull_states(hero: str) -> tuple[list[tuple], set[str], dict[str, str]]:
    if hero == "hoglin":
        st = [
            ("idle", "待机与警戒", "赤铜鬃兽 · 低首戒备", 3.2, "粗颈沉重呼吸，赤铜鼻环与旗帜轻晃。", -1, "0.8 吸气|2.1 甩鼻环"),
            ("move", "步态与冲刺", "重蹄行进", 0.86, "厚重四足交替推进，宽肩随步幅左右压重。", -1, "0.0 左肩接重|0.43 右肩接重"),
            ("attack", "普攻与被动", "普攻 · 赤铜獠牙", 0.78, "先向右侧蓄势沉首，随后猛然斜挑獠牙撕咬。", 0.32, "0.14 蓄势|0.32 獠牙挑击|0.58 回稳"),
            ("q", "技能与蓄力", "裂甲交牙", 0.92, "巨颌大张向前突进重咬扇形敌人，咬合瞬间拧头削甲。", 0.38, "0.16 张颌|0.38 咬合削甲|0.68 撕扯回稳"),
            ("w", "技能与蓄力", "蛮牙背摔", 1.15, "压低前胸钻入目标下方，猛然抬头拧颈将猎物过肩狠摔身后。", 0.48, "0.18 低钻|0.48 过肩背摔|0.88 落蹄"),
            ("e", "技能与蓄力", "顶牛猛冲", 1.08, "压低赤牙双蹄发力高频奔袭，将撞到的首名敌方英雄顶推至终点。", 0.44, "0.18 低角|0.44 顶牛冲撞|0.82 稳蹄"),
            ("r", "技能与蓄力", "荒原折返冲", 1.45, "蓄势沉角沿直线狂冲破甲，终点疾旋掉头蓄备二段折返重冲。", 0.62, "0.24 蓄角起势|0.62 荒原狂冲|1.12 急停掉头"),
            ("ready", "待机与警戒", "獠牙临战", 2.2, "压低重心张口喘息，前蹄抓紧地面随时挑摔。", -1, "0.55 沉肩|1.65 吐息"),
            ("inspect", "待机与警戒", "刨地磨牙", 2.5, "低头用前蹄连续刨土，左右甩动獠牙示威。", 1.10, "0.55 刨土|1.10 磨牙|2.05 回正"),
            ("walk", "步态与冲刺", "沉步慢行", 1.32, "减速时步幅收紧、双肩沉重交替落蹄。", -1, "0.0 左慢步|0.66 右慢步"),
            ("sprint", "步态与冲刺", "赤牙疾冲", 0.64, "高速追击时前倾低首、四蹄飞奔如战车。", -1, "0.0 后蹬|0.32 前落"),
            ("attack2", "普攻与被动", "普攻 · 反向横顶", 0.78, "由左侧反向抡首横顶，与右挑形成左右连击。", 0.32, "0.14 左蓄|0.32 横顶|0.58 回稳"),
            ("crit", "普攻与被动", "暴击 · 穿甲裂牙", 0.98, "深蓄颈力向前猛伸獠牙，重击迸出赤铜火花。", 0.42, "0.18 深蓄|0.42 暴击穿甲|0.76 收势"),
            ("passive_rend", "普攻与被动", "见隙撕咬 · 破甲追噬", 0.98, "锁准破甲敌人的破绽深咬甩头，追加最大生命伤害。", 0.42, "0.18 寻隙|0.42 撕咬甩头|0.76 稳蹄"),
            ("r_charge", "技能与蓄力", "开山冲 · 蓄角踏蹄", 1.10, "低首压角原地蓄能，赤铜獠牙燃起炽烈冲击光芒。", -1, "0.0 沉角|0.55 蓄能"),
            ("hurt", "反应与个性", "受击", 0.62, "受到打击后仰甩头，粗壮四足稳扎地面。", 0.14, "0.14 受击|0.36 稳蹄"),
            ("stun", "反应与个性", "眩晕", 1.80, "受控晃脑摇摆，鼻环剧烈摆动。", 0.28, "0.25 失衡|1.30 回神"),
            ("death", "反应与个性", "阵亡 · 重躯侧翻", 1.95, "四蹄失力屈膝后向一侧重重翻倒在地。", 1.18, "0.40 屈膝|1.18 翻倒|1.76 静止"),
            ("respawn", "反应与个性", "复生 · 撑蹄再起", 1.90, "接续阵亡末帧，猛然撑起前躯甩首恢复战姿。", 1.05, "0.42 撑起|1.05 甩首挺立|1.68 归位"),
            ("recall", "反应与个性", "回城 · 獠牙镇地", 3.00, "前蹄连踏震开炽焰环，低首蓄势归返营地。", 1.50, "0.60 踏地|1.50 聚焰|2.50 回正"),
            ("taunt", "反应与个性", "挑衅 · 甩牙低咆", 2.20, "扬首张开獠牙发出沉闷咆哮并左右甩头挑衅。", 1.00, "0.45 扬首|1.00 咆哮示威|1.80 收势"),
        ]
        return st, {"idle", "ready", "walk", "move", "sprint", "r_charge"}, {"r_charge": "r", "passive_rend": "passive"}
    if hero == "zoglin":
        st = [
            ("idle", "待机与狂态", "败血抽搐 · 焦躁嗅猎", 2.4, "僵尸化狂躁抽搐呼吸，头部不规则微颤张颌。", -1, "0.6 抽搐|1.6 嗅血"),
            ("move", "步态与狂奔", "狂躁疾步", 0.74, "高频失衡感四足小跑，脖颈随节奏急促抖动。", -1, "0.0 左奔|0.37 右奔"),
            ("attack", "普攻与被动", "普攻 · 蚀血断牙", 0.68, "极速前探咬合随后凶狠侧拧撕肉。", 0.28, "0.11 张颌|0.28 咬合侧撕|0.52 回撤"),
            ("q", "技能与连招", "碎骨飞扑", 0.85, "贝蕾亚式蓄力扑向目标重咬碎甲并造成眩晕。", 0.34, "0.14 蓄扑|0.34 碎骨咬晕|0.65 回落"),
            ("w", "技能与连招", "嗜血狂暴", 0.98, "贝蕾亚血莽式前扑进入自我狂暴，高频癫狂甩头狂啃追击。", 0.40, "0.16 癫狂扑起|0.40 嗜血撕咬|0.78 狂态延续"),
            ("e", "技能与连招", "清醒咆哮", 1.35, "解除自我狂暴四蹄牢牢扎地减伤回血蓄力，随后向前释放震退巨吼。", 0.56, "0.22 扎地蓄力减伤|0.56 清醒咆哮震退|1.02 收声"),
            ("r", "技能与连招", "亡骸不灭", 1.55, "发出腐兽狂啸腾空飞扑落地恐惧周围敌军，同时激发泰达米尔式不死狂怒。", 0.60, "0.22 狂啸腾扑|0.60 落地不死怒火|1.18 血焰翻涌"),
            ("ready", "待机与狂态", "嗜血俯伏", 2.0, "伏低躯干露出断牙急促喘息，随时扑喉。", -1, "0.5 伏低|1.5 抽息"),
            ("inspect", "待机与狂态", "癫狂嗅血", 2.3, "贴近地面急促左右嗅探血迹，陡然抬头低吼。", 1.05, "0.48 嗅血|1.05 陡然抬头|1.90 回正"),
            ("walk", "步态与狂奔", "跛行缓步", 1.25, "减速时僵尸化沉重跛行，躯干带明显侧倾。", -1, "0.0 左跛|0.625 右跛"),
            ("sprint", "步态与狂奔", "血迹狂奔", 0.56, "沃里克式锁定残血后的疯魔冲刺，高频贴地狂奔。", -1, "0.0 猛蹬|0.28 飞扑步"),
            ("attack2", "普攻与被动", "普攻 · 反向撕咬", 0.68, "由另一侧甩头猛咬，极速衔接蚀血连击。", 0.28, "0.11 甩首|0.28 撕咬|0.52 回撤"),
            ("crit", "普攻与被动", "暴击 · 血牙穿喉", 0.88, "前扑腾身猛力啃噬，溅射腥红血光。", 0.38, "0.15 蓄扑|0.38 暴击噬喉|0.68 稳蹄"),
            ("passive_frenzy", "普攻与被动", "败血狂性 · 半血吸血", 0.96, "半血以下激发狂性，浑身赤光涌动凶猛吸血。", 0.40, "0.16 狂性爆发|0.40 吸血重噬|0.76 回稳"),
            ("e_second", "技能与连招", "清醒咆哮 · 满蓄释放", 0.95, "展示清醒咆哮满蓄后全力释放的前方强击退冲击吼。", 0.40, "0.14 沉胸蓄满|0.40 满蓄巨吼击退|0.74 收势"),
            ("hurt", "反应与个性", "受击", 0.58, "受击剧烈抽搐反而更显狂暴，迅速甩头回瞪。", 0.12, "0.12 受击|0.34 回瞪"),
            ("stun", "反应与个性", "眩晕", 1.75, "受控时僵尸头颅剧烈痉挛摇摆。", 0.26, "0.24 痉挛|1.28 回神"),
            ("death", "反应与个性", "阵亡 · 抽搐倒毙", 1.90, "剧烈抽搐两下后僵直翻倒在地。", 1.15, "0.38 抽搐|1.15 翻倒|1.72 静止"),
            ("respawn", "反应与个性", "复生 · 败血再起", 1.85, "接续阵亡末帧，骨骼咔响翻身暴起恢复狂态。", 1.02, "0.40 翻身|1.02 暴起嘶吼|1.64 归位"),
            ("recall", "反应与个性", "回城 · 血雾噬归", 2.95, "在翻涌赤瘴中仰首狂嚎聚血归巢。", 1.48, "0.58 聚血|1.48 仰嚎|2.48 落定"),
            ("taunt", "反应与个性", "挑衅 · 疯魔咬空", 2.15, "连续咬空两次并疯狂甩头嘶吼威慑。", 0.95, "0.42 咬空|0.95 甩头狂嚎|1.76 收势"),
        ]
        return st, {"idle", "ready", "walk", "move", "sprint"}, {"e_second": "e", "passive_frenzy": "passive"}
    # ravager (32)
    st = [
        ("idle", "待机与警戒", "攻城巨兽 · 喷鼻戒备", 3.5, "厚重铁甲巨兽沉稳呼吸，双眉微皱、鼻环垂晃。", -1, "0.9 吸气|2.3 喷鼻"),
        ("move", "步态与冲势", "铁蹄行进", 1.04, "四根攻城柱腿沉重交替，每步带着明显重心压实感。", -1, "0.0 左蹄震地|0.52 右蹄震地"),
        ("attack", "普攻与冲势", "普攻 · 劫掠双角", 0.96, "伸长攻城颈向前猛顶，双角斜掠撞飞敌兵。", 0.40, "0.16 缩颈蓄力|0.40 伸颈角撞|0.72 收颈"),
        ("q", "技能与攻城", "崩山角挑", 1.18, "短暂沉角蓄势后猛然扬颈上挑，掀翻前方扇形敌军。", 0.48, "0.22 沉角蓄势|0.48 崩山上挑|0.88 落蹄"),
        ("w", "技能与攻城", "灾厄震咆", 1.32, "胸腔扩张仰天发出震耳灾厄咆哮，震慑虚弱并恐惧靠墙敌军。", 0.54, "0.24 聚气|0.54 灾厄震咆|1.02 收声"),
        ("e", "技能与攻城", "重蹄钉墙冲", 1.18, "低角压眉爆发直线铁蹄猛冲，将敌人顶撞钉墙眩晕。", 0.46, "0.18 低角|0.46 钉墙冲撞|0.88 制动"),
        ("r", "技能与攻城", "双兽铁蹄合围", 1.70, "双眉暴怒压低、巨蹄震踏发起宽幅重型攻城奔袭合围。", 0.72, "0.26 怒吼起势|0.72 铁蹄合围冲锋|1.34 终结重踏"),
        ("ready", "待机与警戒", "低角蓄冲", 2.4, "压低象牙双角双眉紧锁，随时启动摧城冲势。", -1, "0.6 压角|1.8 吐息"),
        ("inspect", "待机与警戒", "刨蹄甩环", 2.7, "重蹄慢刨石面，甩动铜环抖擞铁甲。", 1.20, "0.58 刨蹄|1.20 甩环|2.20 回正"),
        ("walk", "步态与冲势", "重甲缓行", 1.50, "减速时的超重压阵慢步，铁蹄踏地沉闷有力。", -1, "0.0 左重步|0.75 右重步"),
        ("sprint", "步态与冲势", "摧城冲势 · 疾冲", 0.74, "移动积攒满冲势后的高速冲撞奔袭，颈角前突。", -1, "0.0 前冲|0.37 蹬地"),
        ("attack2", "普攻与冲势", "普攻 · 伸颈啃咬", 0.96, "劫掠兽标志性伸缩颈部向前猛扑张颌啃咬。", 0.40, "0.16 缩颈|0.40 伸颈撕咬|0.72 缩回"),
        ("crit", "普攻与冲势", "暴击 · 满势崩甲撞", 1.12, "满冲势状态下全力伸颈双角暴击，震开冲击波。", 0.48, "0.20 蓄满|0.48 满势重撞|0.84 卸力"),
        ("passive_cracks", "普攻与冲势", "摧城冲势 · 满势重击", 1.12, "冲势满层时眉甲金光闪耀，首击附带沉重震地重击。", 0.46, "0.18 冲势满盈|0.46 重击震地|0.84 回稳"),
        ("hurt", "反应与个性", "受击", 0.68, "厚甲巨躯仅轻微后晃，立即压低双眉回视。", 0.15, "0.15 受震|0.40 回稳"),
        ("stun", "反应与个性", "眩晕", 1.90, "重型头颅失衡低垂左右晃动，铁蹄踉跄。", 0.30, "0.26 失衡|1.38 回神"),
        ("death", "反应与个性", "阵亡 · 巨兽轰塌", 2.15, "攻城巨躯轰然跪地随后重重侧塌，铁链垂落。", 1.32, "0.48 屈膝|1.32 轰然倒地|1.92 静止"),
        ("respawn", "反应与个性", "复生 · 攻城再起", 2.05, "接续阵亡末帧，撑地昂首甩角重新立稳。", 1.15, "0.46 撑地|1.15 昂首起身|1.82 稳立"),
        ("recall", "反应与个性", "回城 · 铁蹄镇岳", 3.20, "双前蹄齐踏震开阵环，昂首咆哮召雾归营。", 1.65, "0.65 踏阵|1.65 镇岳咆哮|2.70 归位"),
        ("taunt", "反应与个性", "挑衅 · 双角叩地", 2.40, "低角连顶地面两下后猛然仰首怒吼示威。", 1.15, "0.52 叩地|1.15 仰首怒吼|1.95 收势"),
    ]
    return st, {"idle", "ready", "walk", "move", "sprint"}, {"passive_cracks": "cracks"}


def _bull_equip(hero: str, bones: dict) -> None:
    if hero == "hoglin":
        add_flash(bones, "fx_flash_main", "#ffe5b5", "#e86b2ccc", radius=3.0, parent="root")
        add_burst(bones, "fx_burst", "#ffebb8", "#dc5c26cc", radius=4.8, parent="root")
        add_slash(bones, "fx_horn_wave", "#ffd68a", "#d94f24cc", span=14.0, parent="root")
        add_ring(bones, "fx_shockwave", "#f09948bb", "#a83c1ecc", radius=11.0, segs=10, thick=1.1, height=0.5, parent="root")
    elif hero == "zoglin":
        add_flash(bones, "fx_flash_red", "#ffd0d0", "#d42238cc", radius=3.0, parent="root")
        add_burst(bones, "fx_burst", "#ffc2c8", "#bf1b30cc", radius=4.8, parent="root")
        add_slash(bones, "fx_slash_l", "#ff9ea8", "#b81a30cc", span=11.5, parent="root")
        add_ring(bones, "fx_blood_ring", "#d62942bb", "#7c1224cc", radius=12.5, segs=10, thick=1.2, height=0.5, parent="root")
    else:
        add_flash(bones, "fx_flash_gold", "#fff0ba", "#d9922ecc", radius=3.6, parent="root")
        add_burst(bones, "fx_burst", "#ffe8a6", "#c47c24cc", radius=5.6, parent="root")
        add_slash(bones, "fx_horn_wave", "#ffe08c", "#c87826cc", span=16.5, parent="root")
        add_ring(bones, "fx_shockwave", "#e8c47abb", "#7c6548cc", radius=14.5, segs=10, thick=1.4, height=0.6, parent="root")


def _bull_pose(hero: str, bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p: dict = {}
    init_fx(bones, p)
    ram = hero == "ravager"
    feral = hero == "zoglin"
    is_loop = cid in ("idle", "ready", "walk", "move", "sprint", "r_charge")
    v = tau * u if is_loop else 0.0
    sway = sin(v)
    breath = sin(2.0 * v if cid in ("walk", "move", "sprint") else v)

    pitch = (-0.8 if ram else -1.4) * breath
    roll = (-1.6 if ram else -2.2) * sway
    yaw = 2.0 * sway
    x, y, z = 0.45 * sway, (1.4 if ram else 1.02) + 0.32 * breath, 0.0
    neck = 1.0 + 2.2 * breath
    nod = 2.0 * sin(v - 0.55) + (7.0 if feral else 0.0)
    turn = 3.8 * sway
    tilt = 1.8 * sin(v - 0.64)
    jaw = (7.0 if feral else 1.8) + 1.6 * breath
    jut = 0.0
    gait = 0.0
    phase = 0.0
    stride_len = 10.0 if ram else 11.0
    stride_h = 3.6 if ram else 4.0
    rear = stamp = leap_e = fall_d = stressed = 0.0

    if cid == "idle":
        if feral:
            tw = pulse(u, 0.22, 0.28, 0.36) - pulse(u, 0.64, 0.70, 0.78)
            turn += 16.0 * tw
            tilt += 11.0 * tw
            jaw += 12.0 * abs(tw)
    elif cid == "ready":
        pitch += 4.0
        y += 0.85
        neck += 8.0
        jaw += 8.0
        stressed = 0.35
    elif cid == "inspect":
        m = window(u, 0.14, 0.32, 0.68, 0.86)
        neck += 14.0 * m
        turn += 22.0 * sin(tau * 2.5 * u) * m
        jaw += 14.0 * m
        stressed = 0.5 * m
    elif cid == "walk":
        gait, phase, stride_len, stride_h = 0.72, u, 7.5, 2.5
        y += 0.3 * cos(2.0 * v)
        turn, neck = -1.0 * yaw, -1.3 * pitch
    elif cid == "move":
        gait, phase = 1.0, u
        y += (0.6 if ram else 0.3) * cos(2.0 * v)
        turn, neck = -1.1 * yaw, -1.4 * pitch
        if feral:
            roll += 1.6 * sin(2.0 * v)
            nod += 2.6 * sin(3.0 * v)
    elif cid == "sprint":
        gait, phase, stride_len, stride_h = 1.32, u, 13.5, 4.8
        pitch += 5.5
        neck += 10.0
        jut = 1.4 if ram else 0.8
        stressed = 0.75
    elif cid in ("attack", "attack2", "crit", "passive_rend", "passive_frenzy", "passive_cracks"):
        sgn = -1.0 if cid == "attack2" else 1.0
        pwr = 1.35 if cid in ("crit", "passive_rend", "passive_frenzy", "passive_cracks") else 1.0
        load = pulse(u, 0, 0.24, 0.40)
        hit = pulse(u, 0.25, 0.42, 0.68)
        fol = pulse(u, 0.42, 0.58, 0.90)
        stressed = (load + hit) * pwr
        if ram:
            pitch += (-4.0 * load + 5.0 * hit) * pwr
            yaw += sgn * (10.0 * load - 9.0 * hit) * pwr
            nod += (7.0 * load - 14.0 * hit) * pwr
            turn += sgn * (18.0 * load - 21.0 * hit - 8.0 * fol) * pwr
            tilt += sgn * (12.0 * load - 8.0 * hit) * pwr
            jut = (-1.6 * load + 3.6 * hit) * pwr
        elif feral:
            jaw += (34.0 * load - 4.0 * hit + 10.0 * fol) * pwr
            turn += sgn * (-16.0 * load + 8.0 * hit + 26.0 * fol) * pwr
            neck += (4.0 * load + 9.0 * hit - 11.0 * fol) * pwr
            roll += sgn * (5.0 * hit + 7.0 * fol) * pwr
            jut = 1.8 * hit * pwr
        else:
            neck += (9.0 * load - 12.0 * hit) * pwr
            turn += sgn * (10.0 * load - 17.0 * hit) * pwr
            yaw += sgn * (7.0 * load - 8.0 * hit) * pwr
            jaw += 24.0 * load * pwr
            jut = (-0.9 * load + 1.8 * hit) * pwr
        y += 0.6 * load + 0.65 * hit
        z += (1.8 * load - 2.9 * hit) * pwr
        if 0.34 <= u <= 0.66:
            fk = "fx_flash_gold" if ram else "fx_flash_red" if feral else "fx_flash_main"
            fx_emit(p, fk, (0, -12.0, -18.0), (0, u * 220, 0), pwr * pulse(u, 0.34, 0.44, 0.66))
            if pwr > 1.1:
                fx_emit(p, "fx_burst", (0, -12.0, -20.0), (0, u * 180, 0), 1.1 * pulse(u, 0.38, 0.46, 0.68))
    elif cid == "q":
        load, hit, fol = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.42, 0.68), pulse(u, 0.42, 0.60, 0.90)
        stressed = load + hit
        if ram:
            pitch += 6.0 * load - 14.0 * hit - 4.0 * fol
            y += 1.5 * load - 2.1 * hit + 0.8 * fol
            neck += 14.0 * load - 20.0 * hit - 7.0 * fol
            nod += 8.0 * load - 20.0 * hit
            jaw += 14.0 * hit
            jut = 2.6 * hit
            rear = pulse(u, 0.26, 0.46, 0.70)
            if 0.36 <= u <= 0.74:
                fx_emit(p, "fx_horn_wave", (0, -14.0, -19.0), (-25, 0, 0), 1.2 * pulse(u, 0.36, 0.48, 0.74))
        else:
            clamp_p = pulse(u, 0.04, 0.28, 0.42)
            yank = pulse(u, 0.38, 0.55, 0.88)
            if feral:
                leap_e = arc(u, 0.14, 0.48)
                y -= 5.8 * leap_e
                pitch += -12.0 * leap_e + 8.0 * yank
            jaw += (42.0 if feral else 34.0) * clamp_p + 12.0 * fol
            yaw += (-12.0 if feral else 8.0) * load + (16.0 if feral else -8.0) * yank
            turn += (-24.0 if feral else 14.0) * load + (26.0 if feral else -15.0) * yank
            tilt += (-14.0 if feral else 8.0) * load + (20.0 if feral else -10.0) * yank
            neck += -10.0 * load + 9.0 * hit - 15.0 * yank
            jut = -1.1 * load + 2.2 * hit
            stamp = hit
            if 0.34 <= u <= 0.68:
                fx_emit(p, "fx_burst", (0, -10.0, -18.0), (0, u * 220, 0), 1.05 * pulse(u, 0.34, 0.44, 0.68))
        z += 2.3 * load - 3.6 * hit
    elif cid == "w":
        load = pulse(u, 0, 0.22, 0.38)
        if feral:
            # 嗜血狂暴（贝蕾亚血莽）：小扑起手 + 高频癫狂甩头撕咬
            leap_e = 0.65 * arc(u, 0.10, 0.38)
            rabid = window(u, 0.24, 0.40, 0.72, 0.94)
            thrash = sin(26.0 * pi * u) * rabid
            y += 1.0 * load - 4.2 * leap_e
            z += 1.2 * load - 3.2 * leap_e - 1.5 * rabid
            pitch += -10.0 * leap_e + 6.0 * rabid
            neck += -14.0 * rabid + 4.0 * thrash
            turn += 26.0 * sin(8.0 * pi * u) * rabid
            tilt += 18.0 * sin(6.0 * pi * u) * rabid
            jaw += 38.0 * rabid + 6.0 * thrash
            stamp = rabid
            stressed = rabid
            if 0.30 <= u <= 0.88:
                fx_emit(p, "fx_blood_ring", (0, -0.5, -4.0), (0, u * 220, 0), rabid * 1.1)
                fx_emit(p, "fx_slash_l", (0, -9.0, -17.0), (14, 0, 26 * sin(6.0 * pi * u)), rabid * 1.15)
        elif ram:
            howl = window(u, 0.26, 0.42, 0.64, 0.94)
            shake = sin(18.0 * pi * u) * howl
            neck += 13.0 * load - 22.0 * howl
            nod += 8.0 * load - 15.0 * howl + 2.2 * shake
            tilt += 5.0 * sin(4.0 * pi * u) * howl
            jaw += 32.0 * howl + 3.0 * shake
            pitch += 4.0 * load - 7.0 * howl
            y += 1.2 * load - 0.8 * howl
            stamp = howl
            stressed = howl
            if 0.34 <= u <= 0.86:
                fx_emit(p, "fx_shockwave", (0, -0.5, -4.0), (0, u * 160, 0), howl * (0.6 + 0.65 * ramp(u, 0.34, 0.78)))
        else:
            # Hoglin Singed over-shoulder toss!
            toss = pulse(u, 0.32, 0.50, 0.82)
            rear = pulse(u, 0.28, 0.48, 0.72)
            pitch += 7.0 * load - 17.0 * rear
            neck += 6.0 * load - 27.0 * toss
            nod += 12.0 * load - 19.0 * toss
            yaw += 7.0 * load - 14.0 * toss
            turn += 12.0 * load - 31.0 * toss
            tilt += -20.0 * toss
            jaw += 14.0 * load
            y += 1.2 * load - 2.3 * rear
            z += 1.3 * load - 2.4 * toss
            stressed = toss
            if 0.36 <= u <= 0.74:
                fx_emit(p, "fx_horn_wave", (0, -15.0, -14.0), (-42, -25, -22), 1.15 * pulse(u, 0.36, 0.50, 0.74))
    elif cid in ("e", "e_second") and feral:
        # 清醒咆哮（贝蕾亚E）：四蹄扎地蓄力减伤回血 -> 向前爆发冲击嘶吼（无位移飞扑）
        brace_e = window(u, 0.04, 0.20, 0.40, 0.52) if cid == "e" else pulse(u, 0.0, 0.18, 0.32)
        roar_e = window(u, 0.42, 0.54, 0.76, 0.94) if cid == "e" else window(u, 0.26, 0.40, 0.72, 0.92)
        pitch += 2.5 * brace_e - 12.0 * roar_e
        y += 0.65 * brace_e - 1.2 * roar_e
        z += 1.6 * brace_e - 1.4 * roar_e
        neck += 3.5 * brace_e - 24.0 * roar_e
        nod += 2.0 * brace_e - 16.0 * roar_e
        jaw += 42.0 * roar_e + 4.0 * sin(24.0 * pi * u) * roar_e
        stamp = brace_e + 1.2 * roar_e
        stressed = brace_e + roar_e
        if roar_e > 0.08:
            fx_emit(p, "fx_blood_ring", (0, -0.5, -8.0), (0, u * 180, 0), roar_e * 1.25)
            fx_emit(p, "fx_burst", (0, -10.0, -16.0), (0, u * 260, 0), 1.3 * roar_e)
    elif cid == "e" or (cid == "r" and ram):
        wide = cid == "r"
        load = pulse(u, 0, 0.20, 0.36)
        gait_w = window(u, 0.16, 0.32, 0.72, 0.92)
        gait = 1.25 * gait_w
        phase = (2.8 if wide else 1.85) * u
        stride_len, stride_h = 13.5, 4.4
        pitch += 3.5 * load + 4.5 * gait_w
        neck += (-11.0 if wide else -6.0) * load + 8.0 * gait_w
        nod += (-10.0 if wide else -6.0) * load + 4.0 * gait_w
        jaw += 16.0 * load if wide else 9.0 * gait_w
        z += 2.0 * load - 4.5 * gait_w
        jut = (2.2 if ram else 1.2) * gait_w
        stressed = gait_w
        if 0.30 <= u <= 0.84:
            if ram:
                fx_emit(p, "fx_shockwave", (0, -0.5, -8.0), (0, u * 160, 0),
                        (1.2 if wide else 0.9) * window(u, 0.30, 0.44, 0.72, 0.84))
            else:
                fx_emit(p, "fx_flash_main", (0, -10.0, -16.0), (0, u * 260, 0), 1.15 * gait_w)
    elif cid == "r" and feral:
        # 亡骸不灭（蛮王不死+飞扑恐惧）：狂啸高跃重砸落地激发不死血怒
        load = pulse(u, 0, 0.16, 0.28)
        leap_e = arc(u, 0.16, 0.46)
        cloud = window(u, 0.40, 0.54, 0.82, 0.96)
        pul = cloud * sin(14.0 * pi * clamp((u - 0.44) / 0.52))
        pitch += 4.0 * load - 16.0 * leap_e - 8.0 * cloud
        y += 1.6 * load - 7.2 * leap_e - 1.0 * cloud + 0.5 * pul
        z += 1.5 * load - 4.2 * leap_e
        neck += 2.0 * load - 22.0 * cloud + 4.0 * pul
        nod += 4.0 * load - 16.0 * cloud
        turn += 18.0 * cloud * sin(4.0 * pi * u)
        roll += 8.0 * cloud * sin(6.0 * pi * u)
        jaw += 28.0 * leap_e + 34.0 * cloud + 6.0 * pul
        stamp = cloud
        stressed = leap_e + cloud
        if 0.38 <= u <= 0.94:
            fx_emit(p, "fx_blood_ring", (0, -0.5, 0), (0, u * 260, 0), cloud * (1.0 + 0.28 * pul))
            fx_emit(p, "fx_burst", (0, -10.0, -4.0), (0, u * 320, 0), 1.3 * pulse(u, 0.40, 0.50, 0.72))
    elif cid == "r":
        # 荒原折返冲：沉角狂冲 + 终点旋身掉头蓄备折返重冲
        load = pulse(u, 0, 0.18, 0.32)
        gait_w = window(u, 0.18, 0.30, 0.68, 0.80)
        pivot = pulse(u, 0.70, 0.82, 0.96)
        gait = 1.32 * gait_w
        phase = 2.6 * u
        stride_len, stride_h = 14.0, 4.6
        pitch += 6.0 * load + 5.0 * gait_w - 8.0 * pivot
        yaw += 24.0 * pivot
        neck += 12.0 * load + 10.0 * gait_w - 16.0 * pivot
        nod += 8.0 * load + 6.0 * gait_w
        jaw += 22.0 * gait_w + 18.0 * pivot
        z += 2.2 * load - 5.5 * gait_w
        jut = 2.4 * gait_w
        stamp = pivot
        stressed = gait_w + pivot
        if 0.28 <= u <= 0.84:
            fx_emit(p, "fx_horn_wave", (0, -6.0, -18.0 - 8.0 * ramp(u, 0.28, 0.76)), (0, 0, 0),
                    1.32 * window(u, 0.28, 0.40, 0.72, 0.84))
            fx_emit(p, "fx_shockwave", (0, -0.45, -12.0), (0, u * 160, 0), 1.15 * gait_w)
    elif cid == "r_charge":
        pitch += 7.0 + 1.5 * breath
        neck += 14.0
        y += 1.2
        stressed = 0.8
        fx_emit(p, "fx_flash_main", (0, -11.0, -16.0), (0, u * 360, 0), 0.75 + 0.25 * breath)
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        pitch, roll, z, neck = -11.0 * snap, 9.0 * snap, 2.5 * snap, -14.0 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 2.5 * u) * env
        pitch, roll, y, neck, turn = 3.0 * env, 8.0 * sw, y + 0.6 * env, 6.0 * env, 22.0 * sw
    elif cid == "death":
        fall_d = death_progress(u)
        pitch, roll, y, x, neck = 14.0 * fall_d, 88.0 * fall_d, y + (7.5 if ram else 5.8) * fall_d, 4.5 * fall_d, 20.0 * fall_d
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        pitch, roll, y, x, neck = 14.0 * fall_d, 88.0 * fall_d, y + (7.5 if ram else 5.8) * fall_d, 4.5 * fall_d, 20.0 * fall_d
    elif cid == "recall":
        roar = window(u, 0.18, 0.38, 0.68, 0.90)
        pitch, neck, jaw, stressed = -10.0 * roar, -18.0 * roar, 30.0 * roar, roar
        if 0.16 <= u <= 0.92:
            rk = "fx_blood_ring" if feral else "fx_shockwave"
            fx_emit(p, rk, (0, -0.45, 0), (0, u * 220, 0), 1.0 * window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        t_env = window(u, 0.12, 0.28, 0.66, 0.88)
        nod_w = sin(tau * 3.0 * u) * t_env
        pitch, neck, jaw = -8.0 * t_env + 6.0 * nod_w, -16.0 * t_env, 32.0 * t_env
        turn = 18.0 * nod_w
        stressed = t_env
    else:
        raise ValueError(f"{hero}/{cid}")

    p["body"] = _trunk([pitch, yaw, roll], [0, 7.7, 2.8], [x, y, z])
    p["neck"] = [neck, 0.22 * turn, 0.2 * tilt, 0, 0, -jut]
    p["head"] = [nod, 0.78 * turn, tilt]
    p["jaw"] = [jaw, 0, 0]
    p["nose_ring"] = [-0.65 * (nod + neck) + 6.5 * sin(v - 0.4) + 4.0 * stressed * sin(8.0 * pi * u), 0, -0.7 * tilt]
    if not ram:
        p["tail_0"] = [10.0 * sin(2.0 * v - 0.4) + 15.0 * stressed, 16.0 * sin(v - 0.8) + 16.0 * stressed * sin(4.0 * pi * u), 0]
    for sign, side in _SIDES:
        if "banner_" + side in bones:
            p["banner_" + side] = [6.0 * sin(2.0 * v - sign * 0.35) + 8.0 * stressed * sin(7.0 * pi * u), 0, -sign * (3.0 + 6.0 * gait + 4.0 * stressed)]
        if ram and "brow_" + side in bones:
            p["brow_" + side] = [4.0 * stressed, 0, -sign * (4.0 * sway + 13.0 * stressed)]
        for end in ("front", "hind"):
            front = end == "front"
            if fall_d > 0.0:
                k = f"{side}_{end}_leg"
                p[k] = [(-38.0 if front else 34.0) * fall_d, 0.0, sign * 14.0 * fall_d]
                kn = f"{side}_{end}_knee"
                if kn in bones:
                    p[kn] = [(54.0 if front else -48.0) * fall_d, 0.0, 0.0]
                continue
            lead = 0.5 if sign == 1 else 0.0
            pace_off = 0.46 if ram else 0.37 if feral else 0.50
            st_z, st_h = quad_stride(phase + lead + (pace_off if front else 0.0), 0.50 if gait > 1.0 else 0.58, stride_len, stride_h)
            off = sign * stamp * (1.4 if front else 0.7)
            airborne = rear if front else 0.0
            flex = [-34.0, -25.0, -14.0 * sign, 0.0, 0.0]
            if leap_e > 0.0:
                airborne = clamp(leap_e * 1.25)
                flex = [-52.0 if front else 42.0, -10.0 if front else 18.0, -10.0 * sign, 0.0, 0.0]
            _leg(p, bones, hero, end, side, min(1.0, gait) * st_z, min(1.0, gait) * st_h, off, flex, airborne)
    return p


# ===========================================================================
# 30 KILLER RABBIT (杀人兔) — 21 clips
# ===========================================================================
KR_STATES = [
    ("idle", "待机与伪装", "乖巧动耳 · 暗藏杀机", 2.4, "看似温顺呼吸抖耳，双瞳却在警惕扫描猎物。", -1, "0.6 左耳轻颤|1.5 右耳轻颤"),
    ("move", "步态与跃行", "疾跃奔行", 0.58, "弹性爆发兔跃，起跳拉展躯干与长耳拖尾，落地屈蹲蓄下次跳。", -1, "0.10 蹬起|0.32 腾空|0.48 缓冲"),
    ("attack", "普攻与连跃", "普攻 · 赤瞳裂齿", 0.58, "疾如闪电的前探撕咬配合右爪钢刃疾挥。", 0.24, "0.10 蓄势|0.24 裂齿迅咬|0.44 回收"),
    ("q", "技能与斩杀", "裂爪飞扑", 0.80, "雷恩加尔式深蹲弹射飞扑，击破敌方动脉破绽立即返还一层充能。", 0.34, "0.12 深蹲|0.34 飞扑破绽|0.62 缓冲"),
    ("w", "技能与斩杀", "交叉断筋", 0.82, "原地腾身双钢爪交错劈出斜十字血刃，减速并施加重伤。", 0.34, "0.14 蓄刃|0.34 X字双爪交斩|0.62 回落"),
    ("e", "技能与斩杀", "蹬跃脱身", 0.94, "起跳抓击周围敌人后爆发翻腾越墙脱身，强制刷新敌人破绽朝向。", 0.36, "0.12 突进抓击|0.36 翻腾脱身|0.76 轻盈落地"),
    ("r", "技能与斩杀", "赤瞳锁喉", 1.05, "伊芙琳式赤瞳锁喉直扑咽喉斩杀残血，施放后旋即隐入伪装暗影。", 0.42, "0.16 潜伏赤瞳|0.42 锁喉绝杀|0.78 伪装隐没"),
    ("ready", "待机与伪装", "赤瞳露爪", 2.0, "伏低身躯微张钢爪与利齿，进入刺客伏击姿态。", -1, "0.5 伏低|1.5 吐息"),
    ("inspect", "待机与伪装", "舔爪磨钢刃", 2.3, "抬起前爪轻拭三根钢爪，突然抬头赤瞳锁敌。", 1.05, "0.48 抬爪|1.05 亮刃|1.88 回正"),
    ("walk", "步态与跃行", "轻盈小跳", 0.90, "减速或潜伏时的短促试探小跳，耳朵前倾听声。", -1, "0.15 小跃|0.65 轻落"),
    ("sprint", "步态与跃行", "残影掠跳", 0.46, "高速追杀时几乎贴地平飞的极速弹性连跳。", -1, "0.08 爆发蹬地|0.28 低空掠飞"),
    ("attack2", "普攻与连跃", "普攻 · 左爪斜割", 0.58, "左前爪反手斜划，衔接右咬构成高攻速双连击。", 0.24, "0.10 引爪|0.24 反手斜割|0.44 回收"),
    ("crit", "普攻与连跃", "暴击 · 锁喉双爪", 0.78, "短距腾空双钢爪齐挥锁喉撕咬，迸出腥红斩芒。", 0.32, "0.12 腾身|0.32 暴击双爪|0.60 落地"),
    ("passive_reset", "普攻与连跃", "嗜血连跃 · 击杀刷新", 0.88, "击杀猎物后血雾环绕兴奋跃起空翻半周，瞬间刷新飞扑充能。", 0.38, "0.16 嗜血爆发|0.38 刷新跃腾|0.72 落定"),
    ("q_chain", "技能与斩杀", "裂爪飞扑 · 二段连扑", 0.96, "展示 3 阶双充能的连续两段高速飞扑撕裂。", 0.46, "0.18 一段扑落|0.48 二段再扑|0.82 稳落"),
    ("hurt", "反应与个性", "受击", 0.54, "小巧身躯受震后滑，长耳向后紧贴立即伏低戒备。", 0.12, "0.12 受击|0.34 回伏"),
    ("stun", "反应与个性", "眩晕", 1.65, "受控时双耳耷拉左右甩动，身体摇晃。", 0.24, "0.22 失衡|1.20 回神"),
    ("death", "反应与个性", "阵亡 · 仰翻蜷爪", 1.75, "腾空翻仰落定在地，长耳摊开、双钢爪僵硬蜷曲。", 1.05, "0.34 仰翻|1.05 触地|1.58 静止"),
    ("respawn", "反应与个性", "复生 · 弹身暴起", 1.70, "接续阵亡末帧，后腿弹簧般猛蹬翻身立起。", 0.92, "0.38 蓄腿|0.92 弹身立起|1.50 稳立"),
    ("recall", "反应与个性", "回城 · 乖巧坐地", 2.80, "装乖立坐洗脸抖耳，旋即红光一闪轻跃回城。", 1.40, "0.55 装乖坐立|1.40 赤瞳闪光|2.35 落定"),
    ("taunt", "反应与个性", "挑衅 · 歪头露血齿", 2.10, "先无辜歪头竖耳，随后猛然张颌亮出满口利齿与双钢爪。", 1.00, "0.45 无辜歪头|1.00 突露凶相|1.78 收爪"),
]
KR_LOOPS = {"idle", "ready", "walk", "move", "sprint"}
KR_SKILLS = {"q_chain": "q", "passive_reset": "belly"}


def _kr_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_red", "#ffd6db", "#e82246cc", radius=2.6, parent="root")
    add_burst(bones, "fx_burst", "#ffdce0", "#d41e3ecc", radius=4.0, parent="root")
    add_slash(bones, "fx_slash_l", "#ff9eab", "#d91c3ccc", span=10.5, parent="root")
    add_slash(bones, "fx_slash_r", "#ff9eab", "#d91c3ccc", span=10.5, parent="root")
    add_ring(bones, "fx_blood_ring", "#db2542bb", "#7c1022cc", radius=10.0, segs=8, thick=0.95, height=0.45, parent="root")


def _kr_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p: dict = {}
    init_fx(bones, p)
    is_loop = cid in KR_LOOPS
    v = tau * u if is_loop else 0.0
    crouch = air = reach = recoil = sweep = cut = fall_d = 0.0
    pitch, turn, bank = sin(v), 1.6 * sin(v), 0.7 * sin(v)
    x, y, z = 0.0, 0.08 * sin(v), 0.0
    head, nod, jaw = 2.0 * sin(v), -3.5 * sin(v), 2.0 + 1.6 * sin(3.0 * v)
    backflip = 0.0

    if cid == "idle":
        pass
    elif cid == "ready":
        pitch, y, jaw = 7.0, 0.55, 10.0
    elif cid == "inspect":
        m = window(u, 0.14, 0.30, 0.64, 0.84)
        pitch, head, bank, jaw = -14.0 * m, 18.0 * sin(tau * 1.5 * u) * m, 14.0 * m, 12.0 * m
        cut = 0.45 * m
    elif cid in ("walk", "move", "sprint"):
        amp = 0.58 if cid == "walk" else 1.30 if cid == "sprint" else 1.0
        crouch = pulse(u, 0, 0.125, 0.24) * amp
        air = arc(u, 0.19, 0.76) * amp
        reach = pulse(u, 0.24, 0.50, 0.78) * amp
        recoil = pulse(u, 0.69, 0.80, 1.0) * amp
        pitch += (-13.0 * pulse(u, 0.11, 0.27, 0.47) + 14.0 * pulse(u, 0.46, 0.67, 0.79)) * amp
        y += 0.65 * crouch - 3.8 * air + 0.72 * recoil
        z += 0.7 * crouch - 1.1 * reach
        nod -= 0.72 * pitch
    elif cid in ("attack", "attack2", "crit"):
        sgn = -1.0 if cid == "attack2" else 1.0
        pwr = 1.35 if cid == "crit" else 1.0
        crouch = pulse(u, 0, 0.18, 0.34)
        reach = pulse(u, 0.20, 0.40, 0.62)
        recoil = pulse(u, 0.42, 0.60, 0.92)
        sweep = pulse(u, 0.10, 0.24, 0.40)
        cut = pulse(u, 0.26, 0.40, 0.64)
        air = 0.55 * arc(u, 0.20, 0.54) if cid == "crit" else 0.0
        pitch += (-13.0 * crouch - 15.0 * reach + 6.0 * recoil) * pwr
        turn += sgn * pwr * (22.0 * sweep - 24.0 * reach + 7.0 * recoil)
        bank += sgn * pwr * (-12.0 * sweep + 13.0 * cut)
        z += 0.75 * crouch - 1.8 * reach * pwr
        y += 0.4 * crouch - 2.6 * air - 0.8 * reach + 0.35 * recoil
        jaw += 24.0 * reach * pwr
        if 0.26 <= u <= 0.58:
            fx_emit(p, "fx_slash_r" if sgn > 0 else "fx_slash_l", (0, -6.5, -10.5),
                    (12, 0, sgn * 36), 0.72 * pwr * pulse(u, 0.26, 0.38, 0.58))
    elif cid in ("q", "q_chain"):
        if cid == "q":
            crouch = pulse(u, 0, 0.13, 0.24)
            air = arc(u, 0.16, 0.48)
            reach = pulse(u, 0.24, 0.42, 0.64)
            recoil = pulse(u, 0.44, 0.54, 0.80)
            pitch += -19.0 * pulse(u, 0.10, 0.24, 0.34) + 17.0 * pulse(u, 0.30, 0.42, 0.54)
            y += 0.7 * crouch - 4.8 * air + 0.78 * recoil
            z += 0.9 * crouch - 2.8 * reach
            jaw += 24.0 * air
        else:
            l1, l2 = arc(u, 0.10, 0.40), arc(u, 0.48, 0.78)
            crouch = pulse(u, 0, 0.09, 0.16) + pulse(u, 0.38, 0.45, 0.52)
            air = max(l1, l2)
            reach = max(pulse(u, 0.18, 0.34, 0.48), pulse(u, 0.54, 0.70, 0.88))
            pitch += -17.0 * air + 14.0 * crouch
            y += 0.7 * crouch - 4.5 * air
            z += 0.8 * crouch - 2.6 * reach
            jaw += 22.0 * air
        if 0.30 <= u <= 0.64 or (cid == "q_chain" and 0.62 <= u <= 0.88):
            fx_emit(p, "fx_slash_l", (0, -5.5, -11.0), (14, 0, 26), 0.85 * max(pulse(u, 0.30, 0.42, 0.64), pulse(u, 0.62, 0.74, 0.88)))
    elif cid == "w":
        # Pyke X-cross aerial slash!
        crouch = pulse(u, 0, 0.18, 0.32)
        sweep = pulse(u, 0.12, 0.26, 0.42)
        cut = pulse(u, 0.28, 0.42, 0.68)
        air = 0.65 * arc(u, 0.18, 0.56)
        pitch += -14.0 * crouch - 16.0 * cut + 7.0 * pulse(u, 0.50, 0.68, 0.92)
        y += 0.5 * crouch - 3.6 * air
        z += 0.8 * crouch - 2.4 * cut
        jaw += 28.0 * cut
        if 0.26 <= u <= 0.72:
            xk = pulse(u, 0.26, 0.40, 0.72)
            fx_emit(p, "fx_slash_l", (0, -7.5, -12.0), (10, 0, 44), 1.05 * xk)
            fx_emit(p, "fx_slash_r", (0, -7.5, -12.0), (10, 0, -44), 1.05 * xk)
            fx_emit(p, "fx_flash_red", (0, -7.5, -12.0), (0, u * 260, 0), 1.05 * xk)
    elif cid == "e":
        # Quinn face-kick backflip!
        crouch = pulse(u, 0, 0.16, 0.28)
        reach = pulse(u, 0.16, 0.30, 0.44)
        air = arc(u, 0.24, 0.78)
        backflip = -360.0 * smooth(clamp((u - 0.26) / 0.48))
        recoil = pulse(u, 0.74, 0.84, 0.98)
        y += 0.75 * crouch - 7.8 * air + 0.75 * recoil
        z += -1.8 * reach + 3.6 * air
        jaw += 18.0 * reach
        if 0.20 <= u <= 0.48:
            fx_emit(p, "fx_burst", (0, -7.0, -11.0), (0, u * 240, 0), 0.95 * pulse(u, 0.20, 0.32, 0.48))
    elif cid == "r":
        # Red-eye Evelynn/Pyke execute slash!
        crouch = pulse(u, 0, 0.20, 0.34)
        sweep = pulse(u, 0.14, 0.28, 0.44)
        cut = pulse(u, 0.28, 0.44, 0.72)
        air = 0.85 * arc(u, 0.22, 0.62)
        pitch += -18.0 * crouch - 18.0 * cut
        turn += 30.0 * sweep - 32.0 * cut
        y += 0.6 * crouch - 4.4 * air
        z += 1.0 * crouch - 3.6 * cut
        jaw += 32.0 * cut
        if 0.24 <= u <= 0.84:
            rk = window(u, 0.24, 0.38, 0.66, 0.84)
            fx_emit(p, "fx_slash_l", (0, -8.0, -13.0), (14, 0, 48), 1.28 * rk)
            fx_emit(p, "fx_slash_r", (0, -8.0, -13.0), (14, 0, -48), 1.28 * rk)
            fx_emit(p, "fx_blood_ring", (0, -0.4, -4.0), (0, u * 220, 0), 1.15 * rk)
            fx_emit(p, "fx_flash_red", (0, -8.5, -13.0), (0, u * 360, 0), 1.35 * pulse(u, 0.30, 0.42, 0.64))
    elif cid == "passive_reset":
        air = arc(u, 0.18, 0.74)
        turn = 360.0 * smooth(clamp((u - 0.20) / 0.52))
        y -= 6.8 * air
        jaw += 22.0 * air
        if 0.18 <= u <= 0.80:
            fx_emit(p, "fx_blood_ring", (0, -0.4, 0), (0, u * 260, 0), 0.9 * arc(u, 0.18, 0.80))
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        pitch, z, y = -16.0 * snap, 2.4 * snap, 0.5 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 3.0 * u) * env
        bank, head, jaw = 14.0 * sw, 22.0 * sw, 10.0 * env
    elif cid == "death":
        fall_d = death_progress(u)
        pitch, bank, y = -20.0 * fall_d, 152.0 * fall_d, 2.0 * fall_d
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        pitch, bank, y = -20.0 * fall_d, 152.0 * fall_d, 2.0 * fall_d - 3.0 * arc(u, 0.45, 0.85)
    elif cid == "recall":
        sit = window(u, 0.16, 0.36, 0.68, 0.88)
        pitch, y = -26.0 * sit, -0.5 * sit
        head = 16.0 * sin(tau * 2.0 * u) * sit
        if 0.36 <= u <= 0.82:
            fx_emit(p, "fx_blood_ring", (0, -0.4, 0), (0, u * 240, 0), 0.85 * window(u, 0.36, 0.48, 0.70, 0.82))
    elif cid == "taunt":
        cute = window(u, 0.08, 0.22, 0.38, 0.50)
        snarl = window(u, 0.44, 0.56, 0.78, 0.92)
        bank = 20.0 * cute - 8.0 * snarl
        pitch = -18.0 * snarl
        jaw = 32.0 * snarl
        cut = 0.8 * snarl
    else:
        raise ValueError(cid)

    p["body"] = _trunk([pitch + backflip, turn, bank], [0, 0, 0], [x, y, z])
    p["head"] = [nod, head, -0.5 * bank]
    p["jaw"] = [jaw, 0, 0]
    p["tail"] = [10.0 * sin(v - 0.6) + 22.0 * air, 9.0 * sin(v), 0]
    for sign, side in _SIDES:
        tw = pulse(u, 0.30 + 0.16 * sign, 0.36 + 0.16 * sign, 0.52 + 0.16 * sign) if cid == "idle" else 0.0
        trail = 22.0 * crouch + 38.0 * air + 26.0 * reach - 16.0 * recoil + 35.0 * fall_d
        p["ear_" + side] = [-5.0 + 6.0 * sin(v + 0.7 * sign) - trail - 16.0 * tw, 5.0 * sign * sin(v), sign * (12.0 * tw + 8.0 * reach + 36.0 * fall_d)]
        if "ear_tip_" + side in bones:
            p["ear_tip_" + side] = [-8.0 * sin(v - 0.65 * sign) - 0.36 * trail + 11.0 * recoil, 0, sign * 6.0 * tw]
        p["scarf_tail_" + side] = [6.0 * sin(2.0 * v - sign) - 24.0 * air - 13.0 * reach, sign * 15.0 * reach, sign * 8.0 * air]
        p["hind_hock_" + side] = [-18.0 * crouch + 20.0 * air + 9.0 * reach, 0, 0]
        for end in ("front", "hind"):
            front = end == "front"
            leg = f"{end}_leg_{side}"
            paw = f"{end}_paw_{side}"
            upper, toe = bones[leg], bones[paw]
            base_m = _mat(upper["rotation"])
            r_m = _mat(p["body"])
            parent_r = _mul(r_m, base_m)
            top = _add(p["body"][3:6], _apply(r_m, upper["offset"]))
            rest = _add(upper["offset"], _apply(base_m, toe["offset"]))
            target = _apply(_inv(parent_r), _sub(rest, top))
            v0 = toe["offset"]
            a = clamp(degrees(atan2(target[2], target[1]) - atan2(v0[2], v0[1])), -36.0, 36.0)
            w = clamp(air + fall_d)
            flex = (-56.0 + 30.0 * recoil) if front else (54.0 - 52.0 * recoil)
            spread, twist = -9.0 * sign, 0.0
            if front and cut > 0.0:
                w = max(w, clamp(cut * 1.2))
                flex = 14.0 * crouch - 86.0 * cut - 18.0 * recoil
                spread = -sign * (34.0 * sweep + 22.0 * cut)
                twist = sign * (-32.0 * sweep + 18.0 * cut)
            if front and cid in ("q", "q_chain"):
                w = max(w, pulse(u, 0.24, 0.38, 0.56))
                flex = -72.0 * air - 34.0 * reach
                spread = -sign * 20.0 * reach
            p[leg] = [a + (flex - a) * w, twist * w, spread * w]
            total = _mul(parent_r, _mat(p[leg]))
            paw_w = _add(top, _apply(total, v0))
            corr = _apply(_inv(r_m), _sub(rest, paw_w))
            p[leg] += [(1.0 - w) * clamp(e, -0.7, 0.7) for e in corr]
            p[paw] = _toward(_angles(_inv(total)), [16.0 if front else -10.0, 0.0, 0.0], w)
    before_y = p["body"][4]
    _floor_support(p, bones)
    if backflip == 0.0 and fall_d == 0.0:
        p["body"][4] = min(before_y, p["body"][4])
    return p


# ===========================================================================
# 31 PANDA (熊猫) — 22 clips
# ===========================================================================
PD_STATES = [
    ("idle", "待机与武姿", "扎马吐纳 · 肚腹呼吸", 3.2, "憨厚沉稳的武僧吐纳，肚腹与太极章随呼吸轻晃。", -1, "0.8 吸气|2.4 呼气"),
    ("move", "步态与翻滚", "四足快走", 1.15, "熊类典型的侧序四足步态，每次移重都沉实稳健。", -1, "0.0 左侧移重|0.575 右侧移重"),
    ("attack", "黑白拳与被动", "普攻 · 黑白左直拳", 0.84, "瑟提式左脚迈步踏稳，旋腰送出沉实左直拳。", 0.35, "0.14 蓄腰|0.35 左拳命中|0.62 回稳"),
    ("q", "技能与阵法", "破竹翻滚", 1.50, "蜷身抱团化作黑白滚球向前高速翻滚，终点展开震飞敌人。", 0.65, "0.22 蜷身成球|0.65 破竹滚冲|1.18 展身落定"),
    ("w", "技能与阵法", "醉卧乾坤", 2.15, "古拉加斯式顺势侧倒仰卧露肚嘲讽，四爪轻晃后轰然震地起身。", 0.90, "0.35 侧翻仰卧|0.90 醉卧嘲讽|1.68 震地起身"),
    ("e", "技能与阵法", "豪劲真伤崩拳", 1.05, "瑟提蓄意轰拳式大幅拧腰吸气聚劲，随后倾全身豪劲轰出中轴真伤重拳。", 0.44, "0.20 拧腰聚豪劲|0.44 崩拳真伤轰出|0.78 卸力回稳"),
    ("r", "技能与阵法", "翠竹困龙阵", 1.55, "双前掌高举蓄势轰然拍地，四周破土升起六根翠竹擂台围困敌军。", 0.64, "0.26 双掌高举|0.64 拍地起竹阵|1.18 昂首长啸"),
    ("ready", "待机与武姿", "太极起手式", 2.4, "微沉重心太极章轻悬，前掌微扣随时接招反打。", -1, "0.6 沉气|1.8 蓄劲"),
    ("inspect", "待机与武姿", "摸肚掂太极章", 2.8, "低头轻拍滚圆肚皮与太极章，悠然左右晃耳。", 1.25, "0.60 拍肚|1.25 掂太极章|2.25 回正"),
    ("walk", "步态与翻滚", "漫步摇摆", 1.55, "悠闲慢行时宽厚肩臀大幅摇摆，脚掌滚压地面。", -1, "0.0 左摇|0.775 右摇"),
    ("sprint", "步态与翻滚", "踏步疾奔", 0.78, "高速追击时前倾加大步幅疾奔，双耳向后伏贴。", -1, "0.0 左冲|0.39 右冲"),
    ("attack2", "黑白拳与被动", "普攻 · 黑白右重摆拳", 0.86, "紧接左拳之后的右重摆拳，拧胯带肩爆发双倍拳劲。", 0.36, "0.14 转胯|0.36 右重摆拳|0.64 收拳"),
    ("crit", "黑白拳与被动", "暴击 · 双掌震山", 1.02, "双前掌齐收腰侧后同时轰出，震开太极气浪。", 0.44, "0.18 双掌收腰|0.44 双掌震出|0.78 回稳"),
    ("passive_taiji", "黑白拳与被动", "守柔蓄劲 · 云手重拳", 1.12, "3 层太极劲满溢时云手画圆借力，一记重拳击退并回血。", 0.48, "0.20 云手引劲|0.48 太极重拳击退|0.86 吐纳"),
    ("q_charge", "技能与阵法", "破竹翻滚 · 蜷球蓄力", 1.00, "拉莫斯动力冲刺式原地蜷身压低蓄势，蓄力越久滚得越快。", -1, "0.0 压低蜷身|0.50 蓄劲微颤"),
    ("q_roll", "技能与阵法", "破竹翻滚 · 高速滚进", 0.80, "高速持续翻滚循环态，圆球轮廓紧贴地面飞驰。", -1, "0.0 滚转一周|0.40 倒立切地"),
    ("hurt", "反应与个性", "受击", 0.65, "宽厚身躯硬吃攻击反而积蓄豪劲，后倾半步即稳住下盘。", 0.14, "0.14 硬吃积劲|0.38 稳马"),
    ("stun", "反应与个性", "眩晕", 1.85, "受控晕头转向抱头摇晃，太极章乱甩。", 0.28, "0.25 失衡|1.32 回神"),
    ("death", "反应与个性", "阵亡 · 仰翻倒地", 2.00, "重心后仰圆滚滚翻倒在地，四爪朝天静止。", 1.20, "0.42 后仰|1.20 翻倒触地|1.80 静止"),
    ("respawn", "反应与个性", "复生 · 鲤鱼打挺", 1.90, "接续阵亡末帧，双后爪一蹬滚身挺立拍灰回归。", 1.05, "0.42 蹬腿|1.05 滚身挺立|1.68 稳马"),
    ("recall", "反应与个性", "回城 · 太极打坐", 3.20, "团坐地面双掌抱圆催动太极光环，吐纳完毕稳步起身。", 1.65, "0.65 团坐|1.65 太极成环|2.65 起身"),
    ("taunt", "反应与个性", "挑衅 · 拍肚哈哈", 2.30, "直起前身连拍滚圆肚皮，仰首咧嘴大笑挑衅。", 1.10, "0.48 起身拍肚|1.10 咧嘴大笑|1.92 落掌"),
]
PD_LOOPS = {"idle", "ready", "walk", "move", "sprint", "q_charge", "q_roll"}
PD_SKILLS = {"q_charge": "q", "q_roll": "q", "passive_taiji": "tai_chi_strike"}


def _pd_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_gold", "#fff4c7", "#f2b83ccc", radius=3.4, parent="root")
    add_burst(bones, "fx_burst", "#fff2bd", "#e09c30cc", radius=5.0, parent="root")
    add_ring(bones, "fx_taiji", "#f2f5f7cc", "#222933cc", radius=11.0, segs=10, thick=1.2, height=0.5, parent="root")
    for i in range(6):
        add_pillar(bones, f"fx_bamboo_{i}", "#3d8f44", "#98e06c", width=2.4, height=16.5, parent="root")


def _pd_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p: dict = {}
    init_fx(bones, p)
    is_loop = cid in PD_LOOPS
    v = tau * u if is_loop else 0.0
    breathe = sin(v)
    move_amp = 0.0
    x, y, z = 0.30 * breathe, 1.15 + 0.32 * breathe, 0.0
    pitch, yaw, bank = -0.65 * breathe, 2.0 * breathe, -1.6 * breathe
    face, turn, tilt, jaw = -1.0 + 1.5 * breathe, 3.8 * sin(v), 1.8 * cos(v), 2.0 + 1.4 * breathe
    spin = tuck = effort = fall_d = 0.0
    punch_dir = 0
    both_paws = False
    coil = hit = settle = 0.0

    if cid == "idle":
        pass
    elif cid == "ready":
        y, pitch, jaw = 1.65, 3.0, 5.0
    elif cid == "inspect":
        m = window(u, 0.14, 0.30, 0.68, 0.86)
        pitch, face, turn, bank = -10.0 * m, 18.0 * m, 14.0 * sin(tau * 2.0 * u) * m, 8.0 * sin(tau * 2.0 * u) * m
    elif cid in ("walk", "move", "sprint"):
        move_amp = 0.68 if cid == "walk" else 1.32 if cid == "sprint" else 1.0
        x = (1.3 if cid == "walk" else 0.95) * breathe
        y += 0.42 * cos(2.0 * v) * move_amp
        pitch += (4.5 if cid == "sprint" else 0.0)
    elif cid in ("attack", "attack2", "e", "passive_taiji"):
        cross = cid in ("attack2", "e", "passive_taiji")
        pwr = 1.45 if cid == "e" else 1.25 if cid == "passive_taiji" else 1.10 if cid == "attack2" else 1.0
        punch_dir = -1 if cross else 1
        coil = pulse(u, 0, 0.24, 0.40)
        hit = pulse(u, 0.25, 0.42, 0.68)
        settle = pulse(u, 0.45, 0.64, 0.96)
        x += punch_dir * (1.5 * coil - 1.3 * hit) * pwr
        z += (2.5 * coil - 3.6 * hit) * pwr
        y += 0.9 * coil - 0.95 * hit + 0.5 * settle
        pitch += (-3.5 * coil - 12.0 * hit + 2.0 * settle) * pwr
        yaw += punch_dir * (16.0 * coil - 21.0 * hit) * pwr
        bank += punch_dir * (-7.0 * coil - 11.0 * hit) * pwr
        face += 5.0 * coil + 9.0 * hit
        turn -= 0.75 * yaw
        jaw += 16.0 * hit * pwr
        effort = hit + 0.5 * coil
        if cid in ("e", "passive_taiji") and 0.34 <= u <= 0.78:
            fx_emit(p, "fx_flash_gold", (punch_dir * -2.0, -10.5, -16.0), (0, u * 260, 0), 1.35 * pulse(u, 0.34, 0.44, 0.70))
            fx_emit(p, "fx_taiji", (0, -0.45, -12.0), (0, u * 180, 0), 1.05 * pulse(u, 0.36, 0.48, 0.78))
    elif cid == "crit":
        both_paws = True
        coil, hit, settle = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.44, 0.70), pulse(u, 0.48, 0.68, 0.96)
        pitch += -12.0 * coil + 10.0 * hit
        z += 2.2 * coil - 3.5 * hit
        jaw += 20.0 * hit
        effort = hit + coil
        if 0.36 <= u <= 0.72:
            fx_emit(p, "fx_burst", (0, -10.0, -15.0), (0, u * 200, 0), 1.15 * pulse(u, 0.36, 0.46, 0.72))
    elif cid == "q":
        coil = pulse(u, 0, 0.20, 0.34)
        spin = smooth(clamp((u - 0.22) / 0.58))
        tuck = window(u, 0.04, 0.24, 0.76, 0.94)
        pitch += 360.0 * spin
        y += 1.6 * coil + 0.8 * pulse(u, 0.75, 0.86, 1.0)
        z += 2.0 * coil - 3.2 * pulse(u, 0.26, 0.64, 0.96)
        face += 46.0 * tuck
        jaw += 8.0 * coil
        effort = tuck
    elif cid == "q_charge":
        tuck = 0.88
        pitch += 24.0 + 4.0 * sin(2.0 * v)
        face += 42.0
        y += 1.4
        effort = 0.7
    elif cid == "q_roll":
        tuck = 1.0
        pitch += 360.0 * u
        face += 48.0
        effort = 1.0
    elif cid == "w":
        spin = window(u, 0.10, 0.36, 0.72, 0.96)
        tuck = window(u, 0.04, 0.20, 0.80, 0.98)
        bank += -9.0 * pulse(u, 0, 0.18, 0.32) + 174.0 * spin + 8.0 * spin * sin(5.0 * pi * u)
        x += -2.0 * pulse(u, 0, 0.18, 0.32) + 4.0 * spin
        pitch += 3.0 * spin
        face += 22.0 * spin
        turn += -16.0 * spin
        jaw += 20.0 * spin
        effort = spin
        if 0.68 <= u <= 0.92:
            fx_emit(p, "fx_taiji", (0, -0.45, 0), (0, u * 180, 0), 1.1 * pulse(u, 0.68, 0.78, 0.92))
    elif cid == "r":
        both_paws = True
        rise = pulse(u, 0, 0.24, 0.42)
        hit = pulse(u, 0.34, 0.46, 0.74)
        settle = pulse(u, 0.56, 0.74, 0.98)
        pitch += -24.0 * rise + 7.0 * hit - 4.0 * settle
        y += -2.9 * rise + 2.0 * hit
        z += 1.9 * rise - 2.0 * hit
        face += -14.0 * rise + 8.0 * hit - 18.0 * settle
        jaw += 14.0 * rise + 24.0 * settle
        effort = rise + hit
        if 0.24 <= u <= 0.94:
            bk = window(u, 0.24, 0.38, 0.80, 0.94)
            for i in range(6):
                ang = i * tau / 6.0 + 0.3
                fx_emit(p, f"fx_bamboo_{i}", (cos(ang) * 14.5, 0.0, sin(ang) * 14.5),
                        (0, degrees(ang), 0), bk, (1.0, max(0.05, bk), 1.0))
            fx_emit(p, "fx_burst", (0, -2.5, -5.0), (0, u * 180, 0), 1.2 * pulse(u, 0.32, 0.44, 0.68))
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        pitch, z, face = -12.0 * snap, 2.4 * snap, -10.0 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 2.5 * u) * env
        bank, turn, jaw = 12.0 * sw, 20.0 * sw, 10.0 * env
    elif cid == "death":
        fall_d = death_progress(u)
        tuck = fall_d
        bank += 174.0 * fall_d
        x += 3.5 * fall_d
        face += 22.0 * fall_d
        jaw += 16.0 * fall_d
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        tuck = fall_d
        bank += 174.0 * fall_d
        x += 3.5 * fall_d
        face += 22.0 * fall_d
        jaw += 16.0 * fall_d
    elif cid == "recall":
        sit = window(u, 0.16, 0.36, 0.70, 0.90)
        pitch, y, face = -26.0 * sit, 1.5 * sit, 12.0 * sit
        if 0.20 <= u <= 0.90:
            fx_emit(p, "fx_taiji", (0, -0.45, 0), (0, u * 240, 0), 1.1 * window(u, 0.20, 0.34, 0.76, 0.90))
    elif cid == "taunt":
        up = window(u, 0.12, 0.30, 0.68, 0.88)
        pitch, y, jaw = -24.0 * up, -1.6 * up, 24.0 * up + 6.0 * sin(tau * 5.0 * u) * up
        face = -12.0 * up
        both_paws = True
        coil = 0.5 * up
        hit = 0.35 * sin(tau * 4.0 * u) * up
    else:
        raise ValueError(cid)

    p["body"] = _trunk([pitch, yaw, bank], [0, 0, 1], [x, y, z])
    p["head"] = [face, turn, tilt]
    p["jaw"] = [jaw, 0, 0]
    p["tail"] = [5.0 * breathe + 20.0 * effort, 12.0 * sin(v - 0.5) + 12.0 * effort, 0]
    p["taiji_medallion"] = [4.0 * sin(2.0 * v - 0.65) + 7.0 * effort, 0, -6.0 * breathe]
    for side, name in _SIDES:
        p["ear_" + name] = [-4.0 * sin(v - 0.45 * side) - 18.0 * effort, 0, side * 4.0 * cos(v)]
        for end in ("front", "hind"):
            front = end == "front"
            st_z, st_h = quad_stride(u + (0.20 if front else 0.0) + (0.5 if side == 1 else 0.0), 0.64, 10.0 * min(1.15, move_amp), 3.0 * min(1.2, move_amp)) if move_amp > 0 else (0.0, 0.0)
            free, w = None, 0.0
            if tuck > 0.0:
                w = tuck
                paw_w = 18.0 * sin(7.0 * pi * u + side + (1 if front else 0)) if cid == "w" else 0.0
                free = [44.0 + paw_w if front else -41.0 + paw_w, -53.0 if front else 70.0, -12.0 * side, -8.0, 0.0]
            elif punch_dir != 0 and front and side == punch_dir:
                w = window(u, 0.02, 0.22, 0.56, 0.92)
                free = [29.0 * coil - 84.0 * hit - 28.0 * settle, -94.0 * coil - 10.0 * hit - 36.0 * settle,
                        -side * (34.0 * coil + 9.0 * hit), 16.0 * coil + 6.0 * hit, side * (18.0 * hit - 10.0 * coil)]
            elif both_paws and front:
                w = max(pulse(u, 0, 0.25, 0.44), window(u, 0.14, 0.30, 0.66, 0.86) if cid == "taunt" else 0.0)
                free = [-24.0 - 46.0 * hit, -54.0, -side * 34.0, -14.0, -side * 18.0]
            _leg(p, bones, "panda", end, name, st_z, st_h, 0.0, free, w)
    if tuck > 0.0:
        _floor_support(p, bones)
    if cid in ("q", "q_roll") and (spin == 1.0 or (cid == "q_roll" and u >= 1.0)):
        p["body"][0] -= 360.0
    return p


# ===========================================================================
# Module interface for pipeline.py
# ===========================================================================
def viewing_order(rig_id: str) -> list[str]:
    if rig_id == "camel_husk":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint", "turn_l", "turn_r",
            "attack", "attack2", "crit", "passive_bell",
            "q", "w", "w_solo", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "zombie_horse":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint", "turn_l", "turn_r",
            "attack", "attack2", "crit", "passive_chase",
            "q", "w", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "hoglin":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint",
            "attack", "attack2", "crit", "passive_rend",
            "q", "w", "e", "r", "r_charge",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "zoglin":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint",
            "attack", "attack2", "crit", "passive_frenzy",
            "q", "w", "e", "e_second", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "killer_rabbit":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint",
            "attack", "attack2", "crit", "passive_reset",
            "q", "q_chain", "w", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "panda":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint",
            "attack", "attack2", "crit", "passive_taiji",
            "q", "q_charge", "q_roll", "w", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    return [
        "idle", "ready", "inspect", "walk", "move", "sprint",
        "attack", "attack2", "crit", "passive_cracks",
        "q", "w", "e", "r",
        "hurt", "stun", "death", "respawn", "recall", "taunt",
    ]


def chains(rig_id: str) -> list[list[str]]:
    if rig_id == "panda":
        return [["death", "respawn"], ["q_charge", "q_roll", "q"]]
    if rig_id == "hoglin":
        return [["death", "respawn"], ["r_charge", "r"]]
    return [["death", "respawn"]]


def build_rig(rig_id: str) -> dict:
    if rig_id == "camel_husk":
        return build_studio_payload(
            rig_id, CH_STATES, CH_LOOPS,
            _seam_wrap(lambda b: _ch_pose(b, "idle", 0, CH_STATES[0][3], 0), _ch_pose, CH_LOOPS),
            equip_fn=_ch_equip, skill_map=CH_SKILLS,
        )
    if rig_id == "zombie_horse":
        return build_studio_payload(
            rig_id, ZH_STATES, ZH_LOOPS,
            _seam_wrap(lambda b: _zh_pose(b, "idle", 0, ZH_STATES[0][3], 0), _zh_pose, ZH_LOOPS),
            equip_fn=_zh_equip, skill_map=ZH_SKILLS,
        )
    if rig_id in ("hoglin", "zoglin", "ravager"):
        st, loops, sk = _bull_states(rig_id)
        return build_studio_payload(
            rig_id, st, loops,
            _seam_wrap(lambda b: _bull_pose(rig_id, b, "idle", 0, st[0][3], 0),
                       lambda b, c, s, d, u: _bull_pose(rig_id, b, c, s, d, u), loops),
            equip_fn=lambda b: _bull_equip(rig_id, b), skill_map=sk,
        )
    if rig_id == "killer_rabbit":
        return build_studio_payload(
            rig_id, KR_STATES, KR_LOOPS,
            _seam_wrap(lambda b: _kr_pose(b, "idle", 0, KR_STATES[0][3], 0), _kr_pose, KR_LOOPS),
            equip_fn=_kr_equip, skill_map=KR_SKILLS,
        )
    if rig_id == "panda":
        return build_studio_payload(
            rig_id, PD_STATES, PD_LOOPS,
            _seam_wrap(lambda b: _pd_pose(b, "idle", 0, PD_STATES[0][3], 0), _pd_pose, PD_LOOPS),
            equip_fn=_pd_equip, skill_map=PD_SKILLS,
        )
    raise ValueError(rig_id)
