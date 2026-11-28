# 08 蜜蜂 R「舍命护巢针（`sting`）」技能特效、动作与帧节奏实现规格书

> 本文档针对 `08 蜜蜂` 大招 **R「舍命护巢针」** 的实机表现痛点，给出可直接落地的**视觉参照图、三拍帧级时序（20 TPS）、双系统 VFX 几何与 Shader 实现、180° 甩尾动作关键帧、以及打击感音效参数**，同时作为《MobArena 技能特效及前摇后摇开发准则》的首个标杆改造范例。

---

## 一、技能机制与 v8 数值定稿

- **技能定位**：软辅反切保核大招（强击退突进刺客 + 为周围友军绽放高额蜂巢护盾）
- **核心代价与消耗**：消耗 `50` 点生命（生命不足无法施放）+ `20` 点法力｜冷却 `18 秒`
- **双区域独立判定**：
  1. **前向攻击扇形（攻）**：长 `3.8 格`、夹角 `70°`、前摇 `0.25 秒（5 tick）`——对敌人造成 `85/110/135/160`（`+45% AP`）魔法伤害、**强力击退**并附加 **2 层「毒伤」**（持续 2.5 秒）。
  2. **自身周围守护圆（守）**：半径 `5.0 格`——为范围内所有友方队友套上 `125/160/195/230`（`+38% AP`）白盾（持续 3 秒），施放后自身附加 3 秒「失针」。

---

## 二、原实机表现 5 大痛点 vs 优化后视觉参照图

### 2.1 原实机核心问题
1. **黑塑料折扇**：7 条高不透明度纯黑平头长方条 + 实心黑扇骨，缺乏穿刺锋芒与发光通透感。
2. **生物朝向拧巴**：特效直接从蜜蜂脸部前喷，没有体现「尾针蛰刺」。
3. **毒伤绿被压死**：翠绿毒效被黑条遮盖，无法一眼读出 2 层毒伤。
4. **粒子脏乱扎眼**：黄块插 4 个白尖锥的“海星/苍耳”浮在黑扇上，与攻防语义冲突。
5. **孤立螺母圆圈**：14 个离散黄色六角形静态摆成一圈，缺少精确 5 格边界线与扩散涟漪动感。

### 2.2 优化后实机预期参照图（`art-concepts-v8-updates/08-bee-r-ingame-vfx-reference.jpg`）

![08 蜜蜂 R 实机预期特效参照图](art-concepts-v8-updates/08-bee-r-ingame-vfx-reference.jpg)

> **实机动作对齐备注**：参照图重点锁定**「黑金→毒翠尖锥尾针扇 + 弧形白金击退前沿 + 5 格无接缝蜂巢径向光带」**的材质与色彩层次；**客户端实际播放动作时，必须在 `0~5 tick` 前摇内将蜜蜂 `root.yaw` 旋转 `180°`（甩尾朝向施法方向）**，确保尾针扇严格自蜜蜂尾部刺出，避免“从脸喷针”。

---

## 三、三拍帧级时间轴（20 TPS · `1 tick = 50ms`）

![08 蜜蜂 R 三拍帧级时序图](image/bee-r-vfx-timeline.png)

```plantuml
@startuml bee-r-vfx-timeline
!theme plain
skinparam defaultFontName "PingFang SC"
skinparam shadowing false
skinparam roundcorner 8

title 08 蜜蜂 R「舍命护巢针」三拍帧级时序与双系统同步（20 TPS / 1 tick = 50ms）

robust "蜜蜂本体动作" as Anim
robust "前方毒针扇(3.8格/70°)" as Cone
robust "5格蜂巢盾圈(Ground Decal)" as Ring
robust "音效与镜头反馈" as Audio

@0
Anim is "前摇蓄势\n翘腹+180°甩尾准备"
Cone is "地面纤细扇形预警\n(由内向外填充)"
Ring is "外缘5格金环淡入"
Audio is "高频振翅+蓄毒轻嘶"

@5
Anim is "爆刺瞬间\n尾针猛扎前推"
Cone is "尖锥黑金翠毒针波\n+白金击退弧前沿\n+翠绿毒滴飞溅"
Ring is "无缝蜂巢波纹\n自脚下启动扩扫"
Audio is "刺击瞬态+击退重音\n(命中75ms顿帧+140ms微震)"

@8
Anim is "收招回正\n(可移动取消尾帧)"
Cone is "毒针残影渐隐\n毒滴落地消散"
Ring is "蜂巢波纹扫满5格\n友军触发六角盾片"
Audio is "温暖蜂巢和弦\n+友军套盾叮铃"

@18
Anim is "恢复待机悬停"
Cone is "特效结束"
Ring is "外环柔和淡出结束"
Audio is "尾音结束"
@enduml
```

