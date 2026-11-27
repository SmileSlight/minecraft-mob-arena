# Fabric v7 工程映射与实机验收记录边界

更新日期：2026-11-28。本表对照[掠夺者原稿](../hero-34-pillager-design.zh-CN.md)、[怪物重制原稿](../hero-v7-monster-overhaul.zh-CN.md)、[打击感原稿](../hero-v7-combat-feel-and-hitfeedback.zh-CN.md)和[已确认的实施约定](hero-redesign-v7.zh-CN.md)。当前工作树中的实现、生成资源与 Minecraft 实机验收分列记录；原稿“19/19”“76/76”只说明参考板齐全。

本文不把编译、静态引用、作者空间截图、离线数学用例、真实服务器启动或历史 beta.8 截图算作新版逐技能、三端、Shader/Mixin、性能及 1:1 原图验收。正式版本号、Git 提交及产物哈希以[本批进度](../progress.zh-CN.md)为准。

## 稳定 ID、作者入口与共用运行时

职业、技能、状态、外观和存档沿用稳定 ID。唯一名册生成入口仍为 `fullmod/tools/roster_v6.py`，按顺序应用 v6 技能、五阶成长、v7 三半径、掠夺者和反馈配方；不能用旧 Paper/v5 生成入口覆盖本版。保留 `roster_v5.py` 的函数引用不表示允许独立执行旧名册生成器。

| 契约 | 作者/数据源 | 实际消费入口与边界 |
| --- | --- | --- |
| 三半径 | `tools/v7_combat_radii.py`、各职业 `combatRadii` | `CombatRadii`、`ArenaRadii`、`ArenaGeometry`、`ArenaCombatLayers`、`ArenaUnitPush`、`ArenaGeometrySync`、`ClientArenaGeometry`。水平受击/选定/互推独立于模型；原版方块碰撞箱保留。[定向复核与实际例外](v7-geometry-audit.zh-CN.md) |
| v7 基础数据 | `tools/v7_base_stats.py` | 名册显式保存生命、双抗、移速、边缘射程；增长和技能数值须与有意接受的五阶规则分开核对。具体转换约定见下节。 |
| 掠夺者 | `tools/v7_pillager.py`、`tools/v7_pillager.author.json` | `PillagerMagazine`、`PillagerRuntime`、`ArenaCombat`、`ArenaSkills`；客户端 `PillagerClient`、`HeroResourceView`/资源条读取实际弹仓和引导状态。 |
| 全34英雄反馈 | `tools/v7_feedback.py`、`presentation.hurtProfile`/`presentation.feedback` | `FeedbackProfile` 严格校验；`FeedbackPackets` 版本化 `feedback_v1`；`ArenaHitFeedback` 在权威确认后发给 `ClientHitFeedback`。局部表现不得授予伤害、控制、位移或收益。 |
| 相机遮挡 | `CameraOcclusion`、两项相机/区块Mixin、`camera_roof`着色器 | MOBA实际相机视线与屋顶遮挡处理，保留原版采样器/光照契约；定向静态检查只证明源码契约，实际Mixin、Shader、近墙/屋顶与不同显卡仍须实测。 |
| 生物本位骨骼 | `art/v7_monster_shapes.py` 与五个分波模块 | `hero_costumes.py` 定向生成 `assets/mobarena/costume_meshes.json`、各职业纹理和肖像；`HumanoidCostumes`、`DefaultCostumes`、`MonsterCostumePose` 加载和驱动。 |
| 人形与骑兵动作 | 原有六骨骼与骑乘网格、`PlayerActions`、动作适配 | 骑手/坐骑为一个服务器战斗单位，装饰骨骼不创建第二个血条或伤害目标；本体动作与受击时间使用同一权威施法/反馈来源。 |
| 原生逐技能 VFX | 三个 v6 显式技能场景模块与 `v7_vfx_scene_registry.py`/三个v7分波覆盖、`build_native_skill_scenes.py` | `NativeSkillScenes`、`ClientRegions.Sample`、真实目标快照、真实地形 CELL。每条记录保留 `windup/warning/cast/projectile/field/impact` 六阶段声明，空阶段须有规则依据。 |
| 怪物新技能图标 | `art/v7_monster_skill_icons.py`、独立SHA/crop报告 | 十九张原始板97个完整外框裁切，生成113张256px PNG；既有GUI选择器与同槽/被动别名保留。原稿来源对归档SHA，PNG逐字节重算检查；不改原图。 |
| 私有印记/地形 | `private_marks_v1`、`terrain_scene_v1` | 来源授权、实际层数/时间、真实成功 CELL 与租约继续由服务器产生；不得以客户端最近敌人、预测命中、完整蓝图或天然材质扫描代替。 |

