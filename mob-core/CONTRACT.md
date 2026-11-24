# 职业配置格式 v1

服务端与编辑器共同读写 UTF-8 的 `plugins/MobCore/professions.json`。0.9.0 内置 26 个职业，配置格式继续使用 v1。管理员可修改本地文件，也可以在世界数据包中按条目分发。职业、技能、Buff、视觉效果和模型均有稳定 ID，长度 1–48，使用小写字母、数字、下划线或连字符，以字母或数字开头。

## 顶层对象

| 字段 | 内容 |
| --- | --- |
| `version` | 文件格式版本，当前为整数 1 |
| `professions` | 按职业 ID 存放职业。至少需保留该对象，可以为空 |
| `buffs` | 按 ID 存放增益、减益、姿态和标记的机制、强度、时限、叠层、属性及受术者展示 |
| `visuals` | 按 ID 存放粒子与声音 |
| `models` | 内联体素模型，可与时装工坊本地 YAML 模型一起使用 |

## 世界数据包与本地覆盖

Minecraft Java 1.21.4 使用数据包格式 61。每条职业、增益、粒子动效或内联模型可单独保存为 `data/<namespace>/mobarena/<组>/<id>.json`，文件内直接写该条目的对象。组名为 `professions`、`buffs`、`visuals` 或 `models`。本地 `professions.json` 仍采用上表的顶层结构。

同名资源路径使用已启用原版数据包的优先级。不同命名空间占用同一组、同一 ID 会导致目录校验失败。与内置默认条目一致的本地值可接受包覆盖。服主在本地修改或删除的内置条目保持本地选择，包独有的新条目随包启停。每份服务器端职业资源上限为 1 MiB，各组资源合计 8 MiB。

编辑器可导出当前职业及引用素材或整份配置，固定生成 `data/mobarena/mobarena/…` 的条目。装备外观引用工坊 YAML 时需在服务器同步模型。函数和方块标签跟随对应的玩法包。编辑器在离线状态检查字段与 ID，服务端的 `/mobcore datapack` 再检查引用的函数和标签是否已加载。[数据包目录与原生函数示例](../docs/datapack.md)

## 职业与成长

| 字段 | 用途 |
| --- | --- |
| `name, description, icon` | 展示名、说明、原版物品类型。用 `DRAGON_HEAD` 等 Paper Material 名称 |
| `hidden` | 隐藏后暂停公开销售，已解锁玩家仍可装备 |
| `skins` | 模型 ID 数组，第一项为默认款。可引用内联模型或服务器时装工坊已安装的模型 |
| `weapon` | 可选对象。例如 `{"name":"黑石猎弩","model":"crossbow","mode":"arrow"}`。name、model 必填，model 为小写原版物品 ID。mode 可为 melee（默认，左键近战）或 arrow（右键发射职业箭矢）。省略整个对象时沿用已有职业武器规则。技能的手持外观取这个武器，物品栏使用技能图标。自定义武器若超出捆绑资源包的手持模型索引，使用其原版物品模型和技能说明，重新构建包含该武器的资源包和插件可获得完整图标 |
| `attackVisual` | 普攻命中时播放的视觉效果 ID |
| `stats, growth` | 基础属性与每升一级的加成；等级 N 的属性为基础值加 (N−1) 倍成长，再加当前 Buff |
| `resource` | `type` 可选 mana、energy、rage、none。法力读取属性 mana、mana_regen；能量与怒气读取 max 和 regen，每秒恢复 |
| `progression` | maxLevel 是职业等级上限。可选数组 xpToNext 有 maxLevel−1 项 1–1000000 的整数，第 N 项为 N 级升至 N+1 所需经验。缺省时沿用 xpBase + (当前等级−1) × xpStep。内置职业等级上限 18，累计 20985 经验达到满级。每次升级给予 pointsPerLevel 点，每次有效击杀获得 killXp 经验 |
| `skills` | 按技能 ID 存放技能。最多四个基础主动槽。变招复用已有槽位，其他技能由配置事件触发 |

属性使用以下稳定键。暴击率、吸血、韧性和治疗护盾加成使用小数，0.2 对应 20%。

