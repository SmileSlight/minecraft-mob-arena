# 立体地形与俯视战斗 · 0.16.0-alpha.1

2026-12-19 · Minecraft Java 1.21.11 · Java 21 · Fabric Loader 0.18.4 · Fabric API 0.141.6+1.21.11

[双端模组](https://github.com/SmileSlight/minecraft-mob-arena/blob/78bef9a/fullmod/dist/mobarena-0.16.0-alpha.1.jar) · [客户端整合包](https://github.com/SmileSlight/minecraft-mob-arena/blob/78bef9a/fullmod/dist/MobArena-Fabric-0.16.0-alpha.1.mrpack) · [跨电脑交接](../../agent-handoff.zh-CN.md) · [上版双地图](../v15/README.zh-CN.md)

## 进入对局

客户端和服务端均使用本版模组。用 2 号栏罗盘或 `/moba` 打开对战大厅。OP 可以选图建房，单人试玩勾选「电脑补位」并点准备，完成禁用、选人及符文配置后开战。

| 玩法 | 建房命令 | 地图变化 |
| --- | --- | --- |
| 裂晶峡谷 · 三路 5v5 | `/moba create rift` 或 `/moba create` | 参照所提供的 Minecraft 存档重建道路、河道、树丛和 16 处野区营地，再用 GLB 补足山脊。选图预览与小地图共用[新版战术图](../../../fullmod/src/main/resources/assets/mobarena/textures/gui/maps/rift.png)。 |
| 春日深渊 · 单路 5v5 | `/moba create abyss` | 双方沿中路推塔，保留自选英雄，无野区。桥面下新增拱洞和桥墩，桥两侧保留树木和灯饰。 |

两图均移除 4K 地表贴面。近处的道路、崖壁和桥体由服务端分批放置实际方块。战斗面经过整平，陡坡和树冠集中在不可通行区。以下截图来自本版隔离客户端，部分镜头为展示地形关闭了界面并调整视角。

![裂晶峡谷中路与两侧山林](rift_above.png)

| 峡谷中路与河岸 | 蓝增益营地 |
| --- | --- |
| ![河道和中路交汇处](rift_river.png) | ![蓝增益野怪和溪流](rift_westblue_wild.png) |
| **深渊桥面和塔身** | **桥下拱洞和石壁** |
| ![春日深渊桥面](abyss_spire.png) | ![春日深渊侧面](abyss_sidewall.png) |

## 俯视战斗怎么试

1. **走位与普攻。** 按住移动键时左键点敌人不会起手。停步点选后，前摇期间移动可取消这次出手。出手后有短暂的强制后摇，结束后可走位取消余下动作。已经飞出的弹道保留。
2. **施法后续攻。** 停步左键点选射程内的敌人，再释放技能。施法结束后仍能攻击原目标时，英雄继续普攻。主动移动、目标离开射程或失去可选状态都会解除锁定，英雄不会自行寻找下一个目标。
3. **掠夺者持弩。** 近看待机、瞄准和后坐。握把跟随手腕，弩口特效与武器共用同一套位置和朝向。观察第四发强化射击后能否正常收手。
4. **英雄光照。** 在同一位置比较白天和夜晚。环境仍随昼夜变化，角色和手中武器在夜里保持可辨识。

| 掠夺者握姿 | 贴墙时的英雄和血条 |
| --- | --- |
| ![掠夺者侧面持弩](rift_pillager_profile.png) | ![树冠近处保留英雄视线](rift_wall.png) |
| **红方视角的友方塔与小地图** | **回城引导末段** |
| ![英雄经过中路防御塔](rift_redwalk3.png) | ![回城时角色和血条一起上浮](rift_recall_lift.png) |

锁定镜头下，闪现可选迷雾中的地面，点到墙体后半段时会尝试在墙后寻找合法落点。锁定敌方单位仍需视野。镜头平滑跟随位移，贴墙时局部让出英雄和头顶血条的视线。小地图按观察者显示己方蓝、敌方红、自己绿。点「回城」引导 8 秒，再次触发、移动或受伤会打断。成功后在己方泉水播放到达特效。

## 存档迁移与验收

升级前先备份世界。布图时服务端检查地图角落的标记，再逐列比对新旧方块。峡谷兼容布局 v3 至 v6，深渊兼容原 v7 高度图。写入时会复查，遇到无法识别的方块会停止布图并报告坐标。请保留 `rift_v6.vox.gz`，它用于识别旧峡谷。

[第四轮双端报告](checks.json)使用 0.15.0-alpha.2 的隔离存档副本。两图各由一个测试账号和九名人机完成开局，退出后均清空房间，再通过命令建房和加入，复用原场地。以下用时是这次测试的记录。

| 项目 | 裂晶峡谷 | 春日深渊 |
| --- | ---: | ---: |
| 布局变化 | v6 → v8 | v7 高度图 → v7 立体桥 |
| 首次迁移 / 再次开局 | 5.61 秒 / 2.62 秒 | 12.50 秒 / 2.61 秒 |
| 重绘列数 | 50,565 | 50,567 |
| 检查方块位置 | 860,625 | 1,771,875 |
| 非空气方块 / 材质种数 | 208,638 / 69 | 305,625 / 53 |
| 可通行列 | 31,992 | 6,982 |
| 错位 / 缺口 / 通道阻挡 | 0 / 0 / 0 | 0 / 0 / 0 |

**双端实测。** 客户端分辨率为 1920 × 1080。下列数据均可在报告的对应字段复核。

- `towerPan` 和 `wallCheck` 记录了 7 帧移动中的塔条，最大定位偏差 0.52 像素。红方视角中己方 11 座塔为蓝，敌方 11 座为红。两图贴墙采样时镜头距离均保持 24 格。
- `blindFlash` 记录了一次向迷雾地面闪现，跨过 3 列实墙，位移 5 格，落点误差为 0。跟随镜头记录到 8 帧中间位置，高度不变。
- `recallCheck` 记录了距泉水 97 格的一次完整回城，落点误差为 0。[血条逐帧测量](rift_recall_bar.json)显示引导末段血条比待机时上移 57 像素，到达后回到原高度。
- `pillagerAttack` 在蓝增益营地验证移动中点选及前摇取消，两次均未扣弹或造成伤害。停步出手后穿插技能，对同一野怪再射 3 轮。`attackRecovery` 的 42 次采样均记录到服务端后摇移动限制。
- `gunGeometry` 的 79 次采样中，握把和手腕的最大间距为 0，13 次攻击采样的弩口朝向均与瞄准方向一致。`lighting` 在同一机位测得夜间与日间的亮度比，地形为 29.5%，角色躯体为 91.3%，武器为 100.5%。

**自动化验证。** 双端编译、目录校验、测试、重映射打包和静态寻路均通过。目录含 52 位英雄、290 条技能记录和 89 个状态。JUnit 报告共 127 组 519 项，失败、错误及跳过均为 0。[寻路报告](paths.json)覆盖两档净空半径，峡谷 50 个锚点、深渊 16 个锚点，共 5,380 条有向路径。

**覆盖边界。** 本轮实机迁移源为峡谷 v6 和深渊 v7。使用测试专用镜头、定位和时间加速，战斗细节以掠夺者为样本。尚未逐英雄验证走位手感、遍历全部穿墙落点或完成十名真人的整局与负载测试。

## 复现地图和构建

日常编译直接使用仓库内已生成的地图。用 Java 21 在 `fullmod` 下运行以下命令。

```powershell
.\gradlew.bat compileJava compileClientJava validateCatalog test remapJar auditMapPaths
```

仅在重做地图时需要 Blender 的 Python 模块。将 `5v5_game_map.glb`、`howling_abyss_spring_map_fan_art.glb` 和 `summoners-rift-1-16.zip` 放在同一目录，确保压缩包根目录下有 `region/`。在仓库根目录执行以下命令，按实际路径修改 `$source`。这些命令会更新模组的地图资源。

```powershell
$source = "$env:USERPROFILE\Downloads"
py -3.11 -m venv target/v15/bpy
$python = "target/v15/bpy/Scripts/python.exe"
& $python -m pip install bpy==4.5.18 numpy==1.26.4 pillow==13.0.0 scipy==1.17.1 numba==0.68.1 nbtlib==2.0.4
& $python fullmod/tools/maps/extract.py $source target/v15
& $python fullmod/tools/maps/raster.py target/v15 --scale 16
& $python fullmod/tools/maps/voxelize.py target/v15
& $python fullmod/tools/maps/surface.py target/v15
& $python fullmod/tools/maps/anvil.py "$source\summoners-rift-1-16.zip" target/v16/source
& $python fullmod/tools/maps/blocks.py target/v15 --source target/v16/source
```

1. `extract.py` 用 Blender 提取两图的网格、UV 和贴图。`raster.py` 将两图按地面坐标投影到栅格。
2. `voxelize.py` 和 `surface.py` 现在只生成深渊的通行数据和预览。峡谷另由 `anvil.py` 读取存档地形，不导入原存档实体或脚本。
3. `blocks.py` 调用 `classic.py` 生成峡谷布局，并为两图铺设多层方块。它还会调用 `tactical.py`，按最终峡谷方块和战术坐标生成小地图。两图各有一份 `*.vox.gz` 用于通行和战术坐标，另有 `*.blocks.gz` 存储逐层方块。生成后重新运行上方 Gradle 验证命令。

## 素材署名

两份 GLB 均经过重定向、缩放、采样、体素化、道路整平、地形调整、建筑替换及小地图制作。请保留[随包署名](../../../fullmod/src/main/resources/MAP-CREDITS.txt)。各项许可只适用于对应素材。

- 裂晶峡谷使用 [noyou](https://sketchfab.com/zsm123) 的 [5v5 game map](https://sketchfab.com/3d-models/5v5-game-map-24c2a1468ef44df0925b5c84fc7587c0)，许可为 [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/)，**仅限非商用**。
- 裂晶峡谷另参考所提供的 `summoners-rift-1-16.zip`，使用其中三路、林地、河道和石砌地形的数据。尚未确认该存档的单独再分发许可，GLB 的许可不覆盖该存档。发行包未附原始存档。
- 春日深渊使用 [Uriel Esquivel Cobos](https://sketchfab.com/uresco) 的 [Howling Abyss Spring Map Fan Art](https://sketchfab.com/3d-models/howling-abyss-spring-map-fan-art-b5f723f78c7242bcafe1257dc4210f90)，改编地图素材采用 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。
