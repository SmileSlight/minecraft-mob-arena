# MobArena 项目与源码导读

MobArena 是 Minecraft Java 版的职业对战插件套件。玩家在大厅购买职业，装备对应生物的外观，用固定六格快捷栏进行战斗。本轮 0.9.0 候选版面向 **Paper / 原版客户端 1.21.11、Java 21**。26 个职业各有 1 个被动、4 个主动，部分姿态或交易窗口临时替换同槽技能。数据包负责内容、原版函数和地表标签；四个插件负责共享平台、商店、战斗与外观。本页区分本轮迁移与旧版本记录，不代表真服验收。[玩家职业手册](roster-guide.md) · [安装和操作](operations.zh-CN.md) · [本轮交接](handoff-basic-v3.zh-CN.md)

## 四个插件与两个纯 Java 模块

| 模块 | 负责的状态与接口 | 源码入口 |
| --- | --- | --- |
| MobPlatform | 一个共享 `CombatTicker`、主线程守卫、事件总线、生命周期 scope 和只发包的 Display 渲染器。将纯 API/Engine shade 在同一平台类加载器；Core 与工坊必须依赖平台，不各带一份纯模块。硬依赖指定 ProtocolLib。 | [MobPlatformPlugin](../mob-platform-paper/src/main/java/dev/mobarena/platform/MobPlatformPlugin.java) · [包渲染器](../mob-platform-paper/src/main/java/dev/mobarena/platform/display/PacketDisplayRenderer.java) |
| MobShop | 服务器金币、商店与货架、职业及皮肤所有权、当前装备和实物交付。通过 `ProfessionEquipEvent` 通知战斗插件，通过可选的工坊接口预览或穿戴模型。可单独运行。 | [MobShopPlugin](../mob-shop/src/main/java/dev/mobarena/shop/MobShopPlugin.java) · [ShopStore](../mob-shop/src/main/java/dev/mobarena/shop/ShopStore.java) · [WardrobeBridge](../mob-shop/src/main/java/dev/mobarena/shop/WardrobeBridge.java) |
| MobCore | 载入职业目录，向商店和工坊发布同一组职业 ID，处理面板、技能、当前成长存档与 Paper 伤害适配。硬依赖 MobPlatform 和指定 ProtocolLib；接入商店时恢复有资格的已装备职业，无商店时由 OP 指派。 | [MobCorePlugin](../mob-core/src/main/java/dev/mobarena/core/MobCorePlugin.java) · [PaperActors](../mob-core/src/main/java/dev/mobarena/core/PaperActors.java) · [PluginLinks](../mob-core/src/main/java/dev/mobarena/core/PluginLinks.java) |
| MobWardrobe | 解析方块模型、动作和职业皮肤绑定，记录正在穿戴的外观，为观察者创建平台包展示 handle。硬依赖 MobPlatform 和指定 ProtocolLib。 | [MobWardrobePlugin](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/MobWardrobePlugin.java) · [ModelCatalog](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/ModelCatalog.java) · [RenderEngine](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/RenderEngine.java) |

| 纯模块 | 契约或实现 | 运行关系 |
| --- | --- | --- |
| `mob-combat-api` | `CombatActor` / `HealthBackend`、属性与来源修正、伤害请求/帧/结果、事件、scope/lease、技能/资源/冷却、几何、VFX 与晋阶结构。 | 不依赖 Bukkit 或 ProtocolLib；供插件和纯域实现共用。 |
| `mob-combat-engine` | `MutableCombatActor`、`OwnedHealthBackend`、`DirtyStatBlock`、`DamagePipeline`、`ShieldStack`、`ScopedEventBus`、`CombatTicker`、扫掠 AABB/虚拟弹体、`SkillPipeline` 与晋阶事务。 | 纯 Java 实现，由 MobPlatform 打包。虚拟弹体、通用技能和晋阶事务的存在不代表现有全职业逻辑都已迁入。 |

