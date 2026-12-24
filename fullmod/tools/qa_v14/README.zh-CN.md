# 英雄双端回归

在 Windows 上用真实 Fabric 开发客户端和独立服务器默认验证 19 名扩展英雄，使用 `--only` 可以指定其他英雄的技能。只使用临时账号 `ArenaPreview`，服务器监听 `127.0.0.1:25994`。每次生成新的超平坦世界，隐藏窗口的临时客户端默认开启声音，游戏主音量为 30%。该设置仅写入本次运行目录中的 `runtime/client/options.txt`。脚本不会进入既有存档、连接常用测试服、改写个人客户端设置或修改系统音量。

## 运行条件

- Python 3.10 以上、JDK 21、可用的图形桌面。在仓库根目录用 PowerShell 运行。用 `--jdk` 指定 JDK 目录，默认从 `JAVA_HOME` 或官方启动器的 Java 21 运行时查找。
- 先用 Fabric Loom 编译当前工作树的两端和资源。默认使用 `fullmod/build`、`fullmod/.gradle/loom-cache/launch.cfg` 和 `fullmod/build/loom-cache/argFiles/` 下的 `runClient`、`runServer`。这些是本机 Loom 开发环境文件，单独的发行版 JAR 无法代替。首次使用的机器需要先生成两端的开发启动配置、依赖和游戏资源。可分别传入 `--build`、`--launch`、`--argfiles` 指向本机对应目录或文件。
- `--eula` 指向服主已接受的 `eula.txt`，脚本只复制这个文件。保留足够磁盘空间给编译副本、临时世界和约 740 张截图。每次使用新的小写英文运行名，可带数字、下划线和短横线。

## 用法

```powershell
# 裂晶峡谷的符文、召唤师技能、装备、经济和声音资源
py -3.11 -B fullmod/tools/qa_v14/season.py season21 --eula fullmod/run/server/eula.txt

# 全名册骨骼动作。可追加 --heroes skeleton,pillager,ender_dragon 只跑指定英雄
py -3.11 -B fullmod/tools/qa_v14/motion.py motion52 --eula fullmod/run/server/eula.txt

# 隔离人机对局，验证潜伏移动、假身、读条、声音、悬停与死亡观战
py -3.11 -B fullmod/tools/qa_v14/creeper_match.py creeperMatch --eula fullmod/run/server/eula.txt

# 独立跑几个场景
py -B fullmod/tools/qa_v14/run.py smoke --eula fullmod/run/server/eula.txt --only shulker_q,husk_q,illusioner_w,zombie_nautilus_w

# 六名重构英雄的 30 个普攻与技能场景
py -3.11 -B fullmod/tools/qa_v14/run.py six --eula fullmod/run/server/eula.txt --heroes stray,bogged,parched,illusioner,creeper,charged_creeper

# 另含末影龙的 35 个场景，以及单独的面板、资源、蓄力、切形验证
py -B fullmod/tools/qa_v14/run.py seven --eula fullmod/run/server/eula.txt --heroes illusioner,bogged,parched,stray,creeper,charged_creeper,ender_dragon
py -B fullmod/tools/qa_v14/combat_probes.py probes --eula fullmod/run/server/eula.txt

# 全部 95 个场景。也可用 --heroes shulker,giant --keys basic,q,r
py -B fullmod/tools/qa_v14/run.py heroes --eula fullmod/run/server/eula.txt

# 使用上一轮的双端代码副本，在另一个全新世界中跑 6 个被动场景
py -B fullmod/tools/qa_v14/passives.py interactions --from heroes

# 对已有的主套日志重新生成报告
py -B fullmod/tools/qa_v14/report.py heroes
```

每次运行的产物都在 `target/v14/qa/<运行名>/`。主套查看 `summary.json`、`checks.json` 和截图索引 `frames.html`。被动专项看 `reactions.json`。日志和截图位于对应的 `runtime/`。验收失败时进程返回非零退出码。

## 重构英雄专项场景

`motion.py` 在独立训练场逐一验证 52 名英雄的普攻，抽查技能和移动，另测掠夺者四发弹仓、末影龙栖落施法和起飞。它沿用本机开发客户端的音量选项，仅读取原文件。探针在主材质绘制时记录本地角色实际使用的动作和可见关节变换，结合服务端施放事件、双端名册和截图进行检查。结果在 `motion_checks.json`，原始截图在 `runtime/client/screenshots/`。此检查无法代替逐个动作的视觉验收。

