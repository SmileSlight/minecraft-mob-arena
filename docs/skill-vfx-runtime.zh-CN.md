# beta.10 逐技能 VFX 与资源 UI

日期：2026-11-27。完整源码、beta.10产物与本交接已通过 [PR #6](https://github.com/SmileSlight/minecraft-mob-arena/pull/6) 合入 **`main`**，合并提交 `61e3fce0b4a984c3d70dc2f82252fcc2d268c70e`。原始实现分支 `codex/skill-vfx-fidelity-20261127`、基线 `ba2d4d14669250d7f3fbb1579f5ad20c4ca31801` 及工作区保留。版本为 Fabric **0.6.0-beta.10 / 协议 v6**，面向 Minecraft Java **1.21.11**、Java **21**。v7另通过 [PR #7](https://github.com/SmileSlight/minecraft-mob-arena/pull/7) 归档原稿/原图与[分批TODO](todo/hero-redesign-v7.zh-CN.md)，不包含第34英雄、怪物重制或新手感实现。具体提交、合并快照和验证边界见[发布记录](progress.zh-CN.md#2026-11-27发布记录)，合入不等于Minecraft实机验收。

## 完成范围

33 英雄、205 条技能记录（含被动、变招与自动联动）均有显式原生场景。阶段为 `windup / warning / cast / projectile / field / impact`，不是按四个技能槽套同一种碎片。87 个状态、六种护盾、七种实际物件与23个语义视觉键也有绑定。精确覆盖、几何摘要和参考图片哈希见[静态覆盖](skill-vfx-coverage.zh-CN.md)及[JSON 报告](../fullmod/art/native_skill_scenes_report.json)。

本批只改特效实现、权威展示元数据与 UI，不重写技能数值、模型时装、玩法配置或 HTML。beta.9 的详细 HUD 白字过滤、M 背包、个人背包点击训练/退出继续保留。历史 Paper 商店/工坊、死亡续战、技能复制与战争迷雾不属于本批 VFX 待办。

| 构造入口 | 职责 |
| --- | --- |
| `fullmod/art/vfx_scenes_01_11.py` | 01–11 英雄的独立技能阶段 |
| `fullmod/art/vfx_scenes_12_22.py` | 12–22 英雄的独立技能阶段 |
| `fullmod/art/vfx_scenes_23_33.py` | 23–33 英雄的独立技能阶段 |
| `fullmod/art/vfx_shared_scenes.py` | 六盾母板、同名状态和专属印记 |
| `fullmod/art/vfx_scene_primitives.py` | 体素盒、晶片、棘刺、环、球面与管线的有界构造 |
| `fullmod/art/build_native_skill_scenes.py` | 编译清单、逐条验证、参考哈希与覆盖报告 |
| `NativeSkillScenes / NativeSceneSchema` | 原生 GPU 网格、状态附着、坐标变换与加载校验 |
| `GpuSkillFx / SkillGpuRenderer` | 帧级抽取、几何预算、材质、Ribbon、泛光与折射 |

技能使用真实 `ClientRegions.Sample` 的中心、朝向、目标、时序、蓄力倍率和拖线长度。路径取当前运动段切线，回程/反射方向随段变化。目标链使用已经确认的目标，不能从客户端最近敌人推测。一次性命中保留每个落点；同一目标、技能、tick 与落点的伤害组件合并视觉，避免重复镜头反馈。消耗 Buff 的施法保留已确认消费标记；命中快照可读取刚被消耗的层数，仅用于本次接触特效，不延长状态。

临时地形只读取服务端实际成功放置的 `ArenaFields.CELLS`。`terrain_scene_v1` 发出技能、墙 ID、材质、成功方块坐标、出生和结束时间。海晶墙、冰墙、竹阵的光缝随真实租约持续；拆除、改块、到期和换职撤销。自然建筑的同材质方块不发光；部分放置只渲染实际单元。区域本身存在的治疗光环仍按区域规则展示，不等同于成功生成一整圈墙。

## 职业资源条

`HeroResourceView` 向 `Wire.Stats` 添加版本化 `heroResources`，旧生命/主资源字段不变。数据来自实际 actor、状态、有效命中计数与已登记召唤物；客户端不自行攒怒、计数攻击或估算召唤物存活。

| 英雄 | 展示样式与权威来源 |
| --- | --- |
| 劫掠兽 | 「蛮角冲势」0–100 条，每层25点，25/50/75刻度与满势提示；0级/被动停用不显示正在积势 |
| 骷髅马骑兵 | 能量主条并存「驰骋势能 / 雷蹄惯性」副条；读取真实 momentum 和当前普攻攻击力增幅 |
| 烈焰人 | 「热量」替代法力，50/90分界与常态/高热/过热色带；下降标为自然散热 |
| 猪灵 | 「战斗金粒」五档分格，20/40/60/80/100；与商店金币完全分离 |
| 熊猫 | 「太极劲」三格，按真实状态点亮与倒计时 |
| 鸡骑士 | 「疾羽风行」五格，读取14格内自己实际存活的召唤战鸡 |
| 流浪者 | 能量主条与「寒霜息」三环计数并存，以有效普攻命中周期计算 |
| 变异巨尸 | 「巨躯狂化」两格，真实独立层数和剩余时间 |
| 铁傀儡 | 「裂纹铁躯」四阶，读取每损失20%生命的实际防御阶段 |
| 坚守者 | 敌方「声纹」三阶私有标记，不占自己的主资源条 |
| 洞穴蜘蛛 | 敌方「毒伤」四阶私有标记，不占自己的主资源条 |
| 苦力怕 / 闪电苦力怕 / 猪灵蛮兵 | 通用怒气条加实际强化刻度；苦力怕50为灰色参考刻度，85为当前配置实际强化阈值 |

上述14位英雄以外，保留各自既有法力、能量、怒气或无资源设定。无蓝英雄没有法力兜底条。条与槽均支持悬停说明；受术者层数时间从同步状态读取并扣除 partial tick。详细属性和资源条使用相同实际恢复/衰减函数，包含战斗后的怒气保留期。

这里不额外改玩法：现有鸡骑士只计算自己的召唤鸡，不含其他友军的小鸡；骑兵势能以当前服务端实际曲线为准；劫掠兽按25点分档而非客户端伪造连续充能；苦力怕50刻度不新增技能强化。修改规则应在数据包作者层另行实施并重新校验。

## 施加者私有叠层

`private_marks_v1` 是可选单向元数据包，只发给实际施加者本人，不广播给受术者或旁观者。默认可叠层敌方状态包括毒伤、声纹、凋印、棱光灼痕；同类新增数据包状态由通用规则自动接入，不依赖英雄白名单。

状态必须是敌方目标的活跃 `mark/debuff` 且 `maxStacks > 1`。JSON 为 `counts / until / maximum` 三张映射，分别是当前租约归属本人的层数、最晚到期和定义容量。地面细环随层数加亮，专属头顶印记和计数仅自己可见；数值大于图形容量时格子亮满，但文本保留真实计数。敌方自己的 Debuff UI 继续显示真实有效层数、时间和效果。可叠层状态从1层就显示图标层数角标，角标在饼图遮罩之后绘制；超过99层显示 `99+`，悬停保留精确层数。简版、详细HUD和背包共用这套绘制。

独立层按来源求和；合并型直接状态沿用引擎现有归属：刷新把累计层写给新来源时，旧来源的私有标记清除，不建立不存在的历史贡献账本。私有计数不是技能条件或伤害判定的替代品。

归零、净化、死亡、卸职、来源替换、重载和世界切换均撤销。客户端短暂未生成目标保留最多200 tick待匹配；本地临时不可见只隐藏，不丢失尚有效的授权。隐身和视野提供者仍限制呈现；恢复 tracking 会重放。原生 Shader 不可用的旧模型回退也必须遵守相同私有授权，不能漏出叠层标记。

## 性能与扩展

- 全帧最多8192面；近处盾/状态优先使用2048面，真实物件预留最后512面。单层上限1536面、近处单场景2048面，距离越远预算越低。
- 达到预算立即停止顶点变换，而不只是丢弃已经构造好的面；网格编译有界缓存，不创建 Display、盔甲架或高频位置包。
- 状态附着最多256项、每帧最多48项，状态展示距离64格；技能/物件/地形96格。服务器临时地形总量最多384格，订阅者进入范围只补一次快照，变更时增量重发。
- 清单从资源包的 `assets/mobarena/native_skill_scenes.json` 加载，资源重载后重新编译。8 MiB文件、结构深度、阶段、网格类型、坐标、材质和面数均有界校验；非法清单退回旧效果，不让异常逃到渲染线程。
- 数据包继续控制技能几何、条件、原版函数、状态、升级与租约；资源包定义网格与材质。`itemModel` 显式模型覆盖与 `clientFx.scene: none` 仍优先，特效不会授予命中、改变碰撞箱或提升服务端模拟频率。

## 构建与验证

在 `fullmod/`，使用JDK21；默认不跑单测，不编译根Maven/Paper项目：

```sh
python3 -B tools/roster_v6.py --check
python3 -B art/hero_costumes.py --check
python3 -B art/v6_skill_effects.py --check
python3 -B art/v6_skill_icons.py --check
python3 -B art/build_native_skill_scenes.py --check
./gradlew --offline compileJava compileClientJava validateCatalog remapJar -x test
python3 package_playtest.py build/libs/mobarena-0.6.0-beta.10.jar
python3 tools/check_release.py dist/mobarena-0.6.0-beta.10.jar dist/MobArena-Fabric-0.6.0-beta.10.mrpack --report dist/verification-0.6.0-beta.10.json
cd dist
shasum -a 256 -c SHA256SUMS
```

`package_playtest.py` 保留旧产物并更新校验清单。实际执行结果与文件摘要在[当前进度](progress.zh-CN.md#fabric-060-beta10)记录，不将命令示例当作验证已完成。

**时装作者严格复现失败：** 本批在Pillow `12.2.0`、libjpeg-turbo `3.1.4.1`环境下调用现有 `bake_archer` 分支，`art/hero_costumes.py --check` 对既有 `textures/entity/costume/skeleton.png` 失败。预期与现有材质均为 `RGB / 1152×672`，但8296个像素、9592个通道不同，所有变化通道的绝对差均为1。`skeleton_archer.json` 模型字节和 `textures/gui/costume_portrait/skeleton.png` 肖像字节完全一致，因此不是缺少骷髅特殊分支或已确认的模型变化。具体差异来源尚未经证实，不能确定为某个JPEG解码器、重采样版本或平台，也不能当作纯PNG封装差。

既有时装图片保持原样，不使用像素容差放过、不重画或重写资源来使检查通过。该项必须记录为作者复现缺口；JAR内资源与源码一致、原生场景检查或归档检查通过，均不代表全部作者配方已经严格复现。

`python3 -B art/preview_native_scenes.py` 导出33英雄与六盾的软件几何联系表，`--check` 核对源清单与PNG摘要；需要 Python3 与 Pillow。预览中的互斥状态分支分开显示，terrain/link使用注明的演示坐标。所有预览标注 **SOFTWARE / AUTHOR SPACE / NOT IN-GAME**，不代表游戏中的光照、遮挡、真实命中范围或客户端Shader。

## 待实机验收

本批没有启动Minecraft、设置EULA、运行单测或部署；无当前双端/多人效果证据。完成开发与静态校验不等于图片逐像素还原、手感或性能已经验收。

1. 全33英雄逐技能对照参考板，覆盖蓄力、引导、变招、消费Buff、目标链、回程、反射、多个命中点与持久区域。
2. 私有标记以至少三个客户端验证：施加者可见，受术者/第三方不可见；受术者UI层数与时间仍正确，覆盖来源刷新、净化、视野恢复与late tracking。
3. 验证海晶/冰/竹地形的成功、部分成功、失败、拆除、到期与重载，天然同材质建筑不得发光。
4. 全专属条与槽验证0级、满层、消费、怒气保留期、资源散热、双资源并存、召唤物离开范围及小窗口布局。
5. 第一/第三人称、俯视、Shader回退、资源重载、死亡、重连、换世界和多人预算压力，实际测量FPS/TPS与高延迟表现。
