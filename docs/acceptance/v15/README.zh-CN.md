# 双地图、兵线与防御塔 · 0.15.0-alpha.2

当前版本见 [0.16.0-alpha.1 立体地形与俯视战斗](../v16/README.zh-CN.md)。下文的地图截图、4K 地表贴面和转换命令均对应旧版 [296528f](https://github.com/SmileSlight/minecraft-mob-arena/tree/296528f)。新版地图请按 v16 的流程生成，以免覆盖新地形和战术图。

2026-12-19 · Minecraft Java 1.21.11 · Java 21 · Fabric Loader 0.18.4 · Fabric API 0.141.6+1.21.11

[双端模组](https://github.com/SmileSlight/minecraft-mob-arena/blob/296528f/fullmod/dist/mobarena-0.15.0-alpha.2.jar) · [客户端整合包](https://github.com/SmileSlight/minecraft-mob-arena/blob/296528f/fullmod/dist/MobArena-Fabric-0.15.0-alpha.2.mrpack) · [跨电脑交接](../../agent-handoff.zh-CN.md)

## 怎么开局

用 2 号栏罗盘或 `/moba` 打开大厅。OP 在左侧选图后创建房间。单人测试可以勾选「电脑补位」，选好难度后点准备。两图都保留自选英雄、禁用、符文和人机暂停。深渊不强制随机英雄。

| 地图 | 裂晶峡谷 | 春日深渊 |
| --- | --- | --- |
| 建房 | `/moba create rift`，也是默认图 | `/moba create abyss` |
| 玩法 | 三路、河道、草丛、16 处野区营地 | 五人共推一座桥，无野区，近处共享经验和部分小兵金币 |
| 两队合计建筑 | 22 塔、6 兵营水晶、2 基地 | 8 塔、2 兵营水晶、2 基地 |
| 首波与间隔 | 65 秒起，每 30 秒 | 20 秒起，每 25 秒，隔波有炮车 |
| 首波兵数 | 36 | 12 |
| 可通行列 | 35,702 | 6,982 |

| [峡谷选图](rift_selection.png) | [深渊选图](abyss_selection.png) |
| --- | --- |
| ![峡谷中路](rift_mid.png) | ![桥上交战](abyss_march.png) |

更多实机画面见[蓝方泉水](rift_spawn.png)、[蛤蟆营地](rift_gromp.png)、[龙坑](rift_dragon.png)、[桥头基地](abyss_base.png)和[远景](abyss_remote.png)。

## 攻塔和野怪

- 小兵进入敌塔实际射程后，每个房间逻辑刻优先选取可攻击的塔。取消未出手的对人攻击，保留已经飞出的弹道。封印或被阻挡的塔仍会抑制追人，不允许隔墙或跳过前置建筑攻击。守卫塔范围相交时保持当前合法目标。
- 两张图的所有塔各有 5 层塔皮，金片显示剩余层数。每下降 20% 最大生命触发一次，按 80%、60%、40%、20%、0% 结算。每层外塔 125 金、二塔 75 金、高地塔和核心守卫塔 50 金，无时间截止。单击跨多层会合并到账，回复生命或重新加载锚点不会重复发钱。
- 小兵打掉塔皮也会触发分配。塔心水平 14 格内仍存活的进攻方英雄平分，含电脑，余数按距离从近到远发放。无人时该层消耗。使用局内金币，保留原有摧毁奖励。塔倒下时立即解除碰撞和目标锁定，客户端用 2.4 秒表现晶石开裂、塔身倾倒、碎石抛飞和尘雾消散，跟随房间暂停。
- 野怪血条按 12 种模型的轮廓和俯角计算高度。俯视时仅对己方可见的野怪前置绘制，在自身血条附近再错开。第一人称保留地形遮挡。

| 塔皮到账 | 防御塔倒塌 |
| --- | --- |
| ![塔皮到账](rift_payment1.png) | ![碎裂与倾倒](rift_collapse4.png) |
| ![狼群近身血条](rift_camp_wolves.png) | ![小龙血条](rift_camp_dragon.png) |

## 验收范围

- [双图开局与兵线](checks.json)和[边缘复查](recheck.json)来自 alpha.1 的独立客户端、专用服务器和存档副本。每局一个测试账号与 9 名人机，经过建房、禁用、选人、符文和开局。首轮峡谷迁移约 6.05 秒，深渊首次构建约 5.77 秒。共检查 2,632,500 个方块位置，未发现错位、缺口或通道阻挡。深渊第二波两队各出现一辆炮车，无野怪。
- [静态寻路](paths.json)覆盖两档净空半径下所有建筑及营地锚点之间的 5,380 条有向路径。逐格检查未发现孤立可走区。最终版通过 116 组 472 项自动化测试。Gradle 验证入口为 `compileJava compileClientJava validateCatalog test remapJar auditMapPaths`。
- [攻塔和野怪实测](siege.json)来自 alpha.2。测试把已有英雄目标的近战和远程兵移进敌塔范围，观察换目标、接近和自然攻击，再控制伤害逐档核对真实余额。实测两图各 6 兵都在下一逻辑刻改攻塔。外塔单层 125 金，一击两层 250 金，两人共享时分别获得 63 和 62 金。提前刷新史诗野怪和河蟹检查显示。使用测试专用传送及加速，未进行十真人全局及多人负载测试。测试探针未打进安装包。

[塔皮连破](rift_payment3.png) · [深渊倒塔](abyss_collapse5.png) · [大龙](rift_camp_baron.png) · [蛤蟆](rift_camp_gromp.png) · [近身错位复测](wolves.json)

## 从两份 GLB 复现

发行包包含处理过的体素和纹理，游玩或常规编译无需 Blender。若修改地形，把原文件 `5v5_game_map.glb` 和 `howling_abyss_spring_map_fan_art.glb` 放在同一目录。在仓库根目录用 Python 3.11 独立环境执行下面的命令。生成脚本会更新模组中的地图资源。

```powershell
py -3.11 -m venv target/v15/bpy
$python = "target/v15/bpy/Scripts/python.exe"
& $python -m pip install bpy==4.5.18 numpy==1.26.4 pillow==13.0.0 scipy==1.17.1 numba==0.68.1
& $python fullmod/tools/maps/extract.py "$env:USERPROFILE\Downloads" target/v15
& $python fullmod/tools/maps/raster.py target/v15 --scale 16
& $python fullmod/tools/maps/voxelize.py target/v15
& $python fullmod/tools/maps/surface.py target/v15
```

1. Blender 的 glTF 导入器读取世界变换、三角面、UV 和内嵌材质。直接投影网格，省去 OBJ 中转。峡谷旋转 180°，深渊转成对角线，蓝方位于左下，红方位于右上。
2. 按 225 × 225 列采样地面、墙体和桥下结构。`anchors.py` 定义泉水、商店、可摧毁建筑、野区和兵线。对战道路做了平整，压缩悬崖高差，保留方块侧壁，未追求每个模型面的等比例复刻。
3. `data/mobarena/maps/*.vox.gz` 储存列高、底面、材质、草丛、阻挡和锚点。客户端使用 4096 × 4096 顶面纹理及 1024 × 1024 地图预览。服务端分批布置真实方块。峡谷沿用旧图槽位，预检 v3、v4、v5 的旧地形，遇到不匹配的玩家建筑会停止覆盖。深渊另用独立槽位。
4. [用户提供的视频链接](https://www.bilibili.com/video/BV1f8411c7Bj)在本次访问中返回 HTTP 412。转换根据用户截图中的流程和实际附件完成。

## 素材署名

以下授权适用于对应的改编地图素材。请保留[随包署名](../../../fullmod/src/main/resources/MAP-CREDITS.txt)。两图均经过重新定向、缩放、采样、体素化、通道整平、建筑替换及小地图制作。

- 裂晶峡谷基于 [noyou](https://sketchfab.com/zsm123) 的 [5v5 game map](https://sketchfab.com/3d-models/5v5-game-map-24c2a1468ef44df0925b5c84fc7587c0)，采用 [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/)，**仅限非商用**。
- 春日深渊基于 [Uriel Esquivel Cobos](https://sketchfab.com/uresco) 的 [Howling Abyss Spring Map Fan Art](https://sketchfab.com/3d-models/howling-abyss-spring-map-fan-art-b5f723f78c7242bcafe1257dc4210f90)，采用 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。
