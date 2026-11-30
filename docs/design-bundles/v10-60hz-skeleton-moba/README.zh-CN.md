# MobArena 0.10.0 底层重构最终方案：全引擎分层 60Hz × 多关节骨骼动画 × 33 英雄技能重塑

> **文档状态**：已由用户拍板定案（2026-11-30），作为 **`0.10.0-alpha.1`** 起的核心架构基准。  
> **适用范围**：当前 MobArena（33 英雄 / 195 技能 / 92 状态，Fabric 1.21.11，纯游戏服形态），同时作为未来扩展**荣耀战魂复刻、OW 复刻、FPS 复刻、黎明杀机复刻**等多玩法模式的通用 60Hz 引擎与骨骼动画底座。

---

## 一、已拍板的核心架构决策

| 决策项 | 最终方案 | 选型理由 |
| --- | --- | --- |
| **1. 高频时钟路线** | **全引擎分层 60Hz（`16.666ms / tick`）+ 毫秒（`ms`）驱动** | 定位纯游戏服（不跑原版生存/红石/自然刷怪），`60 = 20 × 3` 与原版世界降频壳（`tick % 3 == 0`）及 60/120/144/240Hz 显示器严格对齐；单线程直接复用现有 33 英雄、`ServerLevel`、冰墙与召唤物；同时完美覆盖未来荣耀战魂（60fps 帧表）、OW/FPS（高速走位与 60Hz 弹道/射线）、DBD（精准板窗碰撞） |
| **2. 骨骼与动画底层** | **纯自研统一轻量骨骼动画系统（兼容 Blockbench JSON 导入，零外部动画库强依赖）** | GeckoLib 面向独立实体且 1.21.11 滞后；PAL 仅覆盖 13 位人形玩家、无法覆盖其余 20 位非人形/骑乘/飞行/软体英雄。纯自研可让 33 位英雄与未来多模式共用同一套 `ms` 时间轴、`BoneMask`、`AnimationNotify` 与 `Socket` 导出，零版本升级风险 |
| **3. 多玩法复用边界** | **引擎底座与玩法规则解耦** | 将 60Hz 分层主循环、毫秒时间轴、多关节 `RigSkeleton`、`LayeredAnimator`、`Socket` 与可插拔镜头/移动控制器抽成独立通用层；MOBA 俯视、第一人称 FPS、越肩/锁定架势互不污染 |
| **4. 版本与 P0 标杆** | 升级里程碑至 **`0.10.0-alpha.1`**；P0 先用 **凋零骷髅 + 流浪者 + 蜘蛛** 跑通垂直切片 | 三位标杆分别代表「人形近战重剑 + 动态刀光」「人形远程 L3 移动施法 + 独立弹道」「非人形多足 + 腹部挂点」，验完手感后再按 5 大骨架家族批量迁移其余 30 位英雄 |

---

## 二、参考资料归档与内容说明

本方案综合吸收了以下三份原始参考压缩包（均保留原始 ZIP 及离线可读的展开文档/配图）：

