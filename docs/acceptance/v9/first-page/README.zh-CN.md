# 首页英雄试玩 · 0.9.0-alpha.2

Minecraft Java 1.21.11，Java 21，Fabric。双端使用同版模组，保留原存档和五阶技能。开发分支为 `codex/v7-arena-geometry`。

## 试玩看点

| 英雄或操作 | 观察点 |
| --- | --- |
| 蜜蜂、烈焰人 | 花圃保留花体、金粉和治疗光；烈焰人的火芯、焰流和热蒸汽叠加实体火杆。 |
| 洞穴蜘蛛 | R 从脚下沿松键方向放出半径 5 格的毒网，网心在 4 秒内前移 10 格。W 持续 1.2 秒，移速平时提高 25%，在自己的 E/R 网上提高到 50%，腿尖和丝线亮起。 |
| 苦力怕、闪电苦力怕 | 火药碎片保留体积，火星、冲击光和带电变种的电弧叠加在技能上。 |
| 溺尸、远古守卫者 | 水花与泡沫叠加三叉戟、水雷、电光和有质感的海晶结构。 |
| 末影龙 | 按本次提供的侧前方参考图重塑飞行、落地两态的头颈、躯干、爪、长尾和翼膜。先前的胸腔扩大与折翼是本次重塑的尺寸基准。[用户预览图与最终增厚造型](dragon-athletic-comparison.png) · [整体前后对照](dragon-reference-comparison.png) · [头部再加厚的正侧面对照](dragon-head-thickness.png) · [模型尺寸](dragon-reference-metrics.json) |
| 头顶生命条 | 黑底、19 条短刻度。自己绿、友方蓝、其他可攻击生物红。精确生命值只对本人显示。 |
| 俯视普攻 | 在射程内点中目标后放开鼠标，角色按自己的攻速继续攻击。光标移开仍锁定；主动移动、释放技能或目标出射程时停止。 |
| 名册文案 | 已逐条核对 33 位英雄的 195 条技能。87 条技能、20 段职业简介和 14 条状态说明有改动。[所有技能前后对照](skill-copy.zh-CN.md) |

[打开八位英雄实机图册](gpu-gallery.zh-CN.md) · [连续普攻的 9 项客户端输入实测](single-click-attack.json) · [生命条像素测量](health-pixel-measurement.json)。

本批覆盖首页 8 位英雄的 34 个主动技能和形态变招。用当前生成的两个版本做结构化比较，8 位英雄的场景、11 条相关状态及 5 套英雄来源护盾有改动。其余 25 位英雄的技能场景沿用上一版。可见网格参与客户端绘制；命中、加速、地面连通性和持续时间由服务器判定。

## 构建与模型验证

双端 Java 编译、目录验证和重映射通过。55 项共享几何断言和 106 项凋零口部矩阵断言通过。Minecraft 的模型烘焙路径读取了全部 37 套外观，两态末影龙各含 2146 个可绘制分面体，图集分别为 2048×2488 和 2048×2116。[本版验证文件](https://github.com/SmileSlight/minecraft-mob-arena/blob/bdcec53715194bf1e048549f53cd1436cfce0018/fullmod/dist/verification-0.9.0-alpha.2.json)

相对用户最后贴出的造型，最终外层胸甲宽度增加约 24%，颈根增加 18%，前肢上段加厚 21%，大腿加厚 18%。后颅在这套躯干上再加宽 14%、增高 13%，下颌根部加厚 10%，吻基至鼻尖逐渐收窄。[头部截面读数](dragon-head-thickness.json) 模型飞行时翼展 7.26 格，头尾长度 6.88 格。对照图采用相同的相机和模型比例。[尺寸实测](dragon-reference-metrics.json)

人工客户端已按上一次停服的位置接回原练习服 25568，主练习服为 25566。单击普攻和取景使用另一个世界副本 25569 的自动角色。

## 在另一台电脑继续开发

- 名册主入口为 `fullmod/tools/roster_v9.py`，文案修订在 `v9_reviewed_copy.zh-CN.json`。在 `fullmod/` 执行 `python -B tools/roster_v9.py --write`。
- 首页特效作者为 `art/v9_page_one_a.py`、`art/v9_page_one_b.py`，由 `art/v9_skill_scenes.py` 接入生成器。运行 `python -B art/build_native_skill_scenes.py --skip-fingerprints`。
- 龙的两个形态由 `art/hero_costumes.py --styles ender_dragon ender_dragon_grounded` 生成，血条贴图由 `art/overhead_health.py` 生成。时装沿用项目固定的 Pillow 版本。`art/dragon_facets.py` 支持带独立顶点的造型分面，`art/dragon_paint.py` 将仓库内的鳞片与翼膜原画烘焙到纹理图集。躯干、头部和龙翼分别在 `art/dragon_reference_body.py`、`art/dragon_head.py`、`art/dragon_reference_wings.py`。
- 离线图鉴使用 `node tools/build_hero_guide.mjs --skip-fingerprints`。双端构建使用 `gradlew --console=plain compileJava compileClientJava validateCatalog remapJar -x test`，几何断言使用 `python -B tools/run_v9_geometry.py`。在仓库根目录运行 `python -B fullmod/package_playtest.py fullmod/build/libs/mobarena-0.9.0-alpha.2.jar --skip-checksums` 导出发布包。
- 生成或构建前先正常退出使用开发类路径的游戏双端。[练习场和人工试玩世界快照](../../../../fullmod/checkpoint/manifest.json)均取自本次升级前的正常停服保存，分别包含 74 和 86 个文件，已有本地世界优先。
