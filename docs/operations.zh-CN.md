# MobArena 服主与玩家使用手册

> **历史 Paper 文档，不适用于当前 Fabric 主线。** 本文的网页编辑与模型预览操作指旧 Paper 安装归档内的编辑器快照；当前仓库的 `fullmod/hero-guide.html` 与 `mob-core/src/main/resources/editor.html` 均为只读技能介绍，不提供编辑或预览。当前双端模组的安装与操作请阅读 [Fabric 使用说明](../fullmod/README.md)。

适用于本轮 MobArena 0.9.0 候选版、**Minecraft Java 原版客户端 / Paper 1.21.11、Java 21**。管理员维护四个 MobArena 插件和指定 ProtocolLib，玩家无需客户端 Mod。本轮没有启动 Paper、接受 EULA、部署或连接客户端；以下是服主获授权后的操作步骤，不是已通过的验收结果。本文用 Alex 演示，控制台输入指令时去掉开头 `/`。[本轮交接](handoff-basic-v3.zh-CN.md) · [固定依赖](dependencies-1.21.11.zh-CN.md)

当前分支直接附带[隔离的 1.21.11 候选件](../playtest/bundle-paper-1.21.11/README.md)，四插件和两个包均有 SHA-256 清单；不要用旧 `playtest/bundle/` 或 1.21.4 启动器安装它们。验证原生取消、复活和其他保护插件之前，先读[伤害适配边界](combat-adapter-boundaries.zh-CN.md)。

## 一、安装后先检查三个地方

