# 状态与光环作者指南

本指南对应 `codex/continue-20261124` 的状态重做。当前默认目录有 26 个职业、140 个稳定技能 ID 和 72 个 Buff 模板；多个模板可以复用同一种机制，72 不是机制种类数。所有效果以[职业配置](../mob-core/src/main/resources/professions.json)和服务端实现为准。[灵感附件](design/mob-profession-design-ideas.zh-CN.md)中的候选机制不等于已实现功能。

这里的 Buff 是共享状态条目，既能表达增益，也能表达减益、姿态和标记。它不是原版药水效果的别名。字段总表见[配置格式](../mob-core/CONTRACT.md)，区域命中和技能输入见[运行规则](../mob-core/SKILL-RULES.md)，全职业连招与反制见[状态重设计](status-roster-v2.zh-CN.md)。

## 先区分三种效果

| 需求 | 应用方式 | 生命周期 |
| --- | --- | --- |
| 命中后减速、中毒、获得攻击加成 | `effects[].type: buff`，引用共享 Buff ID | 普通限时状态，到期或被净化、移除后结束 |
| 双形态或主动槽替换窗口 | 持久姿态用 `toggle_buff`；短窗口用普通 `buff`，变招引用 `activationBuff` | 姿态再次切换关闭；短窗口按状态时长结束 |
| 范围内持续增益、敌人靠近越弱、离开即解除 | 在区域上配置 `area.aura`，区域效果全部为 `buff` | 每个区域、效果项、受术者拥有独立租约；离开清除自己的租约或留下尾效 |

不要用每 tick 普通 `buff` 刷新模拟独立光环，也不要用 `remove_buff` 处理光环离开。后者会清掉其他玩家施加的同 ID 状态。普通攻击、瞬间伤害、直接治疗和原版函数继续用其各自的效果类型，不放进光环区域。

## 共享模板与应用强度

模板位于顶层 `buffs`，或数据包的 `data/<namespace>/mobarena/buffs/<id>.json`。多个技能要显示同名、同色并共享状态规则，应引用**同一个稳定 ID**。只有 `name` 相同、ID 不同的两个条目不会自动合并。

```json
{
  "name": "减速",
  "description": "移动速度按强度比例降低；强短结束后弱长仍可继续。",
  "kind": "debuff",
  "mechanic": "slow",
  "strength": 0.3,
  "maxStacks": 1,
  "duration": 24,
  "stats": {},
  "visual": "",
  "color": "#79BFEA",
  "icon": "ICE",
  "priority": 40,
  "tenacity": true,
  "interval": 20
}
```

此对象可作为独立数据包条目的内容；写进本地文件时放到 `buffs.slow`。技能的应用项如下，表示施加 45% 减速，基础时长 2 秒：

```json
{"type":"buff","target":"enemy","key":"slow","amount":0.45,"duration":40}
```

| 字段 | 默认值及约束 |
| --- | --- |
| `name` | 必填展示名。`description` 默认空字符串，应写实际机制、反制和单位，不把模板默认时长当成每次应用的固定时长 |
| `kind` | `buff`、`debuff`、`form`、`mark`。默认按 `stats` 是否含负值选择 `buff` 或 `debuff`；硬控、DoT 等应显式写 `debuff`。HUD 把 `debuff`、`mark` 放到减益栏 |
| `mechanic` | 默认 `none`。只能使用下表列出的稳定键；旧配置可继续只用 `stats` |
| `strength` | 默认 0，范围 0–1000000，是应用项没有正强度时的回退值。比例机制用小数，例如 0.25 为 25%；控制开关可用 0 |
| `maxStacks` | 默认 1，范围 1–100。每层机制强度和模板属性都会乘实际层数；一般硬控、免疫、减速设 1 |
| `duration` | 默认 80，范围 1–72000 tick。普通 `buff` 应用项的 `duration` 为 0 或省略时回退到此值 |
| `stats` | 默认为空。稳定属性键及单位见配置格式。`mechanic: none` 并有属性才是纯属性状态；空属性、空机制可用于姿态或条件标记，不会凭名称产生战斗效果 |
| `visual` | 默认空字符串，可引用视觉库。受术者持续粒子只读取支持的粒子类型、尺寸，以及纯 `none` 状态的部分图形选择，不重复执行该视觉的声音、数量和持续时间 |
| `color` | `#RRGGBB`。默认增益 `#86D5B2`，减益 `#DB716D`，用于状态文字及 dust 粒子；原版无颜色参数的粒子仍使用其原版颜色 |
| `icon` | 默认 `PAPER`，须为有效 Paper Material，如 `ICE`。保存在模板与状态快照中，不代表当前 BossBar 会绘制客户端自定义图标 |
| `priority` | 默认 20，范围 0–100，决定阅读与展示优先级。身体粒子优先保留最高项中优先级至少 80 的状态，其余轮换 |
| `tenacity` | 控制机制默认 true，其他默认 false。只对可缩短的控制应用生效，不缩短伤害、姿态和仍在范围内的光环 |
| `interval` | 默认 20，范围 1–1200 tick，只控制 DoT、持续资源流失的采样间隔，不控制 HUD 或身体粒子的刷新频率 |

