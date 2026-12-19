# 当前开发进度与跨电脑接续

## 0.17.0-alpha.1 · 2026-12-20 · 英雄技能与普攻距离

52 名英雄共有 208 个主动技能，技能目录包含 290 条记录。32 名近战英雄的普攻距离为 1.90–3.15 格，20 名远程英雄为 6.3–8.8 格。按 16.24.1 的 173 名英雄分职业统计属性，结合本项目的地图与命中半径调整。仓库只收录汇总数据。

本轮有 47 名英雄的 118 个主动技能调整了范围、弹道、位移等几何参数。补充私有印记的瞄准、显示和消耗规则，修复洞穴蜘蛛突扑越过训练草人。配套调整选人页提示、动作、命中特效和电脑英雄的出手判断。

141 组共 598 项自动化测试通过。隔离训练场分轮验证 52 次普攻、208 个主动技能、37 组条件对照，另有 12 组连招、3 次距离测试和 10 个标记场景。真人对局强度仍待反馈。开发版沿用战斗协议 v9，原试玩实例保持 `0.16.0-alpha.1`。

[208 个技能前后对照](acceptance/v17/skills-diff.csv) · [各级属性对照](acceptance/v17/attributes.csv) · [实测记录](acceptance/v17/measurements.csv)

[v17 调整说明](acceptance/v17/README.zh-CN.md) · [52 名英雄技能表](acceptance/v17/kits.zh-CN.md) · [双端 JAR](../fullmod/dist/mobarena-0.17.0-alpha.1.jar) · [客户端 MRPACK](../fullmod/dist/MobArena-Fabric-0.17.0-alpha.1.mrpack)

## 0.16.0-alpha.1 · 2026-12-19 · 立体地形与俯视战斗

裂晶峡谷改用布局 v8，按提供的 Minecraft 存档提取方块材质、道路、河道和营地布局，结合 GLB 补足山脊和崖面。春日深渊沿用布局 v7，在桥面下增加立体结构。两图使用真实方块，移除原有 4K 地表贴面。峡谷的选图预览和小地图改用新战术图。更新旧地图前逐列预检，遇到非预期方块停止布图。

闪现可朝迷雾方向选择合法落点，落点越过墙体中线时寻找墙后空地。锁定镜头平滑跟随位移，贴墙时优先让出英雄及头顶血条的视线。塔条跟随塔身，小地图标记按己方视角着色。回城增加引导动作和到达泉水的特效。俯视普攻须先停步，施法后若原目标仍合法且在射程内可继续攻击。移动会取消锁定。同步调整掠夺者弩口、发射特效和英雄光照。

[转换方法、实测范围与素材说明](acceptance/v16/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/78bef9a/fullmod/dist/mobarena-0.16.0-alpha.1.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/78bef9a/fullmod/dist/MobArena-Fabric-0.16.0-alpha.1.mrpack)

## 0.15.0-alpha.2 · 2026-12-19 · 双地图

两份 GLB 经 Blender 转为可走、有碰撞的方块地形，并保留 4K 地表纹理。用 `/moba` 选择裂晶峡谷或春日深渊。峡谷有三路和 16 处野区营地，深渊仅在桥上出兵，保留自选英雄和电脑补位。两图的建筑、兵线、人机、视野、小地图和远景随房间切换。旧峡谷按列预检后才会更新。

小兵进敌塔射程后优先拆塔。每座防御塔有五层塔皮，向周围进攻方英雄分配金币，击毁时播放倒塌动画。野怪头顶血条按模型和镜头上移。

116 组 472 项测试和 5,380 条静态路径检查通过。两图均通过两轮隔离双端开局检查，含单测试账号和九名人机。尚未进行十名真人的完整对局。峡谷地图素材仅限非商用，来源见验收页。

[实测、转换方法与素材署名](acceptance/v15/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/296528f/fullmod/dist/mobarena-0.15.0-alpha.2.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/296528f/fullmod/dist/MobArena-Fabric-0.15.0-alpha.2.mrpack)

## 0.14.0-alpha.3 · 2026-12-19 · 血条、人机表决和空房回收

红蓝双方都以绿色显示自己，蓝色显示队友，红色显示敌人及野怪。小地图下方和 Esc 菜单可暂停人机对战，双方在线真人共用一次投票，暂停和继续均须至少三分之二同意。准备中或正在比赛的房间连续 3 分钟无真人在线后自动关闭，包括暂停中和服务器空服休眠时。104 组共 434 项自动化测试通过。已在隔离双端检查双方视角、暂停中的技能冷却、恢复比赛和空房清理。

[实测和截图](acceptance/v14/alpha3/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/c1db4817bcd60756cafb77a96e7f96bcf5fa7996/fullmod/dist/mobarena-0.14.0-alpha.3.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/c1db4817bcd60756cafb77a96e7f96bcf5fa7996/fullmod/dist/MobArena-Fabric-0.14.0-alpha.3.mrpack)

## 0.14.0-alpha.2 · 2026-12-19 · 人机房开局修复

修复沿用已有世界时因旧计分板残留 AI 队伍导致的开局即结算。启动异常不计胜负，独立显示提示。98 组 412 项测试通过，在带原队伍的隔离世界连续两局完成开战、施法、退出。另测了自建队伍同名保护。

[复现和实测](acceptance/v14/alpha2/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/84abbc537a527b693f7b542af04d1dfaa51a6d04/fullmod/dist/mobarena-0.14.0-alpha.2.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/84abbc537a527b693f7b542af04d1dfaa51a6d04/fullmod/dist/MobArena-Fabric-0.14.0-alpha.2.mrpack)

## 0.14.0-alpha.1 · 2026-12-18 · 补齐 19 名怪物英雄

从 `b8ed391` 接续。共 52 名可选英雄、290 条技能记录、89 个状态。新增 19 个被动和 76 个主动技能，配套模型、动作、技能图标、武器、特效、分路、人机选招与推荐出装。训练场、商店、禁选增加新英雄筛选。名册同步改用战斗协议 v9，双端一起升级。

97 组共 409 项自动化测试通过。静音隔离双端验证了 19 套普攻、76 个主动技能、商店与禁选。困难人机局抽查了玩家选用僵尸鹦鹉螺和嘎枝 AI 施法命中。真人对战和长期胜率未统计。

[新英雄和实测](acceptance/v14/README.zh-CN.md) · [裸装数值](acceptance/v14/balance.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/912b63eb9e1ee6ebe699ed2e2de10311215e2435/fullmod/dist/mobarena-0.14.0-alpha.1.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/912b63eb9e1ee6ebe699ed2e2de10311215e2435/fullmod/dist/MobArena-Fabric-0.14.0-alpha.1.mrpack)

## 0.13.0-alpha.5 · 2026-12-18 · 默认镜头与名册核对

俯视默认距离由 11 格改为原滚轮上限 24 格，保留 6～24 格缩放。相机配置升至第 3 版，自动迁移原默认距离。俯角、视场角和服务端战争迷雾判定不变。338 项测试通过。

按 Java 1.21.11 实体注册表对照 33 名可选英雄，原版怪物分类有 19 种未收录，含潜影贝。本版没有增删英雄。

[未收录生物与镜头说明](acceptance/v13/alpha5/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/b8ed3918bb983b6ebe2d5e384326f4fc175bbea4/fullmod/dist/mobarena-0.13.0-alpha.5.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/b8ed3918bb983b6ebe2d5e384326f4fc175bbea4/fullmod/dist/MobArena-Fabric-0.13.0-alpha.5.mrpack)

## 0.13.0-alpha.4 · 2026-12-17 · 加速与被动重构

从 `ee007ab` 接续。33 名英雄、195 条技能记录、89 个状态。本版调整 11 名英雄。僵尸和洞穴蜘蛛的加速可衔接强化普攻，苦力怕疾跑带烟幕，守卫者聚焦时向周围释放棱光。骷髅远射能缩短骨镖冷却，流浪者命中已受控目标可触发霜步。

内置技能不再依赖方块标签。蠹虫靠潜伏或先前的枯竭印记强化啃咬，溺尸靠命中或自己的潮汐区强化冲锋和救援。坚守者区分脚步与出手声纹，蜘蛛和蜘蛛骑士按墙面碰撞攀升。同步更新动作、状态图标、特效与技能说明。隔离双端以训练靶和模拟队友验证，未采集真人胜率。

[实测与截图](acceptance/v13/alpha4/README.zh-CN.md) · [技能与数值](acceptance/v12/skills.zh-CN.md) · [技能范围](acceptance/v13/range-review.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/78d5cb4c806fdbd89f2ae87c2a37997c797c2348/fullmod/dist/mobarena-0.13.0-alpha.4.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/78d5cb4c806fdbd89f2ae87c2a37997c797c2348/fullmod/dist/MobArena-Fabric-0.13.0-alpha.4.mrpack)

## 0.13.0-alpha.3 · 2026-12-17 · 六名英雄的位移与连招

从 `746b0c4` 接续。审阅 33 名英雄，其中 20 名有 31 条直接位移技能或变招。保留 25 条，重构 6 条。幻翼 Q 落地后减速显形且保留睡眠，猪灵易物 E 的珍珠留在起点，半秒后优先悬赏追来的英雄。末影龙空中 W 沿途施加裂晶，已有裂晶时追加伤害和减速。猪灵蛮兵 E 抵达终点后破甲。蜘蛛骑士 E 留网，首次触网时已有本人 W 标记的敌人会被禁锢。蜜蜂 W 在落点优先护住生命比例最低的队友，独处时获得半额盾。

六招更新动作、预览和特效。静音隔离双端核对触发位置、延迟、目标优先级、冲锋中断及重复触发。队友和敌方英雄使用模拟玩家，未采集真人对局胜率。玩家原测试服未切换。

[实测与截图](acceptance/v13/alpha3/README.zh-CN.md) · [位移与连招](acceptance/v13/mobility-review.zh-CN.md) · [技能范围](acceptance/v13/range-review.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/ee007abc61b06357866b369405d048c5e6dc2c8b/fullmod/dist/mobarena-0.13.0-alpha.3.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/ee007abc61b06357866b369405d048c5e6dc2c8b/fullmod/dist/MobArena-Fabric-0.13.0-alpha.3.mrpack)

## 0.13.0-alpha.2 · 2026-12-17 · 跳落选点、英雄连招与攻速装备

从 `128177b` 接续。按六类定位审阅 33 名英雄。骷髅 W 反击命中可缩短 Q 冷却，僵尸 W 命中自己破甲的敌人也可缩短 Q 冷却。溺尸可借峡谷河道或自己提前留下的潮汐区强化技能。调整区域粒子范围、延迟生效时间和落点特效。

岩浆怪 W 两次弹跃可各自选点，最大距离 7.15 格，落地半径 3 格。E 改为 8.5×2.2 格熔流带，预警 0.3 秒后持续 2 秒。每个敌人只在首次接触时触发伤害、减速与引燃。苦力怕 Q 的半径从 2.8 格蓄至 4.2 格，劫掠兽 Q 改为 4.4 格、56°扇形。

下调七件装备的攻速或暴击相关加成。四名常规射手 18 级推荐六件套的普攻期望秒伤相对上版平均下降 26.05%。一级裸装基础数值不变。各定位报告按设定条件比较伤害、控制和续航，未采集真人对局胜率。

隔离训练场实测七个圆形跳落技能。岩浆怪 W 覆盖近点、中距、超距、轻点和二跳，另测 E 延迟与重复入场。蜜蜂 W、蜘蛛 Q、杀人兔 Q、凋零骷髅 E、史莱姆 W、幻翼 E 各测近点和超距，角色与作用区中心均落在预期位置。另测 18 种普通地面选点和 2 种拖拽，合计 [27 招、37 次俯视施放](acceptance/v13/alpha2/landing.zh-CN.md)。第一人称另测 6 次跳跃。独立服务端核对 80 次命中奖励，含 1 血待复活。60 个测试套件共 268 项通过。记录时未重启玩家原测试双端。