流浪者 Q、E，沼骸 E 和幻术师 E 均先用普攻叠加印记，再检查技能伤害和印记消耗。幻术师 W 连续施放两次，第三次按键须受充能限制。两种苦力怕的大招需改变落点，闪电苦力怕的 E 还要在落雷后获得护盾。

流浪者 R 的靶子后方安排一名模拟敌方英雄，检查弹道穿过草人后能造成伤害、禁锢并叠满三层印记。仅在临时副本中放行测试账号对这名模拟敌人的伤害。幻术师 R 使用一名低血量模拟队友，先检查入箱保护，再检查离箱位移和落地伤害。

## 其他专项场景

[构建说明](../../README.md#隔离实机回归)列出常用回归命令。脚本用 `q/w/e/r` 表示四个栏位，实际施法 ID 从目录读取。首次释放后再次按键，普通技能须受冷却限制，分次储能的技能逐次扣费，假身换位和寄生脱离等重施免扣费。

受控测试只在临时副本中让草人对测试账号造成伤害。唤魔者和岩浆怪接受一次致死伤害，分别检查免死回复及三枚熔核重聚。铁傀儡检查自身掉血和队友护盾扣除，旋风人检查拦截和反击伤害，骆驼尸壳等待乘客落地后再检验护盾。测试伤害使用服务器接口注入，不模拟真实玩家的发射和网络延迟。

## 覆盖范围

主套用客户端训练入口逐一选人，检查双端名册、装备栏、成长与大招门槛、技能未学习和资源不足时的拒绝行为，再用满级、正常冷却和消耗走施法流程。瞄准和按键事件在测试客户端内生成，普攻通过服务器的选定目标入口触发。动作、模型、技能几何提交记录和时间序列截图用于检查表现，截图需要人工判断视觉质量。治疗与护盾场景使用模拟队友。尸壳 Q 前会先普攻施加重伤。

专项对照测试巨人嘲讽后普攻、骆驼尸壳受击时队友盾或独处半盾、僵尸鹦鹉螺攻击已减速目标时的治疗。训练场平时禁止草人攻击学员，仅在专项的临时副本中放行该草人对测试账号的伤害。鹦鹉螺的预先减速用服务器状态接口施加。以上测试不覆盖多人负载、网络延迟和实战平衡。

探针通过 `prepare.py` 给临时副本的 Java 源码插入观测点。上游类名或方法改变时，按失败的锚点调整探针。避免把临时副本、配置、存档和测试账号加入发行物。

## 赛季对局检查

`season.py` 使用独立服务端和临时客户端在裂晶峡谷创建 5v5 房间。测试角色选择下路骷髅，九名人机填满其余位置。用例核对临时客户端主音量和「玩家」音量均已开启，并读取客户端和服务端实际加载的 1,153 个事件与 1,257 段音频，检查商店首购、退装、合成抵价、重复购买限制、独立鞋槽、宠物升级和工资装进化，验证卢登、法术护盾、装备重伤、中娅及重购冷却。

声音专项在 24 格俯视镜头下，从服务端触发骷髅的普攻与一技能释放音，在客户端下一 tick 检查事件、音量分类、实际监听位置、衰减范围和播放通道。检查不会录制系统音频。

客户端通过界面点击选择屏障和惩戒，交换 Q/E，编辑启迪副系和移速碎片。进入战斗后检查星界洞悉对屏障与中娅冷却的影响、时间扭曲补药即时治疗、惩戒层数与宠物进化对应伤害。商店检查从已装备栏拖入空位及交换两件装备，确认金币、专用鞋槽和物品冷却到期时刻保持不变。世界目标频率为 60 TPS，同一时间段的房间计数按 20 Hz 推进。计数比例不能用于推断真实负载下的平均 TPS。

`season.java.inc` 只注入临时编译目录。经验、额外金币、补刀、大型野怪计数、工资装时间和命中由用例提供，实际奖励和伤害采用服务端代码。最后的技能用例临时改写测试角色的当局技能组合，用人机模拟友方和敌方，验证疾步、治疗、引燃、虚弱及眩晕时净化。闪现、海克斯闪现和传送用例使用真实地图及塔位，单独推进引导计时器，验证结束前一刻和结束时的落点。此测试不评估整局经济曲线、网络延迟、音色或主观音量。结果在 `target/v14/qa/<运行名>/season_checks.json`，游戏截图在同目录下的 `runtime/client/screenshots/`。
