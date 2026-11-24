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

## 公共施法模型

104 个基础主动和 10 个变招从职业、技能 ID 查找美术配置。每个职业使用一张 32 × 32 的四区图集，分别绘制主体、亮边、束带和发光嵌件。美术表里的 `item` 是未加载资源包时客户端显示的原版物品，`skills` 将每招绑定到几何模板。构建脚本会核对全部可施放技能，漏配或引用未知模板会中止打包。[技能绑定与配色](../mob-core/src/main/resources/cast-models.json) · [图集和几何模板](../tools/cast_model_art.py)

本轮为骷髅专用骨镖/骨桩以外的 112 个主动或变招增加了各自的语义轮廓：龙翼与双颚、三首凋零、守卫者眼球、幽匿肋骨、蜂巢、毒囊、锤砧与竹林等不再只是通用网格换色。`profiles` 指定整体动作与视觉倍率，`bounds` 记录精确原始包围盒用于客户端剔除；技能真实范围仍由战斗引擎决定。[全职业施法实体美术 v2](../docs/cast-art-v2.zh-CN.md) · [语义网格配方](../tools/cast_motifs.py)

每个模型以 `(8,8,8)` 为展示实体的中心。骷髅 Q 由带束带的两支弯骨组成，绕飞行中心旋转。R 的单个模板包含七根骨桩，第二组转过半个桩距，形成十四根高低交错的围栏。两组使用客户端插值先后升起，技能结束时收回。要调整桩圈半径或骨镖折返点，编辑职业的区域与路径参数；要调整骨节、刀尖或纹理，修改几何模板或职业图集，然后重新生成资源包。[展示生命周期](../mob-core/src/main/java/dev/mobarena/core/CastVisuals.java)

恶魂的泣弹、假弹和三连发共用燃烧弹体，史莱姆的跳弹、拾取胶团和弹床各有轮廓。数据包召唤时将 `minecraft:custom_model_data.strings` 写入机关自身携带的物品，几何模型随实际机关反弹、被拾取或消失。美术表的 `objects` 列出每个机关模型使用的原版物品。载入配套资源包后，客户端从同一物品选择职业模型。[恶魂召唤函数](../datapack/data/mobarena/function/skills/ghast/) · [史莱姆召唤函数](../datapack/data/mobarena/function/skills/slime/)

## 倒计时与阶数

就绪时，游戏内物品使用原技能纹理和独立的阶数图层。首阶三个黑格，每次实际升阶后亮一个金格。冷却时切换到 `mobarena:hud/cooldown`，根据剩余秒数选择位数，逐位显示像素数字。第一、第三人称的左右手按 `custom_model_data.strings[0]` 选择本职业武器，`strings[1]` 记录普通、出手、强化和强化出手四种状态。26 个职业各有立体几何。出手时纹理快速扫光，强化期间符文沿武器流动；技能卡手持复用同一武器和状态。几何、握姿和动态纹理见[武器构建器](../tools/weapon_art.py)。物品栏继续显示技能图标。未装资源包时用原版武器模型和各技能的文字说明。冷却与阶数输入来自 `minecraft:custom_model_data.floats`，依次为已升级次数、剩余秒、个/十/百/千/万位。单张物品可显示从 1 到 86400 的完整倒计时。资源包的层级和数字字形见 [HUD 素材构建脚本](../tools/skill_hud.py)。

![26 个职业的立体武器默认形态](../docs/images/hero-weapons.png)

## 生命与职业资源

个人生命与职业资源各占 81 × 9 个 GUI 像素，分别覆盖原版生命、饥饿所在位置。生命使用翠绿，法力使用蓝色，怒气使用橙红，能量使用金黄。亮色数字显示当前值和上限，生命后的白色加号显示原版伤害吸收。生命条上方另列蓝、灰、金色职业护盾，金盾附带剩余受击次数。无职业时右侧显示实际饱食度，无资源职业显示空槽。骑乘时资源条移到坐骑生命的上方。

构建器生成刻度条、等宽数字、定位字形与对应字体；着色和位置均可在此调整。生命和饥饿原版精灵也会打包成条形分段，在其他界面占用动作栏时仍能读到原版状态。数字与填充由服务端发送给本人，头顶血量使用独立的无数字显示实体。[界面材质生成器](../tools/combat_hud_art.py) · [服务端位置与排版](../mob-core/src/main/java/dev/mobarena/core/CombatHudFont.java)

增益环和护盾使用 [状态材质](../tools/status_art.py) 中的四组几何和像素纹理。单个 ItemDisplay 由四个独立布尔分支叠画不同的层；血条上方使用同色护盾字形。

## 单人英雄名册

选人页与训练页使用独立的 176 × 125 像素面板，按钮和透明格位对齐原版六行容器。有包玩家看到的职业肖像组合自对应时装的躯干、左右肢模型。无包玩家通过原版图标、物品名和悬停说明读同一套信息。[面板生成器](../tools/hero_roster_art.py)

## 默认职业时装

每个职业各有一张 32 × 32 色板贴图和三件立体网格，分别绘制躯干、左侧和右侧活动部件。蜘蛛有八条分节腿，幻翼与末影龙使用两组翼膜，恶魂有下垂的触须。模型以玩家脚底为高度基准、身体朝向为前方。大型外壳在腰部留缝，中央角标勾出玩家本身实际可命中的宽高，始终沿世界坐标轴对齐。潜行和其他姿态会更新角标尺寸。[时装几何与材质](../tools/outfit_art.py) · [游戏内绘制](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/CostumeRig.java)