| 阶段 | Tick 范围 | 时长 | 允许取消权 | 服务端与客户端核心职责 |
| :--- | :---: | :---: | :--- | :--- |
| **① Windup 前摇预警** | `0 ~ 5` | `250ms` | 锁定施法方向；仅硬控打断（耗血与 CD 在进入 Active 时结算） | 地面绘制纤细 70°/3.8 格预警扇由内向外填充；蜜蜂迅速回旋 `180°` 翘腹聚光 |
| **② Active 爆刺生效** | `5 ~ 8` | `150ms` | 不可移动取消；支持 `150ms` 输入缓冲预读下招 | Tick 5 权威判定扇形伤害/击退/2 层毒伤 + 5 格友军套盾，广播 `HitConfirmS2CPacket`；爆出尖锥尾针波与冲击前沿弧 |
| **③ Recovery 硬直后摇** | `8 ~ 11` | `150ms` | 不可普攻/移动（可用 W 振翅闪避取消） | 蜜蜂回转 `180°` 回正躯干；5 格蜂巢波纹向外扫过草地并触发友军脚底盾片 |
| **④ Cancelable 尾帧** | `11 ~ 18` | `350ms` | **允许任意移动/普攻/技能立即取消** | 毒针残影与 5 格金环平滑淡出，恢复悬浮待机 |

---

## 四、双系统特效渲染规格（Fabric 自定义管线落地指南）

### 4.1 系统 A：前方 3.8 格 / 70°「黑金翠毒尾针扇」（攻）
- **几何结构（弃用平头黑矩形条）**：
  - 主结构由 **5 根呈箭头梯度排布的细长菱锥（Tapered Diamond Spear）** 构成：中心主针长 `3.8 格`、左右内侧针长 `3.1 格`（`±17°`）、左右外侧针长 `2.4 格`（`±33°`），底部原点收束于蜜蜂尾针尖（`Y + 0.55`），**彻底去掉扇底实心黑扇骨**。
  - 外沿冲击前沿：在 `r = 0.8 → 3.8 格` 在 `120ms` 内极速扫出一条弯弧形 **白金击退前沿 Ribbon（`#FFF8DC → #FFD447`）**，明确传达“强击退”。
- **材质与混合模式**：
  - **严禁大面积 `Alpha-Blend` 实心黑**！每根尖锥拆为双层：
    - 内芯骨架（`Alpha-Blend`，占宽仅 **15%**）：深黑曜暗墨 `#141218`，锚定视觉重量；
    - 外鞘刃风（`Additive` 叠加发光 + 独立 Bloom，占宽 **85%**）：由针根暖金 `#FFD447` 经锐白高亮过渡至针尖与外缘的 **荧光毒翠 `#4DFF73`**，沿 V 轴做高速前冲 UV 滚动（`scrollSpeed = 4.2`）。
- **毒液与花粉分离粒子**：
  - 随尖锥向外抛洒 **10~14 颗小型荧光翠绿立方毒滴（`0.08~0.14 格`）**，抛物线落地后做 `200ms` 淡出小毒点，彻底避免与花粉混杂。