普通应用强度先计算 `amount + (rank−1) × perRank + AD × adRatio + AP × apRatio`；结果大于 0 时替代模板 `strength`，否则回退模板值。因此把 `amount` 写成 0 并不能覆盖一个非零的模板强度。强度不会自动放大 `stats`；普通属性贡献是模板数值乘层数，光环再乘距离系数。

## 实际支持的机制

共有 39 个 `mechanic` 键，包含无附加机制的 `none`。表中比例和数值都是当前生效层的强度乘层数；同一机制的不同 ID 通常取最强机制强度，不重复相加，模板 `stats` 则跨 ID 相加。

| 机制 | 实际规则与单位 |
| --- | --- |
| `none` | 只应用模板 `stats`，或作为姿态、条件标记；不自动造成伤害或控制 |
| `slow` | 比例降低移动速度。和旧 `slow` 效果、`grounded` 的减速部分取最强，最终最多减速 100% |
| `root`、`tether` | 限制水平走动、水平速度及本插件位移技能；仍可转视角、普攻和使用非位移技能，不锁定竖直跳跃或下落。`tether` 不是自动检测两目标距离的绳索系统 |
| `grounded` | 禁止本插件位移技能，可另以强度附加比例减速。它不是原版封跳跃药水 |
| `stun` | 固定位置、清除速度、禁止普攻及施法；保留视角旋转 |
| `silence` | 禁止本插件施法通道；仍能走动和普攻 |
| `disarm` | 禁止普通攻击；仍能走动和施法 |
| `suppression` | 固定位置并禁止攻击、施法；不受韧性缩短，普通净化和免控不能移除或阻挡。无敌仍可清除并阻挡它 |
| `airborne` | 应用时给予向上速度，禁止水平移动、攻击、施法；强度为初始竖直格/tick，0 回退 0.75，上限 2。不受韧性缩短，实际上升受重力及天花板影响 |
| `grab` | 将目标安全牵引到来源前方，禁止自主行动。强度为来源前方距离，0 回退 1.2，限 0.7–3.5 格；不受韧性缩短。检查碰撞、区块、世界边界，使用可取消的插件传送，不是乘客抓持 |
| `charm`、`fear` | 禁止自主攻击、施法及走动，安全地向来源靠近或远离。来源无效、异世界或超过 32 格时不再强制移动；状态本身仍按时限结束 |
| `taunt` | 安全地靠近来源，禁止自主施法与攻击；近身时尝试按受术者真实攻击速度、攻击距离进行强制普攻，不是每 tick 一次攻击 |
| `sleep` | 固定位置并禁止攻击、施法。成功直伤唤醒；本系统 DoT、原版中毒、凋零、火焰持续伤害不唤醒。可用强度追加唤醒直伤倍率，内置睡眠强度为 0 |
| `blind` | 普攻落空或被拦截；不自动施加原版失明黑屏 |
| `weaken` | 输出乘 `1−强度`，强度按比例、最终夹在 0–1 |
| `grievous` | 接受的治疗和新生成的 MobCore 护盾乘 `1−强度`，比例夹在 0–1；不会追溯削去已存在护盾容量 |
| `attack_slow` | 攻速乘 `1−强度`，最大降低 90% |
| `ignite` | 魔法 DoT，强度单位 HP/秒，可致死；入水熄灭 |
| `poison` | 魔法 DoT，强度单位 HP/秒，生命保底 1；护盾、防御及取消伤害事件仍正常结算 |
| `wither` | 魔法 DoT，强度单位 HP/秒，可致死 |
| `break_passive` | 禁止本插件被动触发，并暂时停用仍存活的自身来源被动 Buff；这些状态的时钟继续走。不会删除已生成的独立机关，也不能控制外部直接执行的 Fabled 命令 |
| `armor_break`、`mr_break` | 分别按固定点数降低护甲、魔抗，不是百分比穿透 |
| `resource_drain` | 对玩家每秒扣减当前职业资源，强度单位资源/秒，不改变职业的资源类型或上限 |
| `mark` | 作为可读标记，并暂时揭示本系统隐身/伪装；不消耗潜藏剩余时长。不是任意距离、隔墙的全局发光系统 |
| `haste` | 移速乘 `1+强度`，强度为比例；与最强减速相乘 |
| `attack_haste` | 攻速乘 `1+强度`，强度为比例；与最强攻速减益相乘 |
| `lifesteal`、`spellvamp` | 分别增加普通攻击生命偷取、技能法术吸血的比例属性，每层强度夹在 0–1 |
| `damage_boost`、`exposed` | 分别让输出、承伤乘 `1+强度`；强度为比例 |
| `cc_immune` | 施加时清除并在期间拒绝本系统控制，压制除外；也阻止本插件的常规外力位移 |
| `magic_immune` | 清除并拒绝本系统敌对状态，压制除外，同时免疫 magic 类型伤害。这里的敌对状态不只按伤害类型分类 |
| `invulnerable` | 清除负面状态，包括压制，并免疫伤害、拒绝新的负面状态 |
| `ethereal` | 物理免疫、禁止普攻，魔法承伤乘 1.35；不是穿墙或无碰撞模式 |
| `invisible` | 对观察者隐藏本体、装备及职业模型，没有近身侦测半径；保留本人第一人称和可命中的实体碰撞体 |
| `camouflage` | 同样隐藏，但 5 格内出现敌方玩家时暂时显形；敌人离开、标记到期后，若潜藏仍有效则再次隐藏 |