已加载材质的旁观者每人看到一副由四个展示实体组成的外观（躯干、两组活动部件、碰撞范围角标）。同服未加载材质的玩家能看到原有的方块式外观和透明边框。自定义或编辑过的同名模型继续使用工坊的几何与动作，手动选择的已购皮肤仍优先。穿戴者本人可以在工坊预览面前的完整模型。敌我技能照常判定玩家实体，装饰没有独立受击区域。隐身或旁观模式会同时收起外观与边框。

## 离线战场预览与同步

[离线编辑器](../mob-core/src/main/resources/editor.html) 直接使用本项目资源包的网格、模型父链、面 UV、PNG 和 `.png.mcmeta` 动态纹理，不再以无贴图的彩色方块代画内置时装和技能模型。它展示的是插件的 ItemDisplay 外观，不是 Mojang 原版生物实体模型或 Minecraft 截图。[网页预览操作与限制](../docs/operations.zh-CN.md#查看资源包同源的战场预览)

| 来源 | 同步到网页的内容 |
| --- | --- |
| `tools/build_skill_pack.py::sources()` | 与客户端 ZIP 同源的 26 套时装及中央受击框、26 种武器的四个状态、施法和数据包机关模型、状态环与私有瞄准笔刷。模型保持父链、贴图引用、UV、旋转和手持变换，动态纹理保留帧配置。 |
| `art/preview-vanilla-1.21.4.json` | 从已校验的 Java 1.21.4 客户端提取的方块模型、方块/物品/粒子像素与粒子定义子集。记录客户端 SHA-1 和各原始文件 SHA-256；正常同步使用已提交的子集，不再要求本机有客户端 JAR。 |
| `tools/preview_assets.py` | 汇集并检查上述资源的模型、父链和贴图引用，附带资源包 SHA-1、SHA-256 及选取素材的摘要，供内嵌数据追踪来源。 |
| `tools/editor-game-renderer.js` | 不依赖外部库的 WebGL 渲染器。与资源一起内嵌进 HTML；应修改这个源文件，不要直接修改 HTML 的生成副本。 |

在仓库根目录运行以下两条命令，顺序不能倒置。第一条生成客户端 ZIP 与服务端索引；第二条同步技能图标、HUD、默认职业目录和游戏预览素材，并将渲染器写入 HTML。无需为这一同步操作启动 Paper 或编译 Java。

```sh
python3 tools/build_skill_pack.py
python3 tools/sync-editor-icons.py
```

修改 `professions.json`、`cast-models.json`、时装/武器/施法/状态/瞄准素材生成器或网页渲染器后，都要重新执行上述同步。`editor.html` 的 `game-preview-assets`、`game-preview-renderer`、`starter`、`skill-icons` 和 `hud-art` 脚本段是生成内容，不应手工修改。若还要交付插件或安装套件，在同步后按[构建指南](../docs/development.zh-CN.md)重建相关 JAR 和安装包，避免插件内的 HTML 仍是旧副本。

新增了尚未收录的原版方块或粒子时，可从本机官方客户端重新提取子集，再同步 HTML：

```sh
python3 tools/preview_assets.py --import-vanilla "/path/to/versions/1.21.4/1.21.4.jar"
python3 tools/build_skill_pack.py
python3 tools/sync-editor-icons.py
```

导入会核对官方客户端 SHA-1 `a7e5a6024bfd3cd614625aa05629adf760020304`，更新 `art/preview-vanilla-1.21.4.json`。可用 `python3 tools/preview_assets.py --output target/editor-game-assets.json` 导出临时 JSON，检查 `provenance` 中的来源摘要；这不是游戏加载或浏览器验收。新增的特殊原版粒子即使有素材，也可能需要另外实现运动或裁切方式。例如 `ITEM_SLIME` 保留原版黏液球像素，但其原生粒子裁切与运动仍是近似。

分发时只需 `editor.html`，无需附带渲染器 JS、客户端 JAR、纹理目录或本地 Web 服务。支持 WebGL 的 Chrome/Edge 可直接离线打开；文件访问由用户授权。默认关闭编辑用的辅助范围与命中标签，保留中央受击框；可选择站立、移动演示、潜行、四种武器状态和敌方职业，并放大画面。

本轮实际浏览器检查经本地 HTTP 加载该单文件，返回 200；IAB 拒绝 `file://`，未另用浏览器绕过。直接双击本地文件和断网阅览尚未实测。这里的单文件说明指资源与代码的内嵌结构，不是对未测试访问方式的验收结论。[本轮网页检查](../docs/handoff-0.9.0.zh-CN.md#本轮网页检查)

素材同源不等于运行时完全等价。站立摆动和潜行尺寸按 `CostumeRig` 参数演练，移动路线、光照、随机粒子、命中与 Buff/护盾状态仍由浏览器模拟。真人碰撞、受保护的地形放置、安全传送、实际伤害结算、数据包/Fabled 函数、声音和多人性能仍由服务器与 Minecraft 客户端确认。修改了内置同名体素模型的配置会使用自定义几何；网页不会仅凭 ID 读取服务器上的工坊 YAML 或第三方素材。

已知恶魂/史莱姆机关仅按精确函数白名单绘制固定场景，使用同源网格与像素，但函数本身未执行。白名单效果独立记为模拟，不加入成功效果集合、不写入函数成功 `tag`；外部函数与 Fabled 仍不能从网页判定执行结果。调整模拟轨迹不会改变数据包函数或服务端碰撞规则。