| 编号 | 压缩包与展开路径 | 核心内容描述 | 在本重构中的落地映射 |
| :---: | --- | --- | --- |
| **1** | [MOBA_skill_design_with_screenshots.zip](references/MOBA_skill_design_with_screenshots.zip) · [展开阅读](references/moba_skill_design/README.md) | 剖析传统 MOBA（LOL / Dota2）技能的完整生命周期（前摇、释放点、后摇、飞行、命中、消散）、**施法者时间线与技能实体时间线并行分离**、动画后摇与逻辑后摇拆分、碰撞判定形状、五阶段特效插入方式（动画事件 vs 逻辑事件）、骨骼挂点 Socket、视觉强度曲线（*Clarity in League*）及拉克丝 Q/R、小法 W 实机截图对照（含 17 张 PNG/SVG 示意图 + 7 张 LOL 实机截图） | 直接指导 `0.10.0` 的双时间线 `SkillRuntime`、双后摇取消机制、`AnimationNotify` + 逻辑事件双驱动与五阶段视觉强度规范 |
| **2** | [MC_MOBA_skeleton_animation_design.zip](references/MC_MOBA_skeleton_animation_design.zip) · [展开阅读](references/mc_moba_animation/README.md) | 阐述在保留 MC 方块像素风格前提下改造多关节骨骼（17–24 根层级骨骼 `Root → Pelvis → Spine → Chest → Arms / Legs`）、非线性缓动与骨盆→腰→胸→臂的延迟发力传递、**L1–L5 分层动画系统**（`BoneMask` + `Animation Blending` + `Additive`）、6 类基础动作模板、9 类虚拟特效挂点与 `WeaponBase / WeaponTip` 动态刀光网格（含 12 张 PNG/SVG 架构与姿态图） | 直接指导 `RigSkeleton` 树形拓扑、5 大家族 33 英雄骨架升级、L1–L5 `LayeredAnimator`、8 类标准动作模板与动态刀光网格 |
| **3** | [mc_for_honor_combat_design.zip](../../context/tps-dual-scheme/mc_for_honor_combat_design.zip) · [方案 01：全引擎 60Hz](../../context/tps-dual-scheme/mc_for_honor_combat_design/01_full_engine_60hz_architecture.md) · [方案 02：独立 64Hz 对比](../../context/tps-dual-scheme/mc_for_honor_combat_design/02_combat_subsystem_64hz_architecture.md) | 对比「全引擎分层 60Hz（`16.67ms`，非核心世界 `tick % 3 == 0` 降频回 20Hz）」与「世界 20TPS + 独立 64/128Hz 战斗子系统」两套高频架构，涵盖 60Hz 单帧流水线、3x 物理量纲重映射 / 接管式运动控制器、毫秒帧表 JSON、输入缓冲、延迟补偿与 ZGC 调优（含 6 张 PNG/PUML 架构与时序图） | 本项目选定**方案 01 路线 A（Fabric 1.21.11 双端同源分层 60Hz）**，并采纳方案 02 中的**全毫秒（`ms`）数据驱动规范** |

---

## 三、总体目标架构（60Hz 引擎 × 多关节动画 × 技能双时间线）

```mermaid
flowchart TD
    Input["客户端 60Hz 输入采样 + 100~150ms 输入缓冲"] --> Net["Netty TCP_NODELAY 紧致二进制协议"]
    Net --> Loop60["服务端 60Hz 主循环 (16.666ms / 步)"]

    subgraph Server["服务端 60Hz 权威层"]
        Loop60 --> World20["20Hz 世界降频壳 (tickIndex % 3 == 0)\n关闭生存/刷怪/红石，仅留地图与基础维护"]
        Loop60 --> Move60["60Hz 权威运动学与碰撞\nMOBA 走位 / 冲锋 / 击退撞墙 / 1.0格自动上台阶"]
        Loop60 --> SkillRT["毫秒驱动 SkillRuntime (ms)"]
        SkillRT --> CasterTL["施法者时间线: Windup -> ReleasePoint -> LogicRecovery"]
        SkillRT --> EntityTL["技能实体时间线: 飞行扫掠 / 延迟 AOE / 持续引导"]
        EntityTL --> Judge["确定性命中判定 -> 伤害 / 护盾 / 控制 / 击退 / 状态"]
    end

    subgraph Client["客户端 60Hz 逻辑 + Render FPS 表现层"]
        Net --> AnimCtrl["L1~L5 分层动画控制器 (BoneMask + Blend + Additive)"]
        AnimCtrl --> Rig["5 大家族多关节骨架 (层级 TRS + 非线性缓动)"]
        Rig --> Render["方块多关节渲染适配器 (皮肤第二层 / 武器 / 骑乘)"]
        Rig --> Sockets["世界空间 Socket 矩阵导出 (Hand / WeaponBase / WeaponTip / Ground...)"]
        Sockets --> CastVfx["施法绑定特效 + 动态武器刀光网格 (Weapon Trail)"]
        EntityTL --> WorldVfx["独立世界特效 (弹道 / 地面 Shader / 命中爆发 / 残留消散)"]
        Judge -->|"命中回执"| Feel["打击感反馈 (Hitstop 顿帧 / 方向微震屏 / 受击 Additive 抖动 / 三层音效)"]
    end
```

