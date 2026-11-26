# 原生玩家动作与默认时装

Fabric 0.5.1 的动作层仅负责客户端呈现。服务端接受普攻、施法或位移后发送语义 Cue；骨骼、握持物和时装不生成新的世界实体，不参与伤害、命中、地形碰撞或位移授权。它不依赖 Display、盔甲架或额外骨骼库。

## 当前实现

- 第三人称驱动玩家 `PlayerModel` 的头、躯干、双臂和双腿，整身转动由 `AvatarRenderer` 的姿态栈负责。挥斩、刺击、后空翻、举盾冲锋、翻滚、掀击、悬浮、吐息、引导和种植等使用不同动作曲线，不把所有技能替换成原版挥手。
- 第一人称使用相同的动作时间线，变换握持矩阵并绘制原生生物手、前肢或翼。没有手臂的方块/眼睛施法者使用其既有 3D 武器握柄，不额外添加人类假手。左右主手均有映射。
- 33 个职业均有初始默认时装，包含原生模型、变种与骑手组合图层。模型与材质复用本版本 Minecraft 自带资源；龙翼、凋零三首、触须、棘刺、铁臂和虫体等原版结构得到保留。
- 原生时装是可动视觉 rig，不改变玩家的碰撞箱、攻击距离或实体类型。末影龙等巨型生物被缩放为可用于玩家对战的外观，并不按原版巨型生物的体积判定战斗。
- 全 142 个主动/变招和 33 套职业武器有明确的动作绑定。普攻周期采用服务端接受的攻速周期，强化 family 更换动作；握柄本身使用静态 3D mesh，由连续姿态变换驱动，避免再次叠加旧六帧挥动。
- 动作使用本地单调帧时钟，暂停与短视觉顿帧不会倒退时间，也不冻结 tick、网络、输入或战斗规则。前摇保姿与释放动作有混合过渡；普通攻击与技能不需要服务端逐帧发送骨骼位置。

数据覆盖检查不等于游戏内视觉验收。33 个职业外观、第一/第三人称构图和动作与武器的握持贴合仍需真实 Minecraft 客户端检查，特别是原版非人形生物的骨骼比例。后续 v6 人形时装与人骑整体方案已归档，尚未替换当前外观实现。[v6 TODO](todo/hero-redesign-v6.zh-CN.md)

## 低空漂浮

