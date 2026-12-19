# MobArena

**Minecraft Java 1.21.11 · Fabric 双端 · Java 21 · 0.17.0-alpha.2**

从王城出发，选一名生物英雄参加 5v5 对战。裂晶峡谷有三条兵线、野区和河道，春日深渊把双方集中在一座长桥上。可以组队，也可以开一个人机房，自己选位置，让电脑补齐空位。

[下载客户端整合包](https://github.com/SmileSlight/minecraft-mob-arena/raw/refs/heads/main/fullmod/dist/MobArena-Fabric-0.17.0-alpha.2.mrpack) · [下载双端模组](https://github.com/SmileSlight/minecraft-mob-arena/raw/refs/heads/main/fullmod/dist/mobarena-0.17.0-alpha.2.jar) · [本版进展与验证](docs/progress.zh-CN.md) · [从源码运行](fullmod/README.md)

![裂晶峡谷实机画面，顶部为首杀播报，下方为可缩放战斗栏](docs/screenshots/match.png)

## 开始试玩

1. 客户端可以用支持 Modrinth 格式的启动器导入 [MRPACK](fullmod/dist/MobArena-Fabric-0.17.0-alpha.2.mrpack)。手动安装时，在客户端和服务端都使用 Fabric Loader 0.18.4、Fabric API 0.141.6+1.21.11 和[同一版 JAR](fullmod/dist/mobarena-0.17.0-alpha.2.jar)。导入整合包的客户端已经包含模组。
2. 加入服务器后，在王城用**对战罗盘**打开房间列表。OP 可选地图和人机难度。单人练习时，禁选和符文阶段可慢慢看，确认后再进入下一步。
3. 先熟悉英雄可以去训练场打靶。想约人组队，用**星缘徽章**打开社交界面。潜行右键对战罗盘可预先配置符文页。

## 俯视对战

| 操作 | 按键或手势 |
| --- | --- |
| 移动、普攻、查看英雄 | WASD 移动，左键选敌攻击，右键查看可见英雄 |
| 施法和升级 | 1–4 轻点施法，按住预览，松开施放，右键取消瞄准。Ctrl + 对应数字加点 |
| 召唤师技能 | Q、E。闪现沿英雄到鼠标的方向移动，最大 5 格 |
| 商店、回城、计分板 | P、H、Tab |
| 饰品眼、控制守卫 | Z、X，指向地面落点 |
| 查看其他区域 | 拖动小地图，空格回到自己，锁定镜头时 Ctrl + 滚轮调距离 |
| 面板 | 拖动底栏金色斜纹手柄调到 40%–125%，右键手柄恢复 50%。详细面板下按 M 打开背包 |

52 位英雄分为多种定位。普通技能最高五阶，大招在 6、11、16 级开放对应阶数。对局内金币用于买装备，王城金币用于解锁英雄和外观。

[按定位看打法与反制](docs/heroes/kits.zh-CN.md) · [技能、数值与条件](docs/heroes/skills.zh-CN.md) · [等级成长与冷却](docs/heroes/levels.zh-CN.md)

## 王城与天穹跑酷

![王城大厅与标有方向的弹力板](docs/screenshots/court.png)

沿地面的彩色箭头踩上弹力板，可以飞往训练场前庭、跑酷入口、商店或空中长廊。潜行可以直接走过。天穹跑酷共有八段，除了冰面和独木桥，还有低檐、限时红台和信号灯。水晶台保存进度，每天首次完成奖励 50 王城金币。

## 开发与素材

- [构建、测试、存档与发版](fullmod/README.md) · [美术工具](fullmod/art/README.md) · [战斗接口](mob-combat-api/README.md) · [战斗引擎](mob-combat-engine/README.md)
- [地图来源与使用条件](fullmod/src/main/resources/MAP-CREDITS.txt)注明两张地图的作者、改动和授权范围。峡谷 GLB 改编部分限非商业使用。参考的旧版世界未确认独立再分发许可，仓库不附原存档。
- 主干只保留当前发行包和开发资料。历史实现可从 Git 提交记录查看，个人世界与本地测试日志不随当前版本分发。
