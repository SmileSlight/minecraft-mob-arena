# 逐技能 VFX 静态覆盖

由 `python3 fullmod/art/build_native_skill_scenes.py` 生成；`--check` 只读比对。

33 英雄、205 条技能记录、87 状态、6 类盾、7 类真实对象、23 个语义特效键。
完整阶段几何摘要有 192 组，单层最多 468 面，单阶段最多 790 面。

本报告仅证明源码构造、精确 ID、阶段、参考资产与预算闭合，不证明 Minecraft Shader、多人可读性、帧率或图片逐像素还原。
自动记录可以显式复用本技能阶段；未知技能必须拒绝，不能按槽位回退为通用碎片。

阶段缩写：前=windup，警=warning，放=cast，弹=projectile，域=field，击=impact。数值是原生四边形面数，不是世界实体数。

## 蜜蜂 `bee`

[四维参考板](art-concepts/skill-vfx/08-bee-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 采蜜 `nectar` | 0 / support_hit | 0 | 0 | 116 | 0 | 0 | 54 |
| 金粉撒 `dust` | 1 / cast | 48 | 44 | 174 | 0 | 60 | 72 |
| 双振翅 `wingbeat` | 2 / cast | 24 | 32 | 158 | 0 | 32 | 96 |
| 繁花之圃 `flower` | 3 / cast | 12 | 0 | 610 | 0 | 790 | 60 |
| 舍命护巢针 `sting` | 4 / cast | 8 | 52 | 266 | 0 | 18 | 62 |
| 被动联动 · 残蜜返护 `nectar_return` | 0 / kill | 0 | 0 | 74 | 0 | 0 | 72 |

## 烈焰人 `blaze`

[四维参考板](art-concepts/skill-vfx/09-blaze-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 过热回炉 `cage` | 0 / pulse | 0 | 0 | 150 | 0 | 0 | 92 |
| 三连火浪 `salvo` | 1 / cast | 14 | 8 | 444 | 0 | 546 | 86 |
| 热流升空 `updraft` | 2 / cast | 32 | 0 | 230 | 0 | 80 | 92 |
| 护体炉棒 `stoke` | 3 / cast | 72 | 0 | 228 | 0 | 162 | 106 |
| 开炉大喷射 `furnace` | 4 / cast | 136 | 100 | 404 | 0 | 668 | 98 |
| 高温炽燃 `heat_indicator_v6` | 0 / pulse | 0 | 0 | 106 | 0 | 46 | 14 |

## 洞穴蜘蛛 `cave_spider`

[四维参考板](art-concepts/skill-vfx/10-cave-spider-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蚀骨毒 `poison` | 0 / attack | 0 | 0 | 8 | 0 | 0 | 56 |
| 萃毒咬 `pinch` | 1 / cast | 16 | 0 | 52 | 0 | 0 | 164 |
| 暗隙穿 `burrow` | 2 / cast | 4 | 0 | 44 | 0 | 0 | 52 |
| 毒囊 `sac` | 3 / cast | 32 | 190 | 174 | 0 | 32 | 70 |
| 毒蛛巢穴 `mine` | 4 / cast | 24 | 138 | 210 | 0 | 242 | 88 |

## 闪电苦力怕 `charged_creeper`

[四维参考板](art-concepts/skill-vfx/11-charged-creeper-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 雷电怒壳 `fuse` | 0 / attack | 0 | 0 | 148 | 0 | 0 | 48 |
| 感电爆 `spark` | 1 / cast | 80 | 64 | 224 | 0 | 48 | 80 |
| 雷弧穿刺 `leap` | 2 / cast | 12 | 8 | 120 | 0 | 120 | 74 |
| 泄压雷盾 `defuse` | 3 / cast | 18 | 0 | 462 | 0 | 234 | 110 |
| 天雷十字审判 `overload` | 4 / cast | 44 | 200 | 390 | 0 | 254 | 110 |
| 静电弧 `anger_hit` | 0 / area | 0 | 0 | 64 | 0 | 32 | 62 |
| 被动联动 · 受击导电 `anger_hurt` | 0 / hurt | 0 | 0 | 84 | 0 | 0 | 12 |

## 鸡骑士 `chicken_jockey`

[四维参考板](art-concepts/skill-vfx/12-chicken-jockey-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 疾羽风行 `frenzy` | 0 / pulse | 114 | 0 | 114 | 0 | 0 | 84 |
| 三连啄 `lunge` | 1 / cast | 228 | 24 | 402 | 0 | 402 | 90 |
| 唤鸡围堵 `rend` | 2 / cast | 92 | 0 | 92 | 0 | 0 | 62 |
| 金蝉脱骑 `ironhide` | 3 / cast | 162 | 0 | 306 | 0 | 0 | 84 |
| 战鸡大狂潮 `carrion` | 4 / cast | 406 | 328 | 406 | 0 | 490 | 336 |

## 苦力怕 `creeper`

[四维参考板](art-concepts/skill-vfx/03-creeper-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 引信 `fuse` | 0 / attack | 0 | 0 | 72 | 0 | 0 | 42 |
| 火药爆 `spark` | 1 / cast | 192 | 64 | 164 | 0 | 32 | 162 |
| 气喷跳 `leap` | 2 / cast | 14 | 0 | 50 | 0 | 0 | 86 |
| 高压壳 `defuse` | 3 / cast | 90 | 0 | 246 | 0 | 66 | 72 |
| 十字过载核心 `overload` | 4 / cast | 178 | 200 | 404 | 0 | 272 | 140 |
| 普攻引燃 `anger_hit` | 0 / attack | 0 | 0 | 72 | 0 | 0 | 42 |
| 受击蓄压 `anger_hurt` | 0 / hurt | 0 | 0 | 72 | 0 | 0 | 42 |
| 爆芯回流 `detonation_refund` | 0 / kill | 0 | 0 | 86 | 0 | 0 | 32 |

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

[四维参考板](art-concepts/skill-vfx/06-elder-guardian-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 海晶棘 `spines` | 0 / hurt | 0 | 0 | 176 | 0 | 0 | 68 |
| 深渊凝视 `ray` | 1 / cast | 14 | 106 | 8 | 0 | 112 | 158 |
| 神殿升礁 `reef` | 2 / cast | 8 | 0 | 68 | 0 | 40 | 104 |
| 潮甲护佑 `warding_tide` | 3 / cast | 12 | 0 | 262 | 0 | 64 | 264 |
| 深海大潮眼 `sanctum` | 4 / cast | 14 | 46 | 208 | 0 | 364 | 86 |
| 棘壳紫幕 `spine_guard` | 0 / hurt | 0 | 0 | 170 | 0 | 0 | 64 |

## 末影龙 `ender_dragon`

[四维参考板](art-concepts/skill-vfx/04-ender-dragon-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 晶巢龙鳞 `crystal` | 0 / hurt | 0 | 0 | 206 | 0 | 90 | 64 |
| 盘旋 · 龙息 `breath` | 1 / cast | 64 | 44 | 20 | 0 | 260 | 76 |
| 栖落 · 裂晶咬 `landed_jaws` | 1 / variant | 8 | 0 | 136 | 0 | 0 | 104 |
| 盘旋 · 掠空 `sweep` | 2 / cast | 32 | 0 | 100 | 0 | 0 | 32 |
| 栖落 · 震巢翼风 `seam` | 2 / variant | 90 | 0 | 268 | 0 | 108 | 112 |
| 栖落切换 `glide` | 3 / cast | 44 | 0 | 198 | 0 | 44 | 32 |
| 终界大裂隙 `cloud` | 4 / cast | 12 | 62 | 370 | 0 | 370 | 92 |
| 裂晶追击 `crystal_followup` | 0 / offensive_hit | 0 | 0 | 12 | 0 | 0 | 82 |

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

[四维参考板](art-concepts/skill-vfx/15-ghast-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 还泪 `return_to_sender` | 0 / attack | 84 | 0 | 84 | 0 | 0 | 56 |
| 悲恸泣弹 `tear` | 1 / cast | 62 | 0 | 62 | 158 | 0 | 136 |
| 空哭诱饵 `feint` | 2 / cast | 62 | 0 | 110 | 158 | 0 | 152 |
| 幽烟虚行 `updraft` | 3 / cast | 152 | 0 | 248 | 0 | 152 | 168 |
| 三声长恸 `salvo` | 4 / cast | 118 | 416 | 478 | 122 | 62 | 352 |
| 被动联动 · 惊啼护幕 `cry_guard` | 0 / hurt | 88 | 0 | 88 | 0 | 0 | 88 |

## 守卫者 `guardian`

[四维参考板](art-concepts/skill-vfx/16-guardian-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 海晶逆刺 `quill` | 0 / hurt | 128 | 0 | 128 | 0 | 0 | 72 |
| 棱光射线 `thread` | 1 / cast | 224 | 40 | 236 | 0 | 236 | 92 |
| 摆尾退 `flick` | 2 / cast | 40 | 0 | 40 | 0 | 0 | 60 |
| 逆鳞盾 `scale` | 3 / cast | 188 | 0 | 220 | 0 | 144 | 84 |
| 棱镜折光廊 `prism` | 4 / cast | 108 | 0 | 180 | 0 | 164 | 108 |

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

[四维参考板](art-concepts/skill-vfx/18-killer-rabbit-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 嗜血续跳 `belly` | 0 / kill | 228 | 0 | 228 | 0 | 0 | 168 |
| 跃咬 `roll` | 1 / cast | 24 | 32 | 24 | 0 | 92 | 74 |
| 噬喉 `nap` | 2 / cast | 148 | 0 | 148 | 0 | 0 | 100 |
| 脱刃步 `sneeze` | 3 / cast | 176 | 0 | 176 | 0 | 0 | 84 |
| 赤瞳断头斩 `grove` | 4 / cast | 184 | 0 | 184 | 0 | 184 | 138 |

## 岩浆怪 `magma_cube`

[四维参考板](art-concepts/skill-vfx/19-magma-cube-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 熔核溅射 `hearth` | 0 / linked_area | 172 | 0 | 172 | 0 | 140 | 74 |
| 重压拍 `splash` | 1 / cast | 112 | 138 | 294 | 0 | 138 | 192 |
| 熔岩弹簧 `spring` | 2 / cast | 72 | 64 | 232 | 0 | 64 | 148 |
| 炽流喷口 `vent` | 3 / cast | 20 | 6 | 20 | 0 | 180 | 30 |
| 火山口大爆发 `caldera` | 4 / cast | 400 | 64 | 400 | 0 | 630 | 98 |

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

[四维参考板](art-concepts/skill-vfx/21-panda-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 太极劲 `belly` | 0 / hurt | 304 | 0 | 304 | 0 | 0 | 54 |
| 滚滚冲 `roll` | 1 / cast | 208 | 0 | 120 | 0 | 16 | 160 |
| 醉卧太极 `nap` | 2 / cast | 208 | 32 | 392 | 0 | 392 | 140 |
| 大喷嚏 `sneeze` | 3 / cast | 208 | 0 | 232 | 0 | 208 | 44 |
| 翠竹困阵 `grove` | 4 / cast | 144 | 176 | 144 | 0 | 256 | 96 |
| 反手重拳 `tai_chi_strike` | 0 / attack | 264 | 0 | 264 | 0 | 0 | 280 |

## 幻翼 `phantom`

[四维参考板](art-concepts/skill-vfx/22-phantom-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 猎夜瞳 `nightfall` | 0 / offensive_hit | 104 | 0 | 104 | 0 | 0 | 50 |
| 掠翼升 `climb` | 1 / cast | 48 | 56 | 48 | 0 | 56 | 24 |
| 俯冲 `dive` | 2 / cast | 228 | 216 | 228 | 0 | 216 | 96 |
| 催眠翼尘 `bank` | 3 / cast | 152 | 422 | 152 | 0 | 626 | 430 |
| 暗翼大编队 `flyby` | 4 / cast | 62 | 0 | 62 | 0 | 74 | 152 |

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

## 劫掠兽 `ravager`

[四维参考板](art-concepts/skill-vfx/25-ravager-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 蛮角冲势 `cracks` | 0 / pulse | 0 | 0 | 54 | 0 | 0 | 92 |
| 双角挑 `uppercut` | 1 / cast | 0 | 52 | 52 | 0 | 0 | 76 |
| 灾厄狂哮 `poppy` | 2 / cast | 0 | 0 | 42 | 0 | 192 | 26 |
| 御矢重蹄 `repair` | 3 / cast | 0 | 0 | 218 | 0 | 0 | 72 |
| 破城狂奔 `watch` | 4 / cast | 128 | 4 | 24 | 0 | 28 | 146 |
| 蛮角震退 `momentum_attack` | 0 / attack | 0 | 0 | 54 | 0 | 0 | 92 |
| 蛮角震退 `momentum_skill` | 0 / offensive_hit | 0 | 0 | 54 | 0 | 0 | 92 |

## 蠹虫 `silverfish`

[四维参考板](art-concepts/skill-vfx/26-silverfish-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 石纹匿 `hide` | 0 / sneak | 0 | 0 | 200 | 0 | 0 | 48 |
| 碎岩颚 `gnaw` | 1 / cast | 136 | 0 | 228 | 0 | 0 | 68 |
| 穿隙唤蠹 `sidetrack` | 2 / cast | 0 | 0 | 188 | 0 | 0 | 12 |
| 震砖掀 `masonry` | 3 / cast | 0 | 48 | 152 | 0 | 72 | 26 |
| 石隙大断层 `fault` | 4 / cast | 0 | 48 | 48 | 0 | 264 | 14 |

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

[四维参考板](art-concepts/skill-vfx/28-slime-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 遗胶 `molt` | 0 / hurt | 0 | 0 | 18 | 0 | 18 | 106 |
| 弹壁球 `bank_shot` | 1 / cast | 0 | 0 | 24 | 36 | 0 | 162 |
| 压顶 `body_slam` | 2 / cast | 0 | 32 | 6 | 0 | 208 | 12 |
| 奇趣弹床 `springboard` | 3 / cast | 0 | 8 | 32 | 0 | 34 | 64 |
| 震胶三连跃 `quiver` | 4 / cast | 0 | 32 | 6 | 0 | 204 | 12 |

## 蜘蛛 `spider`

[四维参考板](art-concepts/skill-vfx/29-spider-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 攀壁 `feet` | 0 / sneak | 0 | 0 | 72 | 0 | 0 | 8 |
| 伏檐扑 `pounce` | 1 / cast | 0 | 32 | 104 | 0 | 0 | 14 |
| 抽丝缚 `spool` | 2 / cast | 0 | 0 | 80 | 12 | 0 | 154 |
| 金蝉空蜕 `molt` | 3 / cast | 0 | 0 | 272 | 0 | 0 | 48 |
| 天罗大蛛网 `snare` | 4 / cast | 0 | 8 | 16 | 0 | 238 | 94 |
| 伏击 `ambush_hit_v6` | 0 / attack | 0 | 0 | 72 | 0 | 0 | 8 |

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

[四维参考板](art-concepts/skill-vfx/05-wither-vfx.jpg)

| 技能 / 稳定 ID | 槽 / 触发 | 前 | 警 | 放 | 弹 | 域 | 击 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 亡骨之甲 `armor` | 0 / hurt | 0 | 0 | 230 | 0 | 80 | 54 |
| 主首 · 凋亡颅 `skull` | 1 / cast | 50 | 0 | 22 | 86 | 36 | 94 |
| 侧首 · 连弹颅 `chorus_skull` | 1 / variant | 50 | 0 | 100 | 100 | 0 | 150 |
| 摄魂低语 `brand` | 2 / cast | 16 | 0 | 112 | 0 | 0 | 86 |
| 骨盾 `ward` | 3 / cast | 14 | 0 | 174 | 0 | 24 | 72 |
| 侧首 · 终鸣爆 `chorus_break` | 3 / variant | 14 | 0 | 160 | 0 | 96 | 96 |
| 三首葬魂曲 `storm` | 4 / cast | 170 | 0 | 460 | 0 | 424 | 82 |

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
- 弹体、拾取胶块和弹垫读取 `ClientObjects.Sample` 的实际运动段，不创建虚构命中或伤害。
- 命中独立保留每个确认落点；条件特效读取服务端确认的目标和层数，不猜附近敌人。
- 敌方叠层标记只读取服务端发给施加者本人的 PrivateMarks；其他视角不显示圈环或计数，受术者自己的 Debuff UI 保留真实层数与时间。
- 环形区域的预警与持续边界不随装饰脉冲缩放；真实地形单元在绘制前复核仍存在。
- 隐身、伪装和形态状态不添加泄露位置的环；护盾与 Buff 租约结束、换职、重载和换世界必须清理。
- 实机及多人验收仍须另行安排，不接受 EULA、不启动游戏、不把历史 beta.8 截图计入本批。
