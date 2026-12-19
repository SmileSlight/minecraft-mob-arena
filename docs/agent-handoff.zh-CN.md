# MobArena 跨 Agent 交接

更新于 2026-12-20。当前工作区为 `main` 的双端 Fabric 模组。先读[v17 调整说明](acceptance/v17/README.zh-CN.md)和[52 名英雄技能表](acceptance/v17/kits.zh-CN.md)。历史记录见[立体地形与俯视战斗](acceptance/v16/README.zh-CN.md)、[v15 双地图与实测](acceptance/v15/README.zh-CN.md)、[相对血条与人机暂停](acceptance/v14/alpha3/README.zh-CN.md)、[旧世界人机开局修复](acceptance/v14/alpha2/README.zh-CN.md)、[19 人扩充与实测](acceptance/v14/README.zh-CN.md)、[上版镜头与名册核对](acceptance/v13/alpha5/README.zh-CN.md)、[alpha.4 加速与被动实测](acceptance/v13/alpha4/README.zh-CN.md)、[alpha.3 位移技能实测](acceptance/v13/alpha3/README.zh-CN.md)、[alpha.2 技能、装备和落点验证](acceptance/v13/alpha2/README.zh-CN.md)、[v13 兵线与防御塔](acceptance/v13/README.zh-CN.md)、[技能范围对照](acceptance/v13/range-review.zh-CN.md)、[裂晶峡谷对局说明与验证范围](acceptance/v11/README.zh-CN.md)、[英雄重构与验证](acceptance/v12/README.zh-CN.md)和[技能手册](acceptance/v12/skills.zh-CN.md)。早期 60 Hz 和骨骼方案保留在[设计文档](design-bundles/v10-60hz-skeleton-moba/README.zh-CN.md)。

| 接手时要找的东西 | 当前基线 |
| --- | --- |
| 源码仓库与开发分支 | [SmileSlight/minecraft-mob-arena · main](https://github.com/SmileSlight/minecraft-mob-arena/tree/main) |
| 开发版本 | `0.17.0-alpha.1`，Minecraft Java 1.21.11，Java 21，Fabric Loader 0.18.4，Fabric API 0.141.6+1.21.11。分层战斗 60 Hz，房间时钟 20 Hz。战斗协议 v9，房间消息 v1。两端使用同版模组。 |
| v17 英雄调整 | 32 名近战英雄的普攻距离为 1.90–3.15 格，20 名远程英雄为 6.3–8.8 格。 |
| v16 地图与操作 | 裂晶峡谷改用存档与 GLB 合成的布局 v8，春日深渊采用立体桥。更新战术图、移动和普攻衔接、回城与英雄光照。 |
| v15 双图 | 两份 GLB 经 Blender 处理后转为方块地形。裂晶峡谷和春日深渊均已在隔离双端完成单人加九名人机开局验证。 |
| v14 alpha.3 | 血条按观察者的敌我关系显示。人机局支持全房真人表决暂停或继续。无人在线的房间在 3 分钟后释放。 |
| v14 名册 | 补齐 19 种怪物，共 52 名英雄，含原版怪物分类全部 44 种。训练、商店、禁用与选人可点「只看新英雄」。俯视默认 24 格。v8 客户端需升级。 |
| v13 alpha.4 | 11 名英雄调整加速与被动，内置技能已移除方块标签依赖。追击可接强化普攻，溺尸与蠹虫能在任意地面主动创造强化条件。 |
| v13 alpha.3 | [31 条直接位移](acceptance/v13/mobility-review.zh-CN.md)中重构 6 条。幻翼 Q 的夜羽与猪灵易物 E 的珍珠延迟生效，末影龙空中 W 沿途挂裂晶，猪灵蛮兵 E 在终点破甲，蜘蛛骑士 E 起跳留网，蜜蜂 W 优先救队友。 |
| v13 alpha.2 | 33 名英雄分组审阅，重点调整连招条件、跳落选点、岩浆怪熔流带、技能特效与装备攻速和暴击收益。七个圆形跳落技能已在隔离双端核对。 |
| v13 alpha.1 | 兵线绕塔、强制位移、飞弹抵达结算、防御塔热度、建筑受伤限制、商铺点击、补刀与炮兵助攻反馈。审阅 33 名英雄的技能范围，调整其中 14 名英雄的 17 个技能。 |
| v12 功能 | 多层吸收盾共用一个半透明护罩，尺寸适配受益者的外形。俯视时用左键普攻，右键查看可见英雄。俯视战斗栏缩小，左侧默认八项属性，点击展开完整数据。见[截图与验证](acceptance/v12/README.zh-CN.md)。按 MobArena-Rework 调整 33 位英雄，[成长与冷却](acceptance/v12/levels.zh-CN.md)。更新 157 个动作、区域和连锁特效、预览、状态可见性、人机选招与分路装备。 |
| 开发版名册 | 52 名英雄共有 208 个主动技能，技能目录包含 290 条记录。[生产目录](../fullmod/src/main/resources/data/mobarena/mobarena/catalog/default.json) |
| 开发版产物路径 | [双端 JAR](../fullmod/dist/mobarena-0.17.0-alpha.1.jar) · [客户端 MRPACK](../fullmod/dist/MobArena-Fabric-0.17.0-alpha.1.mrpack) |
| 用户试玩实例 | `0.16.0-alpha.1` · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/78bef9a/fullmod/dist/mobarena-0.16.0-alpha.1.jar) · [客户端整合包 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/78bef9a/fullmod/dist/MobArena-Fabric-0.16.0-alpha.1.mrpack) |