| 战斗属性 | 对应键 |
| --- | --- |
| 攻击力、法术强度、护甲、魔法抗性、攻击速度 | attack_damage, ability_power, armor, magic_resist, attack_speed |
| 生命值、暴击概率、暴击倍率、生命恢复 | health, crit_chance, crit_multiplier, health_regen |
| 法力值、法力恢复、技能急速、物理穿透 | mana, mana_regen, ability_haste, armor_penetration |
| 生命偷取、法术吸血、韧性、治疗与护盾效果 | life_steal, spell_vamp, tenacity, heal_shield_power |
| 攻击距离、移动速度 | attack_range, move_speed |
| 箭矢与三叉戟物理减伤 | projectile_resist。取值 0–1，0.55 表示护甲结算前将这类来袭物理伤害降低 55% |

`attack_range` 是普攻范围，以格计，取基础值、等级成长和技能修正后的值，限制在 0–64 格。近战从眼睛量至目标碰撞箱；职业箭在出手时记录射程，离开射手后独立飞行，到达边界即结束。远程职业的普通近身交互最多 3 格。技能各自的范围由 area 等技能字段决定。攻击速度单位为次/秒，生命以 HP 计，写入玩家的原版最大生命属性，MobCore 血条读取实际当前值和上限，移动速度为原版属性单位。编辑器新建职业时填入 280 生命、56 攻击力。每个内置职业各有面板。原有配置省略这两个字段时仍分别回退到 20 和 4。Paper 1.21.4 默认支持最高 1024 生命。可在 stats/growth 中添加其他数值键，并由插件 API 读取。

## 技能

| 配置 | 字段与语义 |
| --- | --- |
| 名称和输入 | name、description、trigger、slot。trigger 为 cast、variant、sneak、attack、hurt、pulse、area。cast 与 variant 使用 1–4 的槽位，其他触发槽位为 0 |
| 快捷栏施法 | skill 的 `input` 可取 `instant_buff`（右键确认的增益）、`aimed`（选中瞄准，右键确认）、`instant_area`（右键确认的范围或条件技能）。已有配置省略此字段时默认 `aimed`。技能的槽位 1–4 对应快捷栏第 2–5 格 |
| 状态变招 | variant 必填 activationBuff，引用施法者身上的 Buff。槽位须有基础主动。变招承接基础槽位的解锁与阶数，自行配置消耗、冷却及伤害 |
| 成长 | requiredLevel 解锁首阶，maxRank 为技能阶数上限，之后每升一阶需要一个技能点及额外 levelStep 个职业等级 |
| 时间与消耗 | cooldown 单位秒；interval 为周期触发间隔，单位 tick；cost 消耗本职业资源 |
| 范围 | 可选 area；shape 为 sphere、cone、line、ring、cross；anchor 为 fixed、follow、projectile、path、ground、lock。radius 为半径或宽度半径，length 为轴长或扇区半径，angle 为扇形全角，speed 为直线移动的格/tick。delay 为首次判定前的预警时长，取 0 至 duration−1。duration、every、delay 单位 tick，hit 为 once、repeat 或仅用于 path 的 per_leg |
| 独立光环 | `area.aura` 可选，包含 `falloff`（none、linear、steps，默认 none）、`minMultiplier`（0–1，默认 0）、`steps`（1–8，默认 3）、`linger`（0–1200 tick，默认 0）和 `requiresBuff`（稳定 Buff ID 或空，默认空）。区域 duration 至少 2 tick，所有效果必须是 buff。成员退出逐 tick 检查，强度和条件按 every 采样；普通区域省略 aura 保留原规则。距离衰减、来源租约及尾效见[状态与光环作者指南](../docs/status-effects.zh-CN.md) |
| 圆环和十字 | ring 的 radius 是外半径，innerRadius 是内半径，默认外半径的一半，须大于 0 且小于外半径。cross 的 length 是每条臂从中心到边缘的长度，radius 是臂的半宽，length 须大于等于 radius。两种形状的竖向范围都是锚点上下各 1.5 格 |
| 选地和锁定 | ground 使用准星落地，lock 锁定准星内的敌人。range 单位格，取 0.5–32，默认 12。lock 用于 cast 或 variant，蓄力时持续检查敌人、射程与视线 |
| 关键帧 | path 包含 2–24 个对象，各有 tick、x、y、z。使用施放时的局部坐标，x 向右、y 向上、z 向前。首帧是 tick 0 的原点，后续严格递增并早于 duration。点间线性插值 |
| 起手高度 | `originHeight` 以施法者脚底为零点，允许 0–4 格，用于 fixed、follow、projectile 或 path。路径局部 y 叠加在此高度上。未提供时沿用原锚点。ground 和 lock 取实际落点及目标位置 |
| 路径碰撞 | `obstacle` 默认为 `stop`。往返路径可设 `return`，三帧依次指定起点、离开原点的折返点和原点。去程遇实心墙或临时掩体会提前折返，回程按第二段配置的速度返回，遇阻消散 |
| 游戏内轮廓 | area.outline 可填写 #RRGGBB 颜色；空字符串关闭公开范围粒子。aimed 的私有瞄准轮廓仍会显示。area.castVisual 可引用在起手时播放的特效 ID |
| 条件 | condition.type 可为 always、all、any、not、buff、effect、health_below、resource_at_least、level_at_least、chance、sprinting、distance_at_least、looking_at、surface_tag。distance_at_least 取 subject=target、value 为双方脚点三维距离的下限（格）。sprinting 匹配正在疾跑且没有潜行的玩家。subject 取 self 或 target。逻辑节点使用 children 列表。buff 的 key 是状态 ID、value 是最少层数。effect 的 key 是成功效果标签、value 是回溯的 tick 数 |
| 效果 | effects 按数组顺序执行。type 可为 damage、heal、shield、buff、remove_buff、dash、knockback、resource、visual、slow、fabled、terrain、toggle_buff、pull、recoil、chain_damage、blink、blink_strike、break_wall、break_shield、function、cleanse。target 取 self、target、ally 或 enemy；tag 可选，成功后写入实际效果承受者 |
| 独立条件 | `effects[i].condition` 接受与技能 condition 相同的条件树。只影响对应的效果项，顺序靠后的项能读取前一项成功写入的标签 |
| 效果强度 | amount + (当前技能阶数−1) × perRank + 攻击力 × adRatio + 法强 × apRatio。duration 单位 tick，stacks 为 Buff 新增层数。buff 的计算强度大于 0 时替代模板 strength，否则回退模板值；duration 为 0 时回退模板时长。强度不自动放大模板 stats |
| 类型参数 | damage.key 可选 physical、magic、true。buff/remove_buff/visual 的 key 指向相应素材库条目。fabled.key 对应玩家在 Fabled 中已学会的技能，使用 Fabled 自身的施法和选目标规则 |