[本版改动与实测](acceptance/v13/alpha2/README.zh-CN.md) · [当时的技能范围](https://github.com/SmileSlight/minecraft-mob-arena/blob/746b0c420dac5e95564354bc5e5decb9ed4ed9b0/docs/acceptance/v13/range-review.zh-CN.md) · [装备对照](acceptance/v13/equipment-review.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/746b0c420dac5e95564354bc5e5decb9ed4ed9b0/fullmod/dist/mobarena-0.13.0-alpha.2.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/746b0c420dac5e95564354bc5e5decb9ed4ed9b0/fullmod/dist/MobArena-Fabric-0.13.0-alpha.2.mrpack)

## 0.13.0-alpha.1 · 2026-12-17 · 兵线、防御塔与技能范围

从 `cf24710` 接续。本轮修改集中在裂晶峡谷对局。

1. 在己方泉水左键或右键点击商铺即可开店，保留 P 键和阵亡购物。交易仍按服务端资格校验。
2. 小兵行进时绕过存活的防御塔基座，追击需要大幅回头时回到兵线。
3. 小兵可受技能击退、拉拽和击飞。强制位移会中断攻击前摇，并检查塔基和落点地形。
4. 防御塔、射手兵、炮兵各自使用追踪飞弹。抵达目标后才扣血，飞行超时不补伤害。客户端按视野显示飞行轨迹。
5. 防御塔对英雄的物理基础伤害从 150 成长到 240，13 分 30 秒封顶。连续命中时每层增加 50%，最多三层，5 秒未命中英雄后重置。换人扛塔保留热度。
6. 英雄拆塔、兵营水晶和基地核心只计直接普攻。技能、持续伤害和普攻附加效果无法借用这次伤害。
7. 补刀者获得小兵原有金币。炮兵死亡前 10 秒内造成实际伤害的其他参战队友额外分摊 30 金币。可见范围内的补刀和助攻按本人实际到账显示飘字。
8. 审阅 33 名英雄的 132 个主动技能与 9 个变招，调整 14 名英雄的 17 个技能范围，另修正骷髅马骑兵投矛的距离说明。保留普攻数值、技能伤害、消耗和冷却。

双端编译和 212 项测试通过。隔离实机已确认绕塔、商铺点击、飞弹抵达、连续塔伤、建筑保护、击飞回线、补刀和炮兵助攻。完整验证范围见[对战记录](acceptance/v13/README.zh-CN.md)。

[技能范围对照](acceptance/v13/range-review.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/128177bb2b9fb7f86102ffd4989e99bb2e4a4a8e/fullmod/dist/mobarena-0.13.0-alpha.1.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/128177bb2b9fb7f86102ffd4989e99bb2e4a4a8e/fullmod/dist/MobArena-Fabric-0.13.0-alpha.1.mrpack)

## 0.12.0-alpha.4 · 2026-12-16 · 吸收盾外观

从 `451da7e` 接续。同一目标身上的多层吸收盾共用一个光滑的半透明护罩。客户端按受益者的外观调整罩面尺寸，减少模型穿插和叠层遮挡。保留各类护盾的配色和格挡动作，伤害抵扣与碰撞规则不变。

Java 21 双端构建和目录校验通过，174 项自动测试全部通过，含 4 项护罩回归测试。静音实机抽查了僵尸三技能移动、骷髅二技能格挡、双盾吸收与破盾、末影龙展翼、骑乘和悬浮。离线检查了 276 段动作的 19,079 个姿态。客户端在当帧模型动作完成后绘制护罩，第一人称隐藏自身罩面。未逐皮肤实机验收，未进行多人性能压测。

[护罩截图与验证](acceptance/v12/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/cf2471097321822ce8f53428b2f0b3858a0137fa/fullmod/dist/mobarena-0.12.0-alpha.4.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/cf2471097321822ce8f53428b2f0b3858a0137fa/fullmod/dist/MobArena-Fabric-0.12.0-alpha.4.mrpack)

## 0.12.0-alpha.3 · 2026-12-16 · 俯视普攻与英雄查看

从 `eef6bf9` 接续。左键锁定射程内的可攻击目标，右键查看可见的敌我英雄和电脑。目标失去视野时，左上角的实时资料随即收起。战斗中的增减益保留图标和计时，鼠标经过不再展开说明。可在背包和 Tab 计分板中查看状态。

左键点击目标面板的状态图标，可在原位阅读效果。数据按需刷新，服务端每次重新核对当前房间和视野。Java 21 双端构建和 170 项测试通过。静音隔离人机局已抽查英雄、兵线、野区和远景操作，详见[截图与实测边界](acceptance/v12/README.zh-CN.md)。

[对战操作](acceptance/v11/README.zh-CN.md) · [英雄面板](acceptance/v12/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/451da7ec1bb71dcb5de728dfcff20226d37d1297/fullmod/dist/mobarena-0.12.0-alpha.3.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/451da7ec1bb71dcb5de728dfcff20226d37d1297/fullmod/dist/MobArena-Fabric-0.12.0-alpha.3.mrpack)

## 0.12.0-alpha.2 · 2026-12-16 · 俯视战斗栏与可展开属性

从 `02a2b2f` 接续。仅调整俯视角的详细战斗面板，缩小约 16%，用八枚原创图标展示常用属性。点击左侧展开明细，收起时释放对应的战场鼠标区域。技能、加点和装备按钮在展开时保持原位。

静音隔离双端验证了训练场引导、切换英雄和困难人机局的开合与加点。Java 21 双端编译、目录校验、166 项测试和重映射通过。保留原世界。

[实机对比与操作](acceptance/v12/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/eef6bf96d78e46c6bb80f614334add23158b65e1/fullmod/dist/mobarena-0.12.0-alpha.2.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/eef6bf96d78e46c6bb80f614334add23158b65e1/fullmod/dist/MobArena-Fabric-0.12.0-alpha.2.mrpack)

## 0.12.0-alpha.1 · 2026-12-16 · 全名册技能、动作与特效

从 `1e20438` 接续。按 MobArena-Rework 调整全部 33 位英雄，共 195 条技能记录、85 个状态。更新 132 个主动技能、9 个变招及 16 个额外动作。处理了命中奖励漏发、弹道分段漏判、显形与隐身冲突、部分引导的时序和状态提示。人机会依据新版射程、蓄力、追兵和分路选择技能与装备。训练场伤害统计移到画面上方。

Java 21 双端编译、目录校验、166 项测试、重映射及双包导出通过。独立客户端静音抽查训练场技能。尚未逐英雄验收手感或评估实战胜率。未更改仓库里的练习场世界快照。

[逐英雄变更与验证](acceptance/v12/README.zh-CN.md) · [完整技能手册](acceptance/v12/skills.zh-CN.md) · [数据表](acceptance/v12/levels.zh-CN.md) · [交接](agent-handoff.zh-CN.md) · [JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/02a2b2f9082be3aa8719077d22c38584b191221c/fullmod/dist/mobarena-0.12.0-alpha.1.jar) · [MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/02a2b2f9082be3aa8719077d22c38584b191221c/fullmod/dist/MobArena-Fabric-0.12.0-alpha.1.mrpack)

## 0.11.0-alpha.5 · 2026-12-16 · 33 位英雄调整、三阶大招、峡谷和符文页

从 `90585d4` 接续。调整 33 位英雄的技能效果、控制频次、回复、成长和冷却。Q/W/E 各五阶，R 在 6、11、16 级分别可学一阶。每级 1 点，满级共 18 点。旧存档按等级校正已学 R。修复周期状态少算末跳和零延迟区域重复命中，限制技能与额外攻击效果拆塔。

根据用户提供的 `5v5.html` 对齐 32 个建筑点和 16 处营地，重新设计墙体、草丛和河道。小地图、远景、分路图与人机同步。复用旧地图前检查整个槽位，遇未知改建停下。巨蛙和岩甲兽改为 01:42 首刷。

王城输入 `/hub runes` 或潜行右击罗盘，查看推荐、保存四套符文并指定默认页。单人电脑补位时，禁用、选人、符文三个阶段不限时。其他对局符文延长至 60 秒。

Java 21 双端编译、目录校验、70 项单元测试、重映射和打包通过。静音隔离双端实测旧图迁移、单人各阶段等待、跨重启默认页、锁定开局及一级技能栏。未逐一实战测完全部英雄，未统计十人对局胜率。沿用本机已有世界，仓库练习场快照无变更。

[操作与实测](acceptance/v11/README.zh-CN.md) · [逐职业改动](acceptance/v11/balance.zh-CN.md) · [成长与冷却](acceptance/v11/alpha5/levels.zh-CN.md) · [地图](acceptance/v11/alpha5/basin.png) · [符文](acceptance/v11/alpha5/lobbyRunes.png) · [交接](agent-handoff.zh-CN.md) · [JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/1e20438e1117fbd1595d26c1768cff71abfcf09f/fullmod/dist/mobarena-0.11.0-alpha.5.jar) · [MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/1e20438e1117fbd1595d26c1768cff71abfcf09f/fullmod/dist/MobArena-Fabric-0.11.0-alpha.5.mrpack)

## 0.11.0-alpha.4 · 2026-12-16 · 符文、战绩与战场视野

从 `5ac2b10` 接续。选人后进入符文页，支持 4 套模板和星标默认。泉水商店有 60 件装备及探隐守卫，首页按英雄、分路、预算和已有装备推荐。Tab 显示双方等级、击杀、阵亡、助攻、基石、装备和可见状态。视野外保留地形与固定建筑，敌方等级和装备沿用上次可见记录。拖动小地图可连续平移，远景点击地面可步行前往。修复贴墙镜头拉近和王城创造飞行。

重做 4 种小兵和 12 种野怪的近远景表现。小兵减速并修正脱战回线，缩短塔和 10 位远程英雄的普攻距离。调整巨蛙、蓝增益及其墙体，旧图先预检后迁移。

Java 21 双端构建、目录校验、36 项单元测试、重映射和打包通过。隔离双端验证了符文跨重启、推荐购买、Tab、墙边镜距、远景移动、旧图升级和创造飞行。未逐一实测全部装备或符文组合，未做真人多人压测。本版沿用本机既有世界，未更新仓库的练习场快照。

[操作与实测](acceptance/v11/README.zh-CN.md) · [数值](acceptance/v11/balance.zh-CN.md) · [交接](agent-handoff.zh-CN.md) · [JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/90585d4322f4a508d16e8e2c76cad46159364341/fullmod/dist/mobarena-0.11.0-alpha.4.jar) · [MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/90585d4322f4a508d16e8e2c76cad46159364341/fullmod/dist/MobArena-Fabric-0.11.0-alpha.4.mrpack)

## 0.11.0-alpha.3 · 2026-12-15 · 查看战场与退出对局

从 `bdcec53` 接续。存活或阵亡均可点击小地图，远景随己方视野显示，缺少视野时遮黑。标出 16 个野怪营地。单人可随时退局，多人按队投降，同队四名真人离线判平。对局顶部显示人机难度，降低防御塔射程，重新调整电脑的后撤、反击和回城。

Java 21 双端编译、目录校验、13 项单元测试与重映射通过。隔离双端验证困难、普通人机房退出，检查视野、角色位置和单位清理。多人表决与掉线规则通过单元测试，尚未完成真人联机验收。移除 109 个旧发行文件，历史版本通过旧提交访问。

[操作与实测](acceptance/v11/README.zh-CN.md) · [数值](acceptance/v11/balance.zh-CN.md) · [交接](agent-handoff.zh-CN.md) · [JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/5ac2b105f9d719225f949e4eb5f4e041cb3ea5a6/fullmod/dist/mobarena-0.11.0-alpha.3.jar) · [MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/5ac2b105f9d719225f949e4eb5f4e041cb3ea5a6/fullmod/dist/MobArena-Fabric-0.11.0-alpha.3.mrpack)

## 0.11.0-alpha.2 · 2026-12-15 · 水晶王城与人机对战

从 `46e175a` 接续。新增王城五座入口、社交组队、16 个训练靶、六段跑酷、局外金币及英雄与皮肤商店。人机模式补齐双方空位，真人先选路和选人，提供三档难度。两方共用北向镜头，阵亡保留队伍视野和装备交易。兵野塔重新平衡，小兵出手前可通过拉开距离或消失在视野外打断，新增单位射程和两套阵营建筑。

双端编译、目录校验、两项单元测试与重映射通过。独立静音双端实测三档人机、蓝红朝向、阵亡交易和复活，记录小兵出手时序。胜负结算通过隔离测试入口触发。真人组队、跑酷全程和完整推基地仍待试玩。

[本版玩法与实测](acceptance/v11/README.zh-CN.md) · [兵线和数值](acceptance/v11/balance.zh-CN.md) · [跨端接续](agent-handoff.zh-CN.md) · [JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.11.0-alpha.2.jar) · [MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.11.0-alpha.2.mrpack)

## 0.11.0-alpha.1 · 2026-12-15 · 裂晶峡谷与全名册重构

从 `8e07c1c` 的 `0.10.0-alpha.8` 接续，保留本地的首批英雄和引擎调整。第 2–5 批 24 位英雄新增 214 段动作、23 个模型扩展以及同步的粒子、光效和网格。33 位英雄拥有推荐分路和副选，调整成长、66 项技能效果及 9 项加成系数。新增 5v5 房间、禁选、原创地图、建筑、兵线、野区、经济、装备、视野与守卫。

双端编译、目录校验和重映射完成。在临时练习世界以一个独立静音客户端进入房间，核对地图复用、禁选、入场、建筑、出兵、关房和返回位置。仍待十人实战、全英雄画面与平衡验收。原练习世界和人工角色未动。

[本版玩法与实测](acceptance/v11/README.zh-CN.md) · [英雄数值](acceptance/v11/balance.zh-CN.md) · [续开发入口](agent-handoff.zh-CN.md) · [JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.11.0-alpha.1.jar) · [MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.11.0-alpha.1.mrpack)

## 0.10.0-alpha.8：P1 Batch 1（6 位人形英雄）1:1 代码与资产实装完成（待实机验收）

更新于 2026-12-01。协议 v8，33 英雄 / 195 技能记录 / 92 状态，Minecraft Java 1.21.11（Java 21，Fabric Loader 0.18.4，Fabric API 0.141.6+1.21.11）。双端编译、`validateCatalog` 与 `remapJar` 已通过（跳过哈希审计与多人性能测试）。

- **本轮候选试玩产物**：[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.10.0-alpha.8.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.10.0-alpha.8.mrpack)
- **Batch 1 实装范围（对照 `T1~T4` 定稿参考图 1:1 落地）**：
  1. **6 套 UV 对齐全亮自发光贴图与升级武器/抱砖模型**（[build_v10_batch1_assets.py](../fullmod/tools/build_v10_batch1_assets.py)）：补齐 `skeleton` / `zombie`（异色双瞳+腐化胸脉）/ `drowned`（深海青纹+三齿全亮三叉戟）/ `zombified_piglin`（琥珀独眼+金链+阔剑熔金裂纹）/ `enderman`（紫品红裂隙眼+胸口裂纹印记+双手裂纹黑曜石影砖 `shadow_block`）/ `pillager`（灾厄旗帜红颅符文+四膛指示灯与第 4 发红弹头）自发光层。
  2. **17 骨多关节骨骼、对标 LOL 四态待机与 60Hz 八向步态**：`MultiJointHumanoidRig`（含 `bakeSkeletonArcher` 上下臂合并对齐肘腕关节）与 `LayeredAnimator` 完整接入 6 位英雄专属姿态——骷髅左手持反曲弓（对标韦鲁斯/艾希）、僵尸废除直臂僵尸手改为猎手屈肘蓄势（对标沃里克）、溺尸三叉戟朝前上方与潮汐滑行步态（对标潘森）、僵尸猪灵单手拖重剑与左臂盘金链（对标德莱厄斯）、末影人 `1.14x` 修长俯身潜行与 W1 双手托举影砖（对标劫）、掠夺者 `35°` Low-Ready 托弩、移动 L3 摇柄换弹与 R 蹲姿架设地面四联礼炮架（对标男枪/烬）。
  3. **39 段 L3/L4 骨骼动画 Clip、施法指示器与被动+QWER 五段特效**（[build_v10_batch1_clips.py](../fullmod/tools/build_v10_batch1_clips.py)）：
     - **01 骷髅**：Q `8m` 折返箭头指示器 + 骨白/幽魂翠绿双螺旋骨镖尾焰；W 六棱肋骨魂盾架弓与瞬发高光回射骨箭；E 骨弓与箭袋魂火缠绕；R `0.6s` 仅白骨碎裂地缝（无外圈圆环）+ 外环向内弯折肋骨刺与中央脊柱尖碑。
     - **02 僵尸**：Q `2.4m` 圆环 + `4m` 破墙箭头 + 腐绿/暗红交叉重爪与噬咬波；W 右掌燃血拍地 -> **正中心垂直破土单只巨型五指死灵骨爪收拢抓握**；E 贴身腐铁骨甲壳；R `6.5m×1.6m` 墓碑与抓地死灵手尸潮波浪。
     - **03 溺尸**：被动有机旋转深海荧光水涡（无生硬外圈）；Q 三叉戟 V 字白沫航迹；W 指示器**水面/潮汐池内 `4m→7m` 实时动态伸长** + 水平螺旋水龙卷；E 深渊暗青免控黑水护盾与绿宝石水珠；R 高举三叉戟头顶暗黑雷云漩涡劈落海晶雷电并最多 3 目标折线弹跳。
     - **04 僵尸猪灵**：被动头顶赤金双剑金币宿怨印记与击杀金币喷泉；Q `80°` 熔金裂甲月牙斩；W 赤目怒嚎音波与头顶赤目战纹；E `10m` 钩索直线指示器 + **左臂甩出 3D 熔金锁链死死捆缚目标向前伸直并拢的双手手腕（`ForcedState.BOUND_HANDS` + 双腕熔金锁铐，绝不捆脚）**；R 移动 L3 上半身 360° 旋风斩循环 + 宿怨目标鲜血回流丝带。
     - **05 末影人**：被动头顶紫品红竖瞳裂隙印记；Q 敌后 **3D 半透明紫晶落点虚影预览** + 竖直紫黑空间裂隙与交叉次元爪斩；W 拔起/投掷 3D 紫脉黑曜石影砖；E **敌方视角 100% 实体真身、己方/友军/观战视角半透明紫晶虚空锚点 + 连接真身细紫空间丝线，且友方零碰撞穿行**；R `7m` 无外圈白线深暗紫末地星空裂隙领域 + 6 座黑曜石断碑与漂浮星尘。
     - **06 掠夺者**：修正服务端 `PillagerRuntime` 与客户端特效使 **Q 飞行途中仅在空中拖曳消散硝烟火星尾流（严禁地面铺导火索线、严禁路径途中爆炸），仅在 `10m` 终点或撞墙处立即爆发 `2.0m` 球形火药烈焰爆炸**（指示器同步为 `10m` 窄直线 + 末端 `2.0m` 圆）；W 左手抛物线投出黄铜烟雾罐炸开暗红黑硝烟幕与头顶灾厄骷髅旗印记；E 真·低姿贴地滑铲拍弹巢与抛壳；R 竖立高大灾厄战旗 + `18m/55°` 烬式重炮射界标尺 + 第 4 发终章金色巨型冲击波柱。
- **下一步推进**：待用户进服实机试玩验收 Batch 1 全部 6 位英雄后，再按同一流程推进 **Batch 2**（猪灵、猪灵蛮兵、铁傀儡、变异巨尸、坚守者、劫掠兽）参考图生成与审阅。

## 0.10.0-alpha.7：60Hz 多关节骨骼底座 + P0 三标杆验收通过 + 剩余 30 英雄参考总册（Batch 1 已出图）

更新于 2026-12-01，已同步推送至 `codex/v7-arena-geometry` 并合入 `main`。协议 v8，33 英雄 / 195 技能记录 / 92 状态，Minecraft Java 1.21.11（Java 21，Fabric Loader 0.18.4，Fabric API 0.141.6+1.21.11）。

- **已交付试玩产物**：[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.10.0-alpha.7.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.10.0-alpha.7.mrpack)
- **架构与参考总册入口**：[0.10.0 总体架构方案](design-bundles/v10-60hz-skeleton-moba/README.zh-CN.md) · [动作衔接与移动姿态补充](design-bundles/v10-60hz-skeleton-moba/motion-supplement/动作衔接与移动姿态设计.md) · [剩余 30 英雄复刻参考总册（含 Batch 1 全部 24 张统一版式超清大图）](design-bundles/v10-60hz-skeleton-moba/p1-hero-references.zh-CN.md)

### 1. 已完成实装并通过用户实机验收的内容（`0.10.0-alpha.1` ~ `alpha.7`）
1. **全引擎分层 60Hz 时钟与运动学底座**：
   - 双端 `16.666ms / tick` 主循环步进（非战斗世界维护按 `tick % 3 == 0` 降频维持 20Hz），实机 60Hz 平均服务端帧时约 `3.2ms`；
   - `EngineClock`、`EnginePhysics` 与 `LivingEntityPhysics60HzMixin` 完成 60Hz 地面干脆急停阻尼及 `WalkAnimationState` 3x 真实地面行程补偿（彻底根治 60Hz 下单 tick 位移缩水导致的“直腿僵硬滑步”）。
2. **纯自研多关节骨骼、L1–L5 分层动画与无缝衔接底座**：
   - 落地 `RigSkeleton`、`MultiJointHumanoidRig`（17 骨人形树）、`LayeredAnimator`（L1~L5 + `BoneMask` + 实时合成骨骼快照 `fromPose` 姿态桥接）、`AnimationClip` / `AnimationClipLibrary` / `AnimationNotify`、`RigSocketRegistry` 与 `DynamicWeaponTrail` 动态武器刀光网格；
   - 完整实现四态待机（放松/警戒/瞄准叠加/收招停稳）、60Hz 八向锁向步态、五项动作出口与 `180ms` 离散预输入缓冲；全名册 23 位近战英雄普通攻击射速减慢重调（告别高频鬼畜挥刀）。
3. **通用持续锁敌普攻与友方假身无碰撞规则**：
   - 近战与远程统一支持点击敌方后**边走位边持续自动攻击**：客户端（俯视角点击与第三人称准星索敌）与服务端统一对齐平面体积边缘半径；修复了重型武器（`feedbackTier: "heavy"`）命中顿帧 `CONTROL_MOVE` 误触发客户端 `BASIC_CANCEL` 自断锁的问题（改为严格按 `ClientControl.allowsAttack()` 判定，仅施放自身技能或受敌方控制时断锁）；
   - **蜘蛛友方假身零碰撞体积**：豁免友方假身与本体、友方玩家及友方召唤物的双向物理推挤，同时友方假身不阻挡友方弹道（含蜘蛛 2 技能蛛丝）与鼠标点击索敌（对敌方单位仍保留正常碰撞与阻挡）。
4. **P0 三位标杆英雄（凋零骷髅、流浪者、蜘蛛）1:1 对照参考图复刻完毕**：
   - **凋零骷髅**（对标 LOL 剑魔）：全亮橙金熔岩自发光层、双手共握护手重剑警戒与沉髋阔步、E 技能指向性冲刺箭头（距离 `+30%`）及持剑朝前突刺、慢速重劈连续自动追砍实机验证通过（[步态与姿势验证](design-bundles/v10-60hz-skeleton-moba/p0-references/vfx-v10-a5-gait-verify.jpg) · [连续多刀验证](design-bundles/v10-60hz-skeleton-moba/p0-references/vfx-v10-a7-melee-lock-verify.jpg)）；
   - **流浪者**（对标现实射箭与 LOL 寒冰）：左手斜挎持寒骨弓与动态拉弦模型、Q 双螺旋环绕尾焰寒矢、W 满级 `200%` 长度 `6s` 不可破坏冰墙、E 留地从尾到头消散冰刺与蓝雪花、R 无外圈六角雪花预警与无底圈粗壮冰柱群；
   - **蜘蛛**：Q 指向性扑杀箭头指示器、8 足 60Hz 交错步态 + L3 移动吐丝/撕咬不锁腿、E 己方专属半透明白壳假身与猩红移形换影残影、假身与友方零碰撞重合实机验证通过（[假身零碰撞验证](design-bundles/v10-60hz-skeleton-moba/p0-references/vfx-v10-a6-decoy-verify.jpg)）。

### 2. 当前推进阶段与下一步工作流（P1 剩余 30 位英雄分 5 批推进）
- **当前所处环节**：严格执行「**先统一出齐参考图放入同一份 MD → 用户逐个审阅微调定稿 → 最终确认后再逐批代码实装与逐批实机测试**」。
- **已完成参考图（Batch 1 · 6 位人形英雄，共 24 张 `1536×1076` 统一版式大图）**：
  - 固化了 `T1~T4` 强约束统一网格模板脚本 [generate_unified_refs.py](design-bundles/v10-60hz-skeleton-moba/p1-references/generate_unified_refs.py)（含顶部标准规格蓝图眉头、强制完整 6 帧 60Hz 连续步态长条、无杂乱侧栏 `3×3` / `2×3` 分镜矩阵）；
  - 已生成并按首轮审阅意见重绘修正 **01 骷髅、02 僵尸、03 溺尸、04 僵尸猪灵（E 索命金链改为捆缚目标伸出合并的双手）、05 末影人（补齐完整 6 帧 60Hz 虚空潜行步态）、06 掠夺者（E 改为低姿贴地滑铲装填、Q 改为沿途尾气仅终点爆炸）**，详见 [p1-hero-references.zh-CN.md](design-bundles/v10-60hz-skeleton-moba/p1-hero-references.zh-CN.md)。
- **待继续事项**：待用户最终确认 Batch 1 参考图后，沿用同一套 `T1~T4` 模板依次补齐 **Batch 2 ~ Batch 5**（其余 24 位英雄）至同一份总册 MD，全部确认后逐批进入代码实装与实机验收。

## 0.10.0 底层重构定案归档（历史立项记录）

已确定下一阶段大重构方案并归档三份原始参考资料包：采用**全引擎分层 60Hz（`16.67ms`，世界壳 `tick % 3 == 0` 降频 20Hz）+ 毫秒驱动 + 纯自研统一多关节骨骼与 L1–L5 分层动画（兼容 Blockbench JSON）**，引擎底座与玩法规则解耦以复用支持未来荣耀战魂/OW/FPS/黎明杀机等多玩法模式。P0 阶段先以 **凋零骷髅、流浪者、蜘蛛** 跑通垂直切片。[最终架构方案与参考资料包](design-bundles/v10-60hz-skeleton-moba/README.zh-CN.md)

## 全名册技能动作与特效打磨 · Fabric 0.9.0-alpha.7

按用户多轮试玩反馈，把 33 位英雄的技能动作、特效、地形影响、部分机制与 HUD 统一打磨，新增技能制作准则 v2.0。协议 v8，33 英雄 / 195 技能记录 / 92 状态。[逐英雄改动、实机截图与验证边界](acceptance/v9/alpha7-full-roster-polish/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.7.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.7.mrpack) · [制作准则](design-bundles/skill-frame-guidelines/vfx-and-frame-timing-guidelines.zh-CN.md)

## 前两页技能四阶段改造 · Fabric 0.9.0-alpha.6

前 16 位英雄使用按招式编写的起手、生效、硬直和可取消尾帧。蜜蜂 R 沿用已通过实机验收的五针版本。[本次范围、工程入口与实机记录](acceptance/v9/two-roster-pages/README.zh-CN.md)

## 蜜蜂尾针、蓄爆和斜向雷阵 · Fabric 0.9.0-alpha.5

蜜蜂 R 的甩尾、毒针扇和蜂巢盾圈按新文档及实机参考重做。两种苦力怕 Q 由服务端处理满蓄和取消，闪电苦力怕 R 的预警、特效与判定共用斜向四臂。[试玩记录与工程入口](acceptance/v9/bee-sting-and-creepers/README.zh-CN.md)

## 八套默认时装重塑 · Fabric 0.9.0-alpha.4

凋零、烈焰人、苦力怕、闪电苦力怕、蠹虫、史莱姆、岩浆怪和熊猫已按新版三视图重建，名册选角与战斗栏读取相应的新头像。[模型原画对照与接续步骤](acceptance/v9/eight-costumes/README.zh-CN.md)

## 俯视地面技能落点 · Fabric 0.9.0-alpha.3

瞄准生物、空地和射程边界使用同一个可施法的地面坐标。可选 Fabric 消息为 `ground_cast_v1`，协议仍为 v8。源代码、复核范围、双端与升级前世界快照见[本次交接](acceptance/v9/ground-aim/README.zh-CN.md)。

## 首页技能特效复验 · Fabric 0.9.0-alpha.2

名册第一页依次为蜜蜂、烈焰人、洞穴蜘蛛、闪电苦力怕、苦力怕、溺尸、远古守卫者、末影龙。末影龙按用户新参考图整形，颈肩、胸腹、翼膜、四肢和尾部随飞行或着地呈现不同姿态。当前源数据入口为 `fullmod/tools/roster_v9.py`。新电脑请检出 `codex/v7-arena-geometry`。[本批修改、截图与验收边界](acceptance/v9/first-page/README.zh-CN.md) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.2.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.2.mrpack) · [升级前保存的世界](../fullmod/checkpoint/manifest.json)。

