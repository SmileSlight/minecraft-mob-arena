# Fabric 0.5.0 · 交互 HUD 与自由战斗机制交接

更新日期：**2026-11-26**。这是 0.5.0 源码、产物与静态验证交接；本版交付记录为 [PR #4](https://github.com/SmileSlight/minecraft-mob-arena/pull/4)，最终合入/发布状态以该 PR/release 为准，不是游戏内验收记录。

## 来源与开发入口

- 仓库：`SmileSlight/minecraft-mob-arena`，开发主线是 `fullmod/` 双端 Fabric，不是历史 Maven/Paper。
- 开工基线：`main` / `e163670ba3ed617c4e3a7f6f33ece38543a9c5d8`，0.4.6 / 协议 v3。
- 本轮来源分支：`codex/league-controls-platform-20261126`，工作版本 0.5.0 / 协议 v4；源码合入目标为[主干 main](https://github.com/SmileSlight/minecraft-mob-arena/tree/main)。
- 本版交付：[PR #4](https://github.com/SmileSlight/minecraft-mob-arena/pull/4)（base `main`）；已推送的完整实现与产物提交为 [`43437d378f8ef6957473a8fd5105d097f2a7751e`](https://github.com/SmileSlight/minecraft-mob-arena/commit/43437d378f8ef6957473a8fd5105d097f2a7751e)，不是最终合并提交；merge SHA 与最终状态以 PR 为准。
- 发布入口：[fabric-v0.5.0](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/fabric-v0.5.0)，以本轮 PR 合入后的 `main` 合并提交作为发布基准。源码、JAR/MRPACK 与文档全部纳入本轮已授权发布范围；最终标签 SHA、PR 是否合入及资产是否可下载须按 GitHub 实际记录核对。
- 本机目录：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync`，仅作开发路径溯源。新电脑在独立目录从 `main` 克隆，在本轮 PR 合入后核对版本为 0.5.0、远端 SHA 与发布资产再开发；开工的 0.4.6 SHA 不作为接续固定基线。
- 游戏与依赖：Minecraft Java 1.21.11、Java 21、Fabric Loader 0.18.4、Fabric API 0.141.6+1.21.11。双端必须同版；0.4.x 不能与 v4 混用。

先读 [双端操作与构建](../fullmod/README.md)、[数据包作者指南](datapack-fabric.zh-CN.md)、[同源全职业数值手册](roster-fabric-0.5.0.zh-CN.md)及 [AGENTS](../AGENTS.md)。当前 [HTML 图鉴](../fullmod/hero-guide.html)是只读默认配置快照，不含模型或演练；历史 Paper 手册与 0.4.x 实机图不作为本轮游戏验收证据。

## 只读全英雄 HTML

本轮后续获得用户授权更新 HTML：`fullmod/hero-guide.html` 为主入口，`mob-core/src/main/resources/editor.html` 为内容一致的兼容入口。两份均可单文件离线打开，33 英雄 / 194 技能记录 / 72 状态与现有 2D PNG 内嵌，无模型、WebGL、动画、战斗模拟、配置编辑或旧数据包导出。

页面支持英雄/技能/状态搜索、机制与资源筛选、单英雄/全英雄阅读、技能阶数切换、职业等级成长、状态总览及打印。技能分为 33 主被动、132 基础主动、10 同槽变招、19 额外自动记录；数值与 Buff/Debuff 分色。基础效果不冒充最终伤害；法力按当前等级成长，非蓝资源不显示备用法力字段，猪灵资源称战斗金粒。状态的施加参数与触发前提分开，包含弹体默认状态、光环尾效、充能回复与护盾规则。

在仓库根目录运行 `node fullmod/tools/build_hero_guide.mjs`，再用 `--check` 严格比对两个入口与当前源数据/模板。构建器按 Fabric 完整资源记录替换与稳定 ID 合成，读取本地 2D 图标父模型纹理，不内嵌 3D 几何；模板为 `fullmod/tools/hero-guide.template.html`。不要运行历史 Paper 导入/图标同步器覆写本页。第一次网页改版只更新 HTML；本次文案还回填游戏资源，因此当前 Fabric 0.5.0 JAR/MRPACK 已重打包，历史发行归档保留。

## 全英雄文案回填

[人工润色稿](hero-copywriting.zh-CN.md)已按稳定 ID 回填 33 个角色介绍和 194 条技能名称/简述/详述，其中 175 个技能改名。另精确同步 7 个状态说明中的 8 处技能名引用，Buff 名称不变。共 655 个文字校验字段、603 个实际变化字段；全部属性、伤害系数、条件、范围、资源、冷却和状态规则保持不变。

导入前仅校正 10 个技能的 11 处时序/阈值措辞，使其反映现有运行时；保留两次终结判定等既有行为，不借文案回填修复稿末遗留设计问题。[工作流](hero-copywriting-workflow.zh-CN.md)列出校正范围、显式导入和防覆盖步骤；[导入报告](hero-copywriting-import-report.json)给出排除文字后的玩法投影摘要 `f4c063bad32124ec5b5d99e9691eacc6e0353324e925fd28576f5a5b535e9542`。

`import_hero_copy.mjs` 默认只读预览，`--apply` 才写出配置、覆盖、手册和报告；`--check` 同源核对。持久覆盖 `fullmod/tools/hero-copywriting.zh-CN.json` 在作者工具自动描述后应用，不能运行 `export_hero_copy.mjs --force` 覆盖人工稿。网页直接使用职业配置，已删除流浪者技能的页面硬编码覆写。当前页面摘要为 `951ad03c7e86c946bb8f703061c695171ef4bc8373ffbf0a7b743ef6e3f4bd14`；源码/归档/网页检查不代表真实游戏验收。

## 玩家界面与控制

| 项目 | 当前候选实现 |
| --- | --- |
| 技能文案 | 普通文字、金色数值、绿色 Buff 名、红色 Debuff 名；已学只显示当前阶数，未学保留斜线成长值。Ctrl 展开效果、消耗、冷却、触发与范围。 |
| 俯视相机 | 默认控制 V 可来回切换，45° / 11 格、空闲朝屏幕 W、出手短租约优先；League 自动维持俯视并沿导航/出手朝向，先关 League 才能 V 切回。光标解锁。 |
| 个人背包 | 只隐藏护甲槽绘制/点击，不删除装备、不改槽索引；显示权威有效属性、生命/资源恢复与等级/经验；技能点另在第 7 格和详细 HUD。 |
| 详细 HUD | 默认关闭，依次是属性、头像/被动、QWER/DF、生命资源经验、六格装备、金币；状态在技能区上方。 |
| 倒计时 | 技能保留数字 PNG 并叠饼图；Buff/Debuff 用饼图，悬停读实际持续时间与效果。充能另显示剩余/最大次数，不借物品数量。 |
| 默认控制 | 1 格右键普攻，持住按攻速循环；2–5 持住预览、松键施法，右键取消并回 1；Ctrl 加点。 |
| League 控制 | 默认关闭；左右点击地面攻击移动，点击敌人追近再普攻，A 持住射程；QWER、DF、123456 按下即调用，不进入旧键盘预览；C 背包。 |
| 鼠标技能 | League 还需开启详细 HUD 才能悬停范围或按住图标拖到世界调整方向/蓄力；`drag` 可定起终点，松开释放，右键取消；失焦/换界面不补放。简版栏只有快捷键。 |
| 镜头解锁 | 默认关闭，只在 League 下显示；屏幕边缘平移，限制已加载范围；预留客户端/服务端可见性提供者。 |
| 自动瞄准 | 背包槽 35 默认关闭；开启后每次普攻出手及技能释放重新优先合法敌方玩家，其次怪物/敌对召唤，过滤射程、条件、队伍与遮挡。 |

主背包索引从 0 开始：`27` 是最后一排最左格的详细 HUD，`17` 是第一排最右格的 League 开关，`16` 是其左边的镜头解锁。三项新开关各有独立偏好/原物 attachment，退出恢复；自动瞄准 `35`、OP 训练 `9/10` 保留。不得扩写原九格职业存档来覆盖这些物品。

`生命：200/700 (+5/5s)` 是当前/上限/实际每 5 秒恢复，不是静态武器说明。所有属性由 [CombatStats](../fullmod/src/main/java/dev/mobarena/fullmod/server/CombatStats.java) 从有效 actor 与状态读取，同一快照用于详细 HUD 的填充和文字。护甲物品保留与职业防御结算是两件事，不把 UI 隐藏当作装备系统迁移。

导航是服务端批准路径、客户端原生输入走路，不逐 tick 传送。当前只覆盖 32 格内、64 路点、每次 512 搜索节点、全服每 tick 8 次搜索和至多一格步差。水中、飞行、车辆、跨世界及复杂拥挤/高延迟另行设计与验收。`CombatVisibility` / `CombatVision` 是接口，默认原版可见性和已加载区域，不是完整战争迷雾。

## 职业与规则

默认 **33 职业 / 194 技能记录 / 72 状态**，技能记录包括 142 个正槽位主动/变招和 52 个自动记录，不等于 194 个玩家技能槽。原 26 职业保持稳定 ID；新增劫掠兽、鸡骑士、蜘蛛骑士、骷髅马骑兵、闪电苦力怕、杀人兔、变异巨尸。一级生命约 660–1650，碰撞箱不因外观变大或骑乘改变。

设计以生物特性为准：僵尸生命代价与低血反打、苦力怕蓄力预警爆区、末影龙栖落变招/龙息引导/拖线、凋零三枚充能与葬歌、海晶掩体和恐惧、坚守者延迟真伤音束、猪灵独立战斗金粒、烈焰人热量反噬、末影人返影假身、史莱姆可争抢机关等。详细数值与实际条件见 [生成手册](roster-fabric-0.5.0.zh-CN.md)，不能把历史灵感文档当作全部已完成清单。

关键新契约示例：

```json
{
  "charges": {"max": 3, "rechargeSeconds": 8},
  "healthCost": 35,
  "effects": [
    {"type": "damage", "target": "enemy", "key": "physical", "amount": 90, "perRank": 20,
     "scaling": {"ownerMissingHealth": 0.08}},
    {"type": "cooldown", "target": "enemy", "recipient": "self", "requireHit": true,
     "key": "other_skill_id", "seconds": 2}
  ]
}
```

这是结构示意，`other_skill_id` 必须替换为同职业真实技能 ID。`charges` 和 `recast` 不能放在同一技能。

- `recast: {count, windowTicks}`：短窗口重复施放，每段仍支付资源/生命；没有额外同槽变招时各段执行同一效果，不声称已支持任意阶段脚本。
- `charge: {maxTicks,minMultiplier,maxMultiplier,scaleRadius}`：服务端记录开始/释放时间，按倍率放大伤害/盾与可选几何；快捷键立即释放最低倍率。客户端计时只预览，不能授予倍率。
- `channel: {durationTicks,intervalTicks,interruptible,interruptOnDamage}`：间隔为 0 时等到结束释放；非零分次结算，每轮伤害/治疗非整个引导总额，成本每次施法支付一次。硬控打断与受击打断可独立配置。
- `drag: {startRange,maxLength}`：服务器裁定起终点有界直线，客户端模型/GPU 使用真实长度；不是任意自由多边形。`line.radius` 是半宽，`box.width` 是全宽。
- `effect.oncePerCast: true`：同次区域/引导按效果序号及目标记成功，失败不消费；召唤、切相和自身一次性资源默认使用，避免每个脉冲反复召唤/切相。
- `cooldown`：秒数/百分比回收，`requireHit` 只认本次效果链此前成功伤害；致死命中也可返还给施术者，不能借其他施术者的同 tick tag。
- `scaling`：自身/目标最大与已损生命、当前资源、有效攻速；伤害类型用 `key`，AD/AP 系数用 `adRatio/apRatio`，位移用 `amount`，不接受已弃别名。
- `summon`：真实有界原生实体 AI，可配 attack/guard/decoy、数量、寿命、生命、伤害、射程与周期，敌我识别且可摧毁；假身停在原地，不是完整玩家动作镜像。
- `execute`：阈值以上仍有普通真伤，以下才按 `ignoreShield` 绕过容量盾；不是绕过原生无敌或法术格挡。

每次效果与持续扫描有预算，生命周期换职、重载、死亡、离线后清理；状态光环按来源租约处理，离开一个圈不删除另一个来源。

### 弹道与护盾

`weapon.projectile` 与 `area.projectile` 支持 `blockByActors`、`blockByWalls`、`hitPlayers`、`hitMobs`、`passThroughExcluded`、`penetration`、`falloff`。伤害筛选与碰撞阻挡分离，队友默认可以挡弹；穿透数表示首个目标之后还能穿过的目标数，每次按倍率衰减。未被伤害筛选纳入的单位默认仍可能阻挡，只有明确 `passThroughExcluded` 才穿过。普攻和技能都由服务端裁定，不依赖模型碰撞。

| `shieldType` | 用途 |
| --- | --- |
| `universal` | 白色容量盾，物理/魔法/真实伤害均可吸收。 |
| `magic` | 紫色容量盾，仅魔法。 |
| `black` | 黑色魔法容量盾，存续时阻止新控制；不自动解除既有控制。 |
| `physical` | 橙色容量盾，仅物理。 |
| `spell` | 一次性整次技能格挡，后续伤害与 Debuff 一并阻止。 |
| `projectile` | 飞行弹道格挡，不阻挡普通范围伤害。 |

护盾分层，可按 `shieldKey` 和 `stackPolicy` 组合；同名被动容量盾不叠加，重伤不削盾，容量在职业防御计算前吸收原始伤害。法术盾与黑盾规则分开，净化须显式 `cleanse`。原生环境伤害在 vanilla 获准的增量进入 `actuallyHurt` 时才规划盾，不能在原生 i-frame 拒绝前扣掉整笔原始盾。

## 美术与平台占位

[roster_v5_art.py](../fullmod/art/roster_v5_art.py) 为新增职业制作差异化武器/施法几何、动作、三维肖像与原生骑手图层，并为全部记录维护选择器；**0 个 PNG 改写**，技能 GUI 图标明确继承同族旧图，不宣称已完成独立新画集。

静态闭合覆盖 33 职业、194 技能选择器/动作、462 武器帧、33 肖像、1178 可达本地模型、565 可复现 JSON；33 套原生纹理已按本地官方 1.21.11 客户端 JAR 检查路径。资源引用正确不能证明实际生物摆位、动作、Shader 或视觉手感。

[BattleLoadout.Provider](../fullmod/src/main/java/dev/mobarena/fullmod/server/BattleLoadout.java) 接收六格装备、两格召唤师技能与金币快照及使用回调。默认所有能力禁用，`goldAvailable=false`；未来提供者需在服务端校验所有权、成本、冷却、状态与生命周期，并在主线程接入。Paper 商店余额/购买档不迁移，猪灵金粒也不是商店金币。

## 构建与验证

在 `fullmod/` 使用 Java 21，Windows 对应 `gradlew.bat` / `py`。默认不跑单测，不构建历史 Maven/Paper，也不启动 Minecraft。

```sh
./gradlew compileJava compileClientJava validateCatalog remapJar -x test
python3 tools/roster_v5.py --check
python3 art/roster_v5_art.py --check
python3 package_playtest.py build/libs/mobarena-0.5.0.jar
python3 tools/check_release.py dist/mobarena-0.5.0.jar dist/MobArena-Fabric-0.5.0.mrpack --report dist/verification-0.5.0.json
```

只有修改默认作者规则时才显式执行 `python3 tools/roster_v5.py`；它更新当前 v5 职业与同源手册，不导入旧 Paper 默认值。规则改变后执行 `python3 art/roster_v5_art.py` 刷新规则 digest，再 `--check`。不要运行历史导入工具覆盖当前目录；日常构建、启动及 `/reload` 不调用这些作者配方。

| 检查 | 本轮结果 |
| --- | --- |
| 文案资源定向构建、目录诊断与映射 | `BUILD SUCCESSFUL in 12s`，Java 编译任务 `UP-TO-DATE`；本机日志 `fullmod/build/verification-copywriting-20261126-gradle.log`。 |
| v5 文案/同源手册 | 文案导入与作者工具 `--check` 通过，33 / 194；655 个文字字段与批准稿、持久覆盖及当前资源一致。 |
| 数据引用与同步 | 33 职业、194 技能、72 状态，17 函数、5 方块标签、8 类对象；289118/524288 字符、352040/768000 UTF-8 字节。 |
| 派生美术 | `--check` 通过；565 可复现 JSON（含作者 manifest）、1178 可达模型、462 武器帧、33 肖像、33 原生纹理路径；无 PNG 改写。 |
| JAR 静态闭合 | 5000 源资源与 JAR 逐字节相同，337 个 Java 21 类，36 个注册 Mixin 类存在，564 个打包派生文件与作者 manifest 哈希一致。 |
| 归档与校验 | JAR/MRPACK CRC 与内嵌 JAR 逐字节一致；`SHA256SUMS` 当前/历史 22 个产物全部通过。 |
| HTML 图鉴 | 当前全英雄只读介绍；语法/同源/33 英雄及 194 记录/72 状态/阶数与资源/窄屏检查通过，[检查记录](html-guide.zh-CN.md)明确 `file://` 未在内置浏览器验证；不代表游戏验收。 |
| 单测与游戏 | 未执行，未接受 EULA。 |
| 源码与产物发布 | 交付记录为 [PR #4](https://github.com/SmileSlight/minecraft-mob-arena/pull/4)，发布标签 `fabric-v0.5.0`；最终 merge SHA、状态与资产以 PR/release 为准，本表不证明 GitHub 最终状态。 |

结构化静态报告为 [verification-0.5.0.json](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.5.0.json)，可用上面的 `check_release.py` 重跑。该报告仅评估静态产物，`publication` 标记为 `not_evaluated_by_static_audit`，无 Git 发布断言，不能替代 [PR #4](https://github.com/SmileSlight/minecraft-mob-arena/pull/4) 的提交/merge SHA 或 release 资产核对；此报告不证明 Mixin 真正注入、Shader 真正运行或代码已合入。

| 候选文件 | 字节数 | SHA-256 |
| --- | --- | --- |
| [mobarena-0.5.0.jar](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.5.0.jar) | 3722017 | `8b84e1cc1cae330f68dfba600ad281fcfce0fbe60d4be701c865e38901f3f6e7` |
| [MobArena-Fabric-0.5.0.mrpack](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.5.0.mrpack) | 2491298 | `9c32a665ff1cc0bc6b9749b90709cfa2b76aeafab1f9df50ae758a62363a3e34` |

完整校验清单见 [SHA256SUMS](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/SHA256SUMS)。原 0.4.x 与更早文件保留，不把旧产物当作新版本。

### 未完成与后续验收

死亡后继续战斗、条件复活、完整镜像分身、敌方技能复制、完整战争迷雾尚未实现；拖线当前只支持直线，装备/召唤师技能/金币仍为接口。未加入普通马/僵尸马/炽足兽等所有候选骑乘组合，可沿原生图层机制扩展。

未运行 Minecraft 客户端/服务端，未接受 EULA。源码与产物推送、PR 合入及发布已获本轮授权，实际完成状态以[当前进度](progress.zh-CN.md)所列 PR/release 为准；这项授权不包含游戏启动、部署或实机验收。HTML 已在后续授权中改为只读技能图鉴，不包含游戏效果模拟。0.4.2–0.4.6 的历史实机验证只属于对应版本。

后续由用户安排真实验收：生存/创造背包与原物归还、0 级训练恢复、普通/League/自动瞄准组合、鼠标/按键取消/失焦/重连/重载、当前阶数与充能、typed shield + 原生 i-frame、玩家/怪物/召唤体挡弹、所有引导与生命周期、原生模型/Shader/FPS、多人拥挤/高延迟及服务器预算。不得用静态构建或截图数量替代这些结果。
