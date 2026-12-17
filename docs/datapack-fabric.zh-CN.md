# Fabric 数据包与通用战斗平台

## 0.14.0-alpha.1 的目录同步

当前 Fabric 客户端与服务端使用协议 v9，内置 52 名英雄、290 条技能记录和 89 个状态。v8 及更旧客户端需要升级。数据包目录和网络预算见下文以及 [v14 验收](acceptance/v14/README.zh-CN.md)。各旧版本段落记录对应版本的接口和兼容范围。

## v7 竞技场半径和楼层

0.7.0-alpha.1 的职业可通过 `combatRadii` 配置 `hit`（受击）、`selection`（选定）和 `push`（单位互推）。三个值都需填写，单位为方块，允许范围为 0.05 至 4 格。省略整个对象的旧职业仍兼容原版规则。例子来自骷髅。

```json
"combatRadii": { "hit": 0.65, "selection": 0.95, "push": 0.35 }
```

需要改体型的职业可另设 `combatRadiusForms`，以已定义的状态 ID（例如 `dragon_grounded`）为键，其状态类型须为 `form`。多个形态同时激活时，按目录顺序取首个。未覆盖的半径继承基础值。模型缩放独立于这三项，方块通行使用原版碰撞形状。

配置了平面规则的职业默认在同层结算，支撑面高度相差 1.25 格以内视为同层。确需跨层的技能或机关，在其 `area` 或 `object` 对象中设 `"crossLayers": true`，仍须遵守对应的墙体和视线规则。服务端通过可选的单位数据包更新支持该功能的客户端。旧客户端依旧可以连接，战斗由服务端裁定。[本批进展与验证范围](progress.zh-CN.md#fabric-070-alpha1--v7-战斗判定首批)

## 历史 0.5.1 接口

适用于 `fullmod/` 的双端 Fabric **0.5.1 / 协议 v4**、Minecraft Java 1.21.11。基本职业字段保持兼容，但双端不能与 0.4.x 混用。默认目录为 33 职业、194 技能记录、72 状态；配置闭合不等于实机验收。下文低空漂浮接口已包含在 0.5.1 产物中，只调整客户端外观，不改变物理或技能数值。[本轮交接](handoff-fabric-0.5.1.zh-CN.md) · [同源数值手册](roster-fabric-0.5.0.zh-CN.md)。选职/退出正式流程仍未定义，只保留 OP 调试。

0.4.0 新增 `presentation.animation` 的动作 profile/关键帧、`weapon.presentation` 普通/强化动作、`presentation.appearance` 原生外观与六骨骼 ItemModel；完整示例见[动作与默认时装指南](native-player-actions.zh-CN.md)。技能的 `clientFx` 可覆写原生特效样式、颜色、半径、长度和 FOV；它们仅影响视觉，真实几何仍来自 `area`，不能用更大的贴图获得命中。Shader 源、纹理与模型属于客户端资源，数据包只同步已验证的玩法/呈现元数据，不安装任意客户端脚本。

0.5.0 的蓄力、拖线和引导在服务端构造运行时技能深拷贝；语义 Region 只发送实际倍率/长度等短字段。客户端 `ClientRegions.Sample.definition()` 同时供模型和 GPU 使用，不改静态目录、不逐 tick 重发几何。自定义 `presentation.appearance.layers` 可拼原生坐骑与骑手，外观不改变玩家碰撞箱。

## 管理员改规则

默认目录在模组 JAR 内。服主可以用世界数据包覆盖，不必修改 JAR 或重新编译。客户端收到服务端校验后的目录，不自行决定伤害、资源和冷却。

以本地练习服为例，在 `fullmod/run/server/skeleton-practice/datapacks/my-arena/` 新建下列文件。正式服替换为 `<level-name>/datapacks/my-arena/`。

```text
my-arena/
  pack.mcmeta
  data/
    mobarena/
      mobarena/
        professions/skeleton.json
        statuses/slow.json
        visuals/bone_flight.json
        models/skeleton.json
        catalog/config.json
      function/custom/celebrate.mcfunction
      tags/block/custom_floor.json
```

`pack.mcmeta` 使用目标游戏的数据包格式，不沿用旧 1.21.4 元数据：

```json
{
  "pack": {
    "description": "My MobArena rules",
    "min_format": [94, 1],
    "max_format": [94, 1]
  }
}
```

1. 从 `fullmod/src/main/resources/data/mobarena/mobarena/` 复制要修改的完整记录。例如 `professions/skeleton.json` 包含属性、成长、资源、技能、范围、条件、效果、武器、被动成长与音效。
2. 保持相同资源路径，Minecraft 会按已启用数据包的优先级选取覆盖文件。**这是整条记录替换，不是 JSON 字段补丁合并。** 不要只放一个伤害数字而省略技能和属性。
3. OP 执行 `/datapack list enabled` 检查启用状态，然后执行 `/reload`。启用新目录时可用 `/datapack enable "file/my-arena"`。
4. 查看服务端日志中的 `MobArena/Catalog`。成功会列出新代数、职业和状态数；失败会给出字段路径或缺失引用，MobArena 继续使用旧目录，不把无效配置发给客户端。其他模组或原版资源的重载并不由 MobArena 负责回滚。

### 职业拾取清单

从 0.4.4 起，`#mobarena:hero_pickups` 决定装备职业时允许自动拾取的物品类型。默认清单为空。确定特殊物品后，在世界数据包的 `data/mobarena/tags/item/hero_pickups.json` 中把它的注册 ID 加入 `values`，再执行 `/reload` 即可生效。

```json
{"replace": false, "values": []}
```

### 新增、隐藏与删除

`data/mobarena/mobarena/professions/my_hero.json` 新增稳定 ID `my_hero`。使用其他命名空间，例如 `data/example/mobarena/professions/knight.json`，默认 ID 为 `example:knight`。文件中的 `id` 可显式指定身份，但不同资源路径不允许声明相同 ID；覆盖旧职业请沿用它的原路径。

`hidden: true` 由选角列表隐藏，已有存档仍按稳定 ID 处理。删除内置记录时，用相同路径的文件覆盖，并填入：

```json
{"id": "skeleton", "deleted": true}
```

删除职业不会自动删除玩家养成。重新添加相同 ID 后，可以继续接回它的存档。删除状态或视觉时，必须同时清理仍引用它的技能，否则目录校验拒绝重载。

## 配置能力

原职业字段与单位保留，基础面板位于 `stats`、逐级成长位于 `growth`，包括生命、攻击力、法强、护甲、魔抗、攻速、暴击、回复、法力、技能极速、穿透、吸血、韧性、治疗护盾、攻击距离和移动速度。规则与呈现分离，武器模型放大不能扩大命中范围。

职业的 `stats`、`growth` 与状态的 `stats` 必须为数值对象，字段名遵循通用平台 `StatKey` 的 `[a-z][a-z0-9_:.\-/]*` 规则。这里不设置属性名白名单，可存放自定义属性；新属性要影响实际结算仍需对应的运行时读取。字符串形式的数字、空值或非法属性名会在安装新目录之前拒绝，而不是等玩家重新绑定时才报错。

所有属性还检查 `base + growth * (maxLevel - 1)` 是否为有限数值，防止单个原值合法但升级计算溢出。基础生命和攻速另有下文的全成长区间限制。

### 低空漂浮

从 Fabric 0.5.1 起，职业记录的 `presentation.hover` 为 `HeroHover` 提供低空漂浮呈现。它不新增技能、Buff 图标、玩家描述或属性，也不授予真飞行。下面只是职业记录片段；数据包覆盖仍须提供完整职业 JSON：

```json
{
  "presentation": {
    "hover": {
      "enabled": true,
      "height": 0.35,
      "bobAmplitude": 0.03,
      "bobPeriodTicks": 72,
      "disabledBuff": "dragon_grounded"
    }
  }
}
```

| 字段 | 默认与约束 |
| --- | --- |
| `enabled` | 布尔值，默认 `false`；未配置的职业不漂浮。 |
| `height` | 默认 `0.35` 格，范围 `0..0.75`，只抬高渲染。 |
| `bobAmplitude` | 默认 `0.03` 格，范围 `0..0.08`，且不能大于 `height`。将高度设为零时也应将此值设为零。 |
| `bobPeriodTicks` | 默认 `72`，整数 `20..400`，表示轻微上下浮动的周期。 |
| `requiredBuff` | 可省略；提供时须为已定义的精确 Buff ID，持有它才允许漂浮，不填玩家可见名称。 |
| `disabledBuff` | 可省略；提供时须为已定义的精确 Buff ID，持有它时停用漂浮。 |

默认启用 `bee`、`blaze`、`ghast`、`phantom`、`wither`、`ender_dragon`；末影龙设置 `disabledBuff: "dragon_grounded"`，栖落时停用。其它职业须显式配置才能启用。

服务端只在状态变化时发送可选 v4 `hover_state(revision, entity, hero, active)`，不逐 tick 广播位置或骨骼；高度与浮动参数来自已同步的职业配置。客户端按本地帧时钟约 6 tick 平滑切换，整身、手持与拖尾采用一致的视觉偏移。它不改变碰撞箱、重力、基础移速或真实攻击原点，GUI 与第一人称相机不整体抬高。死亡、隐身、观战、睡眠、游泳、骑乘、滑翔以及击飞/位移表现期间需要抑制或避让，详见[动作呈现边界](native-player-actions.zh-CN.md#低空漂浮)。

### 技能与触发

`trigger` 支持 `cast`、`variant`、`attack`、`basic_hit_or_blink`、`offensive_hit`、`hurt`、`pulse`、`area`、`sneak` 和 `kill`。主动占 `slot: 1..4`，对应快捷栏 2–5。被动或事件技能一般使用 `slot: 0`。同槽变招使用 `activationBuff`，继承基础槽的学习阶数，同时保留自身技能 ID 与冷却。

`sneak` 在服务端技能阶段检测开始潜行的 false→true 边沿，不在按住期间重复触发或松开时撤销。冷却、条件、等级或被动封锁导致失败也消耗本次边沿；换职、重生、换世界或重载时已按住潜行不补触发，观战只消费边沿。此事件按 20Hz 采样，不能保证捕获同 tick 内极短按下/松开。当前末影龙由 E 主动切相，不据旧默认被动示例改回潜行触发。

`basic_hit_or_blink` 将普攻成功造成伤害或技能成功瞬移作为单目标被动的触发时机。配置 `blinkRadius` 指定瞬移落点的选敌半径，取值大于 0 且不超过 32 格，此触发不配置 `area`。即时指向技能可设置 `targetRange`（大于 0 且不超过 64 格）决定锁定射程。技能带 `area.range` 时优先采用范围内的配置。

`offensive_hit` 在普攻或主动技能的直接伤害节点成功后，可以对本次受击目标触发自动效果。一次主动施法最多成功触发一次。召唤物、独立飞行机关、被动伤害与周期状态走各自的结算入口。

`support_hit` 在主动技能伤害敌方英雄，或直接回复友方英雄实际生命时触发，一次施法最多触发一次。`health_spent` 在主动施法确认并实际支付 `healthCost` 时触发。`linked_area` 由配置了 `linkedPassive` 的主动区域在结算时创建，可搭配 `own_area` 检查施法者是否处于该区域。`in_water` 检查实体实际浸水状态。

条件支持 `always`、`all`、`any`、`not`、`buff`、`effect`、`health_below`、`resource_at_least`、`level_at_least`、`chance`、`distance_at_least`、`distance_at_most`、`sprinting`、`moving`、`looking_at`、`surface_tag`。条件可叠加在技能或单项效果上。`moving` 表示未潜行的水平移动，适用于固定英雄基础移速下的脚步监听；`sprinting` 仍表示原版疾跑标志，两者不能混用。

范围 `area.shape` 支持 `sphere`、`ring`、`cross`、`cone`、`line`、`box`；`anchor` 支持 `fixed`、`follow`、`ground`、`path`、`projectile`、`lock`。`hit` 为 `once`、`repeat` 或 `per_leg`；`obstacle` 为 `stop`、`return`、`bounce` 或 `ignore`。路径、持续区域和光环由服务端驱动，客户端只是显示预览和特效。

逻辑条件使用 `children` 数组：`all`、`any` 至少包含一项，`not` 恰好一项；不支持 `child`、`conditions` 等别名。路径至少两个关键帧，首帧 `tick: 0`，后续严格递增并处于持续时间内。范围的 `duration` 必须大于 `delay`。光环的 `falloff` 为 `none`、`linear` 或 `steps`，`minMultiplier` 为 0–1，`steps` 为 2–32，`linger` 为离开后保留的 tick 数；`requiresBuff` 必须引用已定义的状态。

效果支持 `blink`、`blink_strike`、`break_shield`、`break_wall`、`buff`、`chain_damage`、`cleanse`、`cooldown`、`damage`、`dash`、`execute`、`function`、`heal`、`knockback`、`object`、`pull`、`recoil`、`remove_buff`、`resource`、`shield`、`summon`、`terrain`、`toggle_buff`、`visual`。未知类型明确拒绝，新增原语须同时维护运行时与校验器。伤害类型使用 `key: physical|magic|true`，AD/AP 加成使用 `adRatio/apRatio`；位移 `amount` 为瞬移格数或突进冲量（`dash/recoil` 安全曲线距离最多 `amount*4.8` 格）。不要写 `damageType/adScale/apScale/length` 充当这些效果的别名；`object.damageType` 与 `area.length` 是各自有效的独立字段。

可争抢或可反射的虚拟机关使用 `type: "object"`，`key` 为 `tear`、`feint`、`salvo`、`bank`、`blob`、`hop_blob`、`pad`。`effect.object` 可定义 `speed`、`range`、`radius`、`duration`、`windup`、`damageType`、`bounceRange`、四种命中倍率与状态列表。`statuses` 每项使用 `scope`（`hit/direct/bank/fooled/return`）、`key`、`strength`、`duration`、`stacks`、`adRatio`、`apRatio`；引用状态必须存在。原落地胶团用 `anchor: "ground"`。

`function` 和 `surface_tag` 引用必须在当前启用数据包中存在。`function` 始终执行真正的原版函数，不根据函数 ID 偷换成 Java 技能。原恶魂/史莱姆的 8 个仅召唤 Paper 机关的函数仍保留在历史源码，默认 Fabric 不再打包；旧自改职业若继续引用它们会明确报缺失资源。作者可以用同名 ID 提供真正的原版函数，或迁移到 `object`，没有永久函数 ID 黑名单。自定义函数由受信任的数据包管理员维护，也没有将旧插件 API 或 Fabled 调用偷偷保留为模组可用能力。

### 输入生命周期与联动

仅手动 `cast/variant` 技能可用以下对象，默认 QWER 四槽输入不改变：

| 字段 | 规则 |
| --- | --- |
| `charges` | `{max,rechargeSeconds}`，最多 8 次独立充能，按时间顺序恢复；与 `recast` 互斥。HUD 的次数从服务端 `skillStates` 读取。 |
| `recast` | `{count,windowTicks}`，窗口内可再施放，段数消耗与剩余冷却由服务端管理；各段仍付成本。无额外变招则各段执行同一效果。 |
| `charge` | `{maxTicks,minMultiplier,maxMultiplier,scaleRadius}`，真正开始/释放包决定倍率；按键立即用最低倍率，HUD 鼠标按住蓄力。倍率放大伤害/盾与可选几何，不自动放大所有任意效果。 |
| `channel` | `{durationTicks,intervalTicks,interruptible,interruptOnDamage}`，间隔 0 为结束释放，非零为周期结算；成本只在激活付一次。普通受击与硬控打断可独立设置。 |
| `drag` | `{startRange,maxLength}`，起终点由鼠标确定并受服务端范围、区块、边界限制；当前为直线。`line.radius` 是半宽，`box.width` 是全宽。 |
| `healthCost` | 消耗固定生命，生命不足不施法；引导不每轮重复扣费。 |
| `startBuff` | 施法获服务端接受时为施法者施加一个已定义的状态。字段为 `key`、`duration`（tick）、可选 `amount` 和 `remove`。`remove` 可先移除一个已定义的互斥状态。 |
| `effect.oncePerCast` | 成功节点按效果序号/目标 UUID 在本次租约只执行一次，失败不消费。另启用 `onceAcrossTargets` 可让同一效果在不同目标间共享一次执行机会。 |
| `effect.scaling` | 支持 `ownerMaxHealth/ownerMissingHealth/targetMaxHealth/targetMissingHealth/resource/attackSpeed`；与 amount/perRank、AD/AP 同时计算。 |
| `effect.allyRadius` | 将自身范围的治疗、状态或护盾施加给友方玩家。可用 `allyCount` 上限及 `useCenter` 按效果中心选人，按生命比例从低到高排序。 |
| `effect.chainBuffs` | `chain_damage` 成功的每一跳可附加已定义状态。`chainSecondaryOnly` 从原目标旁边开始弹射，跳过原目标。 |
| `effect.summonStacks` | 自身 `buff` 节点可用 `{type,radius,max}` 按仍存续的己方召唤物数量刷新层数。 |

要求成功命中的冷却返还、敌方状态和击退节点放在实际伤害节点之后，并使用 `requireHit: true`。

```json
{"type":"cooldown","target":"enemy","recipient":"self","requireHit":true,
 "key":"other_skill_id","seconds":2,"percent":0.1}
```

`key` 必须是同职业真实技能 ID，或 `all`。`recipient` 为 `self` / `target`；`requireHit` 只认当前效果链此前成功伤害，包含致死命中，空放和法术格挡不返还。不要借其他施术者的同 tick 标记伪造本次命中。被动击杀可直接在 `kill` 中对 `self` 使用回收。

召唤片段：

```json
{"type":"summon","target":"self","key":"minecraft:zombie","count":2,"duration":180,
 "oncePerCast":true,"summon":{"behavior":"guard","health":140,"damage":20,"range":12,"intervalTicks":20}}
```

召唤物是有界原生实体，attack/guard 会识别敌我，decoy 停留不主动攻击；可被摧毁，结束或换职清理。它不是完整动作镜像，也不改变玩家碰撞箱。`execute` 可用生命比例 `threshold` 与 `ignoreShield`，高于阈值仍计算普通真伤，低于阈值才斩杀。

### 弹道与六类盾

`weapon.projectile` 与 `area.projectile` 分离碰撞规则和伤害筛选：`blockByActors/blockByWalls/hitPlayers/hitMobs/passThroughExcluded/penetration/falloff`。穿透数是首个命中之后还能穿过的数量；伤害每次乘 falloff。队友可挡弹，未被伤害筛选纳入的单位也可阻挡，只有 `passThroughExcluded` 明确放行才穿过。默认流浪者 Q 使用仅玩家伤害并穿过怪物的配置。

`shieldType` 为 `universal/magic/black/physical/spell/projectile`，分别为白盾、魔法紫盾、免控黑盾、物理橙盾、整技能格挡、弹道格挡。`shieldKey` 指定共享身份，`stackPolicy` 为 `replace/add`，被动强制 replace；缺省身份由职业/技能/类型隔离。容量盾不受重伤削减，在职业防御计算前吸收原始伤害；斩杀可绕过容量盾，不能绕过原生无敌或法术盾。黑盾不自动净化既有控制，需要额外 `cleanse`；弹道盾不挡普通范围伤害。

### 成长门槛

`progression.maxLevel` 为 1–1000，`xpToNext` 需提供 `maxLevel-1` 个正整数门槛，`pointsPerLevel` 为 0–16。可用递增的 `progression.bonusPointLevels` 为指定等级各发 1 个额外技能点。零级训练的第一次升级门槛由 `progression.trainingXp` 控制，默认 12。普通成长与训练升级按钮读取同一套规则。

四个主动槽的 `requiredLevel`、`levelStep` 为正整数，`maxRank` 为 1–5。同槽变招继承基础槽的投入。默认角色每级获得 1 点技能点，另在 17 和 18 级各获得 1 点。Q/W/E 学习门槛为 1、3、5、7、9 级，R 为 3、6、9、12、15 级。升阶仍按稳定职业 ID 记录。

可用技能级 `movementRangeScale` 为主动突进、后撤、向前闪现和指定落点位移配置距离倍率，范围 0.5–1.6，默认 1。向前闪现可启用 `blinkOverWall`。过薄墙中线后才可尝试落在墙后，仍须通过实体体积、地面、边界和加载区块检查。技能定义的拖线冲锋按线路长度结算。

### 被动、状态与音效

原 26 位英雄保留稳定 ID，被动与自动联动按实际 `requiredLevel/levelStep/maxRank` 成长。当前默认被动门槛 1、6、11、16 级，v5 已移除内置 `passiveValues` 旧覆盖数值，效果按 amount/perRank 明确编写；旧数据读取兼容不等于建议继续混写旧覆盖值。新角色主动初始未学，0 级训练不绕过学习门槛。

状态定义位于 `statuses/<id>.json`，保留 `mechanic`、`strength`、`duration`、`maxStacks`、`stats`、`interval`、`tenacity`、显示与视觉字段。持续时间与区间仍以服务器 tick 计；伤害与回复数值由服务端结算。同名光环按来源处理，离开一个圈不能删除另一个来源的状态。

状态开启 `percentStats` 后，`stats` 中的移速和攻速按比例增益。职业可设置 `resourceSpellBoost`，在当前资源达到 `minimum` 且低于 `maximum` 时，以 `multiplier` 放大对敌主动技能的直接伤害。

每个职业与技能都可以定义 `sounds`。职业阶段为 `windup`、`release`、`hit`、`crit`、`cast`、`kill`、`cancel`；技能施法读取自己的 `windup`、`release`，没有 `release` 时先回退自己的 `cast`，再回退职业的 `cast`。命中、暴击和击杀目前沿用施加者职业的声音，不读取技能级同名阶段。值可为声音 ID 或对象：

```json
{
  "sounds": {
    "windup": "minecraft:block.tripwire.click_on",
    "release": {"sound": "minecraft:entity.arrow.shoot", "volume": 0.6, "pitch": 1.1},
    "hit": "minecraft:entity.arrow.hit_player",
    "crit": "minecraft:entity.player.attack.crit",
    "cast": "minecraft:entity.skeleton.ambient",
    "kill": "minecraft:entity.skeleton.death",
    "cancel": "minecraft:block.tripwire.click_off"
  }
}
```

`minecraft:` 声音必须存在于目标版本注册表，否则拒绝目录重载；其他命名空间允许引用客户端资源包 `sounds.json` 中的自定义声音，不要求专用服提前注册。数据包不会下载音频，缺少客户端资源的自定义 ID 不会出声。`volume` 范围 0–4，`pitch` 范围 0.1–4，最终听感还受客户端混音影响。把某个阶段设为 `""` 可静音该阶段。命中或击杀声音必须依据服务端确认，预览不能触发“命中”或“击杀”反馈。

## 作者边界与限制

- 目录最多 256 个职业、2048 个状态，每个职业最多 64 项技能；条件嵌套最多 32 层。未知触发、效果、条件和状态机制会拒绝加载。
- 稳定职业、技能与状态 ID 最长 96 个字符；客户端资产键把冒号转换为斜杠，真实存档 ID 不改变，资产键碰撞会拒绝加载。普通攻击距离上限 64 格，基础生命及成长全程为 1–1000000，有效基础攻速及成长全程为 0.1–20 次/秒；Buff 引起的额外变化还需服端与客户端采用相同边界。
- 技能与状态的 `name` 最长 256 个字符，`description` 最长 4096 个字符；可省略，但提供时必须为字符串。动态状态包只同步 ID、效果、来源与剩余时间等运行时字段，客户端从已同步目录补上静态说明，不会每 tick 重发长描述。
- 技能可写 `summary`（最多 1024 字符）及 `description`（4096 字符）供两层说明。v5 默认由 `tools/roster_v5.py` 与[当前数值手册](roster-fabric-0.5.0.zh-CN.md)同源；游戏已学技能只显示当前阶数数值。旧 `player_descriptions.zh-CN.json` / `import_legacy_catalog.py` 属于历史作者配方，不能覆盖 v5 默认目录。
- 状态的 `name` 供玩家辨认。用 `description` 交代控制会限制哪些操作、何时结束或队友能怎样解除。命中标签、函数路径和视觉资源键由战斗系统读取。
- 52 人版使用协议 v9，单包同步目录。紧凑 JSON 连同版本号、视觉元数据与内联几何，最多 **917504 个 UTF-16 码元、960 KiB UTF-8**，纹理另附在客户端。两项限制都要满足。完整目录文件最多 2097152 个 UTF-16 码元，数据包内单个职业、状态等文件各限 1048576 个。旧版客户端只能读取 524288 个码元，使用扩展名册时请同步更新双端。
- 原版数据包可以定义规则、函数、地表标签与伤害类型；**它不能单独把客户端没有的 3D 模型和 PNG 安装到客户端。** 新美术需随模组或独立资源包交付。规则重载与客户端资源重载是不同流程。
- 仅数据包引用正确不等于模型、界面或多人性能完成验收。此文档描述作者接口，实机状态见本轮进度文档。

## 平台源码与生成

`ArenaCatalog` 使用 Fabric ResourceLoader v1。后台 `prepare` 读取完整启用资源集、校验并检查引用；主线程 `apply` 一次替换目录，并通过 `onChange` 通知服务端重新绑定和同步。服务端目录与客户端接收目录分别存放，整合服务器不会因客户端解析而覆盖服务端权威。

`FabricPlatform` 直接使用仓库已有的 `CombatTicker`、`DefaultLifecycleScope`、`ScopedEventBus`、`DirtyStatBlock` 和 `DamageMath`。每服一套时钟，按 INPUT、STATUS、PROJECTILE、SKILL、RESOURCE、PRESENTATION、CALLBACK、NETWORK_FLUSH 分阶段；角色退出、换职、重生、重载和停服关闭对应 scope，旧租约失效。这里复用纯 Java 规则，不依赖 Paper 或 ProtocolLib。

英雄对英雄使用 `mobarena:combat_physical`、`mobarena:combat_magic`、`mobarena:combat_true` 伤害类型，并通过数据包标签绕过原版护甲、附魔及抗性结算，让通用战斗平台的防御计算只应用一次。伤害来源仍保留施加者，不加入绕过创造或无敌的标签。攻击原版非英雄实体的适配边界由服务端处理。

当前默认作者配方是 `fullmod/tools/roster_v5.py`，只修改 v5 默认设计并生成同源手册；不是构建、启动或 `/reload` 迁移。`import_legacy_catalog.py` 保留历史恢复能力，不要运行它覆盖 v5，也不能用作者配方改写服主外部数据包。

```sh
cd fullmod
python3 tools/roster_v5.py
python3 art/roster_v5_art.py
python3 tools/roster_v5.py --check
python3 art/roster_v5_art.py --check
```

修改默认数据后，另行构建并打包 `fullmod/`。HTML 与旧 Paper 编辑器本轮不同步。

## 离线配置诊断

在 `fullmod/` 执行：

```sh
./gradlew validateCatalog
./gradlew validateCatalog -PcatalogFile=/absolute/path/catalog.json -PcatalogDataRoot=/absolute/path/my-arena/data
```

`catalogFile` 必须是含 `professions`、`buffs` 等顶层字段的完整目录，而不是单项职业文件；不指定时读取模组默认目录。`catalogDataRoot` 指向自定义数据包的 `data/` 目录，函数与地表标签先在该目录查找，缺失时回退至 classpath 中的默认资源。它不是已启用数据包的优先级模拟器，不会读取或拼装世界内的全部数据包。

此任务只编译主源集并运行纯 Gson 命令行诊断，不运行 JUnit、不启动 Minecraft、不创建世界、不接触 EULA。它验证技能/状态/对象引用、JSON 中引用的 `function` 与 `surface_tag` 文件存在及紧凑目录的字符/UTF-8 同步预算，输出英雄、技能、状态和引用数量；非零退出码表示配置不通过。可直接调用 `CatalogCheck -` 从标准输入读完整 JSON。

诊断不会执行 `.mcfunction` 中的原版命令，也不初始化 Minecraft 声音注册表；声音这里只检查 ID 与音量/音高的配置格式。声音是否存在、函数命令语法是否适配当前版本及实际交互仍需目标服 `/reload` 和实机验收，不能将此诊断当作已验证游戏内效果。
