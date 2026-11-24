# MobArena 项目与源码导读

MobArena 是 Minecraft Java 版的职业对战插件套件。玩家在大厅购买职业，装备对应生物的外观，用固定六格快捷栏进行战斗。v0.9.0 面向 Paper 1.21.4、Java 21 和原版客户端。26 个职业共用 1 个被动、4 个主动的操作布局，其中一些职业会在姿态或交易窗口中临时替换同槽技能。玩法数据包负责加载内容和原版函数，三个 Java 插件分别管理商店、战斗与外观。[玩家职业手册](roster-guide.md) · [安装和操作](operations.zh-CN.md)

## 三个插件各自负责什么

| 模块 | 负责的状态与接口 | 源码入口 |
| --- | --- | --- |
| MobShop | 服务器金币、商店与货架、职业及皮肤所有权、当前装备和实物交付。通过 `ProfessionEquipEvent` 通知战斗插件，通过可选的工坊接口预览或穿戴模型。可单独运行。 | [MobShopPlugin](../mob-shop/src/main/java/dev/mobarena/shop/MobShopPlugin.java) · [ShopStore](../mob-shop/src/main/java/dev/mobarena/shop/ShopStore.java) · [WardrobeBridge](../mob-shop/src/main/java/dev/mobarena/shop/WardrobeBridge.java) |
| MobCore | 载入职业目录，向商店和工坊发布同一组职业 ID，处理面板、技能、成长与生命显示。接入商店时从商店恢复已装备职业，独立运行时由 OP 指派。 | [MobCorePlugin](../mob-core/src/main/java/dev/mobarena/core/MobCorePlugin.java) · [PluginLinks](../mob-core/src/main/java/dev/mobarena/core/PluginLinks.java) |
| MobWardrobe | 解析方块模型、动作和职业皮肤绑定，记录正在穿戴的外观，为观察者绘制模型。依赖 ProtocolLib 5.4.0。 | [MobWardrobePlugin](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/MobWardrobePlugin.java) · [ModelCatalog](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/ModelCatalog.java) · [RenderEngine](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/RenderEngine.java) |

默认职业由 MobCore 自己执行。服务器已经安装 Fabled 时，可在某项技能效果中使用 `type: fabled` 和技能 ID。适配器找到该玩家在 Fabled 中学会的技能后，调用 Fabled 的施法接口；设计这种技能时还需配置 Fabled 端的学习与施放条件。[可选适配器](../mob-core/src/main/java/dev/mobarena/core/PluginLinks.java) · [配置契约](../mob-core/CONTRACT.md)

## 跟一次玩家操作读源码

1. **买职业。** 商店的确认页再次检查商品能否出售。进入 `ShopStore.buy` 后，在同一个 SQLite 事务内重读商店与商品、检查所有权、按余额条件扣款，再写入解锁记录。实物购买在事务中写入待领包裹，领取时把物品和收据一同保存到玩家存档，再确认数据库包裹已交付。购买职业成功后，玩家可到「我的职业」选择装备。[交易实现](../mob-shop/src/main/java/dev/mobarena/shop/ShopStore.java) · [确认、领取与装备](../mob-shop/src/main/java/dev/mobarena/shop/MobShopPlugin.java)
2. **装备与进场。** `MobShopPlugin.equip` 检查玩家已解锁，写入当前职业，尝试穿戴选定皮肤或默认皮肤，再发装备事件。MobCore 收到事件后，通过 `select` 恢复该职业的资源、更新属性、登记周期被动并刷新快捷栏。登录和重生也通过 `restore` 读取当前选择。前六格原有物品暂存在同一玩家存档中，职业栏由 `FixedHotbar` 接管和归还。[装备事件](../mob-shop/src/main/java/dev/mobarena/shop/ProfessionEquipEvent.java) · [选职与恢复](../mob-core/src/main/java/dev/mobarena/core/MobCorePlugin.java) · [快捷栏暂存](../mob-core/src/main/java/dev/mobarena/core/FixedHotbar.java)
3. **施法。** 第 2–5 格对应技能槽 1–4。`SkillItems` 接收切栏和右键，为选中的主动技能准备右键确认，指向技能会显示本人可见的瞄准范围。引擎根据当前 Buff 决定这个槽位使用哪个技能。`SkillEngine.activate` 检查阶数、数据包依赖、冷却和起手条件，获取合法落点后扣资源并启动冷却。直施按顺序执行效果；区域技保存范围、生命周期与命中策略，在各次扫描时对候选者判定。范围技成功起手后仍可被对手躲掉。[输入与技能卡](../mob-core/src/main/java/dev/mobarena/core/SkillItems.java) · [发动与范围扫描](../mob-core/src/main/java/dev/mobarena/core/SkillEngine.java) · [范围与选目标](../mob-core/src/main/java/dev/mobarena/core/SkillSpace.java)
4. **命中与成长。** 内置伤害通过 `StatCombat` 进入 Bukkit 伤害事件，再结算抗性、护盾等。后续吸血和命中反应等到原伤害处理后再分派，并复核取消状态。有效普攻可触发攻击者的 `attack` 被动，受击者可触发 `hurt`。有效击杀按职业配置授予经验。等级、技能点、技能阶数和战斗资源由 `CombatState` 保存。猪灵的战斗金粒也走战斗资源逻辑，商店钱包由 MobShop 单独保存。[伤害与击杀](../mob-core/src/main/java/dev/mobarena/core/StatCombat.java) · [属性和成长](../mob-core/src/main/java/dev/mobarena/core/CombatState.java)

