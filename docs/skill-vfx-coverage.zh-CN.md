# 逐技能 VFX 静态覆盖

由 `python3 fullmod/art/build_native_skill_scenes.py` 生成；`--check` 只读比对。

34 英雄、199 条技能记录、101 状态、7 类真实防护外观、7 类真实对象、4 个语义特效键。
Design v8 全34位使用按真实新规则裁定阶段的overlay；既有具象mesh保留，取消的护盾、分身、召唤及多余位移外观移除。
16份怪物专属护盾租约场景读取真实护盾来源英雄，友方受盾者也保留来源轮廓；六类共享母板保留兼容回退。
完整阶段几何摘要有 183 组，单层最多 870 面，单阶段最多 1374 面。

本报告仅证明源码构造、精确 ID、阶段、参考资产与预算闭合，不证明 Minecraft Shader、多人可读性、帧率或图片逐像素还原。
自动记录可以显式复用本技能阶段；未知技能必须拒绝，不能按槽位回退为通用碎片。

阶段缩写：前=windup，警=warning，放=cast，弹=projectile，域=field，击=impact。数值是原生四边形面数，不是世界实体数。

## 蜜蜂 `bee`

[四维参考板](art-concepts-v7-monsters/skill-vfx/08-bee-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 采蜜 `nectar` | 0 / support_hit | 0 | 0 | 342 | 0 | 0 | 72 |
| 金粉撒 `dust` | 1 / cast | 270 | 0 | 58 | 0 | 270 | 72 |
| 振翅护航 `wingbeat` | 2 / cast | 0 | 36 | 88 | 0 | 144 | 72 |
| 繁花之圃 `flower` | 3 / cast | 58 | 0 | 58 | 0 | 984 | 72 |
| 舍命护巢针 `sting` | 4 / cast | 32 | 0 | 216 | 0 | 144 | 108 |

## 烈焰人 `blaze`

[四维参考板](art-concepts-v7-monsters/skill-vfx/09-blaze-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 过热回炉 `cage` | 0 / pulse | 0 | 0 | 236 | 0 | 0 | 48 |
| 三连火浪 `salvo` | 1 / cast | 0 | 8 | 28 | 0 | 336 | 162 |
| 高压排热 `updraft` | 2 / cast | 168 | 0 | 28 | 0 | 28 | 28 |
| 护体炉棒 `stoke` | 3 / cast | 168 | 0 | 768 | 0 | 0 | 164 |
| 开炉大喷射 `furnace` | 4 / cast | 152 | 44 | 252 | 0 | 512 | 148 |
| 高温炽燃 `heat_indicator_v6` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 洞穴蜘蛛 `cave_spider`

[四维参考板](art-concepts-v7-monsters/skill-vfx/10-cave-spider-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蚀骨毒 `poison` | 0 / attack | 0 | 0 | 32 | 0 | 0 | 36 |
| 萃毒咬 `pinch` | 1 / cast | 36 | 0 | 32 | 0 | 32 | 124 |
| 暗隙穿 `burrow` | 2 / cast | 0 | 0 | 140 | 0 | 0 | 78 |
| 毒囊 `sac` | 3 / cast | 0 | 36 | 84 | 0 | 114 | 186 |
| 剧毒爆脉 `mine` | 4 / cast | 84 | 0 | 84 | 0 | 246 | 92 |

## 闪电苦力怕 `charged_creeper`

[四维参考板](art-concepts-v7-monsters/skill-vfx/11-charged-creeper-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 雷电怒壳 `fuse` | 0 / attack | 0 | 0 | 156 | 0 | 0 | 48 |
| 感电爆 `spark` | 1 / cast | 320 | 0 | 24 | 0 | 144 | 126 |
| 雷弧穿刺 `leap` | 2 / cast | 0 | 8 | 24 | 0 | 64 | 48 |
| 泄压黑盾 `defuse` | 3 / cast | 48 | 0 | 24 | 0 | 0 | 24 |
| 天雷十字审判 `overload` | 4 / cast | 0 | 24 | 24 | 0 | 264 | 204 |
| 静电弧 `anger_hit` | 0 / area | 0 | 0 | 156 | 0 | 24 | 48 |
| 受击积怒 `anger_hurt` | 0 / hurt | 0 | 0 | 156 | 0 | 0 | 48 |

## 鸡骑士 `chicken_jockey`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/12-chicken-jockey-v8-skill-forms.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 疾羽风行 `frenzy` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |
| 三连啄 `lunge` | 1 / cast | 0 | 36 | 252 | 0 | 40 | 126 |
| 唤鸡围堵 `rend` | 2 / cast | 40 | 0 | 408 | 0 | 0 | 72 |
| 羽潮疾行 `ironhide` | 3 / cast | 40 | 0 | 40 | 0 | 0 | 40 |
| 战鸡大狂潮 `carrion` | 4 / cast | 40 | 0 | 40 | 0 | 260 | 120 |

## 苦力怕 `creeper`

[四维参考板](art-concepts-v7-monsters/skill-vfx/03-creeper-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 引信 `fuse` | 0 / attack | 0 | 0 | 156 | 0 | 0 | 50 |
| 火药爆 `spark` | 1 / cast | 192 | 36 | 30 | 0 | 144 | 126 |
| 炽燃疾冲 `leap` | 2 / cast | 0 | 36 | 30 | 0 | 30 | 30 |
| 高压壳 `defuse` | 3 / cast | 48 | 0 | 464 | 0 | 0 | 96 |
| 十字过载核心 `overload` | 4 / cast | 0 | 24 | 30 | 0 | 288 | 204 |
| 受击引燃 `anger_hurt` | 0 / hurt | 0 | 0 | 156 | 0 | 0 | 50 |

## 溺尸 `drowned`

[四维参考板](art-concepts/skill-vfx/13-drowned-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 巡礁 `shoal` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |
| 掷锚戟 `tines` | 1 / cast | 0 | 90 | 54 | 0 | 236 | 332 |
| 激流突 `riptide` | 2 / cast | 0 | 0 | 276 | 0 | 144 | 90 |
| 返潮护盾 `shore` | 3 / cast | 296 | 0 | 28 | 0 | 296 | 138 |
| 引雷三叉戟 `surge` | 4 / cast | 120 | 0 | 24 | 0 | 0 | 56 |
| 潮汐区 `drowned_tide_v6` | 0 / linked_area | 0 | 0 | 24 | 0 | 284 | 16 |

## 远古守卫者 `elder_guardian`

[四维参考板](art-concepts-v7-monsters/skill-vfx/06-elder-guardian-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 海晶棘 `spines` | 0 / hurt | 0 | 0 | 204 | 0 | 0 | 48 |
| 深渊凝视 `ray` | 1 / cast | 24 | 36 | 24 | 0 | 88 | 136 |
| 神殿升礁 `reef` | 2 / cast | 8 | 0 | 24 | 0 | 0 | 108 |
| 潮甲护佑 `warding_tide` | 3 / cast | 12 | 0 | 60 | 0 | 6 | 132 |
| 深海大潮眼 `sanctum` | 4 / cast | 14 | 0 | 24 | 0 | 548 | 260 |

## 末影龙 `ender_dragon`

[四维参考板](art-concepts-v7-monsters/skill-vfx/04-ender-dragon-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 晶巢龙鳞 `crystal` | 0 / trait | 0 | 0 | 138 | 0 | 0 | 96 |
| 龙息 `breath` | 1 / cast | 48 | 0 | 40 | 0 | 422 | 128 |
| 裂晶咬 `landed_jaws` | 1 / variant | 8 | 0 | 88 | 0 | 40 | 80 |
| 掠空 `sweep` | 2 / cast | 0 | 0 | 144 | 0 | 0 | 120 |
| 震巢翼风 `seam` | 2 / variant | 80 | 0 | 40 | 0 | 160 | 64 |
| 栖落切换 `glide` | 3 / cast | 0 | 0 | 40 | 0 | 0 | 40 |
| 终界大裂隙 `cloud` | 4 / cast | 0 | 8 | 40 | 0 | 310 | 134 |
| 裂晶余震 `crystal_followup` | 0 / offensive_hit | 0 | 0 | 14 | 0 | 0 | 110 |

## 末影人 `enderman`

[四维参考板](art-concepts/skill-vfx/14-enderman-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 裂隙回响 `gaze` | 0 / basic_hit_or_blink | 0 | 0 | 32 | 0 | 0 | 96 |
| 虚空背袭 `ambush` | 1 / cast | 0 | 0 | 32 | 0 | 0 | 44 |
| 攫砖 `borrow` | 2 / cast | 100 | 0 | 12 | 0 | 0 | 68 |
| 影掷 `hurl` | 2 / variant | 60 | 0 | 60 | 148 | 0 | 152 |
| 紫雾留影 `afterimage` | 3 / cast | 0 | 0 | 288 | 0 | 0 | 302 |
| 归影 `return_image` | 3 / variant | 0 | 0 | 288 | 0 | 0 | 302 |
| 末地夜庭公审 `court` | 4 / cast | 320 | 0 | 30 | 0 | 458 | 60 |
| 夜庭 · 折影 `frenzy_step` | 1 / variant | 0 | 0 | 32 | 0 | 0 | 104 |
| 裂隙收割 `rift_return` | 0 / kill | 0 | 0 | 48 | 0 | 0 | 72 |

## 恶魂 `ghast`

[四维参考板](art-concepts-v7-monsters/skill-vfx/15-ghast-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 还泪 `return_to_sender` | 0 / trait | 0 | 0 | 80 | 0 | 0 | 108 |
| 悲恸泣弹 `tear` | 1 / cast | 78 | 0 | 28 | 132 | 0 | 234 |
| 空哭诱饵 `feint` | 2 / cast | 0 | 0 | 28 | 132 | 0 | 234 |
| 幽烟虚行 `updraft` | 3 / cast | 300 | 0 | 30 | 0 | 0 | 30 |
| 三声长恸 `salvo` | 4 / cast | 78 | 36 | 28 | 132 | 78 | 234 |

## 守卫者 `guardian`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/16-guardian-v8-icons.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 海晶逆刺 `quill` | 0 / hurt | 0 | 0 | 96 | 0 | 0 | 166 |
| 棱光射线 `thread` | 1 / cast | 70 | 36 | 40 | 0 | 74 | 150 |
| 海晶聚焦 `flick` | 2 / cast | 40 | 0 | 40 | 0 | 0 | 40 |
| 逆鳞震刺 `scale` | 3 / cast | 40 | 0 | 96 | 0 | 192 | 150 |
| 棱镜折光廊 `prism` | 4 / cast | 40 | 0 | 40 | 0 | 8 | 150 |

## 铁傀儡 `iron_golem`

[四维参考板](art-concepts/skill-vfx/17-iron-golem-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 裂纹铁躯 `cracks` | 0 / trait | 0 | 0 | 116 | 0 | 0 | 68 |
| 铁拳升空 `uppercut` | 1 / cast | 0 | 44 | 138 | 0 | 154 | 138 |
| 虞美人之誓 `poppy` | 2 / cast | 140 | 0 | 140 | 0 | 64 | 192 |
| 锻铁震修 `repair` | 3 / cast | 220 | 0 | 88 | 0 | 220 | 172 |
| 铁腕绝对镇压 `watch` | 4 / cast | 0 | 0 | 40 | 0 | 76 | 78 |

## 杀人兔 `killer_rabbit`

[四维参考板](art-concepts-v7-monsters/skill-vfx/18-killer-rabbit-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 嗜血续跳 `belly` | 0 / kill | 0 | 0 | 336 | 0 | 0 | 72 |
| 跃咬 `roll` | 1 / cast | 0 | 36 | 72 | 0 | 24 | 142 |
| 噬喉 `nap` | 2 / cast | 24 | 0 | 32 | 0 | 0 | 32 |
| 脱刃步 `sneeze` | 3 / cast | 0 | 0 | 148 | 0 | 0 | 16 |
| 赤瞳断头斩 `grove` | 4 / cast | 24 | 0 | 16 | 0 | 68 | 132 |

## 岩浆怪 `magma_cube`

[四维参考板](art-concepts-v7-monsters/skill-vfx/19-magma-cube-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 熔核溅射 `hearth` | 0 / linked_area | 0 | 0 | 144 | 0 | 90 | 48 |
| 重压拍 `splash` | 1 / cast | 252 | 0 | 28 | 0 | 32 | 168 |
| 熔岩弹簧 `spring` | 2 / cast | 0 | 36 | 774 | 0 | 384 | 136 |
| 炽流喷口 `vent` | 3 / cast | 48 | 0 | 28 | 0 | 372 | 72 |
| 火山口大爆发 `caldera` | 4 / cast | 0 | 64 | 28 | 0 | 944 | 72 |

## 变异巨尸 `mutant_zombie`

[四维参考板](art-concepts/skill-vfx/20-mutant-zombie-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 巨躯狂化 `frenzy` | 0 / health_spent | 0 | 0 | 118 | 0 | 0 | 64 |
| 巨臂重锤 `lunge` | 1 / cast | 80 | 0 | 40 | 0 | 266 | 78 |
| 抛石 `rend` | 2 / cast | 0 | 36 | 48 | 0 | 220 | 248 |
| 吞腐再生 `ironhide` | 3 / cast | 140 | 0 | 188 | 0 | 0 | 104 |
| 三连撼地狂砸 `carrion` | 4 / cast | 0 | 0 | 40 | 0 | 144 | 150 |

## 熊猫 `panda`

[四维参考板](art-concepts-v7-monsters/skill-vfx/21-panda-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 太极劲 `belly` | 0 / hurt | 0 | 0 | 900 | 0 | 0 | 42 |
| 滚滚冲 `roll` | 1 / cast | 870 | 0 | 432 | 0 | 84 | 320 |
| 醉卧太极 `nap` | 2 / cast | 870 | 36 | 990 | 0 | 1374 | 438 |
| 大喷嚏 `sneeze` | 3 / cast | 30 | 0 | 72 | 0 | 432 | 60 |
| 翠竹困阵 `grove` | 4 / cast | 120 | 0 | 58 | 0 | 486 | 80 |
| 反手重拳 `tai_chi_strike` | 0 / attack | 0 | 0 | 360 | 0 | 0 | 942 |

## 幻翼 `phantom`

[四维参考板](art-concepts-v7-monsters/skill-vfx/22-phantom-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 猎夜瞳 `nightfall` | 0 / offensive_hit | 0 | 0 | 132 | 0 | 0 | 36 |
| 掠翼升 `climb` | 1 / cast | 0 | 0 | 88 | 0 | 0 | 84 |
| 俯冲裂斩 `dive` | 3 / cast | 0 | 36 | 40 | 0 | 156 | 174 |
| 催眠翼尘 `bank` | 2 / cast | 0 | 36 | 32 | 0 | 772 | 504 |
| 暗翼空袭 `flyby` | 4 / cast | 0 | 0 | 40 | 0 | 44 | 222 |

## 猪灵 `piglin`

[四维参考板](art-concepts/skill-vfx/23-piglin-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 黑石钱袋 `nugget` | 0 / attack | 0 | 0 | 24 | 0 | 0 | 184 |
| 穿甲弩 `bolt` | 1 / cast | 54 | 0 | 24 | 44 | 0 | 64 |
| 以物易物 `barter` | 2 / cast | 54 | 0 | 156 | 0 | 0 | 20 |
| 黄金通缉 `warrant` | 3 / cast | 54 | 0 | 44 | 0 | 0 | 138 |
| 堡垒总清算 `payout` | 4 / cast | 80 | 0 | 76 | 0 | 54 | 212 |
| 易物 · 禁金矢 `bargain_bolt` | 1 / variant | 54 | 0 | 16 | 122 | 0 | 68 |
| 易物 · 抗火盾 `bargain_ward` | 2 / variant | 54 | 0 | 162 | 0 | 0 | 32 |
| 易物 · 珍珠闪 `bargain_pearl` | 3 / variant | 0 | 0 | 144 | 0 | 0 | 104 |
| 黑石钱袋 · 击杀收入 `credit_return` | 0 / kill | 0 | 0 | 24 | 0 | 0 | 184 |

## 猪灵蛮兵 `piglin_brute`

[四维参考板](art-concepts/skill-vfx/24-piglin-brute-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 裂盾刃 `breach` | 0 / attack | 0 | 0 | 128 | 0 | 0 | 60 |
| 破盾巨斧 `axe` | 1 / cast | 22 | 0 | 20 | 0 | 212 | 20 |
| 重踏 `stamp` | 2 / cast | 20 | 0 | 8 | 0 | 136 | 72 |
| 蛮横强突 `stride` | 3 / cast | 0 | 0 | 20 | 0 | 0 | 20 |
| 赤金狂战嚎 `fervor` | 4 / cast | 20 | 0 | 284 | 0 | 112 | 24 |
| 裂盾刃 · 受击怒气 `anger_hurt` | 0 / hurt | 0 | 0 | 128 | 0 | 0 | 60 |
| 裂盾刃 · 赤金狂呼 `full_anger` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 掠夺者 `pillager`

[四维参考板](art-concepts/skill-vfx/34-pillager-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 四膛弹仓 `magazine` | 0 / trait | 0 | 0 | 390 | 0 | 0 | 392 |
| 爆裂礼花矢 `powder_bolt` | 1 / cast | 126 | 302 | 360 | 126 | 144 | 288 |
| 黑火药烟幕筒 `smokescreen` | 2 / cast | 0 | 36 | 34 | 0 | 552 | 60 |
| 滑步装填 `quick_slide` | 3 / cast | 0 | 0 | 144 | 0 | 0 | 42 |
| 灾厄礼炮齐射 `curtain_salvo` | 4 / cast | 0 | 0 | 408 | 262 | 566 | 632 |

## 劫掠兽 `ravager`

[四维参考板](art-concepts-v7-monsters/skill-vfx/25-ravager-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蛮角冲势 `cracks` | 0 / trait | 0 | 0 | 116 | 0 | 0 | 116 |
| 双角挑 `uppercut` | 1 / cast | 68 | 0 | 40 | 0 | 68 | 132 |
| 灾厄狂哮 `poppy` | 2 / cast | 40 | 0 | 10 | 0 | 576 | 22 |
| 铁眉御矢 `repair` | 3 / cast | 152 | 0 | 224 | 0 | 0 | 132 |
| 破城狂奔 `watch` | 4 / cast | 116 | 0 | 68 | 0 | 304 | 298 |

## 蠹虫 `silverfish`

[四维参考板](art-concepts-v7-monsters/skill-vfx/26-silverfish-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 石纹匿 `hide` | 0 / sneak | 0 | 0 | 0 | 0 | 0 | 0 |
| 碎岩颚 `gnaw` | 1 / cast | 64 | 0 | 32 | 0 | 120 | 222 |
| 缝隙唤蠹 `sidetrack` | 2 / cast | 40 | 0 | 182 | 0 | 0 | 72 |
| 震砖掀 `masonry` | 3 / cast | 0 | 36 | 40 | 0 | 180 | 114 |
| 石隙大断层 `fault` | 4 / cast | 40 | 0 | 40 | 0 | 172 | 114 |

## 骷髅 `skeleton`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/01-skeleton-v8-skill-forms.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 七步穿杨 `notch` | 0 / attack | 0 | 0 | 44 | 0 | 0 | 72 |
| 折返镖 `shaft` | 1 / cast | 30 | 0 | 40 | 76 | 0 | 110 |
| 后跃 `shove` | 2 / cast | 0 | 0 | 112 | 0 | 0 | 82 |
| 连弦箭雨 `draw` | 3 / cast | 60 | 0 | 132 | 0 | 0 | 60 |
| 骨桩阵 `palisade` | 4 / cast | 0 | 182 | 32 | 0 | 446 | 126 |
| 回马箭 `return_shot_v8` | 0 / attack | 0 | 0 | 20 | 0 | 0 | 20 |
| 连弦骨矢 `draw_impact` | 0 / attack | 0 | 0 | 30 | 0 | 0 | 96 |

## 骷髅马骑兵 `skeleton_horse_rider`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/27-skeleton-horse-rider-v8-skill-forms.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 雷蹄惯性 `soot` | 0 / trait | 0 | 0 | 72 | 0 | 0 | 48 |
| 策马旋矛 `edge` | 1 / cast | 64 | 0 | 32 | 0 | 256 | 16 |
| 铁骑盾冲 `sidestep` | 3 / cast | 0 | 0 | 24 | 0 | 24 | 32 |
| 雷蹄疾驰 `scabbard` | 2 / cast | 32 | 0 | 32 | 0 | 0 | 32 |
| 雷暴绝命骑冲 `sentence` | 4 / cast | 0 | 8 | 44 | 0 | 300 | 68 |

## 史莱姆 `slime`

[四维参考板](art-concepts-v7-monsters/skill-vfx/28-slime-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 遗胶 `molt` | 0 / hurt | 0 | 0 | 42 | 0 | 84 | 168 |
| 弹壁球 `bank_shot` | 1 / cast | 84 | 0 | 96 | 102 | 0 | 234 |
| 压顶 `body_slam` | 2 / cast | 0 | 36 | 48 | 0 | 528 | 72 |
| 奇趣弹床 `springboard` | 3 / cast | 0 | 36 | 38 | 0 | 166 | 144 |
| 震胶三连跃 `quiver` | 4 / cast | 0 | 36 | 72 | 0 | 696 | 90 |

## 蜘蛛 `spider`

[四维参考板](art-concepts-v7-monsters/skill-vfx/29-spider-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 攀壁 `feet` | 0 / sneak | 0 | 0 | 0 | 0 | 0 | 0 |
| 伏檐扑 `pounce` | 1 / cast | 0 | 36 | 130 | 0 | 84 | 72 |
| 抽丝缚 `spool` | 2 / cast | 84 | 0 | 84 | 84 | 0 | 88 |
| 金蝉空蜕 `molt` | 3 / cast | 0 | 0 | 140 | 0 | 0 | 84 |
| 天罗大蛛网 `snare` | 4 / cast | 0 | 8 | 84 | 0 | 276 | 72 |
| 伏击 `ambush_hit_v6` | 0 / attack | 0 | 0 | 32 | 0 | 0 | 32 |

## 蜘蛛骑士 `spider_jockey`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/30-spider-jockey-v8-icons.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 人蛛协猎 `notch` | 0 / attack | 0 | 0 | 48 | 0 | 0 | 76 |
| 缚网折箭 `shaft` | 1 / cast | 84 | 0 | 24 | 20 | 0 | 120 |
| 猎蛛网阱 `shove` | 2 / cast | 84 | 0 | 100 | 0 | 84 | 48 |
| 蛛跃换位 `draw` | 3 / cast | 0 | 0 | 196 | 0 | 84 | 16 |
| 绝路天罗围猎 `palisade` | 4 / cast | 84 | 0 | 102 | 0 | 84 | 106 |
| 猎蛛攀壁 `wall_ride_v6` | 0 / sneak | 0 | 0 | 0 | 0 | 0 | 0 |

## 流浪者 `stray`

[四维参考板](design-bundles/v8/mobarena-v8-handoff-package/images/v8-skill-rework/31-stray-v8-icons.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 寒霜息 `rime` | 0 / offensive_hit | 0 | 0 | 84 | 0 | 0 | 54 |
| 追猎寒箭 `fletch` | 1 / cast | 40 | 0 | 24 | 86 | 0 | 62 |
| 冰镜 `iceblind` | 2 / cast | 40 | 0 | 26 | 0 | 0 | 60 |
| 极地霜风 `snowshoe` | 3 / cast | 40 | 0 | 158 | 0 | 112 | 24 |
| 凛冬冻墓 `thaw` | 4 / cast | 0 | 64 | 38 | 0 | 304 | 104 |
| 寒霜三环 `frost_third_hit` | 0 / attack | 0 | 0 | 84 | 0 | 0 | 54 |

## 坚守者 `warden`

[四维参考板](art-concepts/skill-vfx/07-warden-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 听声辨位 `vibration` | 0 / area | 0 | 0 | 27 | 0 | 96 | 46 |
| 裂地叩 `tap` | 1 / cast | 10 | 0 | 27 | 0 | 90 | 64 |
| 幽匿听井 `listen` | 2 / cast | 10 | 0 | 84 | 0 | 238 | 58 |
| 循声索 `pursue` | 3 / cast | 10 | 0 | 12 | 0 | 0 | 42 |
| 贯岩音爆 `sonic` | 4 / cast | 122 | 8 | 27 | 0 | 140 | 136 |

## 凋零 `wither`

[四维参考板](art-concepts-v7-monsters/skill-vfx/05-wither-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 凋零蚀魂 `armor` | 0 / trait | 0 | 0 | 288 | 0 | 0 | 120 |
| 凋亡黑颅 `skull` | 1 / cast | 48 | 0 | 60 | 108 | 0 | 154 |
| 三首魂颅 `chorus_skull` | 1 / variant | 48 | 0 | 60 | 108 | 0 | 154 |
| 摄魂禁言 `brand` | 2 / cast | 26 | 0 | 24 | 0 | 0 | 90 |
| 焦黑骨盾 `ward` | 3 / cast | 72 | 0 | 288 | 0 | 0 | 120 |
| 三首葬魂曲 `storm` | 4 / cast | 0 | 36 | 60 | 0 | 190 | 80 |

## 凋零骷髅 `wither_skeleton`

[四维参考板](art-concepts/skill-vfx/32-wither-skeleton-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蚀骨凋刃 `soot` | 0 / attack | 0 | 0 | 70 | 0 | 0 | 12 |
| 月轮斩 `edge` | 1 / cast | 0 | 64 | 32 | 0 | 144 | 16 |
| 收剑格挡 `sidestep` | 2 / cast | 0 | 0 | 140 | 0 | 0 | 14 |
| 烬刃突刺 `scabbard` | 3 / cast | 0 | 36 | 10 | 0 | 48 | 12 |
| 丧钟大裁决 `sentence` | 4 / cast | 0 | 36 | 10 | 0 | 20 | 140 |
| 收剑反斩 `parry_counter` | 0 / shield_absorbed | 0 | 0 | 20 | 0 | 156 | 48 |

## 僵尸 `zombie`

[四维参考板](art-concepts/skill-vfx/02-zombie-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 腐朽不屈 `frenzy` | 0 / attack | 0 | 0 | 198 | 0 | 0 | 58 |
| 破门咬 `lunge` | 1 / cast | 48 | 0 | 48 | 0 | 72 | 120 |
| 掘墓爪 `rend` | 2 / cast | 0 | 36 | 24 | 0 | 150 | 104 |
| 腐甲狂行 `ironhide` | 3 / cast | 96 | 0 | 186 | 0 | 0 | 54 |
| 尸潮过境 `carrion` | 4 / cast | 70 | 8 | 24 | 0 | 90 | 88 |
| 腐躯韧性 `rot_resilience` | 0 / pulse | 0 | 0 | 0 | 0 | 0 | 0 |

## 僵尸猪灵 `zombified_piglin`

[四维参考板](art-concepts/skill-vfx/33-zombified-piglin-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 血仇 `feud` | 0 / hurt | 0 | 0 | 48 | 0 | 0 | 34 |
| 讨债金斩 `sword` | 1 / cast | 20 | 0 | 20 | 0 | 108 | 16 |
| 红眼怒吼 `rally` | 2 / cast | 20 | 0 | 10 | 0 | 104 | 24 |
| 索命金链 `drag` | 3 / cast | 20 | 0 | 12 | 0 | 0 | 94 |
| 怒群踏营 `warrant` | 4 / cast | 20 | 0 | 20 | 0 | 240 | 14 |
| 雪恨 `feud_return` | 0 / kill | 0 | 0 | 48 | 0 | 0 | 34 |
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