## 试玩反馈 v9 · Fabric 0.9.0-alpha.1

本轮实现 33 英雄、195 技能记录、91 状态，协议 v8。连续跳砸属于变异巨尸；普通僵尸保留防火尸潮。操作/HUD、全目录特效时长与具象材质、模型比例、共享范围与多项技能规则、旧描述/私有资源清理已接入。详情、实际验证边界和接续命令见 [v9 交接](acceptance/v9/README.zh-CN.md)与 [v9 清单](todo/playtest-feedback-v9.zh-CN.md)。

双端编译、目录校验、重映射通过；纯 Java 几何 38 项和凋零口部矩阵/共同终点 106 项通过。独立服 38 项实际逻辑检查通过，首次客户端检出的 72 处越界旋转已修正并复启，两端原生场景加载正常，骨镖/中央骨柱/龙身有选定 GPU 照片。源码实现与这些选定验证不等于全英雄逐技能 GPU/手感验收。两个升级前保存的世界快照已归档，保留当前人工进度；多人性能免测，不执行哈希审计。

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.1.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.1.mrpack) · [本版验证记录](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.9.0-alpha.1.json) · [世界快照](../fullmod/checkpoint/manifest.json)。源码及产物交付当前开发分支，实际提交/远端以 Git ref 为准。

## Design v8 · Fabric 0.8.0-alpha.1（上一版）

当前接续分支 **`codex/v7-arena-geometry`**，协议升为 **v7**，必须双端同版。新资料已整合为34英雄、199技能记录（145手动/变招）、101状态，主技能ID、独立养成与原九格暂存保持。JSON不是空文件：完整英雄属性/半径/图片及8条变招记录已与全量Markdown交叉读取。用户确认保留5阶，沿4档线性步长外推第5阶。[原稿/JSON/原图](design-bundles/v8/README.md) · [v8实现与未验事项](todo/hero-redesign-v8.zh-CN.md)

全英雄按新稿收束召唤、假身、多段、返冷却、净控、护盾及方向格挡；补真实回程箭、齐射、召唤增益/抽资源、潮水冲刺、追击仇敌、抓取、移动聚焦和权威势能。短前摇在服务器延迟实际释放，资源/冷却只接受一次，后摇不锁WASD；蓄力/引导/已有延时不另等第二段前摇，强控和换职/世界/目录/身体撤销旧请求。免控/魔免/无敌不再自动净化，净控施法例外由真实技能效果共同判断，压制仍禁止。

末影人隐身保留自己和原生队伍友军的半透明外观，敌方玩家失去选中/可见性、敌方怪物清目标并拒绝重锁。龙双态收细头颈、胸腹和肢体，翼展6.246→7.440格，翼膜面积约增加73%，新增随振翼变化的髋/膝/踝/趾姿态。5张新参考板裁为27份256px平面图、补14状态图标；新binding作者显式接20个helper、裁14退休绑定、改42动作，保留武器及手持外观。NativeScene以当前规则重裁全部阶段和真实防护来源，不保留已取消机制的误导特效。

双端编译、目录、重映射通过；529类、54个Mixin配置条目。NativeScene约2.66MB、183组几何，预算检查通过。原服25566、独立25568及两自动客户端实际启动，26项真实实体机制断言通过，有隐身自己/友军/敌方及飞行龙的选定GPU图片。另一次新版骷髅Q服务器输入tick1593520、cast tick1593523、客户端同serial区域，覆盖这一选定前摇场景。全英雄逐技能/逐阶/连招和完整保真审图仍未完成；旧全量技能试玩矩阵没有恢复，多人性能依用户免测决定通过，哈希审计未运行。[实测与限制](acceptance/v8/alpha1/README.zh-CN.md)

临时验证夹具的空命令上下文错误修复后，两自动客户端正常退出0；最终用户服已移除该夹具。VictimB已沿用原25568世界重新入服，保持静音，未被测试/传送/改养成。更新前alpha.8正常写入的主74文件和人工81文件分别备份，已有世界优先，不自动互相覆盖；快照不含保存后实时变化。启动验证使用Loom开发类路径，未另行导入MRPACK安装。

