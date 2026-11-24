# 技能物品像素图与三维美术

每个图标使用 32 × 32 像素画布。技能有独立的轮廓，职业共用一套材质色和浮雕边框。骷髅箭的骨面、末影龙的紫水晶、守卫者墙上的海晶砖与坚守者的幽匿纹路，均从 Java 版 1.21.4 的原版材质取样。[逐技能取材表](skill-texture-sources.json)

本轮 0.9.0 运行目标为 **Paper / Minecraft Java 原版客户端 1.21.11、Java 21**；上面的 1.21.4 是原始素材来源，不改写为重新取材。本轮保留现有模型、PNG、HTML 和预览素材，只迁移游戏包格式及服务端表现后端。MobCore/工坊硬依赖 **MobPlatform + 指定 ProtocolLib `5.5.0-dev-20261124`**（服务端 JAR 内版本 `5.5.0-SNAPSHOT`）；旧 5.4.0 和任意同名快照不能替代。[固定依赖](../docs/dependencies-1.21.11.zh-CN.md) · [本轮交接](../docs/handoff-basic-v3.zh-CN.md)

取材表中的每一项对应客户端 JAR 内的 `assets/minecraft/textures/<条目>.png`。合成器会从实体 UV 中裁出头部、调整物品剪影，或用方块表面的明暗给手绘形状着色。公共边框采样磨制深板岩，按职业色做出一像素浮雕。[构图与调色配方](../tools/build_skill_textures.py)

总览按职业分成 26 行，共 140 张图标，包括 26 个被动、104 个基础主动和 10 个变招。游戏和离线编辑器共用职业 ID 与技能 ID 查找同一张图标。新增职业的配方逐项指定取材和构图，可以单独调整一个变招的图形，再用下方命令重绘。[新增职业图标配方](../tools/roster_sprite_art.py)

## 重新渲染

以下是旧取材配方的复现方法，不是本轮日常打包步骤；本轮不要重新绘制 PNG 或同步 HTML。另行安排美术改动时，在仓库根目录使用安装了 Pillow 的 Python 3，传入原配方使用的 Java 版 1.21.4 客户端 JAR。

```sh
python3 tools/build_skill_textures.py "/path/to/versions/1.21.4/1.21.4.jar"
```

脚本会校验 Mojang 发布的客户端 SHA-1 `a7e5a6024bfd3cd614625aa05629adf760020304`，将成品写入 `skill-pack/assets/mobarena/textures/item/skill/<职业>/<技能>.png`，并同步取材表。附加参数 `--sheet-font "/path/to/CJK-font.ttc"` 可以重新生成[技能图标总览](../docs/images/skill-icons.png)。[Mojang 版本清单](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json)

本轮基于已提交的 PNG 打包 1.21.11 资源，并生成服务端技能索引；第一条打印资源包 SHA-1。**不运行 `sync-editor-icons.py`、预览素材或图片同步。**

```sh
python3 tools/build_skill_pack.py
python3 tools/build_datapack.py
```

资源包为 `target/MobArena-SkillIcons-1.21.11.zip`，使用 `min_format: 75`、`max_format: 75`；玩法包为 `target/MobArena-Gameplay-1.21.11.zip`，使用 `min_format: [94, 1]`、`max_format: [94, 1]`。不沿用旧资源46/数据61的 `pack_format`。例如，`mobarena:skill/ender_dragon/landed_jaws` 是末影龙栖落 Q 的物品模型 ID；`assets/mobarena/items/` 将物品连接到 `models/item/` 和 `textures/item/`。[包元数据与原版资源校验](../docs/pack-1.21.11-migration.zh-CN.md)

## 公共施法模型

104 个基础主动和 10 个变招从职业、技能 ID 查找美术配置。每个职业使用一张 32 × 32 的四区图集，分别绘制主体、亮边、束带和发光嵌件。美术表里的 `item` 是未加载资源包时客户端显示的原版物品，`skills` 将每招绑定到几何模板。构建脚本会核对全部可施放技能，漏配或引用未知模板会中止打包。[技能绑定与配色](../mob-core/src/main/resources/cast-models.json) · [图集和几何模板](../tools/cast_model_art.py)

状态 v2 阶段为骷髅专用骨镖/骨桩以外的 112 个主动或变招增加了语义轮廓：龙翼与双颚、三首凋零、守卫者眼球、幽匿肋骨、蜂巢、毒囊、锤砧与竹林不只是通用网格换色。`profiles` 指定整体动作与视觉倍率，`bounds` 记录包围盒用于客户端剔除；技能真实范围仍由战斗引擎决定，本轮没有重绘这套素材。[全职业施法实体美术 v2](../docs/cast-art-v2.zh-CN.md) · [语义网格配方](../tools/cast_motifs.py)

