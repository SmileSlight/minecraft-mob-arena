# MobArena 开发交接

## 当前开发版 · 2026-12-20 · 0.17.0-alpha.1

[v17 调整说明](docs/acceptance/v17/README.zh-CN.md) · [52 名英雄技能表](docs/acceptance/v17/kits.zh-CN.md)

52 名英雄共有 208 个主动技能，技能目录包含 290 条记录。32 名近战英雄的普攻距离为 1.90–3.15 格，20 名远程英雄为 6.3–8.8 格。按 16.24.1 的 173 名英雄分职业统计属性，结合本项目的地图与命中半径调整。仓库只收录汇总数据。用户试玩实例仍为 `0.16.0-alpha.1`。

主线为 `main` 的 `fullmod/`，Minecraft Java 1.21.11 双端 Fabric，Java 21。地图与操作见[立体地形与俯视战斗](docs/acceptance/v16/README.zh-CN.md)、[v15 双图与体素地形](docs/acceptance/v15/README.zh-CN.md)、[相对血条、暂停与空房](docs/acceptance/v14/alpha3/README.zh-CN.md)、[人机席位恢复](docs/acceptance/v14/alpha2/README.zh-CN.md)、[新增 19 名英雄与隔离验收](docs/acceptance/v14/README.zh-CN.md)、[上版镜头与名册核对](docs/acceptance/v13/alpha5/README.zh-CN.md)、[alpha.4 加速与被动重构](docs/acceptance/v13/alpha4/README.zh-CN.md)、[alpha.3 位移技能与实测](docs/acceptance/v13/alpha3/README.zh-CN.md)、[位移审阅](docs/acceptance/v13/mobility-review.zh-CN.md)、[alpha.2 技能与装备调整](docs/acceptance/v13/alpha2/README.zh-CN.md)、[兵线与防御塔](docs/acceptance/v13/README.zh-CN.md)、[英雄技能范围](docs/acceptance/v13/range-review.zh-CN.md)、[跨端交接](docs/agent-handoff.zh-CN.md)、[对局实现与验收](docs/acceptance/v11/README.zh-CN.md)、[v12 英雄重构](docs/acceptance/v12/README.zh-CN.md)和[技能表](docs/acceptance/v12/skills.zh-CN.md)。沿用战斗协议 v9，双端同步更新，分层战斗 60 Hz，对局时钟 20 Hz。大厅用 `/hub menu`，对局使用 `/moba`，训练用 `/hub training`。王城符文用 `/hub runes`。单人电脑补位禁用、选人、符文不限时，其余房间符文 60 秒。Q/W/E 五阶，R 三阶（6/11/16），每级 1 点。调整职业、状态后在 fullmod 下运行 `py -B tools/v11_match_balance.py --write` 和 `node tools/build_hero_guide.mjs --skip-fingerprints`。新地图通过 `MatchMap` 和 `VoxelTerrain` 读取碰撞与战术坐标，`ImportedVolume` 提供逐层方块。`BasinPlan` 仅用于识别和迁移布局版本 5 的旧峡谷。旧图迁移保留逐列预检。练习档案、王城、临时训练与单场比赛分层保存，`/hub outside` 恢复原练习档案。实测使用隔离客户端，禁止用玩家角色跑自动化。直接构建已提交资源，旧生成器可能覆盖新版动作或技能，修改时核对当前脚本与内置目录。保留已有世界与人工玩家，验证时静音。下文 v9 及更早交接仅供查阅。

开局流程为准备、禁用、选人、配置符文、开战。符文模板按玩家保存，符文效果和 Tab 历史仅限本局。远景可显示静态地形和固定建筑外形，敌人、野怪和实时增益要遵守队伍视野，私人印记只走原私有通道。改动地图时同步检查 `fullmod/tools/maps/`、`VoxelTerrain`、`MatchMap`、`MatchTerrain`、小地图和远景绘制，保留旧图预检与迁移。发布前在 `fullmod` 运行 `compileJava compileClientJava validateCatalog test remapJar`。发行目录只保留同版 JAR 和 MRPACK，使用 `package_playtest.py` 的 `--skip-checksums` 参数。

v16 峡谷布局 v8 来自提供的 Minecraft 存档，按方块材质还原道路、河道与营地，再用 GLB 补足崖面。深渊布局 v7 使用立体桥。地图资源保留 `*.vox.gz`、`*.blocks.gz` 和旧图迁移用的 `rift_v6.vox.gz`。峡谷战术图由 `fullmod/tools/maps/tactical.py` 生成。已移除 4K 地表贴面，勿用旧版转换命令覆盖新资源。迁移需要保留峡谷旧版 v3 至 v6 及深渊原高度图的逐列预检。

使用 `/moba create rift` 创建三路裂晶峡谷，`/moba create abyss` 创建单路春日深渊。不传地图名时默认峡谷。两种地图均为 5 对 5。新房间须显式指定地图键，三参数 `MatchMap` 构造器仅描述旧图。深渊仅用中路，保留五种内部席位供人机身份和 Tab 行使用。

v14 alpha.3 里，所有战斗期限使用所属房间的时钟。服务端用 `ArenaServer.now(entity)`，客户端用 `MatchClient.gameTime(raw)` 或 `visualNanos(rawNanos)`。网络校时、投票、掉线和空房检查保持独立。空服休眠检查见 `MatchVacancyMixin`。队伍配色与相对血条分别维护，改动时同时检查近景、远景和查看面板。

v14 新增 19 名英雄，查找入口为「只看新英雄」。游戏注册表覆盖见 MonsterRosterTest。更新动作、特效与图标前阅读 v14 验收页内生成顺序。增益来源判定见 ArenaStatuses.reserveSingle、OwnedStatusTest。按键和双端验证使用独立测试世界，测试代码不得打入产物。

v13 alpha.4 的内置技能不依赖方块标签。溺尸的强化冲锋按出发时的涌潮或本人潮汐区锁定，双端共用 `DrownedTideRules`。攀壁看 `ClimbSurface` 的碰撞面。僵尸和洞穴蜘蛛的强化普攻由 `ArenaServer` 的直接武器命中触发。新增状态要同步 `catalog/default.json`、图标和相关特效，完整场景表校验见 `PackagedSkillScenesTest`。

