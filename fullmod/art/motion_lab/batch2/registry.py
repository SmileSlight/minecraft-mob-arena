"""Master registry for Batch 2's 24 exclusive MobArena heroes (25 rigs including dual-form Ender Dragon)."""
from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
import sys

BATCH2_DIR = Path(__file__).resolve().parent
MOTION_LAB_DIR = BATCH2_DIR.parent
REPO_ROOT = MOTION_LAB_DIR.parents[2]
BUILD_ROOT = REPO_ROOT / "target" / "motionlab" / "batch2"
SHARED_TARGET = REPO_ROOT / "target" / "motionlab"
OUTPUT_ROOT = REPO_ROOT.parent / "outputs" / "MobArena-Motion" / "Batch2"
BPY_PYTHON = REPO_ROOT / "target" / "v15" / "bpy" / "Scripts" / "python.exe"
if not BPY_PYTHON.is_file():
    BPY_PYTHON = Path(sys.executable)
TOOLS_DIR = SHARED_TARGET / "tools"


@dataclass(frozen=True)
class HeroSpec:
    id: str
    index: int            # Original hero numbering in manual (08, 27..37, 41..52)
    folder: str           # Output folder name under Batch2/
    name: str             # Chinese hero display name
    kicker: str           # Studio subtitle kicker
    archetype: str        # Movement/rig family
    style: str            # Style key matching review.html styles map
    tab: int              # Unified Batch 2 hub tab (0, 1, 2)
    module: str           # Batch 2 hero module name under batch2/
    hover: bool           # True for floating/swimming/flying rigs
    lol_ref: str          # Primary LoL animation reference summary
    emblem: str           # SVG path for reel/contact-sheet emblem
    note_hint: str        # Chinese placeholder hint in review note box
    joint_hint: str       # Chinese placeholder hint in bone filter


# Tab 0: 骑乘与四足 (9 heroes)
# Tab 1: 翼行与悬浮 (8 heroes + ender_dragon_grounded)
# Tab 2: 弹性与多足 (7 heroes)
HUB_TABS = [
    "骑乘与四足",
    "翼行与悬浮",
    "弹性与多足",
]