源文件中的 `feedback.knockback` 是原稿遗留的呈现提示，只校验范围、不执行物理。有效击退/击飞/撞墙由已有服务端技能规则裁定。原稿的全引擎60Hz/独立64Hz战斗背景资料不属于本轮实施，规则继续20Hz。

## P0 判定与原稿差异定稿

| 原稿或旧行为 | 本版落实方式 | 实机必须证明的内容 |
| --- | --- | --- |
| 原稿把普攻与点人技能一并写为边缘射程 | 采用用户已确认的分工：普攻按两受击圆边缘；点人技能默认按水平中心；非指向弹道/扫击按受击圆相交；圆形地面区域按目标中心。逐技能显式例外以配置与运行时分支为准。 | 擦边、预览、挡弹、穿透、先选定再判范围；不能只验证数学函数。 |
| 原稿“寻路半径”同时写了穿门 | v7 `push` 只用于竞技场单位互推；墙、门、栅栏、台阶和原生投射物地形仍使用原版碰撞形状。没有恢复点地导航或修改原版玩家 AABB。 | 双人卡位、密集单位、窄门/楼梯、碰撞路径与皮肤切换。 |
| 漂浮、普通跳跃和击飞 | 脚下支撑面区分楼层，连续向上腾空保留起跳层，1.25格内为同层；落地/坠落重新采样，跨层需显式许可。当前只有标量支撑面，没有连续楼梯拓扑归并，楼梯上相差1.5格的单位仍分层。 | 跳跃/上坡/多层叠位/飞行持续技、楼层转换与 late tracking；楼梯行为保留待实机与玩法定稿。 |
| 三份稿中的适配名称不同 | 反馈原型固定 `heavy/assassin/shooter/explosive/tidal/elastic`；骨骼类型七组。受击配置可分别使用 `humanoid_heavy_65/80`，动作统一归 `humanoid_heavy_65_80`；旧尺寸型配置保留实际英雄解剖，不按尺寸误变人形。 | 所有职业、变招、换装和形态切换使用匹配的实际姿态，没有按名称猜测体型。 |
| 原总表和v6基础生命/双抗/移速不同 | v7 基础数值由独立显式配方更新，不以美术模型缩放改变判定；移速换算、末影龙双态及五阶延伸的具体值与生成目录一并记录。 | 实际有效属性、Buff修正、0级/满级、老存档加载以及主被动关闭。 |

圆环属于已明确的技能例外：骷髅、流浪者与岩浆怪的 `anchor:ground` 圆环使用目标中心，保留核心与环带之间的空隙；凋零骷髅Q、骷髅马骑兵Q的 `anchor:fixed` 近战环扫仍按受击圆接触。不得用全局扩大半径填平地面环的空隙。

`v7_skill_tuning.py` 在通用五阶/短位移增幅之后覆盖原稿明确的新值，避免把4.5格再次乘1.3。已独立对照的差异如下，仍须逐阶实测：

| 英雄 | 原稿明确值与本批覆盖 |
| --- | --- |
| 末影龙 | Q1半径3.0；Q2长4.0、裂晶减魔抗18；W1有效4.5；W2半径4.2；E白盾95；栖落护甲18/魔抗14；R起手免控10tick。 |
| 烈焰人 | E原130魔法紫盾改为独立来源键的130热浪白盾，保留原随阶白盾，炉棒状态维持16护甲并补12魔抗；视觉只按实际白盾来源租约显示。 |
| 闪电苦力怕 | W有效4.5格，路径与移动范围一致，不沿用旧通用增幅后的5.85格。 |
| 劫掠兽 | Q长3.8，E有效4格；R既有基础长度约7.7778×最大蓄力1.8=14格，不能再把基础直接改14造成满蓄力25.2格。终点半径3.8保留。 |
| 史莱姆 | R每段只放出两团胶，不让普通胶随区域脉冲重复产生；真实胶团可争抢规则保留。 |
| 恶魂 | R首脉冲加入原稿写明的径向击退；首脉冲门控与有伤害前提须由服务端决定。 |
| 八位漂浮英雄 | 盘旋龙0.75、凋零0.50、远古守卫者0.40、蜜蜂0.45、烈焰人0.40、恶魂0.80、守卫者0.45、幻翼0.65格。龙栖落以真实状态关闭悬高，骨骼与手持/拖尾共用偏移。 |

