# 英雄名册与默认镜头 · 0.13.0-alpha.5

2026-12-18 · Minecraft Java 1.21.11 · Fabric · Java 21

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/b8ed3918bb983b6ebe2d5e384326f4fc175bbea4/fullmod/dist/mobarena-0.13.0-alpha.5.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/b8ed3918bb983b6ebe2d5e384326f4fc175bbea4/fullmod/dist/MobArena-Fabric-0.13.0-alpha.5.mrpack) · [全英雄技能表](https://github.com/SmileSlight/minecraft-mob-arena/blob/b8ed3918bb983b6ebe2d5e384326f4fc175bbea4/docs/acceptance/v12/skills.zh-CN.md) · [上版加速和被动实测](../alpha4/README.zh-CN.md)

> 本页记录 alpha.5 当时的状态。以下 19 种怪物现已全部加入 [0.14.0-alpha.1](../../v14/README.zh-CN.md)。

**在 alpha.5，潜影贝尚未加入选人池。** 旧版[设计说明](../../../skill-design-brief.zh-CN.md)用「顶壳」示范单招写法。当前内置目录里没有 `shulker` 职业，也没有隐藏或仅限 OP 的潜影贝英雄。

## 还缺哪些怪物

按原版的生成分类 `MobCategory.MONSTER` 统计，44 种实体里有 25 种可直接选作英雄，缺 19 种。其中 17 种在常规玩法中可以遇到，还有 2 种一般要通过命令等特殊方式生成。这个分类包含部分中立生物和坐骑。

| 分组 | 缺少的独立英雄 | 数量 |
| --- | --- | ---: |
| 末地 | 潜影贝 `shulker`、末影螨 `endermite` | 2 |
| 灾厄村民及相关生物 | 唤魔者 `evoker`、恼鬼 `vex`、卫道士 `vindicator`、女巫 `witch` | 4 |
| 骷髅系 | 沼骸 `bogged`、焦骸 `parched` | 2 |
| 僵尸系与亡灵坐骑 | 尸壳 `husk`、僵尸村民 `zombie_villager`、骆驼尸壳 `camel_husk`、僵尸马 `zombie_horse`、僵尸鹦鹉螺 `zombie_nautilus` | 5 |
| 下界兽类 | 疣猪兽 `hoglin`、僵尸疣猪兽 `zoglin` | 2 |
| 试炼密室与苍白之园 | 旋风人 `breeze`、嘎枝 `creaking` | 2 |
| 特殊生成 | 幻术师 `illusioner`、巨人 `giant` | 2 |

## 为什么可选英雄有 33 名

| 来源 | 英雄 | 数量 |
| --- | --- | ---: |
| 对应原版怪物实体 | 烈焰人、洞穴蜘蛛、苦力怕、溺尸、远古守卫者、末影龙、末影人、恶魂、守卫者、岩浆怪、幻翼、猪灵、猪灵蛮兵、掠夺者、劫掠兽、蠹虫、骷髅、史莱姆、蜘蛛、流浪者、坚守者、凋零、凋零骷髅、僵尸、僵尸猪灵 | 25 |
| 对应原版其他生物实体 | 蜜蜂、熊猫、铁傀儡 | 3 |
| 变种、骑乘组合和原创英雄 | 闪电苦力怕、杀人兔、蜘蛛骑士、骷髅马骑兵、变异巨尸 | 5 |

原版中文名监守者、凋灵、凋灵骷髅在游戏内分别叫坚守者、凋零、凋零骷髅。按 ID 匹配可以避免重复计数。变异巨尸用的是 `mutant_zombie`，和原版巨人 `giant` 分开统计。鸡骑士已从名册移除，骑乘组合没有单独的原版实体 ID。

## 其他尚未独立成英雄的生物

放宽到所有注册实体中继承 `Mob` 的类型，原版共有 89 种，28 种已有同 ID 英雄。缺少的 61 种包含上面的 19 种怪物，以及下面的 42 种其他生物。普通兔子和骷髅马在此按独立实体统计，现有的杀人兔和骷髅马骑兵另列。

| 原版分组 | 其他未收录生物 | 数量 |
| --- | --- | ---: |
| CREATURE | 悦灵、犰狳、骆驼、猫、鸡、牛、驴、狐狸、青蛙、山羊、快乐恶魂、马、羊驼、哞菇、骡、豹猫、鹦鹉、猪、北极熊、兔子、绵羊、骷髅马、嗅探兽、炽足兽、蝌蚪、行商羊驼、海龟、流浪商人、狼 | 29 |
| MISC 中的生物 | 铜傀儡、雪傀儡、村民 | 3 |
| 水生相关分类 | 美西螈、发光鱿鱼、鳕鱼、河豚、鲑鱼、热带鱼、海豚、鹦鹉螺、鱿鱼 | 9 |
| AMBIENT | 蝙蝠 | 1 |

**核对方法**　按本地 Java 1.21.11 映射包的 `EntityType` 注册项、实体类继承关系和 `MobCategory` 分类取数，中文名取同版 `zh_cn`。模组侧读取[正式职业配置](../../../../fullmod/src/main/resources/data/mobarena/mobarena/catalog/default.json)的 `professions`，依照[对局选人](../../../../fullmod/src/main/java/dev/mobarena/fullmod/server/MatchDraft.java)排除隐藏职业，再按实体 ID 对照。统计包含待解锁英雄，不受玩家个人解锁、禁用或队伍已选情况影响。

## 俯视镜头

默认距离从 11 格拉到 24 格，等同于原先把角色缩到最小。保留 56° 俯角和 42° 垂直视场角。锁定镜头时按住 Ctrl 滚动滚轮，在 6～24 格之间缩放。进出对局和复活会保留本次客户端运行期间的手动缩放。英雄、兵线、防御塔和眼位的视野判定保持原样。

首次加载会把旧版 `config/mobarena-camera.json` 的 11 格视为原默认值并升到 24 格，其他有效自定义距离沿用。配置升到 `view_version: 3` 后，可以再次主动设为 11 格。滚轮只改变本次会话的距离。

**验证**　双端编译、目录校验和重映射成功。81 个测试套件共 338 项通过，其中 [4 项镜头配置测试](../../../../fullmod/src/test/java/dev/mobarena/fullmod/client/CameraSettingsTest.java)覆盖首次启动、旧默认值迁移、自定义距离和越界处理。按新版加载逻辑读取本机旧配置，得到距离 24 格、俯角 56°、视场角 42°。与上一版对照，发行 JAR 只变更了镜头设置类和版本信息。未启动游戏做画面对比。
