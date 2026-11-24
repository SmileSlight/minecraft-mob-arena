# 服务端职业数据包 · Minecraft Java 1.21.11

`MobArena-Gameplay-1.21.11.zip` 由 Paper 1.21.11 载入，包含原版函数、方块标签和 MobCore 职业 JSON；客户端三维模型、瞄准轮廓、技能图标和数字血条在 `MobArena-SkillIcons-1.21.11.zip`。本轮 Java 21 / 原版客户端 1.21.11，不需要客户端 Mod。Core 硬依赖 MobPlatform 与固定 ProtocolLib `5.5.0-dev-20261124`，仅安装数据包不能替代插件。[依赖准备](dependencies-1.21.11.zh-CN.md)

新版数据元数据为 `min_format/max_format: [94, 1]`，资源包为 `min_format/max_format: 75`，不再写旧 `pack_format: 61/46`。原美术和 HTML 的 1.21.4 取材来源保留，HTML 仍是旧导出格式；本轮不同步网页/图片。包引用检查不是原版命令解析、Paper 启动或客户端验收。[迁移与校验](pack-1.21.11-migration.zh-CN.md)

## 安装与更新

1. 正常停服并完整备份，再把新版玩法 ZIP 原样放进主世界 `<level-name>/datapacks/`，默认 `world/datapacks/`；移走旧 MobArena 玩法 ZIP，不同时启用两套，不把旧 ZIP 只改名。安装同次构建的四插件和指定 ProtocolLib，不自动升级历史试玩世界。
2. 由服主接受 EULA 后才启动，已运行的兼容服可 `/minecraft:reload`。确认 `/plugins` 与 `/mobplatform`，再用 `/minecraft:datapack list enabled` 检查 `file/MobArena-Gameplay-1.21.11.zip`；仅 available 时 `/minecraft:datapack enable "file/MobArena-Gameplay-1.21.11.zip"`。这些是安装步骤，本轮开发没有启动测试服。
3. 输入 `/mobcore datapack`，可以检查当前职业引用的原版函数和方块标签，查看缺失 ID。原生重载会刷新函数和标签索引。编辑器改动的本地 `professions.json` 通过 `/mobcore reload` 生效；修改世界包中的 mcfunction 或标签时需要原生重载。
4. 更新时可以制作自己的高优先级补充包，把同名函数或标签放入对应路径。用 `/minecraft:datapack list` 检查最终顺序，方块标签按原版的合并及 `replace` 规则执行。停用包后，引用缺失函数或标签的技能会在扣资源和启动冷却前报告缺少的 ID。

## 文件目录

| 压缩包内路径 | 所属机制 |
| --- | --- |
| `pack.mcmeta` | Mojang 数据包元数据，`min_format: [94, 1]`、`max_format: [94, 1]` |
| `data/<命名空间>/function/<路径>.mcfunction` | 原版函数，文件夹为单数 `function` |
| `data/<命名空间>/tags/block/<路径>.json` | 原版方块标签，文件夹为单数 `block` |
| `data/<命名空间>/mobarena/professions/<职业ID>.json` | MobCore 扩展，一项完整职业的定义 |
| `data/<命名空间>/mobarena/{buffs,visuals,models}/<ID>.json` | MobCore 扩展，每份 JSON 独立定义一个增益、特效或模型 |

职业条目由 MobCore 按已启用资源的优先级读取，Mojang 负责原生函数/标签。覆盖同 ID 时用相同命名空间和路径；跨命名空间声明同组/同 ID 报冲突。本地自改/删除内置条目优先保留，包独有条目随启停。`python3 tools/build_datapack.py` 生成条目并检查手写路径冲突，输出 `target/MobArena-Gameplay-1.21.11.zip`；`--check` 只校验、不写 ZIP。本轮冻结 HTML「导出数据包」仍有 1.21.4 元数据，优先导出 JSON 或先迁移补充 ZIP 元数据后另检，不能直接安装。

在时装工坊为职业绑定皮肤时，插件会将该职业当前生效的完整定义和新皮肤列表写入本地配置。后续该条目遵循本地编辑的优先级。

## 例子 · 在晶巢上追加一次回蓝

定义选择条件时写入标签的完整资源 ID。引擎取技能主体脚底下 0.01 格所在的方块，支持站在半砖上的情形。在半空通常取到空气。以下对象可以放在 `effects` 数组中，末影龙站在晶巢上时执行这一项。

```json
{
  "type": "resource",
  "target": "self",
  "amount": 6,
  "condition": {"type":"surface_tag","subject":"self","key":"mobarena:crystal_roost"}
}
```

若竞技场将紫珀当作晶巢，管理员可在补充包的 `data/mobarena/tags/block/crystal_roost.json` 中写入 `{"replace":false,"values":["minecraft:purpur_block"]}` 并原生重载。范围、地表和组合条件也可作用于整个技能，此时在技能本身的 `condition` 配置。

## 例子 · 从职业施放一次原生函数

```json
{"type":"function","target":"enemy","key":"mobarena:skills/elder_fatigue"}
```

MobCore 按技能的范围、条件、队伍和目标选择规则触发此项。执行上下文以这一名受术者为 `@s`，位置、朝向和维度取自受术者。普通玩家不需要命令权限。服主可使用其他命名空间的静态函数 ID，`key` 接受小写命名空间和路径，不接收命令文本。