## 全34英雄映射

下表中的半径顺序为 **受击 / 选定 / 互推**，单位为格。`hurtProfile` 表示受击配置 ID，`feedback` 是六类打击感参数组；动作适配器按合法别名归入七组（重装65/80均归 `humanoid_heavy_65_80`）。所有技能列表包含被动、同槽变招及自动联动，完整数值仍由默认目录与同源配方负责。表内的源码简写均位于 `fullmod/`。

<!-- V7_HERO_TABLE_START -->
| # / 稳定职业ID | 原生解剖/外观与运行时钩子 | 受击/选定/互推 | hurtProfile / feedback | 技能生成模块及全部稳定技能ID |
| --- | --- | --- | --- | --- |
| 01 骷髅 `skeleton` | 保留白骨射手六骨骼；**H** | 0.65/0.95/0.35 | `humanoid_agile_65` / `shooter` | `tools/roster_v6.py`；`notch`、`shaft`、`shove`、`draw`、`palisade`、`kill_return`、`draw_impact` |
| 02 僵尸 `zombie` | 保留重装六骨骼；**H** | 0.65/1.05/0.35 | `humanoid_heavy_65` / `heavy` | `tools/roster_v6.py`；`frenzy`、`lunge`、`rend`、`ironhide`、`carrion`、`rot_resilience` |
| 03 苦力怕 `creeper` | 无臂四足火药体；**M** | 0.65/0.95/0.35 | `quadruped_beast` / `explosive` | `tools/v6_creeper.py`；`fuse`、`spark`、`leap`、`defuse`、`overload`、`anger_hit`、`anger_hurt`、`detonation_refund` |
| 04 末影龙 `ender_dragon` | 四足巨龙、展翼/栖落双网格；**M** | 0.80/1.65/0.50 | `floating_hover` / `explosive` | `tools/v6_dragon.py`；`crystal`、`breath`、`landed_jaws`、`sweep`、`seam`、`glide`、`cloud`、`crystal_followup` |
| 05 凋零 `wither` | 三首、厚肋、无臂腿；**M** | 0.80/1.45/0.50 | `floating_hover` / `explosive` | `tools/v6_second_batch.py`；`armor`、`skull`、`chorus_skull`、`brand`、`ward`、`chorus_break`、`storm` |
| 06 远古守卫者 `elder_guardian` | 独眼鱼躯、12棘、三节尾；**M** | 0.80/1.45/0.50 | `floating_hover` / `tidal` | `tools/v6_second_batch.py`；`spines`、`ray`、`reef`、`warding_tide`、`sanctum`、`spine_guard` |
| 07 坚守者 `warden` | 保留巨型双足；**H** | 0.80/1.35/0.50 | `humanoid_heavy_80` / `heavy` | `tools/v6_core_roles.py`；`vibration`、`tap`、`listen`、`pursue`、`sonic` |
| 08 蜜蜂 `bee` | 四翼六足花蜂；**M** | 0.55/0.85/0.35 | `floating_hover` / `elastic` | `tools/v6_core_roles.py`；`nectar`、`dust`、`wingbeat`、`flower`、`sting`、`nectar_return` |
| 09 烈焰人 `blaze` | 无腿核心、12棒三层；**M** | 0.65/1.10/0.35 | `floating_hover` / `explosive` | `tools/v6_core_roles.py`；`cage`、`salvo`、`updraft`、`stoke`、`furnace`、`heat_indicator_v6` |
| 10 洞穴蜘蛛 `cave_spider` | 八足低伏矿蛛；**M** | 0.55/0.80/0.35 | `arthropod_creeping` / `assassin` | `tools/v6_core_roles.py`；`poison`、`pinch`、`burrow`、`sac`、`mine` |
| 11 闪电苦力怕 `charged_creeper` | 无臂四足、双背塔；**M** | 0.65/1.00/0.35 | `quadruped_beast` / `explosive` | `tools/v6_core_roles.py`；`fuse`、`spark`、`leap`、`defuse`、`overload`、`anger_hit`、`anger_hurt` |
| 12 鸡骑士 `chicken_jockey` | 小僵尸+双足巨鸡一体；**M** | 0.55/0.95/0.35 | `mounted_duo` / `assassin` | `tools/v6_core_roles.py`；`frenzy`、`lunge`、`rend`、`ironhide`、`carrion` |
| 13 溺尸 `drowned` | 保留三叉戟人形；**H** | 0.65/1.00/0.35 | `humanoid_agile_65` / `tidal` | `tools/v6_core_roles.py`；`shoal`、`tines`、`riptide`、`shore`、`surge`、`drowned_tide_v6` |
| 14 末影人 `enderman` | 保留高挑六骨骼；**H** | 0.65/1.15/0.35 | `humanoid_agile_65` / `assassin` | `tools/v6_final_roles.py`；`gaze`、`ambush`、`borrow`、`hurl`、`afterimage`、`return_image`、`court`、`frenzy_step`、`rift_return` |
| 15 恶魂 `ghast` | 立方躯体、九条三段须；**M** | 0.80/1.55/0.50 | `floating_hover` / `explosive` | `tools/v6_fourth_batch.py`；`return_to_sender`、`tear`、`feint`、`updraft`、`salvo`、`cry_guard` |
| 16 守卫者 `guardian` | 独眼鱼躯、12棘三节尾；**M** | 0.65/1.10/0.35 | `floating_hover` / `tidal` | `tools/v6_second_batch.py`；`quill`、`thread`、`flick`、`scale`、`prism` |
| 17 铁傀儡 `iron_golem` | 保留重装巨型双足；**H** | 0.80/1.35/0.50 | `humanoid_heavy_80` / `heavy` | `tools/v6_third_batch.py`；`cracks`、`uppercut`、`poppy`、`repair`、`watch` |
| 18 杀人兔 `killer_rabbit` | 钢爪四足、长耳兔；**M** | 0.55/0.75/0.35 | `quadruped_beast` / `assassin` | `tools/v6_killer_rabbit.py`；`belly`、`roll`、`nap`、`sneeze`、`grove` |
| 19 岩浆怪 `magma_cube` | 无肢八层岩片+核心；**M** | 0.80/1.25/0.50 | `elastic_cube_gel` / `heavy` | `tools/v6_second_batch.py`；`hearth`、`splash`、`spring`、`vent`、`caldera` |
| 20 变异巨尸 `mutant_zombie` | 保留巨型双足；**H** | 0.80/1.40/0.50 | `humanoid_heavy_80` / `heavy` | `tools/v6_final_roles.py`；`frenzy`、`lunge`、`rend`、`ironhide`、`carrion` |
| 21 熊猫 `panda` | 四足圆熊、竹带掌绷；**M** | 0.80/1.20/0.50 | `quadruped_beast` / `heavy` | `tools/v6_final_roles.py`；`belly`、`roll`、`nap`、`sneeze`、`grove`、`tai_chi_strike` |
| 22 幻翼 `phantom` | 无腿宽翼骨鳐；**M** | 0.65/1.20/0.35 | `floating_hover` / `assassin` | `tools/v6_third_batch.py`；`nightfall`、`climb`、`dive`、`bank`、`flyby` |
| 23 猪灵 `piglin` | 保留弩手人形；**H** | 0.65/0.95/0.35 | `humanoid_agile_65` / `shooter` | `tools/v6_final_roles.py`；`nugget`、`bolt`、`barter`、`warrant`、`payout`、`bargain_bolt`、`bargain_ward`、`bargain_pearl`、`credit_return` |
| 24 猪灵蛮兵 `piglin_brute` | 保留重装斧手人形；**H** | 0.65/1.05/0.35 | `humanoid_heavy_65` / `assassin` | `tools/v6_third_batch.py`；`breach`、`axe`、`stamp`、`stride`、`fervor`、`anger_hit`、`anger_hurt`、`full_anger`、`axe_return` |
| 25 劫掠兽 `ravager` | 四足牛体、双角颚牙；**M** | 0.80/1.45/0.50 | `quadruped_beast` / `heavy` | `tools/v6_final_roles.py`；`cracks`、`uppercut`、`poppy`、`repair`、`watch`、`momentum_attack`、`momentum_skill` |
| 26 蠹虫 `silverfish` | 七节躯干、足/触须/三尾；**M** | 0.55/0.75/0.35 | `arthropod_creeping` / `assassin` | `tools/v6_third_batch.py`；`hide`、`gnaw`、`sidetrack`、`masonry`、`fault` |
| 27 骷髅马骑兵 `skeleton_horse_rider` | 保留骑手+骨马组合；**R** | 0.80/1.35/0.50 | `mounted_duo` / `assassin` | `tools/riders_v6.py`；`soot`、`edge`、`sidestep`、`scabbard`、`sentence` |
| 28 史莱姆 `slime` | 透明立方壳、实心晶核；**M** | 0.65/1.15/0.35 | `elastic_cube_gel` / `elastic` | `tools/v6_final_roles.py`；`molt`、`bank_shot`、`body_slam`、`springboard`、`quiver` |
| 29 蜘蛛 `spider` | 八足宽跨暗影蛛；**M** | 0.65/1.15/0.35 | `arthropod_creeping` / `assassin` | `tools/v6_core_roles.py`；`feet`、`pounce`、`spool`、`molt`、`snare`、`ambush_hit_v6` |
| 30 蜘蛛骑士 `spider_jockey` | 保留骑手+八足蛛组合；**R** | 0.80/1.35/0.50 | `mounted_duo` / `shooter` | `tools/riders_v6.py`；`notch`、`shaft`、`shove`、`draw`、`palisade`、`wall_ride_v6` |
| 31 流浪者 `stray` | 保留冰霜射手人形；**H** | 0.65/0.95/0.35 | `humanoid_agile_65` / `shooter` | `tools/v6_second_batch.py`；`rime`、`fletch`、`iceblind`、`snowshoe`、`thaw`、`frost_refund`、`frost_third_hit` |
| 32 凋零骷髅 `wither_skeleton` | 保留高挑剑手人形；**H** | 0.65/1.05/0.35 | `humanoid_agile_65` / `assassin` | `tools/v6_fourth_batch.py`；`soot`、`edge`、`sidestep`、`scabbard`、`sentence`、`execution_refund`、`parry_counter` |
| 33 僵尸猪灵 `zombified_piglin` | 保留金剑重装人形；**H** | 0.65/1.05/0.35 | `humanoid_heavy_65` / `assassin` | `tools/v6_fourth_batch.py`；`feud`、`sword`、`rally`、`drag`、`warrant`、`feud_return` |
| 34 掠夺者 `pillager` | 新增灾厄弩手、四膛武器；**P** | 0.65/1.00/0.35 | `humanoid_agile_65` / `shooter` | `tools/v7_pillager.py`；`magazine`、`powder_bolt`、`smokescreen`、`quick_slide`、`curtain_salvo` |
<!-- V7_HERO_TABLE_END -->

