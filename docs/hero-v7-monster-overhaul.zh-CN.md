# MobArena v7 架构升级方案：LoL 三半径解耦体系与 19 位非人形英雄「酷炫怪物形态」重制总案

> 本文档为 **MobArena Design v7（独立于 v6 人形版，不覆盖 `art-concepts/` 与 v6 文档）** 的核心设计总案：
> 1. 引入《英雄联盟》**游戏机制半径 / 寻路半径 / 选定半径**三半径解耦架构，完成全部 **34 位英雄**（含 `34 掠夺者`）的体型档位、受击公平性与基础数值校准；
> 2. 彻底解放 **19 位原生非人形 / 缺坐骑生物**（18 位纯非人形 + `12 鸡骑士` 补全战斗巨鸡坐骑），放弃生硬的“人类穿生物时装”，全面重构为**「65/15/15/5 生物本位材质层级 + 高精体素武装魔兽」史诗怪物形态**；
> 3. **全量交付完成：19 / 19 位（共 76 张 `1280×720` RGB JPEG）**——已完整覆盖首期样板（`04`/`09`/`11`/`25`）+ 第 1 波（`03`/`05`/`06`/`15`）+ 第 2 波（`08`/`16`/`22`/`12`）+ 第 3 波（`10`/`18`/`26`/`29`）+ 收官第 4 波（`19`/`21`/`28`），并同步附全 34 英雄 LoL 期待体型对标规范，全部存放于独立目录 `docs/art-concepts-v7-monsters/`。

---

## 一、核心底层升级：LoL 三半径解耦体系 × Minecraft 方块格标准

此前强行把末影龙、恶魂、烈焰人、劫掠兽、史莱姆做成人形，本质上是被“统一玩家碰撞箱”绑架。引入 LoL 经典三半径解耦模型（按 **`100 码 = 1.0 方块格`** 映射至 MobArena 俯视竞技场）后，**视觉霸气、走位顺滑、受击公平**三者彻底解耦：

| 参数名称 | 底层判定职责 | LoL 标准档位（码） | MobArena 方块格映射 | 实战设计与平衡意义 |
| :--- | :--- | :--- | :--- | :--- |
| **游戏机制半径**<br>(`Gameplay Radius`) | **受击框（Hurtbox）**、非指向性技能命中判定、普攻/单体技能边缘距离计算基准 | **55**（约德尔人/小体型）<br>**65**（绝大多数标准英雄）<br>**80**（重装战士/巨型坦克） | **0.55 格**（小体型）<br>**0.65 格**（标准体型）<br>**0.80 格**（巨兽/重坦） | ① 小体型魔物（蜜蜂/洞蛛/杀人兔/蠹虫/鸡骑士）靠更小受击框换取灵活走位、规避弹道；<br>② 巨兽（末影龙/劫掠兽/恶魂/守卫者王）更易替后排挡箭，同时普攻射程按**双方半径边缘间距**计算，绝不会因胖而“手短”。 |
| **寻路半径**<br>(`Pathing Radius`) | 单位间物理体积推挤、绕障、穿门过狭缝碰撞 | **35**（大多数标准英雄）<br>**50**（大体型坦克/巨兽） | **0.35 格**（标准）<br>**0.50 格**（大体型巨兽） | 即使视觉宽度达到 3 格的末影龙或恶魂，真实寻路半径仍锁定 **0.50 格**，既能靠更大体积卡位堵路，又能丝滑穿过 ≥1.2 格竞技场门洞不卡模。 |
| **选定半径**<br>(`Selection Radius`) | 鼠标悬停高亮、右键点击/普攻锁定的交互判定圈 | **75 ~ 165 码**（按视觉模型外轮廓独立微调） | **0.75 ~ 1.65 格** | 严格贴合视觉轮廓而非受击框：例如巨型双翼末影龙视觉选定高达 **1.65 格** 极易点选，而受击框仍严格为 **0.80 格**，做到“看着像 Boss、打起来完全公平”。 |

### v7 怪物重制三铁律：65/15/15/5 材质层级、漂浮动态待机 & 禁止滥用球形盾泡
为避免“全身同材质像机械/塑料块”或“所有护盾都是一个圆球”的视觉疲劳，全部 19 位怪物重制统一遵守三条硬规范：
1. **65 / 15 / 15 / 5 生物本位材质配比**（生物本体永远占主导，装备只是束缚/外挂，绝不包壳覆盖）：
   - **~65% 原生生物基础材质**：如劫掠兽的哑光深板岩厚皮、闪电苦力怕的斑驳干燥苔绿植物表皮、烈焰人的暗炭火山烟灰与硫黄火岩、末影龙的黑曜鳞甲。
   - **~15% 过渡柔性/自然材质**：如破损深红战旗布料、做旧焦褐皮革背带/绑带、半透明飘散烟雾与破碎玄武岩碎块。
   - **~15% 克制的古朴武装外件**：仅以绑带/螺栓挂接在关键部位的锻铁镣铐、氧化铜绿避雷尖塔、古旧镀金黑石额饰，**严禁把生物躯干和四肢全包进统一铆钉黑铁壳**。
   - **~5% 高反差发光与锐利焦点击穿**：极克制的眼瞳、体表深裂隙电弧、不规则跳跃火花（**严禁套一层均匀厚度的塑料贴纸式轮廓光晕**）。
2. **漂浮类生物动态待机规范**（适用于 `04 末影龙`、`05 凋零`、`06 远古守卫者`、`08 蜜蜂`、`09 烈焰人`、`15 恶魂`、`16 守卫者`、`22 幻翼`）：
   - 漂浮英雄在待机状态下**绝不做静止木桩**，而是自带持续的原生动态循环：例如 **`09 烈焰人`** 还原原版经典**三层错位高度、不同半径、不同相位的 12 根不对称金焰棒**，待机时便以不同角速度缓慢公转（热量进入 50–89 甜点区后转速骤增）；**`15 恶魂`** 九条触须异步慢摆；**`05 凋零`** 双侧副首微幅独立偏转巡视；**`06/16 守卫者系`** 尾鳍规律轻摆、棘刺随呼吸微幅伸缩；**`08 蜜蜂`/`22 幻翼`** 四翼轻振/宽翼滑翔。
3. **护盾与防御特效差异化（禁止滥用通用球形泡泡）**：
   - 仅高压密闭类（如 `03 苦力怕` 高压壳）使用球形气壳，其余英雄一律采用**高度贴合生物特征的环绕实体/几何护盾**——例如 `05 凋零` 使用 **6 面环绕公转的焦黑骷髅骨盾牌**，`16 守卫者` 使用 **爆弹橙刺 + 6 枚环绕菱形棱镜反制光片**，`08 蜜蜂` 使用 **脚下水平绽放的金色六角蜂巢盾波**，且不再画突兀的摆拍外源飞箭/飞弹。

---

## 二、全 34 英雄 v7 三半径与核心数值总表

> 数值定位锚定 Fabric 0.5.0 竞技场基线（1 级生命区间 `620–1620`，基础移速区间 `325–355` 换算比例）；**粗体标注**为本次 19 位怪物化重制目标，其余 15 位保留现有精致人形/双骑士模型并同步纳入三半径体系。

