# 凋零骷髅 · 焦骨熔岩特效验收

[贴图索引](vfx_assets_index.md) · [特效 JSON](../fullmod/src/client/resources/assets/mobarena/vfx/wither_skeleton.json) · [职业数据](../fullmod/src/main/resources/data/mobarena/mobarena/professions/wither_skeleton.json)

本次覆盖普攻、被动、四个主动技能，共 11 个阶段、35 个图层定义、33 张不同贴图。表格中的短 ID 可直接打开 PNG。游戏内完整路径为 `mobarena:textures/<短 ID>.png`。图层只使用 `slashes`、`rings`、`noises`、`beams` 和 `sparks`。落剑与围栏立柱保留实体几何。

## 靶场录制顺序

时间从表中写明的动作或判定开始。服务端先决定位置与有效期，客户端在这段时间内播放缓动曲线。录像以 60 帧每秒计，0.12 秒约 7 帧、0.24 秒约 14 帧、0.25 秒 15 帧、0.35 秒 21 帧。

| 动作 | 位置与时机 | 录制时观察 |
| --- | --- | --- |
| 普攻和焦骨凋刃 | 挥剑刀光尺寸为服务端挥剑距离的 1.30 倍。无加成时平面判定仍按 2.7 + 0.65 = 3.35 格，只有美术放大。确认命中后在目标中心闪 0.12 秒 | 空挥只有两层刃光。命中有 41° 斜十字和 3 颗火星。十字沿视线前移 0.78 格，投影中心保持在受击点。被动凋零通常持续 3 秒，每约 0.165 秒升一缕黑褐焦烟，最多同时 4 缕。净化、死亡或失去视野后检查是否残留 |
| 1 · 残月炭斩 | 0.25 秒后取实际释放中心，半径 3.4 格。外刃向内加厚到 1.9 倍，亮刃在 0.24 秒内转完 360°，刮痕在 0.35 秒内溶解 | 移动中释放，确认扫过脚下近身目标，外沿同时出现一圈短促的熔岩光，结束后只留暗红刮痕。对比空放与命中多个靶子的持续时间 |
| 2 · 卸刃回斩 | 身前光幕随人转向，最长 0.55 秒。格挡控制可提前反刺。反刺沿实时朝向刺出 4.2 格，外侧丝带横向最远 1.35 格 | 转向后观察单道剑气和尖端星芒。命中才有横向十字。职业文案仍写 0.75 秒，实测验收按服务端 `tickWitherParry` 的反刺时间 |
| 3 · 烬锋突刺 | 标称 5.25 格、0.40 秒，沿实际移动路径分段铺设。落地半径 2.25 格，0.25 秒内扩张并溶解 | 对比短距、完整距离和被打断。橙红芯沿前进方向流动。成功落地后向外迸出 8 颗火星。服务端未通过落地检查时不播放爆环 |
| 4 · 画地死斗 | 锁定距离 5 格，0.45 秒落剑，焦土半径 1 格。决斗场以双方中点为中心，半径 4.6 格，通常持续 4 秒 | 对比移动靶、正常结束和提前击杀。落剑后立即铺开一圈暗红底、橙金边的熔岩波纹，在 0.42 秒内消散。剑身约 0.60 秒淡出。围栏在 0.24 秒内升起，正常结束前最后 0.35 秒向下坍缩并溶解。提前结束则从当前进度收尾。直接击杀时以服务端是否创建围栏为准 |

## 三段式 Color Ramp

所有贴图用 Alpha Blend。主遮罩占 70%，流动噪声占 30%，混合强度在 0.42 至 0.80 之间用 smoothstep 从暗部过渡到主体。超过各行阈值才混入高光，阈值为 1 时关闭高光。以下是 [片元着色器](../fullmod/src/client/resources/assets/mobarena/shaders/core/vfx_stylized.fsh) 实际使用的配置。

| 色阶 ID | 暗部 | 主体 | 高光 | 高光阈值 |
| --- | --- | --- | --- | --- |
| `soot` | `#1A0E0E` | `#5C1108` | `#FFF3CC` | 1（关闭） |
| `crust` | `#1A0E0E` | `#FF4500` | `#FFF3CC` | 1（关闭） |
| `lava` | `#5C1108` | `#FF4500` | `#FFF3CC` | 1（关闭） |
| `ember` | `#5C1108` | `#FF7B00` | `#FFF3CC` | 0.972 |
| `edge` | `#FF4500` | `#FF7B00` | `#FFF3CC` | 0.934 |
| `hotSteel` | `#5C1108` | `#FF5500` | `#FFF3CC` | 1（关闭） |
| `hotBlade` | `#FF5500` | `#FF8800` | `#FFF3CC` | 0.972 |
| `bladeTip` | `#5C1108` | `#FF8800` | `#FFF3CC` | 0.972 |
| `swingEdge` | `#FF4E00` | `#FF8800` | `#FFF3CC` | 0.972 |