v13 alpha.3 的位移效果按起点、实际路径或实际终点结算。幻翼 Q、猪灵易物 E、末影龙空中 W 和猪灵蛮兵 E 看 `ArenaSkills.MotionPulse` 与 `ServerMotion.DashStep`，蜘蛛骑士 E 看首次触网，蜜蜂 W 看受盾者。改动作时同步检查预览、命中特效和被打断后的收势。

v13 alpha.2 的圆形跳落分两类。岩浆怪 W、蜘蛛 Q、杀人兔 Q、蜜蜂 W、凋零骷髅 E 用 `TargetCastRules.cursorLanding` 识别，预览和服务端共用 `LandingPath` 查找可达落点。史莱姆 W 和幻翼 E 保留地面选点机制。改距离时核对近点、超出上限、障碍、二段和人机选择，命中圈应在实际落点。岩浆怪 E 用固定熔流带，每个敌人只触发一次。装备收益参照[统一口径](docs/acceptance/v13/equipment-review.zh-CN.md)，没有真人胜率样本。

v13 的塔弹、射手兵和炮兵弹道由 `MatchMissile` 推进，在抵达时结算，客户端 `MatchProjectiles` 仅展示有视野的飞行段。塔的热度按塔和房间时钟记录，换英雄不清空。小兵绕塔和强制位移分别看 `MatchTowerPath`、`MinionMotion`。英雄拆建筑只接受直接普攻，注意 `ArenaServer.weaponHit` 与附加伤害的区分。炮兵助攻看 `CannonAssists`，补刀和助攻提示只按实际到账发给获奖方。商铺点击入口为 `MatchShopInteraction`，交易仍由服务端校验。

同一受益者的多层吸收盾共用一个光滑的半透明护罩。护罩尺寸按受益者的外观调整，与碰撞判定分开。调整特效时保留盾种配色、格挡动作和服务端逐层抵扣规则。复测时留意非人形、坐骑和大幅度动作下的模型穿插。

俯视战斗中，左键锁定可攻击目标，右键查看可见的敌我英雄（含电脑）。右键优先取消技能瞄准和插眼。保持远景点击地面移动，第一人称操作不变。目标面板只显示服务端授权的当前公开数据，失去视野就收起，不用 Tab 的历史数据补齐。战斗中的状态图标不触发悬停说明，背包和 Tab 保留主动查看。

俯视角的详细 HUD 在 `CombatPanels` 维护。属性简表和展开面板共用局部坐标，修改尺寸时同时检查悬停、加点、技能拖放及点击拦截。属性图标由 `fullmod/tools/RenderCombatStats.java` 生成。

v12 覆盖名册四页。手册与成长表由上述同步脚本生成。角色分路和简述在 `HeroRoles`，人机技能与装备在 `MatchBotCombat`、`MatchBotLoadout`。调整技能时核对 `ArenaSkills` 的执行分支与对应的 `Page1HeroVisuals` 至 `Page4HeroVisuals`、`ActorAnimatorStore` 和 `animations/<hero>`，注意预览、服务器判定与实际命中特效使用同一方向和时点。英雄 JSON 保留旧技能 ID，以兼容练习档案。

## 历史交付 · 全名册技能打磨

Fabric 0.9.0-alpha.7 覆盖全部 33 位英雄的动作、特效、地形影响、HUD 消耗角标与多项机制修正，见[本版改动与验证边界](docs/acceptance/v9/alpha7-full-roster-polish/README.zh-CN.md)。改招前先读[技能制作准则 v2.0](docs/design-bundles/skill-frame-guidelines/vfx-and-frame-timing-guidelines.zh-CN.md)；英雄 JSON 改动须同步 `catalog/default.json`。

## 上次交付 · 名册前两页技能

Fabric 0.9.0-alpha.6 的范围和启动说明见[阶段与特效验收](docs/acceptance/v9/two-roster-pages/README.zh-CN.md)。前两页按标准八人分页；蜜蜂 R 走独立的已验收路径。调整通用阶段前先核对已有的蓄力、引导与地面预警时钟。

## 上次交付 · 蜜蜂尾针和苦力怕蓄爆

Fabric 0.9.0-alpha.5 的[参考与时序](docs/design-bundles/bee-sting/skill-spec-08-bee-r-sting.zh-CN.md)和[试玩交接](docs/acceptance/v9/bee-sting-and-creepers/README.zh-CN.md)记录蜜蜂 R、两种苦力怕 Q 与闪电苦力怕 R。改动地面示意时一并核对服务端命中方向，改动蓄力时核对满蓄、主动取消和迟到松键三条入口。

## 上次交付 · 八英雄三视图重塑

Fabric 0.9.0-alpha.4 的原画、网格、头像、渲染与打包入口见[八英雄模型交接](docs/acceptance/v9/eight-costumes/README.zh-CN.md)。这八套默认时装由 `fullmod/art/v7_monster_shapes.py` 中的 `REFERENCE_AUTHORS` 选择模型作者，使用 `reference-updates/eight-heroes` 中以英雄 ID 命名的原图。角色的游戏内受击与移动规则由原有战斗代码负责。

## 上次交付 · 地面技能光标修复

Fabric 0.9.0-alpha.3 的工程入口和静音实机验收在 [地面选点热修](docs/acceptance/v9/ground-aim/README.zh-CN.md)。选中单位的身体瞄点与脚下地面点用途不同；改动施法时同步核对客户端范围圈、松键坐标和服务端实际区域。人工角色仅随原世界正常保存、退出与重开。

## 上一交付 · 首页复验与末影龙整形

Fabric 0.9.0-alpha.2 沿用协议 v8。请从 [本版接续与实机画面](docs/acceptance/v9/first-page/README.zh-CN.md) 开始。首页特效仅覆盖八位英雄，训练参考见 [原生画面](docs/acceptance/v9/first-page/gpu-gallery.zh-CN.md)。两份用户龙形参考保存在 `docs/art-concepts-v7-monsters/reference-updates/`，以参考龙的施法体态为准，第二份用于加厚比例对照。静音，保留本地世界，不向人工客户端发送试玩操作。下列 v9 和更早的段落记录原批次交接。

## 当前在做：用户试玩反馈 v9（2026-11-28）

