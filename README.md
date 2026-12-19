# MobArena 生物职业大乱斗

基于 Minecraft 生物特性的职业战斗玩法，也是可由数据包扩展的通用战斗平台。

**Fabric 开发版 0.17.0-alpha.1 · 战斗协议 v9**

[v17 调整说明](docs/acceptance/v17/README.zh-CN.md) · [52 名英雄技能表](docs/acceptance/v17/kits.zh-CN.md)

52 名英雄的 208 个主动技能均有玩法或数值调整。骷髅能把加速换成回镖护盾，流浪者能借冰墙冻住敌人，焦骸在远距离命中后能接大招缴械。32 名近战英雄的普攻距离为 1.90–3.15 格，20 名远程英雄为 6.3–8.8 格。按 16.24.1 的 173 名英雄分职业统计属性，结合本项目的地图与命中半径调整。仓库只收录汇总数据。

登录进入水晶王城。点击 2 号栏罗盘或输入 `/moba` 进入对战大厅，选择房间加入。另有全英雄训练、好友组队、跑酷、英雄与皮肤商店。用 `/hub menu` 查看大厅，`/hub outside` 返回原练习场。

[操作、时钟和验收范围](docs/acceptance/v11/README.zh-CN.md) · [v12 英雄重构](docs/acceptance/v12/README.zh-CN.md) · [跨电脑交接](docs/agent-handoff.zh-CN.md) · [双端 JAR](fullmod/dist/mobarena-0.17.0-alpha.1.jar) · [客户端 MRPACK](fullmod/dist/MobArena-Fabric-0.17.0-alpha.1.mrpack)

**[立体地形与俯视战斗](docs/acceptance/v16/README.zh-CN.md)**　裂晶峡谷按提供的 Minecraft 存档重建道路、河道与营地，用 GLB 补足山崖。春日深渊增加桥下立体结构。两图用真实方块表现地形，移除了 4K 地表贴面。峡谷使用新战术图，旧地图更新前会逐列检查。

俯视下停步后左键点选敌人。施法后原目标仍在射程内且可攻击时，英雄可以续打，移动会解除锁定。闪现可进入迷雾，镜头会平滑跟随。近墙遮挡、塔顶血条、小地图敌我标记、回城动作与特效、掠夺者弩口和英雄光照也已调整。

**创建与加入**　OP 在对战大厅选择地图后点「创建」。选择**裂晶峡谷**可分路推塔、争夺野区，选择**春日深渊**可直接在桥上打单路大乱斗。两图都支持自选英雄、禁用和符文，单人试玩勾选「电脑补位」后点「准备」，其余九席由人机补齐。

也可以用 `/moba create rift` 或 `/moba create abyss` 建房。`/moba create` 默认创建峡谷。请同时更新客户端和服务端。

