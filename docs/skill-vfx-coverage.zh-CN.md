# 逐技能 VFX 静态覆盖

由 `python3 fullmod/art/build_native_skill_scenes.py` 生成；`--check` 只读比对。

34 英雄、210 条技能记录、92 状态、6 类盾、7 类真实对象、25 个语义特效键。
其中19位怪物重制与第34英雄掠夺者共20位、118条技能使用v7作者场景；严格核对原图路径与独立阶段构造，未变更英雄保留v6作者。
30份怪物专属护盾租约场景读取真实护盾来源英雄，友方受盾者也保留来源轮廓；六类共享母板保留兼容回退。
完整阶段几何摘要有 194 组，单层最多 870 面，单阶段最多 1374 面。

本报告仅证明源码构造、精确 ID、阶段、参考资产与预算闭合，不证明 Minecraft Shader、多人可读性、帧率或图片逐像素还原。
自动记录可以显式复用本技能阶段；未知技能必须拒绝，不能按槽位回退为通用碎片。

阶段缩写：前=windup，警=warning，放=cast，弹=projectile，域=field，击=impact。数值是原生四边形面数，不是世界实体数。

## 蜜蜂 `bee`

[四维参考板](art-concepts-v7-monsters/skill-vfx/08-bee-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 采蜜 `nectar` | 0 / support_hit | 0 | 0 | 342 | 0 | 0 | 72 |
| 金粉撒 `dust` | 1 / cast | 270 | 32 | 342 | 0 | 270 | 72 |
| 双振翅 `wingbeat` | 2 / cast | 0 | 32 | 88 | 0 | 144 | 72 |
| 繁花之圃 `flower` | 3 / cast | 0 | 0 | 732 | 0 | 984 | 72 |
| 舍命护巢针 `sting` | 4 / cast | 32 | 40 | 360 | 0 | 0 | 108 |
| 被动联动 · 残蜜返护 `nectar_return` | 0 / kill | 0 | 0 | 366 | 0 | 0 | 72 |

## 烈焰人 `blaze`

[四维参考板](art-concepts-v7-monsters/skill-vfx/09-blaze-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 过热回炉 `cage` | 0 / pulse | 0 | 0 | 320 | 0 | 54 | 48 |
| 三连火浪 `salvo` | 1 / cast | 68 | 8 | 354 | 0 | 444 | 162 |
| 热流升空 `updraft` | 2 / cast | 168 | 0 | 204 | 0 | 72 | 60 |
| 护体炉棒 `stoke` | 3 / cast | 168 | 0 | 888 | 0 | 768 | 164 |
| 开炉大喷射 `furnace` | 4 / cast | 152 | 52 | 606 | 0 | 512 | 148 |
| 高温炽燃 `heat_indicator_v6` | 0 / pulse | 0 | 0 | 320 | 0 | 54 | 48 |

## 洞穴蜘蛛 `cave_spider`

[四维参考板](art-concepts-v7-monsters/skill-vfx/10-cave-spider-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蚀骨毒 `poison` | 0 / attack | 0 | 0 | 32 | 0 | 0 | 36 |
| 萃毒咬 `pinch` | 1 / cast | 36 | 0 | 64 | 0 | 0 | 124 |
| 暗隙穿 `burrow` | 2 / cast | 0 | 0 | 224 | 0 | 0 | 78 |
| 毒囊 `sac` | 3 / cast | 36 | 164 | 114 | 0 | 0 | 186 |
| 毒蛛巢穴 `mine` | 4 / cast | 0 | 32 | 132 | 0 | 246 | 92 |

## 闪电苦力怕 `charged_creeper`

[四维参考板](art-concepts-v7-monsters/skill-vfx/11-charged-creeper-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 雷电怒壳 `fuse` | 0 / attack | 0 | 0 | 156 | 0 | 0 | 48 |
| 感电爆 `spark` | 1 / cast | 320 | 32 | 344 | 0 | 144 | 126 |
| 雷弧穿刺 `leap` | 2 / cast | 48 | 8 | 64 | 0 | 64 | 48 |
| 泄压雷盾 `defuse` | 3 / cast | 48 | 0 | 282 | 0 | 210 | 128 |
| 天雷十字审判 `overload` | 4 / cast | 12 | 24 | 384 | 0 | 264 | 204 |
| 静电弧 `anger_hit` | 0 / area | 0 | 0 | 204 | 0 | 0 | 48 |
| 被动联动 · 受击导电 `anger_hurt` | 0 / hurt | 0 | 0 | 156 | 0 | 0 | 48 |

## 鸡骑士 `chicken_jockey`

[四维参考板](art-concepts-v7-monsters/skill-vfx/12-chicken-jockey-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 疾羽风行 `frenzy` | 0 / pulse | 0 | 0 | 192 | 0 | 0 | 48 |
| 三连啄 `lunge` | 1 / cast | 0 | 32 | 522 | 0 | 0 | 126 |
| 唤鸡围堵 `rend` | 2 / cast | 0 | 0 | 408 | 0 | 0 | 72 |
| 金蝉脱骑 `ironhide` | 3 / cast | 0 | 0 | 260 | 0 | 0 | 84 |
| 战鸡大狂潮 `carrion` | 4 / cast | 0 | 32 | 260 | 0 | 0 | 120 |

## 苦力怕 `creeper`

[四维参考板](art-concepts-v7-monsters/skill-vfx/03-creeper-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 引信 `fuse` | 0 / attack | 0 | 0 | 156 | 0 | 0 | 50 |
| 火药爆 `spark` | 1 / cast | 192 | 32 | 184 | 0 | 144 | 126 |
| 气喷跳 `leap` | 2 / cast | 48 | 0 | 96 | 0 | 0 | 162 |
| 高压壳 `defuse` | 3 / cast | 48 | 0 | 464 | 0 | 464 | 144 |
| 十字过载核心 `overload` | 4 / cast | 12 | 24 | 408 | 0 | 288 | 204 |
| 普攻引燃 `anger_hit` | 0 / attack | 0 | 0 | 156 | 0 | 0 | 50 |
| 受击蓄压 `anger_hurt` | 0 / hurt | 0 | 0 | 156 | 0 | 0 | 50 |
| 爆芯回流 `detonation_refund` | 0 / kill | 0 | 0 | 204 | 0 | 0 | 50 |

## 溺尸 `drowned`

[四维参考板](art-concepts/skill-vfx/13-drowned-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 巡礁 `shoal` | 0 / pulse | 190 | 0 | 190 | 0 | 0 | 138 |
| 掷锚戟 `tines` | 1 / cast | 110 | 98 | 110 | 110 | 236 | 332 |
| 激流突 `riptide` | 2 / cast | 276 | 32 | 276 | 0 | 144 | 90 |
| 返潮护盾 `shore` | 3 / cast | 296 | 0 | 296 | 0 | 296 | 138 |
| 引雷三叉戟 `surge` | 4 / cast | 120 | 0 | 120 | 66 | 0 | 76 |
| 潮汐区 `drowned_tide_v6` | 0 / linked_area | 236 | 0 | 236 | 0 | 284 | 16 |

## 远古守卫者 `elder_guardian`

[四维参考板](art-concepts-v7-monsters/skill-vfx/06-elder-guardian-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 海晶棘 `spines` | 0 / hurt | 0 | 0 | 204 | 0 | 60 | 48 |
| 深渊凝视 `ray` | 1 / cast | 24 | 26 | 64 | 0 | 88 | 136 |
| 神殿升礁 `reef` | 2 / cast | 8 | 0 | 40 | 0 | 40 | 108 |
| 潮甲护佑 `warding_tide` | 3 / cast | 12 | 0 | 240 | 0 | 6 | 132 |
| 深海大潮眼 `sanctum` | 4 / cast | 14 | 32 | 224 | 0 | 548 | 260 |
| 棘壳紫幕 `spine_guard` | 0 / hurt | 0 | 0 | 204 | 0 | 60 | 48 |

## 末影龙 `ender_dragon`

[四维参考板](art-concepts-v7-monsters/skill-vfx/04-ender-dragon-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 晶巢龙鳞 `crystal` | 0 / hurt | 108 | 0 | 152 | 0 | 42 | 96 |
| 盘旋 · 龙息 `breath` | 1 / cast | 48 | 192 | 90 | 0 | 422 | 128 |
| 栖落 · 裂晶咬 `landed_jaws` | 1 / variant | 8 | 52 | 88 | 0 | 0 | 80 |
| 盘旋 · 掠空 `sweep` | 2 / cast | 80 | 0 | 144 | 0 | 0 | 120 |
| 栖落 · 震巢翼风 `seam` | 2 / variant | 80 | 32 | 244 | 0 | 160 | 64 |
| 栖落切换 `glide` | 3 / cast | 108 | 0 | 152 | 0 | 42 | 96 |
| 终界大裂隙 `cloud` | 4 / cast | 64 | 32 | 286 | 0 | 310 | 134 |
| 裂晶追击 `crystal_followup` | 0 / offensive_hit | 0 | 0 | 14 | 0 | 0 | 110 |

## 末影人 `enderman`

[四维参考板](art-concepts/skill-vfx/14-enderman-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 裂隙回响 `gaze` | 0 / basic_hit_or_blink | 84 | 0 | 84 | 0 | 0 | 96 |
| 虚空背袭 `ambush` | 1 / cast | 44 | 0 | 44 | 0 | 0 | 44 |
| 攫砖 `borrow` | 2 / cast | 100 | 0 | 100 | 0 | 0 | 68 |
| 影掷 `hurl` | 2 / variant | 60 | 0 | 60 | 148 | 148 | 152 |
| 紫雾留影 `afterimage` | 3 / cast | 288 | 0 | 366 | 0 | 0 | 302 |
| 归影 `return_image` | 3 / variant | 288 | 0 | 366 | 0 | 0 | 302 |
| 末地夜庭公审 `court` | 4 / cast | 320 | 176 | 320 | 0 | 458 | 60 |
| 夜庭 · 折影 `frenzy_step` | 1 / variant | 104 | 0 | 104 | 0 | 0 | 104 |
| 被动联动 · 裂隙收割 `rift_return` | 0 / kill | 48 | 0 | 48 | 0 | 0 | 72 |

## 恶魂 `ghast`

[四维参考板](art-concepts-v7-monsters/skill-vfx/15-ghast-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 还泪 `return_to_sender` | 0 / attack | 0 | 0 | 80 | 0 | 0 | 108 |
| 悲恸泣弹 `tear` | 1 / cast | 78 | 0 | 78 | 132 | 0 | 234 |
| 空哭诱饵 `feint` | 2 / cast | 78 | 0 | 78 | 132 | 0 | 148 |
| 幽烟虚行 `updraft` | 3 / cast | 300 | 0 | 360 | 0 | 300 | 84 |
| 三声长恸 `salvo` | 4 / cast | 78 | 192 | 270 | 132 | 78 | 234 |
| 被动联动 · 惊啼护幕 `cry_guard` | 0 / hurt | 0 | 0 | 624 | 0 | 480 | 80 |

## 守卫者 `guardian`

[四维参考板](art-concepts-v7-monsters/skill-vfx/16-guardian-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 海晶逆刺 `quill` | 0 / hurt | 0 | 0 | 96 | 0 | 0 | 166 |
| 棱光射线 `thread` | 1 / cast | 70 | 16 | 74 | 0 | 74 | 150 |
| 摆尾退 `flick` | 2 / cast | 0 | 0 | 380 | 0 | 0 | 90 |
| 逆鳞盾 `scale` | 3 / cast | 0 | 0 | 272 | 0 | 0 | 150 |
| 棱镜折光廊 `prism` | 4 / cast | 0 | 0 | 176 | 0 | 8 | 150 |

## 铁傀儡 `iron_golem`

[四维参考板](art-concepts/skill-vfx/17-iron-golem-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 裂纹铁躯 `cracks` | 0 / trait | 116 | 0 | 116 | 0 | 0 | 68 |
| 铁拳升空 `uppercut` | 1 / cast | 292 | 154 | 292 | 0 | 154 | 138 |
| 虞美人之誓 `poppy` | 2 / cast | 140 | 0 | 236 | 0 | 64 | 192 |
| 锻铁震修 `repair` | 3 / cast | 220 | 0 | 308 | 0 | 220 | 172 |
| 铁腕绝对镇压 `watch` | 4 / cast | 44 | 32 | 44 | 0 | 76 | 78 |

## 杀人兔 `killer_rabbit`

[四维参考板](art-concepts-v7-monsters/skill-vfx/18-killer-rabbit-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 嗜血续跳 `belly` | 0 / kill | 0 | 0 | 336 | 0 | 0 | 72 |
| 跃咬 `roll` | 1 / cast | 0 | 32 | 72 | 0 | 0 | 142 |
| 噬喉 `nap` | 2 / cast | 0 | 0 | 32 | 0 | 0 | 56 |
| 脱刃步 `sneeze` | 3 / cast | 0 | 0 | 148 | 0 | 0 | 16 |
| 赤瞳断头斩 `grove` | 4 / cast | 0 | 0 | 84 | 0 | 0 | 132 |

## 岩浆怪 `magma_cube`

[四维参考板](art-concepts-v7-monsters/skill-vfx/19-magma-cube-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 熔核溅射 `hearth` | 0 / linked_area | 0 | 0 | 528 | 0 | 90 | 48 |
| 重压拍 `splash` | 1 / cast | 252 | 192 | 576 | 0 | 32 | 168 |
| 熔岩弹簧 `spring` | 2 / cast | 720 | 168 | 774 | 0 | 384 | 136 |
| 炽流喷口 `vent` | 3 / cast | 48 | 6 | 444 | 0 | 372 | 72 |
| 火山口大爆发 `caldera` | 4 / cast | 48 | 80 | 768 | 0 | 944 | 72 |

## 变异巨尸 `mutant_zombie`

[四维参考板](art-concepts/skill-vfx/20-mutant-zombie-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 巨躯狂化 `frenzy` | 0 / health_spent | 118 | 0 | 118 | 0 | 0 | 64 |
| 巨臂重锤 `lunge` | 1 / cast | 80 | 0 | 404 | 0 | 266 | 78 |
| 抛石 `rend` | 2 / cast | 48 | 64 | 80 | 48 | 220 | 248 |
| 吞腐再生 `ironhide` | 3 / cast | 140 | 0 | 188 | 0 | 140 | 104 |
| 三连撼地狂砸 `carrion` | 4 / cast | 126 | 24 | 126 | 0 | 144 | 150 |

## 熊猫 `panda`

[四维参考板](art-concepts-v7-monsters/skill-vfx/21-panda-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 太极劲 `belly` | 0 / hurt | 0 | 0 | 900 | 0 | 0 | 42 |
| 滚滚冲 `roll` | 1 / cast | 870 | 84 | 432 | 0 | 84 | 320 |
| 醉卧太极 `nap` | 2 / cast | 870 | 192 | 990 | 0 | 1374 | 438 |
| 大喷嚏 `sneeze` | 3 / cast | 30 | 0 | 644 | 0 | 432 | 60 |
| 翠竹困阵 `grove` | 4 / cast | 120 | 192 | 406 | 0 | 486 | 80 |
| 反手重拳 `tai_chi_strike` | 0 / attack | 240 | 0 | 360 | 0 | 0 | 942 |

## 幻翼 `phantom`

[四维参考板](art-concepts-v7-monsters/skill-vfx/22-phantom-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 猎夜瞳 `nightfall` | 0 / offensive_hit | 0 | 0 | 168 | 0 | 0 | 36 |
| 掠翼升 `climb` | 1 / cast | 0 | 32 | 88 | 0 | 132 | 84 |
| 俯冲 `dive` | 2 / cast | 0 | 32 | 156 | 0 | 0 | 174 |
| 催眠翼尘 `bank` | 3 / cast | 0 | 32 | 164 | 0 | 772 | 504 |
| 暗翼大编队 `flyby` | 4 / cast | 0 | 0 | 38 | 0 | 44 | 222 |

## 猪灵 `piglin`

[四维参考板](art-concepts/skill-vfx/23-piglin-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 黑石钱袋 `nugget` | 0 / attack | 0 | 0 | 24 | 0 | 0 | 184 |
| 穿甲弩 `bolt` | 1 / cast | 0 | 0 | 24 | 44 | 0 | 64 |
| 以物易物 `barter` | 2 / cast | 0 | 0 | 220 | 0 | 0 | 20 |
| 黄金通缉 `warrant` | 3 / cast | 0 | 0 | 44 | 0 | 0 | 138 |
| 堡垒总清算 `payout` | 4 / cast | 80 | 0 | 76 | 0 | 0 | 212 |
| 易物 · 禁金矢 `bargain_bolt` | 1 / variant | 0 | 0 | 16 | 122 | 0 | 68 |
| 易物 · 抗火盾 `bargain_ward` | 2 / variant | 0 | 0 | 174 | 0 | 0 | 32 |
| 易物 · 珍珠闪 `bargain_pearl` | 3 / variant | 0 | 0 | 144 | 0 | 0 | 104 |
| 被动联动 · 悬赏回款 `credit_return` | 0 / kill | 0 | 0 | 24 | 0 | 0 | 184 |

## 猪灵蛮兵 `piglin_brute`

[四维参考板](art-concepts/skill-vfx/24-piglin-brute-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 裂盾刃 `breach` | 0 / attack | 0 | 0 | 128 | 0 | 0 | 120 |
| 破盾巨斧 `axe` | 1 / cast | 22 | 52 | 212 | 0 | 0 | 156 |
| 重踏 `stamp` | 2 / cast | 0 | 22 | 8 | 0 | 136 | 72 |
| 蛮横强突 `stride` | 3 / cast | 0 | 0 | 228 | 0 | 0 | 60 |
| 赤金狂战嚎 `fervor` | 4 / cast | 0 | 0 | 364 | 0 | 112 | 24 |
| 被动联动 · 劈斩攒怒 `anger_hit` | 0 / attack | 0 | 0 | 128 | 0 | 0 | 120 |
| 被动联动 · 浴血激怒 `anger_hurt` | 0 / hurt | 0 | 0 | 128 | 0 | 0 | 120 |
| 被动联动 · 怒极狂呼 `full_anger` | 0 / pulse | 0 | 0 | 128 | 0 | 0 | 120 |
| 被动联动 · 嗜血回斧 `axe_return` | 0 / kill | 0 | 0 | 34 | 0 | 0 | 120 |

## 掠夺者 `pillager`

[四维参考板](art-concepts/skill-vfx/34-pillager-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 四膛弹仓 `magazine` | 0 / trait | 72 | 0 | 390 | 148 | 0 | 392 |
| 爆裂礼花矢 `powder_bolt` | 1 / cast | 126 | 302 | 360 | 126 | 144 | 288 |
| 黑火药烟幕筒 `smokescreen` | 2 / cast | 34 | 226 | 34 | 0 | 552 | 60 |
| 滑步装填 `quick_slide` | 3 / cast | 102 | 0 | 246 | 0 | 48 | 42 |
| 灾厄礼炮齐射 `curtain_salvo` | 4 / cast | 360 | 206 | 408 | 262 | 566 | 632 |

## 劫掠兽 `ravager`

[四维参考板](art-concepts-v7-monsters/skill-vfx/25-ravager-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蛮角冲势 `cracks` | 0 / pulse | 0 | 0 | 116 | 0 | 0 | 116 |
| 双角挑 `uppercut` | 1 / cast | 68 | 52 | 68 | 0 | 0 | 132 |
| 灾厄狂哮 `poppy` | 2 / cast | 0 | 0 | 10 | 0 | 576 | 22 |
| 御矢重蹄 `repair` | 3 / cast | 152 | 0 | 224 | 0 | 0 | 132 |
| 破城狂奔 `watch` | 4 / cast | 116 | 8 | 68 | 0 | 304 | 298 |
| 蛮角震退 `momentum_attack` | 0 / attack | 0 | 0 | 116 | 0 | 0 | 116 |
| 蛮角震退 `momentum_skill` | 0 / offensive_hit | 0 | 0 | 116 | 0 | 0 | 116 |

## 蠹虫 `silverfish`

[四维参考板](art-concepts-v7-monsters/skill-vfx/26-silverfish-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 石纹匿 `hide` | 0 / sneak | 0 | 0 | 234 | 0 | 0 | 60 |
| 碎岩颚 `gnaw` | 1 / cast | 64 | 0 | 152 | 0 | 0 | 222 |
| 穿隙唤蠹 `sidetrack` | 2 / cast | 0 | 0 | 290 | 0 | 0 | 72 |
| 震砖掀 `masonry` | 3 / cast | 0 | 32 | 180 | 0 | 0 | 114 |
| 石隙大断层 `fault` | 4 / cast | 0 | 8 | 208 | 0 | 172 | 114 |

## 骷髅 `skeleton`

[四维参考板](art-concepts/skill-vfx/01-skeleton-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 七步穿杨 `notch` | 0 / attack | 0 | 0 | 44 | 0 | 0 | 72 |
| 折返镖 `shaft` | 1 / cast | 30 | 0 | 40 | 76 | 32 | 110 |
| 后跃 `shove` | 2 / cast | 24 | 0 | 112 | 0 | 0 | 82 |
| 连弦箭雨 `draw` | 3 / cast | 60 | 0 | 132 | 0 | 100 | 60 |
| 骨桩阵 `palisade` | 4 / cast | 14 | 186 | 446 | 0 | 446 | 126 |
| 猎骨回收 `kill_return` | 0 / kill | 0 | 0 | 74 | 0 | 0 | 54 |
| 连弦骨矢 `draw_impact` | 0 / attack | 0 | 0 | 30 | 0 | 0 | 96 |

## 骷髅马骑兵 `skeleton_horse_rider`

[四维参考板](art-concepts/skill-vfx/27-skeleton-horse-rider-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 雷蹄惯性 `soot` | 0 / attack | 0 | 0 | 72 | 0 | 0 | 108 |
| 马上旋矛扫 `edge` | 1 / cast | 64 | 64 | 256 | 0 | 0 | 16 |
| 弃鞍疑阵 `sidestep` | 3 / cast | 0 | 0 | 366 | 0 | 0 | 92 |
| 骨马踏阵 `scabbard` | 2 / cast | 0 | 48 | 104 | 0 | 192 | 108 |
| 雷暴绝命骑冲 `sentence` | 4 / cast | 80 | 4 | 44 | 0 | 300 | 128 |

## 史莱姆 `slime`

[四维参考板](art-concepts-v7-monsters/skill-vfx/28-slime-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 遗胶 `molt` | 0 / hurt | 0 | 0 | 42 | 0 | 84 | 168 |
| 弹壁球 `bank_shot` | 1 / cast | 84 | 0 | 96 | 102 | 0 | 234 |
| 压顶 `body_slam` | 2 / cast | 120 | 192 | 48 | 0 | 528 | 72 |
| 奇趣弹床 `springboard` | 3 / cast | 8 | 8 | 144 | 0 | 166 | 144 |
| 震胶三连跃 `quiver` | 4 / cast | 144 | 192 | 72 | 0 | 696 | 90 |

## 蜘蛛 `spider`

[四维参考板](art-concepts-v7-monsters/skill-vfx/29-spider-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 攀壁 `feet` | 0 / sneak | 0 | 0 | 36 | 0 | 0 | 32 |
| 伏檐扑 `pounce` | 1 / cast | 0 | 32 | 130 | 0 | 0 | 72 |
| 抽丝缚 `spool` | 2 / cast | 0 | 0 | 12 | 0 | 12 | 88 |
| 金蝉空蜕 `molt` | 3 / cast | 0 | 0 | 272 | 0 | 0 | 40 |
| 天罗大蛛网 `snare` | 4 / cast | 0 | 8 | 276 | 0 | 276 | 72 |
| 伏击 `ambush_hit_v6` | 0 / attack | 0 | 0 | 32 | 0 | 0 | 92 |

## 蜘蛛骑士 `spider_jockey`

[四维参考板](art-concepts/skill-vfx/30-spider-jockey-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 人蛛协猎 `notch` | 0 / attack | 0 | 0 | 48 | 0 | 0 | 76 |
| 缚网折箭 `shaft` | 1 / cast | 0 | 0 | 24 | 46 | 0 | 120 |
| 蛛群吐卫 `shove` | 2 / cast | 0 | 0 | 100 | 0 | 0 | 48 |
| 蛛跃换位 `draw` | 3 / cast | 0 | 0 | 324 | 0 | 128 | 16 |
| 绝路天罗围猎 `palisade` | 4 / cast | 0 | 8 | 102 | 0 | 324 | 106 |
| 猎蛛攀壁 `wall_ride_v6` | 0 / sneak | 0 | 0 | 48 | 0 | 0 | 76 |

## 流浪者 `stray`

[四维参考板](art-concepts/skill-vfx/31-stray-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 寒霜息 `rime` | 0 / offensive_hit | 0 | 0 | 84 | 0 | 0 | 54 |
| 追猎寒箭 `fletch` | 1 / cast | 0 | 0 | 24 | 86 | 0 | 62 |
| 冰镜 `iceblind` | 2 / cast | 0 | 0 | 26 | 0 | 60 | 60 |
| 踏雪步 `snowshoe` | 3 / cast | 0 | 0 | 158 | 0 | 0 | 24 |
| 凛冬冻墓 `thaw` | 4 / cast | 0 | 64 | 38 | 0 | 304 | 104 |
| 踏霜追猎 `frost_refund` | 0 / kill | 0 | 0 | 84 | 0 | 0 | 60 |
| 三弦凝霜 `frost_third_hit` | 0 / attack | 0 | 0 | 84 | 0 | 0 | 54 |

## 坚守者 `warden`

[四维参考板](art-concepts/skill-vfx/07-warden-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 听声辨位 `vibration` | 0 / area | 0 | 0 | 96 | 0 | 96 | 46 |
| 裂地叩 `tap` | 1 / cast | 10 | 0 | 212 | 0 | 90 | 64 |
| 幽匿听井 `listen` | 2 / cast | 10 | 0 | 156 | 0 | 238 | 58 |
| 循声索 `pursue` | 3 / cast | 10 | 0 | 72 | 0 | 36 | 42 |
| 贯岩音爆 `sonic` | 4 / cast | 122 | 40 | 248 | 0 | 140 | 136 |

## 凋零 `wither`

[四维参考板](art-concepts-v7-monsters/skill-vfx/05-wither-monster-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 亡骨之甲 `armor` | 0 / hurt | 72 | 0 | 288 | 0 | 224 | 120 |
| 主首 · 凋亡颅 `skull` | 1 / cast | 48 | 0 | 60 | 108 | 0 | 154 |
| 侧首 · 连弹颅 `chorus_skull` | 1 / variant | 48 | 0 | 108 | 156 | 0 | 202 |
| 摄魂低语 `brand` | 2 / cast | 26 | 0 | 12 | 0 | 0 | 90 |
| 骨盾 `ward` | 3 / cast | 72 | 0 | 288 | 0 | 224 | 120 |
| 侧首 · 终鸣爆 `chorus_break` | 3 / variant | 216 | 0 | 360 | 0 | 72 | 80 |
| 三首葬魂曲 `storm` | 4 / cast | 106 | 0 | 60 | 0 | 190 | 80 |

## 凋零骷髅 `wither_skeleton`

[四维参考板](art-concepts/skill-vfx/32-wither-skeleton-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蚀骨凋刃 `soot` | 0 / attack | 0 | 0 | 70 | 0 | 0 | 12 |
| 月轮斩 `edge` | 1 / cast | 0 | 64 | 104 | 0 | 144 | 16 |
| 收剑格挡 `sidestep` | 2 / cast | 0 | 0 | 140 | 0 | 0 | 14 |
| 烬刃突刺 `scabbard` | 3 / cast | 0 | 56 | 10 | 0 | 48 | 12 |
| 丧钟大裁决 `sentence` | 4 / cast | 0 | 42 | 10 | 0 | 0 | 200 |
| 被动联动 · 亡骨收割 `execution_refund` | 0 / kill | 0 | 0 | 70 | 0 | 0 | 12 |
| 收剑反斩 `parry_counter` | 0 / shield_absorbed | 0 | 0 | 156 | 0 | 0 | 48 |

## 僵尸 `zombie`

[四维参考板](art-concepts/skill-vfx/02-zombie-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 腐朽不屈 `frenzy` | 0 / attack | 0 | 0 | 198 | 0 | 0 | 58 |
| 破门咬 `lunge` | 1 / cast | 48 | 0 | 120 | 0 | 0 | 120 |
| 掘墓爪 `rend` | 2 / cast | 16 | 82 | 160 | 0 | 150 | 104 |
| 腐甲狂行 `ironhide` | 3 / cast | 96 | 0 | 258 | 0 | 186 | 54 |
| 尸潮过境 `carrion` | 4 / cast | 70 | 20 | 96 | 0 | 90 | 88 |
| 腐躯韧性 `rot_resilience` | 0 / pulse | 0 | 0 | 82 | 0 | 0 | 42 |

## 僵尸猪灵 `zombified_piglin`

[四维参考板](art-concepts/skill-vfx/33-zombified-piglin-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 血仇 `feud` | 0 / hurt | 0 | 0 | 48 | 0 | 0 | 34 |
| 讨债金斩 `sword` | 1 / cast | 0 | 0 | 108 | 0 | 0 | 16 |
| 红眼怒吼 `rally` | 2 / cast | 0 | 0 | 134 | 0 | 104 | 24 |
| 索命金链 `drag` | 3 / cast | 0 | 0 | 70 | 0 | 0 | 94 |
| 怒群踏营 `warrant` | 4 / cast | 0 | 0 | 20 | 0 | 240 | 14 |
| 被动联动 · 血仇清算 `feud_return` | 0 / kill | 0 | 0 | 48 | 0 | 0 | 34 |

## 运行时边界

- 持续区域读取 `ClientRegions.Sample` 的实际中心、目标、朝向、年龄、蓄力倍率、拖线长度和引导时序。
- 掠夺者每支散矢、礼炮和架炮弹读取独立真实弹道租约；Q火药轨只使用实际撞墙/终点裁定后的起终点与长度，按实际3/12tick引信切换预警和燃爆。终章几何只接受服务端强化旗标。
- 弹体、拾取胶块和弹垫读取 `ClientObjects.Sample` 的实际运动段，不创建虚构命中或伤害。
- 命中独立保留每个确认落点；条件特效读取服务端确认的目标和层数，不猜附近敌人。
- 敌方叠层标记只读取服务端发给施加者本人的 PrivateMarks；其他视角不显示圈环或计数，受术者自己的 Debuff UI 保留真实层数与时间。
- 环形区域的预警与持续边界不随装饰脉冲缩放；真实地形单元在绘制前复核仍存在。
- 隐身、伪装和形态状态不添加泄露位置的环；护盾与 Buff 租约结束、换职、重载和换世界必须清理。
- 实机及多人验收仍须另行安排，不接受 EULA、不启动游戏、不把历史 beta.8 截图计入本批。
