# 0.9.0 跨电脑开发交接

2026-11-24 从 `main` 的 `a73eb58` 开发存档继续修复，续开发补丁在 `codex/continue-20261124` 分支通过 PR 交付；合入前 `main` 尚不包含这些修复。**0.9.0 仍是开发版，不是正式发布。** 上一次正式发布是 [v0.8.0](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/v0.8.0)。仓库保留源码、资源生成器、试玩快照和阶段验证记录，最终图形验收、多人负载测试、部署及发布仍待完成。

## 上次独立服的已测范围

以下保留 `a73eb58` 交接时记录的独立服与协议客户端结果，不是本次续开发重新执行的测试。

| 功能 | 实现和阶段验证 |
| --- | --- |
| 远程普攻与骷髅 Q/W | 五个远程职业的普攻上限各自降至旧值的约 2/3，双客户端测过射程内外和墙体遮挡。骷髅 Q 回旋镖的三个视觉轴均缩至原来的 75%，飞行距离仍为 8 格。W 后撤四阶初速为 0.85、0.95、1.05、1.15 格/tick，二阶平地后撤实测 4.32 格。0.8 默认目录迁移、保留管理员自定值和重复启动均已测。 |
| 骷髅 R | 外环内外半径为 2 和 3.4 格，正中央多了一根有效半径 0.65 格的骨柱。独立服测了中央柱、柱与环之间、外环、外侧四处目标，依次为有伤、零伤、有伤、零伤。桩体本身可穿过。 |
| 武器与增益 | 26 个英雄各有专属立体武器，支持普通、出手、强化、强化出手四种状态。双客户端验证了近战、远程出手、增益结束恢复，以及切到技能格时手持模型一致。[武器预览](images/hero-weapons.png) |
| 护盾和状态外观 | 自己的 HUD 可同时显示蓝、灰、金盾。蓝盾持续至到期或击破，灰盾持续衰减，金盾按实际受击次数扣除。独立服用测试技能叠加三色盾，测过到期、衰减、次数 2 → 1 → 0 和卸职清除。内置职业原有限时盾沿用蓝盾；灰盾、金盾可在配置和编辑器定义。周身特效使用无碰撞展示实体。 |
| 初始时装 | 26 套均带独立贴图和活动部件。三客户端测试了有包、无包观察者和穿戴者，检查过潜行、传送、隐身、卸职和已有自定义工坊皮肤。中央受击标记随潜行从 1.8 格降至 1.5 格。真人碰撞尺寸沿用原版；装备者本地 F5 看到真人，可以在工坊预览完整造型。 |
| 英雄名册与退出 | `/mobcore selector` 领名册，右键查看肖像、面板、技能、上一位和下一位。普通玩家只可选已解锁英雄；OP 可试用全部，第 8 格训练道具打开详情后可点击升级，第 9 格可退出，所有人可用 `/mobcore leave`。两个测试账号分别验证了锁定与已解锁英雄、OP 试用、升级、退出，以及原第 8、9 格物品和数量还原。最终资源包中的 26 张组合肖像在这轮协议客户端测试后接入。 |

## 本次续开发的修复

