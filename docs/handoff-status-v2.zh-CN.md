# 状态、光环与实体特效阶段交接

当前源码已合入 `main`，新电脑先读[当前进度](progress.zh-CN.md)和[1.21.11 详细交接](handoff-basic-v3.zh-CN.md)。下文保留状态 v2 阶段的历史分支、产物与验证记录。

记录日期：2026-11-24。适用分支为 `codex/continue-20261124`，基于此前网页预览提交 `d9eaa21` 继续开发。仍沿用 **0.9.0 开发版**的插件版本号；本阶段不是正式 Release，也没有部署到服务器。[开发 PR](https://github.com/SmileSlight/minecraft-mob-arena/pull/1)

[此前交接](handoff-0.9.0.zh-CN.md)中的权限实服记录、资源哈希和网页截图只证明当时的产物，不能作为这轮状态或实体美术的运行证明。当前玩法以职业 JSON、Java、数据包和本阶段文档为准；[原始灵感](design/mob-profession-design-ideas.zh-CN.md)保留候选设计，不是全部已经实现的功能清单。

## 换电脑先做什么

在新的项目目录克隆，检出开发分支，不复用另一项任务的工作树。已有本分支时用 `git pull --ff-only` 同步。不要删除玩家目录、迁移标记或试玩世界来强制恢复默认。

```sh
git clone https://github.com/SmileSlight/minecraft-mob-arena.git
cd minecraft-mob-arena
git switch --track origin/codex/continue-20261124
git status -sb
git rev-parse HEAD origin/codex/continue-20261124
```

本地与远端两个 SHA 应相同。私库需先在本机配置 Git 凭据；不要从另一台机器复制访问令牌。环境为 Paper 1.21.4、Java 21；构建和 Windows 命令见[跨电脑指南](development.zh-CN.md)。

| 要接续的工作 | 首要入口 |
| --- | --- |
| 查看当前技能数值与反制 | [配置生成的 26 职业手册](roster-guide.md)、[全职业状态重设计](status-roster-v2.zh-CN.md) |
| 创建 Buff、控制、DoT、免疫或光环 | [作者指南](status-effects.zh-CN.md)、[配置契约](../mob-core/CONTRACT.md)、[运行规则](../mob-core/SKILL-RULES.md) |
| 改模型、贴图和整体动效 | [114 项轮廓与配方入口](cast-art-v2.zh-CN.md)、`tools/cast_motifs.py`、`cast_model_art.py`、核心 `cast-models.json` |
| 查看模型、范围、状态与连招演示 | [离线职业工坊](../mob-core/src/main/resources/editor.html)，无需开服；浏览器演练不执行真实函数或服务器结算 |
| 理解调用链或部署 | [源码导读](architecture.zh-CN.md)、[玩家与服主手册](operations.zh-CN.md)、[数据包说明](datapack.md) |

## 本阶段完成的能力

26 个职业保持原来的 140 个技能 ID、主动槽位、技能最高阶数和皮肤关联。总数由 26 个被动、104 个基础主动和 10 个同槽变招组成。三个起始职业保留易读操作，其他职业按生物生态、地形、视线、资源、姿态及连招窗口区分；具体数值从配置生成，不再从历史专题拼接。

状态库现在有 72 个共享或职业模板、39 个机制键，包含纯属性、定身/缴械/沉默/强制行动、伤害与恢复修正、DoT、免疫、被动破坏、潜藏及标记。名称相同但 ID 不同不会自动合并；要共享规则和外观，应引用同一个 ID。不同来源的同名状态保留独立层，强短结束后弱长可继续生效。

| 新能力 | 源码与关键边界 |
| --- | --- |
| 应用、免疫、净化、周期结算和来源层 | `SkillStatus`、`StatusApplyEvent`；事件可取消，回调后复核状态表与层身份；旧施法链被清理后不会继续生效 |
| 区域光环 | `AuraFields`；每个区域/效果项/受术者独立租约，距离强度在 `area.every` 更新，退出范围每 tick 检查；不清掉其他来源 |
| 多种强度与退出规则 | `area.aura` 支持恒定、线性、阶梯、`linger` 和 `requiresBuff`；不以“半个沉默”表达强度衰减 |
| 受术者 UI | `StatusPresentation`、`StatusHud`；本人增益/减益各一条 BossBar，含真实剩余时间、原版药水与三类护盾快照，未选职业的受术者也能阅读 |
| 受术者身体反馈 | `StatusParticles`；按机制在脚、头、手侧或身体外缘呈现稀疏粒子，最多三项，不为每个 Buff 建持久实体 |
| 战斗潜藏 | `MobWardrobe`/`RenderMask`/`PluginLinks`；匹配 ProtocolLib 时按观察者隐藏模型、装备和发光，保留原版隐身与外部插件隐藏记录 |
| 数据包机关状态 | `ArenaObjects` 与 `tools/object_status_rules.py`；命中/折返等 scope 标签在机关生成时冻结强度，只在受保护的真实命中成功后施加 |
| 传送和触发链保护 | `PhaseSteps`、`SkillEngine`、`SkillStatus`；清理、换世界、重选同职业或净化后的旧传送步骤不再写回旧锚点、结算旧伤害或追加旧嘲讽普攻 |

固定花圃和随身软场是可直接参考的作者示例。蜜蜂 E：半径 3.6 格、4 秒、线性从 +7 降到 +1.75 HP/秒，敌方减速 20% 降到 5%，离场保留 1 秒。熊猫仰卧：3 格随身光环，虚弱 25%/17.5%/10%，离场立即解除本来源，仰卧到期关闭。二者不需要先命中或被攻击。[完整字段与行为](status-effects.zh-CN.md#独立光环)

已经离开光环并释放的尾效到原截止时间结束，不会因施法者后来离场而追溯删除；周期伤害仍按来源有效性停止。仍在区域里的租约在来源区域清理时立刻解除。重载和重启不会恢复临时状态快照。

### 实体特效不只换色

114 项主动/变招均有绑定。骨镖和骨桩保留专用运动，其他 112 项使用不同语义网格，共 2028 个方块部件、单个最多 54。包含尸手、龙颚、三首肋骨、巨眼棱晶、幽匿声道、花粉/蜂巢/倒刺、蛛丝/毒囊、火山口、炉管、双拳、竹林、折门、宝箱箭阵和真/假火球面孔。四个机关模型 ID 与骷髅中央桩 ID 保持稳定。

八类动作是 `pulse/rise/orbit/thrust/wing/coil/shatter/bloom`，通过整体 ItemDisplay 变换实现，不是每个方块一个实体，也不是可独立弯曲的骨骼动画。落地型几何基准、旋转后的 bounds 和保守客户端剔除范围已对齐。网格尺寸只是视觉，不决定命中范围；网页保留独立范围线和受击标签。

## 迁移与使用

`roster-0.9.0-status-v2.applied` 是本轮独立迁移标记。只有仍匹配此前默认、且引用的旧共享 Buff 未被管理员修改的职业才更新；自改技能、共享 Buff、名称/描述/皮肤/隐藏状态及删除的职业有保留规则。第一次写回前备份为 `professions.before-0.9.0-status-v2.json`，完整新示例保存到 `examples/professions-0.9.0-status-v2.json`。`migrations/status-090.json` 是匹配旧规则的输入，不是含所有外观的世界或玩家备份。

三个 JAR、玩法包和客户端材质包应停服一起更新。潜藏需要本轮匹配的 MobWardrobe 与 ProtocolLib 5.4.0，不支持依赖热拔插或热禁用。呈现开关在核心 `config.yml`：

```yaml
status-ui:
  enabled: true
status-effects:
  enabled: true
  interval: 10
  max-statuses: 3
  max-viewers: 16
  radius: 24
```

这些呈现选项启动时读取，修改后停服重启；`/mobcore reload` 不重新读取它们。玩家 `/mobcore effects [页码]` 阅读规则与时限，`/mobcore effects toggle` 只切自己的状态面板，不删除实际状态。关闭 UI 或身体特效也不改变战斗结算。

## 构建与验证

按顺序执行，手工修改生成的 HTML 资产块会被同步器覆盖。`tools/roster_status_v2.py` 是有意恢复默认设计的作者配方，不是日常构建或服务端启动步骤，会重写技能字段。

```sh
python3 tools/cast_model_art.py
python3 tools/build_datapack.py
python3 tools/build_skill_pack.py
python3 tools/sync-editor-icons.py
python3 tools/build_roster_guide.py
./mvnw -pl mob-core -am -Dmaven.test.skip=true package
python3 tools/build_release.py --source-ref codex/continue-20261124
python3 tools/build_release.py --source-ref codex/continue-20261124 --check
```

核心需要商店和时装的公开类，`-am` 带上这两个依赖模块；不是无范围的整仓测试。首次构建要联网下载依赖，仅已缓存机器可以加 `-o`。候选包源码链接使用开发分支，避免指向不存在的正式 `v0.9.0` 标签；固定复现时可改用实际完整提交 SHA。

| 已观察的检查 | 本轮证据范围 |
| --- | --- |
| Java 21 定向编译与打包 | 核心及依赖模块 `compile`、`package` 成功，包含传送、状态层和区域回调失效守卫；未编译或运行测试源码 |
| 发布候选与随库产物 | `build_release.py --source-ref codex/continue-20261124 --check` 通过；核对 JAR 内置资源、两个 ZIP 的全部条目及安装包文档链接，生成 13 项输出；`playtest/bundle/` 五项 SHA-256 全通过，且三个 JAR、两个 ZIP 与构建输出逐字节相同 |
| 真正配置解析器 | 使用编译后的 `CatalogReader` 离线读取当前 JSON 成功：26 职业、72 Buff、41 普通视觉、20 内联外观；不是 Paper 插件启动 |
| 实体美术 | CLI 检查通过：26 职业、114 绑定、144 总形状；112 新轮廓独立性、部件/旋转/bounds、稳定 ID 和资源引用做静态核对 |
| 生成与稳定数据 | 140 图标，26 外观，104 手持武器状态；旧技能 ID、slot、maxRank、皮肤绑定稳定，机关标签统一校验 |
| HTML 静态一致性 | 2 个 JS、5 个 JSON 块解析成功；starter 与职业源配置深相等，renderer 与源码逐字节一致，140 图标与 PNG 相同，114 profile 与目录相同；共 551 模型、269 贴图、4 套机关状态函数 |
| 本地 HTTP 浏览器 | 护盾 28/1.5s、免控保留毒伤/魔免净化毒伤、花圃中心 20% 与边缘 5% 减速、离场 0.9s 尾效、熊猫随身场移动退出、假弹模拟命中致盲与 35% 减速，以及资源包同源轮廓检查通过；不代表真实服务器结算 |
| 响应式与浏览器日志 | 390×844 下普通布局和放大预览均无横向溢出，error/warn 为空；临时视口已恢复。只验证 HTTP 页面，不宣称断网或双击离线实测 |
| 试玩世界 | `playtest/saves/` 未修改；世界 ZIP SHA-256 仍为 `6337edb4c812143f91012a40a9f06b1e0220f328aee4425cf354572b143608ba` |

客户端 ZIP SHA-1 为 `484922d6e669b5d02daf7e9ef8758cf5489b00b1`。完整构建输出在根 `target/release-0.9.0/`；三个 JAR 和两个 ZIP 另同步到随库的 `playtest/bundle/`，按其 `SHA256SUMS.txt` 校验。开发候选包不是新建的 GitHub Release。

本轮**没有运行单测，没有启动 Paper、接受或设置 Minecraft EULA，没有改试玩世界，没有做多人平衡/TPS或 Minecraft 图形客户端验收**。网页使用项目资源包的同源网格和贴图，演练整体动效、范围和状态；它不执行真实数据包函数，不证明保护事件、碰撞、伤害或客户端插值/剔除成功。

下图是未经编辑的网页截图，展示花圃的蜂巢/花粉轮廓与项目内角色模型，不是 Minecraft 实服截图。原文件也随候选安装包附带。

![网页花圃实体模型预览，非 Minecraft 实服截图](images/bee-cast-v2.jpg)

## 下一阶段优先事项

先在服主明确接受 EULA 并决定开测试服后，用新世界、新账号做状态叠层、净化/免疫顺序、传送保护回调、光环进出与来源交错、死亡/重选/换世界、真假火球与胶团反射、潜藏观察者及多人 TPS 的实服验收。不能把随库世界当自动回归环境。[历史权限回归入口](handoff-0.9.0.zh-CN.md#新增权限与快捷栏回归)

原灵感中的变猪/变形控制、可战斗幻象、史莱姆濒死分裂复活、玩家碰撞箱缩小、实心墙内钻行和完整队友抓举投掷尚未实现。继续做这些时应先明确真实实体控制、保护事件、目标权限、模型/碰撞同步和反制，再同时扩展 Java、作者契约、数据包与 HTML；不要只加一个看起来有效的 Buff 名称或网页成功标签。
