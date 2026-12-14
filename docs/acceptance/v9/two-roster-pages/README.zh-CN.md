# 前两页英雄技能试玩 · Fabric 0.9.0-alpha.6

本批按标准名册每页 8 位选取。第一组是蜜蜂、烈焰人、洞穴蜘蛛、闪电苦力怕、苦力怕、溺尸、远古守卫者和末影龙。第二组是末影人、恶魂、守卫者、铁傀儡、杀人兔、岩浆怪、变异巨尸和熊猫。窗口高度会影响选角界面的实际分页。

这 16 位英雄有 64 个常规主动技能、5 个变招、24 个被动及关联触发和 16 种普攻。蜜蜂 R 沿用上一版实机通过的甩尾、五针、蜂巢和护盾，其余 108 项有独立的动作配置。逐招表中的一个 tick 为 50 毫秒。[109 项逐招表](skill-matrix.zh-CN.md) · [用户提供的制作准则与结构图](../../../design-bundles/skill-frame-guidelines/vfx-and-frame-timing-guidelines.zh-CN.md) · [蜜蜂 R 实机对照](../bee-sting-and-creepers/README.zh-CN.md)

两名静音客户端在最终构建里拍摄了 69 个基础主动和变招。每项都有服务器确认的释放和对应的观察端实机帧。图册给出了截图中的可见细节，以及单张图难以分辨的部分。[打开逐招实机图册](in-game/README.zh-CN.md) · [第一页总览](in-game/page-1.jpg) · [第二页总览](in-game/page-2.jpg)

## 进练习场后可以对照的细节

68 个改造主动与变招均通过动作曲线测试。标准预警、借用原区域计时的预警、蓄力和引导分别有对应的时钟断言。细看材质规则、打断与缓冲的测试范围，可对照[十二项验收记录](guideline-review.zh-CN.md)。

独立练习服使用真实键鼠输入验证了打断与连招。蜜蜂 Q 起手后第 2 tick 遭嘲讽，保留资源且只受短罚；成功施放后预输入的 W 在 Q 生效后第 4 tick 位移。溺尸 Q 在第 8 tick 命中。溺尸 R 只扣一次 23 法力、播放一次出手，后续四次命中间隔各 15 tick。闪电苦力怕 Q 第 19 tick 按 Esc 后进入 160 tick 冷却，木桩生命保持满值。[各轮实测与原始记录](native-inputs/README.zh-CN.md) · [蓄力实机帧](native-inputs/charged-creeper-windup.png)

| 操作 | 观察点 |
| --- | --- |
| 蜜蜂先放 Q，再用 W 拉开距离 | 花粉从花粉篮散出。试着在 Q 出手时提前按下下一招，观察它在技能允许的帧衔接。 |
| 普通和闪电苦力怕面对同一方向开 R | 前后左右的十字与斜向的 X 保留各自的预警和真实命中范围。Q 依旧可以满蓄自动释放，按 Esc 或普攻取消后进入冷却。 |
| 用末影龙的空中吐息和落地撕咬攻击同一目标 | 吐息从口部接向着地点，地面的獠牙沿撕咬方向出现。 |
| 用守卫者 R 对着多个敌人施法，再用恶魂 Q 和 W 比较 | 守卫者沿服务端选定的路径折射。恶魂的真假弹在飞行中维持相同外观，在真实碰撞时分出效果。 |
| 用变异巨尸 R 连续选点，再用岩浆怪 R 测内圈 | 每一跳单独表现实际落点。岩浆的环形边界保留中央安全区。 |
| 观察熊猫 W、铁傀儡的护盾和远古守卫者的墙 | 太极纹在脚下展开，铁傀儡的护臂跟随受保护者，海晶墙的轮廓随实际墙格出现与消失。 |

## 跨电脑接续

开发分支为 `codex/v7-arena-geometry`，两端使用 Minecraft 1.21.11 和 Java 21。时序作者为 `fullmod/tools/page_frame_profiles.py`，四组场景作者为 `fullmod/art/page_timing_fx_a.py` 到 `page_timing_fx_d.py`。名册生成后再生成技能场景。普攻和技能读取同一套四阶段配置，服务端负责结算及打断，客户端通过真实施法、区域、命中和收益事件绘制动作与特效。

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.6.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.6.mrpack) · [验证记录](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.9.0-alpha.6.json) · [世界与玩家进度](../../../../fullmod/checkpoint/manifest.json)