控制集合是 `slow root tether grounded stun silence disarm suppression airborne grab charm fear taunt sleep blind attack_slow`。除 `suppression airborne grab` 外，普通控制时长在 `tenacity: true` 时按 `ceil(ticks × (1−clamp(韧性,0,1)))` 计算；100% 韧性可让可缩短的本次控制不落地。其他数值减益不会仅因设置 `tenacity: true` 就缩时。

### 净化与潜藏反制

`{"type":"cleanse","target":"self","key":"soft"}` 可用作技能效果。`soft` 只清除 `slow grounded blind attack_slow`；`control` 清除上述控制集合中除压制外的状态；`debuff`、`all` 都清除本系统判定为敌对的状态，仍不清压制。四种模式都清除旧 `slow`；`all` 不代表删除正面 Buff、姿态、护盾或任意原版药水。

战斗潜藏依赖匹配版本的 MobWardrobe 和 ProtocolLib。它通过观察者数据包遮盖隐身、装备、职业 Rig 和发光轮廓，不修改服务器 `isInvisible()`、原版药水、PDC 隐藏引用或其他插件的可见性记录。缺依赖时拒绝本次潜藏 Buff，不保证整个技能回滚已执行效果、消耗或冷却。更新时应停服同步插件；不支持依赖热拔插或热禁用。

