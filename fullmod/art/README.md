# Fabric 美术资源与预览

游戏直接加载 [assets/mobarena](../src/main/resources/assets/mobarena/) 下的成品。正常构建和试玩无需运行绘图脚本。角色技能与状态定义见 [data/mobarena/mobarena](../src/main/resources/data/mobarena/mobarena/)。

## 离线预览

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
| 时装、骨骼与头像 | `hero_costumes.py`、`reference_*.py`、`retained_*_shapes.py` 和 `v14_{people,magic,wild}.py` 分组提供模型。末影龙使用 [鳞片和翼膜材质](materials/ender-dragon-scales-and-membrane.png)。 |
| 武器与动作 | `retained_weapons.py`、`v7_pillager_weapon.py`、`v14_weapons.py` 和 [工具目录](../tools/) 下的 `build_v10_batch*`、`build_v14_clips.py`。保留根目录的武器绘图模块和动作配置。 |
| 技能与状态 | `vfx_*.py`、`page_timing_fx_*.py`、`v*_skill_scenes.py` 与 `v14_native_scenes.py` 提供各组场景。技能图标使用二维贴图。状态图标见 `status_icons.py`。 |
| 大厅与对局界面 | `build_hub_*.py`、`build_match_art.py`、`BuildRune*.java`、`BuildShopArt.java` 和 `BuildStructureAtlas.java`。 |
| 双地图 | 地形转换、材质采样和小地图工具在 [tools/maps](../tools/maps/)。 |

带版本号的文件分属不同批次。部分作者脚本只认识自己的英雄子集，直接执行可能覆盖共享场景表、技能绑定或贴图。修改时先在隔离副本中生成，检查差异后仅合入目标资源。参考图位于 `docs/art-concepts/`、`docs/art-concepts-v7-monsters/` 和 `docs/design-bundles/`。保留其相对路径。

## 发行检查

在 [dist](../dist/) 只保留一对 JAR 和 MRPACK 后执行以下命令，也可以在脚本名后依次指定这两个文件的路径。

```sh
python -B fullmod/tools/check_release.py
```

默认核对 Gradle 版本、工作区资源、Java 21 类、入口、Mixin、英雄与技能场景、双地图和启动包内嵌 JAR。检查其他版本可加 `--artifacts-only` 跳过工作区比对。此工具不会启动 Minecraft。
