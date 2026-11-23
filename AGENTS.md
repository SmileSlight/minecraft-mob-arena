# MobArena 开发交接

第一次在新电脑或新会话打开仓库，先读 [README](README.md) 和[跨电脑开发指南](docs/development.zh-CN.md)。插件面向 Paper 1.21.4、Java 21 和原版客户端。仓库保存可编辑源码、玩法与美术素材、构建工具和文档，GitHub Releases 提供与标签对应的运行产物。查看 `git status -sb`、`git log -1` 和远端分支，确认手上是哪一版。

当前 `main` 是 0.9.0 开发存档。换电脑或新会话继续时，先看[本轮功能、验证结果和待办](docs/handoff-0.9.0.zh-CN.md)。

## 开始改动前

| 任务 | 先看哪里 |
| --- | --- |
| 追踪购买、选职、施法、伤害、持久化 | [源码导读](docs/architecture.zh-CN.md)按玩家调用路径链接 Java 类。 |
| 新增职业、调数值、设技能条件、Buff、变招或皮肤 | [默认职业目录](mob-core/src/main/resources/professions.json)、[字段与单位](mob-core/CONTRACT.md)、[技能行为](mob-core/SKILL-RULES.md)。 |
| 改原版函数或地表标签、定义地图专属覆盖 | [玩法数据包](docs/datapack.md)说明文件布局、优先级、宏和重载。 |
| 修改物品栏图标、施法演示或皮肤 | 按[美术配方](art/README.md)同步图标；网页演示在[离线编辑器](mob-core/src/main/resources/editor.html)，游戏效果由服务端执行。 |
| 理解职业特色、选择新的设计方向 | [已发行的职业手册](docs/roster-guide.md)列实际数值和反制方式。[设计背景](docs/skill-design-brief.zh-CN.md)可直接转给其他设计者；[原始灵感附件](docs/design/mob-profession-design-ideas.zh-CN.md)保留候选机制及当时的排期。 |
| 操作真实服务器、迁移商店存档或排查资源包 | [玩家与服主操作手册](docs/operations.zh-CN.md)列出了文件、命令、预期结果和排查入口。 |

## 延续现有设计

- 优先考虑 Minecraft 生物自身的习性、方块地形、视线、高低差及对手的反制机会。骷髅、僵尸、苦力怕承担新手教学。盖伦的面板为僵尸数值提供参照，其他职业按定位和技能定数。[设计背景](docs/skill-design-brief.zh-CN.md)
- 六格职业栏是玩家输入契约。第 1 格普攻，第 2–5 格主动，第 6 格被动。四个主动槽统一切格准备、右键施放，成功后立即回到第 1 格。设计升阶时保留三个角标和独立数字冷却纹理。职业生命使用数字血条。[玩家操作](docs/operations.zh-CN.md)
- 优先用已支持的配置、原版函数和方块标签表达玩法。需要新的碰撞、受保护的伤害或持久状态时，再扩展服务端。增加新条件或效果要同步配置解析、运行时、编辑器及字段手册。扩展周期效果时确认扫描频率、目标上限与清理时机。[源码导读](docs/architecture.zh-CN.md)
- 玩家解锁、成长、图标与皮肤绑定使用稳定 ID。修改现有职业前核对旧记录与迁移逻辑。商店金币和猪灵的战斗金粒分别记账。现行内容以职业 JSON、数据包、Java 实现和相应版本手册为准。例如发行版史莱姆以可争抢胶团、折射与弹床为核心，灵感稿还提出过濒死分裂。[职业手册](docs/roster-guide.md)
- 资料和命令使用仓库相对路径。验证按实际变更选择相关模块或资源，默认跳过单测。v0.6.0 留有编译、原版资源解析、浏览器和 SQLite 验证记录；多人手感、平衡、TPS 仍待实服测量。[发布记录](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/v0.6.0)