主动技能成功进入施放、发出新的普攻以及成功普攻命中，会移除本系统潜藏状态；受到伤害或 DoT 不自动移除。标记、伪装警戒圈只临时显形。原版隐身玩家的身体状态粒子仍按原版隐身限制展示，不能把自定义标记理解为完全改写原版隐身规则。

## 叠层、来源与持续时间

同一目标的同 ID 状态共用一个组。`maxStacks > 1` 的普通应用累加到上限，并刷新普通层的共享时长；`maxStacks = 1` 保留最多 16 份互不支配的普通强度/时长层。强而短的结束后，弱而长的剩余层可继续生效，不会因为刷新强状态而丢掉所有旧时限。当前强度、属性系数和层数选出一个有效层供战斗与 UI 使用。

独立光环每组另允许最多 16 份租约层，它们不会支配、删除其他区域或普通技能的层。多个同机制 ID 的机制强度取最强；不同 ID 的 `stats` 加成相加。因此通常应共享同 ID，不通过改名规避机制的最强规则。

DoT 和资源流失按实际经过的 tick 计算，包含结束前不足一个完整 `interval` 的尾段。被强层压住的弱层不补结算被遮蔽时段。来源职业在施加时固定；来源死亡、离线、失去选职权限或切换职业后，后续周期检查停止该层伤害或资源流失。已登记且控制权验证通过的反射机关可允许未选职业的控制者作为来源，这不是公开 `applyStatus` 的宽松权限入口。

受术者死亡、退出、换世界或重新选职时，清理其战斗临时状态。普通已投递给他人的限时属性/控制不都随施法者离场撤销；强制移动找不到有效来源时不再拉动，DoT 按上述来源检查停止。当前光环成员随来源区域清理而立即移除。**此前已离开并释放的尾效仍到原截止时间结束**，不再追溯归属活动区域；其 DoT 来源检查仍生效。重载配置清理旧临时状态、区域、机关和效果标签；重启不恢复状态快照。

## 独立光环

`area.aura` 是可选对象。省略时保留普通区域扫描和 `hit` 规则；提供后，以持续成员关系应用 Buff，而不是每次扫描叠一次普通 Buff。

| 字段 | 默认值及约束 |
| --- | --- |
| `falloff` | `none`、`linear`、`steps`，默认 `none` |
| `minMultiplier` | 边缘最小系数，默认 0，范围 0–1。系数为 0 的位置不续租 |
| `steps` | 默认 3，范围 1–8，仅用于阶梯衰减；1 表示恒为中心强度 |
| `linger` | 离开或区域正常结束后的尾效，默认 0，范围 0–1200 tick；0 立即解除自己的租约 |
| `requiresBuff` | 默认空，可引用来源身上的稳定 Buff ID；每 tick 检查，姿态消失即可关闭场，不必等下次技能 `interval` |

区域 `duration` 必须至少 2 tick，所有 `effects` 必须是 `buff`。可用 `fixed`/`ground` 做固定场、`follow` 做玩家跟随场，其他已支持锚点继续使用原几何。成员离开几何范围逐 tick 检查；进入、距离强度和技能/效果条件在 `area.every` 的扫描点更新。非手动周期技能的同一来源、同一技能续期现有区域，不反复创建租约；升阶续期使用新阶数。

球形距离使用双方脚点的三维距离除 `radius`；其他形状使用水平中心距离，圆环除外半径，其余除 `max(length,radius)`，再夹在 0–1。线性系数为 `1−(1−minMultiplier) × 距离比例`。阶梯将距离分为 `steps` 段，中心为 1、最外段为 `minMultiplier`。这不是按圆环内外径重新映射，也不是到每条十字臂边缘的最短距离。

可衰减的机制仅为 `slow weaken grievous attack_slow ignite poison wither armor_break mr_break resource_drain haste attack_haste lifesteal spellvamp damage_boost exposed`，或具有非空 `stats` 的 `none`。硬控、缚地的位移开关、标记、免疫、空属性标记只能使用 `falloff: none`；不能用 0.5 系数表示“半个沉默”。机制强度和属性加成各乘距离系数一次。