## v17 alpha.1 交接 · 2026-12-20

按 16.24.1 的 173 名英雄分职业统计属性，结合本项目的地图与命中半径调整。仓库只收录汇总数据。核对单个英雄时查阅[逐英雄技能表](acceptance/v17/kits.zh-CN.md)。每名英雄有四个主动技能栏位，统计时应区分栏位数和目录记录数。

## v16 alpha.1 交接 · 2026-12-19

`rift` 布局 v8 使用提供的 Minecraft 存档还原方块材质、道路、河道和营地。GLB 提供山脊高度与边缘崖面。`abyss` 沿用布局 v7 的单路，增加立体桥。工具位于 `fullmod/tools/maps/`，存档地形读取见 `anvil.py`，峡谷与桥梁分别见 `classic.py` 和 `bridge.py`。新战术图由 `tactical.py` 从最终方块列生成，供峡谷预览和小地图共用。已移除 4K 地表贴面。

`VoxelTerrain` 处理通行、视野与战术锚点，`ImportedVolume` 读取 `*.blocks.gz` 逐层布图。保留 `rift_v6.vox.gz`，供 `MatchTerrain` 和 `BasinPalette` 识别旧峡谷。峡谷保留 v3 至 v6 的迁移，深渊保留旧高度图迁移。预检不匹配时停止布图，勿强制覆盖人工建筑。

- 闪现的墙体中线与合法落点见 `ArenaLanding`。近墙遮挡、镜头跟随见 `CameraOcclusion` 和 `MobaCameraFollow`。塔条锚定和小地图阵营色分别看 `MatchTowerBar`、`MatchMiniMap`。
- 俯视下普攻先停步再选目标，移动解除锁定。施法后服务端复核原目标和射程，再决定是否续打。检查 `BasicTargetOrder` 和 `SkeletonClient`。掠夺者的腕部握姿和弩口使用 `PillagerWeaponPose`。
- 回城的引导和到达按房间时间推进。对照 `RecallTiming`、`RecallVisuals`、`RecallPose` 与 `RecallArt`，复查打断、暂停和视野限制。英雄光照与本轮功能的实测范围见 [v16 验收记录](acceptance/v16/README.zh-CN.md)。

## v15 alpha.2 交接 · 2026-12-19

防御塔优先级由 `MatchUnits.towerOrder` 在小兵出手前判定。塔皮从 `MatchRooms.damaged` 的实际扣血回调结算，`TowerPlating` 保留已破层数，销毁时补结末层。绘制见 `MatchTowerBar` 和 `MatchTowerFall`，倒塔事件仅发给本方和当时有视野的进攻方，按房间时间推进。野怪血条见 `MatchDistantUnits.campBar` 及 `CampBarHeight`。

OP 可在对战大厅选择地图后建房，或用 `/moba create rift` 和 `/moba create abyss`。空参数默认 `rift`。房间列表与玩家快照均携带 `mapId`、`mapName`。峡谷复用 Z=8192 的旧图区域，深渊使用 Z=8704，各房间的地图槽、人机身份和计分板队伍分开管理。

