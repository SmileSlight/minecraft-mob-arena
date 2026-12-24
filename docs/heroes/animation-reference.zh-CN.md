# MobArena 全 52 英雄重构版动画动作参考手册（LoL 动作映射 + modelviewer.lol 原皮直达链接）

> **文档定位**：适配 **A+ 级玩法丰度重构版（LoL 官方文风版）全部 52 名英雄** 的工程级骨骼动画制作规范手册。下游动画 Agent 与 Blender `motion_lab` 管线可直接依据本手册逐动作提取 **英雄联盟（LoL）** 原皮三维姿态、蓄力极值、命中接触帧与随挥惯性。
>
> **核心锚点与直达规则**：
> - 全部链接采用 `https://modelviewer.lol/model-viewer?id=<championKey>000` 官方原皮直达格式（基于 Riot Data Dragon 官方数字 ID 严格校验，点击即看原皮 3D 骨骼与全部动画 Clip）。
> - **既有已验收标杆锚点严格保留**：**骷髅 (`skeleton`)** → [寒冰射手 · 艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000)；**掠夺者 (`pillager`)** → [法外狂徒 · 格雷福斯 (Graves)](https://modelviewer.lol/model-viewer?id=104000) + [戏命师 · 烬 (Jhin)](https://modelviewer.lol/model-viewer?id=202000)；以及 6 名去弓箭/重做英雄（流浪者冰矛、沼骸吹管、焦骸双铳、幻术师飞刃、苦力怕、闪电苦力怕）与末影龙空陆双形态双模型。
> - **33 名 S/A 级重塑与进化英雄全面重映射**：针对新增的**蜘蛛骑士上下半身解耦钩索摆荡与坠马**、**恶魂泽拉斯式升空架炮**、**守卫者海晶棱镜折射**、**烈焰人十二旋棒扩轨过载**、**唤魔者沙皇式挥杖指兵**、**洞穴蜘蛛0.65s高频双生毒牙与拉绊丝**、**恼鬼凯隐式实体穿墙与菲兹倒悬**、**僵尸疣猪兽贝蕾亚式失智疯咬**、**巨人布隆式托举黑曜防弹门**、**铁傀儡波比反突进结界与加里奥天降**、**骆驼双人自由开火战鞍**、**潜影贝发条式遥控子壳核**、**僵尸鹦鹉螺勾墙与缩壳滚撞**、**溺尸派克式潜潮鬼泳与十字引雷斩**、**蠹虫雷克塞潜地背刺与穿厚墙隧道**、**蜜蜂巴德采蜜与烈娜塔狂乱花粉**、**僵尸村民金苹果尸化回光与敲响洪钟**、**僵尸马锤石鬼鞍灯笼与克烈冲锋大道**均给出了精确到单技能 Clip 的一对多拆解参考。

---

## 1. Engine V2 新增空间状态与特殊骨骼绑定规范

除常规三段式帧时序（`前摇 windupMs → 生效 activeMs → 逻辑硬直 logicRecoveryMs → 可打断余韵 animRecoveryMs`）外，本次 A+ 重构新增了 8 类引擎级特殊姿态，Blender 绑定与关键帧制作须遵循以下准则：

| 引擎状态 / 骨骼特性 | 涉及重构英雄 | 骨骼层级与关键帧制作要求 |
| :--- | :--- | :--- |
| `DUAL_BODY_DECOUPLED`（上下半身独立旋转 + 双血条坠骑） | `spider_jockey`、`camel_husk` | **必须拆分底盘移动根骨与骑手瞄准腰骨**：蜘蛛/骆驼底盘朝移动矢量播放奔跑循环，上半身骑手/后座乘客独立实时朝攻击目标扭转开火；蜘蛛骑士需额外制作 `dismount_roll`（破盾坠马翻滚）、`dismount_idle/run/attack` 及 `remount_vault`（吹哨翻身上蛛）。 |
| `SIEGE_MORTAR_STANCE`（高空定桩迫击炮架势） | `ghast`、`pillager` | 恶魂进入 R【泣天仪式】时根骨高度平滑抬升 `+1.4` 格，九根触须向外辐射张开锚定虚空，需制作 `salvo_deploy`、`salvo_aim_loop`、`salvo_fire_recoil`（机身仰冲震颤向天高抛）与 `salvo_pack`。 |
| `SUBTERRANEAN_BURROW`（潜地背刺双姿态） | `silverfish` | 蠹虫需制作完整的地面与潜地两套循环：`burrow_enter`（头朝下扎入地面）、`burrow_idle/move`（躯干沉入地表以下，仅露银色背毛尾刺贴地高频滑行）、`burrow_shoot` 与 `unburrow_knockup`（破土螺旋钻出顶飞）。 |
| `SOLID_WALL_PHASE`（实体墙内灵体潜游） | `vex` | 恼鬼开启 W【掠墙灵体】时双腿向后虚化收拢、双翼贴身如游鱼平滑穿墙；E【倒悬鬼剑】需将根骨旋转 180° 倒立于铁剑剑柄顶端悬停 0.65s 后翻身劈落。 |
| `ORBITING_SUB_RIGS`（离体遥控核与三层轨道环） | `blaze`、`shulker`、`guardian`、`wither` | 烈焰人 12 根炉棒分为上/中/下三层独立轨道骨骼环（支持半径 `1.8 → 3.2 → 4.2` 格动态扩缩与抽棒钉地）；潜影贝包含本体与独立旋转开合的【紫晶子壳核】双模型；凋零左右两颗副首拥有独立于主首的自动偏转吐颅骨骼通道。 |
| `DIRECTIONAL_BULWARK`（随身定向防弹巨门） | `giant`、`breeze` | 巨人 W【坚不可摧】开启时双手托举 `4.2` 格宽黑曜岩门模型锁定朝向，下半身需支持前/后/左/右侧滑步态（`strafe_walk`）而不改变上半身盾门朝向。 |
| `LIVE_GRAB_AND_THROW`（活体擒拿与拖拽挂点） | `mutant_zombie`、`phantom`、`hoglin` | 在变异巨尸右巨掌、幻翼双足爪、疣猪兽双獠牙尖端设立 `victim_attach_socket` 挂点骨骼，确保抓起/拖拽敌方模型期间位置与挥臂抛投抛物线严丝合缝。 |
| `BERSERK_AND_ZOMBIE_BAILOUT`（狂乱与尸化回光抖动） | `zoglin`、`bee`、`zombie_villager` | 僵尸疣猪兽 W【嗜血狂暴】期间头部叠加高频左右撕扯抖动层；被僵尸村民 W【金果救赎】触发**尸化回光**的英雄全身叠加 MC 原版治愈僵尸村民标志性的高频微颤与红光呼吸材质。 |

---

## 2. 全 52 名重构英雄动画参考与 `modelviewer.lol` 原皮速查总表

| # | 英雄 | `hero_id` | 重构分级 | 骨架类型 | 武器 (射程) | 模式 | 主参考 LoL 英雄（原皮直达） | 副参考 / 专项技能拆解（原皮直达） |
| :-: | :--- | :--- | :-: | :--- | :--- | :-: | :--- | :--- |
| 01 | [**蜘蛛骑士**](#hero-01-spider_jockey) | `spider_jockey` | `S级·彻底重塑` | `ARTHROPOD_MOUNTED` | 蛛网骨弓 (7.4格) | 一对多 | [暴怒骑士 · 克烈 (Kled)](https://modelviewer.lol/model-viewer?id=240000) [双血条坠骑与重新上马骨架节奏] + [影哨 · 阿克尚 (Akshan)](https://modelviewer.lol/model-viewer?id=166000) [Q蛛丝钩索圆周摆荡射击] + [蜘蛛女皇 · 伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) [下盘蜘蛛八足奔跑与攀墙] | [无畏战车 · 厄加特 (Urgot)](https://modelviewer.lol/model-viewer?id=6000) [移动中上下半身完全解耦的360度锁定扫射]；[寒冰射手 · 艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) [上半身骷髅拉弓动作] |
| 02 | [**骷髅**](#hero-02-skeleton) | `skeleton` | `B级·保留精修` | `HUMANOID` | 白骨长弓 (8.25格) | 一对一（用户指定） | [寒冰射手 · 艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) [用户指定锚点：标准弓手待机、走射、拉弦与箭雨大招] | [战争女神 · 希维尔 (Sivir)](https://modelviewer.lol/model-viewer?id=15000) [Q回旋骨镖甩腕与接镖微顿]；[皮城女警 · 凯特琳 (Caitlyn)](https://modelviewer.lol/model-viewer?id=51000) [E向后轻跃滑步] |
| 03 | [**掠夺者**](#hero-03-pillager) | `pillager` | `B级·保留精修` | `HUMANOID` | 灾厄重弩 (6.5格) | 一对多（用户指定） | [法外狂徒 · 格雷福斯 (Graves)](https://modelviewer.lol/model-viewer?id=104000) [用户指定：普攻霰弹、换弹、Q火药矢、W烟幕弹、E滑步补弹] + [戏命师 · 烬 (Jhin)](https://modelviewer.lol/model-viewer?id=202000) [用户指定：第四发必暴定格与R四炮架枪谢幕] | — |
| 04 | [**流浪者**](#hero-04-stray) | `stray` | `B级·保留精修` | `JAVELIN_THROWER` | 永冬冰矛 (7.5格) | 一对多 | [惩戒之箭 · 韦鲁斯 (Varus)](https://modelviewer.lol/model-viewer?id=110000) [整体冷冽气质与 W/E/R 技能节奏] + [不屈之枪 · 潘森 (Pantheon)](https://modelviewer.lol/model-viewer?id=80000) [Q按住移动蓄力投掷长枪姿态] | [狂野女猎手 · 奈德丽 (Nidalee)](https://modelviewer.lol/model-viewer?id=76000) [人形态单手投矛普攻生物力学] |
| 05 | [**沼骸**](#hero-05-bogged) | `bogged` | `B级·保留精修` | `BLOWGUN_SNIPER` | 腐沼吹管 (7.2格) | 一对多 | [瘟疫之源 · 图奇 (Twitch)](https://modelviewer.lol/model-viewer?id=29000) [潜伏佝偻体态与 Q/W/E/R 技能节奏] + [迅捷斥候 · 提莫 (Teemo)](https://modelviewer.lol/model-viewer?id=17000) [双手持吹管贴口吹射动作] | — |
| 06 | [**焦骸**](#hero-06-parched) | `parched` | `B级·保留精修` | `DUAL_PISTOL_GUNSLINGER` | 赤阳双铳 (7.4格) | 一对一 | [赏金猎人 · 厄运小姐 (Miss Fortune)](https://modelviewer.lol/model-viewer?id=21000) [双枪女猎手洒脱站姿、一箭双雕跳弹与弹幕时间] | [圣枪游侠 · 卢锡安 (Lucian)](https://modelviewer.lol/model-viewer?id=236000) [走射时左右双铳交替扭胯后座] |
| 07 | [**幻术师**](#hero-07-illusioner) | `illusioner` | `B级·保留精修` | `PRISM_DANCER` | 虚镜飞刃 (7.0格) | 一对多 | [复仇之矛 · 卡莉丝塔 (Kalista)](https://modelviewer.lol/model-viewer?id=429000) [核心武术姿态滑步、Q穿刺转移、W哨兵与R命运召唤] + [卡牌大师 · 崔斯特 (Twisted Fate)](https://modelviewer.lol/model-viewer?id=4000) [魔术师甩腕掷飞刃仪态] | [逆羽 · 霞 (Xayah)](https://modelviewer.lol/model-viewer?id=498000) [E猛甩斗篷扯刃顿挫感] |
| 08 | [**猪灵**](#hero-08-piglin) | `piglin` | `B级·保留精修` | `HUMANOID` | 黑石猎弩 (7.6格) | 一对多 | [暗夜猎手 · 薇恩 (Vayne)](https://modelviewer.lol/model-viewer?id=67000) [单手/双手灵活猎弩走射骨架] + [影哨 · 阿克尚 (Akshan)](https://modelviewer.lol/model-viewer?id=166000) [R锁定目标移动连射清算] | [卡牌大师 · 崔斯特 (Twisted Fate)](https://modelviewer.lol/model-viewer?id=4000) [W掏金锭易物与E弹指抛金币手势]；[探险家 · 伊泽瑞尔 (Ezreal)](https://modelviewer.lol/model-viewer?id=81000) [易物珍珠瞬移姿态] |
| 09 | [**恶魂**](#hero-09-ghast) | `ghast` | `A级·深度进化` | `HOVER` | 哭魂泪晶 (7.8格) | 一对多 | [远古巫灵 · 泽拉斯 (Xerath)](https://modelviewer.lol/model-viewer?id=101000) [R泣天仪式悬空定桩、拉远视角与多发高空迫击炮节奏] + [深渊巨口 · 克格莫 (Kog'Maw)](https://modelviewer.lol/model-viewer?id=96000) [Q鼓腮深吸吐出重型火球] + [虚空之眼 · 维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) [九条触须波浪悬浮姿态] | [死亡颂唱者 · 卡尔萨斯 (Karthus)](https://modelviewer.lol/model-viewer?id=30000) [W降下悬空丧钟]；[冰晶凤凰 · 艾尼维亚 (Anivia)](https://modelviewer.lol/model-viewer?id=34000) [E向后喷雾反冲越墙飘移] |
| 10 | [**守卫者**](#hero-10-guardian) | `guardian` | `S级·彻底重塑` | `HOVER` | 海晶独眼 (7.2格) | 一对多 | [虚空之眼 · 维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) [独眼悬浮姿态、几何折射分裂感与R扫射主激光] + [机械先驱 · 维克托 (Viktor)](https://modelviewer.lol/model-viewer?id=112000) [E向量拖拽切割射线与科技棱镜感] | [天启者 · 卡尔玛 (Karma)](https://modelviewer.lol/model-viewer?id=43000) [Q移动持续连接光束] |
| 11 | [**烈焰人**](#hero-11-blaze) | `blaze` | `S级·彻底重塑` | `HOVER` | 烈焰炉芯 (6.8格) | 一对多 | [机械公敌 · 兰博 (Rumble)](https://modelviewer.lol/model-viewer?id=68000) [控温白热与红温超载机制、R恒温灼烧火海] + [铸星龙王 · 奥瑞利安·索尔 (Aurelion Sol)](https://modelviewer.lol/model-viewer?id=136000) [周身环绕星轨控距动态] + [暗黑元首 · 辛德拉 (Syndra)](https://modelviewer.lol/model-viewer?id=134000) [多悬浮物轨道编队变化] | [复仇焰魂 · 布兰德 (Brand)](https://modelviewer.lol/model-viewer?id=63000) [连发火球手势] |
| 12 | [**唤魔者**](#hero-12-evoker) | `evoker` | `A级·深度进化` | `HUMANOID` | 缄誓法杖 (7.2格) | 一对多 | [沙漠皇帝 · 阿兹尔 (Azir)](https://modelviewer.lol/model-viewer?id=268000) [W立剑侍、普攻指挥剑侍代斩与Q全军直线穿刺集结] + [时光守护者 · 基兰 (Zilean)](https://modelviewer.lol/model-viewer?id=26000) [R赐予不死图腾时光回溯免死] | [诺克萨斯统领 · 斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) [E单手压地唤出交错地脊尖牙] |
| 13 | [**凋零**](#hero-13-wither) | `wither` | `A级·深度进化` | `HOVER` | 凋零主首 (7.0格) | 一对多 | [诺克萨斯统领 · 斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) [悬浮魔王威压、魂屑收集成长与R无尽鸦群抽血升华] + [暗黑元首 · 辛德拉 (Syndra)](https://modelviewer.lol/model-viewer?id=134000) [多球/多首能量倾泻节奏] | [发条魔灵 · 奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) [W暗影坍缩牵引] |
| 14 | [**旋风人**](#hero-14-breeze) | `breeze` | `A级·深度进化` | `HOVER` | 风鸣核心 (6.8格) | 一对多 | [疾风剑豪 · 亚索 (Yasuo)](https://modelviewer.lol/model-viewer?id=157000) [W定向风墙拦截飞行物] + [爆破鬼才 · 吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) [Q脚下风弹无伤爆破火箭跳] + [风暴之怒 · 迦娜 (Janna)](https://modelviewer.lol/model-viewer?id=40000) [双层旋风风裙悬浮与R飓风] | [九尾妖狐 · 阿狸 (Ahri)](https://modelviewer.lol/model-viewer?id=103000) [E踏风灵巧两段空中突进] |
| 15 | [**苦力怕**](#hero-15-creeper) | `creeper` | `B级·保留精修` | `HORROR_SCARECROW` | 导火磷束 (6.4格) | 一对一 | [远古恐惧 · 费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) [无害假身僵立、神经质抽搐、五骨丰登多线吸血与群鸦风暴跳大] | — |
| 16 | [**末影龙**](#hero-16-ender_dragon) | `ender_dragon` | `B级·保留精修` | `WINGED_DUAL` | 终界龙息 / 黑曜龙爪 (7.4格) | 一对多 | [龙血武姬 · 希瓦娜 (Shyvana)](https://modelviewer.lol/model-viewer?id=102000) [魔龙栖落态沉重撕咬、双翼拍地与扑击] + [铸星龙王 · 奥瑞利安·索尔 (Aurelion Sol)](https://modelviewer.lol/model-viewer?id=136000) [翱翔态空中游弋与终末吐息] | [炽炎雏龙 · 斯莫德 (Smolder)](https://modelviewer.lol/model-viewer?id=901000) [翱翔远程龙火弹]；[正义巨像 · 加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) [E天陨俯冲切换形态] |
| 17 | [**幻翼**](#hero-17-phantom) | `phantom` | `A级·深度进化` | `WINGED` | 幻膜翼刃 (2.25格) | 一对多 | [永恒梦魇 · 魔腾 (Nocturne)](https://modelviewer.lol/model-viewer?id=56000) [R黑夜降临关灯压迫与暮影血迹] + [虚空女皇 · 卑尔维斯 (Bel'Veth)](https://modelviewer.lol/model-viewer?id=200000) [蝠翼高速掠飞与翼刃挥斩] + [上古领主 · 斯卡纳 (Skarner)](https://modelviewer.lol/model-viewer?id=72000) [E双爪钳住猎物强行拖行] | [暮光星灵 · 佐伊 (Zoe)](https://modelviewer.lol/model-viewer?id=142000) [W抛洒催眠星尘]；[影流之镰 · 凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) [Q滑翔越墙体态] |
| 18 | [**洞穴蜘蛛**](#hero-18-cave_spider) | `cave_spider` | `S级·彻底重塑` | `ARTHROPOD` | 矿蛛毒螯 (2.1格) | 一对多 | [魔蛇之拥 · 卡西奥佩娅 (Cassiopeia)](https://modelviewer.lol/model-viewer?id=69000) [Q对中毒目标0.65s高频双生毒牙、W缚地毒沼与R正面石化化茧] + [蜘蛛女皇 · 伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) [小体型毒蛛极速八足步态] + [青钢影 · 卡蜜尔 (Camille)](https://modelviewer.lol/model-viewer?id=164000) [E墙体拉线张力感] | [虚空掠夺者 · 卡兹克 (Kha'Zix)](https://modelviewer.lol/model-viewer?id=121000) [近身迅猛双螯撕咬] |
| 19 | [**恼鬼**](#hero-19-vex) | `vex` | `S级·彻底重塑` | `WINGED` | 怨灵铁剑 (2.3格) | 一对多 | [影流之镰 · 凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) [W走进实体墙体内部潜游、Q冲刺旋斩与R钻影破体] + [潮汐海灵 · 菲兹 (Fizz)](https://modelviewer.lol/model-viewer?id=105000) [E倒提铁剑悬空不可被选取与俯冲劈落] | [时间刺客 · 艾克 (Ekko)](https://modelviewer.lol/model-viewer?id=245000) [小体型灵体轻捷挥剑节奏] |
| 20 | [**杀人兔**](#hero-20-killer_rabbit) | `killer_rabbit` | `A级·深度进化` | `QUADRUPED` | 赤瞳利齿 (1.95格) | 一对多 | [无双剑姬 · 菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) [四向破绽击破刷新走位节奏] + [傲之追猎者 · 雷恩加尔 (Rengar)](https://modelviewer.lol/model-viewer?id=107000) [Q灵巧凶狠扑咬] + [痛苦之拥 · 伊芙琳 (Evelynn)](https://modelviewer.lol/model-viewer?id=28000) [R斩杀后潜入血雾后撤] | [迷失之牙 · 纳尔 (Gnar)](https://modelviewer.lol/model-viewer?id=150000) [小型四足兽弹跳步态]；[血港鬼影 · 派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) [W凌空交叉抓痕] |
| 21 | [**末影人**](#hero-21-enderman) | `enderman` | `B级·保留精修` | `HUMANOID_TALL` | 虚空长臂 (2.55格) | 一对多 | [影流之主 · 劫 (Zed)](https://modelviewer.lol/model-viewer?id=238000) [E留影闪烁二段回位与R禁域] + [不祥之刃 · 卡特琳娜 (Katarina)](https://modelviewer.lol/model-viewer?id=55000) [Q瞬步至标记目标身后背刺] | [暗黑元首 · 辛德拉 (Syndra)](https://modelviewer.lol/model-viewer?id=134000) [W双手抱起地面方块投掷] |
| 22 | [**蜘蛛**](#hero-22-spider) | `spider` | `B级·保留精修` | `ARTHROPOD` | 剧毒蛛螯 (2.15格) | 一对多 | [蜘蛛女皇 · 伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) [八足爬行、攀壁与Q同步扑咬] + [诡术妖姬 · 乐芙兰 (LeBlanc)](https://modelviewer.lol/model-viewer?id=7000) [E蜕壳留行走假身与二段换位欺诈] | [魂锁典狱长 · 锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) [W蛛丝拉敌或救友双用手感]；[殇之木乃伊 · 阿木木 (Amumu)](https://modelviewer.lol/model-viewer?id=32000) [R本体假身双圆天罗血网] |
| 23 | [**末影螨**](#hero-23-endermite) | `endermite` | `B级·保留精修` | `ARTHROPOD` | 裂晶口器 (1.9格) | 一对多 | [影流之镰 · 凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) [W钻入敌躯附着寄生与按方向弹射跳出] + [虚空遁地兽 · 雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) [Q口器凶狠二连撕咬] | [虚空掠夺者 · 卡兹克 (Kha'Zix)](https://modelviewer.lol/model-viewer?id=121000) [E虚空折射针与R瞬步斩杀]；[虚空先知 · 玛尔扎哈 (Malzahar)](https://modelviewer.lol/model-viewer?id=90000) [虚空虫多体节蠕动] |
| 24 | [**凋零骷髅**](#hero-24-wither_skeleton) | `wither_skeleton` | `B级·保留精修` | `HUMANOID_TALL` | 炭脊石剑 (2.7格) | 一对多 | [无双剑姬 · 菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) [W劳伦特心眼刀架剑格挡硬控反晕] + [铁铠冥魂 · 莫德凯撒 (Mordekaiser)](https://modelviewer.lol/model-viewer?id=82000) [R轮回绝境画地死斗场] + [破败之王 · 佛耶戈 (Viego)](https://modelviewer.lol/model-viewer?id=234000) [高挑亡灵双手剑客体态] | [诺克萨斯之手 · 德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) [Q环斩回血] |
| 25 | [**僵尸猪灵**](#hero-25-zombified_piglin) | `zombified_piglin` | `A级·深度进化` | `HUMANOID` | 残损金剑 (2.35格) | 一对多 | [祖安怒兽 · 沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) [闻到血债目标四肢发力狂奔追猎] + [铁铠冥魂 · 莫德凯撒 (Mordekaiser)](https://modelviewer.lol/model-viewer?id=82000) [E黄金锁链抓回与R随身剑阵] + [蛮族之王 · 泰达米尔 (Tryndamere)](https://modelviewer.lol/model-viewer?id=23000) [拖金剑暴怒重劈] | [正义巨像 · 加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) [W红眼怒吼群体嘲讽] |
| 26 | [**僵尸**](#hero-26-zombie) | `zombie` | `A级·深度进化` | `HUMANOID` | 腐肉尸爪 (2.2格) | 一对多 | [牧魂人 · 约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) [留墓起尸、W尸爪围墙、喰尸鬼飞扑感染目标与R召唤巨型伴生尸王] + [祖安狂人 · 蒙多医生 (Dr. Mundo)](https://modelviewer.lol/model-viewer?id=36000) [E吞噬尸群爆震狂暴回血] | [祖安怒兽 · 沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) [Q感染撕咬] |
| 27 | [**尸壳**](#hero-27-husk) | `husk` | `S级·彻底重塑` | `HUMANOID` | 绷带枯爪 (2.25格) | 一对多 | [沙漠死神 · 内瑟斯 (Nasus)](https://modelviewer.lol/model-viewer?id=75000) [沙漠死神威压、W流沙枯萎与R死寂沙暴体型暴涨] + [猩红收割者 · 弗拉基米尔 (Vladimir)](https://modelviewer.lol/model-viewer?id=8000) [E化为一滩流沙贴地潜游不可被选取] | [铁铠冥魂 · 莫德凯撒 (Mordekaiser)](https://modelviewer.lol/model-viewer?id=82000) [Q巨型沙碑砸地] |
| 28 | [**变异巨尸**](#hero-28-mutant_zombie) | `mutant_zombie` | `A级·深度进化` | `HUMANOID_BEHEMOTH` | 裂地巨拳 (2.6格) | 一对多 | [亡灵战神 · 赛恩 (Sion)](https://modelviewer.lol/model-viewer?id=14000) [被动死后狂怒复仇、Q蓄力双拳裂地击飞与R蛮牛冲撞] + [腕豪 · 瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) [W/R擒拿活人重摔冲击感] | [迷失之牙 · 纳尔 (Gnar)](https://modelviewer.lol/model-viewer?id=150000) [巨兽纳尔拔地掀岩粗犷力量感] |
| 29 | [**僵尸疣猪兽**](#hero-29-zoglin) | `zoglin` | `S级·彻底重塑` | `QUADRUPED` | 腐血断牙 (2.4格) | 一对多 | [狂厄蔷薇 · 贝蕾亚 (Briar)](https://modelviewer.lol/model-viewer?id=233000) [W开启自我失控疯咬、二段暴击断喉吸血与E蓄力怒吼解除狂暴推墙] + [蛮族之王 · 泰达米尔 (Tryndamere)](https://modelviewer.lol/model-viewer?id=23000) [R无尽怒火锁1血不死死战] | [祖安怒兽 · 沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) [四足疯兽扑咬体态] |
| 30 | [**骷髅马骑兵**](#hero-30-skeleton_horse_rider) | `skeleton_horse_rider` | `A级·深度进化` | `QUADRUPED_MOUNTED` | 亡骑长戟 (2.95格) | 一对一 | [战争之影 · 赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) [铁骑奔袭、移动零前摇Q回旋斩、W雷环回血、E助跑冲撞与R幽冥铁骑冲阵] | [含羞蓓蕾 · 莉莉娅 (Lillia)](https://modelviewer.lol/model-viewer?id=876000) [Q外圈边缘甜点旋戟韵律] |
| 31 | [**卫道士**](#hero-31-vindicator) | `vindicator` | `A级·深度进化` | `HUMANOID` | 断誓巨斧 (2.55格) | 一对一 | [诺克萨斯之手 · 德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) [双手重斧沉稳压迫、Q延迟外圈刮骨回血与R腾空跳劈断头台连斩] | [蛮族之王 · 泰达米尔 (Tryndamere)](https://modelviewer.lol/model-viewer?id=23000) [E叫阵威吓] |
| 32 | [**疣猪兽**](#hero-32-hoglin) | `hoglin` | `A级·深度进化` | `QUADRUPED` | 赤铜巨牙 (2.55格) | 一对多 | [北地之怒 · 瑟庄妮 (Sejuani)](https://modelviewer.lol/model-viewer?id=113000) [刚鬃野猪厚重冲撞体态] + [炼金术士 · 辛吉德 (Singed)](https://modelviewer.lol/model-viewer?id=27000) [W巨牙过肩大背摔抛物线节奏] + [山隐之焰 · 奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) [R折返二次冲撞开团] | [巨魔之王 · 特朗德尔 (Trundle)](https://modelviewer.lol/model-viewer?id=48000) [Q利齿破甲撕咬] |
| 33 | [**猪灵蛮兵**](#hero-33-piglin_brute) | `piglin_brute` | `A级·深度进化` | `HUMANOID` | 堡垒金斧 (2.45格) | 一对多 | [狂战士 · 奥拉夫 (Olaf)](https://modelviewer.lol/model-viewer?id=2000) [越残攻速越快、无视控制狂奔与莽夫劈砍] + [荒漠屠夫 · 雷克顿 (Renekton)](https://modelviewer.lol/model-viewer?id=58000) [Q暴怒碎盾横劈] | [德玛西亚皇子 · 嘉文四世 (Jarvan IV)](https://modelviewer.lol/model-viewer?id=59000) [W震地十字踏] |
| 34 | [**熊猫**](#hero-34-panda) | `panda` | `B级·保留精修` | `QUADRUPED_BIPED` | 太极重掌 (2.3格) | 一对多 | [腕豪 · 瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) [左右重拳交替与E蓄意轰拳中轴真实伤害白盾] + [披甲龙龟 · 拉莫斯 (Rammus)](https://modelviewer.lol/model-viewer?id=33000) [Q缩成黑白球蓄力翻滚] + [德玛西亚皇子 · 嘉文四世 (Jarvan IV)](https://modelviewer.lol/model-viewer?id=59000) [R升起竹林困龙擂台] | [酒桶 · 古拉加斯 (Gragas)](https://modelviewer.lol/model-viewer?id=79000) [W仰卧憨态嘲讽回盾] |
| 35 | [**闪电苦力怕**](#hero-35-charged_creeper) | `charged_creeper` | `B级·保留精修` | `STORM_JUGGERNAUT` | 狂雷电弧 (2.45格) | 一对一 | [不灭狂雷 · 沃利贝尔 (Volibear)](https://modelviewer.lol/model-viewer?id=106000) [四足奔雷冲撞、暴怒撕咬、召雷入盾与天声震落跳大瘫痪防御塔] | — |
| 36 | [**巨人**](#hero-36-giant) | `giant` | `S级·彻底重塑` | `HUMANOID_COLOSSUS` | 磐岩巨掌 (3.15格) | 一对多 | [弗雷尔卓德之心 · 布隆 (Braum)](https://modelviewer.lol/model-viewer?id=201000) [W坚不可摧托起巨型防弹岩门移动护友与R轰山裂地] + [山隐之焰 · 奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) [与自造岩石地形碰撞轰碎成破片] | [生化魔人 · 扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) [E巨臂将两侧敌人合掌对拍眩晕]；[熔岩巨兽 · 墨菲特 (Malphite)](https://modelviewer.lol/model-viewer?id=54000) [山岳巨躯厚重步态] |
| 37 | [**铁傀儡**](#hero-37-iron_golem) | `iron_golem` | `A级·深度进化` | `HUMANOID_HEAVY` | 锻铁巨腕 (2.9格) | 一对多 | [圣锤之毅 · 波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) [W坚定风采金铁结界半空撞停突进] + [正义巨像 · 加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) [R英雄登场超远锁友套盾从天而降] + [蒸汽机器人 · 布里茨 (Blitzcrank)](https://modelviewer.lol/model-viewer?id=53000) [Q双臂高抛上勾拳] | [瓦洛兰之盾 · 塔里克 (Taric)](https://modelviewer.lol/model-viewer?id=44000) [脱战递送虞美人守护羁绊] |
| 38 | [**骆驼尸壳**](#hero-38-camel_husk) | `camel_husk` | `A级·深度进化` | `QUADRUPED_MOUNTED` | 荒漠重蹄 (2.8格) | 一对多 | [河流之王 · 塔姆 (Tahm Kench)](https://modelviewer.lol/model-viewer?id=223000) [护驾搭载队友移动] + [镕铁少女 · 芮尔 (Rell)](https://modelviewer.lol/model-viewer?id=526000) [重装坐骑腾跃重砸开团] + [北地之怒 · 瑟庄妮 (Sejuani)](https://modelviewer.lol/model-viewer?id=113000) [Q平地蓄势长冲] | [牛头酋长 · 阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) [E旋身扬蹄禁锢] |
| 39 | [**岩浆怪**](#hero-39-magma_cube) | `magma_cube` | `A级·深度进化` | `ELASTIC_CUBE` | 熔核重压 (2.3格) | 一对多 | [生化魔人 · 扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) [P致死分裂小块爬回重聚、W原地极度压扁超远橡皮筋大跳与R连续三次弹跳震飞] | [牛头酋长 · 阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) [Q椭圆重砸眩晕]；[复仇焰魂 · 布兰德 (Brand)](https://modelviewer.lol/model-viewer?id=63000) [熔岩裂脉喷发] |
| 40 | [**史莱姆**](#hero-40-slime) | `slime` | `B级·保留精修` | `ELASTIC_CUBE` | 凝胶弹掌 (2.4格) | 一对一 | [生化魔人 · 扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) [果冻体积守恒软弹挤压拉伸、拾取组织块与重压聚怪] | [爆破鬼才 · 吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) [E地面弹床弹飞单位] |
| 41 | [**劫掠兽**](#hero-41-ravager) | `ravager` | `B级·保留精修` | `QUADRUPED_HEAVY` | 攻城巨角 (2.9格) | 一对多 | [圣锤之毅 · 波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) [E英勇冲锋推行钉墙重晕质感] + [牛头酋长 · 阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) [攻城巨兽体态、Q角挑击飞与W震吼] + [山隐之焰 · 奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) [R幻影双兽对冲合围] | — |
| 42 | [**坚守者**](#hero-42-warden) | `warden` | `A级·深度进化` | `HUMANOID_BEHEMOTH` | 幽匿重爪 (2.85格) | 一对多 | [虚空遁地兽 · 雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) [隔墙地听声波涟漪感知] + [扭曲树精 · 茂凯 (Maokai)](https://modelviewer.lol/model-viewer?id=57000) [厚重巨爪压迫步态] + [虚空之眼 · 维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) [R胸腔裂开轰出穿墙音爆光柱] | [牛头酋长 · 阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) [Q双掌撼地]；[诺克萨斯统领 · 斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) [E循声索命回扯] |
| 43 | [**嘎枝**](#hero-43-creaking) | `creaking` | `A级·深度进化` | `HUMANOID_ASYMMETRIC` | 枯木钩爪 (2.65格) | 一对多 | [远古恐惧 · 费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) [不对称枯木偶诡异僵直抽搐步态] + [魔蛇之拥 · 卡西奥佩娅 (Cassiopeia)](https://modelviewer.lol/model-viewer?id=69000) [R正视与背对双向视线判定张力] + [扭曲树精 · 茂凯 (Maokai)](https://modelviewer.lol/model-viewer?id=57000) [Q地根穿刺与树皮质感] | — |
| 44 | [**潜影贝**](#hero-44-shulker) | `shulker` | `S级·彻底重塑` | `ELASTIC_CUBE` | 潜影核芯 (6.5格) | 一对多 | [发条魔灵 · 奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) [离体魔偶球体指挥Q/W/E/R全套双焦点操控节奏] + [魂锁典狱长 · 锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) [E空间盒点击折跃救人] | [唤潮鲛姬 · 娜美 (Nami)](https://modelviewer.lol/model-viewer?id=267000) [W反重力水泡垂直失重升空感]；[披甲龙龟 · 拉莫斯 (Rammus)](https://modelviewer.lol/model-viewer?id=33000) [本体原地闭壳防御] |
| 45 | [**僵尸鹦鹉螺**](#hero-45-zombie_nautilus) | `zombie_nautilus` | `S级·彻底重塑` | `HOVER` | 深海锈锚 (2.5格) | 一对多 | [深海泰坦 · 诺提勒斯 (Nautilus)](https://modelviewer.lol/model-viewer?id=111000) [被动平A定身、Q勾人/勾墙双用锚、E三环暗流与R深海追踪冲击水柱] + [披甲龙龟 · 拉莫斯 (Rammus)](https://modelviewer.lol/model-viewer?id=33000) [W缩入黄金比例鹦鹉螺壳高速旋转冲撞] | — |
| 46 | [**溺尸**](#hero-46-drowned) | `drowned` | `S级·彻底重塑` | `HUMANOID` | 海藻三叉戟 (2.6格) | 一对一 | [血港鬼影 · 派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) [潜泳灰血再生、蓄力鱼叉勾拉、魅影残影回撞眩晕与涌泉之恨十字跃斩分钱] | [潮汐海灵 · 菲兹 (Fizz)](https://modelviewer.lol/model-viewer?id=105000) [三叉戟穿刺挥舞细节] |
| 47 | [**远古守卫者**](#hero-47-elder_guardian) | `elder_guardian` | `A级·深度进化` | `HOVER` | 古神独眼 (6.4格) | 一对多 | [虚空之眼 · 维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) [Q古神威压疲劳死光] + [牧魂人 · 约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) [W升起方形海底神殿石墙] + [发条魔灵 · 奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) [R沧溟漩眼三轮向心拖拽] | [时光守护者 · 基兰 (Zilean)](https://modelviewer.lol/model-viewer?id=26000) [E深海高压时间凝滞力场感] |
| 48 | [**蠹虫**](#hero-48-silverfish) | `silverfish` | `A级·深度进化` | `ARTHROPOD` | 蛀石口器 (2.05格) | 一对多 | [虚空遁地兽 · 雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) [潜地露背鳍游走、隔墙地听、破土顶飞与挖掘双向隧道] + [星界游神 · 巴德 (Bard)](https://modelviewer.lol/model-viewer?id=432000) [W凿穿厚墙供全队穿梭的神奇旅程通道] | [岩雀 · 塔莉垭 (Taliyah)](https://modelviewer.lol/model-viewer?id=163000) [E蛀空石板塌方与R地脉裂谷] |
| 49 | [**蜜蜂**](#hero-49-bee) | `bee` | `S级·彻底重塑` | `WINGED_TINY` | 金蜜飞针 (6.5格) | 一对多 | [星界游神 · 巴德 (Bard)](https://modelviewer.lol/model-viewer?id=432000) [全图采集野花加速成长、Q二段连人/钉墙眩晕与W渐熟圣坛] + [炼金男爵 · 烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) [R宽幅致幻花粉巨浪令敌军失控狂乱互殴] | [魔法猫咪 · 悠米 (Yuumi)](https://modelviewer.lol/model-viewer?id=350000) [轻巧悬停摆尾体态]；[明烛 · 米利欧 (Milio)](https://modelviewer.lol/model-viewer?id=902000) [E传粉附魔友军普攻] |
| 50 | [**女巫**](#hero-50-witch) | `witch` | `A级·深度进化` | `HUMANOID` | 蒸馏魔杖 (7.0格) | 一对多 | [异画师 · 彗 (Hwei)](https://modelviewer.lol/model-viewer?id=910000) [多元素技能组合反应节奏] + [爆破鬼才 · 吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) [从宽袖中抡臂抛掷圆底烧瓶] + [炼金男爵 · 烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) [R架设炼金沸腾大坩埚] | [卡牌大师 · 崔斯特 (Twisted Fate)](https://modelviewer.lol/model-viewer?id=4000) [指尖切瓶手势] |
| 51 | [**僵尸村民**](#hero-51-zombie_villager) | `zombie_villager` | `S级·彻底重塑` | `HUMANOID` | 翡翠天平 (6.6格) | 一对多 | [炼金男爵 · 烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) [W及时救难金苹果尸化回光砍人复活与奸商气质] + [山隐之焰 · 奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) [被动局内为队友传说成装打铁升级大师词条] | [时光守护者 · 基兰 (Zilean)](https://modelviewer.lol/model-viewer?id=26000) [关键帧逆天改命手势]；[瓦洛兰之盾 · 塔里克 (Taric)](https://modelviewer.lol/model-viewer?id=44000) [R敲响村庄黄金大钟声波显形] |
| 52 | [**僵尸马**](#hero-52-zombie_horse) | `zombie_horse` | `A级·深度进化` | `QUADRUPED` | 冥火铁蹄 (2.5格) | 一对多 | [魂锁典狱长 · 锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) [Q套马索拉扯与W投出幽冥鬼鞍灯笼接队友飞回] + [暴怒骑士 · 克烈 (Kled)](https://modelviewer.lol/model-viewer?id=240000) [R冲啊铺开超远全军加速冲锋走廊] + [战争之影 · 赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) [幽灵战马奔腾骨架] | [含羞蓓蕾 · 莉莉娅 (Lillia)](https://modelviewer.lol/model-viewer?id=876000) [轻捷扬蹄身法] |

---

## 3. 全量 115 名参考 LoL 英雄 `modelviewer.lol` 原皮直达索引表

| # | LoL 英雄（中 / 英） | 官方原皮 ID | `modelviewer.lol` 原皮直达链接 | 服务的 MobArena 重构英雄（主参考 / 副参考 / 单动作） | 复用数 |
| :-: | :--- | :-: | :--- | :--- | :-: |
| 001 | 正义巨像 · 加里奥 (`Galio`) | `3000` | https://modelviewer.lol/model-viewer?id=3000 | **主**：铁傀儡(`iron_golem`) ｜ **副**：末影龙(`ender_dragon`)、僵尸猪灵(`zombified_piglin`) ｜ **单动作**：巨人(`giant`)、僵尸村民(`zombie_villager`) | 5 |
| 002 | 祖安怒兽 · 沃里克 (`Warwick`) | `19000` | https://modelviewer.lol/model-viewer?id=19000 | **主**：僵尸猪灵(`zombified_piglin`) ｜ **副**：僵尸(`zombie`)、僵尸疣猪兽(`zoglin`) ｜ **单动作**：幻翼(`phantom`)、杀人兔(`killer_rabbit`) | 5 |
| 003 | 牛头酋长 · 阿利斯塔 (`Alistar`) | `12000` | https://modelviewer.lol/model-viewer?id=12000 | **主**：劫掠兽(`ravager`) ｜ **副**：骆驼尸壳(`camel_husk`)、岩浆怪(`magma_cube`)、坚守者(`warden`) | 4 |
| 004 | 诺克萨斯统领 · 斯维因 (`Swain`) | `50000` | https://modelviewer.lol/model-viewer?id=50000 | **主**：凋零(`wither`) ｜ **副**：唤魔者(`evoker`)、坚守者(`warden`) ｜ **单动作**：烈焰人(`blaze`) | 4 |
| 005 | 爆破鬼才 · 吉格斯 (`Ziggs`) | `115000` | https://modelviewer.lol/model-viewer?id=115000 | **主**：旋风人(`breeze`)、女巫(`witch`) ｜ **副**：史莱姆(`slime`) ｜ **单动作**：僵尸村民(`zombie_villager`) | 4 |
| 006 | 虚空之眼 · 维克兹 (`Vel'Koz`) | `161000` | https://modelviewer.lol/model-viewer?id=161000 | **主**：恶魂(`ghast`)、守卫者(`guardian`)、坚守者(`warden`)、远古守卫者(`elder_guardian`) | 4 |
| 007 | 山隐之焰 · 奥恩 (`Ornn`) | `516000` | https://modelviewer.lol/model-viewer?id=516000 | **主**：疣猪兽(`hoglin`)、巨人(`giant`)、劫掠兽(`ravager`)、僵尸村民(`zombie_villager`) | 4 |
| 008 | 腕豪 · 瑟提 (`Sett`) | `875000` | https://modelviewer.lol/model-viewer?id=875000 | **主**：变异巨尸(`mutant_zombie`)、熊猫(`panda`) ｜ **单动作**：巨人(`giant`)、坚守者(`warden`) | 4 |
| 009 | 卡牌大师 · 崔斯特 (`Twisted Fate`) | `4000` | https://modelviewer.lol/model-viewer?id=4000 | **主**：幻术师(`illusioner`) ｜ **副**：猪灵(`piglin`)、女巫(`witch`) | 3 |
| 010 | 蛮族之王 · 泰达米尔 (`Tryndamere`) | `23000` | https://modelviewer.lol/model-viewer?id=23000 | **主**：僵尸猪灵(`zombified_piglin`)、僵尸疣猪兽(`zoglin`) ｜ **副**：卫道士(`vindicator`) | 3 |
| 011 | 时光守护者 · 基兰 (`Zilean`) | `26000` | https://modelviewer.lol/model-viewer?id=26000 | **主**：唤魔者(`evoker`) ｜ **副**：远古守卫者(`elder_guardian`)、僵尸村民(`zombie_villager`) | 3 |
| 012 | 披甲龙龟 · 拉莫斯 (`Rammus`) | `33000` | https://modelviewer.lol/model-viewer?id=33000 | **主**：熊猫(`panda`)、僵尸鹦鹉螺(`zombie_nautilus`) ｜ **副**：潜影贝(`shulker`) | 3 |
| 013 | 天启者 · 卡尔玛 (`Karma`) | `43000` | https://modelviewer.lol/model-viewer?id=43000 | **副**：守卫者(`guardian`) ｜ **单动作**：远古守卫者(`elder_guardian`)、僵尸村民(`zombie_villager`) | 3 |
| 014 | 蜘蛛女皇 · 伊莉丝 (`Elise`) | `60000` | https://modelviewer.lol/model-viewer?id=60000 | **主**：蜘蛛骑士(`spider_jockey`)、洞穴蜘蛛(`cave_spider`)、蜘蛛(`spider`) | 3 |
| 015 | 发条魔灵 · 奥莉安娜 (`Orianna`) | `61000` | https://modelviewer.lol/model-viewer?id=61000 | **主**：潜影贝(`shulker`)、远古守卫者(`elder_guardian`) ｜ **副**：凋零(`wither`) | 3 |
| 016 | 圣锤之毅 · 波比 (`Poppy`) | `78000` | https://modelviewer.lol/model-viewer?id=78000 | **主**：铁傀儡(`iron_golem`)、劫掠兽(`ravager`) ｜ **单动作**：疣猪兽(`hoglin`) | 3 |
| 017 | 铁铠冥魂 · 莫德凯撒 (`Mordekaiser`) | `82000` | https://modelviewer.lol/model-viewer?id=82000 | **主**：凋零骷髅(`wither_skeleton`)、僵尸猪灵(`zombified_piglin`) ｜ **副**：尸壳(`husk`) | 3 |
| 018 | 虚空先知 · 玛尔扎哈 (`Malzahar`) | `90000` | https://modelviewer.lol/model-viewer?id=90000 | **副**：末影螨(`endermite`) ｜ **单动作**：唤魔者(`evoker`)、凋零(`wither`) | 3 |
| 019 | 暗黑元首 · 辛德拉 (`Syndra`) | `134000` | https://modelviewer.lol/model-viewer?id=134000 | **主**：烈焰人(`blaze`)、凋零(`wither`) ｜ **副**：末影人(`enderman`) | 3 |
| 020 | 铸星龙王 · 奥瑞利安·索尔 (`Aurelion Sol`) | `136000` | https://modelviewer.lol/model-viewer?id=136000 | **主**：烈焰人(`blaze`)、末影龙(`ender_dragon`) ｜ **单动作**：远古守卫者(`elder_guardian`) | 3 |
| 021 | 影流之镰 · 凯隐 (`Kayn`) | `141000` | https://modelviewer.lol/model-viewer?id=141000 | **主**：恼鬼(`vex`)、末影螨(`endermite`) ｜ **副**：幻翼(`phantom`) | 3 |
| 022 | 生化魔人 · 扎克 (`Zac`) | `154000` | https://modelviewer.lol/model-viewer?id=154000 | **主**：岩浆怪(`magma_cube`)、史莱姆(`slime`) ｜ **副**：巨人(`giant`) | 3 |
| 023 | 魂锁典狱长 · 锤石 (`Thresh`) | `412000` | https://modelviewer.lol/model-viewer?id=412000 | **主**：潜影贝(`shulker`)、僵尸马(`zombie_horse`) ｜ **副**：蜘蛛(`spider`) | 3 |
| 024 | 虚空遁地兽 · 雷克塞 (`Rek'Sai`) | `421000` | https://modelviewer.lol/model-viewer?id=421000 | **主**：末影螨(`endermite`)、坚守者(`warden`)、蠹虫(`silverfish`) | 3 |
| 025 | 炼金男爵 · 烈娜塔 (`Renata Glasc`) | `888000` | https://modelviewer.lol/model-viewer?id=888000 | **主**：蜜蜂(`bee`)、女巫(`witch`)、僵尸村民(`zombie_villager`) | 3 |
| 026 | 猩红收割者 · 弗拉基米尔 (`Vladimir`) | `8000` | https://modelviewer.lol/model-viewer?id=8000 | **主**：尸壳(`husk`) ｜ **单动作**：恶魂(`ghast`) | 2 |
| 027 | 远古恐惧 · 费德提克 (`Fiddlesticks`) | `9000` | https://modelviewer.lol/model-viewer?id=9000 | **主**：苦力怕(`creeper`)、嘎枝(`creaking`) | 2 |
| 028 | 亡灵战神 · 赛恩 (`Sion`) | `14000` | https://modelviewer.lol/model-viewer?id=14000 | **主**：变异巨尸(`mutant_zombie`) ｜ **单动作**：劫掠兽(`ravager`) | 2 |
| 029 | 战争女神 · 希维尔 (`Sivir`) | `15000` | https://modelviewer.lol/model-viewer?id=15000 | **副**：骷髅(`skeleton`) ｜ **单动作**：僵尸马(`zombie_horse`) | 2 |
| 030 | 寒冰射手 · 艾希 (`Ashe`) | `22000` | https://modelviewer.lol/model-viewer?id=22000 | **主**：骷髅(`skeleton`) ｜ **副**：蜘蛛骑士(`spider_jockey`) | 2 |
| 031 | 祖安狂人 · 蒙多医生 (`Dr. Mundo`) | `36000` | https://modelviewer.lol/model-viewer?id=36000 | **主**：僵尸(`zombie`) ｜ **单动作**：变异巨尸(`mutant_zombie`) | 2 |
| 032 | 瓦洛兰之盾 · 塔里克 (`Taric`) | `44000` | https://modelviewer.lol/model-viewer?id=44000 | **副**：铁傀儡(`iron_golem`)、僵尸村民(`zombie_villager`) | 2 |
| 033 | 皮城女警 · 凯特琳 (`Caitlyn`) | `51000` | https://modelviewer.lol/model-viewer?id=51000 | **副**：骷髅(`skeleton`) ｜ **单动作**：蜘蛛骑士(`spider_jockey`) | 2 |
| 034 | 蒸汽机器人 · 布里茨 (`Blitzcrank`) | `53000` | https://modelviewer.lol/model-viewer?id=53000 | **主**：铁傀儡(`iron_golem`) ｜ **单动作**：僵尸猪灵(`zombified_piglin`) | 2 |
| 035 | 永恒梦魇 · 魔腾 (`Nocturne`) | `56000` | https://modelviewer.lol/model-viewer?id=56000 | **主**：幻翼(`phantom`) ｜ **单动作**：嘎枝(`creaking`) | 2 |
| 036 | 扭曲树精 · 茂凯 (`Maokai`) | `57000` | https://modelviewer.lol/model-viewer?id=57000 | **主**：坚守者(`warden`)、嘎枝(`creaking`) | 2 |
| 037 | 德玛西亚皇子 · 嘉文四世 (`Jarvan IV`) | `59000` | https://modelviewer.lol/model-viewer?id=59000 | **主**：熊猫(`panda`) ｜ **副**：猪灵蛮兵(`piglin_brute`) | 2 |
| 038 | 复仇焰魂 · 布兰德 (`Brand`) | `63000` | https://modelviewer.lol/model-viewer?id=63000 | **副**：烈焰人(`blaze`)、岩浆怪(`magma_cube`) | 2 |
| 039 | 魔蛇之拥 · 卡西奥佩娅 (`Cassiopeia`) | `69000` | https://modelviewer.lol/model-viewer?id=69000 | **主**：洞穴蜘蛛(`cave_spider`)、嘎枝(`creaking`) | 2 |
| 040 | 牧魂人 · 约里克 (`Yorick`) | `83000` | https://modelviewer.lol/model-viewer?id=83000 | **主**：僵尸(`zombie`)、远古守卫者(`elder_guardian`) | 2 |
| 041 | 潮汐海灵 · 菲兹 (`Fizz`) | `105000` | https://modelviewer.lol/model-viewer?id=105000 | **主**：恼鬼(`vex`) ｜ **副**：溺尸(`drowned`) | 2 |
| 042 | 傲之追猎者 · 雷恩加尔 (`Rengar`) | `107000` | https://modelviewer.lol/model-viewer?id=107000 | **主**：杀人兔(`killer_rabbit`) ｜ **单动作**：僵尸疣猪兽(`zoglin`) | 2 |
| 043 | 机械先驱 · 维克托 (`Viktor`) | `112000` | https://modelviewer.lol/model-viewer?id=112000 | **主**：守卫者(`guardian`) ｜ **单动作**：烈焰人(`blaze`) | 2 |
| 044 | 北地之怒 · 瑟庄妮 (`Sejuani`) | `113000` | https://modelviewer.lol/model-viewer?id=113000 | **主**：疣猪兽(`hoglin`)、骆驼尸壳(`camel_husk`) | 2 |
| 045 | 无双剑姬 · 菲奥娜 (`Fiora`) | `114000` | https://modelviewer.lol/model-viewer?id=114000 | **主**：杀人兔(`killer_rabbit`)、凋零骷髅(`wither_skeleton`) | 2 |
| 046 | 战争之影 · 赫卡里姆 (`Hecarim`) | `120000` | https://modelviewer.lol/model-viewer?id=120000 | **主**：骷髅马骑兵(`skeleton_horse_rider`)、僵尸马(`zombie_horse`) | 2 |
| 047 | 虚空掠夺者 · 卡兹克 (`Kha'Zix`) | `121000` | https://modelviewer.lol/model-viewer?id=121000 | **副**：洞穴蜘蛛(`cave_spider`)、末影螨(`endermite`) | 2 |
| 048 | 诺克萨斯之手 · 德莱厄斯 (`Darius`) | `122000` | https://modelviewer.lol/model-viewer?id=122000 | **主**：卫道士(`vindicator`) ｜ **副**：凋零骷髅(`wither_skeleton`) | 2 |
| 049 | 德玛西亚之翼 · 奎因 (`Quinn`) | `133000` | https://modelviewer.lol/model-viewer?id=133000 | **单动作**：幻翼(`phantom`)、杀人兔(`killer_rabbit`) | 2 |
| 050 | 迷失之牙 · 纳尔 (`Gnar`) | `150000` | https://modelviewer.lol/model-viewer?id=150000 | **副**：杀人兔(`killer_rabbit`)、变异巨尸(`mutant_zombie`) | 2 |
| 051 | 影哨 · 阿克尚 (`Akshan`) | `166000` | https://modelviewer.lol/model-viewer?id=166000 | **主**：蜘蛛骑士(`spider_jockey`)、猪灵(`piglin`) | 2 |
| 052 | 河流之王 · 塔姆 (`Tahm Kench`) | `223000` | https://modelviewer.lol/model-viewer?id=223000 | **主**：骆驼尸壳(`camel_husk`) ｜ **单动作**：变异巨尸(`mutant_zombie`) | 2 |
| 053 | 影流之主 · 劫 (`Zed`) | `238000` | https://modelviewer.lol/model-viewer?id=238000 | **主**：末影人(`enderman`) ｜ **单动作**：末影螨(`endermite`) | 2 |
| 054 | 暴怒骑士 · 克烈 (`Kled`) | `240000` | https://modelviewer.lol/model-viewer?id=240000 | **主**：蜘蛛骑士(`spider_jockey`)、僵尸马(`zombie_horse`) | 2 |
| 055 | 唤潮鲛姬 · 娜美 (`Nami`) | `267000` | https://modelviewer.lol/model-viewer?id=267000 | **副**：潜影贝(`shulker`) ｜ **单动作**：女巫(`witch`) | 2 |
| 056 | 星界游神 · 巴德 (`Bard`) | `432000` | https://modelviewer.lol/model-viewer?id=432000 | **主**：蠹虫(`silverfish`)、蜜蜂(`bee`) | 2 |
| 057 | 血港鬼影 · 派克 (`Pyke`) | `555000` | https://modelviewer.lol/model-viewer?id=555000 | **主**：溺尸(`drowned`) ｜ **副**：杀人兔(`killer_rabbit`) | 2 |
| 058 | 含羞蓓蕾 · 莉莉娅 (`Lillia`) | `876000` | https://modelviewer.lol/model-viewer?id=876000 | **副**：骷髅马骑兵(`skeleton_horse_rider`)、僵尸马(`zombie_horse`) | 2 |
| 059 | 狂战士 · 奥拉夫 (`Olaf`) | `2000` | https://modelviewer.lol/model-viewer?id=2000 | **主**：猪灵蛮兵(`piglin_brute`) | 1 |
| 060 | 无畏战车 · 厄加特 (`Urgot`) | `6000` | https://modelviewer.lol/model-viewer?id=6000 | **副**：蜘蛛骑士(`spider_jockey`) | 1 |
| 061 | 诡术妖姬 · 乐芙兰 (`LeBlanc`) | `7000` | https://modelviewer.lol/model-viewer?id=7000 | **主**：蜘蛛(`spider`) | 1 |
| 062 | 迅捷斥候 · 提莫 (`Teemo`) | `17000` | https://modelviewer.lol/model-viewer?id=17000 | **主**：沼骸(`bogged`) | 1 |
| 063 | 赏金猎人 · 厄运小姐 (`Miss Fortune`) | `21000` | https://modelviewer.lol/model-viewer?id=21000 | **主**：焦骸(`parched`) | 1 |
| 064 | 炼金术士 · 辛吉德 (`Singed`) | `27000` | https://modelviewer.lol/model-viewer?id=27000 | **主**：疣猪兽(`hoglin`) | 1 |
| 065 | 痛苦之拥 · 伊芙琳 (`Evelynn`) | `28000` | https://modelviewer.lol/model-viewer?id=28000 | **主**：杀人兔(`killer_rabbit`) | 1 |
| 066 | 瘟疫之源 · 图奇 (`Twitch`) | `29000` | https://modelviewer.lol/model-viewer?id=29000 | **主**：沼骸(`bogged`) | 1 |
| 067 | 死亡颂唱者 · 卡尔萨斯 (`Karthus`) | `30000` | https://modelviewer.lol/model-viewer?id=30000 | **副**：恶魂(`ghast`) | 1 |
| 068 | 虚空恐惧 · 科加斯 (`Cho'Gath`) | `31000` | https://modelviewer.lol/model-viewer?id=31000 | **单动作**：末影龙(`ender_dragon`) | 1 |
| 069 | 殇之木乃伊 · 阿木木 (`Amumu`) | `32000` | https://modelviewer.lol/model-viewer?id=32000 | **副**：蜘蛛(`spider`) | 1 |
| 070 | 冰晶凤凰 · 艾尼维亚 (`Anivia`) | `34000` | https://modelviewer.lol/model-viewer?id=34000 | **副**：恶魂(`ghast`) | 1 |
| 071 | 虚空行者 · 卡萨丁 (`Kassadin`) | `38000` | https://modelviewer.lol/model-viewer?id=38000 | **单动作**：末影人(`enderman`) | 1 |
| 072 | 风暴之怒 · 迦娜 (`Janna`) | `40000` | https://modelviewer.lol/model-viewer?id=40000 | **主**：旋风人(`breeze`) | 1 |
| 073 | 英勇投弹手 · 库奇 (`Corki`) | `42000` | https://modelviewer.lol/model-viewer?id=42000 | **单动作**：幻翼(`phantom`) | 1 |
| 074 | 巨魔之王 · 特朗德尔 (`Trundle`) | `48000` | https://modelviewer.lol/model-viewer?id=48000 | **副**：疣猪兽(`hoglin`) | 1 |
| 075 | 熔岩巨兽 · 墨菲特 (`Malphite`) | `54000` | https://modelviewer.lol/model-viewer?id=54000 | **副**：巨人(`giant`) | 1 |
| 076 | 不祥之刃 · 卡特琳娜 (`Katarina`) | `55000` | https://modelviewer.lol/model-viewer?id=55000 | **主**：末影人(`enderman`) | 1 |
| 077 | 荒漠屠夫 · 雷克顿 (`Renekton`) | `58000` | https://modelviewer.lol/model-viewer?id=58000 | **主**：猪灵蛮兵(`piglin_brute`) | 1 |
| 078 | 暗夜猎手 · 薇恩 (`Vayne`) | `67000` | https://modelviewer.lol/model-viewer?id=67000 | **主**：猪灵(`piglin`) | 1 |
| 079 | 机械公敌 · 兰博 (`Rumble`) | `68000` | https://modelviewer.lol/model-viewer?id=68000 | **主**：烈焰人(`blaze`) | 1 |
| 080 | 上古领主 · 斯卡纳 (`Skarner`) | `72000` | https://modelviewer.lol/model-viewer?id=72000 | **主**：幻翼(`phantom`) | 1 |
| 081 | 沙漠死神 · 内瑟斯 (`Nasus`) | `75000` | https://modelviewer.lol/model-viewer?id=75000 | **主**：尸壳(`husk`) | 1 |
| 082 | 狂野女猎手 · 奈德丽 (`Nidalee`) | `76000` | https://modelviewer.lol/model-viewer?id=76000 | **副**：流浪者(`stray`) | 1 |
| 083 | 酒桶 · 古拉加斯 (`Gragas`) | `79000` | https://modelviewer.lol/model-viewer?id=79000 | **副**：熊猫(`panda`) | 1 |
| 084 | 不屈之枪 · 潘森 (`Pantheon`) | `80000` | https://modelviewer.lol/model-viewer?id=80000 | **主**：流浪者(`stray`) | 1 |
| 085 | 探险家 · 伊泽瑞尔 (`Ezreal`) | `81000` | https://modelviewer.lol/model-viewer?id=81000 | **副**：猪灵(`piglin`) | 1 |
| 086 | 德玛西亚之力 · 盖伦 (`Garen`) | `86000` | https://modelviewer.lol/model-viewer?id=86000 | **单动作**：僵尸猪灵(`zombified_piglin`) | 1 |
| 087 | 深渊巨口 · 克格莫 (`Kog'Maw`) | `96000` | https://modelviewer.lol/model-viewer?id=96000 | **主**：恶魂(`ghast`) | 1 |
| 088 | 远古巫灵 · 泽拉斯 (`Xerath`) | `101000` | https://modelviewer.lol/model-viewer?id=101000 | **主**：恶魂(`ghast`) | 1 |
| 089 | 龙血武姬 · 希瓦娜 (`Shyvana`) | `102000` | https://modelviewer.lol/model-viewer?id=102000 | **主**：末影龙(`ender_dragon`) | 1 |
| 090 | 九尾妖狐 · 阿狸 (`Ahri`) | `103000` | https://modelviewer.lol/model-viewer?id=103000 | **副**：旋风人(`breeze`) | 1 |
| 091 | 法外狂徒 · 格雷福斯 (`Graves`) | `104000` | https://modelviewer.lol/model-viewer?id=104000 | **主**：掠夺者(`pillager`) | 1 |
| 092 | 不灭狂雷 · 沃利贝尔 (`Volibear`) | `106000` | https://modelviewer.lol/model-viewer?id=106000 | **主**：闪电苦力怕(`charged_creeper`) | 1 |
| 093 | 惩戒之箭 · 韦鲁斯 (`Varus`) | `110000` | https://modelviewer.lol/model-viewer?id=110000 | **主**：流浪者(`stray`) | 1 |
| 094 | 深海泰坦 · 诺提勒斯 (`Nautilus`) | `111000` | https://modelviewer.lol/model-viewer?id=111000 | **主**：僵尸鹦鹉螺(`zombie_nautilus`) | 1 |
| 095 | 暮光星灵 · 佐伊 (`Zoe`) | `142000` | https://modelviewer.lol/model-viewer?id=142000 | **副**：幻翼(`phantom`) | 1 |
| 096 | 疾风剑豪 · 亚索 (`Yasuo`) | `157000` | https://modelviewer.lol/model-viewer?id=157000 | **主**：旋风人(`breeze`) | 1 |
| 097 | 岩雀 · 塔莉垭 (`Taliyah`) | `163000` | https://modelviewer.lol/model-viewer?id=163000 | **副**：蠹虫(`silverfish`) | 1 |
| 098 | 青钢影 · 卡蜜尔 (`Camille`) | `164000` | https://modelviewer.lol/model-viewer?id=164000 | **主**：洞穴蜘蛛(`cave_spider`) | 1 |
| 099 | 虚空女皇 · 卑尔维斯 (`Bel'Veth`) | `200000` | https://modelviewer.lol/model-viewer?id=200000 | **主**：幻翼(`phantom`) | 1 |
| 100 | 弗雷尔卓德之心 · 布隆 (`Braum`) | `201000` | https://modelviewer.lol/model-viewer?id=201000 | **主**：巨人(`giant`) | 1 |
| 101 | 戏命师 · 烬 (`Jhin`) | `202000` | https://modelviewer.lol/model-viewer?id=202000 | **主**：掠夺者(`pillager`) | 1 |
| 102 | 狂厄蔷薇 · 贝蕾亚 (`Briar`) | `233000` | https://modelviewer.lol/model-viewer?id=233000 | **主**：僵尸疣猪兽(`zoglin`) | 1 |
| 103 | 破败之王 · 佛耶戈 (`Viego`) | `234000` | https://modelviewer.lol/model-viewer?id=234000 | **主**：凋零骷髅(`wither_skeleton`) | 1 |
| 104 | 圣枪游侠 · 卢锡安 (`Lucian`) | `236000` | https://modelviewer.lol/model-viewer?id=236000 | **副**：焦骸(`parched`) | 1 |
| 105 | 时间刺客 · 艾克 (`Ekko`) | `245000` | https://modelviewer.lol/model-viewer?id=245000 | **副**：恼鬼(`vex`) | 1 |
| 106 | 沙漠皇帝 · 阿兹尔 (`Azir`) | `268000` | https://modelviewer.lol/model-viewer?id=268000 | **主**：唤魔者(`evoker`) | 1 |
| 107 | 魔法猫咪 · 悠米 (`Yuumi`) | `350000` | https://modelviewer.lol/model-viewer?id=350000 | **副**：蜜蜂(`bee`) | 1 |
| 108 | 沙漠玫瑰 · 莎弥拉 (`Samira`) | `360000` | https://modelviewer.lol/model-viewer?id=360000 | **单动作**：旋风人(`breeze`) | 1 |
| 109 | 复仇之矛 · 卡莉丝塔 (`Kalista`) | `429000` | https://modelviewer.lol/model-viewer?id=429000 | **主**：幻术师(`illusioner`) | 1 |
| 110 | 幻翎 · 洛 (`Rakan`) | `497000` | https://modelviewer.lol/model-viewer?id=497000 | **单动作**：蜜蜂(`bee`) | 1 |
| 111 | 逆羽 · 霞 (`Xayah`) | `498000` | https://modelviewer.lol/model-viewer?id=498000 | **副**：幻术师(`illusioner`) | 1 |
| 112 | 镕铁少女 · 芮尔 (`Rell`) | `526000` | https://modelviewer.lol/model-viewer?id=526000 | **主**：骆驼尸壳(`camel_husk`) | 1 |
| 113 | 炽炎雏龙 · 斯莫德 (`Smolder`) | `901000` | https://modelviewer.lol/model-viewer?id=901000 | **副**：末影龙(`ender_dragon`) | 1 |
| 114 | 明烛 · 米利欧 (`Milio`) | `902000` | https://modelviewer.lol/model-viewer?id=902000 | **副**：蜜蜂(`bee`) | 1 |
| 115 | 异画师 · 彗 (`Hwei`) | `910000` | https://modelviewer.lol/model-viewer?id=910000 | **主**：女巫(`witch`) | 1 |

---

## 4. 全 52 名重构英雄逐动作级 LoL 动画参考拆解（含每英雄直达链接）

### 生态一：射手家族（8 名 —— 8 种截然不同的射击介质与走位法则）

<a id="hero-01-spider_jockey"></a>
#### 01. 蜘蛛骑士（`spider_jockey`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `射手·骑射`（下路 / 打野） ｜ 骨架 `ARTHROPOD_MOUNTED` ｜ 武器 **蛛网骨弓**（`ranged`，射程 `7.4` 格）
- **主参考 LoL 英雄**：[暴怒骑士 · 克烈 (Kled)](https://modelviewer.lol/model-viewer?id=240000) [双血条坠骑与重新上马骨架节奏]；[影哨 · 阿克尚 (Akshan)](https://modelviewer.lol/model-viewer?id=166000) [Q蛛丝钩索圆周摆荡射击]；[蜘蛛女皇 · 伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) [下盘蜘蛛八足奔跑与攀墙]
- **副参考 / 专项补充**：[无畏战车 · 厄加特 (Urgot)](https://modelviewer.lol/model-viewer?id=6000) [移动中上下半身完全解耦的360度锁定扫射]；[寒冰射手 · 艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) [上半身骷髅拉弓动作]
- **`modelviewer.lol` 原皮直达裸链**：克烈(Kled): https://modelviewer.lol/model-viewer?id=240000 ｜ 阿克尚(Akshan): https://modelviewer.lol/model-viewer?id=166000 ｜ 伊莉丝(Elise): https://modelviewer.lol/model-viewer?id=60000 ｜ 厄加特(Urgot): https://modelviewer.lol/model-viewer?id=6000 ｜ 艾希(Ashe): https://modelviewer.lol/model-viewer?id=22000 ｜ 凯特琳(Caitlyn): https://modelviewer.lol/model-viewer?id=51000
- **MC 骨架与重构动作要点**：将蜘蛛八足底盘与骷髅躯干拆分为上下两层独立骨骼根节点：蜘蛛底盘沿移动矢量朝向并执行四足反相步态，骷髅腰部以上根节点实时转向攻击目标；坠马瞬间隐藏蜘蛛并播放骷髅滚落起身帧。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【双生骑乘】 | 循环 / `被动常驻` | [克烈 (Kled)](https://modelviewer.lol/model-viewer?id=240000) + [厄加特 (Urgot)](https://modelviewer.lol/model-viewer?id=6000) | `Kled Passive_Dismount / Remount + Urgot Spell2_Loop` | 骑乘走射时下盘蜘蛛持续播放 Run，上身骷髅循环紧凑拉弓；破盾坠马时播放 Kled 翻滚摔落与吹哨跃回蛛背动画。 |
| `@basic` | 普攻 · 蛛网骨弓 | `105/50/60/195 ms` | [克烈 (Kled)](https://modelviewer.lol/model-viewer?id=240000) | `Attack1 / Attack2 / Crit` | 前摇 `105ms` 蓄势引臂至极值点，`t=105ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `60ms` 解锁移动取消。 |
| **`Q`** `shaft` | 蛛丝摆荡 | `120 / 650 / 70 / 210 ms` | [阿克尚 (Akshan)](https://modelviewer.lol/model-viewer?id=166000) | `Spell3_Start / Spell3_SwingLoop / Spell3_End` | 蜘蛛前肢吐丝拽紧，整体机身向圆心倾斜 35 度顺时针或逆时针划弧，骷髅单手抓缰绳、另一手高频松弦连射。 |
| **`W`** `shove` | 峭壁盘踞 | `180 / 300 / 80 / 220 ms` | [伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) + [凯特琳 (Caitlyn)](https://modelviewer.lol/model-viewer?id=51000) | `Elise Spider_Spell3 + Caitlyn Spell4_Aim` | 蜘蛛八足垂直吸附墙面扣死石缝，骷髅在倾斜蛛背上稳架满弓俯视瞄准。 |
| **`E`** `draw` | 扑网束缚 | `140 / 240 / 85 / 240 ms` | [伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) + [克烈 (Kled)](https://modelviewer.lol/model-viewer?id=240000) | `Elise Spider_Spell1 + Kled Dismount_Spell1` | 骑乘态蜘蛛前扑按压后借力弹退；坠马态对标克烈步战口袋手枪后退步，骷髅甩网后急退。 |
| **`R`** `palisade` | 天罗猎场 | `250 / 160 / 120 / 320 ms` | [伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) + [艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) | `Elise Human_Spell3 + Ashe Spell4` | 蜘蛛昂首张口与骑手满弓同步前指，喷射扇状巨网铺满地面。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [克烈 (Kled)](https://modelviewer.lol/model-viewer?id=240000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-02-skeleton"></a>
#### 02. 骷髅（`skeleton`）— 一对一（用户指定）｜`B级·保留精修`

- **基础元数据**：定位 `射手·游侠`（下路 / 中路） ｜ 骨架 `HUMANOID` ｜ 武器 **白骨长弓**（`ranged`，射程 `8.25` 格）
- **主参考 LoL 英雄**：[寒冰射手 · 艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) [用户指定锚点：标准弓手待机、走射、拉弦与箭雨大招]
- **副参考 / 专项补充**：[战争女神 · 希维尔 (Sivir)](https://modelviewer.lol/model-viewer?id=15000) [Q回旋骨镖甩腕与接镖微顿]；[皮城女警 · 凯特琳 (Caitlyn)](https://modelviewer.lol/model-viewer?id=51000) [E向后轻跃滑步]
- **`modelviewer.lol` 原皮直达裸链**：艾希(Ashe): https://modelviewer.lol/model-viewer?id=22000 ｜ 希维尔(Sivir): https://modelviewer.lol/model-viewer?id=15000 ｜ 凯特琳(Caitlyn): https://modelviewer.lol/model-viewer?id=51000
- **MC 骨架与重构动作要点**：保持已验收专版白骨弓手高标准骨骼：侧身 25 度拉开镂空肋骨剪影，强化接住回程骨镖时的左手接刃转身细节。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【百步游弦】 | 循环 / `被动触发` | [艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) | `Run_Haste` | 触发游射时压低骨盆重心，持弓左臂稳指前方快速滑步。 |
| `@basic` | 普攻 · 白骨长弓 | `100/50/65/210 ms` | [艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) | `Attack1 / Attack2 / Crit` | 前摇 `100ms` 蓄势引臂至极值点，`t=100ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `65ms` 解锁移动取消。 |
| **`Q`** `shaft` | 回旋骨镖 | `150 / 100 / 80 / 260 ms` | [艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) + [希维尔 (Sivir)](https://modelviewer.lol/model-viewer?id=15000) | `Ashe Spell2 + Sivir Spell1` | 侧身抡臂水平甩出骨镖，接镖帧补一次清脆的回腕收镖顿帧。 |
| **`W`** `shove` | 反弦格挡 | `0 / 60 / 70 / 240 ms` | [艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) | `Spell3 防御架弓变体` | 0ms瞬抬长弓横挡胸前屈膝卸力，格挡瞬间弹弓迅疾回射一箭。 |
| **`E`** `draw` | 滑步速射 | `60 / 200 / 90 / 290 ms` | [凯特琳 (Caitlyn)](https://modelviewer.lol/model-viewer?id=51000) + [艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) | `Caitlyn Spell3 + Ashe Spell1` | 轻盈向后跃滑落地，衔接高频短拉弦连珠速射姿态。 |
| **`R`** `palisade` | 白骨箭雨 | `400 / 150 / 145 / 450 ms` | [艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) | `Spell4` | 大跨步扎稳后仰满弓蓄力 400ms，放弦瞬间上身前送展现强后座。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [艾希 (Ashe)](https://modelviewer.lol/model-viewer?id=22000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-03-pillager"></a>
#### 03. 掠夺者（`pillager`）— 一对多（用户指定）｜`B级·保留精修`

- **基础元数据**：定位 `射手·重弩`（下路 / 中路） ｜ 骨架 `HUMANOID` ｜ 武器 **灾厄重弩**（`ranged`，射程 `6.5` 格）
- **主参考 LoL 英雄**：[法外狂徒 · 格雷福斯 (Graves)](https://modelviewer.lol/model-viewer?id=104000) [用户指定：普攻霰弹、换弹、Q火药矢、W烟幕弹、E滑步补弹]；[戏命师 · 烬 (Jhin)](https://modelviewer.lol/model-viewer?id=202000) [用户指定：第四发必暴定格与R四炮架枪谢幕]
- **`modelviewer.lol` 原皮直达裸链**：格雷福斯(Graves): https://modelviewer.lol/model-viewer?id=104000 ｜ 烬(Jhin): https://modelviewer.lol/model-viewer?id=202000
- **MC 骨架与重构动作要点**：保持已验收专版品质：端弩厚重回撞后座，换弹卡扣顿挫清晰，R 切换为单膝架长管重炮姿态。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【四膛重弩】 | 循环 / `装填 1900 ms` | [格雷福斯 (Graves)](https://modelviewer.lol/model-viewer?id=104000) + [烬 (Jhin)](https://modelviewer.lol/model-viewer?id=202000) | `Graves Attack1/Reload + Jhin Crit` | 前三发重后座退壳，末发切入烬第四枪旋身定格上扬。 |
| `@basic` | 普攻 · 灾厄重弩 | `120/55/75/230 ms` | [格雷福斯 (Graves)](https://modelviewer.lol/model-viewer?id=104000) | `Attack1 / Attack2 / Crit` | 前摇 `120ms` 蓄势引臂至极值点，`t=120ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `75ms` 解锁移动取消。 |
| **`Q`** `powder_bolt` | 火药重矢 | `190 / 100 / 105 / 320 ms` | [格雷福斯 (Graves)](https://modelviewer.lol/model-viewer?id=104000) | `Spell1` | 沉肩顶紧重弩平射，强后座令躯干半步微退。 |
| **`W`** `smokescreen` | 黑硝烟幕 | `350 / 110 / 110 / 340 ms` | [格雷福斯 (Graves)](https://modelviewer.lol/model-viewer?id=104000) | `Spell2` | 左手摸出黑硝罐高抛掷出，右手单托重弩回正。 |
| **`E`** `quick_slide` | 快速上膛 | `40 / 300 / 90 / 290 ms` | [格雷福斯 (Graves)](https://modelviewer.lol/model-viewer?id=104000) | `Spell3` | 压低重心贴地滑行，起身瞬间单手拉弦卡扣补弹。 |
| **`R`** `curtain_salvo` | 谢幕礼炮 | `350 / 150 / 145 / 450 ms` | [烬 (Jhin)](https://modelviewer.lol/model-viewer?id=202000) | `Spell4_Start / Idle / Fire1~4 / End` | 完整复刻烬架枪、扇区微移瞄准、三连点射与第四发高扬终幕定格。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [格雷福斯 (Graves)](https://modelviewer.lol/model-viewer?id=104000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-04-stray"></a>
#### 04. 流浪者（`stray`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `射手·狙击`（下路 / 中路） ｜ 骨架 `JAVELIN_THROWER` ｜ 武器 **永冬冰矛**（`ranged`，射程 `7.5` 格）
- **主参考 LoL 英雄**：[惩戒之箭 · 韦鲁斯 (Varus)](https://modelviewer.lol/model-viewer?id=110000) [整体冷冽气质与 W/E/R 技能节奏]；[不屈之枪 · 潘森 (Pantheon)](https://modelviewer.lol/model-viewer?id=80000) [Q按住移动蓄力投掷长枪姿态]
- **副参考 / 专项补充**：[狂野女猎手 · 奈德丽 (Nidalee)](https://modelviewer.lol/model-viewer?id=76000) [人形态单手投矛普攻生物力学]
- **`modelviewer.lol` 原皮直达裸链**：韦鲁斯(Varus): https://modelviewer.lol/model-viewer?id=110000 ｜ 潘森(Pantheon): https://modelviewer.lol/model-viewer?id=80000 ｜ 奈德丽(Nidalee): https://modelviewer.lol/model-viewer?id=76000
- **MC 骨架与重构动作要点**：彻底弃弓用矛：右臂大幅后拉过耳、左臂前指校准，掷出瞬间扭腰跨步甩臂，掌心再凝新冰矛。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【枯萎霜棘】 | 循环 / `被动触发` | [韦鲁斯 (Varus)](https://modelviewer.lol/model-viewer?id=110000) | `Idle1 / Attack_Fast` | 触发攻速加成时手腕凝矛频率加快，肩披寒霜亮起。 |
| `@basic` | 普攻 · 永冬冰矛 | `145/70/95/220 ms` | [韦鲁斯 (Varus)](https://modelviewer.lol/model-viewer?id=110000) | `Attack1 / Attack2 / Crit` | 前摇 `145ms` 蓄势引臂至极值点，`t=145ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `95ms` 解锁移动取消。 |
| **`Q`** `pierce_lance` | 穿刺冰枪 | `220 / 120 / 110 / 280 ms（蓄力至多 1150 ms）` | [潘森 (Pantheon)](https://modelviewer.lol/model-viewer?id=80000) + [韦鲁斯 (Varus)](https://modelviewer.lol/model-viewer?id=110000) | `Pantheon Spell1_Hold / Release` | 后仰拉枪蓄力缓行，松手猛跨步贯出巨型冰矛。 |
| **`W`** `frost_overcharge` | 寒髓过载 | `110 / 60 / 50 / 180 ms` | [韦鲁斯 (Varus)](https://modelviewer.lol/model-viewer?id=110000) | `Spell2` | 左手抹过矛身注入深蓝寒芒，不打断移动。 |
| **`E`** `icicle_hail` | 冰雹箭雨 | `240 / 110 / 100 / 260 ms` | [韦鲁斯 (Varus)](https://modelviewer.lol/model-viewer?id=110000) | `Spell3` | 向斜上方 45 度扬臂甩出一束冰棱，冰雹垂直砸落。 |
| **`R`** `permafrost_chain` | 永冬锁链 | `280 / 140 / 130 / 340 ms` | [韦鲁斯 (Varus)](https://modelviewer.lol/model-viewer?id=110000) | `Spell4` | 大跨步全力掷出核心冰矛，左臂张开维持锁链蔓延张力。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [韦鲁斯 (Varus)](https://modelviewer.lol/model-viewer?id=110000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-05-bogged"></a>
#### 05. 沼骸（`bogged`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `射手·收割`（下路 / 打野） ｜ 骨架 `BLOWGUN_SNIPER` ｜ 武器 **腐沼吹管**（`ranged`，射程 `7.2` 格）
- **主参考 LoL 英雄**：[瘟疫之源 · 图奇 (Twitch)](https://modelviewer.lol/model-viewer?id=29000) [潜伏佝偻体态与 Q/W/E/R 技能节奏]；[迅捷斥候 · 提莫 (Teemo)](https://modelviewer.lol/model-viewer?id=17000) [双手持吹管贴口吹射动作]
- **`modelviewer.lol` 原皮直达裸链**：图奇(Twitch): https://modelviewer.lol/model-viewer?id=29000 ｜ 提莫(Teemo): https://modelviewer.lol/model-viewer?id=17000
- **MC 骨架与重构动作要点**：常驻微驼背缩脖鬼祟姿态，吹管紧贴颌部中线，吹射时毒囊微鼓回弹。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【死亡毒孢】 | 循环 / `被动触发` | [图奇 (Twitch)](https://modelviewer.lol/model-viewer?id=29000) | `Idle1` | 待机神经质左右窥探，肩头毒菇随呼吸微颤。 |
| `@basic` | 普攻 · 腐沼吹管 | `125/65/85/200 ms` | [图奇 (Twitch)](https://modelviewer.lol/model-viewer?id=29000) | `Attack1 / Attack2 / Crit` | 前摇 `125ms` 蓄势引臂至极值点，`t=125ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `85ms` 解锁移动取消。 |
| **`Q`** `bog_ambush` | 潜伏 | `140 / 80 / 60 / 200 ms` | [图奇 (Twitch)](https://modelviewer.lol/model-viewer?id=29000) | `Spell1` | 缩肩压低躯干隐入泥雾，破隐瞬间猛然挺身吹射。 |
| **`W`** `mire_flask` | 剧毒之瓶 | `200 / 100 / 90 / 240 ms` | [图奇 (Twitch)](https://modelviewer.lol/model-viewer?id=29000) | `Spell2` | 单手握管，右臂大幅抡圆高抛菌瓶。 |
| **`E`** `toxic_expunge` | 毒性爆发 | `180 / 100 / 90 / 250 ms` | [图奇 (Twitch)](https://modelviewer.lol/model-viewer?id=29000) | `Spell3` | 高举骨爪张指，猛然五指收拢打响骨节引爆毒孢。 |
| **`R`** `piercing_barrage` | 火力全开 | `180 / 100 / 70 / 220 ms` | [图奇 (Twitch)](https://modelviewer.lol/model-viewer?id=29000) + [提莫 (Teemo)](https://modelviewer.lol/model-viewer?id=17000) | `Twitch Spell4 + Teemo Attack_Fast` | 深吸气鼓胀胸腹毒囊，躯干高频前送连续吹出高压针束。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [图奇 (Twitch)](https://modelviewer.lol/model-viewer?id=29000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-06-parched"></a>
#### 06. 焦骸（`parched`）— 一对一｜`B级·保留精修`

- **基础元数据**：定位 `射手·爆发`（下路） ｜ 骨架 `DUAL_PISTOL_GUNSLINGER` ｜ 武器 **赤阳双铳**（`ranged`，射程 `7.4` 格）
- **主参考 LoL 英雄**：[赏金猎人 · 厄运小姐 (Miss Fortune)](https://modelviewer.lol/model-viewer?id=21000) [双枪女猎手洒脱站姿、一箭双雕跳弹与弹幕时间]
- **副参考 / 专项补充**：[圣枪游侠 · 卢锡安 (Lucian)](https://modelviewer.lol/model-viewer?id=236000) [走射时左右双铳交替扭胯后座]
- **`modelviewer.lol` 原皮直达裸链**：厄运小姐(Miss Fortune): https://modelviewer.lol/model-viewer?id=21000 ｜ 卢锡安(Lucian): https://modelviewer.lol/model-viewer?id=236000
- **MC 骨架与重构动作要点**：双臂独立交替抬铳开火，R 大招双脚大步扎根、双臂左右高频微摆交叉扫射。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【厄运印记】 | 循环 / `被动触发` | [厄运小姐 (Miss Fortune)](https://modelviewer.lol/model-viewer?id=21000) | `Crit` | 切换新目标首枪伴随更大幅度的甩腕火星与旋枪收势。 |
| `@basic` | 普攻 · 赤阳双铳 | `135/65/90/210 ms` | [厄运小姐 (Miss Fortune)](https://modelviewer.lol/model-viewer?id=21000) | `Attack1 / Attack2 / Crit` | 前摇 `135ms` 蓄势引臂至极值点，`t=135ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `90ms` 解锁移动取消。 |
| **`Q`** `ricochet_slug` | 一铳双雕 | `160 / 90 / 85 / 220 ms` | [厄运小姐 (Miss Fortune)](https://modelviewer.lol/model-viewer?id=21000) | `Spell1` | 右臂平推瞄射重弹，枪口剧烈上扬。 |
| **`W`** `mirage_strut` | 阔步 | `100 / 60 / 50 / 170 ms` | [厄运小姐 (Miss Fortune)](https://modelviewer.lol/model-viewer?id=21000) | `Spell2` | 双腕翻转双铳甩出热浪，步幅瞬间迈大。 |
| **`E`** `vitrified_rain` | 炽砂弹雨 | `200 / 100 / 90 / 250 ms` | [厄运小姐 (Miss Fortune)](https://modelviewer.lol/model-viewer?id=21000) | `Spell3` | 朝天空高举单铳鸣枪，砂雨落下。 |
| **`R`** `solar_barrage` | 焦土弹幕 | `260 / 2800 / 140 / 320 ms` | [厄运小姐 (Miss Fortune)](https://modelviewer.lol/model-viewer?id=21000) | `Spell4_Loop` | 双腿微曲扎稳，双臂平举双铳左右狂放倾泻火舌，身体后仰狂笑。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [厄运小姐 (Miss Fortune)](https://modelviewer.lol/model-viewer?id=21000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-07-illusioner"></a>
#### 07. 幻术师（`illusioner`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `射手·灵动`（下路 / 中路） ｜ 骨架 `PRISM_DANCER` ｜ 武器 **虚镜飞刃**（`ranged`，射程 `7.0` 格）
- **主参考 LoL 英雄**：[复仇之矛 · 卡莉丝塔 (Kalista)](https://modelviewer.lol/model-viewer?id=429000) [核心武术姿态滑步、Q穿刺转移、W哨兵与R命运召唤]；[卡牌大师 · 崔斯特 (Twisted Fate)](https://modelviewer.lol/model-viewer?id=4000) [魔术师甩腕掷飞刃仪态]
- **副参考 / 专项补充**：[逆羽 · 霞 (Xayah)](https://modelviewer.lol/model-viewer?id=498000) [E猛甩斗篷扯刃顿挫感]
- **`modelviewer.lol` 原皮直达裸链**：卡莉丝塔(Kalista): https://modelviewer.lol/model-viewer?id=429000 ｜ 崔斯特(Twisted Fate): https://modelviewer.lol/model-viewer?id=4000 ｜ 霞(Xayah): https://modelviewer.lol/model-viewer?id=498000
- **MC 骨架与重构动作要点**：每次普攻收尾严丝合缝衔接四向（前/后/左/右）轻盈腾跃滑步帧，保持长袍飘逸感。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【幻步同契】 | 循环 / `被动常驻` | [卡莉丝塔 (Kalista)](https://modelviewer.lol/model-viewer?id=429000) | `Attack1 + Dash_Forward/Back/Left/Right` | 投刃脱手瞬间单足点地侧跃滑步。 |
| `@basic` | 普攻 · 虚镜飞刃 | `120/60/80/195 ms` | [卡莉丝塔 (Kalista)](https://modelviewer.lol/model-viewer?id=429000) | `Attack1 / Attack2 / Crit` | 前摇 `120ms` 蓄势引臂至极值点，`t=120ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `80ms` 解锁移动取消。 |
| **`Q`** `pierce_prism` | 穿刺飞刃 | `180 / 90 / 90 / 220 ms` | [卡莉丝塔 (Kalista)](https://modelviewer.lol/model-viewer?id=429000) | `Spell1` | 拧腰全力甩出狭长棱刃，衔接滑步。 |
| **`W`** `mirror_sentinel` | 镜影哨兵 | `160 / 90 / 75 / 200 ms` | [卡莉丝塔 (Kalista)](https://modelviewer.lol/model-viewer?id=429000) | `Spell2` | 指尖轻弹放出一道半透明分身哨兵。 |
| **`E`** `phantom_rend` | 撕裂 | `160 / 100 / 85 / 240 ms` | [卡莉丝塔 (Kalista)](https://modelviewer.lol/model-viewer?id=429000) + [霞 (Xayah)](https://modelviewer.lol/model-viewer?id=498000) | `Kalista Spell3 + Xayah Spell3` | 双臂张开猛甩披风向内一扯，带出清脆碎镜顿帧。 |
| **`R`** `magic_box_call` | 命运黑箱 | `280 / 150 / 120 / 320 ms` | [卡莉丝塔 (Kalista)](https://modelviewer.lol/model-viewer?id=429000) + [崔斯特 (Twisted Fate)](https://modelviewer.lol/model-viewer?id=4000) | `Kalista Spell4 + TwistedFate Spell4` | 脱帽行魔术礼展开棱镜黑箱吸入队友，挥臂掷出幻光巨盒。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [卡莉丝塔 (Kalista)](https://modelviewer.lol/model-viewer?id=429000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-08-piglin"></a>
#### 08. 猪灵（`piglin`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `射手·赏金`（下路 / 中路） ｜ 骨架 `HUMANOID` ｜ 武器 **黑石猎弩**（`ranged`，射程 `7.6` 格）
- **主参考 LoL 英雄**：[暗夜猎手 · 薇恩 (Vayne)](https://modelviewer.lol/model-viewer?id=67000) [单手/双手灵活猎弩走射骨架]；[影哨 · 阿克尚 (Akshan)](https://modelviewer.lol/model-viewer?id=166000) [R锁定目标移动连射清算]
- **副参考 / 专项补充**：[卡牌大师 · 崔斯特 (Twisted Fate)](https://modelviewer.lol/model-viewer?id=4000) [W掏金锭易物与E弹指抛金币手势]；[探险家 · 伊泽瑞尔 (Ezreal)](https://modelviewer.lol/model-viewer?id=81000) [易物珍珠瞬移姿态]
- **`modelviewer.lol` 原皮直达裸链**：薇恩(Vayne): https://modelviewer.lol/model-viewer?id=67000 ｜ 阿克尚(Akshan): https://modelviewer.lol/model-viewer?id=166000 ｜ 崔斯特(Twisted Fate): https://modelviewer.lol/model-viewer?id=4000 ｜ 伊泽瑞尔(Ezreal): https://modelviewer.lol/model-viewer?id=81000
- **MC 骨架与重构动作要点**：突出猪灵贪婪机敏的小动作：待机端详金锭、E 大拇指弹飞旋转金币、W 左手亮出金光三选一秘宝。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【黑石金囊】 | 循环 / `被动常驻` | [崔斯特 (Twisted Fate)](https://modelviewer.lol/model-viewer?id=4000) | `Idle2` | 待机时抛接金块、耳朵微扇倾听金币声。 |
| `@basic` | 普攻 · 黑石猎弩 | `125/60/80/215 ms` | [薇恩 (Vayne)](https://modelviewer.lol/model-viewer?id=67000) | `Attack1 / Attack2 / Crit` | 前摇 `125ms` 蓄势引臂至极值点，`t=125ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `80ms` 解锁移动取消。 |
| **`Q`** `bolt` | 碎甲黑矢 | `155 / 85 / 85 / 220 ms` | [薇恩 (Vayne)](https://modelviewer.lol/model-viewer?id=67000) | `Spell3 起手平射` | 干脆抬弩精准点射。 |
| **`W`** `barter` | 黄金易物 | `80 / 50 / 50 / 160 ms` | [崔斯特 (Twisted Fate)](https://modelviewer.lol/model-viewer?id=4000) + [伊泽瑞尔 (Ezreal)](https://modelviewer.lol/model-viewer?id=81000) | `TwistedFate Spell2 + Ezreal Spell3` | 左手高抛金锭切出金光秘宝，选定后利落出手。 |
| **`E`** `warrant` | 抛币悬赏 | `140 / 80 / 75 / 210 ms` | [崔斯特 (Twisted Fate)](https://modelviewer.lol/model-viewer?id=4000) | `Attack2 弹指抛币` | 左手拇指潇洒向斜上方弹飞旋转大金币。 |
| **`R`** `payout` | 大清算 | `250 / 750 / 110 / 280 ms` | [阿克尚 (Akshan)](https://modelviewer.lol/model-viewer?id=166000) | `Spell4_Channel / FireLoop` | 边微移边单膝/半蹲连续扣动黑石重弩扳机，金壳飞溅。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [薇恩 (Vayne)](https://modelviewer.lol/model-viewer?id=67000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

### 生态二：法师与统御者家族（8 名 —— 零环形震退撞车，空间/几何/弹道/军团各掌一脉）

<a id="hero-09-ghast"></a>
#### 09. 恶魂（`ghast`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `法师·炮台`（中路 / 下路） ｜ 骨架 `HOVER` ｜ 武器 **哭魂泪晶**（`ranged`，射程 `7.8` 格）
- **主参考 LoL 英雄**：[远古巫灵 · 泽拉斯 (Xerath)](https://modelviewer.lol/model-viewer?id=101000) [R泣天仪式悬空定桩、拉远视角与多发高空迫击炮节奏]；[深渊巨口 · 克格莫 (Kog'Maw)](https://modelviewer.lol/model-viewer?id=96000) [Q鼓腮深吸吐出重型火球]；[虚空之眼 · 维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) [九条触须波浪悬浮姿态]
- **副参考 / 专项补充**：[死亡颂唱者 · 卡尔萨斯 (Karthus)](https://modelviewer.lol/model-viewer?id=30000) [W降下悬空丧钟]；[冰晶凤凰 · 艾尼维亚 (Anivia)](https://modelviewer.lol/model-viewer?id=34000) [E向后喷雾反冲越墙飘移]
- **`modelviewer.lol` 原皮直达裸链**：泽拉斯(Xerath): https://modelviewer.lol/model-viewer?id=101000 ｜ 克格莫(Kog'Maw): https://modelviewer.lol/model-viewer?id=96000 ｜ 维克兹(Vel'Koz): https://modelviewer.lol/model-viewer?id=161000 ｜ 卡尔萨斯(Karthus): https://modelviewer.lol/model-viewer?id=30000 ｜ 艾尼维亚(Anivia): https://modelviewer.lol/model-viewer?id=34000 ｜ 弗拉基米尔(Vladimir): https://modelviewer.lol/model-viewer?id=8000
- **MC 骨架与重构动作要点**：恶魂方体下部 9 根触须需做相位错开的波浪摆动；进入 R【泣天仪式】时机身拔高 1.4 格、血瞳与巨口完全张开，每次点射伴随躯干后仰收缩与九须向四周炸开。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【余烬回响】 | 循环 / `被动触发` | [维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) | `Idle1` | 待机闭目轻泣，被动就绪时腮部透出幽蓝微光。 |
| `@basic` | 普攻 · 哭魂泪晶 | `165/75/95/240 ms` | [泽拉斯 (Xerath)](https://modelviewer.lol/model-viewer?id=101000) | `Attack1 / Attack2 / Crit` | 前摇 `165ms` 蓄势引臂至极值点，`t=165ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `95ms` 解锁移动取消。 |
| **`Q`** `tear` | 悲鸣火球 | `220 / 100 / 100 / 260 ms` | [克格莫 (Kog'Maw)](https://modelviewer.lol/model-viewer?id=96000) | `Spell1 / Spell4` | 方体向内吸气压缩鼓腮，猛张红口喷出巨弹，九须向后齐甩抵消后座。 |
| **`W`** `feint` | 哭魂丧钟 | `200 / 100 / 95 / 250 ms` | [卡尔萨斯 (Karthus)](https://modelviewer.lol/model-viewer?id=30000) | `Spell1 / Spell2` | 机身微俯低鸣，九须合拢向下垂指召唤冥钟。 |
| **`E`** `updraft` | 幽雾退散 | `120 / 280 / 85 / 240 ms` | [艾尼维亚 (Anivia)](https://modelviewer.lol/model-viewer?id=34000) + [弗拉基米尔 (Vladimir)](https://modelviewer.lol/model-viewer?id=8000) | `Anivia Spell3 + Vladimir Spell2` | 前喷苍白雾流，方体顺势向后上方轻盈仰飘越墙。 |
| **`R`** `salvo` | 泣天仪式 | `400 ms 架炮（单发间隔 650 ms）` | [泽拉斯 (Xerath)](https://modelviewer.lol/model-viewer?id=101000) | `Spell4_Start / Spell4_Idle / Spell4_Cast / Spell4_End` | 对标泽拉斯 R：机身升空定桩张开血眼巨口，每点射一发机身剧烈仰冲震颤，魂火向天幕高抛坠落。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [泽拉斯 (Xerath)](https://modelviewer.lol/model-viewer?id=101000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-10-guardian"></a>
#### 10. 守卫者（`guardian`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `法师·炮台`（中路 / 下路） ｜ 骨架 `HOVER` ｜ 武器 **海晶独眼**（`ranged`，射程 `7.2` 格）
- **主参考 LoL 英雄**：[虚空之眼 · 维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) [独眼悬浮姿态、几何折射分裂感与R扫射主激光]；[机械先驱 · 维克托 (Viktor)](https://modelviewer.lol/model-viewer?id=112000) [E向量拖拽切割射线与科技棱镜感]
- **副参考 / 专项补充**：[天启者 · 卡尔玛 (Karma)](https://modelviewer.lol/model-viewer?id=43000) [Q移动持续连接光束]
- **`modelviewer.lol` 原皮直达裸链**：维克兹(Vel'Koz): https://modelviewer.lol/model-viewer?id=161000 ｜ 维克托(Viktor): https://modelviewer.lol/model-viewer?id=112000 ｜ 卡尔玛(Karma): https://modelviewer.lol/model-viewer?id=43000
- **MC 骨架与重构动作要点**：重点制作守卫者中央巨型独眼的瞳孔追踪、充能缩放与 12 根橙色棘刺的呼吸伸缩；R 大招 12 根棘刺全部向后折拢呈聚光炮筒状。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【聚焦晶瞳】 | 循环 / `被动常驻` | [维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) | `Attack1 / Passive` | 独眼瞳孔微缩闪出瞬发细光，尾鳍轻摆维持悬停。 |
| `@basic` | 普攻 · 海晶独眼 | `140/65/85/220 ms` | [维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) | `Attack1 / Attack2 / Crit` | 前摇 `140ms` 蓄势引臂至极值点，`t=140ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `85ms` 解锁移动取消。 |
| **`Q`** `thread` | 锁定射线 | `150 / 2000 / 80 / 220 ms` | [卡尔玛 (Karma)](https://modelviewer.lol/model-viewer?id=43000) + [维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) | `Karma Spell3_Tether + VelKoz Idle_Aim` | 独眼死死锁定目标，光束颜色随 4 段跳伤由橙变紫再转青白，尾鳍后掠游走。 |
| **`W`** `flick` | 海晶棱镜 | `140 / 80 / 60 / 180 ms` | [维克托 (Viktor)](https://modelviewer.lol/model-viewer?id=112000) | `Spell2` | 机身旋转一周，12 根棘刺轻弹出海晶多面体锚定半空。 |
| **`E`** `scale` | 棱光切割 | `120 / 400 / 85 / 220 ms` | [维克托 (Viktor)](https://modelviewer.lol/model-viewer?id=112000) | `Spell3` | 独眼沿拖拽方向横向急速扫掠划出残光。 |
| **`R`** `prism` | 深海聚变光束 | `350 / 2500 / 140 / 360 ms` | [维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) | `Spell4_Start / Spell4_Loop / Spell4_End` | 12 根棘刺向后收拢如聚光炮口，巨眼大张喷涌主激光并随准星阻尼偏转。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-11-blaze"></a>
#### 11. 烈焰人（`blaze`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `法师·战斗`（中路 / 上路） ｜ 骨架 `HOVER` ｜ 武器 **烈焰炉芯**（`ranged`，射程 `6.8` 格）
- **主参考 LoL 英雄**：[机械公敌 · 兰博 (Rumble)](https://modelviewer.lol/model-viewer?id=68000) [控温白热与红温超载机制、R恒温灼烧火海]；[铸星龙王 · 奥瑞利安·索尔 (Aurelion Sol)](https://modelviewer.lol/model-viewer?id=136000) [周身环绕星轨控距动态]；[暗黑元首 · 辛德拉 (Syndra)](https://modelviewer.lol/model-viewer?id=134000) [多悬浮物轨道编队变化]
- **副参考 / 专项补充**：[复仇焰魂 · 布兰德 (Brand)](https://modelviewer.lol/model-viewer?id=63000) [连发火球手势]
- **`modelviewer.lol` 原皮直达裸链**：兰博(Rumble): https://modelviewer.lol/model-viewer?id=68000 ｜ 奥瑞利安·索尔(Aurelion Sol): https://modelviewer.lol/model-viewer?id=136000 ｜ 辛德拉(Syndra): https://modelviewer.lol/model-viewer?id=134000 ｜ 布兰德(Brand): https://modelviewer.lol/model-viewer?id=63000 ｜ 维克托(Viktor): https://modelviewer.lol/model-viewer?id=112000 ｜ 斯维因(Swain): https://modelviewer.lol/model-viewer?id=50000
- **MC 骨架与重构动作要点**：将 12 根烈焰棒绑定为上（4根）、中（4根）、下（4根）三层反向旋转骨骼环：常态半径 1.8 格，Q 脉冲外扩至 3.2 格，100 热过载态外扩至 4.2 格高速炽白狂转，W 抽出其中 2 根钉入地面。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【熔炉旋棒】 | 循环 / `被动常驻` | [奥瑞利安·索尔 (Aurelion Sol)](https://modelviewer.lol/model-viewer?id=136000) + [兰博 (Rumble)](https://modelviewer.lol/model-viewer?id=68000) | `AurelionSol Idle_Orbit + Rumble Overheat_Loop` | 三层火棒随热量由橙黄渐变为刺目炽白，过载时高速旋转拉出火环残影。 |
| `@basic` | 普攻 · 烈焰炉芯 | `140/65/80/210 ms` | [兰博 (Rumble)](https://modelviewer.lol/model-viewer?id=68000) | `Attack1 / Attack2 / Crit` | 前摇 `140ms` 蓄势引臂至极值点，`t=140ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `80ms` 解锁移动取消。 |
| **`Q`** `salvo` | 炽焰连弹 | `130 / 80 / 75 / 200 ms` | [布兰德 (Brand)](https://modelviewer.lol/model-viewer?id=63000) | `Spell1` | 核心前倾吐火，三层炉棒同步向外猛扩一圈。 |
| **`W`** `updraft` | 火幕界桩 | `160 / 90 / 80 / 220 ms` | [维克托 (Viktor)](https://modelviewer.lol/model-viewer?id=112000) + [兰博 (Rumble)](https://modelviewer.lol/model-viewer?id=68000) | `Rumble Spell3` | 上层两根炉棒脱轨飞钉地面，拉出翻腾火墙。 |
| **`E`** `stoke` | 余烬倒吸 | `180 / 100 / 85 / 220 ms` | [斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) | `Spell2 / Pull` | 十二炉棒骤然向心收紧聚拢，将四方火舌吸回胸口凝成熔岩壳。 |
| **`R`** `furnace` | 炼狱火海 | `220 / 160 / 110 / 280 ms` | [兰博 (Rumble)](https://modelviewer.lol/model-viewer?id=68000) | `Spell4` | 全身炉棒冲天齐射再如流星雨般沿直线犁满大地。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [兰博 (Rumble)](https://modelviewer.lol/model-viewer?id=68000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-12-evoker"></a>
#### 12. 唤魔者（`evoker`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `法师·统御`（中路 / 辅助） ｜ 骨架 `HUMANOID` ｜ 武器 **缄誓法杖**（`ranged`，射程 `7.2` 格）
- **主参考 LoL 英雄**：[沙漠皇帝 · 阿兹尔 (Azir)](https://modelviewer.lol/model-viewer?id=268000) [W立剑侍、普攻指挥剑侍代斩与Q全军直线穿刺集结]；[时光守护者 · 基兰 (Zilean)](https://modelviewer.lol/model-viewer?id=26000) [R赐予不死图腾时光回溯免死]
- **副参考 / 专项补充**：[诺克萨斯统领 · 斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) [E单手压地唤出交错地脊尖牙]
- **`modelviewer.lol` 原皮直达裸链**：阿兹尔(Azir): https://modelviewer.lol/model-viewer?id=268000 ｜ 基兰(Zilean): https://modelviewer.lol/model-viewer?id=26000 ｜ 斯维因(Swain): https://modelviewer.lol/model-viewer?id=50000 ｜ 玛尔扎哈(Malzahar): https://modelviewer.lol/model-viewer?id=90000
- **MC 骨架与重构动作要点**：彻底改变 MC 唤魔者只会缩在袍子里举双手的呆板动作：借鉴阿兹尔帝王挥杖指点的挺拔姿态，每次普攻手腕一挥，远端恼鬼剑侍同步亮剑劈砍！

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【魂仆统御】 | 循环 / `被动常驻` | [阿兹尔 (Azir)](https://modelviewer.lol/model-viewer?id=268000) | `Attack1 (Soldier Command)` | 本体单手轻挥权杖指点，远端恼鬼剑侍同步俯冲挥剑穿透。 |
| `@basic` | 普攻 · 缄誓法杖 | `155/70/90/230 ms` | [阿兹尔 (Azir)](https://modelviewer.lol/model-viewer?id=268000) | `Attack1 / Attack2 / Crit` | 前摇 `155ms` 蓄势引臂至极值点，`t=155ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `90ms` 解锁移动取消。 |
| **`Q`** `q` | 敕令：穿刺 | `150 / 250 / 80 / 220 ms` | [阿兹尔 (Azir)](https://modelviewer.lol/model-viewer?id=268000) | `Spell1` | 权杖笔直前指破空，场上剑侍拉出银蓝残影同步突刺就位。 |
| **`W`** `w` | 唤魂侍卫 | `160 / 80 / 70 / 200 ms` | [阿兹尔 (Azir)](https://modelviewer.lol/model-viewer?id=268000) + [玛尔扎哈 (Malzahar)](https://modelviewer.lol/model-viewer?id=90000) | `Azir Spell2` | 左手高举结印，地面浮现唤魔法阵升起持剑恼鬼。 |
| **`E`** `e` | 地脊尖牙 | `220 / 120 / 95 / 240 ms` | [斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) | `Spell3 / Spell1` | 双掌向下狠压虚空，地面鳄鱼铁牙沿连线依次咬合爆起。 |
| **`R`** `r` | 不死图腾 | `250 / 100 / 90 / 260 ms` | [基兰 (Zilean)](https://modelviewer.lol/model-viewer?id=26000) | `Spell4` | 双手高擎黄金绿宝石不死图腾绽放圣光。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [阿兹尔 (Azir)](https://modelviewer.lol/model-viewer?id=268000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-13-wither"></a>
#### 13. 凋零（`wither`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `法师·战斗`（中路 / 上路） ｜ 骨架 `HOVER` ｜ 武器 **凋零主首**（`ranged`，射程 `7.0` 格）
- **主参考 LoL 英雄**：[诺克萨斯统领 · 斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) [悬浮魔王威压、魂屑收集成长与R无尽鸦群抽血升华]；[暗黑元首 · 辛德拉 (Syndra)](https://modelviewer.lol/model-viewer?id=134000) [多球/多首能量倾泻节奏]
- **副参考 / 专项补充**：[发条魔灵 · 奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) [W暗影坍缩牵引]
- **`modelviewer.lol` 原皮直达裸链**：斯维因(Swain): https://modelviewer.lol/model-viewer?id=50000 ｜ 辛德拉(Syndra): https://modelviewer.lol/model-viewer?id=134000 ｜ 奥莉安娜(Orianna): https://modelviewer.lol/model-viewer?id=61000 ｜ 玛尔扎哈(Malzahar): https://modelviewer.lol/model-viewer?id=90000
- **MC 骨架与重构动作要点**：三颗头颅必须完全独立骨骼控制！中央大头跟随玩家准星蓄力仰喷，左右两颗小头在移动中自动扭向两侧不同敌人交替点射小黑颅。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【三首噬魂】 | 循环 / `副首每 1.6s 自动齐射` | [斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) | `Idle1 / Passive_Pull` | 主首平视威压，左右副首灵活环顾自动点头吐颅。 |
| `@basic` | 普攻 · 凋零主首 | `155/75/90/230 ms` | [斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) | `Attack1 / Attack2 / Crit` | 前摇 `155ms` 蓄势引臂至极值点，`t=155ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `90ms` 解锁移动取消。 |
| **`Q`** `skull` | 破障蓝颅 | `140 / 85 / 80 / 210 ms（支持移动施法）` | [辛德拉 (Syndra)](https://modelviewer.lol/model-viewer?id=134000) | `Spell1 (Moving Cast)` | 移动不中断，中央主首后仰张颌喷出幽蓝爆颅。 |
| **`W`** `brand` | 摄魂渊眼 | `200 / 100 / 90 / 240 ms` | [斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) + [奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) | `Swain Spell2` | 肋骨胸腔张开黑洞印记，远端暗渊向心塌缩。 |
| **`E`** `ward` | 白骨护铠 | `100 / 60 / 50 / 180 ms` | [玛尔扎哈 (Malzahar)](https://modelviewer.lol/model-viewer?id=90000) | `Passive Shield + Burst` | 肋骨外旋浮起半透明蓝白防弹凋零光罩（还原原版半血凋零特效）。 |
| **`R`** `storm` | 凋零升华 | `350 / 150 / 120 / 320 ms` | [斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) | `Spell4_Start / Spell4_Loop / Spell4_Recast` | 三首同时仰天嘶吼升起黑日，二段三首向心聚光轰爆。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-14-breeze"></a>
#### 14. 旋风人（`breeze`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `法师·爆发`（中路 / 打野） ｜ 骨架 `HOVER` ｜ 武器 **风鸣核心**（`ranged`，射程 `6.8` 格）
- **主参考 LoL 英雄**：[疾风剑豪 · 亚索 (Yasuo)](https://modelviewer.lol/model-viewer?id=157000) [W定向风墙拦截飞行物]；[爆破鬼才 · 吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) [Q脚下风弹无伤爆破火箭跳]；[风暴之怒 · 迦娜 (Janna)](https://modelviewer.lol/model-viewer?id=40000) [双层旋风风裙悬浮与R飓风]
- **副参考 / 专项补充**：[九尾妖狐 · 阿狸 (Ahri)](https://modelviewer.lol/model-viewer?id=103000) [E踏风灵巧两段空中突进]
- **`modelviewer.lol` 原皮直达裸链**：亚索(Yasuo): https://modelviewer.lol/model-viewer?id=157000 ｜ 吉格斯(Ziggs): https://modelviewer.lol/model-viewer?id=115000 ｜ 迦娜(Janna): https://modelviewer.lol/model-viewer?id=40000 ｜ 阿狸(Ahri): https://modelviewer.lol/model-viewer?id=103000 ｜ 莎弥拉(Samira): https://modelviewer.lol/model-viewer?id=360000
- **MC 骨架与重构动作要点**：充分展现 MC 1.21 旋风人的标志动作：投风弹前身体像弹簧一样急剧压缩风环，火箭跳腾空时在空中做 360 度酷炫后空翻俯冲！

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【顺风借势】 | 循环 / `被动触发` | [迦娜 (Janna)](https://modelviewer.lol/model-viewer?id=40000) | `Idle1 / Attack_Crit` | 滞空或落地瞬间风裙暴涨甩出弧形风刃。 |
| `@basic` | 普攻 · 风鸣核心 | `135/65/80/210 ms` | [亚索 (Yasuo)](https://modelviewer.lol/model-viewer?id=157000) | `Attack1 / Attack2 / Crit` | 前摇 `135ms` 蓄势引臂至极值点，`t=135ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `80ms` 解锁移动取消。 |
| **`Q`** `q` | 风压爆弹 | `130 / 80 / 70 / 190 ms` | [吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) | `Spell2 (Satchel Jump)` | 压缩风裙甩出风弹，炸在脚下时高高腾空翻滚越墙。 |
| **`W`** `w` | 涡流风墙 | `120 / 80 / 70 / 200 ms` | [亚索 (Yasuo)](https://modelviewer.lol/model-viewer?id=157000) + [莎弥拉 (Samira)](https://modelviewer.lol/model-viewer?id=360000) | `Yasuo Spell3/W + Samira Spell2` | 双眉微蹙双臂横向一挥立起旋转风墙，二段合掌前推反喷。 |
| **`E`** `e` | 踏风突进 | `60 / 220 / 70 / 200 ms` | [阿狸 (Ahri)](https://modelviewer.lol/model-viewer?id=103000) | `Spell4_Dash` | 空中旋转如风钻斜劈落地，接轻盈横移二段风步。 |
| **`R`** `r` | 飓风走廊 | `300 / 150 / 110 / 300 ms` | [迦娜 (Janna)](https://modelviewer.lol/model-viewer?id=40000) | `Spell1_Release / Spell4` | 外层风环急剧膨胀旋转三圈，双手前推放出擎天龙卷。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [亚索 (Yasuo)](https://modelviewer.lol/model-viewer?id=157000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-15-creeper"></a>
#### 15. 苦力怕（`creeper`）— 一对一｜`B级·保留精修`

- **基础元数据**：定位 `法师·潜伏`（打野 / 中路 / 辅助） ｜ 骨架 `HORROR_SCARECROW` ｜ 武器 **导火磷束**（`ranged`，射程 `6.4` 格）
- **主参考 LoL 英雄**：[远古恐惧 · 费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) [无害假身僵立、神经质抽搐、五骨丰登多线吸血与群鸦风暴跳大]
- **`modelviewer.lol` 原皮直达裸链**：费德提克(Fiddlesticks): https://modelviewer.lol/model-viewer?id=9000
- **MC 骨架与重构动作要点**：无手臂四足柱躯干：通过头部怪异 45 度歪折抽搐、躯干剧烈膨胀闪烁白光与四短足抓地蓄力转译稻草人惊悚感。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【静默假身】 | 循环 / `被动常驻` | [费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) | `Idle_Effigy` | 完全冻结静止如原版呆立苦力怕，触发瞬间猛膨胀白闪。 |
| `@basic` | 普攻 · 导火磷束 | `160/80/105/240 ms` | [费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) | `Attack1 / Attack2 / Crit` | 前摇 `160ms` 蓄势引臂至极值点，`t=160ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `105ms` 解锁移动取消。 |
| **`Q`** `terrify_hiss` | 惊魂嘶鸣 | `260 / 110 / 110 / 260 ms` | [费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) | `Spell1` | 头颅猛向前探张口喷出绿磷音波。 |
| **`W`** `gunpowder_siphon` | 硝烟汲取 | `180 / 2000 / 120 / 280 ms` | [费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) | `Spell2_Loop` | 四足钉地后仰，胸腔绿光脉动牵引多根导火线。 |
| **`E`** `phosphor_reap` | 磷火挥割 | `260 / 120 / 100 / 260 ms` | [费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) | `Spell3` | 躯干大幅扭腰甩头挥出半月绿焰。 |
| **`R`** `creeper_crowstorm` | 硝烟风暴 | `1350 / 4000 / 160 / 380 ms` | [费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) | `Spell4_Channel / Spell4_Loop` | 1.35s 高频白光闪烁膨胀蓄鸣，瞬移炸开后狂暴旋转奔行。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-16-ender_dragon"></a>
#### 16. 末影龙（`ender_dragon`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `法师·变形`（上路 / 中路 / 打野） ｜ 骨架 `WINGED_DUAL` ｜ 武器 **终界龙息 / 黑曜龙爪**（`hybrid`，射程 `7.4` 格）
- **主参考 LoL 英雄**：[龙血武姬 · 希瓦娜 (Shyvana)](https://modelviewer.lol/model-viewer?id=102000) [魔龙栖落态沉重撕咬、双翼拍地与扑击]；[铸星龙王 · 奥瑞利安·索尔 (Aurelion Sol)](https://modelviewer.lol/model-viewer?id=136000) [翱翔态空中游弋与终末吐息]
- **副参考 / 专项补充**：[炽炎雏龙 · 斯莫德 (Smolder)](https://modelviewer.lol/model-viewer?id=901000) [翱翔远程龙火弹]；[正义巨像 · 加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) [E天陨俯冲切换形态]
- **`modelviewer.lol` 原皮直达裸链**：希瓦娜(Shyvana): https://modelviewer.lol/model-viewer?id=102000 ｜ 奥瑞利安·索尔(Aurelion Sol): https://modelviewer.lol/model-viewer?id=136000 ｜ 斯莫德(Smolder): https://modelviewer.lol/model-viewer?id=901000 ｜ 加里奥(Galio): https://modelviewer.lol/model-viewer?id=3000 ｜ 科加斯(Cho'Gath): https://modelviewer.lol/model-viewer?id=31000
- **MC 骨架与重构动作要点**：Batch 2 已完成 `ender_dragon`（飞行骨架）与 `ender_dragon_grounded`（四足翼手收拢地面骨架）两套完整可编辑 Blender 骨骼，严格按空陆双表绑定。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【终界源晶】 | 循环 / `被动常驻` | [奥瑞利安·索尔 (Aurelion Sol)](https://modelviewer.lol/model-viewer?id=136000) + [希瓦娜 (Shyvana)](https://modelviewer.lol/model-viewer?id=102000) | `AurelionSol Idle / Shyvana Dragon_Idle` | 空陆两套完全独立的待机与移动呼吸循环。 |
| `@basic` | 普攻 · 终界龙息 / 黑曜龙爪 | `165/80/95/240 ms` | [希瓦娜 (Shyvana)](https://modelviewer.lol/model-viewer?id=102000) | `Attack1 / Attack2 / Crit` | 前摇 `165ms` 蓄势引臂至极值点，`t=165ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `95ms` 解锁移动取消。 |
| **`Q`** `breath` | 龙息火球 / 碎晶撕咬 | `180 / 95 / 90 / 240 ms` | [斯莫德 (Smolder)](https://modelviewer.lol/model-viewer?id=901000) + [科加斯 (Cho'Gath)](https://modelviewer.lol/model-viewer?id=31000) | `Smolder Spell1 / ChoGath Spell4` | 空中昂颈吐紫火球；地面巨颚大张向前猛咬合拢。 |
| **`W`** `sweep` | 遮天掠翼 / 震巢翼岚 | `140 / 320 / 85 / 240 ms` | [奥瑞利安·索尔 (Aurelion Sol)](https://modelviewer.lol/model-viewer?id=136000) + [希瓦娜 (Shyvana)](https://modelviewer.lol/model-viewer?id=102000) | `AurelionSol Spell2 / Shyvana Dragon_Spell2` | 空中收翼高速俯掠；地面人立展翼狠拍地面。 |
| **`E`** `glide` | 天陨俯冲 / 振翼升空 | `220 / 300 / 90 / 250 ms` | [加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) + [希瓦娜 (Shyvana)](https://modelviewer.lol/model-viewer?id=102000) | `Shyvana Spell4_Transform` | 空转陆为收翼重砸踏地，陆转空为猛拍双翼拔地升空。 |
| **`R`** `cloud` | 终末吐息 / 黑曜咆哮 | `320 / 240 / 130 / 350 ms` | [奥瑞利安·索尔 (Aurelion Sol)](https://modelviewer.lol/model-viewer?id=136000) + [希瓦娜 (Shyvana)](https://modelviewer.lol/model-viewer?id=102000) | `AurelionSol Spell1 / Shyvana Dragon_Spell3` | 空中掠过裂界吐息；地面霸气昂首咆哮震起双晶柱。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [希瓦娜 (Shyvana)](https://modelviewer.lol/model-viewer?id=102000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

### 生态三：刺客与诡道决斗家家族（9 名 —— 猎印、绊网、穿墙、破绽、寄生与死斗）

<a id="hero-17-phantom"></a>
#### 17. 幻翼（`phantom`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `刺客·突袭`（打野 / 中路） ｜ 骨架 `WINGED` ｜ 武器 **幻膜翼刃**（`melee`，射程 `2.25` 格）
- **主参考 LoL 英雄**：[永恒梦魇 · 魔腾 (Nocturne)](https://modelviewer.lol/model-viewer?id=56000) [R黑夜降临关灯压迫与暮影血迹]；[虚空女皇 · 卑尔维斯 (Bel'Veth)](https://modelviewer.lol/model-viewer?id=200000) [蝠翼高速掠飞与翼刃挥斩]；[上古领主 · 斯卡纳 (Skarner)](https://modelviewer.lol/model-viewer?id=72000) [E双爪钳住猎物强行拖行]
- **副参考 / 专项补充**：[暮光星灵 · 佐伊 (Zoe)](https://modelviewer.lol/model-viewer?id=142000) [W抛洒催眠星尘]；[影流之镰 · 凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) [Q滑翔越墙体态]
- **`modelviewer.lol` 原皮直达裸链**：魔腾(Nocturne): https://modelviewer.lol/model-viewer?id=56000 ｜ 卑尔维斯(Bel'Veth): https://modelviewer.lol/model-viewer?id=200000 ｜ 斯卡纳(Skarner): https://modelviewer.lol/model-viewer?id=72000 ｜ 佐伊(Zoe): https://modelviewer.lol/model-viewer?id=142000 ｜ 凯隐(Kayn): https://modelviewer.lol/model-viewer?id=141000 ｜ 沃里克(Warwick): https://modelviewer.lol/model-viewer?id=19000 ｜ 奎因(Quinn): https://modelviewer.lol/model-viewer?id=133000 ｜ 库奇(Corki): https://modelviewer.lol/model-viewer?id=42000
- **MC 骨架与重构动作要点**：双翼分内外两段骨节：Q 滑翔越墙时双翼平展倾斜切风；E 锁头擒拿时机身急剧拉起，尾骨下勾双翼向内抱拢呈猛禽抓猎姿态。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【无眠猎印】 | 循环 / `被动常驻` | [魔腾 (Nocturne)](https://modelviewer.lol/model-viewer?id=56000) + [沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) | `Nocturne Run_Haste` | 锁定血迹时压低头部、双翼后掠贴地高速疾掠。 |
| `@basic` | 普攻 · 幻膜翼刃 | `130/65/80/210 ms` | [魔腾 (Nocturne)](https://modelviewer.lol/model-viewer?id=56000) | `Attack1 / Attack2 / Crit` | 前摇 `130ms` 蓄势引臂至极值点，`t=130ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `80ms` 解锁移动取消。 |
| **`Q`** `climb` | 暮影滑翔 | `80 / 350 / 70 / 200 ms` | [凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) + [卑尔维斯 (Bel'Veth)](https://modelviewer.lol/model-viewer?id=200000) | `BelVeth Spell1` | 侧倾机身贴空掠过墙头，翼缘划出幽蓝弧光。 |
| **`W`** `bank` | 催眠星尘 | `180 / 100 / 85 / 220 ms` | [佐伊 (Zoe)](https://modelviewer.lol/model-viewer?id=142000) | `Spell3` | 机身轻旋一圈抖落双翼星屑。 |
| **`E`** `dive` | 暗夜掠夺 | `140 / 320 / 90 / 240 ms` | [斯卡纳 (Skarner)](https://modelviewer.lol/model-viewer?id=72000) + [奎因 (Quinn)](https://modelviewer.lol/model-viewer?id=133000) | `Quinn Spell3 + Skarner Spell4_Drag` | 高空收翼极速俯冲扣住猎物肩部，振翼拖行一段后甩出。 |
| **`R`** `flyby` | 永夜空袭 | `300 / 450 / 120 / 300 ms` | [魔腾 (Nocturne)](https://modelviewer.lol/model-viewer?id=56000) + [库奇 (Corki)](https://modelviewer.lol/model-viewer?id=42000) | `Nocturne Spell4 + Corki Spell2` | 仰天发出刺耳夜啸遮蔽天幕，化作深蓝鬼影撕裂整条航线。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [魔腾 (Nocturne)](https://modelviewer.lol/model-viewer?id=56000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-18-cave_spider"></a>
#### 18. 洞穴蜘蛛（`cave_spider`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `刺客·游斗`（打野 / 中路） ｜ 骨架 `ARTHROPOD` ｜ 武器 **矿蛛毒螯**（`melee`，射程 `2.1` 格）
- **主参考 LoL 英雄**：[魔蛇之拥 · 卡西奥佩娅 (Cassiopeia)](https://modelviewer.lol/model-viewer?id=69000) [Q对中毒目标0.65s高频双生毒牙、W缚地毒沼与R正面石化化茧]；[蜘蛛女皇 · 伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) [小体型毒蛛极速八足步态]；[青钢影 · 卡蜜尔 (Camille)](https://modelviewer.lol/model-viewer?id=164000) [E墙体拉线张力感]
- **副参考 / 专项补充**：[虚空掠夺者 · 卡兹克 (Kha'Zix)](https://modelviewer.lol/model-viewer?id=121000) [近身迅猛双螯撕咬]
- **`modelviewer.lol` 原皮直达裸链**：卡西奥佩娅(Cassiopeia): https://modelviewer.lol/model-viewer?id=69000 ｜ 伊莉丝(Elise): https://modelviewer.lol/model-viewer?id=60000 ｜ 卡蜜尔(Camille): https://modelviewer.lol/model-viewer?id=164000 ｜ 卡兹克(Kha'Zix): https://modelviewer.lol/model-viewer?id=121000
- **MC 骨架与重构动作要点**：体型比普通蜘蛛紧凑低伏 30%，Q 0.65s 高频连咬需做左右毒螯快速交替前刺与腹部脉冲收缩，避免动作粘连。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【神经毒素】 | 循环 / `被动常驻` | [伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) | `Spider_Idle / Spider_Attack1` | 毒螯滴落翠绿荧光毒液，满层目标触发急速咬合。 |
| `@basic` | 普攻 · 矿蛛毒螯 | `115/55/70/185 ms` | [卡西奥佩娅 (Cassiopeia)](https://modelviewer.lol/model-viewer?id=69000) | `Attack1 / Attack2 / Crit` | 前摇 `115ms` 蓄势引臂至极值点，`t=115ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `70ms` 解锁移动取消。 |
| **`Q`** `pinch` | 双生毒牙 | `105 / 60 / 60 / 165 ms` | [卡西奥佩娅 (Cassiopeia)](https://modelviewer.lol/model-viewer?id=69000) + [卡兹克 (Kha'Zix)](https://modelviewer.lol/model-viewer?id=121000) | `KhaZix Spell1 + Cassiopeia Spell3 Rhythm` | 极快前窜双螯交叉剪咬，0.65s 循环干脆利落。 |
| **`W`** `burrow` | 剧毒蛛沼 | `180 / 100 / 85 / 220 ms` | [卡西奥佩娅 (Cassiopeia)](https://modelviewer.lol/model-viewer?id=69000) | `Spell2` | 昂起前胸向扇区甩头喷洒碧绿毒液弧。 |
| **`E`** `sac` | 暗丝绊网 | `140 / 80 / 70 / 190 ms` | [伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) + [卡蜜尔 (Camille)](https://modelviewer.lol/model-viewer?id=164000) | `Elise Human_Spell3` | 腹部微抬向两侧墙面快速弹出紧绷银绿细丝。 |
| **`R`** `mine` | 凝毒化茧 | `320 / 140 / 120 / 300 ms` | [卡西奥佩娅 (Cassiopeia)](https://modelviewer.lol/model-viewer?id=69000) | `Spell4` | 前四足高高立起张开碧绿毒腺，向前猛喷石化毒雾。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [卡西奥佩娅 (Cassiopeia)](https://modelviewer.lol/model-viewer?id=69000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-19-vex"></a>
#### 19. 恼鬼（`vex`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `刺客·突袭`（打野 / 中路） ｜ 骨架 `WINGED` ｜ 武器 **怨灵铁剑**（`melee`，射程 `2.3` 格）
- **主参考 LoL 英雄**：[影流之镰 · 凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) [W走进实体墙体内部潜游、Q冲刺旋斩与R钻影破体]；[潮汐海灵 · 菲兹 (Fizz)](https://modelviewer.lol/model-viewer?id=105000) [E倒提铁剑悬空不可被选取与俯冲劈落]
- **副参考 / 专项补充**：[时间刺客 · 艾克 (Ekko)](https://modelviewer.lol/model-viewer?id=245000) [小体型灵体轻捷挥剑节奏]
- **`modelviewer.lol` 原皮直达裸链**：凯隐(Kayn): https://modelviewer.lol/model-viewer?id=141000 ｜ 菲兹(Fizz): https://modelviewer.lol/model-viewer?id=105000 ｜ 艾克(Ekko): https://modelviewer.lol/model-viewer?id=245000
- **MC 骨架与重构动作要点**：还原 MC 恼鬼攻击时浑身泛起猩红怒纹的细节：穿墙态机身呈半透明青蓝流光，破墙冲出前 0.3s 切换猩红鬼面双手举剑。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【破墙怨刃】 | 循环 / `被动触发` | [凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) + [艾克 (Ekko)](https://modelviewer.lol/model-viewer?id=245000) | `Ekko Passive_Hit` | 机身闪现猩红条纹，双手合握铁剑当头重劈。 |
| `@basic` | 普攻 · 怨灵铁剑 | `120/60/75/195 ms` | [凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) | `Attack1 / Attack2 / Crit` | 前摇 `120ms` 蓄势引臂至极值点，`t=120ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `75ms` 解锁移动取消。 |
| **`Q`** `q` | 幽翼旋斩 | `80 / 260 / 70 / 195 ms` | [凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) | `Spell1` | 贴地疾冲刺击，终点顺势 360 度水平旋剑一圈。 |
| **`W`** `w` | 掠墙灵体 | `60 / 50 / 40 / 140 ms` | [凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) | `Spell3_Loop` | 双腿虚化收起，双翼贴身如游鱼般滑入岩石方块内部。 |
| **`E`** `e` | 倒悬鬼剑 | `80 / 650 / 80 / 210 ms` | [菲兹 (Fizz)](https://modelviewer.lol/model-viewer?id=105000) | `Spell3_Jump / Spell3_Slam` | 头下脚上倒立于剑柄顶端躲技能，翻身狠劈十字幽光。 |
| **`R`** `r` | 附影夺魂 | `150 / 1500 / 90 / 240 ms` | [凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) | `Spell4_In / Spell4_Out` | 化为红黑烟雾没入敌脚，破体瞬间双翼怒张穿胸飞出。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-20-killer_rabbit"></a>
#### 20. 杀人兔（`killer_rabbit`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `刺客·突袭`（打野 / 中路） ｜ 骨架 `QUADRUPED` ｜ 武器 **赤瞳利齿**（`melee`，射程 `1.95` 格）
- **主参考 LoL 英雄**：[无双剑姬 · 菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) [四向破绽击破刷新走位节奏]；[傲之追猎者 · 雷恩加尔 (Rengar)](https://modelviewer.lol/model-viewer?id=107000) [Q灵巧凶狠扑咬]；[痛苦之拥 · 伊芙琳 (Evelynn)](https://modelviewer.lol/model-viewer?id=28000) [R斩杀后潜入血雾后撤]
- **副参考 / 专项补充**：[迷失之牙 · 纳尔 (Gnar)](https://modelviewer.lol/model-viewer?id=150000) [小型四足兽弹跳步态]；[血港鬼影 · 派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) [W凌空交叉抓痕]
- **`modelviewer.lol` 原皮直达裸链**：菲奥娜(Fiora): https://modelviewer.lol/model-viewer?id=114000 ｜ 雷恩加尔(Rengar): https://modelviewer.lol/model-viewer?id=107000 ｜ 伊芙琳(Evelynn): https://modelviewer.lol/model-viewer?id=28000 ｜ 纳尔(Gnar): https://modelviewer.lol/model-viewer?id=150000 ｜ 派克(Pyke): https://modelviewer.lol/model-viewer?id=555000 ｜ 奎因(Quinn): https://modelviewer.lol/model-viewer?id=133000 ｜ 沃里克(Warwick): https://modelviewer.lol/model-viewer?id=19000
- **MC 骨架与重构动作要点**：极小受击体积配极夸张的弹跳抛物线：后双腿蓄力蹬伸占机身长度一倍，R 大招精准扑向敌方颈部高度撕咬后空翻落地。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【动脉破绽】 | 循环 / `被动常驻` | [纳尔 (Gnar)](https://modelviewer.lol/model-viewer?id=150000) + [菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) | `MiniGnar Run_Haste` | 红眼压耳高速蹦跳，击破破绽瞬间带出一道血弧顿帧。 |
| `@basic` | 普攻 · 赤瞳利齿 | `110/55/65/180 ms` | [菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) | `Attack1 / Attack2 / Crit` | 前摇 `110ms` 蓄势引臂至极值点，`t=110ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `65ms` 解锁移动取消。 |
| **`Q`** `roll` | 裂爪飞扑 | `70 / 220 / 60 / 170 ms` | [雷恩加尔 (Rengar)](https://modelviewer.lol/model-viewer?id=107000) | `Passive_Leap` | 后足猛蹬划出低平疾弧，前爪张开扑抓。 |
| **`W`** `nap` | 交叉断筋 | `140 / 90 / 75 / 200 ms` | [派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) | `Spell4 交叉挥爪` | 凌空旋体双前爪划出鲜红 X 形抓痕。 |
| **`E`** `sneeze` | 蹬跃脱身 | `80 / 260 / 70 / 195 ms` | [奎因 (Quinn)](https://modelviewer.lol/model-viewer?id=133000) | `Spell3_Backflip` | 后足猛踹地面高空后空翻越墙落地。 |
| **`R`** `grove` | 赤瞳锁喉 | `240 / 140 / 100 / 260 ms` | [伊芙琳 (Evelynn)](https://modelviewer.lol/model-viewer?id=28000) + [沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) | `Warwick Spell4_Hit + Evelynn Spell4` | 化作白红残影直扑咽喉狠咬一击，借力向后隐入血雾。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-21-enderman"></a>
#### 21. 末影人（`enderman`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `刺客·突袭`（中路 / 打野） ｜ 骨架 `HUMANOID_TALL` ｜ 武器 **虚空长臂**（`melee`，射程 `2.55` 格）
- **主参考 LoL 英雄**：[影流之主 · 劫 (Zed)](https://modelviewer.lol/model-viewer?id=238000) [E留影闪烁二段回位与R禁域]；[不祥之刃 · 卡特琳娜 (Katarina)](https://modelviewer.lol/model-viewer?id=55000) [Q瞬步至标记目标身后背刺]
- **副参考 / 专项补充**：[暗黑元首 · 辛德拉 (Syndra)](https://modelviewer.lol/model-viewer?id=134000) [W双手抱起地面方块投掷]
- **`modelviewer.lol` 原皮直达裸链**：劫(Zed): https://modelviewer.lol/model-viewer?id=238000 ｜ 卡特琳娜(Katarina): https://modelviewer.lol/model-viewer?id=55000 ｜ 辛德拉(Syndra): https://modelviewer.lol/model-viewer?id=134000 ｜ 卡萨丁(Kassadin): https://modelviewer.lol/model-viewer?id=38000
- **MC 骨架与重构动作要点**：高挑细长四肢 + 下颌张开震颤怒态：W 抱起真实三维草方块/黑石于腹前，瞬移帧做紫粒子拉丝残影。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【裂隙凝视】 | 循环 / `被动常驻` | [劫 (Zed)](https://modelviewer.lol/model-viewer?id=238000) | `Idle1 / Passive_Strike` | 长臂挥劈带紫粒子，触发凝视时下颌微张低吼。 |
| `@basic` | 普攻 · 虚空长臂 | `135/65/80/210 ms` | [劫 (Zed)](https://modelviewer.lol/model-viewer?id=238000) | `Attack1 / Attack2 / Crit` | 前摇 `135ms` 蓄势引臂至极值点，`t=135ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `80ms` 解锁移动取消。 |
| **`Q`** `ambush` | 虚空背刺 | `60 / 90 / 70 / 190 ms` | [卡特琳娜 (Katarina)](https://modelviewer.lol/model-viewer?id=55000) | `Spell3` | 瞬间消散并在敌背现身反手劈落长臂。 |
| **`W`** `borrow` | 攫岩投掷 | `140 / 90 / 80 / 210 ms` | [辛德拉 (Syndra)](https://modelviewer.lol/model-viewer?id=134000) | `Spell2_Grab / Spell2_Throw` | 弯腰双手捧起三维方块抱于胸前，二段抡臂猛掷。 |
| **`E`** `afterimage` | 残影折返 | `50 / 80 / 60 / 180 ms` | [劫 (Zed)](https://modelviewer.lol/model-viewer?id=238000) | `Spell2` | 原地定格紫影假身，真身化紫雾瞬闪。 |
| **`R`** `court` | 终末夜庭 | `300 / 150 / 110 / 280 ms` | [劫 (Zed)](https://modelviewer.lol/model-viewer?id=238000) + [卡萨丁 (Kassadin)](https://modelviewer.lol/model-viewer?id=38000) | `Zed Spell4` | 下颌完全张开双臂猛然撕开空间降下紫黑夜庭。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [劫 (Zed)](https://modelviewer.lol/model-viewer?id=238000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-22-spider"></a>
#### 22. 蜘蛛（`spider`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `刺客·突袭`（打野 / 中路） ｜ 骨架 `ARTHROPOD` ｜ 武器 **剧毒蛛螯**（`melee`，射程 `2.15` 格）
- **主参考 LoL 英雄**：[蜘蛛女皇 · 伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) [八足爬行、攀壁与Q同步扑咬]；[诡术妖姬 · 乐芙兰 (LeBlanc)](https://modelviewer.lol/model-viewer?id=7000) [E蜕壳留行走假身与二段换位欺诈]
- **副参考 / 专项补充**：[魂锁典狱长 · 锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) [W蛛丝拉敌或救友双用手感]；[殇之木乃伊 · 阿木木 (Amumu)](https://modelviewer.lol/model-viewer?id=32000) [R本体假身双圆天罗血网]
- **`modelviewer.lol` 原皮直达裸链**：伊莉丝(Elise): https://modelviewer.lol/model-viewer?id=60000 ｜ 乐芙兰(LeBlanc): https://modelviewer.lol/model-viewer?id=7000 ｜ 锤石(Thresh): https://modelviewer.lol/model-viewer?id=412000 ｜ 阿木木(Amumu): https://modelviewer.lol/model-viewer?id=32000
- **MC 骨架与重构动作要点**：八足严格执行四足反相爬行；假身同步复刻本体的转身与 Q 起跳预备帧。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【飞檐暗袭】 | 循环 / `被动常驻` | [伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) | `Spider_Run / WallClimb` | 机身垂直翻起 90 度沿墙面疾爬，跃下空中收拢前肢。 |
| `@basic` | 普攻 · 剧毒蛛螯 | `125/60/75/200 ms` | [伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) | `Attack1 / Attack2 / Crit` | 前摇 `125ms` 蓄势引臂至极值点，`t=125ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `75ms` 解锁移动取消。 |
| **`Q`** `pounce` | 掠影双扑 | `100 / 240 / 70 / 195 ms` | [伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) | `Spider_Spell1` | 本体与假身从两个角度呈剪刀差同步凌空扑落。 |
| **`W`** `spool` | 缚魂蛛丝 | `180 / 100 / 85 / 220 ms` | [锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) + [伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) | `Elise Human_Spell3` | 昂首吐出笔直白丝，命中瞬间八足扎地向后猛拽。 |
| **`E`** `molt` | 蜕壳换位 | `60 / 200 / 70 / 190 ms` | [乐芙兰 (LeBlanc)](https://modelviewer.lol/model-viewer?id=7000) | `Passive / Spell2_Return` | 金蝉脱壳后跃隐匿，换位瞬间双端炸开蛛网。 |
| **`R`** `snare` | 血网天罗 | `350 / 150 / 120 / 300 ms` | [阿木木 (Amumu)](https://modelviewer.lol/model-viewer?id=32000) | `Spell4` | 八足缩蓄后向八方急剧弹开喷出大圆红黑蛛网。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [伊莉丝 (Elise)](https://modelviewer.lol/model-viewer?id=60000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-23-endermite"></a>
#### 23. 末影螨（`endermite`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `刺客·突袭`（打野 / 中路） ｜ 骨架 `ARTHROPOD` ｜ 武器 **裂晶口器**（`melee`，射程 `1.9` 格）
- **主参考 LoL 英雄**：[影流之镰 · 凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) [W钻入敌躯附着寄生与按方向弹射跳出]；[虚空遁地兽 · 雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) [Q口器凶狠二连撕咬]
- **副参考 / 专项补充**：[虚空掠夺者 · 卡兹克 (Kha'Zix)](https://modelviewer.lol/model-viewer?id=121000) [E虚空折射针与R瞬步斩杀]；[虚空先知 · 玛尔扎哈 (Malzahar)](https://modelviewer.lol/model-viewer?id=90000) [虚空虫多体节蠕动]
- **`modelviewer.lol` 原皮直达裸链**：凯隐(Kayn): https://modelviewer.lol/model-viewer?id=141000 ｜ 雷克塞(Rek'Sai): https://modelviewer.lol/model-viewer?id=421000 ｜ 卡兹克(Kha'Zix): https://modelviewer.lol/model-viewer?id=121000 ｜ 玛尔扎哈(Malzahar): https://modelviewer.lol/model-viewer?id=90000 ｜ 劫(Zed): https://modelviewer.lol/model-viewer?id=238000
- **MC 骨架与重构动作要点**：四节紫黑甲壳呈高频正弦波蠕动，W 钻躯瞬间拉长压缩没入目标胸口并环绕紫晶寄生粒子。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【虚空蚀甲】 | 循环 / `被动触发` | [玛尔扎哈 (Malzahar)](https://modelviewer.lol/model-viewer?id=90000) | `Voidling_Attack` | 口器高频开合啃噬并发出紫电火花。 |
| `@basic` | 普攻 · 裂晶口器 | `115/55/70/185 ms` | [凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) | `Attack1 / Attack2 / Crit` | 前摇 `115ms` 蓄势引臂至极值点，`t=115ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `70ms` 解锁移动取消。 |
| **`Q`** `q` | 裂甲双噬 | `110 / 70 / 65 / 175 ms` | [雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) | `Spell1_Attack1 / Attack2` | 头节左右大幅扭摆连续两口猛咬。 |
| **`W`** `w` | 钻躯寄生 | `80 / 2000 / 60 / 180 ms` | [凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) | `Spell4_In / Spell4_Out` | 化紫钻钻入宿主，二段旋转弹射落地。 |
| **`E`** `e` | 折射骨针 | `140 / 80 / 70 / 190 ms` | [卡兹克 (Kha'Zix)](https://modelviewer.lol/model-viewer?id=121000) | `Spell2` | 尾节上翘从背部激射紫晶针刺。 |
| **`R`** `r` | 终末寄噬 | `120 / 100 / 80 / 220 ms` | [卡兹克 (Kha'Zix)](https://modelviewer.lol/model-viewer?id=121000) + [劫 (Zed)](https://modelviewer.lol/model-viewer?id=238000) | `Zed Passive_Strike` | 空间扭曲闪现敌背狠噬脊椎。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [凯隐 (Kayn)](https://modelviewer.lol/model-viewer?id=141000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-24-wither_skeleton"></a>
#### 24. 凋零骷髅（`wither_skeleton`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `战士·游斗`（上路 / 打野） ｜ 骨架 `HUMANOID_TALL` ｜ 武器 **炭脊石剑**（`melee`，射程 `2.7` 格）
- **主参考 LoL 英雄**：[无双剑姬 · 菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) [W劳伦特心眼刀架剑格挡硬控反晕]；[铁铠冥魂 · 莫德凯撒 (Mordekaiser)](https://modelviewer.lol/model-viewer?id=82000) [R轮回绝境画地死斗场]；[破败之王 · 佛耶戈 (Viego)](https://modelviewer.lol/model-viewer?id=234000) [高挑亡灵双手剑客体态]
- **副参考 / 专项补充**：[诺克萨斯之手 · 德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) [Q环斩回血]
- **`modelviewer.lol` 原皮直达裸链**：菲奥娜(Fiora): https://modelviewer.lol/model-viewer?id=114000 ｜ 莫德凯撒(Mordekaiser): https://modelviewer.lol/model-viewer?id=82000 ｜ 佛耶戈(Viego): https://modelviewer.lol/model-viewer?id=234000 ｜ 德莱厄斯(Darius): https://modelviewer.lol/model-viewer?id=122000
- **MC 骨架与重构动作要点**：比普通骷髅高大 20%，双手斜握重石剑；W 架剑时后滑半步斜横剑脊迸发黑紫剑花。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【焦骨凋刃】 | 循环 / `被动触发` | [佛耶戈 (Viego)](https://modelviewer.lol/model-viewer?id=234000) | `Attack1 / Attack2` | 长剑大开大合斜劈带出黑烟。 |
| `@basic` | 普攻 · 炭脊石剑 | `145/70/85/220 ms` | [菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) | `Attack1 / Attack2 / Crit` | 前摇 `145ms` 蓄势引臂至极值点，`t=145ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `85ms` 解锁移动取消。 |
| **`Q`** `edge` | 残月炭斩 | `220 / 100 / 90 / 240 ms` | [德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) | `Spell1` | 沉腰拧身 360 度挥出黑红满月剑环。 |
| **`W`** `sidestep` | 卸刃回斩 | `0 / 750 / 80 / 220 ms` | [菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) | `Spell2` | 剑身斜竖格挡火星四溅，随后弓步直刺破空。 |
| **`E`** `scabbard` | 烬锋突刺 | `80 / 220 / 75 / 200 ms` | [佛耶戈 (Viego)](https://modelviewer.lol/model-viewer?id=234000) + [菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) | `Fiora Spell1` | 单手持剑压低肩部疾步前冲刺击。 |
| **`R`** `sentence` | 画地死斗 | `400 / 140 / 110 / 280 ms` | [莫德凯撒 (Mordekaiser)](https://modelviewer.lol/model-viewer?id=82000) | `Spell4` | 石剑直指宿敌咽喉，黑铁锁链升起围成凋零角斗圈。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [菲奥娜 (Fiora)](https://modelviewer.lol/model-viewer?id=114000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-25-zombified_piglin"></a>
#### 25. 僵尸猪灵（`zombified_piglin`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `战士·突击`（上路 / 打野） ｜ 骨架 `HUMANOID` ｜ 武器 **残损金剑**（`melee`，射程 `2.35` 格）
- **主参考 LoL 英雄**：[祖安怒兽 · 沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) [闻到血债目标四肢发力狂奔追猎]；[铁铠冥魂 · 莫德凯撒 (Mordekaiser)](https://modelviewer.lol/model-viewer?id=82000) [E黄金锁链抓回与R随身剑阵]；[蛮族之王 · 泰达米尔 (Tryndamere)](https://modelviewer.lol/model-viewer?id=23000) [拖金剑暴怒重劈]
- **副参考 / 专项补充**：[正义巨像 · 加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) [W红眼怒吼群体嘲讽]
- **`modelviewer.lol` 原皮直达裸链**：沃里克(Warwick): https://modelviewer.lol/model-viewer?id=19000 ｜ 莫德凯撒(Mordekaiser): https://modelviewer.lol/model-viewer?id=82000 ｜ 泰达米尔(Tryndamere): https://modelviewer.lol/model-viewer?id=23000 ｜ 加里奥(Galio): https://modelviewer.lol/model-viewer?id=3000 ｜ 布里茨(Blitzcrank): https://modelviewer.lol/model-viewer?id=53000 ｜ 盖伦(Garen): https://modelviewer.lol/model-viewer?id=86000
- **MC 骨架与重构动作要点**：常态歪头拖着缺口金剑慢走（还原原版中立猪人）；一旦触发【血债通缉】瞬间抬头亮起猩红独眼，切换大步前倾狂奔姿态！

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【血债通缉】 | 循环 / `被动常驻` | [沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) + [泰达米尔 (Tryndamere)](https://modelviewer.lol/model-viewer?id=23000) | `Tryndamere Idle / Warwick Run_BloodHunt` | 中立慢走秒切红眼嘶鸣狂奔。 |
| `@basic` | 普攻 · 残损金剑 | `140/70/85/215 ms` | [沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) | `Attack1 / Attack2 / Crit` | 前摇 `140ms` 蓄势引臂至极值点，`t=140ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `85ms` 解锁移动取消。 |
| **`Q`** `sword` | 讨债重劈 | `180 / 95 / 90 / 230 ms` | [泰达米尔 (Tryndamere)](https://modelviewer.lol/model-viewer?id=23000) | `Crit` | 双手举金剑跃步当头怒劈。 |
| **`W`** `rally` | 群猪怒嚎 | `280 / 100 / 90 / 240 ms` | [加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) | `Spell2_Release` | 锤胸仰头发出原版僵尸猪人标志性群体仇恨尖啸。 |
| **`E`** `drag` | 索命金链 | `200 / 120 / 95 / 240 ms` | [莫德凯撒 (Mordekaiser)](https://modelviewer.lol/model-viewer?id=82000) + [布里茨 (Blitzcrank)](https://modelviewer.lol/model-viewer?id=53000) | `Mordekaiser Spell3` | 左爪甩出金链锁喉狠拽回身前。 |
| **`R`** `warrant` | 血债屠阵 | `200 / 4000 / 110 / 280 ms` | [盖伦 (Garen)](https://modelviewer.lol/model-viewer?id=86000) + [莫德凯撒 (Mordekaiser)](https://modelviewer.lol/model-viewer?id=82000) | `Garen Spell3_Loop` | 狂暴挥舞金剑卷起赤金旋风大步追砍。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

### 生态四：重装战士与狂斗士家族（10 名 —— 尸潮、偷奶、摔投、失智狂暴与五层血怒）

<a id="hero-26-zombie"></a>
#### 26. 僵尸（`zombie`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `战士·重装`（上路 / 打野） ｜ 骨架 `HUMANOID` ｜ 武器 **腐肉尸爪**（`melee`，射程 `2.2` 格）
- **主参考 LoL 英雄**：[牧魂人 · 约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) [留墓起尸、W尸爪围墙、喰尸鬼飞扑感染目标与R召唤巨型伴生尸王]；[祖安狂人 · 蒙多医生 (Dr. Mundo)](https://modelviewer.lol/model-viewer?id=36000) [E吞噬尸群爆震狂暴回血]
- **副参考 / 专项补充**：[祖安怒兽 · 沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) [Q感染撕咬]
- **`modelviewer.lol` 原皮直达裸链**：约里克(Yorick): https://modelviewer.lol/model-viewer?id=83000 ｜ 蒙多医生(Dr. Mundo): https://modelviewer.lol/model-viewer?id=36000 ｜ 沃里克(Warwick): https://modelviewer.lol/model-viewer?id=19000
- **MC 骨架与重构动作要点**：告别原版僵尸平举双手僵走：平时单肩下沉蹒跚威压，Q 起尸时高举右爪抓天唤墓，R 双臂撕裂地面升起两倍体积的缝合巨尸。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【牧尸瘟疫】 | 循环 / `被动常驻` | [约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) | `Idle1 / Attack1` | 沉重挥爪拍击，脚边浮现墓碑微光。 |
| `@basic` | 普攻 · 腐肉尸爪 | `165/80/95/240 ms` | [约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) | `Attack1 / Attack2 / Crit` | 前摇 `165ms` 蓄势引臂至极值点，`t=165ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `95ms` 解锁移动取消。 |
| **`Q`** `lunge` | 尸瘟撕咬 | `160 / 90 / 85 / 220 ms` | [约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) + [沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) | `Yorick Spell1` | 向前猛扑啃咬，二段握爪上提唤出破土尸群。 |
| **`W`** `rend` | 腐骨墓墙 | `250 / 100 / 90 / 240 ms` | [约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) | `Spell2` | 左脚重踏地面，远端钻出一圈抓握尸手围栏。 |
| **`E`** `ironhide` | 噬尸震爆 | `140 / 100 / 80 / 220 ms` | [蒙多医生 (Dr. Mundo)](https://modelviewer.lol/model-viewer?id=36000) | `Spell2 / Spell3` | 双臂向胸口猛吸绿色尸气，仰头怒吼震开腐波。 |
| **`R`** `carrion` | 缝合尸王 | `450 / 160 / 130 / 340 ms` | [约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) | `Spell4` | 双爪深深插入大地向天掀起尸潮聚合成巨型缝合怪。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-27-husk"></a>
#### 27. 尸壳（`husk`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `战士·重装`（上路 / 打野） ｜ 骨架 `HUMANOID` ｜ 武器 **绷带枯爪**（`melee`，射程 `2.25` 格）
- **主参考 LoL 英雄**：[沙漠死神 · 内瑟斯 (Nasus)](https://modelviewer.lol/model-viewer?id=75000) [沙漠死神威压、W流沙枯萎与R死寂沙暴体型暴涨]；[猩红收割者 · 弗拉基米尔 (Vladimir)](https://modelviewer.lol/model-viewer?id=8000) [E化为一滩流沙贴地潜游不可被选取]
- **副参考 / 专项补充**：[铁铠冥魂 · 莫德凯撒 (Mordekaiser)](https://modelviewer.lol/model-viewer?id=82000) [Q巨型沙碑砸地]
- **`modelviewer.lol` 原皮直达裸链**：内瑟斯(Nasus): https://modelviewer.lol/model-viewer?id=75000 ｜ 弗拉基米尔(Vladimir): https://modelviewer.lol/model-viewer?id=8000 ｜ 莫德凯撒(Mordekaiser): https://modelviewer.lol/model-viewer?id=82000
- **MC 骨架与重构动作要点**：干瘪褐黄缠带躯干：偷取敌方治疗时有金色水汽丝线吸入胸口，E 技能整具模型垂直塌陷融入地面黄沙粒子向前流淌。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【干涸窃命】 | 循环 / `被动常驻` | [内瑟斯 (Nasus)](https://modelviewer.lol/model-viewer?id=75000) | `Idle1` | 周身萦绕细碎风沙，吸取治疗时胸口亮起金砂旋涡。 |
| `@basic` | 普攻 · 绷带枯爪 | `165/80/95/240 ms` | [内瑟斯 (Nasus)](https://modelviewer.lol/model-viewer?id=75000) | `Attack1 / Attack2 / Crit` | 前摇 `165ms` 蓄势引臂至极值点，`t=165ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `95ms` 解锁移动取消。 |
| **`Q`** `q` | 葬沙重拍 | `220 / 100 / 95 / 250 ms` | [莫德凯撒 (Mordekaiser)](https://modelviewer.lol/model-viewer?id=82000) + [内瑟斯 (Nasus)](https://modelviewer.lol/model-viewer?id=75000) | `Nasus Spell1` | 高举缠带双爪携黄沙石碑重重砸落。 |
| **`W`** `w` | 流沙漩涡 | `200 / 100 / 85 / 230 ms` | [内瑟斯 (Nasus)](https://modelviewer.lol/model-viewer?id=75000) | `Spell3` | 单掌虚按远方，大地旋转下陷成向心沙漏坑。 |
| **`E`** `e` | 化沙潜流 | `80 / 550 / 70 / 200 ms` | [弗拉基米尔 (Vladimir)](https://modelviewer.lol/model-viewer?id=8000) | `Spell2` | 躯体瞬间散落成一滩隆起的流动沙丘滑过敌阵后重新凝形。 |
| **`R`** `r` | 死寂沙城 | `350 / 150 / 120 / 320 ms` | [内瑟斯 (Nasus)](https://modelviewer.lol/model-viewer?id=75000) | `Spell4` | 仰天张臂体型暴涨三成，滚滚沙墙拔地而起封锁天地。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [内瑟斯 (Nasus)](https://modelviewer.lol/model-viewer?id=75000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-28-mutant_zombie"></a>
#### 28. 变异巨尸（`mutant_zombie`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `坦克·重装`（上路 / 打野） ｜ 骨架 `HUMANOID_BEHEMOTH` ｜ 武器 **裂地巨拳**（`melee`，射程 `2.6` 格）
- **主参考 LoL 英雄**：[亡灵战神 · 赛恩 (Sion)](https://modelviewer.lol/model-viewer?id=14000) [被动死后狂怒复仇、Q蓄力双拳裂地击飞与R蛮牛冲撞]；[腕豪 · 瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) [W/R擒拿活人重摔冲击感]
- **副参考 / 专项补充**：[迷失之牙 · 纳尔 (Gnar)](https://modelviewer.lol/model-viewer?id=150000) [巨兽纳尔拔地掀岩粗犷力量感]
- **`modelviewer.lol` 原皮直达裸链**：赛恩(Sion): https://modelviewer.lol/model-viewer?id=14000 ｜ 瑟提(Sett): https://modelviewer.lol/model-viewer?id=875000 ｜ 纳尔(Gnar): https://modelviewer.lol/model-viewer?id=150000 ｜ 塔姆(Tahm Kench): https://modelviewer.lol/model-viewer?id=223000 ｜ 蒙多医生(Dr. Mundo): https://modelviewer.lol/model-viewer?id=36000
- **MC 骨架与重构动作要点**：夸张倒三角巨型上肢与细腿对比：Q 蓄力双巨臂高举过顶全身青筋颤抖，砸下时地面方块呈波浪逐格弹起；W 右巨掌真实捏住目标模型头顶抡圆投出。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【不死暴君】 | 循环 / `死后持续 4s` | [赛恩 (Sion)](https://modelviewer.lol/model-viewer?id=14000) | `Passive_Rise / Passive_Attack1_2` | 倒地后猛锤地板暴起，左右开弓疯狂乱锤。 |
| `@basic` | 普攻 · 裂地巨拳 | `240/110/130/360 ms` | [赛恩 (Sion)](https://modelviewer.lol/model-viewer?id=14000) | `Attack1 / Attack2 / Crit` | 前摇 `240ms` 蓄势引臂至极值点，`t=240ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `130ms` 解锁移动取消。 |
| **`Q`** `lunge` | 裂地重锤 | `蓄力至多 1350 ms` | [赛恩 (Sion)](https://modelviewer.lol/model-viewer?id=14000) | `Spell1_Charge / Spell1_Hit` | 双巨拳合抱高举蓄势后仰，轰然砸裂大地。 |
| **`W`** `rend` | 活体投掷 | `240 / 700 / 110 / 300 ms` | [瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) + [塔姆 (Tahm Kench)](https://modelviewer.lol/model-viewer?id=223000) | `Sett Spell4 / MegaGnar Spell1` | 单手揪起猎物悬于半空，拧腰像掷铁饼般狠砸向后排。 |
| **`E`** `ironhide` | 狂化震吼 | `160 / 100 / 85 / 240 ms` | [赛恩 (Sion)](https://modelviewer.lol/model-viewer?id=14000) + [蒙多医生 (Dr. Mundo)](https://modelviewer.lol/model-viewer?id=36000) | `Sion Spell2` | 双拳猛擂胸膛震出绿黑气浪。 |
| **`R`** `carrion` | 蛮牛崩冲 | `250 / 2400 / 150 / 380 ms` | [赛恩 (Sion)](https://modelviewer.lol/model-viewer?id=14000) | `Spell4_Run / Spell4_Crash` | 双肩前顶如失控火车头践踏冲锋，撞击瞬间地动山摇。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [赛恩 (Sion)](https://modelviewer.lol/model-viewer?id=14000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-29-zoglin"></a>
#### 29. 僵尸疣猪兽（`zoglin`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `战士·游斗`（上路 / 打野） ｜ 骨架 `QUADRUPED` ｜ 武器 **腐血断牙**（`melee`，射程 `2.4` 格）
- **主参考 LoL 英雄**：[狂厄蔷薇 · 贝蕾亚 (Briar)](https://modelviewer.lol/model-viewer?id=233000) [W开启自我失控疯咬、二段暴击断喉吸血与E蓄力怒吼解除狂暴推墙]；[蛮族之王 · 泰达米尔 (Tryndamere)](https://modelviewer.lol/model-viewer?id=23000) [R无尽怒火锁1血不死死战]
- **副参考 / 专项补充**：[祖安怒兽 · 沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) [四足疯兽扑咬体态]
- **`modelviewer.lol` 原皮直达裸链**：贝蕾亚(Briar): https://modelviewer.lol/model-viewer?id=233000 ｜ 泰达米尔(Tryndamere): https://modelviewer.lol/model-viewer?id=23000 ｜ 沃里克(Warwick): https://modelviewer.lol/model-viewer?id=19000 ｜ 雷恩加尔(Rengar): https://modelviewer.lol/model-viewer?id=107000
- **MC 骨架与重构动作要点**：突显半腐烂粉绿猪头与歪斜巨牙：进入 W【血狂】时猪头疯狂左右甩动口吐血沫，四蹄刨地步频拉满。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【腐血癫狂】 | 循环 / `被动常驻` | [沃里克 (Warwick)](https://modelviewer.lol/model-viewer?id=19000) | `Idle1` | 低头粗重喘息，腐牙滴血颤动。 |
| `@basic` | 普攻 · 腐血断牙 | `140/70/85/215 ms` | [贝蕾亚 (Briar)](https://modelviewer.lol/model-viewer?id=233000) | `Attack1 / Attack2 / Crit` | 前摇 `140ms` 蓄势引臂至极值点，`t=140ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `85ms` 解锁移动取消。 |
| **`Q`** `q` | 碎骨飞扑 | `90 / 220 / 70 / 195 ms` | [贝蕾亚 (Briar)](https://modelviewer.lol/model-viewer?id=233000) + [雷恩加尔 (Rengar)](https://modelviewer.lol/model-viewer?id=107000) | `Briar Spell1` | 四蹄腾空直扑目标肩颈重压撞晕。 |
| **`W`** `w` | 嗜血狂暴 | `60 / 50 / 50 / 150 ms` | [贝蕾亚 (Briar)](https://modelviewer.lol/model-viewer?id=233000) | `Spell2_FrenzyRun / Spell2_Bite` | 红眼暴突高频疯狂啃撕，二段巨颚大张横向扯断咽喉。 |
| **`E`** `e` | 清醒咆哮 | `蓄力至多 800 ms` | [贝蕾亚 (Briar)](https://modelviewer.lol/model-viewer?id=233000) | `Spell3_Charge / Spell3_Scream` | 四蹄死死犁地猛摇头颅挣脱狂意，随后昂首喷出猩红声浪。 |
| **`R`** `r` | 亡骸不灭 | `200 / 350 / 100 / 260 ms` | [泰达米尔 (Tryndamere)](https://modelviewer.lol/model-viewer?id=23000) + [贝蕾亚 (Briar)](https://modelviewer.lol/model-viewer?id=233000) | `Tryndamere Spell4 + Briar Spell4_Impact` | 浑身燃起不灭暗红血焰飞扑落地，3.5s 内通体赤红脉动。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [贝蕾亚 (Briar)](https://modelviewer.lol/model-viewer?id=233000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-30-skeleton_horse_rider"></a>
#### 30. 骷髅马骑兵（`skeleton_horse_rider`）— 一对一｜`A级·深度进化`

- **基础元数据**：定位 `战士·突击`（打野 / 上路） ｜ 骨架 `QUADRUPED_MOUNTED` ｜ 武器 **亡骑长戟**（`melee`，射程 `2.95` 格）
- **主参考 LoL 英雄**：[战争之影 · 赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) [铁骑奔袭、移动零前摇Q回旋斩、W雷环回血、E助跑冲撞与R幽冥铁骑冲阵]
- **副参考 / 专项补充**：[含羞蓓蕾 · 莉莉娅 (Lillia)](https://modelviewer.lol/model-viewer?id=876000) [Q外圈边缘甜点旋戟韵律]
- **`modelviewer.lol` 原皮直达裸链**：赫卡里姆(Hecarim): https://modelviewer.lol/model-viewer?id=120000 ｜ 莉莉娅(Lillia): https://modelviewer.lol/model-viewer?id=876000
- **MC 骨架与重构动作要点**：战马四蹄飞奔循环绝不可因骑手挥戟而停顿！上半身骷髅骑手单手控缰、右手单臂抡转长戟 360 度水平外圈横扫。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【雷蹄驰势】 | 循环 / `被动常驻` | [赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) | `Run_Fast` | 马蹄踏出蓝白电火花，移速越高骑手披风与持戟倾角越低。 |
| `@basic` | 普攻 · 亡骑长戟 | `150/75/85/220 ms` | [赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) | `Attack1 / Attack2 / Crit` | 前摇 `150ms` 蓄势引臂至极值点，`t=150ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `85ms` 解锁移动取消。 |
| **`Q`** `edge` | 回旋骨戟 | `0 / 120 / 40 / 180 ms（移动无前摇）` | [赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) + [莉莉娅 (Lillia)](https://modelviewer.lol/model-viewer?id=876000) | `Hecarim Spell1` | 马步不停，骑手右臂顺势抡出圆月电弧戟光。 |
| **`W`** `scabbard` | 天雷马阵 | `120 / 4000 / 70 / 190 ms` | [赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) | `Spell2` | 战马昂首嘶鸣引雷入体，周身张开蓝色闪电环（致敬原版骷髅陷阱马）。 |
| **`E`** `sidestep` | 毁灭冲锋 | `60 ms 激活（加速 3.5s）` | [赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) | `Spell3_Run / Spell3_Attack` | 战马低头四蹄狂飙，接敌瞬间人立前扑长戟猛顶。 |
| **`R`** `sentence` | 幽冥百骑 | `200 / 500 / 130 / 320 ms` | [赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) | `Spell4` | 两侧浮现透明骷髅战马方阵呼啸碾过敌阵，终点横戟勒马人立。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-31-vindicator"></a>
#### 31. 卫道士（`vindicator`）— 一对一｜`A级·深度进化`

- **基础元数据**：定位 `战士·重装`（上路 / 打野） ｜ 骨架 `HUMANOID` ｜ 武器 **断誓巨斧**（`melee`，射程 `2.55` 格）
- **主参考 LoL 英雄**：[诺克萨斯之手 · 德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) [双手重斧沉稳压迫、Q延迟外圈刮骨回血与R腾空跳劈断头台连斩]
- **副参考 / 专项补充**：[蛮族之王 · 泰达米尔 (Tryndamere)](https://modelviewer.lol/model-viewer?id=23000) [E叫阵威吓]
- **`modelviewer.lol` 原皮直达裸链**：德莱厄斯(Darius): https://modelviewer.lol/model-viewer?id=122000 ｜ 泰达米尔(Tryndamere): https://modelviewer.lol/model-viewer?id=23000
- **MC 骨架与重构动作要点**：告别卫道士把斧头藏在袖子里的原版限制：全程双手亮出雪亮铁巨斧，Q 蓄势 0.55s 旋转大圈划出清晰内外圈光环，R 高高跃起力劈华山！

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【灾厄血怒】 | 循环 / `被动常驻` | [德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) | `Idle1 / Passive_NoxianMight` | 触发血怒时浑身蒸腾暗红杀气，头顶浮现灾厄斧徽。 |
| `@basic` | 普攻 · 断誓巨斧 | `175/85/100/260 ms` | [德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) | `Attack1 / Attack2 / Crit` | 前摇 `175ms` 蓄势引臂至极值点，`t=175ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `100ms` 解锁移动取消。 |
| **`Q`** `q` | 大杀四方 | `550 / 120 / 100 / 260 ms（蓄势期间可移动）` | [德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) | `Spell1` | 边走边侧身拉斧蓄势 0.55s，随后暴烈 360 度旋身甩出宽幅外刃弧。 |
| **`W`** `w` | 裂步震波 | `250 / 100 / 90 / 230 ms` | [德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) | `Spell2` | 单手倒抡巨斧狠砸脚前劈开石缝。 |
| **`E`** `e` | 角斗叫阵 | `280 / 100 / 95 / 240 ms` | [德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) | `Spell3` | 前探巨斧用斧钩将前方敌人一把勾回面前。 |
| **`R`** `r` | 断头誓约 | `380 / 140 / 120 / 300 ms` | [德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) | `Spell4` | 高高腾空双手持斧举过脑后，挟雷霆之势垂直劈裂大地。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [德莱厄斯 (Darius)](https://modelviewer.lol/model-viewer?id=122000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-32-hoglin"></a>
#### 32. 疣猪兽（`hoglin`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `战士·突击`（打野 / 上路） ｜ 骨架 `QUADRUPED` ｜ 武器 **赤铜巨牙**（`melee`，射程 `2.55` 格）
- **主参考 LoL 英雄**：[北地之怒 · 瑟庄妮 (Sejuani)](https://modelviewer.lol/model-viewer?id=113000) [刚鬃野猪厚重冲撞体态]；[炼金术士 · 辛吉德 (Singed)](https://modelviewer.lol/model-viewer?id=27000) [W巨牙过肩大背摔抛物线节奏]；[山隐之焰 · 奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) [R折返二次冲撞开团]
- **副参考 / 专项补充**：[巨魔之王 · 特朗德尔 (Trundle)](https://modelviewer.lol/model-viewer?id=48000) [Q利齿破甲撕咬]
- **`modelviewer.lol` 原皮直达裸链**：瑟庄妮(Sejuani): https://modelviewer.lol/model-viewer?id=113000 ｜ 辛吉德(Singed): https://modelviewer.lol/model-viewer?id=27000 ｜ 奥恩(Ornn): https://modelviewer.lol/model-viewer?id=516000 ｜ 特朗德尔(Trundle): https://modelviewer.lol/model-viewer?id=48000 ｜ 波比(Poppy): https://modelviewer.lol/model-viewer?id=78000
- **MC 骨架与重构动作要点**：重点强化疣猪兽夸张上弯的两根大白獠牙：E 沉首贴地将人卡在獠牙间前推，W 猛然暴烈昂首 85 度把人甩过猪背。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【见隙撕咬】 | 循环 / `被动触发` | [瑟庄妮 (Sejuani)](https://modelviewer.lol/model-viewer?id=113000) | `Attack2` | 侧甩巨首用单侧獠牙狠挑。 |
| `@basic` | 普攻 · 赤铜巨牙 | `160/80/95/240 ms` | [瑟庄妮 (Sejuani)](https://modelviewer.lol/model-viewer?id=113000) | `Attack1 / Attack2 / Crit` | 前摇 `160ms` 蓄势引臂至极值点，`t=160ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `95ms` 解锁移动取消。 |
| **`Q`** `q` | 裂甲交牙 | `200 / 95 / 85 / 220 ms` | [特朗德尔 (Trundle)](https://modelviewer.lol/model-viewer?id=48000) | `Spell1` | 前蹄踏步巨口横向猛咬。 |
| **`W`** `w` | 蛮牙背摔 | `240 / 120 / 95 / 250 ms` | [辛吉德 (Singed)](https://modelviewer.lol/model-viewer?id=27000) | `Spell3` | 颈部深沉至贴地，猛然发力向上向后甩颈将目标抛飞过背。 |
| **`E`** `e` | 顶牛猛冲 | `100 / 380 / 80 / 220 ms` | [瑟庄妮 (Sejuani)](https://modelviewer.lol/model-viewer?id=113000) + [波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) | `Sejuani Spell1` | 四蹄急奔以猪鼻与双牙顶推猎物滑行。 |
| **`R`** `r` | 荒原折返冲 | `450 / 600 / 130 / 320 ms` | [奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) | `Spell4_Headbutt` | 去程刨地犁穿阵线，终点急刹甩尾调头二次顶飞全敌。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [瑟庄妮 (Sejuani)](https://modelviewer.lol/model-viewer?id=113000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-33-piglin_brute"></a>
#### 33. 猪灵蛮兵（`piglin_brute`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `战士·重装`（上路 / 打野） ｜ 骨架 `HUMANOID` ｜ 武器 **堡垒金斧**（`melee`，射程 `2.45` 格）
- **主参考 LoL 英雄**：[狂战士 · 奥拉夫 (Olaf)](https://modelviewer.lol/model-viewer?id=2000) [越残攻速越快、无视控制狂奔与莽夫劈砍]；[荒漠屠夫 · 雷克顿 (Renekton)](https://modelviewer.lol/model-viewer?id=58000) [Q暴怒碎盾横劈]
- **副参考 / 专项补充**：[德玛西亚皇子 · 嘉文四世 (Jarvan IV)](https://modelviewer.lol/model-viewer?id=59000) [W震地十字踏]
- **`modelviewer.lol` 原皮直达裸链**：奥拉夫(Olaf): https://modelviewer.lol/model-viewer?id=2000 ｜ 雷克顿(Renekton): https://modelviewer.lol/model-viewer?id=58000 ｜ 嘉文四世(Jarvan IV): https://modelviewer.lol/model-viewer?id=59000
- **MC 骨架与重构动作要点**：比普通猪灵壮硕威猛、左臂护金甲：进入 70 怒与大招时全身金纹赤红爆亮，顶着控制硬冲。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【碎盾狂怒】 | 循环 / `被动常驻` | [奥拉夫 (Olaf)](https://modelviewer.lol/model-viewer?id=2000) | `Attack1 / Attack_Fast` | 血越少挥金斧频率越急促凶狠。 |
| `@basic` | 普攻 · 堡垒金斧 | `160/80/90/230 ms` | [奥拉夫 (Olaf)](https://modelviewer.lol/model-viewer?id=2000) | `Attack1 / Attack2 / Crit` | 前摇 `160ms` 蓄势引臂至极值点，`t=160ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `90ms` 解锁移动取消。 |
| **`Q`** `axe` | 裂盾金斧 | `200 / 95 / 90 / 235 ms` | [雷克顿 (Renekton)](https://modelviewer.lol/model-viewer?id=58000) | `Spell1 / Spell2` | 单手高举金斧斜劈而下，伴随清脆玻璃碎盾爆响。 |
| **`W`** `stamp` | 震岳踏 | `260 / 100 / 90 / 230 ms` | [嘉文四世 (Jarvan IV)](https://modelviewer.lol/model-viewer?id=59000) | `Spell2` | 右足猛跺震裂十字金纹。 |
| **`E`** `stride` | 无畏突袭 | `60 / 240 / 75 / 200 ms` | [奥拉夫 (Olaf)](https://modelviewer.lol/model-viewer?id=2000) + [雷克顿 (Renekton)](https://modelviewer.lol/model-viewer?id=58000) | `Renekton Spell3` | 金护肩前顶猛冲。 |
| **`R`** `fervor` | 诸神战吼 | `0 / 100 / 60 / 180 ms（可在受控时解控开启）` | [奥拉夫 (Olaf)](https://modelviewer.lol/model-viewer?id=2000) | `Spell4` | 张臂震碎浑身枷锁，赤金光焰冲天而起。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [奥拉夫 (Olaf)](https://modelviewer.lol/model-viewer?id=2000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-34-panda"></a>
#### 34. 熊猫（`panda`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `战士·游斗`（上路 / 辅助） ｜ 骨架 `QUADRUPED_BIPED` ｜ 武器 **太极重掌**（`melee`，射程 `2.3` 格）
- **主参考 LoL 英雄**：[腕豪 · 瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) [左右重拳交替与E蓄意轰拳中轴真实伤害白盾]；[披甲龙龟 · 拉莫斯 (Rammus)](https://modelviewer.lol/model-viewer?id=33000) [Q缩成黑白球蓄力翻滚]；[德玛西亚皇子 · 嘉文四世 (Jarvan IV)](https://modelviewer.lol/model-viewer?id=59000) [R升起竹林困龙擂台]
- **副参考 / 专项补充**：[酒桶 · 古拉加斯 (Gragas)](https://modelviewer.lol/model-viewer?id=79000) [W仰卧憨态嘲讽回盾]
- **`modelviewer.lol` 原皮直达裸链**：瑟提(Sett): https://modelviewer.lol/model-viewer?id=875000 ｜ 拉莫斯(Rammus): https://modelviewer.lol/model-viewer?id=33000 ｜ 嘉文四世(Jarvan IV): https://modelviewer.lol/model-viewer?id=59000 ｜ 古拉加斯(Gragas): https://modelviewer.lol/model-viewer?id=79000
- **MC 骨架与重构动作要点**：结合 MC 熊猫经典的“抱头前滚翻”与“四仰八叉躺平啃竹”动作，与腕豪轰拳蓄势形成极强反差萌与打击张力。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【守柔蓄劲】 | 循环 / `被动常驻` | [瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) | `Attack1_Left / Attack2_Right` | 左摆掌接右重冲拳，满豪劲时全身泛起金白气劲。 |
| `@basic` | 普攻 · 太极重掌 | `155/75/90/225 ms` | [瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) | `Attack1 / Attack2 / Crit` | 前摇 `155ms` 蓄势引臂至极值点，`t=155ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `90ms` 解锁移动取消。 |
| **`Q`** `roll` | 破竹翻滚 | `蓄力至多 1400 ms` | [拉莫斯 (Rammus)](https://modelviewer.lol/model-viewer?id=33000) | `Spell1_Roll / Impact` | 抱头团成黑白圆球高速旋转滚出，撞击瞬间弹起掌击。 |
| **`W`** `nap` | 醉卧乾坤 | `150 / 1500 / 80 / 220 ms` | [古拉加斯 (Gragas)](https://modelviewer.lol/model-viewer?id=79000) | `Spell2` | 四脚朝天悠闲拍肚引敌围攻，结束鲤鱼打挺震地。 |
| **`E`** `sneeze` | 蓄意崩拳 | `340 / 120 / 110 / 280 ms` | [瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) | `Spell2` | 扎马步拧腰收拳蓄满金光，一拳轰出锥形音爆气浪！ |
| **`R`** `grove` | 翠竹擂台 | `300 / 150 / 120 / 300 ms` | [嘉文四世 (Jarvan IV)](https://modelviewer.lol/model-viewer?id=59000) | `Spell4` | 重掌拍地，四周翠竹破土拔节围成武道擂台。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-35-charged_creeper"></a>
#### 35. 闪电苦力怕（`charged_creeper`）— 一对一｜`B级·保留精修`

- **基础元数据**：定位 `战士·重装`（上路 / 打野） ｜ 骨架 `STORM_JUGGERNAUT` ｜ 武器 **狂雷电弧**（`melee`，射程 `2.45` 格）
- **主参考 LoL 英雄**：[不灭狂雷 · 沃利贝尔 (Volibear)](https://modelviewer.lol/model-viewer?id=106000) [四足奔雷冲撞、暴怒撕咬、召雷入盾与天声震落跳大瘫痪防御塔]
- **`modelviewer.lol` 原皮直达裸链**：沃利贝尔(Volibear): https://modelviewer.lol/model-viewer?id=106000
- **MC 骨架与重构动作要点**：无手臂柱躯干外罩高速旋转蓝白高压电弧壳，通过电弧拟态出巨熊扑拍与撕咬利爪剪影，R 跳大体型膨胀 35%。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【狂雷渐起】 | 循环 / `被动常驻` | [沃利贝尔 (Volibear)](https://modelviewer.lol/model-viewer?id=106000) | `Attack1 / Passive_Lightning` | 满层时蓝色高压电壳全亮，每次顶撞迸发链状电弧。 |
| `@basic` | 普攻 · 狂雷电弧 | `165/85/110/250 ms` | [沃利贝尔 (Volibear)](https://modelviewer.lol/model-viewer?id=106000) | `Attack1 / Attack2 / Crit` | 前摇 `165ms` 蓄势引臂至极值点，`t=165ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `110ms` 解锁移动取消。 |
| **`Q`** `thundering_smash` | 奔雷猛撞 | `120 / 80 / 60 / 180 ms` | [沃利贝尔 (Volibear)](https://modelviewer.lol/model-viewer?id=106000) | `Spell1_Run / Spell1_Hit` | 压低躯干四足带电疾奔，接敌猛抬头颅顶飞。 |
| **`W`** `frenzied_maul` | 暴怒电噬 | `180 / 100 / 95 / 240 ms` | [沃利贝尔 (Volibear)](https://modelviewer.lol/model-viewer?id=106000) | `Spell2` | 电壳化为两道交叉雷牙狠咬目标，复咬时炸开深蓝血电。 |
| **`E`** `sky_splitter` | 裂天落雷 | `240 / 120 / 100 / 260 ms` | [沃利贝尔 (Volibear)](https://modelviewer.lol/model-viewer?id=106000) | `Spell3` | 昂首向天充能嘶鸣，引下粗大电柱罩住自身。 |
| **`R`** `stormbringer_leap` | 雷神降临 | `320 / 450 / 150 / 380 ms` | [沃利贝尔 (Volibear)](https://modelviewer.lol/model-viewer?id=106000) | `Spell4` | 挟万钧雷暴高空跨墙重砸大地，震熄防御塔光芒。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [沃利贝尔 (Volibear)](https://modelviewer.lol/model-viewer?id=106000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

### 生态五：重装先锋与守护坦克家族（8 名 —— 防弹城门、反突进结界、双座炮车与声呐树心）

<a id="hero-36-giant"></a>
#### 36. 巨人（`giant`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `坦克·守护`（辅助 / 上路） ｜ 骨架 `HUMANOID_COLOSSUS` ｜ 武器 **磐岩巨掌**（`melee`，射程 `3.15` 格）
- **主参考 LoL 英雄**：[弗雷尔卓德之心 · 布隆 (Braum)](https://modelviewer.lol/model-viewer?id=201000) [W坚不可摧托起巨型防弹岩门移动护友与R轰山裂地]；[山隐之焰 · 奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) [与自造岩石地形碰撞轰碎成破片]
- **副参考 / 专项补充**：[生化魔人 · 扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) [E巨臂将两侧敌人合掌对拍眩晕]；[熔岩巨兽 · 墨菲特 (Malphite)](https://modelviewer.lol/model-viewer?id=54000) [山岳巨躯厚重步态]
- **`modelviewer.lol` 原皮直达裸链**：布隆(Braum): https://modelviewer.lol/model-viewer?id=201000 ｜ 奥恩(Ornn): https://modelviewer.lol/model-viewer?id=516000 ｜ 扎克(Zac): https://modelviewer.lol/model-viewer?id=154000 ｜ 墨菲特(Malphite): https://modelviewer.lol/model-viewer?id=54000 ｜ 瑟提(Sett): https://modelviewer.lol/model-viewer?id=875000 ｜ 加里奥(Galio): https://modelviewer.lol/model-viewer?id=3000
- **MC 骨架与重构动作要点**：体高为常规人形 3 倍以上：步态必须慢频沉重、每一步伴随脚踝微震；W 双手托起真实厚黑曜石城门模型横亘身前。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【参天巨影】 | 循环 / `被动常驻` | [墨菲特 (Malphite)](https://modelviewer.lol/model-viewer?id=54000) | `Idle1 / Walk_Heavy` | 沉稳迈步跨过矮墙，肩背投下厚重阴影光环。 |
| `@basic` | 普攻 · 磐岩巨掌 | `265/120/135/370 ms` | [布隆 (Braum)](https://modelviewer.lol/model-viewer?id=201000) | `Attack1 / Attack2 / Crit` | 前摇 `265ms` 蓄势引臂至极值点，`t=265ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `135ms` 解锁移动取消。 |
| **`Q`** `q` | 踏裂造山 | `360 / 140 / 130 / 360 ms` | [布隆 (Braum)](https://modelviewer.lol/model-viewer?id=201000) + [奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) | `Ornn Spell1 + Braum Attack_Heavy` | 抬巨足踏起石墙，二段抡圆巨拳轰碎石墙飞溅巨砾。 |
| **`W`** `w` | 坚不可摧 | `80 / 3200 / 80 / 240 ms` | [布隆 (Braum)](https://modelviewer.lol/model-viewer?id=201000) | `Spell3_Raise / Spell3_WalkLoop` | 双臂托起巨型黑曜岩盾稳步推进，弹道撞门爆散火星。 |
| **`E`** `e` | 泰坦合拍 | `320 / 120 / 120 / 320 ms` | [瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) + [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Sett Spell3` | 双巨臂左右张开再猛然向胸前合掌一拍。 |
| **`R`** `r` | 群山俯首 | `650 / 180 / 160 / 480 ms` | [布隆 (Braum)](https://modelviewer.lol/model-viewer?id=201000) + [加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) | `Braum Spell4` | 巨躯腾空投下巨影，双足双拳齐砸震裂三圈地环。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [布隆 (Braum)](https://modelviewer.lol/model-viewer?id=201000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-37-iron_golem"></a>
#### 37. 铁傀儡（`iron_golem`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `坦克·守护`（辅助 / 上路） ｜ 骨架 `HUMANOID_HEAVY` ｜ 武器 **锻铁巨腕**（`melee`，射程 `2.9` 格）
- **主参考 LoL 英雄**：[圣锤之毅 · 波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) [W坚定风采金铁结界半空撞停突进]；[正义巨像 · 加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) [R英雄登场超远锁友套盾从天而降]；[蒸汽机器人 · 布里茨 (Blitzcrank)](https://modelviewer.lol/model-viewer?id=53000) [Q双臂高抛上勾拳]
- **副参考 / 专项补充**：[瓦洛兰之盾 · 塔里克 (Taric)](https://modelviewer.lol/model-viewer?id=44000) [脱战递送虞美人守护羁绊]
- **`modelviewer.lol` 原皮直达裸链**：波比(Poppy): https://modelviewer.lol/model-viewer?id=78000 ｜ 加里奥(Galio): https://modelviewer.lol/model-viewer?id=3000 ｜ 布里茨(Blitzcrank): https://modelviewer.lol/model-viewer?id=53000 ｜ 塔里克(Taric): https://modelviewer.lol/model-viewer?id=44000
- **MC 骨架与重构动作要点**：还原 MC 铁傀儡最具灵魂的两个原版动作：待机/赠礼时单手小心翼翼递出红色虞美人小花；Q 技能双长铁臂自下而上猛撩将人高高抛向半空！

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【百炼铁誓】 | 循环 / `被动常驻` | [布里茨 (Blitzcrank)](https://modelviewer.lol/model-viewer?id=53000) + [塔里克 (Taric)](https://modelviewer.lol/model-viewer?id=44000) | `Idle_OfferFlower` | 笨重钢铁身躯温柔伸长右臂递出虞美人，受击表面浮现裂纹。 |
| `@basic` | 普攻 · 锻铁巨腕 | `250/115/130/350 ms` | [波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) | `Attack1 / Attack2 / Crit` | 前摇 `250ms` 蓄势引臂至极值点，`t=250ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `130ms` 解锁移动取消。 |
| **`Q`** `uppercut` | 破空重撩 | `320 / 120 / 120 / 340 ms` | [布里茨 (Blitzcrank)](https://modelviewer.lol/model-viewer?id=53000) | `Spell3` | 双垂地长铁臂触地后猛然向上撩起至头顶。 |
| **`W`** `poppy` | 坚定铁域 | `0 / 2400 / 60 / 180 ms` | [波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) | `Spell2` | 胸膛亮起金铁纹章，脚下撑开金铜圆环结界弹落突进者。 |
| **`E`** `repair` | 重铁肩撞 | `180 / 260 / 95 / 260 ms` | [加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) | `Spell3` | 微退半步沉肩向前猛顶。 |
| **`R`** `watch` | 守护天降 | `750 ms 引导 + 450 ms 飞跃` | [加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) | `Spell4_Charge / Spell4_Land` | 屈膝蓄力冲天而起，如钢铁陨石般轰砸在濒危队友身前。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-38-camel_husk"></a>
#### 38. 骆驼尸壳（`camel_husk`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `坦克·守护`（辅助 / 上路） ｜ 骨架 `QUADRUPED_MOUNTED` ｜ 武器 **荒漠重蹄**（`melee`，射程 `2.8` 格）
- **主参考 LoL 英雄**：[河流之王 · 塔姆 (Tahm Kench)](https://modelviewer.lol/model-viewer?id=223000) [护驾搭载队友移动]；[镕铁少女 · 芮尔 (Rell)](https://modelviewer.lol/model-viewer?id=526000) [重装坐骑腾跃重砸开团]；[北地之怒 · 瑟庄妮 (Sejuani)](https://modelviewer.lol/model-viewer?id=113000) [Q平地蓄势长冲]
- **副参考 / 专项补充**：[牛头酋长 · 阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) [E旋身扬蹄禁锢]
- **`modelviewer.lol` 原皮直达裸链**：塔姆(Tahm Kench): https://modelviewer.lol/model-viewer?id=223000 ｜ 芮尔(Rell): https://modelviewer.lol/model-viewer?id=526000 ｜ 瑟庄妮(Sejuani): https://modelviewer.lol/model-viewer?id=113000 ｜ 阿利斯塔(Alistar): https://modelviewer.lol/model-viewer?id=12000
- **MC 骨架与重构动作要点**：完美兑现 MC 原版骆驼双人鞍座特性：驼背设前后两处骨骼挂点，前鞍为尸壳骑手执矛控缰，后鞍供搭载的友方玩家稳坐并保留上半身全向攻击瞄准姿态；Q 还原原版骆驼蓄力平跳冲刺。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【双峰战鞍】 | 循环 / `乘客至多同乘 4.5s` | [塔姆 (Tahm Kench)](https://modelviewer.lol/model-viewer?id=223000) + [芮尔 (Rell)](https://modelviewer.lol/model-viewer?id=526000) | `Rell Mounted_Run` | 骆驼微屈膝接应队友跃上后鞍，稳健迈开大步。 |
| `@basic` | 普攻 · 荒漠重蹄 | `210/95/110/300 ms` | [塔姆 (Tahm Kench)](https://modelviewer.lol/model-viewer?id=223000) | `Attack1 / Attack2 / Crit` | 前摇 `210ms` 蓄势引臂至极值点，`t=210ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `110ms` 解锁移动取消。 |
| **`Q`** `q` | 平沙长冲 | `160 / 420 / 90 / 260 ms` | [瑟庄妮 (Sejuani)](https://modelviewer.lol/model-viewer?id=113000) | `Spell1` | 还原原版骆驼四腿蹬伸低空长距离平跃滑冲。 |
| **`W`** `w` | 风沙行帐 | `80 / 60 / 60 / 180 ms` | [塔姆 (Tahm Kench)](https://modelviewer.lol/model-viewer?id=223000) | `Spell3` | 甩动驼颈卷起黄沙仙人掌刺旋风护住驼背双人。 |
| **`E`** `e` | 旋身扬蹄 | `300 / 120 / 110 / 300 ms` | [阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) | `Spell1` | 前双蹄人立扬起再重重踏裂沙地。 |
| **`R`** `r` | 王陵沙舟 | `450 / 450 / 140 / 380 ms` | [芮尔 (Rell)](https://modelviewer.lol/model-viewer?id=526000) | `Spell2_CrashDown` | 裹挟金色沙暴飞跃半空，四蹄轰然坠地掀起沙浪。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [塔姆 (Tahm Kench)](https://modelviewer.lol/model-viewer?id=223000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-39-magma_cube"></a>
#### 39. 岩浆怪（`magma_cube`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `坦克·先锋`（打野 / 上路） ｜ 骨架 `ELASTIC_CUBE` ｜ 武器 **熔核重压**（`melee`，射程 `2.3` 格）
- **主参考 LoL 英雄**：[生化魔人 · 扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) [P致死分裂小块爬回重聚、W原地极度压扁超远橡皮筋大跳与R连续三次弹跳震飞]
- **副参考 / 专项补充**：[牛头酋长 · 阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) [Q椭圆重砸眩晕]；[复仇焰魂 · 布兰德 (Brand)](https://modelviewer.lol/model-viewer?id=63000) [熔岩裂脉喷发]
- **`modelviewer.lol` 原皮直达裸链**：扎克(Zac): https://modelviewer.lol/model-viewer?id=154000 ｜ 阿利斯塔(Alistar): https://modelviewer.lol/model-viewer?id=12000 ｜ 布兰德(Brand): https://modelviewer.lol/model-viewer?id=63000
- **MC 骨架与重构动作要点**：Batch 2 标志性 8 片刚性黑曜岩切片手风琴结构：W 按住蓄力时 8 片切片逐帧向下严密压扁露出炽白熔岩内芯，松手瞬间纵向拉长 2.4 倍冲上云霄！

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【熔核裂生】 | 循环 / `分裂重聚 2.5s` | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Passive_Split / Rejoin` | 大方块崩解为三只小号岩浆怪向中心跳聚融合爆火。 |
| `@basic` | 普攻 · 熔核重压 | `210/95/110/300 ms` | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Attack1 / Attack2 / Crit` | 前摇 `210ms` 蓄势引臂至极值点，`t=210ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `110ms` 解锁移动取消。 |
| **`Q`** `splash` | 玄武重砸 | `360 / 120 / 120 / 340 ms` | [阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) | `Spell1` | 8层岩壳向上拉开蓄势，猛然拍合震裂地板。 |
| **`W`** `spring` | 熔岩弹射 | `蓄力至多 1500 ms` | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Spell3_Charge / Spell3_Air / Spell3_Land` | 手风琴岩层压到极扁金光爆闪，松手高抛划过天际重砸火坑。 |
| **`E`** `vent` | 赤流火脉 | `260 / 100 / 95 / 260 ms` | [布兰德 (Brand)](https://modelviewer.lol/model-viewer?id=63000) | `Spell2` | 底层岩缝张开向前喷出翻滚火浪。 |
| **`R`** `caldera` | 熔渊连震 | `250 / 2400 / 130 / 320 ms` | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Spell4_Bounce1_2_3` | 连续三次高弹起与扁平拍地，岩层彻底张开甩洒岩浆。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-40-slime"></a>
#### 40. 史莱姆（`slime`）— 一对一｜`B级·保留精修`

- **基础元数据**：定位 `坦克·守护`（辅助 / 打野 / 上路） ｜ 骨架 `ELASTIC_CUBE` ｜ 武器 **凝胶弹掌**（`melee`，射程 `2.4` 格）
- **主参考 LoL 英雄**：[生化魔人 · 扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) [果冻体积守恒软弹挤压拉伸、拾取组织块与重压聚怪]
- **副参考 / 专项补充**：[爆破鬼才 · 吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) [E地面弹床弹飞单位]
- **`modelviewer.lol` 原皮直达裸链**：扎克(Zac): https://modelviewer.lol/model-viewer?id=154000 ｜ 吉格斯(Ziggs): https://modelviewer.lol/model-viewer?id=115000
- **MC 骨架与重构动作要点**：Batch 2 软胶内外核双层体积守恒动画（Y 压扁则 XZ 鼓胀，内核滞后 2~3 帧果冻回弹）。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【活性凝胶】 | 循环 / `被动触发` | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Idle1 / Pickup` | 半透明外胶层Q弹呼吸晃动。 |
| `@basic` | 普攻 · 凝胶弹掌 | `190/90/105/280 ms` | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Attack1 / Attack2 / Crit` | 前摇 `190ms` 蓄势引臂至极值点，`t=190ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `105ms` 解锁移动取消。 |
| **`Q`** `bank_shot` | 弹性斥掌 | `120 / 80 / 70 / 200 ms` | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Spell1` | 胶体向前猛鼓出巨大胶拳将目标像台球般弹飞。 |
| **`W`** `body_slam` | 粘液重压 | `220 / 350 / 95 / 260 ms` | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Spell2 / Spell3_Short` | 抛物线软跳落地摊成大饼再回缩把人粘向中心。 |
| **`E`** `springboard` | 奇趣弹床 | `140 / 80 / 70 / 200 ms` | [吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) | `Spell2` | 吐出一大片翠绿粘液块在地面鼓成蹦床。 |
| **`R`** `quiver` | 五裂坠击 | `300 / 400 / 130 / 320 ms` | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Spell4` | 膨胀至极限重重砸扁炸飞五颗绿胶球。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [扎克 (Zac)](https://modelviewer.lol/model-viewer?id=154000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-41-ravager"></a>
#### 41. 劫掠兽（`ravager`）— 一对多｜`B级·保留精修`

- **基础元数据**：定位 `坦克·先锋`（打野 / 辅助 / 上路） ｜ 骨架 `QUADRUPED_HEAVY` ｜ 武器 **攻城巨角**（`melee`，射程 `2.9` 格）
- **主参考 LoL 英雄**：[圣锤之毅 · 波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) [E英勇冲锋推行钉墙重晕质感]；[牛头酋长 · 阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) [攻城巨兽体态、Q角挑击飞与W震吼]；[山隐之焰 · 奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) [R幻影双兽对冲合围]
- **`modelviewer.lol` 原皮直达裸链**：波比(Poppy): https://modelviewer.lol/model-viewer?id=78000 ｜ 阿利斯塔(Alistar): https://modelviewer.lol/model-viewer?id=12000 ｜ 奥恩(Ornn): https://modelviewer.lol/model-viewer?id=516000 ｜ 赛恩(Sion): https://modelviewer.lol/model-viewer?id=14000
- **MC 骨架与重构动作要点**：Batch 2 重型四足攻城兽骨骼：保留原版劫掠兽标志性伸长粗颈重咬与被格挡震晕晃头质感。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【摧城冲势】 | 循环 / `被动常驻` | [阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) | `Run_Fast` | 满势时双角泛起铁灰冲击波，鼻喷白气重踏奔跑。 |
| `@basic` | 普攻 · 攻城巨角 | `220/100/115/320 ms` | [波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) | `Attack1 / Attack2 / Crit` | 前摇 `220ms` 蓄势引臂至极值点，`t=220ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `115ms` 解锁移动取消。 |
| **`Q`** `uppercut` | 崩山角挑 | `340 / 120 / 120 / 340 ms` | [阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) | `Spell1` | 粗颈压低至地面再暴烈上顶。 |
| **`W`** `poppy` | 灾厄震咆 | `320 / 110 / 100 / 280 ms` | [阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) | `Spell3 / Roar` | 前躯微立张开巨口横向震出声浪环。 |
| **`E`** `repair` | 钉墙猛冲 | `100 / 420 / 95 / 260 ms` | [波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) | `Spell3` | 铁鞍前倾双角锁死目标狠狠怼上石壁。 |
| **`R`** `watch` | 双兽合围 | `450 / 500 / 140 / 360 ms` | [奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) + [赛恩 (Sion)](https://modelviewer.lol/model-viewer?id=14000) | `Ornn Spell4` | 铁角低鸣唤出幻兽左右夹击轰然对撞。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [波比 (Poppy)](https://modelviewer.lol/model-viewer?id=78000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-42-warden"></a>
#### 42. 坚守者（`warden`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `坦克·先锋`（上路 / 打野 / 辅助） ｜ 骨架 `HUMANOID_BEHEMOTH` ｜ 武器 **幽匿重爪**（`melee`，射程 `2.85` 格）
- **主参考 LoL 英雄**：[虚空遁地兽 · 雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) [隔墙地听声波涟漪感知]；[扭曲树精 · 茂凯 (Maokai)](https://modelviewer.lol/model-viewer?id=57000) [厚重巨爪压迫步态]；[虚空之眼 · 维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) [R胸腔裂开轰出穿墙音爆光柱]
- **副参考 / 专项补充**：[牛头酋长 · 阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) [Q双掌撼地]；[诺克萨斯统领 · 斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) [E循声索命回扯]
- **`modelviewer.lol` 原皮直达裸链**：雷克塞(Rek'Sai): https://modelviewer.lol/model-viewer?id=421000 ｜ 茂凯(Maokai): https://modelviewer.lol/model-viewer?id=57000 ｜ 维克兹(Vel'Koz): https://modelviewer.lol/model-viewer?id=161000 ｜ 阿利斯塔(Alistar): https://modelviewer.lol/model-viewer?id=12000 ｜ 斯维因(Swain): https://modelviewer.lol/model-viewer?id=50000 ｜ 瑟提(Sett): https://modelviewer.lol/model-viewer?id=875000
- **MC 骨架与重构动作要点**：重点制作头部两侧发光幽匿触角的颤动反馈（周围声纹越多颤动越剧烈、胸口灵魂核心心跳越快），R 胸口肋骨向两侧豁然裂开喷射音爆环！

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【深暗回响】 | 循环 / `被动常驻` | [茂凯 (Maokai)](https://modelviewer.lol/model-viewer?id=57000) + [雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) | `Idle_Listen` | 微侧盲首倾听，两侧幽蓝触角随敌方脚步发光颤抖。 |
| `@basic` | 普攻 · 幽匿重爪 | `240/110/125/340 ms` | [雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) | `Attack1 / Attack2 / Crit` | 前摇 `240ms` 蓄势引臂至极值点，`t=240ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `125ms` 解锁移动取消。 |
| **`Q`** `tap` | 撼地盲叩 | `420 / 130 / 130 / 350 ms` | [阿利斯塔 (Alistar)](https://modelviewer.lol/model-viewer?id=12000) | `Spell1` | 高举双粗臂狠砸地板震起幽蓝菌脉。 |
| **`W`** `listen` | 幽匿听井 | `220 / 1000 / 95 / 260 ms` | [茂凯 (Maokai)](https://modelviewer.lol/model-viewer?id=57000) | `Spell3` | 单爪按地将幽匿声脉传向远端。 |
| **`E`** `pursue` | 循声索命 | `200 / 110 / 95 / 240 ms` | [斯维因 (Swain)](https://modelviewer.lol/model-viewer?id=50000) | `Spell3_Pull` | 探身怒抓虚空用音波把猎物扯回面前。 |
| **`R`** `sonic` | 深暗音爆 | `850 / 180 / 160 / 420 ms` | [维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) + [瑟提 (Sett)](https://modelviewer.lol/model-viewer?id=875000) | `Sett Spell2 + VelKoz Spell4` | 双臂向两侧猛扯开胸腔灵魂炉，轰出多重青蓝音爆圆环洞穿厚墙！ |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-43-creaking"></a>
#### 43. 嘎枝（`creaking`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `坦克·突击`（打野 / 上路） ｜ 骨架 `HUMANOID_ASYMMETRIC` ｜ 武器 **枯木钩爪**（`melee`，射程 `2.65` 格）
- **主参考 LoL 英雄**：[远古恐惧 · 费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) [不对称枯木偶诡异僵直抽搐步态]；[魔蛇之拥 · 卡西奥佩娅 (Cassiopeia)](https://modelviewer.lol/model-viewer?id=69000) [R正视与背对双向视线判定张力]；[扭曲树精 · 茂凯 (Maokai)](https://modelviewer.lol/model-viewer?id=57000) [Q地根穿刺与树皮质感]
- **`modelviewer.lol` 原皮直达裸链**：费德提克(Fiddlesticks): https://modelviewer.lol/model-viewer?id=9000 ｜ 卡西奥佩娅(Cassiopeia): https://modelviewer.lol/model-viewer?id=69000 ｜ 茂凯(Maokai): https://modelviewer.lol/model-viewer?id=57000 ｜ 魔腾(Nocturne): https://modelviewer.lol/model-viewer?id=56000
- **MC 骨架与重构动作要点**：保持三眼不对称歪头枯枝造型：被敌人直视时待机动画可插入微顿木雕僵立帧，阵亡触发树心重组时散落为橙色树脂木屑飞回树心。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【嘎枝之心】 | 循环 / `树心拥有 3 点结构生命` | [费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) | `Idle_Effigy / Death_Reassemble` | 阵亡散为满地枯木与树脂粒飞向树心拔地重组。 |
| `@basic` | 普攻 · 枯木钩爪 | `210/95/110/300 ms` | [费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) | `Attack1 / Attack2 / Crit` | 前摇 `210ms` 蓄势引臂至极值点，`t=210ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `110ms` 解锁移动取消。 |
| **`Q`** `q` | 盲区盘根 | `250 / 110 / 110 / 320 ms` | [茂凯 (Maokai)](https://modelviewer.lol/model-viewer?id=57000) | `Spell1` | 右长爪插入泥土向前突起一排尖锐枯根。 |
| **`W`** `w` | 树脂坚壳 | `140 / 100 / 90 / 260 ms` | [茂凯 (Maokai)](https://modelviewer.lol/model-viewer?id=57000) | `Passive_Heal` | 树干渗出明亮橙色树脂硬化表皮。 |
| **`E`** `e` | 枯木突袭 | `140 / 360 / 90 / 260 ms` | [茂凯 (Maokai)](https://modelviewer.lol/model-viewer?id=57000) | `Spell2` | 四肢诡异扭曲贴地疾窜至猎物身后猛然立起。 |
| **`R`** `r` | 苍白林魇 | `580 / 180 / 150 / 460 ms` | [卡西奥佩娅 (Cassiopeia)](https://modelviewer.lol/model-viewer?id=69000) + [魔腾 (Nocturne)](https://modelviewer.lol/model-viewer?id=56000) | `Cassiopeia Spell4` | 颈部诡异咔咔旋转 180 度张开枯枝双臂迸发橙光梦魇。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [费德提克 (Fiddlesticks)](https://modelviewer.lol/model-viewer?id=9000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

### 生态六 & 七：控场开团、地脉游走与炼金黑市辅助家族（9 名 —— 零自动锁残血套盾模板）

<a id="hero-44-shulker"></a>
#### 44. 潜影贝（`shulker`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `辅助·控场`（中路 / 辅助） ｜ 骨架 `ELASTIC_CUBE` ｜ 武器 **潜影核芯**（`ranged`，射程 `6.5` 格）
- **主参考 LoL 英雄**：[发条魔灵 · 奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) [离体魔偶球体指挥Q/W/E/R全套双焦点操控节奏]；[魂锁典狱长 · 锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) [E空间盒点击折跃救人]
- **副参考 / 专项补充**：[唤潮鲛姬 · 娜美 (Nami)](https://modelviewer.lol/model-viewer?id=267000) [W反重力水泡垂直失重升空感]；[披甲龙龟 · 拉莫斯 (Rammus)](https://modelviewer.lol/model-viewer?id=33000) [本体原地闭壳防御]
- **`modelviewer.lol` 原皮直达裸链**：奥莉安娜(Orianna): https://modelviewer.lol/model-viewer?id=61000 ｜ 锤石(Thresh): https://modelviewer.lol/model-viewer?id=412000 ｜ 娜美(Nami): https://modelviewer.lol/model-viewer?id=267000 ｜ 拉莫斯(Rammus): https://modelviewer.lol/model-viewer?id=33000
- **MC 骨架与重构动作要点**：Batch 2 精密上下紫壳旋转升降机关：本体开壳露黄色小内芯指挥远端悬浮旋转的紫晶子壳核；W 触发时敌人呈原版潜影漂浮术双脚离地直直飘起。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【次元壳核】 | 循环 / `被动常驻` | [奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) + [拉莫斯 (Rammus)](https://modelviewer.lol/model-viewer?id=33000) | `Orianna Idle_Ball` | 上壳螺旋升起半格露出内芯眨眼，静止时严丝合缝闭壳。 |
| `@basic` | 普攻 · 潜影核芯 | `150/70/85/220 ms` | [奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) | `Attack1 / Attack2 / Crit` | 前摇 `150ms` 蓄势引臂至极值点，`t=150ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `85ms` 解锁移动取消。 |
| **`Q`** `q` | 指令：追踪弹 | `120 / 240 / 70 / 190 ms` | [奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) | `Spell1` | 上壳旋开一圈挥出空间波，远端子壳平移并吐出直角拐弯白弹。 |
| **`W`** `w` | 指令：失重场 | `150 / 400 / 80 / 210 ms` | [奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) + [娜美 (Nami)](https://modelviewer.lol/model-viewer?id=267000) | `Orianna Spell2 + Nami Spell1` | 子壳核上下两半猛然张开迸发紫晶光柱托起敌群。 |
| **`E`** `e` | 指令：折跃盒 | `100 / 180 / 60 / 180 ms` | [奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) + [锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) | `Orianna Spell3 + Thresh Spell2` | 子壳罩住队友，点击瞬间合盒化紫光闪回本体旁开盒放出。 |
| **`R`** `r` | 指令：空间折叠 | `550 / 150 / 120 / 300 ms` | [奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) | `Spell4` | 子壳高速自转张开十字黑紫裂缝，瞬间向心坍缩吸拢全敌。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-45-zombie_nautilus"></a>
#### 45. 僵尸鹦鹉螺（`zombie_nautilus`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `辅助·开团`（辅助 / 打野） ｜ 骨架 `HOVER` ｜ 武器 **深海锈锚**（`melee`，射程 `2.5` 格）
- **主参考 LoL 英雄**：[深海泰坦 · 诺提勒斯 (Nautilus)](https://modelviewer.lol/model-viewer?id=111000) [被动平A定身、Q勾人/勾墙双用锚、E三环暗流与R深海追踪冲击水柱]；[披甲龙龟 · 拉莫斯 (Rammus)](https://modelviewer.lol/model-viewer?id=33000) [W缩入黄金比例鹦鹉螺壳高速旋转冲撞]
- **`modelviewer.lol` 原皮直达裸链**：诺提勒斯(Nautilus): https://modelviewer.lol/model-viewer?id=111000 ｜ 拉莫斯(Rammus): https://modelviewer.lol/model-viewer?id=33000
- **MC 骨架与重构动作要点**：充分运用鹦鹉螺绝美的斐波那契螺旋外壳与腐烂触须：平时触须抓握沉重铁锚悬浮，W 触须全部缩进螺壳内、整只大螺壳立起高速车轮滚撞！

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【镇海重锚】 | 循环 / `被动触发` | [诺提勒斯 (Nautilus)](https://modelviewer.lol/model-viewer?id=111000) | `Passive_Attack` | 触须抡起锈锚当头重砸钉死目标。 |
| `@basic` | 普攻 · 深海锈锚 | `210/95/110/300 ms` | [诺提勒斯 (Nautilus)](https://modelviewer.lol/model-viewer?id=111000) | `Attack1 / Attack2 / Crit` | 前摇 `210ms` 蓄势引臂至极值点，`t=210ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `110ms` 解锁移动取消。 |
| **`Q`** `q` | 疏通钩锚 | `200 / 250 / 90 / 240 ms` | [诺提勒斯 (Nautilus)](https://modelviewer.lol/model-viewer?id=111000) | `Spell1` | 螺旋壳后仰蓄势，触须猛甩出带链铁锚飞速收索。 |
| **`W`** `w` | 旋壳碾压 | `100 / 1800 / 80 / 220 ms` | [拉莫斯 (Rammus)](https://modelviewer.lol/model-viewer?id=33000) + [诺提勒斯 (Nautilus)](https://modelviewer.lol/model-viewer?id=111000) | `Rammus Spell1_Roll` | 触须缩回壳口，整具黄金螺旋壳竖起劈波斩浪高速滚撞。 |
| **`E`** `e` | 暗流涌动 | `180 / 600 / 85 / 220 ms` | [诺提勒斯 (Nautilus)](https://modelviewer.lol/model-viewer?id=111000) | `Spell3` | 螺壳向下一沉挤压水面，三圈高压水柱逐层炸起。 |
| **`R`** `r` | 深海潜流 | `320 ms 发射（地底追踪水脉）` | [诺提勒斯 (Nautilus)](https://modelviewer.lol/model-viewer?id=111000) | `Spell4` | 铁锚重重砸入海底，间歇泉水柱一路破土追踪轰飞后排！ |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [诺提勒斯 (Nautilus)](https://modelviewer.lol/model-viewer?id=111000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-46-drowned"></a>
#### 46. 溺尸（`drowned`）— 一对一｜`S级·彻底重塑`

- **基础元数据**：定位 `辅助·刺客`（辅助 / 打野 / 中路） ｜ 骨架 `HUMANOID` ｜ 武器 **海藻三叉戟**（`melee`，射程 `2.6` 格）
- **主参考 LoL 英雄**：[血港鬼影 · 派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) [潜泳灰血再生、蓄力鱼叉勾拉、魅影残影回撞眩晕与涌泉之恨十字跃斩分钱]
- **副参考 / 专项补充**：[潮汐海灵 · 菲兹 (Fizz)](https://modelviewer.lol/model-viewer?id=105000) [三叉戟穿刺挥舞细节]
- **`modelviewer.lol` 原皮直达裸链**：派克(Pyke): https://modelviewer.lol/model-viewer?id=555000 ｜ 菲兹(Fizz): https://modelviewer.lol/model-viewer?id=105000
- **MC 骨架与重构动作要点**：右手反握发光海晶三叉戟：W 潜潮时整个人半沉入脚下翻涌水花呈蛙泳/潜行低姿，R 高高跃上雷云投下十字引雷戟。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【溺水之幸】 | 循环 / `被动常驻` | [派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) | `Idle1 / Passive_Heal` | 浑身滴落水珠与荧光海藻，潜影时蓝绿水雾裹身回血。 |
| `@basic` | 普攻 · 海藻三叉戟 | `145/70/85/215 ms` | [派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) | `Attack1 / Attack2 / Crit` | 前摇 `145ms` 蓄势引臂至极值点，`t=145ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `85ms` 解锁移动取消。 |
| **`Q`** `tines` | 夺命三叉戟 | `秒按 180 ms / 蓄力至多 1200 ms` | [派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) | `Spell1_Charge / Spell1_Throw` | 单手高举三叉戟蓄力发光，掷出命中后猛拽海藻绳索。 |
| **`W`** `riptide` | 潜潮鬼泳 | `60 / 3500 / 50 / 150 ms` | [派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) | `Spell2_SwimLoop` | 半身潜入蓝色潮水波纹中高速滑游。 |
| **`E`** `shore` | 激流魅影 | `60 / 260 / 70 / 195 ms` | [派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) | `Spell3` | 旋戟鱼雷突进，背后海蓝残影追回撞晕追兵。 |
| **`R`** `surge` | 怒海断魂 | `420 / 150 / 110 / 280 ms` | [派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) | `Spell4` | 腾空跃入乌云倒悬劈落雷电三叉戟，地面炸开深蓝 X 水柱！ |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [派克 (Pyke)](https://modelviewer.lol/model-viewer?id=555000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-47-elder_guardian"></a>
#### 47. 远古守卫者（`elder_guardian`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `辅助·控场`（辅助 / 上路） ｜ 骨架 `HOVER` ｜ 武器 **古神独眼**（`ranged`，射程 `6.4` 格）
- **主参考 LoL 英雄**：[虚空之眼 · 维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) [Q古神威压疲劳死光]；[牧魂人 · 约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) [W升起方形海底神殿石墙]；[发条魔灵 · 奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) [R沧溟漩眼三轮向心拖拽]
- **副参考 / 专项补充**：[时光守护者 · 基兰 (Zilean)](https://modelviewer.lol/model-viewer?id=26000) [E深海高压时间凝滞力场感]
- **`modelviewer.lol` 原皮直达裸链**：维克兹(Vel'Koz): https://modelviewer.lol/model-viewer?id=161000 ｜ 约里克(Yorick): https://modelviewer.lol/model-viewer?id=83000 ｜ 奥莉安娜(Orianna): https://modelviewer.lol/model-viewer?id=61000 ｜ 基兰(Zilean): https://modelviewer.lol/model-viewer?id=26000 ｜ 奥瑞利安·索尔(Aurelion Sol): https://modelviewer.lol/model-viewer?id=136000 ｜ 卡尔玛(Karma): https://modelviewer.lol/model-viewer?id=43000
- **MC 骨架与重构动作要点**：苍白灰紫巨型鱼躯配 12 根深蓝长刺：触发被动【挖掘疲劳】时在受击玩家画面前方浮现原版半透明远古守卫者鬼影掠过特效。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【挖掘疲劳】 | 循环 / `被动常驻` | [奥瑞利安·索尔 (Aurelion Sol)](https://modelviewer.lol/model-viewer?id=136000) | `Idle_Majestic` | 巨尾庄严慢摆，受击时 12 根深海棘刺骤然外刺反击。 |
| `@basic` | 普攻 · 古神独眼 | `180/85/100/260 ms` | [维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) | `Attack1 / Attack2 / Crit` | 前摇 `180ms` 蓄势引臂至极值点，`t=180ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `100ms` 解锁移动取消。 |
| **`Q`** `ray` | 疲劳死光 | `420 / 120 / 110 / 280 ms` | [维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) | `Spell1 / Spell2` | 紫白独眼骤缩蓄能，轰出扇尾爆裂死光。 |
| **`W`** `reef` | 神殿礁牢 | `300 / 100 / 95 / 260 ms` | [约里克 (Yorick)](https://modelviewer.lol/model-viewer?id=83000) | `Spell2` | 机身昂起尾鳍重拍，海底升起四面海晶石砖断垣。 |
| **`E`** `warding_tide` | 深渊凝滞 | `150 / 3000 / 80 / 220 ms` | [基兰 (Zilean)](https://modelviewer.lol/model-viewer?id=26000) + [卡尔玛 (Karma)](https://modelviewer.lol/model-viewer?id=43000) | `Karma Spell3` | 12 刺水平张开旋转，降下幽暗深海水泡慢动作结界。 |
| **`R`** `sanctum` | 沧溟漩眼 | `500 / 2200 / 130 / 340 ms` | [奥莉安娜 (Orianna)](https://modelviewer.lol/model-viewer?id=61000) | `Spell4` | 独眼绽放古神符文，远端深海漩涡三度旋转坍缩。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [维克兹 (Vel'Koz)](https://modelviewer.lol/model-viewer?id=161000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-48-silverfish"></a>
#### 48. 蠹虫（`silverfish`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `辅助·地脉`（辅助 / 打野） ｜ 骨架 `ARTHROPOD` ｜ 武器 **蛀石口器**（`melee`，射程 `2.05` 格）
- **主参考 LoL 英雄**：[虚空遁地兽 · 雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) [潜地露背鳍游走、隔墙地听、破土顶飞与挖掘双向隧道]；[星界游神 · 巴德 (Bard)](https://modelviewer.lol/model-viewer?id=432000) [W凿穿厚墙供全队穿梭的神奇旅程通道]
- **副参考 / 专项补充**：[岩雀 · 塔莉垭 (Taliyah)](https://modelviewer.lol/model-viewer?id=163000) [E蛀空石板塌方与R地脉裂谷]
- **`modelviewer.lol` 原皮直达裸链**：雷克塞(Rek'Sai): https://modelviewer.lol/model-viewer?id=421000 ｜ 巴德(Bard): https://modelviewer.lol/model-viewer?id=432000 ｜ 塔莉垭(Taliyah): https://modelviewer.lol/model-viewer?id=163000
- **MC 骨架与重构动作要点**：多节银灰毛簇虫躯：潜地态整个虫身没入石砖，仅留一排银色尾毛背刺贴地高速游动；凿穿厚墙时在墙体两端生成带裂纹石砖框的蛀洞传送门。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【潜石地听】 | 循环 / `双姿态常驻` | [雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) | `Burrow_In / Burrow_Run / Unburrow` | 头朝下一头扎进石砖，仅露银色背毛贴地疾滑。 |
| `@basic` | 普攻 · 蛀石口器 | `125/60/75/195 ms` | [雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) | `Attack1 / Attack2 / Crit` | 前摇 `125ms` 蓄势引臂至极值点，`t=125ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `75ms` 解锁移动取消。 |
| **`Q`** `gnaw` | 破土碎颚 | `潜地 140 ms / 破土 180 ms` | [雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) | `Burrow_Spell1 / Unburrow_Knockup` | 从猎物脚下石砖轰然钻出拱飞敌人并张颚咬合。 |
| **`W`** `sidetrack` | 蛀石暗道 | `160 / 300 / 70 / 200 ms` | [雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) + [巴德 (Bard)](https://modelviewer.lol/model-viewer?id=432000) | `RekSai Burrow_Spell3 + Bard Spell3` | 高速旋转虫躯钻穿整堵厚石墙，两端开启银灰石洞门。 |
| **`E`** `masonry` | 蛀空塌方 | `200 / 350 / 85 / 220 ms` | [塔莉垭 (Taliyah)](https://modelviewer.lol/model-viewer?id=163000) | `Spell2 / Spell3` | 尾节急拍地面，远端石砖向下塌陷碎裂。 |
| **`R`** `fault` | 地脉崩裂 | `400 / 160 / 120 / 300 ms` | [塔莉垭 (Taliyah)](https://modelviewer.lol/model-viewer?id=163000) + [雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) | `RekSai Spell4 + Taliyah Spell4` | 潜入地底拉出碎石尾迹直冲猎物脚下引爆紫银奥术塌方！ |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [雷克塞 (Rek'Sai)](https://modelviewer.lol/model-viewer?id=421000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-49-bee"></a>
#### 49. 蜜蜂（`bee`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `辅助·游走`（辅助 / 中路） ｜ 骨架 `WINGED_TINY` ｜ 武器 **金蜜飞针**（`ranged`，射程 `6.5` 格）
- **主参考 LoL 英雄**：[星界游神 · 巴德 (Bard)](https://modelviewer.lol/model-viewer?id=432000) [全图采集野花加速成长、Q二段连人/钉墙眩晕与W渐熟圣坛]；[炼金男爵 · 烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) [R宽幅致幻花粉巨浪令敌军失控狂乱互殴]
- **副参考 / 专项补充**：[魔法猫咪 · 悠米 (Yuumi)](https://modelviewer.lol/model-viewer?id=350000) [轻巧悬停摆尾体态]；[明烛 · 米利欧 (Milio)](https://modelviewer.lol/model-viewer?id=902000) [E传粉附魔友军普攻]
- **`modelviewer.lol` 原皮直达裸链**：巴德(Bard): https://modelviewer.lol/model-viewer?id=432000 ｜ 烈娜塔(Renata Glasc): https://modelviewer.lol/model-viewer?id=888000 ｜ 悠米(Yuumi): https://modelviewer.lol/model-viewer?id=350000 ｜ 米利欧(Milio): https://modelviewer.lol/model-viewer?id=902000 ｜ 洛(Rakan): https://modelviewer.lol/model-viewer?id=497000
- **MC 骨架与重构动作要点**：圆润毛茸茸方块蜂身配高频半透明小薄翼：采蜜时腹部沾满金黄花粉颗粒，大招双翼高频扇动推出铺天盖地的金色蜂云巨浪。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【百花寻蜜】 | 循环 / `野花每 25s 刷新` | [巴德 (Bard)](https://modelviewer.lol/model-viewer?id=432000) + [悠米 (Yuumi)](https://modelviewer.lol/model-viewer?id=350000) | `Yuumi Run_Fast` | 采花瞬间欢快打转一圈，拖出金色花粉流光。 |
| `@basic` | 普攻 · 金蜜飞针 | `135/65/80/200 ms` | [巴德 (Bard)](https://modelviewer.lol/model-viewer?id=432000) | `Attack1 / Attack2 / Crit` | 前摇 `135ms` 蓄势引臂至极值点，`t=135ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `80ms` 解锁移动取消。 |
| **`Q`** `dust` | 连环蜜刺 | `160 / 90 / 80 / 210 ms` | [巴德 (Bard)](https://modelviewer.lol/model-viewer?id=432000) | `Spell1` | 蜂腹前倾弹出金针，二段拉出琥珀蜜丝钉死墙面。 |
| **`W`** `wingbeat` | 酿蜜蜂巢 | `120 / 80 / 60 / 180 ms` | [巴德 (Bard)](https://modelviewer.lol/model-viewer?id=432000) | `Spell2` | 吐出六边形蜂蜡格落地生长至满溢滴金蜜。 |
| **`E`** `flower` | 花风传粉 | `80 / 220 / 65 / 180 ms` | [洛 (Rakan)](https://modelviewer.lol/model-viewer?id=497000) + [米利欧 (Milio)](https://modelviewer.lol/model-viewer?id=902000) | `Rakan Spell3` | 划出金色小圆弧飞掠队友肩头洒下护盾花粉。 |
| **`R`** `sting` | 狂乱花粉 | `420 / 180 / 130 / 320 ms` | [烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) | `Spell4` | 悬浮蓄力双翼高速震颤，推出遮天蔽日的金紫致幻蜂群浪潮！ |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [巴德 (Bard)](https://modelviewer.lol/model-viewer?id=432000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-50-witch"></a>
#### 50. 女巫（`witch`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `辅助·炼金`（辅助 / 中路） ｜ 骨架 `HUMANOID` ｜ 武器 **蒸馏魔杖**（`ranged`，射程 `7.0` 格）
- **主参考 LoL 英雄**：[异画师 · 彗 (Hwei)](https://modelviewer.lol/model-viewer?id=910000) [多元素技能组合反应节奏]；[爆破鬼才 · 吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) [从宽袖中抡臂抛掷圆底烧瓶]；[炼金男爵 · 烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) [R架设炼金沸腾大坩埚]
- **副参考 / 专项补充**：[卡牌大师 · 崔斯特 (Twisted Fate)](https://modelviewer.lol/model-viewer?id=4000) [指尖切瓶手势]
- **`modelviewer.lol` 原皮直达裸链**：彗(Hwei): https://modelviewer.lol/model-viewer?id=910000 ｜ 吉格斯(Ziggs): https://modelviewer.lol/model-viewer?id=115000 ｜ 烈娜塔(Renata Glasc): https://modelviewer.lol/model-viewer?id=888000 ｜ 崔斯特(Twisted Fate): https://modelviewer.lol/model-viewer?id=4000 ｜ 娜美(Nami): https://modelviewer.lol/model-viewer?id=267000
- **MC 骨架与重构动作要点**：打破原版女巫双手揣在袖子里的限制：施法时双手从紫袍袖口抽出握持青/蓝/红三色发光圆底烧瓶高抛，大招在地面立起冒紫泡的黑铁炼金锅。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【元素炼成】 | 循环 / `三种双药反应` | [彗 (Hwei)](https://modelviewer.lol/model-viewer?id=910000) | `Idle1 / Mix` | 高帽微歪低笑，腰间三色药瓶随移动叮当摇晃发光。 |
| `@basic` | 普攻 · 蒸馏魔杖 | `150/70/85/220 ms` | [彗 (Hwei)](https://modelviewer.lol/model-viewer?id=910000) | `Attack1 / Attack2 / Crit` | 前摇 `150ms` 蓄势引臂至极值点，`t=150ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `85ms` 解锁移动取消。 |
| **`Q`** `q` | 腐蚀毒瓶 | `180 / 95 / 85 / 220 ms` | [吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) | `Spell1` | 右手抡抛青绿烧瓶。 |
| **`W`** `w` | 凝霜冰瓶 | `180 / 95 / 85 / 220 ms` | [吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) | `Spell3` | 左手侧甩冰蓝菱形瓶。 |
| **`E`** `e` | 蔷薇甘露 | `180 / 95 / 85 / 220 ms` | [娜美 (Nami)](https://modelviewer.lol/model-viewer?id=267000) + [吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) | `Nami Spell2` | 高举绯红烧瓶优雅泼洒生机雾露。 |
| **`R`** `r` | 巫毒坩埚 | `320 / 4000 / 120 / 300 ms` | [烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) | `Spell3 / Spell4` | 魔杖画圆召出沸腾黑锅，狂笑搅动满锅三色炼金蒸汽。 |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [彗 (Hwei)](https://modelviewer.lol/model-viewer?id=910000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-51-zombie_villager"></a>
#### 51. 僵尸村民（`zombie_villager`）— 一对多｜`S级·彻底重塑`

- **基础元数据**：定位 `辅助·战略`（辅助 / 中路） ｜ 骨架 `HUMANOID` ｜ 武器 **翡翠天平**（`ranged`，射程 `6.6` 格）
- **主参考 LoL 英雄**：[炼金男爵 · 烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) [W及时救难金苹果尸化回光砍人复活与奸商气质]；[山隐之焰 · 奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) [被动局内为队友传说成装打铁升级大师词条]
- **副参考 / 专项补充**：[时光守护者 · 基兰 (Zilean)](https://modelviewer.lol/model-viewer?id=26000) [关键帧逆天改命手势]；[瓦洛兰之盾 · 塔里克 (Taric)](https://modelviewer.lol/model-viewer?id=44000) [R敲响村庄黄金大钟声波显形]
- **`modelviewer.lol` 原皮直达裸链**：烈娜塔(Renata Glasc): https://modelviewer.lol/model-viewer?id=888000 ｜ 奥恩(Ornn): https://modelviewer.lol/model-viewer?id=516000 ｜ 基兰(Zilean): https://modelviewer.lol/model-viewer?id=26000 ｜ 塔里克(Taric): https://modelviewer.lol/model-viewer?id=44000 ｜ 吉格斯(Ziggs): https://modelviewer.lol/model-viewer?id=115000 ｜ 卡尔玛(Karma): https://modelviewer.lol/model-viewer?id=43000 ｜ 加里奥(Galio): https://modelviewer.lol/model-viewer?id=3000
- **MC 骨架与重构动作要点**：还原 MC 原版三大经典梗：Q 掷灰色虚弱喷溅瓶、W 抛出金光闪闪的金苹果（队友进入尸化回光时浑身剧烈抖动冒红圈粒子，复活瞬间炸响经典的治愈僵尸村民雷鸣音效！）、R 架起真实村庄黄金钟猛敲！

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【黑市商契】 | 循环 / `每 5 枚绿宝石升级 1 件友军装备` | [奥恩 (Ornn)](https://modelviewer.lol/model-viewer?id=516000) + [烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) | `Ornn Passive_Forge` | 双手搓动发光绿宝石对着队友装备敲下附魔金印。 |
| `@basic` | 普攻 · 翡翠天平 | `155/75/90/225 ms` | [烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) | `Attack1 / Attack2 / Crit` | 前摇 `155ms` 蓄势引臂至极值点，`t=155ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `90ms` 解锁移动取消。 |
| **`Q`** `q` | 虚弱药剂 | `180 / 95 / 85 / 220 ms` | [烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) + [吉格斯 (Ziggs)](https://modelviewer.lol/model-viewer?id=115000) | `Renata Spell3` | 甩袖掷出灰黑气泡玻璃瓶。 |
| **`W`** `w` | 金果救赎 | `100 / 60 / 50 / 160 ms` | [烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) + [基兰 (Zilean)](https://modelviewer.lol/model-viewer?id=26000) | `Renata Spell2` | 单手高抛璀璨金苹果没入队友体内，致死瞬间红粒子爆发剧烈颤抖。 |
| **`E`** `e` | 赎买锁链 | `160 / 100 / 85 / 220 ms` | [烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) + [卡尔玛 (Karma)](https://modelviewer.lol/model-viewer?id=43000) | `Karma Spell2` | 伸出翡翠天平射出绿光账链锁住猎物。 |
| **`R`** `r` | 警世洪钟 | `380 / 160 / 130 / 320 ms` | [塔里克 (Taric)](https://modelviewer.lol/model-viewer?id=44000) + [加里奥 (Galio)](https://modelviewer.lol/model-viewer?id=3000) | `Taric Spell4` | 凭空立起木架大金钟，抡槌猛敲震出全屏金色音波环！ |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [烈娜塔 (Renata Glasc)](https://modelviewer.lol/model-viewer?id=888000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |

<a id="hero-52-zombie_horse"></a>
#### 52. 僵尸马（`zombie_horse`）— 一对多｜`A级·深度进化`

- **基础元数据**：定位 `辅助·游走`（辅助 / 打野） ｜ 骨架 `QUADRUPED` ｜ 武器 **冥火铁蹄**（`melee`，射程 `2.5` 格）
- **主参考 LoL 英雄**：[魂锁典狱长 · 锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) [Q套马索拉扯与W投出幽冥鬼鞍灯笼接队友飞回]；[暴怒骑士 · 克烈 (Kled)](https://modelviewer.lol/model-viewer?id=240000) [R冲啊铺开超远全军加速冲锋走廊]；[战争之影 · 赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) [幽灵战马奔腾骨架]
- **副参考 / 专项补充**：[含羞蓓蕾 · 莉莉娅 (Lillia)](https://modelviewer.lol/model-viewer?id=876000) [轻捷扬蹄身法]
- **`modelviewer.lol` 原皮直达裸链**：锤石(Thresh): https://modelviewer.lol/model-viewer?id=412000 ｜ 克烈(Kled): https://modelviewer.lol/model-viewer?id=240000 ｜ 赫卡里姆(Hecarim): https://modelviewer.lol/model-viewer?id=120000 ｜ 莉莉娅(Lillia): https://modelviewer.lol/model-viewer?id=876000 ｜ 希维尔(Sivir): https://modelviewer.lol/model-viewer?id=15000
- **MC 骨架与重构动作要点**：腐绿马躯配燃烧青色魂火鬃毛与马蹄：W 甩出一具悬浮旋转的青焰马鞍，R 战马人立长嘶、脚下一直延伸出 28 格燃烧青火旗帜跑道。

| 槽位 / 动作 ID | 动作/技能名称 | 帧时序 (`前/生/锁/尾`) | 参考 LoL 英雄（直达原皮） | LoL 动画 Clip 参考 | 关键动作细节与骨骼改造要求 |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `Idle / Run / Passive` | 待机、三档移动与【亡驹冥迹】 | 循环 / `被动常驻` | [赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) + [莉莉娅 (Lillia)](https://modelviewer.lol/model-viewer?id=876000) | `Lillia Run_Fast` | 四蹄轻盈踏出青色磷火脚印。 |
| `@basic` | 普攻 · 冥火铁蹄 | `165/80/95/240 ms` | [锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) | `Attack1 / Attack2 / Crit` | 前摇 `165ms` 蓄势引臂至极值点，`t=165ms` 精确对齐命中/出手帧，暴击放大躯干扭转角与打击停顿，后摇 `95ms` 解锁移动取消。 |
| **`Q`** `q` | 冥火套索 | `220 / 120 / 95 / 240 ms` | [锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) | `Spell1_Hook / Pull` | 甩首从口/颈间射出青火套索，四蹄后坐猛拽。 |
| **`W`** `w` | 幽冥鬼鞍 | `100 / 100 / 60 / 180 ms` | [锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) | `Spell2` | 抖背甩出发光空马鞍落向远端队友。 |
| **`E`** `e` | 断缰铁蹄 | `120 / 300 / 85 / 220 ms` | [赫卡里姆 (Hecarim)](https://modelviewer.lol/model-viewer?id=120000) | `Spell3` | 沉颈加速冲撞掀开两侧敌军。 |
| **`R`** `r` | 冥途军令 | `300 ms 开启（最长奔袭 28 格）` | [克烈 (Kled)](https://modelviewer.lol/model-viewer?id=240000) + [希维尔 (Sivir)](https://modelviewer.lol/model-viewer?id=15000) | `Kled Spell4_Charge` | 高高人立长嘶铺开二十八格青火驰道，领头狂奔撞散敌阵！ |
| `Hurt / CC / Death / Recall` | 受击、控制、阵亡与回城 | 瞬发 / 终结 | [锤石 (Thresh)](https://modelviewer.lol/model-viewer?id=412000) | `Death / Recall / Stun` | 受击按骨架材质给干脆微仰反馈；眩晕/催眠/狂乱态叠加清晰头部摇晃或姿态偏移；阵亡遵守非人形重力解算（拒绝套用通用人形倒地）。 |
