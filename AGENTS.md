# MobArena 开发交接

开发主线为双端 Fabric，当前工作版本 **0.4.6 / 协议 v3**。先读[当前进度](docs/progress.zh-CN.md)、[0.4.0 交接](docs/handoff-fabric-0.4.0.zh-CN.md)、[动作与时装](docs/native-player-actions.zh-CN.md)、[模组使用说明](fullmod/README.md)及[数据包作者指南](docs/datapack-fabric.zh-CN.md)。`ArenaCatalog` 原子加载与同步数据包；`ArenaServer`、`ArenaCombat`、`ArenaSkills`、`ArenaStatuses` 驱动 26 职业，`HeroProfile` 保存独立成长和旧档迁移。`NativeCombatActor` 真正实现共享 `CombatActor` 并挂在实体 runtime attachment 上，全局 `ACTORS` 仅为迭代索引；scope、属性视图和原生健康观察端均随实体清理，不复制运行时状态到重生实体。`NativeDamageMixin` 为每次 `hurtServer` 包装独立调用帧，只有目标与伤害源匹配的首次 prepared hit 才跳过再次职业计算；无关同步伤害不得继承父调用归属。HP 仍由原版唯一扣减，`HealthBackend.commit` 拒绝 owned 提交。

`PlayerActions` 驱动玩家六骨骼/整身/双手，114 主动变招与 24 武器 family 默认绑定；`DefaultCostumes` 为全部 26 英雄绘制唯一原生 Avatar layer，`presentation.appearance.parts` 支持六骨骼 ItemModel，旧三段自定义模型仅作降级兼容。禁止恢复 `SkeletonVisuals.appearances` 重复时装拼装。`GpuSkillFx` 使用原生管线、帧时钟、骨骼 Ribbon、贴花、独立 bloom 和 scene-copy 局部折射；`ClientRegions` / `ClientObjects` 从语义开始、重定向、续租和结束节点重建持续视觉，不恢复每两 tick 广播位置。只有视觉按帧更新，服务端伤害/碰撞仍 20Hz；视觉顿帧不得冻结输入/网络/规则。

`ClientControl` 拦截移动/跳跃/攻击，服务端包与行为同时校验；玩家禁锢不能每 tick teleport，物品使用不能补偿基础移速。`ClientMotion` 只在真正 CAST 的安全即时自主位移预测，preview/延迟/光环/目标依赖/状态条件不先移动；预测期间只发送旋转，不发送预测坐标。`ServerMotion` 校验整个碰撞体、路径、边界和已加载 chunk；小误差仅视觉平滑。固定强控优先于 fear/grab steering，打断 voluntary motion，但保留外部击退、击飞及重力。队列输入捕获 world、catalog generation 与 classScope lease，重载/换职/换世界不得续跑旧 CAST。

俯视自动瞄准由主背包槽 35 的常驻开关控制，默认关闭。短按普攻固定本次出手方向；长按保留鼠标瞄准。数字键 2–5 持住预览、松键释放，右键取消立即回 1、不补放且不触发普攻；Ctrl 加点。第 1 格右键短按一轮、持住按攻速循环，本人看见贴地普攻范围。所有客户端输入包括 E 背包训练按钮共用 `SkeletonClient.send` 的正序号，禁止恢复零序号构造。潜行被动只在 false→true 边沿派发，失败/观战消费输入，生命周期重建不补触发。名册、选职和退出仍只供 OP 调试，命令/网络服务端鉴权；不提前设计正式玩家进入/退出流程。默认跳过单测，在 `fullmod/` 定向执行 `compileJava compileClientJava validateCatalog remapJar -x test` 后用 `package_playtest.py` 导出。真服、真实 Shader/Mixin 加载、客户端和多人验收另行安排；构建/发布不授予 Minecraft/EULA、HTML 同步或部署权限，提交/推送/合入需用户明确授权。

职业战斗栏由 `CombatHud` 通过 Fabric HOTBAR 层绘制，首选 1.45 倍。`SkillBadges` 统一库存/热栏的升级方块和数字 PNG 冷却，秒数先升为 long；角标只绘制一次。0.4.1 的 140 个技能界面图标使用历史 `item/skill/<hero>/<id>` 平面模型与 32×32 PNG，技能手持选择器的四个视角使用所属英雄的三维普攻武器。重导入后运行 `python3 art/import_roster.py --check` 核对绑定。[美术制作说明](fullmod/art/README.md)

## 新电脑接续

Fabric 0.4.6 源码、默认规则、制作配方、候选产物和交接文档随 `main` 提供。新会话优先在独立目录克隆仓库，再从最新 `main` 建功能分支；检查 `git status -sb`、`git log -1` 和远端 SHA，不复用其他项目的通用工作区。先读[当前进度](docs/progress.zh-CN.md)、[0.4.0 交接](docs/handoff-fabric-0.4.0.zh-CN.md)和[Fabric 使用/构建指南](fullmod/README.md)，不需要旧 Paper、ProtocolLib 或 Fabled。完整源码不能用单独 JAR 替代，真实客户端与多人验收仍未完成。

## 历史 Paper 约定

以下 Maven、Paper、ProtocolLib、HeroRoster 0.2.0 和原版切栏输入说明保留历史意义，不是 Fabric 主线安装或开发要求。

当时的 Paper 跨电脑开发入口为[开发指南](docs/development.zh-CN.md)和[原版客户端交接](docs/handoff-basic-v3.zh-CN.md)。该路线面向 **Paper / Minecraft Java 原版客户端 1.21.11、Java 21**；MobCore 与 MobWardrobe 均硬依赖 **MobPlatform + 指定 ProtocolLib**，独立核心为 MobCore + MobPlatform + ProtocolLib，不要求商店、工坊或 Fabled。ProtocolLib 编译坐标固定为 `5.5.0-dev-20261124`，不是 Maven Central 稳定版；下载和 SHA-256 见[历史依赖页](docs/dependencies-1.21.11.zh-CN.md)。

本轮实现已通过 [PR #1](https://github.com/SmileSlight/minecraft-mob-arena/pull/1)合入 `main`，Java 实现基线为 `6ed90e5`，合并提交为 `3da0b63`。新电脑从 `main` 接续。[当前进度](docs/progress.zh-CN.md)列出已实现内容、验证快照与待办；四 JAR、两个包及完整安装 ZIP 在 `playtest/bundle-paper-1.21.11/`，本机构建输出在 `target/release-0.9.0-paper-1.21.11/`。[状态阶段](docs/handoff-status-v2.zh-CN.md)和[此前交接](docs/handoff-0.9.0.zh-CN.md)、旧 `playtest/bundle/` 与试玩世界保留各自历史含义。用户已授权合并与仓库发布，Paper 启动、EULA 接受、部署和 Minecraft 客户端验收仍按用户安排执行。

## 开始改动前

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

## 延续现有设计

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