本轮 ProtocolLib 固定为编译坐标 `net.dmulloy2:ProtocolLib:5.5.0-dev-20261124`，对应 JAR 内 `5.5.0-SNAPSHOT`；不可用旧稳定 5.4.0 或任意开发二进制替代。[上游与 SHA-256](dependencies-1.21.11.zh-CN.md)

### 共享时钟与生命周期

`MobPlatformPlugin.require(dependent)` 取得已启用的匹配平台；`guard()`、`ticker()`、`events()`、`scope(owner)` 和 `displays()` 只在 Paper 主线程使用。一个重复 Bukkit timer 驱动以下固定顺序：

```text
INPUT -> STATUS -> PROJECTILE -> SKILL -> RESOURCE -> PRESENTATION -> CALLBACK -> NETWORK_FLUSH
```

Core 的 `PaperCombatLoop` 将周期任务和 `nextTick` 注册在平台上：原生伤害确认/输入在 INPUT，状态与护盾到期在 STATUS，普攻弹体及技能区域在 PROJECTILE，技能时间线在 SKILL，属性资源在 RESOURCE，HUD/特效及工坊在 PRESENTATION，命中反应在 CALLBACK，展示包最后统一刷新。工坊登录/重生的个别一次性 Bukkit 调度仍保留，不应把“共享重复时钟”写成“整个仓库没有其他调度”。新任务须带 scope；注销、换职或重载后关闭作用域，延迟事件还须复核演员与当前目录 lease。[时钟](../mob-combat-engine/src/main/java/dev/mobarena/combat/engine/tick/CombatTicker.java) · [Core 适配](../mob-core/src/main/java/dev/mobarena/core/PaperCombatLoop.java)

默认职业由 MobCore 自己执行。服务器已经安装 Fabled 时，可在某项技能效果中使用 `type: fabled` 和技能 ID。适配器找到该玩家在 Fabled 中学会的技能后，调用 Fabled 的施法接口；设计这种技能时还需配置 Fabled 端的学习与施放条件。[可选适配器](../mob-core/src/main/java/dev/mobarena/core/PluginLinks.java) · [配置契约](../mob-core/CONTRACT.md)

## 跟一次玩家操作读源码

