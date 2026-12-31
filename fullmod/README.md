# 从源码运行 MobArena

0.24.0 使用 **JDK 21、Python 3.11+** 和自带 Gradle Wrapper。首次构建需要下载 Minecraft 和 Fabric 依赖。设置 `JAVA_HOME` 后进入本目录。资源已随源码提供，启动无需 Blender 或额外资源包。首次安装建议双端使用同一份模组，升级时保留原世界和玩家设置。

本版继续使用 v9 网络协议。服务端使用完整技能目录判定伤害，通过 `ArenaCatalog.Snapshot.wireJson()` 下发展示目录，兼容上一批带右键落点提示的客户端。新版客户端用 `CatalogV9.restore` 还原独立流血和命中前提，再校验整份目录。新增结算字段时请同时运行 `CatalogSyncTest` 和旧包目录加载检查。

## 本机双端

阅读并同意 [Minecraft EULA](https://www.minecraft.net/eula) 后，在两个终端分别执行以下命令。服务端首次启动带上 `--accept-eula`，后续运行可以省略。等服务端输出 `Done` 再启动客户端。

| 系统 | 终端一 | 终端二 |
| --- | --- | --- |
| Windows | `py -3.11 play.py server --accept-eula` | `py -3.11 play.py client` |
| macOS / Linux | `python3 play.py server --accept-eula` | `python3 play.py client` |

开发服只绑定 `127.0.0.1:25566`。开发客户端使用本地测试身份并自动连接。启动和重启会沿用游戏内的音量设置。英雄音效受「主音量」和「玩家」分类控制。启动脚本使用离线身份并授予本机测试角色 OP，不要把这个实例暴露在公网。退出时先关闭客户端，再在服务端控制台输入 `stop`，等待世界保存完成。

- 世界位于 `run/server/skeleton-practice/`，客户端设置在 `run/client/`。两端运行数据均不随源码分发。
- 首次运行会生成新世界。迁移时先正常停服，把自己的世界完整复制到新机器空目录。已有本地备份清单 `checkpoint/manifest.json` 及配套 ZIP 时也可用 `play.py server --restore-checkpoint`，只向空目录恢复。
- 服务端目标为 **60 TPS**，默认每 tick 约 16.7 毫秒。英雄战斗跟随引擎时钟。房间、大厅、兵线、野区、经济、视野、人机决策和部分世界维护按 20 Hz 更新。召唤师引导与状态用引擎 tick 记录到期时刻，在房间更新时结算。引擎读取 JVM 属性 `-Dmobarena.tps=60`，接受 20–120，修改时保持双端一致。

## 动画与战斗

- [动作资源](src/main/resources/assets/mobarena/motion/) 随模组分发，覆盖 52 位英雄和 53 套骨架。末影龙的翱翔与栖落共用三角网格，分别读取 `ender_dragon.mtn` 和 `ender_dragon_grounded.mtn`。源动画采样率为 40 FPS，客户端在关键帧之间插值，服务器仍按战斗时钟结算。
- 本机在训练场使用 `/heromotion` 列出当前形态的片段，`/heromotion <动作 ID>` 播放一次，`/heromotion stop` 结束。预览不修改服务器状态，实战禁用，切换英雄与世界时清空。
- 调整动作选择时查看客户端的 `MotionLocomotion` 和 `MotionActions`。调整姿势或服装时查看 `MotionLibrary`、`MotionGeometry` 和[动作导出流程](art/README.md#全英雄动作资源)。角色移速分档由 `HeroMovementSpeed` 和 `HeroGait` 处理。
- 调整技能时机时核对 [action_profiles](src/main/resources/assets/mobarena/action_profiles/) 中的发力、可接招和结束时间，再检查服务端施法、命中和位移规则。游戏按事件触发动作，审阅室的片段时长不能直接用作技能冷却或控制时长。

## 构建与回归

在本目录执行。Windows 将 `./gradlew` 换为 `.\gradlew.bat`，`python3` 换为 `py -3.11`。

```sh
python3 -B art/status_icons.py --check
python3 -B art/v24_skill_icons.py --check
python3 -B tools/sync_catalog.py
python3 -B tools/hero_balance.py
./gradlew clientClasses validateCatalog test remapJar auditMapPaths
python3 -B package_playtest.py build/libs/mobarena-0.24.0.jar --skip-checksums
python3 -B tools/check_release.py
```

`test` 同时运行战斗引擎和 Fabric 的测试。`auditMapPaths` 检查两张地图所有导航锚点对。发布时 `dist/` 只保留当前版 JAR 和 MRPACK。检查脚本核对内嵌模组、入口、混入类、地图和资源。发布前请在干净检出目录运行发行检查，确保包内 JSON 与 Git 检出的 LF 换行一致。详见[当前发行包核对](../docs/progress.zh-CN.md#当前发行包核对)和[接续实机验收](../docs/progress.zh-CN.md#0240-接续实机验收建议)。

### 训练与近战回归

在 `fullmod` 目录运行以下命令，单独验证原地切换、训练靶运动、面板布局和贴身命中。

```sh
./gradlew test --tests '*HubTrainingSwitchTest' --tests '*TrainingPatrolTest' --tests '*ClientRosterExpansionTest' --tests '*MeleeContactTest' --tests '*MagmaSplashGeometryTest' --tests '*EdgeSweepGeometryTest'
```

实机检查时，离开训练场出生点后切换英雄再切回，核对位置、朝向、加点和冷却。连续攻击疾行靶，展开面板后确认战报没有遮挡选角。再用凋零骷髅 1 技能分别站定、背对目标和边走边出手，比较贴身、外圈及范围外目标的伤害与破甲。

### 隔离实机回归

Windows 上使用已接受 EULA 的开发环境。临时客户端默认以 30% 主音量播放声音，设置只写入该次测试的目录。先运行上面的构建，并确认 Loom 已生成 `build/loom-cache/argFiles/runClient` 和 `runServer`。下面的用例在回环端口 25994 创建临时世界，运行名须未使用。双端结束后检查 `../target/v14/qa/<运行名>/checks.json`、日志与截图。

```powershell
py -3.11 -B tools/qa_v14/season.py season0221 --eula run/server/eula.txt
py -3.11 -B tools/qa_v14/run.py heroes0221 --eula run/server/eula.txt --heroes illusioner,bogged,parched,stray,creeper,charged_creeper,ender_dragon
py -3.11 -B tools/qa_v14/combat_probes.py probes0221 --eula run/server/eula.txt
py -3.11 -B tools/qa_v14/creeper_match.py creeper0221 --eula run/server/eula.txt
```

四个用例共用一个测试端口，请按顺序运行。脚本只在临时副本中注入测试条件。

| 脚本 | 检查内容 |
| --- | --- |
| `season.py` | 单人峡谷房补齐九名人机，检查禁选、召唤师技能、符文、时钟、装备调整、经济和分路任务。查看 `season_checks.json` 与同目录截图 |
| `run.py` | 逐个验证所选七名英雄的普攻和四个技能 |
| `combat_probes.py` | 面板缩放、资源恢复、冷却期间长按和末影龙切形。查看 `probe_checks.json` |
| `creeper_match.py` | 苦力怕潜伏移动、假身、状态悬停、读条、音效、死亡观战和复活。查看 `creeper_checks.json` |

## 常用入口

| 要修改的内容 | 入口 |
| --- | --- |
| 英雄、状态、数值 | [职业和状态目录](src/main/resources/data/mobarena/mobarena/)，执行逻辑在 `ArenaSkills`、`ArenaCombat`、[Engine V2 专属机制](src/main/java/dev/mobarena/fullmod/server/EngineV2Mechanics.java)、[V19 专属机制](src/main/java/dev/mobarena/fullmod/server/V19SignatureMechanics.java) |
| 角色视觉与施法动作 | [动作参数](src/main/resources/assets/mobarena/action_profiles/)、[客户端渲染](src/client/java/dev/mobarena/fullmod/visual/)、[素材工具](art/README.md)、[阶段与时序规范](../docs/design-bundles/skill-frame-guidelines/vfx-and-frame-timing-guidelines.zh-CN.md) |
| 俯视操作与界面 | `SkeletonClient`、`MobaPointer`、`CombatPanels`、`MatchHud`、`MatchBroadcast` |
| 原地切换英雄与移动靶 | `TrainingHeroPanel`、`HubTraining`、`HeroProfile.switchInCourt`、`TrainingPatrol`、`TrainingDummy` |
| 贴身范围与出手时机 | `PlanarGeometry`、`SkillShapeGeometry`、`ArenaFields`、`ArenaSkills`、`ClientRegions`、`GroundSkillGuide` |
| 对局、兵线与奖励 | `MatchRoom`、`MatchUnits`、`MatchJungle`、`SeasonRewards`、`TowerPlating`、`LaneQuest` |
| 召唤师技能 | `SummonerBook`、`SummonerRuntime`、`SummonerTargets`、`SummonerTimers`、`BattleLoadout`、`SummonerHud`、`MatchBotSummoners` |
| 符文与模板 | `RuneBook`、`RuneTemplates`、`MatchRunes`、`RuneEffects`、五系对应的 `GearEffect`、`ConsumableRunes`、`RunePanel`、`RuneAtlas` |
| 商店与装备 | `MatchItems`、`SeasonItems`、`MatchBuilds`、`MatchEconomy`、`Gear`、`SeasonGear`、各分类的 `GearEffect` 实现、`MatchShopScreen` |
| 动作声音 | `CombatSounds`、`ArenaSkills`、`ArenaServer` 和 [声音事件表](src/main/resources/assets/mobarena/sounds.json)，音频统一放在相邻的 `sounds/hero/` 下 |
| 大厅与跑酷 | `HubServer`、`HubLanding`、`HubLaunchPads`、`HubParkour`、`ParkourCourse`、`ParkourIslands` |

修改职业或状态后运行 `python3 -B tools/sync_catalog.py --write` 更新内置目录、[技能表](../docs/heroes/skills.zh-CN.md)和[成长表](../docs/heroes/levels.zh-CN.md)。[打法与应对](../docs/heroes/kits.zh-CN.md)需同步编辑。`hero_balance.py` 默认使用仓库内的统计做只读核对，调整基础属性时同步维护脚本中的定位与距离参数。

## 地图维护

[地图工具](tools/maps/)仅用于重做地形。原始文件和中间产物请放在仓库外。两张 GLB 的来源及使用条件见 [MAP-CREDITS](src/main/resources/MAP-CREDITS.txt)。

1. 在配有 Blender 4.5 Python 模块 `bpy` 的环境中执行 `extract.py <GLB目录> <工作目录>`，随后用 `raster.py <工作目录>` 生成采样数据。
2. 栅格工具使用 NumPy、SciPy、Numba 和 Pillow。峡谷另需用装有 nbtlib 的独立环境运行 `anvil.py <本地世界ZIP> <方块目录>`。
3. `voxelize.py` 处理深渊体素，`blocks.py <工作目录> --source <方块目录>` 烘焙两张地图，`surface.py` 生成表面资源。会改写运行资源，完成后复测导航、地形、塔基、野区和小地图。保留用于旧世界迁移的 `rift_v6.vox.gz`。
