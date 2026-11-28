"""Conservative, pure in-memory final copy/retirement pass for the v9 roster.

Run after v9_roles_a/b/c and rank expansion. This module performs no I/O and
never removes a shared status, a helper skill, or a resource file. The roster
writer owns removal of independent JSON files for retired definitions.
"""

from copy import deepcopy
import re


# Exact old prose only: a newer author revision is never overwritten.
COPY_REPLACEMENTS = (
    (("professions", "warden", "description"),
     "深暗之域的听声重坦。坚守者无需普攻叠层，仅凭感知附近移动目标即可锁定「声纹」，进而以回声听井挡弹、循声索命追猎目标，并蓄起普通受击无法打断的贯岩真伤音爆——唯有踩在羊毛等静音方块上潜行方能避其锋芒。",
     "感知附近移动敌人并叠加声纹的深暗重坦。幽匿听井持续伤敌、叠声纹并致盲，循声索拉回目标，贯岩音爆沿满层声纹目标方向蓄起锥形真伤；潜行或静音地表可避开声纹监听。"),
    (("professions", "cave_spider", "description"),
     "潜伏于废弃矿道的剧毒伏击刺客。洞穴蜘蛛围绕四层「毒伤」展开压迫，敢于消耗生命打出逐层引爆的萃毒噬咬并刷新位移冷却，再借剧毒爆囊封路与成群矿蛛包夹，在满毒时以「破坏」和「重伤」彻底摧垮对手续航。",
     "围绕四层毒伤作战的矿道刺客。萃毒咬引爆毒伤且不耗生命，毒囊与向前推进的毒网封路，潜网疾行在自己的有效毒网中进一步加速；满毒施加破坏与重伤。"),
    (("professions", "slime", "description"),
     "与敌人争抢回血胶团的地形斗士。胶球折墙禁锢，弹床敌我共用，没有护盾。",
     "与敌人争抢回血胶团的地形斗士。弹性重击使普攻击退，压顶跃向落点，弹床沿接触者的移动方向弹出；五裂坠击分出五团凝胶，重复命中追加重压。"),
    (("professions", "guardian", "description"),
     "以持续破抗吸血激光和长直线折光输出的法师；聚焦时可移动引导，彻底无位移、护盾或格挡，怕被贴脸。",
     "以持续破抗吸血激光和多段反射折光输出的法师。聚焦时可移动引导，折光从自身射出并优先朝敌人反射；没有位移、护盾或格挡。"),
    (("professions", "charged_creeper", "description"),
     "沐浴雷霆的过载爆破坦克。相较普通苦力怕，闪电苦力怕拥有更迅猛的蓄怒效率与最高翻倍的蓄力电爆，既能主动泄放怒气换取免控黑盾与弹道格挡硬吃集火，更能在漫长预警后降下按自身最大生命加成的真实伤害十字审判。",
     "以怒气强化雷电爆破的坦克。蓄力电爆最高造成双倍伤害，泄放怒气可净化软控并获得免控黑盾，高压引信强化带最大生命加成的真伤十字审判。"),
    (("buffs", "skeleton_horse_rider_front_guard_v8", "description"),
     "冲锋及落地后1.5秒，只减少来自正前方45%的攻击与技能伤害。",
     "冲锋及落地后1.5秒，来自正面的攻击与技能伤害降低45%；侧面和背面伤害不减免。"),
    (("professions", "skeleton", "skills", "draw", "description"),
     "开启3.5秒速射，攻速提高45%/50%/55%/60%，普通攻击附加12/16/20/24/28点物理伤害。",
     "开启3.5秒速射，攻速提高45%/50%/55%/60%/65%，普通攻击附加12/16/20/24/28点物理伤害。"),
)


# Audited against both Java source sets. These are hero-private retired rules,
# not mechanic/shared keys. A future catalog reference always prevents removal.
RETIRED_PRIVATE_STATUSES = (
    "zombie_scent", "zombie_march", "wither_blight", "wither_eclipse",
    "reef_spines", "reef_steadfast", "echo_stride", "elder_fatigue_060",
    "bee_spent", "chicken_quarry_v6", "chicken_jockey_v8_feather_rush",
    "ravager_momentum_v8",
)

# Deliberately excluded even though the current catalog does not reference them:
# StatusStrip; ArenaSkills; HeroResourceView; V9RoleCRuntime respectively.
RUNTIME_PROTECTED_STATUSES = (
    "bone_notch", "wither_blue_mail_060", "chicken_flock_v6",
    "cave_spider_web_stride_v9",
)

# The A author already retires this skill/status. No global helper pruning is
# safe: attack, shield_absorbed, linked_area and lifecycle helpers are executable.
ALREADY_RETIRED_DEFINITIONS = (
    ("skill", "skeleton", "return_shot_v8"),
    ("status", "skeleton_return_shot_v8"),
    ("profession", "chicken_jockey"),
)


def _strings(value):
    if isinstance(value, str):
        yield value
    elif isinstance(value, dict):
        for key, child in value.items():
            yield str(key)
            yield from _strings(child)
    elif isinstance(value, (list, tuple)):
        for child in value:
            yield from _strings(child)


def _referenced(catalog, status_id):
    """Include keys and namespaced/path references; ignore only its own row."""
    token = re.compile(r"(?<![a-zA-Z0-9_])" + re.escape(status_id) +
                       r"(?![a-zA-Z0-9_])")
    for key, value in catalog.items():
        if key == "buffs":
            value = {k: v for k, v in value.items() if k != status_id}
        if any(token.search(text) for text in _strings(value)):
            return True
    return False


def update(catalog):
    """Return a new catalog; never mutate input or touch runtime/resources."""
    result = deepcopy(catalog)
    for path, old, new in COPY_REPLACEMENTS:
        parent = result
        for key in path[:-1]:
            parent = parent.get(key, {})
        if parent.get(path[-1]) == old:
            parent[path[-1]] = new
    statuses = result.get("buffs", {})
    for status_id in RETIRED_PRIVATE_STATUSES:
        if status_id in statuses and not _referenced(result, status_id):
            del statuses[status_id]
    return result