`MatchMap` 的四参数构造器按地图键载入 `VoxelTerrain`。`rift` 有上中下三路及野区，`abyss` 只用中路，没有野区。深渊保留五个内部席位以区分人机身份和 Tab 行，实际作战分路由 `MatchRoom.lane` 统一返回 `mid`，符文和装备推荐使用 `HeroRoles.bridgeRole`。转换与实测说明见[双图记录](acceptance/v15/README.zh-CN.md)。

## v14 alpha.3 交接 · 2026-12-19

`HealthBarStyle` 统一近景、远景和查看面板的血条关系。小地图和模型保留阵营色。`MatchRoom` 的比赛时钟和管理计时分开，后者继续处理投票、重连和清理。技能、护盾和单位用 `ArenaServer.now(entity)`，客户端对应 `MatchClient.gameTime` 和 `visualNanos`。网络位移包继续按世界时间估计传输延时。空服休眠时由 `MatchVacancyMixin` 每秒检查一次，重连先清理已过期席位。验证和已知限制见[本次记录](acceptance/v14/alpha3/README.zh-CN.md)。

## v14 alpha.2 交接 · 2026-12-19

旧世界可能持久化上一场 AI 的计分板归属。房间编号每次递增，地图槽和人机身份会复用。保留 `MatchBot.spawn` 中对在线名及各维度实体的校验，`MatchTeams.enrollBot` 只迁移可识别的旧对局人机，不清空旧队。回归时用保存过人机局的世界副本，连续建房两次，并用自定义队伍占名检查保护分支。详情见[复现与结果](acceptance/v14/alpha2/README.zh-CN.md)。

## v14 alpha.1 交接 · 2026-12-18

当时用独立账号和世界静音验证了 19 名新英雄的普攻和 76 个主动技能。真人组队、完整推基地和逐英雄手感尚待验收。

用 `/hub training` 进入训练场，普通玩家可试用全员。对局遵循解锁条件，原有英雄顺序保留。名册以 `data/mobarena/mobarena/catalog/default.json` 和同目录下的 `professions/` 为准。目录大小上限见 `CatalogLimits`，旧版 v8 的 524288 码元上限无法容纳新版名册。不要把旧版 JAR 与新版同时放入 mods 目录。

新英雄沿用现有等级系统，P 随等级成长。施法表现查 `ExpansionScenes`、`ExpansionVisualsA/B` 和 `LayeredAnimator`。幻术师的替身方向由 `TargetCastRules` 预览，僵尸疣猪兽 E 可选近点。多名来源的同类控制和削弱，按归属保留连招资格，属性效果按原规则取值。详见[新英雄与构建](acceptance/v14/README.zh-CN.md)和[裸装比较](acceptance/v14/balance.zh-CN.md)。

## v13 alpha.4 交接 · 2026-12-17

- 分清触发时点。僵尸 E 和洞穴蜘蛛 W 看首次有效普攻，流浪者看命中前的目标控制，蠹虫 Q 看出手时的伪装或已有的本人枯竭印记。苦力怕 W 的烟幕跟随施法者，守卫者 W 的减速留在出手位置。
- 溺尸 W、E 的强化取决于涌潮或本人的潮汐区。预览、自动选敌、人机与实战共用 `DrownedTideRules`。蜘蛛和蜘蛛骑士按 `ClimbSurface` 判断可攀墙面。坚守者脚步声纹最多两层，第三层可由出手补足。
- 新增状态时先对齐 `statuses` 与 `catalog/default.json` 的 ID，再运行同步脚本。检查 HUD 图标和动作，运行 `PackagedSkillScenesTest` 验证完整场景配置，避免影响其他英雄的特效。

## v13 alpha.3 交接 · 2026-12-17

- `ArenaSkills` 先核对闪烁落点，再消耗资源。检查 `motionEffect` 时按起点、路径、终点区分触发条件。`ServerMotion.DashStep` 返回实际移动段，末影龙每次飞掠对每敌只结算一次，猪灵蛮兵被打断时不触发终点破甲。
- 蜘蛛骑士看起跳处第一次触网时是否有本人 W 标记。蜜蜂看落点范围内的队友及 `soloShieldScale`。两者各自保留选点和触发逻辑。
- 动作查 `animations/<hero>`、`ActorAnimatorStore` 和 `LayeredAnimator`。双翼查 `RigSocketRegistry` 与 `WingMobilityVisuals`。复测对照[实机画面](acceptance/v13/alpha3/README.zh-CN.md)核实预览位置、命中时刻、实际受益者和收势。当前证据来自隔离训练场，友军和敌方英雄由模拟玩家扮演，尚无真人对局胜率样本。

