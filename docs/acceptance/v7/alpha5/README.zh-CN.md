# alpha.5 隔离功能验收证据

[下载证据包](functional-evidence.zip) · [SHA-256 清单](SHA256SUMS) · [当前进度](../../../progress.zh-CN.md)

本包保存 **0.7.0-alpha.5 / 协议 v6** 的真实隔离验收快照，对应源码候选提交 [`ecff569`](https://github.com/SmileSlight/minecraft-mob-arena/commit/ecff56992ce6dbaa3f92aca09e1c9b632d457ca7)。测试仅连接 `127.0.0.1:25568`，使用独立保存世界副本与 ActorA、ObserverC、VictimB；没有操作原 `25566` 测试服或主用户客户端。包内模型照片拍摄于 **alpha.6 源码修模之前**，不能验证后续版本。

## 已取得的证据

| 项目 | 结论与范围 | ZIP 内入口 |
| --- | --- | --- |
| 输入重连修复 | 一次真实正常退出、同 UUID 重连通过：新连接首包 `seq=1` 被接受，League 状态实际切换，Q 阶数与技能点保留；不是重复受控 fixture 的结论 | `input-owner-regression/result.json` |
| 僵尸、骷髅功能 smoke | 合并三个正常 JVM 批次，44 个不同请求阶段均取得 `PASS_SMOKE`：成长、普攻及四槽主动的五阶；仅验证报告中列出的同步状态、运行信号与要求的原生生命观察 | `skill44-combined.json`、`reports/iso5-zombie-skeleton-44/`、`reports/iso5-skeleton-22/`、`reports/iso5-skeleton-r5/` |
| 11 英雄三视图 | 33 张原生 GPU PNG 的文件、尺寸、SHA、拍摄时姿态及摄影流程通过；**只代表摄影通过，1:1 保真、技能动态与画质评价仍分开验收** | `static11-frame-index.json`、`screenshots/<hero>/<view>.png` |
| 清理与正常退出 | 三测试客户端确认正常停止并退出 0；隔离服务器实际保存后正常退出 0；摄影平台归还为已核对的原空气 | `final-client-exits.json`、`final-server-exit.json`、摄影报告 cleanup |

三个 smoke 批次是为遵守事件文件预算而拆分，原报告的 `UNVERIFIED` 与 `failed_or_incomplete` 原样保留。第二批 VictimB 的未触碰位置检查出现漂移，后续通过原生命令恢复其隔离位置/模式并准备新的 spectator 基线；该处理记录在 `functional-scene.json`，没有把旧报告改写为整批通过。44 项汇总只取实际完成的不同阶段，不等于所有数值、分支、全部英雄、完整生命周期、物理键鼠或 P7 通过。

11 位摄影英雄为烈焰人、洞穴蜘蛛、末影人、恶魂、守卫者、铁傀儡、杀人兔、岩浆怪、变异巨尸、熊猫、掠夺者。照片使用白天/晴天的隔离摄影场景，未声称还原隔离副本原天气；原服不受影响。

**多人性能项按用户验收决定通过，未实测；本轮不再测试，也不作为阻塞。** 本包不包含多人压力、跨 GPU 或延迟性能通过结论。

## 完整性与来源边界

- ZIP 为 **12,046,551 字节，88 个文件**，SHA-256：`860bc087a8bfc96a97bde45b7f2cfb30a8d6f5a36f715f6d92d070a39057c8d5`。入仓前核对 ZIP CRC，以及内层 `MANIFEST.json` 对其余 87 项的大小/SHA；原 PNG 字节未编辑。
- 内层 `MANIFEST.json` 提供图片与成员校验。包内含报告、选定重连事件/输入追踪片段、日志、场景恢复记录和当次实际 runner 源码。**大型原始 probe/fixture 事件流与部分逐请求证据未打包，不能称为完整原始流**；报告中部分外部引用仅在原机 `target/` 存在。
- `tools/` 和三个批次的 `sources-at-process-start/` 是实际执行时源码快照，不能用当前已继续修改的作者或 runner 重新打包来代替。主 runner SHA 为 `48ba8f13f926b3b1b94170a2048f16d82b745150d960f97dd8251f14dc3a5bd1`。换电脑复跑应审查这些源文件并重新生成本机依赖，不能从 ZIP 中的旧绝对路径直接启动。
- 服务端通过 Loom **named 开发 classpath** 运行。报告中的[alpha.5 发行 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.5.jar) SHA 只标识打包产物，不是不可变的 JVM 已加载类证明；启动输入摘要与报告明确保留各自边界。[同版静态检查](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.7.0-alpha.5.json)也不能替代上述实机证据。

本包未包含世界文件、账号/token、主用户实体、位置或进度。测试 UUID、loopback 地址、旧机 PID、Java 参数及历史 Windows 路径按来源保留；其中 `F:` / `C:` 路径**不是新电脑有效路径**。源码中出现 `ArenaTester` 是角色定义或禁止触碰主用户的保护分支，报告中出现该名称是未读取/未接触声明；不表示采集了该角色。日志中的认证 401 为离线开发环境失败栈，未包含账号凭据。
