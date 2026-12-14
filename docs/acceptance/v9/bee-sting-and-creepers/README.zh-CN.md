# 蜜蜂 R 与两种苦力怕 · 0.9.0-alpha.5

| 输入 | 试玩时可观察的效果 |
| --- | --- |
| 蜜蜂 R「舍命护巢针」 | 锁定朝向并转身 180°，第 5 tick 出针，同时支付 50 生命、20 法力并开始 18 秒基础冷却。前方 3.8 格、70° 扇形击退敌人并施加两层毒伤，5 格内的友方队友获得 3 秒白盾。 |
| 蜜蜂 R 后接动作 | 从起手计，第 8 tick 起可用 W 提前离开后摇，第 11 tick 起可衔接移动、普攻或其他技能。自然收招在第 18 tick 结束。 |
| 苦力怕、闪电苦力怕 Q | 可提前松开引爆，按满 40 tick 自动引爆。蓄力时按 Esc 或普攻会取消爆炸并立即启动技能的正常冷却。普通版基础冷却 7.5 秒，闪电版 8 秒，受技能急速和 OP 测试开关影响。 |
| 闪电苦力怕 R「交雷审判」 | 随自身朝向在左前、右前、左后、右后展开四道雷痕，形成 X。普通苦力怕 R 沿前后左右展开，形成十字。 |

## 跨电脑接续

两名静音客户端在独立练习服记录了蜜蜂出针前 4 tick 的生命值和第 5 tick 的扣血。空放法力从 96 降到 76，命中时采蜜返还 11 点。3.4 格外的队友获得 331.5 点白盾，持续 60 tick。硬控在第 2 tick 打断时，生命、法力与冷却读数保持原值。两种苦力怕都在第 40 tick 自动引爆一次，取消蓄力后分别进入 150 和 160 tick 冷却。八方向木桩分别验证了普通十字与斜向交雷。[战斗记录](in-game/combat.json) · [截图时点](in-game/frames.json)

[甩尾前摇](in-game/bee-windup.png) · [五针出手](in-game/bee-impact.png) · [蜂巢收招](in-game/bee-recovery.png) · [友军受盾](in-game/bee-ally-ward.png)

检出分支 `codex/v7-arena-geometry`，两端均使用 Java 21 和 Minecraft 1.21.11。名册生成入口为 `fullmod/tools/roster_v9.py`，技能视觉生成入口为 `fullmod/art/build_native_skill_scenes.py`。蜜蜂 R 沿用五阶成长，五阶伤害为 185 + 45% 法术强度，五阶白盾为 265 + 38% 法术强度。

[技能规格与帧表](../../../design-bundles/bee-sting/skill-spec-08-bee-r-sting.zh-CN.md) · [用户提供的参考图](../../../design-bundles/bee-sting/art-concepts-v8-updates/08-bee-r-ingame-vfx-reference.jpg) · [双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.5.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.5.mrpack) · [升级前世界快照](../../../../fullmod/checkpoint/manifest.json)