## v13 alpha.2 交接 · 2026-12-17

- [逐项改动与验收](acceptance/v13/alpha2/README.zh-CN.md)汇总技能、特效和装备。当前技能表见[技能及各阶数值](acceptance/v12/skills.zh-CN.md)。分组分析见[近战战士](acceptance/v13/fighter-review.zh-CN.md)、[前排](acceptance/v13/frontline-review.zh-CN.md)、[刺客](acceptance/v13/assassin-review.zh-CN.md)、[施法与连招](acceptance/v13/mage-review.zh-CN.md)、[射手](acceptance/v13/marksman-review.zh-CN.md)和[辅助](acceptance/v13/support-review.zh-CN.md)。
- `TargetCastRules.cursorLanding` 区分圆形落地技和起跳留场、定长冲锋等技能。`LandingPath` 让双端按同一顺序尝试有支撑、可到达的落点。史莱姆 W 和幻翼 E 仍用已有的地面选点。核对 `ArenaSkills`、`ServerMotion`、`ClientArenaGeometry` 与 `MatchBotCombat` 时，同时检查位移终点、命中区域和表现中心。
- 岩浆怪 E 在 0.3 秒预警后形成 8.5×2.2 格固定熔流带，生效 2 秒。检查 `Page2HeroVisuals` 的地面层和 `HeroVfxParticles` 的区域采样。当时溺尸 W、E 使用水域判定，alpha.4 已改为涌潮和自身潮汐区。
- [攻速与暴击](acceptance/v13/equipment-review.zh-CN.md)使用推荐装和明确的英雄等级比较。四名常规射手 18 级六件套的普攻期望秒伤平均下降 26.05%，不含技能输出，未统计胜率。交接时原测试双端尚未重启，隔离训练场记录不代表玩家实例已切换版本。

## v13 alpha.1 交接 · 2026-12-17

- 兵线移动由 `MatchUnits` 管理。`MatchTowerPath` 负责绕开存活防御塔的基座，`MinionMotion` 处理技能推拉和击飞。检查临时位移结束后能否在合法位置落地、恢复寻路。
- `MatchMissile` 以 20 Hz 追踪目标，抵达才结算。`MatchProjectiles` 只画获准看到的弹道。塔对英雄的基础伤害由 150 增至 240，同一座塔每层热度增伤 50%，最多三层，连续 5 秒未命中英雄清空。切换英雄不清热度。英雄对建筑只允许 `ArenaServer.weaponHit` 的直接普攻伤害，防止技能附伤借用普攻身份。
- `MatchShopInteraction` 识别己方商铺，沿用服务端购物资格。`CannonAssists` 记录炮兵损血贡献，`MinionBountyFeedback` 按实际入账显示个人补刀或助攻金币。隔离实机已确认绕塔、击飞回线、连续塔伤、建筑保护、商铺点击、飞弹抵达、补刀和助攻反馈。
- [技能范围审阅](acceptance/v13/range-review.zh-CN.md) 列出 132 个主动技能与 9 个变招的判定依据。复查改动请同时看单英雄定义、总目录和 `HeroRangeReviewTest`，距离以 v13 数据为准。

俯视角鼠标在 `SkeletonClient.overheadPress` 分流。查看目标的拾取与可见性在 `InspectionTarget`，双端 `HeroInspection` 通过可选的 `Wire.Inspect` 和 `Wire.Inspected` 通信。只在选中时每秒约 5 次读取当前目标，失去视野清空。个人施加的印记由客户端合并自身已获准的计数。v12 alpha.3 双端构建和 170 项测试通过，见[操作与隔离实测](acceptance/v12/README.zh-CN.md)。

## 5v5 接续入口

登录后使用 2 号栏罗盘或 `/moba`。OP 建房勾选电脑补位，可选简单、普通、困难。峡谷由真人优先选路，深渊免选分路，两张图都由真人先选英雄。单人电脑补位的禁用、选人和符文不限时，其他房间依次为 25 秒、每人 30 秒、60 秒。用 `/hub runes` 或潜行右击 2 号栏罗盘在王城预设符文。按 P 或在己方泉水点击商铺购物，H 回城，Z 和 X 插眼，按住 Tab 看双方战绩。左键拖动小地图，在远景中点击地面即可走过去。死亡后 1–4 跟随同队，空格回到自己或死亡地点。默认俯视角为正北，背包可切换本局镜头。

