# MobArena 开发说明

当前主线是 Java 21、Minecraft 1.21.11 的双端 Fabric 模组。先看 [README](README.md)、[当前进展](docs/progress.zh-CN.md) 和 [构建说明](fullmod/README.md)。交接时更新现有文档，旧版产物和验收记录由 Git 历史保留。

## 工程边界

- 在 `fullmod` 使用 Gradle Wrapper。保留同级 `mob-combat-api/src`、`mob-combat-engine/src`，后者的回归测试由同一个 Gradle 工程执行。
- 技能数值和状态在 `fullmod/src/main/resources/data/mobarena/mobarena/`。更新后运行 `python3 -B tools/sync_catalog.py --write`，同步内置目录、成长和技能表。改动还需覆盖服务端命中、客户端瞄准、动作和说明，保留存档使用的技能 ID。
- 引擎目标 60 TPS。房间、野怪、兵线、大厅计时采用 20 Hz 逻辑时钟，改动时确认单位和暂停行为。伤害、金币、视野由服务端裁定。播报只给本人发送实际到账数，不下发视野外坐标。
- 模型大小、选中、命中与移动碰撞各自独立。动作、粒子、光效和实体网格遵循[制作准则](docs/design-bundles/skill-frame-guidelines/vfx-and-frame-timing-guidelines.zh-CN.md)。美术生成器先在隔离目录试跑，避免覆盖其他英雄的成品。
- 运行资源与地图迁移数据可能带有版本号。移除前检查资源引用、生成器及旧世界迁移路径。

## 验证与交付

1. 执行 `clientClasses validateCatalog test remapJar auditMapPaths` 和数据核对。Windows 使用 `.\gradlew.bat`。跨机器交付时，从干净的检出目录验证一次。
2. 实机测试使用隔离工作目录和测试端口，默认开启游戏声音。日常启动和重启保留玩家设置的游戏音量，不自动静音，不更改系统音量。保护本地世界和人工试玩进度，避免改写正在运行的类路径。需要重启时确认进程属于目标实例并正常保存停服。
3. 本机开发服绑定回环地址 25566。日志、世界、个人配置、原始附件和临时验收产物留在本地。只提交当前版本配套的 JAR、MRPACK 及必要的开发资料。
4. 发布前在 `fullmod` 使用 `package_playtest.py` 的 `--skip-checksums` 选项以及 `tools/check_release.py`。实测、模拟测试和未验收项分别记录。
