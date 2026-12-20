# 从源码运行 MobArena

使用 **JDK 21、Python 3.11+** 和自带 Gradle Wrapper。首次构建需要下载 Minecraft 和 Fabric 依赖。设置 `JAVA_HOME` 后进入本目录。资源已随源码提供，启动无需 Blender 或额外资源包。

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

## 构建与回归

在本目录执行。Windows 将 `./gradlew` 换为 `.\gradlew.bat`，`python3` 换为 `py -3.11`。

```sh
python3 -B tools/sync_catalog.py
python3 -B tools/hero_balance.py
./gradlew clientClasses validateCatalog test remapJar auditMapPaths
python3 -B package_playtest.py build/libs/mobarena-0.21.0.jar --skip-checksums
python3 -B tools/check_release.py
```

`test` 同时运行战斗引擎和 Fabric 的测试。`auditMapPaths` 检查两张地图所有导航锚点对。发布时 `dist/` 只保留当前版 JAR 和 MRPACK，检查脚本核对内嵌模组、入口、混入类、地图和资源。

### 隔离实机回归

Windows 上使用已接受 EULA 的开发环境。临时客户端默认以 30% 主音量播放声音，设置只写入该次测试的目录。先运行上面的构建，并确认 Loom 已生成 `build/loom-cache/argFiles/runClient` 和 `runServer`。下面的用例在回环端口 25994 创建临时世界，运行名须未使用。双端结束后检查 `../target/v14/qa/<运行名>/checks.json`、日志与截图。

```powershell
py -3.11 -B tools/qa_v14/season.py season0210 --eula run/server/eula.txt
py -3.11 -B tools/qa_v14/run.py heroes0210 --eula run/server/eula.txt --heroes illusioner,bogged,parched,stray,creeper,charged_creeper,ender_dragon
py -3.11 -B tools/qa_v14/combat_probes.py probes0210 --eula run/server/eula.txt
```

第一条创建单人峡谷房，完成禁选、补齐九名人机，核对局前双技能选择与交换、符文、召唤师技能、时间推进比例、装备拖放和冷却、音效、升级、购买合成、三种分路任务和装备战斗效果。脚本在临时副本中注入测试条件，结果见 `season_checks.json`、`season_runes.png`、`season_gear.png` 和 `season_shop.png`。第二条逐个验证七名英雄的普攻和四个技能。第三条记录五档面板截图、资源恢复、冷却期间长按及末影龙切形前后的状态，结果见对应运行目录的 `probe_checks.json`。三次运行按顺序执行，共用同一测试端口。

## 常用入口

| 要修改的内容 | 入口 |
| --- | --- |
| 英雄、状态、数值 | [职业和状态目录](src/main/resources/data/mobarena/mobarena/)，执行逻辑在 `ArenaSkills`、`ArenaCombat`、[专属机制](src/main/java/dev/mobarena/fullmod/server/V19SignatureMechanics.java) |
| 角色视觉与施法动作 | [动作参数](src/main/resources/assets/mobarena/action_profiles/)、[客户端渲染](src/client/java/dev/mobarena/fullmod/visual/)、[素材工具](art/README.md)、[阶段与时序规范](../docs/design-bundles/skill-frame-guidelines/vfx-and-frame-timing-guidelines.zh-CN.md) |
| 俯视操作与界面 | `SkeletonClient`、`MobaPointer`、`CombatPanels`、`MatchHud`、`MatchBroadcast` |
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