| 修复 | 当前行为与边界 |
| --- | --- |
| 登录与在线撤 OP | 恢复保存英雄前重新检查所有权。在线 OP 状态变化独立于快捷栏暂存状态检测；撤权会取消待施法与瞄准，关闭旧名册/训练菜单，并收回未解锁英雄的试用资格和 OP 道具。已购英雄继续有效。物品恢复仍遵循原有暂存和 `keepInventory` 规则，不重置职业经验或技能等级。 |
| 同步装备事件门禁 | MobShop 的装备事件可能让外部监听者再次查询权限。`SkillItems.checkPermissionChanges` 对同一玩家的重入暂时拒绝放行，避免递归撤职；发生异常时不提前更新权限缓存，下一次检查仍可重试。重入与数据库失败恢复的实际类离线回归通过，实服事件顺序尚未验收。 |
| 单独安装 MobCore | 保存 `mobcore:selection-source` 区分管理员明确 `assigned`、免费起始 `starter` 和 OP 临时 `trial`。管理员通过 `/mobcore assign` 分配的当前英雄不因撤 OP 被收回；从名册试用的进阶英雄则需要 OP。明确分配不是商店永久解锁，切换或卸下后不形成可自由重选的所有权。 |
| 旧版选择来源 | 从选择器出现前的目录升级时，以 `selection-before-0.9.applied` 标记保留旧版明确分配。已经有 `roster-0.9.0.applied` 的安装中，无来源的未解锁进阶英雄无法可靠区分历史分配和试用；普通玩家登录时保守卸下，将 ID 留在 `mobcore:legacy-pending-profession`，由管理员通过 `/mobcore assign <玩家> <职业ID>` 确认。迁移标记与玩家存档须一并备份，不要手动删除标记来绕过资格检查。 |
| 旧固定卡清理 | 撤 OP 后的 `FixedHotbar.ensure` 清理第 8、9 格中失去对应暂存记录的孤立管理卡；`release` 清理背包存储格内残留的所有插件固定卡。按插件标记识别，不删除正常物品；没有原物品备份时也不会猜测或重复发放原物品。 |
| 皮肤恢复与卸职 | 同英雄登录或重选保留已保存的工坊自定义外观。撤试用或卸职只清除被移除英雄关联的外观；无战斗职业的登录不会误清独立装备的工坊皮肤。 |
| 可反弹物体的权限边界 | 活动物体更新时核对原施法者和当前控制者的撤权状态，并重新确认物体是否已被卸职清理。没有职业的普通玩家仍可反弹恶魂火球；不能因控制者没有选职就直接丢弃合法反弹。实际类的两个离线场景通过，实际反弹与撤权时序仍待实服验收。 |
| 编辑器与手册 | 重新生成离线编辑器与职业总手册，修正内嵌目录残留的 0.8 射程、骷髅 W 数值和缺少中央柱的旧 R 说明。职业配置、图标与介绍使用同一份 0.9.0 源数据。 |

本轮未启动 Paper，也未代用户接受或设置 Minecraft EULA。上述源码修复仍需在独立服执行下方权限回归，不能用编译、浏览器预览或离线检查替代实服结论。

### 本轮离线检查

