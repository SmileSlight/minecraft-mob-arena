# Minecraft 荣耀战魂风游戏服：世界 20 TPS + 独立 64Hz（可配至 128Hz）战斗子系统技术方案

> **文档定位**：保持 Minecraft 原版服务端与客户端世界循环维持 **20 TPS（`50ms / tick`）** 不动，通过**双时钟解耦 + Netty I/O 旁路直通**，将《荣耀战魂》核心战斗（三向架势、变招、招架、破防、战斗位移、MOBA 技能判定）抽离至独立高刷战斗子引擎（默认 **64Hz / `15.625ms`**，纯毫秒数据驱动，支持单行配置切换 **60Hz / 64Hz / 128Hz**）。  
> **配套对比方案**：若目标是完全脱离原版生存生态、连平时移动物理也原生 60Hz 的纯游戏服，请详见 [`01_full_engine_60hz_architecture.md`](./01_full_engine_60hz_architecture.md)。

---

## 目录

- [一、 核心设计理念：为什么不改 20 TPS 也能跑出真 64Hz/128Hz](#一-核心设计理念为什么不改-20-tps-也能跑出真-64hz128hz)
- [二、 双时钟解耦总体架构](#二-双时钟解耦总体架构)
- [三、 服务端高频调度：三条可选路线](#三-服务端高频调度三条可选路线)
  - [路线 A（推荐首选）：独立战斗循环线程 + Netty I/O 无锁旁路直通](#路线-a推荐首选独立战斗循环线程--netty-io-无锁旁路直通)
  - [路线 B（开发最简 / 零多线程坑）：主线程间隙插帧调度](#路线-b开发最简--零多线程坑主线程间隙插帧调度)
  - [路线 C（多服扩容进阶）：独立进程 / Native 侧车战斗引擎](#路线-c多服扩容进阶独立进程--native-侧车战斗引擎)
  - [三条调度路线综合对比](#三条调度路线综合对比)
- [四、 线程安全与地形碰撞解法：两条可选方案](#四-线程安全与地形碰撞解法两条可选方案)
  - [方案 C1（纯竞技场/MOBA 固定地图推荐）：只读烘焙体素网格](#方案-c1纯竞技场moba-固定地图推荐只读烘焙体素网格)
  - [方案 C2（可变地形/大世界兼容）：双缓冲滑动窗口碰撞快照](#方案-c2可变地形大世界兼容双缓冲滑动窗口碰撞快照)
- [五、 64Hz 招架交互时序、毫秒帧表与 64Hz vs 128Hz 评估](#五-64hz-招架交互时序毫秒帧表与-64hz-vs-128hz-评估)
  - [1. 端到端重击起手与招架（Parry）交互时序](#1-端到端重击起手与招架parry交互时序)
  - [2. 纯毫秒（ms）数据驱动：一键切换 60Hz / 64Hz / 128Hz](#2-纯毫秒ms数据驱动一键切换-60hz--64hz--128hz)
  - [3. 客观看待 64Hz 与 128Hz 的真实收益](#3-客观看待-64hz-与-128hz-的真实收益)
- [六、 客户端双态表现接管：两条可选方案](#六-客户端双态表现接管两条可选方案)
- [七、 网络传输与紧凑二进制协议：两条可选方案](#七-网络传输与紧凑二进制协议两条可选方案)
- [八、 ≤20 人朋友服硬件配置、64Hz/128Hz 带宽测算与 JVM 调优](#八-20-人朋友服硬件配置64hz128hz-带宽测算与-jvm-调优)
- [九、 双时钟解耦高频避坑清单](#九-双时钟解耦高频避坑清单)
- [十、 终极选型对照：全引擎 60Hz vs 战斗子系统 64Hz](#十-终极选型对照全引擎-60hz-vs-战斗子系统-64hz)
- [十一、 M1 ~ M4 渐进式落地里程碑](#十一-m1--m4-渐进式落地里程碑)

---

## 一、 核心设计理念：为什么不改 20 TPS 也能跑出真 64Hz/128Hz

工程上很多人误以为 Minecraft 的网络发包和交互响应被底层锁死在 20Hz，其实并非如此：

1. **MC 底层网络基于 Netty 且默认开启 `TCP_NODELAY`**：客户端发送的自定义二进制包抵达服务端 Netty I/O 线程的耗时是毫秒级的。原版逻辑之所以表现为 20Hz（50ms 一格），仅仅是因为原版解码后调用了 `PacketUtils.ensureRunningOnSameThread()`，把包塞进 MC 主线程任务队列里**干等到下一个 50ms Tick 才消费**。
2. **只要在 Netty 管线中拦截战斗自定义包并旁路直通到独立 64Hz/128Hz 战斗线程**，同时让客户端在进入战斗/锁定态时接管输入发包与渲染插值，就能在不破坏 Minecraft 原版 20 TPS 世界循环的前提下，跑出完全独立的格斗级高刷体验。
3. **最大战略红利**：
   - 零改动原版物理、世界规则与底层 Tick 语义，**高度兼容第三方 Mod 生态**（如地图编辑、RPG 装备、副本刷怪、地形/画质/音效 Mod）；
   - 战斗逻辑与 MC 版本深度解耦，未来跨 MC 大版本升级只需重写薄薄一层桥接适配层。

---

## 二、 双时钟解耦总体架构

![双时钟解耦总体架构](./image/04_64hz_dual_clock_architecture.png)

<details>
<summary>查看 PlantUML 源码（<code>./image/puml/04_64hz_dual_clock_architecture.puml</code>）</summary>

```plantuml
@startuml
!theme plain
skinparam defaultFontName "PingFang SC"
skinparam shadowing false
skinparam roundcorner 8
skinparam packageStyle rectangle
skinparam componentStyle rectangle
skinparam nodesep 45
skinparam ranksep 50
skinparam ArrowColor #475569
skinparam ArrowFontColor #1E293B
skinparam ArrowFontSize 11

title 战斗子系统独立 64Hz (可配置 60/64/128Hz) - 双时钟解耦总体架构

package "客户端双态 Mod (60~240FPS 渲染)" as Client #F0F9FF {
  [非战斗态控制\n维持原版 20Hz 移动与交互] as C_Vanilla
  [战斗态接管器 (方案 M1)\n屏蔽原版 20Hz 位置插值\n64Hz 直接采样输入并发送] as C_Combat
  [战斗表现层\n三向架势 HUD / 招架白闪\n顿帧 Hitstop / 骨骼动画进度] as C_VFX
}

package "服务端 Netty I/O 层 (毫秒级实时抵达)" as Netty #FEFCE8 {
  [原版协议路由\n走 ensureRunningOnSameThread\n入 MC 主线程队列] as N_Vanilla
  [自定义战斗旁路 Handler\n跳过主线程 50ms 等待\n直接入/出无锁队列] as N_Bypass
  [可选旁路 UDP/KCP (方案 N2)\n消除公网 TCP 队头阻塞] as N_UDP
}

package "MC 原版主线程 (维持 20 TPS / 50ms)" as MCMain #F0FDF4 {
  [世界与地图管理\n区块 / 方块 / 背包 / 第三方 Mod] as M_World
  [对局与成长结算\n最终扣血落地 / 击杀 / 奖励 / 数据落盘] as M_Commit
  [地形快照同步器 (方案 C2)\n每 1~2 tick 刷出周围 16x8x16 方块] as M_Snap
}

package "独立战斗子引擎线程 (64Hz / 15.625ms, 可配至 128Hz)" as CombatEng #FFF1F2 {
  [无锁输入队列 (MPSC)\n接收全服实时战斗指令] as E_InQ
  [毫秒级时间轴状态机\n帧表全用 ms 驱动，支持无缝改 Hz\n三向架势 / 变招 / 招架 / 破防 / 技能] as E_FSM
  [延迟补偿与输入缓冲\n时间戳校验 (<=100ms) + 150ms 缓冲] as E_Lag
  [战斗位移与撞墙判定\nRoot Motion / 闪避 / Wallsplat] as E_Move
  [状态广播器\n按房间/视野打包 16~32B 二进制快照] as E_Broad
}

package "线程安全碰撞数据层 (无锁只读)" as Coll #F8FAFC {
  [方案 C1 (固定竞技场推荐)\n开局烘焙只读体素网格\nBaked Static Voxel Grid] as Col_Baked
  [方案 C2 (大世界/可变地形)\n双缓冲局部碰撞快照] as Col_Snap
}

' 客户端到 Netty
C_Vanilla <--> N_Vanilla : 原版 MC 协议 (20Hz)
C_Combat -down-> N_Bypass : 64Hz 战斗输入包 (16B)
N_Bypass -up-> C_Combat : 64Hz 位置/状态快照 (24~32B)
N_Bypass -up-> C_VFX : 招架白闪/顿帧/特效事件
N_Bypass -[hidden]right-> N_UDP

' Netty 到双时钟
N_Vanilla <--> M_World : 20 TPS 排队执行
N_Bypass -down-> E_InQ : Netty 线程直接投递 (零等待)
E_Broad -up-> N_Bypass : channel.writeAndFlush()

' 战斗引擎内部
E_InQ -right-> E_Lag
E_Lag -right-> E_FSM
E_FSM -down-> E_Move
E_Move -left-> E_Broad

' 碰撞与桥接
E_Move -down-> Col_Baked : O(1) 无锁碰撞读
E_Move -down-> Col_Snap : O(1) 无锁快照读
M_Snap -down-> Col_Snap : 双缓冲原子切换

E_FSM .left.> M_Commit : 低频事件桥接\nserver.execute(扣血/死亡/奖励)
M_World .right.> Col_Baked : 开局一次性烘焙

@enduml
```

</details>

---

## 三、 服务端高频调度：三条可选路线

![服务端调度路线与线程安全碰撞对比](./image/06_64hz_thread_boundary_and_collision.png)

<details>
<summary>查看 PlantUML 源码（<code>./image/puml/06_64hz_thread_boundary_and_collision.puml</code>）</summary>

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

title 战斗子系统 64Hz - 服务端调度路线 (A vs B) 与线程安全碰撞方案对比

package "路线 A (推荐首选): 独立 64Hz/128Hz 战斗线程" as RouteA #FFF1F2 {
  [Dedicated Combat Thread\n完全独立于 MC 20 TPS 卡顿\n支持 64Hz / 128Hz 配置化切换] as A_Thread
  [MPSC 无锁输入队列\nNetty 线程写 -> 战斗线程读] as A_In
  [桥接事件队列\n战斗线程写 -> MC 主线程低频读] as A_Out

  package "地形碰撞只读解法 (严禁跨线程调 Level)" as A_Col #FEFCE8 {
    [方案 C1: 竞技场烘焙网格\n开局将固定地图压成扁平字节数组\n零锁、O(1)、支持 Wallsplat 撞墙] as C1
    [方案 C2: 滑动窗口双缓冲\n主线程每 1~2 tick 更新 16x8x16 快照\nAtomicReference 原子替换，支持动态地形] as C2
  }

  A_In -down-> A_Thread
  A_Thread -down-> C1 : 纯竞技场/MOBA 首选
  A_Thread -down-> C2 : 破坏方块/大世界场景
  A_Thread -right-> A_Out : 扣血/死亡/奖励回写
}

package "路线 B (开发最简单): 主线程间隙插帧调度" as RouteB #F0FDF4 {
  [64Hz 定时触发器\nScheduledExecutor 每 15.6ms 触发] as B_Timer
  [唤醒 MC 主线程空闲间隙\nserver.execute(subTickCombat)\n通过 LockSupport <1ms 唤醒] as B_Wake
  [MC 主线程直接执行\n可直接安全读取 ServerLevel 与实体\n零并发竞态，无须烘焙碰撞网格] as B_Run
  [核心局限\n若 MC 主线程因区块/实体卡顿 30ms\n战斗子帧会同步掉帧] as B_Limit #FFE4E6

  B_Timer -down-> B_Wake
  B_Wake -down-> B_Run
  B_Run -down-> B_Limit
}

RouteA -[hidden]right-> RouteB

@enduml
```

</details>

### 路线 A（推荐首选）：独立战斗循环线程 + Netty I/O 无锁旁路直通

**核心机制**：
1. **单开高优先级战斗引擎线程**（`CombatEngineLoop`）：按配置频率（`64Hz = 15_625_000ns` 或 `128Hz = 7_812_500ns`）独立空转步进，完全不受 MC 主线程 20 TPS 偶尔的区块加载、存盘或第三方 Mod 卡顿影响。
2. **Netty I/O 零等待直通**：自定义战斗包在 Netty `ChannelInboundHandler` 中解包后，**不走 `enqueueWork`**，直接写入 MPSC 无锁队列（如 JCTools `MpscUnboundedArrayQueue`）；战斗状态算完后，直接通过持有玩家 `Channel` 的 `writeAndFlush()` 实时推回客户端。
3. **低频事件桥接回 MC 主线程**：仅当产生需要落地到 MC 世界的结果（扣减最终血量、击杀、掉落奖励、更新原版同步坐标防反作弊踢人）时，通过 `server.execute(commitCombatEvent)` 投递一个轻量回调给 MC 主线程。

**优点**：战斗帧时稳如直线，20 人同时开打单帧仅需 `0.2~0.5ms`，哪怕切到 **128Hz** 也游刃有余；彻底与世界卡顿隔离。  
**代价**：必须严格遵守线程安全边界——战斗线程**绝对禁止**直接访问原版 `ServerLevel` 与 `Entity` 字段，地形碰撞必须走第四章的方案 C1 或 C2。

---

### 路线 B（开发最简 / 零多线程坑）：主线程间隙插帧调度

**核心机制**：
- Minecraft 服务端在两个 50ms World Tick 的空闲期，并不是死睡 `Thread.sleep`，而是在 `MinecraftServer.waitUntilNextTick()` 里使用 `LockSupport.parkNanos` 等待可运行任务。
- 只需开一个轻量 `ScheduledExecutor`，每 `15.625ms` 调用一次 `server.execute(combatSubTicker::advanceSubTick)`，就能在 **1ms 内唤醒 MC 主线程**执行一次战斗步进。

**优点**：所有战斗代码都跑在 MC 主线程里，**零并发问题**，可直接安全调用 `level.getBlockState()`、`entity.hurt()` 和任意第三方 Mod API，开发速度最快。  
**局限**：一旦 MC 主线程某个 World Tick 因为区块生成/自动存盘花了 30ms，战斗子帧会同步卡死掉帧；不适合做 128Hz，但在**固定小地图竞技场（无区块加载、世界 Tick 常年 < 3ms）**下体验非常接近路线 A。

---

### 路线 C（多服扩容进阶）：独立进程 / Native 侧车战斗引擎

**核心机制**：将战斗计算完全拆成一个独立的 Java / Rust / Go 微服务（Combat Sidecar），MC 服务端仅作为大厅、地图同步与账号网关，客户端在进入对局时通过 UDP/KCP 直连战斗侧车服务。  
**定位**：20 人朋友服完全杀鸡用牛刀，但若未来演进为数百人以上商业竞技服，路线 A 中抽离出来的纯计算战斗核心可以平滑迁移到路线 C。

---

### 三条调度路线综合对比

| 评估维度 | 路线 A：独立战斗线程 + Netty 旁路（推荐首选） | 路线 B：主线程间隙插帧调度 | 路线 C：独立进程侧车服务 |
| :--- | :--- | :--- | :--- |
| **抗 MC 世界卡顿能力** | **极强（完全隔离）** | 弱（与主线程强耦合） | **极强** |
| **支持 128Hz 能力** | **轻松胜任** | 不建议（极易被主线程毛刺击穿） | **轻松胜任** |
| **并发复杂度** | 中（需管好队列与只读碰撞快照） | **极低（全单线程）** | 高（跨进程协议与部署运维） |
| **对第三方 Mod 兼容** | **优秀** | **优秀** | 良（需跨进程事件同步） |
| **推荐适用阶段** | 正式上线的 PvP / MOBA / PvE 高刷服 | 快速原型验证 / 极简固定小竞技场 | 百人+ 多节点商业大服 |

---

## 四、 线程安全与地形碰撞解法：两条可选方案

采用 **路线 A（独立战斗线程）** 时，撞墙硬直（Wallsplat）、地形杀悬崖判定、闪避防穿墙、MOBA 弹道撞墙都必须查方块碰撞，但严禁跨线程读 MC `ServerLevel`。给出两条成熟解法：

### 方案 C1（纯竞技场/MOBA 固定地图推荐）：只读烘焙体素网格（Baked Static Voxel Grid）
- **原理**：对局开局前（或地图加载时），由 MC 主线程一次性扫描竞技场边界 `[minX..maxX, minY..maxY, minZ..maxZ]`，将每个方块的碰撞类型压缩进一个扁平只读 `byte[]` 数组（例如 `0=空气/装饰物无碰撞, 1=半砖/低台阶, 2=实心墙体可触发 Wallsplat, 3=致命地形/深渊`）。
- **开销**：一张 `256 × 64 × 256` 的 MOBA 地图烘焙后仅占 **4 MB 内存**，64Hz/128Hz 线程查询单点碰撞是纯数组 `O(1)` 纳秒级无锁读取，绝对线程安全。
- **动态机关扩展**：若竞技场有可开关的铁门或临时冰墙，仅需在只读静态网格之上叠加一层极小的不可变增量覆盖表（`AtomicReference<DynamicBarrierMap>`）。

### 方案 C2（可变地形/大世界兼容）：双缓冲滑动窗口碰撞快照
- **原理**：若玩法允许玩家破坏/放置方块或在大世界任意位置开战，由 MC 主线程每 `1~2 个原版 Tick（50~100ms）` 提取每位战斗中玩家周围 `16 × 8 × 16` 区域的简易碰撞体素快照，打包为不可变对象 `LocalCollisionSnapshot`，通过 `AtomicReference.set()` 原子替换给战斗线程。
- **权衡**：多出极少量主线程拷贝耗时（20 人约 `< 0.5ms/tick`），地形变更最多滞后 `50ms` 生效，对战斗体感几乎无影响。

---

## 五、 64Hz 招架交互时序、毫秒帧表与 64Hz vs 128Hz 评估

### 1. 端到端重击起手与招架（Parry）交互时序

![64Hz 重击起手与招架时序图](./image/05_64hz_parry_packet_sequence.png)

<details>
<summary>查看 PlantUML 源码（<code>./image/puml/05_64hz_parry_packet_sequence.puml</code>）</summary>

```plantuml
@startuml
!theme plain
skinparam defaultFontName "PingFang SC"
skinparam shadowing false
skinparam roundcorner 8
skinparam SequenceMessageAlign center
skinparam ParticipantBackgroundColor #F8FAFC
skinparam ParticipantBorderColor #475569
skinparam ArrowColor #475569
skinparam NoteBackgroundColor #FEFCE8
skinparam NoteBorderColor #CA8A04

title 独立 64Hz 战斗子系统 - 重击起手与招架 (Parry) 毫秒级交互时序图

participant "攻击方客户端\n(60~240FPS)" as Atk #F0F9FF
participant "服务端 Netty I/O\n(零主线程排队)" as Netty #FEFCE8
participant "64Hz 战斗子引擎\n(15.625ms/步)" as Engine #FFF1F2
participant "防守方客户端\n(60~240FPS)" as Def #F0F9FF
participant "MC 主线程\n(20 TPS / 50ms)" as MC #F0FDF4

== T = 0ms：攻击方发起上段重击 (800ms 前摇，招架窗 500~700ms) ==
Atk -> Netty : CombatInputPacket\n(seq=101, action=TOP_HEAVY, clientMs)
note right of Atk: 本地立即播放起手动画\n(客户端预测，零卡手)
Netty -> Engine : 无锁写入 MPSC 输入队列\n(跳过 enqueueWork 50ms 等待)

Engine -> Engine : 第 N 步 (T=15.6ms) 消费输入\n建立 MoveInstance(startTimeMs=T0)\n扣除起手精力
Engine -> Netty : CombatSnapshotPacket\n(state=TOP_HEAVY, elapsedMs=15, parryWin=[500,700])
Netty -> Atk : writeAndFlush() 校准帧进度
Netty -> Def : writeAndFlush() 显示红光攻击指示器

== T = 500ms：进入招架窗口，防守方反应操作 ==
Def -> Def : 根据时间轴在 T=500ms 触发\n三角 HUD 白闪 + 提示音效
Def -> Netty : CombatInputPacket\n(seq=205, action=PARRY_TOP, relOffsetMs=585)
note left of Def: 若防守方在轻微硬直尾声提前按出\n由 150ms 输入缓冲槽自动兜底触发
Netty -> Engine : 无锁直达战斗线程

== T = 610ms：服务端 64Hz 线程毫秒级裁决与延迟补偿 ==
Engine -> Engine : 计算时间差 delta = now - startTimeMs\n校验防守方客户端偏移 (<=100ms 合法容忍)\n确认落入 [500ms, 700ms] 且架势同向(TOP)
Engine -> Engine : 判定招架成功 (PARRY_SUCCESS)!\n攻击方切入 PARRIED_STUN (600ms)\n防守方进入可反击窗口 + 双方冻结 70ms

par 实时高刷回推 (毫秒级)
  Engine -> Netty : CombatEventPacket(PARRY_CLASH, hitstopMs=70)
  Netty -> Atk : 本地顿帧 70ms + 弹刀音效 + 镜头震动
  Netty -> Def : 本地顿帧 70ms + 金属火花 + 反击提示
else 异步桥接 MC 主线程
  Engine ->> MC : server.execute(syncStaminaAndNotifyPlugins)
  MC -> MC : 下一个 20Hz Tick 落地日志/成就/护盾同步
end

@enduml
```

</details>

### 2. 纯毫秒（ms）数据驱动：一键切换 60Hz / 64Hz / 128Hz

本方案的一个核心工程规范是：**所有招式窗口、冷却、硬直、位移曲线严禁写死 Tick 整数，全部以毫秒（`ms`）定义**，战斗引擎推进时依据精确经过的 `deltaMs` 计算时间轴进度：

```json
{
  "moveId": "warden_top_heavy_unblockable",
  "guardDirection": "TOP",
  "startupMs": 800,
  "feintWindowMs": [350, 450],
  "parryWindowMs": [500, 700],
  "hitTimeMs": 800,
  "recoveryMs": 650,
  "staminaCost": 12,
  "damage": 30,
  "hitstopMs": 70,
  "tags": ["UNBLOCKABLE"],
  "rootMotionCurve": [
    { "timeMs": 0, "forwardOffset": 0.0 },
    { "timeMs": 500, "forwardOffset": 0.85 },
    { "timeMs": 800, "forwardOffset": 1.25 }
  ]
}
```

**带来的直接好处**：配置文件里只改一行 `combatTickRateHz: 64` → `128`（或 `60`），即可在不改动一行招式配置和逻辑代码的前提下，直接与朋友对比不同刷新率的真实手感。

### 3. 客观看待 64Hz 与 128Hz 的真实收益

| 对比项 | 64Hz（`15.625ms/步`，推荐日常默认） | 128Hz（`7.8125ms/步`，按需开启体验） |
| :--- | :--- | :--- |
| **招架窗时间量化误差** | 最大 ±7.8ms（对 200ms 招架窗足够精准） | 最大 ±3.9ms（肉眼与手感几乎难以区分） |
| **对 TCP 丢包的敏感度** | 常规；偶发丢包影响 50~100ms（大于步长） | 极敏感；若不配 UDP/KCP，TCP 重传会掩盖 128Hz 红利 |
| **GC 容错空间** | 充足（15.6ms 预算） | 严苛（7.8ms 预算，强制要求 Java 21 分代 ZGC） |
| **20 人同屏混战上行带宽** | 约 `5.5 Mbps` | 约 `10.6 Mbps`（叠加 MC 本体峰值需 25~30Mbps+） |
| **工程建议** | **主力推荐配置**，稳定性、带宽与手感平衡点最佳 | 引擎原生支持配置切换，作为极客调优/局域网验证档位 |

---

## 六、 客户端双态表现接管：两条可选方案

由于 MC 客户端自身仍存在原版 20Hz 实体同步（`ClientboundMoveEntityPacket` 等），如果处理不当，原版 20Hz 位置包会与 64Hz 战斗快照“互相抢方向盘”，导致人物疯狂抽搐瞬移。提供两条客户端集成方案：

### 方案 M1（推荐正式方案）：双态切换接管（战斗态 64Hz 全权驱动 / 脱战回归 20Hz）
- **进入战斗/锁定态时**：
  1. 客户端 Mixin 拦截并丢弃针对**战斗中实体**的原版 20Hz 移动/朝向同步包，以及本地 20Hz 发往服务端的原版移动包；
  2. 客户端按 64Hz 采样鼠标三向架势增量、键盘移动与技能按键，通过旁路二进制包发往服务端；
  3. 渲染帧（60~240FPS）直接基于最近两帧 64Hz 战斗快照做超短窗口插值（`15.6ms` 线性/样条插值），驱动实体坐标、锁定朝向、多关节骨骼动作进度与三向白闪 HUD。
- **退出战斗态时**：服务端下发一次权威对齐坐标，交还控制权给原版 20Hz `LocalPlayer` 控制器，无缝回归正常地图跑动/交互。

### 方案 M2（极速原型方案）：位移维持原版，仅架势/招架/技能走 64Hz
- **原理**：不拦截原版实体移动，只把三向架势、出招时间轴、招架白闪、破防和顿帧放进 64Hz 通道。
- **适用场景**：适合项目第 1~2 周快速验证“在 MC 里打荣耀战魂好不好玩”；一旦确认好玩并准备做精致滑步与闪避，再升级到方案 M1。

---

## 七、 网络传输与紧凑二进制协议：两条可选方案

### 1. 传输通道可选方案
- **方案 N1（推荐默认）：复用 MC 原生 Netty 通道 + 自定义 Pipeline Bypass Handler**
  - 在玩家登录完成握手后，向其 Netty `ChannelPipeline` 中注册一个高优先级 `CombatBypassDecoder`，识别自定义魔数/包 ID 后直接分流至战斗无锁队列，**零额外端口配置、零防火墙/内网穿透改造**。
- **方案 N2（公网 128Hz / 高对抗增强）：独立旁路 UDP / KCP 通道**
  - 登录握手时服务端下发一次性会话 Token 与 UDP 端口，客户端用轻量 UDP（或 KCP 无阻塞模式）收发 64Hz/128Hz 战斗包；若检测到玩家网络环境屏蔽 UDP，自动无感降级回方案 N1 的 TCP 通道。

### 2. 紧凑二进制包字段布局示例（严禁 NBT / JSON）

**上行 `CombatInputFramePacket`（总计 16 字节）**：

| 偏移 | 长度 | 字段名 | 说明 |
| :--- | :--- | :--- | :--- |
| 0 | 4B | `inputSeq` | 递增输入序号（防乱序/去重） |
| 4 | 4B | `clientElapsedMs` | 客户端相对时间戳（用于 ≤100ms 延迟补偿校验） |
| 8 | 2B | `moveVectorPacked` | 量化后的前/后/左/右移动向量（各 1 字节） |
| 10 | 2B | `guardAndActionFlags` | 低 2 位三向架势 + 轻击/重击/变招/破防/闪避/技能 QER 位掩码 |
| 12 | 4B | `lockedTargetEntityId` | 当前锁定目标实体 ID（`-1` 为非锁定） |

**下行 `CombatUnitSnapshotPacket`（每单位 24 字节，按房间/视野批量合并单包发送）**：

| 偏移 | 长度 | 字段名 | 说明 |
| :--- | :--- | :--- | :--- |
| 0 | 4B | `unitId` | 战斗单位 ID |
| 4 | 6B | `quantizedPosXYZ` | 相对竞技场原点的 16 位定点压缩坐标（精度 1/256 格） |
| 10 | 2B | `quantizedYaw` | 压缩朝向角 |
| 12 | 2B | `activeMoveId` | 当前执行招式/技能 ID |
| 14 | 2B | `moveElapsedMs` | 当前招式已执行毫秒数（客户端据此精准渲染白闪与骨骼帧） |
| 16 | 2B | `stateAndGuardBits` | 状态机枚举 + 三向架势 + 霸体/橙光/蓝光/OOS 标签位 |
| 18 | 4B | `hpAndStaminaPacked` | 压缩血量（2B）+ 精力/复仇值（2B） |
| 22 | 2B | `hitstopOrEventCode` | 顿帧时长或瞬态打击特效事件码 |

---

## 八、 ≤20 人朋友服硬件配置、64Hz/128Hz 带宽测算与 JVM 调优

### 1. 服务端上行带宽测算（含 60B TCP/IP 协议开销）

| 战斗场景（≤20 人满载） | 64Hz 战斗上行 | 128Hz 战斗上行 | 叠加 MC 本体后建议峰值带宽 |
| :--- | :--- | :--- | :--- |
| **分组 1v1 / 4v4 隔离对战** | 1.2 ~ 2.5 Mbps | 2.4 ~ 5.0 Mbps | **15 ~ 20 Mbps**（64Hz）/ **20 ~ 30 Mbps**（128Hz） |
| **20 人全员同屏大乱斗广播** | ~5.3 Mbps | ~10.6 Mbps | **20 Mbps+**（64Hz）/ **30 Mbps+ 或按量 100M 峰值**（128Hz） |

> 注：国内轻量应用服务器常见的 **3M / 5M 固定带宽**在 20 人同屏高刷混战下必然拉满丢包。若使用云服务器，优先选择 **按流量计费 + 50~100 Mbps 峰值带宽**（20 人激战一小时流量通常仅 1.5 ~ 3.5 GB，成本极低）。

### 2. 推荐硬件配置矩阵

| 目标运行配置（≤20 人） | CPU 要求 | 内存（含 ZGC 余量） | 推荐调度路线 |
| :--- | :--- | :--- | :--- |
| **纯竞技场/MOBA + 64Hz** | **4 核独享高主频**（3.5GHz+） | **8 GB**（JVM 分 5~6 GB） | 路线 A 或 路线 B |
| **纯竞技场/MOBA + 128Hz** | **4~6 核独享高主频**（3.8GHz+，严禁超售核） | **8~12 GB**（JVM 分 6~8 GB） | **仅推荐路线 A**（+ 建议配 N2 UDP/KCP） |
| **开放大世界/多 Mod 混搭 + 64Hz** | **6~8 核高主频**（世界与战斗分核运行） | **16 GB**（JVM 分 10~12 GB） | **必须选路线 A**（配方案 C2 碰撞快照） |

### 3. Java 21+ 分代 ZGC 启动参数（128Hz 刚需）

```bash
java -Xms6G -Xmx6G \
  -XX:+UseZGC -XX:+ZGenerational \
  -XX:+AlwaysPreTouch \
  -XX:+DisableExplicitGC \
  -jar server.jar nogui
```

- 战斗线程热循环内采用对象池复用快照与队列节点，确保 **Zero-Allocation（近零临时对象分配）**，配合分代 ZGC 将停顿压至 `< 1ms`，稳守 `15.6ms`（64Hz）乃至 `7.8ms`（128Hz）单帧预算。

---

## 九、 双时钟解耦高频避坑清单

1. **双端坐标同步打架（最常见恶性 Bug）**：战斗态下如果没有同时屏蔽原版 20Hz 的位置发包与收包插值，玩家在客户端会以 20Hz 和 64Hz 两种频率来回拉扯鬼畜。必须在方案 M1 中严格维护 `inHighFreqCombatMode` 互斥开关。
2. **战斗线程误触 MC 非线程安全对象**：千万不能在 64Hz 战斗线程里随手写 `player.getHealth()`、`level.getBlockState()` 或 `world.addParticle()`，轻则数值偶发错乱，重则触发 `ConcurrentModificationException` 直接崩服；所有 MC 对象交互必须通过队列桥接。
3. **忘记定期给 MC 主线程同步玩家粗略坐标**：即使战斗位移全由 64Hz 引擎管，每 200~500ms 仍需通过主线程更新一次原版实体的坐标与区块视野，否则可能触发原版区块卸载或超出原版实体追踪范围导致人物消失。
4. **Netty I/O 线程里做重逻辑**：旁路 Handler 在 Netty 线程里只能做极轻量的反序列化并 `offer` 到无锁队列，绝不能在 Netty 线程里跑碰撞或状态机，避免拖慢全服网络吞吐。
5. **脱离战斗瞬间的坐标跳变**：脱战交还控制权给原版 20Hz 控制器时，客户端与服务端需同步对齐最后一次速度与落地点坐标，防止玩家脱战瞬间被拉回 2 格。

---

## 十、 终极选型对照：全引擎 60Hz vs 战斗子系统 64Hz

两份方案并无绝对高下，核心取决于你的**服务器形态边界与长期规划**：

| 决策维度 | 全引擎底层 60Hz（[`文档 01`](./01_full_engine_60hz_architecture.md)） | 世界 20 TPS + 独立 64Hz/128Hz 战斗子系统（本文） |
| :--- | :--- | :--- |
| **定位匹配度** | **纯游戏服绝配**（固定地图、关生存、把 MC 当 3D 壳子） | **混合服 & 快速落地首选**（可纯竞技场，也可兼容生存/RPG/其他 Mod） |
| **平时跑图与非战斗移动** | **原生 60Hz 全链路丝滑** | 维持原版 20Hz，进入战斗态后无缝切换 64Hz/128Hz |
| **第三方玩法 Mod 兼容** | 基本归零（仅兼容光影/画质类客户端 Mod） | **高度兼容**（不改底层 20 TPS 与原版物理） |
| **是否支持拉到 128Hz** | 否（全引擎跑 128Hz 不现实） | **支持**（改一行 Hz 配置即可切换 60 / 64 / 128Hz） |
| **并发复杂度** | **低**（单一 60Hz 主线程，无需跨线程碰撞快照） | 中（路线 A 需管无锁队列与烘焙碰撞；路线 B 无并发但怕世界卡顿） |
| **MC 跨版本升级成本** | 高（深度 Mixin 侵入引擎时钟与底层） | **低**（核心引擎纯 Java 独立，只需重写薄桥接层） |
| **一句话决策口诀** | **彻底告别原版、当独立游戏做（尤其选 Minestom 多房间或 NeoForge 分层 60Hz）→ 选它** | **想稳妥兼容生态、快速隔离迭代、或想随时体验 64Hz/128Hz 切换 → 选它** |

---

## 十一、 M1 ~ M4 渐进式落地里程碑

- **M1（双时钟与旁路验证，1~2 周）**：跑通 Netty 旁路 Handler + 路线 A 独立 64Hz 线程（或先用路线 B 验证）+ 16B/24B 二进制协议；接入方案 C1 竞技场烘焙网格，实测 20 人模拟包下战斗线程耗时 `< 0.5ms`。
- **M2（战魂博弈与双态接管，2~3 周）**：落地毫秒级 MoveSet 状态机（三向架势、轻重击、变招、招架、破防/反破防、撞墙 Wallsplat、输入缓冲与 ≤100ms 延迟补偿），完成方案 M1 客户端双态无缝切换与三角白闪 HUD + 顿帧 Hitstop。
- **M3（MOBA / PvE 玩法装配，3 周）**：抽象统一 `CombatUnit`，接入英雄技能（Q/E/R）、MOBA 兵线/占点或 PvE Boss 行为树，并将伤害、死亡、奖励与战绩事件通过低频队列可靠桥接回 MC 主线程。
- **M4（高刷压测与进阶增强，2 周）**：接入高质量 Blockbench 多关节动画融合；压测 64Hz 与 128Hz 下的 ZGC 停顿与公网延迟体感，按需启用方案 N2 旁路 UDP/KCP 通道。
