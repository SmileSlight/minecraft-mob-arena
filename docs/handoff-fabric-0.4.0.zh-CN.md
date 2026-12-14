# Fabric 0.4.0 原生战斗呈现交接

更新日期：2026-11-25。Minecraft Java **1.21.11**，Java **21**，Fabric Loader **0.18.4**，Fabric API **0.141.6+1.21.11**，Loom **1.14.10**，Gradle **9.2.1**。双端协议 **v3**，不兼容旧 0.2.x/0.3.x 客户端。本次发布分支 `codex/fabric-platform-roster-20261125`，开发基线 `ec73e898f4b47c9c7a8684319a1941b38e33c05a`；完整源码、默认数据包、制作配方、各阶段产物与进度文档统一通过 `main` 交付。仓库发布不改变本版的**开发候选、未实机验收**性质。

[使用说明](../fullmod/README.md) · [数据包指南](datapack-fabric.zh-CN.md) · [动作/时装作者指南](native-player-actions.zh-CN.md) · [项目约定](../AGENTS.md)

## 仓库发布

- 实现与产物提交为 [`8f3b5a1953999938890ffbf1e4767b49447ed4d6`](https://github.com/SmileSlight/minecraft-mob-arena/commit/8f3b5a1953999938890ffbf1e4767b49447ed4d6)，后续发布元数据只修改文档，不重构已验证 Java 或改写二进制。
- 发布经 [PR #3](https://github.com/SmileSlight/minecraft-mob-arena/pull/3)交付到 `main`；合入状态和准确 merge SHA 从该 PR 查询，不将实现提交冒充合并提交。新电脑克隆最新 `main` 后进入 `fullmod/`，默认编译目标为 0.4.0。
- 候选下载使用独立 [fabric-v0.4.0](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/fabric-v0.4.0) 预发布标签，不覆盖旧 Paper `v0.4.0`。该 Release 的 `SHA256SUMS.txt` 只核对当前 JAR/MRPACK 两件；仓库 `fullmod/dist/SHA256SUMS` 核对八件历史/当前产物。

仓库保留全部源码、数据包和美术制作脚本、0.3.0/0.3.1/0.4.0 产物与各阶段验证记录。旧 0.2.0 和 Paper 文件/世界不被替换。无需依赖聊天记忆，但跨机继续开发时必须核对最新主线与工作区状态；Shader、客户端与多人验收仍另行安排。

## 已接入范围

沿用 26 职业、140 技能、72 状态、数字 HUD、分层声音、独立成长、140 立体图标、1.45 倍战斗栏和原物品暂存。选职/退出仍只供 OP 调试，不能提前开放普通玩家的进入/退出或购买流程。HTML/编辑器没有同步。

| 本轮能力 | 实际实现 |
| --- | --- |
| 玩家动作 | `PlayerActions` + `BonePose`，驱动六骨骼、整身和第一人称双手/握持；114 主动变招和 24 武器 family 绑定，普通/强化动作按服务端接受的攻速周期播放。支持 2–64 个关键帧，不再叠加旧六帧挥动。 |
| 全默认时装 | `DefaultCostumes` 唯一 Avatar layer，复用 26 原版生物 mesh/材质；显式六骨骼 ItemModel 与未知职业旧三段 skins 降级兼容。外观尺寸、翅膀与翻转不改变实体类型或碰撞箱。 |
| 原生 GPU | `GpuSkillFx` / `SkillGpuRenderer` / `SkillRenderPipelines`，骨骼 Ribbon、贴花、半透明淡出、独立 emission/半分辨率 Gaussian bloom、scene-copy 局部折射；五条 native 管线、五个 GLSL 源。不是用加法发光冒充真正后处理。 |
| 相机与顿帧 | 独立视觉帧时钟，镜头位移、35/55ms 视觉顿帧和大招 FOV；顿帧最多 65ms、最短 180ms 再触发间隔。尊重原版相关特效选项，不暂停输入/网络/权威战斗，不旋转玩家准星。 |
| 控制与预测 | `ClientControl` / `ClientMotion`、输入/攻击 Mixin 与 `ServerControl` / `ServerMotion`。移动、主动跳跃、原版攻击与进攻性右键双端拦截；不误堵食物、药水、盾或已发射弹体。安全即时自主位移本地预测，权威校验和纠偏。 |
| 原生战斗附件 | `NativeCombatActor implements CombatActor` 挂在实体 runtime Data Attachment，持有职业运行时、属性视图、native health 观察端、actor/class scope 与代数。`ACTORS` 只存玩家迭代索引；`HeroProfile` 单独保存持久成长。 |
| 底层伤害 | `NativeDamageMixin` 包装每次 `hurtServer` 与 invulnerability window；prepared hit 以目标/伤害源身份和首次入口匹配，嵌套无关 native hurt 不继承父调用归属。原生入口按预计算伤害种类再次检查免疫，结束时恢复 `invulnerableTime` 与 `lastHurt`，不污染下一次原版差额伤害。原版唯一扣血，观察端 `commit` 拒绝 owned HP 提交。 |

## 网络和运行边界

`Wire.Cue` 以名册代数、actor、hero/skill 索引、phase、serial、服务器 tick、origin、压缩方向、duration 和 flags 表达节点。普攻 skill=-1，方向用三个 short；典型语义 Cue 为几十字节的负载，不含通道名与网络封装。`CueIds` 的有序字典属于名册代数，客户端拒绝旧代数索引。

`Wire.Region` 同步区域开始、碰撞重定向、光环续租和结束；`ClientRegions` 统一重建固定、跟随、锁定、直射与路径视觉，并把样本交给 mesh 与 Shader，避免两个渲染器各猜一套范围。反弹/折返由服务器给出检查点，跟随区域读原生实体插值。`Wire.ObjectCue` 为 tear/feint/salvo/bank/blob/hop_blob/pad 同步直线段与转向，不再每两 tick 发送模型位置。私有预览不广播。

晚进入 tracking 的 `REGION_START` 保留最初 origin 与总 age，弹体不会从原点重播；只有真正的 `REGION_REDIRECT` 才以 checkpoint age 为新运动基点。折返保留原发射点，路径反射保留原路径与反射平面。

服务端伤害、扫描、资源、控制和碰撞仍是 **20Hz 权威模拟**。客户端按帧绘制，不提高服务端 tick 频率，也不允许客户端模型授予命中。场景特效不是服务端 Display/盔甲架，更不会为每个视觉片段生成实体；临时地形和真正的数据包函数仍改变权威世界。

## 移动规则

实际 CAST 才可能预测，纯预览绝不移动。仅明确无条件、资源/学习/冷却允许、无 AD/AP 距离依赖的即时自主 dash/recoil/forward/depart blink 可重建；延迟区域、光环、ground/lock 目标或状态/概率条件等待服务器。按键处理后本地启动，不等待一次 RTT，**不保证 0ms 输入延迟或永不纠偏**。

服务器检查整个身体、扫掠路径、世界边界及已加载相邻区块。dash/recoil 当前基础功率转换为最多 6 tick 的曲线，距离使用 `MotionCurve.dashDistance(power)`，blink 最多 32 格。launch 使用有界抛物线和碰撞，不冻结坠落。客户端预测短租约最多一秒，期间抑制坐标包但继续旋转同步；ACK 修改到权威坐标，小于等于 4 格的视觉误差以 120ms 偏移衰减，大偏差不慢慢穿墙。

root/tether/stun/suppression/sleep 优先于 fear/charm/taunt/grab steering；默认强控打断自主 motion 和 steering，保留击飞与非自主击退。控制状态不通过缓慢 255 或每 tick 玩家传送实现。基础移速只由职业属性、装备/状态修正改变，不因持续使用物品补偿。外部原版传送取消旧计划并重设控制 anchor。

每个队列输入捕获 world、catalog generation、当前 combat 与 classScope lease；换世界、换职、重载后的旧 CAST 拒绝执行。重生使用新 runtime attachment，不复制旧 motion 或技能 lease。世界变化、断线、死亡、卸载、重载与停服清理逻辑时序，客户端停机完整关闭 GPU buffers/targets。

## 预算与扩展

短期 Cue 最多 128，持续字段缓存最多 128、每帧近场最多 64，几何最多 8192 quads；每帧地贴射线最多 100。Ribbon 保留有界时间历史。高于 3840×2160 的画布降为单 pass native Shader，不分配大场景/泛光副本。重载释放 GPU 大纹理并清理绑定缓存，持续区域可从语义状态重建。

动作参数、关键帧、默认原生模型/材质与六骨骼 ItemModel 由数据包元数据配置，资源来自客户端包。[完整示例](native-player-actions.zh-CN.md)。旧三段模型的 body 仍合并头腿，只能降级跟随相应绑定；完整头、身体、四肢动作需六段资源。增加全新 native rig、物件物理或结算原语仍要 Java 适配，不执行任意客户端脚本。

`NativeCombatActor` 实际符合共享 API，但本轮没有宣称整个纯 Java `DamagePipeline`、`SkillPipeline`、晋阶事务或所有 actor 类型均已迁移；原生健康观察端不是 owned HP backend。原 Paper 商店余额/购买资格、游戏内模型工坊、保护插件兼容亦未迁移。

## 构建和交付

在 `fullmod/` 使用 JDK 21，不构建根 Maven/Paper 项目，不运行单测：

```sh
./gradlew compileJava compileClientJava validateCatalog remapJar -x test
python3 package_playtest.py build/libs/mobarena-0.4.0.jar
cd dist
shasum -a 256 -c SHA256SUMS
```

Windows 使用 `gradlew.bat` / `py`，新电脑安装 Java 21 后按 wrapper 构建。当前本机临时 JDK/Gradle 的 `/tmp` 路径不应写进跨电脑启动配置。客户端和服务器安装同版 JAR 与固定 Fabric API；MRPACK 用于客户端启动器导入。不要混装历史 JAR。

| 文件 | 状态 |
| --- | --- |
| [mobarena-0.4.0.jar](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.4.0.jar) | 3,083,092 字节；SHA-256 `b0e797ed9ce34996d8b3dc826f2d462ce3119a7543df7220a441eaaccac1c124`。 |
| [MobArena-Fabric-0.4.0.mrpack](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.4.0.mrpack) | 2,000,169 字节；SHA-256 `976ccfe50841608b455c53f5f51bbc1ffb1c5dc7119a23fb04aa76933aed3e6c`。 |
| [SHA256SUMS](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/SHA256SUMS) | 保留旧版本产物，增加当前两件；八件完整清单校验通过。 |

## 验证快照

全部收尾修正之后，最终 `compileJava compileClientJava validateCatalog remapJar -x test` 成功，耗时 16 秒，8 个 task 中 6 个执行、2 个已最新。诊断确认 26 heroes、140 skills、72 statuses，20 个唯一函数、7 个 block tags、8 个 object effects；包含最大 revision 的目录预算为 **221303/262144 字符、245604/768000 UTF-8 字节**。当前发行 JAR 来自这次最终构建，不使用前轮构建的旧 JAR。

最终版本还纳入以下审计修正：E 背包训练按钮共用正序号输入并删除零序号兼容构造；潜行 false→true 事件接回末影龙切相、蜘蛛攀墙和蠹虫隐匿，失败或观战期间消费边沿、按住不补放；原生伤害归属与种类按调用帧隔离，免疫即时复核并恢复原版受击计时/差额基准；区域晚 tracking 重放使用正确 age；部分动画配置覆写保留内置 profile 和时长。三个技能及两个共享状态的旧 Paper 依赖文字已从独立记录与内置整目录同步移除，导入配方也防止再引入，技能数值未改。

最终只读产物审计通过，以下均为本轮最终 JAR 的结果：

| 检查 | 实际结果 |
| --- | --- |
| 归档完整性 | JAR 5,299 条目、MRPACK 2 条目，CRC 正常，无重复或危险路径。 |
| 发布件一致性 | `dist` JAR = `remapJar` 构建原件 = MRPACK 内嵌 JAR，逐字节一致；八件 SHA-256 清单全部通过。 |
| 类与环境 | 250 个 Java 21 class，150 个源码顶层类全部包含，共享 API 54 类、Engine 35 类；主端不引入客户端类。 |
| 资源一致性 | 4,417 个 main/client 源资源与发行包逐字节匹配，`fabric.mod.json` 按构建版本展开；26 职业、72 状态、5 个 Shader 齐全。 |
| 呈现覆盖 | 26 默认外观、114 主动/变招、24 武器 family、29 处原版纹理引用已核对。 |
| Mixin 静态映射 | 28 个注册 Mixin 类齐全：5 服务端、23 客户端；目标签名按缓存官方映射核对。伤害 wrapper 的 `class_1309`、`field_6253:F`、`field_6008:I`、`method_64397` 对应原版实体/差额基准/计时/伤害入口，还原路径在发行字节码中存在。 |
| 整合包依赖 | Fabric API 索引长度 2,426,039 字节与缓存发行件 SHA-1/SHA-512 一致，Minecraft/Loader 版本与模组元数据匹配。 |
| 文档入口 | README、AGENTS、模组说明、进度、数据包指南、动作指南和 0.3.0/0.3.1/0.4.0 交接共 9 页、161 个相对链接目标存在；不验证网页链接可达或 Markdown 锚点。 |

**未运行单测、Minecraft 服务端/客户端，未设置 EULA；本机没有 GLSL 静态编译器，也没有 Shader 真正执行证据。** 归档内类和符号存在不是实际 Mixin 注入成功的证明，配置诊断也不执行原版函数或声音。

仍需图形客户端验收 Mixin 注入/加载、原生 rig 比例/握持、左右主手、GUI/隐身/旁观/死亡、风格与听感、CPU/GPU 时间、Iris/Sodium 兼容、多玩家对局、高延迟/连续位移纠偏，以及临时地形/断线/重载清理。不能称本版本已达到运营级性能或完整平衡验收。
