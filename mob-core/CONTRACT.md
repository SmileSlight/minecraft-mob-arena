# 职业配置格式 v1

服务端与编辑器共同读写 UTF-8 的 `plugins/MobCore/professions.json`。可直接从内置的七职业配置开始修改。职业、技能、Buff、视觉效果和模型均有稳定 ID，长度 1–48，使用小写字母、数字、下划线或连字符，以字母或数字开头。

## 顶层对象

| 字段 | 内容 |
| --- | --- |
| `version` | 文件格式版本，当前为整数 1 |
| `professions` | 按职业 ID 存放职业。至少需保留该对象，可以为空 |
| `buffs` | 按 ID 存放状态名称、持续时间、叠层及属性修饰 |
| `visuals` | 按 ID 存放粒子与声音 |
| `models` | 内联体素模型，可与时装工坊本地 YAML 模型一起使用 |

## 职业与成长

| 字段 | 用途 |
| --- | --- |
| `name, description, icon` | 展示名、说明、原版物品类型。用 `DRAGON_HEAD` 等 Paper Material 名称 |
| `hidden` | 隐藏后暂停公开销售，已解锁玩家仍可装备 |
| `skins` | 模型 ID 数组，第一项为默认款。可引用内联模型或服务器时装工坊已安装的模型 |
| `attackVisual` | 普攻命中时播放的视觉效果 ID |
| `stats, growth` | 基础属性与每升一级的加成；等级 N 的属性为基础值加 (N−1) 倍成长，再加当前 Buff |
| `resource` | `type` 可选 mana、energy、rage、none。法力读取属性 mana、mana_regen；能量与怒气读取 max 和 regen，每秒恢复 |
| `progression` | maxLevel 是职业等级上限。升至下一级所需经验为 xpBase + (当前等级−1) × xpStep。每次升级给予 pointsPerLevel 点，每次有效击杀获得 killXp 经验 |
| `skills` | 按技能 ID 存放技能。最多四个基础主动槽。变招复用已有槽位，其他技能由配置事件触发 |

属性使用以下稳定键。暴击率、吸血、韧性和治疗护盾加成使用小数，0.2 对应 20%。

| 战斗属性 | 对应键 |
| --- | --- |
| 攻击力、法术强度、护甲、魔法抗性、攻击速度 | attack_damage, ability_power, armor, magic_resist, attack_speed |
| 生命值、暴击概率、暴击倍率、生命恢复 | health, crit_chance, crit_multiplier, health_regen |
| 法力值、法力恢复、技能急速、物理穿透 | mana, mana_regen, ability_haste, armor_penetration |
| 生命偷取、法术吸血、韧性、治疗与护盾效果 | life_steal, spell_vamp, tenacity, heal_shield_power |
| 攻击距离、移动速度 | attack_range, move_speed |

攻击速度单位为次/秒，攻击距离为格，生命为原版生命值（2 点对应一颗心），移动速度为原版属性单位。可在 stats/growth 中添加其他数值键，并由插件 API 读取。

## 技能

| 配置 | 字段与语义 |
| --- | --- |
| 名称和输入 | name、description、trigger、slot。trigger 为 cast、variant、sneak、attack、hurt、pulse、area。cast 与 variant 使用 1–4 的槽位，其他触发槽位为 0 |
| 状态变招 | variant 必填 activationBuff，引用施法者身上的 Buff。槽位须有基础主动。变招承接基础槽位的解锁与阶数，自行配置消耗、冷却及伤害 |
| 成长 | requiredLevel 解锁首阶，maxRank 为技能阶数上限，之后每升一阶需要一个技能点及额外 levelStep 个职业等级 |
| 时间与消耗 | cooldown 单位秒；interval 为周期触发间隔，单位 tick；cost 消耗本职业资源 |
| 范围 | 可选 area；shape 为 sphere、cone、line；anchor 为 fixed、follow、projectile、path。radius 为半径或宽度半径，length 为轴长或扇区半径，angle 为扇形全角，speed 为直线移动的格/tick。delay 为首次判定前的预警时长，取 0 至 duration−1。duration、every、delay 单位 tick，hit 为 once 或 repeat |
| 关键帧 | path 包含 2–24 个对象，各有 tick、x、y、z。使用施放时的局部坐标，x 向右、y 向上、z 向前。首帧是 tick 0 的原点，后续严格递增并早于 duration。点间线性插值 |
| 游戏内轮廓 | area.outline 可填写 #RRGGBB 颜色；空字符串关闭范围粒子。area.castVisual 可引用在起手时播放的特效 ID |
| 条件 | condition.type 可为 always、all、any、not、buff、effect、health_below、resource_at_least、level_at_least、chance、sprinting。sprinting 匹配正在疾跑且没有潜行的玩家。subject 取 self 或 target。逻辑节点使用 children 列表。buff 的 key 是状态 ID、value 是最少层数。effect 的 key 是成功效果标签、value 是回溯的 tick 数 |
| 效果 | effects 按数组顺序执行。type 可为 damage、heal、shield、buff、remove_buff、dash、knockback、resource、visual、slow、fabled、terrain、toggle_buff。target 取 self、target、ally 或 enemy；tag 可选，成功后写入实际效果承受者 |
| 效果强度 | amount + (当前技能阶数−1) × perRank + 攻击力 × adRatio + 法强 × apRatio。duration 单位 tick，stacks 为 Buff 新增层数 |
| 类型参数 | damage.key 可选 physical、magic、true。buff/remove_buff/visual 的 key 指向相应素材库条目。fabled.key 对应玩家在 Fabled 中已学会的技能，使用 Fabled 自身的施法和选目标规则 |

`ally` 选施法者记分板中同队的其他玩家，`enemy` 选非队友的目标，`target` 对任一有效目标生效。给自己和队友相同增益时，分别写 self 和 ally 效果。

`toggle_buff` 目标为 self，key 引用已定义的 Buff。再次触发可退出姿态。`terrain` 同样以 self 为施法起点，key 可选 prismarine、dark_prismarine、packed_ice、obsidian，duration 为 1–1200 tick。临时墙的建造和回收条件见[技能规则](SKILL-RULES.md)。

## 素材

- Buff 有 name、maxStacks、duration、stats。加层刷新持续时间。
- 视觉效果有 name、particle、color、sound、pattern、count、size、duration。pattern 为 burst、ring 或 beam。dust 支持自定义颜色。声音可填写 `minecraft:entity.ender_dragon.flap`。
- 内联模型沿用时装工坊的体素结构。每个模型最多 96 块。parts 的每个部件有 pivot、可选 motion 和 voxels。一个方块有 at 三轴坐标、block 方块状态和 size 尺寸。motion 包括 axis、degrees、period 和可选 phase。示例 `amethyst_dragon` 是可购买的末影龙额外外观。

运行时的命中、移动扫掠、Buff 刷新与伤害标签规则见 [技能规则](SKILL-RULES.md)。