- `MatchPhaseClock` 以 -1 表示不限时，等待玩家主动跳过或锁定。地图生成工具在 `fullmod/tools/maps/`，两张图的地形与对局坐标保存在 `fullmod/src/main/resources/data/mobarena/maps/`。`BasinPlan` 仅用于布局版本 5 的旧图迁移。
- `Progression` 与 `HeroProfile` 负责 18 点成长和旧档校正。`SkillValues` 读取随阶冷却。`ArenaFields` 负责区域触发，`StatusPulse` 维护周期结算。英雄只用直接普攻拆建筑，保留兵线保护和先后顺序。
- `MatchRoom` 开局固定单人模式与两队真人名单。`MatchBallot` 处理投票与掉线，`MatchBotRecovery` 管理撤退与回线。两者都有回归测试。单人可用 `/moba leave`，多人用 `/moba surrender`。
- `MatchMiniMap`、`MatchHud` 和 `MatchObservation` 负责小地图和远景。远景点地经 `MatchWalk`、`MatchPath` 转成移动输入。远端地形和静态建筑可以公开，动态单位只取队伍可见数据。`MatchUnitRig`、`MatchLaneArt`、`MatchCampArt` 共用近远景单位模型。峡谷旧图迁移由 `MatchTerrain` 逐列预检，勿直接覆盖有人工改动的槽位。
- `RuneBook` 管组合和推荐，`RuneTemplates` 持久保存模板。调整符文次序时需迁移旧编码。`MatchRunes` 和 `RuneEffects` 管本局锁定和触发，`RunePanel` 管交互。装备走 `MatchBuilds`、`MatchItems`、`MatchEconomy` 和 `MatchEquipmentEffects`。图集生成入口在 `fullmod/art/BuildRuneAtlas.java` 和 `BuildShopArt.java`。符文背景由 `BuildRuneObservatory.java` 生成。
- `MatchScorebook` 按队伍视野提供 `MatchScoreboard` 数据。敌人离开视野后只保留曾见等级与装备，个人标记不进公共面板。修改共享状态时核对 `ArenaStatuses.reading` 的私有过滤。
- 大厅从 `server/HubServer` 进入，`HubProfile` 持久保存原练习角色，`HubTraining` 与 `MatchParticipant` 分别保存临时训练和比赛的返回状态。`/hub outside` 取回原档。`HubEconomy` 与 `MatchEconomy` 分别负责局外收藏和单场装备。
- `MatchBot` 使用独立的 Fabric FakePlayer。`MatchBotTactics`、`MatchBotCombat`、`MatchBotPath` 和 `MatchBotLoadout` 分别控制决策、战斗、寻路、出装和插眼。`MatchUnits` 管理兵线前摇、追击与丢失视野，`MatchThreats` 负责范围。角色渲染走 `HeroSkins`，建筑渲染走 `visual/MatchStructureArt`。

- 游戏逻辑从 `server/MatchRooms`、`MatchRoom` 和 `MatchParticipant` 开始。UI 从 `client/MatchClient` 进入。分路与物品由 `match/HeroRoles` 和 `MatchItems` 维护。
- `fullmod/tools/build_v10_batch{2,3,4,5}_*.py` 记录历史模型和动作。当前版本的技能关键帧直接维护在 `assets/mobarena/animations`，重跑旧脚本会丢失修改。批次数、实现和实测范围见[v11 说明](acceptance/v11/README.zh-CN.md)。

## 历史验收 · 0.9.0-alpha.6 的前两页技能

按标准窗口每页 8 位计算。窗口更矮时选角界面会重新分页，复现问题时直接记英雄名、技能槽和形态。

| 页 | 本批英雄 | 游戏截图 |
| --- | --- | --- |
| 第一页 | 蜜蜂、烈焰人、洞穴蜘蛛、闪电苦力怕、苦力怕、溺尸、远古守卫者、末影龙 | [第一页总览](acceptance/v9/two-roster-pages/in-game/page-1.jpg) |
| 第二页 | 末影人、恶魂、守卫者、铁傀儡、杀人兔、岩浆怪、变异巨尸、熊猫 | [第二页总览](acceptance/v9/two-roster-pages/in-game/page-2.jpg) |