### 4.2 系统 B：半径 5 格「无缝蜂巢径向盾波」（守）
- **贴地贴花（Ground Decal，弃用 14 个孤立黄六角形）**：
  - 绘制一张贴地（`Y + 0.04`，开启多边形偏移防 Z-fighting）的 `10×10 格` 方形 Quad，采样 **无缝平铺六角蜂巢灰度纹理**（`honeycomb_tile.png`）配合 `Additive` 混合。
  - **GLSL 径向涟漪遮罩核心逻辑**：
    ```glsl
    // uvCentered in [-1, 1], dist = length(uvCentered) -> 1.0 对应 5.0 格边界
    float dist = length(uvCentered);
    float outerBorder = smoothstep(0.96, 0.985, dist) * (1.0 - smoothstep(0.99, 1.0, dist));
    // uProgress 从 0.0 -> 1.0 (持续 600ms)，形成宽度 0.28 的发光蜂巢扫波
    float waveMask = smoothstep(uProgress - 0.28, uProgress - 0.04, dist)
                   * (1.0 - smoothstep(uProgress, uProgress + 0.05, dist));
    float hexLine = texture(uHoneycombTex, uvCentered * 5.5).r;
    float alpha = (outerBorder * 0.85 + waveMask * hexLine * 0.75) * (1.0 - smoothstep(0.75, 1.0, uProgress));
    vec3 color = mix(vec3(1.0, 0.83, 0.28), vec3(0.45, 1.0, 0.58), waveMask * 0.22);
    ```
- **友军命中套盾反馈（弃用带刺海星）**：
  - 当波纹扫过 5 格内友军瞬间，在友军身侧生成 **4 片轻盈半透明金白六角蜂巢片** 短暂贴身浮现（`300ms` 淡入为通用白盾轮廓），同时飘起 6~8 颗极细小的**暖金方点花粉与 2~3 枚翠绿 `+` 治愈星辉**。

---

## 五、蜜蜂本体甩尾关键帧与打击感 JSON 配置参考

### 5.1 甩尾动作关键帧（`player_actions.json` 兼容格式）
```json
{
  "presentation": {
    "animation": {
      "duration": 18,
      "angleUnit": "degrees",
      "keyframes": [
        { "time": 0.00, "root": { "yaw": 0,   "pitch": 0,   "y": 0.00 } },
        { "time": 0.22, "root": { "yaw": 165, "pitch": 22,  "y": 0.14 } },
        { "time": 0.30, "root": { "yaw": 180, "pitch": -18, "y": 0.06, "z": -0.25 } },
        { "time": 0.52, "root": { "yaw": 180, "pitch": -8,  "y": 0.08, "z": -0.10 } },
        { "time": 0.72, "root": { "yaw": 360, "pitch": 0,   "y": 0.02, "z": 0.00 } },
        { "time": 1.00, "root": { "yaw": 360, "pitch": 0,   "y": 0.00 } }
      ]
    }
  }
}
```
> 关键帧解读：`0.00 → 0.22`（前 4 tick）急转 165° 并昂头翘尾蓄势；`0.30`（第 5 tick 生效帧）锁死 180° 猛然压腹甩尾前扎（`z: -0.25` 视觉前突）；`0.52 → 0.72` 顺势转满 360° 丝滑回正。

### 5.2 打击感与三层音效配置（`presentation.feedback`）
```json
{
  "presentation": {
    "feedback": {
      "hitstopMs": 75,
      "cameraShake": { "amplitude": 0.16, "decay": 16.0, "frequency": 42.0, "durationMs": 140, "falloffBlocks": 14.0 },
      "groundAnchor": { "type": "cone_arc_and_hex_ripple", "color": "#FFD447", "accentColor": "#4DFF73", "radiusBlocks": 5.0 },
      "knockback": { "horizontal": 1.10, "verticalLift": 0.24, "wallSlamBonus": true },
      "soundLayers": {
        "cast": "mobarena:cast.bee_wing_frenzy_hiss",
        "transient": "mobarena:hit.stinger_pierce_snap",
        "sub": "mobarena:sub.honeycomb_warm_chord",
        "allyShieldCue": "mobarena:cue.honeycomb_ward_chime",
        "pitchVariance": [0.95, 1.05]
      }
    }
  }
}
```