跨电脑先检出上述分支。当前规则入口是 `fullmod/tools/roster_v8.py`；美术顺序见[作者说明](../fullmod/art/README.md)，不要运行旧v6/Paper名册或旧派生作者覆盖v8。保持Java21、Minecraft1.21.11、FabricLoader0.18.4和FabricAPI0.141.6+1.21.11。Windows/macOS启动方式见[模组说明](../fullmod/README.md#开发与验证)。旧HTML图鉴仍是历史快照，不作为v8数值源。

源码、原资料、产物及快照同批交付，实际提交/远端状态以Git ref为准，未声明合入main。[双端JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.8.0-alpha.1.jar) · [客户端MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.8.0-alpha.1.mrpack) · [构建及定向报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.8.0-alpha.1.json) · [世界/角色快照](../fullmod/checkpoint/manifest.json)

## Fabric 0.7.0-alpha.8：尸体、普攻与三种非人形外观

技能倒计时及消耗数字统一缩小至旧版75%；蠹虫采用矿脉断层甲纹、蜜蜂采用花巢蜂后护卫外形；末影龙扩大并重做飞行水平翼、落地折翼与四肢姿势。普攻修复前摇/命中/后摇的动作同步，而非再加一重伤害延迟。尸体为纯客户端无碰撞视觉，怪物短留后沉降，玩家至真正复活清理。怪物死亡取消物品掉落，保留原生经验球及角色成长奖励，玩家掉落不变。

双端编译、目录校验及重映射通过，34英雄/210技能/92状态保持，新增尸体可选通道不改变协议v6。怪物保留40tick后沉降24tick，玩家等真正复活再移除；模型/装备冻结、预算有界、不加入世界实体，资源重载保留授权种子重建。两服与两自动客户端实际启动成功，已验证猪尸体消失、无物品掉落且出现原生经验球；骷髅/僵尸玩家尸体保留正确英雄外观，复活后清理，合法测试角色资源重载后仍保留。一次普通攻击有实际拉弓/收弓截图和目标扣血；不外推逐tick判定或全34英雄阶段验收。蜂后、矿脉虫与飞行黑龙有选定GPU照片；落地龙和完整动作对照仍未验，未恢复技能试玩。

原服及人工25568副本更新前均保存并正常退出0，独立74/69文件快照由alpha.7写入，恢复已有世界优先；补新单世界快照恢复的重复目录修正，并以隔离目录验证直达level.dat与既有进度保护。自动角色退出0后恢复人工VictimB试玩窗口，全程静音；不回滚人工角色。源码/产物/快照发布在v7分支，具体ref以Git为准。

按用户最新要求停止哈希/严格摘要检查，本轮产物与快照不生成摘要；此前报告保留历史含义。技能试玩和召唤专项仍暂停，多人性能不再实测。[定向记录与照片](acceptance/v7/alpha8/README.zh-CN.md) · [双端JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.8.jar) · [客户端MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.8.mrpack)

## 2026-11-28 验收范围调整

**最新：用户要求技能试玩先停止，后续可能重制技能。** 已停止所有技能自动试玩、自动施法、召唤专项和全技能回归安排；未收到实机go的召唤专项保持NOT_RUN。现有代码/产物保留，未验项目不补成通过，等待后续技能设计。非施法的模型和镜头检查分开记录。

用户明确要求“多人性能测试先不需要了，当作通过”。v6/v7多人性能项按用户验收决定通过，本轮不再执行多人持续负载、高延迟与FPS/TPS性能测试。该决定不是实测通过，不补写测量结果；已取得的历史数据保留原适用范围。技能相关实机安排服从上方最新暂停要求，模型/镜头等非施法检查单独记录。

## Fabric 0.7.0-alpha.7

alpha.6本地检查点为 `c3b1e01`。非施法实测已验证左右8方向的实际位移、本地/远端body与head朝向、停步，以及俯视42°→原FOV70°→42°→70°的11个选定场景，8张原生GPU图经独立审图；完整转身动画、控制/位移组合等不外推。原报告因第三账号出现非fixture手动输入、养成变化而保留恢复失败状态，没有把用户更改回滚或把总报告涂成通过。

同一测试发现本人Moba显示Steve、旁观者却是正确英雄，实测self外观表缺自身记录。alpha.7只在原生PlayerLoaded处理返回后，按当前连接/身体/世界/目录版本一次回放自身及授权可见外观，保留客户端世界清理、衣柜和旧Wire字节。本机真实字节码证明该通知晚于AFTER_CLIENT_WORLD_CHANGE；具体早到丢失时序没有额外包追踪证明，不编造单一旧根因。

双端编译、目录、重映射和发行审计通过：6224资源、493类、47Mixin、1029份派生美术。JAR 30,168,597字节，SHA-256 `00b675498cf469efc74b6edc81228595ee10a7eabd62fc465bb7b03995bd456e`；MRPACK 28,631,584字节，SHA-256 `b77a3ae40ef45ca8b6f8b2b9ec58c9d21470104b721a4c4aa9f1c0350701869c`。原服及25568副本均已保存、正常退出0并备份后重开；人工试玩客户端已重新入服，未继续自动技能测试。本人外观的额外GPU复核与召唤实际行为仍未验，按用户暂停边界保留。

主世界74文件及人工试玩副本69文件的独立快照进入[checkpoint索引](../fullmod/checkpoint/manifest.json)，均由alpha.6正常保存，不自动合并覆盖。人工账号VictimB目前不得被测试runner操纵，原服角色进度另行保留。当前副本客户端加入可选开发窗口标识，以区分自动测试与用户窗口；该临时fixture不属于发行模组。

[双端JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.7.jar) · [客户端MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.7.mrpack) · [发行静态校验](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.7.0-alpha.7.json)

## Fabric 0.7.0-alpha.6

当前分支 `codex/v7-arena-geometry`，34英雄、210技能记录、92状态，协议v6。资源、完整时装作者、定向武器/派生美术严格检查通过；双端强制重新编译、目录、重映射及发行审计通过：6224资源、492类、47个Mixin、1029份派生美术。JAR 30,166,301字节，SHA-256 `685f9c041220990890e927d2510d37423b7bb17d6affa2201f88a93594f1173c`；MRPACK 28,629,342字节，SHA-256 `6426b3fd1feb5476940a9c8e8ec38f832a894f3d265398372d5965daf6d12e6f`。Git提交/推送状态以实际ref为准。

- 俯视WASD按画面方向移动并转身，停步保留朝向；静止出手仍可面向光标。保留左右侧镜头，默认俯角56°、独立FOV42°，一次迁移旧默认45°，不改全局Options视场。主试玩窗口已实际读到56°/42°、原全局70°和18级猪灵蛮兵；左右行走/远端姿态和退出回退继续由隔离账号验证。
- 蠹虫完整骨图绕脚底放大2.5倍，视觉约1.583×1.459×2.919格，墙面纠偏和裁剪共用额度；竞技三半径与原生方块碰撞独立。按旧版真实三视图缺口补各波怪物的烟、核心、网丝、石刺、兔眼、链与竹席，13位保留人形及两套坐骑改模，修帽双转、骑姿小腿和视觉裁剪，凋灵骷髅换成长橙芯巨刃。
- 召唤物站桩根因为NoAI连原生travel也禁用。保留NoAI安全边界，由受控、碰撞约束的移动执行追击/跳步/飞行；玩家优先于敌对怪物，同类再比较主人印记和距离。当前9个战斗召唤与6个零伤假身保持各自设计；补控制/生命周期及原生额外伤害、毁叶和分裂隔离。210项受控断言及14源码契约通过，实际移动、攻击和敌我规则仍须游戏验证。

本机原服与隔离服已实际启动，主客户端已入服，均静音。更新前正常保存、双端退出0并备份74文件，最新[世界/角色快照](../fullmod/checkpoint/manifest.json)由alpha.5写入，可供新电脑恢复，已有世界优先；不是之后的实时存档。全量模型、技能阶段、数值/多来源及其余生命周期实测继续，不能由本批编译或旧图片外推。多人性能依上方用户决定已通过、未实测，不再安排。

生成中曾遇旧模型保护护栏，正确顺序为定向武器作者先写18个明确模型，再运行派生作者；护栏保留。其后一次测试误写派生JSON已停止并恢复对应武器，最终重新执行canonical生成、完整严格检查和全部Gradle任务，发行审计逐资源核对JAR与源文件一致。首次构建不作为交付依据，使用最终重构建产物。

[双端JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.6.jar) · [客户端MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.6.mrpack) · [发行静态校验](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.7.0-alpha.6.json) · [美术作者顺序](../fullmod/art/README.md) · [工程/实机分账TODO](todo/hero-redesign-v7.zh-CN.md)

## Fabric 0.7.0-alpha.5

当前开发分支为 `codex/v7-arena-geometry`，保持34英雄、210技能记录、92状态和协议v6。alpha.3源码与产物已在提交 `9be8211` 推送；alpha.4为本机中间候选，没有独立发布。alpha.5已生成资源、通过双端编译、目录校验、重映射和发行静态检查，并在本机服务端与隔离客户端启动；源码、同版JAR/MRPACK及交接通过提交 `ecff569` 推送。

本批按真实GPU三视图发现的差异修正模型：掠夺者低持弩的朝向、后罩/衣摆/旗印；蜜蜂头胸连接；烈焰人半透明上升烟柱与实体白金核心；洞穴蜘蛛透明毒囊、内核与外置网丝；闪电苦力怕分层电弧；鸡骑士外露围巾与下垂尾羽；苦力怕引线火焰/白烟；远古守卫者凸面眼球与前腹水草。共享时装作者与客户端增加按材质、骨骼子树分配的透明/局部发光通道，每个立方体只绘制到一个通道，不把整个英雄设为满亮。这些修正仍需alpha.5画面对照。

真实重连调查另发现同一账号重连后旧输入序号残留：新连接的首个序号1到达服务器，但被旧序号拒绝。alpha.5按实际网络连接handler身份绑定序号，并在断线、停服和每20tick轻量清理失效owner；同连接复活/换世界保持序号，旧连接清理不能删除新owner。76项定向检查通过。独立测试服已实际验证：首次连接序号1升阶，Q从0到1、技能点从1到0；正常退出且进程返回0，保持同一UUID重连后新首包序号1被接受，League状态切换生效且Q1进度保留。该结论不外推死亡复活、目录重载或所有技能命中。

静态发行检查通过：6224资源、489类、45个Mixin、1011份派生美术JSON。完整时装作者、选择性v7作者及派生美术清单在锁定环境下均严格通过。双端JAR为28,675,469字节，SHA-256 `7c3edb1ae7c8e9524b1c96e37893a3ee70a521a03aa6cfdfe62bb2f23d23ed57`；MRPACK为27,138,240字节，SHA-256 `f4353715af9d1e20f7fab9c03a31266b9ac8fef6974bac8abfc87da9638ef42e`。

此前alpha.3实机已补得屋顶石块与树冠GPU遮罩、三端烟幕/私有标记等选定场景证据；alpha.4固定三视图程序26/34通过，另外8项因实际暂停界面未完成摄影，不能判为模型通过或失败。程序取景成功也不等于1:1美术验收。全英雄逐阶、形变/VFX、私有状态和生命周期仍继续；多人性能按上方用户决定验收通过、未实测。

[双端JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.5.jar) · [客户端MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.5.mrpack) · [发行静态校验](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.7.0-alpha.5.json) · [工程/实机分账TODO](todo/hero-redesign-v7.zh-CN.md)

## Fabric 0.7.0-alpha.3

2026-11-28，继续在 `codex/v7-arena-geometry` 完成剩余工程与真实验收。目录保持34英雄、210技能记录、92状态和协议v6。alpha.2实机暴露的屋顶RenderPass缓冲上传错误已修复：资源上传提前至相机解析阶段，地形绘制只绑定已准备的切片，失败时同帧恢复实体碰撞镜头。

本批另补齐虫蛛真实墙面法线90°贴壁/离壁、三骑手50ms历史跟随、状态条悬停说明、掠夺者五种独立256px状态图标，以及保留本次鼠标选中身份的可选TargetCast通道。末影人瞬击的落脚与后置射程、恶魂远距收益和客户端互推接管均对齐现有平面判定。旧Input/CastIntent字节保持兼容。

双端编译、目录校验、重映射和发行审计通过：6224资源、488类、45个Mixin、1011份派生美术JSON。19项TargetCast公开API/codec检查通过。Pillow13.0.0隔离环境下完整时装、v7选择性作者和美术清单严格复现；此前差异定位于Pillow12.2.0的两处BOX重采样，原图片和模型未改写，作者环境已锁定。

alpha.2已取得弹仓普攻、E余弹0–4、R四炮/收炮/拒绝普攻、Q撞墙、实体墙位移、相机状态代理和资源重载的选定程序证据；烟幕用例受天然怪物击退干扰，屋顶用例发现上述实际GPU错误，均保留失败记录。旧结果不验收alpha.3；当前正用重启后的三个隔离账号复测，并继续全英雄逐阶、原图、生命周期和性能验收。游戏保持静音，原世界与角色进度已保存并另备份。不同显卡需要真实其他设备，不能用本机限帧替代。

[双端JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.3.jar) · [客户端MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.3.mrpack) · [发行静态校验](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.7.0-alpha.3.json) · [工程/实机分账TODO](todo/hero-redesign-v7.zh-CN.md)

## Fabric 0.7.0-alpha.2

v7 完整开发批次位于 `codex/v7-arena-geometry`。当前目录为 34 英雄、210 技能记录、92 状态，Minecraft Java 1.21.11、Java 21、Fabric 协议 v6。实现快照已包括 P0–P7 的主要源码和资源；实际游戏验收仍在进行。[工程映射](todo/fabric-v7-mapping.zh-CN.md) · [待办](todo/hero-redesign-v7.zh-CN.md)

- 掠夺者完整弹仓、换弹、固定射速转化、三矢与终章、Q 火药轨、烟幕、补弹硬甲和手动四炮已接入。弹仓与烟幕按真实状态同步；凶兆仅向施加者投影，其他单位保留自己的减益提示。
- 19 位怪物采用原生多骨骼模型，另含栖落龙与新增掠夺者。113 张怪物技能图标为 256×256，来自 97 个已固定来源裁切。模型外观与三套战斗半径独立。
- v7 原稿的基础属性、明确技能差异与八种悬浮高度已回填。34 英雄映射七类动作适配，确认命中、护盾、控制、收益与碰撞驱动局部反馈。30 种来源护盾样式覆盖友方受盾。
- 客户端屋顶与树冠采用本地地形管线遮罩，实体墙保留相机碰撞。淡化核心内的光标投射跳过已核实的屋顶方块。每帧上限 128 个遮挡方块，世界方块保持真实。
- 当前双端编译、目录校验、作者复现与 JAR/MRPACK 发行审计通过。原生场景 3.68 MB，最大 870 面/层、1374 面/阶段，均在既定预算内。旧时装完整作者检查的 JPEG 严格复现缺口仍保留在历史记录中。

已进行新版入服与单窗口原生输入检查，当前继续三客户端状态、渲染、隐私、资源重载与性能验收。`target/fabric-v7-acceptance/` 保存世界备份、实际日志和本机临时测试模组，临时模组使用开发环境公开接口。[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.2.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.2.mrpack) · [发行校验](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.7.0-alpha.2.json)

## Fabric 0.7.0-alpha.1 · v7 战斗判定首批

v7 开发分支为 `codex/v7-arena-geometry`，以 `main` 的 0.6.0-beta.10 为基线。候选包运行于 Minecraft Java 1.21.11、Java 21、Fabric，包含 33 职业、205 技能记录、87 状态。换机接续见 [v7 待办与已定规则](todo/hero-redesign-v7.zh-CN.md)。[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.1.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.1.mrpack) · [SHA-256](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/SHA256SUMS) · [静态校验报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.7.0-alpha.1.json)

- **P0 战斗视图与规则** 已给 33 位现有职业配置受击、鼠标选定和单位互推三套半径，模型缩放独立。普攻使用边缘距离，点人技能使用中心距离，弹道和扫击使用受击圆，地面圆形区域默认使用脚底中心。同步只向观战视线和跟踪范围内的客户端发送可见单位的战斗数据。
- **P0 楼层与通行** 暂以脚下支撑面的高度划分战斗层，允许 1.25 格的高度差，连续腾空时延用起跳层。墙、门、台阶和投射物地形规则仍走原版方块形状。外部技能可显式启用跨层判定。支持用已定义的形态状态覆盖半径，基础职业表暂未为具体形态启用覆盖。[数据包字段](datapack-fabric.zh-CN.md#v7-竞技场半径和楼层)
- **P1 掠夺者** 已记录五阶规则、架炮与收炮输入、第四发暴击约定，补齐候选数值、四格弹仓规则和六张原稿裁切的 128×128 图标。英雄尚未进入 33 人默认名单。技能结算、资源面板、模型、动作和特效仍需接线。
- **验证范围** Java 21 双端编译、目录引用、原生场景、资料包及 JAR/MRPACK 静态校验通过。25 项独立 Java 几何用例通过。仍需在 Minecraft 中验证上下层与楼梯、多人互推手感、鼠标遮挡与重叠、各职业有效射程及实体密集时的性能。

## 2026-11-27 TPS双方案Context

新增[高频战斗双方案参考归档](context/tps-dual-scheme/README.md)，状态 **`CONTEXT_ONLY`：仅供参考、未采纳、未验证、暂不列入待办**。两份原稿分别讨论全引擎60Hz，以及保留世界20TPS并独立运行64Hz（原稿提出可配60/64/128Hz）战斗子系统，不选择路线、不转成v7批次或M1–M4工作项。

原附件 `mc_for_honor_combat_design.zip` 保留原始字节（1,016,332字节，SHA-256 `3215cdb8408633c7ae04e7cfbb6ff870ee9066cf42ecb7af208706af9040223d`），另提供2份Markdown、6张PNG与6份PUML的可读展开视图及[校验清单](context/tps-dual-scheme/SHA256SUMS)。README与AGENTS均明确context边界，现有 `docs/todo/` 不修改。

本次仅归档与补充阅读入口，不改 `fullmod/` 源码、配置、版本、HTML、JAR/MRPACK或原有20Hz战斗裁定，不运行原稿代码/命令、不编译、不跑单测、不启动Minecraft或部署。原稿的版本选型、性能/硬件/带宽结论仍是设计输入，没有本版实机验证。

## 2026-11-27发布记录

最终合入与换机接续分支为 **`main`**，不使用 `master`。本次使用隔离发布工作区 `/Users/bytedance/Documents/ChatGPT/mob-arena-publish-v7-20261127-ixL5Lx`；原始实现工作区 `/Users/bytedance/Documents/ChatGPT/mob-arena-v6-preview-20261127-e9eF9m` 与本地改动保留。实现来源为 `codex/fabric-v6-preview` 的 `ba2d4d14669250d7f3fbb1579f5ad20c4ca31801` 及其后 beta.9/beta.10 改动。

以下两个 PR 均已核对为 `base: main`、`state: closed`、`merged: true`：

| 交付批次 | PR与分支 | 已核实提交 |
| --- | --- | --- |
| v6基线、beta.9/beta.10完整源码、产物与进度 | [PR #6](https://github.com/SmileSlight/minecraft-mob-arena/pull/6)，`codex/publish-beta10-20261127` | PR head `96dcef12e041236e1c1836f393d07cf9ce079e71`；merge `61e3fce0b4a984c3d70dc2f82252fcc2d268c70e`，北京时间18:25:35合入。 |
| v7原稿、原图、五个资料包与TODO | [PR #7](https://github.com/SmileSlight/minecraft-mob-arena/pull/7)，`codex/archive-v7-20261127` | PR head `c089bb1bd3458c959e919df9f8556c8e2e9e5fa6`；merge `19994c5d0fb65e6af8a95074304a2fd7cfc61017`，北京时间18:42:10合入。 |

PR #6 的完整 tree 为 `65750f202bfa58ce750958b8670f2b4ae40afdd9`；PR #7 合并 tree 为 `7d9d7029c32c2f6b1345e92b79e7eb24ea56f196`，与最终归档分支一致。资料合并时远端 `main`、隔离工作区 `HEAD` 与 `origin/main` 均为 `19994c5d0fb65e6af8a95074304a2fd7cfc61017`，工作区干净。这是**功能与资料的交付快照**，后续状态文档或开发提交会改变主干HEAD；新电脑仍须查询实际远端SHA。

当前版本仍为 **0.6.0-beta.10 / 协议v6，33职业、205技能记录、87状态**。JAR、MRPACK、SHA256SUMS与验证报告通过仓库 `fullmod/dist/` 交付，本次没有新建GitHub Release或标签。下方的构建、资源及归档记录保留对应版本快照，不从静态报告的 `publication: not_evaluated_by_static_audit` 推断 Git 状态。

### v7五批归档已完成

三份原稿与关联资料共 **87份原始文件、13,187,378字节**：3份Markdown、76张怪物JPEG、4张掠夺者JPEG、2张架构/时序PNG与2份PUML，82个图片引用闭合，原始字节与旧来源索引保留。五个ZIP共 **13,206,126字节**，采用固定时间戳与无压缩存储；清单记录每个原始文件和分包的哈希。[分包索引](design-bundles/v7/README.md) · [完整清单](design-bundles/v7/manifest.json) · [开发TODO](todo/hero-redesign-v7.zh-CN.md)

五批按“原稿/掠夺者/手感 → 怪物模型 → 形变 → 图标 → 技能VFX/索引”提交，依次为 `50f939c6f70383dcdd86a53f13a62f1e0a665065`、`026353fafe3378cb4124ec7d6ec050b89bd648fd`、`e39ddc030e07b48de535d7d8892727f35a0e1922`、`667848bc621535a20efb6118f7df62fe74767ded`、`c089bb1bd3458c959e919df9f8556c8e2e9e5fa6`，全部随PR #7合入。归档差异为97个新增文件，未修改 `fullmod/src/`、`build.gradle`、`fullmod/dist/` 或HTML；`package_v7_design.py --check`与分包SHA校验通过。

**归档完成不等于实现完成。** 第34英雄 `pillager`、19位非人形/骑鸡重制、三半径、新战斗手感及1:1原图还原均未开始实施，TODO的P0–P7保持未完成。先定稿碰撞边界、掠夺者四阶/现行五阶、R逐发与取消输入、反馈参数与权威玩法分离，再按批次开发。

### 验证与未执行项

已核对源码/产物与资料的Git对象、提交父链、完整tree、PR合入和远端ref；beta.10产物SHA保持不变。发布没有新增技能数值、模型、HTML或v7运行时代码。未跑单测、重编根Maven、启动Minecraft、设置EULA或部署；Shader/Mixin、逐技能图片保真、三端隐私、资源/地形UI、音效手感与FPS/TPS仍需实机验收。已知骷髅作者严格像素复现缺口继续保留，不用容差或重画资源掩盖。

## Fabric 0.6.0-beta.10

更新日期 **2026-11-27**。原始实现分支 `codex/skill-vfx-fidelity-20261127`，基于 `codex/fabric-v6-preview` 的 `ba2d4d14669250d7f3fbb1579f5ad20c4ca31801`；目标 Minecraft Java **1.21.11**、Java **21**、协议 **v6**。本节记录实现时的本地快照，覆盖 beta.9 之上的逐技能特效与展示扩展；旧实机记录不覆盖本批，实际交付以最新发布章节为准。

- 全 33 英雄、205 条技能记录接入显式原生 GPU 场景，覆盖前摇、预警、释放、弹道、持续区域和命中六阶段，共 192 种完整阶段几何。87 个状态、六类护盾、七类真实物件及 23 个语义视觉键均有绑定；不是按技能槽套同一模型。本批不改技能数值、人形时装或 HTML。
- 特效读取实际区域中心、朝向、路径切线、蓄力、拖线与确认目标；修正回程方向、目标链、消费 Buff、多个命中落点及重复镜头反馈。帧预算最多 8192 面，状态优先 2048 面、真实物件预留 512 面，耗尽后停止顶点运算；不创建 Display 或高频位置广播。
- 职业资源由 `HeroResourceView` 投影服务器实际状态：热量三段、金粒五档、蛮角冲势、骑兵势能副条、太极劲、疾羽风行、寒霜息、巨躯狂化和裂纹铁躯；怒气补阈值刻度。主条/副条/离散槽均有悬停说明。恢复与衰减读取真实运行时函数，0级或被动停用不假显示积势；鸡骑士只统计自己的召唤鸡，苦力怕50仅为灰色参考刻度、85仍是当前实际强化阈值。
- 所有符合敌方活跃 `mark/debuff`、`maxStacks > 1` 的状态自动接入施加者私有圈环、头标与计数，不依赖英雄白名单。`private_marks_v1` 只发本人连接，依据真实来源租约求层数/时间；受术者自己的 Debuff UI 保留实际层数和剩余时间。可叠层图标从1层就显示角标，绘于饼图遮罩之后，超过99层显示99+而悬停保留精确值；简版、详细HUD和背包共用绘制。`mark` 与 `debuff` 均按负面状态着色，修正声纹/凋印误作增益色。净化、死亡、换职、世界切换与重载撤销；暂未生成目标最多保留200 tick，临时不可见只隐藏有效授权。原生与旧模型回退路径共用隐私限制。
- 临时地形通过 `terrain_scene_v1` 同步实际成功放置且仍有效的 `ArenaFields.CELLS`。海晶墙、冰墙、竹墙的单元光缝随实际生成、改块、拆除、到期及观察者进入/离开更新；不扫描天然同材质方块，不用完整蓝图冒充成功地形。区域治疗光环仍独立遵守原技能规则。

离线定向 `compileJava compileClientJava validateCatalog remapJar -x test` 通过，状态角标修正后的最后一次构建 **17秒，8个任务（4个执行、4个缓存）**；未构建根 Maven/Paper。目录校验为33职业、205技能记录、87状态，15个函数、6个方块标签、9类对象效果引用；同步预算 **294590/524288 字符、338193/768000 UTF-8字节**。隔离加载编译后的 `NativeSceneSchema` 严格接受当前清单，未加载或启动 Minecraft。

名册、原生场景生成器、177张技能图标、89张状态图标和旧技能模型只读校验通过。旧六盾一个旋转原点存在双精度末位差，校验器只接受烘焙后完全相同的 float32 原点；未改模型资源。软件预览校验通过：**33张英雄联系表 + 1张六盾联系表、213行条件分支**，全部标为 `SOFTWARE / AUTHOR SPACE / NOT IN-GAME`。场景源SHA-256 `d1d281a6e3819bab53baaf6a8662a3fe2cc2c67b103185270309ec82ae5a1126`；预览manifest SHA-256 `ff4dd718ba61e50e1d1e302eb6ca6ea0d68ce80fd31e8ce4883ede5edf62d200`。

**保留的作者复现缺口：** `hero_costumes.py --check` 的骷髅材质严格比较未通过；模型与肖像相同，但当前Pillow12.2.0/libjpeg-turbo3.1.4.1环境下8296个像素、9592个通道差1。具体原因未经原生成环境证明，不添加容差或覆盖原PNG，不能把该项写为通过。HTML保留既有beta.8版本，因此全文件版本检查不一致；直接解析比较确认33英雄/205技能与87状态载荷完全相同，未同步网页或添加模型演示。

JAR/MRPACK 已导出。归档校验通过：**6010份源资源、385个Java21类、37个注册Mixin、863份派生美术输出**，CRC和内嵌JAR逐字节一致；**44件新旧产物SHA-256全部通过**。当前JAR **13571137字节**，SHA-256 `d10c177f8d898b1568d5657d4eebede91d85533a7be94d4ede6b9a0ae55346f0`；MRPACK **12096885字节**，SHA-256 `59b02b0b3d55846aa8c721570c05414b83e37566a879b2f919c4196c2524a02a`。

未跑单测、Minecraft双端/服务器、设置EULA或部署。逐技能图片保真、Shader/Mixin实际应用、施加者/受术者/旁观者三端隐私、地形租约、资源条实机和FPS/TPS仍待验收；软件预览与资源检查不替代这些证据。历史Paper商店/工坊、技能复制、死亡续战/复活及战争迷雾等灵感项不属于本批VFX实施清单。

本节为实现时的本地快照；源码、文档和产物已随PR #6合入，具体交付状态以[最新发布章节](#2026-11-27发布记录)为准，不将此历史记录作为当前未推送或已合入断言。本批交接与待实机事项见[详细交接](skill-vfx-runtime.zh-CN.md)和[v6清单](todo/hero-redesign-v6.zh-CN.md)。

[双端JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.10.jar) · [客户端MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.10.mrpack) · [静态归档报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.6.0-beta.10.json) · [软件预览生成脚本](../fullmod/art/preview_native_scenes.py) · [逐技能覆盖](skill-vfx-coverage.zh-CN.md)

## Fabric 0.6.0-beta.9

更新日期 **2026-11-27**。本地功能分支 `codex/detailed-hud-inventory-20261127` 基于 `codex/fabric-v6-preview` 的 `ba2d4d14669250d7f3fbb1579f5ad20c4ca31801`，协议继续使用 v6。

- 详细 HUD 隐藏 MobArena 在物品栏上方的动作栏白字，背包状态切换与管理员道具提示也纳入同一语义过滤。从简版切到详细版时，尚未到期的 MobArena 提示同样不再绘制。简版、原版和其他模组消息保留；资源不足与未学习技能继续使用资源槽/锁图标反馈。
- 详细 HUD 开启时，M 打开/关闭生存或创造个人背包；关闭详细 HUD 后恢复默认控制的原版背包键或 League 的 C，不改用户全局键位、不接管聊天/其他界面。M 背包手势单独持有按下/松开状态，不抢走简版自定义 M 战斗热键的松键事件。原版背包键的屏蔽不影响 League 的 E 召唤师技能。
- 快捷栏第 8 格训练徽记、第 9 格调试退出在个人背包可空光标左右单击，创造模式限 Inventory 页。和持物右键共用 `ControlItemActions`，不新增直接升级行为；训练徽记仍打开训练界面。Shift、交换、丢弃、克隆等继续保护固定道具，训练/退出仍保留服务端 OP 校验。

最终离线定向 `compileJava compileClientJava validateCatalog remapJar -x test` 通过，最后一次构建 7 秒、8 个任务（4 个执行、4 个缓存）；M 手势修正后的客户端编译已在前一轮 14 秒构建中通过。目录为 33 职业、205 技能记录、87 状态，15 个函数、6 个方块标签、9 类对象引用闭合；同步预算为 294590/524288 字符、338193/768000 UTF-8 字节。未构建根 Maven/Paper 工程。

JAR/MRPACK 已导出。归档检查通过：6009 份源资源逐字节匹配、351 个 Java 21 类、37 个注册 Mixin、863 份派生美术校验，CRC 与内嵌 JAR 一致；42 件新旧 JAR/MRPACK 的 SHA-256 全部通过。JAR 为 13178480 字节，SHA-256 `9590d1dcac566b39aa4a2c2cc74a57eae102297139c02fdef402ddf5491d8b4c`；MRPACK 为 11710874 字节，SHA-256 `36025b674c688e8ae3053457b6bb42ddaf05df707078d30196d1b07bf1c7ba3e`。归档脚本新增 Windows 反斜杠路径兼容，保留实际文件、资源目录边界和哈希检查；没有重写美术清单或资源。

未运行单测、Minecraft 客户端/服务器、接受 EULA 或部署。M 键开关、简版自定义热键松手、详细/简版提示切换、个人/创造背包点击与多人交互仍需实机验收，类和 Mixin 注册检查不能代替实际注入或游戏表现。

本批未调整英雄配置、技能、图标、时装或 HTML。实现时源码与产物仅在本地；此后已随 [PR #6](https://github.com/SmileSlight/minecraft-mob-arena/pull/6) 一并合入 `main`，见[最新发布记录](#2026-11-27发布记录)。下方 beta.8 的实机记录只覆盖其对应版本，不代表本次 M 键、背包点击或提示过滤的实机验收。

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.9.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.9.mrpack) · [静态归档报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.6.0-beta.9.json) · [玩家操作说明](../fullmod/README.md#背包设置与详细面板)

## Fabric 0.6.0-beta.8

- 俯视镜头锁定时，Ctrl 加滚轮向上拉近、向下拉远，范围为 6–24 格并平滑过渡。解锁镜头、背包界面和不按 Ctrl 的滚轮仍按各自的操作规则处理。
- 俯视时将光标放在有效敌对玩家或怪物上，左键和右键均可指定一次普攻。命中采用碰撞箱、攻击距离和视线判定。远程锁定弹道在最大飞行距离内跟随指定目标，能被地形、其他合法碰撞目标和格挡截住。普通右键点空地沿光标方向按原机制出手。
- 俯视模式数字键短按仍可使用已开启的技能自动瞄准，长按时显示私人范围预览并在松开时手动施放。右键取消本次预览，Ctrl 加数字继续加点。
- 33 个职业已接入 v6 战斗配置。本批接入坚守者、蜜蜂、烈焰人、洞穴蜘蛛、闪电苦力怕、鸡骑士、溺尸、末影人、变异巨尸、熊猫、猪灵、劫掠兽、史莱姆和蜘蛛，覆盖声纹、团队治疗被动、过热、连锁、召唤层数、潮汐、变招和移动终点等规则。
- 33 个职业有 34 套人形时装及肖像，共用玩家碰撞规则。加入马、蛛、鸡三套坐骑网格、独立步态和施法中的部件动作。全名册 2D 技能图标继续由界面使用。3D 效果分别随弹道、命中、地面区域和单位状态触发，六类盾有各自的轮廓与色标。

本机静音 Fabric 双端验证了缩放限制、原生 WASD、左右键普攻、弹道跟随和墙体阻挡。双客户端验证敌方玩家命中、同队拒绝、蜜蜂治疗护盾与被动。轮换 14 个本批职业，在满足目标和资源条件时，56 个主技能全部成功进入施法。33 个职业的人形前后视图、三套坐骑和末影龙双形态通过客户端显示抽查。立体特效已检查资源引用及关键技能时序。全量逐阶数值、全部技能动画细节及不同显卡的性能仍待进一步验收。

在仓库根目录运行 `py fullmod/tools/roster_v6.py --check`、`py fullmod/art/hero_costumes.py --check`、`py fullmod/art/v6_skill_effects.py --check`、`py fullmod/art/status_icons.py --check` 和 `node fullmod/tools/build_hero_guide.mjs --check`。构建、启动和导出方式见 [Fabric 启动与构建](../fullmod/README.md)。

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.8.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.8.mrpack) · [产物校验报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.6.0-beta.8.json)

## Fabric 0.6.0-beta.7

俯视战斗恢复原生 WASD 移动，方向与当前画面一致。1–4 分别释放原 Q/W/E/R 四个技能，Ctrl 加数字加点，Q/E 调用两个召唤师技能，R/T/F/G/V/B 从左到右对应两排装备位。详细 HUD 在空装备槽显示按键。右键朝光标普攻一次。主背包第一排从右数第三格切换侧向，默认左侧，也可选右侧。

静音双端实测核对了左右侧镜头下的移动、原生按键按下与松开、禁锢结束后继续移动、按住右键只命中一次，以及技能和全部装备按键的指令编号。装备与召唤师技能使用隔离测试提供者核对，默认试玩服显示占位。

双端协议升级到 v6。[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.7.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.7.mrpack)

## Fabric 0.6.0-beta.6

类 LoL 控制使用右键点地移动、右键点敌人普攻一次。按 A 后左键才下达一次攻击移动，普通左键没有世界指令，S 取消移动和未出手的普攻。追击或拉弓后马上右键点地面，可以覆盖攻击指令。背包自动瞄准只用于技能。

静音实机检查了技能自动瞄准开关两种状态下的点地移动、同一服务端 tick 内攻击后改走、S 停止、按 A 松开再左键和追近约 15 格外的敌人。走进射程后，服务端校正残余移动时仍保持本次普攻。

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.6.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.6.mrpack)

## Fabric 0.6.0-beta.5

详细面板尝试施放未加点的主动技能时，对应技能的锁图标闪烁一下，取代动作栏文字。简版沿用文字提示。

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.5.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.5.mrpack)

## Fabric 0.6.0-beta.4

骷髅射手的持弓臂增加独立肘关节。第三人称待机时曲肘，拉弓时伸臂，握把随手掌定位。上下弓梢的连线在左右持弓、拉弓和放箭时始终与持弓前臂成直角。对 262,269 组肩部旋转和肘部姿态核对了法向点积。

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.4.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.4.mrpack)

## Fabric 0.6.0-beta.3

- 详细战斗面板的加点按钮位于技能上方。技能阶数用黄、黑方块在下方居中排列，快捷键另起一行。技能图标继续支持悬停和 Ctrl 详情。技能施放和加点的文字反馈由简版显示，详细版在资源不足时改为资源槽短暂红黑闪烁。
- 骷髅射手使用独立制作的六骨骼外观。深眼窝、齿颌、肋骨、分层肩甲、弧形长弓和斜背箭筒按原画轮廓建模。1152×672 纹理采样自项目三视图，圆形头像也从新头部几何绘出。待机时弓竖在手侧，第三人称按左、右主手镜像握持。外观沿用游戏内现有战斗骨骼与碰撞。
- 类 LoL 控制保留已接受的攻击指令。重复点同一只怪沿用当前拉弓，限频或验证未通过的指令保留上一条有效路线。

静音实机对照验证了模型各视角。详细面板点击加点后，服务端确认 Q 从三阶升到四阶。空资源施法时槽位红黑交替后恢复，技能保持就绪。俯视模式使用相同的左右键快速交替脚本进行对照，旧版未造成伤害，新版在连续点击期间及无效点击后都能正常命中。

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.3.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.3.mrpack)