HEROES: tuple[HeroSpec, ...] = (
    # --- Wave 1: Mounted & Riders (2) ---
    HeroSpec(
        "spider_jockey", 8, "SpiderJockey", "蜘蛛骑士", "骑乘射手 · 蛛网猎手",
        "rider", "riders", 0, "heroes_riders", False,
        "伊莉丝蜘蛛形态 + 艾希 / 凯特琳 / 希维尔",
        "M-16 -14Q-2 -18 12 -14M-18 0L18 0M-14 14Q0 18 14 14M-22 -8L-10 0L-22 8M22 -8L10 0L22 8",
        "例如：腾跃落地时蜘蛛步足的展开节奏可以再早 2 帧。",
        "查找骨骼，如蛛腿、弓臂、弓弦、骨盆",
    ),
    HeroSpec(
        "skeleton_horse_rider", 33, "SkeletonHorseRider", "骷髅马骑兵", "亡灵铁骑 · 骨矛冲锋",
        "rider", "riders", 0, "heroes_riders", False,
        "赫卡里姆 + 莉莉娅 / 潘森 / 克烈",
        "M-18 16L18 -18M10 -18H18V-10M-12 6C-6 14 6 14 14 4",
        "例如：外环矛横扫时战马肩颈的倾斜可以更配合矛尖弧线。",
        "查找骨骼，如骨矛、马前腿、马颈、骑手胸腰",
    ),
    # --- Wave 2: Quadrupeds (7) ---
    HeroSpec(
        "camel_husk", 27, "CamelHusk", "骆驼尸壳", "沙海巨驼 · 护驾拦截",
        "quadruped", "riders", 0, "heroes_quadrupeds", False,
        "芮尔 + 瑟庄妮 + 塔姆 + 阿利斯塔",
        "M-20 8Q-10 -14 0 -2Q10 -14 20 8M-14 14H14",
        "例如：天幕坠沙起跳前下蹲缓冲可以再沉半拍。",
        "查找骨骼，如驼颈、前蹄、后蹄、下颌",
    ),
    HeroSpec(
        "hoglin", 28, "Hoglin", "疣猪兽", "赤铜獠牙 · 过肩挑摔",
        "quadruped", "wild", 0, "heroes_quadrupeds", False,
        "瑟庄妮 + 特朗德尔 + 辛吉德 + 奥恩",
        "M-18 -2C-22 -14 -12 -18 -6 -8M18 -2C22 -14 12 -18 6 -8M-10 10H10",
        "例如：过肩挑摔把敌人甩过肩头时头部偏转力度很到位。",
        "查找骨骼，如颈部、下颌、前腿、鼻环",
    ),
    HeroSpec(
        "zoglin", 29, "Zoglin", "僵尸疣猪兽", "败血狂兽 · 疯魔连扑",
        "quadruped", "wild", 0, "heroes_quadrupeds", False,
        "沃里克 + 雷恩加尔 + 斯维因",
        "M-18 -6L-8 6L0 -10L8 6L18 -6M-12 14L12 14",
        "例如：疯魔二连扑两跳之间的落地蓄力帧可以再锐利些。",
        "查找骨骼，如颈部、下颌、前腿、躯干",
    ),
    HeroSpec(
        "killer_rabbit", 30, "KillerRabbit", "杀人兔", "赤瞳裂齿 · 爆发刺客",
        "quadruped", "wild", 0, "heroes_quadrupeds", False,
        "小纳尔 + 雷恩加尔 + 派克 + 奎因 + 伊芙琳",
        "M-10 -4L-16 -22L-4 -8M10 -4L16 -22L4 -8M-12 6L12 18M12 6L-12 18",
        "例如：借势脱兔后空翻时的长耳拖尾非常清晰。",
        "查找骨骼，如耳朵、钢爪、后腿、围巾",
    ),
    HeroSpec(
        "panda", 31, "Panda", "熊猫", "黑白武僧 · 豪劲崩拳",
        "quadruped", "wild", 0, "heroes_quadrupeds", False,
        "瑟提 + 拉莫斯 + 古拉加斯 + 嘉文四世",
        "M0 -18A18 18 0 1 1 0 18A18 18 0 1 1 0 -18M0 -18A9 9 0 0 1 0 0A9 9 0 0 0 0 18",
        "例如：豪劲真伤崩拳的蓄力收拳与重拳轰出很有冲击力。",
        "查找骨骼，如前掌、前肘、太极章、躯干",
    ),
    HeroSpec(
        "ravager", 32, "Ravager", "劫掠兽", "攻城巨兽 · 双角崩山",
        "quadruped", "wild", 0, "heroes_quadrupeds", False,
        "阿利斯塔 + 波比 + 奥恩 + 塞恩",
        "M-20 -16Q-18 4 -6 6M20 -16Q18 4 6 6M-12 14L0 6L12 14",
        "例如：崩山角挑的伸颈前探与双角上挑非常厚重。",
        "查找骨骼，如双角、颈部、下颌、前腿",
    ),
    HeroSpec(
        "zombie_horse", 34, "ZombieHorse", "僵尸马", "磷火铁蹄 · 灵踏破阵",
        "quadruped", "riders", 0, "heroes_quadrupeds", False,
        "莉莉娅 + 赫卡里姆 + 希维尔",
        "M-14 14Q-12 -10 2 -16Q14 -14 16 2M-8 6H12",
        "例如：青焰护灵踏的跃起前蹄重踏弧线很优雅。",
        "查找骨骼，如马颈、前腿、后腿、旗帜",
    ),
    # --- Wave 3: Winged & Dual-Form Ender Dragon (3 heroes, 4 rigs) ---
    HeroSpec(
        "ender_dragon", 35, "EnderDragon", "末影龙", "终界龙皇 · 翱翔态",
        "winged", "flight", 1, "heroes_winged", True,
        "奥瑞利安·索尔 + 希瓦娜魔龙 + 斯莫德 + 加里奥",
        "M-24 -6Q-10 -18 0 -4Q10 -18 24 -6M-20 8L0 -2L20 8M0 -16V18",
        "例如：翱翔振翼的下扑升力与翼尖二次延迟很自然。",
        "查找骨骼，如翼根、翼肘、翼尖、颈部、下颌",
    ),
    HeroSpec(
        "ender_dragon_grounded", 35, "EnderDragon", "末影龙 · 栖落", "终界龙皇 · 栖落态",
        "winged", "flight", 1, "heroes_winged", False,
        "希瓦娜魔龙 + 科加斯 + 加里奥 + 奥瑞利安·索尔",
        "M-22 4L-10 -12L0 0L10 -12L22 4M-14 16H14M0 -16V14",
        "例如：栖落态双晶咆哮时四足抓地与巨翼展开很有霸气。",
        "查找骨骼，如前腿、后腿、翼根、颈部、胸腔",
    ),
    HeroSpec(
        "bee", 36, "Bee", "蜜蜂", "女王蜂卫 · 振翅花蜜",
        "winged", "flight", 1, "heroes_winged", True,
        "悠米 + 克格莫 + 洛 + 米利欧 + 斯卡纳",
        "M-16 -10Q-22 -2 -10 4M16 -10Q22 -2 10 4M0 -14V18M-5 12L0 20L5 12",
        "例如：蜂群女王护巢针 180° 转身扎刺与倒钩展开很利落。",
        "查找骨骼，如前翼根、后翼根、腹部、尾针、王冠",
    ),
    HeroSpec(
        "phantom", 37, "Phantom", "幻翼", "夜幕蝠鲼 · 穿云空袭",
        "winged", "flight", 1, "heroes_winged", True,
        "卑尔维斯 + 艾尼维亚 + 凯隐 + 佐伊 + 斯卡纳 + 库奇",
        "M-24 2Q-12 -16 0 -6Q12 -16 24 2M-10 8L0 18L10 8",
        "例如：夜幕空袭侧滚入航线与展开翼刃俯冲非常有速度感。",
        "查找骨骼，如翼根、翼尖、翼刃、尾节",
    ),
    # --- Wave 4: Hover / Aquatic / Multi-Head (5) ---
    HeroSpec(
        "ghast", 41, "Ghast", "恶魂", "冥泣炮台 · 三声长恸",
        "hover", "spirits", 1, "heroes_hover", True,
        "维克兹 + 克格莫 + 卡尔萨斯 + 丽桑卓 + 泽拉斯",
        "M-14 -14H14V6H-14ZM-10 6V18M0 6V20M10 6V18",
        "例如：三声长恸每发之间的吸气鼓胀与触须后甩层次分明。",
        "查找骨骼，如嘴部、眼睑、触须、鳃",
    ),
    HeroSpec(
        "guardian", 42, "Guardian", "守卫者", "棱晶射眼 · 折光锁链",
        "aquatic", "aquatic", 1, "heroes_hover", True,
        "维克兹 + 卡尔玛 + 拉克丝 + 凯特琳 + 拉莫斯",
        "M0 -18L16 0L0 18L-16 0ZM-6 0A6 6 0 1 0 6 0A6 6 0 1 0 -6 0",
        "例如：棱镜折光三次折射时侧鳍反倾与虹膜追踪很精准。",
        "查找骨骼，如虹膜、尖刺、尾鳍、躯干",
    ),
    HeroSpec(
        "elder_guardian", 43, "ElderGuardian", "远古守卫者", "深海古神 · 神殿礁牢",
        "aquatic", "aquatic", 1, "heroes_hover", True,
        "奥瑞利安·索尔 + 维克兹 + 约里克 + 卡尔玛 + 奥莉安娜",
        "M0 -20L18 -4L12 16H-12L-18 -4ZM-7 -2A7 7 0 1 0 7 -2A7 7 0 1 0 -7 -2",
        "例如：古神挖掘疲劳光的缓慢庄严蓄能与尾鳍摆动很有压迫感。",
        "查找骨骼，如眼睛、虹膜、尖刺、冠饰、尾鳍",
    ),
    HeroSpec(
        "wither", 44, "Wither", "凋零", "三首冥王 · 葬魂合唱",
        "hover", "spirits", 1, "heroes_hover", True,
        "斯维因 + 辛德拉 + 奥莉安娜 + 马尔扎哈",
        "M-18 -10H-8V0H-18ZM-5 -14H5V-2H-5ZM8 -10H18V0H8ZM0 -2V18M-10 8H10",
        "例如：三首齐射时左右副头独立错相张口与星核膨胀很震撼。",
        "查找骨骼，如中央头部、左头、右头、星核、尾节",
    ),
    HeroSpec(
        "zombie_nautilus", 45, "ZombieNautilus", "僵尸鹦鹉螺", "深海重锚 · 螺心回潮",
        "aquatic", "aquatic", 1, "heroes_hover", True,
        "诺提勒斯 + 娜美 + 迦娜 + 黛安娜",
        "M2 -16A16 16 0 1 0 16 4A10 10 0 1 0 -4 2A5 5 0 1 0 4 -2",
        "例如：深海夺命锚抛出与回拽时的内侧触须收卷非常逼真。",
        "查找骨骼，如螺壳、侧鳍、触须、头部",
    ),
    # --- Wave 5: Elastic Cubes & Mechanism Box (3) ---
    HeroSpec(
        "slime", 46, "Slime", "史莱姆", "恒容凝胶 · 五裂弹跳",
        "elastic", "elastic", 2, "heroes_elastic", False,
        "扎克 + 吉格斯",
        "M-14 14Q-18 -14 0 -16Q18 -14 14 14ZM-6 -2H-2M4 -2H8M-4 6H4",
        "例如：起跳拉长与落地压扁的体积守恒和内核滞后很有弹性。",
        "查找骨骼，如躯干、核心、凝胶掌、凝胶气泡",
    ),
    HeroSpec(
        "magma_cube", 47, "MagmaCube", "岩浆怪", "刚性手风琴 · 熔渊火山",
        "elastic", "elastic", 2, "heroes_elastic", False,
        "墨菲特 + 阿利斯塔 + 扎克 + 布隆 + 布兰德",
        "M-16 -14H16V-8H-16ZM-16 -4H16V2H-16ZM-16 6H16V14H-16Z",
        "例如：三连熔岩跃每跳的五层玄武岩板分离与合拢清脆有力。",
        "查找骨骼，如岩层、核心、岩拳、腕甲",
    ),
    HeroSpec(
        "shulker", 48, "Shulker", "潜影贝", "精密甲壳 · 重力倒悬",
        "mechanism", "aquatic", 2, "heroes_elastic", False,
        "奥莉安娜魔偶 + 辛德拉 + 娜美 + 拉莫斯 + 索尔",
        "M-16 -14H16V-2H-16ZM-16 4H16V16H-16ZM-6 1H6",
        "例如：上壳 90° 旋升与同心甲严丝合缝闭合的机械感很强。",
        "查找骨骼，如上壳、下壳、头部、护甲",
    ),
    # --- Wave 6: Arthropods & Segmented Insects (4) ---
    HeroSpec(
        "spider", 49, "Spider", "蜘蛛", "八足暗袭 · 血网天罗",
        "arthropod", "swarm", 2, "heroes_arthropods", False,
        "伊莉丝 + 锤石 + 乐芙兰 + 阿木木",
        "M0 -14A6 6 0 1 0 0 -2A8 10 0 1 0 0 18M-6 -6L-20 -14M6 -6L20 -14M-6 0L-22 2M6 0L22 2M-6 6L-20 16M6 6L20 16",
        "例如：八足三脚架交替步态与贴墙攀爬姿态非常稳健。",
        "查找骨骼，如步足、足膝、腹部、大颚、纺器",
    ),
    HeroSpec(
        "cave_spider", 50, "CaveSpider", "洞穴蜘蛛", "矿蛛剧毒 · 神经二连扑",
        "arthropod", "swarm", 2, "heroes_arthropods", False,
        "伊莉丝幼蛛 + 卡兹克 + 卡西奥佩娅",
        "M0 -12A5 5 0 1 0 0 -2A7 9 0 1 0 0 16M-5 -4L-18 -12M5 -4L18 -12M-5 4L-18 12M5 4L18 12",
        "例如：高频碎步潜行与毒囊脉动收缩的神经感很到位。",
        "查找骨骼，如毒囊、步足、足膝、大颚",
    ),
    HeroSpec(
        "endermite", 51, "Endermite", "末影螨", "虚空寄生 · 裂甲瞬噬",
        "segmented", "swarm", 2, "heroes_arthropods", False,
        "马尔扎哈虚空虫 + 雷克塞 + 凯隐 + 卡兹克 + 劫",
        "M-16 10Q-8 -8 0 0Q8 8 16 -10M-12 -10L-4 -4M4 4L12 10",
        "例如：七节体节波浪传递与钻躯寄生蜷缩弹射很有虫类质感。",
        "查找骨骼，如体节、脊冠、头部、步足",
    ),
    HeroSpec(
        "silverfish", 52, "Silverfish", "蠹虫", "潜壳遁石 · 地脉崩裂",
        "segmented", "swarm", 2, "heroes_arthropods", False,
        "雷克塞 + 塔莉垭 + 巴德",
        "M-18 0Q-9 -10 0 0Q9 10 18 0M-18 -6L-10 0L-18 6M14 -4L22 -8M14 4L22 8",
        "例如：破土沉默咬与双端蛀石暗道的钻地摇摆节奏很贴切。",
        "查找骨骼，如体节、头部、触角、大颚、步足",
    ),
)

BY_ID: dict[str, HeroSpec] = {h.id: h for h in HEROES}
PRIMARY_HEROES: tuple[HeroSpec, ...] = tuple(h for h in HEROES if h.id != "ender_dragon_grounded")
RIG_IDS: tuple[str, ...] = tuple(h.id for h in HEROES)
TAB_LISTS: list[list[str]] = [
    [h.id for h in PRIMARY_HEROES if h.tab == tab]
    for tab in range(len(HUB_TABS))
]

assert len(PRIMARY_HEROES) == 24
assert len(HEROES) == 25
assert sum(len(t) for t in TAB_LISTS) == 24