使用 Java 版 1.21.11 的原版函数宏。`$(cast_id)` 为每项 function 调用的独立编号；沿用旧竞技场机关时保留 `mobarena.cast.$(cast_id)` 标签，将发射/折射/显示关联到该调用。手动测试可传 `cast_id:0`。行首 `$` 可引用 `$(rank)`、`$(caster)`/`$(target)`（UUID）、`$(amount)`（升阶/AD/AP 强度）、`$(x)`/`$(y)`/`$(z)`（区域中心，普通直施为施法者脚点）。例如：

```mcfunction
$particle minecraft:end_rod $(x) $(y) $(z) 0.35 0.2 0.35 0.025 8 normal
$execute as $(caster) run tellraw @s {"text":"施放了第 $(rank) 阶晶巢脉冲","color":"light_purple"}
```

`function` 的效果标签仅表示分派已加载函数，不证明其中伤害命中；命中标签应放在 MobCore `damage` 而非 function。管理员原版函数执行其自定义行为，不自动成为纯 Engine 的受控技能。当前 Core 保留 Paper 原生伤害，以 `NATIVE_OBSERVED` 确认结果，不因纯域 `OWNED_HEALTH` 已存在而再次扣血。恶魂/史莱姆函数仍召唤真实 ItemDisplay，旧 `ArenaObjects` 仅追踪已登记机关并处理弹反/拾取/回收/受保护命中；装饰后端的包展示没有替换这些机关。[适配边界](combat-adapter-boundaries.zh-CN.md)

## 机关命中状态

召出的已登记 `item_display` 可以携带最多八条状态标签：

```text
mobarena.status/<scope>/<buff-id>/<ticks>/<base>/<apRatio>/<adRatio>/<stacks>
mobarena.status/hit/ignite/40/14/0.1/0/1
mobarena.status/return/stun/16/0/0/0/1
```

`scope` 为 `hit`（任意成功命中）、`direct`（未反弹且未误拍）、`bank`（折墙胶弹）、`fooled`（误拍假弹）或 `return`（反弹命中原施法者）。持续 1–1200 tick，基础强度 0–1000000，AD/AP 系数 0–10，层数 1–100；Buff 必须存在。出生时按原施法者冻结 `base + AP×apRatio + AD×adRatio`，不在飞行中反复读取成长。状态只有在 `StatCombat.hit` 成功后才施加，禁止在召唤时提前给准星目标加引燃/禁锢。普通无职业玩家合法反弹仍可触发对应返回状态；来源死亡、退出或职业发生变化会按周期来源规则停止后续持续伤害。

格式同时由 Java `ArenaObjects` 与 [`tools/object_status_rules.py`](../tools/object_status_rules.py) 校验。构建数据包时检查标签，网页素材导出读取同一组规则，模拟碰撞后存入独立沙盘状态；不执行原版函数、不写函数成功标签，也不证明实服伤害事件获准。新机关需要独立行为实现，不是只换个 `kind` 名字即可参与战斗。

## 独立状态光环

地表条件和区域 `aura` 可让特殊地形或玩家姿态持续影响周围，不必绑到普攻/受击。例如蜜蜂 `flower` 是四秒选地回春/减速，熊猫 `belly` 是依赖仰卧 Buff 的随身三档虚弱。仍写在职业 JSON 中，分发路径与其他职业完全相同；状态租约、范围退出和伤害保护由 MobCore 管理，原版数据包负责声明内容与原生效果。[配置实例、强度和尾效规则](status-effects.zh-CN.md#独立光环)

不要为这类光环建立全图 `minecraft:tick` 选择器，或每帧执行 `remove_buff` 清别人的同名效果。使用 `area.every` 限制强度/条件刷新，逐 tick 几何退出只扫描已经入圈的成员；固定/ground 锚点留在施放位置，follow 可跟随角色。多份同名状态取有效强度来源，各区域移出时仅释放自己的 lease。

受术者换职/卸职只撤回自己的状态、连招、来源光环和旧动作，不清已经完成施加的外来 Buff/Debuff；其他来源仍覆盖他的光环也保留至真实退出/来源失效。旧 class lease 下的未完成回调仍无效，状态保留不是让旧技能继续执行。死亡、退出、换世界和目录重载保留完整清理规则。

## 执行开销

包内没有 `minecraft:tick` 函数。Core 经 MobPlatform 的共享时钟更新区域/状态/技能，再在 NETWORK_FLUSH 合并展示包；骨镖路径/碰墙来自 JSON 和服务端判定，几何/纹理来自资源包，装饰仅发包不授予命中。函数/标签依赖按需缓存、重载清空，地表检查一个方块，函数仅在条件满足的效果上向每个有效受术者派发。范围、频率、候选数和函数选择器共同决定命令量，共享时钟不等于没有运行成本。

旧恶魂/史莱姆真实机关上限全服 256、每来源 12，触限舍弃新机关；飞行逐 tick 检查已加载区块，胶团/弹床每两 tick 检查接触，未活动时不遍历实体。换职、死亡、退出、换世界、重载/关闭会清理来源机关。原生普攻 Arrow/Snowball 与临时墙仍真实存在；平台 renderer 的零世界实体分配不统计这些对象，不是全部玩法虚拟化。实际 TPS 须按地图、人数和配置另测。

状态仓库最多 1024 个受术者、4096 组、每人 64 ID，同名普通层/光环租约各 16，每 tick 持续状态结算 512 次；不变的永久续租不重发事件和属性同步。只发包的技能装饰、工坊、范围与头标受平台总 handle 4096、每观察者 512、普通包/tick 8192 和 AoI 48 格限制，销毁包不会因普通预算丢弃；身体粒子另按核心配置限流。这些是源码预算，不是高 TPS 或真实客户端画面证明。
