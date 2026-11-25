# 生物职业大乱斗 · 战斗平台、核心、商店与时装工坊

**开发主线为双端 Fabric 模组，当前候选版 0.4.0 / 协议 v3。** 26 职业、140 技能、72 状态沿用通用运行时；本轮增加原生玩家骨骼与第一人称动作、全部默认生物时装、GPU Ribbon/贴花/泛光/局部折射、客户端控制锁和有界位移预测，以及真正实现共享 `CombatActor` 的实体 Data Attachment。持续区域与特殊弹体通过开始/重定向/结束节点在客户端按帧重建，不再定期广播视觉位置。服务端战斗仍为 20Hz 权威，客户端高帧率视觉和立即预测不保证零延迟或零纠偏。保留 1.45 倍战斗栏、140 立体图标、右键取消立即回 1 及 OP-only 选职/退出，正式玩家流程仍等待定义。Minecraft Java 1.21.11、Java 21，双端必须同版；源码和编译不代表真实 GPU、全技能或多人验收。[0.4.0 交接](docs/handoff-fabric-0.4.0.zh-CN.md) · [动作与时装作者指南](docs/native-player-actions.zh-CN.md) · [数据包指南](docs/datapack-fabric.zh-CN.md) · [操作](fullmod/README.md) · [产物](fullmod/dist/)

0.4.0 的完整源码、默认数据包、制作配方、JAR/MRPACK、校验清单和进度文档统一通过 `main` 交付。本次发布分支为 `codex/fabric-platform-roster-20261125`，开发基线为 `ec73e89`。新电脑从最新 `main` 进入 `fullmod/` 接续，不能只复制模组 JAR；精确发布记录与验证边界见[0.4.0 交接](docs/handoff-fabric-0.4.0.zh-CN.md)。

