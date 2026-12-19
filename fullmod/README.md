# MobArena · 双端 Fabric 全英雄战斗平台

**Fabric 开发版 0.17.0-alpha.1 · 战斗协议 v9**

[v17 调整说明](../docs/acceptance/v17/README.zh-CN.md) · [52 名英雄技能表](../docs/acceptance/v17/kits.zh-CN.md)

52 名英雄的 208 个主动技能均有玩法或数值调整。骷髅能把加速换成回镖护盾，流浪者能借冰墙冻住敌人，焦骸在远距离命中后能接大招缴械。32 名近战英雄的普攻距离为 1.90–3.15 格，20 名远程英雄为 6.3–8.8 格。按 16.24.1 的 173 名英雄分职业统计属性，结合本项目的地图与命中半径调整。仓库只收录汇总数据。

两端使用 Minecraft Java 1.21.11、Java 21 和 Fabric。登录后进入水晶王城。用 `/hub menu` 查看训练、组队、跑酷及收藏，用 2 号栏罗盘或 `/moba` 进入对战大厅，`/hub outside` 返回原练习场。[5v5 对战与按键](../docs/acceptance/v11/README.zh-CN.md) · [双端 JAR](dist/mobarena-0.17.0-alpha.1.jar) · [客户端 MRPACK](dist/MobArena-Fabric-0.17.0-alpha.1.mrpack)

**[立体地形与俯视战斗](../docs/acceptance/v16/README.zh-CN.md)**　裂晶峡谷按提供的 Minecraft 存档重建道路、河道与营地，用 GLB 补足山崖。春日深渊增加桥下立体结构。两图用真实方块表现地形，移除了 4K 地表贴面。峡谷使用新战术图，旧地图更新前会逐列检查。

俯视下停步后左键点选敌人。施法后原目标仍在射程内且可攻击时，英雄可以续打，移动会解除锁定。闪现可进入迷雾，镜头会平滑跟随。近墙遮挡、塔顶血条、小地图敌我标记、回城动作与特效、掠夺者弩口和英雄光照也已调整。

**创建与加入**　OP 在对战大厅选择地图后点「创建」。选择**裂晶峡谷**可分路推塔、争夺野区，选择**春日深渊**可直接在桥上打单路大乱斗。两图都支持自选英雄、禁用和符文，单人试玩勾选「电脑补位」后点「准备」，其余九席由人机补齐。

也可以用 `/moba create rift` 或 `/moba create abyss` 建房。`/moba create` 默认创建峡谷。请同时更新客户端和服务端。