`HeroHover` 在 0.5.1 中读取职业 `presentation.hover`，沿用协议 v4。它不是新增技能或 Buff，也不新增图标、玩家描述或属性。字段、默认值与数据包片段见[配置指南](datapack-fabric.zh-CN.md#低空漂浮)。

默认启用蜜蜂、烈焰人、恶魂、幻翼、凋零和末影龙。末影龙以精确 Buff ID `dragon_grounded` 停用漂浮；其它职业未启用时不施加偏移，`requiredBuff/disabledBuff` 只读取已存在的状态，不生成新状态。

服务端状态变化才发送可选 `hover_state(revision, entity, hero, active)`；客户端从目录取得高度和浮动参数，按本地帧时钟约 6 tick 平滑切换。世界中的整身根姿态、手持物与 Ribbon 拖尾须使用同一视觉抬高量，不能只把身体模型升起而将武器或拖尾留在脚下。服务器不逐帧发送模型位置，也不靠 Display 或盔甲架实现。

该效果不改变实体碰撞、重力、基础速度、普攻/技能的真实攻击原点，不允许越过地形或在空中真正悬停。GUI/PIP 展示不整体抬高，第一人称相机也不整体上移。死亡、隐身、观战、睡眠、游泳、骑乘、滑翔及击飞/位移表现期间抑制或避让漂浮，不叠加成额外位移或掩盖真实动作。

0.5.1 的构建与资源检查记录见[本版交接](handoff-fabric-0.5.1.zh-CN.md#构建与验证)。真实客户端还需检查默认六职业、栖落切相、Buff 条件变化、第一/第三人称、GUI、武器拖尾对齐及所有避让状态，0.5.0 静态报告和历史动作截图不覆盖这项新增功能。

## 数据包覆写

内置绑定位于 `fullmod/src/main/resources/assets/mobarena/player_actions.json`。日常制作数据包时，在职业技能定义中写 `presentation.animation`；它随服务器名册同步，不需要维护独立客户端平衡表。

```json
{
  "presentation": {
    "animation": {
      "profile": "great_slash",
      "duration": 24,
      "power": 1.15
    }
  }
}
```

`duration` 为 tick，释放动作的服务端语义 Cue 使用这个时长；普攻仍由实际攻速周期决定，技能前摇仍由服务端区域/技能的 delay 决定。`power` 仅调整姿势幅度，不修改伤害或范围。配置按字段继承内置动作，所以只写 `power` 不会丢失原 profile 与时长。时长优先级由服务端和客户端共享：旧 `presentation.animationTicks` 优先，其次 `presentation.animation.duration`，最后为内置时长；范围限制为 2–120 tick。

可选 profile：`punch`、`claw`、`slash`、`great_slash`、`thrust`、`bow`、`crossbow`、`throw`、`cast`、`breath`、`backflip`、`shield_charge`、`levitate`、`slam`、`uppercut`、`roar`、`guard`、`pull`、`spin`、`roll`、`burrow`、`plant`、`sweep`、`sneeze`、`sleep`、`blink`、`wingbeat`、`channel`。

普通与强化攻击可分别覆写 `weapon.presentation.animation` 和 `weapon.presentation.empoweredAnimation`，字段与上面相同。

### 自定义关键帧

需要新动作时，直接配置 2 到 64 个关键帧，不限于上述 profile。`time` 是归一化进度 0 到 1，区间使用平滑插值。默认角度单位为度；`angleUnit: "radians"` 改为弧度。

```json
{
  "presentation": {
    "animation": {
      "duration": 28,
      "angleUnit": "degrees",
      "keyframes": [
        {"time":0,"rightArm":{"pitch":0}},
        {"time":0.25,"rightArm":{"pitch":-145,"yaw":45},"body":{"yaw":-20}},
        {"time":0.55,"rightArm":{"pitch":-80,"yaw":-65,"z":-3},"body":{"yaw":30}},
        {"time":1,"rightArm":{"pitch":0},"body":{"yaw":0}}
      ]
    }
  }
}
```

骨骼名为 `head`、`body`、`rightArm`、`leftArm`、`rightLeg`、`leftLeg`；每个骨骼可使用 `x/y/z` 像素偏移与 `pitch/yaw/roll` 角度。它们是对原版行走姿态的增量，因此保留原版移动动画。`root` 表达整身变换，位置单位是方块，以身体高 0.9 方块处为转动中心；它只改变渲染，不移动实体。

未指定的骨骼量按零处理。每个关键帧应显式给出需要保持的骨骼量；关键帧不是稀疏继承表。客户端限制坐标、幅度、数量和非有限数值，非法关键帧回退到 profile，不执行数据包中的任意脚本。

## 默认外观

原生模型绑定清单为 `fullmod/src/main/resources/assets/mobarena/default_outfits.json`。新的职业可以使用现有生物 rig，并用自己的资源包材质：

```json
{
  "presentation": {
    "appearance": {
      "model": "wither_skeleton",
      "texture": "example:textures/entity/obsidian_knight.png",
      "scale": 1.05,
      "heightOffset": 0
    }
  }
}
```

`model` 取内置 26 个稳定生物 ID；不写时采用当前职业 ID。`texture` 必须存在于客户端资源包。`scale` 调整视觉尺寸，`heightOffset` 为向上的视觉偏移；`anchorPixels` 是模型脚部锚点，仅在作者确实了解所选 rig 时调整。增加全新的原生 rig 需要新的客户端模型适配器；自己的 JSON 物品模型则可以用下面的六骨骼绑定。

普通人形时装复制玩家骨骼的旋转与相对绑定位置；非人形生物将同一姿态映射到翼、前肢、尾巴、头、棘刺、触须、片层或身体节段。不能因此宣称人形骨骼与所有原版生物的独有骨骼完全一致。

现有装备暂存/恢复存档和 `skins` 稳定 ID 不在本轮另造选择系统。客户端默认外观不要求修改玩家的实际护甲槽。

### 六骨骼自定义模型与旧资源兼容

`presentation.appearance.parts` 可以把六个骨骼分别绑定到资源包 ItemModel selector。显式 `parts` 优先于默认 native rig；完整外观至少需要有效的 `head` 和 `body`，其余肢体可不绘制。

```json
{
  "presentation": {
    "appearance": {
      "parts": {
        "head": "example:outfit/knight/head",
        "body": "example:outfit/knight/body",
        "rightArm": "example:outfit/knight/right_arm",
        "leftArm": "example:outfit/knight/left_arm",
        "rightLeg": "example:outfit/knight/right_leg",
        "leftLeg": "example:outfit/knight/left_leg"
      }
    }
  }
}
```

例如头部 selector 文件是资源包的 `assets/example/items/outfit/knight/head.json`；它再引用对应 JSON 模型、纹理。模型以该骨骼的绑定轴点为局部原点，在 `NONE` 展示上下文绘制。第一人称取左右臂绑定，配合同一握持动作；非人形外观没有手臂资源时不添加人类假手。自定义模型应自行定义其握持位置与几何偏移，不能把整体身体模型直接当作手部模型。

未知职业仍可使用旧 `skins` 列表或原有 `outfit/<id>/body|left|right` 三段 selector；唯一 Avatar layer 将它们降级挂接到躯干、左臂、右臂，不另外生成世界实体。旧三段 body 包含的头与腿仍是同一段，不能分别驱动；需要完整六骨骼动作时，拆成 `parts`。原生 26 个职业的默认 rig 优先，切换到自定义六段外观请显式写 `parts`。资源包重载与服务器名册重载会清理旧绑定缓存。

## 生命周期与接口

根客户端入口调用 `PlayerActions.init()` 注册 Fabric 原生 Avatar render layer，并在语义包、客户端 tick、换世界与断线时调用 `cue(...)`、`tick()`、`clear()`。`clear(actor)` 清理单个玩家的动作与本机预测。`HeroAppearance` 换职业时也清理旧动作。

`PlayerActions.predictMobility(hero, skill, sequence)` 仅由经过本机可预测性检查的位移入口调用。服务端确认按玩家、英雄、技能和一秒租约接续同一视觉时间线；`rejectMobility(sequence)` 只清理匹配的预测姿势，不取消已经接受的技能。预测不产生命中、伤害或冷却。

`PlayerActions.sample(actor)` 提供不可变姿态；`rigSample(actor)` 给出左右主手映射后的姿态。`weaponOffset(actor, right, tip, partial)` 提供相对于玩家脚部的世界轴握柄/尖端，包含帧插值的躯干朝向，供原生 Ribbon renderer 追踪。

玩家模型每次应用前保存原姿态/可见性，并在下次 setup 前恢复；原生时装模型在每次提交时重新设置原版基姿态，避免渲染一个玩家污染后一个玩家。死亡、旁观、隐身、第一人称自身整身模型与超过 96 方块的时装不绘制。E 背包使用独立 PIP 场景，仍保留原版玩家预览，避免把世界时装提交到错误场景。本轮不更新 HTML。

## 验收边界

静态检查应分别记录名册动作覆盖、原版纹理引用、Mixin 目标签名与定向 Fabric 编译结果。真实客户端还应覆盖第一/第三人称、左右主手、高/低攻速、前摇中断、强化普攻、多技能连招、高延迟位移、世界切换、断线、死亡、隐身与 E 背包。没有运行真实客户端时，不把编译成功称为动作手感或原生模型显示验收通过。
