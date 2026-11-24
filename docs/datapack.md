# 服务端职业数据包 · Minecraft Java 1.21.4

`MobArena-Gameplay-1.21.4.zip` 由服务器载入。它包含原版函数、方块标签及 MobCore 识别的职业 JSON。客户端使用的三维施法模型、瞄准轮廓、技能图标和数字血条材质在 `MobArena-SkillIcons-1.21.4.zip`。1.21.4 的两个格式号分别是数据 61、客户端资源 46。

## 安装与更新

1. 将游戏玩法 ZIP 原样放进主世界的 `<level-name>/datapacks/`。默认目录是 `world/datapacks/`，与 `server.properties` 的 `level-name` 对应。
2. 启动服务器，或由管理员执行 `/minecraft:reload`。使用 `/minecraft:datapack list enabled` 确认文件包已启用。若它停留在 available，使用 `/minecraft:datapack enable "file/MobArena-Gameplay-1.21.4.zip"`。
3. 输入 `/mobcore datapack`，可以检查当前职业引用的原版函数和方块标签，查看缺失 ID。原生重载会刷新函数和标签索引。编辑器改动的本地 `professions.json` 通过 `/mobcore reload` 生效；修改世界包中的 mcfunction 或标签时需要原生重载。
4. 更新时可以制作自己的高优先级补充包，把同名函数或标签放入对应路径。用 `/minecraft:datapack list` 检查最终顺序，方块标签按原版的合并及 `replace` 规则执行。停用包后，引用缺失函数或标签的技能会在扣资源和启动冷却前报告缺少的 ID。

## 文件目录

| 压缩包内路径 | 所属机制 |
| --- | --- |
| `pack.mcmeta` | Mojang 数据包元数据，数值 `pack_format: 61` |
| `data/<命名空间>/function/<路径>.mcfunction` | 原版函数，文件夹为单数 `function` |
| `data/<命名空间>/tags/block/<路径>.json` | 原版方块标签，文件夹为单数 `block` |
| `data/<命名空间>/mobarena/professions/<职业ID>.json` | MobCore 扩展，一项完整职业的定义 |
| `data/<命名空间>/mobarena/{buffs,visuals,models}/<ID>.json` | MobCore 扩展，每份 JSON 独立定义一个增益、特效或模型 |

职业条目由 MobCore 从已启用的服务端数据资源按优先级读取；Mojang 原生命令负责函数与标签。覆盖同一个 ID 时可以在更高优先级包中使用与目标条目相同的命名空间和路径。不同命名空间声明同组同 ID 会报告冲突。编辑器中已改动或删除的内置条目保留本地选择；仅由数据包提供的新条目随包启停。构建脚本从仓库的职业目录生成每项 JSON，检查与手写路径有无冲突。运行 `python3 tools/build_datapack.py` 后，ZIP 写入仓库根目录下的 `target/`。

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

支持 Java 1.21.4 的函数宏。`$(cast_id)` 是每次 function 效果调用的独立编号。自定义函数沿用竞技场机关时，给召出的物件保留 `mobarena.cast.$(cast_id)` 标签，发射、折射和显示会关联到同一次调用。手动测试这些宏时可传 `cast_id:0`。行首写 `$`，函数内可引用本次调用独立的 `$(rank)`（阶数）、`$(caster)` 与 `$(target)`（服务端 UUID）、`$(amount)`（含升阶、AD、AP 的效果强度）、`$(x)`、`$(y)`、`$(z)`（区域中心，普通直施取施法者脚点）。例如，下面在地面选点播放粒子，并向施法者反馈当前阶数。

```mcfunction
$particle minecraft:end_rod $(x) $(y) $(z) 0.35 0.2 0.35 0.025 8 normal
$execute as $(caster) run tellraw @s {"text":"施放了第 $(rank) 阶晶巢脉冲","color":"light_purple"}
```

`function` 的效果标签表示已分派一个已加载的函数。若要标记「伤害真正命中」，把 `tag` 配在原生 MobCore `damage` 而非函数上。管理员编写的原版函数执行其定义的行为；内置职业用 MobCore 结算暴击、抗性、护盾、免伤和击杀归属。恶魂和史莱姆的函数使用这些宏在技能事件上召出临时显示物，Java 仅追踪登记过的显示物，处理反弹、拾取、回收及受保护的命中。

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

## 执行开销

包内没有 `minecraft:tick` 函数。骷髅 Q 的路径、去返程命中和遇障策略由技能 JSON 定义，服务端沿这条轨迹查方块碰撞并同步展示物的位置。骨桩、骨镖的几何与纹理来自客户端资源包。函数 ID 列表从已加载的原版函数索引取得，方块标签和技能依赖按需缓存；成功重载时丢弃缓存。地表条件每次检查一个方块。函数只在满足条件的技能效果上派发，每个有效受术者、每次触发各一次。设计周期范围时，范围半径、触发频率、目标数以及函数体中的选择器直接决定命令量。

恶魂和史莱姆的显示物总上限为 256，每名角色最多 12 个，触及上限时舍弃新显示物。飞行物逐 tick 对已加载区块做一段原版碰撞检测；胶团与弹床每两 tick 在自己的落点检测接触。没有活动显示物时不遍历实体。改变职业、死亡、退出、更换世界、数据包重载和插件关闭时会清理相关对象。实际 TPS 和每 tick 耗时需要在对应地图、玩家数量与数据包配置下测量。

状态仓库最多 1024 个受术者、4096 项状态、每人 64 项，同名普通来源及光环租约分别最多 16 层。每 tick 持续伤害/资源流失最多处理 512 次；没有变化的永久光环续租不重新派发状态事件和属性同步。公开施法美术最多 160 个无碰撞展示实体，机制身体粒子另按核心 config.yml 的状态、观察者、半径与间隔限流。这些是预算与实现策略，不是任何人数下都保证高 TPS 的实测。
