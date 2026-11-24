# 当前开发进度与跨电脑接续

更新日期 **2026-11-24**。当前开发入口为 **`main`**，插件版本 **0.9.0**，目标 **Paper / Minecraft Java 原版客户端 1.21.11、Java 21**。源码、配置、美术源文件、构建工具和候选件一起交接。

战斗平台及右键输入实现的源码基线为 `6ed90e5c0ab3a96e2b2c36b835884c0a11bd1d47`。该实现于北京时间 **2026-11-24 23:14:27** 经 PR #1 合入 `main`，合并提交为 `3da0b63d1e5ff167fef878d79a0fec9b80c0ee0a`。后续进度说明与安装归档更新通过 `main` 接续。[已合并 PR #1](https://github.com/SmileSlight/minecraft-mob-arena/pull/1)

## 新电脑直接接续

使用有私库访问权限的 GitHub 账号，在独立目录克隆。已有克隆时先确认工作区，再切 `main` 并执行 `git pull --ff-only`。两台电脑继续同一项功能时，从最新 `main` 创建功能分支，在离开电脑前提交并推送。

```sh
git clone --branch main https://github.com/SmileSlight/minecraft-mob-arena.git minecraft-mob-arena-20261124
cd minecraft-mob-arena-20261124
git status --short --branch
git rev-parse HEAD origin/main
```

下一位开发者或编程助手依次读取本页、根目录 `AGENTS.md`、源码导读和详细交接。构建前安装 JDK 21 与固定 Paper API / ProtocolLib 依赖，macOS/Linux 和 Windows 的命令均已提供。[项目约定](../AGENTS.md) · [源码导读](architecture.zh-CN.md) · [详细交接](handoff-basic-v3.zh-CN.md) · [依赖准备](dependencies-1.21.11.zh-CN.md) · [跨电脑构建](development.zh-CN.md)

## 已实现的范围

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

## 当前产物

随 `main` 一起下载的文件位于 `playtest/bundle-paper-1.21.11/`。完整安装包也已归档，另一台电脑可以直接获取。

| 文件 | 内容或用途 |
| --- | --- |
| `MobArena-0.9.0-paper-1.21.11.zip` | 完整安装归档，包含四插件、两个包、配置示例、离线编辑器及详细说明文档。 |
| `MobPlatform-0.9.0.jar`、`MobCore-0.9.0.jar`、`MobShop-0.9.0.jar`、`MobWardrobe-0.9.0.jar` | 四个独立插件件。最小核心组合为 MobPlatform + MobCore + 指定 ProtocolLib。 |
| `MobArena-Gameplay-1.21.11.zip` | 玩法数据包，放入主世界的 `datapacks/`。 |
| `MobArena-SkillIcons-1.21.11.zip` | 原版客户端资源包，分发使用 SHA-1 `6b0f63a9a176825b73fc7d722576e22f1a0e9cc1`。 |
| `manifest.json`、`SHA256SUMS.txt` | 目标版本、来源引用、依赖与七个产物的长度/校验和，另校验 manifest 本身。 |

在该产物目录执行 `shasum -a 256 -c SHA256SUMS.txt` 或 `sha256sum -c SHA256SUMS.txt` 即可检查下载。Windows 使用 `Get-FileHash -Algorithm SHA256` 对照清单。校验已有归档无需 Java 或 Maven。[产物目录说明](../playtest/bundle-paper-1.21.11/README.md) · [安装与玩家操作](operations.zh-CN.md)

## 验证记录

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

## 下一阶段工作

**Windows 首次实服验证（2026-11-24）。** 在独立世界启动 Paper 1.21.11 #132 时，MobCore 因禁锢图标沿用旧物品名 `CHAIN` 而停用。把活动目录、内置默认值和数据包中的图标改为 `IRON_CHAIN` 后，四个项目插件及指定 ProtocolLib 均启用，`/mobcore datapack` 确认 28 个职业函数和 7 个标签已加载。原版 1.21.11 客户端已用原账号进入并加载服务器资源包。仓库解析器也兼容旧图标名。此前 144 项为原实现基线的测试记录；以下手感、联动和性能仍待逐项试玩。

1. 服主授权并接受 EULA 后，在独立 Paper 1.21.11 环境验证依赖初始化、真实 NMS codec、持续右键移动、切格/松手/取消、重生和换世界，以及资源包、模型、状态和 HUD 的客户端显示。
2. 验证保护、复活、治疗、反伤插件的事件组合。当前原生适配采用有界观察，外部重入和直接 HP 改写存在归因限制；详细矩阵已列出。
3. 分阶段把旧 `SkillEngine`、真实 `ArenaObjects`、Arrow/Snowball 和在线晋阶接入通用引擎。新晋阶事务与虚拟弹体基础已实现，在线职业仍有旧调用路径。
4. 继续实现原设计中的变形控制、可战斗幻象、史莱姆濒死分裂复活、碰撞缩小、实心墙内钻行及完整队友抓举投掷，再验证多人负载和平衡。
5. 按用户后续安排同步 HTML 的游戏预览和数据包导出。目前网页保留此前取材与演练实现，后续同步需覆盖本次平台和包格式迁移。

现存 `playtest/bundle/`、1.21.4 启动器和试玩世界属于历史环境，具体恢复步骤保留在试玩说明中。新版已完成单客户端进服，技能操作、图形表现、保护插件组合和多人 TPS 仍待验收。[历史试玩说明](../playtest/README.md) · [运行验证矩阵](combat-adapter-boundaries.zh-CN.md)