`ally` 选施法者记分板中同队的其他玩家，`enemy` 选非队友的目标，`target` 对任一有效目标生效。给自己和队友相同增益时，分别写 self 和 ally 效果。

`toggle_buff` 目标为 self，key 引用已定义的 Buff。再次触发可退出姿态。`terrain` 同样以 self 为施法起点，key 可选 prismarine、dark_prismarine、packed_ice、obsidian，duration 为 1–1200 tick。临时墙的建造和回收条件见[技能规则](SKILL-RULES.md)。

`pull` 将其他目标朝当前范围中心牵引；无 area 时朝施法者牵引。水平初速最高为效果强度、上限 3.5 格/tick，并夹在与中心的剩余距离内。竖直初速为 0.12 格/tick。`recoil` 以 self 为目标，沿角色水平朝向反方向移动，水平初速同样上限 3.5 格/tick，竖直初速 0.25 格/tick。

`chain_damage` 只接受 enemy，技能不得配置 area。首名目标命中后，技能优先跳向上一目标 4 格内最近的其他可攻击敌人。每段检查视线，同一敌人限一次，含起点最多三名。每跳使用相同技能强度，key 可为 physical、magic 或 true，实际伤害仍按各目标防御结算。

### 视线、地表、位移与原生函数

| 配置 | 语义与参数 |
| --- | --- |
| 条件 `looking_at` | subject 的视线须通向另一方眼部，value 为最大偏角（1–90°）。例如 target + 12 要求敌人朝施法者看且偏角不超过 12°。 |
| 条件 `surface_tag` | key 为命名空间方块标签 ID，例如 `mobarena:quiet_footing`。按 subject 脚底下 0.01 格所在方块匹配，key 中省略 #。 |
| 效果 `blink` | target 为 self。key 为 forward、depart 或 return。前两者以效果强度指定水平前闪距离，最多 32 格。depart 的 duration 为保留原点的 tick 数，至少 1。return 使用仍有效的同世界原点。 |
| 效果 `blink_strike` | 仅可对直接 enemy 使用。先尝试移至目标背后 1.5 格的安全落点，再结算由 key 指定的 physical、magic 或 true 伤害。 |
| 效果 `break_wall` | target 为 self。准星须指向 4 格内其他敌对玩家生成的职业临时墙，成功时拆除该整面墙。 |
| 效果 `shield` | `amount` 是这一层的总容量，计入原有升阶、属性和治疗护盾加成。`shieldMode` 缺省为 `timed`（蓝），按 `duration` tick 到期。`decaying`（灰）要求 `decayPerSecond > 0`，按游戏 tick 流失固定护盾值。`charges`（金）以 `stacks` 指定可挡伤害的次数（1–100），每次确实吸收正数伤害时消耗一层次数，容量或次数先用尽就结束。灰盾、金盾无需 `duration`。 |
| 效果 `break_shield` | target 为 enemy。效果强度是本次可削去的 MobCore 护盾上限。剩余生命和原版伤害吸收各自结算。 |
| 效果 `cleanse` | key 为 soft、control、debuff 或 all。soft 清除 slow、grounded、blind、attack_slow；control 清除本系统控制；debuff/all 清除本系统敌对状态。均不清压制，均清旧 slow，不删除正面 Buff、护盾或全部原版药水。可分别对 self、target、ally、enemy 应用，仍受目标规则约束 |
| 效果 `function` | key 填原版函数 ID，例如 `mobarena:skills/piglin/fire_ward`。self、target、enemy、ally 都可作为受术者。函数中的 @s 是该受术者。宏可读 rank、caster、target、amount、x、y、z 和本次调用的唯一编号 cast_id。 |