1. **买职业。** 商店的确认页再次检查商品能否出售。进入 `ShopStore.buy` 后，在同一个 SQLite 事务内重读商店与商品、检查所有权、按余额条件扣款，再写入解锁记录。实物购买在事务中写入待领包裹，领取时把物品和收据一同保存到玩家存档，再确认数据库包裹已交付。购买职业成功后，玩家可到「我的职业」选择装备。[交易实现](../mob-shop/src/main/java/dev/mobarena/shop/ShopStore.java) · [确认、领取与装备](../mob-shop/src/main/java/dev/mobarena/shop/MobShopPlugin.java)
2. **装备与进场。** `MobShopPlugin.equip` 检查玩家已解锁，写入当前职业，尝试穿戴选定皮肤或默认皮肤，再发装备事件。MobCore 收到事件后，通过 `select` 恢复该职业的资源、更新属性、登记周期被动并刷新快捷栏。登录和重生也通过 `restore` 读取当前选择。前六格原有物品暂存在同一玩家存档中，职业栏由 `FixedHotbar` 接管和归还。[装备事件](../mob-shop/src/main/java/dev/mobarena/shop/ProfessionEquipEvent.java) · [选职与恢复](../mob-core/src/main/java/dev/mobarena/core/MobCorePlugin.java) · [快捷栏暂存](../mob-core/src/main/java/dev/mobarena/core/FixedHotbar.java)
3. **普攻与施法。** `SkillItems` 记录职业物品的原版持续使用与切栏输入，`NoSlowUse` 通过 1.21.11 的 `USE_EFFECTS` 设置无使用减速；`RightUsePackets` 主线程捕获松开包，Paper 停止使用事件为去重后备。第 1 格右键由 `StatCombat.basicAttack` 按有效攻速限频。第 2–5 格直接选中在下一 tick 尝试施法；若先在 1 格持右键切格则先显示本人可见的范围，松开后下一 tick 尝试，回 1 立即取消提示与待释放请求。Ctrl+选格优先升级。当前 `SkillEngine.activate` 检查阶数、数据包依赖、冷却与条件后扣资源、启动冷却和执行效果，不因纯域 `SkillPipeline` 已存在就假定全部职业已使用它。范围技起手后仍可被躲掉；资格、英雄或输入生命周期变更后旧事件不能继续施法。[输入](../mob-core/src/main/java/dev/mobarena/core/SkillItems.java) · [原生无减速组件](../mob-core/src/main/java/dev/mobarena/core/NoSlowUse.java) · [技能引擎](../mob-core/src/main/java/dev/mobarena/core/SkillEngine.java)
4. **命中与成长。** `StatCombat` 使用纯域管线准备伤害，但保留 Bukkit 原生可取消事件和 Paper 扣血权威。原事件执行后，在 INPUT 读取实际生命/吸收变化，以 `DamageCommit.nativeObserved` 确认结果；仅确认的生命伤害生成飘字。CALLBACK 再复核 source/target lease、目录和职业来源后执行吸血、`attack` / `hurt` 反应，取消或失效结果不授予反应。有效击杀按现有职业配置授经验；等级、技能点、技能阶数和战斗资源仍由 `CombatState`/名册保存，猪灵战斗金粒与商店钱包分开。[Paper 伤害适配](../mob-core/src/main/java/dev/mobarena/core/StatCombat.java) · [原生读数](../mob-core/src/main/java/dev/mobarena/core/NativeDamageObservation.java) · [当前成长](../mob-core/src/main/java/dev/mobarena/core/CombatState.java)

5. **承受状态与光环。** `SkillStatus` 在有界仓库中保存共享状态的来源、强度、层数、真实到期时间和周期伤害时钟；`StatusApplyEvent` 在新增/改变状态时提供取消入口。`AuraFields` 复用区域空间判定，按区域/效果发独立 lease；距离强度与条件按 `area.every` 更新，几何退出逐 tick 释放成零或 `linger` 时长。`StatusPresentation` 统一整理状态、原版药水和盾，`StatusHud` 向本人发送两条私有 BossBar，`StatusParticles` 按预算绘制受术者机制特效。`RenderMask` 只改旁观者包，不改变原版药水与服务器实体旗标。[状态仓库](../mob-core/src/main/java/dev/mobarena/core/SkillStatus.java) · [来源光环](../mob-core/src/main/java/dev/mobarena/core/AuraFields.java) · [状态指南](status-effects.zh-CN.md)

### 两种生命权威不能混用

| 提交模式 | 谁修改生命 | 当前用途 |
| --- | --- | --- |
| `OWNED_HEALTH` | 纯域管线调用 `HealthBackend.commit`，由 `OwnedHealthBackend` 保存生命和死亡结果。 | Engine 的独立演员/fixture；是后续完全受控玩法的实现基础，不是当前 Core 的全量生命系统。 |
| `NATIVE_OBSERVED` | Paper 原生伤害修改 HP；适配层提交确认的 `healthDamage`、`absorbedDamage` 和 `remainingHealth`，管线不再调用后端扣血。 | 本轮 Core；`PaperActors` 暴露 native-backed 读数和 lease，不允许用 owned 提交再次扣血。 |