运行时钩子：**M** 为 `HumanoidCostumes → DefaultCostumes → MonsterCostumePose` 的怪物骨骼、动作和反馈链；**H** 为保留的六骨骼 `DefaultCostumes/PlayerActions`；**R** 在H基础上消费马/蛛坐骑层和实际步战状态；**P** 在H基础上使用 `PillagerRuntime/PillagerClient` 的真实弹仓、架炮和逐发动作。四条链均接入 `ClientHitFeedback`，状态/资源始终来自服务器。所有行再统一应用 `v6_progression_and_mobility.py`、v7基础数据/三半径/反馈；原稿明确技能差异通过 `tools/v7_skill_tuning.py` 在既有五阶与移动增幅之后覆盖，不改稳定ID。

原型与适配归属采用原稿逐英雄表优先于概览的写法：例如僵尸猪灵为 `humanoid_heavy_65`，不是概览中按灵巧人形划分的推断；六类原型的别名兼容和合法范围以 `FeedbackProfile` 的严格解析为准。

P2–P6 的骨骼与技能形变具有独立作者源；其他15位保留人形/双足巨坦或既有马/蛛组合。模型不存在第二套战斗实体。末影龙两套外观共用 `ender_dragon` 职业和同槽技能，以真实 `dragon_grounded` 状态切换。

