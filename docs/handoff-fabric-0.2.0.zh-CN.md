# Fabric 0.2.0 开发交接

**主线为双端 Fabric，游戏版本 1.21.11，JDK 21。** 骷髅是第一位可以从选角玩到满级的模组英雄。其余 25 位已录入模组数值表，后续逐个接入战斗逻辑、美术和实机验收。Paper 0.9.0 的历史发布包可用于比较此前的英雄设计。

## 换电脑继续

在已有克隆中切到 `main`，运行 `git pull --ff-only`。进入 `fullmod/`，用以下两个终端启动服务端与客户端。Windows 用 `py`，macOS/Linux 用 `python3`。首次启动需要联网获取依赖，服务端的 `--accept-eula` 表示你已同意 [Minecraft EULA](https://www.minecraft.net/eula)。

```sh
python3 play.py server --accept-eula --restore-checkpoint
```

```sh
python3 play.py client
```

开发角色 `ArenaTester` 会连到 `127.0.0.1:25566`。可选的世界快照来自 0.1.1 正常停止后的本地练习服，首次进入 0.2.0 时会迁移已有英雄。省略 `--restore-checkpoint` 可在新机器建全新角色；已有世界始终优先。快照通过解压和逐文件比对校验，包含世界、角色与物品。[快照清单](../fullmod/checkpoint/manifest.json)

| 产物 | 用途 |
| --- | --- |
| [双端模组 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-skeleton-0.2.0.jar) | 客户端和专用服安装同一个文件，配合 Fabric Loader 0.18.4 与 Fabric API 0.141.6+1.21.11。 |
| [启动器导入包](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.2.0.mrpack) | 导入支持 Modrinth 整合包的启动器，自动选择游戏、加载器与 API；内置的英雄模组与上面 JAR 字节相同。 |
| [SHA-256 清单](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/SHA256SUMS) | macOS 可在 `fullmod/dist` 下执行 `shasum -a 256 -c SHA256SUMS`。Windows 可用 `Get-FileHash` 核对。 |

重建时在 `fullmod/` 执行 `./gradlew build`（Windows 执行 `gradlew.bat build`）。通过后运行 `python3 package_playtest.py build/libs/mobarena-skeleton-0.2.0.jar` 一次生成两份产物和校验清单。模组版本号由 Gradle 填入发布元数据。

## 远程普攻

攻速单位为次／秒，距离单位为方块。参考版本为 Riot Data Dragon **16.23.1**。艾希为 0.658／600、凯特琳为 0.681／650，拉克丝为 0.669／550、阿狸为 0.668／550，卡尔萨斯为 0.625／450。长弓、弩手和法术弹体按 Minecraft 地形及走位距离分别调整。骷髅每级增加 0.025 攻速，18 级裸攻速为 1.425。[Riot 数据说明](https://developer.riotgames.com/docs/lol#data-dragon) · [参考版本的官方英雄数据](https://ddragon.leagueoflegends.com/cdn/16.23.1/data/en_US/champion.json)

| 英雄 | 一级攻速，旧 → 新 | 普攻射程，旧 → 新 |
| --- | ---: | ---: |
| 骷髅 | 1.65 → 1.00 | 9.33 → 12 |
| 流浪者 | 1.50 → 0.90 | 10.67 → 13 |
| 猪灵 | 1.50 → 1.02 | 8 → 11 |
| 凋零 | 1.55 → 0.91 | 8 → 11.5 |
| 守卫者 | 1.48 → 0.94 | 7.33 → 11 |
| 远古守卫者 | 1.20 → 0.80 | 7.67 → 10.5 |
| 烈焰人 | 1.40 → 0.86 | 6.67 → 10.5 |
| 恶魂 | 1.15 → 0.78 | 8 → 11.5 |

客户端和服务端共读 [Fabric 英雄表](../fullmod/src/main/resources/data/mobarena/hero_roster.json)。原职业目录已同步这 8 个普攻配置；18 个近战英雄的基础攻速、成长和射程保持原值。构建时会核对两份目录中全部英雄的普攻数据和被动 ID。

## 成长与训练

- 新角色 1 级有 1 点，四个主动技能都是 0 阶。按住 Ctrl 加对应数字键，自选 Q、W 或 E 起手。从未学习到满阶，Q/W/E 的四阶门槛为 1、3、5、7 级；R 为 6、9、12、15 级。暗色遮罩与锁标记未学，金色加号标记可学，亮格显示已学阶数。
- 一共可获得并消耗 16 个主动技能点，未花的点可以保留。16 级可学满四个主动，17、18 级继续成长基础属性。0.1.1 存档首次读取会保留合法投入、清理超额点数。旧 1 级免费起手会恢复为自由选择首个技能。
- 23 位英雄的被动在 1、6、11、16 级自动升阶；末影龙切相、坚守者听觉、蜘蛛攀墙保留单阶。骷髅在至少 7 格外普攻命中时回能 4／5／6／7，移速提高 10／12／15／18%，持续 1.5 秒，被动冷却 2 秒。
- OP 打开生存背包或创造背包的个人物品页，点击第一排前两格。**冷却沙漏**切换主动技能的冷却，仍校验能量、学习状态和目标。切回正常模式时，进入训练前仍在计时的冷却按实际经过时间恢复。**等级刻盘**切换满级满技能与 0 级；首次点击低等级角色会升至满级，点击已满级角色会降至 0 级。训练 0 级初始无点、无被动，取得 12 经验即可到 1 级。退出英雄或失去 OP 权限后恢复真实养成与暂存的两格原物。[实机背包](assets/fabric-0.2.0-inventory.png)

## 接手位置与已验证范围

| 要修改的内容 | 入口 |
| --- | --- |
| 全职业普攻、被动各阶参数 | [英雄表](../fullmod/src/main/resources/data/mobarena/hero_roster.json) 和 [HeroRoster](../fullmod/src/main/java/dev/mobarena/fullmod/HeroRoster.java) |
| 等级、主动学习与旧存档 | [Progression](../fullmod/src/main/java/dev/mobarena/fullmod/Progression.java)、[SkeletonProfile](../fullmod/src/main/java/dev/mobarena/fullmod/server/SkeletonProfile.java) |
| 服务端实战与 OP 训练 | [SkeletonCombat](../fullmod/src/main/java/dev/mobarena/fullmod/server/SkeletonCombat.java)、[OpTraining](../fullmod/src/main/java/dev/mobarena/fullmod/server/OpTraining.java) |
| 客户端锁定、加点、说明 | [客户端目录](../fullmod/src/client/java/dev/mobarena/fullmod/client)、[真实操作](../fullmod/README.md) |

Windows 图形客户端已检查普通与创造背包点击、0 级全锁、首学技能以及 18 级全技能显示。独立 Fabric 专用服验证了 11.7 格命中与 13.1 格落空、低级与满级被动、0 级自然击杀升 1、各阶门槛、16 级全满及 17／18 级基础属性成长。冷启动后训练状态仍有效；撤销 OP、退出和恢复被占背包格均通过。Gradle 构建含 [成长及名册回归测试](../fullmod/src/test/java/dev/mobarena/fullmod/ProgressionChecksTest.java)。

下一位英雄可以直接复用这套等级规则、名册与训练道具设计。还需要把骷髅专属的存档与战斗入口抽出英雄身份，再接入第二位英雄的真实技能、模型和选角。macOS 实机与多人团战性能仍待验证，连续升级使窗口关闭的排查按此前约定暂缓。
