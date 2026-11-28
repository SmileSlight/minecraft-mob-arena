# 逐技能 VFX 静态覆盖

由 `python3 fullmod/art/build_native_skill_scenes.py` 生成；`--check` 只读比对。

33 英雄、195 条技能记录、91 状态、8 类真实防护外观、5 类真实对象、4 个语义特效键。
Design v9 全33位使用按真实新规则裁定阶段的overlay；具象材质主效、实际区域/弹体与独立视觉寿命分开，取消的护盾、分身、召唤及多余位移外观移除。
16份怪物专属护盾租约场景读取真实护盾来源英雄，友方受盾者也保留来源轮廓；六类共享母板保留兼容回退。
完整阶段几何摘要有 157 组，单层最多 870 面，单阶段最多 1224 面。

本报告仅证明源码构造、精确 ID、阶段、参考资产与预算闭合，不证明 Minecraft Shader、多人可读性、帧率或图片逐像素还原。
自动记录可以显式复用本技能阶段；未知技能必须拒绝，不能按槽位回退为通用碎片。

阶段缩写：前=windup，警=warning，放=cast，弹=projectile，域=field，击=impact。数值是原生四边形面数，不是世界实体数。

## 蜜蜂 `bee`

[四维参考板](art-concepts-v7-monsters/skill-vfx/08-bee-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 采蜜 `nectar` | 0 / support_hit | 0 | 0 | 406 | 0 | 0 | 168 |
| 金粉撒 `dust` | 1 / cast | 310 | 0 | 112 | 0 | 1212 | 168 |
| 振翅护航 `wingbeat` | 2 / cast | 0 | 36 | 152 | 0 | 1014 | 168 |
| 繁花之圃 `flower` | 3 / cast | 40 | 0 | 112 | 0 | 1224 | 168 |
| 舍命护巢针 `sting` | 4 / cast | 72 | 0 | 280 | 0 | 1014 | 204 |

## 烈焰人 `blaze`

[四维参考板](art-concepts-v7-monsters/skill-vfx/09-blaze-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 过热回炉 `cage` | 0 / pulse | 0 | 0 | 186 | 0 | 0 | 96 |
| 三连火浪 `salvo` | 1 / cast | 0 | 8 | 132 | 0 | 672 | 168 |
| 高压排热 `updraft` | 2 / cast | 40 | 0 | 184 | 0 | 408 | 156 |
| 护体炉棒 `stoke` | 3 / cast | 40 | 0 | 832 | 0 | 0 | 176 |
| 开炉大喷射 `furnace` | 4 / cast | 108 | 44 | 232 | 0 | 848 | 160 |
| 高温炽燃 `heat_indicator_v6` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 洞穴蜘蛛 `cave_spider`

[四维参考板](art-concepts-v7-monsters/skill-vfx/10-cave-spider-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蚀骨毒 `poison` | 0 / attack | 0 | 0 | 88 | 0 | 0 | 92 |
| 萃毒咬 `pinch` | 1 / cast | 76 | 0 | 88 | 0 | 702 | 124 |
| 潜网疾行 `burrow` | 2 / cast | 0 | 0 | 104 | 0 | 0 | 56 |
| 毒囊 `sac` | 3 / cast | 0 | 72 | 96 | 0 | 912 | 128 |
| 剧毒爆脉 `mine` | 4 / cast | 40 | 0 | 152 | 0 | 474 | 92 |

## 闪电苦力怕 `charged_creeper`

[四维参考板](art-concepts-v7-monsters/skill-vfx/11-charged-creeper-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 雷电怒壳 `fuse` | 0 / attack | 0 | 0 | 124 | 0 | 0 | 96 |
| 感电爆 `spark` | 1 / cast | 240 | 0 | 96 | 0 | 896 | 168 |
| 雷弧穿刺 `leap` | 2 / cast | 0 | 8 | 96 | 0 | 616 | 144 |
| 泄压黑盾 `defuse` | 3 / cast | 40 | 0 | 346 | 0 | 0 | 168 |
| 天雷十字审判 `overload` | 4 / cast | 12 | 24 | 96 | 0 | 816 | 180 |
| 静电弧 `anger_hit` | 0 / area | 0 | 0 | 0 | 0 | 0 | 256 |
| 受击积怒 `anger_hurt` | 0 / hurt | 0 | 0 | 124 | 0 | 0 | 96 |

## 苦力怕 `creeper`

[四维参考板](art-concepts-v7-monsters/skill-vfx/03-creeper-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 引信 `fuse` | 0 / attack | 0 | 0 | 124 | 0 | 0 | 96 |
| 火药爆 `spark` | 1 / cast | 112 | 36 | 64 | 0 | 480 | 168 |
| 炽燃疾冲 `leap` | 2 / cast | 0 | 36 | 112 | 0 | 40 | 96 |
| 高压壳 `defuse` | 3 / cast | 88 | 0 | 528 | 0 | 0 | 96 |
| 十字过载核心 `overload` | 4 / cast | 0 | 24 | 64 | 0 | 624 | 180 |
| 受击引燃 `anger_hurt` | 0 / hurt | 0 | 0 | 124 | 0 | 0 | 96 |

## 溺尸 `drowned`

[四维参考板](art-concepts/skill-vfx/13-drowned-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 巡礁 `shoal` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |
| 掷锚戟 `tines` | 1 / cast | 0 | 90 | 118 | 0 | 524 | 192 |
| 激流突 `riptide` | 2 / cast | 0 | 0 | 208 | 0 | 432 | 186 |
| 返潮护盾 `shore` | 3 / cast | 40 | 0 | 92 | 0 | 556 | 114 |
| 引雷三叉戟 `surge` | 4 / cast | 52 | 0 | 90 | 0 | 0 | 344 |
| 潮汐区 `drowned_tide_v6` | 0 / linked_area | 0 | 0 | 64 | 0 | 572 | 96 |

## 远古守卫者 `elder_guardian`

[四维参考板](art-concepts-v7-monsters/skill-vfx/06-elder-guardian-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 海晶棘 `spines` | 0 / hurt | 0 | 0 | 208 | 0 | 0 | 96 |
| 深渊凝视 `ray` | 1 / cast | 64 | 36 | 64 | 0 | 108 | 168 |
| 神殿围礁 `reef` | 2 / cast | 48 | 0 | 64 | 0 | 58 | 96 |
| 潮甲护佑 `warding_tide` | 3 / cast | 40 | 0 | 124 | 0 | 330 | 168 |
| 深海大潮眼 `sanctum` | 4 / cast | 54 | 0 | 64 | 0 | 728 | 96 |

## 末影龙 `ender_dragon`

[四维参考板](art-concepts-v7-monsters/skill-vfx/04-ender-dragon-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 晶巢龙鳞 `crystal` | 0 / trait | 0 | 0 | 196 | 0 | 0 | 96 |
| 龙息 `breath` | 1 / cast | 88 | 0 | 64 | 0 | 532 | 96 |
| 裂晶咬 `landed_jaws` | 1 / variant | 40 | 0 | 152 | 0 | 174 | 104 |
| 掠空 `sweep` | 2 / cast | 0 | 0 | 208 | 0 | 0 | 96 |
| 震巢翼风 `seam` | 2 / variant | 120 | 0 | 64 | 0 | 848 | 96 |
| 栖落切换 `glide` | 3 / cast | 0 | 0 | 100 | 0 | 0 | 96 |
| 终界大裂隙 `cloud` | 4 / cast | 0 | 8 | 64 | 0 | 344 | 96 |
| 裂晶余震 `crystal_followup` | 0 / offensive_hit | 0 | 0 | 78 | 0 | 0 | 110 |

## 末影人 `enderman`

[四维参考板](art-concepts/skill-vfx/14-enderman-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 裂隙回响 `gaze` | 0 / basic_hit_or_blink | 0 | 0 | 64 | 0 | 0 | 96 |
| 虚空背袭 `ambush` | 1 / cast | 0 | 0 | 64 | 0 | 0 | 96 |
| 攫砖 `borrow` | 2 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 影掷 `hurl` | 2 / variant | 40 | 0 | 64 | 116 | 0 | 96 |
| 紫雾留影 `afterimage` | 3 / cast | 0 | 0 | 64 | 0 | 0 | 96 |
| 归影 `return_image` | 3 / variant | 0 | 0 | 64 | 0 | 0 | 96 |
| 末地夜庭公审 `court` | 4 / cast | 40 | 0 | 64 | 0 | 190 | 96 |
| 夜庭 · 折影 `frenzy_step` | 1 / variant | 0 | 0 | 64 | 0 | 0 | 96 |
| 裂隙收割 `rift_return` | 0 / kill | 0 | 0 | 64 | 0 | 0 | 96 |

## 恶魂 `ghast`

[四维参考板](art-concepts-v7-monsters/skill-vfx/15-ghast-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 还泪 `return_to_sender` | 0 / trait | 0 | 0 | 64 | 0 | 0 | 96 |
| 悲恸泣弹 `tear` | 1 / cast | 40 | 0 | 40 | 226 | 0 | 96 |
| 空哭诱饵 `feint` | 2 / cast | 0 | 0 | 40 | 226 | 0 | 96 |
| 幽烟虚行 `updraft` | 3 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 三声长恸 `salvo` | 4 / cast | 40 | 36 | 40 | 226 | 336 | 96 |

## 守卫者 `guardian`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/16-guardian-v8-icons.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 海晶逆刺 `quill` | 0 / hurt | 0 | 0 | 64 | 0 | 0 | 96 |
| 棱光射线 `thread` | 1 / cast | 40 | 36 | 64 | 0 | 44 | 96 |
| 海晶聚焦 `flick` | 2 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 逆鳞震刺 `scale` | 3 / cast | 40 | 0 | 64 | 0 | 324 | 96 |
| 棱镜折光廊 `prism` | 4 / cast | 40 | 0 | 64 | 0 | 44 | 96 |

## 铁傀儡 `iron_golem`

[四维参考板](art-concepts/skill-vfx/17-iron-golem-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 裂纹铁躯 `cracks` | 0 / trait | 0 | 0 | 82 | 0 | 0 | 120 |
| 铁拳升空 `uppercut` | 1 / cast | 0 | 44 | 82 | 0 | 462 | 120 |
| 虞美人之誓 `poppy` | 2 / cast | 40 | 0 | 82 | 0 | 462 | 120 |
| 锻铁震修 `repair` | 3 / cast | 40 | 0 | 82 | 0 | 462 | 120 |
| 铁腕绝对镇压 `watch` | 4 / cast | 0 | 0 | 82 | 0 | 462 | 120 |

## 杀人兔 `killer_rabbit`

[四维参考板](art-concepts-v7-monsters/skill-vfx/18-killer-rabbit-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 嗜血续跳 `belly` | 0 / kill | 0 | 0 | 64 | 0 | 0 | 96 |
| 跃咬 `roll` | 1 / cast | 0 | 36 | 64 | 0 | 182 | 96 |
| 噬喉 `nap` | 2 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 脱刃步 `sneeze` | 3 / cast | 0 | 0 | 64 | 0 | 0 | 96 |
| 赤瞳断头斩 `grove` | 4 / cast | 40 | 0 | 64 | 0 | 182 | 96 |

## 岩浆怪 `magma_cube`

[四维参考板](art-concepts-v7-monsters/skill-vfx/19-magma-cube-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 熔核溅射 `hearth` | 0 / linked_area | 0 | 0 | 64 | 0 | 336 | 96 |
| 重压拍 `splash` | 1 / cast | 40 | 0 | 64 | 0 | 336 | 96 |
| 熔岩弹簧 `spring` | 2 / cast | 0 | 36 | 64 | 0 | 336 | 96 |
| 炽流喷口 `vent` | 3 / cast | 40 | 0 | 64 | 0 | 336 | 96 |
| 火山口大爆发 `caldera` | 4 / cast | 0 | 64 | 64 | 0 | 336 | 96 |

## 变异巨尸 `mutant_zombie`

[四维参考板](art-concepts/skill-vfx/20-mutant-zombie-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 巨躯狂化 `frenzy` | 0 / health_spent | 0 | 0 | 64 | 0 | 0 | 96 |
| 巨臂重锤 `lunge` | 1 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 抛石 `rend` | 2 / cast | 0 | 36 | 64 | 0 | 462 | 96 |
| 吞腐再生 `ironhide` | 3 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 三连撼地狂砸 `carrion` | 4 / cast | 0 | 0 | 64 | 0 | 462 | 96 |

## 熊猫 `panda`

[四维参考板](art-concepts-v7-monsters/skill-vfx/21-panda-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 太极劲 `belly` | 0 / hurt | 0 | 0 | 64 | 0 | 0 | 96 |
| 滚滚冲 `roll` | 1 / cast | 40 | 0 | 64 | 0 | 300 | 96 |
| 醉卧太极 `nap` | 2 / cast | 40 | 36 | 64 | 0 | 300 | 96 |
| 大喷嚏 `sneeze` | 3 / cast | 40 | 0 | 64 | 0 | 300 | 96 |
| 翠竹困阵 `grove` | 4 / cast | 40 | 0 | 64 | 0 | 300 | 96 |
| 反手重拳 `tai_chi_strike` | 0 / attack | 0 | 0 | 64 | 0 | 0 | 96 |

## 幻翼 `phantom`

[四维参考板](art-concepts-v7-monsters/skill-vfx/22-phantom-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 猎夜瞳 `nightfall` | 0 / offensive_hit | 0 | 0 | 64 | 0 | 0 | 96 |
| 掠翼升 `climb` | 1 / cast | 0 | 0 | 64 | 0 | 0 | 96 |
| 俯冲裂斩 `dive` | 3 / cast | 0 | 36 | 64 | 0 | 240 | 96 |
| 催眠翼尘 `bank` | 2 / cast | 0 | 36 | 64 | 0 | 240 | 96 |
| 暗翼空袭 `flyby` | 4 / cast | 0 | 0 | 64 | 0 | 240 | 96 |

## 猪灵 `piglin`

[四维参考板](art-concepts/skill-vfx/23-piglin-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 黑石钱袋 `nugget` | 0 / attack | 0 | 0 | 82 | 0 | 0 | 120 |
| 穿甲弩 `bolt` | 1 / cast | 40 | 0 | 82 | 44 | 0 | 120 |
| 以物易物 `barter` | 2 / cast | 40 | 0 | 82 | 0 | 0 | 120 |
| 黄金通缉 `warrant` | 3 / cast | 40 | 0 | 82 | 0 | 0 | 120 |
| 堡垒总清算 `payout` | 4 / cast | 40 | 0 | 82 | 0 | 182 | 120 |
| 易物 · 禁金矢 `bargain_bolt` | 1 / variant | 40 | 0 | 82 | 122 | 0 | 120 |
| 易物 · 抗火盾 `bargain_ward` | 2 / variant | 40 | 0 | 82 | 0 | 0 | 120 |
| 易物 · 珍珠闪 `bargain_pearl` | 3 / variant | 0 | 0 | 82 | 0 | 0 | 120 |
| 黑石钱袋 · 击杀收入 `credit_return` | 0 / kill | 0 | 0 | 82 | 0 | 0 | 120 |

## 猪灵蛮兵 `piglin_brute`

[四维参考板](art-concepts/skill-vfx/24-piglin-brute-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 裂盾刃 `breach` | 0 / attack | 0 | 0 | 82 | 0 | 0 | 120 |
| 破盾巨斧 `axe` | 1 / cast | 40 | 0 | 82 | 0 | 182 | 120 |
| 重踏 `stamp` | 2 / cast | 40 | 0 | 82 | 0 | 182 | 120 |
| 蛮横强突 `stride` | 3 / cast | 0 | 0 | 82 | 0 | 0 | 120 |
| 赤金狂战嚎 `fervor` | 4 / cast | 40 | 0 | 82 | 0 | 182 | 120 |
| 裂盾刃 · 受击怒气 `anger_hurt` | 0 / hurt | 0 | 0 | 82 | 0 | 0 | 120 |
| 裂盾刃 · 赤金狂呼 `full_anger` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 掠夺者 `pillager`

[四维参考板](art-concepts/skill-vfx/34-pillager-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 四膛弹仓 `magazine` | 0 / trait | 0 | 0 | 64 | 0 | 0 | 96 |
| 爆裂礼花矢 `powder_bolt` | 1 / cast | 40 | 0 | 64 | 126 | 336 | 96 |
| 黑火药烟幕筒 `smokescreen` | 2 / cast | 0 | 36 | 64 | 0 | 336 | 96 |
| 滑步装填 `quick_slide` | 3 / cast | 0 | 0 | 64 | 0 | 0 | 96 |
| 灾厄礼炮齐射 `curtain_salvo` | 4 / cast | 0 | 0 | 64 | 220 | 48 | 96 |

## 劫掠兽 `ravager`

[四维参考板](art-concepts-v7-monsters/skill-vfx/25-ravager-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蛮角冲势 `cracks` | 0 / trait | 0 | 0 | 64 | 0 | 0 | 96 |
| 双角挑 `uppercut` | 1 / cast | 40 | 0 | 64 | 0 | 462 | 96 |
| 灾厄狂哮 `poppy` | 2 / cast | 40 | 0 | 64 | 0 | 462 | 96 |
| 铁眉御矢 `repair` | 3 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 破城狂奔 `watch` | 4 / cast | 40 | 0 | 64 | 0 | 462 | 96 |

## 蠹虫 `silverfish`

[四维参考板](art-concepts-v7-monsters/skill-vfx/26-silverfish-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 石纹匿 `hide` | 0 / sneak | 0 | 0 | 0 | 0 | 0 | 0 |
| 碎岩颚 `gnaw` | 1 / cast | 40 | 0 | 64 | 0 | 462 | 96 |
| 缝隙唤蠹 `sidetrack` | 2 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 震砖掀 `masonry` | 3 / cast | 0 | 36 | 64 | 0 | 462 | 96 |
| 石隙大断层 `fault` | 4 / cast | 40 | 0 | 64 | 0 | 462 | 96 |

## 骷髅 `skeleton`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/01-skeleton-v8-skill-forms.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 七步穿杨 `notch` | 0 / attack | 0 | 0 | 48 | 0 | 0 | 96 |
| 折返镖 `shaft` | 1 / cast | 40 | 0 | 48 | 48 | 0 | 96 |
| 折骨反制 `shove` | 2 / cast | 0 | 0 | 26 | 0 | 0 | 96 |
| 连弦箭雨 `draw` | 3 / cast | 40 | 0 | 48 | 0 | 0 | 96 |
| 骨桩阵 `palisade` | 4 / cast | 0 | 92 | 48 | 0 | 646 | 96 |
| 连弦骨矢 `draw_impact` | 0 / attack | 0 | 0 | 48 | 0 | 0 | 96 |
| 折骨反斩 `skeleton_counter_v9` | 0 / shield_absorbed | 0 | 0 | 48 | 0 | 0 | 96 |

## 骷髅马骑兵 `skeleton_horse_rider`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/27-skeleton-horse-rider-v8-skill-forms.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 雷蹄惯性 `soot` | 0 / trait | 0 | 0 | 64 | 0 | 0 | 96 |
| 策马旋矛 `edge` | 1 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 铁骑盾冲 `sidestep` | 3 / cast | 0 | 0 | 64 | 0 | 182 | 96 |
| 雷蹄疾驰 `scabbard` | 2 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 雷暴绝命骑冲 `sentence` | 4 / cast | 40 | 0 | 64 | 0 | 550 | 96 |

## 史莱姆 `slime`

[四维参考板](art-concepts-v7-monsters/skill-vfx/28-slime-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 遗胶 `molt` | 0 / hurt | 0 | 0 | 64 | 0 | 234 | 96 |
| 弹性重击 `bank_shot` | 1 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 压顶 `body_slam` | 2 / cast | 0 | 36 | 64 | 0 | 234 | 96 |
| 奇趣弹床 `springboard` | 3 / cast | 0 | 36 | 64 | 0 | 276 | 96 |
| 五裂坠击 `quiver` | 4 / cast | 0 | 0 | 64 | 0 | 234 | 96 |
| 五裂坠击·凝胶分体 `quiver_fragment` | 0 / linked_area | 0 | 0 | 64 | 94 | 234 | 96 |

## 蜘蛛 `spider`

[四维参考板](art-concepts-v7-monsters/skill-vfx/29-spider-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 攀壁 `feet` | 0 / sneak | 0 | 0 | 0 | 0 | 0 | 0 |
| 伏檐扑 `pounce` | 1 / cast | 0 | 36 | 56 | 0 | 702 | 56 |
| 抽丝缚 `spool` | 2 / cast | 40 | 0 | 56 | 56 | 0 | 56 |
| 金蝉空蜕 `molt` | 3 / cast | 0 | 0 | 56 | 0 | 0 | 56 |
| 天罗大蛛网 `snare` | 4 / cast | 0 | 36 | 56 | 0 | 702 | 56 |
| 伏击 `ambush_hit_v6` | 0 / attack | 0 | 0 | 56 | 0 | 0 | 56 |

## 蜘蛛骑士 `spider_jockey`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/30-spider-jockey-v8-icons.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 人蛛协猎 `notch` | 0 / attack | 0 | 0 | 56 | 0 | 0 | 56 |
| 缚网折箭 `shaft` | 1 / cast | 40 | 0 | 56 | 56 | 0 | 56 |
| 猎蛛网阱 `shove` | 2 / cast | 40 | 0 | 56 | 0 | 702 | 56 |
| 蛛跃换位 `draw` | 3 / cast | 0 | 0 | 56 | 0 | 702 | 56 |
| 绝路天罗围猎 `palisade` | 4 / cast | 40 | 0 | 56 | 0 | 300 | 56 |
| 猎蛛攀壁 `wall_ride_v6` | 0 / sneak | 0 | 0 | 0 | 0 | 0 | 0 |

## 流浪者 `stray`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/31-stray-v8-icons.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 寒霜息 `rime` | 0 / offensive_hit | 0 | 0 | 64 | 0 | 0 | 96 |
| 追猎寒箭 `fletch` | 1 / cast | 40 | 0 | 64 | 86 | 0 | 96 |
| 冰镜 `iceblind` | 2 / cast | 40 | 0 | 64 | 0 | 38 | 96 |
| 极地霜风 `snowshoe` | 3 / cast | 40 | 0 | 64 | 0 | 528 | 528 |
| 凛冬冻墓 `thaw` | 4 / cast | 0 | 64 | 64 | 0 | 272 | 96 |
| 寒霜三环 `frost_third_hit` | 0 / attack | 0 | 0 | 64 | 0 | 0 | 96 |

## 坚守者 `warden`

[四维参考板](art-concepts/skill-vfx/07-warden-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 听声辨位 `vibration` | 0 / area | 0 | 0 | 0 | 0 | 0 | 0 |
| 裂地叩 `tap` | 1 / cast | 40 | 0 | 64 | 0 | 190 | 96 |
| 幽匿听井 `listen` | 2 / cast | 40 | 0 | 64 | 0 | 190 | 96 |
| 循声索 `pursue` | 3 / cast | 40 | 0 | 44 | 0 | 0 | 96 |
| 贯岩音爆 `sonic` | 4 / cast | 40 | 44 | 64 | 0 | 190 | 96 |

## 凋零 `wither`

[四维参考板](art-concepts-v7-monsters/skill-vfx/05-wither-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 凋零蚀魂 `armor` | 0 / trait | 0 | 0 | 64 | 0 | 0 | 96 |
| 凋亡黑颅 `skull` | 1 / cast | 40 | 0 | 64 | 54 | 0 | 96 |
| 三首魂颅 `chorus_skull` | 1 / variant | 40 | 0 | 64 | 54 | 0 | 96 |
| 摄魂禁言 `brand` | 2 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 焦黑骨盾 `ward` | 3 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 三首葬魂曲 `storm` | 4 / cast | 0 | 36 | 64 | 0 | 190 | 96 |

## 凋零骷髅 `wither_skeleton`

[四维参考板](art-concepts/skill-vfx/32-wither-skeleton-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蚀骨凋刃 `soot` | 0 / attack | 0 | 0 | 64 | 0 | 0 | 96 |
| 月轮斩 `edge` | 1 / cast | 0 | 64 | 64 | 0 | 182 | 96 |
| 收剑格挡 `sidestep` | 2 / cast | 0 | 0 | 64 | 0 | 0 | 96 |
| 烬刃突刺 `scabbard` | 3 / cast | 0 | 36 | 64 | 0 | 182 | 96 |
| 丧钟大裁决 `sentence` | 4 / cast | 0 | 36 | 64 | 0 | 182 | 96 |
| 收剑反斩 `parry_counter` | 0 / shield_absorbed | 0 | 0 | 64 | 0 | 182 | 96 |

## 僵尸 `zombie`

[四维参考板](art-concepts/skill-vfx/02-zombie-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 腐朽不屈 `frenzy` | 0 / attack | 0 | 0 | 64 | 0 | 0 | 96 |
| 破门咬 `lunge` | 1 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 掘墓爪 `rend` | 2 / cast | 0 | 36 | 64 | 0 | 462 | 96 |
| 腐甲狂行 `ironhide` | 3 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 尸潮过境 `carrion` | 4 / cast | 40 | 8 | 64 | 0 | 462 | 96 |
| 腐躯韧性 `rot_resilience` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 僵尸猪灵 `zombified_piglin`

[四维参考板](art-concepts/skill-vfx/33-zombified-piglin-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 血仇 `feud` | 0 / hurt | 0 | 0 | 64 | 0 | 0 | 96 |
| 讨债金斩 `sword` | 1 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 红眼怒吼 `rally` | 2 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 索命金链 `drag` | 3 / cast | 40 | 0 | 64 | 0 | 0 | 96 |
| 怒群踏营 `warrant` | 4 / cast | 40 | 0 | 64 | 0 | 182 | 96 |
| 雪恨 `feud_return` | 0 / kill | 0 | 0 | 64 | 0 | 0 | 96 |
| 追仇 `feud_pursuit` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 运行时边界

- 持续区域读取 `ClientRegions.Sample` 的实际中心、目标、朝向、年龄、蓄力倍率、拖线长度和引导时序。
- 掠夺者每支散矢、礼炮和架炮弹读取独立真实弹道租约；Q火药轨只使用实际撞墙/终点裁定后的起终点与长度，按实际3/12tick引信切换预警和燃爆。终章几何只接受服务端强化旗标。
- 弹体、拾取胶块和弹垫读取 `ClientObjects.Sample` 的实际运动段，不创建虚构命中或伤害。
- 命中独立保留每个确认落点；条件特效读取服务端确认的目标和层数，不猜附近敌人。
- 敌方叠层标记只读取服务端发给施加者本人的 PrivateMarks；其他视角不显示圈环或计数，受术者自己的 Debuff UI 保留真实层数与时间。
- 环形区域的预警与持续边界不随装饰脉冲缩放；真实地形单元在绘制前复核仍存在。
- 隐身、伪装和形态状态不添加泄露位置的环；护盾与 Buff 租约结束、换职、重载和换世界必须清理。
- 实机及多人验收仍须另行安排，不接受 EULA、不启动游戏、不把历史 beta.8 截图计入本批。
