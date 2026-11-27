# MobArena · 双端 Fabric 全英雄战斗平台

**当前 v7 开发包为 0.7.0-alpha.2**，包含 34 英雄、210 技能记录和 92 状态。开发分支为 `codex/v7-arena-geometry`，新增掠夺者、19 怪物改模、高清图标、原稿数值与确认命中反馈。双端使用同一 JAR，沿用 Minecraft Java 1.21.11、Java 21 和 Fabric 协议 v6。[当前进度与验收范围](../docs/progress.zh-CN.md#fabric-070-alpha2) · [双端 JAR](dist/mobarena-0.7.0-alpha.2.jar) · [客户端 MRPACK](dist/MobArena-Fabric-0.7.0-alpha.2.mrpack)

### 之前的开发快照

**v7 开发版 0.7.0-alpha.1** 已接入首批平面战斗判定。新电脑可从 [v7 开发分支](https://github.com/SmileSlight/minecraft-mob-arena/tree/codex/v7-arena-geometry) 接续。客户端和服务端使用同一份 JAR。实机验收与后续批次见 [进度](../docs/progress.zh-CN.md#fabric-070-alpha1--v7-战斗判定首批)。[双端 JAR](dist/mobarena-0.7.0-alpha.1.jar) · [客户端 MRPACK](dist/MobArena-Fabric-0.7.0-alpha.1.mrpack)

**当前已合入 `main` 的 v6 试玩包为 0.6.0-beta.10。** 客户端和服务端使用同一份 JAR，Minecraft Java 1.21.11、Java 21、Fabric 协议 v6，目录含 33 职业、205 技能记录、87 状态。逐技能原生场景、专属资源 UI、施加者私有叠层标记和临时地形精确租约已接线；详细 HUD 继续隐藏 MobArena 动作栏白字、用 **M** 开关背包和点击训练/退出道具。完整源码与产物通过 [PR #6](https://github.com/SmileSlight/minecraft-mob-arena/pull/6) 交付；[PR #7](https://github.com/SmileSlight/minecraft-mob-arena/pull/7) 另归档 v7 资料，**没有实现v7英雄、怪物形态或新手感**。[发布与合并记录](../docs/progress.zh-CN.md#2026-11-27发布记录) · [双端 JAR](dist/mobarena-0.6.0-beta.10.jar) · [客户端 MRPACK](dist/MobArena-Fabric-0.6.0-beta.10.mrpack) · [VFX/资源作者交接](../docs/skill-vfx-runtime.zh-CN.md)

历史 **0.5.1 / 协议 v4** 的名册和发布记录保留原版含义，不能代替 beta.10。数值为金色、Buff 名称为绿色、Debuff 名称为红色；已学习技能显示当前阶数，未学习时保留各阶斜线数值。按住 Ctrl 展开具体效果与规则。

[离线全英雄 HTML 图鉴](hero-guide.html) · [全职业数值与技能手册](../docs/roster-fabric-0.5.0.zh-CN.md) · [逐技能 VFX 静态覆盖](../docs/skill-vfx-coverage.zh-CN.md) · [v6 清单与验收](../docs/todo/hero-redesign-v6.zh-CN.md)。[旧版图鉴](../docs/fabric-skill-gallery.zh-CN.md)保留 0.4.x 内容，不是本轮默认数值。

规则与时装作者入口为 `tools/roster_v6.py`、`art/hero_costumes.py`；旧体素技能模型由 `art/v6_skill_effects.py` 保留作为回退。逐技能原生网格由 `art/build_native_skill_scenes.py` 与三个 `vfx_scenes_*` 模块生成，`--check` 只读核对。新增 PNG/模型不能仅靠服务端数据包分发；本批不刷新 HTML。

[SHA-256 清单](dist/SHA256SUMS) · [当前进展](../docs/progress.zh-CN.md) · [动作/时装作者指南](../docs/native-player-actions.zh-CN.md) · [数据包作者指南](../docs/datapack-fabric.zh-CN.md)

源码接续入口为[主干 main](https://github.com/SmileSlight/minecraft-mob-arena/tree/main)，已发布产物通过仓库 `dist/` 提供；具体提交与合并 SHA 见[发布记录](../docs/progress.zh-CN.md#2026-11-27发布记录)。新电脑继续 v7 时先读 [分批 TODO](../docs/todo/hero-redesign-v7.zh-CN.md)与[原稿/原图分包](../docs/design-bundles/v7/README.md)，不从 `master` 接续。静态报告的 `publication: not_evaluated_by_static_audit` 不判断 Git 发布状态；源码已合入也不等于实机验收。装备、召唤师技能和金币只预留提供者接口，默认不可用。

0.5.0 的历史交付为 [PR #4](https://github.com/SmileSlight/minecraft-mob-arena/pull/4)和 [fabric-v0.5.0 Release](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/fabric-v0.5.0)，其资产保留。当前 v6 人形时装与技能规则已接入，实施和未验收内容以[v6 清单](../docs/todo/hero-redesign-v6.zh-CN.md)与本批进度为准。

## 离线技能图鉴

浏览器直接打开 [hero-guide.html](hero-guide.html)，或兼容旧路径 [editor.html](../mob-core/src/main/resources/editor.html)。沿用既有 v6 全英雄只读图鉴与本地 2D 图标；没有模型、动画、战斗演练、配置编辑、外部脚本或网络素材。支持英雄/技能/状态搜索、机制和资源筛选、职业等级与技能阶数切换、全英雄展开、状态总览与打印。

数字为金色、Buff 名绿色、Debuff 名红色。主动技能、同槽变招与自动记录分开；变招在游戏中继承同槽阶数。资源显示以当前职业类型为准，猪灵为战斗金粒，不是商店金币；回复与自然衰减按每五秒展示。状态卡是默认定义，施加时长/强度及前提在具体技能内另列；重伤不削减护盾。

页面是当前数据包配置快照，不连接运行中的服务器，也不模拟实际玩家加点或最终伤害。修改职业/状态/图标后，在仓库根目录执行 `node fullmod/tools/build_hero_guide.mjs` 刷新两个入口，再执行同命令的 `--check` 确认同源。模板在 `tools/hero-guide.template.html`；勿运行旧 Paper 图标/预览同步脚本覆盖它。单独刷新图鉴不需要构建模组。0.5.1 延续 0.5.0 已回填的全英雄文案，低空漂浮与末影龙条件修复不改角色或技能文字。

批准后的[润色稿](../docs/hero-copywriting.zh-CN.md)通过 `node fullmod/tools/import_hero_copy.mjs --apply` 回填；无参数仅预览，`--check` 只读校验。仅替换文字，持久覆盖 `tools/hero-copywriting.zh-CN.json` 在作者工具生成描述后应用，保留数值、条件和稳定 ID。所有步骤及当前产物边界见[文案工作流](../docs/hero-copywriting-workflow.zh-CN.md)。外部数据包若完整覆盖职业或状态，仍需自行同步对应文案，不能用模组默认值覆盖服务器自定义规则。

## 安装

客户端和专用服务器都安装 **Fabric Loader 0.18.4**、**Fabric API 0.141.6+1.21.11**，将上方同版本 MobArena JAR 放进各自的 `mods/`。模型、技能图标和状态图标随模组提供，不需要安装旧 Paper 插件或旧资源包。支持 Modrinth 格式的启动器可以直接导入 `.mrpack`，服务端仍需单独安装。不要同时放入多个版本的 MobArena JAR。

[Fabric 安装入口](https://fabricmc.net/use/) · [Fabric API 固定版本](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.141.6+1.21.11/)

当前协议为 **v6**，不要混用 v4 等历史版本；新增计数、私有标记和地形场景为可选扩展，完整显示仍建议双端同版 beta.10。原版无模组客户端不能进入此服。各职业成长按稳定 ID 独立保存；运行时 `combat_actor` attachment 不写入存档、不复制到重生实体。开关各有独立偏好与原物暂存 attachment，不扩大原九格职业保存格式。迁移前先备份世界，不要把新存档交回旧模组继续写入。

## 玩家操作

1. 职业进入/退出的正式玩家流程尚未定义。当前名册、`/mobarena kit`、`/mobarena select skeleton` 及退出命令只保留为 **OP 管理员调试入口**，普通玩家不能自行选职或卸职；已有已装备职业的普通玩家仍可继续战斗和恢复存档。没有接入商店购买校验，也没有把调试入口当作正式匹配/大厅流程。
2. 第 **1** 格为专属 3D 普攻武器。右键短按完成一轮，持住按有效攻速循环，强化攻击替换对应模型系列。近战和远程都使用右键，左键原版攻击不授予职业伤害。
3. 默认模式取出第 1 格时显示**只有自己能看到的贴地普攻范围**，读取有效攻击距离；League 模式改为按住 **A** 才显示。地形、墙体和高低差仍可能使实际攻击落空。打开界面、失焦、死亡、换世界、卸职或开始技能预览时隐藏范围。
4. 第 **2–5** 格对应 Q/W/E/R。按住数字键预览，松键释放；预览期间点右键会**取消范围并立即切回第 1 格**，之后松数字键不会补放，取消用的这次右键也不会触发普攻。**Ctrl + 2/3/4/5** 只加点，不施法。此处是双端模组输入，不是旧 Paper 的切格/右键持用方案。
5. 第 **6** 格为被动说明，第 **7** 格显示技能点。主动未学习时显示锁，冷却用数字和饼图共同标示。详细 HUD 在技能下方用五格显示学习进度，右上角显示本次技能消耗。
6. OP 的第 **8** 格「训练徽记」打开训练界面，第 **9** 格为「管理员调试退出」。两者均可持物右键，或在个人背包里空光标左/右单击（创造模式限 Inventory 页）；训练徽记仍打开原训练界面，不是直接升一级。Shift、数字键交换、丢弃等不触发这些固定道具。`/mobarena leave` 也仅限 OP，客户端发出退出数据包仍经服务端权限检查。调试退出归还原九格快捷栏与原装备，切换职业不覆盖其他职业的成长。

**MOBA 视角**　默认控制选职后按 **V** 进入俯视，再按一次恢复原视角。League 控制自动维持俯视，**V** 用于第五装备位。俯角默认 **45°**、距离 **11 格**，可在客户端 `config/mobarena-camera.json` 调整。背包可切换左侧和右侧镜头，WASD 依照当前画面方向移动。出手方向由世界光标决定。

**技能自动瞄准**　默认关闭，点击主背包第三排最右格准星开关。开启后攻击性技能在释放时按技能射程、条件、队伍、遮挡和弹道规则选目标，优先可见敌方玩家，再选怪物及敌对召唤物。普攻沿用玩家指令。开关状态随玩家保存，原格物品退选后归还。

## 背包设置与详细面板

主背包最后一排最左格（库存索引 `27`）切换详细 HUD。第一排右侧三格分别是镜头侧向（`15`）、镜头解锁（`16`）和 League 控制（`17`）。镜头侧向默认左侧，点一次切到右侧。镜头解锁在 League 开启时显示。开关在个人背包里使用，原格物品暂存，退出职业后归还。

**背包按键**　详细 HUD 开启时，**M** 打开或关闭生存/创造个人背包，原背包键不再打开背包；Esc 仍可关闭。关闭详细 HUD 后，默认控制恢复用户的原版背包键（默认 E），League 简版恢复 C。仅在装备职业时接管，不改全局键位、不拦截聊天或其他界面；League 的 E 召唤师技能保持可用。

**背包属性**　生存/创造个人背包不绘制或点击护甲装备槽，原装备仍保留，不删除或换槽；职业伤害的防御按平台规则结算。替换区域显示服务端有效属性与职业等级/经验，技能点另在第 7 格和详细 HUD 显示。例如 `生命：200/700 (+5/5s)` 表示当前/上限和实际每 5 秒恢复；非蓝条显示怒气、能量或热量。数值来自权威 actor 与状态修正，不从武器介绍反推。

**详细 HUD**　从左到右是详细属性、英雄头像和被动、英雄技能与召唤师技能、生命/资源/经验、六格装备和金币。League 控制下英雄技能下方标记 **1–4**，召唤师位下方标记 **Q/E**，装备空槽按行标记 **R/T/F** 与 **G/V/B**。Buff/Debuff 位于技能区上方，悬停可查看剩余时间、层数和效果。

详细 HUD 不显示 MobArena 在物品栏上方的动作栏白字，包括背包状态切换、管理员道具、施法和加点提示。从简版切到详细版时也隐藏尚未到期的已标记提示。资源不足继续闪烁资源槽，未学习技能继续闪烁锁图标；简版文字、原版或其他模组消息不受此过滤影响。

**League 控制**　**WASD** 沿画面方向移动，右键朝光标普攻一次，**1/2/3/4** 对应四个英雄技能，**Ctrl + 1/2/3/4** 加点。**Q/E** 调用召唤师技能，**R/T/F/G/V/B** 调用装备技能，详细 HUD 按 **M**、简版按 **C** 打开背包。键盘施法在按下时触发，详细 HUD 支持悬停技能和鼠标拖拽施放，右键取消拖拽。

**镜头解锁**　只在 League 控制开启时显示。打开后鼠标贴屏幕边缘平移镜头。视野仍服从已加载区域、原版可见性和队伍规则。

装备、召唤师技能与金币未设计时保持禁用/不可用。`BattleLoadout.Provider` 接回后，服务端仍需验证所有权、冷却、资源和生命周期；客户端占位不能绕过校验。

**地面拾取**　装备职业期间，只有特殊物品清单中的物品能被自动拾取。默认清单为空，普通掉落物留在地上。退出职业后恢复原版拾取。[特殊物品清单配置](../docs/datapack-fabric.zh-CN.md#职业拾取清单)

**专属资源**　烈焰人显示热量三段、猪灵显示五档战斗金粒、劫掠兽显示冲势，骑兵势能与能量并存。太极劲、疾羽风行、寒霜息、巨躯狂化与裂纹铁躯使用独立计数槽；无蓝英雄不显示法力兜底。悬停可看当前值、来源与剩余时间。苦力怕50为灰色参考刻度，85为现有规则实际强化阈值；本批未因UI刻度改玩法。[全资源表](../docs/skill-vfx-runtime.zh-CN.md#职业资源条)

**私有叠层标记**　叠敌方层数的地面细环、头顶印记与计数仅施加者可见，毒伤、声纹、凋印与棱光灼痕均接入；其他视角不显示这些标记。受术者自己的 Debuff 面板仍有真实层数、持续时间和效果。标记按真实状态来源、时间和净化结果更新，不猜最近敌人，也不显示其他施加者的独立层数。

默认新角色 1 级有 1 个技能点，主动技能尚未学习。Q/W/E 的五阶门槛为 1/3/5/7/9 级，R 为 3/6/9/12/15 级，17 和 18 级各额外获得 1 点。被动按各职业规则自动成长。服主可以通过数据包调整。蓄力、充能、多段和引导由服务端结算。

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
./gradlew compileJava compileClientJava validateCatalog remapJar -x test
python3 tools/roster_v6.py --check
python3 art/hero_costumes.py --check
python3 art/v6_skill_effects.py --check
python3 art/v6_skill_icons.py --check
python3 art/build_native_skill_scenes.py --check
python3 art/preview_native_scenes.py --check
python3 package_playtest.py build/libs/mobarena-0.6.0-beta.10.jar
python3 tools/check_release.py dist/mobarena-0.6.0-beta.10.jar dist/MobArena-Fabric-0.6.0-beta.10.mrpack --report dist/verification-0.6.0-beta.10.json
```

发布映射 JAR 在 `build/libs/`，导出物在 `dist/`。`validateCatalog` 检查规则与同步预算，原生场景和归档检查另核对几何、阶段、参考哈希与新类。不要运行旧 v5 配方、`import_legacy_catalog.py` 或 `import_roster.main` 覆盖 v6 名册。本批未重生成时装/图标或同步 HTML；软件预览不是Minecraft截图。[本批验证记录](../docs/progress.zh-CN.md#fabric-060-beta10)

**已知作者复现缺口：** `art/hero_costumes.py --check` 在本机图像环境下对 `skeleton.png` 严格检查失败；模型 JSON 与肖像完全一致，但材质像素不等。不得用容差接受或重写既有 PNG 来使检查变绿。[差异数量、环境与证据边界](../docs/skill-vfx-runtime.zh-CN.md#构建与验证)见本批交接，归档与源资源一致性检查不替代作者配方复现。

需要启动本地练习服时，先自行阅读并同意 [Minecraft EULA](https://www.minecraft.net/eula)，再运行 `python3 play.py server --accept-eula`；后续可省略该参数。第二个终端运行 `python3 play.py client`，本地开发角色 `ArenaTester` 连接 `127.0.0.1:25566`，仅回环监听。启动工具会编译开发源集并下载发行源资源，不等于已发布 JAR 的安装验证。**本轮没有启动服务端/客户端，也没有设置 EULA。**

练习世界继续存放在 `run/server/skeleton-practice/`，名称仅为兼容旧目录。新电脑可在 server 命令添加 `--restore-checkpoint` 恢复[历史世界快照](checkpoint/manifest.json)，已有世界优先；该快照是 0.2.0 资料，不包含本轮全英雄实机验证。

历史 [0.2.0 使用与实机证据](../docs/handoff-fabric-0.2.0.zh-CN.md)、[JAR](dist/mobarena-skeleton-0.2.0.jar)和[整合包](dist/MobArena-Fabric-0.2.0.mrpack)以及 [0.3.0 全英雄接入](../docs/handoff-fabric-0.3.0.zh-CN.md)、[0.3.1 图标/界面记录](../docs/handoff-fabric-0.3.1.zh-CN.md)保留，不能据此宣称本地 0.6.0-beta.10 已通过实机验收。新版本的 Shader、原生动作/时装、控制预测、伤害/上限 Mixin、多人性能、音效与地形崩溃恢复均待实际验收。