- **实现覆盖 109 项。** 16 个普攻、64 个基础主动、5 个变招、24 个被动或关联触发。108 项有本轮独立动作配置，蜜蜂 R 沿用专用时间线。逐招表列稳定 ID、四段时序、时钟来源、输入缓冲、投影骨点和特效预算。[逐招表](acceptance/v9/two-roster-pages/skill-matrix.zh-CN.md)
- **实机拍到 69 个主动和变招。** 五阶训练角色施放，每招均保存服务器释放记录及观察端 Minecraft 画面。另有裸地与毒网上的洞蛛 W 对照。单张截图能证实那一帧的外观，整段动作流畅度、不同阶数及全体被动仍有各自的验证范围。例如溺尸 R 的连续伤害有服务器记录，单张图中后两跳的连线仍难辨认。[逐招图册](acceptance/v9/two-roster-pages/in-game/README.zh-CN.md) · [截图索引与时点](acceptance/v9/two-roster-pages/in-game/coverage.json)
- **关键时序有独立输入实测。** 最终构建中，蜜蜂 Q 第 2 tick 遭嘲讽时保留资源。溺尸 Q 第 8 tick 命中。溺尸 R 扣一次资源、播放一次出手，四段命中间隔 15 tick。闪电苦力怕 Q 按 Esc 后进正常冷却，目标保持满血。更早一轮另有蜜蜂 Q 接 W 的提前输入记录。[逐次输入与服务端事件](acceptance/v9/two-roster-pages/native-inputs/README.zh-CN.md)
- **等待用户实际判断的部分。** 重点是俯视时材质是否清楚、空放是否仍能看完整招、前后摇是否跟手、收招走位能否自然衔接。仓库已有的是实现、定向实测和照片。截至此交接尚无用户对前两页整体点头的记录。其余 17 位沿用各自已有实现，本轮四阶段逐招改造范围为前述 16 位。测试全程静音，听感未评。[十二项检查及边界](acceptance/v9/two-roster-pages/guideline-review.zh-CN.md)

## 已定的玩法和美术规则

| 主题 | 接手后应保留的行为 |
| --- | --- |
| 镜头与输入 | 俯视保留左、右侧观看，默认俯角 56°、独立 FOV 42°。用屏幕方向的 WASD 行走，移动转身，攻击朝目标出手。锁定镜头可用 Ctrl + 滚轮调距。League 模式使用 1–4 对应英雄的 Q/W/E/R，键盘 Q/E 是召唤师位，R/T/F/G/V/B 是六个装备位。默认控制模式的技能键为 2–5，V 切换俯视。 |
| 攻击与施法 | 普攻距离和攻速是英雄属性。俯视下左键点中射程内的敌方英雄、小兵、野怪或可攻击建筑后可以松开鼠标，随后按攻速继续攻击同一单位。走位、施法、目标失效或离开射程会中止。技能短按松开即放，按住看私有范围并手动瞄准。地面技悬停敌人时，预览与释放取脚下的同一有效落点。可选技能自动瞄准按敌方玩家优先于怪物选目标。 |
| 查看英雄 | 俯视时右键点可见的友方或敌方英雄（含电脑），在左上角查看实时属性、生命、资源、装备和公开状态。再右键点同一英雄、右键点空地或点关闭按钮可收起。失去视野自动收起。技能瞄准和插眼期间右键优先取消当前操作。 |
| 判定与视觉模型 | 在同一战斗层按水平面判定。受击、鼠标选中、单位互推各有独立半径。普攻按两圆边缘，点人技能默认按圆心距离，弹道与受击圆相交，地面区域用技能自己的形状规则。地形碰撞、楼层与视线另算。时装可以任意塑形。实体感网格只负责显示，能挡人或挡弹道的技能墙由服务端规则另行创建。[判定细则和楼梯边界](todo/v7-geometry-audit.zh-CN.md) |
| 成长与 HUD | Q/W/E 五阶，R 在 6、11、16 级各开放一阶，Ctrl + 对应键加点，未学习有锁，被动随角色养成。详细面板悬停看简述、Ctrl 看详细数据。技能图标用高清 2D，级数用图标下五格或三格显示，右上角显示消耗。生命绿色，法力蓝、能量黄，怒气和温度有各自渐变。战斗中保留状态图标和计时，移入鼠标不展开说明。背包和 Tab 仍可查看状态。头顶血条黑底短刻度，自己绿、友方蓝、敌方红。 |
| 吸收盾 | 以受益者为单位绘制光滑的半透明护罩，按其外观调整尺寸。保留各类护盾配色和独立格挡动作。显示一层护罩时，服务端仍按原规则抵扣伤害，角色碰撞和弹道判定不变。 |
| 特效与动作 | 每招按角色骨骼从合理部位发出，保留有材质的立体网格、光效和粒子三层。空放也要有可读的起手、主效和散去。用地面投影交代真实命中区，护盾按英雄机制做外形。旧文档中的 1 tick = 50 ms，当前引擎每步约 16.67 ms，旧时间量经 EngineClock 换算，前摇、生效、硬直、可取消尾帧独立配置。蓄力、引导和延迟区域各自已有时钟，避免重复等待或重复扣费。声音调用有独立起手、命中与余音阶段。[制作准则及结构图](design-bundles/skill-frame-guidelines/vfx-and-frame-timing-guidelines.zh-CN.md) |
| 练习与战场 | OP 在练习场可切换冷却、资源和训练等级。加入正式比赛后禁用训练道具，离场恢复。怪物死亡保留经验与英雄成长奖励，取消物品掉落。怪物尸体短留后沉降，玩家尸体保留到复活，二者无碰撞。战斗召唤物主动寻找敌方玩家，其次怪物。诱饵和假身按各自技能设计触发。[操作与 HUD](../fullmod/README.md) · [v9 试玩反馈清单](todo/playtest-feedback-v9.zh-CN.md) |
| 文案与表现 | 简述讲招式做什么，Ctrl 版补数值、控制、解除条件。用中文解释实际生效的机制，内部标签留在代码里。技能改动要同步简介、详细说明、状态词条和图标。时装参考用户给的三视图。改外形要同时看俯视剪影、正侧比例和动作中的骨点。[195 条文案对照](acceptance/v9/first-page/skill-copy.zh-CN.md) · [八套三视图改模](acceptance/v9/eight-costumes/README.zh-CN.md) |

