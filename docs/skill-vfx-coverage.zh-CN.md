# 逐技能 VFX 静态覆盖

由 `python3 fullmod/art/build_native_skill_scenes.py` 生成；`--check` 只读比对。

33 英雄、195 条技能记录、92 状态、8 类真实防护外观、4 类真实对象、4 个语义特效键。
Design v9 全33位使用按真实新规则裁定阶段的overlay；具象材质主效、实际区域/弹体与独立视觉寿命分开，取消的护盾、分身、召唤及多余位移外观移除。
16份怪物专属护盾租约场景读取真实护盾来源英雄，友方受盾者也保留来源轮廓；六类共享母板保留兼容回退。
完整阶段几何摘要有 160 组，单层最多 870 面，单阶段最多 1110 面。

本报告仅证明源码构造、精确 ID、阶段、参考资产与预算闭合，不证明 Minecraft Shader、多人可读性、帧率或图片逐像素还原。
自动记录可以显式复用本技能阶段；未知技能必须拒绝，不能按槽位回退为通用碎片。

阶段缩写：前=windup，警=warning，放=cast，弹=projectile，域=field，击=impact。数值是原生四边形面数，不是世界实体数。

## 蜜蜂 `bee`

[四维参考板](art-concepts-v7-monsters/skill-vfx/08-bee-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 花蜜流芳 `nectar` | 0 / support_hit | 0 | 0 | 52 | 0 | 0 | 52 |
| 金粉甘霖 `dust` | 1 / cast | 98 | 0 | 98 | 0 | 314 | 102 |
| 振翅护佑 `wingbeat` | 2 / cast | 0 | 36 | 140 | 0 | 40 | 52 |
| 芳林盛放 `flower` | 3 / cast | 98 | 0 | 98 | 0 | 1110 | 80 |
| 舍命护巢针 `sting` | 4 / cast | 24 | 0 | 16 | 0 | 0 | 20 |

## 烈焰人 `blaze`

[四维参考板](art-concepts-v7-monsters/skill-vfx/09-blaze-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 熔炉过载 `cage` | 0 / pulse | 48 | 0 | 108 | 0 | 0 | 60 |
| 炽焰三连 `salvo` | 1 / cast | 48 | 8 | 48 | 0 | 342 | 60 |
| 蒸汽排热 `updraft` | 2 / cast | 48 | 0 | 48 | 0 | 48 | 48 |
| 旋金炉障 `stoke` | 3 / cast | 48 | 0 | 816 | 0 | 0 | 60 |
| 焚天熔炉 `furnace` | 4 / cast | 48 | 44 | 216 | 0 | 190 | 60 |
| 熔炉过载 · 高温阈 `heat_indicator_v6` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 洞穴蜘蛛 `cave_spider`

[四维参考板](art-concepts-v7-monsters/skill-vfx/10-cave-spider-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蚀骨剧毒 `poison` | 0 / attack | 0 | 0 | 28 | 0 | 0 | 38 |
| 淬毒噬咬 `pinch` | 1 / cast | 28 | 0 | 28 | 0 | 54 | 38 |
| 织网掠影 `burrow` | 2 / cast | 0 | 0 | 132 | 0 | 0 | 30 |
| 剧毒蛛囊 `sac` | 3 / cast | 0 | 96 | 60 | 0 | 74 | 64 |
| 蔓生毒脉 `mine` | 4 / cast | 24 | 0 | 24 | 0 | 474 | 72 |

## 闪电苦力怕 `charged_creeper`

[四维参考板](art-concepts-v7-monsters/skill-vfx/11-charged-creeper-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 雷霆怒壳 `fuse` | 0 / attack | 0 | 0 | 28 | 0 | 0 | 30 |
| 超载电爆 `spark` | 1 / cast | 34 | 0 | 34 | 0 | 144 | 24 |
| 惊雷穿刺 `leap` | 2 / cast | 0 | 8 | 28 | 0 | 64 | 24 |
| 泄压雷障 `defuse` | 3 / cast | 40 | 0 | 40 | 0 | 0 | 30 |
| 天雷斜十字 `overload` | 4 / cast | 34 | 234 | 28 | 0 | 144 | 24 |
| 雷霆怒壳 · 落雷 `anger_hit` | 0 / area | 0 | 0 | 0 | 0 | 0 | 24 |
| 雷霆怒壳 · 蓄怒 `anger_hurt` | 0 / hurt | 0 | 0 | 28 | 0 | 0 | 30 |

## 苦力怕 `creeper`

[四维参考板](art-concepts-v7-monsters/skill-vfx/03-creeper-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 躁动引信 `fuse` | 0 / attack | 0 | 0 | 0 | 0 | 0 | 38 |
| 蓄势火药 `spark` | 1 / cast | 38 | 36 | 60 | 0 | 60 | 60 |
| 硝烟疾步 `leap` | 2 / cast | 0 | 38 | 48 | 0 | 38 | 38 |
| 增压气壳 `defuse` | 3 / cast | 38 | 0 | 464 | 0 | 0 | 38 |
| 十字爆心 `overload` | 4 / cast | 0 | 24 | 38 | 0 | 384 | 68 |
| 躁动引信 · 受击 `anger_hurt` | 0 / hurt | 0 | 0 | 0 | 0 | 0 | 42 |

## 溺尸 `drowned`

[四维参考板](art-concepts/skill-vfx/13-drowned-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 暗潮巡游 `shoal` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |
| 深海掷锚 `tines` | 1 / cast | 0 | 62 | 52 | 0 | 62 | 80 |
| 激流破浪 `riptide` | 2 / cast | 40 | 0 | 52 | 0 | 52 | 80 |
| 返潮圣盾 `shore` | 3 / cast | 0 | 0 | 152 | 0 | 80 | 80 |
| 召雷三叉戟 `surge` | 4 / cast | 46 | 0 | 64 | 0 | 0 | 126 |
| 暗潮巡游 · 潮汐区 `drowned_tide_v6` | 0 / linked_area | 0 | 0 | 0 | 0 | 68 | 80 |

## 远古守卫者 `elder_guardian`

[四维参考板](art-concepts-v7-monsters/skill-vfx/06-elder-guardian-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 古海荆棘 `spines` | 0 / hurt | 0 | 0 | 0 | 0 | 0 | 152 |
| 深渊死光 `ray` | 1 / cast | 64 | 8 | 64 | 0 | 6 | 64 |
| 神殿礁牢 `reef` | 2 / cast | 64 | 0 | 64 | 0 | 340 | 80 |
| 潮甲庇护 `warding_tide` | 3 / cast | 0 | 0 | 72 | 0 | 144 | 72 |
| 沧溟漩眼 `sanctum` | 4 / cast | 64 | 0 | 64 | 0 | 224 | 80 |

## 末影龙 `ender_dragon`

[四维参考板](art-concepts-v7-monsters/skill-vfx/04-ender-dragon-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 源晶龙鳞 `crystal` | 0 / trait | 0 | 0 | 0 | 0 | 0 | 0 |
| 终界龙息 `breath` | 1 / cast | 16 | 44 | 16 | 0 | 58 | 16 |
| 裂晶噬咬 `landed_jaws` | 1 / variant | 24 | 0 | 24 | 0 | 48 | 8 |
| 掠空振翼 `sweep` | 2 / cast | 40 | 0 | 136 | 0 | 0 | 72 |
| 震巢翼岚 `seam` | 2 / variant | 80 | 0 | 72 | 0 | 260 | 224 |
| 龙威降世 `glide` | 3 / cast | 40 | 0 | 108 | 0 | 0 | 64 |
| 终末裂界 `cloud` | 4 / cast | 0 | 8 | 224 | 0 | 322 | 168 |
| 源晶龙鳞 · 余震 `crystal_followup` | 0 / offensive_hit | 0 | 0 | 0 | 0 | 0 | 36 |

## 末影人 `enderman`

[四维参考板](art-concepts/skill-vfx/14-enderman-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 裂隙凝视 `gaze` | 0 / basic_hit_or_blink | 0 | 0 | 0 | 0 | 0 | 0 |
| 虚空背刺 `ambush` | 1 / cast | 36 | 0 | 36 | 0 | 0 | 76 |
| 虚空攫岩 `borrow` | 2 / cast | 24 | 0 | 40 | 0 | 0 | 40 |
| 裂影飞岩 `hurl` | 2 / variant | 24 | 0 | 24 | 42 | 0 | 92 |
| 紫雾留影 `afterimage` | 3 / cast | 72 | 0 | 72 | 0 | 0 | 40 |
| 折影归位 `return_image` | 3 / variant | 72 | 0 | 72 | 0 | 0 | 36 |
| 夜庭公审 `court` | 4 / cast | 72 | 0 | 40 | 0 | 96 | 72 |
| 夜庭折影 `frenzy_step` | 1 / variant | 72 | 0 | 72 | 0 | 0 | 72 |
| 裂隙凝视 · 收割 `rift_return` | 0 / kill | 0 | 0 | 0 | 0 | 0 | 0 |

## 恶魂 `ghast`

[四维参考板](art-concepts-v7-monsters/skill-vfx/15-ghast-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 冥泣余烬 `return_to_sender` | 0 / offensive_hit | 0 | 0 | 0 | 0 | 0 | 0 |
| 冥火泣弹 `tear` | 1 / cast | 32 | 0 | 32 | 116 | 0 | 126 |
| 哀嚎魂阵 `feint` | 2 / cast | 32 | 36 | 32 | 116 | 0 | 126 |
| 幽烟虚化 `updraft` | 3 / cast | 44 | 0 | 44 | 0 | 0 | 44 |
| 三声长恸 `salvo` | 4 / cast | 32 | 36 | 44 | 124 | 32 | 126 |

## 守卫者 `guardian`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/16-guardian-v8-icons.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 海晶逆刺 `quill` | 0 / hurt | 0 | 0 | 0 | 0 | 0 | 20 |
| 棱光锁定 `thread` | 1 / cast | 72 | 36 | 72 | 0 | 54 | 40 |
| 晶核超频 `flick` | 2 / cast | 72 | 0 | 72 | 0 | 0 | 72 |
| 逆鳞震爆 `scale` | 3 / cast | 110 | 0 | 110 | 0 | 220 | 40 |
| 棱镜折光 `prism` | 4 / cast | 72 | 0 | 72 | 0 | 54 | 40 |

## 铁傀儡 `iron_golem`

[四维参考板](art-concepts/skill-vfx/17-iron-golem-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 百炼裂躯 `cracks` | 0 / trait | 0 | 0 | 0 | 0 | 0 | 0 |
| 破空重拳 `uppercut` | 1 / cast | 48 | 8 | 48 | 0 | 64 | 48 |
| 虞美人之誓 `poppy` | 2 / cast | 56 | 0 | 56 | 0 | 0 | 76 |
| 熔铸震击 `repair` | 3 / cast | 48 | 0 | 124 | 0 | 96 | 48 |
| 铁腕镇压 `watch` | 4 / cast | 48 | 0 | 48 | 0 | 76 | 48 |

## 杀人兔 `killer_rabbit`

[四维参考板](art-concepts-v7-monsters/skill-vfx/18-killer-rabbit-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 嗜血连跃 `belly` | 0 / kill | 0 | 0 | 40 | 0 | 0 | 40 |
| 裂爪飞扑 `roll` | 1 / cast | 32 | 36 | 64 | 0 | 48 | 64 |
| 断喉凶噬 `nap` | 2 / cast | 32 | 0 | 32 | 0 | 0 | 32 |
| 借势脱兔 `sneeze` | 3 / cast | 0 | 0 | 40 | 0 | 0 | 40 |
| 赤瞳绝杀 `grove` | 4 / cast | 32 | 0 | 64 | 0 | 74 | 64 |

## 岩浆怪 `magma_cube`

[四维参考板](art-concepts-v7-monsters/skill-vfx/19-magma-cube-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 熔核迸溅 `hearth` | 0 / linked_area | 0 | 0 | 120 | 0 | 112 | 112 |
| 玄武重砸 `splash` | 1 / cast | 120 | 0 | 120 | 0 | 160 | 80 |
| 熔岩弹跃 `spring` | 2 / cast | 120 | 36 | 120 | 0 | 112 | 60 |
| 赤流喷涌 `vent` | 3 / cast | 120 | 0 | 96 | 0 | 96 | 80 |
| 熔渊喷发 `caldera` | 4 / cast | 0 | 64 | 120 | 0 | 240 | 112 |

## 变异巨尸 `mutant_zombie`

[四维参考板](art-concepts/skill-vfx/20-mutant-zombie-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 血肉狂化 `frenzy` | 0 / health_spent | 0 | 0 | 40 | 0 | 0 | 40 |
| 裂地巨锤 `lunge` | 1 / cast | 48 | 0 | 48 | 0 | 140 | 60 |
| 碎颅投石 `rend` | 2 / cast | 36 | 72 | 48 | 0 | 140 | 80 |
| 噬腐涅槃 `ironhide` | 3 / cast | 40 | 0 | 40 | 0 | 0 | 40 |
| 撼世三连砸 `carrion` | 4 / cast | 48 | 0 | 48 | 0 | 200 | 100 |

## 熊猫 `panda`

[四维参考板](art-concepts-v7-monsters/skill-vfx/21-panda-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 守柔蓄劲 `belly` | 0 / hurt | 0 | 0 | 20 | 0 | 0 | 20 |
| 破竹翻滚 `roll` | 1 / cast | 50 | 0 | 40 | 0 | 64 | 60 |
| 醉卧乾坤 `nap` | 2 / cast | 80 | 36 | 40 | 0 | 140 | 40 |
| 震山喷嚏 `sneeze` | 3 / cast | 20 | 0 | 92 | 0 | 92 | 50 |
| 翠竹困龙阵 `grove` | 4 / cast | 30 | 0 | 50 | 0 | 164 | 50 |
| 守柔蓄劲 · 云手重拳 `tai_chi_strike` | 0 / attack | 0 | 0 | 40 | 0 | 0 | 130 |

## 幻翼 `phantom`

[四维参考板](art-concepts-v7-monsters/skill-vfx/22-phantom-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 猎夜幽瞳 `nightfall` | 0 / offensive_hit | 0 | 0 | 64 | 0 | 0 | 96 |
| 掠影穿云 `climb` | 1 / cast | 0 | 0 | 64 | 0 | 0 | 96 |
| 破梦俯冲 `dive` | 3 / cast | 0 | 36 | 64 | 0 | 240 | 96 |
| 催眠星尘 `bank` | 2 / cast | 0 | 36 | 64 | 0 | 240 | 96 |
| 夜幕空袭 `flyby` | 4 / cast | 0 | 0 | 64 | 0 | 240 | 96 |

## 猪灵 `piglin`

[四维参考板](art-concepts/skill-vfx/23-piglin-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 黑石金囊 `nugget` | 0 / attack | 0 | 0 | 82 | 0 | 0 | 120 |
| 碎甲黑矢 `bolt` | 1 / cast | 40 | 0 | 82 | 44 | 0 | 120 |
| 黄金易物 `barter` | 2 / cast | 40 | 0 | 82 | 0 | 0 | 120 |
| 黄金通缉令 `warrant` | 3 / cast | 40 | 0 | 82 | 0 | 0 | 120 |
| 堡垒大清算 `payout` | 4 / cast | 40 | 0 | 82 | 0 | 182 | 120 |
| 易物：禁魔金矢 `bargain_bolt` | 1 / variant | 40 | 0 | 82 | 122 | 0 | 120 |
| 易物：炽金护盾 `bargain_ward` | 2 / variant | 40 | 0 | 82 | 0 | 0 | 120 |
| 易物：珍珠迁跃 `bargain_pearl` | 3 / variant | 0 | 0 | 82 | 0 | 0 | 120 |
| 黑石金囊 · 赏金 `credit_return` | 0 / kill | 0 | 0 | 82 | 0 | 0 | 120 |

## 猪灵蛮兵 `piglin_brute`

[四维参考板](art-concepts/skill-vfx/24-piglin-brute-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 碎盾狂怒 `breach` | 0 / attack | 0 | 0 | 82 | 0 | 0 | 120 |
| 裂盾金斧 `axe` | 1 / cast | 40 | 0 | 82 | 0 | 182 | 120 |
| 震岳十字踏 `stamp` | 2 / cast | 40 | 0 | 82 | 0 | 182 | 120 |
| 无畏蛮行 `stride` | 3 / cast | 0 | 0 | 82 | 0 | 0 | 120 |
| 赤金狂战吼 `fervor` | 4 / cast | 40 | 0 | 82 | 0 | 182 | 120 |
| 碎盾狂怒 · 怒血 `anger_hurt` | 0 / hurt | 0 | 0 | 82 | 0 | 0 | 120 |
| 碎盾狂怒 · 狂呼 `full_anger` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 掠夺者 `pillager`

[四维参考板](art-concepts/skill-vfx/34-pillager-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 四膛灾厄铳 `magazine` | 0 / trait | 0 | 0 | 64 | 0 | 0 | 96 |
| 爆裂火药矢 `powder_bolt` | 1 / cast | 40 | 0 | 64 | 126 | 336 | 96 |
| 黑硝烟幕弹 `smokescreen` | 2 / cast | 0 | 36 | 64 | 0 | 336 | 96 |
| 滑步快装 `quick_slide` | 3 / cast | 0 | 0 | 64 | 0 | 0 | 96 |
| 灾厄谢幕礼炮 `curtain_salvo` | 4 / cast | 0 | 0 | 64 | 220 | 48 | 96 |

## 劫掠兽 `ravager`

[四维参考板](art-concepts-v7-monsters/skill-vfx/25-ravager-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 摧城冲势 `cracks` | 0 / trait | 0 | 0 | 64 | 0 | 0 | 96 |
| 崩山角挑 `uppercut` | 1 / cast | 40 | 0 | 64 | 0 | 462 | 96 |
| 灾厄怒咆 `poppy` | 2 / cast | 40 | 0 | 64 | 0 | 462 | 96 |
| 铁额御矢 `repair` | 3 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 破城狂奔 `watch` | 4 / cast | 40 | 0 | 64 | 0 | 462 | 96 |

## 蠹虫 `silverfish`

[四维参考板](art-concepts-v7-monsters/skill-vfx/26-silverfish-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 岩纹潜匿 `hide` | 0 / sneak | 0 | 0 | 0 | 0 | 0 | 0 |
| 蚀灵碎颚 `gnaw` | 1 / cast | 40 | 0 | 64 | 0 | 462 | 96 |
| 岩隙虫群 `sidetrack` | 2 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 掀砖地陷 `masonry` | 3 / cast | 0 | 36 | 64 | 0 | 462 | 96 |
| 地脉崩裂 `fault` | 4 / cast | 40 | 0 | 64 | 0 | 462 | 96 |

## 骷髅 `skeleton`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/01-skeleton-v8-skill-forms.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 百步游弦 `notch` | 0 / attack | 0 | 0 | 48 | 0 | 0 | 96 |
| 回旋骨镖 `shaft` | 1 / cast | 40 | 0 | 48 | 48 | 0 | 96 |
| 反弦格挡 `shove` | 2 / cast | 0 | 0 | 26 | 0 | 0 | 96 |
| 疾骨连珠 `draw` | 3 / cast | 40 | 0 | 48 | 0 | 0 | 96 |
| 森白骨牢 `palisade` | 4 / cast | 0 | 92 | 48 | 0 | 646 | 96 |
| 疾骨连珠 · 骨矢 `draw_impact` | 0 / attack | 0 | 0 | 48 | 0 | 0 | 96 |
| 反弦格挡 · 回射 `skeleton_counter_v9` | 0 / shield_absorbed | 0 | 0 | 48 | 0 | 0 | 96 |

## 骷髅马骑兵 `skeleton_horse_rider`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/27-skeleton-horse-rider-v8-skill-forms.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 雷蹄驰势 `soot` | 0 / trait | 0 | 0 | 64 | 0 | 0 | 96 |
| 燎原旋矛 `edge` | 1 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 玄甲盾冲 `sidestep` | 3 / cast | 0 | 0 | 64 | 0 | 182 | 96 |
| 奔雷策马 `scabbard` | 2 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 雷霆绝命冲 `sentence` | 4 / cast | 40 | 0 | 64 | 0 | 550 | 96 |

## 史莱姆 `slime`

[四维参考板](art-concepts-v7-monsters/skill-vfx/28-slime-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 活性遗胶 `molt` | 0 / hurt | 0 | 0 | 64 | 0 | 234 | 96 |
| 斥力弹掌 `bank_shot` | 1 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 泰山压顶 `body_slam` | 2 / cast | 0 | 36 | 64 | 0 | 234 | 96 |
| 奇趣弹床 `springboard` | 3 / cast | 0 | 36 | 64 | 0 | 276 | 96 |
| 五裂大坠击 `quiver` | 4 / cast | 0 | 0 | 64 | 0 | 234 | 96 |
| 五裂大坠击 · 分裂胶团 `quiver_fragment` | 0 / linked_area | 0 | 0 | 64 | 94 | 234 | 96 |

## 蜘蛛 `spider`

[四维参考板](art-concepts-v7-monsters/skill-vfx/29-spider-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 飞檐暗袭 `feet` | 0 / sneak | 0 | 0 | 0 | 0 | 0 | 0 |
| 掠影扑杀 `pounce` | 1 / cast | 0 | 36 | 56 | 0 | 702 | 56 |
| 缚魂蛛丝 `spool` | 2 / cast | 40 | 0 | 56 | 56 | 0 | 56 |
| 金蝉蜕影 `molt` | 3 / cast | 0 | 0 | 56 | 0 | 0 | 56 |
| 血网天罗 `snare` | 4 / cast | 0 | 36 | 56 | 0 | 702 | 56 |
| 飞檐暗袭 · 破隐一击 `ambush_hit_v6` | 0 / attack | 0 | 0 | 56 | 0 | 0 | 56 |

## 蜘蛛骑士 `spider_jockey`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/30-spider-jockey-v8-icons.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 人蛛合狩 `notch` | 0 / attack | 0 | 0 | 56 | 0 | 0 | 56 |
| 缚网回旋箭 `shaft` | 1 / cast | 40 | 0 | 56 | 56 | 0 | 56 |
| 捕猎网阱 `shove` | 2 / cast | 40 | 0 | 56 | 0 | 702 | 56 |
| 织网腾跃 `draw` | 3 / cast | 0 | 0 | 56 | 0 | 702 | 56 |
| 天罗狩猎带 `palisade` | 4 / cast | 40 | 0 | 56 | 0 | 300 | 56 |
| 人蛛合狩 · 攀壁 `wall_ride_v6` | 0 / sneak | 0 | 0 | 0 | 0 | 0 | 0 |

## 流浪者 `stray`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/31-stray-v8-icons.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 凛霜吐息 `rime` | 0 / offensive_hit | 0 | 0 | 64 | 0 | 0 | 96 |
| 穿云寒矢 `fletch` | 1 / cast | 40 | 0 | 64 | 86 | 0 | 96 |
| 玄冰障壁 `iceblind` | 2 / cast | 40 | 0 | 64 | 0 | 38 | 96 |
| 极地朔风 `snowshoe` | 3 / cast | 40 | 0 | 64 | 0 | 528 | 528 |
| 凛冬冰墓 `thaw` | 4 / cast | 0 | 64 | 64 | 0 | 272 | 96 |
| 凛霜吐息 · 霜矢 `frost_third_hit` | 0 / attack | 0 | 0 | 64 | 0 | 0 | 96 |

## 坚守者 `warden`

[四维参考板](art-concepts/skill-vfx/07-warden-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 深暗回响 `vibration` | 0 / area | 0 | 0 | 0 | 0 | 0 | 0 |
| 撼地盲叩 `tap` | 1 / cast | 40 | 0 | 64 | 0 | 190 | 96 |
| 幽匿听井 `listen` | 2 / cast | 40 | 0 | 64 | 0 | 190 | 96 |
| 循声索命 `pursue` | 3 / cast | 40 | 0 | 44 | 0 | 0 | 96 |
| 贯岩灭世音爆 `sonic` | 4 / cast | 40 | 44 | 64 | 0 | 190 | 96 |

## 凋零 `wither`

[四维参考板](art-concepts-v7-monsters/skill-vfx/05-wither-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 凋零蚀魂 `armor` | 0 / trait | 0 | 0 | 64 | 0 | 0 | 96 |
| 凋亡黑颅 `skull` | 1 / cast | 40 | 0 | 64 | 54 | 0 | 96 |
| 三首齐射 `chorus_skull` | 1 / variant | 40 | 0 | 64 | 54 | 0 | 96 |
| 摄魂禁言 `brand` | 2 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 焦骨冥障 `ward` | 3 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 三首葬魂曲 `storm` | 4 / cast | 0 | 36 | 64 | 0 | 190 | 96 |

## 凋零骷髅 `wither_skeleton`

[四维参考板](art-concepts/skill-vfx/32-wither-skeleton-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 焦骨凋刃 `soot` | 0 / attack | 0 | 0 | 64 | 0 | 0 | 96 |
| 残月炭斩 `edge` | 1 / cast | 0 | 64 | 64 | 0 | 182 | 96 |
| 卸刃回斩 `sidestep` | 2 / cast | 0 | 0 | 64 | 0 | 0 | 96 |
| 烬锋突刺 `scabbard` | 3 / cast | 0 | 36 | 64 | 0 | 182 | 96 |
| 丧钟裁决 `sentence` | 4 / cast | 0 | 36 | 64 | 0 | 182 | 96 |
| 卸刃回斩 · 反斩 `parry_counter` | 0 / shield_absorbed | 0 | 0 | 64 | 0 | 182 | 96 |

## 僵尸 `zombie`

[四维参考板](art-concepts/skill-vfx/02-zombie-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 不朽腐躯 `frenzy` | 0 / attack | 0 | 0 | 64 | 0 | 0 | 96 |
| 破障尸噬 `lunge` | 1 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 掘墓鬼爪 `rend` | 2 / cast | 0 | 36 | 64 | 0 | 462 | 96 |
| 腐甲奔袭 `ironhide` | 3 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 不灭尸潮 `carrion` | 4 / cast | 40 | 8 | 64 | 0 | 462 | 96 |
| 不朽腐躯 · 死战 `rot_resilience` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 僵尸猪灵 `zombified_piglin`

[四维参考板](art-concepts/skill-vfx/33-zombified-piglin-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 血债金契 `feud` | 0 / hurt | 0 | 0 | 64 | 0 | 0 | 96 |
| 讨债重斩 `sword` | 1 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 赤目怒嚎 `rally` | 2 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 索命金链 `drag` | 3 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 血债屠营阵 `warrant` | 4 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 血债金契 · 刃仇 `feud_return` | 0 / kill | 0 | 0 | 64 | 0 | 0 | 96 |
| 血债金契 · 追猎 `feud_pursuit` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 运行时边界

- 持续区域读取 `ClientRegions.Sample` 的实际中心、目标、朝向、年龄、蓄力倍率、拖线长度和引导时序。
- 掠夺者每支散矢、礼炮和架炮弹读取独立真实弹道租约；Q火药轨只使用实际撞墙/终点裁定后的起终点与长度，按实际3/12tick引信切换预警和燃爆。终章几何只接受服务端强化旗标。
- 弹体、拾取胶块和弹垫读取 `ClientObjects.Sample` 的实际运动段，不创建虚构命中或伤害。
- 命中独立保留每个确认落点；条件特效读取服务端确认的目标和层数，不猜附近敌人。
- 敌方叠层标记只读取服务端发给施加者本人的 PrivateMarks；其他视角不显示圈环或计数，受术者自己的 Debuff UI 保留真实层数与时间。
- 环形区域的预警与持续边界不随装饰脉冲缩放；真实地形单元在绘制前复核仍存在。
- 隐身、伪装和形态状态不添加泄露位置的环；护盾与 Buff 租约结束、换职、重载和换世界必须清理。
- 实机及多人验收仍须另行安排，不接受 EULA、不启动游戏、不把历史 beta.8 截图计入本批。
