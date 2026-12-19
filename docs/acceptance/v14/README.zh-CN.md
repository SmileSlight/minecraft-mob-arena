# 19 名新英雄 · 0.14.0-alpha.1

当前版本见 [0.15.0-alpha.2 裂晶峡谷与春日深渊](../v15/README.zh-CN.md)。v14 的后续更新见 [相对血条与人机暂停](alpha3/README.zh-CN.md)和[人机房开局修复](alpha2/README.zh-CN.md)。

0.14.0-alpha.3 归档包 · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/c1db4817bcd60756cafb77a96e7f96bcf5fa7996/fullmod/dist/mobarena-0.14.0-alpha.3.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/c1db4817bcd60756cafb77a96e7f96bcf5fa7996/fullmod/dist/MobArena-Fabric-0.14.0-alpha.3.mrpack)

以下为 v14 alpha.1 发布记录。

2026-12-18 · Minecraft Java 1.21.11 · Java 21 · Fabric Loader 0.18.4 · Fabric API 0.141.6+1.21.11

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/912b63eb9e1ee6ebe699ed2e2de10311215e2435/fullmod/dist/mobarena-0.14.0-alpha.1.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/912b63eb9e1ee6ebe699ed2e2de10311215e2435/fullmod/dist/MobArena-Fabric-0.14.0-alpha.1.mrpack) · [图标总览](icons.png) · [52 名英雄的技能与数值](../v12/skills.zh-CN.md) · [同职业数值对照](balance.zh-CN.md) · [测试数据](checks.json)

**客户端和服务端都要换到本版。** 52 人名册超过旧版的单包读取上限，战斗协议从 v8 升到 v9。服务器在同步前拦截协议不兼容的客户端。无需重建世界或重置英雄解锁记录。

从王城打开训练场或输入 `/hub training`，点击「只看新英雄」。第一页有 18 位，第二页是僵尸鹦鹉螺。训练场可免费试用全员。商店和禁选页也能筛选。普通玩家正式对局仍需解锁英雄，OP 可自由试用。按 1、2、3、4 分别操作 Q、W、E、R。Q/W/E 各五阶，R 在 6、11、16 级可升级。新英雄的被动在 1、6、11、16 级自动成长。

![在困难电脑补位房间筛选新英雄](pick_new.png)

## 每位英雄先试一组操作

点击英雄名查看各阶伤害、消耗、冷却及具体效果。分路为首选和副选，仍可自由换路。价格使用王城永久金币。

