# v14 新英雄双端回归

在 Windows 上用真实 Fabric 开发客户端和独立服务器验证 19 名英雄。只使用临时账号 `ArenaPreview`，服务器监听 `127.0.0.1:25994`。每次生成新的超平坦世界，客户端隐藏窗口并设主音量为零。不会进入既有存档、连接常用测试服或修改系统音量。

## 运行条件

- Python 3.10 以上、JDK 21、可用的图形桌面。在仓库根目录用 PowerShell 运行。用 `--jdk` 指定 JDK 目录，默认从 `JAVA_HOME` 或官方启动器的 Java 21 运行时查找。
- 先用 Fabric Loom 编译当前工作树的两端和资源。默认使用 `fullmod/build`、`fullmod/.gradle/loom-cache/launch.cfg` 和 `fullmod/build/loom-cache/argFiles/` 下的 `runClient`、`runServer`。这些是本机 Loom 开发环境文件，单独的发行版 JAR 无法代替。首次使用的机器需要先生成两端的开发启动配置、依赖和游戏资源。可分别传入 `--build`、`--launch`、`--argfiles` 指向本机对应目录或文件。
- `--eula` 指向服主已接受的 `eula.txt`，脚本只复制这个文件。保留足够磁盘空间给编译副本、临时世界和约 740 张截图。每次使用新的小写英文运行名，可带数字、下划线和短横线。

## 用法

```powershell
# 独立跑几个场景
py -B fullmod/tools/qa_v14/run.py smoke --eula fullmod/run/server/eula.txt --only shulker_q,husk_q,illusioner_w,zombie_nautilus_w

# 全部 95 个场景。也可用 --heroes shulker,giant --keys basic,q,r
py -B fullmod/tools/qa_v14/run.py heroes --eula fullmod/run/server/eula.txt

# 使用上一轮的双端代码副本，在另一个全新世界中跑 6 个被动场景
py -B fullmod/tools/qa_v14/passives.py interactions --from heroes

# 对已有的主套日志重新生成报告
py -B fullmod/tools/qa_v14/report.py heroes
```

每次运行的产物都在 `target/v14/qa/<运行名>/`。主套查看 `summary.json`、`checks.json` 和截图索引 `frames.html`。被动专项看 `reactions.json`。日志和截图位于对应的 `runtime/`。验收失败时进程返回非零退出码。

## 覆盖范围

主套用客户端训练入口逐一选人，检查双端名册、装备栏、成长与大招门槛、技能未学习和资源不足时的拒绝行为，再用满级、正常冷却和消耗走施法流程。瞄准和按键事件在测试客户端内生成，普攻通过服务器的选定目标入口触发。动作、模型、技能几何提交记录和时间序列截图用于检查表现，截图需要人工判断视觉质量。治疗与护盾场景使用模拟队友。尸壳 Q 前会先普攻施加重伤。

专项对照测试巨人嘲讽后普攻、骆驼尸壳受击时队友盾或独处半盾、僵尸鹦鹉螺攻击已减速目标时的治疗。训练场平时禁止草人攻击学员，仅在专项的临时副本中放行该草人对测试账号的伤害。鹦鹉螺的预先减速用服务器状态接口施加。以上测试不覆盖多人负载、网络延迟和实战平衡。

探针通过 `prepare.py` 给临时副本的 Java 源码插入观测点。上游类名或方法改变时，按失败的锚点调整探针。避免把临时副本、配置、存档和测试账号加入发行物。