鸡骑士E当前只有实际施法cue期间的脱骑表现，不能称为已经存在可持续的步战形态状态。骷髅马骑兵则有真实 `horse_dismounted_v6`，动作适配明确切到步战人形。二者均不改变单一战斗单位和归属。

## 反馈事实、隐私与预算

`feedback_v1` 携带事件ID、tick、目录revision、世界dimension、来源/目标/收益人实体ID及UUID、施法serial、事件kind/tier、伤害/护盾类别、实际数量、真实位置和方向。`ArenaHitFeedback` 只在实际HP变化、盾扣减/破碎/格挡、控制施加/解除、真实收益、实际落地或确认撞墙后发事实；普通起手与施法cue单独按serial去重。局部顿帧只暂停相应actor的表现时钟，服务端20Hz、全局世界、网络与输入继续。

公开命中/护盾/控制事件不携带状态ID、层数或私有标记详情；收益数量只发施法者与实际收益人。来源不可见时不附送其职业/技能，发包入队和刷新时都重新验证世界、目录、UUID与实际视野。控制量为韧性处理后的真实剩余tick，结束为相同机制的0量解除，不用新的命中推测状态。客户端再次按世界/目录/UUID/可见性验证并清理，瞬时不可见不会保留可渲染反馈。

代码预算：服务端队列最多2048、每观察者每tick最多64事件，施法索引最多4096；客户端去重ID最多2048、短效果128、数字64、反馈actor时钟/受击/闪白状态各256。局部停顿0–120ms并有180ms重触发保护。受击适配清单65536字节上限、至多64职业、运行时actor上限1024。以上是源码上限，不是实际网络吞吐或FPS/TPS测量。