## 图层与贴图

`$radius` 绑定判定半径，`$length` 绑定服务端反刺向量长度或相邻突进采样点间的实际距离。`$duration` 取架剑或焦烟的剩余时长。围栏的 `duration=1` 是归一化曲线域，由服务端死斗时间驱动。所有缩放、旋转、透明度和溶解均用缓动或常量，匀速 UV 只负责纹理流动。

### 普攻挥剑 · `basic`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 焦红刀背 | [`vfx/slashes/slash_sabre_striations`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_sabre_striations.png) | [`vfx/noises/noise_raking_flames`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_raking_flames.png) | `hotSteel` | 0.17 |
| 橙红刃锋 | [`vfx/slashes/slash_razor_crescent`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_razor_crescent.png) | [`vfx/noises/noise_swept_clouds`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_swept_clouds.png) | `swingEdge` | 0.15 |

### 普攻命中 · `basicHit`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 斜十字 | [`vfx/sparks/spark_cross_flare`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_cross_flare.png) | [`vfx/noises/noise_perlin_mist`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_perlin_mist.png) | `hotSteel` | 0.12 |
| 细刃星芒 | [`vfx/sparks/spark_four_point_glint`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_four_point_glint.png) | [`vfx/noises/noise_rising_heat`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_rising_heat.png) | `hotBlade` | 0.12 |
| 飞溅火星 ×3 | [`vfx/sparks/spark_tilted_glint`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_tilted_glint.png) | [`vfx/noises/noise_fbm_grit`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_fbm_grit.png) | `ember` | 0.12 |

### 焦骨凋刃 · `soot`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 附着焦烟 | [`vfx/sparks/spark_veiled_wisp`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_veiled_wisp.png) | [`vfx/noises/noise_warped_vapor`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_warped_vapor.png) | `soot` | ≤ 0.64 |

### 残月炭斩 · `edge`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 残月底刃 | [`vfx/slashes/slash_comet_sweep`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_comet_sweep.png) | [`vfx/noises/noise_raking_flames`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_raking_flames.png) | `hotSteel` | 0.24 |
| 旋转亮刃 | [`vfx/slashes/slash_layered_whirl`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_layered_whirl.png) | [`vfx/noises/noise_ribbon_current`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_ribbon_current.png) | `hotBlade` | 0.24 |
| 外沿亮环 | [`vfx/rings/ring_rim_falloff`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_rim_falloff.png) | [`vfx/noises/noise_raking_flames`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_raking_flames.png) | `bladeTip` | 0.24 |
| 地面刮痕 | [`vfx/rings/ring_grit_rim`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_grit_rim.png) | [`vfx/noises/noise_dry_brush`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_dry_brush.png) | `soot` | 0.35 |

### 卸刃回斩 · 架剑 · `guard`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 暗火底幕 | [`vfx/noises/noise_rising_heat`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_rising_heat.png) | [`vfx/noises/noise_smoke_wisps`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_smoke_wisps.png) | `soot` | ≤ 0.55 |
| 弧形刃面 | [`vfx/slashes/slash_broad_arch`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/slashes/slash_broad_arch.png) | [`vfx/noises/noise_rising_heat`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_rising_heat.png) | `lava` | ≤ 0.55 |
| 呼吸边光 | [`vfx/beams/beam_sustained_ray`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_sustained_ray.png) | [`vfx/noises/noise_wind_threads`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_wind_threads.png) | `ember` | ≤ 0.55 |

### 卸刃回斩 · 反刺 · `riposte`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 穿刺暗部 | [`vfx/beams/beam_sustained_ray`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_sustained_ray.png) | [`vfx/noises/noise_raking_flames`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_raking_flames.png) | `crust` | 0.28 |
| 流动剑芯 | [`vfx/beams/beam_sustained_ray`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_sustained_ray.png) | [`vfx/noises/noise_braided_streams`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_braided_streams.png) | `ember` | 0.26 |
| 破风带 | [`vfx/beams/beam_sustained_ray`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_sustained_ray.png) | [`vfx/noises/noise_wind_threads`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_wind_threads.png) | `ember` | 0.26 |
| 对侧破风带 | [`vfx/beams/beam_sustained_ray`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_sustained_ray.png) | [`vfx/noises/noise_wind_threads`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_wind_threads.png) | `ember` | 0.26 |
| 尖端星芒 | [`vfx/sparks/spark_four_point_glint`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_four_point_glint.png) | [`vfx/noises/noise_fbm_grit`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_fbm_grit.png) | `edge` | 0.26 |

