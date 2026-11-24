# 原生伤害适配：权威、确认和验证边界

核对日期：**2026-11-24**，目标 **Paper / Minecraft Java 1.21.11、Java 21**。本页说明当前 Core 如何接入可复用战斗管线，以及为什么不能把离线 fixture 当作保护插件、原生重入或真服兼容性证明。[本轮交接](handoff-basic-v3.zh-CN.md)记录构建与候选产物，[架构](architecture.zh-CN.md)记录模块分层。

## 当前权威

| 对象 | 当前权威 | 不应做的事 |
| --- | --- | --- |
| Core 玩家 / 原生生物 HP | Paper 的原生实体；`PaperActors` 提供只读 `HealthBackend`，管线使用 `NATIVE_OBSERVED`。 | 在确认原生扣血后再次 `commit` 实体 HP，或悄悄切换为 owned 生命。 |
| 纯 Engine 的 owned actor | `HealthBackend.commit` 与版本/lease 校验；`DamagePipeline` 支持 `OWNED_HEALTH`。 | 以纯域 fixture 证明现有在线职业、弹体和成长已经全部迁入。 |
| 战斗规则属性 | 名册基础值、等级成长、技能规则与来源修正项；按键懒刷新，不是完整原生装备 Attribute 镜像。 | 把最终领域值回写为下一次基础值，或重复套原生护甲。 |
| 旧自定义盾 | Core 的来源/到期盾层；事件末段消费，确认取消时按同一目标 lease 退款。 | 把原生 absorption 与自定义盾混成两次扣血，或把退款写入重生/换职后的新生命。 |
| 视觉 | `PacketDisplayRenderer` 的作用域 handle、插值与观察者预算。 | 用模型帧、大小或飘字授予命中；把 `worldEntityAllocations=0` 当作全服零实体证明。 |

26 个职业、140 个稳定技能 ID、PDC 成长及商店记录保留。纯域晋阶事务、虚拟扫掠弹体和 owned HP 是已实现的基础能力，不是所有旧玩法都已迁移。现有 `ArenaObjects`、Arrow/Snowball、临时方块仍走真实世界逻辑。

## 一次原生伤害如何确认

1. `StatCombat` 冻结来源/受术者的职业与生命 lease，调用 `DamagePipeline.prepare` 计算规则伤害、暴击、领域抗性及最低 HP。环境伤害使用 `ENVIRONMENT`，不套领域暴击/护甲，但保留原生减伤。
2. 原生 `EntityDamageEvent` 仍可被保护插件取消或调数；适配层调整必要的原生减伤和自定义盾，记录事件、HP/absorption 基线、盾消耗及目录 revision。
3. 本插件直接发起的 `.attack()` / `.damage()` 返回后优先读取结果。其他原生入口在 INPUT 阶段结算；在下一次已知伤害/治疗之前，可对已结束的旧事件提前冻结读数。
4. 提前冻结要求 `lastDamageCause` 匹配、已知本插件原生调用栈不再执行，并且观察到 HP/absorption 变化，或确认仅消耗自定义盾。**仅匹配 cause 不代表原生 HP 已经写入**，不能把前原生回调里的零差值永久冻结。
5. 最终取消先处理同目标 lease 的盾退款，再检查 prepared 是否仍有效。失效、无可确认结果或歧义致死不授予命中反应；管线只接受实际读数，不再次写 HP。
6. 成功结果先提交显示反馈，再排入共享 CALLBACK 阶段的固定队列。吸血、命中和受击反应前后复核来源、目标、目录与生命 lease；期间换职、重生或回调重入不能把旧攻击效果转给新职业。

队列按 FIFO 有界确认，并把目标生命保留到已接受回调结束。4096 条待确认上限只限制进入本插件建模的伤害，不因队列满就取消无关原版伤害。该保留不是延迟重生或复活，也不延长已失效的攻击资格。

### 读数公式与致死判定

`NativeDamageObservation.capture` 使用非负、有限数值，拒绝盾合计溢出：

```text
healthDamage = min(max(HP_before - HP_after, 0), finalEventDamage, HP_before)
nativeAbsorbed = min(max(absorption_before - absorption_after, 0), expectedNativeAbsorption)
absorbedDamage = actualCustomShieldConsumed + nativeAbsorbed
remainingHealth = actual HP_after
```

剩余 HP 不由 `before - predictedDamage` 推算。不死图腾、死亡事件取消并恢复生命时，不应仅凭足以致死的伤害数值宣布击杀；HP 为零时还要求关联到唯一未解决事件的原生死亡原因。多个未解决原生嵌套事件、cause 不匹配或直接 HP 写入造成的歧义，采用 fail-closed：不猜测这次命中拥有致死结果。

HP 飘字只显示确认的生命伤害；纯盾吸收可以是 landed，但不冒充 HP 伤害。生命偷取/法术吸血基于确认 HP 伤害，不基于事件预测值或盾额。合法致死普攻可触发来源自身的被动；尸体不继续接受伤害或受击状态。伤害反馈音效与飘字并非保护插件实际加载验证。

## 官方事件顺序证据

本次源码审查固定在 Paper 官方 **`c5eb0790f199da6c38d0a650e1e5cd5415b28185`**，`ver/1.21.11`。以下是源码顺序证据，不是本次启动过的服务端构建号；升级时须重新核对：

