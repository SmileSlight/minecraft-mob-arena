# Minecraft 荣耀战魂风纯游戏服：全引擎底层 60Hz 技术方案

> **文档定位**：面向**纯游戏服形态**（固定预加载地图、关闭原版生存/饥饿/红石/自然刷怪、仅把 Minecraft 作为 3D 方块渲染与联机底座，支持 **PvP 竞技场 / PvE Boss 副本 / MOBA 争权推线**），提供将双端引擎底层时钟提升至原生 **60Hz（`16.666ms / tick`，原版 20Hz 的整数 3 倍）** 的完整架构设计，并在底座框架、物理运动学、骨骼表现、网络传输四个维度给出多条可选路线与选型建议。  
> **配套对比方案**：若需保留原版 20 TPS 世界循环及第三方玩法 Mod 兼容，请详见 [`02_combat_subsystem_64hz_architecture.md`](./02_combat_subsystem_64hz_architecture.md)。

---

## 目录

- [一、 为什么纯游戏服选“全引擎 60Hz”而非 64Hz](#一-为什么纯游戏服选全引擎-60hz而非-64hz)
- [二、 双端总体技术架构](#二-双端总体技术架构)
- [三、 底层服务端-客户端框架：三条可选路线](#三-底层服务端-客户端框架三条可选路线)
  - [路线 A（推荐首选）：NeoForge / Fabric 1.21.1 双端同源分层 60Hz](#路线-a推荐首选neoforge--fabric-1211-双端同源分层-60hz)
  - [路线 B（多房间 MOBA / 极致轻量推荐）：Minestom 原生 60Hz + Fabric 定制客户端](#路线-b多房间-moba--极致轻量推荐minestom-原生-60hz--fabric-定制客户端)
  - [路线 C（备选/警示）：彻底全量魔改 60Hz（不降频世界层）](#路线-c备选警示彻底全量魔改-60hz不降频世界层)
  - [三条底层路线综合对比](#三条底层路线综合对比)
- [四、 60Hz 单帧流水线与物理运动学：两条可选方案](#四-60hz-单帧流水线与物理运动学两条可选方案)
  - [1. 16.666ms 单帧执行流水线](#1-16666ms-单帧执行流水线)
  - [2. 运动学方案 P1（推荐）：完全接管式格斗/MOBA 运动控制器](#2-运动学方案-p1推荐完全接管式格斗moba-运动控制器)
  - [3. 运动学方案 P2（兼容向）：原版离散物理 3x 量纲重映射](#3-运动学方案-p2兼容向原版离散物理-3x-量纲重映射)
- [五、 荣耀战魂核心战斗状态机与 PvP / PvE / MOBA 统一抽象](#五-荣耀战魂核心战斗状态机与-pvp--pve--moba-统一抽象)
  - [1. 核心战斗状态机与博弈流转](#1-核心战斗状态机与博弈流转)
  - [2. 统一 CombatUnit 抽象：一套系统通吃三大模式](#2-统一-combatunit-抽象一套系统通吃三大模式)
  - [3. 60Hz 数据驱动招式帧表（MoveSet JSON）](#3-60hz-数据驱动招式帧表moveset-json)
- [六、 骨骼动画与打击感表现层：三条可选方案](#六-骨骼动画与打击感表现层三条可选方案)
- [七、 网络同步与延迟补偿：两条可选方案](#七-网络同步与延迟补偿两条可选方案)
- [八、 ≤20 人朋友服硬件配置、带宽测算与 JVM 调优](#八-20-人朋友服硬件配置带宽测算与-jvm-调优)
- [九、 全引擎 60Hz 改造高频避坑清单](#九-全引擎-60hz-改造高频避坑清单)
- [十、 M1 ~ M4 渐进式落地里程碑](#十-m1--m4-渐进式落地里程碑)

---

## 一、 为什么纯游戏服选“全引擎 60Hz”而非 64Hz

当服务器明确定位为**纯游戏服（不跑原版生存、不依赖第三方玩法 Mod）**时，把底层主时钟统一拉到 **60Hz** 具有天然工程红利：

1. **原版 20Hz 的完美整数 3 倍（\(60 = 20 \times 3\)）**：
   - 若强改 64Hz，与原版 20Hz 的比值是 `3.2`（小数），所有残留的原版定时逻辑都无法整除对齐，极易出现周期性抖动与累计漂移。
   - 60Hz 下每 3 帧精准对应 1 个原版 Tick，既可以把不关心的世界杂项直接 `tickIndex % 3 == 0` 降频托管，也可以让所有原版计数器精确乘 3。
2. **与主流格斗游戏帧表和显示器刷新率严丝合缝**：
   - 《荣耀战魂》《街霸 6》《铁拳 8》的底层逻辑帧表均为 **60Hz（`16.666ms / 帧`）**，例如 500ms 轻击 = 30 帧、200ms 招架窗口 = 12 帧、100ms 切防延迟 = 6 帧，可直接沿用成熟格斗设计直觉。
   - 与 60 / 120 / 180 / 240Hz 显示器呈整数倍关系，客户端帧步调（Frame Pacing）无微小抖动。
3. **砍掉原版生存后，改造面缩减 80%**：
   - 关闭自然刷怪、饥饿、红石、熔炉、农作物随机刻与大世界区块生成后，完全不需要审计原版几千处生存魔数，研发精力可 100% 聚焦在**角色移动、战魂战斗、MOBA 技能、Boss AI、骨骼与打击感**。

---

## 二、 双端总体技术架构

![全引擎 60Hz 双端总体架构](./image/01_60hz_overall_architecture.png)

<details>
<summary>查看 PlantUML 源码（<code>./image/puml/01_60hz_overall_architecture.puml</code>）</summary>

```plantuml
@startuml
!theme plain
skinparam defaultFontName "PingFang SC"
skinparam shadowing false
skinparam roundcorner 8
skinparam packageStyle rectangle
skinparam componentStyle rectangle
skinparam nodesep 35
skinparam ranksep 45
skinparam ArrowColor #475569
skinparam ArrowFontColor #1E293B
skinparam ArrowFontSize 11

title 全引擎底层 60Hz 技术方案 - 双端总体架构与可选底座路线

package "客户端 60Hz Mod (16.67ms 逻辑时钟 + 60~240FPS 渲染)" as Client #F0F9FF {
  [锁定视角与三向架势输入\n鼠标增量死区 / 100ms 切防延迟\n输入缓冲队列 (100~150ms)] as C_Input
  [60Hz 本地移动预测器\n锁定平移 Strafe / 1.0格自动上台阶\nRoot Motion 位移校正] as C_Move
  [强可读性战斗 HUD\n三向三角指示器 / 招架白闪\n橙光/蓝光/白光 / 外部威胁提示] as C_HUD
  [骨骼动画与打击感表现\n60Hz 动画融合 Cross-Fade\n顿帧 Hitstop / 刀光 / 火花 / 空间音效] as C_Anim
}

package "双端共享核心库 (game-core, 纯 Java/Kotlin)" as Shared #FEFCE8 {
  [数据驱动招式帧表\nMoveSet JSON (60Hz 帧/毫秒双口径)] as S_MoveSet
  [60Hz 运动学与碰撞公式\n速度/位移曲线/撞墙 Wallsplat 判定] as S_Physics
  [紧致二进制协议编解码\nByteBuf 16~32B 输入与状态包] as S_Proto
}

package "网络传输层 (可选方案 N1 / N2)" as Net #F8FAFC {
  [方案 N1 (推荐默认)\nMC 原生 Netty TCP\nTCP_NODELAY + 服务端延迟补偿] as Net_TCP
  [方案 N2 (公网高对抗进阶)\n控制面 TCP + 战斗数据面 UDP/KCP] as Net_UDP
}

package "服务端 60Hz 核心引擎 (权威裁决)" as Server #FFF1F2 {
  [统一 CombatUnit 抽象\n玩家英雄 / PvE Boss / MOBA 小兵] as SV_Unit
  [60Hz 荣耀战魂战斗状态机\n三向攻防 / 变招 / 招架 / 破防 / 复仇] as SV_FSM
  [MOBA 与 PvE 扩展层\n技能 Q/E/R 接入 FSM / 兵线 / 占点 / Boss AI] as SV_Mode
  [权威移动与地形交互\n招式追踪 / 撞墙硬直 / 地形杀判定] as SV_Move
}

package "服务端底层底座 (可选路线 A vs 路线 B)" as Base #F0FDF4 {
  package "路线 A (推荐首选): NeoForge/Fabric 1.21.1 分层 60Hz" as RouteA #DCFCE7 {
    [60Hz 主循环核心\n每 16.67ms 驱动游戏域] as RA_60
    [20Hz 世界降频壳 (tick % 3 == 0)\n关闭生存/刷怪/红石，仅留地图与基础同步] as RA_20
  }
  package "路线 B (多房间/极致轻量): Minestom 原生 60Hz" as RouteB #E0F2FE {
    [原生 60 TPS 调度器\n零 Mojang 生存包袱] as RB_60
    [多对局 Instance 隔离\n单进程并发多张竞技场/MOBA 地图] as RB_Inst
  }
}

' 共享库依赖
C_Move -down-> S_Physics : 复用预测公式
SV_Move -up-> S_Physics : 权威校验
C_Anim -down-> S_MoveSet : 读取时间轴与特效点
SV_FSM -up-> S_MoveSet : 读取帧表窗口
C_Input -right-> S_Proto
SV_FSM -left-> S_Proto

' 网络流
C_Input -down-> Net_TCP : 60Hz 输入包
Net_TCP -down-> SV_FSM : 权威执行
SV_FSM -up-> Net_TCP : 60Hz 状态快照
Net_TCP -up-> C_HUD : 同步攻防提示与帧进度
Net_TCP -up-> C_Anim : 驱动动作与顿帧
Net_TCP -[hidden]right-> Net_UDP

' 服务端内部流
SV_FSM -right-> SV_Unit
SV_Mode -left-> SV_Unit
SV_Mode -down-> SV_FSM : 技能转化为特殊招式
SV_FSM -down-> SV_Move : 驱动 Root Motion / 投掷位移

' 底座驱动
RA_60 -up-> SV_FSM : 每帧驱动 (16.67ms)
RB_60 -up-> SV_FSM : 每帧驱动 (16.67ms)
RA_60 -right-> RA_20 : 每 3 帧触发 1 次
RB_60 -right-> RB_Inst

@enduml
```

</details>

---

## 三、 底层服务端-客户端框架：三条可选路线

### 路线 A（推荐首选）：NeoForge / Fabric 1.21.1 双端同源分层 60Hz

**核心思路**：锁定一个现代 LTS 生态版本（推荐 **MC 1.21.1 NeoForge** 或 **Fabric**），通过 Mixin 将服务端 `MinecraftServer` 与客户端 `DeltaTracker` 的主时钟统一改成 **60Hz（`16.666ms`）**。
- **60Hz 核心域**：玩家输入、角色移动物理、三向战斗状态机、MOBA 技能与弹道、PvE Boss/小兵 AI、粒子特效、客户端骨骼与 HUD。
- **20Hz 降频壳**：关闭 `doMobSpawning`、`randomTickSpeed=0`、`naturalRegeneration=false`、`doDaylightCycle=false` 等原版生存规则，其余少量必须保留的世界维护代码包裹在 `if (tickIndex % 3 == 0)` 中，维持 20Hz。

**关键实现锚点**：
- 服务端将原版 `ServerTickRateManager` / 主循环步进常量改为 `16_666_667ns`，使用高精度 `System.nanoTime()` 累计误差补偿，避免 `Thread.sleep` 漂移。
- 客户端同步将 `DeltaTracker.Timer` 的 `msPerTick` 改为 `1000.0f / 60.0f`，保证渲染插值 `partialTick` 基于 60Hz 边界平滑计算。
- 禁用或重写 `ServerGamePacketListenerImpl` 的原版移动过快校验，避免闪避滑步与 Root Motion 被服务端误判拉回。

**优点**：双端代码同源（直接共用碰撞查询、坐标、招式表与网络注册）；地图可直接用 Axiom / WorldEdit 搭建；无缝配合 Sodium / Iris 光影。  
**代价**：强绑定单一 MC 版本，不兼容会改写玩家移动/生存时钟的第三方玩法 Mod。

---

### 路线 B（多房间 MOBA / 极致轻量推荐）：Minestom 原生 60Hz + Fabric 定制客户端

**核心思路**：服务端彻底抛弃 Mojang 原版服务端，使用 **Minestom**（纯 Java 从零编写、兼容 MC 协议的小游戏服务器框架），客户端继续使用 **Fabric 1.21.1 定制 Mod**，双方通过独立的纯 Java/Kotlin 模块 `game-core` 共享招式帧表、运动学公式和二进制协议。

**核心优势**：
- **原生参数设 60 TPS**：Minestom 本身没有任何原版生存/红石/刷怪包袱，可通过启动配置（`minestom.tps=60`）原生运行 60Hz。
- **单进程多房间 Instance 隔离**：若你们计划做 MOBA 争权（4v4）+ 1v1 擂台 + PvE 副本多个并发对局，Minestom 允许在一台极低配置的机器里同时挂载多张隔离的地图副本，且单帧耗时可稳定在 `1~2ms`。
- **代码绝对干净**：不需要写任何服务端 Mixin 去对抗 Mojang 的历史代码。

**代价**：
- 服务端没有现成原版 AI / 实体状态逻辑，小兵寻路、Boss 行为树、方块碰撞检测（可直接复用 Minestom 的轻量碰撞与自建导航网格）都需要自己按游戏服标准写；
- 需要自己维护 `game-core` 跨端同步契约，初期搭框架成本比路线 A 高约 2~3 周。

---

### 路线 C（备选/警示）：彻底全量魔改 60Hz（不降频世界层）

**核心思路**：不采用 `tickIndex % 3 == 0` 降频，而是把原版所有世界逻辑（红石、液体、药水、熔炉、所有原版生物、全部粒子与动画）逐个重写为 60Hz 等价数值。

**结论**：**在纯游戏服场景下性价比极低，明确不推荐**。因为你需要审查上千个硬编码 Tick 常量（吃东西、着火、溺水、红石中继器、原版 AI 冷却等），工作量暴增 5 倍以上，却对《荣耀战魂》式 MOBA / PvE / PvP 的核心玩法没有任何增益。

---

### 三条底层路线综合对比

| 评估维度 | 路线 A：NeoForge/Fabric 分层 60Hz（推荐首选） | 路线 B：Minestom 60Hz + Fabric 客户端 | 路线 C：原版全量魔改 60Hz |
| :--- | :--- | :--- | :--- |
| **开发周期（到可玩 MVP）** | **快（4~8 周）** | 中（6~10 周） | 极慢（半年+） |
| **双端代码复用度** | **极高（天然同源）** | 高（需抽 `game-core`） | 高 |
| **多房间/多局 MOBA 并发** | 中（需自行管理多维度/多服） | **极佳（原生 Instance 隔离）** | 差 |
| **20 人满载单帧 CPU 耗时** | 2 ~ 5 ms | **1 ~ 2.5 ms** | 8 ~ 14 ms（抖动大） |
| **地图制作与画质 Mod 兼容** | 极佳（WorldEdit + Sodium/Iris） | 佳（客户端支持 Sodium/Iris，地图需导出极简格式） | 中 |
| **适合团队画像** | 1~3 人想最快做出高质感成品 | 有扎实后端架构经验、规划多模式/多房间长线运营 | 仅限极端科研/纯原版物理魔改爱好 |

---

## 四、 60Hz 单帧流水线与物理运动学：两条可选方案

### 1. 16.666ms 单帧执行流水线

![60Hz 单帧执行流水线](./image/02_60hz_tick_pipeline_and_physics.png)

<details>
<summary>查看 PlantUML 源码（<code>./image/puml/02_60hz_tick_pipeline_and_physics.puml</code>）</summary>

```plantuml
@startuml
!theme plain
skinparam defaultFontName "PingFang SC"
skinparam shadowing false
skinparam roundcorner 8
skinparam ActivityBackgroundColor #F8FAFC
skinparam ActivityBorderColor #475569
skinparam ActivityDiamondBackgroundColor #FEFCE8
skinparam ActivityDiamondBorderColor #CA8A04
skinparam ArrowColor #475569
skinparam FontSize 12

title 全引擎 60Hz 单帧执行流水线 (预算 16.666ms) 与 3x 分层调度

start

:Step 0: nanoTime 高精度步长对齐\n累加帧序号 tickIndex++ (单帧预算 16.666ms);

:Step 1: 消费 60Hz 客户端输入包\n更新三向架势目标 / 压入 100~150ms 输入缓冲槽;

:Step 2: 推进 CombatUnit 战斗状态机\n- 推进前摇 / 变招窗 / 招架窗 / 生效 / 后摇\n- 处理体力消耗、精力耗尽(OOS)与复仇值衰减\n- 检查缓冲槽并在硬直结束当帧零延迟无缝衔接;

:Step 3: 执行 60Hz 运动学与位移计算\n- 方案 P1: 自定义锁定平移 / 闪避滑步 / Root Motion\n- 方案 P2: 3x 重映射物理 (v/3, g/9, drag^(1/3))\n- 1.0 格自动上台阶 & 投掷撞墙(Wallsplat)/坠落检测;

:Step 4: 战斗交互与技能命中裁决\n- 主锁定目标: 时间轴 + 距离 + 夹角 + 架势/招架窗校验\n  (附带 <=100ms 服务端延迟补偿)\n- 外部混战目标: 扇形/胶囊范围扫掠 -> 外部格挡判定\n- MOBA 技能弹道步进与控制/护盾/霸体结算;

:Step 5: 推进 PvE Boss 与 MOBA 兵线 AI\n- 精英/Boss: 完整三向读招与技能状态机\n- 兵线小兵: 轻量群体寻路与范围清理受击逻辑;

:Step 6: 打包并 Flush 紧致二进制状态快照\n推送动作进度、架势闪光、血量/体力、位置与顿帧事件;

if (是否启用路线 A 且 tickIndex % 3 == 0 ?) then (是: 每 50ms 触发 1 次)
  :Step 7: 20Hz 原版世界轻量维护\n- 仅执行对局计时、地图基础状态、非核心方块实体\n- 原版刷怪 / 饥饿 / 红石 / 随机刻保持关闭; <<#DCFCE7>>
else (否: 跳过世界维护)
endif

:Step 8: 帧耗时监控与 ZGC 毛刺统计\n记录 frameTimeMs，高精度休眠至下一 16.666ms 边界;

stop
@enduml
```

</details>

### 2. 运动学方案 P1（推荐）：完全接管式格斗/MOBA 运动控制器

原版 Minecraft 的移动手感天生带冰面惯性与跳劈起跳，非常不适合《荣耀战魂》的稳重站姿与步法博弈。**强烈推荐直接双端接管角色运动学**：

- **三种运动态切换**：
  1. **自由跑动态（Free Move）**：用于 MOBA 转线、跑图占点，支持疾跑和冲刺攻击起手；
  2. **锁定平移态（Locked Strafe）**：镜头与角色朝向自动锁定目标，WASD 映射为绕目标的弧形侧移与进退步，无原版惯性打滑；
  3. **动作根位移态（Root Motion）**：挥刀前踏、闪避滑步、破防投掷推人期间，角色速度完全由招式曲线 `rootMotionCurve` 驱动，禁止玩家通过键盘微调逃逸出招距离。
- **地形友好增强**：
  - 统一将战斗角色**自动上台阶高度（Step Height）提升至 `1.0` 格**，彻底解决 MC 中在 1 格高台阶或半砖上打架卡脚的问题；
  - 破防投掷或击退位移的每一帧做体素碰撞检测：若角色水平撞击实心方块且剩余推力大于阈值，立刻截停位移并触发 **撞墙硬直（Wallsplat）**；若推出悬崖且下方无支撑，触发 **地形杀**。

### 3. 运动学方案 P2（兼容向）：原版离散物理 3x 量纲重映射

如果你仍希望保留原版跳跃、冰面、水流等原汁原味手感，则必须按物理量纲重算原版 20Hz 公式（切忌简单全部除以 3）：

| 物理量 | 原版 20Hz 基准值 | 60Hz 等价换算公式 | 60Hz 参考值 |
| :--- | :--- | :--- | :--- |
| 速度（行走/起跳初速度） | \(v_{20}\) | \(v_{60} = v_{20} / 3\) | 起跳初速度需经欧拉积分微调约 `0.143 ~ 0.145`（确保仍能跳上 1.25 格） |
| 重力加速度 | `0.08` 格/tick² | \(g_{60} = g_{20} / 9\) | `0.008889` 格/tick² |
| 空气竖直阻尼 | `0.98` | \(d_{60} = 0.98^{1/3}\) | `0.993288` |
| 地面水平摩擦系数 | `0.6 × 0.91 = 0.546` | \(f_{60} = 0.546^{1/3}\) | `0.81733` |

> 注意：箭矢、抛射物、掉落物、击退衰减均需按同一套量纲同步改造，否则会出现物体速度错乱。

---

## 五、 荣耀战魂核心战斗状态机与 PvP / PvE / MOBA 统一抽象

### 1. 核心战斗状态机与博弈流转

![荣耀战魂核心战斗状态机](./image/03_for_honor_combat_fsm_and_clash.png)

<details>
<summary>查看 PlantUML 源码（<code>./image/puml/03_for_honor_combat_fsm_and_clash.puml</code>）</summary>

```plantuml
@startuml
!theme plain
skinparam defaultFontName "PingFang SC"
skinparam shadowing false
skinparam roundcorner 10
skinparam StateBackgroundColor #F8FAFC
skinparam StateBorderColor #475569
skinparam ArrowColor #475569
skinparam ArrowFontColor #1E293B
skinparam ArrowFontSize 11

title 荣耀战魂式核心战斗状态机 (60Hz 帧表驱动，支持 PvP / PvE Boss / MOBA 技能)

[*] --> IDLE_FREE : 出生 / 脱战

state "自由移动态 (IDLE_FREE)" as IDLE_FREE #F0F9FF
state "锁定中立架势 (LOCKED_NEUTRAL)" as NEUTRAL #DCFCE7 {
  state "上/左/右三向架势\n切换防向有 100ms(6帧) 生效延迟" as GUARD
}

IDLE_FREE --> NEUTRAL : 锁定目标
NEUTRAL --> IDLE_FREE : 解锁 / 超距丢失视线

state "招式起手与博弈态" as ATTACK_GROUP #FFF1F2 {
  state "轻击前摇\n(500~550ms / 30~33帧)" as LIGHT_START
  state "重击前摇\n(800~900ms / 48~54帧)\n可附带橙光不可格挡/白光霸体" as HEAVY_START
  state "MOBA技能/体术撞击\n(橙光Bash / 蓝光不可闪避)" as SKILL_START
  state "破防起手 (GB)\n(400ms / 24帧)" as GB_START
  state "招架判定窗 (Parry Window)\n命中前 200~250ms(12~15帧)\n客户端指示器白闪" as PARRY_WIN
  state "生效命中帧 (Active Hit)" as ACTIVE
  state "后摇与取消窗 (Recovery)\n支持连段派生 / 闪避取消" as RECOVERY
}

NEUTRAL --> LIGHT_START : 轻击输入
NEUTRAL --> HEAVY_START : 重击输入
NEUTRAL --> SKILL_START : 技能 Q/E/R 或 撞击
NEUTRAL --> GB_START : 破防输入

HEAVY_START --> NEUTRAL : 变招取消 (Feint)\n前摇 400ms 窗内取消
LIGHT_START --> PARRY_WIN
HEAVY_START --> PARRY_WIN
SKILL_START --> ACTIVE : 体术不可招架(仅可闪避)
SKILL_START --> PARRY_WIN : 武器类技能可招架

PARRY_WIN --> ACTIVE : 未被招架
ACTIVE --> RECOVERY : 结算伤害/格挡/削血
RECOVERY --> LIGHT_START : 派生连段(输入缓冲命中)
RECOVERY --> HEAVY_START : 派生终结重击
RECOVERY --> NEUTRAL : 后摇结束

state "防御与受击惩戒态" as DEF_GROUP #FEFCE8 {
  state "闪避与偏斜 (Dodge / Deflect)\n具备无敌帧，克制撞击与攻击\n但被蓝光(不可闪避)与破防抓" as DODGE
  state "被招架大硬直 (Parried Stun)\n轻击招架 900ms / 重击招架 600ms" as PARRIED
  state "破防命中 / 反破防窗口\n(300ms / 18帧 CGB 窗)" as GB_HIT
  state "撞墙大硬直 (Wallsplat)\n破防投掷撞击实心方块触发" as WALLSPLAT
  state "体力耗尽态 (OOS)\n灰屏/减速/被投掷倒地大惩戒" as OOS
  state "复仇爆气 (Revenge)\n被多人围攻蓄满激活\n无限体力+全霸体+护盾" as REVENGE
}

NEUTRAL --> DODGE : 方向+闪避键
DODGE --> NEUTRAL : 闪避结束
DODGE --> GB_HIT : 闪避前摇被破防抓取

PARRY_WIN --> PARRIED : 对手在白闪窗内同向重击招架\n(触发双端 60~80ms Hitstop 顿帧)
GB_START --> GB_HIT : 命中非霸体/闪避/重击前摇目标
GB_HIT --> NEUTRAL : 300ms 内按破防触发反破防(CGB)
GB_HIT --> WALLSPLAT : 投掷轨迹碰撞实心墙体
GB_HIT --> NEUTRAL : 硬直结束
WALLSPLAT --> NEUTRAL : 大硬直结束
PARRIED --> NEUTRAL : 硬直结束

NEUTRAL --> OOS : 精力耗尽 (Stamina <= 0)
OOS --> NEUTRAL : 精力恢复至 100%
NEUTRAL --> REVENGE : 多人围攻复仇条满激活
REVENGE --> NEUTRAL : 复仇持续时间结束

@enduml
```

</details>

### 2. 统一 CombatUnit 抽象：一套系统通吃三大模式

为了避免把 PvP、PvE 和 MOBA 写成三套割裂的代码，服务端建立统一的领域抽象 `CombatUnit`，通过能力位掩码（Capability Flags）区分不同角色层级：

| 实体类型 | 启用能力 | 战斗交互规则 |
| :--- | :--- | :--- |
| **玩家英雄** | 完整三向架势 + 连段 + 招架 + 破防 + 技能槽（Q/E/R）+ 复仇条 | 核心博弈主体；MOBA 技能本质上是**带冷却的特殊 MoveSet 招式**（如 Q 霸体突进、E 蓝光不可闪避横扫、R 橙光不可格挡斩杀），可与普攻、变招、招架形成深度联动 |
| **PvE Boss / 精英怪** | 完整三向架势 + 阶段机制招式 + 韧性/破防条 | 由 60Hz AI 状态机按概率读招、假动作变招、释放橙光大招；玩家连续招架可削减 Boss 韧性条触发处决大僵直 |
| **MOBA 兵线小兵 / 杂兵** | 简化单向受击 + 范围清理（无三向 HUD） | 参考《荣耀战魂》争权模式 B 点兵线：不参与三向锁敌博弈，防止团战 HUD 过载；吃英雄的范围横扫（Zone Attack）快速清线，同时提供站位干扰、推塔和经验经济 |

> **判定策略原则**：
> - **锁定主目标（1v1）**：优先走**时间轴 + 距离 + 朝向夹角 + 架势/闪避无敌帧**的格斗帧表判定，严禁纯靠 3D 武器 OBB 物理扫掠（易穿模、漏判）。
> - **多人混战外部波及（Gank / 清兵）**：命中帧额外执行一次轻量扇形/胶囊空间查询，侧方敌人在相对方向防向一致时触发**外部格挡（External Guard）**，并为被围攻方累计**复仇值（Revenge）**。

### 3. 60Hz 数据驱动招式帧表（MoveSet JSON）

招式与技能全部使用结构化 JSON 定义，同时标注 60Hz 帧数口径，双端加载同一份资源包，天然支持热重载调参：

```json
{
  "moveId": "warden_top_heavy_unblockable",
  "category": "HEAVY_FINISHER",
  "guardDirection": "TOP",
  "totalTicks60Hz": 96,
  "startupTicks": 54,
  "feintWindowTicks": [24, 30],
  "parryWindowTicks": [36, 48],
  "hitTick": 54,
  "recoveryTicks": 42,
  "staminaCost": 12,
  "damage": 30,
  "chipDamage": 6,
  "hitstopTicks": 4,
  "properties": ["UNBLOCKABLE"],
  "chainTransitions": [],
  "rootMotionKeyframes": [
    { "tick": 0, "forwardStep": 0.0 },
    { "tick": 36, "forwardStep": 0.85 },
    { "tick": 54, "forwardStep": 1.25 }
  ]
}
```

---

## 六、 骨骼动画与打击感表现层：三条可选方案

Minecraft 方块人天生肢体辨识度低于写实 3A 模型，因此**可读性（HUD + 闪光 + 音效）与动作融合质量**决定了成品上限。提供三条可选方案：

| 方案 | 技术栈 | 优点 | 局限与适用场景 |
| :--- | :--- | :--- | :--- |
| **方案 V1（推荐快出效果）** | **PlayerAnimator / GeckoLib（或 AzureLib）** + 自写 60Hz 动作驱动层 | 生态成熟，可直接用 **Blockbench** 制作带关键帧的多关节动作与武器绑点，研发门槛低 | 需自写动作混合过渡（Cross-Fade）与局部顿帧暂停逻辑，避免动作切换生硬瞬跳 |
| **方案 V2（上限最高，推荐长线）** | **自研轻量化方块多关节骨骼（20~24 骨）** + 60Hz 四元数插值融合 | 完美契合 60Hz 招式时间轴，可精确控制“上半身切防向 + 下半身平移”的**分层骨骼混合（Layered Blending）**，动作丝滑度最高 | 需要具备基础 OpenGL / MC PoseStack 骨骼矩阵开发能力，前期造轮子约 2~3 周 |
| **方案 V3（快速验证 Demo）** | **复用 Epic Fight（史诗战斗）渲染与骨骼层**，剥离其原有战斗逻辑 | 立即可得成品级多关节动画、武器拖尾和第三人称视角 | 强绑定 Epic Fight 的版本与内部类结构，若做 MOBA 技能/双人处决/60Hz 底层改造，后期容易与其原有状态机严重冲突 |

**打击感四件套（无论选哪条方案都必做）**：
1. **三向三角指示器 + 白闪**：屏幕准星/目标胸口投射三向 HUD，进入招架窗口当帧触发高对比度白闪。
2. **颜色与音效语义统一**：不可格挡（橙色火焰 + 低沉重金属嗡鸣）、不可闪避（蓝色残影拖尾）、霸体（角色周身白光轮廓）、破防（盾牌图标 + 标志性声效）。
3. **局部顿帧（Hitstop）**：重击命中或招架成功时，对双方客户端施加 `3~5 帧（50~83ms）` 局部动作冻结 + 金属火星粒子 + 轻微屏幕震动。
4. **分阶段做处决**：MVP 期先用“重击击杀播放单人斩杀动作 + 敌方倒飞特效 + 回血”替代，待战斗主干成熟后再补带地形安全检测的双人同步处决。

---

## 七、 网络同步与延迟补偿：两条可选方案

### 方案 N1（推荐 ≤20 人朋友服默认）：MC 原生 Netty TCP + 紧致二进制包 + 服务端固定窗延迟补偿
- **协议设计**：严禁使用 NBT/JSON 传输高频帧数据。使用 `ByteBuf` 紧凑二进制编码：
  - 客户端上行 `CombatInputFramePacket`：**16 字节**（帧序号 `int` + 客户端毫秒 `int` + 移动量化 `short` + 架势/按键位掩码 `short` + 锁定目标 ID `int`）。
  - 服务端下行 `CombatUnitSnapshotPacket`：**单实体 24 字节**（实体 ID + 压缩坐标/朝向 + 当前状态/招式 ID + 已执行帧数 + 架势/血量/体力字节）。
- **手感保障三板斧**：
  1. **输入缓冲（Input Buffering）**：客户端和服务端保留 `100~150ms（6~9 帧）` 指令缓冲，在硬直/后摇结束前提前按出的连招、闪避、反破防自动在可行动第一帧无缝衔接；
  2. **合法窗口延迟补偿（Lag Compensation）**：招架包附带客户端相对攻击起手的偏移量，服务端在 `<=100ms` 合理 RTT 误差阈值内回溯校验是否落入招架窗口，避免 60~100ms 延迟下“屏幕按出却挨打”；
  3. **客户端本地预测**：切防向、锁定平移、招式起手动画本地 0 延迟播放，服务端快照仅在状态偏差超阈值时平滑纠偏。

### 方案 N2（公网高对抗 / 跨地区进阶）：Netty 控制面 + 独立 UDP/KCP 战斗数据面
- **解决痛点**：MC 原生 Netty 基于 TCP，公网若出现轻微丢包（1~2%），TCP 队头阻塞会造成 `50~150ms` 短暂冻结，削弱 60Hz 优势。
- **实现方式**：登录、地图区块、聊天、结算走 MC 原生 TCP；60Hz 高频输入包与状态快照走双端 Mod 自建的 **UDP（或 KCP 可靠微延迟模式）** 端口，状态快照只认最新帧号、过期包直接丢弃，彻底消除队头阻塞。
- **代价**：需要服务器额外开放一个 UDP 端口，且需处理部分家庭宽带 NAT/运营商 UDP 限速回退到 TCP 的兜底逻辑。

---

## 八、 ≤20 人朋友服硬件配置、带宽测算与 JVM 调优

### 1. 带宽精确测算（60Hz，按紧凑二进制包 + TCP/IP 60B 包头）
- **分散对战（如 10 组 1v1 或 2~3 组 4v4 隔离地图）**：单人服务端上行约 `0.06 ~ 0.12 Mbps`，20 人满载战斗约 **1.5 ~ 2.5 Mbps**。
- **极端峰值（20 人全员同屏大乱斗，每帧广播其余 19 人快照）**：单包约 `60 + 19 × 24 = 516 B`，单人上行约 `0.25 Mbps`，20 人全服上行约 **5 Mbps**；叠加技能特效事件与地图初次加载峰值，建议预留 **15 ~ 20 Mbps** 上行带宽。

### 2. 推荐服务器配置矩阵

| 使用场景（≤20 人） | 推荐底座 | CPU 要求 | 内存（含 ZGC 余量） | 上行带宽 | 硬盘 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **纯竞技场 PvP / PvE Boss 副本** | 路线 A（NeoForge/Fabric 60Hz） | **4 核独享高主频**（3.5GHz+） | **8 GB**（JVM 分 5~6 GB） | 15~20 Mbps 固定，或按流量 50~100 Mbps 峰值 | 30 GB SSD |
| **MOBA 争权（含兵线/野怪/占点）** | 路线 A（NeoForge/Fabric 60Hz） | **4~6 核独享高主频**（3.8GHz+） | **8~12 GB**（JVM 分 6~8 GB） | 20 Mbps 固定，或按流量 100 Mbps 峰值 | 40 GB SSD |
| **多房间并发竞技场 / MOBA** | 路线 B（Minestom 60Hz） | **4 核高主频** | **4~6 GB**（JVM 分 3~4 GB） | 15~20 Mbps 固定，或按流量 50~100 Mbps 峰值 | 20 GB SSD |

> **避坑提示**：切忌购买低主频老洋垃圾（如 E5-2680）或超售严重的共享核 VPS——60Hz 单帧预算仅 `16.67ms`，宿主机一次 20ms 的 CPU 抢占就会导致全服可见卡顿。若家里有闲置台式机/小主机（如 i5-12400 / R5 5600 + 16G）配合高带宽中转机转发，性价比与单核性能往往远超同价位云服务器。

### 3. Java 21+ 低停顿 JVM 启动参数（防止 GC STW 击穿 16.67ms）

```bash
java -Xms6G -Xmx6G \
  -XX:+UseZGC -XX:+ZGenerational \
  -XX:+AlwaysPreTouch \
  -XX:+UnlockExperimentalVMOptions \
  -XX:+DisableExplicitGC \
  -jar server.jar nogui
```

- **分代 ZGC** 可将 GC 停顿稳定压在 **`< 1ms`**，彻底消除传统 G1GC 周期性 `30~80ms` STW 导致的 60Hz 连丢数帧现象；同时战斗 60Hz 热路径中应复用坐标与包缓冲对象，降低瞬时分配速率。

---

## 九、 全引擎 60Hz 改造高频避坑清单

1. **原版反作弊疯狂拉回（Rubber-banding）**：60Hz 下客户端发包频率翻 3 倍，加上闪避位移与 Root Motion 瞬时速度极高，必须禁用或重写服务端 `ServerGamePacketListenerImpl` 的移动过快/浮空校验，改为由游戏服自己的 60Hz 运动控制器做权威校验。
2. **忘记同步改客户端 `DeltaTracker`**：只改服务端 60Hz 而不改客户端逻辑时钟，会导致客户端渲染插值与本地预测仍按 50ms 步进，画面会出现剧烈抖动与动作抽搐。
3. **地图装饰物阻挡与高低差地狱**：MC 中的野草、花、栅栏、地毯、1 格坑洞和浅水会严重破坏锁定平移与招式追踪。**硬规矩：所有交战区地面必须规整，装饰物全部无碰撞，高台/墙壁只服务于地形杀与撞墙硬直。**
4. **动画资产过早铺摊子**：1 个完整战魂英雄起步需要 35~50 条动作（三向待机/轻重击/格挡/弹刀/破防/四向闪避/倒地/技能）。务必先只做 **1 个全能模板英雄** 把骨骼混合与手感磨到 90 分，再量产其他英雄。
5. **在 60Hz 线程做阻塞 IO**：任何数据库读写、战绩落盘、皮肤加载必须全异步化，绝对禁止阻塞 60Hz 主循环。

---

## 十、 M1 ~ M4 渐进式落地里程碑

- **M1（底座验证，2 周）**：完成路线 A（或 B）双端原生 60Hz 时钟与监控面板；实现方案 P1 锁定平移、1.0 格上台阶与 16B 二进制输入/快照同步；20 人压测机器人同屏稳定 `< 5ms/帧`。
- **M2（战魂博弈原型，2~3 周）**：上线 1 个标准近战英雄，打通三向架势、100ms 切防延迟、轻重击、变招（Feint）、招架（Parry）、破防/反破防、精力条与撞墙硬直，补齐三角 HUD 白闪、顿帧 Hitstop 与音效。
- **M3（模式拓展，3 周）**：基于 `CombatUnit` 接入 MOBA 技能（Q/E/R 状态机化）、兵线小兵清线与占点规则，或接入 1 个完整三向读招 PvE Boss 副本；补齐外部格挡与复仇爆气系统。
- **M4（表现力打磨与联机调优，2~3 周）**：替换高质量 Blockbench 多关节动作与分层融合、武器刀光与粒子；针对 50~120ms 真实公网延迟调优输入缓冲与延迟补偿阈值；按需决定是否开启方案 N2（UDP/KCP）。