| 英雄 | 分路 | 定位 | 金币 | 可以先试 |
| --- | --- | --- | ---: | --- |
| [潜影贝](../v12/skills.zh-CN.md#shulker) | 辅助 / 上 | 硬辅 | 7000 | Q 减速后 W 击飞并追加伤害。R 把人拉回井心，E 给队友净化软控并套盾。 |
| [末影螨](../v12/skills.zh-CN.md#endermite) | 野 / 中 | 刺客 | 4500 | E 显形留人，W 越墙伪装。第三击破甲后咬 Q，等血线降低再用 R 追斩。 |
| [旋风人](../v12/skills.zh-CN.md#breeze) | 中 / 野 | 游击法师 | 7000 | 普攻减速后 Q 削魔抗。E 绕背再用 W 震回敌人，R 尽量盖住中心。 |
| [嘎枝](../v12/skills.zh-CN.md#creaking) | 野 / 上 | 伏击坦克 | 4500 | E 冲进人群，W 开盾减速，Q 盘根禁锢。敌人抱团时接 R 恐惧。 |
| [唤魔者](../v12/skills.zh-CN.md#evoker) | 中 / 辅助 | 召唤法师 | 7000 | 普攻给目标挂契印，W 放出两只恼鬼，R 聚敌接 Q。E 留给突脸的对手。 |
| [恼鬼](../v12/skills.zh-CN.md#vex) | 野 / 中 | 刺客 | 7000 | Q 穿阵破甲后接 R 缩短 Q 冷却。W 虚化时 E 追加一刀，注意此时不能普攻。 |
| [幻术师](../v12/skills.zh-CN.md#illusioner) | 下 / 中 | 射手 | 7000 | 让 W 假身往前跑，本体隐身转向。第三箭或 E 致盲后接 Q。 |
| [女巫](../v12/skills.zh-CN.md#witch) | 辅助 / 中 | 治疗辅助 | 4500 | Q 下毒后 E 击退并沉默。W 急救，R 贴着交战双方落下，同时治疗和伤敌。 |
| [沼骸](../v12/skills.zh-CN.md#bogged) | 下 / 中 | 毒伤射手 | 1500 | 普攻挂毒，W 缠住带毒目标，Q 回能，R 引爆孢毒。 |
| [焦骸](../v12/skills.zh-CN.md#parched) | 下 / 中 | 远程射手 | 4500 | W 削甲并虚弱，E 开盾加快拉弓。R 穿过虚弱敌人可缴械。 |
| [卫道士](../v12/skills.zh-CN.md#vindicator) | 上 / 野 | 斩杀战士 | 1500 | 普攻破甲后 W 禁锢，Q 连斩，等敌人残血再用 R。 |
| [尸壳](../v12/skills.zh-CN.md#husk) | 上 / 野 | 重装战士 | 1500 | 普攻或 W 施加重伤，再用 Q 回血。R 沙暴命中重伤目标会缩短 Q 冷却。 |
| [疣猪兽](../v12/skills.zh-CN.md#hoglin) | 野 / 上 | 冲阵战士 | 1500 | E 撞入敌阵，W 踏地破甲得盾，Q 钳住被自己破甲的对手。 |
| [僵尸疣猪兽](../v12/skills.zh-CN.md#zoglin) | 上 / 野 | 狂战士 | 4500 | E 可选近落点。W 压低攻速，Q 夺血，贴着对手用 R 血雾维持续航。 |
| [巨人](../v12/skills.zh-CN.md#giant) | 上 / 辅助 | 重装坦克 | 1500 | W 嘲讽后立刻普攻触发石甲。E 封锁位移，R 双拳击飞。 |
| [僵尸村民](../v12/skills.zh-CN.md#zombie_villager) | 辅助 / 中 | 治疗辅助 | 4500 | Q 金印接 R 祭坛禁锢。W 以生命换治疗，E 推开追兵并保护队友。 |
| [骆驼尸壳](../v12/skills.zh-CN.md#camel_husk) | 辅助 / 上 | 保护坦克 | 4500 | Q 冲过目标，转身 E 禁锢。受击时保护低血队友，R 跳回后排解围。 |
| [僵尸马](../v12/skills.zh-CN.md#zombie_horse) | 野 / 上 | 追击战士 | 4500 | 先 W 破甲再 Q 践踏，普攻减速中的敌人恢复生命和能量。R 冲散敌阵。 |
| [僵尸鹦鹉螺](../v12/skills.zh-CN.md#zombie_nautilus) | 中 / 辅助 | 控场法师 | 7000 | W 减速后普攻治疗队友，Q 追伤。用 E 把敌人推向 R 的涡心。 |

## 模型和实机画面

下图是潜影贝、旋风人、嘎枝、恼鬼、僵尸鹦鹉螺的离线模型预览。两排分别展示正面和俯视轮廓。

![五位英雄模型](models.png)

下表取自静音隔离客户端。第一行是两种聚敌技能触发时的画面，第二行展示卫道士挥斧和僵尸鹦鹉螺的螺眼，第三行展示训练场与人机对局。

| 潜影贝 · 重力井 | 唤魔者 · 万齿归墟 |
| --- | --- |
| ![重力井](shulker_r_4.png) | ![万齿归墟](evoker_r_5.png) |
| ![断首之誓](vindicator_r_4.png) | ![深渊螺眼](zombie_nautilus_r_5.png) |
| ![第二页预览](training_tail.png) | ![困难人机局](fight.png) |

## 验证结果和范围

- 用原版实体注册表的 `MobCategory.MONSTER` 逐项核对，44 种均有可见职业。另有蜜蜂、熊猫、铁傀儡及原有 5 个变种和组合英雄。见 [MonsterRosterTest](../../../fullmod/src/test/java/dev/mobarena/fullmod/MonsterRosterTest.java) 和[上版缺口](../v13/alpha5/README.zh-CN.md)。
- 目录包含 52 人、208 个主动栏位、290 条技能记录、89 个状态。新增 19 个被动、76 个主动、19 套外观、162 段动作、11 套手持武器、8 套徒手表现、9 组远程普攻弹道。新英雄使用独立的技能图标和战斗特效。模型尺寸独立于命中、选中和互推半径。
- 双端编译、目录校验、97 组 409 项自动化测试、发行打包通过，零失败、零跳过。同步目录按最长版本号计算为 604433 个 UTF-16 码元、675095 字节。分别检查了 JAR 和 MRPACK 内的名册、职业文件、模型、头像和技能图标。
- 单独的 Fabric 测试客户端和服务器使用独立存档及测试身份。训练场 19 套普攻和 76 个主动技能共 95 组、1559 项检查通过。覆盖未加点拒绝、加点与等级、客户端操作、资源消耗、冷却时重复按键、动作播放和模型提交。63 个直接伤害技能命中靶子，另查到唤魔者召唤两只恼鬼、幻术师召出替身、女巫治疗等。共采集 741 张画面，仓库只保存代表帧。
- 被动专项 6 组 29 项通过。18 级巨人对未控制目标普攻无盾，嘲讽后普攻获得 246.68 护盾。骆驼尸壳受击时队友获得 110.34 护盾，独处时自己获得 55.17。僵尸鹦鹉螺普攻命中已减速敌人时队友恢复 50.25，首次减速没有治疗。测试副本允许靶子对骆驼尸壳造成伤害，正式包保留训练场保护。
- 商店和训练场逐张加载 19 个模型，训练逐个切换。禁用和选择各点过 19 张卡。困难电脑局禁用潜影贝、锁定僵尸鹦鹉螺并施放 Q，默认镜头 24 格。电脑选到嘎枝和幻术师，记录到嘎枝施法命中。未确认幻术师出手，也未逐个测试 19 名电脑英雄的完整对局。
- 上述实测使用带观察记录的开发副本。随后补充了同类减速、引燃、凋零在多来源下的归属保护，最终构建在全新世界先通过 4 组技能抽查和 6 组被动专项，随后重跑全部 95 组，1559 项检查再次通过。两次主测试记录的靶子失血量逐项相同。没有做真人多人压测、全场胜率统计或逐帧人工验收。脱机测试账号有预期的在线认证提示。

## 修改与复现

已有生成资源可直接构建。进入 `fullmod` 后执行以下命令，Windows 将 `./gradlew` 换成 `.\gradlew.bat`。

```text
python -B tools/v11_match_balance.py
python -B art/v14_catalog_bindings.py --check
python -B art/v14_native_scenes.py --check
./gradlew compileJava compileClientJava validateCatalog test remapJar
python -B package_playtest.py build/libs/mobarena-0.15.0-alpha.2.jar --skip-checksums
```

1. 技能和数值在 [professions](../../../fullmod/src/main/resources/data/mobarena/mobarena/professions/) 中维护。调整后运行 `python -B tools/v11_match_balance.py --write`，同步内置目录与手册。改前后摇后再运行 `python -B tools/build_v14_clips.py`。不要用老版全量生成器重建名册。
2. 三组外观配方为 `art/v14_people.py`、`art/v14_magic.py`、`art/v14_wild.py`。武器在 `art/v14_weapons.py`。改图后用 `python -B art/v14_icons.py --skills --portraits --preview ../docs/acceptance/v14/icons.png` 更新图标、头像和预览。生成预览需要 Pillow 和中文字体。
3. 物品绑定和技能场景由上方两个检查脚本去掉 `--check` 后生成。刷新离线图鉴用 `node tools/build_hero_guide.mjs --skip-fingerprints`。对局逻辑见 `HeroRoles`、`MatchBuilds`、`MatchBotCombos` 及 `RuneBook`。用 [隔离测试工具](../../../fullmod/tools/qa_v14/) 复核改动。
