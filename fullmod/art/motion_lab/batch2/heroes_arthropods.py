"""Wave 6 (Arthropods & Segmented Insects): 4 heroes.

- 49 spider (21 clips): 8-leg alternating tripod IK, wall-climb passive, Elise pounce/silk, LeBlanc molt decoy/swap
- 50 cave_spider (20 clips): high-cadence jittery venom predator, Kha'Zix double-pounce, stealth slink, venom sac & hatchlings
- 51 endermite (21 clips): 7-segment chain tangent solver + 10 IK legs, Kayn R body-burrow parasite/cling/eject, void needle
- 52 silverfish (21 clips): stone-slither undulation, Rek'Sai burrow disguise/unburrow silence, Bard dual-portal dig, fault fissure
"""
from __future__ import annotations

from math import atan2, cos, degrees, hypot, pi, sin, tau
from pathlib import Path
import sys

BATCH2_DIR = Path(__file__).resolve().parent
MOTION_LAB_DIR = BATCH2_DIR.parent
for p in (str(BATCH2_DIR), str(MOTION_LAB_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

from motions.swarm import (
    _add,
    _angles,
    _inverse,
    _matrix,
    _mul,
    _plant,
    _relative,
    _stride,
    _sub,
    _turn,
    _unit,
)
from weapons import _block, _bone, _taper

from common import (
    HIDE,
    add_beam,
    add_burst,
    add_flash,
    add_minion_cube,
    add_orb,
    add_pillar,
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
# 49 SPIDER & 50 CAVE SPIDER (蜘蛛 & 洞穴蜘蛛)
# ===========================================================================
def _sp_states(small: bool) -> tuple[list[tuple], set[str], dict[str, str]]:
    if not small:
        st = [
            ("idle", "待机与暗袭", "八足伏伺 · 探足震螯", 2.8, "交替轻点前对步足探测震动，腹丝与纺器微微呼吸起伏。", -1, "0.45 左前探足|1.85 右前探足"),
            ("move", "步态与攀墙", "八足交替疾行", 0.72, "每侧四足精确交替三脚架支撑步态，无滑步且重心稳定。", -1, "0.0 三脚架A|0.36 三脚架B"),
            ("attack", "蛛螯与暗袭", "普攻 · 蛛螯迅噬", 0.68, "重心压入中四足、前足张开护翼，双螯疾合撕咬。", 0.28, "0.12 张螯|0.28 咬合|0.52 回撤"),
            ("q", "织网技能", "掠影扑杀", 0.96, "伊莉丝剧毒之蜇式后足深蹲蓄力，空中收足直扑咬杀！", 0.40, "0.14 蓄蹲|0.40 飞扑咬落|0.74 缓冲"),
            ("w", "织网技能", "缚魂蛛丝", 1.05, "前双足架开吐出缚魂蛛丝锁链，紧接着猛力后拉将目标拽至身前。", 0.44, "0.18 吐丝|0.44 锁链命中|0.76 后拉拽回"),
            ("e", "织网技能", "蜕壳蛛影换位", 0.95, "乐芙兰魔影迷踪式侧跃后撤潜隐，原地留下蜕壳蛛影假身！", 0.38, "0.14 蜕壳蓄势|0.38 后撤留影|0.74 稳足"),
            ("r", "织网技能", "血网天罗", 1.30, "八足同时高抬重踏地面，本体与假身共振张开血色天罗大网！", 0.54, "0.22 蓄网|0.54 血网张开缠绕|0.98 落稳"),
            ("ready", "待机与暗袭", "伏击压身", 2.1, "八足外张压低贴地，双螯微张随时飞扑。", -1, "0.52 压低|1.58 吐息"),
            ("inspect", "待机与暗袭", "理螯拉丝", 2.5, "前双足轮流擦拭双螯，尾部纺器轻吐一缕蛛丝试风。", 1.15, "0.55 理螯|1.25 试丝|2.05 回稳"),
            ("walk", "步态与攀墙", "无声缓爬", 1.20, "减速或潜伏时的静谧慢爬，每条足尖稳稳落点。", -1, "0.0 左缓步|0.60 右缓步"),
            ("sprint", "步态与攀墙", "暗影疾奔", 0.52, "高速追杀时八足高频狂飙，贴地如暗夜黑影。", -1, "0.0 疾迈|0.26 交替"),
            ("climb_wall", "步态与攀墙", "飞檐暗袭 · 贴墙攀爬", 0.88, "贴墙潜行时 50° 仰攀姿态，八足轮番钩挂墙面攀升。", -1, "0.0 左组钩攀|0.44 右组钩攀"),
            ("attack2", "蛛螯与暗袭", "普攻 · 反向双螯剪", 0.68, "侧身反剪咬击，与正咬衔接高攻速输出。", 0.28, "0.12 侧蓄|0.28 反剪|0.52 回撤"),
            ("crit", "蛛螯与暗袭", "暴击 · 裂甲毒螯", 0.88, "双前足高扬下拍配合双螯重咬，迸出猩红蛛芒。", 0.38, "0.16 扬足|0.38 暴击重咬|0.68 稳足"),
            ("passive_ambush", "蛛螯与暗袭", "飞檐暗袭 · 破隐一击", 0.92, "离墙或蜕影现身后的强化伏击，一扑标记并减速回能。", 0.38, "0.16 现身扑出|0.38 破隐标记|0.72 回稳"),
            ("e_swap", "织网技能", "蜕壳蛛影 · 换位闪回", 0.82, "二段施放与假身瞬间换位，在原地爆开毒网减速敌人。", 0.34, "0.14 蓄闪|0.34 换位爆网|0.66 落稳"),
            ("hurt", "反应与个性", "受击 · 缩腹稳足", 0.58, "受击仰头后退，八足急扎地面止滑。", 0.13, "0.13 受击|0.36 稳足"),
            ("stun", "反应与个性", "眩晕 · 八足打颤", 1.75, "受控失衡八足发软外滑，腹部歪斜。", 0.26, "0.24 失衡|1.28 回稳"),
            ("death", "反应与个性", "阵亡 · 仰翻蜷足", 1.90, "经典节肢动物阵亡表现：翻身朝天、八条步足向胸前蜷缩静止。", 1.15, "0.38 翻身|1.15 八足蜷缩|1.72 静止"),
            ("respawn", "反应与个性", "复生 · 翻身落足", 1.85, "接续阵亡末帧，八足猛撑地面翻正落地恢复狩猎态。", 1.02, "0.40 撑足|1.02 翻正落地|1.64 稳足"),
            ("recall", "反应与个性", "回城 · 结网悬丝", 3.00, "纺器吐丝原地旋升悬垂，血色蛛网在脚下绽放归巢。", 1.50, "0.58 结网|1.50 悬丝旋升|2.55 落稳"),
            ("taunt", "反应与个性", "挑衅 · 扬前足嘶螯", 2.20, "高高扬起前两对步足露出毒螯与红眼发出嘶嘶挑衅。", 1.00, "0.45 扬前足|1.00 嘶螯示威|1.82 落足"),
        ]
        return st, {"idle", "ready", "walk", "move", "sprint", "climb_wall"}, {"e_swap": "e", "passive_ambush": "ambush_hit_v6", "climb_wall": "feet"}
    # cave_spider (50)
    st = [
        ("idle", "待机与剧毒", "矿蛛高频待机 · 毒囊脉动", 2.2, "精悍矫健的小型矿蛛，翠绿毒囊高频呼吸脉动、须肢急颤。", -1, "0.55 探足|1.45 毒囊脉动"),
        ("move", "高速碎步", "高频神经碎步", 0.54, "极高步频的神经质碎步疾爬，八足轮转迅捷无比。", -1, "0.0 左组碎步|0.27 右组碎步"),
        ("attack", "毒牙与叠毒", "普攻 · 100ms 矿蛛毒牙", 0.52, "极速前探啄咬叠毒，几乎无多余滞留。", 0.20, "0.08 蓄牙|0.20 极速毒啄|0.40 回撤"),
        ("q", "毒潮技能", "双生毒牙", 0.96, "卡西奥佩娅双生毒牙式轻扑迅咬，命中中毒目标冷却缩减并吸血。", 0.36, "0.14 一段迅咬|0.44 拧身|0.66 二段连噬"),
        ("w", "毒潮技能", "剧毒蛛沼", 0.85, "昂起毒囊向前弧形喷吐粘稠毒液带，减速缚地并持续叠毒。", 0.34, "0.14 鼓囊蓄毒|0.34 弧形喷吐毒沼|0.68 回稳"),
        ("e", "毒潮技能", "暗丝绊网", 1.05, "左右疾转吐出横跨两面墙体的半透明隐形毒丝，敌军触丝扯断禁锢。", 0.44, "0.18 左锚吐丝|0.44 横拉绊网|0.78 右锚定丝"),
        ("r", "毒潮技能", "凝毒化茧", 1.35, "卡西奥佩娅石化凝视式高扬前足大张毒螯，向扇形喷发浓缩毒雾将正视者化茧眩晕。", 0.56, "0.22 蓄势扬足|0.56 凝毒扇形喷发|1.04 回稳"),
        ("ready", "待机与剧毒", "蓄毒伏击", 1.8, "身躯压极低、毒囊高频鼓动随时二连扑。", -1, "0.45 压低|1.35 颤螯"),
        ("inspect", "待机与剧毒", "挤毒拭牙", 2.2, "腹部微拱挤压毒囊，双须肢轻拭滴毒矿蛛獠牙。", 1.00, "0.45 拱腹|1.00 拭毒牙|1.82 回稳"),
        ("walk", "高速碎步", "矿道潜爬", 0.96, "减速或毒网潜行时的紧贴地慢爬。", -1, "0.0 左潜|0.48 右潜"),
        ("sprint", "高速碎步", "毒网狂飙", 0.42, "踩在自家毒网上极速狂飙的神经质高频飞奔。", -1, "0.0 飞奔|0.21 换足"),
        ("attack2", "毒牙与叠毒", "普攻 · 反侧迅咬", 0.52, "反侧极速连啄，支撑超高攻速叠毒手感。", 0.20, "0.08 侧拧|0.20 反啄|0.40 回撤"),
        ("crit", "毒牙与叠毒", "暴击 · 蚀骨重毒牙", 0.76, "跃身重啄注入剧毒，溅开碧绿毒光。", 0.32, "0.12 蓄跃|0.32 重毒暴击|0.58 回落"),
        ("passive_poison", "毒牙与叠毒", "蚀骨剧毒 · 满层重伤", 0.88, "毒层叠满瞬间毒囊暴亮炸开绿雾施加重伤并回能。", 0.36, "0.16 蓄毒|0.36 满层爆发|0.70 回稳"),
        ("q_second", "毒潮技能", "神经毒牙 · 二段致晕扑", 0.78, "单独演示二段扑咬触发 3 层神经眩晕的爆发瞬间。", 0.32, "0.12 蹬扑|0.32 神经致晕咬|0.62 落地"),
        ("hurt", "反应与个性", "受击 · 神经抽退", 0.54, "受击敏捷侧弹后退，毒囊剧震。", 0.12, "0.12 抽退|0.34 稳足"),
        ("stun", "反应与个性", "眩晕 · 痉挛抖足", 1.65, "受控时八足高频痉挛抖动失衡。", 0.24, "0.22 痉挛|1.20 回稳"),
        ("death", "反应与个性", "阵亡 · 翻仰爆毒", 1.80, "翻身朝天八足紧蜷，毒囊干瘪失去光泽。", 1.10, "0.35 翻仰|1.10 蜷足静止|1.64 静止"),
        ("respawn", "反应与个性", "复生 · 毒囊重盈翻起", 1.75, "接续阵亡末帧，毒囊瞬间充盈碧光翻身弹起。", 0.96, "0.38 充毒|0.96 翻身落足|1.54 稳足"),
        ("recall", "反应与个性", "回城 · 毒网潜返", 2.90, "原地急速吐丝结成毒网旋升归矿巢。", 1.45, "0.55 吐毒网|1.45 悬丝旋升|2.45 落稳"),
        ("taunt", "反应与个性", "挑衅 · 鼓囊嘶牙", 2.10, "高高翘起碧绿毒囊拍打前足发出尖锐嘶叫。", 0.98, "0.44 翘囊|0.98 拍足嘶叫|1.76 落定"),
    ]
    return st, {"idle", "ready", "walk", "move", "sprint"}, {"q_second": "q", "passive_poison": "poison"}


def _sp_equip(small: bool, bones: dict) -> None:
    if not small:
        add_flash(bones, "fx_flash_red", "#ffd4db", "#d42244cc", radius=2.8, parent="root")
        add_burst(bones, "fx_burst", "#ffdce2", "#b81d3acc", radius=4.6, parent="root")
        add_beam(bones, "fx_web_line", "#f0f7fa", "#d6a4f0bb", length=22.0, width=1.1, parent="root")
        add_web_mesh(bones, "fx_web_band", "#ff8899cc", "#a81c36cc", radius=13.0, parent="root")
        add_minion_cube(bones, "fx_decoy", "#302838aa", "#e03848cc", size=7.2, parent="root")
    else:
        add_flash(bones, "fx_flash_jade", "#d8ffbd", "#34d95acc", radius=2.4, parent="root")
        add_burst(bones, "fx_burst", "#dcffc4", "#28c44ecc", radius=4.0, parent="root")
        add_orb(bones, "fx_venom_sac", "#7cff68", "#248f38cc", radius=2.8, parent="root")
        add_web_mesh(bones, "fx_web", "#98ff8acc", "#2e9c40cc", radius=10.5, parent="root")
        for i in range(2):
            add_minion_cube(bones, f"fx_spiderling_{i}", "#1d3d38", "#6eff5c", size=3.4, parent="root")


def _sp_pose(small: bool, bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    out: dict = {}
    init_fx(bones, out)
    is_loop = cid in ("idle", "ready", "walk", "move", "sprint", "climb_wall")
    moving = cid in ("walk", "move", "sprint", "climb_wall")
    move_k = 0.65 if cid == "walk" else 1.35 if cid == "sprint" else 1.0 if moving else 0.0
    wave = tau * u if is_loop else 0.0
    breath = sin(wave * (2.0 if moving else 1.0))
    heft = 0.78 if small else 1.0

    pitch = 1.2 * breath
    yaw = 1.5 * sin(wave)
    roll = 1.6 * sin(wave)
    x, y, z = 0.18 * sin(wave), -0.30 * breath, 0.20 * sin(2.0 * wave)
    nod, look, tilt = -2.0 * breath, 4.8 * sin(wave), 2.0 * sin(2.0 * wave)
    curl, fan, pump = 4.0 * breath, 2.0 * sin(wave), 0.025 * breath
    open_jaw, clamp_j, reach, sweep = 0.09 * sin(2.0 * wave), 0.0, 0.0, 0.0
    spring = spread = fold = rear = recoil = sneak = fall_d = 0.0
    pre = pulse(u, 0, 0.24, 0.40)
    hit = pulse(u, 0.26, 0.42, 0.68)
    trail = pulse(u, 0.42, 0.62, 0.96)

    if cid == "idle":
        pass
    elif cid == "ready":
        y, pitch, open_jaw, pump = 1.1, 4.0, 0.35, 0.14
    elif cid == "inspect":
        m = window(u, 0.14, 0.30, 0.68, 0.86)
        curl, open_jaw, reach = 18.0 * m, 0.55 * m, 0.45 * m
    elif cid == "climb_wall":
        pitch, y = -46.0 + 3.0 * breath, -4.5
    elif moving:
        y -= 0.24 * sin(2.0 * wave)
        pitch += 4.5 * move_k
        curl += 3.0 * sin(2.0 * wave - 0.8)
        look *= -0.3
        open_jaw += 0.22
    elif cid in ("attack", "attack2", "crit", "passive_ambush", "passive_poison"):
        sgn = -1.0 if cid == "attack2" else 1.0
        pwr = 1.35 if cid in ("crit", "passive_ambush", "passive_poison") else 1.0
        pitch += (-7.0 * pre + 8.5 * hit - 3.0 * trail) * pwr
        yaw += sgn * (10.0 if small else -7.5) * (pre - 0.65 * hit) * pwr
        z += (1.25 * pre - 3.0 * hit) * pwr
        y += (-0.7 * pre + 0.5 * hit) * pwr
        nod += -13.0 * pre + 11.0 * hit
        curl += -12.0 * pre + 15.0 * hit
        reach = (0.58 * pre + 0.30 * hit) * pwr
        open_jaw, clamp_j = (pre + 0.2 * trail) * pwr, hit * pwr
        if pwr > 1.1 and 0.32 <= u <= 0.74:
            fk = "fx_flash_jade" if small else "fx_flash_red"
            fx_emit(out, fk, (0, -6.5, -12.0), (0, u * 260, 0), 1.1 * pulse(u, 0.32, 0.44, 0.74))
    elif not small and cid == "q":
        load = pulse(u, 0, 0.12, 0.24)
        spring = arc(u, 0.14, 0.44)
        pitch += 8.0 * load - 17.0 * spring + 13.0 * hit
        y += 1.9 * load - 5.9 * spring + 1.5 * hit
        z += 1.2 * load - 2.4 * spring - 3.4 * hit
        curl += -12.0 * load + 18.0 * spring - 13.0 * hit
        reach, fold, spread = spring + 0.35 * hit, load, 0.7 * hit
        open_jaw, clamp_j = spring, hit
    elif not small and cid == "w":
        recoil = pulse(u, 0.44, 0.68, 0.94)
        z += 1.2 * pre - 2.0 * hit + 1.8 * recoil
        pitch += -6.0 * pre + 8.5 * hit - 13.0 * recoil
        curl += 24.0 * pre + 12.0 * hit - 8.0 * recoil
        pump += 0.18 * pre - 0.15 * hit
        open_jaw, clamp_j, reach, spread = 0.6 * pre, 0.6 * recoil, 1.2 * hit + 0.5 * pre, 0.25 * pre
        if 0.30 <= u <= 0.84:
            dist = sin(pi * clamp((u - 0.30) / 0.54))
            fx_emit(out, "fx_web_line", (0, -6.0, -7.0), (0, 0, 0), 1.0, (1.0, 1.0, max(0.05, dist * 1.15)))
    elif not small and cid in ("e", "e_swap"):
        spring = arc(u, 0.22, 0.60)
        yaw += -14.0 * pre + 25.0 * hit - 7.0 * trail
        roll += -9.0 * pre + 15.0 * hit
        x += 1.3 * pre - 2.4 * hit
        z += -1.3 * pre + 3.9 * hit + 1.8 * trail
        y += 1.2 * pre - 3.2 * spring
        curl += 15.0 * pre - 20.0 * hit
        fold, reach, sweep = 0.7 * hit, 0.8 * pre, hit
        if 0.26 <= u <= 0.90:
            dk = window(u, 0.26, 0.38, 0.78, 0.90)
            fx_emit(out, "fx_decoy", (4.5, 0.0, -5.0), (0, -15, 0), dk)
            if cid == "e_swap":
                fx_emit(out, "fx_burst", (0, -5.0, 0), (0, u * 260, 0), 1.1 * pulse(u, 0.26, 0.38, 0.62))
    elif not small and cid == "r":
        pitch += -14.0 * pre + 7.5 * hit
        y += -2.3 * pre + 1.9 * hit
        curl += 30.0 * pre + 4.0 * hit
        pump += 0.18 * pre - 0.09 * hit
        reach, fold, spread = 1.08 * pre, 0.85 * pre, 1.5 * hit + 0.6 * trail
        open_jaw, clamp_j = pre, hit
        if 0.36 <= u <= 0.92:
            fx_emit(out, "fx_web_band", (0, -0.45, 0), (0, u * 90, 0), 1.18 * window(u, 0.36, 0.48, 0.78, 0.92))
    elif small and cid in ("q", "q_second"):
        # 双生毒牙：原地短促高频连噬，非大段位移跃迁
        if cid == "q":
            b1 = pulse(u, 0.14, 0.28, 0.44)
            b2 = pulse(u, 0.48, 0.62, 0.82)
            spring = 0.42 * max(b1, b2)
            pitch += -10.0 * pre + 14.0 * max(b1, b2)
            yaw += -14.0 * b1 + 14.0 * b2
            z += 0.8 * pre - 2.2 * max(b1, b2)
            y += 0.6 * pre - 1.4 * spring
            reach = 0.95 * max(b1, b2)
            open_jaw = pulse(u, 0.08, 0.20, 0.32) + pulse(u, 0.42, 0.54, 0.66)
            clamp_j = pulse(u, 0.24, 0.32, 0.44) + pulse(u, 0.58, 0.68, 0.80)
        else:
            b1 = pulse(u, 0.16, 0.32, 0.58)
            spring = 0.45 * b1
            pitch += -12.0 * pre + 15.0 * b1
            y += 0.6 * pre - 1.5 * spring
            z += 0.8 * pre - 2.4 * b1
            reach = 1.05 * b1
            open_jaw, clamp_j = pre, b1
        if 0.24 <= u <= 0.84:
            fx_emit(out, "fx_flash_jade", (0, -5.0, -10.5), (0, u * 300, 0),
                    1.05 * max(pulse(u, 0.24, 0.34, 0.46), pulse(u, 0.58, 0.68, 0.82)))
    elif small and cid == "w":
        # 剧毒蛛沼：鼓囊前吐宽弧粘稠缚地毒液带
        spit = pulse(u, 0.24, 0.42, 0.72)
        pitch += -14.0 * pre + 11.0 * spit
        yaw += (-22.0 + 44.0 * smooth(clamp((u - 0.24) / 0.38))) * spit
        curl += 24.0 * pre - 16.0 * spit
        pump += 0.36 * pre - 0.22 * spit
        open_jaw = 1.15 * spit
        reach = 0.75 * spit
        if 0.30 <= u <= 0.92:
            wk = window(u, 0.30, 0.44, 0.78, 0.92)
            fx_emit(out, "fx_venom_sac", (0, -5.0, -8.0 - 8.0 * ramp(u, 0.30, 0.56)), (u * 260, 0, 0),
                    0.95 * pulse(u, 0.30, 0.42, 0.60))
            fx_emit(out, "fx_web", (0, -0.4, -15.0), (0, 0, 0), wk, (1.35, 0.35, 0.85))
    elif small and cid == "e":
        # 暗丝绊网：左右横扫向两面墙体拉设紧绷隐形毒丝
        sweep_t = smooth(clamp((u - 0.22) / 0.44))
        pull = window(u, 0.20, 0.34, 0.68, 0.88)
        yaw += (-34.0 + 68.0 * sweep_t) * pull
        roll += (-12.0 + 24.0 * sweep_t) * pull
        pitch += -10.0 * pre + 8.0 * pull
        curl += 22.0 * pull
        pump += 0.28 * pull
        open_jaw = 0.9 * pull
        if 0.28 <= u <= 0.92:
            tk = window(u, 0.28, 0.42, 0.78, 0.92)
            fx_emit(out, "fx_web", (0, -4.5, -13.0), (0, 0, 0), tk, (1.75 * max(0.15, sweep_t), 0.22, 0.28))
            fx_emit(out, "fx_venom_sac", (-9.0 + 18.0 * sweep_t, -4.5, -13.0), (0, u * 300, 0), 0.78 * tk)
    elif small and cid == "r":
        # 凝毒化茧（蛇女石化凝视）：后足深蓄高昂前足，向前扇形爆发石化毒雾（无幼蛛孵化）
        coil_r = pulse(u, 0, 0.24, 0.36)
        gaze = window(u, 0.28, 0.42, 0.72, 0.92)
        pitch += 12.0 * coil_r - 28.0 * gaze
        y += 1.6 * coil_r - 3.2 * gaze
        reach = 1.65 * gaze
        rear = 0.65 * gaze
        curl += 28.0 * coil_r - 14.0 * gaze
        pump += 0.38 * coil_r + 0.32 * gaze
        spread, open_jaw, clamp_j = 1.35 * gaze, 1.45 * gaze, 0.35 * pulse(u, 0.68, 0.78, 0.94)
        if 0.32 <= u <= 0.90:
            gk = window(u, 0.32, 0.44, 0.74, 0.90)
            fx_emit(out, "fx_flash_jade", (0, -7.5, -12.0), (0, u * 360, 0), 1.45 * gk)
            fx_emit(out, "fx_burst", (0, -6.5, -15.0), (0, -u * 300, 0), 1.35 * pulse(u, 0.34, 0.48, 0.76))
            fx_emit(out, "fx_web", (0, -1.5, -14.0), (14, 0, 0), gk, (1.45, 0.45, 1.35))
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        pitch, z, curl = -12.0 * snap, 2.8 * snap, -14.0 * snap
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 3.0 * u) * env
        roll, yaw, spread = 10.0 * sw, 14.0 * sw, 0.6 * env
    elif cid == "death":
        fall_d = death_progress(u)
        roll, y, fold, curl = 175.0 * fall_d, 1.2 * fall_d, 1.4 * fall_d, -18.0 * fall_d
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        roll, y, fold, curl = 175.0 * fall_d, 1.2 * fall_d, 1.4 * fall_d, -18.0 * fall_d
    elif cid == "recall":
        rv = window(u, 0.14, 0.34, 0.70, 0.90)
        y -= 6.5 * rv
        yaw += 360.0 * smooth(clamp((u - 0.18) / 0.60))
        fold = 0.8 * rv
        if 0.16 <= u <= 0.92:
            rk = "fx_web" if small else "fx_web_band"
            fx_emit(out, rk, (0, -0.4, 0), (0, u * 180, 0), 1.0 * window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        rv = window(u, 0.12, 0.28, 0.68, 0.88)
        pitch, reach, open_jaw, pump = -20.0 * rv, 1.2 * rv, 0.9 * rv, 0.25 * rv
    else:
        raise ValueError(f"{'cave_' if small else ''}spider/{cid}")

    shift = _mul((x, y, z), heft)
    m = _matrix((pitch, yaw, roll))
    out["body"] = [pitch, yaw, roll, *shift]
    out["head"] = [nod, look, tilt]
    out["abdomen"] = [curl, fan, -roll * 0.65, 0, 0, 0, 1.0 + pump * 0.72, 1.0 + pump, max(0.5, 1.0 - 0.26 * pump)]
    if "spinnerets" in bones:
        out["spinnerets"] = [-curl * 0.42, -fan * 0.4, roll * 0.55]
    if small and "venom_sac" in bones:
        out["venom_sac"] = [0, 0, 0, 0, 0, 0, 1.0 + 0.68 * pump, 1.0 + 0.86 * pump, 1.0 + 0.55 * pump]
    for side, sign in (("left", 1), ("right", -1)):
        twitch = sin(3.0 * wave + sign * 0.4)
        if f"spinneret_{sign}" in bones:
            out[f"spinneret_{sign}"] = [-7.0 * open_jaw, sign * 42.0 * pump, 0]
        if f"jaw_{side}" in bones:
            out[f"jaw_{side}"] = [-20.0 * open_jaw + 9.0 * clamp_j, sign * (-24.0 * open_jaw + 22.0 * clamp_j), 0]
        if f"palp_{side}" in bones:
            out[f"palp_{side}"] = [8.0 * twitch + 19.0 * open_jaw, -7.0 * sign * twitch, sign * 14.0 * (reach - clamp_j)]
        for i in range(4):
            key = f"{side}_{i}"
            if f"leg_{key}" not in bones:
                continue
            if fall_d > 0.0:
                out[f"leg_{key}"] = [0.0, sign * (12.0 - 8.0 * i) * fall_d, sign * 46.0 * fall_d]
                out[f"knee_{key}"] = [0.0, 0.0, sign * 58.0 * fall_d]
                if f"claw_{key}" in bones:
                    out[f"claw_{key}"] = [0.0, 0.0, sign * 24.0 * fall_d]
                continue
            front = (1.0, 0.35, 0.0, 0.0)[i]
            back = (0.0, 0.0, 0.3, 1.0)[i]
            bias = (i - 1.5) / 1.5
            dx = sign * (1.8 * spread - 1.5 * fold - 1.5 * spring + front * sweep * 1.5 * sign)
            lift = front * (4.3 * reach + 2.9 * recoil) + back * 3.6 * rear + spring * 4.2
            dz = front * (-3.2 * reach + 2.3 * recoil) + bias * (1.6 * spread + 1.3 * spring) + shift[2] * spring
            if moving or sneak > 0.0:
                p_ph = u if moving else 2.0 * u
                drift, step = _stride(p_ph + (0.5 if sign < 0 else 0.0) + i * 0.46)
                mix_k = min(1.15, move_k) if moving else sneak
                lift += mix_k * 2.7 * step
                dz += mix_k * 4.5 * drift
                dx += sign * step * mix_k * 0.78
            elif cid == "idle" and i == 0:
                probe = pulse(u, 0.05, 0.17, 0.26) if sign > 0 else pulse(u, 0.54, 0.68, 0.82)
                lift += 1.4 * probe
                dz -= 1.35 * probe
            _plant(out, bones, key, m, shift, _mul((dx, -lift, dz), heft))
            if f"claw_{key}" in bones:
                out[f"claw_{key}"] = [-7.0 * lift, sign * 4.0 * lift, 0.0]
    return {k: v for k, v in out.items() if k in bones}


# ===========================================================================
# 51 ENDERMITE & 52 SILVERFISH (末影螨 & 蠹虫)
# ===========================================================================
def _bug_states(mite: bool) -> tuple[list[tuple], set[str], dict[str, str]]:
    if mite:
        st = [
            ("idle", "待机与虚空", "虚空虫息 · 七节轻蠕", 2.4, "七节紫晶虫体沿脊线轻柔 S 形蠕动，前足交替轻探。", -1, "0.6 前探|1.7 脊波传尾"),
            ("move", "蠕动步态", "多足波浪疾爬", 0.62, "七节体节波浪前行，十条步足后推前引连绵不绝。", -1, "0.0 波形起头|0.31 波达尾节"),
            ("attack", "裂晶双颚与蚀甲", "普攻 · 裂晶双颚", 0.54, "头节蓄缩后疾弹前探，双颚利剪咬碎护甲。", 0.22, "0.09 蓄缩|0.22 裂晶咬合|0.42 回弹"),
            ("q", "寄生技能", "二段裂甲齿", 0.82, "虫体蓄成紧绷 S 弯后横扫连咬两口，大幅削减护甲。", 0.34, "0.14 S弯蓄势|0.34 一段裂甲咬|0.60 二段回咬"),
            ("w", "寄生技能", "虚空钻躯寄生", 0.96, "凯隐大招式纵身弹射、空中蜷缩成虚空钻头附着敌人身上连咬！", 0.38, "0.14 压躯|0.38 飞跃钻躯寄生|0.72 附着蜷咬"),
            ("e", "寄生技能", "折射寄生针", 0.92, "后节紧抓地面、前节昂首蓄晶，射出在敌群间弹射两次的虚空针！", 0.38, "0.16 昂首蓄针|0.38 射出折射针|0.72 后坐"),
            ("r", "寄生技能", "终末寄噬", 1.15, "劫瞬闪式化作紫弧钩绕目标身后，爆发处决级虚空撕咬！", 0.46, "0.18 虚空折跃|0.46 绕背终末寄噬|0.86 回正"),
            ("ready", "待机与虚空", "裂甲戒备", 1.9, "昂起前节大张双颚、脊冠竖立随时暴起。", -1, "0.48 昂节|1.42 蓄势"),
            ("inspect", "待机与虚空", "竖冠磨颚", 2.3, "七片虚空脊冠依次亮起波浪抖动，双颚发出清脆咔嗒。", 1.05, "0.48 竖冠|1.05 磨颚|1.90 平伏"),
            ("walk", "蠕动步态", "潜爬缓蠕", 1.05, "减速时缓慢贴地 S 形蠕行。", -1, "0.0 左弯|0.525 右弯"),
            ("sprint", "蠕动步态", "虚空疯窜", 0.46, "高频急扭如紫电贴地飞窜。", -1, "0.0 急扭|0.23 反甩"),
            ("attack2", "裂晶双颚与蚀甲", "普攻 · 甩节反咬", 0.54, "反向甩动前节迅猛补咬。", 0.22, "0.09 反拧|0.22 补咬|0.42 回稳"),
            ("crit", "裂晶双颚与蚀甲", "暴击 · 蚀甲重噬", 0.78, "全节压缩如弹簧弹射重噬，击碎决斗破绽。", 0.32, "0.14 压缩|0.32 暴击蚀甲|0.62 落稳"),
            ("passive_armor", "裂晶双颚与蚀甲", "蚀甲 · 破绽回血", 0.88, "击中贴墙或破绽目标时虚空紫光回流吸甲回血。", 0.36, "0.16 锁定破绽|0.36 蚀甲吸能|0.72 回稳"),
            ("w_parasite", "寄生技能", "钻躯寄生 · 宿体连咬", 0.90, "附着在宿主身上时高悬蜷躯持续啃咬削甲循环态。", -1, "0.0 宿主咬一|0.45 宿主咬二"),
            ("w_eject", "寄生技能", "钻躯寄生 · 破体弹射", 0.86, "二段施放破体后空翻弹离宿主并稳稳落地。", 0.34, "0.12 蓄弹|0.34 破体空翻|0.70 落地"),
            ("hurt", "反应与个性", "受击 · 蜷节弹退", 0.54, "受击瞬间缩成紧弓弹退，脊冠惊炸。", 0.12, "0.12 缩退|0.34 舒展"),
            ("stun", "反应与个性", "眩晕 · 扭曲翻滚", 1.65, "七节虫躯失去协调左右翻扭。", 0.24, "0.22 失衡|1.20 回稳"),
            ("death", "反应与个性", "阵亡 · 蜷卷熄灭", 1.80, "抽搐后翻仰蜷卷成一团，脊冠暗淡静止。", 1.10, "0.36 抽搐|1.10 翻卷静止|1.64 静止"),
            ("respawn", "反应与个性", "复生 · 虚空舒展跃起", 1.75, "接续阵亡末帧，紫光涌过七节翻身舒展跃立。", 0.96, "0.38 充能|0.96 翻身舒展|1.54 稳立"),
            ("recall", "反应与个性", "回城 · 虚空旋钻", 2.90, "首尾相衔盘旋升起，钻入虚空裂隙归返。", 1.45, "0.55 盘旋|1.45 虚空钻升|2.45 落稳"),
            ("taunt", "反应与个性", "挑衅 · 立身振冠", 2.10, "前四节高高昂立如眼镜蛇，剧烈抖动虚空脊冠嘶鸣。", 0.98, "0.44 昂立|0.98 振冠嘶鸣|1.76 落回"),
        ]
        return st, {"idle", "ready", "walk", "move", "sprint", "w_parasite"}, {"w_parasite": "w", "w_eject": "w", "passive_armor": "passive"}
    # silverfish (52)
    st = [
        ("idle", "待机与潜石", "扁石蠕息 · 触角探岩", 2.6, "扁平石灰色体节贴地波浪呼吸，双长触角与三尾须轻探石隙。", -1, "0.65 触角探路|1.85 尾须轻摆"),
        ("move", "遁地与潜行", "贴石蛇行", 0.66, "紧贴地面的极快蛇形波动滑行，几乎无垂直起伏。", -1, "0.0 左蛇行|0.33 右蛇行"),
        ("attack", "碎石颚与潜壳", "普攻 · 碎石颚迅啃", 0.58, "扁头低伏疾冲啃咬，碎石双颚清脆合拢。", 0.24, "0.10 蓄缩|0.24 碎石啃咬|0.44 回稳"),
        ("q", "蛀石技能", "破土碎颚", 0.92, "雷克塞破土式从潜地骤然旋身破土击飞，或潜地吐出钻地碎石弹。", 0.36, "0.14 潜地蓄势|0.36 破土旋身击飞|0.72 落定"),
        ("w", "蛀石技能", "蛀石暗道", 1.15, "低头高频钻动岩层，凿通直达墙体另一侧的成对双向穿墙暗道。", 0.48, "0.18 埋首钻岩|0.48 暗道双口贯通|0.88 探出"),
        ("e", "蛀石技能", "蛀空塌方", 1.05, "蛀空前方石层底面，延迟塌陷碎石并对蚀灵目标触发眩晕。", 0.44, "0.18 契入岩下|0.44 塌方震碎|0.82 回平"),
        ("r", "蛀石技能", "地脉崩裂", 1.35, "自尾至首传出强烈震波，砸首震开狭长地脉断层引爆目标资源空洞。", 0.56, "0.24 尾起地波|0.56 砸首裂开地脉|1.04 余震"),
        ("ready", "待机与潜石", "伏岩戒备", 2.0, "体节压扁几乎贴合石面，双触角紧锁前方。", -1, "0.5 贴地|1.5 探须"),
        ("inspect", "待机与潜石", "嗅石抖须", 2.4, "左右轻甩长触角与三根尾须探查岩层薄弱处。", 1.10, "0.52 探左岩|1.25 探右岩|1.98 回正"),
        ("walk", "遁地与潜行", "潜壳缓滑", 1.10, "减速或伪装潜行时的极低姿缓慢贴石滑行。", -1, "0.0 缓左|0.55 缓右"),
        ("sprint", "遁地与潜行", "蛀石疾窜", 0.48, "高速追击或潜行加速时的极速高频扭摆疾窜。", -1, "0.0 疾扭|0.24 反摆"),
        ("burrow_idle", "遁地与潜行", "潜壳伏击 · 遁石伪装", 1.40, "钻入半岩层只露背脊关节光与触角的雷克塞潜地循环姿。", -1, "0.0 遁石潜伏|0.70 触角雷达"),
        ("attack2", "碎石颚与潜壳", "普攻 · 反手碎岩咬", 0.58, "反向甩头咬击，连贯啃蚀石甲。", 0.24, "0.10 反蓄|0.24 反咬|0.44 回稳"),
        ("crit", "碎石颚与潜壳", "暴击 · 崩石重啃", 0.80, "前节高扬再狠砸重啃，溅开碎石火花。", 0.34, "0.14 扬头|0.34 崩石暴击|0.64 落稳"),
        ("passive_hide", "碎石颚与潜壳", "潜壳伏击 · 破隐沉默", 0.92, "从潜石伪装态破岩而出直咬敌喉触发沉默。", 0.38, "0.14 潜石积势|0.38 破隐沉默咬|0.74 落定"),
        ("hurt", "反应与个性", "受击 · 惊缩弹滑", 0.56, "扁躯受击剧烈弓起滑退，触角向后贴伏。", 0.12, "0.12 弓退|0.36 回平"),
        ("stun", "反应与个性", "眩晕 · 扭身打结", 1.70, "体节失控大弧度左右扭曲晃动。", 0.26, "0.24 失衡|1.24 回稳"),
        ("death", "反应与个性", "阵亡 · 翻腹僵直", 1.85, "侧翻露腹、七节石壳僵硬微弓静止。", 1.12, "0.36 侧翻|1.12 僵直落定|1.68 静止"),
        ("respawn", "反应与个性", "复生 · 破石翻起", 1.80, "接续阵亡末帧，体节波浪一抖翻正破石归位。", 0.98, "0.38 抖节|0.98 翻正归位|1.58 稳立"),
        ("recall", "反应与个性", "回城 · 钻岩归穴", 3.00, "原地旋转钻入石漩，在双暗道石光中归巢。", 1.50, "0.58 钻旋|1.50 遁入石漩|2.50 探出"),
        ("taunt", "反应与个性", "挑衅 · 翘尾嗑石", 2.15, "昂起扁头敲击地面并剧烈扇动三根尾须挑衅。", 1.00, "0.45 嗑石|1.00 扇尾示威|1.78 回平"),
    ]
    return st, {"idle", "ready", "walk", "move", "sprint", "burrow_idle"}, {"burrow_idle": "hide", "passive_hide": "hide"}


def _bug_equip(mite: bool, bones: dict) -> None:
    if mite:
        add_flash(bones, "fx_flash_void", "#ffd9ff", "#a43ef2cc", radius=2.6, parent="root")
        add_burst(bones, "fx_burst", "#ffe0ff", "#8d2ce0cc", radius=4.2, parent="root")
        add_beam(bones, "fx_needle", "#f5c7ff", "#9a34f0cc", length=20.0, width=1.1, parent="root")
        add_slash(bones, "fx_void_slash", "#f8c7ff", "#902ce0cc", span=12.0, parent="root")
    else:
        add_burst(bones, "fx_burst", "#e6ecf0", "#8c9aa6cc", radius=4.4, parent="root")
        add_ring(bones, "fx_portal_a", "#9ce8ffcc", "#4e6478cc", radius=6.8, segs=8, thick=1.0, height=0.6, parent="root")
        add_ring(bones, "fx_portal_b", "#9ce8ffcc", "#4e6478cc", radius=6.8, segs=8, thick=1.0, height=0.6, parent="root")
        add_pillar(bones, "fx_masonry", "#7e8a94", "#b4c2cc", width=5.6, height=6.5, parent="root")
        add_beam(bones, "fx_fault", "#d2dee6", "#667480cc", length=24.0, width=3.4, parent="root")


def _bug_pose(mite: bool, bones: dict, cid: str, sec: float, dur: float, u: float) -> dict:
    out: dict = {}
    init_fx(bones, out)
    is_loop = cid in ("idle", "ready", "walk", "move", "sprint", "w_parasite", "burrow_idle")
    moving = cid in ("walk", "move", "sprint")
    move_k = 0.65 if cid == "walk" else 1.38 if cid == "sprint" else 1.0 if moving else 0.0
    wave = tau * u if is_loop else 0.0
    pre, hit, trail = pulse(u, 0, 0.24, 0.40), pulse(u, 0.26, 0.42, 0.68), pulse(u, 0.42, 0.62, 0.96)
    gape = pinch = dig = tuck = spray = leap = fall_d = burrow_depth = 0.0
    head = [2.0 * sin(wave), 6.0 * sin(wave), 3.0 * sin(2.0 * wave)]

    if cid == "idle":
        pass
    elif cid == "ready":
        gape, spray = 0.45, 0.35
        head = [-12.0, 0, 0]
    elif cid == "inspect":
        m = window(u, 0.14, 0.30, 0.68, 0.86)
        head = [-8.0 * m, 22.0 * sin(tau * 1.5 * u) * m, 8.0 * m]
        spray = 0.6 * m
    elif cid == "burrow_idle":
        # 潜石地听：深潜岩表仅露背脊滑行，触角呈声呐雷达左右扫动
        burrow_depth = 3.2
        spray = 0.25 + 0.15 * sin(2.0 * wave)
        head = [-18.0, 24.0 * sin(wave), 0]
    elif cid == "w_parasite":
        leap = 1.0
        tuck = 0.9
        gape = 0.5 + 0.4 * sin(2.0 * wave)
        pinch = max(0.0, -sin(2.0 * wave))
        head = [-14.0 + 16.0 * pinch, 10.0 * sin(wave), 0]
    elif moving:
        pass
    elif cid in ("attack", "attack2", "crit", "passive_armor", "passive_hide"):
        sgn = -1.0 if cid == "attack2" else 1.0
        pwr = 1.35 if cid in ("crit", "passive_armor", "passive_hide") else 1.0
        gape, pinch = pre * pwr, hit * pwr
        if cid == "passive_hide":
            burrow_depth = 2.6 * (1.0 - ramp(u, 0.14, 0.34))
        head = [-14.0 * pre + 10.0 * hit, sgn * (9.0 if mite else -9.0) * (pre - hit), 7.0 * hit]
        if pwr > 1.1 and 0.30 <= u <= 0.72:
            fk = "fx_flash_void" if mite else "fx_burst"
            fx_emit(out, fk, (0, -4.5, -10.0), (0, u * 260, 0), 1.0 * pulse(u, 0.30, 0.42, 0.72))
    elif cid == "q":
        gape, pinch, spray = pre + 0.3 * trail, hit, 0.75 * pre
        if not mite:
            burrow_depth = 2.2 * (1.0 - ramp(u, 0.12, 0.32))
        head = [-17.0 * pre + 10.0 * hit, 20.0 * pre - 14.0 * hit + 6.0 * trail, -10.0 * pre + 8.0 * hit]
        if 0.30 <= u <= 0.70:
            fx_emit(out, "fx_burst", (0, -4.0, -10.0), (0, u * 240, 0), 0.95 * pulse(u, 0.30, 0.42, 0.70))
    elif cid in ("w", "w_eject") and mite:
        leap = arc(u, 0.16, 0.68)
        gape, pinch, tuck = pre + 0.35 * trail, hit, leap
        head = [-18.0 * pre + 18.0 * hit, 12.0 * hit - 9.0 * trail, 6.0 * hit]
        if 0.24 <= u <= 0.76:
            fx_emit(out, "fx_flash_void", (0, -9.0, -6.0), (0, u * 300, 0), 1.05 * leap)
    elif cid == "w":
        dig = pulse(u, 0.14, 0.46, 0.86)
        burrow_depth = 2.0 * dig
        gape, pinch = 0.65 * pre, dig
        head = [14.0 * dig - 16.0 * trail, 10.0 * dig * sin(3.0 * tau * u), 10.0 * dig * cos(3.0 * tau * u)]
        if 0.24 <= u <= 0.94:
            pk = window(u, 0.24, 0.40, 0.80, 0.94)
            fx_emit(out, "fx_portal_a", (0, -0.4, 2.0), (0, u * 180, 0), pk)
            fx_emit(out, "fx_portal_b", (0, -0.4, -18.0), (0, -u * 180, 0), pk)
    elif cid == "e" and mite:
        spray, gape, pinch = pre + hit, 0.3 * pre + 0.95 * hit, trail
        head = [-8.0 * pre + 12.0 * hit - 14.0 * trail, -6.0 * pre, 0]
        if 0.32 <= u <= 0.82:
            ft = (u - 0.32) / 0.50
            fx_emit(out, "fx_needle", (sin(tau * ft) * 4.5, -5.5, -8.0 - 16.0 * ft), (0, 22.0 * cos(tau * ft), 0),
                    1.0 * window(u, 0.32, 0.40, 0.74, 0.82))
    elif cid == "e":
        dig, gape, pinch, spray = pre, hit, trail, hit
        head = [7.0 * pre - 26.0 * hit - 5.0 * trail, -4.0 * pre, 0]
        if 0.34 <= u <= 0.86:
            mk = window(u, 0.34, 0.46, 0.72, 0.86)
            fx_emit(out, "fx_masonry", (0, -1.0 - 6.0 * arc(u, 0.34, 0.74), -13.0), (14.0 * mk, u * 120, 0), mk)
    elif cid == "r" and mite:
        leap = arc(u, 0.20, 0.60)
        tuck, spray, gape, pinch = pre + leap * 0.6, hit, pre, hit
        head = [-14.0 * pre + 9.0 * hit, -26.0 * pre + 25.0 * hit - 6.0 * trail, 12.0 * hit]
        if 0.30 <= u <= 0.80:
            fx_emit(out, "fx_void_slash", (0, -6.0, -12.0), (12, 0, 24), 1.25 * pulse(u, 0.30, 0.44, 0.80))
            fx_emit(out, "fx_burst", (0, -6.0, -12.0), (0, u * 280, 0), 1.15 * pulse(u, 0.34, 0.46, 0.68))
    elif cid == "r":
        spray, gape, pinch = pre + 0.55 * hit, pre, hit
        head = [-15.0 * pre + 8.0 * hit, 0, -5.0 * trail]
        if 0.36 <= u <= 0.92:
            fk = window(u, 0.36, 0.48, 0.78, 0.92)
            fx_emit(out, "fx_fault", (0, -0.8, -6.0), (0, 0, 0), fk, (1.1, 0.6, 1.25))
            fx_emit(out, "fx_burst", (0, -3.5, -14.0), (0, u * 220, 0), 1.15 * pulse(u, 0.38, 0.48, 0.70))
    elif cid == "hurt":
        snap = pulse(u, 0, 0.22, 0.58)
        spray, gape = snap, snap
        head = [-18.0 * snap, 12.0 * snap, 0]
    elif cid == "stun":
        env = envelope_seam(u, 0.14)
        sw = sin(tau * 3.0 * u) * env
        head = [10.0 * env, 24.0 * sw, 14.0 * sw]
    elif cid == "death":
        fall_d = death_progress(u)
        head = [18.0 * fall_d, 14.0 * fall_d, 150.0 * fall_d]
    elif cid == "respawn":
        fall_d = respawn_progress(u)
        head = [18.0 * fall_d, 14.0 * fall_d, 150.0 * fall_d]
    elif cid == "recall":
        rv = window(u, 0.14, 0.34, 0.70, 0.90)
        head = [-14.0 * rv, 18.0 * sin(tau * 2.0 * u) * rv, 0]
        if 0.16 <= u <= 0.92 and not mite:
            fx_emit(out, "fx_portal_a", (0, -0.4, 0), (0, u * 240, 0), window(u, 0.16, 0.30, 0.78, 0.92))
        elif 0.16 <= u <= 0.92:
            fx_emit(out, "fx_flash_void", (0, -8.0, 0), (0, u * 300, 0), window(u, 0.16, 0.30, 0.78, 0.92))
    elif cid == "taunt":
        rv = window(u, 0.14, 0.30, 0.68, 0.88)
        spray, gape = 1.2 * rv, 0.9 * rv
        head = [-26.0 * rv, 16.0 * sin(tau * 3.0 * u) * rv, 0]
    else:
        raise ValueError(f"{'endermite' if mite else 'silverfish'}/{cid}")

    if "head" in bones:
        out["head"] = head

    def displacement(i: int):
        rear = i / 6.0
        nose = 1.0 - rear
        ripple = sin(wave - i * 0.86)
        x = (0.76 * move_k if moving else 0.32) * ripple
        y = (0.25 * move_k if moving else 0.14) * sin(2.0 * wave - i * 0.93) + burrow_depth
        z = (0.18 * move_k if moving else 0.06) * cos(wave - i * 1.3)
        roll = (4.8 * move_k if moving else 2.6) * sin(wave - i * 0.8)
        if cid == "w_parasite":
            return (1.2 * sin(i * 0.7 + wave), -5.5 + 1.2 * cos(i * 0.6), -1.2), 14.0 * sin(wave)
        if cid in ("death", "respawn"):
            return (1.2 * sin(i * 0.5) * fall_d, 0.4 * fall_d, -0.8 * rear * fall_d), 165.0 * fall_d
        if cid == "recall":
            rv = window(u, 0.14, 0.34, 0.70, 0.90)
            return (2.2 * sin(tau * 2.0 * u - i * 0.6) * rv, (-5.5 if mite else -1.5) * rv, 0.0), 18.0 * rv
        if cid == "taunt":
            rv = window(u, 0.14, 0.30, 0.68, 0.88)
            return (0.8 * sin(tau * 3.0 * u - i * 0.5) * rv, -4.5 * nose * nose * rv, 0.0), 8.0 * sin(tau * 3.0 * u) * rv
        if is_loop:
            return (x, y, z), roll
        lag = i * 0.030
        p_l = pulse(u - lag, 0.0, 0.235, 0.415)
        s_l = pulse(u - lag, 0.27, 0.42, 0.65)
        r_l = pulse(u - lag, 0.42, 0.63, 0.84)
        z += nose * (1.1 * p_l - 2.1 * s_l + 0.35 * r_l)
        if cid in ("attack", "attack2", "crit", "passive_armor", "passive_hide"):
            x += (0.72 if mite else -0.62) * (p_l - s_l)
            y += nose * (-1.35 * p_l + (0.65 if mite else -0.30) * s_l)
            roll += 7.0 * (p_l - s_l)
        elif cid == "q":
            x += (2.1 if mite else 2.8) * cos(i * 0.54) * (p_l - s_l + 0.37 * r_l)
            y -= (1.35 * p_l + 0.65 * s_l) * nose
            roll += (15.0 if mite else 10.0) * (p_l - s_l)
        elif cid in ("w", "w_eject") and mite:
            y += 0.95 * p_l - 5.2 * leap * (1.0 - 0.4 * rear) - 1.5 * s_l
            z += -1.9 * leap
            x += 1.55 * sin(i * 0.65 - 1.0) * leap
            roll += (360.0 * smooth(clamp((u - 0.20) / 0.48)) if cid == "w_eject" else 13.0 * s_l)
        elif cid == "w":
            x += 1.75 * dig * sin(i * 1.03 - 2.0 * tau * u)
            roll += 14.0 * dig * cos(i * 1.04 - 2.0 * tau * u)
        elif cid == "e" and mite:
            y += -2.1 * p_l * nose + 0.37 * s_l - 1.2 * r_l
        elif cid == "e":
            y += nose * nose * (0.74 * p_l - 4.4 * s_l + 0.38 * r_l)
        elif cid == "r" and mite:
            x += 3.1 * (pre - hit) * cos(i * 0.5)
            y += 1.35 * pre - 2.4 * leap - 1.4 * s_l
            roll += -17.0 * p_l + 24.0 * s_l
        elif cid == "r":
            raise_at = 0.29 - i * 0.031
            lf = pulse(u, raise_at - 0.14, raise_at, raise_at + 0.15)
            y += -(3.6 + nose * 0.65) * lf + (0.94 - 1.55 * nose) * s_l
        elif cid == "hurt":
            y += -1.6 * sin(pi * rear) * pulse(u, 0, 0.22, 0.58)
            z += 2.2 * pulse(u, 0, 0.22, 0.58)
        elif cid == "stun":
            env = envelope_seam(u, 0.14)
            x += 1.8 * sin(tau * 3.0 * u - i * 0.7) * env
            roll += 16.0 * sin(tau * 3.0 * u - i * 0.7) * env
        return (x, y, z), roll

    offsets = [bones[f"segment_{i}"]["offset"] for i in range(7)]
    shifts, rolls = zip(*(displacement(i) for i in range(7)))
    rest, current, frames = [offsets[0]], [_add(offsets[0], shifts[0])], []
    for i in range(1, 7):
        rest.append(_add(rest[-1], offsets[i]))
        aim = _sub(_add(rest[i], shifts[i]), current[-1])
        current.append(_add(current[-1], _mul(_unit(aim), hypot(*offsets[i]))))
    for i in range(7):
        d = _sub(current[min(6, i + 1)], current[max(0, i - 1)])
        d0 = _sub(rest[min(6, i + 1)], rest[max(0, i - 1)])
        frames.append(_matrix((degrees(atan2(d0[1], d0[2]) - atan2(d[1], d[2])), degrees(atan2(d[0], d[2])), rolls[i])))
        key = f"segment_{i}"
        if i == 0:
            out[key] = [*_angles(frames[i]), *shifts[i]]
        else:
            offset = _turn(_inverse(frames[i - 1]), _sub(current[i], current[i - 1]))
            out[key] = [*_angles(_relative(frames[i - 1], frames[i])), *_sub(offset, offsets[i])]
        if f"crest_{i}" in bones:
            flare = pulse(u - i * 0.031, 0.20, 0.42, 0.72) if not is_loop else 0.0
            out[f"crest_{i}"] = [2.5 * sin(wave - 0.71 * i) + 14.0 * flare + 9.0 * spray - 9.0 * tuck, 0.0, 0.0]
    for side, sign in (("left", 1), ("right", -1)):
        if f"jaw_{side}" in bones:
            out[f"jaw_{side}"] = [-15.0 * gape + 8.0 * pinch, sign * (-24.0 * gape + 15.0 * pinch), -9.0 * sign * gape]
        if f"antenna_{side}" in bones:
            out[f"antenna_{side}"] = [10.0 * sin(2.0 * wave + sign * 0.6) - 20.0 * dig + 11.0 * gape,
                                      sign * (13.0 * sin(wave) + 21.0 * tuck - 19.0 * spray), 5.0 * sign * sin(3.0 * wave)]
        if f"tail_{side}" in bones:
            out[f"tail_{side}"] = [6.0 * sin(wave - 1.0) - 8.0 * dig + 13.0 * spray, sign * (7.0 * sin(2.0 * wave) + 22.0 * spray), 0]
        for j, i in enumerate((0, 1, 2, 4, 5)):
            key = f"{side}_{j}"
            if f"leg_{key}" not in bones:
                continue
            if fall_d > 0.0:
                out[f"leg_{key}"] = [0, 0, sign * 42.0 * fall_d]
                out[f"knee_{key}"] = [0, 0, sign * 48.0 * fall_d]
                continue
            lead = (1.0 - j / 4.0) ** 2
            step = lift = side_step = 0.0
            if moving:
                dz_s, sw_s = _stride(u + i * 0.215 + (0.5 if sign < 0 else 0.0))
                step = 2.95 * dz_s * min(1.15, move_k)
                lift = (2.2 if mite else 1.52) * sw_s * min(1.15, move_k)
                side_step = 0.58 * sw_s
            elif cid == "idle":
                probe = pulse(u, 0.09, 0.19, 0.30) if sign > 0 else pulse(u, 0.61, 0.72, 0.89)
                lift = lead * probe
                step = -0.65 * lift
            else:
                dx_c, dy_c, dz_c = _sub(current[i], rest[i])
                paw = max(0.0, sin(3.0 * tau * u + sign * 1.57)) ** 2
                lift = max(0.0, -0.85 * dy_c) * lead + 0.88 * lead * pre + dig * paw * 1.85 + leap * (3.2 + 1.3 * lead)
                step = dz_c * (0.68 * lead + 0.32 * leap) + lead * dig * 2.1 * cos(3.0 * tau * u + sign * 1.57)
                side_step = sign * dx_c * 0.43 + spray * 0.66 - tuck * 1.33
            _plant(out, bones, key, frames[i], _sub(current[i], rest[i]), (sign * side_step, -lift, step))
    if "tail_center" in bones:
        out["tail_center"] = [9.0 * sin(wave - 1.3) + 23.0 * spray - 14.0 * tuck, 8.0 * cos(wave), 0]
    return {k: v for k, v in out.items() if k in bones}


# ===========================================================================
# Module interface for pipeline.py
# ===========================================================================
def viewing_order(rig_id: str) -> list[str]:
    if rig_id == "spider":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint", "climb_wall",
            "attack", "attack2", "crit", "passive_ambush",
            "q", "w", "e", "e_swap", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "cave_spider":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint",
            "attack", "attack2", "crit", "passive_poison",
            "q", "q_second", "w", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    if rig_id == "endermite":
        return [
            "idle", "ready", "inspect", "walk", "move", "sprint",
            "attack", "attack2", "crit", "passive_armor",
            "q", "w", "w_parasite", "w_eject", "e", "r",
            "hurt", "stun", "death", "respawn", "recall", "taunt",
        ]
    return [
        "idle", "ready", "inspect", "walk", "move", "sprint", "burrow_idle",
        "attack", "attack2", "crit", "passive_hide",
        "q", "w", "e", "r",
        "hurt", "stun", "death", "respawn", "recall", "taunt",
    ]


def chains(rig_id: str) -> list[list[str]]:
    if rig_id == "endermite":
        return [["death", "respawn"], ["w", "w_parasite", "w_eject"]]
    if rig_id == "silverfish":
        return [["death", "respawn"], ["burrow_idle", "q"]]
    if rig_id == "spider":
        return [["death", "respawn"], ["e", "e_swap"]]
    return [["death", "respawn"]]


def build_rig(rig_id: str) -> dict:
    if rig_id in ("spider", "cave_spider"):
        small = rig_id == "cave_spider"
        st, loops, sk = _sp_states(small)
        return build_studio_payload(
            rig_id, st, loops,
            _seam_wrap(lambda b: _sp_pose(small, b, "idle", 0, st[0][3], 0),
                       lambda b, c, s, d, u: _sp_pose(small, b, c, s, d, u), loops),
            equip_fn=lambda b: _sp_equip(small, b), skill_map=sk,
        )
    if rig_id in ("endermite", "silverfish"):
        mite = rig_id == "endermite"
        st, loops, sk = _bug_states(mite)
        return build_studio_payload(
            rig_id, st, loops,
            _seam_wrap(lambda b: _bug_pose(mite, b, "idle", 0, st[0][3], 0),
                       lambda b, c, s, d, u: _bug_pose(mite, b, c, s, d, u), loops),
            equip_fn=lambda b: _bug_equip(mite, b), skill_map=sk,
        )
    raise ValueError(rig_id)