| 检查方式 | 已覆盖内容与限制 |
| --- | --- |
| Java 21 定向编译打包 | `./mvnw -o -B -ntp -pl mob-core -am -Dmaven.test.skip=true package` 再次通过，包含核心及其商店、时装依赖的当前源码。未运行单测套件，也未启动服务端；编译不证明插件的实服加载或图形显示正确。 |
| 离线安装包与试玩文件校验 | `python3 tools/build_release.py` 和 `python3 tools/build_release.py --check` 均成功。`playtest/bundle/SHA256SUMS.txt` 的五项文件校验全部通过；三个随库 JAR 与本轮编译产物逐字节一致，两个随库 ZIP 与重新生成的产物逐字节一致。原 `playtest/saves/` 世界快照没有 Git 差异。这是开发版的本地构建与交接校验，未正式发布或部署 0.9.0。 |
| Java 21 直接调用实际 `FixedHotbar` | 通过 OP 初次及重复装备、撤权后管理栏还原、原第 1–6/8/9 格数量与夹具自定义字段保留、外部写入、满背包溢出的一次性回收、旧版仅退出格暂存、孤立固定卡清理及重复恢复。直接构造真实 `PlayerDeathEvent`，检查 `keepInventory=true` 下的 drops/itemsToKeep 过滤。使用玩家/物品适配器，单件物品序列化字节是夹具标识，**不证明真实 NBT 序列化、玩家 `.dat` 恢复或服务器事件顺序**。 |
| 实际核心、商店、时装类的离线调用 | 合计 61 个断言通过，含下行同步门禁场景：`MobCorePlugin` / `CombatState` 的来源与恢复逻辑；`MobShopPlugin` / `ShopStore` 使用真实 SQLite，检查试用撤销、买断后所有权及货币保留、装备事件与状态同步；`MobWardrobePlugin` 检查同英雄自定义模型保留及按职业清除后的保存文件。玩家与 PDC 使用适配器，RenderEngine 场景跳过展示实体绘制，未发送真实客户端数据包，也未读取真实玩家 NBT。不能替代旧存档、外观渲染或真实服务端事件顺序的验收。 |
| 实际 `SkillItems` 同步门禁 | 外部装备事件回调先于核心适配器执行时，重入检查返回拒绝，仅产生一次卸职事件。关闭真实 SQLite 连接造成读取失败后，权限缓存未被提前改写；重新打开数据库并重复校验后，撤职成功持久化。该离线回归属于上述 61 个断言，不是 Paper 插件监听顺序的实服结论。 |
| 实际 `ArenaObjects` 撤权调用链 | 无职业控制者反弹合法恶魂火球后，下一帧仍调用一次移动和碰撞扫描；原施法者在线撤 OP 后，经实际 `SkillItems`、核心选职与 `SkillEngine.clear` 清掉物体，不再移动或扫描。使用玩家、世界和展示实体代理，未验证 Minecraft 实体碰撞、NBT 或客户端数据包。 |
| 资源生成与引用解析 | 140 张技能图标、26 张组合肖像、104 种武器状态和 78 个外观部件的模型、贴图及字体引用均存在。重新生成的两个 ZIP 与原 `playtest/bundle/` 中资源包逐字节一致；客户端 ZIP 的 SHA-1 为 `0808351e30bea353ca33907fa74e8fed4a2616eb`。 |
| Chrome 离线编辑器 | 140 个技能动画预览与 390 像素宽布局无浏览器异常。此结果不包含 Minecraft 客户端名册像素对齐、界面比例截断或游戏内动画显示验收。 |
| 新权限回归脚本 | `node --check tools/qa/permissions.cjs` 语法检查通过；未启动 Paper，未运行 `shop` / `standalone` 的端到端场景。 |

## 下一台电脑从这里继续