> **架构红线**：
> 1. **渲染根骨骼 `Root` ≠ 实体权威位置**：`Root` 仅负责视觉下沉、蓄力压低、跳跃拉伸；真实位移与碰撞体永远由服务端 60Hz 运动学裁定。
> 2. **客户端 `Socket` ≠ 伤害判定源**：`WeaponTip / RightHandSocket` 决定刀光与粒子视觉出生点；真实命中永远由服务端确定性几何裁定。
> 3. **全毫秒（`ms`）配置规范**：所有技能前摇、逻辑后摇、动画后摇、蓄力、引导、冷却与 Buff 时长统一以 `ms` 表达（兼容旧 20Hz Tick 配置按 `ticks * 50ms` 自动换算），不再写死 20 TPS 魔数。

---

## 四、四大核心重构模块

### 模块 1：全引擎分层 60Hz 时钟与运动学底座（通用引擎层）
- **双端 60Hz 步进**：
  - 服务端通过 Mixin 将 `MinecraftServer` 主循环步长改为 `16_666_667ns`（高精度 `System.nanoTime()` 误差补偿）；
  - 客户端同步将 `DeltaTracker.Timer` 的 `msPerTick` 调整为 `1000.0f / 60.0f`，保证 60~240FPS 渲染插值平滑无抖动；
  - 关闭 `doMobSpawning / randomTickSpeed / naturalRegeneration / doDaylightCycle` 等原版生存规则，保留必要的世界维护包裹在 `if (tickIndex % 3 == 0)` 中维持 20Hz。
- **60Hz 运动学与物理量纲**：
  - 战斗角色优先采用**接管式 60Hz 运动控制器**（支持 MOBA 自由移动 / 荣耀战魂锁定平移 / 招式 Root Motion 位移，统一 `1.0` 格自动上台阶，消除原版冰面打滑与误判拉回）；
  - 原版残留离散物理（重力、空气阻尼、地面摩擦、抛射物与击退）按 3x 量纲重映射（$v_{60} = v_{20}/3$，$g_{60} = g_{20}/9$，$d_{60} = 0.98^{1/3}$，$f_{60} = 0.546^{1/3}$）。

### 模块 2：33 英雄多关节骨骼与 5 大骨架家族
保留 MC 方块造型与像素质感（**方块多关节模型**，在肘/膝关节采用内嵌轴心与分段 UV 防穿插撕裂），将原 6 骨骼扁平 `BonePose` 升级为树形层级 `RigSkeleton` + 世界空间 `Socket` 导出：

| 骨架家族 | 英雄数 | 覆盖英雄 | 核心骨骼结构与专属 Socket |
| --- | :---: | --- | --- |
| **A. 多关节人形/类人形** | **13** | 僵尸、溺尸、骷髅、流浪者、凋零骷髅、猪灵、猪灵蛮兵、僵尸猪灵、掠夺者、末影人、铁傀儡、变异巨尸、坚守者 | 标准 17 骨人形树（`Root → Pelvis → Spine → Chest → Head / UpperArm→Forearm→Hand` + `Thigh→Shin→Foot`）+ 9 个通用 Socket；坚守者扩展肋骨与触角骨 |
| **B. 双体骑乘联合骨架** | **2** | 骷髅马骑兵、蜘蛛骑士 | 坐骑骨架通过 `SaddleSocket` 驱动骑手多关节上半身，骑手下肢锁定脚蹬/抓附，彻底解决骑乘动作割裂 |
| **C. 四足/多足陆行兽** | **6** | 劫掠兽、熊猫、杀人兔、蜘蛛、洞穴蜘蛛、蠹虫 | 分节脊柱 + 双节腿部 `Femur → Tibia`；蜘蛛/洞蛛扩展 `Abdomen → SpinneretSocket`；劫掠兽扩展 `Horn / JawSocket`；蠹虫 7 节链式波浪脊柱 |
| **D. 翼展/飞行/悬浮体** | **6** | 末影龙、幻翼、蜜蜂、烈焰人、恶魂、凋零 | 三节翼骨 `WingRoot → WingMid → WingTip`（`WingTipSocket` 驱动翼尖拖尾）、蜜蜂 `StingSocket`、凋零三头独立颈骨、恶魂摆动触须 |
| **E. 软体/爆破/水生特化** | **6** | 史莱姆、岩浆怪、苦力怕、闪电苦力怕、守卫者、远古守卫者 | 史莱姆/岩浆怪弹性形变骨（Squash & Stretch）；苦力怕四足屈膝 + 躯干膨胀骨；守卫者多节摆尾 + `EyeBeamSocket` + 尖刺伸缩骨 |