每个模型以 `(8,8,8)` 为展示实体的中心。骷髅 Q 由带束带的两支弯骨组成，绕飞行中心旋转。R 的单个模板包含七根骨桩，第二组转过半个桩距，形成十四根高低交错的围栏。两组使用客户端插值先后升起，技能结束时收回。要调整桩圈半径或骨镖折返点，编辑职业的区域与路径参数；要调整骨节、刀尖或纹理，修改几何模板或职业图集，然后重新生成资源包。[展示生命周期](../mob-core/src/main/java/dev/mobarena/core/CastVisuals.java)

恶魂的泣弹、假弹和三连发共用燃烧弹体，史莱姆的跳弹、拾取胶团和弹床各有轮廓。数据包召唤时将 `minecraft:custom_model_data.strings` 写入机关自身携带的物品，几何模型随实际机关反弹、被拾取或消失。美术表的 `objects` 列出每个机关模型使用的原版物品。载入配套资源包后，客户端从同一物品选择职业模型。[恶魂召唤函数](../datapack/data/mobarena/function/skills/ghast/) · [史莱姆召唤函数](../datapack/data/mobarena/function/skills/slime/)

本轮时装、公共施法装饰、私有瞄准、状态环和头顶标签改用 MobPlatform 只发包的 Item/Block/Text 展示 handle，不在世界 spawn Display。**上述旧 `ArenaObjects` 机关仍由数据包召唤真实 ItemDisplay，原生 Arrow/Snowball 普攻弹体也仍真实存在**；临时墙真正修改方块。装饰后端的零世界实体分配不是全服零实体或全部玩法虚拟化的证明。

## 倒计时与阶数

就绪时，游戏内物品使用原技能纹理和独立的阶数图层。首阶三个黑格，每次实际升阶后亮一个金格。冷却时切换到 `mobarena:hud/cooldown`，根据剩余秒数选择位数，逐位显示像素数字。物品栏继续显示技能图标，技能卡拿在手里复用本职业武器。未装资源包时用原版模型和文字说明。冷却与阶数输入来自 `minecraft:custom_model_data.floats`，依次为已升级次数、剩余秒、个/十/百/千/万位。单张物品可显示从 1 到 86400 的完整倒计时。资源包的层级和数字字形见 [HUD 素材构建脚本](../tools/skill_hud.py)。

## 普攻武器与循环动画

第一、第三人称的左右手按 `custom_model_data.strings[0]` 选择本职业武器，`strings[1]` 选 `idle`、`charged` 或普通/强化各六帧：`attack_0..5`、`charged_attack_0..5`。旧 attack/charged_attack 保留兼容姿态。每轮时长取有效攻速的 tick 周期，按 `(elapsed+.5)/interval` 中点采样；高攻速自然跳帧，不以固定速度 PNG 动画假装武器变快。[普攻美术契约与26武器表](../docs/basic-attack-art-v3.zh-CN.md) · [帧、动作族和弹体资料](weapon-animation-profiles.json)

26 套普通/强化武器有真实厚度和不同结构，普通表面直接引用原版方块纹理，强化局部使用项目静态嵌纹。烈焰人的炽棒笼逐帧环绕火焰权杖，熊猫使用黑白毛色拳头；弓弦收放、螯牙开合、胶拳压缩以及腕翼、毒囊、肋环、棱镜等强化几何不再只靠换色。动作通过物品模型与显示姿态切换，不为每个方块建实体，也不是逐部件骨骼动画。[武器构建器](../tools/weapon_art.py)

八个远程职业有普通/强化弹体定义 `mobarena:basic_projectile/<职业>/<normal|charged>`。非箭弹体由安全 Snowball 携带模型，不因火球或头颅造型获得原生爆炸/点火；原生 Arrow 的网页箭网格只作示意，不全局替换箭实体。模型大小、帧和装饰不改变攻击权威。

固定第 1–5 格底层统一 PAPER，原版 ItemModel 分开显示手持 3D 武器、GUI 图标和冷却图案；刷新旧固定物品时转换，暂存原物不变。Paper 正式 `USE_EFFECTS` 设置 `speed_multiplier=1.0`、`can_sprint=true`、`interact_vibrations=false`，配合 3600 秒 NONE Consumable 与指定 ProtocolLib 的释放包监听识别持续使用，不倍增移动属性补偿。组件失败时移除 Consumable 并拒绝输入，不退回减速方案；旧、未知和快照协议不进入职业右键输入。职业/Buff 减速、饥饿等其他规则仍生效。[原版输入与依赖](../docs/dependencies-1.21.11.zh-CN.md)

