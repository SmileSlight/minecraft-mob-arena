# MobArena 生物职业大乱斗

基于 Minecraft 生物特性的职业战斗玩法，也是可由数据包扩展的通用战斗平台。

**已合入 `main`：双端 Fabric 0.6.0-beta.10 / 协议 v6。** Minecraft Java 1.21.11、Java 21，客户端和服务端都需要安装模组。根 Maven 工程、Paper 插件和旧试玩包仅保留历史参考，不是当前安装要求。

完整 v6 基线、beta.9 与 beta.10 源码和同版产物已通过 [PR #6](https://github.com/SmileSlight/minecraft-mob-arena/pull/6) 合入。包含 **33 英雄 / 205 技能记录的逐技能原生 VFX**、专属资源条、施加者私有叠层标记和临时地形精确租约，以及详细 HUD 白字过滤、**M** 背包与训练/退出道具点击。[双端 JAR](fullmod/dist/mobarena-0.6.0-beta.10.jar) · [客户端 MRPACK](fullmod/dist/MobArena-Fabric-0.6.0-beta.10.mrpack) · [发布与验证记录](docs/progress.zh-CN.md#2026-11-27发布记录)

v7 新英雄、19 位怪物重制和战斗手感资料已通过 [PR #7](https://github.com/SmileSlight/minecraft-mob-arena/pull/7) 分五批归档到 `main`，**仅资料已交付，功能尚未实现**。后续从 [v7 TODO](docs/todo/hero-redesign-v7.zh-CN.md) 接续；[设计分包索引](docs/design-bundles/v7/README.md)包含原稿、原图、架构图与校验和。

[当前产物](fullmod/dist/) · [安装与玩家操作](fullmod/README.md) · [全英雄技能图鉴](fullmod/hero-guide.html) · [逐技能 VFX 与资源 UI 交接](docs/skill-vfx-runtime.zh-CN.md) · [进度与交付](docs/progress.zh-CN.md) · [v7 TODO](docs/todo/hero-redesign-v7.zh-CN.md)

## 当前能力

| 方向 | beta.10 实现范围 |
| --- | --- |
| 职业与成长 | 33 个职业、205 条技能记录、87 种状态；职业等级、技能加点、独立资源与扩展属性。记录含被动、变招及自动触发，不等于 205 个技能槽。 |
| 战斗机制 | 条件组合、Buff/Debuff 与光环、蓄力、充能、多段、引导、拖拽直线、生命代价、属性联动、冷却返还、召唤物、弹道筛选及六类护盾。 |
| 界面与控制 | 数字生命、职业专属条与离散槽、背包有效属性、详细 HUD、饼图倒计时；默认数字键持住预览/松开释放，League 用 WASD 和即时技能热键，不做点地导航。 |
| 客户端表现 | 人形职业时装、人骑组合、3D 武器、骨骼动作、205 条显式分阶段 GPU 技能场景、六盾、状态特效与分层音效；装饰不改变玩家碰撞箱。 |
| 叠层与地形 | 叠敌方层数的标记仅施加者可见，受术者保留自己的 Debuff UI；临时墙/竹阵按真实成功放置的方块与租约发光，不扫描天然方块。 |
| 数据驱动 | 数据包定义职业、属性成长、技能、状态、范围、光环与原版函数；校验后原子重载并同步客户端。伤害与碰撞由服务端裁定。 |

入门职业为骷髅、僵尸、苦力怕；进阶名册包含末影龙、凋零、远古守卫者、坚守者、劫掠兽、骑乘组合与特殊变种。数值见[职业手册](docs/roster-fabric-0.5.0.zh-CN.md)，逐技能构造和参考板映射见[VFX 静态覆盖](docs/skill-vfx-coverage.zh-CN.md)。

**范围边界：** 正式玩家选职/退出仍未接入，当前仅有 OP 调试入口。商店余额/购买档、装备与召唤师技能玩法、游戏内时装建模工坊只预留接口；死亡续战/复活、完整镜像分身、敌方技能复制和战争迷雾不是本批实现要求。技能图标沿用 v6 图板导出的 177 张 PNG，本批未重画图标或更新 HTML。

v6 的配置、时装、人骑整体判定和本批逐技能场景已接入。129 张原始参考图继续保留；[软件几何预览](fullmod/art/previews/native-scenes/)明确标注 `SOFTWARE / AUTHOR SPACE / NOT IN-GAME`，不能当作游戏截图或逐像素保真验收。

## 下载与安装

| 产物 | 用途 |
| --- | --- |
| [mobarena-0.6.0-beta.10.jar](fullmod/dist/mobarena-0.6.0-beta.10.jar) | 同一个 JAR 安装到客户端和专用服务器的 `mods/`。 |
| [MobArena-Fabric-0.6.0-beta.10.mrpack](fullmod/dist/MobArena-Fabric-0.6.0-beta.10.mrpack) | 支持 Modrinth 格式的启动器导入客户端；不包含专用服务器安装。 |
| [SHA256SUMS](fullmod/dist/SHA256SUMS) | 校验仓库内当前及历史产物。 |
| [静态验证报告](fullmod/dist/verification-0.6.0-beta.10.json) | 记录场景/目录/参考哈希、类、Mixin 注册、归档与内嵌 JAR 一致性；不是游戏实机或发布状态证明。 |

本版源码与产物已随 PR #6 合入 `main`，通过仓库 `fullmod/dist/` 下载；本次没有新建 GitHub Release 或标签。beta.9 与 0.5.1 等历史产物继续保留，具体提交与合并 SHA 见[发布记录](docs/progress.zh-CN.md#2026-11-27发布记录)。

双端使用 **Fabric Loader 0.18.4**、**Fabric API 0.141.6+1.21.11** 和同版 MobArena。不要混装协议 v4 的历史版本，也不需要 Paper、ProtocolLib、Fabled 或旧插件资源包。升级前备份世界和玩家存档，不把新存档交回旧版继续写入。

依赖下载、按键、OP 训练、配置与排障见 [Fabric 使用说明](fullmod/README.md)。本仓库为私有，下载需要有访问权的 GitHub 账号；不要把私有附件 URL 当作匿名资源分发地址。

## 阅读技能与修改文案

用浏览器直接打开 [fullmod/hero-guide.html](fullmod/hero-guide.html)。这是单文件只读图鉴，内嵌全英雄、状态与 2D 图标，可搜索、筛选、切换职业等级和技能阶数；**不包含模型、动画、演练或配置编辑**。旧 [editor.html](mob-core/src/main/resources/editor.html) 路径提供完全相同的内容。

[文案稿](docs/hero-copywriting.zh-CN.md)中的角色介绍和技能名称、简述、详述已回填到游戏资源、网页和本版产物，数值与 Buff/Debuff 名称保持不变。[文案工作流](docs/hero-copywriting-workflow.zh-CN.md)说明稳定 ID 导入、只读检查和持久覆盖；不要用 `export_hero_copy.mjs --force` 覆盖人工稿。

## 开发与换机

新会话在独立目录克隆 `main`，核对实际 HEAD、远端 SHA 和[发布记录](docs/progress.zh-CN.md#2026-11-27发布记录)。先读 [AGENTS.md](AGENTS.md)、[beta.10 交接](docs/skill-vfx-runtime.zh-CN.md)与 [v7 TODO](docs/todo/hero-redesign-v7.zh-CN.md)，再按 P0–P7 逐批开发；[v6 清单](docs/todo/hero-redesign-v6.zh-CN.md)保留已有实现与未验收边界。主干已包含源码、产物和设计资料，不要只复制 JAR 接续开发，也不要从 `master` 接续。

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
python3 art/build_native_skill_scenes.py --check
python3 package_playtest.py build/libs/mobarena-0.6.0-beta.10.jar
```

Windows 使用 `gradlew.bat` 和 `py`。已有克隆先检查未提交改动，再更新 `main`；换机前提交并推送功能分支，接续时核对远端 SHA。默认数据包、作者配方、美术与导出检查命令见[v6 交接文档](docs/skill-vfx-runtime.zh-CN.md#构建与验证)。

| 任务 | 文档入口 |
| --- | --- |
| 安装、控制模式、面板、训练 | [Fabric 使用说明](fullmod/README.md) |
| 扩展职业、技能、状态与原版函数 | [数据包作者指南](docs/datapack-fabric.zh-CN.md) |
| 骨骼动作、时装与 GPU 表现 | [动作与时装指南](docs/native-player-actions.zh-CN.md) · [美术配方](fullmod/art/README.md) |
| 文案回填与图鉴更新 | [文案工作流](docs/hero-copywriting-workflow.zh-CN.md) · [HTML 图鉴说明](docs/html-guide.zh-CN.md) |
| 当前实现、产物和剩余验收 | [逐技能 VFX 与资源 UI 交接](docs/skill-vfx-runtime.zh-CN.md) · [进度](docs/progress.zh-CN.md) |
| v6 人形时装、技能重做与参考资产 | [开发 TODO](docs/todo/hero-redesign-v6.zh-CN.md) |
| v7 第34英雄、怪物重制与战斗手感 | [分批 TODO](docs/todo/hero-redesign-v7.zh-CN.md) · [原稿与五个资料包](docs/design-bundles/v7/README.md) |

## 参考 Context

[Minecraft 高频战斗双方案](docs/context/tps-dual-scheme/README.md)保留全引擎 60Hz 与世界 20TPS + 独立 64Hz 战斗两份原稿、配图、图源及原 ZIP。状态为 **`CONTEXT_ONLY`**，仅供参考，未采纳、未验证、暂不列入待办；当前模组实现与产物不因资料归档而改变。[Context 索引](docs/context/README.md)

## 验证边界

beta.10 的定向构建、目录、几何与产物检查集中在[本批进度](docs/progress.zh-CN.md#fabric-060-beta10)和[静态报告](fullmod/dist/verification-0.6.0-beta.10.json)。本批未同步网页；既有图鉴保持只读技能说明。

**已知作者复现缺口：** 当前图像环境下 `hero_costumes.py --check` 对 `skeleton.png` 的严格像素复现失败，模型 JSON 与肖像仍完全一致。既有图片原样保留，不使用容差放过或重画资源；[具体证据与限制](docs/skill-vfx-runtime.zh-CN.md#构建与验证)单独记录，归档检查通过不代表全部作者检查通过。

**本版未运行单测、未启动 Minecraft 客户端或服务端、未设置 EULA、未部署。** 当前 Shader/Mixin 实际运行、全英雄实战、鼠标与 HUD 手感、多人性能和高延迟仍待实机验收。历史 0.4.x 截图与测试不能代替本版验证；预发布也不等于游戏验收通过。

## 历史资料

以下仅适用于历史路线，不与当前 Fabric 安装混用：

| 历史路线 | 保留入口 |
| --- | --- |
| Paper 1.21.11 / 原版客户端 | [安装与商店/时装操作](docs/operations.zh-CN.md) · [开发指南](docs/development.zh-CN.md) · [架构与产物交接](docs/handoff-basic-v3.zh-CN.md) |
| Paper 插件产物 | [0.9.0 安装归档](playtest/bundle-paper-1.21.11/README.md) · [历史职业手册](docs/roster-guide.md) |
| Fabric 早期版本 | [0.2.0 实机快照](docs/handoff-fabric-0.2.0.zh-CN.md) · [0.4.0 平台交接](docs/handoff-fabric-0.4.0.zh-CN.md) |
