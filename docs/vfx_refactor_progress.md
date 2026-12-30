# 英雄特效重构进度

已验收基准为[凋零骷髅](wither_skeleton_vfx.md)，本轮保留原样。其余 51 位英雄分 11 批，覆盖 280 条技能记录及 51 套普攻。

勾选表示该批贴图、配置及构建已通过，实机验收另记。色板按暗部、主体、高光排列。每行的五个素材编号顺序为斩弧、范围环、普攻光束、普攻噪声、普攻火花。可在[贴图索引](vfx_assets_index.md)按编号查找原图，右侧配方链接列出各技能使用的完整路径。

## 检查结果与验收方式

- **51 位英雄、331 条动作配方**。11 批分别通过资源校验和构建，包含 51 套普攻及 280 条被动、主动和变招记录。51 组三段色板和 51 组核心贴图组合均互不重复，共用到索引中 198 张贴图。已验收的凋零骷髅继续使用独立配置。
- [公共配置](../fullmod/src/client/resources/assets/mobarena/vfx/roster.json)指定动画时长、范围来源与缓动曲线。每个英雄的色板分为暗部、主体和高光，使用 Alpha Blend 合成。外刃向内加厚 1.9 倍，近战挥击 0.235 秒，受击反馈 0.12 秒，短爆发 0.42 秒，持续效果结束前 0.32 秒坍缩或溶解。扩张用 `easeOutExpo`，消散用 `easeOutCubic`。弹体中心和移动边界跟随战斗模拟。
- [区域解算](../fullmod/src/client/java/dev/mobarena/fullmod/vfx/presets/CombatFootprint.java)使用服务端本次释放的 `$radius` 和 `$length`，分别处理起点扫击、末端扇面、环形空心、十字、矩形和椭圆。点目标的火花与施法手势仅表示命中或起手。299 条[特殊事件映射](../fullmod/src/client/java/dev/mobarena/fullmod/vfx/presets/RosterSignatures.java)还处理复用事件、持续刷新、附着、递进范围及中途取消。
- 复核贴图时，在 `fullmod` 下运行 `python -B tools/vfx_atlas.py` 和 `python -B tools/check_vfx_roster.py --size 257 --frames 13`。高光阈值为 0.985。2,764 组材质、35,932 次采样中，单层高光面积峰值为 5.26%，按透明度加权的峰值为 8.05%。无高光超限或可读性告警。单层贴图采样不含游戏内透视、其他特效叠加、遮挡或实机帧率。
- 完整 Gradle 构建、目录校验、1,336 项自动化测试和 5,380 项地图检查全部通过。已分别核对 JAR 和 MRPACK 中的 216 张索引贴图、51 份新英雄配方、凋零骷髅独立配置和两份共用配置。客户端和服务端应一起更新，旧服务端不会发送新增判定数据。

### 靶场优先抽检

建议先拉至标准俯视远距，固定靶试空放和贴身命中，再用移动靶试射程边缘和打断。涉及队伍可见性的项目需用双方视角复核。

| 重点 | 英雄 | 操作与预期 |
| --- | --- | --- |
| 引导和折射 | 守卫者、远古守卫者 | 转向、绕过棱镜、提前中断。观察主束与支束端点和收尾，确认刷新时不反复闪烁 |
| 蓄力、碰墙、移动判定 | 骷髅马骑兵、熊猫、尸壳、旋风人 | 比较短按和满蓄，贴墙突进。轨迹在实际终点停止，起点与末端范围不脱节 |
| 形态和二段释放 | 末影龙、幻翼、掠夺者 | 空中与落地各施放一次，检查幻翼黑暗后的二次突袭，以及第四发、末弹爆炸和取消大招后的残影 |
| 隐身、假身与陷阱 | 苦力怕、末影人、蜘蛛、洞穴蜘蛛 | 分别从自己、友方和敌方观察，确认未触发的隐形陷阱与真身不会被装饰层暴露 |
| 召唤、移动与续期 | 唤魔者、僵尸、潜影贝、蜜蜂、沼骸 | 移动召唤物、提前收回、连锁触发。光圈与实体一起移动或消散，蜂巢的拾取圈不随模型进化放大 |
| 格挡及跟随 | 骷髅、凋零、巨人、僵尸鹦鹉螺 | 提前破盾，转身移动，测试撞击结束。巨人盾门随人移动但保留起手朝向，鹦鹉螺接触圈半径 1.8 格 |
| 复活和延长 | 僵尸村民、变异巨尸、猪灵蛮兵 | 用救援后开大延长、濒死后参与击杀、狂暴后普攻英雄。检查续期不重播起手，提前结束有退场 |
| 同屏可读性 | 多个施法者 | 叠放地面持续技能并穿插近身攻击。超过渲染预算时优先保留镜头附近的完整效果组 |