`surface_tag` 和 `function` 的 ID 均为 `namespace:path`，总长最多 256。命名空间与各路径段允许小写字母、数字、下划线、点及连字符，路径段用斜杠分隔。函数须已随世界数据包启用。一个技能引用的函数或标签缺失时，施法在扣资源、启动冷却前结束。

## 素材

- Buff 有必填 `name`，以及 `description`、`kind`、`mechanic`、`strength`、`maxStacks`、`duration`、`stats`、`visual`、`color`、`icon`、`priority`、`tenacity`、`interval`。kind 为 buff、debuff、form、mark；mechanic 默认 none，可选 39 个稳定键，完整机制与默认值见[状态与光环作者指南](../docs/status-effects.zh-CN.md)。共享名称和表现应复用同一 Buff ID，显示名相同不自动合并。
- `maxStacks > 1` 的普通应用累加并刷新普通组时限；`maxStacks = 1` 保留有界的强短/弱长层，当前强层结束后弱层可继续。光环独立租约不删除普通层或其他场来源。remove_buff 清除同 ID 全组，不用于光环退出。
- `strength` 是每层机制强度，比例类用小数、DoT 用 HP/秒。属性贡献为 `stats × stacks`，光环再乘距离系数。普通控制可按 tenacity 缩时，但 suppression、airborne、grab 固定时长；DoT、姿态与仍在范围内的光环不缩时。interval 只控制周期伤害/资源采样，不控制 UI。
- 视觉效果有 name、particle、color、sound、pattern、count、size、duration。pattern 为 burst、ring 或 beam。dust 支持自定义颜色。声音可填写 `minecraft:entity.ender_dragon.flap`。
- Buff 的受术者持续粒子读取模板 color、mechanic 及 visual 中支持的粒子类型/尺寸，不把完整 visual 的声音、count、duration 逐次重播。状态 UI、护盾/原版药水汇总、保护事件及隐身依赖见作者指南。
- 内联模型沿用时装工坊的体素结构。每个模型最多 96 块。parts 的每个部件有 pivot、可选 motion 和 voxels。一个方块有 at 三轴坐标、block 方块状态和 size 尺寸。motion 包括 axis、degrees、period 和可选 phase。示例 `amethyst_dragon` 是可购买的末影龙额外外观。

运行时的命中、移动扫掠、Buff 刷新与伤害标签规则见 [技能规则](SKILL-RULES.md)。

`area.centerRadius` 是圆环中央柱的命中半径，默认 0。大于 0 时须小于 `innerRadius`，中央柱与外侧环带共享 `hit` 规则。骷髅 R 的中央柱半径为 0.65 格，外侧伤害环为 2 至 3.4 格。
