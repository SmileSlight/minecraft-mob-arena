# MobArena 特效贴图索引

从 21 个素材包的 926 张去重候选中选出 **216 张单帧贴图**。[凋零骷髅的逐层贴图和验收清单](wither_skeleton_vfx.md)与[其余 51 位英雄的配色、配方和抽检项目](vfx_refactor_progress.md)均已整理。

| 分类 | 数量 | 预览 |
| :--- | ---: | :--- |
| [刀光与爪痕](#slashes) | 29 | [查看缩略图](vfx_previews/slashes.png) |
| [法阵与范围环](#rings) | 38 | [查看缩略图](vfx_previews/rings.png) |
| [平铺噪声](#noises) | 64 | [查看缩略图](vfx_previews/noises.png) |
| [弹道与光束](#beams) | 30 | [查看缩略图](vfx_previews/beams.png) |
| [命中与粒子](#sparks) | 35 | [查看缩略图](vfx_previews/sparks.png) |
| [地面贴花](#decals) | 20 | [查看缩略图](vfx_previews/decals.png) |

## 选用方法

- 先看分类预览，再按图中编号查表。点击短 ID 可打开原尺寸 PNG。编号对应的来源、作者和处理记录见 [credits.json](../fullmod/src/client/resources/assets/mobarena/textures/vfx/credits.json)。
- 短 ID 按设计文档的 `mainTex` 格式书写。使用 `VfxLayer.Builder` 时，将短 ID 补全为资源路径。例如 `vfx/slashes/slash_triple_talon` 对应 `mobarena:textures/vfx/slashes/slash_triple_talon.png`。
- 刀光、法阵、弹道、粒子和贴花适合传给 `mainTexture`。灰度与透明度相同，默认着色器读取红色通道。预览展示单次采样的遮罩亮度，实际颜色由技能配色决定。
- 噪声适合传给 `noiseTexture`，灰度覆盖 0–255，完全不透明。用于滚动、扰动和溶解时可沿两个方向平铺。
- 13 张保留 128×128，203 张为 256×256。长条素材等比缩放并居中补透明边。

## 分类明细

### `slashes/`

[查看刀光与爪痕预览](vfx_previews/slashes.png) · 29 张

| 编号 | 贴图 ID | 视觉描述 | 推荐用法 |
| :--- | :--- | :--- | :--- |
| EFK006 | [`vfx/slashes/slash_diagonal_comb`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_diagonal_comb.png) | 上扬弧线两侧带有反向梳开的纤细刃纹 | 用作钻击或回旋双刀的交错刀风 |
| EFK030 | [`vfx/slashes/slash_opposing_gust`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_opposing_gust.png) | 两段柔灰风弧隔着空心相对追逐 | 让双刃旋舞的残影随角色转身淡出 |
| EFK136 | [`vfx/slashes/slash_moon_sickle`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_moon_sickle.png) | 弯月两端锐利且向左收尖，外弧圆滑完整 | 直接作为月刃飞行物或侧身横扫的剪影 |
| EFK138 | [`vfx/slashes/slash_crossed_glint`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_crossed_glint.png) | 两道两端收尖的斜光在中心交成明亮的叉形 | 连击收尾时在目标胸前闪出交叉斩痕 |
| EFK156 | [`vfx/slashes/slash_spiral_wind`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_spiral_wind.png) | 内外两层旋风弧交错，外圈局部拖出宽亮刃面 | 由内向外放大以表现旋风斩第二段 |
| EFK163 | [`vfx/slashes/slash_bowed_filaments`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_bowed_filaments.png) | 纵向几道亮丝并拢后弓起又合拢 | 枪刃侧挥时沿长边拉出一道弧形风压 |
| EFK167 | [`vfx/slashes/slash_cresting_ribbon`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_cresting_ribbon.png) | 两股光带在波峰交叠，向右逐渐变细消散 | 用作水刃平推时翻起的波峰 |
| EFK246 | [`vfx/slashes/slash_scythe_edge`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_scythe_edge.png) | 一段由浓转淡的弯刃与竖直长光线相接 | 让镰刀下劈时的弧形拖影贴住武器 |
| MSK045 | [`vfx/slashes/slash_triple_talon`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_triple_talon.png) | 三道右上斜挑的平行爪痕，中线最长最亮 | 野兽扑击命中时沿抓挠方向闪现 |
| MSK046 | [`vfx/slashes/slash_soft_half_moon`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_soft_half_moon.png) | 下弯的厚月牙，弧腹柔亮，两尖向上收拢 | 让半月剑气贴地向前推进，覆盖近身扇区 |
| MSK048 | [`vfx/slashes/slash_broad_arch`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_broad_arch.png) | 横向扁拱中央是一段等宽亮带，两端渐隐 | 大剑平扫时横铺在身前，短暂保留弧顶 |
| MSK082 | [`vfx/slashes/slash_comet_sweep`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_comet_sweep.png) | 开口向左的长弧，左上有宽厚亮头，尾迹绕底部收细 | 长柄武器回旋时让亮头跟随武器末端 |
| MSK084 | [`vfx/slashes/slash_layered_whirl`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_layered_whirl.png) | 右上外刃锐亮，内侧数层暗弧向中心回卷 | 旋身连斩时让内圈残影跟在主刃后方 |
| MSK085 | [`vfx/slashes/slash_vortex_blades`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_vortex_blades.png) | 多股纤细弧丝绕着空心交错成旋涡 | 持续旋风斩时叠在脚下旋转，衬托外圈刀锋 |
| MSK119 | [`vfx/slashes/slash_razor_crescent`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_razor_crescent.png) | 极细半月弧从左端起逐渐增亮，右尖向下垂落 | 拔刀快斩时从左向右揭开弧线，最后点亮刀尖 |
| MSK120 | [`vfx/slashes/slash_sabre_striations`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_sabre_striations.png) | 数道深浅相间的短弧在右端汇成锋利尖角 | 突进后接一记斜挑，让多条刀痕在命中点合拢 |
| MSK220 | [`vfx/slashes/slash_twin_flame_orbit`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_twin_flame_orbit.png) | 两道相对的焰纹弯向中央光点，尾端拉出细丝 | 双刀交替回旋时，围绕持刀者转动两道火痕 |
| MSK241 | [`vfx/slashes/slash_layered_spin`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_layered_spin.png) | 粗细相间的弧刃近乎绕满一圈，弧尖在不同位置断开 | 大剑旋风斩的首轮扫击，转动时用缺口提示方向 |
| MSK253 | [`vfx/slashes/slash_kinked_edge`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_kinked_edge.png) | 斜向窄刃在中段折出小角，两个尖端微微反卷 | 快刀单次斜劈，在目标身上留下一道窄切口 |
| MSK257 | [`vfx/slashes/slash_hooked_pinwheel`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_hooked_pinwheel.png) | 数枚钩形小刃朝同一方向弯转，中间留出圆孔 | 飞轮掠过目标时旋转，表现多刃连切 |
| MSK259 | [`vfx/slashes/slash_ink_wave`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_ink_wave.png) | 镂空弯弧由数条波纹勾勒，宽端翻卷成浪花 | 水系横扫的浪头，沿挥剑方向由细弧展开 |
| MSK275 | [`vfx/slashes/slash_diagonal_streaks`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_diagonal_streaks.png) | 多条斜向平行光带错开长短，中央一束最亮 | 突进穿身后在命中位置闪出数道并行刀光 |
| MSK281 | [`vfx/slashes/slash_hook_tip`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_hook_tip.png) | 亮线沿宽弧内收为向下的钩尖，后方拖着半透明扇面 | 短镰回勾时让亮尖对准被拉回的目标 |
| MSK283 | [`vfx/slashes/slash_fan_waves`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_fan_waves.png) | 数层半透明弧面向外铺开，形成边界清楚的短扇形 | 折扇向前挥出层叠风刃，显示近距离扇形攻击范围 |
| MSK291 | [`vfx/slashes/slash_silk_twist`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_silk_twist.png) | 短光带在中央收细交错，两端分别向上下翻卷 | 软剑反手横切时表现腕部翻转带出的细光 |
| MSK294 | [`vfx/slashes/slash_double_bow`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_double_bow.png) | 两片平行弓形亮边向右鼓起，弧面朝左渐隐 | 双刃同时推出的剑气，让两条亮边一起掠过敌人 |
| MSK310 | [`vfx/slashes/slash_serrated_wing`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_serrated_wing.png) | 多根细弧在底部合成宽刃，内缘排列着长短不一的尖齿 | 巨爪从下向上挑击，沿抬臂方向扇开爪痕 |
| MSK313 | [`vfx/slashes/slash_dry_brush_crescent`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_dry_brush_crescent.png) | 密集的飞白笔触叠成开口月牙，外沿散出短毛刺 | 重刀劈砍的水墨残痕，挥完后让细丝先消散 |
| MSK320 | [`vfx/slashes/slash_luminous_tip`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_luminous_tip.png) | 月牙弧一端凝成明亮尖点，另一端拉成长而柔的雾尾 | 快速普攻时让月牙的亮尖跟随剑锋 |

### `rings/`

[查看法阵与范围环预览](vfx_previews/rings.png) · 38 张

| 编号 | 贴图 ID | 视觉描述 | 推荐用法 |
| :--- | :--- | :--- | :--- |
| EFK005 | [`vfx/rings/ring_double_ripple`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_double_ripple.png) | 同心的两圈波纹外缘清亮，向内逐渐变淡 | 水系技能落地时同步扩散两圈涟漪 |
| EFK019 | [`vfx/rings/ring_spinning_gale`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_spinning_gale.png) | 多道尖尾风线环绕空心，弧线宽窄交替 | 旋转叠加在风暴领域边界 |
| EFK032 | [`vfx/rings/ring_lightning_spokes`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_lightning_spokes.png) | 双层空心圆向六个方向伸出锯齿电芒 | 标出雷场中心即将落雷的位置 |
| EFK033 | [`vfx/rings/ring_four_point_lock`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_four_point_lock.png) | 纤细光圈在上下左右四处鼓出短尖角 | 用作跟随敌方英雄移动的锁定准星 |
| EFK034 | [`vfx/rings/ring_hexagram_script`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_hexagram_script.png) | 六芒星夹在内外圆之间，外沿排满细小符文 | 召唤前摇期间让法阵从脚下升起 |
| EFK103 | [`vfx/rings/ring_braided_seal`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_braided_seal.png) | 细线编成交错的菱形花边，留出大块空心 | 环绕正在引导传送的英雄并保留脚下视野 |
| EFK104 | [`vfx/rings/ring_square_ward`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_square_ward.png) | 直立方框与斜方框叠成八角，四角嵌有亮三角 | 用于方形陷阱的触发范围提示 |
| EFK105 | [`vfx/rings/ring_glyph_wheel`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_glyph_wheel.png) | 大小不同的符号围绕中央弯钩，外圈层叠星纹 | 刻在诅咒领域中央作为持续伤害标记 |
| EFK106 | [`vfx/rings/ring_triple_anchor`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_triple_anchor.png) | 倒三角主印与外围三枚圆形小印组成三角阵列 | 标出三点连锁结界的阵眼 |
| EFK107 | [`vfx/rings/ring_cardinal_orbs`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_cardinal_orbs.png) | 四颗亮珠等距镶在双圆外沿，内圈分布四个异形符号 | 朝四个方向释放弹幕前提示弹道方位 |
| EFK112 | [`vfx/rings/ring_implosion_needles`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_implosion_needles.png) | 外缘平整发亮，细长针芒从四周指向暗心 | 把圆环向内缩小以预告吸附爆发 |
| EFK114 | [`vfx/rings/ring_erupting_corona`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_erupting_corona.png) | 内圈轮廓锐利，宽亮环外侧炸开短毛刺 | 冲撞落地瞬间向外推出一圈气浪 |
| EFK135 | [`vfx/rings/ring_eight_node_seal`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_eight_node_seal.png) | 双圆内两只正方形交叠，八个顶点各有小圆节点 | 用作需要看清站位的八向封印阵 |
| EFK178 | [`vfx/rings/ring_diamond_boundary`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_diamond_boundary.png) | 空心菱形外沿锐亮，四边朝内缓慢衰减 | 把爆破符印的生效范围标在地面 |
| EFK187 | [`vfx/rings/ring_rim_falloff`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_rim_falloff.png) | 大圆外沿接近纯白，内侧平滑淡入空心 | 作为护盾受击后沿球面亮起的边缘 |
| EFK199 | [`vfx/rings/ring_braided_current`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_braided_current.png) | 两条宽窄交错的弧带沿圆周断续发亮 | 随蓄力速度加快转动以提示法术就绪 |
| EFK206 | [`vfx/rings/ring_fractured_hex`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_fractured_hex.png) | 六边形的窄边上分布明暗不均的碎片纹 | 用于蜂巢护阵单个格子的受击反馈 |
| MSK015 | [`vfx/rings/ring_double_lip`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_double_lip.png) | 宽亮外环包着一圈窄灰边，内外环之间有清楚分界 | 蓄力结束时向外扩张双环，提示击退范围 |
| MSK020 | [`vfx/rings/ring_radial_spokes`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_radial_spokes.png) | 深色空心周围散开长短不一的尖光束，上部最亮 | 聚气时让光束向中心收缩，释放时迅速散开 |
| MSK030 | [`vfx/rings/ring_pulsing_core`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_pulsing_core.png) | 明亮中心外绕多层虚化波纹，最外圈有几处暗缺口 | 治疗波每次触发时从施法者脚下脉动一次 |
| MSK033 | [`vfx/rings/ring_pentagon_nodes`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_pentagon_nodes.png) | 五个带光晕的小圆由细线连成五边形 | 五点封印逐个激活时把符石布在圆形节点上 |
| MSK035 | [`vfx/rings/ring_cardinal_diamonds`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_cardinal_diamonds.png) | 空心亮环在四个正方向各嵌一枚尖菱形 | 锁定猎物时缓慢缩小，让四个尖角指向目标 |
| MSK059 | [`vfx/rings/ring_dust_shockwave`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_dust_shockwave.png) | 颗粒分明的团絮围成粗糙烟圈，内缘凹凸不齐 | 重砸落地时向外推出一圈贴地扬尘 |
| MSK121 | [`vfx/rings/ring_runic_hexagram`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_runic_hexagram.png) | 双环之间布满小符号，六角星内嵌带刻度的圆和三角形 | 大范围仪式吟唱时铺在地面，六个顶点对应施法节点 |
| MSK141 | [`vfx/rings/ring_octagon_links`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_octagon_links.png) | 八个空心小圆以纤细直线串成八边形，中央留白 | 八方向弹幕起手时从各个节点同时发射 |
| MSK212 | [`vfx/rings/ring_outward_spines`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_outward_spines.png) | 外圈长出疏密不一的短尖刺，内侧留有完整暗区 | 震地冲击向外扩散时用尖刺强调波前 |
| MSK213 | [`vfx/rings/ring_woven_seeds`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_woven_seeds.png) | 大小不一的亮片交织成环，内边缘散落细小亮点 | 藤蔓护盾围绕脚下生长，叠层时逐步点亮碎片 |
| MSK218 | [`vfx/rings/ring_petal_lattice`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_petal_lattice.png) | 半透明曲线相互穿套，中央围出花瓣状缺口 | 群体治疗落地时从花心向外绽开一圈光瓣 |
| MSK221 | [`vfx/rings/ring_powder_cloud`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_powder_cloud.png) | 浓厚粉尘围出不规则圆孔，外缘有成团烟絮 | 重物落地时在接触点外侧扬起扩散尘环 |
| MSK225 | [`vfx/rings/ring_compass_points`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_compass_points.png) | 双层细环外围均布八枚菱形刻度，内圈呈柔和亮边 | 锁定目标脚下的瞄准标记，收紧外圈提示即将命中 |
| MSK228 | [`vfx/rings/ring_broken_current`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_broken_current.png) | 多排水滴状短纹绕成宽环，顶部留一道小缺口 | 水牢成形时让水流沿牢笼底边循环转动 |
| MSK261 | [`vfx/rings/ring_grit_rim`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_grit_rim.png) | 细亮圆线嵌在颗粒状雾边中，下半圈颗粒更密 | 陨石落点预警时保留细线指示边界，让浮尘先升起 |
| MSK264 | [`vfx/rings/ring_side_flares`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_side_flares.png) | 圆周两侧各鼓出对称的尖形光晕，上下弧线干净 | 横向展开的传送门，以两侧光晕标出门轴 |
| MSK274 | [`vfx/rings/ring_inward_spiral`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_inward_spiral.png) | 细圆框内有数道逐渐变暗的螺旋弧，向空心处回卷 | 引力陷阱开始吸附时让内弧向中心旋转 |
| MSK284 | [`vfx/rings/ring_cross_sectors`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_cross_sectors.png) | 多重同心圆上覆盖四片斜向亮扇区，中间留有暗孔 | 交叉范围攻击蓄力时标出四个将受击的扇区 |
| MSK285 | [`vfx/rings/ring_fourfold_crest`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_fourfold_crest.png) | 细碎亮纹围成菱形花环，四角各伸出对称卷饰 | 封印阵四个节点同时激活时显出完整花纹 |
| MSK317 | [`vfx/rings/ring_fine_boundary`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_fine_boundary.png) | 单根等宽细线形成完整圆周，内外均无遮挡 | 作为范围预览的最外圈，标明实际施法半径 |
| MSK321 | [`vfx/rings/ring_hexagram_ticks`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_hexagram_ticks.png) | 双三角星阵内嵌圆环和六个圆点，外缘排满细刻度 | 长读条召唤术在地面展开，转动刻度指示蓄力 |

### `noises/`

[查看平铺噪声预览](vfx_previews/noises.png) · 64 张

| 编号 | 贴图 ID | 视觉描述 | 推荐用法 |
| :--- | :--- | :--- | :--- |
| MSK322 | [`vfx/noises/noise_perlin_mist`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_perlin_mist.png) | 大小不一的柔软云块连续过渡，明暗分布均匀 | 滚动雾墙的透明度遮罩，让雾团缓慢聚散 |
| MSK323 | [`vfx/noises/noise_polygon_cracks`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_polygon_cracks.png) | 不规则多边形彼此咬合，细亮裂缝把大块暗面分开 | 冰甲破裂时沿多边形边界点亮裂隙 |
| MSK324 | [`vfx/noises/noise_smoke_wisps`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_smoke_wisps.png) | 暗底上散落翻卷的薄烟丝，局部汇成亮色火舌 | 对火墙边缘做流动溶解，表现火苗随热流上升 |
| MSK325 | [`vfx/noises/noise_electric_filaments`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_electric_filaments.png) | 细密发亮的弯线在暗底上交织，分岔处忽明忽暗 | 雷电护盾表面沿曲线滚动高光，形成游走的电丝 |
| NOS002 | [`vfx/noises/noise_broken_bands`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_broken_bands.png) | 粗白横带被暗色裂口截断，断面圆钝 | 沿冲刺路径滚动，形成断续的加速光带 |
| NOS005 | [`vfx/noises/noise_cell_nuclei`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_cell_nuclei.png) | 弯曲黑线围成大小不等的胞格，内部散布暗核 | 让毒液护盾表面浮现增殖的菌斑 |
| NOS009 | [`vfx/noises/noise_wind_threads`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_wind_threads.png) | 浅色细丝横向起伏，成束穿过层层灰雾 | 横移风墙表面的气流，提示推离方向 |
| NOS010 | [`vfx/noises/noise_tangled_fibers`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_tangled_fibers.png) | 暗底上细如发丝的乱线交叠成旋涡 | 让蛛网禁锢区域逐渐织满细丝 |
| NOS013 | [`vfx/noises/noise_storm_front`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_storm_front.png) | 厚重暗云层层堆叠，斜向云脊透出亮边 | 雷暴蓄力时缓慢压低云层并点亮云脊 |
| NOS015 | [`vfx/noises/noise_refracted_water`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_refracted_water.png) | 斜向水纹折成透明感的大片亮面，交点闪白 | 沿潮汐护盾移动水面反光 |
| NOS019 | [`vfx/noises/noise_waterfall_streaks`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_waterfall_streaks.png) | 宽窄不一的竖向暗槽夹着模糊亮丝 | 向下滚动瀑布屏障的水流 |
| NOS021 | [`vfx/noises/noise_molten_channels`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_molten_channels.png) | 粗亮流道弯曲分岔，包围深色孤岛 | 让熔岩池中的热流沿黑色岩块边缘游动 |
| NOS061 | [`vfx/noises/noise_fbm_grit`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_fbm_grit.png) | 细碎灰白颗粒聚成短小斑簇，疏密均匀 | 控制沙暴边缘逐粒消散的顺序 |
| NOS062 | [`vfx/noises/noise_worley_orbs`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_worley_orbs.png) | 相邻圆丘中心明亮，接壤处渐暗成沟 | 在治疗泉表面滚动柔亮的泡珠 |
| NOS063 | [`vfx/noises/noise_worley_pyramids`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_worley_pyramids.png) | 方形亮峰挤成一片，四面沿对角线折光 | 让晶体护甲的棱面依次闪亮 |
| NOS064 | [`vfx/noises/noise_hairline_fissures`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_hairline_fissures.png) | 浅底上少数深裂缝分出大量细碎支纹 | 反相后点亮重锤震出的地面裂纹 |
| NOS066 | [`vfx/noises/noise_fracture_shadows`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_fracture_shadows.png) | 暗色裂线在交点向外晕开，浅色块面隆起 | 岩甲受击时让裂隙从节点向外加深 |
| NOS081 | [`vfx/noises/noise_bead_chains`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_bead_chains.png) | 暗心圆泡沿曲线成串相连，边缘带细亮圈 | 让酸液尾迹连续冒出成串气泡 |
| NOS087 | [`vfx/noises/noise_pinprick_pits`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_pinprick_pits.png) | 灰面密布细小针孔，孔缘一侧泛白 | 给冰封地面叠加细密的霜蚀小坑 |
| NOS093 | [`vfx/noises/noise_wind_ripples`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_wind_ripples.png) | 密集横波轻微弯折，波峰短而错落 | 横向推进浅水减速区的风纹 |
| NOS097 | [`vfx/noises/noise_scattered_slivers`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_scattered_slivers.png) | 短小亮条朝各个方向散落，边缘柔化 | 让碎冰风暴中闪过细小冰屑 |
| NOS108 | [`vfx/noises/noise_granular_vortex`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_granular_vortex.png) | 白色颗粒聚成粗糙涡臂，涡间留出深黑空隙 | 旋转沙尘龙卷内部的碎屑带 |
| NOS121 | [`vfx/noises/noise_billowing_lobes`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_billowing_lobes.png) | 圆润亮块向外鼓起，块间挤出深色褶沟 | 让沸腾泥潭表面鼓起再塌落 |
| NOS123 | [`vfx/noises/noise_silk_folds`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_silk_folds.png) | 大块平滑亮面被斜向弧形暗折痕分开 | 让披风形护盾掠过宽幅流光 |
| NOS135 | [`vfx/noises/noise_plasma_contours`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_plasma_contours.png) | 亮线沿曲折轮廓回绕，线缘带细碎辉光 | 让等离子力场内部跳动蜿蜒电弧 |
| NOS142 | [`vfx/noises/noise_marble_strata`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_marble_strata.png) | 灰白石纹斜向并行，深色细脉时分时合 | 岩壁升起时沿石层扫过矿脉亮光 |
| NOS147 | [`vfx/noises/noise_rising_heat`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_rising_heat.png) | 浅灰细纹沿竖向蜿蜒上升，局部聚成宽带 | 向上滚动火柱周围的热浪扭曲 |
| NOS160 | [`vfx/noises/noise_zigzag_shear`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_zigzag_shear.png) | 明暗短带横向错开，转折处形成密集锯齿 | 扰动闪现残影，表现短暂的空间撕裂 |
| NOS168 | [`vfx/noises/noise_milky_clots`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_milky_clots.png) | 乳白团块被细暗线分隔，中央留出弯曲黑带 | 让腐化池表面聚起漂浮的菌团 |
| NOS170 | [`vfx/noises/noise_hazy_junctions`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_hazy_junctions.png) | 暗雾中几条宽光脉隐约相接，交点略亮 | 传送门开启前让雾中光脉逐渐显现 |
| NOS177 | [`vfx/noises/noise_perlin_drift`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_perlin_drift.png) | 大块明暗缓慢过渡，轮廓平滑且少有细节 | 缓慢偏移隐身轮廓，表现空气折射 |
| NOS216 | [`vfx/noises/noise_ribbon_current`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_ribbon_current.png) | 细白线成束斜行，遇到折点弯成连续波峰 | 沿长弓蓄力轨迹卷动多股风线 |
| NOS226 | [`vfx/noises/noise_dry_brush`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_dry_brush.png) | 粗细黑白横纹交错，笔触边缘散成碎点 | 让横扫刀光留下干刷般的墨痕 |
| NOS230 | [`vfx/noises/noise_ink_bleed`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_ink_bleed.png) | 浅灰底上深色墨迹洇开，边缘有细小缺口 | 逐步扩大诅咒区域的渗墨边界 |
| NOS235 | [`vfx/noises/noise_curved_shards`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_curved_shards.png) | 深浅不一的弧边碎片相互搭叠，尖端突出 | 幻影分身消散时按碎片分区淡出 |
| NOS243 | [`vfx/noises/noise_surging_arcs`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_surging_arcs.png) | 多道斜向亮弧并行穿过暗面，局部汇成白色光结 | 沿雷枪枪身滚动多股放电亮弧 |
| NOS249 | [`vfx/noises/noise_swept_clouds`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_swept_clouds.png) | 厚薄云絮被横向拉长，斜穿宽阔暗带 | 为高速飞行的风弹拖出分层云尾 |
| NOS251 | [`vfx/noises/noise_slanting_rain`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_slanting_rain.png) | 细密斜线穿过明暗斑块，亮丝长短不一 | 斜向滚动暴雨领域内的雨幕 |
| NOS257 | [`vfx/noises/noise_warped_patches`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_warped_patches.png) | 几种灰度组成大块曲边色斑，轮廓轻微晕开 | 按色阶分段隐去伪装英雄的轮廓 |
| NOS267 | [`vfx/noises/noise_ink_whorls`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_ink_whorls.png) | 黑白墨块挤成卷曲涡纹，边缘分出多层细线 | 旋转引力场中的黑白墨流 |
| NOS274 | [`vfx/noises/noise_beveled_plates`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_beveled_plates.png) | 宽大亮板由细暗缝拼接，接角斜切 | 让机械壁垒的装甲板逐块亮起 |
| NOS279 | [`vfx/noises/noise_circuit_paths`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_circuit_paths.png) | 白色平行折线绕成方框和八角回路，底色纯黑 | 让能量沿机械法阵的回路脉冲传导 |
| NOS281 | [`vfx/noises/noise_etched_panels`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_etched_panels.png) | 密集多边形面板嵌套细槽，槽边斑驳发亮 | 给机甲过载护盾叠加闪烁的刻纹 |
| NOS285 | [`vfx/noises/noise_raking_flames`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_raking_flames.png) | 尖锐亮带斜向撕开暗纹，边缘带细长火舌 | 顺着突进方向拖出撕裂的烈焰尾迹 |
| NOS290 | [`vfx/noises/noise_ghost_flame`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_ghost_flame.png) | 黑底上稀疏的亮焰向上弯曲，焰心留黑 | 沿幽魂弹表面升起几缕游火 |
| NOS293 | [`vfx/noises/noise_braided_streams`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_braided_streams.png) | 多条深色横纹交织，夹出宽窄不一的亮流 | 沿水龙吐息的轴线推送分股水流 |
| NOS303 | [`vfx/noises/noise_luminous_mesh`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_luminous_mesh.png) | 细亮圆弧交叠成网，交汇处泛白光 | 让法力屏障受击处浮现发光网格 |
| NOS304 | [`vfx/noises/noise_forked_strands`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_forked_strands.png) | 细长亮丝横向交叉分岔，局部断开成尖刺 | 在连锁闪电主干两侧铺开分叉电丝 |
| NOS305 | [`vfx/noises/noise_torn_roots`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_torn_roots.png) | 粗糙须状亮纹纵向垂落，间杂大片破口 | 让缠绕禁锢的树根间伸出细须 |
| NOS313 | [`vfx/noises/noise_crystal_mosaic`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_crystal_mosaic.png) | 深浅多边碎面紧密拼合，局部形成亮簇 | 让碎晶地刺表面闪过零散反光 |
| NOS324 | [`vfx/noises/noise_prism_folds`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_prism_folds.png) | 少量大块棱面交于尖点，暗沟向外放射 | 折射光束穿过冰晶时分出大块明暗面 |
| NOS325 | [`vfx/noises/noise_ocean_caustics`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_ocean_caustics.png) | 暗底上宽缓光弧围出大块水格，交点聚成细亮线 | 沿深海领域地面缓慢扫过水下焦散 |
| NOS328 | [`vfx/noises/noise_bubble_dissolve`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_bubble_dissolve.png) | 大小圆斑层层重合，黑色泡心与浅灰水晕相间 | 让水牢破裂时从圆形孔洞开始消散 |
| NOS329 | [`vfx/noises/noise_eroded_rills`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_eroded_rills.png) | 不规则暗洼串成浅沟，周围环绕阶梯状灰边 | 让流沙陷阱从低洼处逐层下陷 |
| NOS330 | [`vfx/noises/noise_cotton_clusters`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_cotton_clusters.png) | 绒状亮斑在黑底上疏密成团，外围散落小点 | 让烟幕边缘分散成松软烟团 |
| NOS335 | [`vfx/noises/noise_speed_tapers`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_speed_tapers.png) | 黑白横条两端拉成尖梢，长短明显错落 | 沿疾跑方向快速掠过尖细速度线 |
| NOS337 | [`vfx/noises/noise_foam_fragments`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_foam_fragments.png) | 短小白弧首尾断开，在黑底勾出残缺泡边 | 给推浪技能的前缘铺一层破碎白沫 |
| NOS339 | [`vfx/noises/noise_pollen_clouds`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_pollen_clouds.png) | 细小亮点聚成若干疏松粉团，团间留黑 | 让花粉致盲区内的粉尘分簇漂浮 |
| NOS342 | [`vfx/noises/noise_paisley_eddies`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_paisley_eddies.png) | 粗细交替的黑白曲线卷成连续螺旋 | 让催眠领域的涡纹向中心旋入 |
| NOS344 | [`vfx/noises/noise_rolling_billow`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_rolling_billow.png) | 密集浅色云团沿弯曲暗沟成排隆起 | 让毒雾浪头连续翻出成排气团 |
| NOS347 | [`vfx/noises/noise_warped_vapor`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_warped_vapor.png) | 明暗烟层被扭成弯曲褶皱，局部拉出细梢 | 让传送门吸入周围烟雾时扭转烟流 |
| NOS349 | [`vfx/noises/noise_perlin_loops`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_perlin_loops.png) | 宽软亮纹反复回弯，在暗处围出不规则小孔 | 让黏液弹表面缓慢开合软边孔洞 |
| NOS350 | [`vfx/noises/noise_ridged_flux`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_ridged_flux.png) | 柔亮脊纹相互勾连，暗色谷底夹着细碎亮脉 | 沿圣光护盾表面扩散层叠的能量波 |
| NOS353 | [`vfx/noises/noise_worley_facets`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_worley_facets.png) | 深色棱线切出不规则晶格，格内亮峰偏向不同角落 | 让钻石护盾受击时逐格闪烁折光 |

### `beams/`

[查看弹道与光束预览](vfx_previews/beams.png) · 30 张

| 编号 | 贴图 ID | 视觉描述 | 推荐用法 |
| :--- | :--- | :--- | :--- |
| EFK001 | [`vfx/beams/beam_speed_fan`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_speed_fan.png) | 一束纵向速度线在底部密集发亮，越向上越稀疏 | 用于突进起步时从身后拉出的加速线 |
| EFK017 | [`vfx/beams/beam_square_chain`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_square_chain.png) | 两列相扣的直角链节沿竖向重复 | 沿抓钩路径平铺出机械锁链 |
| EFK018 | [`vfx/beams/beam_storm_filament`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_storm_filament.png) | 蛇形主干周围散布细碎分叉与烟雾状亮斑 | 连接连锁闪电依次命中的敌人 |
| EFK024 | [`vfx/beams/beam_twin_laser`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_twin_laser.png) | 两条纵贯上下的亮芯相邻排列，边线轻微摆动 | 构成持续引导激光的双重内芯 |
| EFK038 | [`vfx/beams/beam_cinder_tail`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_cinder_tail.png) | 一簇细长火舌在上方汇成亮团，下端拖出参差火丝 | 让火矢飞行时在箭尾留下燃烧尾迹 |
| EFK045 | [`vfx/beams/beam_crackling_dart`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_crackling_dart.png) | 尖细光线一端聚有几个棱状亮结和折线电弧 | 作为带电飞针穿过目标时的残光 |
| EFK068 | [`vfx/beams/beam_zigzag_arc`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_zigzag_arc.png) | 横向电弧在右半段折出一个高峰和深谷 | 用作两个近距离目标之间跳跃的短弧 |
| EFK102 | [`vfx/beams/beam_pulse_train`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_pulse_train.png) | 一道细线串起连续的菱形起伏与亮节点 | 表现沿牵引绳传送的脉冲 |
| EFK132 | [`vfx/beams/beam_angular_bolt`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_angular_bolt.png) | 粗白闪电呈明显折角，外侧包覆宽光晕 | 用作雷击落地时持续极短的主闪 |
| EFK154 | [`vfx/beams/beam_comet_drop`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_comet_drop.png) | 底端浑圆的高亮光滴向上拖出细长渐隐的尾巴 | 适合表现法术弹雨中的单颗坠星 |
| EFK177 | [`vfx/beams/beam_electric_chevron`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_electric_chevron.png) | 向右的空心箭镞由边缘细碎跳动的亮线勾成 | 沿加速带依次点亮以引导队友冲锋 |
| MSK064 | [`vfx/beams/beam_forked_bolt`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_forked_bolt.png) | 纵贯画面的闪电主干多次大幅折转，细枝向外分叉 | 从空中劈向落雷点，分支在击中前闪亮 |
| MSK065 | [`vfx/beams/beam_braided_current`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_braided_current.png) | 紧密盘绕的电丝沿竖向亮芯打出多个小结 | 引导连锁闪电时把电束两端接到相邻目标 |
| MSK066 | [`vfx/beams/beam_electric_filament`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_electric_filament.png) | 水平电束中线近直，细小电弧在上下两侧游走 | 持续放电时连接炮口和受击点，维持稳定束宽 |
| MSK077 | [`vfx/beams/beam_needle_thrust`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_needle_thrust.png) | 竖直细光梭上段最亮，向下拖出极细长尾 | 细剑直刺时让上端亮点贴合剑尖 |
| MSK117 | [`vfx/beams/beam_lance_trail`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_lance_trail.png) | 细束由左向右逐渐变亮加宽，在右端收出锐尖 | 飞剑穿刺时将右端对准飞行方向，尾迹随速度拉长 |
| MSK118 | [`vfx/beams/beam_sustained_ray`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_sustained_ray.png) | 横向亮芯贯穿两边，边缘浮动着细窄的雾纹 | 持续激光按实际射程延展，沿束身滚动外围光雾 |
| MSK123 | [`vfx/beams/beam_smoke_dart`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_smoke_dart.png) | 左端为发亮的尖锥，右侧分散成数缕烟状尾迹 | 火枪曳光弹向左端尖头方向飞行，后方留短烟尾 |
| MSK154 | [`vfx/beams/beam_feathered_thrust`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_feathered_thrust.png) | 宽亮根部带细密飞丝，向右聚成长三角尖端 | 长枪蓄力刺出时从握柄方向推向枪尖 |
| MSK205 | [`vfx/beams/beam_eruption_column`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_eruption_column.png) | 笔直亮柱从底部冲起，在上端炸开成大片丝状光雾 | 地火喷发时竖放在预警圈中央，沿高度拉伸 |
| MSK216 | [`vfx/beams/beam_feather_shaft`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_feather_shaft.png) | 水平细轴两侧密排斜向光羽，末端收成箭尖 | 附魔羽箭飞行时沿弹道铺出羽状尾迹 |
| MSK238 | [`vfx/beams/beam_silk_streamers`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_silk_streamers.png) | 几缕宽窄不一的长丝左右起伏，在下端交缠后分开 | 牵引或引魂技能连接施法者与目标的飘带 |
| MSK250 | [`vfx/beams/beam_layered_chevron`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_layered_chevron.png) | 宽实的右向折箭后叠着两层较暗的平行边 | 沿冲锋路线依次点亮箭标，预告下一段位移方向 |
| MSK269 | [`vfx/beams/beam_turbulent_jet`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_turbulent_jet.png) | 水平细束逐渐扩宽，末端翻出密集的絮状火舌 | 持续喷火时将窄端接到喷口，宽端指向攻击区 |
| MSK280 | [`vfx/beams/beam_forked_plume`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_forked_plume.png) | 上下两股羽毛状流光向右合成尖头，后端分成两叉 | 追踪风矢转向时以分叉拖尾突出飞行方向 |
| MSK292 | [`vfx/beams/beam_surging_braid`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_surging_braid.png) | 粗亮的毛边光带连续起伏，右端分出短钩 | 雷鞭甩向侧方目标时，沿鞭身送出一段强光 |
| MSK295 | [`vfx/beams/beam_piercing_wave`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_piercing_wave.png) | 细直光芯顶住宽大的弧形波头，上下各拖出一道薄翼 | 蓄力剑突刺出时让弧形气浪包住剑尖 |
| MSK305 | [`vfx/beams/beam_resonance_axis`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_resonance_axis.png) | 横向细轴贯穿上下镜像的竖条，整体呈纺锤形 | 音刃弹体飞行时让两侧声纹围绕轴线收放 |
| MSK307 | [`vfx/beams/beam_spiral_ribbon`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_spiral_ribbon.png) | 竖直半透明光幕一层层卷向下方，末端缩成窄带 | 传送落地时将卷带尖端固定在角色脚下 |
| MSK312 | [`vfx/beams/beam_needle_cluster`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_needle_cluster.png) | 一根横向亮针居中，周围断续分布数条平行细丝 | 高速直线剑气穿刺时，短丝在主光芯旁留下速度感 |

### `sparks/`

[查看命中与粒子预览](vfx_previews/sparks.png) · 35 张

| 编号 | 贴图 ID | 视觉描述 | 推荐用法 |
| :--- | :--- | :--- | :--- |
| EFK003 | [`vfx/sparks/spark_needle_burst`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_needle_burst.png) | 紧凑亮核向四周射出长短悬殊的针状光芒 | 用在暴击命中帧强调穿刺感 |
| EFK009 | [`vfx/sparks/spark_soft_core`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_soft_core.png) | 无明显硬边的圆形光斑从中心均匀淡出 | 给法球核心或武器蓄力点补光 |
| EFK021 | [`vfx/sparks/spark_impact_fan`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_impact_fan.png) | 底部爆点向上扇形张开数束宽尖光芒 | 贴地表现重锤砸落瞬间的冲击 |
| EFK028 | [`vfx/sparks/spark_spray_fan`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_spray_fan.png) | 数股柔亮水柱向两侧散开，底部留有暗隙 | 角色踏浪位移时从脚后溅起水花 |
| EFK082 | [`vfx/sparks/spark_crystal_chip`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_crystal_chip.png) | 长棱晶片有偏斜的尖顶和交错的切面线条 | 冰盾破裂时向受击方向迸出碎晶 |
| EFK087 | [`vfx/sparks/spark_burning_puff`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_burning_puff.png) | 上缘明亮的火团夹有许多暗孔，底部逐渐变暗 | 贴近喷火弹道生成断续翻腾的余焰 |
| EFK089 | [`vfx/sparks/spark_foam_bubble`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_foam_bubble.png) | 圆泡外沿有不对称的双层反光，中心较暗 | 水牢生效时从目标脚边向上冒泡 |
| EFK096 | [`vfx/sparks/spark_ice_splinters`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_ice_splinters.png) | 几根高低不同的细长冰刺共用平底，主刺偏向右侧 | 冻结触发时从目标脚下竖起一簇碎冰 |
| EFK117 | [`vfx/sparks/spark_snow_crystal`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_snow_crystal.png) | 六条对称的分枝围成雪晶，中心有细小镂空 | 用于减速期间持续飘落的雪花 |
| EFK133 | [`vfx/sparks/spark_serrated_leaf`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_serrated_leaf.png) | 叶片一端带短柄，另一端尖细，边沿有细锯齿 | 草木系位移结束时让碎叶随气流翻飞 |
| EFK134 | [`vfx/sparks/spark_split_petal`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_split_petal.png) | 狭长花瓣顶端裂成两个尖角，底端平滑收拢 | 在回复领域内旋转飘落以表现花雨 |
| EFK144 | [`vfx/sparks/spark_curling_flame`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_curling_flame.png) | 单股竖焰内部有多层半透明卷曲焰舌 | 贴附于持续燃烧的目标或地面火点 |
| EFK152 | [`vfx/sparks/spark_cross_flare`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_cross_flare.png) | 细长十字的四臂从亮心向末端迅速衰减 | 招架成功时在兵器接触点闪出清晰亮星 |
| MSK022 | [`vfx/sparks/spark_ember_bloom`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_ember_bloom.png) | 亮芯周围翻涌细小火团，边沿散落几粒孤立火点 | 火弹命中时先亮起中心，再扩大外圈余火 |
| MSK025 | [`vfx/sparks/spark_veiled_wisp`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_veiled_wisp.png) | 半透明薄纱般的烟焰中垂下一道弯曲亮线 | 幽魂穿过敌人后留下逐渐上浮的魂烟 |
| MSK028 | [`vfx/sparks/spark_single_tongue`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_single_tongue.png) | 一簇独立火舌下宽上窄，尖端向左轻弯 | 灼烧期间沿目标肩背间歇冒出小火苗 |
| MSK037 | [`vfx/sparks/spark_ground_jet`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_ground_jet.png) | 竖直火柱从底部扇形飞溅中冲起，两侧有细长火花 | 地刺破土时在底部迸发亮屑，突出向上的冲力 |
| MSK051 | [`vfx/sparks/spark_dust_clumps`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_dust_clumps.png) | 多团小烟块疏密不一，右侧几团已经脱离主体 | 急停或翻滚时从脚后跟向后踢出碎尘 |
| MSK057 | [`vfx/sparks/spark_rolling_smoke`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_rolling_smoke.png) | 浓烟沿斜向堆叠，大块翻卷边缘带有细碎褶皱 | 烟幕弹落地时让多团浓烟交错扩散 |
| MSK073 | [`vfx/sparks/spark_diagonal_star`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_diagonal_star.png) | 四根锐利斜刺穿出细环，正方向另有短细光线 | 格挡成功时在兵器交点闪出交叉锋芒 |
| MSK075 | [`vfx/sparks/spark_charm_heart`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_charm_heart.png) | 心形上缘高亮，下尖向内渐暗，外轮廓清楚 | 魅惑命中后让心形标记从目标头顶短暂浮起 |
| MSK112 | [`vfx/sparks/spark_six_ray_flare`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_six_ray_flare.png) | 六条细长射线斜穿一圈薄光，中心星芒很小 | 狙击蓄力完成时让镜面反光在弹道起点一闪 |
| MSK113 | [`vfx/sparks/spark_sunburst_fan`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_sunburst_fan.png) | 深浅不同的楔形光束从同一点密集铺向四面 | 强化技能生效时从角色身后展开整圈光束 |
| MSK114 | [`vfx/sparks/spark_flying_slivers`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_flying_slivers.png) | 长短不齐的细条从中心向外放射，亮端分散在外侧 | 金属碰撞时沿命中点向外抛出一圈细火星 |
| MSK115 | [`vfx/sparks/spark_four_point_glint`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_four_point_glint.png) | 白亮四角星腰部内凹，四端拉成极细尖线 | 暴击瞬间在伤口上闪出紧凑的四角星 |
| MSK122 | [`vfx/sparks/spark_ragged_flash`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_ragged_flash.png) | 饱和亮斑向外刺出六根长短不一的尖芒，根部有碎光 | 重炮正面命中时快速点亮弹着点 |
| MSK208 | [`vfx/sparks/spark_droplet_cluster`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_droplet_cluster.png) | 一团粘连的软边圆滴旁散着大小不一的小液珠 | 水球破裂时将液滴向受击者两侧抛散 |
| MSK224 | [`vfx/sparks/spark_knotted_orb`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_knotted_orb.png) | 细亮弧线层层绕向中心，交点形成发光的结 | 奥术弹蓄力时在掌心缓慢转动光结 |
| MSK231 | [`vfx/sparks/spark_flame_satellite`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_flame_satellite.png) | 轻薄火丝包住一团亮焰，左上方分离出一颗小火团 | 火球炸裂时在大团火焰旁甩出余烬 |
| MSK242 | [`vfx/sparks/spark_tilted_glint`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_tilted_glint.png) | 柔光圆核被一条微微上扬的长尖光线贯穿 | 刀刃出鞘时让斜向高光沿刃口滑过 |
| MSK255 | [`vfx/sparks/spark_licking_flare`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_licking_flare.png) | 高亮中心伸出多股扭曲火舌，细尖逐渐淡出 | 火属性普攻擦过护甲时溅起一簇短焰 |
| MSK266 | [`vfx/sparks/spark_charged_splinters`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_charged_splinters.png) | 空心尖片从亮核向外迸射，碎片边缘带一圈柔光 | 雷枪打碎护盾时让带电碎片向外飞散 |
| MSK293 | [`vfx/sparks/spark_crosshair_glint`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_crosshair_glint.png) | 斜交的四道长芒穿过两个细圆，中心凝成光点 | 狙击锁定完成时在准星中央短闪 |
| MSK300 | [`vfx/sparks/spark_soft_whorl`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_soft_whorl.png) | 三道宽软光带旋向一处暗心，尾部逐渐模糊 | 风灵弹消散时缩成一朵小气旋 |
| MSK318 | [`vfx/sparks/spark_axial_star`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_axial_star.png) | 小亮核伸出水平和垂直的四条细长光芒 | 治疗生效时沿角色轮廓依次闪出细小星点 |

### `decals/`

[查看地面贴花预览](vfx_previews/decals.png) · 20 张

| 编号 | 贴图 ID | 视觉描述 | 推荐用法 |
| :--- | :--- | :--- | :--- |
| EFK061 | [`vfx/decals/decal_fractured_core`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_fractured_core.png) | 暗色凹坑之间穿过数条亮裂纹，圆形外缘逐渐消散 | 标记重击过后地面短暂残留的冲击坑 |
| EFK074 | [`vfx/decals/decal_churning_pool`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_churning_pool.png) | 细密泡沫沿不规则水纹翻卷，越接近圆周越淡 | 铺在减速水洼表面并缓慢旋转 |
| EFK186 | [`vfx/decals/decal_frost_hex`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_frost_hex.png) | 六边形冰面中央有密集碎晶，边缘结成一圈亮霜 | 沿冰墙落点依次铺出冻结地块 |
| EFK197 | [`vfx/decals/decal_flecked_patch`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_flecked_patch.png) | 疏密不均的颗粒成团散布，外围渐散成细小斑点 | 在毒液爆裂处留下斑驳的腐蚀区 |
| EFK202 | [`vfx/decals/decal_broken_tiles`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_broken_tiles.png) | 大小不一的多边形碎块拼成圆斑，块面明暗交替 | 让地震技能脚下的石板显出破裂纹理 |
| EFK213 | [`vfx/decals/decal_ember_pockets`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_ember_pockets.png) | 一枚灼亮中心周围散落数簇发光余烬 | 火球炸开后保留数个逐渐熄灭的灼热点 |
| EFK247 | [`vfx/decals/decal_vortex_pool`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_vortex_pool.png) | 细碎水线朝中央螺旋聚拢，外沿形成清晰圆盘 | 用作向中心牵引敌人的漩涡水面 |
| MSK016 | [`vfx/decals/decal_scattered_clods`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_scattered_clods.png) | 数块棱角分明的泥片之间散布细碎斑点，空隙较大 | 岩拳砸地后在落点四周散布碎土 |
| MSK018 | [`vfx/decals/decal_dense_splatter`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_dense_splatter.png) | 大片相连的斑块向四周溅出大小不同的圆滴 | 毒瓶破裂时在中心铺出积液，周围保留溅点 |
| MSK063 | [`vfx/decals/decal_frost_fissures`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_frost_fissures.png) | 两条细亮折纹从中部向外分叉，外围薄雾逐渐消散 | 冰封地面即将碎裂时让裂纹先从雾里显出 |
| MSK177 | [`vfx/decals/decal_branching_fault`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_branching_fault.png) | 数条锯齿状细裂缝在下方交汇成一块明亮豁口 | 熔岩重击后从主裂口向周围分支透出地火 |
| MSK200 | [`vfx/decals/decal_veined_fracture`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_veined_fracture.png) | 弯折分叉的细白裂线分布在近圆形区域内，线间留出大片空隙 | 雷击落地后让电裂纹在石面上快速熄灭 |
| MSK207 | [`vfx/decals/decal_charred_plates`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_charred_plates.png) | 破碎的亮斑围成两块弯曲斑片，边缘带尖角和孔洞 | 陨火砸落后给弹坑两侧留下破碎焦斑 |
| MSK214 | [`vfx/decals/decal_drag_scrape`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_drag_scrape.png) | 几束斜向划痕穿过一小片亮斑，四周散出极细刮屑 | 冲刺急停时沿滑行方向在脚下留出擦痕 |
| MSK215 | [`vfx/decals/decal_ink_blot`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_ink_blot.png) | 中心为连片的浓厚墨斑，边缘飞溅出细点和不规则刷痕 | 毒囊破裂后在落点铺开一滩浓液 |
| MSK229 | [`vfx/decals/decal_honeycomb_tiles`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_honeycomb_tiles.png) | 六枚空心六边形与中央一格拼成七格蜂巢 | 机械护盾展开时在地面投出相连的能量板块 |
| MSK233 | [`vfx/decals/decal_shattered_diamond`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_shattered_diamond.png) | 碎裂亮线在中央围出菱形，四角向外延伸出长裂隙 | 冰锤砸地后留下沿四个方向崩开的冰面 |
| MSK268 | [`vfx/decals/decal_liquid_vortex`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_liquid_vortex.png) | 明暗水纹卷成双臂旋涡，最外层甩出零散液痕 | 减速水潭持续期间，让池面漩纹绕落点缓转 |
| MSK287 | [`vfx/decals/decal_overlapping_pools`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_overlapping_pools.png) | 两道边缘起伏的闭合斑痕斜向交叠，轮廓有多层明暗带 | 腐蚀弹连续落地时表现相邻两滩酸液的扩散边缘 |
| MSK290 | [`vfx/decals/decal_layered_bloom`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/decals/decal_layered_bloom.png) | 放射花瓣外沿叠有数层不规则暗边，花心紧密聚拢 | 自然系治疗落点留下逐渐淡去的花印 |