**2026-11-28 16:26 用户复验追加（最高优先级，与下文冲突时以此为准）**：见 [`docs/todo/playtest-feedback-v9-addendum-2026-11-28.md`](docs/todo/playtest-feedback-v9-addendum-2026-11-28.md)。六点摘要：①技能特效必须是 **粒子+光效+实体网格叠加**，上一轮把原光效删掉换成实体模型的做法要 **返工**，先只交英雄名册第一页给用户验收；②头顶血条几乎满血却显示空槽、按参考图显示黑槽、密集短刻度及敌红友蓝己绿，精确生命值只给本人；③俯视选定目标后的持续自动攻击实测未生效；④末影龙胸腔放大两倍、飞行时翅膀中段向后折并收窄；⑤洞穴蜘蛛R范围过小、蛛网未沿指定方向缓慢蔓延、站在网上需独立特效；⑥全技能描述不得残留旧机制文字。

最新完整范围见 `docs/todo/playtest-feedback-v9.zh-CN.md`，覆盖基本操作/HUD、动作、6组模型及全英雄具象VFX/若干技能重设计。用户明确澄清连续选点跳砸是 **变异巨尸R**，普通僵尸R仍尸潮且召唤物防火。当前基线fc7e126，本轮生产产物0.9.0-alpha.1/协议v8，33英雄/195技能/91状态；双端构建与144项纯逻辑验证通过，定向实机另看docs/acceptance/v9及dist/verification-0.9.0-alpha.1.json，不得宣称全英雄GPU验收。八个既有作者分工：live_client_fixture=HUD/OP；action_adapters=动作/视觉时钟/原版受击弹开；costume_engine=形状/武器；cave_native_fix=规则A和Validator；moba_move_facing=规则B；native_visual_wave12_review=规则C；geometry_qa=共享形状/预览；native_visual_p2_review=具象VFX/粒子/视觉尾迹。根拥有ArenaSkills/ArenaCombat/ArenaFields/ArenaObjects/ArenaSummons/ServerMotion、SkeletonClient和统一生成。源码/资源/双端构建已完成，不覆盖运行的开发类路径；后续生成/build之前仍须正常保存停服停客户端，保留人工进度。禁止hash与多人性能沿用，勿操纵VictimB。新增规则用v9_roles_a/b/c纯内存作者，旧v8作者保留，根新roster_v9统一接线。用户之前已授权20并行槽位，本轮复用现有8代理，不自行开子代理。

## 当前交付：Design v8 全英雄技能重制

用户已提交 `mobarena-v8-handoff-package.zip` 并要求实际调整全34英雄技能、全角色技能前摇/释放/后摇、末影龙更细长且宽翼/滞空肢体自然、末影人隐身自己/友军可见而敌人和怪物丢失视野。原ZIP及115个展开文件在 `docs/design-bundles/v8/`。JSON不是空文件：34英雄属性/半径/图片完整，Dragon/Enderman/Piglin有共8条变招技能描述，其余31个skills_v8数组为空；技能须与完整Markdown交叉读取，不能忽略JSON。用户明确确认**保留五阶，沿原四档线性步长外推第五阶**。个别新文档槽位变化（如Phantom W/E）按新设计接线，主技能ID保持稳定；用户新龙外观/已放大蠹虫要求优先包内旧体型表。旧时钟双方案Context仍不属于本次任务。

当前源码及产物为 **`0.8.0-alpha.1 / 协议 v7`**，34英雄、199技能记录（145手动/变招）、101状态。双端编译、目录与重映射通过，同版JAR/MRPACK在 `fullmod/dist/`，不包含临时验证工具。当前仍在 `codex/v7-arena-geometry`，未声明合入main；实际发布以Git ref为准。六个作者 `v8_roles_a..f.py` 由 `roster_v8.py` 统一合成，再接 `v8_cast_timings.py`。默认只内存合成，`--write` 才写生产JSON并移除退休状态。禁止旧v6/Paper名册覆盖v8。

美术顺序：锁定Pillow13环境，修改龙才运行 `hero_costumes.py --styles ender_dragon ender_dragon_grounded`，随后 `v8_skill_icons.py`、`v8_catalog_bindings.py`、`build_native_skill_scenes.py --skip-fingerprints`。新binding作者保留PNG、武器、时装及手持case，显式映射20个helper、裁14退休绑定、修42个动作；不要用旧roster_v5_art或其hashpin入口覆盖。NativeScene全34/199按真实新规则接线，183组几何、最大870面/层及1374面/阶段、约2.66MB。龙翼展7.440格、翼膜扩大、身段收细，新增趾关节及飞行姿态；完整原图保真仍须审图。

原服25566与独立25568已原生启动，新客户端已实际入服。临时夹具首轮空命令上下文NPE只影响两自动角色，修复夹具后重开通过，不归因玩家数据或发布包。独立服真实实体验证隐身敌我/怪物丢目标、免控不净化、减速免疫保留并恢复层、一次物理瞬反；自己/友军可见、敌方不可见的真实GPU照片已保留。一次新版骷髅Q输入tick1593520，真实cast反馈tick1593523，客户端收到同serial区域；不外推所有技能/阶数/连招。临时夹具正常停服后移除。人工25568 VictimB只正常保存退出与重开，不被测试、TP或改养成。所有客户端静音；当前开发JVM使用Loom类路径，生成/编译前必须正常停其全部JVM。

原alpha.8写入的主74文件与人工81文件独立快照进入 `fullmod/checkpoint/manifest.json`，不含其后自动测试和人工实时变化，已有世界优先。源码实现/产物/定向实测与全量游戏验收分列，见 `docs/todo/hero-redesign-v8.zh-CN.md`。不恢复旧全技能/召唤试玩矩阵，不跑多人性能，不做哈希审计；下方v7及更早数值、命令与验收结论仅保留历史含义。

## 最新追加范围（2026-11-28，alpha.8已实现）

用户要求缩小技能倒计时/消耗数字；新增无碰撞尸体（怪物短留后沉降、玩家至复活）；重做蠹虫矿纹、蜂后外形及更大且双态姿势正确的黑龙；补俯视普攻的真实前摇/命中/后摇与全身动作；怪物死亡不再掉落物品，保留经验和角色成长奖励，玩家掉落规则不变。技能试玩仍暂停，只做本次明确要求的普攻/尸体等定向验证。

**用户最新明确“不要再做什么哈希检查了”。覆盖本文历史严格摘要/作者 --check/发行摘要审计要求，本轮不再执行这些检查。** 仅正常生成变更资源、双端编译和必要的定向功能验证。后续结果和是否已部署/推送须据实记录；下方 alpha.7 是上一交付基线。