API 的 `ClassNode`、`ClassProfile`、`SkillBinding`、`MigrationPolicy` 与 Engine 的 `AdvancementTransaction`/`ClassState` 为后续职业晋阶提供可回滚事务边界。目前没有把这套事务接到现有在线名册/PDC 成长，不改变已有职业解锁、技能升阶或经验曲线。[伤害契约](../mob-combat-api/src/main/java/dev/mobarena/combat/api/damage/DamageCommit.java) · [伤害管线](../mob-combat-engine/src/main/java/dev/mobarena/combat/engine/damage/DamagePipeline.java) · [晋阶支架](../mob-combat-engine/src/main/java/dev/mobarena/combat/engine/advancement/AdvancementTransaction.java)

## 内容从仓库怎样进入服务器

内置职业源文件是 `mob-core/src/main/resources/professions.json`，包含 professions、buffs、visuals、models。工具将条目拆成服务端资源，连同原版函数和方块标签生成 `MobArena-Gameplay-1.21.11.zip`；客户端 `MobArena-SkillIcons-1.21.11.zip` 含图标、升阶方格、数字冷却、武器和 HUD。两者使用数据格式 94.1 / 资源格式 75 的 `min_format/max_format`。本轮冻结 HTML、预览素材和图片，不运行编辑器同步；既有网页仍保留 1.21.4 素材来源与旧导出格式。[内置配置](../mob-core/src/main/resources/professions.json) · [服务端包](../tools/build_datapack.py) · [客户端包](../tools/build_skill_pack.py) · [包迁移](pack-1.21.11-migration.zh-CN.md) · [构建步骤](../README.md#从源码构建)

服务器启动或重载职业时，`PackRoster` 从 Mojang 当前启用的数据包读取条目。同一路径的覆盖顺序由原版资源管理器决定。MobCore 对照捆绑原件保留本地已修改或已删除的内置条目。只由数据包新增的职业会随包停用而消失，除非它已被写为本地配置。解析、引用和 Paper 材质等校验通过后，MobCore 向工坊发布模型与绑定，向商店发布职业展示信息，再切换战斗目录。成功重载会重置临时战斗状态并重新应用在线玩家的职业。[资源覆盖](../mob-core/src/main/java/dev/mobarena/core/PackRoster.java) · [目录解析](../mob-core/src/main/java/dev/mobarena/core/CatalogReader.java) · [旧配置迁移](../mob-core/src/main/java/dev/mobarena/core/RosterUpgrade.java) · [数据包扩展说明](datapack.md)

**仍真实存在的史莱姆折墙跳弹。** `slime.skills.bank_shot` 配置函数、冷却和各阶伤害；函数召唤带种类、归属和强度标签的真实 `item_display`，`ArenaObjects` 登记后逐 tick 检查碰撞、折射和命中，再交给受保护战斗结算。恶魂/史莱姆共八个相关函数的真实机关没有在本轮改成 `VirtualProjectile` 或包展示；临时墙也仍然真正改方块。不要把装饰后端迁移当作机关虚拟化完成。网页独立绘制旧演示，本轮不更新它。[胶弹函数](../datapack/data/mobarena/function/skills/slime/bank_shot.mcfunction) · [函数分派](../mob-core/src/main/java/dev/mobarena/core/PackSkills.java) · [机关](../mob-core/src/main/java/dev/mobarena/core/ArenaObjects.java)

机关附带状态定义在数据包 `mobarena.status/...` 标签中，出生时冻结本次 AD/AP 强度，仅在受保护伤害成功后按 direct/bank/fooled/return 等作用域施加，不在创建时给准星目标提前挂状态。浏览器素材导出读取同一份标签，碰撞后写独立示意状态，函数并不被当成真实执行。普通玩家合法反弹可走包内受控 `applyObjectStatus`，不放宽公开英雄施法入口。伤害与状态事件能同步切职，回调后须复核 Field、Zone、待施状态和触发链，防止旧逻辑继续执行。

公共施法造型绑定在 `cast-models.json`，网格来自美术源，`CastVisuals` 与既有网页沿用同源运动公式。本轮 `CastVisuals`、`AimOverlay`、`StatusOrbit`、`OverheadHealth` 和工坊 rig 已迁入平台包展示：装饰不生成世界 Display，不提供攻击权威；模型缩放、抬升、旋转不能替代 `area` 命中/遮挡。普通粒子仍用职业 `visuals` 和有界观察者集合。改三维美术通常需资源与网页同步，但本轮保持 HTML/图片冻结。[特效绑定](../mob-core/src/main/resources/cast-models.json) · [公共展示](../mob-core/src/main/java/dev/mobarena/core/CastVisuals.java)

普通攻击的 weapon 配置由 `Model`/`CatalogReader` 校验、`CombatState` 决定近远程和范围。`StatCombat` 近战用准星射线与原生可取消攻击事件，远程用原生 Arrow 或带 3D 物品的安全 Snowball；速度、射程、来源与弹体状态在发射时记录，不让火球造型绕过保护、爆炸或点火。攻击力、暴击、抗性、护盾、吸血与 attack/hurt 反应仍走普攻管线，模型变化不追加一次伤害。

手持美术来自 `weapon_art.py` 与 `art/weapon-animation-profiles.json`。每轮锁存攻速周期和普通/强化系列，`SkillItems` 根据 `(elapsed+.5)/interval` 选择六个模型帧；`RenderMask` 保留公开武器及帧，不把技能卡/冷却数字发给旁观者。浏览器独立使用同源模型和采样资料演练，不等于 Minecraft 装备包、原生无使用减速行为或松开事件顺序已验收。[武器作者契约](basic-attack-art-v3.zh-CN.md) · [字段](../mob-core/CONTRACT.md#武器与普通攻击)

固定第 1–5 格底层统一 PAPER，原版 ItemModel 分离 GUI 图标与手持 3D 武器；刷新旧固定物品时转换 carrier，暂存原物不动。`NoSlowUse` 使用 Paper 正式 `USE_EFFECTS` API，设置 `speedMultiplier(1.0f)`、`canSprint(true)`、`interactVibrations(false)`，配合长时 NONE Consumable；不提高移动属性来抵消减速。组件不可用或写入失败时移除 Consumable 并拒绝输入；客户端协议至少 774，未知、旧或快照协议拒绝，未来稳定协议仍须单独验收。

`RightUsePackets` 使用 `PacketAdapter.optionSync` 监听 `BLOCK_DIG/RELEASE_USE_ITEM`，覆盖切格至重绑的释放间隙；取消的释放只停持住并关闭自己的瞄准，非主线程不执行业务逻辑。`InventoryOpenEvent` 能清理已知菜单/容器，不是 E 背包或聊天的全局监听。独立 Core 仍需要 MobPlatform 与指定 ProtocolLib，不需要商店、工坊或 Fabled。[输入实现](../mob-core/src/main/java/dev/mobarena/core/RightUsePackets.java) · [无减速依赖](dependencies-1.21.11.zh-CN.md)

### 包展示与可见性

`PacketDisplayRenderer` 为每个 Item/Block/Text 展示 handle 保存快照、观察者集合和 scope/TTL；没有世界 `spawn`。共享 ID 从 NMS `Entity.ENTITY_COUNTER` 以 CAS 预留，不另造会冲突的本地计数器。编解码器只接受目标服务器 1.21.11，实际读取该版本的元数据 accessor/serializer，生成先 spawn、后完整 metadata 的序列；之后只发脏字段和有界移动更新。

观察者索引每四 tick 更新，移动包每两 tick 合并，AoI 最多 48 格；私有瞄准只发本人，公共展示仍检查 `canSee`、原版隐身和职业隐蔽。工坊显式 reveal 可以覆盖原版隐身，但不能越过 `canSee`。全局 handle 上限 4096、每观察者 512、普通包每 tick 8192；销毁包不因普通预算耗尽被丢弃。scope 关闭、TTL、离线、换世界和后端关闭均需清理。`/mobplatform` 的 renderer 统计不是服务器实体普查，`worldEntityAllocations=0` 仅描述这个后端的构造行为。[Display 后端](../mob-platform-paper/src/main/java/dev/mobarena/platform/display/PacketDisplayRenderer.java) · [元数据 codec](../mob-platform-paper/src/main/java/dev/mobarena/platform/display/DisplayPacketCodec.java)

## 哪些数据需要随服务器迁移

| 数据所在地 | 包含什么 | 对开发的影响 |
| --- | --- | --- |
| `plugins/MobCore/` 与世界的 `datapacks/` | 本地职业配置、迁移记录、已管理 ID、管理员安装的数据包 | 同一个职业 ID 连着商店所有权、等级和技能存档。给旧职业改名可改展示名，变更 ID 需要单独处理数据迁移。 |
| `plugins/MobShop/shop.db` | 钱包、货架、商店入口、购买和装备记录、待领包裹 | 修改默认商店会影响新服；给旧服补货使用有标记的迁移，以便保留管理员自行改价或下架的商品。 |
| 世界的玩家存档 | 玩家库存及插件 PDC（持久化数据容器）。包括按职业保存的成长、按职业和资源类型保存的资源、快捷栏暂存物和实物收据 | 迁移现有服务器时，应一起备份玩家存档和插件数据库。切换电脑做源码开发时可从空存档开始。 |
| `plugins/MobWardrobe/` | 本地模型 YAML、职业绑定和 `equipped.yml` 中的穿戴选择 | 商店决定玩家有权使用哪些外观；工坊负责恢复选定外观并渲染。MobCore 管理的职业绑定通过核心目录更新。 |
| 服务器进程内存 | 活动区域、真实弹体/机关、Buff、效果标签、职业护盾、冷却和平台展示 handle/scope | 这些临时状态有独立的失效与清理路径。新增效果应检查换职、死亡、退出、换世界、资源重载与依赖关闭；包 handle 不是世界实体。 |

## 改功能时从哪里入手

| 想做的改动 | 应查看的实现 |
| --- | --- |
| 新增触发条件、效果类型或范围 | 当前 `Model`/`CatalogReader` 校验，`SkillEngine` 执行，`SkillSpace`/`AreaMarker` 计算空间与轮廓；先判断新规则应进入纯 API/Engine 还是 Paper 适配。本轮不改 HTML；未来编辑器更新须单独同步字段、校验和演示。[数据模型](../mob-core/src/main/java/dev/mobarena/core/Model.java) · [技能规则](../mob-core/SKILL-RULES.md) |
| 修改血条、攻击或治疗公式 | 属性和成长在 `CombatState`，伤害与护盾在 `StatCombat`。数字血条从实际生命值、原版吸收和职业护盾组合显示。图标与数值显示可分别核对。[HealthHud](../mob-core/src/main/java/dev/mobarena/core/HealthHud.java) · [属性配置](../mob-core/CONTRACT.md) |
| 修改右键普攻、按住释放、弹体或手持循环 | `SkillItems` 管输入生命周期、原版持续使用与六帧播放，`RightUsePackets` 管原始释放包主线程入口；`StatCombat` 管限频、射线/投射物、受保护命中与来源清理；`weapon_art.py` 和动画资料生成普通/强化模型。同步解析、编辑器、资源与保留整份自改规则的迁移，不用网页演练代替客户端输入检查。 |
| 新增状态机制、免疫/净化或受术者 UI | 修改 `SkillStatus` 的动作与数值结算入口，同步 `CatalogReader`、`StatusPresentation`、`StatusParticles` 和 HTML 编辑/沙盘；只新增名称不代表该机制可执行。光环归属由 `AuraFields` 管理，同步 `tools/object_status_rules.py` 时确认与机关标签格式一致。[状态事件](../mob-core/src/main/java/dev/mobarena/core/StatusApplyEvent.java) |
| 增加时装部件或改变其他玩家看到的外观 | `RenderRig`/`CostumeRig` 申请平台包展示并更新姿态，`RenderEngine` 在 PRESENTATION 维护 rig，`RenderMask` 发遮蔽真人与装备的包。仅清理有旧版专用标记的 orphan Display，不能把任意实体作为旧外观删除。模型不改原版玩家碰撞箱。[体素 rig](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/RenderRig.java) · [遮蔽](../mob-wardrobe/src/main/java/dev/mobarena/wardrobe/RenderMask.java) |
| 修改交易、加入货币或新的实物交付方式 | 从 `ShopStore` 的表和事务开始，核对 `MobShopPlugin` 确认页、领物流程及重试路径。当前货币在 SQLite 内部结算。[商店持久化](../mob-shop/src/main/java/dev/mobarena/shop/ShopStore.java) |

## 线程、性能与验证范围

业务状态沿 Paper 主线程和共享时钟修改，异步网络入口不可直接调用可变战斗状态。周期被动登记到期 tick，区域按各自配置扫描；持续区域和旧机关分开计数，每类上限全服 256、每施法者 12，恶魂/史莱姆共用机关配额。函数和标签依赖按需缓存、重载清空。属性/资源每五 tick、数字生命条每两 tick、工坊每 tick 生产快照，最后由平台限流发包。共享时钟和零装饰实体不等于没有计算/网络成本；TPS 需记录地图、人数、真实弹体/机关、活跃 handle、函数频率与 tick 耗时。[技能调度](../mob-core/src/main/java/dev/mobarena/core/SkillEngine.java) · [数据包开销](datapack.md#执行开销)

真实普攻投射物单独限额，全服 512、每人 16、最长 320 tick；不同于区域/机关配额。武器动画只更新模型帧，20 TPS 下过快周期跳帧而非补发伤害。本轮纯域、renderer 与适配 fixture 的结果详见交接；它们没有实例化真实 Paper/NMS codec 或连接 1.21.11 客户端。无使用减速、输入顺序、保护插件取消、可见性、HUD 和高负载均待授权后验收。[验证边界](handoff-basic-v3.zh-CN.md)

### 0.9.0 英雄名册、武器与时装

名册通过独立的 InventoryHolder 路由每位玩家的点击。浏览不写入存档，确认时重新检查商店所有权或当前 OP 身份，按原装备途径切职。OP 试用只改变当前选择。六格职业栏和 OP 的训练、退出两个槽位各有暂存记录，角色退出时回填。[单人名册](../mob-core/src/main/java/dev/mobarena/core/HeroSelection.java) · [快捷栏暂存](../mob-core/src/main/java/dev/mobarena/core/FixedHotbar.java)

技能命中和外观有不同的职责。骷髅 Q 的可见骨镖缩小 25%，实际命中半径仍为 0.8 格。R 中央柱和环带共享一次命中记录。以下客户端/同场结果是状态重做前的历史阶段记录，不代表新 Buff、实体造型、UI、迁移或右键输入已实服验收：对中央、间隙、环带及外侧四个站位测试，只有中央和环带受伤；双客户端检查过 OP 试用、普通玩家锁定、升级按钮以及原第 8、9 格恢复。之后的结果分开见[状态阶段](handoff-status-v2.zh-CN.md)和[普攻/输入阶段交接](handoff-basic-v3.zh-CN.md)。

### 0.8.0 技能显示与实测（历史 1.21.4 后端）

以下为旧 1.21.4 真实 Display 后端的历史测量，不能作为本轮包展示、新输入或 1.21.11 的验收数据。当时私有提示复用线段、圆环与墙格线框，定期复核环境；公共模型交给客户端插值，服务端维护命中与遮挡。HUD 在读数变化时重排，临时掩体按到期 tick 优化扫描。本轮实现已改变，性能必须重新测量。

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