下图是普攻 v3 之前的历史武器总览，仍含烈焰人弓形与熊猫竹节掌，不代表当前模型。造型以普攻设计表和现有模型源为准；HTML 是冻结的旧预览，不能据此证明新版客户端效果。

![历史武器默认形态，非本轮普攻模型](../docs/images/hero-weapons.png)

## 生命与职业资源

个人生命与职业资源各占 81 × 9 个 GUI 像素，分别覆盖原版生命、饥饿所在位置。生命使用翠绿，法力使用蓝色，怒气使用橙红，能量使用金黄。亮色数字显示当前值和上限，生命后的白色加号显示原版伤害吸收。生命条上方另列蓝、灰、金色职业护盾，金盾附带剩余受击次数。无职业时右侧显示实际饱食度，无资源职业显示空槽。骑乘时资源条移到坐骑生命的上方。

构建器生成刻度条、等宽数字、定位字形与字体，生命/饥饿原版精灵有条形分段降级。本人数字与填充由服务端发送；本轮头顶包标签显示生命/上限、原版吸收和独立职业护盾读数，确认生命伤害后才显示飘字，暴击为更大粗体金字，纯盾吸收不冒充扣血。本轮不覆盖核心 shader，不保证隐藏全部原版 HUD；GUI 缩放、坐骑行数和资源包叠加需原版客户端验收。[界面材质生成器](../tools/combat_hud_art.py) · [服务端位置与排版](../mob-core/src/main/java/dev/mobarena/core/CombatHudFont.java)

增益环和护盾使用 [状态材质](../tools/status_art.py) 中的四组几何和像素纹理。单个 ItemDisplay 由四个独立布尔分支叠画不同的层；血条上方使用同色护盾字形。

## 单人英雄名册

选人页与训练页使用独立的 176 × 125 像素面板，按钮和透明格位对齐原版六行容器。有包玩家看到的职业肖像组合自对应时装的躯干、左右肢模型。无包玩家通过原版图标、物品名和悬停说明读同一套信息。[面板生成器](../tools/hero_roster_art.py)

## 默认职业时装

每个职业各有一张 32 × 32 色板贴图和三件立体网格，分别绘制躯干、左侧和右侧活动部件。蜘蛛有八条分节腿，幻翼与末影龙使用两组翼膜，恶魂有下垂的触须。模型以玩家脚底为高度基准、身体朝向为前方。大型外壳在腰部留缝，中央角标勾出玩家本身实际可命中的宽高，始终沿世界坐标轴对齐。潜行和其他姿态会更新角标尺寸。[时装几何与材质](../tools/outfit_art.py) · [游戏内绘制](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/CostumeRig.java)

已加载材质的旁观者看到躯干、两组活动部件与碰撞范围角标的四个包展示 handle，不是世界实体；未加载包时使用方块式外观和边框。自改模型继续使用工坊几何/动作，已购皮肤优先，穿戴者可在前方私有预览完整模型。战斗仍判定玩家原有命中盒。观察者要通过 `canSee`、原版隐身与职业隐蔽检查；工坊显式 reveal 可覆盖默认隐身隐藏，但不能越过 `canSee`。[平台显示后端](../mob-platform-paper/src/main/java/dev/mobarena/platform/display/PacketDisplayRenderer.java)

## 离线战场预览与同步

