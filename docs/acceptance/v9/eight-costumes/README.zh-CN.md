# 八位英雄的默认时装 · Fabric 0.9.0-alpha.4

[八英雄模型总览](overview.jpg) · [游戏实拍图册](in-game/README.zh-CN.md) · [八张原始三视图](../../../art-concepts-v7-monsters/reference-updates/eight-heroes/)

每张对照图上半部分是本轮提供的参考图，下半部分用发布包对应的网格、骨骼、UV 和贴图渲染正面、侧面与背面。三个方向采用同一比例，方便比较侧面厚度和背面装具。

| 英雄 | 对照图中可以辨认的造型 |
| --- | --- |
| [凋零](wither.jpg) | 三颗带下颌的骨头、深色骨冠与双肩甲、青色胸晶、垂链和脊尾 |
| [烈焰人](blaze.jpg) | 黑岩双角面具、锯齿火口、悬浮的金晶和围绕空心躯干的螺旋碎岩 |
| [苦力怕](creeper.jpg) | 橄榄色叶甲、四足勾爪、皮带固定的木火药桶和点燃的引线 |
| [闪电苦力怕](charged_creeper.jpg) | 交叉肩带、铜线圈、背部青色水晶和沿体表活动的电弧 |
| [蠹虫](silverfish.jpg) | 狭长尖颅、后掠双角、成排银灰刃甲、五对步足和三刃尾 |
| [史莱姆](slime.jpg) | 外扩的半透明胶裙、深绿内核和斜眼，底部可见气泡与碎石 |
| [岩浆怪](magma_cube.jpg) | 下宽上窄的五层玄武岩、层间熔缝、斜眼和边缘金属嵌饰 |
| [熊猫](panda.jpg) | 四足熊形、颊毛与獠牙、深绿围巾、太极吊坠和绳结护腕 |

## 游戏内验收

在独立练习场让同一名演员依次穿上八套默认时装，用静音旁观客户端拍摄。每套都保留了一张正侧面实拍，两种苦力怕各补了一张背面，可直接比较火药桶、引线与带铜线圈的水晶。照片记录默认外观，本轮未逐个复测各英雄的技能动作。[十张游戏原帧](in-game/README.zh-CN.md)

八个模型及各自的普通、半透明或自发光部分均通过 Minecraft 原生模型烘焙，凋零三个头的施法起点通过 106 项验证。两处职业简介和两条技能或状态说明同步了火药桶的位置以及岩甲外观。[模型与发行包检查记录](model-verification.json)

## 在另一台电脑接续

分支为 `codex/v7-arena-geometry`。在仓库根目录用 Python 3.11 和 Pillow 13 重做这批资源。模型作者由 `fullmod/art/v7_monster_shapes.py` 的 `REFERENCE_AUTHORS` 表按英雄 ID 指向。生成器会一起更新实体贴图、战斗头像和名册道具。角色的战斗半径仍从名册读取。

```sh
python -B fullmod/art/hero_costumes.py --styles wither blaze creeper charged_creeper silverfish slime magma_cube panda
python -B fullmod/tools/check_reference_costumes.py
```

使用 NumPy、Pillow 和中文字体运行 `python -B fullmod/art/compare_costume_views.py` 可从生成的游戏资源重绘对照图。试玩双端采用 Minecraft Java 1.21.11、Java 21 和协议 v8。

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.4.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.4.mrpack) · [升级前世界快照](../../../../fullmod/checkpoint/manifest.json)