1. 新电脑首次拉取可用 `gh repo clone SmileSlight/minecraft-mob-arena`。**本轮 PR 尚未合入 `main` 时要检出开发分支**：在干净工作区执行 `git fetch origin`，首次检出用 `git switch --track origin/codex/continue-20261124`；本机已有该分支时用 `git switch codex/continue-20261124`，再执行 `git pull --ff-only origin codex/continue-20261124`。PR 合入后再执行 `git switch main` 和 `git pull --ff-only origin main`。上次真实试玩服的世界、角色物品和商店余额已保存为快照，拉取后可用[双端启动说明](../playtest/README.md)恢复并试玩。后续跨机迁移进度可参照[备份与恢复](operations.zh-CN.md#六升级备份与跨电脑恢复)。
2. **先验收权限与物品恢复修复。** 在单独的临时服分别执行下方 `shop` 和 `standalone` 场景，检查在线撤 OP、离线撤 OP 后重登、死亡重生、过期训练菜单及原物品数量。另行构造有/无旧版来源的玩家存档，核对上表的迁移策略，以及独立工坊皮肤和同英雄自定义皮肤；`keepInventory=false` 下的掉落也须单独检查。不要用已保存的试玩世界运行会清背包和改地形的回归脚本。
3. **用这一提交重建全部产物，在同一套产物上联测。** 准备 JDK 21 和 Python 3.9+。按下方顺序生成 ZIP、离线编辑器和职业手册，再编译三个插件。检查生成后的文件差异，确认离线编辑器内嵌目录与职业手册采用本次最新数值。

   ```powershell
   py -3 -X utf8 tools/build_datapack.py
   py -3 -X utf8 tools/build_skill_pack.py
   py -3 -X utf8 tools/sync-editor-icons.py
   py -3 -X utf8 tools/build_roster_guide.py
   .\mvnw.cmd -pl mob-core -am "-Dmaven.test.skip=true" package
   py -3 -X utf8 tools/build_release.py
   py -3 -X utf8 tools/build_release.py --check
   ```

4. **在真正的 Minecraft 1.21.4 图形客户端验收。** 两人同服检查名册底图与按钮对齐、26 张肖像、技能文字在不同界面比例下是否截断、手持和攻击动画、中央受击框和多色盾数字。已有独立服验证覆盖服务端行为和客户端收到的数据；这些像素级显示仍待人工确认。组队集中施法时记录 TPS 和展示实体数量，补充多人负载数据。
5. **最后才部署和发布。** 用最终客户端 ZIP 重算并填写 `resource-pack-sha1`，更新 README 和服主手册中的发行链接及示例。备份日常试玩服的世界、玩家和商店，短暂停服更新三个 JAR 和两个 ZIP；启动后检查 `/mobcore datapack`、资源包下载和原有角色进度。确认后发布 `v0.9.0` 与校验清单。此次中途存档停在这一步之前。

## 已保存的回归场景

[双账号名册和骷髅 R 回归脚本](../tools/qa/roster.cjs)固定连接本机 `127.0.0.1:25570`。使用单独的空白 Paper 1.21.4 离线测试世界，安装三个插件、ProtocolLib 和玩法包，只给测试账号 `ArenaTester` OP；`RosterGuest` 保持普通权限。脚本会清空这两个测试账号的背包并在测试坐标铺地和生成目标。使用 Node.js 安装依赖并运行：

```powershell
npm install --prefix tools/qa --no-save --package-lock=false mineflayer@4.39.0
node tools/qa/roster.cjs
```

预期最后一行是 `ROSTER AND CENTRAL STAKE PASS`。该脚本保留了上次已经跑过的核心流程；本次修复后的最终产物仍需重跑。

### 新增权限与快捷栏回归

[权限回归脚本](../tools/qa/permissions.cjs)默认连接 `127.0.0.1:25570`，可用 `MOB_QA_PORT` 更换端口。用**单独的空白 Paper 1.21.4 离线模式测试世界**，只预先给 `ArenaController` OP，`ArenaTrial` 使用新的普通测试账号。`shop` 模式安装三个插件、ProtocolLib 和玩法包；`standalone` 模式移除 MobShop，安装 MobCore，若要一起验证外观则保留 MobWardrobe 和 ProtocolLib。切换模式时使用另一份空白世界和插件数据，避免前一模式的购买记录影响断言。开服前由服主自行确认 EULA。

脚本会修改 `ArenaTrial` 的 OP、职业和背包，在测试区铺地，并将 `keepInventory` 设为 `true`。它检查在线/离线撤 OP、OP 重生、正式购买或明确分配、旧训练菜单失效、已授权英雄重生，以及原第 1–6、8、9 格物品和数量的归还。运行方式：

```sh
npm install --prefix tools/qa --no-save --package-lock=false mineflayer@4.39.0
MOB_QA_MODE=shop node tools/qa/permissions.cjs
# 在另一份不含 MobShop 的临时服上运行
MOB_QA_MODE=standalone node tools/qa/permissions.cjs
```

Windows PowerShell 设置方式为 `$env:MOB_QA_MODE = 'shop'` 后执行 `node tools/qa/permissions.cjs`；第二份服改成 `'standalone'`。如端口不同，同时设置 `$env:MOB_QA_PORT = '25571'`。两种模式均应以 `PERMISSION AND HOTBAR PASS` 结束。这是新增的待实服执行场景，不是本轮已跑过的验收记录。