进塔的小兵优先拆塔。防御塔上方的五枚金片代表剩余塔皮。每打掉 20% 生命，附近的进攻方英雄平分本层金币。野怪的血条会避开模型的角和翅膀。峡谷 GLB 素材仅限非商用，作者和授权见[原始双图素材署名](../docs/acceptance/v15/README.zh-CN.md#素材署名)。

**[血条、暂停与空房回收](../docs/acceptance/v14/alpha3/README.zh-CN.md)**　自己绿，队友蓝，敌人和野怪红。人机局可点小地图下方或 Esc 菜单里的暂停按钮。单人直接暂停与继续，多人需双方在线真人合计至少三分之二同意。连续 3 分钟没有真人在线的房间会自动关闭。

**[人机房开局修复](../docs/acceptance/v14/alpha2/README.zh-CN.md)**　旧世界保留的人机队伍不再导致开局立即结算。双端使用同版模组，无需清空计分板。

**[19 名新英雄与实机截图](../docs/acceptance/v14/README.zh-CN.md)**　登录后用 `/hub training`，点「只看新英雄」试用潜影贝等 19 名英雄。商店和禁选页也支持筛选。52 名英雄已覆盖原版怪物分类的全部 44 种实体。**协议升级到 v9，客户端和服务端需要同时换包。**

[技能图标总览](../docs/acceptance/v14/icons.png) · [52 名英雄的技能与数值](../docs/acceptance/v12/skills.zh-CN.md) · [同职业数值对照](../docs/acceptance/v14/balance.zh-CN.md) · [默认镜头 24 格与上版名册](../docs/acceptance/v13/alpha5/README.zh-CN.md)

**[alpha.4 加速、被动与实机画面](../docs/acceptance/v13/alpha4/README.zh-CN.md)**　11 名英雄调整了追击、脱身或伏击手段。僵尸奔袭后的第一击能减速留人，洞穴蜘蛛可在自己的毒网上用强化普攻禁锢敌人。溺尸命中敌人就能引出涌潮，蠹虫在开阔地也能潜伏。

**[alpha.3 六个位移技能的改动与实机画面](../docs/acceptance/v13/alpha3/README.zh-CN.md)**　幻翼落地减速显形，猪灵把悬赏珍珠留给追兵，末影龙沿飞行路径施加裂晶。猪灵蛮兵冲到终点破甲，蜘蛛骑士留下蛛网禁锢自己用 W 标记的追兵，蜜蜂落地优先救助生命比例最低的队友。六招同步更新骨骼动作、粒子、光效和实体模型。[31 条位移的取舍与连招](../docs/acceptance/v13/mobility-review.zh-CN.md)

**[alpha.2 技能、装备调整与实测](../docs/acceptance/v13/alpha2/README.zh-CN.md)**　岩浆怪 W 现在可以短跳，两次弹跃分别选落点。E 在前方铺出持续 2 秒的熔流带。七个圆形跳落技能已在隔离训练场核对落点和作用区域。

alpha.2 按六类定位审阅 33 名英雄的连招与反制，调整攻速和暴击装备。四名常规射手使用 18 级推荐六件套时，普攻期望秒伤平均降低 26.05%。该比较只计算普攻，未统计对局胜率。[装备对照](../docs/acceptance/v13/equipment-review.zh-CN.md) · [射手技能](../docs/acceptance/v13/marksman-review.zh-CN.md)

**[alpha.1 兵线与防御塔](../docs/acceptance/v13/README.zh-CN.md)**　在己方泉水，左键或右键点商铺就能购物。小兵会绕塔行进，也会被技能击退、拉拽或击飞。塔、射手兵和炮兵的飞弹抵达后才结算伤害。连续扛塔会受到更高伤害。补刀和炮兵助攻显示实际到账的局内金币。

英雄拆塔、兵营水晶和基地核心只计直接普攻。技能覆盖距离和选点规则见[全英雄范围对照](../docs/acceptance/v13/range-review.zh-CN.md)。

**护罩**随受保护角色的外形调整大小。多层吸收盾共用一个光滑的半透明罩面，减少方块遮挡和模型穿插。各类护盾保留原有配色，格挡动作、伤害抵扣与碰撞规则不变。

在王城输入 `/hub runes` 或潜行右击 2 号栏罗盘，配置四套符文并给默认页加星。单人加九名电脑时，禁用、选人和符文均不限时。其他房间有 60 秒选符文。

对局内按 **P** 查看推荐出装，按住 **Tab** 看战绩。用左键拖动小地图，在远景中用左键或右键点地面让英雄前往，按空格让镜头归位。视野外保留地形与建筑轮廓，隐藏敌方单位和野怪。

俯视时，**左键点目标持续普攻，右键点英雄查看资料**。敌我双方的玩家和电脑英雄都能查看。左上角显示实时属性、生命、资源、装备和公开状态。目标离开视野时面板自动收起。鼠标经过战斗中的状态图标时不再弹出说明。

俯视角的详细战斗界面默认显示八项属性。左键点击底栏左侧属性区，向上展开或收起完整数据。[简略视图](../docs/acceptance/v12/hud-compact.png) · [展开视图](../docs/acceptance/v12/hud-expanded.png)

0.12 系列按新设计调整全部 33 位英雄，同步更新 157 段战斗动作、施法范围与人机决策。Q、W、E 各五阶，R 在 6、11、16 级开放。[技能与数值](../docs/acceptance/v12/skills.zh-CN.md) · [改动与验证](../docs/acceptance/v12/README.zh-CN.md) · [上一版归档](https://github.com/SmileSlight/minecraft-mob-arena/tree/128177bb2b9fb7f86102ffd4989e99bb2e4a4a8e/fullmod/dist)

## 历史版本与早期练习服说明

**0.9.0-alpha.5**。Windows、macOS 两端使用 Minecraft Java 1.21.11、Java 21 和 Fabric。[蜜蜂与苦力怕技能交接](../docs/acceptance/v9/bee-sting-and-creepers/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.5.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.5.mrpack)

0.9.0-alpha.4 的八套新时装继续随包提供。[时装与肖像](../docs/acceptance/v9/eight-costumes/README.zh-CN.md)

0.9.0-alpha.3 的俯视地面选点修复随本版提供。[实测](../docs/acceptance/v9/ground-aim/README.zh-CN.md)

**上一开发包为 0.9.0-alpha.2**。Windows 和 macOS 的两端均使用 Minecraft Java 1.21.11、Java 21 和 Fabric。使用已有练习世界时沿用原进度。[首页八位英雄与本版验收详情](../docs/acceptance/v9/first-page/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.2.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.2.mrpack)

**上一版 v9 开发包为 0.9.0-alpha.1**，包含 33 英雄、195 技能记录和 91 状态。开发分支为 `codex/v7-arena-geometry`；具体提交和推送状态以实际 Git ref 为准。双端使用同一 JAR，Minecraft Java 1.21.11、Java 21、Fabric 协议 **v8**；须同时更新客户端和服务器。[当前进度与验收范围](../docs/progress.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.1.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.1.mrpack) · [v9 交接](../docs/acceptance/v9/README.zh-CN.md)

本轮操作/HUD、动作、模型及新技能规则已实现并构建，游戏内定向验证与未验范围另列；不把源码或软件预览当作全英雄手感验收。原版世界与角色进度保留；所有测试静音。下面 v8 和更早段落是历史记录。离线图鉴已按 v9 刷新为 33/195/91。

本批按用户提供的 v8 完整技能总档与 JSON 重制全英雄，保留 5 阶主动、同槽变招和原养成。加入权威前摇/释放/后摇、新的技能交互和真实来源特效；末影龙收细躯干肢体、扩大翼膜，末影人隐身友军及自己可见。源码、生成、构建和定向实机结果分别列入进度，不宣称全 34 英雄已逐技能验收。下列 alpha.8 与更早内容保留历史背景。

alpha.8缩小技能倒计时/消耗数字，加入冻结模型的无碰撞尸体和怪物死亡无物品掉落，保留经验及角色成长奖励；蠹虫改矿脉纹、蜜蜂改蜂后护卫、末影龙扩大并重做水平翼/飞落双态。普攻共用真实前摇/释放/后摇，补非人形部件动作。双端编译、目录与重映射通过；本轮只定向验证上述功能，实际结果见当前进度。按用户要求不再做哈希/严格摘要检查，旧报告不覆盖本版。

**技能试玩已按用户要求暂停，后续可能重制技能。** 不再运行自动施法、召唤战斗或全技能回归；已完成源码保留，未实测项目继续标未验。alpha.7在原版世界加载就绪消息后补发外观，修复本人俯视偶发Steve、旁观端却正确的同步遗漏；已构建及启动，额外画面复核尚未完成。

本批接入俯视WASD转身、保留左右侧镜头的56°俯角/独立42°FOV、蠹虫2.5倍视觉尺寸，以及召唤物受控移动和敌方玩家优先索敌。按真实旧版GPU缺口重做13位保留人形与两套坐骑，补各波怪物缺失部件和凋灵骷髅巨刃，保持战斗半径与外观独立。完整作者、武器、派生清单、双端编译、目录、重映射和发行静态检查通过。非施法行走/镜头11个选定场景实测通过，原全局FOV70°保留；新模型画面另列，召唤与技能实际验收按用户要求暂停。

alpha.5 已通过提交 `ecff569` 推送，独立重连首包、僵尸/骷髅44项smoke和11英雄33张修模前摄影见[真实证据及边界](../docs/acceptance/v7/alpha5/README.zh-CN.md)。这些不代表alpha.6或全部技能数值通过。**多人性能项按用户验收决定通过，未实测，不再作为本轮阻塞或继续测试。** 测试始终静音并保留世界与角色进度，自动验证使用独立实例。

### 之前的开发快照

**v7 开发版 0.7.0-alpha.1** 已接入首批平面战斗判定。新电脑可从 [v7 开发分支](https://github.com/SmileSlight/minecraft-mob-arena/tree/codex/v7-arena-geometry) 接续。客户端和服务端使用同一份 JAR。实机验收与后续批次见 [进度](../docs/progress.zh-CN.md#fabric-070-alpha1--v7-战斗判定首批)。[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.1.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.1.mrpack)

**当前已合入 `main` 的 v6 试玩包为 0.6.0-beta.10。** 客户端和服务端使用同一份 JAR，Minecraft Java 1.21.11、Java 21、Fabric 协议 v6，目录含 33 职业、205 技能记录、87 状态。逐技能原生场景、专属资源 UI、施加者私有叠层标记和临时地形精确租约已接线；详细 HUD 继续隐藏 MobArena 动作栏白字、用 **M** 开关背包和点击训练/退出道具。完整源码与产物通过 [PR #6](https://github.com/SmileSlight/minecraft-mob-arena/pull/6) 交付；[PR #7](https://github.com/SmileSlight/minecraft-mob-arena/pull/7) 另归档 v7 资料，**没有实现v7英雄、怪物形态或新手感**。[发布与合并记录](../docs/progress.zh-CN.md#2026-11-27发布记录) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.10.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.10.mrpack) · [VFX/资源作者交接](../docs/skill-vfx-runtime.zh-CN.md)

历史 **0.5.1 / 协议 v4** 的名册和发布记录保留原版含义，不能代替 beta.10。数值为金色、Buff 名称为绿色、Debuff 名称为红色；已学习技能显示当前阶数，未学习时保留各阶斜线数值。按住 Ctrl 展开具体效果与规则。

[离线全英雄 HTML 图鉴](hero-guide.html) · [全职业数值与技能手册](../docs/roster-fabric-0.5.0.zh-CN.md) · [逐技能 VFX 静态覆盖](../docs/skill-vfx-coverage.zh-CN.md) · [v6 清单与验收](../docs/todo/hero-redesign-v6.zh-CN.md)。[旧版图鉴](../docs/fabric-skill-gallery.zh-CN.md)保留 0.4.x 内容，不是本轮默认数值。

当前规则作者入口为 `tools/roster_v9.py`；美术生成顺序以 v9 交接文档为准。下述 v6 是历史作者：`art/hero_costumes.py`；旧体素技能模型由 `art/v6_skill_effects.py` 保留作为回退。逐技能原生网格由 `art/build_native_skill_scenes.py` 与三个 `vfx_scenes_*` 模块生成，`--check` 只读核对。新增 PNG/模型不能仅靠服务端数据包分发；本批不刷新 HTML。

[SHA-256 清单](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/SHA256SUMS) · [当前进展](../docs/progress.zh-CN.md) · [动作/时装作者指南](../docs/native-player-actions.zh-CN.md) · [数据包作者指南](../docs/datapack-fabric.zh-CN.md)

源码接续入口为[主干 main](https://github.com/SmileSlight/minecraft-mob-arena/tree/main)，已发布产物通过仓库 `dist/` 提供；具体提交与合并 SHA 见[发布记录](../docs/progress.zh-CN.md#2026-11-27发布记录)。新电脑继续 v7 时先读 [分批 TODO](../docs/todo/hero-redesign-v7.zh-CN.md)与[原稿/原图分包](../docs/design-bundles/v7/README.md)，不从 `master` 接续。静态报告的 `publication: not_evaluated_by_static_audit` 不判断 Git 发布状态；源码已合入也不等于实机验收。装备、召唤师技能和金币只预留提供者接口，默认不可用。

0.5.0 的历史交付为 [PR #4](https://github.com/SmileSlight/minecraft-mob-arena/pull/4)和 [fabric-v0.5.0 Release](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/fabric-v0.5.0)，其资产保留。当前 v6 人形时装与技能规则已接入，实施和未验收内容以[v6 清单](../docs/todo/hero-redesign-v6.zh-CN.md)与本批进度为准。

## 离线技能图鉴

浏览器直接打开 [hero-guide.html](hero-guide.html)，或兼容旧路径 [editor.html](../mob-core/src/main/resources/editor.html)。沿用既有 v6 全英雄只读图鉴与本地 2D 图标；没有模型、动画、战斗演练、配置编辑、外部脚本或网络素材。支持英雄/技能/状态搜索、机制和资源筛选、职业等级与技能阶数切换、全英雄展开、状态总览与打印。

数字为金色、Buff 名绿色、Debuff 名红色。主动技能、同槽变招与自动记录分开；变招在游戏中继承同槽阶数。资源显示以当前职业类型为准，猪灵为战斗金粒，不是商店金币；回复与自然衰减按每五秒展示。状态卡是默认定义，施加时长/强度及前提在具体技能内另列；重伤不削减护盾。

页面已按 v9 当前默认 JSON 刷新，33英雄、195技能记录、91状态。页面不连接运行中的服务器，也不模拟实际玩家加点或最终伤害。后续获准刷新图鉴时，可在仓库根目录执行 `node fullmod/tools/build_hero_guide.mjs` 同源生成两个入口。模板在 `tools/hero-guide.template.html`；勿运行旧 Paper 图标/预览同步脚本覆盖它。单独刷新图鉴不需要构建模组。0.5.1 延续 0.5.0 已回填的全英雄文案，低空漂浮与末影龙条件修复不改角色或技能文字。

批准后的[润色稿](../docs/hero-copywriting.zh-CN.md)通过 `node fullmod/tools/import_hero_copy.mjs --apply` 回填；无参数仅预览，`--check` 只读校验。仅替换文字，持久覆盖 `tools/hero-copywriting.zh-CN.json` 在作者工具生成描述后应用，保留数值、条件和稳定 ID。所有步骤及当前产物边界见[文案工作流](../docs/hero-copywriting-workflow.zh-CN.md)。外部数据包若完整覆盖职业或状态，仍需自行同步对应文案，不能用模组默认值覆盖服务器自定义规则。

## 安装

客户端和专用服务器都安装 **Fabric Loader 0.18.4**、**Fabric API 0.141.6+1.21.11**，将上方同版本 MobArena JAR 放进各自的 `mods/`。模型、技能图标和状态图标随模组提供，不需要安装旧 Paper 插件或旧资源包。支持 Modrinth 格式的启动器可以直接导入 `.mrpack`，服务端仍需单独安装。不要同时放入多个版本的 MobArena JAR。

[Fabric 安装入口](https://fabricmc.net/use/) · [Fabric API 固定版本](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.141.6+1.21.11/)

当前协议为 **v7**，不要混用 v6/v4 等历史版本；新增计数、私有标记和地形场景为可选扩展，完整显示使用双端同版 0.8.0-alpha.1。原版无模组客户端不能进入此服。各职业成长按稳定 ID 独立保存；运行时 `combat_actor` attachment 不写入存档、不复制到重生实体。开关各有独立偏好与原物暂存 attachment，不扩大原九格职业保存格式。迁移前先备份世界，不要把新存档交回旧模组继续写入。

## 玩家操作

1. 职业进入/退出的正式玩家流程尚未定义。当前名册、`/mobarena kit`、`/mobarena select skeleton` 及退出命令只保留为 **OP 管理员调试入口**，普通玩家不能自行选职或卸职；已有已装备职业的普通玩家仍可继续战斗和恢复存档。没有接入商店购买校验，也没有把调试入口当作正式匹配/大厅流程。
2. 第 **1** 格为专属 3D 普攻武器。右键短按完成一轮，持住按有效攻速循环，强化攻击替换对应模型系列。近战和远程都使用右键，左键原版攻击不授予职业伤害。
3. 默认模式取出第 1 格时显示**只有自己能看到的贴地普攻范围**，读取有效攻击距离；League 模式改为按住 **A** 才显示。地形、墙体和高低差仍可能使实际攻击落空。打开界面、失焦、死亡、换世界、卸职或开始技能预览时隐藏范围。
4. 第 **2–5** 格对应 Q/W/E/R。按住数字键预览，松键释放；预览期间点右键会**取消范围并立即切回第 1 格**，之后松数字键不会补放，取消用的这次右键也不会触发普攻。**Ctrl + 2/3/4/5** 只加点，不施法。此处是双端模组输入，不是旧 Paper 的切格/右键持用方案。
5. 第 **6** 格为被动说明，第 **7** 格显示技能点。主动未学习时显示锁，冷却用数字和饼图共同标示。详细 HUD 在技能下方用五格显示学习进度，右上角显示本次技能消耗。
6. OP 的第 **8** 格「训练徽记」打开训练界面，第 **9** 格为「管理员调试退出」。两者均可持物右键，或在个人背包里空光标左/右单击（创造模式限 Inventory 页）；训练徽记仍打开原训练界面，不是直接升一级。Shift、数字键交换、丢弃等不触发这些固定道具。`/mobarena leave` 也仅限 OP，客户端发出退出数据包仍经服务端权限检查。调试退出归还原九格快捷栏与原装备，切换职业不覆盖其他职业的成长。

**MOBA 视角**　默认控制选职后按 **V** 进入俯视，再按一次恢复原视角。League 控制自动维持俯视，**V** 用于第五装备位。俯角默认 **56°**、独立视场 **42°**、距离 **24 格**，可在客户端 `config/mobarena-camera.json` 调整。旧版 11 格默认距离会自动改到 24 格，其他有效自定义距离沿用。离开俯视使用原全局 FOV。背包可切换左侧和右侧镜头，WASD依画面方向移动并转身朝移动方向，停步保留朝向。出手方向由世界光标决定。

**技能自动瞄准**　默认关闭，点击主背包第三排最右格准星开关。开启后攻击性技能在释放时按技能射程、条件、队伍、遮挡和弹道规则选目标，优先可见敌方玩家，再选怪物及敌对召唤物。普攻沿用玩家指令。开关状态随玩家保存，原格物品退选后归还。

## 背包设置与详细面板

主背包最后一排最左格（库存索引 `27`）切换详细 HUD。第一排右侧三格分别是镜头侧向（`15`）、镜头解锁（`16`）和 League 控制（`17`）。镜头侧向默认左侧，点一次切到右侧。镜头解锁在 League 开启时显示。开关在个人背包里使用，原格物品暂存，退出职业后归还。

**背包按键**　详细 HUD 开启时，**M** 打开或关闭生存/创造个人背包，原背包键不再打开背包；Esc 仍可关闭。关闭详细 HUD 后，默认控制恢复用户的原版背包键（默认 E），League 简版恢复 C。仅在装备职业时接管，不改全局键位、不拦截聊天或其他界面；League 的 E 召唤师技能保持可用。

**背包属性**　生存/创造个人背包不绘制或点击护甲装备槽，原装备仍保留，不删除或换槽；职业伤害的防御按平台规则结算。替换区域显示服务端有效属性与职业等级/经验，技能点另在第 7 格和详细 HUD 显示。例如 `生命：200/700 (+5/5s)` 表示当前/上限和实际每 5 秒恢复；非蓝条显示怒气、能量或热量。数值来自权威 actor 与状态修正，不从武器介绍反推。

**详细 HUD**　俯视时左侧默认显示八项常用属性，点击即可展开或收起详细属性。其他视角保持原来的属性表。其余区域依次显示英雄头像和被动、英雄技能与召唤师技能、生命/资源/经验、六格装备和金币。League 控制下英雄技能下方标记 **1–4**，召唤师位下方标记 **Q/E**，装备空槽按行标记 **R/T/F** 与 **G/V/B**。Buff/Debuff 位于技能区上方，悬停可查看剩余时间、层数和效果。

详细 HUD 不显示 MobArena 在物品栏上方的动作栏白字，包括背包状态切换、管理员道具、施法和加点提示。从简版切到详细版时也隐藏尚未到期的已标记提示。资源不足继续闪烁资源槽，未学习技能继续闪烁锁图标；简版文字、原版或其他模组消息不受此过滤影响。

**League 控制**　**WASD** 沿画面方向移动，右键朝光标普攻一次，**1/2/3/4** 对应四个英雄技能，**Ctrl + 1/2/3/4** 加点。**Q/E** 调用召唤师技能，**R/T/F/G/V/B** 调用装备技能，详细 HUD 按 **M**、简版按 **C** 打开背包。键盘施法在按下时触发，详细 HUD 支持悬停技能和鼠标拖拽施放，右键取消拖拽。

**镜头解锁**　只在 League 控制开启时显示。打开后鼠标贴屏幕边缘平移镜头。视野仍服从已加载区域、原版可见性和队伍规则。

装备、召唤师技能与金币未设计时保持禁用/不可用。`BattleLoadout.Provider` 接回后，服务端仍需验证所有权、冷却、资源和生命周期；客户端占位不能绕过校验。

**地面拾取**　装备职业期间，只有特殊物品清单中的物品能被自动拾取。默认清单为空，普通掉落物留在地上。退出职业后恢复原版拾取。[特殊物品清单配置](../docs/datapack-fabric.zh-CN.md#职业拾取清单)

**专属资源**　烈焰人显示热量三段、猪灵显示五档战斗金粒、劫掠兽显示冲势，骑兵势能与能量并存。太极劲、疾羽风行、寒霜息、巨躯狂化与裂纹铁躯使用独立计数槽；无蓝英雄不显示法力兜底。悬停可看当前值、来源与剩余时间。苦力怕50为灰色参考刻度，85为现有规则实际强化阈值；本批未因UI刻度改玩法。[全资源表](../docs/skill-vfx-runtime.zh-CN.md#职业资源条)

**私有叠层标记**　叠敌方层数的地面细环、头顶印记与计数仅施加者可见，毒伤、声纹、凋印与棱光灼痕均接入；其他视角不显示这些标记。受术者自己的 Debuff 面板仍有真实层数、持续时间和效果。标记按真实状态来源、时间和净化结果更新，不猜最近敌人，也不显示其他施加者的独立层数。

默认新角色 1 级有 1 个技能点，主动技能尚未学习。Q/W/E 的五阶门槛为 1/3/5/7/9 级，R 的三阶门槛为 6/11/16 级。每级 1 点，18 级共 18 点。被动按各职业规则自动成长。服主可以通过数据包调整。蓄力、充能、多段和引导由服务端结算。

职业战斗快捷栏首选 **1.45 倍**：格子从 20 px 增至约 29 px，图标从 16 px 增至约 23.2 px，生命、资源、经验和状态同步对齐。小窗口/副手会限制倍率，选角与训练图标最大 **28 px**。**个人背包的真实点击槽仍为原版 16 px**，没有为了视觉放大而错改容器点击坐标。

33 个职业的主要技能与变招使用从原始图板导出的 128×128 图标。自动联动可以沿用对应职业的图标。手持技能选择器时显示该职业的 3D 普攻武器。[美术制作说明](art/README.md)

生命、护盾和职业资源使用数字 HUD，一级生命约 660–1650。白盾/魔法紫盾/免控黑盾/物理橙盾/法术格挡/弹道格挡分别用不同颜色；同名被动盾不叠加，重伤仅影响治疗，容量盾在职业防御计算前吸收原始伤害。黑盾不自动解除已有控制；斩杀可配置绕过容量护盾，但仍受法术格挡与原生无敌检查。受术者有跟随状态特效，状态饼图可以悬停。所有时装不改变玩家碰撞箱；骑乘组合是客户端图层，不创建玩家乘骑关系。

## 低空漂浮

蜜蜂、烈焰人、恶魂、幻翼、凋零默认低空漂浮，末影龙仅盘旋态启用、栖落态关闭。默认视觉抬高 0.35 格、起伏幅度 0.03 格、周期 72 tick，切相约 6 tick 平滑过渡，整身、手持模型和武器拖尾同步。它是职业基础外观设定，不占技能或 Buff 图标、不改文案和真实物理属性；第一人称相机与 GUI 不整体抬高，游泳、骑乘、滑翔、击飞/位移等动作避让。[数据包配置](../docs/datapack-fabric.zh-CN.md#低空漂浮)

该扩展从历史 0.5.1 引入，当前 beta.10 继续保留；双端仍应安装同版 beta.10，不与历史 v4 客户端混用。0.5.1 当时的可选 `hover_state` 渠道与验证记录见[历史交接](../docs/handoff-fabric-0.5.1.zh-CN.md)。

## 原生动作与移动控制

服务端确认的普攻周期驱动第一/第三人称骨骼和连续握持动画，强化攻击更换动作；主动/变招可由数据包覆写参数或 2–64 个关键帧。205条技能记录有逐阶段原生 VFX 场景；骨骼端点驱动 GPU Ribbon、地形贴花、淡出、泛光和局部折射，蓄力倍率与拖拽长度使用同一权威 Region 定义。受击只有视觉顿帧/镜头位移，大招有 FOV 动态变化，不暂停网络、输入或服务端模拟。[制作方法](../docs/native-player-actions.zh-CN.md)

眩晕/禁锢拦截客户端移动、主动跳跃与进攻输入，服务端同时校验；不使用缓慢 255 或每 tick 玩家传送拉回。普通坠落、击飞和外部击退保留权威物理轨迹，根定控制优先于恐惧/嘲讽强制行走。可安全重建的即时自主突进/闪现，在真正施法时本地预测，不等待一次网络往返；纯预览、延迟/目标依赖和状态条件不提前移动。服务器校验碰撞、整个身体体积、边界与已加载区块，确认后只对有限视觉偏差平滑纠正。高延迟仍可能纠偏，不承诺 0ms 输入延迟。

持续区域、路径、光环和特殊物件同步开始、重定向、续租和结束节点，在客户端按帧重建；反弹、阻挡和命中仍以服务器为准。视觉不受每 tick 位置包更新率约束，但**伤害与碰撞仍按服务器 20Hz 模拟**。超过 GPU 大纹理预算时退化为单 pass，保留原生 Ribbon/贴花。

普攻前摇、释放、命中、暴击、击杀与技能蓄力/释放有分层音效，服务器确认动作后才播放，纯预览不发命中声。职业声音及技能施法声音可由数据包覆盖；自定义音频仍需客户端资源包。

## OP 训练与零级修复

详细 HUD 按 **M** 开关背包；简版默认控制沿用原版背包键（默认 **E**）、League 按 **C**。主背包第一排第一格「冷却沙漏」切换正常/无主动冷却，第二格「等级刻盘」切换满级全技能与 0 级。普攻间隔、资源和被动冷却不因主动无冷却而取消。悬停沙漏、刻盘或自动瞄准准星可看状态和用途，Ctrl 展开详细说明。

背包训练按钮与技能按键共用 v6 输入序号，服务端仍检查 OP 权限与当前职业生命周期；不使用旧的零序号兼容包。

切到 0 级后，持第 8 格训练徽记右键，或在个人背包里点击它，再于训练界面点击「升一级」，会升到 1 级并按配置取得技能点；可以继续逐级点击，不需要先杀敌。客户端以 `-1` 表示没有升级请求，0 不再被误用作请求哨兵。退出英雄或失去 OP 时恢复进入训练前的真实成长、资源和技能冷却。

`/mobarena level` 为 OP 逐级升级命令，`/mobarena dummy` 在瞄准地面召唤 1000 生命木桩。训练物品与原背包槽位均单独暂存和恢复。

## 默认名册

骷髅、僵尸、苦力怕、末影龙、凋零、远古守卫者、坚守者、烈焰人、恶魂、史莱姆、铁傀儡、蜘蛛、洞穴蜘蛛、末影人、溺尸、流浪者、凋零骷髅、岩浆怪、猪灵、猪灵蛮兵、僵尸猪灵、幻翼、蜜蜂、熊猫、守卫者、蠹虫，以及劫掠兽、鸡骑士、蜘蛛骑士、骷髅马骑兵、闪电苦力怕、杀人兔、变异巨尸。

默认完整记录在 `src/main/resources/data/mobarena/mobarena/professions/`，与[本轮手册](../docs/roster-fabric-0.5.0.zh-CN.md)同源。不同职业采用蓄力、多段、充能、引导、恐惧、真伤、生命代价、冷却互相回收、手动/资源阈值变招、脆弱假身和有界召唤 AI；死亡后续战/复活、完整镜像分身和敌方技能复制尚未实现。当前全英雄文案及旧 HTML 兼容入口均已同源更新。

## 数据包与平台

服主可以在世界 `datapacks/` 目录覆盖完整职业、状态、视觉/模型元数据与全局配置，并用 `/reload` 接回。新增、隐藏、删除职业，属性与技能成长，条件树、变招、范围/路径、持续区域、光环、Buff/Debuff、临时地形及真正的原版函数均由通用运行时处理。成功重载原子替换目录并同步客户端，校验失败保留旧 MobArena 目录。

文件布局、字段、上限及离线诊断见[数据包作者指南](../docs/datapack-fabric.zh-CN.md)。覆盖是整条记录替换，不是字段补丁；新增几何/物件物理仍需扩展 Java 原语，新模型/PNG 不能仅靠数据包安装到客户端。

`FabricPlatform` 将原纯 Java API/Engine 纳入同一个模组，实际复用统一时钟、生命周期 scope、属性缓存、事件总线和抵抗公式，不依赖 Paper、ProtocolLib 或 Fabled。实体挂载的 `NativeCombatActor` 实现共享 `CombatActor` 契约，持有运行时职业、属性视图、原生生命观察端和 scope；全局表只做迭代索引。原生伤害包装器按目标、伤害源与调用帧确认归属，不把同步回调里的无关伤害误当成职业伤害。HP 只由原生 `hurtServer` 扣减，附件观察端拒绝第二次 `OWNED_HEALTH` 提交。本期并未迁移 Paper 商店货币/购买档、游戏内时装建模工坊或保护插件钩子。

## 开发与验证

在本目录使用 JDK 21，Windows 用 `gradlew.bat` 与 `py`，macOS/Linux 用以下命令。只编译 Fabric 相关源集并诊断配置，不构建根 Maven/Paper 项目，也不运行单测：

```sh
python3 tools/roster_v8.py --write
python3 art/v8_skill_icons.py
python3 art/v8_catalog_bindings.py
python3 art/build_native_skill_scenes.py --skip-fingerprints
./gradlew compileJava compileClientJava validateCatalog remapJar -x test
python3 package_playtest.py build/libs/mobarena-0.8.0-alpha.1.jar --skip-checksums
```

发布映射 JAR 在 `build/libs/`，导出物在 `dist/`。已拉取生成资源时可直接执行 Gradle；修改作者配方后再按上列顺序生成。`validateCatalog` 检查规则与同步预算，NativeScene 生成器检查几何、阶段及真实来源。本轮按用户要求不运行摘要/哈希审计；不要运行旧规则 v5/v6 配方、`import_legacy_catalog.py` 或 `import_roster.main` 覆盖 v8 名册，也不要用旧派生作者覆盖新技能绑定。[美术作者顺序](art/README.md)说明龙样式的选择性生成，软件预览不是 Minecraft 截图。[当前验证记录](../docs/progress.zh-CN.md)

**严格作者环境：** 旧骷髅PNG的历史复现缺口已在Windows cp311/Pillow13.0.0锁定环境下解决，完整作者严格检查通过；旧环境失败记录保留原含义，不加容差或重画旧素材。[环境锁、选择性生成与新作者顺序](art/README.md)说明如何复跑；资源一致性不替代实际画面验收。

首次启动需要服主阅读并同意 [Minecraft EULA](https://www.minecraft.net/eula)，再运行 `python3 play.py server --accept-eula`；已接受后可省略该参数。本机已有接受记录。第二个终端运行 `python3 play.py client`，本地开发角色 `ArenaTester` 连接 `127.0.0.1:25566`，仅回环监听。启动工具会编译开发源集并下载发行源资源，不等于发行JAR安装验证；本轮已启动本机双端，选定实机证据见进度页。

练习世界继续存放在 `run/server/skeleton-practice/`，名称仅为兼容旧目录。新电脑可在 server 命令添加 `--restore-checkpoint` 恢复[世界及角色快照](checkpoint/manifest.json)，已有世界优先。主快照为 2026-11-28 更新 v8 前正常保存的 74 文件，由 alpha.8 写入。manifest 另保留 25568 副本中手动试玩角色 VictimB 的独立 81 文件快照，须单独恢复并使用同一角色身份，不自动覆盖原服；均不包含保存之后的实时变化。本轮按用户要求不生成摘要，恢复仍检查文件大小、数量和路径。旧快照保留。

历史 [0.2.0 使用与实机证据](../docs/handoff-fabric-0.2.0.zh-CN.md)、[JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-skeleton-0.2.0.jar)和[整合包](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.2.0.mrpack)以及 [0.3.0 全英雄接入](../docs/handoff-fabric-0.3.0.zh-CN.md)、[0.3.1 图标/界面记录](../docs/handoff-fabric-0.3.1.zh-CN.md)保留，不能代替当前版本验收。新版本逐项实际通过和未验条件见[v7分账清单](../docs/todo/hero-redesign-v7.zh-CN.md)；多人性能已按用户决定通过，未实测，本轮不继续测试。
