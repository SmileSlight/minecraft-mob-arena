"""Wave 1 (Mounted & Riders): 08 spider_jockey & 33 skeleton_horse_rider.

Authentic mount-rider biomechanical coupling:
- spider_jockey: 8-leg independent spider tripod/wall-climb gait decoupled from bow torso IK,
  web trap lob, leaping vault, hunting snare barrage, and full reaction/personality set.
- skeleton_horse_rider: 2-link equine hoof IK (4-beat walk, 2-beat trot, 3-beat gallop,
  banking turns, high rear) coupled with stirrup rising trot, cape drag, lance IK, javelin throw,
  and staged charged cleave (charge / cancel / full R).
"""
from __future__ import annotations

from math import acos, atan2, cos, degrees, hypot, pi, sin, tau
import sys
from pathlib import Path

BATCH2_DIR = Path(__file__).resolve().parent
MOTION_LAB_DIR = BATCH2_DIR.parent
for p in (str(BATCH2_DIR), str(MOTION_LAB_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

from motions import archery
from motions.riders import _ik as equine_ik, _ride_legs
from weapons import _block, _bone, _taper

from common import (
    HIDE,
    add_burst,
    add_flash,
    add_ring,
    add_slash,
    add_web_mesh,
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


# ===========================================================================
# 08 SPIDER JOCKEY (蜘蛛骑士) — 22 clips
# ===========================================================================
SJ_STATES = [
    ("idle", "待机与警戒", "蛛伏巡视 · 低弓警戒", 3.6, "蜘蛛步足轻微探步，骑士低持蛛网骨弓环顾四周。", -1, "0.9 蛛螯轻动|2.2 侧望巡视"),
    ("move", "移动与攀壁", "八足疾行", 0.85, "八足交替三脚架步态行进，骑士上半身保持稳弓减震。", -1, "0.0 左组支撑|0.425 右组支撑"),
    ("attack", "弓术与普攻", "普攻 · 蛛网骨弓", 0.85, "骑士开肩满弓正射，蜘蛛下沉稳住发射重心。", 0.35, "0.10 搭箭|0.35 离弦|0.55 回稳"),
    ("q", "技能与变招", "缚网回旋箭", 1.35, "大角度横拉释放回旋网箭，蜘蛛侧倾跟望并迎回折返箭。", 0.45, "0.18 蓄拉|0.45 去程放出|0.90 折返禁锢"),
    ("w", "技能与变招", "多充捕猎网阱", 1.45, "蜘蛛伏地蓄稳，骑士右倾侧臂向前抛落捕猎蛛网陷阱。", 0.52, "0.20 探身|0.52 抛网脱手|0.88 网阱展开"),
    ("e", "技能与变招", "织网腾跃", 1.25, "蜘蛛压低八足爆发腾跃，起跳处留下蛛网，空中收足落地缓冲。", 0.32, "0.14 蓄蹲|0.32 腾空留网|0.82 落地缓冲"),
    ("r", "技能与变招", "天罗狩猎带", 2.15, "蜘蛛人立锚定展开狩猎网带，骑士高仰连发三轮追猎箭雨。", 0.65, "0.25 锚定蓄势|0.65 铺网第一箭|1.15 第二箭|1.58 第三箭"),
    ("ready", "待机与警戒", "战斗待机", 2.4, "骑士预搭紫晶蛛箭，蜘蛛前足微抬蓄势待扑。", -1, "0.6 吸气蓄弦|1.8 呼气沉腰"),
    ("inspect", "待机与警戒", "验弦抚蛛", 2.8, "骑士侧腕检视蛛丝弓弦，随后俯身轻拍蜘蛛背甲互动。", 1.25, "0.55 侧弓验弦|1.35 轻抚蛛甲|2.25 回正"),
    ("walk", "移动与攀壁", "潜行慢爬", 1.35, "减速或草丛潜伏时的低姿慢爬，步足拉长贴地接触期。", -1, "0.0 左组缓步|0.675 右组缓步"),
    ("sprint", "移动与攀壁", "狩猎奔袭", 0.65, "高速追击时蜘蛛大跨幅俯冲奔跑，骑士压低肩背避风。", -1, "0.0 前组抓地|0.325 后组蹬伸"),
    ("climb_wall", "移动与攀壁", "人蛛合狩 · 攀壁", 1.1, "贴墙潜行时蜘蛛躯干仰立攀爬，八足轮番钩抓岩面，骑士贴鞍稳平衡。", -1, "0.0 左足钩抓|0.55 右足钩抓"),
    ("attack2", "弓术与普攻", "普攻 · 侧身斜射", 0.80, "向右侧拧腰斜架骨弓快射，蜘蛛反向借力保持平稳。", 0.32, "0.12 拧腰|0.32 斜射离弦|0.58 收弓"),
    ("crit", "弓术与普攻", "暴击 · 控猎重箭", 1.10, "瞄准受控目标延长拉满重弦，紫晶闪光迸发后大幅展肩卸力。", 0.52, "0.18 蓄满|0.52 暴击离弦|0.76 展肩回正"),
    ("passive_hunt", "弓术与普攻", "人蛛合狩 · 追猎连击", 1.20, "命中标记目标时蜘蛛突进啃噬与骑士补箭同步衔接。", 0.48, "0.18 蛛噬前探|0.48 补箭回能|0.88 同步收势"),
    ("q_return", "技能与变招", "缚网箭 · 回程接箭", 1.15, "展示回旋网箭折返瞬间的侧身探抓与二次稳弓。", 0.55, "0.22 追踪折返|0.55 禁锢收网|0.90 复位"),
    ("hurt", "反应与个性", "受击", 0.65, "受创时蜘蛛步足扎地稳住底盘，骑士上身受震后仰迅速回瞄。", 0.14, "0.14 受震|0.35 稳鞍"),
    ("stun", "反应与个性", "眩晕", 1.80, "受控失衡时蜘蛛八足发软摇晃，骑士伏低扶鞍晃头回神。", 0.30, "0.25 失衡|1.30 回神"),
    ("death", "反应与个性", "阵亡 · 翻覆坠鞍", 1.95, "蜘蛛八足蜷缩向右侧翻倒，骑士脱手失衡滑落鞍座。", 1.15, "0.35 失力|1.15 翻倒触地|1.75 静止"),
    ("respawn", "反应与个性", "复生 · 翻身归鞍", 1.90, "接续阵亡末帧，蜘蛛撑足翻正，骑士翻身上鞍重新持弓。", 1.05, "0.40 撑足|1.05 翻身归鞍|1.65 持弓就位"),
    ("recall", "反应与个性", "回城 · 悬丝归巢", 3.20, "蜘蛛吐丝升空悬垂自转蓄能，骑士收弓致意后轻盈落地。", 1.65, "0.60 吐丝|1.65 悬垂聚能|2.65 落定"),
    ("taunt", "反应与个性", "挑衅 · 扬螯拉空弦", 2.40, "蜘蛛高扬前对步足与双螯威慑，骑士挑眉拉响空弦示威。", 1.15, "0.55 扬螯|1.15 拨弦示威|1.95 落足"),
]
SJ_LOOPS = {"idle", "ready", "walk", "move", "sprint", "climb_wall"}
SJ_SKILLS = {"q_return": "q", "climb_wall": "wall_ride_v6", "passive_hunt": "notch"}


def _sj_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_main", "#f7dcff", "#b549f2cc", radius=2.8, parent="root")
    add_burst(bones, "fx_burst", "#f8e2ff", "#9b3ce2cc", radius=4.2, parent="root")
    add_web_mesh(bones, "fx_web", "#edf6fa", "#c688f2cc", radius=7.5, parent="root")
    add_web_mesh(bones, "fx_web_trap", "#f3f7fa", "#d66cf0dd", radius=6.8, parent="root")
    add_ring(bones, "fx_web_band", "#e4edf5bb", "#b552e6cc", radius=11.5, segs=10, thick=0.95, height=0.45, parent="root")


def _sj_pose_core(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    out: dict = {}
    init_fx(bones, out)

    is_gait = cid in ("walk", "move", "sprint", "climb_wall")
    is_idle = cid in ("idle", "ready")
    beat = tau * u if (is_gait or is_idle) else 0.0
    f, g = sin(beat), sin(2.0 * beat)

    # Defaults for spider body
    pitch = 0.8 * f
    yaw = 0.0
    roll = 0.7 * g
    rise = 0.25 * f
    shift = 0.0
    side_x = 0.0
    flare = 0.0
    jump = 0.0
    crouch = 0.0
    mandible_open = 0.0
    spinneret_lift = 0.0
    move_amp = 0.0
    climb_tilt = 0.0
    recoil = 0.0
    volley = 0.0
    bow_action = "idle"
    bow_phase = 0.0
    chest_extra = [0.0, 0.0, 0.0]
    head_extra = [0.0, 0.0, 0.0]

    if cid == "idle":
        look = window(u, 0.18, 0.34, 0.45, 0.62) - 0.75 * window(u, 0.64, 0.76, 0.84, 0.96)
        yaw = 3.0 * look
        head_extra[1] = 18.0 * look
        chest_extra[1] = 6.0 * look
        bow_action, bow_phase = "idle", u
    elif cid == "ready":
        pitch = 3.0 + 1.0 * f
        rise = -0.7 + 0.3 * f
        flare = 6.0
        mandible_open = 0.25 + 0.1 * g
        bow_action, bow_phase = "attack", 0.36 + 0.03 * f
    elif cid == "inspect":
        p1 = window(u, 0.08, 0.22, 0.38, 0.52)
        p2 = window(u, 0.46, 0.58, 0.72, 0.88)
        pitch = -4.0 * p2
        yaw = -6.0 * p1 + 5.0 * p2
        chest_extra = [8.0 * p2, -16.0 * p1 + 12.0 * p2, -7.0 * p1]
        head_extra = [14.0 * p2, -12.0 * p1 + 8.0 * p2, 6.0 * p1]
        mandible_open = 0.35 * p2
        bow_action, bow_phase = "idle", 0.0
    elif cid == "walk":
        move_amp = 0.65
        pitch = 2.0 + 1.8 * g
        yaw = 2.6 * f
        roll = 1.6 * f
        rise = -0.35 + 0.28 * g
        bow_action, bow_phase = "move", u
    elif cid == "move":
        move_amp = 1.0
        pitch = 3.5 + 3.4 * g
        yaw = 4.2 * f
        roll = 2.5 * f
        rise = 0.42 * g
        bow_action, bow_phase = "move", u
    elif cid == "sprint":
        move_amp = 1.38
        pitch = 4.5 + 2.8 * g
        yaw = 6.2 * f
        roll = 3.2 * f
        rise = 0.8 + 0.55 * g
        chest_extra = [12.0, 0.0, 0.0]
        bow_action, bow_phase = "move", u
    elif cid == "climb_wall":
        move_amp = 1.05
        climb_tilt = 1.0
        pitch = -44.0 + 3.5 * g
        yaw = 4.8 * f
        roll = 3.5 * f
        rise = 7.0 + 0.5 * g
        shift = -1.6
        chest_extra = [26.0, 0.0, 0.0]
        head_extra = [-12.0, 0.0, 0.0]
        bow_action, bow_phase = "idle", 0.0
    elif cid == "attack":
        pre = pulse(u, 0.0, 0.24, 0.42)
        rel = pulse(u, 0.30, 0.42, 0.66)
        pitch = 4.5 * pre - 5.5 * rel
        rise = -0.9 * pre + 0.5 * rel
        shift = 1.2 * rel
        mandible_open = 0.55 * rel
        bow_action, bow_phase = "attack", u
        if 0.38 <= u <= 0.60:
            fx_emit(out, "fx_flash_main", (0.0, -17.5, -12.5), (0, u * 180, 0), 0.9 * pulse(u, 0.38, 0.44, 0.60))
    elif cid == "attack2":
        pre = pulse(u, 0.0, 0.22, 0.40)
        rel = pulse(u, 0.28, 0.41, 0.68)
        yaw = -11.0 * pre + 13.0 * rel
        roll = 7.0 * pre - 8.0 * rel
        pitch = 3.0 * pre - 4.0 * rel
        chest_extra = [4.0 * pre, 18.0 * pre - 14.0 * rel, -9.0 * rel]
        bow_action, bow_phase = "attack", u
        if 0.36 <= u <= 0.58:
            fx_emit(out, "fx_flash_main", (-3.0, -16.5, -12.0), (0, -25, 20), 0.85 * pulse(u, 0.36, 0.42, 0.58))
    elif cid == "crit":
        pre = pulse(u, 0.0, 0.36, 0.50)
        rel = pulse(u, 0.44, 0.52, 0.78)
        pitch = 7.5 * pre - 9.0 * rel
        rise = -1.6 * pre + 1.1 * rel
        shift = -1.1 * pre + 2.4 * rel
        flare = 14.0 * rel
        mandible_open = 0.85 * rel
        bow_action, bow_phase = "attack", clamp(u * 0.92 if u < 0.52 else 0.48 + (u - 0.52) * 1.08)
        if 0.46 <= u <= 0.72:
            fx_emit(out, "fx_flash_main", (0.0, -18.5, -14.0), (0, u * 240, 0), 1.35 * pulse(u, 0.46, 0.54, 0.72))
            fx_emit(out, "fx_burst", (0.0, -17.0, -22.0), (15, u * 120, 0), 0.95 * pulse(u, 0.50, 0.58, 0.74))
    elif cid == "passive_hunt":
        bite = pulse(u, 0.08, 0.26, 0.46)
        shot = pulse(u, 0.34, 0.48, 0.74)
        pitch = -8.0 * bite + 6.0 * shot
        shift = -3.4 * bite + 1.2 * shot
        rise = -0.8 * bite
        mandible_open = 1.1 * bite
        flare = 12.0 * bite
        bow_action, bow_phase = "attack", u
        if 0.42 <= u <= 0.74:
            fx_emit(out, "fx_flash_main", (0.0, -17.5, -13.0), (0, 90 * u, 0), 1.1 * pulse(u, 0.42, 0.50, 0.74))
    elif cid == "q":
        pre = pulse(u, 0.0, 0.24, 0.38)
        out_shot = pulse(u, 0.26, 0.36, 0.56)
        ret = pulse(u, 0.58, 0.70, 0.90)
        yaw = -13.0 * pre + 11.0 * out_shot - 9.0 * ret
        roll = 8.0 * pre - 10.0 * out_shot + 5.0 * ret
        pitch = 5.0 * pre - 6.0 * out_shot + 4.0 * ret
        flare = 16.0 * out_shot + 10.0 * ret
        mandible_open = 0.7 * out_shot + 0.4 * ret
        bow_action, bow_phase = "attack", clamp(u * 1.15)
        if 0.32 <= u <= 0.88:
            t_fly = (u - 0.32) / 0.56
            dist = 24.0 * sin(pi * t_fly)
            fx_emit(out, "fx_web", (sin(tau * t_fly) * 2.5, -15.5, -6.0 - dist),
                    (0, t_fly * 540, 0), 0.72 * window(u, 0.32, 0.38, 0.82, 0.88))
        if 0.62 <= u <= 0.84:
            fx_emit(out, "fx_burst", (0.0, -14.0, -16.0), (0, u * 180, 0), 0.95 * pulse(u, 0.62, 0.70, 0.84))
    elif cid == "q_return":
        track = window(u, 0.12, 0.28, 0.48, 0.62)
        catch = pulse(u, 0.42, 0.55, 0.82)
        yaw = 14.0 * track - 12.0 * catch
        roll = -7.0 * track + 8.0 * catch
        chest_extra = [4.0 * catch, -18.0 * catch, -6.0 * catch]
        bow_action, bow_phase = "idle", 0.0
        if 0.16 <= u <= 0.68:
            t_ret = (u - 0.16) / 0.52
            z = -26.0 * (1.0 - t_ret) - 4.0
            fx_emit(out, "fx_web", (2.0 * sin(pi * t_ret), -15.5, z), (0, t_ret * 420, 0),
                    0.75 * window(u, 0.16, 0.24, 0.58, 0.68))
        if 0.48 <= u <= 0.76:
            fx_emit(out, "fx_flash_main", (0.0, -16.0, -9.0), (0, u * 220, 0), 1.0 * pulse(u, 0.48, 0.56, 0.76))
    elif cid == "w":
        pre = pulse(u, 0.0, 0.22, 0.38)
        toss = pulse(u, 0.24, 0.38, 0.68)
        pitch = -4.5 * pre + 5.0 * toss
        rise = 0.5 * toss
        yaw = -10.0 * pre + 13.0 * toss
        roll = 5.0 * toss
        flare = 24.0 * toss
        spinneret_lift = -26.0 * toss
        mandible_open = 0.65 * toss
        bow_action, bow_phase = "w", u
        if 0.34 <= u <= 0.94:
            if u < 0.58:
                f_air = (u - 0.34) / 0.24
                z = -4.0 - 13.5 * f_air
                y = -14.0 * (1.0 - f_air) - 5.5 * arc(f_air, 0.0, 1.0)
                fx_emit(out, "fx_web_trap", (0.0, y, z), (f_air * 180, f_air * 240, 0), 0.38 + 0.35 * f_air)
            else:
                open_k = window(u, 0.56, 0.66, 0.84, 0.94)
                fx_emit(out, "fx_web_trap", (0.0, -0.35, -17.5), (0, 45 * open_k, 0), 1.08 * open_k, (1.15, 0.45, 1.15))
    elif cid == "e":
        crouch = pulse(u, 0.0, 0.16, 0.28)
        jump = arc(u, 0.20, 0.70)
        land = pulse(u, 0.66, 0.76, 0.95)
        rise = -0.7 * crouch + 9.2 * jump - 0.6 * land
        shift = 1.6 * crouch - 4.8 * jump + 0.8 * land
        pitch = 5.0 * crouch - 20.0 * pulse(u, 0.18, 0.34, 0.50) + 9.0 * pulse(u, 0.50, 0.68, 0.84)
        flare = -10.0 * crouch + 22.0 * jump + 12.0 * land
        spinneret_lift = -32.0 * jump
        chest_extra = [15.0 * jump, 0.0, 0.0]
        bow_action, bow_phase = "idle", 0.0
        if 0.22 <= u <= 0.90:
            wk = window(u, 0.22, 0.34, 0.76, 0.90)
            fx_emit(out, "fx_web", (0.0, -0.4, 3.5), (0, 25 * wk, 0), 1.05 * wk, (1.1, 0.35, 1.1))
    elif cid == "r":
        pre = pulse(u, 0.0, 0.18, 0.32)
        hold = window(u, 0.22, 0.32, 0.82, 0.96)
        volley = sum(pulse(u, s - 0.06, s, s + 0.08) for s in (0.31, 0.54, 0.74))
        pitch = 6.0 * pre - 11.0 * hold + 6.0 * volley
        rise = -1.2 * pre + 1.8 * hold - 0.8 * volley
        flare = 24.0 * hold + 7.0 * volley
        spinneret_lift = -24.0 * hold - 14.0 * volley
        mandible_open = 0.55 * hold + 0.5 * volley
        bow_action, bow_phase = "r", u
        if 0.26 <= u <= 0.94:
            bk = window(u, 0.26, 0.38, 0.84, 0.94)
            fx_emit(out, "fx_web_band", (0.0, -0.45, -16.0), (0, 12 * u, 0), 1.05 * bk, (0.92, 0.45, 1.45))
        if volley > 0.08:
            fx_emit(out, "fx_flash_main", (0.0, -19.0, -13.0), (0, u * 360, 0), 1.15 * volley)
    elif cid == "hurt":
        snap = pulse(u, 0.0, 0.20, 0.55)
        rec = pulse(u, 0.35, 0.62, 1.0)
        pitch = -6.0 * snap + 3.0 * rec
        roll = 5.0 * snap - 2.0 * rec
        rise = 1.0 * snap
        crouch = 0.25 * snap
        shift = 2.2 * snap
        chest_extra = [-18.0 * snap, -14.0 * snap, -11.0 * snap]
        head_extra = [-16.0 * snap, 12.0 * snap, 9.0 * snap]
        bow_action, bow_phase = "idle", 0.0
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sway = sin(tau * 2.5 * u) * env
        pitch = 4.0 * env + 3.0 * cos(tau * 2.5 * u) * env
        roll = 7.0 * sway
        rise = 0.6 * env
        crouch = 0.35 * env
        chest_extra = [16.0 * env, 14.0 * sway, -10.0 * sway]
        head_extra = [18.0 * env, -18.0 * sway, 14.0 * sway]
        bow_action, bow_phase = "idle", 0.0
    elif cid == "death":
        d = death_progress(u)
        shudder = pulse(u, 0.0, 0.15, 0.34)
        roll = 148.0 * d - 12.0 * shudder
        pitch = -14.0 * shudder + 10.0 * d
        rise = 4.2 * d + 1.5 * shudder
        side_x = 3.5 * d
        flare = -22.0 * d
        jump = 0.85 * d
        chest_extra = [26.0 * d, -22.0 * d, 24.0 * d]
        head_extra = [22.0 * d, 20.0 * d, -14.0 * d]
        bow_action, bow_phase = "idle", 0.0
    elif cid == "respawn":
        d = respawn_progress(u)
        roll = 148.0 * d
        pitch = 10.0 * d - 10.0 * pulse(u, 0.45, 0.66, 0.90)
        rise = 4.2 * d + 2.2 * pulse(u, 0.55, 0.72, 0.92)
        side_x = 3.5 * d
        flare = -22.0 * d + 14.0 * pulse(u, 0.60, 0.76, 0.96)
        jump = 0.85 * d
        chest_extra = [26.0 * d, -22.0 * d, 24.0 * d]
        head_extra = [22.0 * d, 20.0 * d, -14.0 * d]
        bow_action, bow_phase = "idle", 0.0
    elif cid == "recall":
        lift = window(u, 0.16, 0.40, 0.72, 0.92)
        spin = 360.0 * smooth(clamp((u - 0.22) / 0.56))
        rise = 7.5 * lift + 0.6 * sin(tau * 3.0 * u) * lift
        yaw = spin
        pitch = -10.0 * lift
        jump = 0.65 * lift
        flare = 16.0 * lift
        chest_extra = [-12.0 * lift, 0.0, 0.0]
        bow_action, bow_phase = "idle", 0.0
        if 0.14 <= u <= 0.94:
            fx_emit(out, "fx_web_band", (0.0, -0.4, 0.0), (0, u * 180, 0), 0.95 * window(u, 0.14, 0.26, 0.80, 0.94))
    elif cid == "taunt":
        rear = window(u, 0.14, 0.30, 0.64, 0.86)
        wave = sin(tau * 4.0 * u) * rear
        pitch = -24.0 * rear
        rise = 2.6 * rear
        flare = 22.0 * rear
        mandible_open = 1.0 * rear + 0.3 * wave
        chest_extra = [14.0 * rear, 16.0 * wave, 0.0]
        head_extra = [-10.0 * rear, -12.0 * wave, 8.0 * wave]
        bow_action, bow_phase = "attack", 0.38 * rear
    else:
        raise ValueError(f"Unknown spider_jockey clip: {cid}")

    if cid not in ("death", "respawn", "climb_wall"):
        rise = max(rise, abs(pitch) * 0.16 + abs(roll) * 0.10)
    out["mount"] = [pitch, yaw, roll, side_x, -rise, shift]
    out["m_head"] = [-pitch * 0.65 + 6.0 * mandible_open, 2.0 * f - yaw * 0.5, -roll * 0.45]
    out["m_spinneret"] = [8.0 * g + spinneret_lift, 4.0 * f, 0.0]
    for side, sign in (("left", 1), ("right", -1)):
        for mandible in ("mandible_", "outer_mandible_"):
            for hook in ("", "_hook"):
                name = "m_" + mandible + side + hook
                if name in bones:
                    out[name] = [0.0, 0.0, sign * (3.0 + 2.0 * f + 20.0 * mandible_open)]
        for row in range(4):
            step = beat + pi * (row + (sign < 0)) + row * 0.16
            swing = sin(step) * move_amp
            lift = (max(0.0, cos(step)) ** 1.45) * move_amp
            claw = (3 - row) / 3.0
            brace = sign * roll - (1.0 - 2.0 * row / 3.0) * pitch
            fan = (1.0 - 2.0 * row / 3.0) * flare
            rear_wave = 24.0 * (1.0 if row == 0 else 0.55 if row == 1 else 0.0) * (
                window(u, 0.14, 0.30, 0.64, 0.86) if cid == "taunt" else 0.0
            )
            fold = 14.0 * jump - 3.0 * min(0.0, rise) + 8.0 * crouch
            out[f"m_spider_leg_{side}_{row}"] = [
                4.0 * swing - rear_wave * 0.8 + 12.0 * climb_tilt * (0.5 - row / 3.0),
                sign * (13.0 * swing + fan),
                sign * (-12.0 * lift + fold * 0.4 - brace * 0.45 - rear_wave * 0.6),
            ]
            out[f"m_spider_knee_{side}_{row}"] = [
                0.0, 0.0, sign * (9.0 * lift + 20.0 * jump - claw * 0.45 * flare + rear_wave * 0.4),
            ]
            out[f"m_spider_ankle_{side}_{row}"] = [
                -5.0 * swing, 0.0, sign * (12.0 * lift + 24.0 * jump + claw * 0.21 * flare),
            ]

    # Decoupled skeleton archer bow upper body
    arm = archery.sample("skeleton", bow_action, bow_phase, bones)
    for name, value in arm.items():
        if name not in ("root", "hips") and not name.endswith(("_leg", "_shin", "_foot")):
            out[name] = list(value)
    out["chest"][0] += 6.0 + 11.0 * jump - pitch * 0.52 - 5.0 * volley + chest_extra[0]
    out["chest"][1] += arm["hips"][1] - 0.58 * yaw + chest_extra[1]
    out["chest"][2] += -0.50 * roll + chest_extra[2]
    out["head"][0] += -4.0 - 8.0 * jump + head_extra[0]
    out["head"][1] += head_extra[1]
    out["head"][2] += head_extra[2]
    weight = 0.38 * crouch + 0.65 * jump + (0.25 + 0.25 * g if move_amp > 0 else 0.0)
    out["hips"] = [0.0, 0.0, 0.0, 0.0, -weight, 0.0]
    _ride_legs(out, True, weight)
    if "rider_mantle" in bones:
        out["rider_mantle"] = [12.0 + 16.0 * jump + 14.0 * move_amp + 7.0 * g, -yaw * 0.35, 0.0]
    return out


def _sj_sampler(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    idle0 = _sj_pose_core(bones, "idle", 0.0, SJ_STATES[0][3], 0.0)
    pose = _sj_pose_core(bones, cid, sec, dur, u)
    if cid in SJ_LOOPS:
        return pose
    if cid == "death":
        if u < 0.08:
            return blend_poses(idle0, pose, ramp(u, 0.0, 0.08))
        return pose
    if cid == "respawn":
        if u > 0.90:
            return blend_poses(pose, idle0, ramp(u, 0.90, 1.0))
        return pose
    # Seam blend back to idle0 at endpoints
    w_in = ramp(u, 0.0, 0.07)
    w_out = 1.0 - ramp(u, 0.92, 1.0)
    w = min(w_in, w_out)
    return blend_poses(idle0, pose, w)


# ===========================================================================
# 33 SKELETON HORSE RIDER (骷髅马骑兵) — 24 clips
# ===========================================================================
SHR_STATES = [
    ("idle", "待机与巡哨", "亡骑巡哨 · 战马刨蹄", 3.8, "战马颈部轻晃并偶有刨蹄，骑手单手控缰、骨矛斜指。", -1, "0.8 昂首|2.4 刨蹄"),
    ("move", "骑乘步态", "二拍快步", 0.90, "对角蹄同步落地的标准骑兵快步，骑手随步幅轻压脚镫起伏。", -1, "0.0 左前右后|0.45 右前左后"),
    ("attack", "矛术与普攻", "普攻 · 亡骑骨矛突刺", 0.85, "战马沉肩前送，骑手旋腰送矛直刺目标。", 0.34, "0.14 蓄矛|0.34 突刺命中|0.62 收矛"),
    ("q", "技能与蓄力", "燎原外环矛", 1.05, "骨矛向外大弧横扫 360° 外环，战马反向压弯平衡离心力。", 0.42, "0.18 引矛|0.42 外环横扫|0.76 收锋"),
    ("w", "技能与蓄力", "幽冥掷矛", 1.15, "战马稳步前趋，骑手高举骨矛后拉掷出幽冥投矛，随后凝召新矛回手。", 0.44, "0.18 高举引臂|0.44 脱手掷矛|0.88 召矛归手"),
    ("e", "技能与蓄力", "亡骑震蹄", 1.15, "战马高昂前躯人立再重踏震地，掀开环形震荡气浪拉开枪距。", 0.50, "0.24 战马人立|0.50 震蹄重踏|0.86 稳鞍"),
    ("r", "技能与蓄力", "雷霆绝命冲", 2.10, "蓄势刨蹄后全速雷霆奔袭携敌，终点大跨步挥矛横斩收尾。", 1.28, "0.28 蓄势|0.65 全速奔袭|1.28 终点绝命斩|1.78 勒缰"),
    ("ready", "待机与巡哨", "持矛临战", 2.4, "战马双耳前竖呼吸深沉，骑手放平骨矛进入冲刺戒备。", -1, "0.6 吸气沉鞍|1.8 压矛"),
    ("inspect", "待机与巡哨", "检视骨矛 · 抚马", 2.9, "骑手抬矛细察骨锋裂光，随后俯身轻拍骷髅战马颈骨。", 1.20, "0.65 验锋|1.45 抚马|2.35 回正"),
    ("walk", "骑乘步态", "四拍慢步", 1.45, "四蹄依序落地的古典四拍慢步，骑手与披风轻柔晃动。", -1, "0.0 左后|0.36 左前|0.72 右后|1.08 右前"),
    ("sprint", "骑乘步态", "三拍奔袭 · 雷蹄驰势", 0.68, "非对称三拍全速驰骋并含悬空相，骨矛压低贴侧凝聚势能。", -1, "0.0 后蹬腾空|0.34 前蹄接重"),
    ("turn_l", "骑乘步态", "左倾压弯", 0.90, "战马向左侧大幅压弯疾驰，骑手顺势侧倾保持矛锋内指。", -1, "0.0 左倾入弯|0.45 切弯"),
    ("turn_r", "骑乘步态", "右倾压弯", 0.90, "战马向右侧大幅压弯疾驰，披风向外飘甩。", -1, "0.0 右倾入弯|0.45 切弯"),
    ("attack2", "矛术与普攻", "普攻 · 反手横削", 0.85, "由左侧反手拉回横削，与直刺形成连贯普攻交替节奏。", 0.34, "0.14 回收蓄势|0.34 反手横削|0.64 归位"),
    ("crit", "矛术与普攻", "暴击 · 满势穿甲刺", 1.10, "满势状态下战马前扑助推，骑手沉腰全力穿刺迸出雷光。", 0.48, "0.20 沉腰压矛|0.48 穿甲重刺|0.82 卸力"),
    ("passive_momentum", "矛术与普攻", "雷蹄驰势 · 满势首击", 1.15, "势能满层时青蓝魂焰绕矛奔涌，首击破甲同时回能。", 0.46, "0.18 势能涌动|0.46 破甲重击|0.86 稳缰"),
    ("r_charge", "技能与蓄力", "绝命冲 · 蓄力踏蹄", 1.10, "蓄力期间战马压低前胸、前蹄急促踏地，骨矛凝聚雷电。", -1, "0.0 压胸蓄能|0.55 踏蹄积势"),
    ("r_cancel", "技能与蓄力", "绝命冲 · 勒缰取消", 0.95, "蓄力中途猛勒缰绳，战马扬颈制动后退半步回归待机。", 0.32, "0.18 猛勒缰绳|0.36 制动扬颈|0.78 回稳"),
    ("hurt", "反应与个性", "受击", 0.65, "受到冲击时骑士后仰紧控缰绳，战马侧晃稳蹄。", 0.14, "0.14 受击|0.38 稳鞍"),
    ("stun", "反应与个性", "眩晕", 1.85, "被硬控打断势能，战马低头踉跄，骑士伏低晃肩恢复平衡。", 0.28, "0.25 势能受挫|1.35 重整"),
    ("death", "反应与个性", "阵亡 · 坠马跪倒", 2.00, "战马前膝跪地侧倾倒下，骑手脱缰向前滑坠地面。", 1.18, "0.40 屈膝|1.18 倒地|1.78 静止"),
    ("respawn", "反应与个性", "复生 · 亡骑重聚", 1.95, "接续阵亡末帧，骷髅战马昂首撑起，亡骑翻身上鞍提矛。", 1.05, "0.42 战马起身|1.05 上鞍提矛|1.70 归位"),
    ("recall", "反应与个性", "回城 · 敕令归冥", 3.30, "勒马扬蹄高举骨矛引召幽冥法阵，随后缓缓落蹄归位。", 1.75, "0.65 勒马|1.75 举矛召阵|2.75 落蹄"),
    ("taunt", "反应与个性", "挑衅 · 人立指天", 2.40, "战马高高人立嘶鸣，骑手平举骨矛直指敌阵挑衅。", 1.10, "0.50 人立嘶鸣|1.10 矛指敌阵|1.95 落定"),
]
SHR_LOOPS = {"idle", "ready", "walk", "move", "sprint", "turn_l", "turn_r", "r_charge"}
SHR_SKILLS = {"r_charge": "r", "r_cancel": "r", "passive_momentum": "soot"}


def _shr_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_main", "#d9ffff", "#4ce0f5cc", radius=3.2, parent="root")
    add_burst(bones, "fx_burst", "#e6ffff", "#58d4f0cc", radius=4.8, parent="root")
    add_slash(bones, "fx_lance_wave", "#d9ffff", "#3ec6e8cc", span=15.0, parent="root")
    add_ring(bones, "fx_shockwave", "#a8f2ffbb", "#4c9ec4cc", radius=11.0, segs=10, thick=1.1, height=0.5, parent="root")
    # Spectral thrown spear prop for W
    sp = _bone(bones, "fx_spear", "root")
    _block(sp, "#452f37", 0, 0, -2.5, 1.1, 1.1, 18.0)
    _taper(sp, "#6fe8f3", (0, 0, -11.5), (0, 0, -19.0), 2.8, 0.1)
    _taper(sp, "#d8ffff", (0, 0, -9.0), (0, 0, -17.5), 1.6, 0.08)


def _shr_stride(q: float, mode: str, fore: bool) -> tuple[float, float]:
    q %= 1.0
    if mode == "walk":
        stance, reach, h = 0.68, 4.1, (3.4 if fore else 2.8)
    elif mode == "sprint":
        stance, reach, h = 0.30, 7.2, (7.4 if fore else 6.0)
    else:
        stance, reach, h = 0.42, 5.5, (5.4 if fore else 4.3)
    if q < stance:
        return (2.0 * q / stance - 1.0) * reach, 0.0
    u = (q - stance) / (1.0 - stance)
    return (1.0 - 2.0 * smooth(u)) * reach, (sin(pi * u) ** 2) * h


def _shr_pose_core(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    out: dict = {}
    init_fx(bones, out)

    is_gait = cid in ("walk", "move", "sprint", "turn_l", "turn_r")
    is_idle = cid in ("idle", "ready", "r_charge")
    phase = tau * u if (is_gait or is_idle) else 0.0
    f, g = sin(phase), sin(2.0 * phase)

    # Equine parameters
    pitch = 0.4 * f
    yaw = 0.0
    roll = 0.0
    rise = 0.12 * f
    travel = 0.0
    side_x = 0.0
    neck = 1.6 * f
    head_nod = 2.0 * g
    head_yaw = 0.0
    jaw = 3.0 * g
    front_lift = 0.0
    front_reach = 0.0
    hind_tuck = 0.0
    paw_right = 0.0
    pace = 0.0
    gait_mode = "move"
    beat = u
    wind = 0.0

    # Rider lance parameters
    lean = 6.0 + 0.8 * f
    r_yaw = 7.0 + 2.0 * f
    r_tilt = -2.0
    lx, ly, lz = -8.0, 4.6 + 0.25 * f, -4.3 - 0.22 * g
    elev, aim = -40.0 + 3.5 * g, 7.0
    weapon_scale = 1.0
    weapon_z = 0.0
    fall_d = 0.0

    if cid == "idle":
        paw_right = pulse(u, 0.56, 0.68, 0.84)
        front_lift = 0.0
        neck += -8.0 * paw_right
        head_yaw = 6.0 * sin(phase) - 9.0 * paw_right
    elif cid == "ready":
        pitch = 3.5 + 0.8 * f
        rise = -0.5 + 0.2 * f
        neck = 9.0 + 1.5 * f
        lean = 14.0 + 1.2 * f
        elev = -12.0 + 2.0 * g
        lz = -6.2
    elif cid == "inspect":
        p1 = window(u, 0.10, 0.24, 0.40, 0.54)
        p2 = window(u, 0.48, 0.60, 0.74, 0.90)
        neck = -9.0 * p2
        head_yaw = -12.0 * p2
        lean = 6.0 - 5.0 * p1 + 16.0 * p2
        r_yaw = 7.0 - 18.0 * p1 + 10.0 * p2
        lx += 3.5 * p1
        ly -= 4.2 * p1
        elev += 34.0 * p1 - 15.0 * p2
        aim += -26.0 * p1
    elif cid == "walk":
        pace, gait_mode, beat = 0.72, "walk", u
        lean += 5.0
        elev += 10.0
    elif cid == "move":
        pace, gait_mode, beat = 1.0, "move", u
        lean += 12.0
        elev += 24.0
    elif cid == "sprint":
        pace, gait_mode, beat = 1.30, "sprint", u
        pitch += 6.0
        neck += 16.0
        lean += 22.0
        elev += 44.0
        lz -= 2.2
    elif cid in ("turn_l", "turn_r"):
        sgn = 1.0 if cid == "turn_l" else -1.0
        pace, gait_mode, beat = 1.08, "move", u
        roll = sgn * 15.0
        yaw = sgn * 10.0
        head_yaw = sgn * 16.0
        lean += 14.0
        r_tilt = sgn * 8.0
        r_yaw += sgn * 14.0
        elev += 26.0
    elif cid == "attack":
        pre = pulse(u, 0.0, 0.22, 0.38)
        hit = pulse(u, 0.22, 0.40, 0.72)
        rec = pulse(u, 0.48, 0.70, 1.0)
        pitch += -5.0 * pre + 4.0 * hit
        rise += -0.6 * pre - 0.5 * hit
        travel = 1.8 * pre - 2.6 * hit
        neck += -9.0 * pre + 14.0 * hit
        front_lift, front_reach = 2.0 * pre, -3.5 * hit
        r_yaw += 20.0 * pre - 34.0 * hit + 6.0 * rec
        lean += -6.0 * pre + 12.0 * hit
        lx -= 1.2 * pre
        ly -= 1.6 * hit
        lz += 6.2 * pre - 8.4 * hit
        elev += 52.0 * hit + 8.0 * rec
        aim += 6.0 * pre - 9.0 * hit
        wind = hit
        if 0.34 <= u <= 0.58:
            fx_emit(out, "fx_flash_main", (-4.5, -26.0, -24.0), (0, 0, 0), 1.0 * pulse(u, 0.34, 0.42, 0.58))
    elif cid == "attack2":
        pre = pulse(u, 0.0, 0.22, 0.38)
        hit = pulse(u, 0.24, 0.40, 0.72)
        arc_s = smooth(clamp((u - 0.24) / 0.34))
        broad = window(u, 0.06, 0.24, 0.62, 0.90)
        pitch += 3.0 * hit
        yaw = -8.0 * pre + 10.0 * hit
        r_yaw += (-38.0 + 72.0 * arc_s) * broad
        r_tilt += (-9.0 + 16.0 * arc_s) * broad
        lx += (-4.0 + 8.0 * arc_s) * broad
        ly -= 5.0 * broad
        lz -= 5.2 * hit
        elev += 34.0 * broad
        aim += (-65.0 + 130.0 * arc_s) * broad
        wind = hit
        if 0.32 <= u <= 0.60:
            fx_emit(out, "fx_lance_wave", (0.0, -24.0, -14.0), (0, -45 + 110 * arc_s, 8),
                    0.78 * pulse(u, 0.32, 0.44, 0.60))
    elif cid in ("crit", "passive_momentum"):
        pre = pulse(u, 0.0, 0.28, 0.44)
        hit = pulse(u, 0.30, 0.45, 0.74)
        pitch += -9.0 * pre + 7.5 * hit
        rise += 0.9 * pre - 1.2 * hit
        travel = 2.6 * pre - 4.2 * hit
        neck += -12.0 * pre + 18.0 * hit
        front_lift, front_reach = 4.2 * pre, -4.8 * hit
        lean += -10.0 * pre + 19.0 * hit
        r_yaw += 26.0 * pre - 42.0 * hit
        ly -= 2.6 * hit
        lz += 7.5 * pre - 10.2 * hit
        elev += 58.0 * hit
        wind = hit
        if 0.38 <= u <= 0.68:
            fx_emit(out, "fx_flash_main", (-3.5, -26.0, -26.0), (0, u * 260, 0), 1.45 * pulse(u, 0.38, 0.46, 0.68))
            fx_emit(out, "fx_burst", (-3.0, -25.0, -28.0), (0, u * 180, 0), 1.15 * pulse(u, 0.40, 0.48, 0.70))
    elif cid == "q":
        pre = pulse(u, 0.0, 0.22, 0.38)
        hit = pulse(u, 0.24, 0.40, 0.74)
        broad = window(u, 0.05, 0.24, 0.64, 0.92)
        arc_s = smooth(clamp((u - 0.22) / 0.36))
        pitch += 3.5 * hit
        rise += -1.0 * pre - 0.6 * hit
        yaw = 11.0 * sin(tau * u) * broad
        neck += 18.0 * hit
        r_yaw += 64.0 * (1.0 - 2.0 * arc_s) * broad
        r_tilt += (14.0 * arc_s - 7.0) * broad
        lx += (7.2 * arc_s - 3.2) * broad
        ly -= 7.4 * broad
        lz += 2.0 * pre - 6.8 * hit
        aim += (112.0 * (1.0 - 2.0 * arc_s) - 7.0) * broad
        elev += 38.0 * broad
        wind = hit
        if 0.26 <= u <= 0.68:
            fx_emit(out, "fx_lance_wave", (0.0, -25.0, -10.0), (0, 85 - 190 * arc_s, 0),
                    1.15 * window(u, 0.26, 0.36, 0.56, 0.68))
    elif cid == "w":
        pre = pulse(u, 0.0, 0.24, 0.40)
        hit = pulse(u, 0.26, 0.40, 0.72)
        pitch += -4.0 * pre + 6.0 * hit
        rise += -0.6 * pre - 0.8 * hit
        travel = 0.8 * pre - 1.8 * hit
        neck += 20.0 * hit
        lean += -17.0 * pre + 19.0 * hit
        r_yaw += 41.0 * pre - 38.0 * hit
        r_tilt += 9.0 * pre - 4.0 * hit
        lx += 2.6 * hit
        ly -= 9.5 * pre + 5.2 * hit
        lz += 8.5 * pre - 8.2 * hit
        elev += 34.0 * pre + 42.0 * hit
        aim += 7.0 * pre - 7.0 * hit
        wind = hit
        # Hide held weapon after throw and launch fx_spear
        hide_k = window(u, 0.41, 0.46, 0.78, 0.88)
        weapon_scale = max(0.001, 1.0 - 0.999 * hide_k)
        weapon_z = -4.0 * clamp((u - 0.38) / 0.08)
        if 0.39 <= u <= 0.76:
            ft = (u - 0.39) / 0.37
            fx_emit(out, "fx_spear", (-6.0 * (1.0 - ft), -29.0 + 3.5 * ft, -14.0 - 30.0 * ft),
                    (6.0 * ft, 0, ft * 360), 1.05 * window(u, 0.39, 0.43, 0.68, 0.76))
            fx_emit(out, "fx_flash_main", (-5.5, -28.5, -14.0), (0, u * 240, 0), 0.95 * pulse(u, 0.39, 0.44, 0.55))
    elif cid == "e":
        rear = pulse(u, 0.04, 0.28, 0.46)
        stomp = pulse(u, 0.40, 0.50, 0.76)
        pitch += -34.0 * rear + 7.5 * stomp
        rise += 2.6 * rear - 2.0 * stomp
        travel = 4.2 * rear - 1.5 * stomp
        neck += -12.0 * rear + 20.0 * stomp
        front_lift = 12.5 * rear
        front_reach = -3.8 * rear
        elev += -36.0 * rear + 32.0 * stomp
        ly -= 6.5 * rear
        lean += -8.0 * rear + 12.0 * stomp
        wind = rear + stomp
        if 0.42 <= u <= 0.84:
            sk = window(u, 0.42, 0.50, 0.70, 0.84)
            grow = 0.45 + 0.85 * ramp(u, 0.42, 0.74)
            fx_emit(out, "fx_shockwave", (0.0, -0.4, -5.0), (0, u * 90, 0), sk * grow, (1.0, 0.4, 1.0))
    elif cid == "r":
        charge = pulse(u, 0.0, 0.14, 0.26)
        gallop = window(u, 0.18, 0.28, 0.56, 0.68)
        cleave = pulse(u, 0.54, 0.64, 0.86)
        arc_s = smooth(clamp((u - 0.54) / 0.24))
        pace = 1.35 * gallop
        gait_mode = "sprint"
        beat = u * 2.6
        pitch += 6.0 * charge - 6.0 * gallop + 5.5 * cleave
        rise += -1.3 * charge + 1.4 * gallop - 1.8 * cleave
        travel = 2.8 * charge - 6.2 * gallop - 2.4 * cleave
        neck += 24.0 * gallop + 16.0 * cleave
        front_lift, hind_tuck = 3.2 * gallop, 3.5 * gallop
        lean += 16.0 * gallop + 10.0 * cleave
        r_yaw += 48.0 * (1.0 - 2.0 * arc_s) * cleave
        lx += (7.5 * arc_s - 3.5) * cleave
        ly -= 7.2 * cleave
        lz += 2.2 * charge - 6.5 * gallop - 7.5 * cleave
        aim += (88.0 * (1.0 - 2.0 * arc_s) - 7.0) * cleave
        elev += 34.0 * gallop + 32.0 * cleave
        wind = gallop + cleave
        if 0.22 <= u <= 0.70:
            fx_emit(out, "fx_flash_main", (-4.0, -24.0, -18.0), (0, u * 420, 0), 1.15 * gallop)
        if 0.56 <= u <= 0.84:
            fx_emit(out, "fx_lance_wave", (0.0, -25.0, -14.0), (0, 80 - 180 * arc_s, 0),
                    1.32 * pulse(u, 0.56, 0.65, 0.84))
            fx_emit(out, "fx_burst", (0.0, -24.0, -22.0), (0, u * 240, 0), 1.2 * pulse(u, 0.58, 0.65, 0.80))
    elif cid == "r_charge":
        paw_right = max(0.0, sin(phase * 2.0)) ** 1.5
        pitch = 6.5 + 2.0 * g
        rise = -1.4 + 0.35 * g
        neck = 19.0 + 3.0 * f
        lean = 18.0 + 2.0 * g
        elev = 18.0 + 3.0 * f
        lz = -6.8
        wind = 0.7
        fx_emit(out, "fx_flash_main", (-4.5, -24.0, -19.0), (0, u * 360, 0), 0.75 + 0.25 * g)
    elif cid == "r_cancel":
        brake = pulse(u, 0.08, 0.36, 0.78)
        pitch = -18.0 * brake
        rise = 1.4 * brake
        travel = 3.2 * brake
        neck = -16.0 * brake
        front_lift = 5.5 * brake
        lean = -10.0 * brake
        elev = -28.0 * brake
        ly -= 3.5 * brake
    elif cid == "hurt":
        snap = pulse(u, 0.0, 0.20, 0.55)
        pitch = -10.0 * snap
        roll = 8.0 * snap
        travel = 2.4 * snap
        lean = -16.0 * snap
        r_yaw -= 18.0 * snap
        elev -= 18.0 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 2.5 * u) * env
        pitch = 9.0 * env
        roll = 9.0 * sw
        rise = -1.4 * env
        neck = 22.0 * env + 8.0 * sw
        lean = 22.0 * env
        r_yaw = 18.0 * sw
        elev = -24.0 * env
    elif cid == "death":
        fall_d = death_progress(u)
        sh = pulse(u, 0.0, 0.16, 0.36)
        pitch = -12.0 * sh + 16.0 * fall_d
        roll = 84.0 * fall_d
        rise = -8.5 * fall_d + 1.0 * sh
        side_x = 4.5 * fall_d
        neck = 24.0 * fall_d
        lean = 32.0 * fall_d
        r_tilt = 24.0 * fall_d
        elev = -45.0 * fall_d
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        pitch = 16.0 * fall_d - 14.0 * pulse(u, 0.45, 0.68, 0.90)
        roll = 84.0 * fall_d
        rise = -8.5 * fall_d + 1.5 * pulse(u, 0.55, 0.75, 0.94)
        side_x = 4.5 * fall_d
        neck = 24.0 * fall_d - 12.0 * pulse(u, 0.55, 0.72, 0.92)
        lean = 32.0 * fall_d
        r_tilt = 24.0 * fall_d
        elev = -45.0 * fall_d
    elif cid == "recall":
        rear = window(u, 0.18, 0.40, 0.70, 0.90)
        pitch = -24.0 * rear
        rise = 2.0 * rear
        front_lift = 9.5 * rear
        neck = -10.0 * rear
        lean = -8.0 * rear
        ly -= 8.5 * rear
        elev = -72.0 * rear
        wind = rear
        if 0.16 <= u <= 0.94:
            fx_emit(out, "fx_shockwave", (0.0, -0.4, 0.0), (0, u * 240, 0),
                    1.05 * window(u, 0.16, 0.30, 0.78, 0.94))
            fx_emit(out, "fx_flash_main", (-4.0, -40.0, -6.0), (0, u * 360, 0), 1.15 * rear)
    elif cid == "taunt":
        rear = window(u, 0.12, 0.30, 0.62, 0.86)
        pitch = -30.0 * rear
        rise = 2.6 * rear
        front_lift = 11.5 * rear
        neck = -14.0 * rear
        jaw = 26.0 * rear
        lean = -6.0 * rear
        ly -= 7.2 * rear
        lz -= 4.2 * rear
        elev = 18.0 * rear
        wind = rear
    else:
        raise ValueError(f"Unknown skeleton_horse_rider clip: {cid}")

    # Apply equine chassis + 2-link hoof IK
    step_s = sin(tau * beat)
    pitch += pace * 4.0 * step_s
    roll += pace * 2.0 * step_s
    rise += pace * (1.4 * step_s - 0.35)
    orient = archery.rot(pitch, yaw, roll)
    trans = (side_x + 0.35 * pace * step_s, -rise + 0.45, travel)
    out["mount"] = [pitch, yaw, roll, *trans]
    out["m_neck"] = [neck - 7.5 * pace * step_s, 3.5 * f + head_yaw * 0.4 + 3.0 * wind, 2.5 * f]
    out["m_head"] = [-0.55 * neck + head_nod + 5.5 * pace * step_s + 5.0 * wind, head_yaw * 0.6 - 2.5 * g, -2.0 * f]
    tail_clear = max(0.0, -pitch - 4.0) * 2.4
    out["m_tail_base"] = [14.0 * pace + 14.0 * wind + 3.0 * g + tail_clear, 7.0 * f, 12.0 * f + 7.0 * pace * sin(phase + 0.6)]
    out["m_horse_jaw"] = [-6.0 * pace - 12.0 * wind - abs(jaw), 0.0, 0.0]

    for side, sign in (("left", 1), ("right", -1)):
        out["m_horse_ear_" + side] = [sign * 7.0 * g + 11.0 * wind, -sign * 10.0 * f, 0.0]
        for end in ("front", "hind"):
            front = end == "front"
            stem = f"m_{side}_{end}_"
            leg = bones[stem + "leg"]["offset"]
            knee = bones[stem + "knee"]["offset"]
            if gait_mode == "walk":
                ph_off = (0.25 if sign > 0 else 0.75) if front else (0.0 if sign > 0 else 0.50)
            elif gait_mode == "sprint":
                ph_off = (0.48 if sign > 0 else 0.62) if front else (0.0 if sign > 0 else 0.14)
            else:
                ph_off = (0.0 if sign > 0 else 0.50) if front else (0.50 if sign > 0 else 0.0)
            stride, clear = _shr_stride(beat + ph_off, gait_mode, front)
            extra_paw = (5.2 * paw_right) if (front and sign < 0) else 0.0
            extra_paw_z = (-4.5 * paw_right) if (front and sign < 0) else 0.0
            clear = clear * min(1.0, pace) + (front_lift if front else hind_tuck) + extra_paw
            stride = stride * min(1.0, pace) + (front_reach if front else 0.0) + extra_paw_z
            if fall_d > 0.0:
                out[stem + "leg"] = [(-42.0 if front else 36.0) * fall_d, 0.0, sign * 18.0 * fall_d]
                out[stem + "knee"] = [(68.0 if front else -58.0) * fall_d, 0.0, 0.0]
                out[stem + "hoof"] = [(-22.0 if front else 18.0) * fall_d, 0.0, 0.0]
                continue
            point = (leg[0], leg[1] - 12.0 * 1.26, leg[2])
            outer = archery.add(archery.apply(orient, point), trans)
            low = bones[stem + "hoof"]["offset"][1]
            ground = (12.0 - 1.85) * 1.26
            air = max(0.0, rise - 0.85) if not (front and pitch < -9.0) else 0.0
            high = hypot(knee[1], knee[2])
            depth = leg[2] + stride + travel * 0.65 * smooth(air / 2.0)
            dy, dz = ground - clear - air - outer[1], depth - outer[2]
            thigh, bend = equine_ik(dy, dz, (high, low), 1 if front else -1, atan2(knee[2], knee[1]))
            out[stem + "leg"] = [thigh - pitch, 0.0, 0.0]
            out[stem + "knee"] = [bend, 0.0, 0.0]
            out[stem + "hoof"] = [-thigh - bend + min(19.0, clear * 3.0), 0.0, 0.0]

    # Rider upper body & lance IK
    weight = 0.30 * min(1.0, pace) * (1.0 + f) + 0.35 * wind
    out["hips"] = [0.0, 0.0, 0.0, 0.0, -weight, 0.0]
    _ride_legs(out, False, weight)
    lean_final = lean - 0.55 * pitch
    tilt_final = r_tilt - 0.65 * roll
    out["chest"] = [lean_final, r_yaw, tilt_final]
    out["head"] = [-0.62 * lean_final - 0.34 * pitch + 5.0, -0.78 * r_yaw, -0.60 * tilt_final]
    if "rider_mantle" in bones:
        out["rider_mantle"] = [26.0 + 18.0 * pace + 10.0 * wind + 5.0 * g, -r_yaw * 0.2, -tilt_final * 0.3]

    frame = archery.rot(lean_final, r_yaw, tilt_final)
    axis = archery.rot(elev, aim, 0.0)
    for side, sign in (("right", -1), ("left", 1)):
        names = tuple(side + "_" + node for node in ("arm", "forearm", "hand"))
        shoulder = archery.apply(frame, bones[names[0]]["offset"])
        grip = (lx, ly - 8.0, lz) if sign < 0 else (3.4, -3.0 + weight, -7.3 + 0.8 * wind)
        delta = archery.sub(grip, shoulder)
        span = tuple(bones[name]["offset"][1] for name in names[1:])
        archery.chain(out, names, span, delta, (sign, 1.0, 0.28), axis if sign < 0 else None)
        out[names[0]] = archery.angles(archery.compose(archery.inv(frame), archery.rot(*out[names[0]])))

    if cid == "w":
        out["weapon"] = [0.0, 0.0, 0.0, 0.0, 0.0, weapon_z, weapon_scale, weapon_scale, weapon_scale]
    return out


def _shr_sampler(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    idle0 = _shr_pose_core(bones, "idle", 0.0, SHR_STATES[0][3], 0.0)
    pose = _shr_pose_core(bones, cid, sec, dur, u)
    if cid in SHR_LOOPS:
        return pose
    if cid == "death":
        if u < 0.08:
            return blend_poses(idle0, pose, ramp(u, 0.0, 0.08))
        return pose
    if cid == "respawn":
        if u > 0.90:
            return blend_poses(pose, idle0, ramp(u, 0.90, 1.0))
        return pose
    w = min(ramp(u, 0.0, 0.07), 1.0 - ramp(u, 0.92, 1.0))
    return blend_poses(idle0, pose, w)


# ===========================================================================
# Module interface for pipeline.py
# ===========================================================================
def viewing_order(rig_id: str) -> list[str]:
    if rig_id == "spider_jockey":
        return [
            "idle", "ready", "inspect",
            "walk", "move", "sprint", "climb_wall",
            "attack", "attack2", "crit", "passive_hunt",
            "q", "q_return", "w", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    return [
        "idle", "ready", "inspect",
        "walk", "move", "sprint", "turn_l", "turn_r",
        "attack", "attack2", "crit", "passive_momentum",
        "q", "w", "e", "r", "r_charge", "r_cancel",
        "hurt", "stun", "death", "respawn", "recall", "taunt",
    ]


def chains(rig_id: str) -> list[list[str]]:
    if rig_id == "spider_jockey":
        return [["death", "respawn"], ["q", "q_return"]]
    return [["death", "respawn"], ["r_charge", "r"], ["r_charge", "r_cancel"]]


def build_rig(rig_id: str) -> dict:
    if rig_id == "spider_jockey":
        return build_studio_payload(
            rig_id, SJ_STATES, SJ_LOOPS, _sj_sampler,
            equip_fn=_sj_equip, skill_map=SJ_SKILLS,
            ignore_bones=("arrow",),
        )
    if rig_id == "skeleton_horse_rider":
        return build_studio_payload(
            rig_id, SHR_STATES, SHR_LOOPS, _shr_sampler,
            equip_fn=_shr_equip, skill_map=SHR_SKILLS,
            ignore_bones=("weapon",),
        )
    raise ValueError(rig_id)