下面几个英雄有专用规则，修改通用逻辑时可用它们复核。

- 蜜蜂 R「舍命护巢针」甩尾 180°，第 5 tick 五针出手并支付资源，接蜂巢地阵及友方护盾。第 8 tick 可接 W，第 11 tick 可接其他操作，第 18 tick 自然收招。用户指定这一招沿用重制版本。普通和闪电苦力怕 Q 满蓄 40 tick 自动引爆，Esc 或普攻取消也进正常冷却。普通 R 为十字、闪电 R 为斜 X，地面预警和服务器命中共用方向。[专项规格、图片与实测](acceptance/v9/bee-sting-and-creepers/README.zh-CN.md)
- 连续选点跳砸的是**变异巨尸 R**。普通僵尸 R 召唤防火尸潮。洞蛛 R 的网向指定方向慢慢推进，洞蛛 W 在自己的 E/R 网上有独立加速和足部亮丝。末影人的隐身保留自己和队友的可见性，敌方玩家及怪物丢失目标。末影龙有飞行和落地两套动作与变招，当前厚头、胸腔、后折翼以用户最后确认修改方向的参考图为依据。[v9 规则](todo/playtest-feedback-v9.zh-CN.md) · [洞蛛、龙与头顶血条](acceptance/v9/first-page/README.zh-CN.md) · [隐身敌我实测](acceptance/v8/alpha1/README.zh-CN.md)

## 改哪里

路径以仓库根目录为基准。本分支的 `AGENTS.md`、`docs/progress.zh-CN.md` 和模组 README 保留多代历史，先读顶部对应发行版，再按问题找代码。