## Fabric 0.6.0-beta.2

本批在 v6 的七位首批英雄之外，继续实装凋零、远古守卫者、守卫者、岩浆怪、流浪者、蠹虫、猪灵蛮兵、幻翼、铁傀儡、恶魂、凋零骷髅和僵尸猪灵。现有 33 个职业中，19 个已接入 v6 技能规则。技能 ID 沿用原存档键。其余英雄的技能规则和专属形变、特效继续按 [v6 待办](todo/hero-redesign-v6.zh-CN.md)跟踪。

- 初始与详细 HUD 都使用绿色生命条。根据职业显示蓝色法力、黄色能量、金色金粒，或随槽进度变化的白灰红怒气和白灰橙热量。
- 详细 HUD 在技能上方显示悬停提示，按住 Ctrl 展开说明。图标右上标资源或生命消耗，图标下显示已学和待学阶数。基于职业时装的圆形头像外圈为紫色经验弧。
- 默认 Q/W/E/R 各有五阶，旧存档的等级和四阶加点直接保留。17 和 18 级各额外获得 1 个技能点，18 级可点满四项。被动按各自的配置自动成长。
- 34 张已有概念图板导出 177 张 128×128 图标。A 键、直线通道、扇形、范围技能及位移使用客户端瞄准图形。较短的主动位移延长 30%，服务端仍检查真实碰撞。向前闪现越过薄障碍中线时可落到墙后。
- 34 套人形时装按原始三视图重烘焙了 576×144 纹理，线性尺寸为上一版的三倍。重新校准骷髅、僵尸、末影人、凋零、末影龙与两骑士的代表轮廓。圆形头像使用同一套头部模型和纹理。三个独立坐骑层的材质仍待精修。