范围内租约的持续时间为 `-1`，UI 显示无限符号，意思是**仍受本场影响**，不代表永久存档。此时不受韧性缩时；离开转为有限尾效时，可缩短的控制尾效才按韧性折算。重新进入同一租约会按当前距离更新强度和属性系数。自定义 API 持有者负责在自己的区域退出、销毁时释放租约。

### 内置例子

熊猫 `belly` 是仰卧期间跟随本人的 3 格球形软场。技能每 10 tick 续期，区域持续 20 tick、每 4 tick 更新；配置核心为：

```json
{
  "shape":"sphere","anchor":"follow","radius":3,
  "duration":20,"every":4,"hit":"repeat",
  "aura":{"falloff":"steps","minMultiplier":0.4,"steps":3,"linger":0,"requiresBuff":"panda_prone"}
}
```

配合 `weaken` 的 `amount: 0.25`，距中心 0–1、1–2、2–3 格分别使敌人输出降低 25%、17.5%、10%。离开立即解除本来源，仰卧到期也关闭场。其他来源的虚弱继续按原规则存在。

蜜蜂 `flower` 是准星 10 格内创建的半径 3.6 格固定花圃，持续 80 tick、每 4 tick 扫描。`falloff: linear`、`minMultiplier: 0.25`、`linger: 20`。`self`、`ally` 应用 `renewal`，模板 `health_regen: 7`，中心为 +7 HP/秒、边缘 +1.75；敌人应用 `slow` 强度 0.2，中心减速 20%、边缘 5%。离开留下 1 秒尾效；这不是每次扫描立即治疗 7 HP，也不是生成可打碎的蜂巢。

## 受术者 UI 与身体反馈

受影响玩家拥有两条独立 Adventure BossBar：增益和减益。每页两项、每 20 tick 换页，新获得状态和高优先级状态先显示。每项用模板颜色、名称、机制简述与真实剩余秒数，有限时限按剩余 tick 除 20；姿态和在场光环显示无限符号。它不替换记分板、数字生命/资源 actionbar 或其他插件的 BossBar。

`/mobcore effects [页码]` 阅读完整名称、模板说明、当前机制数值和时长；`/mobcore effects toggle` 只持久化本人的状态 HUD 开关，不移除实际状态。UI 同时读取普通 Buff、旧 `legacy_slow`、三类护盾快照和原版药水的真实时长。护盾容量是合计值，蓝盾显示最早到期时间、灰盾显示最早流失耗尽时间、金盾显示容量及剩余次数，不把容量再乘次数。

身体反馈附着在**受术者**上，而非只给施法者看出手粒子。脚踝束点用于定身、缚地、抓取；头顶旋转点用于眩晕、睡眠和强制行动；手侧用于缴械和致盲；上升点用于 DoT、重伤；标记位于头顶；免疫在身体外围形成轮廓。其余状态用腰侧轨道。每项四个稀疏粒子点，同时最多三个状态，低优先级轮换，不为每个 Buff 创建持久展示实体。现有护盾仍由每玩家一个组合展示模型处理。

身体粒子只发给本人及附近实际跟踪、可见的观察者。隐身、战斗潜藏、其他插件隐藏的目标不通过这些粒子向敌人泄露位置；原版隐身时仅本人可见。旁观者不生成这层受术者粒子。

```yaml
status-ui:
  enabled: true
status-effects:
  enabled: true
  interval: 10
  max-statuses: 3
  max-viewers: 16
  radius: 24
```

`interval` 夹在 4–40 tick，`max-statuses` 在 1–3，`max-viewers` 在 1–32（包含本人），半径在 4–48 格。关闭身体特效或 HUD 不影响战斗机制。HTML 编辑器可编辑模板与光环字段、模拟身体粒子、状态栏及倒计时；这是依据配置的浏览器演示，不替代 Minecraft 真服对命中、保护、延迟和多人遮挡的验证。

上述 `config.yml` 呈现选项在插件启动时读取，修改后停服重启。`/mobcore reload` 重载职业目录及其临时运行状态，不重新读取这些展示配置；玩家个人 `effects toggle` 无需重启。

## 插件 API 与保护接入