[离线编辑器](../mob-core/src/main/resources/editor.html) 保留此前资源包同源的网格、父链、面 UV、PNG 和动态纹理；不是 Mojang 原版生物实体模型或 Minecraft 截图。**本轮 HTML、预览素材与图片冻结，没有同步 1.21.11 包后端、`USE_EFFECTS` 或新运行时结果。** 下列来源表和同步命令是旧网页的作者流程，仅在另行安排网页/美术任务时使用，本轮不要执行。[网页预览操作与限制](../docs/operations.zh-CN.md#查看资源包同源的战场预览)

| 来源 | 同步到网页的内容 |
| --- | --- |
| `tools/build_skill_pack.py::sources()` | 与客户端 ZIP 同源的 26 套时装及中央受击框、26 种武器的普通/强化六帧与兼容状态、八个远程弹体、施法和数据包机关模型、状态环与私有瞄准笔刷。保留父链、贴图引用、UV、旋转、手持变换和动画采样资料。 |
| `art/preview-vanilla-1.21.4.json` | 从已校验的 Java 1.21.4 客户端提取的方块模型、方块/物品/粒子像素与粒子定义子集。记录客户端 SHA-1 和各原始文件 SHA-256；正常同步使用已提交的子集，不再要求本机有客户端 JAR。 |
| `tools/preview_assets.py` | 汇集并检查上述资源的模型、父链和贴图引用，附带资源包 SHA-1、SHA-256 及选取素材的摘要，供内嵌数据追踪来源。 |
| `tools/editor-game-renderer.js` | 不依赖外部库的 WebGL 渲染器。与资源一起内嵌进 HTML；应修改这个源文件，不要直接修改 HTML 的生成副本。 |

以下两条是历史同步流程，**不属于本轮构建命令**。另行授权恢复网页同步后，先生成包与索引，再同步图标、HUD、内嵌示例和渲染器；该流程不启动 Minecraft，不能替代客户端验收。

```sh
python3 tools/build_skill_pack.py
python3 tools/sync-editor-icons.py
```

通常修改配置或美术后要独立维护网页同步，但本轮冻结上述流程，不能为消除静态检查错误擅自重写 HTML。`game-preview-assets`、`game-preview-renderer`、`starter`、`skill-icons` 和 `hud-art` 是生成段，不手工修改。当前插件/包按[构建指南](../docs/development.zh-CN.md)定向生成，冻结编辑器的版本限制须一同交接。

下面是原 1.21.4 素材子集的复现命令；保留原路径和来源校验，本轮不执行提取或 HTML 同步：

```sh
python3 tools/preview_assets.py --import-vanilla "/path/to/versions/1.21.4/1.21.4.jar"
python3 tools/build_skill_pack.py
python3 tools/sync-editor-icons.py
```

导入会核对官方客户端 SHA-1 `a7e5a6024bfd3cd614625aa05629adf760020304`，更新 `art/preview-vanilla-1.21.4.json`。可用 `python3 tools/preview_assets.py --output target/editor-game-assets.json` 导出临时 JSON，检查 `provenance` 中的来源摘要；这不是游戏加载或浏览器验收。新增的特殊原版粒子即使有素材，也可能需要另外实现运动或裁切方式。例如 `ITEM_SLIME` 保留原版黏液球像素，但其原生粒子裁切与运动仍是近似。

分发时只需 `editor.html`，无需附带渲染器 JS、客户端 JAR、纹理目录或本地 Web 服务。支持 WebGL 的 Chrome/Edge 可直接离线打开；文件访问由用户授权。默认关闭编辑用的辅助范围与命中标签，保留中央受击框；可选择站立、移动演示、潜行、普通/强化武器循环和敌方职业，并放大画面。

此前网页阶段经本地 HTTP 加载当时的单文件，返回 200；IAB 拒绝 `file://`，未另用浏览器绕过。直接双击本地文件和断网阅览不能由该记录证明。单文件说明指资源与代码内嵌结构，不是对未测试访问方式的验收结论。[历史网页检查](../docs/handoff-0.9.0.zh-CN.md#本轮网页检查) · [普攻/输入阶段结果](../docs/handoff-basic-v3.zh-CN.md)

素材同源不等于运行时完全等价。站立摆动和潜行尺寸按 `CostumeRig` 参数演练，移动路线、光照、随机粒子、命中与 Buff/护盾状态仍由浏览器模拟。真人碰撞、受保护的地形放置、安全传送、实际伤害结算、数据包/Fabled 函数、声音和多人性能仍由服务器与 Minecraft 客户端确认。修改了内置同名体素模型的配置会使用自定义几何；网页不会仅凭 ID 读取服务器上的工坊 YAML 或第三方素材。

网页六格栏使用浏览器键鼠事件；新版服务器用原版 `USE_EFFECTS` / Consumable、指定 ProtocolLib 原始释放包和 Paper 后备事件识别，无使用减速靠原生组件而非移速倍增。取消的松手不施法；服务端菜单能清理输入，但不是 E 背包或聊天界面的全局鼠标监听。网页未同步新版输入，模型或采样一致不证明真实无减速、切格顺序、第一人称、旁观者装备更新和客户端插值已验收。

已知恶魂/史莱姆机关仅按精确函数白名单绘制固定场景，使用同源网格与像素，但函数本身未执行。白名单效果独立记为模拟，不加入成功效果集合、不写入函数成功 `tag`；外部函数与 Fabled 仍不能从网页判定执行结果。调整模拟轨迹不会改变数据包函数或服务端碰撞规则。
