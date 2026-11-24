# 0.9.0 右键普攻、共享平台与 1.21.11 交接

核对日期：**2026-11-24**。本轮开发分支为 `codex/continue-20261124`，通过 [PR #1](https://github.com/SmileSlight/minecraft-mob-arena/pull/1)交接；合入前不要只检出 `main`。版本仍为 0.9.0，候选产物用 `paper-1.21.11` 后缀区分。本文记录源码结构、当前迁移边界、依赖及实际离线检查，不代表正式 Release、部署或真服验收。

**没有启动 Paper、接受 EULA、创建临时测试世界或连接 Minecraft 客户端；本轮 HTML、预览素材和图片冻结。** [旧状态交接](handoff-status-v2.zh-CN.md)、[此前 0.9.0 交接](handoff-0.9.0.zh-CN.md)、`playtest/bundle/`、试玩世界和旧 `target/release-0.9.0/` 都是历史 1.21.4 检查点，不能拿其结果证明本轮完成。

## 新电脑第一步

在独立目录克隆，不复用其他项目工作区。使用有私库权限的账号；已有凭据时不必重复登录。

```sh
gh auth login --hostname github.com --git-protocol https --web
gh auth setup-git
git clone https://github.com/SmileSlight/minecraft-mob-arena.git
cd minecraft-mob-arena
git switch --track origin/codex/continue-20261124
git status --short --branch
git log -3 --oneline
git rev-parse HEAD origin/codex/continue-20261124
```

已有本地分支时用 `git switch codex/continue-20261124`、`git pull --ff-only`；同步完成后两个 SHA 应一致。遇到已有未提交改动不要回退；先核对来源并按实际文件提交。下一位助手依次读 [AGENTS](../AGENTS.md)、[架构](architecture.zh-CN.md)、[依赖准备](dependencies-1.21.11.zh-CN.md)和本页，不依赖旧对话记忆。

## 目标与依赖

| 项目 | 本轮固定要求 |
| --- | --- |
| 服务端与客户端 | Paper 1.21.11、Minecraft Java 原版客户端 1.21.11；协议 774。不要求 Fabric/其他客户端 Mod。 |
| Java / Maven | JDK 21、仓库 Maven Wrapper 3.9.9；终端、IDE 与 Maven Runner 用同一 JDK。 |
| Paper API | `io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT`；依赖页记录本轮校验过的时间戳 JAR/POM，未固定或测试真实服务端构建号。 |
| ProtocolLib | 本地编译坐标 `net.dmulloy2:ProtocolLib:5.5.0-dev-20261124`；完整服务端 JAR 内版本为 `5.5.0-SNAPSHOT`。指定 SHA-256 为 `89aa87c43b771fe0e7b469a601ee06f615394ec6aab90864555e59481a88c28b`。 |
| 固定件来源 | [依赖页](dependencies-1.21.11.zh-CN.md)提供官方 Release/Actions 溯源、下载、SHA-256 与 macOS/Linux/Windows Maven 安装命令。不要用 ProtocolLib 5.4.0 或任意同名快照替换。 |

依赖需先安装进新电脑的 Maven 缓存，不能指望 Central 提供本地日期坐标。Paper SNAPSHOT 在线可能更新；保持本轮 API 固定件时加 `-nsu`。`-o` 只适合全部传递依赖和 Maven 插件已缓存的机器，不是首次准备方式。

## 架构与实际接入范围

| 层次 | 源码与职责 | 当前边界 |
| --- | --- | --- |
| 纯契约 | `mob-combat-api`：角色/HealthBackend、属性、伤害帧/结果、事件、scope/lease、技能、资源、几何、VFX 和职业晋阶契约。 | 无 Bukkit/ProtocolLib 依赖。 |
| 纯实现 | `mob-combat-engine`：可变演员、owned 生命、脏属性、伤害管线/盾、事件与 scope、统一 ticker、扫掠碰撞/虚拟弹体、通用技能与晋阶事务。 | 实现与 fixture 存在，但不等于全部 live 职业、机关、资源或技能已迁入。 |
| Paper 平台 | `mob-platform-paper` 生成 `MobPlatform-0.9.0.jar`，shade 一份 API/Engine，提供 `guard`、`ticker`、`events`、`scope`、`displays`。 | Core/工坊共享实例与类加载器；不要给它们重复 shade 纯模块。 |
| 当前玩法适配 | MobCore 的 `PaperCombatLoop`、`PaperActors`、`StatCombat`、`SkillItems`、`SkillEngine`，以及 MobWardrobe 的 rig/render。 | 保留 Bukkit 原生伤害和旧玩法适配。商店仍是独立 SQLite 事务系统，Fabled 是可选桥接。 |

`MobPlatformPlugin.require(dependent)` 取得匹配且已启用的平台。平台拥有一个重复 Bukkit timer 驱动共享 `CombatTicker`：

```text
INPUT -> STATUS -> PROJECTILE -> SKILL -> RESOURCE -> PRESENTATION -> CALLBACK -> NETWORK_FLUSH
```

Core 输入和原生伤害确认在 INPUT；状态/盾到期在 STATUS；普攻弹体/技能区域在 PROJECTILE；技能时间线在 SKILL；资源/属性在 RESOURCE；HUD、技能装饰与工坊在 PRESENTATION；确认后的命中反应在 CALLBACK；显示包最后在 NETWORK_FLUSH 合并发出。工坊的个别一次性登录/重生 Bukkit 调度仍保留。新周期或延迟任务注册到正确 phase 和 scope，禁止异步修改可变战斗状态；换职、死亡、退出、重载和依赖关闭后必须停止旧任务/lease。

### 生命与成长权威

**纯域 `OWNED_HEALTH`** 通过 `HealthBackend.commit` 自己扣 HP；**当前 Core `NATIVE_OBSERVED`** 保留 Paper 扣血，由适配层确认生命/吸收变化，再给管线提交结果，不再次修改 HP。`StatCombat` 在 INPUT 确认原生事件；取消或 lease 失效不授予反应，在 CALLBACK 再复核来源、目标与目录后执行吸血、攻击/受击反应。只有确认的生命伤害生成飘字，纯盾吸收不冒充扣血，暴击用更大粗体金字。[提交契约](../mob-combat-api/src/main/java/dev/mobarena/combat/api/damage/DamageCommit.java) · [当前适配](../mob-core/src/main/java/dev/mobarena/core/StatCombat.java)

Paper 没有通用 post-damage 事件，`lastDamageCause` 在真正 HP 写入前已经可见；适配层采用有界保守快照，不宣称完全还原任意外部插件重入/直接 HP 改写。图腾、死亡取消和歧义致死不按预计伤害宣布击杀；取消后盾退款先于来源 prepared 失效检查。来源换职只清理自己尚在执行的状态/机关，保留别人已经施加的 Buff/Debuff。[官方源码证据、读数公式与验收矩阵](combat-adapter-boundaries.zh-CN.md)

`ClassNode`、`ClassProfile`、`SkillBinding`、`MigrationPolicy`、`AdvancementTransaction` 与 `ClassState` 已提供晋阶契约和事务支架，**尚未替换现有在线名册、`CombatState`、PDC 职业经验/等级/技能点**。本轮不重置 26 个职业、140 个稳定技能 ID、商店解锁或玩家成长，不能宣称已完成全量 API 迁移。

### 只发包的装饰与仍真实存在的玩法

时装 rig、`CastVisuals`、`AimOverlay`、`StatusOrbit`、`OverheadHealth` 已使用共享 `PacketDisplayRenderer` 的 Item/Block/Text handle，不调用世界 spawn；真实 Display 的遗留清理仅处理本插件专用标记的 orphan 对象。模型和 UI 不授予命中、不改碰撞箱。

显示 ID 从 NMS `Entity.ENTITY_COUNTER` 以 CAS 预留；codec 严格限定服务器 1.21.11，读取实际 metadata accessor/serializer。发送顺序为 spawn 后完整 metadata，随后按脏字段增量更新；移动每两 tick、观察者空间索引每四 tick。AoI 上限 48 格、全局 handle 4096、每观察者 512、普通包每 tick 8192，销毁包不会被普通预算丢弃。私有范围仅本人收到，公共显示检查 `canSee`、原版隐身和职业隐蔽；工坊显式 reveal 不能越过 `canSee`。scope/TTL、离线、换世界、关闭后端都要销毁。

**仍真实存在：** `ArenaObjects` 管理的恶魂/史莱姆机关（八个相关数据包函数仍召唤 ItemDisplay）、普攻 Arrow/Snowball、临时墙和其他方块变化。Engine 的 `VirtualProjectile` 没有替换上述全部 live 逻辑。`/mobplatform` 的 `worldEntityAllocations=0` 是 renderer 的构造属性，不是全服实体普查，也不是全部 gameplay 虚拟化或零网络成本的证明。

## 玩家输入与普通攻击

| 输入 | 实现契约 |
| --- | --- |
| 第 1 格右键 | 所有近战/远程职业尝试普攻；按住按有效攻速循环，左键不提供职业普攻。 |
| 直接选第 2–5 格 | 下一服务器 tick 尝试 Q/W/E/R 并回第 1 格；不因直接选格就绕过资源、冷却、条件、资格或保护。 |
| 先在第 1 格持右键，再切技能格 | 只准备本人可见范围，不扣技能资源或启动冷却；松手后下一 tick 尝试施法。 |
| 准备中切回第 1 格 | 撤销范围与待释放请求，不施法；仍持右键时可继续普攻。 |
| Ctrl+选技能格 / 第 6 格 | 前者只尝试升阶；后者提供被动说明。 |

固定第 1–5 格底层为 PAPER，ItemModel 提供 GUI 图标与手持 3D 武器；不借原版弓/弩动画接管输入。26 套普通/强化武器各六帧，一轮出手锁存系列和 `ceil(20 / clamp(有效攻速, 0.1, 20))` tick 周期，按 `(elapsed + .5) / interval` 采样，高攻速跳帧，不为补动画额外授予攻击。烈焰人为火焰权杖/火球、熊猫为黑白拳；箭系使用原生 Arrow，其他远程造型由安全 Snowball 承载，不启用原生火球爆炸/点火。[武器契约](basic-attack-art-v3.zh-CN.md) · [动画资料](../art/weapon-animation-profiles.json)

### 原版无使用减速

`NoSlowUse` 使用 Paper 正式 `DataComponentTypes.USE_EFFECTS` / `UseEffects`：`speed_multiplier=1.0`、`can_sprint=true`、`interact_vibrations=false`；搭配 3600 秒、NONE、无消费粒子的 Consumable，仅用于开始/持续/停止使用。设置失败先移除 Consumable 并拒绝输入，绝不退回减速方案或用移动属性倍增补偿。它不消除职业/Buff 减速、饥饿、地形等其他规则。

客户端实际协议门禁拒绝旧、未知和快照协议；经 ViaVersion 转换的旧客户端不能仅因服务器新版而放行。后续稳定协议的最低版本策略不是未来版本验收证明。`RightUsePackets` 用 ProtocolLib `optionSync` 主线程监听原始 `RELEASE_USE_ITEM`，覆盖切格至重绑的松手间隙；Paper 停止使用事件是去重后备。取消的释放只停止持住并清理自己的范围，不施法。服务器菜单能清理输入，但 E 背包、聊天和客户端任意界面不是服务端全局鼠标事件，仍需真实客户端检查。[依赖与输入证据](dependencies-1.21.11.zh-CN.md)

## 安装与产物

| 候选件 | 安装位置或用途 |
| --- | --- |
| `MobPlatform-0.9.0.jar`、`MobCore-0.9.0.jar`、`MobShop-0.9.0.jar`、`MobWardrobe-0.9.0.jar` | `plugins/`；四插件同次候选构建，Core/工坊硬依赖 Platform。 |
| 指定完整 `ProtocolLib-Spigot.jar` | `plugins/`，按依赖页比对 SHA-256；不是 Paper API JAR，也不是纯模块 JAR。 |
| `target/MobArena-Gameplay-1.21.11.zip` | 主世界 `<level-name>/datapacks/`，数据 `min_format/max_format: [94, 1]`；移走旧 MobArena 玩法包。 |
| `target/MobArena-SkillIcons-1.21.11.zip` | 客户端资源包，资源 `min_format/max_format: 75`；匿名 HTTPS 下发最终 ZIP，更新 SHA-1 与 UUID。 |
| `target/release-0.9.0-paper-1.21.11/` | 新候选目录，安装 ZIP 为 `MobArena-0.9.0-paper-1.21.11.zip`，附独立件和 `SHA256SUMS.txt`。旧 release 目录与试玩 bundle 不更新。 |
| `playtest/bundle-paper-1.21.11/` | 本分支跟踪的独立四 JAR、两个包、manifest 与 SHA-256 清单；供新电脑直接获取候选件，不含 Paper、ProtocolLib、启动器、EULA 或世界。[说明](../playtest/bundle-paper-1.21.11/README.md) |

服主获授权后停服备份，再按[操作手册](operations.zh-CN.md)部署。检查 `/plugins`、`/mobplatform`、`/minecraft:datapack list enabled` 和 `/mobcore datapack`；平台初始化失败时优先读 Platform/ProtocolLib 第一条日志。独立 Core 仍须 Platform + 指定 ProtocolLib；商店与工坊/Fabled 可选。不支持热禁用或热插拔依赖。

本轮不注入核心 shader；HUD 仍走原版 ActionBar 位图字体、物品模型与分段心形/食物材质降级。原版 1.21.11 引用已另校验，旧素材 1.21.4 provenance 保留，不冒充重新取材。GUI 缩放、坐骑、多行 HP 和资源包兼容性未实测。HTML 的「导出数据包」仍是旧 1.21.4 格式，优先导出 JSON，或按[包迁移](pack-1.21.11-migration.zh-CN.md)更新元数据后另检，不能直接安装或只改 ZIP 名。

### 定向构建，不同步 HTML

先准备固定依赖；日常跳过单测，只构建需要的模块。以下命令生成候选件，不上传、不创建 Release、不部署、不启动服务器：

```sh
python3 tools/build_datapack.py
python3 tools/build_skill_pack.py
python3 tools/build_roster_guide.py
./mvnw -nsu -pl mob-core -am -Dmaven.test.skip=true package
python3 tools/build_release.py --source-ref codex/continue-20261124 --export-playtest
python3 tools/build_release.py --source-ref codex/continue-20261124 --check --export-playtest
```

仅校验包时使用两个构建器的 `--check`，不会写 ZIP 或索引；资源原版引用额外传 `--client-jar /path/to/1.21.11.jar --asset-index /path/to/assets/indexes/29.json`。本轮**不要运行** `tools/sync-editor-icons.py`、预览素材/图片同步或 `tools/roster_status_v2.py`。[跨电脑构建](development.zh-CN.md)

## 已验证与未验证

本轮明确安排的同次定向 fixture 共 **144 项通过，0 失败、0 错误、0 跳过**。Java 21 聚合重跑结束于 **2026-11-24T22:17:18+08:00**；四插件定向打包结束于 **22:19:46+08:00**。按不同层分别记录：

| 检查 | 已有证据 | 不覆盖什么 |
| --- | --- | --- |
| Engine 纯域 fixture | 35 项通过：EventStat 4、AdvancementTransaction 5、ScopeTicker 6、GeometryTimeline 7、DamagePipeline 13；Surefire 为 0 失败/错误/跳过。 | 不实例化 Paper、不确认 live 职业已迁入、不测多人 TPS。 |
| 平台 renderer / ID fixture | 24 项通过：PacketDisplayRenderer 22、EntityIds 2，0 失败/错误/跳过。覆盖生命周期、发送顺序/增量、预算和隐蔽等有界后端行为。 | 不实例化真实 1.21.11 NMS codec，不连接客户端，不证明 ProtocolLib 真服加载。 |
| Core actor / 生命周期 fixture | `PaperActorsTest` 6 项通过，覆盖规则基础值/任意键刷新、来源修正项和 class/life 边界，0 失败/错误/跳过。 | 使用代理，不是实际玩家实体或全原生 Attribute 镜像验收。 |
| Core 状态所有权 fixture | `SkillStatusOwnershipTest` 4 项通过，0 失败/错误/跳过。 | 不代替全部职业技能/光环在世界中的执行与多人状态 UI 验收。 |
| Core 原生读数 fixture | `NativeDamageObservationTest` 70 项通过，0 失败/错误/跳过；验证有界 HP/absorption 差值及异常数值。 | 只测公式，不启动 Paper，不模拟完整原生事件顺序、外部重入或保护插件组合。 |
| 客户端协议策略 | 5 项通过，0 失败/跳过；依赖页记录定向 Java 编译与协议门禁。 | 不证明 USE_EFFECTS 实时物品序列化、无减速手感或网络输入顺序。 |
| 四插件与所需依赖链打包 | Java 21 `./mvnw -nsu -B -ntp -pl mob-core -am -Dmaven.test.skip=true package` 成功，生成四个 JAR；Platform shade 一份 API/Engine，Core 39、工坊 10 个源文件在本次链中重新编译。 | 编译/打包不是开服、codec 初始化、事件集成或模型客户端验收。 |
| 1.21.11 资源包生成与 `--check` | ZIP 已生成；140 技能、2829 资源条目、2505 唯一引用、88 原版引用，官方客户端与索引校验通过。资源包 SHA-1：`1909f1ffff7ec4bdc66c39bd534eded1fd01440d`。 | 不做 Minecraft 真渲染或 GUI 缩放验收。 |
| 数据包生成与 `--check` | ZIP 已生成；26 职业、43 函数、212 条目校验通过。SHA-256：`0c64c9a60c2955a76e523870834e66fcbea9e4d050758635f6f621397ec9e39d`。 | 不运行原版命令解析器或函数、不证明世界实际加载。 |
| 候选安装清单与实际导出 | 安装 ZIP、独立附件与隔离 tracked bundle 均已生成；核对四 JAR 版本/依赖/内置资源、Platform 类隔离、两个包条目、同源手册及安装 ZIP 文档链接/CRC；`--check --export-playtest` 逐字节通过，两个目录的 `SHA256SUMS.txt` 校验全部 OK。 | 不创建正式 Release，不证明候选已部署或运行。 |

本机日志位于 `target/verification-paper-1.21.11/focused-tests.log` 与 `package-online.log`，原始测试报告在各模块 `target/surefire-reports/`；`target/` 不由 Git 跟踪。首次 `-o` 打包因 Shade 3.6.0 未缓存失败，随后联网补齐构建工具并以 `-nsu` 成功；没有刷新固定 Paper/ProtocolLib 版本。源码、fixture、可重跑命令和候选件清单随开发分支交接。

Mojang 客户端 SHA-1 为 `ba2df812c2d12e0219c489c4cd9a5e1f0760f5bd`，资源索引 29 SHA-1 为 `c2f7123ffb5aabbe7bc878c19e5ea13419374783`；资源75.0/数据94.1/协议774均来自官方版本元数据。`minecraft:font/unifont.zip` 属外部索引，不在客户端 JAR。[完整来源](pack-1.21.11-migration.zh-CN.md)

## 后续优先级

1. 新电脑先检出并同步 `codex/continue-20261124`，核对本地/远端 SHA、[候选 bundle](../playtest/bundle-paper-1.21.11/README.md)及清单。本轮四插件、两份包、144 项定向 fixture 和发行清单已完成离线交付核对；不要把旧 target 或试玩包混入新包。
2. 只有服主明确授权并接受 EULA 后，在独立空白 1.21.11 环境测依赖初始化、实际 codec、持续右键无使用减速/疾跑、快速点按、持住切格、松手、回 1 取消、旧协议拒绝、菜单与重生/换世界/重连。
3. 真实客户端核对普通/强化攻速循环、自己/旁观者武器与范围可见性、状态/护盾/暴击飘字、`canSee`/隐蔽、资源包/HUD 和 GUI 缩放；同步记录目标 Paper/ProtocolLib 构建与包校验和。
4. 先验证原生事件取消、重入和 scope 失效不重复扣血或授予反应，再分阶段迁移旧真实机关/弹体、技能和晋阶；保留地形/保护适配边界，单独验证存档迁移。不要为追求“全虚拟化”直接绕过 Bukkit 保护或偷偷启用 owned 扣血。
5. HTML/美术同步、真实多人负载与平衡是后续独立任务，不改历史 handoff 来伪造新验收，也不让本轮静态结果替代它们。
