# 技能物品像素图 · 0.6.0

每个图标使用 32 × 32 像素画布。技能有独立的轮廓，职业共用一套材质色和浮雕边框。骷髅箭的骨面、末影龙的紫水晶、守卫者墙上的海晶砖与坚守者的幽匿纹路，均从 Java 版 1.21.4 的原版材质取样。[逐技能取材表](skill-texture-sources.json)

取材表中的每一项对应客户端 JAR 内的 `assets/minecraft/textures/<条目>.png`。合成器会从实体 UV 中裁出头部、调整物品剪影，或用方块表面的明暗给手绘形状着色。公共边框采样磨制深板岩，按职业色做出一像素浮雕。[构图与调色配方](../tools/build_skill_textures.py)

总览按职业分成 26 行，共 140 张图标，包括 26 个被动、104 个基础主动和 10 个变招。游戏和离线编辑器共用职业 ID 与技能 ID 查找同一张图标。新增职业的配方逐项指定取材和构图，可以单独调整一个变招的图形，再用下方命令重绘。[新增职业图标配方](../tools/roster_sprite_art.py)

## 重新渲染

在仓库根目录使用安装了 Pillow 的 Python 3，传入本机已安装的 Java 版 1.21.4 客户端 JAR。

```sh
python3 tools/build_skill_textures.py "/path/to/versions/1.21.4/1.21.4.jar"
```

脚本会校验 Mojang 发布的客户端 SHA-1 `a7e5a6024bfd3cd614625aa05629adf760020304`，将成品写入 `skill-pack/assets/mobarena/textures/item/skill/<职业>/<技能>.png`，并同步取材表。附加参数 `--sheet-font "/path/to/CJK-font.ttc"` 可以重新生成[技能图标总览](../docs/images/skill-icons.png)。[Mojang 版本清单](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json)

基于已提交的 PNG，在仓库根目录运行下列命令即可重新打包 1.21.4 资源、生成服务端技能索引，并同步离线图鉴。第一条命令会输出安装用的 SHA-1。

```sh
python3 tools/build_skill_pack.py
python3 tools/sync-editor-icons.py
```

资源包位于 `target/MobArena-SkillIcons-1.21.4.zip`，使用客户端资源格式 46。服务端的玩法数据包另由 `tools/build_datapack.py` 生成，使用数据格式 61。例如，`mobarena:skill/ender_dragon/landed_jaws` 是末影龙栖落 Q 的物品模型 ID。资源包内的 `assets/mobarena/items/` 定义将物品模型连接到 `models/item/` 和 `textures/item/` 下的相应文件。

## 倒计时与阶数

就绪时，游戏内物品使用原技能纹理和独立的阶数图层。首阶三个黑格，每次实际升阶后亮一个金格。冷却时切换到 `mobarena:hud/cooldown`，根据剩余秒数选择位数，逐位显示像素数字。输入来自 `minecraft:custom_model_data.floats`，依次为已升级次数、剩余秒、个/十/百/千/万位。单张物品可显示从 1 到 86400 的完整倒计时。资源包的层级和数字字形见 [HUD 素材构建脚本](../tools/skill_hud.py)。

## 生命与职业资源

个人生命与职业资源各占 81 × 9 个 GUI 像素，分别覆盖原版生命、饥饿所在位置。生命使用翠绿，法力使用蓝色，怒气使用橙红，能量使用金黄。亮色数字显示当前值和上限，生命后的加号合计护盾和伤害吸收。无职业时右侧显示实际饱食度，无资源职业显示空槽。骑乘时资源条移到坐骑生命的上方。

构建器生成刻度条、等宽数字、定位字形与对应字体；着色和位置均可在此调整。生命和饥饿原版精灵也会打包成条形分段，在其他界面占用动作栏时仍能读到原版状态。数字与填充由服务端发送给本人，头顶血量使用独立的无数字显示实体。[界面材质生成器](../tools/combat_hud_art.py) · [服务端位置与排版](../mob-core/src/main/java/dev/mobarena/core/CombatHudFont.java)