5. **承受状态与光环。** `SkillStatus` 在有界仓库中保存共享状态的来源、强度、层数、真实到期时间和周期伤害时钟；`StatusApplyEvent` 在新增/改变状态时提供取消入口。`AuraFields` 复用区域空间判定，按区域/效果发独立 lease；距离强度与条件按 `area.every` 更新，几何退出逐 tick 释放成零或 `linger` 时长。`StatusPresentation` 统一整理状态、原版药水和盾，`StatusHud` 向本人发送两条私有 BossBar，`StatusParticles` 按预算绘制受术者机制特效。`RenderMask` 只改旁观者包，不改变原版药水与服务器实体旗标。[状态仓库](../mob-core/src/main/java/dev/mobarena/core/SkillStatus.java) · [来源光环](../mob-core/src/main/java/dev/mobarena/core/AuraFields.java) · [状态指南](status-effects.zh-CN.md)

## 内容从仓库怎样进入服务器

内置职业的可编辑源文件是 `mob-core/src/main/resources/professions.json`，包含 professions、buffs、visuals、models 四组条目。构建工具把每项拆成独立资源，连同手写的原版函数和方块标签生成服务端 ZIP。客户端 ZIP 另行生成，内容包括技能图标、升阶方格、冷却数字和玩家心形材质。修改职业后也要同步离线编辑器的内嵌示例与图标，完整构建顺序见 README。[内置配置](../mob-core/src/main/resources/professions.json) · [服务端包构建器](../tools/build_datapack.py) · [客户端包构建器](../tools/build_skill_pack.py) · [编辑器同步](../tools/sync-editor-icons.py) · [构建步骤](../README.md#从源码构建)

服务器启动或重载职业时，`PackRoster` 从 Mojang 当前启用的数据包读取条目。同一路径的覆盖顺序由原版资源管理器决定。MobCore 对照捆绑原件保留本地已修改或已删除的内置条目。只由数据包新增的职业会随包停用而消失，除非它已被写为本地配置。解析、引用和 Paper 材质等校验通过后，MobCore 向工坊发布模型与绑定，向商店发布职业展示信息，再切换战斗目录。成功重载会重置临时战斗状态并重新应用在线玩家的职业。[资源覆盖](../mob-core/src/main/java/dev/mobarena/core/PackRoster.java) · [目录解析](../mob-core/src/main/java/dev/mobarena/core/CatalogReader.java) · [旧配置迁移](../mob-core/src/main/java/dev/mobarena/core/RosterUpgrade.java) · [数据包扩展说明](datapack.md)

**以史莱姆的折墙跳弹为例。** 职业 JSON 中的 `slime.skills.bank_shot` 配置施法方式、冷却、各阶伤害和函数 ID。原版函数召唤带种类、归属和强度标签的 `item_display`。MobCore 收到实体加入事件后登记胶弹，在后续 tick 沿轨迹检查命中，根据被撞击的方块面计算反射方向，再交给战斗结算。调整冷却改职业配置，调整召唤表现改函数，调整折射或碰撞规则改 `ArenaObjects`。网页中的演示单独绘制，修改轨迹时也要更新相应预览。[胶弹函数](../datapack/data/mobarena/function/skills/slime/bank_shot.mcfunction) · [函数分派](../mob-core/src/main/java/dev/mobarena/core/PackSkills.java) · [机关行为](../mob-core/src/main/java/dev/mobarena/core/ArenaObjects.java) · [离线编辑器](../mob-core/src/main/resources/editor.html)

机关附带状态定义在数据包 `mobarena.status/...` 标签中，出生时冻结本次 AD/AP 强度，仅在受保护伤害成功后按 direct/bank/fooled/return 等作用域施加，不在创建时给准星目标提前挂状态。浏览器素材导出读取同一份标签，碰撞后写独立示意状态，函数并不被当成真实执行。普通玩家合法反弹可走包内受控 `applyObjectStatus`，不放宽公开英雄施法入口。伤害与状态事件能同步切职，回调后须复核 Field、Zone、待施状态和触发链，防止旧逻辑继续执行。

公共实体造型绑定在 `cast-models.json`，网格由美术生成器生成，运动 profile 由 `CastVisuals` 与网页渲染器分别执行同一公式。表现实体没有攻击权威，模型缩放、抬升、旋转不能替代 `area` 的命中/遮挡；特殊骨镖折返与环桩分支保留。编辑普通粒子用职业 `visuals`，修改三维网格或运动则更新美术源与资源包，随后同步 HTML。[特效绑定](../mob-core/src/main/resources/cast-models.json) · [公共展示](../mob-core/src/main/java/dev/mobarena/core/CastVisuals.java)

## 哪些数据需要随服务器迁移

| 数据所在地 | 包含什么 | 对开发的影响 |
| --- | --- | --- |
| `plugins/MobCore/` 与世界的 `datapacks/` | 本地职业配置、迁移记录、已管理 ID、管理员安装的数据包 | 同一个职业 ID 连着商店所有权、等级和技能存档。给旧职业改名可改展示名，变更 ID 需要单独处理数据迁移。 |
| `plugins/MobShop/shop.db` | 钱包、货架、商店入口、购买和装备记录、待领包裹 | 修改默认商店会影响新服；给旧服补货使用有标记的迁移，以便保留管理员自行改价或下架的商品。 |
| 世界的玩家存档 | 玩家库存及插件 PDC（持久化数据容器）。包括按职业保存的成长、按职业和资源类型保存的资源、快捷栏暂存物和实物收据 | 迁移现有服务器时，应一起备份玩家存档和插件数据库。切换电脑做源码开发时可从空存档开始。 |
| `plugins/MobWardrobe/` | 本地模型 YAML、职业绑定和 `equipped.yml` 中的穿戴选择 | 商店决定玩家有权使用哪些外观；工坊负责恢复选定外观并渲染。MobCore 管理的职业绑定通过核心目录更新。 |
| 服务器进程内存 | 活动区域、投射物、Buff、效果标签、职业护盾、冷却和外观渲染实体 | 这些临时状态有独立的失效与清理路径。新增效果应检查换职、死亡、退出与资源重载时的行为。 |

## 改功能时从哪里入手

| 想做的改动 | 应查看的实现 |
| --- | --- |
| 新增触发条件、效果类型或范围 | `Model` 定义结构，`CatalogReader` 校验字段和引用，`SkillEngine` 执行，`SkillSpace` 和 `AreaMarker` 提供空间判定与预览。同步修改 HTML 的编辑控件、输入校验及演示，并更新作者使用的契约。[数据模型](../mob-core/src/main/java/dev/mobarena/core/Model.java) · [范围轮廓](../mob-core/src/main/java/dev/mobarena/core/AreaMarker.java) · [技能规则](../mob-core/SKILL-RULES.md) |
| 修改血条、攻击或治疗公式 | 属性和成长在 `CombatState`，伤害与护盾在 `StatCombat`。数字血条从实际生命值、原版吸收和职业护盾组合显示。图标与数值显示可分别核对。[HealthHud](../mob-core/src/main/java/dev/mobarena/core/HealthHud.java) · [属性配置](../mob-core/CONTRACT.md) |
| 新增状态机制、免疫/净化或受术者 UI | 修改 `SkillStatus` 的动作与数值结算入口，同步 `CatalogReader`、`StatusPresentation`、`StatusParticles` 和 HTML 编辑/沙盘；只新增名称不代表该机制可执行。光环归属由 `AuraFields` 管理，同步 `tools/object_status_rules.py` 时确认与机关标签格式一致。[状态事件](../mob-core/src/main/java/dev/mobarena/core/StatusApplyEvent.java) |
| 增加时装部件或改变其他玩家看到的外观 | `RenderRig` 为体素创建 `BlockDisplay` 并更新姿态；`RenderEngine` 按跟踪关系选取观察者；`RenderMask` 通过 ProtocolLib 向相应观察者发送遮蔽真人与装备的显示数据。战斗始终作用于玩家实体，模型尺寸不会改变原版玩家碰撞箱。[体素渲染](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/RenderRig.java) · [观察者遮蔽](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/RenderMask.java) |
| 修改交易、加入货币或新的实物交付方式 | 从 `ShopStore` 的表和事务开始，核对 `MobShopPlugin` 确认页、领物流程及重试路径。当前货币在 SQLite 内部结算。[商店持久化](../mob-shop/src/main/java/dev/mobarena/shop/ShopStore.java) |

## 线程、性能与验证范围

战斗、商店命令和库存操作沿 Bukkit 事件与同步调度器运行。周期被动登记下一次到期 tick，活动区域按各自配置扫描。持续区域与场上机关分开计数，每类上限均为全服 256 个、每名施法者 12 个。恶魂与史莱姆共用机关配额。函数和标签的依赖按需缓存，资源重载时清空。显示更新也消耗服务器时间，例如属性同步每 5 tick 检查已选职玩家，数字生命条每 2 tick 刷新，工坊每 tick 更新穿戴者及预览。排查某张地图上的 TPS 时，应记录这些对象的数量、函数调用频率与实际 tick 耗时。[技能调度](../mob-core/src/main/java/dev/mobarena/core/SkillEngine.java) · [数据包开销](datapack.md#执行开销)

### 0.9.0 英雄名册、武器与时装

名册通过独立的 InventoryHolder 路由每位玩家的点击。浏览不写入存档，确认时重新检查商店所有权或当前 OP 身份，按原装备途径切职。OP 试用只改变当前选择。六格职业栏和 OP 的训练、退出两个槽位各有暂存记录，角色退出时回填。[单人名册](../mob-core/src/main/java/dev/mobarena/core/HeroSelection.java) · [快捷栏暂存](../mob-core/src/main/java/dev/mobarena/core/FixedHotbar.java)

技能命中和外观有不同的职责。骷髅 Q 的可见骨镖缩小 25%，实际命中半径仍为 0.8 格。R 中央柱和环带共享一次命中记录。以下客户端/同场结果是状态重做前的历史阶段记录，不代表本轮新 Buff、实体造型、UI 或迁移已经实服验收：对中央、间隙、环带及外侧四个站位测试，只有中央和环带受伤；双客户端检查过 OP 试用、普通玩家锁定、升级按钮以及原第 8、9 格恢复。本轮验证范围另见[状态阶段交接](handoff-status-v2.zh-CN.md)。

### 0.8.0 技能显示与实测

私有提示使用可重复利用的线段模型、圆环平面与墙格线框。准星保持不动时仍定期检查环境，敌人临时立墙也能改变折返点。施法后的公共模型交给原版客户端插值，权威位置、视线和受击次数由同一服务端战斗循环维护。个人 HUD 对读数取显示精度，只在内容变化时重新排版，按原节奏续显。临时掩体记录最近的到期 tick，平时直接跳过过期扫描。[瞄准轮廓](../mob-core/src/main/java/dev/mobarena/core/AimOverlay.java) · [施法模型](../mob-core/src/main/java/dev/mobarena/core/CastVisuals.java) · [Paper 展示实体和插值](https://docs.papermc.io/paper/dev/display-entities/)

同一台 Paper 1.21.4 服务器连接施法者和旁观者，用骷髅 Q 对空地瞄准。切格后站定 2 秒，再间隔 450 毫秒转向 11.25°，共 8 次，最后取消瞄准。下表使用已启用发行资源包的客户端，计数只包含私有提示的实体和客户端更新包。未装包时，Q 的虚线使用 34 个私有原版材质线段及标记。

| 指标 | 0.7.0 | 0.8.0 |
| --- | ---: | ---: |
| 创建的提示实体 | 42 | 3 |
| 站定时的位置或元数据更新 | 0 | 0 |
| 转向时的位置更新 | 420 | 20 |
| 转向时的元数据更新 | 336 | 8 |
| 旁观者收到的提示实体 | 0 | 0 |

在单独的平地试验中，两端都收到同一个骨镖显示物的往返轨迹。骨镖中心与瞄准线同在脚底以上 1.25 格，完整越过一格矮墙，悬在胸前的方块可以挡住。去程撞石墙和玩家释放的雪垛均在墙面前折返，墙后目标伤害为零。飞过后新加的墙也能截掉回程。骨桩由两个显示物组成，测试玩家穿过整圈，两端到期清除。这个测试测量显示实体、网络更新和战斗行为，多人混战的 TPS 仍需按实际地图与负载测量。

v0.7.0 在本机 Paper 1.21.4 上用两个协议客户端核对过切格加点、手持装备包及瞄准实体的接收者。实测骷髅在 13.5 格命中、15.25 格未中，流浪者在 15.5 格命中、17.25 格未中；阻挡在两者射程内的实心墙均能挡住箭。跨维度和重连后，生物头顶的血条重新显示且每个目标只有一条。OP 取得和失去测试徽章时，原第 8 格物品能恢复。多人实战平衡与高负载 TPS 仍需在目标地图测量。

v0.6.0 发布时已验证 Java 21 编译、原版 1.21.4 资源覆盖与函数命令解析、真实 SQLite 旧库升级与购买，以及 Chrome 中全部 140 项技能的离线渲染。这些检查覆盖构建、数据和界面；该版本尚无 Paper 多人对局、客户端收包表现、平衡或 TPS 的实测结论。迁移 Paper 版本时尤其要核对 `PackRoster` 的 Mojang 映射反射入口、`PackSkills` 的原版函数索引、ProtocolLib 的实体数据包字段，以及两类资源包各自的格式号。[v0.6.0 发布说明](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/v0.6.0)