客户端和服务端都使用 `0.6.0-beta.2` 与协议 v5。默认目录、图鉴和试玩包从本分支生成。[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.2.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.2.mrpack)

隔离客户端验证了 33 个职业选取、详细 HUD 悬停和 Ctrl、技能耗费与五阶显示。存档 Codec 核对了原四阶入档、升五、保存、再加载。测试中杀人兔跃咬移动 3.9 格并造成落点伤害，末影人越过薄墙中线可安全降落，厚障碍和未过中线时保持在墙前。

静音双端检查了代表性时装的正背面、手持武器和骑乘层。僵尸猪灵的守卫在攻击距离内优先攻击标记目标，远距离追击仍待优化。

## Fabric 0.6.0-beta.1 试玩批次

基于主干 `8058da5` 开始实施 v6。[33 英雄迁移映射](todo/fabric-v6-mapping.zh-CN.md)对照了 175 条设计技能和 19 个原有自动触发。33 个职业的默认外观已接入人形玩家骨骼，末影龙有盘旋和栖落两套时装。首批实装骷髅、僵尸、苦力怕、末影龙、杀人兔、骷髅马骑兵及蜘蛛骑士的技能改版，并从项目参考板导出这批英雄的 39 张游戏图标。[v6 待办](todo/hero-redesign-v6.zh-CN.md)

两位骑士的坐骑由玩家外观绘制，生命、护盾、控制和命中都由玩家的战斗实体结算。骷髅马骑兵的弃鞍空马是短时技能诱饵。旧骑兵的 W/E 阶数和按槽保存的冷却迁到对应技能，保留角色和技能 ID。

本批沿用 Minecraft Java 1.21.11、Java 21 和 Fabric 协议 v4。后续开发从本批分支接续。源数据使用 `py fullmod/tools/roster_v6.py` 导出，图标用 `py fullmod/art/v6_skill_icons.py` 生成。用 `py fullmod/art/roster_v5_art.py` 更新游戏模型引用，再用 `node fullmod/tools/build_hero_guide.mjs` 生成两个同源图鉴入口。[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.6.0-beta.1.jar) · [MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.6.0-beta.1.mrpack)

定向验证覆盖骷髅马骑兵新旧存档序列化、训练快照、W/E 阶数和旧槽位冷却的一次性迁移。另核对苦力怕施放前 85 怒气门槛、延迟爆炸只读取当次消耗的引信、杀人兔击杀只回填一枚充能。34 套时装使用 Minecraft 1.21.11 的原生模型类烘焙并应用六骨骼姿态。双端试玩用于继续验证第一/第三人称、实际命中和多人同步。

隔离静音双端逐个选取 33 个职业，核对六格模型同步、末影龙切换栖落和 Q/W 变招、骷髅马弃鞍及归骑、杀人兔跃咬位移。修复七个衍生职业未绑定的模型纹理槽后，本机正式客户端完成资源重载并重连，日志无模型烘焙或缺失纹理错误。构建目录为 33 职业、198 技能记录、76 状态。归档审计核对了 5,069 份源资源与 MRPACK 内嵌 JAR。[静态归档报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.6.0-beta.1.json)

下方保留 0.5.1 及此前版本的历史交付记录。