三层声音由起手、接触材质和重击低频组成，音高仅在`.92–1.08`合法范围变化；用户正常声音分类和总音量继续生效。音效感知、混音是否贴合各英雄原稿、模型闪白与局部粒子停顿的最终表现仍需真实客户端录屏/音频判定。

## P0–P7 实施与验收分账

| 批次 | 工程实现的可检查对象 | 当前可认定证据 | 仍须实机的通过条件 |
| --- | --- | --- | --- |
| P0 | 34职业数据、三半径、楼层、鼠标排序/遮挡、权威判定、可见范围同步与热重载校验。 | 配方/目录比对、几何定向用例、编译、静态引用闭合；最终结果写本批进度。 | 全34英雄擦边、单位挡弹、墙门楼梯、多层重叠、双人互推与稠密单位实际结果。 |
| P1 | 四膛弹仓、固定15tick射击间隔、40tick空仓换弹、140tick离战补满、攻速转化、五阶Q/W/E/R、逐发/收炮输入、专属UI/模型/图标/VFX。 | 作者规则/稳定ID闭合、源码接线、双端编译、资源和包检查。 | 三支散矢同目标190%、第四发150%AD另加已损生命、爆点60%、E成功命中返冷却去重、R每次左键仅一炮/4键收炮/硬控中断及换弹顺序。 |
| P2 | 龙双态、12棒三层、四足无臂闪电苦力怕、四足攻城兽，技能形变/待机/VFX。 | 骨骼层级与原图引用、12棒计数、软件作者检查。 | 固定机位三视图及各阶段图像，龙两态、热量阈值转速、无臂动作、冲锋落地，不用配色相近代替轮廓。 |
| P3 | 苦力怕、凋零、远古守卫者、恶魂；三首/九须/尾鳍与非通用球盾。 | 独立网格/九须计数/显式技能场景。 | 首/须/尾鳍真实连续循环、护盾造型、法术与地形时序、多个确认落点及遮挡。 |
| P4 | 蜜蜂、守卫者、幻翼、鸡骑士；振翼、摆尾、骑手与鸡、E期间脱骑表现。 | 独立网格/骨骼/VFX/实际施法cue接线。 | 第一/第三人称、飞行循环、鸡E期间脱骑与动作恢复、人骑共同HP/盾/命中/控制/死亡/重生、晚追踪；骑兵持续步战另按真实弃鞍状态验证。 |
| P5 | 洞蛛、杀人兔、蠹虫、蜘蛛；足数/七节、贴墙姿势、潜行/免疫/假身。 | 八足/七节计数、原图引用、状态/技能来源检查。 | 攀壁90度姿态和落地恢复、小体型操作、无敌/潜行实际规则、假身归属、施加者私有毒层不泄漏。 |
| P6 | 岩浆怪八层、四足熊猫、史莱姆透明壳/实心晶核及体积守恒挤压。 | 八层独立骨骼、透明材质与形变源码。 | 八层展开、内核可见性、四足步态/翻滚、弹跳/受击/落地缩放、不穿模；缩放不改变真实判定。 |
| P7 | 全34英雄五触点、七组适配、版本化权威反馈、局部骨骼顿帧、衰减震屏、贴地锚点、收益回流、跳字去重与三层音效。 | 版本化codec、服务器实际结果接线、客户端消费/生命周期/预算、反馈配置与静态构建。 | 六盾吸收/破碎/格挡、实际收益、受控/击飞/落地、相机遮挡、声音辨识、三客户端、延迟、各显卡FPS与服务器TPS。 |

