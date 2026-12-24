"""Wave 3 (Winged & Dual-Form Ender Dragon): 3 heroes, 4 complete rigs.

- 35 ender_dragon (Skyborne form, 23 clips)
- 35 ender_dragon_grounded (Perched/Grounded form, 23 clips)
- 36 bee (Queen Bee Guardian, 22 clips)
- 37 phantom (Nocturnal Manta Predator, 22 clips)
"""
from __future__ import annotations

from math import acos, atan2, cos, degrees, hypot, pi, radians, sin, tau
from pathlib import Path
import sys

BATCH2_DIR = Path(__file__).resolve().parent
MOTION_LAB_DIR = BATCH2_DIR.parent
for p in (str(BATCH2_DIR), str(MOTION_LAB_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

from motions.flight import _SIDES, _pivot
from weapons import _block, _bone, _taper

from common import (
    HIDE,
    add_beam,
    add_burst,
    add_crystal,
    add_flash,
    add_minion_cube,
    add_orb,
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
# 35 ENDER DRAGON — DUAL FORM (Skyborne 23 clips + Perched 23 clips = 46 clips)
# ===========================================================================
DR_SKY_STATES = [
    ("idle", "待机与翱翔", "高空盘旋 · 翼幕舒张", 3.6, "巨翼深沉扇动产生升力起伏，六节龙尾优雅平衡气流。", -1, "0.9 下扑升力|2.4 翼尖回展"),
    ("move", "飞行与转向", "振翼翔飞", 1.10, "前倾加速的强劲翔飞循环，翼尖延迟追随翼肘划出弧线。", -1, "0.0 下扑加速|0.55 收翼回升"),
    ("attack", "龙息与普攻", "普攻 · 溅射龙火弹", 0.96, "翱翔态张颌鼓胸远程喷射终界龙火弹，命中溅射周围敌人。", 0.40, "0.16 吸气收颈|0.40 喷吐火弹|0.72 稳翼"),
    ("q", "空战技能", "天穹龙息火球 · 紫酸火海", 1.25, "深吸聚能使心核炽亮，轰出 9.5 格龙息火球并在地面铺开紫酸火海。", 0.50, "0.22 胸腔鼓胀|0.50 轰出龙息火球|0.92 紫酸蔓延"),
    ("w", "空战技能", "掠空遮天振翼", 1.15, "免控侧倾巨翼高速掠过敌阵，翼风斩击全员烙印裂晶。", 0.44, "0.16 侧倾蓄翼|0.44 遮天掠斩|0.86 回平"),
    ("e", "双态切换", "天陨扑杀 · 切栖落态", 1.25, "双翼后折制动、四足前伸亮爪俯冲砸地，击飞裂晶目标并切换栖落相。", 0.52, "0.20 折翼俯冲|0.52 天陨砸地|0.94 震波展开"),
    ("r", "空战技能", "终末裂界 · 掠空焚城", 1.95, "高昂龙颈大张巨口，自右向左拖拽喷吐 13 格终末裂界紫焰火墙。", 0.72, "0.28 深吸蓄晶|0.72 裂界吐息起燃|1.38 拖拽焚城|1.78 收焰"),
    ("ready", "待机与翱翔", "临战悬停 · 晶核脉动", 2.4, "悬空急促振翼压低龙头，紫晶心核剧烈跳动锁敌。", -1, "0.6 鼓翼|1.8 吐息"),
    ("inspect", "待机与翱翔", "环顾终界 · 龙颈盘望", 2.9, "修长双节龙颈优雅左右巡视空域，低吟震翼。", 1.30, "0.65 左望|1.55 右望|2.40 回正"),
    ("glide_slow", "飞行与转向", "滑翔巡航", 1.65, "减速或巡航时大展巨翼借上升气流轻柔滑翔，仅翼尖微调。", -1, "0.0 展翼滑翔|0.82 轻托回升"),
    ("sprint_dive", "飞行与转向", "高速俯冲掠空", 0.76, "高速追击时半折双翼、收紧四足低头疾驰破空。", -1, "0.0 破空加速|0.38 疾翼"),
    ("bank_l", "飞行与转向", "左倾盘旋", 1.10, "向左侧大角度压翼盘旋，长尾向右外摆平衡滚转。", -1, "0.0 左翼压低|0.55 切弯"),
    ("bank_r", "飞行与转向", "右倾盘旋", 1.10, "向右侧大角度压翼盘旋，龙首领先锁向内圈。", -1, "0.0 右翼压低|0.55 切弯"),
    ("attack2", "龙息与普攻", "普攻 · 侧掠连吐", 0.96, "侧翼倾斜连发龙火弹，走 A 空中压制节奏流畅。", 0.40, "0.16 侧倾|0.40 吐弹|0.72 回平"),
    ("crit_plasma", "龙息与普攻", "暴击 · 裂晶重火球", 1.12, "延长吸气凝聚高密终界龙火，重弹喷出并伴随强后坐。", 0.48, "0.20 聚晶|0.48 重火球爆射|0.84 稳翼"),
    ("passive_crystal", "龙息与普攻", "终界末影水晶 · 凝聚", 1.35, "形态切换凝聚末影水晶升空，龙心与水晶共鸣回血增伤。", 0.54, "0.22 振翼召晶|0.54 水晶连线共鸣|1.05 稳翔"),
    ("r_sweep_hold", "空战技能", "终末裂界 · 持续扫射", 1.30, "持续喷吐终末龙息的左右扫射循环片段。", -1, "0.0 右界起扫|0.65 左界折返"),
    ("hurt", "反应与个性", "受击 · 空中震翼", 0.70, "空中受击仰首振翼卸力，迅速压回飞行高度。", 0.16, "0.16 受震|0.42 稳翼"),
    ("stun", "反应与个性", "眩晕 · 失衡盘晃", 1.90, "受控时翼拍紊乱左右失衡晃动，龙头低垂。", 0.30, "0.26 失衡|1.38 回稳"),
    ("death", "反应与个性", "阵亡 · 失翼坠陨", 2.25, "巨翼无力折垂、龙躯螺旋坠落轰然伏倒在地。", 1.38, "0.48 失速下坠|1.38 坠地翻折|2.00 静止"),
    ("respawn", "反应与个性", "复生 · 晶核重燃腾空", 2.15, "接续阵亡末帧，紫晶心核重燃强力扇翼直冲云霄。", 1.15, "0.48 心核重燃|1.15 强振腾空|1.88 悬稳"),
    ("recall", "反应与个性", "回城 · 终界龙吟", 3.30, "高悬盘旋展开双末影水晶共鸣，仰首长吟归返终界。", 1.65, "0.65 盘旋召晶|1.65 共鸣龙吟|2.75 回稳"),
    ("taunt", "反应与个性", "挑衅 · 遮天龙威", 2.50, "极限撑展遮天巨翼俯视敌阵，张开紫焰巨口震天咆哮。", 1.15, "0.52 极限展翼|1.15 震天咆哮|2.05 收威"),
]
DR_SKY_LOOPS = {"idle", "ready", "glide_slow", "move", "sprint_dive", "bank_l", "bank_r", "r_sweep_hold"}
DR_SKY_SKILLS = {"r_sweep_hold": "r", "passive_crystal": "crystal"}

DR_GND_STATES = [
    ("idle", "待机与栖落", "栖落龙皇 · 盘踞呼吸", 3.6, "四足黑曜龙爪牢牢抓地，收拢巨翼随深沉吐纳起伏。", -1, "0.9 吸气鼓胸|2.4 呼气沉肩"),
    ("move", "陆战步态", "四足潜行", 1.12, "四足独立落爪的猛兽潜行步态，每步重心稳步前移。", -1, "0.0 右后左前|0.56 左后右前"),
    ("attack", "近战与普攻", "普攻 · 黑曜龙爪撕咬", 0.92, "栖落态甩动修长龙颈凶猛前探撕咬，附带最大生命回血。", 0.38, "0.16 蓄颈|0.38 凶猛撕咬|0.68 回撤"),
    ("q", "陆战技能", "黑曜裂晶狂噬 · 碎晶处决", 1.15, "巨颌大张横扫撕咬扇形，咬碎目标裂晶核心追加真伤回血。", 0.46, "0.18 巨颌张开|0.46 碎晶狂噬|0.86 甩头吞咽"),
    ("w", "陆战技能", "震巢黑曜翼岚", 1.25, "巨翼骤然撑展轰然拍裂大地，将裂晶敌人重重击飞。", 0.50, "0.22 展翼蓄势|0.50 巨翼拍地|0.94 翼岚收拢"),
    ("e", "双态切换", "振翼升天 · 切翱翔态", 1.25, "四足深蹲蹬地、巨翼全力下拍震退近敌，腾空切换翱翔相。", 0.50, "0.18 深蹲蓄力|0.50 震地腾飞|0.96 悬稳"),
    ("r", "陆战技能", "归巢龙皇咆哮 · 双晶祭坛", 1.85, "化身终界基岩祭坛 BOSS：免控怒吼掀飞敌军，左右同步升起双末影水晶！", 0.68, "0.26 沉躯蓄能|0.68 龙皇咆哮升双晶|1.42 祭坛威压"),
    ("ready", "待机与栖落", "伏颈低吼 · 随时扑噬", 2.4, "压低前胸半展双翼，双颌微张露出终界紫光。", -1, "0.6 伏颈|1.8 低吼"),
    ("inspect", "待机与栖落", "展翼抖鳞", 2.8, "在地面舒展巨翼抖落末地尘埃，甩动长尾巡视领地。", 1.25, "0.60 展翼|1.25 抖鳞回望|2.30 收翼"),
    ("walk", "陆战步态", "重爪缓步", 1.55, "减速时四爪沉重缓步踱行，尾尖轻扫地面。", -1, "0.0 左爪缓落|0.78 右爪缓落"),
    ("sprint_prowl", "陆战步态", "龙皇疾扑步", 0.80, "陆战高速逼近步态，颈部前探、双翼紧贴脊背冲锋。", -1, "0.0 猛蹬|0.40 前爪抓地"),
    ("turn_l", "陆战步态", "左转摆尾", 1.12, "四足踏步左转，巨尾向右外甩保持重心。", -1, "0.0 左转|0.56 摆尾"),
    ("turn_r", "陆战步态", "右转摆尾", 1.12, "四足踏步右转，龙首领先锁向右侧目标。", -1, "0.0 右转|0.56 摆尾"),
    ("attack2", "近战与普攻", "普攻 · 巨尾横扫", 0.96, "拧转龙躯以六节重尾横扫击打，与龙颌撕咬交替衔接。", 0.40, "0.16 拧腰|0.40 巨尾横扫|0.72 归位"),
    ("crit_rend", "近战与普攻", "暴击 · 碎晶重噬", 1.08, "双翼助推前扑重噬，终界紫芒迸发撕裂护甲。", 0.46, "0.18 翼助蓄势|0.46 暴击重噬|0.82 回撤"),
    ("passive_followup", "近战与普攻", "源晶龙鳞 · 切形余震", 1.10, "切换形态后首击伴随源晶爆发，留下裂晶并回复法力。", 0.44, "0.18 源晶聚鳞|0.44 余震重击|0.82 稳爪"),
    ("r_altar_loop", "陆战技能", "双晶祭坛 · 龙皇威压", 1.60, "双末影水晶环绕连线回血增伤时的祭坛霸主循环姿。", -1, "0.0 双晶共振|0.80 龙息吐纳"),
    ("hurt", "反应与个性", "受击 · 硬甲抗震", 0.68, "栖落高双抗硬吃伤害，沉颈微缩翼即刻反瞪。", 0.16, "0.16 受击|0.42 回稳"),
    ("stun", "反应与个性", "眩晕 · 伏地晃首", 1.90, "受控伏低前爪，修长龙颈与巨翼摇晃失衡。", 0.30, "0.26 失衡|1.38 回稳"),
    ("death", "反应与个性", "阵亡 · 龙皇崩陨", 2.20, "四足失力轰然跪伏，巨翼摊落地面、龙首重垂。", 1.35, "0.46 跪伏|1.35 轰然倒地|1.96 静止"),
    ("respawn", "反应与个性", "复生 · 双晶注能再起", 2.10, "接续阵亡末帧，末影紫光注满心核撑爪昂首再起。", 1.12, "0.46 注能|1.12 昂首起身|1.84 稳立"),
    ("recall", "反应与个性", "回城 · 祭坛盘踞", 3.25, "盘踞基岩法阵召起双晶旋转共鸣，归返终界高塔。", 1.65, "0.65 召阵|1.65 双晶共鸣|2.75 回正"),
    ("taunt", "反应与个性", "挑衅 · 踏地龙皇哮", 2.45, "重踏前爪撑开巨翼仰首发出贯穿终界的龙皇怒哮。", 1.10, "0.48 踏地展翼|1.10 龙皇怒哮|2.00 收翼"),
]
DR_GND_LOOPS = {"idle", "ready", "walk", "move", "sprint_prowl", "turn_l", "turn_r", "r_altar_loop"}
DR_GND_SKILLS = {"r_altar_loop": "r", "passive_followup": "crystal_followup"}


def _dr_equip(bones: dict, ground: bool) -> None:
    parent = "root"
    add_flash(bones, "fx_flash_void", "#ffd6ff", "#b83ef5cc", radius=4.8, parent=parent)
    add_burst(bones, "fx_burst", "#ffddff", "#a92ce8cc", radius=6.8, parent=parent)
    # The projectile follows the new mouth socket and no longer blocks
    # the face with a solid prop during the first frames of release.
    orb = _bone(bones,"fx_fireball",parent)
    for sign in (-1,1):
        _taper(orb,"#fff1ff",(0,0,0),(0,0,sign*2.35),3.1,.24)
        _taper(orb,"#d96aff99",(0,0,0),(0,0,sign*3.35),4.2,.18)
    for i in range(10):
        a = tau*i/10.
        _taper(orb,"#ed90ffd8" if i%2 else "#aa49f6bb",
               (2.15*cos(a),2.15*sin(a),-1.8),
               (3.4*cos(a+.4),3.4*sin(a+.4),2.8+i%3),.85,.12)
    add_beam(bones, "fx_beam", "#ffd4ff", "#a42ef2b8", length=42.0, width=3.4, parent="head")
    for i in range(8):
        a=tau*i/8.
        _taper(bones["fx_beam"]["boxes"], "#e376ff91", (.8*cos(a),.8*sin(a),-.8),
               (3.3*cos(a+.56),3.3*sin(a+.56),-40.),.2,.92)
    add_ring(bones, "fx_acid_pool", "#c445ffaa", "#661ca8cc", radius=18.0, segs=10, thick=1.8, height=0.6, parent="root")
    add_slash(bones, "fx_wing_arc", "#f2b8ff", "#9b30e0cc", span=24.0, parent=parent)
    add_crystal(bones, "fx_crystal_l", scale=1.35, parent="root")
    add_crystal(bones, "fx_crystal_r", scale=1.35, parent="root")


def _dr_pose(bones: dict, cid: str, sec: float, dur: float, u: float, ground: bool) -> dict:
    p: dict = {}
    init_fx(bones, p)
    loops = DR_GND_LOOPS if ground else DR_SKY_LOOPS
    is_loop = cid in loops
    f = tau * u if is_loop else 0.0
    beat = (2.0 if cid == "idle" else 1.0) * f
    breath = reach = open_jaw = rake = jump = 0.0
    bank = yaw = surge = side = 0.0
    stroke = fold = spring = flare = fall_d = 0.0
    walk_amp = 0.0
    walk_u = u

    if ground:
        pitch, heave = 0.65 * sin(f), 1.28 + 0.29 * cos(f)
        if cid == "idle":
            pass
        elif cid == "ready":
            pitch, heave, flare, open_jaw = 3.2, 2.2, 0.25, 8.0
        elif cid == "inspect":
            m = window(u, 0.14, 0.34, 0.68, 0.88)
            flare, stroke, rake = 0.72 * m, 18.0 * m * sin(tau * 2.0 * u), 22.0 * sin(tau * u) * m
        elif cid in ("walk", "move", "sprint_prowl", "turn_l", "turn_r"):
            walk_amp = 0.65 if cid == "walk" else 1.28 if cid == "sprint_prowl" else 1.0
            pitch = (1.5 if cid != "sprint_prowl" else 3.5) * sin(2.0 * f)
            heave = 1.65 + 0.36 * cos(2.0 * f)
            yaw = (10.0 if cid == "turn_l" else -10.0 if cid == "turn_r" else 1.2 * sin(f))
            rake = (16.0 if cid == "turn_l" else -16.0 if cid == "turn_r" else 0.0)
        elif cid in ("attack", "q", "crit_rend", "passive_followup"):
            big = cid in ("q", "crit_rend", "passive_followup")
            pre, hit, thr = pulse(u, 0, 0.24, 0.40), pulse(u, 0.25, 0.42, 0.68), pulse(u, 0.42, 0.62, 0.94)
            reach = (-13.0 if big else -8.0) * pre + (22.0 if big else 15.0) * hit + 8.0 * thr
            open_jaw = (30.0 if big else 18.0) * pre + 9.0 * window(u, 0.16, 0.29, 0.36, 0.44) - 3.0 * hit
            pitch += -2.5 * pre + 4.5 * hit
            heave += 1.2 * hit
            rake = (26.0 if big else 10.0) * (pre - thr)
            surge += 1.8 * pre - 3.6 * hit
            flare = (0.45 if big else 0.22) * hit
            if 0.34 <= u <= 0.72:
                fx_emit(p, "fx_wing_arc", (0, -14.0, -32.0), (12, 0, 18), (1.0 if big else 0.7) * pulse(u, 0.34, 0.44, 0.72))
                if big:
                    fx_emit(p, "fx_burst", (0, -14.0, -34.0), (0, u * 220, 0), 1.15 * pulse(u, 0.36, 0.46, 0.68))
        elif cid == "attack2":
            pre, hit, thr = pulse(u, 0, 0.24, 0.40), pulse(u, 0.25, 0.42, 0.70), pulse(u, 0.44, 0.66, 0.94)
            yaw = -24.0 * pre + 34.0 * hit - 10.0 * thr
            rake = 24.0 * pre - 32.0 * hit
            flare = 0.4 * hit
            if 0.34 <= u <= 0.70:
                fx_emit(p, "fx_wing_arc", (0, -10.0, 26.0), (0, 180 + 45 * hit, 0), 1.05 * pulse(u, 0.34, 0.44, 0.70))
        elif cid == "w":
            pre, hit, thr = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.44, 0.72), pulse(u, 0.46, 0.66, 0.94)
            pitch += -3.0 * pre + 3.8 * hit
            heave += 0.5 * pre + 2.6 * hit
            reach = -10.0 * pre + 18.0 * hit
            open_jaw = 16.0 * hit
            stroke = -20.0 * pre + 62.0 * hit + 24.0 * thr
            flare = 0.7 * pre + 1.08 * hit + 0.4 * thr
            if 0.36 <= u <= 0.84:
                fx_emit(p, "fx_acid_pool", (0, -0.5, 0), (0, u * 160, 0), 1.15 * window(u, 0.36, 0.48, 0.70, 0.84))
                fx_emit(p, "fx_burst", (0, -6.0, -8.0), (0, u * 220, 0), 1.3 * pulse(u, 0.36, 0.48, 0.70))
        elif cid == "e":
            pre, hit, thr = pulse(u, 0, 0.22, 0.36), pulse(u, 0.24, 0.44, 0.72), pulse(u, 0.48, 0.68, 0.96)
            jump = window(u, 0.26, 0.48, 0.68, 0.96)
            pitch += 3.5 * pre - 10.0 * jump
            heave += 2.6 * pre
            reach = 8.0 * pre - 10.0 * hit
            stroke = -18.0 * pre + 52.0 * hit - 10.0 * thr
            open_jaw = 18.0 * hit
            flare = window(u, 0.08, 0.28, 0.64, 0.94)
            if 0.32 <= u <= 0.78:
                fx_emit(p, "fx_acid_pool", (0, -0.5, 0), (0, u * 180, 0), 1.0 * pulse(u, 0.32, 0.48, 0.78))
        elif cid == "r":
            pre, hit, thr = pulse(u, 0, 0.22, 0.36), pulse(u, 0.24, 0.44, 0.74), pulse(u, 0.46, 0.68, 0.94)
            breath = window(u, 0.04, 0.26, 0.64, 0.92)
            open_jaw = 32.0 * window(u, 0.24, 0.40, 0.72, 0.94) + 2.5 * thr * sin(5.0 * tau * u)
            reach = 14.0 * pre - 26.0 * hit - 22.0 * thr
            pitch += 2.8 * pre - 2.5 * hit
            heave += 1.2 * pre - 0.3 * thr
            flare = 0.82 * breath
            stroke = 22.0 * hit + 14.0 * thr
            if 0.26 <= u <= 0.96:
                ck = window(u, 0.26, 0.40, 0.82, 0.96)
                fx_emit(p, "fx_crystal_l", (22.0, -2.0 * sin(tau * 2.0 * u), -2.0), (0, u * 260, 0), ck)
                fx_emit(p, "fx_crystal_r", (-22.0, -2.0 * cos(tau * 2.0 * u), -2.0), (0, -u * 260, 0), ck)
                fx_emit(p, "fx_acid_pool", (0, -0.5, 0), (0, u * 120, 0), 1.25 * ck)
        elif cid == "r_altar_loop":
            breath = 0.85 + 0.15 * sin(f)
            flare = 0.75 + 0.1 * sin(f)
            open_jaw = 12.0 + 4.0 * sin(2.0 * f)
            fx_emit(p, "fx_crystal_l", (22.0, -1.8 * sin(f), -2.0), (0, u * 360, 0), 1.0)
            fx_emit(p, "fx_crystal_r", (-22.0, -1.8 * cos(f), -2.0), (0, -u * 360, 0), 1.0)
            fx_emit(p, "fx_acid_pool", (0, -0.5, 0), (0, u * 360, 0), 1.1)
        elif cid == "hurt":
            snap = pulse(u, 0, 0.22, 0.58)
            pitch, reach, open_jaw, flare = -5.0 * snap, -14.0 * snap, 14.0 * snap, 0.35 * snap
        elif cid == "stun":
            env = envelope_seam(u, 0.14)
            sw = sin(tau * 2.5 * u) * env
            heave += 2.2 * env
            rake = 26.0 * sw
            bank = 8.0 * sw
            open_jaw = 14.0 * env
        elif cid == "death":
            fall_d = death_progress(u)
            heave += 6.5 * fall_d
            pitch += 8.0 * fall_d
            reach = 26.0 * fall_d
            open_jaw = 22.0 * fall_d
            flare = 0.55 * fall_d
            stroke = 24.0 * fall_d
        elif cid == "respawn":
            fall_d = respawn_progress(u)
            heave += 6.5 * fall_d
            pitch += 8.0 * fall_d
            reach = 26.0 * fall_d
            open_jaw = 22.0 * fall_d
            flare = 0.55 * fall_d
            stroke = 24.0 * fall_d
        elif cid == "recall":
            rv = window(u, 0.16, 0.36, 0.70, 0.90)
            breath, flare, open_jaw, reach = rv, 0.72 * rv, 24.0 * rv, -18.0 * rv
            if 0.18 <= u <= 0.92:
                ck = window(u, 0.18, 0.32, 0.78, 0.92)
                fx_emit(p, "fx_crystal_l", (20.0, -2.0 * sin(tau * 2.0 * u), 0), (0, u * 320, 0), ck)
                fx_emit(p, "fx_crystal_r", (-20.0, -2.0 * cos(tau * 2.0 * u), 0), (0, -u * 320, 0), ck)
        elif cid == "taunt":
            rv = window(u, 0.14, 0.32, 0.66, 0.88)
            flare, stroke, reach, open_jaw = 0.95 * rv, 28.0 * rv, -24.0 * rv, 34.0 * rv
        else:
            raise ValueError(f"ender_dragon_grounded/{cid}")
    else:
        # Skyborne aerodynamics
        pitch = 2.5 * sin(beat - 0.62)
        heave = 2.1 * sin(beat - 1.14)
        bank, yaw = 3.0 * sin(f), 1.8 * cos(f)
        side = 1.2 * sin(f - 0.72)
        stroke = 22.0 * sin(beat)
        fold = 6.0 + 4.0 * cos(beat)
        spring = 10.0 * (sin(beat - 0.91) - sin(beat))

        if cid == "idle":
            pass
        elif cid == "ready":
            pitch, stroke, breath = 4.0 + 3.0 * sin(2.0 * f), 26.0 * sin(2.0 * f), 0.35 + 0.15 * sin(2.0 * f)
        elif cid == "inspect":
            m = window(u, 0.12, 0.30, 0.68, 0.88)
            rake = 32.0 * sin(tau * u) * m
            bank = 8.0 * sin(tau * u) * m
        elif cid == "glide_slow":
            pitch, heave, stroke, fold, spring = 1.5, 1.2 * sin(f), 6.0 * sin(f), 2.0, 3.0 * cos(f)
        elif cid == "move":
            pitch += 5.0
            stroke = 18.0 * sin(beat)
            fold = 10.0 + 4.0 * cos(beat)
        elif cid == "sprint_dive":
            pitch += 14.0
            stroke = 14.0 * sin(2.0 * f)
            fold = 22.0 + 4.0 * cos(2.0 * f)
            surge = -4.0
        elif cid in ("bank_l", "bank_r"):
            s = 1.0 if cid == "bank_l" else -1.0
            bank = s * 28.0 + 3.0 * sin(f)
            yaw = s * 14.0
            rake = s * 18.0
            stroke = 15.0 * sin(f)
        elif cid in ("attack", "attack2", "crit_plasma"):
            big = cid == "crit_plasma"
            pre, hit, thr = pulse(u, 0, 0.24, 0.40), pulse(u, 0.25, 0.42, 0.68), pulse(u, 0.44, 0.66, 0.94)
            pitch += (-5.0 * pre + 8.0 * hit - 3.0 * thr) * (1.3 if big else 1.0)
            reach = (-14.0 * pre + 20.0 * hit + 4.0 * thr) * (1.25 if big else 1.0)
            open_jaw = (14.0 * pre + 24.0 * hit + 8.0 * thr) * (1.25 if big else 1.0)
            bank += (14.0 if cid == "attack2" else 0.0) * (pre + hit)
            surge += 3.0 * pre - 5.5 * hit
            breath = 0.8 * pre if big else 0.3 * pre
            if 0.36 <= u <= 0.80:
                ft = (u - 0.36) / 0.44
                fx_emit(p, "fx_fireball", (0, -2.0 + 6.0 * ft, -36.0 - 26.0 * ft), (ft * 260, ft * 180, 0),
                        (1.15 if big else 0.78) * window(u, 0.36, 0.42, 0.72, 0.80))
                fx_emit(p, "fx_flash_void", (0, -2.0, -34.0), (0, u * 260, 0), 1.0 * pulse(u, 0.36, 0.44, 0.58))
        elif cid == "passive_crystal":
            cv = window(u, 0.16, 0.36, 0.72, 0.92)
            breath = cv
            stroke += -14.0 * cv
            open_jaw = 16.0 * cv
            if 0.16 <= u <= 0.94:
                fx_emit(p, "fx_crystal_l", (18.0, -8.0 - 2.0 * sin(tau * 2.0 * u), -4.0), (0, u * 300, 0), cv)
        elif cid == "q":
            pre, hit, thr = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.42, 0.68), pulse(u, 0.44, 0.66, 0.94)
            breath = window(u, 0.02, 0.26, 0.50, 0.72)
            reach = -22.0 * pre + 22.0 * hit - 6.0 * thr
            open_jaw = 12.0 * pre + 32.0 * hit + 14.0 * thr
            pitch += -7.0 * pre + 8.0 * hit
            surge += 3.5 * pre - 6.0 * hit + 4.0 * thr
            if 0.36 <= u <= 0.72:
                ft = (u - 0.36) / 0.36
                fx_emit(p, "fx_fireball", (0, -2.0 + 18.0 * ft, -34.0 - 22.0 * ft), (ft * 320, ft * 220, 0), 1.15 * window(u, 0.36, 0.42, 0.66, 0.72))
            if 0.56 <= u <= 0.94:
                ak = window(u, 0.56, 0.66, 0.84, 0.94)
                fx_emit(p, "fx_acid_pool", (0, -0.5, -28.0), (0, u * 160, 0), 1.15 * ak)
        elif cid == "w":
            pre, hit, thr = pulse(u, 0, 0.22, 0.38), pulse(u, 0.24, 0.42, 0.70), pulse(u, 0.46, 0.68, 0.94)
            bank += 14.0 * pre - 24.0 * hit + 10.0 * thr
            pitch += -5.0 * pre + 7.0 * hit
            surge += 3.0 * pre - 13.0 * hit - 9.0 * thr
            fold += 14.0 * pre - 4.0 * hit
            stroke += -22.0 * pre - 10.0 * hit + 8.0 * thr
            rake = 12.0 * pre - 10.0 * hit
            if 0.30 <= u <= 0.78:
                fx_emit(p, "fx_wing_arc", (0, 2.0, -24.0), (0, 0, -18 * hit), 1.35 * pulse(u, 0.30, 0.44, 0.78))
        elif cid == "e":
            pre, hit, thr = pulse(u, 0, 0.22, 0.38), pulse(u, 0.24, 0.42, 0.70), pulse(u, 0.46, 0.68, 0.94)
            jump = window(u, 0.22, 0.42, 0.60, 0.88)
            pitch += 18.0 * pre + 8.0 * hit - 9.0 * thr
            heave += -6.5 * pre + 5.5 * hit + 3.0 * thr
            stroke += -10.0 * pre - 28.0 * hit + 22.0 * thr
            surge -= 9.0 * hit + 4.0 * thr
            fold += 16.0 * pre
            open_jaw = 18.0 * hit
            if 0.42 <= u <= 0.84:
                fx_emit(p, "fx_acid_pool", (0, -0.5, -10.0), (0, u * 160, 0), 1.15 * pulse(u, 0.42, 0.54, 0.84))
        elif cid == "r":
            pre, hit, thr = pulse(u, 0, 0.22, 0.36), pulse(u, 0.24, 0.44, 0.72), pulse(u, 0.46, 0.72, 0.96)
            breath = window(u, 0.04, 0.26, 0.74, 0.94)
            beam_on = window(u, 0.28, 0.38, 0.76, 0.90)
            open_jaw = 32.0 * window(u, 0.22, 0.38, 0.76, 0.94)
            reach = -15.0 * pre + 22.0 * hit + 18.0 * thr
            rake = 26.0 * pre + 14.0 * hit - 28.0 * thr
            bank += -14.0 * pre + 16.0 * thr
            pitch += -6.0 * pre + 8.0 * hit + 5.0 * thr
            surge += 4.0 * pre - 6.0 * hit - 9.0 * thr
            if beam_on > 0.02:
                fx_emit(p, "fx_beam", (0, 2.0, -10.0), (14.0, 0.0, 0.0), beam_on, (1.1, 1.1, 1.25))
                fx_emit(p, "fx_acid_pool", (0, -0.5, -24.0), (0, u * 180, 0), 1.3 * beam_on)
        elif cid == "r_sweep_hold":
            breath = 0.9
            open_jaw = 30.0
            rake = 28.0 * sin(f)
            bank = -12.0 * sin(f)
            pitch = 8.0
            fx_emit(p, "fx_beam", (0, 2.0, -10.0), (14.0, 0.0, 0.0), 1.0, (1.1, 1.1, 1.25))
        elif cid == "hurt":
            snap = pulse(u, 0, 0.22, 0.58)
            pitch += -12.0 * snap
            heave -= 3.5 * snap
            stroke -= 18.0 * snap
            open_jaw = 18.0 * snap
        elif cid == "stun":
            env = envelope_seam(u, 0.14)
            sw = sin(tau * 2.5 * u) * env
            bank += 18.0 * sw
            pitch += 8.0 * env
            stroke = 12.0 * sw
            rake = 22.0 * sw
        elif cid == "death":
            fall_d = death_progress(u)
            pitch += 24.0 * fall_d
            bank += 55.0 * fall_d
            heave += 18.0 * fall_d
            stroke = -28.0 * fall_d
            fold = 32.0 * fall_d
            open_jaw = 24.0 * fall_d
        elif cid == "respawn":
            fall_d = respawn_progress(u)
            pitch += 24.0 * fall_d
            bank += 55.0 * fall_d
            heave += 18.0 * fall_d
            stroke = -28.0 * fall_d + 28.0 * pulse(u, 0.45, 0.70, 0.92)
            fold = 32.0 * fall_d
            open_jaw = 24.0 * fall_d
        elif cid == "recall":
            rv = window(u, 0.16, 0.36, 0.70, 0.90)
            heave -= 6.0 * rv
            yaw += 360.0 * smooth(clamp((u - 0.18) / 0.60))
            breath, open_jaw = rv, 22.0 * rv
            if 0.16 <= u <= 0.92:
                ck = window(u, 0.16, 0.30, 0.78, 0.92)
                fx_emit(p, "fx_crystal_l", (20.0, -10.0, 0), (0, u * 300, 0), ck)
                fx_emit(p, "fx_crystal_r", (-20.0, -10.0, 0), (0, -u * 300, 0), ck)
        elif cid == "taunt":
            rv = window(u, 0.14, 0.32, 0.66, 0.88)
            pitch -= 12.0 * rv
            stroke = -26.0 * rv
            open_jaw = 34.0 * rv
            breath = rv
        else:
            raise ValueError(f"ender_dragon/{cid}")

    from dragon_review.retarget import pose
    return pose(p,bones,cid,u,ground,f,beat,breath,reach,open_jaw,rake,jump,bank,yaw,
                surge,side,stroke,fold,spring,flare,fall_d,walk_amp,walk_u,pitch,heave,
                lambda at: _dr_pose(bones,cid,dur*at,dur,at,ground))


# ===========================================================================
# 36 BEE (蜜蜂) — 22 clips
# ===========================================================================
BEE_STATES = [
    ("idle", "待机与悬停", "八字振翅 · 花蜜悬停", 2.4, "前后两对翅呈 8 字错相高频悬停，触角与花粉篮轻摆。", -1, "0.6 悬停上升|1.8 轻落"),
    ("move", "飞行与转向", "花间疾飞", 0.90, "前倾躯干高频振翅前进，三对步足自然向后收流。", -1, "0.0 推力下扑|0.45 滑翔"),
    ("attack", "普攻与花蜜", "普攻 · 飞刺蜂针", 0.72, "腹部下蜷前扣，高速弹出尾针射出破空金刺。", 0.30, "0.12 蜷腹|0.30 射出蜂针|0.54 展腹"),
    ("q", "技能与花粉", "连环蜜刺", 0.92, "巴德星界束缚式悬停连射粘稠金蜜刺，命中后飞溅二段将双目标串刺眩晕。", 0.38, "0.16 蜷腹蓄刺|0.38 射出连环蜜刺|0.72 回正"),
    ("w", "技能与花粉", "酿蜜蜂巢", 1.15, "巴德圣坛式原地轻悬俯身，在前方温和筑起随时间酿熟的金色蜂巢蜜坛。", 0.48, "0.18 轻悬聚蜜|0.48 筑起酿蜜蜂巢|0.88 回升"),
    ("e", "技能与花粉", "花风传粉", 1.10, "轻盈掠飞贴近友方英雄身侧，展翅环抱套盾并洒落花风普攻增幅。", 0.45, "0.18 振翅前掠|0.45 展翅护盾传粉|0.86 回稳"),
    ("r", "技能与花粉", "狂乱花粉", 1.45, "烈娜塔恶意收购式面向前方极限张开四翅蓄风，猛扇推出狂乱致幻花粉蜂云。", 0.58, "0.24 张翅深蓄|0.58 扇出狂乱花粉波|1.06 振翅收势"),
    ("ready", "待机与悬停", "女王戒备", 2.0, "王冠微倾尾针半露，随时振翅护佑或反击。", -1, "0.5 蓄翅|1.5 悬稳"),
    ("inspect", "待机与悬停", "梳理触角 · 抖花粉", 2.4, "空中翻转轻晃花粉篮，前足理顺双触角。", 1.10, "0.50 理触角|1.10 抖花粉|1.95 回正"),
    ("glide_slow", "飞行与转向", "悠然缓飞", 1.35, "减速时轻缓起伏漂浮，花粉铃铛叮咚轻晃。", -1, "0.0 缓升|0.68 缓落"),
    ("sprint", "飞行与转向", "全速疾掠", 0.62, "大幅前倾贴空极速穿行，步足紧贴腹部减阻。", -1, "0.0 疾扑|0.31 突进"),
    ("bank_l", "飞行与转向", "左倾绕飞", 0.90, "向左侧倾身弧线绕飞，四翅外侧加大扑幅。", -1, "0.0 左倾|0.45 切弧"),
    ("bank_r", "飞行与转向", "右倾绕飞", 0.90, "向右侧倾身弧线绕飞，尾部顺势跟摆。", -1, "0.0 右倾|0.45 切弧"),
    ("attack2", "普攻与花蜜", "普攻 · 旋腹连刺", 0.72, "借小幅侧滚反向蜷腹连发，普攻节奏灵动轻快。", 0.30, "0.12 侧滚|0.30 连刺|0.54 回平"),
    ("crit", "普攻与花蜜", "暴击 · 金针穿透", 0.90, "高抬尾腹蓄满金蜜后全力射出穿透重针。", 0.38, "0.16 蓄针|0.38 暴击贯刺|0.70 卸力"),
    ("passive_nectar", "普攻与花蜜", "花蜜流芳 · 回蓝提速", 1.00, "花蜜治愈或伤敌时绽放金粉流光，环绕友军回蓝加速。", 0.42, "0.18 振粉|0.42 花蜜流芳|0.80 回稳"),
    ("hurt", "反应与个性", "受击 · 翻振稳翅", 0.60, "空中受击短暂翻滚，双翅急振迅速稳住悬停。", 0.14, "0.14 受震|0.38 稳翅"),
    ("stun", "反应与个性", "眩晕 · 歪斜打转", 1.75, "受控时王冠歪斜、翅膀凌乱抖动缓缓画圈。", 0.26, "0.24 晕转|1.28 回神"),
    ("death", "反应与个性", "阵亡 · 失翼坠落", 1.85, "四翅失力垂折，肥润蜂躯翻肚坠落地面。", 1.12, "0.36 失翼|1.12 翻肚落地|1.68 静止"),
    ("respawn", "反应与个性", "复生 · 振翅重升", 1.80, "接续阵亡末帧，猛然振开四翅翻身直飞回悬停位。", 1.00, "0.40 振翅|1.00 翻身升空|1.60 悬稳"),
    ("recall", "反应与个性", "回城 · 采蜜旋舞", 3.00, "跳起欢快的蜜蜂 8 字摇摆舞，花瓣金粉环绕归巢。", 1.50, "0.60 起舞|1.50 8字旋舞|2.50 悬稳"),
    ("taunt", "反应与个性", "挑衅 · 亮针抖冠", 2.20, "得意昂起王冠、反复伸缩倒钩尾针示威。", 1.00, "0.45 昂冠|1.00 亮针示威|1.82 收针"),
]
BEE_LOOPS = {"idle", "ready", "glide_slow", "move", "sprint", "bank_l", "bank_r"}
BEE_SKILLS = {"passive_nectar": "nectar"}


def _bee_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_gold", "#fff8c7", "#ffbb33cc", radius=2.6, parent="body")
    add_burst(bones, "fx_burst", "#fff5bf", "#f2a628cc", radius=4.2, parent="body")
    add_orb(bones, "fx_pollen", "#fff09c", "#f0a92bcc", radius=2.2, parent="body")
    add_ring(bones, "fx_flower", "#ffd966cc", "#76d66ecc", radius=11.0, segs=8, thick=1.2, height=0.6, parent="root")
    for i in range(3):
        add_minion_cube(bones, f"fx_worker_{i}", "#f2bc38", "#231c1a", size=3.4, parent="root")


def _bee_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p: dict = {}
    init_fx(bones, p)
    is_loop = cid in BEE_LOOPS
    beats = 6 if cid == "idle" else 4 if cid in ("move", "sprint", "bank_l", "bank_r", "ready") else 3
    f = tau * u if is_loop else 0.0
    stroke = beats * tau * u
    pitch = 2.0 * sin(f - 0.4)
    yaw, roll = 4.0 * sin(f), 3.0 * sin(f + 0.5)
    x, y, z = 0.42 * sin(f), -0.80 * cos(2.0 * f) + 0.18 * sin(stroke - 0.8), 0.24 * cos(f)
    curl = -8.0 + 5.0 * sin(2.0 * f - 0.8)
    spread = trail = needle = fan = wind = fall_d = 0.0
    face = -pitch * 0.68

    if cid == "idle":
        pass
    elif cid == "ready":
        pitch, needle, wind = 6.0, 0.35, 0.25
    elif cid == "inspect":
        m = window(u, 0.14, 0.30, 0.68, 0.86)
        roll += 16.0 * sin(tau * 2.0 * u) * m
        fan = 28.0 * m
    elif cid == "glide_slow":
        pitch, trail = 5.0, 12.0
    elif cid == "move":
        pitch += 12.0
        curl += 11.0
        trail = 28.0
    elif cid == "sprint":
        pitch += 24.0
        curl += 18.0
        trail = 42.0
        wind = 0.6
    elif cid in ("bank_l", "bank_r"):
        s = 1.0 if cid == "bank_l" else -1.0
        pitch += 12.0
        roll = s * 24.0
        yaw = s * 14.0
        trail = 26.0
    elif cid in ("attack", "attack2", "crit"):
        big = cid == "crit"
        pre, hit, thr = pulse(u, 0, 0.24, 0.40), pulse(u, 0.25, 0.42, 0.68), pulse(u, 0.44, 0.66, 0.94)
        pitch += (7.0 * pre - 24.0 * hit + 4.0 * thr) * (1.2 if big else 1.0)
        roll += (22.0 if cid == "attack2" else 0.0) * hit
        curl += (10.0 * pre - 66.0 * hit - 20.0 * thr) * (1.15 if big else 1.0)
        needle = hit * (1.35 if big else 1.0)
        y -= 1.4 * pre + 3.8 * hit
        z += 0.8 * pre - 1.8 * hit
        spread += 14.0 * hit
        face += 14.0 * hit
        if 0.36 <= u <= 0.72:
            ft = (u - 0.36) / 0.36
            fx_emit(p, "fx_pollen", (0, 16.0, -10.0 - 16.0 * ft), (0, ft * 360, 0),
                    (0.95 if big else 0.62) * window(u, 0.36, 0.42, 0.64, 0.72))
    elif cid == "passive_nectar":
        nv = window(u, 0.14, 0.34, 0.72, 0.92)
        fan, spread, y = 34.0 * nv, 16.0 * nv, y - 2.6 * nv
        if 0.18 <= u <= 0.88:
            fx_emit(p, "fx_flash_gold", (0, 14.0, 0), (0, u * 300, 0), 1.1 * nv)
    elif cid == "q":
        pre, hit, thr = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.42, 0.68), pulse(u, 0.44, 0.66, 0.94)
        wind = window(u, 0.06, 0.28, 0.60, 0.90)
        yaw += -32.0 * pre + 12.0 * hit + 32.0 * thr
        roll += -16.0 * pre + 14.0 * hit + 14.0 * thr
        pitch -= 10.0 * pre + 16.0 * hit
        curl -= 32.0 * pre + 56.0 * hit + 26.0 * thr
        needle = window(u, 0.26, 0.40, 0.54, 0.70)
        spread, fan, y = 19.0 * wind, 18.0 * hit, y - 3.8 * wind
        if 0.34 <= u <= 0.78:
            ft = (u - 0.34) / 0.44
            fx_emit(p, "fx_pollen", (sin(pi * ft) * 4.0, 15.0, -9.0 - 18.0 * ft), (0, ft * 360, 0), 0.95 * window(u, 0.34, 0.42, 0.70, 0.78))
    elif cid == "w":
        # 酿蜜蜂巢（巴德圣坛）：原地悬停放置渐熟金蜜巢，无突进位移
        pre, hit, thr = pulse(u, 0, 0.22, 0.38), pulse(u, 0.24, 0.46, 0.76), pulse(u, 0.50, 0.72, 0.94)
        pitch += -10.0 * pre + 16.0 * hit - 6.0 * thr
        y += -2.4 * pre + 1.4 * hit - 1.2 * thr
        z += 0.6 * pre - 1.2 * hit
        curl += 14.0 * pre - 26.0 * hit
        spread = 10.0 * pre + 22.0 * hit
        fan = 34.0 * hit
        if 0.30 <= u <= 0.94:
            hk = window(u, 0.30, 0.46, 0.80, 0.94)
            grow = 0.6 + 0.65 * ramp(u, 0.30, 0.82)
            fx_emit(p, "fx_flower", (0, -0.45, -13.0), (0, u * 110, 0), 0.95 * hk)
            fx_emit(p, "fx_pollen", (0, 22.0 - 4.0 * grow, -13.0), (0, u * 180, 0), 1.15 * grow * hk)
    elif cid == "e":
        # 花风传粉：轻盈掠飞拥抱友军套盾并抖落增益花风
        pre, hit, thr = pulse(u, 0, 0.22, 0.38), pulse(u, 0.24, 0.44, 0.72), pulse(u, 0.46, 0.68, 0.94)
        wind = window(u, 0.08, 0.30, 0.64, 0.92)
        pitch += 24.0 * pre - 12.0 * hit - 6.0 * thr
        roll += -16.0 * pre + 10.0 * wind * sin(2.0 * tau * u)
        z -= 1.6 * pre + 5.2 * hit + 2.0 * thr
        y += -2.4 * pre + 1.4 * hit
        curl += 18.0 * pre - 16.0 * hit
        fan, spread = 36.0 * wind, -14.0 * pre + 32.0 * hit
        if 0.34 <= u <= 0.92:
            fk = window(u, 0.34, 0.48, 0.78, 0.92)
            fx_emit(p, "fx_flower", (0, -0.45, -4.0), (0, u * 160, 0), 1.15 * fk)
            fx_emit(p, "fx_flash_gold", (0, 16.0, -4.0), (0, u * 260, 0), 1.05 * pulse(u, 0.34, 0.46, 0.70))
    elif cid == "r":
        # 狂乱花粉（烈娜塔恶意收购）：面向前方四翅极限张开蓄风、强力前扇狂乱花粉波（无180°转身与工蜂召唤）
        pre, hit, thr = pulse(u, 0, 0.24, 0.40), pulse(u, 0.28, 0.46, 0.76), pulse(u, 0.52, 0.74, 0.96)
        pitch += -22.0 * pre + 24.0 * hit - 8.0 * thr
        roll += 10.0 * sin(tau * 3.0 * u) * hit
        z += 2.6 * pre - 2.2 * hit + 1.8 * thr
        y += -3.8 * pre + 1.4 * hit - 1.6 * thr
        curl += -24.0 * pre + 20.0 * hit
        spread = -28.0 * pre + 44.0 * hit + 16.0 * thr
        fan = 52.0 * hit
        wind = pre + hit
        if 0.34 <= u <= 0.94:
            ft = clamp((u - 0.34) / 0.54)
            wk = window(u, 0.34, 0.44, 0.80, 0.94)
            fx_emit(p, "fx_flower", (0, -0.45, -6.0 - 20.0 * ft), (0, 0, 0), wk, (1.65, 0.9, 1.05))
            fx_emit(p, "fx_burst", (0, 14.0, -8.0 - 16.0 * ft), (0, u * 300, 0), 1.25 * wk)
            fx_emit(p, "fx_pollen", (sin(tau * ft) * 5.0, 14.0, -8.0 - 18.0 * ft), (0, u * 360, 0), 1.1 * wk)
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        pitch, roll, z = -18.0 * snap, 26.0 * snap, 3.0 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 3.0 * u) * env
        roll, yaw, x = 22.0 * sw, 26.0 * sw, 1.8 * sw
    elif cid == "death":
        fall_d = death_progress(u)
        roll, y, curl = 175.0 * fall_d, 10.5 * fall_d, -26.0 * fall_d
        stroke = 0.0
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        roll, y, curl = 175.0 * fall_d, 10.5 * fall_d, -26.0 * fall_d
    elif cid == "recall":
        rv = window(u, 0.14, 0.32, 0.72, 0.90)
        x += 3.2 * sin(tau * 2.0 * u) * rv
        z += 2.2 * sin(tau * 4.0 * u) * rv
        yaw += 360.0 * smooth(clamp((u - 0.18) / 0.60))
        if 0.16 <= u <= 0.92:
            fx_emit(p, "fx_flower", (0, -0.45, 0), (0, u * 200, 0), 1.0 * window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        rv = window(u, 0.14, 0.30, 0.66, 0.88)
        pitch, needle, curl = -18.0 * rv, (0.9 + 0.45 * sin(tau * 4.0 * u)) * rv, -30.0 * rv
    else:
        raise ValueError(cid)

    p["body"] = _pivot(0, 14.7, 0, pitch, yaw, roll, x, y, z)
    p["head"] = [face + 2.0 * cos(f), -2.0 * sin(f), -0.46 * roll]
    p["royal_crest"] = [3.0 * sin(f - 0.37) + 8.0 * wind, 0, -roll * 0.12]
    p["abdomen"] = [curl, -5.0 * sin(f - 0.5), -roll * 0.24]
    p["stinger_base"] = [-26.0 * needle if cid != "r" else -3.0 * needle, 0, 0]
    p["stinger"] = [0, 0, 0, 0, 0, 0, 1, 1, 1.0 + (0.26 + 0.86 / 2.921) * needle]
    for side, s in _SIDES:
        for rear in (False, True):
            ph = stroke - (0.63 if rear else 0.0) + 0.045 * s
            drag = sin(ph - 0.52) * (1.0 - fall_d)
            amp = (24.0 if rear else 31.0) + 4.0 * wind
            key = ("wing_rear_" if rear else "wing_") + side
            ox, oy, oz = bones[key]["offset"]
            x0, y0, z0 = (2.32, 12.55, 0.34) if rear else (2.40, 12.35, -0.68)
            p[key] = [
                (9.0 if rear else 13.0) * cos(ph) * (1.0 - fall_d) - 0.26 * pitch,
                s * (10.0 * sin(2.0 * ph + 0.2) * (1.0 - fall_d)),
                s * (12.0 + amp * drag + spread * 0.75 - 32.0 * fall_d) - 0.29 * roll,
                s * x0 - ox, y0 - oy, z0 - oz,
            ]
        p["antenna_" + side] = [8.0 * sin(2.0 * f + 0.3 * s) - 10.0 * wind, 0, s * 5.0 * cos(f)]
        p["antenna_hook_" + side] = [9.0 * cos(2.0 * f + 0.3 * s), 0, s * 6.0 * sin(f)]
        p["mandible_" + side] = [0, s * (5.0 * cos(2.0 * f) + 14.0 * needle), 0]
        p["needle_sheath_" + side] = [0, s * 13.0 * needle, 0]
        p["barb_guard_" + side] = [0, s * 7.0 * needle, s * 14.0 * needle]
        p["pollen_bell_" + side] = [9.0 * cos(2.0 * f - 0.3 * s) + fan * sin(4.0 * tau * u), 0, -s * fan * 0.55]
        for i in range(3):
            key = f"leg_{side}_{i}"
            ox, oy, oz = bones[key]["offset"]
            if i < 2:
                ax, ay, az = (s * 2.14, 16.69, -1.24 if i == 0 else 0.35)
            else:
                u0, v0, w0 = s * 2.80, 2.38, 4.59
                _, _, _, dx, dy, dz = _pivot(u0, v0, w0, *p["abdomen"])
                bx, by, bz = bones["abdomen"]["offset"]
                ax, ay, az = bx + u0 - dx, by + v0 - dy, bz + w0 - dz
            p[key] = [
                4.0 + i * 4.0 + trail + 5.0 * sin(2.0 * f - i * 0.63 + s * 0.18) + (fan * 0.42 if i == 2 else 0.0),
                0, -s * (6.0 + 3.0 * cos(f + i) + fan * (0.6 + i * 0.24) + 8.0 * needle),
                ax - ox, ay - oy, az - oz,
            ]
    return {k: v for k, v in p.items() if k in bones}


# ===========================================================================
# 37 PHANTOM (幻翼) — 22 clips
# ===========================================================================
PH_STATES = [
    ("idle", "待机与夜巡", "夜空滑翔 · 蝠鲼波浪", 2.8, "宽大幻膜翼如深海蝠鲼般波浪起伏，四节尾舵轻曳。", -1, "0.7 翼波下压|2.1 翼尖舒展"),
    ("move", "飞行与转向", "幽夜滑翔", 1.05, "前倾稳定滑翔推进，翼刃随气流微颤。", -1, "0.0 翼根下压|0.525 展翼滑行"),
    ("attack", "普攻与猎夜", "普攻 · 右翼刃斜斩", 0.78, "右翼前缘率先压低斜斩，左翼反向滚转平衡。", 0.32, "0.14 蓄滚|0.32 翼刃斜斩|0.58 回平"),
    ("q", "技能与空袭", "暮影滑翔", 0.96, "展翼贴影向前滑翔越过薄墙，沿途洒下暮影撕伤敌军。", 0.36, "0.14 压翼|0.36 暮影滑翔|0.72 展翼"),
    ("w", "技能与空袭", "催眠星尘", 1.20, "悬停昂首左右双翼交替起伏，洒下淡紫催眠星尘延迟入梦。", 0.50, "0.20 悬停蓄翼|0.50 挥洒星尘|0.90 落定"),
    ("e", "技能与空袭", "暗夜掠夺", 1.25, "锁定猎印远程俯冲扑击，若目标处于催眠状态则挟持掠夺后撤。", 0.48, "0.18 俯冲锁定|0.48 掠夺扑抓|0.92 携敌拉起"),
    ("r", "技能与空袭", "永夜空袭", 1.55, "魔腾鬼影重重降下黑夜迷雾，侧滚入线化作超音速暗影箭刃掠过敌阵。", 0.62, "0.24 降夜侧滚|0.62 超音速永夜空袭|1.18 拉起回平"),
    ("ready", "待机与夜巡", "猎夜凝视", 2.2, "微压翼前缘露出翠绿幽瞳，随时俯冲掠夺。", -1, "0.55 压翼|1.65 悬停"),
    ("inspect", "待机与夜巡", "夜空盘视", 2.6, "盘旋轻倾左右审视下方猎物，四节尾骨轻摇。", 1.20, "0.55 左倾|1.35 右倾|2.15 回平"),
    ("glide_slow", "飞行与转向", "无声滑翔", 1.50, "近乎静止展翼无声滑翔，夜空潜行感十足。", -1, "0.0 展翼|0.75 轻摇"),
    ("sprint", "飞行与转向", "夜影疾掠", 0.68, "双翼半折向后掠成三角箭形高速突袭。", -1, "0.0 掠翼|0.34 急振"),
    ("bank_l", "飞行与转向", "左倾滚转", 1.00, "向左大角度压翼侧飞，长尾反甩平衡。", -1, "0.0 左压|0.50 切弧"),
    ("bank_r", "飞行与转向", "右倾滚转", 1.00, "向右大角度压翼侧飞，翼刃划破夜雾。", -1, "0.0 右压|0.50 切弧"),
    ("attack2", "普攻与猎夜", "普攻 · 左翼刃回斩", 0.78, "顺势反滚以左翼前缘回斩，衔接右斩形成双刃连击。", 0.32, "0.14 反滚|0.32 左翼回斩|0.58 回平"),
    ("crit", "普攻与猎夜", "暴击 · 双翼交斩", 0.96, "俯冲加速双翼前拢交叉掠斩，迸出幽蓝翼刃光芒。", 0.40, "0.16 蓄冲|0.40 双翼交斩|0.74 展翼"),
    ("passive_nightfall", "普攻与猎夜", "猎夜幽瞳 · 半血标记", 1.00, "锁定半血猎物时绿瞳暴亮、双翼锐振回能增伤。", 0.42, "0.18 幽瞳锁定|0.42 标记爆发|0.78 回稳"),
    ("hurt", "反应与个性", "受击 · 侧翻稳翼", 0.62, "空中受击剧烈侧翻，翼尖急扑拉回平飞姿态。", 0.14, "0.14 受击|0.38 拉平"),
    ("stun", "反应与个性", "眩晕 · 失控晃翅", 1.80, "翼面紊乱左右剧烈摇摆，尾部下垂。", 0.28, "0.24 失衡|1.32 回稳"),
    ("death", "反应与个性", "阵亡 · 折翼坠落", 1.95, "双翼卷折向内旋转下坠，无力摊落在地。", 1.18, "0.38 折翼|1.18 坠地摊开|1.76 静止"),
    ("respawn", "反应与个性", "复生 · 夜雾重凝升空", 1.90, "接续阵亡末帧，双翼猛展拍起夜风腾空归位。", 1.05, "0.42 展翼|1.05 拍风升空|1.68 悬稳"),
    ("recall", "反应与个性", "回城 · 暗夜螺旋升空", 3.10, "优雅螺旋盘升并在星尘旋环中振翼归夜。", 1.55, "0.60 起旋|1.55 螺旋星尘|2.60 回稳"),
    ("taunt", "反应与个性", "挑衅 · 展刃俯冲示威", 2.30, "空中翻滚一周亮出锋利翼刃向对手俯冲嘶鸣。", 1.10, "0.50 桶滚|1.10 亮刃俯冲|1.90 回平"),
]
PH_LOOPS = {"idle", "ready", "glide_slow", "move", "sprint", "bank_l", "bank_r"}
PH_SKILLS = {"passive_nightfall": "nightfall"}


def _ph_equip(bones: dict) -> None:
    add_flash(bones, "fx_flash_main", "#d9ffe8", "#5ae6a8cc", radius=3.0, parent="body")
    add_burst(bones, "fx_burst", "#e8d6ff", "#8854f0cc", radius=4.6, parent="body")
    add_slash(bones, "fx_wing_arc", "#c7f8ff", "#4c8cf2cc", span=18.0, parent="body")
    add_ring(bones, "fx_stardust", "#e0b8ffcc", "#7c4ce0cc", radius=12.0, segs=10, thick=1.1, height=0.5, parent="root")


def _ph_pose(bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    p: dict = {}
    init_fx(bones, p)
    is_loop = cid in PH_LOOPS
    f = tau * u if is_loop else 0.0
    stroke = (2.0 if cid == "idle" else 1.0) * f
    pitch, yaw, roll = 2.0 * sin(stroke - 0.5), 4.5 * sin(f), 4.5 * sin(f - 0.4)
    x, y, z = 0.48 * sin(f), 1.0 * sin(stroke - 1.3), 0.40 * cos(stroke)
    stroke_gain = 20.0
    up = tuck = sweep = bite = fall_d = 0.0
    pre = hit = thr = 0.0

    if cid == "idle":
        pass
    elif cid == "ready":
        pitch, stroke_gain = 6.0, 24.0
    elif cid == "inspect":
        m = window(u, 0.14, 0.30, 0.68, 0.88)
        roll, yaw = 18.0 * sin(tau * u) * m, 14.0 * sin(tau * u) * m
    elif cid == "glide_slow":
        stroke_gain, pitch = 7.0, 3.0
    elif cid == "move":
        pitch += 8.0
        stroke_gain = 14.0
    elif cid == "sprint":
        pitch += 16.0
        tuck, stroke_gain = 22.0, 12.0
    elif cid in ("bank_l", "bank_r"):
        s = 1.0 if cid == "bank_l" else -1.0
        roll, yaw, pitch = s * 30.0, s * 14.0, 8.0
    elif cid in ("attack", "attack2", "crit"):
        sgn = -1.0 if cid == "attack2" else 1.0
        big = cid == "crit"
        pre, hit, thr = pulse(u, 0, 0.24, 0.40), pulse(u, 0.25, 0.42, 0.68), pulse(u, 0.44, 0.66, 0.94)
        pitch += -6.0 * pre + 15.0 * hit - 8.0 * thr
        roll += sgn * (-16.0 * pre + 28.0 * hit + 11.0 * thr)
        yaw += sgn * (-15.0 * pre + 14.0 * hit + 18.0 * thr)
        z += 1.5 * pre - 3.6 * hit - 2.0 * thr
        sweep = sgn * (24.0 * hit + 9.0 * thr)
        up, bite = -16.0 * pre - 9.0 * hit, 18.0 * hit
        y -= 2.2 * hit
        if 0.32 <= u <= 0.68:
            fx_emit(p, "fx_wing_arc", (0, 16.0, -14.0), (10, 0, sgn * 24), (1.2 if big else 0.9) * pulse(u, 0.32, 0.44, 0.68))
    elif cid == "passive_nightfall":
        nv = window(u, 0.14, 0.34, 0.72, 0.92)
        pitch, up, bite = 10.0 * nv, -20.0 * nv, 16.0 * nv
        if 0.20 <= u <= 0.84:
            fx_emit(p, "fx_flash_main", (0, 15.0, -12.0), (0, u * 300, 0), 1.1 * nv)
    elif cid == "q":
        pre, hit, thr = pulse(u, 0, 0.22, 0.38), pulse(u, 0.24, 0.42, 0.70), pulse(u, 0.46, 0.68, 0.94)
        pitch += 16.0 * pre - 22.0 * hit - 8.0 * thr
        z += 0.9 * pre - 5.5 * hit - 3.0 * thr
        y += 0.5 * pre - 3.8 * hit - 2.4 * thr
        roll += 18.0 * pre - 12.0 * thr
        tuck, up = 24.0 * pre + 34.0 * hit, -21.0 * pre + 19.0 * hit
        if 0.28 <= u <= 0.72:
            fx_emit(p, "fx_flash_main", (0, 14.0, -10.0), (0, u * 320, 0), 1.15 * pulse(u, 0.28, 0.42, 0.72))
    elif cid == "w":
        pre, hit, thr = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.44, 0.72), pulse(u, 0.46, 0.68, 0.94)
        pitch += -16.0 * pre + 5.0 * hit + 7.0 * thr
        yaw += 13.0 * pre - 15.0 * thr
        y -= 2.0 * pre + 2.6 * hit
        up = -28.0 * pre + 18.0 * hit - 9.0 * thr
        sweep = 15.0 * pre - 14.0 * thr
        tuck = 8.0 * pre - 15.0 * hit
        bite = 20.0 * hit
        if 0.34 <= u <= 0.92:
            sk = window(u, 0.34, 0.48, 0.78, 0.92)
            fx_emit(p, "fx_stardust", (0, -0.45, -10.0), (0, u * 180, 0), 1.15 * sk)
            fx_emit(p, "fx_burst", (0, 14.0, -12.0), (0, u * 240, 0), 0.95 * pulse(u, 0.34, 0.46, 0.68))
    elif cid == "e":
        pre, hit, thr = pulse(u, 0, 0.22, 0.38), pulse(u, 0.24, 0.42, 0.70), pulse(u, 0.46, 0.68, 0.94)
        pitch += 34.0 * pre + 14.0 * hit - 22.0 * thr
        roll -= 15.0 * pre - 9.0 * thr
        z -= 1.5 * pre + 5.5 * hit + 2.2 * thr
        y += -2.8 * pre + 2.0 * hit - 1.6 * thr
        up, tuck = -24.0 * pre - 12.0 * hit - 16.0 * thr, 26.0 * pre - 12.0 * hit
        bite = 24.0 * hit - 8.0 * thr
        if 0.34 <= u <= 0.74:
            fx_emit(p, "fx_wing_arc", (0, 17.0, -15.0), (22, 0, 0), 1.15 * pulse(u, 0.34, 0.44, 0.74))
    elif cid == "r":
        # 永夜空袭：魔腾降夜升空展翼成镰，超音速俯冲划破航道
        pre, hit, thr = pulse(u, 0, 0.22, 0.38), pulse(u, 0.24, 0.46, 0.74), pulse(u, 0.50, 0.72, 0.94)
        x += -5.2 * pre + 0.6 * hit + 4.8 * thr
        z += 2.6 * pre - 6.8 * hit - 4.2 * thr
        pitch += -18.0 * pre + 18.0 * hit - 12.0 * thr
        roll += -44.0 * pre + 8.0 * hit + 34.0 * thr
        yaw += 24.0 * pre - 26.0 * hit - 10.0 * thr
        y -= 4.8 * pre + 1.2 * hit + 2.6 * thr
        up, tuck = -32.0 * pre - 12.0 * thr, 16.0 * pre + 32.0 * hit + 14.0 * thr
        bite = 26.0 * hit
        if 0.28 <= u <= 0.88:
            fx_emit(p, "fx_wing_arc", (0, 15.0, -16.0), (8, 0, 32 * thr - 32 * pre), 1.48 * window(u, 0.28, 0.40, 0.74, 0.88))
            fx_emit(p, "fx_burst", (0, 14.0, -10.0), (0, u * 300, 0), 1.2 * pulse(u, 0.24, 0.36, 0.56))
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        pitch, roll, z = -16.0 * snap, 28.0 * snap, 3.2 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 2.5 * u) * env
        roll, yaw, up = 26.0 * sw, 18.0 * sw, 14.0 * sw
    elif cid == "death":
        fall_d = death_progress(u)
        pitch, roll, y, tuck, up = 24.0 * fall_d, 155.0 * fall_d, 10.5 * fall_d, 38.0 * fall_d, 26.0 * fall_d
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        pitch, roll, y, tuck, up = 24.0 * fall_d, 155.0 * fall_d, 10.5 * fall_d, 38.0 * fall_d, 26.0 * fall_d
    elif cid == "recall":
        rv = window(u, 0.14, 0.34, 0.70, 0.90)
        y -= 5.0 * rv
        yaw += 360.0 * smooth(clamp((u - 0.18) / 0.60))
        if 0.16 <= u <= 0.92:
            fx_emit(p, "fx_stardust", (0, -0.45, 0), (0, u * 220, 0), 1.0 * window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        roll += 360.0 * smooth(clamp((u - 0.14) / 0.54))
        pitch += 12.0 * pulse(u, 0.56, 0.72, 0.92)
        bite = 24.0 * pulse(u, 0.56, 0.72, 0.92)
    else:
        raise ValueError(cid)

    p["body"] = _pivot(0, 16.35, 0, pitch, yaw, roll, x, y, z)
    p["head"] = [-0.53 * pitch + bite + 2.0 * cos(f), -0.57 * yaw, -0.68 * roll]
    for side, s in _SIDES:
        wave = stroke + s * 0.09
        flex = (sin(wave - 0.93) - sin(wave)) * (1.0 - fall_d)
        p["wing_" + side] = [5.0 * cos(wave) * (1.0 - fall_d), -s * (5.0 * cos(wave) + tuck) + sweep,
                             s * (stroke_gain * sin(wave) * (1.0 - fall_d) - 6.0 + up) - 0.23 * roll]
        p["wingtip_" + side] = [3.0 * sin(wave) * (1.0 - fall_d), -s * (0.55 * tuck + 4.0 * cos(wave - 0.4)),
                                s * (flex * 17.0 + 0.28 * up + 3.0) + 0.12 * roll]
        p["falx_" + side] = [12.0 * sin(wave - 1.14) * (1.0 - fall_d), s * (7.0 * pre - 24.0 * hit), 0]
        p["pinion_" + side] = [9.0 * sin(wave - 1.65) * (1.0 - fall_d), s * (3.0 + 19.0 * hit - 5.0 * pre), 0]
    for i in range(4):
        p["tail_" + str(i)] = [
            6.0 * sin(stroke - 0.73 * i - 0.6) * (1.0 - fall_d) + 7.0 * pre - 10.0 * hit + 6.0 * thr,
            (7.0 + 2.0 * i) * sin(f - 0.7 * i) - 0.13 * yaw, -0.07 * roll,
        ]
    return {k: v for k, v in p.items() if k in bones}


# ===========================================================================
# Module interface for pipeline.py
# ===========================================================================
def viewing_order(rig_id: str) -> list[str]:
    if rig_id == "ender_dragon":
        return [
            "idle", "ready", "inspect",
            "glide_slow", "move", "sprint_dive", "bank_l", "bank_r",
            "attack", "attack2", "crit_plasma", "passive_crystal",
            "q", "w", "e", "r", "r_sweep_hold",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "ender_dragon_grounded":
        return [
            "idle", "ready", "inspect",
            "walk", "move", "sprint_prowl", "turn_l", "turn_r",
            "attack", "attack2", "crit_rend", "passive_followup",
            "q", "w", "e", "r", "r_altar_loop",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    return [
        "idle", "ready", "inspect",
        "glide_slow", "move", "sprint", "bank_l", "bank_r",
        "attack", "attack2", "crit", "passive_nectar" if rig_id == "bee" else "passive_nightfall",
        "q", "w", "e", "r",
        "hurt", "stun", "death", "respawn", "recall", "taunt",
    ]


def chains(rig_id: str) -> list[list[str]]:
    if rig_id == "ender_dragon":
        return [["death", "respawn"], ["r", "r_sweep_hold"]]
    if rig_id == "ender_dragon_grounded":
        return [["death", "respawn"], ["r", "r_altar_loop"]]
    return [["death", "respawn"]]


def build_rig(rig_id: str) -> dict:
    if rig_id == "ender_dragon":
        return build_studio_payload(
            rig_id, DR_SKY_STATES, DR_SKY_LOOPS,
            _seam_wrap(lambda b: _dr_pose(b, "idle", 0, DR_SKY_STATES[0][3], 0, False),
                       lambda b, c, s, d, u: _dr_pose(b, c, s, d, u, False), DR_SKY_LOOPS),
            equip_fn=lambda b: _dr_equip(b, False), skill_map=DR_SKY_SKILLS,
        )
    if rig_id == "ender_dragon_grounded":
        return build_studio_payload(
            rig_id, DR_GND_STATES, DR_GND_LOOPS,
            _seam_wrap(lambda b: _dr_pose(b, "idle", 0, DR_GND_STATES[0][3], 0, True),
                       lambda b, c, s, d, u: _dr_pose(b, c, s, d, u, True), DR_GND_LOOPS),
            equip_fn=lambda b: _dr_equip(b, True), skill_map=DR_GND_SKILLS,
        )
    if rig_id == "bee":
        return build_studio_payload(
            rig_id, BEE_STATES, BEE_LOOPS,
            _seam_wrap(lambda b: _bee_pose(b, "idle", 0, BEE_STATES[0][3], 0), _bee_pose, BEE_LOOPS),
            equip_fn=_bee_equip, skill_map=BEE_SKILLS,
        )
    if rig_id == "phantom":
        return build_studio_payload(
            rig_id, PH_STATES, PH_LOOPS,
            _seam_wrap(lambda b: _ph_pose(b, "idle", 0, PH_STATES[0][3], 0), _ph_pose, PH_LOOPS),
            equip_fn=_ph_equip, skill_map=PH_SKILLS,
        )
    raise ValueError(rig_id)
