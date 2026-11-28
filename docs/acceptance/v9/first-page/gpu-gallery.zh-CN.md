# 英雄名册首页 · 实机效果

在本机独立的 Minecraft 练习场副本中取景，分辨率为 1280 × 720。点击图名可打开未裁剪的游戏原帧。每位英雄选择一项技能供美术验收。

| 英雄与技能 | 原帧中的观察点 |
| --- | --- |
| [蜜蜂 · 繁花之圃](images/close-flower-2.png) | 红、蓝、黄花体立在地面上方，亮金色花粉分布在不同高度，花间可见细小的闪光。 |
| [烈焰人 · 开炉大喷射](images/close-furnace-3.png) | 三股扇形焰流从角色向前喷出，白热火芯和橙色外焰之间可见深色碎片。 |
| [洞穴蜘蛛 · 剧毒爆脉](images/cave-final-progression-6.png) | 角色停在起点，放射蛛丝和弧线组成的网面沿施法方向移至角色前方。 |
| [闪电苦力怕 · 感电爆](images/close-electric-1.png) | 蓝白电弧从脚边分叉，外围是亮电点与被掀起的深色碎块。 |
| [苦力怕 · 火药爆](images/close-powder-2.png) | 爆点周围可见棱角分明的火药碎块、亮点与扩散光。 |
| [溺尸 · 掷锚戟](images/close-anchor-1.png) | 戟从上方砸向地面。下一帧段出现青色锚体、泡沫和波纹。[落点潮汐](images/close-anchor-2.png) |
| [远古守卫者 · 深海大潮眼](images/close-tide-2.png) | 青白色螺旋绕过较暗的海晶碎片，外沿有突起的晶体和水光。 |
| [末影龙 · 龙息](images/dragon-thick-breath-2.png) | 盘旋时，紫白色的龙息从张开的龙口沿施法方向射出，同时可见脱离主光束的紫色粒子。 |

## 末影龙的最终外观

![末影龙飞行实机全身](images/dragon-thick-flight-4.png)

近景可看到加厚的颅顶、紫色眼睛、双颌与齿列。从空中切换到栖落形态后，侧面能看到折翼沿背收拢、四肢落地。拍摄外观时用副本计分板隐藏了演员的白色名字。[最终龙头近景](images/dragon-thick-face.png) · [着地侧面](images/dragon-thick-ground-side.png)

使用同一台原生观察相机，从相同坐标与角度拍摄了改模前与最终成品，两帧的摆翼相位略有差异。[改模前](images/dragon-head-near-before.png) · [最终外观](images/dragon-head-near-final.png)

## 生命条

[同屏生命条](images/health-three-teams.png) 中，蜜蜂本人为绿色，同队牛为蓝色，敌方尸壳为红色。本人头顶显示取整后的 1056 / 1166。原生同步生命占 90.57%，在黑底内槽中水平测得绿色约占 90.3%。两侧生物的生命均为满值，彩色段实测约占 100%。画面中的独立“110”是蜜蜂刚承受的伤害飘字。[像素测量](health-pixel-measurement.json)

## 洞穴蜘蛛的两项对照

相机与角色在 R 的两张图中保持静止。同次施法第 2 tick 的网心 Z 为 1080.75，第 68 tick 已到 1089。两帧之间实测前移 8.25 格。[第 2 tick](images/cave-final-progression-1.png) · [第 68 tick](images/cave-final-progression-6.png)

同一近机位比较 W 时，裸地上腿部只有暗色残迹。R 的网面经过身下时，腿尖连出明亮黄绿丝线。远端角色的白色名字与红色血条之间留出间距。[网外 W](images/cave-final-w-off-2.png) · [网内 W](images/cave-final-w-on-1.png)

取景使用独立副本的 ActorA 和 ObserverC。施法经正常客户端与服务端技能入口执行。原图来自 Minecraft 主渲染目标，可从逐帧记录查看服务器技能序号、区域中心、相机位置、硬件、像素尺寸与对应截图。[原生逐帧记录](gpu-frames.json)
