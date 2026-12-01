# MobArena 跨 Agent 交接

更新于 2026-12-01。本项目把 Minecraft 生物做成可操作的 MOBA 英雄。当前开发的是 **Minecraft Java 1.21.11 的双端 Fabric 模组**。最新候选试玩产物为 **`0.10.0-alpha.8`**：在 `0.10.0-alpha.7`（全引擎分层 60Hz 底座 + P0 凋零骷髅/流浪者/蜘蛛三标杆实机验收通过）基础上，已按用户审阅确认的 Batch 1 参考总册 **1:1 完成第 1 批全部 6 位人形英雄（骷髅、僵尸、溺尸、僵尸猪灵、末影人、掠夺者）的模型自发光、17 骨骨骼步态、39 段动作 Clip、施法指示器与被动+QWER 五段特效实装**，双端编译、`validateCatalog` 与打包通过，待用户进服实机试玩验收后再推进 Batch 2 参考图。[0.10.0 架构与状态](design-bundles/v10-60hz-skeleton-moba/README.zh-CN.md) · [剩余 30 英雄参考总册（Batch 1 已实装）](design-bundles/v10-60hz-skeleton-moba/p1-hero-references.zh-CN.md) · [最新进度说明](progress.zh-CN.md)

| 接手时要找的东西 | 当前基线 |
| --- | --- |
| 源码仓库与开发分支 | `SmileSlight/minecraft-mob-arena`（`main` 与 `codex/v7-arena-geometry`）。[打开 main](https://github.com/SmileSlight/minecraft-mob-arena/tree/main) |
| 试玩版本 | **`0.10.0-alpha.8`**（全引擎分层 60Hz，`16.67ms/tick`），网络协议 v8，Java 21，Fabric Loader 0.18.4，Fabric API 0.141.6+1.21.11。双端安装同版 JAR。[构建配置](../fullmod/build.gradle) |
| 最近功能进展 | `0.10.0-alpha.8`：P1 Batch 1 六位人形英雄（`skeleton` / `zombie` / `drowned` / `zombified_piglin` / `enderman` / `pillager`）全链路骨骼、自发光、60Hz 步态、指示器与特效 1:1 实装（含掠夺者 Q 仅终点爆炸、末影人双视角幻影与友方零碰撞、僵尸猪灵 E 锁双腕）。 |
| 实际内容量 | **33 位可选英雄、195 条技能记录、92 个状态**。P0（3 位）已验收通过，P1 Batch 1（6 位）已实装待试玩验收；剩余 Batch 2–5（24 位）严格遵循「确认一批 → 实装测试一批」推进。[生产目录](../fullmod/src/main/resources/data/mobarena/mobarena/catalog/default.json) |
| 可直接交给试玩者 | [双端模组 JAR (0.10.0-alpha.8)](../fullmod/dist/mobarena-0.10.0-alpha.8.jar) · [客户端整合包 MRPACK (0.10.0-alpha.8)](../fullmod/dist/MobArena-Fabric-0.10.0-alpha.8.mrpack) · [30 英雄参考总册](design-bundles/v10-60hz-skeleton-moba/p1-hero-references.zh-CN.md) |

## 最近交给用户验收的内容

按标准窗口每页 8 位计算。窗口更矮时选角界面会重新分页，复现问题时直接记英雄名、技能槽和形态。

| 页 | 本批英雄 | 游戏截图 |
| --- | --- | --- |
| 第一页 | 蜜蜂、烈焰人、洞穴蜘蛛、闪电苦力怕、苦力怕、溺尸、远古守卫者、末影龙 | [第一页总览](acceptance/v9/two-roster-pages/in-game/page-1.jpg) |
| 第二页 | 末影人、恶魂、守卫者、铁傀儡、杀人兔、岩浆怪、变异巨尸、熊猫 | [第二页总览](acceptance/v9/two-roster-pages/in-game/page-2.jpg) |

- **实现覆盖 109 项。** 16 个普攻、64 个基础主动、5 个变招、24 个被动或关联触发。108 项有本轮独立动作配置，蜜蜂 R 沿用专用时间线。逐招表列稳定 ID、四段时序、时钟来源、输入缓冲、投影骨点和特效预算。[逐招表](acceptance/v9/two-roster-pages/skill-matrix.zh-CN.md)
- **实机拍到 69 个主动和变招。** 五阶训练角色施放，每招均保存服务器释放记录及观察端 Minecraft 画面。另有裸地与毒网上的洞蛛 W 对照。单张截图能证实那一帧的外观，整段动作流畅度、不同阶数及全体被动仍有各自的验证范围。例如溺尸 R 的连续伤害有服务器记录，单张图中后两跳的连线仍难辨认。[逐招图册](acceptance/v9/two-roster-pages/in-game/README.zh-CN.md) · [截图索引与时点](acceptance/v9/two-roster-pages/in-game/coverage.json)
- **关键时序有独立输入实测。** 最终构建中，蜜蜂 Q 第 2 tick 遭嘲讽时保留资源。溺尸 Q 第 8 tick 命中。溺尸 R 扣一次资源、播放一次出手，四段命中间隔 15 tick。闪电苦力怕 Q 按 Esc 后进正常冷却，目标保持满血。更早一轮另有蜜蜂 Q 接 W 的提前输入记录。[逐次输入与服务端事件](acceptance/v9/two-roster-pages/native-inputs/README.zh-CN.md)
- **等待用户实际判断的部分。** 重点是俯视时材质是否清楚、空放是否仍能看完整招、前后摇是否跟手、收招走位能否自然衔接。仓库已有的是实现、定向实测和照片。截至此交接尚无用户对前两页整体点头的记录。其余 17 位沿用各自已有实现，本轮四阶段逐招改造范围为前述 16 位。测试全程静音，听感未评。[十二项检查及边界](acceptance/v9/two-roster-pages/guideline-review.zh-CN.md)

## 已定的玩法和美术规则

| 主题 | 接手后应保留的行为 |
| --- | --- |
| 镜头与输入 | 俯视保留左、右侧观看，默认俯角 56°、独立 FOV 42°。用屏幕方向的 WASD 行走，移动转身，攻击朝目标出手。锁定镜头可用 Ctrl + 滚轮调距。League 模式使用 1–4 对应英雄的 Q/W/E/R，键盘 Q/E 是召唤师位，R/T/F/G/V/B 是六个装备位。默认控制模式的技能键为 2–5，V 切换俯视。 |
| 攻击与施法 | 普攻距离和攻速是英雄属性。俯视下主动点中射程内的单位后可以松开鼠标，随后按攻速继续攻击同一单位。走位、施法、目标失效或离开射程会中止。技能短按松开即放，按住看私有范围并手动瞄准。地面技悬停敌人时，预览与释放取脚下的同一有效落点。可选技能自动瞄准按敌方玩家优先于怪物选目标。 |
| 判定与视觉模型 | 在同一战斗层按水平面判定。受击、鼠标选中、单位互推各有独立半径。普攻按两圆边缘，点人技能默认按圆心距离，弹道与受击圆相交，地面区域用技能自己的形状规则。地形碰撞、楼层与视线另算。时装可以任意塑形。实体感网格只负责显示，能挡人或挡弹道的技能墙由服务端规则另行创建。[判定细则和楼梯边界](todo/v7-geometry-audit.zh-CN.md) |
| 成长与 HUD | 主动技能五阶，Ctrl + 对应键加点，未学习有锁，被动随角色养成。详细面板悬停看简述、Ctrl 看详细数据。技能图标用高清 2D，级数用图标下五格显示，右上角显示消耗。生命绿色，法力蓝、能量黄，怒气和温度有各自渐变。Buff 用图标、剩余时间和中文效果说明。头顶血条黑底短刻度，自己绿、友方蓝、敌方红，只有自己看精确血量。 |
| 特效与动作 | 每招按角色骨骼从合理部位发出，保留有材质的立体网格、光效和粒子三层。空放也要有可读的起手、主效和散去。用地面投影交代真实命中区，护盾按英雄机制做外形。1 tick = 50 ms，前摇、生效、硬直、可取消尾帧独立配置。蓄力、引导和延迟区域各自已有时钟，避免重复等待或重复扣费。声音调用有独立起手、命中与余音阶段。[制作准则及结构图](design-bundles/skill-frame-guidelines/vfx-and-frame-timing-guidelines.zh-CN.md) |
| 练习与战场 | OP 背包有冷却、资源和训练等级开关，方便重复复现。怪物死亡保留经验与英雄成长奖励，取消物品掉落。怪物尸体短留后沉降，玩家尸体保留到复活，二者无碰撞。战斗召唤物主动寻找敌方玩家，其次怪物。诱饵和假身按各自技能设计触发。[操作与 HUD](../fullmod/README.md) · [v9 试玩反馈清单](todo/playtest-feedback-v9.zh-CN.md) |
| 文案与表现 | 简述讲招式做什么，Ctrl 版补数值、控制、解除条件。用中文解释实际生效的机制，内部标签留在代码里。技能改动要同步简介、详细说明、状态词条和图标。时装参考用户给的三视图。改外形要同时看俯视剪影、正侧比例和动作中的骨点。[195 条文案对照](acceptance/v9/first-page/skill-copy.zh-CN.md) · [八套三视图改模](acceptance/v9/eight-costumes/README.zh-CN.md) |

下面几个英雄有专用规则，修改通用逻辑时可用它们复核。

- 蜜蜂 R「舍命护巢针」甩尾 180°，第 5 tick 五针出手并支付资源，接蜂巢地阵及友方护盾。第 8 tick 可接 W，第 11 tick 可接其他操作，第 18 tick 自然收招。用户指定这一招沿用重制版本。普通和闪电苦力怕 Q 满蓄 40 tick 自动引爆，Esc 或普攻取消也进正常冷却。普通 R 为十字、闪电 R 为斜 X，地面预警和服务器命中共用方向。[专项规格、图片与实测](acceptance/v9/bee-sting-and-creepers/README.zh-CN.md)
- 连续选点跳砸的是**变异巨尸 R**。普通僵尸 R 召唤防火尸潮。洞蛛 R 的网向指定方向慢慢推进，洞蛛 W 在自己的 E/R 网上有独立加速和足部亮丝。末影人的隐身保留自己和队友的可见性，敌方玩家及怪物丢失目标。末影龙有飞行和落地两套动作与变招，当前厚头、胸腔、后折翼以用户最后确认修改方向的参考图为依据。[v9 规则](todo/playtest-feedback-v9.zh-CN.md) · [洞蛛、龙与头顶血条](acceptance/v9/first-page/README.zh-CN.md) · [隐身敌我实测](acceptance/v8/alpha1/README.zh-CN.md)

## 改哪里

路径以仓库根目录为基准。本分支的 `AGENTS.md`、`docs/progress.zh-CN.md` 和模组 README 保留多代历史，先读顶部对应发行版，再按问题找代码。

| 工作 | 主要入口 |
| --- | --- |
| 名册、数值、技能文案 | [roster_v9.py](../fullmod/tools/roster_v9.py) 组合 v9 作者、文案覆盖、专用技能及时序。产出 [catalog/default.json](../fullmod/src/main/resources/data/mobarena/mobarena/catalog/default.json) 与各英雄资源。v8 原资料的 Markdown 和 JSON 互补，保留 5 阶，按原四档步长映射第 5 阶。[原资料包](design-bundles/v8/README.md) |
| 施法、普攻、资源和规则 | [ArenaSkills.java](../fullmod/src/main/java/dev/mobarena/fullmod/server/ArenaSkills.java)、[ArenaCombat.java](../fullmod/src/main/java/dev/mobarena/fullmod/server/ArenaCombat.java)、[CastRecovery.java](../fullmod/src/main/java/dev/mobarena/fullmod/server/CastRecovery.java)。服务器负责命中、资源、冷却、取消与生命周期。共享战斗契约和引擎在根目录 `mob-combat-api` 与 `mob-combat-engine`，由 Fabric 构建引入。 |
| 俯视操作、HUD、动作 | [SkeletonClient.java](../fullmod/src/client/java/dev/mobarena/fullmod/client/SkeletonClient.java) 是全英雄客户端入口。[MobaCamera.java](../fullmod/src/client/java/dev/mobarena/fullmod/client/MobaCamera.java) 控镜头，[CombatHud.java](../fullmod/src/client/java/dev/mobarena/fullmod/client/CombatHud.java) 绘制 HUD，[CastFrames.java](../fullmod/src/client/java/dev/mobarena/fullmod/client/CastFrames.java) 解析动作节奏。 |
| 技能时序、场景与时装 | [page_frame_profiles.py](../fullmod/tools/page_frame_profiles.py) 编前两页逐招时序。`fullmod/art/page_timing_fx_a.py` 至 `page_timing_fx_d.py` 编场景层。[build_native_skill_scenes.py](../fullmod/art/build_native_skill_scenes.py) 生成资源，[NativeSkillScenes.java](../fullmod/src/client/java/dev/mobarena/fullmod/visual/NativeSkillScenes.java) 绘制。[时装作者与原画位置](acceptance/v9/eight-costumes/README.zh-CN.md) |

## 换电脑构建与试玩

新检出可以直接用已提交的生产资源编译。以下是 Windows PowerShell 流程。在 macOS 上用 `./gradlew` 和 `python3` 替代 `.\gradlew.bat` 和 `py`。开发启动器依赖 JDK 21，首次运行会下载 Gradle 和 Minecraft/Fabric 依赖。

```powershell
git clone --branch codex/v7-arena-geometry https://github.com/SmileSlight/minecraft-mob-arena.git
cd minecraft-mob-arena/fullmod
.\gradlew.bat compileJava compileClientJava validateCatalog remapJar
```

仅在修改了对应作者后重新生成。名册先运行 `py tools/roster_v9.py --write`，场景随后运行 `py art/build_native_skill_scenes.py --skip-fingerprints`，再构建。发行打包使用 `py package_playtest.py build/libs/mobarena-0.9.0-alpha.6.jar --skip-checksums`，文件名随版本调整。根目录 Maven 与 `playtest/Start-*` 属于历史 Paper 路线。[Fabric 使用说明](../fullmod/README.md)

双端用两个终端，工作目录均为 `fullmod`。先将测试实例 `run/client/options.txt` 的 `soundCategory_master` 设为 `0.0`。用户已同意该测试服 EULA。新电脑首次恢复主练习场用第一条命令，看到服务端 `Done` 后运行第二条。以后沿用现有世界可直接运行 `py play.py server`。

```powershell
py play.py server --accept-eula --restore-checkpoint
py play.py client
```

- **开发练习场**为 `127.0.0.1:25566`，默认本地 OP 为 `ArenaTester`。`/mobarena kit` 给选角道具，`/mobarena select bee` 直选蜜蜂，`/mobarena leave` 退选。当前选角和退选是 OP 调试入口。普通玩家按解锁名单选角是早期玩法意向，正式流程仍待定义。[启动脚本](../fullmod/play.py) · [服务端命令](../fullmod/src/main/java/dev/mobarena/fullmod/server/ArenaServer.java)
- **用户自己在玩的世界**为独立的 `25568`，角色 `VictimB`。该世界用清单中的 `manualPlaytestCopy` 单独恢复。上述命令只恢复主练习场。仓库快照于 2026-11-28 18:35（UTC+8）用 alpha.4 保存，主服 74 个文件、人工副本 86 个。已有世界优先，快照之后的进度以本机世界为准。自动测试用独立副本和账号，保留人工角色的位置、养成与背包。生成或编译会改动正在使用的 Loom 类路径，先让相关客户端正常退出、服务端保存并正常停服。[双存档清单](../fullmod/checkpoint/manifest.json)
- **验收与发布**沿用用户要求的静音设置，跳过哈希审计，多人性能项经用户同意免测。此次授权是前两页技能定向验收。后续交付到同一 GitHub 开发分支，同时带源码、同版本 JAR/MRPACK、进展与实测边界。2026-11-29 交接时主工作树另有本地验收图注、覆盖记录、夹具归档及日志，属于单独变更。跨电脑复现用已提交基线。[进展与历次交付](progress.zh-CN.md)
