# Fabric 0.5.1 交接与低空漂浮

更新日期为 2026-11-26。当前主线为 Minecraft Java 1.21.11、Java 21、Fabric Loader 0.18.4、Fabric API 0.141.6+1.21.11，MobArena 0.5.1 沿用协议 v4。默认名册仍为 33 职业、194 技能记录、72 状态。源码接续从最新 `main` 开始，实际提交、PR 和远端 SHA 见[进度中的交付状态](progress.zh-CN.md#仓库交付状态)。

本轮在已发布 0.5.0 基线 `f27dccf7c9a436ec1671e20731e75da66d2373d4` 上交付低空漂浮，另将 v6 原稿和参考图片归档为后续开发资料。0.5.1 产物通过仓库 `fullmod/dist/` 提供，0.5.0 Release 和原产物保留历史含义。[0.5.0 交接](handoff-fabric-0.5.0.zh-CN.md) · [v6 TODO](todo/hero-redesign-v6.zh-CN.md)

## 本轮实现

- 职业 `presentation.hover` 定义低空漂浮。默认蜜蜂、烈焰人、恶魂、幻翼、凋零，以及盘旋态末影龙启用；末影龙持有 `dragon_grounded` 时停用。默认抬高 0.35 格，起伏幅度 0.03 格，周期 72 tick。
- `HeroHover` 共用严格解析与目录引用校验。`ServerHeroHover` 用 `ArenaStatuses.stacks` 精确读取 Buff ID 门控，只在语义状态变化时广播可选 v4 `hover_state`，选职、JOIN、复活及 late tracking 回放；重载先向全体发送新 Catalog，再恢复角色。
- `ClientHover` 绑定目录快照、世界、英雄和玩家实例，最多 1024 项，实体尚未生成的 tracking 状态保留至多 10 秒。根变换、手持模型与武器 Ribbon 共用世界 Y 偏移，按帧时钟约 6 tick 平滑升降。
- 本地 `HeroState` 换职清理保留先到且匹配新角色的漂浮状态。复活后的 Catalog 会清空客户端状态，因此服务端在流程末尾回放同世界旁人的外观与漂浮。
- 精确移除旧默认末影龙 E `glide` 的自我栖落门禁，恢复第一次进入栖落。其它自定义条件与角色、技能、状态文案保持原样，655 个文字字段零变化。

漂浮属于角色外观设定，不新增技能、Buff 图标、文字描述、真实飞行或基础属性。碰撞箱、重力、移速和真实攻击原点保持原规则。GUI 和第一人称相机不整体抬高；死亡、隐身、观战、睡眠、游泳、真实骑乘、滑翔与击飞/位移表现避让。涉水或水中踩底与游泳不同，当前只抑制游泳姿势。[配置说明](datapack-fabric.zh-CN.md#低空漂浮) · [动作与时装说明](native-player-actions.zh-CN.md#低空漂浮)

## 构建与验证

只构建 `fullmod/`，默认跳过单测。macOS/Linux 使用 JDK 21，Windows 对应使用 `gradlew.bat` 与 `py`。

```sh
cd fullmod
./gradlew compileJava compileClientJava validateCatalog remapJar -x test
python3 tools/roster_v5.py --check
python3 art/roster_v5_art.py --check
python3 package_playtest.py build/libs/mobarena-0.5.1.jar
python3 tools/check_release.py dist/mobarena-0.5.1.jar dist/MobArena-Fabric-0.5.1.mrpack --report dist/verification-0.5.1.json
```

在仓库根目录检查文案与网页。

```sh
node fullmod/tools/import_hero_copy.mjs --check
node fullmod/tools/build_hero_guide.mjs --check
```

| 检查 | 本次结果 |
| --- | --- |
| 定向编译、目录诊断、发布映射 | `BUILD SUCCESSFUL`，58 秒，8 个执行任务。 |
| 默认目录与引用 | 33 职业、194 技能、72 状态；17 个函数、5 个方块标签、8 类对象闭合。 |
| 同步预算（含最大 revision） | 289648/524288 字符，352570/768000 UTF-8 字节。 |
| 作者与美术检查 | 33 英雄、194 动作、462 武器帧、33 肖像、1178 可达模型、565 JSON，0 PNG 写入，33 原版材质路径通过。 |
| 文案与 HTML 同源 | 655 字段、0 text changes、0 diff；HTML 保持 33/194/72，版本更新为 0.5.1。 |
| 归档检查 | 5000 源资源逐字节匹配，343 Java 21 类、36 注册 Mixin 闭合，564 项美术 manifest 输出匹配，CRC 与内嵌 JAR 一致。 |
| SHA-256 清单 | 当前与历史 24 件产物全部通过。 |
| v6 资料归档 | 两份原稿与 129 张 JPEG 按原样保存，相对图片引用完整，全部为 1280×720。 |
| 游戏与部署 | 未运行单测、Minecraft 客户端/服务端、EULA 设置或部署。 |

HTML 数据摘要为 `4db8b28dec5944b1612d35144e57a3b04203959bff9297195cac09ce15df3a4d`。非文案投影因六份漂浮配置与精确条件修复更新为 `bef6b4b50c60933f78b91f28bd63fe39b6af58807d2dcd9aff2b08a9b43e4d59`。HTML 未加入 v6 技能或参考图片，仍展示当前游戏目录。[静态报告](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.5.1.json)

## 产物与换机

| 产物 | 字节数 | SHA-256 |
| --- | --- | --- |
| [mobarena-0.5.1.jar](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.5.1.jar) | 3,738,039 | `23ba64c1160def8c1efa173240421a39fa53f4329429824beaf6d64290ba01f0` |
| [MobArena-Fabric-0.5.1.mrpack](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.5.1.mrpack) | 2,506,483 | `dc7071932a4b25aa744683fc1e5b1766621a939de1eb5321d8111de7546f0dde` |

双端安装同版 JAR，客户端整合包可由支持 Modrinth 格式的启动器导入。`hover_state` 是可选 v4 扩展，旧 0.5.0 客户端可连接，但需更新本次双端版本才能显示漂浮。源码、资料与产物以 `main` 和[当前进度](progress.zh-CN.md#仓库交付状态)中的 Git 核对结果接续；静态报告不判断推送或合入状态。[安装与玩家操作](../fullmod/README.md)

## v6 后续任务

用户决定全英雄回归人形玩家骨骼，通过装备时装呈现职业差异。骑兵与马、蜘蛛等坐骑作为一个战斗整体，共用伤害、技能、控制、生命和归属判定；只有明确特殊角色设计允许坐骑独立生命。当前只归档两份原稿和 129 张参考图，尚未实施 v6 技能、时装、形变、图标或 VFX 调整。[开发 TODO](todo/hero-redesign-v6.zh-CN.md) · [技能重设计原稿](hero-redesign-v6.zh-CN.md) · [美术与技能手册](hero-v6-art-and-skill-handbook.zh-CN.md)

后续实机检查应覆盖低空浮动观感、末影龙切相、换职/复活/重载、旁观者回放、GUI 与第一/第三人称、武器拖尾和避让状态；Shader/Mixin 运行及多人性能仍待安排。历史 0.4.x 或 0.5.0 的证据不替代本次验收。