### 卸刃回斩 · 命中 · `riposteHit`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 横十字 | [`vfx/sparks/spark_cross_flare`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_cross_flare.png) | [`vfx/noises/noise_perlin_mist`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_perlin_mist.png) | `lava` | 0.16 |
| 中心亮点 | [`vfx/sparks/spark_four_point_glint`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_four_point_glint.png) | [`vfx/noises/noise_rising_heat`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_rising_heat.png) | `edge` | 0.14 |

### 烬锋突刺 · 路径 · `trail`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 炭黑拖尾 | [`vfx/beams/beam_sustained_ray`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_sustained_ray.png) | [`vfx/noises/noise_swept_clouds`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_swept_clouds.png) | `soot` | 0.32 |
| 熔岩芯 | [`vfx/beams/beam_sustained_ray`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_sustained_ray.png) | [`vfx/noises/noise_raking_flames`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_raking_flames.png) | `lava` | 0.26 |

### 烬锋突刺 · 落地 · `landing`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 内渐变 | [`vfx/rings/ring_rim_falloff`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_rim_falloff.png) | [`vfx/noises/noise_swept_clouds`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_swept_clouds.png) | `crust` | 0.25 |
| 冲击边缘 | [`vfx/rings/ring_double_lip`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_double_lip.png) | [`vfx/noises/noise_raking_flames`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_raking_flames.png) | `ember` | 0.25 |
| 细长火星 ×8 | [`vfx/sparks/spark_tilted_glint`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_tilted_glint.png) | [`vfx/noises/noise_fbm_grit`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_fbm_grit.png) | `edge` | 0.25 |

### 画地死斗 · 落剑 · `sentence`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 焦土 | [`vfx/noises/noise_fracture_shadows`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_fracture_shadows.png) | [`vfx/noises/noise_eroded_rills`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_eroded_rills.png) | `soot` | 1.33 |
| 熔岩裂纹 | [`vfx/noises/noise_hairline_fissures`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_hairline_fissures.png) | [`vfx/noises/noise_molten_channels`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_molten_channels.png) | `ember` | 1.33 |
| 落剑波纹 · 暗红浪底 | [`vfx/rings/ring_erupting_corona`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_erupting_corona.png) | [`vfx/noises/noise_molten_channels`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_molten_channels.png) | `lava` | 0.42 |
| 落剑波纹 · 橙金浪尖 | [`vfx/rings/ring_rim_falloff`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_rim_falloff.png) | [`vfx/noises/noise_rising_heat`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_rising_heat.png) | `ember` | 0.42 |
| 黑红爆裂 | [`vfx/sparks/spark_ember_bloom`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_ember_bloom.png) | [`vfx/noises/noise_rising_heat`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_rising_heat.png) | `crust` | 0.56 |
| 卷焰 | [`vfx/sparks/spark_curling_flame`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/sparks/spark_curling_flame.png) | [`vfx/noises/noise_ghost_flame`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_ghost_flame.png) | `lava` | 0.69 |

### 画地死斗 · 围栏 · `duel`

| 图层 | 主贴图 | 噪声 | 色阶 | 时长（秒） |
| --- | --- | --- | --- | --- |
| 暗火墙 | [`vfx/noises/noise_ghost_flame`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_ghost_flame.png) | [`vfx/noises/noise_rising_heat`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_rising_heat.png) | `crust` | 随场地 |
| 流动锁链 | [`vfx/beams/beam_square_chain`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_square_chain.png) | [`vfx/noises/noise_molten_channels`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_molten_channels.png) | `lava` | 随场地 |
| 链上细光 | [`vfx/beams/beam_sustained_ray`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/beams/beam_sustained_ray.png) | [`vfx/noises/noise_rising_heat`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_rising_heat.png) | `ember` | 随场地 |
| 贴地雾带 | [`vfx/rings/ring_rim_falloff`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/rings/ring_rim_falloff.png) | [`vfx/noises/noise_warped_vapor`](../fullmod/src/client/resources/assets/mobarena/textures/vfx/noises/noise_warped_vapor.png) | `soot` | 随场地 |

## 验证范围

对 35 层逐层取 41 个时刻，以 673 × 673 的 UV 网格采样。单层可见主遮罩内，进入高光混合的最大比例约 1.734%，出现在反刺剑芯。采样在透明度淡出和溶解前进行，未计入镜头透视、遮挡和多层叠加。本轮保留已验收的 2、3 技能和 4 技能围栏，只复核普攻、1 技能与 4 技能落剑。

在相同尺寸下，每 5 毫秒对刀光的真实贴图、色阶、溶解和透明度进行采样，按 Rec. 709 权重计算的普攻平均亮度提高约 30%。1 技能外侧 10% 半径内，扫过后第 80 毫秒的平均不透明度从 36% 提高至 69%。这是对渲染输入的估算，最终可见度以俯视角实机为准。

验收时双端需使用同一构建。服务端发出普攻挥剑向量、首次判定中心和被动状态，客户端负责贴图、姿态跟随和消散。
