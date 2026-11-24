# 职业配置格式 v1

服务端与编辑器共同读写 UTF-8 的 `plugins/MobCore/professions.json`。本轮 0.9.0 目标为 **Paper / Minecraft Java 原版客户端 1.21.11、Java 21**，内置 26 个职业，配置格式仍为 v1。MobCore 硬依赖 MobPlatform 与指定 ProtocolLib `5.5.0-dev-20261124`；[依赖页](../docs/dependencies-1.21.11.zh-CN.md)给出固定 JAR 的来源与校验。管理员可修改本地配置或数据包条目。职业、技能、Buff、视觉效果和模型均有稳定 ID，长度 1–48，小写字母、数字、下划线或连字符，以字母或数字开头。HTML/预览本轮冻结，不代表新版后端或客户端行为已验收。

## 顶层对象

| 字段 | 内容 |
| --- | --- |
| `version` | 文件格式版本，当前为整数 1 |
| `professions` | 按职业 ID 存放职业。至少需保留该对象，可以为空 |
| `buffs` | 按 ID 存放增益、减益、姿态和标记的机制、强度、时限、叠层、属性及受术者展示 |
| `visuals` | 按 ID 存放粒子与声音 |
| `models` | 内联体素模型，可与时装工坊本地 YAML 模型一起使用 |

## 世界数据包与本地覆盖

Minecraft Java 1.21.11 数据包使用 `min_format/max_format: [94, 1]`；配套客户端资源包使用 `min_format/max_format: 75`，不继续写旧 `pack_format`。每条职业、增益、粒子动效或内联模型可单独保存为 `data/<namespace>/mobarena/<组>/<id>.json`，直接写该条目的对象；组名为 `professions`、`buffs`、`visuals`、`models`。本地配置仍采用上表顶层结构。[包格式与原版引用](../docs/pack-1.21.11-migration.zh-CN.md)

同名资源路径使用已启用原版数据包的优先级。不同命名空间占用同一组、同一 ID 会导致目录校验失败。与内置默认条目一致的本地值可接受包覆盖。服主在本地修改或删除的内置条目保持本地选择，包独有的新条目随包启停。每份服务器端职业资源上限为 1 MiB，各组资源合计 8 MiB。

编辑器可导出当前职业/引用素材或整份配置，固定使用 `data/mobarena/mobarena/…`，但本轮冻结的 HTML 仍生成历史 1.21.4 数据包元数据，不能直接装进新世界。优先导出 JSON，再由当前工具构建；维护补充 ZIP 时显式迁移元数据并检查函数/标签，不能只改名。外观引用工坊 YAML 时单独同步模型。`/mobcore datapack` 检查引用是否实际已加载。[目录与原生函数示例](../docs/datapack.md)

## 职业与成长

| 字段 | 用途 |
| --- | --- |
| `name, description, icon` | 展示名、说明、原版物品类型。用 `DRAGON_HEAD` 等 Paper Material 名称 |
| `hidden` | 隐藏后暂停公开销售，已解锁玩家仍可装备 |
| `skins` | 模型 ID 数组，第一项为默认款。可引用内联模型或服务器时装工坊已安装的模型 |
| `weapon` | 可选对象，字段见下表。所有职业统一右键普攻，mode 只决定近战/远程，不改变鼠标键。技能的手持外观取此武器，物品栏使用技能图标。自定义武器若超出捆绑资源包的手持模型索引，回退原版物品模型；完整自定义 3D 动作需同步资源包和动画播放契约 |
| `attackVisual` | 普攻命中时播放的视觉效果 ID |
| `stats, growth` | 基础属性与每升一级的加成；等级 N 的属性为基础值加 (N−1) 倍成长，再加当前 Buff |
| `resource` | `type` 可选 mana、energy、rage、none。法力读取属性 mana、mana_regen；能量与怒气读取 max 和 regen，每秒恢复 |
| `progression` | maxLevel 是职业等级上限。可选数组 xpToNext 有 maxLevel−1 项 1–1000000 的整数，第 N 项为 N 级升至 N+1 所需经验。缺省时沿用 xpBase + (当前等级−1) × xpStep。内置职业等级上限 18，累计 20985 经验达到满级。每次升级给予 pointsPerLevel 点，每次有效击杀获得 killXp 经验 |
| `skills` | 按技能 ID 存放技能。最多四个基础主动槽。变招复用已有槽位，其他技能由配置事件触发 |

本表是当前 `CombatState` / 名册 / 玩家 PDC 的成长契约。纯 API/Engine 的 `ClassNode`、`ClassProfile` 和晋阶事务是后续支架，尚未替换在线职业等级、技能点或已有存档。

### 武器与普通攻击