当前源码/产物为 **`0.7.0-alpha.8 / 协议v6`**，双端编译、目录及重映射通过，50个Mixin。两服与两自动客户端原生启动成功；已看到拉弓/收弓、猪尸体沉降消失及无物品掉落/保留经验球、玩家英雄尸体至复活、资源重载重建。三种新外观有选定GPU照片；落地龙与全英雄普攻阶段未做全量游戏验证。详见[alpha.8记录](docs/acceptance/v7/alpha8/README.zh-CN.md)。人工VictimB已沿用原25568世界重开，不给其发送测试命令；自动角色已正常退出0。世界快照为更新前alpha.7写入的74/69文件，不含本轮自动测试后的变化。源码、双端JAR/MRPACK、快照和进度一起提交到v7分支；推送状态仍以实际ref为准。

## v7 上一交付基线（alpha.7）

当前 v7 接续分支为 **`codex/v7-arena-geometry`**，本机开发版本为 **`0.7.0-alpha.7 / 协议 v6`**，34英雄、210技能记录、92状态。alpha.6检查点为 `c3b1e01`，包含俯视WASD/56°与42°、蠹虫2.5倍视觉、13人形/两坐骑及各波改模、凋灵骷髅巨刃、受控召唤索敌移动。alpha.7在原生世界就绪后补发授权外观，保留旧协议/客户端清理。**双端编译、目录、重映射及发行检查通过：6224资源、493类、47Mixin、1029派生美术；提交/推送以实际Git ref为准**。[双端JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.7.jar)、[客户端MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.7.mrpack)与[静态报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.7.0-alpha.7.json)同版交付。用户仍授权仓库发布及保进度重启，**最新要求已暂停技能试玩，后续可能重制；禁止继续自动施法、召唤战斗/全技能回归，不把未验项改成通过**。模型/镜头非施法检查与技能验收分列。

先读[当前进度](docs/progress.zh-CN.md)、[工程映射](docs/todo/fabric-v7-mapping.zh-CN.md)、[分账 TODO](docs/todo/hero-redesign-v7.zh-CN.md)及[v6遗留验收](docs/todo/hero-redesign-v6.zh-CN.md)。alpha.3 已有屋顶 GPU 与选定三端隐私场景的真实记录，alpha.4 的 34 英雄摄影仅 26 项完成流程、8 项因暂停界面中断，且修模前照片不能验收 alpha.5。alpha.5 已在独立服务端完成首次升阶、正常退出0、同UUID重连首包序号1和角色进度保留的定向实证；完整 GPU 对照、逐技能逐阶、功能隐私与其余生命周期回归仍进行中，不能从编译、源码 fixture 或软件预览推断全量通过。**多人性能项按用户验收决定通过，未实测；不再继续该项测试，也不作为本轮阻塞。** 历史同机限帧数据保留原范围，不扩写为跨 GPU 或压力测试结论。主动最高五阶，同槽变招继承基础槽，存档兼容四阶。

玩法仍用 `fullmod/tools/roster_v6.py` 统一生成，禁止旧v5/Paper名册作者覆盖当前目录。模型用 `hero_costumes.py --v7` 加retained15个定向style；完整命令见[美术作者顺序](fullmod/art/README.md)。凋灵骷髅先 `retained_weapons.py` 再 `roster_v5_art.py`，保留拒绝覆写护栏；严格 `--check`。只在 `fullmod/` 定向构建，不构建根Maven。世界/角色快照见[manifest](fullmod/checkpoint/manifest.json)：原服与人工25568副本均在更新alpha.7前正常保存，独立恢复且已有世界优先。**当前25568的VictimB已由用户手动试玩，禁止测试脚本驱动/TP/模式/养成回滚，也不以其手动变化判产品失败。** 如进行获准的非施法模型检查，只用ActorA/ObserverC并置远处2000区域；25566原服仍不得被脚本驱动。所有客户端静音，临时探针/原始数据留 `target/`。

## 历史 main / v6 交付快照（2026-11-27）