“工程接线完成”和“实际游戏通过”必须分别勾选。此文件不会因为静态工具退出0而把最后一列改为通过。

## 可复现的真实练习验收协议

使用同一份待验收 JAR，记录版本、JAR SHA-256、完整源码提交、Minecraft/Fabric/Java版本、资源包与客户端配置。离线练习角色可以使用三个不同玩家名进入同一练习服；需要三条真正独立连接，单客户端轮流切名无法验证同时可见性。既有练习世界目录 `fullmod/run/server/skeleton-practice/` 只是历史目录名，不能当成本批已测证据。本文提供协议，不自动启动、重启、部署或修改用户配置。

1. **场地与角色。** 在已有练习环境建立平地、整方块墙、门/栅栏/台阶、两层重叠平台、部分可放块/不可放块区。三端 A/B/C 分别为施加者、受术者、旁观者，均安装同版模组。OP 用 `/mobarena select <hero>`；`/mobarena dummy` 在瞄准位置生成1000HP木桩，原生木桩有高击退抗性，不能替代玩家击退/击飞用例。训练界面从0级逐级升阶；正常冷却与无主动冷却分开记录，资源、普攻间隔和被动冷却不受沙漏影响。
2. **全34英雄逐技能。** 对每位英雄先录静止/走动/普攻与被动，再从0级升至每个主动阶数，覆盖Q/W/E/R、同槽变招、最小/最大蓄力、引导脉冲、取消、打断、空目标/多目标与资源阈值。每次同时保存服务端实际HP/盾/资源/冷却变化和客户端显示；技能“进入施法”不等于伤害、状态或视觉正确。
3. **几何。** 在受击圆边界内外各取样，比较中心距和边缘距；穿透弹道依次放置两个敌人/同队/木桩/墙。鼠标重叠覆盖不同深度、同位置稳定排序、墙后与上下层。跳跃、悬浮、击飞与换皮肤重复同组样例；门/墙/楼梯只改变通行场景，不更换玩家 AABB。
4. **原图1:1。** 固定视场、镜头距离、投影方向、光照、背景和英雄朝向，拍正/侧/背视图；保留未裁剪原图。按起手、预警、释放、弹道、持续、命中截帧，记录 tick/帧时、阶数、形态、资源与确认目标。逐项比较轮廓、比例、部件数、65/15/15/5材质层级、颜色、形变、待机与四象限VFX；差异写清“待修正/参考未定义/通过”。作者空间预览另存并显著标 `SOFTWARE / AUTHOR SPACE / NOT IN-GAME`。
5. **三端私有标记。** A与C先后给B施加同一种可叠层状态，核对A只见A层、C只见C层，B仍见真实Debuff总层数/时间；包含独立来源层、合并层最后归属和掠夺者单层不祥之兆。分别净化、来源停用/换职、临时离开视野、目标尚未spawn、late tracking、重载、死亡/复活、断线重连和换世界。记录三端同一时刻截图与对应日志/包序号；检查新反馈通道没有旁路泄漏私有状态。
6. **真实地形与生命周期。** 放置部分成功的墙，核对只在成功CELL发光；天然同材质、失败CELL不亮。实际拆除、自然到期、区块卸载/重新跟踪、重载和换世界后核对租约。熊猫治疗范围单独核对，不能用完整蓝图当成功地形。人骑共享结算及龙双态同时覆盖死亡、重生、重连、换职、世界和目录scope。
7. **手感与六盾。** 依次触发普攻、技能释放、技能命中、被普攻、被技能五触点；六盾逐项覆盖吸收、击碎、弹道/法术格挡和真实伤害。无实际收益时不能飞回收益微粒，实际治疗/资源/金币/返冷却只出现一次。录屏同时检查局部骨骼停顿、远处相机衰减、连续命中不重叠跳字、音频三层和材质差异、受控姿态、击飞顶点/落地、相机近墙与视线遮挡。关闭特效Shader/使用回退路径重复核心用例。
8. **负载与延迟。** 同地图、同分辨率、同渲染距离和同机位，分别记录空场基线、常态战斗、密集持续区/私有印记/实际物件混合三种负载。每组预热60秒后采集120秒，至少记录帧时间p50/p95/p99、FPS、服务器tick耗时/TPS、在线人数、显卡/驱动/CPU/内存、实际RTT及丢包。分别在可用的不同显卡、正常网络及实际100/200ms延迟条件重复；未执行条件标未测，不把本机多窗口当不同显卡。收集预算降级是否停止额外CPU顶点工作、私有标记/地形/命中是否仍正确；没有原稿外自定性能数值即不擅自宣称达到某FPS门槛。