| # | 英雄 | 形态分类（v7） | 定位 | 游戏半径(码/格) | 寻路半径(码/格) | 选定半径(码/格) | 1级生命 | 护甲/魔抗 | 移速档 | 边缘普攻射程 | 专属/主资源 |
| :---: | :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| 01 | 骷髅 | 保留人形 | 射手 | 65 / 0.65 | 35 / 0.35 | 95 / 0.95 | 660 | 24 / 28 | 335 | 12.0 | 能量 |
| 02 | 僵尸 | 保留人形 | 重坦 | 65 / 0.65 | 35 / 0.35 | 105 / 1.05 | 1120 | 38 / 32 | 335 | 2.8 | 无蓝(耗血) |
| 03 | **苦力怕** | **重制·四足无臂火药魔兽★** | 法坦 | 65 / 0.65 | 35 / 0.35 | 95 / 0.95 | 980 | 32 / 34 | 340 | 2.5 | 怒气(85阈值) |
| 04 | **末影龙** | **重制·双形态巨龙Boss★** | 法坦 | **80 / 0.80** | **50 / 0.50** | **165 / 1.65** | 1320 | 36 / 38 | 340(盘)/325(栖) | 3.8 | 法力 |
| 05 | **凋零** | **重制·悬浮三首魔神★** | 法坦 | **80 / 0.80** | **50 / 0.50** | **145 / 1.45** | 1240 | 34 / 38 | 335 | 11.5 | 能量 |
| 06 | **远古守卫者** | **重制·浮空海晶巨鱼王★** | 硬辅 | **80 / 0.80** | **50 / 0.50** | **145 / 1.45** | 1280 | 40 / 36 | 330 | 10.5 | 法力 |
| 07 | 坚守者 | 保留巨型双足 | 重坦 | **80 / 0.80** | **50 / 0.50** | **135 / 1.35** | 1580 | 44 / 38 | 325 | 3.7 | 能量+目标声纹(3) |
| 08 | **蜜蜂** | **重制·武装花灵巨蜂★** | 软辅 | **55 / 0.55** | 35 / 0.35 | **85 / 0.85** | 640 | 22 / 30 | 345 | 2.5 | 法力(R耗血) |
| 09 | **烈焰人** | **重制·无腿熔炉魔像★** | 法师 | 65 / 0.65 | 35 / 0.35 | **110 / 1.10** | 840 | 28 / 34 | 335 | 10.5 | **热量(0-100)** |
| 10 | **洞穴蜘蛛** | **重制·剧毒八足矿蛛★** | 刺客 | **55 / 0.55** | 35 / 0.35 | **80 / 0.80** | 650 | 24 / 30 | 350 | 2.3 | 能量+目标毒层(4) |
| 11 | **闪电苦力怕** | **重制·四足雷暴魔兽★** | 法坦 | 65 / 0.65 | 35 / 0.35 | **100 / 1.00** | 1020 | 34 / 36 | 340 | 2.5 | 怒气(50/85阈值) |
| 12 | **鸡骑士** | **重制·小僵尸骑战斗巨鸡★** | 刺客 | **55 / 0.55** | 35 / 0.35 | **95 / 0.95** | 680 | 24 / 28 | 350 | 2.6 | 无蓝+**疾羽(5)** |
| 13 | 溺尸 | 保留人形 | 硬辅 | 65 / 0.65 | 35 / 0.35 | 100 / 1.00 | 1040 | 36 / 34 | 335 | 3.6 | 法力 |
| 14 | 末影人 | 保留高挑人形 | 刺客 | 65 / 0.65 | 35 / 0.35 | 115 / 1.15 | 720 | 26 / 32 | 350 | 3.4 | 能量 |
| 15 | **恶魂** | **重制·浮空九须巨魂魔方★** | 法师 | **80 / 0.80** | **50 / 0.50** | **155 / 1.55** | 880 | 24 / 36 | 330 | 11.5 | 法力(R耗血) |
| 16 | **守卫者** | **重制·悬浮独眼海晶棱鱼★** | 法师 | 65 / 0.65 | 35 / 0.35 | **110 / 1.10** | 820 | 30 / 34 | 335 | 11.0 | 法力 |
| 17 | 铁傀儡 | 保留巨型双足 | 重坦 | **80 / 0.80** | **50 / 0.50** | **135 / 1.35** | 1520 | 44 / 36 | 325 | 3.8 | 无蓝+**裂纹(4阶)** |
| 18 | **杀人兔** | **重制·血瞳钢爪魔兔★** | 刺客 | **55 / 0.55** | 35 / 0.35 | **75 / 0.75** | 640 | 24 / 28 | 355 | 2.6 | 无蓝 |
| 19 | **岩浆怪** | **重制·八层分节熔岩魔方★** | 重坦 | **80 / 0.80** | **50 / 0.50** | **125 / 1.25** | 1260 | 40 / 34 | 330 | 2.6 | 能量(E耗血) |
| 20 | 变异巨尸 | 保留巨型双足 | 重坦 | **80 / 0.80** | **50 / 0.50** | **140 / 1.40** | 1620 | 42 / 34 | 325 | 3.0 | 无蓝+**狂化(2)** |
| 21 | **熊猫** | **重制·圆滚武僧战熊★** | 战士 | **80 / 0.80** | **50 / 0.50** | **120 / 1.20** | 1160 | 38 / 34 | 335 | 2.9 | 无蓝+**太极劲(3)** |
| 22 | **幻翼** | **重制·无腿展翼骨膜魔鳐★** | 刺客 | 65 / 0.65 | 35 / 0.35 | **120 / 1.20** | 700 | 24 / 30 | 350 | 3.1 | 能量 |
| 23 | 猪灵 | 保留人形 | 射手 | 65 / 0.65 | 35 / 0.35 | 95 / 0.95 | 680 | 26 / 28 | 340 | 11.0 | **战斗金粒(5档)** |
| 24 | 猪灵蛮兵 | 保留人形 | 战士 | 65 / 0.65 | 35 / 0.35 | 105 / 1.05 | 1080 | 36 / 32 | 345 | 3.2 | 怒气(85阈值) |
| 25 | **劫掠兽** | **重制·四足重装攻城巨兽★** | 重坦 | **80 / 0.80** | **50 / 0.50** | **145 / 1.45** | 1540 | 44 / 36 | 330 | 3.8 | 无蓝+**冲势(100)** |
| 26 | **蠹虫** | **重制·贴地银甲巨蠹★** | 战术辅 | **55 / 0.55** | 35 / 0.35 | **75 / 0.75** | 660 | 28 / 32 | 345 | 2.1 | 能量 |
| 27 | 骷髅马骑兵 | 保留骑乘组合 | 战士 | **80 / 0.80** | **50 / 0.50** | **135 / 1.35** | 1020 | 34 / 32 | 355 | 3.5 | 能量+**驰骋势能** |
| 28 | **史莱姆** | **重制·晶核半透明果冻方块★** | 战士 | 65 / 0.65 | 35 / 0.35 | **115 / 1.15** | 1100 | 34 / 34 | 335 | 2.5 | 无蓝(抢胶) |
| 29 | **蜘蛛** | **重制·黑褐八足暗影巨蛛★** | 刺客 | 65 / 0.65 | 35 / 0.35 | **115 / 1.15** | 740 | 26 / 30 | 350 | 2.7 | 能量 |
| 30 | 蜘蛛骑士 | 保留骑乘组合 | 射手 | **80 / 0.80** | **50 / 0.50** | **135 / 1.35** | 760 | 28 / 30 | 340 | 12.0 | 能量 |
| 31 | 流浪者 | 保留人形 | 射手 | 65 / 0.65 | 35 / 0.35 | 95 / 0.95 | 660 | 24 / 28 | 335 | 13.0 | 能量+**寒霜3环** |
| 32 | 凋零骷髅 | 保留人形 | 战士 | 65 / 0.65 | 35 / 0.35 | 105 / 1.05 | 980 | 34 / 32 | 345 | 3.3 | 能量(Q耗血) |
| 33 | 僵尸猪灵 | 保留人形 | 战士 | 65 / 0.65 | 35 / 0.35 | 105 / 1.05 | 1040 | 36 / 32 | 345 | 3.0 | 能量 |
| 34 | 掠夺者 | 保留人形(新增) | 射手 | 65 / 0.65 | 35 / 0.35 | 100 / 1.00 | 720 | 28 / 28 | 340 | 8.5 / 11.0 | **四膛弹仓(4格)** |

> 注：表中带 `★` 的 **全部 19 位非人形 / 骑鸡重制英雄** 均已完成全套共 **76 张** v7 生物本位怪物资产制作与视觉自检，详见下文第三至七章。

### 2.5 全 34 英雄期待视觉体型与 LoL 英雄体型对标详表

为了把 **LoL 三半径（受击 / 寻路 / 选定）** 精准落到 Minecraft 3D 建模缩放、俯视镜头辨识度与团战压迫感上，全部 34 位英雄按 **5 档视觉体型（Tier S / M- / M+ / L / XL）** 给出明确的期待方块尺寸（`宽/翼展 × 高 × 纵深`，单位：方块格，含漂浮离地高度）与 LoL 实战体型参照：

| 体型档位 | 三半径标准（机/寻/选） | LoL 体型参照原型 | 归属英雄与期待 3D 视觉尺寸（方块格） | 建模与实战手感要求 |
| :--- | :---: | :--- | :--- | :--- |
| **Tier S · 约德尔/微型档**<br>（5 位） | `55 / 35 / 75–95` | 提莫、小炮、凯南、悠米、小纳尔、克烈 | • `26 蠹虫`：贴地极扁 `0.65宽 × 0.55高 × 1.15长`<br>• `18 杀人兔`：紧凑四足 `0.65宽 × 0.85高 × 0.95长`<br>• `10 洞穴蜘蛛`：低伏小毒蛛 `1.05宽 × 0.75高 × 1.10长`<br>• `08 蜜蜂`：浮空小花蜂 `0.85宽 × 0.80高 × 1.05长`（悬空 `+0.45`）<br>• `12 鸡骑士`：小僵尸骑巨鸡 `0.85宽 × 1.35总高 × 1.10长` | 视觉明显小于标准人形（约 0.45x–0.75x 高度），极易靠走位躲非指向弹道；切忌放大成笨重巨兽，保持灵动鬼魅的小体型压迫。 |
| **Tier M- · 标准人形/魔兽档**<br>（11 位） | `65 / 35 / 95–105` | 艾希、EZ、劫、男枪、烬、盖伦、诺手、亚索 | • **偏修长脆皮（选定 95–100）**：`01 骷髅`（`0.75×1.85`）、`31 流浪者`（`0.80×1.85`）、`23 猪灵`（`0.80×1.75`）、`34 掠夺者`（`0.85×1.85`，战旗顶 `2.25`）<br>• **标准法坦/硬辅（选定 95–100）**：`03 苦力怕`（`0.75×1.70×0.80`）、`11 闪电苦力怕`（`0.80×1.75×0.85`，雷弧外扩至 `1.15`）、`13 溺尸`（`0.85×1.85`）<br>• **偏魁梧战士（选定 105）**：`02 僵尸`（`0.95×1.90`）、`24 猪灵蛮兵`（`1.00×1.95`）、`33 僵尸猪灵`（`0.95×1.90`）、`32 凋零骷髅`（高挑剑客 `0.85×2.05`） | 以标准玩家身高（`1.80–1.95 格`）为视觉标尺：射手/刺客肩窄修长、重装战士肩宽加厚 15%–20%，保证俯视角一眼区分脆皮与斗士。 |
| **Tier M+ · 标准受击 · 宽廓特种档**<br>（6 位） | `65 / 35 / 110–120` | 龙王（外环宽）、维克兹、冰鸟（宽翼）、蜘蛛女皇、扎克（初始） | • `14 末影人`：高挑纤细 `0.80宽 × 2.65高`（瘦长压迫感）<br>• `09 烈焰人`：核心 `0.85宽 × 2.05总高`，12 根公转金棒外径 `1.45`（悬空 `+0.40`）<br>• `16 守卫者`：鱼躯 `1.05×1.05`，含三节摆尾总长 `1.85`（悬空 `+0.45`）<br>• `22 幻翼`：扁平宽翼 `2.15翼展 × 0.65高 × 1.45长`（悬空 `+0.65`）<br>• `28 史莱姆`：透明魔方 `1.35×1.35×1.35`（R 弹性拉伸 `0.90–1.90高`）<br>• `29 蜘蛛`：长足宽跨距 `1.55宽 × 0.95高 × 1.50长` | **核心特征：外轮廓大（易点选），中心受击框保持标准 `65`**！例如幻翼宽翼展、烈焰人外环旋转金棒、蜘蛛长腿张开不额外扩大受击判定，兼顾独特造型与敏捷手感。 |
| **Tier L · 重装巨坦 / 重骑 / 大魔方档**<br>（8 位） | `80 / 50 / 120–145` | 狗熊、石头人、人马、猪妹、泰坦、塞恩、奥恩、巨纳尔 | • `21 熊猫`：圆滚战熊 `1.35宽 × 1.70高 × 1.45长`（对标狗熊/酒桶）<br>• `19 岩浆怪`：八层大魔方 `1.60宽 × 1.65高 × 1.60长`（W 弹簧拉伸至 `2.65高`，对标石头人）<br>• `27 骷髅马骑兵`：重骑组合 `1.15宽 × 2.45总高 × 2.20长`（对标人马/芮尔）<br>• `30 蜘蛛骑士`：骑蛛组合 `1.75宽 × 2.15总高 × 1.85长`（对标猪妹）<br>• `17 铁傀儡`：重甲巨像 `1.45宽 × 2.55高`（对标泰坦/加里奥）<br>• `07 坚守者`：幽匿巨坦 `1.50宽 × 2.65高`（对标大招铁男/泰坦）<br>• `20 变异巨尸`：倒三角巨兽 `1.65宽 × 2.70高`（对标塞恩/大招蒙多）<br>• `25 劫掠兽`：四足攻城铁牛 `1.85宽 × 2.15高 × 2.65长`（对标奥恩/巨纳尔） | 视觉宽度与高度明显碾压标准英雄（约 1.35x–1.55x 体量），前排站位具备天然挡弹道与压场气势；寻路锁 `50`（`0.50 格`）确保不卡竞技场标准窄口。 |
| **Tier XL · 霸屏级浮空 Boss 巨兽档**<br>（4 位） | `80 / 50 / 145–165` | 满层大虫子、魔龙希瓦娜、灭世大招剑魔 | • `05 凋零`：宽肩三首魔神 `2.10肩宽 × 2.60高 × 1.35厚`（悬空 `+0.50`，对标灭世剑魔）<br>• `06 远古守卫者`：深海巨鱼王 `2.35含棘宽 × 1.95高 × 3.10含尾长`（悬空 `+0.40`，对标巨化泰坦）<br>• `15 恶魂`：九须巨魂魔方 `2.30×2.30×2.30` 立方体、含垂须总高 `3.40`（悬空 `+0.80`，对标满层大虫子浮空体量）<br>• `04 末影龙`：黑曜紫晶飞龙——盘旋态 `3.80翼展 × 2.10高 × 3.20长`（悬空 `+0.75`）；栖落态收翼 `2.20宽 × 2.25高 × 2.95长`（对标魔龙降世） | 全游顶级视觉震撼力（Boss 压迫感），但**游戏机制半径统一封顶在 `80`（`0.80 格`）、寻路统一封顶 `50`（`0.50 格`）**，仅把鼠标选定半径放大到 `145–165` 贴合庞大外轮廓，彻底避免“体积过大必吃一切技能或卡死地形”的体验灾难。 |