**独立玩法疑点**　[铁傀儡 2 技能](../fullmod/src/main/resources/data/mobarena/mobarena/professions/iron_golem.json)的 `bodyguard_bond` 未配置 `statusKey`，而 [bondValid](../fullmod/src/main/java/dev/mobarena/fullmod/server/V19SignatureMechanics.java) 要求守护双方都持有 `iron_golem_bond_v19`。可用友方承伤确认分摊是否成立。本轮未修改分摊规则，也没有为未确认的分摊生成命中反馈。

## 01 · 炽焰与熔核

本批 4 人，含普攻共 25 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 烈焰人 (`blaze`) · #481409 / #FF8A12 / #FFF6B6 · MSK220 / EFK114 / EFK038 / NOS147 / EFK144 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/blaze.json)
- [x] 岩浆怪 (`magma_cube`) · #310C14 / #FF4F12 / #FFE397 · MSK241 / MSK015 / MSK205 / NOS021 / MSK037 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/magma_cube.json)
- [x] 恶魂 (`ghast`) · #461C25 / #FF7141 / #FFE9CD · MSK046 / EFK005 / EFK154 / NOS121 / EFK087 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/ghast.json)
- [x] 焦骸 (`parched`) · #4F280E / #FFB327 / #FFFBD4 · MSK313 / MSK035 / MSK077 / NOS249 / EFK082 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/parched.json)

## 02 · 潮汐与海晶

本批 5 人，含普攻共 31 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 守卫者 (`guardian`) · #063946 / #19F4D1 / #D3FFFA · MSK320 / EFK178 / MSK118 / NOS325 / MSK115 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/guardian.json)
- [x] 远古守卫者 (`elder_guardian`) · #0B214C / #56AEFF / #E2FAFF · EFK167 / MSK141 / MSK292 / NOS015 / EFK089 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/elder_guardian.json)
- [x] 溺尸 (`drowned`) · #063441 / #20CDBD / #C5FFE9 · MSK294 / EFK199 / MSK154 / NOS019 / MSK208 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/drowned.json)
- [x] 僵尸鹦鹉螺 (`zombie_nautilus`) · #082742 / #28CDFF / #D5F9FF · MSK281 / EFK106 / EFK017 / NOS342 / EFK028 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/zombie_nautilus.json)
- [x] 流浪者 (`stray`) · #112C56 / #7DDBFF / #F0FDFF · EFK163 / MSK285 / MSK216 / NOS313 / EFK096 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/stray.json)

## 03 · 末地裂隙

本批 5 人，含普攻共 38 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 末影人 (`enderman`) · #220B40 / #BA55FF / #F2D5FF · EFK246 / MSK033 / MSK307 / NOS290 / MSK025 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/enderman.json)
- [x] 末影螨 (`endermite`) · #2C0F41 / #EC55DD / #FFD9FB · MSK045 / MSK212 / MSK312 / NOS087 / EFK003 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/endermite.json)
- [x] 潜影贝 (`shulker`) · #211346 / #9559FF / #EBDFFF · MSK253 / EFK104 / EFK132 / MSK325 / EFK082 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/shulker.json)
- [x] 末影龙 (`ender_dragon`) · #1B0C2E / #CB47FC / #FDE2FF · MSK310 / EFK206 / MSK280 / NOS135 / MSK231 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/ender_dragon.json)
- [x] 幻术师 (`illusioner`) · #161642 / #767AFF / #E7E8FF · MSK291 / EFK103 / MSK117 / NOS313 / MSK242 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/illusioner.json)