```json
{"name":"火焰权杖","model":"blaze_rod","mode":"ranged","projectile":"fireball","projectileSpeed":2.1,"damageType":"physical","empoweredProjectile":""}
```

| weapon 字段 | 语义与默认值 |
| --- | --- |
| `name` | 必填，玩家看到的武器名称 |
| `model` | 必填，小写原版物品 ID，例如 `blaze_rod`；作为模型回退与资源选择入口，不因此获得原版武器伤害或耗弹行为 |
| `mode` | `melee`（默认）为右键近战，`ranged` 为右键直射；旧名 `arrow` 仍兼容远程模式。省略整个 weapon 对象时保留旧回退：骷髅远程、其他职业近战 |
| `projectile` | 远程弹体种类，默认 `arrow`；可选 `arrow`、`fireball`、`wither_skull`、`prismarine`、`dragon_breath`、`snowball`、`slime`、`ink`。不用于把近战模式自动改成远程 |
| `projectileSpeed` | 格/tick，默认 3，允许 0.25–4；出手后锁存，原版重力关闭，仍检查真实阻挡与射程 |
| `damageType` | `physical`（默认）或 `magic`；改变抗性/免疫的分类，不把攻击力自动换成法强，也不自动添加燃烧、爆炸或技能吸血。两类仍是基于攻击力、暴击和普攻吸血管线的普通攻击 |
| `empoweredProjectile` | 空字符串（默认）沿用 projectile；填写上述种类可在自身攻击强化状态有效时切换弹体。强化状态与本轮动画在出手时锁存，字段本身不授予 Buff |

`arrow` 使用原生 Arrow；其余种类由安全的 Snowball 物理载体与 3D 物品外观呈现，不调用原生 Fireball/WitherSkull 的爆炸或点火。内置八个远程职业分别为骷髅、流浪者、猪灵、烈焰人、恶魂、凋零、守卫者、远古守卫者。已有未知模型或自定义种类外观的回退不意味着客户端能够凭字段自动生成新网格。

按住第 1 格右键，按 `ceil(20 / clamp(有效攻速, 0.1, 20))` tick 间隔尝试普攻；有效攻速优先取玩家实际 ATTACK_SPEED 属性。每轮普通/强化各六帧在 `(elapsedTick+.5)/interval` 处采样，高攻速会跳帧而非增加伤害次数。六帧不提供前摇延迟：普攻通过门禁和攻速检查时近战立即尝试命中、远程立即尝试发射，不等待挥击帧。近战用准星射线同时检查实体与方块，左键不再发动本插件职业普攻。帧名与网格设计见[普攻美术指南](../docs/basic-attack-art-v3.zh-CN.md)。

固定第 1–5 格底层为 PAPER，通过原版 ItemModel 选择器显示 3D 武器或技能图标，不调用原版弓/弩的使用动作。`weapon.model` 仍控制模型回退和资源选择，不决定底层物品类型。刷新只转换旧固定武器/技能卡，暂存原物不变。

