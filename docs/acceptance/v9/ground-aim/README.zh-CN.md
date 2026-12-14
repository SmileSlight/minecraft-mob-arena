# 俯视地面技能落点 · 0.9.0-alpha.3

蜜蜂的鼠标停在近处僵尸胸口时，旧版先取僵尸的身体坐标，再沿英雄眼睛到该点的方向一直投射到最大射程，才向下寻找地面。这会让预览和实际伤害区一起落到僵尸背后。

现在，按住地面技能时，内圈使用选中单位脚下或光标所指的地面。松键时发送同一个世界坐标，服务端按实际距离、支撑面、视线和战斗层复核。目标出射程时，落点裁到英雄的施法边界。有前摇的地面技能会保留已选点，并在生效前复核。手动释放、快速自动瞄准、真正有起终点的拖线技能仍分别处理。

## 蜜蜂 Q 实机结果

独立练习场完成了 10 次施法。左右俯视各做四次，分别在僵尸身上按住再松开、在空地按住再松开、对僵尸点按，以及瞄准射程外的空地。两侧都把鼠标放在僵尸身高的 82% 处，按住时小圈中心始终对齐它的脚下。松键后服务端记录的伤害区中心与预览完全重合，两次都实际扣除了僵尸 154 点生命。瞄准空地和射程外时，实际落点与预期地面点的水平误差均小于 0.000003 格。

最后两次在右侧视角开启自动瞄准，光标始终指着同一块空地。按住再松开时技能落在空地，点按时技能落在附近僵尸脚下。全部七次带预览的施法中，预览与服务端落点的水平差均为零。

[左侧视角截图](left-zombie.png) · [右侧视角截图](right-zombie.png) · [逐次坐标和扣血记录](runtime.json) · [原始采样和复现脚本](input-and-guide-evidence.zip)

## 跨电脑接续

`MobaCamera.CursorTarget` 同时保留身体和地面坐标。`ClientArenaGeometry`、`SkeletonVisuals` 与 `SkeletonClient` 分别负责可用落点、范围圈和松键发送。`ArenaFields.cursorGround`、`TargetCastRules` 在两端共用，`ArenaSkills.castGround` 完成服务器判定。使用可协商的 Fabric `ground_cast_v1` 消息，既有 v8 消息的二进制格式沿用原样。

检出 `codex/v7-arena-geometry`，双端使用 Java 21、Minecraft 1.21.11。开发环境在 `fullmod/` 运行 `gradlew --console=plain compileJava compileClientJava validateCatalog remapJar -x test` 和 `python -B tools/run_v9_geometry.py`。世界快照取自升级前正常停服保存。

双端编译和打包通过。共享几何验证通过 74 项，凋零施法原点验证通过 106 项。逐次实机结果覆盖本次反馈中的蜜蜂 Q。

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/mobarena-0.9.0-alpha.3.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/MobArena-Fabric-0.9.0-alpha.3.mrpack) · [世界快照](../../../../fullmod/checkpoint/manifest.json)