### 模块 3：L1–L5 分层动画控制器与 8 类动作模板库
- **五层优先级**：`L5 强制受控(眩晕/击飞/死亡)` > `L4 全身技能(重劈/冲锋/跳砸/旋转)` > `L3 上半身技能(普攻/移动施法/抛投，下半身保持 L1 奔跑)` > `L2 瞄准与叠加层(Additive 头部瞄准/呼吸/受击抖动)` > `L1 基础移动(待机/奔跑/腾空/落地)`。
- **核心向末端延迟发力**：非线性缓动曲线（慢蓄→快挥→过冲→回稳），并按 `Pelvis(+0ms) → Spine(+20ms) → Chest(+40ms) → Forearm(+60ms)` 错峰启动，彻底消除僵硬感。
- **8 类可复用模板**：横向挥砍、纵向重劈/砸地、直线突刺/武器冲锋、单手施法/抛投、双手蓄力/激光、跳跃/落地重击、四足顶撞/撕咬、软体形变/翼振蓄能。195 个技能通过 JSON 参数化复用模板并按需覆写关键帧。

### 模块 4：双时间线技能框架、动态刀光与打击感体系
- **双时间线与双后摇**：
  - 施法者时间线严格区分 `castTimeMs`（前摇）、`releasePoint`（释放点）、`logicRecoveryMs`（逻辑后摇，极短，结束后允许走位/普攻/连招）与 `animRecoveryMs`（动画后摇，取消时通过 `LayeredAnimator` 120ms 平滑混合回移动态）；
  - 技能实体时间线（弹道飞行、延迟 AOE、持续引导、光环）完全独立于施法者存活。
- **动态刀光与五阶段视觉强度**：
  - `WeaponBase + WeaponTip` 历史帧采样生成贴合武器真实轨迹的动态 Ribbon 刀光；
  - 遵循前摇渐强 → 释放突变 → 飞行稳定 → 命中峰值（微顿帧 20~60ms + 方向震屏 + 受击 Additive 抖动 + 三层音效）→ 快速消散的视觉曲线。

---

## 五、分阶段实施路线图（`0.10.0-alpha.1` 起）

| 阶段 | 核心交付 | 验收标准 |
| --- | --- | --- |
| **P0：60Hz 底座 + 骨骼动画底座 + 3 标杆切片** | 1. 双端分层 60Hz 主循环 + 3x 物理量纲/运动控制器 + `ms` 时间轴转换层<br>2. `RigSkeleton / RigSocket / AnimationClip / LayeredAnimator(L1~L5)` + 动态武器刀光<br>3. 双后摇取消 + 3 位标杆英雄（**凋零骷髅、流浪者、蜘蛛**）全链路实装 | 60Hz 实机帧时稳定 `< 5ms`；凋零骷髅扭腰屈肘重劈+动态刀光+丝滑后摇取消；流浪者移动施法不滑步+60Hz 弹道；蜘蛛多足与腹部挂点吐丝/双网实机验证通过 |
| **P1：5 大家族 33 英雄批量迁移（4 批次）** | - **P1-1**：A 家族剩余 10 位人形英雄<br>- **P1-2**：B 家族 2 位骑乘 + C 家族 6 位陆行兽<br>- **P1-3**：D 家族 6 位飞行悬浮 + E 家族 6 位软体/爆破/水生<br>- **P1-4**：全 195 招 VFX 挂点统一接入 `RigSocket`，清理旧硬编码分支 | 33 英雄 195 技能全部走毫秒时间轴 + 多关节骨架 + 分层动画，目录校验与分批实机 GPU 截图全部通过 |
| **P2：手感与表现进阶 + 多模式接口沉淀** | 1. L2 程序化光标瞄准 + 受击方向抖动<br>2. 全英雄顿帧/震屏/残影/三层音效分级统一<br>3. 轻量脚部贴地 IK + 抽离可插拔模式接口（为荣耀战魂/OW/FPS/DBD 铺路） | 实机高压对战手感验收通过，发布 `0.10.0` 完整版 JAR/MRPACK |
