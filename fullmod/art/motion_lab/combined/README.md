# MobArena 全英雄动作整合

输入使用两批独立审阅稿、单独验收的掠夺者和本机构建数据。发布入口是 `../outputs/MobArena-Motion/MobArena-Motion.html`，根目录 Compare.html 提供 3D 同动作对照，Heroes 目录包含 52 个独立审阅页与 53 套资源。末影龙的翱翔、栖落共用一个入口。

## 重新生成

在仓库根目录运行。需要 Python 3.11、Edge、Playwright 和视频工具。请先将两批审阅稿和掠夺者分别发布到 `../outputs/MobArena-Motion/` 下的 `Batch1`、`Batch2` 和 `Pillager` 目录。第一批的章节表使用 batch1/check_studio.py 生成的 qa/view_*.json。第二批和掠夺者重新导出视频后需要重建章节表和封面。

~~~powershell
$z = 'fullmod/art/motion_lab/combined'
$env:PYTHONUTF8 = '1'
python -B "$z/media.py"
python -B "$z/assemble.py"
python -B "$z/check_release.py" --root target/motionlab/combined/studio --all
python -B "$z/assemble.py" --step release --publish --zip
~~~

默认只生成 target/motionlab/combined/studio。--publish 同步到输出根目录，先保留原入口和说明到 target/motionlab/combined/previous，不改 Batch1、Batch2、Skeleton 或 Pillager。--zip 只打包合并版清单中的文件。如需显示动作参考链接，可按[第一批说明](../batch1/README.md)放置选用的外部手册，或运行 `assemble.py --manual <文件路径>`。没有手册时按内置编号显示 52 名英雄。完整作品清单和交互说明随入口一同生成。

## 姿势与批注

单人审阅页沿用原有版本标识。3D 对照页独立使用 all-heroes-v1。批注仅保存在当前浏览器，迁移时请使用页面导出的 JSON。用安装了 `bpy==4.5.18` 的 Python 3.11 执行导入。导入器将匹配的骨骼编辑保存到新 Blender 工程，源文件保持不变。

~~~powershell
python -B "$z/pose_to_blend.py" '动作与批注.json' --check
python -B "$z/pose_to_blend.py" '动作与批注.json'
~~~

本版已核对 52 位英雄、53 套骨架、1,269 段动作、82,409 个源帧。合并沿用现有动作、接触时序与演示特效。展台缩放、慢放、辅助骨和镜头未改变战斗判定。导出游戏资源请按[美术资源说明](../../README.md)操作。