| 工作 | 主要入口 |
| --- | --- |
| 名册、数值、技能文案 | 以 [professions](../fullmod/src/main/resources/data/mobarena/mobarena/professions) 和 [内置目录](../fullmod/src/main/resources/data/mobarena/mobarena/catalog/default.json) 为准，使用 [v11_match_balance.py](../fullmod/tools/v11_match_balance.py) 检查成长、技能阶数并同步内置目录和数值表。旧批次作者仅用于追溯历史。 |
| 施法、普攻、资源和规则 | [ArenaSkills.java](../fullmod/src/main/java/dev/mobarena/fullmod/server/ArenaSkills.java)、[ArenaCombat.java](../fullmod/src/main/java/dev/mobarena/fullmod/server/ArenaCombat.java)、[CastRecovery.java](../fullmod/src/main/java/dev/mobarena/fullmod/server/CastRecovery.java)。服务器负责命中、资源、冷却、取消与生命周期。共享战斗契约和引擎在根目录 `mob-combat-api` 与 `mob-combat-engine`，由 Fabric 构建引入。 |
| 俯视操作、HUD、动作 | [SkeletonClient.java](../fullmod/src/client/java/dev/mobarena/fullmod/client/SkeletonClient.java) 是全英雄客户端入口。[MobaCamera.java](../fullmod/src/client/java/dev/mobarena/fullmod/client/MobaCamera.java) 控镜头，[CombatHud.java](../fullmod/src/client/java/dev/mobarena/fullmod/client/CombatHud.java) 绘制 HUD，[CastFrames.java](../fullmod/src/client/java/dev/mobarena/fullmod/client/CastFrames.java) 解析动作节奏。 |
| 技能时序、场景与时装 | [page_frame_profiles.py](../fullmod/tools/page_frame_profiles.py) 编前两页逐招时序。`fullmod/art/page_timing_fx_a.py` 至 `page_timing_fx_d.py` 编场景层。[build_native_skill_scenes.py](../fullmod/art/build_native_skill_scenes.py) 生成资源，[NativeSkillScenes.java](../fullmod/src/client/java/dev/mobarena/fullmod/visual/NativeSkillScenes.java) 绘制。[时装作者与原画位置](acceptance/v9/eight-costumes/README.zh-CN.md) |

## 换电脑构建与试玩

新检出可以直接用已提交的生产资源编译。以下是 Windows PowerShell 流程。在 macOS 上用 `./gradlew` 和 `python3` 替代 `.\gradlew.bat` 和 `py`。开发启动器依赖 JDK 21，首次运行会下载 Gradle 和 Minecraft/Fabric 依赖。

```powershell
git clone --branch main https://github.com/SmileSlight/minecraft-mob-arena.git
Set-Location minecraft-mob-arena/fullmod
.\gradlew.bat compileJava compileClientJava validateCatalog test remapJar
```

调整平衡时先改 `professions` 和相关 `statuses` 文件，再在 `fullmod` 依次运行 `py -B tools/v11_match_balance.py --write`、`node tools/build_hero_guide.mjs --skip-fingerprints`。不带 `--write` 可复核同步结果。0.12.0-alpha.2 的 39 个测试类共 166 项通过。加速与被动的隔离双端验证范围见[alpha.4 验收记录](acceptance/v13/alpha4/README.zh-CN.md)。避免用旧版全量生成器覆盖后续精修。发行命令为 `py -B package_playtest.py build/libs/mobarena-0.17.0-alpha.1.jar --skip-checksums`。根目录 Maven 与 `playtest/Start-*` 属于历史 Paper 路线。

双端用两个终端，工作目录均为 `fullmod`。先将测试实例 `run/client/options.txt` 的 `soundCategory_master` 设为 `0.0`。用户已同意该测试服 EULA。新电脑首次恢复主练习场用第一条命令，看到服务端 `Done` 后运行第二条。以后沿用现有世界可直接运行 `py play.py server`。

```powershell
py play.py server --accept-eula --restore-checkpoint
py play.py client
```

- **开发练习场**为 `127.0.0.1:25566`，默认本地 OP 为 `ArenaTester`。`/mobarena kit` 给练习选角道具，`/mobarena select bee` 直选蜜蜂，`/mobarena leave` 退选。正式房间通过 `/moba` 加入，按比赛规则共同禁选。`/moba leave` 只退出房间。
- **用户自己在玩的世界**为独立的 `25568`，角色 `VictimB`。该世界用清单中的 `manualPlaytestCopy` 单独恢复。上述命令只恢复主练习场。仓库快照于 2026-11-28 18:35（UTC+8）用 alpha.4 保存，主服 74 个文件、人工副本 86 个。已有世界优先，快照之后的进度以本机世界为准。自动测试用独立副本和账号，保留人工角色的位置、养成与背包。生成或编译会改动正在使用的 Loom 类路径，先让相关客户端正常退出、服务端保存并正常停服。[双存档清单](../fullmod/checkpoint/manifest.json)
- **验收与发布**保持客户端静音，跳过哈希审计和多人性能压测，保留人工世界。提交源码、当前 JAR/MRPACK、进度和实测边界到同一 GitHub 仓库。[进展与历次交付](progress.zh-CN.md)
