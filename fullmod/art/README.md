# Fabric 美术资源与预览

游戏直接加载 [assets/mobarena](../src/main/resources/assets/mobarena/) 下的成品。正常构建和试玩无需运行绘图脚本。角色技能与状态定义见 [data/mobarena/mobarena](../src/main/resources/data/mobarena/mobarena/)。

## 全英雄动作资源

0.24.0 的动作库由第一批 27 位、第二批 24 位和独立制作的掠夺者组成（0.24.0 对其中 35 位重构英雄完成了 Blender 4.5.18 LTS 重新烘焙与导出）。末影龙有两种形态，共计 53 套骨架、1,269 段动作、82,419 个源帧，采样率 40 FPS。掠夺者沿用[双手握弩姿势](motion_lab/Pillager.md)，游戏内换弹时下半身可继续播放移动动作。

| 游戏资源 | 用途 |
| --- | --- |
| [motion](../src/main/resources/assets/mobarena/motion/) 下的 53 份 `.mtn` | 骨骼层级、绑定姿势、动作与技能 ID、循环和接触帧、位移、旋转、缩放轨道 |
| 同目录下的 51 份 `.geo` | 人形、骑乘及其他生物的模型与武器。匹配到原始贴图的部件沿用原图集，补充部件使用 `textures/entity/motion/` 下的色板 |
| [末影龙专用网格](../src/main/resources/assets/mobarena/ender_dragon_shyvana.bin) | 两种形态共用 32 根模型骨骼和 22,858 个三角面。两张贴图位于 `textures/entity/costume/`，按形态选取 |
| [action_profiles](../src/main/resources/assets/mobarena/action_profiles/) | 52 份战斗时序配置，用于对齐普攻和技能发力。审阅室里的示意弹道和作用范围由游戏特效与战斗系统各自处理 |

### 重新导出

仅在改动姿势、骨骼或模型时执行。先安装 [Python 依赖](requirements.txt)，在仓库根目录操作。两条命令都从同一套最终动作 JSON 读取，建议先输出到下列临时目录核对。

```sh
python -B fullmod/art/motion_lab/runtime_tracks.py --output target/motionlab/export/motion
python -B fullmod/art/motion_lab/runtime_geometry.py --output target/motionlab/export
```

默认读取 `target/motionlab/` 下的 `batch1/final/`、`batch2/final/` 和 `pillager-v1/final/`。也可给两条命令同时加 `--input 路径`，指向直接存放 53 份 `<形态ID>.json` 的目录。轨道导出器写入 `motion/`，模型导出器在输出根目录下创建 `motion/` 与 `textures/entity/motion/`。确认模型、骨架和动作使用同一份数据后，将所需文件按相对路径同步到 `fullmod/src/main/resources/assets/mobarena/`，再执行[构建与回归](../README.md#构建与回归)。

**在新机器上重建源动作**　仓库随附运行资源和制作脚本。若本机没有上述最终 JSON，可在安装了 Pillow、NumPy 和 `bpy==4.5.18` 的 Python 3.11 环境中，依次生成三组输入。以下步骤会更新本地中间产物，已有手工调姿时请先另存。

```sh
python -B fullmod/art/motion_lab/batch1/build.py author
python -B fullmod/art/motion_lab/batch1/build.py bake
python -B fullmod/art/motion_lab/batch2/pipeline.py generate
python -B fullmod/art/motion_lab/batch2/pipeline.py _blend_worker
python -B fullmod/art/motion_lab/pillager_studio.py
python -B fullmod/art/motion_lab/pillager_studio.py blend
```

### 离线审阅

合并版入口为 `MobArena-Motion.html`，`Compare.html` 可切换英雄和形态，单人页支持逐帧调姿。网页、视频和 Blender 工程留在本地。若要把网页修改带到另一台机器，先导出动作与批注 JSON，并保留对应版本的最终动作数据。使用 [pose_to_blend.py](motion_lab/combined/pose_to_blend.py) 校验并生成独立的修改稿，确认后再导出游戏资源。文字批注不会改变角色动作。

新版末影龙按客户端网格的关节支点制作。两种形态各有 23 段动作，使用 `ender_dragon-client-v2` 姿势标识。旧版文字批注可沿用，旧姿势和固化记录保留在原存档中，避免把旧模型变换直接套到新骨架上。

## 技能与时装预览

以下命令在仓库根目录执行，使用 Python 3.11 或更新版本。建议在独立虚拟环境中安装依赖。

```sh
python -m pip install -r fullmod/art/requirements.txt
python -B fullmod/art/preview_native_scenes.py --tile-size 128 --supersample 1
python -B fullmod/art/compare_costume_views.py --styles blaze wither
python -B fullmod/art/v7_pillager_weapon.py --preview
python -B fullmod/tools/check_reference_costumes.py
```

- `target/art/native-scenes/` 存放逐英雄技能图、共享护盾和施盾者专属护盾。每格独立缩放，展示蓄势、预警、释放、弹道、持续区域和命中。静态图无法判断实际射程、遮挡、光照或打击时机。
- `target/art/costumes/` 存放时装三视图对照。省略 `--styles` 可查看全部八套参考图重制时装。
- `target/art/pillager-weapon.png` 展示掠夺者连弩。单独使用 `--preview` 保留正式资源。
- `check_reference_costumes.py` 核对骨骼、贴图、肖像和选人道具的关联。

## 维护范围

| 类型 | 入口及依赖 |
| --- | --- |
| 时装、骨骼与头像 | `hero_costumes.py`、`reference_*.py`、`retained_*_shapes.py` 和 `v14_{people,magic,wild}.py` 分组提供模型。末影龙双形态的审阅适配和接缝处理见 [dragon_review](motion_lab/dragon_review/)。 |
| 武器与动作 | [动作导出](#重新导出)使用新版骨架。基础资源工具包括 `retained_weapons.py`、`v7_pillager_weapon.py`、`v14_weapons.py` 和 [工具目录](../tools/) 下的 `build_v10_batch*`、`build_v14_clips.py`。保留根目录的武器绘图模块和动作配置。 |
| 技能与状态 | `vfx_*.py`、`page_timing_fx_*.py`、`v*_skill_scenes.py` 与 `v14_native_scenes.py` 提供各组场景。技能图标使用二维贴图（0.24.0 重构英雄 65 张 256px 图标见 `v24_skill_icons.py`）。状态图标见 `status_icons.py`。 |
| 大厅与对局界面 | `build_hub_*.py`、`build_match_art.py`、`BuildRune*.java`、`BuildShopArt.java` 和 `BuildStructureAtlas.java`。 |
| 双地图 | 地形转换、材质采样和小地图工具在 [tools/maps](../tools/maps/)。 |

带版本号的文件分属不同批次。部分作者脚本只认识自己的英雄子集，直接执行可能覆盖共享场景表、技能绑定或贴图。修改时先在隔离副本中生成，检查差异后仅合入目标资源。参考图位于 `docs/art-concepts/`、`docs/art-concepts-v7-monsters/` 和 `docs/design-bundles/`。保留其相对路径。

## 发行检查

在 [dist](../dist/) 只保留一对 JAR 和 MRPACK 后执行以下命令，也可以在脚本名后依次指定这两个文件的路径。

```sh
python -B fullmod/tools/check_release.py
```

默认核对 Gradle 版本、工作区资源、Java 21 类、入口、Mixin、英雄与技能场景、双地图和启动包内嵌 JAR。检查其他版本可加 `--artifacts-only` 跳过工作区比对。此工具不会启动 Minecraft。