| 官方源码 | 审查结论 |
| --- | --- |
| [CraftEventFactory](https://github.com/PaperMC/Paper/blob/c5eb0790f199da6c38d0a650e1e5cd5415b28185/paper-server/src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java#L1188) | `event.callEvent()` 返回后才设置 `lastDamageCause`。MONITOR 仍处于原生 HP 提交之前。 |
| [LivingEntity 补丁](https://github.com/PaperMC/Paper/blob/c5eb0790f199da6c38d0a650e1e5cd5415b28185/paper-server/patches/sources/net/minecraft/world/entity/LivingEntity.java.patch#L1143) | 伤害事件后，仍有攻击冷却重置、装备损坏、阻挡和耗尽等可回调步骤；HP 写入在更后面。cause 相等本身不能证明这些回调已经完成。 |
| [图腾与死亡路径](https://github.com/PaperMC/Paper/blob/c5eb0790f199da6c38d0a650e1e5cd5415b28185/paper-server/patches/sources/net/minecraft/world/entity/LivingEntity.java.patch#L617) | HP 下降后先尝试死亡保护，再进入 `die`；不能用预计致死代替最终存活结果。 |
| [ServerPlayer 死亡取消](https://github.com/PaperMC/Paper/blob/c5eb0790f199da6c38d0a650e1e5cd5415b28185/paper-server/patches/sources/net/minecraft/server/level/ServerPlayer.java.patch#L485) | `PlayerDeathEvent` 可以取消；生命仍为零时恢复 `reviveHealth` 并返回。 |
| [CraftDamageSource](https://github.com/PaperMC/Paper/blob/c5eb0790f199da6c38d0a650e1e5cd5415b28185/paper-server/src/main/java/org/bukkit/craftbukkit/damage/CraftDamageSource.java#L73) | `equals` 比较类型、来源、直接来源和位置，不是每次原生调用的唯一对象身份。相同来源的重入不能仅凭 equality 归因。 |
| [CraftLivingEntity](https://github.com/PaperMC/Paper/blob/c5eb0790f199da6c38d0a650e1e5cd5415b28185/paper-server/src/main/java/org/bukkit/craftbukkit/entity/CraftLivingEntity.java#L126) | 外部 `setHealth(0)` 可以直接进入 generic death，不必产生一条新的伤害事件。 |

## 已知限制

- Paper 公共 API 没有通用的“原生 HP 完成扣减后”事件。这里是保守快照适配，不是原生 HP 写入层的拦截器，不能保证任意第三方插件重入下的完整事件还原。
- 外部原生伤害在确认前发生额外伤害、治疗、absorption 改写或直接 `setHealth` 时，聚合差值即使有 `finalDamage` 上界，也不等于每次独立命中的精确 HP 因果值；可能少计、漏反应或不能归因。已知本插件入口会尽量冻结旧读数，未知外部入口不作完整覆盖承诺。
- 死亡原因唯一性检查优先拒绝歧义，不以“预测应死”补齐；不得宣传完全兼容所有保护、复活、反伤或治疗插件。最终 HP/伤害/盾/成长/音效必须在真实事件组合下共同验收。
- 本页的 fixture 不启动 Paper，不覆盖实际 NMS metadata、ProtocolLib 加载、资源包渲染、原生输入/疾跑或多人 TPS。`use_effects` 的协议策略检查也不是物品实时序列化验收。

## 实际验证与后续门槛

2026-11-24 的明确安排定向测试共 **144 项通过，0 失败、0 错误、0 跳过**：Engine 35、平台 24、Core 85。Core 内包含原生读数公式 70、actor 代理/lifecycle 6、状态来源隔离 4、客户端协议策略 5；没有把这些数量写成完整 Paper 伤害事件集成测试。各模块 `target/surefire-reports/` 保留本机原始结果。

依赖按[固定件说明](dependencies-1.21.11.zh-CN.md)准备；只有这次明确安排的定向验证使用下列命令，日常构建默认跳过测试：

```sh
./mvnw -nsu -B -ntp -pl mob-core -am \
  -Dtest=EventStatTest,ScopeTickerTest,GeometryTimelineTest,DamagePipelineTest,AdvancementTransactionTest,PacketDisplayRendererTest,EntityIdsTest,PaperActorsTest,NoSlowUseTest,NativeDamageObservationTest,SkillStatusOwnershipTest \
  -Dsurefire.failIfNoSpecifiedTests=false test
```

服主另行授权、接受 EULA 后，在隔离空白服至少验证：原生/本插件普攻与技能取消、护盾退款、同职业重选、跨世界/重生、图腾、可取消死亡、原生同来源嵌套伤害、冷却/装备/耗尽回调重入、直接 HP 修改、吸血事件内换职，以及保护插件实际组合。逐项记录服务端/依赖构建、事件顺序、前后 HP/absorption/自定义盾、lease 和最终反应，不仅看是否“能打出伤害”。本轮没有执行这些真服步骤。

[StatCombat](../mob-core/src/main/java/dev/mobarena/core/StatCombat.java) · [读数实现](../mob-core/src/main/java/dev/mobarena/core/NativeDamageObservation.java) · [PaperActors](../mob-core/src/main/java/dev/mobarena/core/PaperActors.java) · [提交契约](../mob-combat-api/src/main/java/dev/mobarena/combat/api/damage/DamageCommit.java) · [读数 fixture](../mob-core/src/test/java/dev/mobarena/core/NativeDamageObservationTest.java)