## 04 · 毒沼与蛛丝

本批 5 人，含普攻共 31 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 沼骸 (`bogged`) · #123721 / #84EE38 / #EEFFD4 · MSK082 / MSK213 / MSK123 / NOS339 / EFK133 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/bogged.json)
- [x] 洞穴蜘蛛 (`cave_spider`) · #07371D / #34F375 / #D8FFCE · MSK281 / EFK112 / MSK238 / NOS010 / MSK208 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/cave_spider.json)
- [x] 蜘蛛 (`spider`) · #3F0817 / #FF2F50 / #FFE1DB · MSK294 / MSK212 / MSK238 / NOS081 / MSK114 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/spider.json)
- [x] 蜘蛛骑士 (`spider_jockey`) · #340D42 / #DC52FF / #FFE4FF · MSK291 / EFK135 / MSK216 / NOS303 / MSK224 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/spider_jockey.json)
- [x] 女巫 (`witch`) · #29104B / #B972FF / #F9E5FF · MSK257 / EFK034 / EFK154 / NOS342 / MSK300 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/witch.json)

## 05 · 翠林与花蜜

本批 5 人，含普攻共 32 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 蜜蜂 (`bee`) · #52300C / #FFC322 / #FFF6C0 · MSK310 / MSK218 / MSK077 / NOS339 / EFK134 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/bee.json)
- [x] 嘎枝 (`creaking`) · #12312B / #A3E18D / #F3FFD9 · MSK253 / MSK261 / MSK292 / NOS305 / EFK133 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/creaking.json)
- [x] 熊猫 (`panda`) · #073528 / #32EFA4 / #DDFFEA · MSK259 / EFK005 / MSK154 / NOS230 / EFK021 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/panda.json)
- [x] 史莱姆 (`slime`) · #20430F / #80F82A / #F6FFD5 · MSK048 / MSK030 / MSK269 / NOS328 / EFK089 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/slime.json)
- [x] 僵尸村民 (`zombie_villager`) · #133527 / #31E18B / #E3FFCD · MSK257 / EFK107 / MSK123 / NOS005 / MSK224 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/zombie_villager.json)

## 06 · 雷霆与风压

本批 5 人，含普攻共 30 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 旋风人 (`breeze`) · #0F394D / #52E3FF / #E0FFFF · EFK156 / EFK019 / MSK154 / NOS009 / MSK300 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/breeze.json)
- [x] 闪电苦力怕 (`charged_creeper`) · #0A2051 / #339CFF / #D9F9FF · MSK253 / EFK032 / EFK018 / MSK325 / MSK266 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/charged_creeper.json)
- [x] 骷髅马骑兵 (`skeleton_horse_rider`) · #151B46 / #849CFF / #F1EBFF · MSK120 / MSK228 / MSK117 / NOS243 / MSK266 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/skeleton_horse_rider.json)
- [x] 幻翼 (`phantom`) · #111D49 / #598BFF / #D5E8FF · EFK030 / MSK264 / MSK216 / NOS347 / MSK025 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/phantom.json)
- [x] 坚守者 (`warden`) · #002838 / #00E9DB / #C8FFF3 · MSK048 / EFK005 / MSK305 / NOS293 / MSK122 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/warden.json)

## 07 · 白骨与冥火

本批 5 人，含普攻共 33 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 骷髅 (`skeleton`) · #30364A / #D0DFEE / #FFFBEB · MSK275 / MSK225 / MSK216 / NOS097 / MSK114 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/skeleton.json)
- [x] 恼鬼 (`vex`) · #1D2742 / #66B9FF / #E2F5FF · MSK119 / MSK274 / MSK077 / NOS290 / MSK025 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/vex.json)
- [x] 唤魔者 (`evoker`) · #212D35 / #52EDCA / #E4FFF1 · MSK257 / MSK121 / MSK292 / NOS303 / MSK224 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/evoker.json)
- [x] 凋零 (`wither`) · #211730 / #9765F6 / #F3DFFF · EFK246 / MSK321 / MSK123 / NOS290 / MSK231 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/wither.json)
- [x] 僵尸马 (`zombie_horse`) · #0A2B36 / #32E0E3 / #D4FFFF · EFK167 / EFK199 / EFK017 / NOS290 / EFK144 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/zombie_horse.json)