进塔的小兵优先拆塔。防御塔上方的五枚金片代表剩余塔皮。每打掉 20% 生命，附近的进攻方英雄平分本层金币。野怪的血条会避开模型的角和翅膀。峡谷 GLB 素材仅限非商用，作者和授权见[原始双图素材署名](docs/acceptance/v15/README.zh-CN.md#素材署名)。

**[血条、暂停与空房回收](docs/acceptance/v14/alpha3/README.zh-CN.md)**　自己绿，队友蓝，敌人和野怪红。人机局可点小地图下方或 Esc 菜单里的暂停按钮。单人直接暂停与继续，多人需双方在线真人合计至少三分之二同意。连续 3 分钟没有真人在线的房间会自动关闭。

**[人机房开局修复](docs/acceptance/v14/alpha2/README.zh-CN.md)**　旧世界保留的人机队伍不再导致开局立即结算。双端使用同版模组，无需清空计分板。

**[19 名新英雄与实机截图](docs/acceptance/v14/README.zh-CN.md)**　登录后用 `/hub training`，点「只看新英雄」试用潜影贝等 19 名英雄。商店和禁选页也支持筛选。52 名英雄已覆盖原版怪物分类的全部 44 种实体。**协议升级到 v9，客户端和服务端需要同时换包。**

[技能图标总览](docs/acceptance/v14/icons.png) · [52 名英雄的技能与数值](docs/acceptance/v12/skills.zh-CN.md) · [同职业数值对照](docs/acceptance/v14/balance.zh-CN.md) · [默认镜头 24 格与上版名册](docs/acceptance/v13/alpha5/README.zh-CN.md)

**[alpha.4 加速、被动与实机画面](docs/acceptance/v13/alpha4/README.zh-CN.md)**　11 名英雄调整了追击、脱身或伏击手段。僵尸奔袭后的第一击能减速留人，洞穴蜘蛛可在自己的毒网上用强化普攻禁锢敌人。溺尸命中敌人就能引出涌潮，蠹虫在开阔地也能潜伏。

**[alpha.3 六个位移技能的改动与实机画面](docs/acceptance/v13/alpha3/README.zh-CN.md)**　幻翼落地减速显形，猪灵把悬赏珍珠留给追兵，末影龙沿飞行路径施加裂晶。猪灵蛮兵冲到终点破甲，蜘蛛骑士留下蛛网禁锢自己用 W 标记的追兵，蜜蜂落地优先救助生命比例最低的队友。六招同步更新骨骼动作、粒子、光效和实体模型。[31 条位移的取舍与连招](docs/acceptance/v13/mobility-review.zh-CN.md)

**[alpha.2 技能、装备调整与实测](docs/acceptance/v13/alpha2/README.zh-CN.md)**　岩浆怪 W 现在可以短跳，两次弹跃分别选落点。E 在前方铺出持续 2 秒的熔流带。七个圆形跳落技能已在隔离训练场核对落点和作用区域。

alpha.2 按六类定位审阅 33 名英雄的连招与反制，调整攻速和暴击装备。四名常规射手使用 18 级推荐六件套时，普攻期望秒伤平均降低 26.05%。该比较只计算普攻，未统计对局胜率。[装备对照](docs/acceptance/v13/equipment-review.zh-CN.md) · [射手技能](docs/acceptance/v13/marksman-review.zh-CN.md)

**[alpha.1 兵线与防御塔](docs/acceptance/v13/README.zh-CN.md)**　在己方泉水，左键或右键点商铺就能购物。小兵会绕塔行进，也会被技能击退、拉拽或击飞。塔、射手兵和炮兵的飞弹抵达后才结算伤害。连续扛塔会受到更高伤害。补刀和炮兵助攻显示实际到账的局内金币。

英雄拆塔、兵营水晶和基地核心只计直接普攻。技能覆盖距离和选点规则见[全英雄范围对照](docs/acceptance/v13/range-review.zh-CN.md)。

**护罩**随受保护角色的外形调整大小。多层吸收盾共用一个光滑的半透明罩面，减少方块遮挡和模型穿插。各类护盾保留原有配色，格挡动作、伤害抵扣与碰撞规则不变。

在王城输入 `/hub runes` 或潜行右击 2 号栏罗盘，配置四套符文并给默认页加星。单人加九名电脑时，禁用、选人和符文均不限时。其他房间有 60 秒选符文。

对局内按 **P** 查看推荐出装，按住 **Tab** 看战绩。用左键拖动小地图，在远景中用左键或右键点地面让英雄前往，按空格让镜头归位。视野外保留地形与建筑轮廓，隐藏敌方单位和野怪。

俯视时，**左键点目标持续普攻，右键点英雄查看资料**。敌我双方的玩家和电脑英雄都能查看。左上角显示实时属性、生命、资源、装备和公开状态。目标离开视野时面板自动收起。鼠标经过战斗中的状态图标时不再弹出说明。

俯视角的详细战斗界面默认显示八项属性。左键点击底栏左侧属性区，向上展开或收起完整数据。[简略视图](docs/acceptance/v12/hud-compact.png) · [展开视图](docs/acceptance/v12/hud-expanded.png)

0.12 系列按新设计调整全部 33 位英雄，同步更新 157 段战斗动作、施法范围与人机决策。Q、W、E 各五阶，R 在 6、11、16 级开放。[技能与数值](docs/acceptance/v12/skills.zh-CN.md) · [改动与验证](docs/acceptance/v12/README.zh-CN.md) · [上一版归档](https://github.com/SmileSlight/minecraft-mob-arena/tree/128177bb2b9fb7f86102ffd4989e99bb2e4a4a8e/fullmod/dist)

上一版 `0.10.0-alpha.8` 的首批人形英雄与 60 Hz 方案见[技术说明](docs/design-bundles/v10-60hz-skeleton-moba/README.zh-CN.md)。

上一里程碑为 Fabric 0.9.0-alpha.6 / alpha.7。 英雄名册前两页及全名册的施法、预警、命中和收招已按技能类别重新编排。[逐招试玩与工程交接](docs/acceptance/v9/two-roster-pages/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.7.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.7.mrpack)

Fabric 0.9.0-alpha.5 已发布。 蜜蜂 R 甩尾刺出毒针，脚下蜂巢光纹向队友扩散。普通和闪电苦力怕 Q 满蓄自动引爆，取消蓄力消耗冷却。闪电苦力怕 R 改为斜向 X 形雷阵。[试玩与接续](docs/acceptance/v9/bee-sting-and-creepers/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.5.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.5.mrpack)

Fabric 0.9.0-alpha.4 重做了八套默认时装和肖像。[八英雄模型对照](docs/acceptance/v9/eight-costumes/README.zh-CN.md)

Fabric 0.9.0-alpha.3 修复了俯视角瞄准生物时，地面技能范围圈偏离脚下的问题。[修复与验证](docs/acceptance/v9/ground-aim/README.zh-CN.md)

**上一试玩包为 Fabric 0.9.0-alpha.2**，开发分支为 `codex/v7-arena-geometry`。名册首页八位英雄的技能叠加粒子、光效和实体网格。此版还更新头顶生命条、俯视连续普攻、末影龙胸翼、洞穴蜘蛛毒网及全名册技能文案。[本版试玩记录](docs/acceptance/v9/first-page/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.2.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.2.mrpack)

**上一版 v9：`codex/v7-arena-geometry`，Fabric `0.9.0-alpha.1 / 协议 v8`。** 33 英雄、195 技能记录、91 状态。Minecraft Java 1.21.11、Java 21，双端安装同版模组；根 Maven/Paper 和旧包保留历史用途。

v9 接入本轮操作/HUD、动作、模型与技能机制调整，鸡骑士退出可选名册。连续选点跳砸对应变异巨尸，普通僵尸保留防火尸潮。完整实现、验证边界和生成顺序见 [v9 交接](docs/acceptance/v9/README.zh-CN.md)及[本批清单](docs/todo/playtest-feedback-v9.zh-CN.md)。[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.1.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.1.mrpack)。下方 v8 与 alpha.3 段落保留历史含义。

v8 按新资料重制全英雄技能，保留五阶与养成，接入真实前摇/释放/后摇；龙改细长宽翼及滞空肢体姿势，末影人隐身自己/友军可见、敌人和怪物丢失目标。源码实现、构建与实机分账见 [v8 TODO](docs/todo/hero-redesign-v8.zh-CN.md)、[原稿及 JSON](docs/design-bundles/v8/README.md)和[最新进度](docs/progress.zh-CN.md)。本轮不做哈希审计或多人性能测试。下方 alpha.3 内容是历史快照。

掠夺者完整弹仓/四炮、19位怪物、明确技能差异、高清图标、原生场景、三半径和权威反馈已接入。alpha.3追加**贴墙、三骑50ms跟随、状态tooltip、掠夺者五状态专图、TargetCast与屋顶GPU修复**；双端编译、目录验证、重映射和发行静态检查已通过，**实际重启/本批补丁复测仍待执行**。旧游戏记录不覆盖新补丁。

此前三测试客户端结果仅覆盖alpha.2选定场景；工程、逐技能实测、1:1原图和性能分别记录，见[当前进度](docs/progress.zh-CN.md)、[工程映射](docs/todo/fabric-v7-mapping.zh-CN.md)与[分账TODO](docs/todo/hero-redesign-v7.zh-CN.md)。[五包设计资料](docs/design-bundles/v7/README.md)保留原稿、原图、架构图和校验和。

[当前产物](fullmod/dist/) · [安装与玩家操作](fullmod/README.md) · [全英雄技能图鉴](fullmod/hero-guide.html) · [逐技能 VFX 与资源 UI 交接](docs/skill-vfx-runtime.zh-CN.md) · [进度与交付](docs/progress.zh-CN.md) · [v7 TODO](docs/todo/hero-redesign-v7.zh-CN.md)

## 当前能力

| 方向 | alpha.2 checkpoint 主体工程 |
| --- | --- |
| 职业与成长 | 34职业、210技能记录、92状态；五阶主动与同槽变招、独立资源、属性成长及旧四阶存档兼容。记录含被动和自动触发，不等于210个技能槽。 |
| 战斗机制 | 三半径、边缘普攻/中心点人、弹道筛选、六盾、蓄力/充能/多段/引导、状态/光环、位移、冷却返还与召唤；掠夺者四膛弹仓、三矢/终章及手动四炮。 |
| 界面与控制 | 数字生命、职业专属条与离散槽、背包有效属性、详细 HUD、饼图倒计时；默认数字键持住预览/松开释放，League 用 WASD 和即时技能热键，不做点地导航。 |
| 客户端表现 | 19位怪物多骨骼（含龙双态）、保留的人形/双骑士、掠夺者武器/姿态、210条六阶段场景与30组来源盾；确认命中驱动局部反馈、收益回流、跳字与音效。 |
| 叠层与地形 | 叠敌方层数的标记仅施加者可见，受术者保留自己的 Debuff UI；临时墙/竹阵按真实成功放置的方块与租约发光，不扫描天然方块。 |
| 数据驱动 | 数据包定义职业、属性成长、技能、状态、范围、光环与原版函数；校验后原子重载并同步客户端。伤害与碰撞由服务端裁定。 |

入门职业为骷髅、僵尸、苦力怕；全名册与技能作者入口见[34英雄映射](docs/todo/fabric-v7-mapping.zh-CN.md)，实际数值以当前默认目录为准，逐技能构造见[VFX 静态覆盖](docs/skill-vfx-coverage.zh-CN.md)。

**范围边界：** 正式玩家选职/退出仍仅有OP调试入口。商店、装备与召唤师技能玩法、游戏内时装工坊只预留接口；死亡续战、完整镜像、敌方技能复制和战争迷雾不属本批要求。19位怪物已有113张256px新图标及掠夺者图标，其余职业原有图标保留；HTML仍为既有v6只读图鉴，未随v7刷新。

v6原稿/129张参考图与v7原稿/原图均原样保留；[软件几何预览](fullmod/art/previews/native-scenes/)始终标 `SOFTWARE / AUTHOR SPACE / NOT IN-GAME`，不替代固定机位游戏原图对照。人骑仍为同一战斗单位，外观与真实判定分离。

## 候选产物与安装

下表为静态发行检查已通过的alpha.3候选产物；Git提交/推送和实际实测范围另以进度及真实ref为准。

| 产物 | 用途 |
| --- | --- |
| [mobarena-0.7.0-alpha.3.jar](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.3.jar) | 候选双端JAR；同一份装到客户端和专用服务器的 `mods/`。 |
| [MobArena-Fabric-0.7.0-alpha.3.mrpack](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.3.mrpack) | 支持Modrinth格式的客户端整合包，不包含专用服务器安装。 |
| [SHA256SUMS](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/SHA256SUMS) | 校验仓库内当前及历史产物。 |
| [alpha.3静态验证报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.7.0-alpha.3.json) | 6224资源、488个Java类、45个Mixin、1011派生输出及归档/内嵌JAR一致性；不证明游戏验收通过。 |

产物对应已记录的构建快照，后续源码补丁须随同版重建和归档检查交付。当前Git提交/分支、产物SHA与实际发布状态以[进度](docs/progress.zh-CN.md)为准；不能把历史PR #6/#7的main合入记录当作当前开发分支已经合并。

双端使用 **Fabric Loader 0.18.4**、**Fabric API 0.141.6+1.21.11** 和同版 MobArena。不要混装协议 v4 的历史版本，也不需要 Paper、ProtocolLib、Fabled 或旧插件资源包。升级前备份世界和玩家存档，不把新存档交回旧版继续写入。

依赖下载、按键、OP 训练、配置与排障见 [Fabric 使用说明](fullmod/README.md)。本仓库为私有，下载需要有访问权的 GitHub 账号；不要把私有附件 URL 当作匿名资源分发地址。

## 阅读技能与修改文案

用浏览器打开 [fullmod/hero-guide.html](fullmod/hero-guide.html)。这是既有v6单文件只读图鉴，可搜索、筛选、切换职业等级和技能阶数，**不包含模型、动画、演练或配置编辑**。旧 [editor.html](mob-core/src/main/resources/editor.html) 保留兼容入口；本轮v7未刷新其名册和数值。

既有v6[文案稿](docs/hero-copywriting.zh-CN.md)曾按[文案工作流](docs/hero-copywriting-workflow.zh-CN.md)回填游戏与网页；v7新增英雄、基础数值及明确技能差异以当前默认目录和作者配方为准，不能据冻结HTML推断游戏数值。不要用 `export_hero_copy.mjs --force` 覆盖人工稿。

## 开发与换机

接续本轮v7使用 `codex/v7-arena-geometry` 的完整源码，核对alpha.2来源checkpoint `efc7ebb`、alpha.3改动、实际HEAD与远端SHA。先读 [AGENTS.md](AGENTS.md)、[当前进度](docs/progress.zh-CN.md)、[工程映射](docs/todo/fabric-v7-mapping.zh-CN.md)和 [v7 TODO](docs/todo/hero-redesign-v7.zh-CN.md)；v6遗留实机项合并进当前34英雄矩阵。未提交补丁需另行保留，重新克隆或复制JAR都不能恢复它们。

```sh
git clone --branch codex/v7-arena-geometry https://github.com/SmileSlight/minecraft-mob-arena.git minecraft-mob-arena-v7
cd minecraft-mob-arena-v7
git status -sb
git rev-parse HEAD origin/codex/v7-arena-geometry
git switch -c codex/my-feature
```

当前源码在 `fullmod/`，使用 JDK 21。只构建相关 Fabric 源集，默认跳过单测，不构建根 Maven/Paper 工程：

```sh
cd fullmod
./gradlew compileJava compileClientJava validateCatalog remapJar -x test
python3 art/build_native_skill_scenes.py --check
python3 package_playtest.py build/libs/mobarena-0.7.0-alpha.3.jar
python3 tools/check_release.py dist/mobarena-0.7.0-alpha.3.jar dist/MobArena-Fabric-0.7.0-alpha.3.mrpack --report dist/verification-0.7.0-alpha.3.json
```

Windows使用 `gradlew.bat` 和 `py`。已有克隆先保留未提交改动，再更新对应v7分支并核对远端SHA；旧v5/Paper配方不能覆盖本版。追加补丁完成后统一构建、作者/资源检查与导出，不能把checkpoint成功结果用于未编译改动。

| 任务 | 文档入口 |
| --- | --- |
| 安装、控制模式、面板、训练 | [Fabric 使用说明](fullmod/README.md) |
| 扩展职业、技能、状态与原版函数 | [数据包作者指南](docs/datapack-fabric.zh-CN.md) |
| 骨骼动作、时装与 GPU 表现 | [动作与时装指南](docs/native-player-actions.zh-CN.md) · [美术配方](fullmod/art/README.md) |
| 文案回填与图鉴更新 | [文案工作流](docs/hero-copywriting-workflow.zh-CN.md) · [HTML 图鉴说明](docs/html-guide.zh-CN.md) |
| 当前实现、产物和剩余验收 | [v7工程映射](docs/todo/fabric-v7-mapping.zh-CN.md) · [进度](docs/progress.zh-CN.md)；[beta.10交接](docs/skill-vfx-runtime.zh-CN.md)保留历史基线 |
| v6 人形时装、技能重做与参考资产 | [开发 TODO](docs/todo/hero-redesign-v6.zh-CN.md) |
| v7 第34英雄、怪物重制与战斗手感 | [分批 TODO](docs/todo/hero-redesign-v7.zh-CN.md) · [原稿与五个资料包](docs/design-bundles/v7/README.md) |

## 参考 Context

[Minecraft 高频战斗双方案](docs/context/tps-dual-scheme/README.md)保留全引擎 60Hz 与世界 20TPS + 独立 64Hz 战斗两份原稿、配图、图源及原 ZIP。状态为 **`CONTEXT_ONLY`**，仅供参考，未采纳、未验证、暂不列入待办；当前模组实现与产物不因资料归档而改变。[Context 索引](docs/context/README.md)

## 验证边界

alpha.2 checkpoint的选定三端场景保留历史含义。alpha.3双端编译、目录、重映射与发行静态检查已通过，实际重启和新增补丁复测待执行；实际通过范围以[本批进度](docs/progress.zh-CN.md)及同版证据为准。

**旧骷髅作者复现缺口已在限定环境解决：** 隔离Windows AMD64 / CPython3.11.8 / Pillow13.0.0 / libjpeg-turbo3.2.0下，完整时装、选择性v7与派生美术严格检查均通过，原PNG/模型未改。Pillow12.2.0差异已定位到两个材质裁切的BOX重采样输出，JPEG解码相同；不能推断最初生成环境或其他平台均通过。环境与官方wheel哈希锁见[美术作者说明](fullmod/art/README.md)及 `fullmod/art/requirements-windows-cp311.lock`，历史失败记录继续保留。

完整逐英雄/逐阶、固定机位1:1、三端隐私与生命周期、Shader回退、实际高延迟和不同显卡FPS/TPS仍按TODO逐项验收；单个已运行场景不代表全量通过。静态SHA、作者空间预览、Mixin注册与预发布产物均不替代真实游戏证据。

## 历史资料

以下仅适用于历史路线，不与当前 Fabric 安装混用：

**2026-11-27 main交付快照：** [PR #6](https://github.com/SmileSlight/minecraft-mob-arena/pull/6) 合入v6 `0.6.0-beta.10`（33/205/87）源码与产物；[PR #7](https://github.com/SmileSlight/minecraft-mob-arena/pull/7) 当时仅归档v7资料、尚未实现功能。alpha.1随后接入首批几何；这些历史“仅归档/尚未接入/未启动游戏”描述不适用于当前alpha.2开发分支。[历史发布记录](docs/progress.zh-CN.md#2026-11-27发布记录) · [beta.10 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.10.jar) · [beta.10 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.10.mrpack)

| 历史路线 | 保留入口 |
| --- | --- |
| Paper 1.21.11 / 原版客户端 | [安装与商店/时装操作](docs/operations.zh-CN.md) · [开发指南](docs/development.zh-CN.md) · [架构与产物交接](docs/handoff-basic-v3.zh-CN.md) |
| Paper 插件产物 | [0.9.0 安装归档](playtest/bundle-paper-1.21.11/README.md) · [历史职业手册](docs/roster-guide.md) |
| Fabric 早期版本 | [0.2.0 实机快照](docs/handoff-fabric-0.2.0.zh-CN.md) · [0.4.0 平台交接](docs/handoff-fabric-0.4.0.zh-CN.md) |