公开入口在 [`SkillEngine`](../mob-core/src/main/java/dev/mobarena/core/SkillEngine.java)。在 Bukkit 主线程调用，不从异步线程读写实体或状态。读取返回不可变列表，不应缓存为之后仍有效的判定。

| API | 用途 |
| --- | --- |
| `statusReading(LivingEntity)` | 读取引擎 Buff 与旧减速；护盾、原版药水由显示层另外汇总，不包含在此公开读取里 |
| `hasStatus(target,key)`、`hasStatusMechanic(target,mechanic)` | 查询当前有效状态 ID 或机制，不以显示名查询 |
| `isConcealed(Player)`、`canBasicAttack(Player)` | 查询战斗潜藏与本插件普攻门禁 |
| `applyStatus(source,target,key,strength,duration,stacks)` | 正常应用共享 Buff；来源须为有效的选职玩家，敌对状态检查队伍、世界及可攻击性，0 时长/非正强度沿用普通模板回退 |
| `applyAuraBuff(source,target,key,strength,duration,stacks,lease,statScale)` | 应用独立租约。租约为 1–192 字符的稳定来源字符串，属性系数须有限且非负，范围成员通常用 `duration: -1`；省略 `statScale` 的重载默认 1 |
| `clearAuraLease(target,lease)`、`releaseAuraLease(target,lease,linger)` | 只移除指定租约，或转为有界尾效；正尾效上限 1200 tick |

`Model.StatusView` 提供 `key,name,description,kind,mechanic,remainingTicks,stacks,strength,visual,color,icon,priority,statScale`。普通状态的 `strength` 为**每层**强度，机制合计再乘 `stacks`；属性为模板 `stats × stacks × statScale`。光环 `strength` 已含距离衰减，不再乘 `statScale`。显示层生成的护盾快照是例外，`strength` 为总容量、金盾 `stacks` 为次数。

[`StatusApplyEvent`](../mob-core/src/main/java/dev/mobarena/core/StatusApplyEvent.java) 是公开可取消 Bukkit 事件。新增/改变 Buff、姿态和旧减速时提供 `getSource()`、`getTarget()`、`getKey()`、`getMechanic()`、`getStrength()`、`getDuration()`、`getStacks()`、`getAuraLease()`、`getStatScale()`、`isAura()`。时长已折算韧性，姿态和在场租约为 -1；`getStacks()` 是本次加入数，不是合并后的最终组层数。来源仅旧无来源 API 情况可为空。

取消普通应用不会新增状态；取消光环应用只清掉该租约。完全相同的永久租约续期不重复派发事件、不重置 DoT 计时，也不重复同步属性和物品。事件回调后运行时复核来源、受术者和登记身份；回调内清理、换职或重载不能让旧触发链继续创建孤立的永久状态。

该事件不是内置 WorldGuard 适配器。保护插件需自行监听，并处理“已有状态进入保护区域/规则发生变化”，不能只取消首次施加。伤害仍走可取消的原版伤害事件；状态移除、独立护盾 API 和全部原版药水不都走 `StatusApplyEvent`。本插件对 Fabled 的门禁只涵盖经 MobCore 发起的施法，外部命令、其他插件或 Fabled 自身独立调度不自动受控。

## 开销边界与未实现项

共享 Buff 存储最多 1024 个目标、每目标 64 个 ID、全服 4096 个状态组。每个 `maxStacks: 1` 的组最多 16 普通层和 16 租约层；每 tick 最多 512 次周期状态结算。区域沿用每玩家 12 个、全服 256 个、每次扫描 48 个候选等上限。状态展示限频、限人数，未按此测得特定人数下的 TPS 保证。

当前尚未实现真正的猪形变身、濒死分裂复活、自主替人承伤的幻象、在实心墙内移动等高级机制。`ethereal`、`blink`、体素模型和独立显示机关不能等同这些玩法。职业的可玩数值与状态已在配置中表达，仍需服主实服验证保护插件兼容、网络可见性、控制手感和多人平衡；本轮文档不把定向编译或网页演示当作真服验证。