更新日期 **2026-11-26**。当前工作版本与发布目标 **Fabric 0.5.1 / 协议 v4**，Minecraft Java 1.21.11、Java 21，33 职业、194 技能记录、72 状态。本轮交付低空漂浮改动、同版产物以及 v6 后续设计资料，Git 状态见[仓库交付记录](#仓库交付状态)。[0.5.1 交接](handoff-fabric-0.5.1.zh-CN.md) · [同源技能数值](roster-fabric-0.5.0.zh-CN.md) · [双端操作](../fullmod/README.md) · [v6 TODO](todo/hero-redesign-v6.zh-CN.md)。下方 0.5.0 与 0.4.x 记录保留对应版本的历史含义。

## Fabric 0.5.1 工作进度

### 低空漂浮

在 0.5.0 发布基线上新增 `HeroHover` 呈现，版本化为 0.5.1，协议仍为 v4。原 0.5.0 发行包保留，新增源码与产物通过仓库交付。

职业 `presentation.hover` 可配置开关、高度、浮动幅度/周期及精确的已有 Buff 条件。默认启用 `bee/blaze/ghast/phantom/wither/ender_dragon`，末影龙在 `dragon_grounded` 时停用。服务端只在状态变化时同步可选 `hover_state(revision, entity, hero, active)`，客户端按帧时钟约 6 tick 平滑切换，并统一整身、手持和拖尾偏移。

不增加技能、Buff 图标、玩家描述或属性，不改变碰撞、重力、基础移速或真实攻击原点，不开真飞行；GUI/第一人称相机不整体抬高，死亡、隐身、观战、睡眠、游泳、骑乘、滑翔及击飞/位移表现需要避让。[配置接口](datapack-fabric.zh-CN.md#低空漂浮) · [动作呈现说明](native-player-actions.zh-CN.md#低空漂浮)。

同时精确移除旧默认末影龙 E `glide` 的自我栖落门禁，恢复首次进入栖落；其他自定义条件和所有数值、技能效果与文案保持不变。换职时保留先到的、已匹配新职业的漂浮状态，避免后到的 `HeroState` 清理将它删除；复活后的目录重发清空缓存后，一次回放同世界旁人外观与漂浮，不依赖重新 tracking 或重复广播。状态缓存绑定目录/世界/职业/玩家实例；未生成实体的 tracking 状态最多保留 10 秒、总量最多 1024 项。

隔离工作区的定向 `compileJava compileClientJava validateCatalog remapJar -x test` 通过，58 秒、8 个执行任务：33 / 194 / 72，17 个函数、5 个方块标签、8 类对象引用闭合；目录同步预算含最大 revision 为 289648/524288 字符、352570/768000 UTF-8 字节。作者、美术、文案和 HTML 检查通过；655 个文字字段零变化，人工稿与持久覆盖文件字节不变，无模型/PNG 变化。非文案投影因六份呈现配置和精确条件修复更新为 `bef6b4b50c60933f78b91f28bd63fe39b6af58807d2dcd9aff2b08a9b43e4d59`。

0.5.1 JAR/MRPACK 已导出到 `fullmod/dist/`。静态归档检查通过，5000 份源资源逐字节匹配、343 个 Java 21 类、36 个注册 Mixin 类闭合，CRC/内嵌 JAR 一致；当前与历史 24 件产物 SHA-256 全部通过。JAR 为 3,738,039 字节，SHA-256 `23ba64c1160def8c1efa173240421a39fa53f4329429824beaf6d64290ba01f0`；MRPACK 为 2,506,483 字节，SHA-256 `dc7071932a4b25aa744683fc1e5b1766621a939de1eb5321d8111de7546f0dde`。[完整验证记录](handoff-fabric-0.5.1.zh-CN.md#构建与验证) · [结构化报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.5.1.json)

本次未跑单测、启动 Minecraft、接受 EULA 或部署；Mixin 注入、低空浮动观感、形态切换和双端/多人实战尚未实机验收。双方需更新本次构建才显示漂浮，旧 v4 客户端可连接但不显示此可选扩展。

### v6 设计资料与 TODO

[技能重设计原稿](hero-redesign-v6.zh-CN.md)、[美术与技能手册](hero-v6-art-and-skill-handbook.zh-CN.md)和 `art-concepts/` 下 129 张 `1280×720` JPEG 已归档。两份原稿和图片按原样保存，手册的全部图片引用有效，资产数量为 38 张三视图、34 张技能图标、23 张形变图、34 张 VFX；`00` 六盾、`11` 闪电苦力怕及 `27b/27c/30b/30c` 坐骑与骑乘组合均包含。

用户最新决策为全英雄回归人形玩家，通过装备时装呈现职业模型；骑兵与马/蜘蛛等坐骑视为同一个战斗整体，伤害、技能、控制、生命和归属判定针对整体，独立坐骑生命只用于明确的特殊角色设计。全英雄技能、时装、形变、技能图标与四维 VFX 的实际调整留待后续开发，本轮没有写入 v6 游戏配置、模型或网页。[后续开发入口](todo/hero-redesign-v6.zh-CN.md)

HTML 随模组版本更新为 0.5.1，仍是当前 33 / 194 / 72 的只读技能图鉴；同源检查通过，数据摘要为 `4db8b28dec5944b1612d35144e57a3b04203959bff9297195cac09ce15df3a4d`。v6 技能与参考图没有写入该图鉴。

### 仓库交付状态

本轮发布分支为 `codex/hover-v6-todo-20261126`，交付记录为 [PR #5](https://github.com/SmileSlight/minecraft-mob-arena/pull/5)（base `main`）。完整漂浮实现、0.5.1 产物和 v6 资料归档提交为 [`c33cc12793d44386a9321ea0fa15956981ad0b57`](https://github.com/SmileSlight/minecraft-mob-arena/commit/c33cc12793d44386a9321ea0fa15956981ad0b57)，170 个变动文件逐一核对 Git blob，完整 tree `c7e940c8c45f9c60dafbecba95f356011c9ed9d7` 与远端提交一致。

该 SHA 是实现与产物提交，不是最终合并提交；后续交付记录文档也随同一 PR 提交。最终 PR head、合入状态和 merge SHA 以 [PR #5](https://github.com/SmileSlight/minecraft-mob-arena/pull/5) 的实际记录为准，源码接续入口为[主干 main](https://github.com/SmileSlight/minecraft-mob-arena/tree/main)。新电脑仍须核对最新远端 SHA，不把本节的实现快照当作永远不变的主干 HEAD。

0.5.1 JAR、MRPACK、SHA-256 清单和验证报告通过仓库 `fullmod/dist/` 交付，本轮没有创建新 GitHub Release 或标签。静态报告的 `publication` 为 `not_evaluated_by_static_audit`，不是 Git 推送或合并断言；v6 重设计仍只归档为待办，漂浮客户端与多人实机验收仍未执行。

## Fabric 0.5.0 已发布基线

本轮实现技能数值/Buff/Debuff 分色、当前学习阶数取值、背包有效属性、可交互的类 LoL 详细 HUD 与技能/状态饼图；三项个人开关默认关闭。默认 V 镜头降至 45° / 11 格并解锁鼠标，WASD 空闲面向屏幕 W，出手方向优先。League 开关启用后自动维持俯视，点击攻击移动/追近攻击，QWER/DF 即时、装备 123456、C 背包、A 持住射程；可独立开启边缘平移。装备/召唤师技能/金币为服务端接口，占位默认禁用，不迁移 Paper 商店。

全体职业重新配置为多种机制：充能、多段、服务端蓄力、拖拽直线、可中断引导、生命代价、生命/资源/攻速联动、命中/击杀冷却回收、恐惧、真伤与斩杀、同槽姿态、假身和有界召唤 AI。新增劫掠兽及六个组合/变种职业，一级生命约 660–1650。六类盾按伤害/格挡语义区分，同名被动不叠、黑盾不自动净化。自动瞄准每次出手与技能都按合法敌方玩家优先重新筛选。

修复了新增职业 ID 继承、空放冷却返还、致死命中回收、重复作者节点、引导路径/持续时间不匹配、引导反复召唤/切相/加热、实际蓄力/拖线模型与判定不一致、玩家独立原生伤害路径及 i-frame 前预扣盾等边界。默认规则与[数值手册](roster-fabric-0.5.0.zh-CN.md)同源；首轮规则阶段验证过作者配方幂等。本次文案通过独立覆盖与只读同源检查维护，不为回填而重跑规则配方。技能 GUI PNG 继续复用同族旧图，七个新职业已有三维武器/肖像/施法几何与原生组合外观，未声称新画集完成。

文案回填后的最终定向构建、目录诊断和发行映射通过（12s，Java 编译任务为 `UP-TO-DATE`）：33 / 194 / 72，17 个函数、5 个方块标签、8 类对象；网络预算 289118/524288 字符、352040/768000 UTF-8 字节。作者/美术检查通过，565 JSON、1178 可达模型、462 武器帧、33 肖像及 33 原生纹理路径。JAR/MRPACK 已重新导出，5000 源资源逐字节匹配、337 个 Java 21 类、36 个注册 Mixin 类闭合，CRC/内嵌 JAR/22 个当前及历史产物 SHA-256 全部通过。[交接验证表](handoff-fabric-0.5.0.zh-CN.md#构建与验证) · [结构化报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.5.0.json)。仅静态检查，不代表游戏或发布验收。

后续按用户授权将 [HTML](../fullmod/hero-guide.html) 更新为只读全英雄技能图鉴；旧 `editor.html` 路径同内容。移除内嵌模型、WebGL、动画、演练、旧 Paper 编辑/导出，改用当前 Fabric 33 / 194 / 72 配置与本地 2D 图标。提供搜索/筛选、等级/阶数切换、变招与自动节点、完整状态参数与规则。新 Node 构建器同源生成双入口，网页不写游戏配置；首次网页改版未改变游戏包，本次文案回填则已同步重打包。语法、同源、浏览器交互与窄屏检查通过，[网页使用与检查记录](html-guide.zh-CN.md)列出实际覆盖和文件协议限制。

全英雄润色稿已回填：33 个角色介绍、194 条技能名称/简述/详述，175 个技能名称改名；648 个角色/技能字段加 7 个状态说明字段同源，共 655 个校验字段、603 个实际变化字段。仅对 10 个技能的 11 个措辞字段澄清结算时序、免控刷新和斩杀边界，8 处旧技能引用更新为新名，Buff 名、稳定 ID 和玩法字段不变。文末配置遗留问题不在本轮修规则。[批准稿](hero-copywriting.zh-CN.md) · [回填及防覆盖工作流](hero-copywriting-workflow.zh-CN.md) · [非文案投影报告](hero-copywriting-import-report.json)。当前网页数据摘要为 `951ad03c7e86c946bb8f703061c695171ef4bc8373ffbf0a7b743ef6e3f4bd14`；浏览器验证了完整 33/194、改名搜索、正负阶数、390px 窄屏、无画布/失败已加载图标/控制台错误，临时预览服务已停止。

未跑单测、Minecraft 客户端/服务端，也未接受 EULA。本轮源码/产物发布已获授权，其完成状态按下述 PR/release 核对，不与这些未执行的游戏验收混为一谈。死亡续战/条件复活、完整镜像分身、技能复制、战争迷雾未实现；召唤与导航仅简化有界步行，虚拟物件目前由普攻破坏。真实 HUD/鼠标、Mixin/Shader、全职业实战、保护/免疫/原生伤害组合、多人拥挤与高延迟仍待用户安排验收。HTML 浏览器检查与游戏验收分别记录，不互相替代。

0.5.0 交付记录为 [PR #4](https://github.com/SmileSlight/minecraft-mob-arena/pull/4)（base `main`），已推送的完整实现与产物提交为 [`43437d378f8ef6957473a8fd5105d097f2a7751e`](https://github.com/SmileSlight/minecraft-mob-arena/commit/43437d378f8ef6957473a8fd5105d097f2a7751e)，不是最终合并提交。源码接续通道为[主干 main](https://github.com/SmileSlight/minecraft-mob-arena/tree/main)，发布标签为 [fabric-v0.5.0](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/fabric-v0.5.0)；merge SHA、最终合入状态和资产以该 PR/release 为准。上面的构建/文案/归档报告只评估静态产物，其 `publication` 为 `not_evaluated_by_static_audit`，没有 Git 发布断言。

历史 Fabric **0.4.0** 通过 [PR #3](https://github.com/SmileSlight/minecraft-mob-arena/pull/3)交付到 `main`，实现与产物提交为 [`8f3b5a1953999938890ffbf1e4767b49447ed4d6`](https://github.com/SmileSlight/minecraft-mob-arena/commit/8f3b5a1953999938890ffbf1e4767b49447ed4d6)，不是后续合并提交；真实合入记录与 merge SHA 以该历史 PR 为准。历史下载采用独立标签 [fabric-v0.4.0](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/fabric-v0.4.0)，不是本轮 0.5.0 的 PR 或发布入口。

历史 Paper 战斗平台及右键输入实现的源码基线为 `6ed90e5c0ab3a96e2b2c36b835884c0a11bd1d47`。该实现于北京时间 **2026-11-24 23:14:27** 经 PR #1 合入 `main`，合并提交为 `3da0b63d1e5ff167fef878d79a0fec9b80c0ee0a`。此记录不是 Fabric 0.3.0 的提交记录。[已合并 PR #1](https://github.com/SmileSlight/minecraft-mob-arena/pull/1)

## 当前换机接续

最新交付为 [PR #6](https://github.com/SmileSlight/minecraft-mob-arena/pull/6) 的beta.10源码/产物，以及 [PR #7](https://github.com/SmileSlight/minecraft-mob-arena/pull/7) 的v7资料归档；两者均已合入 `main`。先读仓库 `AGENTS.md`、[beta.10交接](skill-vfx-runtime.zh-CN.md)、[v7 TODO](todo/hero-redesign-v7.zh-CN.md)和[五包索引](design-bundles/v7/README.md)，再从P0至P7接续。v7未实现，旧0.5.1交付和beta.8实机记录不能代替当前验收。

新电脑从 `main` 拉取后，在仓库根执行 `python3 -B fullmod/tools/package_v7_design.py --check` 核对资料；原始文件已随仓库提供，无需再次解压五包。需要修改源码时进入 `fullmod/`，定向执行 `./gradlew compileJava compileClientJava validateCatalog remapJar -x test`（Windows用 `gradlew.bat`）；用 `python3 package_playtest.py build/libs/mobarena-0.6.0-beta.10.jar` 导出同版双端JAR和MRPACK。资料包不是模组安装包。

使用有私库访问权限的 GitHub 账号，在独立目录克隆。已有克隆时先确认工作区，再切 `main` 并执行 `git pull --ff-only`。两台电脑继续同一项功能时，从最新 `main` 创建功能分支，在离开电脑前提交并推送。

```sh
git clone --branch main https://github.com/SmileSlight/minecraft-mob-arena.git minecraft-mob-arena-fabric-20261127
cd minecraft-mob-arena-fabric-20261127
git status --short --branch
git rev-parse HEAD origin/main
```

当前JAR/MRPACK、源码、报告、进度与v7设计资料均在主干；本次没有刷新既有beta.8 HTML，也未开始第34英雄和v7重制。可选练习世界来自历史检查点，不是本轮游戏验收。[本版 JAR 和 MRPACK](../fullmod/dist/) · [构建与安装](../fullmod/README.md) · [beta.10交接](skill-vfx-runtime.zh-CN.md)

## Fabric 0.4.6 技能详情与状态说明

普通悬停显示技能图鉴中的简述。按住 Ctrl 会切换到完整说明，每个效果分句换行，数值只在对应效果处出现。控制词条另起一段，交代玩家还能做什么、队友怎样解控。例如末影人 Q「裂隙背袭」分行列出 12 格锁定、命中后的伤害、减速 30% 持续 1 秒，以及每秒流失 5 点职业资源持续 2 秒。减速词条补充同类减速的取值规则，并给出队友用「潮甲分流」解控的例子。

静音客户端已逐项读取 26 个职业的 140 张技能图标和 156 个职业栏位，核对普通与 Ctrl 两种视图。实机检查了生存背包、创造背包、选角和训练页，并热加载缺少文案的数据包验证数值回退。截图采用 1440 × 960 窗口、界面缩放 3。[末影人训练页实机图](assets/fabric-0.4.6-enderman-tooltip.png)

## Fabric 0.4.5 末影人 · 裂隙回响

末影人普攻对敌人造成伤害，或用职业技能完成瞬移，可以施加 4 秒的裂隙印记。瞬移在落点 4 格内选择至多一名可见、未标记的敌人，优先敌方玩家，其次敌对生物。成功施加新印记回复 5/7/9/11 能量，随被动阶数成长。普攻打中已有印记的敌人会正常造成伤害，印记沿用原到期时间。印记以目标头顶的紫色裂片显示，空场待机时只显示普攻射程虚线。

普通 Q「裂隙背袭」可追击 12 格内已标记的敌人；夜庭 Q 的追击距离为 8 格。俯视轻点 Q 会在满足印记条件的敌人中选目标。E 可用来接近敌人或返回残影，R 可一次标记范围内的敌人。职业与技能沿用原存档 ID。[技能图鉴](fabric-skill-gallery.zh-CN.md#末影人)

两轮静音双人实测验证了不同被动阶数的回能、命中已有印记时沿用 80 tick 到期时间，以及空场、被注视、打空和免疫标记时的行为。E 和返影在落点选取一人，R 可标记多人。俯视轻点 Q 时，玩家越过了 1.9 格处的未标记敌人，背袭 10.6 格外的已标记敌人。后来进入视野的观察者也能看到印记，且与原观察者同时看到它到期。[目标头顶的裂隙印记实机图](assets/fabric-0.4.5-rift-mark.png)

## Fabric 0.4.4 职业拾取与背包说明

装备职业期间，地面拾取由服务端读取物品标签 `#mobarena:hero_pickups`。初始清单为空。普通掉落物留在地上，退出职业后恢复原版拾取。以后可以通过世界数据包添加允许拾取的物品。[配置说明](datapack-fabric.zh-CN.md#职业拾取清单)

自动瞄准、冷却沙漏与等级刻盘共用技能的提示配色和排版。悬停查看当前状态及点击用途，按住 Ctrl 展开作用范围和规则。旧存档内已有道具也使用新提示。

已在独立练习服验证选职前后拾取、退出恢复、落地箭矢与三叉戟，并通过数据包热重载验证允许清单、原版拾取延迟及箭矢回收权限。静音客户端实测三个道具的悬停、点击后状态更新和 Ctrl 详情。[背包道具实机图](assets/fabric-0.4.4-control-tooltip.png)

0.4.4 的「冒犯凝视」每 10 tick 绘制一次 12 格的大圈。0.4.5 已将此被动改为「裂隙回响」。

## Fabric 0.4.3 俯视自动瞄准

V 键镜头沿原有 55° 俯角拉近，跟随距离从 21 格调为 16 格。按 E 点击主背包右下角（快捷栏第九格正上方）的准星可开关自动瞄准。开关默认关闭，普通玩家和 OP 都能使用。选职时暂存该格原物，退出英雄后归还；换英雄或重新登录保留开关状态。

开启后，俯视下轻点右键普攻或轻点攻击性技能，松开时优先瞄准射程内可见的最近敌方玩家，其次是最近怪物。无合适目标时保留鼠标瞄准。按住技能键 180 毫秒进入手动预览，松开释放，右键取消。短按普攻锁定本次前摇的出手方向，按住右键继续手动连攻。技能释放、弹道和伤害由服务端判定。

静音双客户端实测中，骷髅轻点大招命中了比尸壳更远的敌方玩家所在位置；敌人成为队友或被石墙遮住后，轻点普攻转向尸壳。长按大招可选择独立落点，右键取消后松键也不会补放。普通玩家和 OP 均已验证背包开关；生存与创造背包、重启重连和退选后原格归还均已实测。其余英雄已检查技能目录及目标类型，尚未逐招进行双人实战验证。[背包开关实机图](assets/fabric-0.4.3-auto-aim.png)

## Fabric 0.4.2 俯视视角与战斗特效

选职后按 V 开关跟随英雄的斜俯视角，鼠标瞄准，WASD 按屏幕方向移动。普攻为本人显示低饱和灰蓝虚线，俯视时技能预览沿地形绘制。26 个英雄使用各自的默认特效色，数据包可覆盖技能颜色。普通攻击通过武器动作、弹体和命中位置的小范围反馈呈现。

26 个大招中，23 个带区域或轨迹，3 个为即时施法。区域模型按形状、尺寸及生效时间显示。骷髅重新使用外圈骨桩和独立中央骨柱，中间保留可站立的空隙。美术调整参考了 Riot 对普通攻击、大招和控制技能视觉强度的区分。[Riot 的战斗可读性说明](https://www.leagueoflegends.com/en-us/news/dev/clarity-in-league/)

Windows 图形客户端与独立练习服逐个选取 26 位英雄，均收到服务端确认的普攻与大招。逐项核对全部 114 个主动及变招的模型引用。另用骷髅验证 V 键来回切换、鼠标移动、按住预览与松键定点施放，用守卫者验证路径大招。凋零、坚守者、恶魂和末影人的贴脸大招另做了第一人称复测。多人团战性能与全部技能组合仍待实机验证。[骨桩俯视实机图](assets/fabric-0.4.2-moba-palisade.jpg) · [鼠标地面预览实机图](assets/fabric-0.4.2-moba-preview.jpg)

## Fabric 0.4.1 技能图标

快捷栏、背包、选角和训练界面恢复 0.3.0 的二维技能图，包含 114 个主动技能及变招、26 个被动。原来的 32×32 PNG、图标模型与手持武器各自的显示分支按历史产物核对。冷却、锁定、升级角标继续叠在图标上。验证覆盖资源引用、目录诊断、发行包及嵌入的模组。图标在游戏里的最终布局和 0.4.0 战斗呈现仍待实机验收。[图标示例](../fullmod/art/previews/icons-2d.png)

## Fabric 0.4.0 进展

原生六骨骼/整身/双手动作、114 主动/变招绑定、24 武器动作 family、26 原版默认时装和旧三段/新六骨骼 ItemModel 兼容已实现。GPU 使用五条原生管线与五个 GLSL 源做 Ribbon、地形贴花、淡出、独立 bloom 和 scene-copy 局部折射；相机晃动、短视觉顿帧与大招 FOV 不改变准星或暂停战斗。持续区域和七类特殊物件不再每两 tick 发送视觉位置。

控制同时在客户端输入与服务端包/行为层执行，支持即时安全位移本地预测、权威轨迹、范围/碰撞校验、序号覆盖和有限视觉纠偏；固定强控压过恐惧/抓举 steering，保留外部击退与击飞。真正共享 `CombatActor` 挂到 runtime attachment，原生健康观察端不重复扣 HP；每次 native hurt 调用独立归属帧，输入捕获 world/generation/scope 防跨生命周期续跑。收尾修复训练按钮零序号、缺失的潜行被动、晚 tracking 弹道重播，以及原版受击计时/差额基准污染。

最终双端定向编译、目录诊断和发行映射成功，26 职业、140 技能、72 状态及引用闭合；0.4.0 JAR 与 MRPACK 已导出，八件历史/当前产物 SHA-256 清单通过。250 个 Java 21 类、4,417 个源资源、28 个 Mixin、归档 CRC 与内嵌 JAR 一致性审计通过。完整审计和精确校验值集中记录于[0.4.0 交接](handoff-fabric-0.4.0.zh-CN.md)。本次仓库发布包含完整源码、各阶段产物和进度，不包含 HTML 同步、游戏/EULA、部署或实机验收。

## 历史 Fabric 0.3.1 进展

已完成默认 1.45 倍战斗快捷栏、最大 28 px 选角/训练图标、140 个原生三维技能图标、右上升级方块、纹理数字冷却，以及 OP-only 的命令/网络入口。最终双端定向编译、配置诊断和发布映射成功；140 图标几何、2085 模型/1090 选择器引用、JAR/MRPACK 字节一致性、CRC 与六件 SHA-256 清单检查通过。极长冷却溢出和短卡标签越界两处边界修复已纳入，最终结果及校验值见 [0.3.1 交接](handoff-fabric-0.3.1.zh-CN.md)。该阶段当时未发布，产物现随 0.4.0 归档交付；没有运行单测或启动游戏，HTML 继续冻结。

## 历史 Fabric 0.3.0 验证

双端定向编译、发布映射和配置诊断通过：26 职业、140 技能、72 状态；20 个唯一引用函数与 7 个方块标签闭合。模型、图标、音效 ID 静态映射、JAR/MRPACK 一致性、CRC、SHA-256 和文档链接检查通过。产物为 `fullmod/dist/mobarena-0.3.0.jar` 与 `MobArena-Fabric-0.3.0.mrpack`，精确校验值在[交接验证表](handoff-fabric-0.3.0.zh-CN.md#验证边界)。

没有运行单测、Minecraft 客户端/服务端或设置 EULA。当前下一步是授权后的双端实机验收：全英雄技能/连招、零级按钮、多玩家私有范围、原生伤害/上限 Mixin、音效/模型、重连/重载与临时地形恢复，以及多人性能。HTML 继续冻结。

## 历史 Paper 实现范围

| 部分 | 当前实现 |
| --- | --- |
| 可复用战斗基础 | `mob-combat-api` 定义演员、属性、伤害、技能、事件、生命周期和晋阶契约；`mob-combat-engine` 提供纯 Java 规则、统一 ticker、扫掠弹体及晋阶事务；`mob-platform-paper` 打包为 MobPlatform。 |
| 玩法核心 | 26 个职业、140 个稳定技能 ID、72 项 Buff 模板，含职业成长、技能升阶、条件触发、同槽变招、Buff/Debuff、独立光环与数字生命面板。实际技能以职业 JSON 和生成手册为准。 |
| 输入与普攻 | 第 1 格右键普攻，普通/强化 3D 武器各六帧并随攻速循环；直接选技能格释放，持住右键切格预览、松手释放、回 1 取消，Ctrl+选格升级。原版 `USE_EFFECTS` 组件设置使用移动倍率 1.0。 |
| 生命周期与伤害 | 来源/目标 lease、换职/重生/换世界边界、自定义盾退款及有界原生伤害确认；外来已施加 Buff 在选职时按来源保留。Core 的 HP 权威目前仍在 Paper。 |
| 服务端呈现 | 时装、技能装饰、私人范围、状态环、头标、伤害跳字与分层音效接入共享包显示后端，带插值、观察者限制与清理。 |
| 商店与时装 | MobShop 提供货币、商店及职业/外观解锁；MobWardrobe 提供游戏内模型工坊与职业外观。Core/时装硬依赖 MobPlatform 和指定 ProtocolLib。 |
| 原版包 | 1.21.11 资源格式 75.0、数据格式 94.1；原版函数/标签、客户端模型、图标、冷却数字纹理和数值手册由仓库工具生成。 |

[实际职业与数值](roster-guide.md) · [字段契约](../mob-core/CONTRACT.md) · [技能行为](../mob-core/SKILL-RULES.md) · [状态作者指南](status-effects.zh-CN.md) · [伤害适配边界](combat-adapter-boundaries.zh-CN.md)

## 历史 Paper 产物

随 `main` 一起下载的文件位于 `playtest/bundle-paper-1.21.11/`。完整安装包也已归档，另一台电脑可以直接获取。

| 文件 | 内容或用途 |
| --- | --- |
| `MobArena-0.9.0-paper-1.21.11.zip` | 完整安装归档，包含四插件、两个包、配置示例、离线编辑器及详细说明文档。 |
| `MobPlatform-0.9.0.jar`、`MobCore-0.9.0.jar`、`MobShop-0.9.0.jar`、`MobWardrobe-0.9.0.jar` | 四个独立插件件。最小核心组合为 MobPlatform + MobCore + 指定 ProtocolLib。 |
| `MobArena-Gameplay-1.21.11.zip` | 玩法数据包，放入主世界的 `datapacks/`。 |
| `MobArena-SkillIcons-1.21.11.zip` | 原版客户端资源包，分发使用 SHA-1 `6b0f63a9a176825b73fc7d722576e22f1a0e9cc1`。 |
| `manifest.json`、`SHA256SUMS.txt` | 目标版本、来源引用、依赖与七个产物的长度/校验和，另校验 manifest 本身。 |

在该产物目录执行 `shasum -a 256 -c SHA256SUMS.txt` 或 `sha256sum -c SHA256SUMS.txt` 即可检查下载。Windows 使用 `Get-FileHash -Algorithm SHA256` 对照清单。校验已有归档无需 Java 或 Maven。[产物目录说明](../playtest/bundle-paper-1.21.11/README.md) · [安装与玩家操作](operations.zh-CN.md)

## 历史 Paper 验证

以下是源码基线 `6ed90e5` 的实际验证快照。测试结束于北京时间 **2026-11-24 22:17:18**，四插件定向打包结束于 **22:19:46**。

| 检查 | 结果 |
| --- | --- |
| Engine 定向 fixture | 35 项通过。 |
| Platform 定向 fixture | 24 项通过。 |
| Core 定向 fixture | 85 项通过，含 actor 6、状态来源 4、原生读数公式 70、协议策略 5。 |
| 合计 | 144 项，0 失败、0 错误、0 跳过。 |
| 四插件定向 package | Java 21 成功，273 个打包 class 与编译输出一致，共享 API/Engine 仅由 MobPlatform 打包。 |
| 资源包 | 140 技能、2829 条目、2505 唯一引用，88 个原版引用已用官方 1.21.11 客户端/索引检查。 |
| 数据包 | 26 职业、43 函数、212 条目，格式与内容检查通过。 |
| 本次交接归档 | 从已有同次插件/包重新组装文档与安装 ZIP，核对来源、文档链接、CRC 和校验清单。 |

定向测试源码及重跑命令已入库。本机原始日志在 `target/verification-paper-1.21.11/`，各模块有 `target/surefire-reports/`；这些本机目录由 Git 忽略。本次发布更新只重新校验、组装归档，Java 与职业配置沿用上述已验证基线。[详细验证表与命令](handoff-basic-v3.zh-CN.md#已验证与未验证)

新版资源包在 Windows 原版 1.21.11 上的实际进服、图集、HUD 和快捷栏检查见[实机试玩记录](playtest-1.21.11-client.zh-CN.md)。

## 11 月 25 日反馈验收待办

已选定双端 Fabric 模组路线。0.2.0 的第一位试玩英雄为骷髅，本轮 0.3.0 已把全名册接入共享运行时与客户端。以下清单继续跟踪逐项图形与手感验收，不表示其他英雄仍只有 Paper 源码。当前按键、HUD、普攻、训练和说明见[双端使用说明](../fullmod/README.md)。

- [ ] **战斗 HUD**　把增益和减益移到血条与资源条正上方，两条稍加高。移除单独显示等级、经验和技能点的白字，技能点放入第 7 格，沿用原物品暂存归还规则。在经验槽的填充动画上叠加本级经验和升级所需经验，检查满级显示。
- [ ] **施法输入和普攻动作**　第 2–5 格按对应数字键，短按松开即施放，按住时仅自己看见技能范围。预览中按右键即取消并回第 1 格，此后松键也不补放。移除原先右键配合切格的预览入口，保留 Ctrl 加技能键升级且不施法。修正连续普攻反复播放装备抬手的问题，逐类检查第一人称与第三人称的攻击周期、握持和朝向，尤其是斧头。
- [ ] **技能模型与地面特效**　逐项核对可见起手、路径、命中和持续区域，给缺少表现的技能补模型或地面效果。猪灵「踏出壕线」可用贴地色带标明路径，到期消退。装饰不改变真实方块或碰撞；冰墙等掩体沿用各自的移动和弹体阻挡规则。
- [ ] **普攻说明**　第 1 格武器与技能说明采用相同版式和配色，写明攻击方式、距离、攻速及该英雄的普攻特性，数值与实际规则一致。
- [ ] **技能命名与双层说明**　逐英雄审校主动和被动技能名称。默认显示名称和简短的玩法描述，悬停时按住 Ctrl 展开各阶数据、消耗、冷却、范围、持续时间、加成和触发条件，松开恢复简版。以盖伦、易、库奇的例子参考信息层次，具体机制和数值取自本项目，保留已有技能 ID。

输入验收要覆盖轻点、长按、右键取消后松键，以及背包内单独按 Ctrl。现行原版客户端的切格消息只包含所选格子，这些操作需要可区分按下和松开的输入来源。

## 历史 Paper 后续

**Windows 首次实服验证（2026-11-24）。** 在独立世界启动 Paper 1.21.11 #132 时，MobCore 因禁锢图标沿用旧物品名 `CHAIN` 而停用。把活动目录、内置默认值和数据包中的图标改为 `IRON_CHAIN` 后，四个项目插件及指定 ProtocolLib 均启用，`/mobcore datapack` 确认 28 个职业函数和 7 个标签已加载。原版 1.21.11 客户端已用原账号进入并加载服务器资源包。仓库解析器也兼容旧图标名。此前 144 项为原实现基线的测试记录；以下手感、联动和性能仍待逐项试玩。

1. 服主授权并接受 EULA 后，在独立 Paper 1.21.11 环境验证依赖初始化、真实 NMS codec、持续右键移动、切格/松手/取消、重生和换世界，以及资源包、模型、状态和 HUD 的客户端显示。
2. 验证保护、复活、治疗、反伤插件的事件组合。当前原生适配采用有界观察，外部重入和直接 HP 改写存在归因限制；详细矩阵已列出。
3. 分阶段把旧 `SkillEngine`、真实 `ArenaObjects`、Arrow/Snowball 和在线晋阶接入通用引擎。新晋阶事务与虚拟弹体基础已实现，在线职业仍有旧调用路径。
4. 继续实现原设计中的变形控制、可战斗幻象、史莱姆濒死分裂复活、碰撞缩小、实心墙内钻行及完整队友抓举投掷，再验证多人负载和平衡。
5. 按用户后续安排同步 HTML 的游戏预览和数据包导出。目前网页保留此前取材与演练实现，后续同步需覆盖本次平台和包格式迁移。

现存 `playtest/bundle/`、1.21.4 启动器和试玩世界属于历史环境，具体恢复步骤保留在试玩说明中。新版已完成单客户端进服，技能操作、图形表现、保护插件组合和多人 TPS 仍待验收。[历史试玩说明](../playtest/README.md) · [运行验证矩阵](combat-adapter-boundaries.zh-CN.md)

## 2026-11-28 v7 全批次工程映射与验收分账

本节是本批工作树的工程/验证附录，最终版本号、构建、产物与Git交付以本页顶部本批发布记录为准，不继承上方历史版本的实机结论。[完整34英雄映射与实际练习协议](todo/fabric-v7-mapping.zh-CN.md)逐行记录解剖形态、三半径、受击/反馈ID、技能作者模块和210条稳定技能ID，并对P0–P7分别列出工程对象与真实通过条件。

默认目录已扩为 **34职业、210技能记录、92状态**。全34职业基础生命/双抗/边缘普攻射程对照v7原总表；移速采用仓库既有340→原生属性0.10标尺，按`档位/340×0.10`保留六位，龙栖落325档以状态差量表达。原稿与旧规则不同的明确技能数值、八类悬高、19位怪物模型/技能形变/原生场景、掠夺者弹仓与逐发输入、版本化权威反馈及局部动作分别由对应作者和运行时负责，最终生成与定向构建证据在本批整合后记录；不能从参考原图存在推断功能已接入。

独立几何复核修复坠落永久保留旧楼层、空中初始化、长击飞互推候选、墙后大选定圈、地面圆环间隙和实际追踪补回。[复核记录](todo/v7-geometry-audit.zh-CN.md)含真实源码配受控适配器的定向断言；它们不是Minecraft实机。当前采用支撑面1.25格阈值，连续楼梯没有拓扑归并，楼梯上支撑面相差1.5格仍分层，保留待实机与玩法定稿。鸡骑士E只有施法期间脱骑表现，不宣称存在持续步战状态；骷髅马骑兵继续使用真实弃鞍状态。

新增只读 `py fullmod/tools/v7_acceptance_audit.py`，仅把报告写入 `target/v7-acceptance-static.json`。工具比对默认/独立资源、34稳定ID、三半径、五阶、反馈与七组动作、八种悬高、20套怪物网格（含龙双态）、六阶段场景、原图引用及12棒/9须/7节/8层/8足。它还报告忽略颜色后的几何完全复用，辅助识别通用换色；几何不同不等于图片还原。报告固定标 **`STATIC SOURCE/RESOURCE CLOSURE — NOT IN-GAME`**，不运行作者生成器、游戏、模拟战斗或外部发布。

v6遗留的当前版Shader/Mixin、全资源UI、真实CELL地形、三客户端私有标记和多人压力/高延迟/不同显卡FPS/TPS验收与v7一并保留。新协议的公开反馈不携带私有标记ID/层数，收益数量只发实际来源与收益人，仍须A施加者/B受术者/C旁观者三条真实连接同时核对。原图1:1验收须固定相机、阶段截帧、实际时序和差异记录；编译、SHA、CRC、软件联系表或旧版单/双端记录均不能替代。

本附录作者执行的最终只读源资源审计已通过：34职业/210技能/92状态、20套怪物外观（含龙双态）、30组实际来源英雄/盾类型、八种悬高、七组动作与关键部件全集闭合；最终VFX相对v6的空间结构检查通过，没有仅靠颜色/标签/时钟差异冒充重制。原生场景约3.68MB，20位v7作者共118记录、35份原图引用，单层870面/技能阶段1374面；这些数字仍是静态源构造证据。新图标源资源定向复核通过：十九原板对归档SHA、97处固定裁切重算、113张256px PNG逐字节一致、100个实际运行时纹理别名闭合。正式JAR/MRPACK归档验证由本批统一打包执行，不把本次源目录probe称为已验收发行包。

本附录作者没有启动、重启、部署Minecraft或修改用户配置，未把任何游戏验收项改为通过。最终定向构建、归档CRC/内嵌JAR/发行哈希与发布状态由本页顶部整合快照记录；已知旧骷髅严格作者像素复现差异继续原样记录，不加容差、不覆盖既有PNG。