[发布 PR #3](https://github.com/SmileSlight/minecraft-mob-arena/pull/3) · [Fabric 0.4.0 候选下载](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/fabric-v0.4.0)。Fabric 使用独立标签，不覆盖历史插件的 `v0.4.0`；预发布不代表实机验收通过。

[Fabric 0.2.0](docs/handoff-fabric-0.2.0.zh-CN.md)保留此前骷髅的 Windows 实机与训练验收，[0.3.0](docs/handoff-fabric-0.3.0.zh-CN.md)和[0.3.1](docs/handoff-fabric-0.3.1.zh-CN.md)保留此前编译/产物快照，均不代表 0.4.0 全职业已实机重测。当前迁移的是战斗平台与全英雄，不包含 Paper 商店余额/购买记录或游戏内时装建模工坊的迁移。

原有 **Paper 1.21.11 / 原版客户端** 路线保留 **26 个可玩职业、140 项技能**。玩家用商店金币解锁职业，装备生物外观，在有掩体、地形高差与可破临时墙的地图上对战。下文记录该路线的产物与开发历史。

**Paper 历史交接**　该实现已通过 [PR #1](https://github.com/SmileSlight/minecraft-mob-arena/pull/1)合入 `main`。[架构、右键输入与安装交接](docs/handoff-basic-v3.zh-CN.md)、[状态阶段](docs/handoff-status-v2.zh-CN.md)和[此前 0.9.0 交接](docs/handoff-0.9.0.zh-CN.md)保留各自产物的验证记录。[v0.8.0](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/v0.8.0) 是此前 1.21.4 正式发行记录。

**历史试玩快照**　[双端启动文件、试玩服存档和使用说明](playtest/README.md)、`playtest/bundle/` 与旧 `target/release-0.9.0/` 对应此前 1.21.4 / 0.9.0 检查点。本轮不更新这些插件包或世界，不要将它们当作新版验收环境。新的候选安装包使用 `target/release-0.9.0-paper-1.21.11/` 和 `MobArena-0.9.0-paper-1.21.11.zip`。[固定依赖与准备](docs/dependencies-1.21.11.zh-CN.md)

本轮四个候选插件、两份包、完整安装 ZIP 与校验清单另存 [playtest/bundle-paper-1.21.11](playtest/bundle-paper-1.21.11/README.md)，随 `main` 下载，通过发行脚本的 `--export-playtest` 从同次产物导出。旧启动器不会读取新目录；主 POM 为 1.21.11 时，旧启动器的 `--build` 拒绝构建，避免把新版插件灌入旧服务器/世界。新版安装与授权验收使用独立服务端目录。

## 本轮战斗基础设施

`mob-combat-api` 定义角色、属性、伤害、技能、事件、生命周期和晋阶契约；`mob-combat-engine` 提供不依赖 Bukkit/ProtocolLib 的纯 Java 实现。`MobPlatform` 将两者统一打入一个插件，提供主线程守卫、共享 `CombatTicker`、事件总线、scope 与包渲染器；MobCore 和 MobWardrobe 依赖同一个平台实例，不再各建重复战斗时钟。[源码导读](docs/architecture.zh-CN.md)

迁移有明确边界：纯域支持 `OWNED_HEALTH`，但当前 Core 通过 `NATIVE_OBSERVED` 观察 Paper 最终扣血，不重复提交生命值；现有职业成长仍由 `CombatState` 和名册管理，新的晋阶契约与事务支架尚未替换它。时装、技能装饰、私有范围、状态环和头顶标签已接入只发包的展示后端；旧 `ArenaObjects` 的机关 `ItemDisplay`、普攻原生 Arrow/Snowball 和临时墙仍是真实实体或方块。平台渲染器的零世界实体分配不代表全服零实体，也不代表全部 API/玩法已迁移完成。[原生伤害确认、官方证据与限制](docs/combat-adapter-boundaries.zh-CN.md)

## 施法在场上是什么样

所有职业第 1 格都用右键普攻，按住后按有效攻速循环。直接切到第 2–5 格，会在下一服务器 tick 尝试释放当前技能并回到第 1 格；若先在第 1 格按住右键再切技能格，则只准备本人可见的范围，松开右键再尝试释放，切回第 1 格会取消并立即清掉提示。本人和对手手中看到的都是第 1 格武器。[武器与六帧动画设计](docs/basic-attack-art-v3.zh-CN.md)

骷髅 Q 从胸前 1.25 格高度飞出，最远飞 8 格，去程碰到岩壁、冰墙或海晶墙会提前折回，回程再撞墙会消散。R 升起一圈骨桩和一根中央骨柱。中央 0.65 格和外环会触发伤害，中间可以站人，玩家可穿过桩体。流浪者和远古守卫者造出的临时掩体能挡人、挡弹道，到期恢复地形。模型动画与真实命中分开管理，网页演练不能代替 Minecraft 客户端验收。

![骷髅折返骨镖与骨桩围猎，使用发行资源包中的模型和贴图绘制](docs/images/skeleton-cast-models.png)

## 全职业状态重做

26 个职业保持 140 个稳定技能 ID，按 v2 灵感重新设计。骷髅、僵尸、苦力怕仍负责入门；进阶职业围绕凝视、晶巢、声纹、原版生态、地形与光路、姿态和同槽变招展开。当前目录定义 72 项共享或职业状态，统一名称、规则、受术者周身特效与剩余时间，包含控制、伤害/恢复修正、持续伤害、免疫、标记、隐蔽和连招窗口。[重设计与反制](docs/status-roster-v2.zh-CN.md) · [实际数值手册](docs/roster-guide.md) · [状态与光环作者指南](docs/status-effects.zh-CN.md)

光环不依赖攻击或受击触发。固定地形、选地范围和随身移动区域可配置等强、线性或阶梯递减，离开立即解除或保留尾效。同名效果按来源管理，移出一个圈不会删掉另一个圈的效果。蜜蜂花圃展示线性回春/减速，熊猫仰卧展示三档随身虚弱。

114 项主动与变招都有三维美术绑定：保留骨镖与骨桩的专用动作，其余 112 项使用不同语义网格，例如凋零的三首肋骨、坚守者的口部声环、蜜蜂的蜂巢与倒刺、末影人的折门。整体动画包括翼展、旋动压缩、升起、碎裂和绽放，不只换色；既有网页与客户端模型沿用同源配置，本轮冻结 HTML 与预览素材，只升级游戏包格式及服务器表现后端。装饰轮廓不能替代真实范围与命中。[制作配方与轮廓表](docs/cast-art-v2.zh-CN.md) · [美术入口](art/README.md#公共施法模型)

自己的增益、减益各有一条原版 BossBar，显示实际剩余时间；`/mobcore effects [页码]` 可查看完整规则，`/mobcore effects toggle` 切换个人面板。没有装备英雄的受术者也能看状态。数字生命/资源面板保留原位置。多态变猪、可战斗幻象、濒死分裂复活、矮缝碰撞箱和实心墙内钻行尚未实现，不能把灵感原文当作已完成清单。

## 在游戏里选英雄

`/mobcore selector` 领取英雄名册。右键打开，在单人界面点英雄肖像，可以查看属性成长、被动、Q/W/E/R 和变招。普通玩家可装备已解锁英雄，OP 可试用全部英雄。OP 第 8 格晋阶徽印右键打开当前英雄的训练面板，可在里面升一级；第 9 格右键退出。所有玩家也可以用 `/mobcore leave` 卸下英雄并取回原物品。

OP 试用不等于永久解锁。在线撤 OP 或离线撤 OP 后重登，会收回未解锁英雄和 OP 道具；已购英雄、职业成长及独立模式管理员明确分配的当前英雄保留。同英雄重选保留自定义皮肤，卸职只清该英雄关联的外观。[资格与旧版迁移](docs/operations.zh-CN.md#职业资格与-op-试用)

## 第一次接手这个仓库

当前开发入口为 Fabric 0.4.0。先取最新 `main`，再读[本轮交接](docs/handoff-fabric-0.4.0.zh-CN.md)和[双端模组说明](fullmod/README.md)。上文及下文的 Paper 商店、插件安装、旧技能手册和 HTML 内容均保留历史意义，不是当前模组的安装或操作要求。

开发用源码在私有仓库。新电脑使用有访问权的 GitHub 账号，克隆并检出 `main`。以下是使用 GitHub CLI 的方式，也可以用开发指南里的 Git HTTPS 或 SSH 方式。

```sh
gh auth login
gh repo clone SmileSlight/minecraft-mob-arena minecraft-mob-arena-fabric
cd minecraft-mob-arena-fabric
git switch main
git pull --ff-only
git status -sb
git rev-parse HEAD origin/main
```

| 你要做什么 | 从这里开始 |
| --- | --- |
| 在第二台电脑开发 | [0.4.0 交接](docs/handoff-fabric-0.4.0.zh-CN.md)说明来源、产物和剩余验收；[模组说明](fullmod/README.md)包含 Java 21、双端安装、Windows/macOS/Linux 定向构建与导出命令。 |
| 让新开发者或编程助手接手 | 先读[项目约定](AGENTS.md)，再读[动作/时装配置](docs/native-player-actions.zh-CN.md)和[数据包作者指南](docs/datapack-fabric.zh-CN.md)。源码从 `fullmod/` 的 Catalog、Server、Combat、PlayerActions 与 NativeCombatActor 追踪。 |
| 安装服务器并教玩家上手 | 使用[双端操作说明](fullmod/README.md)：Minecraft 1.21.11、Java 21、同版 Fabric 模组和 API。正式玩家选职/退出仍未开放，Paper 商店货币与购买档尚未迁移。 |
| 浏览技能或设计新职业 | 当前生效默认记录在[Fabric 职业目录](fullmod/src/main/resources/data/mobarena/mobarena/professions/)，字段与单位见[数据包指南](docs/datapack-fabric.zh-CN.md)。HTML 冻结，不作为 0.4.0 游戏效果或实际配置的验收依据。 |
| 维护历史 Paper 或浏览旧编辑器 | [旧开发指南](docs/development.zh-CN.md)、[旧服操作](docs/operations.zh-CN.md)、[历史职业手册](docs/roster-guide.md)和[离线编辑器](mob-core/src/main/resources/editor.html)只作历史运行/迁移参考。 |

开发进度通过 Git 分支和提交同步。如果还要把正在运营的服一起迁走，商店数据库、玩家存档和世界需要单独备份。[跨机恢复步骤](docs/operations.zh-CN.md#六升级备份与跨电脑恢复)

## 选择职业

| 职业 | 上手时可以试的一招 |
| --- | --- |
| 骷髅、僵尸、苦力怕 | 三个起始职业免费。骷髅用环桩标记敌人，配合折返骨镖减速。僵尸拆掉临时敌墙后给队友加盾。苦力怕满怒结壳，再用十字爆区的外缘把敌人卷回来。 |
| 末影龙、凋零、远古守卫者、坚守者 | 末影龙在晶巢栖落恢复。凋零用骨甲抵挡箭矢并可提前换盾。远古守卫者靠掩体组织激光交战。坚守者追听脚步，对手可以借羊毛安静通过。 |
| 末影人、猪灵 | 末影人等对手回头直视再瞬移背袭。猪灵用战斗钱袋开易物窗口，在强化弩箭、抗火与珍珠脱身之间选一件。 |
| 恶魂、史莱姆 | 恶魂用假弹诱导挥手，再瞄墙脚发真弹。史莱姆用墙面折射胶弹，也能铺一张双方都踩得动的弹床。 |
| 流浪者、凋零骷髅、溺尸、僵尸猪灵、蜘蛛、洞穴蜘蛛、蠹虫、蜜蜂、岩浆怪、烈焰人、守卫者、猪灵蛮兵、幻翼、铁傀儡、熊猫 | 可以从地图选职业。在水岸试溺尸，在窄门守铁傀儡，或让蜘蛛利用可攀表面制造高低差。 |

进阶职业在示例大厅购买。OP 可以调整价格和上架方式。当前玩法以[26 职业总手册](docs/roster-guide.md)和[状态重设计](docs/status-roster-v2.zh-CN.md)为准。原四份职业专题保留历史设计，不再作为当前技能数值来源；[设计背景](docs/skill-design-brief.zh-CN.md)可用于继续构思。

## 安装

| 放入服务端 `plugins/` 的文件 | 用途 |
| --- | --- |
| `MobPlatform-0.9.0.jar` | 共享时钟、纯 Java API/Engine、生命周期、事件总线与只发包展示。MobCore、MobWardrobe 的硬依赖。 |
| `MobCore-0.9.0.jar` | 属性、技能触发与效果、职业成长、配置校验与编辑器。 |
| `MobShop-0.9.0.jar` | 商店、余额、道具发放、职业和外观解锁。可以单独运行。 |
| `MobWardrobe-0.9.0.jar` | 游戏内方块建模、动画、预览和职业外观。 |
| 完整 `ProtocolLib-Spigot.jar` **指定开发构建** | 固定编译坐标 `5.5.0-dev-20261124`，JAR 内版本 `5.5.0-SNAPSHOT`。平台包展示与核心原始松开包监听需要它；不能换成 5.4.0 或任意同名快照。[下载、SHA-256 与跨机缓存](docs/dependencies-1.21.11.zh-CN.md) |

将四个 MobArena 插件和指定 ProtocolLib 放进 `plugins/`，并将 **`MobArena-Gameplay-1.21.11.zip` 原样放进主世界的 `<level-name>/datapacks/`**（默认 `world/datapacks/`）。先停服备份；已安装旧版玩法包时移走旧 ZIP，不同时启用两份。由服主接受 EULA 后才启动服务器；本轮开发未启动测试服。

| 安装后的检查 | 在哪里操作 |
| --- | --- |
| 确认平台初始化 | OP 执行 `/mobplatform`，查看共享 tick 和展示统计；它不统计所有真实玩法实体。若 Core/工坊未启用，先看 Platform 的第一条初始化错误。 |
| 确认玩法包已启用 | OP 执行 `/minecraft:datapack list enabled`。若包只出现在 available 列表，执行 `/minecraft:datapack enable "file/MobArena-Gameplay-1.21.11.zip"`。 |
| 检查职业引用的函数和方块标签 | 执行 `/mobcore datapack`。更新世界包后用 `/minecraft:reload`，单独修改本地职业 JSON 时用 `/mobcore reload`。 |
| 看见像素图标、倒计时数字与新生命显示 | 向客户端分发第二份 ZIP `MobArena-SkillIcons-1.21.11.zip`。下载设置见下文。 |

玩法包采用 1.21.11 数据格式 **94.1**（`min_format/max_format: [94, 1]`），客户端资源包采用 **75**，不沿用旧 `pack_format`。本轮不覆盖核心着色器，不宣称通过自定义 shader 隐藏原版 HUD。平台命令为 `/mobplatform`，权限 `mobplatform.admin`；商店和工坊入口为 `/mobshop help`、`/wardrobe help`。[包格式与原版资源核对](docs/pack-1.21.11-migration.zh-CN.md) · [玩法数据包扩展](docs/datapack.md)

### 从旧服升级

停服备份插件目录、世界数据包与玩家存档，再按 1.21.11 要求更新 Paper、四个 JAR、指定 ProtocolLib、两个包和最终资源包 SHA-1；不要把旧 ZIP 改名当新版。历史 0.7.0 迁移会把仍使用旧版默认经验曲线的内置职业迁至 18 级分段表，保留职业 ID、购买记录和已投入的技能点。自定义职业可以继续使用线性经验公式。

职业与技能 ID 继续关联既有解锁和成长。升级会向默认大厅补入新版职业的空缺商品，同 ID 商品使用原有价格。是否对玩家出售，仍由职业的隐藏状态、商店发布状态和货架配置决定。

状态重做有独立迁移标记 `roster-0.9.0-status-v2.applied`。仍匹配旧默认且引用的共享 Buff 未自定义的职业才会自动更新，保留名称、皮肤和隐藏状态；改过的套装留在原配置。首次改写前保存 `professions.before-0.9.0-status-v2.json`，完整新示例放在 `examples/professions-0.9.0-status-v2.json`。不要删除迁移标记来强制覆盖。隐身与潜行使用本轮配套 MobWardrobe/Platform/ProtocolLib；四个插件应停服一起更新，不支持热禁用/热插拔。

本轮普攻另用 `roster-0.9.0-basic-v3.applied` 标记：整份 weapon 对象除名称外仍匹配旧默认时才更新，保留管理员改名；任何其他武器规则自改都会保留整份自定义武器，不逐字段覆盖。凋零、远古守卫者、恶魂的射程也只有在旧武器和旧射程均匹配默认时才分别改为 8、7.67、8 格。技能、解锁与成长不重置，删掉的英雄不会重建。首次改写前备份到 `professions.before-0.9.0-basic-v3.json`，新示例位于 `examples/professions-0.9.0-basic-v3.json`。[升级说明](docs/operations.zh-CN.md#六升级备份与跨电脑恢复)

## 战斗界面与移动

生存和冒险模式下，接受资源包后，自己的生命和职业资源显示在快捷栏两侧原来的红心、饥饿条位置，可直接读取当前值和上限。附近目标头顶显示生命/上限，并分开显示原版吸收与定时、衰减、次数型职业护盾；确认造成生命伤害后才显示飘字，暴击为更大的粗体金字，纯盾吸收不冒充扣血。资源显示独立于真实饱食度。原版经验条位置显示当前职业等级及本级升级进度。26 个职业的一级生命为 280–434，18 级裸生命为 565.6–898.1。GUI 缩放、创造/坐骑 HUD 和真实客户端画面仍待新版验收。

右键按住机制使用原版 `use_effects`、3600 秒 NONE 动作的持续使用组件、ProtocolLib 原始释放包和 Paper 事件。1.21.11 设置 `speed_multiplier=1.0`、`can_sprint=true`、`interact_vibrations=false`，去除使用物品自身的减速并允许疾跑，不通过移动属性倍增补偿；职业与 Buff 减速、饥饿等规则仍然生效。组件设置失败、未知/旧/快照客户端协议会拒绝职业右键输入，不降级为会减速的 Consumable。服务器包监听不是客户端全局鼠标监听，服务端菜单能清理输入，但不宣称能全局捕获 E 背包、聊天等界面。[依赖与原版输入边界](docs/dependencies-1.21.11.zh-CN.md)

普攻用职业面板的 `attack_range` 计算距离，单位为格。近战按准星射线检查目标碰撞箱与阻挡；远程从出手位置沿准星直射，在射程末端消失，遇墙提前停止。八个远程为流浪者 10.67、骷髅 9.33、猪灵/凋零/恶魂 8、远古守卫者 7.67、守卫者 7.33、烈焰人 6.67；近战从蠹虫的 2.1 格到铁傀儡和末影龙的 3.8 格。武器说明和 `/mobcore stats` 可查当前值。

## 固定职业栏与施法

| 物品栏位置 | 玩家操作 |
| --- | --- |
| **1 · 普攻武器** | 所有职业右键普攻；按住按攻速循环，左键不再提供职业普攻。26 套 3D 武器有普通/强化各六帧动画。骷髅、流浪者、猪灵发箭，烈焰人和恶魂发火球，凋零发头颅，两种守卫者发海晶脉冲；其余近战。 |
| **2–5 · Q / W / E / R** | 直接切格在下一服务器 tick 尝试施法并回 1；先在第 1 格按住右键再切格则显示私有范围，松开释放。切回 1 立即取消范围与待释放请求，不施法。增益/范围/指向分类都使用这两种输入方式。 |
| **6 · 被动** | 按 E 打开背包并悬停，查看被动触发方式、效果和当前阶数。 |
| **7–9** | 普通玩家自由使用。已装备职业的 OP 第 8 格打开训练与选择面板，第 9 格退出英雄。 |

装备职业后插件会暂存原先 1–6 格的物品，卸下职业或正常停服时归还。死亡时暂存物品也遵循 `keepInventory` 规则。玩家可用 `/mobcore hotbar` 检查并恢复固定栏布局。

每轮动画按 `ceil(20 / clamp(有效攻速, 0.1, 20))` tick 播放，出手时锁存普通或强化系列；20 TPS 下高攻速会跳过中间帧，不额外产生伤害。烈焰人为火焰权杖，熊猫为黑白拳，不再使用弓形或竹棍。非箭弹体用带 3D 外观的安全投掷物，不触发原生火球爆炸或点火。需要开箱、放物品或普通方块交互时切到自由格，避免职业右键操作冲突。

固定第 1–5 格的底层物品统一为 PAPER，以避免弓、弩等原版使用动作覆盖职业输入；原版 ItemModel 选择器仍提供 3D 武器与动画，不是把武器画成纸片。刷新时转换旧武器/技能卡，暂存的玩家原物品不改写。

技能冷却时，图案切为剩余整秒的数字材质，物品数量始终为 1。就绪图标和倒计时右上都有三枚方块。主动技能首阶免费解锁，显示三个黑格；按住疾跑键（默认左 Ctrl）切到要升级的技能格，本次切格只尝试加点。随后每次投入一点，依次变成一、二、三个金格。变招继承同槽的基础技能等级，各自计算冷却。

![折返骨镖的三次升阶、三秒倒计时与就绪状态](docs/images/skill-states.png)

[查看离线编辑器的六格战斗栏演练](docs/images/hotbar.png)

## 物品栏技能图标

26 个职业共有 140 枚独立的 32 × 32 像素图标，覆盖 26 个被动、104 个基础主动和 10 个变招。每张技能卡展示当前招式、数值和施法方式。末影龙切换形态或凋零开启合唱时，相应槽位会显示当前可用招式。打开离线编辑器后点「技能图标总览」可逐个浏览。

![26 个职业的技能图标总览](docs/images/skill-icons.png)

### 让加入服务器的玩家显示图标

1. 使用本轮候选附件 `MobArena-SkillIcons-1.21.11.zip`（完整安装包也附有同一份 ZIP）。将**原样的 ZIP** 放在客户端可以直接访问的 HTTPS 文件地址。项目的 GitHub 仓库为私有，游戏客户端需要能匿名下载该文件。
2. 将以下设置写入 Paper 的 `server.properties`，第一行换成自己的实际下载地址，第三行填入实际分发 ZIP 的 SHA-1。若已有服务器资源包，合并本包的 `assets/`，保留物品模型、字体及 HUD 贴图，并保留其他资源，设置下方 UUID，按合并后的 ZIP 重算 SHA-1。如果服务器其他插件也依赖原包 UUID，可用客户端本地启用方式或由服主通过单独资源包下发相同 UUID。

   ```properties
   resource-pack=https://static.example.org/minecraft/MobArena-SkillIcons-1.21.11.zip
   resource-pack-id=07299f6b-110b-4c50-8f66-46bfa01c04ac
   resource-pack-sha1=<实际分发的ZIP的40位SHA-1>
   ```

3. 重启后玩家进服接受资源包并装备职业。装备职业后直接使用固定六栏。`/mobcore icons` 打开当前职业的物品栏图鉴，可悬停查看被动、主动和变招说明。
4. 手动体验时，也可以把 ZIP 放入**客户端**的 `resourcepacks/`，在「选项 → 资源包」启用后执行 `/mobcore icons local`。恢复自动识别使用 `/mobcore icons auto`。使用原版外观时，技能卡仍能照常施法。原有施法杖继续支持 F 切槽、右键施法。

## 战斗与离线职业编辑器

![骷髅骨桩模型升起过程的资源包同源网页截图，非 Minecraft 客户端截图](docs/images/editor-game-preview.jpg)

[史莱姆的胶弹折射](docs/images/slime-bank-shot.png) · [末影龙的路径关键帧](docs/images/mobcore-path-editor.png) · [远古守卫者的海晶墙预览](docs/images/mobcore-terrain.png)

战场预览保留此前 1.21.4 资源取材与同源时装、六帧普通/强化武器、弹体、施法和机关模型；**本轮冻结 HTML、预览素材与图片，没有将 1.21.11 包后端或无减速输入同步进网页**。素材与 WebGL 渲染器内嵌在单个 `editor.html` 中，不需要 CDN、Minecraft 客户端或本地服务。未启用 WebGL、外部模型未载入或缺材质时会提示降级；原生 Arrow 的网页网格只作示意。游戏包的原版引用另按 1.21.11 核对，不改写原素材来源记录。

画面展示的是插件旁观者视角的展示实体造型，不是 Mojang 原版生物实体模型、穿戴者本地 F5 或 Minecraft 截图。光照、粒子运动与特殊裁切、移动路线、命中数字和 Buff/护盾状态仍由浏览器模拟；真实碰撞、区域保护、安全传送、伤害结算、数据包/Fabled 动作、声音与多人性能需进服确认。网页只读取用户授权的配置，不会凭模型 ID 自动访问服务器工坊 YAML 或第三方素材。[预览操作与限制](docs/operations.zh-CN.md#查看资源包同源的战场预览) · [素材来源与同步流程](art/README.md#离线战场预览与同步)

编辑器可编辑状态的类型、机制、强度、属性、特效和显示优先级；沙盘可给本人或靶标施加状态并读倒计时，也可移动靶标进出固定/跟随光环，观察强度衰减与尾效。受术者身体特效及技能实体动画用同源配置演示，状态门禁与机关碰撞是独立浏览器模拟，不表示原版函数已执行或真实伤害已获服务器许可。

1. 用 Chrome 或 Edge 打开安装包中的 `editor.html`，可离线浏览完整示例。从源码阅览时打开 `mob-core/src/main/resources/editor.html`。插件启动后也会将随该版本交付的编辑器放在 `plugins/MobCore/`。
2. 点击「打开目录」，选择本地服务端目录或 `plugins/MobCore`，也可以直接打开 `professions.json`。远端主机可以先下载配置，在本地编辑后再传回。浏览器不支持直接写盘时使用「导出 JSON」。
3. 在「技能图鉴」切换职业和技能，选择阶数播放预览；也可切到普通攻击或模型外观，查看站立、移动演示、潜行、普通/强化攻击循环及弹体，并选择敌方模型。六格演练栏直接选技能会尝试释放；在画面按住右键后再选技能只准备范围，松开后释放，切回 1 取消。拖动旋转、滚轮缩放，点击「放大预览」扩展画面。在「技能」修改触发条件、范围和效果顺序，在「素材」调整粒子与内联皮肤。浏览器的键鼠事件不证明 Minecraft 的持续使用/释放事件顺序已验收；史莱姆折射与恶魂火球反弹仍使用固定演练场景。
4. 「导出数据包」仍是历史 1.21.4 导出格式，不能直接装进本轮 1.21.11 世界。优先导出职业 JSON，交给当前构建器；要沿用网页 ZIP，先按[包格式迁移](docs/pack-1.21.11-migration.zh-CN.md)迁移元数据并检查函数/原版资源后，再在新版基础玩法包之后启用。自定义函数与方块标签仍由管理员维护。
5. 保存本地职业 JSON 后由 OP 执行 `/mobcore reload`。通过校验才替换生效目录；无效的字段、引用或路径会返回错误位置。隐藏职业会从公开货架移除，持有者可继续使用；删除职业会停用该职业的装备和技能。购买记录与进度随稳定 ID 保存，恢复相同 ID 可继续使用。
6. 玩家从商店装备职业后，使用 `/mobcore skills` 看被动与主动技能，`/mobcore cast 1` 直接施放。也可用 `/mobcore focus` 领取施法杖，主手持杖时按 F 切换槽位，潜行加 F 反向切换，右键施放。
7. 击杀获得职业经验；达到解锁等级即获得技能首阶。通过 `/mobcore status` 查看经验、资源和技能点，`/mobcore upgrade <技能ID>` 消耗点数升阶。管理员可用 `/mobcore xp Alex 60` 发放经验，`/mobcore visual ender_ring` 查看自己的游戏内特效。

MobCore 可不安装 MobShop、MobWardrobe 或 Fabled，但仍须安装 **MobPlatform 与指定 ProtocolLib `5.5.0-dev-20261124`**；管理员使用 `/mobcore assign Alex ender_dragon` 分配职业。接入 MobShop 后，职业选择统一从已购职业进入。新增职业配置通过服务器校验后，OP 可以在商店以职业商品上架；附加皮肤也可作为职业皮肤售卖。

Fabled 是可选的服务端施法引擎。配置效果 `type=fabled`，`target=self`，`key` 填 Fabled 中的技能名称，将调用玩家的 Fabled 施法接口。玩家需要已学该技能且满足 Fabled 自身的资源、冷却和目标要求；若资源和冷却由 Fabled 统一管理，可把外层技能的 cost、cooldown 配为 0。内置 26 个职业通过 MobCore 和配套 Mojang 数据包运行。与外部版本的联机兼容性需按所装构建验证。[Fabled 项目](https://github.com/magemonkeystudio/fabled)

- [编辑器](mob-core/src/main/resources/editor.html) · [默认配置](mob-core/src/main/resources/professions.json)
- [配置字段、单位与属性键](mob-core/CONTRACT.md) · [触发、范围与效果规则](mob-core/SKILL-RULES.md)

## 第一次进服

1. 玩家输入 `/mobshop mine`，在骷髅、僵尸、苦力怕中任选一个免费装备。以僵尸为例，同场的其他玩家能看到僵尸模型。本人可在 `/mobshop skins zombie` 中点望远镜预览，自己的第一人称与 F5 保留原版人物视角。
2. OP 在控制台运行 `mobshop credit Alex 200`，其中 `Alex` 换成在线玩家的名字。
3. 玩家输入 `/mobshop open lobby` 打开示例商店，选末影龙，查看预览后重新打开商品确认支付。其余进阶职业同样可在大厅购买。
4. 购买完成后输入 `/mobshop equip ender_dragon`，或者在「我的职业」中点击末影龙。使用 `/mobshop balance` 查看交易后的余额。

若玩法使用同队技能，OP 可以用原版记分板给玩家分队，例如 `/team add reef`、`/team join reef Alex`、`/team join reef Steve`。同队识别依据施法者看到的记分板。自由混战中没有队伍的玩家互为敌方。

## 管理员开一家自己的店

以 `arena` 为新商店 ID。商品命令读取主手物品，执行前先拿好相应的图标或道具。

| 操作 | 游戏内命令 |
| --- | --- |
| 新建商店 | `/mobshop create arena 竞技场商店` |
| 手持龙首，把永久末影龙职业上架为 200 金币 | `/mobshop stock arena dragon profession 200 ender_dragon 末影龙职业` |
| 手持准备发放的整组物品，将其上架 | `/mobshop stock arena supply item 20 补给包` |
| 打开图形编辑器，改图标、调价或下架 | `/mobshop edit arena` |
| 对玩家开放商店 | `/mobshop publish arena` |
| 看向六格以内的大厅方块，将其设为右键入口 | `/mobshop bind arena` |

普通物品按上架时主手的数量与数据发放。背包满时，物品进入待领取队列，玩家腾出空格后可用 `/mobshop claim` 领取。职业或外观是永久解锁，重复购买会检查已有所有权。

## 自制一对能振动的龙翼

1. 在空地搭好模型，让正面朝世界 **+Z**。在模型的脚底位置用 `/wardrobe mark origin here` 标记原点。身体和双翼要共用这个原点。
2. 分别看向身体选区的两个对角方块，执行 `/wardrobe mark 1` 和 `/wardrobe mark 2`。再执行 `/wardrobe save crystal_dragon body 0.125` 保存身体。原建筑会保留，建模区的 8 格会缩放为对战时的 1 格。
3. 同样标记左翼的两个对角，再看向左翼与身体的连接处，运行 `/wardrobe mark pivot`。执行 `/wardrobe save crystal_dragon left_wing 0.125`。右翼使用部件名 `right_wing`，重新标记右翼选区与转轴。
4. 执行下面两条指令，让双翼围绕各自转轴反向振动。最后一项周期以服务器 tick 计。

   ```text
   /wardrobe animate crystal_dragon left_wing z 25 32
   /wardrobe animate crystal_dragon right_wing z -25 32
   ```

5. 输入 `/wardrobe preview crystal_dragon`，模型会在自己前方展示 10 秒。满意后用 `/wardrobe addskin ender_dragon crystal_dragon` 添加可选皮肤。若希望所有末影龙玩家默认穿着它，使用 `/wardrobe bind ender_dragon crystal_dragon`。
6. 要单独出售可选皮肤，手持展示图标，执行 `/mobshop stock arena crystal skin 80 ender_dragon crystal_dragon 紫晶龙外观`。玩家先拥有末影龙职业，再购买皮肤，通过 `/mobshop skins ender_dragon` 切换。

每个模型最多 96 个非空气方块。每次框选一个部件，每边上限 32 格，选区体积最多 4096 格。本轮工坊的 BlockDisplay/ItemDisplay 外观只通过平台发给观察者，不生成服务器世界实体；PvP 继续使用玩家原有的命中盒。

## 文件导入与插件对接

| 服务端文件 | 内容 |
| --- | --- |
| `plugins/MobWardrobe/models/<模型ID>.yml` | 一个模型一份文件，保存部件、转轴、动作和方块。可复制示例修改，也可从其他服务器拷入。 |
| `plugins/MobWardrobe/config.yml` | 每个职业对应一个模型列表，第一项为默认外观。修改后运行 `/wardrobe reload`。 |
| `plugins/MobWardrobe/equipped.yml` | 玩家当前使用的职业外观。 |
| `plugins/MobShop/config.yml` | 职业名称、图标、描述和初始解锁列表。修改后运行 `/mobshop reload`。 |
| `plugins/MobShop/shop.db` | 商店、商品、方块入口、玩家余额、解锁记录和待领物品。停服备份时请连同玩家存档一起保存。 |

职业 ID 连接两个插件。两边统一使用如 `ender_dragon` 的小写 ID，展示名称可以独立修改。时装导入使用本插件 YAML 格式。方块状态可以随模型保存；箱内物品、告示牌文字等方块实体数据不包含在模型中。

战斗插件在主线程使用 `MobShopPlugin#getPermittedEquippedProfession(Player)` 恢复职业，并监听 `dev.mobarena.shop.ProfessionEquipEvent` 响应职业切换。该恢复接口重新检查购买或 OP 资格；`getEquippedProfession(UUID)` 仅返回保存值，不能当作当前使用权限。MobCore 已接入资格检查和装备事件。战斗进度和资源余额随玩家存档保存，商店货币由 MobShop 单独管理。

## 从源码构建

安装 JDK 21 和 Python 3.9+，先按[依赖准备](docs/dependencies-1.21.11.zh-CN.md)校验并安装指定 ProtocolLib 与 Paper API，再在仓库根目录依次运行。Windows 使用 `mvnw.cmd`。本轮 HTML/图片冻结，**不运行 `sync-editor-icons.py` 或预览素材同步**。

```sh
python3 tools/build_datapack.py
python3 tools/build_skill_pack.py
python3 tools/build_roster_guide.py
./mvnw -nsu -pl mob-core -am -Dmaven.test.skip=true package
python3 tools/build_release.py --source-ref main --export-playtest
python3 tools/build_release.py --source-ref main --export-playtest --check
```

四个 JAR 位于各插件模块 `target/`，API/Engine 已含在 `MobPlatform`，不另装 `plugins/`；两包位于根 `target/MobArena-Gameplay-1.21.11.zip` 和 `target/MobArena-SkillIcons-1.21.11.zip`。候选发行目录为 `target/release-0.9.0-paper-1.21.11/`，安装 ZIP 为 `MobArena-0.9.0-paper-1.21.11.zip`；`--export-playtest` 将四插件、两包、完整安装 ZIP 和校验清单同步至随库候选目录。`--check` 在内存核对构建来源，搭配 `--export-playtest` 逐字节检查已归档的七个产物。源码链接默认使用 `main`，也可指定分支或完整 SHA。这些命令不上传、不创建 Release、不接受 EULA、不启动服务器。[定向构建与交接](docs/development.zh-CN.md)
