# 试玩反馈 v9 · 0.9.0-alpha.1

基线 `fc7e126`，开发分支 `codex/v7-arena-geometry`；协议 v8，Minecraft Java 1.21.11 / Java 21。当前目录 33 英雄、195 技能记录、91 状态。鸡骑士退出可选名册，旧存档与外观资源保留。这里把实现、构建和实际游戏验证分开记录。

## 已实现

- HUD：冷却数字再减半、所有可见生物原生生命条、真实蓄力/引导读条、聊天避开详细面板；OP 无限技能资源物品带权威校验及原物暂存归还。
- 普攻：拳头近战空出第一格；俯视选中目标后按真实攻速继续攻击，移动、施法或目标失效/离开射程停止。攻击方向覆盖行走方向，普通受击弹开关闭，显式技能击退保留。
- 动作：短逻辑前摇与正常速度视觉动作分离；史莱姆/岩浆怪有跳跃压缩；凋零三头姿势与发射口共用矩阵；闪电苦力怕体表动态电弧。
- 外观：细长宽翼龙、较小倒三角凋零胸骨、更长高的骷髅马、修正猪灵蛮兵斧向、拉长熊猫、原版烈焰人头脸、缩小恶魂与放大弹体。
- 技能规则：骷髅原地格挡反击命中返冷却；凋零合唱三口汇聚；坚守者锥形、蠹虫目标椭圆、流浪者窄箭及 4×3 冰墙；蜘蛛/末影人完整时装假身；放射蛛网和叠网长条；史莱姆强化普攻击退、方向弹垫及五分裂落地；变异巨尸连续选点跳砸；骑兵按蓄力改变实际冲锋距离和末端扇形；幻翼按 150% 普通移速到起始点；熊猫蓄力禁移可转向；兔子向选定目标反方向跳；守卫者真实共享反射路径；远古守卫者 5×5 接触墙；洞蛛纯加速、网内增强及移动网。
- 普通僵尸仍是尸潮大招，召唤物防火。变异巨尸才是连续选点跳砸，未选新点时继续当前落点。
- 全目录原生场景更新具象网格、受预算限制的原版粒子及消散尾迹。视觉尾迹不会续租伤害/控制/地形。杀人兔 R 图标换兔牙红斩；同步新描述，退休 12 个私有状态、100 个无活动引用旧资源。

## 构建与验证

双端编译、目录校验和重映射通过。几何纯 Java 夹具 38 项、凋零真实模型口部矩阵与共同终点 106 项通过；这些是逻辑和资源验证，不代表游戏画面验收。

原生场景作者覆盖 33/195/91，149 组几何，最大每层/阶段 870 面；软件模型预览与材质图已查看。未逐一对 33 英雄、所有阶数、所有连招进行 GPU/手感验收，也没有宣称所有外观已 1:1 还原原画。怪物弹垫采用原生重力与冲量，不能保证与玩家强制位移拥有完全相同的曲线。

定向真实游戏结果和产物明细随 `fullmod/dist/verification-0.9.0-alpha.1.json` 更新。多人性能按用户决定免测，不运行哈希审计；不恢复旧全技能试玩矩阵。

## 接续与生成

先阅读 [本批清单](../../todo/playtest-feedback-v9.zh-CN.md)。`tools/roster_v9.py --write` 合成 v9，不能用旧 v6/Paper 作者覆盖。所有运行于开发类路径的游戏 JVM 必须正常停服/退出后再生成、编译。

生成顺序（在 `fullmod/`，图像作者用已锁定 Pillow 13 环境）：

1. `python -B tools/roster_v9.py --write`
2. `python -B art/hero_costumes.py --styles ender_dragon ender_dragon_grounded wither ghast panda blaze charged_creeper skeleton_horse_rider skeleton_horse_mount`
3. `python -B art/v8_skill_icons.py`，再 `python -B art/v9_rabbit_r_icon.py --write` 保留新 R。
4. `python -B art/v8_catalog_bindings.py`；`python -B art/v6_skill_effects.py --prune-retired-statuses` 仅剪旧索引，不运行其全量生成。
5. `python -B art/piglin_brute_weapon.py`、`python -B art/ghast_projectile_models.py`。
6. `python -B art/build_native_skill_scenes.py --skip-fingerprints`。
7. `gradlew.bat --console=plain compileJava compileClientJava validateCatalog remapJar -x test`。
8. 仓库根执行 `python -B fullmod/package_playtest.py fullmod/build/libs/mobarena-0.9.0-alpha.1.jar --skip-checksums`。

本批两个世界快照为升级前正常保存的 v8 世界：主世界 74 文件、人工试玩世界 86 文件。已有世界优先，不要覆盖人工新进度。临时自动验证夹具只在 `target/` 私有 25568 使用，绝不打进发行包；人工 VictimB 不参与测试、传送、改职业或重置养成。