## 08 · 磐岩与流沙

本批 4 人，含普攻共 24 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 巨人 (`giant`) · #422712 / #F49D43 / #FFF3CE · EFK006 / MSK059 / MSK250 / NOS066 / MSK051 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/giant.json)
- [x] 蠹虫 (`silverfish`) · #302819 / #DAB27C / #FFF6D2 · MSK253 / MSK261 / MSK123 / NOS061 / MSK051 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/silverfish.json)
- [x] 尸壳 (`husk`) · #533211 / #FFCC54 / #FFF9DA · MSK313 / MSK221 / MSK269 / NOS108 / MSK051 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/husk.json)
- [x] 骆驼尸壳 (`camel_husk`) · #492312 / #E99233 / #FFEAC2 · MSK046 / MSK285 / MSK250 / NOS061 / EFK021 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/camel_husk.json)

## 09 · 火药与锻铁

本批 5 人，含普攻共 34 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 掠夺者 (`pillager`) · #38221D / #F98738 / #FFF1CB · EFK006 / MSK284 / MSK312 / NOS160 / EFK021 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/pillager.json)
- [x] 铁傀儡 (`iron_golem`) · #262E41 / #B1D8FF / #F7FCFF · MSK253 / MSK141 / EFK132 / NOS274 / EFK082 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/iron_golem.json)
- [x] 猪灵 (`piglin`) · #422405 / #FFD129 / #FFFBC0 · EFK136 / MSK035 / EFK045 / NOS281 / MSK115 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/piglin.json)
- [x] 苦力怕 (`creeper`) · #183B0D / #A4F53A / #F6FFCA · MSK313 / MSK221 / MSK123 / NOS061 / MSK051 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/creeper.json)
- [x] 劫掠兽 (`ravager`) · #352039 / #DE768C / #FFE7D7 · MSK048 / MSK015 / MSK295 / NOS066 / MSK122 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/ravager.json)

## 10 · 猩红战刃

本批 4 人，含普攻共 26 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 卫道士 (`vindicator`) · #430913 / #F53545 / #FFDCD7 · EFK246 / MSK212 / MSK295 / NOS249 / EFK021 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/vindicator.json)
- [x] 猪灵蛮兵 (`piglin_brute`) · #481708 / #FF7722 / #FFF0A6 · MSK120 / MSK284 / MSK295 / NOS147 / MSK255 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/piglin_brute.json)
- [x] 杀人兔 (`killer_rabbit`) · #3D0015 / #FF2154 / #FFE5EB · MSK045 / EFK033 / MSK312 / NOS097 / EFK003 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/killer_rabbit.json)
- [x] 疣猪兽 (`hoglin`) · #47180E / #F76134 / #FFE4C8 · MSK294 / MSK261 / MSK250 / MSK323 / MSK051 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/hoglin.json)

## 11 · 腐血与瘟疫

本批 4 人，含普攻共 27 条配方。索引、贴图、双端编译及特效测试通过。

- [x] 僵尸 (`zombie`) · #253509 / #A6DC2F / #F3FFBD · MSK045 / MSK213 / MSK123 / NOS168 / EFK087 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/zombie.json)
- [x] 变异巨尸 (`mutant_zombie`) · #27340D / #C3ED3F / #FCFFBB · MSK048 / EFK114 / MSK295 / NOS066 / MSK051 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/mutant_zombie.json)
- [x] 僵尸疣猪兽 (`zoglin`) · #440C0B / #FC3A1E / #FFD8BB · MSK294 / MSK212 / MSK280 / NOS168 / MSK208 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/zoglin.json)
- [x] 僵尸猪灵 (`zombified_piglin`) · #49101B / #FF4840 / #FFE5BF · EFK136 / EFK107 / EFK017 / NOS081 / MSK242 · [配方](../fullmod/src/client/resources/assets/mobarena/vfx/heroes/zombified_piglin.json)
