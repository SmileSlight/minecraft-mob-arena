# 当前开发进度与跨电脑接续

更新日期 **2026-11-25**。当前主线为 **Fabric 0.4.2 开发候选 / 协议 v3**，游戏版本 Minecraft Java 1.21.11，Java 21。26 个职业、140 个技能和 72 个状态已接入通用战斗系统。原生动作、26 套默认外观、GPU 技能效果和位移预测沿用 0.4.0。[动作/时装配置](native-player-actions.zh-CN.md) · [数据包指南](datapack-fabric.zh-CN.md) · [双端操作](../fullmod/README.md)

Fabric 发布通过 [PR #3](https://github.com/SmileSlight/minecraft-mob-arena/pull/3)交付到 `main`，实现与产物提交为 [`8f3b5a1953999938890ffbf1e4767b49447ed4d6`](https://github.com/SmileSlight/minecraft-mob-arena/commit/8f3b5a1953999938890ffbf1e4767b49447ed4d6)，不是后续合并提交；真实合入记录与 merge SHA 以 PR 为准。候选下载采用独立标签 [fabric-v0.4.0](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/fabric-v0.4.0)，不覆盖历史插件版本。

历史 Paper 战斗平台及右键输入实现的源码基线为 `6ed90e5c0ab3a96e2b2c36b835884c0a11bd1d47`。该实现于北京时间 **2026-11-24 23:14:27** 经 PR #1 合入 `main`，合并提交为 `3da0b63d1e5ff167fef878d79a0fec9b80c0ee0a`。此记录不是 Fabric 0.3.0 的提交记录。[已合并 PR #1](https://github.com/SmileSlight/minecraft-mob-arena/pull/1)

## 新电脑直接接续

新电脑从 `main` 拉取后进入 `fullmod/`，用 `./gradlew compileJava compileClientJava validateCatalog remapJar -x test` 构建（Windows 用 `gradlew.bat`）。用 `python3 package_playtest.py build/libs/mobarena-0.4.2.jar` 导出双端 JAR、启动器导入包和 SHA-256 清单。

使用有私库访问权限的 GitHub 账号，在独立目录克隆。已有克隆时先确认工作区，再切 `main` 并执行 `git pull --ff-only`。两台电脑继续同一项功能时，从最新 `main` 创建功能分支，在离开电脑前提交并推送。

```sh
git clone --branch main https://github.com/SmileSlight/minecraft-mob-arena.git minecraft-mob-arena-fabric-20261125
cd minecraft-mob-arena-fabric-20261125
git status --short --branch
git rev-parse HEAD origin/main
```

当前交付包含完整源码与 0.4.2 安装文件，可选练习世界来自历史检查点。[本版 JAR 和 MRPACK](../fullmod/dist/) · [构建与安装](../fullmod/README.md) · [0.4.0 战斗平台交接](handoff-fabric-0.4.0.zh-CN.md)

## Fabric 0.4.2 俯视视角与战斗特效

选职后按 V 开关跟随英雄的斜俯视角，鼠标瞄准，WASD 按屏幕方向移动。普攻为本人显示低饱和灰蓝虚线，俯视时技能预览沿地形绘制。26 个英雄使用各自的默认特效色，数据包可覆盖技能颜色。普通攻击通过武器动作、弹体和命中位置的小范围反馈呈现。

26 个大招中，23 个带区域或轨迹，3 个为即时施法。区域模型按形状、尺寸及生效时间显示。骷髅重新使用外圈骨桩和独立中央骨柱，中间保留可站立的空隙。美术调整参考了 Riot 对普通攻击、大招和控制技能视觉强度的区分。[Riot 的战斗可读性说明](https://www.leagueoflegends.com/en-us/news/dev/clarity-in-league/)

Windows 图形客户端与独立练习服逐个选取 26 位英雄，均收到服务端确认的普攻与大招。逐项核对全部 114 个主动及变招的模型引用。另用骷髅验证 V 键来回切换、鼠标移动、按住预览与松键定点施放，用守卫者验证路径大招。凋零、坚守者、恶魂和末影人的贴脸大招另做了第一人称复测。多人团战性能与全部技能组合仍待实机验证。[骨桩俯视实机图](assets/fabric-0.4.2-moba-palisade.jpg) · [鼠标地面预览实机图](assets/fabric-0.4.2-moba-preview.jpg)

## Fabric 0.4.1 技能图标

快捷栏、背包、选角和训练界面恢复 0.3.0 的二维技能图，包含 114 个主动技能及变招、26 个被动。原来的 32×32 PNG、图标模型与手持武器各自的显示分支按历史产物核对。冷却、锁定、升级角标继续叠在图标上。验证覆盖资源引用、目录诊断、发行包及嵌入的模组。图标在游戏里的最终布局和 0.4.0 战斗呈现仍待实机验收。[图标示例](../fullmod/art/previews/icons-2d.png)

## Fabric 0.4.0 进展

原生六骨骼/整身/双手动作、114 主动/变招绑定、24 武器动作 family、26 原版默认时装和旧三段/新六骨骼 ItemModel 兼容已实现。GPU 使用五条原生管线与五个 GLSL 源做 Ribbon、地形贴花、淡出、独立 bloom 和 scene-copy 局部折射；相机晃动、短视觉顿帧与大招 FOV 不改变准星或暂停战斗。持续区域和七类特殊物件不再每两 tick 发送视觉位置。

控制同时在客户端输入与服务端包/行为层执行，支持即时安全位移本地预测、权威轨迹、范围/碰撞校验、序号覆盖和有限视觉纠偏；固定强控压过恐惧/抓举 steering，保留外部击退与击飞。真正共享 `CombatActor` 挂到 runtime attachment，原生健康观察端不重复扣 HP；每次 native hurt 调用独立归属帧，输入捕获 world/generation/scope 防跨生命周期续跑。收尾修复训练按钮零序号、缺失的潜行被动、晚 tracking 弹道重播，以及原版受击计时/差额基准污染。

最终双端定向编译、目录诊断和发行映射成功，26 职业、140 技能、72 状态及引用闭合；0.4.0 JAR 与 MRPACK 已导出，八件历史/当前产物 SHA-256 清单通过。250 个 Java 21 类、4,417 个源资源、28 个 Mixin、归档 CRC 与内嵌 JAR 一致性审计通过。完整审计和精确校验值集中记录于[0.4.0 交接](handoff-fabric-0.4.0.zh-CN.md)。本次仓库发布包含完整源码、各阶段产物和进度，不包含 HTML 同步、游戏/EULA、部署或实机验收。

## 历史 Fabric 0.3.1 进展

已完成默认 1.45 倍战斗快捷栏、最大 28 px 选角/训练图标、140 个原生三维技能图标、右上升级方块、纹理数字冷却，以及 OP-only 的命令/网络入口。最终双端定向编译、配置诊断和发布映射成功；140 图标几何、2085 模型/1090 选择器引用、JAR/MRPACK 字节一致性、CRC 与六件 SHA-256 清单检查通过。极长冷却溢出和短卡标签越界两处边界修复已纳入，最终结果及校验值见 [0.3.1 交接](handoff-fabric-0.3.1.zh-CN.md)。该阶段当时未发布，产物现随 0.4.0 归档交付；没有运行单测或启动游戏，HTML 继续冻结。

## 历史 Fabric 0.3.0 验证

双端定向编译、发布映射和配置诊断通过：26 职业、140 技能、72 状态；20 个唯一引用函数与 7 个方块标签闭合。模型、图标、音效 ID 静态映射、JAR/MRPACK 一致性、CRC、SHA-256 和文档链接检查通过。产物为 `fullmod/dist/mobarena-0.3.0.jar` 与 `MobArena-Fabric-0.3.0.mrpack`，精确校验值在[交接验证表](handoff-fabric-0.3.0.zh-CN.md#验证边界)。

没有运行单测、Minecraft 客户端/服务端或设置 EULA。当前下一步是授权后的双端实机验收：全英雄技能/连招、零级按钮、多玩家私有范围、原生伤害/上限 Mixin、音效/模型、重连/重载与临时地形恢复，以及多人性能。HTML 继续冻结。

## 历史 Paper 实现范围

| 部分 | 当前实现 |
| --- | --- |
| 可复用战斗基础 | `mob-combat-api` 定义演员、属性、伤害、技能、事件、生命周期和晋阶契约；`mob-combat-engine` 提供纯 Java 规则、统一 ticker、扫掠弹体及晋阶事务；`mob-platform-paper` 打包为 MobPlatform。 |
| 玩法核心 | 26 个职业、140 个稳定技能 ID、72 项 Buff 模板，含职业成长、技能升阶、条件触发、同槽变招、Buff/Debuff、独立光环与数字生命面板。实际技能以职业 JSON 和生成手册为准。 |
| 输入与普攻 | 第 1 格右键普攻，普通/强化 3D 武器各六帧并随攻速循环；直接选技能格释放，持住右键切格预览、松手释放、回 1 取消，Ctrl+选格升级。原版 `USE_EFFECTS` 组件设置使用移动倍率 1.0。 |
| 生命周期与伤害 | 来源/目标 lease、换职/重生/换世界边界、自定义盾退款及有界原生伤害确认；外来已施加 Buff 在选职时按来源保留。Core 的 HP 权威目前仍在 Paper。 |
| 服务端呈现 | 时装、技能装饰、私人范围、状态环、头标、伤害跳字与分层音效接入共享包显示后端，带插值、观察者限制与清理。 |
| 商店与时装 | MobShop 提供货币、商店及职业/外观解锁；MobWardrobe 提供游戏内模型工坊与职业外观。Core/时装硬依赖 MobPlatform 和指定 ProtocolLib。 |
| 原版包 | 1.21.11 资源格式 75.0、数据格式 94.1；原版函数/标签、客户端模型、图标、冷却数字纹理和数值手册由仓库工具生成。 |

[实际职业与数值](roster-guide.md) · [字段契约](../mob-core/CONTRACT.md) · [技能行为](../mob-core/SKILL-RULES.md) · [状态作者指南](status-effects.zh-CN.md) · [伤害适配边界](combat-adapter-boundaries.zh-CN.md)

## 历史 Paper 产物

随 `main` 一起下载的文件位于 `playtest/bundle-paper-1.21.11/`。完整安装包也已归档，另一台电脑可以直接获取。

| 文件 | 内容或用途 |
| --- | --- |
| `MobArena-0.9.0-paper-1.21.11.zip` | 完整安装归档，包含四插件、两个包、配置示例、离线编辑器及详细说明文档。 |
| `MobPlatform-0.9.0.jar`、`MobCore-0.9.0.jar`、`MobShop-0.9.0.jar`、`MobWardrobe-0.9.0.jar` | 四个独立插件件。最小核心组合为 MobPlatform + MobCore + 指定 ProtocolLib。 |
| `MobArena-Gameplay-1.21.11.zip` | 玩法数据包，放入主世界的 `datapacks/`。 |
| `MobArena-SkillIcons-1.21.11.zip` | 原版客户端资源包，分发使用 SHA-1 `6b0f63a9a176825b73fc7d722576e22f1a0e9cc1`。 |
| `manifest.json`、`SHA256SUMS.txt` | 目标版本、来源引用、依赖与七个产物的长度/校验和，另校验 manifest 本身。 |

在该产物目录执行 `shasum -a 256 -c SHA256SUMS.txt` 或 `sha256sum -c SHA256SUMS.txt` 即可检查下载。Windows 使用 `Get-FileHash -Algorithm SHA256` 对照清单。校验已有归档无需 Java 或 Maven。[产物目录说明](../playtest/bundle-paper-1.21.11/README.md) · [安装与玩家操作](operations.zh-CN.md)

## 历史 Paper 验证

以下是源码基线 `6ed90e5` 的实际验证快照。测试结束于北京时间 **2026-11-24 22:17:18**，四插件定向打包结束于 **22:19:46**。

| 检查 | 结果 |
| --- | --- |
| Engine 定向 fixture | 35 项通过。 |
| Platform 定向 fixture | 24 项通过。 |
| Core 定向 fixture | 85 项通过，含 actor 6、状态来源 4、原生读数公式 70、协议策略 5。 |
| 合计 | 144 项，0 失败、0 错误、0 跳过。 |
| 四插件定向 package | Java 21 成功，273 个打包 class 与编译输出一致，共享 API/Engine 仅由 MobPlatform 打包。 |
| 资源包 | 140 技能、2829 条目、2505 唯一引用，88 个原版引用已用官方 1.21.11 客户端/索引检查。 |
| 数据包 | 26 职业、43 函数、212 条目，格式与内容检查通过。 |
| 本次交接归档 | 从已有同次插件/包重新组装文档与安装 ZIP，核对来源、文档链接、CRC 和校验清单。 |

定向测试源码及重跑命令已入库。本机原始日志在 `target/verification-paper-1.21.11/`，各模块有 `target/surefire-reports/`；这些本机目录由 Git 忽略。本次发布更新只重新校验、组装归档，Java 与职业配置沿用上述已验证基线。[详细验证表与命令](handoff-basic-v3.zh-CN.md#已验证与未验证)

新版资源包在 Windows 原版 1.21.11 上的实际进服、图集、HUD 和快捷栏检查见[实机试玩记录](playtest-1.21.11-client.zh-CN.md)。

## 11 月 25 日反馈验收待办

已选定双端 Fabric 模组路线。0.2.0 的第一位试玩英雄为骷髅，本轮 0.3.0 已把全名册接入共享运行时与客户端。以下清单继续跟踪逐项图形与手感验收，不表示其他英雄仍只有 Paper 源码。当前按键、HUD、普攻、训练和说明见[双端使用说明](../fullmod/README.md)。

- [ ] **战斗 HUD**　把增益和减益移到血条与资源条正上方，两条稍加高。移除单独显示等级、经验和技能点的白字，技能点放入第 7 格，沿用原物品暂存归还规则。在经验槽的填充动画上叠加本级经验和升级所需经验，检查满级显示。
- [ ] **施法输入和普攻动作**　第 2–5 格按对应数字键，短按松开即施放，按住时仅自己看见技能范围。预览中按右键即取消并回第 1 格，此后松键也不补放。移除原先右键配合切格的预览入口，保留 Ctrl 加技能键升级且不施法。修正连续普攻反复播放装备抬手的问题，逐类检查第一人称与第三人称的攻击周期、握持和朝向，尤其是斧头。
- [ ] **技能模型与地面特效**　逐项核对可见起手、路径、命中和持续区域，给缺少表现的技能补模型或地面效果。猪灵「踏出壕线」可用贴地色带标明路径，到期消退。装饰不改变真实方块或碰撞；冰墙等掩体沿用各自的移动和弹体阻挡规则。
- [ ] **普攻说明**　第 1 格武器与技能说明采用相同版式和配色，写明攻击方式、距离、攻速及该英雄的普攻特性，数值与实际规则一致。
- [ ] **技能命名与双层说明**　逐英雄审校主动和被动技能名称。默认显示名称和简短的玩法描述，悬停时按住 Ctrl 展开各阶数据、消耗、冷却、范围、持续时间、加成和触发条件，松开恢复简版。以盖伦、易、库奇的例子参考信息层次，具体机制和数值取自本项目，保留已有技能 ID。

输入验收要覆盖轻点、长按、右键取消后松键，以及背包内单独按 Ctrl。现行原版客户端的切格消息只包含所选格子，这些操作需要可区分按下和松开的输入来源。

## 历史 Paper 后续

**Windows 首次实服验证（2026-11-24）。** 在独立世界启动 Paper 1.21.11 #132 时，MobCore 因禁锢图标沿用旧物品名 `CHAIN` 而停用。把活动目录、内置默认值和数据包中的图标改为 `IRON_CHAIN` 后，四个项目插件及指定 ProtocolLib 均启用，`/mobcore datapack` 确认 28 个职业函数和 7 个标签已加载。原版 1.21.11 客户端已用原账号进入并加载服务器资源包。仓库解析器也兼容旧图标名。此前 144 项为原实现基线的测试记录；以下手感、联动和性能仍待逐项试玩。

1. 服主授权并接受 EULA 后，在独立 Paper 1.21.11 环境验证依赖初始化、真实 NMS codec、持续右键移动、切格/松手/取消、重生和换世界，以及资源包、模型、状态和 HUD 的客户端显示。
2. 验证保护、复活、治疗、反伤插件的事件组合。当前原生适配采用有界观察，外部重入和直接 HP 改写存在归因限制；详细矩阵已列出。
3. 分阶段把旧 `SkillEngine`、真实 `ArenaObjects`、Arrow/Snowball 和在线晋阶接入通用引擎。新晋阶事务与虚拟弹体基础已实现，在线职业仍有旧调用路径。
4. 继续实现原设计中的变形控制、可战斗幻象、史莱姆濒死分裂复活、碰撞缩小、实心墙内钻行及完整队友抓举投掷，再验证多人负载和平衡。
5. 按用户后续安排同步 HTML 的游戏预览和数据包导出。目前网页保留此前取材与演练实现，后续同步需覆盖本次平台和包格式迁移。

现存 `playtest/bundle/`、1.21.4 启动器和试玩世界属于历史环境，具体恢复步骤保留在试玩说明中。新版已完成单客户端进服，技能操作、图形表现、保护插件组合和多人 TPS 仍待验收。[历史试玩说明](../playtest/README.md) · [运行验证矩阵](combat-adapter-boundaries.zh-CN.md)