持续按住/松开依赖原版组件、指定 ProtocolLib `5.5.0-dev-20261124` 原始释放包及 Paper 去重后备事件；Core 的 MobPlatform/ProtocolLib 均为硬依赖。`RightUsePackets` 在主线程观察 `BLOCK_DIG/RELEASE_USE_ITEM`，覆盖切格到重绑间隙；取消的释放只停持住、清理自己的使用状态/范围/待释放请求。首次空气/方块右键最终使用许可在下一 tick 复核，快速点按仍保留获许可的一发；实体交互为阻止物品转移而取消，实际伤害保护另走原生事件。[输入及回调门禁](SKILL-RULES.md#施放前的私人预览)

`NoSlowUse` 用 Paper 正式 `USE_EFFECTS` API 设置 `speed_multiplier=1.0`、`can_sprint=true`、`interact_vibrations=false`，配合 NONE / 3600 秒 Consumable 并阻止真正消耗；移除的是物品使用本身的减速，不用移动属性倍增补偿，也不消除职业/Buff 减速或饥饿等规则。API/组件写入失败时移除 Consumable 并拒绝输入，不降级为减速物品。旧、未知和快照协议拒绝进入职业输入，后续稳定协议仍须单独验收。这不是全局鼠标/屏幕 API；菜单能清理输入，不宣称全局识别 E 背包/聊天，HTML mouseup 不能证明客户端事件顺序。

属性使用以下稳定键。暴击率、吸血、韧性和治疗护盾加成使用小数，0.2 对应 20%。

| 战斗属性 | 对应键 |
| --- | --- |
| 攻击力、法术强度、护甲、魔法抗性、攻击速度 | attack_damage, ability_power, armor, magic_resist, attack_speed |
| 生命值、暴击概率、暴击倍率、生命恢复 | health, crit_chance, crit_multiplier, health_regen |
| 法力值、法力恢复、技能急速、物理穿透 | mana, mana_regen, ability_haste, armor_penetration |
| 生命偷取、法术吸血、韧性、治疗与护盾效果 | life_steal, spell_vamp, tenacity, heal_shield_power |
| 攻击距离、移动速度 | attack_range, move_speed |
| 箭矢与三叉戟物理减伤 | projectile_resist。取值 0–1，0.55 表示护甲结算前将这类来袭物理伤害降低 55% |

`attack_range` 是普攻范围，以格计，取基础值、等级成长和技能修正，限制 0–64；近战检查准星射线、目标碰撞箱与遮挡，远程锁存射程后在边界/障碍停止。切职、撤权或重载清理旧来源攻击。技能范围另由 area 定义。攻速为次/秒，生命为 HP，移动速度为原版属性单位。当前 Core 仍写原生最大生命属性，**原生生命上限 1024 保持不变**；数字血条不等于已改为无上限 owned 生命。编辑器默认新职业 280 生命、56 攻击力，原配置省略时仍回退 20/4。`stats/growth` 可添加自定义数值键并由 API 读取。

### 平台 API 属性读数

`PaperActors` 的 `CombatActor.health()` 是只读原生生命视图，当前伤害用 `NATIVE_OBSERVED` 确认 Paper 扣血，禁止经这个后端再调用 owned 提交。`stats().base(...)` / `bases()` 返回当前 legacy 规则计算值，不是可独立改写的职业配置存储；`setBase` / `setBases` 被拒绝。API 调用者使用有来源的 `StatModifier`，每次懒读 `value(StatKey)` 会刷新规则基础值，但保留来源修正；任意自定义 key 不要求预注册在固定内置清单中。`class` 来源随 class scope 失效清理，其他修正按其明确来源/scope 撤回，不因普通读数刷新而消失，也不自动跨演员生命周期持久化。[适配边界](../docs/combat-adapter-boundaries.zh-CN.md)

## 技能

| 配置 | 字段与语义 |
| --- | --- |
| 名称和输入 | name、description、trigger、slot。trigger 为 cast、variant、sneak、attack、hurt、pulse、area。cast 与 variant 使用 1–4 的槽位，其他触发槽位为 0 |
| 快捷栏施法 | skill 的 `input` 可取 `instant_buff`、`aimed`、`instant_area`，保留增益/指向/范围分类，缺省 `aimed`。三类均直接选格即在下一 tick 尝试施法并回 1；先在第 1 格持右键再切格只瞄准，松开施法，切回 1 取消。技能的槽位 1–4 对应快捷栏第 2–5 格；Ctrl+选格只尝试升级 |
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
- 重新选职/卸职使用 `clearClass`：撤回自己的状态/姿态/连招标签、来源光环和旧动作，保留已经完成施加的外来 Buff/Debuff。其他来源正在覆盖自己的光环也保留，直到真实退出或来源失效；未完成的旧回调/应用 token 仍因 class lease 失效而停止。死亡、退出、换世界与目录重载的完整清理不因此改成状态保留。
- `strength` 是每层机制强度，比例类用小数、DoT 用 HP/秒。属性贡献为 `stats × stacks`，光环再乘距离系数。普通控制可按 tenacity 缩时，但 suppression、airborne、grab 固定时长；DoT、姿态与仍在范围内的光环不缩时。interval 只控制周期伤害/资源采样，不控制 UI。
- 视觉效果有 name、particle、color、sound、pattern、count、size、duration。pattern 为 burst、ring 或 beam。dust 支持自定义颜色。声音可填写 `minecraft:entity.ender_dragon.flap`。
- Buff 的受术者持续粒子读取模板 color、mechanic 及 visual 中支持的粒子类型/尺寸，不把完整 visual 的声音、count、duration 逐次重播。状态 UI、护盾/原版药水汇总、保护事件及隐身依赖见作者指南。
- 内联模型沿用时装工坊的体素结构。每个模型最多 96 块。parts 的每个部件有 pivot、可选 motion 和 voxels。一个方块有 at 三轴坐标、block 方块状态和 size 尺寸。motion 包括 axis、degrees、period 和可选 phase。示例 `amethyst_dragon` 是可购买的末影龙额外外观。

运行时的命中、移动扫掠、Buff 刷新与伤害标签规则见 [技能规则](SKILL-RULES.md)。

`area.centerRadius` 是圆环中央柱的命中半径，默认 0。大于 0 时须小于 `innerRadius`，中央柱与外侧环带共享 `hit` 规则。骷髅 R 的中央柱半径为 0.65 格，外侧伤害环为 2 至 3.4 格。
