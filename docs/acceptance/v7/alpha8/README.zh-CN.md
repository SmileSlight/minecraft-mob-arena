# alpha.8 定向功能记录

2026-11-28，Minecraft1.21.11/Fabric/Java21，协议v6。用户继续暂停技能试玩；本轮未自动释放技能，没有多人性能测试或哈希检查。

双端编译、目录和重映射通过。原服25566及独立25568原生启动成功；两自动客户端ActorA/ObserverC均入服，退出返回0。人工VictimB只正常退出/重开，未发送测试输入、传送或改养成。

启动验证使用Loom开发类路径；本轮未另行导入MRPACK。JAR/MRPACK由同次最终重映射构建导出，未执行旧版发行摘要审计。

| 范围 | 实际证据与限制 |
| --- | --- |
| 普攻 | 一次原有BASIC_TAP，骷髅拉弓及收弓两帧，1000生命猪之后为865.6；未记录逐tick接触时序，也未运行全34英雄逐动作矩阵。共享阶段和19非人形部件的其余检查属于源码/数学层。 |
| 怪物尸体/掉落 | 猪死亡后有躺倒尸体，随后沉降并消失；物品实体查询无结果，经验球查询有Value1且截图可见。覆盖这一选定场景，其他Mob/凋零玫瑰的通用拦截属源码实现。 |
| 玩家尸体 | 骷髅及僵尸外观被保留；超过怪物租约仍存在；实际复活后原地不再有尸体。纯渲染实现不增加世界实体，未另做物理穿过测试。 |
| 资源重载 | ObserverC请求被fixture既有角色护栏拒绝，这不是产品失败；随后使用允许的ActorA完成实际reload，僵尸玩家尸体仍以正确外观绘制。 |
| 新模型 | 蜜蜂蜂后护卫、2.5倍矿脉蠹虫、飞行黑龙的选定GPU照片；第一张蠹虫摄影遇到新区域尚未完成呈现，后续有效近照另存。落地龙、翼极值和全角度对照未进行技能试玩。 |
| 跨电脑快照 | 两服更新前正常保存/退出0；主74文件与人工副本69文件分开打包，不混合。隔离恢复验证level.dat直接位于目标世界，已有世界优先。快照不含随后自动测试的变化。 |

本轮产物为[双端JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.7.0-alpha.8.jar)和[MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.7.0-alpha.8.mrpack)。[证据包](evidence.zip)含选定原生PNG、精简事件及服务器定向片段；[构建/功能范围](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.7.0-alpha.8.json)不作全量游戏验收或Git发布判断。

保留既有世界优先、静音与保护人工账号的边界；技能、召唤物专项等历史未验项继续见[v7 TODO](../../../todo/hero-redesign-v7.zh-CN.md)。