每条游戏记录建议存于 `target/v7-ingame/<JAR-SHA>/<hero>/<case>/`，含场景说明、三端截图/录屏、日志和结论；缺少真实运行证据就保留未验收。可由练习角色完成的用例尽量在本机同服执行，多人真实性、网络条件与显卡条件仍按实际设备/连接记录。

## 静态审计的重跑与限制

在仓库根目录运行：

```powershell
py fullmod/tools/v7_acceptance_audit.py
```

该工具只读取源码/JSON/PNG是否存在、比对独立资源和默认目录、检查34个ID/三半径/五阶/反馈ID/六阶段/19位怪物原图引用/骨骼层级/关键部件数；报告写入 `target/v7-acceptance-static.json`。它会报告跨英雄完全相同的几何（忽略颜色和标签）供人工复查，不能用“哈希不同”证明1:1还原。不会生成/改写美术、启动游戏、运行模拟战斗、改配置或对外发布。

报告固定标注 `STATIC SOURCE/RESOURCE CLOSURE — NOT IN-GAME`，游戏、图片、多端隐私和性能字段始终标记未由本工具验证。它补充而不取代 `validateCatalog`、作者 `--check`、原始资料包SHA、归档CRC与JAR/MRPACK一致性检查。旧骷髅严格作者像素差异仍须原样记录，不能添加容差或重写既有PNG掩盖。

## 当前验收记录

- [ ] 当前候选版全34英雄逐技能/逐阶、资源、控制、位移与输入取消实机。
- [ ] 当前候选版19位怪物、掠夺者、龙双态和技能形变/VFX固定机位原图对照。
- [ ] Shader/Mixin实际执行、回退、第一/第三人称与相机遮挡。
- [ ] 三条真实客户端连接的私有标记、热重载、late tracking、死亡/复活/重连/换世界。
- [ ] 多人持续负载、实际高延迟、不同显卡FPS/帧时间与服务器TPS测量。

以上是等待真实证据的清单；本批最终工程和静态检查结果另见[进度](../progress.zh-CN.md)，不能从它们推断这里已经通过。

2026-11-28最终源目录静态快照：`v7_acceptance_audit.py`通过，34/210/92、20怪物外观、30来源盾、精确原图路径、八悬高与七动作覆盖闭合；十九新图标原板SHA/97裁切/113PNG/100纹理别名的发行校验函数源目录probe通过。后者没有产生或验收JAR/MRPACK。正式编译、归档、发行哈希和Git交付另按本批统一整合记录。