新机器在独立目录按 Paper 指引创建 **1.21.11** 服务器，用 `java -version` 确认 Java 21。由服主亲自阅读并接受 Minecraft EULA 后才启动；开发工具不代为设置 `eula=true`。迁移已有服先正常停服并完整备份，不直接操作旧试玩世界。以下路径相对于服务端目录；仅给实际管理员授予 `op Alex`。[Paper 安装指引](https://docs.papermc.io/paper/getting-started/)

1. 按[构建指南](development.zh-CN.md)取得同次构建的 `MobArena-0.9.0-paper-1.21.11.zip`，将 `MobPlatform-0.9.0.jar`、`MobCore-0.9.0.jar`、`MobShop-0.9.0.jar`、`MobWardrobe-0.9.0.jar` 放进 `plugins/`。另安装完整 **ProtocolLib-Spigot.jar 指定开发件**：编译坐标 `5.5.0-dev-20261124`，JAR 内 `5.5.0-SNAPSHOT`，按[依赖页](dependencies-1.21.11.zh-CN.md)核对 SHA-256，不能换成 5.4.0 或任意同名快照。Core/工坊硬依赖 Platform 与 ProtocolLib；独立 Core 也需要这两项，MobShop 可独立运行，Fabled 可选。不安装纯 API/Engine JAR 或 Paper API JAR。旧 v0.8.0 Release、`playtest/bundle/` 与旧 `target/release-0.9.0/` 不是本轮安装件。
2. 把 `MobArena-Gameplay-1.21.11.zip` 原样放入主世界 `<level-name>/datapacks/`，默认 `world/datapacks/`。先移走旧 1.21.4 的 MobArena 玩法 ZIP，不同时启用两套，也不只改名。新版数据格式为 94.1，客户端资源格式为 75。[包格式迁移](pack-1.21.11-migration.zh-CN.md)
3. 为玩家分发 `MobArena-SkillIcons-1.21.11.zip`。放到无需登录可匿名下载原始 ZIP 的 HTTPS 地址，在 `server.properties` 填写下列三行，第一行换为实际地址。私库网页登录后能下载，不代表 Minecraft 客户端能取得 ZIP。

   ```properties
   resource-pack=https://static.example.org/MobArena-SkillIcons-1.21.11.zip
   resource-pack-id=07299f6b-110b-4c50-8f66-46bfa01c04ac
   resource-pack-sha1=<实际分发的ZIP的40位SHA-1>
   ```

   将第三行替换为构建器输出的 SHA-1，或 PowerShell 的 `(Get-FileHash .\MobArena-SkillIcons-1.21.11.zip -Algorithm SHA1).Hash.ToLower()`。与已有包合并后用最终 ZIP 重算 SHA-1，重启读取 properties。手动安装到客户端 `resourcepacks/` 后使用 `/mobcore icons local`，恢复自动识别用 `/mobcore icons auto`。本轮包沿用原版字体/物品模型管线，没有自定义核心 shader 隐藏原版 HUD。

启动 Paper，等控制台报告就绪后，管理员在游戏内依次确认以下结果。

| 检查 | 预期结果与处理 |
| --- | --- |
| `/plugins` | MobPlatform、MobCore、MobShop、MobWardrobe、ProtocolLib 都已启用。若 Core/工坊禁用，先核对依赖，再看本次 `logs/latest.log` 中 Platform/ProtocolLib 的第一条错误。 |
| `/mobplatform` | 显示共享 tick 与包展示统计，需要 `mobplatform.admin`（默认 OP）。`worldEntityAllocations=0` 只描述 renderer 不生成世界实体，不统计真实弹体、机关或全服实体。 |
| `/minecraft:datapack list enabled` | 包含 `file/MobArena-Gameplay-1.21.11.zip`，不保留旧 MobArena 玩法包。仅 available 时执行 `/minecraft:datapack enable "file/MobArena-Gameplay-1.21.11.zip"`。 |
| `/mobcore datapack` | 本轮状态 v2 默认目录引用 28 个函数和 7 个方块标签，Gameplay ZIP 共保留 43 个函数供兼容/扩展。输出应为「均已加载」。依赖缺失会列出 ID，引用它的技能在扣资源和进入冷却前停止。 |

## 二、玩家第一场

1. 使用 1.21.11 原版客户端，在生存或冒险模式接受资源包。`/mobcore selector` 领取名册，右键后查看属性、技能与变招，再点「选择」；普通玩家选已解锁英雄，OP 可试用所有英雄，骷髅/僵尸/苦力怕免费。原红心/饥饿位置读取生命与职业资源；目标头顶显示生命/上限与独立护盾读数。确认的生命伤害有飘字，暴击为更大的粗体金字，纯盾吸收不会显示成扣血数字。画面仍需真实客户端验证。
2. 拿第 1 格武器，对准目标右键普攻；近战和远程都一样，按住按有效攻速循环，左键不再提供职业普攻。第 2–5 格对应 Q、W、E、R，有下表两种释放方式。第 6 格是被动，按 E 悬停可读说明。技能图标和冷却数字显示在物品栏，手持仍是本职业的 3D 武器。悬停第 1 格或用 `/mobcore stats` 查看射程。
3. `/mobcore skills` 可查技能名、ID、当前阶数和冷却，`/mobcore stats` 查属性，`/mobcore status` 查当前职业等级、经验与技能点。内置职业在 1 级可用 Q、W、E，3 级解锁 R。获得技能点且达到下一阶要求后，按住疾跑键（默认左 Ctrl）切到对应技能格，或输入 `/mobcore upgrade <技能ID>`。就绪图标右上角的金块数记录额外升阶次数，冷却时读图案上的秒数。[职业逐阶技能手册](roster-guide.md)
4. 想换职业时可直接装备另一个已解锁的职业。输入 `/mobshop unequip` 卸职并取回原快捷栏，使用 `/mobcore hotbar` 可在装备职业时刷新固定栏。输入 `/mobcore icons` 可从游戏物品栏查看当前职业技能图鉴。

### 右键普攻与技能释放

| 操作 | 结果 |
| --- | --- |
| 第 1 格按一下右键 | 尝试一次近战或远程普攻，无需弹药 |
| 第 1 格按住右键 | 按 `ceil(20 / clamp(有效攻速, 0.1, 20))` tick 间隔循环；松开停止继续发起普攻 |
| 没有持住右键，直接选第 2–5 格 | 下一服务器 tick 尝试当前技能并回 1，不等待第二次右键；条件、冷却或资源不足仍会失败 |
| 先在第 1 格按住右键，再选第 2–5 格 | 只准备低饱和度的本人可见虚线范围，不扣技能资源、不开始技能冷却；松开右键后下一 tick 尝试施法并回 1 |
| 准备中切回第 1 格 | 立即关闭范围与待释放请求，不施放技能；若仍按住右键，可继续普攻 |
| Ctrl+选技能格 | 只尝试升阶，不施法；第 6 格普通选择只提示被动说明 |

增益、范围和指向分类使用相同两种切格输入。第 7 格自由使用，普通玩家的第 8、9 格也自由使用；OP 第 8 格右键打开训练面板，第 9 格右键退出英雄。开箱、放物品和普通方块交互请切自由格。退出时收回职业物品并归还暂存的原快捷栏。

26 套武器均为 3D 网格，普通/强化各六帧，出手锁存强化状态。弓、权杖、拳爪、剑斧、蜂针和螯牙有不同循环；20 TPS 下过高攻速会跳过中间帧，不补发伤害。烈焰人拿火焰权杖、熊猫用黑白拳。骷髅、流浪者、猪灵用原生 Arrow；烈焰人/恶魂的火球、凋零头颅、守卫者/远古守卫者的海晶脉冲用安全投掷物承载模型，不爆炸或点火。各次碰撞与伤害仍可被保护插件取消。[武器设计与帧契约](basic-attack-art-v3.zh-CN.md)

固定第 1–5 格底层为 PAPER，原版 ItemModel 选择器仍显示 3D 武器和动画，不是纸片。刷新固定栏会转换旧武器和技能卡，暂存的玩家原物品不动。

按住/松开以原版持续使用组件、ProtocolLib 原始 `RELEASE_USE_ITEM` 包及 Paper 停止使用后备事件识别，不是任意物品或窗口的全局鼠标监听。切栏到下一 tick 重绑之间也观察释放包；已取消的释放只停持住、清理自己的使用状态与瞄准，不施法。职业物品有 NONE 动作、3600 秒的 Consumable，插件阻止真正吃掉。首次右键先锁存输入，在下一 tick 核对方块/空气交互最终的物品使用许可后才进入攻击；快速点按松手仍保留一发，取消、换职或失效会删除它。实体交互为阻止物品转移而由核心主动取消，不能据此声称捕获了所有后注册保护监听的交互否决；真实伤害仍独立经过可取消事件。

本轮通过 Paper 正式 `USE_EFFECTS` 设置 `speed_multiplier=1.0`、`can_sprint=true`、`interact_vibrations=false`，去除物品使用自身的减速并允许疾跑，**不倍增移动属性补偿**。组件/API 失败时移除 Consumable 并拒绝右键输入；旧、未知、快照协议不进入职业输入。职业加减速、Buff/Debuff 与饥饿等原规则不被消除。Ctrl 升阶读取玩家输入，不依赖真的疾跑。

服务端容器/菜单打开会清理输入，不宣称能全局识别 E 背包、聊天或任意客户端屏幕。后续稳定协议的最低版本门禁不等于全部未来版本已兼容；实际无使用减速、切格/松手和观感按[本轮交接](handoff-basic-v3.zh-CN.md)独立验收。

**从购买到升阶的例子**　让首次进服、余额为零的 Alex 在线。OP 输入 `/mobshop credit Alex 190`；Alex 输入 `/mobshop open lobby`，点击史莱姆，再点绿色「支付 190 金币」。默认大厅里史莱姆售价为 190，此时 `/mobshop balance` 应显示 0。接着用 `/mobshop equip slime` 装备，在第 1 格先按住右键，再按 2 对墙边瞄准，松开练习折墙跳弹；只想立即释放时直接按 2。想演示升阶，OP 在 Alex 装备 1 级史莱姆、经验为零时输入 `/mobcore xp Alex 620`，280＋340 经验可升至 3 级。Alex 按住左 Ctrl 切到第 2 格，Q 图标会亮起第一枚金块。演示中的金币用于买职业，经验计入当时装备的职业，二者分别保存。

团队技能读取施法者记分板上的队伍。比如 OP 用 `/team add reef` 创建队伍，再分别执行 `/team join reef Alex`、`/team join reef Steve`，两人就能演练以队友为目标的技能。预览外观时，本人第一人称和 F5 保留玩家视角；用 `/mobshop skins slime` 的望远镜可以在前方私下看已选模型约 10 秒。

### 职业资格与 OP 试用

OP 可以从名册试用未购买的英雄，但试用不写入永久解锁。撤销 OP 后，未解锁英雄会卸下，待施法、私有瞄准和旧训练菜单失效，OP 第 8、9 格道具被收回并恢复暂存物品。离线期间撤 OP 时，下一次登录先检查资格，不再直接装备保存的试用英雄。已经购买的英雄、职业成长及技能点保留；死亡时暂存物品仍遵循服务器的 `keepInventory` 规则。

若旧存档或其他插件改写后留下没有对应暂存记录的插件卡，普通玩家刷新固定栏时会收回第 8、9 格的孤立管理卡，退出职业时清理背包存储格内残留的固定卡，不删除正常物品。缺少原物品备份时无法凭空恢复原物品，迁移前仍需备份完整玩家数据与插件目录。

不安装 MobShop 时，核心仍需要 **MobPlatform + 指定 ProtocolLib `5.5.0-dev-20261124`**。免费起始英雄可自由选择，OP 试用与 `/mobcore assign Alex ender_dragon` 明确分配分别保存来源；明确分配的当前英雄撤 OP 后可继续使用，但不产生永久商店所有权，卸职或改选后不保留重选资格。接入商店后用购买记录确认所有权，不使用独立分配命令。

同一个英雄的登录或重选会保留已保存的自定义工坊皮肤。卸职只清该英雄关联的外观，无战斗职业的登录不清独立工坊皮肤。隐藏英雄不再公开销售，已经拥有或在独立模式明确分配的玩家仍能从名册选择；删除英雄则停用其战斗能力。

### 查看自己承受的状态

增益与减益分别使用本人可见的一条原版 BossBar，不要求额外客户端 Mod，也不占用数字生命条和技能提示。名称、强度、层数和剩余秒数来自实际状态读数；多项状态以紧凑轮播显示，新获得和即将到期的效果优先。原版药水及蓝/灰/金职业护盾也进入读数，没有职业的受术者仍能查看。

| 操作 | 用途 |
| --- | --- |
| `/mobcore effects`、`/mobcore effects 2` | 每页最多八项，查看完整名称、规则、强度与实际时长。未装备职业也可执行。 |
| `/mobcore effects toggle` | 切换自己的计时面板，选择随玩家存档保存；关面板不清状态，命令列表仍可读。 |
| `/mobcore status` | 原有职业等级/资源之后附状态列表；没有职业时也列状态。 |

相同 ID 的减速、重伤等共享名称与受术者特效，强度/时长由这次技能决定，不会因为名字相同就无限叠加。光环的「范围内」不是假倒计时；离开后按该区域配置立即结束或切成真实尾效计时。蜜蜂花圃半径 3.6 格，回春/减速从中心向外线性降低，离开保留一秒；熊猫仰卧的三格随身虚弱分三档，离开立即撤销该来源。[完整状态与光环规则](status-effects.zh-CN.md)

受术者身上可见有限的机制特效，例如禁锢脚环、沉默头部标识、毒伤与引燃粒子、标记提示；同类机制共享图案，不为每个职业堆一套永久实体。`plugins/MobCore/config.yml` 的 `status-ui.enabled` 控制面板，`status-effects` 的 `enabled`、`interval`、`max-statuses`、`max-viewers`、`radius` 控制身体粒子预算。配置改动需停服更新后启动；`/mobcore reload` 只重载职业目录，不承诺重新创建这组呈现服务。

潜行/隐身要求匹配的 MobWardrobe、MobPlatform 与 ProtocolLib。隐藏只改变旁观者包，不缩小碰撞箱或改原版隐身药水状态；标记可揭露，职业隐藏期间遮蔽普通发光、到期恢复。包展示检查 `canSee` 和隐蔽；工坊显式 reveal 不越过 `canSee`。受保护伤害与自定义状态有不同事件入口，不能认为任意领地插件会自动保护所有控制。四插件与 ProtocolLib 停服一起更新，不支持热禁用依赖。

## 三、给史莱姆上架一款自制外观

下面做一个名叫 `mint_slime` 的方块外观，再开设 `gel_market` 出售职业、外观和普通补给。服内 OP 默认具有 `mobwardrobe.admin`、`mobshop.admin` 和 `mobcore.admin`。建模、拿主手商品及绑定入口需要人在游戏里操作，控制台可给在线玩家发金币。

### 做模型或导入现成模型

| 做法 | 操作 |
| --- | --- |
| 在服内搭建 | 在空地用绿色方块搭胶身，用另一种方块搭头饰，模型正面朝世界 +Z。站在预期脚底格执行 `/wardrobe mark origin here`。分别看向胶身选区的两个对角方块，执行 `/wardrobe mark 1` 和 `/wardrobe mark 2`，再用 `/wardrobe save mint_slime body 0.125` 保存。每个建筑方块在模型中占 0.125 格。 |
| 让头饰轻轻摆动 | 保留同一个 origin，重新用 mark 1、mark 2 标记头饰选区，看向连接处执行 `/wardrobe mark pivot`。依次执行 `/wardrobe save mint_slime crest 0.125`、`/wardrobe animate mint_slime crest z 12 36`。这表示围绕 Z 轴以 12 度振幅、36 tick 周期摆动。 |
| 从另一台电脑导入 | 服内保存得到 `plugins/MobWardrobe/models/mint_slime.yml`。复制这个文件到另一台服务器的同名路径，执行 `/wardrobe reload`。也可以从仓库的 YAML 模板开始，在 `parts` 下编辑部件的 `pivot`、`motion` 和 `voxels`。[苦力怕模型模板](../mob-wardrobe/src/main/resources/models/creeper.yml) |

每次标记的部件选区各边最多 32 格，体积最多 4096 格，整个成品模型最多 96 个非空气方块。保存同名部件会替换该部件的方块。使用新的模型 ID 可以保留原外观。

工坊模型和本轮技能装饰由平台只发包展示，不生成服务器世界 Display；范围提示仅本人可见。旧恶魂/史莱姆 `ArenaObjects` 机关、普攻 Arrow/Snowball 和临时墙仍真实存在，模型大小不修改玩家命中盒或命中范围。

输入 `/wardrobe preview mint_slime` 查看成品，再输入 `/wardrobe addskin slime mint_slime` 添加为可选皮肤。`/wardrobe list` 的 `slime → …` 一行应包含新模型，原默认模型仍在第一位。若希望全服史莱姆免费使用它作为默认款，改用 `/wardrobe bind slime mint_slime`；默认款随职业取得，付费货架需要使用额外款。在 MobCore 管理的职业上执行绑定会将当前生效的职业定义连同皮肤列表写入本地 `professions.json`。

### 创建货架并交付

下表以保留 `mint_slime` 为额外款为前提，按顺序执行。每次上架前先把对应物品拿在主手，已装备职业的 OP 可使用第 7 格；第 8、9 格分别固定为训练与退出道具。

| 操作 | 游戏内指令 |
| --- | --- |
| 建立店铺草稿 | `/mobshop create gel_market 凝胶补给站` |
| 手持黏液球，上架史莱姆职业 | `/mobshop stock gel_market gel_class profession 190 slime 史莱姆职业` |
| 手持绿色染料，上架已绑定的外观 | `/mobshop stock gel_market mint skin 60 slime mint_slime 薄荷史莱姆` |
| 手持 8 块面包，上架一份有数量的补给 | `/mobshop stock gel_market bread8 item 10 八块面包` |
| 检查商品，向玩家营业 | `/mobshop edit gel_market`，然后 `/mobshop publish gel_market` |
| 看向六格内的柜台方块，设成右键入口 | `/mobshop bind gel_market` |

玩家右键柜台或输入 `/mobshop open gel_market` 即可进店。已拥有史莱姆的 Alex 再获得 70 金币，就能购买外观和一份面包。支付后用 `/mobshop skins slime` 选择 `mint_slime`；面包按保存时的整组物品交付。背包已满时腾出一个空格，然后用 `/mobshop claim` 领取已付款物品。

管理员在 `/mobshop edit gel_market` 中点具体商品，可调价、采用新的主手图标或确认下架。对普通道具使用「采用主手物品」也会替换今后实际发放的整组物品。要暂时关闭全部货架用 `/mobshop hide gel_market`，要取消某个柜台入口就看向该方块执行 `/mobshop unbind`。大厅的 `lobby-roster-060` 用于首次补充商品，现有商品的日常改价走商店编辑界面。

## 四、离线改职业，再同步给服务器

在 Chrome 或 Edge 打开安装包根目录的 `editor.html`。从源码克隆时打开仓库中的同名文件。要修改现有服务器，点「打开目录」选择服务端目录或 `plugins/MobCore/`，也可以「打开文件」选 `professions.json`。远程服务器可先下载该文件，在本机浏览器中编辑。[离线编辑器](../mob-core/src/main/resources/editor.html)

以将骷髅一级基础生命从 294 调到 320 为例。选中骷髅，修改基础属性中的生命，在图鉴里核对技能和当前职业。按需要选择一种交付方式。

| 用途 | 生效步骤 |
| --- | --- |
| 修改一台服的活动配置 | 点「保存配置」。浏览器只读时点「导出 JSON」，把得到的完整文件传回 `plugins/MobCore/professions.json`。OP 执行 `/mobcore reload`，一级骷髅的裸属性可在 `/mobcore stats` 查看。 |
| 给多台服分发同一改动 | 本轮 HTML 冻结，「导出数据包」仍下载历史 `MobArena-skeleton-1.21.4.zip`，不能直接放入 1.21.11 世界。优先导出 JSON 并由当前源码构建器生成新版包；若维护独立补充包，先按[包迁移](pack-1.21.11-migration.zh-CN.md)更新 `pack.mcmeta` 为数据格式 94.1，逐项检查函数/标签，再以自己的新版包名在 `file/MobArena-Gameplay-1.21.11.zip` 之后启用。更新已启用包后 `/minecraft:reload`。不要只改 ZIP 文件名。 |

同一路径的职业由较高优先级的数据包覆盖。本地已经修改或删除的内置职业有更高优先级；如果准备用补充包共享骷髅的配置，应让各服本地的骷髅条目保持发行版默认值。导出包会带职业引用的内联模型、Buff 和动效。该职业引用的原版函数、方块标签、工坊 YAML 模型和客户端图标需要各自随对应包或模型文件同步。[数据包目录与覆盖范例](datapack.md) · [配置字段和单位](../mob-core/CONTRACT.md) · [技能触发与范围](../mob-core/SKILL-RULES.md)

在编辑器可新建、隐藏或删除职业。新增可玩职业后，用第三节的 `profession` 商品流程在商店上架。隐藏后会暂停对外销售，原持有者仍可装备；删除后职业会停用。职业 ID 和技能 ID 用于关联既有解锁与成长，单纯改名请修改显示名。浏览器提示磁盘文件已变化时，可先导出当前草稿，再重新打开磁盘版本以合并两边的修改。

### 查看资源包同源的战场预览

`editor.html` 保留此前同源模型、UV、PNG、动态纹理帧与 Minecraft 1.21.4 方块/粒子取材。本轮冻结 HTML、预览资源和图片，**没有同步 1.21.11 包后端或无减速输入**；游戏包另按 1.21.11 校验原版引用。Chrome/Edge 可阅览本地文件，不需要 CDN、Minecraft 或服务器；WebGL/材质缺失会提示降级。配置读写仍需浏览器授权，网页不会自动访问任意本机路径。

此前 `d9eaa21` 的浏览器检查通过 HTTP 访问当时 HTML；IAB 拒绝 `file://`，未换浏览器绕过限制。该记录不证明本轮直接双击、断网或 1.21.11 客户端画面。本轮没有浏览器/素材同步验收；[历史状态交接](handoff-status-v2.zh-CN.md)与[最新架构交接](handoff-basic-v3.zh-CN.md)分别列边界，不混用结果。

1. 在左侧选职业，在「战场预览」选择「职业技能」「普通攻击」或「模型外观」。选择技能及预览阶数，再点「播放技能」可直接看动画；六格演练直接选第 2–5 格会尝试释放。在画面按住右键后切技能格只准备范围，松开释放，切回 1 取消。也可使用「模拟按住右键」「模拟松开右键」「取消瞄准（切 1）」按钮演练。地面技能准备时移动鼠标可选落点；浏览器键鼠事件与 Minecraft 使用组件不是同一条输入链。
2. 「角色姿态」可选站立、移动演示和潜行。站立使用时装运行时的量化肢体摆动；潜行按玩家 0.6 × 1.5 格的包围盒缩放，站立为 0.6 × 1.8 格。移动是演练位置变化，不代表新的游戏内行走动画。
3. 「武器状态」可选自动，或分别查看普通、出手、强化、强化出手；出手系列按攻速采样六帧模型与姿态，不再只是固定速度流光贴图。普通攻击预览含对应弹体，原生箭的网页网格只是示意。「敌方模型」可切换靶标职业。选择「外观」可看已绑定的内置时装或配置中的内联方块模型。
4. 拖动旋转视角，滚轮缩放，点「重置视角」还原；「放大预览」可扩大画面，按 Esc 或「返回布局」收回。「辅助范围与命中标签」默认关闭，开启后查看编辑用的路径、范围及基础数值；「中央受击框」默认开启，用于区分装饰外壳与真人受击尺寸。

展开「演练场景」可设置技能涉及的条件。「墙位允许建造且无遮挡」控制放墙，「准星内有可拆敌墙」控制拆墙，二者独立；模拟建墙失败不会取消之后可生效的护盾等效果。另有安全落脚、双方对视且无遮挡、冲刺、敌方职业护盾、挥手迎击火球和潜行通过胶垫等条件，按当前技能显示。这些开关是人为设置的场景假设，不会读取服务器地图、保护插件或玩家状态。需要已有 Buff 或技能标签的技能还须先在演练栏触发相应前置，不是勾选安全落脚即可无条件施放。

在「素材 → buffs」可编辑共享状态的名称、说明、机制、强度、颜色、图标、属性与计时规则。「受术者状态 · 计时沙盘」选择样例与「自己/敌方/队友」，点击「附加状态示意」观察受术者特效、强度及倒计时，或「清空沙盘状态」。施放带光环的技能后，拖动「敌方距光环中心」和「本人移动（固定/跟随对照）」检查递减、进出范围与尾效；固定光环留在施放点，跟随光环随本人移动。沙盘状态不写入职业配置或玩家存档。

时装画面展示加载资源包的旁观者第三人称造型，不是原版生物实体被替换后的碰撞模型，也不是穿戴者本地 F5 的画面。内置时装、武器、施法网格和恶魂、史莱姆机关使用与游戏相同的资源；自定义内联体素模型按其方块与动作配置绘制。外部工坊 YAML、第三方模型或未内嵌的材质不会仅凭模型 ID 自动载入，需在游戏验证，或先将支持的内联模型放进配置。

网页没有运行 Minecraft 或服务端战斗引擎。场景、路线、粒子、光照、命中数字、Buff 条件和护盾都属模拟；基础伤害不包含完整抗性/穿透结算，临时墙不检查真实地图保护。只对精确白名单中的恶魂/史莱姆函数演示独立机关，碰撞后的沙盘状态不代表函数成功、真实 `tag` 或受保护伤害通过。未知函数与 Fabled 提示由服务器执行。安全传送、多人视线、碰撞、声音和 TPS 均须进服确认。新配置不会自动重建素材；未来改美术须另行授权并按[同步流程](../art/README.md#离线战场预览与同步)操作，本轮不要运行同步器。

## 五、重载与故障定位

| 现象或改动 | 检查与操作 |
| --- | --- |
| MobCore/工坊缺失或全部展示没有启用 | 先 `/plugins` 和 `/mobplatform`，核对四插件同版、完整指定 ProtocolLib 与 Paper 1.21.11。看 Platform 初始化的第一条异常，不把重复禁用 Core 当修复。codec 对服务器版本严格门禁，不能在旧 Paper 上强行启用。 |
| 按住右键没有进入职业输入或提示客户端版本不支持 | 确认实际客户端为稳定 1.21.11（协议 774）并检查 ViaVersion 等转换后的实际协议；核对 Paper `USE_EFFECTS` API。组件失败会移除 Consumable 并拒绝输入，不装旧减速 carrier 或添加移动倍数补偿。 |
| 改了技能字段或本地模型绑定，数值还是旧的 | 保存生效用的 `plugins/MobCore/professions.json` 后运行 `/mobcore reload`，按返回的字段路径修正错误。成功重载会清理之前的临时范围、Buff 和冷却，选在两局之间操作。 |
| 地表条件、数据包函数或包内职业没有更新 | 使用 `/minecraft:reload`，再查看 `/minecraft:datapack list enabled` 和 `/mobcore datapack`。确认世界名、ZIP 根层的 `pack.mcmeta`、资源 ID 和包顺序。 |
| 商店显示空白或某个商品不见了 | OP 打开 `/mobshop edit <店ID>` 检查是否上架及营业。核对职业 ID 和隐藏状态；外观商品须绑定该职业且属于额外款。修改 MobShop 的 `config.yml` 后执行 `/mobshop reload`。 |
| 玩家具备职业但外观仍是原人物 | 用另一名玩家观察，或从外观菜单点望远镜。OP 用 `/wardrobe list` 检查绑定；若新拷入了 YAML，先 `/wardrobe reload`。核对 ProtocolLib 是否启用以及模型 ID、YAML 文件名是否一致。 |
| 出现数字生命条，技能却是原版物品或还显示红心 | 在生存/冒险模式核对 1.21.11 资源包、下载原始 ZIP、SHA-1 和 UUID。手动加载才用 `/mobcore icons local`。本轮未注入核心 shader；其他资源包覆盖字体/HUD、GUI 缩放或坐骑行数也需客户端排查，不保证可隐藏所有原版 HUD。 |
| 玩家买完想施法，提示未装备或未解锁 | 用 `/mobshop mine` 确认所有权，`/mobshop equip <职业ID>` 装备，再看 `/mobcore status` 和 `/mobcore skills`。金币、职业经验、技能点和施法资源分别计数。 |
| 撤 OP 或从旧开发版升级后英雄自动卸下 | 先确认这是永久解锁还是 OP 临时试用。MobShop 用 `/mobshop mine` 检查购买记录；独立 MobCore 中，已经安装过 0.9.0 选择器但没有保存来源的进阶英雄会保守卸下。核实原分配后由管理员用 `/mobcore assign <玩家> <职业ID>` 重新确认，不要删除迁移标记或批量授予 OP。经验与技能等级不会因此清空。 |
| 状态没有在面板或身上显示 | 先 `/mobcore effects` 看是否真的承受状态，检查个人 toggle 和核心 config.yml 的呈现开关。粒子按状态/距离/观察者上限限流，不保证全量显示。隐蔽还需检查本轮配套 MobWardrobe/ProtocolLib；旧工坊没有新增 visibility API。 |

## 六、升级、备份与跨电脑恢复

只在另一台电脑继续开发，可以克隆仓库、取同一版本并使用仓库里的默认配置。要把**现有服务器**一起迁移，还需在正常停服后复制以下数据，尤其是同一时点的商店数据库与玩家存档。

| 同步对象 | 保存的状态 |
| --- | --- |
| 四个插件与指定 ProtocolLib、当前两份 ZIP | 保存实际部署的版本和 SHA-256 清单，区分候选件与旧试玩 bundle。API/Engine 已含在 Platform，不独立部署。 |
| `plugins/MobCore/` | 活动职业配置、管理过的 ID、迁移标记、旧配置备份 |
| `plugins/MobShop/` | `config.yml` 和 SQLite 数据库，含金币、商品、入口、解锁、已装备职业、外观选择、待领取物品；停服后按目录复制也涵盖现有 SQLite 辅助文件 |
| `plugins/MobWardrobe/` | 工坊模型 YAML、职业绑定配置与 `equipped.yml` |
| 所有正在使用的世界目录和 `server.properties` | 主世界数据包、地图及柜台位置、记分板、玩家存档；玩家数据保存职业等级、技能点、快捷栏暂存物品及物品领取标记。配置保留世界名和资源包下发设置 |

升级本轮先停服备份，再更新 Paper/Java 目标、四插件、指定 ProtocolLib 与两份 1.21.11 ZIP，移走旧玩法包、更新最终资源包 SHA-1。Paper 世界升级与插件升级分别有风险；回退必须恢复升级前完整世界、数据库、配置与对应二进制，不能直接在新存档上降版。

保留原服 `professions.json` 与历史迁移标记。旧前置迁移先进入准确 pre-status 默认目录，再执行状态重做：只有整套匹配旧默认且共享 Buff 未自改才更新，名称/皮肤/隐藏状态保留。首次备份 `professions.before-0.9.0-status-v2.json`，示例 `examples/professions-0.9.0-status-v2.json`，标记 `roster-0.9.0-status-v2.applied`；不删除标记强迫迁移。重开后另验原购买、成长、数据包与依赖。本轮晋阶事务支架不替换现行等级/技能点存档。

普攻迁移使用 `roster-0.9.0-basic-v3.applied`、备份 `professions.before-0.9.0-basic-v3.json` 与示例 `examples/professions-0.9.0-basic-v3.json`。整份 weapon 除名称外仍匹配旧默认才更新；其他规则自改保留整份武器，不逐字段覆盖，暂存原物不改。凋零/远古守卫者/恶魂射程仅旧武器与旧值均匹配时改为 8/7.67/8 格；技能、解锁、成长和删掉的职业不重写。不要删标记迫迁。独立 Core 也须安装 MobPlatform + 指定 ProtocolLib `5.5.0-dev-20261124`。无使用减速、按住/松开、包展示和图形显示尚待 1.21.11 原版客户端验收，旧权限/状态记录不能代替。

独立 MobCore 的职业来源保存在玩家 PDC 中：`mobcore:selection-source` 为 `assigned`、`starter` 或 `trial`。选择器出现前的旧目录升级时会生成 `plugins/MobCore/selection-before-0.9.applied`，用于保留原有明确分配。已经有 `roster-0.9.0.applied` 的目录不再自动认定无来源的进阶英雄为永久分配；普通玩家登录时先卸下，将原 ID 留在 `mobcore:legacy-pending-profession` 待管理员确认。不要单独复制玩家数据而丢失插件目录中的迁移标记。完整策略和待验收场景见[0.9.0 交接](handoff-0.9.0.zh-CN.md)。
