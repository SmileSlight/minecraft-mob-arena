# MobArena 生物职业大乱斗

基于 Minecraft 生物特性的职业战斗玩法，也是可由数据包扩展的通用战斗平台。

**当前主线：双端 Fabric 0.5.1 / 协议 v4。** Minecraft Java 1.21.11、Java 21，客户端和服务端都需要安装模组。仓库主干为 `main`；根 Maven 工程、Paper 插件和旧试玩包仅保留历史参考，不是当前安装要求。

本分支的试玩版为 **Fabric 0.6.0-beta.8**。全体 33 个职业已接入 v6 技能、三视图人形时装与立体施法特效。锁定俯视镜头支持 Ctrl 滚轮缩放，鼠标悬停后可用左右键锁定普攻。[试玩进度](docs/progress.zh-CN.md#fabric-060-beta8) · [v6 清单](docs/todo/hero-redesign-v6.zh-CN.md)

[当前产物](fullmod/dist/) · [安装与玩家操作](fullmod/README.md) · [全英雄技能图鉴](fullmod/hero-guide.html) · [开发交接](docs/handoff-fabric-0.5.1.zh-CN.md) · [进度与交付](docs/progress.zh-CN.md) · [v6 开发 TODO](docs/todo/hero-redesign-v6.zh-CN.md)

## 当前能力

| 方向 | 0.5.1 范围 |
| --- | --- |
| 职业与成长 | 33 个职业、194 条技能记录、72 种状态；职业等级、技能加点、独立资源与扩展属性。技能记录含被动、变招及自动触发，不等于 194 个技能槽。 |
| 战斗机制 | 条件组合、Buff/Debuff 与光环、蓄力、充能、多段、引导、拖拽直线、生命代价、属性联动、冷却返还、召唤物、弹道筛选及六类护盾。 |
| 界面与控制 | 数字生命/资源、背包有效属性、可开关详细 HUD、状态与技能饼图倒计时；默认 WASD，另可开启类 LoL 鼠标攻击移动与边缘镜头平移。 |
| 客户端表现 | 3D 普攻武器、攻速驱动动作、原生生物外观及骑手图层、骨骼动作、GPU 技能特效、分层音效与可配置低空漂浮。装饰不改变玩家碰撞箱。 |
| 数据驱动 | 数据包定义职业、属性成长、技能、状态、范围、光环与原版函数；校验后原子重载并同步客户端。伤害与碰撞由服务端裁定。 |

入门职业为骷髅、僵尸、苦力怕；进阶名册包含末影龙、凋零、远古守卫者、坚守者等，并新增劫掠兽、骑乘组合及特殊变种。完整名称、技能和数值见[当前职业手册](docs/roster-fabric-0.5.0.zh-CN.md)。

**范围边界：** 正式玩家选职/退出流程尚未接入，当前仅有 OP 调试入口。商店余额/购买档、装备与召唤师技能玩法、游戏内时装建模工坊尚未迁入 Fabric；相应界面只预留接口。死亡续战/复活、完整镜像分身、敌方技能复制和战争迷雾尚未实现。新七职业 GUI 图标复用同族 PNG，不声称完成独立新画集。

v6 的全英雄技能、人形时装与人骑整体战斗方案，以及两份原稿和 129 张参考图已归档为后续任务。本轮只实现低空漂浮，v6 调整等待后续开发。[v6 TODO 与资料入口](docs/todo/hero-redesign-v6.zh-CN.md)

## 下载与安装

| 产物 | 用途 |
| --- | --- |
| [mobarena-0.5.1.jar](fullmod/dist/mobarena-0.5.1.jar) | 同一个 JAR 安装到客户端和专用服务器的 `mods/`。 |
| [MobArena-Fabric-0.5.1.mrpack](fullmod/dist/MobArena-Fabric-0.5.1.mrpack) | 支持 Modrinth 格式的启动器导入客户端；不包含专用服务器安装。 |
| [SHA256SUMS](fullmod/dist/SHA256SUMS) | 校验仓库内当前及历史产物。 |
| [静态验证报告](fullmod/dist/verification-0.5.1.json) | 记录资源、类、Mixin 注册、归档与内嵌 JAR 一致性；不是游戏实机或发布状态证明。 |

0.5.1 通过仓库提供产物，Git 合入状态见[当前进度](docs/progress.zh-CN.md)。[0.5.0 Release](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/fabric-v0.5.0)与[PR #4](https://github.com/SmileSlight/minecraft-mob-arena/pull/4)保留为历史交付记录。

双端使用 **Fabric Loader 0.18.4**、**Fabric API 0.141.6+1.21.11** 和同版 MobArena。不要混装 0.4.x / 协议 v3，也不需要 Paper、ProtocolLib、Fabled 或旧插件资源包。升级前备份世界和玩家存档，不把新存档交回旧版继续写入。

依赖下载、按键、OP 训练、配置与排障见 [Fabric 使用说明](fullmod/README.md)。本仓库为私有，下载需要有访问权的 GitHub 账号；不要把私有附件 URL 当作匿名资源分发地址。

## 阅读技能与修改文案

用浏览器直接打开 [fullmod/hero-guide.html](fullmod/hero-guide.html)。这是单文件只读图鉴，内嵌全英雄、状态与 2D 图标，可搜索、筛选、切换职业等级和技能阶数；**不包含模型、动画、演练或配置编辑**。旧 [editor.html](mob-core/src/main/resources/editor.html) 路径提供完全相同的内容。

[文案稿](docs/hero-copywriting.zh-CN.md)中的角色介绍和技能名称、简述、详述已回填到游戏资源、网页和本版产物，数值与 Buff/Debuff 名称保持不变。[文案工作流](docs/hero-copywriting-workflow.zh-CN.md)说明稳定 ID 导入、只读检查和持久覆盖；不要用 `export_hero_copy.mjs --force` 覆盖人工稿。

## 开发与换机

在独立目录克隆最新 `main`，先读 [AGENTS.md](AGENTS.md)、[0.5.1 交接](docs/handoff-fabric-0.5.1.zh-CN.md)与 [v6 TODO](docs/todo/hero-redesign-v6.zh-CN.md)。不要只复制 JAR 接续开发。

```sh
git clone --branch main https://github.com/SmileSlight/minecraft-mob-arena.git minecraft-mob-arena-fabric
cd minecraft-mob-arena-fabric
git status -sb
git rev-parse HEAD origin/main
git switch -c codex/my-feature
```

当前源码在 `fullmod/`，使用 JDK 21。只构建相关 Fabric 源集，默认跳过单测，不构建根 Maven/Paper 工程：

```sh
cd fullmod
./gradlew compileJava compileClientJava validateCatalog remapJar -x test
python3 package_playtest.py build/libs/mobarena-0.5.1.jar
```

Windows 使用 `gradlew.bat` 和 `py`。已有克隆先检查未提交改动，再更新 `main`；换机前提交并推送功能分支，接续时核对远端 SHA。默认数据包、作者配方、美术与导出检查命令见[交接文档](docs/handoff-fabric-0.5.1.zh-CN.md#构建与验证)。

| 任务 | 文档入口 |
| --- | --- |
| 安装、控制模式、面板、训练 | [Fabric 使用说明](fullmod/README.md) |
| 扩展职业、技能、状态与原版函数 | [数据包作者指南](docs/datapack-fabric.zh-CN.md) |
| 骨骼动作、时装与 GPU 表现 | [动作与时装指南](docs/native-player-actions.zh-CN.md) · [美术配方](fullmod/art/README.md) |
| 文案回填与图鉴更新 | [文案工作流](docs/hero-copywriting-workflow.zh-CN.md) · [HTML 图鉴说明](docs/html-guide.zh-CN.md) |
| 当前实现、产物和剩余验收 | [0.5.1 交接](docs/handoff-fabric-0.5.1.zh-CN.md) · [进度](docs/progress.zh-CN.md) |
| v6 人形时装、技能重做与参考资产 | [开发 TODO](docs/todo/hero-redesign-v6.zh-CN.md) |

## 验证边界

0.5.1 的定向构建、目录与产物检查记录集中在[当前交接](docs/handoff-fabric-0.5.1.zh-CN.md#构建与验证)和[静态报告](fullmod/dist/verification-0.5.1.json)。网页浏览器交互记录来自 0.5.0，当前图鉴继续按默认资源做同源检查。

**本版未运行单测、未启动 Minecraft 客户端或服务端、未设置 EULA、未部署。** 当前 Shader/Mixin 实际运行、全英雄实战、鼠标与 HUD 手感、多人性能和高延迟仍待实机验收。历史 0.4.x 截图与测试不能代替本版验证；预发布也不等于游戏验收通过。

## 历史资料

以下仅适用于历史路线，不与当前 Fabric 安装混用：

| 历史路线 | 保留入口 |
| --- | --- |
| Paper 1.21.11 / 原版客户端 | [安装与商店/时装操作](docs/operations.zh-CN.md) · [开发指南](docs/development.zh-CN.md) · [架构与产物交接](docs/handoff-basic-v3.zh-CN.md) |
| Paper 插件产物 | [0.9.0 安装归档](playtest/bundle-paper-1.21.11/README.md) · [历史职业手册](docs/roster-guide.md) |
| Fabric 早期版本 | [0.2.0 实机快照](docs/handoff-fabric-0.2.0.zh-CN.md) · [0.4.0 平台交接](docs/handoff-fabric-0.4.0.zh-CN.md) |