---

## 三、首期 4 位代表性怪物样板全套展示（共 16 张 `1280×720` JPEG · 验收定调基准）

> 所有样板资产均存放于独立目录：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/`（与 v6 人形版完全隔离）。

---

### 样板 A · 04. 末影龙（`ender_dragon` · 真·黑曜紫晶飞龙 Boss）
- **三半径与数值档位**：游戏机制半径 `80`（`0.80 格`）｜ 寻路半径 `50`（`0.50 格`）｜ 选定半径 `165`（`1.65 格`，全游最高视觉压迫感）｜ 1 级生命 `1320` ｜ 护甲 `36` / 魔抗 `38` ｜ 法力 `90`（`3.2/秒`）
- **怪物化后的技能与手感升级**：
  - 彻底甩掉“穿龙甲的人”，改为**真正的四足展翼黑曜紫晶巨龙**：盘旋相真正低空展翼浮翔（移速 `340`），栖落相四爪抓地、宽大黑曜龙翼折叠包覆身侧化作**紫晶棘刺重盾壁垒**（护甲 `+18`、魔抗 `+14`、移速降至 `325`），大体型机制半径 `0.80 格` 让她栖落后成为全游最稳固的法坦墙！
  - **Q1 `盘旋·龙息`**：盘旋俯冲吐息 13 格内半径 3.0 格（较 v6 微扩 0.2 格贴合巨龙吐息宽度），挂「裂晶」；**Q2 `栖落·裂晶咬`**：巨型龙颚横咬前方 4.0 格扇形，命中「裂晶」削减 18 点魔抗；**W1 `盘旋·掠空`** 免控振翼滑翔 4.5 格并减 E 冷却 2 秒；**W2 `栖落·震巢翼风`** 翼盾猛震半径 4.2 格击退虚弱；**E `栖落切换`** 自由切相 + 95 白盾 + 触发被动切相强化；**R `终界大裂隙`** 瞬获 0.5 秒免控，龙爪撕出 13 格次元裂隙并留悬空裂晶塔柱持续灼烧。
- **本样板全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/04-ender-dragon-monster-3view.jpg`
  - 技能释放形变（左盘旋龙息 / 右栖落翼盾震波）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/04-ender-dragon-monster-skill-forms.jpg`
  - 2D 怪物技能图标（6 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/04-ender-dragon-monster-icons.jpg`
  - 技能本体与纯特效模型（无龙体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/04-ender-dragon-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/04-ender-dragon-monster-3view.jpg`）
![v7 04 末影龙 怪物三视图](art-concepts-v7-monsters/models-3views/04-ender-dragon-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/04-ender-dragon-monster-skill-forms.jpg`）
- **左 · 盘旋相 Q1 `盘旋·龙息`**：展翼浮空、龙颚大张喷出纯体素品紫龙息洪流落入沸腾龙息池。
- **右 · 栖落相 E/W2 `震巢翼风`**：四爪扎地重甲蹲踞，紫晶棘翼盾猛然弹开炸出 360° 扇贝紫晶冲击波。
![v7 04 末影龙 技能释放形变](art-concepts-v7-monsters/skill-forms/04-ender-dragon-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（6 格：上左被动晶巢龙鳞 / 上中 Q1 龙息 / 上右 Q2 裂晶咬 / 下左 W 翼风 / 下中 E 龙态切换 / 下右 R 终界大裂隙）
![v7 04 末影龙 怪物技能图标](art-concepts-v7-monsters/skill-icons/04-ender-dragon-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无龙体 · 2×2：`skill-vfx/04-ender-dragon-monster-vfx.jpg`）
![v7 04 末影龙 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/04-ender-dragon-monster-vfx.jpg)

---

### 样板 B · 09. 烈焰人（`blaze` · 无腿悬浮元素火灵 · 三层错位缓转烈焰棒）
- **三半径与数值档位**：游戏机制半径 `65`（`0.65 格`）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `110`（`1.10 格`）｜ 1 级生命 `840` ｜ 护甲 `28` / 魔抗 `34` ｜ 专属资源 **热量 `0–100`**（自然散热 `7/秒`）
- **材质分层与待机动态升级（彻底去除铁炉机械感）**：
  - **多材质高反差构造**：放弃厚重铸铁锅炉躯壳，改用 **硫黄火岩发光头颅**（仅以不对称断裂的古旧镀金黑石额饰点缀，绝非封闭铁盔）+ **通透负空间的暗炭火山烟灰柱** + **松散悬浮的焦黑玄武岩渣片** + **中心裸露白金太阳魔核**，形成哑光炭灰、粗糙玄武岩、炽亮金焰与古铜金的四重层次。
  - **原版不对称三层错位公转美感（含待机持续旋转）**：12 根纤细锐利的焦黑黑曜—炽金结晶烈焰棒（绝非笨重铜油灯管），严格按原版分布为**上层宽环、中层错位环、下层收束尾环**，彼此高度、半径、倾角与相位全部错开，**即便待机也围绕烟核以不同节奏缓慢公转并带出细微金焰烟丝**；热量进入 `50–89` 甜点区时转速翻倍、火光飙升；达到 `≥90` 过热时爆出赤白蒸汽（自灼 60 真伤并强制排热 -60）。
  - **E `护体炉棒`（配色与机制双统一 · 彻底去除违和紫色光圈）**：12 根不对称金焰棒骤然加速向内聚拢，化作倾斜高速旋转的烈焰旋风屏障，并围绕核芯交织出通透的**炽白金—熔琥珀热浪体素护罩与黑炭余烬环**（护盾语义同步由紫盾改为**高额热浪白盾 + 16 护甲 + 12 魔抗**，视觉与下界火灵配色 100% 融洽）；**R `开炉大喷射`**：中轴悬浮的焦黑玄武岩渣片向外炸裂敞开，完全暴露白炽太阳魔核，12 根烈焰棒向四周呈不对称涡轮状张开，轰出 9 格 75° 扇形下界火海！
- **本样板全套 4 张文件绝对路径**：
  - 怪物本体三视图（已按多材质+三层不对称缓转重绘）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/09-blaze-monster-3view.jpg`
  - 技能释放形变（左 E 旋棒炽金热浪盾 / 右 R 裂核涡轮大喷射，已彻底去紫光）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/09-blaze-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框，E 图标已改为炽金热浪护罩）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/09-blaze-monster-icons.jpg`
  - 技能本体与纯特效模型（无烈焰人本体 2×2，右上 E 已改为中空炽金热浪体素穹+旋转金棒）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/09-blaze-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/09-blaze-monster-3view.jpg`）
![v7 09 烈焰人 怪物三视图](art-concepts-v7-monsters/models-3views/09-blaze-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/09-blaze-monster-skill-forms.jpg`）
- **左 · E `护体炉棒`**：12 根错位金焰棒加速内收成倾斜高速公转的旋风屏障，交织出通透炽白金—熔琥珀热浪体素护罩与黑炭余烬环（彻底去紫）。
- **右 · R `开炉大喷射`**：中轴焦黑玄武岩渣片炸裂散开暴露白炽太阳核心，错位金焰棒外翻成涡轮扫出大片体素烈焰与炭烟。
![v7 09 烈焰人 技能释放形变](art-concepts-v7-monsters/skill-forms/09-blaze-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动过热回炉 / 上中 Q 三连火浪 / 上右 W 热流升空排热 / 下左 E 炽金热浪护体炉棒 / 下右 R 开炉大喷射）
![v7 09 烈焰人 怪物技能图标](art-concepts-v7-monsters/skill-icons/09-blaze-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/09-blaze-monster-vfx.jpg`）
![v7 09 烈焰人 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/09-blaze-monster-vfx.jpg)

---

### 样板 C · 11. 闪电苦力怕（`charged_creeper` · 四足无臂纯正方头苔肤 × 环身跃动雷弧）
- **三半径与数值档位**：游戏机制半径 `65`（`0.65 格`）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `100`（`1.00 格`）｜ 1 级生命 `1020` ｜ 护甲 `34` / 魔抗 `36` ｜ 怒气 `0–100`（`50` 怒自动落雷感电 / `85` 怒高压引信）
- **材质分层与怪物技能升级（去头顶双角 + 强化立体环身闪电弧）**：
  - **经典无角纯正苦力怕方头 + 65/15/15/5 生物本位材质**：彻底去掉多余的头顶双角，还原平顶干脆的经典方块苔绿苦力怕头（凹陷眼口透出炽白电青光）；头部、竖长无臂躯干与全部四只短足均保留 **~65% 哑光斑驳苔绿干燥植物表皮**（深处裂出焦黑雷灼纹路）；其上以 **~15% 磨损焦褐皮革交叉背带与四足暗铁接地镣铐** 束缚，背部挂载 **~15% 细长氧化红铜—铜绿避雷尖塔**；并**显著强化环绕全身跃动的多层阶梯白青 3D 体素闪电弧与等离子电带**，自背塔飞跃缠绕躯干与四足，既极具高压风暴魄力又清晰透出底下有机苔肤！
  - **无臂四足实战动作**：普攻为**高压雷躯撞击**（2.5 格）；**W `雷弧穿刺`** 四足雷兽整躯化作水平高压电柱穿刺 4.5 格；**E `泄压雷盾`** 四足扎地，环身电弧剧烈跳动，背部双铜塔向后上方喷射体素蓝白泄压蒸汽，身前展开清透可见苔绿本体的黑曜六角 + 电青双层能量盾挡箭；**R `天雷十字审判`** 四足压地、**有机苔绿躯干撑紧皮带并裂开耀眼白青等离子裂纹**，高空垂直体素雷柱直贯平顶头冠与背塔，轰裂地面 `+` 十字真伤雷沟！
- **本样板全套 4 张文件绝对路径**：
  - 怪物本体三视图（已去头角 + 强化环身立体闪电弧）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/11-charged-creeper-monster-3view.jpg`
  - 技能释放形变（左 E 清透双穹泄压 / 右 R 无角平顶引天雷十字）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/11-charged-creeper-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框，左上被动已改为无角方头环绕强雷弧）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/11-charged-creeper-monster-icons.jpg`
  - 技能本体与纯特效模型（无苦力怕本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/11-charged-creeper-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/11-charged-creeper-monster-3view.jpg`）
![v7 11 闪电苦力怕 怪物三视图](art-concepts-v7-monsters/models-3views/11-charged-creeper-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/11-charged-creeper-monster-skill-forms.jpg`）
- **左 · E `泄压雷盾`**：无角有机苔绿四足扎地，周身强劲阶梯电弧缠绕跃动，背部氧化铜尖塔喷泄蓝白体素蒸汽，身前浮现清透黑曜晶格 + 电青双层雷盾弹碎木箭。
- **右 · R `天雷十字审判`**：四足深压、苔绿躯干在皮带束缚下裂开白青雷纹并被狂躁雷带缠绕，垂直体素天雷柱直贯平顶头冠与背塔轰开地面 `+` 十字雷沟与玄武岩碎块。
![v7 11 闪电苦力怕 技能释放形变](art-concepts-v7-monsters/skill-forms/11-charged-creeper-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动雷电怒壳 / 上中 Q 感电爆 / 上右 W 雷弧穿刺 / 下左 E 泄压雷盾 / 下右 R 天雷十字审判）
![v7 11 闪电苦力怕 怪物技能图标](art-concepts-v7-monsters/skill-icons/11-charged-creeper-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/11-charged-creeper-monster-vfx.jpg`）
![v7 11 闪电苦力怕 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/11-charged-creeper-monster-vfx.jpg)

---

### 样板 D · 25. 劫掠兽（`ravager` · 四足重装灾厄攻城巨兽）
- **三半径与数值档位**：游戏机制半径 `80`（`0.80 格`）｜ 寻路半径 `50`（`0.50 格`）｜ 选定半径 `145`（`1.45 格`）｜ 1 级生命 `1540` ｜ 护甲 `44` / 魔抗 `36` ｜ 无蓝 + 专属资源条 **「蛮角冲势」`0–100`**
- **怪物化后的技能与手感升级**：
  - 彻底回归**四足如牛、巨角铁鞍的灾厄攻城巨兽**：深板岩厚皮外嵌铆钉重铁甲、背部空置铁鞍与铁链、体侧披暗红破损灾厄战旗、硕大平眉巨兽头配重铁护眉板、铁鼻环与两根巨型铁箍象牙战角、四条粗壮铁蹄！
  - 结合大体型三半径（`80 / 50 / 145`），团战中天然充当移动人墙与攻城车：**被动 `蛮角冲势`** 四蹄持续奔跑积攒 0–100 冲势，满势冲撞追加 6% 最大生命物伤 + 破甲 + 白盾；**Q `双角挑`** 两段巨角猛烈上撩击飞前方 3.8 格；**W `灾厄狂哮`** 昂首裂口爆发半径 5 格赤黑恐惧波；**E `御矢重蹄`** 低头顶起铁眉双角冲锋 4 格并挡 2 箭；**R `破城狂奔`** 四足全速冲锋 14 格撞飞沿途全部目标，撞墙或终点震碎半径 3.8 格眩晕！
- **本样板全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/25-ravager-monster-3view.jpg`
  - 技能释放形变（左 W 昂首狂哮 / 右 R 低头四足攻城狂奔）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/25-ravager-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/25-ravager-monster-icons.jpg`
  - 技能本体与纯特效模型（无巨兽本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/25-ravager-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/25-ravager-monster-3view.jpg`）
![v7 25 劫掠兽 怪物三视图](art-concepts-v7-monsters/models-3views/25-ravager-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/25-ravager-monster-skill-forms.jpg`）
- **左 · W `灾厄狂哮`**：前蹄撑地昂首裂口，向四周爆发锯齿状赤黑同心体素狂哮冲击波。
- **右 · R `破城狂奔`**：巨兽压低铁眉双角化作四足攻城锤全速前冲，双角燃起琥珀铁火、四蹄卷起飞溅圆石块与滚滚体素尘浪。
![v7 25 劫掠兽 技能释放形变](art-concepts-v7-monsters/skill-forms/25-ravager-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动蛮角冲势 / 上中 Q 双角挑 / 上右 W 灾厄狂哮 / 下左 E 御矢重蹄 / 下右 R 破城狂奔）
![v7 25 劫掠兽 怪物技能图标](art-concepts-v7-monsters/skill-icons/25-ravager-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/25-ravager-monster-vfx.jpg`）
![v7 25 劫掠兽 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/25-ravager-monster-vfx.jpg)

---

## 四、第 1 波铺开完成：4 位核心魔物 / 浮空巨兽全套展示（共 16 张 `1280×720` JPEG）

---

### 第 1 波 · 03. 苦力怕（`creeper` · 四足无臂有机苔绿火药魔兽）
- **三半径与数值档位**：游戏机制半径 `65`（`0.65 格`）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `95`（`0.95 格`）｜ 1 级生命 `980` ｜ 护甲 `32` / 魔抗 `34` ｜ 怒气 `0–100`（`85` 怒高压引信）
- **材质分层与怪物技能升级**：
  - **65/15/15/5 经典火药苦力怕分层**：严格无角无臂四足体态，通体保留 ~65% 明亮草绿—橄榄苔斑驳有机植物表皮（深凹黑眼口内泛暖琥珀火药余光）；外束深褐皮革背带与粗麻绳固定背部的红白木框黑铁 TNT 火药罐（顶部点燃滋滋冒白烟的橙黄引信）；四足仅配暗铁接地爪扣与微距青铜腹铆钉，与 `11 闪电苦力怕` 的冷铜塔电青雷弧彻底区分！
  - **无臂四足实战动作**：Q「火药爆」四足扎地蓄力膨胀爆球；W「气喷跳」尾腹喷出两段橙白火药烟浪前跃；E「高压壳」四足稳扎、背罐引信骤旺，周身瞬间罩起**360° 全身环绕球形白绿高压气壳**（紧贴包裹整只苦力怕，自然自洽、彻底摒弃无臂生物身前凭空竖盾的违和感）；R「十字过载核心」四足深压、苔绿躯干在皮带下膨胀龟裂透白绿强光，轰出地面 `+` 十字火药爆沟与立柱白烟！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/03-creeper-monster-3view.jpg`
  - 技能释放形变（左 E 360° 球形白绿高压气壳 / 右 R 裂肤十字过载爆，已优化 E）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/03-creeper-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/03-creeper-monster-icons.jpg`
  - 技能本体与纯特效模型（无苦力怕本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/03-creeper-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/03-creeper-monster-3view.jpg`）
![v7 03 苦力怕 怪物三视图](art-concepts-v7-monsters/models-3views/03-creeper-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/03-creeper-monster-skill-forms.jpg`）
- **左 · E `高压壳`**：无角无臂四足紧绷扎地、背罐引信骤旺喷出蒸汽环，整躯被干净自洽的 **360° 球形白绿体素高压气壳与环绕气压带** 包裹。
- **右 · R `十字过载核心`**：四足深压、有机苔绿躯干在皮带束缚下膨胀并裂出炽亮白绿爆缝，脚下轰出巨型白绿 `+` 十字焦裂沟与烟柱。
![v7 03 苦力怕 技能释放形变](art-concepts-v7-monsters/skill-forms/03-creeper-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动引信 / 上中 Q 火药爆 / 上右 W 气喷跳 / 下左 E 高压壳 / 下右 R 十字过载核心）
![v7 03 苦力怕 怪物技能图标](art-concepts-v7-monsters/skill-icons/03-creeper-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/03-creeper-monster-vfx.jpg`）
![v7 03 苦力怕 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/03-creeper-monster-vfx.jpg)

---

### 第 1 波 · 05. 凋零（`wither` · 无腿悬浮重型三首暗黑骸骨魔神）
- **三半径与数值档位**：游戏机制半径 `80`（`0.80 格`）｜ 寻路半径 `50`（`0.50 格`）｜ 选定半径 `145`（`1.45 格`）｜ 1 级生命 `1240` ｜ 护甲 `34` / 魔抗 `38` ｜ 能量 `80`（`6/秒`）
- **材质分层与 Boss 压迫感升级（已强化厚重宽肩厚肋体态 + 360° 自洽环绕盾）**：
  - **65/15/15/5 巨型魔神骸骨构造**：彻底强化躯干压迫感——宽厚锯齿焦黑肩胛骨梁 + 桶状厚重教堂式叠层肋骨笼（内置大体积炽亮苍蓝下界之星）+ 粗壮分节脊骨尾与厚密暗炭灰暴风烟涡；精准 3 颗厚重雕塑感凋零巨颅（中央主首戴裂纹黑铁王冠）+ 宽幅破损炭靛裹尸战旗与厚重锈铁链，全程无腿无臂无权杖。
  - **真·三首联动与环绕黑骷髅骨盾（彻底摒弃球形泡）**：Q1 主首连喷穿透黑颅、Q2 合唱态由两侧副首连射锯齿幽蓝折弹颅；**E1 `骨盾` / 被动 `亡骨之甲`** 改为 **6 面焦黑雕刻骷髅浮雕骨盾牌** 沿倾斜 360° 轨道环绕腰肋缓缓公转（仅以轻盈暗灰/冰蓝轨道烟丝串联，彻底摒弃球形泡泡与外源飞弹）；**R `三首葬魂曲`** 吟唱时**两侧副首彻底脱离宽厚肩梁悬飞在左右**，拖曳幽蓝魂烟与主首三口齐张合唱并召双凋零骷髅！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图（已大幅强化宽肩厚肋魔神压迫感）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/05-wither-monster-3view.jpg`
  - 技能释放形变（左 E1 6 面环绕黑骷髅骨盾牌，无球形泡 / 右 R 三首离体合唱）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/05-wither-monster-skill-forms.jpg`
  - 2D 怪物技能图标（6 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/05-wither-monster-icons.jpg`
  - 技能本体与纯特效模型（无凋零本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/05-wither-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/05-wither-monster-3view.jpg`）
![v7 05 凋零 怪物三视图](art-concepts-v7-monsters/models-3views/05-wither-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/05-wither-monster-skill-forms.jpg`）
- **左 · E1 `骨盾` / 被动 `亡骨之甲`**：严格沿用上方宽肩厚肋铁冠重链魔神本体，彻底去掉球形泡泡，改为 **6 面焦黑嵌铁骷髅浮雕骨盾牌** 沿倾斜 360° 轨道环绕魔神公转，仅以纤细暗灰/冰蓝烟丝相连。
- **右 · R `三首葬魂曲`**：宽厚肩骨两端空出槽位，两颗副首彻底离体并以冰蓝魂烟丝相连悬于左右，三首齐张咆哮喷吐冰蓝魂火、胸腔下界之星爆亮并荡出同心灰蓝体素震波环。
![v7 05 凋零 技能释放形变](art-concepts-v7-monsters/skill-forms/05-wither-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（6 格：上左被动亡骨之甲 / 上中 Q1 凋亡颅 / 上右 Q2 连弹颅 / 下左 W 摄魂低语 / 下中 E1/E2 骨盾终鸣 / 下右 R 三首葬魂曲）
![v7 05 凋零 怪物技能图标](art-concepts-v7-monsters/skill-icons/05-wither-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/05-wither-monster-vfx.jpg`）
![v7 05 凋零 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/05-wither-monster-vfx.jpg)

---

### 第 1 波 · 06. 远古守卫者（`elder_guardian` · 浮空深海神殿海晶巨鱼王）
- **三半径与数值档位**：游戏机制半径 `80`（`0.80 格`）｜ 寻路半径 `50`（`0.50 格`）｜ 选定半径 `145`（`1.45 格`）｜ 1 级生命 `1280` ｜ 护甲 `40` / 魔抗 `36` ｜ 法力 `100`（`3.4/秒`）
- **材质分层与漂浮动态升级**：
  - **65/15/15/5 深海巨兽构造**：彻底去除人形祭司与法杖，还原标志性厚重立方海晶鱼躯 + 12 根对角伸缩尖刺 + 三节摆动长尾鳍——~65% 哑光风化米白骨灰海晶鱼皮鳞甲；~15% 贴附腹尾的湿润深青神殿海藻与藤壶石结；~15% 蚀刻暗青海晶石眉脊、氧化古铜尾环与 12 根暗石青珊瑚橙尖巨棘；~5% 深凹发光绯橙独眼瞳核与海晶灯缝微光。待机时三节尾鳍规律轻摆并飘落细小青色水泡方块。
  - **巨鱼王硬辅手感**：凭 `80 / 50 / 145` 巨兽体积镇守阵前，被动受击 12 根巨棘骤然暴涨亮橙反伤虚弱；Q 额心独眼聚焦青鞘炽橙死光缴械射手；W 甩尾升起海晶礁墙；E 为友军套上浪白 + 黑曜青纹六角免控双穹；R 卷起半径 4 格聚敌恐惧兼群奶深海大漩涡！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/06-elder-guardian-monster-3view.jpg`
  - 技能释放形变（左 被动暴棘 + E 潮甲双穹 / 右 Q 独眼深渊凝视激光）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/06-elder-guardian-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/06-elder-guardian-monster-icons.jpg`
  - 技能本体与纯特效模型（无海怪本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/06-elder-guardian-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/06-elder-guardian-monster-3view.jpg`）
![v7 06 远古守卫者 怪物三视图](art-concepts-v7-monsters/models-3views/06-elder-guardian-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/06-elder-guardian-monster-skill-forms.jpg`）
- **左 · 被动 `海晶棘` + E `潮甲护佑`**：12 根海晶巨棘向外暴涨爆亮炽橙棘尖，周身罩起浪白与黑曜青纹六角免控体素潮盾。
- **右 · Q `深渊凝视`**：巨鱼王前倾、三节尾鳍后盘稳住后坐力，额心巨眼在青色聚焦环内爆亮炽橙射出笔直体素激光。
![v7 06 远古守卫者 技能释放形变](art-concepts-v7-monsters/skill-forms/06-elder-guardian-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动海晶棘 / 上中 Q 深渊凝视 / 上右 W 神殿升礁 / 下左 E 潮甲护佑 / 下右 R 深海大潮眼）
![v7 06 远古守卫者 怪物技能图标](art-concepts-v7-monsters/skill-icons/06-elder-guardian-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/06-elder-guardian-monster-vfx.jpg`）
![v7 06 远古守卫者 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/06-elder-guardian-monster-vfx.jpg)

---

### 第 1 波 · 15. 恶魂（`ghast` · 浮空九须哭魂魔方巨兽）
- **三半径与数值档位**：游戏机制半径 `80`（`0.80 格`）｜ 寻路半径 `50`（`0.50 格`）｜ 选定半径 `155`（`1.55 格`，全游第二大视觉巨兽）｜ 1 级生命 `880` ｜ 护甲 `24` / 魔抗 `36` ｜ 法力 `110`（`4/秒`，R 耗血）
- **材质分层与漂浮动态升级**：
  - **65/15/15/5 幽泣巨魂构造**：彻底告别白袍人形态与法杖，打造真正震慑战场的巨大浮空立方恶魂——~65% 哑光风化雪花石膏白与浅灰灰泥纹理立方幽躯（眼下晕染深灰悲泣泪痕、两侧具腮状气息缝）；~15% 垂悬下方异步慢摆的 **9 条分节素白长触须** 及末梢飘散的半透明白烟方块；~15% 稀疏扣在部分触须与立方顶角的做旧黑铁镣环与断链（凄厉囚魂感，绝不遮挡白躯）；~5% 常态深闭泣眼，施放攻击时骤然暴睁为熔红怒瞳与炽白燃火方口！
  - **视觉霸屏却绝不卡墙**：选定半径高达 `155`、寻路半径锁定 `50`；E「幽烟虚行」整座九须巨方化作半透明银白幽烟虚影上升免疫物理伤害；R「三声长恸」暴睁赤瞳、九须狂舞、大口连轰三轮 24 格超远魂火炮并恐惧震退贴脸敌！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/15-ghast-monster-3view.jpg`
  - 技能释放形变（左 E 半透明幽烟虚影 / 右 R 暴睁燃口吐魂火）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/15-ghast-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/15-ghast-monster-icons.jpg`
  - 技能本体与纯特效模型（无恶魂本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/15-ghast-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/15-ghast-monster-3view.jpg`）
![v7 15 恶魂 怪物三视图](art-concepts-v7-monsters/models-3views/15-ghast-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/15-ghast-monster-skill-forms.jpg`）
- **左 · E `幽烟虚行`**：整座九须素白魔方虚化为半透明银白体素幽烟幻影，在螺旋白烟带中轻盈升腾。
- **右 · R `三声长恸`**：悲泣闭目猛然暴睁为熔红怒瞳与炽白烈焰方口，九条带镣长须狂舞向外轰出白芯赤橙魂火炮与惨红恐惧波。
![v7 15 恶魂 技能释放形变](art-concepts-v7-monsters/skill-forms/15-ghast-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动还泪 / 上中 Q 悲恸泣弹 / 上右 W 空哭诱饵 / 下左 E 幽烟虚行 / 下右 R 三声长恸）
![v7 15 恶魂 怪物技能图标](art-concepts-v7-monsters/skill-icons/15-ghast-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/15-ghast-monster-vfx.jpg`）
![v7 15 恶魂 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/15-ghast-monster-vfx.jpg)

---

## 五、第 2 波铺开完成：4 位飞行与骑乘魔物全套展示（共 16 张 `1280×720` JPEG）

---

### 第 2 波 · 08. 蜜蜂（`bee` · 小体型武装花灵巨蜂）
- **三半径与数值档位**：游戏机制半径 `55`（`0.55 格`，约德尔人级小受击框）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `85`（`0.85 格`）｜ 1 级生命 `640` ｜ 护甲 `22` / 魔抗 `30` ｜ 法力 `96`（`4/秒`，R 耗血）
- **材质分层与技能形态升级**：
  - **65/15/15/5 绒毛花蜂本体**：严格非人形方块大蜜蜂——~65% 哑光毛绒金黄与炭黑条纹蜂躯（绝非反光金属黄）；~15% 四片半透明带翅脉白金体素薄翼与挂满金黄花粉团的六只细毛足；~15% 极轻巧古铜蜂巢颈扣与尾端可伸缩黑金倒刺尾针；~5% 幽青黑光泽像素复眼与飘落金粉微粒。待机四翼高频轻振悬停。
  - **零球形泡守护软辅**：E「繁花之圃」悬舞于盛开的红虞美人/蒲公英/兰花体素花丛上方抖落金粉与绿金 `+` 治愈星辉；R「舍命护巢针」翘尾将黑金尾针巨化突刺击退刺客并喷溅翠绿毒滴，脚下水平绽开**金色六角蜂巢盾波环**护佑友军！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/08-bee-monster-3view.jpg`
  - 技能释放形变（左 E 花圃悬舞撒粉 / 右 R 尾针巨化突刺+水平蜂巢盾波）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/08-bee-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/08-bee-monster-icons.jpg`
  - 技能本体与纯特效模型（无蜜蜂本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/08-bee-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/08-bee-monster-3view.jpg`）
![v7 08 蜜蜂 怪物三视图](art-concepts-v7-monsters/models-3views/08-bee-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/08-bee-monster-skill-forms.jpg`）
- **左 · E `繁花之圃`**：毛绒巨蜂悬舞于体素红虞美人、蒲公英与蓝兰花丛上空，后足抖落金粉云并升腾绿金 `+` 治愈星辉。
- **右 · R `舍命护巢针`**：巨蜂弓身翘尾将发光黑金倒刺尾针巨化刺出喷溅翠绿毒液，同时水平绽开金色六角蜂巢群体护盾波环（无球形泡）。
![v7 08 蜜蜂 技能释放形变](art-concepts-v7-monsters/skill-forms/08-bee-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动采蜜 / 上中 Q 金粉撒 / 上右 W 双振翅 / 下左 E 繁花之圃 / 下右 R 舍命护巢针）
![v7 08 蜜蜂 怪物技能图标](art-concepts-v7-monsters/skill-icons/08-bee-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/08-bee-monster-vfx.jpg`）
![v7 08 蜜蜂 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/08-bee-monster-vfx.jpg)

---

### 第 2 波 · 16. 守卫者（`guardian` · 悬浮独眼海晶棱鱼怪）
- **三半径与数值档位**：游戏机制半径 `65`（`0.65 格`）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `110`（`1.10 格`）｜ 1 级生命 `820` ｜ 护甲 `30` / 魔抗 `34` ｜ 法力 `105`（`4/秒`）
- **材质分层与技能形态升级**：
  - **与 `06` 远古巨鱼王鲜明双生区隔**：更修长敏捷的鲜明**青绿海晶鳞甲鱼躯（~65%）** + 12 根锋利亮珊瑚橙可伸缩棱刺与古铜眼框尾环（~15%）+ 灵动三节摆动橙边尾鳍与青色水珠（~15%）+ 锐利绯红垂直竖瞳（~5%），严格无腿无臂无权杖。
  - **零球形紫泡的棱镜格挡美学**：**E `逆鳞盾`** 彻底去掉违和的圆球紫泡，改为 **12 根炽橙海晶棘刺全长爆弹 + 6 枚锋利青金菱形棱镜反制光片环绕公转**（完美呼应其法术格挡与棱镜折光身份）；**Q `棱光射线`** 独眼穿过连串青色方晶聚焦环轰出炽橙激光！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/16-guardian-monster-3view.jpg`
  - 技能释放形变（左 E 爆弹橙刺+6 枚环绕菱形棱镜光片 / 右 Q 聚焦炽橙激光）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/16-guardian-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/16-guardian-monster-icons.jpg`
  - 技能本体与纯特效模型（无鱼怪本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/16-guardian-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/16-guardian-monster-3view.jpg`）
![v7 16 守卫者 怪物三视图](art-concepts-v7-monsters/models-3views/16-guardian-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/16-guardian-monster-skill-forms.jpg`）
- **左 · E `逆鳞盾`**：12 根炽橙海晶刺全长爆弹，周身环绕 **6 枚悬空青金菱形棱镜反制光片**（彻底去紫泡、几何感拉满）。
- **右 · Q `棱光射线`**：青绿海晶鱼怪前倾、三节尾鳍绷直稳住后坐力，绯红独眼穿过连串方晶青环射出阶梯炽橙激光。
![v7 16 守卫者 技能释放形变](art-concepts-v7-monsters/skill-forms/16-guardian-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动海晶逆刺 / 上中 Q 棱光射线 / 上右 W 摆尾退 / 下左 E 逆鳞棱镜盾 / 下右 R 棱镜折光廊）
![v7 16 守卫者 怪物技能图标](art-concepts-v7-monsters/skill-icons/16-guardian-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/16-guardian-monster-vfx.jpg`）
![v7 16 守卫者 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/16-guardian-monster-vfx.jpg)

---

### 第 2 波 · 22. 幻翼（`phantom` · 无腿展翼夜空骨膜魔鳐）
- **三半径与数值档位**：游戏机制半径 `65`（`0.65 格`）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `120`（`1.20 格`，宽翼展视觉覆盖）｜ 1 级生命 `700` ｜ 护甲 `24` / 魔抗 `30` ｜ 能量 `90`（`6/秒`）
- **材质分层与滑翔动态升级**：
  - **65/15/15/5 骨翼魔鳐本体**：彻底去除人形刺客与双持弯刃，回归无腿无臂低空盘旋的夜空骨膜魔鳐——~65% 哑光午夜深蓝与风暴靛灰破损锯齿皮膜双翼；~15% 外露苍白骨翼骨梁、腹下弯肋与分节骨鞭尾；~15% 翼尖拖散的暗靛淡薰夜雾方块与细微古银骨扣；~5% 炽亮荧光祖母绿夜猎双瞳。
  - **纯翼展空袭动作**：Q「掠翼升」双翼锐利后掠成超音速三角翼，翼尖切出天青靛蓝气流带；E「催眠翼尘」双翼陡然上扬刹停抖振，倾泻靛紫淡薰星尘睡雾与银金弯月星微粒！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/22-phantom-monster-3view.jpg`
  - 技能释放形变（左 Q 后掠超音速滑翔 / 右 E 扬翼倾泻催眠星尘）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/22-phantom-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/22-phantom-monster-icons.jpg`
  - 技能本体与纯特效模型（无幻翼本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/22-phantom-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/22-phantom-monster-3view.jpg`）
![v7 22 幻翼 怪物三视图](art-concepts-v7-monsters/models-3views/22-phantom-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/22-phantom-monster-skill-forms.jpg`）
- **左 · Q `掠翼升`**：骨膜双翼锐利后掠成三角翼高速侧倾滑翔，双翼尖拖出天青靛蓝阶梯体素气流带。
- **右 · E `催眠翼尘`**：双翼猛然高扬刹停抖振，倾泻靛紫淡薰星尘睡雾与银金体素弯月、四角星微粒。
![v7 22 幻翼 技能释放形变](art-concepts-v7-monsters/skill-forms/22-phantom-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动猎夜瞳 / 上中 Q 掠翼升 / 上右 W 俯冲 / 下左 E 催眠翼尘 / 下右 R 暗翼大编队）
![v7 22 幻翼 怪物技能图标](art-concepts-v7-monsters/skill-icons/22-phantom-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/22-phantom-monster-vfx.jpg`）
![v7 22 幻翼 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/22-phantom-monster-vfx.jpg)

---

### 第 2 波 · 12. 鸡骑士（`chicken_jockey` · 真坐骑补全：小僵尸骑披甲暴走战斗公鸡）
- **三半径与数值档位**：游戏机制半径 `55`（`0.55 格`，小体型灵活游击）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `95`（`0.95 格`）｜ 1 级生命 `680` ｜ 护甲 `24` / 魔抗 `28` ｜ 无蓝 + 专属 **「疾羽风行」0–5 格**
- **补全 MobArena 三大骑士拼图（与 `27 骷髅马骑兵`、`30 蜘蛛骑士` 并列）**：
  - **65/15/15/5 人鸡一体构造**：~65% 双足暴走巨型战斗公鸡蓬松雪白—暖乳白体素羽躯（鲜红鸡冠肉垂、锐金鸡喙、双黄爪）+ 背上绿肤破蓝衫疯狂小僵尸；~15% 深褐皮革小鸡鞍、皮缰绳与破损猩红领巾；~15% 克制的古铜护翼边扣、双足暗铁鸡距、歪戴皮铁小头盔与骨铁弯弧啄刃；~5% 纷飞雪白体素羽毛。
  - **人鸡合击与步骑脱身**：Q「三连啄」战鸡腾空展翅猛啄配合背上小僵尸挥刃连划三道金白新月斩弧；E「金蝉脱骑」小僵尸纵身下鸡裹翠白疾风带高速逃逸，原地炸开漫天白羽并留下半透明淡金灵影人鸡假身吸引火力！
- **本英雄全套 4 张文件绝对路径**：
  - 骑乘组合三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/12-chicken-jockey-monster-3view.jpg`
  - 技能释放形变（左 Q 人鸡连扑三连啄 / 右 E 脱骑疾跑+羽爆灵影假骑）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/12-chicken-jockey-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/12-chicken-jockey-monster-icons.jpg`
  - 技能本体与纯特效模型（无人鸡本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/12-chicken-jockey-monster-vfx.jpg`

#### 1) 骑乘组合三视图（`models-3views/12-chicken-jockey-monster-3view.jpg`）
![v7 12 鸡骑士 骑乘三视图](art-concepts-v7-monsters/models-3views/12-chicken-jockey-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/12-chicken-jockey-monster-skill-forms.jpg`）
- **左 · Q `三连啄`**：双足战斗公鸡腾空展翅猛扑、白羽四溅，小僵尸俯身挥刃劈出三道重叠金白新月斩弧与红火星。
- **右 · E `金蝉脱骑`**：小僵尸翻身下鸡裹翠白净化风带极速冲刺，背后留下从白羽爆云中现身的淡金灵影假骑诱敌。
![v7 12 鸡骑士 技能释放形变](art-concepts-v7-monsters/skill-forms/12-chicken-jockey-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动疾羽风行 / 上中 Q 三连啄 / 上右 W 唤鸡围堵 / 下左 E 金蝉脱骑 / 下右 R 战鸡大狂潮）
![v7 12 鸡骑士 怪物技能图标](art-concepts-v7-monsters/skill-icons/12-chicken-jockey-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/12-chicken-jockey-monster-vfx.jpg`）
![v7 12 鸡骑士 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/12-chicken-jockey-monster-vfx.jpg)

---

## 六、第 3 波铺开完成：4 位小体型 / 节肢刺客与干扰魔物全套展示（共 16 张 `1280×720` JPEG）

---

### 第 3 波 · 10. 洞穴蜘蛛（`cave_spider` · 小体型剧毒八足矿道暗蛛）
- **三半径与数值档位**：游戏机制半径 `55`（`0.55 格`，约德尔人级小受击框）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `80`（`0.80 格`）｜ 1 级生命 `650` ｜ 护甲 `24` / 魔抗 `30` ｜ 能量 `90`（`6/秒`）+ 目标毒伤 `0–4 层`
- **材质分层与与 `29 蜘蛛` 的彻底区隔**：
  - **65/15/15/5 剧毒矿蛛构造**：严格精准 8 足（侧视图清晰 4 近侧腿）、更纤瘦低伏的深海青蓝几丁质躯体（~65%）+ 尾腹裂甲内半透明发光的**荧光翠绿毒囊**与滴毒弯螯（~15%）+ 锈蚀矿道铁环足扣与旧矿网尘丝（~15%）+ 8 颗亮红毒眼（~5%），零鞍座、零人形、与黑褐 `29 蜘蛛` 一眼区分！
  - **叠毒无敌钻隙刺杀**：W「暗隙穿」压低八足半躯虚化为靛青电青体素暗影残块穿隙无敌；Q/E 跃起张开滴毒巨螯引爆 1–4 层荧光翠绿毒爆并甩砸半透明毒囊！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/10-cave-spider-monster-3view.jpg`
  - 技能释放形变（左 W 靛青暗影钻隙 / 右 Q/E 毒螯毒囊爆发）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/10-cave-spider-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/10-cave-spider-monster-icons.jpg`
  - 技能本体与纯特效模型（无蜘蛛本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/10-cave-spider-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/10-cave-spider-monster-3view.jpg`）
![v7 10 洞穴蜘蛛 怪物三视图](art-concepts-v7-monsters/models-3views/10-cave-spider-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/10-cave-spider-monster-skill-forms.jpg`）
- **左 · W `暗隙穿`**：纤瘦 8 足青蓝矿蛛低伏急穿，后腹与后足半虚化为靛青体素影雾并拖出中空青色无敌残块。
- **右 · Q `萃毒咬` + E `毒囊`**：矿蛛昂首扬足张开荧光翠绿毒螯迸出毒爆火花，同时甩出半透明荧光绿毒囊溅裂毒液。
![v7 10 洞穴蜘蛛 技能释放形变](art-concepts-v7-monsters/skill-forms/10-cave-spider-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动蚀骨毒 / 上中 Q 萃毒咬 / 上右 W 暗隙穿【已精修为三段式精细矿蛛】/ 下左 E 毒囊 / 下右 R 毒蛛巢穴）
![v7 10 洞穴蜘蛛 怪物技能图标](art-concepts-v7-monsters/skill-icons/10-cave-spider-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/10-cave-spider-monster-vfx.jpg`）
![v7 10 洞穴蜘蛛 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/10-cave-spider-monster-vfx.jpg)

---

### 第 3 波 · 18. 杀人兔（`killer_rabbit` · 极小体型血瞳钢爪煞兔）
- **三半径与数值档位**：游戏机制半径 `55`（`0.55 格`）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `75`（`0.75 格`，全游最小选定框之一）｜ 1 级生命 `640` ｜ 护甲 `24` / 魔抗 `28` ｜ 移速 `355`（全游顶级）｜ 无蓝
- **材质分层与四足爆发刺客升级**：
  - **65/15/15/5 猛兽白兔构造**：彻底去除兔耳兜帽人形与手持短刃，回归原版反差感拉满的四足雪白杀人兔——~65% 哑光蓬松雪白与暖乳白长耳兔毛四足躯体（强健蓄力后腿与圆绒尾）；~15% 颈间破旧暗红布巾与足毛战尘；~15% 单耳暗铁缺口耳箍、深褐皮裹足与绑在双前爪上的**染血锻钢利爪**；~5% 标志性横向发光猩红杀瞳与呲露血牙！
  - **零球形泡格挡与飞扑斩杀**：E「脱刃步」四足凌空灵巧后空翻跃退，在起跳位留下一枚锐利悬空的**金白几何菱晶法术格挡光环**（无球形泡）；R「赤瞳断头斩」贴耳平掠如白影炮弹飞扑，双钢爪扯出巨幅炽亮猩红白边处决扇斩！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/18-killer-rabbit-monster-3view.jpg`
  - 技能释放形变（左 E 后空翻菱晶格挡 / 右 R 赤瞳飞扑断头斩）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/18-killer-rabbit-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/18-killer-rabbit-monster-icons.jpg`
  - 技能本体与纯特效模型（无兔体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/18-killer-rabbit-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/18-killer-rabbit-monster-3view.jpg`）
![v7 18 杀人兔 怪物三视图](art-concepts-v7-monsters/models-3views/18-killer-rabbit-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/18-killer-rabbit-monster-skill-forms.jpg`）
- **左 · E `脱刃步`**：四足煞兔凌空灵巧后翻拖出雪白青风弧，起跳前方悬立锐利金白中空菱晶法术格挡光环（零球形泡）。
- **右 · R `赤瞳断头斩`**：双耳后贴水平飞扑，红瞳拖出炽红流光，钢爪前足撕开巨幅猩红炽白体素处决扇斩。
![v7 18 杀人兔 技能释放形变](art-concepts-v7-monsters/skill-forms/18-killer-rabbit-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动嗜血续跳 / 上中 Q 跃咬 / 上右 W 噬喉 / 下左 E 脱刃步 / 下右 R 赤瞳断头斩）
![v7 18 杀人兔 怪物技能图标](art-concepts-v7-monsters/skill-icons/18-killer-rabbit-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/18-killer-rabbit-monster-vfx.jpg`）
![v7 18 杀人兔 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/18-killer-rabbit-monster-vfx.jpg)

---

### 第 3 波 · 26. 蠹虫（`silverfish` · 极小体型贴地银甲巨蠹）
- **三半径与数值档位**：游戏机制半径 `55`（`0.55 格`）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `75`（`0.75 格`，全游最贴地难点的战术虫）｜ 1 级生命 `660` ｜ 护甲 `28` / 魔抗 `32` ｜ 能量 `90`（`6/秒`）
- **材质分层与石隙抽蓝战术升级**：
  - **65/15/15/5 贴地节甲巨蠹构造**：彻底去除矮个人形斥候，回归原版标志性 7 节渐细贴地毛刺虫躯——~65% 哑光冷银灰与暗锡岩层叠毛刺节甲（边缘带标志性淡灰体素鬃毛与三叉尾须）；~15% 嵌附背脊的青苔圆石与裂纹石砖碎屑；~15% 锋利暗铁凿石双颚与细长银触须；~5% 微暗赤紫虫眼与背缝隐现的紫青抽蓝微光。
  - **破墙钻隙与断层抽蓝**：被动+W「石纹匿/穿隙唤蠹」半躯化作半透明石砖拟态纹理自石块缝隙中冲出；R「石隙大断层」弓起石脊以凿石双颚砸地，撕开喷涌蓝紫抽蓝雾块的锯齿银紫地裂！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/26-silverfish-monster-3view.jpg`
  - 技能释放形变（左 被动/W 石纹拟态穿隙 / 右 R 凿颚劈开抽蓝大断层）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/26-silverfish-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/26-silverfish-monster-icons.jpg`
  - 技能本体与纯特效模型（无虫体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/26-silverfish-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/26-silverfish-monster-3view.jpg`）
![v7 26 蠹虫 怪物三视图](art-concepts-v7-monsters/models-3views/26-silverfish-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/26-silverfish-monster-skill-forms.jpg`）
- **左 · 被动 `石纹匿` + W `穿隙唤蠹`**：贴地巨蠹自裂石砖缝高速窜出，尾节半透明融入银灰石砖拟态并拖出青银免控气带。
- **右 · R `石隙大断层`**：巨蠹弓脊砸落凿石双颚，劈开发光银紫锯齿石隙断层并喷涌蓝紫抽蓝资源方块。
![v7 26 蠹虫 技能释放形变](art-concepts-v7-monsters/skill-forms/26-silverfish-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动石纹匿 / 上中 Q 碎岩颚 / 上右 W 穿隙唤蠹 / 下左 E 震砖掀 / 下右 R 石隙大断层）
![v7 26 蠹虫 怪物技能图标](art-concepts-v7-monsters/skill-icons/26-silverfish-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/26-silverfish-monster-vfx.jpg`）
![v7 26 蠹虫 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/26-silverfish-monster-vfx.jpg)

---

### 第 3 波 · 29. 蜘蛛（`spider` · 黑褐八足暗影攀壁巨蛛）
- **三半径与数值档位**：游戏机制半径 `65`（`0.65 格`）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `115`（`1.15 格`）｜ 1 级生命 `740` ｜ 护甲 `26` / 魔抗 `30` ｜ 能量 `90`（`6/秒`）
- **材质分层与攀壁潜行刺客升级**：
  - **65/15/15/5 暗影猎蛛构造**：严格精准 8 足、无鞍座、无绿毒，与 `10 洞穴蜘蛛` 彻底分家——~65% 哑光深炭褐与浓咖啡棕绒刺几丁质大蛛躯及八条长钩爪攀壁腿；~15% 垂挂腹部与吐丝器的银白亮丝与岩尘；~15% 克制的暗铁背刺铆钉与风化骨质关节环；~5% 额面 8 颗炽亮宝石红复眼与血尖黑螯牙！
  - **真实攀壁射丝与蜕壳脱身**：被动+W「攀壁/抽丝缚」展示 8 足倒挂抓牢竖直青苔石壁高点，向下甩射银白体素粘丝扣住猩红束缚环；E「金蝉空蜕」原地蜕下灰白空心裂壳假身，本体跃入暗炭银白潜行雾带后撤！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/29-spider-monster-3view.jpg`
  - 技能释放形变（左 被动攀壁 + W 射丝拉人 / 右 E 空壳假身 + 潜行跃退）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/29-spider-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/29-spider-monster-icons.jpg`
  - 技能本体与纯特效模型（无蜘蛛本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/29-spider-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/29-spider-monster-3view.jpg`）
![v7 29 蜘蛛 怪物三视图](art-concepts-v7-monsters/models-3views/29-spider-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/29-spider-monster-skill-forms.jpg`）
- **左 · 被动 `攀壁` + W `抽丝缚`**：黑褐 8 足巨蛛牢牢抓附竖直青苔体素石壁，斜向射出紧绷银白蛛丝索锁死猩红目标环。
- **右 · E `金蝉空蜕`**：原地留下一具灰白空心裂开的蜕壳假身，真身凌空后跃并半隐入暗炭银白体素潜行雾带。
![v7 29 蜘蛛 技能释放形变](art-concepts-v7-monsters/skill-forms/29-spider-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动攀壁 / 上中 Q 伏檐扑 / 上右 W 抽丝缚 / 下左 E 金蝉空蜕 / 下右 R 天罗大蛛网）
![v7 29 蜘蛛 怪物技能图标](art-concepts-v7-monsters/skill-icons/29-spider-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/29-spider-monster-vfx.jpg`）
![v7 29 蜘蛛 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/29-spider-monster-vfx.jpg)

---

## 七、收官第 4 波铺开完成：最后 3 位重装魔方与战熊斗士全套展示（共 12 张 `1280×720` JPEG）

---

### 第 4 波 · 19. 岩浆怪（`magma_cube` · 八层分节玄武岩熔岩魔方）
- **三半径与期待体型**：游戏机制半径 `80`（`0.80 格`）｜ 寻路半径 `50`（`0.50 格`）｜ 选定半径 `125`（`1.25 格`）｜ 期待尺寸 `1.60宽 × 1.65高 × 1.60长`（W 弹簧拉伸至 `2.65高`，对标 LoL 石头人）｜ 1 级生命 `1260` ｜ 护甲 `40` / 魔抗 `34` ｜ 能量 `90`（E 耗血）
- **材质分层与纯魔方重坦升级**：
  - **65/15/15/5 火山玄武岩魔方**：彻底去除人形拳套与四肢，还原无臂无腿的 **8 层粗糙焦黑玄武岩水平叠块（~65%）** + 层缝间翻涌的炽橙明黄熔岩液（~15%）+ 角落零星古铜火山符文夹件与黑曜岩脊（~15%）+ 仅位于正面的双燃熔黄红像素眼（~5%）。
  - **经典手风琴拉伸与中层裂颚熔流**：**W `熔岩弹簧`** 八层玄武岩甲片如巨型火焰手风琴纵向拉开，露出中心炽白黄熔岩核心柱凌空弹跳；**E `炽流喷口`** 稳扎地面撬开中层岩片化作熔炉巨颚，向前喷涌夹带玄武岩碎块的直线岩浆洪流！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/19-magma-cube-monster-3view.jpg`
  - 技能释放形变（左 W 八层手风琴熔岩弹簧跃 / 右 E 中层岩颚喷涌直线熔流）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/19-magma-cube-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/19-magma-cube-monster-icons.jpg`
  - 技能本体与纯特效模型（无岩浆怪本体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/19-magma-cube-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/19-magma-cube-monster-3view.jpg`）
![v7 19 岩浆怪 怪物三视图](art-concepts-v7-monsters/models-3views/19-magma-cube-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/19-magma-cube-monster-skill-forms.jpg`）
- **左 · W `熔岩弹簧`**：8 层焦黑玄武岩甲片纵向拉开如炽烈手风琴，暴露中央白黄至熔橙垂直岩浆核心柱并向落点滴落熔浆块与叠层弹簧波环。
- **右 · E `炽流喷口`**：重型叠层魔方稳扎撬开中层岩片如燃烧石颚，向前狂喷炽黄熔橙直线岩浆流与翻滚玄武岩块。
![v7 19 岩浆怪 技能释放形变](art-concepts-v7-monsters/skill-forms/19-magma-cube-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动熔核溅射 / 上中 Q 重压拍 / 上右 W 熔岩弹簧 / 下左 E 炽流喷口 / 下右 R 火山口大爆发）
![v7 19 岩浆怪 怪物技能图标](art-concepts-v7-monsters/skill-icons/19-magma-cube-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/19-magma-cube-monster-vfx.jpg`）
![v7 19 岩浆怪 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/19-magma-cube-monster-vfx.jpg)

---

### 第 4 波 · 21. 熊猫（`panda` · 圆滚武装武僧战熊）
- **三半径与期待体型**：游戏机制半径 `80`（`0.80 格`）｜ 寻路半径 `50`（`0.50 格`）｜ 选定半径 `120`（`1.20 格`）｜ 期待尺寸 `1.35宽 × 1.70高 × 1.45长`（对标 LoL 狗熊/酒桶）｜ 1 级生命 `1160` ｜ 护甲 `38` / 魔抗 `34` ｜ 无蓝 + 专属 **「太极劲」0–3 格**
- **材质分层与零球形泡太极战熊升级**：
  - **65/15/15/5 真实战熊本体**：彻底去除人类僧袍与斗笠，回归敦实厚重的四足方块大熊猫——~65% 哑光蓬松雪白与炭黑绒毛熊躯（宽大熊头圆耳、标志黑眼圈琥珀目、浑圆白肚）；~15% 绿竹腰带与捆扎粗壮前掌的麻绳拳绷带；~15% 胸前古铜太极扣与轻巧竹片护腕；~5% 飘飞翠绿竹叶与黑白劲气。
  - **真球翻滚与仰卧平面太极反震**：**Q `滚滚冲`** 团身缩成黑白方块战熊圆球全速翻滚碾压；**W `醉卧太极`** 彻底摒弃球形罩，熊猫悠然仰卧翻出圆白肚皮，身下铺开**平面发光黑白太极八卦地阵与水平金翠反震波环**，上方完全通透自然！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/21-panda-monster-3view.jpg`
  - 技能释放形变（左 Q 黑白熊球翻滚 / 右 W 仰卧平面太极地阵反震，零球形泡）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/21-panda-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/21-panda-monster-icons.jpg`
  - 技能本体与纯特效模型（无熊体 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/21-panda-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/21-panda-monster-3view.jpg`）
![v7 21 熊猫 怪物三视图](art-concepts-v7-monsters/models-3views/21-panda-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/21-panda-monster-skill-forms.jpg`）
- **左 · Q `滚滚冲`**：胖战熊团身缩成黑白熊球全速翻滚，卷起飞尘方块、黑白太极气带与翠绿竹叶。
- **右 · W `醉卧太极`**：大熊猫悠然仰卧翻肚皮摆出守势，身下铺开平面发光金翠同心反震地环与飞舞竹叶（零球形泡）。
![v7 21 熊猫 技能释放形变](art-concepts-v7-monsters/skill-forms/21-panda-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动太极劲 / 上中 Q 滚滚冲 / 上右 W 醉卧太极 / 下左 E 大喷嚏 / 下右 R 翠竹困阵）
![v7 21 熊猫 怪物技能图标](art-concepts-v7-monsters/skill-icons/21-panda-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体 · 2×2：`skill-vfx/21-panda-monster-vfx.jpg`）
![v7 21 熊猫 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/21-panda-monster-vfx.jpg)

---

### 第 4 波 · 28. 史莱姆（`slime` · 晶核半透明果冻大魔方）
- **三半径与期待体型**：游戏机制半径 `65`（`0.65 格`）｜ 寻路半径 `35`（`0.35 格`）｜ 选定半径 `115`（`1.15 格`）｜ 期待尺寸 `1.35 × 1.35 × 1.35`（R 弹性拉伸范围 `0.90–1.90高`，对标 LoL 扎克）｜ 1 级生命 `1100` ｜ 护甲 `34` / 魔抗 `34` ｜ 无蓝（抢胶博弈）
- **材质分层与极致挤压拉伸升级**：
  - **纯无肢晶莹果冻魔方**：彻底去除穿透明甲戴拳套的人形，回归 1:1 饱满半透明翡翠绿果冻立方体（~65% 高光清透果冻外层与悬浮气泡 + ~20% 内部清晰悬浮的深森林绿实心方核及经典可爱方块双目歪嘴 + ~15% 底部粘附的沼泽苔藓小碎石与水润胶滴）。
  - **夸张弹性形变**：**R `震胶三连跃`** 整块透明大魔方垂直拉长腾空高跃，向四周喷溅晶莹胶滴与 2 团无脸可争抢小胶块；**E+Q** 压扁重拍荧光绿箭头弹床，同时甩出无脸翡翠胶球经石角锐角折射爆开金绿禁锢！
- **本英雄全套 4 张文件绝对路径**：
  - 怪物本体三视图：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/models-3views/28-slime-monster-3view.jpg`
  - 技能释放形变（左 R 纵拉高跃溅可争抢胶团 / 右 E+Q 压扁拍弹床并甩折墙胶球）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-forms/28-slime-monster-skill-forms.jpg`
  - 2D 怪物技能图标（5 格统一铆钉方框）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-icons/28-slime-monster-icons.jpg`
  - 技能本体与纯特效模型（无史莱姆表情 2×2）：`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/skill-vfx/28-slime-monster-vfx.jpg`

#### 1) 怪物本体三视图（`models-3views/28-slime-monster-3view.jpg`）
![v7 28 史莱姆 怪物三视图](art-concepts-v7-monsters/models-3views/28-slime-monster-3view.jpg)

#### 2) 技能释放模型变化（`skill-forms/28-slime-monster-skill-forms.jpg`）
- **左 · R `震胶三连跃`**：透明翡翠大魔方垂直拉长凌空跃起，内部深绿方块眼核随之弹跃，向地面溅出同心胶波与 2 团无脸可争抢胶块。
- **右 · E `奇趣弹床` + Q `弹壁球`**：大魔方压扁拍在荧光绿箭头弹床上，同时甩出无脸翡翠胶球经石块墙角折射爆出金绿禁锢光花。
![v7 28 史莱姆 技能释放形变](art-concepts-v7-monsters/skill-forms/28-slime-monster-skill-forms.jpg)

#### 3) 怪物化 2D 技能图标（5 格：上左被动遗胶 / 上中 Q 弹壁球 / 上右 W 压顶 / 下左 E 奇趣弹床 / 下右 R 震胶三连跃）
![v7 28 史莱姆 怪物技能图标](art-concepts-v7-monsters/skill-icons/28-slime-monster-icons.jpg)

#### 4) 技能本体与纯特效模型（无本体无表情 · 2×2：`skill-vfx/28-slime-monster-vfx.jpg`）
![v7 28 史莱姆 技能纯特效模型](art-concepts-v7-monsters/skill-vfx/28-slime-monster-vfx.jpg)

---

## 八、v7 全量交付收官总表（19 / 19 位 · 76 / 76 张全部完结！）

- **已完成 · 首期样板（4 位 · 16 张）**：`04 末影龙`、`09 烈焰人`（已去铁炉感、三层不对称缓转金棒、彻底去紫光）、`11 闪电苦力怕`（已去双角、有机苔肤 + 强环身雷弧）、`25 劫掠兽`（✅ 验收通过）
- **已完成 · 第 1 波（4 位 · 16 张）**：`03 苦力怕`（360° 高压气壳）、`05 凋零`（厚重宽肩魔神 + 6 面环绕黑骷髅骨盾牌）、`06 远古守卫者`、`15 恶魂`（✅ 验收通过）
- **已完成 · 第 2 波（4 位 · 16 张）**：`08 蜜蜂`、`16 守卫者`（6 枚环绕菱形棱镜光片）、`22 幻翼`、`12 鸡骑士`（补全双足战斗巨鸡坐骑）（✅ 验收通过）
- **已完成 · 第 3 波（4 位 · 16 张）**：`10 洞穴蜘蛛`（右上 W 图标已精修为三段式精细矿蛛）、`18 杀人兔`、`26 蠹虫`、`29 蜘蛛`（✅ 验收通过）
- **已完成 · 收官第 4 波（3 位 · 12 张）**：`19 岩浆怪`、`21 熊猫`、`28 史莱姆`（✅ 全量收官）

### 全套 v7 资产目录结构（`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/docs/art-concepts-v7-monsters/`）
- `models-3views/`：**19 张**（全部 19 位非人形/骑鸡英雄的 65/15/15/5 生物本位三视图）
- `skill-forms/`：**19 张**（全部 19 位英雄的双动态技能释放模型变化图）
- `skill-icons/`：**19 张**（全部 19 位英雄的统一铆钉方框怪物化 2D 技能图标合图）
- `skill-vfx/`：**19 张**（全部 19 位英雄的无人物/无怪物本体 2×2 纯技能特效模型图）
- **总计**：**76 张 `1280×720` RGB JPEG**（外加 v6 保留的 15 位人形/双骑士与新英雄 `34 掠夺者` 资产，构成完整 34 英雄 MobArena 终极美术与设计体系！）
