# Minecraft 高频战斗双方案 Context

状态：**`CONTEXT_ONLY` / 仅供参考 / 不列入待办**。归档日期：2026-11-27。

用户要求仅保存这份设计上下文，尚未选择、批准实施或验证任一方案。本目录不属于 v7 开发清单，不新增排期、优先级或验收承诺，也不改变当前模组的世界/战斗时钟、技能、协议和产物。

## 两份原稿

| 方案 | 阅读入口 | 原稿讨论范围 |
| --- | --- | --- |
| 全引擎 60Hz | [01_full_engine_60hz_architecture.md](mc_for_honor_combat_design/01_full_engine_60hz_architecture.md) | 面向固定地图、关闭生存生态的纯游戏服，讨论双端 60Hz 引擎、物理/运动、战斗、骨骼和网络；比较 Fabric/NeoForge 分层、Minestom 与全量魔改路线。 |
| 世界 20TPS + 独立 64Hz 战斗 | [02_combat_subsystem_64hz_architecture.md](mc_for_honor_combat_design/02_combat_subsystem_64hz_architecture.md) | 保留原版世界 20TPS，讨论独立高频战斗循环、双时钟、线程/碰撞快照和网络旁路；原稿提出可配 60/64/128Hz。不是把整个世界改为 64TPS。 |

两份原稿中的版本选型、代码、命令、参数、帧预算、硬件/带宽测算和 M1–M4 里程碑均是设计提案，未对当前 Minecraft 1.21.11 / Fabric 0.6.0-beta.10 做实现或性能验证。原稿里的推荐路线与里程碑不转化为本仓库决策或 TODO；后续需要用户另行明确任务，才评估和实施。

## 原始附件与完整性

[原始 ZIP](mc_for_honor_combat_design.zip) 按字节保存，大小为 **1,016,332 字节**，SHA-256：

```text
3215cdb8408633c7ae04e7cfbb6ff870ee9066cf42ecb7af208706af9040223d
```

为便于 GitHub 与新电脑阅读，另展开 **2 份 Markdown、6 张 PNG、6 份 PlantUML 源码**，保留原文件名、相对目录和文件字节。展开视图不包含 `.DS_Store` 与 `__MACOSX`，原 ZIP 内的这些系统元数据仍原样保留。

[SHA256SUMS](SHA256SUMS) 覆盖原 ZIP 与全部 14 份展开文件。校验示例仅校验文件，不启动服务器或运行原稿命令：

```sh
cd docs/context/tps-dual-scheme
shasum -a 256 -c SHA256SUMS
```

## 配套图与图源

| 编号 | 图 | PlantUML 图源 |
| --- | --- | --- |
| 01 | [60Hz 总体架构](mc_for_honor_combat_design/image/01_60hz_overall_architecture.png) | [源码](mc_for_honor_combat_design/image/puml/01_60hz_overall_architecture.puml) |
| 02 | [60Hz Tick 与物理流水线](mc_for_honor_combat_design/image/02_60hz_tick_pipeline_and_physics.png) | [源码](mc_for_honor_combat_design/image/puml/02_60hz_tick_pipeline_and_physics.puml) |
| 03 | [战斗状态机与交锋](mc_for_honor_combat_design/image/03_for_honor_combat_fsm_and_clash.png) | [源码](mc_for_honor_combat_design/image/puml/03_for_honor_combat_fsm_and_clash.puml) |
| 04 | [64Hz 双时钟架构](mc_for_honor_combat_design/image/04_64hz_dual_clock_architecture.png) | [源码](mc_for_honor_combat_design/image/puml/04_64hz_dual_clock_architecture.puml) |
| 05 | [64Hz 招架包时序](mc_for_honor_combat_design/image/05_64hz_parry_packet_sequence.png) | [源码](mc_for_honor_combat_design/image/puml/05_64hz_parry_packet_sequence.puml) |
| 06 | [64Hz 线程边界与碰撞](mc_for_honor_combat_design/image/06_64hz_thread_boundary_and_collision.png) | [源码](mc_for_honor_combat_design/image/puml/06_64hz_thread_boundary_and_collision.puml) |

[Context 索引](../README.md) · [当前模组进度](../../progress.zh-CN.md)