当时的交付分支为 `main`：完整 v6 基线、beta.9/beta.10 源码与产物通过 [PR #6](https://github.com/SmileSlight/minecraft-mob-arena/pull/6) 合入；v7 原稿、原图、五个资料包与TODO通过 [PR #7](https://github.com/SmileSlight/minecraft-mob-arena/pull/7) 合入。该历史快照版本为 `0.6.0-beta.10 / 协议 v6`，当时尚未实现掠夺者、19位怪物重制和v7新反馈；此句不描述当前alpha.2开发分支。原始实现基线 `ba2d4d14669250d7f3fbb1579f5ad20c4ca31801` 保留，真实合并SHA与边界见[历史发布记录](docs/progress.zh-CN.md#2026-11-27发布记录)。

## 参考 Context（非待办）

用户要求 [Minecraft 高频战斗双方案](docs/context/tps-dual-scheme/README.md)仅作为 `CONTEXT_ONLY` 背景资料归档。全引擎60Hz与世界20TPS + 独立64Hz战斗均未采纳、未实施或验证；不加入 `docs/todo/`、v7排期或当前功能承诺。原稿中的推荐、代码、命令和M1–M4里程碑不是本轮开发指令，不能据此自行调整引擎/战斗时钟、线程、协议、碰撞或现有技能规则；需要用户后续明确新任务。原ZIP与14份展开文件按原始字节保留，索引和校验和见[Context目录](docs/context/README.md)。

## 历史 v6 开发约定

下列数量、批次限制与工具说明记录beta.10当时情况；其中真实来源、隐私、20Hz裁定、单一骑乘单位与预算边界继续适用，当前版本/接续分支和实机授权以上方v7段落为准。

当时为33职业、205技能记录、87状态；三个 `fullmod/art/vfx_scenes_*.py` 显式定义每技能阶段，`build_native_skill_scenes.py` 生成 `native_skill_scenes.json`、报告与参考摘要。`NativeSkillScenes` 优先原生GPU网格，保留显式 `itemModel` 和 `clientFx.scene:none` 覆盖以及Shader不可用的旧模型回退。姿势/时装不改变玩家碰撞箱或骑乘单位归属；视觉按本地帧率，伤害仍由服务器20Hz裁定。

`ClientRegions.Sample` 是真实中心/目标/时序/朝向/蓄力/拖线来源，路径朝向取当前段切线。目标链和命中层数读 `SceneStatusPackets.Target`，不猜客户端最近敌人。消费Buff保存在CastLease与Region语义旗标，命中recent层仅给接触特效，不能续状态。原生特效8 MiB文件与结构/类型/几何预算加载校验失败应退回旧效果。全帧8192面，状态优先2048，真实物件预留512；预算耗尽须停止CPU顶点变换。

`HeroResourceView` 只投影实际actor/状态/命中/召唤物，`HeroResourceBars/Labels` 根据职业替换主条或添加副条/离散槽。恢复与衰减必须读 `ArenaCombat.resourceRegeneration(ArenaServer.now())`；0级/停用被动不能假显示积势。苦力怕50为参考刻度、85为当前实际强化阈值，不因UI另改规则。鸡骑士仅统计自己召唤的鸡；骑兵momentum以服务器实际值为准。不得把商店金币当战斗金粒。

敌方可叠层mark/debuff的圈环/计数只读发送给本人连接的 `private_marks_v1`，从真实activeLayer归属投影，不广播私有包。独立层按来源、直接合并层按实际最后归属处理；净化、来源关闭、换职/世界与重载撤销。临时不可见只隐藏客户端标记，不立即销毁有效授权，未spawn最多200tick待匹配。受术者自己仍有真实Debuff层数/时间，旧模型回退也不能漏私有标记。

临时地形只按 `terrain_scene_v1` 中真实成功放置的CELL坐标和租约渲染，不扫描天然同材质方块。`ClientTerrain` 与 `ArenaFields` 按wall ID重放/更新/撤销，持续光缝不得早于墙寿命结束。Panda治疗域可独立于实际放块成功，不得用完整墙蓝图假冒成功地形。

beta.10该批未跑单测、未构建根Maven、未启动Minecraft或设置EULA/部署，只执行定向构建和静态检查。当前已获授权的v7静音实机安排见顶部。软件预览始终明确 `SOFTWARE / AUTHOR SPACE / NOT IN-GAME`，不能代替客户端Shader、Mixin、多人与图片保真验收。HTML保留既有全英雄只读图鉴，当前不生成网页模型演示或刷新HTML。

**旧骷髅严格作者复现缺口已在限定环境解决。** 隔离Windows AMD64 / CPython3.11.8 / Pillow13.0.0 / libjpeg-turbo3.2.0下，完整 `hero_costumes.py --check`、`--v7 --check` 和 `roster_v5_art.py --check` 均严格通过，原PNG/模型资源未改。Pillow12.2.0中8296像素/9592通道差1可重现，定位于 `cloth/shaft` 的BOX重采样输出；两环境JPEG解码相同，不能归咎JPEG解码或推断最初生成环境。依赖锁见[作者说明](fullmod/art/README.md)、`fullmod/art/requirements.txt`与`requirements-windows-cp311.lock`，官方Windows cp311 wheel SHA已锁定。其他平台/CPU/Python构建尚无同等复现证据；不加容差、不重画旧素材。历史失败记录保留其当时含义。

详细 HUD 开启时由 M 打开/关闭个人背包，关闭详细 HUD 后恢复用户原版背包键（League 简版用 C）。不修改用户全局键位、不接管聊天或其他界面，M 手势的按下/松开状态独立于战斗热键。MobArena 状态/管理员提示统一标记为 `CombatFeedback.NOTICE`，详细 HUD 不显示这些动作栏白字，原版消息与简版提示保留。快捷栏第 8/9 格的训练徽记/调试退出在个人背包（创造模式限 Inventory 页）可空光标左右单击，和持物右键共用 `ControlItemActions`；升级仍打开原训练界面，不是直接加一级，服务端 OP 边界不变。

## 历史 Fabric 0.5.1 约定

以下0.5.1版本、名册、v5工具和发布记录保留历史含义；与顶部当前v7约定冲突时以顶部为准，不能执行旧名册作者覆盖当前目录。历史工作版本与发布目标为 **0.5.1 / 协议 v4**，合入通道为 `main`。[历史交接](docs/handoff-fabric-0.5.1.zh-CN.md)保留33职业、194技能、72状态的快照。`ArenaCatalog` 原子加载与同步数据包，`HeroProfile` 保存各职业成长，ID与资源路径一致。`NativeCombatActor` 实现共享 `CombatActor` 并挂在实体runtime attachment上，全局表仅为迭代索引。HP只由原版扣减；`NativeDamageMixin` 和 `PlayerNativeDamageMixin` 在原生许可的 `actuallyHurt` 增量处规划外来伤害，prepared owned hit不再重算，原生玩家独立HP路径也必须覆盖。

`PlayerActions` 驱动玩家六骨骼/整身/双手，142 个正槽位主动/变招与 33 套武器动作有绑定。`DefaultCostumes` 支持原生模型、骑手图层、变种覆盖层及六骨骼 ItemModel；装饰不改变玩家碰撞箱或创建真实骑乘。新七职业 GUI PNG 明确继承同族旧图，不声称新绘图标。`GpuSkillFx` 使用原生管线、帧时钟、Ribbon、贴花、独立 bloom 和局部折射；`ClientRegions.Sample.definition()` 为模型/GPU 提供同一份蓄力倍率、拖线长度与引导时间的运行时几何。即时释放使用带 actor/serial 的 `ClientRegions.Release`，结束后 60 tick 缓存只供视觉，不能延长伤害租约。只有视觉按帧更新，规则仍 20Hz，禁止恢复高频视觉实体位置广播。

`ClientControl` 拦截移动/跳跃/攻击，服务端包与行为同时校验；玩家禁锢不能每 tick teleport，物品使用不能补偿基础移速。`ClientMotion` 只在真正 CAST 的安全即时自主位移预测，preview/延迟/光环/目标依赖/状态条件不先移动；预测期间只发送旋转，不发送预测坐标。`ServerMotion` 校验整个碰撞体、路径、边界和已加载 chunk；小误差仅视觉平滑。固定强控优先于 fear/grab steering，打断 voluntary motion，但保留外部击退、击飞及重力。队列输入捕获 world、catalog generation 与 classScope lease，重载/换职/换世界不得续跑旧 CAST。

技能自动瞄准槽 35 默认关闭；开启后攻击性技能在服务端按玩家优先、怪物其次、队伍/射程/条件/弹道/可见性选目标。普攻由输入指令支配。`actionFacing` 短租约保留出手朝向。默认数字键 2–5 持住预览、松键释放，右键取消立即回 1。League 模式沿画面方向 WASD 移动，1–4 英雄技能、Q/E 召唤师技能、R/T/F/G/V/B 装备技能、详细 M/简版 C 背包、右键朝光标单次普攻。主背包槽 27 详细 HUD、17 League 控制、16 镜头解锁、15 镜头侧向；镜头侧向默认左侧，16 只在 League 显示。各槽独立保存偏好和原物。光标在 HUD/状态区的点击不能穿透为世界指令。45° / 11 格相机可配置。

`CombatStats` 读取权威 actor 有效属性与实际每 5 秒恢复。个人背包只隐藏护甲槽绘制/点击，不删除原装备或改槽索引。`BattleLoadout.Provider` 预留六装备、两召唤师技能与金币，默认禁用。v6 协议使用原生 WASD 输入与服务器已有强控校验，取消客户端路径和服务端点地导航。

`SkillLifecycle` 支持充能与多段冷却，`ArenaSkills` 支持蓄力、定型直线、可中断引导、生命成本、属性联动、命中/击杀冷却返还、真实伤害和斩杀；`ArenaSummons` 提供有界原生实体 AI/脆弱假身。`oncePerCast` 防止召唤、切相或一次性资源节点随区域/引导脉冲重复。`cooldown` 的 `target:enemy,recipient:self,requireHit:true` 只认本次成功伤害，不能靠另一人的同 tick tag。`ArenaShields` 支持六种盾；黑盾阻止新控制、不自动净化，法术盾抵挡整次技能，弹道盾不挡普通范围伤害，同名被动容量盾不叠加，重伤不削盾。死亡续战/复活、完整分身镜像、敌方技能复制尚未实现，不把灵感当验收清单。

所有输入共用正序号与 world/generation/scope 校验。选职/退出仍仅 OP 调试，普通玩家流程不提前开放。默认跳过单测，只在 `fullmod/` 定向执行 `compileJava compileClientJava validateCatalog remapJar -x test`，再做作者/资源/归档检查与导出。用户已授权本轮低空漂浮改动和 v6 资料一起推送，PR 合入 `main` 沿用用户允许直接合并的安排；0.5.1 产物通过仓库 `fullmod/dist/` 交付。最终提交、PR 与远端 SHA 以[当前进度](docs/progress.zh-CN.md#仓库交付状态)为准。静态报告的 `publication` 为 `not_evaluated_by_static_audit`，不能据此判断实际交付状态。真服、Shader/Mixin、客户端和多人仍另行验收；不启动 Minecraft、不接受 EULA、不部署，除非用户另行明确安排。

用户后续已授权将 HTML 改为全英雄只读技能介绍，不恢复模型、WebGL、动画或演练。主入口 `fullmod/hero-guide.html` 与兼容入口 `mob-core/src/main/resources/editor.html` 由 `node fullmod/tools/build_hero_guide.mjs` 同源生成，模板为 `fullmod/tools/hero-guide.template.html`，`--check` 只读比对。读取当前 Fabric 完整职业/状态资源，内嵌现有 2D PNG，不能改回旧 Paper 数据或配置编辑/导出；禁止运行历史 `sync-editor-icons.py` 覆盖它。网页可做定向语法/同源/浏览器检查，不用重建或改变现有模组产物，也不把网页检查当作 Minecraft 实机证据。

用户当时批准将 `docs/hero-copywriting.zh-CN.md` 回填模组与网页，该历史批次产物延续已回填文字。文案流程见[工作流](docs/hero-copywriting-workflow.zh-CN.md)：`node fullmod/tools/import_hero_copy.mjs` 默认只读预览，`--apply` 才写文字，`--check` 校验稿件、默认目录、独立资源、覆盖、手册与报告。角色/技能正文仅按稳定 ID 解析，附录和提示不执行；7 个状态说明的8处明确技能引用精确更名，不改 Buff 名或玩法。持久覆盖 `fullmod/tools/hero-copywriting.zh-CN.json` 在当时 `roster_v5.py` 的自动描述后应用，含角色/技能字段及状态 `description`；不要运行 `export_hero_copy.mjs --force` 覆盖人工稿。单独更新 HTML 仍不重建游戏包，回填游戏资源后须 `validateCatalog remapJar -x test`、导出及资源校验。该批655个文字字段同源且当时零文字变化；0.5.1新增呈现与末影龙条件修复的非文案投影变化单独记录。当前v7数值/文字及已授权实机安排以上方为准。

`CombatHud` 的简版保持 1.45 倍，`CombatPanels` 提供可缩放的详细 HUD、鼠标命中区和状态区。`SkillBadges` / `RadialCooldown` 共用数字 PNG、饼图与升级角标，时间运算用 long。当时的名册作者为 `tools/roster_v5.py`；当前只使用顶部 `roster_v6.py` 统一入口。`art/roster_v5_art.py` 仍是派生美术作者名称，按当前v7接线和严格 `--check` 执行，不意味着允许回退旧名册。禁止历史 `import_legacy_catalog.py` 或 `import_roster.main` 覆盖当前目录。[美术说明](fullmod/art/README.md)

## 0.5.1 角色低空漂浮

0.5.1 在已发布 0.5.0 基线上增加 `presentation.hover`，源码与同版 JAR/MRPACK 一起交付，旧 0.5.0 产物保留。默认蜜蜂、烈焰人、恶魂、幻翼、凋零及盘旋态末影龙；末影龙用精确 Buff ID `dragon_grounded` 停用。缺省关闭，高度 `.35`、浮动幅度 `.03`、周期 `72 ticks`；配置约束见[数据包指南](docs/datapack-fabric.zh-CN.md#低空漂浮)。这是渲染层设定，不添加技能、Buff、文字描述、真实飞行或移动属性，不改变碰撞箱与攻击原点。

`HeroHover` 共用严格解析，`ServerHeroHover` 仅在形态状态变化时广播可选协议 v4 `hover_state`，选职和 late tracking 显式回放；Buff 门控必须读 `ArenaStatuses.stacks` 的精确 ID，不能把 mechanic 查询当 ID。重载先让所有观察者收到新目录再恢复角色，复活玩家收到目录清空缓存后也须回放同世界旁人的外观与漂浮。`ClientHover` 绑定目录快照、世界、职业和玩家实例，最多 1024 项，未生成实体的 tracking 状态最多保留 10 秒；根变换与武器 Ribbon 共享世界 Y 偏移，约 6 tick 平滑，GUI/第一人称相机及非兼容动作避让。本地 `HeroState` 换职清理不能删除先到的、已匹配新职业的漂浮状态。

作者配方只追加六份漂浮配置并精确移除旧末影龙 E `glide` 的自我栖落门禁，允许首次进入栖落；自定义条件与全部人工文案保持不变。新增呈现和这一条件修复会改变非文案投影摘要，当前验证与产物见[0.5.1 交接](docs/handoff-fabric-0.5.1.zh-CN.md)与[进度](docs/progress.zh-CN.md#低空漂浮)，旧发行报告和实机记录不覆盖本次追加功能。

## 历史 v6 实施与遗留验收

两份v6原稿与129张JPEG保留为参考。v6各批已接入技能、图标、形变、人形时装，并在beta.10补逐技能原生场景、资源UI与私有叠层标记。未关闭的实机项与当前v7同版34英雄矩阵合并验证，见[v6清单](docs/todo/hero-redesign-v6.zh-CN.md)。玩家自身骨骼仍是整体战斗单位，骑手与马/蛛的模型资源不默认生成独立血条或战斗实体。

## 新电脑接续

接续本轮v7应取得 `codex/v7-arena-geometry` 的完整源码，核对alpha.2 `efc7ebb` checkpoint、工作树alpha.3补丁、实际HEAD与远端SHA，不能从历史main/v6包或当前checkpoint推断alpha.3已推送。先读[当前进度](docs/progress.zh-CN.md)、[工程映射](docs/todo/fabric-v7-mapping.zh-CN.md)、[Fabric 使用指南](fullmod/README.md)和[v7 TODO](docs/todo/hero-redesign-v7.zh-CN.md)。产物在 `fullmod/dist/`，资料分包在 `docs/design-bundles/v7/`；追加补丁须与同版构建交付，不能只复制JAR接续开发。

“v7仅归档、功能尚未实现”仅适用于2026-11-27 PR #7的历史快照；当前按TODO分开跟踪主体工程、追加补丁与真实验收。三半径、五阶映射、R逐发/取消与反馈适配已有实现，保留楼梯支撑面等已知边界。三份原稿与87份原始文件保持原字节，用 `py -B fullmod/tools/package_v7_design.py --check` 校验，不能修改原图或加容差。1:1模型与技能VFX仍须游戏固定相机/阶段截帧；软件联系表和编译不等于验收。默认骑手/坐骑仍是同一战斗单位，延续私有叠层、真实CELL、scope清理和性能预算。

0.5.0 的历史交付为 [PR #4](https://github.com/SmileSlight/minecraft-mob-arena/pull/4)，实现与产物提交为 [`43437d378f8ef6957473a8fd5105d097f2a7751e`](https://github.com/SmileSlight/minecraft-mob-arena/commit/43437d378f8ef6957473a8fd5105d097f2a7751e)，发布入口为 [fabric-v0.5.0](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/fabric-v0.5.0)。`codex/league-controls-platform-20261126` 和开工基线 `e163670ba3ed617c4e3a7f6f33ece38543a9c5d8` 仅作历史溯源。

## 历史 Paper 约定

以下 Maven、Paper、ProtocolLib、HeroRoster 0.2.0 和原版切栏输入说明保留历史意义，不是 Fabric 主线安装或开发要求。

当时的 Paper 跨电脑开发入口为[开发指南](docs/development.zh-CN.md)和[原版客户端交接](docs/handoff-basic-v3.zh-CN.md)。该路线面向 **Paper / Minecraft Java 原版客户端 1.21.11、Java 21**；MobCore 与 MobWardrobe 均硬依赖 **MobPlatform + 指定 ProtocolLib**，独立核心为 MobCore + MobPlatform + ProtocolLib，不要求商店、工坊或 Fabled。ProtocolLib 编译坐标固定为 `5.5.0-dev-20261124`，不是 Maven Central 稳定版；下载和 SHA-256 见[历史依赖页](docs/dependencies-1.21.11.zh-CN.md)。

本轮实现已通过 [PR #1](https://github.com/SmileSlight/minecraft-mob-arena/pull/1)合入 `main`，Java 实现基线为 `6ed90e5`，合并提交为 `3da0b63`。新电脑从 `main` 接续。[当前进度](docs/progress.zh-CN.md)列出已实现内容、验证快照与待办；四 JAR、两个包及完整安装 ZIP 在 `playtest/bundle-paper-1.21.11/`，本机构建输出在 `target/release-0.9.0-paper-1.21.11/`。[状态阶段](docs/handoff-status-v2.zh-CN.md)和[此前交接](docs/handoff-0.9.0.zh-CN.md)、旧 `playtest/bundle/` 与试玩世界保留各自历史含义。用户已授权合并与仓库发布，Paper 启动、EULA 接受、部署和 Minecraft 客户端验收仍按用户安排执行。

## 历史 Paper 开始改动前

| 任务 | 先看哪里 |
| --- | --- |
| 扩展平台、纯 Java 规则或统一时钟 | `mob-combat-api` 定义契约，`mob-combat-engine` 实现纯域规则，`mob-platform-paper` 负责 Paper/ProtocolLib 适配。`MobPlatformPlugin.require(...)` 提供共享 ticker、事件、scope 和 displays；不要把 API/Engine 重复 shade 到 Core/工坊。 |
| 追踪购买、选职、施法、伤害、持久化 | [源码导读](docs/architecture.zh-CN.md)按玩家调用路径链接 Java 类。 |
| 新增职业、调数值、设技能条件、Buff、变招或皮肤 | [默认职业目录](mob-core/src/main/resources/professions.json)、[字段与单位](mob-core/CONTRACT.md)、[技能行为](mob-core/SKILL-RULES.md)。 |
| 增加共享状态、持续伤害、受术者特效或独立光环 | [状态与光环作者指南](docs/status-effects.zh-CN.md)、`SkillStatus`、`AuraFields`、`StatusPresentation`。规则、呈现、机关标签与文档要完整；通常还需编辑器支持，但本轮 HTML/预览冻结，不进行同步，不能只加一个空 Buff 名称。 |
| 改原版函数或地表标签、定义地图专属覆盖 | [玩法数据包](docs/datapack.md)说明文件布局、优先级、宏和重载。 |
| 修改物品栏图标、施法演示或皮肤 | 先看[美术配方](art/README.md)和[包迁移](docs/pack-1.21.11-migration.zh-CN.md)。游戏效果由服务端执行；本轮不运行 `sync-editor-icons.py`、预览素材或图片同步，既有 HTML 仍含 1.21.4 取材及旧数据包导出格式。 |
| 修改右键普攻、持续使用/释放输入、攻击周期或弹体 | 看 `SkillItems`、`NoSlowUse`、`RightUsePackets`、`StatCombat`、`CombatState`，以及[普攻美术契约](docs/basic-attack-art-v3.zh-CN.md)。模型帧不授予命中；`use_effects` 移除物品使用减速，不补偿移动属性；包监听不是客户端全局按键监听。 |
| 理解职业特色、选择新的设计方向 | [当前配置生成的职业手册](docs/roster-guide.md)列实际数值；[状态重设计](docs/status-roster-v2.zh-CN.md)列连招与反制。原四份职业专题是历史设计，不能据此改回旧技能。[原始灵感附件](docs/design/mob-profession-design-ideas.zh-CN.md)保留候选机制及当时的排期，不是全部实现的要求。 |
| 操作真实服务器、迁移商店存档或排查资源包 | [玩家与服主操作手册](docs/operations.zh-CN.md)列出了文件、命令、预期结果和排查入口。 |

## 历史 Paper 延续设计

- 优先考虑 Minecraft 生物自身的习性、方块地形、视线、高低差及对手的反制机会。骷髅、僵尸、苦力怕承担新手教学。盖伦的面板为僵尸数值提供参照，其他职业按定位和技能定数。[设计背景](docs/skill-design-brief.zh-CN.md)
- 六格职业栏是玩家输入契约。第 1 格所有职业右键普攻，按住按有效攻速循环。第 2–5 格直接选中在下一 tick 尝试施法并回 1；先在第 1 格按住右键再切技能格只预览，松开施法，切回 1 即取消范围及待释放请求。Ctrl+选格只升级，第 6 格只说明。固定第 1–5 格用 PAPER 底层与原版 ItemModel 选择器，3D 外观不依赖原版弓/弩使用逻辑；旧固定物品刷新时转换，暂存原物不动。保留三个阶数角标和独立数字冷却纹理。职业生命使用数字血条。[玩家操作](docs/operations.zh-CN.md)
- 一轮普攻锁存攻速周期与强化系列，六帧按 tick 中点 `(elapsed+.5)/interval` 采样；高攻速自然跳帧，不能通过多发攻击补齐动画。非箭弹体仍用真实、安全的 Snowball 载体，不调用原生爆炸/点火。修改 `weapon` 时维护解析、伤害、资源、文档与保留整份自改规则的迁移；本轮不同步 HTML。`NoSlowUse` 使用 Paper 正式 `USE_EFFECTS` API：倍率 1、允许疾跑、关闭使用振动；失败移除 Consumable 并拒绝输入，禁止回退到减速物品或倍增移速。
- `RightUsePackets` 在 ProtocolLib `optionSync` 主线程监听 `BLOCK_DIG/RELEASE_USE_ITEM`，补获切格到重绑间的松手包；Paper 停止使用事件是去重的后备入口。已取消的释放只停止持住并撤销自己的瞄准，不施法；非主线程输入不执行业务逻辑。服务端菜单打开可清理输入，不宣称 E 背包、聊天等客户端屏幕都可全局识别，须真实客户端验收。
- 平台只有一个重复 Bukkit timer 驱动共享 `CombatTicker`，顺序为 INPUT、STATUS、PROJECTILE、SKILL、RESOURCE、PRESENTATION、CALLBACK、NETWORK_FLUSH。新周期/延迟任务注册在正确 phase 和 scope，换职、重载、死亡、退出与依赖关闭后旧 lease 不可继续使用；主线程状态不得异步修改。
- 纯域 `DamagePipeline` 支持 `OWNED_HEALTH`；当前 Core 为 `NATIVE_OBSERVED`，由 Paper 扣血，再确认读数、发飘字与分派反应，不得在适配层再次提交 HP。只发包的时装/技能装饰/私有范围/状态环/头标不生成世界实体；旧 `ArenaObjects`、Arrow/Snowball 与临时地形仍真实存在。新的晋阶契约和 `AdvancementTransaction` 是支架，不替换当前 `CombatState`/名册成长，不能宣称全部 API 或玩法已迁移。
- 优先用已支持的配置、原版函数和方块标签表达玩法。新增碰撞、受保护伤害或持久状态时，先判断应进入纯 Engine 还是 Paper 适配层。增加条件/效果要维护配置、运行时和字段手册；编辑器更新另行授权。本轮不运行 `tools/sync-editor-icons.py`。扩展周期效果时确认扫描频率、目标上限与清理时机。[源码导读](docs/architecture.zh-CN.md)
- 光环用独立租约更新同名状态，不用 `remove_buff` 清掉别人的来源；事件回调后必须复核来源、区域/机关登记及本次触发链。技能实体只是视觉，缩放或换模型不改变命中范围。`tools/roster_status_v2.py` 是恢复默认设计的作者配方，不属于日常构建或启动迁移。
- 玩家解锁、成长、图标与皮肤绑定使用稳定 ID。修改现有职业前核对旧记录与迁移逻辑。商店金币和猪灵的战斗金粒分别记账。现行内容以职业 JSON、数据包、Java 实现和相应版本手册为准。例如发行版史莱姆以可争抢胶团、折射与弹床为核心，灵感稿还提出过濒死分裂。[职业手册](docs/roster-guide.md)
- 手工编辑使用 `apply_patch`，不回退他人改动，不使用破坏性 Git 命令。资料和命令使用仓库相对路径；只构建相关模块，默认跳过单测，只有明确安排的定向 fixture 验证例外。编译、包引用检查、纯 Java fixture、真服启动和客户端验收必须分别记录；本轮验证边界见[最新交接](docs/handoff-basic-v3.zh-CN.md)。多人手感、保护插件事件顺序、平衡与 TPS 仍需授权后测量。
